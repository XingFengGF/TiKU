package com.example.gaokaoaiplanner.core.calculator

import com.example.gaokaoaiplanner.core.analyzer.IRTEbbinghausAnalyzer
import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.example.gaokaoaiplanner.data.local.entity.UserDimensionAbility
import java.util.concurrent.TimeUnit

/**
 * 统一计算入口 - 纯函数计算类
 * 所有能力分/能量值计算必须通过此类，不依赖任何 Repository，线程安全。
 */
class AbilityCalculator {

    /**
     * 根据答题正误更新知识点能力分、正确率、衰减因子
     * @param currentScore 当前能力分 (0-100)
     * @param currentCorrectRate 当前正确率 (0.0-1.0)
     * @param currentDecayFactor 当前衰减因子 (0.5-1.5)
     * @param lastUpdateTime 上次更新时间戳
     * @param isCorrect 本次答题是否正确
     * @param errorPenaltyFactor 错误惩罚系数 (实体默认应为1.0f，范围0.5-2.0)
     */
    fun calculateAbilityAfterAnswer(
        currentScore: Int,
        currentCorrectRate: Float,
        currentDecayFactor: Float,
        lastUpdateTime: Long,
        isCorrect: Boolean,
        errorPenaltyFactor: Float = 1.0f
    ): AbilityUpdateResult {
        require(currentScore in KnowledgePointAbility.MIN_SCORE..KnowledgePointAbility.MAX_SCORE) {
            "currentScore must be between ${KnowledgePointAbility.MIN_SCORE} and ${KnowledgePointAbility.MAX_SCORE}"
        }
        require(currentCorrectRate in 0.0f..1.0f) { "currentCorrectRate must be in [0,1]" }
        require(currentDecayFactor in MIN_DECAY_FACTOR..MAX_DECAY_FACTOR) {
            "currentDecayFactor must be in [$MIN_DECAY_FACTOR, $MAX_DECAY_FACTOR]"
        }

        val newCorrectRate = calculateCorrectRateAfterAnswer(
            currentCorrectRate, isCorrect, errorPenaltyFactor
        )

        val newAbilityScore = calculateScoreChange(
            currentScore, newCorrectRate, isCorrect
        )

        val newDecayFactor = if (isCorrect) {
            (currentDecayFactor * DECAY_RATE_PER_CORRECT).coerceIn(MIN_DECAY_FACTOR, MAX_DECAY_FACTOR)
        } else {
            (currentDecayFactor + DECAY_INCREASE_PER_ERROR).coerceIn(MIN_DECAY_FACTOR, MAX_DECAY_FACTOR)
        }

        return AbilityUpdateResult(
            newScore = newAbilityScore,
            newCorrectRate = newCorrectRate,
            newDecayFactor = newDecayFactor,
            newUpdateTime = System.currentTimeMillis()
        )
    }

    private fun calculateCorrectRateAfterAnswer(
        currentCorrectRate: Float,
        isCorrect: Boolean,
        errorPenaltyFactor: Float
    ): Float {
        val clampedPenalty = errorPenaltyFactor.coerceIn(0.5f, 2.0f)
        return if (isCorrect) {
            val learningRate = CORRECT_LEARNING_RATE * clampedPenalty
            (currentCorrectRate + (1.0f - currentCorrectRate) * learningRate)
                .coerceIn(0.0f, 1.0f)
        } else {
            val declineRate = ERROR_DECLINE_RATE * clampedPenalty
            (currentCorrectRate * (1.0f - declineRate))
                .coerceIn(0.0f, 1.0f)
        }
    }

    private fun calculateScoreChange(
        currentScore: Int,
        newCorrectRate: Float,
        isCorrect: Boolean
    ): Int {
        return if (isCorrect) {
            val improvement = (IMPROVEMENT_STEP * (1.0f + newCorrectRate)).toInt().coerceAtLeast(1)
            (currentScore + improvement).coerceAtMost(KnowledgePointAbility.MAX_SCORE)
        } else {
            val decline = (DECLINE_STEP * (1.5f - newCorrectRate)).toInt().coerceAtLeast(1)
            (currentScore - decline).coerceAtLeast(KnowledgePointAbility.MIN_SCORE)
        }
    }

    /**
     * 计算时间衰减（指数衰减，每7天衰减10%）
     * 重要：此方法幂等，多次调用不会重复衰减。返回的 newUpdateTime 应写回数据库。
     * @param currentScore 当前能力分
     * @param lastUpdateTime 上次能力分更新时间戳（毫秒）
     * @return TimeDecayResult，包含衰减后的能力分、新的更新时间戳、完整衰减周期的总天数
     */
    @Deprecated(
        message = "已被 IRTEbbinghausAnalyzer 的遗忘曲线替代，请使用 processAnswerWithIRT()",
        replaceWith = ReplaceWith("processAnswerWithIRT(ability, false)")
    )
    fun calculateTimeDecay(
        currentScore: Int,
        lastUpdateTime: Long
    ): TimeDecayResult {
        val now = System.currentTimeMillis()
        val daysSinceUpdate = TimeUnit.MILLISECONDS.toDays(now - lastUpdateTime)

        if (daysSinceUpdate < DECAY_INTERVAL_DAYS) {
            return TimeDecayResult(
                newScore = currentScore,
                newUpdateTime = lastUpdateTime,
                decayCyclesDays = 0
            )
        }

        val cycles = (daysSinceUpdate / DECAY_INTERVAL_DAYS).toInt()
        val decayFactor = Math.pow(DECAY_RATE_PER_CYCLE.toDouble(), cycles.toDouble()).toFloat()
        val newScore = (currentScore * decayFactor).toInt()
            .coerceIn(KnowledgePointAbility.MIN_SCORE, KnowledgePointAbility.MAX_SCORE)

        val newUpdateTime = lastUpdateTime + cycles * DECAY_INTERVAL_DAYS * TimeUnit.DAYS.toMillis(1)

        return TimeDecayResult(
            newScore = newScore,
            newUpdateTime = newUpdateTime,
            decayCyclesDays = cycles * DECAY_INTERVAL_DAYS
        )
    }

    /**
     * 完成任务后的能量变化
     * @param currentEnergy 当前能量值 (0-100)
     * @param taskCompletionRate 任务完成率 [0.0, 1.0]
     * @return Pair(新能量值, 能量日志对象)
     */
    fun calculateEnergyAfterTaskCompletion(
        currentEnergy: Int,
        taskCompletionRate: Float
    ): Pair<Int, EnergyLog> {
        require(taskCompletionRate in 0.0f..1.0f) { "taskCompletionRate must be in [0,1]" }
        require(currentEnergy in EnergyLog.MIN_ENERGY..EnergyLog.MAX_ENERGY) {
            "currentEnergy must be between ${EnergyLog.MIN_ENERGY} and ${EnergyLog.MAX_ENERGY}"
        }

        val energyChange = (taskCompletionRate * ENERGY_GAIN_RATE).toInt()
        val newEnergy = (currentEnergy + energyChange).coerceAtMost(EnergyLog.MAX_ENERGY)

        val log = EnergyLog(
            energyValue = newEnergy,
            triggerReason = EnergyLog.TriggerReason.TASK_COMPLETED,
            taskCompletionRate = taskCompletionRate
        )
        return Pair(newEnergy, log)
    }

    /**
     * 跳过任务后的能量惩罚
     */
    fun calculateEnergyAfterSkip(currentEnergy: Int): Pair<Int, EnergyLog> {
        require(currentEnergy in EnergyLog.MIN_ENERGY..EnergyLog.MAX_ENERGY)
        val newEnergy = (currentEnergy - SKIP_PENALTY).coerceAtLeast(EnergyLog.MIN_ENERGY)
        val log = EnergyLog(
            energyValue = newEnergy,
            triggerReason = EnergyLog.TriggerReason.TASK_SKIPPED
        )
        return Pair(newEnergy, log)
    }

    /**
     * 每日固定能量衰减
     */
    fun calculateDailyDecayEnergy(currentEnergy: Int): Pair<Int, EnergyLog> {
        require(currentEnergy in EnergyLog.MIN_ENERGY..EnergyLog.MAX_ENERGY)
        val newEnergy = (currentEnergy - EnergyLog.DECAY_AMOUNT).coerceAtLeast(EnergyLog.MIN_ENERGY)
        val log = EnergyLog(
            energyValue = newEnergy,
            triggerReason = EnergyLog.TriggerReason.DAILY_DECAY
        )
        return Pair(newEnergy, log)
    }

    /**
     * 能量恢复（基于当前能量分级恢复不同量）
     * 注意：调用方需自行控制调用频率（例如每天最多调用一次），本方法不防重复。
     */
    fun calculateEnergyRecovery(currentEnergy: Int): Pair<Int, EnergyLog> {
        require(currentEnergy in EnergyLog.MIN_ENERGY..EnergyLog.MAX_ENERGY)
        val recoveryAmount = when {
            currentEnergy < ENERGY_CRITICAL_THRESHOLD -> ENERGY_RECOVERY_CRITICAL
            currentEnergy < ENERGY_LOW_THRESHOLD -> ENERGY_RECOVERY_LOW
            currentEnergy < ENERGY_NORMAL_THRESHOLD -> ENERGY_RECOVERY_NORMAL
            else -> ENERGY_RECOVERY_DEFAULT
        }
        val newEnergy = (currentEnergy + recoveryAmount).coerceAtMost(EnergyLog.MAX_ENERGY)
        val log = EnergyLog(
            energyValue = newEnergy,
            triggerReason = EnergyLog.TriggerReason.ENERGY_RECOVERY
        )
        return Pair(newEnergy, log)
    }

    /**
     * 低能量模式判断（用于UI限制高强度任务）
     * @param threshold 阈值，默认30
     */
    fun isLowEnergyMode(currentEnergy: Int, threshold: Int = DEFAULT_ENERGY_THRESHOLD): Boolean {
        return currentEnergy < threshold
    }

    /**
     * 是否需要触发能量恢复（用于自动恢复机制，阈值40）
     */
    fun shouldTriggerRecovery(currentEnergy: Int): Boolean {
        return currentEnergy < ENERGY_RECOVERY_TRIGGER_THRESHOLD
    }

    /**
     * 计算维度能力分更新（滑动平均）
     * @param current 当前维度能力实体
     * @param isCorrect 本题是否正确
     * @param difficulty 题目难度 1-5
     * @return Pair(新的能力分, 置信度)
     */
    fun calculateDimensionScore(
        current: UserDimensionAbility?,
        isCorrect: Boolean,
        difficulty: Int
    ): Pair<Int, Float> {
        require(difficulty in 1..5) { "difficulty must be between 1 and 5" }
        
        val baseScore = if (isCorrect) difficulty * 10 else 0
        val oldScore = current?.abilityScore ?: 50
        val sampleCount = current?.sampleCount ?: 0
        val decayFactor = 0.9f // 近期权重高

        val newSampleCount = sampleCount + 1
        val weightedOld = oldScore * sampleCount * decayFactor
        val newScore = ((weightedOld + baseScore) / (sampleCount * decayFactor + 1)).toInt().coerceIn(0, 100)
        val confidence = (newSampleCount.toFloat() / (newSampleCount + 5)).coerceAtMost(1f) // 样本越多置信度越高

        return Pair(newScore, confidence)
    }

    /**
     * 合成综合能力分
     * @param dimensionScores 各维度得分列表
     * @param weights 各维度权重列表
     * @return 综合得分 0-100
     */
    fun synthesizeTotalScore(dimensionScores: List<Int>, weights: List<Float>): Int {
        if (dimensionScores.isEmpty()) return 50
        val totalWeight = weights.sum()
        if (totalWeight == 0f) return 50
        val weightedSum = dimensionScores.zip(weights).sumOf { (score, weight) -> score * weight.toDouble() }
        return (weightedSum / totalWeight.toDouble()).toInt().coerceIn(0, 100)
    }

    /**
     * 计算完成某类任务的预期提分（基于当前能力分和任务类型）
     * 公式：提分 = 基础值 × 弱点倍数 × (0.5 + 能力分缺口)
     * 能力分越低，提分空间越大
     */
    fun calculateExpectedScoreImprovement(
        currentAbilityScore: Int,
        taskType: LearningTask.TaskType
    ): Int {
        require(currentAbilityScore in KnowledgePointAbility.MIN_SCORE..KnowledgePointAbility.MAX_SCORE)
        val baseImprovement = when (taskType) {
            LearningTask.TaskType.WEAKness_IMPROVEMENT -> WEAK_IMPROVEMENT_BASE
            LearningTask.TaskType.PRACTICE -> PRACTICE_IMPROVEMENT_BASE
            LearningTask.TaskType.REVIEW -> REVIEW_IMPROVEMENT_BASE
            LearningTask.TaskType.TEST -> TEST_IMPROVEMENT_BASE
        }
        val weaknessMultiplier = if (currentAbilityScore < WEAK_THRESHOLD) {
            WEAK_MULTIPLIER
        } else {
            NORMAL_MULTIPLIER
        }
        val scoreGap = (KnowledgePointAbility.MAX_SCORE - currentAbilityScore) / 100f
        val totalMultiplier = weaknessMultiplier * (0.5f + scoreGap)
        return (baseImprovement * totalMultiplier).toInt().coerceAtLeast(1)
    }

    data class AbilityUpdateResult(
        val newScore: Int,
        val newCorrectRate: Float,
        val newDecayFactor: Float,
        val newUpdateTime: Long
    )

    data class TimeDecayResult(
        val newScore: Int,
        val newUpdateTime: Long,
        val decayCyclesDays: Long
    )

    /**
     * 计算预计提分预估值（基于考频和难度系数）
     * @param currentAbility 当前能力分 (0-100)
     * @param examFrequency 高考考频 (1-5星)
     * @param taskDifficulty 任务难度系数 (0.5-1.5)
     * @return 预计提分值，保留1位小数
     */
    fun calculateExpectedScoreImprovementByFrequency(
        currentAbility: Int,
        examFrequency: Int,
        taskDifficulty: Float
    ): Float {
        require(currentAbility in 0..100) { "能力分必须在0-100之间" }
        require(examFrequency in 1..5) { "考频必须在1-5星之间" }
        require(taskDifficulty in 0.5f..1.5f) { "难度系数应在0.5-1.5之间" }

        val maxPossibleGain = 100 - currentAbility
        val frequencyFactor = examFrequency / 5f
        val rawImprovement = (maxPossibleGain / 100f) * frequencyFactor * taskDifficulty * 1.5f
        return String.format("%.1f", rawImprovement.coerceAtMost(maxPossibleGain.toFloat())).toFloat()
    }

    /**
     * 判断是否应建议进入恢复模式
     * @param lastTwoDaysEfficiency 近两日任务完成率列表
     * @param energyHistory 近两日能量值列表
     * @return true 如果连续两天效率<50% 或 连续两天能量<40
     */
    fun shouldSuggestRecoveryMode(
        lastTwoDaysEfficiency: List<Float>,
        energyHistory: List<Int>
    ): Boolean {
        if (lastTwoDaysEfficiency.size < 2 || energyHistory.size < 2) {
            return false
        }
        val lowEfficiencyStreak = lastTwoDaysEfficiency.takeLast(2).all { it < 0.5f }
        val lowEnergyStreak = energyHistory.takeLast(2).all { it < 40 }
        return lowEfficiencyStreak || lowEnergyStreak
    }

    companion object {
        private const val IMPROVEMENT_STEP = 2
        private const val DECLINE_STEP = 1
        private const val CORRECT_LEARNING_RATE = 0.15f
        private const val ERROR_DECLINE_RATE = 0.20f

        private const val DECAY_RATE_PER_CORRECT = 0.98f
        private const val DECAY_INCREASE_PER_ERROR = 0.05f
        private const val MIN_DECAY_FACTOR = 0.5f
        private const val MAX_DECAY_FACTOR = 1.5f

        private const val DECAY_INTERVAL_DAYS = 7L
        private const val DECAY_RATE_PER_CYCLE = 0.90

        private const val ENERGY_GAIN_RATE = 10
        private const val SKIP_PENALTY = 15

        private const val ENERGY_CRITICAL_THRESHOLD = 15
        private const val ENERGY_LOW_THRESHOLD = 30
        private const val ENERGY_NORMAL_THRESHOLD = 50
        private const val ENERGY_RECOVERY_TRIGGER_THRESHOLD = 40
        private const val ENERGY_RECOVERY_CRITICAL = 20
        private const val ENERGY_RECOVERY_LOW = 15
        private const val ENERGY_RECOVERY_NORMAL = 10
        private const val ENERGY_RECOVERY_DEFAULT = 5

        private const val DEFAULT_ENERGY_THRESHOLD = 30

        private const val WEAK_THRESHOLD = 40
        private const val WEAK_MULTIPLIER = 1.5f
        private const val NORMAL_MULTIPLIER = 1.0f
        private const val WEAK_IMPROVEMENT_BASE = 3
        private const val PRACTICE_IMPROVEMENT_BASE = 2
        private const val REVIEW_IMPROVEMENT_BASE = 1
        private const val TEST_IMPROVEMENT_BASE = 2
        
        /**
         * 基于IRT模型处理答题事件（推荐方法）
         * @param ability 当前知识点能力数据
         * @param isCorrect 是否答对
         * @param questionDifficulty 题目难度（可选，默认为当前知识点的难度）
         * @return 更新后的能力数据
         */
        fun processAnswerWithIRT(
            ability: KnowledgePointAbility,
            isCorrect: Boolean,
            questionDifficulty: Float? = null
        ): KnowledgePointAbility {
            val result = IRTEbbinghausAnalyzer.processAnswerEvent(ability, isCorrect, questionDifficulty)
            return result.first
        }
    }
}