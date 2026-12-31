package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 模拟考试记录表
 */
@Entity(tableName = "mock_exam_record")
data class MockExamRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val examName: String,           // 考试名称（如“一模”、“二模”）
    val examDate: Long,             // 考试日期
    val subject: String,            // 科目
    val score: Float,               // 得分
    val totalScore: Float,          // 总分
    val rank: Int? = null,          // 班级/学校排名
    val totalRank: Int? = null      // 全市/全省排名
)
