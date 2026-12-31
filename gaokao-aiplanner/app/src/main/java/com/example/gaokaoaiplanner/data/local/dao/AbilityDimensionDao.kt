package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.AbilityDimension

@Dao
interface AbilityDimensionDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(dimension: AbilityDimension): Long

    @Query("SELECT * FROM ability_dimension WHERE subject = :subject")
    suspend fun getDimensionsBySubject(subject: String): List<AbilityDimension>

    @Query("SELECT * FROM ability_dimension")
    suspend fun getAllDimensions(): List<AbilityDimension>

    @Query("SELECT * FROM ability_dimension WHERE id = :id")
    suspend fun getDimensionById(id: Long): AbilityDimension?

    @Delete
    suspend fun deleteDimension(dimension: AbilityDimension)

    @Query("DELETE FROM ability_dimension")
    suspend fun deleteAllDimensions()
}
