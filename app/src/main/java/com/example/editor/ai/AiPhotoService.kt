package com.example.editor.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.editor.model.Adjustments
import com.example.editor.model.AiAutoGradeRecipe
import com.example.editor.model.AiMagicAction
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlin.math.max
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiPhotoService"
private const val PRIMARY_TEXT_TIMEOUT_MS = 25_000L
private const val FALLBACK_TEXT_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiRecipeResult {
    data class Success(
        val recipe: AiAutoGradeRecipe,
        val recommendedAction: AiMagicAction? = null,
    ) : AiRecipeResult

    data class Error(val message: String) : AiRecipeResult
}

/**
 * 100% free-tier Gemini Vision colorist & prompt-to-edit planner.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) — neither model requires Blaze billing.
 */
class AiPhotoService {

    private val autoGradeSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "lookTitle" to Schema.string(description = "Short 2-4 word editorial name for the edit"),
                "critique" to Schema.string(description = "One concise sentence describing the applied look or lighting tip"),
                "recommendedTool" to Schema.enumeration(
                    values = listOf(
                        "NONE",
                        "UNBLUR",
                        "REMOVE_BG",
                        "REMOVE_REFLECTION",
                        "MAGIC_ENHANCE",
                        "LOW_LIGHT",
                        "SKY_GLOW",
                        "PORTRAIT_RETOUCH",
                        "RELIGHT",
                    ),
                    description = "Optional on-device tool to chain with the color grade, or NONE",
                ),
                "exposure" to Schema.integer(description = "Recommended exposure adjustment from -100 to 100"),
                "contrast" to Schema.integer(description = "Recommended contrast adjustment from -100 to 100"),
                "brightness" to Schema.integer(description = "Recommended brightness adjustment from -100 to 100"),
                "saturation" to Schema.integer(description = "Recommended saturation adjustment from -100 to 100"),
                "warmth" to Schema.integer(description = "Recommended warmth adjustment from -100 to 100"),
                "tint" to Schema.integer(description = "Recommended tint adjustment from -100 to 100"),
                "fade" to Schema.integer(description = "Recommended matte fade from 0 to 100"),
                "vignette" to Schema.integer(description = "Recommended vignette strength from 0 to 100"),
                "grain" to Schema.integer(description = "Recommended film grain from 0 to 100"),
                "sharpen" to Schema.integer(description = "Recommended sharpen amount from 0 to 100"),
            ),
        )
    }

    private fun createRecipeModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = autoGradeSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryRecipeModel: GenerativeModel by lazy {
        createRecipeModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackRecipeModel: GenerativeModel by lazy {
        createRecipeModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    suspend fun analyzeAndSuggestGrade(source: Bitmap): AiRecipeResult =
        runRecipePrompt(
            source = source,
            instruction = "Analyze this photograph as a professional colorist. " +
                "Suggest an editorial color grading look name, a concise 1-sentence lighting/composition critique, " +
                "an optional on-device tool (choose NONE unless clearly needed), and balanced slider values.",
        )

    suspend fun buildRecipeFromPrompt(source: Bitmap, userPrompt: String): AiRecipeResult {
        val cleaned = userPrompt.trim()
        if (cleaned.isEmpty()) {
            return AiRecipeResult.Error("Enter an editing instruction first.")
        }
        return runRecipePrompt(
            source = source,
            instruction = "You are ChromaLab's expert photo editor. The user asked: \"$cleaned\". " +
                "Translate their request into the best combination of an optional on-device tool " +
                "(UNBLUR, REMOVE_BG, REMOVE_REFLECTION, MAGIC_ENHANCE, LOW_LIGHT, SKY_GLOW, PORTRAIT_RETOUCH, RELIGHT, or NONE) " +
                "and precise color-grading sliders. Provide a short look title and a 1-sentence explanation.",
        )
    }

    private suspend fun runRecipePrompt(
        source: Bitmap,
        instruction: String,
    ): AiRecipeResult = withContext(Dispatchers.Default) {
        val prepared = scaleForAi(source, 768)
        try {
            val prompt = content {
                image(prepared)
                text(instruction)
            }
            val jsonString = runWithFallback(primaryRecipeModel, fallbackRecipeModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return@withContext AiRecipeResult.Error("AI returned an empty response.")
            }
            val obj = JSONObject(jsonString)
            val toolName = obj.optString("recommendedTool", "NONE")
            val recommendedAction = AiMagicAction.entries.firstOrNull { it.name == toolName }
            val recipe = AiAutoGradeRecipe(
                lookTitle = obj.optString("lookTitle", "Studio Balance").ifBlank { "Studio Balance" },
                critique = obj.optString("critique", "Balanced highlights and richer contrast elevate this shot."),
                adjustments = Adjustments(
                    exposure = obj.optDouble("exposure", 0.0).toFloat().coerceIn(-100f, 100f),
                    contrast = obj.optDouble("contrast", 0.0).toFloat().coerceIn(-100f, 100f),
                    brightness = obj.optDouble("brightness", 0.0).toFloat().coerceIn(-100f, 100f),
                    saturation = obj.optDouble("saturation", 0.0).toFloat().coerceIn(-100f, 100f),
                    warmth = obj.optDouble("warmth", 0.0).toFloat().coerceIn(-100f, 100f),
                    tint = obj.optDouble("tint", 0.0).toFloat().coerceIn(-100f, 100f),
                    fade = obj.optDouble("fade", 0.0).toFloat().coerceIn(0f, 100f),
                    vignette = obj.optDouble("vignette", 0.0).toFloat().coerceIn(0f, 100f),
                    grain = obj.optDouble("grain", 0.0).toFloat().coerceIn(0f, 100f),
                    sharpen = obj.optDouble("sharpen", 0.0).toFloat().coerceIn(0f, 100f),
                ),
            )
            AiRecipeResult.Success(recipe, recommendedAction)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI analysis timed out after fallback", e)
            AiRecipeResult.Error("AI request timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI analysis failed", e)
            AiRecipeResult.Error(friendlyErrorMessage(e))
        } finally {
            if (prepared != source && !prepared.isRecycled) {
                prepared.recycle()
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TEXT_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TEXT_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TEXT_TIMEOUT_MS) { block(fallback) }
    }

    private fun scaleForAi(source: Bitmap, maxDim: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxDim) return source
        val scale = maxDim.toFloat() / largest
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun friendlyErrorMessage(e: Exception): String {
        val raw = e.localizedMessage.orEmpty()
        return when {
            "app check" in raw.lowercase() || "403" in raw ->
                "App Check verification failed. Please retry from the launched app preview."
            "quota" in raw.lowercase() || "429" in raw ->
                "Free-tier rate limit reached. Please wait a moment and try again."
            raw.isNotBlank() -> raw
            else -> "AI request failed. Please try again."
        }
    }
}
