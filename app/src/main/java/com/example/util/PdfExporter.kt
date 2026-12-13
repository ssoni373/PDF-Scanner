package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

enum class PdfPageSize(val label: String, val widthPt: Int, val heightPt: Int) {
    A4("A4", 1654, 2339),
    US_LETTER("US Letter", 1700, 2200),
    FIT_IMAGE("Auto Fit", 1654, 2339)
}

enum class PdfQuality(val label: String, val scaleFactor: Float, val jpegQuality: Int) {
    HIGH("High HD (Print)", 1.0f, 94),
    BALANCED("Balanced", 0.78f, 84),
    COMPACT("Compact (Email)", 0.58f, 72),
    PORTAL_SMALL("Portal Small", 0.44f, 58)
}

data class PdfCompileOptions(
    val title: String,
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val quality: PdfQuality = PdfQuality.HIGH,
    val includePageNumbers: Boolean = true,
    val password: String = ""
)

object PdfExporter {

    private const val PAGE_MARGIN = 44f

    suspend fun createPdfFromImages(
        context: Context,
        title: String,
        imagePaths: List<String>,
        fallbackText: String = ""
    ): File? = compileMultiPagePdf(
        context = context,
        imagePaths = imagePaths,
        options = PdfCompileOptions(title = title),
        fallbackText = fallbackText
    )

    suspend fun compileMultiPagePdf(
        context: Context,
        imagePaths: List<String>,
        options: PdfCompileOptions,
        fallbackText: String = ""
    ): File? = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports").apply {
            if (!exists()) mkdirs()
        }
        val safeName = options.title
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifEmpty { "PDF_Scaner_Document" }
            .take(44)
        val suffix = if (options.password.isNotBlank()) "_protected" else ""
        val outFile = File(exportDir, "${safeName}${suffix}_${System.currentTimeMillis() % 10000}.pdf")

        // When password protection is requested, compose page bitmaps and write an ISO 32000-1 encrypted PDF
        if (options.password.isNotBlank()) {
            val composedPages = mutableListOf<Bitmap>()
            return@withContext try {
                val scale = options.quality.scaleFactor
                if (imagePaths.isNotEmpty()) {
                    imagePaths.forEachIndexed { index, path ->
                        val src = ImageProcessor.decodeSampledBitmapFromFile(path) ?: return@forEachIndexed
                        val composed = renderPageToBitmap(
                            bitmap = src,
                            options = options,
                            pageIndex = index,
                            totalPages = imagePaths.size,
                            scale = scale
                        )
                        src.recycle()
                        composedPages.add(composed)
                    }
                } else if (fallbackText.isNotBlank()) {
                    composedPages.add(renderFallbackTextToBitmap(options, fallbackText, scale))
                }
                if (composedPages.isEmpty()) return@withContext null
                ProtectedPdfWriter.writePasswordProtectedPdf(
                    outFile = outFile,
                    pageBitmaps = composedPages,
                    userPassword = options.password.trim(),
                    jpegQuality = options.quality.jpegQuality
                )
            } catch (_: Exception) {
                null
            } finally {
                composedPages.forEach { runCatching { it.recycle() } }
            }
        }

        val pdfDocument = PdfDocument()
        val scale = options.quality.scaleFactor
        val totalPages = imagePaths.size

        try {
            if (imagePaths.isNotEmpty()) {
                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#64748B")
                    textSize = (22f * scale).coerceAtLeast(13f)
                    textAlign = Paint.Align.CENTER
                }

                imagePaths.forEachIndexed { index, path ->
                    val bitmap = ImageProcessor.decodeSampledBitmapFromFile(path) ?: return@forEachIndexed
                    val (pageW, pageH) = computePageDimensions(bitmap, options.pageSize, scale)

                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, index + 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    drawFittedPageOnCanvas(
                        canvas = canvas,
                        bitmap = bitmap,
                        pageW = pageW,
                        pageH = pageH,
                        options = options,
                        pageIndex = index,
                        totalPages = totalPages,
                        scale = scale,
                        footerPaint = footerPaint
                    )

                    pdfDocument.finishPage(page)
                    bitmap.recycle()
                }
            } else if (fallbackText.isNotBlank()) {
                val pageW = (options.pageSize.widthPt * scale).roundToInt()
                val pageH = (options.pageSize.heightPt * scale).roundToInt()
                val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
                val page = pdfDocument.startPage(pageInfo)
                drawFallbackTextOnCanvas(page.canvas, pageW, pageH, options.title, fallbackText, scale)
                pdfDocument.finishPage(page)
            } else {
                return@withContext null
            }

            FileOutputStream(outFile).use { stream ->
                pdfDocument.writeTo(stream)
            }
            outFile
        } catch (_: Exception) {
            null
        } finally {
            pdfDocument.close()
        }
    }

    private fun computePageDimensions(bitmap: Bitmap, pageSize: PdfPageSize, scale: Float): Pair<Int, Int> {
        return if (pageSize == PdfPageSize.FIT_IMAGE) {
            val targetW = (pageSize.widthPt * scale).roundToInt().coerceAtLeast(480)
            val aspect = bitmap.height.toFloat() / bitmap.width.toFloat().coerceAtLeast(1f)
            targetW to (targetW * aspect).roundToInt().coerceIn(480, 2400)
        } else {
            (pageSize.widthPt * scale).roundToInt().coerceAtLeast(480) to
                (pageSize.heightPt * scale).roundToInt().coerceAtLeast(640)
        }
    }

    private fun renderPageToBitmap(
        bitmap: Bitmap,
        options: PdfCompileOptions,
        pageIndex: Int,
        totalPages: Int,
        scale: Float
    ): Bitmap {
        val (pageW, pageH) = computePageDimensions(bitmap, options.pageSize, scale)
        val out = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = (22f * scale).coerceAtLeast(13f)
            textAlign = Paint.Align.CENTER
        }
        drawFittedPageOnCanvas(canvas, bitmap, pageW, pageH, options, pageIndex, totalPages, scale, footerPaint)
        return out
    }

    private fun renderFallbackTextToBitmap(
        options: PdfCompileOptions,
        fallbackText: String,
        scale: Float
    ): Bitmap {
        val pageW = (options.pageSize.widthPt * scale).roundToInt().coerceAtLeast(480)
        val pageH = (options.pageSize.heightPt * scale).roundToInt().coerceAtLeast(640)
        val out = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawFallbackTextOnCanvas(canvas, pageW, pageH, options.title, fallbackText, scale)
        return out
    }

    private fun drawFittedPageOnCanvas(
        canvas: Canvas,
        bitmap: Bitmap,
        pageW: Int,
        pageH: Int,
        options: PdfCompileOptions,
        pageIndex: Int,
        totalPages: Int,
        scale: Float,
        footerPaint: Paint
    ) {
        val margin = if (options.pageSize == PdfPageSize.FIT_IMAGE) 16f * scale else PAGE_MARGIN * scale
        val bottomReserve = if (options.includePageNumbers && totalPages > 1) 38f * scale else 0f
        val availW = pageW - margin * 2
        val availH = pageH - margin * 2 - bottomReserve
        val fitScale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val destW = bitmap.width * fitScale
        val destH = bitmap.height * fitScale
        val left = (pageW - destW) / 2f
        val top = margin + (availH - destH) / 2f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + destW, top + destH), paint)

        if (options.includePageNumbers && totalPages > 1) {
            canvas.drawText(
                "Page ${pageIndex + 1} of $totalPages",
                pageW / 2f,
                pageH - (18f * scale),
                footerPaint
            )
        }
    }

    private fun drawFallbackTextOnCanvas(
        canvas: Canvas,
        pageW: Int,
        pageH: Int,
        title: String,
        fallbackText: String,
        scale: Float
    ) {
        canvas.drawColor(Color.WHITE)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 40f * scale
            isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 26f * scale
        }

        var y = 100f * scale
        val marginX = 72f * scale
        canvas.drawText(title, marginX, y, titlePaint)
        y += 58f * scale

        val maxWidth = pageW - marginX * 2
        fallbackText.lines().forEach { paragraph ->
            if (paragraph.isBlank()) {
                y += 24f * scale
            } else {
                var start = 0
                while (start < paragraph.length && y < pageH - 90f * scale) {
                    val count = bodyPaint.breakText(paragraph, start, paragraph.length, true, maxWidth, null)
                    canvas.drawText(paragraph, start, start + count, marginX, y, bodyPaint)
                    y += 38f * scale
                    start += count
                }
            }
        }
    }

    suspend fun exportScanPageAsPng(
        context: Context,
        sourcePath: String,
        title: String
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val bmp = ImageProcessor.decodeSampledBitmapFromFile(sourcePath) ?: return@runCatching null
            val exportDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
            val safe = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifEmpty { "Scan" }.take(40)
            val outFile = File(exportDir, "${safe}_${System.currentTimeMillis() % 10000}.png")
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
            outFile
        }.getOrNull()
    }

    suspend fun exportTextAsTxt(
        context: Context,
        title: String,
        content: String
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val exportDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
            val safe = title.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifEmpty { "Extracted_Text" }.take(40)
            val outFile = File(exportDir, "${safe}_${System.currentTimeMillis() % 10000}.txt")
            FileOutputStream(outFile).use { out ->
                out.write(content.toByteArray(StandardCharsets.UTF_8))
            }
            outFile
        }.getOrNull()
    }

    suspend fun copyFileToUri(context: Context, sourceFile: File, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out)
                    }
                } != null
            }.getOrDefault(false)
        }

    fun getShareUri(context: Context, file: File): Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = getShareUri(context, file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun shareFileToSpecificAppOrFallback(
        context: Context,
        file: File,
        mimeType: String,
        targetPackages: List<String>,
        documentTitle: String,
        chooserTitle: String
    ) {
        val uri = getShareUri(context, file)
        val pm = context.packageManager
        for (pkg in targetPackages) {
            val targeted = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                setPackage(pkg)
                putExtra(Intent.EXTRA_SUBJECT, documentTitle)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (targeted.resolveActivity(pm) != null) {
                context.startActivity(targeted)
                return
            }
        }
        sharePdfViaMessagingOrCloud(context, file, documentTitle, chooserTitle, mimeType)
    }

    fun shareToWhatsApp(context: Context, file: File, title: String, mimeType: String = "application/pdf") {
        shareFileToSpecificAppOrFallback(
            context = context,
            file = file,
            mimeType = mimeType,
            targetPackages = listOf("com.whatsapp", "com.whatsapp.w4b"),
            documentTitle = title,
            chooserTitle = "Share via WhatsApp"
        )
    }

    fun shareToTelegram(context: Context, file: File, title: String, mimeType: String = "application/pdf") {
        shareFileToSpecificAppOrFallback(
            context = context,
            file = file,
            mimeType = mimeType,
            targetPackages = listOf("org.telegram.messenger", "org.telegram.messenger.web"),
            documentTitle = title,
            chooserTitle = "Share via Telegram"
        )
    }

    fun shareToCloudDrive(context: Context, file: File, title: String, mimeType: String = "application/pdf") {
        shareFileToSpecificAppOrFallback(
            context = context,
            file = file,
            mimeType = mimeType,
            targetPackages = listOf("com.google.android.apps.docs"),
            documentTitle = title,
            chooserTitle = "Backup to Google Drive / Cloud"
        )
    }

    fun shareToDropbox(context: Context, file: File, title: String, mimeType: String = "application/pdf") {
        shareFileToSpecificAppOrFallback(
            context = context,
            file = file,
            mimeType = mimeType,
            targetPackages = listOf("com.dropbox.android"),
            documentTitle = title,
            chooserTitle = "Export to Dropbox"
        )
    }

    fun shareToOneDrive(context: Context, file: File, title: String, mimeType: String = "application/pdf") {
        shareFileToSpecificAppOrFallback(
            context = context,
            file = file,
            mimeType = mimeType,
            targetPackages = listOf("com.microsoft.skydrive"),
            documentTitle = title,
            chooserTitle = "Export to OneDrive"
        )
    }

    fun sharePdfViaEmail(context: Context, pdfFile: File, documentTitle: String, pageCount: Int) {
        val uri = getShareUri(context, pdfFile)
        val emailIntent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_SUBJECT, "$documentTitle (PDF Scan)")
            putExtra(
                Intent.EXTRA_TEXT,
                "Attached is \"$documentTitle\" ($pageCount ${if (pageCount == 1) "page" else "pages"}), scanned with PDF Scaner."
            )
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val pm = context.packageManager
        val targetIntent = if (emailIntent.resolveActivity(pm) != null) {
            Intent.createChooser(emailIntent, "Send PDF via Email")
        } else {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_SUBJECT, "$documentTitle (PDF Scan)")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(fallback, "Send PDF via Email")
        }
        targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(targetIntent)
    }

    fun sharePdfViaMessagingOrCloud(
        context: Context,
        pdfFile: File,
        documentTitle: String,
        chooserTitle: String,
        mimeType: String = "application/pdf"
    ) {
        val uri = getShareUri(context, pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_SUBJECT, documentTitle)
            putExtra(Intent.EXTRA_TITLE, documentTitle)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    suspend fun saveBitmapForShare(context: Context, bitmap: Bitmap, filename: String): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                val exportDir = File(context.cacheDir, "exports").apply {
                    if (!exists()) mkdirs()
                }
                val outFile = File(exportDir, filename)
                FileOutputStream(outFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                outFile
            }.getOrNull()
        }

    /**
     * Saves a scanned page directly as a high-definition .jpg file to the device Gallery
     * (Pictures/PDF Scaner via MediaStore on Android 10+ with zero runtime storage permissions).
     */
    suspend fun saveBitmapAsJpgToGallery(
        context: Context,
        bitmap: Bitmap,
        title: String,
        quality: Int = 96
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = title
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trim('_')
                .ifEmpty { "PDF_Scaner" }
                .take(44)
            val fileName = "${safeName}_${System.currentTimeMillis() % 100000}.jpg"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/PDF Scaner"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create JPG entry in Gallery")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                            error("JPEG compression failed")
                        }
                    } ?: error("Unable to open Gallery output stream")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw e
                }
                "Pictures/PDF Scaner/$fileName"
            } else {
                val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: File(context.filesDir, "pictures")
                val albumDir = File(baseDir, "PDF Scaner").apply { if (!exists()) mkdirs() }
                val outFile = File(albumDir, fileName)
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
                        error("JPEG compression failed")
                    }
                }
                outFile.absolutePath
            }
        }
    }

    suspend fun saveImagePathsAsJpgToGallery(
        context: Context,
        imagePaths: List<String>,
        title: String,
        quality: Int = 96
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var savedCount = 0
            imagePaths.forEachIndexed { idx, path ->
                val bmp = ImageProcessor.decodeSampledBitmapFromFile(path) ?: return@forEachIndexed
                try {
                    val pageTitle = if (imagePaths.size > 1) "${title}_Page${idx + 1}" else title
                    saveBitmapAsJpgToGallery(context, bmp, pageTitle, quality).getOrThrow()
                    savedCount++
                } finally {
                    bmp.recycle()
                }
            }
            if (savedCount == 0) error("No scanned pages available to save as JPG")
            savedCount
        }
    }
}
