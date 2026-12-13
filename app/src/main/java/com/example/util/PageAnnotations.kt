package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class StrokePoint(val x: Float, val y: Float)

data class MarkupStroke(
    val points: List<StrokePoint>,
    val colorArgb: Int,
    val widthFraction: Float,
    val isHighlighter: Boolean = false
)

data class RedactionBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val isBlur: Boolean = false
)

data class StickyNote(
    val id: String,
    val x: Float,
    val y: Float,
    val text: String
)

data class SignaturePlacement(
    val filePath: String,
    val centerX: Float = 0.72f,
    val centerY: Float = 0.84f,
    val widthFraction: Float = 0.32f
)

data class WatermarkConfig(
    val text: String = "",
    val colorArgb: Int = Color.argb(95, 185, 28, 28),
    val tiled: Boolean = true
) {
    val isEnabled: Boolean get() = text.isNotBlank()
}

data class PageAnnotationLayer(
    val strokes: List<MarkupStroke> = emptyList(),
    val redactions: List<RedactionBox> = emptyList(),
    val stickyNotes: List<StickyNote> = emptyList(),
    val signature: SignaturePlacement? = null,
    val watermark: WatermarkConfig = WatermarkConfig()
) {
    fun hasAnyAnnotation(): Boolean =
        strokes.isNotEmpty() ||
            redactions.isNotEmpty() ||
            stickyNotes.isNotEmpty() ||
            signature != null ||
            watermark.isEnabled
}

enum class SignatureFontStyle(val label: String) {
    CLASSIC_ITALIC("Classic Italic"),
    EXECUTIVE_SERIF("Executive"),
    MODERN_SCRIPT("Modern Light"),
    BOLD_MONO("Formal Stamp")
}

object PageAnnotationEngine {

    private fun signatureDir(context: Context): File {
        val dir = File(context.filesDir, "signatures")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun listSavedSignatures(context: Context): List<File> =
        signatureDir(context).listFiles()
            ?.filter { it.isFile && it.name.endsWith(".png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    suspend fun saveSignatureFromStrokes(
        context: Context,
        strokes: List<List<StrokePoint>>,
        inkColorArgb: Int = Color.parseColor("#0F172A"),
        strokeWidthPx: Float = 9f
    ): File? = withContext(Dispatchers.IO) {
        if (strokes.all { it.size < 2 }) return@withContext null
        val w = 720
        val h = 280
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorArgb
            style = Paint.Style.STROKE
            strokeWidth = strokeWidthPx.coerceIn(4f, 18f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        strokes.forEach { pts ->
            if (pts.size >= 2) {
                val path = Path()
                path.moveTo(pts.first().x * w, pts.first().y * h)
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].x * w, pts[i].y * h)
                }
                canvas.drawPath(path, paint)
            }
        }

        val outFile = File(signatureDir(context), "sig_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        outFile
    }

    suspend fun saveTypedSignature(
        context: Context,
        rawName: String,
        style: SignatureFontStyle,
        inkColorArgb: Int = Color.parseColor("#0F172A"),
        addFlourish: Boolean = true
    ): File? = withContext(Dispatchers.IO) {
        val name = rawName.trim().take(34)
        if (name.isEmpty()) return@withContext null
        val w = 820
        val h = 280
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val typeface = when (style) {
            SignatureFontStyle.CLASSIC_ITALIC -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            SignatureFontStyle.EXECUTIVE_SERIF -> Typeface.create(Typeface.SERIF, Typeface.ITALIC)
            SignatureFontStyle.MODERN_SCRIPT -> Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
            SignatureFontStyle.BOLD_MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorArgb
            this.typeface = typeface
            textSize = 112f
            textSkewX = when (style) {
                SignatureFontStyle.CLASSIC_ITALIC -> -0.34f
                SignatureFontStyle.EXECUTIVE_SERIF -> -0.24f
                SignatureFontStyle.MODERN_SCRIPT -> -0.38f
                SignatureFontStyle.BOLD_MONO -> -0.10f
            }
        }
        while (paint.measureText(name) > w - 88f && paint.textSize > 42f) {
            paint.textSize -= 4f
        }
        val textW = paint.measureText(name)
        val x = ((w - textW) / 2f).coerceAtLeast(36f)
        val baseline = h * 0.62f
        canvas.drawText(name, x, baseline, paint)

        if (addFlourish) {
            val flourishPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = inkColorArgb
                this.style = Paint.Style.STROKE
                strokeWidth = 5.5f
                strokeCap = Paint.Cap.ROUND
            }
            val startX = (x - 10f).coerceAtLeast(28f)
            val endX = (x + textW + 14f).coerceAtMost(w - 28f)
            val flourishY = baseline + 26f
            val path = Path().apply {
                moveTo(startX, flourishY + 6f)
                quadTo((startX + endX) * 0.45f, flourishY - 12f, endX, flourishY + 2f)
            }
            canvas.drawPath(path, flourishPaint)
        }

        val outFile = File(signatureDir(context), "sig_typed_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        outFile
    }

    suspend fun importSignatureFromUri(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
        runCatching {
            val decoded = ImageProcessor.decodeSampledBitmapFromUri(context, uri)
                ?: return@runCatching null
            val maxSide = maxOf(decoded.width, decoded.height)
            val raw = if (maxSide > 900) {
                val scale = 900f / maxSide
                val scaled = Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * scale).toInt().coerceAtLeast(1),
                    (decoded.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                decoded.recycle()
                scaled
            } else {
                decoded
            }
            // Convert near-white background to transparent so uploaded signatures blend seamlessly
            val clean = removeLightBackgroundForSignature(raw)
            if (clean !== raw) raw.recycle()
            val outFile = File(signatureDir(context), "sig_img_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                clean.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            clean.recycle()
            outFile
        }.getOrNull()
    }

    fun deleteSignature(file: File) {
        runCatching { file.delete() }
    }

    private fun removeLightBackgroundForSignature(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a < 20) continue
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            if (luma > 218) {
                pixels[i] = Color.TRANSPARENT
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Permanently bakes redaction/blur, highlighter/pen markup, sticky notes, watermark, and e-signature
     * onto a copy of the base bitmap so saved pages & PDFs carry every edit accurately.
     */
    fun bakeAnnotationsOntoBitmap(base: Bitmap, layer: PageAnnotationLayer): Bitmap {
        if (!layer.hasAnyAnnotation()) return base

        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val w = out.width.toFloat()
        val h = out.height.toFloat()

        // 1. Redaction & Mosaic Blur boxes first (so they genuinely destroy underlying sensitive pixels)
        layer.redactions.forEach { box ->
            val l = (min(box.left, box.right).coerceIn(0f, 1f) * w).roundToInt()
            val t = (min(box.top, box.bottom).coerceIn(0f, 1f) * h).roundToInt()
            val r = (max(box.left, box.right).coerceIn(0f, 1f) * w).roundToInt()
            val b = (max(box.top, box.bottom).coerceIn(0f, 1f) * h).roundToInt()
            if (r - l > 4 && b - t > 4) {
                if (box.isBlur) {
                    applyPixelateMosaic(out, Rect(l, t, r, b))
                } else {
                    val redactPaint = Paint().apply {
                        color = Color.BLACK
                        style = Paint.Style.FILL
                    }
                    canvas.drawRect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat(), redactPaint)
                }
            }
        }

        // 2. Highlighter strokes (translucent) then Pen strokes (opaque)
        val sortedStrokes = layer.strokes.sortedByDescending { it.isHighlighter }
        sortedStrokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (stroke.isHighlighter) {
                        Color.argb(
                            115,
                            Color.red(stroke.colorArgb),
                            Color.green(stroke.colorArgb),
                            Color.blue(stroke.colorArgb)
                        )
                    } else {
                        stroke.colorArgb
                    }
                    style = Paint.Style.STROKE
                    strokeWidth = (stroke.widthFraction * min(w, h)).coerceAtLeast(3f)
                    strokeCap = if (stroke.isHighlighter) Paint.Cap.SQUARE else Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val path = Path()
                path.moveTo(stroke.points.first().x * w, stroke.points.first().y * h)
                for (i in 1 until stroke.points.size) {
                    path.lineTo(stroke.points[i].x * w, stroke.points[i].y * h)
                }
                canvas.drawPath(path, paint)
            }
        }

        // 3. Watermark overlay
        if (layer.watermark.isEnabled) {
            val wmText = layer.watermark.text.trim()
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = layer.watermark.colorArgb
                textSize = (min(w, h) * if (layer.watermark.tiled) 0.055f else 0.085f).coerceIn(22f, 120f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            if (layer.watermark.tiled) {
                val stepX = (w * 0.48f).coerceAtLeast(220f)
                val stepY = (h * 0.28f).coerceAtLeast(180f)
                var yy = stepY * 0.5f
                var row = 0
                while (yy < h + stepY * 0.5f) {
                    var xx = if (row % 2 == 0) stepX * 0.45f else stepX * 0.85f
                    while (xx < w + stepX * 0.5f) {
                        canvas.save()
                        canvas.translate(xx, yy)
                        canvas.rotate(-28f)
                        canvas.drawText(wmText, 0f, 0f, wmPaint)
                        canvas.restore()
                        xx += stepX
                    }
                    yy += stepY
                    row++
                }
            } else {
                canvas.save()
                canvas.translate(w / 2f, h / 2f)
                canvas.rotate(-24f)
                canvas.drawText(wmText, 0f, 0f, wmPaint)
                canvas.restore()
            }
        }

        // 4. Sticky Notes
        layer.stickyNotes.forEach { note ->
            val noteW = (w * 0.30f).coerceIn(180f, 440f)
            val noteH = (noteW * 0.48f).coerceIn(90f, 220f)
            val left = (note.x * w - noteW / 2f).coerceIn(16f, (w - noteW - 16f).coerceAtLeast(16f))
            val top = (note.y * h - noteH / 2f).coerceIn(16f, (h - noteH - 16f).coerceAtLeast(16f))
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FEF08A")
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CA8A04")
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#422006")
                textSize = (noteW * 0.085f).coerceIn(18f, 34f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val rect = RectF(left, top, left + noteW, top + noteH)
            canvas.drawRoundRect(rect, 14f, 14f, bgPaint)
            canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

            val pad = 16f
            var yLine = top + pad + textPaint.textSize
            var remaining = note.text.trim()
            val maxW = noteW - pad * 2f
            while (remaining.isNotEmpty() && yLine < rect.bottom - 10f) {
                val count = textPaint.breakText(remaining, true, maxW, null)
                if (count <= 0) break
                canvas.drawText(remaining, 0, count, left + pad, yLine, textPaint)
                remaining = remaining.substring(count).trimStart()
                yLine += textPaint.textSize * 1.24f
            }
        }

        // 5. E-Signature placement
        layer.signature?.let { sig ->
            val sigFile = File(sig.filePath)
            if (sigFile.exists()) {
                val sigBmp = BitmapFactory.decodeFile(sigFile.absolutePath)
                if (sigBmp != null) {
                    val targetW = (w * sig.widthFraction.coerceIn(0.14f, 0.72f))
                    val aspect = sigBmp.height.toFloat() / sigBmp.width.toFloat().coerceAtLeast(1f)
                    val targetH = targetW * aspect
                    val left = (sig.centerX * w - targetW / 2f).coerceIn(8f, (w - targetW - 8f).coerceAtLeast(8f))
                    val top = (sig.centerY * h - targetH / 2f).coerceIn(8f, (h - targetH - 8f).coerceAtLeast(8f))
                    val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                    canvas.drawBitmap(sigBmp, null, RectF(left, top, left + targetW, top + targetH), bmpPaint)
                    sigBmp.recycle()
                }
            }
        }

        return out
    }

    private fun applyPixelateMosaic(target: Bitmap, rect: Rect) {
        val left = rect.left.coerceIn(0, target.width - 1)
        val top = rect.top.coerceIn(0, target.height - 1)
        val right = rect.right.coerceIn(left + 1, target.width)
        val bottom = rect.bottom.coerceIn(top + 1, target.height)
        val regionW = right - left
        val regionH = bottom - top
        val blockSize = (min(regionW, regionH) / 7).coerceIn(10, 36)

        val pixels = IntArray(regionW * regionH)
        target.getPixels(pixels, 0, regionW, left, top, regionW, regionH)

        var y = 0
        while (y < regionH) {
            var x = 0
            while (x < regionW) {
                var rSum = 0L
                var gSum = 0L
                var bSum = 0L
                var count = 0
                val yEnd = min(y + blockSize, regionH)
                val xEnd = min(x + blockSize, regionW)
                for (yy in y until yEnd) {
                    val rowOffset = yy * regionW
                    for (xx in x until xEnd) {
                        val c = pixels[rowOffset + xx]
                        rSum += Color.red(c)
                        gSum += Color.green(c)
                        bSum += Color.blue(c)
                        count++
                    }
                }
                val avg = if (count > 0) {
                    Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
                } else {
                    Color.GRAY
                }
                for (yy in y until yEnd) {
                    val rowOffset = yy * regionW
                    for (xx in x until xEnd) {
                        pixels[rowOffset + xx] = avg
                    }
                }
                x += blockSize
            }
            y += blockSize
        }
        target.setPixels(pixels, 0, regionW, left, top, regionW, regionH)
    }
}
