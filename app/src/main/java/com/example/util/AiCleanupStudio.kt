package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class AiCleanupTool(val label: String, val shortLabel: String, val subtitle: String) {
    SHADOW_GLARE(
        label = "Shadow & Glare",
        shortLabel = "De-Shadow",
        subtitle = "Remove uneven desk shadows and camera glare hotspots"
    ),
    CREASES_STAINS_BLEED(
        label = "Stain & Bleed-Through",
        shortLabel = "De-Stain",
        subtitle = "Clean paper creases, stains, and back-side bleed-through ink"
    ),
    FINGER_EDGES(
        label = "Remove Fingers",
        shortLabel = "No Fingers",
        subtitle = "Erase accidental fingers and dark borders on page margins"
    ),
    ERASE_HANDWRITING(
        label = "Erase Handwriting",
        shortLabel = "No Writing",
        subtitle = "Remove pen/pencil handwritten notes while keeping printed text"
    ),
    PORTRAIT_RESTORE(
        label = "Restore Old Photo",
        shortLabel = "Portrait AI",
        subtitle = "Revive blurry, faded, or yellowed portraits & vintage photos"
    )
}

enum class OcrLanguage(
    val label: String,
    val promptHint: String,
    val isIndian: Boolean = false
) {
    AUTO("Auto-Detect (Any Language)", "auto-detect the language(s) and script(s) present", isIndian = false),
    ENGLISH("English", "English", isIndian = false),

    // All 22 Scheduled Languages of India
    HINDI("हिन्दी (Hindi)", "Hindi (Devanagari script) and any mixed English text", isIndian = true),
    BENGALI("বাংলা (Bengali)", "Bengali (Bangla script) and any mixed English text", isIndian = true),
    TELUGU("తెలుగు (Telugu)", "Telugu (Telugu script) and any mixed English text", isIndian = true),
    MARATHI("मराठी (Marathi)", "Marathi (Devanagari script) and any mixed English text", isIndian = true),
    TAMIL("தமிழ் (Tamil)", "Tamil (Tamil script) and any mixed English text", isIndian = true),
    URDU("اردو (Urdu)", "Urdu (Nastaliq / Perso-Arabic script) and any mixed English text", isIndian = true),
    GUJARATI("ગુજરાતી (Gujarati)", "Gujarati (Gujarati script) and any mixed English text", isIndian = true),
    KANNADA("ಕನ್ನಡ (Kannada)", "Kannada (Kannada script) and any mixed English text", isIndian = true),
    ODIA("ଓଡ଼ିଆ (Odia)", "Odia (Odia script) and any mixed English text", isIndian = true),
    MALAYALAM("മലയാളം (Malayalam)", "Malayalam (Malayalam script) and any mixed English text", isIndian = true),
    PUNJABI("ਪੰਜਾਬੀ (Punjabi)", "Punjabi (Gurmukhi script) and any mixed English text", isIndian = true),
    ASSAMESE("অসমীয়া (Assamese)", "Assamese (Assamese script) and any mixed English text", isIndian = true),
    MAITHILI("मैथिली (Maithili)", "Maithili (Devanagari or Tirhuta script) and any mixed English text", isIndian = true),
    SANTALI("ᱥᱟᱱᱛᱟᱲᱤ (Santali)", "Santali (Ol Chiki or Devanagari script) and any mixed English text", isIndian = true),
    KASHMIRI("کٲشُر / कॉशुर (Kashmiri)", "Kashmiri (Perso-Arabic or Devanagari script) and any mixed English text", isIndian = true),
    NEPALI("नेपाली (Nepali)", "Nepali (Devanagari script) and any mixed English text", isIndian = true),
    SINDHI("سنڌي / सिंधी (Sindhi)", "Sindhi (Perso-Arabic or Devanagari script) and any mixed English text", isIndian = true),
    KONKANI("कोंकणी (Konkani)", "Konkani (Devanagari or Roman script) and any mixed English text", isIndian = true),
    DOGRI("डोगरी (Dogri)", "Dogri (Devanagari script) and any mixed English text", isIndian = true),
    MANIPURI("ꯃꯩꯇꯩꯂꯣꯟ (Manipuri / Meitei)", "Manipuri / Meitei (Meitei Mayek or Bengali script) and any mixed English text", isIndian = true),
    BODO("बड़ो (Bodo)", "Bodo (Devanagari script) and any mixed English text", isIndian = true),
    SANSKRIT("संस्कृतम् (Sanskrit)", "Sanskrit (Devanagari script)", isIndian = true),

    // International Languages
    SPANISH("Español (Spanish)", "Spanish", isIndian = false),
    FRENCH("Français (French)", "French", isIndian = false),
    GERMAN("Deutsch (German)", "German", isIndian = false),
    ARABIC("العربية (Arabic)", "Arabic", isIndian = false),
    CHINESE("中文 (Chinese)", "Simplified or Traditional Chinese", isIndian = false),
    JAPANESE("日本語 (Japanese)", "Japanese", isIndian = false)
}

data class AiCleanupRecipe(
    val tool: AiCleanupTool,
    val shadowFlatten: Float = 0.65f,
    val glareSuppress: Float = 0.45f,
    val stainThreshold: Float = 0.5f,
    val bleedCutoff: Float = 0.45f,
    val fingerMarginPct: Float = 0.14f,
    val handwritingTarget: String = "COLOR_AND_FAINT", // BLUE_INK, RED_INK, COLOR_AND_FAINT, PENCIL
    val fadeRecovery: Float = 0.7f,
    val sharpenAmount: Float = 0.65f,
    val warmthCorrection: Float = 0.55f,
    val summary: String = "AI cleanup complete."
)

object AiCleanupStudio {
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L

    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val cleanupSchema = Schema.obj(
        properties = mapOf(
            "shadowFlatten" to Schema.double(description = "0.0 to 1.0 local illumination flattening"),
            "glareSuppress" to Schema.double(description = "0.0 to 1.0 highlight glare recovery"),
            "stainThreshold" to Schema.double(description = "0.0 to 1.0 paper stain & crease suppression"),
            "bleedCutoff" to Schema.double(description = "0.0 to 1.0 bleed-through ghost ink suppression"),
            "fingerMarginPct" to Schema.double(description = "0.04 to 0.22 margin depth where fingers or dark edges appear"),
            "handwritingTarget" to Schema.enumeration(
                values = listOf("BLUE_INK", "RED_INK", "COLOR_AND_FAINT", "PENCIL"),
                description = "Primary ink type of handwritten notes to erase"
            ),
            "fadeRecovery" to Schema.double(description = "0.0 to 1.0 faded photo dynamic range & color recovery"),
            "sharpenAmount" to Schema.double(description = "0.0 to 1.0 detail/text sharpening strength"),
            "warmthCorrection" to Schema.double(description = "0.0 to 1.0 yellow/sepia tint neutralization"),
            "summary" to Schema.string(description = "Concise one-sentence summary of what was cleaned or restored")
        )
    )

    private fun cleanupConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = cleanupSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryCleanupModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = cleanupConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCleanupModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = cleanupConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun ocrConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryOcrModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = ocrConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackOcrModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = ocrConfig(ThinkingLevel.MINIMAL)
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
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (_: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransient(e)) throw e
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun runAiCleanup(
        source: Bitmap,
        tool: AiCleanupTool
    ): Result<Pair<Bitmap, AiCleanupRecipe>> {
        return try {
            val preview = withContext(Dispatchers.Default) { downscale(source, 1024) }
            val recipe = try {
                val instruction = when (tool) {
                    AiCleanupTool.SHADOW_GLARE ->
                        "Inspect this scan for uneven shadows and camera glare. Tune shadowFlatten, glareSuppress, and sharpenAmount."
                    AiCleanupTool.CREASES_STAINS_BLEED ->
                        "Inspect this document for fold creases, coffee/yellow stains, and reverse-side bleed-through text. Tune stainThreshold, bleedCutoff, and shadowFlatten."
                    AiCleanupTool.FINGER_EDGES ->
                        "Inspect page edges for accidental fingers, thumbs, or dark desk edges. Estimate fingerMarginPct (0.06 to 0.20) and shadowFlatten."
                    AiCleanupTool.ERASE_HANDWRITING ->
                        "Inspect this printed page for handwritten pen/pencil notes or colored markings. Identify handwritingTarget (BLUE_INK, RED_INK, COLOR_AND_FAINT, or PENCIL) and sharpenAmount."
                    AiCleanupTool.PORTRAIT_RESTORE ->
                        "Inspect this portrait or vintage photograph for blurriness, fading, low contrast, and sepia/yellow aging. Tune fadeRecovery, warmthCorrection, and sharpenAmount."
                }
                val prompt = content {
                    image(preview)
                    text(instruction)
                }
                val rawJson = runWithFallback(primaryCleanupModel, fallbackCleanupModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val t = chunk.text
                        if (!t.isNullOrEmpty()) sb.append(t)
                    }
                    sb.toString()
                }
                if (rawJson.isBlank()) error("AI returned an empty cleanup analysis.")
                val json = JSONObject(rawJson)
                AiCleanupRecipe(
                    tool = tool,
                    shadowFlatten = json.optDouble("shadowFlatten", 0.7).toFloat().coerceIn(0f, 1f),
                    glareSuppress = json.optDouble("glareSuppress", 0.5).toFloat().coerceIn(0f, 1f),
                    stainThreshold = json.optDouble("stainThreshold", 0.55).toFloat().coerceIn(0f, 1f),
                    bleedCutoff = json.optDouble("bleedCutoff", 0.5).toFloat().coerceIn(0f, 1f),
                    fingerMarginPct = json.optDouble("fingerMarginPct", 0.14).toFloat().coerceIn(0.05f, 0.22f),
                    handwritingTarget = json.optString("handwritingTarget", "COLOR_AND_FAINT"),
                    fadeRecovery = json.optDouble("fadeRecovery", 0.75).toFloat().coerceIn(0f, 1f),
                    sharpenAmount = json.optDouble("sharpenAmount", 0.65).toFloat().coerceIn(0f, 1f),
                    warmthCorrection = json.optDouble("warmthCorrection", 0.55).toFloat().coerceIn(0f, 1f),
                    summary = json.optString("summary", "${tool.label} applied.").ifBlank { "${tool.label} applied." }
                )
            } finally {
                if (preview !== source) runCatching { preview.recycle() }
            }

            val processed = withContext(Dispatchers.Default) {
                executeCleanupDsp(source, recipe)
            }
            Result.success(processed to recipe)
        } catch (_: TimeoutCancellationException) {
            Result.failure(Exception("AI cleanup timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "AI cleanup failed."))
        }
    }

    suspend fun extractMultiLanguageOcr(
        source: Bitmap,
        language: OcrLanguage
    ): Result<String> {
        return try {
            val preview = withContext(Dispatchers.Default) { downscale(source, 1600) }
            try {
                val prompt = content {
                    image(preview)
                    text(
                        "Extract ALL readable text from this scanned image accurately (${language.promptHint}). " +
                            "Preserve line breaks, tables, numbers, dates, and headings. " +
                            "Return ONLY the extracted text with no preamble or commentary."
                    )
                }
                val text = runWithFallback(primaryOcrModel, fallbackOcrModel) { model ->
                    val sb = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) sb.append(delta)
                    }
                    sb.toString().trim()
                }
                if (text.isBlank()) {
                    Result.failure(IllegalStateException("No readable text detected in the scan."))
                } else {
                    Result.success(text)
                }
            } finally {
                if (preview !== source) runCatching { preview.recycle() }
            }
        } catch (_: TimeoutCancellationException) {
            Result.failure(Exception("Multi-language OCR timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Multi-language OCR failed."))
        }
    }

    private fun executeCleanupDsp(source: Bitmap, recipe: AiCleanupRecipe): Bitmap {
        return when (recipe.tool) {
            AiCleanupTool.SHADOW_GLARE -> applyShadowAndGlareCleanup(source, recipe)
            AiCleanupTool.CREASES_STAINS_BLEED -> applyStainAndBleedCleanup(source, recipe)
            AiCleanupTool.FINGER_EDGES -> applyFingerEdgeCleanup(source, recipe)
            AiCleanupTool.ERASE_HANDWRITING -> applyHandwritingEraser(source, recipe)
            AiCleanupTool.PORTRAIT_RESTORE -> applyPortraitRestoration(source, recipe)
        }
    }

    private fun applyShadowAndGlareCleanup(source: Bitmap, recipe: AiCleanupRecipe): Bitmap {
        val basePlan = AiEnhancementPlan(
            shadowRemovalStrength = recipe.shadowFlatten.coerceAtLeast(0.65f),
            whiteBalanceLift = 0.72f,
            contrastBoost = 1.24f + recipe.glareSuppress * 0.22f,
            exposureAdjust = 6f - recipe.glareSuppress * 8f,
            saturationScale = 1.02f,
            sharpenStrength = recipe.sharpenAmount.coerceAtLeast(0.5f)
        )
        return ImageProcessor.applyAiEnhancementPlan(source, basePlan)
    }

    private fun applyStainAndBleedCleanup(source: Bitmap, recipe: AiCleanupRecipe): Bitmap {
        // First flatten background illumination, then softly snap near-background stains/bleed-through to crisp paper white
        val flat = ImageProcessor.applyAiEnhancementPlan(
            source,
            AiEnhancementPlan(
                shadowRemovalStrength = 0.85f,
                whiteBalanceLift = 0.85f,
                contrastBoost = 1.32f,
                exposureAdjust = 10f,
                saturationScale = 0.92f,
                sharpenStrength = 0.45f
            )
        )
        val w = flat.width
        val h = flat.height
        val px = IntArray(w * h)
        flat.getPixels(px, 0, w, 0, 0, w, h)

        val paperCutoff = (212 - (recipe.bleedCutoff * 34f) - (recipe.stainThreshold * 18f)).toInt().coerceIn(155, 220)
        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
            val chroma = max(r, max(g, b)) - min(r, min(g, b))
            // Faint ghost bleed-through or light yellow/brown stain -> clean white paper
            if (luma >= paperCutoff || (luma >= paperCutoff - 22 && chroma > 18 && r >= b)) {
                px[i] = Color.WHITE
            }
        }
        flat.setPixels(px, 0, w, 0, 0, w, h)
        return flat
    }

    private fun applyFingerEdgeCleanup(source: Bitmap, recipe: AiCleanupRecipe): Bitmap {
        val w = source.width
        val h = source.height
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)

        // Estimate clean center paper tone from central 40% area
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var count = 0L
        val y0 = (h * 0.30f).toInt()
        val y1 = (h * 0.70f).toInt()
        val x0 = (w * 0.30f).toInt()
        val x1 = (w * 0.70f).toInt()
        for (y in y0 until y1 step 6) {
            val row = y * w
            for (x in x0 until x1 step 6) {
                val c = px[row + x]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val luma = (r * 3 + g * 6 + b) / 10
                if (luma > 165) {
                    sumR += r
                    sumG += g
                    sumB += b
                    count++
                }
            }
        }
        val paperColor = if (count > 20) {
            Color.rgb((sumR / count).toInt(), (sumG / count).toInt(), (sumB / count).toInt())
        } else {
            Color.rgb(248, 248, 248)
        }

        val marginX = (w * recipe.fingerMarginPct).toInt().coerceIn(8, w / 4)
        val marginY = (h * (recipe.fingerMarginPct * 0.85f)).toInt().coerceIn(8, h / 4)

        for (y in 0 until h) {
            val row = y * w
            val inTopOrBottom = y < marginY || y >= h - marginY
            for (x in 0 until w) {
                val inLeftOrRight = x < marginX || x >= w - marginX
                if (!inTopOrBottom && !inLeftOrRight) continue
                val c = px[row + x]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
                // Detect skin tones (fingers/thumbs) or dark desk/thumb shadows near page border
                val isSkinTone = r > 85 && g > 40 && b > 25 &&
                    r > g && g >= b - 10 && (r - min(g, b)) > 16 && luma < 225
                val isBorderDark = (x < marginX / 2 || x >= w - marginX / 2 || y < marginY / 2 || y >= h - marginY / 2) && luma < 125
                if (isSkinTone || isBorderDark) {
                    px[row + x] = paperColor
                }
            }
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        val polished = ImageProcessor.applyAiEnhancementPlan(
            out,
            AiEnhancementPlan(
                shadowRemovalStrength = 0.55f,
                whiteBalanceLift = 0.65f,
                contrastBoost = 1.18f,
                exposureAdjust = 6f,
                saturationScale = 1.0f,
                sharpenStrength = 0.4f
            )
        )
        out.recycle()
        return polished
    }

    private fun applyHandwritingEraser(source: Bitmap, recipe: AiCleanupRecipe): Bitmap {
        // First normalize illumination so paper background is clean white and printed black text has low saturation
        val flat = ImageProcessor.applyAiEnhancementPlan(
            source,
            AiEnhancementPlan(
                shadowRemovalStrength = 0.78f,
                whiteBalanceLift = 0.82f,
                contrastBoost = 1.28f,
                exposureAdjust = 8f,
                saturationScale = 1.18f,
                sharpenStrength = 0.35f
            )
        )
        val w = flat.width
        val h = flat.height
        val px = IntArray(w * h)
        flat.getPixels(px, 0, w, 0, 0, w, h)

        val target = recipe.handwritingTarget.uppercase()
        val mask = BooleanArray(w * h)

        for (i in px.indices) {
            val c = px[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val chroma = maxC - minC
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt()

            val isHandwritten = when (target) {
                "BLUE_INK" -> (b > r + 16 && b > g + 6 && chroma > 22) || (chroma > 28 && luma > 45)
                "RED_INK" -> (r > g + 22 && r > b + 22 && chroma > 26) || (chroma > 30 && luma > 45)
                "PENCIL" -> (luma in 105..215 && chroma < 24) || (chroma > 24 && luma > 55)
                else -> (chroma > 22 && luma > 42) || (b > r + 15 && luma > 35) || (r > b + 24 && luma > 48)
            }
            if (isHandwritten) {
                mask[i] = true
            }
        }

        // Dilate handwriting mask by 1px to remove colored anti-aliased fringe halos around pen strokes
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                if (mask[idx] || mask[idx - 1] || mask[idx + 1] || mask[idx - w] || mask[idx + w]) {
                    val c = px[idx]
                    val r = (c ushr 16) and 0xFF
                    val g = (c ushr 8) and 0xFF
                    val b = c and 0xFF
                    val luma = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
                    val chroma = max(r, max(g, b)) - min(r, min(g, b))
                    // Keep deep neutral printed black ink intact
                    if (!(luma < 68 && chroma < 16)) {
                        px[idx] = Color.WHITE
                    }
                }
            }
        }

        flat.setPixels(px, 0, w, 0, 0, w, h)
        return flat
    }

    private fun applyPortraitRestoration(source: Bitmap, recipe: AiCleanupRecipe): Bitmap {
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)

        // 1. Per-channel auto-levels histogram stretch (2% to 98%) to restore faded contrast & remove sepia yellowing
        val hR = IntArray(256)
        val hG = IntArray(256)
        val hB = IntArray(256)
        val step = ((w * h) / 25_000).coerceAtLeast(1)
        var samples = 0
        var i = 0
        while (i < px.size) {
            val c = px[i]
            hR[(c ushr 16) and 0xFF]++
            hG[(c ushr 8) and 0xFF]++
            hB[c and 0xFF]++
            samples++
            i += step
        }

        fun pct(hist: IntArray, frac: Float): Int {
            val target = (samples * frac).toInt()
            var acc = 0
            for (v in 0..255) {
                acc += hist[v]
                if (acc >= target) return v
            }
            return 128
        }

        val lowR = pct(hR, 0.02f).toFloat()
        val highR = pct(hR, 0.98f).coerceAtLeast(lowR.toInt() + 40).toFloat()
        val lowG = pct(hG, 0.02f).toFloat()
        val highG = pct(hG, 0.98f).coerceAtLeast(lowG.toInt() + 40).toFloat()
        val lowB = pct(hB, 0.02f).toFloat()
        val highB = pct(hB, 0.98f).coerceAtLeast(lowB.toInt() + 40).toFloat()

        val stretchBlend = (0.45f + recipe.fadeRecovery * 0.45f).coerceIn(0.35f, 0.9f)
        val satBoost = 1.08f + recipe.fadeRecovery * 0.22f

        val restored = IntArray(w * h)
        for (idx in px.indices) {
            val c = px[idx]
            val r0 = ((c ushr 16) and 0xFF).toFloat()
            val g0 = ((c ushr 8) and 0xFF).toFloat()
            val b0 = (c and 0xFF).toFloat()

            val sr = ((r0 - lowR) / (highR - lowR) * 255f).coerceIn(0f, 255f)
            val sg = ((g0 - lowG) / (highG - lowG) * 255f).coerceIn(0f, 255f)
            val sb = ((b0 - lowB) / (highB - lowB) * 255f).coerceIn(0f, 255f)

            var r = r0 * (1f - stretchBlend) + sr * stretchBlend
            var g = g0 * (1f - stretchBlend) + sg * stretchBlend
            var b = b0 * (1f - stretchBlend) + sb * stretchBlend

            // Gentle S-curve clarity & natural color revival
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            r = (luma + (r - luma) * satBoost).coerceIn(0f, 255f)
            g = (luma + (g - luma) * satBoost).coerceIn(0f, 255f)
            b = (luma + (b - luma) * satBoost).coerceIn(0f, 255f)

            restored[idx] = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
        }

        // 2. Edge-aware unsharp detail recovery (sharpens eyes/hair/features without amplifying grain)
        val sharpStrength = (0.45f + recipe.sharpenAmount * 0.65f).coerceIn(0.3f, 1.1f)
        val outPx = restored.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = restored[idx]
                val up = restored[idx - w]
                val dn = restored[idx + w]
                val lt = restored[idx - 1]
                val rt = restored[idx + 1]

                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF

                val avgR = (((up ushr 16) and 0xFF) + ((dn ushr 16) and 0xFF) + ((lt ushr 16) and 0xFF) + ((rt ushr 16) and 0xFF)) ushr 2
                val avgG = (((up ushr 8) and 0xFF) + ((dn ushr 8) and 0xFF) + ((lt ushr 8) and 0xFF) + ((rt ushr 8) and 0xFF)) ushr 2
                val avgB = ((up and 0xFF) + (dn and 0xFF) + (lt and 0xFF) + (rt and 0xFF)) ushr 2

                val dr = cr - avgR
                val dg = cg - avgG
                val db = cb - avgB
                val diff = abs(dr) + abs(dg) + abs(db)

                // Softly smooth micro-noise (< 14), sharpen genuine detail edges (>= 14)
                val nr: Int
                val ng: Int
                val nb: Int
                if (diff < 14) {
                    nr = (cr * 3 + avgR) ushr 2
                    ng = (cg * 3 + avgG) ushr 2
                    nb = (cb * 3 + avgB) ushr 2
                } else {
                    nr = (cr + (dr * sharpStrength).toInt()).coerceIn(0, 255)
                    ng = (cg + (dg * sharpStrength).toInt()).coerceIn(0, 255)
                    nb = (cb + (db * sharpStrength).toInt()).coerceIn(0, 255)
                }
                outPx[idx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPx, 0, w, 0, 0, w, h)
        return out
    }

    private fun downscale(src: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(src.width, src.height)
        if (largest <= maxSide) return src
        val scale = maxSide.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).toInt().coerceAtLeast(1),
            (src.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }
}
