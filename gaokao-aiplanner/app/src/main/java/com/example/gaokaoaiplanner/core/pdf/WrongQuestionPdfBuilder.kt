package com.example.gaokaoaiplanner.core.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import org.json.JSONObject

class WrongQuestionPdfBuilder {

    fun generateWrongQuestionBook(wrongQuestions: List<WrongQuestion>): PdfDocument {
        val document = PDFGenerator.createDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(
            PDFGenerator.A4_WIDTH_PT,
            PDFGenerator.A4_HEIGHT_PT,
            1
        ).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas
        var currentY = PDFGenerator.MARGIN_PT

        val titlePaint = PDFGenerator.createTextPaint(24f, isBold = true)
        PDFGenerator.drawCenteredText(canvas, "个人高频错题本", PDFGenerator.A4_WIDTH_PT / 2f, currentY, titlePaint)
        currentY += 40

        val grouped = wrongQuestions.groupBy { inferSubject(it.examPoint) }
        val subjectOrder = listOf("数学", "物理", "化学", "生物")

        val subjectPaint = PDFGenerator.createTextPaint(18f, isBold = true)
        val textPaint = PDFGenerator.createTextPaint(12f)
        val linePaint = PDFGenerator.createLinePaint()

        subjectOrder.forEach { subject ->
            val questions = grouped[subject] ?: return@forEach
            if (questions.isEmpty()) return@forEach

            PDFGenerator.drawText(canvas, subject, PDFGenerator.MARGIN_PT, currentY, subjectPaint)
            currentY += 25

            questions.forEach { wq ->
                PDFGenerator.drawText(canvas, "● ${wq.examPoint}", PDFGenerator.MARGIN_PT + 10, currentY, textPaint)
                currentY += 18

                val errorTypeStr = when (wq.errorType) {
                    WrongQuestion.ErrorType.CALCULATION_ERROR -> "计算失误"
                    WrongQuestion.ErrorType.CONCEPT_CONFUSION -> "概念混淆"
                    WrongQuestion.ErrorType.MISREAD -> "审题不清"
                    else -> "其他"
                }
                PDFGenerator.drawText(canvas, "   错误 ${wq.errorCount} 次  ·  $errorTypeStr", PDFGenerator.MARGIN_PT + 20, currentY, textPaint)
                currentY += 18

                val feature = wq.questionFeature
                if (!feature.isNullOrEmpty()) {
                    try {
                        val json = JSONObject(feature)
                        val type = json.optString("questionType", "未知")
                        val diff = json.optInt("difficulty", 3)
                        PDFGenerator.drawText(canvas, "   题型：$type  ·  难度：$diff 星", PDFGenerator.MARGIN_PT + 20, currentY, textPaint)
                        currentY += 18
                    } catch (e: Exception) { }
                }

                if (wq.isHighFreq) {
                    val highFreqPaint = PDFGenerator.createTextPaint(11f, Color.RED)
                    PDFGenerator.drawText(canvas, "   ⚠ 高频错误", PDFGenerator.MARGIN_PT + 20, currentY, highFreqPaint)
                    currentY += 18
                }

                PDFGenerator.drawText(canvas, "   笔记：", PDFGenerator.MARGIN_PT + 20, currentY, textPaint)
                currentY += 5
                PDFGenerator.drawLine(canvas, PDFGenerator.MARGIN_PT + 60, currentY, PDFGenerator.A4_WIDTH_PT - PDFGenerator.MARGIN_PT - 20, currentY, linePaint)
                currentY += 25
            }

            currentY += 10
            PDFGenerator.drawLine(canvas, PDFGenerator.MARGIN_PT, currentY, PDFGenerator.A4_WIDTH_PT - PDFGenerator.MARGIN_PT, currentY, linePaint)
            currentY += 20
        }

        document.finishPage(page)
        return document
    }

    private fun inferSubject(knowledgePoint: String): String {
        return when {
            knowledgePoint.contains("函数") || knowledgePoint.contains("几何") || knowledgePoint.contains("代数") -> "数学"
            knowledgePoint.contains("力学") || knowledgePoint.contains("电磁") || knowledgePoint.contains("光学") || knowledgePoint.contains("物理") -> "物理"
            knowledgePoint.contains("化学") || knowledgePoint.contains("有机") || knowledgePoint.contains("反应") -> "化学"
            knowledgePoint.contains("生物") || knowledgePoint.contains("细胞") || knowledgePoint.contains("遗传") -> "生物"
            else -> "其他"
        }
    }
}