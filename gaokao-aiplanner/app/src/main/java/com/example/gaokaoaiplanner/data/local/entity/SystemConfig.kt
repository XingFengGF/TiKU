package com.example.gaokaoaiplanner.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "system_config")
data class SystemConfig(
    @PrimaryKey
    val id: Int = 1,
    val gaokaoDate: Long = 0L,
    val uiMode: UIMode = UIMode.LIGHT,
    val timeScene: TimeScene = TimeScene.DAY,
    val energyThreshold: Int = 30,
    val userAbilityBaseline: Int = 50,
    val apiProvider: String? = null,
    val textModel: String? = null,
    val imageModel: String? = null,
    val apiKey: String? = null,
    val apiBaseUrl: String? = null,
    val lastUpdateTime: Long = System.currentTimeMillis(),
    val dailyTaskLimit: Int = 3,
    val dailyImprovementCap: Float = 2.5f,
    val allowHardProblems: Boolean = true,
    val autoReduceOnLowEnergy: Boolean = true,
    val aiSuggestionEnabled: Boolean = true,
    val targetGaokaoScore: Int = 650,  // 用户自定义目标分数
    val scorePredictionMode: ScorePredictionMode = ScorePredictionMode.AI_ANALYSIS,  // 预测模式：AI分析/手动设置
    val lastPredictedScore: Float? = null,  // 上次预测分数（用于计算趋势）
    val predictedScoreHistory: String? = null,  // 预测分数历史记录，JSON数组
    val subjectFullScores: String? = null,  // 各学科满分值，JSON格式
    val targetProvince: String? = null,  // 目标省份
    val localModelEnabled: Boolean = false,  // 是否启用本地模型
    val localAIOnlyMode: Boolean = false,  // 是否仅使用本地AI
    // 题库服务器配置
    val tikuServerUrl: String? = null,           // 题库服务器地址（如 http://192.168.1.100:8000 ）
    val tikuApiKey: String? = null,              // 题库服务器API Key
    val recognitionMode: String? = null,          // 识别模式："ocr" / "ai_direct"
    val useTikuServer: Boolean = false            // 是否启用题库服务器
) {
    enum class UIMode {
        LIGHT,
        DARK,
        SYSTEM
    }

    enum class TimeScene {
        MORNING,
        DAY,
        NIGHT
    }
    
    enum class ScorePredictionMode {
        AI_ANALYSIS,  // AI智能分析（基于能力分）
        MANUAL_SET    // 用户手动设置
    }

    companion object {
        const val DEFAULT_PROVIDER = "智谱GLM"
        const val DEFAULT_TEXT_MODEL = "glm-4.7-flash"  // 最新免费文本模型
        const val DEFAULT_IMAGE_MODEL = "glm-4v"  // 推荐视觉模型，支持Base64且稳定
    }
}