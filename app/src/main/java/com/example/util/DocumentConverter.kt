package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

enum class ConversionTool(
    val title: String,
    val badge: String,
    val description: String,
    val outputExtension: String,
    val outputMimeType: String
) {
    PDF_TO_WORD(
        title = "PDF to Word",
        badge = "PDF → DOCX",
        description = "Extract editable text & pages into a .docx Word document",
        outputExtension = "docx",
        outputMimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    ),
    WORD_TO_PDF(
        title = "Word to PDF",
        badge = "DOCX → PDF",
        description = "Convert Word (.docx) documents into print-ready HD PDFs",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    PDF_TO_EXCEL(
        title = "PDF to Excel",
        badge = "PDF → XLSX",
        description = "Extract tables & lines from PDFs into an editable Excel (.xlsx) workbook",
        outputExtension = "xlsx",
        outputMimeType = OfficeFormatExporters.MIME_XLSX
    ),
    PDF_TO_PPT(
        title = "PDF to PowerPoint",
        badge = "PDF → PPTX",
        description = "Turn PDF pages into a widescreen 16:9 HD PowerPoint (.pptx) deck",
        outputExtension = "pptx",
        outputMimeType = OfficeFormatExporters.MIME_PPTX
    ),
    PDF_TO_JPG(
        title = "PDF to JPG",
        badge = "PDF → JPG",
        description = "Render every PDF page as crisp high-resolution .jpg images",
        outputExtension = "jpg",
        outputMimeType = "image/jpeg"
    ),
    PDF_TO_JPEG(
        title = "PDF to JPEG",
        badge = "PDF → JPEG",
        description = "Export high-clarity .jpeg page images from any PDF file",
        outputExtension = "jpeg",
        outputMimeType = "image/jpeg"
    ),
    JPG_TO_PDF(
        title = "JPG to PDF",
        badge = "JPG → PDF",
        description = "Combine one or more .jpg photos into a single HD PDF",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    JPEG_TO_PDF(
        title = "JPEG to PDF",
        badge = "JPEG → PDF",
        description = "Merge .jpeg images into a clean, print-ready multi-page PDF",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    COMPRESS_PDF(
        title = "Compress PDF",
        badge = "SMALL PDF",
        description = "Shrink multi-page PDFs for fast tax, vendor & government portal uploads",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    MERGE_PDF(
        title = "Merge PDF",
        badge = "PDFs → 1 PDF",
        description = "Combine multiple PDF documents into a single seamless file",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    ),
    SPLIT_PDF(
        title = "Split PDF",
        badge = "EXTRACT PAGES",
        description = "Extract specific pages or page ranges (e.g. 1-3, 5) from any PDF",
        outputExtension = "pdf",
        outputMimeType = "application/pdf"
    )
}

data class ConversionResult(
    val tool: ConversionTool,
    val title: String,
    val outputFiles: List<File>,
    val mimeType: String,
    val zipArchive: File? = null,
    val summary: String,
    val extractedPreviewText: String = ""
)

private data class ParsedWordBlock(
    val text: String,
    val isHeading1: Boolean = false,
    val isHeading2: Boolean = false,
    val isBold: Boolean = false
)

object DocumentConverter {

    private const val MAX_PDF_RENDER_PAGES = 40
    private const val TARGET_RENDER_WIDTH_PX = 2200
    private const val MAX_DOCX_XML_BYTES = 8 * 1024 * 1024 // 8 MB safety bound
    private const val MAX_DOCX_IMAGE_BYTES = 12 * 1024 * 1024

    private fun getConvertDir(context: Context): File {
        val dir = File(context.cacheDir, "converted")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
        val raw = name?.substringBeforeLast('.')?.trim().orEmpty()
        return sanitizeBaseName(raw.ifEmpty { fallback })
    }

    private fun sanitizeBaseName(name: String): String {
        return name
            .replace(Regex("[^a-zA-Z0-9._ -]"), "_")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .ifEmpty { "PDF_Scaner_File" }
            .take(44)
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, suffix: String): File? {
        val tempFile = File(getConvertDir(context), "src_${System.currentTimeMillis()}$suffix")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            tempFile
        }.getOrNull()
    }

    /**
     * Converts a PDF document to high-resolution .jpg or .jpeg images using Android's PdfRenderer.
     */
    suspend fun convertPdfToImages(
        context: Context,
        pdfUri: Uri,
        tool: ConversionTool,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        val ext = if (tool == ConversionTool.PDF_TO_JPEG) "jpeg" else "jpg"
        val baseName = resolveDisplayName(context, pdfUri, "PDF_Pages")
        val tempPdf = copyUriToTempFile(context, pdfUri, ".pdf")
            ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected PDF file."))

        val outputs = mutableListOf<File>()
        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) {
                        return@withContext Result.failure(IllegalStateException("The selected PDF has no pages."))
                    }
                    val renderCount = total.coerceAtMost(MAX_PDF_RENDER_PAGES)
                    val stamp = System.currentTimeMillis() % 10000
                    for (i in 0 until renderCount) {
                        onProgress("Rendering HD page ${i + 1} of $renderCount…")
                        renderer.openPage(i).use { page ->
                            val bitmap = renderPdfPageHighRes(page)
                            val outFile = File(
                                getConvertDir(context),
                                "${baseName}_page${i + 1}_$stamp.$ext"
                            )
                            FileOutputStream(outFile).use { out ->
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 96, out)
                            }
                            bitmap.recycle()
                            outputs.add(outFile)
                        }
                    }
                }
            }

            val zipFile = if (outputs.size > 1) {
                onProgress("Bundling ${outputs.size} .$ext pages…")
                bundleFilesAsZip(context, outputs, "${baseName}_${ext}_pages.zip")
            } else {
                null
            }

            Result.success(
                ConversionResult(
                    tool = tool,
                    title = baseName,
                    outputFiles = outputs,
                    mimeType = "image/jpeg",
                    zipArchive = zipFile,
                    summary = "${outputs.size} HD .${ext.uppercase()} ${if (outputs.size == 1) "image" else "images"} created"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempPdf.delete() }
        }
    }

    /**
     * Converts a PDF file into an editable Microsoft Word (.docx) OpenXML document using
     * high-resolution page rendering and on-device ML Kit OCR text extraction.
     */
    suspend fun convertPdfToWord(
        context: Context,
        pdfUri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        val baseName = resolveDisplayName(context, pdfUri, "Converted_Word")
        val tempPdf = copyUriToTempFile(context, pdfUri, ".pdf")
            ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected PDF file."))

        val pageTexts = mutableListOf<String>()
        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) {
                        return@withContext Result.failure(IllegalStateException("The selected PDF has no pages."))
                    }
                    val pageCount = total.coerceAtMost(MAX_PDF_RENDER_PAGES)
                    for (i in 0 until pageCount) {
                        onProgress("Extracting text from page ${i + 1} of $pageCount…")
                        val bmp = renderer.openPage(i).use { page -> renderPdfPageHighRes(page) }
                        val text = try {
                            MlKitHelper.recognizeTextFromBitmap(bmp)
                        } finally {
                            bmp.recycle()
                        }
                        pageTexts.add(text.trim())
                    }
                }
            }

            onProgress("Building Word (.docx) document…")
            val docxFile = writeDocxFile(
                context = context,
                baseName = baseName,
                documentTitle = baseName.replace('_', ' '),
                pageTexts = pageTexts
            )

            val preview = pageTexts
                .filter { it.isNotBlank() }
                .joinToString("\n\n")
                .take(500)

            Result.success(
                ConversionResult(
                    tool = ConversionTool.PDF_TO_WORD,
                    title = baseName,
                    outputFiles = listOf(docxFile),
                    mimeType = ConversionTool.PDF_TO_WORD.outputMimeType,
                    summary = "${pageTexts.size} ${if (pageTexts.size == 1) "page" else "pages"} converted to editable Word (.docx)",
                    extractedPreviewText = preview
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempPdf.delete() }
        }
    }

    /**
     * Exports an existing scanned document from the PDF Scaner Library directly to Word (.docx).
     */
    suspend fun convertScanToWord(
        context: Context,
        title: String,
        imagePaths: List<String>,
        existingExtractedText: String
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val baseName = sanitizeBaseName(title)
            val pageTexts = mutableListOf<String>()
            if (imagePaths.isNotEmpty()) {
                for (path in imagePaths) {
                    val bmp = ImageProcessor.decodeSampledBitmapFromFile(path)
                    if (bmp != null) {
                        val text = try {
                            MlKitHelper.recognizeTextFromBitmap(bmp)
                        } finally {
                            bmp.recycle()
                        }
                        if (text.isNotBlank()) {
                            pageTexts.add(text.trim())
                        }
                    }
                }
            }
            if (pageTexts.isEmpty() && existingExtractedText.isNotBlank()) {
                pageTexts.add(existingExtractedText.trim())
            }
            if (pageTexts.isEmpty()) {
                pageTexts.add("Scanned with PDF Scaner — no readable text detected on these pages.")
            }

            val docx = writeDocxFile(
                context = context,
                baseName = baseName,
                documentTitle = title.ifBlank { "Scanned Document" },
                pageTexts = pageTexts
            )
            Result.success(docx)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Converts one or more JPG / JPEG images into a crisp, high-resolution multi-page PDF.
     */
    suspend fun convertImagesToPdf(
        context: Context,
        imageUris: List<Uri>,
        tool: ConversionTool,
        pageSize: PdfPageSize = PdfPageSize.A4,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        if (imageUris.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please select at least one image."))
        }

        val tempPaths = mutableListOf<String>()
        try {
            imageUris.forEachIndexed { index, uri ->
                onProgress("Preparing HD image ${index + 1} of ${imageUris.size}…")
                val bitmap = ImageProcessor.decodeSampledBitmapFromUri(context, uri)
                if (bitmap != null) {
                    val tempImg = File(getConvertDir(context), "img_${System.currentTimeMillis()}_$index.jpg")
                    FileOutputStream(tempImg).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 97, out)
                    }
                    bitmap.recycle()
                    tempPaths.add(tempImg.absolutePath)
                }
            }

            if (tempPaths.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Could not decode the selected images."))
            }

            val firstName = resolveDisplayName(context, imageUris.first(), "Images_to_PDF")
            val pdfTitle = if (imageUris.size == 1) firstName else "${firstName}_${imageUris.size}pages"

            onProgress("Compiling High-HD PDF (${tempPaths.size} ${if (tempPaths.size == 1) "page" else "pages"})…")
            val pdfFile = PdfExporter.compileMultiPagePdf(
                context = context,
                imagePaths = tempPaths,
                options = PdfCompileOptions(
                    title = pdfTitle,
                    pageSize = pageSize,
                    quality = PdfQuality.HIGH,
                    includePageNumbers = tempPaths.size > 1
                )
            ) ?: return@withContext Result.failure(IllegalStateException("Failed to compile PDF file."))

            Result.success(
                ConversionResult(
                    tool = tool,
                    title = pdfTitle,
                    outputFiles = listOf(pdfFile),
                    mimeType = "application/pdf",
                    summary = "${tempPaths.size} HD ${if (tempPaths.size == 1) "image" else "images"} compiled to PDF"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempPaths.forEach { runCatching { File(it).delete() } }
        }
    }

    /**
     * Converts a Microsoft Word (.docx) or text document into a paginated High-HD A4 PDF.
     */
    suspend fun convertWordToPdf(
        context: Context,
        wordUri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        val baseName = resolveDisplayName(context, wordUri, "Word_Document")
        onProgress("Reading Word document…")

        try {
            val rawBytes = context.contentResolver.openInputStream(wordUri)?.use { stream ->
                readBoundedBytes(stream, MAX_DOCX_XML_BYTES + MAX_DOCX_IMAGE_BYTES)
            } ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected Word file."))

            val isZip = rawBytes.size >= 4 &&
                rawBytes[0] == 0x50.toByte() &&
                rawBytes[1] == 0x4B.toByte()

            val blocks = mutableListOf<ParsedWordBlock>()
            val embeddedImages = mutableListOf<Bitmap>()

            if (isZip) {
                parseDocxArchive(rawBytes, blocks, embeddedImages)
            } else {
                // Plain text / fallback reader
                val plain = String(rawBytes, StandardCharsets.UTF_8)
                    .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), " ")
                    .trim()
                plain.lines().forEach { line ->
                    blocks.add(ParsedWordBlock(text = line.trimEnd()))
                }
            }

            if (blocks.all { it.text.isBlank() } && embeddedImages.isEmpty()) {
                return@withContext Result.failure(
                    IllegalStateException("No readable text or images found in this Word file. Please use a .docx file.")
                )
            }

            onProgress("Rendering paginated HD PDF…")
            val pdfFile = renderWordBlocksToPdf(
                context = context,
                baseName = baseName,
                blocks = blocks,
                embeddedImages = embeddedImages
            )
            embeddedImages.forEach { runCatching { it.recycle() } }

            val preview = blocks
                .mapNotNull { it.text.takeIf { t -> t.isNotBlank() } }
                .joinToString("\n")
                .take(500)

            Result.success(
                ConversionResult(
                    tool = ConversionTool.WORD_TO_PDF,
                    title = baseName,
                    outputFiles = listOf(pdfFile),
                    mimeType = "application/pdf",
                    summary = "Word document converted to print-ready HD PDF",
                    extractedPreviewText = preview
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Exports a single scanned image path with a specific .jpg or .jpeg extension at 97% HD quality.
     */
    suspend fun exportScanPageAsImage(
        context: Context,
        sourcePath: String,
        title: String,
        extension: String
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val bmp = ImageProcessor.decodeSampledBitmapFromFile(sourcePath)
                ?: return@withContext Result.failure(IllegalStateException("Unable to read scanned page."))
            val safeName = sanitizeBaseName(title)
            val cleanExt = if (extension.equals("jpeg", ignoreCase = true)) "jpeg" else "jpg"
            val outFile = File(getConvertDir(context), "${safeName}_${System.currentTimeMillis() % 10000}.$cleanExt")
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 97, out)
            }
            bmp.recycle()
            Result.success(outFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Compresses an existing PDF to a smaller file size suitable for portals/email while preserving legibility.
     */
    suspend fun compressPdf(
        context: Context,
        pdfUri: Uri,
        quality: PdfQuality = PdfQuality.PORTAL_SMALL,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        val baseName = resolveDisplayName(context, pdfUri, "Compressed_Document")
        val tempPdf = copyUriToTempFile(context, pdfUri, ".pdf")
            ?: return@withContext Result.failure(IllegalArgumentException("Unable to open selected PDF."))
        val originalBytes = tempPdf.length().coerceAtLeast(1L)
        val compressedPaths = mutableListOf<String>()

        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) return@withContext Result.failure(IllegalStateException("Selected PDF has no pages."))
                    val count = total.coerceAtMost(MAX_PDF_RENDER_PAGES)
                    val targetW = when (quality) {
                        PdfQuality.PORTAL_SMALL -> 900
                        PdfQuality.COMPACT -> 1200
                        PdfQuality.BALANCED -> 1500
                        PdfQuality.HIGH -> 1900
                    }
                    for (i in 0 until count) {
                        onProgress("Compressing page ${i + 1} of $count…")
                        renderer.openPage(i).use { page ->
                            val bmp = renderPdfPageScaled(page, targetW)
                            val imgFile = File(getConvertDir(context), "cmp_${System.currentTimeMillis()}_$i.jpg")
                            FileOutputStream(imgFile).use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, out)
                            }
                            bmp.recycle()
                            compressedPaths.add(imgFile.absolutePath)
                        }
                    }
                }
            }

            onProgress("Building compressed PDF…")
            val outPdf = PdfExporter.compileMultiPagePdf(
                context = context,
                imagePaths = compressedPaths,
                options = PdfCompileOptions(
                    title = "${baseName}_compressed",
                    pageSize = PdfPageSize.FIT_IMAGE,
                    quality = quality,
                    includePageNumbers = false
                )
            ) ?: return@withContext Result.failure(IllegalStateException("Failed to build compressed PDF."))

            val newBytes = outPdf.length()
            val reductionPct = (((originalBytes - newBytes).toDouble() / originalBytes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 99)
            val summary = if (newBytes < originalBytes) {
                "${formatBytesShort(originalBytes)} → ${formatBytesShort(newBytes)} ($reductionPct% smaller)"
            } else {
                "Optimized PDF ready (${formatBytesShort(newBytes)})"
            }

            Result.success(
                ConversionResult(
                    tool = ConversionTool.COMPRESS_PDF,
                    title = "${baseName}_compressed",
                    outputFiles = listOf(outPdf),
                    mimeType = "application/pdf",
                    summary = summary
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempPdf.delete() }
            compressedPaths.forEach { runCatching { File(it).delete() } }
        }
    }

    /**
     * Merges multiple PDF files into a single multi-page PDF.
     */
    suspend fun mergePdfs(
        context: Context,
        pdfUris: List<Uri>,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        if (pdfUris.size < 2) {
            return@withContext Result.failure(IllegalArgumentException("Please select at least 2 PDF files to merge."))
        }
        val renderedPaths = mutableListOf<String>()
        val tempSources = mutableListOf<File>()
        try {
            pdfUris.forEachIndexed { fileIdx, uri ->
                val temp = copyUriToTempFile(context, uri, "_m$fileIdx.pdf") ?: return@forEachIndexed
                tempSources.add(temp)
                ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount
                        for (p in 0 until count) {
                            if (renderedPaths.size >= MAX_PDF_RENDER_PAGES) break
                            onProgress("Reading PDF ${fileIdx + 1}/${pdfUris.size} • Page ${p + 1}…")
                            renderer.openPage(p).use { page ->
                                val bmp = renderPdfPageScaled(page, 1650)
                                val img = File(getConvertDir(context), "mrg_${System.currentTimeMillis()}_${renderedPaths.size}.jpg")
                                FileOutputStream(img).use { out ->
                                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                                }
                                bmp.recycle()
                                renderedPaths.add(img.absolutePath)
                            }
                        }
                    }
                }
            }
            if (renderedPaths.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Could not read pages from selected PDFs."))
            }
            val firstName = resolveDisplayName(context, pdfUris.first(), "Merged_PDF")
            val mergedTitle = "${firstName}_merged_${pdfUris.size}files"
            onProgress("Compiling merged PDF (${renderedPaths.size} pages)…")
            val mergedPdf = PdfExporter.compileMultiPagePdf(
                context = context,
                imagePaths = renderedPaths,
                options = PdfCompileOptions(
                    title = mergedTitle,
                    pageSize = PdfPageSize.FIT_IMAGE,
                    quality = PdfQuality.BALANCED,
                    includePageNumbers = false
                )
            ) ?: return@withContext Result.failure(IllegalStateException("Failed to create merged PDF."))

            Result.success(
                ConversionResult(
                    tool = ConversionTool.MERGE_PDF,
                    title = mergedTitle,
                    outputFiles = listOf(mergedPdf),
                    mimeType = "application/pdf",
                    summary = "Merged ${pdfUris.size} PDFs (${renderedPaths.size} pages total)"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempSources.forEach { runCatching { it.delete() } }
            renderedPaths.forEach { runCatching { File(it).delete() } }
        }
    }

    /**
     * Splits a PDF by extracting the requested 1-based page numbers/ranges (e.g. "1-2, 4").
     */
    suspend fun splitPdf(
        context: Context,
        pdfUri: Uri,
        pageRangeSpec: String,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        val baseName = resolveDisplayName(context, pdfUri, "Split_PDF")
        val tempPdf = copyUriToTempFile(context, pdfUri, ".pdf")
            ?: return@withContext Result.failure(IllegalArgumentException("Unable to read selected PDF."))
        val extractedPaths = mutableListOf<String>()

        try {
            ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val total = renderer.pageCount
                    if (total <= 0) return@withContext Result.failure(IllegalStateException("Selected PDF has no pages."))
                    val indices = parsePageRanges(pageRangeSpec, total)
                    if (indices.isEmpty()) {
                        return@withContext Result.failure(
                            IllegalArgumentException("Enter valid pages between 1 and $total (e.g. 1-2, 4).")
                        )
                    }
                    indices.forEachIndexed { pos, zeroIdx ->
                        onProgress("Extracting page ${zeroIdx + 1} (${pos + 1}/${indices.size})…")
                        renderer.openPage(zeroIdx).use { page ->
                            val bmp = renderPdfPageHighRes(page)
                            val img = File(getConvertDir(context), "spl_${System.currentTimeMillis()}_$pos.jpg")
                            FileOutputStream(img).use { out ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 94, out)
                            }
                            bmp.recycle()
                            extractedPaths.add(img.absolutePath)
                        }
                    }
                }
            }

            val splitTitle = "${baseName}_pages"
            onProgress("Saving extracted PDF (${extractedPaths.size} pages)…")
            val outPdf = PdfExporter.compileMultiPagePdf(
                context = context,
                imagePaths = extractedPaths,
                options = PdfCompileOptions(
                    title = splitTitle,
                    pageSize = PdfPageSize.FIT_IMAGE,
                    quality = PdfQuality.HIGH,
                    includePageNumbers = false
                )
            ) ?: return@withContext Result.failure(IllegalStateException("Failed to create split PDF."))

            Result.success(
                ConversionResult(
                    tool = ConversionTool.SPLIT_PDF,
                    title = splitTitle,
                    outputFiles = listOf(outPdf),
                    mimeType = "application/pdf",
                    summary = "Extracted ${extractedPaths.size} ${if (extractedPaths.size == 1) "page" else "pages"} into new PDF"
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { tempPdf.delete() }
            extractedPaths.forEach { runCatching { File(it).delete() } }
        }
    }

    private fun parsePageRanges(spec: String, totalPages: Int): List<Int> {
        val clean = spec.trim()
        if (clean.isEmpty()) return listOf(0)
        val result = linkedSetOf<Int>()
        clean.split(",", ";", " ").map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
            if (token.contains("-")) {
                val parts = token.split("-")
                val start = parts.getOrNull(0)?.trim()?.toIntOrNull()
                val end = parts.getOrNull(1)?.trim()?.toIntOrNull()
                if (start != null && end != null) {
                    val lo = minOf(start, end).coerceIn(1, totalPages)
                    val hi = maxOf(start, end).coerceIn(1, totalPages)
                    for (p in lo..hi) result.add(p - 1)
                }
            } else {
                val single = token.toIntOrNull()
                if (single != null && single in 1..totalPages) {
                    result.add(single - 1)
                }
            }
        }
        return result.toList()
    }

    private fun renderPdfPageScaled(page: PdfRenderer.Page, targetWidthPx: Int): Bitmap {
        val rawW = page.width.coerceAtLeast(1)
        val rawH = page.height.coerceAtLeast(1)
        val scale = (targetWidthPx.toFloat() / rawW.toFloat()).coerceIn(0.6f, 2.5f)
        val w = (rawW * scale).roundToInt().coerceIn(320, 2400)
        val h = (rawH * scale).roundToInt().coerceIn(320, 3200)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        return bitmap
    }

    private fun formatBytesShort(bytes: Long): String {
        val kb = bytes / 1024.0
        return if (kb >= 1024.0) String.format(java.util.Locale.US, "%.2f MB", kb / 1024.0)
        else String.format(java.util.Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    }

    fun shareConvertedFiles(
        context: Context,
        files: List<File>,
        mimeType: String,
        chooserTitle: String
    ) {
        if (files.isEmpty()) return
        if (files.size == 1) {
            PdfExporter.shareFile(context, files.first(), mimeType, chooserTitle)
            return
        }
        val uris = ArrayList(files.map { PdfExporter.getShareUri(context, it) })
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderPdfPageHighRes(page: PdfRenderer.Page): Bitmap {
        val rawW = page.width.coerceAtLeast(1)
        val rawH = page.height.coerceAtLeast(1)
        val scale = (TARGET_RENDER_WIDTH_PX.toFloat() / rawW.toFloat()).coerceIn(1.5f, 3.2f)
        val targetW = (rawW * scale).roundToInt().coerceAtMost(2800)
        val targetH = (rawH * scale).roundToInt().coerceAtMost(3800)

        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        return bitmap
    }

    private fun bundleFilesAsZip(context: Context, files: List<File>, zipName: String): File {
        val zipFile = File(getConvertDir(context), zipName)
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            files.forEach { file ->
                zos.putNextEntry(ZipEntry(file.name))
                FileInputStream(file).use { input -> input.copyTo(zos) }
                zos.closeEntry()
            }
        }
        return zipFile
    }

    private fun writeDocxFile(
        context: Context,
        baseName: String,
        documentTitle: String,
        pageTexts: List<String>
    ): File {
        val outFile = File(
            getConvertDir(context),
            "${baseName}_${System.currentTimeMillis() % 10000}.docx"
        )

        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

        val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

        val docRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:rPr>
      <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/>
      <w:sz w:val="22"/>
    </w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:basedOn w:val="Normal"/>
    <w:rPr>
      <w:b/>
      <w:color w:val="1D4ED8"/>
      <w:sz w:val="32"/>
    </w:rPr>
  </w:style>
</w:styles>"""

        val bodyBuilder = StringBuilder()
        // Title paragraph
        bodyBuilder.append(
            """<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t xml:space="preserve">${escapeXml(documentTitle)}</w:t></w:r></w:p>"""
        )

        pageTexts.forEachIndexed { pageIndex, rawPageText ->
            if (pageIndex > 0) {
                bodyBuilder.append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
            }
            if (pageTexts.size > 1) {
                bodyBuilder.append(
                    """<w:p><w:r><w:rPr><w:b/><w:color w:val="64748B"/><w:sz w:val="18"/></w:rPr><w:t xml:space="preserve">Page ${pageIndex + 1}</w:t></w:r></w:p>"""
                )
            }
            val lines = if (rawPageText.isBlank()) {
                listOf("[No readable text detected on page ${pageIndex + 1}]")
            } else {
                rawPageText.lines()
            }
            lines.forEach { line ->
                bodyBuilder.append(
                    """<w:p><w:r><w:t xml:space="preserve">${escapeXml(line)}</w:t></w:r></w:p>"""
                )
            }
        }

        val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
    $bodyBuilder
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/>
    </w:sectPr>
  </w:body>
</w:document>"""

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            fun addTextEntry(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
            addTextEntry("[Content_Types].xml", contentTypesXml)
            addTextEntry("_rels/.rels", rootRelsXml)
            addTextEntry("word/_rels/document.xml.rels", docRelsXml)
            addTextEntry("word/styles.xml", stylesXml)
            addTextEntry("word/document.xml", documentXml)
        }
        return outFile
    }

    private fun parseDocxArchive(
        zipBytes: ByteArray,
        outBlocks: MutableList<ParsedWordBlock>,
        outImages: MutableList<Bitmap>
    ) {
        var documentXmlBytes: ByteArray? = null
        var totalImageBytes = 0

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entries = 0
            while (entries < 200) {
                val entry = zis.nextEntry ?: break
                entries++
                val name = entry.name.replace('\\', '/')
                if (name.contains("..")) {
                    zis.closeEntry()
                    continue
                }
                if (name == "word/document.xml") {
                    documentXmlBytes = readBoundedBytes(zis, MAX_DOCX_XML_BYTES)
                } else if (name.startsWith("word/media/") &&
                    (name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) || name.endsWith(".png", true)) &&
                    outImages.size < 12 &&
                    totalImageBytes < MAX_DOCX_IMAGE_BYTES
                ) {
                    val imgBytes = readBoundedBytes(zis, 4 * 1024 * 1024)
                    totalImageBytes += imgBytes.size
                    val bmp = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size)
                    if (bmp != null) outImages.add(bmp)
                }
                zis.closeEntry()
            }
        }

        val xmlBytes = documentXmlBytes ?: return
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        }

        var inParagraph = false
        var currentText = StringBuilder()
        var isHeading1 = false
        var isHeading2 = false
        var paragraphHasBold = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    when (tag) {
                        "p" -> {
                            inParagraph = true
                            currentText = StringBuilder()
                            isHeading1 = false
                            isHeading2 = false
                            paragraphHasBold = false
                        }
                        "pStyle" -> {
                            val styleVal = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                                ?: ""
                            if (styleVal.equals("Heading1", true) || styleVal.equals("Title", true)) {
                                isHeading1 = true
                            } else if (styleVal.startsWith("Heading", true)) {
                                isHeading2 = true
                            }
                        }
                        "b" -> if (inParagraph) paragraphHasBold = true
                        "tab" -> if (inParagraph) currentText.append("    ")
                        "br", "cr" -> if (inParagraph) currentText.append("\n")
                        "t" -> if (inParagraph) {
                            currentText.append(parser.nextText())
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.substringAfter(':')
                    if (tag == "p" && inParagraph) {
                        val raw = currentText.toString()
                        raw.lines().forEach { subLine ->
                            outBlocks.add(
                                ParsedWordBlock(
                                    text = subLine,
                                    isHeading1 = isHeading1,
                                    isHeading2 = isHeading2,
                                    isBold = paragraphHasBold && !isHeading1 && !isHeading2
                                )
                            )
                        }
                        inParagraph = false
                    }
                }
            }
            event = parser.next()
        }
    }

    private fun renderWordBlocksToPdf(
        context: Context,
        baseName: String,
        blocks: List<ParsedWordBlock>,
        embeddedImages: List<Bitmap>
    ): File {
        val outFile = File(
            getConvertDir(context),
            "${baseName}_${System.currentTimeMillis() % 10000}.pdf"
        )
        val pageW = PdfPageSize.A4.widthPt
        val pageH = PdfPageSize.A4.heightPt
        val marginX = 110f
        val marginTop = 120f
        val marginBottom = 110f
        val maxTextW = pageW - marginX * 2f

        val heading1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 46f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val heading2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4ED8")
            textSize = 36f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 28f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }

        val pdf = PdfDocument()
        try {
            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            var canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            var y = marginTop

            fun startNextPage() {
                canvas.drawText("Page $pageNum", pageW / 2f, pageH - 42f, footerPaint)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                y = marginTop
            }

            blocks.forEach { block ->
                if (block.text.isBlank()) {
                    y += 26f
                    if (y > pageH - marginBottom) startNextPage()
                    return@forEach
                }

                val paint = when {
                    block.isHeading1 -> heading1Paint
                    block.isHeading2 -> heading2Paint
                    block.isBold -> boldPaint
                    else -> bodyPaint
                }
                val lineHeight = when {
                    block.isHeading1 -> 62f
                    block.isHeading2 -> 48f
                    else -> 40f
                }

                if (block.isHeading1 || block.isHeading2) {
                    y += 14f
                }

                val wrappedLines = wrapText(block.text, paint, maxTextW)
                wrappedLines.forEach { line ->
                    if (y + lineHeight > pageH - marginBottom) {
                        startNextPage()
                    }
                    canvas.drawText(line, marginX, y, paint)
                    y += lineHeight
                }
                y += 10f
            }

            // Render any embedded images from the Word document cleanly
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            embeddedImages.forEach { bmp ->
                val availW = maxTextW
                val maxImgH = (pageH - marginTop - marginBottom) * 0.72f
                val scale = minOf(availW / bmp.width.toFloat(), maxImgH / bmp.height.toFloat(), 1f)
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                if (y + drawH > pageH - marginBottom) {
                    startNextPage()
                }
                val left = (pageW - drawW) / 2f
                canvas.drawBitmap(bmp, null, RectF(left, y, left + drawW, y + drawH), imgPaint)
                y += drawH + 28f
            }

            canvas.drawText("Page $pageNum", pageW / 2f, pageH - 42f, footerPaint)
            pdf.finishPage(page)

            FileOutputStream(outFile).use { stream ->
                pdf.writeTo(stream)
            }
            return outFile
        } finally {
            pdf.close()
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        var remaining = text
        while (remaining.isNotEmpty()) {
            val count = paint.breakText(remaining, true, maxWidth, null)
            if (count <= 0) break
            if (count >= remaining.length) {
                result.add(remaining)
                break
            }
            var splitAt = count
            val lastSpace = remaining.substring(0, count).lastIndexOf(' ')
            if (lastSpace > count / 3) {
                splitAt = lastSpace
            }
            result.add(remaining.substring(0, splitAt).trimEnd())
            remaining = remaining.substring(splitAt).trimStart()
        }
        return result
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(chunk)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Selected file is too large to convert on-device.")
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toByteArray()
    }

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                '\t', '\n', '\r' -> sb.append(ch)
                else -> if (ch.code >= 0x20) sb.append(ch)
            }
        }
        return sb.toString()
    }
}
