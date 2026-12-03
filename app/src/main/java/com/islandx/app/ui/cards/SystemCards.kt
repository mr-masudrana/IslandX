package com.islandx.app.ui.cards

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PhoneMissed
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeveloperMode
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.ui.platform.LocalContext
import com.islandx.app.engine.IdleNotificationPreview
import com.islandx.app.engine.IdleStatusRepository
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.islandx.app.R
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.IdleStatusSnapshot
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.RingerModeStatus
import com.islandx.app.feature.notifications.NotificationExtractor
import com.islandx.app.feature.utilities.BuiltInUtilitiesManager
import com.islandx.app.ui.CutoutSplitRow
import com.islandx.app.ui.components.ChipButton
import com.islandx.app.ui.components.RingProgressIndicator
import com.islandx.app.ui.components.performIslandHaptic
import com.islandx.app.ui.components.rememberSafeImageBitmap

private val AppleGreen = Color(0xFF30D158)

/**
 * Apple Row 1: Bluetooth / Audio accessory connection pill with headphone badge + green battery ring.
 */
@Composable
fun BluetoothDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float
) {
    val isUsbDebug = activity.id == "system_usb_debug"
    val isTorch = activity.id == "system_torch"
    val isRinger = activity.id == "system_ringer"
    val bt = activity.content.bluetoothPayload
    val pct = if (isUsbDebug || isTorch || isRinger) null else (bt?.batteryPercent ?: activity.content.percentage)?.coerceIn(0, 100)
    val label = when {
        isUsbDebug -> activity.content.title.ifBlank { "USB Debug" }
        isTorch -> activity.content.title.ifBlank { "Torch" }
        isRinger -> activity.content.title.ifBlank { "Ring" }
        else -> (bt?.deviceName ?: activity.content.title).ifBlank { "Headphones" }
    }
    val ringColor = when {
        isUsbDebug -> Color(0xFF38BDF8)
        isTorch -> Color(0xFFFFD60A)
        isRinger -> activity.content.accentColorArgb?.let { Color(it) } ?: AppleGreen
        pct == null -> AppleGreen
        pct <= 20 -> Color(0xFFFF453A)
        pct <= 35 -> Color(0xFFFFD60A)
        else -> AppleGreen
    }

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 9.dp,
        leftContent = {
            if (isRinger) {
                Box(
                    modifier = Modifier
                        .size(21.dp)
                        .clip(CircleShape)
                        .background(ringColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            label.contains("Silent", ignoreCase = true) -> Icons.Rounded.NotificationsOff
                            label.contains("Vibrate", ignoreCase = true) -> Icons.Rounded.Vibration
                            else -> Icons.Rounded.NotificationsActive
                        },
                        contentDescription = label,
                        tint = ringColor,
                        modifier = Modifier.size(13.5.dp)
                    )
                }
            } else if (!isUsbDebug && !isTorch) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(ringColor.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = "Bluetooth Audio",
                        tint = ringColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isUsbDebug) Icons.Rounded.Usb else Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = ringColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        rightContent = {
            when {
                isUsbDebug -> {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x2838BDF8))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = activity.content.subtitle.ifBlank { "ADB" },
                            color = Color(0xFF7DD3FC),
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
                isTorch -> {
                    Text(
                        text = activity.content.subtitle.ifBlank { "ON" },
                        color = Color(0xFFFFD60A),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
                isRinger -> {
                    Text(
                        text = label,
                        color = ringColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                else -> {
                    RingProgressIndicator(
                        progress = (pct ?: 100) / 100f,
                        ringColor = ringColor,
                        strokeWidth = 2.4.dp,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    )
}

/**
 * Brief monochrome confirmation pill shown when Double-Tap launches PhonePe UPI QR scanner from idle.
 */
@Composable
fun ScannerLaunchDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float
) {
    val label = activity.content.title.ifBlank { "PhonePe" }
    val statusText = activity.content.subtitle.ifBlank { "SCAN" }
    val accent = activity.content.accentColorArgb?.let { Color(it) } ?: Color(0xFF8B5CF6)

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 9.dp,
        leftContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.QrCodeScanner,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = statusText,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
            }
        },
        rightContent = {
            Text(
                text = label,
                color = Color(0xFFD4D4D8),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

@Composable
fun ChargingDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float
) {
    val pct = (activity.content.percentage ?: 100).coerceIn(0, 100)
    val accentTarget = if (pct <= 20) Color(0xFFFF9F0A) else AppleGreen
    val accent by animateColorAsState(
        targetValue = accentTarget,
        animationSpec = tween(260, easing = FastOutSlowInEasing),
        label = "chargingAccent"
    )
    val smoothProgress by animateFloatAsState(
        targetValue = pct / 100f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "chargingProgress"
    )
    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 6.dp,
        extraClearPaddingDp = 1.0f,
        leftContent = {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
            }
        },
        rightContent = {
            RingProgressIndicator(
                progress = smoothProgress,
                ringColor = accent,
                trackColor = accent.copy(alpha = 0.20f),
                strokeWidth = 2.4.dp,
                modifier = Modifier.size(16.dp)
            )
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveActivityDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float,
    accentColor: Color,
    isScreenOn: Boolean = true,
    isRedacted: Boolean = false
) {
    val live = activity.content.livePayload
    val badgeImage = rememberSafeImageBitmap(if (isRedacted) live?.appIcon else (live?.iconBitmap ?: live?.appIcon))
    val etaLabel = if (isRedacted) "" else (live?.etaChip?.ifBlank { activity.content.extraText } ?: activity.content.extraText)
    val instruction = if (isRedacted) {
        live?.appName?.ifBlank { "Live Update" } ?: "Live Update"
    } else {
        live?.primaryInstruction ?: activity.content.title
    }
    val isTransfer = !isRedacted && live?.isTransfer == true
    val isUpload = live?.isUpload == true
    val rawTransferProgress = if (isRedacted) null else (live?.progress ?: activity.content.progress)
    val animatedTransferProgress by animateFloatAsState(
        targetValue = (rawTransferProgress ?: 0.25f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "transferRingProgress"
    )

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 9.dp,
        leftContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isTransfer) {
                    Box(
                        modifier = Modifier
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isUpload) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                } else if (badgeImage != null) {
                    Image(
                        bitmap = badgeImage,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(AppleGreen.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (live?.isRideOrDelivery == true) Icons.Rounded.TwoWheeler else Icons.Rounded.Navigation,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                if (etaLabel.isNotBlank() && instruction.isNotBlank()) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = instruction,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        rightContent = {
            if (isTransfer) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RingProgressIndicator(
                        progress = animatedTransferProgress,
                        ringColor = accentColor,
                        trackColor = Color.White.copy(alpha = 0.16f),
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(15.dp)
                    )
                    if (etaLabel.isNotBlank()) {
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = etaLabel,
                            color = accentColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1
                        )
                    }
                }
            } else if (etaLabel.isNotBlank()) {
                Text(
                    text = etaLabel,
                    color = AppleGreen,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
            } else {
                Text(
                    text = instruction,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = if (isScreenOn) Int.MAX_VALUE else 0)
                )
            }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LiveActivityDropdownContent(
    activity: IslandActivity,
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    accentColor: Color,
    isScreenOn: Boolean = true,
    hapticsEnabled: Boolean,
    onCollapse: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val live = activity.content.livePayload
    val maneuverBitmap = live?.iconBitmap ?: live?.appIcon
    val actions = live?.actions.orEmpty()
    val progress = live?.progress ?: activity.content.progress

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        CutoutSplitRow(
            cutoutBounds = cutoutBounds,
            pillShiftXDp = 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onCollapse() },
            horizontalPadding = 0.dp,
            leftContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            live?.isTransfer == true && live.isUpload -> Icons.Rounded.ArrowUpward
                            live?.isTransfer == true -> Icons.Rounded.ArrowDownward
                            live?.isRideOrDelivery == true -> Icons.Rounded.TwoWheeler
                            else -> Icons.Rounded.Navigation
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = (live?.badgeLabel ?: "LIVE").uppercase(),
                        color = Color(0xFFA1A1AA),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(AppleGreen)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = live?.etaChip?.ifBlank { "LIVE" } ?: "LIVE",
                        color = AppleGreen,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFeatureSettings = "tnum")
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color(0xFF71717A),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onOpenApp() },
            verticalAlignment = Alignment.CenterVertically
        ) {
            val cachedManeuver = rememberSafeImageBitmap(maneuverBitmap)
            if (cachedManeuver != null) {
                Image(
                    bitmap = cachedManeuver,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF14181F))
                        .border(0.75.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(0.75.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            live?.isTransfer == true && live.isUpload -> Icons.Rounded.ArrowUpward
                            live?.isTransfer == true -> Icons.Rounded.ArrowDownward
                            live?.isRideOrDelivery == true -> Icons.Rounded.TwoWheeler
                            else -> Icons.Rounded.Navigation
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = live?.primaryInstruction ?: activity.content.title,
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = if (isScreenOn) Int.MAX_VALUE else 0)
                )
                val sec = live?.secondaryMeta ?: activity.content.subtitle
                if (sec.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = sec,
                        color = Color(0xFFA1A1AA),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF18181D))
                    .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                    .clickable { onOpenApp() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "OPEN ↗",
                    color = Color(0xFFE4E4E7),
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (live?.isRideOrDelivery == true && live.stageIndex != null) {
            Spacer(modifier = Modifier.height(10.dp))
            DeliveryStageStepperBar(
                activeStageIndex = live.stageIndex,
                totalStages = live.totalStages,
                stageLabel = live.stageLabel,
                accentColor = accentColor
            )
        } else if (progress != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(accentColor)
                )
            }
        }

        if (actions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                actions.forEach { action ->
                    ChipButton(
                        label = action.title,
                        accent = accentColor,
                        highlighted = false,
                        onClick = {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                            NotificationExtractor.invokeActionChip(action, context)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun GenericDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float,
    accentColor: Color
) {
    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 12.dp,
        leftContent = {
            Text(
                text = activity.content.title,
                color = accentColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        rightContent = {
            Text(
                text = activity.content.subtitle,
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

@Composable
private fun DeliveryStageStepperBar(
    activeStageIndex: Int,
    totalStages: Int,
    stageLabel: String,
    accentColor: Color
) {
    val clampedTotal = totalStages.coerceIn(2, 5)
    val clampedActive = activeStageIndex.coerceIn(0, clampedTotal - 1)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (i in 0 until clampedTotal) {
                val reached = i <= clampedActive
                val isCurrent = i == clampedActive
                val dotSize by animateDpAsState(
                    targetValue = if (isCurrent) 9.dp else 7.dp,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
                    label = "stepperDotSize"
                )
                val dotColor by animateColorAsState(
                    targetValue = if (reached) accentColor else Color.White.copy(alpha = 0.16f),
                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                    label = "stepperDotColor"
                )
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(dotColor)
                        .then(
                            if (isCurrent) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            else Modifier
                        )
                )
                if (i < clampedTotal - 1) {
                    val barColor by animateColorAsState(
                        targetValue = if (i < clampedActive) accentColor else Color.White.copy(alpha = 0.14f),
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        label = "stepperBarColor"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .padding(horizontal = 3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(barColor)
                    )
                }
            }
        }
        if (stageLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stageLabel.uppercase(),
                    color = accentColor,
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = "STEP ${clampedActive + 1}/$clampedTotal",
                    color = Color(0xFF71717A),
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
fun TimerDualWingContent(
    activity: IslandActivity,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float
) {
    val timer = activity.content.timerPayload
    val label = timer?.label ?: activity.content.title.ifBlank { "Focus" }
    val countdown = timer?.let { BuiltInUtilitiesManager.formatCountdown(it.remainingSec) }
        ?: activity.content.subtitle.ifBlank { "00:00" }
    val progress = activity.content.progress ?: 1f
    val smoothProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        label = "timerCompactProgress"
    )
    val amber = Color(0xFFFF9F0A)

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = 9.dp,
        leftContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = amber,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        rightContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = countdown,
                    color = if (timer?.isPaused == true) Color(0xFFA1A1AA) else amber,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
                Spacer(Modifier.width(5.dp))
                RingProgressIndicator(
                    progress = smoothProgress,
                    ringColor = amber,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    )
}

@Composable
fun TimerDropdownContent(
    activity: IslandActivity,
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    hapticsEnabled: Boolean,
    onCollapse: () -> Unit,
    onTogglePause: () -> Unit,
    onAddMinute: () -> Unit,
    onStop: () -> Unit
) {
    val view = LocalView.current
    val timer = activity.content.timerPayload
    val amber = Color(0xFFFF9F0A)
    val countdown = timer?.let { BuiltInUtilitiesManager.formatCountdown(it.remainingSec) }
        ?: activity.content.subtitle.ifBlank { "00:00" }
    val isPaused = timer?.isPaused == true
    val progress = activity.content.progress ?: 1f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        CutoutSplitRow(
            cutoutBounds = cutoutBounds,
            pillShiftXDp = 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { onCollapse() },
            horizontalPadding = 0.dp,
            leftContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = amber,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = (timer?.label ?: "FOCUS TIMER").uppercase(),
                        color = Color(0xFFA1A1AA),
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.8.sp,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isPaused) "PAUSED" else "RUNNING",
                        color = if (isPaused) Color(0xFF9898A0) else amber,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Collapse",
                        tint = Color(0xFF71717A),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                RingProgressIndicator(
                    progress = progress,
                    ringColor = amber,
                    strokeWidth = 3.2.dp,
                    modifier = Modifier.size(42.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.Timer,
                    contentDescription = null,
                    tint = amber,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = countdown,
                    color = Color.White,
                    fontSize = 24.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = if (isPaused) "Tap play to resume" else "Stay focused",
                    color = Color(0xFF8E8E95),
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChipButton(
                label = if (isPaused) "Resume" else "Pause",
                accent = amber,
                highlighted = true,
                onClick = {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                    onTogglePause()
                }
            )
            ChipButton(
                label = "+1m",
                accent = Color.White,
                highlighted = false,
                onClick = {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                    onAddMinute()
                }
            )
            ChipButton(
                label = "Stop",
                accent = Color(0xFFFF453A),
                highlighted = false,
                onClick = {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                    onStop()
                }
            )
        }
    }
}

/**
 * Authentic iOS-grade subtle dark-green WhatsApp circular badge rendered with crisp vector paths.
 */
@Composable
fun WhatsAppGlyph(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF2ED468)
) {
    Icon(
        painter = painterResource(id = R.drawable.ic_ios_whatsapp),
        contentDescription = "WhatsApp",
        tint = color,
        modifier = modifier
    )
}

@Composable
private fun WhatsAppIdleBadge(
    badgeSize: Dp,
    glyphSize: Dp
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color(0xFF06130B))
            .background(Color(0x1C25D366))
            .border(0.75.dp, Color(0x4A25D366), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        WhatsAppGlyph(
            modifier = Modifier.size(glyphSize),
            color = Color(0xFF30D158)
        )
    }
}

@Composable
private fun InstagramIdleBadge(
    badgeSize: Dp,
    glyphSize: Dp
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color(0xFF150712))
            .background(Color(0x22E1306C))
            .border(0.75.dp, Color(0x52E1306C), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_ios_instagram),
            contentDescription = "Instagram",
            tint = Color(0xFFFF4D8D),
            modifier = Modifier.size(glyphSize)
        )
    }
}

@Composable
private fun GeneralNotificationIdleBadge(
    badgeSize: Dp,
    glyphSize: Dp
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color(0xFF071222))
            .background(Color(0x240A84FF))
            .border(0.75.dp, Color(0x5238BDF8), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_ios_notification),
            contentDescription = "Unread Notifications",
            tint = Color.Unspecified,
            modifier = Modifier.size(glyphSize)
        )
    }
}

@Composable
private fun BluetoothIdleBadge(
    badgeSize: Dp = 15.dp,
    iconSize: Dp = 9.5.dp
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color(0x2438BDF8))
            .border(0.65.dp, Color(0x4838BDF8), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Headphones,
            contentDescription = "Bluetooth Audio",
            tint = Color(0xFF38BDF8),
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun LocationIdleBadge(
    badgeSize: Dp = 15.dp,
    iconSize: Dp = 9.5.dp
) {
    Box(
        modifier = Modifier
            .size(badgeSize)
            .clip(CircleShape)
            .background(Color(0x2438BDF8))
            .border(0.65.dp, Color(0x4838BDF8), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.LocationOn,
            contentDescription = "Location On",
            tint = Color(0xFF38BDF8),
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Minimalist ambient telemetry shown directly around the camera cutout while Idle:
 * Left wing: live Ringer / DND state + Wireless Debugging / USB Debugging / Torch badge without conflict.
 * Right wing: missed WhatsApp / Instagram / Missed-call / unread badges, or Torch / BT Audio / Battery ring.
 */
@Composable
fun IdleAmbientDualWingContent(
    status: IdleStatusSnapshot,
    cutoutBounds: CutoutBounds,
    pillShiftXDp: Float,
    isScreenOn: Boolean
) {
    val showHotspotOnLeft = status.isHotspotEnabled && !status.isWirelessDebuggingEnabled && !status.isUsbDebuggingEnabled
    val hasLeftSecondary = status.isWirelessDebuggingEnabled ||
        status.isUsbDebuggingEnabled ||
        status.isHotspotEnabled ||
        (status.isTorchOn && status.totalUnreadCount > 0)
    val leftPrimarySize = if (hasLeftSecondary) 16.dp else 18.dp
    val leftIconSize = if (hasLeftSecondary) 10.5.dp else 12.dp

    CutoutSplitRow(
        cutoutBounds = cutoutBounds,
        pillShiftXDp = pillShiftXDp,
        modifier = Modifier.fillMaxSize(),
        horizontalPadding = if (hasLeftSecondary) 5.dp else 7.dp,
        extraClearPaddingDp = 1.0f,
        leftContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                AnimatedContent(
                    targetState = Triple(status.isDndActive, status.ringerMode, status.isLowBattery),
                    transitionSpec = {
                        (fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                            scaleIn(initialScale = 0.78f, animationSpec = spring(dampingRatio = 0.76f, stiffness = 540f))) togetherWith
                            (fadeOut(tween(95, easing = FastOutLinearInEasing)) +
                                scaleOut(targetScale = 0.78f, animationSpec = tween(95, easing = FastOutLinearInEasing)))
                    },
                    label = "idleLeftRingerMorph"
                ) { (dnd, ringer, lowBatt) ->
                    when {
                        dnd -> {
                            Box(
                                modifier = Modifier
                                    .size(leftPrimarySize)
                                    .clip(CircleShape)
                                    .background(Color(0x28818CF8)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bedtime,
                                    contentDescription = "Do Not Disturb",
                                    tint = Color(0xFFA5B4FC),
                                    modifier = Modifier.size(leftIconSize)
                                )
                            }
                        }
                        ringer == RingerModeStatus.SILENT -> {
                            Box(
                                modifier = Modifier
                                    .size(leftPrimarySize)
                                    .clip(CircleShape)
                                    .background(Color(0x28FF453A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsOff,
                                    contentDescription = "Silent",
                                    tint = Color(0xFFFF6961),
                                    modifier = Modifier.size(leftIconSize)
                                )
                            }
                        }
                        ringer == RingerModeStatus.VIBRATE -> {
                            Box(
                                modifier = Modifier
                                    .size(leftPrimarySize)
                                    .clip(CircleShape)
                                    .background(Color(0x28FF9F0A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Vibration,
                                    contentDescription = "Vibrate",
                                    tint = Color(0xFFFFB340),
                                    modifier = Modifier.size(leftIconSize)
                                )
                            }
                        }
                        lowBatt -> {
                            Box(
                                modifier = Modifier
                                    .size(leftPrimarySize)
                                    .clip(CircleShape)
                                    .background(Color(0x28FF453A)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BatteryAlert,
                                    contentDescription = "Low Battery",
                                    tint = Color(0xFFFF6961),
                                    modifier = Modifier.size(leftIconSize)
                                )
                            }
                        }
                        else -> {
                            Box(modifier = Modifier.size(leftPrimarySize)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(Color(0x14FFFFFF)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Notifications,
                                        contentDescription = "Ring",
                                        tint = Color(0xFFD4D4DC),
                                        modifier = Modifier.size(leftIconSize)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(4.5.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black)
                                        .padding(0.75.dp)
                                        .clip(CircleShape)
                                        .background(AppleGreen)
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = hasLeftSecondary,
                    enter = fadeIn(tween(180)) + expandHorizontally(expandFrom = Alignment.Start),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(shrinkTowards = Alignment.Start)
                ) {
                    when {
                        status.isWirelessDebuggingEnabled -> {
                            Box(modifier = Modifier.size(16.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .background(Color(0xFF071626))
                                        .background(Color(0x2438BDF8))
                                        .border(0.7.dp, Color(0x5A38BDF8), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_wireless_adb),
                                        contentDescription = "Wireless Debugging",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(4.5.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF071626))
                                        .padding(0.75.dp)
                                        .clip(CircleShape)
                                        .background(AppleGreen)
                                )
                            }
                        }
                        status.isUsbDebuggingEnabled -> {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF071626))
                                    .border(0.7.dp, Color(0x5238BDF8), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeveloperMode,
                                    contentDescription = "USB Debugging",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(9.5.dp)
                                )
                            }
                        }
                        showHotspotOnLeft -> {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x2834D399))
                                    .border(0.7.dp, Color(0x5A34D399), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiTethering,
                                    contentDescription = "Hotspot Active",
                                    tint = Color(0xFF34D399),
                                    modifier = Modifier.size(10.dp)
                                )
                            }
                        }
                        status.isTorchOn -> {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x28FFD60A))
                                    .border(0.7.dp, Color(0x5AFFD60A), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FlashlightOn,
                                    contentDescription = "Flashlight Active",
                                    tint = Color(0xFFFFD60A),
                                    modifier = Modifier.size(9.5.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        rightContent = {
            val rightBadgesState = IdleRightBadgesKey(
                missedCalls = status.missedCallCount,
                waCount = status.whatsappUnreadCount,
                igCount = status.instagramUnreadCount,
                otherCount = status.otherUnreadCount,
                torchActive = status.isTorchOn,
                hotspotOnRight = status.isHotspotEnabled && !showHotspotOnLeft,
                locationOn = status.isLocationEnabled,
                btActive = status.isBluetoothAudioConnected,
                saverActive = status.isPowerSaveMode,
                batteryBucket = status.batteryPercent / 10
            )
            AnimatedContent(
                targetState = rightBadgesState,
                transitionSpec = {
                    (fadeIn(tween(155, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.78f, animationSpec = spring(dampingRatio = 0.76f, stiffness = 540f))) togetherWith
                        (fadeOut(tween(95, easing = FastOutLinearInEasing)) +
                            scaleOut(targetScale = 0.78f, animationSpec = tween(95, easing = FastOutLinearInEasing)))
                },
                label = "idleRightNotifMorph"
            ) { counts ->
                val missedCalls = counts.missedCalls
                val waCount = counts.waCount
                val igCount = counts.igCount
                val otherCount = counts.otherCount
                val torchActive = counts.torchActive
                val hotspotOnRight = counts.hotspotOnRight
                val locationOn = counts.locationOn
                val btActive = counts.btActive
                val saverActive = counts.saverActive
                val badgeCount = (if (missedCalls > 0) 1 else 0) +
                    (if (waCount > 0) 1 else 0) +
                    (if (igCount > 0) 1 else 0)

                when {
                    badgeCount >= 2 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (badgeCount >= 3) 2.dp else 3.dp)
                        ) {
                            if (missedCalls > 0) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PhoneMissed,
                                    contentDescription = "Missed Call",
                                    tint = Color(0xFFFF453A),
                                    modifier = Modifier.size(11.5.dp)
                                )
                            }
                            if (waCount > 0) {
                                WhatsAppIdleBadge(
                                    badgeSize = if (badgeCount >= 3) 14.dp else 16.dp,
                                    glyphSize = if (badgeCount >= 3) 8.5.dp else 10.dp
                                )
                            }
                            if (igCount > 0) {
                                InstagramIdleBadge(
                                    badgeSize = if (badgeCount >= 3) 14.dp else 16.dp,
                                    glyphSize = if (badgeCount >= 3) 8.5.dp else 10.dp
                                )
                            }
                            if (btActive) {
                                BluetoothIdleBadge(
                                    badgeSize = if (badgeCount >= 3) 13.5.dp else 15.dp,
                                    iconSize = if (badgeCount >= 3) 8.5.dp else 9.5.dp
                                )
                            } else if (locationOn) {
                                LocationIdleBadge(
                                    badgeSize = if (badgeCount >= 3) 13.5.dp else 15.dp,
                                    iconSize = if (badgeCount >= 3) 8.5.dp else 9.5.dp
                                )
                            }
                        }
                    }
                    missedCalls > 0 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.PhoneMissed,
                                    contentDescription = "Missed Call",
                                    tint = Color(0xFFFF453A),
                                    modifier = Modifier.size(13.dp)
                                )
                                if (missedCalls > 1) {
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "${missedCalls.coerceAtMost(9)}",
                                        color = Color(0xFFFF6961),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1
                                    )
                                }
                            }
                            if (locationOn) LocationIdleBadge()
                            if (btActive) BluetoothIdleBadge()
                        }
                    }
                    waCount > 0 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            WhatsAppIdleBadge(
                                badgeSize = 18.dp,
                                glyphSize = 11.5.dp
                            )
                            if (locationOn) LocationIdleBadge()
                            if (btActive) BluetoothIdleBadge()
                        }
                    }
                    igCount > 0 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            InstagramIdleBadge(
                                badgeSize = 18.dp,
                                glyphSize = 11.dp
                            )
                            if (locationOn) LocationIdleBadge()
                            if (btActive) BluetoothIdleBadge()
                        }
                    }
                    otherCount > 0 -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GeneralNotificationIdleBadge(
                                    badgeSize = if (otherCount > 1) 17.dp else 18.dp,
                                    glyphSize = if (otherCount > 1) 11.dp else 12.dp
                                )
                                if (otherCount > 1) {
                                    Spacer(Modifier.width(2.5.dp))
                                    Text(
                                        text = if (otherCount > 9) "9+" else "$otherCount",
                                        color = Color(0xFFE4E4EC),
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                        maxLines = 1
                                    )
                                }
                            }
                            if (locationOn) LocationIdleBadge()
                            if (btActive) BluetoothIdleBadge()
                        }
                    }
                    else -> {
                        val battColor = when {
                            status.batteryPercent <= 15 -> Color(0xFFFF453A)
                            saverActive || status.batteryPercent <= 25 -> Color(0xFFFF9F0A)
                            else -> AppleGreen
                        }
                        var extraRightUsed = 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                        ) {
                            if (torchActive && extraRightUsed < 2) {
                                extraRightUsed++
                                Box(
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x28FFD60A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.FlashlightOn,
                                        contentDescription = "Flashlight On",
                                        tint = Color(0xFFFFD60A),
                                        modifier = Modifier.size(9.5.dp)
                                    )
                                }
                            }
                            if (hotspotOnRight && extraRightUsed < 2) {
                                extraRightUsed++
                                Box(
                                    modifier = Modifier
                                        .size(15.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x2634D399)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WifiTethering,
                                        contentDescription = "Hotspot On",
                                        tint = Color(0xFF34D399),
                                        modifier = Modifier.size(9.5.dp)
                                    )
                                }
                            }
                            if (locationOn && extraRightUsed < 2) {
                                extraRightUsed++
                                LocationIdleBadge()
                            }
                            if (btActive && extraRightUsed < 2) {
                                extraRightUsed++
                                BluetoothIdleBadge()
                            }
                            Box(
                                modifier = Modifier.size(15.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                RingProgressIndicator(
                                    progress = status.batteryPercent / 100f,
                                    ringColor = battColor.copy(alpha = 0.88f),
                                    trackColor = Color.White.copy(alpha = 0.14f),
                                    strokeWidth = 1.9.dp,
                                    modifier = Modifier.size(14.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(battColor.copy(alpha = if (isScreenOn) 0.92f else 0.7f))
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

fun computeIdleNotifPeekHeightDp(
    itemCount: Int,
    totalUnread: Int,
    expandedItem: IdleNotificationPreview? = null
): Int {
    val shown = itemCount.coerceIn(1, 4)
    val overflowFooter = if (totalUnread > itemCount.coerceAtMost(8)) 20 else 0
    val expandedExtra = if (expandedItem != null && expandedItem.canInlineExpand) {
        val visibleMsgs = expandedItem.messages.takeLast(6)
        val messagesDp = if (visibleMsgs.size > 1) {
            val externalCount = visibleMsgs.asSequence()
                .map { it.sender.trim().lowercase() }
                .filter { it.isNotEmpty() && it != "you" && it != "me" }
                .distinct()
                .count()
            val isGroup = expandedItem.conversationTitle.isNotBlank() || externalCount > 1
            val runs = groupConsecutiveSenderRuns(visibleMsgs, isGroup)
            var sumDp = 0
            for (run in runs) {
                if (isGroup && run.sender.isNotBlank()) {
                    sumDp += 17
                }
                for ((idx, lineText) in run.lines.withIndex()) {
                    val lines = ((lineText.length + 31) / 32).coerceIn(1, 4)
                    sumDp += lines * 16 + if (idx > 0) 3 else 0
                }
            }
            sumDp + (runs.size - 1).coerceAtLeast(0) * 7
        } else {
            val lines = ((expandedItem.text.trim().length + 33) / 34).coerceIn(1, 7)
            lines * 16
        }
        // Inner transcript box padding(18) + spacedBy(7) + buttons(30) + outer bottom(10) + slack(4) = 69dp
        messagesDp + 69
    } else {
        0
    }
    // 22dp outer vertical padding + up to 36dp header + 6dp spacer + 2dp slack = 66dp chrome
    val rowsDp = 42 * shown + 6 * (shown - 1).coerceAtLeast(0)
    return (66 + rowsDp + expandedExtra + overflowFooter).coerceIn(114, 392)
}

@Immutable
private data class IdleRightBadgesKey(
    val missedCalls: Int,
    val waCount: Int,
    val igCount: Int,
    val otherCount: Int,
    val torchActive: Boolean,
    val hotspotOnRight: Boolean,
    val locationOn: Boolean,
    val btActive: Boolean,
    val saverActive: Boolean,
    val batteryBucket: Int
)

private fun formatRelativeNotifAge(postTimeMs: Long): String {
    if (postTimeMs <= 0L) return "now"
    val diffMs = (System.currentTimeMillis() - postTimeMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 1L -> "now"
        mins < 60L -> "${mins}m"
        hours < 24L -> "${hours}h"
        else -> "${hours / 24L}d"
    }
}

/**
 * Sleek expandable unread notification peek panel opened on single tap of the Idle capsule.
 * Summarizes notifications across WhatsApp, Instagram, Missed calls, and other apps cleanly.
 */
@Composable
fun IdleNotificationPeekContent(
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    status: IdleStatusSnapshot,
    hapticsEnabled: Boolean,
    expandedKey: String? = null,
    onToggleExpandItem: (String) -> Unit = {},
    onOpenItem: (IdleNotificationPreview) -> Unit,
    onDismissItem: (IdleNotificationPreview) -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val openedAtUptimeMs = remember { android.os.SystemClock.uptimeMillis() }
    val visibleItems = remember(status.unreadItems) { status.unreadItems.take(8) }
    val totalCount = maxOf(status.totalUnreadCount, status.unreadItems.size)
    val extraRemaining = (totalCount - visibleItems.size).coerceAtLeast(0)
    val listScrollState = rememberScrollState()
    LaunchedEffect(expandedKey, visibleItems.size) {
        if (expandedKey != null) {
            val idx = visibleItems.indexOfFirst { it.key == expandedKey }
            if (idx >= 2) {
                delay(70L)
                if (listScrollState.maxValue > 0) {
                    val targetPx = ((idx.toFloat() / (visibleItems.size - 1).coerceAtLeast(1)) * listScrollState.maxValue)
                        .toInt()
                        .coerceIn(0, listScrollState.maxValue)
                    listScrollState.animateScrollTo(targetPx)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp)
    ) {
        CutoutSplitRow(
            cutoutBounds = cutoutBounds,
            pillShiftXDp = 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight.coerceAtLeast(28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                    onClose()
                },
            horizontalPadding = 4.dp,
            leftContent = {
                val dotColor = if (status.missedCallCount > 0) Color(0xFFFF453A) else AppleGreen
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(dotColor.copy(alpha = 0.24f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$totalCount Unread",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F1F26))
                        .clickable {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color(0xFFA1A1AA),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        )

        Spacer(Modifier.height(6.dp))

        if (visibleItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "All caught up",
                    color = Color(0xFFA1A1AA),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(listScrollState),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                visibleItems.forEach { item ->
                    key(item.key) {
                        val pkgLower = item.packageName.lowercase()
                        val isWa = pkgLower.contains("whatsapp")
                        val isIg = pkgLower.contains("instagram")
                        val itemBmp = remember(item.key) { IdleStatusRepository.getPreviewIcon(item.key) }
                        val safeIcon = rememberSafeImageBitmap(itemBmp)

                        val revealAnim = remember(item.key) { Animatable(0f) }
                        val dragOffsetX = remember(item.key) { Animatable(0f) }
                        var isDismissing by remember(item.key) { mutableFloatStateOf(0f) }
                        val rowInteraction = remember { MutableInteractionSource() }
                        val isRowPressed by rowInteraction.collectIsPressedAsState()
                        val pressScale by animateFloatAsState(
                            targetValue = if (isRowPressed) 0.975f else 1f,
                            animationSpec = spring(dampingRatio = 0.80f, stiffness = 620f),
                            label = "idleNotifPressScale"
                        )

                        LaunchedEffect(item.key) {
                            revealAnim.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                            )
                        }

                        val isRowExpanded = expandedKey == item.key && item.canInlineExpand
                        val chevronDeg by animateFloatAsState(
                            targetValue = if (isRowExpanded) 90f else 0f,
                            animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f),
                            label = "idleNotifChevron"
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val p = revealAnim.value.coerceIn(0f, 1.05f)
                                    val swipeFade = (1f - (abs(dragOffsetX.value) / (110f * density))).coerceIn(0.25f, 1f)
                                    alpha = p.coerceIn(0f, 1f) * swipeFade * (1f - isDismissing)
                                    translationY = (1f - p) * (10f * density)
                                    translationX = dragOffsetX.value
                                    val s = (0.93f + 0.07f * p) * pressScale
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isRowExpanded) Color(0xFF171A24) else Color(0xFF13151D))
                                .border(
                                    0.65.dp,
                                    if (isRowExpanded) Color(0x2EFFFFFF) else Color(0x16FFFFFF),
                                    RoundedCornerShape(16.dp)
                                )
                                .pointerInput(item.key) {
                                    val dismissThresholdPx = 56f * density
                                    detectHorizontalDragGestures(
                                        onDragEnd = {
                                            scope.launch {
                                                if (abs(dragOffsetX.value) >= dismissThresholdPx) {
                                                    val targetX = if (dragOffsetX.value >= 0f) 240f * density else -240f * density
                                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                                    dragOffsetX.animateTo(targetX, tween(110, easing = FastOutLinearInEasing))
                                                    isDismissing = 1f
                                                    onDismissItem(item)
                                                } else {
                                                    dragOffsetX.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = 540f))
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            scope.launch {
                                                dragOffsetX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 540f))
                                            }
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            scope.launch {
                                                dragOffsetX.snapTo(dragOffsetX.value + dragAmount)
                                            }
                                        }
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(42.dp)
                                    .clickable(
                                        interactionSource = rowInteraction,
                                        indication = null
                                    ) {
                                        if (android.os.SystemClock.uptimeMillis() - openedAtUptimeMs < 280L) {
                                            onClose()
                                            return@clickable
                                        }
                                        if (item.canInlineExpand) {
                                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                            onToggleExpandItem(item.key)
                                        } else {
                                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                            val pi = IdleStatusRepository.getPreviewIntent(item.key)
                                            com.islandx.app.feature.common.AppLaunchHelper.launchApp(
                                                context = context,
                                                pendingIntent = pi,
                                                packageName = item.packageName
                                            )
                                            onOpenItem(item)
                                        }
                                    }
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                when {
                                    item.isMissedCall -> {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(Color(0x28FF453A)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PhoneMissed,
                                                contentDescription = "Missed Call",
                                                tint = Color(0xFFFF453A),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    isWa -> WhatsAppIdleBadge(badgeSize = 26.dp, glyphSize = 15.dp)
                                    isIg -> InstagramIdleBadge(badgeSize = 26.dp, glyphSize = 14.5.dp)
                                    safeIcon != null -> {
                                        Image(
                                            bitmap = safeIcon,
                                            contentDescription = item.appName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                        )
                                    }
                                    else -> {
                                        GeneralNotificationIdleBadge(badgeSize = 26.dp, glyphSize = 15.dp)
                                    }
                                }

                                Spacer(Modifier.width(9.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f, fill = false),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.title,
                                                color = Color(0xFFF8FAFC),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (item.messageCount > 1) {
                                                Spacer(Modifier.width(5.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(Color(0xFF1F2433))
                                                        .border(0.5.dp, Color(0x18FFFFFF), RoundedCornerShape(5.dp))
                                                        .padding(horizontal = 5.dp, vertical = 0.5.dp)
                                                ) {
                                                    Text(
                                                        text = "${item.messageCount}",
                                                        color = Color(0xFFCBD5E1),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        val metaText = if (item.accountHandle.isNotBlank()) {
                                            "@${item.accountHandle} · ${formatRelativeNotifAge(item.postTimeMs)}"
                                        } else {
                                            "${item.appName} · ${formatRelativeNotifAge(item.postTimeMs)}"
                                        }
                                        Text(
                                            text = metaText,
                                            color = Color(0xFF6B7280),
                                            fontSize = 9.5.sp,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!isRowExpanded) {
                                        Text(
                                            text = item.text,
                                            color = Color(0xFFB4B4BC),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Spacer(Modifier.width(4.dp))

                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = if (item.canInlineExpand) "Expand Messages" else null,
                                    tint = if (isRowExpanded) Color.White else Color(0xFF64646E),
                                    modifier = Modifier
                                        .size(14.dp)
                                        .graphicsLayer { rotationZ = chevronDeg }
                                )
                            }

                            AnimatedVisibility(
                                visible = isRowExpanded,
                                enter = fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                                    expandVertically(
                                        animationSpec = spring(dampingRatio = 0.88f, stiffness = 460f),
                                        expandFrom = Alignment.Top
                                    ),
                                exit = fadeOut(tween(110, easing = FastOutLinearInEasing)) +
                                    shrinkVertically(
                                        animationSpec = spring(dampingRatio = 0.90f, stiffness = 500f),
                                        shrinkTowards = Alignment.Top
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    val threadList = item.messages.takeLast(6)
                                    val externalSendersCount = threadList.asSequence()
                                        .map { it.sender.trim().lowercase() }
                                        .filter { it.isNotEmpty() && it != "you" && it != "me" }
                                        .distinct()
                                        .count()
                                    val isGroup = item.conversationTitle.isNotBlank() || externalSendersCount > 1

                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF0C0E13))
                                            .border(0.55.dp, Color(0x14FFFFFF), RoundedCornerShape(12.dp))
                                            .padding(horizontal = 11.dp, vertical = 9.dp),
                                        verticalArrangement = Arrangement.spacedBy(if (isGroup) 7.dp else 4.dp)
                                    ) {
                                        if (threadList.size > 1) {
                                            val runs = remember(threadList, isGroup) {
                                                groupConsecutiveSenderRuns(threadList, showSender = true)
                                            }
                                            runs.forEach { run ->
                                                val textColor = if (run.includesLatest) Color(0xFFF8FAFC) else Color(0xFFCBD5E1)
                                                val cleanRunSender = run.sender.trim()
                                                val isSelfRun = cleanRunSender.equals("You", ignoreCase = true) ||
                                                    cleanRunSender.equals("Me", ignoreCase = true)

                                                if (isGroup && cleanRunSender.isNotBlank()) {
                                                    val railColor = senderHighlightColor(cleanRunSender)
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(IntrinsicSize.Min),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(2.dp)
                                                                .fillMaxHeight()
                                                                .clip(RoundedCornerShape(1.dp))
                                                                .background(railColor.copy(alpha = if (run.includesLatest) 0.85f else 0.50f))
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Column(
                                                            modifier = Modifier.weight(1f),
                                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                                        ) {
                                                            Text(
                                                                text = cleanRunSender,
                                                                color = railColor,
                                                                fontSize = 10.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                letterSpacing = 0.1.sp,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            run.lines.forEach { lineText ->
                                                                Text(
                                                                    text = lineText,
                                                                    color = textColor,
                                                                    fontSize = 11.5.sp,
                                                                    lineHeight = 16.sp,
                                                                    maxLines = 4,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                } else {
                                                    // 1-on-1 DM: never repeat partner's name; subtle label only if user replied ("You")
                                                    Column(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                                    ) {
                                                        if (isSelfRun) {
                                                            Text(
                                                                text = "You",
                                                                color = Color(0xFF94A3B8),
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold
                                                            )
                                                        }
                                                        run.lines.forEach { lineText ->
                                                            Text(
                                                                text = lineText,
                                                                color = if (isSelfRun) Color(0xFFCBD5E1) else textColor,
                                                                fontSize = 11.5.sp,
                                                                lineHeight = 16.sp,
                                                                maxLines = 4,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Text(
                                                text = item.text,
                                                color = Color(0xFFF1F5F9),
                                                fontSize = 12.sp,
                                                lineHeight = 16.5.sp,
                                                maxLines = 7,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(30.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF212430))
                                                .border(0.6.dp, Color(0x22FFFFFF), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                                    val pi = IdleStatusRepository.getPreviewIntent(item.key)
                                                    com.islandx.app.feature.common.AppLaunchHelper.launchApp(
                                                        context = context,
                                                        pendingIntent = pi,
                                                        packageName = item.packageName
                                                    )
                                                    onOpenItem(item)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Open ${item.appName}",
                                                color = Color(0xFFF8FAFC),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .height(30.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color(0xFF1C161B))
                                                .border(0.6.dp, Color(0x28FF453A), RoundedCornerShape(10.dp))
                                                .clickable {
                                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                                    onDismissItem(item)
                                                }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Clear",
                                                color = Color(0xFFFCA5A5),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (extraRemaining > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "+$extraRemaining more notification${if (extraRemaining > 1) "s" else ""}",
                    color = Color(0xFF8E8E95),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

/**
 * Compact expanded Flashlight control card opened directly when user taps Idle while Torch is active.
 */
@Composable
fun TorchControlExpandedContent(
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    hapticsEnabled: Boolean,
    onTurnOffTorch: () -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    val amber = Color(0xFFFFD60A)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        CutoutSplitRow(
            cutoutBounds = cutoutBounds,
            pillShiftXDp = 0f,
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight.coerceAtLeast(26.dp)),
            horizontalPadding = 2.dp,
            leftContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = amber,
                        modifier = Modifier.size(13.5.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Torch",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1F1F26))
                        .clickable {
                            performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                            onClose()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color(0xFFA1A1AA),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF15151C))
                .border(0.75.dp, amber.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
                .clickable {
                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                    onTurnOffTorch()
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(amber.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FlashlightOn,
                        contentDescription = null,
                        tint = amber,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Flashlight Active",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tap to turn off",
                        color = Color(0xFF9E9EA8),
                        fontSize = 11.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(amber)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Turn Off",
                    color = Color.Black,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
