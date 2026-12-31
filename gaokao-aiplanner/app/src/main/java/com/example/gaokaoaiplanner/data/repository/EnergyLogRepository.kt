package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.EnergyLogDao
import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class EnergyLogRepository(
    private val energyLogDao: EnergyLogDao
) {

    fun getAllEnergyLogs(): Flow<List<EnergyLog>> =
        energyLogDao.getAllEnergyLogs()

    fun getRecentEnergyLogs(limit: Int = 10): Flow<List<EnergyLog>> =
        energyLogDao.getRecentEnergyLogs(limit)

    fun getEnergyLogsSince(startTime: Long): Flow<List<EnergyLog>> =
        energyLogDao.getEnergyLogsSince(startTime)

    fun getEnergyLogsByReason(reason: EnergyLog.TriggerReason): Flow<List<EnergyLog>> =
        energyLogDao.getEnergyLogsByReason(reason)

    suspend fun getLatestEnergyLog(): EnergyLog? =
        energyLogDao.getLatestEnergyLog()

    suspend fun insertEnergyLog(energyLog: EnergyLog): Long =
        energyLogDao.insertEnergyLog(energyLog)

    suspend fun deleteEnergyLog(energyLog: EnergyLog) =
        energyLogDao.deleteEnergyLog(energyLog)

    suspend fun deleteAllEnergyLogs() =
        energyLogDao.deleteAllEnergyLogs()

    suspend fun getRecentEnergyValues(days: Int): List<Int> {
        // 【修复】将天数转换为时间戳
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        val logs = energyLogDao.getRecentLogs(since)
        return logs.map { it.energyValue }
    }
    
    /**
     * 获取指定天数的能量日志
     */
    suspend fun getEnergyLogs(days: Int): List<EnergyLog> {
        // 【修复】使用 Long 类型避免整数溢出
        val since = System.currentTimeMillis() - days * 24L * 60 * 60 * 1000
        return energyLogDao.getEnergyLogsSince(since).first()
    }
}
