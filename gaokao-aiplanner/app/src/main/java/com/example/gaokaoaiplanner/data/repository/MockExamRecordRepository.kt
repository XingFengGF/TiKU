package com.example.gaokaoaiplanner.data.repository

import androidx.lifecycle.LiveData
import com.example.gaokaoaiplanner.data.local.dao.MockExamRecordDao
import com.example.gaokaoaiplanner.data.local.entity.MockExamRecord

class MockExamRecordRepository(private val dao: MockExamRecordDao) {

    val allRecords: LiveData<List<MockExamRecord>> = dao.getAllRecords()

    fun getRecordsBySubject(subject: String): LiveData<List<MockExamRecord>> {
        return dao.getRecordsBySubject(subject)
    }

    suspend fun insertRecord(record: MockExamRecord): Long {
        return dao.insertRecord(record)
    }

    suspend fun updateRecord(record: MockExamRecord) {
        dao.updateRecord(record)
    }

    suspend fun deleteRecord(record: MockExamRecord) {
        dao.deleteRecord(record)
    }

    suspend fun getRecordById(id: Long): MockExamRecord? {
        return dao.getRecordById(id)
    }

    suspend fun getLastTwoRecordsBySubject(subject: String): List<MockExamRecord> {
        return dao.getLastTwoRecordsBySubject(subject)
    }

    suspend fun getLastTwoRecords(): List<MockExamRecord> {
        return dao.getLastTwoRecords()
    }

    suspend fun getAllRecordsSync(): List<MockExamRecord> {
        return dao.getAllRecordsSync()
    }
}
