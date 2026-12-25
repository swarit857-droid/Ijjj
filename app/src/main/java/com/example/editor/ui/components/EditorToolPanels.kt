package com.example.editor.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.FilterBAndW
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.engine.ImageProcessingEngine
import com.example.editor.model.AdjustParam
import com.example.editor.model.Adjustments
import com.example.editor.model.CropAspect
import com.example.editor.model.FilterPreset
import com.example.editor.model.FilterPresets
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.OnAmber
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.StudioSwatches
import kotlin.math.roundToInt

@Composable
fun PresetsPanel(
    thumbnail: Bitmap?,
    selectedPresetId: String,
    presetIntensity: Float,
    onSelectPreset: (String) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectedPresetId != "original") {
            PrecisionRulerSlider(
                label = stringResource(R.string.preset_intensity),
                value = presetIntensity * 100f,
                minValue = 0f,
                maxValue = 100f,
                defaultValue = 100f,
                valueFormatter = { "${it.roundToInt()}%" },
                onValueChange = { onIntensityChange(it / 100f) },
                onDragStart = onDragStart,
                onDragEnd = onDragEnd,
                testTag = "preset_intensity_slider",
            )
        }

        val thumbImg = remember(thumbnail) { thumbnail?.asImageBitmap() }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(FilterPresets.all, key = { it.id }) { preset ->
                PresetThumbnailItem(
                    preset = preset,
                    thumbnailBitmap = thumbImg,
                    selected = preset.id == selectedPresetId,
                    onClick = { onSelectPreset(preset.id) },
                )
            }
        }
    }
}

@Composable
private fun PresetThumbnailItem(
    preset: FilterPreset,
    thumbnailBitmap: androidx.compose.ui.graphics.ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorFilter = remember(preset.id) {
        if (preset.id == "original") null
        else {
            val mat = ImageProcessingEngine.buildColorMatrix(preset.adjustments, preset, 1f)
            ColorFilter.colorMatrix(ComposeColorMatrix(mat.array))
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("preset_item_${preset.id}"),
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ObsidianSurfaceHighest)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) AmberAccent else ObsidianBorder,
                    shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnailBitmap != null) {
                Image(
                    bitmap = thumbnailBitmap,
                    contentDescription = preset.name,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(AmberAccent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = OnAmber,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = if (selected) AmberBright else SlateMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun AdjustPanel(
    adjustments: Adjustments,
    activeParam: AdjustParam,
    onSelectParam: (AdjustParam) -> Unit,
    onValueChange: (AdjustParam, Float) -> Unit,
    onResetParam: (AdjustParam) -> Unit,
    onDragStart: () -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PrecisionRulerSlider(
            label = activeParam.label,
            value = adjustments.valueOf(activeParam),
            minValue = activeParam.min,
            maxValue = activeParam.max,
            defaultValue = activeParam.defaultValue,
            onValueChange = { onValueChange(activeParam, it) },
            onDragStart = onDragStart,
            onDragEnd = onDragEnd,
            onReset = { onResetParam(activeParam) },
            testTag = "adjust_slider_${activeParam.name.lowercase()}",
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(AdjustParam.entries, key = { it.name }) { param ->
                val selected = param == activeParam
                val modified = adjustments.isModified(param)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) AmberContainer.copy(alpha = 0.7f) else ObsidianSurfaceHigh)
                        .border(
                            width = 1.dp,
                            color = if (selected) AmberAccent else ObsidianBorder.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .clickable { onSelectParam(param) }
                        .padding(vertical = 10.dp, horizontal = 4.dp)
                        .testTag("adjust_param_${param.name.lowercase()}"),
                ) {
                    Box {
                        Icon(
                            imageVector = iconForParam(param),
                            contentDescription = param.label,
                            tint = when {
                                selected -> AmberBright
                                modified -> MaterialTheme.colorScheme.onSurface
                                else -> SlateMuted
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        if (modified) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AmberAccent),
                            )
                        }
                    }
                    Text(
                        text = param.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
                        color = if (selected) AmberBright else SlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun iconForParam(param: AdjustParam): ImageVector = when (param) {
    AdjustParam.EXPOSURE -> Icons.Rounded.Exposure
    AdjustParam.CONTRAST -> Icons.Rounded.Contrast
    AdjustParam.BRIGHTNESS -> Icons.Rounded.Brightness6
    AdjustParam.SATURATION -> Icons.Rounded.ColorLens
    AdjustParam.WARMTH -> Icons.Rounded.Thermostat
    AdjustParam.TINT -> Icons.Rounded.Gradient
    AdjustParam.FADE -> Icons.Rounded.FilterBAndW
    AdjustParam.VIGNETTE -> Icons.Rounded.Vignette
    AdjustParam.GRAIN -> Icons.Rounded.Grain
    AdjustParam.SHARPEN -> Icons.Rounded.HighQuality
}

@Composable
fun CropPanel(
    selectedAspect: CropAspect,
    straightenDegrees: Float,
    onSelectAspect: (CropAspect) -> Unit,
    onStraightenChange: (Float) -> Unit,
    onStraightenStart: () -> Unit,
    onStraightenEnd: () -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onResetCrop: () -> Unit,
    onApplyCrop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PrecisionRulerSlider(
            label = stringResource(R.string.crop_straighten),
            value = straightenDegrees,
            minValue = -45f,
            maxValue = 45f,
            defaultValue = 0f,
            valueFormatter = { "${it.roundToInt()}°" },
            onValueChange = onStraightenChange,
            onDragStart = onStraightenStart,
            onDragEnd = onStraightenEnd,
            testTag = "straighten_slider",
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(CropAspect.entries, key = { it.name }) { aspect ->
                val selected = aspect == selectedAspect
                FilterChip(
                    selected = selected,
                    onClick = { onSelectAspect(aspect) },
                    label = { Text(aspect.label, fontWeight = FontWeight.SemiBold) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AmberContainer,
                        selectedLabelColor = AmberBright,
                        containerColor = ObsidianSurfaceHigh,
                        labelColor = SlateMuted,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = ObsidianBorder,
                        selectedBorderColor = AmberAccent,
                    ),
                    modifier = Modifier.testTag("crop_aspect_${aspect.name.lowercase()}"),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onRotate90,
                    modifier = Modifier.testTag("crop_rotate_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.RotateLeft, contentDescription = stringResource(R.string.crop_rotate_left), tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = onFlipH,
                    modifier = Modifier.testTag("crop_flip_h_button"),
                ) {
                    Icon(Icons.Rounded.Flip, contentDescription = stringResource(R.string.crop_flip_h), tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = onFlipV,
                    modifier = Modifier.testTag("crop_flip_v_button"),
                ) {
                    Icon(
                        Icons.Rounded.Flip,
                        contentDescription = stringResource(R.string.crop_flip_v),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.graphicsLayer { rotationZ = 90f },
                    )
                }
                IconButton(
                    onClick = onResetCrop,
                    modifier = Modifier.testTag("crop_reset_button"),
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.action_reset), tint = SlateMuted)
                }
            }
            Button(
                onClick = onApplyCrop,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AmberAccent,
                    contentColor = OnAmber,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("crop_apply_button"),
            ) {
                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_apply), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DrawPanel(
    brushColorArgb: Long,
    brushWidthFraction: Float,
    strokeCount: Int,
    onSelectColor: (Long) -> Unit,
    onWidthChange: (Float) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PrecisionRulerSlider(
            label = stringResource(R.string.draw_brush_size),
            value = brushWidthFraction * 1000f,
            minValue = 6f,
            maxValue = 45f,
            defaultValue = 16f,
            valueFormatter = { "${it.roundToInt()} px" },
            onValueChange = { onWidthChange(it / 1000f) },
            testTag = "brush_size_slider",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StudioSwatches.forEach { swatch ->
                    val argb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                    val selected = argb == brushColorArgb
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { onSelectColor(argb) }
                            .testTag("draw_color_${argb.toString(16)}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (selected) 30.dp else 24.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) AmberAccent else ObsidianBorder,
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
            Row {
                IconButton(
                    onClick = onUndoStroke,
                    enabled = strokeCount > 0,
                    modifier = Modifier.testTag("draw_undo_button"),
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (strokeCount > 0) MaterialTheme.colorScheme.onSurface else SlateMuted.copy(alpha = 0.4f),
                    )
                }
                IconButton(
                    onClick = onClearStrokes,
                    enabled = strokeCount > 0,
                    modifier = Modifier.testTag("draw_clear_button"),
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.action_clear),
                        tint = if (strokeCount > 0) CoralDanger else SlateMuted.copy(alpha = 0.4f),
                    )
                }
            }
        }
    }
}

@Composable
fun TextPanel(
    overlays: List<TextOverlay>,
    selectedOverlay: TextOverlay?,
    onAddText: () -> Unit,
    onEditSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onStyleChange: (TextOverlayStyle) -> Unit,
    onColorChange: (Long) -> Unit,
    onScaleChange: (Float) -> Unit,
    onScaleStart: () -> Unit,
    onScaleEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (selectedOverlay != null) {
            PrecisionRulerSlider(
                label = "Text Size",
                value = selectedOverlay.scale * 100f,
                minValue = 50f,
                maxValue = 250f,
                defaultValue = 100f,
                valueFormatter = { "${it.roundToInt()}%" },
                onValueChange = { onScaleChange(it / 100f) },
                onDragStart = onScaleStart,
                onDragEnd = onScaleEnd,
                testTag = "text_scale_slider",
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextOverlayStyle.entries.forEach { st ->
                    val selected = st == selectedOverlay.style
                    FilterChip(
                        selected = selected,
                        onClick = { onStyleChange(st) },
                        label = { Text(st.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AmberContainer,
                            selectedLabelColor = AmberBright,
                            containerColor = ObsidianSurfaceHigh,
                            labelColor = SlateMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = AmberAccent,
                        ),
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StudioSwatches.forEach { swatch ->
                        val argb = swatch.toArgb().toLong() and 0xFFFFFFFFL
                        val sel = argb == selectedOverlay.colorArgb
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onColorChange(argb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (sel) 28.dp else 22.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (sel) 2.5.dp else 1.dp,
                                        color = if (sel) AmberAccent else ObsidianBorder,
                                        shape = CircleShape,
                                    ),
                            )
                        }
                    }
                }
                Row {
                    IconButton(onClick = onEditSelected, modifier = Modifier.testTag("text_edit_button")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit text", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = onDeleteSelected, modifier = Modifier.testTag("text_delete_button")) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = CoralDanger)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (overlays.isEmpty()) {
                        "Add editorial captions, stamps, or watermarks"
                    } else {
                        stringResource(R.string.text_hint)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = SlateMuted,
                )
                Button(
                    onClick = onAddText,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberAccent,
                        contentColor = OnAmber,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("add_text_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_add_text), fontWeight = FontWeight.Bold)
                }
            }
        }
        if (selectedOverlay != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                OutlinedButton(
                    onClick = onAddText,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("add_another_text_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_text))
                }
            }
        }
    }
}
