package com.example.gaokaoaiplanner.core.ai

import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.UserPersonaSnapshot
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * AI用户画像引擎
 *
 * 核心职责：
 * 1. 从本地数据聚合用户行为特征
 * 2. 调用AI生成/更新用户画像
 * 3. 将画像持久化，供其他模块查询
 * 4. 提供画像摘要供PromptBuilder使用
 *
 * 调用时机：
 * - 每日首次打开APP时（增量更新）
 * - 完成一次试卷扫描分析后（全量更新）
 * - 用户手动触发
 */
object UserPersonaEngine {

    private const val TAG = "UserPersonaEngine"

    // 最小数据量阈值，低于此值不触发AI分析
    private const val MIN_DATA_POINTS_FOR_AI = 5

    /**
     * 生成/更新用户画像
     * @param forceFullUpdate 是否强制全量更新（如试卷扫描后）
     * @return 最新的用户画像快照
     */
    suspend fun refreshPersona(forceFullUpdate: Boolean = false): UserPersonaSnapshot? =
        withContext(Dispatchers.IO) {
            try {
                val app = GaokaoAIPlannerApp.instance
                val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
                val wrongQuestions = app.wrongQuestionRepository.getAllWrongQuestionsSync()
                val config = app.systemConfigRepository.getSystemConfigSync()

                if (abilities.isEmpty()) {
                    Log.d(TAG, "无知识点数据，跳过画像生成")
                    return@withContext null
                }

                // 聚合本地数据
                val localProfile = aggregateLocalData(abilities, wrongQuestions, config)

                // 检查是否有足够数据调用AI
                val dataPoints = localProfile.getInt("dataPoints")
                val previousSnapshot = app.userPersonaSnapshotRepository.getLatestSnapshotSync()

                if (dataPoints < MIN_DATA_POINTS_FOR_AI && previousSnapshot != null) {
                    Log.d(TAG, "数据点不足($dataPoints)，保持现有画像")
                    return@withContext previousSnapshot
                }

                // 构建AI Prompt
                val prompt = buildPersonaPrompt(localProfile, previousSnapshot, forceFullUpdate)

                // Token预算检查
                if (!TokenBudgetManager.canAfford("persona", 5000L)) {
                    Log.w(TAG, "Token预算不足，跳过画像更新")
                    return@withContext app.userPersonaSnapshotRepository.getLatestSnapshotSync()
                }

                // 调用AI（通过AIDispatcher，不直接调用HTTP）
                val aiResponse = AIDispatcher.generateContent(prompt)

                // Token消耗记录
                TokenBudgetManager.recordUsage("persona", prompt.length, aiResponse.length)

                // 解析AI响应并构建快照
                val snapshot = parseAIResponseAndUpdate(
                    aiResponse = aiResponse,
                    localProfile = localProfile,
                    previousSnapshot = previousSnapshot,
                    config = config
                )

                // 持久化
                if (previousSnapshot == null) {
                    app.userPersonaSnapshotRepository.insert(snapshot)
                } else {
                    app.userPersonaSnapshotRepository.update(snapshot.copy(id = previousSnapshot.id))
                }

                // 清理旧快照
                app.userPersonaSnapshotRepository.trimOldSnapshots(UserPersonaSnapshot.MAX_SNAPSHOTS)

                Log.d(TAG, "用户画像更新完成, 数据点: $dataPoints, AI置信度: ${snapshot.aiConfidence}")
                snapshot

            } catch (e: Exception) {
                Log.e(TAG, "用户画像更新失败: ${e.message}", e)
                // 降级：返回上一次的快照
                try {
                    GaokaoAIPlannerApp.instance.userPersonaSnapshotRepository.getLatestSnapshotSync()
                } catch (_: Exception) {
                    null
                }
            }
        }

    /**
     * 获取当前用户画像（不触发更新）
     */
    suspend fun getCurrentPersona(): UserPersonaSnapshot? = withContext(Dispatchers.IO) {
        try {
            GaokaoAIPlannerApp.instance.userPersonaSnapshotRepository.getLatestSnapshotSync()
        } catch (e: Exception) {
            Log.e(TAG, "获取用户画像失败: ${e.message}", e)
            null
        }
    }

    /**
     * 获取画像摘要（供其他模块的Prompt使用）
     * 返回精简的用户画像文本，约200-500字
     */
    suspend fun getPersonaSummary(): String = withContext(Dispatchers.IO) {
        val persona = getCurrentPersona() ?: return@withContext ""
        buildString {
            if (persona.learningStyle.isNotEmpty()) {
                append("学习风格：${persona.learningStyle}。")
            }
            if (persona.peakStudyHours.isNotEmpty()) {
                append("高效时段：${persona.peakStudyHours}。")
            }
            if (persona.weakSubjects.isNotEmpty()) {
                try {
                    val weakArray = JSONArray(persona.weakSubjects)
                    val weakList = (0 until weakArray.length()).map { weakArray.getString(it) }
                    append("薄弱学科：${weakList.joinToString("、")}。")
                } catch (_: Exception) {}
            }
            if (persona.errorPatterns.isNotEmpty()) {
                try {
                    val patternArray = JSONArray(persona.errorPatterns)
                    val topPatterns = (0 until minOf(3, patternArray.length())).map {
                        patternArray.getJSONObject(it).getString("pattern")
                    }
                    append("常见错误：${topPatterns.joinToString("、")}。")
                } catch (_: Exception) {}
            }
            if (persona.predictedGaokaoScore > 0) {
                append("预测高考分：${"%.0f".format(persona.predictedGaokaoScore)}。")
            }
            if (persona.personalizedStrategy.isNotEmpty()) {
                append("当前策略：${persona.personalizedStrategy}")
            }
        }
    }

    /**
     * 聚合本地数据为结构化JSON
     */
    private fun aggregateLocalData(
        abilities: List<KnowledgePointAbility>,
        wrongQuestions: List<WrongQuestion>,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): JSONObject {
        val profile = JSONObject()

        // === 学科能力数据 ===
        val subjectData = JSONObject()
        val subjectAbilities = abilities.groupBy { it.subject }
        for ((subject, points) in subjectAbilities) {
            val avgScore = points.map { it.abilityScore }.average()
            val avgMastery = points.map { it.masteryProbability }.average()
            val weakCount = points.count { it.abilityScore < 40 }
            val strongCount = points.count { it.abilityScore > 80 }
            subjectData.put(subject, JSONObject().apply {
                put("avgScore", "%.1f".format(avgScore))
                put("avgMastery", "%.2f".format(avgMastery))
                put("totalPoints", points.size)
                put("weakCount", weakCount)
                put("strongCount", strongCount)
                put("weakestPoints", points
                    .sortedBy { it.abilityScore }
                    .take(3)
                    .map { it.knowledgePoint }
                )
            })
        }
        profile.put("subjects", subjectData)

        // === 错误模式数据 ===
        val errorStats = JSONObject()
        val errorTypeCounts = wrongQuestions.groupingBy { it.errorType.name }.eachCount()
        errorStats.put("totalErrors", wrongQuestions.size)
        errorStats.put("errorTypeDistribution", JSONObject(errorTypeCounts))
        // 高频错题
        val highFreqErrors = wrongQuestions
            .filter { it.isHighFreq || it.errorCount >= 3 }
            .sortedByDescending { it.errorCount }
            .take(10)
            .map {
                JSONObject().apply {
                    put("examPoint", it.examPoint)
                    put("subject", it.subject)
                    put("errorCount", it.errorCount)
                    put("errorType", it.errorType.name)
                    put("errorReason", it.errorReason)
                    put("difficulty", it.difficulty)
                }
            }
        errorStats.put("highFreqErrors", JSONArray(highFreqErrors))
        profile.put("errors", errorStats)

        // === 学习进度数据 ===
        val progressData = JSONObject()
        val totalPoints = abilities.size
        val masteredPoints = abilities.count { it.abilityScore >= 85 }
        val plateauPoints = abilities.count { it.isPlateau }
        progressData.put("totalKnowledgePoints", totalPoints)
        progressData.put("masteredPoints", masteredPoints)
        progressData.put("masteredRate", if (totalPoints > 0) "%.1f".format(masteredPoints * 100.0 / totalPoints) else "0")
        progressData.put("plateauPoints", plateauPoints)
        progressData.put("averageAbilityScore", "%.1f".format(abilities.map { it.abilityScore }.average()))
        profile.put("progress", progressData)

        // === 目标与时间 ===
        val targetData = JSONObject()
        targetData.put("targetScore", config?.targetGaokaoScore ?: 650)
        targetData.put("gaokaoDate", config?.gaokaoDate ?: 0)
        config?.gaokaoDate?.let {
            val daysToGaokao = ((it - System.currentTimeMillis()) / (1000 * 60 * 60 * 24)).toInt()
            targetData.put("daysToGaokao", daysToGaokao)
        }
        profile.put("target", targetData)

        // === 数据量统计 ===
        val dataPoints = abilities.size + wrongQuestions.size
        profile.put("dataPoints", dataPoints)

        return profile
    }

    /**
     * 构建用户画像分析的AI Prompt
     */
    private fun buildPersonaPrompt(
        localProfile: JSONObject,
        previousSnapshot: UserPersonaSnapshot?,
        forceFullUpdate: Boolean
    ): String {
        val isIncremental = previousSnapshot != null && !forceFullUpdate

        return """
你是一位资深高考教育分析师，请根据以下学生学习数据，${if (isIncremental) "更新" else "生成"}一份精准的学生画像。

【学生数据】
$localProfile

${if (isIncremental && previousSnapshot != null) """
【上一次画像（请在此基础上更新）】
- 学习风格：${previousSnapshot.learningStyle}
- 高效时段：${previousSnapshot.peakStudyHours}
- 最佳学习时长：${previousSnapshot.optimalSessionLength}分钟
- 疲劳模式：${previousSnapshot.fatiguePattern}
- 错误趋势：${previousSnapshot.errorTrend}
- 个性化策略：${previousSnapshot.personalizedStrategy}
- 上次预测分数：${previousSnapshot.predictedGaokaoScore}
""" else ""}

请严格按以下JSON格式输出（不要输出其他内容）：
```json
{
  "learningStyle": "一句话描述学习风格（如：擅长逻辑推理，对图形化内容理解较快）",
  "peakStudyHours": "高效学习时段（如：8:00-10:00, 15:00-17:00）",
  "optimalSessionLength": 45,
  "fatiguePattern": "疲劳规律描述",
  "subjectProfile": {
    "科目名": {"level": "强/中/弱", "trend": "上升/稳定/下降", "keyIssue": "核心问题"}
  },
  "strongSubjects": ["优势科目1", "优势科目2"],
  "weakSubjects": ["薄弱科目1", "薄弱科目2"],
  "crossSubjectInsight": "跨学科能力分析（如：数学计算能力影响物理大题得分）",
  "errorPatterns": [
    {"pattern": "错误模式描述", "frequency": "高/中/低", "rootCause": "根本原因"}
  ],
  "errorTrend": "错误趋势分析",
  "conceptualGaps": ["概念薄弱点1", "概念薄弱点2"],
  "overallProgress": 0.65,
  "predictedGaokaoScore": 580,
  "scoreTrend": "rising",
  "personalizedStrategy": "个性化提分策略（50-100字，具体可执行）",
  "priorityKnowledgePoints": [
    {"name": "知识点名", "subject": "科目", "reason": "优先原因", "expectedGain": "预期提分"}
  ],
  "riskWarnings": ["风险预警1"],
  "aiConfidence": 0.75
}
```

注意：
1. predictedGaokaoScore 必须是合理的高考分数（0-750）
2. overallProgress 是0-1的浮点数
3. aiConfidence 表示你对画像的置信度（数据越多越准确）
4. 如果是更新模式，只需输出变化的部分，未变化的字段保持原值
5. priorityKnowledgePoints 最多5个，聚焦提分性价比最高的知识点
        """.trimIndent()
    }

    /**
     * 解析AI响应并构建快照
     */
    private fun parseAIResponseAndUpdate(
        aiResponse: String,
        localProfile: JSONObject,
        previousSnapshot: UserPersonaSnapshot?,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): UserPersonaSnapshot {
        // 尝试从AI响应中提取JSON
        val aiJson = extractJsonFromResponse(aiResponse)

        return if (aiJson != null) {
            try {
                parsePersonaJson(aiJson, localProfile, previousSnapshot, config)
            } catch (e: Exception) {
                Log.w(TAG, "AI JSON解析失败，使用本地数据构建基础画像: ${e.message}")
                buildFallbackSnapshot(localProfile, previousSnapshot, config)
            }
        } else {
            Log.w(TAG, "AI未返回有效JSON，使用本地数据构建基础画像")
            buildFallbackSnapshot(localProfile, previousSnapshot, config)
        }
    }

    /**
     * 从AI响应中提取JSON（兼容各种格式）
     */
    private fun extractJsonFromResponse(response: String): JSONObject? {
        // 尝试直接解析
        try {
            return JSONObject(response.trim())
        } catch (_: Exception) {}

        // 尝试提取 ```json ... ``` 中的内容
        val jsonBlockRegex = """```json\s*([\s\S]*?)\s*```""".toRegex()
        val match = jsonBlockRegex.find(response)
        if (match != null) {
            try {
                return JSONObject(match.groupValues[1].trim())
            } catch (_: Exception) {}
        }

        // 尝试提取第一个 { 到最后一个 }
        val firstBrace = response.indexOf('{')
        val lastBrace = response.lastIndexOf('}')
        if (firstBrace >= 0 && lastBrace > firstBrace) {
            try {
                return JSONObject(response.substring(firstBrace, lastBrace + 1))
            } catch (_: Exception) {}
        }

        return null
    }

    /**
     * 解析画像JSON
     */
    private fun parsePersonaJson(
        json: JSONObject,
        localProfile: JSONObject,
        previous: UserPersonaSnapshot?,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): UserPersonaSnapshot {
        val progress = localProfile.optJSONObject("progress")
        val target = localProfile.optJSONObject("target")

        return UserPersonaSnapshot(
            learningStyle = json.optString("learningStyle", previous?.learningStyle ?: ""),
            peakStudyHours = json.optString("peakStudyHours", previous?.peakStudyHours ?: ""),
            optimalSessionLength = json.optInt("optimalSessionLength", previous?.optimalSessionLength ?: 45),
            fatiguePattern = json.optString("fatiguePattern", previous?.fatiguePattern ?: ""),

            subjectProfile = json.optJSONObject("subjectProfile")?.toString()
                ?: previous?.subjectProfile ?: "{}",
            strongSubjects = json.optJSONArray("strongSubjects")?.toString()
                ?: previous?.strongSubjects ?: "[]",
            weakSubjects = json.optJSONArray("weakSubjects")?.toString()
                ?: previous?.weakSubjects ?: "[]",
            crossSubjectInsight = json.optString("crossSubjectInsight", previous?.crossSubjectInsight ?: ""),

            errorPatterns = json.optJSONArray("errorPatterns")?.toString()
                ?: previous?.errorPatterns ?: "[]",
            errorTrend = json.optString("errorTrend", previous?.errorTrend ?: ""),
            conceptualGaps = json.optJSONArray("conceptualGaps")?.toString()
                ?: previous?.conceptualGaps ?: "[]",

            overallProgress = json.optDouble("overallProgress", previous?.overallProgress?.toDouble() ?: 0.0).toFloat(),
            predictedGaokaoScore = json.optDouble("predictedGaokaoScore", previous?.predictedGaokaoScore?.toDouble() ?: 0.0).toFloat(),
            scoreTrend = json.optString("scoreTrend", previous?.scoreTrend ?: "stable"),
            daysToGaokao = target?.optInt("daysToGaokao", previous?.daysToGaokao ?: 0) ?: 0,

            personalizedStrategy = json.optString("personalizedStrategy", previous?.personalizedStrategy ?: ""),
            priorityKnowledgePoints = json.optJSONArray("priorityKnowledgePoints")?.toString()
                ?: previous?.priorityKnowledgePoints ?: "[]",
            riskWarnings = json.optJSONArray("riskWarnings")?.toString()
                ?: previous?.riskWarnings ?: "[]",

            snapshotVersion = (previous?.snapshotVersion ?: 0) + 1,
            dataPointsUsed = localProfile.optInt("dataPoints", 0),
            aiConfidence = json.optDouble("aiConfidence", 0.5).toFloat()
        )
    }

    /**
     * 降级方案：仅用本地数据构建基础画像
     */
    private fun buildFallbackSnapshot(
        localProfile: JSONObject,
        previous: UserPersonaSnapshot?,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): UserPersonaSnapshot {
        val progress = localProfile.optJSONObject("progress")
        val errors = localProfile.optJSONObject("errors")
        val subjects = localProfile.optJSONObject("subjects")
        val target = localProfile.optJSONObject("target")

        // 从本地数据推断薄弱学科
        val weakList = mutableListOf<String>()
        val strongList = mutableListOf<String>()
        if (subjects != null) {
            val keys = subjects.keys()
            while (keys.hasNext()) {
                val subject = keys.next()
                val avgScore = subjects.getJSONObject(subject).optDouble("avgScore", 50.0)
                if (avgScore < 45) weakList.add(subject)
                else if (avgScore > 75) strongList.add(subject)
            }
        }

        return UserPersonaSnapshot(
            learningStyle = previous?.learningStyle ?: "待AI分析",
            peakStudyHours = previous?.peakStudyHours ?: "",
            optimalSessionLength = previous?.optimalSessionLength ?: 45,
            fatiguePattern = previous?.fatiguePattern ?: "",

            subjectProfile = subjects?.toString() ?: "{}",
            strongSubjects = JSONArray(strongList).toString(),
            weakSubjects = JSONArray(weakList).toString(),
            crossSubjectInsight = previous?.crossSubjectInsight ?: "",

            errorPatterns = errors?.optJSONArray("highFreqErrors")?.toString() ?: "[]",
            errorTrend = previous?.errorTrend ?: "",
            conceptualGaps = previous?.conceptualGaps ?: "[]",

            overallProgress = progress?.optDouble("masteredRate", 0.0)?.toFloat()?.div(100f)
                ?: previous?.overallProgress ?: 0f,
            predictedGaokaoScore = previous?.predictedGaokaoScore ?: 0f,
            scoreTrend = previous?.scoreTrend ?: "stable",
            daysToGaokao = target?.optInt("daysToGaokao", 0) ?: 0,

            personalizedStrategy = previous?.personalizedStrategy ?: "",
            priorityKnowledgePoints = previous?.priorityKnowledgePoints ?: "[]",
            riskWarnings = previous?.riskWarnings ?: "[]",

            snapshotVersion = (previous?.snapshotVersion ?: 0) + 1,
            dataPointsUsed = localProfile.optInt("dataPoints", 0),
            aiConfidence = 0.3f  // 降级方案置信度较低
        )
    }
}
