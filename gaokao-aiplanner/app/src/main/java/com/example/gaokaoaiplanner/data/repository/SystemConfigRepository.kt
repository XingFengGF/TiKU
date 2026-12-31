package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.SystemConfigDao
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import kotlinx.coroutines.flow.Flow

class SystemConfigRepository(
    private val systemConfigDao: SystemConfigDao
) {

    fun getSystemConfig(): Flow<SystemConfig?> =
        systemConfigDao.getSystemConfig()

    suspend fun getSystemConfigSync(): SystemConfig? =
        systemConfigDao.getSystemConfigSync()

    suspend fun getOrCreateConfig(): SystemConfig {
        return systemConfigDao.getSystemConfigSync() ?: run {
            val defaultConfig = SystemConfig()
            systemConfigDao.insertOrUpdateConfig(defaultConfig)
            defaultConfig
        }
    }

    suspend fun insertOrUpdateConfig(config: SystemConfig) =
        systemConfigDao.insertOrUpdateConfig(config)

    suspend fun updateConfig(config: SystemConfig) =
        systemConfigDao.updateConfig(config)

    suspend fun updateApiConfig(
        provider: String,
        textModel: String,
        imageModel: String,
        apiKey: String
    ) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                apiProvider = provider,
                textModel = textModel,
                imageModel = imageModel,
                apiKey = apiKey,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateApiBaseUrl(baseUrl: String) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                apiBaseUrl = baseUrl,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateGaokaoDate(gaokaoDate: Long) =
        systemConfigDao.updateGaokaoDate(gaokaoDate)

    suspend fun updateUiMode(uiMode: SystemConfig.UIMode) =
        systemConfigDao.updateUiMode(uiMode)

    suspend fun updateAbilityBaseline(baseline: Int) =
        systemConfigDao.updateAbilityBaseline(baseline)

    suspend fun updateEnergyThreshold(threshold: Int) =
        systemConfigDao.updateEnergyThreshold(threshold)

    suspend fun updateTimeScene(timeScene: SystemConfig.TimeScene) =
        systemConfigDao.updateTimeScene(timeScene)

    suspend fun updateDailyTaskLimit(limit: Int) =
        systemConfigDao.updateDailyTaskLimit(limit)

    suspend fun updateDailyImprovementCap(cap: Float) =
        systemConfigDao.updateDailyImprovementCap(cap)

    suspend fun updateAllowHardProblems(allow: Boolean) =
        systemConfigDao.updateAllowHardProblems(allow)

    suspend fun updateAutoReduceOnLowEnergy(autoReduce: Boolean) =
        systemConfigDao.updateAutoReduceOnLowEnergy(autoReduce)

    suspend fun updateAiSuggestionEnabled(enabled: Boolean) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                aiSuggestionEnabled = enabled,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateFuseParams(taskLimit: Int, improvementCap: Float) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                dailyTaskLimit = taskLimit,
                dailyImprovementCap = improvementCap,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }
    
    /**
     * 更新分数预测配置
     */
    suspend fun updateScorePredictionConfig(
        mode: SystemConfig.ScorePredictionMode,
        targetScore: Int
    ) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                scorePredictionMode = mode,
                targetGaokaoScore = targetScore,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }
    
    /**
     * 更新上次预测分数
     */
    suspend fun updateLastPredictedScore(score: Float) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                lastPredictedScore = score,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }
    
    /**
     * 更新预测分数历史
     */
    suspend fun updatePredictedScoreHistory(historyJson: String) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                predictedScoreHistory = historyJson,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }
    
    /**
     * 更新科目满分配置
     */
    suspend fun updateSubjectFullScores(subjectScoresJson: String) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                subjectFullScores = subjectScoresJson,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }

    /**
     * 更新本地模型启用状态
     */
    suspend fun updateLocalModelEnabled(enabled: Boolean) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                localModelEnabled = enabled,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }

    /**
     * 获取本地模型是否启用
     */
    suspend fun isLocalModelEnabled(): Boolean {
        return getOrCreateConfig().localModelEnabled
    }
    
    /**
     * 更新本地AI仅模式状态
     */
    suspend fun updateLocalAIOnlyMode(onlyMode: Boolean) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                localAIOnlyMode = onlyMode,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }
    
    /**
     * 获取本地AI仅模式状态
     */
    suspend fun isLocalAIOnlyMode(): Boolean {
        return getOrCreateConfig().localAIOnlyMode
    }
    
    /**
     * 更新识别模式
     */
    suspend fun updateRecognitionMode(mode: String) {
        val config = getOrCreateConfig()
        systemConfigDao.insertOrUpdateConfig(
            config.copy(
                recognitionMode = mode,
                lastUpdateTime = System.currentTimeMillis()
            )
        )
    }
}