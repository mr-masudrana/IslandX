package com.islandx.app.ui.cards

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.RuntimeShader
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PhoneForwarded
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.engine.CallState
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.QuickDialState
import com.islandx.app.feature.calls.CallActivityExtractor
import com.islandx.app.feature.calls.CallAudioHelper
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import com.islandx.app.feature.common.AppLaunchHelper
import com.islandx.app.ui.CutoutSplitRow
import com.islandx.app.ui.components.AudioWaveformBars
import com.islandx.app.ui.components.performIslandHaptic
import com.islandx.app.ui.components.rememberSafeImageBitmap
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val AppleCallGreen = Color(0xFF30D158)
private val AppleCallAmber = Color(0xFFFFD60A)
private val AppleCallRed = Color(0xFFFF3B30)

// Zero-allocation Glow Mode AGSL shader & fallback palette (deep AMOLED pitch black + sapphire indigo / violet / ice-white bottom bloom)
private val GALAXY_BASE_COLORS = listOf(Color(0xFF010104), Color(0xFF020208), Color(0xFF090B2A))
private val GALAXY_FINGER_COLORS = listOf(
    Color(0xD6FFFFFF),
    Color(0xBA4B2BFF),
    Color(0x701638FF),
    Color.Transparent
)
private val GALAXY_TRAIL_COLORS = listOf(
    Color(0x663B1EFF),
    Color(0x40184BFF),
    Color.Transparent
)
private val GALAXY_HALO_SWEEP = listOf(
    Color(0xFFF8FAFC),
    Color(0xFF7DD3FC),
    Color(0xFF4F46E5),
    Color(0xFF7C3AED),
    Color(0xFF38BDF8),
    Color(0xFFF8FAFC)
)

private const val GALAXY_LIQUID_AGSL = """
uniform float2 uResolution;
uniform float2 uFinger;
uniform float2 uTrail;
uniform float2 uTilt;
uniform float uTime;
uniform float uPulse;
uniform float uPress;
uniform float uAlpha;

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;

    float2 fNorm = uFinger / res;
    float2 tNorm = uTrail / res;

    // Gentle silk motion anchored along bottom floor + real-time Gyro liquid slosh
    float waveDrift = sin(uv.x * 3.4 - uTime * 1.0 + cos(uv.x * 2.1 + uTime * 1.0) * 0.7) * 0.042;
    float diagSweep = (uv.x - 0.50) * (-0.07 + uTilt.x * 0.28);

    // Focused horizontal attraction column under live finger / hovered contact X
    float distFingerX = abs(uv.x - fNorm.x) * aspect;
    float distTrailX = abs(uv.x - tNorm.x) * aspect;
    float fingerColumn = exp(-(distFingerX * distFingerX) * 3.2);
    float trailColumn = exp(-(distTrailX * distTrailX) * 2.0);

    float crestY = clamp(0.83 + diagSweep + waveDrift - uTilt.y * 0.14 - fingerColumn * (0.05 + 0.15 * uPress), 0.36, 0.96);

    // Top half stays pure obsidian black; glow smoothly pools along lower edge
    float glowField = smoothstep(crestY - 0.25, crestY + 0.12, uv.y);
    float bottomCore = smoothstep(0.80, 1.00, uv.y);
    float leftIceEdge = exp(-pow(max(abs(uv.x - 0.10) * aspect, 0.0001), 2.0) * 2.8) * smoothstep(0.64, 1.00, uv.y);

    // Hotspot tracks finger X smoothly when dragging/touching, or sloshes cleanly with Gyro tilt when idle
    float idleSpotX = clamp(0.58 + uTilt.x * 0.44 + 0.10 * sin(uTime * 1.0), 0.06, 0.94);
    float spotFocusX = mix(idleSpotX, fNorm.x, uPress);
    float spotDist = length(float2((uv.x - spotFocusX) * aspect * 0.80, (uv.y - 0.96) * 2.05));
    float hotBloom = exp(-(spotDist * spotDist) * 2.2) * (0.95 + 0.65 * uPress);

    float dxF = (uv.x - fNorm.x) * aspect;
    float dyF = (uv.y - max(fNorm.y, 0.58));
    float radialF = length(float2(dxF, dyF));
    float shockwave = exp(-abs(radialF - uPulse * 1.15) * 26.0) * (1.0 - uPulse) * 0.40;

    // Glow Mode Palette: Deep Pure Black -> Sapphire Indigo -> Electric Violet -> Ice-Blue -> Frosted White
    float3 cVoid     = float3(0.004, 0.005, 0.011);
    float3 cSapphire = float3(0.085, 0.145, 0.900);
    float3 cViolet   = float3(0.340, 0.140, 0.960);
    float3 cIceCyan  = float3(0.360, 0.750, 1.000);
    float3 cIceWhite = float3(0.960, 0.980, 1.000);

    float indigoMix = clamp(smoothstep(0.12, 0.90, uv.x + uTilt.x * 0.30 + (fNorm.x - 0.5) * 0.24), 0.0, 1.0);
    float3 auraCol = mix(cSapphire, cViolet, indigoMix);
    auraCol = mix(auraCol, cIceCyan, clamp(leftIceEdge * 0.70, 0.0, 0.70));

    float3 hdr = cVoid;
    hdr += auraCol * (glowField * (0.56 + 0.50 * fingerColumn + 0.24 * trailColumn));
    hdr += cIceCyan * (leftIceEdge * 0.44);
    hdr += mix(cViolet, cIceWhite, clamp(bottomCore * 1.15, 0.0, 1.0)) * (hotBloom * 1.22);
    hdr += cIceWhite * (smoothstep(0.93, 1.00, uv.y) * (0.24 + 0.52 * fingerColumn));
    hdr += mix(cIceCyan, cViolet, 0.5) * (shockwave * (0.42 + 0.58 * glowField));

    // Specular edge refraction modulated cleanly by Gyro orientation
    float2 edgeDist = min(uv, 1.0 - uv) * float2(aspect, 1.0);
    float minEdge = min(edgeDist.x, edgeDist.y);
    float2 centered = uv - float2(0.5, 0.5);
    float rimGyroBias = clamp(0.55 + dot(normalize(centered + float2(0.0001, 0.0001)), uTilt) * 0.95, 0.12, 1.85);
    float rimMask = exp(-minEdge * 42.0) * smoothstep(0.24, 0.96, uv.y) * rimGyroBias;
    hdr += mix(cSapphire, cIceWhite, bottomCore) * (rimMask * 0.48);

    // Filmic soft-shoulder tone map preserves crisp blacks + diffused ice-white highlights
    float3 ldr = hdr / (float3(1.0) + hdr * 0.28);

    // Frosted matte film grain over luminous region (prevents 8-bit OLED banding cleanly)
    float ign = fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
    float grainAmt = 0.004 + glowField * 0.015;
    float grain = (ign - 0.5) * grainAmt;
    ldr = clamp(ldr + grain, float3(0.0), float3(1.0));

    return half4(half3(ldr * uAlpha), half(uAlpha));
}
"""

@Composable
private fun rememberCallTimerText(
    startedAtMs: Long,
    state: CallState,
    statusLabel: String,
    isScreenOn: Boolean
): String {
    var nowMs by remember(startedAtMs, state) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMs, state, isScreenOn) {
        if (state == CallState.ONGOING && isScreenOn) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(500L)
            }
        }
    }
    return when (state) {
        CallState.ONGOING -> CallActivityExtractor.formatCallDurationMs((nowMs - startedAtMs).coerceAtLeast(0L))
        CallState.DIALING -> statusLabel.ifBlank { "Calling" }
        CallState.INCOMING -> "Ring"
        CallState.ENDED -> statusLabel.ifBlank { "Ended" }
    }
}

/**
 * Traveling sonar/ringing wave strictly for RINGING / DIALING states so unanswered calls
 * look clearly distinct from active answered voice speech bars.
 */
@Composable
private fun RingingRadarWave(
    animate: Boolean,
    color: Color,
    dotCount: Int = 3,
    modifier: Modifier = Modifier.size(width = 20.dp, height = 12.dp)
) {
    val phase = if (animate) {
        rememberInfiniteTransition(label = "ringingRadar").animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ringingRadarPhase"
        ).value
    } else {
        0.5f
    }

    Canvas(modifier = modifier) {
        val count = dotCount.coerceAtLeast(3)
        val spacing = size.width / (count + 0.4f)
        val maxR = (minOf(size.height * 0.28f, spacing * 0.34f)).coerceAtLeast(2.dp.toPx())
        val cy = size.height * 0.5f
        for (i in 0 until count) {
            val offsetPhase = (phase - i * 0.22f + 1f) % 1f
            val wave = kotlin.math.sin(offsetPhase * PI).toFloat().coerceIn(0f, 1f)
            val r = maxR * (0.48f + 0.58f * wave)
            val cx = (i + 0.7f) * spacing
            drawCircle(
                color = color.copy(alpha = 0.28f + 0.72f * wave),
                radius = r,
                center = Offset(cx, cy)
            )
        }
    }
}

/**
 * Apple Row 2: Tight compact call wings — green timer (or amber Calling / red Call Ended) left, waveform right.
 */
@Composable
fun CallDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float,
    isScreenOn: Boolean
) {
    val call = activity.content.callPayload
    val callState = call?.callState ?: CallState.ONGOING
    val startedAtMs = call?.startedAtMs ?: activity.timestamp
    val statusText = rememberCallTimerText(
        startedAtMs = startedAtMs,
        state = callState,
        statusLabel = call?.statusLabel.orEmpty(),
        isScreenOn = isScreenOn
    )
    val isVideo = call?.isVideoCall == true
    val isRingingOrDialing = callState == CallState.DIALING || callState == CallState.INCOMING
    val isDialing = callState == CallState.DIALING
    val isEnded = callState == CallState.ENDED
    val primaryTint = when {
        isEnded -> Color(0xFFFF453A)
        isDialing -> AppleCallAmber
        else -> AppleCallGreen
    }

    val hangupDrop = remember(activity.id, isEnded) { Animatable(if (isEnded) 0f else 1f) }
    LaunchedEffect(activity.id, isEnded) {
        if (isEnded) {
            hangupDrop.snapTo(0f)
            hangupDrop.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.50f, stiffness = 430f)
            )
        }
    }

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = if (isEnded) 9.dp else 7.dp,
        extraClearPaddingDp = 0f,
        leftContent = {
            if (isEnded) {
                val p = hangupDrop.value.coerceIn(0f, 1.3f)
                val settle = (1f - p).coerceIn(0f, 1f)
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            rotationZ = settle * 26f
                            translationY = settle * 3.5f * density
                            val s = 1.18f - 0.18f * p.coerceIn(0f, 1f)
                            scaleX = s
                            scaleY = s
                        }
                        .clip(CircleShape)
                        .background(Color(0x28FF453A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "Call Ended",
                        tint = primaryTint,
                        modifier = Modifier.size(11.5.dp)
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            isVideo -> Icons.Rounded.Videocam
                            isDialing -> Icons.AutoMirrored.Rounded.PhoneForwarded
                            else -> Icons.Rounded.Call
                        },
                        contentDescription = null,
                        tint = primaryTint,
                        modifier = Modifier.size(11.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = statusText,
                        color = primaryTint,
                        fontSize = if (isDialing) 10.sp else 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = if (isDialing) (-0.2).sp else 0.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        rightContent = {
            if (isEnded) {
                Text(
                    text = "Ended",
                    color = primaryTint,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp,
                    modifier = Modifier.graphicsLayer {
                        val p = hangupDrop.value.coerceIn(0f, 1f)
                        alpha = 0.55f + 0.45f * p
                        translationX = (1f - p) * 4f * density
                    },
                    maxLines = 1
                )
            } else {
                AnimatedContent(
                    targetState = isRingingOrDialing,
                    transitionSpec = {
                        (fadeIn(tween(160)) + scaleIn(initialScale = 0.8f, animationSpec = spring(0.75f, 520f))) togetherWith
                            (fadeOut(tween(110, easing = FastOutLinearInEasing)) + scaleOut(targetScale = 0.8f))
                    },
                    label = "callWaveModeMorph"
                ) { ringing ->
                    if (ringing) {
                        RingingRadarWave(
                            animate = isScreenOn,
                            color = primaryTint,
                            dotCount = 3,
                            modifier = Modifier.size(width = 18.dp, height = 12.dp)
                        )
                    } else {
                        AudioWaveformBars(
                            isActive = true,
                            animate = isScreenOn,
                            primaryColor = AppleCallGreen,
                            secondaryColor = AppleCallAmber,
                            barCount = 4,
                            modifier = Modifier.size(width = 16.dp, height = 12.dp)
                        )
                    }
                }
            }
        }
    )
}

/**
 * Apple Row 6: Sleek 72dp concentric pill banner for incoming WhatsApp & Cellular calls.
 * Note: Concentric 14dp padding around 44dp circular avatar/buttons matches the 36dp outer pill radius (36 - 14 = 22dp).
 */
@Composable
fun IncomingCallBannerContent(
    activity: IslandActivity,
    hapticsEnabled: Boolean,
    onCollapse: () -> Unit,
    onDismiss: (String) -> Unit,
    onSimulateAccept: (IslandActivity) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val call = activity.content.callPayload
    val callerName = call?.callerName ?: activity.content.title.ifBlank { "Incoming Call" }
    val callLabel = call?.callLabel ?: activity.content.subtitle.ifBlank { "mobile" }
    val isVideo = call?.isVideoCall == true
    val isWhatsApp = (call?.packageName ?: activity.content.packageName).contains("whatsapp", ignoreCase = true)
    val avatarBitmap = rememberSafeImageBitmap(call?.callerAvatar)

    val openIncomingApp = {
        val pi = call?.contentIntent ?: activity.content.contentIntent
        if (pi != null || activity.content.packageName.isNotBlank()) {
            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
            AppLaunchHelper.launchApp(context, pi, activity.content.packageName)
            onCollapse()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { openIncomingApp() },
            verticalAlignment = Alignment.CenterVertically
        ) {
        // Left concentric circular caller avatar
        Box(modifier = Modifier.size(44.dp)) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap,
                    contentDescription = callerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                )
            } else {
                val initials = remember(callerName) {
                    callerName.trim()
                        .split(Regex("\\s+"))
                        .filter { it.isNotEmpty() }
                        .take(2)
                        .joinToString("") { it.first().uppercase() }
                        .ifEmpty { "?" }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = if (isWhatsApp) {
                                    listOf(Color(0xFF1A2D22), Color(0xFF101914))
                                } else {
                                    listOf(Color(0xFF26262C), Color(0xFF18181D))
                                }
                            )
                        )
                        .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (isWhatsApp) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF25D366))
                        .border(1.4.dp, Color.Black, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(8.5.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(11.dp))

        // Caller origin + bold name
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = callLabel,
                color = if (isWhatsApp) Color(0xFF4ADE80) else Color(0xFF8E8E93),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = callerName,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        }

        Spacer(Modifier.width(10.dp))

        // Decline button (#FF3B30 concentric 44dp circle)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(AppleCallRed)
                .clickable {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.REJECT)
                    val declinePi = call?.declineIntent ?: call?.hangupIntent
                    if (declinePi != null) {
                        AppLaunchHelper.sendActionPendingIntent(context, declinePi)
                        onCollapse()
                    } else {
                        onDismiss(activity.id)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.CallEnd,
                contentDescription = "Decline call",
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }

        Spacer(Modifier.width(10.dp))

        // Accept button (#30D158 concentric 44dp circle)
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(AppleCallGreen)
                .clickable {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                    val answerPi = call?.answerIntent
                    if (answerPi != null) {
                        AppLaunchHelper.sendActionPendingIntent(context, answerPi)
                        onCollapse()
                    } else if (activity.id.startsWith("call_debug")) {
                        onSimulateAccept(activity)
                    } else {
                        val contentPi = call?.contentIntent ?: activity.content.contentIntent
                        AppLaunchHelper.launchApp(context, contentPi, activity.content.packageName)
                        onCollapse()
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                contentDescription = "Answer call",
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

/**
 * Expanded controls when user taps an active ongoing/outgoing call pill (Speaker, Mute, Open, End).
 */
@Composable
fun OngoingCallDropdownContent(
    activity: IslandActivity,
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    hapticsEnabled: Boolean,
    isScreenOn: Boolean,
    onCollapse: () -> Unit,
    onDismiss: (String) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val call = activity.content.callPayload
    val callerName = call?.callerName ?: activity.content.title.ifBlank { "Ongoing Call" }
    val appLabel = call?.callLabel ?: activity.content.appName.ifBlank { "Call" }
    val callState = call?.callState ?: CallState.ONGOING
    val startedAtMs = call?.startedAtMs ?: activity.timestamp
    val isDialing = callState == CallState.DIALING
    val isRingingOrDialing = isDialing || callState == CallState.INCOMING
    val statusText = rememberCallTimerText(
        startedAtMs = startedAtMs,
        state = callState,
        statusLabel = call?.statusLabel.orEmpty(),
        isScreenOn = isScreenOn
    )
    val avatarBitmap = rememberSafeImageBitmap(call?.callerAvatar)

    var audioState by remember(activity.id, call?.speakerIntent) {
        mutableStateOf(CallAudioHelper.readState(context, call))
    }
    DisposableEffect(context, activity.id, isScreenOn, call?.speakerIntent) {
        fun syncAudioState() {
            audioState = CallAudioHelper.readState(context, call)
        }
        syncAudioState()
        if (!isScreenOn) {
            return@DisposableEffect onDispose {}
        }
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                syncAudioState()
            }
        }
        val filter = IntentFilter().apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                addAction(AudioManager.ACTION_MICROPHONE_MUTE_CHANGED)
            }
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        val commListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && audioManager != null) {
            AudioManager.OnCommunicationDeviceChangedListener { _: AudioDeviceInfo? ->
                syncAudioState()
            }.also { listener ->
                try {
                    audioManager.addOnCommunicationDeviceChangedListener(
                        ContextCompat.getMainExecutor(context),
                        listener
                    )
                } catch (_: Exception) {
                }
            }
        } else {
            null
        }
        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && audioManager != null && commListener != null) {
                try {
                    audioManager.removeOnCommunicationDeviceChangedListener(commListener)
                } catch (_: Exception) {
                }
            }
        }
    }

    val stateAccent = if (isDialing) AppleCallAmber else AppleCallGreen
    val openCallApp = {
        val pi = call?.contentIntent ?: activity.content.contentIntent
        if (pi != null || activity.content.packageName.isNotBlank()) {
            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
            AppLaunchHelper.launchApp(context, pi, activity.content.packageName)
            onCollapse()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 15.dp, end = 15.dp, top = 5.dp, bottom = 11.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { openCallApp() }
        ) {
            CutoutSplitRow(
                cutoutBounds = cutoutBounds,
                pillShiftXDp = 0f,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(headerHeight),
                horizontalPadding = 0.dp,
                leftContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (call?.isVideoCall == true) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = null,
                            tint = stateAccent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = appLabel,
                            color = Color(0xFFB4B4BC),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                rightContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = statusText,
                            color = stateAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Spacer(Modifier.width(6.dp))
                        if (isRingingOrDialing) {
                            RingingRadarWave(
                                animate = isScreenOn,
                                color = stateAccent,
                                dotCount = 3,
                                modifier = Modifier.size(width = 18.dp, height = 12.dp)
                            )
                        } else {
                            AudioWaveformBars(
                                isActive = true,
                                animate = isScreenOn,
                                primaryColor = stateAccent,
                                secondaryColor = AppleCallAmber,
                                barCount = 5,
                                modifier = Modifier.size(width = 18.dp, height = 12.dp)
                            )
                        }
                    }
                }
            )

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (avatarBitmap != null) {
                    Image(
                        bitmap = avatarBitmap,
                        contentDescription = callerName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF1A281E))
                            .border(0.75.dp, stateAccent.copy(alpha = 0.35f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (call?.isVideoCall == true) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = null,
                            tint = stateAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = callerName,
                        color = Color.White,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isDialing) "$statusText..." else "Active call · $statusText",
                        color = stateAccent.copy(alpha = 0.92f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.weight(1f))
        }

        // Apple-style call controls: native speaker toggle when dialer exposes action,
        // or crisp 1-tap "In App" handoff on Android 14/15 VoIP apps whose speaker route is UID-locked.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallControlCircleButton(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                label = if (audioState.canToggleSpeaker) "Speaker" else "In App",
                active = audioState.canToggleSpeaker && audioState.isSpeakerOn,
                muted = !audioState.canToggleSpeaker
            ) {
                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                if (audioState.canToggleSpeaker) {
                    audioState = CallAudioHelper.toggleSpeaker(context, call)
                } else {
                    val pi = call?.contentIntent ?: activity.content.contentIntent
                    AppLaunchHelper.launchApp(context, pi, activity.content.packageName)
                    onCollapse()
                }
            }

            CallControlCircleButton(
                icon = if (audioState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                label = if (audioState.isMuted) "Muted" else "Mute",
                active = audioState.isMuted
            ) {
                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                audioState = CallAudioHelper.toggleMute(context, call)
            }

            CallControlCircleButton(
                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                label = "Open"
            ) {
                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                val pi = call?.contentIntent ?: activity.content.contentIntent
                AppLaunchHelper.launchApp(context, pi, activity.content.packageName)
                onCollapse()
            }

            CallControlCircleButton(
                icon = Icons.Rounded.CallEnd,
                label = "End",
                destructive = true
            ) {
                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.REJECT)
                val endPi = call?.hangupIntent ?: call?.declineIntent
                if (endPi != null) {
                    AppLaunchHelper.sendActionPendingIntent(context, endPi)
                    onCollapse()
                } else {
                    onDismiss(activity.id)
                }
            }
        }
    }
}

@Composable
private fun CallControlCircleButton(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    destructive: Boolean = false,
    muted: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 640f),
        label = "callBtnScale"
    )
    val bgColor = when {
        destructive -> AppleCallRed
        active -> Color.White
        muted -> Color(0xFF1A1A20)
        else -> Color(0xFF232329)
    }
    val iconTint = when {
        destructive -> Color.White
        active -> Color(0xFF0A0A0D)
        muted -> Color(0xFFA1A1AA)
        else -> Color.White
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = if (active) Color.White else Color(0xFF9898A0),
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/**
 * 120Hz Interactive AGSL Liquid Galaxy Vortex + Magnetic Plasma Tether + Swirling Stardust Field.
 * Swirls nebula waves, triggers ripple shockwaves when switching contacts, and connects energy arcs
 * between finger position and hovered contact bubble (with full Canvas fallback below API 33).
 */
@Composable
fun QuickDialGalaxyBackdrop(
    quickDialState: QuickDialState,
    contactCount: Int,
    pinnedTouchNorm: State<Offset?>,
    isScreenOn: Boolean,
    tiltXProvider: () -> Float = { 0f },
    tiltYProvider: () -> Float = { 0f },
    alphaProvider: () -> Float = { 1f },
    modifier: Modifier = Modifier
) {
    val cardWidthDp = WhatsAppQuickCallHelper.computeQuickDialWidthDp(contactCount)
    val localTouch = pinnedTouchNorm.value
    val targetNormX: Float
    val targetNormY: Float
    when {
        localTouch != null -> {
            targetNormX = localTouch.x.coerceIn(0.05f, 0.95f)
            targetNormY = localTouch.y.coerceIn(0.12f, 0.92f)
        }
        quickDialState.isDragging -> {
            targetNormX = ((quickDialState.pointerDxDp + cardWidthDp * 0.5f) / cardWidthDp).coerceIn(0.05f, 0.95f)
            targetNormY = (0.28f + quickDialState.pointerDyDp / 118f).coerceIn(0.14f, 0.90f)
        }
        quickDialState.hoveredIndex != null && contactCount > 0 -> {
            targetNormX = ((quickDialState.hoveredIndex + 0.5f) / contactCount.toFloat()).coerceIn(0.08f, 0.92f)
            targetNormY = 0.72f
        }
        else -> {
            targetNormX = 0.78f
            targetNormY = 0.88f
        }
    }

    val fingerXState = animateFloatAsState(
        targetValue = targetNormX,
        animationSpec = if (isScreenOn) spring(dampingRatio = 0.78f, stiffness = 880f) else snap(),
        label = "galaxyFingerX"
    )
    val fingerYState = animateFloatAsState(
        targetValue = targetNormY,
        animationSpec = if (isScreenOn) spring(dampingRatio = 0.78f, stiffness = 880f) else snap(),
        label = "galaxyFingerY"
    )
    val trailXState = animateFloatAsState(
        targetValue = targetNormX,
        animationSpec = if (isScreenOn) spring(dampingRatio = 0.70f, stiffness = 140f) else snap(),
        label = "galaxyTrailX"
    )
    val trailYState = animateFloatAsState(
        targetValue = targetNormY,
        animationSpec = if (isScreenOn) spring(dampingRatio = 0.70f, stiffness = 140f) else snap(),
        label = "galaxyTrailY"
    )

    val pulseAnim = remember { Animatable(0f) }
    LaunchedEffect(quickDialState.hoveredIndex, quickDialState.isOpen, isScreenOn) {
        if (quickDialState.isOpen) {
            if (!isScreenOn) {
                pulseAnim.snapTo(1f)
            } else {
                pulseAnim.snapTo(0.05f)
                pulseAnim.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
            }
        }
    }

    val isActiveTouch = localTouch != null || quickDialState.isDragging
    val pressState = animateFloatAsState(
        targetValue = if (isActiveTouch) 1f else 0f,
        animationSpec = if (isScreenOn) spring(dampingRatio = 0.72f, stiffness = 360f) else snap(),
        label = "galaxyPress"
    )

    val phaseState = if (isScreenOn) {
        val infinite = rememberInfiniteTransition(label = "galaxyLoop")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 6000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "galaxyPhase"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val fallbackBaseBrush = remember { Brush.verticalGradient(GALAXY_BASE_COLORS) }

    val agslResources = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val shader = RuntimeShader(GALAXY_LIQUID_AGSL)
                val paint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    this.shader = shader
                }
                Pair(shader, paint)
            } catch (t: Throwable) {
                android.util.Log.w("DynamicIslandAGSL", "QuickDial shader init fallback", t)
                null
            }
        } else {
            null
        }
    }

    Canvas(modifier = modifier) {
        val masterAlpha = alphaProvider().coerceIn(0f, 1f)
        if (masterAlpha <= 0.01f) return@Canvas

        val w = size.width
        val h = size.height
        val phase = phaseState.value
        val activeIdleDrift = !isActiveTouch && quickDialState.hoveredIndex == null
        val driftX = if (activeIdleDrift) 0.07f * sin(phase) else 0f
        val driftY = if (activeIdleDrift) 0.02f * cos(phase * 2.0f) else 0f

        val fx = (fingerXState.value + driftX).coerceIn(0.03f, 0.97f) * w
        val fy = (fingerYState.value + driftY).coerceIn(0.10f, 0.94f) * h
        val tx = (trailXState.value - driftX * 0.65f).coerceIn(0.03f, 0.97f) * w
        val ty = (trailYState.value + driftY * 0.55f).coerceIn(0.10f, 0.94f) * h
        val pulse = pulseAnim.value
        val press = pressState.value

        var drewHwShader = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && agslResources != null) {
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                if (nc.isHardwareAccelerated) {
                    val (shader, nativePaint) = agslResources
                    shader.setFloatUniform("uResolution", w, h)
                    shader.setFloatUniform("uFinger", fx, fy)
                    shader.setFloatUniform("uTrail", tx, ty)
                    shader.setFloatUniform("uTilt", tiltXProvider().coerceIn(-1f, 1f), tiltYProvider().coerceIn(-1f, 1f))
                    shader.setFloatUniform("uTime", phase)
                    shader.setFloatUniform("uPulse", pulse)
                    shader.setFloatUniform("uPress", press)
                    shader.setFloatUniform("uAlpha", masterAlpha)
                    nc.drawRect(0f, 0f, w, h, nativePaint)
                    drewHwShader = true
                }
            }
        }
        if (!drewHwShader) {
            drawRect(brush = fallbackBaseBrush, alpha = masterAlpha)
            val trailRadius = maxOf(w, h) * 0.72f
            drawCircle(
                brush = Brush.radialGradient(GALAXY_TRAIL_COLORS, center = Offset(tx, ty), radius = trailRadius),
                radius = trailRadius,
                center = Offset(tx, ty),
                alpha = masterAlpha
            )
            val fingerRadius = maxOf(w, h) * 0.58f
            drawCircle(
                brush = Brush.radialGradient(GALAXY_FINGER_COLORS, center = Offset(fx, fy), radius = fingerRadius),
                radius = fingerRadius,
                center = Offset(fx, fy),
                alpha = masterAlpha * (0.68f + 0.32f * press)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QuickDialDockContent(
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    contacts: List<QuickCallContact>,
    avatars: Map<Long, Bitmap>,
    quickDialState: QuickDialState,
    hapticsEnabled: Boolean,
    onPinnedTouchNormChange: (Offset?) -> Unit = {},
    onCallContact: (QuickCallContact, QuickCallMode?) -> Unit,
    onToggleMode: () -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    val waGreen = Color(0xFF25D366)
    val totalSlots = contacts.size + 1

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 14.dp, end = 14.dp, top = 5.dp, bottom = 7.dp)
    ) {
        CutoutSplitRow(
            cutoutBounds = cutoutBounds,
            pillShiftXDp = 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight),
            horizontalPadding = 0.dp,
            leftContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onClose() }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        tint = waGreen,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "QUICK CALL",
                        color = Color(0xFFA1A1AA),
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.7.sp,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                val activeMode = quickDialState.modeOverride
                val modeText = when (activeMode) {
                    null -> "AUTO"
                    QuickCallMode.PHONE -> "PHONE"
                    QuickCallMode.VOICE -> "WA VOICE"
                    QuickCallMode.VIDEO -> "WA VIDEO"
                }
                val badgeBg = when (activeMode) {
                    QuickCallMode.PHONE -> Color(0x3338BDF8)
                    QuickCallMode.VOICE, QuickCallMode.VIDEO -> waGreen.copy(alpha = 0.22f)
                    null -> Color(0xFF1A1A20)
                }
                val badgeFg = when (activeMode) {
                    QuickCallMode.PHONE -> Color(0xFF38BDF8)
                    QuickCallMode.VOICE, QuickCallMode.VIDEO -> Color(0xFF4ADE80)
                    null -> Color(0xFFA1A1AA)
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBg)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                            onToggleMode()
                        }
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = modeText,
                        color = badgeFg,
                        fontSize = 8.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        maxLines = 1
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(3.dp))

        val useCompactSlots = totalSlots >= 6
        val outerSlotDp = if (useCompactSlots) 42.dp else 46.dp
        val circleDp = if (useCompactSlots) 38.dp else 42.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            contacts.forEach { contact ->
                val avatarImg = rememberSafeImageBitmap(avatars[contact.contactId])
                val contactMode = quickDialState.modeOverride ?: contact.preferredMode
                val tileInteraction = remember(contact.contactId) { MutableInteractionSource() }
                val isTilePressed by tileInteraction.collectIsPressedAsState()
                val tileScale by animateFloatAsState(
                    targetValue = if (isTilePressed) 0.92f else 1.0f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = 560f),
                    label = "quickDialTileScale"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .combinedClickable(
                            interactionSource = tileInteraction,
                            indication = null,
                            onLongClick = {
                                onPinnedTouchNormChange(null)
                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                onCallContact(contact, QuickCallMode.VIDEO)
                            },
                            onClick = {
                                onPinnedTouchNormChange(null)
                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                onCallContact(contact, quickDialState.modeOverride)
                            }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(outerSlotDp)
                            .graphicsLayer {
                                scaleX = tileScale
                                scaleY = tileScale
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarImg != null) {
                            Image(
                                bitmap = avatarImg,
                                contentDescription = contact.shortName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(circleDp)
                                    .clip(CircleShape)
                                    .border(
                                        width = 0.85.dp,
                                        color = if (isTilePressed) waGreen else Color.White.copy(alpha = 0.18f),
                                        shape = CircleShape
                                    )
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(circleDp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(Color(0xFF1F2B24), Color(0xFF14181A))
                                        )
                                    )
                                    .border(
                                        width = 0.85.dp,
                                        color = if (isTilePressed) waGreen else Color.White.copy(alpha = 0.18f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = contact.initials,
                                    color = if (isTilePressed) Color(0xFF4ADE80) else Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        val badgeTint = if (contactMode == QuickCallMode.PHONE) Color(0xFF38BDF8) else waGreen
                        val badgeContainer = if (contactMode == QuickCallMode.PHONE) Color(0xFF112233) else Color(0xFF1B2C22)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(15.dp)
                                .clip(CircleShape)
                                .background(badgeContainer)
                                .border(1.2.dp, Color.Black, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (contactMode == QuickCallMode.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                contentDescription = null,
                                tint = badgeTint,
                                modifier = Modifier.size(8.5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(3.dp))

                    Text(
                        text = contact.shortName,
                        color = Color(0xFFE4E4EC),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.85f),
                                offset = Offset(0f, 1f),
                                blurRadius = 4f
                            )
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Dedicated Cancel slot in Quick Calls dock row (isolated tap, zero predictive hover)
            val cancelInteraction = remember { MutableInteractionSource() }
            val isCancelPressed by cancelInteraction.collectIsPressedAsState()
            val cancelScale by animateFloatAsState(
                targetValue = if (isCancelPressed) 0.90f else 1.0f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 560f),
                label = "quickDialCancelScale"
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = cancelInteraction,
                        indication = null
                    ) {
                        onPinnedTouchNormChange(null)
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                        onClose()
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(outerSlotDp)
                        .graphicsLayer {
                            scaleX = cancelScale
                            scaleY = cancelScale
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(circleDp)
                            .clip(CircleShape)
                            .background(if (isCancelPressed) AppleCallRed.copy(alpha = 0.24f) else Color(0xFF1B0E11))
                            .border(
                                width = 0.9.dp,
                                color = if (isCancelPressed) AppleCallRed else AppleCallRed.copy(alpha = 0.50f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Cancel",
                            tint = AppleCallRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = "Cancel",
                    color = Color(0xFFFF8A80),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.85f),
                            offset = Offset(0f, 1f),
                            blurRadius = 4f
                        )
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        val statusPrompt = if (quickDialState.isDragging && quickDialState.pointerDyDp < -10f) {
            "Release to cancel"
        } else {
            "Tap contact to call · Hold for video"
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(17.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = statusPrompt,
                color = Color(0xFFD4D4DC),
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.92f),
                        offset = Offset(0f, 1f),
                        blurRadius = 6f
                    )
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
