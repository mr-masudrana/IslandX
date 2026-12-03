package com.islandx.app

import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.CallPayload
import com.islandx.app.engine.CallState
import com.islandx.app.engine.EdgeScrubberSide
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.UiMode
import com.islandx.app.feature.switcher.SwitchAppInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IslandControllerTest {

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)
    private lateinit var controller: IslandController

    @Before
    fun setup() {
        controller = IslandController(testScope)
    }

    @Test
    fun testPriorityPreemption() = testScope.runTest {
        val mediaActivity = IslandActivity(
            id = "media_1",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "Starboy")
        )
        val timerActivity = IslandActivity(
            id = "timer_1",
            kind = ActivityKind.TIMER,
            persistent = true,
            content = ActivityContent(title = "Timer 5m")
        )

        controller.postActivity(mediaActivity)
        testDispatcher.scheduler.runCurrent()
        assertEquals("media_1", controller.primaryActivity?.id)

        // Timer has higher priority (6) than Media (4)
        controller.postActivity(timerActivity)
        testDispatcher.scheduler.runCurrent()

        assertEquals("timer_1", controller.primaryActivity?.id)
        assertEquals("media_1", controller.secondaryActivity?.id)
    }

    @Test
    fun testPreemptionAndReturn() = testScope.runTest {
        val mediaActivity = IslandActivity(
            id = "media_spotify",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "Song Playing")
        )
        controller.postActivity(mediaActivity)
        testDispatcher.scheduler.runCurrent()

        assertEquals("media_spotify", controller.primaryActivity?.id)

        // Charging arrives (transient, 4000ms duration)
        val chargingActivity = IslandActivity(
            id = "charging",
            kind = ActivityKind.CHARGING,
            persistent = false,
            durationMs = 4000L,
            content = ActivityContent(percentage = 85)
        )
        controller.postActivity(chargingActivity)
        testDispatcher.scheduler.runCurrent()

        // Charging preempts Media to the spotlight
        assertEquals("charging", controller.primaryActivity?.id)
        assertEquals("media_spotify", controller.secondaryActivity?.id)

        // Advance 4001ms to let charging expire
        testDispatcher.scheduler.advanceTimeBy(4001L)
        testDispatcher.scheduler.runCurrent()

        // When charging expires, Media RETURNS to primary
        assertNotNull(controller.primaryActivity)
        assertEquals("media_spotify", controller.primaryActivity?.id)
    }

    @Test
    fun testReplaceInPlace() = testScope.runTest {
        val initialMedia = IslandActivity(
            id = "media_1",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "First Song")
        )
        controller.postActivity(initialMedia)
        testDispatcher.scheduler.runCurrent()

        // User expands the island
        controller.setUiMode(UiMode.EXPANDED)
        assertEquals(UiMode.EXPANDED, controller.uiMode.value)

        // Metadata update arrives with same ID
        val updatedMedia = IslandActivity(
            id = "media_1",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "Second Song")
        )
        controller.postActivity(updatedMedia)
        testDispatcher.scheduler.runCurrent()

        // Title updated in place
        assertEquals("Second Song", controller.primaryActivity?.content?.title)
        // UI mode was NOT reset or collapsed
        assertEquals(UiMode.EXPANDED, controller.uiMode.value)
    }

    @Test
    fun testDedupeWithin2Seconds() = testScope.runTest {
        val notif1 = IslandActivity(
            id = "notif_whatsapp",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4500L,
            content = ActivityContent(title = "Rahul", subtitle = "Hello")
        )

        controller.postActivity(notif1)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, controller.visibleActivities.value.size)

        // Duplicate notification within 2s with identical content
        controller.postActivity(notif1)
        testDispatcher.scheduler.runCurrent()

        assertEquals(1, controller.visibleActivities.value.size)
    }

    @Test
    fun testUiModeIsolation() = testScope.runTest {
        controller.setUiMode(UiMode.COLLAPSED)

        val notif = IslandActivity(
            id = "notif_msg",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4500L,
            content = ActivityContent(title = "New Message")
        )

        controller.postActivity(notif)
        testDispatcher.scheduler.runCurrent()

        // Source cannot force expansion
        assertEquals(UiMode.COLLAPSED, controller.uiMode.value)

        // User toggles to expanded
        controller.toggleUiMode()
        assertEquals(UiMode.EXPANDED, controller.uiMode.value)
    }

    @Test
    fun testTransientExpiryPausedWhileExpanded() = testScope.runTest {
        val notif = IslandActivity(
            id = "notif_whatsapp_read",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4500L,
            content = ActivityContent(title = "Rahul", subtitle = "Padh raha hu")
        )

        controller.postActivity(notif)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, controller.visibleActivities.value.size)

        // User expands after 2s to read/reply
        testDispatcher.scheduler.advanceTimeBy(2000L)
        controller.setUiMode(UiMode.EXPANDED)
        testDispatcher.scheduler.runCurrent()

        // Advance well beyond 4500ms while expanded -> must STILL stay visible!
        testDispatcher.scheduler.advanceTimeBy(12000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, controller.visibleActivities.value.size)

        // Collapse -> countdown resumes cleanly and dismisses after 4500ms
        controller.setUiMode(UiMode.COLLAPSED)
        testDispatcher.scheduler.runCurrent()
        testDispatcher.scheduler.advanceTimeBy(4501L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0, controller.visibleActivities.value.size)
    }

    @Test
    fun testTransientExpiryPausedWhileInputFocused() = testScope.runTest {
        val notif = IslandActivity(
            id = "notif_reply",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4500L,
            content = ActivityContent(title = "Rahul", subtitle = "Reply fast")
        )

        controller.postActivity(notif)
        testDispatcher.scheduler.runCurrent()

        controller.setInputFocused(true)
        testDispatcher.scheduler.runCurrent()

        testDispatcher.scheduler.advanceTimeBy(15000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, controller.visibleActivities.value.size)

        controller.setInputFocused(false)
        testDispatcher.scheduler.runCurrent()
        testDispatcher.scheduler.advanceTimeBy(4501L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0, controller.visibleActivities.value.size)
    }

    @Test
    fun testIncomingCallAutoExpandAndOngoingTransition() = testScope.runTest {
        val media = IslandActivity(
            id = "media_bg",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "Song")
        )
        controller.postActivity(media)
        testDispatcher.scheduler.runCurrent()

        val incomingCall = IslandActivity(
            id = "call_1",
            kind = ActivityKind.CALL,
            persistent = true,
            content = ActivityContent(
                appName = "WhatsApp",
                title = "Sam",
                callPayload = CallPayload(
                    sbnKey = "call_1",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    callerName = "Sam",
                    callState = CallState.INCOMING
                )
            )
        )
        controller.postActivity(incomingCall)
        testDispatcher.scheduler.runCurrent()

        assertEquals("call_1", controller.primaryActivity?.id)
        assertEquals(UiMode.EXPANDED, controller.uiMode.value)

        // Transition INCOMING -> ONGOING must automatically collapse to compact ongoing pill
        val ongoingCall = incomingCall.copy(
            content = incomingCall.content.copy(
                callPayload = incomingCall.content.callPayload?.copy(callState = CallState.ONGOING)
            )
        )
        controller.postActivity(ongoingCall)
        testDispatcher.scheduler.runCurrent()
        assertEquals(UiMode.COLLAPSED, controller.uiMode.value)
        assertEquals("call_1", controller.primaryActivity?.id)

        // When call ends / is dismissed, controller emits the red Call Ended transient pill for ~1.75s, then returns to Music cleanly
        controller.setUiMode(UiMode.EXPANDED)
        controller.dismissActivity("call_1")
        testDispatcher.scheduler.runCurrent()
        assertEquals(UiMode.COLLAPSED, controller.uiMode.value)
        assertEquals(IslandController.CALL_ENDED_ACTIVITY_ID, controller.primaryActivity?.id)
        assertEquals(CallState.ENDED, controller.primaryActivity?.content?.callPayload?.callState)
        assertEquals(IslandController.CALL_ENDED_RED_ARGB, controller.primaryActivity?.content?.accentColorArgb)

        // retainOnlyActiveCalls watchdog must NOT wipe the transient Call Ended pill before its timer finishes
        controller.retainOnlyActiveCalls(emptySet())
        testDispatcher.scheduler.runCurrent()
        assertEquals(IslandController.CALL_ENDED_ACTIVITY_ID, controller.primaryActivity?.id)

        testDispatcher.scheduler.advanceTimeBy(IslandController.CALL_ENDED_DURATION_MS + 100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals("media_bg", controller.primaryActivity?.id)
    }

    @Test
    fun testCallStrictlyPreemptsTransientAlerts() = testScope.runTest {
        val incomingCall = IslandActivity(
            id = "call_active",
            kind = ActivityKind.CALL,
            persistent = true,
            content = ActivityContent(
                title = "Mom",
                callPayload = CallPayload(
                    sbnKey = "call_active",
                    packageName = "com.android.dialer",
                    appName = "Phone",
                    callerName = "Mom",
                    callState = CallState.INCOMING
                )
            )
        )
        controller.postActivity(incomingCall)
        testDispatcher.scheduler.runCurrent()

        // Transient notification arrives while call is active
        val transientNotif = IslandActivity(
            id = "notif_during_call",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4500L,
            content = ActivityContent(title = "Random App", subtitle = "Promo")
        )
        controller.postActivity(transientNotif)
        testDispatcher.scheduler.runCurrent()

        assertEquals("call_active", controller.primaryActivity?.id)
        assertEquals("notif_during_call", controller.secondaryActivity?.id)
    }

    @Test
    fun testRetainOnlyActiveCallsClearsStaleHungUpCalls() = testScope.runTest {
        val mediaBg = IslandActivity(
            id = "media_bg",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "Studio Ghibli")
        )
        val liveCall = IslandActivity(
            id = "call_0|com.whatsapp|23|null|10666",
            kind = ActivityKind.CALL,
            persistent = true,
            content = ActivityContent(
                title = "Bhai",
                callPayload = CallPayload(
                    sbnKey = "0|com.whatsapp|23|null|10666",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    callerName = "Bhai",
                    callState = CallState.ONGOING
                )
            )
        )
        controller.postActivity(mediaBg)
        controller.postActivity(liveCall)
        testDispatcher.scheduler.runCurrent()
        assertEquals("call_0|com.whatsapp|23|null|10666", controller.primaryActivity?.id)

        // When call notification is gone from activeNotifications, retainOnlyActiveCalls triggers Call Ended, then restores media
        controller.retainOnlyActiveCalls(emptySet())
        testDispatcher.scheduler.runCurrent()

        assertEquals(IslandController.CALL_ENDED_ACTIVITY_ID, controller.primaryActivity?.id)
        assertEquals(CallState.ENDED, controller.primaryActivity?.content?.callPayload?.callState)
        assertEquals(UiMode.COLLAPSED, controller.uiMode.value)

        testDispatcher.scheduler.advanceTimeBy(IslandController.CALL_ENDED_DURATION_MS + 100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals("media_bg", controller.primaryActivity?.id)
    }

    @Test
    fun testMultiIslandCarouselCyclingAndCallReset() = testScope.runTest {
        val timer = IslandActivity(
            id = "timer_1",
            kind = ActivityKind.TIMER,
            persistent = true,
            content = ActivityContent(title = "Focus", subtitle = "24:00")
        )
        val live = IslandActivity(
            id = "live_1",
            kind = ActivityKind.LIVE_ACTIVITY,
            persistent = true,
            content = ActivityContent(title = "Swiggy", subtitle = "8m")
        )
        val media = IslandActivity(
            id = "media_1",
            kind = ActivityKind.MEDIA,
            persistent = true,
            content = ActivityContent(title = "Track", subtitle = "Artist", isPlaying = true)
        )

        controller.postActivity(timer)
        controller.postActivity(live)
        controller.postActivity(media)
        testDispatcher.scheduler.runCurrent()

        assertEquals(3, controller.queueSize.value)
        assertEquals(0, controller.activeQueueIndex.value)
        assertEquals("timer_1", controller.primaryActivity?.id)
        assertEquals("live_1", controller.secondaryActivity?.id)

        // Cycle forward wraps 0 -> 1 -> 2 -> 0
        controller.cycleActiveActivity(1)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, controller.activeQueueIndex.value)
        assertEquals("live_1", controller.primaryActivity?.id)
        assertEquals("media_1", controller.secondaryActivity?.id)

        controller.cycleActiveActivity(1)
        testDispatcher.scheduler.runCurrent()
        assertEquals(2, controller.activeQueueIndex.value)
        assertEquals("media_1", controller.primaryActivity?.id)
        assertEquals("timer_1", controller.secondaryActivity?.id)

        controller.cycleActiveActivity(1)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0, controller.activeQueueIndex.value)
        assertEquals("timer_1", controller.primaryActivity?.id)

        // Cycle backward wraps 0 -> 2
        controller.cycleActiveActivity(-1)
        testDispatcher.scheduler.runCurrent()
        assertEquals(2, controller.activeQueueIndex.value)
        assertEquals("media_1", controller.primaryActivity?.id)

        // Incoming call resets carousel to index 0 (call strictly on top)
        val call = IslandActivity(
            id = "call_urgent",
            kind = ActivityKind.CALL,
            persistent = true,
            content = ActivityContent(
                title = "Sam",
                callPayload = CallPayload(
                    sbnKey = "call_urgent",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    callerName = "Sam",
                    callState = CallState.INCOMING
                )
            )
        )
        controller.postActivity(call)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0, controller.activeQueueIndex.value)
        assertEquals("call_urgent", controller.primaryActivity?.id)
    }

    @Test
    fun testSpecialPanelsMutualExclusionAndExpiryPause() = testScope.runTest {
        val transientNotif = IslandActivity(
            id = "notif_temp",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4000L,
            content = ActivityContent(title = "Friend", subtitle = "Hey!")
        )
        controller.postActivity(transientNotif)
        testDispatcher.scheduler.runCurrent()

        val apps = listOf(
            SwitchAppInfo("com.whatsapp", "WhatsApp"),
            SwitchAppInfo("com.instagram.android", "Instagram")
        )
        controller.openArcSwitcherDrag(apps)
        testDispatcher.scheduler.runCurrent()
        assertTrue(controller.arcSwitcherState.value.isOpen)
        assertTrue(controller.anyPanelOpen())

        // Opening Arc pauses transient notification expiry
        testDispatcher.scheduler.advanceTimeBy(6000L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(1, controller.visibleActivities.value.size)

        // Opening DropShelf closes Arc cleanly (mutual exclusion)
        controller.openDropShelf()
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.arcSwitcherState.value.isOpen)
        assertTrue(controller.dropShelfState.value.isOpen)

        // Opening EdgeScrubber closes DropShelf cleanly
        controller.openEdgeScrubber(
            brightnessFraction = 0.6f,
            volumeFraction = 0.4f,
            canWriteSettings = true,
            activeSide = EdgeScrubberSide.BRIGHTNESS,
            isDragging = true
        )
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.dropShelfState.value.isOpen)
        assertTrue(controller.edgeScrubberState.value.isOpen)

        // Switching EdgeScrubber off drag schedules auto-hide after 1800ms and resumes transient expiry
        controller.updateEdgeScrubber(
            activeSide = EdgeScrubberSide.VOLUME,
            brightnessFraction = 0.6f,
            volumeFraction = 0.8f,
            canWriteSettings = true,
            isDragging = false
        )
        testDispatcher.scheduler.advanceTimeBy(1850L)
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.edgeScrubberState.value.isOpen)
        assertFalse(controller.anyPanelOpen())

        // After closing all panels, the paused notification expiry completes after durationMs (4000ms)
        testDispatcher.scheduler.advanceTimeBy(4100L)
        testDispatcher.scheduler.runCurrent()
        assertEquals(0, controller.visibleActivities.value.size)

        // QuickDial also closes any open EdgeScrubber or Arc
        controller.openDropShelf()
        testDispatcher.scheduler.runCurrent()
        controller.openQuickDialDrag()
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.dropShelfState.value.isOpen)
        assertTrue(controller.quickDialState.value.isOpen)

        // Idle Notification Peek closes QuickDial cleanly and auto-hides after delay
        controller.openIdlePeek(autoHideMs = 7500L)
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.quickDialState.value.isOpen)
        assertTrue(controller.idlePeekState.value.isOpen)
        assertTrue(controller.anyPanelOpen())

        testDispatcher.scheduler.advanceTimeBy(7600L)
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.idlePeekState.value.isOpen)
        assertFalse(controller.anyPanelOpen())

        // Torch control panel opens cleanly and auto-hides or yields to other panels
        controller.openTorchControl(autoHideMs = 7500L)
        testDispatcher.scheduler.runCurrent()
        assertTrue(controller.torchControlState.value.isOpen)
        assertTrue(controller.anyPanelOpen())

        controller.openIdlePeek(autoHideMs = 7500L)
        testDispatcher.scheduler.runCurrent()
        assertFalse(controller.torchControlState.value.isOpen)
        assertTrue(controller.idlePeekState.value.isOpen)

        controller.closeAllPanels()
        assertFalse(controller.anyPanelOpen())
    }

    @Test
    fun testTransientNotificationPreemptsPersistentBluetoothAfterCycling() = testScope.runTest {
        val bt = IslandActivity(
            id = "system_bluetooth",
            kind = ActivityKind.SYSTEM_EVENT,
            persistent = true,
            content = ActivityContent(title = "Buds", subtitle = "80%", percentage = 80)
        )
        val charging = IslandActivity(
            id = "system_charging",
            kind = ActivityKind.CHARGING,
            persistent = true,
            content = ActivityContent(percentage = 65)
        )
        controller.postActivity(bt)
        controller.postActivity(charging)
        runCurrent()

        controller.cycleActiveActivity(1)
        controller.setUiMode(UiMode.EXPANDED)
        runCurrent()

        val insta = IslandActivity(
            id = "notif_insta_1",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            durationMs = 4500L,
            content = ActivityContent(appName = "Instagram", title = "Friend", subtitle = "Hey!")
        )
        controller.postActivity(insta)
        runCurrent()

        assertEquals("notif_insta_1", controller.visibleActivities.value.firstOrNull()?.id)
        assertEquals(UiMode.COLLAPSED, controller.uiMode.value)

        advanceTimeBy(4600L)
        runCurrent()
        assertEquals("system_bluetooth", controller.visibleActivities.value.firstOrNull()?.id)
    }

    @Test
    fun testCallEndedAutoDismissPausesWhilePanelOpenAndResumesOnClose() = testScope.runTest {
        val activeCall = IslandActivity(
            id = "call_1",
            kind = ActivityKind.CALL,
            persistent = true,
            content = ActivityContent(
                packageName = "com.whatsapp",
                appName = "WhatsApp",
                title = "Alex",
                subtitle = "Ongoing call",
                callPayload = CallPayload(
                    sbnKey = "call_1",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    callerName = "Alex",
                    callState = CallState.ONGOING
                )
            )
        )
        controller.postActivity(activeCall)
        runCurrent()
        assertTrue(controller.hasActiveRealCall())

        controller.openDropShelf()
        controller.dismissActivity("call_1")
        runCurrent()

        assertFalse(controller.hasActiveRealCall())
        assertEquals(IslandController.CALL_ENDED_ACTIVITY_ID, controller.visibleActivities.value.firstOrNull()?.id)

        // Advance well past Call Ended auto-dismiss (2200ms) while DropShelf panel is open
        advanceTimeBy(3200L)
        runCurrent()
        assertEquals(IslandController.CALL_ENDED_ACTIVITY_ID, controller.visibleActivities.value.firstOrNull()?.id)

        // Closing panel resumes Call Ended auto-dismiss countdown cleanly
        controller.closeAllPanels()
        advanceTimeBy(2300L)
        runCurrent()
        assertTrue(controller.visibleActivities.value.isEmpty())
    }

    @Test
    fun testClearAllResetsActivitiesPanelsAndActiveCallFlag() = testScope.runTest {
        val activeCall = IslandActivity(
            id = "call_clear",
            kind = ActivityKind.CALL,
            persistent = true,
            content = ActivityContent(
                packageName = "com.whatsapp",
                appName = "WhatsApp",
                title = "Jordan",
                callPayload = CallPayload(
                    sbnKey = "call_clear",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    callerName = "Jordan",
                    callState = CallState.ONGOING
                )
            )
        )
        controller.postActivity(activeCall)
        controller.setUiMode(UiMode.EXPANDED)
        controller.openTorchControl(autoHideMs = 7500L)
        runCurrent()

        assertTrue(controller.hasActiveRealCall())
        assertTrue(controller.anyPanelOpen())

        controller.clearAll()
        runCurrent()

        assertTrue(controller.visibleActivities.value.isEmpty())
        assertFalse(controller.hasActiveRealCall())
        assertFalse(controller.anyPanelOpen())
        assertEquals(UiMode.COLLAPSED, controller.uiMode.value)
    }

    @Test
    fun testRecentEventHistoryBoundsWithoutBreakingDedupe() = testScope.runTest {
        controller.clockMs = { testDispatcher.scheduler.currentTime }
        for (i in 1..40) {
            controller.postActivity(
                IslandActivity(
                    id = "burst_$i",
                    kind = ActivityKind.SYSTEM_EVENT,
                    persistent = false,
                    durationMs = 1500L,
                    content = ActivityContent(title = "Event $i")
                )
            )
            advanceTimeBy(80L)
            runCurrent()
        }
        // Posting identical event within 2000ms is suppressed by dedupe; past 2000ms stale entry posts normally
        controller.dismissActivity("burst_40")
        runCurrent()
        controller.postActivity(
            IslandActivity(
                id = "burst_40",
                kind = ActivityKind.SYSTEM_EVENT,
                persistent = false,
                durationMs = 1500L,
                content = ActivityContent(title = "Event 40")
            )
        )
        controller.postActivity(
            IslandActivity(
                id = "burst_1",
                kind = ActivityKind.SYSTEM_EVENT,
                persistent = false,
                durationMs = 1500L,
                content = ActivityContent(title = "Event 1")
            )
        )
        runCurrent()
        assertFalse(controller.visibleActivities.value.any { it.id == "burst_40" })
        assertTrue(controller.visibleActivities.value.any { it.id == "burst_1" })
    }
}
