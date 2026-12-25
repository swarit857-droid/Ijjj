package com.example.editor.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.editor.ai.AiPhotoService
import com.example.editor.ai.AiRecipeResult
import com.example.editor.data.CloudRecentEditsRepository
import com.example.editor.data.RecentEditsRepository
import com.example.editor.engine.ImageProcessingEngine
import com.example.editor.engine.OnDeviceAiEngine
import com.example.editor.model.AdjustParam
import com.example.editor.model.AiAutoGradeRecipe
import com.example.editor.model.AiMagicAction
import com.example.editor.model.BgBackdropStyle
import com.example.editor.model.CropAspect
import com.example.editor.model.CropRect
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditState
import com.example.editor.model.EditorTool
import com.example.editor.model.ExportFormat
import com.example.editor.model.FilterPresets
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.PhotoSource
import com.example.editor.model.RecentEditRecord
import com.example.editor.model.SamplePhoto
import com.example.editor.model.SamplePhotos
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object Home : AppScreen
    data object Editor : AppScreen
}

sealed interface ExportState {
    data object Idle : ExportState
    data object Exporting : ExportState
    data class Success(val message: String) : ExportState
    data class Error(val message: String) : ExportState
}

sealed interface AiEditUiState {
    data object Idle : AiEditUiState
    data class Processing(val label: String, val startedAtMillis: Long) : AiEditUiState
    data class Error(val message: String) : AiEditUiState
}

sealed interface AiRecipeUiState {
    data object Idle : AiRecipeUiState
    data object Analyzing : AiRecipeUiState
    data class Ready(val recipe: AiAutoGradeRecipe) : AiRecipeUiState
    data class Error(val message: String) : AiRecipeUiState
}

data class EditorSnapshot(
    val editState: EditState,
    val workingBitmap: Bitmap?,
    val aiEditsCount: Int,
)

data class EditorUiState(
    val screen: AppScreen = AppScreen.Home,
    val photoSource: PhotoSource? = null,
    val photoTitle: String = "",
    val originalBitmap: Bitmap? = null,
    val sourceBitmap: Bitmap? = null,
    val thumbnailBitmap: Bitmap? = null,
    val isLoadingImage: Boolean = false,
    val loadError: String? = null,
    val activeTool: EditorTool = EditorTool.AI,
    val activeAdjustParam: AdjustParam = AdjustParam.EXPOSURE,
    val editState: EditState = EditState(),
    val pendingCropRect: CropRect = CropRect(),
    val selectedCropAspect: CropAspect = CropAspect.FREE,
    val aiEditsApplied: Int = 0,
    val lastAiActionLabel: String? = null,
    val selectedBgBackdrop: BgBackdropStyle = BgBackdropStyle.STUDIO_DARK,
    val aiPromptDraft: String = "",
    val aiEditUiState: AiEditUiState = AiEditUiState.Idle,
    val aiRecipeUiState: AiRecipeUiState = AiRecipeUiState.Idle,
    val undoStack: List<EditorSnapshot> = emptyList(),
    val redoStack: List<EditorSnapshot> = emptyList(),
    val isComparingHold: Boolean = false,
    val isSplitCompare: Boolean = false,
    val splitPosition: Float = 0.5f,
    val brushColorArgb: Long = 0xFFF5A623L,
    val brushWidthFraction: Float = 0.016f,
    val activeStroke: DrawStroke? = null,
    val selectedTextId: Long? = null,
    val showTextDialog: Boolean = false,
    val editingTextOverlay: TextOverlay? = null,
    val showExportSheet: Boolean = false,
    val exportFormat: ExportFormat = ExportFormat.JPEG,
    val exportQuality: Int = 92,
    val exportState: ExportState = ExportState.Idle,
    val showResetDialog: Boolean = false,
    val recentEdits: List<RecentEditRecord> = emptyList(),
    val isCloudSynced: Boolean = false,
) {
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val hasAnyChanges: Boolean get() = !editState.isClean || aiEditsApplied > 0
    val isAiBusy: Boolean get() = aiEditUiState is AiEditUiState.Processing
    val rotatedBaseAspectRatio: Float
        get() {
            val bmp = sourceBitmap ?: return 4f / 3f
            val quarterTurn = (editState.rotationDegrees % 180) != 0
            val baseW = if (quarterTurn) bmp.height.toFloat() else bmp.width.toFloat()
            val baseH = if (quarterTurn) bmp.width.toFloat() else bmp.height.toFloat()
            return (baseW / baseH.coerceAtLeast(1f)).coerceIn(0.35f, 3.0f)
        }
}

sealed interface EditorEvent {
    data class ShowMessage(val message: String, val isError: Boolean = false) : EditorEvent
    data class LaunchShare(val intent: Intent) : EditorEvent
}

private sealed interface CloudEditsResult {
    data class Success(val records: List<RecentEditRecord>) : CloudEditsResult
    data class Error(val message: String) : CloudEditsResult
}

class EditorViewModel(
    private val appContext: Context,
    private val repository: RecentEditsRepository,
    private val cloudRepository: CloudRecentEditsRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val aiService = AiPhotoService()
    private val idCounter = AtomicLong(System.currentTimeMillis())

    private val _uiState = MutableStateFlow(
        EditorUiState(recentEdits = repository.loadRecentEdits())
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<EditorEvent>()
    val events: SharedFlow<EditorEvent> = _events.asSharedFlow()

    private var sliderDragStartSnapshot: EditorSnapshot? = null
    private var currentRecordId: String? = null
    private var aiJob: Job? = null
    private var cloudSyncJob: Job? = null
    private var lastRetryOperation: (() -> Unit)? = null

    init {
        startObservingCloudEdits()
    }

    private fun startObservingCloudEdits() {
        cloudSyncJob?.cancel()
        cloudSyncJob = viewModelScope.launch {
            cloudRepository.observeRecentEdits(currentUserId)
                .map<List<RecentEditRecord>, CloudEditsResult> { CloudEditsResult.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w(TAG, "Cloud edits sync interrupted", rootError)
                    emit(CloudEditsResult.Error(rootError.message ?: "Cloud sync unavailable"))
                }
                .collect { result ->
                    when (result) {
                        is CloudEditsResult.Success -> {
                            _uiState.update { current ->
                                val merged = mergeRecentEdits(result.records, current.recentEdits)
                                current.copy(
                                    recentEdits = merged,
                                    isCloudSynced = true,
                                )
                            }
                        }
                        is CloudEditsResult.Error -> {
                            _uiState.update { it.copy(isCloudSynced = false) }
                        }
                    }
                }
        }
    }

    private fun mergeRecentEdits(
        cloud: List<RecentEditRecord>,
        local: List<RecentEditRecord>,
    ): List<RecentEditRecord> {
        val byId = linkedMapOf<String, RecentEditRecord>()
        cloud.forEach { byId[it.id] = it }
        local.forEach { rec ->
            val existing = byId[rec.id]
            if (existing == null || rec.updatedAtMillis > existing.updatedAtMillis) {
                byId[rec.id] = rec
            }
        }
        return byId.values.sortedByDescending { it.updatedAtMillis }.take(MAX_RECENT_EDITS)
    }

    fun openSamplePhoto(
        sample: SamplePhoto,
        initialTool: EditorTool = EditorTool.AI,
    ) {
        val title = appContext.getString(sample.titleRes)
        openSource(
            source = PhotoSource.Sample(sample),
            title = title,
            initialState = EditState(),
            recordId = "sample_${sample.id}",
            initialTool = initialTool,
        )
    }

    fun openGalleryUri(uri: Uri, initialTool: EditorTool = EditorTool.AI) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val title = resolveDisplayName(uri) ?: "Gallery Photo"
        val hexHash = "%08x".format(uri.toString().hashCode())
        openSource(
            source = PhotoSource.Gallery(uri.toString(), title),
            title = title,
            initialState = EditState(),
            recordId = "gallery_$hexHash",
            initialTool = initialTool,
        )
    }

    fun openRecentEdit(record: RecentEditRecord) {
        val restoredState = repository.deserializeEditState(record.savedStateJson)
        val source: PhotoSource? = when (record.sourceType) {
            "sample" -> SamplePhotos.firstOrNull { it.id == record.sourceKey }?.let { PhotoSource.Sample(it) }
            "gallery" -> PhotoSource.Gallery(record.sourceKey, record.title)
            else -> null
        }
        if (source == null) {
            viewModelScope.launch {
                _events.emit(EditorEvent.ShowMessage("Could not locate original photo.", isError = true))
            }
            return
        }
        openSource(
            source = source,
            title = record.title,
            initialState = restoredState,
            recordId = record.id,
            initialTool = EditorTool.PRESETS,
        )
    }

    fun deleteRecentEdit(id: String) {
        val updated = repository.deleteRecentEdit(id)
        _uiState.update { it.copy(recentEdits = updated) }
        viewModelScope.launch {
            val result = cloudRepository.deleteRecentEdit(currentUserId, id)
            result.onFailure {
                _events.emit(EditorEvent.ShowMessage("Deleted locally; cloud delete failed.", isError = true))
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        aiJob?.cancel()
        cloudSyncJob?.cancel()
    }

    private fun openSource(
        source: PhotoSource,
        title: String,
        initialState: EditState,
        recordId: String,
        initialTool: EditorTool,
    ) {
        aiJob?.cancel()
        currentRecordId = recordId
        _uiState.update {
            it.copy(
                screen = AppScreen.Editor,
                photoSource = source,
                photoTitle = title,
                isLoadingImage = true,
                loadError = null,
                activeTool = initialTool,
                activeAdjustParam = AdjustParam.EXPOSURE,
                editState = initialState,
                pendingCropRect = initialState.cropRect,
                selectedCropAspect = CropAspect.FREE,
                aiEditsApplied = 0,
                lastAiActionLabel = null,
                aiEditUiState = AiEditUiState.Idle,
                aiRecipeUiState = AiRecipeUiState.Idle,
                undoStack = emptyList(),
                redoStack = emptyList(),
                isComparingHold = false,
                isSplitCompare = false,
                splitPosition = 0.5f,
                selectedTextId = null,
                exportState = ExportState.Idle,
            )
        }
        viewModelScope.launch {
            val bitmap = ImageProcessingEngine.decodeBitmap(appContext, source)
            if (bitmap == null) {
                _uiState.update {
                    it.copy(
                        isLoadingImage = false,
                        loadError = "Unable to load this photo. It may have been moved or removed.",
                    )
                }
            } else {
                val thumb = ImageProcessingEngine.createThumbnail(bitmap, maxDim = 200)
                _uiState.update {
                    it.copy(
                        originalBitmap = bitmap,
                        sourceBitmap = bitmap,
                        thumbnailBitmap = thumb,
                        isLoadingImage = false,
                    )
                }
            }
        }
    }

    fun requestLeaveEditor() {
        aiJob?.cancel()
        persistCurrentIfEdited()
        _uiState.update {
            it.copy(
                screen = AppScreen.Home,
                isSplitCompare = false,
                isComparingHold = false,
                selectedTextId = null,
                aiEditUiState = AiEditUiState.Idle,
            )
        }
    }

    fun selectTool(tool: EditorTool) {
        _uiState.update { state ->
            state.copy(
                activeTool = tool,
                pendingCropRect = if (tool == EditorTool.CROP) state.editState.cropRect else state.pendingCropRect,
                isSplitCompare = if (tool == EditorTool.CROP || tool == EditorTool.DRAW) false else state.isSplitCompare,
                selectedTextId = if (tool == EditorTool.TEXT) state.selectedTextId else null,
            )
        }
    }

    // --- AI Studio Actions (Unblur, Remove BG, Remove Reflection, Open Prompt, Smart Grade) ---

    fun selectBgBackdrop(style: BgBackdropStyle) {
        _uiState.update { it.copy(selectedBgBackdrop = style) }
    }

    fun updateAiPromptDraft(text: String) {
        _uiState.update { it.copy(aiPromptDraft = text) }
    }

    fun dismissAiError() {
        _uiState.update { it.copy(aiEditUiState = AiEditUiState.Idle) }
    }

    fun retryLastAiAction() {
        lastRetryOperation?.invoke()
    }

    fun cancelAiProcessing() {
        aiJob?.cancel()
        aiJob = null
        _uiState.update { it.copy(aiEditUiState = AiEditUiState.Idle) }
    }

    fun runAiMagicAction(action: AiMagicAction) {
        val currentBitmap = _uiState.value.sourceBitmap ?: return
        val backdrop = _uiState.value.selectedBgBackdrop
        lastRetryOperation = { runAiMagicAction(action) }
        aiJob?.cancel()
        _uiState.update {
            it.copy(
                aiEditUiState = AiEditUiState.Processing(
                    label = action.title,
                    startedAtMillis = System.currentTimeMillis(),
                ),
                isSplitCompare = false,
                isComparingHold = false,
            )
        }
        aiJob = viewModelScope.launch {
            val result = runCatching {
                OnDeviceAiEngine.process(currentBitmap, action, backdrop)
            }
            result.onSuccess { processed ->
                val prev = _uiState.value
                val snapshot = EditorSnapshot(
                    editState = prev.editState,
                    workingBitmap = prev.sourceBitmap,
                    aiEditsCount = prev.aiEditsApplied,
                )
                val newThumb = ImageProcessingEngine.createThumbnail(processed, maxDim = 200)
                _uiState.update { s ->
                    s.copy(
                        sourceBitmap = processed,
                        thumbnailBitmap = newThumb,
                        aiEditsApplied = s.aiEditsApplied + 1,
                        lastAiActionLabel = action.title,
                        aiEditUiState = AiEditUiState.Idle,
                        undoStack = (s.undoStack + snapshot).takeLast(MAX_UNDO),
                        redoStack = emptyList(),
                        isSplitCompare = true,
                        splitPosition = 0.5f,
                    )
                }
                _events.emit(EditorEvent.ShowMessage("${action.title} applied • Drag slider to compare"))
            }.onFailure { err ->
                _uiState.update {
                    it.copy(aiEditUiState = AiEditUiState.Error(err.localizedMessage ?: "Processing failed."))
                }
            }
        }
    }

    fun runCustomAiPrompt(promptOverride: String? = null) {
        val state = _uiState.value
        val currentBitmap = state.sourceBitmap ?: return
        val backdrop = state.selectedBgBackdrop
        val prompt = (promptOverride ?: state.aiPromptDraft).trim()
        if (prompt.isEmpty()) {
            _uiState.update {
                it.copy(aiEditUiState = AiEditUiState.Error("Type an AI edit instruction first."))
            }
            return
        }
        if (promptOverride != null) {
            _uiState.update { it.copy(aiPromptDraft = prompt) }
        }
        lastRetryOperation = { runCustomAiPrompt(prompt) }
        aiJob?.cancel()
        _uiState.update {
            it.copy(
                aiEditUiState = AiEditUiState.Processing(
                    label = "Applying AI Edit",
                    startedAtMillis = System.currentTimeMillis(),
                ),
                isSplitCompare = false,
                isComparingHold = false,
            )
        }
        aiJob = viewModelScope.launch {
            when (val res = aiService.buildRecipeFromPrompt(currentBitmap, prompt)) {
                is AiRecipeResult.Success -> {
                    val prev = _uiState.value
                    val snapshot = EditorSnapshot(
                        editState = prev.editState,
                        workingBitmap = prev.sourceBitmap,
                        aiEditsCount = prev.aiEditsApplied,
                    )
                    val chainedBmp = res.recommendedAction?.let { tool ->
                        runCatching { OnDeviceAiEngine.process(currentBitmap, tool, backdrop) }.getOrNull()
                    }
                    val finalBmp = chainedBmp ?: currentBitmap
                    val newThumb = if (chainedBmp != null) {
                        ImageProcessingEngine.createThumbnail(chainedBmp, maxDim = 200)
                    } else prev.thumbnailBitmap

                    _uiState.update { s ->
                        s.copy(
                            sourceBitmap = finalBmp,
                            thumbnailBitmap = newThumb,
                            editState = s.editState.copy(
                                presetId = "original",
                                presetIntensity = 1f,
                                adjustments = res.recipe.adjustments,
                            ),
                            aiEditsApplied = s.aiEditsApplied + 1,
                            lastAiActionLabel = res.recipe.lookTitle,
                            aiRecipeUiState = AiRecipeUiState.Ready(res.recipe),
                            aiEditUiState = AiEditUiState.Idle,
                            undoStack = (s.undoStack + snapshot).takeLast(MAX_UNDO),
                            redoStack = emptyList(),
                            isSplitCompare = true,
                            splitPosition = 0.5f,
                        )
                    }
                    val actionSuffix = res.recommendedAction?.let { " + ${it.title}" }.orEmpty()
                    _events.emit(EditorEvent.ShowMessage("Applied \"${res.recipe.lookTitle}\"$actionSuffix"))
                    persistCurrentIfEdited()
                }
                is AiRecipeResult.Error -> {
                    _uiState.update { it.copy(aiEditUiState = AiEditUiState.Error(res.message)) }
                }
            }
        }
    }

    fun analyzeWithAi() {
        val currentBitmap = _uiState.value.sourceBitmap ?: return
        _uiState.update { it.copy(aiRecipeUiState = AiRecipeUiState.Analyzing) }
        viewModelScope.launch {
            when (val result = aiService.analyzeAndSuggestGrade(currentBitmap)) {
                is AiRecipeResult.Success -> {
                    _uiState.update { it.copy(aiRecipeUiState = AiRecipeUiState.Ready(result.recipe)) }
                }
                is AiRecipeResult.Error -> {
                    _uiState.update { it.copy(aiRecipeUiState = AiRecipeUiState.Error(result.message)) }
                }
            }
        }
    }

    fun applyAiRecipe(recipe: AiAutoGradeRecipe) {
        val current = _uiState.value.editState
        commitState(
            current.copy(
                presetId = "original",
                presetIntensity = 1f,
                adjustments = recipe.adjustments,
            )
        )
        viewModelScope.launch {
            _events.emit(EditorEvent.ShowMessage("Applied \"${recipe.lookTitle}\""))
        }
    }

    fun dismissAiRecipe() {
        _uiState.update { it.copy(aiRecipeUiState = AiRecipeUiState.Idle) }
    }

    // --- Adjust ---

    fun selectAdjustParam(param: AdjustParam) {
        _uiState.update { it.copy(activeAdjustParam = param) }
    }

    fun selectPreset(presetId: String) {
        val current = _uiState.value.editState
        if (current.presetId == presetId) return
        commitState(current.copy(presetId = presetId, presetIntensity = 1f))
    }

    fun beginSliderEdit() {
        if (sliderDragStartSnapshot == null) {
            val s = _uiState.value
            sliderDragStartSnapshot = EditorSnapshot(
                editState = s.editState,
                workingBitmap = s.sourceBitmap,
                aiEditsCount = s.aiEditsApplied,
            )
        }
    }

    fun endSliderEdit() {
        val start = sliderDragStartSnapshot
        sliderDragStartSnapshot = null
        val current = _uiState.value.editState
        if (start != null && start.editState != current) {
            _uiState.update {
                it.copy(
                    undoStack = (it.undoStack + start).takeLast(MAX_UNDO),
                    redoStack = emptyList(),
                )
            }
            persistCurrentIfEdited()
        }
    }

    fun updatePresetIntensity(intensity: Float) {
        _uiState.update {
            it.copy(editState = it.editState.copy(presetIntensity = intensity.coerceIn(0f, 1f)))
        }
    }

    fun updateAdjustmentLive(param: AdjustParam, value: Float) {
        _uiState.update {
            it.copy(editState = it.editState.copy(adjustments = it.editState.adjustments.withValue(param, value)))
        }
    }

    fun resetAdjustmentParam(param: AdjustParam) {
        val current = _uiState.value.editState
        if (current.adjustments.valueOf(param) == param.defaultValue) return
        commitState(current.copy(adjustments = current.adjustments.withValue(param, param.defaultValue)))
    }

    // --- Crop / Rotate / Flip ---

    fun rotate90() {
        val current = _uiState.value.editState
        val nextRotation = (current.rotationDegrees + 90) % 360
        commitState(current.copy(rotationDegrees = nextRotation, cropRect = CropRect()))
        _uiState.update { it.copy(pendingCropRect = CropRect(), selectedCropAspect = CropAspect.FREE) }
    }

    fun flipHorizontal() {
        val current = _uiState.value.editState
        commitState(current.copy(flipHorizontal = !current.flipHorizontal))
    }

    fun flipVertical() {
        val current = _uiState.value.editState
        commitState(current.copy(flipVertical = !current.flipVertical))
    }

    fun updateStraightenLive(degrees: Float) {
        _uiState.update {
            it.copy(editState = it.editState.copy(straightenDegrees = degrees.coerceIn(-45f, 45f)))
        }
    }

    fun selectCropAspect(aspect: CropAspect) {
        val baseAspect = _uiState.value.rotatedBaseAspectRatio
        val newRect = computeCenteredAspectRect(baseAspect, aspect.ratio)
        _uiState.update {
            it.copy(selectedCropAspect = aspect, pendingCropRect = newRect)
        }
    }

    fun updatePendingCropRect(rect: CropRect) {
        _uiState.update { it.copy(pendingCropRect = rect) }
    }

    fun applyPendingCrop() {
        val state = _uiState.value
        if (state.pendingCropRect != state.editState.cropRect) {
            commitState(state.editState.copy(cropRect = state.pendingCropRect))
        }
        _uiState.update { it.copy(activeTool = EditorTool.ADJUST) }
        viewModelScope.launch {
            _events.emit(EditorEvent.ShowMessage("Crop applied"))
        }
    }

    fun resetCrop() {
        val full = CropRect()
        _uiState.update {
            it.copy(pendingCropRect = full, selectedCropAspect = CropAspect.FREE)
        }
        val current = _uiState.value.editState
        if (!current.cropRect.isFull || current.rotationDegrees != 0 || current.straightenDegrees != 0f || current.flipHorizontal || current.flipVertical) {
            commitState(
                current.copy(
                    cropRect = full,
                    rotationDegrees = 0,
                    straightenDegrees = 0f,
                    flipHorizontal = false,
                    flipVertical = false,
                )
            )
        }
    }

    private fun computeCenteredAspectRect(imageAspect: Float, targetRatio: Float?): CropRect {
        if (targetRatio == null) return CropRect()
        return if (targetRatio > imageAspect) {
            val h = (imageAspect / targetRatio).coerceIn(0.15f, 1f)
            val top = (1f - h) / 2f
            CropRect(0f, top, 1f, top + h)
        } else {
            val w = (targetRatio / imageAspect).coerceIn(0.15f, 1f)
            val left = (1f - w) / 2f
            CropRect(left, 0f, left + w, 1f)
        }
    }

    // --- Draw ---

    fun setBrushColor(argb: Long) {
        _uiState.update { it.copy(brushColorArgb = argb) }
    }

    fun setBrushWidth(fraction: Float) {
        _uiState.update { it.copy(brushWidthFraction = fraction.coerceIn(0.006f, 0.045f)) }
    }

    fun startStroke(point: NormalizedPoint) {
        val s = _uiState.value
        val stroke = DrawStroke(
            id = idCounter.incrementAndGet(),
            points = listOf(point),
            colorArgb = s.brushColorArgb,
            widthFraction = s.brushWidthFraction,
        )
        _uiState.update { it.copy(activeStroke = stroke) }
    }

    fun appendStrokePoint(point: NormalizedPoint) {
        _uiState.update { state ->
            val active = state.activeStroke ?: return@update state
            state.copy(activeStroke = active.copy(points = active.points + point))
        }
    }

    fun finishStroke() {
        val stroke = _uiState.value.activeStroke ?: return
        _uiState.update { it.copy(activeStroke = null) }
        if (stroke.points.size >= 2) {
            val current = _uiState.value.editState
            commitState(current.copy(strokes = current.strokes + stroke))
        }
    }

    fun undoLastStroke() {
        val current = _uiState.value.editState
        if (current.strokes.isEmpty()) return
        commitState(current.copy(strokes = current.strokes.dropLast(1)))
    }

    fun clearAllStrokes() {
        val current = _uiState.value.editState
        if (current.strokes.isEmpty()) return
        commitState(current.copy(strokes = emptyList()))
    }

    // --- Text Overlays ---

    fun openAddTextDialog() {
        _uiState.update { it.copy(showTextDialog = true, editingTextOverlay = null) }
    }

    fun openEditTextDialog(overlay: TextOverlay) {
        _uiState.update { it.copy(showTextDialog = true, editingTextOverlay = overlay, selectedTextId = overlay.id) }
    }

    fun dismissTextDialog() {
        _uiState.update { it.copy(showTextDialog = false, editingTextOverlay = null) }
    }

    fun saveTextOverlay(text: String, colorArgb: Long, style: TextOverlayStyle) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            dismissTextDialog()
            return
        }
        val state = _uiState.value
        val existing = state.editingTextOverlay
        val current = state.editState
        if (existing == null) {
            val created = TextOverlay(
                id = idCounter.incrementAndGet(),
                text = trimmed,
                x = 0.5f,
                y = 0.5f,
                scale = 1f,
                colorArgb = colorArgb,
                style = style,
            )
            commitState(current.copy(textOverlays = current.textOverlays + created))
            _uiState.update { it.copy(showTextDialog = false, editingTextOverlay = null, selectedTextId = created.id) }
        } else {
            val updatedList = current.textOverlays.map {
                if (it.id == existing.id) it.copy(text = trimmed, colorArgb = colorArgb, style = style) else it
            }
            commitState(current.copy(textOverlays = updatedList))
            _uiState.update { it.copy(showTextDialog = false, editingTextOverlay = null, selectedTextId = existing.id) }
        }
    }

    fun selectTextOverlay(id: Long?) {
        _uiState.update { it.copy(selectedTextId = id) }
    }

    fun moveTextOverlayLive(id: Long, dxNorm: Float, dyNorm: Float) {
        _uiState.update { state ->
            val updated = state.editState.textOverlays.map { ov ->
                if (ov.id == id) {
                    ov.copy(
                        x = (ov.x + dxNorm).coerceIn(0.06f, 0.94f),
                        y = (ov.y + dyNorm).coerceIn(0.06f, 0.94f),
                    )
                } else ov
            }
            state.copy(editState = state.editState.copy(textOverlays = updated))
        }
    }

    fun updateSelectedTextScaleLive(scale: Float) {
        val id = _uiState.value.selectedTextId ?: return
        _uiState.update { state ->
            val updated = state.editState.textOverlays.map { ov ->
                if (ov.id == id) ov.copy(scale = scale.coerceIn(0.5f, 2.5f)) else ov
            }
            state.copy(editState = state.editState.copy(textOverlays = updated))
        }
    }

    fun updateSelectedTextStyle(style: TextOverlayStyle) {
        val id = _uiState.value.selectedTextId ?: return
        val current = _uiState.value.editState
        val updated = current.textOverlays.map { if (it.id == id) it.copy(style = style) else it }
        commitState(current.copy(textOverlays = updated))
    }

    fun updateSelectedTextColor(colorArgb: Long) {
        val id = _uiState.value.selectedTextId ?: return
        val current = _uiState.value.editState
        val updated = current.textOverlays.map { if (it.id == id) it.copy(colorArgb = colorArgb) else it }
        commitState(current.copy(textOverlays = updated))
    }

    fun deleteSelectedText() {
        val id = _uiState.value.selectedTextId ?: return
        val current = _uiState.value.editState
        commitState(current.copy(textOverlays = current.textOverlays.filterNot { it.id == id }))
        _uiState.update { it.copy(selectedTextId = null) }
    }

    // --- Compare ---

    fun setComparingHold(active: Boolean) {
        _uiState.update { it.copy(isComparingHold = active) }
    }

    fun toggleSplitCompare() {
        _uiState.update { it.copy(isSplitCompare = !it.isSplitCompare, splitPosition = 0.5f) }
    }

    fun updateSplitPosition(pos: Float) {
        _uiState.update { it.copy(splitPosition = pos.coerceIn(0.05f, 0.95f)) }
    }

    // --- Undo / Redo / Reset ---

    fun undo() {
        val state = _uiState.value
        val previous = state.undoStack.lastOrNull() ?: return
        val currentSnapshot = EditorSnapshot(
            editState = state.editState,
            workingBitmap = state.sourceBitmap,
            aiEditsCount = state.aiEditsApplied,
        )
        val bitmapChanged = previous.workingBitmap != null && previous.workingBitmap !== state.sourceBitmap
        _uiState.update {
            it.copy(
                editState = previous.editState,
                sourceBitmap = previous.workingBitmap ?: it.sourceBitmap,
                aiEditsApplied = previous.aiEditsCount,
                pendingCropRect = previous.editState.cropRect,
                undoStack = it.undoStack.dropLast(1),
                redoStack = it.redoStack + currentSnapshot,
                selectedTextId = it.selectedTextId?.takeIf { id ->
                    previous.editState.textOverlays.any { ov -> ov.id == id }
                },
            )
        }
        if (bitmapChanged && previous.workingBitmap != null) {
            viewModelScope.launch {
                val thumb = ImageProcessingEngine.createThumbnail(previous.workingBitmap, maxDim = 200)
                _uiState.update { it.copy(thumbnailBitmap = thumb) }
            }
        }
        persistCurrentIfEdited()
    }

    fun redo() {
        val state = _uiState.value
        val next = state.redoStack.lastOrNull() ?: return
        val currentSnapshot = EditorSnapshot(
            editState = state.editState,
            workingBitmap = state.sourceBitmap,
            aiEditsCount = state.aiEditsApplied,
        )
        val bitmapChanged = next.workingBitmap != null && next.workingBitmap !== state.sourceBitmap
        _uiState.update {
            it.copy(
                editState = next.editState,
                sourceBitmap = next.workingBitmap ?: it.sourceBitmap,
                aiEditsApplied = next.aiEditsCount,
                pendingCropRect = next.editState.cropRect,
                undoStack = (it.undoStack + currentSnapshot).takeLast(MAX_UNDO),
                redoStack = it.redoStack.dropLast(1),
            )
        }
        if (bitmapChanged && next.workingBitmap != null) {
            viewModelScope.launch {
                val thumb = ImageProcessingEngine.createThumbnail(next.workingBitmap, maxDim = 200)
                _uiState.update { it.copy(thumbnailBitmap = thumb) }
            }
        }
        persistCurrentIfEdited()
    }

    fun showResetDialog() {
        _uiState.update { it.copy(showResetDialog = true) }
    }

    fun dismissResetDialog() {
        _uiState.update { it.copy(showResetDialog = false) }
    }

    fun confirmResetAll() {
        val state = _uiState.value
        val currentSnapshot = EditorSnapshot(
            editState = state.editState,
            workingBitmap = state.sourceBitmap,
            aiEditsCount = state.aiEditsApplied,
        )
        val orig = state.originalBitmap
        _uiState.update {
            it.copy(
                editState = EditState(),
                sourceBitmap = orig ?: it.sourceBitmap,
                aiEditsApplied = 0,
                lastAiActionLabel = null,
                aiRecipeUiState = AiRecipeUiState.Idle,
                undoStack = if (it.hasAnyChanges) (it.undoStack + currentSnapshot).takeLast(MAX_UNDO) else it.undoStack,
                redoStack = emptyList(),
                showResetDialog = false,
                pendingCropRect = CropRect(),
                selectedCropAspect = CropAspect.FREE,
                selectedTextId = null,
                isSplitCompare = false,
            )
        }
        if (orig != null) {
            viewModelScope.launch {
                val thumb = ImageProcessingEngine.createThumbnail(orig, maxDim = 200)
                _uiState.update { it.copy(thumbnailBitmap = thumb) }
            }
        }
    }

    // --- Export & Share ---

    fun openExportSheet() {
        _uiState.update { it.copy(showExportSheet = true, exportState = ExportState.Idle) }
    }

    fun dismissExportSheet() {
        _uiState.update { it.copy(showExportSheet = false, exportState = ExportState.Idle) }
    }

    fun setExportFormat(format: ExportFormat) {
        _uiState.update { it.copy(exportFormat = format) }
    }

    fun setExportQuality(quality: Int) {
        _uiState.update { it.copy(exportQuality = quality.coerceIn(60, 100)) }
    }

    fun exportToGallery() {
        val state = _uiState.value
        val sourceBmp = state.sourceBitmap ?: return
        _uiState.update { it.copy(exportState = ExportState.Exporting) }
        viewModelScope.launch {
            val rendered = runCatching {
                ImageProcessingEngine.renderFinalBitmap(sourceBmp, state.editState)
            }.getOrNull()
            if (rendered == null) {
                _uiState.update { it.copy(exportState = ExportState.Error("Failed to render edited image.")) }
                return@launch
            }
            val savedUri = ImageProcessingEngine.saveToGallery(
                context = appContext,
                bitmap = rendered,
                format = state.exportFormat,
                qualityPercent = state.exportQuality,
            )
            if (rendered != sourceBmp) rendered.recycle()
            if (savedUri != null) {
                persistCurrentIfEdited()
                _uiState.update { it.copy(exportState = ExportState.Success("Saved to Pictures/ChromaLab")) }
                _events.emit(EditorEvent.ShowMessage("Saved to Pictures/ChromaLab"))
            } else {
                _uiState.update { it.copy(exportState = ExportState.Error("Could not save to gallery.")) }
            }
        }
    }

    fun shareEditedPhoto() {
        val state = _uiState.value
        val sourceBmp = state.sourceBitmap ?: return
        _uiState.update { it.copy(exportState = ExportState.Exporting) }
        viewModelScope.launch {
            val rendered = runCatching {
                ImageProcessingEngine.renderFinalBitmap(sourceBmp, state.editState)
            }.getOrNull()
            if (rendered == null) {
                _uiState.update { it.copy(exportState = ExportState.Error("Failed to render photo for sharing.")) }
                return@launch
            }
            val shareUri = ImageProcessingEngine.createShareUri(
                context = appContext,
                bitmap = rendered,
                format = state.exportFormat,
                qualityPercent = state.exportQuality,
            )
            if (rendered != sourceBmp) rendered.recycle()
            if (shareUri != null) {
                _uiState.update { it.copy(exportState = ExportState.Idle, showExportSheet = false) }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = state.exportFormat.mimeType
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                _events.emit(EditorEvent.LaunchShare(Intent.createChooser(intent, "Share Photo")))
            } else {
                _uiState.update { it.copy(exportState = ExportState.Error("Unable to prepare image for sharing.")) }
            }
        }
    }

    // --- Internals ---

    private fun commitState(next: EditState) {
        _uiState.update { state ->
            val snapshot = EditorSnapshot(
                editState = state.editState,
                workingBitmap = state.sourceBitmap,
                aiEditsCount = state.aiEditsApplied,
            )
            state.copy(
                editState = next,
                undoStack = (state.undoStack + snapshot).takeLast(MAX_UNDO),
                redoStack = emptyList(),
            )
        }
        persistCurrentIfEdited()
    }

    private fun persistCurrentIfEdited() {
        val state = _uiState.value
        val source = state.photoSource ?: return
        val recordId = currentRecordId ?: return
        if (state.editState.isClean) return

        val (sourceType, sourceKey) = when (source) {
            is PhotoSource.Sample -> "sample" to source.sample.id
            is PhotoSource.Gallery -> "gallery" to source.uriString
        }
        val editCount = countActiveEdits(state.editState) + state.aiEditsApplied
        val record = RecentEditRecord(
            id = recordId,
            sourceType = sourceType,
            sourceKey = sourceKey,
            title = state.photoTitle,
            updatedAtMillis = System.currentTimeMillis(),
            presetId = state.editState.presetId,
            editCount = editCount,
            savedStateJson = repository.serializeEditState(state.editState),
        )
        val updated = repository.saveRecentEdit(record)
        _uiState.update { it.copy(recentEdits = updated) }
        viewModelScope.launch {
            cloudRepository.upsertRecentEdit(
                userId = currentUserId,
                recordId = recordId,
                sourceType = sourceType,
                sourceKey = sourceKey,
                title = state.photoTitle,
                editCount = editCount,
                editState = state.editState,
            ).onSuccess {
                _uiState.update { it.copy(isCloudSynced = true) }
            }.onFailure {
                _uiState.update { it.copy(isCloudSynced = false) }
            }
        }
    }

    private fun countActiveEdits(s: EditState): Int {
        var count = 0
        if (s.presetId != "original") count++
        count += AdjustParam.entries.count { s.adjustments.isModified(it) }
        if (!s.cropRect.isFull || s.rotationDegrees != 0 || kotlin.math.abs(s.straightenDegrees) > 0.2f || s.flipHorizontal || s.flipVertical) count++
        if (s.strokes.isNotEmpty()) count++
        if (s.textOverlays.isNotEmpty()) count++
        return count
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.substringBeforeLast('.') else null
            } else null
        }
    }.getOrNull()

    fun currentPresetName(): String = FilterPresets.byId(_uiState.value.editState.presetId).name

    companion object {
        private const val TAG = "EditorViewModel"
        private const val MAX_UNDO = 30
        private const val MAX_RECENT_EDITS = 20
    }
}
