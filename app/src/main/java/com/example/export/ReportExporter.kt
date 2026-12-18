package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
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
            textSize = 9.5f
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

            var y = margin + 70f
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
                contentWidth * 0.25f,
                contentWidth * 0.17f,
                contentWidth * 0.14f,
                contentWidth * 0.20f,
                contentWidth * 0.24f,
            )
        } else {
            floatArrayOf(
                contentWidth * 0.36f,
                contentWidth * 0.22f,
                contentWidth * 0.18f,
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
            val values = if (hasNote) {
                listOf(
                    entry.name,
                    DateUtil.formatDateDisplay(entry.date),
                    typeLabel,
                    MoneyUtil.formatMoney(entry.amount),
                    entry.note
                )
            } else {
                listOf(
                    entry.name,
                    DateUtil.formatDateDisplay(entry.date),
                    typeLabel,
                    MoneyUtil.formatMoney(entry.amount)
                )
            }

            var x = margin
            values.forEachIndexed { colIdx, text ->
                val w = colWidths[colIdx]
                cellTextPaint.color = when (colIdx) {
                    3 -> if (entry.type == "income") Color.parseColor("#059669") else Color.parseColor("#E11D48")
                    else -> Color.parseColor("#0F172A")
                }
                cellTextPaint.typeface = if (colIdx == 3) boldTypeface else typeface
                val clipped = TextUtils.ellipsize(text, cellTextPaint, w - 12f, TextUtils.TruncateAt.END).toString()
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

        // Top Navy Banner with logo.png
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

        // Summary 3 cards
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
                contentWidth * 0.25f,
                contentWidth * 0.17f,
                contentWidth * 0.14f,
                contentWidth * 0.20f,
                contentWidth * 0.24f,
            )
        } else {
            floatArrayOf(
                contentWidth * 0.36f,
                contentWidth * 0.22f,
                contentWidth * 0.18f,
                contentWidth * 0.24f,
            )
        }

        // Table Header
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
            textSize = 19f
        }

        entries.forEachIndexed { idx, entry ->
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, width - margin, y + rowHeight, rowAltPaint)
            }
            val typeLabel = if (entry.type == "income") strings.typeIncomeTag else strings.typeExpenseTag
            val vals = if (hasNote) {
                listOf(entry.name, DateUtil.formatDateDisplay(entry.date), typeLabel, MoneyUtil.formatMoney(entry.amount), entry.note)
            } else {
                listOf(entry.name, DateUtil.formatDateDisplay(entry.date), typeLabel, MoneyUtil.formatMoney(entry.amount))
            }
            var cx = margin
            vals.forEachIndexed { colIdx, text ->
                val w = colWidths[colIdx]
                cellPaint.color = when (colIdx) {
                    3 -> if (entry.type == "income") Color.parseColor("#059669") else Color.parseColor("#E11D48")
                    else -> Color.parseColor("#0F172A")
                }
                cellPaint.typeface = if (colIdx == 3) boldTypeface else typeface
                val clipped = TextUtils.ellipsize(text, cellPaint, w - 22f, TextUtils.TruncateAt.END).toString()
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

    suspend fun exportExcel(
        context: Context,
        entries: List<LedgerEntry>,
        strings: KhataStrings,
        fileName: String,
    ): ExportResult = withContext(Dispatchers.IO) {
        val outFile = File(ensureExportDir(context), fileName)
        val hasNote = entries.any { it.note.isNotBlank() }

        fun xmlEsc(s: String): String = buildString(s.length) {
            for (ch in s) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(ch)
                }
            }
        }

        fun colLetter(idx: Int): String = ('A' + idx).toString()

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")

            // Row 1: Header
            val headers = if (hasNote) {
                listOf(strings.colName, strings.colDate, strings.colType, "${strings.colAmount} (₹)", strings.colNote)
            } else {
                listOf(strings.colName, strings.colDate, strings.colType, "${strings.colAmount} (₹)")
            }
            append("""<row r="1">""")
            headers.forEachIndexed { colIdx, h ->
                val ref = "${colLetter(colIdx)}1"
                append("""<c r="$ref" t="inlineStr"><is><t>${xmlEsc(h)}</t></is></c>""")
            }
            append("</row>")

            entries.forEachIndexed { idx, e ->
                val rowNum = idx + 2
                val typeLabel = if (e.type == "income") strings.typeIncomeTag else strings.typeExpenseTag
                append("""<row r="$rowNum">""")
                append("""<c r="A$rowNum" t="inlineStr"><is><t>${xmlEsc(e.name)}</t></is></c>""")
                append("""<c r="B$rowNum" t="inlineStr"><is><t>${xmlEsc(DateUtil.formatDateDisplay(e.date))}</t></is></c>""")
                append("""<c r="C$rowNum" t="inlineStr"><is><t>${xmlEsc(typeLabel)}</t></is></c>""")
                append("""<c r="D$rowNum"><v>${e.amount}</v></c>""")
                if (hasNote) {
                    append("""<c r="E$rowNum" t="inlineStr"><is><t>${xmlEsc(e.note)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/package/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Khata" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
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
