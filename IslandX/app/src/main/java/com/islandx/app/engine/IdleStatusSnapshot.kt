package com.islandx.app.engine

import android.app.PendingIntent
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap

enum class RingerModeStatus {
    NORMAL,
    VIBRATE,
    SILENT
}

data class IdleNotificationEntry(
    val key: String,
    val groupKey: String,
    val packageName: String,
    val isGroupSummary: Boolean,
    val isMissedCall: Boolean,
    val title: String = "",
    val text: String = "",
    val appName: String = "",
    val postTimeMs: Long = 0L,
    val accentColorArgb: Int = 0xFF38BDF8.toInt(),
    val conversationTitle: String = "",
    val messageCount: Int = 1,
    val messages: List<NotificationMessageItem> = emptyList(),
    val accountHandle: String = ""
)

@Immutable
data class IdleNotificationPreview(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val postTimeMs: Long,
    val isMissedCall: Boolean = false,
    val accentColorArgb: Int = 0xFF38BDF8.toInt(),
    val conversationTitle: String = "",
    val messageCount: Int = 1,
    val messages: List<NotificationMessageItem> = emptyList(),
    val accountHandle: String = ""
) {
    val canInlineExpand: Boolean
        get() = !isMissedCall && (messages.size > 1 || text.length > 36 || conversationTitle.isNotBlank())
}

@Immutable
data class IdleStatusSnapshot(
    val ringerMode: RingerModeStatus = RingerModeStatus.NORMAL,
    val isDndActive: Boolean = false,
    val isWirelessDebuggingEnabled: Boolean = false,
    val isUsbDebuggingEnabled: Boolean = false,
    val isHotspotEnabled: Boolean = false,
    val isLocationEnabled: Boolean = false,
    val isPowerSaveMode: Boolean = false,
    val isTorchOn: Boolean = false,
    val isBluetoothAudioConnected: Boolean = false,
    val bluetoothDeviceName: String = "",
    val bluetoothBatteryPercent: Int? = null,
    val whatsappUnreadCount: Int = 0,
    val instagramUnreadCount: Int = 0,
    val missedCallCount: Int = 0,
    val otherUnreadCount: Int = 0,
    val unreadItems: List<IdleNotificationPreview> = emptyList(),
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false
) {
    val totalUnreadCount: Int
        get() = whatsappUnreadCount + instagramUnreadCount + missedCallCount + otherUnreadCount

    val isLowBattery: Boolean
        get() = !isCharging && batteryPercent in 0..15
}

object IdleStatusRepository {
    private val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")
    private val INSTAGRAM_PACKAGES = setOf("com.instagram.android", "com.instagram.lite")

    private val _statusFlow = MutableStateFlow(IdleStatusSnapshot())
    val statusFlow: StateFlow<IdleStatusSnapshot> = _statusFlow.asStateFlow()

    private val previewIntents = ConcurrentHashMap<String, PendingIntent>()
    private val previewIcons = ConcurrentHashMap<String, Bitmap>()

    fun getPreviewIntent(key: String): PendingIntent? = previewIntents[key]

    fun getPreviewIcon(key: String): Bitmap? = previewIcons[key]?.takeIf { !it.isRecycled }

    fun setPreviewAssets(
        intents: Map<String, PendingIntent>,
        icons: Map<String, Bitmap>
    ) {
        previewIntents.clear()
        if (intents.isNotEmpty()) previewIntents.putAll(intents)
        previewIcons.clear()
        if (icons.isNotEmpty()) previewIcons.putAll(icons)
    }

    fun clearPreviewAssets() {
        previewIntents.clear()
        previewIcons.clear()
    }

    fun updateRingerAndDnd(ringerMode: RingerModeStatus, isDndActive: Boolean) {
        _statusFlow.update { current ->
            if (current.ringerMode == ringerMode && current.isDndActive == isDndActive) current
            else current.copy(ringerMode = ringerMode, isDndActive = isDndActive)
        }
    }

    fun updateDebuggingState(wirelessDebugging: Boolean, usbDebugging: Boolean = _statusFlow.value.isUsbDebuggingEnabled) {
        _statusFlow.update { current ->
            if (current.isWirelessDebuggingEnabled == wirelessDebugging &&
                current.isUsbDebuggingEnabled == usbDebugging
            ) {
                current
            } else {
                current.copy(
                    isWirelessDebuggingEnabled = wirelessDebugging,
                    isUsbDebuggingEnabled = usbDebugging
                )
            }
        }
    }

    fun updateTorch(isTorchOn: Boolean) {
        _statusFlow.update { current ->
            if (current.isTorchOn == isTorchOn) current else current.copy(isTorchOn = isTorchOn)
        }
    }

    fun updateEnvironmentFlags(
        hotspotEnabled: Boolean = _statusFlow.value.isHotspotEnabled,
        locationEnabled: Boolean = _statusFlow.value.isLocationEnabled,
        powerSaveMode: Boolean = _statusFlow.value.isPowerSaveMode
    ) {
        _statusFlow.update { current ->
            if (current.isHotspotEnabled == hotspotEnabled &&
                current.isLocationEnabled == locationEnabled &&
                current.isPowerSaveMode == powerSaveMode
            ) {
                current
            } else {
                current.copy(
                    isHotspotEnabled = hotspotEnabled,
                    isLocationEnabled = locationEnabled,
                    isPowerSaveMode = powerSaveMode
                )
            }
        }
    }

    fun updateBluetoothAudio(connected: Boolean, deviceName: String = "", batteryPercent: Int? = null) {
        val clampedBattery = batteryPercent?.coerceIn(0, 100)
        _statusFlow.update { current ->
            val nextBattery = if (connected) (clampedBattery ?: current.bluetoothBatteryPercent) else null
            val nextName = if (connected) deviceName.ifBlank { current.bluetoothDeviceName } else ""
            if (current.isBluetoothAudioConnected == connected &&
                current.bluetoothDeviceName == nextName &&
                current.bluetoothBatteryPercent == nextBattery
            ) {
                current
            } else {
                current.copy(
                    isBluetoothAudioConnected = connected,
                    bluetoothDeviceName = nextName,
                    bluetoothBatteryPercent = nextBattery
                )
            }
        }
    }

    fun updateBattery(percent: Int, isCharging: Boolean) {
        val clamped = percent.coerceIn(0, 100)
        _statusFlow.update { current ->
            if (current.batteryPercent == clamped && current.isCharging == isCharging) current
            else current.copy(batteryPercent = clamped, isCharging = isCharging)
        }
    }

    fun updateUnreadNotifications(entries: List<IdleNotificationEntry>) {
        val summary = summarizeUnreadEntries(entries)
        val previews = buildNotificationPreviews(entries)
        _statusFlow.update { current ->
            if (current.whatsappUnreadCount == summary.whatsappUnreadCount &&
                current.instagramUnreadCount == summary.instagramUnreadCount &&
                current.missedCallCount == summary.missedCallCount &&
                current.otherUnreadCount == summary.otherUnreadCount &&
                current.unreadItems == previews
            ) {
                current
            } else {
                current.copy(
                    whatsappUnreadCount = summary.whatsappUnreadCount,
                    instagramUnreadCount = summary.instagramUnreadCount,
                    missedCallCount = summary.missedCallCount,
                    otherUnreadCount = summary.otherUnreadCount,
                    unreadItems = previews
                )
            }
        }
    }

    fun removeNotificationByKey(key: String) {
        previewIntents.remove(key)
        previewIcons.remove(key)
        _statusFlow.update { current ->
            val target = current.unreadItems.firstOrNull { it.key == key } ?: return@update current
            val nextItems = current.unreadItems.filterNot { it.key == key }
            val pkgLower = target.packageName.lowercase()
            current.copy(
                missedCallCount = if (target.isMissedCall) (current.missedCallCount - 1).coerceAtLeast(0) else current.missedCallCount,
                whatsappUnreadCount = if (!target.isMissedCall && pkgLower in WHATSAPP_PACKAGES) (current.whatsappUnreadCount - 1).coerceAtLeast(0) else current.whatsappUnreadCount,
                instagramUnreadCount = if (!target.isMissedCall && pkgLower in INSTAGRAM_PACKAGES) (current.instagramUnreadCount - 1).coerceAtLeast(0) else current.instagramUnreadCount,
                otherUnreadCount = if (!target.isMissedCall && pkgLower !in WHATSAPP_PACKAGES && pkgLower !in INSTAGRAM_PACKAGES) (current.otherUnreadCount - 1).coerceAtLeast(0) else current.otherUnreadCount,
                unreadItems = nextItems
            )
        }
    }

    data class UnreadSummary(
        val whatsappUnreadCount: Int = 0,
        val instagramUnreadCount: Int = 0,
        val missedCallCount: Int = 0,
        val otherUnreadCount: Int = 0
    )

    private fun deduplicatedEntries(entries: List<IdleNotificationEntry>): List<IdleNotificationEntry> {
        if (entries.isEmpty()) return emptyList()
        val childGroups = HashSet<String>()
        for (entry in entries) {
            if (!entry.isGroupSummary) {
                childGroups.add("${entry.packageName}|${entry.groupKey}")
            }
        }
        return entries.filter { entry ->
            !(entry.isGroupSummary && childGroups.contains("${entry.packageName}|${entry.groupKey}"))
        }
    }

    /**
     * Pure JVM summarizer deduplicating group-summary containers whenever child alerts exist.
     */
    fun summarizeUnreadEntries(entries: List<IdleNotificationEntry>): UnreadSummary {
        val deduped = deduplicatedEntries(entries)
        if (deduped.isEmpty()) return UnreadSummary()
        var waCount = 0
        var igCount = 0
        var missedCount = 0
        var otherCount = 0
        for (entry in deduped) {
            when {
                entry.isMissedCall -> missedCount++
                entry.packageName in WHATSAPP_PACKAGES -> waCount++
                entry.packageName in INSTAGRAM_PACKAGES -> igCount++
                else -> otherCount++
            }
        }
        return UnreadSummary(
            whatsappUnreadCount = waCount,
            instagramUnreadCount = igCount,
            missedCallCount = missedCount,
            otherUnreadCount = otherCount
        )
    }

    fun buildNotificationPreviews(
        entries: List<IdleNotificationEntry>,
        limit: Int = 8
    ): List<IdleNotificationPreview> {
        val deduped = deduplicatedEntries(entries)
        if (deduped.isEmpty()) return emptyList()
        return deduped.asSequence()
            .filter { it.title.isNotBlank() || it.text.isNotBlank() || it.appName.isNotBlank() }
            .sortedWith(compareByDescending<IdleNotificationEntry> { it.isMissedCall }.thenByDescending { it.postTimeMs })
            .take(limit.coerceAtLeast(1))
            .map { e ->
                val resolvedTitle = e.title.ifBlank { e.appName.ifBlank { e.packageName } }
                val resolvedText = e.text.ifBlank {
                    if (e.isMissedCall) "Missed call" else e.appName
                }
                IdleNotificationPreview(
                    key = e.key,
                    packageName = e.packageName,
                    appName = e.appName.ifBlank { e.packageName },
                    title = resolvedTitle,
                    text = resolvedText,
                    postTimeMs = e.postTimeMs,
                    isMissedCall = e.isMissedCall,
                    accentColorArgb = if (e.isMissedCall) 0xFFFF453A.toInt() else e.accentColorArgb,
                    conversationTitle = e.conversationTitle,
                    messageCount = e.messageCount.coerceAtLeast(e.messages.size.coerceAtLeast(1)),
                    messages = e.messages,
                    accountHandle = e.accountHandle
                )
            }
            .toList()
    }

    fun computeIdlePillWidthDp(
        baseIdleWidthDp: Int,
        showIdleAmbientStatus: Boolean,
        status: IdleStatusSnapshot,
        isCalibrating: Boolean
    ): Float {
        if (isCalibrating || !showIdleAmbientStatus) {
            return baseIdleWidthDp.toFloat()
        }
        val activeRightBadges = (if (status.missedCallCount > 0) 1 else 0) +
            (if (status.whatsappUnreadCount > 0) 1 else 0) +
            (if (status.instagramUnreadCount > 0) 1 else 0)
        val hasRightCount = (activeRightBadges == 1 && status.missedCallCount > 1) ||
            (activeRightBadges == 0 && status.otherUnreadCount > 1)
        val hasRightEnvIcons = if (status.totalUnreadCount == 0) {
            (if (status.isTorchOn) 1 else 0) +
                (if (status.isHotspotEnabled && (status.isWirelessDebuggingEnabled || status.isUsbDebuggingEnabled)) 1 else 0) +
                (if (status.isLocationEnabled) 1 else 0) +
                (if (status.isBluetoothAudioConnected) 1 else 0)
        } else {
            0
        }
        val btUnreadExtra = if (status.totalUnreadCount > 0 && status.isBluetoothAudioConnected) 17f else 0f
        val locUnreadExtra = if (status.totalUnreadCount > 0 && status.isLocationEnabled) 17f else 0f
        val rightBase = when {
            activeRightBadges >= 3 -> 128f
            activeRightBadges == 2 -> 116f
            hasRightCount -> 104f
            status.totalUnreadCount > 0 || status.isLowBattery -> 98f
            hasRightEnvIcons >= 2 -> 116f
            hasRightEnvIcons == 1 -> 104f
            else -> 94f
        } + btUnreadExtra + locUnreadExtra
        val leftExtra = when {
            status.isWirelessDebuggingEnabled ||
                status.isUsbDebuggingEnabled ||
                status.isHotspotEnabled ||
                (status.isTorchOn && status.totalUnreadCount > 0) -> 14f
            else -> 0f
        }
        val minWidth = (rightBase + leftExtra).coerceAtMost(168f)
        return maxOf(baseIdleWidthDp.toFloat(), minWidth)
    }
}
