package com.example.gaokaoaiplanner.core.planner

import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random
import java.util.ArrayDeque

/**
 * 项目反应理论估算器
 */
class IRTEstimator {
    var theta = 0.0  // 用户能力值

    fun updateAbility(kp: KnowledgePointAbility, isCorrect: Boolean) {
        val a = 1.0f // discrimination参数，暂时使用固定值
        val b = kp.itemDifficulty
        val p = 1.0 / (1.0 + kotlin.math.exp(-a * (theta - b)))
        // 使用梯度上升法更新 theta（学习率可调）
        val gradient = a * (if (isCorrect) 1.0 - p else -p)
        theta += 0.1 * gradient
    }

    fun getPredictedProbability(kp: KnowledgePointAbility): Float {
        val a = 1.0f // discrimination参数，暂时使用固定值
        val b = kp.itemDifficulty
        return (1.0 / (1.0 + kotlin.math.exp(-a * (theta - b)))).toFloat()
    }
}

/**
 * 贝叶斯知识追踪节点
 */
class BKTNode(
    var pLearn: Float = 0.3f,       // 初始学会概率
    val pGuess: Float = 0.2f,       // 不会但猜对概率
    val pSlip: Float = 0.1f,        // 会但答错概率
    val pTransit: Float = 0.3f      // 从未学会到学会的转移概率
) {
    fun update(isCorrect: Boolean) {
        // 预测正确概率
        val pCorrect = pLearn * (1 - pSlip) + (1 - pLearn) * pGuess
        // 后验概率：已知答题结果下，真正掌握的概率
        val pLearnGivenOutcome = if (isCorrect) {
            pLearn * (1 - pSlip) / pCorrect
        } else {
            pLearn * pSlip / (1 - pCorrect)
        }
        // 加入学习转移（每次练习后可能从未掌握变为掌握）
        pLearn = pLearnGivenOutcome + (1 - pLearnGivenOutcome) * pTransit
    }
}

/**
 * 用户配置文件
 */
data class UserProfile(
    val avgMastery: Float,
    val targetScore: Float,
    val daysLeft: Int,
    val weakSubjects: Set<String>  // 弱势学科
)

/**
 * 目标驱动强化学习路径规划器
 * 使用Q-Learning算法规划最优的知识点学习顺序
 * 
 * 核心功能：
 * 1. 状态表示：知识点掌握状态的量化表示
 * 2. 动作选择：选择最优的知识点进行学习
 * 3. 奖励函数：基于学习效果和目标达成度计算奖励
 * 4. Q-Learning算法：学习最优策略
 * 5. 路径规划：生成个性化的学习路径
 * 6. 多策略融合：根据剩余天数自动选择最优算法
 * 
 * 设计考虑：
 * - 高效：算法复杂度适中，适合移动设备
 * - 准确：考虑目标分数和剩余天数
 * - 实用：生成可执行的学习计划
 */
class RLPathPlanner(
    private val prerequisites: Map<Long, List<Long>> = emptyMap() // 前置依赖
) {

    // 算法模式
    enum class AlgorithmMode {
        AUTO,        // 自动选择
        QL_APPROX,   // 特征线性近似Q-Learning
        GREEDY_REVIEW, // 性价比贪心+复习调度
        DP,          // 动态规划
        MCTS,        // 蒙特卡洛树搜索
        A_STAR       // A*搜索
    }

    // Q-Learning参数
    private var learningRate = 0.1f        // 学习率
    private var discountFactor = 0.9f      // 折扣因子
    private var explorationRate = 0.3f      // 探索率
    private val maxEpisodes = 1000         // 最大训练轮数
    
    // 冷启动参数
    private var totalFeedbacks = 0  // 累计用户反馈次数（每答一道题+1）
    private val COLD_START_THRESHOLD = 10  // 前10次反馈使用规则，而非RL

    // 状态表示
    data class State(
        val masteryLevels: Map<Long, Float>,  // 知识点掌握度
        val daysRemaining: Int,              // 剩余天数
        val currentScore: Float,             // 当前分数
        val targetScore: Float,              // 目标分数
        val fatigue: Float = 0f,             // 0~1，1为极度疲劳
        val consecutiveStudyMinutes: Int = 0  // 当日已连续学习分钟数
    )

    // 动作表示
    data class Action(
        val knowledgePointId: Long           // 选择学习的知识点
    )

    // 经验回放
    private data class Experience(
        val state: State,
        val action: Action,
        val reward: Float,
        val nextState: State
    )

    // 学习路径项
    data class LearningPathItem(
        val day: Int,                  // 第几天
        val knowledgePointId: Long,    // 知识点ID
        val knowledgePointName: String, // 知识点名称
        val subject: String,           // 学科
        val currentMastery: Float,     // 当前掌握度
        val expectedMastery: Float,    // 预期掌握度
        val expectedScoreGain: Float,   // 预期分数提升
        val priority: Int,             // 优先级（1-5）
        val confidenceInterval: Pair<Float, Float>? = null // 掌握度置信区间
    )

    // 天计划
    data class DayPlan(
        val day: Int,
        val items: MutableList<PlanItem>
    )

    // 计划项
    data class PlanItem(
        val knowledgePointId: Long,
        val knowledgePointName: String,
        val type: String, // "学习"或"复习"
        val masteryGain: Float
    )

    // 特征权重（替代Q表）
    private val featureWeights = FloatArray(11) { Random.nextFloat() * 0.01f }
    private val replayBuffer = ArrayDeque<Experience>(5000)
    private val lastStudyDay = mutableMapOf<Long, Int>()
    
    // IRT估算器
    private val irtEstimator = IRTEstimator()
    
    // 贝叶斯知识追踪节点
    private val bktNodes = mutableMapOf<Long, BKTNode>()
    
    // 相似用户模板
    private val highScoreProfiles = listOf(
        UserProfile(0.85f, 650f, 100, setOf("数学", "物理")),
        UserProfile(0.80f, 600f, 60, setOf("化学", "生物")),
        UserProfile(0.75f, 550f, 30, setOf("数学", "英语"))
    )

    /**
     * 生成学习路径
     */
    fun generateLearningPath(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        daysRemaining: Int,
        dailyLearningHours: Float = 4.0f,
        mode: AlgorithmMode = AlgorithmMode.AUTO
    ): List<LearningPathItem> {
        val actualMode = when (mode) {
            AlgorithmMode.AUTO -> if (daysRemaining > 30) AlgorithmMode.QL_APPROX 
                                 else if (daysRemaining > 7) AlgorithmMode.GREEDY_REVIEW 
                                 else if (daysRemaining > 3) AlgorithmMode.MCTS
                                 else AlgorithmMode.A_STAR
            else -> mode
        }
        
        return when (actualMode) {
            AlgorithmMode.AUTO -> generateWithQLApprox(abilities, targetScore, daysRemaining, dailyLearningHours)
            AlgorithmMode.QL_APPROX -> generateWithQLApprox(abilities, targetScore, daysRemaining, dailyLearningHours)
            AlgorithmMode.GREEDY_REVIEW -> generateWithGreedyReview(abilities, targetScore, daysRemaining, dailyLearningHours)
            AlgorithmMode.DP -> generateWithDP(abilities, targetScore, daysRemaining, dailyLearningHours)
            AlgorithmMode.MCTS -> generateWithMCTS(abilities, targetScore, daysRemaining, dailyLearningHours)
            AlgorithmMode.A_STAR -> generateWithAStar(abilities, targetScore, daysRemaining, dailyLearningHours)
        }
    }
    
    /**
     * 为今天选择动作
     */
    fun selectActionForToday(state: State, abilities: List<KnowledgePointAbility>): Action {
        return if (totalFeedbacks < COLD_START_THRESHOLD) {
            coldStartRecommendation(state, abilities)
        } else {
            // 正常的 epsilon-greedy / 线性Q选择
            selectAction(state, abilities)
        }
    }
    
    /**
     * 冷启动推荐
     */
    private fun coldStartRecommendation(state: State, abilities: List<KnowledgePointAbility>): Action {
        // 规则：选择 考频高、难度低、掌握度低 的知识点
        val candidate = abilities.filter { (state.masteryLevels[it.id] ?: 0f) < 0.7f }
            .maxByOrNull { kp ->
                kp.examFrequency * 2f - kp.itemDifficulty * 3f + (1f - (state.masteryLevels[kp.id] ?: 0f)) * 5f
            }
        return Action(candidate?.id ?: abilities.first().id)
    }
    
    /**
     * 记录用户反馈
     */
    fun recordFeedback(knowledgePointId: Long, isCorrect: Boolean, abilities: List<KnowledgePointAbility>) {
        totalFeedbacks++
        
        // 更新IRT能力值
        val kp = abilities.find { it.id == knowledgePointId } ?: return
        irtEstimator.updateAbility(kp, isCorrect)
        
        // 更新BKT节点
        val bktNode = bktNodes.getOrPut(knowledgePointId) { BKTNode() }
        bktNode.update(isCorrect)
    }
    
    /**
     * 计算紧迫感
     */
    private fun calculateUrgency(daysRemaining: Int): Float {
        return when {
            daysRemaining > 30 -> 0.5f
            daysRemaining > 14 -> 1.0f / (daysRemaining - 14 + 1) * 5f
            daysRemaining > 7  -> 2.0f / (daysRemaining - 7 + 1) * 5f
            else -> 5.0f / (daysRemaining + 1)  // 最后7天紧迫度急剧上升
        }
    }
    
    /**
     * 更新疲劳度
     */
    private fun updateFatigue(state: State, studyMinutes: Int): Float {
        val baseIncrease = studyMinutes / 45f * 0.15f  // 每45分钟增加0.15疲劳
        val recovery = if (studyMinutes == 0) 0.3f else 0f  // 休息日恢复
        return (state.fatigue + baseIncrease - recovery).coerceIn(0f, 1f)
    }
    
    /**
     * 是否推荐休息
     */
    private fun shouldRecommendRest(state: State): Boolean {
        return state.fatigue > 0.75f && state.consecutiveStudyMinutes > 90
    }
    
    /**
     * 从相似用户推荐
     */
    fun recommendFromSimilarUsers(currentState: State, abilities: List<KnowledgePointAbility>): List<Long> {
        val avgMastery = currentState.masteryLevels.values.average().toFloat()
        val weakSubjects = mutableSetOf<String>()
        
        // 找出弱势学科
        val subjectMastery = mutableMapOf<String, Float>()
        val subjectCount = mutableMapOf<String, Int>()
        
        for (ability in abilities) {
            val mastery = currentState.masteryLevels[ability.id] ?: 0f
            subjectMastery[ability.subject] = (subjectMastery[ability.subject] ?: 0f) + mastery
            subjectCount[ability.subject] = (subjectCount[ability.subject] ?: 0) + 1
        }
        
        for ((subject, totalMastery) in subjectMastery) {
            val avg = totalMastery / (subjectCount[subject] ?: 1)
            if (avg < 0.6f) {
                weakSubjects.add(subject)
            }
        }
        
        val currentProfile = UserProfile(
            avgMastery = avgMastery,
            targetScore = currentState.targetScore,
            daysLeft = currentState.daysRemaining,
            weakSubjects = weakSubjects
        )
        
        // 找到最相似的模板（欧氏距离）
        val similar = highScoreProfiles.minByOrNull { profile ->
            abs(profile.avgMastery - currentProfile.avgMastery) +
            abs(profile.targetScore - currentProfile.targetScore) / 100f
        }
        
        // 返回该模板在相同阶段常复习的知识点（简化实现）
        return getCommonlyStudiedKPs(similar, currentState.daysRemaining, abilities)
    }
    
    /**
     * 获取相似用户常学习的知识点
     */
    private fun getCommonlyStudiedKPs(profile: UserProfile?, daysLeft: Int, abilities: List<KnowledgePointAbility>): List<Long> {
        if (profile == null) return emptyList()
        
        // 简化实现：返回与弱势学科相关的高优先级知识点
        return abilities
            .filter { profile.weakSubjects.contains(it.subject) }
            .sortedByDescending { it.examFrequency * it.importanceFactor }
            .take(5)
            .map { it.id }
    }

    /**
     * 使用特征线性近似Q-Learning生成路径
     */
    private fun generateWithQLApprox(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        daysRemaining: Int,
        dailyLearningHours: Float
    ): List<LearningPathItem> {
        // 初始化状态
        val initialState = State(
            masteryLevels = abilities.associate { it.id to it.masteryProbability },
            daysRemaining = daysRemaining,
            currentScore = calculateCurrentScore(abilities),
            targetScore = targetScore
        )

        // 训练Q-Learning模型
        trainWithQLApprox(abilities, initialState, dailyLearningHours)

        // 生成最优路径
        return generateOptimalPath(initialState, abilities, dailyLearningHours)
    }

    /**
     * 训练Q-Learning模型（特征线性近似）
     */
    private fun trainWithQLApprox(
        abilities: List<KnowledgePointAbility>,
        initialState: State,
        dailyLearningHours: Float
    ) {
        for (episode in 0 until maxEpisodes) {
            var currentState = initialState
            var totalReward = 0.0f
            var step = 0

            // 动态调整参数
            explorationRate = getExplorationRate(episode)
            learningRate = getLearningRate(episode)

            while (currentState.daysRemaining > 0 && currentState.currentScore < currentState.targetScore) {
                // 选择动作
                val action = selectAction(currentState, abilities)

                // 执行动作，获得下一个状态和奖励
                val (nextState, reward) = executeAction(currentState, action, abilities, dailyLearningHours, episode)

                // 存入经验回放
                replayBuffer.addLast(Experience(currentState, action, reward, nextState))
                if (replayBuffer.size > 5000) {
                    replayBuffer.removeFirst()
                }

                // 更新权重
                updateWeights(currentState, action, reward, nextState, abilities)

                // 经验回放
                if (step % 10 == 0 && replayBuffer.size >= 32) {
                    val batch = sampleBatch(32)
                    for (exp in batch) {
                        updateWeights(exp.state, exp.action, exp.reward, exp.nextState, abilities)
                    }
                }

                // 移动到下一个状态
                currentState = nextState
                totalReward += reward
                step++
            }

            // 每100轮打印一次训练进度
            if (episode % 100 == 0) {
                println("Episode $episode, Total Reward: $totalReward, Exploration: $explorationRate, Learning Rate: $learningRate")
            }
        }
    }

    /**
     * 采样批量经验
     */
    private fun sampleBatch(batchSize: Int): List<Experience> {
        return replayBuffer.shuffled().take(batchSize)
    }

    /**
     * 选择动作（ε-greedy策略）
     */
    private fun selectAction(state: State, abilities: List<KnowledgePointAbility>): Action {
        if (Random.nextFloat() < explorationRate) {
            // 探索：随机选择一个知识点
            val availableKnowledgePoints = abilities.filter { 
                state.masteryLevels[it.id] ?: 0.0f < 1.0f
            }
            if (availableKnowledgePoints.isNotEmpty()) {
                val randomPoint = availableKnowledgePoints.random()
                return Action(randomPoint.id)
            }
        }

        // 利用：选择Q值最大的动作
        return getBestAction(state, abilities)
    }

    /**
     * 获取最优动作
     */
    private fun getBestAction(state: State, abilities: List<KnowledgePointAbility>): Action {
        var bestAction: Action? = null
        var bestQValue = Float.NEGATIVE_INFINITY

        val availableKnowledgePoints = abilities.filter { 
            state.masteryLevels[it.id] ?: 0.0f < 1.0f
        }

        for (point in availableKnowledgePoints) {
            val action = Action(point.id)
            val qValue = getQValueLinear(state, action, abilities)
            if (qValue > bestQValue) {
                bestQValue = qValue
                bestAction = action
            }
        }

        // 如果没有可用动作，返回一个默认动作
        return bestAction ?: Action(abilities.first().id)
    }

    /**
     * 执行动作，获得下一个状态和奖励
     */
    private fun executeAction(
        state: State,
        action: Action,
        abilities: List<KnowledgePointAbility>,
        dailyLearningHours: Float,
        episode: Int
    ): Pair<State, Float> {
        // 计算学习效果
        val knowledgePoint = abilities.find { it.id == action.knowledgePointId } ?: return Pair(state, 0.0f)
        val currentMastery = state.masteryLevels[action.knowledgePointId] ?: 0.0f
        val daysSinceLastStudy = lastStudyDay[action.knowledgePointId]?.let { episode - it }
        val learningGain = calculateLearningGainV2(knowledgePoint, currentMastery, dailyLearningHours, daysSinceLastStudy)
        val newMastery = minOf(currentMastery + learningGain, 1.0f)

        // 更新掌握度
        val newMasteryLevels = state.masteryLevels.toMutableMap()
        newMasteryLevels[action.knowledgePointId] = newMastery

        // 计算新的分数
        val newScore = calculateScoreFromMastery(newMasteryLevels, abilities)

        // 计算奖励
        val reward = calculateRewardV2(state, action, newMastery, abilities, prerequisites, episode)

        // 生成下一个状态
        val nextState = State(
            masteryLevels = newMasteryLevels,
            daysRemaining = state.daysRemaining - 1,
            currentScore = newScore,
            targetScore = state.targetScore
        )

        // 更新学习记录
        lastStudyDay[action.knowledgePointId] = episode

        return Pair(nextState, reward)
    }

    /**
     * 特征提取函数
     */
    private fun extractFeatures(state: State, action: Action, abilities: List<KnowledgePointAbility>): FloatArray {
        val kp = abilities.find { it.id == action.knowledgePointId } ?: return FloatArray(12) { 0f }
        val mastery = state.masteryLevels[action.knowledgePointId] ?: 0f
        val scoreGap = state.targetScore - state.currentScore
        val urgency = calculateUrgency(state.daysRemaining)
        
        // 获取BKT掌握概率
        val bktMastery = bktNodes.getOrPut(action.knowledgePointId) { BKTNode() }.pLearn
        // 获取IRT预测概率
        val irtProbability = irtEstimator.getPredictedProbability(kp)

        return floatArrayOf(
            mastery,                                    // f0: 当前掌握度
            1f - mastery,                               // f1: 提升空间
            kp.examFrequency.toFloat() / 5f,            // f2: 考频归一化
            kp.importanceFactor,                        // f3: 重要性
            kp.examScoreWeight / 15f,                  // f4: 考纲分值权重归一化
            scoreGap / 100f,                            // f5: 分数差距归一化
            kp.itemDifficulty,                          // f6: 难度
            urgency,                                    // f7: 时间紧迫度
            state.fatigue,                              // f8: 疲劳度
            bktMastery,                                 // f9: BKT掌握概率
            irtProbability,                             // f10: IRT预测概率
            1f                                          // f11: 偏置项
        )
    }

    /**
     * 线性Q值计算
     */
    private fun getQValueLinear(state: State, action: Action, abilities: List<KnowledgePointAbility>): Float {
        val features = extractFeatures(state, action, abilities)
        var q = 0f
        for (i in features.indices) {
            q += featureWeights[i] * features[i]
        }
        return q
    }

    /**
     * 权重更新（半梯度TD(0)）
     */
    private fun updateWeights(
        state: State,
        action: Action,
        reward: Float,
        nextState: State,
        abilities: List<KnowledgePointAbility>
    ) {
        val currentQ = getQValueLinear(state, action, abilities)
        val bestNextAction = getBestAction(nextState, abilities)
        val nextQ = getQValueLinear(nextState, bestNextAction, abilities)
        val tdError = reward + discountFactor * nextQ - currentQ

        val features = extractFeatures(state, action, abilities)
        for (i in featureWeights.indices) {
            featureWeights[i] += learningRate * tdError * features[i]
        }
    }

    /**
     * 计算学习增益V2（加入间隔重复效应）
     */
    private fun calculateLearningGainV2(
        knowledgePoint: KnowledgePointAbility,
        currentMastery: Float,
        dailyLearningHours: Float,
        daysSinceLastStudy: Int?   // null 表示初次学习
    ): Float {
        val baseGain = if (daysSinceLastStudy == null) {
            // 初次学习：掌握度越低，增益越大
            0.2f * (1f - currentMastery)
        } else {
            // 复习：遗忘越多，复习效果越好，但不会超过初次学习的最大增益
            val retention = exp(-daysSinceLastStudy / 5f)
            val forgotten = 1f - retention
            0.12f * forgotten * (1f - currentMastery)
        }

        val difficultyFactor = 1f / (1f + 2 * knowledgePoint.itemDifficulty)
        val timeFactor = sqrt(dailyLearningHours / 4f)
        val importanceFactor = 0.5f + knowledgePoint.importanceFactor

        return (baseGain * difficultyFactor * timeFactor * importanceFactor).coerceIn(0.01f, 0.4f)
    }

    /**
     * 计算奖励V2（精细化）
     */
    private fun calculateRewardV2(
        state: State,
        action: Action,
        newMastery: Float,
        abilities: List<KnowledgePointAbility>,
        prerequisites: Map<Long, List<Long>>,
        currentDayIndex: Int
    ): Float {
        val kp = abilities.find { it.id == action.knowledgePointId } ?: return 0f
        val oldMastery = state.masteryLevels[action.knowledgePointId] ?: 0f
        val masteryDelta = newMastery - oldMastery

        // 基础提分奖励
        var reward = masteryDelta * 50f * kp.examFrequency

        // 解锁后置知识点奖励（只有首次掌握度超过阈值才给）
        if (oldMastery < 0.8f && newMastery >= 0.8f) {
            val successors = prerequisites[action.knowledgePointId] ?: emptyList()
            reward += successors.size * 15f
        }

        // 遗忘惩罚（基于上次学习后的间隔）
        val lastDay = lastStudyDay[action.knowledgePointId]
        if (lastDay != null) {
            val daysPassed = currentDayIndex - lastDay
            // 记忆保留率：艾宾浩斯近似 R = e^(-daysPassed / S)，S 为强度系数
            val retention = exp(-daysPassed / 7f)
            val forgotten = 1f - retention
            // 惩罚遗忘造成的掌握度下降（模拟）
            reward -= forgotten * oldMastery * 20f
        }

        // 边际效益递减：如果连续两天学习同一知识点，收益打折
        if (lastDay != null && currentDayIndex - lastDay == 1) {
            reward *= 0.7f
        }

        // 时间效率因子（学习耗时估算：难度越高越耗时）
        val timeCost = 1f + kp.itemDifficulty * 2f
        val efficiency = masteryDelta / timeCost
        reward *= (1f + efficiency)

        // 目标达成大奖励
        val newScore = calculateScoreFromMastery(state.masteryLevels + (action.knowledgePointId to newMastery), abilities)
        if (newScore >= state.targetScore) {
            reward += 200f
        }

        return reward
    }

    /**
     * 动态探索率
     */
    private fun getExplorationRate(episode: Int): Float {
        return maxOf(0.02f, 0.3f * exp(-episode / 150f))
    }

    /**
     * 动态学习率
     */
    private fun getLearningRate(episode: Int): Float {
        return maxOf(0.005f, 0.1f * exp(-episode / 300f))
    }

    /**
     * 生成最优路径
     */
    private fun generateOptimalPath(
        initialState: State,
        abilities: List<KnowledgePointAbility>,
        dailyLearningHours: Float
    ): List<LearningPathItem> {
        val path = mutableListOf<LearningPathItem>()
        var currentState = initialState

        while (currentState.daysRemaining > 0 && currentState.currentScore < currentState.targetScore) {
            // 选择最优动作
            val action = getBestAction(currentState, abilities)
            val knowledgePoint = abilities.find { it.id == action.knowledgePointId } ?: break

            // 计算学习效果
            val currentMastery = currentState.masteryLevels[action.knowledgePointId] ?: 0.0f
            val daysSinceLastStudy = lastStudyDay[action.knowledgePointId]?.let { 0 } // 规划时假设连续学习
            val learningGain = calculateLearningGainV2(knowledgePoint, currentMastery, dailyLearningHours, daysSinceLastStudy)
            val newMastery = minOf(currentMastery + learningGain, 1.0f)

            // 更新掌握度
            val newMasteryLevels = currentState.masteryLevels.toMutableMap()
            newMasteryLevels[action.knowledgePointId] = newMastery

            // 计算新的分数
            val newScore = calculateScoreFromMastery(newMasteryLevels, abilities)

            // 计算置信区间（简单模拟）
            val confidenceInterval = Pair(
                maxOf(0f, newMastery - 0.1f),
                minOf(1f, newMastery + 0.1f)
            )

            // 添加到路径
            path.add(
                LearningPathItem(
                    day = initialState.daysRemaining - currentState.daysRemaining + 1,
                    knowledgePointId = action.knowledgePointId,
                    knowledgePointName = knowledgePoint.knowledgePoint,
                    subject = knowledgePoint.subject,
                    currentMastery = currentMastery,
                    expectedMastery = newMastery,
                    expectedScoreGain = newScore - currentState.currentScore,
                    priority = calculatePriority(knowledgePoint, currentState),
                    confidenceInterval = confidenceInterval
                )
            )

            // 移动到下一个状态
            currentState = State(
                masteryLevels = newMasteryLevels,
                daysRemaining = currentState.daysRemaining - 1,
                currentScore = newScore,
                targetScore = currentState.targetScore
            )
        }

        return path
    }

    /**
     * 使用性价比贪心+复习调度生成路径
     */
    private fun generateWithGreedyReview(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        days: Int,
        dailyHours: Float
    ): List<LearningPathItem> {
        val mastery = abilities.associate { it.id to it.masteryProbability }.toMutableMap()
        val lastReviewDay = mutableMapOf<Long, Int>()
        val path = mutableListOf<LearningPathItem>()

        for (day in 1..days) {
            val available = abilities.filter { (mastery[it.id] ?: 0f) < 0.99f }
            // 计算当日最佳新学知识点
            val bestNew = available.maxByOrNull { kp ->
                val currentMastery = mastery[kp.id] ?: 0f
                val gain = calculateLearningGainV2(kp, currentMastery, dailyHours, null)
                val scoreGain = gain * kp.examFrequency * 10f  // 近似分数提升
                val timeCost = 1f + kp.itemDifficulty
                scoreGain / timeCost
            }

            // 确定需要复习的知识点
            val toReview = abilities.filter { kp ->
                val lastDay = lastReviewDay[kp.id]
                val currentMastery = mastery[kp.id] ?: 0f
                lastDay != null && retention(lastDay, day) < 0.7f && currentMastery < 0.95f
            }.sortedByDescending { kp -> 
                val lastDay = lastReviewDay[kp.id] ?: 0
                (1f - retention(lastDay, day)) * kp.examFrequency 
            }

            var remainingHours = dailyHours
            
            // 先安排复习
            for (kp in toReview) {
                val reviewTime = 0.5f  // 复习耗时
                if (remainingHours >= reviewTime) {
                    val currentMastery = mastery[kp.id] ?: 0f
                    val lastDay = lastReviewDay[kp.id] ?: day
                    val gain = calculateLearningGainV2(kp, currentMastery, reviewTime, day - lastDay)
                    val newMastery = (currentMastery + gain).coerceAtMost(1f)
                    mastery[kp.id] = newMastery
                    lastReviewDay[kp.id] = day
                    
                    val currentScore = calculateScoreFromMastery(mastery, abilities)
                    val newScore = calculateScoreFromMastery(mastery, abilities)
                    
                    path.add(
                        LearningPathItem(
                            day = day,
                            knowledgePointId = kp.id,
                            knowledgePointName = kp.knowledgePoint,
                            subject = kp.subject,
                            currentMastery = currentMastery,
                            expectedMastery = newMastery,
                            expectedScoreGain = newScore - currentScore,
                            priority = 4, // 复习优先级较高
                            confidenceInterval = Pair(maxOf(0f, newMastery - 0.05f), minOf(1f, newMastery + 0.05f))
                        )
                    )
                    remainingHours -= reviewTime
                }
            }

            // 学习新知识点
            if (bestNew != null && remainingHours > 0.5f) {
                val learnTime = remainingHours
                val currentMastery = mastery[bestNew.id] ?: 0f
                val gain = calculateLearningGainV2(bestNew, currentMastery, learnTime, null)
                val newMastery = (currentMastery + gain).coerceAtMost(1f)
                mastery[bestNew.id] = newMastery
                lastReviewDay[bestNew.id] = day
                
                val currentScore = calculateScoreFromMastery(mastery, abilities)
                val newScore = calculateScoreFromMastery(mastery, abilities)
                
                path.add(
                    LearningPathItem(
                        day = day,
                        knowledgePointId = bestNew.id,
                        knowledgePointName = bestNew.knowledgePoint,
                        subject = bestNew.subject,
                        currentMastery = currentMastery,
                        expectedMastery = newMastery,
                        expectedScoreGain = newScore - currentScore,
                        priority = calculatePriority(bestNew, State(mastery, days - day, currentScore, targetScore)),
                        confidenceInterval = Pair(maxOf(0f, newMastery - 0.1f), minOf(1f, newMastery + 0.1f))
                    )
                )
            }

            // 检查是否达成目标分数
            if (calculateScoreFromMastery(mastery, abilities) >= targetScore) break
        }
        return path
    }

    /**
     * 使用动态规划生成路径
     */
    private fun generateWithDP(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        days: Int,
        dailyHours: Float
    ): List<LearningPathItem> {
        // 简化版动态规划：使用贪心策略作为近似
        // 实际的状态压缩DP需要更复杂的实现
        return generateWithGreedyReview(abilities, targetScore, days, dailyHours)
    }

    /**
     * 记忆保留率计算
     */
    private fun retention(lastReviewDay: Int, currentDay: Int): Float {
        val daysPassed = currentDay - lastReviewDay
        return exp(-daysPassed / 7f)
    }

    /**
     * 计算优先级
     */
    private fun calculatePriority(knowledgePoint: KnowledgePointAbility, state: State): Int {
        val mastery = state.masteryLevels[knowledgePoint.id] ?: 0.0f
        val scoreGap = state.targetScore - state.currentScore
        val daysLeft = state.daysRemaining

        // 基础优先级
        var priority = 3

        // 掌握度低，提高优先级
        if (mastery < 0.3f) {
            priority += 2
        } else if (mastery < 0.6f) {
            priority += 1
        }

        // 考频高，提高优先级
        if (knowledgePoint.examFrequency >= 4) {
            priority += 2
        } else if (knowledgePoint.examFrequency >= 3) {
            priority += 1
        }

        // 时间紧迫，提高优先级
        if (daysLeft <= 7) {
            priority += 2
        } else if (daysLeft <= 14) {
            priority += 1
        }

        // 分数差距大，提高优先级
        if (scoreGap > 50) {
            priority += 2
        } else if (scoreGap > 20) {
            priority += 1
        }

        return priority.coerceIn(1, 5)
    }

    /**
     * 计算当前分数
     */
    private fun calculateCurrentScore(abilities: List<KnowledgePointAbility>): Float {
        return calculateScoreFromMastery(
            abilities.associate { it.id to it.masteryProbability },
            abilities
        )
    }

    /**
     * 从掌握度计算分数
     */
    private fun calculateScoreFromMastery(
        masteryLevels: Map<Long, Float>,
        abilities: List<KnowledgePointAbility>
    ): Float {
        var totalScore = 0.0f
        var totalWeight = 0.0f

        for (ability in abilities) {
            val mastery = masteryLevels[ability.id] ?: 0.0f
            val weight = ability.examFrequency * ability.examScoreWeight
            totalScore += mastery * 100 * weight
            totalWeight += weight
        }

        return if (totalWeight > 0) {
            totalScore / totalWeight
        } else {
            0.0f
        }
    }

    /**
     * 自适应时间分配
     */
    fun getAdjustedHours(scoreGap: Float, baseHours: Float): Float {
        return if (scoreGap > 50) baseHours * 1.3f else baseHours
    }

    /**
     * 根据用户反馈调整计划
     */
    fun adjustPlanBasedOnFeedback(
        day: Int,
        actualMastery: Map<Long, Float>,
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        remainingDays: Int,
        dailyHours: Float
    ): List<LearningPathItem> {
        // 重新初始化状态
        val currentScore = calculateScoreFromMastery(actualMastery, abilities)
        val initialState = State(
            masteryLevels = actualMastery,
            daysRemaining = remainingDays,
            currentScore = currentScore,
            targetScore = targetScore
        )
        
        // 重新生成计划
        return generateOptimalPath(initialState, abilities, dailyHours)
    }

    /**
     * 清空学习记录
     */
    fun clearState() {
        featureWeights.fill(0f)
        replayBuffer.clear()
        lastStudyDay.clear()
        totalFeedbacks = 0
        bktNodes.clear()
        // 重置IRT估算器
        irtEstimator.theta = 0.0
    }

    /**
     * 获取特征权重
     */
    fun getFeatureWeights(): FloatArray {
        return featureWeights.copyOf()
    }

    /**
     * 使用MCTS生成路径
     */
    private fun generateWithMCTS(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        days: Int,
        dailyHours: Float
    ): List<LearningPathItem> {
        val path = mutableListOf<LearningPathItem>()
        val mastery = abilities.associate { it.id to it.masteryProbability }.toMutableMap()
        
        for (day in 1..days) {
            val bestAction = selectBestActionWithMCTS(abilities, mastery, targetScore, days - day + 1, dailyHours)
            val knowledgePoint = abilities.find { it.id == bestAction.knowledgePointId } ?: break
            
            // 计算学习效果
            val currentMastery = mastery[bestAction.knowledgePointId] ?: 0.0f
            val learningGain = calculateLearningGainV2(knowledgePoint, currentMastery, dailyHours, null)
            val newMastery = minOf(currentMastery + learningGain, 1.0f)
            mastery[bestAction.knowledgePointId] = newMastery
            
            // 计算分数提升
            val currentScore = calculateScoreFromMastery(mastery, abilities)
            val newScore = calculateScoreFromMastery(mastery, abilities)
            
            path.add(
                LearningPathItem(
                    day = day,
                    knowledgePointId = bestAction.knowledgePointId,
                    knowledgePointName = knowledgePoint.knowledgePoint,
                    subject = knowledgePoint.subject,
                    currentMastery = currentMastery,
                    expectedMastery = newMastery,
                    expectedScoreGain = newScore - currentScore,
                    priority = calculatePriority(knowledgePoint, State(mastery, days - day, currentScore, targetScore)),
                    confidenceInterval = Pair(maxOf(0f, newMastery - 0.1f), minOf(1f, newMastery + 0.1f))
                )
            )
            
            // 检查是否达成目标
            if (newScore >= targetScore) break
        }
        
        return path
    }

    /**
     * 使用MCTS选择最优动作
     */
    private fun selectBestActionWithMCTS(
        abilities: List<KnowledgePointAbility>,
        mastery: MutableMap<Long, Float>,
        targetScore: Float,
        remainingDays: Int,
        dailyHours: Float
    ): Action {
        // 简化版MCTS实现
        val availableActions = abilities.filter { (mastery[it.id] ?: 0f) < 0.99f }
            .map { Action(it.id) }
        
        if (availableActions.isEmpty()) {
            return Action(abilities.first().id)
        }
        
        // 模拟评估每个动作
        val actionScores = availableActions.mapNotNull { action ->
            var totalReward = 0.0f
            val simMastery = mastery.toMutableMap()
            val kp = abilities.find { it.id == action.knowledgePointId } ?: return@mapNotNull null
            
            // 模拟学习效果
            val currentMastery = simMastery[action.knowledgePointId] ?: 0.0f
            val learningGain = calculateLearningGainV2(kp, currentMastery, dailyHours, null)
            val newMastery = minOf(currentMastery + learningGain, 1.0f)
            simMastery[action.knowledgePointId] = newMastery
            
            // 计算奖励
            val currentScore = calculateScoreFromMastery(mastery, abilities)
            val newScore = calculateScoreFromMastery(simMastery, abilities)
            val scoreGain = newScore - currentScore
            val timeCost = kp.averageLearningHours
            
            totalReward = scoreGain / timeCost
            action to totalReward
        }
        
        return actionScores.maxByOrNull { it.second }?.first ?: availableActions.first()
    }

    /**
     * 使用A*搜索生成路径
     */
    private fun generateWithAStar(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        days: Int,
        dailyHours: Float
    ): List<LearningPathItem> {
        val path = mutableListOf<LearningPathItem>()
        val mastery = abilities.associate { it.id to it.masteryProbability }.toMutableMap()
        
        for (day in 1..days) {
            val bestAction = selectBestActionWithAStar(abilities, mastery, targetScore, days - day + 1, dailyHours)
            val knowledgePoint = abilities.find { it.id == bestAction.knowledgePointId } ?: break
            
            // 计算学习效果
            val currentMastery = mastery[bestAction.knowledgePointId] ?: 0.0f
            val learningGain = calculateLearningGainV2(knowledgePoint, currentMastery, dailyHours, null)
            val newMastery = minOf(currentMastery + learningGain, 1.0f)
            mastery[bestAction.knowledgePointId] = newMastery
            
            // 计算分数提升
            val currentScore = calculateScoreFromMastery(mastery, abilities)
            val newScore = calculateScoreFromMastery(mastery, abilities)
            
            path.add(
                LearningPathItem(
                    day = day,
                    knowledgePointId = bestAction.knowledgePointId,
                    knowledgePointName = knowledgePoint.knowledgePoint,
                    subject = knowledgePoint.subject,
                    currentMastery = currentMastery,
                    expectedMastery = newMastery,
                    expectedScoreGain = newScore - currentScore,
                    priority = calculatePriority(knowledgePoint, State(mastery, days - day, currentScore, targetScore)),
                    confidenceInterval = Pair(maxOf(0f, newMastery - 0.1f), minOf(1f, newMastery + 0.1f))
                )
            )
            
            // 检查是否达成目标
            if (newScore >= targetScore) break
        }
        
        return path
    }

    /**
     * 使用A*搜索选择最优动作
     */
    private fun selectBestActionWithAStar(
        abilities: List<KnowledgePointAbility>,
        mastery: MutableMap<Long, Float>,
        targetScore: Float,
        remainingDays: Int,
        dailyHours: Float
    ): Action {
        val availableActions = abilities.filter { (mastery[it.id] ?: 0f) < 0.99f }
        
        if (availableActions.isEmpty()) {
            return Action(abilities.first().id)
        }
        
        // A*搜索：f = g + h
        // g: 已消耗的时间成本
        // h: 预计达到目标所需的最小时间
        val actionScores = availableActions.map { kp ->
            val currentMastery = mastery[kp.id] ?: 0.0f
            val potentialGain = 0.85f - currentMastery // 目标掌握度0.85
            val timeNeeded = kp.averageLearningHours
            
            // 启发式函数：预计还需要的时间
            val heuristic = (targetScore - calculateScoreFromMastery(mastery, abilities)) / 5f
            
            // 计算f值：时间成本 + 启发式
            val f = timeNeeded + heuristic
            
            // 同时考虑提分效率
            val efficiency = (potentialGain * kp.examFrequency * kp.examScoreWeight) / timeNeeded
            
            Action(kp.id) to (-f + efficiency * 10) // 负数因为我们要找最小值
        }
        
        return actionScores.maxByOrNull { it.second }?.first ?: Action(availableActions.first().id)
    }
}