package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.analytics.AnalyticsEngine
import java.io.File
import java.io.FileOutputStream

data class ReportTable(
    val title: String,
    val subtitle: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summaryLines: List<String> = emptyList(),
)

object ReportExporter {

    private fun exportDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun exportCsv(context: Context, fileNameBase: String, report: ReportTable): Result<File> = runCatching {
        val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val file = File(exportDir(context), "${safeName}.csv")
        val sb = StringBuilder()
        // UTF-8 BOM for proper Excel rendering of English & Malayalam characters
        sb.append('\uFEFF')
        sb.appendLine(csvRow(listOf("CLASS TRACK - Dr. Ambedkar College, Pattambi")))
        sb.appendLine(csvRow(listOf(report.title)))
        sb.appendLine(csvRow(listOf(report.subtitle)))
        sb.appendLine()
        sb.appendLine(csvRow(report.headers))
        report.rows.forEach { sb.appendLine(csvRow(it)) }
        if (report.summaryLines.isNotEmpty()) {
            sb.appendLine()
            report.summaryLines.forEach { sb.appendLine(csvRow(listOf(it))) }
        }
        FileOutputStream(file).use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
        file
    }

    fun exportPdf(context: Context, fileNameBase: String, report: ReportTable): Result<File> = runCatching {
        val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val file = File(exportDir(context), "${safeName}.pdf")

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 width pt
        val pageHeight = 842 // A4 height pt
        val margin = 32f
        val contentWidth = pageWidth - margin * 2

        val navyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F274A") }
        val whiteTitle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            isFakeBoldText = true
        }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 10f
        }
        val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F274A")
            textSize = 13f
            isFakeBoldText = true
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
        }
        val boldBody = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            isFakeBoldText = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val headerBg = Paint().apply { color = Color.parseColor("#E6EDF5") }
        val zebraBg = Paint().apply { color = Color.parseColor("#F8FAFC") }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawBanner() {
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 74f, navyPaint)
            canvas.drawText("CLASS TRACK  |  Dr. Ambedkar College, Pattambi", margin, 30f, whiteTitle)
            canvas.drawText("Track Progress. Improve Performance.  •  ${report.title}", margin, 52f, whiteSub)
        }

        drawBanner()
        var y = 102f
        canvas.drawText(report.title, margin, y, headingPaint)
        y += 16f
        canvas.drawText(report.subtitle, margin, y, bodyPaint)
        y += 20f

        val colCount = report.headers.size.coerceAtLeast(1)
        val colWidth = contentWidth / colCount

        fun drawTableHeader() {
            canvas.drawRect(margin, y - 12f, pageWidth - margin, y + 8f, headerBg)
            report.headers.forEachIndexed { idx, h ->
                canvas.drawText(h.take(18), margin + idx * colWidth + 4f, y + 2f, boldBody)
            }
            y += 14f
            canvas.drawLine(margin, y - 4f, pageWidth - margin, y - 4f, linePaint)
        }

        drawTableHeader()

        report.rows.forEachIndexed { rowIdx, row ->
            if (y > pageHeight - 70f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawBanner()
                y = 102f
                drawTableHeader()
            }
            if (rowIdx % 2 == 1) {
                canvas.drawRect(margin, y - 10f, pageWidth - margin, y + 8f, zebraBg)
            }
            row.forEachIndexed { idx, cell ->
                canvas.drawText(cell.take(20), margin + idx * colWidth + 4f, y + 2f, bodyPaint)
            }
            y += 18f
            canvas.drawLine(margin, y - 10f, pageWidth - margin, y - 10f, linePaint)
        }

        if (report.summaryLines.isNotEmpty()) {
            y += 14f
            report.summaryLines.forEach { line ->
                if (y > pageHeight - 40f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    drawBanner()
                    y = 102f
                }
                canvas.drawText(line, margin, y, boldBody)
                y += 15f
            }
        }

        canvas.drawText(
            "Generated by Class Track • Page $pageNum",
            margin,
            pageHeight - 18f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
            }
        )

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        file
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun csvRow(cells: List<String>): String =
        cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            "\"$escaped\""
        }
}
