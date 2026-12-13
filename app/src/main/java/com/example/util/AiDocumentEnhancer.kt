package com.example.util

import android.graphics.Bitmap
import com.example.data.model.ScanFilter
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiEnhancementPlan(
    val documentType: String = "DOCUMENT",
    val recommendedFilter: ScanFilter = ScanFilter.MAGIC_SCAN,
    val exposureAdjust: Float = 8f,
    val contrastBoost: Float = 1.25f,
    val saturationScale: Float = 1.05f,
    val shadowRemovalStrength: Float = 0.55f,
    val whiteBalanceLift: Float = 0.6f,
    val sharpenStrength: Float = 0.45f,
    val qualityScoreBefore: Int = 65,
    val qualityScoreAfter: Int = 92,
    val suggestedTitle: String = "",
    val summary: String = "AI enhanced lighting, paper whiteness, and text clarity."
)

sealed interface AiEnhancementUiState {
    data object Idle : AiEnhancementUiState
    data object Analyzing : AiEnhancementUiState
    data class Applied(val plan: AiEnhancementPlan) : AiEnhancementUiState
    data class Error(val message: String) : AiEnhancementUiState
}

object AiDocumentEnhancer {
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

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
        "deadline exceeded"
    )

    private val enhancementSchema = Schema.obj(
        properties = mapOf(
            "documentType" to Schema.enumeration(
                values = listOf("DOCUMENT", "RECEIPT", "ID_CARD", "BOOK_PAGE", "HANDWRITING", "PHOTO"),
                description = "Detected category of the scanned page"
            ),
            "recommendedFilter" to Schema.enumeration(
                values = listOf("MAGIC_SCAN", "BW_DOC", "GRAYSCALE", "WARM_PAPER", "ORIGINAL"),
                description = "Best base scan mode for this image"
            ),
            "exposureAdjust" to Schema.double(
                description = "Brightness offset from -25.0 (darker) to 40.0 (brighter)"
            ),
            "contrastBoost" to Schema.double(
                description = "Contrast multiplier from 0.95 to 1.75"
            ),
            "saturationScale" to Schema.double(
                description = "Color saturation from 0.0 (monochrome) to 1.3 (vivid colors/stamps)"
            ),
            "shadowRemovalStrength" to Schema.double(
                description = "Uneven lighting and desk shadow removal strength from 0.0 to 1.0"
            ),
            "whiteBalanceLift" to Schema.double(
                description = "Yellow/blue paper cast neutralization strength from 0.0 to 1.0"
            ),
            "sharpenStrength" to Schema.double(
                description = "Text edge sharpening strength from 0.0 to 1.0"
            ),
            "qualityScoreBefore" to Schema.integer(
                description = "Estimated readability and lighting quality score before enhancement (0-100)"
            ),
            "qualityScoreAfter" to Schema.integer(
                description = "Expected readability and lighting quality score after applying these adjustments (0-100)"
            ),
            "suggestedTitle" to Schema.string(
                description = "Short 2 to 5 word title based on visible document header, or empty string if unclear"
            ),
            "summary" to Schema.string(
                description = "Concise one-sentence explanation of the lighting, tint, or clarity improvements applied"
            )
        ),
        optionalProperties = listOf("suggestedTitle")
    )

    private val systemPrompt = content {
        text(
            "You are an expert optical document scanner vision engineer. " +
                "Inspect the scanned image for shadows, dim lighting, yellow/warm paper cast, faded ink, " +
                "skewed exposure, color stamps/photos (like ID cards), or faint handwriting. " +
                "Return exact numeric image-enhancement parameters so the page looks like a crisp, " +
                "clean, high-definition flatbed scan. For ID cards or color photos, preserve color " +
                "(saturationScale >= 0.95, lower shadowRemovalStrength <= 0.35). For dark or shadowed text " +
                "documents/receipts, boost shadowRemovalStrength (0.55..0.9), whiteBalanceLift (0.55..0.9), " +
                "and sharpenStrength (0.45..0.85)."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = enhancementSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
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
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (_: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeDocumentForEnhancement(sourceBitmap: Bitmap): Result<AiEnhancementPlan> {
        return try {
            val preview = withContext(Dispatchers.Default) {
                downscaleForVision(sourceBitmap, maxSide = 1024)
            }
            try {
                val prompt = content {
                    image(preview)
                    text(
                        "Analyze this scanned page and return optimal auto-enhancement parameters " +
                            "to maximize readability, clean up shadows/tint, and preserve true ink & color details."
                    )
                }

                val jsonString = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                }

                if (jsonString.isBlank()) {
                    return Result.failure(IllegalStateException("AI returned an empty enhancement response."))
                }

                val json = JSONObject(jsonString)
                val filterName = json.optString("recommendedFilter", "MAGIC_SCAN")
                val filter = runCatching { ScanFilter.valueOf(filterName) }.getOrDefault(ScanFilter.MAGIC_SCAN)

                val plan = AiEnhancementPlan(
                    documentType = json.optString("documentType", "DOCUMENT"),
                    recommendedFilter = filter,
                    exposureAdjust = json.optDouble("exposureAdjust", 8.0).toFloat().coerceIn(-25f, 40f),
                    contrastBoost = json.optDouble("contrastBoost", 1.25).toFloat().coerceIn(0.95f, 1.75f),
                    saturationScale = json.optDouble("saturationScale", 1.05).toFloat().coerceIn(0f, 1.35f),
                    shadowRemovalStrength = json.optDouble("shadowRemovalStrength", 0.55).toFloat().coerceIn(0f, 1f),
                    whiteBalanceLift = json.optDouble("whiteBalanceLift", 0.6).toFloat().coerceIn(0f, 1f),
                    sharpenStrength = json.optDouble("sharpenStrength", 0.45).toFloat().coerceIn(0f, 1f),
                    qualityScoreBefore = json.optInt("qualityScoreBefore", 64).coerceIn(10, 99),
                    qualityScoreAfter = json.optInt("qualityScoreAfter", 93).coerceIn(50, 100),
                    suggestedTitle = json.optString("suggestedTitle", "").trim().take(48),
                    summary = json.optString("summary", "AI balanced lighting, removed shadow cast, and sharpened text.")
                        .trim()
                        .ifBlank { "AI balanced lighting, removed shadow cast, and sharpened text." }
                )
                Result.success(plan)
            } finally {
                if (preview !== sourceBitmap) {
                    runCatching { preview.recycle() }
                }
            }
        } catch (_: TimeoutCancellationException) {
            Result.failure(Exception("AI enhancement timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "AI auto enhancement failed."))
        }
    }

    private fun downscaleForVision(src: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxSide) return src
        val scale = maxSide.toFloat() / largest.toFloat()
        val w = (src.width * scale).toInt().coerceAtLeast(1)
        val h = (src.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
