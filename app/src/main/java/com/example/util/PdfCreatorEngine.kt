package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class PdfTemplate(
    val label: String,
    val defaultTitle: String,
    val defaultSubtitle: String,
    val defaultBody: String
) {
    BLANK(
        label = "Blank",
        defaultTitle = "New Document",
        defaultSubtitle = "",
        defaultBody = ""
    ),
    LETTER(
        label = "Application",
        defaultTitle = "Formal Application",
        defaultSubtitle = "Subject: Request for Approval",
        defaultBody = "To,\nThe Manager / Principal,\n\nRespected Sir/Madam,\n\nI am writing to respectfully submit this application regarding the subject mentioned above. Kindly review the details and grant your approval at your earliest convenience.\n\nThank you for your time and consideration.\n\nYours sincerely,\n[Your Name]\n[Phone Number]"
    ),
    INVOICE(
        label = "GST Bill",
        defaultTitle = "TAX INVOICE",
        defaultSubtitle = "Invoice #INV-2026-001 • GSTIN: 27XXXXX0000X1Z5",
        defaultBody = "Billed To:\nCustomer Name & Address\n\nItem Description                   Qty     Rate        Amount\n----------------------------------------------------------------\n1. Consulting / Service Charges     1     ₹2,500      ₹2,500\n2. Processing & Documentation       1       ₹500        ₹500\n----------------------------------------------------------------\nSubtotal:                                             ₹3,000\nGST (18%):                                              ₹540\nGrand Total:                                          ₹3,540\n\nPayment Terms: Due within 7 days via UPI / Bank Transfer.\nThank you for your business!"
    ),
    RESUME(
        label = "Bio-Data",
        defaultTitle = "CURRICULUM VITAE",
        defaultSubtitle = "Email: name@example.com • Phone: +91 98765 43210",
        defaultBody = "PROFILE SUMMARY\nDedicated and detail-oriented professional with strong communication, problem-solving, and project execution skills.\n\nEXPERIENCE\n• Senior Executive — ABC Enterprises (2023 – Present)\n  Managed client deliverables, reporting, and cross-team coordination.\n\nEDUCATION\n• Bachelor's Degree — University Name (2019 – 2022)\n\nKEY SKILLS\n• Document Management • Accounting & Billing • MS Office • Team Leadership"
    ),
    NOTES(
        label = "Notes",
        defaultTitle = "Meeting & Study Notes",
        defaultSubtitle = "Key Decisions & Action Items",
        defaultBody = "AGENDA\n1. Project timeline & milestone review\n2. Budget allocation and vendor approvals\n3. Next steps & owners\n\nKEY HIGHLIGHTS\n• Finalize document templates and review feedback by Friday.\n• Share signed copies with stakeholders via PDF Scaner.\n\nACTION ITEMS\n[ ] Confirm delivery schedule\n[ ] Prepare monthly summary sheet"
    )
}

enum class PdfPageStyle(val label: String) {
    CLEAN_WHITE("Clean White"),
    LETTERHEAD("Letterhead"),
    RULED("Ruled Paper"),
    GRID("Grid Paper")
}

/**
 * Renders brand-new high-resolution A4 (1654×2339) PDF pages from user text, templates,
 * page styles, and optional saved E-Signatures, returning saved scan image paths.
 */
object PdfCreatorEngine {

    private const val PAGE_W = 1654
    private const val PAGE_H = 2339
    private const val MARGIN_X = 140f
    private const val TOP_MARGIN = 150f
    private const val BOTTOM_MARGIN = 165f

    suspend fun renderNewPdfPages(
        context: Context,
        title: String,
        subtitle: String,
        bodyText: String,
        pageStyle: PdfPageStyle,
        signaturePath: String?
    ): List<String> = withContext(Dispatchers.Default) {
        val safeTitle = title.trim().ifEmpty { "New Document" }
        val dateStamp = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
        val effectiveSubtitle = subtitle.trim().ifEmpty { dateStamp }

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 62f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 34f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 38f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val maxTextWidth = PAGE_W - MARGIN_X * 2f
        val lineHeight = 58f
        val wrappedLines = wrapParagraphs(bodyText, bodyPaint, maxTextWidth)

        // Paginate lines across as many A4 pages as needed
        val pagesLines = mutableListOf<List<String>>()
        var index = 0
        var pageNum = 0
        while (index < wrappedLines.size || pagesLines.isEmpty()) {
            val startY = if (pageNum == 0) 390f else TOP_MARGIN + 40f
            val availableH = PAGE_H - BOTTOM_MARGIN - startY - if (index == wrappedLines.size) 0f else 10f
            val maxLines = (availableH / lineHeight).toInt().coerceAtLeast(8)
            val end = (index + maxLines).coerceAtMost(wrappedLines.size)
            pagesLines.add(wrappedLines.subList(index, end))
            index = end
            pageNum++
            if (pagesLines.size >= 25) break
        }

        // If signature is included and the last page is very full, add breathing room
        val sigBitmap = signaturePath?.takeIf { File(it).exists() }?.let {
            runCatching { BitmapFactory.decodeFile(it) }.getOrNull()
        }

        val savedPaths = mutableListOf<String>()
        try {
            pagesLines.forEachIndexed { idx, lines ->
                val bmp = Bitmap.createBitmap(PAGE_W, PAGE_H, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                drawPageBackground(canvas, pageStyle, idx == 0, lineHeight)

                var y = TOP_MARGIN
                if (idx == 0) {
                    if (pageStyle == PdfPageStyle.LETTERHEAD) {
                        y += 45f
                    }
                    canvas.drawText(safeTitle.take(48), MARGIN_X, y + 48f, titlePaint)
                    y += 88f
                    canvas.drawText(effectiveSubtitle.take(76), MARGIN_X, y + 26f, subtitlePaint)
                    y += 56f
                    val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = if (pageStyle == PdfPageStyle.LETTERHEAD) Color.parseColor("#2563EB") else Color.parseColor("#CBD5E1")
                        strokeWidth = if (pageStyle == PdfPageStyle.LETTERHEAD) 4f else 2f
                    }
                    canvas.drawLine(MARGIN_X, y, PAGE_W - MARGIN_X, y, dividerPaint)
                    y += 66f
                } else {
                    y = TOP_MARGIN + 40f
                }

                lines.forEach { line ->
                    canvas.drawText(line, MARGIN_X, y, bodyPaint)
                    y += lineHeight
                }

                // Place optional E-Signature cleanly on the last page
                if (idx == pagesLines.lastIndex && sigBitmap != null) {
                    val sigW = 420f
                    val aspect = sigBitmap.height.toFloat() / sigBitmap.width.toFloat().coerceAtLeast(1f)
                    val sigH = (sigW * aspect).coerceIn(110f, 220f)
                    val sigLeft = PAGE_W - MARGIN_X - sigW
                    val sigTop = (y + 36f).coerceIn(y + 12f, PAGE_H - BOTTOM_MARGIN - sigH - 60f)
                    val dst = RectF(sigLeft, sigTop, sigLeft + sigW, sigTop + sigH)
                    canvas.drawBitmap(sigBitmap, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))

                    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#94A3B8")
                        strokeWidth = 2f
                    }
                    canvas.drawLine(sigLeft, sigTop + sigH + 8f, sigLeft + sigW, sigTop + sigH + 8f, linePaint)
                    canvas.drawText("Authorized Signature", sigLeft + 40f, sigTop + sigH + 40f, footerPaint)
                }

                // Footer
                val footerText = "Page ${idx + 1} of ${pagesLines.size}  •  $dateStamp"
                val footerWidth = footerPaint.measureText(footerText)
                canvas.drawText(footerText, (PAGE_W - footerWidth) / 2f, PAGE_H - 72f, footerPaint)

                val savedPath = ImageProcessor.saveBitmapToScans(context, bmp, prefix = "newpdf")
                bmp.recycle()
                savedPaths.add(savedPath)
            }
        } finally {
            sigBitmap?.recycle()
        }
        savedPaths
    }

    private fun drawPageBackground(
        canvas: Canvas,
        style: PdfPageStyle,
        isFirstPage: Boolean,
        lineHeight: Float
    ) {
        canvas.drawColor(Color.WHITE)
        when (style) {
            PdfPageStyle.CLEAN_WHITE -> Unit
            PdfPageStyle.LETTERHEAD -> {
                if (isFirstPage) {
                    val topBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#1D4ED8")
                    }
                    canvas.drawRect(0f, 0f, PAGE_W.toFloat(), 36f, topBar)
                    val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#10B981")
                    }
                    canvas.drawRect(0f, 36f, PAGE_W * 0.35f, 48f, accentBar)
                }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E2E8F0")
                    this.style = Paint.Style.STROKE
                    strokeWidth = 3f
                }
                canvas.drawRect(60f, 70f, PAGE_W - 60f, PAGE_H - 55f, border)
            }
            PdfPageStyle.RULED -> {
                val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#E2E8F0")
                    strokeWidth = 2f
                }
                var y = 390f
                while (y < PAGE_H - BOTTOM_MARGIN) {
                    canvas.drawLine(MARGIN_X - 20f, y + 12f, PAGE_W - MARGIN_X + 20f, y + 12f, rulePaint)
                    y += lineHeight
                }
                val marginLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#FECACA")
                    strokeWidth = 3f
                }
                canvas.drawLine(MARGIN_X - 30f, 90f, MARGIN_X - 30f, PAGE_H - 90f, marginLine)
            }
            PdfPageStyle.GRID -> {
                val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#EFF6FF")
                    strokeWidth = 2f
                }
                val step = 58f
                var x = step
                while (x < PAGE_W) {
                    canvas.drawLine(x, 0f, x, PAGE_H.toFloat(), gridPaint)
                    x += step
                }
                var y = step
                while (y < PAGE_H) {
                    canvas.drawLine(0f, y, PAGE_W.toFloat(), y, gridPaint)
                    y += step
                }
            }
        }
    }

    private fun wrapParagraphs(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        text.replace("\r\n", "\n").split("\n").forEach { rawLine ->
            if (rawLine.isBlank()) {
                result.add("")
                return@forEach
            }
            val words = rawLine.split(" ")
            val current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.clear()
                    current.append(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                    // Break ultra-long unbroken tokens safely
                    if (paint.measureText(word) > maxWidth) {
                        var start = 0
                        while (start < word.length) {
                            val count = paint.breakText(word, start, word.length, true, maxWidth, null)
                                .coerceAtLeast(1)
                            result.add(word.substring(start, (start + count).coerceAtMost(word.length)))
                            start += count
                        }
                    } else {
                        current.append(word)
                    }
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString())
            }
        }
        return result
    }
}
