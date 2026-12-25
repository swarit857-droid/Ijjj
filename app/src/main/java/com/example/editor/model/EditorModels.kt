package com.example.editor.model

import androidx.annotation.DrawableRes
import com.example.R

enum class EditorTool {
    AI,
    PRESETS,
    ADJUST,
    CROP,
    DRAW,
    TEXT,
}

enum class AiMagicAction(
    val title: String,
    val subtitle: String,
    val chipLabel: String,
) {
    UNBLUR("Unblur", "Sharpen & clarify", "Unblur"),
    REMOVE_BG("Remove BG", "Clean cutout", "Remove BG"),
    REMOVE_REFLECTION("No Glare", "Remove reflection", "No Glare"),
    MAGIC_ENHANCE("Enhance", "Studio auto-grade", "Enhance"),
    LOW_LIGHT("Night Fix", "Denoise & lift", "Night Fix"),
    SKY_GLOW("Sky Glow", "Golden sunset", "Sky Glow"),
    PORTRAIT_RETOUCH("Retouch", "Natural portrait", "Retouch"),
    RELIGHT("Relight", "Cinematic rim light", "Relight"),
}

enum class BgBackdropStyle(val label: String) {
    STUDIO_DARK("Studio Dark"),
    PURE_WHITE("White"),
    WARM_CREAM("Cream"),
    SOFT_BOKEH("Soft Blur"),
}

data class AiAutoGradeRecipe(
    val lookTitle: String,
    val critique: String,
    val adjustments: Adjustments,
)

enum class AdjustParam(
    val label: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float = 0f,
    val unit: String = "",
) {
    EXPOSURE("Exposure", -100f, 100f, 0f),
    CONTRAST("Contrast", -100f, 100f, 0f),
    BRIGHTNESS("Brightness", -100f, 100f, 0f),
    SATURATION("Saturation", -100f, 100f, 0f),
    WARMTH("Warmth", -100f, 100f, 0f),
    TINT("Tint", -100f, 100f, 0f),
    FADE("Fade", 0f, 100f, 0f),
    VIGNETTE("Vignette", 0f, 100f, 0f),
    GRAIN("Grain", 0f, 100f, 0f),
    SHARPEN("Sharpen", 0f, 100f, 0f),
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    PORTRAIT_3_4("3:4", 3f / 4f),
    LANDSCAPE_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f),
    STORY_9_16("9:16", 9f / 16f),
}

enum class TextOverlayStyle(val label: String) {
    MINIMAL("Minimal"),
    EDITORIAL("Editorial"),
    BADGE("Badge"),
    NEON("Neon"),
    OUTLINE("Outline"),
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class DrawStroke(
    val id: Long,
    val points: List<NormalizedPoint>,
    val colorArgb: Long,
    val widthFraction: Float,
)

data class TextOverlay(
    val id: Long,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val style: TextOverlayStyle = TextOverlayStyle.MINIMAL,
)

data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)
    val isFull: Boolean
        get() = left <= 0.002f && top <= 0.002f && right >= 0.998f && bottom >= 0.998f
}

data class Adjustments(
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val brightness: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val sharpen: Float = 0f,
) {
    fun valueOf(param: AdjustParam): Float = when (param) {
        AdjustParam.EXPOSURE -> exposure
        AdjustParam.CONTRAST -> contrast
        AdjustParam.BRIGHTNESS -> brightness
        AdjustParam.SATURATION -> saturation
        AdjustParam.WARMTH -> warmth
        AdjustParam.TINT -> tint
        AdjustParam.FADE -> fade
        AdjustParam.VIGNETTE -> vignette
        AdjustParam.GRAIN -> grain
        AdjustParam.SHARPEN -> sharpen
    }

    fun withValue(param: AdjustParam, value: Float): Adjustments {
        val clamped = value.coerceIn(param.min, param.max)
        return when (param) {
            AdjustParam.EXPOSURE -> copy(exposure = clamped)
            AdjustParam.CONTRAST -> copy(contrast = clamped)
            AdjustParam.BRIGHTNESS -> copy(brightness = clamped)
            AdjustParam.SATURATION -> copy(saturation = clamped)
            AdjustParam.WARMTH -> copy(warmth = clamped)
            AdjustParam.TINT -> copy(tint = clamped)
            AdjustParam.FADE -> copy(fade = clamped)
            AdjustParam.VIGNETTE -> copy(vignette = clamped)
            AdjustParam.GRAIN -> copy(grain = clamped)
            AdjustParam.SHARPEN -> copy(sharpen = clamped)
        }
    }

    fun isModified(param: AdjustParam): Boolean = kotlin.math.abs(valueOf(param)) > 0.5f

    val isDefault: Boolean
        get() = AdjustParam.entries.none { isModified(it) }
}

data class EditState(
    val presetId: String = "original",
    val presetIntensity: Float = 1f,
    val adjustments: Adjustments = Adjustments(),
    val rotationDegrees: Int = 0,
    val straightenDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: CropRect = CropRect(),
    val strokes: List<DrawStroke> = emptyList(),
    val textOverlays: List<TextOverlay> = emptyList(),
) {
    val isClean: Boolean
        get() = presetId == "original" &&
            adjustments.isDefault &&
            rotationDegrees == 0 &&
            kotlin.math.abs(straightenDegrees) < 0.1f &&
            !flipHorizontal &&
            !flipVertical &&
            cropRect.isFull &&
            strokes.isEmpty() &&
            textOverlays.isEmpty()
}

data class SamplePhoto(
    val id: String,
    val titleRes: Int,
    val metaRes: Int,
    @DrawableRes val drawableRes: Int,
    val aspectRatio: Float,
)

val SamplePhotos = listOf(
    SamplePhoto(
        id = "coastal",
        titleRes = R.string.sample_coastal_title,
        metaRes = R.string.sample_coastal_meta,
        drawableRes = R.drawable.img_sample_coastal,
        aspectRatio = 4f / 3f,
    ),
    SamplePhoto(
        id = "portrait",
        titleRes = R.string.sample_portrait_title,
        metaRes = R.string.sample_portrait_meta,
        drawableRes = R.drawable.img_sample_portrait,
        aspectRatio = 3f / 4f,
    ),
    SamplePhoto(
        id = "neon",
        titleRes = R.string.sample_neon_title,
        metaRes = R.string.sample_neon_meta,
        drawableRes = R.drawable.img_sample_neon_street,
        aspectRatio = 4f / 3f,
    ),
)

sealed interface PhotoSource {
    data class Sample(val sample: SamplePhoto) : PhotoSource
    data class Gallery(val uriString: String, val displayName: String) : PhotoSource
}

data class RecentEditRecord(
    val id: String,
    val sourceType: String,
    val sourceKey: String,
    val title: String,
    val updatedAtMillis: Long,
    val presetId: String,
    val editCount: Int,
    val savedStateJson: String,
)
