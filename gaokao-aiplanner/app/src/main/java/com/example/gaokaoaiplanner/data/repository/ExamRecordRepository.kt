package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.ExamRecordDao
import com.example.gaokaoaiplanner.data.local.entity.ExamRecord
import kotlinx.coroutines.flow.Flow

class ExamRecordRepository(
    private val examRecordDao: ExamRecordDao
) {

    fun getAllExamRecords(): Flow<List<ExamRecord>> =
        examRecordDao.getAllExamRecords()

    fun getExamRecordsByProcessedStatus(isProcessed: Boolean): Flow<List<ExamRecord>> =
        examRecordDao.getExamRecordsByProcessedStatus(isProcessed)

    fun getExamRecordsByResult(result: ExamRecord.JudgmentResult): Flow<List<ExamRecord>> =
        examRecordDao.getExamRecordsByResult(result)

    suspend fun getExamRecordById(id: Long): ExamRecord? =
        examRecordDao.getExamRecordById(id)

    suspend fun insertExamRecord(examRecord: ExamRecord): Long =
        examRecordDao.insertExamRecord(examRecord)

    suspend fun updateExamRecord(examRecord: ExamRecord) =
        examRecordDao.updateExamRecord(examRecord)

    suspend fun deleteExamRecord(examRecord: ExamRecord) =
        examRecordDao.deleteExamRecord(examRecord)

    suspend fun deleteExamRecordById(id: Long) =
        examRecordDao.deleteExamRecordById(id)

    suspend fun deleteAllExamRecords() =
        examRecordDao.deleteAllExamRecords()

    suspend fun insertRecords(examRecords: List<ExamRecord>) =
        examRecordDao.insertRecords(examRecords)
}