package com.example.editor.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FilterVintage
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.model.AdjustParam
import com.example.editor.model.AiAutoGradeRecipe
import com.example.editor.model.AiMagicAction
import com.example.editor.model.BgBackdropStyle
import com.example.editor.model.CropAspect
import com.example.editor.model.CropRect
import com.example.editor.model.EditorTool
import com.example.editor.model.ExportFormat
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import com.example.editor.ui.components.AdjustPanel
import com.example.editor.ui.components.AiScanOverlay
import com.example.editor.ui.components.AiStudioPanel
import com.example.editor.ui.components.CropPanel
import com.example.editor.ui.components.DrawPanel
import com.example.editor.ui.components.ExportBottomSheet
import com.example.editor.ui.components.PhotoEditorCanvas
import com.example.editor.ui.components.PresetsPanel
import com.example.editor.ui.components.ResetConfirmDialog
import com.example.editor.ui.components.TextOverlayDialog
import com.example.editor.ui.components.TextPanel
import com.example.editor.viewmodel.AiEditUiState
import com.example.editor.viewmodel.EditorUiState
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBright
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.OnAmber
import com.example.ui.theme.PrismContainer
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SlateMuted

@Composable
fun EditorScreen(
    state: EditorUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRequestReset: () -> Unit,
    onConfirmReset: () -> Unit,
    onDismissReset: () -> Unit,
    onOpenExport: () -> Unit,
    onDismissExport: () -> Unit,
    onSelectExportFormat: (ExportFormat) -> Unit,
    onExportQualityChange: (Int) -> Unit,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
    onSelectTool: (EditorTool) -> Unit,
    onAiPromptChange: (String) -> Unit,
    onRunCustomAiPrompt: (String?) -> Unit,
    onRunAiMagicAction: (AiMagicAction) -> Unit,
    onSelectBgBackdrop: (BgBackdropStyle) -> Unit,
    onRetryAi: () -> Unit,
    onDismissAiError: () -> Unit,
    onCancelAi: () -> Unit,
    onAnalyzePhoto: () -> Unit,
    onApplyAiRecipe: (AiAutoGradeRecipe) -> Unit,
    onDismissAiRecipe: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onPresetIntensityChange: (Float) -> Unit,
    onSelectAdjustParam: (AdjustParam) -> Unit,
    onAdjustValueChange: (AdjustParam, Float) -> Unit,
    onAdjustResetParam: (AdjustParam) -> Unit,
    onSliderDragStart: () -> Unit,
    onSliderDragEnd: () -> Unit,
    onSelectCropAspect: (CropAspect) -> Unit,
    onCropRectChange: (CropRect) -> Unit,
    onStraightenChange: (Float) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onResetCrop: () -> Unit,
    onApplyCrop: () -> Unit,
    onSelectBrushColor: (Long) -> Unit,
    onBrushWidthChange: (Float) -> Unit,
    onStrokeStart: (NormalizedPoint) -> Unit,
    onStrokeAppend: (NormalizedPoint) -> Unit,
    onStrokeEnd: () -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit,
    onOpenAddText: () -> Unit,
    onOpenEditText: (TextOverlay) -> Unit,
    onDismissTextDialog: () -> Unit,
    onSaveText: (String, Long, TextOverlayStyle) -> Unit,
    onSelectText: (Long?) -> Unit,
    onMoveText: (Long, Float, Float) -> Unit,
    onTextScaleChange: (Float) -> Unit,
    onTextStyleChange: (TextOverlayStyle) -> Unit,
    onTextColorChange: (Long) -> Unit,
    onDeleteSelectedText: () -> Unit,
    onComparingHoldChange: (Boolean) -> Unit,
    onToggleSplitCompare: () -> Unit,
    onSplitPositionChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        when {
            state.showExportSheet -> onDismissExport()
            state.showTextDialog -> onDismissTextDialog()
            state.showResetDialog -> onDismissReset()
            state.isAiBusy -> onCancelAi()
            else -> onBack()
        }
    }

    val selectedOverlay = state.editState.textOverlays.firstOrNull { it.id == state.selectedTextId }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        EditorTopBar(
            title = state.photoTitle,
            canUndo = state.canUndo,
            canRedo = state.canRedo,
            canReset = state.hasAnyChanges,
            onBack = onBack,
            onUndo = onUndo,
            onRedo = onRedo,
            onReset = onRequestReset,
            onExport = onOpenExport,
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val isWide = maxWidth >= 600.dp

            val canvasBlock: @Composable (Modifier) -> Unit = { mod ->
                Box(modifier = mod) {
                    when {
                        state.isLoadingImage -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CircularProgressIndicator(color = PrismViolet)
                                Text(
                                    text = "Opening studio…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateMuted,
                                )
                            }
                        }
                        state.loadError != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = CoralDanger,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = state.loadError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SlateMuted,
                                )
                                Button(
                                    onClick = onBack,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AmberAccent,
                                        contentColor = OnAmber,
                                    ),
                                ) {
                                    Text(stringResource(R.string.action_back))
                                }
                            }
                        }
                        state.sourceBitmap != null -> {
                            PhotoEditorCanvas(
                                bitmap = state.sourceBitmap,
                                originalBitmap = state.originalBitmap,
                                editState = state.editState,
                                activeTool = state.activeTool,
                                pendingCropRect = state.pendingCropRect,
                                isComparingHold = state.isComparingHold,
                                isSplitCompare = state.isSplitCompare,
                                splitPosition = state.splitPosition,
                                activeStroke = state.activeStroke,
                                selectedTextId = state.selectedTextId,
                                onCropRectChange = onCropRectChange,
                                onSplitPositionChange = onSplitPositionChange,
                                onStrokeStart = onStrokeStart,
                                onStrokeAppend = onStrokeAppend,
                                onStrokeEnd = onStrokeEnd,
                                onSelectText = onSelectText,
                                onMoveText = onMoveText,
                                onEditText = onOpenEditText,
                                modifier = Modifier.fillMaxSize(),
                            )

                            // Laser scanning AI progress overlay
                            val aiProc = state.aiEditUiState as? AiEditUiState.Processing
                            if (aiProc != null) {
                                AiScanOverlay(
                                    actionLabel = aiProc.label,
                                    startedAtMillis = aiProc.startedAtMillis,
                                    onCancel = onCancelAi,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }

                            // Floating Before / After Compare Buttons
                            if (!state.isAiBusy && state.activeTool != EditorTool.CROP && state.hasAnyChanges) {
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (state.isSplitCompare) AmberAccent else Color(0xCC12141B),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = 1.dp,
                                                color = if (state.isSplitCompare) AmberBright else ObsidianBorder,
                                                shape = CircleShape,
                                            )
                                            .clickable(onClick = onToggleSplitCompare)
                                            .testTag("split_compare_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Compare,
                                                contentDescription = "Split compare",
                                                tint = if (state.isSplitCompare) OnAmber else Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = if (state.isComparingHold) AmberAccent else Color(0xCC12141B),
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = 1.dp,
                                                color = if (state.isComparingHold) AmberBright else ObsidianBorder,
                                                shape = CircleShape,
                                            )
                                            .pointerInput(Unit) {
                                                detectTapGestures(
                                                    onPress = {
                                                        onComparingHoldChange(true)
                                                        tryAwaitRelease()
                                                        onComparingHoldChange(false)
                                                    },
                                                )
                                            }
                                            .testTag("hold_compare_button"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Visibility,
                                                contentDescription = stringResource(R.string.action_compare),
                                                tint = if (state.isComparingHold) OnAmber else Color.White,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val contextualTray: @Composable () -> Unit = {
                AnimatedContent(
                    targetState = state.activeTool,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "editor_tool_tray",
                ) { tool ->
                    when (tool) {
                        EditorTool.AI -> AiStudioPanel(
                            aiEditUiState = state.aiEditUiState,
                            aiRecipeUiState = state.aiRecipeUiState,
                            selectedBackdrop = state.selectedBgBackdrop,
                            promptDraft = state.aiPromptDraft,
                            lastAiActionLabel = state.lastAiActionLabel,
                            onPromptChange = onAiPromptChange,
                            onRunCustomPrompt = onRunCustomAiPrompt,
                            onRunMagicAction = onRunAiMagicAction,
                            onSelectBackdrop = onSelectBgBackdrop,
                            onRetry = onRetryAi,
                            onDismissError = onDismissAiError,
                            onAnalyzePhoto = onAnalyzePhoto,
                            onApplyRecipe = onApplyAiRecipe,
                            onDismissRecipe = onDismissAiRecipe,
                        )
                        EditorTool.PRESETS -> PresetsPanel(
                            thumbnail = state.thumbnailBitmap,
                            selectedPresetId = state.editState.presetId,
                            presetIntensity = state.editState.presetIntensity,
                            onSelectPreset = onSelectPreset,
                            onIntensityChange = onPresetIntensityChange,
                            onDragStart = onSliderDragStart,
                            onDragEnd = onSliderDragEnd,
                        )
                        EditorTool.ADJUST -> AdjustPanel(
                            adjustments = state.editState.adjustments,
                            activeParam = state.activeAdjustParam,
                            onSelectParam = onSelectAdjustParam,
                            onValueChange = onAdjustValueChange,
                            onResetParam = onAdjustResetParam,
                            onDragStart = onSliderDragStart,
                            onDragEnd = onSliderDragEnd,
                        )
                        EditorTool.CROP -> CropPanel(
                            selectedAspect = state.selectedCropAspect,
                            straightenDegrees = state.editState.straightenDegrees,
                            onSelectAspect = onSelectCropAspect,
                            onStraightenChange = onStraightenChange,
                            onStraightenStart = onSliderDragStart,
                            onStraightenEnd = onSliderDragEnd,
                            onRotate90 = onRotate90,
                            onFlipH = onFlipH,
                            onFlipV = onFlipV,
                            onResetCrop = onResetCrop,
                            onApplyCrop = onApplyCrop,
                        )
                        EditorTool.DRAW -> DrawPanel(
                            brushColorArgb = state.brushColorArgb,
                            brushWidthFraction = state.brushWidthFraction,
                            strokeCount = state.editState.strokes.size,
                            onSelectColor = onSelectBrushColor,
                            onWidthChange = onBrushWidthChange,
                            onUndoStroke = onUndoStroke,
                            onClearStrokes = onClearStrokes,
                        )
                        EditorTool.TEXT -> TextPanel(
                            overlays = state.editState.textOverlays,
                            selectedOverlay = selectedOverlay,
                            onAddText = onOpenAddText,
                            onEditSelected = { selectedOverlay?.let(onOpenEditText) },
                            onDeleteSelected = onDeleteSelectedText,
                            onStyleChange = onTextStyleChange,
                            onColorChange = onTextColorChange,
                            onScaleChange = onTextScaleChange,
                            onScaleStart = onSliderDragStart,
                            onScaleEnd = onSliderDragEnd,
                        )
                    }
                }
            }

            if (isWide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    canvasBlock(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(bottom = contentPadding.calculateBottomPadding()),
                    )
                    VerticalDivider(color = ObsidianBorder.copy(alpha = 0.7f))
                    Column(
                        modifier = Modifier
                            .width(356.dp)
                            .fillMaxHeight()
                            .background(ObsidianSurface)
                            .padding(bottom = contentPadding.calculateBottomPadding()),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            contextualTray()
                        }
                        HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))
                        EditorToolDock(
                            activeTool = state.activeTool,
                            onSelectTool = onSelectTool,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    canvasBlock(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    Surface(
                        color = ObsidianSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = contentPadding.calculateBottomPadding()),
                        ) {
                            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.75f))
                            contextualTray()
                            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.45f))
                            EditorToolDock(
                                activeTool = state.activeTool,
                                onSelectTool = onSelectTool,
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.showExportSheet) {
        val bmp = state.sourceBitmap
        val resolutionLabel = if (bmp != null) {
            val quarter = (state.editState.rotationDegrees % 180) != 0
            val w = ((if (quarter) bmp.height else bmp.width) * state.editState.cropRect.width).toInt()
            val h = ((if (quarter) bmp.width else bmp.height) * state.editState.cropRect.height).toInt()
            "${w}×${h}"
        } else "—"
        ExportBottomSheet(
            format = state.exportFormat,
            quality = state.exportQuality,
            exportState = state.exportState,
            resolutionLabel = resolutionLabel,
            onSelectFormat = onSelectExportFormat,
            onQualityChange = onExportQualityChange,
            onSaveToGallery = onSaveToGallery,
            onShare = onShare,
            onDismiss = onDismissExport,
        )
    }

    if (state.showTextDialog) {
        TextOverlayDialog(
            initial = state.editingTextOverlay,
            onSave = onSaveText,
            onDismiss = onDismissTextDialog,
        )
    }

    if (state.showResetDialog) {
        ResetConfirmDialog(
            onConfirm = onConfirmReset,
            onDismiss = onDismissReset,
        )
    }
}

@Composable
private fun EditorTopBar(
    title: String,
    canUndo: Boolean,
    canRedo: Boolean,
    canReset: Boolean,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onReset: () -> Unit,
    onExport: () -> Unit,
) {
    Surface(
        color = ObsidianSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("editor_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }

                Spacer(Modifier.width(2.dp))

                Text(
                    text = title.ifBlank { stringResource(R.string.app_name) },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.testTag("undo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        tint = if (canUndo) MaterialTheme.colorScheme.onSurface else SlateMuted.copy(alpha = 0.35f),
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.testTag("redo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = stringResource(R.string.action_redo),
                        tint = if (canRedo) MaterialTheme.colorScheme.onSurface else SlateMuted.copy(alpha = 0.35f),
                    )
                }
                IconButton(
                    onClick = onReset,
                    enabled = canReset,
                    modifier = Modifier.testTag("reset_all_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.action_reset),
                        tint = if (canReset) CoralDanger else SlateMuted.copy(alpha = 0.35f),
                    )
                }

                Spacer(Modifier.width(4.dp))

                Button(
                    onClick = onExport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberAccent,
                        contentColor = OnAmber,
                    ),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .minimumInteractiveComponentSize()
                        .height(38.dp)
                        .testTag("export_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_export),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            HorizontalDivider(color = ObsidianBorder.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun EditorToolDock(
    activeTool: EditorTool,
    onSelectTool: (EditorTool) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolDockItem(
            tool = EditorTool.AI,
            icon = Icons.Rounded.AutoAwesome,
            label = stringResource(R.string.tool_ai),
            selected = activeTool == EditorTool.AI,
            isAiTab = true,
            onClick = { onSelectTool(EditorTool.AI) },
            modifier = Modifier.weight(1f),
        )
        ToolDockItem(
            tool = EditorTool.PRESETS,
            icon = Icons.Rounded.FilterVintage,
            label = stringResource(R.string.tool_presets),
            selected = activeTool == EditorTool.PRESETS,
            onClick = { onSelectTool(EditorTool.PRESETS) },
            modifier = Modifier.weight(1f),
        )
        ToolDockItem(
            tool = EditorTool.ADJUST,
            icon = Icons.Rounded.Tune,
            label = stringResource(R.string.tool_adjust),
            selected = activeTool == EditorTool.ADJUST,
            onClick = { onSelectTool(EditorTool.ADJUST) },
            modifier = Modifier.weight(1f),
        )
        ToolDockItem(
            tool = EditorTool.CROP,
            icon = Icons.Rounded.Crop,
            label = stringResource(R.string.tool_crop),
            selected = activeTool == EditorTool.CROP,
            onClick = { onSelectTool(EditorTool.CROP) },
            modifier = Modifier.weight(1f),
        )
        ToolDockItem(
            tool = EditorTool.DRAW,
            icon = Icons.Rounded.Draw,
            label = stringResource(R.string.tool_draw),
            selected = activeTool == EditorTool.DRAW,
            onClick = { onSelectTool(EditorTool.DRAW) },
            modifier = Modifier.weight(1f),
        )
        ToolDockItem(
            tool = EditorTool.TEXT,
            icon = Icons.Rounded.TextFields,
            label = stringResource(R.string.tool_text),
            selected = activeTool == EditorTool.TEXT,
            onClick = { onSelectTool(EditorTool.TEXT) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ToolDockItem(
    tool: EditorTool,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isAiTab: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val activeBg = if (isAiTab) PrismContainer.copy(alpha = 0.85f) else AmberContainer.copy(alpha = 0.6f)
    val activeFg = if (isAiTab) PrismCyan else AmberBright

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) activeBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag("tool_tab_${tool.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = when {
                selected -> activeFg
                isAiTab -> PrismViolet
                else -> SlateMuted
            },
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = when {
                selected -> activeFg
                isAiTab -> PrismViolet
                else -> SlateMuted
            },
            maxLines = 1,
        )
    }
}
