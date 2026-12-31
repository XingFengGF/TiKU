package com.example.gaokaoaiplanner.core.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import com.example.gaokaoaiplanner.core.ai.AIScene
import com.example.gaokaoaiplanner.core.ai.LocalFallbackProvider
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.example.gaokaoaiplanner.data.repository.KnowledgePointAbilityRepository
import java.text.SimpleDateFormat
import java.util.*

class PlanPdfBuilder(
    private val knowledgePointRepo: KnowledgePointAbilityRepository
) {
    private val dateFormat = SimpleDateFormat("yyyy年MM月dd日", Locale.CHINA)

    suspend fun generateDailyPlan(tasks: List<LearningTask>): PdfDocument {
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
        PDFGenerator.drawCenteredText(canvas, "今日学习计划", PDFGenerator.A4_WIDTH_PT / 2f, currentY, titlePaint)
        currentY += 40

        val infoPaint = PDFGenerator.createTextPaint(12f, Color.DKGRAY)
        val daysLeft = TimeManager.getDaysUntilExam()
        val todayStr = dateFormat.format(Date())
        PDFGenerator.drawText(canvas, "日期：$todayStr", PDFGenerator.MARGIN_PT, currentY, infoPaint)
        PDFGenerator.drawText(canvas, "距离高考：$daysLeft 天", PDFGenerator.A4_WIDTH_PT - PDFGenerator.MARGIN_PT - 120, currentY, infoPaint)
        currentY += 20

        val motivation = LocalFallbackProvider.getFallback(AIScene.MORNING_MOTIVATION)
        val motPaint = PDFGenerator.createTextPaint(14f, Color.BLUE)
        PDFGenerator.drawText(canvas, "「$motivation」", PDFGenerator.MARGIN_PT, currentY, motPaint)
        currentY += 30

        val linePaint = PDFGenerator.createLinePaint()
        PDFGenerator.drawLine(canvas, PDFGenerator.MARGIN_PT, currentY, PDFGenerator.A4_WIDTH_PT - PDFGenerator.MARGIN_PT, currentY, linePaint)
        currentY += 20

        val headerPaint = PDFGenerator.createTextPaint(14f, isBold = true)
        val colWidths = listOf(80f, 180f, 80f, 80f, 70f)
        val startX = PDFGenerator.MARGIN_PT
        PDFGenerator.drawTableRow(
            canvas, listOf("科目", "知识点", "建议题量", "预计提分", "完成"),
            colWidths, startX, currentY, headerPaint, linePaint, 30f
        )
        currentY += 30

        val textPaint = PDFGenerator.createTextPaint(12f)
        val checkboxSize = 12f
        tasks.forEach { task ->
            val ability = knowledgePointRepo.getAbilityById(task.knowledgePointId)
            val subject = ability?.subject ?: "未知"
            val pointName = ability?.knowledgePoint ?: "未知"
            val questionCount = task.recommendedQuestionCount
            val improvement = task.expectedScoreImprovement

            PDFGenerator.drawTableRow(
                canvas, listOf(subject, pointName, questionCount.toString(), improvement.toString(), ""),
                colWidths, startX, currentY, textPaint, linePaint, 30f
            )
            val checkboxX = startX + colWidths[0] + colWidths[1] + colWidths[2] + colWidths[3] + 8
            val checkboxY = currentY + 20
            PDFGenerator.drawCheckbox(canvas, checkboxX, checkboxY, checkboxSize, linePaint)
            currentY += 30
        }

        currentY += 20
        val totalImprovement = tasks.sumOf { it.expectedScoreImprovement.toDouble() }.toFloat()
        PDFGenerator.drawText(canvas, "今日预计总提分：${String.format("%.1f", totalImprovement)} 分", PDFGenerator.MARGIN_PT, currentY, headerPaint)
        currentY += 30
        PDFGenerator.drawCenteredText(canvas, "保持节奏，稳步前行！", PDFGenerator.A4_WIDTH_PT / 2f, currentY, motPaint)

        document.finishPage(page)
        return document
    }

    suspend fun generateWeeklyPlan(tasksByDay: Map<String, List<LearningTask>>): PdfDocument {
        val document = PDFGenerator.createDocument()
        var pageNumber = 1

        tasksByDay.entries.forEach { (dayLabel, tasks) ->
            val pageInfo = PdfDocument.PageInfo.Builder(
                PDFGenerator.A4_WIDTH_PT,
                PDFGenerator.A4_HEIGHT_PT,
                pageNumber
            ).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas
            var currentY = PDFGenerator.MARGIN_PT

            val titlePaint = PDFGenerator.createTextPaint(20f, isBold = true)
            PDFGenerator.drawCenteredText(canvas, "$dayLabel 学习计划", PDFGenerator.A4_WIDTH_PT / 2f, currentY, titlePaint)
            currentY += 35

            val linePaint = PDFGenerator.createLinePaint()
            val headerPaint = PDFGenerator.createTextPaint(12f, isBold = true)
            val textPaint = PDFGenerator.createTextPaint(11f)
            val colWidths = listOf(70f, 160f, 60f, 60f, 50f)
            val startX = PDFGenerator.MARGIN_PT

            PDFGenerator.drawTableRow(
                canvas, listOf("科目", "知识点", "题量", "预计", "完成"),
                colWidths, startX, currentY, headerPaint, linePaint, 25f
            )
            currentY += 25

            tasks.forEach { task ->
                val ability = knowledgePointRepo.getAbilityById(task.knowledgePointId)
                val subject = ability?.subject ?: "未知"
                val pointName = ability?.knowledgePoint ?: "未知"

                PDFGenerator.drawTableRow(
                    canvas, listOf(subject, pointName, task.recommendedQuestionCount.toString(), "+${task.expectedScoreImprovement}", ""),
                    colWidths, startX, currentY, textPaint, linePaint, 25f
                )
                val checkboxX = startX + colWidths[0] + colWidths[1] + colWidths[2] + colWidths[3] + 5
                val checkboxY = currentY + 17
                PDFGenerator.drawCheckbox(canvas, checkboxX, checkboxY, 10f, linePaint)
                currentY += 25
            }

            document.finishPage(page)
            pageNumber++
        }

        return document
    }
}