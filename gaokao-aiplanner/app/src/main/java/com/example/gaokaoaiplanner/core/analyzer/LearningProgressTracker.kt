package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 学习进度跟踪和预测引擎
 * 
 * 核心功能：
 * 1. 跟踪学习进度和趋势
 * 2. 预测学习曲线和目标达成时间
 * 3. 分析学习效率和瓶颈
 * 4. 提供个性化学习建议
 */
object LearningProgressTracker {
    
    private val app get() = GaokaoAIPlannerApp.instance
    
    /**
     * 学习进度数据类
     */
    data class LearningProgress(
        val subject: String,
        val currentScore: Float,
        val targetScore: Float,
        val progress: Float, // 0-1
        val dailyImprovement: Float,
        val predictedDaysToTarget: Int
    )
    
    /**
     * 学习趋势数据类
     */
    data class LearningTrend(
        val subject: String,
        val scores: List<Float>,
        val dates: List<Long>,
        val trendLine: List<Float>,
        val isImproving: Boolean,
        val improvementRate: Float
    )
    
    /**
     * 学习效率分析数据类
     */
    data class LearningEfficiency(
        val overallEfficiency: Float, // 0-1
        val subjectEfficiencies: Map<String, Float>,
        val timeOfDayEfficiency: Map<Int, Float>, // 小时 -> 效率
        val recommendedStudyTimes: List<Int>
    )
    
    /**
     * 获取各学科的学习进度
     */
    suspend fun getLearningProgress(): List<LearningProgress> = withContext(Dispatchers.IO) {
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val groupedBySubject = allAbilities.groupBy { it.subject }
        
        val progressList = mutableListOf<LearningProgress>()
        
        groupedBySubject.forEach { (subject, abilities) ->
            val currentScore = IRTEbbinghausAnalyzer.calculateSubjectAbilityScore(abilities)
            val targetScore = 85f // 设定目标分数为85分
            val progress = minOf(1f, currentScore / targetScore)
            
            // 计算每日改进率
            val dailyImprovement = calculateDailyImprovement(subject)
            
            // 预测达到目标的天数
            val remainingScore = targetScore - currentScore
            val predictedDays = if (dailyImprovement > 0) {
                (remainingScore / dailyImprovement).toInt().coerceAtLeast(1)
            } else {
                Int.MAX_VALUE
            }
            
            progressList.add(
                LearningProgress(
                    subject = subject,
                    currentScore = currentScore,
                    targetScore = targetScore,
                    progress = progress,
                    dailyImprovement = dailyImprovement,
                    predictedDaysToTarget = predictedDays
                )
            )
        }
        
        progressList
    }
    
    /**
     * 获取学习趋势
     */
    suspend fun getLearningTrend(subject: String): LearningTrend = withContext(Dispatchers.IO) {
        val scoreHistory = app.learningTaskRepository.getScoreHistoryForSubject(subject, 30) // 最近30天
        
        val scores = scoreHistory.map { it.score }
        val dates = scoreHistory.map { it.timestamp }
        
        // 计算趋势线（简单线性回归）
        val trendLine = calculateTrendLine(scores, dates)
        
        // 分析是否在进步
        val isImproving = if (scores.size >= 2) {
            scores.last() > scores.first()
        } else {
            true
        }
        
        // 计算改进率
        val improvementRate = if (scores.size >= 2) {
            (scores.last() - scores.first()) / scores.first() * 100
        } else {
            0f
        }
        
        LearningTrend(
            subject = subject,
            scores = scores,
            dates = dates,
            trendLine = trendLine,
            isImproving = isImproving,
            improvementRate = improvementRate
        )
    }
    
    /**
     * 分析学习效率
     */
    suspend fun analyzeLearningEfficiency(): LearningEfficiency = withContext(Dispatchers.IO) {
        val recentTasks = app.learningTaskRepository.getRecentTasks(30) // 最近30天的任务
        
        // 计算总体效率
        val completedTasks = recentTasks.count { it.completionStatus == LearningTask.CompletionStatus.COMPLETED }
        val overallEfficiency = if (recentTasks.isNotEmpty()) {
            completedTasks.toFloat() / recentTasks.size
        } else {
            0f
        }
        
        // 按学科计算效率
        val subjectEfficiencies = mutableMapOf<String, Float>()
        val tasksBySubject = recentTasks.groupBy { task ->
            val ability = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
            ability?.subject ?: "其他"
        }
        
        tasksBySubject.forEach { (subject: String, tasks: List<com.example.gaokaoaiplanner.data.local.entity.LearningTask>) ->
            val subjectCompleted = tasks.count { it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED }
            val efficiency = if (tasks.isNotEmpty()) {
                subjectCompleted.toFloat() / tasks.size
            } else {
                0f
            }
            subjectEfficiencies[subject] = efficiency
        }
        
        // 按时间段计算效率
        val timeOfDayEfficiency = mutableMapOf<Int, Float>()
        for (hour in 0 until 24) {
            val hourTasks = recentTasks.filter { task ->
                val calendar = java.util.Calendar.getInstance()
                calendar.timeInMillis = task.createTime
                calendar.get(java.util.Calendar.HOUR_OF_DAY) == hour
            }
            
            if (hourTasks.isNotEmpty()) {
                val hourCompleted = hourTasks.count { task -> task.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED }
                timeOfDayEfficiency[hour] = hourCompleted.toFloat() / hourTasks.size
            }
        }
        
        // 推荐最佳学习时间
        val recommendedStudyTimes = timeOfDayEfficiency
            .entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key }
        
        LearningEfficiency(
            overallEfficiency = overallEfficiency,
            subjectEfficiencies = subjectEfficiencies,
            timeOfDayEfficiency = timeOfDayEfficiency,
            recommendedStudyTimes = recommendedStudyTimes
        )
    }
    
    /**
     * 预测高考分数
     */
    suspend fun predictGaokaoScore(): Float = withContext(Dispatchers.IO) {
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        IRTEbbinghausAnalyzer.predictGaokaoScore(allAbilities)
    }
    
    /**
     * 计算每日改进率
     */
    private suspend fun calculateDailyImprovement(subject: String): Float = withContext(Dispatchers.IO) {
        val scoreHistory = app.learningTaskRepository.getScoreHistoryForSubject(subject, 7) // 最近7天
        
        if (scoreHistory.size < 2) return@withContext 0f
        
        val firstScore = scoreHistory.first().score
        val lastScore = scoreHistory.last().score
        val days = (scoreHistory.last().timestamp - scoreHistory.first().timestamp) / (24 * 60 * 60 * 1000)
        
        if (days <= 0L) return@withContext 0f
        
        (lastScore - firstScore) / days
    }
    
    /**
     * 计算趋势线（简单线性回归）
     */
    private fun calculateTrendLine(scores: List<Float>, dates: List<Long>): List<Float> {
        if (scores.size < 2) return scores
        
        val n = scores.size.toFloat()
        val xValues = dates.map { it.toFloat() }
        val yValues = scores
        
        val sumX = xValues.sum()
        val sumY = yValues.sum()
        val sumXY = xValues.zip(yValues).sumOf { (x, y) -> x * y.toDouble() }.toFloat()
        val sumXX = xValues.sumOf { x -> x * x.toDouble() }.toFloat()
        
        val slope = (n * sumXY - sumX * sumY) / (n * sumXX - sumX * sumX)
        val intercept = (sumY - slope * sumX) / n
        
        return xValues.map { x -> slope * x + intercept }
    }
    
    /**
     * 获取学习建议
     */
    suspend fun getLearningSuggestions(): List<String> = withContext(Dispatchers.IO) {
        val suggestions = mutableListOf<String>()
        
        // 分析学习进度
        val progressList = getLearningProgress()
        val efficiency = analyzeLearningEfficiency()
        
        // 基于进度的建议
        progressList.forEach { progress ->
            if (progress.progress < 0.6f) {
                suggestions.add("${progress.subject}学科进度较慢，建议增加学习时间")
            }
            
            if (progress.dailyImprovement < 0.1f) {
                suggestions.add("${progress.subject}学科进步缓慢，建议调整学习方法")
            }
        }
        
        // 基于效率的建议
        if (efficiency.overallEfficiency < 0.7f) {
            suggestions.add("学习效率较低，建议优化学习时间安排")
        }
        
        // 推荐最佳学习时间
        if (efficiency.recommendedStudyTimes.isNotEmpty()) {
            val bestTimes = efficiency.recommendedStudyTimes.joinToString(", ") { "${it}:00" }
            suggestions.add("建议在以下时间学习：$bestTimes")
        }
        
        // 基于学科均衡度的建议
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val balanceStdDev = IRTEbbinghausAnalyzer.calculateBalanceStandardDeviation(allAbilities)
        if (balanceStdDev > 15f) {
            suggestions.add("学科发展不平衡，建议加强弱势学科的学习")
        }
        
        suggestions.take(5) // 最多返回5条建议
    }
    
    /**
     * 计算学习一致性
     */
    suspend fun calculateLearningConsistency(): Float = withContext(Dispatchers.IO) {
        val recentTasks = app.learningTaskRepository.getRecentTasks(14) // 最近14天
        
        if (recentTasks.size < 7) return@withContext 0.5f
        
        // 计算每日完成率
        val dailyCompletionRates = mutableMapOf<Long, Float>()
        recentTasks.groupBy { task ->
            val calendar = java.util.Calendar.getInstance()
            calendar.timeInMillis = task.createTime
            calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
            calendar.set(java.util.Calendar.MINUTE, 0)
            calendar.set(java.util.Calendar.SECOND, 0)
            calendar.set(java.util.Calendar.MILLISECOND, 0)
            calendar.timeInMillis
        }.forEach { (day: Long, tasks: List<com.example.gaokaoaiplanner.data.local.entity.LearningTask>) ->
            val completed = tasks.count { task -> task.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED }
            dailyCompletionRates[day] = completed.toFloat() / tasks.size
        }
        
        // 计算一致性（标准差的倒数）
        val rates = dailyCompletionRates.values.toList()
        val mean = rates.average().toFloat()
        val variance = rates.map { rate -> (rate - mean).pow(2) }.average().toFloat()
        val stdDev = sqrt(variance)
        
        // 一致性 = 1 / (1 + stdDev)
        return@withContext 1f / (1f + stdDev)
    }
}