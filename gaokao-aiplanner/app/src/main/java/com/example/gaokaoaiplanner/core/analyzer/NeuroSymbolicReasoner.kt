package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility

/**
 * 神经符号学习引擎
 * 将教育规则符号化，提供可解释的推荐理由
 * 
 * 核心功能：
 * 1. 规则库管理：管理教育领域的符号化规则
 * 2. 推理引擎：基于规则进行逻辑推理
 * 3. 解释生成：为推荐结果提供可解释的理由
 * 4. 规则学习：从数据中学习新的规则
 * 
 * 设计考虑：
 * - 可解释性：所有推荐都有明确的规则依据
 * - 灵活性：支持动态添加和修改规则
 * - 效率：推理过程高效，适合移动设备
 */
object NeuroSymbolicReasoner {

    // 规则类型
    enum class RuleType {
        MASTERY_RULE,         // 掌握度规则
        DIFFICULTY_RULE,       // 难度规则
        FREQUENCY_RULE,        // 考频规则
        DEPENDENCY_RULE,       // 依赖规则
        FORGETTING_RULE,       // 遗忘规则
        LEARNING_RATE_RULE,    // 学习率规则
        ADAPTIVE_RULE          // 自适应规则
    }

    /**
     * 规则数据类
     */
    data class Rule(
        val id: String,            // 规则ID
        val type: RuleType,        // 规则类型
        val condition: (KnowledgePointAbility, Map<String, Any>) -> Boolean,  // 规则条件
        val action: (KnowledgePointAbility, Map<String, Any>) -> String,      // 规则动作
        val priority: Int          // 规则优先级
    )

    /**
     * 推理结果
     */
    data class ReasoningResult(
        val knowledgePointId: Long,  // 知识点ID
        val recommendation: String,  // 推荐动作
        val reasons: List<String>,   // 推荐理由
        val confidence: Float        // 推荐置信度
    )

    // 规则库
    private val rules = mutableListOf<Rule>()

    init {
        // 初始化规则库
        initializeRules()
    }

    /**
     * 初始化规则库
     */
    private fun initializeRules() {
        // 掌握度规则
        rules.add(Rule(
            id = "mastery_low",
            type = RuleType.MASTERY_RULE,
            condition = { ability, _ -> ability.masteryProbability < 0.3f },
            action = { _, _ -> "重点学习" },
            priority = 10
        ))

        rules.add(Rule(
            id = "mastery_medium",
            type = RuleType.MASTERY_RULE,
            condition = { ability, _ -> ability.masteryProbability in 0.3f..0.7f },
            action = { _, _ -> "加强练习" },
            priority = 8
        ))

        rules.add(Rule(
            id = "mastery_high",
            type = RuleType.MASTERY_RULE,
            condition = { ability, _ -> ability.masteryProbability > 0.7f },
            action = { _, _ -> "保持复习" },
            priority = 5
        ))

        // 考频规则
        rules.add(Rule(
            id = "high_frequency",
            type = RuleType.FREQUENCY_RULE,
            condition = { ability, _ -> ability.examFrequency >= 3 },
            action = { _, _ -> "重点关注高频考点" },
            priority = 9
        ))

        // 遗忘规则
        rules.add(Rule(
            id = "need_review",
            type = RuleType.FORGETTING_RULE,
            condition = { ability, context ->
                val now = System.currentTimeMillis()
                val daysSinceReview = (now - ability.lastReviewTime) / (24 * 60 * 60 * 1000)
                daysSinceReview > 7 && ability.masteryProbability < 0.8f
            },
            action = { _, _ -> "需要复习" },
            priority = 7
        ))

        // 连续错误规则
        rules.add(Rule(
            id = "continuous_errors",
            type = RuleType.MASTERY_RULE,
            condition = { ability, context ->
                val recentErrors = context["recentErrors"] as? Int ?: 0
                recentErrors >= 3
            },
            action = { _, _ -> "可能存在概念理解问题" },
            priority = 11
        ))

        // 依赖规则
        rules.add(Rule(
            id = "prerequisite_weak",
            type = RuleType.DEPENDENCY_RULE,
            condition = { ability, context ->
                val prerequisiteStrength = context["prerequisiteStrength"] as? Float ?: 1.0f
                prerequisiteStrength < 0.5f
            },
            action = { _, _ -> "建议先巩固前置知识" },
            priority = 8
        ))

        // 学习率规则
        rules.add(Rule(
            id = "slow_learning",
            type = RuleType.LEARNING_RATE_RULE,
            condition = { ability, context ->
                val learningRate = context["learningRate"] as? Float ?: 0.3f
                learningRate < 0.1f
            },
            action = { _, _ -> "学习进度较慢，建议调整学习方法" },
            priority = 6
        ))
    }

    /**
     * 添加自定义规则
     */
    fun addRule(rule: Rule) {
        rules.add(rule)
        // 按优先级排序
        rules.sortByDescending { it.priority }
    }

    /**
     * 移除规则
     */
    fun removeRule(ruleId: String) {
        rules.removeIf { it.id == ruleId }
    }

    /**
     * 清空规则库
     */
    fun clearRules() {
        rules.clear()
    }

    /**
     * 推理：基于规则生成推荐
     */
    fun reason(ability: KnowledgePointAbility, context: Map<String, Any> = emptyMap()): ReasoningResult {
        val triggeredRules = mutableListOf<Rule>()
        val reasons = mutableListOf<String>()

        // 触发满足条件的规则
        for (rule in rules) {
            if (rule.condition(ability, context)) {
                triggeredRules.add(rule)
                reasons.add(rule.action(ability, context))
            }
        }

        // 生成推荐
        val recommendation = generateRecommendation(triggeredRules, ability)
        
        // 计算置信度
        val confidence = calculateConfidence(triggeredRules, ability)

        return ReasoningResult(
            knowledgePointId = ability.id,
            recommendation = recommendation,
            reasons = reasons,
            confidence = confidence
        )
    }

    /**
     * 生成推荐
     */
    private fun generateRecommendation(triggeredRules: List<Rule>, ability: KnowledgePointAbility): String {
        if (triggeredRules.isEmpty()) {
            return "继续保持当前学习节奏"
        }

        // 按规则优先级排序
        val sortedRules = triggeredRules.sortedByDescending { it.priority }
        
        // 基于最高优先级的规则生成推荐
        val topRule = sortedRules[0]
        return when (topRule.type) {
            RuleType.MASTERY_RULE -> {
                when {
                    ability.masteryProbability < 0.3f -> "建议重点学习此知识点，加强基础概念理解"
                    ability.masteryProbability in 0.3f..0.7f -> "建议加强练习，巩固知识点"
                    else -> "建议定期复习，保持记忆"
                }
            }
            RuleType.FREQUENCY_RULE -> "此知识点为高频考点，建议重点掌握"
            RuleType.FORGETTING_RULE -> "此知识点需要及时复习，防止遗忘"
            RuleType.DEPENDENCY_RULE -> "建议先巩固相关前置知识点"
            RuleType.LEARNING_RATE_RULE -> "学习进度较慢，建议调整学习方法或寻求帮助"
            else -> topRule.action(ability, emptyMap())
        }
    }

    /**
     * 计算置信度
     */
    private fun calculateConfidence(triggeredRules: List<Rule>, ability: KnowledgePointAbility): Float {
        if (triggeredRules.isEmpty()) {
            return 0.5f
        }

        // 基于触发规则的数量和优先级计算置信度
        val totalPriority = triggeredRules.sumOf { it.priority }
        val maxPossiblePriority = rules.sumOf { it.priority }
        
        // 结合掌握概率调整置信度
        val ruleBasedConfidence = totalPriority.toFloat() / maxPossiblePriority.toFloat()
        val masteryBasedConfidence = 0.5f + Math.abs(ability.masteryProbability - 0.5f)
        
        return (ruleBasedConfidence * 0.6f + masteryBasedConfidence * 0.4f).coerceIn(0.0f, 1.0f)
    }

    /**
     * 批量推理
     */
    fun batchReason(abilities: List<KnowledgePointAbility>, context: Map<String, Any> = emptyMap()): List<ReasoningResult> {
        return abilities.map { reason(it, context) }
    }

    /**
     * 生成详细的学习建议
     */
    fun generateDetailedAdvice(ability: KnowledgePointAbility, context: Map<String, Any> = emptyMap()): String {
        val result = reason(ability, context)
        val sb = StringBuilder()

        sb.append("针对知识点 ${ability.knowledgePoint} 的学习建议：\n")
        sb.append("当前掌握程度：${(ability.masteryProbability * 100).toInt()}%\n")
        sb.append("推荐动作：${result.recommendation}\n")
        
        if (result.reasons.isNotEmpty()) {
            sb.append("推荐理由：\n")
            result.reasons.forEachIndexed { index, reason ->
                sb.append("${index + 1}. $reason\n")
            }
        }
        
        // 添加具体的学习策略
        sb.append("学习策略：\n")
        when {
            ability.masteryProbability < 0.3f -> {
                sb.append("- 仔细阅读教材相关章节\n")
                sb.append("- 观看相关知识点的教学视频\n")
                sb.append("- 完成基础练习题\n")
                sb.append("- 寻求老师或同学的帮助\n")
            }
            ability.masteryProbability in 0.3f..0.7f -> {
                sb.append("- 完成中等难度的练习题\n")
                sb.append("- 整理知识点的思维导图\n")
                sb.append("- 尝试讲解给他人听\n")
                sb.append("- 定期复习巩固\n")
            }
            else -> {
                sb.append("- 挑战高难度题目\n")
                sb.append("- 总结解题技巧和方法\n")
                sb.append("- 帮助其他同学学习\n")
                sb.append("- 保持定期复习\n")
            }
        }

        return sb.toString()
    }

    /**
     * 从历史数据中学习规则
     * （简化版，实际应用中可以使用更复杂的机器学习方法）
     */
    fun learnRulesFromData(historyData: List<Pair<KnowledgePointAbility, Boolean>>) {
        // 这里可以实现从历史数据中学习规则的逻辑
        // 例如：分析哪些条件下学生更容易答对或答错
        // 简化实现，仅作示例
        println("从 ${historyData.size} 条历史数据中学习规则")
    }

    /**
     * 获取规则库大小
     */
    fun getRuleCount(): Int {
        return rules.size
    }

    /**
     * 获取所有规则
     */
    fun getAllRules(): List<Rule> {
        return rules.toList()
    }
}