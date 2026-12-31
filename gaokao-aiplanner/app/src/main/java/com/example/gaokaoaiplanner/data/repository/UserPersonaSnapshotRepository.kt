package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.UserPersonaSnapshotDao
import com.example.gaokaoaiplanner.data.local.entity.UserPersonaSnapshot
import kotlinx.coroutines.flow.Flow

class UserPersonaSnapshotRepository(
    private val dao: UserPersonaSnapshotDao
) {
    fun observeLatest(): Flow<UserPersonaSnapshot?> = dao.observeLatestSnapshot()

    suspend fun getLatestSnapshotSync(): UserPersonaSnapshot? = dao.getLatestSnapshot()

    suspend fun getRecentSnapshots(limit: Int = 10): List<UserPersonaSnapshot> =
        dao.getRecentSnapshots(limit)

    suspend fun insert(snapshot: UserPersonaSnapshot): Long = dao.insert(snapshot)

    suspend fun update(snapshot: UserPersonaSnapshot) = dao.update(snapshot)

    suspend fun trimOldSnapshots(keepCount: Int = UserPersonaSnapshot.MAX_SNAPSHOTS) =
        dao.trimOldSnapshots(keepCount)
}
