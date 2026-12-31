package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.ExamRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface ExamRecordDao {

    @Query("SELECT * FROM exam_record ORDER BY uploadTime DESC")
    fun getAllExamRecords(): Flow<List<ExamRecord>>

    @Query("SELECT * FROM exam_record WHERE isProcessed = :isProcessed ORDER BY uploadTime DESC")
    fun getExamRecordsByProcessedStatus(isProcessed: Boolean): Flow<List<ExamRecord>>

    @Query("SELECT * FROM exam_record WHERE judgmentResult = :result ORDER BY uploadTime DESC")
    fun getExamRecordsByResult(result: ExamRecord.JudgmentResult): Flow<List<ExamRecord>>

    @Query("SELECT * FROM exam_record WHERE id = :id")
    suspend fun getExamRecordById(id: Long): ExamRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExamRecord(examRecord: ExamRecord): Long

    @Update
    suspend fun updateExamRecord(examRecord: ExamRecord)

    @Delete
    suspend fun deleteExamRecord(examRecord: ExamRecord)

    @Query("DELETE FROM exam_record WHERE id = :id")
    suspend fun deleteExamRecordById(id: Long)

    @Query("DELETE FROM exam_record")
    suspend fun deleteAllExamRecords()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecords(examRecords: List<ExamRecord>)
}