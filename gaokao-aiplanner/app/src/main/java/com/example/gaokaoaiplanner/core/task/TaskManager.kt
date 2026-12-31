package com.example.gaokaoaiplanner.core.task

import android.util.Log
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.ai.SmartTaskEnhancer
import com.example.gaokaoaiplanner.core.energy.EnergyManager
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object TaskManager {

    private val app get() = GaokaoAIPlannerApp.instance

    private val _skipCount = MutableStateFlow(0)
    val skipCount: StateFlow<Int> = _skipCount.asStateFlow()

    data class SkipResult(
        val skipped: Boolean,
        val suggestRecovery: Boolean
    )

    data class TaskWithEfficiency(
        val task: LearningTask,
        val efficiencyScore: Float
    )

    suspend fun skipTask(taskId: Long): SkipResult = with(app) {
        val currentCount = _skipCount.value
        _skipCount.value = currentCount + 1

        app.learningTaskRepository.deleteTaskById(taskId)
        
        // 扣减能量
        com.example.gaokaoaiplanner.core.energy.EnergyManager.updateEnergy(
            -15,
            com.example.gaokaoaiplanner.data.local.entity.EnergyLog.TriggerReason.TASK_SKIPPED
        )

        val suggestRecovery = _skipCount.value >= 2
        SkipResult(skipped = true, suggestRecovery = suggestRecovery)
    }

    suspend fun completeTask(taskId: Long): CompleteResult = with(app) {
        val task = app.learningTaskRepository.getTaskById(taskId)
        task?.let {
            app.learningTaskRepository.updateTaskStatus(taskId, LearningTask.CompletionStatus.COMPLETED)
            // 检查平台期
            checkPlateauEffect(task.knowledgePointId)
            
            // 增加能量奖励
            com.example.gaokaoaiplanner.core.energy.EnergyManager.updateEnergy(
                5,
                com.example.gaokaoaiplanner.data.local.entity.EnergyLog.TriggerReason.TASK_COMPLETED
            )
        }
        
        // 获取今日所有任务
        val allTasks = getTodayTasks()
        val completedTasks = allTasks.filter { it.completionStatus == LearningTask.CompletionStatus.COMPLETED }
        val pendingTasks = allTasks.filter { it.completionStatus != LearningTask.CompletionStatus.COMPLETED }
        
        // 判断是否全部完成
        val allCompleted = pendingTasks.isEmpty() && completedTasks.isNotEmpty()
        
        // 更新 Widget 数据
        app.updateWidgetData()
        
        CompleteResult(
            updatedTasks = allTasks,
            allCompleted = allCompleted,
            completedCount = completedTasks.size,
            totalCount = allTasks.size
        )
    }
    
    /**
     * 完成任务的结果
     */
    data class CompleteResult(
        val updatedTasks: List<LearningTask>,
        val allCompleted: Boolean,      // 是否全部完成
        val completedCount: Int,         // 已完成数量
        val totalCount: Int              // 总任务数
    )

    suspend fun regenerateTasks(mode: PlanMode): List<LearningTask> = with(app) {
        val config = app.systemConfigRepository.getOrCreateConfig()
        val rawTasks = TaskGenerator.generateDailyTasks(mode, config)
        
        // 【阶段四集成点3】每日任务生成后：AI增强任务排序
        val resultTasks: List<LearningTask> = try {
            Log.d("TaskManager", "开始AI增强${rawTasks.size}个任务...")
            val enhancedTasks = SmartTaskEnhancer.enhanceDailyTasks(rawTasks)
            Log.d("TaskManager", "任务增强完成，返回${enhancedTasks.size}个增强任务")
            // 将EnhancedTask转换回LearningTask（按AI推荐顺序）
            enhancedTasks.map { it.originalTask }
        } catch (e: Exception) {
            Log.e("TaskManager", "任务增强失败，使用原始任务: ${e.message}", e)
            // 降级方案：返回原始任务
            rawTasks
        }
        
        _skipCount.value = 0
        resultTasks
    }

    suspend fun getTodayTasks(): List<LearningTask> = with(app) {
        val startOfDay = TimeManager.getStartOfDay()
        app.learningTaskRepository.getTodayTasks(startOfDay)
    }

    suspend fun updateTaskCompletion(taskId: Long, completionRate: Float) = with(app) {
        val task = app.learningTaskRepository.getTaskById(taskId)
        task?.let {
            val status = when {
                completionRate >= 1.0f -> LearningTask.CompletionStatus.COMPLETED
                completionRate > 0 -> LearningTask.CompletionStatus.IN_PROGRESS
                else -> LearningTask.CompletionStatus.PENDING
            }
            app.learningTaskRepository.updateTaskStatus(taskId, status)
        }
    }

    suspend fun lockTask(taskId: Long, locked: Boolean) = with(app) {
        app.learningTaskRepository.updateLockStatus(taskId, locked)
    }

    fun resetSkipCount() {
        _skipCount.value = 0
    }

    /**
     * 检查平台期效应
     */
    private suspend fun checkPlateauEffect(knowledgePointId: Long) = with(app) {
        val recentTasks = app.learningTaskRepository.getRecentTasksForKnowledgePoint(knowledgePointId, 5)
        if (recentTasks.size >= 5) {
            val firstTask = recentTasks.first()
            val lastTask = recentTasks.last()
            val abilityChange = lastTask.expectedScoreImprovement - firstTask.expectedScoreImprovement
            if (kotlin.math.abs(abilityChange) < 3) {
                // 标记为平台期（暂时不实现，因为KnowledgePointAbility没有isPlateau字段）
                // app.knowledgePointAbilityRepository.markAsPlateau(knowledgePointId)
            }
        }
    }
    
    /**
     * 智能任务调整
     * 根据用户的能量水平和学习状态，调整任务难度和数量
     */
    suspend fun adjustTasksIntelligently(): List<LearningTask> = with(app) {
        val currentTasks = getTodayTasks()
        val currentEnergy = EnergyManager.getCurrentEnergy()
        val isLowEnergy = EnergyManager.isLowEnergy(currentEnergy)
        
        val adjustedTasks = mutableListOf<LearningTask>()
        
        for (task in currentTasks) {
            val knowledgePoint = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
            if (knowledgePoint != null) {
                // 根据能量水平调整任务难度
                val adjustedTask = if (isLowEnergy) {
                    // 低能量状态，降低任务难度
                    task.copy(
                        recommendedQuestionCount = (task.recommendedQuestionCount * 0.7f).toInt().coerceAtLeast(3)
                    )
                } else {
                    task
                }
                adjustedTasks.add(adjustedTask)
            } else {
                adjustedTasks.add(task)
            }
        }
        
        // 如果能量水平低，减少任务数量
        if (isLowEnergy && adjustedTasks.size > 3) {
            // 保留优先级高的任务（简化处理，直接使用task的expectedScoreImprovement排序）
            val prioritizedTasks = adjustedTasks.sortedByDescending { it.expectedScoreImprovement }
            return prioritizedTasks.take(3)
        }
        
        adjustedTasks
    }
    
    /**
     * 分析学习状态
     * 识别学习瓶颈和需要重点关注的领域
     */
    suspend fun analyzeLearningState(): LearningStateAnalysis = with(app) {
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val recentTasks = app.learningTaskRepository.getRecentTasks(7) // 最近7天的任务
        
        // 计算完成率
        val completionRate = if (recentTasks.isNotEmpty()) {
            recentTasks.count { it.completionStatus == LearningTask.CompletionStatus.COMPLETED }.toFloat() / recentTasks.size
        } else {
            0f
        }
        
        // 识别薄弱环节
        val weakPoints = allAbilities.filter { it.abilityScore < 60 }
            .sortedBy { it.abilityScore }
            .take(5)
        
        // 识别平台期（暂时返回空列表，因为KnowledgePointAbility没有isPlateau字段）
        val plateauPoints = emptyList<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>()
        
        // 计算学习效率（暂时返回0，因为LearningTask没有completionTime字段）
        val averageCompletionTime = 0.0
        
        LearningStateAnalysis(
            completionRate = completionRate,
            weakPoints = weakPoints,
            plateauPoints = plateauPoints,
            averageCompletionTime = averageCompletionTime,
            totalTasks = recentTasks.size,
            completedTasks = recentTasks.count { it.completionStatus == LearningTask.CompletionStatus.COMPLETED }
        )
    }
    
    /**
     * 学习状态分析结果
     */
    data class LearningStateAnalysis(
        val completionRate: Float,
        val weakPoints: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>,
        val plateauPoints: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>,
        val averageCompletionTime: Double,
        val totalTasks: Int,
        val completedTasks: Int
    )
    
    /**
     * 推荐最佳学习时间
     */
    suspend fun recommendBestStudyTime(taskId: Long): String = with(app) {
        val task = app.learningTaskRepository.getTaskById(taskId)
        val knowledgePoint = task?.let { 
            app.knowledgePointAbilityRepository.getAbilityById(it.knowledgePointId)
        }
        
        if (knowledgePoint != null) {
            val difficulty = (100 - knowledgePoint.abilityScore).toFloat() / 100f
            val bestHour = (0 until 24).maxByOrNull { hour ->
                EnergyManager.calculateTaskTimeMatch(difficulty, hour)
            }
            
            bestHour?.let {
                "${it}:00-${it+1}:00"
            } ?: "9:00-10:00"
        } else {
            "9:00-10:00"
        }
    }
    
    /**
     * 辅助函数：计算平均值
     */
    private fun List<Double>.averageOrNull(): Double? {
        return if (isNotEmpty()) average() else null
    }

    /**
     * 优化任务排序，考虑效率曲线
     */
    suspend fun optimizeTaskOrder(tasks: List<LearningTask>): List<LearningTask> = with(app) {
        val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val taskEfficiencies = tasks.map { task ->
            val knowledgePoint = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
            val difficulty = if (knowledgePoint != null) {
                (100 - knowledgePoint.abilityScore).toFloat() / 100f
            } else {
                0.5f
            }
            val timeMatch = EnergyManager.calculateTaskTimeMatch(difficulty, currentHour)
            TaskWithEfficiency(task, timeMatch)
        }
        
        // 按效率得分排序
        taskEfficiencies.sortedByDescending { it.efficiencyScore }
            .map { it.task }
    }

    /**
     * 生成按学科分组的任务
     */
    suspend fun groupTasksBySubject(tasks: List<LearningTask>): Map<String, List<LearningTask>> = with(app) {
        tasks.groupBy { task ->
            val knowledgePoint = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
            knowledgePoint?.subject ?: "其他"
        }
    }
}
