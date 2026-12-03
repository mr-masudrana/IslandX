package com.islandx.app

import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.CallState
import com.islandx.app.engine.CutoutHelper
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.NotificationMessageItem
import com.islandx.app.engine.NotificationPayload
import com.islandx.app.feature.calls.CallActivityExtractor
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import com.islandx.app.feature.live.LiveActivityExtractor
import com.islandx.app.feature.media.MediaSessionTracker
import com.islandx.app.feature.motion.GyroMotionTracker
import com.islandx.app.feature.notifications.NotificationExtractor
import com.islandx.app.feature.shelf.DropShelfManager
import com.islandx.app.feature.shelf.ShelfItem
import com.islandx.app.feature.shelf.ShelfItemKind
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.upi.PhonePeScannerHelper
import com.islandx.app.feature.utilities.EdgeControlHelper
import com.islandx.app.ui.computeCompactPillWidthDp
import com.islandx.app.ui.computeExpandedHeightDp
import com.islandx.app.ui.computeExpandedNotificationWidthDp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationAndMediaLogicTest {

    @Test
    fun testMediaPositionInterpolation() {
        // Playing at 1.0x from 10s for 5s -> 15s
        val playingPos = MediaSessionTracker.interpolatePlaybackPosition(
            basePositionMs = 10_000L,
            speed = 1.0f,
            lastUpdateElapsedMs = 100_000L,
            nowElapsedMs = 105_000L,
            durationMs = 60_000L,
            isPlaying = true
        )
        assertEquals(15_000L, playingPos)

        // Playing past duration clamps safely to duration
        val clampedPos = MediaSessionTracker.interpolatePlaybackPosition(
            basePositionMs = 58_000L,
            speed = 1.0f,
            lastUpdateElapsedMs = 100_000L,
            nowElapsedMs = 105_000L,
            durationMs = 60_000L,
            isPlaying = true
        )
        assertEquals(60_000L, clampedPos)

        // Paused never advances even as wall/elapsed time progresses
        val pausedPos = MediaSessionTracker.interpolatePlaybackPosition(
            basePositionMs = 10_000L,
            speed = 1.0f,
            lastUpdateElapsedMs = 100_000L,
            nowElapsedMs = 150_000L,
            durationMs = 60_000L,
            isPlaying = false
        )
        assertEquals(10_000L, pausedPos)
    }

    @Test
    fun testFormatDuration() {
        assertEquals("0:00", MediaSessionTracker.formatDurationMs(0L))
        assertEquals("1:14", MediaSessionTracker.formatDurationMs(74_000L))
        assertEquals("3:35", MediaSessionTracker.formatDurationMs(215_000L))
        assertEquals("1:01:05", MediaSessionTracker.formatDurationMs(3_665_000L))
    }

    @Test
    fun testNotificationTextExtractionPriority() {
        val bigTextResult = NotificationExtractor.extractTextFromExtras(
            rawTitle = "Rahul",
            rawText = "Short preview",
            bigText = "Full multiline WhatsApp message text here",
            inboxLines = listOf("line1", "line2"),
            appName = "WhatsApp"
        )
        assertNotNull(bigTextResult)
        assertEquals("Rahul", bigTextResult?.senderName)
        assertEquals("Full multiline WhatsApp message text here", bigTextResult?.messageBody)

        val inboxResult = NotificationExtractor.extractTextFromExtras(
            rawTitle = "Group Chat",
            rawText = "2 new messages",
            bigText = null,
            inboxLines = listOf("Chris: aa raha hu", "Rahul: jaldi"),
            appName = "WhatsApp"
        )
        assertEquals("Rahul: jaldi", inboxResult?.messageBody)
        assertEquals(2, inboxResult?.messageCount)

        val emptyResult = NotificationExtractor.extractTextFromExtras(
            rawTitle = "   ",
            rawText = "",
            bigText = null,
            inboxLines = emptyList(),
            appName = "WhatsApp"
        )
        assertNull(emptyResult)
    }

    @Test
    fun testCutoutFallbackGeometry() {
        val fallback = CutoutHelper.extractCutoutBounds(null, 2.75f, 1080)
        assertTrue(fallback.clearZoneDp >= 30f)
        assertTrue(fallback.bottomDp > 28f)
    }

    @Test
    fun testMapsNavigationParsing() {
        val parsed = LiveActivityExtractor.parseDisplayStrings(
            pkg = LiveActivityExtractor.MAPS_PACKAGE,
            appName = "Maps",
            title = "250 m · Turn right onto MG Road",
            text = "14 min (5.2 km)",
            subText = "8:51 PM ETA"
        )
        assertEquals("MAPS", parsed.badgeLabel)
        assertEquals("14m", parsed.etaChip)
        assertEquals("250 m · Turn right onto MG Road", parsed.primaryInstruction)
        assertTrue(parsed.secondaryMeta.contains("14 min"))

        val fallbackParsed = LiveActivityExtractor.parseDisplayStrings(
            pkg = LiveActivityExtractor.MAPS_PACKAGE,
            appName = "Maps",
            title = "",
            text = "Head south",
            subText = ""
        )
        assertEquals("Head south", fallbackParsed.primaryInstruction)
        assertEquals(
            "NAV",
            LiveActivityExtractor.parseDisplayStrings(
                pkg = LiveActivityExtractor.MAPS_PACKAGE,
                appName = "Maps",
                title = "Navigating",
                text = "",
                subText = ""
            ).etaChip
        )
    }

    @Test
    fun testQuickDialHitTestingAndFormatting() {
        val w4 = WhatsAppQuickCallHelper.computeQuickDialWidthDp(4)
        assertEquals(344f, w4)

        // Deadzone around notch + shallow horizontal travel flicks (dy < 26dp) keep dock pinned instead of misfiring call
        assertNull(WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = 0f, dyDp = 4f, cardWidthDp = w4, contactCount = 4))
        assertNull(WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = -35f, dyDp = 22f, cardWidthDp = w4, contactCount = 4))
        // Dragging up above bezel cancels selection
        assertNull(WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = -60f, dyDp = -16f, cardWidthDp = w4, contactCount = 4))
        // Deliberate downward pull (>= 26dp) across 4 contact slots maps cleanly left-to-right (Sam, Mom, Papa, Pat)
        assertEquals(0, WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = -120f, dyDp = 45f, cardWidthDp = w4, contactCount = 4))
        assertEquals(1, WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = -40f, dyDp = 45f, cardWidthDp = w4, contactCount = 4))
        assertEquals(2, WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = 40f, dyDp = 45f, cardWidthDp = w4, contactCount = 4))
        assertEquals(3, WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = 120f, dyDp = 45f, cardWidthDp = w4, contactCount = 4))

        // With Cancel slot appended (4 contacts + Cancel = 5 slots), far-right slot maps to index 4 (Cancel)
        val w5 = WhatsAppQuickCallHelper.computeQuickDialWidthDp(5)
        assertEquals(356f, w5)
        assertEquals(4, WhatsAppQuickCallHelper.computeQuickDialHoverIndex(dxDp = 140f, dyDp = 45f, cardWidthDp = w5, contactCount = 5))

        val c = QuickCallContact(contactId = 1L, lookupKey = "k1", displayName = "Sam Taylor", phoneNumber = "+91 98765 43210")
        assertEquals("Sam", c.shortName)
        assertEquals("ST", c.initials)
        assertFalse(c.hasWhatsAppVoipRow)
        assertTrue(c.copy(voiceDataId = 101L).hasWhatsAppVoipRow)

        assertEquals("https://api.whatsapp.com/send?phone=919876543210", WhatsAppQuickCallHelper.buildFallbackSendUrl("9876543210"))
        assertEquals("https://api.whatsapp.com/send?phone=919876543210", WhatsAppQuickCallHelper.buildFallbackSendUrl("098765-43210"))
        assertEquals("https://api.whatsapp.com/send?phone=919876543210", WhatsAppQuickCallHelper.buildFallbackSendUrl("+91 98765 43210"))
        assertNull(WhatsAppQuickCallHelper.buildFallbackSendUrl("12345"))
    }

    @Test
    fun testCallExtractionHelpersAndTimerFormatting() {
        assertEquals(CallActivityExtractor.ActionRole.ANSWER, CallActivityExtractor.classifyActionTitle("Answer"))
        assertEquals(CallActivityExtractor.ActionRole.ANSWER, CallActivityExtractor.classifyActionTitle("Accept video"))
        assertEquals(CallActivityExtractor.ActionRole.DECLINE, CallActivityExtractor.classifyActionTitle("Decline"))
        assertEquals(CallActivityExtractor.ActionRole.DECLINE, CallActivityExtractor.classifyActionTitle("Reject"))
        assertEquals(CallActivityExtractor.ActionRole.HANGUP, CallActivityExtractor.classifyActionTitle("Hang up"))
        assertEquals(CallActivityExtractor.ActionRole.HANGUP, CallActivityExtractor.classifyActionTitle("End call"))
        assertEquals(CallActivityExtractor.ActionRole.NONE, CallActivityExtractor.classifyActionTitle("Add person"))

        assertEquals(
            CallState.INCOMING,
            CallActivityExtractor.resolveCallState(
                rawCallType = 1,
                hasAnswerAction = false,
                hasHangupAction = false,
                usesChronometer = false,
                subtitle = ""
            )
        )
        assertEquals(
            CallState.ONGOING,
            CallActivityExtractor.resolveCallState(
                rawCallType = 2,
                hasAnswerAction = false,
                hasHangupAction = true,
                usesChronometer = true,
                subtitle = ""
            )
        )
        assertEquals(
            CallState.INCOMING,
            CallActivityExtractor.resolveCallState(
                rawCallType = 0,
                hasAnswerAction = true,
                hasHangupAction = false,
                usesChronometer = false,
                subtitle = "Incoming voice call"
            )
        )

        assertEquals("WhatsApp", CallActivityExtractor.resolveCallLabel("com.whatsapp", "WhatsApp", false, CallState.INCOMING))
        assertEquals("WhatsApp video", CallActivityExtractor.resolveCallLabel("com.whatsapp", "WhatsApp", true, CallState.INCOMING))
        assertEquals("mobile", CallActivityExtractor.resolveCallLabel("com.android.dialer", "Phone", false, CallState.INCOMING))

        assertEquals("0:08", CallActivityExtractor.formatCallDurationMs(8_000L))
        assertEquals("1:05:09", CallActivityExtractor.formatCallDurationMs(3_909_000L))
    }

    @Test
    fun testPhonePeScannerShortcutScoring() {
        val directScanScore = PhonePeScannerHelper.scoreScannerShortcut(
            shortcutId = "scan_any_qr",
            label = "Scan & Pay",
            targetClass = "com.phonepe.app.ui.ScanQrActivity",
            dataUri = "phonepe://qrscan"
        )
        assertTrue(directScanScore > 5)

        val myQrScore = PhonePeScannerHelper.scoreScannerShortcut(
            shortcutId = "my_qr_code",
            label = "My QR",
            targetClass = "com.phonepe.app.ui.MyQrActivity",
            dataUri = ""
        )
        assertEquals(-1, myQrScore)

        val unrelatedScore = PhonePeScannerHelper.scoreScannerShortcut(
            shortcutId = "recharge",
            label = "Mobile Recharge",
            targetClass = "com.phonepe.app.ui.RechargeActivity",
            dataUri = ""
        )
        assertEquals(-1, unrelatedScore)
    }

    @Test
    fun testOutgoingDialingCallStateAndActionRoles() {
        assertEquals(CallActivityExtractor.ActionRole.MUTE, CallActivityExtractor.classifyActionTitle("Mute"))
        assertEquals(CallActivityExtractor.ActionRole.SPEAKER, CallActivityExtractor.classifyActionTitle("Speaker"))

        // WhatsApp outgoing call often posts rawCallType=2 with subtitle="Ringing ..." and chronometer=false
        assertEquals(
            CallState.DIALING,
            CallActivityExtractor.resolveCallState(
                rawCallType = 2,
                hasAnswerAction = false,
                hasHangupAction = true,
                usesChronometer = false,
                subtitle = "Ringing ..."
            )
        )
        assertEquals("Ringing", CallActivityExtractor.resolveDialingStatusText("Ringing ..."))
        assertEquals("Calling", CallActivityExtractor.resolveDialingStatusText("Calling"))

        // Ongoing active call without dialing words stays ONGOING
        assertEquals(
            CallState.ONGOING,
            CallActivityExtractor.resolveCallState(
                rawCallType = 2,
                hasAnswerAction = false,
                hasHangupAction = true,
                usesChronometer = true,
                subtitle = "Ongoing voice call"
            )
        )
    }

    @Test
    fun testPerKindCompactPillWidths() {
        val highScale = 1.30f
        val chargingW = computeCompactPillWidthDp(ActivityKind.CHARGING, highScale, minIdleWidthDp = 64)
        val callW = computeCompactPillWidthDp(ActivityKind.CALL, highScale, minIdleWidthDp = 64)
        val mediaW = computeCompactPillWidthDp(ActivityKind.MEDIA, highScale, minIdleWidthDp = 64)
        val notifW = computeCompactPillWidthDp(ActivityKind.NOTIFICATION, highScale, minIdleWidthDp = 64)

        assertTrue(chargingW < callW)
        assertTrue(chargingW <= 118f)
        assertTrue(callW < mediaW)
        assertTrue(mediaW < notifW)
        assertTrue(callW <= 176f)
        assertTrue(mediaW <= 224f)
        assertTrue(notifW >= 290f)
        assertTrue(
            computeCompactPillWidthDp(ActivityKind.MEDIA, 1.30f, minIdleWidthDp = 64) >
                computeCompactPillWidthDp(ActivityKind.MEDIA, 1.00f, minIdleWidthDp = 64)
        )
        assertTrue(
            computeCompactPillWidthDp(ActivityKind.CHARGING, 1.00f, minIdleWidthDp = 180) >= 186f
        )
    }

    @Test
    fun testMultiMessageExtractionAndExpandedPrivacyHeight() {
        val inbox = listOf(
            "Mom: Khana kha liya?",
            "Mom: Ghar kab aa rahe ho?",
            "Mom: Uo"
        )
        val extracted = NotificationExtractor.extractTextFromExtras(
            rawTitle = "Mom Home",
            rawText = "Uo",
            bigText = null,
            inboxLines = inbox,
            appName = "WhatsApp"
        )
        requireNotNull(extracted)
        assertEquals(3, extracted.messageCount)
        assertEquals("Mom: Uo", extracted.messageBody)
        assertEquals(3, extracted.messages.size)
        assertEquals("Khana kha liya?", extracted.messages[0].text)
        assertEquals("Uo", extracted.messages[2].text)
        assertEquals("Mom", extracted.messages[0].sender)

        val multiAct = IslandActivity(
            id = "wa_chat",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                title = "Mom Home",
                subtitle = "Uo",
                notificationPayload = NotificationPayload(
                    sbnKey = "wa_chat",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    senderName = "Mom Home",
                    latestMessage = "Uo",
                    messageCount = 4,
                    messages = listOf(
                        NotificationMessageItem("Mom Home", "Msg 1"),
                        NotificationMessageItem("Mom Home", "Msg 2"),
                        NotificationMessageItem("Mom Home", "Msg 3"),
                        NotificationMessageItem("Mom Home", "Uo")
                    )
                )
            )
        )
        val expandedUnredactedH = computeExpandedHeightDp(multiAct, showInlineReplyBox = false, isRedacted = false)
        val expandedLockedH = computeExpandedHeightDp(multiAct, showInlineReplyBox = false, isRedacted = true)
        assertTrue(expandedUnredactedH >= 150)
        assertEquals(96, expandedLockedH)
    }

    @Test
    fun testOtpDetectionAndFalsePositiveRejection() {
        val hdfc = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "AD-HDFCBK",
            body = "482910 is your OTP for Rs. 499 txn at Swiggy. Do not share.",
            appName = "Messages"
        )
        assertEquals("482910", hdfc?.code)
        assertEquals("HDFCBK", hdfc?.provider)

        val spaced = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "WhatsApp",
            body = "Your verification code is 731-904",
            appName = "WhatsApp"
        )
        assertEquals("731904", spaced?.code)

        // Plain transaction alert with amount & order id must NOT falsely trigger OTP vault
        val nonOtpTxn = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "VM-SBIINB",
            body = "Debited Rs. 2500 from A/c XX1234 for Order #998812 at Amazon.",
            appName = "Messages"
        )
        assertEquals(null, nonOtpTxn)
    }

    @Test
    fun testEmailTruecallerAndCompactOtpSizing() {
        // 1. Gmail GitHub confirmation email with footer year (2026) & SF zip (94107) must extract 482910 -> GitHub
        val githubMail = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "GitHub <noreply@github.com>",
            body = "[GitHub] Please verify your device\nConfirmation code: 482910\n© 2026 GitHub, Inc. 88 Colin P Kelly Jr St, San Francisco, CA 94107",
            appName = "Gmail"
        )
        assertEquals("482910", githubMail?.code)
        assertEquals("GitHub", githubMail?.provider)

        // 2. Subject-only or InboxStyle bundled Gmail line via extraSearchText
        val bundledMail = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "Gmail",
            body = "2 new emails",
            appName = "Gmail",
            extraSearchText = "noreply@github.com\n[GitHub] Sudo verification code: 739204"
        )
        assertEquals("739204", bundledMail?.code)
        assertEquals("GitHub", bundledMail?.provider)

        // 3. 8-digit spaced/hyphenated GitHub launch code + labeled alphanumeric code
        val eightDigit = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "GitHub",
            body = "Your GitHub launch code is 1234-5678.",
            appName = "Gmail"
        )
        assertEquals("12345678", eightDigit?.code)

        val alphaCode = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "Discord",
            body = "Enter confirmation code K7M2-9P4Q to confirm your login.",
            appName = "Gmail"
        )
        assertEquals("K7M2-9P4Q", alphaCode?.code)

        // 4. Truecaller SMS notification forwarding HDFC / PIN phrasing
        val truecallerPin = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "Truecaller",
            body = "PIN: 519204 is your one time password for HDFC NetBanking.",
            appName = "Truecaller"
        )
        assertEquals("519204", truecallerPin?.code)
        assertEquals("HDFC", truecallerPin?.provider)

        // 5. Email mentioning copyright year/address without any real OTP must return null
        val footerOnly = com.islandx.app.feature.notifications.OtpDetector.extractOtp(
            sender = "GitHub",
            body = "Security alert: please verify your settings. © 2026 GitHub, Inc. San Francisco, CA 94107",
            appName = "Gmail"
        )
        assertNull(footerOnly)

        // 6. Compact pill width expands cleanly for 8-digit OTP codes so they are never truncated
        val otp6Act = IslandActivity(
            id = "notif_otp6",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                appName = "Gmail",
                title = "GitHub OTP",
                subtitle = "Confirmation code: 482910",
                notificationPayload = NotificationPayload(
                    sbnKey = "k_otp6",
                    packageName = "com.google.android.gm",
                    appName = "Gmail",
                    senderName = "GitHub",
                    latestMessage = "Confirmation code: 482910",
                    otpCode = "482910",
                    otpProvider = "GitHub"
                )
            )
        )
        val otp8Act = otp6Act.copy(
            id = "notif_otp8",
            content = otp6Act.content.copy(
                notificationPayload = otp6Act.content.notificationPayload!!.copy(otpCode = "12345678")
            )
        )
        val w6 = computeCompactPillWidthDp(ActivityKind.NOTIFICATION, scale = 1.0f, activity = otp6Act)
        val w8 = computeCompactPillWidthDp(ActivityKind.NOTIFICATION, scale = 1.0f, activity = otp8Act)
        assertTrue(w8 > w6)
    }

    @Test
    fun testDeliveryStageStepperAndFocusCountdown() {
        assertEquals(
            LiveActivityExtractor.DeliveryStage.CONFIRMED,
            LiveActivityExtractor.inferDeliveryStage("in.swiggy.android", "Order confirmed", "Looking for partner", "")
        )
        assertEquals(
            LiveActivityExtractor.DeliveryStage.PREPARING,
            LiveActivityExtractor.inferDeliveryStage("com.application.zomato", "Preparing your order", "Chef is cooking", "")
        )
        assertEquals(
            LiveActivityExtractor.DeliveryStage.PICKED_UP,
            LiveActivityExtractor.inferDeliveryStage("in.zepto.app", "Out for delivery", "Rohan is on the way · 8 mins", "")
        )
        assertEquals(
            LiveActivityExtractor.DeliveryStage.ARRIVING,
            LiveActivityExtractor.inferDeliveryStage("com.ubercab", "Driver arriving in 1 min", "Outside pickup point", "")
        )
        assertEquals(
            null,
            LiveActivityExtractor.inferDeliveryStage("com.whatsapp", "Arriving soon", "", "")
        )

        assertEquals("00:00", com.islandx.app.feature.utilities.BuiltInUtilitiesManager.formatCountdown(0))
        assertEquals("02:05", com.islandx.app.feature.utilities.BuiltInUtilitiesManager.formatCountdown(125))
        assertEquals("1:01:05", com.islandx.app.feature.utilities.BuiltInUtilitiesManager.formatCountdown(3665))
    }

    @Test
    fun testGyroTiltSmoothingAndDeadzone() {
        // Tiny sub-deadzone jitter snaps cleanly to 0f
        val resting = GyroMotionTracker.smoothTilt(prevX = 0f, prevY = 0f, rawX = 0.02f, rawY = -0.02f, alpha = 0.16f)
        assertEquals(0f, resting.x, 0.0001f)
        assertEquals(0f, resting.y, 0.0001f)

        // Clamping beyond [-1, 1] and progressive smoothing toward target
        val stepped = GyroMotionTracker.smoothTilt(prevX = 0.1f, prevY = -0.2f, rawX = 2.5f, rawY = -2.0f, alpha = 0.5f)
        assertEquals(0.55f, stepped.x, 0.001f)
        assertEquals(-0.60f, stepped.y, 0.001f)
    }

    @Test
    fun testAppSwitcherArcGeometryAndHover() {
        assertEquals(276, AppSwitcherHelper.computeArcWidthDp(2))
        assertEquals(322, AppSwitcherHelper.computeArcWidthDp(4))
        assertEquals(352, AppSwitcherHelper.computeArcWidthDp(5))

        // Parabolic curve: ends higher (0dp drop), center deepest (+10dp)
        assertEquals(0f, AppSwitcherHelper.computeArcYOffsetDp(0, 5), 0.01f)
        assertEquals(10f, AppSwitcherHelper.computeArcYOffsetDp(2, 5), 0.01f)
        assertEquals(0f, AppSwitcherHelper.computeArcYOffsetDp(4, 5), 0.01f)

        assertEquals(0, AppSwitcherHelper.computeArcHoverIndex(-120f, 45f, 352, 5))
        assertEquals(2, AppSwitcherHelper.computeArcHoverIndex(0f, 55f, 352, 5))
        assertEquals(4, AppSwitcherHelper.computeArcHoverIndex(125f, 45f, 352, 5))
        assertNull(AppSwitcherHelper.computeArcHoverIndex(-35f, 6f, 352, 5))
        assertNull(AppSwitcherHelper.computeArcHoverIndex(0f, 24f, 352, 5))
        assertNull(AppSwitcherHelper.computeArcHoverIndex(0f, -20f, 352, 5))
        assertNull(AppSwitcherHelper.computeArcHoverIndex(0f, 55f, 352, 0))
        // Hold + horizontal sideways slide (allowHorizontalSlide = true) picks app cleanly while keeping center deadzone
        assertNull(AppSwitcherHelper.computeArcHoverIndex(8f, 4f, 352, 5, allowHorizontalSlide = true))
        assertEquals(3, AppSwitcherHelper.computeArcHoverIndex(58f, 4f, 352, 5, allowHorizontalSlide = true))
        assertEquals(0, AppSwitcherHelper.computeArcHoverIndex(-110f, 2f, 352, 5, allowHorizontalSlide = true))
    }

    @Test
    fun testDropShelfClassificationUrlHostAndPinMerge() {
        val url = DropShelfManager.extractFirstUrl("See https://www.github.com/harshit/island.")
        assertEquals("https://www.github.com/harshit/island", url)
        assertEquals(ShelfItemKind.URL, DropShelfManager.classifyTextKind(url!!))
        assertEquals("github.com", DropShelfManager.buildPreviewLabel(url, ShelfItemKind.URL, ""))
        assertEquals(ShelfItemKind.OTP, DropShelfManager.classifyTextKind("482910"))
        assertEquals(ShelfItemKind.TEXT, DropShelfManager.classifyTextKind("Meeting at 5pm"))

        val pinnedOld = ShelfItem("1", "keep-me", "Pinned", ShelfItemKind.TEXT, pinned = true, createdAtMs = 100L)
        val unpinned1 = ShelfItem("2", "recent-1", "Clip", ShelfItemKind.TEXT, pinned = false, createdAtMs = 200L)
        val dupeUpdate = ShelfItem("1b", "keep-me", "Pinned", ShelfItemKind.TEXT, pinned = false, createdAtMs = 300L)

        val merged = DropShelfManager.mergeShelfItem(listOf(unpinned1, pinnedOld), dupeUpdate, maxItems = 5)
        assertEquals(2, merged.size)
        assertEquals("keep-me", merged[0].text)
        assertTrue(merged[0].pinned)
        assertEquals("recent-1", merged[1].text)
    }

    @Test
    fun testEdgeControlBrightnessAndVolumeConversions() {
        assertEquals(0f, EdgeControlHelper.brightnessIntToFraction(10), 0.001f)
        assertEquals(1f, EdgeControlHelper.brightnessIntToFraction(255), 0.001f)
        assertEquals(10, EdgeControlHelper.fractionToBrightnessInt(0f))
        assertEquals(133, EdgeControlHelper.fractionToBrightnessInt(0.5f))
        assertEquals(255, EdgeControlHelper.fractionToBrightnessInt(1f))

        assertEquals(0, EdgeControlHelper.fractionToVolumeStep(0f, 0, 15))
        assertEquals(8, EdgeControlHelper.fractionToVolumeStep(0.5f, 0, 15))
        assertEquals(15, EdgeControlHelper.fractionToVolumeStep(1.4f, 0, 15))
    }

    @Test
    fun testPredictiveUniversalDeliveryAndLocationExtraction() {
        // Brand-new unknown delivery app with no hardcoded package match
        val futureDelivery = LiveActivityExtractor.isPredictiveLiveTrackingCandidate(
            pkg = "com.quickmart.futureexpress",
            category = "progress",
            hasProgressBar = true,
            title = "Order picked up",
            text = "Rider near Indiranagar · arriving in 11 mins"
        )
        assertTrue(futureDelivery)

        val stage = LiveActivityExtractor.inferDeliveryStage(
            pkg = "com.quickmart.futureexpress",
            title = "Order picked up",
            text = "Rider near Indiranagar · arriving in 11 mins",
            subText = ""
        )
        assertEquals(LiveActivityExtractor.DeliveryStage.PICKED_UP, stage)

        val parsed = LiveActivityExtractor.parseDisplayStrings(
            pkg = "com.quickmart.futureexpress",
            appName = "QuickMart",
            title = "Order out for delivery",
            text = "Rider near Indiranagar · 11 mins",
            subText = ""
        )
        assertEquals("11m", parsed.etaChip)
        assertTrue(parsed.secondaryMeta.contains("Indiranagar"))

        // Noise like downloading/backup or chat packages must never be misclassified as delivery
        val downloadNoise = LiveActivityExtractor.isPredictiveLiveTrackingCandidate(
            pkg = "com.some.downloader",
            category = "progress",
            hasProgressBar = true,
            title = "Downloading file",
            text = "5 mins remaining"
        )
        assertFalse(downloadNoise)

        val chatExcluded = LiveActivityExtractor.isPredictiveLiveTrackingCandidate(
            pkg = "com.whatsapp",
            category = "msg",
            hasProgressBar = false,
            title = "Sam",
            text = "Arriving in 5 mins"
        )
        assertFalse(chatExcluded)
    }

    @Test
    fun testIdleStatusSummaryDeduplicationAndPillWidths() {
        val entries = listOf(
            // WhatsApp summary should be deduplicated when child chats are present
            com.islandx.app.engine.IdleNotificationEntry(
                key = "wa_sum", groupKey = "wa_grp", packageName = "com.whatsapp",
                isGroupSummary = true, isMissedCall = false
            ),
            com.islandx.app.engine.IdleNotificationEntry(
                key = "wa_1", groupKey = "wa_grp", packageName = "com.whatsapp",
                isGroupSummary = false, isMissedCall = false
            ),
            com.islandx.app.engine.IdleNotificationEntry(
                key = "wa_2", groupKey = "wa_grp", packageName = "com.whatsapp",
                isGroupSummary = false, isMissedCall = false
            ),
            // Standalone summary without children (e.g. missed call or bundled alert) still counts cleanly
            com.islandx.app.engine.IdleNotificationEntry(
                key = "missed_1", groupKey = "dialer_grp", packageName = "com.android.dialer",
                isGroupSummary = false, isMissedCall = true
            ),
            com.islandx.app.engine.IdleNotificationEntry(
                key = "ig_1", groupKey = "ig_grp", packageName = "com.instagram.android",
                isGroupSummary = true, isMissedCall = false
            )
        )
        val summary = com.islandx.app.engine.IdleStatusRepository.summarizeUnreadEntries(entries)
        assertEquals(2, summary.whatsappUnreadCount)
        assertEquals(1, summary.instagramUnreadCount)
        assertEquals(1, summary.missedCallCount)
        assertEquals(0, summary.otherUnreadCount)

        val cleanIdle = com.islandx.app.engine.IdleStatusSnapshot()
        val waOnly = cleanIdle.copy(whatsappUnreadCount = 1)
        val igOnly = cleanIdle.copy(instagramUnreadCount = 1)
        val dualWaIg = cleanIdle.copy(whatsappUnreadCount = 2, instagramUnreadCount = 1)
        val tripleAlerts = cleanIdle.copy(whatsappUnreadCount = 1, instagramUnreadCount = 1, missedCallCount = 1)
        assertEquals(94f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, cleanIdle, false), 0.01f)
        assertEquals(98f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, waOnly, false), 0.01f)
        assertEquals(98f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, igOnly, false), 0.01f)
        assertEquals(116f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, dualWaIg, false), 0.01f)
        assertEquals(128f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, tripleAlerts, false), 0.01f)
        // Calibration & disabled mode keep user's exact manual width
        assertEquals(64f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, false, dualWaIg, false), 0.01f)
        assertEquals(64f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, dualWaIg, true), 0.01f)

        // Curated clean theme presets + granular accent swatches expose valid metadata
        val themes = com.islandx.app.state.IslandTheme.entries
        assertEquals(4, themes.size)
        assertTrue(themes.all { it.label.isNotBlank() && it.tagline.isNotBlank() })
        assertTrue(com.islandx.app.state.PillAccentColor.entries.size >= 6)
    }

    @Test
    fun testMissedCallRejectionAndWirelessDebuggingWidth() {
        // Missed calls must NEVER be misclassified as live ongoing calls (Fixes "Missed calls -> Active call 4:27")
        assertFalse(
            CallActivityExtractor.isLiveCallCandidate(
                category = "call",
                flags = 0,
                pkg = "com.vivo.dialer",
                title = "Missed calls",
                text = "Sam (2)",
                rawCallType = 0,
                usesChronometer = false,
                hasAnswerIntent = false,
                hasDeclineIntent = false,
                hasHangupIntent = false,
                hasCallExtras = true
            )
        )
        assertFalse(
            CallActivityExtractor.isLiveCallCandidate(
                category = "missed_call",
                flags = 0,
                pkg = "com.google.android.dialer",
                title = "Sam",
                text = "Missed voice call",
                rawCallType = -1,
                usesChronometer = false,
                hasAnswerIntent = false,
                hasDeclineIntent = false,
                hasHangupIntent = false,
                hasCallExtras = true
            )
        )
        // Genuine incoming & ongoing calls MUST pass
        assertTrue(
            CallActivityExtractor.isLiveCallCandidate(
                category = "call",
                flags = 0,
                pkg = "com.whatsapp",
                title = "Sam",
                text = "Incoming voice call",
                rawCallType = 1,
                usesChronometer = false,
                hasAnswerIntent = true,
                hasDeclineIntent = true,
                hasHangupIntent = false,
                hasCallExtras = true
            )
        )
        assertTrue(
            NotificationExtractor.isMissedCallNotification(
                category = "call",
                title = "Missed calls",
                text = "Sam"
            )
        )

        // Wireless Debugging widens Left Wing cleanly to prevent icon crowding
        val cleanIdle = com.islandx.app.engine.IdleStatusSnapshot()
        val adbWifiIdle = cleanIdle.copy(isWirelessDebuggingEnabled = true)
        val adbPlusAlerts = cleanIdle.copy(
            isWirelessDebuggingEnabled = true,
            whatsappUnreadCount = 2,
            instagramUnreadCount = 1
        )
        assertEquals(
            108f,
            com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, adbWifiIdle, false),
            0.01f
        )
        assertEquals(
            130f,
            com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, adbPlusAlerts, false),
            0.01f
        )

        // Notification previews deduplicate summaries & prioritize missed call / newest timestamp
        val previews = com.islandx.app.engine.IdleStatusRepository.buildNotificationPreviews(
            listOf(
                com.islandx.app.engine.IdleNotificationEntry(
                    key = "sum", groupKey = "g1", packageName = "com.whatsapp",
                    isGroupSummary = true, isMissedCall = false, title = "WhatsApp", text = "2 msgs", appName = "WhatsApp", postTimeMs = 200L
                ),
                com.islandx.app.engine.IdleNotificationEntry(
                    key = "c1", groupKey = "g1", packageName = "com.whatsapp",
                    isGroupSummary = false, isMissedCall = false, title = "Mom", text = "Call uthao", appName = "WhatsApp", postTimeMs = 150L
                ),
                com.islandx.app.engine.IdleNotificationEntry(
                    key = "m1", groupKey = "g2", packageName = "com.android.dialer",
                    isGroupSummary = false, isMissedCall = true, title = "Missed calls", text = "Sam", appName = "Phone", postTimeMs = 100L
                )
            )
        )
        assertEquals(2, previews.size)
        assertEquals("m1", previews[0].key)
        assertEquals("c1", previews[1].key)

        // Camera app detector recognizes OEM camera packages
        assertTrue(com.islandx.app.service.IslandAccessibilityService.isCameraAppPackage("com.android.camera"))
        assertTrue(com.islandx.app.service.IslandAccessibilityService.isCameraAppPackage("com.vivo.camera"))
        assertFalse(com.islandx.app.service.IslandAccessibilityService.isCameraAppPackage("com.whatsapp"))

        // Hotspot + Location + ADB ambient badges compute balanced wing widths without conflict
        val hotspotLocation = cleanIdle.copy(
            isWirelessDebuggingEnabled = true,
            isHotspotEnabled = true,
            isLocationEnabled = true
        )
        assertEquals(
            130f,
            com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, hotspotLocation, false),
            0.01f
        )

        // Idle NEVER runs liquid glow unless unread notification exists (even on Aurora theme)
        assertFalse(
            com.islandx.app.ui.shouldEnableLiquidGlow(
                isActiveSurface = false,
                idleUnreadCount = 0,
                theme = com.islandx.app.state.IslandTheme.AURORA,
                adaptiveGlow = true,
                flowScale = 0.8f
            )
        )
        assertTrue(
            com.islandx.app.ui.shouldEnableLiquidGlow(
                isActiveSurface = false,
                idleUnreadCount = 1,
                theme = com.islandx.app.state.IslandTheme.AURORA,
                adaptiveGlow = true,
                flowScale = 0.8f
            )
        )
        assertTrue(
            com.islandx.app.ui.shouldEnableLiquidGlow(
                isActiveSurface = true,
                idleUnreadCount = 0,
                theme = com.islandx.app.state.IslandTheme.GLASS,
                adaptiveGlow = true,
                flowScale = 0.7f
            )
        )

        // Bluetooth compact pill matches idle-sized width with clean icon + circular battery ring
        val btWidth = computeCompactPillWidthDp(ActivityKind.SYSTEM_EVENT, 0.95f, 64, "system_bluetooth")
        assertTrue(btWidth in 92f..108f)
    }

    @Test
    fun testGyroDeadbandAndBluetoothBatteryWindowAndTimerMath() {
        // Gyro deadband avoids 120Hz snapshot writes on sub-threshold sensor jitter, but snaps cleanly back to 0f
        assertFalse(com.islandx.app.feature.motion.GyroMotionTracker.shouldEmitTiltDelta(0.50f, 0.5015f))
        assertTrue(com.islandx.app.feature.motion.GyroMotionTracker.shouldEmitTiltDelta(0.50f, 0.505f))
        assertTrue(com.islandx.app.feature.motion.GyroMotionTracker.shouldEmitTiltDelta(0.002f, 0f))
        com.islandx.app.feature.motion.GyroMotionTracker.stop()

        // Bluetooth battery carryover survives subsequent battery-less AudioDeviceCallback within 8s window
        assertEquals(
            85,
            com.islandx.app.feature.bluetooth.BluetoothBatteryMonitor.resolveEffectiveBattery(
                name = "Pixel Buds Pro",
                batteryPercent = null,
                nowMs = 15_000L,
                lastPostedDeviceName = "Pixel Buds Pro",
                lastPostedAtMs = 10_000L,
                lastPostedBattery = 85
            )
        )
        assertNull(
            com.islandx.app.feature.bluetooth.BluetoothBatteryMonitor.resolveEffectiveBattery(
                name = "Pixel Buds Pro",
                batteryPercent = null,
                nowMs = 20_000L,
                lastPostedDeviceName = "Pixel Buds Pro",
                lastPostedAtMs = 10_000L,
                lastPostedBattery = 85
            )
        )
        assertNull(
            com.islandx.app.feature.bluetooth.BluetoothBatteryMonitor.resolveEffectiveBattery(
                name = "Other Buds",
                batteryPercent = null,
                nowMs = 11_000L,
                lastPostedDeviceName = "Pixel Buds Pro",
                lastPostedAtMs = 10_000L,
                lastPostedBattery = 85
            )
        )

        // Focus timer remaining seconds uses ceiling division from SystemClock target timestamp
        assertEquals(3, com.islandx.app.feature.utilities.BuiltInUtilitiesManager.computeRemainingSeconds(13_000L, 10_000L))
        assertEquals(3, com.islandx.app.feature.utilities.BuiltInUtilitiesManager.computeRemainingSeconds(12_001L, 10_000L))
        assertEquals(2, com.islandx.app.feature.utilities.BuiltInUtilitiesManager.computeRemainingSeconds(12_000L, 10_000L))
        assertEquals(0, com.islandx.app.feature.utilities.BuiltInUtilitiesManager.computeRemainingSeconds(10_000L, 10_000L))
        assertEquals(0, com.islandx.app.feature.utilities.BuiltInUtilitiesManager.computeRemainingSeconds(9_500L, 10_000L))
    }

    @Test
    fun testProportionalNotificationSizingAndScreenStateFlow() {
        val shortMsg = IslandActivity(
            id = "n_short",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                appName = "WhatsApp",
                title = "Sam",
                subtitle = "Ok",
                notificationPayload = NotificationPayload(
                    sbnKey = "n_short",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    senderName = "Sam",
                    latestMessage = "Ok"
                )
            )
        )
        val longMsg = IslandActivity(
            id = "n_long",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                appName = "WhatsApp",
                title = "Sam",
                subtitle = "Bhai aaj shaam ko 6 baje station pe milte hain, tickets already book ho chuki hain.",
                notificationPayload = NotificationPayload(
                    sbnKey = "n_long",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    senderName = "Sam",
                    latestMessage = "Bhai aaj shaam ko 6 baje station pe milte hain, tickets already book ho chuki hain."
                )
            )
        )
        val compactShortW = computeCompactPillWidthDp(ActivityKind.NOTIFICATION, 1.0f, 64, activity = shortMsg)
        val compactLongW = computeCompactPillWidthDp(ActivityKind.NOTIFICATION, 1.0f, 64, activity = longMsg)
        assertTrue(compactShortW < 190f)
        assertTrue(compactLongW > compactShortW + 60f)

        val shortW = computeExpandedNotificationWidthDp(shortMsg, showInlineReplyBox = false)
        val longW = computeExpandedNotificationWidthDp(longMsg, showInlineReplyBox = false)
        val shortH = computeExpandedHeightDp(shortMsg, showInlineReplyBox = false)
        val longH = computeExpandedHeightDp(longMsg, showInlineReplyBox = false)

        assertEquals(352, shortW)
        assertEquals(352, longW)
        assertTrue(shortH <= 100)
        assertTrue(longH > shortH)

        // Idle location + unread badges widen Idle pill cleanly and Peek dropdown height scales on expand
        val locWithIg = com.islandx.app.engine.IdleStatusSnapshot(
            instagramUnreadCount = 1,
            isLocationEnabled = true
        )
        val igWithoutLoc = com.islandx.app.engine.IdleStatusSnapshot(
            instagramUnreadCount = 1,
            isLocationEnabled = false
        )
        assertTrue(
            com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, locWithIg, false) >
                com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, igWithoutLoc, false)
        )
        val expandablePreview = com.islandx.app.engine.IdleNotificationPreview(
            key = "wa_grp",
            packageName = "com.whatsapp",
            appName = "WhatsApp",
            title = "teamchat",
            text = "Sent a sticker",
            postTimeMs = 1000L,
            conversationTitle = "teamchat",
            messageCount = 4,
            messages = listOf(
                com.islandx.app.engine.NotificationMessageItem("Morgan", "Wait here"),
                com.islandx.app.engine.NotificationMessageItem("Taylor", "Sent a sticker")
            )
        )
        assertTrue(expandablePreview.canInlineExpand)
        val collapsedPeekH = com.islandx.app.ui.cards.computeIdleNotifPeekHeightDp(2, 4, null)
        val expandedPeekH = com.islandx.app.ui.cards.computeIdleNotifPeekHeightDp(2, 4, expandablePreview)
        assertTrue(expandedPeekH > collapsedPeekH)

        // WhatsApp sending/receiving/download status notifications must stay ignored
        assertTrue(
            NotificationExtractor.isTransferProgressText(
                title = "WhatsApp",
                text = "Sending video (45%)",
                hasMessagingStyle = false
            )
        )
        assertTrue(
            NotificationExtractor.isTransferProgressText(
                title = "WhatsApp",
                text = "Downloading media...",
                hasMessagingStyle = false
            )
        )
        assertFalse(
            NotificationExtractor.isTransferProgressText(
                title = "Sam",
                text = "Sending you the address now",
                hasMessagingStyle = true
            )
        )

        // Headphones connected widens Idle pill alongside unread badges so both remain readable
        val waWithHeadphones = com.islandx.app.engine.IdleStatusSnapshot(
            whatsappUnreadCount = 2,
            isBluetoothAudioConnected = true
        )
        val waWithoutHeadphones = com.islandx.app.engine.IdleStatusSnapshot(
            whatsappUnreadCount = 2,
            isBluetoothAudioConnected = false
        )
        assertTrue(
            com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, waWithHeadphones, false) >
                com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, waWithoutHeadphones, false)
        )

        // WhatsApp & Instagram group chats prioritize clean group name ("teamchat") while keeping latest sender for compact
        val waGroupResolved = NotificationExtractor.resolveMessagingTitles(
            convTitle = "teamchat (7 messages)",
            fallbackTitle = "Taylor · teamchat (7 messages)",
            latestSender = "Taylor",
            extractedCount = 4,
            distinctSendersCount = 2,
            appName = "WhatsApp"
        )
        assertEquals("teamchat", waGroupResolved.displayTitle)
        assertEquals("teamchat", waGroupResolved.conversationTitle)
        assertEquals("Taylor", waGroupResolved.latestSender)
        assertEquals(7, waGroupResolved.messageCount)

        val igGroupInbox = NotificationExtractor.extractTextFromExtras(
            rawTitle = "teamchat (4 messages)",
            rawText = "4 new messages",
            bigText = null,
            inboxLines = listOf("Morgan: Wait here", "Taylor: Sent a sticker"),
            appName = "Instagram"
        )
        requireNotNull(igGroupInbox)
        assertEquals("teamchat", igGroupInbox.conversationTitle)
        assertEquals("Taylor", igGroupInbox.senderName)
        assertEquals(4, igGroupInbox.messageCount)

        val compactMorgan = IslandActivity(
            id = "wa_grp",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                appName = "WhatsApp",
                title = "teamchat",
                subtitle = "Wait here",
                notificationPayload = NotificationPayload(
                    sbnKey = "wa_grp",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    conversationTitle = "teamchat",
                    senderName = "Morgan (Dev)",
                    latestMessage = "Wait here",
                    messageCount = 7
                )
            )
        )
        val grpCompactW = computeCompactPillWidthDp(ActivityKind.NOTIFICATION, 1.0f, 64, activity = compactMorgan)
        assertTrue(grpCompactW <= 205f)

        // Screen state flow must track screen off/on transitions even when no Focus timer is running
        com.islandx.app.feature.utilities.BuiltInUtilitiesManager.onScreenStateChanged(false)
        assertFalse(com.islandx.app.feature.utilities.BuiltInUtilitiesManager.isScreenOnFlow.value)
        com.islandx.app.feature.utilities.BuiltInUtilitiesManager.onScreenStateChanged(true)
        assertTrue(com.islandx.app.feature.utilities.BuiltInUtilitiesManager.isScreenOnFlow.value)

        // Idle WhatsApp & Instagram render clean icons only without unread numeric counters
        val multiWaNoCounter = com.islandx.app.engine.IdleStatusSnapshot(whatsappUnreadCount = 6)
        val multiIgNoCounter = com.islandx.app.engine.IdleStatusSnapshot(instagramUnreadCount = 5)
        assertEquals(98f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, multiWaNoCounter, false), 0.01f)
        assertEquals(98f, com.islandx.app.engine.IdleStatusRepository.computeIdlePillWidthDp(64, true, multiIgNoCounter, false), 0.01f)

        // Expanded Peek thread allocates generous height for chrome, messages, gaps, and Open/Clear buttons
        val heavyThread = expandablePreview.copy(
            messages = listOf(
                com.islandx.app.engine.NotificationMessageItem("Morgan (Dev)", "First message line that is fairly long here"),
                com.islandx.app.engine.NotificationMessageItem("Taylor", "Second message line"),
                com.islandx.app.engine.NotificationMessageItem("Morgan (Dev)", "Third message line"),
                com.islandx.app.engine.NotificationMessageItem("Taylor", "Sent a sticker")
            )
        )
        val heavyExpandedH = com.islandx.app.ui.cards.computeIdleNotifPeekHeightDp(2, 4, heavyThread)
        assertTrue(heavyExpandedH >= 285)

        // Sleek Media Send / Download tracker accepts real progress and filters backup/sync noise
        assertEquals(
            LiveActivityExtractor.TransferDirection.UPLOAD,
            LiveActivityExtractor.classifyActiveTransfer(
                pkg = "com.whatsapp",
                category = android.app.Notification.CATEGORY_PROGRESS,
                flags = android.app.Notification.FLAG_ONGOING_EVENT,
                maxProgress = 100,
                curProgress = 45,
                isIndeterminate = false,
                hasMessagingStyle = false,
                title = "WhatsApp",
                text = "Sending video (45%)"
            )
        )
        assertEquals(
            LiveActivityExtractor.TransferDirection.DOWNLOAD,
            LiveActivityExtractor.classifyActiveTransfer(
                pkg = "com.android.chrome",
                category = android.app.Notification.CATEGORY_PROGRESS,
                flags = android.app.Notification.FLAG_ONGOING_EVENT,
                maxProgress = 100,
                curProgress = 62,
                isIndeterminate = false,
                hasMessagingStyle = false,
                title = "video.mp4",
                text = "Downloading · 62%"
            )
        )
        assertEquals(
            LiveActivityExtractor.TransferDirection.NONE,
            LiveActivityExtractor.classifyActiveTransfer(
                pkg = "com.whatsapp",
                category = android.app.Notification.CATEGORY_PROGRESS,
                flags = android.app.Notification.FLAG_ONGOING_EVENT,
                maxProgress = 0,
                curProgress = 0,
                isIndeterminate = true,
                hasMessagingStyle = false,
                title = "WhatsApp",
                text = "Checking for new messages"
            )
        )
        assertEquals(
            LiveActivityExtractor.TransferDirection.NONE,
            LiveActivityExtractor.classifyActiveTransfer(
                pkg = "com.whatsapp",
                category = android.app.Notification.CATEGORY_MESSAGE,
                flags = 0,
                maxProgress = 0,
                curProgress = 0,
                isIndeterminate = false,
                hasMessagingStyle = true,
                title = "Sam",
                text = "Sending video to you now"
            )
        )
        assertEquals(
            LiveActivityExtractor.TransferDirection.NONE,
            LiveActivityExtractor.classifyActiveTransfer(
                pkg = "com.android.chrome",
                category = android.app.Notification.CATEGORY_PROGRESS,
                flags = 0,
                maxProgress = 100,
                curProgress = 100,
                isIndeterminate = false,
                hasMessagingStyle = false,
                title = "video.mp4",
                text = "Download complete"
            )
        )

        // Portrait + Landscape fullscreen media detector
        val appFullWindow = com.islandx.app.service.FullscreenWindowDetector.WindowInfoSnapshot(
            type = android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION,
            top = 0, bottom = 2400, left = 0, right = 1080
        )
        val statusBarWindow = com.islandx.app.service.FullscreenWindowDetector.WindowInfoSnapshot(
            type = android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM,
            top = 0, bottom = 88, left = 0, right = 1080
        )
        assertFalse(
            com.islandx.app.service.FullscreenWindowDetector.evaluateFullscreen(
                windows = listOf(appFullWindow, statusBarWindow),
                screenWidth = 1080, screenHeight = 2400,
                isKeyguardLocked = false, isShadeOpen = false,
                foregroundPkg = "com.whatsapp", foregroundClsLower = "com.whatsapp.homeactivity"
            )
        )
        assertTrue(
            com.islandx.app.service.FullscreenWindowDetector.evaluateFullscreen(
                windows = listOf(appFullWindow),
                screenWidth = 1080, screenHeight = 2400,
                isKeyguardLocked = false, isShadeOpen = false,
                foregroundPkg = "com.google.android.apps.photos", foregroundClsLower = "photoactivity"
            )
        )
        assertFalse(
            com.islandx.app.service.FullscreenWindowDetector.evaluateFullscreen(
                windows = listOf(appFullWindow),
                screenWidth = 1080, screenHeight = 2400,
                isKeyguardLocked = true, isShadeOpen = false,
                foregroundPkg = "com.google.android.apps.photos", foregroundClsLower = "photoactivity"
            )
        )
        assertTrue(
            com.islandx.app.service.FullscreenWindowDetector.evaluateFullscreen(
                windows = listOf(appFullWindow, statusBarWindow),
                screenWidth = 1080, screenHeight = 2400,
                isKeyguardLocked = false, isShadeOpen = false,
                foregroundPkg = "com.whatsapp", foregroundClsLower = "com.whatsapp.mediaview.mediaviewactivity"
            )
        )
        assertTrue(
            com.islandx.app.service.FullscreenWindowDetector.evaluateFullscreen(
                windows = listOf(appFullWindow, statusBarWindow),
                screenWidth = 1080, screenHeight = 2400,
                isKeyguardLocked = false, isShadeOpen = false,
                foregroundPkg = "com.android.VideoPlayer", foregroundClsLower = "com.android.videoplayer.movieviewpublicactivity"
            )
        )

        // Reply-arrow (↳) and redundant sender prefixes must sanitize cleanly on Chris / Jordan messages
        assertEquals("", NotificationExtractor.sanitizeSenderLabel("↳"))
        assertEquals("Jordan", NotificationExtractor.sanitizeSenderLabel("↳ Jordan"))
        val anandSplit = NotificationExtractor.splitEmbeddedSenderPrefix(
            rawText = "Chris: 💜 Sent a sticker",
            preferredSender = NotificationExtractor.sanitizeSenderLabel("↳"),
            appName = "WhatsApp"
        )
        assertEquals("Chris", anandSplit.first)
        assertEquals("💜 Sent a sticker", anandSplit.second)

        val atharvSplit = NotificationExtractor.splitEmbeddedSenderPrefix(
            rawText = "Jordan Lee: not u",
            preferredSender = "↳",
            appName = "WhatsApp"
        )
        assertEquals("Jordan Lee", atharvSplit.first)
        assertEquals("not u", atharvSplit.second)

        // Snug auto-width sizing keeps short "hi" pills compact while widening smoothly for long messages
        val shortHiAct = IslandActivity(
            id = "wa_hi",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                appName = "Instagram",
                title = "nexera",
                subtitle = "hi",
                notificationPayload = NotificationPayload(
                    sbnKey = "wa_hi",
                    packageName = "com.instagram.android",
                    appName = "Instagram",
                    senderName = "nexera",
                    latestMessage = "hi",
                    messageCount = 2
                )
            )
        )
        val longMsgAct = IslandActivity(
            id = "wa_long",
            kind = ActivityKind.NOTIFICATION,
            persistent = false,
            content = ActivityContent(
                appName = "WhatsApp",
                title = "Alex",
                subtitle = "Bro please send all the assignment screenshots right now before 11",
                notificationPayload = NotificationPayload(
                    sbnKey = "wa_long",
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    senderName = "Alex",
                    latestMessage = "Bro please send all the assignment screenshots right now before 11",
                    messageCount = 1
                )
            )
        )
        val shortGeo = com.islandx.app.ui.computeCompactNotificationGeometry(shortHiAct, 0.95f)
        val longGeo = com.islandx.app.ui.computeCompactNotificationGeometry(longMsgAct, 0.95f)
        assertTrue(shortGeo.widthDp < 170f)
        assertTrue(longGeo.widthDp > shortGeo.widthDp + 45f)
        assertEquals(0f, shortGeo.shiftXDp, 0.01f)
        assertEquals(0f, longGeo.shiftXDp, 0.01f)

        // Instagram multi-account notifications must strip user's own account handle ("user_handle")
        val igOwnStripped = NotificationExtractor.extractTextFromExtras(
            rawTitle = "user_handle: (´._.`) (6 messages)",
            rawText = "Yayyy",
            bigText = null,
            inboxLines = listOf(
                "user_handle: (´._.`) : I slept",
                "user_handle: (´._.`) : Yayyy"
            ),
            appName = "Instagram",
            pkg = "com.instagram.android",
            subText = "user_handle"
        )
        requireNotNull(igOwnStripped)
        assertEquals("(´._.`)", igOwnStripped.senderName)
        assertEquals("", igOwnStripped.conversationTitle)
        assertEquals("user_handle", igOwnStripped.accountHandle)

        // Simulate exact Instagram MessagingStyle where style.user="Alex Mercer", convTitle="user_handle",
        // and fallbackTitle="user_handle: Jordan" (must extract sender="Jordan", handle="user_handle", conv="")
        val probeFromTitle = NotificationExtractor.stripMultiAccountPrefix("user_handle: Jordan", "", isInstagram = true)
        assertEquals("Jordan", probeFromTitle.first)
        assertEquals("user_handle", probeFromTitle.second)
        val igPreviewItem = com.islandx.app.engine.IdleNotificationPreview(
            key = "ig_atharv",
            packageName = "com.instagram.android",
            appName = "Instagram",
            title = "Jordan",
            text = "chahiye to bataiyo bhai",
            postTimeMs = 1000L,
            messageCount = 2,
            accountHandle = "user_handle"
        )
        assertEquals("Jordan", igPreviewItem.title)
        assertEquals("user_handle", igPreviewItem.accountHandle)

        val igGroupStripped = NotificationExtractor.extractTextFromExtras(
            rawTitle = "user_handle: teamchat (4 messages)",
            rawText = "4 new messages",
            bigText = null,
            inboxLines = listOf(
                "user_handle: Taylor: hi",
                "user_handle: Morgan: hello"
            ),
            appName = "Instagram",
            pkg = "com.instagram.android",
            subText = "user_handle"
        )
        requireNotNull(igGroupStripped)
        assertEquals("teamchat", igGroupStripped.conversationTitle)
        assertEquals("Morgan", igGroupStripped.senderName)

        // Expanded height for arbitrarily long message stays cleanly bounded inside 480dp visual overlay
        val longExpandedH = com.islandx.app.ui.computeExpandedHeightDp(longMsgAct.copy(
            content = longMsgAct.content.copy(
                subtitle = "Very long paragraph ".repeat(35)
            )
        ), showInlineReplyBox = false)
        assertTrue(longExpandedH in 180..368)
    }
}
