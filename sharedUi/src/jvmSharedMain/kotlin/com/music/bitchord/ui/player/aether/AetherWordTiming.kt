// Adapted from AETHER's GPL-3.0 core/lyrics WordTiming implementation.
// Original project: https://github.com/GHOSTxASR/AETHER
package com.music.bitchord.ui.player.aether

import com.music.bitchord.data.lyrics.LyricLine
import kotlin.math.min

/**
 * AETHER-compatible timing for the Constellations and Continuous Line renderers.
 *
 * Provider word stamps are kept when they match the line's displayed words. Otherwise the line's
 * actual time window is apportioned by syllables, with punctuation pauses and AETHER's maximum
 * syllable pace. Han/kana/Thai phrases are exposed character by character just as AETHER does.
 */
internal object AetherWordTiming {
    const val MAX_MS_PER_SYLLABLE = 380L
    private const val SHARE_OF_GAP = 0.85
    private const val LAST_LINE_MS_PER_SYLLABLE = 300L

    data class Unit(val text: String, val startMs: Long)

    fun words(line: LyricLine): List<String> =
        line.text.trim().split(SPACE_RUN).filter { it.isNotEmpty() }

    fun isEstimated(line: LyricLine): Boolean = line.words.size != words(line).size

    fun starts(line: LyricLine, nextStartMs: Long?): List<Long> {
        val words = words(line)
        if (words.isEmpty()) return emptyList()
        if (!isEstimated(line)) {
            var last = line.timeMs
            return line.words.map { word ->
                maxOf(last, word.startMs).also { last = it }
            }
        }
        val weights = weights(words)
        val total = weights.sum()
        val span = span(line, nextStartMs, total)
        var before = 0.0
        return weights.map { weight ->
            (line.timeMs + span * (before / total)).toLong().also { before += weight }
        }
    }

    fun end(line: LyricLine, nextStartMs: Long?): Long {
        val words = words(line)
        val starts = starts(line, nextStartMs)
        val last = starts.lastOrNull() ?: return line.timeMs
        val end = if (!isEstimated(line)) {
            val lastWord = syllables(words.last()) * LAST_LINE_MS_PER_SYLLABLE
            line.sungUntilMs?.takeIf { it > last } ?: (last + lastWord)
        } else {
            (line.timeMs + span(line, nextStartMs, weights(words).sum())).toLong()
        }
        return if (nextStartMs != null && nextStartMs > last) {
            min(end, nextStartMs).coerceAtLeast(last)
        } else {
            end.coerceAtLeast(last)
        }
    }

    fun units(line: LyricLine, nextStartMs: Long?): List<Unit> {
        val words = words(line)
        if (words.isEmpty()) return emptyList()
        val starts = starts(line, nextStartMs)
        val end = end(line, nextStartMs)
        val timed = !isEstimated(line)
        val out = ArrayList<Unit>(words.size)
        words.forEachIndexed { index, word ->
            val start = starts[index]
            if (word.none(::unspaced)) {
                out += Unit(word, start)
                return@forEachIndexed
            }
            val until = starts.getOrNull(index + 1) ?: end
            val pieces = characters(word)
            val syllables = if (timed) line.words[index].syllables else emptyList()
            pieces.forEachIndexed { pieceIndex, (text, offset) ->
                val own = syllables.firstOrNull { offset >= it.startChar && offset < it.endChar }?.startMs
                val share = start + (until - start).coerceAtLeast(0) * pieceIndex / pieces.size
                out += Unit(text, maxOf(start, own ?: share))
            }
        }
        return out
    }

    private fun span(line: LyricLine, nextStartMs: Long?, total: Double): Double {
        val sungUntilMs = line.sungUntilMs
        val window = when {
            sungUntilMs != null && sungUntilMs > line.timeMs -> sungUntilMs - line.timeMs
            nextStartMs != null && nextStartMs > line.timeMs ->
                ((nextStartMs - line.timeMs) * SHARE_OF_GAP).toLong()
            else -> (total * LAST_LINE_MS_PER_SYLLABLE).toLong()
        }
        return min(window.toDouble(), total * MAX_MS_PER_SYLLABLE)
    }

    private fun weights(words: List<String>): List<Double> = words.mapIndexed { index, word ->
        syllables(word) + if (index > 0 && words[index - 1].last() in PAUSE_AFTER) 0.5 else 0.0
    }

    private fun characters(word: String): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>()
        var index = 0
        while (index < word.length) {
            val from = index
            val char = word[index]
            if (unspaced(char) && !punctuation(char)) {
                index++
                while (index < word.length && (
                    Character.isLowSurrogate(word[index]) ||
                        Character.getType(word[index]) == Character.NON_SPACING_MARK.toInt() ||
                        punctuation(word[index])
                    )
                ) index++
            } else {
                while (index < word.length && !(unspaced(word[index]) && !punctuation(word[index]))) index++
            }
            val piece = word.substring(from, index)
            if (out.isNotEmpty() && piece.all(::punctuation)) {
                val (previous, at) = out.removeAt(out.lastIndex)
                out += (previous + piece) to at
            } else {
                out += piece to from
            }
        }
        return out
    }

    private fun unspaced(char: Char): Boolean =
        char in '㐀'..'鿿' || char in '぀'..'ヿ' || char in '　'..'〿' || char in '＀'..'￯' ||
            char in '豈'..'﫿' || char in '฀'..'๿'

    private fun punctuation(char: Char): Boolean = when (Character.getType(char).toByte()) {
        Character.OTHER_PUNCTUATION,
        Character.START_PUNCTUATION,
        Character.END_PUNCTUATION,
        Character.INITIAL_QUOTE_PUNCTUATION,
        Character.FINAL_QUOTE_PUNCTUATION,
        Character.DASH_PUNCTUATION,
        Character.CONNECTOR_PUNCTUATION -> true
        else -> false
    }

    private fun syllables(word: String): Int {
        val letters = word.lowercase().filter { it.isLetter() }
        if (letters.isEmpty()) return 1
        var groups = 0
        var inVowel = false
        for (char in letters) {
            val vowel = char in VOWELS
            if (vowel && !inVowel) groups++
            inVowel = vowel
        }
        if (groups > 1 && letters.endsWith("e") && !letters.endsWith("le") && letters.length > 3) groups--
        return groups.coerceAtLeast(1)
    }

    private val SPACE_RUN = Regex("""\s+""")
    private const val VOWELS = "aeiouyàáâãäåæèéêëìíîïòóôõöøùúûüýÿœ"
    private val PAUSE_AFTER = setOf(',', ';', ':', '.', '!', '?', '—', '–')
}
