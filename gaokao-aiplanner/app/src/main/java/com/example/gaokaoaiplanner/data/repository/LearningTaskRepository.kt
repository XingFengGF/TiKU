package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.LearningTaskDao
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class LearningTaskRepository(private val learningTaskDao: LearningTaskDao) {

    fun getAllTasks(): Flow<List<LearningTask>> = learningTaskDao.getAllTasks()

    fun getTasksByStatus(status: LearningTask.CompletionStatus): Flow<List<LearningTask>> =
        learningTaskDao.getTasksByStatus(status)

    fun getTasksByKnowledgePoint(knowledgePointId: Long): Flow<List<LearningTask>> =
        learningTaskDao.getTasksByKnowledgePoint(knowledgePointId)

    suspend fun getTaskById(id: Long): LearningTask? = learningTaskDao.getTaskById(id)

    fun getTasksByType(taskType: LearningTask.TaskType): Flow<List<LearningTask>> =
        learningTaskDao.getTasksByType(taskType)

    suspend fun getTodayTasks(startOfDay: Long): List<LearningTask> {
        val calendar = java.util.Calendar.getInstance()
        calendar.timeInMillis = startOfDay
        calendar.add(java.util.Calendar.DAY_OF_MONTH, 1)
        val endOfDay = calendar.timeInMillis
        return learningTaskDao.getTodayActiveTasks(startOfDay, endOfDay)
    }

    suspend fun hasIncompleteTask(knowledgePointId: Long): Boolean {
        return learningTaskDao.getIncompleteTaskByKnowledgePoint(knowledgePointId) != null
    }

    suspend fun getTasksBetween(start: Long, end: Long): List<LearningTask> =
        learningTaskDao.getTasksBetween(start, end)

    suspend fun getTasksSince(since: Long): List<LearningTask> =
        learningTaskDao.getTasksSince(since)

    suspend fun getCompletedTasksSince(since: Long): List<LearningTask> =
        learningTaskDao.getCompletedTasksSince(since)

    suspend fun getRecentCompletionRates(startOfDay: Long): List<Float> =
        learningTaskDao.getRecentCompletionRates(startOfDay)

    suspend fun getRecentCompletionRateForKnowledgePoint(knowledgePointId: Long, days: Int): Float {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        return learningTaskDao.getRecentCompletionRate(knowledgePointId, since) ?: 0.5f
    }

    suspend fun updateTaskStatus(taskId: Long, status: LearningTask.CompletionStatus) =
        learningTaskDao.updateTaskStatus(taskId, status)

    suspend fun updateLockStatus(taskId: Long, locked: Boolean) =
        learningTaskDao.updateLockStatus(taskId, locked)

    suspend fun updateRecommendedCount(taskId: Long, count: Int) =
        learningTaskDao.updateRecommendedCount(taskId, count)

    suspend fun insertTask(task: LearningTask): Long = learningTaskDao.insertTask(task)

    suspend fun insertTasks(tasks: List<LearningTask>) = learningTaskDao.insertTasks(tasks)

    suspend fun updateTask(task: LearningTask) = learningTaskDao.updateTask(task)

    suspend fun deleteTask(task: LearningTask) = learningTaskDao.deleteTask(task)

    suspend fun deleteTaskById(id: Long) = learningTaskDao.deleteTaskById(id)

    suspend fun deleteAllTasks() = learningTaskDao.deleteAllTasks()
    
    /**
     * 获取指定学科的历史成绩（基于任务完成情况估算）
     */
    suspend fun getScoreHistoryForSubject(subject: String, days: Int): List<ScoreHistoryItem> {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        val tasks = learningTaskDao.getTasksSince(since)
        
        // 按天分组，计算每日平均能力分作为“成绩”
        return tasks
            .groupBy { task ->
                val calendar = java.util.Calendar.getInstance()
                calendar.timeInMillis = task.createTime
                calendar.set(java.util.Calendar.HOUR_OF_DAY, 0)
                calendar.set(java.util.Calendar.MINUTE, 0)
                calendar.set(java.util.Calendar.SECOND, 0)
                calendar.set(java.util.Calendar.MILLISECOND, 0)
                calendar.timeInMillis
            }
            .mapValues { (_, dayTasks) ->
                // 对于该天的任务，计算相关知识点的能力分平均值
                val knowledgePointIds = dayTasks.map { it.knowledgePointId }.distinct()
                if (knowledgePointIds.isEmpty()) {
                    0f
                } else {
                    // 这里简化处理，实际应该从KnowledgePointAbilityRepository获取
                    // 暂时返回一个估算值
                    70f + (dayTasks.size * 0.5f).coerceAtMost(15f)
                }
            }
            .toList()
            .sortedBy { it.first }
            .map { (timestamp, score) ->
                ScoreHistoryItem(score = score, timestamp = timestamp)
            }
    }
    
    /**
     * 获取最近的任务
     */
    suspend fun getRecentTasks(days: Int): List<com.example.gaokaoaiplanner.data.local.entity.LearningTask> {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        return learningTaskDao.getTasksSince(since)
    }
    
    /**
     * 获取最近的知识点的错误数量
     */
    suspend fun getRecentErrorCountForKnowledgePoint(knowledgePointId: Long, days: Int): Int {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        val tasks = learningTaskDao.getCompletedTasksSince(since)
        return tasks.count { it.knowledgePointId == knowledgePointId && it.completionRate < 0.6f }
    }
    
    /**
     * 【性能优化】批量获取多个知识点的完成率
     * @param knowledgePointIds 知识点ID列表
     * @param days 天数
     * @return Map<knowledgePointId, completionRate>
     */
    suspend fun batchGetRecentCompletionRates(knowledgePointIds: List<Long>, days: Int): Map<Long, Float> {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        val allTasks = learningTaskDao.getTasksSince(since)
        
        // 按知识点分组统计
        val groupedByKp = allTasks.groupBy { it.knowledgePointId }
        
        return knowledgePointIds.associateWith { kpId ->
            val kpTasks = groupedByKp[kpId] ?: emptyList()
            if (kpTasks.isEmpty()) 0.5f else kpTasks.map { it.completionRate }.average().toFloat()
        }
    }
    
    /**
     * 【性能优化】批量获取多个知识点的错误数量
     * @param knowledgePointIds 知识点ID列表
     * @param days 天数
     * @return Map<knowledgePointId, errorCount>
     */
    suspend fun batchGetRecentErrorCounts(knowledgePointIds: List<Long>, days: Int): Map<Long, Int> {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        val completedTasks = learningTaskDao.getCompletedTasksSince(since)
        
        // 按知识点分组统计错误数（完成率 < 60% 视为错误）
        val groupedByKp = completedTasks.groupBy { it.knowledgePointId }
        
        return knowledgePointIds.associateWith { kpId ->
            val kpTasks = groupedByKp[kpId] ?: emptyList()
            kpTasks.count { it.completionRate < 0.6f }
        }
    }
    
    /**
     * 获取指定知识点最近的任务
     */
    suspend fun getRecentTasksForKnowledgePoint(knowledgePointId: Long, limit: Int): List<LearningTask> {
        return learningTaskDao.getTasksByKnowledgePoint(knowledgePointId).first().take(limit)
    }
    
    /**
     * 历史成绩项
     */
    data class ScoreHistoryItem(
        val score: Float,
        val timestamp: Long
    )
}