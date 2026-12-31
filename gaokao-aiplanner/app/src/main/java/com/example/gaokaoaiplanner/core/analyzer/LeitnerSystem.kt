package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import java.util.concurrent.TimeUnit

/**
 * 动态认知图谱 - Leitner间隔重复系统
 * 预测遗忘并安排复习，基于记忆曲线优化复习时间
 * 
 * 核心功能：
 * 1. 记忆盒管理：管理不同级别的记忆盒
 * 2. 知识点分配：根据答题结果分配知识点到不同记忆盒
 * 3. 复习计划生成：生成个性化的复习计划
 * 4. 遗忘预测：预测知识点的遗忘时间
 * 5. 复习效果评估：评估复习效果并调整记忆盒级别
 * 
 * 设计考虑：
 * - 高效：基于间隔重复算法优化复习时间
 * - 准确：预测遗忘时间，提高复习效率
 * - 实用：适用于不同学科和难度水平
 */
object LeitnerSystem {

    // 记忆盒级别配置
    private const val MAX_BOX_LEVEL = 5    // 最大记忆盒级别
    private const val MIN_BOX_LEVEL = 1    // 最小记忆盒级别

    // 复习间隔配置（天）
    private val REVIEW_INTERVALS = mapOf(
        1 to 1L,    // 第1盒：1天后复习
        2 to 3L,    // 第2盒：3天后复习
        3 to 7L,    // 第3盒：7天后复习
        4 to 14L,   // 第4盒：14天后复习
        5 to 30L    // 第5盒：30天后复习
    )

    // 记忆强度阈值
    private const val MASTERY_THRESHOLD = 0.8f  // 掌握阈值
    private const val WEAKNESS_THRESHOLD = 0.3f  // 薄弱阈值

    /**
     * 记忆盒数据类
     */
    data class MemoryBox(
        val level: Int,              // 记忆盒级别
        val knowledgePointIds: List<Long>,  // 知识点ID列表
        val reviewInterval: Long      // 复习间隔（天）
    )

    /**
     * 复习计划项
     */
    data class ReviewPlanItem(
        val knowledgePointId: Long,  // 知识点ID
        val scheduledTime: Long,     // 计划复习时间
        val priority: Int,           // 优先级（1-5，5最高）
        val currentBox: Int,         // 当前记忆盒级别
        val masteryProbability: Float // 当前掌握概率
    )

    /**
     * 复习结果
     */
    data class ReviewResult(
        val knowledgePointId: Long,  // 知识点ID
        val isCorrect: Boolean,      // 是否答对
        val oldBoxLevel: Int,        // 旧记忆盒级别
        val newBoxLevel: Int,        // 新记忆盒级别
        val nextReviewTime: Long,     // 下次复习时间
        val masteryChange: Float      // 掌握概率变化
    )

    /**
     * 初始化知识点的记忆盒级别
     */
    fun initializeBoxLevel(ability: KnowledgePointAbility): Int {
        return when {
            ability.masteryProbability >= MASTERY_THRESHOLD -> MAX_BOX_LEVEL
            ability.masteryProbability >= WEAKNESS_THRESHOLD -> 3
            else -> MIN_BOX_LEVEL
        }
    }

    /**
     * 计算下次复习时间
     */
    fun calculateNextReviewTime(boxLevel: Int, currentTime: Long = System.currentTimeMillis()): Long {
        val interval = REVIEW_INTERVALS.getOrDefault(boxLevel, 1L)
        return currentTime + TimeUnit.DAYS.toMillis(interval)
    }

    /**
     * 处理复习结果，更新记忆盒级别
     */
    fun processReviewResult(
        ability: KnowledgePointAbility,
        isCorrect: Boolean,
        currentBoxLevel: Int
    ): ReviewResult {
        val oldBoxLevel = currentBoxLevel
        val newBoxLevel = if (isCorrect) {
            // 答对，提升记忆盒级别
            minOf(currentBoxLevel + 1, MAX_BOX_LEVEL)
        } else {
            // 答错，降低记忆盒级别
            maxOf(currentBoxLevel - 1, MIN_BOX_LEVEL)
        }

        val nextReviewTime = calculateNextReviewTime(newBoxLevel)
        val masteryChange = if (isCorrect) 0.1f else -0.15f

        return ReviewResult(
            knowledgePointId = ability.id,
            isCorrect = isCorrect,
            oldBoxLevel = oldBoxLevel,
            newBoxLevel = newBoxLevel,
            nextReviewTime = nextReviewTime,
            masteryChange = masteryChange
        )
    }

    /**
     * 生成复习计划
     */
    fun generateReviewPlan(abilities: List<KnowledgePointAbility>): List<ReviewPlanItem> {
        val planItems = mutableListOf<ReviewPlanItem>()
        val currentTime = System.currentTimeMillis()

        for (ability in abilities) {
            // 跳过已经掌握的知识点
            if (ability.masteryProbability >= MASTERY_THRESHOLD && ability.boxLevel >= MAX_BOX_LEVEL) {
                continue
            }

            // 计算优先级
            val priority = calculatePriority(ability, currentTime)

            // 计算下次复习时间
            val nextReviewTime = calculateNextReviewTime(ability.boxLevel, ability.lastReviewTime)

            planItems.add(
                ReviewPlanItem(
                    knowledgePointId = ability.id,
                    scheduledTime = nextReviewTime,
                    priority = priority,
                    currentBox = ability.boxLevel,
                    masteryProbability = ability.masteryProbability
                )
            )
        }

        // 按优先级和计划时间排序
        return planItems.sortedWith(compareBy(
            { it.priority },
            { it.scheduledTime }
        )).reversed()
    }

    /**
     * 计算复习优先级
     */
    private fun calculatePriority(ability: KnowledgePointAbility, currentTime: Long): Int {
        val timeSinceReview = currentTime - ability.lastReviewTime
        val daysSinceReview = TimeUnit.MILLISECONDS.toDays(timeSinceReview)
        val boxLevel = ability.boxLevel
        val mastery = ability.masteryProbability

        // 基础优先级
        var priority = 3

        // 超时未复习，提高优先级
        val expectedInterval = REVIEW_INTERVALS.getOrDefault(boxLevel, 1L)
        if (daysSinceReview > expectedInterval) {
            priority += 2
        } else if (daysSinceReview >= expectedInterval * 0.8) {
            priority += 1
        }

        // 掌握度低，提高优先级
        if (mastery < WEAKNESS_THRESHOLD) {
            priority += 2
        } else if (mastery < 0.6f) {
            priority += 1
        }

        // 考频高，提高优先级
        if (ability.examFrequency >= 3) {
            priority += 1
        }

        return priority.coerceIn(1, 5)
    }

    /**
     * 预测遗忘时间
     */
    fun predictForgettingTime(ability: KnowledgePointAbility): Long {
        val mastery = ability.masteryProbability
        val memoryStrength = ability.memoryStrength
        val boxLevel = ability.boxLevel

        // 基于记忆强度和掌握度预测遗忘时间
        val baseForgettingTime = TimeUnit.DAYS.toMillis(REVIEW_INTERVALS.getOrDefault(boxLevel, 1L))
        val masteryFactor = 1.0f + (mastery - 0.5f) * 2.0f
        val strengthFactor = 1.0f + (memoryStrength - 1.0f) * 0.1f

        val forgettingTime = baseForgettingTime * masteryFactor * strengthFactor
        return ability.lastReviewTime + forgettingTime.toLong()
    }

    /**
     * 评估复习效果
     */
    fun evaluateReviewEffectiveness(reviewResults: List<ReviewResult>): Float {
        if (reviewResults.isEmpty()) return 0.0f

        val correctCount = reviewResults.count { it.isCorrect }
        val totalCount = reviewResults.size
        val accuracy = correctCount.toFloat() / totalCount

        // 计算平均记忆盒级别变化
        val levelChange = reviewResults.sumOf { it.newBoxLevel - it.oldBoxLevel }
        val averageLevelChange = levelChange.toFloat() / totalCount

        // 综合评估效果
        return (accuracy * 0.7f + (averageLevelChange + 1) * 0.15f).coerceIn(0.0f, 1.0f)
    }

    /**
     * 按记忆盒分组知识点
     */
    fun groupByBox(abilities: List<KnowledgePointAbility>): List<MemoryBox> {
        val grouped = abilities.groupBy { it.boxLevel }
        return grouped.map { (level, items) ->
            MemoryBox(
                level = level,
                knowledgePointIds = items.map { it.id },
                reviewInterval = REVIEW_INTERVALS.getOrDefault(level, 1L)
            )
        }.sortedBy { it.level }
    }

    /**
     * 获取需要立即复习的知识点
     */
    fun getImmediateReviewItems(abilities: List<KnowledgePointAbility>): List<ReviewPlanItem> {
        val currentTime = System.currentTimeMillis()
        val plan = generateReviewPlan(abilities)
        
        // 筛选当前需要复习的项目
        return plan.filter { it.scheduledTime <= currentTime }
    }

    /**
     * 获取未来7天的复习计划
     */
    fun getWeeklyReviewPlan(abilities: List<KnowledgePointAbility>): List<ReviewPlanItem> {
        val currentTime = System.currentTimeMillis()
        val oneWeekLater = currentTime + TimeUnit.DAYS.toMillis(7)
        val plan = generateReviewPlan(abilities)
        
        // 筛选未来7天内需要复习的项目
        return plan.filter { it.scheduledTime <= oneWeekLater }
    }

    /**
     * 优化复习计划
     */
    fun optimizeReviewPlan(plan: List<ReviewPlanItem>, dailyLimit: Int = 10): List<ReviewPlanItem> {
        // 按优先级排序，取前dailyLimit个
        return plan.sortedByDescending { it.priority }
            .take(dailyLimit)
            .sortedBy { it.scheduledTime }
    }

    /**
     * 计算记忆盒级别分布
     */
    fun calculateBoxDistribution(abilities: List<KnowledgePointAbility>): Map<Int, Int> {
        return abilities.groupingBy { it.boxLevel }.eachCount()
    }

    /**
     * 计算平均记忆强度
     */
    fun calculateAverageMemoryStrength(abilities: List<KnowledgePointAbility>): Float {
        if (abilities.isEmpty()) return 0.0f
        return abilities.map { it.memoryStrength }.average().toFloat()
    }

    /**
     * 计算复习效率
     */
    fun calculateReviewEfficiency(abilities: List<KnowledgePointAbility>): Float {
        if (abilities.isEmpty()) return 0.0f

        // 计算掌握度高于阈值的知识点比例
        val masteredCount = abilities.count { it.masteryProbability >= MASTERY_THRESHOLD }
        val masteryRate = masteredCount.toFloat() / abilities.size

        // 计算记忆盒级别分布
        val boxDistribution = calculateBoxDistribution(abilities)
        val highLevelBoxCount = boxDistribution.getOrDefault(4, 0) + boxDistribution.getOrDefault(5, 0)
        val highLevelRate = highLevelBoxCount.toFloat() / abilities.size

        // 综合效率
        return (masteryRate * 0.6f + highLevelRate * 0.4f).coerceIn(0.0f, 1.0f)
    }
}