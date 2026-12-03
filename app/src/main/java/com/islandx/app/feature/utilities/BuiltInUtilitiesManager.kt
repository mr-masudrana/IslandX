package com.islandx.app.feature.utilities

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.islandx.app.engine.ActivityContent
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.IdleStatusRepository
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.TimerPayload
import com.islandx.app.state.IslandConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Built-in Focus / Pomodoro timer + back-camera Torch controller surfaced directly inside Dynamic Island.
 */
object BuiltInUtilitiesManager {

    private const val TAG = "IslandUtilities"
    const val FOCUS_TIMER_ID = "builtin_focus_timer"
    const val TORCH_EVENT_ID = "builtin_torch_status"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var activeController: IslandController = IslandController.getDefault()
    private var appContextRef: Context? = null
    private var targetEndElapsedMs: Long = 0L
    @Volatile
    private var isScreenOn: Boolean = true

    private val _isScreenOnFlow = MutableStateFlow(true)
    val isScreenOnFlow = _isScreenOnFlow.asStateFlow()

    private val _timerStateFlow = MutableStateFlow<TimerPayload?>(null)
    val timerStateFlow = _timerStateFlow.asStateFlow()

    private val _isTorchOnFlow = MutableStateFlow(false)
    val isTorchOnFlow = _isTorchOnFlow.asStateFlow()

    private val _isExternalCameraInUseFlow = MutableStateFlow(false)
    val isExternalCameraInUseFlow = _isExternalCameraInUseFlow.asStateFlow()

    private var registeredTorchManager: CameraManager? = null
    private var backCameraId: String? = null
    private val trackedCameraIds = HashSet<String>()
    private val unavailableCameraIds = HashSet<String>()
    @Volatile
    private var lastSelfTorchToggleUptimeMs: Long = 0L

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == backCameraId) {
                _isTorchOnFlow.value = enabled
                IdleStatusRepository.updateTorch(enabled)
            }
        }
    }

    private val availabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            trackedCameraIds.add(cameraId)
            unavailableCameraIds.remove(cameraId)
            if (unavailableCameraIds.isEmpty() && _isExternalCameraInUseFlow.value) {
                _isExternalCameraInUseFlow.value = false
            }
        }

        override fun onCameraUnavailable(cameraId: String) {
            trackedCameraIds.add(cameraId)
            val elapsedSinceTorch = SystemClock.uptimeMillis() - lastSelfTorchToggleUptimeMs
            if (elapsedSinceTorch in 0L..650L) return
            if (_isTorchOnFlow.value && cameraId == backCameraId) return
            unavailableCameraIds.add(cameraId)
            if (!_isExternalCameraInUseFlow.value) {
                _isExternalCameraInUseFlow.value = true
            }
        }
    }

    fun formatCountdown(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
        }
    }

    internal fun computeRemainingSeconds(targetEndElapsedMs: Long, nowElapsedMs: Long): Int {
        val remainingMs = (targetEndElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        return ((remainingMs + 999L) / 1000L).toInt().coerceAtLeast(0)
    }

    fun onScreenStateChanged(screenOn: Boolean) {
        if (isScreenOn == screenOn && _isScreenOnFlow.value == screenOn) return
        isScreenOn = screenOn
        _isScreenOnFlow.value = screenOn
        val current = _timerStateFlow.value ?: return
        if (current.isPaused) return
        if (screenOn && targetEndElapsedMs > 0L) {
            val nextRemaining = computeRemainingSeconds(targetEndElapsedMs, SystemClock.elapsedRealtime())
            if (nextRemaining == 0) {
                finishTimer(current, activeController)
                return
            } else if (nextRemaining != current.remainingSec) {
                val updated = current.copy(remainingSec = nextRemaining)
                _timerStateFlow.value = updated
                publishTimerActivity(updated, activeController)
            }
        }
        launchTicker(activeController)
    }

    private const val TIMER_PREFS = "dynamic_island_timer_prefs"

    private fun persistTimerState(payload: TimerPayload?, endElapsedMs: Long) {
        val ctx = appContextRef ?: return
        val prefs = ctx.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE)
        if (payload == null) {
            prefs.edit().clear().apply()
            return
        }
        val remMs = if (payload.isPaused) {
            payload.remainingSec * 1000L
        } else {
            (endElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        }
        prefs.edit()
            .putString("label", payload.label)
            .putInt("totalSec", payload.totalSec)
            .putInt("remainingSec", payload.remainingSec)
            .putBoolean("isPaused", payload.isPaused)
            .putLong("endWallMs", if (payload.isPaused) 0L else System.currentTimeMillis() + remMs)
            .apply()
    }

    fun restorePersistedTimer(context: Context, controller: IslandController = IslandController.getDefault()) {
        appContextRef = context.applicationContext
        if (_timerStateFlow.value != null) return
        val prefs = context.applicationContext.getSharedPreferences(TIMER_PREFS, Context.MODE_PRIVATE)
        val totalSec = prefs.getInt("totalSec", 0)
        if (totalSec <= 0) return
        val label = prefs.getString("label", "Focus") ?: "Focus"
        val isPaused = prefs.getBoolean("isPaused", false)
        activeController = controller
        if (isPaused) {
            val remSec = prefs.getInt("remainingSec", 0).coerceIn(1, totalSec)
            val restored = TimerPayload(FOCUS_TIMER_ID, label, remSec, totalSec, isPaused = true)
            targetEndElapsedMs = 0L
            _timerStateFlow.value = restored
            publishTimerActivity(restored, controller)
        } else {
            val endWallMs = prefs.getLong("endWallMs", 0L)
            val remainingMs = (endWallMs - System.currentTimeMillis()).coerceAtLeast(0L)
            if (remainingMs <= 1000L) {
                prefs.edit().clear().apply()
                return
            }
            val remSec = ((remainingMs + 999L) / 1000L).toInt().coerceIn(1, totalSec)
            targetEndElapsedMs = SystemClock.elapsedRealtime() + remainingMs
            val restored = TimerPayload(FOCUS_TIMER_ID, label, remSec, totalSec, isPaused = false)
            _timerStateFlow.value = restored
            publishTimerActivity(restored, controller)
            launchTicker(controller)
        }
    }

    fun startFocusTimer(
        minutes: Int,
        label: String = "Focus",
        controller: IslandController = IslandController.getDefault()
    ) {
        val totalSec = (minutes.coerceIn(1, 180)) * 60
        activeController = controller
        timerJob?.cancel()
        targetEndElapsedMs = SystemClock.elapsedRealtime() + totalSec * 1000L
        val initial = TimerPayload(
            timerId = FOCUS_TIMER_ID,
            label = label,
            remainingSec = totalSec,
            totalSec = totalSec,
            isPaused = false
        )
        _timerStateFlow.value = initial
        persistTimerState(initial, targetEndElapsedMs)
        publishTimerActivity(initial, controller)
        launchTicker(controller)
    }

    fun toggleTimerPause(controller: IslandController = IslandController.getDefault()) {
        val current = _timerStateFlow.value ?: return
        activeController = controller
        if (!current.isPaused) {
            val remSec = if (targetEndElapsedMs > 0L) {
                computeRemainingSeconds(targetEndElapsedMs, SystemClock.elapsedRealtime())
                    .coerceIn(1, current.totalSec.coerceAtLeast(1))
            } else {
                current.remainingSec
            }
            val next = current.copy(remainingSec = remSec, isPaused = true)
            targetEndElapsedMs = 0L
            _timerStateFlow.value = next
            persistTimerState(next, 0L)
            publishTimerActivity(next, controller)
            timerJob?.cancel()
            timerJob = null
        } else {
            val next = current.copy(isPaused = false)
            targetEndElapsedMs = SystemClock.elapsedRealtime() + next.remainingSec * 1000L
            _timerStateFlow.value = next
            persistTimerState(next, targetEndElapsedMs)
            publishTimerActivity(next, controller)
            launchTicker(controller)
        }
    }

    fun addOneMinute(controller: IslandController = IslandController.getDefault()) {
        val current = _timerStateFlow.value ?: return
        activeController = controller
        val maxSec = 180 * 60
        val baseRemaining = if (!current.isPaused && targetEndElapsedMs > 0L) {
            computeRemainingSeconds(targetEndElapsedMs, SystemClock.elapsedRealtime())
        } else {
            current.remainingSec
        }
        val nextRemaining = (baseRemaining + 60).coerceAtMost(maxSec)
        val nextTotal = maxOf(current.totalSec, nextRemaining)
        if (!current.isPaused) {
            targetEndElapsedMs = SystemClock.elapsedRealtime() + nextRemaining * 1000L
        }
        val next = current.copy(remainingSec = nextRemaining, totalSec = nextTotal)
        _timerStateFlow.value = next
        persistTimerState(next, targetEndElapsedMs)
        publishTimerActivity(next, controller)
        if (!current.isPaused && !isScreenOn) {
            launchTicker(controller)
        }
    }

    fun stopFocusTimer(controller: IslandController = IslandController.getDefault()) {
        timerJob?.cancel()
        timerJob = null
        targetEndElapsedMs = 0L
        _timerStateFlow.value = null
        persistTimerState(null, 0L)
        controller.dismissActivity(FOCUS_TIMER_ID)
    }

    private fun finishTimer(current: TimerPayload, controller: IslandController) {
        timerJob?.cancel()
        timerJob = null
        targetEndElapsedMs = 0L
        _timerStateFlow.value = null
        persistTimerState(null, 0L)
        controller.dismissActivity(FOCUS_TIMER_ID)
        playTimerDoneAlert()
        controller.postActivity(
            IslandActivity(
                id = "builtin_focus_done",
                kind = ActivityKind.SYSTEM_EVENT,
                persistent = false,
                durationMs = 4000L,
                content = ActivityContent(
                    title = "FOCUS DONE",
                    subtitle = "${current.totalSec / 60}m complete",
                    accentColorArgb = 0xFFFF9F0A.toInt()
                )
            )
        )
    }

    private fun playTimerDoneAlert() {
        val ctx = appContextRef ?: return
        val cfg = IslandConfig.getInstance(ctx).appearanceFlow.value
        if (cfg.timerSoundEnabled) {
            runCatching {
                val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                RingtoneManager.getRingtone(ctx, uri)?.play()
            }
        }
        if (cfg.hapticsEnabled) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(
                        VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    @Suppress("DEPRECATION")
                    val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v?.vibrate(VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION")
                        v?.vibrate(180L)
                    }
                }
            }
        }
    }

    private fun launchTicker(controller: IslandController) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (isActive) {
                val current = _timerStateFlow.value ?: break
                if (current.isPaused) break
                val remainingMs = (targetEndElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                if (remainingMs <= 0L) {
                    finishTimer(current, controller)
                    break
                }
                if (!isScreenOn) {
                    // Zero 1Hz CPU wakeups while screen is off: wait once until timer completes
                    delay(remainingMs)
                    val stillRunning = _timerStateFlow.value ?: break
                    if (!stillRunning.isPaused && (targetEndElapsedMs - SystemClock.elapsedRealtime()) <= 50L) {
                        finishTimer(stillRunning, controller)
                        break
                    }
                    continue
                }
                val stepDelayMs = (remainingMs % 1000L).let { mod -> if (mod >= 50L) mod else 1000L }
                delay(stepDelayMs)
                val latest = _timerStateFlow.value ?: break
                if (latest.isPaused) break
                val nextRemaining = computeRemainingSeconds(targetEndElapsedMs, SystemClock.elapsedRealtime())
                if (nextRemaining == 0) {
                    finishTimer(latest, controller)
                    break
                } else if (nextRemaining != latest.remainingSec) {
                    val updated = latest.copy(remainingSec = nextRemaining)
                    _timerStateFlow.value = updated
                    publishTimerActivity(updated, controller)
                }
            }
        }
    }

    private fun publishTimerActivity(payload: TimerPayload, controller: IslandController) {
        val progress = if (payload.totalSec > 0) {
            (payload.remainingSec.toFloat() / payload.totalSec.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        controller.postActivity(
            IslandActivity(
                id = FOCUS_TIMER_ID,
                kind = ActivityKind.TIMER,
                persistent = true,
                content = ActivityContent(
                    title = payload.label,
                    subtitle = formatCountdown(payload.remainingSec),
                    progress = progress,
                    isPlaying = !payload.isPaused,
                    accentColorArgb = 0xFFFF9F0A.toInt(),
                    timerPayload = payload
                )
            )
        )
    }

    fun registerTorchListener(context: Context) {
        appContextRef = context.applicationContext
        if (registeredTorchManager != null) return
        try {
            val cm = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return
            backCameraId = resolveBackFlashCameraId(cm)
            val mainHandler = Handler(Looper.getMainLooper())
            if (backCameraId != null) {
                cm.registerTorchCallback(torchCallback, mainHandler)
            }
            cm.registerAvailabilityCallback(availabilityCallback, mainHandler)
            registeredTorchManager = cm
        } catch (t: Throwable) {
            Log.w(TAG, "Torch listener init skipped: ${t.message}")
        }
    }

    fun unregisterTorchListener() {
        try {
            registeredTorchManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Throwable) {
        }
        try {
            registeredTorchManager?.unregisterAvailabilityCallback(availabilityCallback)
        } catch (_: Throwable) {
        }
        trackedCameraIds.clear()
        unavailableCameraIds.clear()
        _isExternalCameraInUseFlow.value = false
        registeredTorchManager = null
    }

    fun toggleTorch(
        context: Context,
        controller: IslandController = IslandController.getDefault(),
        postStatusPill: Boolean = true
    ): Boolean? {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null
            val camId = backCameraId ?: resolveBackFlashCameraId(cm).also { backCameraId = it } ?: return null
            val targetState = !_isTorchOnFlow.value
            lastSelfTorchToggleUptimeMs = SystemClock.uptimeMillis()
            cm.setTorchMode(camId, targetState)
            _isTorchOnFlow.value = targetState
            IdleStatusRepository.updateTorch(targetState)
            if (postStatusPill) {
                controller.postActivity(
                    IslandActivity(
                        id = TORCH_EVENT_ID,
                        kind = ActivityKind.SYSTEM_EVENT,
                        persistent = false,
                        durationMs = 1800L,
                        content = ActivityContent(
                            title = if (targetState) "TORCH ON" else "TORCH OFF",
                            subtitle = if (targetState) "Flashlight active" else "Flashlight off",
                            accentColorArgb = if (targetState) 0xFFFFD60A.toInt() else 0xFFA1A1AA.toInt()
                        )
                    )
                )
            }
            targetState
        } catch (t: Throwable) {
            Log.w(TAG, "toggleTorch failed: ${t.message}")
            null
        }
    }

    private fun resolveBackFlashCameraId(cm: CameraManager): String? {
        val ids = try {
            cm.cameraIdList
        } catch (_: Throwable) {
            return null
        }
        return ids.firstOrNull { id ->
            try {
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val lens = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && lens == CameraCharacteristics.LENS_FACING_BACK
            } catch (_: Throwable) {
                false
            }
        } ?: ids.firstOrNull { id ->
            try {
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } catch (_: Throwable) {
                false
            }
        }
    }
}
