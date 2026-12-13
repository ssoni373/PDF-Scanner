package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates real OpenXML Microsoft Excel (.xlsx) and PowerPoint (.pptx) files from PDFs or scanned pages.
 */
object OfficeFormatExporters {

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val MIME_PPTX = "application/vnd.openxmlformats-officedocument.presentationml.presentation"

    suspend fun convertPdfToExcel(
        context: Context,
        pdfUri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = resolveDisplayName(context, pdfUri, "PDF_Sheet")
            val tempPdf = copyUriToTempFile(context, pdfUri, "xlsx_src.pdf")
                ?: error("Unable to open selected PDF file")
            try {
                val pfd = ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val sheets = mutableListOf<Pair<String, List<List<String>>>>()
                val preview = StringBuilder()

                try {
                    val count = renderer.pageCount.coerceAtMost(20)
                    if (count <= 0) error("Selected PDF has no pages")
                    for (i in 0 until count) {
                        onProgress("Extracting table data from page ${i + 1} of $count…")
                        val page = renderer.openPage(i)
                        val bmp = renderPageHighRes(page, maxDim = 2000)
                        page.close()
                        val text = try {
                            MlKitHelper.recognizeTextFromBitmap(bmp)
                        } finally {
                            bmp.recycle()
                        }
                        val rows = parseLinesIntoSpreadsheetRows(text)
                        sheets.add("Page_${i + 1}" to rows)
                        if (text.isNotBlank() && preview.length < 500) {
                            preview.appendLine(text.take(250))
                        }
                    }
                } finally {
                    renderer.close()
                    pfd.close()
                }

                onProgress("Building Excel (.xlsx) workbook…")
                val outDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
                val outFile = File(outDir, "${baseName}_${System.currentTimeMillis() % 10000}.xlsx")
                writeXlsxWorkbook(outFile, sheets)

                ConversionResult(
                    tool = ConversionTool.PDF_TO_EXCEL,
                    title = baseName,
                    outputFiles = listOf(outFile),
                    mimeType = MIME_XLSX,
                    summary = "Converted ${sheets.size} ${if (sheets.size == 1) "page" else "pages"} into Excel (.xlsx)",
                    extractedPreviewText = preview.toString().trim()
                )
            } finally {
                runCatching { tempPdf.delete() }
            }
        }
    }

    suspend fun convertScanToExcel(
        context: Context,
        title: String,
        imagePaths: List<String>,
        existingText: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val sheets = mutableListOf<Pair<String, List<List<String>>>>()
            if (imagePaths.isNotEmpty()) {
                imagePaths.forEachIndexed { idx, path ->
                    val bmp = ImageProcessor.decodeSampledBitmapFromFile(path)
                    val ocr = if (bmp != null) {
                        try {
                            MlKitHelper.recognizeTextFromBitmap(bmp)
                        } finally {
                            bmp.recycle()
                        }
                    } else {
                        ""
                    }
                    val text = ocr.ifBlank { if (idx == 0) existingText else "" }
                    sheets.add("Page_${idx + 1}" to parseLinesIntoSpreadsheetRows(text))
                }
            } else {
                sheets.add("Sheet1" to parseLinesIntoSpreadsheetRows(existingText))
            }
            val safe = sanitizeName(title, "Scan_Sheet")
            val outDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
            val outFile = File(outDir, "${safe}_${System.currentTimeMillis() % 10000}.xlsx")
            writeXlsxWorkbook(outFile, sheets)
            outFile
        }
    }

    suspend fun convertPdfToPowerPoint(
        context: Context,
        pdfUri: Uri,
        onProgress: (String) -> Unit = {}
    ): Result<ConversionResult> = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = resolveDisplayName(context, pdfUri, "PDF_Slides")
            val tempPdf = copyUriToTempFile(context, pdfUri, "pptx_src.pdf")
                ?: error("Unable to open selected PDF file")
            try {
                val pfd = ParcelFileDescriptor.open(tempPdf, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                val slideJpegs = mutableListOf<ByteArray>()
                try {
                    val count = renderer.pageCount.coerceAtMost(30)
                    if (count <= 0) error("Selected PDF has no pages")
                    for (i in 0 until count) {
                        onProgress("Rendering slide ${i + 1} of $count…")
                        val page = renderer.openPage(i)
                        val raw = renderPageHighRes(page, maxDim = 1800)
                        page.close()
                        val slideBmp = fitIntoWidescreenSlide(raw)
                        raw.recycle()
                        val baos = ByteArrayOutputStream()
                        slideBmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                        slideBmp.recycle()
                        slideJpegs.add(baos.toByteArray())
                    }
                } finally {
                    renderer.close()
                    pfd.close()
                }

                onProgress("Packaging PowerPoint (.pptx) deck…")
                val outDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
                val outFile = File(outDir, "${baseName}_${System.currentTimeMillis() % 10000}.pptx")
                writePptxPresentation(outFile, slideJpegs)

                ConversionResult(
                    tool = ConversionTool.PDF_TO_PPT,
                    title = baseName,
                    outputFiles = listOf(outFile),
                    mimeType = MIME_PPTX,
                    summary = "Built ${slideJpegs.size}-slide HD PowerPoint (.pptx)"
                )
            } finally {
                runCatching { tempPdf.delete() }
            }
        }
    }

    suspend fun convertScanToPowerPoint(
        context: Context,
        title: String,
        imagePaths: List<String>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (imagePaths.isEmpty()) error("No scanned pages to build presentation")
            val slides = mutableListOf<ByteArray>()
            imagePaths.forEach { path ->
                val bmp = ImageProcessor.decodeSampledBitmapFromFile(path) ?: return@forEach
                val slideBmp = fitIntoWidescreenSlide(bmp)
                bmp.recycle()
                val baos = ByteArrayOutputStream()
                slideBmp.compress(Bitmap.CompressFormat.JPEG, 90, baos)
                slideBmp.recycle()
                slides.add(baos.toByteArray())
            }
            if (slides.isEmpty()) error("Unable to render scan pages")
            val safe = sanitizeName(title, "Scan_Slides")
            val outDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
            val outFile = File(outDir, "${safe}_${System.currentTimeMillis() % 10000}.pptx")
            writePptxPresentation(outFile, slides)
            outFile
        }
    }

    private fun parseLinesIntoSpreadsheetRows(text: String): List<List<String>> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return listOf(listOf("No text extracted from this page"))
        return lines.map { line ->
            val cols = when {
                line.contains('\t') -> line.split('\t')
                line.contains('|') -> line.split('|')
                line.contains("  ") -> line.split(Regex("\\s{2,}"))
                line.contains(':') && line.indexOf(':') in 2..28 -> {
                    val idx = line.indexOf(':')
                    listOf(line.substring(0, idx).trim(), line.substring(idx + 1).trim())
                }
                else -> listOf(line)
            }
            cols.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(line) }
        }
    }

    private fun writeXlsxWorkbook(outFile: File, sheets: List<Pair<String, List<List<String>>>>) {
        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            val sheetOverrides = sheets.indices.joinToString("\n") { i ->
                """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            zip.putUtf8(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
$sheetOverrides
</Types>"""
            )
            zip.putUtf8(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            val sheetEntries = sheets.mapIndexed { i, (name, _) ->
                """    <sheet name="${xmlEscape(name.take(30))}" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("\n")
            zip.putUtf8(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetEntries
  </sheets>
</workbook>"""
            )
            val relEntries = sheets.indices.joinToString("\n") { i ->
                """  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
            }
            zip.putUtf8(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$relEntries
  <Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
            zip.putUtf8(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts>
  <fills count="1"><fill><patternFill patternType="none"/></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs>
</styleSheet>"""
            )
            sheets.forEachIndexed { idx, (_, rows) ->
                val rowsXml = StringBuilder()
                rows.forEachIndexed { rIdx, cols ->
                    val rowNum = rIdx + 1
                    rowsXml.append("    <row r=\"$rowNum\">")
                    cols.forEachIndexed { cIdx, value ->
                        val ref = "${colLetters(cIdx)}$rowNum"
                        val numeric = value.replace(",", "").toDoubleOrNull()
                        if (numeric != null && !value.startsWith("0") && value.length <= 12) {
                            rowsXml.append("<c r=\"$ref\"><v>$numeric</v></c>")
                        } else {
                            rowsXml.append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${xmlEscape(value)}</t></is></c>")
                        }
                    }
                    rowsXml.appendLine("</row>")
                }
                zip.putUtf8(
                    "xl/worksheets/sheet${idx + 1}.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
$rowsXml  </sheetData>
</worksheet>"""
                )
            }
        }
    }

    private fun writePptxPresentation(outFile: File, slideJpegs: List<ByteArray>) {
        // Widescreen 16:9 slide in EMUs (12192000 x 6858000)
        val cx = 12192000L
        val cy = 6858000L
        ZipOutputStream(FileOutputStream(outFile)).use { zip ->
            val slideOverrides = slideJpegs.indices.joinToString("\n") { i ->
                """  <Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
            }
            zip.putUtf8(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
$slideOverrides
</Types>"""
            )
            zip.putUtf8(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""
            )
            val sldIdLst = slideJpegs.indices.joinToString("\n") { i ->
                """    <p:sldId id="${256 + i}" r:id="rId${i + 2}"/>"""
            }
            zip.putUtf8(
                "ppt/presentation.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
  <p:sldIdLst>
$sldIdLst
  </p:sldIdLst>
  <p:sldSz cx="$cx" cy="$cy"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""
            )
            val slideRels = slideJpegs.indices.joinToString("\n") { i ->
                """  <Relationship Id="rId${i + 2}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>"""
            }
            zip.putUtf8(
                "ppt/_rels/presentation.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
$slideRels
</Relationships>"""
            )
            zip.putUtf8(
                "ppt/slideMasters/slideMaster1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""
            )
            zip.putUtf8(
                "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
</Relationships>"""
            )
            zip.putUtf8(
                "ppt/slideLayouts/slideLayout1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
  <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
</p:sldLayout>"""
            )
            zip.putUtf8(
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""
            )

            slideJpegs.forEachIndexed { i, jpegBytes ->
                val num = i + 1
                zip.putNextEntry(ZipEntry("ppt/media/image$num.jpg"))
                zip.write(jpegBytes)
                zip.closeEntry()

                zip.putUtf8(
                    "ppt/slides/_rels/slide$num.xml.rels",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image$num.jpg"/>
</Relationships>"""
                )
                zip.putUtf8(
                    "ppt/slides/slide$num.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:pic>
        <p:nvPicPr><p:cNvPr id="2" name="SlideImage$num"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr>
        <p:blipFill><a:blip r:embed="rId2"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
        <p:spPr>
          <a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>
          <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
        </p:spPr>
      </p:pic>
    </p:spTree>
  </p:cSld>
</p:sld>"""
                )
            }
        }
    }

    private fun fitIntoWidescreenSlide(src: Bitmap): Bitmap {
        val w = 1600
        val h = 900
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        val scale = minOf((w - 48f) / src.width.toFloat(), (h - 48f) / src.height.toFloat())
        val dw = src.width * scale
        val dh = src.height * scale
        val left = (w - dw) / 2f
        val top = (h - dh) / 2f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(src, null, RectF(left, top, left + dw, top + dh), paint)
        return out
    }

    private fun renderPageHighRes(page: PdfRenderer.Page, maxDim: Int): Bitmap {
        val scale = minOf(maxDim.toFloat() / page.width.coerceAtLeast(1), maxDim.toFloat() / page.height.coerceAtLeast(1))
            .coerceIn(1f, 3.2f)
        val w = (page.width * scale).toInt().coerceAtLeast(400)
        val h = (page.height * scale).toInt().coerceAtLeast(400)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        return bmp
    }

    private fun colLetters(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun ZipOutputStream.putUtf8(entryName: String, content: String) {
        putNextEntry(ZipEntry(entryName))
        write(content.toByteArray(StandardCharsets.UTF_8))
        closeEntry()
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, filename: String): File? {
        return runCatching {
            val out = File(context.cacheDir, filename)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(out).use { output -> input.copyTo(output) }
            } ?: return null
            out
        }.getOrNull()
    }

    private fun resolveDisplayName(context: Context, uri: Uri, fallback: String): String {
        var name = fallback
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val raw = c.getString(idx)
                        if (!raw.isNullOrBlank()) name = raw.substringBeforeLast('.')
                    }
                }
            }
        }
        return sanitizeName(name, fallback)
    }

    private fun sanitizeName(name: String, fallback: String): String =
        name.replace(Regex("[^a-zA-Z0-9._-]"), "_").trim('_').ifEmpty { fallback }.take(40)
}
