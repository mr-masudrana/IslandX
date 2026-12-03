package com.islandx.app.engine

import android.os.Build
import android.view.DisplayCutout
import android.view.WindowInsets
import androidx.compose.runtime.Immutable
import com.islandx.app.state.CutoutAnchorMode
import com.islandx.app.state.IslandDimensions
import kotlin.math.roundToInt

@Immutable
data class CutoutBounds(
    val centerOffsetDp: Float = 0f, // Horizontal shift of cutout center from screen center in dp
    val topDp: Float = 0f,          // Top edge in dp
    val bottomDp: Float = 31.6f,    // Bottom edge in dp
    val widthDp: Float = 22f,       // Physical cutout width in dp
    val heightDp: Float = 31.6f,    // Physical cutout height in dp
    val hasCutout: Boolean = false
) {
    /**
     * Ideal clear exclusion width around camera hole (physical lens + tight glass margin).
     */
    val clearZoneDp: Float
        get() = (widthDp + 9f).coerceIn(28f, 64f)
}

object CutoutHelper {
    fun computeAutoDimensions(
        bounds: CutoutBounds,
        screenWidthDp: Float = 392f,
        anchorMode: CutoutAnchorMode = CutoutAnchorMode.AUTO
    ): IslandDimensions {
        val xOffset = when (anchorMode) {
            CutoutAnchorMode.AUTO -> {
                if (bounds.hasCutout) bounds.centerOffsetDp.roundToInt().coerceIn(-180, 180) else 0
            }
            CutoutAnchorMode.CENTER -> 0
            CutoutAnchorMode.LEFT -> -((screenWidthDp * 0.28f).roundToInt()).coerceIn(24, 180)
            CutoutAnchorMode.RIGHT -> ((screenWidthDp * 0.28f).roundToInt()).coerceIn(24, 180)
        }
        val idleHeight = if (bounds.hasCutout) {
            (bounds.heightDp + 4f).roundToInt().coerceIn(24, 38)
        } else {
            28
        }
        val idleWidth = if (bounds.hasCutout) {
            (bounds.widthDp + 38f).roundToInt().coerceIn(58, 160)
        } else {
            64
        }
        val yOffset = if (bounds.hasCutout) {
            bounds.topDp.roundToInt().coerceIn(2, 16)
        } else {
            6
        }
        val cornerRadius = (idleHeight / 2f).roundToInt().coerceIn(6, 20)
        return IslandDimensions(
            xOffset = xOffset,
            yOffset = yOffset,
            idleWidth = idleWidth,
            idleHeight = idleHeight,
            cornerRadius = cornerRadius
        )
    }
    fun extractCutoutBounds(
        windowInsets: WindowInsets?,
        density: Float,
        displayWidthPx: Int = 1080
    ): CutoutBounds {
        val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            windowInsets?.displayCutout
        } else {
            null
        }
        return extractFromDisplayCutout(cutout, density, displayWidthPx, windowLeftPx = 0)
    }

    fun extractFromDisplayCutout(
        cutout: DisplayCutout?,
        density: Float,
        displayWidthPx: Int = 1080,
        windowLeftPx: Int = 0
    ): CutoutBounds {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && cutout != null && density > 0f) {
            val rect = cutout.boundingRects.firstOrNull { !it.isEmpty }
            if (rect != null) {
                val screenCenterPx = displayWidthPx / 2f
                val cutoutCenterPx = ((rect.left + rect.right) / 2f) + windowLeftPx
                return CutoutBounds(
                    centerOffsetDp = (cutoutCenterPx - screenCenterPx) / density,
                    topDp = rect.top / density,
                    bottomDp = rect.bottom / density,
                    widthDp = rect.width() / density,
                    heightDp = rect.height() / density,
                    hasCutout = true
                )
            }
        }

        // Default centered single punch-hole fallback
        return CutoutBounds(
            centerOffsetDp = 0f,
            topDp = 0f,
            bottomDp = 31.6f,
            widthDp = 21.8f,
            heightDp = 31.6f,
            hasCutout = false
        )
    }
}
