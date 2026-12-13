package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import com.example.data.model.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageProcessor {

    private const val MAX_DIMENSION = 3072

    fun getScansDir(context: Context): File {
        val dir = File(context.filesDir, "scans")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun decodeSampledBitmapFromUri(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val exifOrientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    runCatching {
                        ExifInterface(stream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,
                            ExifInterface.ORIENTATION_NORMAL
                        )
                    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL

                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DIMENSION)
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return@runCatching null
                applyExifOrientation(decoded, exifOrientation)
            }.getOrNull()
        }

    suspend fun decodeSampledBitmapFromFile(path: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(path)
            if (!file.exists()) return@runCatching null
            val exifOrientation = runCatching {
                ExifInterface(path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, boundsOpts)
            val sampleSize = computeInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, MAX_DIMENSION)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeFile(path, decodeOpts) ?: return@runCatching null
            applyExifOrientation(decoded, exifOrientation)
        }.getOrNull()
    }

    private fun applyExifOrientation(source: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return source
        }
        val transformed = Bitmap.createBitmap(
            source,
            0,
            0,
            source.width,
            source.height,
            matrix,
            true
        )
        if (transformed !== source) {
            source.recycle()
        }
        return transformed
    }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        if (degrees % 360f == 0f) return source
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    fun applyOpticalFilter(source: Bitmap, filter: ScanFilter): Bitmap {
        if (filter == ScanFilter.ORIGINAL) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

        val matrix = when (filter) {
            ScanFilter.ORIGINAL -> ColorMatrix()
            ScanFilter.MAGIC_SCAN -> {
                // Boost contrast & brighten paper background while preserving high-res ink clarity
                val contrast = 1.38f
                val brightness = -22f
                ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, brightness,
                        0f, contrast, 0f, 0f, brightness,
                        0f, 0f, contrast, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f
                    )
                ).apply {
                    val sat = ColorMatrix().apply { setSaturation(1.10f) }
                    postConcat(sat)
                }
            }
            ScanFilter.BW_DOC -> {
                // High-contrast monochrome ink scan effect
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 2.4f
                val translate = -165f
                val highContrast = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                gray.postConcat(highContrast)
                gray
            }
            ScanFilter.GRAYSCALE -> {
                val gray = ColorMatrix().apply { setSaturation(0f) }
                val contrast = 1.18f
                val translate = -14f
                val boost = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, translate,
                        0f, contrast, 0f, 0f, translate,
                        0f, 0f, contrast, 0f, translate,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                gray.postConcat(boost)
                gray
            }
            ScanFilter.WARM_PAPER -> {
                ColorMatrix(
                    floatArrayOf(
                        1.14f, 0f, 0f, 0f, 6f,
                        0f, 1.08f, 0f, 0f, 3f,
                        0f, 0f, 0.94f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
        }

        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return result
    }

    /**
     * Applies Gemini-calibrated enhancement parameters at full HD resolution:
     * 1) Adaptive local illumination / shadow flattening
     * 2) Paper white-balance & yellow/blue tint neutralization
     * 3) Exposure, contrast, and color saturation calibration
     * 4) Crisp 3x3 unsharp-mask text sharpening
     */
    fun applyAiEnhancementPlan(source: Bitmap, plan: AiEnhancementPlan): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= 2 || h <= 2) return source.copy(Bitmap.Config.ARGB_8888, false)

        val srcPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)

        // 1. Estimate smooth local background illumination map for shadow removal
        val bgPixels: IntArray? = if (plan.shadowRemovalStrength > 0.08f) {
            val smallW = (w / 24).coerceIn(16, 96)
            val smallH = (h / 24).coerceIn(16, 96)
            val tiny = Bitmap.createScaledBitmap(source, smallW, smallH, true)
            val tinyBuf = IntArray(smallW * smallH)
            tiny.getPixels(tinyBuf, 0, smallW, 0, 0, smallW, smallH)
            // Dilate/bright-pass + box blur on tiny map so ink strokes don't bleed into illumination estimate
            val dilated = boxMax3x3(tinyBuf, smallW, smallH)
            val blurred = boxBlur3x3(boxBlur3x3(dilated, smallW, smallH), smallW, smallH)
            tiny.setPixels(blurred, 0, smallW, 0, 0, smallW, smallH)
            val upscaled = Bitmap.createScaledBitmap(tiny, w, h, true)
            tiny.recycle()
            val outBg = IntArray(w * h)
            upscaled.getPixels(outBg, 0, w, 0, 0, w, h)
            upscaled.recycle()
            outBg
        } else {
            null
        }

        // 2. Estimate 92nd-percentile paper white reference per channel for white balance
        val histR = IntArray(256)
        val histG = IntArray(256)
        val histB = IntArray(256)
        val step = ((w * h) / 20_000).coerceAtLeast(1)
        var samples = 0
        var idx = 0
        while (idx < srcPixels.size) {
            val px = srcPixels[idx]
            histR[(px ushr 16) and 0xFF]++
            histG[(px ushr 8) and 0xFF]++
            histB[px and 0xFF]++
            samples++
            idx += step
        }
        val refR = percentileFromHist(histR, samples, 0.92f).coerceAtLeast(145).toFloat()
        val refG = percentileFromHist(histG, samples, 0.92f).coerceAtLeast(145).toFloat()
        val refB = percentileFromHist(histB, samples, 0.92f).coerceAtLeast(145).toFloat()

        val wbStrength = plan.whiteBalanceLift.coerceIn(0f, 1f)
        val gainR = 1f + ((250f / refR) - 1f) * wbStrength
        val gainG = 1f + ((250f / refG) - 1f) * wbStrength
        val gainB = 1f + ((250f / refB) - 1f) * wbStrength

        val shadowStr = plan.shadowRemovalStrength.coerceIn(0f, 1f)
        val contrast = plan.contrastBoost.coerceIn(0.95f, 1.85f)
        val exposure = plan.exposureAdjust.coerceIn(-25f, 40f)
        val sat = if (plan.recommendedFilter == ScanFilter.BW_DOC || plan.recommendedFilter == ScanFilter.GRAYSCALE) {
            0f
        } else {
            plan.saturationScale.coerceIn(0f, 1.35f)
        }
        val isBwDoc = plan.recommendedFilter == ScanFilter.BW_DOC

        val work = IntArray(w * h)
        for (i in srcPixels.indices) {
            val px = srcPixels[i]
            var r = ((px ushr 16) and 0xFF).toFloat()
            var g = ((px ushr 8) and 0xFF).toFloat()
            var b = (px and 0xFF).toFloat()

            // Local illumination flattening (removes uneven desk shadows while preserving ink)
            if (bgPixels != null) {
                val bg = bgPixels[i]
                val bgR = ((bg ushr 16) and 0xFF).coerceAtLeast(70).toFloat()
                val bgG = ((bg ushr 8) and 0xFF).coerceAtLeast(70).toFloat()
                val bgB = (bg and 0xFF).coerceAtLeast(70).toFloat()
                val normR = (r / bgR * 246f).coerceIn(0f, 255f)
                val normG = (g / bgG * 246f).coerceIn(0f, 255f)
                val normB = (b / bgB * 246f).coerceIn(0f, 255f)
                r = r * (1f - shadowStr) + normR * shadowStr
                g = g * (1f - shadowStr) + normG * shadowStr
                b = b * (1f - shadowStr) + normB * shadowStr
            }

            // Paper white-balance normalization
            r *= gainR
            g *= gainG
            b *= gainB

            // Exposure & contrast around mid-tone pivot
            r = (r - 128f) * contrast + 128f + exposure
            g = (g - 128f) * contrast + 128f + exposure
            b = (b - 128f) * contrast + 128f + exposure

            // Saturation / Monochrome
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            if (isBwDoc) {
                val bw = ((luma - 135f) * 1.9f + 135f).coerceIn(0f, 255f)
                r = bw
                g = bw
                b = bw
            } else if (sat != 1f) {
                r = luma + (r - luma) * sat
                g = luma + (g - luma) * sat
                b = luma + (b - luma) * sat
            }

            val ir = r.toInt().coerceIn(0, 255)
            val ig = g.toInt().coerceIn(0, 255)
            val ib = b.toInt().coerceIn(0, 255)
            work[i] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
        }

        // 3. Crisp text edge unsharp mask
        val sharp = plan.sharpenStrength.coerceIn(0f, 1f) * 0.72f
        val finalPixels = if (sharp > 0.05f) {
            val out = work.copyOf()
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val cIdx = row + x
                    val c = work[cIdx]
                    val up = work[cIdx - w]
                    val dn = work[cIdx + w]
                    val lt = work[cIdx - 1]
                    val rt = work[cIdx + 1]

                    val cr = (c ushr 16) and 0xFF
                    val cg = (c ushr 8) and 0xFF
                    val cb = c and 0xFF

                    val avgR = (((up ushr 16) and 0xFF) + ((dn ushr 16) and 0xFF) + ((lt ushr 16) and 0xFF) + ((rt ushr 16) and 0xFF)) ushr 2
                    val avgG = (((up ushr 8) and 0xFF) + ((dn ushr 8) and 0xFF) + ((lt ushr 8) and 0xFF) + ((rt ushr 8) and 0xFF)) ushr 2
                    val avgB = ((up and 0xFF) + (dn and 0xFF) + (lt and 0xFF) + (rt and 0xFF)) ushr 2

                    val nr = (cr + ((cr - avgR) * sharp).toInt()).coerceIn(0, 255)
                    val ng = (cg + ((cg - avgG) * sharp).toInt()).coerceIn(0, 255)
                    val nb = (cb + ((cb - avgB) * sharp).toInt()).coerceIn(0, 255)
                    out[cIdx] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
            out
        } else {
            work
        }

        val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        result.setPixels(finalPixels, 0, w, 0, 0, w, h)
        return result
    }

    private fun percentileFromHist(hist: IntArray, total: Int, fraction: Float): Int {
        if (total <= 0) return 240
        val target = (total * fraction).toInt()
        var acc = 0
        for (v in 0..255) {
            acc += hist[v]
            if (acc >= target) return v
        }
        return 240
    }

    private fun boxMax3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                var maxR = 0
                var maxG = 0
                var maxB = 0
                for (dy in -1..1) {
                    val row = (y + dy) * w
                    for (dx in -1..1) {
                        val px = src[row + x + dx]
                        val r = (px ushr 16) and 0xFF
                        val g = (px ushr 8) and 0xFF
                        val b = px and 0xFF
                        if (r > maxR) maxR = r
                        if (g > maxG) maxG = g
                        if (b > maxB) maxB = b
                    }
                }
                dst[y * w + x] = (0xFF shl 24) or (maxR shl 16) or (maxG shl 8) or maxB
            }
        }
        return dst
    }

    private fun boxBlur3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (dy in -1..1) {
                    val row = (y + dy) * w
                    for (dx in -1..1) {
                        val px = src[row + x + dx]
                        sumR += (px ushr 16) and 0xFF
                        sumG += (px ushr 8) and 0xFF
                        sumB += px and 0xFF
                    }
                }
                dst[y * w + x] = (0xFF shl 24) or ((sumR / 9) shl 16) or ((sumG / 9) shl 8) or (sumB / 9)
            }
        }
        return dst
    }

    suspend fun saveBitmapToScans(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "scan"
    ): String = withContext(Dispatchers.IO) {
        val file = File(
            getScansDir(context),
            "${prefix}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
        )
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 97, out)
        }
        file.absolutePath
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var inSampleSize = 1
        if (width <= 0 || height <= 0) return 1
        val largest = maxOf(width, height)
        while ((largest / inSampleSize) > maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }
}
