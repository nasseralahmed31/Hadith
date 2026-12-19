package com.example.mishkat

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.mishkat.ui.components.InteractiveHadithCopyControl
import com.example.mishkat.ui.components.ScreenClampedPopupPositionProvider
import com.example.mishkat.ui.theme.MishkatTheme
import com.example.mishkat.util.HadithCopyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class HadithCopyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val richHadith =
        "عَنْ عُمَرَ بْنِ الْخَطَّابِ رَضِيَ اللَّهُ عَنْهُ قَالَ: سَمِعْتُ رَسُولَ اللَّهِ ﷺ يَقُولُ:\n" +
            "«إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى!» — (١/1)."

    @Test
    fun `stripArabicTashkeel removes diacritics and quranic marks while keeping letters punctuation digits and spaces`() {
        val withQuranicMarks =
            "بِسْمِ اللَّهِ الرَّحْمٰنِ الرَّحِيمِ\u06D6 «إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ»\u06DA — رقم 123 (١٢٣)،\nسَطْرٌ جَدِيدٌ!"
        val stripped = HadithCopyHelper.stripArabicTashkeel(withQuranicMarks)

        // All base letters, punctuation, symbols, digits, whitespace, newlines must be preserved
        assertEquals(
            "بسم الله الرحمن الرحيم «إنما الأعمال بالنيات» — رقم 123 (١٢٣)،\nسطر جديد!",
            stripped
        )
        // Original string untouched
        assertTrue(withQuranicMarks.contains('\u064E'))
        assertTrue(withQuranicMarks.contains('\u06D6'))
        assertTrue(withQuranicMarks.contains('\u0670'))

        // Prophetic ligature ﷺ must survive
        val strippedHadith = HadithCopyHelper.stripArabicTashkeel(richHadith)
        assertTrue(strippedHadith.contains('ﷺ'))
        assertTrue(strippedHadith.contains("«إنما الأعمال بالنيات"))
        assertTrue(strippedHadith.contains("(١/1)."))
        assertTrue(strippedHadith.contains("\n"))
        assertFalse(strippedHadith.any { HadithCopyHelper.isArabicDiacriticOrQuranicMark(it) })
    }

    @Test
    fun `clipboard helper copies verbatim or stripped text without altering source`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        val withResult = HadithCopyHelper.copyHadithToClipboard(
            context = context,
            hadithBody = richHadith,
            withTashkeel = true,
            attributionSuffix = "\n\n— صحيح البخاري (#1)"
        )
        assertEquals(withResult, cm.primaryClip?.getItemAt(0)?.text?.toString())
        assertTrue(withResult.startsWith(richHadith))

        val withoutResult = HadithCopyHelper.copyHadithToClipboard(
            context = context,
            hadithBody = richHadith,
            withTashkeel = false,
            attributionSuffix = "\n\n— صحيح البخاري (#1)"
        )
        assertEquals(withoutResult, cm.primaryClip?.getItemAt(0)?.text?.toString())
        assertFalse(withoutResult.any { HadithCopyHelper.isArabicDiacriticOrQuranicMark(it) })
        assertTrue(withoutResult.endsWith("\n\n— صحيح البخاري (#1)"))
    }

    @Test
    fun `popup position provider flips below near top edge and clamps inside all screen bounds`() {
        val provider = ScreenClampedPopupPositionProvider(
            gapPx = 10,
            marginHorizontalPx = 16,
            safeTopPx = 40,
            safeBottomPx = 40
        )
        val window = IntSize(width = 1080, height = 2400)
        val popup = IntSize(width = 600, height = 360)

        // 1. Centered button with plenty of space -> ABOVE
        val mid = provider.calculatePosition(IntRect(480, 1200, 600, 1320), window, LayoutDirection.Rtl, popup)
        assertTrue(provider.placedAbove)
        assertTrue(mid.y + popup.height <= 1200 - 10)
        assertTrue(mid.x >= 16 && mid.x + popup.width <= window.width - 16)

        // 2. Near top edge -> flips BELOW
        val top = provider.calculatePosition(IntRect(480, 60, 600, 180), window, LayoutDirection.Rtl, popup)
        assertFalse(provider.placedAbove)
        assertTrue(top.y >= 180 + 10)
        assertTrue(top.y + popup.height <= window.height - 40)

        // 3. Far left edge -> clamped to left margin
        val left = provider.calculatePosition(IntRect(0, 1200, 80, 1280), window, LayoutDirection.Rtl, popup)
        assertEquals(16, left.x)

        // 4. Far right edge -> clamped to right margin
        val right = provider.calculatePosition(IntRect(1000, 1200, 1080, 1280), window, LayoutDirection.Rtl, popup)
        assertEquals(1080 - 600 - 16, right.x)

        // 5. Near bottom edge -> stays strictly above bottom safe margin
        val bottom = provider.calculatePosition(IntRect(480, 2300, 600, 2390), window, LayoutDirection.Rtl, popup)
        assertTrue(bottom.y + popup.height <= 2400 - 40)
    }

    @Test
    fun `single tap copies verbatim with tashkeel exactly once without opening popup`() {
        val copies = mutableListOf<Boolean>()
        composeTestRule.setContent {
            MishkatTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InteractiveHadithCopyControl(
                            onCopy = { withTashkeel -> copies.add(withTashkeel) },
                            modifier = Modifier.size(48.dp).testTag("test_copy_btn")
                        ) { _, _ -> Text("نسخ") }
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            down(center)
            advanceEventTime(60)
            up()
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf(true), copies)
        composeTestRule.onNodeWithTag("copy_options_popup").assertDoesNotExist()
    }

    @Test
    fun `long press opens menu and releasing outside cancels without copying`() {
        val copies = mutableListOf<Boolean>()
        composeTestRule.setContent {
            MishkatTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InteractiveHadithCopyControl(
                            onCopy = { withTashkeel -> copies.add(withTashkeel) },
                            modifier = Modifier.size(48.dp).testTag("test_copy_btn")
                        ) { _, _ -> Text("نسخ") }
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150L)
        }
        composeTestRule.mainClock.advanceTimeBy(650L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("copy_options_popup").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_option_with_tashkeel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_option_without_tashkeel").assertIsDisplayed()

        // Release directly on button (outside both popup options) -> CANCEL, zero copies
        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()

        assertTrue("Releasing outside options must cancel without copying", copies.isEmpty())
    }

    @Test
    fun `long press swipe to each option executes exactly once and respects tashkeel choice`() {
        val copies = mutableListOf<Boolean>()
        composeTestRule.setContent {
            MishkatTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InteractiveHadithCopyControl(
                            onCopy = { withTashkeel -> copies.add(withTashkeel) },
                            reduceMotion = true,
                            modifier = Modifier.size(48.dp).testTag("test_copy_btn")
                        ) { _, _ -> Text("نسخ") }
                    }
                }
            }
        }

        // Case 1: Long press then drag far outside options -> CANCEL (0 copies)
        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150L)
        }
        composeTestRule.mainClock.advanceTimeBy(650L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("copy_option_without_tashkeel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_option_with_tashkeel").assertIsDisplayed()

        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            moveTo(Offset(centerX + 500f, centerY + 500f))
            advanceEventTime(40)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.waitForIdle()
        assertTrue("Dragging far outside options must not copy", copies.isEmpty())

        // Case 2: Long press -> swipe straight UP into "نسخ الحديث بدون تشكيل" (lower row of popup placed above button) -> FALSE once
        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150L)
        }
        composeTestRule.mainClock.advanceTimeBy(650L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            // Popup bottom is 10.dp above button top (button center = 24.dp above button bottom)
            // Lower option ("بدون تشكيل") center = 86.dp above button center
            val swipeY = centerY - 86.dp.toPx()
            moveTo(Offset(centerX, swipeY))
            advanceEventTime(60)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        assertEquals("Swiping onto 'without tashkeel' should copy false once", listOf(false), copies)

        // Case 3: Long press -> swipe further UP into "نسخ الحديث مع التشكيل" (upper row of popup) -> TRUE once
        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150L)
        }
        composeTestRule.mainClock.advanceTimeBy(650L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            // Upper option ("مع التشكيل") center = 144.dp above button center
            val swipeY = centerY - 144.dp.toPx()
            moveTo(Offset(centerX, swipeY))
            advanceEventTime(60)
            up()
        }
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        assertEquals("Swiping onto 'with tashkeel' should copy true once", listOf(false, true), copies)

        // Case 4: Accessibility long-click -> tap WITHOUT tashkeel -> copies FALSE once
        composeTestRule.onNodeWithTag("test_copy_btn").performSemanticsAction(SemanticsActions.OnLongClick)
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("copy_option_without_tashkeel").performClick()
        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        assertEquals(listOf(false, true, false), copies)
    }

    @Test
    fun `drag beyond touch slop before long press cancels gesture without copying or opening popup`() {
        val copies = mutableListOf<Boolean>()
        composeTestRule.setContent {
            MishkatTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InteractiveHadithCopyControl(
                            onCopy = { withTashkeel -> copies.add(withTashkeel) },
                            modifier = Modifier.size(48.dp).testTag("test_copy_btn")
                        ) { _, _ -> Text("نسخ") }
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("test_copy_btn").performTouchInput {
            down(center)
            advanceEventTime(50)
            moveBy(Offset(0f, 180f)) // vertical scroll
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 150L)
            up()
        }
        composeTestRule.waitForIdle()

        assertTrue("Scroll gesture must not trigger copy", copies.isEmpty())
        composeTestRule.onNodeWithTag("copy_options_popup").assertDoesNotExist()
    }
}
