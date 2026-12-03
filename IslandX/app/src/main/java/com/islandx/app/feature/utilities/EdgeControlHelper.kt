package com.islandx.app.feature.utilities

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.islandx.app.feature.common.AppLaunchHelper
import kotlin.math.roundToInt

/**
 * Shared Brightness & Media Volume helper for the Notch Edge Scrubber HUD.
 * Auto-detects OEM extended brightness scales (255, 1023, 2047, 4095) so non-AOSP devices
 * never accidentally dim down to 6% when dragging the brightness scrubber.
 */
object EdgeControlHelper {

    @Volatile
    private var observedMaxBrightness: Int = 255

    fun canWriteSystemSettings(context: Context): Boolean {
        return try {
            Settings.System.canWrite(context)
        } catch (_: Throwable) {
            false
        }
    }

    fun openWriteSettingsScreen(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}")
        )
        return AppLaunchHelper.safeStartActivity(context, intent)
    }

    private fun resolveMaxBrightness(context: Context, currentRaw: Int): Int {
        val fromObserved = inferScaleMax(currentRaw)
        if (fromObserved > observedMaxBrightness) {
            observedMaxBrightness = fromObserved
        }
        if (observedMaxBrightness <= 255) {
            try {
                val resId = context.resources.getIdentifier(
                    "config_screenBrightnessSettingMaximum",
                    "integer",
                    "android"
                )
                if (resId != 0) {
                    val cfgMax = context.resources.getInteger(resId)
                    if (cfgMax > observedMaxBrightness) {
                        observedMaxBrightness = cfgMax.coerceIn(255, 16383)
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return observedMaxBrightness.coerceAtLeast(255)
    }

    internal fun inferScaleMax(rawBrightness: Int): Int {
        return when {
            rawBrightness > 4095 -> 8191
            rawBrightness > 2047 -> 4095
            rawBrightness > 1023 -> 2047
            rawBrightness > 255 -> 1023
            else -> 255
        }
    }

    fun readBrightnessFraction(context: Context): Float {
        return try {
            val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val maxB = resolveMaxBrightness(context, raw)
            brightnessIntToFraction(raw, maxBrightness = maxB)
        } catch (_: Throwable) {
            0.5f
        }
    }

    fun writeBrightnessFraction(context: Context, fraction: Float): Boolean {
        if (!canWriteSystemSettings(context)) return false
        return try {
            val resolver = context.contentResolver
            val cur = Settings.System.getInt(resolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val maxB = resolveMaxBrightness(context, cur)
            val currentMode = Settings.System.getInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
            )
            if (currentMode != Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
                // Remember that adaptive brightness was on so it can be restored later
                markAutoBrightnessDisabled(context, true)
                Settings.System.putInt(
                    resolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
            }
            Settings.System.putInt(
                resolver,
                Settings.System.SCREEN_BRIGHTNESS,
                fractionToBrightnessInt(fraction, maxBrightness = maxB)
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Brings adaptive (automatic) brightness back if the scrubber switched it off.
     * Called when the island service stops.
     */
    fun restoreAutoBrightnessIfNeeded(context: Context) {
        try {
            if (!wasAutoBrightnessDisabled(context)) return
            markAutoBrightnessDisabled(context, false)
            if (!canWriteSystemSettings(context)) return
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
            )
        } catch (_: Throwable) {
        }
    }

    private const val PREFS_NAME = "edge_control_state"
    private const val KEY_AUTO_DISABLED = "auto_brightness_disabled_by_island"

    private fun markAutoBrightnessDisabled(context: Context, disabled: Boolean) {
        try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTO_DISABLED, disabled)
                .apply()
        } catch (_: Throwable) {
        }
    }

    private fun wasAutoBrightnessDisabled(context: Context): Boolean {
        return try {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_DISABLED, false)
        } catch (_: Throwable) {
            false
        }
    }

    fun readVolumeFraction(context: Context): Float {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0.5f
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.getStreamMinVolume(AudioManager.STREAM_MUSIC) else 0
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            ((cur - min).toFloat() / (max - min).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        } catch (_: Throwable) {
            0.5f
        }
    }

    fun writeVolumeFraction(context: Context, fraction: Float): Int {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 0
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) am.getStreamMinVolume(AudioManager.STREAM_MUSIC) else 0
            val target = fractionToVolumeStep(fraction, min, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            target
        } catch (_: Throwable) {
            0
        }
    }

    fun brightnessIntToFraction(rawBrightness: Int, maxBrightness: Int = 255): Float {
        val hi = maxBrightness.coerceAtLeast(255)
        val lo = (hi * 0.04f).roundToInt().coerceAtLeast(10).coerceAtMost(hi - 1)
        return ((rawBrightness.coerceIn(lo, hi) - lo).toFloat() / (hi - lo).toFloat()).coerceIn(0f, 1f)
    }

    fun fractionToBrightnessInt(fraction: Float, maxBrightness: Int = 255): Int {
        val hi = maxBrightness.coerceAtLeast(255)
        val lo = (hi * 0.04f).roundToInt().coerceAtLeast(10).coerceAtMost(hi - 1)
        return (lo.toFloat() + fraction.coerceIn(0f, 1f) * (hi - lo).toFloat()).roundToInt().coerceIn(lo, hi)
    }

    fun fractionToVolumeStep(fraction: Float, minStep: Int, maxStep: Int): Int {
        val lo = minStep.coerceAtMost(maxStep)
        val hi = maxStep.coerceAtLeast(lo)
        return (lo + fraction.coerceIn(0f, 1f) * (hi - lo)).roundToInt().coerceIn(lo, hi)
    }
}
