package com.example.editor.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.editor.model.AiMagicAction
import com.example.editor.model.BgBackdropStyle
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 100% free, zero-billing, on-device pixel processing engine powering:
 * - Unblur (dual-scale halo-clamped unsharp deconvolution)
 * - Remove Reflection / No Glare (specular highlight & haze suppression)
 * - Remove Background (perimeter color-model + center-saliency segmentation with feathered cutout)
 * - Magic Enhance (histogram auto-levels, S-curve contrast, vibrance)
 * - Low-Light Night Fix (shadow gamma lift + edge-preserving denoise)
 * - Sky Glow (upper-frame golden-hour atmospheric harmonizer)
 * - Portrait Retouch (skin-tone preserving soft-blur + eye/hair crispness)
 * - Cinematic Relight (directional golden rim & key light sculpting)
 */
object OnDeviceAiEngine {

    suspend fun process(
        source: Bitmap,
        action: AiMagicAction,
        bgBackdrop: BgBackdropStyle = BgBackdropStyle.STUDIO_DARK,
    ): Bitmap = withContext(Dispatchers.Default) {
        when (action) {
            AiMagicAction.UNBLUR -> applyUnblur(source)
            AiMagicAction.REMOVE_REFLECTION -> applyRemoveReflection(source)
            AiMagicAction.REMOVE_BG -> applyRemoveBackground(source, bgBackdrop)
            AiMagicAction.MAGIC_ENHANCE -> applyAutoEnhance(source)
            AiMagicAction.LOW_LIGHT -> applyLowLightFix(source)
            AiMagicAction.SKY_GLOW -> applySkyGlow(source)
            AiMagicAction.PORTRAIT_RETOUCH -> applyPortraitRetouch(source)
            AiMagicAction.RELIGHT -> applyRelight(source)
        }
    }

    /**
     * Dual-scale unsharp mask deconvolution that restores fine edge acuity and mid-frequency clarity
     * without blowing out halos or amplifying flat-area noise excessively.
     */
    private fun applyUnblur(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val blurFine = fastBoxBlur(pixels, w, h, radius = 1)
        val blurMedium = fastBoxBlur(blurFine, w, h, radius = 3)

        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c and 0xFF000000.toInt()
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val bf = blurFine[i]
            val rf = (bf ushr 16) and 0xFF
            val gf = (bf ushr 8) and 0xFF
            val bfB = bf and 0xFF

            val bm = blurMedium[i]
            val rm = (bm ushr 16) and 0xFF
            val gm = (bm ushr 8) and 0xFF
            val bmB = bm and 0xFF

            // Fine detail + medium clarity boost with soft halo clamping & noise gate
            val dr1 = r - rf
            val dg1 = g - gf
            val db1 = b - bfB

            val dr2 = r - rm
            val dg2 = g - gm
            val db2 = b - bmB

            val edgeStrength = (abs(dr1) + abs(dg1) + abs(db1)) / 3f
            val gate = ((edgeStrength - 2f) / 6f).coerceIn(0f, 1f)

            val rOut = (r + (dr1 * 1.45f * gate + dr2 * 0.55f).coerceIn(-48f, 48f)).toInt().coerceIn(0, 255)
            val gOut = (g + (dg1 * 1.45f * gate + dg2 * 0.55f).coerceIn(-48f, 48f)).toInt().coerceIn(0, 255)
            val bOut = (b + (db1 * 1.45f * gate + db2 * 0.55f).coerceIn(-48f, 48f)).toInt().coerceIn(0, 255)

            out[i] = a or (rOut shl 16) or (gOut shl 8) or bOut
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Suppresses glass reflections, white window glare, and veiling haze:
     * targets bright + low-saturation glare zones to pull back highlights while restoring
     * local contrast and color depth underneath.
     */
    private fun applyRemoveReflection(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val localBg = fastBoxBlur(pixels, w, h, radius = 8)
        val out = IntArray(w * h)

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c and 0xFF000000.toInt()
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f

            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = if (maxC > 0.001f) (maxC - minC) / maxC else 0f

            // Reflections on glass tend to be bright and desaturated (veiling glare)
            val glareWeight = ((luma - 0.52f) / 0.48f).coerceIn(0f, 1f) *
                (1f - sat * 0.72f).coerceIn(0.15f, 1f)

            val lb = localBg[i]
            val lr = ((lb ushr 16) and 0xFF) / 255f
            val lg = ((lb ushr 8) and 0xFF) / 255f
            val lbB = (lb and 0xFF) / 255f
            val localLuma = 0.299f * lr + 0.587f * lg + 0.114f * lbB

            // Mild dehaze pull-down + highlight recovery
            val suppress = glareWeight * 0.26f + (localLuma - 0.45f).coerceIn(0f, 0.4f) * 0.18f
            val dehazeScale = 1f + glareWeight * 0.22f

            var rN = ((r - suppress) * dehazeScale).coerceIn(0f, 1f)
            var gN = ((g - suppress) * dehazeScale).coerceIn(0f, 1f)
            var bN = ((b - suppress) * dehazeScale).coerceIn(0f, 1f)

            // Restore subtle color saturation lost behind glare veil
            val outLuma = 0.299f * rN + 0.587f * gN + 0.114f * bN
            val satBoost = 1f + glareWeight * 0.42f + 0.08f
            rN = (outLuma + (rN - outLuma) * satBoost).coerceIn(0f, 1f)
            gN = (outLuma + (gN - outLuma) * satBoost).coerceIn(0f, 1f)
            bN = (outLuma + (bN - outLuma) * satBoost).coerceIn(0f, 1f)

            // Gentle crispness recovery
            val rD = (rN - lr) * 0.18f
            val gD = (gN - lg) * 0.18f
            val bD = (bN - lbB) * 0.18f

            val rOut = ((rN + rD).coerceIn(0f, 1f) * 255f).toInt()
            val gOut = ((gN + gD).coerceIn(0f, 1f) * 255f).toInt()
            val bOut = ((bN + bD).coerceIn(0f, 1f) * 255f).toInt()

            out[i] = a or (rOut shl 16) or (gOut shl 8) or bOut
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Real on-device background cutout:
     * builds a multi-sample perimeter background palette, computes color-distance + center saliency
     * probability mask, smooths/feathers the mask, and composites onto the chosen backdrop.
     */
    private fun applyRemoveBackground(
        source: Bitmap,
        backdrop: BgBackdropStyle,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // 1. Sample border clusters to capture background colors (left, right, top strips)
        val samplesR = ArrayList<Float>()
        val samplesG = ArrayList<Float>()
        val samplesB = ArrayList<Float>()
        val step = max(1, min(w, h) / 28)

        fun addSample(x: Int, y: Int) {
            val c = pixels[y * w + x]
            samplesR.add(((c ushr 16) and 0xFF).toFloat())
            samplesG.add(((c ushr 8) and 0xFF).toFloat())
            samplesB.add((c and 0xFF).toFloat())
        }

        for (x in 0 until w step step) {
            addSample(x, 0)
            addSample(x, min(h - 1, 3))
        }
        for (y in 0 until (h * 0.85f).toInt() step step) {
            addSample(0, y)
            addSample(w - 1, y)
        }

        val sampleCount = samplesR.size.coerceAtLeast(1)
        val avgR = samplesR.sum() / sampleCount
        val avgG = samplesG.sum() / sampleCount
        val avgB = samplesB.sum() / sampleCount

        // Measure color variance to adapt threshold automatically
        var avgDist = 0f
        for (i in 0 until sampleCount) {
            avgDist += colorDist(samplesR[i], samplesG[i], samplesB[i], avgR, avgG, avgB)
        }
        val bgSpread = (avgDist / sampleCount).coerceIn(14f, 65f)
        val lowThresh = bgSpread * 0.85f
        val highThresh = bgSpread * 2.05f

        // 2. Compute soft foreground alpha mask combining color distance from nearest border samples & spatial prior
        val mask = FloatArray(w * h)
        val cx = w * 0.5f
        val cy = h * 0.48f
        val rx = w * 0.42f
        val ry = h * 0.46f

        for (y in 0 until h) {
            val dy = (y - cy) / ry
            for (x in 0 until w) {
                val dx = (x - cx) / rx
                val radial = sqrt(dx * dx + dy * dy)
                val spatialPrior = (1.28f - radial * 0.72f).coerceIn(0.0f, 1.0f)

                val c = pixels[y * w + x]
                val r = ((c ushr 16) and 0xFF).toFloat()
                val g = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()

                // Minimum distance to every 3rd border sample (handles multi-tone backgrounds like sky+wall)
                var minBorderDist = colorDist(r, g, b, avgR, avgG, avgB)
                var sIdx = 0
                while (sIdx < sampleCount) {
                    val d = colorDist(r, g, b, samplesR[sIdx], samplesG[sIdx], samplesB[sIdx])
                    if (d < minBorderDist) minBorderDist = d
                    sIdx += 3
                }

                val colorProb = ((minBorderDist - lowThresh) / (highThresh - lowThresh).coerceAtLeast(1f))
                    .coerceIn(0f, 1f)

                // Strong foreground inside center ellipse, strong background on far corners
                val combined = (colorProb * 0.68f + spatialPrior * 0.32f +
                    if (radial < 0.45f) 0.25f else if (radial > 1.25f) -0.25f else 0f)
                mask[y * w + x] = smoothStep(0.32f, 0.72f, combined)
            }
        }

        // 3. Feather mask edges cleanly
        val softMask = featherMask(mask, w, h, radius = max(2, min(w, h) / 140))

        // 4. Prepare backdrop buffer
        val bgBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val bgCanvas = Canvas(bgBitmap)
        when (backdrop) {
            BgBackdropStyle.STUDIO_DARK -> {
                val paint = Paint().apply {
                    shader = RadialGradient(
                        w * 0.5f,
                        h * 0.42f,
                        max(w, h) * 0.72f,
                        intArrayOf(0xFF282D38.toInt(), 0xFF14171E.toInt(), 0xFF0A0B0F.toInt()),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                bgCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            BgBackdropStyle.PURE_WHITE -> {
                val paint = Paint().apply {
                    shader = RadialGradient(
                        w * 0.5f,
                        h * 0.45f,
                        max(w, h) * 0.75f,
                        intArrayOf(0xFFFFFFFF.toInt(), 0xFFF4F5F7.toInt(), 0xFFE6E8EC.toInt()),
                        floatArrayOf(0f, 0.65f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                bgCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            BgBackdropStyle.WARM_CREAM -> {
                val paint = Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, w.toFloat(), h.toFloat(),
                        intArrayOf(0xFFFBF6EE.toInt(), 0xFFF2E8D8.toInt(), 0xFFE3D5C0.toInt()),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                bgCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            }
            BgBackdropStyle.SOFT_BOKEH -> {
                val blur1 = fastBoxBlur(pixels, w, h, radius = max(6, min(w, h) / 48))
                val blur2 = fastBoxBlur(blur1, w, h, radius = max(6, min(w, h) / 48))
                bgBitmap.setPixels(blur2, 0, w, 0, 0, w, h)
            }
        }

        val bgPixels = IntArray(w * h)
        bgBitmap.getPixels(bgPixels, 0, w, 0, 0, w, h)
        bgBitmap.recycle()

        // 5. Alpha composite foreground subject cleanly over studio backdrop
        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val m = softMask[i]
            val fg = pixels[i]
            val bg = bgPixels[i]

            val r = (((fg ushr 16) and 0xFF) * m + ((bg ushr 16) and 0xFF) * (1f - m)).toInt().coerceIn(0, 255)
            val g = (((fg ushr 8) and 0xFF) * m + ((bg ushr 8) and 0xFF) * (1f - m)).toInt().coerceIn(0, 255)
            val b = ((fg and 0xFF) * m + (bg and 0xFF) * (1f - m)).toInt().coerceIn(0, 255)
            out[i] = 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Studio auto-enhance: 1%/99% histogram stretch + gentle S-curve + natural vibrance boost.
     */
    private fun applyAutoEnhance(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        for (c in pixels) {
            val luma = (((c ushr 16) and 0xFF) * 77 + ((c ushr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
            hist[luma.coerceIn(0, 255)]++
        }

        val total = pixels.size
        var acc = 0
        var low = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= total * 0.01f) {
                low = i
                break
            }
        }
        acc = 0
        var high = 255
        for (i in 255 downTo 0) {
            acc += hist[i]
            if (acc >= total * 0.01f) {
                high = i
                break
            }
        }

        val lo = min(low, 36).toFloat()
        val hi = max(high, 218).toFloat()
        val span = (hi - lo).coerceAtLeast(60f)

        val out = IntArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = c and 0xFF000000.toInt()
            var r = ((((c ushr 16) and 0xFF) - lo) / span).coerceIn(0f, 1f)
            var g = ((((c ushr 8) and 0xFF) - lo) / span).coerceIn(0f, 1f)
            var b = (((c and 0xFF) - lo) / span).coerceIn(0f, 1f)

            // Gentle S-curve for rich tonal separation
            r = sCurve(r, 0.22f)
            g = sCurve(g, 0.22f)
            b = sCurve(b, 0.22f)

            // Vibrance (boost muted colors more than already vivid colors)
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val sat = maxC - minC
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            val vBoost = 1f + (1f - sat) * 0.24f

            val rOut = ((lum + (r - lum) * vBoost).coerceIn(0f, 1f) * 255f).toInt()
            val gOut = ((lum + (g - lum) * vBoost).coerceIn(0f, 1f) * 255f).toInt()
            val bOut = ((lum + (b - lum) * vBoost).coerceIn(0f, 1f) * 255f).toInt()
            out[i] = a or (rOut shl 16) or (gOut shl 8) or bOut
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Low-light night rescue: smooth gamma shadow lift + subtle edge-preserving denoise.
     */
    private fun applyLowLightFix(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val smoothed = fastBoxBlur(pixels, w, h, radius = 1)
        val out = IntArray(w * h)

        for (i in pixels.indices) {
            val c = pixels[i]
            val s = smoothed[i]
            val a = c and 0xFF000000.toInt()

            val rRaw = (c ushr 16) and 0xFF
            val gRaw = (c ushr 8) and 0xFF
            val bRaw = c and 0xFF

            val rSm = (s ushr 16) and 0xFF
            val gSm = (s ushr 8) and 0xFF
            val bSm = s and 0xFF

            // Blend more smoothing in dark noisy regions, keep sharp edges crisp
            val diff = (abs(rRaw - rSm) + abs(gRaw - gSm) + abs(bRaw - bSm)) / 3f
            val luma = (0.299f * rRaw + 0.587f * gRaw + 0.114f * bRaw) / 255f
            val noiseWeight = ((1f - diff / 28f).coerceIn(0f, 1f)) * ((1f - luma * 0.7f).coerceIn(0.2f, 1f)) * 0.65f

            val rBlend = (rRaw * (1f - noiseWeight) + rSm * noiseWeight) / 255f
            val gBlend = (gRaw * (1f - noiseWeight) + gSm * noiseWeight) / 255f
            val bBlend = (bRaw * (1f - noiseWeight) + bSm * noiseWeight) / 255f

            // Adaptive shadow lift (gamma < 1 brings up dark detail cleanly)
            val rLift = rBlend.pow(0.76f)
            val gLift = gBlend.pow(0.76f)
            val bLift = bBlend.pow(0.76f)

            val rOut = (rLift.coerceIn(0f, 1f) * 255f).toInt()
            val gOut = (gLift.coerceIn(0f, 1f) * 255f).toInt()
            val bOut = (bLift.coerceIn(0f, 1f) * 255f).toInt()
            out[i] = a or (rOut shl 16) or (gOut shl 8) or bOut
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Golden-hour sky & ambient glow harmonizer.
     */
    private fun applySkyGlow(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        for (y in 0 until h) {
            val yNorm = y.toFloat() / h.coerceAtLeast(1)
            val topWeight = (1f - yNorm * 1.45f).coerceIn(0f, 1f)
            val rowOffset = y * w
            for (x in 0 until w) {
                val c = pixels[rowOffset + x]
                val a = c and 0xFF000000.toInt()
                val r = ((c ushr 16) and 0xFF) / 255f
                val g = ((c ushr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f

                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val brightSky = ((luma - 0.35f) / 0.65f).coerceIn(0f, 1f)
                val glow = topWeight * (0.35f + 0.65f * brightSky) * 0.42f

                val rOut = ((r + glow * 0.85f + 0.04f).coerceIn(0f, 1f) * 255f).toInt()
                val gOut = ((g + glow * 0.34f + 0.01f).coerceIn(0f, 1f) * 255f).toInt()
                val bOut = ((b - glow * 0.28f - 0.02f).coerceIn(0f, 1f) * 255f).toInt()
                out[rowOffset + x] = a or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Skin-aware portrait retouch: softens flat warm skin tones while preserving crisp eye/hair edges.
     */
    private fun applyPortraitRetouch(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val soft = fastBoxBlur(pixels, w, h, radius = 2)
        val out = IntArray(w * h)

        for (i in pixels.indices) {
            val c = pixels[i]
            val s = soft[i]
            val a = c and 0xFF000000.toInt()
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF

            val rS = (s ushr 16) and 0xFF
            val gS = (s ushr 8) and 0xFF
            val bS = s and 0xFF

            val edge = (abs(r - rS) + abs(g - gS) + abs(b - bS)) / 3f
            val isSkin = r > 80 && g > 40 && b > 20 && r > g && r > b && (r - min(g, b)) > 15

            val rOut: Int
            val gOut: Int
            val bOut: Int
            if (isSkin && edge < 18f) {
                val t = ((1f - edge / 18f) * 0.55f).coerceIn(0f, 0.55f)
                rOut = ((r * (1f - t) + rS * t) * 1.03f).toInt().coerceIn(0, 255)
                gOut = ((g * (1f - t) + gS * t) * 1.02f).toInt().coerceIn(0, 255)
                bOut = (b * (1f - t) + bS * t).toInt().coerceIn(0, 255)
            } else {
                // Crisp subtle clarity on non-skin edges (eyes, hair, jewelry)
                rOut = (r + (r - rS) * 0.45f).toInt().coerceIn(0, 255)
                gOut = (g + (g - gS) * 0.45f).toInt().coerceIn(0, 255)
                bOut = (b + (b - bS) * 0.45f).toInt().coerceIn(0, 255)
            }
            out[i] = a or (rOut shl 16) or (gOut shl 8) or bOut
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Cinematic studio relight: sculpted warm golden directional key light + rich cool shadow falloff.
     */
    private fun applyRelight(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)

        val keyX = w * 0.78f
        val keyY = h * 0.25f
        val radius = max(w, h) * 0.92f

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val dist = hypot(x - keyX, y - keyY) / radius
                val light = (1f - dist).coerceIn(0f, 1f)
                val shade = (dist - 0.55f).coerceIn(0f, 0.5f) * 0.65f

                val c = pixels[rowOffset + x]
                val a = c and 0xFF000000.toInt()
                val r = ((c ushr 16) and 0xFF) / 255f
                val g = ((c ushr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f

                val rOut = ((r * (1f + light * 0.26f - shade) + light * 0.06f).coerceIn(0f, 1f) * 255f).toInt()
                val gOut = ((g * (1f + light * 0.16f - shade) + light * 0.02f).coerceIn(0f, 1f) * 255f).toInt()
                val bOut = ((b * (1f + light * 0.04f - shade * 0.75f) + shade * 0.03f).coerceIn(0f, 1f) * 255f).toInt()
                out[rowOffset + x] = a or (rOut shl 16) or (gOut shl 8) or bOut
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun sCurve(x: Float, amount: Float): Float {
        val centered = x - 0.5f
        val curved = 0.5f + centered + amount * centered * (1f - 4f * centered * centered)
        return curved.coerceIn(0f, 1f)
    }

    private fun colorDist(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float {
        val dr = r1 - r2
        val dg = g1 - g2
        val db = b1 - b2
        return sqrt(dr * dr * 0.30f + dg * dg * 0.59f + db * db * 0.11f) * 1.73f
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(0.001f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun featherMask(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val out = FloatArray(w * h)
        val k = radius * 2 + 1
        // Horizontal pass
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (i in -radius..radius) {
                sum += src[row + i.coerceIn(0, w - 1)]
            }
            for (x in 0 until w) {
                tmp[row + x] = sum / k
                val removeX = (x - radius).coerceIn(0, w - 1)
                val addX = (x + radius + 1).coerceIn(0, w - 1)
                sum += src[row + addX] - src[row + removeX]
            }
        }
        // Vertical pass
        for (x in 0 until w) {
            var sum = 0f
            for (i in -radius..radius) {
                sum += tmp[i.coerceIn(0, h - 1) * w + x]
            }
            for (y in 0 until h) {
                out[y * w + x] = sum / k
                val removeY = (y - radius).coerceIn(0, h - 1)
                val addY = (y + radius + 1).coerceIn(0, h - 1)
                sum += tmp[addY * w + x] - tmp[removeY * w + x]
            }
        }
        return out
    }

    private fun fastBoxBlur(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        if (radius <= 0 || w < 2 || h < 2) return src.copyOf()
        val tmp = IntArray(w * h)
        val out = IntArray(w * h)
        val div = radius * 2 + 1

        // Horizontal sliding window
        for (y in 0 until h) {
            val row = y * w
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -radius..radius) {
                val c = src[row + i.coerceIn(0, w - 1)]
                sr += (c ushr 16) and 0xFF
                sg += (c ushr 8) and 0xFF
                sb += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = 0xFF000000.toInt() or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val cRem = src[row + (x - radius).coerceIn(0, w - 1)]
                val cAdd = src[row + (x + radius + 1).coerceIn(0, w - 1)]
                sr += ((cAdd ushr 16) and 0xFF) - ((cRem ushr 16) and 0xFF)
                sg += ((cAdd ushr 8) and 0xFF) - ((cRem ushr 8) and 0xFF)
                sb += (cAdd and 0xFF) - (cRem and 0xFF)
            }
        }
        // Vertical sliding window
        for (x in 0 until w) {
            var sr = 0
            var sg = 0
            var sb = 0
            for (i in -radius..radius) {
                val c = tmp[i.coerceIn(0, h - 1) * w + x]
                sr += (c ushr 16) and 0xFF
                sg += (c ushr 8) and 0xFF
                sb += c and 0xFF
            }
            for (y in 0 until h) {
                out[y * w + x] = 0xFF000000.toInt() or ((sr / div) shl 16) or ((sg / div) shl 8) or (sb / div)
                val cRem = tmp[(y - radius).coerceIn(0, h - 1) * w + x]
                val cAdd = tmp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
                sr += ((cAdd ushr 16) and 0xFF) - ((cRem ushr 16) and 0xFF)
                sg += ((cAdd ushr 8) and 0xFF) - ((cRem ushr 8) and 0xFF)
                sb += (cAdd and 0xFF) - (cRem and 0xFF)
            }
        }
        return out
    }
}
