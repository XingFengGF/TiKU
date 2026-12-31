package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(
    tableName = "learning_task",
    indices = [
        androidx.room.Index(value = ["createTime", "completionStatus"])
    ]
)
data class LearningTask(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val knowledgePointId: Long,
    val taskType: TaskType,
    val completionStatus: CompletionStatus = CompletionStatus.PENDING,
    val completionRate: Float = 0.0f,
    val expectedScoreImprovement: Int = 0,
    val relatedWrongQuestions: String = "",
    val createTime: Long = System.currentTimeMillis(),
    val completeTime: Long? = null,
    val questionFeature: String = "{}",
    val recommendedQuestionCount: Int = 10,
    val isLockedByUser: Boolean = false
) {
    enum class TaskType {
        REVIEW,
        PRACTICE,
        TEST,
        WEAKness_IMPROVEMENT
    }

    enum class CompletionStatus {
        PENDING,
        IN_PROGRESS,
        COMPLETED,
        SKIPPED,
        POSTPONED
    }
}
