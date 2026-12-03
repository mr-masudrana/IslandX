package com.islandx.app.feature.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.islandx.app.engine.CallPayload
import com.islandx.app.feature.common.AppLaunchHelper

data class CallAudioState(
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false,
    val canToggleSpeaker: Boolean = false
)

/**
 * Call audio controls backed cleanly by notification PendingIntent actions and AudioManager state.
 * Note: Android 14/15 AudioDeviceBroker rejects external UIDs overriding VoIP speaker routes
 * unless the app itself exposes a speaker PendingIntent action, so Speaker is exposed only when actionable.
 */
object CallAudioHelper {

    @Volatile
    private var micMutedByUs: Boolean = false

    fun clearOwnedRouteSafely(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
                am.clearCommunicationDevice()
            } catch (_: Exception) {
            }
        }
    }

    fun readState(context: Context, call: CallPayload?): CallAudioState {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return CallAudioState(canToggleSpeaker = call?.speakerIntent != null)
        val muted = try {
            am.isMicrophoneMute
        } catch (_: Exception) {
            false
        }
        val speaker = isSpeakerActive(am)
        val canToggleSpeaker = call?.speakerIntent != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        return CallAudioState(isMuted = muted, isSpeakerOn = speaker, canToggleSpeaker = canToggleSpeaker)
    }

    fun toggleMute(context: Context, call: CallPayload?): CallAudioState {
        val mutePi = call?.muteIntent
        if (mutePi != null && AppLaunchHelper.sendActionPendingIntent(context, mutePi)) {
            return readState(context, call)
        }
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return readState(context, call)
        try {
            val wantMuted = !am.isMicrophoneMute
            am.isMicrophoneMute = wantMuted
            // Only claim ownership if the system actually applied it; restored when the call ends
            micMutedByUs = wantMuted && am.isMicrophoneMute
        } catch (_: Exception) {
        }
        return readState(context, call)
    }

    /**
     * The global microphone mute outlives the call, so undo it if (and only if) this app set it.
     */
    fun restoreMicIfMutedByUs(context: Context) {
        if (!micMutedByUs) return
        micMutedByUs = false
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (am.isMicrophoneMute) am.isMicrophoneMute = false
        } catch (_: Exception) {
        }
    }

    fun toggleSpeaker(context: Context, call: CallPayload?): CallAudioState {
        val speakerPi = call?.speakerIntent
        if (speakerPi != null && AppLaunchHelper.sendActionPendingIntent(context, speakerPi)) {
            return readState(context, call)
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return readState(context, call)
            try {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = !am.isSpeakerphoneOn
            } catch (_: Exception) {
            }
        }
        return readState(context, call)
    }

    private fun isSpeakerActive(am: AudioManager): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn
            }
        } catch (_: Exception) {
            false
        }
    }
}
