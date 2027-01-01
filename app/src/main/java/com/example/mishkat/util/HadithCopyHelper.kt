package com.example.mishkat.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.mishkat.data.model.Hadith

/**
 * Helper utilities for copying Hadith text with or without Arabic diacritics (tashkeel)
 * and Quranic annotation marks, without ever modifying the source text displayed in the UI.
 */
object HadithCopyHelper {

    /**
     * Returns the full Hadith text including BOTH isnad and matn whenever available,
     * without duplicating isnad if [Hadith.textAr] already contains it.
     */
    fun buildFullHadithCopyText(hadith: Hadith): String {
        val isnad = hadith.resolvedIsnad?.trim().orEmpty()
        val matn = hadith.resolvedMatn?.trim().orEmpty()
        val rawText = hadith.textAr?.trim()?.takeIf { it.isNotBlank() && it != "النص غير متاح" }

        return when {
            isnad.isNotBlank() && matn.isNotBlank() -> {
                when {
                    rawText != null && (rawText.startsWith(isnad) || (rawText.contains(isnad) && rawText.contains(matn))) -> rawText
                    isnad == matn -> isnad
                    else -> "$isnad $matn"
                }
            }
            rawText != null -> rawText
            matn.isNotBlank() -> matn
            isnad.isNotBlank() -> isnad
            else -> hadith.fullText
        }
    }

    /**
     * Strips ONLY Arabic diacritics (fatha, damma, kasra, sukun, shadda, tanween, maddah,
     * superscript/subscript alef, hamza marks) and Quranic annotation marks.
     *
     * Strictly preserves:
     * - All original Arabic letters (ا أ إ آ ٱ ة ى ؤ ئ ء ب..ي)
     * - Honorific ligature ﷺ (U+FDFA)
     * - Punctuation (. ، ؛ : ! ؟ « » ( ) [ ] — - " ')
     * - Western & Arabic-Indic digits (0-9, ٠-٩)
     * - Spaces, tabs, and newlines
     */
    fun stripArabicTashkeel(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        for (c in text) {
            if (!isArabicDiacriticOrQuranicMark(c)) {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    fun isArabicDiacriticOrQuranicMark(c: Char): Boolean {
        val code = c.code
        return (code in 0x0610..0x061A) || // Arabic honorific & small vowel marks
            (code in 0x064B..0x065F) ||    // Standard tashkeel, shadda, sukun, tanween, maddah, hamza marks
            code == 0x0670 ||              // Superscript alef (dagger alef)
            (code in 0x06D6..0x06DC) ||    // Quranic small high ligatures & annotations
            (code in 0x06DF..0x06E4) ||    // Quranic small high marks & madda
            (code in 0x06E7..0x06E8) ||    // Quranic small high yeh / noon
            (code in 0x06EA..0x06ED) ||    // Quranic stop signs & small low meem
            (code in 0x08D3..0x08E1) ||    // Arabic Extended-A Quranic annotation marks
            (code in 0x08E3..0x08FF)       // Arabic Extended-A vowel & tone marks
    }

    /**
     * Copies [hadithBody] (optionally stripped of tashkeel) plus optional [attributionSuffix]
     * to the system clipboard without modifying the original strings.
     */
    fun copyHadithToClipboard(
        context: Context,
        hadithBody: String,
        withTashkeel: Boolean,
        attributionSuffix: String = "",
        clipLabel: String = "Hadith"
    ): String {
        val processedBody = if (withTashkeel) hadithBody else stripArabicTashkeel(hadithBody)
        val finalText = processedBody + attributionSuffix
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(clipLabel, finalText))
        return finalText
    }

    fun copyMessage(withTashkeel: Boolean, shortVariant: Boolean = false): String {
        return when {
            withTashkeel -> "تم نسخ الحديث بالتشكيل"
            else -> "تم نسخ الحديث دون تشكيل"
        }
    }

    /**
     * Builds the standardized Arabic authentication line appended to copied and shared hadiths:
     * e.g. `الدرجة: صحيح — المُخرِّج: البخاري`
     */
    fun buildGradeLine(
        gradeEntry: com.example.mishkat.data.grades.HadithGradeEntry?,
        legacyGradeAr: String? = null
    ): String? {
        if (gradeEntry != null) return gradeEntry.copyShareLine
        val legacy = legacyGradeAr?.trim()?.takeIf { it.isNotBlank() && it != "غير محدد" } ?: return null
        return "الدرجة: $legacy"
    }

    fun appendGradeToAttribution(
        baseAttribution: String,
        gradeEntry: com.example.mishkat.data.grades.HadithGradeEntry?,
        legacyGradeAr: String? = null
    ): String {
        val gradeLine = buildGradeLine(gradeEntry, legacyGradeAr) ?: return baseAttribution
        return if (baseAttribution.contains("الدرجة:")) baseAttribution
        else "$baseAttribution\n$gradeLine"
    }
}
