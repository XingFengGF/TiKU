package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import kotlinx.coroutines.flow.Flow

@Dao
interface WrongQuestionDao {

    @Query("SELECT * FROM wrong_question ORDER BY createTime DESC")
    fun getAllWrongQuestions(): Flow<List<WrongQuestion>>

    @Query("SELECT * FROM wrong_question WHERE examPoint = :examPoint ORDER BY errorCount DESC")
    fun getWrongQuestionsByExamPoint(examPoint: String): Flow<List<WrongQuestion>>

    @Query("SELECT * FROM wrong_question WHERE errorType = :errorType ORDER BY errorCount DESC")
    fun getWrongQuestionsByErrorType(errorType: WrongQuestion.ErrorType): Flow<List<WrongQuestion>>

    @Query("SELECT * FROM wrong_question WHERE id = :id")
    suspend fun getWrongQuestionById(id: Long): WrongQuestion?

    @Query("SELECT * FROM wrong_question WHERE relatedKnowledgePointId = :knowledgePointId ORDER BY errorCount DESC")
    fun getWrongQuestionsByKnowledgePoint(knowledgePointId: Long): Flow<List<WrongQuestion>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWrongQuestion(wrongQuestion: WrongQuestion): Long

    @Update
    suspend fun updateWrongQuestion(wrongQuestion: WrongQuestion)

    @Delete
    suspend fun deleteWrongQuestion(wrongQuestion: WrongQuestion)

    @Query("DELETE FROM wrong_question WHERE id = :id")
    suspend fun deleteWrongQuestionById(id: Long)

    @Query("DELETE FROM wrong_question")
    suspend fun deleteAllWrongQuestions()

    @Query("SELECT * FROM wrong_question WHERE examPoint = :examPoint LIMIT 1")
    suspend fun getWrongQuestionByExamPoint(examPoint: String): WrongQuestion?

    @Query("SELECT * FROM wrong_question WHERE isHighFreq = 1 ORDER BY errorCount DESC")
    fun getHighFreqWrongQuestions(): Flow<List<WrongQuestion>>

    @Query("SELECT * FROM wrong_question ORDER BY createTime DESC")
    suspend fun getAllWrongQuestionsSync(): List<WrongQuestion>

    @Query("SELECT * FROM wrong_question WHERE subject = :subject ORDER BY errorCount DESC")
    suspend fun getWrongQuestionsBySubjectSync(subject: String): List<WrongQuestion>
}