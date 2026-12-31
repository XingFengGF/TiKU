package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.UserDimensionAbilityDao
import com.example.gaokaoaiplanner.data.local.entity.UserDimensionAbility

class UserDimensionAbilityRepository(
    private val userDimensionAbilityDao: UserDimensionAbilityDao
) {

    suspend fun insertOrUpdate(ability: UserDimensionAbility): Long =
        userDimensionAbilityDao.insertOrUpdate(ability)

    suspend fun getByDimensionId(dimensionId: Long): UserDimensionAbility? =
        userDimensionAbilityDao.getByDimensionId(dimensionId)

    suspend fun getAllDimensionAbilities(): List<UserDimensionAbility> =
        userDimensionAbilityDao.getAllDimensionAbilities()

    suspend fun deleteByDimensionId(dimensionId: Long) =
        userDimensionAbilityDao.deleteByDimensionId(dimensionId)

    suspend fun deleteAll() =
        userDimensionAbilityDao.deleteAll()
}
