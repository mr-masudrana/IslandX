package com.islandx.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.R
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.IslandActivity
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.ui.PixelEqualizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

object IslandHaptics {
    enum class Style { TICK, CLICK, CONFIRM, REJECT, HOLD_BLOOM }

    @Volatile
    private var cachedVibrator: Vibrator? = null

    @Volatile
    private var cachedHasAmplitudeControl: Boolean? = null

    @Volatile
    private var lastTickMs: Long = 0L

    @Suppress("DEPRECATION")
    private fun resolveVibrator(context: Context): Vibrator? {
        cachedVibrator?.let { return it }
        val app = context.applicationContext ?: context
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        cachedVibrator = v
        cachedHasAmplitudeControl = v?.hasAmplitudeControl() == true
        return v
    }

    fun trigger(context: Context, view: View?, enabled: Boolean, style: Style) {
        if (!enabled) return
        val now = SystemClock.uptimeMillis()
        if (style == Style.TICK && (now - lastTickMs) < 32L) return
        if (style == Style.TICK) lastTickMs = now

        val vib = resolveVibrator(context)
        if (vib != null && vib.hasVibrator()) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val hasAmp = cachedHasAmplitudeControl == true
                    val effect = if (style == Style.REJECT) {
                        val amps = if (hasAmp) intArrayOf(0, 80, 0, 62) else intArrayOf(0, VibrationEffect.DEFAULT_AMPLITUDE, 0, VibrationEffect.DEFAULT_AMPLITUDE)
                        VibrationEffect.createWaveform(longArrayOf(0L, 8L, 36L, 10L), amps, -1)
                    } else {
                        // Crisp Apple Taptic-style light linear motor pulses (7-15ms)
                        val ms = when (style) {
                            Style.TICK -> 7L
                            Style.CLICK -> 9L
                            Style.HOLD_BLOOM -> 12L
                            Style.CONFIRM -> 15L
                            Style.REJECT -> 8L
                        }
                        val amp = if (hasAmp) {
                            when (style) {
                                Style.TICK -> 48
                                Style.CLICK -> 68
                                Style.HOLD_BLOOM -> 86
                                Style.CONFIRM -> 96
                                Style.REJECT -> 72
                            }
                        } else {
                            VibrationEffect.DEFAULT_AMPLITUDE
                        }
                        VibrationEffect.createOneShot(ms, amp)
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val attrs = VibrationAttributes.Builder()
                            .setUsage(VibrationAttributes.USAGE_ACCESSIBILITY)
                            .build()
                        vib.vibrate(effect, attrs)
                    } else {
                        @Suppress("DEPRECATION")
                        vib.vibrate(effect)
                    }
                    return
                }
            } catch (_: Throwable) {
            }
        }

        val fallbackConst = when (style) {
            Style.TICK -> HapticFeedbackConstants.CLOCK_TICK
            Style.CLICK -> HapticFeedbackConstants.KEYBOARD_TAP
            Style.CONFIRM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
            Style.HOLD_BLOOM -> HapticFeedbackConstants.LONG_PRESS
            Style.REJECT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        }
        try {
            view?.performHapticFeedback(fallbackConst)
        } catch (_: Exception) {
        }
    }

    fun styleFromAndroidConstant(constant: Int): Style {
        val isConfirm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            constant == HapticFeedbackConstants.CONFIRM
        val isReject = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            constant == HapticFeedbackConstants.REJECT
        return when {
            constant == HapticFeedbackConstants.CLOCK_TICK -> Style.TICK
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                constant == HapticFeedbackConstants.SEGMENT_FREQUENT_TICK -> Style.TICK
            isConfirm -> Style.CONFIRM
            constant == HapticFeedbackConstants.LONG_PRESS -> Style.HOLD_BLOOM
            isReject -> Style.REJECT
            else -> Style.CLICK
        }
    }
}

fun performIslandHaptic(view: View, enabled: Boolean, constant: Int) {
    IslandHaptics.trigger(
        context = view.context,
        view = view,
        enabled = enabled,
        style = IslandHaptics.styleFromAndroidConstant(constant)
    )
}

fun performTickHaptic(view: View, enabled: Boolean) {
    IslandHaptics.trigger(
        context = view.context,
        view = view,
        enabled = enabled,
        style = IslandHaptics.Style.TICK
    )
}

fun launchActivityApp(context: Context, activity: IslandActivity) {
    val pi = activity.content.callPayload?.contentIntent
        ?: activity.content.notificationPayload?.contentIntent
        ?: activity.content.livePayload?.contentIntent
        ?: activity.content.mediaPayload?.sessionActivity
        ?: activity.content.contentIntent
    val pkg = activity.content.packageName.ifBlank { activity.content.appName }
    AppLaunchHelper.launchApp(context, pi, pkg)
}

@Composable
fun rememberSafeImageBitmap(bitmap: Bitmap?): ImageBitmap? {
    val cached = remember(bitmap) {
        bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }
    return if (bitmap != null && !bitmap.isRecycled) cached else null
}

/**
 * Apple-style smooth vertical capsule audio waveform bars driven by a single InfiniteTransition phase.
 * Used for active voice calls, recording pills, and compact/expanded media telemetry.
 */
@Composable
fun AudioWaveformBars(
    isActive: Boolean,
    animate: Boolean,
    primaryColor: Color,
    secondaryColor: Color = primaryColor,
    barCount: Int = 6,
    modifier: Modifier = Modifier.size(width = 22.dp, height = 14.dp)
) {
    val phase = if (isActive && animate) {
        val transition = rememberInfiniteTransition(label = "audioWave")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wavePhase"
        )
        p
    } else {
        -1f
    }

    Canvas(modifier = modifier) {
        val count = barCount.coerceAtLeast(3)
        val gap = (size.width / (count * 2.2f)).coerceIn(1.2.dp.toPx(), 2.5.dp.toPx())
        val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1.4.dp.toPx())
        val corner = CornerRadius(barW / 2f)

        for (i in 0 until count) {
            val amp = if (phase < 0f) {
                0.22f
            } else {
                val centerBias = 1f - (abs(i - (count - 1) / 2f) / (count / 1.4f)) * 0.35f
                val s = abs(sin(phase * (1f + (i % 2) * 0.5f) + i * 0.92f))
                (0.24f + s * 0.76f * centerBias).coerceIn(0.20f, 1f)
            }
            val barH = (size.height * amp).coerceAtLeast(barW * 1.4f)
            val x = i * (barW + gap)
            val y = (size.height - barH) / 2f
            val color = when {
                i % 3 == 1 && secondaryColor != primaryColor -> secondaryColor
                else -> primaryColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barW, barH),
                cornerRadius = corner
            )
        }
    }
}

/**
 * Circular progress/battery ring indicator matching iOS Dynamic Island accessory/battery capsules.
 */
@Composable
fun RingProgressIndicator(
    progress: Float,
    ringColor: Color,
    trackColor: Color = Color.White.copy(alpha = 0.16f),
    strokeWidth: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val ringStroke = remember(strokeWidth, density) {
        Stroke(width = strokeWidth.value * density, cap = StrokeCap.Round)
    }
    Canvas(modifier = modifier) {
        val strokePx = ringStroke.width
        val diameter = (minOf(size.width, size.height) - strokePx).coerceAtLeast(1f)
        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = Size(diameter, diameter)
        drawArc(
            color = trackColor,
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = ringStroke
        )
        val sweep = (progress.coerceIn(0f, 1f) * 360f)
        if (sweep > 0f) {
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = ringStroke
            )
        }
    }
}

@Composable
fun ChipButton(
    label: String,
    accent: Color,
    highlighted: Boolean,
    leadingIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 620f),
        label = "chipPressScale"
    )
    Row(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(30.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (highlighted) accent.copy(alpha = 0.22f) else Color(0xFF1A1A20)
            )
            .border(
                width = 0.75.dp,
                color = if (highlighted) accent.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label,
            color = if (highlighted) Color.White else Color(0xFFE4E4EA),
            fontSize = 12.sp,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun MediaProgressScrubber(
    progress: Float,
    canSeek: Boolean,
    accentColor: Color,
    onSeekChange: (Float) -> Unit,
    onSeekFinished: () -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = false
) {
    val view = LocalView.current
    var dragging by remember { mutableStateOf(false) }
    var lastDetentBucket by remember { mutableStateOf(-1) }
    val thumbRadiusDp by animateDpAsState(
        targetValue = if (dragging) 5.5.dp else if (canSeek) 3.5.dp else 0.dp,
        animationSpec = tween(110),
        label = "thumbR"
    )
    val trackHeightDp by animateDpAsState(
        targetValue = if (dragging) 5.dp else 3.dp,
        animationSpec = tween(110),
        label = "trackH"
    )

    Canvas(
        modifier = modifier
            .then(
                if (canSeek) {
                    Modifier
                        .pointerInput(hapticsEnabled) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                performTickHaptic(view, hapticsEnabled)
                                onSeekChange(frac)
                                onSeekFinished()
                            }
                        }
                        .pointerInput(hapticsEnabled) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragging = true
                                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    lastDetentBucket = (frac * 20f).toInt()
                                    performTickHaptic(view, hapticsEnabled)
                                    onSeekChange(frac)
                                },
                                onDragEnd = {
                                    dragging = false
                                    lastDetentBucket = -1
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                    onSeekFinished()
                                },
                                onDragCancel = {
                                    dragging = false
                                    lastDetentBucket = -1
                                },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val bucket = (frac * 20f).toInt()
                                    if (bucket != lastDetentBucket) {
                                        lastDetentBucket = bucket
                                        performTickHaptic(view, hapticsEnabled)
                                    }
                                    onSeekChange(frac)
                                }
                            )
                        }
                } else {
                    Modifier
                }
            )
    ) {
        val h = trackHeightDp.toPx()
        val y = (size.height - h) / 2f
        val r = CornerRadius(h / 2f)
        val clamped = progress.coerceIn(0f, 1f)
        val activeW = size.width * clamped

        drawRoundRect(
            color = Color.White.copy(alpha = 0.16f),
            topLeft = Offset(0f, y),
            size = Size(size.width, h),
            cornerRadius = r
        )
        if (activeW > 0f) {
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(0f, y),
                size = Size(activeW, h),
                cornerRadius = r
            )
        }
        val tR = thumbRadiusDp.toPx()
        if (tR > 0f) {
            drawCircle(
                color = Color.White,
                radius = tR,
                center = Offset(activeW.coerceIn(tR, (size.width - tR).coerceAtLeast(tR)), size.height / 2f)
            )
        }
    }
}

@Composable
fun DetachedMinimalBubble(
    activity: IslandActivity,
    isScreenOn: Boolean,
    onClick: () -> Unit
) {
    val targetAccent = activity.content.accentColorArgb?.let { Color(it) } ?: when (activity.kind) {
        ActivityKind.CALL -> Color(0xFF30D158)
        ActivityKind.MEDIA -> Color(0xFFFF375F)
        ActivityKind.TIMER -> Color(0xFFFF9F0A)
        ActivityKind.LIVE_ACTIVITY -> Color(0xFF0A84FF)
        ActivityKind.CHARGING -> Color(0xFF30D158)
        ActivityKind.SYSTEM_EVENT -> Color(0xFF30D158)
        else -> Color(0xFF0A84FF)
    }
    val accent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "detachedAccent"
    )

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black)
            .border(0.85.dp, accent.copy(alpha = 0.44f), CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = activity,
            contentKey = { it.id },
            transitionSpec = {
                (fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.74f, stiffness = 480f))) togetherWith
                    (fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                        scaleOut(targetScale = 0.72f, animationSpec = tween(115, easing = FastOutLinearInEasing)))
            },
            label = "detachedIconMorph"
        ) { targetAct ->
            val art = targetAct.content.callPayload?.callerAvatar
                ?: targetAct.content.mediaPayload?.albumArt
                ?: targetAct.content.livePayload?.iconBitmap
                ?: targetAct.content.notificationPayload?.appIcon
            val artImage = rememberSafeImageBitmap(art)
            when {
                artImage != null -> Image(
                    bitmap = artImage,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                )
                targetAct.kind == ActivityKind.CALL -> Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = null,
                    tint = Color(0xFF30D158),
                    modifier = Modifier.size(16.dp)
                )
                targetAct.kind == ActivityKind.MEDIA -> PixelEqualizer(
                    isPlaying = targetAct.content.isPlaying,
                    animate = isScreenOn,
                    accentColor = accent,
                    modifier = Modifier.size(14.dp, 12.dp)
                )
                activity.kind == ActivityKind.CHARGING -> Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = Color(0xFF30D158),
                    modifier = Modifier.size(16.dp)
                )
                activity.kind == ActivityKind.SYSTEM_EVENT -> when (activity.id) {
                    "system_usb_debug" -> Icon(
                        imageVector = Icons.Rounded.Usb,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                    "system_torch" -> Icon(
                        imageVector = Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = Color(0xFFFFD60A),
                        modifier = Modifier.size(15.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = Color(0xFF30D158),
                        modifier = Modifier.size(16.dp)
                    )
                }
                activity.kind == ActivityKind.TIMER -> Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = Color(0xFFFF9F0A),
                    modifier = Modifier.size(15.dp)
                )
                activity.kind == ActivityKind.LIVE_ACTIVITY -> Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                else -> Icon(
                    painter = painterResource(id = R.drawable.ic_ios_notification),
                    contentDescription = null,
                    tint = Color.Unspecified,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private const val GLOW_MODE_BACKDROP_AGSL = """
uniform float2 uResolution;
uniform float2 uFinger;
uniform float2 uTrail;
uniform float2 uTilt;
uniform float uTime;
uniform float uPress;
uniform float uPulse;
uniform float3 uColorA;
uniform float3 uColorB;
uniform float uIntensity;
uniform float uAlpha;

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;

    float2 fNorm = uFinger / res;
    float2 tNorm = uTrail / res;

    // Gentle silk motion anchored along bottom floor + real-time Gyro liquid slosh
    float waveDrift = sin(uv.x * 3.2 - uTime * 1.0 + cos(uv.x * 2.0 + uTime * 1.0) * 0.65) * 0.036;
    float tiltSlope = uTilt.x * 0.28;
    float diagSweep = (uv.x - 0.50) * (-0.06 + tiltSlope);

    // Focused horizontal plasma column tracking finger / hover position
    float distFingerX = abs(uv.x - fNorm.x) * aspect;
    float distTrailX = abs(uv.x - tNorm.x) * aspect;
    float fingerColumn = exp(-(distFingerX * distFingerX) * 3.1);
    float trailColumn = exp(-(distTrailX * distTrailX) * 1.9);

    float crestY = clamp(0.84 + diagSweep + waveDrift - uTilt.y * 0.14 - fingerColumn * (0.04 + 0.15 * uPress), 0.36, 0.96);

    float glowField = smoothstep(crestY - 0.25, crestY + 0.12, uv.y);
    float bottomCore = smoothstep(0.80, 1.00, uv.y);

    float idleSpotX = clamp(0.56 + uTilt.x * 0.44 + 0.12 * sin(uTime * 1.0), 0.06, 0.94);
    float spotFocusX = mix(idleSpotX, fNorm.x, uPress);
    float spotDist = length(float2((uv.x - spotFocusX) * aspect * 0.78, (uv.y - 0.97) * 2.05));
    float hotBloom = exp(-(spotDist * spotDist) * 2.15) * (0.95 + 0.62 * uPress);

    float dxF = (uv.x - fNorm.x) * aspect;
    float dyF = (uv.y - max(fNorm.y, 0.56));
    float radialF = length(float2(dxF, dyF));
    float shockwave = exp(-abs(radialF - uPulse * 1.18) * 24.0) * (1.0 - uPulse) * 0.44 * uPress;

    float3 cVoid = float3(0.004, 0.005, 0.010);
    float3 cWhite = float3(0.955, 0.978, 1.000);
    float mixT = clamp(smoothstep(0.10, 0.90, uv.x + uTilt.x * 0.32 + (fNorm.x - 0.5) * 0.22), 0.0, 1.0);
    float3 auraCol = mix(uColorA, uColorB, mixT);

    float3 hdr = cVoid;
    hdr += auraCol * (glowField * (0.52 + 0.44 * fingerColumn * uPress + 0.24 * trailColumn * uPress) * uIntensity);
    hdr += mix(uColorB, cWhite, clamp(bottomCore * (0.14 + 0.58 * uPress), 0.0, 0.72)) * (hotBloom * 0.78 * uIntensity);
    hdr += mix(uColorB, cWhite, uPress * 0.75) * (smoothstep(0.92, 1.00, uv.y) * (0.08 + 0.42 * fingerColumn * uPress) * uIntensity);
    hdr += mix(uColorA, cWhite, 0.40) * shockwave * uIntensity;

    // Physical liquid-glass edge refraction catching Gyro tilt angle
    float2 edgeDist = min(uv, 1.0 - uv) * float2(aspect, 1.0);
    float minEdge = min(edgeDist.x, edgeDist.y);
    float2 centered = uv - float2(0.5, 0.5);
    float rimGyroBias = clamp(0.55 + dot(normalize(centered + float2(0.0001, 0.0001)), uTilt) * 0.95, 0.12, 1.85);
    float rimMask = exp(-minEdge * 42.0) * smoothstep(0.22, 0.98, uv.y) * rimGyroBias;
    hdr += mix(uColorA, uColorB, bottomCore * 0.65) * (rimMask * 0.42 * uIntensity);

    float3 ldr = hdr / (float3(1.0) + hdr * 0.28);
    float ign = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
    float grain = (ign - 0.5) * (0.004 + glowField * 0.014);
    ldr = clamp(ldr + grain, float3(0.0), float3(1.0));

    return half4(half3(ldr * uAlpha), half(uAlpha));
}
"""

/**
 * Shared 120Hz Glow Mode AGSL surface driven simultaneously by live Gyroscope tilt and Finger interaction.
 */
@Composable
fun GlowModeBackdrop(
    primaryColor: Color,
    secondaryColor: Color,
    isScreenOn: Boolean,
    animate: Boolean = isScreenOn,
    intensity: Float = 0.78f,
    tiltXProvider: () -> Float = { 0f },
    tiltYProvider: () -> Float = { 0f },
    fingerNormProvider: () -> androidx.compose.ui.geometry.Offset? = { null },
    alphaProvider: () -> Float = { 1f },
    primaryColorProvider: (() -> Color)? = null,
    secondaryColorProvider: (() -> Color)? = null,
    modifier: Modifier = Modifier
) {
    val activeFinger = fingerNormProvider()
    val targetX = activeFinger?.x?.coerceIn(0.04f, 0.96f) ?: 0.74f
    val targetY = activeFinger?.y?.coerceIn(0.10f, 0.96f) ?: 0.88f

    val fingerSpec = remember(isScreenOn) {
        if (isScreenOn) spring<Float>(dampingRatio = 0.78f, stiffness = 860f) else snap()
    }
    val trailSpec = remember(isScreenOn) {
        if (isScreenOn) spring<Float>(dampingRatio = 0.70f, stiffness = 140f) else snap()
    }
    val pressSpec = remember(isScreenOn) {
        if (isScreenOn) spring<Float>(dampingRatio = 0.74f, stiffness = 360f) else snap()
    }
    val fingerXState = animateFloatAsState(
        targetValue = targetX,
        animationSpec = fingerSpec,
        label = "glowFingerX"
    )
    val fingerYState = animateFloatAsState(
        targetValue = targetY,
        animationSpec = fingerSpec,
        label = "glowFingerY"
    )
    val trailXState = animateFloatAsState(
        targetValue = targetX,
        animationSpec = trailSpec,
        label = "glowTrailX"
    )
    val trailYState = animateFloatAsState(
        targetValue = targetY,
        animationSpec = trailSpec,
        label = "glowTrailY"
    )
    val pressState = animateFloatAsState(
        targetValue = if (activeFinger != null) 1f else 0f,
        animationSpec = pressSpec,
        label = "glowPress"
    )
    val pulseAnim = remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(activeFinger != null, isScreenOn) {
        if (activeFinger != null && isScreenOn) {
            pulseAnim.snapTo(0.04f)
            pulseAnim.animateTo(1f, animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing))
        } else {
            pulseAnim.snapTo(1f)
        }
    }

    val phaseState = if (isScreenOn && animate) {
        val infinite = rememberInfiniteTransition(label = "sharedGlowLoop")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * kotlin.math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "sharedGlowPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val agslResources = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val shader = RuntimeShader(GLOW_MODE_BACKDROP_AGSL)
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    this.shader = shader
                }
                Pair(shader, paint)
            } catch (t: Throwable) {
                android.util.Log.w("DynamicIslandAGSL", "Shared GlowMode shader fallback", t)
                null
            }
        } else {
            null
        }
    }

    val fallbackBrush = remember(primaryColor, secondaryColor, intensity) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            0.0f to Color(0xFF010104),
            0.58f to Color(0xFF03040B),
            0.84f to primaryColor.copy(alpha = (0.28f * intensity).coerceIn(0f, 1f)),
            1.0f to secondaryColor.copy(alpha = (0.45f * intensity).coerceIn(0f, 1f))
        )
    }

    Canvas(modifier = modifier) {
        val alpha = alphaProvider().coerceIn(0f, 1f)
        if (alpha <= 0.01f) return@Canvas
        val effPrimary = primaryColorProvider?.invoke() ?: primaryColor
        val effSecondary = secondaryColorProvider?.invoke() ?: secondaryColor
        var drewHwShader = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslResources != null) {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                if (nc.isHardwareAccelerated) {
                    val (shader, nativePaint) = agslResources
                    val tx = tiltXProvider().coerceIn(-1f, 1f)
                    val ty = tiltYProvider().coerceIn(-1f, 1f)
                    shader.setFloatUniform("uResolution", size.width, size.height)
                    shader.setFloatUniform("uFinger", fingerXState.value * size.width, fingerYState.value * size.height)
                    shader.setFloatUniform("uTrail", trailXState.value * size.width, trailYState.value * size.height)
                    shader.setFloatUniform("uTilt", tx, ty)
                    shader.setFloatUniform("uTime", phaseState.value)
                    shader.setFloatUniform("uPress", pressState.value)
                    shader.setFloatUniform("uPulse", pulseAnim.value)
                    shader.setFloatUniform("uColorA", effPrimary.red, effPrimary.green, effPrimary.blue)
                    shader.setFloatUniform("uColorB", effSecondary.red, effSecondary.green, effSecondary.blue)
                    shader.setFloatUniform("uIntensity", intensity.coerceIn(0f, 1.4f))
                    shader.setFloatUniform("uAlpha", alpha)
                    nc.drawRect(0f, 0f, size.width, size.height, nativePaint)
                    drewHwShader = true
                }
            }
        }
        if (!drewHwShader) {
            drawRect(brush = fallbackBrush, alpha = alpha)
        }
    }
}

/**
 * Interactive carousel pagination dots shown when multiple live islands are active simultaneously.
 */
@Composable
fun IslandCarouselDots(
    totalCount: Int,
    activeIndex: Int,
    accentColor: Color,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (totalCount <= 1) return
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until totalCount) {
            val isActive = i == activeIndex
            val w by animateDpAsState(
                targetValue = if (isActive) 14.dp else 5.dp,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 540f),
                label = "carouselDotW"
            )
            val dotColor by animateColorAsState(
                targetValue = if (isActive) accentColor else Color.White.copy(alpha = 0.28f),
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "carouselDotColor"
            )
            Box(
                modifier = Modifier
                    .height(4.dp)
                    .width(w)
                    .clip(CircleShape)
                    .background(dotColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelectIndex(i) }
            )
        }
    }
}
