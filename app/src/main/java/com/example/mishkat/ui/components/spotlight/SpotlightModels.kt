package com.example.mishkat.ui.components.spotlight

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.NoteAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.ui.graphics.vector.ImageVector

enum class SpotlightScreen {
    HOME,
    ENCYCLOPEDIA_COLLECTIONS,
    ENCYCLOPEDIA_TOPICS,
    SEARCH,
    SAVED,
    MORE,
    HADITH_DETAIL
}

data class SpotlightStep(
    val key: String,
    val screen: SpotlightScreen,
    val sectionBadge: String,
    val title: String,
    val subtitle: String = "",
    val description: String = "",
    val bullets: List<String> = emptyList(),
    val icon: ImageVector,
    val cornerRadiusDp: Float = 20f,
    val requiresTarget: Boolean = true
) {
    /** Unified 1:1 anchor key shared between the spotlight cutout and this explanation card. */
    val targetKey: String get() = key
}

/**
 * Target keys registered via `Modifier.spotlightTarget(key, cornerRadiusDp)`.
 */
object SpotlightKeys {
    // Welcome Modal Card (Step 01)
    const val WELCOME_INTRO = "welcome_intro"

    // Phase 1: Home
    const val HOME_SEARCH_HERO = "home_search_hero"
    const val HOME_CONTINUE = "home_continue"
    const val HOME_WIRD = "home_wird"
    const val HOME_DAILY_HADITH = "home_daily_hadith"
    const val HOME_QUICK_ENCYCLOPEDIA = "home_quick_encyclopedia"
    const val HOME_SAVED_SUMMARY = "home_saved_summary"

    // Phase 2: Encyclopedia — Collections (7..10)
    const val ENC_STATS = "enc_stats"
    const val ENC_MODE_TOGGLE = "enc_mode_toggle"
    const val ENC_QUDSI_NARRATORS = "enc_qudsi_narrators"
    const val ENC_FIRST_COLLECTION = "enc_first_collection"

    // Phase 3: Encyclopedia — Topics (11..12)
    const val ENC_TOPIC_SEARCH_LAST = "enc_topic_search_last"
    const val ENC_TOPIC_GRID = "enc_topic_grid"

    // Phase 4: Search (13..14)
    const val SEARCH_BAR_SCOPE = "search_bar_scope"
    const val SEARCH_SUGGESTIONS = "search_suggestions"

    // Phase 5: Saved / Library (15..16)
    const val SAVED_QUICK_MODULES = "saved_quick_modules"
    const val SAVED_TABS_BAR = "saved_tabs_bar"

    // Phase 6: More (17)
    const val MORE_PROGRESS_SETTINGS = "more_progress_settings"

    // Phase 7: Hadith Detail (5 Stations)
    const val DETAIL_READING_CONTROLS = "detail_reading_controls"
    const val DETAIL_HEADER_GRADE_READ = "detail_header_grade_read"
    const val DETAIL_ACTION_BAR = "detail_action_bar"
    const val DETAIL_EXPLANATION_TAKHRIJ = "detail_explanation_takhrij"
    const val DETAIL_NOTES_RELATED = "detail_notes_related"
}

object MishkatSpotlightSteps {
    val all: List<SpotlightStep> = listOf(
        // Opening Welcome Modal Card (Step 01)
        SpotlightStep(
            key = SpotlightKeys.WELCOME_INTRO,
            screen = SpotlightScreen.HOME,
            sectionBadge = "مقدمة تعريفية",
            title = "مرحباً بك في مشكاة",
            subtitle = "موسوعة الحديث النبوي الشريف المتكاملة دون إنترنت",
            bullets = listOf(
                "47,159 حديثاً نبوياً من 18 مصنفاً معتمداً.",
                "توثيق علمي لدرجة كل حديث (صحيح، حسن، ضعيف) مع الشرح والتخريج.",
                "محرك بحث فائق السرعة، ورد حديثي يومي، ومكتبة شخصية لحفظ فوائدك."
            ),
            icon = Icons.Rounded.Verified,
            cornerRadiusDp = 24f,
            requiresTarget = false
        ),

        // Phase 1: Home
        SpotlightStep(
            key = SpotlightKeys.HOME_SEARCH_HERO,
            screen = SpotlightScreen.HOME,
            sectionBadge = "الرئيسية",
            title = "البحث الحديثي",
            description = "ابحث بدقة وسرعة في 47,159 حديثاً نبوياً عبر المتن أو الراوي أو الإسناد دون الحاجة للإنترنت.",
            icon = Icons.Rounded.Search,
            cornerRadiusDp = 24f
        ),
        SpotlightStep(
            key = SpotlightKeys.HOME_CONTINUE,
            screen = SpotlightScreen.HOME,
            sectionBadge = "الرئيسية",
            title = "متابعة القراءة والتصفح",
            description = "استأنف القراءة مباشرة من آخر موضع توقفت عنده في أي كتاب أو تصنيف بكل سهولة.",
            icon = Icons.Rounded.AutoStories,
            cornerRadiusDp = 20f
        ),
        SpotlightStep(
            key = SpotlightKeys.HOME_WIRD,
            screen = SpotlightScreen.HOME,
            sectionBadge = "الرئيسية",
            title = "وردي الحديثي",
            description = "التزم بوردك اليومي من الأحاديث النبوية، وراقب نسبة إنجازك وسلسلة مواظبتك.",
            icon = Icons.Rounded.WbSunny,
            cornerRadiusDp = 20f
        ),
        SpotlightStep(
            key = SpotlightKeys.HOME_DAILY_HADITH,
            screen = SpotlightScreen.HOME,
            sectionBadge = "الرئيسية",
            title = "حديث اليوم",
            description = "حديث مختار يتجدد يومياً مع تخريجه ودرجته وشرحه الميسر، مع إمكانية نسخه أو مشاركته كبطاقة.",
            icon = Icons.Rounded.Today,
            cornerRadiusDp = 20f
        ),
        SpotlightStep(
            key = SpotlightKeys.HOME_QUICK_ENCYCLOPEDIA,
            screen = SpotlightScreen.HOME,
            sectionBadge = "الرئيسية",
            title = "الوصول السريع للموسوعة",
            description = "اختصارات سريعة للوصول إلى المصنفات الـ 18، الموضوعات، الأحاديث القدسية، وفهرس الرواة.",
            icon = Icons.Rounded.GridView,
            cornerRadiusDp = 20f
        ),
        SpotlightStep(
            key = SpotlightKeys.HOME_SAVED_SUMMARY,
            screen = SpotlightScreen.HOME,
            sectionBadge = "الرئيسية",
            title = "المفضلة والمحفوظات",
            description = "اجمع أحاديثك المفضلة، علاماتك المرجعية، وملاحظاتك الشخصية في مكان واحد.",
            icon = Icons.Rounded.Bookmark,
            cornerRadiusDp = 20f
        ),

        // Phase 2: Encyclopedia — Collections (7..10)
        SpotlightStep(
            key = SpotlightKeys.ENC_STATS,
            screen = SpotlightScreen.ENCYCLOPEDIA_COLLECTIONS,
            sectionBadge = "الموسوعة • المصنفات",
            title = "لوحة إحصائيات الموسوعة",
            description = "اطّلع بنظرة سريعة على إجمالي أحاديث الموسوعة وتوزيع درجاتها العلمية (صحيح، حسن، ضعيف) مع إمكانية التصفية المباشرة.",
            icon = Icons.Rounded.Analytics,
            cornerRadiusDp = 20f
        ),
        SpotlightStep(
            key = SpotlightKeys.ENC_MODE_TOGGLE,
            screen = SpotlightScreen.ENCYCLOPEDIA_COLLECTIONS,
            sectionBadge = "الموسوعة • المصنفات",
            title = "شريط التبديل (المصنفات 18 / الموضوعات)",
            description = "بدّل بسهولة بين تصفح الكتب الـ 18 المعتمدة أو استعراض الأحاديث مصنفة حسب الموضوعات.",
            icon = Icons.Rounded.Explore,
            cornerRadiusDp = 16f
        ),
        SpotlightStep(
            key = SpotlightKeys.ENC_QUDSI_NARRATORS,
            screen = SpotlightScreen.ENCYCLOPEDIA_COLLECTIONS,
            sectionBadge = "الموسوعة • المصنفات",
            title = "بطاقتا القدسية والرواة",
            description = "تصفح الأحاديث القدسية في قسم مستقل، أو استعرض أحاديث كل صحابي عبر فهرس الرواة.",
            icon = Icons.Rounded.AutoAwesome,
            cornerRadiusDp = 18f
        ),
        SpotlightStep(
            key = SpotlightKeys.ENC_FIRST_COLLECTION,
            screen = SpotlightScreen.ENCYCLOPEDIA_COLLECTIONS,
            sectionBadge = "الموسوعة • المصنفات",
            title = "أول بطاقة كتاب في القائمة",
            description = "ادخل إلى أي مصنف لتصفح أبوابه، وتابع شريط إنجازك ونسبة قراءتك لكل كتاب.",
            icon = Icons.AutoMirrored.Rounded.MenuBook,
            cornerRadiusDp = 18f
        ),

        // Phase 3: Encyclopedia — Topics (11..12)
        SpotlightStep(
            key = SpotlightKeys.ENC_TOPIC_SEARCH_LAST,
            screen = SpotlightScreen.ENCYCLOPEDIA_TOPICS,
            sectionBadge = "الموسوعة • الموضوعات",
            title = "البحث في الموضوعات",
            description = "ابحث عن أي موضوع فقهي أو تربوي بسرعة، ويظهر أسفله اختصار آخر موضوع تمت زيارته عند تصفحه.",
            icon = Icons.Rounded.Search,
            cornerRadiusDp = 18f
        ),
        SpotlightStep(
            key = SpotlightKeys.ENC_TOPIC_GRID,
            screen = SpotlightScreen.ENCYCLOPEDIA_TOPICS,
            sectionBadge = "الموسوعة • الموضوعات",
            title = "شبكة البطاقات الموضوعية الرئيسية",
            description = "اختر أي موضوع رئيسي لتظهر لك موضوعاته الفرعية في الأسفل، وتصفح أحاديثه مرتبة بدقة.",
            icon = Icons.Rounded.Category,
            cornerRadiusDp = 18f
        ),

        // Phase 4: Search (13..14)
        SpotlightStep(
            key = SpotlightKeys.SEARCH_BAR_SCOPE,
            screen = SpotlightScreen.SEARCH,
            sectionBadge = "البحث",
            title = "البحث والنطاق والتصفية",
            description = "ابحث باللفظ أو المعنى أو رقم الحديث، وحدد نطاق البحث وصفّ النتائج حسب المصنف أو الراوي أو درجة الحديث.",
            icon = Icons.Rounded.Tune,
            cornerRadiusDp = 18f
        ),
        SpotlightStep(
            key = SpotlightKeys.SEARCH_SUGGESTIONS,
            screen = SpotlightScreen.SEARCH,
            sectionBadge = "البحث",
            title = "اقتراحات البحث الذكي",
            description = "استكشف أشهر الأحاديث والموضوعات بنقرة واحدة من خلال الاقتراحات الذكية الجاهزة.",
            icon = Icons.Rounded.Search,
            cornerRadiusDp = 16f
        ),

        // Phase 5: Saved / Library (15..16)
        SpotlightStep(
            key = SpotlightKeys.SAVED_QUICK_MODULES,
            screen = SpotlightScreen.SAVED,
            sectionBadge = "مكتبتي",
            title = "أدوات التنظيم والحفظ والنسخ",
            description = "رتّب أحاديثك في مجموعات ووسوم خاصة، راجع ما حفظته، واحفظ نسخة احتياطية لبياناتك في أي وقت.",
            icon = Icons.Rounded.CollectionsBookmark,
            cornerRadiusDp = 18f
        ),
        SpotlightStep(
            key = SpotlightKeys.SAVED_TABS_BAR,
            screen = SpotlightScreen.SAVED,
            sectionBadge = "مكتبتي",
            title = "شريط التبويبات",
            description = "تنقّل بسهولة بين أحاديثك المفضلة، علاماتك المرجعية، سجل تصفحك، وملاحظاتك الشخصية.",
            icon = Icons.Rounded.LocalLibrary,
            cornerRadiusDp = 16f
        ),

        // Phase 6: More (17)
        SpotlightStep(
            key = SpotlightKeys.MORE_PROGRESS_SETTINGS,
            screen = SpotlightScreen.MORE,
            sectionBadge = "المزيد",
            title = "قسم التقدم والإعدادات",
            description = "عدّل هدفك اليومي في القراءة، وخصّص المظهر والخطوط والتشكيل وإشعارات التذكير بما يناسبك.",
            icon = Icons.Outlined.Settings,
            cornerRadiusDp = 18f
        ),

        // Phase 7: Hadith Detail (5 Precise Stations)
        SpotlightStep(
            key = SpotlightKeys.DETAIL_READING_CONTROLS,
            screen = SpotlightScreen.HADITH_DETAIL,
            sectionBadge = "تفاصيل الحديث • 1/5",
            title = "تخصيص عرض النص النبوي",
            description = "تحكم بإظهار أو إخفاء التشكيل والسند بلمسة واحدة، وكبّر أو صغّر حجم الخط ليناسب راحتك في القراءة.",
            icon = Icons.Rounded.Tune,
            cornerRadiusDp = 16f
        ),
        SpotlightStep(
            key = SpotlightKeys.DETAIL_HEADER_GRADE_READ,
            screen = SpotlightScreen.HADITH_DETAIL,
            sectionBadge = "تفاصيل الحديث • 2/5",
            title = "التحقيق العلمي وحالة القراءة",
            description = "اعرف درجة الحديث (صحيح، حسن، ضعيف) واسم المُخرِّج بنظرة واحدة، وتابع حالة إتمام قراءتك للحديث.",
            icon = Icons.Rounded.Verified,
            cornerRadiusDp = 14f
        ),
        SpotlightStep(
            key = SpotlightKeys.DETAIL_ACTION_BAR,
            screen = SpotlightScreen.HADITH_DETAIL,
            sectionBadge = "تفاصيل الحديث • 3/5",
            title = "أدوات التفاعل والمشاركة السريعة",
            bullets = listOf(
                "النسخ: نسخ متن الحديث وتخريجه ودرجته.",
                "المشاركة: مشاركة الحديث كنص أو بطاقة صورة أنيقة.",
                "المفضلة (القلب): حفظ الحديث في مفضلتك.",
                "المجموعات (المجلد): إضافة الحديث لمجموعاتك الخاصة.",
                "العلامة المرجعية: تثبيت موضع قراءتك للرجوع السريع."
            ),
            icon = Icons.Rounded.TouchApp,
            cornerRadiusDp = 16f
        ),
        SpotlightStep(
            key = SpotlightKeys.DETAIL_EXPLANATION_TAKHRIJ,
            screen = SpotlightScreen.HADITH_DETAIL,
            sectionBadge = "تفاصيل الحديث • 4/5",
            title = "الشرح الميسر والتخريج",
            description = "افتح شرح الحديث ومعاني ألفاظه، واطّلع على الكتاب والباب ورقم الحديث وسلسلة الإسناد.",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            cornerRadiusDp = 18f
        ),
        SpotlightStep(
            key = SpotlightKeys.DETAIL_NOTES_RELATED,
            screen = SpotlightScreen.HADITH_DETAIL,
            sectionBadge = "تفاصيل الحديث • 5/5",
            title = "دوّن فوائدك وتصفح الروايات المشابهة",
            description = "اكتب خواطرك وفوائدك العلمية على الحديث، واستكشف الأحاديث والروايات المرتبطة به في اللفظ أو المعنى.",
            icon = Icons.Rounded.NoteAlt,
            cornerRadiusDp = 18f
        )
    )
}
