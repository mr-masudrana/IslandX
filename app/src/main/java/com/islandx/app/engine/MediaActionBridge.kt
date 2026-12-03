package com.islandx.app.engine

import android.app.PendingIntent
import android.content.Context
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.util.Log
import com.islandx.app.feature.common.AppLaunchHelper

object MediaActionBridge {
    private const val TAG = "MediaActionBridge"

    @Volatile
    var activeController: MediaController? = null

    @Volatile
    var activePackageName: String? = null

    @Volatile
    var activeLaunchIntent: PendingIntent? = null

    @Volatile
    var suppressedSessionToken: android.media.session.MediaSession.Token? = null

    @Volatile
    var suppressedTrackKey: String? = null

    fun play() {
        suppressedSessionToken = null
        suppressedTrackKey = null
        val controller = activeController
        if (controller != null) {
            try {
                controller.transportControls.play()
            } catch (e: Exception) {
                Log.e(TAG, "play failed", e)
            }
        } else {
            toggleSimulatedPlayState(true)
        }
    }

    fun pause() {
        val controller = activeController
        if (controller != null) {
            try {
                controller.transportControls.pause()
            } catch (e: Exception) {
                Log.e(TAG, "pause failed", e)
            }
        } else {
            toggleSimulatedPlayState(false)
        }
    }

    fun togglePlayPause() {
        suppressedSessionToken = null
        suppressedTrackKey = null
        val controller = activeController
        if (controller != null) {
            val state = controller.playbackState?.state
            if (state == PlaybackState.STATE_PLAYING) {
                pause()
            } else {
                play()
            }
        } else {
            val current = IslandController.getDefault().primaryActivity
            if (current != null && current.kind == ActivityKind.MEDIA) {
                toggleSimulatedPlayState(!current.content.isPlaying)
            }
        }
    }

    fun skipToNext() {
        val controller = activeController ?: return
        try {
            controller.transportControls.skipToNext()
        } catch (e: Exception) {
            Log.e(TAG, "skipToNext failed", e)
        }
    }

    fun skipToPrevious() {
        val controller = activeController ?: return
        try {
            controller.transportControls.skipToPrevious()
        } catch (e: Exception) {
            Log.e(TAG, "skipToPrevious failed", e)
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = activeController
        if (controller != null) {
            try {
                controller.transportControls.seekTo(positionMs.coerceAtLeast(0L))
            } catch (e: Exception) {
                Log.e(TAG, "seekTo failed", e)
            }
        } else {
            val ctrl = IslandController.getDefault()
            val current = ctrl.primaryActivity ?: return
            val payload = current.content.mediaPayload ?: return
            ctrl.postActivity(
                current.copy(
                    content = current.content.copy(
                        mediaPayload = payload.copy(positionMs = positionMs)
                    )
                )
            )
        }
    }

    fun stopAndClose(activityId: String = "media_active", trackKey: String? = null) {
        val controller = activeController
        suppressedSessionToken = controller?.sessionToken
        suppressedTrackKey = trackKey
        if (controller != null) {
            try {
                controller.transportControls.pause()
            } catch (_: Exception) {
            }
            try {
                controller.transportControls.stop()
            } catch (e: Exception) {
                Log.w(TAG, "stop failed: ${e.message}")
            }
        }
        IslandController.getDefault().dismissActivity(activityId)
    }

    fun openApp(context: Context): Boolean {
        val controller = activeController
        val pi = controller?.sessionActivity
            ?: activeLaunchIntent
            ?: IslandController.getDefault().primaryActivity?.content?.contentIntent
        val pkg = activePackageName
            ?: controller?.packageName
            ?: IslandController.getDefault().primaryActivity?.content?.packageName

        return AppLaunchHelper.launchApp(context, pi, pkg)
    }

    private fun toggleSimulatedPlayState(isPlaying: Boolean) {
        val controller = IslandController.getDefault()
        val current = controller.primaryActivity ?: return
        if (current.kind == ActivityKind.MEDIA) {
            val updatedPayload = current.content.mediaPayload?.copy(isPlaying = isPlaying)
            controller.postActivity(
                current.copy(
                    content = current.content.copy(
                        isPlaying = isPlaying,
                        mediaPayload = updatedPayload
                    )
                )
            )
        }
    }
}
