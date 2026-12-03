package com.islandx.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Crisp 4-column micro-pixelated equalizer rendered on a single Canvas with zero
 * per-frame allocations, driven by a single shared InfiniteTransition phase.
 */
@Composable
fun PixelEqualizer(
    isPlaying: Boolean,
    animate: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    if (!isPlaying || !animate) {
        Canvas(modifier = modifier.size(width = 18.dp, height = 14.dp)) {
            val colCount = 4
            val segW = size.width / (colCount * 1.6f)
            val gapX = (size.width - segW * colCount) / (colCount - 1)
            val segH = 2.dp.toPx()
            val yBase = (size.height - segH) / 2f
            val corner = CornerRadius(1.dp.toPx())
            for (i in 0 until colCount) {
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.55f),
                    topLeft = Offset(i * (segW + gapX), yBase),
                    size = Size(segW, segH),
                    cornerRadius = corner
                )
            }
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "pixelEqPhase")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "eqPhase"
    )

    Canvas(modifier = modifier.size(width = 18.dp, height = 14.dp)) {
        val colCount = 4
        val segW = size.width / (colCount * 1.6f)
        val gapX = (size.width - segW * colCount) / (colCount - 1)
        val maxSegments = 4
        val segGapY = 1.2.dp.toPx()
        val segH = (size.height - segGapY * (maxSegments - 1)) / maxSegments
        val corner = CornerRadius(0.8.dp.toPx())

        for (col in 0 until colCount) {
            val wave = abs(sin(phase + col * 1.15f))
            val activeSegs = (0.28f + wave * 0.72f).let { (it * maxSegments).toInt().coerceIn(1, maxSegments) }
            val x = col * (segW + gapX)
            for (row in 0 until activeSegs) {
                val y = size.height - ((row + 1) * segH) - (row * segGapY)
                val alpha = if (row == activeSegs - 1) 1f else 0.76f
                drawRoundRect(
                    color = accentColor.copy(alpha = alpha),
                    topLeft = Offset(x, y),
                    size = Size(segW, segH),
                    cornerRadius = corner
                )
            }
        }
    }
}
