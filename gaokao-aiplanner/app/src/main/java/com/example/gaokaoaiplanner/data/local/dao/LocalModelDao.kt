
package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.LocalModel
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models")
    fun getAllModels(): Flow<List<LocalModel>>

    @Query("SELECT * FROM local_models WHERE isEnabled = 1")
    fun getEnabledModels(): Flow<List<LocalModel>>

    @Query("SELECT * FROM local_models WHERE isDownloaded = 1")
    fun getDownloadedModels(): Flow<List<LocalModel>>

    @Query("SELECT * FROM local_models WHERE id = :id")
    suspend fun getModelById(id: String): LocalModel?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModel(model: LocalModel)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModels(models: List<LocalModel>)

    @Update
    suspend fun updateModel(model: LocalModel)

    @Delete
    suspend fun deleteModel(model: LocalModel)

    @Query("UPDATE local_models SET isEnabled = :enabled WHERE id = :id")
    suspend fun updateModelEnabled(id: String, enabled: Boolean)

    @Query("UPDATE local_models SET isDownloaded = 1, modelPath = :path WHERE id = :id")
    suspend fun markModelDownloaded(id: String, path: String)

    @Query("UPDATE local_models SET lastUsed = :timestamp WHERE id = :id")
    suspend fun updateLastUsed(id: String, timestamp: Long)
}
