package com.example.mishkat.data.search

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

/**
 * Highlights prophetic Matn inside full hadith text while strictly excluding preceding
 * narrators/Isnad chains and never altering or deleting diacritics, punctuation, or RTL order.
 */
object HadithTextHighlighter {

    /**
     * Ordered prophetic transmission phrases where Matn highlighting begins.
     * Each entry is already normalized (no diacritics, unified alef/ya/ta).
     */
    private val PROPHETIC_MARKERS = listOf(
        "قال رسول الله صلي الله عليه وسلم",
        "قال رسول الله صلي الله تعالي عليه وسلم",
        "قال النبي صلي الله عليه وسلم",
        "قال نبي الله صلي الله عليه وسلم",
        "يقول رسول الله صلي الله عليه وسلم",
        "يقول النبي صلي الله عليه وسلم",
        "رسول الله صلي الله عليه وسلم يقول",
        "النبي صلي الله عليه وسلم يقول",
        "رسول الله صلي الله عليه وسلم قال",
        "النبي صلي الله عليه وسلم قال",
        "ان رسول الله صلي الله عليه وسلم قال",
        "ان النبي صلي الله عليه وسلم قال",
        "ان رسول الله صلي الله عليه وسلم",
        "ان النبي صلي الله عليه وسلم",
        "سمعت رسول الله صلي الله عليه وسلم",
        "سمعت النبي صلي الله عليه وسلم",
        "قال الله تعالي",
        "قال الله عز وجل",
        "قال الله تبارك وتعالي",
        "يقول الله تعالي",
        "يقول الله عز وجل"
    )

    /**
     * Returns the character range [start..endExclusive) in [fullText] to highlight as Matn,
     * or null when no reliable marker or verified separate Isnad/Matn boundary is present.
     */
    fun findMatnHighlightRange(
        fullText: String,
        isnadAr: String? = null,
        matnAr: String? = null
    ): IntRange? {
        if (fullText.isBlank()) return null

        val mapped = ArabicNormalizer.normalizeWithMapping(fullText)
        val norm = mapped.normalized
        if (norm.isBlank() || mapped.normToOrigIndex.isEmpty()) return null

        // 1. Search conservatively for explicit prophetic speech markers
        var earliestNormStart: Int? = null
        for (marker in PROPHETIC_MARKERS) {
            val idx = findWholePhraseIndex(norm, marker)
            if (idx >= 0) {
                if (earliestNormStart == null || idx < earliestNormStart) {
                    earliestNormStart = idx
                }
            }
        }

        if (earliestNormStart != null && earliestNormStart < mapped.normToOrigIndex.size) {
            val origStart = mapped.normToOrigIndex[earliestNormStart]
            if (origStart in 0 until fullText.length) {
                return origStart until fullText.length
            }
        }

        // 2. Fallback: Use separated isnad_ar / matn_ar ONLY when they genuinely split the text
        val cleanMatn = matnAr?.trim().orEmpty()
        val cleanIsnad = isnadAr?.trim().orEmpty()
        if (cleanIsnad.isNotBlank() && cleanMatn.isNotBlank() && cleanMatn != fullText.trim()) {
            val matnNorm = ArabicNormalizer.normalize(cleanMatn)
            if (matnNorm.length >= 10) {
                val snippet = matnNorm.take(minOf(36, matnNorm.length)).trim()
                val matnIdx = norm.indexOf(snippet)
                if (matnIdx > 0 && matnIdx < mapped.normToOrigIndex.size) {
                    val origStart = mapped.normToOrigIndex[matnIdx]
                    if (origStart in 1 until fullText.length) {
                        return origStart until fullText.length
                    }
                }
            }
        }

        // 3. Conservative rule: if no reliable marker or verified boundary exists, do not highlight
        return null
    }

    private fun findWholePhraseIndex(normText: String, phrase: String): Int {
        var fromIndex = 0
        while (true) {
            val idx = normText.indexOf(phrase, fromIndex)
            if (idx < 0) return -1
            val beforeOk = idx == 0 || normText[idx - 1] == ' '
            val end = idx + phrase.length
            val afterOk = end == normText.length || normText[end] == ' '
            if (beforeOk && afterOk) return idx
            fromIndex = idx + 1
        }
    }

    fun findQueryMatchRanges(fullText: String, queryTokens: List<String>): List<IntRange> {
        if (fullText.isBlank() || queryTokens.isEmpty()) return emptyList()
        val mapped = ArabicNormalizer.normalizeWithMapping(fullText)
        val norm = mapped.normalized
        if (norm.isBlank()) return emptyList()

        val ranges = mutableListOf<IntRange>()
        for (rawToken in queryTokens) {
            val qNorm = ArabicNormalizer.normalize(rawToken)
            if (qNorm.length < 2) continue
            var startSearch = 0
            while (true) {
                val idx = norm.indexOf(qNorm, startSearch)
                if (idx < 0) break
                val normEnd = (idx + qNorm.length - 1).coerceAtMost(mapped.normToOrigIndex.lastIndex)
                val origStart = mapped.normToOrigIndex[idx]
                var origEndExclusive = mapped.normToOrigIndex[normEnd] + 1
                // Extend across trailing tashkeel attached to the final letter
                while (origEndExclusive < fullText.length && isArabicDiacritic(fullText[origEndExclusive])) {
                    origEndExclusive++
                }
                if (origStart < origEndExclusive) {
                    ranges.add(origStart until origEndExclusive)
                }
                startSearch = idx + qNorm.length
            }
        }
        return ranges
    }

    private fun isArabicDiacritic(c: Char): Boolean {
        return c in '\u064B'..'\u065F' || c == '\u0670'
    }

    fun buildHighlightedHadithAnnotatedString(
        fullText: String,
        isnadAr: String? = null,
        matnAr: String? = null,
        matnHighlightBg: Color,
        queryTerms: List<String> = emptyList(),
        queryHighlightBg: Color = Color.Transparent,
        queryHighlightTextColor: Color = Color.Unspecified,
        isnadColor: Color = Color.Unspecified,
        highlightMatn: Boolean = true,
        showTashkeel: Boolean = true
    ): AnnotatedString {
        val displayText = if (showTashkeel) fullText else ArabicNormalizer.stripTashkeelForDisplay(fullText)
        val displayIsnad = if (showTashkeel) isnadAr else isnadAr?.let { ArabicNormalizer.stripTashkeelForDisplay(it) }
        val displayMatn = if (showTashkeel) matnAr else matnAr?.let { ArabicNormalizer.stripTashkeelForDisplay(it) }

        val matnRange = findMatnHighlightRange(displayText, displayIsnad, displayMatn)
        val queryRanges = findQueryMatchRanges(displayText, queryTerms)

        return buildAnnotatedString {
            append(displayText)

            // Style Isnad portion slightly calmer if a Matn boundary exists after index 0
            if (matnRange != null && matnRange.first > 0 && isnadColor != Color.Unspecified) {
                addStyle(
                    style = SpanStyle(
                        color = isnadColor,
                        fontWeight = FontWeight.Medium
                    ),
                    start = 0,
                    end = matnRange.first
                )
            }

            // Highlight Prophetic Matn softly from the start of the prophetic marker through end
            if (highlightMatn && matnRange != null && !matnRange.isEmpty()) {
                addStyle(
                    style = SpanStyle(
                        background = matnHighlightBg,
                        fontWeight = FontWeight.SemiBold
                    ),
                    start = matnRange.first,
                    end = matnRange.last + 1
                )
            }

            // Overlay matched search terms distinctly
            for (qr in queryRanges) {
                if (!qr.isEmpty() && qr.first >= 0 && qr.last < displayText.length) {
                    addStyle(
                        style = SpanStyle(
                            background = queryHighlightBg,
                            color = queryHighlightTextColor,
                            fontWeight = FontWeight.Bold
                        ),
                        start = qr.first,
                        end = qr.last + 1
                    )
                }
            }
        }
    }
}
