// Adapted from AETHER's GPL-3.0 Continuous Line lyrics renderer.
// Original project: https://github.com/GHOSTxASR/AETHER
package com.music.bitchord.ui.player.aetherline

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.player.aether.AetherWordTiming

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

        /**
         * Builds the same phrase schedule AETHER uses: provider word stamps when present, otherwise
         * AETHER's syllable-paced estimates inside each line's real time window.
         */
        fun synced(lines: List<LyricLine>, durationMs: Long? = null): LineScript {
            val phrases = ArrayList<LinePhrase>()
            lines.forEachIndexed { index, line ->
                val text = line.text.trim()
                if (text.isEmpty() || AetherWordTiming.words(line).isEmpty()) return@forEachIndexed
                val next = lines.getOrNull(index + 1)?.timeMs?.takeIf { it > line.timeMs }
                phrases += LinePhrase(
                    line = index,
                    text = text,
                    startMs = line.timeMs,
                    wordStarts = AetherWordTiming.starts(line, next).toLongArray(),
                    endMs = AetherWordTiming.end(line, next),
                    estimated = AetherWordTiming.isEstimated(line),
                )
            }

            // Leave every connector a moment: a phrase sung right up to the next one finishes a
            // little sooner, never later, so the next phrase still starts exactly on time.
            for (index in 0 until phrases.size - 1) {
                val previous = phrases[index]
                val next = phrases[index + 1]
                if (next.startMs - previous.endMs < MIN_CONNECTOR_MS) {
                    val last = previous.wordStarts.last()
                    val end = maxOf(
                        last + (previous.endMs - last) / 2,
                        next.startMs - MIN_CONNECTOR_MS,
                    ).coerceAtMost(next.startMs)
                    phrases[index] = LinePhrase(
                        previous.line,
                        previous.text,
                        previous.startMs,
                        previous.wordStarts,
                        maxOf(end, last),
                        previous.estimated,
                    )
                }
            }
            return LineScript(phrases, durationMs?.takeIf { it > 0L }, timed = true)
        }
    }
}
