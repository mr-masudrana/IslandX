package com.islandx.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.islandx.app.ui.components.IslandHaptics
import kotlin.math.roundToInt

@Composable
fun MinimalSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val trackColor by animateColorAsState(
        targetValue = when {
            checked && darkTheme -> Color(0xFF22C55E)
            checked -> Color(0xFF141518)
            darkTheme -> Color(0xFF272A30)
            else -> Color(0xFFE7E5DF)
        },
        animationSpec = tween(200),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
        label = "switchThumb"
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
        label = "switchScale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .size(width = 44.dp, height = 26.dp)
            .clip(CircleShape)
            .background(trackColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(0.5.dp, Color.Black.copy(alpha = 0.06f), CircleShape)
        )
    }
}

/**
 * High-precision calibration slider + 1dp mechanical steppers (- / +).
 * Smooth local float drag prevents frame jank and integer thumb jumping.
 */
@Composable
fun PrecisionControlRow(
    title: String,
    value: Int,
    minValue: Int,
    maxValue: Int,
    unit: String,
    hapticsEnabled: Boolean,
    onPreviewValue: (Int) -> Unit,
    onCommitValue: (Int) -> Unit,
    darkTheme: Boolean = false
) {
    val view = LocalView.current
    val span = (maxValue - minValue).coerceAtLeast(1)

    val currentPreview by rememberUpdatedState(onPreviewValue)
    val currentCommit by rememberUpdatedState(onCommitValue)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember {
        mutableFloatStateOf(((value - minValue).toFloat() / span.toFloat()).coerceIn(0f, 1f))
    }
    var lastEmittedInt by remember { mutableIntStateOf(value) }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            dragFraction = ((value - minValue).toFloat() / span.toFloat()).coerceIn(0f, 1f)
            lastEmittedInt = value
        }
    }

    val activeFraction = if (isDragging) {
        dragFraction
    } else {
        ((value - minValue).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    }

    val shownInt = if (isDragging) {
        (minValue + (dragFraction * span)).roundToInt().coerceIn(minValue, maxValue)
    } else {
        value.coerceIn(minValue, maxValue)
    }

    val signedValue = if (minValue < 0 && shownInt > 0) "+$shownInt" else "$shownInt"

    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = if (darkTheme) Color(0xFFF4F4F6) else Color(0xFF17171A),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        when {
                            isDragging && darkTheme -> Color(0x3322C55E)
                            isDragging -> Color(0xFFFFEDE5)
                            darkTheme -> Color(0xFF202227)
                            else -> Color(0xFFF3F3EF)
                        }
                    )
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "$signedValue$unit",
                    color = when {
                        isDragging && darkTheme -> Color(0xFF4ADE80)
                        isDragging -> Color(0xFFE05319)
                        darkTheme -> Color(0xFFE4E4E7)
                        else -> Color(0xFF17171A)
                    },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepperChip(
                label = "−",
                enabled = value > minValue,
                darkTheme = darkTheme,
                onClick = {
                    val next = (value - 1).coerceIn(minValue, maxValue)
                    IslandHaptics.trigger(view.context, view, hapticsEnabled, IslandHaptics.Style.TICK)
                    onPreviewValue(next)
                    onCommitValue(next)
                }
            )

            Spacer(Modifier.width(10.dp))

            val thumbSize by animateDpAsState(
                targetValue = if (isDragging) 16.dp else 13.dp,
                animationSpec = tween(110),
                label = "calThumb"
            )

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .pointerInput(minValue, maxValue) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val target = (minValue + frac * span).roundToInt().coerceIn(minValue, maxValue)
                            IslandHaptics.trigger(view.context, view, currentHaptics, IslandHaptics.Style.TICK)
                            currentPreview(target)
                            currentCommit(target)
                        }
                    }
                    .pointerInput(minValue, maxValue) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragFraction = frac
                                val rounded = (minValue + frac * span).roundToInt().coerceIn(minValue, maxValue)
                                lastEmittedInt = rounded
                                currentPreview(rounded)
                            },
                            onDragEnd = {
                                val finalVal = (minValue + dragFraction * span).roundToInt().coerceIn(minValue, maxValue)
                                isDragging = false
                                currentPreview(finalVal)
                                currentCommit(finalVal)
                            },
                            onDragCancel = {
                                val lastVal = lastEmittedInt.coerceIn(minValue, maxValue)
                                isDragging = false
                                currentCommit(lastVal)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                dragFraction = frac
                                val rounded = (minValue + frac * span).roundToInt().coerceIn(minValue, maxValue)
                                if (rounded != lastEmittedInt) {
                                    lastEmittedInt = rounded
                                    IslandHaptics.trigger(view.context, view, currentHaptics, IslandHaptics.Style.TICK)
                                    currentPreview(rounded)
                                }
                            }
                        )
                    }
            ) {
                val trackH = 4.dp.toPx()
                val cy = size.height / 2f
                val trackY = cy - trackH / 2f
                val r = CornerRadius(trackH / 2f)

                drawRoundRect(
                    color = if (darkTheme) Color(0xFF282B31) else Color(0xFFE7E7E2),
                    topLeft = Offset(0f, trackY),
                    size = Size(size.width, trackH),
                    cornerRadius = r
                )

                val activeAccent = if (darkTheme) Color(0xFF22C55E) else Color(0xFF17171A)
                val dragAccent = if (darkTheme) Color(0xFF4ADE80) else Color(0xFFFF6B2C)

                // Zero center tick mark for bipolar sliders (e.g. X Shift)
                if (minValue < 0 && maxValue > 0) {
                    val zeroX = (-minValue.toFloat() / span.toFloat()) * size.width
                    drawLine(
                        color = if (darkTheme) Color(0xFF525660) else Color(0xFFB8B8B0),
                        start = Offset(zeroX, cy - 6.dp.toPx()),
                        end = Offset(zeroX, cy + 6.dp.toPx()),
                        strokeWidth = 1.4.dp.toPx()
                    )
                    val thumbX = activeFraction * size.width
                    val startX = minOf(zeroX, thumbX)
                    val barW = kotlin.math.abs(thumbX - zeroX)
                    if (barW > 0f) {
                        drawRoundRect(
                            color = if (isDragging) dragAccent else activeAccent,
                            topLeft = Offset(startX, trackY),
                            size = Size(barW, trackH),
                            cornerRadius = r
                        )
                    }
                } else {
                    val activeW = activeFraction * size.width
                    if (activeW > 0f) {
                        drawRoundRect(
                            color = if (isDragging) dragAccent else activeAccent,
                            topLeft = Offset(0f, trackY),
                            size = Size(activeW, trackH),
                            cornerRadius = r
                        )
                    }
                }

                val tR = thumbSize.toPx() / 2f
                val thumbX = (activeFraction * size.width).coerceIn(tR, (size.width - tR).coerceAtLeast(tR))
                drawCircle(
                    color = if (isDragging) dragAccent else activeAccent,
                    radius = tR + 1.4.dp.toPx(),
                    center = Offset(thumbX, cy)
                )
                drawCircle(
                    color = if (darkTheme) Color(0xFF0E0F11) else Color.White,
                    radius = (tR - 1.dp.toPx()).coerceAtLeast(3f),
                    center = Offset(thumbX, cy)
                )
            }

            Spacer(Modifier.width(10.dp))

            StepperChip(
                label = "+",
                enabled = value < maxValue,
                darkTheme = darkTheme,
                onClick = {
                    val next = (value + 1).coerceIn(minValue, maxValue)
                    IslandHaptics.trigger(view.context, view, hapticsEnabled, IslandHaptics.Style.TICK)
                    onPreviewValue(next)
                    onCommitValue(next)
                }
            )
        }
    }
}

@Composable
private fun StepperChip(
    label: String,
    enabled: Boolean,
    darkTheme: Boolean = false,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.88f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 480f),
        label = "stepperScale"
    )
    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .size(30.dp)
            .clip(CircleShape)
            .background(
                when {
                    darkTheme && enabled -> Color(0xFF202227)
                    darkTheme -> Color(0xFF17191D)
                    enabled -> Color(0xFFF3F3EF)
                    else -> Color(0xFFF7F7F5)
                }
            )
            .border(
                width = 0.6.dp,
                color = when {
                    darkTheme && enabled -> Color(0xFF2F333B)
                    darkTheme -> Color(0xFF202227)
                    enabled -> Color(0xFFE2E2DC)
                    else -> Color(0xFFEDEDEA)
                },
                shape = CircleShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                darkTheme && enabled -> Color.White
                darkTheme -> Color(0xFF525660)
                enabled -> Color(0xFF17171A)
                else -> Color(0xFFB5B5BC)
            },
            fontSize = 14.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}
