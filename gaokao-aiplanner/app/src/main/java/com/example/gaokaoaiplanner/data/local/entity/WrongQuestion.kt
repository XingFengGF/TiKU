package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "wrong_question")
data class WrongQuestion(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val examPoint: String,
    val subject: String = "其他", // 科目：语文、数学、英语、物理、化学、生物、其他
    val errorType: ErrorType,
    val errorCount: Int = 1,
    val correctCount: Int = 0,
    val questionFeature: String = "",
    val inputMethod: InputMethod,
    val relatedKnowledgePointId: Long? = null,
    val createTime: Long = System.currentTimeMillis(),
    val isHighFreq: Boolean = false,
    val firstErrorTime: Long = System.currentTimeMillis(),
    val lastErrorTime: Long = System.currentTimeMillis(),
    // 新增：详细分析字段
    val errorReason: String = "",           // 错误原因详细描述
    val difficulty: Int = 3,                // 难度等级 1-5
    val knowledgeTags: String = "",         // 知识点标签列表（JSON数组）
    val questionContent: String = "",       // 题目内容
    val userAnswer: String = "",            // 用户答案
    val correctAnswer: String = "",         // 正确答案
    val analysisText: String = ""           // AI分析的完整文本
) {
    enum class ErrorType {
        MISREAD,
        CALCULATION_ERROR,
        CONCEPT_CONFUSION,
        METHOD_WRONG,
        OTHER
    }

    enum class InputMethod {
        MULTIMODAL_SCAN,
        MANUAL_ENTRY
    }
}