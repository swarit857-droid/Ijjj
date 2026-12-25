package com.example.editor.ui.components

import android.graphics.Bitmap
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.engine.ImageProcessingEngine
import com.example.editor.model.CropRect
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditState
import com.example.editor.model.EditorTool
import com.example.editor.model.FilterPresets
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private enum class CropDragHandle {
    NONE,
    MOVE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
}

@Composable
fun PhotoEditorCanvas(
    bitmap: Bitmap,
    originalBitmap: Bitmap? = null,
    editState: EditState,
    activeTool: EditorTool,
    pendingCropRect: CropRect,
    isComparingHold: Boolean,
    isSplitCompare: Boolean,
    splitPosition: Float,
    activeStroke: DrawStroke?,
    selectedTextId: Long?,
    onCropRectChange: (CropRect) -> Unit,
    onSplitPositionChange: (Float) -> Unit,
    onStrokeStart: (NormalizedPoint) -> Unit,
    onStrokeAppend: (NormalizedPoint) -> Unit,
    onStrokeEnd: () -> Unit,
    onSelectText: (Long?) -> Unit,
    onMoveText: (Long, Float, Float) -> Unit,
    onEditText: (TextOverlay) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val origImageBitmap = remember(originalBitmap, bitmap) {
        (originalBitmap ?: bitmap).asImageBitmap()
    }

    val preset = remember(editState.presetId) { FilterPresets.byId(editState.presetId) }
    val effectiveAdjustments = remember(editState.adjustments, preset, editState.presetIntensity) {
        ImageProcessingEngine.combineAdjustments(editState.adjustments, preset, editState.presetIntensity)
    }
    val composeColorFilter = remember(effectiveAdjustments, preset, editState.presetIntensity) {
        val androidMatrix = ImageProcessingEngine.buildColorMatrix(
            adjustments = effectiveAdjustments,
            preset = preset,
            presetIntensity = editState.presetIntensity,
        )
        ColorFilter.colorMatrix(ComposeColorMatrix(androidMatrix.array))
    }

    // Deterministic lightweight grain dots generated once for preview speed
    val grainSeeds = remember {
        val r = Random(99)
        FloatArray(1600) { r.nextFloat() }
    }

    val currentPendingCrop by rememberUpdatedState(pendingCropRect)
    val currentSplit by rememberUpdatedState(splitPosition)
    val currentOverlays by rememberUpdatedState(editState.textOverlays)
    val currentSelectedText by rememberUpdatedState(selectedTextId)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val padPx = with(density) { 14.dp.toPx() }
        val maxW = with(density) { maxWidth.toPx() } - padPx * 2f
        val maxH = with(density) { maxHeight.toPx() } - padPx * 2f

        val quarterTurn = (editState.rotationDegrees % 180) != 0
        val rotW = if (quarterTurn) bitmap.height.toFloat() else bitmap.width.toFloat()
        val rotH = if (quarterTurn) bitmap.width.toFloat() else bitmap.height.toFloat()

        val inCropMode = activeTool == EditorTool.CROP
        val activeCrop = if (inCropMode) CropRect() else editState.cropRect

        val displayedRatio = ((rotW * activeCrop.width) / (rotH * activeCrop.height).coerceAtLeast(1f))
            .coerceIn(0.25f, 4f)

        val frameW: Float
        val frameH: Float
        if (maxW / maxH.coerceAtLeast(1f) > displayedRatio) {
            frameH = maxH.coerceAtLeast(1f)
            frameW = frameH * displayedRatio
        } else {
            frameW = maxW.coerceAtLeast(1f)
            frameH = frameW / displayedRatio
        }

        val frameLeft = (with(density) { maxWidth.toPx() } - frameW) / 2f
        val frameTop = (with(density) { maxHeight.toPx() } - frameH) / 2f

        val gestureModifier = when {
            inCropMode -> Modifier.pointerInput(frameW, frameH, frameLeft, frameTop) {
                var activeHandle = CropDragHandle.NONE
                var startRect = CropRect()
                val hitRadius = 32.dp.toPx()
                detectDragGestures(
                    onDragStart = { pos ->
                        startRect = currentPendingCrop
                        val l = frameLeft + startRect.left * frameW
                        val t = frameTop + startRect.top * frameH
                        val r = frameLeft + startRect.right * frameW
                        val b = frameTop + startRect.bottom * frameH
                        activeHandle = when {
                            Offset(pos.x, pos.y).let { (it - Offset(l, t)).getDistance() < hitRadius } -> CropDragHandle.TOP_LEFT
                            Offset(pos.x, pos.y).let { (it - Offset(r, t)).getDistance() < hitRadius } -> CropDragHandle.TOP_RIGHT
                            Offset(pos.x, pos.y).let { (it - Offset(l, b)).getDistance() < hitRadius } -> CropDragHandle.BOTTOM_LEFT
                            Offset(pos.x, pos.y).let { (it - Offset(r, b)).getDistance() < hitRadius } -> CropDragHandle.BOTTOM_RIGHT
                            abs(pos.x - l) < hitRadius && pos.y in t..b -> CropDragHandle.LEFT
                            abs(pos.x - r) < hitRadius && pos.y in t..b -> CropDragHandle.RIGHT
                            abs(pos.y - t) < hitRadius && pos.x in l..r -> CropDragHandle.TOP
                            abs(pos.y - b) < hitRadius && pos.x in l..r -> CropDragHandle.BOTTOM
                            pos.x in l..r && pos.y in t..b -> CropDragHandle.MOVE
                            else -> CropDragHandle.NONE
                        }
                    },
                    onDragEnd = { activeHandle = CropDragHandle.NONE },
                    onDragCancel = { activeHandle = CropDragHandle.NONE },
                    onDrag = { change, drag ->
                        if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                        change.consume()
                        val dx = drag.x / frameW.coerceAtLeast(1f)
                        val dy = drag.y / frameH.coerceAtLeast(1f)
                        val cur = currentPendingCrop
                        val minSize = 0.14f
                        val next = when (activeHandle) {
                            CropDragHandle.MOVE -> {
                                val w = cur.width
                                val h = cur.height
                                val nl = (cur.left + dx).coerceIn(0f, 1f - w)
                                val nt = (cur.top + dy).coerceIn(0f, 1f - h)
                                CropRect(nl, nt, nl + w, nt + h)
                            }
                            CropDragHandle.TOP_LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - minSize),
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - minSize),
                            )
                            CropDragHandle.TOP_RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + minSize, 1f),
                                top = (cur.top + dy).coerceIn(0f, cur.bottom - minSize),
                            )
                            CropDragHandle.BOTTOM_LEFT -> cur.copy(
                                left = (cur.left + dx).coerceIn(0f, cur.right - minSize),
                                bottom = (cur.bottom + dy).coerceIn(cur.top + minSize, 1f),
                            )
                            CropDragHandle.BOTTOM_RIGHT -> cur.copy(
                                right = (cur.right + dx).coerceIn(cur.left + minSize, 1f),
                                bottom = (cur.bottom + dy).coerceIn(cur.top + minSize, 1f),
                            )
                            CropDragHandle.LEFT -> cur.copy(left = (cur.left + dx).coerceIn(0f, cur.right - minSize))
                            CropDragHandle.RIGHT -> cur.copy(right = (cur.right + dx).coerceIn(cur.left + minSize, 1f))
                            CropDragHandle.TOP -> cur.copy(top = (cur.top + dy).coerceIn(0f, cur.bottom - minSize))
                            CropDragHandle.BOTTOM -> cur.copy(bottom = (cur.bottom + dy).coerceIn(cur.top + minSize, 1f))
                            CropDragHandle.NONE -> cur
                        }
                        onCropRectChange(next)
                    },
                )
            }
            activeTool == EditorTool.DRAW -> Modifier.pointerInput(frameW, frameH, frameLeft, frameTop) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val nx = ((pos.x - frameLeft) / frameW).coerceIn(0f, 1f)
                        val ny = ((pos.y - frameTop) / frameH).coerceIn(0f, 1f)
                        onStrokeStart(NormalizedPoint(nx, ny))
                    },
                    onDragEnd = { onStrokeEnd() },
                    onDragCancel = { onStrokeEnd() },
                    onDrag = { change, _ ->
                        change.consume()
                        val nx = ((change.position.x - frameLeft) / frameW).coerceIn(0f, 1f)
                        val ny = ((change.position.y - frameTop) / frameH).coerceIn(0f, 1f)
                        onStrokeAppend(NormalizedPoint(nx, ny))
                    },
                )
            }
            isSplitCompare -> Modifier.pointerInput(frameW, frameLeft) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val pos = ((change.position.x - frameLeft) / frameW.coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                    onSplitPositionChange(pos)
                }
            }
            activeTool == EditorTool.TEXT -> Modifier
                .pointerInput(frameW, frameH, frameLeft, frameTop) {
                    detectTapGestures(
                        onTap = { pos ->
                            val hit = hitTestTextOverlay(currentOverlays, pos, frameLeft, frameTop, frameW, frameH)
                            onSelectText(hit?.id)
                        },
                        onDoubleTap = { pos ->
                            val hit = hitTestTextOverlay(currentOverlays, pos, frameLeft, frameTop, frameW, frameH)
                            if (hit != null) onEditText(hit)
                        },
                    )
                }
                .pointerInput(frameW, frameH, frameLeft, frameTop) {
                    var draggingId: Long? = null
                    detectDragGestures(
                        onDragStart = { pos ->
                            val hit = hitTestTextOverlay(currentOverlays, pos, frameLeft, frameTop, frameW, frameH)
                            draggingId = hit?.id ?: currentSelectedText
                            if (hit != null) onSelectText(hit.id)
                        },
                        onDragEnd = { draggingId = null },
                        onDragCancel = { draggingId = null },
                        onDrag = { change, drag ->
                            val id = draggingId ?: return@detectDragGestures
                            change.consume()
                            onMoveText(id, drag.x / frameW.coerceAtLeast(1f), drag.y / frameH.coerceAtLeast(1f))
                        },
                    )
                }
            else -> Modifier
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier),
        ) {
            val fLeft = (size.width - frameW) / 2f
            val fTop = (size.height - frameH) / 2f

            // Subtle hairline studio border around the photo frame
            drawRect(
                color = Color(0xFF232730),
                topLeft = Offset(fLeft - 1f, fTop - 1f),
                size = Size(frameW + 2f, frameH + 2f),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Draw ORIGINAL layer when holding compare or for left side of split compare
            val drawOriginalLayer: DrawScope.() -> Unit = {
                drawPhotoFrame(
                    imageBitmap = origImageBitmap,
                    rotW = rotW,
                    rotH = rotH,
                    frameLeft = fLeft,
                    frameTop = fTop,
                    frameW = frameW,
                    frameH = frameH,
                    crop = activeCrop,
                    rotationDegrees = editState.rotationDegrees,
                    straightenDegrees = editState.straightenDegrees,
                    flipH = editState.flipHorizontal,
                    flipV = editState.flipVertical,
                    colorFilter = null,
                )
            }

            // Draw EDITED layer (filter + vignette + grain + strokes + text overlays)
            val drawEditedLayer: DrawScope.() -> Unit = {
                drawPhotoFrame(
                    imageBitmap = imageBitmap,
                    rotW = rotW,
                    rotH = rotH,
                    frameLeft = fLeft,
                    frameTop = fTop,
                    frameW = frameW,
                    frameH = frameH,
                    crop = activeCrop,
                    rotationDegrees = editState.rotationDegrees,
                    straightenDegrees = editState.straightenDegrees,
                    flipH = editState.flipHorizontal,
                    flipV = editState.flipVertical,
                    colorFilter = composeColorFilter,
                )

                // Vignette overlay
                if (effectiveAdjustments.vignette > 0.5f) {
                    val strength = (effectiveAdjustments.vignette / 100f).coerceIn(0f, 1f)
                    val radius = max(frameW, frameH) * 0.72f
                    drawRect(
                        brush = Brush.radialGradient(
                            0.45f to Color.Transparent,
                            0.76f to Color.Black.copy(alpha = strength * 0.28f),
                            1.0f to Color.Black.copy(alpha = strength * 0.80f),
                            center = Offset(fLeft + frameW / 2f, fTop + frameH / 2f),
                            radius = radius,
                        ),
                        topLeft = Offset(fLeft, fTop),
                        size = Size(frameW, frameH),
                    )
                }

                // Lightweight live film grain preview
                if (effectiveAdjustments.grain > 1f) {
                    val gStrength = (effectiveAdjustments.grain / 100f).coerceIn(0f, 1f)
                    val dotAlpha = gStrength * 0.19f
                    var i = 0
                    while (i + 2 < grainSeeds.size) {
                        val gx = fLeft + grainSeeds[i] * frameW
                        val gy = fTop + grainSeeds[i + 1] * frameH
                        val bright = grainSeeds[i + 2] > 0.5f
                        drawCircle(
                            color = if (bright) Color.White.copy(alpha = dotAlpha) else Color.Black.copy(alpha = dotAlpha * 1.2f),
                            radius = 1.2f,
                            center = Offset(gx, gy),
                        )
                        i += 3
                    }
                }

                // Brush markup strokes
                val minDim = min(frameW, frameH)
                editState.strokes.forEach { stroke ->
                    drawStrokePath(stroke, fLeft, fTop, frameW, frameH, minDim)
                }
                if (activeStroke != null) {
                    drawStrokePath(activeStroke, fLeft, fTop, frameW, frameH, minDim)
                }

                // Text overlays
                if (!inCropMode) {
                    editState.textOverlays.forEach { ov ->
                        drawCanvasTextOverlay(
                            overlay = ov,
                            frameLeft = fLeft,
                            frameTop = fTop,
                            frameW = frameW,
                            frameH = frameH,
                            isSelected = activeTool == EditorTool.TEXT && ov.id == selectedTextId,
                        )
                    }
                }
            }

            if (isComparingHold) {
                clipRect(fLeft, fTop, fLeft + frameW, fTop + frameH) {
                    drawOriginalLayer()
                }
            } else if (isSplitCompare) {
                val dividerX = fLeft + frameW * currentSplit
                clipRect(fLeft, fTop, dividerX, fTop + frameH) {
                    drawOriginalLayer()
                }
                clipRect(dividerX, fTop, fLeft + frameW, fTop + frameH) {
                    drawEditedLayer()
                }
                // Divider line & tactile handle
                drawLine(
                    color = AmberBright,
                    start = Offset(dividerX, fTop),
                    end = Offset(dividerX, fTop + frameH),
                    strokeWidth = 2.dp.toPx(),
                )
                val cy = fTop + frameH / 2f
                drawCircle(
                    color = ObsidianBg.copy(alpha = 0.85f),
                    radius = 16.dp.toPx(),
                    center = Offset(dividerX, cy),
                )
                drawCircle(
                    color = AmberBright,
                    radius = 16.dp.toPx(),
                    center = Offset(dividerX, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
                // Left/Right chevron ticks
                drawLine(
                    color = AmberBright,
                    start = Offset(dividerX - 6.dp.toPx(), cy),
                    end = Offset(dividerX - 2.dp.toPx(), cy - 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = AmberBright,
                    start = Offset(dividerX - 6.dp.toPx(), cy),
                    end = Offset(dividerX - 2.dp.toPx(), cy + 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = AmberBright,
                    start = Offset(dividerX + 6.dp.toPx(), cy),
                    end = Offset(dividerX + 2.dp.toPx(), cy - 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = AmberBright,
                    start = Offset(dividerX + 6.dp.toPx(), cy),
                    end = Offset(dividerX + 2.dp.toPx(), cy + 4.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            } else {
                clipRect(fLeft, fTop, fLeft + frameW, fTop + frameH) {
                    drawEditedLayer()
                }
            }

            // Interactive Crop Overlay
            if (inCropMode) {
                drawCropOverlay(
                    frameLeft = fLeft,
                    frameTop = fTop,
                    frameW = frameW,
                    frameH = frameH,
                    crop = pendingCropRect,
                )
            }
        }

        // Compare Mode Badges
        if (isComparingHold) {
            CompareBadge(
                label = stringResource(R.string.compare_original),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp),
            )
        } else if (isSplitCompare) {
            CompareBadge(
                label = stringResource(R.string.compare_original),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 18.dp, top = 18.dp),
            )
            CompareBadge(
                label = stringResource(R.string.compare_edited),
                accent = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 18.dp, top = 18.dp),
            )
        }
    }
}

private fun DrawScope.drawPhotoFrame(
    imageBitmap: androidx.compose.ui.graphics.ImageBitmap,
    rotW: Float,
    rotH: Float,
    frameLeft: Float,
    frameTop: Float,
    frameW: Float,
    frameH: Float,
    crop: CropRect,
    rotationDegrees: Int,
    straightenDegrees: Float,
    flipH: Boolean,
    flipV: Boolean,
    colorFilter: ColorFilter?,
) {
    // Full rotated image size mapped so that `crop` fills [frameLeft..frameLeft+frameW]
    val fullW = frameW / crop.width
    val fullH = frameH / crop.height
    val fullLeft = frameLeft - crop.left * fullW
    val fullTop = frameTop - crop.top * fullH

    val cx = fullLeft + fullW / 2f
    val cy = fullTop + fullH / 2f

    // Safe zoom factor when straightened so corners stay filled
    val absA = abs(straightenDegrees)
    val rad = Math.toRadians(absA.toDouble())
    val straightenScale = if (absA > 0.1f) {
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        max(
            (rotW * c + rotH * s) / rotW,
            (rotW * s + rotH * c) / rotH,
        )
    } else {
        1f
    }

    val quarterTurn = (rotationDegrees % 180) != 0
    val drawW = if (quarterTurn) fullH else fullW
    val drawH = if (quarterTurn) fullW else fullH

    withTransform({
        scale(
            scaleX = (if (flipH) -1f else 1f) * straightenScale,
            scaleY = (if (flipV) -1f else 1f) * straightenScale,
            pivot = Offset(cx, cy),
        )
        rotate(degrees = rotationDegrees.toFloat() + straightenDegrees, pivot = Offset(cx, cy))
    }) {
        drawImage(
            image = imageBitmap,
            dstOffset = IntOffset((cx - drawW / 2f).roundToInt(), (cy - drawH / 2f).roundToInt()),
            dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
            colorFilter = colorFilter,
        )
    }
}

private fun DrawScope.drawStrokePath(
    stroke: DrawStroke,
    frameLeft: Float,
    frameTop: Float,
    frameW: Float,
    frameH: Float,
    minDim: Float,
) {
    if (stroke.points.size < 2) return
    val path = Path()
    val first = stroke.points.first()
    path.moveTo(frameLeft + first.x * frameW, frameTop + first.y * frameH)
    for (i in 1 until stroke.points.size) {
        val prev = stroke.points[i - 1]
        val curr = stroke.points[i]
        val px = frameLeft + prev.x * frameW
        val py = frameTop + prev.y * frameH
        val mx = frameLeft + ((prev.x + curr.x) * 0.5f) * frameW
        val my = frameTop + ((prev.y + curr.y) * 0.5f) * frameH
        path.quadraticTo(px, py, mx, my)
    }
    val last = stroke.points.last()
    path.lineTo(frameLeft + last.x * frameW, frameTop + last.y * frameH)
    drawPath(
        path = path,
        color = Color(stroke.colorArgb.toInt()),
        style = Stroke(
            width = (stroke.widthFraction * minDim).coerceAtLeast(2f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun DrawScope.drawCanvasTextOverlay(
    overlay: TextOverlay,
    frameLeft: Float,
    frameTop: Float,
    frameW: Float,
    frameH: Float,
    isSelected: Boolean,
) {
    val baseSize = min(frameW, frameH) * 0.068f * overlay.scale.coerceIn(0.4f, 3.0f)
    val cx = frameLeft + overlay.x * frameW
    val cy = frameTop + overlay.y * frameH

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textSize = baseSize
            textAlign = AndroidPaint.Align.CENTER
            color = overlay.colorArgb.toInt()
            typeface = when (overlay.style) {
                TextOverlayStyle.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                else -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        }
        val lines = overlay.text.split("\n")
        val lineHeight = baseSize * 1.2f
        val totalHeight = lines.size * lineHeight
        val maxWidth = lines.maxOfOrNull { paint.measureText(it) } ?: baseSize
        val startY = cy - totalHeight / 2f + baseSize * 0.85f

        when (overlay.style) {
            TextOverlayStyle.BADGE -> {
                val padX = baseSize * 0.45f
                val padY = baseSize * 0.28f
                val bg = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = if (ImageProcessingEngine.isColorLight(overlay.colorArgb)) {
                        0xCC111318.toInt()
                    } else {
                        0xE6FFFFFF.toInt()
                    }
                }
                nc.drawRoundRect(
                    RectF(
                        cx - maxWidth / 2f - padX,
                        cy - totalHeight / 2f - padY,
                        cx + maxWidth / 2f + padX,
                        cy + totalHeight / 2f + padY,
                    ),
                    baseSize * 0.28f,
                    baseSize * 0.28f,
                    bg,
                )
            }
            TextOverlayStyle.NEON -> {
                paint.setShadowLayer(baseSize * 0.35f, 0f, 0f, overlay.colorArgb.toInt())
            }
            TextOverlayStyle.MINIMAL, TextOverlayStyle.EDITORIAL -> {
                paint.setShadowLayer(baseSize * 0.14f, 0f, baseSize * 0.05f, 0xAA000000.toInt())
            }
            TextOverlayStyle.OUTLINE -> Unit
        }

        lines.forEachIndexed { idx, line ->
            val y = startY + idx * lineHeight
            if (overlay.style == TextOverlayStyle.OUTLINE) {
                val strokePaint = AndroidPaint(paint).apply {
                    style = AndroidPaint.Style.STROKE
                    strokeWidth = baseSize * 0.12f
                    strokeJoin = AndroidPaint.Join.ROUND
                    color = if (ImageProcessingEngine.isColorLight(overlay.colorArgb)) {
                        0xFF0B0C0F.toInt()
                    } else {
                        0xFFFFFFFF.toInt()
                    }
                }
                nc.drawText(line, cx, y, strokePaint)
            }
            nc.drawText(line, cx, y, paint)
        }

        if (isSelected) {
            val boxPadX = baseSize * 0.55f
            val boxPadY = baseSize * 0.38f
            val selPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                style = AndroidPaint.Style.STROKE
                strokeWidth = 3f
                color = 0xFFF5A623.toInt()
            }
            nc.drawRoundRect(
                RectF(
                    cx - maxWidth / 2f - boxPadX,
                    cy - totalHeight / 2f - boxPadY,
                    cx + maxWidth / 2f + boxPadX,
                    cy + totalHeight / 2f + boxPadY,
                ),
                12f,
                12f,
                selPaint,
            )
        }
    }
}

private fun DrawScope.drawCropOverlay(
    frameLeft: Float,
    frameTop: Float,
    frameW: Float,
    frameH: Float,
    crop: CropRect,
) {
    val l = frameLeft + crop.left * frameW
    val t = frameTop + crop.top * frameH
    val r = frameLeft + crop.right * frameW
    val b = frameTop + crop.bottom * frameH
    val cw = r - l
    val ch = b - t

    // Dimmed outside scrim
    val dimColor = Color.Black.copy(alpha = 0.62f)
    drawRect(dimColor, Offset(frameLeft, frameTop), Size(frameW, (t - frameTop).coerceAtLeast(0f)))
    drawRect(dimColor, Offset(frameLeft, b), Size(frameW, (frameTop + frameH - b).coerceAtLeast(0f)))
    drawRect(dimColor, Offset(frameLeft, t), Size((l - frameLeft).coerceAtLeast(0f), ch))
    drawRect(dimColor, Offset(r, t), Size((frameLeft + frameW - r).coerceAtLeast(0f), ch))

    // Rule-of-thirds grid
    val gridColor = Color.White.copy(alpha = 0.35f)
    for (i in 1..2) {
        val vx = l + (cw * i / 3f)
        val hy = t + (ch * i / 3f)
        drawLine(gridColor, Offset(vx, t), Offset(vx, b), strokeWidth = 1.dp.toPx())
        drawLine(gridColor, Offset(l, hy), Offset(r, hy), strokeWidth = 1.dp.toPx())
    }

    // Main crop border
    drawRect(
        color = Color.White.copy(alpha = 0.9f),
        topLeft = Offset(l, t),
        size = Size(cw, ch),
        style = Stroke(width = 1.5.dp.toPx()),
    )

    // Bold amber L-bracket corners
    val arm = min(22.dp.toPx(), min(cw, ch) * 0.25f)
    val thick = 3.5.dp.toPx()
    val cornerColor = AmberBright
    // Top-left
    drawLine(cornerColor, Offset(l, t), Offset(l + arm, t), strokeWidth = thick, cap = StrokeCap.Round)
    drawLine(cornerColor, Offset(l, t), Offset(l, t + arm), strokeWidth = thick, cap = StrokeCap.Round)
    // Top-right
    drawLine(cornerColor, Offset(r, t), Offset(r - arm, t), strokeWidth = thick, cap = StrokeCap.Round)
    drawLine(cornerColor, Offset(r, t), Offset(r, t + arm), strokeWidth = thick, cap = StrokeCap.Round)
    // Bottom-left
    drawLine(cornerColor, Offset(l, b), Offset(l + arm, b), strokeWidth = thick, cap = StrokeCap.Round)
    drawLine(cornerColor, Offset(l, b), Offset(l, b - arm), strokeWidth = thick, cap = StrokeCap.Round)
    // Bottom-right
    drawLine(cornerColor, Offset(r, b), Offset(r - arm, b), strokeWidth = thick, cap = StrokeCap.Round)
    drawLine(cornerColor, Offset(r, b), Offset(r, b - arm), strokeWidth = thick, cap = StrokeCap.Round)
}

private fun hitTestTextOverlay(
    overlays: List<TextOverlay>,
    pos: Offset,
    frameLeft: Float,
    frameTop: Float,
    frameW: Float,
    frameH: Float,
): TextOverlay? {
    return overlays.asReversed().firstOrNull { ov ->
        val cx = frameLeft + ov.x * frameW
        val cy = frameTop + ov.y * frameH
        val baseSize = min(frameW, frameH) * 0.068f * ov.scale
        val halfW = max(baseSize * ov.text.length * 0.32f, 48f)
        val halfH = max(baseSize * 1.15f, 44f)
        pos.x in (cx - halfW)..(cx + halfW) && pos.y in (cy - halfH)..(cy + halfH)
    }
}

@Composable
private fun CompareBadge(
    label: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.border(
            width = 1.dp,
            color = if (accent) AmberAccent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.25f),
            shape = RoundedCornerShape(999.dp),
        ),
        shape = RoundedCornerShape(999.dp),
        color = Color.Black.copy(alpha = 0.68f),
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (accent) AmberBright else Color.White,
            letterSpacing = 0.8.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
