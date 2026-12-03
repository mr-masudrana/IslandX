package com.islandx.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.engine.CutoutBounds
import com.islandx.app.state.IslandAppearanceSettings
import com.islandx.app.state.IslandDimensions
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val StudioEmerald = Color(0xFF22C55E)
val StudioEmeraldBright = Color(0xFF34D399)
val StudioObsidian = Color(0xFF0E0F11)
val StudioCharcoalCard = Color(0xFF17181C)
val StudioCharcoalBorder = Color(0xFF272930)
val StudioPeachWarm = Color(0xFFE7B6A0)

/**
 * Interlocking twin-capsule monogram mark matching clean studio top branding.
 */
@Composable
fun IslandBrandMark(
    tint: Color = Color(0xFF141518),
    modifier: Modifier = Modifier.size(34.dp, 20.dp)
) {
    Canvas(modifier = modifier) {
        val stroke = 2.6.dp.toPx()
        val capH = size.height * 0.66f
        val capW = size.width * 0.56f
        drawRoundRect(
            color = tint,
            topLeft = Offset(stroke * 0.5f, stroke * 0.5f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(capH / 2f),
            style = Stroke(width = stroke)
        )
        drawRoundRect(
            color = tint,
            topLeft = Offset(size.width - capW - stroke * 0.5f, size.height - capH - stroke * 0.5f),
            size = Size(capW, capH),
            cornerRadius = CornerRadius(capH / 2f),
            style = Stroke(width = stroke)
        )
    }
}

/**
 * Crisp 44dp circular navigation button used in light Overview and dark Obsidian studio views.
 */
@Composable
fun CircleNavButton(
    icon: ImageVector,
    contentDescription: String,
    darkTheme: Boolean,
    highlighted: Boolean = false,
    badgeDot: Boolean = false,
    sizeDp: Dp = 42.dp,
    onClick: () -> Unit
) {
    val bg = when {
        highlighted -> Color.White
        darkTheme -> Color(0xFF1D1F24)
        else -> Color(0xFFF3F4F6)
    }
    val fg = when {
        highlighted -> Color(0xFF111214)
        darkTheme -> Color(0xFFE5E7EB)
        else -> Color(0xFF141518)
    }
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = 0.75.dp,
                color = if (darkTheme && !highlighted) Color(0xFF2B2E36) else Color(0xFFE6E7EA),
                shape = CircleShape
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        if (badgeDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(9.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFEF4444))
            )
        }
    }
}

/**
 * Layered animated emerald bar-wave graphic shown inside the dark Design card on Overview.
 */
@Composable
fun OverviewAuroraMiniChart(
    flowStrength: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "overviewMiniWave")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    Canvas(modifier = modifier) {
        val barCount = 13
        val spacing = size.width / barCount
        val barW = spacing * 0.62f

        for (i in 0 until barCount) {
            val t = i.toFloat() / (barCount - 1)
            val normH = (0.34f + 0.56f * (0.5f + 0.5f * sin(phase + i * 0.62f)) * (0.55f + 0.45f * flowStrength))
                .coerceIn(0.24f, 0.94f)
            val h = size.height * normH
            val x = i * spacing + (spacing - barW) * 0.5f
            val y = size.height - h
            val isBright = i >= barCount / 2 && i % 2 == 0
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = if (isBright) {
                        listOf(Color(0xFF34D399), Color(0x6610B981), Color(0x1110B981))
                    } else {
                        listOf(Color(0xFF2B2E35), Color(0xFF1B1D22))
                    },
                    startY = y,
                    endY = size.height
                ),
                topLeft = Offset(x, y),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f)
            )
        }

        val linePath = Path()
        val steps = 28
        for (s in 0..steps) {
            val fx = s.toFloat() / steps
            val x = fx * size.width
            val y = size.height * (0.48f - 0.16f * sin(phase + fx * 6.0f))
            if (s == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
        }
        drawPath(
            path = linePath,
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Miniature orbital radar graphic embedded on the frosted stacked Overview card.
 */
@Composable
fun OverviewMiniRadarGraphic(
    isServiceRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "miniRadar")
    val sweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "miniRadarSweep"
    )
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val rMax = size.minDimension / 2f
        val stroke = 1.dp.toPx()
        listOf(0.95f, 0.72f, 0.48f).forEach { factor ->
            drawCircle(
                color = Color(0xFF141518).copy(alpha = 0.16f),
                radius = rMax * factor,
                center = c,
                style = Stroke(width = stroke)
            )
        }
        drawArc(
            brush = Brush.sweepGradient(
                0.0f to Color.Transparent,
                0.65f to if (isServiceRunning) StudioEmerald.copy(alpha = 0.36f) else Color(0x336B7280),
                1.0f to Color.Transparent,
                center = c
            ),
            startAngle = sweep,
            sweepAngle = 110f,
            useCenter = true,
            topLeft = Offset(c.x - rMax * 0.9f, c.y - rMax * 0.9f),
            size = Size(rMax * 1.8f, rMax * 1.8f)
        )
        drawCircle(
            color = if (isServiceRunning) StudioEmerald else Color(0xFF9CA3AF),
            radius = 4.5.dp.toPx(),
            center = c
        )
    }
}

/**
 * Dark Emerald + Warm Peach Fluid Aurora & Hatched Spectrum Visualizer backing the Live Design Stage.
 * Styled directly after the middle reference panel.
 */
@Composable
fun EmeraldAuroraWaveStage(
    appearance: IslandAppearanceSettings,
    scalePercent: Int,
    onScaleDelta: (Int) -> Unit,
    previewContent: @Composable () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "auroraStage")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auroraPhase"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(StudioObsidian)
            .border(0.75.dp, StudioCharcoalBorder, RoundedCornerShape(28.dp))
    ) {
        // Rich procedural backdrop: emerald ambient, hatched vertical spectrum capsules, peach foreground hills
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(274.dp)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height
            val flowNorm = (appearance.flowIntensityPercent / 100f).coerceIn(0.15f, 1f)

            // Back emerald luminous haze
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0x2810B981),
                        Color(0x5516A34A),
                        Color(0x2010B981)
                    ),
                    startY = h * 0.14f,
                    endY = h
                )
            )

            // Vertical spectrum capsule bars with crisp diagonal stripe texture + white-mint gradient fill
            val bars = 11
            val leftPad = w * 0.14f
            val usableW = w * 0.82f
            val slotW = usableW / bars
            val pillW = slotW * 0.64f
            val barHeights = floatArrayOf(0.46f, 0.56f, 0.42f, 0.72f, 0.80f, 0.58f, 0.86f, 0.62f, 0.90f, 0.64f, 0.78f)

            for (i in 0 until bars) {
                val mod = 0.06f * sin(wavePhase + i * 0.75f) * flowNorm
                val frac = (barHeights[i] + mod).coerceIn(0.24f, 0.94f)
                val barH = h * 0.76f * frac
                val bx = leftPad + i * slotW + (slotW - pillW) * 0.5f
                val by = h - barH - h * 0.06f
                val isLit = i in 3..9 && i % 2 == 1

                val barPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = Rect(bx, by, bx + pillW, by + barH),
                            cornerRadius = CornerRadius(pillW / 2f)
                        )
                    )
                }

                if (isLit) {
                    drawPath(
                        path = barPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0x6634D399),
                                Color(0xCCBBF7D0),
                                Color(0xF5FFFFFF)
                            ),
                            startY = by,
                            endY = by + barH
                        )
                    )
                } else {
                    drawPath(
                        path = barPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0x40FFFFFF),
                                Color(0x181F2937),
                                Color(0x38059669)
                            ),
                            startY = by,
                            endY = by + barH
                        )
                    )
                    clipPath(barPath) {
                        val stripeStep = 5.5.dp.toPx()
                        var sx = bx - barH
                        while (sx < bx + pillW + barH) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.11f),
                                start = Offset(sx, by + barH),
                                end = Offset(sx + barH * 0.55f, by),
                                strokeWidth = 1.dp.toPx()
                            )
                            sx += stripeStep
                        }
                    }
                }
            }

            // Thin luminous wave polyline above bars
            val waveLine = Path()
            val pts = 32
            for (p in 0..pts) {
                val fx = p.toFloat() / pts
                val px = leftPad * 0.4f + fx * (w - leftPad * 0.5f)
                val py = h * (0.40f - 0.09f * sin(wavePhase * 0.9f + fx * 7.2f))
                if (p == 0) waveLine.moveTo(px, py) else waveLine.lineTo(px, py)
            }
            drawPath(
                path = waveLine,
                color = Color.White.copy(alpha = 0.65f),
                style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)
            )

            // Foreground smooth terracotta / peach organic wave hill anchored along bottom
            val hillPath = Path().apply {
                moveTo(0f, h)
                lineTo(0f, h * 0.72f)
                val hillPts = 24
                for (k in 0..hillPts) {
                    val fx = k.toFloat() / hillPts
                    val px = fx * w
                    val py = h * (0.76f + 0.08f * sin(wavePhase + fx * 5.2f) + 0.04f * cos(fx * 9.5f))
                    lineTo(px, py)
                }
                lineTo(w, h)
                close()
            }
            drawPath(
                path = hillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xD8E8B8A2),
                        Color(0xC89E7565),
                        Color(0xB82D1F1A)
                    ),
                    startY = h * 0.68f,
                    endY = h
                )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            previewContent()

            Spacer(modifier = Modifier.height(10.dp))

            // Floating + / - Scale Controls styled cleanly on left over the aurora wave
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC24262B))
                            .border(0.75.dp, Color(0xFF363942), CircleShape)
                            .clickable { onScaleDelta(5) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Light)
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC24262B))
                            .border(0.75.dp, Color(0xFF363942), CircleShape)
                            .clickable { onScaleDelta(-5) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("−", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Light)
                    }
                }

                Box(
                    modifier = Modifier
                        .padding(bottom = 10.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA0E0F11))
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Scale $scalePercent% · ${appearance.theme.label}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/**
 * Concentric Orbital Cutout Radar visualizing physical cutout placement, gesture axes, and live modules.
 * Styled directly after the right-hand radar reference screen.
 */
@Composable
fun CutoutOrbitalRadarCard(
    cutoutBounds: CutoutBounds,
    dimensions: IslandDimensions,
    appearance: IslandAppearanceSettings,
    isServiceRunning: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orbitalRadar")
    val radarAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarSweep"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "radarPulse"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(StudioObsidian)
            .border(0.75.dp, StudioCharcoalBorder, RoundedCornerShape(28.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val shiftPx = (dimensions.xOffset.coerceIn(-120, 120) / 180f) * (size.width * 0.14f)
                val center = Offset((size.width / 2f) + shiftPx, size.height / 2f)
                val maxR = size.minDimension * 0.45f
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 8f), 0f)

                // Concentric dashed orbital rings
                listOf(1.0f, 0.80f, 0.60f, 0.40f).forEachIndexed { idx, factor ->
                    drawCircle(
                        color = Color.White.copy(alpha = if (idx == 0) 0.12f else 0.08f),
                        radius = maxR * factor,
                        center = center,
                        style = Stroke(width = 1.dp.toPx(), pathEffect = if (idx % 2 == 0) dashEffect else null)
                    )
                }

                // Polygonal radar web anchored around center (echoing faceted radar polygon in reference)
                val polyRadiusFactors = floatArrayOf(0.84f, 0.72f, 0.88f, 0.66f, 0.78f, 0.70f)
                val polyPath = Path()
                for (i in 0 until 6) {
                    val ang = ((i * 60.0 - 25.0) * PI / 180.0).toFloat()
                    val pr = maxR * polyRadiusFactors[i]
                    val px = center.x + pr * cos(ang)
                    val py = center.y + pr * sin(ang)
                    if (i == 0) polyPath.moveTo(px, py) else polyPath.lineTo(px, py)
                }
                polyPath.close()

                drawPath(
                    path = polyPath,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0x5522C55E),
                            Color(0x2210B981),
                            Color(0x141F2937)
                        ),
                        center = center,
                        radius = maxR
                    )
                )
                clipPath(polyPath) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.0f to Color.Transparent,
                            0.72f to if (isServiceRunning) StudioEmerald.copy(alpha = 0.45f) else Color(0x339CA3AF),
                            1.0f to Color.Transparent,
                            center = center
                        ),
                        startAngle = radarAngle,
                        sweepAngle = 120f,
                        useCenter = true,
                        topLeft = Offset(center.x - maxR, center.y - maxR),
                        size = Size(maxR * 2f, maxR * 2f)
                    )
                }

                // Active feature/telemetry dots orbiting across sectors
                val activeNodes = listOf(
                    Triple(-32f, 0.36f, appearance.enableCalls),
                    Triple(22f, 0.56f, appearance.enableMedia),
                    Triple(72f, 0.44f, appearance.enableNotifications),
                    Triple(130f, 0.52f, appearance.enableOtpDetection),
                    Triple(195f, 0.38f, appearance.quickCallsEnabled),
                    Triple(250f, 0.60f, appearance.doubleTapScannerEnabled),
                    Triple(305f, 0.70f, appearance.enableLiveActivities),
                    Triple(12f, 0.76f, appearance.hideInCamera),
                    Triple(156f, 0.78f, appearance.enableChargingAlerts),
                    Triple(225f, 0.74f, appearance.enableBluetoothAlerts)
                )
                activeNodes.forEachIndexed { idx, (deg, radF, enabled) ->
                    val rad = (deg * PI / 180.0).toFloat()
                    val r = maxR * radF
                    val pt = Offset(center.x + r * cos(rad), center.y + r * sin(rad))
                    val dotColor = when {
                        enabled && idx < 4 -> StudioEmeraldBright
                        enabled -> Color.White.copy(alpha = 0.85f)
                        else -> Color(0xFF4B5563)
                    }
                    if (enabled && idx < 4) {
                        drawCircle(
                            color = StudioEmerald.copy(alpha = 0.25f),
                            radius = 6.5.dp.toPx() * pulse,
                            center = pt
                        )
                    }
                    drawCircle(
                        color = dotColor,
                        radius = if (enabled) 3.4.dp.toPx() else 2.2.dp.toPx(),
                        center = pt
                    )
                }

                // Central live Island capsule silhouette reflecting exact idleWidth x idleHeight proportions
                val pillW = (dimensions.idleWidth.coerceIn(36, 160) * 0.78f).dp.toPx()
                val pillH = (dimensions.idleHeight.coerceIn(22, 40) * 0.78f).dp.toPx()
                drawRoundRect(
                    color = Color.Black,
                    topLeft = Offset(center.x - pillW / 2f, center.y - pillH / 2f),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH / 2f)
                )
                drawRoundRect(
                    color = if (isServiceRunning) StudioEmerald else Color(0xFF6B7280),
                    topLeft = Offset(center.x - pillW / 2f, center.y - pillH / 2f),
                    size = Size(pillW, pillH),
                    cornerRadius = CornerRadius(pillH / 2f),
                    style = Stroke(width = 1.4.dp.toPx())
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (cutoutBounds.hasCutout) {
                    "Cutout ${cutoutBounds.widthDp.toInt()}×${cutoutBounds.heightDp.toInt()}dp · Shift ${dimensions.xOffset}dp"
                } else {
                    "Capsule ${dimensions.idleWidth}×${dimensions.idleHeight}dp · X:${dimensions.xOffset} Y:${dimensions.yOffset}"
                },
                color = Color(0xFF9CA3AF),
                fontSize = 11.5.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isServiceRunning) StudioEmerald else Color(0xFF6B7280))
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = appearance.cutoutAnchorMode.label,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
