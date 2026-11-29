package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.player.aether.AetherConstellations
import com.music.bitchord.ui.player.aetherline.ContinuousLine
import com.music.bitchord.ui.player.aetherline.LineScript

@Composable
internal actual fun AetherLyricsRenderer(
    lines: List<LyricLine>,
    trackKey: String,
    position: State<Long>,
    durationMs: Long?,
    mode: LyricsPresentationMode,
    isPlaying: Boolean,
    darkBackground: Boolean,
    modifier: Modifier,
) {
    when (mode) {
        LyricsPresentationMode.CONSTELLATIONS -> AetherConstellations(
            lines = lines,
            position = position,
            playing = isPlaying,
            darkBackground = darkBackground,
            modifier = modifier.fillMaxSize(),
        )
        LyricsPresentationMode.HANDWRITING -> {
            val hasTimedWords = lines.any { it.timeMs > 0L || it.words.isNotEmpty() || it.sungUntilMs != null }
            val script = remember(lines, durationMs, hasTimedWords) {
                when {
                    lines.isEmpty() -> LineScript.instrumental(durationMs)
                    hasTimedWords -> LineScript.synced(lines, durationMs)
                    else -> LineScript.plain(lines.map { it.text })
                }
            }
            Box(if (darkBackground) modifier.fillMaxSize().background(Color.Black) else modifier.fillMaxSize()) {
                ContinuousLine(
                    positionNow = { position.value },
                    script = script,
                    trackKey = trackKey,
                    advancing = isPlaying,
                    description = "Lyrics written by hand",
                    darkBackground = darkBackground,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        LyricsPresentationMode.ORIGINAL -> Unit
    }
}
