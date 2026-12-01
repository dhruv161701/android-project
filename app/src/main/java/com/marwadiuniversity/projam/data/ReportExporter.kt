package com.marwadiuniversity.projam.data

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.marwadiuniversity.projam.model.ReportDataPayload
import java.io.File
import java.io.FileOutputStream
import java.io.FileWriter

object ReportExporter {

    fun exportToCsv(payload: ReportDataPayload, outputFile: File): File {
        FileWriter(outputFile).use { writer ->
            // Metadata header
            writer.append("# ${escapeCsv(payload.title)}\n")
            writer.append("# Generated At: ${escapeCsv(payload.generatedAt)}\n")
            writer.append("# Department: ${escapeCsv(payload.departmentName)}\n")
            writer.append("# Academic Period: ${escapeCsv(payload.academicPeriodName)}\n")
            writer.append("# Filters: ${escapeCsv(payload.filtersDescription)}\n")
            writer.append("# Total Records: ${payload.totalRecords}\n\n")

            // Table headers
            writer.append(payload.headers.joinToString(",") { escapeCsv(it) })
            writer.append("\n")

            // Rows
            for (row in payload.rows) {
                writer.append(row.joinToString(",") { escapeCsv(it) })
                writer.append("\n")
            }

            // Summary notes (if any)
            if (payload.summaryNotes.isNotEmpty()) {
                writer.append("\n# Summary Notes:\n")
                for (note in payload.summaryNotes) {
                    writer.append("# ${escapeCsv(note)}\n")
                }
            }
        }
        return outputFile
    }

    fun exportToPdf(payload: ReportDataPayload, outputFile: File): File {
        val pdfDocument = PdfDocument()

        val pageWidth = 595 // Standard A4 width
        val pageHeight = 842 // Standard A4 height
        val margin = 36f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#171717")
            textSize = 15f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val metaPaint = Paint().apply {
            color = Color.parseColor("#6B665D")
            textSize = 9f
            isAntiAlias = true
        }

        val tableHeaderBgPaint = Paint().apply {
            color = Color.parseColor("#C77720") // Warm saffron header
            style = Paint.Style.FILL
        }

        val tableHeaderTextPaint = Paint().apply {
            color = Color.parseColor("#FFFDF7")
            textSize = 8.5f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val rowBgPaintEven = Paint().apply {
            color = Color.parseColor("#FFFDF7")
            style = Paint.Style.FILL
        }

        val rowBgPaintOdd = Paint().apply {
            color = Color.parseColor("#F7F3E8")
            style = Paint.Style.FILL
        }

        val cellTextPaint = Paint().apply {
            color = Color.parseColor("#171717")
            textSize = 8f
            isAntiAlias = true
        }

        val borderPaint = Paint().apply {
            color = Color.parseColor("#DDD6C8")
            style = Paint.Style.STROKE
            strokeWidth = 0.5f
        }

        val footerPaint = Paint().apply {
            color = Color.parseColor("#6B665D")
            textSize = 7.5f
            isAntiAlias = true
        }

        val columns = payload.headers.size.coerceAtLeast(1)
        val contentWidth = pageWidth - (margin * 2)
        val colWidth = contentWidth / columns
        val rowHeight = 20f

        var currentRowIdx = 0
        var pageNum = 1

        val totalPages = calculateTotalPages(payload.rows.size, availableRowsPerPage = 32)

        while (currentRowIdx < payload.rows.size || pageNum == 1) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            var y = margin + 15f

            // Document Header on Page 1
            if (pageNum == 1) {
                canvas.drawText(payload.title, margin, y, titlePaint)
                y += 14f
                canvas.drawText("Department: ${payload.departmentName} • Academic Period: ${payload.academicPeriodName}", margin, y, metaPaint)
                y += 12f
                canvas.drawText("Generated: ${payload.generatedAt} • Filters: ${payload.filtersDescription}", margin, y, metaPaint)
                y += 18f
            } else {
                canvas.drawText("${payload.title} (Cont.)", margin, y, metaPaint)
                y += 14f
            }

            // Table Header
            canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, tableHeaderBgPaint)
            for (c in payload.headers.indices) {
                val headerText = truncate(payload.headers[c], 22)
                canvas.drawText(headerText, margin + (c * colWidth) + 4f, y + 13f, tableHeaderTextPaint)
            }
            canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, borderPaint)
            y += rowHeight

            // Table Rows
            val startY = y
            while (currentRowIdx < payload.rows.size && y + rowHeight < pageHeight - margin - 20f) {
                val row = payload.rows[currentRowIdx]
                val bgPaint = if (currentRowIdx % 2 == 0) rowBgPaintEven else rowBgPaintOdd

                canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, bgPaint)

                for (c in 0 until columns) {
                    val cellText = if (c < row.size) truncate(row[c], 24) else ""
                    canvas.drawText(cellText, margin + (c * colWidth) + 4f, y + 13f, cellTextPaint)
                }

                canvas.drawRect(margin, y, margin + contentWidth, y + rowHeight, borderPaint)
                y += rowHeight
                currentRowIdx++
            }

            // Draw column separator borders
            for (c in 1 until columns) {
                val x = margin + (c * colWidth)
                canvas.drawLine(x, startY, x, y, borderPaint)
            }

            // Footer
            val footerText = "Projam Capstone Academic Portal • Page $pageNum of $totalPages"
            canvas.drawText(footerText, margin, pageHeight - margin, footerPaint)

            pdfDocument.finishPage(page)
            if (currentRowIdx >= payload.rows.size) break
            pageNum++
        }

        FileOutputStream(outputFile).use { fos ->
            pdfDocument.writeTo(fos)
        }
        pdfDocument.close()
        return outputFile
    }

    private fun escapeCsv(value: String?): String {
        if (value == null) return ""
        var text = value.replace("\r\n", " ").replace("\n", " ").replace("\r", " ")
        if (text.contains(",") || text.contains("\"")) {
            text = text.replace("\"", "\"\"")
            text = "\"$text\""
        }
        return text
    }

    private fun truncate(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        return text.take(maxChars - 3) + "..."
    }

    private fun calculateTotalPages(totalRows: Int, availableRowsPerPage: Int): Int {
        if (totalRows <= availableRowsPerPage - 3) return 1
        val remaining = totalRows - (availableRowsPerPage - 3)
        return 1 + kotlin.math.ceil(remaining.toDouble() / availableRowsPerPage).toInt()
    }
}
