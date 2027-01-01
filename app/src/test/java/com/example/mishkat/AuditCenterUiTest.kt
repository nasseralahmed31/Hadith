package com.example.mishkat

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import com.example.mishkat.data.audit.*
import com.example.mishkat.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuditCenterUiTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @org.junit.Before
    fun skipSpotlightTour() {
        composeTestRule.runOnUiThread {
            val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
            vm.setHasSeenSpotlightTour(true)
            if (vm.spotlightController.isActive) vm.spotlightController.skip()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `normal bottom nav hides admin audit and 7 taps on version opens AuditCenter`() {
        composeTestRule.waitForIdle()
        // Normal user does NOT see audit center in bottom nav
        assertEquals(0, composeTestRule.onAllNodesWithTag("nav_tab_audit_center").fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithTag("audit_center_screen").fetchSemanticsNodes().size)

        // Navigate More -> Settings -> 7 taps on version row
        composeTestRule.onNodeWithTag("nav_tab_more").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("more_screen").performScrollToNode(hasTestTag("more_settings_btn"))
        composeTestRule.onNodeWithTag("more_settings_btn").performClick()
        composeTestRule.waitForIdle()

        val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
        composeTestRule.onNodeWithTag("settings_version_row").performScrollTo().let { node ->
            repeat(7) {
                node.performClick()
            }
        }
        composeTestRule.waitForIdle()
        assertEquals("audit_center", vm.currentTab)
        composeTestRule.onNodeWithTag("audit_center_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audit_run_full_btn").assertIsDisplayed()
    }

    @Test
    fun `audit center renders snapshot stats switches tabs and filters cleanly`() {
        composeTestRule.waitForIdle()
        val vm = ViewModelProvider(composeTestRule.activity)[MainViewModel::class.java]
        val sampleSnap = AuditReportSnapshot(
            snapshotId = "ui_test_snap",
            generatedAtMs = System.currentTimeMillis(),
            scanDurationMs = 123L,
            isPartial = false,
            scannedSections = AuditSection.entries.toList(),
            inventory = HadithInventoryStats(
                totalRecords = 47159,
                distinctUids = 47159,
                distinctCollections = 18,
                totalPages = 993,
                uniqueExactTexts = 47138,
                uniqueNormalizedTexts = 47095
            ),
            narrators = NarratorAuditStats(
                uniqueCanonicalNarrators = 1200,
                totalRawNameStrings = 7638,
                totalIsnadMentions = 50000,
                totalLinkedHadithRecords = 32844
            ),
            severityCounts = mapOf(
                AuditSeverity.CRITICAL to 0,
                AuditSeverity.HIGH to 56,
                AuditSeverity.MEDIUM to 21,
                AuditSeverity.LOW to 10,
                AuditSeverity.SCHOLARLY_REVIEW to 120
            )
        )
        vm.auditStorage.saveSnapshot(sampleSnap)
        composeTestRule.runOnUiThread {
            vm.openAuditCenterScreen()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("audit_center_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("audit_stat_total_records").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audit_export_csv_btn").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("audit_tab_narrators").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audit_tab_duplicates").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("audit_tab_repairs").performScrollTo().performClick()
        composeTestRule.waitForIdle()
    }
}
