package com.example.mishkat

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.data.search.ArabicNormalizer
import com.example.mishkat.data.search.NarratorNormalizer
import com.example.mishkat.data.search.SearchEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NarratorNormalizerTest {

    @Test
    fun `unifies arabic and english aliases for companions and tabi'in`() {
        val abuHurairahInputs = listOf(
            "أبو هريرة", "أبي هريرة", "أبا هريرة", "ابي هريره", "أبو هريرة رضي الله عنه",
            "أبي هريرة الدوسي", "Abu Hurairah", "Abu Huraira", "abuhurayrah", "huraira",
            "abu hurairah that the messenger of allah"
        )
        for (input in abuHurairahInputs) {
            assertEquals("Failed for: $input", "أبو هريرة", NarratorNormalizer.cleanDisplayNarrator(input))
        }

        val aishaInputs = listOf(
            "عائشة", "عائشة بنت أبي بكر", "عائشة أم المؤمنين", "عائشة زوج النبي صلى الله عليه وسلم",
            "عائشة أن النبي صلى الله عليه وسلم", "Aisha", "Aishah", "'Aishah", "a'isha", "isha"
        )
        for (input in aishaInputs) {
            assertEquals("Failed for: $input", "عائشة بنت أبي بكر", NarratorNormalizer.cleanDisplayNarrator(input))
        }

        assertEquals("عبد الله بن عباس", NarratorNormalizer.canonicalizeArabicNarrator("ابن عباس"))
        assertEquals("عبد الله بن عباس", NarratorNormalizer.canonicalizeArabicNarrator("عبد الله بن عباس"))
        assertEquals("عبد الله بن عباس", NarratorNormalizer.canonicalizeArabicNarrator("ابن عباس أن النبي صلى الله عليه وسلم"))

        assertEquals("عبد الله بن عمر", NarratorNormalizer.canonicalizeArabicNarrator("ابن عمر"))
        assertEquals("عبد الله بن عمر", NarratorNormalizer.canonicalizeArabicNarrator("عبد الله بن عمر"))
        assertEquals("عبد الله بن عمر", NarratorNormalizer.cleanDisplayNarrator("nafi from abdullah ibn umar that the messenger of allah"))

        assertEquals("عبد الله بن مسعود", NarratorNormalizer.canonicalizeArabicNarrator("ابن مسعود"))
        assertEquals("عبد الله بن مسعود", NarratorNormalizer.cleanDisplayNarrator("abdallah b. mas'ud"))

        assertEquals("أبو سعيد الخدري", NarratorNormalizer.canonicalizeArabicNarrator("أبي سعيد"))
        assertEquals("أبو سعيد الخدري", NarratorNormalizer.canonicalizeArabicNarrator("أبي سعيد الخدري"))
        assertEquals("أبو سعيد الخدري", NarratorNormalizer.cleanDisplayNarrator("abusa'id al-khudri"))

        assertEquals("أبو ذر الغفاري", NarratorNormalizer.canonicalizeArabicNarrator("أبي ذر"))
        assertEquals("أبو ذر الغفاري", NarratorNormalizer.cleanDisplayNarrator("abu dhar"))
        assertEquals("أبو ذر الغفاري", NarratorNormalizer.cleanDisplayNarrator("abudharr"))

        assertEquals("أبو الدرداء", NarratorNormalizer.canonicalizeArabicNarrator("أبي الدرداء"))
        assertEquals("أبو موسى الأشعري", NarratorNormalizer.canonicalizeArabicNarrator("أبي موسى"))
        assertEquals("أنس بن مالك", NarratorNormalizer.canonicalizeArabicNarrator("أنس عن النبي صلى الله عليه وسلم"))
        assertEquals("جابر بن عبد الله", NarratorNormalizer.canonicalizeArabicNarrator("جابر أن النبي صلى الله عليه وسلم"))
        assertEquals("عمرو بن شعيب", NarratorNormalizer.canonicalizeArabicNarrator("عمرو بن شعيب عن أبيه عن جده"))
        assertEquals("أم سلمة", NarratorNormalizer.cleanDisplayNarrator("um salama"))
        assertEquals("ميمونة بنت الحارث", NarratorNormalizer.cleanDisplayNarrator("maimuna"))
        assertEquals("أم عطية الأنصارية", NarratorNormalizer.cleanDisplayNarrator("umm 'atiyyah"))
    }

    @Test
    fun `preserves distinct companions with similar spellings`() {
        // Ubayy ibn Ka'b must remain أبي بن كعب, NOT أبو بن كعب
        assertEquals("أبي بن كعب", NarratorNormalizer.canonicalizeArabicNarrator("أبي بن كعب"))
        assertEquals("أبي بن كعب", NarratorNormalizer.cleanDisplayNarrator("ubayy bin ka'b"))

        // Abu Bakrah ath-Thaqafi must NOT merge into Abu Bakr as-Siddiq
        assertEquals("أبو بكرة الثقفي", NarratorNormalizer.cleanDisplayNarrator("abu bakra"))
        assertEquals("أبو بكرة الثقفي", NarratorNormalizer.cleanDisplayNarrator("abu bakrah"))
        assertEquals("أبو بكرة الثقفي", NarratorNormalizer.canonicalizeArabicNarrator("أبي بكرة"))
        assertEquals("أبو بكر الصديق", NarratorNormalizer.cleanDisplayNarrator("abu bakr"))
        assertEquals("أبو بكر الصديق", NarratorNormalizer.canonicalizeArabicNarrator("أبي بكر"))

        // Abdullah bin az-Zubair & Urwa bin az-Zubair must NOT merge into az-Zubair
        assertEquals("عبد الله بن الزبير", NarratorNormalizer.cleanDisplayNarrator("abdullah bin az-zubair"))
        assertEquals("عروة بن الزبير", NarratorNormalizer.cleanDisplayNarrator("urwa bin az-zubair"))
        assertEquals("الزبير بن العوام", NarratorNormalizer.cleanDisplayNarrator("zubair"))

        // Thabit must NOT merge into Thawban; Thawban's canonical title stays intact
        assertNull(NarratorNormalizer.cleanDisplayNarrator("thabit"))
        assertEquals("ثوبان مولى رسول الله", NarratorNormalizer.cleanDisplayNarrator("thawban"))
        assertEquals("ثوبان مولى رسول الله", NarratorNormalizer.canonicalizeArabicNarrator("ثوبان مولى رسول الله"))
    }

    @Test
    fun `blocks prophet muhammad divine and generic non-narrators`() {
        val blocked = listOf(
            "النبي", "النبي محمد", "النبي صلى الله عليه وسلم", "النبي ـ صلى الله عليه وسلم ـ",
            "رسول الله", "رسول الله صلى الله عليه وسلم", "محمد", "محمد بن عبد الله",
            "المصطفى", "أبو القاسم", "الله", "أبيه", "جده", "رجل", "امرأة",
            "god's messenger", "the prophet", "messenger of allah", "allah's messenger",
            "muhammad", "allah", "his father", "one of the wives of the prophet", "that the prophet said"
        )
        for (input in blocked) {
            assertNull("Must block non-narrator: $input", NarratorNormalizer.cleanDisplayNarrator(input))
        }
    }

    @Test
    fun `real catalog narrators index has zero prophet leaks and zero duplicate kunyas`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = SearchEngine(context)
        val narrators = engine.getNarratorsIndex()

        assertTrue("Expected populated narrators index", narrators.size > 40)

        // 1. Print top 60 for empirical verification
        println("=== TOP 60 CANONICAL NARRATORS (${narrators.size} total) ===")
        narrators.take(60).forEachIndexed { idx, n ->
            println("${idx + 1}. ${n.name} (${n.hadithCount})")
        }

        // 2. Zero Prophet/Salawat/generic entries
        val forbiddenExact = setOf("النبي", "النبي محمد", "رسول الله", "محمد", "الله", "ابيه", "جده", "رجل", "امراه", "امه")
        val leaked = narrators.filter { n ->
            val norm = ArabicNormalizer.normalize(n.name)
            norm in forbiddenExact ||
                norm.contains("صلي الله") ||
                norm.contains("النبي") ||
                (norm.contains("رسول الله") && norm != "ثوبان مولي رسول الله")
        }
        assertTrue(
            "Found forbidden Prophet/non-narrator entries: ${leaked.map { "${it.name} (${it.hadithCount})" }}",
            leaked.isEmpty()
        )

        // 3. Single canonical entry checks
        val hurairah = narrators.filter { it.name.contains("هريرة") || it.name.contains("هريره") }
        assertEquals("Duplicate Abu Hurairah entries: ${hurairah.map { "${it.name}(${it.hadithCount})" }}", 1, hurairah.size)
        assertEquals("أبو هريرة", hurairah.first().name)

        val aisha = narrators.filter { it.name.contains("عائشة") || it.name.contains("عايشة") }
        assertEquals("Duplicate Aisha entries: ${aisha.map { "${it.name}(${it.hadithCount})" }}", 1, aisha.size)
        assertEquals("عائشة بنت أبي بكر", aisha.first().name)

        val ibnAbbas = narrators.filter { it.name == "عبد الله بن عباس" || it.name == "ابن عباس" }
        assertEquals("Duplicate Ibn Abbas: ${ibnAbbas.map { it.name }}", 1, ibnAbbas.size)
        val ibnUmar = narrators.filter { it.name == "عبد الله بن عمر" || it.name == "ابن عمر" }
        assertEquals("Duplicate Ibn Umar: ${ibnUmar.map { it.name }}", 1, ibnUmar.size)
        val ibnMasud = narrators.filter { it.name == "عبد الله بن مسعود" || it.name == "ابن مسعود" }
        assertEquals("Duplicate Ibn Masud: ${ibnMasud.map { it.name }}", 1, ibnMasud.size)
        val abuSaid = narrators.filter { it.name == "أبو سعيد الخدري" || it.name == "أبي سعيد" || it.name == "أبو سعيد" }
        assertEquals("Duplicate Abu Said: ${abuSaid.map { it.name }}", 1, abuSaid.size)
        val abuDharr = narrators.filter { it.name == "أبو ذر الغفاري" || it.name == "أبي ذر" || it.name == "أبو ذر" }
        assertEquals("Duplicate Abu Dharr: ${abuDharr.map { it.name }}", 1, abuDharr.size)
        val abuMusa = narrators.filter { it.name == "أبو موسى الأشعري" || it.name == "أبي موسى" || it.name == "أبو موسى" }
        assertEquals("Duplicate Abu Musa: ${abuMusa.map { it.name }}", 1, abuMusa.size)
        assertEquals(1, narrators.count { it.name == "أبي بن كعب" })
        assertEquals(0, narrators.count { it.name == "أبو بن كعب" })

        // Abu Bakr & Abu Bakrah must both exist as separate narrators
        assertEquals(1, narrators.count { it.name == "أبو بكر الصديق" })
        assertEquals(1, narrators.count { it.name == "أبو بكرة الثقفي" })

        // 4. Zero duplicate "أبي X" alongside "أبو X" across the ENTIRE index (except أبي بن كعب)
        val namesSet = narrators.map { ArabicNormalizer.normalize(it.name) }.toSet()
        val abiDuplicates = narrators.filter { n ->
            val norm = ArabicNormalizer.normalize(n.name)
            norm.startsWith("ابي ") && !norm.startsWith("ابي بن ") &&
                ("ابو " + norm.removePrefix("ابي ")) in namesSet
        }
        assertTrue(
            "Found duplicate أبي/أبو entries: ${abiDuplicates.map { it.name }}",
            abiDuplicates.isEmpty()
        )
    }
}
