package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.example.data.model.InvoiceMetadata
import com.example.data.model.ScanItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SmartDocumentProcessor {

    private val GSTIN_REGEX = Regex("\\b[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]\\b")
    private val INVOICE_NO_REGEX = Regex(
        "(?i)(?:invoice\\s*(?:no|number|#)|bill\\s*(?:no|#)|inv\\s*(?:no|#)|receipt\\s*(?:no|#))\\s*[:\\-.#]?\\s*([A-Z0-9][A-Z0-9\\-/_]{2,24})"
    )
    private val DATE_REGEX = Regex(
        "(?i)(?:date\\s*[:\\-]?\\s*)?(\\b\\d{1,2}[/\\-.]\\d{1,2}[/\\-.]\\d{2,4}\\b|\\b\\d{4}[/\\-.]\\d{1,2}[/\\-.]\\d{1,2}\\b|\\b\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\\s*,?\\s*\\d{2,4}\\b)"
    )
    private val TOTAL_REGEX = Regex(
        "(?i)(?:grand\\s*total|net\\s*payable|total\\s*amount|amount\\s*payable|balance\\s*due|invoice\\s*total|total)\\s*[:\\-]?\\s*(?:₹|Rs\\.?|INR|\\$|USD|€)?\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)"
    )
    private val CURRENCY_FALLBACK_REGEX = Regex(
        "(?:₹|Rs\\.?|INR|\\$)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)"
    )

    /**
     * Parses OCR text from an invoice or receipt into structured editable fields:
     * Vendor Name, Invoice Number, Date, GSTIN, and Total Amount.
     */
    fun parseInvoiceMetadata(ocrText: String): InvoiceMetadata {
        if (ocrText.isBlank()) return InvoiceMetadata()
        val lines = ocrText.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val gstin = GSTIN_REGEX.find(ocrText.uppercase(Locale.US))?.value.orEmpty()

        val invoiceNo = INVOICE_NO_REGEX.find(ocrText)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val date = DATE_REGEX.find(ocrText)?.groupValues?.getOrNull(1)?.trim().orEmpty()

        val totalMatches = TOTAL_REGEX.findAll(ocrText).toList()
        val total = totalMatches.lastOrNull()?.groupValues?.getOrNull(1)?.trim()
            ?: CURRENCY_FALLBACK_REGEX.findAll(ocrText)
                .mapNotNull { m ->
                    val raw = m.groupValues[1]
                    val num = raw.replace(",", "").toDoubleOrNull()
                    if (num != null) raw to num else null
                }
                .maxByOrNull { it.second }?.first.orEmpty()

        val skipHeaders = setOf(
            "tax invoice", "invoice", "receipt", "cash memo", "bill of supply",
            "original for recipient", "duplicate for transporter", "gst invoice", "estimate"
        )
        val vendorName = lines.firstOrNull { line ->
            val lower = line.lowercase(Locale.US)
            line.length in 3..64 &&
                lower !in skipHeaders &&
                !lower.startsWith("gstin") &&
                !lower.startsWith("invoice") &&
                !lower.startsWith("date") &&
                !lower.startsWith("phone") &&
                !lower.startsWith("tel") &&
                line.any { it.isLetter() }
        }.orEmpty()

        return InvoiceMetadata(
            vendorName = vendorName,
            invoiceNumber = invoiceNo,
            invoiceDate = date,
            gstin = gstin,
            totalAmount = total
        )
    }

    /**
     * Composes a crisp A4 HD KYC sheet pairing Front & Back ID/Passport scans onto one page
     * with subtle card frames, captions, and a customizable KYC verification stamp.
     */
    fun composeIdKycA4Sheet(
        front: Bitmap,
        back: Bitmap,
        stampText: String = "For KYC verification only"
    ): Bitmap {
        val pageW = 1654
        val pageH = 2339
        val out = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 42f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 24f
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(16f, 12f), 0f)
        }
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        canvas.drawText("IDENTITY / KYC DOCUMENT SHEET", pageW / 2f, 118f, headerPaint)
        canvas.drawText("Scanned on $dateStr • PDF Scaner HD", pageW / 2f, 158f, subHeaderPaint)

        val cardBoxW = 1220f
        val cardBoxH = 770f
        val left = (pageW - cardBoxW) / 2f

        // Front side card
        val frontTop = 240f
        canvas.drawText("FRONT SIDE", pageW / 2f, frontTop - 22f, labelPaint)
        drawFittedCard(canvas, front, RectF(left, frontTop, left + cardBoxW, frontTop + cardBoxH), bmpPaint, framePaint)

        // Dashed fold/cut guide
        val midY = frontTop + cardBoxH + 100f
        canvas.drawLine(140f, midY, pageW - 140f, midY, dividerPaint)

        // Back side card
        val backTop = midY + 95f
        canvas.drawText("BACK SIDE", pageW / 2f, backTop - 22f, labelPaint)
        drawFittedCard(canvas, back, RectF(left, backTop, left + cardBoxW, backTop + cardBoxH), bmpPaint, framePaint)

        // KYC Stamp overlay + footer verification box
        val cleanStamp = stampText.trim()
        if (cleanStamp.isNotEmpty()) {
            // Diagonal translucent security stamp across center
            val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(128, 185, 28, 28)
                textSize = 44f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            val stampBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(120, 185, 28, 28)
                style = Paint.Style.STROKE
                strokeWidth = 5f
            }
            canvas.save()
            canvas.translate(pageW / 2f, midY)
            canvas.rotate(-14f)
            val stampTextW = stampPaint.measureText(cleanStamp).coerceIn(480f, 1180f)
            val padX = 48f
            val boxRect = RectF(-stampTextW / 2f - padX, -58f, stampTextW / 2f + padX, 54f)
            canvas.drawRoundRect(boxRect, 14f, 14f, stampBorderPaint)
            canvas.drawText(cleanStamp.uppercase(Locale.US), 0f, 4f, stampPaint)
            val dateStampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(145, 185, 28, 28)
                textSize = 24f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("DATE: $dateStr", 0f, 38f, dateStampPaint)
            canvas.restore()

            // Crisp footer declaration
            val footerStampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#991B1B")
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "$cleanStamp  •  $dateStr",
                pageW / 2f,
                pageH - 96f,
                footerStampPaint
            )
        }

        return out
    }

    private fun drawFittedCard(
        canvas: Canvas,
        bitmap: Bitmap,
        box: RectF,
        bmpPaint: Paint,
        framePaint: Paint
    ) {
        val innerPad = 18f
        val availW = box.width() - innerPad * 2f
        val availH = box.height() - innerPad * 2f
        val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val dx = box.left + (box.width() - drawW) / 2f
        val dy = box.top + (box.height() - drawH) / 2f
        canvas.drawRoundRect(box, 20f, 20f, framePaint)
        canvas.drawBitmap(bitmap, null, RectF(dx, dy, dx + drawW, dy + drawH), bmpPaint)
    }

    /**
     * Splits a two-page open book spread cleanly along the vertical center spine into
     * Left and Right separate flat pages.
     */
    fun splitBookSpread(spread: Bitmap): Pair<Bitmap, Bitmap> {
        val w = spread.width.coerceAtLeast(4)
        val h = spread.height.coerceAtLeast(4)
        val mid = w / 2
        val spineTrim = (w * 0.01f).toInt().coerceIn(0, 12)
        val leftW = (mid - spineTrim).coerceAtLeast(1)
        val rightX = (mid + spineTrim).coerceAtMost(w - 1)
        val rightW = (w - rightX).coerceAtLeast(1)

        val leftPage = Bitmap.createBitmap(spread, 0, 0, leftW, h)
        val rightPage = Bitmap.createBitmap(spread, rightX, 0, rightW, h)
        return leftPage to rightPage
    }

    /**
     * Exports structured Invoice / Receipt scans to a UTF-8 CSV spreadsheet for accounting/WhatsApp/Drive.
     */
    suspend fun exportInvoicesToCsv(context: Context, scans: List<ScanItem>): File =
        withContext(Dispatchers.IO) {
            val outDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val outFile = File(outDir, "PDF_Scaner_Invoices_$stamp.csv")
            val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)

            val sb = StringBuilder()
            sb.appendLine("Title,Folder,Vendor Name,Invoice Number,Invoice Date,GSTIN,Total Amount,Scanned On")
            scans.forEach { item ->
                val inv = item.invoice
                val row = listOf(
                    item.title,
                    item.folderName,
                    inv.vendorName,
                    inv.invoiceNumber,
                    inv.invoiceDate,
                    inv.gstin,
                    inv.totalAmount,
                    df.format(Date(item.createdAt))
                ).joinToString(",") { csvEscape(it) }
                sb.appendLine(row)
            }
            FileOutputStream(outFile).use { it.write(sb.toString().toByteArray(StandardCharsets.UTF_8)) }
            outFile
        }

    /**
     * Exports scanned barcodes & QR codes (including EAN-13, UPC-A, Code 128 stock counts) to CSV.
     */
    suspend fun exportBarcodesToCsv(context: Context, scans: List<ScanItem>): File =
        withContext(Dispatchers.IO) {
            val outDir = File(context.cacheDir, "converted").apply { if (!exists()) mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
            val outFile = File(outDir, "PDF_Scaner_Barcodes_$stamp.csv")
            val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)

            // Group identical barcodes to provide stock count alongside individual records
            val counts = scans.groupingBy { it.qrRawValue }.eachCount()
            val sb = StringBuilder()
            sb.appendLine("Code Value,Format,Category,Scan Count,Label,Folder,Last Scanned")
            scans.distinctBy { it.qrRawValue }.forEach { item ->
                val row = listOf(
                    item.qrRawValue,
                    item.qrFormat.ifBlank { "Barcode" },
                    item.qrType.label,
                    (counts[item.qrRawValue] ?: 1).toString(),
                    item.title,
                    item.folderName,
                    df.format(Date(item.createdAt))
                ).joinToString(",") { csvEscape(it) }
                sb.appendLine(row)
            }
            FileOutputStream(outFile).use { it.write(sb.toString().toByteArray(StandardCharsets.UTF_8)) }
            outFile
        }

    private fun csvEscape(value: String): String {
        val clean = value.replace("\r", " ").replace("\n", " ").trim()
        val needsQuote = clean.contains(',') || clean.contains('"') || clean.contains('\n')
        return if (needsQuote) "\"${clean.replace("\"", "\"\"")}\"" else clean
    }
}
