package com.example.editor.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import android.media.ExifInterface
import com.example.editor.model.Adjustments
import com.example.editor.model.EditState
import com.example.editor.model.ExportFormat
import com.example.editor.model.FilterPreset
import com.example.editor.model.FilterPresets
import com.example.editor.model.PhotoSource
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ImageProcessingEngine {

    private const val MAX_PREVIEW_DIM = 1440
    private const val MAX_EXPORT_DIM = 2880

    fun combineAdjustments(
        base: Adjustments,
        preset: FilterPreset,
        intensity: Float,
    ): Adjustments {
        val t = intensity.coerceIn(0f, 1f)
        if (preset.id == "original" || t <= 0.001f) return base
        val p = preset.adjustments
        return Adjustments(
            exposure = (base.exposure + p.exposure * t).coerceIn(-100f, 100f),
            contrast = (base.contrast + p.contrast * t).coerceIn(-100f, 100f),
            brightness = (base.brightness + p.brightness * t).coerceIn(-100f, 100f),
            saturation = (base.saturation + p.saturation * t).coerceIn(-100f, 100f),
            warmth = (base.warmth + p.warmth * t).coerceIn(-100f, 100f),
            tint = (base.tint + p.tint * t).coerceIn(-100f, 100f),
            fade = (base.fade + p.fade * t).coerceIn(0f, 100f),
            vignette = (base.vignette + p.vignette * t).coerceIn(0f, 100f),
            grain = (base.grain + p.grain * t).coerceIn(0f, 100f),
            sharpen = (base.sharpen + p.sharpen * t).coerceIn(0f, 100f),
        )
    }

    /**
     * Builds an exact 4x5 Android ColorMatrix combining exposure, contrast, brightness,
     * saturation, warmth, tint, fade, and optional preset film matrix tint.
     */
    fun buildColorMatrix(
        adjustments: Adjustments,
        preset: FilterPreset? = null,
        presetIntensity: Float = 1f,
    ): ColorMatrix {
        val result = ColorMatrix()

        // 1. Exposure (multiplicative gain in linear-ish space)
        if (kotlin.math.abs(adjustments.exposure) > 0.01f) {
            val ev = adjustments.exposure / 100f // -1..+1
            val scale = 2f.pow(ev * 1.15f)
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        scale, 0f, 0f, 0f, 0f,
                        0f, scale, 0f, 0f, 0f,
                        0f, 0f, scale, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }

        // 2. Contrast (scale around 128 midpoint)
        if (kotlin.math.abs(adjustments.contrast) > 0.01f) {
            val c = (adjustments.contrast / 100f)
            val scale = if (c >= 0f) 1f + c * 0.9f else 1f + c * 0.55f
            val translate = 128f * (1f - scale)
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        scale, 0f, 0f, 0f, translate,
                        0f, scale, 0f, 0f, translate,
                        0f, 0f, scale, 0f, translate,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }

        // 3. Brightness (additive offset)
        if (kotlin.math.abs(adjustments.brightness) > 0.01f) {
            val b = adjustments.brightness * 0.85f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, b,
                        0f, 1f, 0f, 0f, b,
                        0f, 0f, 1f, 0f, b,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }

        // 4. Saturation
        if (kotlin.math.abs(adjustments.saturation) > 0.01f) {
            val sat = (1f + adjustments.saturation / 100f).coerceIn(0f, 2.2f)
            val satMatrix = ColorMatrix().apply { setSaturation(sat) }
            result.postConcat(satMatrix)
        }

        // 5. Warmth (amber <-> cool blue) & Tint (magenta <-> green)
        if (kotlin.math.abs(adjustments.warmth) > 0.01f || kotlin.math.abs(adjustments.tint) > 0.01f) {
            val w = adjustments.warmth / 100f
            val t = adjustments.tint / 100f
            val rShift = w * 26f + t * 10f
            val gShift = -t * 16f + w * 4f
            val bShift = -w * 28f + t * 12f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        1f + w * 0.06f, 0f, 0f, 0f, rShift,
                        0f, 1f - t * 0.04f, 0f, 0f, gShift,
                        0f, 0f, 1f - w * 0.06f, 0f, bShift,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }

        // 6. Preset film look matrix blended by intensity
        if (preset?.matrixTint != null && presetIntensity > 0.001f) {
            val identity = ColorMatrix().array
            val blended = FloatArray(20) { i ->
                identity[i] + (preset.matrixTint[i] - identity[i]) * presetIntensity.coerceIn(0f, 1f)
            }
            result.postConcat(ColorMatrix(blended))
        }

        // 7. Fade (lift shadows toward matte gray)
        if (adjustments.fade > 0.01f) {
            val f = (adjustments.fade / 100f).coerceIn(0f, 1f)
            val scale = 1f - f * 0.24f
            val lift = f * 38f
            result.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        scale, 0f, 0f, 0f, lift,
                        0f, scale, 0f, 0f, lift,
                        0f, 0f, scale, 0f, lift + f * 3f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            )
        }

        return result
    }

    suspend fun decodeBitmap(
        context: Context,
        source: PhotoSource,
        maxDimension: Int = MAX_PREVIEW_DIM,
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            when (source) {
                is PhotoSource.Sample -> {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeResource(context.resources, source.sample.drawableRes, bounds)
                    val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeResource(context.resources, source.sample.drawableRes, opts)
                        ?.let { scaleDownIfNeeded(it, maxDimension) }
                }
                is PhotoSource.Gallery -> {
                    val uri = Uri.parse(source.uriString)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)
                    } ?: return@runCatching null
                    val exifOrientation = readExifRotation(context, uri)
                    val oriented = applyExifOrientation(raw, exifOrientation)
                    scaleDownIfNeeded(oriented, maxDimension)
                }
            }
        }.getOrNull()
    }

    private fun readExifRotation(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    private fun applyExifOrientation(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        val largest = max(width, height)
        while (largest / inSampleSize > maxDim * 1.6f) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / largest
        val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        if (scaled != bitmap) bitmap.recycle()
        return scaled
    }

    suspend fun createThumbnail(source: Bitmap, maxDim: Int = 220): Bitmap = withContext(Dispatchers.Default) {
        val scale = maxDim.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        Bitmap.createScaledBitmap(source, w, h, true)
    }

    /**
     * Renders the final full-resolution edited bitmap including transforms, crop, color grading,
     * sharpen convolution, vignette, grain, brush strokes, and styled text overlays.
     */
    suspend fun renderFinalBitmap(
        source: Bitmap,
        state: EditState,
        maxDimension: Int = MAX_EXPORT_DIM,
    ): Bitmap = withContext(Dispatchers.Default) {
        // 1. Apply 90° rotation, flips, and straighten
        val transformed = applyGeometry(source, state)

        // 2. Apply crop rect
        val crop = state.cropRect
        val cx = (crop.left * transformed.width).toInt().coerceIn(0, transformed.width - 1)
        val cy = (crop.top * transformed.height).toInt().coerceIn(0, transformed.height - 1)
        val cw = (crop.width * transformed.width).toInt().coerceIn(1, transformed.width - cx)
        val ch = (crop.height * transformed.height).toInt().coerceIn(1, transformed.height - cy)
        val cropped = Bitmap.createBitmap(transformed, cx, cy, cw, ch)
        if (cropped != transformed && transformed != source) transformed.recycle()

        val sized = if (max(cropped.width, cropped.height) > maxDimension) {
            scaleDownIfNeeded(cropped, maxDimension)
        } else {
            cropped
        }

        // 3. Apply combined color matrix
        val preset = FilterPresets.byId(state.presetId)
        val effective = combineAdjustments(state.adjustments, preset, state.presetIntensity)
        val matrix = buildColorMatrix(effective, preset, state.presetIntensity)

        val output = Bitmap.createBitmap(sized.width, sized.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix)
        }
        canvas.drawBitmap(sized, 0f, 0f, paint)
        if (sized != source && sized != cropped) sized.recycle()
        if (cropped != source && cropped != sized) cropped.recycle()

        // 4. Optional sharpen (3x3 unsharp kernel)
        if (effective.sharpen > 1f) {
            applySharpenInPlace(output, (effective.sharpen / 100f).coerceIn(0f, 1f))
        }

        // 5. Vignette
        if (effective.vignette > 0.5f) {
            drawVignette(canvas, output.width.toFloat(), output.height.toFloat(), effective.vignette / 100f)
        }

        // 6. Film Grain
        if (effective.grain > 0.5f) {
            applyGrainInPlace(output, (effective.grain / 100f).coerceIn(0f, 1f))
        }

        // 7. Draw strokes
        val minDim = min(output.width, output.height).toFloat()
        for (stroke in state.strokes) {
            if (stroke.points.size < 2) continue
            val path = Path()
            val first = stroke.points.first()
            path.moveTo(first.x * output.width, first.y * output.height)
            for (i in 1 until stroke.points.size) {
                val prev = stroke.points[i - 1]
                val curr = stroke.points[i]
                val mx = ((prev.x + curr.x) * 0.5f) * output.width
                val my = ((prev.y + curr.y) * 0.5f) * output.height
                path.quadTo(prev.x * output.width, prev.y * output.height, mx, my)
            }
            val last = stroke.points.last()
            path.lineTo(last.x * output.width, last.y * output.height)

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.colorArgb.toInt()
                style = Paint.Style.STROKE
                strokeWidth = (stroke.widthFraction * minDim).coerceAtLeast(2f)
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, strokePaint)
        }

        // 8. Text overlays
        for (overlay in state.textOverlays) {
            drawTextOverlay(canvas, overlay, output.width.toFloat(), output.height.toFloat())
        }

        output
    }

    private fun applyGeometry(source: Bitmap, state: EditState): Bitmap {
        val totalAngle = state.rotationDegrees.toFloat() + state.straightenDegrees
        if (totalAngle == 0f && !state.flipHorizontal && !state.flipVertical) return source

        val matrix = Matrix().apply {
            val sx = if (state.flipHorizontal) -1f else 1f
            val sy = if (state.flipVertical) -1f else 1f
            postScale(sx, sy, source.width / 2f, source.height / 2f)
            postRotate(totalAngle, source.width / 2f, source.height / 2f)
        }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

        // When straightened slightly, zoom-crop inner safe rectangle to avoid black corner triangles
        val straightenAbs = kotlin.math.abs(state.straightenDegrees)
        if (straightenAbs > 0.2f && rotated.width > 8 && rotated.height > 8) {
            val isQuarterTurn = (state.rotationDegrees % 180) != 0
            val origW = if (isQuarterTurn) source.height.toFloat() else source.width.toFloat()
            val origH = if (isQuarterTurn) source.width.toFloat() else source.height.toFloat()
            val rad = Math.toRadians(straightenAbs.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val scale = max(
                (origW * cosA + origH * sinA) / origW,
                (origW * sinA + origH * cosA) / origH,
            )
            val safeW = (origW / scale).toInt().coerceIn(1, rotated.width)
            val safeH = (origH / scale).toInt().coerceIn(1, rotated.height)
            val left = ((rotated.width - safeW) / 2).coerceAtLeast(0)
            val top = ((rotated.height - safeH) / 2).coerceAtLeast(0)
            val trimmed = Bitmap.createBitmap(rotated, left, top, safeW, safeH)
            if (trimmed != rotated) rotated.recycle()
            return trimmed
        }
        return rotated
    }

    private fun drawVignette(canvas: Canvas, w: Float, h: Float, strength: Float) {
        val radius = max(w, h) * 0.72f
        val alpha = (strength * 205f).toInt().coerceIn(0, 220)
        val gradient = RadialGradient(
            w / 2f,
            h / 2f,
            radius,
            intArrayOf(
                AndroidColor.TRANSPARENT,
                AndroidColor.argb((alpha * 0.28f).toInt(), 0, 0, 0),
                AndroidColor.argb(alpha, 0, 0, 0),
            ),
            floatArrayOf(0.45f, 0.76f, 1.0f),
            Shader.TileMode.CLAMP,
        )
        val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = gradient
        }
        canvas.drawRect(0f, 0f, w, h, vignettePaint)
    }

    private fun applyGrainInPlace(bitmap: Bitmap, strength: Float) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rand = Random(42)
        val maxDelta = (strength * 34f).toInt().coerceAtLeast(1)
        for (i in pixels.indices) {
            val c = pixels[i]
            val delta = rand.nextInt(-maxDelta, maxDelta + 1)
            val a = (c ushr 24) and 0xFF
            val r = (((c ushr 16) and 0xFF) + delta).coerceIn(0, 255)
            val g = (((c ushr 8) and 0xFF) + delta).coerceIn(0, 255)
            val b = ((c and 0xFF) + delta).coerceIn(0, 255)
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applySharpenInPlace(bitmap: Bitmap, strength: Float) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3) return
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)
        val k = strength * 0.75f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val up = src[idx - w]
                val down = src[idx + w]
                val left = src[idx - 1]
                val right = src[idx + 1]

                val rC = (c ushr 16) and 0xFF
                val gC = (c ushr 8) and 0xFF
                val bC = c and 0xFF

                val rAvg = (((up ushr 16) and 0xFF) + ((down ushr 16) and 0xFF) + ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)) * 0.25f
                val gAvg = (((up ushr 8) and 0xFF) + ((down ushr 8) and 0xFF) + ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)) * 0.25f
                val bAvg = ((up and 0xFF) + (down and 0xFF) + (left and 0xFF) + (right and 0xFF)) * 0.25f

                val r = (rC + (rC - rAvg) * k * 2.2f).toInt().coerceIn(0, 255)
                val g = (gC + (gC - gAvg) * k * 2.2f).toInt().coerceIn(0, 255)
                val b = (bC + (bC - bAvg) * k * 2.2f).toInt().coerceIn(0, 255)
                dst[idx] = (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    private fun drawTextOverlay(
        canvas: Canvas,
        overlay: TextOverlay,
        w: Float,
        h: Float,
    ) {
        val baseSize = min(w, h) * 0.068f * overlay.scale.coerceIn(0.4f, 3.0f)
        val cx = overlay.x * w
        val cy = overlay.y * h
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = baseSize
            textAlign = Paint.Align.CENTER
            color = overlay.colorArgb.toInt()
            typeface = when (overlay.style) {
                TextOverlayStyle.EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                TextOverlayStyle.BADGE -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                TextOverlayStyle.OUTLINE -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                TextOverlayStyle.NEON -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                TextOverlayStyle.MINIMAL -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
        }
        val lines = overlay.text.split("\n")
        val lineHeight = baseSize * 1.2f
        val totalHeight = lines.size * lineHeight
        val startY = cy - totalHeight / 2f + baseSize * 0.85f

        when (overlay.style) {
            TextOverlayStyle.BADGE -> {
                val maxWidth = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f
                val padX = baseSize * 0.45f
                val padY = baseSize * 0.28f
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isColorLight(overlay.colorArgb)) 0xCC111318.toInt() else 0xE6FFFFFF.toInt()
                }
                canvas.drawRoundRect(
                    cx - maxWidth / 2f - padX,
                    cy - totalHeight / 2f - padY,
                    cx + maxWidth / 2f + padX,
                    cy + totalHeight / 2f + padY,
                    baseSize * 0.28f,
                    baseSize * 0.28f,
                    bgPaint,
                )
            }
            TextOverlayStyle.NEON -> {
                textPaint.setShadowLayer(baseSize * 0.35f, 0f, 0f, overlay.colorArgb.toInt())
            }
            TextOverlayStyle.MINIMAL, TextOverlayStyle.EDITORIAL -> {
                textPaint.setShadowLayer(baseSize * 0.14f, 0f, baseSize * 0.05f, 0x99000000.toInt())
            }
            TextOverlayStyle.OUTLINE -> Unit
        }

        lines.forEachIndexed { index, line ->
            val y = startY + index * lineHeight
            if (overlay.style == TextOverlayStyle.OUTLINE) {
                val strokePaint = Paint(textPaint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = baseSize * 0.12f
                    strokeJoin = Paint.Join.ROUND
                    color = if (isColorLight(overlay.colorArgb)) 0xFF0B0C0F.toInt() else 0xFFFFFFFF.toInt()
                }
                canvas.drawText(line, cx, y, strokePaint)
            }
            canvas.drawText(line, cx, y, textPaint)
        }
    }

    fun isColorLight(argb: Long): Boolean {
        val c = argb.toInt()
        val r = (c ushr 16) and 0xFF
        val g = (c ushr 8) and 0xFF
        val b = c and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) > 150
    }

    /**
     * Saves the rendered bitmap into Pictures/ChromaLab via MediaStore (zero permission on API 29+).
     */
    suspend fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat,
        qualityPercent: Int,
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val timestamp = System.currentTimeMillis()
            val fileName = "ChromaLab_$timestamp.${format.extension}"
            val compressFormat = when (format) {
                ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            }
            val quality = if (format == ExportFormat.PNG) 100 else qualityPercent.coerceIn(50, 100)

            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ChromaLab")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: return@runCatching null

            resolver.openOutputStream(uri)?.use { stream ->
                bitmap.compress(compressFormat, quality, stream)
            } ?: run {
                resolver.delete(uri, null, null)
                return@runCatching null
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            uri
        }.getOrNull()
    }

    /**
     * Writes an export image to app cache and returns a FileProvider content Uri for sharing.
     */
    suspend fun createShareUri(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat,
        qualityPercent: Int,
    ): Uri? = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportDir, "chromalab_share_${System.currentTimeMillis()}.${format.extension}")
            val compressFormat = when (format) {
                ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            }
            val quality = if (format == ExportFormat.PNG) 100 else qualityPercent.coerceIn(50, 100)
            FileOutputStream(file).use { out ->
                bitmap.compress(compressFormat, quality, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()
    }
}
