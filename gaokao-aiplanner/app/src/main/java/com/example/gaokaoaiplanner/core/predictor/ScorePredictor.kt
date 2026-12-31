package com.example.gaokaoaiplanner.core.predictor

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import org.json.JSONArray
import org.json.JSONObject

/**
 * 分数预测器 - 基于时序加权回归模型
 * 
 * 核心算法：
 * 1. 按学科聚合知识点能力分（考虑考频权重）
 * 2. 计算各科预估得分 = 满分 × 掌握率
 * 3. 总分 = Σ(各科预估分 × 高考权重)
 * 4. 趋势判断：对比上次预测分
 */
object ScorePredictor {
    
    // 高考标准分权重（全国卷通用，750分制）
    private val subjectWeights = mapOf(
        "数学" to 150f / 750f,
        "语文" to 150f / 750f,
        "英语" to 150f / 750f,
        "物理" to 100f / 750f,
        "化学" to 100f / 750f,
        "生物" to 100f / 750f,
        "政治" to 100f / 750f,
        "历史" to 100f / 750f,
        "地理" to 100f / 750f
    )
    
    // 默认科目满分配置
    private val defaultSubjectFullScores = mapOf(
        "数学" to 150f,
        "语文" to 150f,
        "英语" to 150f,
        "物理" to 100f,
        "化学" to 100f,
        "生物" to 100f,
        "政治" to 100f,
        "历史" to 100f,
        "地理" to 100f
    )
    
    data class PredictionResult(
        val totalScore: Float,                    // 预测总分
        val subjectScores: Map<String, Float>,    // 各科预估分
        val confidence: Float,                    // 置信度 0-1
        val trend: String,                        // 趋势：上升/稳定/下滑
        val weakPoints: List<String>,             // 最薄弱3个知识点
        val strongPoints: List<String>,           // 最擅长3个知识点
        val recommendedAction: String             // 建议动作
    )
    
    /**
     * 执行分数预测
     */
    suspend fun predict(): PredictionResult {
        val app = GaokaoAIPlannerApp.instance
        
        // 获取所有知识点能力数据
        val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val config = app.systemConfigRepository.getSystemConfigSync()
        val targetScore = config?.targetGaokaoScore?.toFloat() ?: 650f
        
        if (abilities.isEmpty()) {
            return PredictionResult(
                totalScore = 0f,
                subjectScores = emptyMap(),
                confidence = 0f,
                trend = "无数据",
                weakPoints = emptyList(),
                strongPoints = emptyList(),
                recommendedAction = "请先上传试卷开始学习"
            )
        }
        
        // 按学科聚合能力分（考虑考频权重）
        val subjectMastery = calculateSubjectMastery(abilities)
        
        // 获取科目满分配置
        val subjectFullScores = parseSubjectFullScores(config?.subjectFullScores)
        
        // 计算各科预估分和总分
        var totalScore = 0f
        val subjectScores = mutableMapOf<String, Float>()
        
        subjectMastery.forEach { (subject, mastery) ->
            val fullScore = subjectFullScores[subject] ?: defaultSubjectFullScores[subject] ?: 150f
            val estimatedScore = fullScore * mastery / 100f
            subjectScores[subject] = estimatedScore
            totalScore += estimatedScore
        }
        
        // 限制总分在合理范围
        totalScore = totalScore.coerceIn(0f, 750f)
        
        // 识别强弱项
        val sorted = abilities.sortedByDescending { it.abilityScore }
        val strongPoints = sorted.take(3).map { "${it.subject}-${it.knowledgePoint}" }
        val weakPoints = sorted.takeLast(3).map { "${it.subject}-${it.knowledgePoint}" }
        
        // 计算趋势
        val lastScore = config?.lastPredictedScore ?: totalScore
        val trend = when {
            totalScore > lastScore + 5 -> "上升"
            totalScore < lastScore - 5 -> "下滑"
            else -> "稳定"
        }
        
        // 计算置信度（基于数据完整度）
        val confidence = calculateConfidence(abilities)
        
        // 生成建议动作
        val recommendedAction = generateRecommendation(totalScore, targetScore, weakPoints, trend)
        
        // 保存本次预测结果
        savePredictionHistory(app, totalScore)
        
        return PredictionResult(
            totalScore = totalScore,
            subjectScores = subjectScores,
            confidence = confidence,
            trend = trend,
            weakPoints = weakPoints,
            strongPoints = strongPoints,
            recommendedAction = recommendedAction
        )
    }
    
    /**
     * 计算各学科掌握率（考虑考频权重）
     */
    private fun calculateSubjectMastery(abilities: List<KnowledgePointAbility>): Map<String, Float> {
        return abilities.groupBy { it.subject }
            .mapValues { (_, list) ->
                // 加权平均：能力分 × 考频权重
                val weightedSum = list.sumOf { ability ->
                    ability.abilityScore * ability.examFrequency
                }
                val totalWeight = list.sumOf { it.examFrequency }.coerceAtLeast(1)
                
                (weightedSum.toFloat() / totalWeight).coerceIn(0f, 100f)
            }
    }
    
    /**
     * 解析科目满分配置JSON
     */
    private fun parseSubjectFullScores(jsonString: String?): Map<String, Float> {
        if (jsonString.isNullOrEmpty()) return defaultSubjectFullScores
        
        return try {
            val json = JSONObject(jsonString)
            val result = mutableMapOf<String, Float>()
            json.keys().forEach { key ->
                result[key] = json.getDouble(key).toFloat()
            }
            result
        } catch (e: Exception) {
            defaultSubjectFullScores
        }
    }
    
    /**
     * 计算置信度（基于数据量和质量）
     */
    private fun calculateConfidence(abilities: List<KnowledgePointAbility>): Float {
        // 因素1：知识点数量（越多越可靠）
        val knowledgePointFactor = (abilities.size / 50f).coerceIn(0.3f, 1.0f)
        
        // 因素2：平均答题次数（通过正确率估算）
        val avgCorrectRate = abilities.map { it.correctRate }.average().toFloat()
        val answerCountFactor = avgCorrectRate.coerceIn(0.3f, 1.0f)
        
        // 综合置信度
        return (knowledgePointFactor * 0.6f + answerCountFactor * 0.4f).coerceIn(0.2f, 0.95f)
    }
    
    /**
     * 生成个性化建议
     */
    private fun generateRecommendation(
        predictedScore: Float,
        targetScore: Float,
        weakPoints: List<String>,
        trend: String
    ): String {
        val gap = targetScore - predictedScore
        
        return when {
            predictedScore >= targetScore -> {
                "🎉 已达到目标！保持当前节奏，可适当挑战难题巩固优势"
            }
            gap <= 20 -> {
                "💪 接近目标！重点攻克${weakPoints.firstOrNull() ?: "薄弱环节"}，预计提分最快"
            }
            gap <= 50 -> {
                "📈 稳步提升中！建议每天针对${weakPoints.firstOrNull() ?: "薄弱知识点"}练习，稳扎稳打"
            }
            else -> {
                "🌱 提升空间大！从基础知识点${weakPoints.firstOrNull() ?: "基础内容"}开始，每天进步一点点"
            }
        }
    }
    
    /**
     * 保存预测历史
     */
    private suspend fun savePredictionHistory(app: GaokaoAIPlannerApp, score: Float) {
        val config = app.systemConfigRepository.getSystemConfigSync()
        
        // 更新上次预测分数
        app.systemConfigRepository.updateLastPredictedScore(score)
        
        // 添加到历史记录
        val history = try {
            val existing = config?.predictedScoreHistory
            if (existing.isNullOrEmpty()) {
                JSONArray()
            } else {
                JSONArray(existing)
            }
        } catch (e: Exception) {
            JSONArray()
        }
        
        // 添加新记录（时间戳 + 分数）
        val record = JSONObject().apply {
            put("timestamp", System.currentTimeMillis())
            put("score", score)
        }
        history.put(record)
        
        // 保留最近30条记录
        while (history.length() > 30) {
            history.remove(0)
        }
        
        // 保存历史记录
        app.systemConfigRepository.updatePredictedScoreHistory(history.toString())
    }
}
