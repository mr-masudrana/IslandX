package com.islandx.app

import com.islandx.app.feature.notifications.OtpDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpDetectorBanglaTest {

    @Test
    fun detectsBanglaOtpWithBanglaDigits() {
        val match = OtpDetector.extractOtp(
            sender = "bKash",
            body = "আপনার ওটিপি কোড ১২৩৪৫৬। কাউকে জানাবেন না।",
            appName = "Messages"
        )
        assertNotNull(match)
        assertEquals("123456", match!!.code)
        assertEquals("bKash", match.provider)
    }

    @Test
    fun detectsBanglaVerificationCodeWithColon() {
        val match = OtpDetector.extractOtp(
            sender = "Nagad",
            body = "আপনার ভেরিফিকেশন কোড: ৯৮৭৬৫৪",
            appName = "Messages"
        )
        assertNotNull(match)
        assertEquals("987654", match!!.code)
    }

    @Test
    fun recognisesBangladeshiBrandFromGenericSmsSender() {
        val match = OtpDetector.extractOtp(
            sender = "16216",
            body = "Your Nagad verification code is 4821",
            appName = "Messages"
        )
        assertNotNull(match)
        assertEquals("4821", match!!.code)
        assertEquals("Nagad", match.provider)
    }

    @Test
    fun ignoresBanglaAmountWithoutOtpContext() {
        val match = OtpDetector.extractOtp(
            sender = "bKash",
            body = "আপনার একাউন্টে ১৫০০ টাকা জমা হয়েছে",
            appName = "Messages"
        )
        assertNull(match)
    }

    @Test
    fun prefersCodeOverTakaAmountInSameMessage() {
        val match = OtpDetector.extractOtp(
            sender = "bKash",
            body = "ওটিপি ১২৩৪৫৬। ১৫০০ টাকা পরিশোধের জন্য এটি ব্যবহার করুন",
            appName = "Messages"
        )
        assertNotNull(match)
        assertEquals("123456", match!!.code)
    }

    @Test
    fun containsOtpCodeMatchesAcrossBanglaAndAsciiDigits() {
        assertTrue(OtpDetector.containsOtpCode("আপনার কোড ১২৩৪৫৬", "123456"))
    }
}
