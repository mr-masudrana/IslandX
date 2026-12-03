package com.islandx.app

import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.CutoutHelper
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import com.islandx.app.feature.media.MediaSessionTracker
import com.islandx.app.feature.upi.PhonePeScannerHelper
import com.islandx.app.feature.utilities.EdgeControlHelper
import com.islandx.app.state.CutoutAnchorMode
import com.islandx.app.state.IslandGestureAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseHardeningTest {

    @Test
    fun edgeControlSupportsExtendedOemBrightnessScales() {
        assertEquals(255, EdgeControlHelper.inferScaleMax(180))
        assertEquals(1023, EdgeControlHelper.inferScaleMax(900))
        assertEquals(2047, EdgeControlHelper.inferScaleMax(1500))
        assertEquals(4095, EdgeControlHelper.inferScaleMax(3200))
        assertEquals(8191, EdgeControlHelper.inferScaleMax(6000))
    }

    @Test
    fun quickCallPhoneSanitizationAndLocaleFallback() {
        assertEquals("+15552345678", WhatsAppQuickCallHelper.sanitizePhoneDialString("+1 (555) 234-5678"))
        assertEquals("*123#", WhatsAppQuickCallHelper.sanitizePhoneDialString("*123#"))
        assertNull(WhatsAppQuickCallHelper.sanitizePhoneDialString("12"))

        val contact = QuickCallContact(
            contactId = 7L,
            lookupKey = "k7",
            displayName = "Alex Mercer",
            phoneNumber = "+1 555 234 5678",
            preferredMode = QuickCallMode.PHONE
        )
        assertTrue(contact.hasPhoneNumber())
        assertEquals("Phone Call", QuickCallMode.PHONE.label)

        assertEquals(
            "https://api.whatsapp.com/send?phone=15552345678",
            WhatsAppQuickCallHelper.buildFallbackSendUrl("5552345678", defaultCountryDialCode = "1")
        )
        assertEquals(
            "https://api.whatsapp.com/send?phone=5552345678",
            WhatsAppQuickCallHelper.buildFallbackSendUrl("5552345678", defaultCountryDialCode = "")
        )
    }

    @Test
    fun cutoutAutoCalibrationSupportsLeftCenterRightAndWidePills() {
        val leftCutout = CutoutBounds(
            centerOffsetDp = -140f,
            topDp = 6f,
            bottomDp = 34f,
            widthDp = 24f,
            heightDp = 28f,
            hasCutout = true
        )
        val autoDims = CutoutHelper.computeAutoDimensions(leftCutout, screenWidthDp = 392f, anchorMode = CutoutAnchorMode.AUTO)
        assertEquals(-140, autoDims.xOffset)
        assertEquals(6, autoDims.yOffset)

        val centerOverride = CutoutHelper.computeAutoDimensions(leftCutout, screenWidthDp = 392f, anchorMode = CutoutAnchorMode.CENTER)
        assertEquals(0, centerOverride.xOffset)

        val leftOverride = CutoutHelper.computeAutoDimensions(CutoutBounds(), screenWidthDp = 400f, anchorMode = CutoutAnchorMode.LEFT)
        assertTrue(leftOverride.xOffset < -50)

        val wideDualHole = CutoutBounds(widthDp = 50f, heightDp = 28f, hasCutout = true)
        assertTrue(wideDualHole.clearZoneDp >= 58f)
    }

    @Test
    fun pausedMediaExpiryRespectsTimeoutAndNeverSetting() {
        val t0 = 10_000L
        assertFalse(MediaSessionTracker.isPausedSessionExpired(isPlaying = true, pausedSinceElapsedMs = t0, nowElapsedMs = t0 + 999_999L, timeoutMin = 5))
        assertFalse(MediaSessionTracker.isPausedSessionExpired(isPlaying = false, pausedSinceElapsedMs = t0, nowElapsedMs = t0 + 299_000L, timeoutMin = 5))
        assertTrue(MediaSessionTracker.isPausedSessionExpired(isPlaying = false, pausedSinceElapsedMs = t0, nowElapsedMs = t0 + 300_000L, timeoutMin = 5))
        assertFalse(MediaSessionTracker.isPausedSessionExpired(isPlaying = false, pausedSinceElapsedMs = t0, nowElapsedMs = t0 + 3_600_000L, timeoutMin = 0))
    }

    @Test
    fun gestureMigrationAndQrScoringWorkCorrectly() {
        assertEquals(
            IslandGestureAction.UPI_QR_SCANNER,
            IslandGestureAction.fromStoredName("PHONEPE_SCANNER")
        )
        assertTrue(
            PhonePeScannerHelper.scoreScannerShortcut("scan_qr", "Scan Any QR", "", "app://scan") > 0
        )
        assertTrue(
            PhonePeScannerHelper.scoreScannerShortcut("my_qr", "Show My QR", "", "") < 0
        )
    }
}
