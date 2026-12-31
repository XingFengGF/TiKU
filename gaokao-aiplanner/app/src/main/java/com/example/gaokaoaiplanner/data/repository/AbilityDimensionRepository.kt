package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.AbilityDimensionDao
import com.example.gaokaoaiplanner.data.local.entity.AbilityDimension

class AbilityDimensionRepository(
    private val abilityDimensionDao: AbilityDimensionDao
) {

    suspend fun insert(dimension: AbilityDimension): Long =
        abilityDimensionDao.insert(dimension)

    suspend fun getDimensionsBySubject(subject: String): List<AbilityDimension> =
        abilityDimensionDao.getDimensionsBySubject(subject)

    suspend fun getAllDimensions(): List<AbilityDimension> =
        abilityDimensionDao.getAllDimensions()

    suspend fun getDimensionById(id: Long): AbilityDimension? =
        abilityDimensionDao.getDimensionById(id)

    suspend fun deleteDimension(dimension: AbilityDimension) =
        abilityDimensionDao.deleteDimension(dimension)

    suspend fun deleteAllDimensions() =
        abilityDimensionDao.deleteAllDimensions()
}
