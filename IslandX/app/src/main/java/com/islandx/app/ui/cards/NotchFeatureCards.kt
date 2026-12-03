package com.islandx.app.ui.cards

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.engine.ArcSwitcherState
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.engine.EdgeScrubberSide
import com.islandx.app.engine.EdgeScrubberState
import com.islandx.app.feature.shelf.DropShelfManager
import com.islandx.app.feature.shelf.ShelfItem
import com.islandx.app.feature.shelf.ShelfItemKind
import com.islandx.app.feature.switcher.AppSwitcherHelper
import com.islandx.app.feature.switcher.SwitchAppInfo
import com.islandx.app.ui.CutoutSplitRow
import com.islandx.app.ui.components.performIslandHaptic
import com.islandx.app.ui.components.rememberSafeImageBitmap
import kotlin.math.abs
import kotlin.math.roundToInt

private val ARC_HALO_SWEEP = listOf(
    Color(0xFFF8FAFC),
    Color(0xFF7DD3FC),
    Color(0xFF4F46E5),
    Color(0xFF7C3AED),
    Color(0xFF38BDF8),
    Color(0xFFF8FAFC)
)

/**
 * 0.2s Notch Flick Radial App Switcher Arc with magnetic curved icons & Gyroscope glass parallax.
 */
@Composable
fun AppSwitcherArcContent(
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    arcState: ArcSwitcherState,
    tiltXProvider: () -> Float,
    tiltYProvider: () -> Float,
    isScreenOn: Boolean = true,
    hapticsEnabled: Boolean,
    onLaunchApp: (SwitchAppInfo) -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current.density
    val apps = arcState.apps
    var pinnedHoverIdx by remember(arcState.isPinned, apps.size) { mutableStateOf<Int?>(null) }
    val hoveredIdx = if (arcState.isDragging) arcState.hoveredIndex else pinnedHoverIdx
    val hoveredApp = hoveredIdx?.let { apps.getOrNull(it) }
    val currentLaunch by rememberUpdatedState(onLaunchApp)
    val arcCurvePath = remember { Path() }
    val arcRailBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(Color.Transparent, Color(0x387DD3FC), Color(0x484F46E5), Color.Transparent)
        )
    }
    val arcRailStroke = remember(density) { Stroke(width = 1.4f * density, cap = StrokeCap.Round) }
    val haloSweepBrush = remember { Brush.sweepGradient(ARC_HALO_SWEEP) }
    val haloRingStroke = remember(density) { Stroke(width = 1.8f * density, cap = StrokeCap.Round) }
    val haloSpinState = if (isScreenOn && hoveredIdx != null) {
        rememberInfiniteTransition(label = "arcHaloSpin").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "arcHaloAngle"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 5.dp)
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
                ) { onClose() },
            horizontalPadding = 0.dp,
            leftContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "ARC SWITCHER",
                        color = Color(0xFFA1A1AA),
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.7.sp,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (hoveredApp != null) hoveredApp.label.uppercase().take(10) else "${apps.size} APPS",
                        color = if (hoveredApp != null) Color(0xFF7DD3FC) else Color(0xFF71717A),
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Close",
                        tint = Color(0xFF71717A),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .pointerInput(arcState.isPinned, apps.size, hapticsEnabled) {
                    if (!arcState.isPinned || apps.isEmpty()) return@pointerInput
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var scrubStarted = false
                        var totalDx = 0f
                        var totalDy = 0f
                        var activeIdx: Int? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                val chosen = if (scrubStarted) activeIdx?.let { apps.getOrNull(it) } else null
                                pinnedHoverIdx = null
                                if (chosen != null) {
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                    currentLaunch(chosen)
                                }
                                break
                            }
                            val delta = change.position - change.previousPosition
                            totalDx += delta.x
                            totalDy += delta.y
                            if (!scrubStarted) {
                                if (abs(totalDx) > slop * 0.85f && abs(totalDx) >= abs(totalDy) * 0.9f) {
                                    scrubStarted = true
                                } else if (totalDy < -slop * 1.1f && abs(totalDy) > abs(totalDx) * 1.2f) {
                                    pinnedHoverIdx = null
                                    break
                                }
                            }
                            if (scrubStarted && size.width > 0) {
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 0.9999f)
                                val idx = (frac * apps.size).toInt().coerceIn(0, apps.lastIndex)
                                if (idx != activeIdx) {
                                    activeIdx = idx
                                    pinnedHoverIdx = idx
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            // Subtle curved orbital guide rail underneath icons
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (apps.size > 1) {
                    arcCurvePath.reset()
                    val startX = size.width * 0.10f
                    val endX = size.width * 0.90f
                    val edgeY = size.height * 0.36f
                    val sagY = edgeY + 22f * density
                    arcCurvePath.moveTo(startX, edgeY)
                    arcCurvePath.quadraticBezierTo(size.width * 0.5f, sagY, endX, edgeY)
                    drawPath(
                        path = arcCurvePath,
                        brush = arcRailBrush,
                        style = arcRailStroke
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Top
            ) {
                apps.forEachIndexed { idx, app ->
                    val isHovered = hoveredIdx == idx
                    val arcDropDp = AppSwitcherHelper.computeArcYOffsetDp(idx, apps.size)
                    val scale by animateFloatAsState(
                        targetValue = when {
                            isHovered -> 1.24f
                            hoveredIdx != null -> 0.86f
                            else -> 1.0f
                        },
                        animationSpec = spring(dampingRatio = 0.64f, stiffness = 560f),
                        label = "arcAppScale"
                    )
                    val iconBmp = rememberSafeImageBitmap(app.icon)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .offset(y = arcDropDp.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                onLaunchApp(app)
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = tiltXProvider() * 3.5f * density
                                    translationY = tiltYProvider() * 2.5f * density
                                    alpha = if (hoveredIdx != null && !isHovered) 0.62f else 1f
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isHovered) {
                                Canvas(modifier = Modifier.size(44.dp)) {
                                    val r = size.minDimension / 2f
                                    rotate(haloSpinState.value) {
                                        drawCircle(
                                            brush = haloSweepBrush,
                                            radius = r - 1.2f * density,
                                            style = haloRingStroke
                                        )
                                    }
                                }
                            }
                            if (iconBmp != null) {
                                Image(
                                    bitmap = iconBmp,
                                    contentDescription = app.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isHovered) 1.5.dp else 0.7.dp,
                                            color = if (isHovered) Color(app.accentColorArgb) else Color.White.copy(alpha = 0.16f),
                                            shape = CircleShape
                                        )
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(app.accentColorArgb).copy(alpha = 0.25f))
                                        .border(0.7.dp, Color.White.copy(alpha = 0.16f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = app.label.take(1).uppercase(),
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = app.label,
                            color = if (isHovered) Color.White else Color(0xFFD4D4DC),
                            fontSize = 9.5.sp,
                            fontWeight = if (isHovered) FontWeight.SemiBold else FontWeight.Medium,
                            style = TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.90f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 4f
                                )
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(15.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    (arcState.isDragging || pinnedHoverIdx != null) && hoveredApp != null -> "Release to open ${hoveredApp.label}"
                    arcState.isDragging -> "Slide onto an app or release to pin"
                    else -> "Tap or slide across any app to switch"
                },
                color = if (hoveredApp != null) Color(0xFF7DD3FC) else Color(0xFFA1A1AA),
                fontSize = 9.5.sp,
                fontWeight = if (hoveredApp != null) FontWeight.SemiBold else FontWeight.Normal,
                style = TextStyle(
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.9f), offset = Offset(0f, 1f), blurRadius = 5f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Magnetic Obsidian Drop Shelf holding recent links, OTPs, and clips right from the notch.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DropShelfContent(
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    items: List<ShelfItem>,
    hapticsEnabled: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var copiedId by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 5.dp)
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
                ) { onClose() },
            horizontalPadding = 0.dp,
            leftContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = null,
                        tint = Color(0xFF818CF8),
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "DROP SHELF",
                        color = Color(0xFFA1A1AA),
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.7.sp,
                        maxLines = 1
                    )
                }
            },
            rightContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x284F46E5))
                            .border(0.6.dp, Color(0x55818CF8), RoundedCornerShape(6.dp))
                            .clickable {
                                val grabbed = DropShelfManager.tryGrabSystemClipboard(context)
                                performIslandHaptic(
                                    view,
                                    hapticsEnabled,
                                    if (grabbed != null) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CLOCK_TICK
                                )
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Color(0xFFA5B4FC),
                                modifier = Modifier.size(10.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "GRAB",
                                color = Color(0xFFE0E7FF),
                                fontSize = 8.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.width(5.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Close",
                        tint = Color(0xFF71717A),
                        modifier = Modifier
                            .size(15.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onClose() }
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(5.dp))

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Shelf empty · Tap + GRAB to save clipboard",
                    color = Color(0xFF9898A4),
                    fontSize = 11.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    val isCopied = copiedId == item.id
                    val accent = when (item.kind) {
                        ShelfItemKind.OTP -> Color(0xFF30D158)
                        ShelfItemKind.URL -> Color(0xFF38BDF8)
                        ShelfItemKind.TEXT -> Color(0xFF818CF8)
                    }
                    Row(
                        modifier = Modifier
                            .animateItemPlacement(
                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 480f)
                            )
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x9C0A0B14))
                            .border(
                                0.6.dp,
                                if (item.pinned) accent.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (DropShelfManager.copyToClipboard(context, item)) {
                                    copiedId = item.id
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                }
                            }
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (item.kind) {
                                ShelfItemKind.OTP -> Icons.Rounded.Lock
                                ShelfItemKind.URL -> Icons.Rounded.Link
                                ShelfItemKind.TEXT -> Icons.Rounded.ContentCopy
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(7.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isCopied) "Copied ✓" else item.previewLabel,
                                color = if (isCopied) Color(0xFF4ADE80) else accent,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = item.text,
                                color = Color.White,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (item.kind == ShelfItemKind.URL) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Open Link",
                                tint = Color(0xFF7DD3FC),
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable {
                                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                                        DropShelfManager.openUrl(context, item.text)
                                        onClose()
                                    }
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pin",
                            tint = if (item.pinned) Color(0xFFFFD60A) else Color(0xFF52525B),
                            modifier = Modifier
                                .size(13.dp)
                                .clickable {
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                    DropShelfManager.togglePin(item.id)
                                }
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove",
                            tint = Color(0xFF71717A),
                            modifier = Modifier
                                .size(13.dp)
                                .clickable {
                                    performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                                    DropShelfManager.removeItem(item.id)
                                }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dual Zero-Popup Notch Edge Scrubbers: Brightness (Left) and Media Volume (Right).
 */
@Composable
fun EdgeScrubberContent(
    headerHeight: Dp,
    cutoutBounds: CutoutBounds,
    scrubberState: EdgeScrubberState,
    hapticsEnabled: Boolean,
    onSetBrightness: (Float) -> Unit,
    onSetVolume: (Float) -> Unit,
    onRequestBrightnessPermission: () -> Unit,
    onClose: () -> Unit
) {
    val view = LocalView.current
    val brightnessPct = (scrubberState.brightnessFraction * 100f).roundToInt().coerceIn(0, 100)
    val volumePct = (scrubberState.volumeFraction * 100f).roundToInt().coerceIn(0, 100)
    val brActive = scrubberState.activeSide == EdgeScrubberSide.BRIGHTNESS
    val volActive = scrubberState.activeSide == EdgeScrubberSide.VOLUME

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 5.dp)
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
                ) { onClose() },
            horizontalPadding = 0.dp,
            leftContent = {
                Text(
                    text = "DISPLAY",
                    color = if (brActive) Color(0xFFFDE68A) else Color(0xFF9898A2),
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.7.sp
                )
            },
            rightContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "MEDIA",
                        color = if (volActive) Color(0xFF7DD3FC) else Color(0xFF9898A2),
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.7.sp
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Close",
                        tint = Color(0xFF71717A),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Bar: Screen Brightness
            ScrubberBarCard(
                fraction = scrubberState.brightnessFraction,
                percentText = if (scrubberState.canWriteSettings) "$brightnessPct%" else "GRANT",
                accentColor = Color(0xFFFBBF24),
                highlighted = brActive,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessHigh,
                        contentDescription = "Brightness",
                        tint = if (brActive) Color.White else Color(0xFFFDE68A),
                        modifier = Modifier.size(15.dp)
                    )
                },
                onAdjust = { f ->
                    if (scrubberState.canWriteSettings) {
                        onSetBrightness(f)
                    } else {
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CLOCK_TICK)
                        onRequestBrightnessPermission()
                    }
                },
                onTapAction = {
                    if (!scrubberState.canWriteSettings) {
                        performIslandHaptic(view, hapticsEnabled, HapticFeedbackConstants.CONFIRM)
                        onRequestBrightnessPermission()
                    }
                },
                modifier = Modifier.weight(1f)
            )

            // Right Bar: Media Volume
            ScrubberBarCard(
                fraction = scrubberState.volumeFraction,
                percentText = "$volumePct%",
                accentColor = Color(0xFF38BDF8),
                highlighted = volActive,
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = "Volume",
                        tint = if (volActive) Color.White else Color(0xFF7DD3FC),
                        modifier = Modifier.size(15.dp)
                    )
                },
                onAdjust = onSetVolume,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ScrubberBarCard(
    fraction: Float,
    percentText: String,
    accentColor: Color,
    highlighted: Boolean,
    icon: @Composable () -> Unit,
    onAdjust: (Float) -> Unit,
    onTapAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val animatedFrac by animateFloatAsState(
        targetValue = clamped.coerceAtLeast(0.04f),
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 920f),
        label = "scrubberBarFill"
    )
    val currentOnAdjust by rememberUpdatedState(onAdjust)
    val currentOnTapAction by rememberUpdatedState(onTapAction)
    val needsGrant by rememberUpdatedState(percentText == "GRANT")
    val scrubberFillBrush = remember(accentColor) {
        Brush.horizontalGradient(
            colors = listOf(accentColor.copy(alpha = 0.32f), accentColor.copy(alpha = 0.62f))
        )
    }
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xAD090B14))
            .border(
                width = if (highlighted) 1.dp else 0.7.dp,
                color = if (highlighted) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp)
            )
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val tapAction = currentOnTapAction
                    if (tapAction != null && needsGrant) {
                        tapAction()
                    } else if (size.width > 0) {
                        currentOnAdjust((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        currentOnAdjust((change.position.x / size.width.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animatedFrac)
                .fillMaxHeight()
                .background(scrubberFillBrush)
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            icon()
            Text(
                text = percentText,
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                style = TextStyle(
                    fontFeatureSettings = "tnum",
                    shadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1f), blurRadius = 4f)
                ),
                maxLines = 1
            )
        }
    }
}
