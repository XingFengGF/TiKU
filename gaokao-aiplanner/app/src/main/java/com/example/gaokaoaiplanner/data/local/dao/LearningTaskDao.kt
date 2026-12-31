package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import kotlinx.coroutines.flow.Flow

@Dao
interface LearningTaskDao {

    @Query("SELECT * FROM learning_task ORDER BY createTime DESC")
    fun getAllTasks(): Flow<List<LearningTask>>

    @Query("SELECT * FROM learning_task WHERE completionStatus = :status ORDER BY createTime DESC")
    fun getTasksByStatus(status: LearningTask.CompletionStatus): Flow<List<LearningTask>>

    @Query("SELECT * FROM learning_task WHERE knowledgePointId = :knowledgePointId ORDER BY createTime DESC")
    fun getTasksByKnowledgePoint(knowledgePointId: Long): Flow<List<LearningTask>>

    @Query("SELECT * FROM learning_task WHERE id = :id")
    suspend fun getTaskById(id: Long): LearningTask?

    @Query("SELECT * FROM learning_task WHERE taskType = :taskType ORDER BY createTime DESC")
    fun getTasksByType(taskType: LearningTask.TaskType): Flow<List<LearningTask>>

    @Query("SELECT * FROM learning_task WHERE createTime >= :startOfDay ORDER BY createTime DESC")
    suspend fun getTodayTasks(startOfDay: Long): List<LearningTask>

    @Query("""
        SELECT * FROM learning_task 
        WHERE createTime BETWEEN :startOfDay AND :endOfDay 
        ORDER BY 
            CASE completionStatus 
                WHEN 'COMPLETED' THEN 1 
                ELSE 0 
            END ASC,
            createTime ASC
    """)
    suspend fun getTodayActiveTasks(startOfDay: Long, endOfDay: Long): List<LearningTask>

    @Query("SELECT * FROM learning_task WHERE knowledgePointId = :kpId AND completionStatus IN ('PENDING', 'IN_PROGRESS') LIMIT 1")
    suspend fun getIncompleteTaskByKnowledgePoint(kpId: Long): LearningTask?

    @Query("SELECT * FROM learning_task WHERE createTime BETWEEN :start AND :end")
    suspend fun getTasksBetween(start: Long, end: Long): List<LearningTask>

    @Query("SELECT * FROM learning_task WHERE createTime >= :since")
    suspend fun getTasksSince(since: Long): List<LearningTask>

    @Query("SELECT * FROM learning_task WHERE completionStatus = 'COMPLETED' AND createTime >= :since")
    suspend fun getCompletedTasksSince(since: Long): List<LearningTask>

    @Query("SELECT completionRate FROM learning_task WHERE createTime >= :startOfDay ORDER BY createTime DESC")
    suspend fun getRecentCompletionRates(startOfDay: Long): List<Float>

    @Query("SELECT AVG(completionRate) FROM learning_task WHERE knowledgePointId = :knowledgePointId AND createTime >= :since")
    suspend fun getRecentCompletionRate(knowledgePointId: Long, since: Long): Float?

    @Query("UPDATE learning_task SET completionStatus = :status WHERE id = :taskId")
    suspend fun updateTaskStatus(taskId: Long, status: LearningTask.CompletionStatus)

    @Query("UPDATE learning_task SET isLockedByUser = :locked WHERE id = :taskId")
    suspend fun updateLockStatus(taskId: Long, locked: Boolean)

    @Query("UPDATE learning_task SET recommendedQuestionCount = :count WHERE id = :taskId")
    suspend fun updateRecommendedCount(taskId: Long, count: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: LearningTask): Long

    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<LearningTask>)

    @Update
    suspend fun updateTask(task: LearningTask)

    @Delete
    suspend fun deleteTask(task: LearningTask)

    @Query("DELETE FROM learning_task WHERE id = :id")
    suspend fun deleteTaskById(id: Long)

    @Query("DELETE FROM learning_task")
    suspend fun deleteAllTasks()
}