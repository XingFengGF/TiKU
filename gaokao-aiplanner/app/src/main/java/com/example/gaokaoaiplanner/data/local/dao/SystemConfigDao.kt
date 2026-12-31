package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface SystemConfigDao {

    @Query("SELECT * FROM system_config WHERE id = 1")
    fun getSystemConfig(): Flow<SystemConfig?>

    @Query("SELECT * FROM system_config WHERE id = 1")
    suspend fun getSystemConfigSync(): SystemConfig?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateConfig(config: SystemConfig)

    @Update
    suspend fun updateConfig(config: SystemConfig)

    @Query("UPDATE system_config SET apiProvider = :provider, textModel = :textModel, imageModel = :imageModel, apiKey = :apiKey, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateApiConfig(provider: String, textModel: String, imageModel: String, apiKey: String, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET gaokaoDate = :gaokaoDate, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateGaokaoDate(gaokaoDate: Long, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET uiMode = :uiMode, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateUiMode(uiMode: SystemConfig.UIMode, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET userAbilityBaseline = :baseline, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateAbilityBaseline(baseline: Int, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET energyThreshold = :threshold, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateEnergyThreshold(threshold: Int, updateTime: Long = System.currentTimeMillis())
    
    @Query("UPDATE system_config SET timeScene = :timeScene, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateTimeScene(timeScene: SystemConfig.TimeScene, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET dailyTaskLimit = :limit, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateDailyTaskLimit(limit: Int, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET dailyImprovementCap = :cap, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateDailyImprovementCap(cap: Float, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET allowHardProblems = :allow, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateAllowHardProblems(allow: Boolean, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET autoReduceOnLowEnergy = :autoReduce, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateAutoReduceOnLowEnergy(autoReduce: Boolean, updateTime: Long = System.currentTimeMillis())

    @Query("UPDATE system_config SET aiSuggestionEnabled = :enabled, lastUpdateTime = :updateTime WHERE id = 1")
    suspend fun updateAiSuggestionEnabled(enabled: Boolean, updateTime: Long = System.currentTimeMillis())
}
