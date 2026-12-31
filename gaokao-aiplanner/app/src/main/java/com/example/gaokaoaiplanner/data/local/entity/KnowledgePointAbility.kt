package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.Ignore
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

@Entity(
    tableName = "knowledge_point_ability",
    indices = [
        androidx.room.Index(value = ["parentId"]),
        androidx.room.Index(value = ["subject"]),
        androidx.room.Index(value = ["abilityScore"]),
        androidx.room.Index(value = ["updateTime"]),
        androidx.room.Index(value = ["examFrequency"]),
        androidx.room.Index(value = ["subject", "parentId"])
    ]
)
data class KnowledgePointAbility(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val subject: String,
    val knowledgePoint: String,
    val abilityScore: Int = 50,           // 能力分 0-100
    val correctRate: Float = 0.0f,        // 正确率 0-1
    val timeDecayFactor: Float = 1.0f,    // 时间衰减因子
    val errorPenaltyFactor: Float = 1.0f, // 错误惩罚因子
    val updateTime: Long = System.currentTimeMillis(),
    val examFrequency: Int = 3,           // 考频权重 1-5
    // IRT模型相关字段
    val theta: Float = 0.0f,              // 学生能力参数 θ (-3 to +3)
    val itemDifficulty: Float = 0.0f,     // 题目难度参数 b (-3 to +3)
    val masteryProbability: Float = 0.5f, // 掌握概率 P(θ) 0-1
    // 艾宾浩斯遗忘曲线相关字段
    val memoryStrength: Float = 1.0f,     // 记忆强度 s (初始1.0)
    val lastReviewTime: Long = System.currentTimeMillis(), // 上次复习时间
    val reviewCount: Int = 0,             // 复习次数
    // 树形结构字段
    val parentId: Long? = null,           // 父节点ID
    val level: Int = 1,                   // 层级（1章 2节 3模型）
    val sortOrder: Int = 0,               // 同级排序
    // 维度关联字段
    val dimensionId: Long? = null,        // 关联 AbilityDimension，表示该知识点主要考察的维度
    // 考纲分值权重
    val examScoreWeight: Float = 1.0f,     // 高考分值权重（重庆考纲）
    // 知识点重要性因子
    val importanceFactor: Float = 0.0f,     // 知识点重要性因子（基于考频和错误率）
    // 平均学习时间（小时）
    val averageLearningHours: Float = 0.0f, // 掌握该知识点的平均学习时间（小时）
    // Leitner间隔重复系统字段
    val boxLevel: Int = 0,                  // 记忆盒级别（1-5）
    // 【修复】平台期检测字段
    @ColumnInfo(name = "is_plateau")
    val isPlateau: Boolean = false,         // 是否处于平台期
    // 题目类型和考试技能字段（保留以兼容数据库结构）
    val questionType: String = "",          // 题目类型
    val examSkill: String = "",             // 考试技能
    // 考试趋势字段
    val examTrend: String = "stable"        // 考试趋势: "up"(上升), "down"(下降), "stable"(稳定)
) {
    @Ignore
    var children: MutableList<KnowledgePointAbility> = mutableListOf()
    
    companion object {
        const val MIN_SCORE = 0
        const val MAX_SCORE = 100
        const val INITIAL_SCORE = 50
        const val DECAY_RATE = 0.95f
        const val PENALTY_RATE = 0.9f
        const val MIN_EXAM_FREQUENCY = 1
        const val MAX_EXAM_FREQUENCY = 5
    }
}