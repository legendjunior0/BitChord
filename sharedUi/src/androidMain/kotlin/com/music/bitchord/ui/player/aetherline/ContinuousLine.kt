// Ported from PODIUM (feature/nowplaying/line, GPL-3.0). Its comments still cite PODIUM's design notes (D-81, LYRICS_ARCHITECTURE.md).
package com.music.bitchord.ui.player.aetherline

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.player.PlayerSettings
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lyrics as one line: a white line writes the words by hand on black, flows from each phrase's last
 * letter into the next, and draws instrumental line art between them, a single drawing the display
 * follows. The drawing is a function of the playback position; a seek makes the pen retrace its route
 * to the new place, never a new drawing. It's prepared off the main thread for each song and display
 * shape; each frame only maps the position to a cursor and draws what's prepared. Time comes from a
 * [LyricClock]: the display's own frame times, leaning onto [positionNow], so the pen moves the same
 * distance every frame. PODIUM's swell with the bass isn't here: it needs a meter in the audio's path.
 * Music never depends on this: it reads the position, nothing else.
 */
@Composable
internal fun ContinuousLine(
    positionNow: () -> Long,
    script: LineScript,
    trackKey: String,
    advancing: Boolean,
    description: String,
    darkBackground: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reduced = PlayerSettings.reduceAnimation.collectAsStateWithLifecycle().value
    val density = LocalDensity.current.density
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .semantics {
                contentDescription = description
                liveRegion = LiveRegionMode.Polite
            },
    ) {
        val aspect = if (constraints.maxWidth > 0) constraints.maxHeight.toFloat() / constraints.maxWidth else 1f
        // Geometry belongs to the track, not the player's animated height. Hold the first
        // measured aspect until the track/script changes so the renderer is never cleared mid-transition.
        val shape = remember(trackKey, script) { (aspect * 50f).toInt() / 50f }
        val outlines = remember { OutlineGlyphs() }
        val composition by produceState<LineComposition?>(null, script, trackKey, shape) {
            value = null
            value = withContext(Dispatchers.Default) {
                LineComposition(script, LineComposition.seedOf(trackKey), shape, { cp -> LineHand.glyph(cp) ?: outlines.glyph(cp) }, outlines::word)
            }
        }
        val current = composition ?: return@BoxWithConstraints
        val painter = remember(density) { LinePainter(density) }
        val frame = remember(current) { LineFrame() }
        val playhead = remember(current) { LinePlayhead() }
        val clock = remember(current) { LyricClock() }
        var tick by remember { mutableLongStateOf(0L) }
        val isAdvancing by rememberUpdatedState(advancing)
        val isReduced by rememberUpdatedState(reduced)
        val position by rememberUpdatedState(positionNow)
        LaunchedEffect(current) {
            var first = true
            var prepared = -1
            while (isActive) {
                val nanos = withFrameNanos { it }
                val at = clock.update(nanos, position(), isAdvancing)
                // A seek is what the clock couldn't explain by time passing.
                playhead.update(current.cursorAt(at), nanos / 1_000_000, clock.jumped && !first, isReduced)
                current.frameAt(playhead.shown, isReduced, frame)
                first = false
                tick++
                // Prepare the next sections' routes and their paths before the pen reaches them (once per section).
                if (frame.section != prepared) {
                    prepared = frame.section
                    val next = prepared + 1..minOf(prepared + 2, current.sections.lastIndex)
                    launch(Dispatchers.Default) { for (i in next) painter.prepare(current.geometry(i).path) }
                }
                // Paused and still: look for a seek a few times a second instead of every frame.
                if (!isAdvancing && !playhead.travelling) delay(PAUSED_POLL_MS)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_EXPRESSION")
            tick // read in the draw phase: a new frame redraws without recomposing
            // Keep the renderer transparent over the selected artwork backdrop.
            // AETHER's black paper is used only when the user explicitly selects Dark.
            if (darkBackground) drawRect(LineInk.Paper)
            drawIntoCanvas { painter.draw(it.nativeCanvas, size.width, size.height, current, frame, reduced) }
        }
    }
}

/**
 * Characters the hand does not cover are kept as whole words and drawn by Android's
 * anti-aliased font rasterizer, not as traced outline contours.
 */
internal class OutlineGlyphs {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        textSize = TEXT_SIZE
    }
    private val cache = HashMap<Int, Glyph?>()
    private val words = HashMap<String, Glyph?>()

    fun glyph(codePoint: Int): Glyph? = synchronized(this) {
        if (cache.containsKey(codePoint)) return cache[codePoint]
        build(codePoint).also { cache[codePoint] = it }
    }

    /**
     * A word with letters the hand doesn't write, traced whole; null for a word it does. Joined
     * scripts only take their right shapes as words: traced one by one, Urdu's letters came out
     * unjoined and backwards, and Hindi's lost their vowel signs' places. Upright, as the script's own
     * forms are, and gone through in reading order.
     */
    fun word(word: String): Glyph? = synchronized(this) {
        if (handWrites(word)) return null
        if (words.containsKey(word)) return words[word]
        buildWord(word).also { words[word] = it }
    }

    private fun handWrites(word: String): Boolean {
        var i = 0
        while (i < word.length) {
            val cp = word.codePointAt(i)
            if (Character.isLetter(cp) && LineHand.glyph(cp) == null) return false
            i += Character.charCount(cp)
        }
        return true
    }

    private fun buildWord(word: String): Glyph? {
        // Keep joined scripts as whole words; native font shaping creates solid, anti-aliased forms.
        val advance = (paint.measureText(word) / 100f).coerceAtLeast(0.2f)
        return Glyph.traced(
            listOf(floatArrayOf(0f, 0f, advance, 0f)),
            advance,
            fillText = word,
        )
    }

    private fun build(codePoint: Int): Glyph? {
        if (Character.isWhitespace(codePoint) || Character.getType(codePoint) == Character.CONTROL.toInt()) return null
        val text = String(Character.toChars(codePoint))
        val advance = (paint.measureText(text) / 100f).coerceAtLeast(0.2f)
        return Glyph.traced(
            listOf(floatArrayOf(0f, 0f, advance, 0f)),
            advance,
            fillText = text,
        )
    }

    private companion object {
        /** Sized so the system font's x-height meets the hand's (half an em). */
        const val TEXT_SIZE = 92f
    }
}

private const val PAUSED_POLL_MS = 250L
