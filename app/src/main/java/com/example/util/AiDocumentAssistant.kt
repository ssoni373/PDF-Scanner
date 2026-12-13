package com.example.util

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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

/**
 * Premium AI Document Assistant powered by Firebase AI Logic (Gemini).
 * Supports AI Draft Writing (for Make New PDF), AI Document Summarization, and AI Translation
 * across all 22 Indian scheduled languages and global languages.
 */
object AiDocumentAssistant {

    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val m = e.message.orEmpty().lowercase()
            if ("app check" in m || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(m)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(m) || TRANSIENT_PHRASES.any { it in m }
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
            if (!isTransient(e)) throw e
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun draftDocumentWithAi(
        userPrompt: String,
        templateLabel: String
    ): Result<String> {
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a topic or request for the AI draft."))
        }
        return try {
            val prompt = content {
                text(
                    "Write a clean, ready-to-print $templateLabel document body for a PDF based on this request:\n" +
                        "\"$cleanPrompt\"\n\n" +
                        "Rules:\n" +
                        "- Output plain formatted text with clear headings and line breaks (no Markdown asterisks or code fences).\n" +
                        "- Match the language requested by the user (e.g., Hindi, English, Hinglish, or regional Indian language).\n" +
                        "- Keep it practical, professional, and ready to export as an A4 PDF."
                )
            }
            val output = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            if (output.isBlank()) {
                Result.failure(IllegalStateException("AI returned an empty draft. Please try again."))
            } else {
                Result.success(output)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: TimeoutCancellationException) {
            Result.failure(Exception("AI draft timed out. Please check your connection and try again."))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "AI draft failed. Please try again."))
        }
    }

    suspend fun summarizeDocument(
        pageBitmap: Bitmap?,
        extractedText: String,
        title: String
    ): Result<String> {
        return try {
            val preview = pageBitmap?.let { bmp ->
                withContext(Dispatchers.Default) { downscale(bmp, 1280) }
            }
            try {
                val prompt = content {
                    if (preview != null) image(preview)
                    val textContext = extractedText.trim().take(8000)
                    text(
                        "Summarize this document (\"$title\") concisely in plain text:\n" +
                            "1. Overview (1–2 sentences)\n" +
                            "2. Key Details (dates, amounts, names, GSTIN/IDs if present)\n" +
                            "3. Action Items or Takeaways (3–5 short bullets)\n" +
                            "Do not use Markdown bold asterisks.\n" +
                            if (textContext.isNotEmpty()) "\nExtracted text:\n$textContext" else ""
                    )
                }
                val output = runWithFallback { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString().trim()
                }
                if (output.isBlank()) {
                    Result.failure(IllegalStateException("Could not summarize this document."))
                } else {
                    Result.success(output)
                }
            } finally {
                if (preview != null && preview !== pageBitmap) {
                    preview.recycle()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: TimeoutCancellationException) {
            Result.failure(Exception("AI summary timed out. Please try again."))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "AI summary failed."))
        }
    }

    suspend fun translateDocument(
        pageBitmap: Bitmap?,
        extractedText: String,
        targetLanguage: OcrLanguage
    ): Result<String> {
        return try {
            val preview = pageBitmap?.let { bmp ->
                withContext(Dispatchers.Default) { downscale(bmp, 1280) }
            }
            try {
                val prompt = content {
                    if (preview != null) image(preview)
                    val textContext = extractedText.trim().take(8000)
                    text(
                        "Translate the content of this document accurately into ${targetLanguage.label} (${targetLanguage.promptHint}). " +
                            "Preserve headings, numbers, dates, and layout as clean plain text (no Markdown fences or commentary)." +
                            if (textContext.isNotEmpty()) "\n\nSource text:\n$textContext" else ""
                    )
                }
                val output = runWithFallback { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        chunk.text?.let { sb.append(it) }
                    }
                    sb.toString().trim()
                }
                if (output.isBlank()) {
                    Result.failure(IllegalStateException("Translation returned empty output."))
                } else {
                    Result.success(output)
                }
            } finally {
                if (preview != null && preview !== pageBitmap) {
                    preview.recycle()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: TimeoutCancellationException) {
            Result.failure(Exception("AI translation timed out. Please try again."))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "AI translation failed."))
        }
    }

    private fun downscale(source: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(source.width, source.height)
        if (maxSide <= maxDim) return source
        val scale = maxDim.toFloat() / maxSide.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
