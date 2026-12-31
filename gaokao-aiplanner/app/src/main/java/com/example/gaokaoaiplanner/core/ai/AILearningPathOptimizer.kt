package com.example.gaokaoaiplanner.core.ai

import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * AI驱动的学习路径优化器
 *
 * 核心职责：
 * 1. AI预测知识点真实掌握率（替代未训练的DeepKnowledgeTracing）
 * 2. AI发现知识点间的依赖关系和学习顺序
 * 3. AI生成个性化学习路径
 * 4. AI识别学习瓶颈并提供突破建议
 *
 * 与现有系统的关系：
 * - 读取 KnowledgePointAbilityRepository 获取能力数据
 * - 读取 UserPersonaEngine 获取用户画像
 * - 通过 AIDispatcher.generateContent() 调用AI
 * - 输出结果供 TaskGenerator 使用（通过 KnowledgePointAbility.importanceFactor 回写）
 */
object AILearningPathOptimizer {

    private const val TAG = "AILearningPathOptimizer"

    /**
     * 知识点掌握率预测结果
     */
    data class MasteryPrediction(
        val knowledgePointId: Long,
        val knowledgePointName: String,
        val subject: String,
        val predictedMastery: Float,     // AI预测的真实掌握率 0-1
        val confidence: Float,           // 预测置信度 0-1
        val gapAnalysis: String,         // 差距分析（为什么预测值和abilityScore不同）
        val prerequisiteGaps: List<String> // 前置知识缺口
    )

    /**
     * 学习路径节点
     */
    data class PathNode(
        val knowledgePointId: Long,
        val knowledgePointName: String,
        val subject: String,
        val currentLevel: Int,           // 当前能力分
        val targetLevel: Int,            // 目标能力分
        val priority: Int,               // 优先级 1-10
        val estimatedSessions: Int,      // 预计需要的学习次数
        val reason: String               // 为什么推荐这个顺序
    )

    /**
     * 学习路径
     */
    data class LearningPath(
        val nodes: List<PathNode>,
        val totalEstimatedSessions: Int,
        val expectedScoreGain: Float,
        val bottleneckAnalysis: String,
        val strategy: String
    )

    /**
     * AI预测知识点掌握率（替代DeepKnowledgeTracing）
     * 一次性分析一个科目的所有知识点
     */
    suspend fun predictMasteryForSubject(subject: String): List<MasteryPrediction> =
        withContext(Dispatchers.IO) {
            try {
                val app = GaokaoAIPlannerApp.instance
                val abilities = app.knowledgePointAbilityRepository
                    .getAbilitiesBySubjectSync(subject)

                if (abilities.isEmpty()) {
                    Log.d(TAG, "$subject 无知识点数据")
                    return@withContext emptyList()
                }

                val personaSummary = UserPersonaEngine.getPersonaSummary()

                // 获取该科目的错题数据
                val wrongQuestions = app.wrongQuestionRepository
                    .getWrongQuestionsBySubjectSync(subject)
                    .filter { it.relatedKnowledgePointId != null }
                    .groupBy { it.relatedKnowledgePointId!! }

                val prompt = buildMasteryPredictionPrompt(
                    abilities, wrongQuestions, personaSummary, subject
                )

                // Token预算检查
                if (!TokenBudgetManager.canAfford("mastery_prediction", 4000L)) {
                    Log.w(TAG, "Token预算不足，跳过掌握率预测")
                    return@withContext emptyList()
                }

                val response = AIDispatcher.generateContent(prompt)

                // Token消耗记录
                TokenBudgetManager.recordUsage("mastery_prediction", prompt.length, response.length)
                val predictions = parseMasteryPredictions(response, abilities)

                // 将AI预测结果回写到 knowledgePointAbility
                for (prediction in predictions) {
                    val ability = abilities.find { it.id == prediction.knowledgePointId }
                    if (ability != null && prediction.confidence > 0.6f) {
                        // 更新掌握概率（AI的预测比随机Transformer更准确）
                        val updated = ability.copy(
                            masteryProbability = prediction.predictedMastery
                        )
                        app.knowledgePointAbilityRepository.updateAbility(updated)
                    }
                }

                Log.d(TAG, "$subject 掌握率预测完成，共${predictions.size}个知识点")
                predictions

            } catch (e: Exception) {
                Log.e(TAG, "掌握率预测失败: ${e.message}", e)
                emptyList()
            }
        }

    /**
     * 生成个性化学习路径
     * 只显示有实际活动记录的科目（能力分被更新过的）
     */
    suspend fun generateLearningPath(
        targetSubject: String? = null,
        maxNodes: Int = 15
    ): LearningPath? = withContext(Dispatchers.IO) {
        try {
            val app = GaokaoAIPlannerApp.instance
            val config = app.systemConfigRepository.getSystemConfigSync()
            val targetScore = config?.targetGaokaoScore ?: 650

            // 获取所有知识点
            val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            
            // 【修改】只获取有实际活动记录的科目
            // 预置数据的 abilityScore = 50，有活动记录后会被更新
            val activeSubjects = allAbilities
                .filter { it.abilityScore != KnowledgePointAbility.INITIAL_SCORE }
                .map { it.subject }
                .distinct()
            
            if (activeSubjects.isEmpty()) {
                return@withContext LearningPath(
                    nodes = emptyList(),
                    totalEstimatedSessions = 0,
                    expectedScoreGain = 0f,
                    bottleneckAnalysis = "暂无学习记录\n请先上传试卷或完成评估",
                    strategy = "开始你的学习之旅"
                )
            }
            
            // 如果指定了科目，检查该科目是否有活动记录
            if (targetSubject != null && targetSubject !in activeSubjects) {
                return@withContext LearningPath(
                    nodes = emptyList(),
                    totalEstimatedSessions = 0,
                    expectedScoreGain = 0f,
                    bottleneckAnalysis = "$targetSubject 暂无学习记录\n请先上传 $targetSubject 试卷或完成评估",
                    strategy = "开始你的 $targetSubject 学习之旅"
                )
            }
            
            // 只分析有活动记录的科目
            val targetAbilities = if (targetSubject != null) {
                allAbilities.filter { it.subject == targetSubject && it.abilityScore != KnowledgePointAbility.INITIAL_SCORE }
            } else {
                allAbilities.filter { it.subject == activeSubjects.first() && it.abilityScore != KnowledgePointAbility.INITIAL_SCORE }
            }

            if (targetAbilities.isEmpty()) {
                return@withContext null
            }
            
            // 获取未掌握的知识点
            val unmastered = targetAbilities.filter { it.abilityScore < 85 }

            if (unmastered.isEmpty()) {
                return@withContext LearningPath(
                    nodes = emptyList(),
                    totalEstimatedSessions = 0,
                    expectedScoreGain = 0f,
                    bottleneckAnalysis = "所有知识点已掌握！",
                    strategy = "进入综合复习和模考阶段"
                )
            }

            val personaSummary = UserPersonaEngine.getPersonaSummary()

            // 获取错题数据
            val wrongQuestions = app.wrongQuestionRepository.getAllWrongQuestionsSync()
            val highFreqErrorKPs = wrongQuestions
                .filter { it.isHighFreq || it.errorCount >= 2 }
                .mapNotNull { it.relatedKnowledgePointId }
                .toSet()

            val prompt = buildLearningPathPrompt(
                abilities = unmastered,
                highFreqErrorKPIds = highFreqErrorKPs,
                personaSummary = personaSummary,
                targetScore = targetScore,
                config = config
            )

            // Token预算检查
            if (!TokenBudgetManager.canAfford("learning_path", 5000L)) {
                Log.w(TAG, "Token预算不足，跳过学习路径生成")
                return@withContext null
            }

            val response = AIDispatcher.generateContent(prompt)

            // Token消耗记录
            TokenBudgetManager.recordUsage("learning_path", prompt.length, response.length)
            val path = parseLearningPath(response, targetAbilities)

            // 更新知识点的重要性因子（供TaskGenerator使用）
            for (node in path.nodes) {
                val ability = unmastered.find { it.id == node.knowledgePointId }
                if (ability != null) {
                    // 将优先级转换为importanceFactor (0-1)
                    val newImportance = (node.priority / 10f).coerceIn(0f, 1f)
                    if (newImportance > ability.importanceFactor) {
                        app.knowledgePointAbilityRepository.updateAbility(
                            ability.copy(importanceFactor = newImportance)
                        )
                    }
                }
            }

            path

        } catch (e: Exception) {
            Log.e(TAG, "学习路径生成失败: ${e.message}", e)
            null
        }
    }

    /**
     * AI识别学习瓶颈并提供突破建议
     */
    suspend fun analyzeBottlenecks(): String = withContext(Dispatchers.IO) {
        try {
            val app = GaokaoAIPlannerApp.instance
            val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            val plateauPoints = abilities.filter { it.isPlateau }
            val lowScorePoints = abilities.filter { it.abilityScore < 40 }

            if (plateauPoints.isEmpty() && lowScorePoints.isEmpty()) {
                return@withContext "当前学习状态良好，无明显瓶颈。继续保持！"
            }

            // Token预算检查
            if (!TokenBudgetManager.canAfford("learning_path", 3000L)) {
                return@withContext "分析Token预算不足，请稍后重试"
            }

            val personaSummary = UserPersonaEngine.getPersonaSummary()

            val plateauInfo = plateauPoints.take(10).map {
                "${it.subject} - ${it.knowledgePoint} (能力分:${it.abilityScore}, 掌握率:${"%.0f".format(it.masteryProbability * 100)}%)"
            }.joinToString("\n")

            val lowScoreInfo = lowScorePoints.sortedBy { it.abilityScore }.take(10).map {
                "${it.subject} - ${it.knowledgePoint} (能力分:${it.abilityScore})"
            }.joinToString("\n")

            val prompt = """
你是一位资深高考辅导专家，请分析学生的学习瓶颈并给出突破建议。

【学生画像】
$personaSummary

【平台期知识点】（能力分停滞不前）
$plateauInfo

【低分知识点】（能力分低于40）
$lowScoreInfo

请输出以下内容（纯文本）：

## 瓶颈诊断
（分析为什么这些知识点卡住了，是概念问题、方法问题还是练习量不够）

## 突破策略
（针对每个瓶颈给出具体突破方法，每个方法50字以内）

## 预期效果
（如果执行突破策略，预计能在多少天内看到提升）
            """.trimIndent()

            val response = AIDispatcher.generateContent(prompt)

            // Token消耗记录
            TokenBudgetManager.recordUsage("learning_path", prompt.length, response.length)

            response

        } catch (e: Exception) {
            Log.e(TAG, "瓶颈分析失败: ${e.message}", e)
            "分析暂时不可用"
        }
    }

    /**
     * 构建掌握率预测Prompt
     */
    private fun buildMasteryPredictionPrompt(
        abilities: List<KnowledgePointAbility>,
        wrongQuestionMap: Map<Long, List<com.example.gaokaoaiplanner.data.local.entity.WrongQuestion>>,
        personaSummary: String,
        subject: String
    ): String {
        val kpList = abilities.map { kp ->
            val errorCount = wrongQuestionMap[kp.id]?.size ?: 0
            val daysSinceUpdate = ((System.currentTimeMillis() - kp.updateTime) / (1000 * 60 * 60 * 24)).toInt()
            """
            - [ID:${kp.id}] ${kp.knowledgePoint}
              能力分:${kp.abilityScore} 正确率:${"%.0f".format(kp.correctRate * 100)}%
              掌握概率:${"%.0f".format(kp.masteryProbability * 100)}% 记忆强度:${kp.memoryStrength}
              考频:${kp.examFrequency}/5 衰减因子:${kp.timeDecayFactor}
              错题数:$errorCount 距上次更新:${daysSinceUpdate}天
              层级:${kp.level} Leitner盒:${kp.boxLevel}
            """.trimIndent()
        }.joinToString("\n")

        return """
你是一位高考${subject}教育评估专家。系统记录了学生的各项能力指标，但某些指标可能不准确（如本地模型未训练）。请根据综合数据，重新评估每个知识点的真实掌握率。

【学生画像】
$personaSummary

【${subject}知识点数据】
$kpList

请严格按以下JSON格式输出：
```json
{
  "predictions": [
    {
      "id": 知识点ID数字,
      "predictedMastery": 0.75,
      "confidence": 0.8,
      "gapAnalysis": "系统记录掌握率75%，但结合正确率和错题情况，实际掌握率可能只有60%，原因是...",
      "prerequisiteGaps": ["需要先掌握的前置知识点"]
    }
  ]
}
```

注意：
1. predictedMastery 是你判断的真实掌握率（0-1），不要简单复制系统的masteryProbability
2. confidence 表示你预测的置信度（数据越充分越准确）
3. gapAnalysis 要说明你的预测和系统记录为何不同
4. prerequisiteGaps 列出学习该知识点前需要先掌握的内容
5. 如果某个知识点数据太少无法准确判断，confidence 设为 0.3 以下
        """.trimIndent()
    }

    /**
     * 构建学习路径Prompt
     */
    private fun buildLearningPathPrompt(
        abilities: List<KnowledgePointAbility>,
        highFreqErrorKPIds: Set<Long>,
        personaSummary: String,
        targetScore: Int,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): String {
        val kpList = abilities.sortedBy { it.abilityScore }.take(30).map { kp ->
            val isHighFreqError = kp.id in highFreqErrorKPIds
            """
            - [ID:${kp.id}] ${kp.subject} > ${kp.knowledgePoint}
              当前: ${kp.abilityScore}分 考频:${kp.examFrequency}/5
              掌握率:${"%.0f".format(kp.masteryProbability * 100)}%
              ${if (isHighFreqError) "⚠️高频错题" else ""}
              ${if (kp.isPlateau) "🔄平台期" else ""}
            """.trimIndent()
        }.joinToString("\n")

        val daysToGaokao = config?.gaokaoDate?.let {
            ((it - System.currentTimeMillis()) / (1000 * 60 * 60 * 24)).toInt()
        } ?: 365

        return """
你是一位高考学习规划专家，请为这位学生制定最优学习路径。

【学生画像】
$personaSummary

【目标分数】$targetScore / 750
【距高考】$daysToGaokao 天

【待攻克知识点】（按当前能力分排序）
$kpList

请严格按以下JSON格式输出：
```json
{
  "nodes": [
    {
      "knowledgePointId": ID数字,
      "priority": 9,
      "estimatedSessions": 5,
      "targetLevel": 75,
      "reason": "推荐理由（为什么这个知识点应该优先学）"
    }
  ],
  "totalEstimatedSessions": 50,
  "expectedScoreGain": 35,
  "bottleneckAnalysis": "当前最大的学习瓶颈是什么",
  "strategy": "整体学习策略建议（100字以内）"
}
```

注意：
1. nodes 按优先级从高到低排列，最多${minOf(15, abilities.size)}个
2. priority 范围1-10，综合考虑：提分空间×考频权重×当前薄弱程度
3. estimatedSessions 是预计需要的有效学习次数（每次约30-45分钟）
4. expectedScoreGain 是如果完成整个路径的预期提分
5. 重点考虑知识点之间的依赖关系（先学基础再学进阶）
        """.trimIndent()
    }

    /**
     * 解析掌握率预测
     */
    private fun parseMasteryPredictions(
        response: String,
        abilities: List<KnowledgePointAbility>
    ): List<MasteryPrediction> {
        val json = extractJson(response) ?: return emptyList()
        return try {
            val predictions = mutableListOf<MasteryPrediction>()
            val array = json.optJSONArray("predictions") ?: return emptyList()

            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val kpId = item.optLong("id", 0)
                val kp = abilities.find { it.id == kpId }
                predictions.add(MasteryPrediction(
                    knowledgePointId = kpId,
                    knowledgePointName = kp?.knowledgePoint ?: "",
                    subject = kp?.subject ?: "",
                    predictedMastery = item.optDouble("predictedMastery", 0.5).toFloat()
                        .coerceIn(0f, 1f),
                    confidence = item.optDouble("confidence", 0.5).toFloat()
                        .coerceIn(0f, 1f),
                    gapAnalysis = item.optString("gapAnalysis", ""),
                    prerequisiteGaps = item.optJSONArray("prerequisiteGaps")?.let { arr ->
                        (0 until arr.length()).map { arr.getString(it) }
                    } ?: emptyList()
                ))
            }
            predictions
        } catch (e: Exception) {
            Log.e(TAG, "解析掌握率预测失败: ${e.message}", e)
            emptyList()
        }
    }

    /**
     * 解析学习路径
     */
    private fun parseLearningPath(
        response: String,
        abilities: List<KnowledgePointAbility>
    ): LearningPath {
        val json = extractJson(response) ?: return LearningPath(
            nodes = emptyList(),
            totalEstimatedSessions = 0,
            expectedScoreGain = 0f,
            bottleneckAnalysis = "解析失败",
            strategy = ""
        )

        return try {
            val nodes = mutableListOf<PathNode>()
            val array = json.optJSONArray("nodes")

            if (array != null) {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val kpId = item.optLong("knowledgePointId", 0)
                    val kp = abilities.find { it.id == kpId }
                    nodes.add(PathNode(
                        knowledgePointId = kpId,
                        knowledgePointName = kp?.knowledgePoint ?: "",
                        subject = kp?.subject ?: "",
                        currentLevel = kp?.abilityScore ?: 0,
                        targetLevel = item.optInt("targetLevel", 75),
                        priority = item.optInt("priority", 5).coerceIn(1, 10),
                        estimatedSessions = item.optInt("estimatedSessions", 3),
                        reason = item.optString("reason", "")
                    ))
                }
            }

            LearningPath(
                nodes = nodes,
                totalEstimatedSessions = json.optInt("totalEstimatedSessions", 0),
                expectedScoreGain = json.optDouble("expectedScoreGain", 0.0).toFloat(),
                bottleneckAnalysis = json.optString("bottleneckAnalysis", ""),
                strategy = json.optString("strategy", "")
            )
        } catch (e: Exception) {
            Log.e(TAG, "解析学习路径失败: ${e.message}", e)
            LearningPath(
                nodes = emptyList(),
                totalEstimatedSessions = 0,
                expectedScoreGain = 0f,
                bottleneckAnalysis = "解析失败",
                strategy = ""
            )
        }
    }

    private fun extractJson(response: String): JSONObject? {
        try { return JSONObject(response.trim()) } catch (_: Exception) {}
        val regex = """```json\s*([\s\S]*?)\s*```""".toRegex()
        regex.find(response)?.let {
            try { return JSONObject(it.groupValues[1].trim()) } catch (_: Exception) {}
        }
        val first = response.indexOf('{')
        val last = response.lastIndexOf('}')
        if (first >= 0 && last > first) {
            try { return JSONObject(response.substring(first, last + 1)) } catch (_: Exception) {}
        }
        return null
    }
}