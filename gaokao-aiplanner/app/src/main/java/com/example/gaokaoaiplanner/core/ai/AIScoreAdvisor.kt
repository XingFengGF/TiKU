package com.example.gaokaoaiplanner.core.ai

import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * AI分数预测与提分策略顾问
 *
 * 核心职责：
 * 1. AI增强分数预测（比纯公式更准确）
 * 2. 生成个性化提分策略
 * 3. 追踪提分进度，识别策略是否有效
 * 4. 考前冲刺策略生成
 *
 * 与现有系统的关系：
 * - 与 ScorePredictor 互补（不替代，而是提供AI视角的预测）
 * - 读取 UserPersonaEngine 获取用户画像
 * - 通过 AIDispatcher.generateContent() 调用AI
 */
object AIScoreAdvisor {

    private const val TAG = "AIScoreAdvisor"

    /**
     * AI预测结果
     */
    data class AIPrediction(
        val predictedScore: Float,
        val confidence: Float,
        val subjectBreakdown: Map<String, SubjectPrediction>,
        val keyInsights: List<String>,
        val scoreRange: Pair<Float, Float>  // 预测分数区间
    )

    data class SubjectPrediction(
        val predictedScore: Float,
        val fullScore: Float,
        var scoreRate: Float,
        val mainIssue: String,
        val quickWin: String  // 快速提分点
    )

    /**
     * AI增强的分数预测
     */
    suspend fun predictWithAI(): AIPrediction? = withContext(Dispatchers.IO) {
        try {
            val app = GaokaoAIPlannerApp.instance
            val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            val config = app.systemConfigRepository.getSystemConfigSync()

            if (abilities.isEmpty()) return@withContext null

            val personaSummary = UserPersonaEngine.getPersonaSummary()

            // Token预算检查
            if (!TokenBudgetManager.canAfford("score_advisor", 3000L)) {
                Log.w(TAG, "Token预算不足，跳过AI分数预测")
                return@withContext null
            }

            // 获取模考历史
            val mockExams = app.mockExamRecordRepository.getAllRecordsSync()

            // 按学科聚合
            val subjectAbilities = abilities.groupBy { it.subject }
            val subjectData = subjectAbilities.map { (subject, points) ->
                val avgScore = points.map { it.abilityScore }.average()
                val avgMastery = points.map { it.masteryProbability }.average()
                val weakCount = points.count { it.abilityScore < 40 }
                val strongCount = points.count { it.abilityScore >= 80 }
                val fullScore = getSubjectFullScore(subject, config)

                JSONObject().apply {
                    put("subject", subject)
                    put("fullScore", fullScore)
                    put("avgAbilityScore", "%.1f".format(avgScore))
                    put("avgMastery", "%.2f".format(avgMastery))
                    put("totalPoints", points.size)
                    put("weakCount", weakCount)
                    put("strongCount", strongCount)
                    put("weakestPoints", points.sortedBy { it.abilityScore }.take(3)
                        .map { it.knowledgePoint })
                    // 获取该科目最近的模考成绩
                    val recentExams = mockExams
                        .filter { it.subject == subject }
                        .sortedByDescending { it.examDate }
                        .take(3)
                    put("recentExamScores", recentExams.map {
                        JSONObject().apply {
                            put("name", it.examName)
                            put("score", it.score)
                            put("date", it.examDate)
                        }
                    })
                }
            }

            val targetScore = config?.targetGaokaoScore ?: 650
            val daysToGaokao = config?.gaokaoDate?.let {
                ((it - System.currentTimeMillis()) / (1000 * 60 * 60 * 24)).toInt()
            } ?: 365

            val prompt = """
你是一位资深高考志愿填报和提分规划专家。请根据学生的详细数据，预测高考分数并给出提分策略。

【学生画像】
$personaSummary

【目标分数】$targetScore / 750
【距高考】$daysToGaokao 天

【各科详细数据】
${subjectData.joinToString("\n") { it.toString(2) }}

请严格按以下JSON格式输出：
```json
{
  "predictedScore": 565,
  "confidence": 0.72,
  "scoreRange": {"low": 540, "high": 590},
  "subjectBreakdown": {
    "科目名": {
      "predictedScore": 95,
      "scoreRate": 0.63,
      "mainIssue": "该科主要问题",
      "quickWin": "快速提分点（如：选择题多拿5分的方法）"
    }
  },
  "keyInsights": [
    "关键洞察1（如：数学大题得分率低是总分瓶颈）",
    "关键洞察2"
  ],
  "weeklyPlan": [
    {"week": 1, "focus": "本周重点", "expectedGain": 5},
    {"week": 2, "focus": "本周重点", "expectedGain": 3}
  ],
  "riskAlert": "需要警惕的风险（如：英语阅读理解正确率在下降）"
}
```

注意：
1. predictedScore 要合理（考虑当前能力和剩余时间）
2. scoreRange 给出乐观和保守估计
3. quickWin 要具体可执行（如"导数大题第一问必拿分，练习3道即可"）
4. weeklyPlan 最多4周，每周聚焦1-2个知识点
        """.trimIndent()

            val response = AIDispatcher.generateContent(prompt)

            // Token消耗记录
            TokenBudgetManager.recordUsage("score_advisor", prompt.length, response.length)

            parseAIPrediction(response)

        } catch (e: Exception) {
            Log.e(TAG, "AI分数预测失败: ${e.message}", e)
            null
        }
    }

    /**
     * 生成考前冲刺策略
     */
    suspend fun generateSprintStrategy(daysLeft: Int): String = withContext(Dispatchers.IO) {
        try {
            val personaSummary = UserPersonaEngine.getPersonaSummary()
            val app = GaokaoAIPlannerApp.instance
            val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            val config = app.systemConfigRepository.getSystemConfigSync()
            val targetScore = config?.targetGaokaoScore ?: 650

            // 当前预测
            val currentPrediction = com.example.gaokaoaiplanner.core.predictor.ScorePredictor.predict()
            val gap = targetScore - currentPrediction.totalScore

            val weakPoints = abilities
                .filter { it.abilityScore < 60 && it.examFrequency >= 3 }
                .sortedBy { it.abilityScore }
                .take(10)
                .map { "${it.subject}-${it.knowledgePoint}(${it.abilityScore}分)" }
                .joinToString("、")

            val prompt = """
距离高考还有${daysLeft}天，请生成冲刺策略。

【学生画像】
$personaSummary

【当前预测分】${"%.0f".format(currentPrediction.totalScore)} / 目标 $targetScore
【差距】${"%.0f".format(gap)}分
【高频薄弱点】$weakPoints

请输出以下内容（纯文本）：

## 冲刺策略（${daysLeft}天版）

### 第一阶段：巩固基础（第1-${daysLeft/3}天）
（具体每天学什么，精确到知识点）

### 第二阶段：突破薄弱（第${daysLeft/3+1}-${daysLeft*2/3}天）
（聚焦提分性价比最高的知识点）

### 第三阶段：模考调整（最后${daysLeft/3}天）
（模考+查漏补缺）

### 每日时间安排
（考虑高效时段和疲劳模式）

### 预期效果
（如果严格执行，预计能提多少分）
            """.trimIndent()

            // Token预算检查
            if (!TokenBudgetManager.canAfford("score_advisor", 3000L)) {
                return@withContext "策略生成Token预算不足，请稍后重试"
            }

            val response = AIDispatcher.generateContent(prompt)

            // Token消耗记录
            TokenBudgetManager.recordUsage("score_advisor", prompt.length, response.length)

            response

        } catch (e: Exception) {
            Log.e(TAG, "冲刺策略生成失败: ${e.message}", e)
            "策略生成暂时不可用"
        }
    }

    private fun getSubjectFullScore(
        subject: String,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): Float {
        // 尝试从用户配置获取
        config?.subjectFullScores?.let {
            try {
                val json = JSONObject(it)
                if (json.has(subject)) return json.getDouble(subject).toFloat()
            } catch (_: Exception) {}
        }
        // 默认值
        return when (subject) {
            "数学", "语文", "英语" -> 150f
            else -> 100f
        }
    }

    private fun parseAIPrediction(response: String): AIPrediction? {
        val json = extractJson(response) ?: return null
        return try {
            val subjectBreakdown = mutableMapOf<String, SubjectPrediction>()
            val breakdown = json.optJSONObject("subjectBreakdown")
            if (breakdown != null) {
                val keys = breakdown.keys()
                while (keys.hasNext()) {
                    val subject = keys.next()
                    val data = breakdown.getJSONObject(subject)
                    subjectBreakdown[subject] = SubjectPrediction(
                        predictedScore = data.optDouble("predictedScore", 0.0).toFloat(),
                        fullScore = data.optDouble("fullScore", 150.0).toFloat(),
                        scoreRate = data.optDouble("scoreRate", 0.0).toFloat(),
                        mainIssue = data.optString("mainIssue", ""),
                        quickWin = data.optString("quickWin", "")
                    )
                }
            }

            val keyInsights = mutableListOf<String>()
            val insightsArray = json.optJSONArray("keyInsights")
            if (insightsArray != null) {
                for (i in 0 until insightsArray.length()) {
                    keyInsights.add(insightsArray.getString(i))
                }
            }

            val range = json.optJSONObject("scoreRange")
            AIPrediction(
                predictedScore = json.optDouble("predictedScore", 0.0).toFloat(),
                confidence = json.optDouble("confidence", 0.5).toFloat(),
                subjectBreakdown = subjectBreakdown,
                keyInsights = keyInsights,
                scoreRange = Pair(
                    range?.optDouble("low", 0.0)?.toFloat() ?: 0f,
                    range?.optDouble("high", 0.0)?.toFloat() ?: 0f
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "解析AI预测失败: ${e.message}", e)
            null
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
