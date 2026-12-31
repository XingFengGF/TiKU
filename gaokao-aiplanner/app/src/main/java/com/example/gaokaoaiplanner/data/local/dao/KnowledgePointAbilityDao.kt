package com.example.gaokaoaiplanner.data.local.dao

import androidx.room.*
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.flow.Flow

@Dao
interface KnowledgePointAbilityDao {

    @Query("SELECT * FROM knowledge_point_ability ORDER BY updateTime DESC")
    fun getAllAbilities(): Flow<List<KnowledgePointAbility>>

    @Query("SELECT * FROM knowledge_point_ability ORDER BY updateTime DESC")
    suspend fun getAllAbilitiesSync(): List<KnowledgePointAbility>

    @Query("SELECT * FROM knowledge_point_ability WHERE subject = :subject ORDER BY abilityScore ASC")
    fun getAbilitiesBySubject(subject: String): Flow<List<KnowledgePointAbility>>

    @Query("SELECT * FROM knowledge_point_ability WHERE id = :id")
    suspend fun getAbilityById(id: Long): KnowledgePointAbility?

    @Query("SELECT * FROM knowledge_point_ability WHERE knowledgePoint = :knowledgePoint LIMIT 1")
    suspend fun getAbilityByKnowledgePoint(knowledgePoint: String): KnowledgePointAbility?

    @Query("SELECT * FROM knowledge_point_ability WHERE abilityScore < :threshold ORDER BY abilityScore ASC")
    fun getWeakAbilities(threshold: Int = 30): Flow<List<KnowledgePointAbility>>

    @Query("SELECT * FROM knowledge_point_ability WHERE subject = :subject ORDER BY examFrequency DESC")
    suspend fun getHighFrequencyPointsBySubject(subject: String): List<KnowledgePointAbility>

    @Query("SELECT * FROM knowledge_point_ability WHERE subject = :subject AND examFrequency >= :minStar")
    suspend fun getKeyPointsBySubject(subject: String, minStar: Int): List<KnowledgePointAbility>

    // 获取指定科目的所有知识点名称列表（用于AI匹配）
    @Query("SELECT DISTINCT knowledgePoint FROM knowledge_point_ability WHERE subject = :subject ORDER BY knowledgePoint")
    suspend fun getKnowledgePointNamesBySubject(subject: String): List<String>

    @Query("SELECT * FROM knowledge_point_ability WHERE subject = :subject")
    suspend fun getAbilitiesBySubjectSync(subject: String): List<KnowledgePointAbility>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAbility(ability: KnowledgePointAbility): Long

    @Insert
    suspend fun insertAndGetId(ability: KnowledgePointAbility): Long

    @Update
    suspend fun updateAbility(ability: KnowledgePointAbility)

    @Delete
    suspend fun deleteAbility(ability: KnowledgePointAbility)

    @Query("DELETE FROM knowledge_point_ability")
    suspend fun deleteAllAbilities()

    // 批量操作方法
    @Transaction
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAbilities(abilities: List<KnowledgePointAbility>): List<Long>

    @Transaction
    @Update
    suspend fun updateAbilities(abilities: List<KnowledgePointAbility>)

    @Transaction
    @Delete
    suspend fun deleteAbilities(abilities: List<KnowledgePointAbility>)
}
