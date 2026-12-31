package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * AI用户画像快照
 * 每次AI分析后更新，形成用户画像的时间序列
 */
@Entity(tableName = "user_persona_snapshot")
data class UserPersonaSnapshot(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    // ====== 学习风格画像 ======
    val learningStyle: String = "",           // AI识别的学习风格（如"视觉型"、"逻辑推理型"）
    val peakStudyHours: String = "",          // 高效学习时段（如"8:00-10:00, 15:00-17:00"）
    val optimalSessionLength: Int = 45,       // 最佳单次学习时长（分钟）
    val fatiguePattern: String = "",          // 疲劳模式（如"连续学习40分钟后效率骤降"）

    // ====== 学科能力画像 ======
    val subjectProfile: String = "",          // JSON: 各学科能力雷达图数据
    val strongSubjects: String = "",          // JSON: 优势学科列表
    val weakSubjects: String = "",            // JSON: 薄弱学科列表
    val crossSubjectInsight: String = "",     // AI跨学科分析洞察

    // ====== 错误模式画像 ======
    val errorPatterns: String = "",           // JSON: 常见错误模式列表
    val errorTrend: String = "",              // 错误趋势分析（如"计算错误率在下降"）
    val conceptualGaps: String = "",          // JSON: 概念薄弱点列表

    // ====== 学习进度画像 ======
    val overallProgress: Float = 0f,          // 总体进度 0-1
    val predictedGaokaoScore: Float = 0f,     // AI预测高考分数
    val scoreTrend: String = "stable",        // 分数趋势: rising/stable/declining
    val daysToGaokao: Int = 0,                // 距高考天数

    // ====== AI个性化建议 ======
    val personalizedStrategy: String = "",    // AI个性化提分策略
    val priorityKnowledgePoints: String = "", // JSON: 优先攻克知识点
    val riskWarnings: String = "",            // JSON: 风险预警列表

    // ====== 元数据 ======
    val snapshotVersion: Int = 1,             // 画像版本号
    val dataPointsUsed: Int = 0,              // 生成此画像使用的数据点数
    val aiConfidence: Float = 0f,             // AI对画像的置信度 0-1
    val createTime: Long = System.currentTimeMillis(),
    val updateTime: Long = System.currentTimeMillis()
) {
    companion object {
        const val MAX_SNAPSHOTS = 30  // 最多保留30个快照
    }
}
