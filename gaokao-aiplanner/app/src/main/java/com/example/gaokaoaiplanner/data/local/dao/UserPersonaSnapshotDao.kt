package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.UserPersonaSnapshot
import kotlinx.coroutines.flow.Flow

@Dao
interface UserPersonaSnapshotDao {

    @Insert
    suspend fun insert(snapshot: UserPersonaSnapshot): Long

    @Update
    suspend fun update(snapshot: UserPersonaSnapshot)

    @Query("SELECT * FROM user_persona_snapshot ORDER BY createTime DESC LIMIT 1")
    suspend fun getLatestSnapshot(): UserPersonaSnapshot?

    @Query("SELECT * FROM user_persona_snapshot ORDER BY createTime DESC LIMIT 1")
    fun observeLatestSnapshot(): Flow<UserPersonaSnapshot?>

    @Query("SELECT * FROM user_persona_snapshot ORDER BY createTime DESC LIMIT :limit")
    suspend fun getRecentSnapshots(limit: Int = 10): List<UserPersonaSnapshot>

    @Query("DELETE FROM user_persona_snapshot WHERE id NOT IN (SELECT id FROM user_persona_snapshot ORDER BY createTime DESC LIMIT :keepCount)")
    suspend fun trimOldSnapshots(keepCount: Int = 30)

    @Query("SELECT COUNT(*) FROM user_persona_snapshot")
    suspend fun getCount(): Int
}
