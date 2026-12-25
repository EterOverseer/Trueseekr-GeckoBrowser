package com.example

import com.example.browser.BrowserActionId
import com.example.browser.BrowserActionRegistry
import com.example.browser.BrowserBarBlock
import com.example.browser.BrowserBarDesignConfig
import com.example.browser.BrowserCustomLayoutConfig
import com.example.browser.ProcessCometRingState
import com.example.browser.computeProcessCometRingState
import com.example.process.ProcessCenterUiState
import com.example.process.ProcessJobRecord
import com.example.process.ProcessJobStatus
import com.example.process.ProcessJobType
import com.example.ui.components.FloatingMediaControllerState
import com.example.ui.components.FloatingMediaState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingMediaAndCometRingUnitTest {

    @Test
    fun `untouched old v2 default migrates to new defaults while customized layouts stay intact`() {
        val untouchedOldV2 =
            "v2|b=back,forward,home,tabs,process_center,menu|m=save_manga,library,extensions,process_center,bookmarks,history,downloads,desktop_mode,adblock,settings|sp=back:back,forward:forward,home:home,tabs:tabs,process_center:process_center,menu:menu|lp=back:none,forward:none,home:none,tabs:none,process_center:none,menu:none"

        val migrated = BrowserCustomLayoutConfig.decodeWithReport(untouchedOldV2)
        assertTrue(migrated.migratedFromLegacy)
        assertEquals(BrowserActionRegistry.defaultBottomBarIds, migrated.config.bottomBarIds)
        assertEquals(BrowserActionId.PROCESS_CENTER.id, migrated.config.longPressActionFor(BrowserActionId.MENU.id))
        assertEquals(BrowserActionId.NONE.id, migrated.config.longPressActionFor(BrowserActionId.MEDIA_PLAYER.id))

        // Customized long press on MENU (explicitly NONE via different button order or custom LP) stays untouched
        val customizedOrder =
            "v2|b=back,home,forward,tabs,process_center,menu|m=process_center,settings|sp=back:back,home:home,forward:forward,tabs:tabs,process_center:process_center,menu:menu|lp=back:none,home:none,forward:none,tabs:none,process_center:none,menu:none"
        val orderReport = BrowserCustomLayoutConfig.decodeWithReport(customizedOrder)
        assertFalse(orderReport.migratedFromLegacy)
        assertEquals(
            listOf("back", "home", "forward", "tabs", "process_center", "menu"),
            orderReport.config.bottomBarIds,
        )
        assertEquals(BrowserActionId.NONE.id, orderReport.config.longPressActionFor(BrowserActionId.MENU.id))

        // Customized display mode on old default layout is preserved verbatim (NOT migrated)
        val customizedDisplayMode =
            "v2|b=back,forward,home,tabs,process_center,menu|m=process_center,settings|sp=back:back,forward:forward,home:home,tabs:tabs,process_center:process_center,menu:menu|lp=back:none,forward:none,home:none,tabs:none,process_center:none,menu:none|dm=process_center:icon_only"
        val dmReport = BrowserCustomLayoutConfig.decodeWithReport(customizedDisplayMode)
        assertFalse(dmReport.migratedFromLegacy)
        assertEquals(BrowserActionId.PROCESS_CENTER.id, dmReport.config.bottomBarIds[4])

        // Customized short press on old default layout is preserved verbatim (NOT migrated)
        val customizedShortPress =
            "v2|b=back,forward,home,tabs,process_center,menu|m=process_center,settings|sp=back:back,forward:forward,home:library,tabs:tabs,process_center:process_center,menu:menu|lp=back:none,forward:none,home:none,tabs:none,process_center:none,menu:none"
        val spReport = BrowserCustomLayoutConfig.decodeWithReport(customizedShortPress)
        assertFalse(spReport.migratedFromLegacy)
        assertEquals(BrowserActionId.LIBRARY.id, spReport.config.shortPressActionFor(BrowserActionId.HOME.id))

        // Default bar height is 72dp
        assertEquals(72, BrowserBarDesignConfig.defaultConfig().heightFor(BrowserBarBlock.BUTTON_BAR))
    }

    @Test
    fun `floating media state machine handles auto-expand once, hide, restore, back, and new session`() {
        var state = FloatingMediaControllerState()
        assertEquals(FloatingMediaState.NONE, state.displayState)

        // New media session rises to CIRCLE and qualifies for one-time auto-expand
        state = state.onMediaChanged(isActive = true, sessionKey = "1|https://a.test/song1.mp3")
        assertEquals(FloatingMediaState.CIRCLE, state.displayState)
        assertTrue(state.shouldAutoExpandToCapsule())

        // Auto-expand moves to CAPSULE and marks session expanded
        state = state.onAutoExpandCompleted()
        assertEquals(FloatingMediaState.CAPSULE, state.displayState)
        assertFalse(state.shouldAutoExpandToCapsule())

        // Expand to DECK, Back collapses DECK -> CAPSULE -> CIRCLE
        state = state.onExpandToDeck()
        assertEquals(FloatingMediaState.DECK, state.displayState)
        val (afterBack1, handled1) = state.onBack()
        assertTrue(handled1)
        assertEquals(FloatingMediaState.CAPSULE, afterBack1.displayState)
        val (afterBack2, handled2) = afterBack1.onBack()
        assertTrue(handled2)
        assertEquals(FloatingMediaState.CIRCLE, afterBack2.displayState)
        assertFalse(afterBack2.shouldAutoExpandToCapsule())

        // Drag down hides CIRCLE -> HIDDEN
        state = afterBack2.onHideFromCircle()
        assertEquals(FloatingMediaState.HIDDEN, state.displayState)

        // Same session staying active keeps HIDDEN
        state = state.onMediaChanged(isActive = true, sessionKey = "1|https://a.test/song1.mp3")
        assertEquals(FloatingMediaState.HIDDEN, state.displayState)

        // Tapping Media button restores CIRCLE without auto-expanding again
        state = state.onRestoreFromHidden()
        assertEquals(FloatingMediaState.CIRCLE, state.displayState)
        assertFalse(state.shouldAutoExpandToCapsule())

        // Hide again, then a NEW session starts -> restores CIRCLE and allows auto-expand again
        state = state.onHideFromCircle()
        assertEquals(FloatingMediaState.HIDDEN, state.displayState)
        state = state.onMediaChanged(isActive = true, sessionKey = "2|https://b.test/song2.mp3")
        assertEquals(FloatingMediaState.CIRCLE, state.displayState)
        assertTrue(state.shouldAutoExpandToCapsule())

        // Media stops -> NONE
        state = state.onMediaChanged(isActive = false, sessionKey = null)
        assertEquals(FloatingMediaState.NONE, state.displayState)
    }

    @Test
    fun `process comet ring computes idle single multi segments warning error and completed states`() {
        fun job(
            id: String,
            name: String,
            status: ProcessJobStatus,
            pct: Int? = null,
            createdAt: Long = 1L,
        ) = ProcessJobRecord(
            jobId = id,
            type = ProcessJobType.CBZ_CONVERSION,
            displayName = name,
            createdAtUtcMs = createdAt,
            updatedAtUtcMs = createdAt,
            status = status,
            progressPercent = pct,
        )

        assertEquals(ProcessCometRingState.Idle, computeProcessCometRingState(ProcessCenterUiState()))

        // Single determinate
        val singleDet = computeProcessCometRingState(
            ProcessCenterUiState(jobs = listOf(job("1", "CBZ", ProcessJobStatus.RUNNING, pct = 64))),
        ) as ProcessCometRingState.SingleRunning
        assertEquals(64, singleDet.progressPercent)
        assertFalse(singleDet.isIndeterminate)

        // Single indeterminate
        val singleInd = computeProcessCometRingState(
            ProcessCenterUiState(jobs = listOf(job("1", "Scan", ProcessJobStatus.RUNNING, pct = null))),
        ) as ProcessCometRingState.SingleRunning
        assertNull(singleInd.progressPercent)
        assertTrue(singleInd.isIndeterminate)

        // Multi (<= 6): 1 segment per job
        val multi3 = computeProcessCometRingState(
            ProcessCenterUiState(
                jobs = listOf(
                    job("1", "A", ProcessJobStatus.RUNNING, pct = 20, createdAt = 1L),
                    job("2", "B", ProcessJobStatus.RUNNING, pct = 70, createdAt = 2L),
                    job("3", "C", ProcessJobStatus.QUEUED, pct = null, createdAt = 3L),
                ),
            ),
        ) as ProcessCometRingState.MultiRunning
        assertEquals(3, multi3.activeCount)
        assertEquals(3, multi3.segmentFractions.size)
        assertEquals(70, multi3.primaryPercent)

        // Multi (> 6): collapses to 1 arc
        val multi7 = computeProcessCometRingState(
            ProcessCenterUiState(
                jobs = (1..7).map { job("$it", "J$it", ProcessJobStatus.RUNNING, pct = 50, createdAt = it.toLong()) },
            ),
        ) as ProcessCometRingState.MultiRunning
        assertEquals(7, multi7.activeCount)
        assertEquals(1, multi7.segmentFractions.size)

        // Warning / Error / Completed
        assertTrue(computeProcessCometRingState(ProcessCenterUiState(unreadWarningCount = 2)) is ProcessCometRingState.Warning)
        assertTrue(computeProcessCometRingState(ProcessCenterUiState(unreadErrorCount = 1)) is ProcessCometRingState.Error)
        assertEquals(
            ProcessCometRingState.Completed("Job X"),
            computeProcessCometRingState(
                ProcessCenterUiState(lastCompletedBannerJobName = "Job X"),
                showCompletedFeedback = true,
            ),
        )
        assertEquals(
            ProcessCometRingState.Idle,
            computeProcessCometRingState(
                ProcessCenterUiState(lastCompletedBannerJobName = "Job X"),
                showCompletedFeedback = false,
            ),
        )
    }
}
