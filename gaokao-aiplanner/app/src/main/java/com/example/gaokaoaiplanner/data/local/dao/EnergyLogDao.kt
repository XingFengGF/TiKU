package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import kotlinx.coroutines.flow.Flow

@Dao
interface EnergyLogDao {

    @Query("SELECT * FROM energy_log ORDER BY timestamp DESC")
    fun getAllEnergyLogs(): Flow<List<EnergyLog>>

    @Query("SELECT * FROM energy_log ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentEnergyLogs(limit: Int = 10): Flow<List<EnergyLog>>

    @Query("SELECT * FROM energy_log WHERE timestamp >= :startTime ORDER BY timestamp DESC")
    fun getEnergyLogsSince(startTime: Long): Flow<List<EnergyLog>>

    @Query("SELECT * FROM energy_log WHERE triggerReason = :reason ORDER BY timestamp DESC")
    fun getEnergyLogsByReason(reason: EnergyLog.TriggerReason): Flow<List<EnergyLog>>

    @Query("SELECT * FROM energy_log ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestEnergyLog(): EnergyLog?

    @Query("SELECT * FROM energy_log WHERE timestamp >= :since ORDER BY timestamp DESC")
    suspend fun getRecentLogs(since: Long): List<EnergyLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnergyLog(energyLog: EnergyLog): Long

    @Delete
    suspend fun deleteEnergyLog(energyLog: EnergyLog)

    @Query("DELETE FROM energy_log")
    suspend fun deleteAllEnergyLogs()
}
