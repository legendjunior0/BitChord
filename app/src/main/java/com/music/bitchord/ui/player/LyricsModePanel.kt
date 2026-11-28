package com.music.bitchord.ui.player

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LyricsDisplayMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Routes the full-screen lyrics panel to the user's saved presentation.
 * The original panel remains a separate, unchanged renderer and default.
 */
@Composable
internal fun LyricsModePanel(
    lines: List<LyricLine>,
    positionMs: Long,
    isPlaying: Boolean,
    onSeekToLine: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode by AppSettings.lyricsDisplayMode.collectAsStateWithLifecycle()
    when (mode) {
        LyricsDisplayMode.ORIGINAL -> OriginalLyricsPanel(lines, positionMs, isPlaying, onSeekToLine, modifier)
        LyricsDisplayMode.CONSTELLATIONS -> ConstellationLyricsPanel(lines, positionMs, onSeekToLine, modifier)
        LyricsDisplayMode.HANDWRITING -> HandwritingLyricsPanel(lines, positionMs, onSeekToLine, modifier)
    }
}

/**
 * A lightweight Compose/Canvas adaptation of AETHER's constellation concept.
 * Each word becomes a star; its own provider timing controls its illumination.
 * A tap on a band seeks to the corresponding lyric line.
 */
@Composable
private fun ConstellationLyricsPanel(
    lines: List<LyricLine>,
    positionMs: Long,
    onSeekToLine: (Long) -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val rowHeight = with(density) { 154.dp.toPx() }
    val contentHeight = (lines.size * 154).coerceAtLeast(360).dp
    val scroll = rememberScrollState()
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize())
        return
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(contentHeight)
            .verticalScroll(scroll)
            .pointerInput(lines, rowHeight) {
                detectTapGestures { tap ->
                    val index = (tap.y / rowHeight).toInt().coerceIn(lines.indices)
                    onSeekToLine(lines[index].timeMs)
                }
            },
    ) {
        drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.nativeCanvas
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create("serif", Typeface.NORMAL)
                textSize = 19.sp.toPx()
            }
            val connectorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.1.dp.toPx()
            }
            val activeLine = lines.indexOfLast { it.timeMs <= positionMs }
            lines.forEachIndexed { lineIndex, line ->
                val words = line.text.trim().split(Regex("\\s+")).filter(String::isNotBlank)
                if (words.isEmpty()) {
                    val y = lineIndex * rowHeight + rowHeight * 0.5f
                    starPaint.color = android.graphics.Color.argb(115, 175, 205, 255)
                    canvas.drawCircle(size.width * 0.5f, y, 2.4.dp.toPx(), starPaint)
                    return@forEachIndexed
                }
                val points = words.mapIndexed { wordIndex, word ->
                    val spread = (wordIndex + 0.5f) / words.size
                    val jitter = sin((lineIndex * 1.37 + wordIndex * 2.11) * PI / 2.0).toFloat()
                    val x = (size.width * (0.12f + spread * 0.76f) + jitter * 22.dp.toPx())
                        .coerceIn(18.dp.toPx(), size.width - 18.dp.toPx())
                    val y = lineIndex * rowHeight + rowHeight * (0.36f + 0.23f * sin(wordIndex * 1.9 + lineIndex).toFloat())
                    Triple(word, x, y)
                }
                for (i in 0 until points.lastIndex) {
                    val a = points[i]
                    val b = points[i + 1]
                    connectorPaint.color = android.graphics.Color.argb(65, 125, 165, 225)
                    canvas.drawLine(a.second, a.third, b.second, b.third, connectorPaint)
                }
                points.forEachIndexed { wordIndex, point ->
                    val timing = line.words.getOrNull(wordIndex)
                    val wordActive = when {
                        !line.words.isEmpty() -> timing != null && positionMs in timing.startMs..timing.endMs
                        activeLine == lineIndex -> true
                        activeLine < 0 -> false
                        else -> false
                    }
                    val lit = wordActive || (!line.isWordSynced && activeLine == lineIndex)
                    val color = if (lit) android.graphics.Color.rgb(235, 244, 255)
                        else android.graphics.Color.argb(155, 172, 190, 218)
                    starPaint.color = if (lit) android.graphics.Color.argb(105, 110, 170, 255)
                        else android.graphics.Color.argb(45, 125, 155, 205)
                    canvas.drawCircle(point.second, point.third - 8.dp.toPx(), if (lit) 5.dp.toPx() else 3.dp.toPx(), starPaint)
                    starPaint.color = color
                    canvas.drawCircle(point.second, point.third - 8.dp.toPx(), if (lit) 2.dp.toPx() else 1.2.dp.toPx(), starPaint)
                    textPaint.color = color
                    textPaint.textSize = if (lit) 20.sp.toPx() else 17.sp.toPx()
                    canvas.drawText(point.first, point.second - textPaint.measureText(point.first) / 2f, point.third + 18.dp.toPx(), textPaint)
                }
            }
        }
    }
}

/**
 * Handwritten lyric treatment: a cursive typeface is progressively uncovered
 * from the left, while a thin pen-stroke connects each phrase to the next.
 * Timed words use BitChord's existing provider timestamps; line-only sources
 * are paced between their own timestamps and are never allowed to advance
 * playback themselves.
 */
@Composable
private fun HandwritingLyricsPanel(
    lines: List<LyricLine>,
    positionMs: Long,
    onSeekToLine: (Long) -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val rowHeight = with(density) { 116.dp.toPx() }
    val contentHeight = (lines.size * 116).coerceAtLeast(360).dp
    val scroll = rememberScrollState()
    if (lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize())
        return
    }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(contentHeight)
            .verticalScroll(scroll)
            .pointerInput(lines, rowHeight) {
                detectTapGestures { tap ->
                    val index = (tap.y / rowHeight).toInt().coerceIn(lines.indices)
                    onSeekToLine(lines[index].timeMs)
                }
            },
    ) {
        drawIntoCanvas { composeCanvas ->
            val canvas = composeCanvas.nativeCanvas
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                typeface = Typeface.create("cursive", Typeface.NORMAL)
                style = Paint.Style.FILL
                textSize = 34.sp.toPx()
            }
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(165, 220, 232, 255)
                style = Paint.Style.STROKE
                strokeWidth = 1.7.dp.toPx()
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            var previousX = 26.dp.toPx()
            var previousY = 0f
            lines.forEachIndexed { index, line ->
                val top = index * rowHeight
                val baseline = top + rowHeight * 0.68f
                val left = 26.dp.toPx()
                if (index > 0) {
                    val path = Path().apply {
                        moveTo(previousX, previousY)
                        cubicTo(
                            previousX + 34.dp.toPx(), previousY + 18.dp.toPx(),
                            left - 24.dp.toPx(), baseline - 22.dp.toPx(),
                            left, baseline - 7.dp.toPx(),
                        )
                    }
                    canvas.drawPath(path, pen)
                }
                if (line.isGap || line.text.isBlank()) {
                    val gap = Path().apply {
                        moveTo(left, baseline - 10.dp.toPx())
                        cubicTo(left + 38.dp.toPx(), baseline - 40.dp.toPx(), left + 80.dp.toPx(), baseline + 18.dp.toPx(), left + 130.dp.toPx(), baseline - 6.dp.toPx())
                    }
                    canvas.drawPath(gap, pen)
                    previousX = left + 130.dp.toPx()
                    previousY = baseline - 6.dp.toPx()
                    return@forEachIndexed
                }
                val maxWidth = size.width - left - 24.dp.toPx()
                val measured = paint.measureText(line.text).coerceAtLeast(1f)
                paint.textSize = minOf(34.sp.toPx(), 34.sp.toPx() * maxWidth / measured)
                val fittedWidth = paint.measureText(line.text)
                val reveal = when {
                    line.isWordSynced -> line.revealedChars(positionMs)
                    lines.none { it.timeMs > 0L } -> line.text.length.toFloat()
                    else -> {
                        val next = lines.getOrNull(index + 1)?.timeMs?.takeIf { it > line.timeMs }
                        val end = line.sungUntilMs ?: next ?: (line.timeMs + 4_000L)
                        if (positionMs <= line.timeMs) 0f
                        else if (positionMs >= end) line.text.length.toFloat()
                        else line.text.length * ((positionMs - line.timeMs).toFloat() / (end - line.timeMs).coerceAtLeast(1L))
                    }
                }.coerceIn(0f, line.text.length.toFloat())
                val chars = reveal.toInt().coerceIn(0, line.text.length)
                val revealedWidth = if (chars == 0) 0f else paint.measureText(line.text, 0, chars)
                val saved = canvas.save()
                canvas.clipRect(left, top, left + revealedWidth + 2.dp.toPx(), top + rowHeight)
                canvas.drawText(line.text, left, baseline, paint)
                canvas.restoreToCount(saved)
                previousX = left + fittedWidth.coerceAtMost(maxWidth)
                previousY = baseline - 8.dp.toPx()
            }
        }
    }
}
