package com.example.mishkat.data.search

import com.example.mishkat.data.model.CatalogItem

/**
 * Single source of truth for canonicalizing Arabic & English narrator names across Mishkat.
 *
 * Guarantees:
 * 1. The Prophet Muhammad (ﷺ) and divine/generic references ("النبي", "رسول الله", "محمد", "الله", "أبيه", etc.)
 *    are NEVER listed as narrators.
 * 2. Case/spelling variants (e.g., "أبو هريرة" / "أبي هريرة" / "أبا هريرة" / "Abu Hurairah" / "abuhurayrah" / "huraira")
 *    always resolve to a single canonical name ("أبو هريرة").
 * 3. Short and full companion names (e.g., "عائشة" / "عائشة بنت أبي بكر", "ابن عباس" / "عبد الله بن عباس")
 *    always unify to the same canonical name.
 * 4. Distinct people with similar spellings are NEVER conflated:
 *    - "أبي بن كعب" (Ubayy ibn Ka'b) is strictly preserved and never converted to "أبو".
 *    - "أبو بكرة" (Abu Bakrah ath-Thaqafi) is kept distinct from "أبو بكر الصديق".
 *    - "عبد الله بن الزبير" and "عروة بن الزبير" are kept distinct from "الزبير بن العوام".
 *    - "ثابت" (Thabit al-Bunani) is kept distinct from "ثوبان مولى رسول الله".
 */
object NarratorNormalizer {

    private val tailStripRegex = Regex(
        """(?:\s+(?:رضي الله عن[هما]*|رحمه الله|رحمها الله|رحمهم الله|صلى الله عليه وسلم|عليه السلام|ـ\s*صلى الله عليه وسلم\s*ـ|زوج النبي|أم المؤمنين|عن النبي|أن النبي|ان النبي|عن رسول الله|أن رسول الله|ان رسول الله|عن أبيه|قال|قالت|سمعت|سألت|رأيت|أنه|انه|أنها|انها|يقول|تقول|بمعناه|في قوله|بهذه القصة|بهذا الحديث|بهذا|نحوه)|ﷺ).*$"""
    )

    private val headStripRegex = Regex(
        """^(?:و?حدثنا|و?حدثني|و?أخبرنا|و?أخبرني|و?أنبأنا|و?سمعت|و?قال|و?قالت|و?عن)\s+"""
    )

    private val arabicNarratorRegex = Regex(
        """عن\s+([\u0621-\u064A\sـ]{3,42}?)(?:\s+(?:رضي الله عن|قال|قالت|سمعت|أن النبي|ان النبي|عن النبي|أن رسول|ان رسول|زوج النبي|أنه|انه|أنها|انها|يقول|تقول|صلى الله|ـ|،|:)|$)"""
    )

    private val blockedNormalized: Set<String> = setOf(
        "النبي",
        "النبي محمد",
        "محمد",
        "محمد بن عبد الله",
        "المصطفي",
        "ابو القاسم",
        "ابي القاسم",
        "رسول الله",
        "رسول",
        "الله",
        "رب العالمين",
        "ابيه",
        "ابي",
        "امه",
        "اخيه",
        "عمه",
        "خاله",
        "جده",
        "جدته",
        "ابنه",
        "بنته",
        "زوجته",
        "امراته",
        "مولاه",
        "مولاها",
        "صاحبه",
        "رجل",
        "امراه",
        "شيخ",
        "فتي",
        "غلام",
        "بعض اصحاب النبي",
        "احد اصحاب النبي",
        "احدي ازواج النبي",
        "بعض ازواج النبي",
        "القوم",
        "الناس",
        "انه",
        "انها",
        "غير معروف",
        "نفسه",
        "قوله",
        "عبد الله",
        "عبدالله"
    )

    private val blockedPrefixes: List<String> = listOf(
        "ان رسول",
        "قال رسول",
        "عن رسول",
        "رسول الله",
        "ان النبي",
        "عن النبي",
        "قال النبي",
        "النبي ",
        "صلي الله",
        "احد اصحاب",
        "بعض اصحاب",
        "رجل من",
        "امراه من",
        "شيخ من",
        "رجل عن",
        "اصحاب النبي",
        "ازواج النبي"
    )

    /**
     * Exact normalized Arabic aliases -> Canonical Arabic display name.
     * Covers short names, genitive/accusative forms, kunyas, and common honorifics.
     */
    private val arabicCanonicalMap: Map<String, String> = mapOf(
        // Abu Hurairah
        "ابو هريره" to "أبو هريرة",
        "ابي هريره" to "أبو هريرة",
        "ابا هريره" to "أبو هريرة",
        "ابو هريره الدوسي" to "أبو هريرة",
        "ابي هريره الدوسي" to "أبو هريرة",
        "هريره" to "أبو هريرة",
        // Aisha
        "عايشه" to "عائشة بنت أبي بكر",
        "عايشه بنت ابي بكر" to "عائشة بنت أبي بكر",
        "عايشه بنت ابو بكر" to "عائشة بنت أبي بكر",
        "عايشه الصديقه" to "عائشة بنت أبي بكر",
        // Ibn Abbas
        "ابن عباس" to "عبد الله بن عباس",
        "عبد الله بن عباس" to "عبد الله بن عباس",
        "عبدالله بن عباس" to "عبد الله بن عباس",
        "ابي العباس عبد الله بن عباس" to "عبد الله بن عباس",
        // Ibn Umar
        "ابن عمر" to "عبد الله بن عمر",
        "عبد الله بن عمر" to "عبد الله بن عمر",
        "عبدالله بن عمر" to "عبد الله بن عمر",
        "عبد الله بن عمر بن الخطاب" to "عبد الله بن عمر",
        // Ibn Mas'ud
        "ابن مسعود" to "عبد الله بن مسعود",
        "عبد الله بن مسعود" to "عبد الله بن مسعود",
        "عبدالله بن مسعود" to "عبد الله بن مسعود",
        // Abdullah ibn Amr
        "عبد الله بن عمرو" to "عبد الله بن عمرو بن العاص",
        "عبد الله بن عمرو بن العاص" to "عبد الله بن عمرو بن العاص",
        "عبدالله بن عمرو" to "عبد الله بن عمرو بن العاص",
        "عبدالله بن عمرو بن العاص" to "عبد الله بن عمرو بن العاص",
        // Abdullah ibn az-Zubair & Abdullah ibn Zaid
        "عبد الله بن الزبير" to "عبد الله بن الزبير",
        "عبدالله بن الزبير" to "عبد الله بن الزبير",
        "ابن الزبير" to "عبد الله بن الزبير",
        "عبد الله بن زيد" to "عبد الله بن زيد",
        "عبدالله بن زيد" to "عبد الله بن زيد",
        // Anas
        "انس" to "أنس بن مالك",
        "انس بن مالك" to "أنس بن مالك",
        // Jabir ibn Abdullah
        "جابر" to "جابر بن عبد الله",
        "جابر بن عبد الله" to "جابر بن عبد الله",
        "جابر بن عبدالله" to "جابر بن عبد الله",
        // Abu Sa'id al-Khudri
        "ابو سعيد" to "أبو سعيد الخدري",
        "ابي سعيد" to "أبو سعيد الخدري",
        "ابا سعيد" to "أبو سعيد الخدري",
        "ابو سعيد الخدري" to "أبو سعيد الخدري",
        "ابي سعيد الخدري" to "أبو سعيد الخدري",
        // Abu Musa al-Ash'ari
        "ابو موسي" to "أبو موسى الأشعري",
        "ابي موسي" to "أبو موسى الأشعري",
        "ابو موسي الاشعري" to "أبو موسى الأشعري",
        "ابي موسي الاشعري" to "أبو موسى الأشعري",
        // Abu Dharr
        "ابو ذر" to "أبو ذر الغفاري",
        "ابي ذر" to "أبو ذر الغفاري",
        "ابو ذر الغفاري" to "أبو ذر الغفاري",
        "ابي ذر الغفاري" to "أبو ذر الغفاري",
        // Abu Bakrah (DISTINCT from Abu Bakr as-Siddiq!)
        "ابو بكره" to "أبو بكرة الثقفي",
        "ابي بكره" to "أبو بكرة الثقفي",
        "ابو بكره الثقفي" to "أبو بكرة الثقفي",
        "ابي بكره الثقفي" to "أبو بكرة الثقفي",
        // Abu Bakr
        "ابو بكر" to "أبو بكر الصديق",
        "ابي بكر" to "أبو بكر الصديق",
        "ابو بكر الصديق" to "أبو بكر الصديق",
        "ابي بكر الصديق" to "أبو بكر الصديق",
        // Abu Darda
        "ابو الدرداء" to "أبو الدرداء",
        "ابي الدرداء" to "أبو الدرداء",
        // Abu Umamah
        "ابو امامه" to "أبو أمامة الباهلي",
        "ابي امامه" to "أبو أمامة الباهلي",
        "ابو امامه الباهلي" to "أبو أمامة الباهلي",
        "ابي امامه الباهلي" to "أبو أمامة الباهلي",
        // Abu Qatadah
        "ابو قتاده" to "أبو قتادة",
        "ابي قتاده" to "أبو قتادة",
        "ابو قتاده الانصاري" to "أبو قتادة",
        "ابي قتاده الانصاري" to "أبو قتادة",
        // Abu Mas'ud
        "ابو مسعود" to "أبو مسعود الأنصاري",
        "ابي مسعود" to "أبو مسعود الأنصاري",
        "ابو مسعود البدري" to "أبو مسعود الأنصاري",
        "ابي مسعود البدري" to "أبو مسعود الأنصاري",
        "ابو مسعود الانصاري" to "أبو مسعود الأنصاري",
        "ابي مسعود الانصاري" to "أبو مسعود الأنصاري",
        // Abu Ayyub
        "ابو ايوب" to "أبو أيوب الأنصاري",
        "ابي ايوب" to "أبو أيوب الأنصاري",
        "ابو ايوب الانصاري" to "أبو أيوب الأنصاري",
        "ابي ايوب الانصاري" to "أبو أيوب الأنصاري",
        // Abu Talhah
        "ابو طلحه" to "أبو طلحة الأنصاري",
        "ابي طلحه" to "أبو طلحة الأنصاري",
        "ابو طلحه الانصاري" to "أبو طلحة الأنصاري",
        "ابي طلحه الانصاري" to "أبو طلحة الأنصاري",
        // Abu Shuraih
        "ابو شريح" to "أبو شريح الخزاعي",
        "ابي شريح" to "أبو شريح الخزاعي",
        "ابو شريح الخزاعي" to "أبو شريح الخزاعي",
        "ابي شريح الخزاعي" to "أبو شريح الخزاعي",
        // Abu Barzah
        "ابو برزه" to "أبو برزة الأسلمي",
        "ابي برزه" to "أبو برزة الأسلمي",
        "ابو برزه الاسلمي" to "أبو برزة الأسلمي",
        "ابي برزه الاسلمي" to "أبو برزة الأسلمي",
        // Abu Tha'labah
        "ابو ثعلبه" to "أبو ثعلبة الخشني",
        "ابي ثعلبه" to "أبو ثعلبة الخشني",
        "ابو ثعلبه الخشني" to "أبو ثعلبة الخشني",
        "ابي ثعلبه الخشني" to "أبو ثعلبة الخشني",
        // Abu Juhaifah, Abu Wa'il, Abu Hazim, Abu Burdah
        "ابو جحيفه" to "أبو جحيفة",
        "ابي جحيفه" to "أبو جحيفة",
        "ابو وايل" to "أبو وائل",
        "ابي وايل" to "أبو وائل",
        "ابو وائل" to "أبو وائل",
        "ابي وائل" to "أبو وائل",
        "شقيق" to "أبو وائل",
        "شقيق بن سلمه" to "أبو وائل",
        "ابو حازم" to "أبو حازم",
        "ابي حازم" to "أبو حازم",
        "ابو برده" to "أبو بردة",
        "ابي برده" to "أبو بردة",
        // Ubayy ibn Ka'b (MUST remain أُبَيّ not أبو!)
        "ابي بن كعب" to "أبي بن كعب",
        // Caliphs & Prominent Companions
        "عمر" to "عمر بن الخطاب",
        "عمر بن الخطاب" to "عمر بن الخطاب",
        "علي" to "علي بن أبي طالب",
        "علي بن ابي طالب" to "علي بن أبي طالب",
        "عثمان" to "عثمان بن عفان",
        "عثمان بن عفان" to "عثمان بن عفان",
        "الزبير" to "الزبير بن العوام",
        "الزبير بن العوام" to "الزبير بن العوام",
        "طلحه" to "طلحة بن عبيد الله",
        "طلحه بن عبيد الله" to "طلحة بن عبيد الله",
        "سعد" to "سعد بن أبي وقاص",
        "سعد بن ابي وقاص" to "سعد بن أبي وقاص",
        "عبد الرحمن بن عوف" to "عبد الرحمن بن عوف",
        "معاذ" to "معاذ بن جبل",
        "معاذ بن جبل" to "معاذ بن جبل",
        "بلال" to "بلال بن رباح",
        "بلال بن رباح" to "بلال بن رباح",
        "سلمان" to "سلمان الفارسي",
        "سلمان الفارسي" to "سلمان الفارسي",
        "عمار" to "عمار بن ياسر",
        "عمار بن ياسر" to "عمار بن ياسر",
        "خباب" to "خباب بن الأرت",
        "خباب بن الارت" to "خباب بن الأرت",
        "حذيفه" to "حذيفة بن اليمان",
        "حذيفه بن اليمان" to "حذيفة بن اليمان",
        "البراء" to "البراء بن عازب",
        "البراء بن عازب" to "البراء بن عازب",
        "المغيره" to "المغيرة بن شعبة",
        "مغيره" to "المغيرة بن شعبة",
        "المغيره بن شعبه" to "المغيرة بن شعبة",
        "مغيره بن شعبه" to "المغيرة بن شعبة",
        "جرير" to "جرير بن عبد الله",
        "جرير بن عبد الله" to "جرير بن عبد الله",
        "معاويه" to "معاوية بن أبي سفيان",
        "معاويه بن ابي سفيان" to "معاوية بن أبي سفيان",
        "ثوبان" to "ثوبان مولى رسول الله",
        "ثوبان مولي رسول الله" to "ثوبان مولى رسول الله",
        "بريده" to "بريدة بن الحصيب",
        "بريده بن الحصيب" to "بريدة بن الحصيب",
        "النعمان" to "النعمان بن بشير",
        "النعمان بن بشير" to "النعمان بن بشير",
        "سهل" to "سهل بن سعد",
        "سهل بن سعد" to "سهل بن سعد",
        "سهل بن سعد الساعدي" to "سهل بن سعد",
        "عباده بن الصامت" to "عبادة بن الصامت",
        "عقبه بن عامر" to "عقبة بن عامر",
        "عمران بن حصين" to "عمران بن حصين",
        "سمره" to "سمرة بن جندب",
        "سمره بن جندب" to "سمرة بن جندب",
        "سلمه بن الاكوع" to "سلمة بن الأكوع",
        "كعب بن مالك" to "كعب بن مالك",
        "عدي بن حاتم" to "عدي بن حاتم",
        "زيد بن ثابت" to "زيد بن ثابت",
        "زيد بن ارقم" to "زيد بن أرقم",
        "زيد بن خالد" to "زيد بن خالد الجهني",
        "زيد بن خالد الجهني" to "زيد بن خالد الجهني",
        "اسامه بن زيد" to "أسامة بن زيد",
        "معقل بن يسار" to "معقل بن يسار",
        "وايل بن حجر" to "وائل بن حجر",
        "شداد بن اوس" to "شداد بن أوس",
        "عوف بن مالك" to "عوف بن مالك",
        "جابر بن سمره" to "جابر بن سمرة",
        "رافع بن خديج" to "رافع بن خديج",
        "عبد الله بن مغفل" to "عبد الله بن مغفل",
        "عبد الله بن ابي اوفي" to "عبد الله بن أبي أوفى",
        "عبد الله بن جعفر" to "عبد الله بن جعفر",
        "حكيم بن حزام" to "حكيم بن حزام",
        "جندب" to "جندب بن عبد الله",
        "جندب بن عبد الله" to "جندب بن عبد الله",
        "الحسن بن علي" to "الحسن بن علي",
        "الحسين بن علي" to "الحسين بن علي",
        // Mothers of the Believers & Sahabiyat
        "ام سلمه" to "أم سلمة",
        "ام حبيبه" to "أم حبيبة",
        "ام هاني" to "أم هانئ",
        "ام عطيه" to "أم عطية الأنصارية",
        "ام عطيه الانصاريه" to "أم عطية الأنصارية",
        "اسماء" to "أسماء بنت أبي بكر",
        "اسماء بنت ابي بكر" to "أسماء بنت أبي بكر",
        "حفصه" to "حفصة بنت عمر",
        "حفصه بنت عمر" to "حفصة بنت عمر",
        "ميمونه" to "ميمونة بنت الحارث",
        "ميمونه بنت الحارث" to "ميمونة بنت الحارث",
        // Famous Tabi'in & Imams
        "الزهري" to "ابن شهاب الزهري",
        "ابن شهاب" to "ابن شهاب الزهري",
        "ابن شهاب الزهري" to "ابن شهاب الزهري",
        "نافع" to "نافع مولى ابن عمر",
        "نافع مولي ابن عمر" to "نافع مولى ابن عمر",
        "مالك" to "الإمام مالك",
        "الامام مالك" to "الإمام مالك",
        "مالك بن انس" to "الإمام مالك",
        "ابن سيرين" to "محمد بن سيرين",
        "محمد بن سيرين" to "محمد بن سيرين",
        "محمد بن المنكدر" to "محمد بن المنكدر",
        "جعفر بن محمد" to "جعفر بن محمد",
        "القاسم بن محمد" to "القاسم بن محمد",
        "سعيد بن المسيب" to "سعيد بن المسيب",
        "سعيد بن جبير" to "سعيد بن جبير",
        "عروه" to "عروة بن الزبير",
        "عروه بن الزبير" to "عروة بن الزبير",
        "سالم" to "سالم بن عبد الله",
        "سالم بن عبد الله" to "سالم بن عبد الله",
        "مسروق" to "مسروق بن الأجدع",
        "مسروق بن الاجدع" to "مسروق بن الأجدع",
        "طاوس" to "طاوس بن كيسان",
        "طاوس بن كيسان" to "طاوس بن كيسان",
        "عكرمه" to "عكرمة مولى ابن عباس",
        "عكرمه مولي ابن عباس" to "عكرمة مولى ابن عباس",
        "مجاهد" to "مجاهد بن جبر",
        "مجاهد بن جبر" to "مجاهد بن جبر",
        "قتاده" to "قتادة بن دعامة",
        "قتاده بن دعامه" to "قتادة بن دعامة",
        "عطاء" to "عطاء بن أبي رباح",
        "عطاء بن ابي رباح" to "عطاء بن أبي رباح",
        "الحسن" to "الحسن البصري",
        "الحسن البصري" to "الحسن البصري",
        "ابراهيم" to "إبراهيم النخعي",
        "ابراهيم النخعي" to "إبراهيم النخعي",
        "علقمه" to "علقمة بن قيس",
        "علقمه بن قيس" to "علقمة بن قيس",
        "الاسود" to "الأسود بن يزيد",
        "الاسود بن يزيد" to "الأسود بن يزيد",
        "عمرو بن شعيب" to "عمرو بن شعيب",
        "ابن جريج" to "ابن جريج",
        "ابي قلابه" to "أبو قلابة",
        "ابو قلابه" to "أبو قلابة",
        "ابي سلمه" to "أبو سلمة",
        "ابو سلمه" to "أبو سلمة",
        "ابي اسحاق" to "أبو إسحاق",
        "ابو اسحاق" to "أبو إسحاق",
        "ابي رافع" to "أبو رافع",
        "ابو رافع" to "أبو رافع"
    )

    /**
     * Ordered English -> Arabic companion/narrator rules.
     * Specific multi-word names ALWAYS come BEFORE short single-word fallbacks.
     * Distinct people (e.g., Abu Bakrah vs Abu Bakr, Abdullah/Urwa bin az-Zubair vs az-Zubair)
     * are explicitly ordered so shorter patterns never swallow them.
     */
    private val companionRules: List<Pair<Regex, String>> = listOf(
        // Abu Hurairah (incl. abuhurayrah, abu hurayra, huraira)
        Regex("""abu\s*hur[aeiy]+r+a[hy]?|\bhur[aeiy]+r+a[hy]?\b""") to "أبو هريرة",
        // Aisha (incl. 'aishah, a'isha, `a'isha, isha)
        Regex("""(?:^|[\s,'`])a['`]?i?sha[h]?\b|\bisha\b""") to "عائشة بنت أبي بكر",
        // Anas
        Regex("""\banas\s+(?:b\.|bin|ibn)\s+malik|\banas\b""") to "أنس بن مالك",
        // The Four Abdullahs & other Ibn X compounds (before standalone names)
        Regex("""ibn\s*[`']?abbas|abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+[`']?abbas""") to "عبد الله بن عباس",
        Regex("""ibn\s*[`']?umar|abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+[`']?umar""") to "عبد الله بن عمر",
        Regex("""ibn\s*[`']?mas[`']?ud|abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+mas[`']?ud""") to "عبد الله بن مسعود",
        Regex("""abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+[`']?amr""") to "عبد الله بن عمرو بن العاص",
        Regex("""abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+(?:az-|al-)?zubai?r|abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+(?:az-|al-)?zubayr""") to "عبد الله بن الزبير",
        Regex("""abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+za[iy]d""") to "عبد الله بن زيد",
        Regex("""abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+mughaffal""") to "عبد الله بن مغفل",
        Regex("""abd\s*[au]llah\s+(?:b\.|bin|ibn)\s+ja[`']?far""") to "عبد الله بن جعفر",
        // Urwa ibn az-Zubair BEFORE standalone Zubair
        Regex("""\burwah?\s+(?:b\.|bin|ibn)\s+(?:az-|al-)?zuba[iy]r|\burwah?\b""") to "عروة بن الزبير",
        // Abu Bakrah BEFORE Abu Bakr!
        Regex("""abu\s*bakrah?\b""") to "أبو بكرة الثقفي",
        Regex("""abu\s*bakr\b""") to "أبو بكر الصديق",
        // Jabir ibn Samurah BEFORE Jabir ibn Abdullah
        Regex("""jabir\s+(?:b\.|bin|ibn)\s+samurah?""") to "جابر بن سمرة",
        Regex("""jabir\s+(?:b\.|bin|ibn)\s+[`']?abd\s*[au]llah|\bjabir\b""") to "جابر بن عبد الله",
        // Abu Sa'id, Abu Musa, Abu Dharr (incl. abu dhar & abudharr)
        Regex("""abu\s*sa[`']?(?:id|eed)""") to "أبو سعيد الخدري",
        Regex("""abu\s*musa""") to "أبو موسى الأشعري",
        Regex("""abu\s*dharr?""") to "أبو ذر الغفاري",
        // Hasan/Husain ibn Ali BEFORE standalone Ali / al-Hasan
        Regex("""\bhasan\s+(?:b\.|bin|ibn)\s+ali""") to "الحسن بن علي",
        Regex("""\bhus[ae]in\s+(?:b\.|bin|ibn)\s+ali|\bhusayn\s+(?:b\.|bin|ibn)\s+ali""") to "الحسين بن علي",
        Regex("""\bali\s+(?:b\.|bin|ibn)\s+ab[iu]\s*talib|\bali\b""") to "علي بن أبي طالب",
        Regex("""\bumar\b""") to "عمر بن الخطاب",
        // Mothers of the Believers & Sahabiyat
        Regex("""umm?\s*salamah?""") to "أم سلمة",
        Regex("""umm?\s*habibah?""") to "أم حبيبة",
        Regex("""umm?\s*['`]?atiyy?a[h]?""") to "أم عطية الأنصارية",
        Regex("""umm?\s*hani""") to "أم هانئ",
        Regex("""\basma['`]?\b""") to "أسماء بنت أبي بكر",
        Regex("""\bhafsa[h]?\b""") to "حفصة بنت عمر",
        Regex("""\bma[iy]munah?\b""") to "ميمونة بنت الحارث",
        // Companions with Zaid (supporting both zaid and zayd)
        Regex("""usama[h]?\s+(?:b\.|bin|ibn)\s+za[iy]d""") to "أسامة بن زيد",
        Regex("""za[iy]d\s+(?:b\.|bin|ibn)\s+khalid""") to "زيد بن خالد الجهني",
        Regex("""za[iy]d\s+(?:b\.|bin|ibn)\s+thabit""") to "زيد بن ثابت",
        Regex("""za[iy]d\s+(?:b\.|bin|ibn)\s+arqam""") to "زيد بن أرقم",
        // Sahl ibn Sa'd BEFORE standalone Sa'd
        Regex("""sahl\s+(?:b\.|bin|ibn)\s+sa[`']?d|\bsahl\b""") to "سهل بن سعد",
        Regex("""sa[`']?d\s+(?:b\.|bin|ibn)\s+abi\s*waqqas|\bsa[`']?d\b""") to "سعد بن أبي وقاص",
        // Other prominent Companions
        Regex("""al-?bara['`]?\b""") to "البراء بن عازب",
        Regex("""hudha?y?fa[h]?""") to "حذيفة بن اليمان",
        Regex("""abu\s*qatada[h]?""") to "أبو قتادة",
        Regex("""\buthman\b""") to "عثمان بن عفان",
        Regex("""\bmu[`']?adh\b""") to "معاذ بن جبل",
        Regex("""\bsalman\b""") to "سلمان الفارسي",
        Regex("""\bbilal\b""") to "بلال بن رباح",
        Regex("""abu\s*mas[`']?ud""") to "أبو مسعود الأنصاري",
        Regex("""abu\s*ayyub""") to "أبو أيوب الأنصاري",
        Regex("""abu\s*darda""") to "أبو الدرداء",
        Regex("""abu\s*talha[h]?""") to "أبو طلحة الأنصاري",
        Regex("""abu\s*umamah?""") to "أبو أمامة الباهلي",
        Regex("""abu\s*shura[iy]h""") to "أبو شريح الخزاعي",
        Regex("""abu\s*barza[h]?""") to "أبو برزة الأسلمي",
        Regex("""abu\s*(?:tha|sa)[`']?labah?""") to "أبو ثعلبة الخشني",
        Regex("""abu\s*juh[aei]+fa[h]?""") to "أبو جحيفة",
        Regex("""abu\s*wa['`]?il|\bshaqiq\b""") to "أبو وائل",
        Regex("""abu\s*hazim""") to "أبو حازم",
        Regex("""abu\s*burda[h]?""") to "أبو بردة",
        Regex("""abu\s*salamah?""") to "أبو سلمة",
        Regex("""abu\s*qilaba[h]?""") to "أبو قلابة",
        Regex("""abu\s*ishaq""") to "أبو إسحاق",
        Regex("""abu\s*rafi[`']?""") to "أبو رافع",
        Regex("""al-?mughirah?|mughirah?\s+(?:b\.|bin|ibn)\s+shu[`']?bah?""") to "المغيرة بن شعبة",
        Regex("""jarir\s+(?:b\.|bin|ibn)\s+abd[au]llah|\bjarir\b""") to "جرير بن عبد الله",
        Regex("""ammar\s+(?:b\.|bin|ibn)\s+yasir""") to "عمار بن ياسر",
        Regex("""ubayy?\s+(?:b\.|bin|ibn)\s+ka[`']?b""") to "أبي بن كعب",
        Regex("""ubadah?\s+(?:b\.|bin|ibn)\s+as-?samit""") to "عبادة بن الصامت",
        Regex("""\bnu[`']?man\s+(?:b\.|bin|ibn)\s+bashir""") to "النعمان بن بشير",
        Regex("""\badiyy?\s+(?:b\.|bin|ibn)\s+hatim""") to "عدي بن حاتم",
        Regex("""\bmu[`']?awiyah?""") to "معاوية بن أبي سفيان",
        Regex("""\bka[`']?b\s+(?:b\.|bin|ibn)\s+malik""") to "كعب بن مالك",
        Regex("""\bthau?ban|\bthawban""") to "ثوبان مولى رسول الله",
        Regex("""\buqbah?\s+(?:b\.|bin|ibn)\s+amir""") to "عقبة بن عامر",
        Regex("""\bsamurah?\s+(?:b\.|bin|ibn)\s+jund[au]b|\bsamurah?\b""") to "سمرة بن جندب",
        Regex("""\bimran\s+(?:b\.|bin|ibn)\s+hus[ae]in|\bimran\s+(?:b\.|bin|ibn)\s+husayn""") to "عمران بن حصين",
        Regex("""\bma[`']?qil\s+(?:b\.|bin|ibn)\s+yasar""") to "معقل بن يسار",
        Regex("""\bwa[`']?il\s+(?:b\.|bin|ibn)\s+hujr""") to "وائل بن حجر",
        Regex("""\bsalamah?\s+(?:b\.|bin|ibn)\s+al-?akw""") to "سلمة بن الأكوع",
        Regex("""\bkhabbab\b""") to "خباب بن الأرت",
        Regex("""\bshaddad\s+(?:b\.|bin|ibn)\s+aws""") to "شداد بن أوس",
        Regex("""\bawf\s+(?:b\.|bin|ibn)\s+malik""") to "عوف بن مالك",
        Regex("""\bbura[iy]dah?\b""") to "بريدة بن الحصيب",
        Regex("""\bhakim\s+(?:b\.|bin|ibn)\s+hizam""") to "حكيم بن حزام",
        Regex("""\bjundub\b""") to "جندب بن عبد الله",
        Regex("""\brafi['`]?\s+(?:b\.|bin|ibn)\s+khadij""") to "رافع بن خديج",
        Regex("""\bzuba[iy]r\b""") to "الزبير بن العوام",
        Regex("""\btalhah?\b""") to "طلحة بن عبيد الله",
        Regex("""\babdur\s*rahman\s+(?:b\.|bin|ibn)\s+awf""") to "عبد الرحمن بن عوف",
        // Famous Tabi'in & Imams (kept AFTER companions so companion names in compound chains take precedence!)
        Regex("""\bibn\s*shihab|\baz-?zuhri|\bal-?zuhri""") to "ابن شهاب الزهري",
        Regex("""\bnafi[`']?\b""") to "نافع مولى ابن عمر",
        Regex("""muhammad\s+(?:b\.|bin|ibn)\s+(?:sirin|seereen)""") to "محمد بن سيرين",
        Regex("""muhammad\s+(?:b\.|bin|ibn)\s+(?:al-?)?munkadir""") to "محمد بن المنكدر",
        Regex("""ja['`]?far\s+(?:b\.|bin|ibn)\s+muhammad""") to "جعفر بن محمد",
        Regex("""(?:al-?)?qasim\s+(?:b\.|bin|ibn)\s+muhammad""") to "القاسم بن محمد",
        Regex("""sa[`']?(?:id|eed)\s+(?:b\.|bin|ibn)\s+(?:al-?)?musayy[ai]b""") to "سعيد بن المسيب",
        Regex("""sa[`']?(?:id|eed)\s+(?:b\.|bin|ibn)\s+jubai?r""") to "سعيد بن جبير",
        Regex("""amr\s+(?:b\.|bin|ibn)\s+(?:shu|suh)['`]?a[iy]b""") to "عمرو بن شعيب",
        Regex("""\bsalim\b""") to "سالم بن عبد الله",
        Regex("""\bmasruq\b""") to "مسروق بن الأجدع",
        Regex("""\btawus\b""") to "طاوس بن كيسان",
        Regex("""\bikrimah?\b""") to "عكرمة مولى ابن عباس",
        Regex("""\bmujahid\b""") to "مجاهد بن جبر",
        Regex("""\bqatadah?\b""") to "قتادة بن دعامة",
        Regex("""\bata['`]?\b""") to "عطاء بن أبي رباح",
        Regex("""\bal-?hasan\b""") to "الحسن البصري",
        Regex("""\bibrahim\b""") to "إبراهيم النخعي",
        Regex("""\balqama[h]?\b""") to "علقمة بن قيس",
        Regex("""\bal-?aswad\b""") to "الأسود بن يزيد",
        Regex("""\bibn\s*juraij|\bibn\s*jurayj""") to "ابن جريج",
        Regex("""\bmalik\b""") to "الإمام مالك"
    )

    private val blockedEnglishExact = setOf(
        "god's messenger", "god s messenger", "the prophet", "messenger of allah",
        "allah's messenger", "prophet", "muhammad", "allah", "his father", "none",
        "unknown", "she said", "she", "him", "that", "it is", "it was", "it has been",
        "he also", "the afore", "narrated", "one of the wives of the prophet",
        "abdur", "abu", "abu sa", "ibn", "abdullah", "'abdullah", "abd allah"
    )

    fun cleanArabicDisplayName(raw: String): String {
        var cleaned = ArabicNormalizer.stripTashkeelForDisplay(raw)
            .replace('ـ', ' ')
            .replace(tailStripRegex, "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', ':', '،', '.', 'ـ', '-', '"', '«', '»', '(', ')')
        // Strip leading narration verbs (up to twice, e.g., "قال: عن أبي هريرة")
        repeat(2) {
            cleaned = cleaned.replace(headStripRegex, "")
                .trim(' ', ':', '،', '.', 'ـ', '-', '"', '«', '»', '(', ')')
        }
        if (cleaned.length > 42) {
            cleaned = cleaned.take(42).substringBeforeLast(' ').trim()
        }
        return cleaned
    }

    fun isValidArabicNarrator(cleaned: String): Boolean {
        if (cleaned.length < 3) return false
        val norm = ArabicNormalizer.normalize(cleaned)
        if (norm.isBlank()) return false
        if (norm in blockedNormalized) return false
        if (blockedPrefixes.any { norm.startsWith(it) }) return false
        // Allow canonical companion names containing "مولى رسول الله" (e.g., Thawban)
        if (norm in arabicCanonicalMap) return true
        // Reject any residual Prophet/Salawat strings
        if (norm.contains("صلي الله") || norm.contains("رسول الله") || norm.contains("النبي")) {
            return false
        }
        val words = norm.split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 5) return false
        return cleaned.any { it in '\u0621'..'\u064A' }
    }

    private val compoundAndRegex = Regex(
        """\s+و(?=أبي\s|أبو\s|ابي\s|ابو\s|أبا\s|ابا\s|ابن\s|عبد\s|عائشة|عايشة|عمر\b|علي\b|عثمان|جابر|أنس|معاذ|زيد|أم\s)"""
    )

    /**
     * Unifies any cleaned Arabic narrator string to its single canonical form:
     * - Unwraps nested "X عن Y" chains to the innermost narrator Y.
     * - Unwraps compound "X وY" pairs to the primary narrator X (avoiding bogus "X وY" index entries).
     * - Checks blocked Prophet/non-narrator entries first.
     * - Checks exact companion/tabi'i aliases (e.g., "أبي هريرة" -> "أبو هريرة", "عائشة" -> "عائشة بنت أبي بكر").
     * - Converts generic Arabic genitive/accusative kunya "أبي <name>" / "أبا <name>" -> "أبو <name>"
     *   while strictly protecting "أبي بن كعب" (Ubayy ibn Ka'b).
     */
    fun canonicalizeArabicNarrator(rawCleaned: String): String? {
        var cleaned = cleanArabicDisplayName(rawCleaned)
        if (cleaned.contains(" عن ")) {
            cleaned = cleaned.substringAfterLast(" عن ").trim()
        }
        val compoundSplit = cleaned.split(compoundAndRegex)
        if (compoundSplit.size > 1) {
            cleaned = compoundSplit.first().trim()
        }
        if (!isValidArabicNarrator(cleaned)) return null

        val norm = ArabicNormalizer.normalize(cleaned)
        arabicCanonicalMap[norm]?.let { return it }

        // General kunya normalization: "أبي <X>" or "أبا <X>" -> "أبو <X>" (except "أبي بن ..." which is Ubayy!)
        val normalizedKunya = when {
            cleaned.startsWith("أبي ") && !cleaned.startsWith("أبي بن ") -> "أبو " + cleaned.removePrefix("أبي ")
            cleaned.startsWith("ابي ") && !cleaned.startsWith("ابي بن ") -> "أبو " + cleaned.removePrefix("ابي ")
            cleaned.startsWith("أبا ") -> "أبو " + cleaned.removePrefix("أبا ")
            cleaned.startsWith("ابا ") -> "أبو " + cleaned.removePrefix("ابا ")
            else -> cleaned
        }

        val normAfterKunya = ArabicNormalizer.normalize(normalizedKunya)
        arabicCanonicalMap[normAfterKunya]?.let { return it }

        return if (isValidArabicNarrator(normalizedKunya)) normalizedKunya else null
    }

    /**
     * Cleans/canonicalizes a raw narrator string displayed on Hadith cards/details.
     * Returns null for the Prophet (ﷺ), Allah, or non-narrator fragments.
     */
    fun cleanDisplayNarrator(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        if (trimmed.any { it in '\u0621'..'\u064A' }) {
            return canonicalizeArabicNarrator(trimmed)
        }
        val lower = trimmed.lowercase().replace(Regex("""\s+"""), " ").trim()
        if (lower in blockedEnglishExact ||
            lower.startsWith("that the ") ||
            lower == "the messenger of allah" ||
            lower == "messenger of god" ||
            lower.startsWith("that his father") ||
            lower.endsWith("'s father")
        ) {
            return null
        }
        for ((regex, arabicName) in companionRules) {
            if (regex.containsMatchIn(lower)) return arabicName
        }
        return null
    }

    fun resolveFromCatalogItem(item: CatalogItem): String? {
        cleanDisplayNarrator(item.nar)?.let { return it }

        val source = item.isnad.ifBlank { item.txt.take(160) }
        if (source.isNotBlank()) {
            val stripped = ArabicNormalizer.stripTashkeelForDisplay(source)
            val matches = arabicNarratorRegex.findAll(stripped).toList()
            for (match in matches.asReversed()) {
                val candidate = canonicalizeArabicNarrator(match.groupValues[1])
                if (candidate != null) return candidate
            }
        }
        return null
    }
}
