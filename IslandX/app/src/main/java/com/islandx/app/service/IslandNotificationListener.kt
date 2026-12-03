package com.islandx.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

import android.util.Log
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.IdleNotificationEntry
import com.islandx.app.engine.IdleStatusRepository
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.feature.utilities.BuiltInUtilitiesManager
import com.islandx.app.feature.calls.CallActivityExtractor
import com.islandx.app.feature.calls.CallAudioHelper
import com.islandx.app.feature.common.ImageUtils
import com.islandx.app.feature.live.LiveActivityExtractor
import com.islandx.app.feature.media.MediaSessionTracker
import com.islandx.app.feature.notifications.NotificationExtractor
import com.islandx.app.feature.notifications.OtpDetector

import com.islandx.app.feature.shelf.DropShelfManager
import com.islandx.app.state.IslandConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_PENDING_WAKE_OTPS = 3
private const val WAKE_OTP_MAX_AGE_MS = 10 * 60_000L

class IslandNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        var instance: IslandNotificationListener? = null
            private set

        fun dismissByKey(key: String) {
            IdleStatusRepository.removeNotificationByKey(key)
            val listener = instance ?: return
            try {
                listener.cancelNotification(key)
            } catch (_: Throwable) {
            }
        }
    }

    private val TAG = "IslandNotifListener"
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val controller = IslandController.getDefault()
    private var mediaTracker: MediaSessionTracker? = null
    private var screenStateJob: Job? = null
    private var notifWorkerJob: Job? = null
    private var callWatchdogJob: Job? = null
    private var idleSummaryJob: Job? = null
    private val scratchRanking = Ranking()

    private enum class QueuedNotifKind { CALL, LIVE, REGULAR }
    private data class QueuedNotifTask(val sbn: StatusBarNotification, val kind: QueuedNotifKind, val isMissedCall: Boolean = false)
    private var notifChannel: Channel<QueuedNotifTask>? = null

    @Volatile
    private var isListenerBound = false
    @Volatile
    private var pendingIdleRefreshOnWake = false

    // OTP notifications that arrived while the screen was off; shown as soon as the screen wakes.
    // Only touched from the main thread (listener callbacks and serviceScope run on Main).
    private data class PendingWakeOtp(val task: QueuedNotifTask, val postedAtElapsedMs: Long)
    private val pendingWakeOtps = ArrayList<PendingWakeOtp>(MAX_PENDING_WAKE_OTPS)

    private fun startNotifWorker() {
        notifWorkerJob?.cancel()
        notifChannel?.close()
        val channel = Channel<QueuedNotifTask>(capacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)
        notifChannel = channel
        notifWorkerJob = serviceScope.launch {
            for (task in channel) {
                if (!isListenerBound) break
                processQueuedNotification(task)
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "NotificationListener connected")
        instance = this
        isListenerBound = true
        pendingIdleRefreshOnWake = false
        pendingWakeOtps.clear()
        startNotifWorker()

        mediaTracker?.stop()
        val tracker = MediaSessionTracker(
            context = this,
            listenerComponent = ComponentName(this, IslandNotificationListener::class.java),
            islandController = controller
        ).also {
            it.setScreenOn(BuiltInUtilitiesManager.isScreenOnFlow.value)
            it.start()
        }
        mediaTracker = tracker

        screenStateJob?.cancel()
        screenStateJob = BuiltInUtilitiesManager.isScreenOnFlow
            .onEach { isOn ->
                mediaTracker?.setScreenOn(isOn)
                if (isOn && pendingIdleRefreshOnWake) {
                    pendingIdleRefreshOnWake = false
                    scheduleIdleNotificationSummaryRefresh(immediate = true)
                }
                if (isOn) flushPendingWakeOtps()
            }
            .launchIn(serviceScope)
        try {
            activeNotifications?.forEach { sbn ->
                if (sbn != null && sbn.packageName != packageName && CallActivityExtractor.isCallNotification(sbn)) {
                    onNotificationPosted(sbn)
                }
            }
        } catch (_: Throwable) { }
        if (BuiltInUtilitiesManager.isScreenOnFlow.value) {
            scheduleIdleNotificationSummaryRefresh(immediate = true)
        } else {
            pendingIdleRefreshOnWake = true
        }
    }

    private fun isKeyInIdlePreview(key: String): Boolean {
        return IdleStatusRepository.statusFlow.value.unreadItems.any { it.key == key }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || !isListenerBound) return
        val config = IslandConfig.getInstance(this)
        if (!config.isUserEnabled) return
        val appearance = config.appearanceFlow.value
        val notification = sbn.notification ?: return
        val extras = notification.extras
        val screenOn = BuiltInUtilitiesManager.isScreenOnFlow.value

        // Capture media notification artwork & contentIntent BEFORE MediaSession refresh
        val isMediaTransport = notification.category == Notification.CATEGORY_TRANSPORT ||
            (extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true)
        if (isMediaTransport) {
            if (appearance.enableMedia) {
                mediaTracker?.onTransportNotificationPosted(sbn)
            }
            if (isKeyInIdlePreview(sbn.key)) {
                if (screenOn) scheduleIdleNotificationSummaryRefresh() else pendingIdleRefreshOnWake = true
            }
            return
        }

        // Calls (WhatsApp Voice/Video + Cellular / Dialer CallStyle)
        if (appearance.enableCalls && sbn.packageName != packageName && CallActivityExtractor.isCallNotification(sbn)) {
            notifChannel?.trySend(QueuedNotifTask(sbn, QueuedNotifKind.CALL))
            return
        } else if (controller.hasActiveRealCall()) {
            reconcileActiveCallsNow()
        }

        // Ongoing Live Activities (Google Maps Navigation, Timers, Rides/Delivery, Media Transfers)
        if (sbn.packageName != packageName) {
            if (appearance.enableLiveActivities && LiveActivityExtractor.isSupportedOngoing(sbn)) {
                notifChannel?.trySend(QueuedNotifTask(sbn, QueuedNotifKind.LIVE))
                return
            } else if (controller.visibleActivities.value.any { it.id == "live_${sbn.key}" }) {
                controller.dismissActivity("live_${sbn.key}")
            }
        }

        if (!appearance.enableNotifications || sbn.packageName in appearance.blockedNotifPackages) {
            if (isKeyInIdlePreview(sbn.key)) {
                if (screenOn) scheduleIdleNotificationSummaryRefresh() else pendingIdleRefreshOnWake = true
            }
            return
        }

        if (NotificationExtractor.shouldIgnore(sbn, packageName)) {
            if (isKeyInIdlePreview(sbn.key)) {
                if (screenOn) scheduleIdleNotificationSummaryRefresh() else pendingIdleRefreshOnWake = true
            }
            return
        }

        val safeExtras = extras ?: return
        val rawTitle = safeExtras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val rawText = safeExtras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val isMissedCall = NotificationExtractor.isMissedCallNotification(notification.category, rawTitle, rawText)
        if (!isMissedCall && currentRanking?.getRanking(sbn.key, scratchRanking) == true) {
            if (scratchRanking.importance <= NotificationManager.IMPORTANCE_MIN) return
        }

        if (!screenOn) {
            // Zero heavy bitmap/banner work while screen is off; refresh unread badges once screen wakes.
            // OTPs are the exception: a cheap text-only check keeps them so they can be shown on wake.
            pendingIdleRefreshOnWake = true
            if (appearance.enableOtpDetection && isOtpNotification(sbn)) {
                rememberOtpForWake(QueuedNotifTask(sbn, QueuedNotifKind.REGULAR, isMissedCall = isMissedCall))
            }
            return
        }

        scheduleIdleNotificationSummaryRefresh()
        notifChannel?.trySend(QueuedNotifTask(sbn, QueuedNotifKind.REGULAR, isMissedCall = isMissedCall))
    }

    private suspend fun processQueuedNotification(task: QueuedNotifTask) {
        val sbn = task.sbn
        when (task.kind) {
            QueuedNotifKind.CALL -> {
                val callId = "call_${sbn.key}"
                val call = withContext(Dispatchers.Default) {
                    CallActivityExtractor.extract(this@IslandNotificationListener, sbn)
                } ?: return
                if (!isListenerBound) return
                controller.postActivity(
                    IslandActivity(
                        id = callId,
                        kind = ActivityKind.CALL,
                        persistent = true,
                        content = ActivityContent(
                            appName = call.appName,
                            title = call.callerName,
                            subtitle = call.callLabel,
                            packageName = call.packageName,
                            contentIntent = call.contentIntent,
                            accentColorArgb = call.accentColorArgb,
                            callPayload = call
                        )
                    )
                )
                reconcileActiveCallsNow()
                ensureCallWatchdogRunning()
                if (isKeyInIdlePreview(sbn.key)) {
                    if (BuiltInUtilitiesManager.isScreenOnFlow.value) {
                        scheduleIdleNotificationSummaryRefresh()
                    } else {
                        pendingIdleRefreshOnWake = true
                    }
                }
            }
            QueuedNotifKind.LIVE -> {
                val live = withContext(Dispatchers.Default) {
                    LiveActivityExtractor.extract(this@IslandNotificationListener, sbn)
                } ?: return
                if (!isListenerBound) return
                controller.postActivity(
                    IslandActivity(
                        id = "live_${sbn.key}",
                        kind = ActivityKind.LIVE_ACTIVITY,
                        persistent = true,
                        content = ActivityContent(
                            appName = live.appName,
                            title = live.primaryInstruction,
                            subtitle = live.secondaryMeta,
                            extraText = live.etaChip,
                            progress = live.progress,
                            packageName = live.packageName,
                            contentIntent = live.contentIntent,
                            accentColorArgb = live.accentColorArgb,
                            livePayload = live
                        )
                    )
                )
                if (isKeyInIdlePreview(sbn.key)) {
                    if (BuiltInUtilitiesManager.isScreenOnFlow.value) {
                        scheduleIdleNotificationSummaryRefresh()
                    } else {
                        pendingIdleRefreshOnWake = true
                    }
                }
            }
            QueuedNotifKind.REGULAR -> {
                val appearance = IslandConfig.getInstance(this).appearanceFlow.value
                val extracted = withContext(Dispatchers.Default) {
                    val rawPayload = NotificationExtractor.extract(this@IslandNotificationListener, sbn)
                        ?: return@withContext null
                    val otp = if (appearance.enableOtpDetection) {
                        OtpDetector.extractOtp(
                            sender = rawPayload.senderName,
                            body = rawPayload.latestMessage,
                            appName = rawPayload.appName,
                            extraSearchText = rawPayload.otpSearchText
                        )
                    } else {
                        null
                    }
                    Pair(rawPayload, otp)
                } ?: return
                if (!isListenerBound) return
                val (rawPayload, otp) = extracted
                val payload = if (otp != null) {
                    DropShelfManager.addOtpItem(otp.code, otp.provider)
                    val resolvedMessage = if (OtpDetector.containsOtpCode(rawPayload.latestMessage, otp.code)) {
                        rawPayload.latestMessage
                    } else {
                        OtpDetector.findMatchingSnippet(rawPayload.otpSearchText, otp.code)
                            .ifBlank { rawPayload.latestMessage }
                    }
                    rawPayload.copy(
                        latestMessage = resolvedMessage,
                        otpCode = otp.code,
                        otpProvider = otp.provider
                    )
                } else {
                    if (appearance.autoCaptureClipboard &&
                        DropShelfManager.extractFirstUrl(rawPayload.latestMessage) != null
                    ) {
                        DropShelfManager.addCapturedText(rawPayload.latestMessage, rawPayload.senderName)
                    }
                    rawPayload
                }

                controller.postActivity(
                    IslandActivity(
                        id = "notif_${sbn.key}",
                        kind = ActivityKind.NOTIFICATION,
                        persistent = false,
                        durationMs = when {
                            otp != null -> 35_000L
                            task.isMissedCall -> 7000L
                            else -> 6000L
                        },
                        content = ActivityContent(
                            appName = payload.appName,
                            title = if (otp != null) {
                                "${otp.provider} OTP"
                            } else {
                                payload.conversationTitle.ifBlank { payload.senderName }
                            },
                            subtitle = payload.latestMessage,
                            packageName = payload.packageName,
                            contentIntent = payload.contentIntent,
                            accentColorArgb = if (otp != null) 0xFF30D158.toInt() else payload.accentColorArgb,
                            notificationPayload = payload
                        )
                    )
                )
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null || !isListenerBound) return
        val callId = "call_${sbn.key}"
        controller.dismissActivity(callId)
        pendingWakeOtps.removeAll { it.task.sbn.key == sbn.key }
        if (controller.hasActiveRealCall() || CallActivityExtractor.isCallNotification(sbn)) {
            reconcileActiveCallsNow()
        }

        val notification = sbn.notification
        val isMedia = notification?.category == Notification.CATEGORY_TRANSPORT ||
            notification?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true ||
            mediaTracker?.activePackageName == sbn.packageName
        if (isMedia) {
            mediaTracker?.onNotificationRemovedForPackage(sbn.packageName)
            if (isKeyInIdlePreview(sbn.key)) {
                scheduleIdleNotificationSummaryRefresh()
            }
        } else {
            controller.dismissActivity("live_${sbn.key}")
            controller.dismissActivity("notif_${sbn.key}")
            if (NotificationExtractor.isIdleAmbientCandidate(sbn, packageName) || isKeyInIdlePreview(sbn.key)) {
                scheduleIdleNotificationSummaryRefresh()
            }
        }
    }

    private fun scheduleIdleNotificationSummaryRefresh(immediate: Boolean = false) {
        if (!isListenerBound) return
        idleSummaryJob?.cancel()
        idleSummaryJob = serviceScope.launch {
            if (!immediate) delay(60L)
            if (!isActive || !isListenerBound) return@launch
            val result = withContext(Dispatchers.IO) {
                buildIdleSummarySnapshot()
            }
            if (!isActive || !isListenerBound) return@launch
            IdleStatusRepository.setPreviewAssets(result.intents, result.icons)
            IdleStatusRepository.updateUnreadNotifications(result.entries)
        }
    }

    private data class IdleSummaryResult(
        val entries: List<IdleNotificationEntry>,
        val intents: Map<String, PendingIntent>,
        val icons: Map<String, Bitmap>
    )

    private fun buildIdleSummarySnapshot(): IdleSummaryResult {
        val config = IslandConfig.getInstance(this)
        val appearance = config.appearanceFlow.value
        if (!config.isUserEnabled || !appearance.enableNotifications) {
            return IdleSummaryResult(emptyList(), emptyMap(), emptyMap())
        }
        val intentMap = LinkedHashMap<String, PendingIntent>()
        val iconMap = LinkedHashMap<String, Bitmap>()
        val pkgIconCache = HashMap<String, Bitmap>()
        val entries = try {
            activeNotifications
                ?.asSequence()
                ?.filterNotNull()
                ?.filter { sbn ->
                    sbn.packageName !in appearance.blockedNotifPackages &&
                        NotificationExtractor.isIdleAmbientCandidate(sbn, packageName)
                }
                ?.map { sbn ->
                    val n = sbn.notification
                    val extras = n.extras
                    val pkg = sbn.packageName ?: ""
                    val appName = ImageUtils.getAppLabel(this, pkg, fallback = pkg)
                    val previewThread = NotificationExtractor.extractPreviewThread(sbn, appName)
                    val rawTitle = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                    val rawConvTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
                    val isIgPkg = pkg.contains("instagram", ignoreCase = true)
                    val fallbackCleanTitle = NotificationExtractor.stripMultiAccountPrefix(
                        NotificationExtractor.stripGroupCountSuffix(rawConvTitle.ifBlank { rawTitle }),
                        isInstagram = isIgPkg
                    ).first
                    val cleanTitle = previewThread?.conversationTitle?.takeIf { it.isNotBlank() }
                        ?: previewThread?.senderName?.takeIf { it.isNotBlank() }
                        ?: fallbackCleanTitle.ifBlank { rawTitle }
                    val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
                    val rawText = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                    val linesLast = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                        ?.lastOrNull()?.toString()?.trim().orEmpty()
                    val displayBody = previewThread?.messageBody?.takeIf { it.isNotBlank() }
                        ?: linesLast.ifBlank { rawText.ifBlank { bigText } }
                    val isMissed = NotificationExtractor.isMissedCallNotification(n.category, rawTitle, displayBody)
                    n.contentIntent?.let { intentMap[sbn.key] = it }
                    val cachedBmp = pkgIconCache[pkg] ?: ImageUtils
                        .getAppIconBitmap(this, pkg, sizePx = 56)
                        ?.also { pkgIconCache[pkg] = it }
                    if (cachedBmp != null) {
                        iconMap[sbn.key] = cachedBmp
                    }
                    val accent = if (isMissed) {
                        0xFFFF453A.toInt()
                    } else {
                        ImageUtils.getAppAccentArgb(pkg, cachedBmp) ?: 0xFF38BDF8.toInt()
                    }
                    IdleNotificationEntry(
                        key = sbn.key,
                        groupKey = sbn.groupKey ?: sbn.key,
                        packageName = pkg,
                        isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                        isMissedCall = isMissed,
                        title = cleanTitle,
                        text = displayBody,
                        appName = appName,
                        postTimeMs = sbn.postTime,
                        accentColorArgb = accent,
                        conversationTitle = previewThread?.conversationTitle.orEmpty(),
                        messageCount = previewThread?.messageCount ?: 1,
                        messages = previewThread?.messages.orEmpty(),
                        accountHandle = previewThread?.accountHandle.orEmpty()
                    )
                }
                ?.toList()
                ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
        return IdleSummaryResult(entries = entries, intents = intentMap, icons = iconMap)
    }

    private fun isOtpNotification(sbn: StatusBarNotification): Boolean {
        return try {
            val thread = NotificationExtractor.extractPreviewThread(sbn, "") ?: return false
            OtpDetector.extractOtp(
                sender = thread.senderName,
                body = thread.messageBody,
                appName = "",
                extraSearchText = thread.otpSearchText
            ) != null
        } catch (_: Throwable) {
            false
        }
    }

    private fun rememberOtpForWake(task: QueuedNotifTask) {
        pendingWakeOtps.removeAll { it.task.sbn.key == task.sbn.key }
        while (pendingWakeOtps.size >= MAX_PENDING_WAKE_OTPS) {
            pendingWakeOtps.removeAt(0)
        }
        pendingWakeOtps.add(PendingWakeOtp(task, SystemClock.elapsedRealtime()))
    }

    private fun flushPendingWakeOtps() {
        if (pendingWakeOtps.isEmpty()) return
        val now = SystemClock.elapsedRealtime()
        val pending = pendingWakeOtps.toList()
        pendingWakeOtps.clear()
        val activeKeys: Set<String>? = try {
            activeNotifications?.mapNotNull { it?.key }?.toSet()
        } catch (_: Throwable) {
            null
        }
        for (entry in pending) {
            if (now - entry.postedAtElapsedMs > WAKE_OTP_MAX_AGE_MS) continue
            if (activeKeys != null && entry.task.sbn.key !in activeKeys) continue
            notifChannel?.trySend(entry.task)
        }
    }

    private fun reconcileActiveCallsNow(): Set<String> {
        val validCallIds = try {
            activeNotifications
                ?.asSequence()
                ?.filter { it != null && it.packageName != packageName && CallActivityExtractor.isCallNotification(it) }
                ?.map { "call_${it.key}" }
                ?.toSet()
                ?: emptySet()
        } catch (_: Throwable) {
            return emptySet()
        }
        controller.retainOnlyActiveCalls(validCallIds)
        if (validCallIds.isEmpty()) {
            // No call left: undo any microphone mute this app applied itself
            CallAudioHelper.restoreMicIfMutedByUs(this)
        }
        return validCallIds
    }

    private fun ensureCallWatchdogRunning() {
        if (callWatchdogJob?.isActive == true) return
        callWatchdogJob = serviceScope.launch {
            while (isActive) {
                delay(if (BuiltInUtilitiesManager.isScreenOnFlow.value) 900L else 2500L)
                val activeCalls = reconcileActiveCallsNow()
                if (activeCalls.isEmpty()) break
            }
            callWatchdogJob = null
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
        isListenerBound = false
        pendingWakeOtps.clear()
        CallAudioHelper.restoreMicIfMutedByUs(this)
        screenStateJob?.cancel()
        screenStateJob = null
        notifWorkerJob?.cancel()
        notifWorkerJob = null
        notifChannel?.close()
        notifChannel = null
        idleSummaryJob?.cancel()
        idleSummaryJob = null
        callWatchdogJob?.cancel()
        callWatchdogJob = null
        mediaTracker?.stop()
        mediaTracker = null
        IdleStatusRepository.clearPreviewAssets()
        IdleStatusRepository.updateUnreadNotifications(emptyList())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, IslandNotificationListener::class.java))
            } catch (_: Throwable) {
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        isListenerBound = false
        screenStateJob?.cancel()
        screenStateJob = null
        notifWorkerJob?.cancel()
        notifWorkerJob = null
        notifChannel?.close()
        notifChannel = null
        idleSummaryJob?.cancel()
        idleSummaryJob = null
        callWatchdogJob?.cancel()
        callWatchdogJob = null
        mediaTracker?.stop()
        mediaTracker = null
        IdleStatusRepository.clearPreviewAssets()
        serviceScope.cancel()
    }
}
