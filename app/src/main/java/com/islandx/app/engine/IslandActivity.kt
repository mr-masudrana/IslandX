package com.islandx.app.engine

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable

enum class ActivityKind(val priority: Int) {
    CALL(7),
    TIMER(6),
    LIVE_ACTIVITY(5),
    MEDIA(4),
    NOTIFICATION(3),
    SYSTEM_EVENT(2),
    CHARGING(1)
}

enum class UiMode {
    COLLAPSED,
    EXPANDED
}

enum class CallState {
    INCOMING,
    ONGOING,
    DIALING,
    ENDED
}

@Immutable
data class CallPayload(
    val sbnKey: String,
    val packageName: String,
    val appName: String,
    val callerName: String,
    val callLabel: String = "Incoming call",
    val statusLabel: String = "",
    val callerAvatar: Bitmap? = null,
    val appIcon: Bitmap? = null,
    val accentColorArgb: Int? = null,
    val callState: CallState = CallState.INCOMING,
    val isVideoCall: Boolean = false,
    val startedAtMs: Long = System.currentTimeMillis(),
    val answerIntent: PendingIntent? = null,
    val declineIntent: PendingIntent? = null,
    val hangupIntent: PendingIntent? = null,
    val muteIntent: PendingIntent? = null,
    val speakerIntent: PendingIntent? = null,
    val contentIntent: PendingIntent? = null
)

@Immutable
data class BluetoothPayload(
    val deviceName: String,
    val batteryPercent: Int? = null,
    val isConnected: Boolean = true
)

@Immutable
data class MediaPayload(
    val title: String,
    val artist: String,
    val album: String = "",
    val packageName: String = "",
    val appName: String = "",
    val albumArt: Bitmap? = null,
    val ambientArt: Bitmap? = null,
    val appIcon: Bitmap? = null,
    val accentColorArgb: Int? = null,
    val secondaryAccentArgb: Int? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1f,
    val lastUpdateElapsedMs: Long = 0L,
    val canSeek: Boolean = false,
    val canSkipNext: Boolean = true,
    val canSkipPrevious: Boolean = true,
    val sessionActivity: PendingIntent? = null
)

@Immutable
data class NotificationActionChip(
    val title: String,
    val intent: PendingIntent
)

@Immutable
data class NotificationMessageItem(
    val sender: String,
    val text: String,
    val timestampMs: Long = 0L
)

@Immutable
data class NotificationPayload(
    val sbnKey: String,
    val packageName: String,
    val appName: String,
    val conversationTitle: String = "",
    val senderName: String,
    val latestMessage: String,
    val messageCount: Int = 1,
    val messages: List<NotificationMessageItem> = emptyList(),
    val avatar: Bitmap? = null,
    val appIcon: Bitmap? = null,
    val accentColorArgb: Int? = null,
    val replyRemoteInput: RemoteInput? = null,
    val replyActionIntent: PendingIntent? = null,
    val replyActionLabel: String = "Reply",
    val quickActions: List<NotificationActionChip> = emptyList(),
    val contentIntent: PendingIntent? = null,
    val postTimeMs: Long = System.currentTimeMillis(),
    val otpCode: String? = null,
    val otpProvider: String = "",
    val accountHandle: String = "",
    val otpSearchText: String = ""
)

@Immutable
data class LiveActivityPayload(
    val sbnKey: String,
    val packageName: String,
    val appName: String,
    val badgeLabel: String = "LIVE",
    val etaChip: String = "",
    val primaryInstruction: String,
    val secondaryMeta: String = "",
    val iconBitmap: Bitmap? = null,
    val appIcon: Bitmap? = null,
    val accentColorArgb: Int? = null,
    val progress: Float? = null,
    val isMapsNavigation: Boolean = false,
    val isRideOrDelivery: Boolean = false,
    val isTransfer: Boolean = false,
    val isUpload: Boolean = false,
    val stageIndex: Int? = null,
    val totalStages: Int = 4,
    val stageLabel: String = "",
    val actions: List<NotificationActionChip> = emptyList(),
    val contentIntent: PendingIntent? = null
)

@Immutable
data class TimerPayload(
    val timerId: String,
    val label: String = "Focus",
    val remainingSec: Int,
    val totalSec: Int,
    val isPaused: Boolean = false
)

@Immutable
data class ActivityContent(
    val title: String = "",
    val subtitle: String = "",
    val extraText: String = "",
    val iconRes: Int? = null,
    val progress: Float? = null,
    val isPlaying: Boolean = false,
    val isFastCharging: Boolean = false,
    val percentage: Int? = null,
    val appName: String = "",
    val packageName: String = "",
    val contentIntent: PendingIntent? = null,
    val accentColorArgb: Int? = null,
    val mediaPayload: MediaPayload? = null,
    val notificationPayload: NotificationPayload? = null,
    val livePayload: LiveActivityPayload? = null,
    val callPayload: CallPayload? = null,
    val bluetoothPayload: BluetoothPayload? = null,
    val timerPayload: TimerPayload? = null,
    val rawPayload: Any? = null
)

@Immutable
data class IslandActivity(
    val id: String,
    val kind: ActivityKind,
    val persistent: Boolean,          // true for Media/Timer/Call, false for Charging/Notification
    val durationMs: Long = 0L,        // Expiry duration if transient (e.g. 4500ms)
    val timestamp: Long = System.currentTimeMillis(),
    val content: ActivityContent
)
