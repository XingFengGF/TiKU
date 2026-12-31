package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.UserDimensionAbility

@Dao
interface UserDimensionAbilityDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(ability: UserDimensionAbility): Long

    @Query("SELECT * FROM user_dimension_ability WHERE dimensionId = :dimensionId")
    suspend fun getByDimensionId(dimensionId: Long): UserDimensionAbility?

    @Query("SELECT * FROM user_dimension_ability")
    suspend fun getAllDimensionAbilities(): List<UserDimensionAbility>

    @Query("DELETE FROM user_dimension_ability WHERE dimensionId = :dimensionId")
    suspend fun deleteByDimensionId(dimensionId: Long)

    @Query("DELETE FROM user_dimension_ability")
    suspend fun deleteAll()
}
