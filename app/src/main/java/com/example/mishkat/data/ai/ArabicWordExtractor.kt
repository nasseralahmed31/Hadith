package com.example.mishkat.data.ai

import com.example.mishkat.data.search.ArabicNormalizer

data class TappedWordToken(
    val surfaceWord: String,
    val normalizedWord: String,
    val range: IntRange
)

object ArabicWordExtractor {

    private fun isArabicLetter(c: Char): Boolean {
        return (c in '\u0621'..'\u064A') || c == '\u0671'
    }

    private fun isArabicDiacriticOrTatweel(c: Char): Boolean {
        return (c in '\u064B'..'\u065F') || c == '\u0670' || c == '\u0640'
    }

    private fun isWordUnitChar(c: Char): Boolean {
        return isArabicLetter(c) || isArabicDiacriticOrTatweel(c)
    }

    /**
     * Extracts the full Arabic word (including diacritics/tashkeel) around [charOffset].
     * Returns null if the tap position is not on or immediately adjacent to an Arabic word.
     */
    fun extractWordAt(text: CharSequence, charOffset: Int): TappedWordToken? {
        if (text.isEmpty()) return null
        val clamped = charOffset.coerceIn(0, text.length - 1)
        val anchorIndex = when {
            isWordUnitChar(text[clamped]) -> clamped
            clamped > 0 && isWordUnitChar(text[clamped - 1]) -> clamped - 1
            clamped + 1 < text.length && isWordUnitChar(text[clamped + 1]) -> clamped + 1
            else -> return null
        }

        var start = anchorIndex
        while (start > 0 && isWordUnitChar(text[start - 1])) {
            start--
        }
        var end = anchorIndex + 1
        while (end < text.length && isWordUnitChar(text[end])) {
            end++
        }

        while (start < end && !isArabicLetter(text[start])) {
            start++
        }
        while (end > start && text[end - 1] == '\u0640') {
            end--
        }

        if (start >= end) return null
        val surface = text.subSequence(start, end).toString()
        if (!surface.any { isArabicLetter(it) }) return null

        val normalized = ArabicNormalizer.normalize(surface)
        if (normalized.isBlank()) return null

        return TappedWordToken(
            surfaceWord = surface,
            normalizedWord = normalized,
            range = start until end
        )
    }
}
