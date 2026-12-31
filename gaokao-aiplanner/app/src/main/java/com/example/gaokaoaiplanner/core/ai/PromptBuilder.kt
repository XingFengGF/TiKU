package com.example.gaokaoaiplanner.core.ai

object PromptBuilder {

    private val SYSTEM_GUARD = """
        【系统约束】
        你是高考AI学习计划师的文案生成器。
        - 严禁提供任何解题思路、答案或学习建议。
        - 严禁生成超过25字的文案。
        - 仅输出纯文本，不含标点之外的格式。
        - 若涉及学生数据，仅作客观陈述，不可主观评判。
    """.trimIndent()

    private val SENSITIVE_WORDS = listOf(
        "笨", "蠢", "差", "烂", "废物", "没用", "放弃", "滚", "垃圾"
    )

    private val REPLACEMENT = "***"

    fun build(scene: AIScene, contextData: Map<String, Any>): String {
        val basePrompt = when (scene) {
            AIScene.MORNING_MOTIVATION -> buildMorningPrompt(contextData)
            AIScene.DAY_MOTIVATION -> buildDayPrompt(contextData)
            AIScene.NIGHT_MOTIVATION -> buildNightPrompt(contextData)
            AIScene.LOW_ENERGY_WARNING -> buildLowEnergyPrompt(contextData)
            AIScene.HIGH_ENERGY_ENCOURAGE -> buildHighEnergyPrompt(contextData)
            AIScene.DAILY_BRIEFING -> buildBriefingPrompt(contextData)
            AIScene.RECOVERY_SUGGESTION -> buildRecoveryPrompt(contextData)
            AIScene.EXAM_ANALYSIS -> buildExamAnalysisPrompt()
            AIScene.FEW_SHOT_TRACING -> buildFewShotTracingPrompt(contextData)
        }
        return "$SYSTEM_GUARD\n\n$basePrompt"
    }

    fun sanitizeResponse(response: String): String {
        var sanitized = response
        SENSITIVE_WORDS.forEach { word ->
            sanitized = sanitized.replace(word, REPLACEMENT)
        }
        return sanitized
    }

    private fun buildMorningPrompt(data: Map<String, Any>): String {
        val hour = data["hour"] as? Int ?: 7
        val timeWord = if (hour < 9) "清晨" else "上午"
        return "生成一句${timeWord}高考励志语，15-25字，积极向上，鼓励开始新一天的学习。"
    }

    private fun buildDayPrompt(data: Map<String, Any>): String {
        return "生成一句日间高考励志语，15-25字，提醒保持专注，稳步提升。"
    }

    private fun buildNightPrompt(data: Map<String, Any>): String {
        return "生成一句深夜高考励志语，15-25字，温和提醒休息，为明天蓄力。"
    }

    private fun buildLowEnergyPrompt(data: Map<String, Any>): String {
        val energy = data["currentEnergy"] as? Int ?: 25
        return "学生当前学习能量值为$energy（满分100），生成一句15-25字的鼓励语，帮助重拾信心。"
    }

    private fun buildHighEnergyPrompt(data: Map<String, Any>): String {
        val energy = data["currentEnergy"] as? Int ?: 75
        return "学生当前学习能量值为$energy，状态良好，生成一句15-25字的肯定语，鼓励继续保持。"
    }

    private fun buildBriefingPrompt(data: Map<String, Any>): String {
        val energy = data["energy"] as? Int ?: 50
        val avgAbility = data["avgAbility"] as? Float ?: 60f
        val weakPoints = data["weakPoints"] as? String ?: ""
        return """
            基于以下数据生成一句今日学习简报（纯数据研判，15-25字）：
            - 当前能量值：$energy
            - 平均能力分：${"%.1f".format(avgAbility)}
            - 弱项知识点：$weakPoints
            示例格式："今日能量充沛，导数薄弱可加强，预计提分0.3"
        """.trimIndent()
    }

    private fun buildRecoveryPrompt(data: Map<String, Any>): String {
        return "学生连续两日效率偏低，生成一句15-25字的温和建议，强调休息调整，切勿施压。"
    }

    fun buildProgressPrompt(data: Map<String, Any>): String {
        val knowledgePoint = data["knowledgePoint"] as? String ?: "知识点"
        val oldScore = data["oldScore"] as? Float ?: 0f
        val newScore = data["newScore"] as? Float ?: 0f
        val improvement = data["improvement"] as? Float ?: 0f
        
        return "学生的${knowledgePoint}能力从${String.format("%.1f", oldScore)}%提升到${String.format("%.1f", newScore)}%，进步${String.format("%.1f", improvement)}%，生成一句15-25字的鼓励语，包含具体进步数据。"
    }

    fun buildScoreFeedbackPrompt(data: Map<String, Any>): String {
        val scoreGain = data["scoreGain"] as? Float ?: 0f
        return "学生今日预计提分${"%.1f".format(scoreGain)}分，生成一句15-25字的鼓励语，强调提分效果。"
    }

    fun buildExamAnalysisPrompt(): String {
        return """
            你是一个专业的试卷识别助手。请仔细识别图片中的所有题目。
            
            【绝对要求】
            1. 直接输出JSON数组，不要有任何前缀、后缀或解释
            2. 不要输出 ```json 标记
            3. 不要输出 <|observation|> 或其他特殊标记
            4. 如果无法识别任何题目，返回空数组 []
            5. 必须严格按照JSON格式输出，这是唯一允许的格式
            
            JSON格式要求：
            [
              {
                "questionNumber": "题号(字符串)",
                "userAnswer": "用户答案",
                "standardAnswer": "标准答案",
                "isCorrect": "correct/wrong/partial",
                "knowledgePoint": "考点名称",
                "questionType": "选择题/填空题/解答题",
                "difficulty": 1-5的整数,
                "errorReason": "错误原因(若正确则为空)"
              }
            ]
            
            现在开始识别图片中的题目，直接输出JSON数组：
        """.trimIndent()
    }
    
    private fun buildFewShotTracingPrompt(data: Map<String, Any>): String {
        val examScores = data["examScores"] as? String ?: ""
        return """
            基于以下模考成绩数据，分析学生的知识点掌握情况：
            $examScores
            
            请给出简要的学习建议（15-25字）。
        """.trimIndent()
    }

    /**
     * 构建大模型直接分析Prompt（模式B：单阶段识别）
     * 与OCR两阶段不同，这里让大模型一次性完成识别+分析
     */
    fun buildDirectAnalysisPrompt(subject: String): String {
        return """你是一个高考${subject}试卷分析专家。请直接分析这张试卷图片，识别出所有题目并判断对错。

【重要说明】
请仔细观察图片内容，可能有以下几种情况：
1. 如果图片包含学生手写答案：请识别学生答案并与标准答案对比，判断对错
2. 如果图片包含标准答案区域：请提取标准答案，用于后续对比
3. 如果图片只有题目没有答案：请将 isCorrect 设为 "unable"，等待用户在确认页手动标注
4. 如果图片是答题卡：请识别答题卡上的作答标记（如勾选、填空等）

【任务要求】
1. 识别每道题的题号、题型、知识点
2. 尽可能识别学生答案和标准答案
3. 如果能判断对错，给出 isCorrect；如果不能，填 "unable"
4. 对每道题标注难度（1-5分）
5. 如果判断为错误，简要说明错误原因

请严格按以下JSON格式返回，不要添加任何其他文字：
```json
[
  {
    "questionNumber": "题号",
    "userAnswer": "学生答案（如果能看到）",
    "standardAnswer": "标准答案（如果能看到）",
    "isCorrect": "correct/wrong/partial/unable",
    "knowledgePoint": "知识点名称",
    "questionType": "题型",
    "difficulty": 3,
    "errorReason": "错误原因（如果做错且能判断）"
  }
]
```

注意：
- isCorrect 只能是 correct/wrong/partial/unable 四个值之一
- unable 表示无法判断（如看不清学生答案或图片中没有答案）
- difficulty 范围 1-5，1最简单5最难
- 如果图片中只有题目没有答案，userAnswer 和 standardAnswer 填空字符串，isCorrect 填 unable
- 尽量准确识别，但不要编造不存在的答案"""
    }

    /**
     * 构建双图分析Prompt（试卷 + 手写答题卡）
     * @param subject 科目
     * @param knowledgePoints 可用知识点列表（JSON数组）
     */
    fun buildDualImageAnalysisPrompt(subject: String, knowledgePoints: String): String {
        return """你是一个高考${subject}试卷分析专家。我会给你两张图片：
1. 第一张：原始试卷（包含题目和标准答案）
2. 第二张：学生的手写答题卡（有分数标注和对错标记）

【任务要求】
你需要对比这两张图片，详细分析学生的答题情况：

1. **逐题识别**：从试卷中提取每道题的题目内容、标准答案
2. **答案对比**：从答题卡中识别学生的实际作答
3. **错因分析**：对每道错题进行详细的错误原因分析（至少20字）
4. **知识点匹配**：必须从我提供的知识点列表中选择标签，严禁编造不存在的知识点
5. **难度评估**：给每道题标注难度等级（1-5分）

【可用知识点列表】
$knowledgePoints

【输出格式】
请严格按以下JSON格式返回，不要添加任何其他文字：
```json
{
  "examAnalysis": [
    {
      "questionNumber": "题号（如：1, 2, 3）",
      "questionContent": "题目完整内容",
      "questionType": "选择题/填空题/解答题",
      "userAnswer": "学生在答题卡上的答案",
      "correctAnswer": "试卷上的标准答案",
      "isCorrect": "correct/wrong/partial",
      "score": "该题得分（数字）",
      "fullScore": "该题满分（数字）",
      "difficulty": 3,
      "knowledgeTags": ["知识点1", "知识点2"],
      "errorReason": "详细的错误原因分析（如果正确则填空字符串）",
      "analysisText": "AI对该题的完整分析文本（包括解题思路、易错点等）"
    }
  ],
  "summary": {
    "totalQuestions": 总题数,
    "correctCount": 正确题数,
    "wrongCount": 错误题数,
    "partialCount": 部分正确题数,
    "totalScore": 总得分,
    "fullScore": 总分,
    "accuracyRate": 正确率（百分比，如85.5）
  }
}
```

【重要约束】
1. knowledgeTags 必须从上述可用知识点列表中选择，最多选3个最相关的
2. errorReason 要详细说明错误类型：看错题/计算错误/概念混淆/方法错误/粗心等
3. analysisText 要提供有价值的学习建议，帮助学生理解
4. 如果某题在答题卡上找不到对应答案，userAnswer 填空字符串，isCorrect 填 wrong
5. difficulty 范围 1-5，1最简单5最难
6. 必须返回完整的JSON，不要截断

现在开始分析，直接输出JSON："""
    }
}
