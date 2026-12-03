package com.islandx.app.feature.calls

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.islandx.app.engine.CallPayload
import com.islandx.app.engine.CallState
import com.islandx.app.feature.common.ImageUtils

data class ParsedCallActions(
    val answerIntent: PendingIntent? = null,
    val declineIntent: PendingIntent? = null,
    val hangupIntent: PendingIntent? = null,
    val muteIntent: PendingIntent? = null,
    val speakerIntent: PendingIntent? = null
)

object CallActivityExtractor {

    private val ANSWER_KEYWORDS = listOf("answer", "accept", "pick up", "receive", "उत्तर")
    private val DECLINE_KEYWORDS = listOf("decline", "reject", "dismiss", "ignore", "अस्वीकार")
    private val HANGUP_KEYWORDS = listOf("hang up", "hangup", "end call", "disconnect", "end", "काटें")
    private val MUTE_KEYWORDS = listOf("mute", "unmute", "म्यूट")
    private val SPEAKER_KEYWORDS = listOf(
        "speaker", "loudspeaker", "speakerphone", "spkr", "handsfree", "hands-free", "स्पीकर"
    )
    private val DIALING_SUBTITLE_KEYWORDS = listOf(
        "dialing", "dialling", "calling", "ringing", "connecting", "outgoing"
    )
    private val MISSED_CALL_PHRASES = listOf(
        "missed call", "missed calls", "missed voice", "missed video",
        "call missed", "unanswered call", "didn't answer", "did not answer",
        "मिस्ड कॉल"
    )

    private val DIALER_PACKAGES = setOf(
        "com.google.android.dialer",
        "com.android.dialer",
        "com.vivo.dialer",
        "com.samsung.android.incallui",
        "com.android.incallui",
        "com.oneplus.dialer"
    )

    fun isMissedCallSignal(
        title: String,
        text: String,
        isOngoing: Boolean = false,
        rawCallType: Int = -1,
        hasStrongCallAction: Boolean = false
    ): Boolean {
        val combined = "$title $text".trim().lowercase()
        if (combined.isEmpty()) return false
        if (MISSED_CALL_PHRASES.any { combined.contains(it) }) return true
        val hasMissedWord = Regex("""\bmissed\b""").containsMatchIn(combined)
        return hasMissedWord && !isOngoing && rawCallType !in 1..3 && !hasStrongCallAction
    }

    private fun isDialingOrIncomingSubtitle(subtitle: String): Boolean {
        val lower = subtitle.trim().lowercase()
        if (lower.isEmpty()) return false
        return DIALING_SUBTITLE_KEYWORDS.any { lower.contains(it) } || lower.contains("incoming")
    }

    /**
     * Pure JVM-testable guard ensuring missed calls and call-log summaries never impersonate live calls.
     */
    fun isLiveCallCandidate(
        category: String?,
        flags: Int,
        pkg: String,
        title: String,
        text: String,
        rawCallType: Int,
        usesChronometer: Boolean,
        hasAnswerIntent: Boolean,
        hasDeclineIntent: Boolean,
        hasHangupIntent: Boolean,
        hasCallExtras: Boolean
    ): Boolean {
        if (category == Notification.CATEGORY_MISSED_CALL) return false
        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val hasStrongCallAction = hasAnswerIntent || hasHangupIntent
        if (isMissedCallSignal(title, text, isOngoing, rawCallType, hasStrongCallAction)) {
            return false
        }

        val hasValidCallType = rawCallType in 1..3
        val hasLiveProof = hasValidCallType ||
            hasStrongCallAction ||
            (isOngoing && usesChronometer) ||
            (category == Notification.CATEGORY_CALL && (hasDeclineIntent || isOngoing))

        if (isGroupSummary && !isOngoing && !hasValidCallType && !hasStrongCallAction) {
            return false
        }
        if (category == Notification.CATEGORY_CALL) {
            return hasLiveProof || isDialingOrIncomingSubtitle(text)
        }
        if (hasCallExtras) {
            return hasLiveProof
        }
        val lowerPkg = pkg.lowercase()
        if ((pkg in DIALER_PACKAGES || lowerPkg.contains("dialer") || lowerPkg.contains("incallui")) && isOngoing) {
            return hasLiveProof || isDialingOrIncomingSubtitle(text)
        }
        return false
    }

    fun isCallNotification(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification ?: return false
        val extras = notification.extras ?: return false
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: ""
        val actions = extractCallActions(notification, extras)
        val rawCallType = extras.getInt("android.callType", -1)
        val usesChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val hasCallExtras = extras.containsKey("android.callType") || extras.containsKey("android.callPerson")
        return isLiveCallCandidate(
            category = notification.category,
            flags = notification.flags,
            pkg = sbn.packageName ?: "",
            title = rawTitle,
            text = rawText,
            rawCallType = rawCallType,
            usesChronometer = usesChronometer,
            hasAnswerIntent = actions.answerIntent != null,
            hasDeclineIntent = actions.declineIntent != null,
            hasHangupIntent = actions.hangupIntent != null,
            hasCallExtras = hasCallExtras
        )
    }

    @Suppress("DEPRECATION")
    fun extract(context: Context, sbn: StatusBarNotification): CallPayload? {
        if (!isCallNotification(sbn)) return null
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null
        val pkg = sbn.packageName ?: return null

        val appName = ImageUtils.getAppLabel(context, pkg, fallback = "Phone")

        val callPerson: Person? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.callPerson", Person::class.java)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            extras.getParcelable<Person>("android.callPerson")
        } else {
            null
        }

        val rawTitle = callPerson?.name?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
            ?: appName
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val isVideo = extras.getBoolean("android.callIsVideo", false) ||
            rawText.contains("video", ignoreCase = true)

        val actions = extractCallActions(notification, extras)
        val rawCallType = extras.getInt("android.callType", -1)
        val usesChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        val callState = resolveCallState(
            rawCallType = rawCallType,
            hasAnswerAction = actions.answerIntent != null,
            hasHangupAction = actions.hangupIntent != null,
            usesChronometer = usesChronometer,
            subtitle = rawText
        )

        val appIcon = ImageUtils.getAppIconBitmap(context, pkg, sizePx = 64)
        var callerAvatar: Bitmap? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                callerAvatar = callPerson?.icon?.loadDrawable(context)?.let {
                    ImageUtils.drawableToBitmap(it, sizePx = 128)
                }
            } catch (_: Exception) {
            }
        }
        if (callerAvatar == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                callerAvatar = notification.getLargeIcon()?.loadDrawable(context)?.let {
                    ImageUtils.drawableToBitmap(it, sizePx = 128)
                }
            } catch (_: Exception) {
            }
        }
        if (callerAvatar == null) {
            val rawExtra = extras.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap
            callerAvatar = ImageUtils.scaleDownBitmap(rawExtra, maxSizePx = 128)
        }

        val callLabel = resolveCallLabel(pkg = pkg, appName = appName, isVideo = isVideo, state = callState)
        val statusLabel = if (callState == CallState.DIALING) {
            resolveDialingStatusText(rawText)
        } else {
            ""
        }
        val startedAtMs = if (notification.`when` > 0L) notification.`when` else sbn.postTime

        return CallPayload(
            sbnKey = sbn.key,
            packageName = pkg,
            appName = appName,
            callerName = rawTitle.ifBlank { "Unknown" },
            callLabel = callLabel,
            statusLabel = statusLabel,
            callerAvatar = callerAvatar,
            appIcon = appIcon,
            accentColorArgb = 0xFF30D158.toInt(),
            callState = callState,
            isVideoCall = isVideo,
            startedAtMs = startedAtMs,
            answerIntent = actions.answerIntent,
            declineIntent = actions.declineIntent,
            hangupIntent = actions.hangupIntent ?: actions.declineIntent,
            muteIntent = actions.muteIntent,
            speakerIntent = actions.speakerIntent,
            contentIntent = notification.contentIntent
        )
    }

    @Suppress("DEPRECATION")
    private fun extractCallActions(notification: Notification, extras: Bundle): ParsedCallActions {
        var answer: PendingIntent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.answerIntent", PendingIntent::class.java)
        } else {
            extras.getParcelable("android.answerIntent")
        }
        var decline: PendingIntent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.declineIntent", PendingIntent::class.java)
        } else {
            extras.getParcelable("android.declineIntent")
        }
        var hangup: PendingIntent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable("android.hangUpIntent", PendingIntent::class.java)
        } else {
            extras.getParcelable("android.hangUpIntent")
        }

        var mute: PendingIntent? = null
        var speaker: PendingIntent? = null

        notification.actions?.forEach { action ->
            val title = action.title?.toString()?.trim().orEmpty()
            val pi = action.actionIntent ?: return@forEach
            when (classifyActionTitle(title)) {
                ActionRole.ANSWER -> if (answer == null) answer = pi
                ActionRole.DECLINE -> if (decline == null) decline = pi
                ActionRole.HANGUP -> if (hangup == null) hangup = pi
                ActionRole.MUTE -> if (mute == null) mute = pi
                ActionRole.SPEAKER -> if (speaker == null) speaker = pi
                ActionRole.NONE -> Unit
            }
        }

        return ParsedCallActions(
            answerIntent = answer,
            declineIntent = decline,
            hangupIntent = hangup,
            muteIntent = mute,
            speakerIntent = speaker
        )
    }

    enum class ActionRole {
        ANSWER,
        DECLINE,
        HANGUP,
        MUTE,
        SPEAKER,
        NONE
    }

    fun classifyActionTitle(title: String): ActionRole {
        val lower = title.trim().lowercase()
        if (lower.isEmpty()) return ActionRole.NONE
        return when {
            ANSWER_KEYWORDS.any { lower.contains(it) } -> ActionRole.ANSWER
            DECLINE_KEYWORDS.any { lower.contains(it) } -> ActionRole.DECLINE
            HANGUP_KEYWORDS.any { lower.contains(it) } -> ActionRole.HANGUP
            MUTE_KEYWORDS.any { lower.contains(it) } -> ActionRole.MUTE
            SPEAKER_KEYWORDS.any { lower.contains(it) } -> ActionRole.SPEAKER
            else -> ActionRole.NONE
        }
    }

    fun resolveDialingStatusText(subtitle: String): String {
        val lower = subtitle.trim().lowercase()
        return when {
            lower.contains("ring") -> "Ringing"
            lower.contains("dial") -> "Dialing"
            lower.contains("connect") -> "Connecting"
            else -> "Calling"
        }
    }

    /**
     * Pure call state inference cleanly testable on JVM across OEM CallStyle and WhatsApp notifications.
     */
    fun resolveCallState(
        rawCallType: Int,
        hasAnswerAction: Boolean,
        hasHangupAction: Boolean,
        usesChronometer: Boolean,
        subtitle: String
    ): CallState {
        val lowerSub = subtitle.trim().lowercase()
        val mentionsDialing = DIALING_SUBTITLE_KEYWORDS.any { lowerSub.contains(it) }

        return when {
            rawCallType == 1 || hasAnswerAction -> CallState.INCOMING
            mentionsDialing -> CallState.DIALING
            rawCallType == 3 -> CallState.DIALING
            rawCallType == 2 -> if (usesChronometer || hasHangupAction) CallState.ONGOING else CallState.DIALING
            usesChronometer -> CallState.ONGOING
            lowerSub.contains("incoming") -> CallState.INCOMING
            hasHangupAction -> CallState.ONGOING
            else -> CallState.ENDED
        }
    }

    fun resolveCallLabel(pkg: String, appName: String, isVideo: Boolean, state: CallState): String {
        val lowerPkg = pkg.lowercase()
        return when {
            lowerPkg.contains("whatsapp") -> if (isVideo) "WhatsApp video" else "WhatsApp"
            pkg in DIALER_PACKAGES || lowerPkg.contains("dialer") || lowerPkg.contains("telecom") -> {
                if (isVideo) "video" else "mobile"
            }
            isVideo -> "$appName video"
            state == CallState.INCOMING -> appName
            else -> appName
        }
    }

    fun formatCallDurationMs(elapsedMs: Long): String {
        val totalSecs = (elapsedMs / 1000L).coerceAtLeast(0L)
        val hours = totalSecs / 3600L
        val mins = (totalSecs % 3600L) / 60L
        val secs = totalSecs % 60L
        return if (hours > 0L) {
            "$hours:${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        } else {
            "$mins:${secs.toString().padStart(2, '0')}"
        }
    }
}
