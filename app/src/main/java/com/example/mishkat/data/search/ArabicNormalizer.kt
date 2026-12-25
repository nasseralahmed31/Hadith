package com.example.mishkat.data.search

data class MappedNormalizedText(
    val normalized: String,
    /** Maps each char index in [normalized] to the char index in the original string. */
    val normToOrigIndex: IntArray
)

object ArabicNormalizer {

    private val TASHKEEL_OR_TATWEEL = setOf(
        '\u0640', // Tatweel
        '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652',
        '\u0653', '\u0654', '\u0655', '\u0656', '\u0657', '\u0658', '\u0659', '\u065A',
        '\u065B', '\u065C', '\u065D', '\u065E', '\u065F', '\u0670',
        // Invisible / zero-width / directional / soft-hyphen control marks
        '\u00AD', '\u034F', '\u061C', '\u200B', '\u200C', '\u200D', '\u200E', '\u200F',
        '\u202A', '\u202B', '\u202C', '\u202D', '\u202E', '\u2060', '\u2066', '\u2067',
        '\u2068', '\u2069', '\uFEFF'
    )

    private val DIACRITICS_ONLY = setOf(
        '\u064B', '\u064C', '\u064D', '\u064E', '\u064F', '\u0650', '\u0651', '\u0652',
        '\u0653', '\u0654', '\u0655', '\u0656', '\u0657', '\u0658', '\u0659', '\u065A',
        '\u065B', '\u065C', '\u065D', '\u065E', '\u065F', '\u0670'
    )

    fun stripTashkeelForDisplay(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length)
        for (c in text) {
            if (c !in DIACRITICS_ONLY) sb.append(c)
        }
        return sb.toString()
    }

    private fun normalizeChar(c: Char): Char? {
        if (c in TASHKEEL_OR_TATWEEL) return null
        return when (c) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ى', '\u06CC', '\u06D2' -> 'ي'
            'ة', '\u06BE', '\u06C1', '\u06C3' -> 'ه'
            'ؤ' -> 'و'
            'ئ' -> 'ي'
            '\u06A9' -> 'ك'
            '\uFDFA' -> ' ' // Sallallahu alayhi wa sallam ligature (ﷺ)
            '\uFDFB' -> ' ' // Jalla jalaluhu ligature
            else -> c
        }
    }

    /**
     * Stricter normalization for duplicate/parallel-narration checks:
     * removes diacritics, tatweel, invisible marks, and punctuation,
     * unifies alif/ya/ta-marbuta/hamza variants, and preserves exact word boundaries
     * without collapsing distinct letters like 'أ' vs 'و' or aggressive stemming.
     */
    fun normalizeForComparison(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val sb = StringBuilder(text.length)
        var lastSpace = true
        for (raw in text) {
            if (raw in TASHKEEL_OR_TATWEEL) continue
            val mapped = when (raw) {
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ى', '\u06CC', '\u06D2' -> 'ي'
                '\u06A9' -> 'ك'
                'ة', '\u06BE', '\u06C1', '\u06C3' -> 'ه'
                '\uFDFA', '\uFDFB' -> ' '
                else -> if (isTokenChar(raw)) raw.lowercaseChar() else ' '
            }
            if (mapped == ' ') {
                if (!lastSpace) {
                    sb.append(' ')
                    lastSpace = true
                }
            } else {
                sb.append(mapped)
                lastSpace = false
            }
        }
        return sb.toString().trim()
    }

    /**
     * Explicit 4-layer representation keeping original display text strictly separate
     * from normalized, extracted-matn, and search variants.
     */
    data class HadithTextLayers(
        val originalText: String,
        val normalizedText: String,
        val extractedMatn: String,
        val searchText: String
    )

    fun buildTextLayers(originalText: String, rawMatn: String?, rawIsnad: String? = null): HadithTextLayers {
        val norm = normalize(originalText)
        val cleanMatn = rawMatn?.trim().orEmpty().ifBlank { originalText.trim() }
        val searchCombined = buildString {
            append(norm)
            if (!rawIsnad.isNullOrBlank()) {
                append(' ')
                append(normalize(rawIsnad))
            }
        }.trim()
        return HadithTextLayers(
            originalText = originalText,
            normalizedText = norm,
            extractedMatn = cleanMatn,
            searchText = searchCombined
        )
    }

    private fun isTokenChar(c: Char): Boolean {
        return (c in '\u0621'..'\u064A') || (c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9')
    }

    fun normalize(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val sb = StringBuilder(text.length)
        var lastWasSpace = true
        for (raw in text) {
            val nc = normalizeChar(raw) ?: continue
            val mapped = if (isTokenChar(nc)) nc.lowercaseChar() else ' '
            if (mapped == ' ') {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            } else {
                sb.append(mapped)
                lastWasSpace = false
            }
        }
        return sb.toString().trim()
    }

    /**
     * Normalizes Arabic text while preserving an exact character-level mapping
     * back to indices in [original] so highlighting never drops or corrupts diacritics.
     */
    fun normalizeWithMapping(original: String): MappedNormalizedText {
        val sb = StringBuilder(original.length)
        val indices = IntArray(original.length)
        var outLen = 0
        var lastWasSpace = true

        for (i in original.indices) {
            val raw = original[i]
            val nc = normalizeChar(raw) ?: continue
            val mapped = if (isTokenChar(nc)) nc.lowercaseChar() else ' '
            if (mapped == ' ') {
                if (!lastWasSpace && outLen > 0) {
                    sb.append(' ')
                    indices[outLen++] = i
                    lastWasSpace = true
                }
            } else {
                sb.append(mapped)
                indices[outLen++] = i
                lastWasSpace = false
            }
        }
        if (outLen > 0 && sb[outLen - 1] == ' ') {
            outLen--
            sb.setLength(outLen)
        }
        return MappedNormalizedText(
            normalized = sb.toString(),
            normToOrigIndex = indices.copyOf(outLen)
        )
    }

    val NATURAL_STOP_WORDS = setOf(
        "ما", "هو", "هي", "هل", "عن", "في", "من", "الي", "علي", "ان", "او", "لا", "لم", "لن",
        "قد", "كان", "حديث", "احاديث", "الحديث", "الاحاديث", "اريد", "ابحث", "بحث", "فضل",
        "حكم", "اجر", "ثواب", "عقوبه", "قول", "قال", "رسول", "الله", "النبي", "صلي", "عليه",
        "وسلم", "رضي", "عنه", "عنها", "عنهم", "التي", "الذي", "الذين", "بين", "حول", "مع"
    )

    fun extractContentTokens(normalizedQuery: String): List<String> {
        val all = normalizedQuery.split(' ').filter { it.length >= 2 }
        val filtered = all.filter { it !in NATURAL_STOP_WORDS }
        return if (filtered.isNotEmpty()) filtered else all
    }

    fun stemArabicToken(token: String): String {
        var s = token
        if (s.length <= 3) return s
        val prefixes = listOf("وال", "بال", "كال", "فال", "لل", "ال", "و", "ف", "ب", "ك", "ل")
        for (p in prefixes) {
            if (s.startsWith(p) && s.length - p.length >= 3) {
                s = s.substring(p.length)
                break
            }
        }
        val suffixes = listOf("ات", "ون", "ين", "ان", "ها", "هم", "هن", "كم", "نا", "ه", "ي")
        for (suf in suffixes) {
            if (s.endsWith(suf) && s.length - suf.length >= 3) {
                s = s.substring(0, s.length - suf.length)
                break
            }
        }
        return s
    }

    /** Curated offline Arabic Islamic semantic concept & synonym graph (all tokens normalized). */
    private val CONCEPT_GROUPS: List<List<String>> = listOf(
        listOf("صدقه", "الصدقه", "تصدق", "يتصدق", "الزكاه", "زكاه", "انفق", "الانفاق", "صدقات"),
        listOf("صلاه", "الصلاه", "المسجد", "جماعه", "الركوع", "السجود", "صلي", "مصلي", "الخشوع"),
        listOf("صيام", "الصيام", "صوم", "رمضان", "صام", "يصوم", "سحور", "السحور", "افطار"),
        listOf("حج", "الحج", "عمره", "العمره", "كعبه", "الكعبه", "طواف", "الطواف", "احرام", "عرفه"),
        listOf("والدين", "الوالدين", "بر", "البر", "امك", "ابيك", "عقوق", "الابوين"),
        listOf("صبر", "الصبر", "بلاء", "البلاء", "مصيبه", "المصيبه", "احتساب", "احتسب", "صابر"),
        listOf("نيه", "النيه", "نيات", "النيات", "اخلاص", "الاخلاص", "نوي"),
        listOf("توبه", "التوبه", "استغفار", "الاستغفار", "استغفر", "تاب", "يتوب", "الندم"),
        listOf("ذكر", "الذكر", "دعاء", "الدعاء", "تسبيح", "سبحان", "استجابه", "دعا"),
        listOf("قران", "القران", "تلاوه", "التلاوه", "سوره", "ايه", "قراءه"),
        listOf("علم", "العلم", "علماء", "العلماء", "فقه", "الفقه", "تعلم", "طالب"),
        listOf("خلق", "الخلق", "اخلاق", "الاخلاق", "صدق", "الصدق", "حياء", "الحياء", "رفق", "الرفق", "امانه", "الامانه"),
        listOf("غضب", "الغضب", "تغضب", "حلم", "الحلم", "كظم"),
        listOf("غيبه", "الغيبه", "نميمه", "النميمه", "لسان", "اللسان", "بهتان"),
        listOf("جار", "الجار", "جاره", "جيران", "الجيران"),
        listOf("رحم", "الرحم", "صله", "ارحام", "الارحام", "قرابه"),
        listOf("ربا", "الربا", "بيع", "البيع", "تجاره", "التجاره", "دين", "الدين", "غش", "الغش"),
        listOf("نكاح", "النكاح", "زواج", "الزواج", "زوجه", "الزوجه", "اسره", "الاسره"),
        listOf("جنه", "الجنه", "فردوس", "الفردوس", "نعيم", "النعيم"),
        listOf("نار", "النار", "جهنم", "عذاب", "العذاب"),
        listOf("رزق", "الرزق", "بركه", "البركه", "مال", "المال", "غني", "الغني", "فقر", "الفقر"),
        listOf("حسد", "الحسد", "بغض", "البغض", "شحناء", "الشحناء"),
        listOf("تواضع", "التواضع", "كبر", "الكبر", "متكبر", "متواضع"),
        listOf("رحمه", "الرحمه", "يرحم", "ارحموا", "الرحماء", "شفقه"),
        listOf("وضوء", "الوضوء", "طهاره", "الطهاره", "طهور", "الطهور", "توضا"),
        listOf("قيام", "القيام", "تهجد", "التهجد", "وتر", "الوتر"),
        listOf("قدسي", "القدسي", "قدسيه", "القدسيه", "ربكم", "تعالي"),
        listOf("جنازه", "الجنازه", "ميت", "الميت", "قبر", "القبر", "موت", "الموت")
    )

    private val CONCEPT_LOOKUP: Map<String, Set<String>> by lazy {
        val map = HashMap<String, MutableSet<String>>()
        for (group in CONCEPT_GROUPS) {
            val stemsAndTerms = group.flatMap { listOf(it, stemArabicToken(it)) }.toSet()
            for (term in stemsAndTerms) {
                map.getOrPut(term) { mutableSetOf() }.addAll(group)
            }
        }
        map
    }

    fun expandSemanticConcepts(tokens: List<String>): Set<String> {
        val expanded = LinkedHashSet<String>()
        for (t in tokens) {
            val stem = stemArabicToken(t)
            CONCEPT_LOOKUP[t]?.let { expanded.addAll(it) }
            CONCEPT_LOOKUP[stem]?.let { expanded.addAll(it) }
        }
        expanded.removeAll(tokens.toSet())
        return expanded
    }
}
