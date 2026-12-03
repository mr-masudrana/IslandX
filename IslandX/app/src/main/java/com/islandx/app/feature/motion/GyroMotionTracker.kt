package com.islandx.app.feature.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

data class TiltState(
    val x: Float = 0f,
    val y: Float = 0f
)

/**
 * Ultra-lightweight 120Hz IMU Gyroscope/Accelerometer tracker driving Glow Mode liquid glass parallax.
 * Registers hardware sensors ONLY while overlay is visible and screen is awake.
 */
object GyroMotionTracker {

    private var sensorManager: SensorManager? = null
    private var activeSensor: Sensor? = null
    @Volatile
    private var isRegistered = false
    private var isGyroCapable = true

    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)
    private val mainHandler by lazy(LazyThreadSafetyMode.NONE) { Handler(Looper.getMainLooper()) }

    private var hasBaseline = false
    private var baselineRoll = 0f
    private var baselinePitch = 0f

    private var filteredX = 0f
    private var filteredY = 0f

    private val _tiltFlow = MutableStateFlow(TiltState())
    val tiltFlow = _tiltFlow.asStateFlow()

    val tiltXState = mutableFloatStateOf(0f)
    val tiltYState = mutableFloatStateOf(0f)

    private const val DEADZONE = 0.008f
    private const val EMIT_DELTA_THRESHOLD = 0.0035f

    private val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent?) {
            if (!isRegistered || event == null || event.values.size < 3) return
            val rawX: Float
            val rawY: Float
            if (isGyroCapable) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val pitch = orientationAngles[1]
                val roll = orientationAngles[2]
                if (!hasBaseline) {
                    baselinePitch = pitch
                    baselineRoll = roll
                    hasBaseline = true
                } else {
                    // Ultra-slow posture drift so wrist tilts hold liquid slosh angle naturally
                    baselinePitch += (pitch - baselinePitch) * 0.0025f
                    baselineRoll += (roll - baselineRoll) * 0.0025f
                }
                rawX = ((roll - baselineRoll) / 0.22f).coerceIn(-1f, 1f)
                rawY = ((pitch - baselinePitch) / 0.22f).coerceIn(-1f, 1f)
            } else {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val roll = atan2(-ax, sqrt((ay * ay + az * az).toDouble()).toFloat())
                val pitch = atan2(ay, sqrt((ax * ax + az * az).toDouble()).toFloat())
                if (!hasBaseline) {
                    baselinePitch = pitch
                    baselineRoll = roll
                    hasBaseline = true
                } else {
                    baselinePitch += (pitch - baselinePitch) * 0.003f
                    baselineRoll += (roll - baselineRoll) * 0.003f
                }
                rawX = ((roll - baselineRoll) / 0.20f).coerceIn(-1f, 1f)
                rawY = ((pitch - baselinePitch) / 0.20f).coerceIn(-1f, 1f)
            }

            val alpha = 0.22f
            val nx = (filteredX + (rawX - filteredX) * alpha).coerceIn(-1f, 1f)
            val ny = (filteredY + (rawY - filteredY) * alpha).coerceIn(-1f, 1f)
            val deadX = if (abs(nx) < DEADZONE) 0f else nx
            val deadY = if (abs(ny) < DEADZONE) 0f else ny
            filteredX = deadX
            filteredY = deadY

            val xChanged = shouldEmitTiltDelta(tiltXState.floatValue, deadX)
            val yChanged = shouldEmitTiltDelta(tiltYState.floatValue, deadY)
            if (xChanged) tiltXState.floatValue = deadX
            if (yChanged) tiltYState.floatValue = deadY
            if ((xChanged || yChanged) && _tiltFlow.subscriptionCount.value > 0) {
                _tiltFlow.value = TiltState(x = tiltXState.floatValue, y = tiltYState.floatValue)
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    internal fun shouldEmitTiltDelta(prevVal: Float, nextVal: Float): Boolean {
        return abs(nextVal - prevVal) >= EMIT_DELTA_THRESHOLD || (nextVal == 0f && prevVal != 0f)
    }

    /**
     * Pure JVM-testable low-pass smoothing + deadzone clamping for jitter-free liquid light tilt.
     */
    fun smoothTilt(
        prevX: Float,
        prevY: Float,
        rawX: Float,
        rawY: Float,
        alpha: Float = 0.16f
    ): TiltState {
        val clampedAlpha = alpha.coerceIn(0.01f, 1f)
        val nx = (prevX + (rawX.coerceIn(-1f, 1f) - prevX) * clampedAlpha).coerceIn(-1f, 1f)
        val ny = (prevY + (rawY.coerceIn(-1f, 1f) - prevY) * clampedAlpha).coerceIn(-1f, 1f)
        val deadX = if (abs(nx) < DEADZONE) 0f else nx
        val deadY = if (abs(ny) < DEADZONE) 0f else ny
        return TiltState(x = deadX, y = deadY)
    }

    @Synchronized
    fun start(context: Context) {
        if (isRegistered) return
        val sm = sensorManager ?: (context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
            ?.also { sensorManager = it } ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)?.also { isGyroCapable = true }
            ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.also { isGyroCapable = true }
            ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.also { isGyroCapable = false }
            ?: return
        activeSensor = sensor
        hasBaseline = false
        isRegistered = try {
            sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME, mainHandler)
        } catch (_: Throwable) {
            false
        }
    }

    @Synchronized
    fun stop() {
        if (!isRegistered) return
        isRegistered = false
        try {
            sensorManager?.unregisterListener(listener)
        } catch (_: Throwable) {
        }
        activeSensor = null
        hasBaseline = false
        baselinePitch = 0f
        baselineRoll = 0f
        filteredX = 0f
        filteredY = 0f
        tiltXState.floatValue = 0f
        tiltYState.floatValue = 0f
        if (_tiltFlow.value.x != 0f || _tiltFlow.value.y != 0f) {
            _tiltFlow.value = TiltState()
        }
    }
}
