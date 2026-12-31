package com.example.gaokaoaiplanner.core.data

import android.content.Context
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.repository.KnowledgePointAbilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

object ExamFrequencyManager {

    private const val PHYSICS_FREQUENCY_FILE = "chongqing_physics_exam_frequency.json"
    private const val MATH_FREQUENCY_FILE = "chongqing_math_exam_frequency.json"
    private const val CHEMISTRY_FREQUENCY_FILE = "chongqing_chemistry_exam_frequency.json"
    private const val BIOLOGY_FREQUENCY_FILE = "chongqing_biology_exam_frequency.json"
    private const val PREFS_NAME = "exam_frequency_prefs"
    private const val KEY_PHYSICS_FREQUENCY_LOADED = "physics_frequency_loaded"
    private const val KEY_MATH_FREQUENCY_LOADED = "math_frequency_loaded"
    private const val KEY_CHEMISTRY_FREQUENCY_LOADED = "chemistry_frequency_loaded"
    private const val KEY_BIOLOGY_FREQUENCY_LOADED = "biology_frequency_loaded"

    /**
     * 加载物理考频数据并更新知识点的考频权重
     */
    suspend fun loadPhysicsExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 只有当考频数据尚未加载时才执行
        if (!prefs.getBoolean(KEY_PHYSICS_FREQUENCY_LOADED, false)) {
            withContext(Dispatchers.IO) {
                try {
                    val frequencyData = loadPhysicsFrequencyFromAssets(context)
                    updatePhysicsKnowledgePointFrequency(frequencyData, kpRepository)
                    prefs.edit().putBoolean(KEY_PHYSICS_FREQUENCY_LOADED, true).apply()
                    android.util.Log.d("ExamFrequencyManager", "物理考频数据加载成功并更新知识点考频")
                } catch (e: Exception) {
                    android.util.Log.e("ExamFrequencyManager", "物理考频数据加载失败: ${e.message}", e)
                }
            }
        }
    }

    /**
     * 加载数学考频数据并更新知识点的考频权重
     */
    suspend fun loadMathExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 只有当考频数据尚未加载时才执行
        if (!prefs.getBoolean(KEY_MATH_FREQUENCY_LOADED, false)) {
            withContext(Dispatchers.IO) {
                try {
                    val frequencyData = loadMathFrequencyFromAssets(context)
                    updateMathKnowledgePointFrequency(frequencyData, kpRepository)
                    prefs.edit().putBoolean(KEY_MATH_FREQUENCY_LOADED, true).apply()
                    android.util.Log.d("ExamFrequencyManager", "数学考频数据加载成功并更新知识点考频")
                } catch (e: Exception) {
                    android.util.Log.e("ExamFrequencyManager", "数学考频数据加载失败: ${e.message}", e)
                }
            }
        }
    }

    /**
     * 加载化学考频数据并更新知识点的考频权重
     */
    suspend fun loadChemistryExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 只有当考频数据尚未加载时才执行
        if (!prefs.getBoolean(KEY_CHEMISTRY_FREQUENCY_LOADED, false)) {
            withContext(Dispatchers.IO) {
                try {
                    val frequencyData = loadChemistryFrequencyFromAssets(context)
                    updateChemistryKnowledgePointFrequency(frequencyData, kpRepository)
                    prefs.edit().putBoolean(KEY_CHEMISTRY_FREQUENCY_LOADED, true).apply()
                    android.util.Log.d("ExamFrequencyManager", "化学考频数据加载成功并更新知识点考频")
                } catch (e: Exception) {
                    android.util.Log.e("ExamFrequencyManager", "化学考频数据加载失败: ${e.message}", e)
                }
            }
        }
    }

    /**
     * 加载生物考频数据并更新知识点的考频权重
     */
    suspend fun loadBiologyExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 只有当考频数据尚未加载时才执行
        if (!prefs.getBoolean(KEY_BIOLOGY_FREQUENCY_LOADED, false)) {
            withContext(Dispatchers.IO) {
                try {
                    val frequencyData = loadBiologyFrequencyFromAssets(context)
                    updateBiologyKnowledgePointFrequency(frequencyData, kpRepository)
                    prefs.edit().putBoolean(KEY_BIOLOGY_FREQUENCY_LOADED, true).apply()
                    android.util.Log.d("ExamFrequencyManager", "生物考频数据加载成功并更新知识点考频")
                } catch (e: Exception) {
                    android.util.Log.e("ExamFrequencyManager", "生物考频数据加载失败: ${e.message}", e)
                }
            }
        }
    }

    /**
     * 从assets加载物理考频数据
     */
    private fun loadPhysicsFrequencyFromAssets(context: Context): JSONObject {
        val inputStream = context.assets.open(PHYSICS_FREQUENCY_FILE)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val jsonString = reader.use { it.readText() }
        return JSONObject(jsonString)
    }

    /**
     * 从assets加载数学考频数据
     */
    private fun loadMathFrequencyFromAssets(context: Context): JSONObject {
        val inputStream = context.assets.open(MATH_FREQUENCY_FILE)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val jsonString = reader.use { it.readText() }
        return JSONObject(jsonString)
    }

    /**
     * 从assets加载化学考频数据
     */
    private fun loadChemistryFrequencyFromAssets(context: Context): JSONObject {
        val inputStream = context.assets.open(CHEMISTRY_FREQUENCY_FILE)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val jsonString = reader.use { it.readText() }
        return JSONObject(jsonString)
    }

    /**
     * 从assets加载生物考频数据
     */
    private fun loadBiologyFrequencyFromAssets(context: Context): JSONObject {
        val inputStream = context.assets.open(BIOLOGY_FREQUENCY_FILE)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val jsonString = reader.use { it.readText() }
        return JSONObject(jsonString)
    }

    /**
     * 更新物理知识点的考频权重
     */
    private suspend fun updatePhysicsKnowledgePointFrequency(
        frequencyData: JSONObject,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        // 获取所有物理知识点
        val allAbilities = kpRepository.getAllAbilitiesSync()
        val physicsAbilities = allAbilities.filter { it.subject == "物理" }
        val entitiesToUpdate = mutableListOf<KnowledgePointAbility>()

        if (frequencyData.has("physics")) {
            val physicsData = frequencyData.getJSONObject("physics")
            
            // 遍历力学、电磁学等板块
            val sections = physicsData.keys()
            while (sections.hasNext()) {
                val sectionName = sections.next()
                val sectionData = physicsData.getJSONObject(sectionName)
                
                // 遍历具体考点
                val knowledgePoints = sectionData.keys()
                while (knowledgePoints.hasNext()) {
                    val kpName = knowledgePoints.next()
                    val kpData = sectionData.getJSONObject(kpName)
                    val frequency = kpData.getInt("frequency")
                    // 根据考频数据文件中的 trend_score 字段设置趋势
                    val trendScore = kpData.optInt("trend_score", 0)
                    val trend = when {
                        trendScore > 0 -> "up"      // 趋势分数>0表示上升
                        trendScore < 0 -> "down"    // 趋势分数<0表示下降
                        else -> "stable"
                    }

                    // 查找对应的知识点并更新考频
                    val matchingKp = physicsAbilities.find { 
                        it.knowledgePoint.contains(kpName) || kpName.contains(it.knowledgePoint)
                    }

                    if (matchingKp != null) {
                        val updatedKp = matchingKp.copy(examFrequency = frequency, examTrend = trend)
                        entitiesToUpdate.add(updatedKp)
                    }
                }
            }
        }

        // 批量更新知识点考频
        if (entitiesToUpdate.isNotEmpty()) {
            kpRepository.updateAbilities(entitiesToUpdate)
        }
    }

    /**
     * 更新数学知识点的考频权重
     */
    private suspend fun updateMathKnowledgePointFrequency(
        frequencyData: JSONObject,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        // 获取所有数学知识点
        val allAbilities = kpRepository.getAllAbilitiesSync()
        val mathAbilities = allAbilities.filter { it.subject == "数学" }
        val entitiesToUpdate = mutableListOf<KnowledgePointAbility>()

        if (frequencyData.has("math")) {
            val mathData = frequencyData.getJSONObject("math")
            
            // 遍历集合与逻辑、函数与导数等板块
            val sections = mathData.keys()
            while (sections.hasNext()) {
                val sectionName = sections.next()
                val sectionData = mathData.getJSONObject(sectionName)
                
                // 遍历具体考点
                val knowledgePoints = sectionData.keys()
                while (knowledgePoints.hasNext()) {
                    val kpName = knowledgePoints.next()
                    val kpData = sectionData.getJSONObject(kpName)
                    val frequency = kpData.getInt("frequency")
                    // 根据考频数据文件中的 trend_score 字段设置趋势
                    val trendScore = kpData.optInt("trend_score", 0)
                    val trend = when {
                        trendScore > 0 -> "up"      // 趋势分数>0表示上升
                        trendScore < 0 -> "down"    // 趋势分数<0表示下降
                        else -> "stable"
                    }

                    // 查找对应的知识点并更新考频
                    val matchingKp = mathAbilities.find { 
                        it.knowledgePoint.contains(kpName) || kpName.contains(it.knowledgePoint)
                    }

                    if (matchingKp != null) {
                        val updatedKp = matchingKp.copy(examFrequency = frequency, examTrend = trend)
                        entitiesToUpdate.add(updatedKp)
                    }
                }
            }
        }

        // 批量更新知识点考频
        if (entitiesToUpdate.isNotEmpty()) {
            kpRepository.updateAbilities(entitiesToUpdate)
        }
    }

    /**
     * 更新化学知识点的考频权重
     */
    private suspend fun updateChemistryKnowledgePointFrequency(
        frequencyData: JSONObject,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        // 获取所有化学知识点
        val allAbilities = kpRepository.getAllAbilitiesSync()
        val chemistryAbilities = allAbilities.filter { it.subject == "化学" }
        val entitiesToUpdate = mutableListOf<KnowledgePointAbility>()

        if (frequencyData.has("chemistry")) {
            val chemistryData = frequencyData.getJSONObject("chemistry")
            
            // 遍历化学基本概念与理论、化学反应原理等板块
            val sections = chemistryData.keys()
            while (sections.hasNext()) {
                val sectionName = sections.next()
                val sectionData = chemistryData.getJSONObject(sectionName)
                
                // 遍历具体考点
                val knowledgePoints = sectionData.keys()
                while (knowledgePoints.hasNext()) {
                    val kpName = knowledgePoints.next()
                    val kpData = sectionData.getJSONObject(kpName)
                    val frequency = kpData.getInt("frequency")
                    // 根据考频数据文件中的 trend_score 字段设置趋势
                    val trendScore = kpData.optInt("trend_score", 0)
                    val trend = when {
                        trendScore > 0 -> "up"      // 趋势分数>0表示上升
                        trendScore < 0 -> "down"    // 趋势分数<0表示下降
                        else -> "stable"
                    }

                    // 查找对应的知识点并更新考频
                    val matchingKp = chemistryAbilities.find { 
                        it.knowledgePoint.contains(kpName) || kpName.contains(it.knowledgePoint)
                    }

                    if (matchingKp != null) {
                        val updatedKp = matchingKp.copy(examFrequency = frequency, examTrend = trend)
                        entitiesToUpdate.add(updatedKp)
                    }
                }
            }
        }

        // 批量更新知识点考频
        if (entitiesToUpdate.isNotEmpty()) {
            kpRepository.updateAbilities(entitiesToUpdate)
        }
    }

    /**
     * 更新生物知识点的考频权重
     */
    private suspend fun updateBiologyKnowledgePointFrequency(
        frequencyData: JSONObject,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        // 获取所有生物知识点
        val allAbilities = kpRepository.getAllAbilitiesSync()
        val biologyAbilities = allAbilities.filter { it.subject == "生物" }
        val entitiesToUpdate = mutableListOf<KnowledgePointAbility>()

        if (frequencyData.has("biology")) {
            val biologyData = frequencyData.getJSONObject("biology")
            
            // 遍历分子与细胞、遗传与进化等板块
            val sections = biologyData.keys()
            while (sections.hasNext()) {
                val sectionName = sections.next()
                val sectionData = biologyData.getJSONObject(sectionName)
                
                // 遍历具体考点
                val knowledgePoints = sectionData.keys()
                while (knowledgePoints.hasNext()) {
                    val kpName = knowledgePoints.next()
                    val kpData = sectionData.getJSONObject(kpName)
                    val frequency = kpData.getInt("frequency")
                    // 根据考频数据文件中的 trend_score 字段设置趋势
                    val trendScore = kpData.optInt("trend_score", 0)
                    val trend = when {
                        trendScore > 0 -> "up"      // 趋势分数>0表示上升
                        trendScore < 0 -> "down"    // 趋势分数<0表示下降
                        else -> "stable"
                    }

                    // 查找对应的知识点并更新考频
                    val matchingKp = biologyAbilities.find { 
                        it.knowledgePoint.contains(kpName) || kpName.contains(it.knowledgePoint)
                    }

                    if (matchingKp != null) {
                        val updatedKp = matchingKp.copy(examFrequency = frequency, examTrend = trend)
                        entitiesToUpdate.add(updatedKp)
                    }
                }
            }
        }

        // 批量更新知识点考频
        if (entitiesToUpdate.isNotEmpty()) {
            kpRepository.updateAbilities(entitiesToUpdate)
        }
    }

    /**
     * 重新加载物理考频数据（用于考频更新时）
     */
    suspend fun reloadPhysicsExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_PHYSICS_FREQUENCY_LOADED, false).apply()
        loadPhysicsExamFrequency(context, kpRepository)
    }

    /**
     * 重新加载数学考频数据（用于考频更新时）
     */
    suspend fun reloadMathExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_MATH_FREQUENCY_LOADED, false).apply()
        loadMathExamFrequency(context, kpRepository)
    }

    /**
     * 重新加载化学考频数据（用于考频更新时）
     */
    suspend fun reloadChemistryExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_CHEMISTRY_FREQUENCY_LOADED, false).apply()
        loadChemistryExamFrequency(context, kpRepository)
    }

    /**
     * 重新加载生物考频数据（用于考频更新时）
     */
    suspend fun reloadBiologyExamFrequency(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_BIOLOGY_FREQUENCY_LOADED, false).apply()
        loadBiologyExamFrequency(context, kpRepository)
    }

    /**
     * 获取物理考频数据，用于UI展示
     */
    suspend fun getPhysicsExamFrequency(context: Context): JSONObject {
        return loadPhysicsFrequencyFromAssets(context)
    }

    /**
     * 获取数学考频数据，用于UI展示
     */
    suspend fun getMathExamFrequency(context: Context): JSONObject {
        return loadMathFrequencyFromAssets(context)
    }

    /**
     * 获取化学考频数据，用于UI展示
     */
    suspend fun getChemistryExamFrequency(context: Context): JSONObject {
        return loadChemistryFrequencyFromAssets(context)
    }

    /**
     * 获取生物考频数据，用于UI展示
     */
    suspend fun getBiologyExamFrequency(context: Context): JSONObject {
        return loadBiologyFrequencyFromAssets(context)
    }
}