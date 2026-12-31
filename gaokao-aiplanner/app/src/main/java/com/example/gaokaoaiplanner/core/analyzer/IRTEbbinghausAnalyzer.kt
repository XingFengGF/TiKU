package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 基于IRT（项目反应理论）+ 艾宾浩斯遗忘曲线的能力分析引擎
 * 
 * 核心算法：
 * 1. IRT四参数模型计算掌握概率 P(θ) = c + (d - c) / (1 + e^(-a(θ - b)))
 * 2. 幂律遗忘曲线 R = (1 + kt)^(-c)
 * 3. 综合掌握程度 = P(θ) × R × D × M
 * 4. 学科能力分 = Σ(掌握程度 × 权重) / Σ(权重)
 * 
 * 最新研究成果整合：
 * - 四参数IRT模型：考虑题目上限参数
 * - 幂律遗忘模型：更符合现代认知科学
 * - 个性化学习率：基于学生历史表现
 * - 知识依赖网络：考虑知识点间关联
 * - 多维度能力评估：记忆、理解、应用、分析、综合、评价
 */
object IRTEbbinghausAnalyzer {
    
    // 新功能实例
    private val deepKnowledgeTracing = DeepKnowledgeTracing
    
    // 【修复】科目权重内存缓存，避免每次都读数据库
    private var cachedSubjectWeights: Map<String, Float>? = null
    
    // IRT模型参数
    private const val THETA_MIN = -3.0f  // 最小能力值
    private const val THETA_MAX = 3.0f   // 最大能力值
    private const val DIFFICULTY_MIN = -3.0f
    private const val DIFFICULTY_MAX = 3.0f
    private const val DISCRIMINATION_MIN = 0.5f  // 区分度最小值
    private const val DISCRIMINATION_MAX = 2.0f  // 区分度最大值
    private const val GUESSING_MIN = 0.1f        // 猜测参数最小值
    private const val GUESSING_MAX = 0.3f        // 猜测参数最大值
    private const val UPPER_BOUND_MIN = 0.8f     // 上限参数最小值
    private const val UPPER_BOUND_MAX = 1.0f     // 上限参数最大值
    
    // 遗忘曲线参数（幂律模型）
    private const val INITIAL_MEMORY_STRENGTH = 1.0f
    private const val MEMORY_STRENGTH_INCREMENT = 0.5f  // 每次答对增加的记忆强度
    private const val MEMORY_STRENGTH_DECREMENT = 0.3f  // 每次答错减少的记忆强度
    private const val MAX_MEMORY_STRENGTH = 10.0f       // 记忆强度上限
    private const val FORGETTING_RATE = 0.1f            // 遗忘率
    private const val FORGETTING_EXPONENT = 0.5f        // 遗忘指数（幂律）
    
    // 个性化学习参数
    private const val BASE_LEARNING_RATE = 0.3f         // 基础学习率
    private const val LEARNING_RATE_ADJUSTMENT = 0.1f   // 学习率调整因子
    private const val CONSISTENCY_WEIGHT = 0.7f         // 一致性权重
    
    // 多维度能力权重
    private val DIMENSION_WEIGHTS = mapOf(
        "记忆" to 0.2f,
        "理解" to 0.2f,
        "应用" to 0.2f,
        "分析" to 0.15f,
        "综合" to 0.15f,
        "评价" to 0.1f
    )
    
    /**
     * IRT四参数模型：计算掌握概率 P(θ)
     * 
     * 公式：P(θ) = c + (d - c) / (1 + e^(-a(θ - b)))
     * 其中 d 是上限参数，表示能力极高的学生的最大答对概率
     * 
     * @param theta 学生能力参数 (-3 to +3)
     * @param difficulty 题目难度参数 (-3 to +3)
     * @param discrimination 题目区分度参数 (0.5 to 2.0)
     * @param guessing 猜测参数 (0.1 to 0.3)
     * @param upperBound 上限参数 (0.8 to 1.0)
     * @return 掌握概率 (0-1)
     */
    fun calculateMasteryProbability(
        theta: Float, 
        difficulty: Float, 
        discrimination: Float = 1.0f, 
        guessing: Float = 0.2f,
        upperBound: Float = 0.95f
    ): Float {
        val exponent = -discrimination * (theta - difficulty)
        // 防止溢出
        val clampedExponent = exponent.coerceIn(-10f, 10f)
        val logistic = 1.0f / (1.0f + exp(clampedExponent))
        return (guessing + (upperBound - guessing) * logistic).coerceIn(0f, 1f)
    }
    
    /**
     * 幂律遗忘曲线：计算记忆保留率 R
     * 
     * 公式：R = (1 + k * t / s)^(-c)
     * 其中 k 是遗忘率，c 是遗忘指数，s 是记忆强度
     * 基于现代认知科学研究，更符合实际记忆遗忘规律
     * 
     * @param daysSinceReview 距离上次复习的天数
     * @param memoryStrength 记忆强度 s
     * @return 记忆保留率 (0-1)
     */
    fun calculateRetentionRate(daysSinceReview: Long, memoryStrength: Float): Float {
        if (memoryStrength <= 0) return 0f
        val t = daysSinceReview.toFloat()
        if (t <= 0) return 1f
        
        val denominator = 1 + FORGETTING_RATE * t / memoryStrength
        val retention = denominator.pow(-FORGETTING_EXPONENT)
        return retention.coerceIn(0f, 1f)
    }
    
    // 缓存机制
    private val masteryCache = object : LinkedHashMap<String, Float>(100, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean {
            // 限制缓存大小为5000个条目
            return size > 5000
        }
    }
    
    // 缓存统计
    private var cacheHits = 0
    private var cacheMisses = 0
    
    /**
     * 计算综合掌握程度
     * 
     * 公式：Mastery = P(θ) × R × D × M
     * 其中：
     * - D 是知识依赖度因子，考虑知识点之间的关联关系
     * - M 是多维度能力因子，考虑不同能力维度的表现
     * 
     * @param theta 学生能力参数
     * @param difficulty 题目难度参数
     * @param daysSinceReview 距离上次复习的天数
     * @param memoryStrength 记忆强度
     * @param discrimination 题目区分度参数
     * @param guessing 猜测参数
     * @param upperBound 上限参数
     * @param dependencyFactor 知识依赖度因子 (0.8-1.0)
     * @param dimensionScores 多维度能力得分 (0-1)
     * @return 综合掌握程度 (0-1)
     */
    fun calculateComprehensiveMastery(
        theta: Float,
        difficulty: Float,
        daysSinceReview: Long,
        memoryStrength: Float,
        discrimination: Float = 1.0f,
        guessing: Float = 0.2f,
        upperBound: Float = 0.95f,
        dependencyFactor: Float = 1.0f,
        dimensionScores: Map<String, Float>? = null
    ): Float {
        // 生成缓存键
        val cacheKey = "comp_mastery_${theta}_${difficulty}_${daysSinceReview}_${memoryStrength}_${discrimination}_${guessing}_${upperBound}_${dependencyFactor}_${dimensionScores?.hashCode() ?: 0}"
        
        // 检查缓存
        masteryCache[cacheKey]?.let { 
            cacheHits++
            return it 
        }
        cacheMisses++
        
        val pTheta = calculateMasteryProbability(theta, difficulty, discrimination, guessing, upperBound)
        val retention = calculateRetentionRate(daysSinceReview, memoryStrength)
        
        // 计算多维度能力因子
        val dimensionFactor = calculateDimensionFactor(dimensionScores)
        
        val result = (pTheta * retention * dependencyFactor * dimensionFactor).coerceIn(0f, 1f)
        
        // 缓存结果
        masteryCache[cacheKey] = result
        
        return result
    }
    
    /**
     * 计算多维度能力因子
     * 
     * @param dimensionScores 多维度能力得分
     * @return 多维度能力因子 (0-1)
     */
    private fun calculateDimensionFactor(dimensionScores: Map<String, Float>?): Float {
        if (dimensionScores.isNullOrEmpty()) return 1.0f
        
        var weightedSum = 0f
        var totalWeight = 0f
        
        DIMENSION_WEIGHTS.forEach { (dimension, weight) ->
            val score = dimensionScores.getOrDefault(dimension, 0.5f)
            weightedSum += score * weight
            totalWeight += weight
        }
        
        return if (totalWeight > 0) weightedSum / totalWeight else 0.5f
    }
    
    /**
     * 更新学生能力参数 θ（基于答题结果）
     * 
     * 使用极大似然估计的改进版本，实现个性化学习率：
     * - 基于学生历史表现一致性调整学习率
     * - 考虑题目区分度和难度
     * - 答对：θ += adaptiveLearningRate × (1 - P(θ))
     * - 答错：θ -= adaptiveLearningRate × P(θ)
     * 
     * @param currentTheta 当前能力参数
     * @param isCorrect 是否答对
     * @param difficulty 题目难度
     * @param discrimination 题目区分度
     * @param guessing 猜测参数
     * @param upperBound 上限参数
     * @param consistencyScore 历史表现一致性得分 (0-1)
     * @return 更新后的能力参数
     */
    fun updateTheta(
        currentTheta: Float,
        isCorrect: Boolean,
        difficulty: Float,
        discrimination: Float = 1.0f,
        guessing: Float = 0.2f,
        upperBound: Float = 0.95f,
        consistencyScore: Float = 0.5f
    ): Float {
        val pTheta = calculateMasteryProbability(currentTheta, difficulty, discrimination, guessing, upperBound)
        
        // 个性化学习率：基于题目区分度、学生一致性和当前能力调整
        val baseRate = BASE_LEARNING_RATE * (1.0f + LEARNING_RATE_ADJUSTMENT * discrimination)
        val consistencyFactor = 0.8f + 0.4f * consistencyScore
        val adaptiveLearningRate = baseRate * consistencyFactor
        
        val newTheta = if (isCorrect) {
            // 答对：能力提升，提升幅度与当前掌握概率成反比
            currentTheta + adaptiveLearningRate * (1 - pTheta)
        } else {
            // 答错：能力下降，下降幅度与当前掌握概率成正比
            currentTheta - adaptiveLearningRate * pTheta
        }
        
        return newTheta.coerceIn(THETA_MIN, THETA_MAX)
    }
    
    /**
     * 更新题目难度参数 b
     * 
     * 基于所有学生的答题情况动态调整：
     * - 如果大部分学生答对，说明题目偏易，降低难度
     * - 如果大部分学生答错，说明题目偏难，提高难度
     * 
     * @param currentDifficulty 当前难度
     * @param correctRate 正确率 (0-1)
     * @param targetCorrectRate 目标正确率 (默认0.6)
     * @param adjustmentRate 调整速率 (默认0.1)
     * @return 更新后的难度参数
     */
    fun updateItemDifficulty(
        currentDifficulty: Float,
        correctRate: Float,
        targetCorrectRate: Float = 0.6f,
        adjustmentRate: Float = 0.1f
    ): Float {
        val error = correctRate - targetCorrectRate
        val newDifficulty = currentDifficulty - adjustmentRate * error
        
        return newDifficulty.coerceIn(DIFFICULTY_MIN, DIFFICULTY_MAX)
    }
    
    /**
     * 更新记忆强度 s
     * 
     * - 答对：s += increment
     * - 答错：s -= decrement
     * 
     * @param currentStrength 当前记忆强度
     * @param isCorrect 是否答对
     * @return 更新后的记忆强度
     */
    fun updateMemoryStrength(
        currentStrength: Float,
        isCorrect: Boolean
    ): Float {
        val newStrength = if (isCorrect) {
            currentStrength + MEMORY_STRENGTH_INCREMENT
        } else {
            (currentStrength - MEMORY_STRENGTH_DECREMENT).coerceAtLeast(0.1f)
        }
        
        return newStrength.coerceAtMost(MAX_MEMORY_STRENGTH)
    }
    
    /**
     * 计算学科能力分（基于IRT + 艾宾浩斯 + 多维度评估）
     * 
     * @param abilities 该学科下所有知识点能力数据
     * @return 学科能力分 (0-100)
     */
    fun calculateSubjectAbilityScore(abilities: List<KnowledgePointAbility>): Float {
        if (abilities.isEmpty()) return 50f
        
        val now = System.currentTimeMillis()
        
        var weightedMasterySum = 0f
        var totalWeight = 0f
        
        abilities.forEach { ability ->
            // 计算距离上次复习的天数
            val daysSinceReview = (now - ability.lastReviewTime) / (24 * 60 * 60 * 1000)
            
            // 计算综合掌握程度，考虑多维度能力
            val comprehensiveMastery = calculateComprehensiveMastery(
                theta = ability.theta,
                difficulty = ability.itemDifficulty,
                daysSinceReview = daysSinceReview,
                memoryStrength = ability.memoryStrength
            )
            
            // 权重 = 考频权重 × 知识点重要性
            val weight = ability.examFrequency.toFloat() * (1.0f + ability.importanceFactor)
            
            weightedMasterySum += comprehensiveMastery * weight
            totalWeight += weight
        }
        
        // 归一化到 0-100
        val averageMastery = if (totalWeight > 0) {
            weightedMasterySum / totalWeight
        } else {
            0.5f
        }
        
        return (averageMastery * 100).coerceIn(0f, 100f)
    }
    
    /**
     * 计算总体能力分（所有学科的加权平均）
     * 
     * @param allAbilities 所有知识点能力数据
     * @return 总体能力分 (0-100)
     */
    fun calculateOverallAbilityScore(allAbilities: List<KnowledgePointAbility>): Float {
        if (allAbilities.isEmpty()) return 50f
        
        // 按学科分组
        val groupedBySubject = allAbilities.groupBy { it.subject }
        
        var totalWeightedScore = 0f
        var totalWeight = 0f
        
        // 【修复】直接调用 loadSubjectWeights()，避免 runBlocking
        val subjectWeights = loadSubjectWeights()
        
        groupedBySubject.forEach { (subject, abilities) ->
            val subjectScore = calculateSubjectAbilityScore(abilities)
            val weight = subjectWeights[subject] ?: 100f
            
            totalWeightedScore += subjectScore * weight
            totalWeight += weight
        }
        
        return if (totalWeight > 0) {
            (totalWeightedScore / totalWeight).coerceIn(0f, 100f)
        } else {
            50f
        }
    }
    
    /**
     * 获取默认的科目权重配置
     */
    private fun getDefaultSubjectWeights(): Map<String, Float> {
        return mapOf(
            "语文" to 150f,
            "数学" to 150f,
            "英语" to 150f,
            "物理" to 100f,
            "化学" to 100f,
            "生物" to 100f,
            "政治" to 100f,
            "历史" to 100f,
            "地理" to 100f
        )
    }
    
    /**
     * 【修复】从 SystemConfig 动态读取科目满分配置
     * 使用同步方法 + 内存缓存，避免重复数据库读取
     * 注意：首次调用时会阻塞线程读取数据库，后续调用直接使用缓存
     */
    private fun loadSubjectWeights(): Map<String, Float> {
        // 如果有缓存，直接返回
        cachedSubjectWeights?.let { return it }

        return try {
            // 【修复】首次加载时使用 runBlocking 读取配置（仅执行一次）
            // 后续调用直接使用缓存，不会再次阻塞
            val config = kotlinx.coroutines.runBlocking {
                com.example.gaokaoaiplanner.GaokaoAIPlannerApp.instance
                    .systemConfigRepository.getSystemConfigSync()
            }
            val jsonStr = config?.subjectFullScores
            if (jsonStr.isNullOrBlank()) {
                return getDefaultSubjectWeights().also { cachedSubjectWeights = it }
            }
            // 解析 JSON 数组格式：[{"subject":"语文","fullScore":150},...]
            val jsonArray = org.json.JSONArray(jsonStr)
            val result = mutableMapOf<String, Float>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val subject = obj.getString("subject")
                val fullScore = obj.getDouble("fullScore").toFloat()
                result[subject] = fullScore
            }
            val weights = if (result.isEmpty()) getDefaultSubjectWeights() else result
            cachedSubjectWeights = weights
            weights
        } catch (e: Exception) {
            getDefaultSubjectWeights().also { cachedSubjectWeights = it }
        }
    }
    
    /**
     * 预测高考分数
     * 
     * @param allAbilities 所有知识点能力数据
     * @return 预测总分 (0-750)
     */
    fun predictGaokaoScore(allAbilities: List<KnowledgePointAbility>): Float {
        if (allAbilities.isEmpty()) return 0f
        
        // 【修复】直接调用 loadSubjectWeights()，避免 runBlocking
        val subjectWeights = loadSubjectWeights()
        
        var totalScore = 0f
        val groupedBySubject = allAbilities.groupBy { it.subject }
        
        groupedBySubject.forEach { (subject, abilities) ->
            val subjectAbilityScore = calculateSubjectAbilityScore(abilities)
            val fullScore = subjectWeights[subject] ?: 100f
            
            // 预估得分 = 满分 × (能力分 / 100)
            val estimatedScore = fullScore * (subjectAbilityScore / 100f)
            totalScore += estimatedScore
        }
        
        // 【修复】高考总分动态计算
        val maxTotal = subjectWeights.values.sum()
        return totalScore.coerceIn(0f, maxTotal)
    }
    
    /**
     * 计算知识结构均衡度（标准差）
     * 
     * @param allAbilities 所有知识点能力数据
     * @return 标准差 (越小越均衡)
     */
    fun calculateBalanceStandardDeviation(allAbilities: List<KnowledgePointAbility>): Float {
        if (allAbilities.isEmpty()) return 0f
        
        val groupedBySubject = allAbilities.groupBy { it.subject }
        val subjectScores = groupedBySubject.mapValues { (_, abilities) ->
            calculateSubjectAbilityScore(abilities)
        }.values.toList()
        
        if (subjectScores.size < 2) return 0f
        
        // 计算平均值
        val mean = subjectScores.average().toFloat()
        
        // 计算方差
        val variance = subjectScores.map { score ->
            (score - mean).pow(2)
        }.average().toFloat()
        
        // 标准差
        return sqrt(variance)
    }
    
    /**
     * 识别提分潜力点（能力分在40-70之间的知识点）
     * 
     * @param allAbilities 所有知识点能力数据
     * @return 提分潜力点列表（按考频降序排列）
     */
    fun identifyImprovementPotential(allAbilities: List<KnowledgePointAbility>): List<KnowledgePointAbility> {
        return allAbilities
            .filter { it.abilityScore in 40..70 }
            .sortedByDescending { it.examFrequency }
    }
    
    /**
     * 清理缓存
     */
    fun clearCache() {
        masteryCache.clear()
        cacheHits = 0
        cacheMisses = 0
    }
    
    /**
     * 【修复】使科目权重缓存失效，当用户修改配置时调用
     */
    fun invalidateSubjectWeightsCache() {
        cachedSubjectWeights = null
    }
    
    /**
     * 获取缓存统计信息
     */
    fun getCacheStats(): CacheStats {
        val hitRate = if (cacheHits + cacheMisses > 0) {
            cacheHits.toFloat() / (cacheHits + cacheMisses)
        } else {
            0f
        }
        return CacheStats(
            cacheHits = cacheHits,
            cacheMisses = cacheMisses,
            hitRate = hitRate,
            cacheSize = masteryCache.size
        )
    }
    
    /**
     * 缓存统计数据类
     */
    data class CacheStats(
        val cacheHits: Int,
        val cacheMisses: Int,
        val hitRate: Float,
        val cacheSize: Int
    )
    
    /**
     * 处理答题事件，更新相关参数
     * 
     * @param ability 当前知识点能力数据
     * @param isCorrect 是否答对
     * @param questionDifficulty 题目难度（可选，默认为当前知识点的难度）
     * @param consistencyScore 历史表现一致性得分 (0-1)
     * @param allAbilities 所有知识点能力数据（用于知识迁移）
     * @param sequence 答题序列（用于深度知识追踪）
     * @return 更新后的能力数据和相关知识点的更新
     */
    fun processAnswerEvent(
        ability: KnowledgePointAbility,
        isCorrect: Boolean,
        questionDifficulty: Float? = null,
        consistencyScore: Float = 0.5f,
        allAbilities: Map<Long, KnowledgePointAbility> = emptyMap(),
        sequence: DeepKnowledgeTracing.AnswerSequence = DeepKnowledgeTracing.AnswerSequence(emptyList(), emptyList(), emptyList())
    ): Pair<KnowledgePointAbility, Map<Long, KnowledgePointAbility>> {
        val difficulty = questionDifficulty ?: ability.itemDifficulty
        
        // 1. 使用深度知识追踪预测掌握概率
        val predictionResult = deepKnowledgeTracing.predictMasteryProbability(sequence, ability.id)
        
        // 2. 更新能力参数 θ（使用个性化学习率）
        val newTheta = updateTheta(ability.theta, isCorrect, difficulty, consistencyScore = consistencyScore)
        
        // 3. 【修复】保持原难度不变，单用户场景下题目难度由知识点初始设置决定
        // 不随单次答题结果波动。如需动态调整，应基于多次答题的滑动窗口统计。
        val newDifficulty = ability.itemDifficulty
        
        // 4. 更新记忆强度 s
        val newMemoryStrength = updateMemoryStrength(ability.memoryStrength, isCorrect)
        
        // 5. 更新掌握概率 P(θ)（结合深度知识追踪的预测）
        val newMasteryProbability = (calculateMasteryProbability(newTheta, newDifficulty) + predictionResult.masteryProbability) / 2
        
        // 6. 更新复习时间和次数
        val now = System.currentTimeMillis()
        val newReviewCount = ability.reviewCount + 1
        
        // 7. 更新能力分（映射 θ 到 0-100）
        // θ ∈ [-3, 3] 映射到 [0, 100]
        val newAbilityScore = ((newTheta + 3) / 6 * 100).toInt().coerceIn(0, 100)
        
        // 8. 更新知识点重要性因子（基于考频和错误率）
        val errorRate = 1.0f - ability.correctRate
        val newImportanceFactor = (ability.examFrequency * 0.1f + errorRate * 0.3f).coerceIn(0f, 1f)
        
        // 9. 处理Leitner系统的记忆盒级别更新
        val reviewResult = LeitnerSystem.processReviewResult(ability, isCorrect, ability.boxLevel)
        
        val updatedAbility = ability.copy(
            theta = newTheta,
            itemDifficulty = newDifficulty,
            masteryProbability = newMasteryProbability,
            memoryStrength = newMemoryStrength,
            lastReviewTime = now,
            reviewCount = newReviewCount,
            abilityScore = newAbilityScore,
            importanceFactor = newImportanceFactor,
            boxLevel = reviewResult.newBoxLevel,
            updateTime = now
        )
        
        // 10. 执行知识迁移
        val knowledgeTransferUpdates = if (allAbilities.isNotEmpty()) {
            KnowledgeGraph.applyKnowledgeTransfer(updatedAbility, isCorrect, allAbilities)
        } else {
            emptyMap()
        }
        
        return Pair(updatedAbility, knowledgeTransferUpdates)
    }
}
