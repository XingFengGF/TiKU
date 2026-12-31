package com.example.gaokaoaiplanner.core.planner

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.analyzer.IRTEbbinghausAnalyzer
import com.example.gaokaoaiplanner.core.analyzer.LearningProgressTracker
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 学习计划分享管理器
 * 
 * 核心功能：
 * 1. 生成可分享的学习计划
 * 2. 导出学习计划为文本文件
 * 3. 分享学习计划到其他应用
 * 4. 生成学习进度报告
 */
object LearningPlanShareManager {
    
    private val app get() = GaokaoAIPlannerApp.instance
    
    /**
     * 分享类型
     */
    enum class ShareType {
        DAILY_PLAN,     // 每日计划
        WEEKLY_PLAN,    // 周计划
        PROGRESS_REPORT, // 进度报告
        ABILITY_ANALYSIS // 能力分析
    }
    
    /**
     * 生成分享内容
     */
    suspend fun generateShareContent(type: ShareType): String = withContext(Dispatchers.IO) {
        when (type) {
            ShareType.DAILY_PLAN -> generateDailyPlan()
            ShareType.WEEKLY_PLAN -> generateWeeklyPlan()
            ShareType.PROGRESS_REPORT -> generateProgressReport()
            ShareType.ABILITY_ANALYSIS -> generateAbilityAnalysis()
        }
    }
    
    /**
     * 生成每日计划
     */
    private suspend fun generateDailyPlan(): String = withContext(Dispatchers.IO) {
        val tasks = app.learningTaskRepository.getTodayTasks(System.currentTimeMillis())
        val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        
        val sb = StringBuilder()
        sb.append("📅 每日学习计划\n")
        sb.append("日期：${SimpleDateFormat("yyyy年MM月dd日", Locale.CHINA).format(Date())}\n\n")
        
        if (tasks.isEmpty()) {
            sb.append("今日暂无任务，请生成新的学习计划。\n")
        } else {
            sb.append("📚 今日任务（共${tasks.size}项）：\n")
            tasks.forEachIndexed { index, task ->
                val ability = abilities.find { it.id == task.knowledgePointId }
                val subject = ability?.subject ?: "未知"
                val knowledgePoint = ability?.knowledgePoint ?: "未知"
                
                sb.append("${index + 1}. ${subject} - ${knowledgePoint}\n")
                sb.append("   类型：${task.taskType.name}\n")
                sb.append("   推荐题量：${task.recommendedQuestionCount}题\n")
                sb.append("\n")
            }
        }
        
        // 添加学习建议
        val suggestions = LearningProgressTracker.getLearningSuggestions()
        if (suggestions.isNotEmpty()) {
            sb.append("💡 学习建议：\n")
            suggestions.forEach { suggestion ->
                sb.append("- $suggestion\n")
            }
        }
        
        sb.toString()
    }
    
    /**
     * 生成周计划
     */
    private suspend fun generateWeeklyPlan(): String = withContext(Dispatchers.IO) {
        val allTasks = app.learningTaskRepository.getRecentTasks(7) // 最近7天的任务
        val groupedByDay = allTasks.groupBy {
            SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(it.createTime))
        }
        
        val sb = StringBuilder()
        sb.append("📅 周学习计划\n")
        sb.append("周期：最近7天\n\n")
        
        groupedByDay.forEach { (date, tasks) ->
            sb.append("$date：\n")
            tasks.forEachIndexed { index, task ->
                val ability = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
                val subject = ability?.subject ?: "未知"
                val knowledgePoint = ability?.knowledgePoint ?: "未知"
                val status = when (task.completionStatus) {
                    LearningTask.CompletionStatus.COMPLETED -> "✅ 已完成"
                    LearningTask.CompletionStatus.IN_PROGRESS -> "🔄 进行中"
                    else -> "⏳ 未开始"
                }
                
                sb.append("  ${index + 1}. ${subject} - ${knowledgePoint} $status\n")
            }
            sb.append("\n")
        }
        
        // 计算完成率
        val completedTasks = allTasks.count { it.completionStatus == LearningTask.CompletionStatus.COMPLETED }
        val completionRate = if (allTasks.isNotEmpty()) {
            (completedTasks.toFloat() / allTasks.size * 100).toInt()
        } else {
            0
        }
        
        sb.append("📊 周完成率：${completionRate}%\n")
        sb.append("已完成：${completedTasks}项\n")
        sb.append("总任务：${allTasks.size}项\n")
        
        sb.toString()
    }
    
    /**
     * 生成进度报告
     */
    private suspend fun generateProgressReport(): String = withContext(Dispatchers.IO) {
        val progressList = LearningProgressTracker.getLearningProgress()
        val efficiency = LearningProgressTracker.analyzeLearningEfficiency()
        val consistency = LearningProgressTracker.calculateLearningConsistency()
        
        val sb = StringBuilder()
        sb.append("📊 学习进度报告\n")
        sb.append("生成时间：${SimpleDateFormat("yyyy年MM月dd日 HH:mm", Locale.CHINA).format(Date())}\n\n")
        
        // 各学科进度
        sb.append("📚 学科进度：\n")
        progressList.forEach { progress ->
            val progressPercent = (progress.progress * 100).toInt()
            sb.append("${progress.subject}：${progress.currentScore.toInt()}分 / ${progress.targetScore.toInt()}分 (${progressPercent}%)\n")
            sb.append("  每日改进：${String.format("%.2f", progress.dailyImprovement)}分/天\n")
            if (progress.predictedDaysToTarget != Int.MAX_VALUE) {
                sb.append("  预计达到目标：${progress.predictedDaysToTarget}天\n")
            } else {
                sb.append("  预计达到目标：需要更多努力\n")
            }
            sb.append("\n")
        }
        
        // 学习效率
        sb.append("⏱️ 学习效率：\n")
        sb.append("总体效率：${String.format("%.1f%%", efficiency.overallEfficiency * 100)}\n")
        
        // 学科效率
        sb.append("学科效率：\n")
        efficiency.subjectEfficiencies.forEach { (subject, eff) ->
            sb.append("  $subject：${String.format("%.1f%%", eff * 100)}\n")
        }
        
        // 最佳学习时间
        if (efficiency.recommendedStudyTimes.isNotEmpty()) {
            val bestTimes = efficiency.recommendedStudyTimes.joinToString(", ") { "${it}:00" }
            sb.append("\n💡 推荐学习时间：$bestTimes\n")
        }
        
        // 学习一致性
        sb.append("\n🔄 学习一致性：${String.format("%.1f%%", consistency * 100)}\n")
        
        sb.toString()
    }
    
    /**
     * 生成能力分析
     */
    private suspend fun generateAbilityAnalysis(): String = withContext(Dispatchers.IO) {
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val overallScore = IRTEbbinghausAnalyzer.calculateOverallAbilityScore(allAbilities)
        val balanceStdDev = IRTEbbinghausAnalyzer.calculateBalanceStandardDeviation(allAbilities)
        val prediction = IRTEbbinghausAnalyzer.predictGaokaoScore(allAbilities)
        
        val sb = StringBuilder()
        sb.append("📈 能力分析报告\n")
        sb.append("生成时间：${SimpleDateFormat("yyyy年MM月dd日 HH:mm", Locale.CHINA).format(Date())}\n\n")
        
        // 总体能力
        sb.append("📊 总体能力：\n")
        sb.append("综合能力分：${overallScore.toInt()}分\n")
        sb.append("预测高考分数：${prediction.toInt()}分\n")
        sb.append("学科均衡度：${String.format("%.1f", balanceStdDev)}（越小越均衡）\n\n")
        
        // 学科能力
        val groupedBySubject = allAbilities.groupBy { it.subject }
        sb.append("📚 学科能力：\n")
        groupedBySubject.forEach { (subject, abilities) ->
            val subjectScore = IRTEbbinghausAnalyzer.calculateSubjectAbilityScore(abilities)
            sb.append("$subject：${subjectScore.toInt()}分\n")
        }
        sb.append("\n")
        
        // 薄弱环节
        val weakPoints = IRTEbbinghausAnalyzer.identifyImprovementPotential(allAbilities)
        if (weakPoints.isNotEmpty()) {
            sb.append("🎯 提分潜力点：\n")
            weakPoints.take(5).forEach { ability ->
                sb.append("${ability.subject} - ${ability.knowledgePoint}：${ability.abilityScore}分\n")
            }
        }
        
        sb.toString()
    }
    
    /**
     * 导出学习计划为文本文件
     */
    suspend fun exportToFile(context: Context, type: ShareType): File? = withContext(Dispatchers.IO) {
        try {
            val content = generateShareContent(type)
            val fileName = when (type) {
                ShareType.DAILY_PLAN -> "每日学习计划_${SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date())}.txt"
                ShareType.WEEKLY_PLAN -> "周学习计划_${SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date())}.txt"
                ShareType.PROGRESS_REPORT -> "学习进度报告_${SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date())}.txt"
                ShareType.ABILITY_ANALYSIS -> "能力分析报告_${SimpleDateFormat("yyyyMMdd", Locale.CHINA).format(Date())}.txt"
            }
            
            val directory = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "学习计划")
            if (!directory.exists()) {
                directory.mkdirs()
            }
            
            val file = File(directory, fileName)
            FileWriter(file).use { writer ->
                writer.write(content)
            }
            
            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 分享学习计划
     */
    suspend fun share(context: Context, type: ShareType): Intent? = withContext(Dispatchers.IO) {
        try {
            val content = generateShareContent(type)
            val title = when (type) {
                ShareType.DAILY_PLAN -> "每日学习计划"
                ShareType.WEEKLY_PLAN -> "周学习计划"
                ShareType.PROGRESS_REPORT -> "学习进度报告"
                ShareType.ABILITY_ANALYSIS -> "能力分析报告"
            }
            
            val intent = Intent(Intent.ACTION_SEND)
            intent.type = "text/plain"
            intent.putExtra(Intent.EXTRA_TITLE, title)
            intent.putExtra(Intent.EXTRA_TEXT, content)
            
            Intent.createChooser(intent, "分享学习计划")
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
    
    /**
     * 分享学习计划文件
     */
    suspend fun shareFile(context: Context, type: ShareType): Intent? = withContext(Dispatchers.IO) {
        try {
            val file = exportToFile(context, type)
            if (file != null) {
                val uri = Uri.fromFile(file)
                val intent = Intent(Intent.ACTION_SEND)
                intent.type = "text/plain"
                intent.putExtra(Intent.EXTRA_STREAM, uri)
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                
                Intent.createChooser(intent, "分享学习计划文件")
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}