package com.example.gaokaoaiplanner.core.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import java.text.SimpleDateFormat
import java.util.*

class StatsPdfBuilder {

    private val dateFormat = SimpleDateFormat("yyyy年MM月dd日", Locale.CHINA)

    suspend fun generateStatsReport(abilities: List<KnowledgePointAbility>): PdfDocument {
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
        PDFGenerator.drawCenteredText(canvas, "学习能力分析报告", PDFGenerator.A4_WIDTH_PT / 2f, currentY, titlePaint)
        currentY += 40

        val datePaint = PDFGenerator.createTextPaint(12f, Color.GRAY)
        PDFGenerator.drawText(canvas, "生成日期：${dateFormat.format(Date())}", PDFGenerator.MARGIN_PT, currentY, datePaint)
        currentY += 30

        val textPaint = PDFGenerator.createTextPaint(12f)
        val headerPaint = PDFGenerator.createTextPaint(14f, isBold = true)
        val linePaint = PDFGenerator.createLinePaint()

        val subjectScores = abilities.groupBy { it.subject }.mapValues { entry ->
            entry.value.map { it.abilityScore }.average().toInt()
        }

        PDFGenerator.drawText(canvas, "学科平均能力分", PDFGenerator.MARGIN_PT, currentY, headerPaint)
        currentY += 25

        val colWidths = listOf(120f, 100f)
        subjectScores.forEach { (subject, score) ->
            PDFGenerator.drawTableRow(
                canvas, listOf(subject, "$score 分"),
                colWidths, PDFGenerator.MARGIN_PT, currentY, textPaint, linePaint, 25f
            )
            currentY += 25
        }

        currentY += 30
        PDFGenerator.drawText(canvas, "知识点详情", PDFGenerator.MARGIN_PT, currentY, headerPaint)
        currentY += 25

        val detailColWidths = listOf(100f, 180f, 80f, 80f, 60f)
        PDFGenerator.drawTableRow(
            canvas, listOf("学科", "知识点", "能力分", "考频", "状态"),
            detailColWidths, PDFGenerator.MARGIN_PT, currentY, headerPaint, linePaint, 25f
        )
        currentY += 25

        abilities.forEach { ability ->
            val status = when {
                ability.abilityScore < 40 -> "薄弱"
                ability.abilityScore < 70 -> "一般"
                else -> "良好"
            }
            PDFGenerator.drawTableRow(
                canvas, listOf(ability.subject, ability.knowledgePoint, "${ability.abilityScore}分", "${ability.examFrequency}次", status),
                detailColWidths, PDFGenerator.MARGIN_PT, currentY, textPaint, linePaint, 25f
            )
            currentY += 25

            if (currentY > PDFGenerator.A4_HEIGHT_PT - PDFGenerator.MARGIN_PT - 50) {
                document.finishPage(page)
                return document
            }
        }

        currentY += 20
        val avgScore = if (abilities.isNotEmpty()) abilities.map { it.abilityScore }.average().toInt() else 0
        val totalPoints = abilities.size
        PDFGenerator.drawText(canvas, "整体平均能力分：$avgScore 分  |  共追踪 $totalPoints 个知识点", PDFGenerator.MARGIN_PT, currentY, headerPaint)

        document.finishPage(page)
        return document
    }
}