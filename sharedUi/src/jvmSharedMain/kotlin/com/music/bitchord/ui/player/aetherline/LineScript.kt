// Adapted from AETHER's GPL-3.0 Continuous Line lyrics renderer.
// BitChord adaptation: consumes BitChord LyricLine/LyricWord timing directly.
package com.music.bitchord.ui.player.aetherline

import com.music.bitchord.data.lyrics.LyricLine

internal class LinePhrase(
    val line: Int,
    val text: String,
    val startMs: Long,
    val wordStarts: LongArray,
    val endMs: Long,
    val estimated: Boolean,
)

internal class LineScript(
    val phrases: List<LinePhrase>,
    val songEndMs: Long?,
    val timed: Boolean,
) {
    fun phraseOf(line: Int): Int = phrases.indexOfFirst { it.line == line }

    companion object {
        const val MIN_CONNECTOR_MS = 240L
        const val OPEN_OUTRO_MS = 12_000L

        fun synced(lines: List<LyricLine>): LineScript {
            val phrases = ArrayList<LinePhrase>()
            lines.forEachIndexed { index, line ->
                val text = line.text.trim()
                if (text.isEmpty()) return@forEachIndexed
                val words = text.split(Regex("""\\s+""")).filter(String::isNotBlank)
                if (words.isEmpty()) return@forEachIndexed
                val next = lines.getOrNull(index + 1)?.timeMs?.takeIf { it > line.timeMs }
                val naturalEnd = line.words.lastOrNull()?.endMs
                    ?: line.sungUntilMs
                    ?: next
                    ?: (line.timeMs + 6_000L)
                val end = maxOf(line.timeMs + 1L, naturalEnd)
                val starts = if (line.words.size == words.size) {
                    line.words.map { it.startMs }.toLongArray()
                } else {
                    val span = (end - line.timeMs).coerceAtLeast(words.size.toLong())
                    LongArray(words.size) { word ->
                        line.timeMs + (span * word / words.size)
                    }
                }
                phrases += LinePhrase(index, text, line.timeMs, starts, end, !line.isWordSynced)
            }
            for (i in 0 until phrases.lastIndex) {
                val a = phrases[i]
                val b = phrases[i + 1]
                if (b.startMs - a.endMs < MIN_CONNECTOR_MS) {
                    val last = a.wordStarts.lastOrNull() ?: a.startMs
                    val shortened = maxOf(last, minOf(a.endMs, b.startMs - MIN_CONNECTOR_MS))
                    phrases[i] = LinePhrase(a.line, a.text, a.startMs, a.wordStarts, shortened, a.estimated)
                }
            }
            val end = phrases.lastOrNull()?.endMs?.plus(OPEN_OUTRO_MS)
            return LineScript(phrases, end, timed = lines.any { it.isWordSynced })
        }
    }
}
