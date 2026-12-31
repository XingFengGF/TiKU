package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.KnowledgePointAbilityDao
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.flow.Flow

class KnowledgePointAbilityRepository(
    private val knowledgePointAbilityDao: KnowledgePointAbilityDao
) {

    fun getAllAbilities(): Flow<List<KnowledgePointAbility>> =
        knowledgePointAbilityDao.getAllAbilities()

    suspend fun getAllAbilitiesSync(): List<KnowledgePointAbility> =
        knowledgePointAbilityDao.getAllAbilitiesSync()

    fun getAbilitiesBySubject(subject: String): Flow<List<KnowledgePointAbility>> =
        knowledgePointAbilityDao.getAbilitiesBySubject(subject)

    suspend fun getAbilityById(id: Long): KnowledgePointAbility? =
        knowledgePointAbilityDao.getAbilityById(id)

    fun getAbilityByIdSync(id: Long): KnowledgePointAbility? {
        // 注意：这个方法不是suspend，不能直接调用DAO的suspend方法
        // 暂时返回null，实际使用时应该使用suspend版本
        return null
    }

    suspend fun getAbilityByKnowledgePoint(knowledgePoint: String): KnowledgePointAbility? =
        knowledgePointAbilityDao.getAbilityByKnowledgePoint(knowledgePoint)

    fun getWeakAbilities(threshold: Int = 30): Flow<List<KnowledgePointAbility>> =
        knowledgePointAbilityDao.getWeakAbilities(threshold)

    suspend fun getHighFrequencyPointsBySubject(subject: String): List<KnowledgePointAbility> =
        knowledgePointAbilityDao.getHighFrequencyPointsBySubject(subject)

    suspend fun getKeyPointsBySubject(subject: String, minStar: Int): List<KnowledgePointAbility> =
        knowledgePointAbilityDao.getKeyPointsBySubject(subject, minStar)

    suspend fun getAbilitiesBySubjectSync(subject: String): List<KnowledgePointAbility> =
        knowledgePointAbilityDao.getAbilitiesBySubjectSync(subject)

    suspend fun insertAbility(ability: KnowledgePointAbility): Long =
        knowledgePointAbilityDao.insertAbility(ability)

    suspend fun insertAndGetId(ability: KnowledgePointAbility): Long =
        knowledgePointAbilityDao.insertAndGetId(ability)

    suspend fun updateAbility(ability: KnowledgePointAbility) =
        knowledgePointAbilityDao.updateAbility(ability)

    suspend fun deleteAbility(ability: KnowledgePointAbility) =
        knowledgePointAbilityDao.deleteAbility(ability)

    suspend fun deleteAllAbilities() =
        knowledgePointAbilityDao.deleteAllAbilities()

    // 批量操作方法
    suspend fun insertAbilities(abilities: List<KnowledgePointAbility>): List<Long> =
        knowledgePointAbilityDao.insertAbilities(abilities)

    suspend fun updateAbilities(abilities: List<KnowledgePointAbility>) =
        knowledgePointAbilityDao.updateAbilities(abilities)

    suspend fun deleteAbilities(abilities: List<KnowledgePointAbility>) =
        knowledgePointAbilityDao.deleteAbilities(abilities)

    suspend fun getAverageAbilityScore(): Float? {
        val abilities = knowledgePointAbilityDao.getAllAbilitiesSync()
        if (abilities.isEmpty()) return null
        return abilities.map { it.abilityScore }.average().toFloat()
    }

    suspend fun getWeakestPoints(count: Int): List<KnowledgePointAbility> {
        val abilities = knowledgePointAbilityDao.getAllAbilitiesSync()
        return abilities.sortedBy { it.abilityScore }.take(count)
    }

    /**
     * 【修复】标记知识点为平台期
     */
    suspend fun markAsPlateau(knowledgePointId: Long) {
        val ability = knowledgePointAbilityDao.getAbilityById(knowledgePointId) ?: return
        val updatedAbility = ability.copy(isPlateau = true)
        knowledgePointAbilityDao.updateAbility(updatedAbility)
    }
}
