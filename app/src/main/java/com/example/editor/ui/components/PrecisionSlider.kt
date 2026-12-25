package com.example.editor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.SlateMuted
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Tactile darkroom precision slider with tick marks, zero-center snap haptic,
 * monospace live readout, and double-tap to reset to default.
 */
@Composable
fun PrecisionRulerSlider(
    label: String,
    value: Float,
    minValue: Float,
    maxValue: Float,
    defaultValue: Float = 0f,
    valueFormatter: (Float) -> String = { v ->
        val r = v.roundToInt()
        if (r > 0 && minValue < 0f) "+$r" else "$r"
    },
    onValueChange: (Float) -> Unit,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {},
    onReset: () -> Unit = { onValueChange(defaultValue) },
    modifier: Modifier = Modifier,
    testTag: String = "precision_slider",
) {
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnReset by rememberUpdatedState(onReset)

    var trackWidthPx by remember { mutableFloatStateOf(1f) }
    var wasAtZero by remember { mutableStateOf(abs(value - defaultValue) < 0.5f) }

    val range = (maxValue - minValue).coerceAtLeast(0.001f)
    val fraction = ((value - minValue) / range).coerceIn(0f, 1f)
    val defaultFraction = ((defaultValue - minValue) / range).coerceIn(0f, 1f)
    val isModified = abs(value - defaultValue) > 0.5f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 1.1.sp,
                    fontWeight = if (isModified) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isModified) MaterialTheme.colorScheme.onSurface else SlateMuted,
            )
            Text(
                text = valueFormatter(value),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isModified) AmberBright else SlateMuted,
            )
        }

        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(testTag)
                .pointerInput(minValue, maxValue, defaultValue) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnReset()
                        },
                        onTap = { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val pad = 12.dp.toPx()
                            val usable = (w - pad * 2).coerceAtLeast(1f)
                            val f = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                            val newVal = snapNearDefault(minValue + f * range, defaultValue, range)
                            currentOnDragStart()
                            currentOnChange(newVal)
                            currentOnDragEnd()
                        },
                    )
                }
                .pointerInput(minValue, maxValue, defaultValue) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            trackWidthPx = size.width.toFloat().coerceAtLeast(1f)
                            currentOnDragStart()
                        },
                        onDragEnd = { currentOnDragEnd() },
                        onDragCancel = { currentOnDragEnd() },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pad = 12.dp.toPx()
                            val usable = (trackWidthPx - pad * 2).coerceAtLeast(1f)
                            val delta = (dragAmount / usable) * range
                            val raw = (currentValue + delta).coerceIn(minValue, maxValue)
                            val snapped = snapNearDefault(raw, defaultValue, range)
                            val nowAtZero = abs(snapped - defaultValue) < 0.01f
                            if (nowAtZero && !wasAtZero) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            wasAtZero = nowAtZero
                            currentOnChange(snapped)
                        },
                    )
                },
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                val pad = 12.dp.toPx()
                val usableW = (size.width - pad * 2).coerceAtLeast(1f)
                val centerY = size.height / 2f

                // Precision tick marks
                val tickCount = 32
                for (i in 0..tickCount) {
                    val tf = i.toFloat() / tickCount
                    val x = pad + tf * usableW
                    val isMajor = i % 8 == 0
                    val tickHalf = if (isMajor) 8.dp.toPx() else 4.dp.toPx()
                    val betweenDefaultAndValue = tf in minOf(fraction, defaultFraction)..maxOf(fraction, defaultFraction)
                    val tickColor = when {
                        betweenDefaultAndValue && isModified -> AmberAccent.copy(alpha = if (isMajor) 0.9f else 0.55f)
                        isMajor -> SlateMuted.copy(alpha = 0.5f)
                        else -> ObsidianBorder.copy(alpha = 0.7f)
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(x, centerY - tickHalf),
                        end = Offset(x, centerY + tickHalf),
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    )
                }

                // Base track rail
                drawRoundRect(
                    color = ObsidianSurfaceHighest,
                    topLeft = Offset(pad, centerY - 2.dp.toPx()),
                    size = Size(usableW, 4.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )

                // Active amber segment between default and current value
                val startX = pad + minOf(fraction, defaultFraction) * usableW
                val endX = pad + maxOf(fraction, defaultFraction) * usableW
                if (endX - startX > 1f) {
                    drawRoundRect(
                        color = AmberAccent,
                        topLeft = Offset(startX, centerY - 2.dp.toPx()),
                        size = Size(endX - startX, 4.dp.toPx()),
                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    )
                }

                // Default notch dot
                val zeroX = pad + defaultFraction * usableW
                drawCircle(
                    color = SlateMuted,
                    radius = 2.5.dp.toPx(),
                    center = Offset(zeroX, centerY - 12.dp.toPx()),
                )

                // Tactile pill thumb
                val thumbX = pad + fraction * usableW
                drawRoundRect(
                    color = if (isModified) AmberBright else onSurfaceColor,
                    topLeft = Offset(thumbX - 2.5.dp.toPx(), centerY - 11.dp.toPx()),
                    size = Size(5.dp.toPx(), 22.dp.toPx()),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                )
            }
        }
    }
}

private fun snapNearDefault(raw: Float, defaultValue: Float, range: Float): Float {
    val threshold = range * 0.015f
    return if (abs(raw - defaultValue) <= threshold) defaultValue else raw
}
