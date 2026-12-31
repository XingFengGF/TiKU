package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exam_record")
data class ExamRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val imagePath: String,
    val multimodalResult: String = "",
    val judgmentResult: JudgmentResult,
    val relatedKnowledgePoints: String = "",
    val uploadTime: Long = System.currentTimeMillis(),
    val isProcessed: Boolean = false
) {
    enum class JudgmentResult {
        CORRECT,
        INCORRECT,
        UNKNOWN
    }
}