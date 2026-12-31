package com.example.gaokaoaiplanner.data.local.dao

import androidx.lifecycle.LiveData
import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.MockExamRecord

@Dao
interface MockExamRecordDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: MockExamRecord): Long

    @Update
    suspend fun updateRecord(record: MockExamRecord)

    @Delete
    suspend fun deleteRecord(record: MockExamRecord)

    @Query("SELECT * FROM mock_exam_record ORDER BY examDate DESC")
    fun getAllRecords(): LiveData<List<MockExamRecord>>

    @Query("SELECT * FROM mock_exam_record WHERE subject = :subject ORDER BY examDate DESC")
    fun getRecordsBySubject(subject: String): LiveData<List<MockExamRecord>>

    @Query("SELECT * FROM mock_exam_record WHERE id = :id")
    suspend fun getRecordById(id: Long): MockExamRecord?

    @Query("SELECT * FROM mock_exam_record WHERE subject = :subject ORDER BY examDate DESC LIMIT 2")
    suspend fun getLastTwoRecordsBySubject(subject: String): List<MockExamRecord>

    @Query("SELECT * FROM mock_exam_record ORDER BY examDate DESC LIMIT 2")
    suspend fun getLastTwoRecords(): List<MockExamRecord>

    @Query("SELECT * FROM mock_exam_record ORDER BY examDate DESC")
    suspend fun getAllRecordsSync(): List<MockExamRecord>
}
