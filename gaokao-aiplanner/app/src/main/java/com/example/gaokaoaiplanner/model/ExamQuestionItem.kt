package com.example.gaokaoaiplanner.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/**
 * 试卷题目识别结果项（用于确认页）
 */
@Parcelize
data class ExamQuestionItem(
    val questionNumber: String,        // 题号
    val userAnswer: String,            // 用户答案（从答题卡识别）
    val standardAnswer: String,        // 标准答案（如果有）
    val aiJudgedCorrect: Boolean,      // AI 原始判断
    var userConfirmedCorrect: Boolean, // 用户确认后的正误（可修改）
    val knowledgePoint: String,        // 知识点
    val questionType: String,          // 题型
    val difficulty: Int,               // 难度 1-5
    val errorReason: String,           // 错误原因
    val confidence: Float,              // 识别置信度 0-1
    val sourceImageIndex: Int = 0     // 图片来源索引
) : Parcelable {
    
    fun withStudentAnswer(answer: String): ExamQuestionItem {
        return ExamQuestionItem(
            questionNumber = questionNumber,
            userAnswer = answer,
            standardAnswer = standardAnswer,
            aiJudgedCorrect = aiJudgedCorrect,
            userConfirmedCorrect = userConfirmedCorrect,
            knowledgePoint = knowledgePoint,
            questionType = questionType,
            difficulty = difficulty,
            errorReason = errorReason,
            confidence = confidence,
            sourceImageIndex = sourceImageIndex
        )
    }
}