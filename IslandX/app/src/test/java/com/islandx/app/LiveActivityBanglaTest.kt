package com.islandx.app

import com.islandx.app.feature.live.LiveActivityExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveActivityBanglaTest {

    @Test
    fun mapsEtaWithBanglaDigitsAndUnits() {
        val parsed = LiveActivityExtractor.parseDisplayStrings(
            pkg = LiveActivityExtractor.MAPS_PACKAGE,
            appName = "Maps",
            title = "২৫০ মি · এমজি রোডে ডানে ঘুরুন",
            text = "১৪ মিনিট (৫.২ কিমি)",
            subText = ""
        )
        assertEquals("14m", parsed.etaChip)
    }

    @Test
    fun decimalDistanceAndDurationAreNotTruncated() {
        assertEquals("5.2km", LiveActivityExtractor.extractCompactEta("5.2 km", "", ""))
        assertEquals("5.2km", LiveActivityExtractor.extractCompactEta("৫.২ কিমি", "", ""))
        assertEquals("1.5h", LiveActivityExtractor.extractCompactEta("1.5 hrs", "", ""))
    }

    @Test
    fun hoursAndHindiUnitsAreRecognised() {
        assertEquals("1h", LiveActivityExtractor.extractCompactEta("১ ঘণ্টা ২০ মিনিট", "", ""))
        assertEquals("11m", LiveActivityExtractor.extractCompactEta("११ मिनट", "", ""))
    }

    @Test
    fun arrivalClockTimeWithBanglaDigits() {
        assertEquals("8:51PM", LiveActivityExtractor.extractCompactEta("", "", "ETA ৮:৫১ PM"))
    }

    @Test
    fun banglaDeliveryStages() {
        val pkg = "com.quickmart.futureexpress"
        assertEquals(
            LiveActivityExtractor.DeliveryStage.PICKED_UP,
            LiveActivityExtractor.inferDeliveryStage(pkg, "রাইডার রওনা হয়েছে", "৮ মিনিটে আসছেন", "")
        )
        assertEquals(
            LiveActivityExtractor.DeliveryStage.ARRIVING,
            LiveActivityExtractor.inferDeliveryStage(pkg, "রাইডার", "১ মিনিটে পৌঁছাবে", "")
        )
        assertEquals(
            LiveActivityExtractor.DeliveryStage.CONFIRMED,
            LiveActivityExtractor.inferDeliveryStage(pkg, "আপনার অর্ডার নিশ্চিত হয়েছে", "", "")
        )
    }

    @Test
    fun banglaTrackingNotificationIsRecognisedAsLiveCandidate() {
        assertTrue(
            LiveActivityExtractor.isPredictiveLiveTrackingCandidate(
                pkg = "com.quickmart.futureexpress",
                category = "progress",
                hasProgressBar = true,
                title = "অর্ডার রওনা হয়েছে",
                text = "রাইডার ১১ মিনিটে আসছেন"
            )
        )
    }
}
