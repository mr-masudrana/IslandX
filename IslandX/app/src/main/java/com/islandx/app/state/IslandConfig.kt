package com.islandx.app.state

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

enum class IslandTheme(
    val label: String,
    val tagline: String,
    val accentHex: Long,
    val secondaryHex: Long,
    val defaultGlow: Boolean?
) {
    CLASSIC("Classic", "Pure OLED black + crisp hairline", 0xFFE5E7EB, 0xFF6B7280, null),
    GLASS("Glass", "Sculpted smoky capsule + top bevel", 0xFFCBD5E1, 0xFF64748B, true),
    AURORA("Aurora", "Adaptive liquid flow synced to content", 0xFF818CF8, 0xFF38BDF8, true),
    STEALTH("Stealth", "Silent idle silhouette, clean active rim", 0xFF9CA3AF, 0xFF4B5563, false)
}

enum class PillAccentColor(
    val label: String,
    val colorHex: Long?
) {
    AUTO("Auto", null),
    TITANIUM("Silver", 0xFFE5E7EB),
    BLUE("Blue", 0xFF38BDF8),
    EMERALD("Green", 0xFF30D158),
    VIOLET("Violet", 0xFF818CF8),
    AMBER("Amber", 0xFFFF9F0A),
    ROSE("Rose", 0xFFFF375F)
}

enum class MediaAmbientMode {
    BLUR_GLOW,  // Ultra-light 56x56 pre-blurred video/album cover + vignette backdrop
    GRADIENT,   // Lightweight dual-tone cover palette gradient (no bitmap pass)
    OFF         // Pure pitch-black OLED surface
}

enum class CutoutAnchorMode(val label: String) {
    AUTO("Auto (Detect Cutout)"),
    CENTER("Center Hole-Punch"),
    LEFT("Left Corner"),
    RIGHT("Right Corner")
}

enum class IslandIdleSwipeAction(val label: String) {
    QUICK_CALLS("Quick Calls Dock"),
    DROP_SHELF("Drop Shelf"),
    APP_ARC("App Arc"),
    EDGE_SCRUBBER("Brightness & Volume"),
    MEDIA_NEXT("Next Track"),
    MEDIA_PREV("Previous Track"),
    NONE("Disabled")
}

enum class IslandGestureAction(val label: String) {
    UPI_QR_SCANNER("QR / Payment Scanner"),
    TOGGLE_TORCH("Flashlight Toggle"),
    MEDIA_PLAY_PAUSE("Play / Pause Media"),
    FOCUS_TIMER_25("Focus Timer"),
    OPEN_EDGE_SCRUBBER("Brightness & Volume"),
    OPEN_QUICK_CALLS("Quick Calls Dock"),
    OPEN_DROP_SHELF("Drop Shelf"),
    OPEN_APP_ARC("App Arc"),
    LAUNCH_CUSTOM_APP("Launch Selected App"),
    NONE("Disabled");

    companion object {
        fun fromStoredName(name: String?): IslandGestureAction? {
            if (name.isNullOrBlank()) return null
            if (name == "PHONEPE_SCANNER") return UPI_QR_SCANNER
            return entries.firstOrNull { it.name == name }
        }
    }
}

@Immutable
data class IslandDimensions(
    val xOffset: Int = 0,         // Horizontal nudge in dp (-180 to +180)
    val yOffset: Int = 6,         // Floating top gap in dp (0 to 24)
    val idleWidth: Int = 64,      // Idle pill width around camera in dp (34 to 200)
    val idleHeight: Int = 28,     // Idle pill height around camera in dp (22 to 40)
    val cornerRadius: Int = 14    // Corner curve radius in dp (6 to 20)
)

@Immutable
data class IslandAppearanceSettings(
    val theme: IslandTheme = IslandTheme.CLASSIC,
    val adaptiveGlow: Boolean = true,
    val flowIntensityPercent: Int = 75,
    val borderWidthTenths: Int = 10,
    val borderOpacityPercent: Int = 55,
    val accentColorMode: PillAccentColor = PillAccentColor.AUTO,
    val topBevelEnabled: Boolean = true,
    val gyroDepthEnabled: Boolean = true,
    val bounceEnabled: Boolean = true,
    val mediaAmbientMode: MediaAmbientMode = MediaAmbientMode.BLUR_GLOW,
    val notificationQuickReply: Boolean = true,
    val quickCallsEnabled: Boolean = true,
    val defaultQuickCallMode: QuickCallMode = QuickCallMode.PHONE,
    val doubleTapScannerEnabled: Boolean = true,
    val doubleTapAction: IslandGestureAction = IslandGestureAction.TOGGLE_TORCH,
    val preferredQrAppPackage: String = "",
    val doubleTapCustomAppPackage: String = "",
    val swipeRightAction: IslandIdleSwipeAction = IslandIdleSwipeAction.QUICK_CALLS,
    val swipeLeftAction: IslandIdleSwipeAction = IslandIdleSwipeAction.DROP_SHELF,
    val holdAction: IslandGestureAction = IslandGestureAction.OPEN_APP_ARC,
    val holdDelayMs: Int = 550,
    val cutoutAnchorMode: CutoutAnchorMode = CutoutAnchorMode.AUTO,
    val pinnedArcApps: List<String> = emptyList(),
    val hapticsEnabled: Boolean = true,
    val showOnLockScreen: Boolean = true,
    val hideSensitiveOnLockScreen: Boolean = true,
    val hideInLandscape: Boolean = true,
    val hideInShade: Boolean = true,
    val hideInCamera: Boolean = true,
    val showIdleAmbientStatus: Boolean = true,
    val scalePercent: Int = 95,
    val enableCalls: Boolean = true,
    val enableMedia: Boolean = true,
    val pausedMediaTimeoutMin: Int = 10,
    val enableNotifications: Boolean = true,
    val notificationSwipeCancelsSystem: Boolean = false,
    val blockedNotifPackages: Set<String> = emptySet(),
    val enableOtpDetection: Boolean = true,
    val maskOtpInCompact: Boolean = false,
    val enableLiveActivities: Boolean = true,
    val enableChargingAlerts: Boolean = true,
    val enableRingerAlerts: Boolean = true,
    val enableBluetoothAlerts: Boolean = true,
    val enableDeveloperAdbBadges: Boolean = false,
    val autoCaptureClipboard: Boolean = false,
    val focusTimerMinutes: Int = 25,
    val timerSoundEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val hasManualCalibration: Boolean = false
)

class IslandConfig private constructor(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences("dynamic_island_prefs", Context.MODE_PRIVATE)
    private val configScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var avatarLoadJob: Job? = null

    private val _dimensionsFlow = MutableStateFlow(loadDimensions())
    val dimensionsFlow = _dimensionsFlow.asStateFlow()

    private val _appearanceFlow = MutableStateFlow(loadAppearance())
    val appearanceFlow = _appearanceFlow.asStateFlow()

    private val _quickCallContactsFlow = MutableStateFlow(loadQuickCallContacts())
    val quickCallContactsFlow = _quickCallContactsFlow.asStateFlow()

    private val _quickCallAvatarsFlow = MutableStateFlow<Map<Long, Bitmap>>(emptyMap())
    val quickCallAvatarsFlow = _quickCallAvatarsFlow.asStateFlow()
    private val loadedAvatarUris = ConcurrentHashMap<Long, String>()

    private val _calibrationPreviewFlow = MutableStateFlow(false)
    val calibrationPreviewFlow = _calibrationPreviewFlow.asStateFlow()

    private val _forceIdlePreviewFlow = MutableStateFlow(false)
    val forceIdlePreviewFlow = _forceIdlePreviewFlow.asStateFlow()

    init {
        refreshQuickCallAvatars()
        if (_quickCallContactsFlow.value.isNotEmpty()) {
            configScope.launch {
                val synced = WhatsAppQuickCallHelper.refreshContactsList(appContext, _quickCallContactsFlow.value)
                if (synced != _quickCallContactsFlow.value) {
                    val limited = synced.take(WhatsAppQuickCallHelper.MAX_QUICK_CALL_CONTACTS)
                    prefs.edit()
                        .putString("quick_call_contacts_json", WhatsAppQuickCallHelper.serializeContacts(limited))
                        .apply()
                    _quickCallContactsFlow.value = limited
                    refreshQuickCallAvatars()
                }
            }
        }
    }

    @Volatile
    var isServiceRunningRuntime: Boolean = false

    var isUserEnabled: Boolean
        get() = prefs.getBoolean("user_enabled", false)
        set(value) = prefs.edit().putBoolean("user_enabled", value).apply()

    @Synchronized
    private fun updateAppearance(
        prefEdit: SharedPreferences.Editor.() -> Unit,
        transform: (IslandAppearanceSettings) -> IslandAppearanceSettings
    ) {
        prefs.edit().apply(prefEdit).apply()
        _appearanceFlow.value = transform(_appearanceFlow.value)
    }

    var theme: IslandTheme
        get() = _appearanceFlow.value.theme
        set(value) = updateAppearance(
            prefEdit = {
                putString("island_theme", value.name)
                val autoGlow = value.defaultGlow ?: _appearanceFlow.value.adaptiveGlow
                putBoolean("adaptive_glow", autoGlow)
            },
            transform = {
                val autoGlow = value.defaultGlow ?: it.adaptiveGlow
                it.copy(theme = value, adaptiveGlow = autoGlow)
            }
        )

    var scalePercent: Int
        get() = _appearanceFlow.value.scalePercent
        set(value) {
            val clamped = value.coerceIn(75, 130)
            updateAppearance(
                prefEdit = { putInt("scale_percent", clamped) },
                transform = { it.copy(scalePercent = clamped) }
            )
        }

    var hideInLandscape: Boolean
        get() = _appearanceFlow.value.hideInLandscape
        set(value) = updateAppearance(
            prefEdit = { putBoolean("hide_in_landscape", value) },
            transform = { it.copy(hideInLandscape = value) }
        )

    var hideInShade: Boolean
        get() = _appearanceFlow.value.hideInShade
        set(value) = updateAppearance(
            prefEdit = { putBoolean("hide_in_shade", value) },
            transform = { it.copy(hideInShade = value) }
        )

    var hideInCamera: Boolean
        get() = _appearanceFlow.value.hideInCamera
        set(value) = updateAppearance(
            prefEdit = { putBoolean("hide_in_camera", value) },
            transform = { it.copy(hideInCamera = value) }
        )

    var adaptiveGlow: Boolean
        get() = _appearanceFlow.value.adaptiveGlow
        set(value) = updateAppearance(
            prefEdit = { putBoolean("adaptive_glow", value) },
            transform = { it.copy(adaptiveGlow = value) }
        )

    var mediaAmbientMode: MediaAmbientMode
        get() = _appearanceFlow.value.mediaAmbientMode
        set(value) = updateAppearance(
            prefEdit = { putString("media_ambient_mode", value.name) },
            transform = { it.copy(mediaAmbientMode = value) }
        )

    var notificationQuickReply: Boolean
        get() = _appearanceFlow.value.notificationQuickReply
        set(value) = updateAppearance(
            prefEdit = { putBoolean("notif_quick_reply", value) },
            transform = { it.copy(notificationQuickReply = value) }
        )

    var quickCallsEnabled: Boolean
        get() = _appearanceFlow.value.quickCallsEnabled
        set(value) = updateAppearance(
            prefEdit = { putBoolean("quick_calls_enabled", value) },
            transform = { it.copy(quickCallsEnabled = value) }
        )

    var defaultQuickCallMode: QuickCallMode
        get() = _appearanceFlow.value.defaultQuickCallMode
        set(value) = updateAppearance(
            prefEdit = { putString("default_quick_call_mode", value.name) },
            transform = { it.copy(defaultQuickCallMode = value) }
        )

    var showIdleAmbientStatus: Boolean
        get() = _appearanceFlow.value.showIdleAmbientStatus
        set(value) = updateAppearance(
            prefEdit = { putBoolean("show_idle_ambient_status", value) },
            transform = { it.copy(showIdleAmbientStatus = value) }
        )

    var doubleTapScannerEnabled: Boolean
        get() = _appearanceFlow.value.doubleTapScannerEnabled
        set(value) = updateAppearance(
            prefEdit = {
                val nextAction = if (value) {
                    if (_appearanceFlow.value.doubleTapAction == IslandGestureAction.NONE) {
                        IslandGestureAction.TOGGLE_TORCH
                    } else {
                        _appearanceFlow.value.doubleTapAction
                    }
                } else {
                    IslandGestureAction.NONE
                }
                putBoolean("double_tap_scanner", value)
                putString("double_tap_action", nextAction.name)
            },
            transform = {
                val nextAction = if (value) {
                    if (it.doubleTapAction == IslandGestureAction.NONE) {
                        IslandGestureAction.TOGGLE_TORCH
                    } else {
                        it.doubleTapAction
                    }
                } else {
                    IslandGestureAction.NONE
                }
                it.copy(doubleTapScannerEnabled = value, doubleTapAction = nextAction)
            }
        )

    var doubleTapAction: IslandGestureAction
        get() = _appearanceFlow.value.doubleTapAction
        set(value) {
            val enabled = value != IslandGestureAction.NONE
            updateAppearance(
                prefEdit = {
                    putString("double_tap_action", value.name)
                    putBoolean("double_tap_scanner", enabled)
                },
                transform = { it.copy(doubleTapAction = value, doubleTapScannerEnabled = enabled) }
            )
        }

    var preferredQrAppPackage: String
        get() = _appearanceFlow.value.preferredQrAppPackage
        set(value) {
            val clean = value.trim()
            updateAppearance(
                prefEdit = { putString("preferred_qr_app_package", clean) },
                transform = { it.copy(preferredQrAppPackage = clean) }
            )
        }

    var doubleTapCustomAppPackage: String
        get() = _appearanceFlow.value.doubleTapCustomAppPackage
        set(value) {
            val clean = value.trim()
            updateAppearance(
                prefEdit = { putString("double_tap_custom_app_package", clean) },
                transform = { it.copy(doubleTapCustomAppPackage = clean) }
            )
        }

    var swipeRightAction: IslandIdleSwipeAction
        get() = _appearanceFlow.value.swipeRightAction
        set(value) = updateAppearance(
            prefEdit = { putString("swipe_right_action", value.name) },
            transform = { it.copy(swipeRightAction = value) }
        )

    var swipeLeftAction: IslandIdleSwipeAction
        get() = _appearanceFlow.value.swipeLeftAction
        set(value) = updateAppearance(
            prefEdit = { putString("swipe_left_action", value.name) },
            transform = { it.copy(swipeLeftAction = value) }
        )

    var holdAction: IslandGestureAction
        get() = _appearanceFlow.value.holdAction
        set(value) = updateAppearance(
            prefEdit = { putString("hold_action", value.name) },
            transform = { it.copy(holdAction = value) }
        )

    var holdDelayMs: Int
        get() = _appearanceFlow.value.holdDelayMs
        set(value) {
            val clamped = value.coerceIn(300, 1200)
            updateAppearance(
                prefEdit = { putInt("hold_delay_ms", clamped) },
                transform = { it.copy(holdDelayMs = clamped) }
            )
        }

    var cutoutAnchorMode: CutoutAnchorMode
        get() = _appearanceFlow.value.cutoutAnchorMode
        set(value) = updateAppearance(
            prefEdit = { putString("cutout_anchor_mode", value.name) },
            transform = { it.copy(cutoutAnchorMode = value) }
        )

    var hapticsEnabled: Boolean
        get() = _appearanceFlow.value.hapticsEnabled
        set(value) = updateAppearance(
            prefEdit = { putBoolean("haptics_enabled", value) },
            transform = { it.copy(hapticsEnabled = value) }
        )

    var showOnLockScreen: Boolean
        get() = _appearanceFlow.value.showOnLockScreen
        set(value) = updateAppearance(
            prefEdit = { putBoolean("show_on_lock_screen", value) },
            transform = { it.copy(showOnLockScreen = value) }
        )

    var hideSensitiveOnLockScreen: Boolean
        get() = _appearanceFlow.value.hideSensitiveOnLockScreen
        set(value) = updateAppearance(
            prefEdit = { putBoolean("hide_sensitive_lockscreen", value) },
            transform = { it.copy(hideSensitiveOnLockScreen = value) }
        )

    var gyroDepthEnabled: Boolean
        get() = _appearanceFlow.value.gyroDepthEnabled
        set(value) = updateAppearance(
            prefEdit = { putBoolean("gyro_depth_enabled", value) },
            transform = { it.copy(gyroDepthEnabled = value) }
        )

    var flowIntensityPercent: Int
        get() = _appearanceFlow.value.flowIntensityPercent
        set(value) {
            val clamped = value.coerceIn(0, 100)
            updateAppearance(
                prefEdit = { putInt("flow_intensity_percent", clamped) },
                transform = { it.copy(flowIntensityPercent = clamped) }
            )
        }

    var borderWidthTenths: Int
        get() = _appearanceFlow.value.borderWidthTenths
        set(value) {
            val clamped = value.coerceIn(0, 24)
            updateAppearance(
                prefEdit = { putInt("border_width_tenths", clamped) },
                transform = { it.copy(borderWidthTenths = clamped) }
            )
        }

    var borderOpacityPercent: Int
        get() = _appearanceFlow.value.borderOpacityPercent
        set(value) {
            val clamped = value.coerceIn(0, 100)
            updateAppearance(
                prefEdit = { putInt("border_opacity_percent", clamped) },
                transform = { it.copy(borderOpacityPercent = clamped) }
            )
        }

    var accentColorMode: PillAccentColor
        get() = _appearanceFlow.value.accentColorMode
        set(value) = updateAppearance(
            prefEdit = { putString("accent_color_mode", value.name) },
            transform = { it.copy(accentColorMode = value) }
        )

    var topBevelEnabled: Boolean
        get() = _appearanceFlow.value.topBevelEnabled
        set(value) = updateAppearance(
            prefEdit = { putBoolean("top_bevel_enabled", value) },
            transform = { it.copy(topBevelEnabled = value) }
        )

    var bounceEnabled: Boolean
        get() = _appearanceFlow.value.bounceEnabled
        set(value) = updateAppearance(
            prefEdit = { putBoolean("bounce_enabled", value) },
            transform = { it.copy(bounceEnabled = value) }
        )

    var enableCalls: Boolean
        get() = _appearanceFlow.value.enableCalls
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_calls", value) },
            transform = { it.copy(enableCalls = value) }
        )

    var enableMedia: Boolean
        get() = _appearanceFlow.value.enableMedia
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_media", value) },
            transform = { it.copy(enableMedia = value) }
        )

    var pausedMediaTimeoutMin: Int
        get() = _appearanceFlow.value.pausedMediaTimeoutMin
        set(value) {
            val clamped = value.coerceIn(0, 60)
            updateAppearance(
                prefEdit = { putInt("paused_media_timeout_min", clamped) },
                transform = { it.copy(pausedMediaTimeoutMin = clamped) }
            )
        }

    var enableNotifications: Boolean
        get() = _appearanceFlow.value.enableNotifications
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_notifications", value) },
            transform = { it.copy(enableNotifications = value) }
        )

    var notificationSwipeCancelsSystem: Boolean
        get() = _appearanceFlow.value.notificationSwipeCancelsSystem
        set(value) = updateAppearance(
            prefEdit = { putBoolean("notif_swipe_cancels_system", value) },
            transform = { it.copy(notificationSwipeCancelsSystem = value) }
        )

    fun setBlockedNotifPackages(packages: Set<String>) {
        val cleaned = packages.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        updateAppearance(
            prefEdit = { putStringSet("blocked_notif_packages", cleaned) },
            transform = { it.copy(blockedNotifPackages = cleaned) }
        )
    }

    var enableOtpDetection: Boolean
        get() = _appearanceFlow.value.enableOtpDetection
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_otp_detection", value) },
            transform = { it.copy(enableOtpDetection = value) }
        )

    var maskOtpInCompact: Boolean
        get() = _appearanceFlow.value.maskOtpInCompact
        set(value) = updateAppearance(
            prefEdit = { putBoolean("mask_otp_in_compact", value) },
            transform = { it.copy(maskOtpInCompact = value) }
        )

    var enableLiveActivities: Boolean
        get() = _appearanceFlow.value.enableLiveActivities
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_live_activities", value) },
            transform = { it.copy(enableLiveActivities = value) }
        )

    var enableChargingAlerts: Boolean
        get() = _appearanceFlow.value.enableChargingAlerts
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_charging_alerts", value) },
            transform = { it.copy(enableChargingAlerts = value) }
        )

    var enableRingerAlerts: Boolean
        get() = _appearanceFlow.value.enableRingerAlerts
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_ringer_alerts", value) },
            transform = { it.copy(enableRingerAlerts = value) }
        )

    var enableBluetoothAlerts: Boolean
        get() = _appearanceFlow.value.enableBluetoothAlerts
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_bluetooth_alerts", value) },
            transform = { it.copy(enableBluetoothAlerts = value) }
        )

    var enableDeveloperAdbBadges: Boolean
        get() = _appearanceFlow.value.enableDeveloperAdbBadges
        set(value) = updateAppearance(
            prefEdit = { putBoolean("enable_dev_adb_badges", value) },
            transform = { it.copy(enableDeveloperAdbBadges = value) }
        )

    var autoCaptureClipboard: Boolean
        get() = _appearanceFlow.value.autoCaptureClipboard
        set(value) = updateAppearance(
            prefEdit = { putBoolean("auto_capture_clipboard", value) },
            transform = { it.copy(autoCaptureClipboard = value) }
        )

    var focusTimerMinutes: Int
        get() = _appearanceFlow.value.focusTimerMinutes
        set(value) {
            val clamped = value.coerceIn(1, 180)
            updateAppearance(
                prefEdit = { putInt("focus_timer_minutes", clamped) },
                transform = { it.copy(focusTimerMinutes = clamped) }
            )
        }

    var timerSoundEnabled: Boolean
        get() = _appearanceFlow.value.timerSoundEnabled
        set(value) = updateAppearance(
            prefEdit = { putBoolean("timer_sound_enabled", value) },
            transform = { it.copy(timerSoundEnabled = value) }
        )

    var onboardingCompleted: Boolean
        get() = _appearanceFlow.value.onboardingCompleted
        set(value) = updateAppearance(
            prefEdit = { putBoolean("onboarding_completed", value) },
            transform = { it.copy(onboardingCompleted = value) }
        )

    var hasManualCalibration: Boolean
        get() = _appearanceFlow.value.hasManualCalibration
        set(value) = updateAppearance(
            prefEdit = { putBoolean("has_manual_calibration", value) },
            transform = { it.copy(hasManualCalibration = value) }
        )

    fun setPinnedArcApps(packages: List<String>) {
        val limited = packages.distinct().take(5)
        updateAppearance(
            prefEdit = { putString("pinned_arc_apps_csv", limited.joinToString(",")) },
            transform = { it.copy(pinnedArcApps = limited) }
        )
    }

    private fun loadQuickCallContacts(): List<QuickCallContact> {
        return WhatsAppQuickCallHelper.deserializeContacts(prefs.getString("quick_call_contacts_json", null))
    }

    fun setQuickCallContacts(contacts: List<QuickCallContact>) {
        val limited = contacts.take(WhatsAppQuickCallHelper.MAX_QUICK_CALL_CONTACTS)
        val json = WhatsAppQuickCallHelper.serializeContacts(limited)
        prefs.edit().putString("quick_call_contacts_json", json).apply()
        _quickCallContactsFlow.value = limited
        refreshQuickCallAvatars()
    }

    fun setQuickCallContactMode(contactId: Long, mode: QuickCallMode) {
        val updated = _quickCallContactsFlow.value.map { c ->
            if (c.contactId == contactId) c.copy(preferredMode = mode) else c
        }
        setQuickCallContacts(updated)
    }

    fun toggleQuickCallMode(contactId: Long) {
        val updated = _quickCallContactsFlow.value.map { c ->
            if (c.contactId == contactId) {
                val hasWhatsAppVoice = c.voiceDataId != null || c.hasPhoneNumber()
                val hasWhatsAppVideo = c.videoDataId != null
                val nextMode = when (c.preferredMode) {
                    QuickCallMode.PHONE -> if (hasWhatsAppVoice) QuickCallMode.VOICE else QuickCallMode.PHONE
                    QuickCallMode.VOICE -> when {
                        hasWhatsAppVideo -> QuickCallMode.VIDEO
                        c.hasPhoneNumber() -> QuickCallMode.PHONE
                        else -> QuickCallMode.VOICE
                    }
                    QuickCallMode.VIDEO -> if (c.hasPhoneNumber()) QuickCallMode.PHONE else QuickCallMode.VOICE
                }
                c.copy(preferredMode = nextMode)
            } else {
                c
            }
        }
        setQuickCallContacts(updated)
    }

    fun removeQuickCallContact(contactId: Long) {
        setQuickCallContacts(_quickCallContactsFlow.value.filterNot { it.contactId == contactId })
    }

    fun refreshQuickCallAvatars() {
        val contacts = _quickCallContactsFlow.value
        if (contacts.isEmpty()) {
            loadedAvatarUris.clear()
            if (_quickCallAvatarsFlow.value.isNotEmpty()) {
                _quickCallAvatarsFlow.value = emptyMap()
            }
            return
        }
        val currentMap = _quickCallAvatarsFlow.value
        val needsWork = contacts.any { c ->
            val existing = currentMap[c.contactId]
            val cachedUri = loadedAvatarUris[c.contactId]
            if (c.photoUri.isNullOrBlank()) {
                existing != null
            } else {
                existing == null || existing.isRecycled || cachedUri != c.photoUri
            }
        } || currentMap.keys.any { id -> contacts.none { it.contactId == id } }
        if (!needsWork) return

        avatarLoadJob?.cancel()
        avatarLoadJob = configScope.launch {
            val loaded = LinkedHashMap<Long, Bitmap>(contacts.size)
            val nextUris = HashMap<Long, String>(contacts.size)
            contacts.forEach { contact ->
                val uri = contact.photoUri
                if (!uri.isNullOrBlank()) {
                    nextUris[contact.contactId] = uri
                    val existing = _quickCallAvatarsFlow.value[contact.contactId]
                    val bmp = if (existing != null && !existing.isRecycled && loadedAvatarUris[contact.contactId] == uri) {
                        existing
                    } else {
                        WhatsAppQuickCallHelper.loadContactAvatarBitmap(appContext, uri, sizePx = 128)
                    }
                    if (bmp != null) {
                        loaded[contact.contactId] = bmp
                    }
                }
            }
            loadedAvatarUris.clear()
            loadedAvatarUris.putAll(nextUris)
            _quickCallAvatarsFlow.value = loaded
        }
    }

    fun setCalibrationPreview(active: Boolean, forceIdle: Boolean = false) {
        _calibrationPreviewFlow.value = active
        _forceIdlePreviewFlow.value = active && forceIdle
    }

    fun loadDimensions(): IslandDimensions {
        val rawY = prefs.getInt("y_offset", 6).coerceIn(0, 24)
        val rawX = prefs.getInt("x_offset", 0).coerceIn(-180, 180)
        val rawW = prefs.getInt("idle_width", 64).coerceIn(34, 200)
        val rawH = prefs.getInt("idle_height", 28).coerceIn(22, 40)
        val rawR = prefs.getInt("corner_radius", 14).coerceIn(6, 20)
        return IslandDimensions(
            xOffset = rawX,
            yOffset = rawY,
            idleWidth = rawW,
            idleHeight = rawH,
            cornerRadius = rawR
        )
    }

    private fun loadAppearance(): IslandAppearanceSettings {
        val themeName = prefs.getString("island_theme", IslandTheme.CLASSIC.name)
        val parsedTheme = when (themeName) {
            "FROST", "PILL" -> IslandTheme.GLASS
            "FLOW", "GRADIENT", "HIGHLIGHT", "BOLD" -> IslandTheme.AURORA
            "SMART", "SLEEK", "PIXEL" -> IslandTheme.STEALTH
            else -> IslandTheme.entries.firstOrNull { it.name == themeName } ?: IslandTheme.CLASSIC
        }
        val accentName = prefs.getString("accent_color_mode", PillAccentColor.AUTO.name)
        val parsedAccent = PillAccentColor.entries.firstOrNull { it.name == accentName } ?: PillAccentColor.AUTO
        val ambientName = prefs.getString("media_ambient_mode", MediaAmbientMode.BLUR_GLOW.name)
        val parsedAmbient = MediaAmbientMode.entries.firstOrNull { it.name == ambientName }
            ?: MediaAmbientMode.BLUR_GLOW

        val hasLegacyDoubleTap = prefs.contains("double_tap_scanner")
        val legacyDoubleTap = prefs.getBoolean("double_tap_scanner", false)
        val savedActionName = prefs.getString("double_tap_action", null)
        val parsedAction = IslandGestureAction.fromStoredName(savedActionName)
            ?: if (hasLegacyDoubleTap) {
                if (legacyDoubleTap) IslandGestureAction.UPI_QR_SCANNER else IslandGestureAction.NONE
            } else {
                IslandGestureAction.TOGGLE_TORCH
            }

        val parsedSwipeRight = IslandIdleSwipeAction.entries.firstOrNull {
            it.name == prefs.getString("swipe_right_action", null)
        } ?: IslandIdleSwipeAction.QUICK_CALLS

        val parsedSwipeLeft = IslandIdleSwipeAction.entries.firstOrNull {
            it.name == prefs.getString("swipe_left_action", null)
        } ?: IslandIdleSwipeAction.DROP_SHELF

        val parsedHold = IslandGestureAction.fromStoredName(prefs.getString("hold_action", null))
            ?: IslandGestureAction.OPEN_APP_ARC

        val parsedAnchor = CutoutAnchorMode.entries.firstOrNull {
            it.name == prefs.getString("cutout_anchor_mode", null)
        } ?: CutoutAnchorMode.AUTO

        val parsedDefaultCallMode = QuickCallMode.entries.firstOrNull {
            it.name == prefs.getString("default_quick_call_mode", null)
        } ?: QuickCallMode.PHONE

        if (!prefs.getBoolean("glow_mode_v2_default", false)) {
            prefs.edit()
                .putBoolean("adaptive_glow", true)
                .putBoolean("glow_mode_v2_default", true)
                .apply()
        }
        val pinnedArcRaw = prefs.getString("pinned_arc_apps_csv", "") ?: ""
        val pinnedArc = pinnedArcRaw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.take(5)
        val blockedSet = prefs.getStringSet("blocked_notif_packages", emptySet())
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()

        if (!prefs.contains("has_manual_calibration") &&
            (prefs.contains("x_offset") ||
                prefs.contains("y_offset") ||
                prefs.contains("idle_width") ||
                prefs.contains("idle_height") ||
                prefs.contains("corner_radius"))
        ) {
            prefs.edit().putBoolean("has_manual_calibration", true).apply()
        }

        return IslandAppearanceSettings(
            theme = parsedTheme,
            adaptiveGlow = prefs.getBoolean("adaptive_glow", true),
            flowIntensityPercent = prefs.getInt("flow_intensity_percent", 75).coerceIn(0, 100),
            borderWidthTenths = prefs.getInt("border_width_tenths", 10).coerceIn(0, 24),
            borderOpacityPercent = prefs.getInt("border_opacity_percent", 55).coerceIn(0, 100),
            accentColorMode = parsedAccent,
            topBevelEnabled = prefs.getBoolean("top_bevel_enabled", true),
            gyroDepthEnabled = prefs.getBoolean("gyro_depth_enabled", true),
            bounceEnabled = prefs.getBoolean("bounce_enabled", true),
            mediaAmbientMode = parsedAmbient,
            notificationQuickReply = prefs.getBoolean("notif_quick_reply", true),
            quickCallsEnabled = prefs.getBoolean("quick_calls_enabled", true),
            defaultQuickCallMode = parsedDefaultCallMode,
            doubleTapScannerEnabled = parsedAction != IslandGestureAction.NONE,
            doubleTapAction = parsedAction,
            preferredQrAppPackage = prefs.getString("preferred_qr_app_package", "")?.trim().orEmpty(),
            doubleTapCustomAppPackage = prefs.getString("double_tap_custom_app_package", "")?.trim().orEmpty(),
            swipeRightAction = parsedSwipeRight,
            swipeLeftAction = parsedSwipeLeft,
            holdAction = parsedHold,
            holdDelayMs = prefs.getInt("hold_delay_ms", 550).coerceIn(300, 1200),
            cutoutAnchorMode = parsedAnchor,
            pinnedArcApps = pinnedArc,
            hapticsEnabled = prefs.getBoolean("haptics_enabled", true),
            showOnLockScreen = prefs.getBoolean("show_on_lock_screen", true),
            hideSensitiveOnLockScreen = prefs.getBoolean("hide_sensitive_lockscreen", true),
            hideInLandscape = prefs.getBoolean("hide_in_landscape", true),
            hideInShade = prefs.getBoolean("hide_in_shade", true),
            hideInCamera = prefs.getBoolean("hide_in_camera", true),
            showIdleAmbientStatus = prefs.getBoolean("show_idle_ambient_status", true),
            scalePercent = prefs.getInt("scale_percent", 95).coerceIn(75, 130),
            enableCalls = prefs.getBoolean("enable_calls", true),
            enableMedia = prefs.getBoolean("enable_media", true),
            pausedMediaTimeoutMin = prefs.getInt("paused_media_timeout_min", 10).coerceIn(0, 60),
            enableNotifications = prefs.getBoolean("enable_notifications", true),
            notificationSwipeCancelsSystem = prefs.getBoolean("notif_swipe_cancels_system", false),
            blockedNotifPackages = blockedSet,
            enableOtpDetection = prefs.getBoolean("enable_otp_detection", true),
            maskOtpInCompact = prefs.getBoolean("mask_otp_in_compact", false),
            enableLiveActivities = prefs.getBoolean("enable_live_activities", true),
            enableChargingAlerts = prefs.getBoolean("enable_charging_alerts", true),
            enableRingerAlerts = prefs.getBoolean("enable_ringer_alerts", true),
            enableBluetoothAlerts = prefs.getBoolean("enable_bluetooth_alerts", true),
            enableDeveloperAdbBadges = prefs.getBoolean("enable_dev_adb_badges", false),
            autoCaptureClipboard = prefs.getBoolean("auto_capture_clipboard", false),
            focusTimerMinutes = prefs.getInt("focus_timer_minutes", 25).coerceIn(1, 180),
            timerSoundEnabled = prefs.getBoolean("timer_sound_enabled", true),
            onboardingCompleted = prefs.getBoolean("onboarding_completed", false),
            hasManualCalibration = prefs.getBoolean("has_manual_calibration", false)
        )
    }

    private fun clamp(dimensions: IslandDimensions): IslandDimensions {
        return dimensions.copy(
            xOffset = dimensions.xOffset.coerceIn(-180, 180),
            yOffset = dimensions.yOffset.coerceIn(0, 24),
            idleWidth = dimensions.idleWidth.coerceIn(34, 200),
            idleHeight = dimensions.idleHeight.coerceIn(22, 40),
            cornerRadius = dimensions.cornerRadius.coerceIn(6, 20)
        )
    }

    @Synchronized
    fun updateDimensionsAtomic(transform: (IslandDimensions) -> IslandDimensions) {
        _dimensionsFlow.value = clamp(transform(_dimensionsFlow.value))
    }

    @Synchronized
    fun commitDimensionsAtomic(
        markManualCalibration: Boolean = false,
        transform: (IslandDimensions) -> IslandDimensions
    ) {
        saveDimensions(transform(_dimensionsFlow.value), markManualCalibration = markManualCalibration)
    }

    fun saveDimensions(dimensions: IslandDimensions, markManualCalibration: Boolean = false) {
        val clamped = clamp(dimensions)
        prefs.edit()
            .putInt("x_offset", clamped.xOffset)
            .putInt("y_offset", clamped.yOffset)
            .putInt("idle_width", clamped.idleWidth)
            .putInt("idle_height", clamped.idleHeight)
            .putInt("corner_radius", clamped.cornerRadius)
            .apply {
                if (markManualCalibration) {
                    putBoolean("has_manual_calibration", true)
                }
            }
            .apply()
        _dimensionsFlow.value = clamped
        if (markManualCalibration && !_appearanceFlow.value.hasManualCalibration) {
            _appearanceFlow.value = _appearanceFlow.value.copy(hasManualCalibration = true)
        }
    }

    fun exportSettingsJson(): String {
        val d = _dimensionsFlow.value
        val a = _appearanceFlow.value
        val root = JSONObject()
        root.put("version", 1)
        root.put(
            "dimensions",
            JSONObject().apply {
                put("xOffset", d.xOffset)
                put("yOffset", d.yOffset)
                put("idleWidth", d.idleWidth)
                put("idleHeight", d.idleHeight)
                put("cornerRadius", d.cornerRadius)
            }
        )
        root.put(
            "appearance",
            JSONObject().apply {
                put("theme", a.theme.name)
                put("adaptiveGlow", a.adaptiveGlow)
                put("flowIntensityPercent", a.flowIntensityPercent)
                put("borderWidthTenths", a.borderWidthTenths)
                put("borderOpacityPercent", a.borderOpacityPercent)
                put("accentColorMode", a.accentColorMode.name)
                put("topBevelEnabled", a.topBevelEnabled)
                put("gyroDepthEnabled", a.gyroDepthEnabled)
                put("bounceEnabled", a.bounceEnabled)
                put("mediaAmbientMode", a.mediaAmbientMode.name)
                put("notificationQuickReply", a.notificationQuickReply)
                put("quickCallsEnabled", a.quickCallsEnabled)
                put("defaultQuickCallMode", a.defaultQuickCallMode.name)
                put("doubleTapAction", a.doubleTapAction.name)
                put("preferredQrAppPackage", a.preferredQrAppPackage)
                put("doubleTapCustomAppPackage", a.doubleTapCustomAppPackage)
                put("swipeRightAction", a.swipeRightAction.name)
                put("swipeLeftAction", a.swipeLeftAction.name)
                put("holdAction", a.holdAction.name)
                put("holdDelayMs", a.holdDelayMs)
                put("cutoutAnchorMode", a.cutoutAnchorMode.name)
                put("pinnedArcApps", JSONArray(a.pinnedArcApps))
                put("hapticsEnabled", a.hapticsEnabled)
                put("showOnLockScreen", a.showOnLockScreen)
                put("hideSensitiveOnLockScreen", a.hideSensitiveOnLockScreen)
                put("hideInLandscape", a.hideInLandscape)
                put("hideInShade", a.hideInShade)
                put("hideInCamera", a.hideInCamera)
                put("showIdleAmbientStatus", a.showIdleAmbientStatus)
                put("scalePercent", a.scalePercent)
                put("enableCalls", a.enableCalls)
                put("enableMedia", a.enableMedia)
                put("pausedMediaTimeoutMin", a.pausedMediaTimeoutMin)
                put("enableNotifications", a.enableNotifications)
                put("notificationSwipeCancelsSystem", a.notificationSwipeCancelsSystem)
                put("blockedNotifPackages", JSONArray(a.blockedNotifPackages.toList()))
                put("enableOtpDetection", a.enableOtpDetection)
                put("maskOtpInCompact", a.maskOtpInCompact)
                put("enableLiveActivities", a.enableLiveActivities)
                put("enableChargingAlerts", a.enableChargingAlerts)
                put("enableRingerAlerts", a.enableRingerAlerts)
                put("enableBluetoothAlerts", a.enableBluetoothAlerts)
                put("enableDeveloperAdbBadges", a.enableDeveloperAdbBadges)
                put("autoCaptureClipboard", a.autoCaptureClipboard)
                put("focusTimerMinutes", a.focusTimerMinutes)
                put("timerSoundEnabled", a.timerSoundEnabled)
            }
        )
        return root.toString(2)
    }

    @Synchronized
    fun importSettingsJson(rawJson: String): Boolean {
        return runCatching {
            val root = JSONObject(rawJson)
            val dObj = root.optJSONObject("dimensions")
            if (dObj != null) {
                val nextDim = IslandDimensions(
                    xOffset = dObj.optInt("xOffset", 0),
                    yOffset = dObj.optInt("yOffset", 6),
                    idleWidth = dObj.optInt("idleWidth", 64),
                    idleHeight = dObj.optInt("idleHeight", 28),
                    cornerRadius = dObj.optInt("cornerRadius", 14)
                )
                saveDimensions(nextDim, markManualCalibration = true)
            }
            val aObj = root.optJSONObject("appearance")
            if (aObj != null) {
                theme = IslandTheme.entries.firstOrNull { it.name == aObj.optString("theme") } ?: IslandTheme.CLASSIC
                adaptiveGlow = aObj.optBoolean("adaptiveGlow", true)
                flowIntensityPercent = aObj.optInt("flowIntensityPercent", 75)
                borderWidthTenths = aObj.optInt("borderWidthTenths", 10)
                borderOpacityPercent = aObj.optInt("borderOpacityPercent", 55)
                accentColorMode = PillAccentColor.entries.firstOrNull { it.name == aObj.optString("accentColorMode") }
                    ?: PillAccentColor.AUTO
                topBevelEnabled = aObj.optBoolean("topBevelEnabled", true)
                gyroDepthEnabled = aObj.optBoolean("gyroDepthEnabled", true)
                bounceEnabled = aObj.optBoolean("bounceEnabled", true)
                mediaAmbientMode = MediaAmbientMode.entries.firstOrNull { it.name == aObj.optString("mediaAmbientMode") }
                    ?: MediaAmbientMode.BLUR_GLOW
                notificationQuickReply = aObj.optBoolean("notificationQuickReply", true)
                quickCallsEnabled = aObj.optBoolean("quickCallsEnabled", true)
                defaultQuickCallMode = QuickCallMode.entries.firstOrNull {
                    it.name == aObj.optString("defaultQuickCallMode")
                } ?: QuickCallMode.PHONE
                doubleTapAction = IslandGestureAction.fromStoredName(aObj.optString("doubleTapAction"))
                    ?: IslandGestureAction.TOGGLE_TORCH
                preferredQrAppPackage = aObj.optString("preferredQrAppPackage", "")
                doubleTapCustomAppPackage = aObj.optString("doubleTapCustomAppPackage", "")
                swipeRightAction = IslandIdleSwipeAction.entries.firstOrNull {
                    it.name == aObj.optString("swipeRightAction")
                } ?: IslandIdleSwipeAction.QUICK_CALLS
                swipeLeftAction = IslandIdleSwipeAction.entries.firstOrNull {
                    it.name == aObj.optString("swipeLeftAction")
                } ?: IslandIdleSwipeAction.DROP_SHELF
                holdAction = IslandGestureAction.fromStoredName(aObj.optString("holdAction"))
                    ?: IslandGestureAction.OPEN_APP_ARC
                holdDelayMs = aObj.optInt("holdDelayMs", 550)
                cutoutAnchorMode = CutoutAnchorMode.entries.firstOrNull {
                    it.name == aObj.optString("cutoutAnchorMode")
                } ?: CutoutAnchorMode.AUTO
                val arcArr = aObj.optJSONArray("pinnedArcApps")
                if (arcArr != null) {
                    setPinnedArcApps((0 until arcArr.length()).mapNotNull { arcArr.optString(it).takeIf(String::isNotBlank) })
                }
                hapticsEnabled = aObj.optBoolean("hapticsEnabled", true)
                showOnLockScreen = aObj.optBoolean("showOnLockScreen", true)
                hideSensitiveOnLockScreen = aObj.optBoolean("hideSensitiveOnLockScreen", true)
                hideInLandscape = aObj.optBoolean("hideInLandscape", true)
                hideInShade = aObj.optBoolean("hideInShade", true)
                hideInCamera = aObj.optBoolean("hideInCamera", true)
                showIdleAmbientStatus = aObj.optBoolean("showIdleAmbientStatus", true)
                scalePercent = aObj.optInt("scalePercent", 95)
                enableCalls = aObj.optBoolean("enableCalls", true)
                enableMedia = aObj.optBoolean("enableMedia", true)
                pausedMediaTimeoutMin = aObj.optInt("pausedMediaTimeoutMin", 10)
                enableNotifications = aObj.optBoolean("enableNotifications", true)
                notificationSwipeCancelsSystem = aObj.optBoolean("notificationSwipeCancelsSystem", false)
                val blockedArr = aObj.optJSONArray("blockedNotifPackages")
                if (blockedArr != null) {
                    setBlockedNotifPackages(
                        (0 until blockedArr.length()).mapNotNull { blockedArr.optString(it).takeIf(String::isNotBlank) }.toSet()
                    )
                }
                enableOtpDetection = aObj.optBoolean("enableOtpDetection", true)
                maskOtpInCompact = aObj.optBoolean("maskOtpInCompact", false)
                enableLiveActivities = aObj.optBoolean("enableLiveActivities", true)
                enableChargingAlerts = aObj.optBoolean("enableChargingAlerts", true)
                enableRingerAlerts = aObj.optBoolean("enableRingerAlerts", true)
                enableBluetoothAlerts = aObj.optBoolean("enableBluetoothAlerts", true)
                enableDeveloperAdbBadges = aObj.optBoolean("enableDeveloperAdbBadges", false)
                autoCaptureClipboard = aObj.optBoolean("autoCaptureClipboard", false)
                focusTimerMinutes = aObj.optInt("focusTimerMinutes", 25)
                timerSoundEnabled = aObj.optBoolean("timerSoundEnabled", true)
            }
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun resetAllDefaults() {
        val keepOnboarding = _appearanceFlow.value.onboardingCompleted
        prefs.edit().clear()
            .putBoolean("glow_mode_v2_default", true)
            .putBoolean("onboarding_completed", keepOnboarding)
            .putBoolean("user_enabled", isUserEnabled)
            .apply()
        _dimensionsFlow.value = IslandDimensions()
        _appearanceFlow.value = IslandAppearanceSettings(onboardingCompleted = keepOnboarding)
    }

    companion object {
        @Volatile
        private var instance: IslandConfig? = null

        fun getInstance(context: Context): IslandConfig {
            return instance ?: synchronized(this) {
                instance ?: IslandConfig(context).also { instance = it }
            }
        }
    }
}
