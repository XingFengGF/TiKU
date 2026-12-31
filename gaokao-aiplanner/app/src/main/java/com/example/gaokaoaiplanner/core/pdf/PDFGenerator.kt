package com.example.gaokaoaiplanner.core.pdf

import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.util.Log
import java.io.File
import java.io.FileOutputStream

object PDFGenerator {

    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842
    const val MARGIN_PT = 36f

    fun createDocument(): PdfDocument = PdfDocument()

    data class PageInfo(
        val pageNumber: Int,
        val totalPages: Int,
        val canvas: Canvas,
        var currentY: Float
    )

    fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        paint: Paint
    ) {
        canvas.drawText(text, x, y, paint)
    }

    fun drawCenteredText(
        canvas: Canvas,
        text: String,
        centerX: Float,
        y: Float,
        paint: Paint
    ) {
        val textWidth = paint.measureText(text)
        canvas.drawText(text, centerX - textWidth / 2, y, paint)
    }

    fun drawLine(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        stopX: Float,
        stopY: Float,
        paint: Paint
    ) {
        canvas.drawLine(startX, startY, stopX, stopY, paint)
    }

    fun drawCheckbox(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        paint: Paint
    ) {
        paint.style = Paint.Style.STROKE
        canvas.drawRect(x, y - size, x + size, y, paint)
        paint.style = Paint.Style.FILL
    }

    fun drawTableRow(
        canvas: Canvas,
        columns: List<String>,
        columnWidths: List<Float>,
        startX: Float,
        y: Float,
        textPaint: Paint,
        linePaint: Paint,
        rowHeight: Float
    ) {
        var currentX = startX
        columns.forEachIndexed { index, text ->
            drawText(canvas, text, currentX + 4, y + rowHeight - 6, textPaint)
            if (index < columns.size - 1) {
                drawLine(canvas, currentX + columnWidths[index], y, currentX + columnWidths[index], y + rowHeight, linePaint)
            }
            currentX += columnWidths[index]
        }
        drawLine(canvas, startX, y + rowHeight, startX + columnWidths.sum(), y + rowHeight, linePaint)
    }

    fun saveDocument(document: PdfDocument, file: File): Boolean {
        return try {
            FileOutputStream(file).use { fos ->
                document.writeTo(fos)
            }
            document.close()
            true
        } catch (e: Exception) {
            Log.e("PDFGenerator", "Failed to save PDF", e)
            document.close()
            false
        }
    }

    fun createTextPaint(size: Float, color: Int = Color.BLACK, isBold: Boolean = false): Paint {
        return Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            if (isBold) {
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        }
    }

    fun createLinePaint(strokeWidth: Float = 1f, color: Int = Color.GRAY): Paint {
        return Paint().apply {
            style = Paint.Style.STROKE
            this.strokeWidth = strokeWidth
            this.color = color
        }
    }
}