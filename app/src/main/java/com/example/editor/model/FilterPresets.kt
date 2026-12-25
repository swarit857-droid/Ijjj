package com.example.editor.model

data class FilterPreset(
    val id: String,
    val name: String,
    val adjustments: Adjustments = Adjustments(),
    val matrixTint: FloatArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is FilterPreset) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

object FilterPresets {
    val all: List<FilterPreset> = listOf(
        FilterPreset(
            id = "original",
            name = "Original",
        ),
        FilterPreset(
            id = "film_gold",
            name = "Film Gold",
            adjustments = Adjustments(
                exposure = 8f,
                contrast = 14f,
                warmth = 24f,
                saturation = 12f,
                fade = 14f,
                grain = 18f,
            ),
            matrixTint = floatArrayOf(
                1.05f, 0.04f, 0.00f, 0f, 4f,
                0.00f, 1.00f, 0.02f, 0f, 1f,
                -0.02f, 0.00f, 0.88f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
        FilterPreset(
            id = "golden_cinema",
            name = "Cinema",
            adjustments = Adjustments(
                exposure = 4f,
                contrast = 24f,
                warmth = 20f,
                tint = 4f,
                saturation = 10f,
                fade = 16f,
                vignette = 28f,
                grain = 20f,
            ),
            matrixTint = floatArrayOf(
                1.08f, 0.02f, -0.04f, 0f, 6f,
                0.00f, 1.01f, 0.01f, 0f, 2f,
                -0.04f, 0.04f, 0.96f, 0f, 4f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
        FilterPreset(
            id = "kodak_teal",
            name = "Cine Teal",
            adjustments = Adjustments(
                contrast = 22f,
                saturation = 8f,
                warmth = -10f,
                tint = -6f,
                vignette = 24f,
            ),
            matrixTint = floatArrayOf(
                1.04f, 0.00f, -0.06f, 0f, 2f,
                0.00f, 1.03f, 0.04f, 0f, 2f,
                -0.04f, 0.08f, 1.08f, 0f, 6f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
        FilterPreset(
            id = "tokyo_chrome",
            name = "Chrome",
            adjustments = Adjustments(
                exposure = -4f,
                contrast = 28f,
                saturation = 22f,
                warmth = -14f,
                tint = 10f,
                sharpen = 22f,
                vignette = 20f,
            ),
            matrixTint = floatArrayOf(
                1.02f, 0.00f, 0.04f, 0f, 0f,
                -0.02f, 1.02f, 0.03f, 0f, 0f,
                0.02f, 0.04f, 1.10f, 0f, 4f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
        FilterPreset(
            id = "mono_noir",
            name = "Noir B&W",
            adjustments = Adjustments(
                contrast = 38f,
                saturation = -100f,
                vignette = 32f,
                grain = 26f,
                sharpen = 18f,
            ),
        ),
        FilterPreset(
            id = "silver_mist",
            name = "Silver",
            adjustments = Adjustments(
                exposure = 10f,
                contrast = 8f,
                saturation = -100f,
                fade = 28f,
                grain = 12f,
            ),
        ),
        FilterPreset(
            id = "matte_sage",
            name = "Sage",
            adjustments = Adjustments(
                exposure = 4f,
                contrast = -8f,
                saturation = -20f,
                warmth = -6f,
                tint = -14f,
                fade = 24f,
            ),
            matrixTint = floatArrayOf(
                0.95f, 0.03f, 0.02f, 0f, 4f,
                0.01f, 1.03f, 0.01f, 0f, 4f,
                0.00f, 0.04f, 0.94f, 0f, 2f,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
        FilterPreset(
            id = "amber_hour",
            name = "Amber",
            adjustments = Adjustments(
                exposure = 6f,
                contrast = 18f,
                brightness = 4f,
                warmth = 38f,
                tint = 8f,
                saturation = 18f,
                vignette = 18f,
            ),
        ),
        FilterPreset(
            id = "velvet_dusk",
            name = "Dusk",
            adjustments = Adjustments(
                exposure = -6f,
                contrast = 20f,
                saturation = 10f,
                warmth = -18f,
                tint = 22f,
                fade = 12f,
                vignette = 30f,
            ),
        ),
        FilterPreset(
            id = "crisp_air",
            name = "Crisp",
            adjustments = Adjustments(
                exposure = 12f,
                contrast = 16f,
                saturation = 14f,
                warmth = -8f,
                sharpen = 30f,
            ),
        ),
        FilterPreset(
            id = "polaroid",
            name = "Instant",
            adjustments = Adjustments(
                exposure = 8f,
                contrast = -6f,
                warmth = 16f,
                tint = 6f,
                saturation = -12f,
                fade = 34f,
                vignette = 22f,
                grain = 22f,
            ),
        ),
    )

    fun byId(id: String): FilterPreset = all.firstOrNull { it.id == id } ?: all.first()
}
