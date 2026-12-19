package com.example.export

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
import android.net.Uri
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.LedgerEntry
import com.example.util.DateUtil
import com.example.util.KhataStrings
import com.example.util.MoneyUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val extension: String, val mimeType: String) {
    EXCEL("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    PDF("pdf", "application/pdf"),
    JPG("jpg", "image/jpeg"),
    JSON("json", "application/json"),
}

data class ExportResult(
    val file: File,
    val uri: Uri,
    val format: ExportFormat,
    val fileName: String,
)

object ReportExporter {

    private fun ensureExportDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun fileToResult(context: Context, file: File, format: ExportFormat): ExportResult {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return ExportResult(file = file, uri = uri, format = format, fileName = file.name)
    }

    private fun loadTypeface(context: Context): Typeface {
        return ResourcesCompat.getFont(context, R.font.noto_sans_bengali) ?: Typeface.DEFAULT
    }

    private fun loadLogoBitmap(context: Context): Bitmap? {
        return BitmapFactory.decodeResource(context.resources, R.drawable.logo)
    }

    suspend fun exportJson(context: Context, jsonContent: String, fileName: String): ExportResult =
        withContext(Dispatchers.IO) {
            val outFile = File(ensureExportDir(context), fileName)
            outFile.writeText(jsonContent, Charsets.UTF_8)
            fileToResult(context, outFile, ExportFormat.JSON)
        }

    suspend fun exportPdf(
        context: Context,
        entries: List<LedgerEntry>,
        title: String,
        strings: KhataStrings,
        fileName: String,
    ): ExportResult = withContext(Dispatchers.IO) {
        val outFile = File(ensureExportDir(context), fileName)
        val typeface = loadTypeface(context)
        val boldTypeface = Typeface.create(typeface, Typeface.BOLD)
        val logo = loadLogoBitmap(context)

        val totalInc = entries.filter { it.type == "income" }.sumOf { it.amount }
        val totalExp = entries.filter { it.type == "expense" }.sumOf { it.amount }
        val balance = totalInc - totalExp
        val hasNote = entries.any { it.note.isNotBlank() }

        val pageWidth = 595
        val pageHeight = 842
        val margin = 28f
        val contentWidth = pageWidth - margin * 2

        val pdf = PdfDocument()
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        val bgHeaderPaint = Paint().apply { color = Color.parseColor("#0F2547") }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5C767")
            this.typeface = boldTypeface
            textSize = 15f
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            this.typeface = typeface
            textSize = 9.5f
        }
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = boldTypeface
            textSize = 8.5f
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = boldTypeface
            textSize = 12f
        }
        val thBgPaint = Paint().apply { color = Color.parseColor("#0F2547") }
        val thTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.typeface = boldTypeface
            textSize = 9.5f
        }
        val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            this.typeface = typeface
            textSize = 9f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.75f
        }
        val altRowPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }

        fun drawReportHeader(c: Canvas): Float {
            val headerRect = RectF(margin, margin, pageWidth - margin, margin + 60f)
            c.drawRoundRect(headerRect, 8f, 8f, bgHeaderPaint)

            var textStartX = margin + 12f
            if (logo != null) {
                val logoSize = 44f
                val logoTop = margin + 8f
                val dst = RectF(margin + 10f, logoTop, margin + 10f + logoSize, logoTop + logoSize)
                c.drawBitmap(logo, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                textStartX = margin + 62f
            }

            c.drawText(title, textStartX, margin + 27f, titlePaint)
            c.drawText(
                "${strings.appTitle} • ${strings.appSubtitle}",
                textStartX,
                margin + 44f,
                subtitlePaint
            )

            val y = margin + 70f
            val gap = 8f
            val cardW = (contentWidth - gap * 2) / 3f
            val cards = listOf(
                Triple(strings.totalIncome, MoneyUtil.formatMoney(totalInc), Triple("#ECFDF5", "#A7F3D0", "#059669")),
                Triple(strings.totalExpense, MoneyUtil.formatMoney(totalExp), Triple("#FFF1F2", "#FECDD3", "#E11D48")),
                Triple(strings.balance, MoneyUtil.formatMoney(balance), Triple("#EFF6FF", "#BFDBFE", "#2563EB")),
            )
            cards.forEachIndexed { idx, (lbl, valStr, colors) ->
                val left = margin + idx * (cardW + gap)
                val rect = RectF(left, y, left + cardW, y + 38f)
                cardPaint.color = Color.parseColor(colors.first)
                cardBorderPaint.color = Color.parseColor(colors.second)
                c.drawRoundRect(rect, 6f, 6f, cardPaint)
                c.drawRoundRect(rect, 6f, 6f, cardBorderPaint)
                labelPaint.color = Color.parseColor(colors.third)
                valuePaint.color = Color.parseColor(colors.third)
                c.drawText(lbl, left + 8f, y + 14f, labelPaint)
                c.drawText(valStr, left + 8f, y + 30f, valuePaint)
            }
            return y + 48f
        }

        val colWidths = if (hasNote) {
            floatArrayOf(
                contentWidth * 0.22f,
                contentWidth * 0.22f,
                contentWidth * 0.12f,
                contentWidth * 0.19f,
                contentWidth * 0.25f,
            )
        } else {
            floatArrayOf(
                contentWidth * 0.32f,
                contentWidth * 0.28f,
                contentWidth * 0.16f,
                contentWidth * 0.24f,
            )
        }

        fun drawTableHeader(c: Canvas, yPos: Float): Float {
            val rowH = 22f
            c.drawRect(margin, yPos, pageWidth - margin, yPos + rowH, thBgPaint)
            val headers = if (hasNote) {
                listOf(strings.colName, strings.colDate, strings.colType, strings.colAmount, strings.colNote)
            } else {
                listOf(strings.colName, strings.colDate, strings.colType, strings.colAmount)
            }
            var x = margin
            headers.forEachIndexed { i, h ->
                val w = colWidths[i]
                if (i == 3) {
                    val tw = thTextPaint.measureText(h)
                    c.drawText(h, x + w - tw - 6f, yPos + 14.5f, thTextPaint)
                } else {
                    c.drawText(h, x + 6f, yPos + 14.5f, thTextPaint)
                }
                x += w
            }
            c.drawRect(margin, yPos, pageWidth - margin, yPos + rowH, borderPaint)
            return yPos + rowH
        }

        var y = drawReportHeader(canvas)
        y = drawTableHeader(canvas, y)
        val rowHeight = 20f

        entries.forEachIndexed { idx, entry ->
            if (y + rowHeight > pageHeight - margin) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin
                y = drawTableHeader(canvas, y)
            }
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, altRowPaint)
            }
            val typeLabel = if (entry.type == "income") strings.typeIncomeTag else strings.typeExpenseTag
            val dateText = DateUtil.formatDateDisplay(entry.date, strings.langCode)
            val values = if (hasNote) {
                listOf(entry.name, dateText, typeLabel, MoneyUtil.formatMoney(entry.amount), entry.note)
            } else {
                listOf(entry.name, dateText, typeLabel, MoneyUtil.formatMoney(entry.amount))
            }

            var x = margin
            values.forEachIndexed { colIdx, text ->
                val w = colWidths[colIdx]
                cellTextPaint.color = when (colIdx) {
                    3 -> if (entry.type == "income") Color.parseColor("#059669") else Color.parseColor("#E11D48")
                    else -> Color.parseColor("#0F172A")
                }
                cellTextPaint.typeface = if (colIdx == 3) boldTypeface else typeface
                val clipped = TextUtils.ellipsize(text, cellTextPaint, w - 10f, TextUtils.TruncateAt.END).toString()
                if (colIdx == 3) {
                    val tw = cellTextPaint.measureText(clipped)
                    canvas.drawText(clipped, x + w - tw - 6f, y + 13.5f, cellTextPaint)
                } else {
                    canvas.drawText(clipped, x + 6f, y + 13.5f, cellTextPaint)
                }
                x += w
            }
            canvas.drawRect(margin, y, pageWidth - margin, y + rowHeight, borderPaint)
            y += rowHeight
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
        logo?.recycle()
        fileToResult(context, outFile, ExportFormat.PDF)
    }

    suspend fun exportJpg(
        context: Context,
        entries: List<LedgerEntry>,
        title: String,
        strings: KhataStrings,
        fileName: String,
    ): ExportResult = withContext(Dispatchers.IO) {
        val outFile = File(ensureExportDir(context), fileName)
        val typeface = loadTypeface(context)
        val boldTypeface = Typeface.create(typeface, Typeface.BOLD)
        val logo = loadLogoBitmap(context)

        val totalInc = entries.filter { it.type == "income" }.sumOf { it.amount }
        val totalExp = entries.filter { it.type == "expense" }.sumOf { it.amount }
        val balance = totalInc - totalExp
        val hasNote = entries.any { it.note.isNotBlank() }

        val width = 1080
        val margin = 42f
        val contentWidth = width - margin * 2
        val rowHeight = 46f
        val headerSectionHeight = 250f
        val tableHeaderHeight = 48f
        val totalHeight = (margin * 2 + headerSectionHeight + tableHeaderHeight + entries.size * rowHeight + 24f).toInt()
            .coerceAtLeast(480)

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F2547") }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5C767")
            this.typeface = boldTypeface
            textSize = 30f
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            this.typeface = typeface
            textSize = 18f
        }

        val bannerRect = RectF(margin, margin, width - margin, margin + 124f)
        canvas.drawRoundRect(bannerRect, 18f, 18f, navyPaint)

        var textX = margin + 24f
        if (logo != null) {
            val logoSize = 90f
            val dst = RectF(margin + 18f, margin + 17f, margin + 18f + logoSize, margin + 17f + logoSize)
            canvas.drawBitmap(logo, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            textX = margin + 124f
        }
        val clippedTitle = TextUtils.ellipsize(title, titlePaint, width - margin - textX - 18f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedTitle, textX, margin + 56f, titlePaint)
        canvas.drawText("${strings.appTitle} • ${strings.appSubtitle}", textX, margin + 90f, subtitlePaint)

        var y = margin + 144f
        val gap = 16f
        val cardW = (contentWidth - gap * 2) / 3f
        val cardFill = Paint(Paint.ANTI_ALIAS_FLAG)
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val lblPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = boldTypeface
            textSize = 17f
        }
        val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = boldTypeface
            textSize = 25f
        }

        val cards = listOf(
            Triple(strings.totalIncome, MoneyUtil.formatMoney(totalInc), Triple("#ECFDF5", "#A7F3D0", "#059669")),
            Triple(strings.totalExpense, MoneyUtil.formatMoney(totalExp), Triple("#FFF1F2", "#FECDD3", "#E11D48")),
            Triple(strings.balance, MoneyUtil.formatMoney(balance), Triple("#EFF6FF", "#BFDBFE", "#2563EB")),
        )
        cards.forEachIndexed { idx, (lbl, v, colors) ->
            val left = margin + idx * (cardW + gap)
            val rect = RectF(left, y, left + cardW, y + 86f)
            cardFill.color = Color.parseColor(colors.first)
            cardStroke.color = Color.parseColor(colors.second)
            canvas.drawRoundRect(rect, 14f, 14f, cardFill)
            canvas.drawRoundRect(rect, 14f, 14f, cardStroke)
            lblPaint.color = Color.parseColor(colors.third)
            valPaint.color = Color.parseColor(colors.third)
            canvas.drawText(lbl, left + 16f, y + 32f, lblPaint)
            canvas.drawText(v, left + 16f, y + 68f, valPaint)
        }

        y += 106f

        val colWidths = if (hasNote) {
            floatArrayOf(
                contentWidth * 0.22f,
                contentWidth * 0.23f,
                contentWidth * 0.12f,
                contentWidth * 0.19f,
                contentWidth * 0.24f,
            )
        } else {
            floatArrayOf(
                contentWidth * 0.32f,
                contentWidth * 0.28f,
                contentWidth * 0.16f,
                contentWidth * 0.24f,
            )
        }

        val thTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            this.typeface = boldTypeface
            textSize = 19f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRect(margin, y, width - margin, y + tableHeaderHeight, navyPaint)
        val headers = if (hasNote) {
            listOf(strings.colName, strings.colDate, strings.colType, strings.colAmount, strings.colNote)
        } else {
            listOf(strings.colName, strings.colDate, strings.colType, strings.colAmount)
        }
        var hx = margin
        headers.forEachIndexed { i, h ->
            val w = colWidths[i]
            if (i == 3) {
                val tw = thTextPaint.measureText(h)
                canvas.drawText(h, hx + w - tw - 12f, y + 31f, thTextPaint)
            } else {
                canvas.drawText(h, hx + 12f, y + 31f, thTextPaint)
            }
            hx += w
        }
        y += tableHeaderHeight

        val rowAltPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 18f
        }

        entries.forEachIndexed { idx, entry ->
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, width - margin, y + rowHeight, rowAltPaint)
            }
            val typeLabel = if (entry.type == "income") strings.typeIncomeTag else strings.typeExpenseTag
            val dateText = DateUtil.formatDateDisplay(entry.date, strings.langCode)
            val vals = if (hasNote) {
                listOf(entry.name, dateText, typeLabel, MoneyUtil.formatMoney(entry.amount), entry.note)
            } else {
                listOf(entry.name, dateText, typeLabel, MoneyUtil.formatMoney(entry.amount))
            }
            var cx = margin
            vals.forEachIndexed { colIdx, text ->
                val w = colWidths[colIdx]
                cellPaint.color = when (colIdx) {
                    3 -> if (entry.type == "income") Color.parseColor("#059669") else Color.parseColor("#E11D48")
                    else -> Color.parseColor("#0F172A")
                }
                cellPaint.typeface = if (colIdx == 3) boldTypeface else typeface
                val clipped = TextUtils.ellipsize(text, cellPaint, w - 20f, TextUtils.TruncateAt.END).toString()
                if (colIdx == 3) {
                    val tw = cellPaint.measureText(clipped)
                    canvas.drawText(clipped, cx + w - tw - 12f, y + 30f, cellPaint)
                } else {
                    canvas.drawText(clipped, cx + 12f, y + 30f, cellPaint)
                }
                cx += w
            }
            canvas.drawRect(margin, y, width - margin, y + rowHeight, borderPaint)
            y += rowHeight
        }

        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 95, fos)
        }
        bitmap.recycle()
        logo?.recycle()
        fileToResult(context, outFile, ExportFormat.JPG)
    }

    /**
     * Generates a standards-compliant OOXML (.xlsx) workbook using:
     * - xl/sharedStrings.xml (t="s") so WPS Office, Excel & Google Sheets never open blank
     * - xl/styles.xml with explicit white backgrounds, dark text, borders & number formatting
     * - Separate Income / Expense numeric columns
     * - Real Excel formulas (=SUM(...), subtraction balance) with cached values and fullCalcOnLoad="1"
     */
    suspend fun exportExcel(
        context: Context,
        entries: List<LedgerEntry>,
        strings: KhataStrings,
        fileName: String,
        reportTitle: String = strings.appTitle,
    ): ExportResult = withContext(Dispatchers.IO) {
        val outFile = File(ensureExportDir(context), fileName)

        fun xmlEsc(s: String): String = buildString(s.length) {
            for (ch in s) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') append(ch)
                }
            }
        }

        fun fmtNum(v: Double): String = String.format(Locale.US, "%.2f", v)

        // Shared strings table (avoids blank rendering of inlineStr in WPS Office / mobile viewers)
        val sharedStrings = ArrayList<String>()
        val sharedIndex = HashMap<String, Int>()
        fun intern(str: String): Int = sharedIndex.getOrPut(str) {
            val idx = sharedStrings.size
            sharedStrings.add(str)
            idx
        }

        val totalInc = entries.filter { it.type == "income" }.sumOf { it.amount }
        val totalExp = entries.filter { it.type == "expense" }.sumOf { it.amount }
        val balance = totalInc - totalExp

        val titleIdx = intern(reportTitle)
        val subtitleIdx = intern("${strings.appTitle} • ${strings.appSubtitle}")
        val hdrIdxList = listOf(
            "#",
            strings.colName,
            strings.colDate,
            strings.colType,
            "${strings.typeIncomeTag} (₹)",
            "${strings.typeExpenseTag} (₹)",
            strings.colNote,
        ).map { intern(it) }
        val totalLabelIdx = intern(strings.excelTotalRow)
        val balanceLabelIdx = intern(strings.excelBalanceRow)

        val rowCount = entries.size
        val firstDataRow = 5
        val lastDataRow = if (rowCount > 0) firstDataRow + rowCount - 1 else firstDataRow
        val totalRow = lastDataRow + 1
        val balanceRow = totalRow + 1
        val sumIncomeFormula = if (rowCount > 0) "SUM(E$firstDataRow:E$lastDataRow)" else "0"
        val sumExpenseFormula = if (rowCount > 0) "SUM(F$firstDataRow:F$lastDataRow)" else "0"
        val balanceFormula = "E$totalRow-F$totalRow"

        // Pre-intern all string values before emitting XML so sharedStrings.xml is complete
        val dataSharedRows = entries.map { e ->
            Triple(
                intern(e.name),
                intern(DateUtil.formatDateDisplay(e.date, strings.langCode)),
                intern(if (e.type == "income") strings.typeIncomeTag else strings.typeExpenseTag),
            ) to intern(e.note)
        }

        // Style IDs in xl/styles.xml:
        // 0 = Default white background, dark text (#0F172A)
        // 1 = Title banner (Navy #0F2547 bg, AmberGold #F5C767 bold 14pt text)
        // 2 = Subtitle banner (Slate light #EFF6FF bg, Navy bold 10pt text)
        // 3 = Table Header (Navy #0F2547 bg, white bold 11pt text, border)
        // 4 = Data text cell (White #FFFFFF bg, dark text #0F172A, border)
        // 5 = Data text alt row (#F8FAFC bg, dark text #0F172A, border)
        // 6 = Income number cell (White bg, emerald bold #059669, #,##0.00, border)
        // 7 = Expense number cell (White bg, rose bold #E11D48, #,##0.00, border)
        // 8 = Income Total formula cell (Emerald surface #ECFDF5 bg, emerald bold, #,##0.00, border)
        // 9 = Expense Total formula cell (Rose surface #FFF1F2 bg, rose bold, #,##0.00, border)
        // 10 = Balance Total label/formula cell (Blue surface #EFF6FF bg, navy/blue bold, border)
        // 11 = Balance formula number cell (Blue surface #EFF6FF bg, blue bold #1D4ED8, #,##0.00, border)
        // 12 = Totals label cell (Slate #E2E8F0 bg, navy bold #0F2547, border)
        // 13 = Income number alt (#F8FAFC bg, emerald bold #059669, #,##0.00, border)
        // 14 = Expense number alt (#F8FAFC bg, rose bold #E11D48, #,##0.00, border)

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
            append("""<dimension ref="A1:G$balanceRow"/>""")
            append("""<sheetViews><sheetView tabSelected="1" workbookViewId="0"/></sheetViews>""")
            append("""<sheetFormatPr defaultRowHeight="22"/>""")
            append("""<cols>""")
            append("""<col min="1" max="1" width="6" customWidth="1"/>""")
            append("""<col min="2" max="2" width="22" customWidth="1"/>""")
            append("""<col min="3" max="3" width="20" customWidth="1"/>""")
            append("""<col min="4" max="4" width="12" customWidth="1"/>""")
            append("""<col min="5" max="5" width="16" customWidth="1"/>""")
            append("""<col min="6" max="6" width="16" customWidth="1"/>""")
            append("""<col min="7" max="7" width="28" customWidth="1"/>""")
            append("""</cols>""")
            append("""<sheetData>""")

            // Row 1: Title Banner
            append("""<row r="1" ht="30" customHeight="1">""")
            append("""<c r="A1" t="s" s="1"><v>$titleIdx</v></c>""")
            for (c in 'B'..'G') append("""<c r="${c}1" s="1"/>""")
            append("""</row>""")

            // Row 2: Subtitle Banner
            append("""<row r="2" ht="22" customHeight="1">""")
            append("""<c r="A2" t="s" s="2"><v>$subtitleIdx</v></c>""")
            for (c in 'B'..'G') append("""<c r="${c}2" s="2"/>""")
            append("""</row>""")

            // Row 3: Blank spacer with white style
            append("""<row r="3" ht="10" customHeight="1"/>""")

            // Row 4: Table Headers
            append("""<row r="4" ht="26" customHeight="1">""")
            val cols = arrayOf('A', 'B', 'C', 'D', 'E', 'F', 'G')
            hdrIdxList.forEachIndexed { i, sIdx ->
                append("""<c r="${cols[i]}4" t="s" s="3"><v>$sIdx</v></c>""")
            }
            append("""</row>""")

            // Data rows
            if (entries.isEmpty()) {
                val emptyIdx = intern(strings.noEntries)
                append("""<row r="$firstDataRow" ht="22" customHeight="1">""")
                append("""<c r="A$firstDataRow" s="4"><v>0</v></c>""")
                append("""<c r="B$firstDataRow" t="s" s="4"><v>$emptyIdx</v></c>""")
                append("""<c r="C$firstDataRow" s="4"/>""")
                append("""<c r="D$firstDataRow" s="4"/>""")
                append("""<c r="E$firstDataRow" s="6"><v>0.00</v></c>""")
                append("""<c r="F$firstDataRow" s="7"><v>0.00</v></c>""")
                append("""<c r="G$firstDataRow" s="4"/>""")
                append("""</row>""")
            } else {
                entries.forEachIndexed { idx, e ->
                    val r = firstDataRow + idx
                    val isAlt = idx % 2 == 1
                    val txtStyle = if (isAlt) 5 else 4
                    val incStyle = if (isAlt) 13 else 6
                    val expStyle = if (isAlt) 14 else 7
                    val (triple, noteIdx) = dataSharedRows[idx]
                    val (nameIdx, dateIdx, typeIdx) = triple

                    append("""<row r="$r" ht="22" customHeight="1">""")
                    append("""<c r="A$r" s="$txtStyle"><v>${idx + 1}</v></c>""")
                    append("""<c r="B$r" t="s" s="$txtStyle"><v>$nameIdx</v></c>""")
                    append("""<c r="C$r" t="s" s="$txtStyle"><v>$dateIdx</v></c>""")
                    append("""<c r="D$r" t="s" s="$txtStyle"><v>$typeIdx</v></c>""")
                    if (e.type == "income") {
                        append("""<c r="E$r" s="$incStyle"><v>${fmtNum(e.amount)}</v></c>""")
                        append("""<c r="F$r" s="$expStyle"><v>0.00</v></c>""")
                    } else {
                        append("""<c r="E$r" s="$incStyle"><v>0.00</v></c>""")
                        append("""<c r="F$r" s="$expStyle"><v>${fmtNum(e.amount)}</v></c>""")
                    }
                    append("""<c r="G$r" t="s" s="$txtStyle"><v>$noteIdx</v></c>""")
                    append("""</row>""")
                }
            }

            // Totals Row with REAL Excel =SUM(...) formulas + cached values
            append("""<row r="$totalRow" ht="25" customHeight="1">""")
            append("""<c r="A$totalRow" s="12"/>""")
            append("""<c r="B$totalRow" t="s" s="12"><v>$totalLabelIdx</v></c>""")
            append("""<c r="C$totalRow" s="12"/>""")
            append("""<c r="D$totalRow" s="12"/>""")
            append("""<c r="E$totalRow" s="8"><f>$sumIncomeFormula</f><v>${fmtNum(totalInc)}</v></c>""")
            append("""<c r="F$totalRow" s="9"><f>$sumExpenseFormula</f><v>${fmtNum(totalExp)}</v></c>""")
            append("""<c r="G$totalRow" s="12"/>""")
            append("""</row>""")

            // Balance / Due Row with REAL Excel subtraction formula + cached value
            append("""<row r="$balanceRow" ht="26" customHeight="1">""")
            append("""<c r="A$balanceRow" s="10"/>""")
            append("""<c r="B$balanceRow" t="s" s="10"><v>$balanceLabelIdx</v></c>""")
            append("""<c r="C$balanceRow" s="10"/>""")
            append("""<c r="D$balanceRow" s="10"/>""")
            append("""<c r="E$balanceRow" s="11"><f>$balanceFormula</f><v>${fmtNum(balance)}</v></c>""")
            append("""<c r="F$balanceRow" s="10"/>""")
            append("""<c r="G$balanceRow" s="10"/>""")
            append("""</row>""")

            append("""</sheetData>""")
            append("""<mergeCells count="2">""")
            append("""<mergeCell ref="A1:G1"/>""")
            append("""<mergeCell ref="A2:G2"/>""")
            append("""</mergeCells>""")
            append("""<pageMargins left="0.5" right="0.5" top="0.5" bottom="0.5" header="0.3" footer="0.3"/>""")
            append("""</worksheet>""")
        }

        val sharedStringsXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedStrings.size}" uniqueCount="${sharedStrings.size}">""")
            for (s in sharedStrings) {
                append("""<si><t xml:space="preserve">${xmlEsc(s)}</t></si>""")
            }
            append("""</sst>""")
        }

        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <numFmts count="1">
    <numFmt numFmtId="164" formatCode="#,##0.00"/>
  </numFmts>
  <fonts count="8">
    <font><sz val="11"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="14"/><color rgb="FFF5C767"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0F2547"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF059669"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFE11D48"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF1D4ED8"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF0F2547"/><name val="Calibri"/></font>
  </fonts>
  <fills count="9">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFFFFFF"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0F2547"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFEFF6FF"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF8FAFC"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFECFDF5"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFFF1F2"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFE2E8F0"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0"/>
  </cellStyleXfs>
  <cellXfs count="15">
    <xf numFmtId="0" fontId="0" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="1" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="164" fontId="4" fillId="2" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="5" fillId="2" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="4" fillId="6" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="5" fillId="7" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="7" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="164" fontId="6" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="0" fontId="7" fillId="8" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="164" fontId="4" fillId="5" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
    <xf numFmtId="164" fontId="5" fillId="5" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf>
  </cellXfs>
  <cellStyles count="1">
    <cellStyle name="Normal" xfId="0" builtinId="0"/>
  </cellStyles>
</styleSheet>"""

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Khata" sheetId="1" r:id="rId1"/>
  </sheets>
  <calcPr fullCalcOnLoad="1"/>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>"""

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun addEntry(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addEntry("[Content_Types].xml", contentTypes)
            addEntry("_rels/.rels", rootRels)
            addEntry("xl/workbook.xml", workbook)
            addEntry("xl/_rels/workbook.xml.rels", workbookRels)
            addEntry("xl/styles.xml", stylesXml)
            addEntry("xl/sharedStrings.xml", sharedStringsXml)
            addEntry("xl/worksheets/sheet1.xml", sheetXml)
        }
        FileOutputStream(outFile).use { it.write(baos.toByteArray()) }
        fileToResult(context, outFile, ExportFormat.EXCEL)
    }

    fun buildShareIntent(context: Context, result: ExportResult): Intent {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = result.format.mimeType
            putExtra(Intent.EXTRA_STREAM, result.uri)
            putExtra(Intent.EXTRA_SUBJECT, result.fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, result.fileName)
    }

    fun buildViewIntent(result: ExportResult): Intent {
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(result.uri, result.format.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
