package com.example.gaokaoaiplanner.core.task

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.analyzer.AdaptiveTestEngine
import com.example.gaokaoaiplanner.core.analyzer.NeuroSymbolicReasoner
import com.example.gaokaoaiplanner.core.calculator.AbilityCalculator
import com.example.gaokaoaiplanner.core.energy.EnergyManager
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Calendar

object TaskGenerator {

    private val calculator = AbilityCalculator()
    private val app get() = GaokaoAIPlannerApp.instance

    private const val MAX_SUBJECT_RATIO = 0.6f
    private const val NIGHT_TIME_MULTIPLIER = 0.7f
    private const val LOW_EFFICIENCY_THRESHOLD = 0.4f
    private const val LOW_EFFICIENCY_PENALTY = 0.5f
    private const val MASTERY_THRESHOLD = 85

    suspend fun generateDailyTasks(
        planMode: PlanMode,
        config: SystemConfig
    ): List<LearningTask> = withContext(Dispatchers.IO) {
        try {
            val abilitiesList = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            if (abilitiesList.isEmpty()) {
                android.util.Log.d("TaskGenerator", "没有知识点数据，无法生成任务")
                return@withContext emptyList()
            }

            val isExamClose = TimeManager.getDaysUntilExam() <= 30
            val nightMultiplier = if (isNightTime()) NIGHT_TIME_MULTIPLIER else 1.0f

            // 【修复】只获取有活动记录的科目
            // 预置数据的 abilityScore = 50，有活动记录后会被更新
            val activeSubjects = abilitiesList
                .filter { it.abilityScore != KnowledgePointAbility.INITIAL_SCORE }
                .map { it.subject }
                .distinct()

            if (activeSubjects.isEmpty()) {
                android.util.Log.d("TaskGenerator", "没有学习记录，无法生成任务")
                return@withContext emptyList()
            }

            // 只处理有活动记录的科目
            val filteredAbilities = abilitiesList.filter { it.subject in activeSubjects }

            val subjectCounts = mutableMapOf<String, Int>()
            val scoredAbilitiesWithRates = mutableListOf<Pair<KnowledgePointAbility, Float>>()

            // 【性能优化】批量预加载数据，避免 N+1 查询
            val abilityIds = filteredAbilities.map { it.id }
            val completionRateCache = app.learningTaskRepository.batchGetRecentCompletionRates(abilityIds, 3)
            val errorCountCache = app.learningTaskRepository.batchGetRecentErrorCounts(abilityIds, 5)

            for (ability in filteredAbilities) {
                if (ability.abilityScore >= MASTERY_THRESHOLD) continue

                try {
                    // 从缓存中获取数据，避免重复查询
                    val recentRate = completionRateCache[ability.id] ?: 0.5f
                    val efficiencyPenalty = if (recentRate < LOW_EFFICIENCY_THRESHOLD) LOW_EFFICIENCY_PENALTY else 1.0f

                    // 获取神经符号推理结果
                    val context = mapOf(
                        "recentErrors" to (errorCountCache[ability.id] ?: 0),
                        "learningRate" to recentRate
                    )
                    val reasoningResult = NeuroSymbolicReasoner.reason(ability, context)

                    // 基于推理结果调整潜力分数
                    val recentErrorCount = errorCountCache[ability.id] ?: 0
                    val recentCompletionRate = completionRateCache[ability.id] ?: 0.5f
                    val basePotential = calculatePotentialScore(ability, isExamClose, recentErrorCount, recentCompletionRate) * efficiencyPenalty
                    val reasoningAdjustment = 1.0f + (reasoningResult.confidence - 0.5f) * 0.3f
                    val potential = basePotential * reasoningAdjustment

                    subjectCounts[ability.subject] = (subjectCounts[ability.subject] ?: 0) + 1
                    scoredAbilitiesWithRates.add(ability to potential)
                } catch (e: Exception) {
                    android.util.Log.e("TaskGenerator", "计算知识点潜力分数失败: ${e.message}", e)
                    continue
                }
            }

            scoredAbilitiesWithRates.sortByDescending { it.second }

            // 1. 计算每日可用学习时间（小时）
            val availableHours = calculateAvailableHours(config)

            // 2. 根据学习能力和时间确定合理任务数
            var taskCount = calculateReasonableTaskCount(availableHours, filteredAbilities.size, config)

            // 3. 能量调整
            if (config.autoReduceOnLowEnergy) {
                val currentEnergy = EnergyManager.getCurrentEnergy()
                if (EnergyManager.isLowEnergy(currentEnergy)) {
                    taskCount = (taskCount * 0.7f).toInt().coerceAtLeast(1)
                }
            }

            val tasks = mutableListOf<LearningTask>()
            val selectedAbilities = mutableSetOf<Long>()
            val subjectTaskCounts = mutableMapOf<String, Int>().withDefault { 0 }

            // 计算每个学科的最大任务数，确保任务均衡分配
            val subjectSet = abilitiesList.map { it.subject }.toSet()
            val maxTasksPerSubject = if (subjectSet.isNotEmpty()) {
                // 每个学科至少1个，最多不超过总任务的40%
                (taskCount * MAX_SUBJECT_RATIO).toInt().coerceAtLeast(1)
            } else {
                taskCount
            }

            for ((ability, _) in scoredAbilitiesWithRates) {
                if (tasks.size >= taskCount) break
                if (ability.id in selectedAbilities) continue

                // 去重：若该知识点已有未完成任务，跳过
                try {
                    if (app.learningTaskRepository.hasIncompleteTask(ability.id)) {
                        continue
                    }
                } catch (e: Exception) {
                    android.util.Log.e("TaskGenerator", "检查未完成任务失败: ${e.message}", e)
                    continue
                }

                // 检查该学科的任务数是否已达到上限
                val currentCount = subjectTaskCounts.getValue(ability.subject)
                if (currentCount >= maxTasksPerSubject) continue

                try {
                    val recentErrorCount = errorCountCache[ability.id] ?: 0
                    val recentCompletionRate = completionRateCache[ability.id] ?: 0.5f
                    val taskType = determineTaskType(ability, recentErrorCount, recentCompletionRate)
                    val difficulty = calculateDifficulty(ability.abilityScore, planMode)
                    
                    // 根据任务类型和学习能力计算合理题量
                    val baseQuestionCount = when (taskType) {
                        LearningTask.TaskType.REVIEW -> 8      // 复习：少量精题
                        LearningTask.TaskType.PRACTICE -> 10   // 练习：适中题量
                        LearningTask.TaskType.TEST -> 12       // 测试：模拟考试
                        LearningTask.TaskType.WEAKness_IMPROVEMENT -> 6  // 弱点改进：针对性强，题量少
                    }
                    
                    // 使用自适应测试引擎调整题量
                    val adjustedQuestionCount = AdaptiveTestEngine.adjustQuestionCount(ability, baseQuestionCount)
                    
                    // 最终题量：考虑难度、时间、计划模式，但不超过15题/任务
                    val questionCount = ((adjustedQuestionCount * planMode.questionMultiplier * difficulty * nightMultiplier).toInt())
                        .coerceIn(3, 15)  // 最少3题，最多15题

                    val expectedImprovement = calculator.calculateExpectedScoreImprovement(
                        ability.abilityScore,
                        taskType
                    )

                    // 获取神经符号推理结果（使用预加载的缓存数据）
                    val context = mapOf(
                        "recentErrors" to (errorCountCache[ability.id] ?: 0),
                        "learningRate" to (completionRateCache[ability.id] ?: 0.5f)
                    )
                    val reasoningResult = NeuroSymbolicReasoner.reason(ability, context)
                    
                    val questionFeature = JSONObject().apply {
                        put("difficulty", difficulty)
                        put("questionType", taskType.name)
                        put("examFrequency", ability.examFrequency)
                        put("isExamClose", isExamClose)
                        put("nightMultiplier", nightMultiplier)
                        put("recommendation", reasoningResult.recommendation)
                        put("reasons", reasoningResult.reasons)
                        put("confidence", reasoningResult.confidence)
                    }.toString()

                    val task = LearningTask(
                        knowledgePointId = ability.id,
                        taskType = taskType,
                        completionStatus = LearningTask.CompletionStatus.PENDING,
                        completionRate = 0f,
                        expectedScoreImprovement = expectedImprovement,
                        relatedWrongQuestions = "",
                        questionFeature = questionFeature,
                        recommendedQuestionCount = questionCount,
                        isLockedByUser = false
                    )
                    tasks.add(task)
                    selectedAbilities.add(ability.id)
                    subjectTaskCounts[ability.subject] = currentCount + 1
                } catch (e: Exception) {
                    android.util.Log.e("TaskGenerator", "生成任务失败: ${e.message}", e)
                    continue
                }
            }

            // 如果任务数不足，且还有未分配的学科，补充任务
            if (tasks.size < taskCount) {
                val assignedSubjects = subjectTaskCounts.keys.toSet()
                val unassignedSubjects = subjectSet - assignedSubjects
                
                for (subject in unassignedSubjects) {
                    if (tasks.size >= taskCount) break
                    
                    // 找到该学科中最需要提升的知识点
                    val subjectAbilities = abilitiesList
                        .filter { it.subject == subject && it.abilityScore < MASTERY_THRESHOLD }
                        .sortedBy { 100 - it.abilityScore }
                    
                    for (ability in subjectAbilities) {
                        if (tasks.size >= taskCount) break
                        if (ability.id in selectedAbilities) continue
                        try {
                            if (app.learningTaskRepository.hasIncompleteTask(ability.id)) continue
                        } catch (e: Exception) {
                            android.util.Log.e("TaskGenerator", "检查未完成任务失败: ${e.message}", e)
                            continue
                        }
                        
                        try {
                            val recentErrorCount = errorCountCache[ability.id] ?: 0
                            val recentCompletionRate = completionRateCache[ability.id] ?: 0.5f
                            val taskType = determineTaskType(ability, recentErrorCount, recentCompletionRate)
                            val difficulty = calculateDifficulty(ability.abilityScore, planMode)
                            
                            // 补充任务的题量也要合理控制
                            val baseQuestionCount = when (taskType) {
                                LearningTask.TaskType.REVIEW -> 8
                                LearningTask.TaskType.PRACTICE -> 10
                                LearningTask.TaskType.TEST -> 12
                                LearningTask.TaskType.WEAKness_IMPROVEMENT -> 6
                            }
                            val questionCount = ((baseQuestionCount * planMode.questionMultiplier * difficulty * nightMultiplier).toInt())
                                .coerceIn(3, 15)

                            val expectedImprovement = calculator.calculateExpectedScoreImprovement(
                                ability.abilityScore,
                                taskType
                            )

                            // 获取神经符号推理结果（使用预加载的缓存数据）
                            val context = mapOf(
                                "recentErrors" to (errorCountCache[ability.id] ?: 0),
                                "learningRate" to (completionRateCache[ability.id] ?: 0.5f)
                            )
                            val reasoningResult = NeuroSymbolicReasoner.reason(ability, context)
                            
                            val questionFeature = JSONObject().apply {
                                put("difficulty", difficulty)
                                put("questionType", taskType.name)
                                put("examFrequency", ability.examFrequency)
                                put("isExamClose", isExamClose)
                                put("nightMultiplier", nightMultiplier)
                                put("recommendation", reasoningResult.recommendation)
                                put("reasons", reasoningResult.reasons)
                                put("confidence", reasoningResult.confidence)
                            }.toString()

                            val task = LearningTask(
                                knowledgePointId = ability.id,
                                taskType = taskType,
                                completionStatus = LearningTask.CompletionStatus.PENDING,
                                completionRate = 0f,
                                expectedScoreImprovement = expectedImprovement,
                                relatedWrongQuestions = "",
                                questionFeature = questionFeature,
                                recommendedQuestionCount = questionCount,
                                isLockedByUser = false
                            )
                            tasks.add(task)
                            selectedAbilities.add(ability.id)
                            subjectTaskCounts[subject] = 1
                        } catch (e: Exception) {
                            android.util.Log.e("TaskGenerator", "生成补充任务失败: ${e.message}", e)
                            continue
                        }
                    }
                }
            }

            // ===== 难度分布优化：基于真实考试难度分布调整任务难度 =====
            // 重庆高考数据：基础10% + 中档53% + 难题37%
            // 对学生提分策略：基础15%（确保不丢基础分）+ 中档55%（提分ROI最高）+ 难题30%
            val totalCount = tasks.size
            if (totalCount >= 3) {
                val easyTarget = (totalCount * 0.15f).toInt().coerceAtLeast(1)   // 基础任务
                val hardTarget = (totalCount * 0.30f).toInt()                    // 难题任务
                val mediumTarget = totalCount - easyTarget - hardTarget          // 中档任务

                // 按当前难度排序（difficulty 存储在 questionFeature JSON 中）
                val sortedByDifficulty = tasks.sortedBy { task ->
                    try {
                        JSONObject(task.questionFeature).optDouble("difficulty", 1.0)
                    } catch (e: Exception) {
                        1.0
                    }
                }

                // 重新分配难度：前 easyTarget 个设为基础，中间为中档，后 hardTarget 个设为难题
                val redistributed = mutableListOf<LearningTask>()
                for ((index, task) in sortedByDifficulty.withIndex()) {
                    val newDifficulty = when {
                        index < easyTarget -> 0.7f    // 基础难度
                        index < easyTarget + mediumTarget -> 1.0f  // 中档难度
                        else -> 1.3f                   // 难题难度
                    }
                    // 更新 questionFeature 中的 difficulty 值
                    try {
                        val feature = JSONObject(task.questionFeature)
                        feature.put("difficulty", newDifficulty)
                        redistributed.add(task.copy(questionFeature = feature.toString()))
                    } catch (e: Exception) {
                        redistributed.add(task)
                    }
                }

                android.util.Log.i("TaskGenerator",
                    "难度分布调整: 基础${easyTarget}个 + 中档${mediumTarget}个 + 难题${hardTarget}个 (共${totalCount}个)")
                tasks.clear()
                tasks.addAll(redistributed)
            }

            if (tasks.isNotEmpty()) {
                try {
                    // 方法论优化：任务减量50%，聚焦高价值任务
                    val halfCount = (tasks.size * 0.5f).toInt().coerceAtLeast(3)
                    val optimizedTasks = tasks
                        .sortedByDescending { it.expectedScoreImprovement }
                        .take(halfCount)
                    
                    android.util.Log.i("TaskGenerator", "任务减量: ${tasks.size} -> ${optimizedTasks.size} (精选高价值任务)")
                    
                    optimizedTasks.forEach { app.learningTaskRepository.insertTask(it) }
                    android.util.Log.d("TaskGenerator", "成功生成 ${optimizedTasks.size} 个每日任务")
                    return@withContext optimizedTasks
                } catch (e: Exception) {
                    android.util.Log.e("TaskGenerator", "保存任务失败: ${e.message}", e)
                    return@withContext emptyList()
                }
            }
            tasks
        } catch (e: Exception) {
            android.util.Log.e("TaskGenerator", "生成每日任务失败: ${e.message}", e)
            emptyList()
        }
    }

    private fun isNightTime(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return hour >= 22 || hour < 6
    }
    
    /**
     * 计算每日可用学习时间（小时）
     * 考虑：用户设置、时间段、能量状态
     */
    private suspend fun calculateAvailableHours(config: SystemConfig): Float = withContext(Dispatchers.IO) {
        // 基础学习时间：从配置中获取，默认4小时
        val baseHours = if (config.dailyTaskLimit > 0) {
            // 根据任务限制反推学习时间（假设每个任务平均30分钟）
            config.dailyTaskLimit * 0.5f
        } else {
            4.0f // 默认4小时
        }
        
        // 夜间学习效字降低
        val timeMultiplier = if (isNightTime()) 0.7f else 1.0f
        
        // 能量状态影响学习效率
        val currentEnergy = EnergyManager.getCurrentEnergy()
        val energyMultiplier = when {
            currentEnergy >= 80 -> 1.0f   // 高能量，正常效率
            currentEnergy >= 50 -> 0.9f   // 中等能量，略降
            currentEnergy >= 30 -> 0.7f   // 低能量，明显降低
            else -> 0.5f                   // 极低能量，减半
        }
        
        return@withContext (baseHours * timeMultiplier * energyMultiplier).coerceIn(1.0f, 8.0f)
    }
    
    /**
     * 计算合理的任务数量
     * 考虑：可用时间、知识点总数、学习能力
     */
    private suspend fun calculateReasonableTaskCount(
        availableHours: Float,
        totalKnowledgePoints: Int,
        config: SystemConfig
    ): Int = withContext(Dispatchers.IO) {
        // 每个任务平均需要的时间（小时）
        val avgTimePerTask = 0.5f // 30分钟/任务
        
        // 基于可用时间的理论任务数
        val timeBasedCount = (availableHours / avgTimePerTask).toInt()
        
        // 基于知识点覆盖的任务数（确保每天能接触到不同知识点）
        val coverageBasedCount = (totalKnowledgePoints * 0.1f).toInt().coerceIn(2, 8)
        
        // 取较小值，避免过度安排
        val reasonableCount = minOf(timeBasedCount, coverageBasedCount)
        
        // 最终范围：最少2个，最多8个任务
        return@withContext reasonableCount.coerceIn(2, 8)
    }

    private fun calculatePotentialScore(
        ability: KnowledgePointAbility,
        isExamClose: Boolean,
        recentErrorCount: Int,
        recentCompletionRate: Float
    ): Float {
        // 计算提分性价比：(ΔP × 考频权重 × 该点分值) / 预估学习时间
        val currentMastery = ability.abilityScore / 100f
        val targetMastery = 0.85f // 目标掌握度
        val deltaP = targetMastery - currentMastery
        
        // 考频权重：考频越高，权重越大
        val freqWeight = ability.examFrequency.toFloat() / 5f
        
        // 分值权重：分值越高，权重越大
        val scoreWeight = ability.examScoreWeight
        
        // 学习时间：时间越短，性价比越高
        val learningTime = ability.averageLearningHours
        
        // 避免除以零
        if (learningTime <= 0) return 0f
        
        // 最近学习表现（使用传入的参数）
        
        // 错误率惩罚因子
        val errorPenalty = when {
            recentErrorCount > 3 -> 0.7f // 错误率高，降低潜力
            recentErrorCount > 1 -> 0.9f
            else -> 1.0f
        }
        
        // 完成率奖励因子
        val completionBonus = when {
            recentCompletionRate > 0.8f -> 1.2f // 完成率高，提高潜力
            recentCompletionRate > 0.6f -> 1.1f
            else -> 1.0f
        }
        
        // 基础性价比
        val baseCostBenefit = (deltaP * freqWeight * scoreWeight) / learningTime
        
        // 综合考虑各种因子
        val adjustedCostBenefit = baseCostBenefit * errorPenalty * completionBonus
        
        // 考虑错误惩罚因子
        val penaltyFactor = ability.errorPenaltyFactor.coerceIn(0.5f, 2.0f)
        
        // 考频趋势加成：高考频 + 低能力 = 优先级最高
        val examFreqBonus = when {
            // 上升趋势 + 薄弱 = 最高优先级（潜在考点预警核心逻辑）
            ability.examTrend == "up" && ability.abilityScore < 70 -> 1.4f
            ability.examFrequency >= 5 && ability.abilityScore < 70 -> 1.3f
            ability.examFrequency >= 4 && ability.abilityScore < 60 -> 1.2f
            // 下降趋势 + 已掌握 = 最低优先级
            ability.examTrend == "down" && ability.abilityScore > 80 -> 0.7f
            ability.examFrequency <= 2 && ability.abilityScore > 80 -> 0.8f
            else -> 1.0f
        }
        
        return if (isExamClose) {
            // 高考临近：增加时间紧迫性权重
            adjustedCostBenefit * penaltyFactor * 1.3f * examFreqBonus // 增加时间紧迫性权重和考频趋势加成
        } else {
            adjustedCostBenefit * penaltyFactor * examFreqBonus
        }
    }

    private fun determineTaskType(
        ability: KnowledgePointAbility,
        recentErrorCount: Int,
        recentCompletionRate: Float
    ): LearningTask.TaskType {
        val abilityScore = ability.abilityScore
        
        // 考虑最近的学习表现（使用传入的参数）
        
        return when {
            abilityScore < 40 -> LearningTask.TaskType.REVIEW
            abilityScore < 60 -> {
                // 基础阶段，以练习为主
                if (recentErrorCount > 3) {
                    LearningTask.TaskType.REVIEW // 错误率高，需要复习
                } else {
                    LearningTask.TaskType.PRACTICE
                }
            }
            abilityScore < 75 -> {
                // 提高阶段
                if (recentCompletionRate < 0.6f) {
                    LearningTask.TaskType.PRACTICE // 完成率低，需要更多练习
                } else {
                    LearningTask.TaskType.WEAKness_IMPROVEMENT // 有针对性的弱点改进
                }
            }
            else -> {
                // 冲刺阶段
                if (recentErrorCount > 2) {
                    LearningTask.TaskType.WEAKness_IMPROVEMENT // 仍有错误，需要针对性改进
                } else {
                    LearningTask.TaskType.TEST // 测试为主
                }
            }
        }
    }

    private fun calculateDifficulty(abilityScore: Int, mode: PlanMode): Float {
        val baseDifficulty = when {
            abilityScore < 40 -> 0.7f
            abilityScore < 70 -> 1.0f
            else -> 1.3f
        }
        return (baseDifficulty * mode.questionMultiplier).coerceIn(0.5f, 1.5f)
    }

    suspend fun generateSingleTask(
        ability: KnowledgePointAbility,
        planMode: PlanMode,
        config: SystemConfig,
        relatedWrongQuestionId: Long? = null
    ): LearningTask? = withContext(Dispatchers.IO) {
        // 去重：若该知识点已有未完成任务，不重复生成
        if (app.learningTaskRepository.hasIncompleteTask(ability.id)) {
            return@withContext null
        }

        // 获取最近学习表现
        val recentErrorCount = app.learningTaskRepository.getRecentErrorCountForKnowledgePoint(ability.id, 3)
        val recentCompletionRate = app.learningTaskRepository.getRecentCompletionRateForKnowledgePoint(ability.id, 3)
        
        val taskType = determineTaskType(ability, recentErrorCount, recentCompletionRate)
        val difficulty = calculateDifficulty(ability.abilityScore, planMode)
        val nightMultiplier = if (isNightTime()) NIGHT_TIME_MULTIPLIER else 1.0f
        val baseQuestionCount = when (taskType) {
            LearningTask.TaskType.REVIEW -> 10
            LearningTask.TaskType.PRACTICE -> 15
            LearningTask.TaskType.TEST -> 20
            LearningTask.TaskType.WEAKness_IMPROVEMENT -> 12
        }
        val questionCount = ((baseQuestionCount * planMode.questionMultiplier * difficulty * nightMultiplier).toInt()).coerceAtLeast(5)

        val expectedImprovement = calculator.calculateExpectedScoreImprovement(
            ability.abilityScore,
            taskType
        )

        val isExamClose = TimeManager.getDaysUntilExam() <= 30
        
        // 获取神经符号推理结果
        val context = mapOf(
            "recentErrors" to app.learningTaskRepository.getRecentErrorCountForKnowledgePoint(ability.id, 5),
            "learningRate" to app.learningTaskRepository.getRecentCompletionRateForKnowledgePoint(ability.id, 3)
        )
        val reasoningResult = NeuroSymbolicReasoner.reason(ability, context)
        
        val questionFeature = JSONObject().apply {
            put("difficulty", difficulty)
            put("questionType", taskType.name)
            put("examFrequency", ability.examFrequency)
            put("isExamClose", isExamClose)
            put("nightMultiplier", nightMultiplier)
            put("recommendation", reasoningResult.recommendation)
            put("reasons", reasoningResult.reasons)
            put("confidence", reasoningResult.confidence)
        }.toString()

        LearningTask(
            knowledgePointId = ability.id,
            taskType = taskType,
            completionStatus = LearningTask.CompletionStatus.PENDING,
            completionRate = 0f,
            expectedScoreImprovement = expectedImprovement,
            relatedWrongQuestions = relatedWrongQuestionId?.toString() ?: "",
            questionFeature = questionFeature,
            recommendedQuestionCount = questionCount,
            isLockedByUser = false
        )
    }
}