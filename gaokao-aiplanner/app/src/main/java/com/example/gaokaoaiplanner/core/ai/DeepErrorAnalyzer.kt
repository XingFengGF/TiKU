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
                // Token预算检查
                if (!TokenBudgetManager.canAfford("error_analysis", 2000L)) {
                    Log.w(TAG, "Token预算不足，跳过单题分析")
                    return@withContext null
                }

                // 获取用户画像作为上下文
                val personaSummary = UserPersonaEngine.getPersonaSummary()

                val prompt = buildSingleAnalysisPrompt(wrongQuestion, personaSummary)
                val response = AIDispatcher.generateContent(prompt)

                // Token消耗记录
                TokenBudgetManager.recordUsage("error_analysis", prompt.length, response.length)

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

            // Token预算检查
            if (!TokenBudgetManager.canAfford("error_analysis", 5000L)) {
                Log.w(TAG, "Token预算不足，跳过批量分析")
                return@withContext BatchAnalysisResult(emptyList(), emptyList(), "Token预算不足", emptyList())
            }

            val prompt = buildBatchAnalysisPrompt(questionsToAnalyze, personaSummary)
            val response = AIDispatcher.generateContent(prompt)

            // Token消耗记录
            TokenBudgetManager.recordUsage("error_analysis", prompt.length, response.length)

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

            // Token预算检查
            if (!TokenBudgetManager.canAfford("error_analysis", 3000L)) {
                return@withContext "$subject 科目分析Token预算不足，请稍后重试"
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

            val response = AIDispatcher.generateContent(prompt)

            // Token消耗记录
            TokenBudgetManager.recordUsage("error_analysis", prompt.length, response.length)

            response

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
