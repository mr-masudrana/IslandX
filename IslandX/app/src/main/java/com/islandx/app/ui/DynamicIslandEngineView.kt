package com.islandx.app.ui

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.islandx.app.engine.ActivityKind
import com.islandx.app.engine.ArcSwitcherState
import com.islandx.app.engine.CallState
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.DropShelfState
import com.islandx.app.engine.EdgeScrubberSide
import com.islandx.app.engine.EdgeScrubberState
import com.islandx.app.engine.IdleNotificationPreview
import com.islandx.app.engine.IdlePeekState
import com.islandx.app.engine.IdleStatusRepository
import com.islandx.app.engine.IdleStatusSnapshot
import com.islandx.app.engine.IslandActivity
import com.islandx.app.engine.IslandController
import com.islandx.app.engine.MediaActionBridge
import com.islandx.app.engine.QuickDialState
import com.islandx.app.engine.RingerModeStatus
import com.islandx.app.engine.TorchControlState
import com.islandx.app.engine.UiMode
import com.islandx.app.feature.calls.QuickCallContact
import com.islandx.app.feature.calls.QuickCallMode
import com.islandx.app.feature.calls.WhatsAppQuickCallHelper
import com.islandx.app.feature.common.ImageUtils
import com.islandx.app.feature.motion.GyroMotionTracker
import com.islandx.app.feature.notifications.NotificationExtractor
import com.islandx.app.feature.shelf.ShelfItem
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.switcher.SwitchAppInfo
import com.islandx.app.feature.utilities.BuiltInUtilitiesManager
import com.islandx.app.state.IslandAppearanceSettings
import com.islandx.app.state.IslandDimensions
import com.islandx.app.state.IslandTheme
import com.islandx.app.state.MediaAmbientMode
import com.islandx.app.ui.cards.AppSwitcherArcContent
import com.islandx.app.ui.cards.BluetoothDualWingContent
import com.islandx.app.ui.cards.CallDualWingContent
import com.islandx.app.ui.cards.ChargingDualWingContent
import com.islandx.app.ui.cards.DropShelfContent
import com.islandx.app.ui.cards.EdgeScrubberContent
import com.islandx.app.ui.cards.GenericDualWingContent
import com.islandx.app.ui.cards.IdleAmbientDualWingContent
import com.islandx.app.ui.cards.IdleNotificationPeekContent
import com.islandx.app.ui.cards.IncomingCallBannerContent
import com.islandx.app.ui.cards.LiveActivityDropdownContent
import com.islandx.app.ui.cards.LiveActivityDualWingContent
import com.islandx.app.ui.cards.MediaDropdownContent
import com.islandx.app.ui.cards.MediaDualWingContent
import com.islandx.app.ui.cards.NotificationDropdownContent
import com.islandx.app.ui.cards.NotificationDualWingContent
import com.islandx.app.ui.cards.OngoingCallDropdownContent
import com.islandx.app.ui.cards.QuickDialDockContent
import com.islandx.app.ui.cards.QuickDialGalaxyBackdrop
import com.islandx.app.ui.cards.ScannerLaunchDualWingContent
import com.islandx.app.ui.cards.TimerDropdownContent
import com.islandx.app.ui.cards.TimerDualWingContent
import com.islandx.app.ui.cards.TorchControlExpandedContent
import com.islandx.app.ui.cards.computeIdleNotifPeekHeightDp
import com.islandx.app.ui.cards.formatCompactNotificationPreview
import com.islandx.app.ui.cards.formatCompactNotificationSender
import com.islandx.app.ui.cards.groupConsecutiveSenderRuns
import com.islandx.app.ui.components.DetachedMinimalBubble
import com.islandx.app.ui.components.GlowModeBackdrop
import com.islandx.app.ui.components.IslandCarouselDots
import com.islandx.app.ui.components.launchActivityApp
import com.islandx.app.ui.components.performIslandHaptic
import com.islandx.app.ui.components.rememberSafeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class SpecialIslandSlot {
    NONE,
    QUICK_DIAL,
    APP_ARC,
    DROP_SHELF,
    EDGE_SCRUBBER,
    IDLE_NOTIFS,
    TORCH_CONTROL
}

@Immutable
private data class IslandRenderKey(
    val activityId: String,
    val kind: ActivityKind?,
    val uiMode: UiMode,
    val callState: CallState?,
    val specialSlot: SpecialIslandSlot,
    val isRedacted: Boolean = false
)

private class DynamicPillShape(
    private val cornerPxProvider: Density.(Size) -> Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val maxR = minOf(size.width, size.height) / 2f
        val r = density.cornerPxProvider(size).coerceIn(0f, maxR)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, r, r))
    }
}

private fun rubberBand(deltaDp: Float, limitDp: Float): Float {
    val absD = abs(deltaDp)
    if (absD <= 0.001f || limitDp <= 0.001f) return 0f
    val sign = if (deltaDp >= 0f) 1f else -1f
    return sign * (limitDp * absD) / (limitDp + absD * 0.55f)
}

private fun smoothStep01(edge0: Float, edge1: Float, x: Float): Float {
    val span = edge1 - edge0
    if (span <= 0.0001f) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun lerpScalar(start: Float, end: Float, fraction: Float): Float {
    return start + (end - start) * fraction
}

// Continuous C1 curves guaranteed identical in both IN and OUT directions (zero mid-flight snap)
private fun computeWidthFraction(p: Float): Float = smoothStep01(0.0f, 0.90f, p)

private fun computeHeightFraction(p: Float): Float = smoothStep01(0.10f, 1.0f, p)

private fun computeContentPunchAlpha(p: Float): Float = 1f - smoothStep01(0.04f, 0.44f, p)

private fun computeOuterPunchAlpha(p: Float): Float = 1f - smoothStep01(0.86f, 1.0f, p)

private fun computeElasticWidthDelta(
    isQuickDialDragging: Boolean,
    quickDialDyDp: Float,
    effectiveExpanded: Boolean,
    smoothDragY: Float
): Float {
    return when {
        isQuickDialDragging -> -rubberBand((-quickDialDyDp).coerceAtLeast(0f), 28f) * 0.25f
        !effectiveExpanded -> rubberBand(smoothDragY.coerceAtLeast(0f), 26f) * 0.75f
        else -> {
            val pullUp = rubberBand((-smoothDragY).coerceAtLeast(0f), 44f)
            val stretchDown = rubberBand(smoothDragY.coerceAtLeast(0f), 18f)
            -(pullUp * 0.32f) + stretchDown * 0.25f
        }
    }
}

private fun computeElasticHeightDelta(
    isQuickDialDragging: Boolean,
    quickDialDyDp: Float,
    effectiveExpanded: Boolean,
    smoothDragY: Float
): Float {
    return when {
        isQuickDialDragging -> -rubberBand((-quickDialDyDp).coerceAtLeast(0f), 28f) * 0.55f
        !effectiveExpanded -> rubberBand(smoothDragY.coerceAtLeast(0f), 26f) * 1.15f
        else -> {
            val pullUp = rubberBand((-smoothDragY).coerceAtLeast(0f), 44f)
            val stretchDown = rubberBand(smoothDragY.coerceAtLeast(0f), 18f)
            -(pullUp * 0.82f) + stretchDown * 0.75f
        }
    }
}

private fun computeDragOffsetY(
    isQuickDialDragging: Boolean,
    quickDialDyDp: Float,
    effectiveExpanded: Boolean,
    smoothDragY: Float
): Float {
    return when {
        isQuickDialDragging -> -(rubberBand((-quickDialDyDp).coerceAtLeast(0f), 28f) * 0.12f).coerceAtMost(4f)
        !effectiveExpanded -> rubberBand(smoothDragY.coerceAtLeast(0f), 26f) * 0.22f
        else -> -(rubberBand((-smoothDragY).coerceAtLeast(0f), 44f) * 0.12f).coerceAtMost(4f)
    }
}

fun shouldEnableLiquidGlow(
    isActiveSurface: Boolean,
    idleUnreadCount: Int,
    theme: IslandTheme,
    adaptiveGlow: Boolean,
    flowScale: Float
): Boolean {
    if (flowScale <= 0.01f) return false
    val hasIdleNotification = !isActiveSurface && idleUnreadCount > 0
    if (!isActiveSurface && !hasIdleNotification) return false
    if (theme == IslandTheme.STEALTH && !isActiveSurface) return false
    return theme == IslandTheme.AURORA || (adaptiveGlow && theme != IslandTheme.CLASSIC)
}

data class CompactNotificationGeometry(
    val widthDp: Float,
    val shiftXDp: Float
)

fun computeCompactNotificationGeometry(
    activity: IslandActivity,
    scale: Float,
    minIdleWidthDp: Int = 64,
    isRedacted: Boolean = false,
    cutoutClearDp: Float = 36f
): CompactNotificationGeometry {
    val clampedScale = scale.coerceIn(0.84f, 1.22f)
    val payload = activity.content.notificationPayload
    val hasOtp = !isRedacted && payload?.otpCode != null
    val otpCode = payload?.otpCode.orEmpty()
    val compactSource = if (hasOtp) {
        payload?.otpProvider?.takeIf { it.isNotBlank() }
            ?: payload?.senderName?.let { NotificationExtractor.sanitizeSenderLabel(it) }?.takeIf { it.isNotBlank() }
            ?: NotificationExtractor.sanitizeSenderLabel(activity.content.title).ifBlank { activity.content.appName }
    } else {
        payload?.senderName?.let { NotificationExtractor.sanitizeSenderLabel(it) }?.takeIf { it.isNotBlank() }
            ?: NotificationExtractor.sanitizeSenderLabel(activity.content.title).ifBlank { activity.content.appName }
    }
    val cleanCompactSender = formatCompactNotificationSender(compactSource)
        .ifBlank { activity.content.appName.take(10) }
    val rawMsg = formatCompactNotificationPreview(
        rawText = activity.content.subtitle,
        rawSender = compactSource,
        compactSender = cleanCompactSender,
        fallbackTitle = activity.content.title
    )

    val senderLen = if (isRedacted) {
        activity.content.appName.trim().ifEmpty { "Alert" }.length.coerceIn(4, 10)
    } else {
        cleanCompactSender.length.coerceIn(2, 10)
    }
    val leftWingDp = (22f + (senderLen * 5.6f)).coerceIn(36f, 76f)

    val rightWingDp = when {
        isRedacted -> 72f
        hasOtp -> (otpCode.length.coerceIn(4, 10) * 8.6f + 12f).coerceIn(56f, 98f)
        rawMsg.isEmpty() -> 16f
        else -> (rawMsg.length.coerceIn(2, 18) * 5.5f).coerceIn(16f, 96f)
    }

    val safeCutoutDp = (cutoutClearDp + 2f).coerceIn(30f, 50f)
    val wingMax = maxOf(leftWingDp, rightWingDp)
    val unscaledWidth = 2f * wingMax + safeCutoutDp + 16f
    val minActive = maxOf(minIdleWidthDp + 16f, 142f)
    val maxActive = if (hasOtp) 280f else 262f
    // Strict punch-hole symmetry (shiftXDp = 0f) so compact alert sits cleanly centered
    return CompactNotificationGeometry(
        widthDp = (unscaledWidth * clampedScale).coerceIn(minActive, maxActive),
        shiftXDp = 0f
    )
}

fun computeCompactNotificationWidthDp(
    activity: IslandActivity,
    scale: Float,
    minIdleWidthDp: Int = 64,
    isRedacted: Boolean = false,
    cutoutClearDp: Float = 36f
): Float {
    return computeCompactNotificationGeometry(
        activity = activity,
        scale = scale,
        minIdleWidthDp = minIdleWidthDp,
        isRedacted = isRedacted,
        cutoutClearDp = cutoutClearDp
    ).widthDp
}

fun computeCompactPillWidthDp(
    kind: ActivityKind,
    scale: Float,
    minIdleWidthDp: Int = 64,
    activityId: String = "",
    activity: IslandActivity? = null,
    isRedacted: Boolean = false,
    cutoutClearDp: Float = 36f
): Float {
    if (kind == ActivityKind.NOTIFICATION && activity != null) {
        return computeCompactNotificationWidthDp(
            activity = activity,
            scale = scale,
            minIdleWidthDp = minIdleWidthDp,
            isRedacted = isRedacted,
            cutoutClearDp = cutoutClearDp
        )
    }
    val clampedScale = scale.coerceIn(0.75f, 1.30f)
    val isBluetoothCompact = kind == ActivityKind.SYSTEM_EVENT && activityId == "system_bluetooth"
    val base = when {
        isBluetoothCompact -> (98f * clampedScale.coerceIn(0.92f, 1.08f)).coerceIn(92f, 108f)
        kind == ActivityKind.CALL -> (142f * clampedScale.coerceIn(0.88f, 1.18f)).coerceIn(132f, 176f)
        kind == ActivityKind.MEDIA -> (176f * clampedScale.coerceIn(0.88f, 1.22f)).coerceIn(158f, 224f)
        kind == ActivityKind.SYSTEM_EVENT -> (168f * clampedScale.coerceIn(0.88f, 1.20f)).coerceIn(150f, 212f)
        kind == ActivityKind.CHARGING -> (96f * clampedScale.coerceIn(0.94f, 1.16f)).coerceIn(94f, 118f)
        kind == ActivityKind.LIVE_ACTIVITY && activity?.content?.livePayload?.isTransfer == true ->
            (204f * clampedScale.coerceIn(0.88f, 1.18f)).coerceIn(182f, 248f)
        kind == ActivityKind.LIVE_ACTIVITY -> (188f * clampedScale.coerceIn(0.85f, 1.22f)).coerceIn(164f, 240f)
        kind == ActivityKind.NOTIFICATION -> (238f * clampedScale).coerceIn(196f, 320f)
        else -> (170f * clampedScale.coerceIn(0.88f, 1.20f)).coerceIn(150f, 214f)
    }
    val extra = when {
        kind == ActivityKind.CHARGING || isBluetoothCompact -> 6f
        kind == ActivityKind.CALL -> 10f
        else -> 18f
    }
    val minActiveWidth = (minIdleWidthDp + extra).coerceAtMost(280f)
    return maxOf(base, minActiveWidth)
}

private data class PillSlotGeometry(
    val width: Dp,
    val height: Dp,
    val radius: Dp,
    val shiftXDp: Float = 0f
)

private fun resolvePillSlotGeometry(
    activity: IslandActivity?,
    uiMode: UiMode,
    callState: CallState?,
    specialSlot: SpecialIslandSlot,
    specialCount: Int,
    showInlineReplyBox: Boolean,
    isRedacted: Boolean,
    showIdleAmbientStatus: Boolean,
    idleStatus: IdleStatusSnapshot,
    isCalibrating: Boolean,
    dimensions: IslandDimensions,
    compactScale: Float,
    cutoutClearDp: Float = 36f,
    hasCarouselDots: Boolean = false,
    idlePeekExpandedKey: String? = null,
    screenWidthDp: Int = 392
): PillSlotGeometry {
    val maxExpandedWidthDp = (screenWidthDp - 16).coerceIn(272, 352)
    return when {
        specialSlot == SpecialIslandSlot.QUICK_DIAL -> PillSlotGeometry(
            width = maxExpandedWidthDp.dp,
            height = 128.dp,
            radius = (dimensions.cornerRadius + 14).dp.coerceIn(24.dp, 30.dp)
        )
        specialSlot == SpecialIslandSlot.APP_ARC -> PillSlotGeometry(
            width = AppSwitcherHelper.computeArcWidthDp(specialCount)
                .coerceAtMost(maxExpandedWidthDp).dp,
            height = 138.dp,
            radius = (dimensions.cornerRadius + 14).dp.coerceIn(24.dp, 30.dp)
        )
        specialSlot == SpecialIslandSlot.DROP_SHELF -> {
            val visibleRows = specialCount.coerceIn(0, 3)
            val h = if (visibleRows == 0) 110 else (80 + visibleRows * 42)
            PillSlotGeometry(
                width = maxExpandedWidthDp.dp,
                height = h.dp,
                radius = (dimensions.cornerRadius + 14).dp.coerceIn(24.dp, 30.dp)
            )
        }
        specialSlot == SpecialIslandSlot.EDGE_SCRUBBER -> PillSlotGeometry(
            width = maxExpandedWidthDp.dp,
            height = 114.dp,
            radius = (dimensions.cornerRadius + 13).dp.coerceIn(24.dp, 28.dp)
        )
        specialSlot == SpecialIslandSlot.IDLE_NOTIFS -> {
            val expandedItem = idleStatus.unreadItems.take(8).firstOrNull { it.key == idlePeekExpandedKey }
            PillSlotGeometry(
                width = maxExpandedWidthDp.dp,
                height = computeIdleNotifPeekHeightDp(specialCount, idleStatus.totalUnreadCount, expandedItem).dp,
                radius = (dimensions.cornerRadius + 14).dp.coerceIn(24.dp, 30.dp)
            )
        }
        specialSlot == SpecialIslandSlot.TORCH_CONTROL -> PillSlotGeometry(
            width = maxExpandedWidthDp.dp,
            height = 108.dp,
            radius = (dimensions.cornerRadius + 14).dp.coerceIn(24.dp, 28.dp)
        )
        activity == null -> {
            val h = dimensions.idleHeight.dp
            val w = IdleStatusRepository.computeIdlePillWidthDp(
                baseIdleWidthDp = dimensions.idleWidth,
                showIdleAmbientStatus = showIdleAmbientStatus,
                status = idleStatus,
                isCalibrating = isCalibrating
            ).dp
            PillSlotGeometry(
                width = w,
                height = h,
                radius = dimensions.cornerRadius.dp.coerceIn(6.dp, h / 2)
            )
        }
        uiMode == UiMode.EXPANDED -> {
            val isIncomingCall = activity.kind == ActivityKind.CALL && callState == CallState.INCOMING
            val notifSize = if (activity.kind == ActivityKind.NOTIFICATION) {
                computeExpandedNotificationSizeDp(
                    activity = activity,
                    showInlineReplyBox = showInlineReplyBox,
                    isRedacted = isRedacted,
                    screenWidthDp = screenWidthDp
                )
            } else {
                null
            }
            val baseHeightDp = notifSize?.heightDp ?: computeExpandedHeightDp(
                activity = activity,
                showInlineReplyBox = showInlineReplyBox,
                isRedacted = isRedacted,
                screenWidthDp = screenWidthDp
            )
            val carouselExtraDp = if (hasCarouselDots) 12 else 0
            PillSlotGeometry(
                width = (notifSize?.widthDp ?: maxExpandedWidthDp).dp,
                height = (baseHeightDp + carouselExtraDp).dp,
                radius = when {
                    isIncomingCall -> 36.dp
                    activity.kind == ActivityKind.NOTIFICATION -> (dimensions.cornerRadius + 14).dp.coerceIn(22.dp, 28.dp)
                    else -> (dimensions.cornerRadius + 16).dp.coerceIn(24.dp, 34.dp)
                }
            )
        }
        else -> if (activity.kind == ActivityKind.NOTIFICATION) {
            val geo = computeCompactNotificationGeometry(
                activity = activity,
                scale = compactScale,
                minIdleWidthDp = dimensions.idleWidth,
                isRedacted = isRedacted,
                cutoutClearDp = cutoutClearDp
            )
            PillSlotGeometry(
                width = geo.widthDp.dp,
                height = 32.dp,
                radius = (dimensions.cornerRadius + 2).dp.coerceIn(12.dp, 16.dp),
                shiftXDp = geo.shiftXDp
            )
        } else {
            PillSlotGeometry(
                width = computeCompactPillWidthDp(
                    kind = activity.kind,
                    scale = compactScale,
                    minIdleWidthDp = dimensions.idleWidth,
                    activityId = activity.id,
                    activity = activity,
                    isRedacted = isRedacted,
                    cutoutClearDp = cutoutClearDp
                ).dp,
                height = 32.dp,
                radius = (dimensions.cornerRadius + 2).dp.coerceIn(12.dp, 16.dp)
            )
        }
    }
}

private data class ExpandedNotificationSizeDp(
    val widthDp: Int,
    val heightDp: Int
)

private fun estimateNotificationTextLines(text: String, charsPerLine: Int, maxLines: Int): Int {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return 0
    val safePerLine = charsPerLine.coerceAtLeast(16)
    var lines = 0
    for (segment in trimmed.split('\n')) {
        val len = segment.trim().length
        lines += if (len <= safePerLine) 1 else ((len + safePerLine - 1) / safePerLine)
        if (lines >= maxLines) return maxLines
    }
    return lines.coerceIn(1, maxLines)
}

private fun computeExpandedNotificationSizeDp(
    activity: IslandActivity,
    showInlineReplyBox: Boolean,
    isRedacted: Boolean = false,
    screenWidthDp: Int = 392
): ExpandedNotificationSizeDp {
    val widthDp = (screenWidthDp - 16).coerceIn(272, 352)
    if (isRedacted) {
        return ExpandedNotificationSizeDp(widthDp = widthDp, heightDp = 96)
    }
    val payload = activity.content.notificationPayload
    val subtitle = activity.content.subtitle.trim()
    val messages = payload?.messages.orEmpty()
    val hasOtp = payload?.otpCode != null
    val hasReply = payload?.replyRemoteInput != null && payload.replyActionIntent != null
    val hasQuickActions = payload?.quickActions?.isNotEmpty() == true
    val isMultiThread = !showInlineReplyBox && messages.size > 1
    val bodyDp: Int
    if (isMultiThread) {
        val visible = messages.takeLast(6)
        val isGroup = payload?.conversationTitle?.isNotBlank() == true ||
            visible.asSequence()
                .map { it.sender.trim().lowercase() }
                .filter { it.isNotEmpty() && it != "you" && it != "me" }
                .distinct()
                .count() > 1
        val runs = groupConsecutiveSenderRuns(visible, isGroup)
        val charsPerLine = ((widthDp - 52) / 6.5f).roundToInt().coerceIn(30, 46)
        var listDp = 0
        for (idx in runs.indices) {
            val run = runs[idx]
            if (isGroup && run.sender.isNotBlank()) listDp += 17
            for (lIdx in run.lines.indices) {
                val lines = estimateNotificationTextLines(run.lines[lIdx], charsPerLine, maxLines = 4).coerceAtLeast(1)
                listDp += lines * 17 + if (lIdx > 0) 2 else 0
            }
            if (idx > 0) listDp += 6
        }
        val clampedListDp = listDp.coerceIn(22, 180)
        bodyDp = 34 + 6 + clampedListDp
    } else {
        val charsPerLine = ((widthDp - 88) / 6.5f).roundToInt().coerceIn(30, 44)
        val msgLines = when {
            subtitle.isBlank() -> 0
            showInlineReplyBox -> 1
            else -> estimateNotificationTextLines(subtitle, charsPerLine, maxLines = 10)
        }
        val textColDp = 22 + if (msgLines > 0) (3 + (msgLines * 18).coerceAtMost(172)) else 0
        bodyDp = maxOf(40, textColDp)
    }

    val otpDp = if (hasOtp) 43 else 0
    val actionDp = if (hasReply || hasQuickActions || (showInlineReplyBox && hasReply)) 41 else 0
    return ExpandedNotificationSizeDp(
        widthDp = widthDp,
        heightDp = (55 + bodyDp + otpDp + actionDp).coerceIn(96, 368)
    )
}

fun computeExpandedNotificationWidthDp(
    activity: IslandActivity,
    showInlineReplyBox: Boolean,
    isRedacted: Boolean = false,
    screenWidthDp: Int = 392
): Int {
    val widthDp = (screenWidthDp - 16).coerceIn(272, 352)
    if (activity.kind != ActivityKind.NOTIFICATION) return widthDp
    return computeExpandedNotificationSizeDp(activity, showInlineReplyBox, isRedacted, screenWidthDp).widthDp
}

fun computeExpandedHeightDp(
    activity: IslandActivity,
    showInlineReplyBox: Boolean,
    isRedacted: Boolean = false,
    screenWidthDp: Int = 392
): Int {
    val livePayload = activity.content.livePayload
    val liveHasActions = activity.kind == ActivityKind.LIVE_ACTIVITY &&
        livePayload?.actions?.isNotEmpty() == true
    val liveHasStepper = activity.kind == ActivityKind.LIVE_ACTIVITY &&
        livePayload?.isRideOrDelivery == true &&
        livePayload.stageIndex != null
    val mediaHasDuration = activity.kind == ActivityKind.MEDIA &&
        (activity.content.mediaPayload?.durationMs ?: 0L) > 0L

    return when (activity.kind) {
        ActivityKind.CALL -> if (activity.content.callPayload?.callState == CallState.INCOMING) 72 else 158
        ActivityKind.TIMER -> 158
        ActivityKind.MEDIA -> if (mediaHasDuration) 186 else 162
        ActivityKind.NOTIFICATION -> computeExpandedNotificationSizeDp(
            activity = activity,
            showInlineReplyBox = showInlineReplyBox,
            isRedacted = isRedacted,
            screenWidthDp = screenWidthDp
        ).heightDp
        ActivityKind.LIVE_ACTIVITY -> when {
            liveHasActions && liveHasStepper -> 174
            liveHasActions -> 156
            liveHasStepper -> 146
            else -> 128
        }
        else -> 124
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandEngineView(
    primaryActivity: IslandActivity?,
    secondaryActivity: IslandActivity?,
    uiMode: UiMode,
    dimensions: IslandDimensions,
    appearance: IslandAppearanceSettings,
    cutoutBounds: CutoutBounds,
    isCalibrating: Boolean,
    targetVisible: Boolean,
    isScreenOn: Boolean,
    isHardwareScreenOn: Boolean = isScreenOn,
    wakeEpoch: Int = 0,
    idleStatus: IdleStatusSnapshot = IdleStatusSnapshot(),
    isDeviceLocked: Boolean = false,
    isInputFocused: Boolean,
    animatorScale: Float,
    externalPressed: Boolean = false,
    externalTouchNorm: Offset? = null,
    externalDragXDp: Float = 0f,
    externalDragYDp: Float = 0f,
    isExternalDragging: Boolean = false,
    isHoldTracking: Boolean = false,
    quickDialState: QuickDialState = QuickDialState(),
    quickCallContacts: List<QuickCallContact> = emptyList(),
    quickCallAvatars: Map<Long, Bitmap> = emptyMap(),
    arcSwitcherState: ArcSwitcherState = ArcSwitcherState(),
    dropShelfState: DropShelfState = DropShelfState(),
    shelfItems: List<ShelfItem> = emptyList(),
    edgeScrubberState: EdgeScrubberState = EdgeScrubberState(),
    idlePeekState: IdlePeekState = IdlePeekState(),
    torchControlState: TorchControlState = TorchControlState(),
    queueSize: Int = 1,
    activeQueueIndex: Int = 0,
    onCallContact: (QuickCallContact, QuickCallMode?) -> Unit = { _, _ -> },
    onToggleQuickDialMode: () -> Unit = {},
    onCloseQuickDial: () -> Unit = {},
    onLaunchArcApp: (SwitchAppInfo) -> Unit = {},
    onCloseArc: () -> Unit = {},
    onCloseShelf: () -> Unit = {},
    onSetBrightness: (Float) -> Unit = {},
    onSetVolume: (Float) -> Unit = {},
    onRequestBrightnessPermission: () -> Unit = {},
    onCloseScrubber: () -> Unit = {},
    onOpenIdleNotifItem: (IdleNotificationPreview) -> Unit = {},
    onToggleIdlePeekItem: (String) -> Unit = {},
    onDismissIdleNotifItem: (IdleNotificationPreview) -> Unit = {},
    onCloseIdlePeek: () -> Unit = {},
    onTurnOffTorch: () -> Unit = {},
    onCloseTorchControl: () -> Unit = {},
    onToggleExpand: () -> Unit,
    onRequestInputFocus: (Boolean) -> Unit,
    onDismissActivity: (String) -> Unit,
    onCycleActivity: (Int) -> Unit = {},
    onSelectQueueIndex: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current.density
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.coerceAtLeast(280)
    val interactionSource = remember { MutableInteractionSource() }
    var isTouchedDown by remember { mutableStateOf(false) }
    val pinnedTouchNormState = remember { mutableStateOf<Offset?>(null) }
    val expandedTouchNormState = remember { mutableStateOf<Offset?>(null) }
    val gyroEnabledState = androidx.compose.runtime.rememberUpdatedState(appearance.gyroDepthEnabled)
    val tiltXProvider = remember { { if (gyroEnabledState.value) GyroMotionTracker.tiltXState.floatValue else 0f } }
    val tiltYProvider = remember { { if (gyroEnabledState.value) GyroMotionTracker.tiltYState.floatValue else 0f } }

    val specialSlot = when {
        quickDialState.isOpen && quickCallContacts.isNotEmpty() && !isDeviceLocked -> SpecialIslandSlot.QUICK_DIAL
        arcSwitcherState.isOpen && arcSwitcherState.apps.isNotEmpty() && !isDeviceLocked -> SpecialIslandSlot.APP_ARC
        dropShelfState.isOpen && !isDeviceLocked -> SpecialIslandSlot.DROP_SHELF
        edgeScrubberState.isOpen && !isDeviceLocked -> SpecialIslandSlot.EDGE_SCRUBBER
        torchControlState.isOpen && !isDeviceLocked -> SpecialIslandSlot.TORCH_CONTROL
        idlePeekState.isOpen && !isDeviceLocked -> SpecialIslandSlot.IDLE_NOTIFS
        else -> SpecialIslandSlot.NONE
    }
    val isAnySpecialOpen = specialSlot != SpecialIslandSlot.NONE
    val isQuickDialOpen = specialSlot == SpecialIslandSlot.QUICK_DIAL
    val specialCount = when (specialSlot) {
        SpecialIslandSlot.QUICK_DIAL -> quickCallContacts.size + 1
        SpecialIslandSlot.APP_ARC -> arcSwitcherState.apps.size
        SpecialIslandSlot.DROP_SHELF -> shelfItems.size
        SpecialIslandSlot.IDLE_NOTIFS -> idleStatus.unreadItems.size
        SpecialIslandSlot.TORCH_CONTROL -> 1
        SpecialIslandSlot.EDGE_SCRUBBER, SpecialIslandSlot.NONE -> 0
    }
    LaunchedEffect(isQuickDialOpen, quickDialState.isPinned) {
        if (!isQuickDialOpen || !quickDialState.isPinned) {
            pinnedTouchNormState.value = null
        }
    }
    LaunchedEffect(specialSlot, uiMode) {
        if (specialSlot == SpecialIslandSlot.NONE && uiMode != UiMode.EXPANDED) {
            expandedTouchNormState.value = null
        }
    }
    val holdChargeState = animateFloatAsState(
        targetValue = if (isHoldTracking && !isAnySpecialOpen && targetVisible) 1f else 0f,
        animationSpec = if (isHardwareScreenOn && animatorScale > 0f) {
            tween(durationMillis = if (isHoldTracking) 185 else 130, easing = FastOutSlowInEasing)
        } else {
            snap()
        },
        label = "holdChargeGlow"
    )
    val holdRimColors = remember {
        listOf(Color(0xA638BDF8), Color(0xC24F46E5), Color(0xC27C3AED))
    }
    val holdRimBrush = remember(holdRimColors) {
        Brush.horizontalGradient(colors = holdRimColors)
    }
    val galaxyRimStroke = remember(density) { Stroke(width = 1.6f * density) }
    val effectiveExpanded = isAnySpecialOpen || (primaryActivity != null && uiMode == UiMode.EXPANDED)
    val isPrivacyRedacted = isDeviceLocked && appearance.hideSensitiveOnLockScreen
    val isCallEndedPill = primaryActivity?.kind == ActivityKind.CALL &&
        primaryActivity.content.callPayload?.callState == CallState.ENDED

    var showInlineReplyBox by remember(primaryActivity?.id, uiMode, isAnySpecialOpen, isPrivacyRedacted) {
        mutableStateOf(false)
    }

    LaunchedEffect(uiMode, primaryActivity?.id, showInlineReplyBox, isAnySpecialOpen, isPrivacyRedacted) {
        if (isPrivacyRedacted || isAnySpecialOpen || uiMode != UiMode.EXPANDED || primaryActivity?.kind != ActivityKind.NOTIFICATION || !showInlineReplyBox) {
            if (isInputFocused) onRequestInputFocus(false)
        }
    }

    val compactScale = (appearance.scalePercent / 100f).coerceIn(0.75f, 1.30f)
    val showCarouselDots = !isAnySpecialOpen && effectiveExpanded && queueSize > 1
    val targetGeometry = resolvePillSlotGeometry(
        activity = primaryActivity,
        uiMode = uiMode,
        callState = primaryActivity?.content?.callPayload?.callState,
        specialSlot = specialSlot,
        specialCount = specialCount,
        showInlineReplyBox = showInlineReplyBox,
        isRedacted = isPrivacyRedacted,
        showIdleAmbientStatus = appearance.showIdleAmbientStatus,
        idleStatus = idleStatus,
        isCalibrating = isCalibrating,
        dimensions = dimensions,
        compactScale = compactScale,
        cutoutClearDp = cutoutBounds.clearZoneDp,
        hasCarouselDots = showCarouselDots,
        idlePeekExpandedKey = idlePeekState.expandedKey,
        screenWidthDp = screenWidthDp
    )
    val targetWidth = targetGeometry.width
    val targetHeight = targetGeometry.height
    val targetRadius = targetGeometry.radius

    val yGapDp = dimensions.yOffset.coerceIn(0, 24).toFloat()
    val shiftXDp = if (effectiveExpanded) 0f else (dimensions.xOffset.toFloat() + targetGeometry.shiftXDp)
    val expandedHeaderHeight = kotlin.math.max(28f, cutoutBounds.bottomDp - yGapDp + 6f).coerceIn(28f, 36f).dp

    // Deferred Animatable handles — read ONLY inside Layout / Draw phases to keep Composition idle at 120Hz
    val widthAnim = remember { Animatable(targetWidth.value) }
    val heightAnim = remember { Animatable(targetHeight.value) }
    val radiusAnim = remember { Animatable(targetRadius.value) }
    val shiftXAnim = remember { Animatable(shiftXDp) }
    val prevLayoutSpec = remember {
        object {
            var wasExpanded = effectiveExpanded
            var wasIdle = primaryActivity == null && !isAnySpecialOpen
            var activityId = primaryActivity?.id ?: "IDLE"
        }
    }
    LaunchedEffect(targetWidth, targetHeight, targetRadius, shiftXDp, animatorScale, isHardwareScreenOn) {
        val isIdleNow = primaryActivity == null && !isAnySpecialOpen
        val curIdNow = primaryActivity?.id ?: "IDLE"
        if (animatorScale <= 0f || !isHardwareScreenOn) {
            widthAnim.snapTo(targetWidth.value)
            heightAnim.snapTo(targetHeight.value)
            radiusAnim.snapTo(targetRadius.value)
            shiftXAnim.snapTo(shiftXDp)
            prevLayoutSpec.wasExpanded = effectiveExpanded
            prevLayoutSpec.wasIdle = isIdleNow
            prevLayoutSpec.activityId = curIdNow
            return@LaunchedEffect
        }
        val isExpanding = !prevLayoutSpec.wasExpanded && effectiveExpanded
        val isCollapsing = prevLayoutSpec.wasExpanded && !effectiveExpanded
        val isDismissToIdle = !prevLayoutSpec.wasIdle && isIdleNow
        val isSwitch = prevLayoutSpec.activityId != curIdNow && prevLayoutSpec.wasIdle == isIdleNow

        prevLayoutSpec.wasExpanded = effectiveExpanded
        prevLayoutSpec.wasIdle = isIdleNow
        prevLayoutSpec.activityId = curIdNow

        val bouncy = appearance.bounceEnabled
        val widthSpec = when {
            !bouncy -> spring<Float>(dampingRatio = 0.92f, stiffness = 540f)
            isExpanding -> spring<Float>(dampingRatio = 0.78f, stiffness = 460f)
            isCollapsing -> spring<Float>(dampingRatio = 0.84f, stiffness = 520f)
            isDismissToIdle -> spring<Float>(dampingRatio = 0.86f, stiffness = 500f)
            isSwitch -> spring<Float>(dampingRatio = 0.86f, stiffness = 480f)
            else -> spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
        }
        val heightSpec = when {
            !bouncy -> spring<Float>(dampingRatio = 0.92f, stiffness = 540f)
            !isExpanding && !isCollapsing && specialSlot == SpecialIslandSlot.IDLE_NOTIFS ->
                spring<Float>(dampingRatio = 0.88f, stiffness = 460f)
            isExpanding -> spring<Float>(dampingRatio = 0.78f, stiffness = 460f)
            isCollapsing -> spring<Float>(dampingRatio = 0.84f, stiffness = 520f)
            isDismissToIdle -> spring<Float>(dampingRatio = 0.86f, stiffness = 500f)
            isSwitch -> spring<Float>(dampingRatio = 0.86f, stiffness = 480f)
            else -> spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
        }
        launch { widthAnim.animateTo(targetWidth.value, animationSpec = widthSpec) }
        launch { heightAnim.animateTo(targetHeight.value, animationSpec = heightSpec) }
        launch { radiusAnim.animateTo(targetRadius.value, animationSpec = heightSpec) }
        launch { shiftXAnim.animateTo(shiftXDp, animationSpec = widthSpec) }
    }

    val pressScaleState = animateFloatAsState(
        targetValue = if ((isTouchedDown || externalPressed) && targetVisible) 0.965f else 1.0f,
        animationSpec = if (!isHardwareScreenOn || animatorScale <= 0f) {
            snap()
        } else if (appearance.bounceEnabled) {
            spring(dampingRatio = 0.74f, stiffness = 540f)
        } else {
            spring(dampingRatio = 0.90f, stiffness = 540f)
        },
        label = "pressScale"
    )

    // Subtle volume-preserving capsule micro-flex (kept gentle so 120Hz switching never wobbles)
    val jiggleAnim = remember { Animatable(0f) }
    var jiggleInitialized by remember { mutableStateOf(false) }
    val jiggleSignature = remember(effectiveExpanded, specialSlot != SpecialIslandSlot.NONE) {
        "$effectiveExpanded|${specialSlot != SpecialIslandSlot.NONE}"
    }
    LaunchedEffect(jiggleSignature, animatorScale, appearance.bounceEnabled, isHardwareScreenOn) {
        if (!jiggleInitialized) {
            jiggleInitialized = true
            return@LaunchedEffect
        }
        if (animatorScale <= 0f || !appearance.bounceEnabled || !isHardwareScreenOn) {
            jiggleAnim.snapTo(0f)
            return@LaunchedEffect
        }
        jiggleAnim.snapTo(if (effectiveExpanded) 0.24f else -0.18f)
        jiggleAnim.animateTo(
            targetValue = 0f,
            animationSpec = spring(dampingRatio = 0.76f, stiffness = 500f)
        )
    }

    var internalDragX by remember { mutableFloatStateOf(0f) }
    var internalDragY by remember { mutableFloatStateOf(0f) }
    var isInternalDragging by remember { mutableStateOf(false) }

    LaunchedEffect(uiMode, targetVisible) {
        if (!targetVisible) {
            internalDragX = 0f
            internalDragY = 0f
            isInternalDragging = false
        }
    }

    val rawDragX = when {
        !targetVisible -> 0f
        isExternalDragging -> externalDragXDp
        isInternalDragging -> internalDragX
        else -> 0f
    }
    val rawDragY = when {
        !targetVisible -> 0f
        isExternalDragging -> externalDragYDp
        isInternalDragging -> internalDragY
        else -> 0f
    }
    val anyDragging = targetVisible && (isExternalDragging || isInternalDragging)
    val dragAnimSpec = if (anyDragging || !isHardwareScreenOn || animatorScale <= 0f) {
        snap<Float>()
    } else {
        spring(dampingRatio = 0.70f, stiffness = 480f)
    }
    val smoothDragXState = animateFloatAsState(targetValue = rawDragX, animationSpec = dragAnimSpec, label = "smoothDragX")
    val smoothDragYState = animateFloatAsState(targetValue = rawDragY, animationSpec = dragAnimSpec, label = "smoothDragY")

    // Wake-epoch snap guard guarantees Frame 0 after SCREEN_ON starts tucked inside camera hole (1f) with zero flash
    var appliedWakeEpoch by remember { mutableIntStateOf(wakeEpoch) }
    val awaitingWakeSnap = wakeEpoch != appliedWakeEpoch
    val punchCollapseAnim = remember { Animatable(if (targetVisible) 0f else 1f) }
    LaunchedEffect(wakeEpoch, targetVisible, animatorScale, isHardwareScreenOn) {
        val wokeNow = wakeEpoch != appliedWakeEpoch
        appliedWakeEpoch = wakeEpoch
        if (!isHardwareScreenOn || animatorScale <= 0f) {
            if (!isHardwareScreenOn) {
                widthAnim.snapTo(targetWidth.value)
                heightAnim.snapTo(targetHeight.value)
                radiusAnim.snapTo(targetRadius.value)
            }
            punchCollapseAnim.snapTo(if (targetVisible) 0f else 1f)
            return@LaunchedEffect
        }
        if (wokeNow && !targetVisible) {
            widthAnim.snapTo(targetWidth.value)
            heightAnim.snapTo(targetHeight.value)
            radiusAnim.snapTo(targetRadius.value)
            punchCollapseAnim.snapTo(1f)
            return@LaunchedEffect
        }
        if (targetVisible) {
            punchCollapseAnim.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 350f)
            )
        } else {
            punchCollapseAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 300, easing = CubicBezierEasing(0.32f, 0f, 0.12f, 1f))
            )
        }
    }

    val holeSizeDp = (cutoutBounds.widthDp - 9f).coerceIn(10f, 14f)
    val holeX = cutoutBounds.centerOffsetDp
    val holeCenterY = (cutoutBounds.bottomDp - cutoutBounds.widthDp * 0.56f).coerceIn(14f, 24f)
    val holeY = (holeCenterY - holeSizeDp / 2f).coerceAtLeast(8f)
    val isQuickDialDragging = isQuickDialOpen && quickDialState.isDragging
    val quickDialDyDp = quickDialState.pointerDyDp

    val switchTracker = remember {
        object {
            var prevId: String = primaryActivity?.id ?: "IDLE"
            var prevKind: ActivityKind? = primaryActivity?.kind
            var prevIdx: Int = activeQueueIndex
            var prevSize: Int = queueSize
            var pendingDir: Int = 0
            var resolvedDir: Int = 1
        }
    }
    val curPrimaryId = primaryActivity?.id ?: "IDLE"
    if (curPrimaryId != switchTracker.prevId) {
        val isCallEndedMorph = curPrimaryId == IslandController.CALL_ENDED_ACTIVITY_ID &&
            switchTracker.prevKind == ActivityKind.CALL
        switchTracker.resolvedDir = when {
            isCallEndedMorph -> 0
            switchTracker.pendingDir != 0 -> switchTracker.pendingDir
            queueSize > switchTracker.prevSize -> 1
            queueSize < switchTracker.prevSize -> -1
            queueSize > 1 && activeQueueIndex != switchTracker.prevIdx -> {
                val fwd = (activeQueueIndex - switchTracker.prevIdx + queueSize) % queueSize
                val bwd = (switchTracker.prevIdx - activeQueueIndex + queueSize) % queueSize
                if (fwd <= bwd) 1 else -1
            }
            else -> 1
        }
        switchTracker.pendingDir = 0
        switchTracker.prevId = curPrimaryId
        switchTracker.prevKind = primaryActivity?.kind
        switchTracker.prevIdx = activeQueueIndex
        switchTracker.prevSize = queueSize
    } else {
        switchTracker.prevIdx = activeQueueIndex
        switchTracker.prevSize = queueSize
    }

    // Bounded short-lived activity cache so fading Crossfade never references evicted bitmaps
    val activityMap = remember { mutableMapOf<String, IslandActivity>() }
    if (primaryActivity != null) {
        if (activityMap.size > 4) {
            val staleKeys = activityMap.keys.filter { it != primaryActivity.id }.take(activityMap.size - 2)
            staleKeys.forEach { activityMap.remove(it) }
        }
        activityMap[primaryActivity.id] = primaryActivity
    }
    LaunchedEffect(primaryActivity?.id) {
        if (primaryActivity == null && activityMap.isNotEmpty()) {
            delay(320L)
            activityMap.clear()
        }
    }

    val renderKey = if (isAnySpecialOpen) {
        IslandRenderKey(
            activityId = "SPECIAL_${specialSlot.name}",
            kind = null,
            uiMode = UiMode.EXPANDED,
            callState = null,
            specialSlot = specialSlot,
            isRedacted = false
        )
    } else {
        IslandRenderKey(
            activityId = primaryActivity?.id ?: "IDLE",
            kind = primaryActivity?.kind,
            uiMode = uiMode,
            callState = primaryActivity?.content?.callPayload?.callState,
            specialSlot = SpecialIslandSlot.NONE,
            isRedacted = isPrivacyRedacted &&
                (primaryActivity?.kind == ActivityKind.NOTIFICATION ||
                    primaryActivity?.kind == ActivityKind.LIVE_ACTIVITY)
        )
    }

    val arcHoveredColor = arcSwitcherState.hoveredIndex?.let { idx ->
        arcSwitcherState.apps.getOrNull(idx)?.accentColorArgb?.let { Color(it) }
    }
    val accentColor = remember(
        specialSlot,
        arcHoveredColor,
        edgeScrubberState.activeSide,
        primaryActivity?.kind,
        primaryActivity?.content?.accentColorArgb
    ) {
        val rawArgb = primaryActivity?.content?.accentColorArgb
        when (specialSlot) {
            SpecialIslandSlot.QUICK_DIAL -> Color(0xFF4F46E5)
            SpecialIslandSlot.APP_ARC -> arcHoveredColor ?: Color(0xFF38BDF8)
            SpecialIslandSlot.DROP_SHELF -> Color(0xFF6366F1)
            SpecialIslandSlot.IDLE_NOTIFS -> when {
                idleStatus.missedCallCount > 0 -> Color(0xFFFF453A)
                idleStatus.whatsappUnreadCount > 0 -> Color(0xFF30D158)
                idleStatus.instagramUnreadCount > 0 -> Color(0xFFE1306C)
                else -> Color(0xFF38BDF8)
            }
            SpecialIslandSlot.TORCH_CONTROL -> Color(0xFFFFD60A)
            SpecialIslandSlot.EDGE_SCRUBBER -> when (edgeScrubberState.activeSide) {
                EdgeScrubberSide.BRIGHTNESS -> Color(0xFFFBBF24)
                else -> Color(0xFF38BDF8)
            }
            SpecialIslandSlot.NONE -> when {
                rawArgb != null -> Color(rawArgb)
                primaryActivity?.kind == ActivityKind.CALL -> Color(0xFF30D158)
                primaryActivity?.kind == ActivityKind.CHARGING -> Color(0xFF30D158)
                primaryActivity?.kind == ActivityKind.SYSTEM_EVENT -> Color(0xFF30D158)
                primaryActivity?.kind == ActivityKind.MEDIA -> Color(0xFFFF375F)
                primaryActivity?.kind == ActivityKind.LIVE_ACTIVITY -> Color(0xFF0A84FF)
                primaryActivity?.kind == ActivityKind.NOTIFICATION -> Color(0xFF0A84FF)
                primaryActivity?.kind == ActivityKind.TIMER -> Color(0xFFFF9F0A)
                else -> Color.White
            }
        }
    }

    val mediaPayload = primaryActivity?.content?.mediaPayload
    val mediaArt = mediaPayload?.albumArt ?: mediaPayload?.appIcon
    var fallbackAmbientArt by remember(mediaArt) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(mediaArt, appearance.mediaAmbientMode, uiMode, isAnySpecialOpen) {
        if (!isAnySpecialOpen &&
            uiMode == UiMode.EXPANDED &&
            appearance.mediaAmbientMode == MediaAmbientMode.BLUR_GLOW &&
            mediaPayload?.ambientArt == null &&
            mediaArt != null
        ) {
            fallbackAmbientArt = withContext(Dispatchers.Default) {
                ImageUtils.createAmbientBackdrop(mediaArt)
            }
        } else if (mediaPayload?.ambientArt != null || mediaArt == null) {
            fallbackAmbientArt = null
        }
    }
    val ambientImageBitmap = rememberSafeImageBitmap(mediaPayload?.ambientArt ?: fallbackAmbientArt)
    val customAccent = appearance.accentColorMode.colorHex?.let { Color(it) }
    val flowScale = (appearance.flowIntensityPercent / 100f).coerceIn(0f, 1f)
    val rimWidthDp = (appearance.borderWidthTenths / 10f).coerceIn(0f, 2.4f)
    val rimOpacityScale = (appearance.borderOpacityPercent / 100f).coerceIn(0f, 1f)
    val effectiveAccent = customAccent ?: accentColor

    val isIdleForLiquid = primaryActivity == null && !isAnySpecialOpen
    val targetLiquidPrimary = when {
        !isIdleForLiquid -> effectiveAccent
        customAccent != null -> customAccent
        idleStatus.missedCallCount > 0 -> Color(0xFFFF453A)
        idleStatus.whatsappUnreadCount > 0 -> Color(0xFF25D366)
        idleStatus.instagramUnreadCount > 0 -> Color(0xFFE1306C)
        idleStatus.ringerMode == RingerModeStatus.SILENT && appearance.showIdleAmbientStatus -> Color(0xFFFF453A)
        else -> Color(appearance.theme.accentHex)
    }
    val targetLiquidSecondary = remember(
        specialSlot,
        mediaPayload?.secondaryAccentArgb,
        targetLiquidPrimary,
        isIdleForLiquid,
        idleStatus.whatsappUnreadCount,
        idleStatus.instagramUnreadCount,
        idleStatus.missedCallCount,
        appearance.theme,
        customAccent
    ) {
        when (specialSlot) {
            SpecialIslandSlot.QUICK_DIAL -> Color(0xFF7C3AED)
            SpecialIslandSlot.APP_ARC -> Color(0xFF7C3AED)
            SpecialIslandSlot.DROP_SHELF -> Color(0xFF38BDF8)
            SpecialIslandSlot.IDLE_NOTIFS -> targetLiquidPrimary.copy(alpha = 0.72f)
            SpecialIslandSlot.TORCH_CONTROL -> Color(0xFFFF9F0A)
            SpecialIslandSlot.EDGE_SCRUBBER -> Color(0xFF818CF8)
            SpecialIslandSlot.NONE -> when {
                customAccent != null -> customAccent.copy(alpha = 0.72f)
                mediaPayload?.secondaryAccentArgb != null -> Color(mediaPayload.secondaryAccentArgb)
                isIdleForLiquid && idleStatus.whatsappUnreadCount > 0 && idleStatus.instagramUnreadCount > 0 -> Color(0xFFE1306C)
                isIdleForLiquid && (idleStatus.whatsappUnreadCount > 0 || idleStatus.instagramUnreadCount > 0 || idleStatus.missedCallCount > 0) ->
                    targetLiquidPrimary.copy(alpha = 0.74f)
                isIdleForLiquid -> Color(appearance.theme.secondaryHex)
                else -> targetLiquidPrimary.copy(alpha = 0.72f)
            }
        }
    }
    val colorMorphSpec = remember(animatorScale, isHardwareScreenOn) {
        if (animatorScale > 0f && isHardwareScreenOn) tween<Color>(durationMillis = 260, easing = FastOutSlowInEasing) else snap()
    }
    val animatedAccentState = animateColorAsState(targetValue = targetLiquidPrimary, animationSpec = colorMorphSpec, label = "accentMorph")
    val animatedSecondaryState = animateColorAsState(targetValue = targetLiquidSecondary, animationSpec = colorMorphSpec, label = "secondaryMorph")
    val ambientVisibilityState = animateFloatAsState(
        targetValue = if (
            !isAnySpecialOpen &&
            primaryActivity?.kind == ActivityKind.MEDIA &&
            uiMode == UiMode.EXPANDED &&
            targetVisible &&
            appearance.mediaAmbientMode != MediaAmbientMode.OFF
        ) 1f else 0f,
        animationSpec = if (animatorScale > 0f && isHardwareScreenOn) tween(210, easing = FastOutSlowInEasing) else snap(),
        label = "ambientVisibility"
    )

    val theme = appearance.theme
    val isActiveSurface = primaryActivity != null || isAnySpecialOpen
    val allowLiquidHere = shouldEnableLiquidGlow(
        isActiveSurface = isActiveSurface,
        idleUnreadCount = idleStatus.totalUnreadCount,
        theme = theme,
        adaptiveGlow = appearance.adaptiveGlow,
        flowScale = flowScale
    )
    val showAdaptiveAura = !isCallEndedPill && allowLiquidHere

    // Keep base pill surface identical to Idle across compact/expanded so user's chosen theme never washes out
    val pillSurfaceColor = when {
        isCallEndedPill -> Color.Black
        theme == IslandTheme.GLASS -> Color(0xFF080A0F)
        else -> Color.Black
    }
    val animatedSurfaceState = animateColorAsState(targetValue = pillSurfaceColor, animationSpec = colorMorphSpec, label = "surfaceMorph")

    val topBevelColors = remember(theme, customAccent) {
        when (theme) {
            IslandTheme.GLASS -> listOf(
                (customAccent ?: Color(0xFFCBD5E1)).copy(alpha = 0.07f),
                Color.White.copy(alpha = 0.015f),
                Color.Transparent
            )
            else -> listOf(
                Color.Transparent,
                Color.Transparent
            )
        }
    }
    val rimAuraCache = remember {
        object {
            var lastAccent = Color.Unspecified
            var lastSecondary = Color.Unspecified
            var lastTheme: IslandTheme? = null
            var lastShowAura = false
            var lastActive = false
            var lastSpecial = false
            var lastCustomColor = false
            var lastFlowScale = -1f
            var lastSizeW = -1f
            var lastSizeH = -1f
            var lastBevelTheme: IslandTheme? = null
            var lastBevelColors: List<Color>? = null
            var rimBrush: Brush = Brush.verticalGradient(listOf(Color(0x36FFFFFF), Color(0x26FFFFFF)))
            var auraColors: List<Color> = listOf(Color.Transparent, Color.Transparent)
            var auraBrush: Brush = Brush.radialGradient(listOf(Color.Transparent, Color.Transparent))
            var topBevelBrush: Brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
        }
    }
    val rimStroke = remember(rimWidthDp, density) {
        if (rimWidthDp > 0.05f) Stroke(width = rimWidthDp * density) else null
    }

    // Single remembered Shape read by RenderNode clip — eliminates per-frame/per-drag RoundedCornerShape allocation
    val pillShapeState = remember {
        object {
            var awaitingWakeSnap = false
            var effectiveExpanded = false
            var isQuickDialDragging = false
            var quickDialDyDp = 0f
            var holeSizeDp = 12f
        }
    }
    pillShapeState.awaitingWakeSnap = awaitingWakeSnap
    pillShapeState.effectiveExpanded = effectiveExpanded
    pillShapeState.isQuickDialDragging = isQuickDialDragging
    pillShapeState.quickDialDyDp = quickDialDyDp
    pillShapeState.holeSizeDp = holeSizeDp
    val dynamicPillShape = remember(widthAnim, heightAnim, radiusAnim, punchCollapseAnim, smoothDragYState) {
        DynamicPillShape {
            val p = if (pillShapeState.awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
            val heightT = computeHeightFraction(p)
            val elasticH = computeElasticHeightDelta(
                isQuickDialDragging = pillShapeState.isQuickDialDragging,
                quickDialDyDp = pillShapeState.quickDialDyDp,
                effectiveExpanded = pillShapeState.effectiveExpanded,
                smoothDragY = smoothDragYState.value
            )
            val normalH = (heightAnim.value + elasticH).coerceAtLeast(28f)
            val normalR = radiusAnim.value.coerceIn(6f, normalH / 2f)
            val hole = pillShapeState.holeSizeDp
            val renderH = lerpScalar(normalH, hole, heightT)
            val renderR = lerpScalar(normalR, hole / 2f, heightT).coerceIn(6f, renderH / 2f)
            renderR * this.density
        }
    }

    val isPersistent = primaryActivity?.persistent == true
    val isPrimaryNull = primaryActivity == null

    val shouldShowBubble = !isAnySpecialOpen && uiMode == UiMode.COLLAPSED && secondaryActivity != null && targetVisible
    var cachedSecondary by remember { mutableStateOf<IslandActivity?>(null) }
    LaunchedEffect(secondaryActivity) {
        if (secondaryActivity != null) {
            cachedSecondary = secondaryActivity
        }
    }
    val bubbleSplitAnim = remember { Animatable(if (shouldShowBubble) 1f else 0f) }
    LaunchedEffect(shouldShowBubble, animatorScale, wakeEpoch, isHardwareScreenOn) {
        if (!isHardwareScreenOn || animatorScale <= 0f) {
            bubbleSplitAnim.snapTo(if (shouldShowBubble) 1f else 0f)
            if (!shouldShowBubble) cachedSecondary = null
        } else if (shouldShowBubble) {
            bubbleSplitAnim.animateTo(1f, spring(dampingRatio = 0.60f, stiffness = 430f))
        } else {
            bubbleSplitAnim.animateTo(0f, tween(durationMillis = 175, easing = FastOutLinearInEasing))
            cachedSecondary = null
        }
    }

    Layout(
        modifier = modifier
            .offset {
                val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                val widthT = computeWidthFraction(p)
                val heightT = computeHeightFraction(p)
                val dragX = smoothDragXState.value
                val dragY = smoothDragYState.value
                val slideX = if (isAnySpecialOpen) {
                    0f
                } else {
                    rubberBand(deltaDp = dragX, limitDp = if (isPersistent) 22f else 68f)
                }
                val dragOffsetY = computeDragOffsetY(
                    isQuickDialDragging = isQuickDialDragging,
                    quickDialDyDp = quickDialDyDp,
                    effectiveExpanded = effectiveExpanded,
                    smoothDragY = dragY
                )
                val gyroShiftX = if (effectiveExpanded && appearance.gyroDepthEnabled && !anyDragging) {
                    tiltXProvider() * 1.8f * (1f - p)
                } else {
                    0f
                }
                val curShift = shiftXAnim.value
                val renderShiftX = curShift + (holeX - curShift) * widthT + slideX * (1f - p) + gyroShiftX
                val renderY = yGapDp + (holeY - yGapDp) * heightT + dragOffsetY * (1f - p)
                IntOffset(
                    x = (renderShiftX * density).roundToInt(),
                    y = (renderY * density).roundToInt()
                )
            }
            .graphicsLayer {
                val press = pressScaleState.value
                val jiggle = jiggleAnim.value
                scaleX = (press * (1f + jiggle * 0.032f)).coerceIn(0.86f, 1.12f)
                scaleY = (press * (1f - jiggle * 0.028f)).coerceIn(0.86f, 1.12f)
                transformOrigin = TransformOrigin(0.5f, 0.20f)
            },
        content = {
            Box(
                modifier = Modifier
                    .zIndex(2f)
                    .layout { measurable, constraints ->
                        val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                        val widthT = computeWidthFraction(p)
                        val heightT = computeHeightFraction(p)
                        val dragY = smoothDragYState.value
                        val elasticW = computeElasticWidthDelta(
                            isQuickDialDragging = isQuickDialDragging,
                            quickDialDyDp = quickDialDyDp,
                            effectiveExpanded = effectiveExpanded,
                            smoothDragY = dragY
                        )
                        val elasticH = computeElasticHeightDelta(
                            isQuickDialDragging = isQuickDialDragging,
                            quickDialDyDp = quickDialDyDp,
                            effectiveExpanded = effectiveExpanded,
                            smoothDragY = dragY
                        )
                        val normalW = (widthAnim.value + elasticW).coerceAtLeast(48f)
                        val normalH = (heightAnim.value + elasticH).coerceAtLeast(28f)
                        val wPx = (lerpScalar(normalW, holeSizeDp, widthT) * density).roundToInt().coerceAtLeast(1)
                        val hPx = (lerpScalar(normalH, holeSizeDp, heightT) * density).roundToInt().coerceAtLeast(1)
                        val placeable = measurable.measure(
                            constraints.copy(minWidth = wPx, maxWidth = wPx, minHeight = hPx, maxHeight = hPx)
                        )
                        layout(wPx, hPx) {
                            placeable.placeRelative(0, 0)
                        }
                    }
                    .graphicsLayer {
                        val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                        val dragX = smoothDragXState.value
                        val shapeTracked = radiusAnim.value + heightAnim.value + smoothDragYState.value +
                            if (isQuickDialDragging) quickDialDyDp else 0f
                        val dismissFade = if (!isAnySpecialOpen && !isPrimaryNull && !isPersistent) {
                            ((abs(dragX) - 48f) / 42f).coerceIn(0f, 0.35f)
                        } else {
                            0f
                        }
                        alpha = computeOuterPunchAlpha(p) * (1f - dismissFade)
                        clip = shapeTracked.isFinite()
                        shape = dynamicPillShape
                    }
                    .drawBehind {
                        val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                        val widthT = computeWidthFraction(p)
                        val heightT = computeHeightFraction(p)
                        val dragY = smoothDragYState.value
                        val elasticH = computeElasticHeightDelta(
                            isQuickDialDragging = isQuickDialDragging,
                            quickDialDyDp = quickDialDyDp,
                            effectiveExpanded = effectiveExpanded,
                            smoothDragY = dragY
                        )
                        val normalH = (heightAnim.value + elasticH).coerceAtLeast(28f)
                        val normalR = radiusAnim.value.coerceIn(6f, normalH / 2f)
                        val renderH = lerpScalar(normalH, holeSizeDp, heightT)
                        val renderR = lerpScalar(normalR, holeSizeDp / 2f, heightT).coerceIn(6f, renderH / 2f)
                        val corner = CornerRadius(renderR * density)
                        val rimAlpha = (1f - (widthT * 1.45f)).coerceIn(0f, 1f)

                        val drawAccent = animatedAccentState.value
                        val drawSecondary = animatedSecondaryState.value
                        val sizeChanged = abs(rimAuraCache.lastSizeW - size.width) > 0.5f ||
                            abs(rimAuraCache.lastSizeH - size.height) > 0.5f
                        val colorConfigChanged = rimAuraCache.lastAccent != drawAccent ||
                            rimAuraCache.lastSecondary != drawSecondary ||
                            rimAuraCache.lastTheme != theme ||
                            rimAuraCache.lastShowAura != showAdaptiveAura ||
                            rimAuraCache.lastActive != isActiveSurface ||
                            rimAuraCache.lastSpecial != isAnySpecialOpen ||
                            rimAuraCache.lastCustomColor != (customAccent != null) ||
                            abs(rimAuraCache.lastFlowScale - flowScale) > 0.02f

                        if (colorConfigChanged) {
                            rimAuraCache.lastAccent = drawAccent
                            rimAuraCache.lastSecondary = drawSecondary
                            rimAuraCache.lastTheme = theme
                            rimAuraCache.lastShowAura = showAdaptiveAura
                            rimAuraCache.lastActive = isActiveSurface
                            rimAuraCache.lastSpecial = isAnySpecialOpen
                            rimAuraCache.lastCustomColor = customAccent != null
                            rimAuraCache.lastFlowScale = flowScale
                            rimAuraCache.rimBrush = when {
                                isAnySpecialOpen -> Brush.verticalGradient(
                                    colors = listOf(
                                        drawAccent.copy(alpha = 0.42f),
                                        drawSecondary.copy(alpha = 0.24f),
                                        drawAccent.copy(alpha = 0.36f)
                                    )
                                )
                                theme == IslandTheme.STEALTH -> if (customAccent != null) {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            drawAccent.copy(alpha = 0.48f),
                                            drawAccent.copy(alpha = 0.24f)
                                        )
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        colors = listOf(Color(0x28FFFFFF), Color(0x18FFFFFF))
                                    )
                                }
                                theme == IslandTheme.CLASSIC && customAccent == null -> Brush.verticalGradient(
                                    colors = listOf(Color(0x4CFFFFFF), Color(0x34FFFFFF))
                                )
                                theme == IslandTheme.GLASS -> Brush.verticalGradient(
                                    colors = listOf(
                                        (customAccent ?: Color(0xFFCBD5E1)).copy(alpha = 0.36f),
                                        Color.White.copy(alpha = 0.14f),
                                        drawAccent.copy(alpha = if (customAccent != null) 0.48f else 0.28f)
                                    )
                                )
                                showAdaptiveAura || customAccent != null -> Brush.verticalGradient(
                                    colors = listOf(
                                        drawAccent.copy(alpha = 0.70f),
                                        drawSecondary.copy(alpha = 0.42f),
                                        drawAccent.copy(alpha = 0.40f)
                                    )
                                )
                                else -> Brush.verticalGradient(
                                    colors = listOf(Color(0x4CFFFFFF), Color(0x34FFFFFF))
                                )
                            }
                            val auraAlpha = (0.14f * flowScale).coerceIn(0f, 0.18f)
                            rimAuraCache.auraColors = when (theme) {
                                IslandTheme.GLASS -> listOf(drawAccent.copy(alpha = auraAlpha), Color.Transparent)
                                else -> listOf(drawAccent.copy(alpha = auraAlpha * 0.85f), Color.Transparent)
                            }
                        }
                        if (sizeChanged || rimAuraCache.lastBevelTheme != theme || rimAuraCache.lastBevelColors !== topBevelColors) {
                            rimAuraCache.lastBevelTheme = theme
                            rimAuraCache.lastBevelColors = topBevelColors
                            rimAuraCache.topBevelBrush = Brush.verticalGradient(
                                colors = topBevelColors,
                                startY = 0f,
                                endY = (size.height * 0.36f).coerceAtLeast(1f)
                            )
                        }
                        if (colorConfigChanged || sizeChanged) {
                            rimAuraCache.lastSizeW = size.width
                            rimAuraCache.lastSizeH = size.height
                            rimAuraCache.auraBrush = Brush.radialGradient(
                                colors = rimAuraCache.auraColors,
                                center = Offset(size.width / 2f, size.height * 0.22f),
                                radius = (maxOf(size.width, size.height) * 0.78f).coerceAtLeast(1f)
                            )
                        }

                        drawRoundRect(
                            color = if (p > 0.06f) Color.Black else animatedSurfaceState.value,
                            cornerRadius = corner
                        )
                        if (appearance.topBevelEnabled && !isAnySpecialOpen && rimAlpha > 0.01f && theme == IslandTheme.GLASS) {
                            drawRoundRect(
                                brush = rimAuraCache.topBevelBrush,
                                cornerRadius = corner,
                                alpha = rimAlpha
                            )
                        }
                        if (showAdaptiveAura && !isAnySpecialOpen && rimAlpha > 0.01f) {
                            drawRoundRect(
                                brush = rimAuraCache.auraBrush,
                                cornerRadius = corner,
                                alpha = rimAlpha
                            )
                        }
                        val activeStroke = rimStroke
                        if (activeStroke != null && rimAlpha > 0.01f && rimOpacityScale > 0.01f) {
                            val strokeInset = activeStroke.width / 2f
                            val insetTopLeft = Offset(strokeInset, strokeInset)
                            val insetSize = Size(
                                (size.width - activeStroke.width).coerceAtLeast(1f),
                                (size.height - activeStroke.width).coerceAtLeast(1f)
                            )
                            val insetCorner = CornerRadius((renderR * density - strokeInset).coerceAtLeast(1f))
                            val rimEffectiveAlpha = (rimAlpha * rimOpacityScale * 1.45f).coerceIn(0f, 1f)
                            drawRoundRect(
                                brush = rimAuraCache.rimBrush,
                                topLeft = insetTopLeft,
                                size = insetSize,
                                cornerRadius = insetCorner,
                                alpha = rimEffectiveAlpha,
                                style = activeStroke
                            )
                            val holdCharge = holdChargeState.value
                            if (holdCharge > 0.01f && !isAnySpecialOpen) {
                                drawRoundRect(
                                    brush = holdRimBrush,
                                    topLeft = insetTopLeft,
                                    size = insetSize,
                                    cornerRadius = insetCorner,
                                    alpha = holdCharge * 0.92f * rimAlpha,
                                    style = galaxyRimStroke
                                )
                            }
                        }
                    }
                    .pointerInput(primaryActivity?.id, isAnySpecialOpen) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            if (primaryActivity != null || isAnySpecialOpen) isTouchedDown = true
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.none { it.pressed }) {
                                    isTouchedDown = false
                                    break
                                }
                            }
                        }
                    }
                    .pointerInput(effectiveExpanded, isQuickDialOpen) {
                        if (!effectiveExpanded || isQuickDialOpen) {
                            expandedTouchNormState.value = null
                            return@pointerInput
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            expandedTouchNormState.value = Offset(
                                (down.position.x / w).coerceIn(0f, 1f),
                                (down.position.y / h).coerceIn(0f, 1f)
                            )
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val active = event.changes.firstOrNull { it.pressed }
                                if (active == null) {
                                    expandedTouchNormState.value = null
                                    break
                                }
                                expandedTouchNormState.value = Offset(
                                    (active.position.x / w).coerceIn(0f, 1f),
                                    (active.position.y / h).coerceIn(0f, 1f)
                                )
                            }
                        }
                    }
                    .pointerInput(uiMode, primaryActivity?.id, primaryActivity?.persistent, appearance.hapticsEnabled, specialSlot) {
                        if (primaryActivity == null && !isAnySpecialOpen) return@pointerInput
                        val activeAct = primaryActivity
                        val slopPx = viewConfiguration.touchSlop
                        fun closeCurrentSpecialSlot() {
                            when (specialSlot) {
                                SpecialIslandSlot.QUICK_DIAL -> onCloseQuickDial()
                                SpecialIslandSlot.APP_ARC -> onCloseArc()
                                SpecialIslandSlot.DROP_SHELF -> onCloseShelf()
                                SpecialIslandSlot.EDGE_SCRUBBER -> onCloseScrubber()
                                SpecialIslandSlot.IDLE_NOTIFS -> onCloseIdlePeek()
                                SpecialIslandSlot.TORCH_CONTROL -> onCloseTorchControl()
                                SpecialIslandSlot.NONE -> Unit
                            }
                        }
                        val idlePeekHeaderGuardPx = (expandedHeaderHeight.value + 12f) * density
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downInIdlePeekBody = specialSlot == SpecialIslandSlot.IDLE_NOTIFS &&
                                down.position.y > idlePeekHeaderGuardPx
                            var totalDx = 0f
                            var totalDy = 0f
                            var axis = 0
                            var detentFired = false

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) {
                                    if (isInternalDragging) {
                                        val dxDp = totalDx / density
                                        val dyDp = totalDy / density
                                        if (axis == 1 && isAnySpecialOpen && !downInIdlePeekBody && dyDp <= -14f) {
                                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                            closeCurrentSpecialSlot()
                                        } else if (axis == 1 && !isAnySpecialOpen && uiMode == UiMode.EXPANDED && dyDp <= -12f) {
                                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                            showInlineReplyBox = false
                                            onRequestInputFocus(false)
                                            onToggleExpand()
                                        } else if (axis == 1 && !isAnySpecialOpen && uiMode == UiMode.COLLAPSED && dyDp >= 14f) {
                                            val blocksExpand = activeAct?.kind == ActivityKind.CHARGING ||
                                                activeAct?.kind == ActivityKind.SYSTEM_EVENT ||
                                                (activeAct?.kind == ActivityKind.CALL && activeAct.content.callPayload?.callState == CallState.ENDED) ||
                                                (isPrivacyRedacted && activeAct?.kind == ActivityKind.NOTIFICATION)
                                            if (!blocksExpand) {
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                                onToggleExpand()
                                            } else if (isPrivacyRedacted && activeAct?.kind == ActivityKind.NOTIFICATION) {
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.REJECT)
                                            }
                                        } else if (axis == 2 && !isAnySpecialOpen && activeAct != null) {
                                            if (uiMode == UiMode.EXPANDED && queueSize > 1 && abs(dxDp) >= 30f) {
                                                val dir = if (dxDp < 0f) 1 else -1
                                                switchTracker.pendingDir = dir
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                                onCycleActivity(dir)
                                            } else if (activeAct.kind == ActivityKind.MEDIA && uiMode == UiMode.COLLAPSED) {
                                                if (dxDp <= -36f) {
                                                    performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                                    MediaActionBridge.skipToNext()
                                                } else if (dxDp >= 36f) {
                                                    performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                                    MediaActionBridge.skipToPrevious()
                                                }
                                            } else if (uiMode == UiMode.COLLAPSED && queueSize > 1 && activeAct.persistent && abs(dxDp) >= 28f) {
                                                val dir = if (dxDp < 0f) 1 else -1
                                                switchTracker.pendingDir = dir
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                                onCycleActivity(dir)
                                            } else if (!activeAct.persistent && abs(dxDp) >= 56f) {
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                                onDismissActivity(activeAct.id)
                                            }
                                        }
                                    }
                                    internalDragX = 0f
                                    internalDragY = 0f
                                    isInternalDragging = false
                                    break
                                }

                                if (change.isConsumed) {
                                    if (isInternalDragging) {
                                        internalDragX = 0f
                                        internalDragY = 0f
                                        isInternalDragging = false
                                    }
                                    continue
                                }

                                val delta = change.position - change.previousPosition
                                totalDx += delta.x
                                totalDy += delta.y

                                if (axis == 0) {
                                    val dist = hypot(totalDx, totalDy)
                                    if (dist > slopPx * 1.05f) {
                                        axis = if (abs(totalDx) > abs(totalDy) * 1.15f) 2 else 1
                                        isInternalDragging = true
                                    }
                                }

                                if (axis != 0) {
                                    if (axis == 1 && downInIdlePeekBody) {
                                        internalDragX = 0f
                                        internalDragY = 0f
                                        isInternalDragging = false
                                        break
                                    }
                                    change.consume()
                                    val dxDp = totalDx / density
                                    val dyDp = totalDy / density
                                    if (axis == 1) {
                                        internalDragX = 0f
                                        internalDragY = dyDp
                                        if (isAnySpecialOpen && !downInIdlePeekBody && dyDp <= -18f) {
                                            internalDragX = 0f
                                            internalDragY = 0f
                                            isInternalDragging = false
                                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                            closeCurrentSpecialSlot()
                                            break
                                        } else if (!isAnySpecialOpen && uiMode == UiMode.EXPANDED && dyDp <= -20f) {
                                            internalDragX = 0f
                                            internalDragY = 0f
                                            isInternalDragging = false
                                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                            showInlineReplyBox = false
                                            onRequestInputFocus(false)
                                            onToggleExpand()
                                            break
                                        } else if (!isAnySpecialOpen && uiMode == UiMode.COLLAPSED && !detentFired && dyDp >= 22f) {
                                            internalDragX = 0f
                                            internalDragY = 0f
                                            isInternalDragging = false
                                            val blocksExpand = activeAct?.kind == ActivityKind.CHARGING ||
                                                activeAct?.kind == ActivityKind.SYSTEM_EVENT ||
                                                (activeAct?.kind == ActivityKind.CALL && activeAct.content.callPayload?.callState == CallState.ENDED) ||
                                                (isPrivacyRedacted && activeAct?.kind == ActivityKind.NOTIFICATION)
                                            if (!blocksExpand) {
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                                onToggleExpand()
                                            } else if (isPrivacyRedacted && activeAct?.kind == ActivityKind.NOTIFICATION) {
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.REJECT)
                                            }
                                            break
                                        }
                                    } else if (!isAnySpecialOpen && activeAct != null) {
                                        internalDragX = dxDp
                                        internalDragY = 0f
                                        if (activeAct.kind == ActivityKind.MEDIA && uiMode == UiMode.COLLAPSED) {
                                            if (!detentFired && abs(dxDp) >= 36f) {
                                                detentFired = true
                                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                        } else if (!activeAct.persistent && !detentFired && abs(dxDp) >= 56f) {
                                            detentFired = true
                                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onDoubleClick = {
                            if (!isAnySpecialOpen && primaryActivity?.kind == ActivityKind.MEDIA) {
                                performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                MediaActionBridge.togglePlayPause()
                            }
                        },
                        onClick = {
                            if (!isAnySpecialOpen && primaryActivity != null && uiMode == UiMode.COLLAPSED) {
                                val blocksExpand = primaryActivity.kind == ActivityKind.CHARGING ||
                                    primaryActivity.kind == ActivityKind.SYSTEM_EVENT ||
                                    (primaryActivity.kind == ActivityKind.CALL && primaryActivity.content.callPayload?.callState == CallState.ENDED) ||
                                    (isPrivacyRedacted && primaryActivity.kind == ActivityKind.NOTIFICATION)
                                if (!blocksExpand) {
                                    performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.KEYBOARD_TAP)
                                    onToggleExpand()
                                } else if (isPrivacyRedacted && primaryActivity.kind == ActivityKind.NOTIFICATION) {
                                    performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.REJECT)
                                }
                            }
                        }
                    ),
                contentAlignment = if (effectiveExpanded) Alignment.TopCenter else Alignment.Center
            ) {
                if (isQuickDialOpen) {
                    QuickDialGalaxyBackdrop(
                        quickDialState = quickDialState,
                        contactCount = quickCallContacts.size + 1,
                        pinnedTouchNorm = pinnedTouchNormState,
                        isScreenOn = isScreenOn,
                        tiltXProvider = tiltXProvider,
                        tiltYProvider = tiltYProvider,
                        alphaProvider = {
                            val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                            computeContentPunchAlpha(p)
                        },
                        modifier = Modifier.matchParentSize()
                    )
                }
                val hasMediaBlurArt = !isAnySpecialOpen &&
                    primaryActivity?.kind == ActivityKind.MEDIA &&
                    appearance.mediaAmbientMode == MediaAmbientMode.BLUR_GLOW &&
                    ambientImageBitmap != null
                if (!isAnySpecialOpen &&
                    primaryActivity?.kind == ActivityKind.MEDIA &&
                    appearance.mediaAmbientMode != MediaAmbientMode.OFF
                ) {
                    val mediaScrimBrush = remember {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.48f),
                                Color.Black.copy(alpha = 0.64f),
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    }
                    val mediaGlowCache = remember {
                        object {
                            var lastAccent = Color.Unspecified
                            var lastSecondary = Color.Unspecified
                            var lastWidth = -1f
                            var lastHeight = -1f
                            var radialBrush: Brush = Brush.radialGradient(listOf(Color.Transparent, Color.Transparent))
                            var linearBrush: Brush = Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        }
                    }
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                        val innerAlpha = computeContentPunchAlpha(p)
                        val effAlpha = (ambientVisibilityState.value * innerAlpha).coerceIn(0f, 1f)
                        if (effAlpha <= 0.01f) return@Canvas

                        val wPx = size.width.roundToInt().coerceAtLeast(1)
                        val hPx = size.height.roundToInt().coerceAtLeast(1)
                        if (appearance.mediaAmbientMode == MediaAmbientMode.BLUR_GLOW && ambientImageBitmap != null) {
                            drawImage(
                                image = ambientImageBitmap,
                                dstSize = IntSize(wPx, hPx),
                                alpha = 0.72f * effAlpha,
                                filterQuality = FilterQuality.Medium
                            )
                            drawRect(
                                brush = mediaScrimBrush,
                                alpha = effAlpha
                            )
                        } else if (!appearance.adaptiveGlow && theme != IslandTheme.AURORA) {
                            val drawAccent = animatedAccentState.value
                            val drawSecondary = animatedSecondaryState.value
                            if (mediaGlowCache.lastAccent != drawAccent ||
                                mediaGlowCache.lastSecondary != drawSecondary ||
                                abs(mediaGlowCache.lastWidth - size.width) > 0.5f ||
                                abs(mediaGlowCache.lastHeight - size.height) > 0.5f
                            ) {
                                mediaGlowCache.lastAccent = drawAccent
                                mediaGlowCache.lastSecondary = drawSecondary
                                mediaGlowCache.lastWidth = size.width
                                mediaGlowCache.lastHeight = size.height
                                mediaGlowCache.radialBrush = Brush.radialGradient(
                                    colors = listOf(
                                        drawAccent.copy(alpha = 0.30f),
                                        drawSecondary.copy(alpha = 0.14f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.25f, size.height * 0.32f),
                                    radius = (maxOf(size.width, size.height) * 0.85f).coerceAtLeast(1f)
                                )
                                mediaGlowCache.linearBrush = Brush.linearGradient(
                                    colors = listOf(
                                        drawSecondary.copy(alpha = 0.16f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.50f)
                                    )
                                )
                            }
                            drawRect(
                                brush = mediaGlowCache.radialBrush,
                                alpha = effAlpha
                            )
                            drawRect(
                                brush = mediaGlowCache.linearBrush,
                                alpha = effAlpha
                            )
                        }
                    }
                }
                val showLiquidBackdrop = !isQuickDialOpen &&
                    !isCallEndedPill &&
                    (isAnySpecialOpen || (
                        shouldEnableLiquidGlow(
                            isActiveSurface = isActiveSurface,
                            idleUnreadCount = idleStatus.totalUnreadCount,
                            theme = theme,
                            adaptiveGlow = appearance.adaptiveGlow,
                            flowScale = flowScale
                        ) && appearance.adaptiveGlow
                        ))
                if (showLiquidBackdrop) {
                    val isIdlePill = primaryActivity == null && !isAnySpecialOpen
                    val isCompactPill = primaryActivity != null && !effectiveExpanded
                    val isIdleInteracting = externalTouchNorm != null || externalPressed || isHoldTracking
                    val rawIntensity = when {
                        isAnySpecialOpen -> 0.80f
                        isIdlePill -> 0.48f
                        isCompactPill -> 0.50f
                        else -> 0.52f
                    }
                    val isMediaPlaying = primaryActivity?.kind == ActivityKind.MEDIA && primaryActivity.content.isPlaying
                    GlowModeBackdrop(
                        primaryColor = targetLiquidPrimary,
                        secondaryColor = targetLiquidSecondary,
                        isScreenOn = isScreenOn,
                        animate = isScreenOn && (
                            isAnySpecialOpen ||
                                effectiveExpanded ||
                                isMediaPlaying ||
                                (primaryActivity != null && primaryActivity.kind != ActivityKind.MEDIA) ||
                                isIdleInteracting
                            ),
                        intensity = (rawIntensity * flowScale).coerceIn(0f, 1f),
                        tiltXProvider = tiltXProvider,
                        tiltYProvider = tiltYProvider,
                        fingerNormProvider = {
                            val localTouch = expandedTouchNormState.value ?: externalTouchNorm
                            when {
                                localTouch != null -> localTouch
                                specialSlot == SpecialIslandSlot.APP_ARC && arcSwitcherState.isDragging -> {
                                    val wDp = AppSwitcherHelper.computeArcWidthDp(arcSwitcherState.apps.size)
                                    Offset(
                                        x = ((arcSwitcherState.pointerDxDp + wDp * 0.5f) / wDp).coerceIn(0.05f, 0.95f),
                                        y = (0.30f + arcSwitcherState.pointerDyDp / 138f).coerceIn(0.14f, 0.90f)
                                    )
                                }
                                specialSlot == SpecialIslandSlot.EDGE_SCRUBBER && edgeScrubberState.isDragging -> when (edgeScrubberState.activeSide) {
                                    EdgeScrubberSide.BRIGHTNESS -> Offset(edgeScrubberState.brightnessFraction.coerceIn(0.08f, 0.48f), 0.72f)
                                    EdgeScrubberSide.VOLUME -> Offset((0.52f + edgeScrubberState.volumeFraction * 0.44f).coerceIn(0.52f, 0.96f), 0.72f)
                                    EdgeScrubberSide.NONE -> Offset(0.50f, 0.72f)
                                }
                                else -> null
                            }
                        },
                        alphaProvider = {
                            val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                            val innerAlpha = computeContentPunchAlpha(p)
                            when {
                                hasMediaBlurArt -> innerAlpha * 0.48f
                                isIdlePill -> innerAlpha * (if (isIdleInteracting) 0.72f else 0.44f)
                                isCompactPill -> innerAlpha * 0.48f
                                isAnySpecialOpen -> innerAlpha * 0.88f
                                else -> innerAlpha * 0.50f
                            }
                        },
                        primaryColorProvider = { animatedAccentState.value },
                        secondaryColorProvider = { animatedSecondaryState.value },
                        modifier = Modifier.matchParentSize()
                    )
                }

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                            val widthT = computeWidthFraction(p)
                            alpha = computeContentPunchAlpha(p)
                            val innerScale = 1f - 0.10f * widthT
                            scaleX = innerScale
                            scaleY = innerScale
                        },
                    contentAlignment = Alignment.TopCenter
                ) {
                    val switchDir = switchTracker.resolvedDir
                    AnimatedContent(
                        targetState = renderKey,
                        transitionSpec = {
                            if (animatorScale <= 0f) {
                                fadeIn(snap()) togetherWith fadeOut(snap()) using SizeTransform(clip = false)
                            } else {
                                val fromIdle = initialState.activityId == "IDLE" && initialState.specialSlot == SpecialIslandSlot.NONE
                                val toIdle = targetState.activityId == "IDLE" && targetState.specialSlot == SpecialIslandSlot.NONE
                                val fromSpecial = initialState.specialSlot != SpecialIslandSlot.NONE
                                val toSpecial = targetState.specialSlot != SpecialIslandSlot.NONE
                                val fromExpanded = fromSpecial || (!fromIdle && initialState.uiMode == UiMode.EXPANDED)
                                val toExpanded = toSpecial || (!toIdle && targetState.uiMode == UiMode.EXPANDED)
                                val sameActivity = initialState.activityId == targetState.activityId &&
                                    initialState.specialSlot == targetState.specialSlot

                                val transform = when {
                                    // 1. Expanding downward cleanly without staggered empty frames
                                    !fromExpanded && toExpanded -> {
                                        (fadeIn(tween(140, easing = FastOutSlowInEasing)) +
                                            scaleIn(
                                                initialScale = 0.92f,
                                                transformOrigin = TransformOrigin(0.5f, 0.0f),
                                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f)
                                            )) togetherWith
                                            fadeOut(tween(80, easing = FastOutLinearInEasing))
                                    }
                                    // 2. Collapsing cleanly back into Compact / Idle
                                    fromExpanded && !toExpanded -> {
                                        (fadeIn(tween(130, easing = FastOutSlowInEasing)) +
                                            scaleIn(
                                                initialScale = 0.90f,
                                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f)
                                            )) togetherWith
                                            (fadeOut(tween(105, easing = FastOutLinearInEasing)) +
                                                scaleOut(
                                                    targetScale = 0.92f,
                                                    transformOrigin = TransformOrigin(0.5f, 0.0f),
                                                    animationSpec = tween(105, easing = FastOutLinearInEasing)
                                                ))
                                    }
                                    // 3. Appear IN (Idle -> Compact pill)
                                    fromIdle && !toIdle -> {
                                        (fadeIn(tween(150, easing = FastOutSlowInEasing)) +
                                            scaleIn(
                                                initialScale = 0.86f,
                                                animationSpec = spring(dampingRatio = 0.80f, stiffness = 480f)
                                            )) togetherWith
                                            fadeOut(tween(65, easing = FastOutLinearInEasing))
                                    }
                                    // 4. Dismiss back into Idle camera capsule
                                    !fromIdle && toIdle -> {
                                        fadeIn(tween(120, easing = FastOutSlowInEasing)) togetherWith
                                            (fadeOut(tween(130, easing = FastOutLinearInEasing)) +
                                                scaleOut(
                                                    targetScale = 0.86f,
                                                    animationSpec = tween(130, easing = FastOutLinearInEasing)
                                                ))
                                    }
                                    // 5. Same activity morph or non-directional switch
                                    sameActivity || switchDir == 0 -> {
                                        (fadeIn(tween(135, easing = FastOutSlowInEasing)) +
                                            scaleIn(
                                                initialScale = 0.95f,
                                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 500f)
                                            )) togetherWith
                                            fadeOut(tween(95, easing = FastOutLinearInEasing))
                                    }
                                    // 6. Smooth Directional Island-to-Island / Panel switch
                                    else -> {
                                        val enterDir = if (switchDir >= 0) 1 else -1
                                        val slideFrac = if (targetState.uiMode == UiMode.COLLAPSED && initialState.uiMode == UiMode.COLLAPSED) 0.08f else 0.14f
                                        (slideInHorizontally(
                                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 480f)
                                        ) { fullW -> enterDir * (fullW * slideFrac).roundToInt() } +
                                            fadeIn(tween(150, easing = FastOutSlowInEasing))) togetherWith
                                            (slideOutHorizontally(
                                                animationSpec = tween(120, easing = FastOutLinearInEasing)
                                            ) { fullW -> -enterDir * (fullW * (slideFrac * 0.85f)).roundToInt() } +
                                                fadeOut(tween(110, easing = FastOutLinearInEasing)))
                                    }
                                }
                                transform using SizeTransform(clip = false)
                            }
                        },
                        contentAlignment = Alignment.TopCenter,
                        label = "contentMorph"
                    ) { key ->
                        val activity = if (key.activityId == "IDLE" || key.specialSlot != SpecialIslandSlot.NONE) {
                            null
                        } else if (primaryActivity?.id == key.activityId) {
                            primaryActivity
                        } else {
                            activityMap[key.activityId]
                        }

                        val slotGeometry = resolvePillSlotGeometry(
                            activity = activity,
                            uiMode = key.uiMode,
                            callState = key.callState,
                            specialSlot = key.specialSlot,
                            specialCount = specialCount,
                            showInlineReplyBox = showInlineReplyBox,
                            isRedacted = key.isRedacted,
                            showIdleAmbientStatus = appearance.showIdleAmbientStatus,
                            idleStatus = idleStatus,
                            isCalibrating = isCalibrating,
                            dimensions = dimensions,
                            compactScale = compactScale,
                            cutoutClearDp = cutoutBounds.clearZoneDp,
                            hasCarouselDots = showCarouselDots,
                            idlePeekExpandedKey = idlePeekState.expandedKey,
                            screenWidthDp = screenWidthDp
                        )

                        Box(
                            modifier = Modifier.requiredSize(slotGeometry.width, slotGeometry.height),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            when {
                                key.specialSlot == SpecialIslandSlot.QUICK_DIAL -> {
                                    QuickDialDockContent(
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        contacts = quickCallContacts,
                                        avatars = quickCallAvatars,
                                        quickDialState = quickDialState,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onPinnedTouchNormChange = { pinnedTouchNormState.value = it },
                                        onCallContact = onCallContact,
                                        onToggleMode = onToggleQuickDialMode,
                                        onClose = onCloseQuickDial
                                    )
                                }
                                key.specialSlot == SpecialIslandSlot.APP_ARC -> {
                                    AppSwitcherArcContent(
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        arcState = arcSwitcherState,
                                        tiltXProvider = tiltXProvider,
                                        tiltYProvider = tiltYProvider,
                                        isScreenOn = isScreenOn,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onLaunchApp = onLaunchArcApp,
                                        onClose = onCloseArc
                                    )
                                }
                                key.specialSlot == SpecialIslandSlot.DROP_SHELF -> {
                                    DropShelfContent(
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        items = shelfItems,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onClose = onCloseShelf
                                    )
                                }
                                key.specialSlot == SpecialIslandSlot.EDGE_SCRUBBER -> {
                                    EdgeScrubberContent(
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        scrubberState = edgeScrubberState,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onSetBrightness = onSetBrightness,
                                        onSetVolume = onSetVolume,
                                        onRequestBrightnessPermission = onRequestBrightnessPermission,
                                        onClose = onCloseScrubber
                                    )
                                }
                                key.specialSlot == SpecialIslandSlot.IDLE_NOTIFS -> {
                                    IdleNotificationPeekContent(
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        status = idleStatus,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        expandedKey = idlePeekState.expandedKey,
                                        onToggleExpandItem = onToggleIdlePeekItem,
                                        onOpenItem = onOpenIdleNotifItem,
                                        onDismissItem = onDismissIdleNotifItem,
                                        onClose = onCloseIdlePeek
                                    )
                                }
                                key.specialSlot == SpecialIslandSlot.TORCH_CONTROL -> {
                                    TorchControlExpandedContent(
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onTurnOffTorch = onTurnOffTorch,
                                        onClose = onCloseTorchControl
                                    )
                                }
                                activity == null -> {
                                    if (appearance.showIdleAmbientStatus && !isCalibrating) {
                                        IdleAmbientDualWingContent(
                                            status = idleStatus,
                                            cutoutBounds = cutoutBounds,
                                            pillShiftXDp = shiftXDp,
                                            isScreenOn = isScreenOn
                                        )
                                    }
                                }
                                activity.kind == ActivityKind.CALL -> {
                                when {
                                    key.uiMode == UiMode.EXPANDED && key.callState == CallState.INCOMING -> {
                                        IncomingCallBannerContent(
                                            activity = activity,
                                            hapticsEnabled = appearance.hapticsEnabled,
                                            onCollapse = onToggleExpand,
                                            onDismiss = onDismissActivity,
                                            onSimulateAccept = { debugAct ->
                                                val updatedPayload = debugAct.content.callPayload?.copy(
                                                    callState = CallState.ONGOING,
                                                    startedAtMs = System.currentTimeMillis()
                                                )
                                                IslandController.getDefault().postActivity(
                                                    debugAct.copy(
                                                        timestamp = System.currentTimeMillis(),
                                                        content = debugAct.content.copy(callPayload = updatedPayload)
                                                    )
                                                )
                                            }
                                        )
                                    }
                                    key.uiMode == UiMode.EXPANDED -> {
                                        OngoingCallDropdownContent(
                                            activity = activity,
                                            headerHeight = expandedHeaderHeight,
                                            cutoutBounds = cutoutBounds,
                                            hapticsEnabled = appearance.hapticsEnabled,
                                            isScreenOn = isScreenOn,
                                            onCollapse = onToggleExpand,
                                            onDismiss = onDismissActivity
                                        )
                                    }
                                    else -> {
                                        CallDualWingContent(
                                            activity = activity,
                                            cutoutBounds = cutoutBounds,
                                            pillShiftXDp = shiftXDp,
                                            isScreenOn = isScreenOn
                                        )
                                    }
                                }
                            }
                            activity.kind == ActivityKind.CHARGING -> {
                                ChargingDualWingContent(
                                    activity = activity,
                                    cutoutBounds = cutoutBounds,
                                    pillShiftXDp = shiftXDp
                                )
                            }
                            activity.kind == ActivityKind.SYSTEM_EVENT -> {
                                if (activity.id == "system_scanner") {
                                    ScannerLaunchDualWingContent(
                                        activity = activity,
                                        cutoutBounds = cutoutBounds,
                                        pillShiftXDp = shiftXDp
                                    )
                                } else {
                                    BluetoothDualWingContent(
                                        activity = activity,
                                        cutoutBounds = cutoutBounds,
                                        pillShiftXDp = shiftXDp
                                    )
                                }
                            }
                            activity.kind == ActivityKind.TIMER -> {
                                if (key.uiMode == UiMode.EXPANDED) {
                                    TimerDropdownContent(
                                        activity = activity,
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onCollapse = onToggleExpand,
                                        onTogglePause = { BuiltInUtilitiesManager.toggleTimerPause() },
                                        onAddMinute = { BuiltInUtilitiesManager.addOneMinute() },
                                        onStop = { BuiltInUtilitiesManager.stopFocusTimer() }
                                    )
                                } else {
                                    TimerDualWingContent(
                                        activity = activity,
                                        cutoutBounds = cutoutBounds,
                                        pillShiftXDp = shiftXDp
                                    )
                                }
                            }
                            activity.kind == ActivityKind.LIVE_ACTIVITY -> {
                                if (key.uiMode == UiMode.EXPANDED && !key.isRedacted) {
                                    LiveActivityDropdownContent(
                                        activity = activity,
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        accentColor = accentColor,
                                        isScreenOn = isScreenOn,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onCollapse = onToggleExpand,
                                        onOpenApp = {
                                            launchActivityApp(context, activity)
                                            onToggleExpand()
                                        }
                                    )
                                } else {
                                    LiveActivityDualWingContent(
                                        activity = activity,
                                        cutoutBounds = cutoutBounds,
                                        pillShiftXDp = shiftXDp,
                                        accentColor = accentColor,
                                        isScreenOn = isScreenOn,
                                        isRedacted = key.isRedacted
                                    )
                                }
                            }
                            activity.kind == ActivityKind.MEDIA -> {
                                if (key.uiMode == UiMode.EXPANDED) {
                                    MediaDropdownContent(
                                        activity = activity,
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        accentColor = accentColor,
                                        isScreenOn = isScreenOn,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        onCollapse = onToggleExpand,
                                        onOpenApp = {
                                            MediaActionBridge.openApp(context)
                                            onToggleExpand()
                                        },
                                        onDismiss = {
                                            onDismissActivity(activity.id)
                                        }
                                    )
                                } else {
                                    MediaDualWingContent(
                                        activity = activity,
                                        cutoutBounds = cutoutBounds,
                                        pillShiftXDp = shiftXDp,
                                        accentColor = accentColor,
                                        isScreenOn = isScreenOn
                                    )
                                }
                            }
                            activity.kind == ActivityKind.NOTIFICATION -> {
                                if (key.uiMode == UiMode.EXPANDED && !key.isRedacted) {
                                    NotificationDropdownContent(
                                        activity = activity,
                                        headerHeight = expandedHeaderHeight,
                                        cutoutBounds = cutoutBounds,
                                        accentColor = accentColor,
                                        showInlineReplyBox = showInlineReplyBox,
                                        hapticsEnabled = appearance.hapticsEnabled,
                                        enableQuickReply = appearance.notificationQuickReply,
                                        isRedacted = key.isRedacted,
                                        hasCarouselDots = showCarouselDots,
                                        onToggleInlineReply = { open ->
                                            showInlineReplyBox = open
                                            onRequestInputFocus(open)
                                        },
                                        onCollapse = {
                                            showInlineReplyBox = false
                                            onRequestInputFocus(false)
                                            onToggleExpand()
                                        },
                                        onDismiss = {
                                            showInlineReplyBox = false
                                            onRequestInputFocus(false)
                                            onDismissActivity(activity.id)
                                        },
                                        onOpenApp = {
                                            showInlineReplyBox = false
                                            onRequestInputFocus(false)
                                            launchActivityApp(context, activity)
                                            onToggleExpand()
                                        }
                                    )
                                } else {
                                    NotificationDualWingContent(
                                        activity = activity,
                                        cutoutBounds = cutoutBounds,
                                        pillShiftXDp = shiftXDp,
                                        accentColor = accentColor,
                                        isRedacted = key.isRedacted,
                                        maskOtpInCompact = appearance.maskOtpInCompact
                                    )
                                }
                            }
                            else -> {
                                GenericDualWingContent(
                                    activity = activity,
                                    cutoutBounds = cutoutBounds,
                                    pillShiftXDp = shiftXDp,
                                    accentColor = accentColor
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = showCarouselDots,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 5.dp),
                    enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.84f, animationSpec = tween(190, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(120, easing = FastOutLinearInEasing)) +
                        scaleOut(targetScale = 0.84f, animationSpec = tween(120, easing = FastOutLinearInEasing))
                ) {
                    IslandCarouselDots(
                        totalCount = queueSize,
                        activeIndex = activeQueueIndex,
                        accentColor = accentColor,
                        onSelectIndex = { idx ->
                            switchTracker.pendingDir = if (idx >= activeQueueIndex) 1 else -1
                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                            onSelectQueueIndex(idx)
                        }
                    )
                }
            }
        }

            val bubbleDisplay = secondaryActivity ?: cachedSecondary
            if (bubbleDisplay != null) {
                Box(
                    modifier = Modifier
                        .zIndex(1f)
                        .graphicsLayer {
                            val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
                            val widthT = computeWidthFraction(p)
                            val splitT = bubbleSplitAnim.value.coerceIn(0f, 1f)
                            val bubbleScale = lerpScalar(0.45f, 1f, splitT) * (1f - 0.55f * widthT)
                            scaleX = bubbleScale
                            scaleY = bubbleScale
                            val punchAlpha = if (p <= 0.75f) 1f else (1f - (p - 0.75f) / 0.15f).coerceIn(0f, 1f)
                            val splitAlpha = ((splitT - 0.10f) / 0.42f).coerceIn(0f, 1f)
                            alpha = punchAlpha * splitAlpha
                        }
                ) {
                    DetachedMinimalBubble(
                        activity = bubbleDisplay,
                        isScreenOn = isScreenOn,
                        onClick = {
                            switchTracker.pendingDir = 1
                            performIslandHaptic(view, appearance.hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                            onCycleActivity(1)
                        }
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val mainPlaceable = measurables[0].measure(childConstraints)
        val bubblePlaceable = measurables.getOrNull(1)?.measure(childConstraints)
        val gapPx = 5.dp.roundToPx()
        val totalW = if (constraints.hasBoundedWidth) {
            constraints.maxWidth.coerceAtLeast(mainPlaceable.width)
        } else {
            mainPlaceable.width + (bubblePlaceable?.let { it.width + gapPx } ?: 0)
        }
        val totalH = maxOf(mainPlaceable.height, bubblePlaceable?.height ?: 0)
        val mainX = ((totalW - mainPlaceable.width) / 2).coerceAtLeast(0)
        val p = if (awaitingWakeSnap) 1f else punchCollapseAnim.value.coerceIn(0f, 1f)
        val widthT = computeWidthFraction(p)
        val splitT = bubbleSplitAnim.value.coerceIn(0f, 1f)

        layout(totalW, totalH) {
            mainPlaceable.placeRelative(mainX, 0)
            if (bubblePlaceable != null && bubblePlaceable.width > 0) {
                val mergedBx = (mainX + mainPlaceable.width - bubblePlaceable.width / 2)
                    .coerceIn(0, (totalW - bubblePlaceable.width).coerceAtLeast(0))
                val normalBx = (mainX + mainPlaceable.width + gapPx)
                    .coerceAtMost((totalW - bubblePlaceable.width).coerceAtLeast(0))
                val emergedBx = lerpScalar(mergedBx.toFloat(), normalBx.toFloat(), splitT)
                val holeBx = (mainX + (mainPlaceable.width - bubblePlaceable.width) / 2)
                    .coerceIn(0, (totalW - bubblePlaceable.width).coerceAtLeast(0))
                val bx = lerpScalar(emergedBx, holeBx.toFloat(), widthT).roundToInt()
                    .coerceIn(0, (totalW - bubblePlaceable.width).coerceAtLeast(0))
                val by = ((mainPlaceable.height - bubblePlaceable.height) / 2).coerceAtLeast(0)
                bubblePlaceable.placeRelative(bx, by)
            }
        }
    }
}
