package com.islandx.app.feature.media

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.util.Log
import android.util.LruCache
import com.islandx.app.R
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.MediaActionBridge
import com.islandx.app.engine.MediaPayload
import com.islandx.app.feature.common.ImageUtils
import com.islandx.app.state.IslandConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class MediaSessionTracker(
    private val context: Context,
    private val listenerComponent: ComponentName,
    private val islandController: IslandController = IslandController.getDefault()
) {
    private val TAG = "MediaSessionTracker"
    private val mainHandler by lazy(LazyThreadSafetyMode.NONE) { Handler(Looper.getMainLooper()) }
    private val trackerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaSessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private var activeCallback: MediaController.Callback? = null

    val activePackageName: String?
        get() = activeController?.packageName

    private val notificationArtCache = object : LruCache<String, Bitmap>(6) {}
    private val notificationLaunchCache = ConcurrentHashMap<String, PendingIntent>()
    private val transportArtJobs = ConcurrentHashMap<String, Job>()

    private data class TrackVisualCache(
        val trackKey: String,
        val notifArtVersion: Long,
        val scaledArt: Bitmap?,
        val ambientArt: Bitmap?,
        val appIcon: Bitmap?,
        val appLabel: String,
        val primaryAccent: Int?,
        val secondaryAccent: Int?
    )

    private var notifArtVersion: Long = 0L
    private var metadataDirty: Boolean = true
    private var visualCache: TrackVisualCache? = null
    private var visualBuildJob: Job? = null
    private var pausedExpiryJob: Job? = null
    private var pausedSinceElapsedMs: Long = 0L
    private var visualBuildSeq: Long = 0L
    @Volatile
    private var isScreenOn: Boolean = true

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        onSessionsUpdated(controllers)
    }

    fun setScreenOn(screenOn: Boolean) {
        if (isScreenOn == screenOn) return
        isScreenOn = screenOn
        if (!screenOn) {
            visualBuildJob?.cancel()
            visualBuildJob = null
        } else {
            val timeoutMin = IslandConfig.getInstance(context).appearanceFlow.value.pausedMediaTimeoutMin
            if (isPausedSessionExpired(false, pausedSinceElapsedMs, SystemClock.elapsedRealtime(), timeoutMin)) {
                clearActiveSession()
            } else {
                refresh()
            }
        }
    }

    fun start() {
        try {
            val mm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            mediaSessionManager = mm
            onSessionsUpdated(mm?.getActiveSessions(listenerComponent))
            mm?.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, mainHandler)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaSessionTracker", e)
        }
    }

    /**
     * Captures YouTube/player notification artwork & launch PendingIntent because several
     * players (notably YouTube) place decoded thumbnail Bitmaps into notification.largeIcon
     * rather than MediaMetadata.METADATA_KEY_ALBUM_ART.
     */
    fun onTransportNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        val notification = sbn.notification ?: return

        notification.contentIntent?.let { pi ->
            notificationLaunchCache[pkg] = pi
        }

        // Icon loading can hit disk / content URIs and bitmap scaling is CPU work, so it runs off the
        // main thread. A newer notification for the same package supersedes any extraction in flight.
        transportArtJobs.remove(pkg)?.cancel()
        val job = trackerScope.launch {
            val extractedArt = withContext(Dispatchers.Default) { extractTransportArt(notification) }
            if (extractedArt != null) {
                val prev = notificationArtCache.get(pkg)
                if (prev == null || prev.isRecycled || !extractedArt.sameAs(prev)) {
                    notificationArtCache.put(pkg, extractedArt)
                    notifArtVersion++
                    metadataDirty = true
                } else {
                    extractedArt.recycle()
                }
            }
            refresh()
        }
        transportArtJobs[pkg] = job
        job.invokeOnCompletion { transportArtJobs.remove(pkg, job) }
    }

    private fun extractTransportArt(notification: Notification): Bitmap? {
        var art: Bitmap? = null
        try {
            val largeIcon = notification.getLargeIcon()
            if (largeIcon != null) {
                art = ImageUtils.drawableToBitmap(largeIcon.loadDrawable(context), sizePx = 192)
            }
        } catch (_: Exception) {
        }
        if (art == null) {
            try {
                val extras = notification.extras
                if (extras != null) {
                    @Suppress("DEPRECATION")
                    val rawExtra = (extras.getParcelable(Notification.EXTRA_PICTURE) as? Bitmap)
                        ?: (extras.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap)
                    art = ImageUtils.scaleDownBitmap(rawExtra, maxSizePx = 192)
                }
            } catch (_: Exception) {
            }
        }
        return art
    }

    fun refresh() {
        try {
            val mm = mediaSessionManager
                ?: (context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
            mediaSessionManager = mm
            onSessionsUpdated(mm?.getActiveSessions(listenerComponent))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refresh MediaSessionTracker", e)
        }
    }

    fun stop() {
        visualBuildJob?.cancel()
        visualBuildJob = null
        detachCallback()
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove session listener", e)
        }
        mediaSessionManager = null
        activeController = null
        visualCache = null
        transportArtJobs.values.forEach { it.cancel() }
        transportArtJobs.clear()
        notificationArtCache.evictAll()
        notificationLaunchCache.clear()
        MediaActionBridge.activeController = null
        MediaActionBridge.activePackageName = null
        MediaActionBridge.activeLaunchIntent = null
        trackerScope.cancel()
    }

    fun onNotificationRemovedForPackage(pkg: String) {
        transportArtJobs.remove(pkg)?.cancel()
        notificationArtCache.remove(pkg)
        notificationLaunchCache.remove(pkg)
        if (activeController?.packageName == pkg) {
            clearActiveSession()
            refresh()
        }
    }

    private fun onSessionsUpdated(controllers: List<MediaController>?) {
        if (!IslandConfig.getInstance(context).appearanceFlow.value.enableMedia) {
            clearActiveSession()
            return
        }
        if (controllers.isNullOrEmpty()) {
            clearActiveSession()
            return
        }

        val selected = selectPrimaryController(controllers)
        if (selected == null) {
            clearActiveSession()
            return
        }

        if (activeController?.sessionToken != selected.sessionToken) {
            detachCallback()
            activeController = selected
            metadataDirty = true
            MediaActionBridge.activeController = selected
            MediaActionBridge.activePackageName = selected.packageName

            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    publishFromController(selected)
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    metadataDirty = true
                    publishFromController(selected)
                }

                override fun onSessionDestroyed() {
                    if (activeController?.sessionToken == selected.sessionToken) {
                        clearActiveSession()
                        refresh()
                    }
                }
            }
            activeCallback = callback
            try {
                selected.registerCallback(callback, mainHandler)
            } catch (e: Exception) {
                Log.w(TAG, "registerCallback failed for ${selected.packageName}: ${e.message}")
            }
        }

        publishFromController(selected)
    }

    private fun selectPrimaryController(controllers: List<MediaController>): MediaController? {
        val valid = controllers.filter { it.metadata != null }
        if (valid.isEmpty()) return controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }

        return valid.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: valid.firstOrNull { it.sessionToken == activeController?.sessionToken }
            ?: valid.firstOrNull()
    }

    private fun detachCallback() {
        val ctrl = activeController
        val cb = activeCallback
        if (ctrl != null && cb != null) {
            try {
                ctrl.unregisterCallback(cb)
            } catch (_: Exception) {
            }
        }
        activeCallback = null
    }

    private fun clearActiveSession() {
        visualBuildJob?.cancel()
        visualBuildJob = null
        pausedExpiryJob?.cancel()
        pausedExpiryJob = null
        pausedSinceElapsedMs = 0L
        detachCallback()
        activeController = null
        visualCache = null
        metadataDirty = true
        MediaActionBridge.activeController = null
        MediaActionBridge.activePackageName = null
        MediaActionBridge.activeLaunchIntent = null
        islandController.dismissActivity(MEDIA_ACTIVITY_ID)
    }

    private fun extractArtUriString(metadata: MediaMetadata?): String? {
        if (metadata == null) return null
        return metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
    }

    private fun loadContentUriBitmap(uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank() || !uriString.startsWith("content://")) return null
        return ImageUtils.decodeBoundedUriBitmap(context, Uri.parse(uriString), maxSizePx = 192)
    }

    private fun syncPausedExpiry(isPlaying: Boolean) {
        if (isPlaying) {
            pausedSinceElapsedMs = 0L
            pausedExpiryJob?.cancel()
            pausedExpiryJob = null
            return
        }
        val timeoutMin = IslandConfig.getInstance(context).appearanceFlow.value.pausedMediaTimeoutMin
        if (pausedSinceElapsedMs == 0L) {
            pausedSinceElapsedMs = SystemClock.elapsedRealtime()
        }
        pausedExpiryJob?.cancel()
        if (timeoutMin <= 0) {
            pausedExpiryJob = null
            return
        }
        val elapsed = (SystemClock.elapsedRealtime() - pausedSinceElapsedMs).coerceAtLeast(0L)
        val remainingDelay = ((timeoutMin * 60_000L) - elapsed).coerceAtLeast(1000L)
        pausedExpiryJob = trackerScope.launch {
            delay(remainingDelay)
            val ctrl = activeController
            val playingNow = ctrl?.playbackState?.state == PlaybackState.STATE_PLAYING
            if (!playingNow) {
                clearActiveSession()
            }
        }
    }

    private fun publishFromController(mediaController: MediaController) {
        if (!IslandConfig.getInstance(context).appearanceFlow.value.enableMedia) {
            clearActiveSession()
            return
        }
        val metadata = mediaController.metadata
        val playbackState = mediaController.playbackState
        val stateCode = playbackState?.state ?: PlaybackState.STATE_NONE

        if (stateCode == PlaybackState.STATE_STOPPED || stateCode == PlaybackState.STATE_NONE) {
            clearActiveSession()
            return
        }

        syncPausedExpiry(stateCode == PlaybackState.STATE_PLAYING)

        if (!isScreenOn) {
            // Defer off-screen bitmap scaling, ambient blur & state posts until screen wakes
            visualBuildJob?.cancel()
            visualBuildJob = null
            return
        }

        val rawTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""

        if (rawTitle.isBlank()) return

        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
            ?: context.getString(R.string.music_default)

        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val pkg = mediaController.packageName ?: ""
        val artUri = extractArtUriString(metadata)
        val trackKey = "$pkg|$rawTitle|$artist|$album|${artUri.orEmpty()}"

        val suppressedToken = MediaActionBridge.suppressedSessionToken
        if (suppressedToken != null && suppressedToken == mediaController.sessionToken) {
            val sameTrack = MediaActionBridge.suppressedTrackKey == null || MediaActionBridge.suppressedTrackKey == trackKey
            if (stateCode == PlaybackState.STATE_PLAYING || !sameTrack) {
                MediaActionBridge.suppressedSessionToken = null
                MediaActionBridge.suppressedTrackKey = null
            } else {
                return
            }
        }

        val existingCache = visualCache
        val cacheValid = existingCache != null &&
            existingCache.trackKey == trackKey &&
            existingCache.notifArtVersion == notifArtVersion &&
            !metadataDirty

        if (cacheValid && existingCache != null) {
            emitMediaActivity(
                mediaController = mediaController,
                metadata = metadata,
                playbackState = playbackState,
                stateCode = stateCode,
                rawTitle = rawTitle,
                artist = artist,
                album = album,
                pkg = pkg,
                visuals = existingCache
            )
            return
        }

        val rawMetadataArt = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val cachedNotifArt = notificationArtCache.get(pkg)
        val captureNotifVersion = notifArtVersion

        val seq = ++visualBuildSeq
        visualBuildJob?.cancel()

        // Fast-path immediate emission with cached track visuals if available while art/blur builds off-main
        if (existingCache != null && existingCache.trackKey == trackKey) {
            emitMediaActivity(
                mediaController = mediaController,
                metadata = metadata,
                playbackState = playbackState,
                stateCode = stateCode,
                rawTitle = rawTitle,
                artist = artist,
                album = album,
                pkg = pkg,
                visuals = existingCache
            )
        }

        visualBuildJob = trackerScope.launch {
            val builtVisuals = withContext(Dispatchers.Default) {
                val appLabel = ImageUtils.getAppLabel(context, pkg, fallback = pkg)
                val appIcon = ImageUtils.getAppIconBitmap(context, pkg, sizePx = 64)
                val scaledArt = ImageUtils.scaleDownBitmap(rawMetadataArt, maxSizePx = 192)
                    ?: loadContentUriBitmap(artUri)
                    ?: cachedNotifArt
                val visualSource = scaledArt ?: appIcon
                val primaryAccent = if (scaledArt != null) {
                    ImageUtils.extractVividAccentArgb(scaledArt)
                } else {
                    ImageUtils.getAppAccentArgb(pkg, appIcon)
                }
                val secondaryAccent = ImageUtils.extractSecondaryAccentArgb(visualSource)
                val ambientArt = ImageUtils.createAmbientBackdrop(visualSource)
                TrackVisualCache(
                    trackKey = trackKey,
                    notifArtVersion = captureNotifVersion,
                    scaledArt = scaledArt,
                    ambientArt = ambientArt,
                    appIcon = appIcon,
                    appLabel = appLabel,
                    primaryAccent = primaryAccent,
                    secondaryAccent = secondaryAccent
                )
            }
            if (seq != visualBuildSeq || activeController?.sessionToken != mediaController.sessionToken) {
                return@launch
            }
            visualCache = builtVisuals
            metadataDirty = false
            val latestPlayback = mediaController.playbackState ?: playbackState
            val latestStateCode = latestPlayback?.state ?: stateCode
            if (latestStateCode == PlaybackState.STATE_STOPPED || latestStateCode == PlaybackState.STATE_NONE) {
                clearActiveSession()
                return@launch
            }
            emitMediaActivity(
                mediaController = mediaController,
                metadata = mediaController.metadata ?: metadata,
                playbackState = latestPlayback,
                stateCode = latestStateCode,
                rawTitle = rawTitle,
                artist = artist,
                album = album,
                pkg = pkg,
                visuals = builtVisuals
            )
        }
    }

    private fun emitMediaActivity(
        mediaController: MediaController,
        metadata: MediaMetadata?,
        playbackState: PlaybackState?,
        stateCode: Int,
        rawTitle: String,
        artist: String,
        album: String,
        pkg: String,
        visuals: TrackVisualCache
    ) {
        val launchPi = mediaController.sessionActivity ?: notificationLaunchCache[pkg]
        MediaActionBridge.activeLaunchIntent = launchPi

        val isPlaying = stateCode == PlaybackState.STATE_PLAYING
        val durationMs = (metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).coerceAtLeast(0L)
        val positionMs = (playbackState?.position ?: 0L).coerceAtLeast(0L)
        val speed = playbackState?.playbackSpeed ?: if (isPlaying) 1f else 0f
        val lastUpdateElapsed = playbackState?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime()
        val actionsMask = playbackState?.actions ?: 0L

        val payload = MediaPayload(
            title = rawTitle,
            artist = artist,
            album = album,
            packageName = pkg,
            appName = visuals.appLabel,
            albumArt = visuals.scaledArt,
            ambientArt = visuals.ambientArt,
            appIcon = visuals.appIcon,
            accentColorArgb = visuals.primaryAccent,
            secondaryAccentArgb = visuals.secondaryAccent,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            playbackSpeed = speed,
            lastUpdateElapsedMs = lastUpdateElapsed,
            canSeek = (actionsMask and PlaybackState.ACTION_SEEK_TO) != 0L && durationMs > 0L,
            canSkipNext = actionsMask == 0L || (actionsMask and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L,
            canSkipPrevious = actionsMask == 0L || (actionsMask and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L,
            sessionActivity = launchPi
        )

        islandController.postActivity(
            IslandActivity(
                id = MEDIA_ACTIVITY_ID,
                kind = ActivityKind.MEDIA,
                persistent = true,
                content = ActivityContent(
                    title = rawTitle,
                    subtitle = artist,
                    isPlaying = isPlaying,
                    appName = visuals.appLabel,
                    packageName = pkg,
                    contentIntent = launchPi,
                    accentColorArgb = visuals.primaryAccent,
                    mediaPayload = payload
                )
            )
        )
    }

    companion object {
        const val MEDIA_ACTIVITY_ID = "media_active"

        fun isPausedSessionExpired(
            isPlaying: Boolean,
            pausedSinceElapsedMs: Long,
            nowElapsedMs: Long,
            timeoutMin: Int
        ): Boolean {
            if (isPlaying || pausedSinceElapsedMs <= 0L || timeoutMin <= 0) return false
            val limitMs = timeoutMin * 60_000L
            return (nowElapsedMs - pausedSinceElapsedMs) >= limitMs
        }

        fun interpolatePlaybackPosition(
            basePositionMs: Long,
            speed: Float,
            lastUpdateElapsedMs: Long,
            nowElapsedMs: Long,
            durationMs: Long,
            isPlaying: Boolean
        ): Long {
            if (!isPlaying) return basePositionMs.coerceIn(0L, durationMs.coerceAtLeast(basePositionMs))
            val delta = (nowElapsedMs - lastUpdateElapsedMs).coerceAtLeast(0L)
            val advanced = basePositionMs + (delta * speed.coerceAtLeast(0f)).toLong()
            return if (durationMs > 0L) advanced.coerceIn(0L, durationMs) else advanced.coerceAtLeast(0L)
        }

        fun formatDurationMs(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0) {
                String.format("%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%d:%02d", minutes, seconds)
            }
        }
    }
}
