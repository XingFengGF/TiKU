package com.example.gaokaoaiplanner.core.energy

import android.content.Context
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.calculator.AbilityCalculator
import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object EnergyManager {

    private val calculator = AbilityCalculator()
    private val app get() = GaokaoAIPlannerApp.instance

    // 【修复】效率曲线缓存
    private var cachedEfficiencyCurve: Map<Int, Float>? = null
    private var efficiencyCacheTimestamp: Long = 0L
    private val EFFICIENCY_CACHE_DURATION = 1800000L // 30分钟缓存

    // 个人效率曲线数据类
    data class EfficiencyCurvePoint(
        val hour: Int,
        val efficiency: Float // 0-1
    )

    // 番茄钟配置
    private const val POMODORO_WORK_TIME = 25 // 25分钟工作
    private const val POMODORO_BREAK_TIME = 5  // 5分钟休息
    private const val LONG_BREAK_INTERVAL = 4  // 每4个番茄钟后长休息
    private const val POMODORO_LONG_BREAK_TIME = 15 // 15分钟长休息

    suspend fun getCurrentEnergy(): Int = withContext(Dispatchers.IO) {
        app.energyLogRepository.getLatestEnergyLog()?.energyValue ?: 50
    }

    suspend fun updateEnergy(delta: Int, reason: EnergyLog.TriggerReason): Int = withContext(Dispatchers.IO) {
        val current = getCurrentEnergy()
        val newEnergy = (current + delta).coerceIn(EnergyLog.MIN_ENERGY, EnergyLog.MAX_ENERGY)
        val log = EnergyLog(
            energyValue = newEnergy,
            triggerReason = reason,
            taskCompletionRate = 0f
        )
        app.energyLogRepository.insertEnergyLog(log)
        
        // 【修复】能量变化时失效缓存
        cachedEfficiencyCurve = null
        
        // 更新 Widget 数据
        app.updateWidgetData()
        
        newEnergy
    }

    suspend fun reduceTaskLoad(): ReduceResult = withContext(Dispatchers.IO) {
        val repo = app.learningTaskRepository
        val startOfDay = com.example.gaokaoaiplanner.core.time.TimeManager.getStartOfDay()
        val todayTasks = repo.getTodayTasks(startOfDay)
        val pendingTasks = todayTasks.filter { it.completionStatus == LearningTask.CompletionStatus.PENDING }

        if (pendingTasks.isEmpty()) {
            return@withContext ReduceResult(
                success = false,
                message = "今日没有待办任务",
                newEnergy = getCurrentEnergy(),
                postponedTaskId = null
            )
        }

        val taskToPostpone = pendingTasks.last()
        repo.updateTaskStatus(taskToPostpone.id, LearningTask.CompletionStatus.POSTPONED)

        val newEnergy = updateEnergy(10, EnergyLog.TriggerReason.ENERGY_RECOVERY)

        ReduceResult(
            success = true,
            message = "已减少一项任务，能量恢复 +10",
            newEnergy = newEnergy,
            postponedTaskId = taskToPostpone.id
        )
    }

    suspend fun isLowEnergy(currentEnergy: Int = -1): Boolean {
        val energy = if (currentEnergy == -1) getCurrentEnergy() else currentEnergy
        return energy < 30
    }

    fun getEnergyStateDescription(currentEnergy: Int): String {
        return when {
            currentEnergy >= 70 -> "精力充沛"
            currentEnergy >= 40 -> "状态良好"
            currentEnergy >= 20 -> "略感疲惫"
            else -> "需要休息"
        }
    }

    fun getEnergyColor(currentEnergy: Int): Int {
        return when {
            currentEnergy >= 70 -> android.graphics.Color.parseColor("#34C759")
            currentEnergy >= 40 -> android.graphics.Color.parseColor("#007AFF")
            currentEnergy >= 20 -> android.graphics.Color.parseColor("#FF9500")
            else -> android.graphics.Color.parseColor("#FF3B30")
        }
    }

    /**
     * 分析个人效率曲线
     * @return 24小时效率曲线
     */
    suspend fun analyzeEfficiencyCurve(): List<EfficiencyCurvePoint> = withContext(Dispatchers.IO) {
        // 【修复】检查缓存
        val now = System.currentTimeMillis()
        cachedEfficiencyCurve?.let {
            if (now - efficiencyCacheTimestamp < EFFICIENCY_CACHE_DURATION) {
                // 使用缓存数据
                return@withContext it.map { (hour, efficiency) ->
                    EfficiencyCurvePoint(hour, efficiency)
                }
            }
        }

        val logs = app.energyLogRepository.getEnergyLogs(7) // 最近7天的日志
        val hourEfficiency = mutableMapOf<Int, MutableList<Float>>()

        // 初始化24小时
        for (hour in 0..23) {
            hourEfficiency[hour] = mutableListOf()
        }

        // 分析历史数据
        logs.forEach { log ->
            val calendar = java.util.Calendar.getInstance()
            calendar.timeInMillis = log.timestamp
            val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
            
            // 根据能量值和任务完成情况计算效率
            val efficiency = calculateEfficiency(log.energyValue, log.taskCompletionRate)
            hourEfficiency[hour]?.add(efficiency)
        }

        // 计算每个小时的平均效率
        val result = hourEfficiency.map { (hour, efficiencies) ->
            val avgEfficiency = if (efficiencies.isNotEmpty()) {
                efficiencies.average().toFloat()
            } else {
                // 默认效率曲线：早上和晚上效率较高
                when (hour) {
                    in 6..9 -> 0.8f
                    in 10..12 -> 0.7f
                    in 14..16 -> 0.6f
                    in 19..22 -> 0.85f
                    else -> 0.4f
                }
            }
            EfficiencyCurvePoint(hour, avgEfficiency)
        }

        // 【修复】保存到缓存
        cachedEfficiencyCurve = hourEfficiency.mapValues { (_, efficiencies) ->
            if (efficiencies.isNotEmpty()) efficiencies.average().toFloat() else 0.5f
        }
        efficiencyCacheTimestamp = now

        result
    }

    /**
     * 计算效率值
     */
    private fun calculateEfficiency(energy: Int, completionRate: Float): Float {
        val energyFactor = energy.toFloat() / 100f
        val completionFactor = completionRate.coerceIn(0f, 1f)
        return (energyFactor * 0.6f + completionFactor * 0.4f).coerceIn(0f, 1f)
    }

    /**
     * 获取最佳学习时段
     */
    suspend fun getBestLearningHours(): List<Int> = withContext(Dispatchers.IO) {
        val curve = analyzeEfficiencyCurve()
        curve
            .sortedByDescending { it.efficiency }
            .take(6) // 取效率最高的6个小时
            .map { it.hour }
            .sorted()
    }

    /**
     * 计算任务难度与当前时间的匹配度
     */
    suspend fun calculateTaskTimeMatch(difficulty: Float, currentHour: Int): Float = withContext(Dispatchers.IO) {
        val curve = analyzeEfficiencyCurve()
        val hourEfficiency = curve.find { it.hour == currentHour }?.efficiency ?: 0.5f
        
        // 高难度任务需要高效率时段
        val requiredEfficiency = difficulty
        val match = 1.0f - Math.abs(hourEfficiency - requiredEfficiency)
        match.coerceIn(0f, 1f)
    }

    /**
     * 番茄钟计时
     */
    data class PomodoroSession(
        val workTime: Int = POMODORO_WORK_TIME,
        val breakTime: Int = POMODORO_BREAK_TIME,
        val isLongBreak: Boolean = false
    )

    /**
     * 获取下一个番茄钟会话
     */
    fun getNextPomodoroSession(sessionCount: Int): PomodoroSession {
        return if (sessionCount % LONG_BREAK_INTERVAL == 0) {
            PomodoroSession(
                workTime = POMODORO_WORK_TIME,
                breakTime = POMODORO_LONG_BREAK_TIME,
                isLongBreak = true
            )
        } else {
            PomodoroSession()
        }
    }

    data class ReduceResult(
        val success: Boolean,
        val message: String,
        val newEnergy: Int,
        val postponedTaskId: Long?
    )
}
