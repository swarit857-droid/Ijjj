package com.example.editor.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AmberBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PrismBorderBrush
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SlateMuted
import kotlinx.coroutines.delay

@Composable
fun AiScanOverlay(
    actionLabel: String,
    startedAtMillis: Long,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "ai_scan_beam")
    val scanProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scan_y",
    )

    var elapsedSec by remember(startedAtMillis) { mutableIntStateOf(0) }
    LaunchedEffect(startedAtMillis) {
        while (true) {
            elapsedSec = ((System.currentTimeMillis() - startedAtMillis) / 1000L).toInt().coerceAtLeast(0)
            delay(500L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        // Sweeping luminous laser scan beam
        Canvas(modifier = Modifier.fillMaxSize()) {
            val beamY = size.height * scanProgress
            val bandHeight = size.height * 0.22f
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        PrismViolet.copy(alpha = 0.22f),
                        PrismCyan.copy(alpha = 0.42f),
                        Color.Transparent,
                    ),
                    startY = (beamY - bandHeight * 0.5f).coerceAtLeast(0f),
                    endY = (beamY + bandHeight * 0.5f).coerceAtMost(size.height),
                ),
                topLeft = Offset(0f, (beamY - bandHeight * 0.5f).coerceAtLeast(0f)),
                size = Size(size.width, bandHeight),
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, PrismCyan, PrismViolet, AmberBright, Color.Transparent),
                ),
                start = Offset(0f, beamY),
                end = Offset(size.width, beamY),
                strokeWidth = 3.dp.toPx(),
            )
        }

        // Frosted Dark Glass Status Pill
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color(0xE612141B),
            modifier = Modifier
                .border(1.dp, PrismBorderBrush, RoundedCornerShape(22.dp))
                .padding(horizontal = 4.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        color = PrismViolet,
                        trackColor = Color.White.copy(alpha = 0.1f),
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(44.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AmberBright,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "$actionLabel…",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${elapsedSec}s",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        color = PrismCyan,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = stringResource(R.string.ai_processing_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = SlateMuted,
                )
                Spacer(Modifier.height(2.dp))
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("ai_cancel_button"),
                ) {
                    Text(stringResource(R.string.action_cancel), color = AmberBright, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
