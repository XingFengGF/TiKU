# 高考AI学习计划师 — 深度AI整合优化手册

> **版本**: v1.0 | **日期**: 2026-05-01
> **核心目标**: 不修改任何服务器连接/API调用代码，通过新增模块深度整合AI，实现「越用越懂用户，精准快速提分」

---

## 目录

1. [总体架构设计](#1-总体架构设计)
2. [核心场景一：AI用户画像引擎（UserPersonaEngine）](#2-核心场景一ai用户画像引擎userpersonaengine)
3. [核心场景二：智能错因深度分析（DeepErrorAnalyzer）](#3-核心场景二智能错因深度分析deeperroranalyzer)
4. [核心场景三：AI驱动的学习路径优化（AILearningPathOptimizer）](#4-核心场景三ai驱动的学习路径优化ailearningpathoptimizer)
5. [核心场景四：个性化任务生成增强（SmartTaskEnhancer）](#5-核心场景四个性化任务生成增强smarttaskenhancer)
6. [核心场景五：AI分数预测与提分策略（AIScoreAdvisor）](#6-核心场景五ai分数预测与提分策略aiscoreadvisor)
7. [集成指南：如何将新模块接入现有系统](#7-集成指南如何将新模块接入现有系统)
8. [Token预算管理策略](#8-token预算管理策略)
9. [厂商切换指南](#9-厂商切换指南)

---

## 1. 总体架构设计

### 1.1 设计原则

| 原则 | 说明 |
|------|------|
| **零侵入** | 不修改 `TikuServerClient.kt`、`AIDispatcher.kt` 中的HTTP调用方法（`callAPI`、`callZhipuAPI`、`callGenericTextAPI` 等） |
| **接口复用** | 新模块通过 `AIDispatcher.requestAIGeneration(scene, contextData)` 和 `AIDispatcher.generateContent(prompt)` 调用AI |
| **渐进增强** | 新模块作为独立 `object` / `class` 添加，通过组合模式增强现有引擎 |
| **数据闭环** | AI分析结果持久化到Room，形成「使用→分析→优化→再使用」的闭环 |
| **厂商无关** | 所有AI调用走 `AIDispatcher`，切换厂商只需改 `SystemConfig`，新代码无需改动 |

### 1.2 新增模块与现有系统的关系

```
┌─────────────────────────────────────────────────────────┐
│                    现有系统（不修改）                      │
│  AIDispatcher.requestAIGeneration(scene, contextData)    │
│  AIDispatcher.generateContent(prompt)                    │
│  KnowledgePointAbilityRepository                         │
│  WrongQuestionRepository                                 │
│  IRTEbbinghausAnalyzer                                   │
│  TaskGenerator                                           │
│  ScorePredictor                                          │
└──────────────────────┬──────────────────────────────────┘
                       │ 调用
        ┌──────────────┼──────────────┐
        ▼              ▼              ▼
┌──────────────┐ ┌───────────┐ ┌──────────────┐
│UserPersona   │ │DeepError  │ │AILearning    │
│Engine (新)   │ │Analyzer   │ │PathOptimizer │
│              │ │(新)       │ │(新)          │
└──────┬───────┘ └─────┬─────┘ └──────┬───────┘
       │               │              │
       ▼               ▼              ▼
┌──────────────┐ ┌───────────┐ ┌──────────────┐
│SmartTask     │ │AIScore    │ │TokenBudget   │
│Enhancer (新) │ │Advisor    │ │Manager (新)  │
│              │ │(新)       │ │              │
└──────────────┘ └───────────┘ └──────────────┘
```

### 1.3 新增文件清单

所有新增文件放在 `core/ai/` 目录下（与现有AI模块同包），避免跨包依赖：

```
app/src/main/java/com/example/gaokaoaiplanner/
├── core/ai/
│   ├── UserPersonaEngine.kt          ← 场景一：用户画像
│   ├── DeepErrorAnalyzer.kt          ← 场景二：错因分析
│   ├── AILearningPathOptimizer.kt    ← 场景三：学习路径
│   ├── SmartTaskEnhancer.kt          ← 场景四：任务增强
│   ├── AIScoreAdvisor.kt             ← 场景五：分数预测
│   ├── TokenBudgetManager.kt         ← Token预算管理
│   └── AIAnalysisCache.kt            ← AI分析结果缓存
├── data/local/entity/
│   └── UserPersonaSnapshot.kt        ← 新增Room实体
└── data/local/dao/
    └── UserPersonaSnapshotDao.kt     ← 新增DAO
```

---

## 2. 核心场景一：AI用户画像引擎（UserPersonaEngine）

### 2.1 问题分析

现有系统虽然记录了大量用户数据（答题记录、能力分、能量日志、错题），但缺乏一个**统一的用户画像**。每次AI分析都是「无状态」的——AI不知道用户是谁、有什么学习习惯、上次分析说了什么。

**目标**：构建一个持续演化的用户画像，让AI每次分析都能「记住」用户。

### 2.2 数据模型

新增Room实体 `UserPersonaSnapshot`：

```kotlin
// 文件: data/local/entity/UserPersonaSnapshot.kt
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
```

### 2.3 DAO

```kotlin
// 文件: data/local/dao/UserPersonaSnapshotDao.kt
package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.UserPersonaSnapshot
import kotlinx.coroutines.flow.Flow

@Dao
interface UserPersonaSnapshotDao {

    @Insert
    suspend fun insert(snapshot: UserPersonaSnapshot): Long

    @Update
    suspend fun update(snapshot: UserPersonaSnapshot)

    @Query("SELECT * FROM user_persona_snapshot ORDER BY createTime DESC LIMIT 1")
    suspend fun getLatestSnapshot(): UserPersonaSnapshot?

    @Query("SELECT * FROM user_persona_snapshot ORDER BY createTime DESC LIMIT 1")
    fun observeLatestSnapshot(): Flow<UserPersonaSnapshot?>

    @Query("SELECT * FROM user_persona_snapshot ORDER BY createTime DESC LIMIT :limit")
    suspend fun getRecentSnapshots(limit: Int = 10): List<UserPersonaSnapshot>

    @Query("DELETE FROM user_persona_snapshot WHERE id NOT IN (SELECT id FROM user_persona_snapshot ORDER BY createTime DESC LIMIT :keepCount)")
    suspend fun trimOldSnapshots(keepCount: Int = 30)

    @Query("SELECT COUNT(*) FROM user_persona_snapshot")
    suspend fun getCount(): Int
}
```

### 2.4 完整实现：UserPersonaEngine

```kotlin
// 文件: core/ai/UserPersonaEngine.kt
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
                val previousSnapshot = app.userPersonaSnapshotDao.getLatestSnapshot()

                if (dataPoints < MIN_DATA_POINTS_FOR_AI && previousSnapshot != null) {
                    Log.d(TAG, "数据点不足($dataPoints)，保持现有画像")
                    return@withContext previousSnapshot
                }

                // 构建AI Prompt
                val prompt = buildPersonaPrompt(localProfile, previousSnapshot, forceFullUpdate)

                // 调用AI（通过AIDispatcher，不直接调用HTTP）
                val aiResponse = AIDispatcher.generateContent(prompt)

                // 解析AI响应并构建快照
                val snapshot = parseAIResponseAndUpdate(
                    aiResponse = aiResponse,
                    localProfile = localProfile,
                    previousSnapshot = previousSnapshot,
                    config = config
                )

                // 持久化
                if (previousSnapshot == null) {
                    app.userPersonaSnapshotDao.insert(snapshot)
                } else {
                    app.userPersonaSnapshotDao.update(snapshot.copy(id = previousSnapshot.id))
                }

                // 清理旧快照
                app.userPersonaSnapshotDao.trimOldSnapshots(UserPersonaSnapshot.MAX_SNAPSHOTS)

                Log.d(TAG, "用户画像更新完成, 数据点: $dataPoints, AI置信度: ${snapshot.aiConfidence}")
                snapshot

            } catch (e: Exception) {
                Log.e(TAG, "用户画像更新失败: ${e.message}", e)
                // 降级：返回上一次的快照
                try {
                    GaokaoAIPlannerApp.instance.userPersonaSnapshotDao.getLatestSnapshot()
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
            GaokaoAIPlannerApp.instance.userPersonaSnapshotDao.getLatestSnapshot()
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
                val weakArray = JSONArray(persona.weakSubjects)
                val weakList = (0 until weakArray.length()).map { weakArray.getString(it) }
                append("薄弱学科：${weakList.joinToString("、")}。")
            }
            if (persona.errorPatterns.isNotEmpty()) {
                val patternArray = JSONArray(persona.errorPatterns)
                val topPatterns = (0 until minOf(3, patternArray.length())).map {
                    patternArray.getJSONObject(it).getString("pattern")
                }
                append("常见错误：${topPatterns.joinToString("、")}。")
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
```

---

## 3. 核心场景二：智能错因深度分析（DeepErrorAnalyzer）

### 3.1 问题分析

现有 `WrongQuestion` 实体有 `errorReason` 字段，但大多数情况下是空的或非常简略。`ExamAnalyzer` 的OCR识别后也只是简单分类错误类型（MISREAD/CALCULATION_ERROR等），**没有深入分析错误的根本原因**。

**目标**：利用AI对错题进行深度分析，找出错误背后的**知识盲区**和**思维误区**，并生成针对性的改进建议。

### 3.2 完整实现

```kotlin
// 文件: core/ai/DeepErrorAnalyzer.kt
package com.example.gaokaoaiplanner.core.ai

import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * 智能错因深度分析引擎
 *
 * 核心职责：
 * 1. 对单道错题进行深度根因分析
 * 2. 批量分析错题，发现错误模式
 * 3. 生成针对性改进建议
 * 4. 将分析结果回写WrongQuestion表
 *
 * 与现有系统的关系：
 * - 读取 WrongQuestionRepository 获取错题数据
 * - 通过 AIDispatcher.generateContent() 调用AI
 * - 分析结果写回 WrongQuestion 的 errorReason / analysisText 字段
 * - 同时更新 KnowledgePointAbility 的 errorPenaltyFactor
 */
object DeepErrorAnalyzer {

    private const val TAG = "DeepErrorAnalyzer"

    /**
     * 单题深度分析结果
     */
    data class DeepAnalysis(
        val wrongQuestionId: Long,
        val rootCause: String,              // 根本原因（如"对导数几何意义的理解有偏差"）
        val knowledgeGap: String,           // 知识盲区（如"导数与切线方程的关系"）
        val thinkingError: String,          // 思维误区（如"混淆了f'(x)和f(x)的图像关系"）
        val improvementSuggestion: String,  // 改进建议（具体可执行）
        val relatedConcepts: List<String>,  // 关联概念（需要复习的知识点）
        val difficultyAssessment: Int,      // 难度重新评估 1-5
        val similarQuestionTypes: List<String> // 需要练习的同类题型
    )

    /**
     * 批量分析结果
     */
    data class BatchAnalysisResult(
        val analyses: List<DeepAnalysis>,
        val errorPatterns: List<String>,    // 发现的错误模式
        val overallDiagnosis: String,       // 总体诊断
        val priorityActions: List<String>   // 优先行动项
    )

    /**
     * 对单道错题进行深度分析
     */
    suspend fun analyzeSingleError(wrongQuestion: WrongQuestion): DeepAnalysis? =
        withContext(Dispatchers.IO) {
            try {
                // 获取用户画像作为上下文
                val personaSummary = UserPersonaEngine.getPersonaSummary()

                val prompt = buildSingleAnalysisPrompt(wrongQuestion, personaSummary)
                val response = AIDispatcher.generateContent(prompt)

                val analysis = parseSingleAnalysis(response, wrongQuestion.id)

                // 回写分析结果到数据库
                if (analysis != null) {
                    updateWrongQuestionWithAnalysis(wrongQuestion, analysis)
                }

                analysis
            } catch (e: Exception) {
                Log.e(TAG, "单题分析失败: ${e.message}", e)
                null
            }
        }

    /**
     * 批量分析错题（一次AI调用分析多道题，节省Token）
     * @param maxQuestions 最多分析几道题（建议5-10，避免Token浪费）
     */
    suspend fun analyzeBatchErrors(
        wrongQuestions: List<WrongQuestion>,
        maxQuestions: Int = 8
    ): BatchAnalysisResult = withContext(Dispatchers.IO) {
        try {
            if (wrongQuestions.isEmpty()) {
                return@withContext BatchAnalysisResult(
                    analyses = emptyList(),
                    errorPatterns = emptyList(),
                    overallDiagnosis = "无错题数据",
                    priorityActions = emptyList()
                )
            }

            val questionsToAnalyze = wrongQuestions.take(maxQuestions)
            val personaSummary = UserPersonaEngine.getPersonaSummary()

            val prompt = buildBatchAnalysisPrompt(questionsToAnalyze, personaSummary)
            val response = AIDispatcher.generateContent(prompt)

            val result = parseBatchAnalysis(response, questionsToAnalyze)

            // 批量回写
            for (analysis in result.analyses) {
                val originalQuestion = questionsToAnalyze.find { it.id == analysis.wrongQuestionId }
                if (originalQuestion != null) {
                    updateWrongQuestionWithAnalysis(originalQuestion, analysis)
                }
            }

            result
        } catch (e: Exception) {
            Log.e(TAG, "批量分析失败: ${e.message}", e)
            BatchAnalysisResult(
                analyses = emptyList(),
                errorPatterns = listOf("分析失败：${e.message}"),
                overallDiagnosis = "AI分析暂时不可用",
                priorityActions = emptyList()
            )
        }
    }

    /**
     * 分析某个科目的所有高频错题，生成科目级诊断报告
     */
    suspend fun analyzeSubjectErrors(subject: String): String = withContext(Dispatchers.IO) {
        try {
            val app = GaokaoAIPlannerApp.instance
            val allErrors = app.wrongQuestionRepository.getWrongQuestionsBySubjectSync(subject)
            val highFreqErrors = allErrors
                .filter { it.isHighFreq || it.errorCount >= 2 }
                .sortedByDescending { it.errorCount }
                .take(15)

            if (highFreqErrors.isEmpty()) {
                return@withContext "$subject 科目暂无高频错题，继续保持！"
            }

            val personaSummary = UserPersonaEngine.getPersonaSummary()

            val prompt = """
你是一位资深高考${subject}教师，请分析以下学生的高频错题，给出科目级诊断报告。

【学生画像摘要】
$personaSummary

【高频错题列表】
${highFreqErrors.mapIndexed { index, q ->
    "${index + 1}. [${q.errorType.name}] ${q.examPoint}" +
    (if (q.errorReason.isNotEmpty()) "\n   错误原因：${q.errorReason}" else "") +
    (if (q.questionContent.isNotEmpty()) "\n   题目：${q.questionContent.take(100)}" else "") +
    "\n   错误次数：${q.errorCount}  难度：${q.difficulty}"
}.joinToString("\n")}

请输出以下内容（纯文本，不要JSON）：

## 一、错误模式分析
（识别2-3个最常见的错误模式，每个模式说明出现频率和典型例子）

## 二、知识盲区诊断
（列出需要重点补充的知识点，按优先级排序）

## 三、思维误区纠正
（指出学生的思维偏差，给出正确的思考方式）

## 四、针对性训练建议
（推荐3-5个具体的练习方向，说明每个方向的预期提分效果）
            """.trimIndent()

            AIDispatcher.generateContent(prompt)

        } catch (e: Exception) {
            Log.e(TAG, "科目错题分析失败: ${e.message}", e)
            "分析暂时不可用，请稍后重试"
        }
    }

    /**
     * 构建单题分析Prompt
     */
    private fun buildSingleAnalysisPrompt(
        question: WrongQuestion,
        personaSummary: String
    ): String {
        return """
你是一位资深高考教师，请对以下错题进行深度分析。

【学生画像】
$personaSummary

【错题信息】
- 科目：${question.subject}
- 考点：${question.examPoint}
- 错误类型：${question.errorType.name}
- 错误次数：${question.errorCount}
- 难度：${question.difficulty}/5
${if (question.questionContent.isNotEmpty()) "- 题目内容：${question.questionContent.take(200)}" else ""}
${if (question.userAnswer.isNotEmpty()) "- 学生答案：${question.userAnswer}" else ""}
${if (question.correctAnswer.isNotEmpty()) "- 正确答案：${question.correctAnswer}" else ""}
${if (question.errorReason.isNotEmpty()) "- 原始错误原因：${question.errorReason}" else ""}

请严格按以下JSON格式输出：
```json
{
  "rootCause": "错误的根本原因（一句话，如：对XX概念理解有偏差）",
  "knowledgeGap": "涉及的知识盲区（具体知识点名称）",
  "thinkingError": "思维误区描述（如：混淆了A和B的关系）",
  "improvementSuggestion": "具体改进建议（50字以内，可执行）",
  "relatedConcepts": ["需要复习的关联概念1", "关联概念2"],
  "difficultyAssessment": 3,
  "similarQuestionTypes": ["需要练习的同类题型1"]
}
```

注意：
1. rootCause 要深入到认知层面，不要只说"计算错误"
2. improvementSuggestion 要具体可执行，如"复习XX公式的推导过程，做5道基础题巩固"
3. difficultyAssessment 是你对该题实际难度的重新评估（1-5）
        """.trimIndent()
    }

    /**
     * 构建批量分析Prompt（一次调用分析多道题，高效利用Token）
     */
    private fun buildBatchAnalysisPrompt(
        questions: List<WrongQuestion>,
        personaSummary: String
    ): String {
        val questionList = questions.mapIndexed { index, q ->
            "${index + 1}. [ID:${q.id}] [${q.subject}] [${q.errorType.name}] ${q.examPoint}" +
            (if (q.errorReason.isNotEmpty()) " - ${q.errorReason}" else "") +
            " (错${q.errorCount}次, 难度${q.difficulty})"
        }.joinToString("\n")

        return """
你是一位资深高考教师，请对以下${questions.size}道错题进行批量深度分析。

【学生画像】
$personaSummary

【错题列表】
$questionList

请严格按以下JSON格式输出：
```json
{
  "analyses": [
    {
      "questionId": 题目ID数字,
      "rootCause": "根本原因",
      "knowledgeGap": "知识盲区",
      "thinkingError": "思维误区",
      "improvementSuggestion": "改进建议",
      "relatedConcepts": ["关联概念"],
      "difficultyAssessment": 3,
      "similarQuestionTypes": ["同类题型"]
    }
  ],
  "errorPatterns": [
    "发现的错误模式1（如：涉及XX知识点时经常出错）",
    "发现的错误模式2"
  ],
  "overallDiagnosis": "总体诊断（100字以内）",
  "priorityActions": [
    "最优先应该做的事1",
    "最优先应该做的事2"
  ]
}
```

注意：
1. analyses 数组的顺序与输入错题列表一致
2. questionId 必须是数字类型，对应输入中的ID
3. errorPatterns 要从多道题中找出共性错误模式
4. overallDiagnosis 要综合所有错题给出整体判断
        """.trimIndent()
    }

    /**
     * 解析单题分析结果
     */
    private fun parseSingleAnalysis(response: String, questionId: Long): DeepAnalysis? {
        val json = extractJson(response) ?: return null
        return try {
            DeepAnalysis(
                wrongQuestionId = questionId,
                rootCause = json.optString("rootCause", ""),
                knowledgeGap = json.optString("knowledgeGap", ""),
                thinkingError = json.optString("thinkingError", ""),
                improvementSuggestion = json.optString("improvementSuggestion", ""),
                relatedConcepts = json.optJSONArray("relatedConcepts")?.let { array ->
                    (0 until array.length()).map { array.getString(it) }
                } ?: emptyList(),
                difficultyAssessment = json.optInt("difficultyAssessment", 3).coerceIn(1, 5),
                similarQuestionTypes = json.optJSONArray("similarQuestionTypes")?.let { array ->
                    (0 until array.length()).map { array.getString(it) }
                } ?: emptyList()
            )
        } catch (e: Exception) {
            Log.e(TAG, "解析单题分析失败: ${e.message}", e)
            null
        }
    }

    /**
     * 解析批量分析结果
     */
    private fun parseBatchAnalysis(
        response: String,
        originalQuestions: List<WrongQuestion>
    ): BatchAnalysisResult {
        val json = extractJson(response) ?: return BatchAnalysisResult(
            analyses = emptyList(),
            errorPatterns = emptyList(),
            overallDiagnosis = "AI响应解析失败",
            priorityActions = emptyList()
        )

        return try {
            val analyses = mutableListOf<DeepAnalysis>()
            val analysesArray = json.optJSONArray("analyses")

            if (analysesArray != null) {
                for (i in 0 until analysesArray.length()) {
                    val item = analysesArray.getJSONObject(i)
                    analyses.add(DeepAnalysis(
                        wrongQuestionId = item.optLong("questionId", 0),
                        rootCause = item.optString("rootCause", ""),
                        knowledgeGap = item.optString("knowledgeGap", ""),
                        thinkingError = item.optString("thinkingError", ""),
                        improvementSuggestion = item.optString("improvementSuggestion", ""),
                        relatedConcepts = item.optJSONArray("relatedConcepts")?.let { array ->
                            (0 until array.length()).map { array.getString(it) }
                        } ?: emptyList(),
                        difficultyAssessment = item.optInt("difficultyAssessment", 3).coerceIn(1, 5),
                        similarQuestionTypes = item.optJSONArray("similarQuestionTypes")?.let { array ->
                            (0 until array.length()).map { array.getString(it) }
                        } ?: emptyList()
                    ))
                }
            }

            val errorPatterns = json.optJSONArray("errorPatterns")?.let { array ->
                (0 until array.length()).map { array.getString(it) }
            } ?: emptyList()

            val priorityActions = json.optJSONArray("priorityActions")?.let { array ->
                (0 until array.length()).map { array.getString(it) }
            } ?: emptyList()

            BatchAnalysisResult(
                analyses = analyses,
                errorPatterns = errorPatterns,
                overallDiagnosis = json.optString("overallDiagnosis", ""),
                priorityActions = priorityActions
            )
        } catch (e: Exception) {
            Log.e(TAG, "解析批量分析失败: ${e.message}", e)
            BatchAnalysisResult(
                analyses = emptyList(),
                errorPatterns = emptyList(),
                overallDiagnosis = "解析失败",
                priorityActions = emptyList()
            )
        }
    }

    /**
     * 将分析结果回写WrongQuestion
     */
    private suspend fun updateWrongQuestionWithAnalysis(
        original: WrongQuestion,
        analysis: DeepAnalysis
    ) {
        try {
            val app = GaokaoAIPlannerApp.instance
            val updated = original.copy(
                errorReason = analysis.rootCause,
                analysisText = buildString {
                    append("【根本原因】${analysis.rootCause}\n")
                    append("【知识盲区】${analysis.knowledgeGap}\n")
                    append("【思维误区】${analysis.thinkingError}\n")
                    append("【改进建议】${analysis.improvementSuggestion}\n")
                    if (analysis.relatedConcepts.isNotEmpty()) {
                        append("【关联概念】${analysis.relatedConcepts.joinToString("、")}\n")
                    }
                    if (analysis.similarQuestionTypes.isNotEmpty()) {
                        append("【同类题型】${analysis.similarQuestionTypes.joinToString("、")}")
                    }
                },
                difficulty = analysis.difficultyAssessment
            )
            app.wrongQuestionRepository.updateWrongQuestion(updated)
        } catch (e: Exception) {
            Log.e(TAG, "回写分析结果失败: ${e.message}", e)
        }
    }

    /**
     * 从响应中提取JSON
     */
    private fun extractJson(response: String): JSONObject? {
        // 尝试直接解析
        try { return JSONObject(response.trim()) } catch (_: Exception) {}

        // 尝试提取 ```json ... ```
        val regex = """```json\s*([\s\S]*?)\s*```""".toRegex()
        regex.find(response)?.let {
            try { return JSONObject(it.groupValues[1].trim()) } catch (_: Exception) {}
        }

        // 尝试提取 { ... }
        val first = response.indexOf('{')
        val last = response.lastIndexOf('}')
        if (first >= 0 && last > first) {
            try { return JSONObject(response.substring(first, last + 1)) } catch (_: Exception) {}
        }

        return null
    }
}
```

---

## 4. 核心场景三：AI驱动的学习路径优化（AILearningPathOptimizer）

### 4.1 问题分析

现有 `RLPathPlanner` 使用Q-Learning + MCTS + A*，但：
1. `DeepKnowledgeTracing` 的Transformer权重是随机的，预测无意义
2. `NeuroSymbolicReasoner.learnRulesFromData()` 是空实现
3. `ColdStartEngine.loadKnowledgePoints()` 返回空列表

**目标**：用AI替代未训练的本地模型，提供**真正有效**的知识点掌握率预测和学习路径建议。

### 4.2 完整实现

```kotlin
// 文件: core/ai/AILearningPathOptimizer.kt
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

                val response = AIDispatcher.generateContent(prompt)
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
     */
    suspend fun generateLearningPath(
        targetSubject: String? = null,
        maxNodes: Int = 15
    ): LearningPath? = withContext(Dispatchers.IO) {
        try {
            val app = GaokaoAIPlannerApp.instance
            val config = app.systemConfigRepository.getSystemConfigSync()
            val targetScore = config?.targetGaokaoScore ?: 650

            // 获取所有未掌握的知识点
            val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            val unmastered = allAbilities.filter { it.abilityScore < 85 }

            if (unmastered.isEmpty()) {
                return@withContext LearningPath(
                    nodes = emptyList(),
                    totalEstimatedSessions = 0,
                    expectedScoreGain = 0f,
                    bottleneckAnalysis = "所有知识点已掌握！",
                    strategy = "进入综合复习和模考阶段"
                )
            }

            // 如果指定了科目，只分析该科目
            val targetAbilities = if (targetSubject != null) {
                unmastered.filter { it.subject == targetSubject }
            } else {
                unmastered
            }

            if (targetAbilities.isEmpty()) {
                return@withContext null
            }

            val personaSummary = UserPersonaEngine.getPersonaSummary()

            // 获取错题数据
            val wrongQuestions = app.wrongQuestionRepository.getAllWrongQuestionsSync()
            val highFreqErrorKPs = wrongQuestions
                .filter { it.isHighFreq || it.errorCount >= 2 }
                .mapNotNull { it.relatedKnowledgePointId }
                .toSet()

            val prompt = buildLearningPathPrompt(
                abilities = targetAbilities,
                highFreqErrorKPIds = highFreqErrorKPs,
                personaSummary = personaSummary,
                targetScore = targetScore,
                config = config
            )

            val response = AIDispatcher.generateContent(prompt)
            val path = parseLearningPath(response, targetAbilities)

            // 更新知识点的重要性因子（供TaskGenerator使用）
            for (node in path.nodes) {
                val ability = targetAbilities.find { it.id == node.knowledgePointId }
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

            AIDispatcher.generateContent(prompt)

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
```

---

## 5. 核心场景四：个性化任务生成增强（SmartTaskEnhancer）

### 5.1 问题分析

现有 `TaskGenerator` 使用多因子评分公式生成每日任务，但公式是静态的——不考虑用户的**学习风格偏好**、**疲劳模式**和**AI识别的错误模式**。

**目标**：在现有 `TaskGenerator` 基础上增加AI增强层，让每日任务更贴合用户当前状态。

### 5.2 完整实现

```kotlin
// 文件: core/ai/SmartTaskEnhancer.kt
package com.example.gaokaoaiplanner.core.ai

import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 智能任务增强器
 *
 * 核心职责：
 * 1. 对TaskGenerator生成的任务进行AI增强排序
 * 2. 根据用户画像调整任务难度和数量
 * 3. 为每个任务附加AI生成的学习建议
 * 4. 根据疲劳模式优化任务时间安排
 *
 * 与现有系统的关系：
 * - 不修改 TaskGenerator，而是在其输出基础上进行增强
 * - 读取 UserPersonaEngine 获取用户画像
 * - 通过 AIDispatcher.generateContent() 调用AI
 * - 增强后的任务直接使用，不影响原有任务生成流程
 */
object SmartTaskEnhancer {

    private const val TAG = "SmartTaskEnhancer"

    /**
     * 增强后的任务
     */
    data class EnhancedTask(
        val originalTask: LearningTask,
        val aiPriority: Int,               // AI调整后的优先级 1-10
        val aiStudyTip: String,            // AI生成的学习小贴士
        val recommendedApproach: String,   // AI推荐的学习方法
        val estimatedMinutes: Int,         // AI预估完成时间（分钟）
        val energyRequirement: Int         // 能量消耗预估 1-5
    )

    /**
     * AI增强每日任务
     * @param tasks TaskGenerator生成的原始任务列表
     * @return 增强后的任务列表（按AI推荐顺序排列）
     */
    suspend fun enhanceDailyTasks(tasks: List<LearningTask>): List<EnhancedTask> =
        withContext(Dispatchers.IO) {
            try {
                if (tasks.isEmpty()) return@withContext emptyList()

                val persona = UserPersonaEngine.getCurrentPersona()
                val currentEnergy = com.example.gaokaoaiplanner.core.energy.EnergyManager.getCurrentEnergy()

                // 获取任务关联的知识点信息
                val app = GaokaoAIPlannerApp.instance
                val taskKpMap = mutableMapOf<Long, KnowledgePointAbility>()
                for (task in tasks) {
                    if (task.knowledgePointId !in taskKpMap) {
                        val kp = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
                        if (kp != null) taskKpMap[task.knowledgePointId] = kp
                    }
                }

                // 构建AI Prompt
                val prompt = buildEnhancementPrompt(tasks, taskKpMap, persona, currentEnergy)
                val response = AIDispatcher.generateContent(prompt)

                // 解析AI响应
                val enhancements = parseEnhancements(response, tasks)

                // 合并结果
                tasks.map { task ->
                    val enhancement = enhancements[task.id]
                    EnhancedTask(
                        originalTask = task,
                        aiPriority = enhancement?.optInt("priority", 5) ?: 5,
                        aiStudyTip = enhancement?.optString("studyTip", "") ?: "",
                        recommendedApproach = enhancement?.optString("approach", "") ?: "",
                        estimatedMinutes = enhancement?.optInt("estimatedMinutes", 30) ?: 30,
                        energyRequirement = enhancement?.optInt("energyReq", 3) ?: 3
                    )
                }.sortedByDescending { it.aiPriority }

            } catch (e: Exception) {
                Log.e(TAG, "任务增强失败: ${e.message}", e)
                // 降级：返回原始任务，不做增强
                tasks.map { task ->
                    EnhancedTask(
                        originalTask = task,
                        aiPriority = 5,
                        aiStudyTip = "",
                        recommendedApproach = "",
                        estimatedMinutes = 30,
                        energyRequirement = 3
                    )
                }
            }
        }

    /**
     * AI生成今日学习计划摘要
     */
    suspend fun generateDailyPlanSummary(tasks: List<LearningTask>): String =
        withContext(Dispatchers.IO) {
            try {
                if (tasks.isEmpty()) return@withContext "今日暂无学习任务"

                val personaSummary = UserPersonaEngine.getPersonaSummary()
                val currentEnergy = com.example.gaokaoaiplanner.core.energy.EnergyManager.getCurrentEnergy()

                val app = GaokaoAIPlannerApp.instance
                val taskDescriptions = tasks.map { task ->
                    val kp = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
                    "- ${kp?.knowledgePoint ?: "未知知识点"} (${task.taskType.name}, ${task.completionStatus.name})"
                }.joinToString("\n")

                val prompt = """
你是一位高考学习计划师。请为今日学习任务生成一段简短的计划摘要（50-80字），帮助学生明确今天的学习重点。

【学生画像】
$personaSummary

【当前能量】$currentEnergy/100

【今日任务】
$taskDescriptions

要求：
1. 点明今天最重要的1-2个任务
2. 根据能量值给出学习节奏建议
3. 一句话鼓励
                """.trimIndent()

                AIDispatcher.generateContent(prompt)

            } catch (e: Exception) {
                Log.e(TAG, "生成计划摘要失败: ${e.message}", e)
                "今日有${tasks.size}个学习任务，加油！"
            }
        }

    /**
     * 构建任务增强Prompt
     */
    private fun buildEnhancementPrompt(
        tasks: List<LearningTask>,
        kpMap: Map<Long, KnowledgePointAbility>,
        persona: com.example.gaokaoaiplanner.data.local.entity.UserPersonaSnapshot?,
        currentEnergy: Int
    ): String {
        val taskList = tasks.mapIndexed { index, task ->
            val kp = kpMap[task.knowledgePointId]
            """
            ${index + 1}. [任务ID:${task.id}] ${kp?.knowledgePoint ?: "未知"}
               科目:${kp?.subject ?: "?"} 当前能力:${kp?.abilityScore ?: "?"}分
               类型:${task.taskType.name} 预计提分:${task.expectedScoreImprovement}
               推荐题数:${task.recommendedQuestionCount}
            """.trimIndent()
        }.joinToString("\n")

        return """
你是一位高考学习效率优化专家。请对以下今日学习任务进行优化排序和增强。

【学生画像】
${persona?.let {
    "学习风格：${it.learningStyle}\n" +
    "疲劳模式：${it.fatiguePattern}\n" +
    "最佳学习时长：${it.optimalSessionLength}分钟\n" +
    "薄弱学科：${it.weakSubjects}\n" +
    "错误模式：${it.errorPatterns}"
} ?: "暂无画像数据"}

【当前能量】$currentEnergy/100
${if (currentEnergy < 30) "⚠️ 学生当前能量较低，建议减少任务量或降低难度" else ""}

【待优化任务】
$taskList

请严格按以下JSON格式输出：
```json
{
  "enhancements": {
    "任务ID数字": {
      "priority": 8,
      "studyTip": "一句话学习小贴士",
      "approach": "推荐的学习方法（如：先复习公式再做5道基础题）",
      "estimatedMinutes": 30,
      "energyReq": 3
    }
  },
  "schedulingTip": "今日任务安排建议（如：先做高能量消耗的数学，休息后再做英语）"
}
```

注意：
1. priority 范围1-10，综合考虑：提分空间、当前能量、知识点优先级
2. 如果能量低（<40），降低高难度任务的优先级
3. energyReq 表示该任务的能量消耗（1=轻松 5=很耗脑）
4. estimatedMinutes 根据知识点难度和学生水平估算
5. schedulingTip 给出今天的最佳学习顺序建议
        """.trimIndent()
    }

    /**
     * 解析增强结果
     */
    private fun parseEnhancements(
        response: String,
        tasks: List<LearningTask>
    ): Map<Long, JSONObject> {
        val json = extractJson(response) ?: return emptyMap()
        return try {
            val result = mutableMapOf<Long, JSONObject>()
            val enhancements = json.optJSONObject("enhancements") ?: return emptyMap()

            for (task in tasks) {
                val key = task.id.toString()
                if (enhancements.has(key)) {
                    result[task.id] = enhancements.getJSONObject(key)
                }
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "解析增强结果失败: ${e.message}", e)
            emptyMap()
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
```

---

## 6. 核心场景五：AI分数预测与提分策略（AIScoreAdvisor）

### 6.1 问题分析

现有 `ScorePredictor` 基于时序加权回归，公式固定，不考虑用户的**学习效率趋势**、**错误模式变化**和**AI画像洞察**。

**目标**：用AI增强分数预测，并生成**个性化提分策略**。

### 6.2 完整实现

```kotlin
// 文件: core/ai/AIScoreAdvisor.kt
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

            val persona = UserPersonaEngine.getCurrentPersona()
            val personaSummary = UserPersonaEngine.getPersonaSummary()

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
            val currentPrediction = app.coreScorePredictor().predict()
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

            AIDispatcher.generateContent(prompt)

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
```

---

## 7. 集成指南：如何将新模块接入现有系统

### 7.1 数据库迁移

在 `AppDatabase.kt` 中添加新表和迁移：

```kotlin
// ===== AppDatabase.kt 中需要修改的部分 =====

// 1. entities 数组中添加新实体
@Database(
    entities = [
        // ... 现有实体 ...
        UserPersonaSnapshot::class,  // 新增
    ],
    version = 27,  // 版本号 +1
    exportSchema = false
)

// 2. 添加新的抽象DAO
abstract fun userPersonaSnapshotDao(): UserPersonaSnapshotDao

// 3. 添加迁移
val MIGRATION_26_27 = object : Migration(26, 27) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("""
            CREATE TABLE IF NOT EXISTS user_persona_snapshot (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                learningStyle TEXT NOT NULL DEFAULT '',
                peakStudyHours TEXT NOT NULL DEFAULT '',
                optimalSessionLength INTEGER NOT NULL DEFAULT 45,
                fatiguePattern TEXT NOT NULL DEFAULT '',
                subjectProfile TEXT NOT NULL DEFAULT '',
                strongSubjects TEXT NOT NULL DEFAULT '',
                weakSubjects TEXT NOT NULL DEFAULT '',
                crossSubjectInsight TEXT NOT NULL DEFAULT '',
                errorPatterns TEXT NOT NULL DEFAULT '',
                errorTrend TEXT NOT NULL DEFAULT '',
                conceptualGaps TEXT NOT NULL DEFAULT '',
                overallProgress REAL NOT NULL DEFAULT 0,
                predictedGaokaoScore REAL NOT NULL DEFAULT 0,
                scoreTrend TEXT NOT NULL DEFAULT 'stable',
                daysToGaokao INTEGER NOT NULL DEFAULT 0,
                personalizedStrategy TEXT NOT NULL DEFAULT '',
                priorityKnowledgePoints TEXT NOT NULL DEFAULT '',
                riskWarnings TEXT NOT NULL DEFAULT '',
                snapshotVersion INTEGER NOT NULL DEFAULT 1,
                dataPointsUsed INTEGER NOT NULL DEFAULT 0,
                aiConfidence REAL NOT NULL DEFAULT 0,
                createTime INTEGER NOT NULL,
                updateTime INTEGER NOT NULL
            )
        """)
    }
}

// 4. 在 getInstance 中添加迁移
.addMigrations(MIGRATION_26_27)
```

### 7.2 Application注册

在 `GaokaoAIPlannerApp.kt` 中添加Repository：

```kotlin
// ===== GaokaoAIPlannerApp.kt 中需要添加的部分 =====

// 新增 lazy 属性
val userPersonaSnapshotRepository: UserPersonaSnapshotRepository by lazy {
    UserPersonaSnapshotRepository(database.userPersonaSnapshotDao())
}

// 在 onCreate 的延迟初始化块中添加（约1秒后的初始化序列中）
try {
    // 首次启动时生成基础画像
    val existingPersona = userPersonaSnapshotRepository.getLatestSnapshotSync()
    if (existingPersona == null) {
        applicationScope.launch {
            kotlinx.coroutines.delay(5000) // 等待数据初始化完成
            UserPersonaEngine.refreshPersona()
        }
    }
} catch (e: Exception) {
    android.util.Log.e("GaokaoAIPlannerApp", "用户画像初始化失败", e)
}
```

新增Repository类：

```kotlin
// 文件: data/repository/UserPersonaSnapshotRepository.kt
package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.UserPersonaSnapshotDao
import com.example.gaokaoaiplanner.data.local.entity.UserPersonaSnapshot
import kotlinx.coroutines.flow.Flow

class UserPersonaSnapshotRepository(
    private val dao: UserPersonaSnapshotDao
) {
    fun observeLatest(): Flow<UserPersonaSnapshot?> = dao.observeLatestSnapshot()

    suspend fun getLatestSnapshotSync(): UserPersonaSnapshot? = dao.getLatestSnapshot()

    suspend fun getRecentSnapshots(limit: Int = 10): List<UserPersonaSnapshot> =
        dao.getRecentSnapshots(limit)

    suspend fun insert(snapshot: UserPersonaSnapshot): Long = dao.insert(snapshot)

    suspend fun update(snapshot: UserPersonaSnapshot) = dao.update(snapshot)
}
```

### 7.3 WrongQuestionRepository 补充方法

现有 `WrongQuestionRepository` 可能缺少一些方法，需要补充：

```kotlin
// ===== WrongQuestionRepository.kt 中需要添加的方法 =====

/**
 * 获取所有错题（同步）
 */
suspend fun getAllWrongQuestionsSync(): List<WrongQuestion> =
    wrongQuestionDao.getAllWrongQuestionsSync()

/**
 * 按科目获取错题（同步）
 */
suspend fun getWrongQuestionsBySubjectSync(subject: String): List<WrongQuestion> =
    wrongQuestionDao.getWrongQuestionsBySubjectSync(subject)

/**
 * 更新错题
 */
suspend fun updateWrongQuestion(question: WrongQuestion) =
    wrongQuestionDao.updateWrongQuestion(question)
```

对应DAO中添加：

```kotlin
// ===== WrongQuestionDao.kt 中需要添加的方法 =====

@Query("SELECT * FROM wrong_question ORDER BY lastErrorTime DESC")
suspend fun getAllWrongQuestionsSync(): List<WrongQuestion>

@Query("SELECT * FROM wrong_question WHERE subject = :subject ORDER BY errorCount DESC")
suspend fun getWrongQuestionsBySubjectSync(subject: String): List<WrongQuestion>

@Update
suspend fun updateWrongQuestion(question: WrongQuestion)
```

### 7.4 KnowledgePointAbilityRepository 补充方法

```kotlin
// ===== KnowledgePointAbilityRepository.kt 中需要添加的方法 =====

/**
 * 按科目获取所有知识点（同步，供AILearningPathOptimizer使用）
 */
suspend fun getAbilitiesBySubjectSync(subject: String): List<KnowledgePointAbility> =
    knowledgePointAbilityDao.getAbilitiesBySubjectSync(subject)
```

对应DAO中添加：

```kotlin
// ===== KnowledgePointAbilityDao.kt 中需要添加的方法 =====

@Query("SELECT * FROM knowledge_point_ability WHERE subject = :subject")
suspend fun getAbilitiesBySubjectSync(subject: String): List<KnowledgePointAbility>
```

### 7.5 MockExamRecordRepository 补充方法

```kotlin
// ===== MockExamRecordRepository.kt 中需要添加的方法 =====

@Query("SELECT * FROM mock_exam_record ORDER BY examDate DESC")
suspend fun getAllRecordsSync(): List<MockExamRecord>
```

### 7.6 触发时机集成

在现有代码的关键节点插入AI增强调用：

```kotlin
// ===== 场景1：每日首次打开APP时 =====
// 在 MainActivity 或 HomeFragment 的 onResume 中
// 注意：使用防抖，避免重复触发

private var hasRefreshedPersonaToday = false

override fun onResume() {
    super.onResume()
    if (!hasRefreshedPersonaToday) {
        hasRefreshedPersonaToday = true
        lifecycleScope.launch {
            // 增量更新用户画像（轻量级）
            UserPersonaEngine.refreshPersona(forceFullUpdate = false)
        }
    }
}

// ===== 场景2：试卷扫描分析完成后 =====
// 在 ExamAnalyzer 的分析完成回调中
// 在 onExamAnalysisComplete() 方法中添加：

lifecycleScope.launch {
    // 全量更新用户画像
    UserPersonaEngine.refreshPersona(forceFullUpdate = true)

    // 批量分析错题
    val recentWrongQuestions = wrongQuestionRepository
        .getRecentWrongQuestionsSync(limit = 8)
    DeepErrorAnalyzer.analyzeBatchErrors(recentWrongQuestions)
}

// ===== 场景3：每日任务生成后 =====
// 在 TaskGenerator.generateDailyTasks() 返回后

val tasks = TaskGenerator.generateDailyTasks(planMode, config)
val enhancedTasks = SmartTaskEnhancer.enhanceDailyTasks(tasks)
// 使用 enhancedTasks 替代 tasks 展示给用户

// ===== 场景4：分数预测页面 =====
// 在 AnalysisFragment 或 ScoreFragment 中

val aiPrediction = AIScoreAdvisor.predictWithAI()
// 展示AI预测结果，与ScorePredictor的公式预测对比
```

### 7.7 AIDispatcher.generateContent 方法

现有 `AIDispatcher` 中**已有** `generateContent(prompt: String)` 方法（位于 AIDispatcher.kt 约第1654行），所有新模块直接调用即可，**无需添加任何代码**。

```kotlin
// 已有方法签名（AIDispatcher.kt）：
suspend fun generateContent(prompt: String): String

// 新模块中的调用方式（厂商无关）：
val response = AIDispatcher.generateContent(prompt)
```

> **重要说明**：`callAPI`、`callZhipuAPI`、`callGenericTextAPI`、`callXiaomiTextAPI` 等HTTP调用方法**完全不修改**。

---

## 8. Token预算管理策略

### 8.1 问题背景

用户有16亿小米MiMo Token，有效期1个月。需要**高效利用**这些Token，避免浪费。

### 8.2 Token消耗估算

| 场景 | 单次Token消耗（估算） | 触发频率 | 月消耗（估算） |
|------|----------------------|----------|---------------|
| 用户画像更新 | 2000-4000 | 1次/天 | 60K-120K |
| 单题错因分析 | 500-1000 | 按需 | 50K-200K |
| 批量错因分析（8题） | 3000-5000 | 1-2次/周 | 12K-40K |
| 掌握率预测（单科） | 2000-4000 | 1次/周/科 | 48K-96K |
| 学习路径生成 | 3000-5000 | 1次/周 | 12K-20K |
| 任务增强 | 1500-3000 | 1次/天 | 45K-90K |
| 分数预测 | 2000-3000 | 1次/周 | 8K-12K |
| 冲刺策略 | 3000-5000 | 1次/月 | 3K-5K |
| **月总计** | | | **约240K-580K** |

16亿Token远超月消耗，**完全够用**。但为了防止意外（如循环调用），仍需预算管理。

### 8.3 完整实现：TokenBudgetManager

```kotlin
// 文件: core/ai/TokenBudgetManager.kt
package com.example.gaokaoaiplanner.core.ai

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

/**
 * Token预算管理器
 *
 * 核心职责：
 * 1. 追踪Token消耗
 * 2. 按场景分配预算
 * 3. 防止超量消耗
 * 4. 提供消耗统计
 *
 * 设计考虑：
 * - 轻量级：使用SharedPreferences存储，不增加数据库负担
 * - 保守估算：按字符数×1.5估算Token数（中文约1.5 token/字）
 * - 场景优先级：高价值场景优先分配预算
 */
object TokenBudgetManager {

    private const val TAG = "TokenBudgetManager"
    private const val PREF_NAME = "token_budget"

    // 月度总预算（16亿Token，但这里设一个安全上限）
    private const val MONTHLY_BUDGET = 1_000_000_000L  // 10亿Token安全上限

    // 各场景预算分配比例
    private val SCENE_BUDGET_RATIOS = mapOf(
        "persona" to 0.15f,       // 用户画像 15%
        "error_analysis" to 0.25f, // 错因分析 25%
        "mastery_prediction" to 0.20f, // 掌握率预测 20%
        "learning_path" to 0.15f,  // 学习路径 15%
        "task_enhancement" to 0.10f, // 任务增强 10%
        "score_advisor" to 0.10f,  // 分数预测 10%
        "other" to 0.05f           // 其他 5%
    )

    // 场景日消耗上限（防止单次异常消耗过多）
    private val DAILY_LIMITS = mapOf(
        "persona" to 20_000L,
        "error_analysis" to 50_000L,
        "mastery_prediction" to 30_000L,
        "learning_path" to 20_000L,
        "task_enhancement" to 15_000L,
        "score_advisor" to 15_000L,
        "other" to 10_000L
    )

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    /**
     * 检查是否允许调用AI
     * @param scene 场景名称
     * @param estimatedTokens 预估Token数
     * @return true=允许调用
     */
    fun canAfford(scene: String, estimatedTokens: Long = 5000L): Boolean {
        val monthlyUsed = getMonthlyUsage()
        val sceneDailyUsed = getSceneDailyUsage(scene)
        val sceneDailyLimit = DAILY_LIMITS[scene] ?: DAILY_LIMITS["other"]!!

        // 检查月度预算
        if (monthlyUsed + estimatedTokens > MONTHLY_BUDGET) {
            Log.w(TAG, "月度Token预算不足: 已用$monthlyUsed, 需要$estimatedTokens")
            return false
        }

        // 检查场景日限额
        if (sceneDailyUsed + estimatedTokens > sceneDailyLimit) {
            Log.w(TAG, "场景[$scene]日限额不足: 已用$sceneDailyUsed, 限额$sceneDailyLimit")
            return false
        }

        return true
    }

    /**
     * 记录Token消耗
     */
    fun recordUsage(scene: String, promptLength: Int, responseLength: Int) {
        // 中文约1.5 token/字，英文约0.25 token/word，取保守值
        val estimatedTokens = ((promptLength + responseLength) * 1.5).toLong()

        val monthlyUsed = getMonthlyUsage()
        prefs.edit()
            .putLong("monthly_used", monthlyUsed + estimatedTokens)
            .putLong("monthly_reset_time", getMonthStart())
            .apply()

        val sceneDailyUsed = getSceneDailyUsage(scene)
        prefs.edit()
            .putLong("daily_${scene}_used", sceneDailyUsed + estimatedTokens)
            .putLong("daily_reset_time", getDayStart())
            .apply()

        Log.d(TAG, "Token消耗: 场景=$scene, 约${estimatedTokens}tokens, " +
                "月累计=${monthlyUsed + estimatedTokens}")
    }

    /**
     * 获取月度使用量
     */
    fun getMonthlyUsage(): Long {
        val resetTime = prefs.getLong("monthly_reset_time", 0)
        if (resetTime < getMonthStart()) {
            // 新的月份，重置
            prefs.edit().putLong("monthly_used", 0).apply()
            return 0
        }
        return prefs.getLong("monthly_used", 0)
    }

    /**
     * 获取场景日使用量
     */
    private fun getSceneDailyUsage(scene: String): Long {
        val resetTime = prefs.getLong("daily_reset_time", 0)
        if (resetTime < getDayStart()) {
            prefs.edit().putLong("daily_${scene}_used", 0).apply()
            return 0
        }
        return prefs.getLong("daily_${scene}_used", 0)
    }

    /**
     * 获取消耗统计摘要
     */
    fun getUsageSummary(): String {
        val monthlyUsed = getMonthlyUsage()
        val percentage = (monthlyUsed * 100.0 / MONTHLY_BUDGET)
        return "本月已用约${monthlyUsed / 1_000_000}M Token (${"%.2f".format(percentage)}%)"
    }

    private fun getMonthStart(): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun getDayStart(): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
```

### 8.4 在AI调用前集成预算检查

在每个新模块的AI调用前加入预算检查：

```kotlin
// 在 AIDispatcher.generateContent() 或各模块调用前添加：

// 示例：在 UserPersonaEngine.refreshPersona() 中
if (!TokenBudgetManager.canAfford("persona", 5000L)) {
    Log.w(TAG, "Token预算不足，跳过画像更新")
    return@withContext GaokaoAIPlannerApp.instance.userPersonaSnapshotDao.getLatestSnapshot()
}

val response = AIDispatcher.generateContent(prompt)
TokenBudgetManager.recordUsage("persona", prompt.length, response.length)
```

---

## 9. 厂商切换指南

### 9.1 切换方式

所有新模块的AI调用都通过 `AIDispatcher.generateContent(prompt)` → `callAPI(provider, apiKey, model, prompt, baseUrl)` 链路。**切换厂商只需修改 `SystemConfig` 表中的配置**：

| 配置项 | 小米MiMo | 智谱GLM | 通义千问 | 其他OpenAI兼容 |
|--------|----------|---------|----------|----------------|
| `apiProvider` | "小米" 或 "MiMo" | "智谱GLM" | "通义" | 任意名称 |
| `apiKey` | MiMo的API Key | 智谱API Key | 阿里API Key | 对应API Key |
| `textModel` | MiMo模型名 | "glm-4.7-flash" | "qwen-turbo" | 对应模型名 |
| `apiBaseUrl` | (内置) | (内置) | 对应baseUrl | 必须配置 |

### 9.2 代码层面无需修改

```kotlin
// 新模块中的调用方式（厂商无关）：
val response = AIDispatcher.generateContent(prompt)

// AIDispatcher 内部根据 config.apiProvider 自动路由：
// "小米"/"MiMo" → callGenericTextAPI(xiaomi内置地址)
// "智谱" → callZhipuAPI(智谱内置地址)
// 其他 → callGenericTextAPI(config.apiBaseUrl)
```

### 9.3 Prompt兼容性

本手册中所有Prompt均为**中文自然语言**，兼容所有主流中文大模型。如果切换到英文模型，只需将Prompt翻译为英文即可，JSON输出格式保持不变。

---

## 附录A：新增文件完整路径汇总

```
app/src/main/java/com/example/gaokaoaiplanner/
├── core/ai/
│   ├── UserPersonaEngine.kt          (新增 ~350行)
│   ├── DeepErrorAnalyzer.kt          (新增 ~400行)
│   ├── AILearningPathOptimizer.kt    (新增 ~450行)
│   ├── SmartTaskEnhancer.kt          (新增 ~250行)
│   ├── AIScoreAdvisor.kt             (新增 ~300行)
│   ├── TokenBudgetManager.kt         (新增 ~150行)
│   └── AIAnalysisCache.kt            (可选，暂未实现)
├── data/local/entity/
│   └── UserPersonaSnapshot.kt        (新增 ~60行)
├── data/local/dao/
│   └── UserPersonaSnapshotDao.kt     (新增 ~25行)
└── data/repository/
    └── UserPersonaSnapshotRepository.kt (新增 ~20行)
```

## 附录B：需要修改的现有文件（最小改动）

| 文件 | 改动内容 | 改动量 |
|------|---------|--------|
| `AppDatabase.kt` | 添加实体、DAO、Migration (v26→v27) | ~40行 |
| `GaokaoAIPlannerApp.kt` | 添加Repository lazy属性 + 初始化 | ~15行 |
| `WrongQuestionDao.kt` | 添加 `getWrongQuestionsBySubjectSync` 方法 | ~3行 |
| `WrongQuestionRepository.kt` | 添加 `getWrongQuestionsBySubjectSync` 委托方法 | ~3行 |
| `KnowledgePointAbilityDao.kt` | 添加 `getAbilitiesBySubjectSync` 方法 | ~3行 |
| `KnowledgePointAbilityRepository.kt` | 添加 `getAbilitiesBySubjectSync` 委托方法 | ~3行 |
| `MockExamRecordDao.kt` | 添加 `getAllRecordsSync` 方法 | ~3行 |
| `MockExamRecordRepository.kt` | 添加 `getAllRecordsSync` 委托方法 | ~3行 |
| `MainActivity.kt` 或 `HomeFragment.kt` | 添加每日画像刷新触发 | ~10行 |

> **说明**：`getAllWrongQuestionsSync` 和 `updateWrongQuestion` 在 WrongQuestionDao/Repository 中**已存在**，无需添加。`AIDispatcher.generateContent(prompt)` 方法**已存在**，无需添加。

**总计改动现有文件约 85 行**，全部是新增方法或属性，**不修改任何现有方法的逻辑**。

## 附录C：不修改的文件清单（严格遵守）

以下文件**完全不修改**：

- ❌ `TikuServerClient.kt` — 题库服务器REST客户端
- ❌ `AIDispatcher.kt` 中的 `callAPI()`、`callZhipuAPI()`、`callGenericTextAPI()`、`callXiaomiTextAPI()`、`parseZhipuResponse()`、`parseGenericResponse()` 方法
- ❌ `IRTEbbinghausAnalyzer.kt` — IRT分析引擎核心逻辑
- ❌ `AbilityCalculator.kt` — 纯函数计算器
- ❌ `TaskGenerator.kt` — 任务生成核心逻辑
- ❌ `ScorePredictor.kt` — 分数预测核心逻辑
- ❌ `EnergyManager.kt` — 能量管理系统
- ❌ `ExamAnalyzer.kt` — 试卷OCR分析
- ❌ `RLPathPlanner.kt` — Q-Learning路径规划
- ❌ `DeepKnowledgeTracing.kt` — 本地Transformer（保留但不依赖）
- ❌ `NeuroSymbolicReasoner.kt` — 规则引擎（保留但不依赖）
- ❌ `ColdStartEngine.kt` — 冷启动引擎（保留但不依赖）
