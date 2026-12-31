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

                // Token预算检查
                if (!TokenBudgetManager.canAfford("task_enhancement", 3000L)) {
                    Log.w(TAG, "Token预算不足，跳过任务增强")
                    // 降级：返回原始任务
                    return@withContext tasks.map { EnhancedTask(it, 5, "", "", 30, 3) }
                }

                val response = AIDispatcher.generateContent(prompt)

                // Token消耗记录
                TokenBudgetManager.recordUsage("task_enhancement", prompt.length, response.length)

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

                // Token预算检查
                if (!TokenBudgetManager.canAfford("task_enhancement", 1500L)) {
                    return@withContext "今日有${tasks.size}个学习任务，加油！"
                }

                val response = AIDispatcher.generateContent(prompt)

                // Token消耗记录
                TokenBudgetManager.recordUsage("task_enhancement", prompt.length, response.length)

                response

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
