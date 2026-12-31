package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.core.ai.AIDispatcher
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 少样本知识追踪引擎
 * 利用大模型根据模考成绩预估各知识点的初始掌握率
 * 
 * 核心功能：
 * 1. 模考成绩分析：分析用户的模考成绩
 * 2. 知识点掌握率预估：基于成绩预估各知识点的初始掌握率
 * 3. 快速冷启动：为新用户快速建立能力画像
 * 4. 模型提示词设计：设计有效的大模型提示词
 * 
 * 设计考虑：
 * - 高效：冷启动时间小于30秒
 * - 准确：预估误差小于20%
 * - 实用：适用于不同学科和考试类型
 */
object FewShotKnowledgeTracing {

    /**
     * 模考成绩数据类
     */
    data class ExamScore(
        val subject: String,       // 学科
        val score: Float,          // 分数
        val fullScore: Float,      // 满分
        val examType: String       // 考试类型（如：月考、模考、联考）
    )

    /**
     * 掌握率预估结果
     */
    data class MasteryEstimationResult(
        val knowledgePointId: Long,  // 知识点ID
        val masteryProbability: Float, // 掌握概率
        val confidence: Float,       // 预估置信度
        val reasoning: String        // 预估理由
    )

    /**
     * 批量预估结果
     */
    data class BatchEstimationResult(
        val results: List<MasteryEstimationResult>,
        val overallConfidence: Float,
        val processingTime: Long
    )

    // 学科知识点映射
    private val subjectKnowledgePoints = mutableMapOf<String, List<KnowledgePointAbility>>()

    /**
     * 初始化学科知识点映射
     */
    fun initialize(knowledgePoints: List<KnowledgePointAbility>) {
        subjectKnowledgePoints.clear()
        // 按学科分组知识点
        knowledgePoints.groupBy { it.subject }.forEach { (subject, points) ->
            subjectKnowledgePoints[subject] = points
        }
    }

    /**
     * 根据模考成绩预估知识点掌握率
     */
    suspend fun estimateMasteryFromExamScores(
        examScores: List<ExamScore>,
        knowledgePoints: List<KnowledgePointAbility>
    ): BatchEstimationResult = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()
        val results = mutableListOf<MasteryEstimationResult>()

        // 初始化学科知识点映射
        initialize(knowledgePoints)

        // 处理每个学科的成绩
        for (examScore in examScores) {
            val subject = examScore.subject
            val score = examScore.score
            val fullScore = examScore.fullScore
            val examType = examScore.examType

            // 计算得分率
            val scoreRate = (score / fullScore).coerceIn(0.0f, 1.0f)

            // 获取该学科的知识点
            val subjectPoints = subjectKnowledgePoints.getOrDefault(subject, emptyList())
            if (subjectPoints.isEmpty()) continue

            // 为每个知识点生成预估
            for (knowledgePoint in subjectPoints) {
                val estimation = estimateSingleKnowledgePoint(
                    subject = subject,
                    scoreRate = scoreRate,
                    knowledgePoint = knowledgePoint,
                    examType = examType
                )
                results.add(estimation)
            }
        }

        // 计算整体置信度
        val overallConfidence = if (results.isEmpty()) {
            0.0f
        } else {
            results.map { it.confidence }.average().toFloat()
        }

        val processingTime = System.currentTimeMillis() - startTime

        BatchEstimationResult(
            results = results,
            overallConfidence = overallConfidence,
            processingTime = processingTime
        )
    }

    /**
     * 预估单个知识点的掌握率
     */
    private suspend fun estimateSingleKnowledgePoint(
        subject: String,
        scoreRate: Float,
        knowledgePoint: KnowledgePointAbility,
        examType: String
    ): MasteryEstimationResult = withContext(Dispatchers.IO) {
        try {
            // 生成提示词
            val prompt = buildPrompt(
                subject = subject,
                scoreRate = scoreRate,
                knowledgePoint = knowledgePoint,
                examType = examType
            )

            // 调用大模型
            val response = AIDispatcher.generateContent(prompt)

            // 解析模型响应
            val (masteryProbability, confidence, reasoning) = parseModelResponse(response)

            MasteryEstimationResult(
                knowledgePointId = knowledgePoint.id,
                masteryProbability = masteryProbability,
                confidence = confidence,
                reasoning = reasoning
            )
        } catch (e: Exception) {
            // 出错时使用基于得分率的简单预估
            val baseEstimation = scoreRate * 0.8f + 0.1f // 基础预估
            val confidence = 0.5f // 较低的置信度
            val reasoning = "基于得分率的默认预估"

            MasteryEstimationResult(
                knowledgePointId = knowledgePoint.id,
                masteryProbability = baseEstimation.coerceIn(0.0f, 1.0f),
                confidence = confidence,
                reasoning = reasoning
            )
        }
    }

    /**
     * 构建大模型提示词
     */
    private fun buildPrompt(
        subject: String,
        scoreRate: Float,
        knowledgePoint: KnowledgePointAbility,
        examType: String
    ): String {
        val scorePercentage = (scoreRate * 100).toInt()
        val importanceLevel = when (knowledgePoint.importanceFactor) {
            in 0.8f..1.0f -> "高"
            in 0.5f..0.8f -> "中"
            else -> "低"
        }

        return """
        你是一位专业的教育评估专家，擅长根据学生的考试成绩预估其对各个知识点的掌握程度。

        请根据以下信息，预估学生对特定知识点的掌握概率（0-1之间的数值）：

        学科：$subject
       考试类型：$examType
       学生得分：${scorePercentage}%（相对于满分）
       知识点名称：${knowledgePoint.knowledgePoint}
       知识点重要性：$importanceLevel
       知识点层级：${knowledgePoint.level}

        请按照以下格式输出：
        掌握概率：[0-1之间的数值]
        置信度：[0-1之间的数值，表示预估的可信度]
        理由：[详细说明预估的理由，包括得分与知识点掌握程度的关系]
        """.trimIndent()
    }

    /**
     * 解析模型响应
     */
    private fun parseModelResponse(response: String): Triple<Float, Float, String> {
        try {
            // 提取掌握概率
            val masteryMatch = Regex("掌握概率：([0-9.]+)").find(response)
            val masteryProbability = masteryMatch?.groupValues?.get(1)?.toFloatOrNull() ?: 0.5f

            // 提取置信度
            val confidenceMatch = Regex("置信度：([0-9.]+)").find(response)
            val confidence = confidenceMatch?.groupValues?.get(1)?.toFloatOrNull() ?: 0.5f

            // 提取理由
            val reasoningMatch = Regex("理由：(.*)", RegexOption.DOT_MATCHES_ALL).find(response)
            val reasoning = reasoningMatch?.groupValues?.get(1)?.trim() ?: "基于考试成绩的预估"

            return Triple(
                masteryProbability.coerceIn(0.0f, 1.0f),
                confidence.coerceIn(0.0f, 1.0f),
                reasoning
            )
        } catch (e: Exception) {
            // 解析失败时返回默认值
            return Triple(0.5f, 0.5f, "解析模型响应失败，使用默认预估")
        }
    }

    /**
     * 基于预估结果创建知识点能力数据
     */
    fun createKnowledgePointAbilities(
        estimationResults: List<MasteryEstimationResult>,
        knowledgePoints: List<KnowledgePointAbility>
    ): List<KnowledgePointAbility> {
        val knowledgePointMap = knowledgePoints.associateBy { it.id }
        val abilities = mutableListOf<KnowledgePointAbility>()

        for (result in estimationResults) {
            val knowledgePoint = knowledgePointMap[result.knowledgePointId]
            if (knowledgePoint != null) {
                // 基于掌握概率计算能力参数
                val theta = (result.masteryProbability - 0.5f) * 6.0f // 映射到 [-3, 3]
                val abilityScore = (result.masteryProbability * 100).toInt().coerceIn(0, 100)

                val ability = KnowledgePointAbility(
                    id = knowledgePoint.id,
                    subject = knowledgePoint.subject,
                    knowledgePoint = knowledgePoint.knowledgePoint,
                    theta = theta.coerceIn(-3.0f, 3.0f),
                    itemDifficulty = 0.0f, // 默认难度
                    masteryProbability = result.masteryProbability,
                    memoryStrength = 1.0f, // 初始记忆强度
                    lastReviewTime = System.currentTimeMillis(),
                    reviewCount = 0,
                    abilityScore = abilityScore,
                    examFrequency = knowledgePoint.examFrequency,
                    importanceFactor = knowledgePoint.importanceFactor,
                    errorPenaltyFactor = 1.0f, // 默认惩罚因子
                    examScoreWeight = knowledgePoint.examScoreWeight,
                    correctRate = result.masteryProbability,
                    updateTime = System.currentTimeMillis()
                )
                abilities.add(ability)
            }
        }

        return abilities
    }

    /**
     * 验证预估结果的准确性
     */
    fun validateEstimationAccuracy(
        estimatedResults: List<MasteryEstimationResult>,
        actualAbilities: List<KnowledgePointAbility>
    ): Float {
        if (estimatedResults.isEmpty() || actualAbilities.isEmpty()) {
            return 0.0f
        }

        val abilityMap = actualAbilities.associateBy { it.id }
        var totalError = 0.0f
        var validCount = 0

        for (estimation in estimatedResults) {
            val actualAbility = abilityMap[estimation.knowledgePointId]
            if (actualAbility != null) {
                val error = Math.abs(estimation.masteryProbability - actualAbility.masteryProbability)
                totalError += error
                validCount++
            }
        }

        return if (validCount > 0) {
            1.0f - (totalError / validCount) // 准确率 = 1 - 平均误差
        } else {
            0.0f
        }
    }

    /**
     * 获取学科知识点映射
     */
    fun getSubjectKnowledgePoints(): Map<String, List<KnowledgePointAbility>> {
        return subjectKnowledgePoints
    }

    /**
     * 清除学科知识点映射
     */
    fun clear() {
        subjectKnowledgePoints.clear()
    }
}