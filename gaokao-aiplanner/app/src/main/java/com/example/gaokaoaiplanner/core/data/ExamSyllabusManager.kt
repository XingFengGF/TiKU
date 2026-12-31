package com.example.gaokaoaiplanner.core.data

import android.content.Context
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.repository.KnowledgePointAbilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

object ExamSyllabusManager {

    private const val SYLLABUS_FILE_NAME = "chongqing_exam_weights.json"
    private const val PREFS_NAME = "app_prefs"
    private const val KEY_SYLLABUS_LOADED = "syllabus_loaded"

    /**
     * 加载考纲数据并更新知识点的分值权重
     */
    suspend fun loadSyllabusAndUpdateWeights(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 只有当考纲数据尚未加载时才执行
        if (!prefs.getBoolean(KEY_SYLLABUS_LOADED, false)) {
            withContext(Dispatchers.IO) {
                try {
                    val syllabusData = loadSyllabusFromAssets(context)
                    updateKnowledgePointWeights(syllabusData, kpRepository)
                    prefs.edit().putBoolean(KEY_SYLLABUS_LOADED, true).apply()
                    android.util.Log.d("ExamSyllabusManager", "考纲数据加载成功并更新知识点权重")
                } catch (e: Exception) {
                    android.util.Log.e("ExamSyllabusManager", "考纲数据加载失败: ${e.message}", e)
                }
            }
        }
    }

    /**
     * 从assets加载考纲数据
     */
    private fun loadSyllabusFromAssets(context: Context): JSONObject {
        val inputStream = context.assets.open(SYLLABUS_FILE_NAME)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val jsonString = reader.use { it.readText() }
        return JSONObject(jsonString)
    }

    /**
     * 更新知识点的分值权重
     */
    private suspend fun updateKnowledgePointWeights(
        syllabusData: JSONObject,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        // 获取所有知识点
        val allAbilities = kpRepository.getAllAbilitiesSync()
        val entitiesToUpdate = mutableListOf<KnowledgePointAbility>()

        // 遍历所有学科的考纲数据
        val subjects = syllabusData.keys()
        while (subjects.hasNext()) {
            val subjectKey = subjects.next()
            val subjectData = syllabusData.getJSONObject(subjectKey)
            
            // 确定学科名称
            val subjectName = when (subjectKey) {
                "physics" -> "物理"
                "math" -> "数学"
                "chemistry" -> "化学"
                "biology" -> "生物"
                else -> subjectKey
            }

            // 遍历章节
            val chapters = subjectData.keys()
            while (chapters.hasNext()) {
                val chapterName = chapters.next()
                val chapterData = subjectData.getJSONObject(chapterName)

                // 遍历知识点
                val knowledgePoints = chapterData.keys()
                while (knowledgePoints.hasNext()) {
                    val kpName = knowledgePoints.next()
                    val weight = chapterData.getDouble(kpName).toFloat()

                    // 查找对应的知识点并更新权重
                    val matchingKp = allAbilities.find {
                        it.subject == subjectName && 
                        (it.knowledgePoint.contains(kpName) || kpName.contains(it.knowledgePoint))
                    }

                    if (matchingKp != null) {
                        val updatedKp = matchingKp.copy(examScoreWeight = weight)
                        entitiesToUpdate.add(updatedKp)
                    }
                }
            }
        }

        // 批量更新知识点权重
        if (entitiesToUpdate.isNotEmpty()) {
            kpRepository.updateAbilities(entitiesToUpdate)
        }
    }

    /**
     * 获取指定学科的考纲权重分布
     */
    suspend fun getSyllabusWeightsBySubject(
        context: Context,
        subject: String
    ): Map<String, Float> {
        val syllabusData = loadSyllabusFromAssets(context)
        val subjectKey = when (subject) {
            "物理" -> "physics"
            "数学" -> "math"
            "化学" -> "chemistry"
            "生物" -> "biology"
            else -> subject
        }

        val weightsMap = mutableMapOf<String, Float>()
        if (syllabusData.has(subjectKey)) {
            val subjectData = syllabusData.getJSONObject(subjectKey)
            val chapters = subjectData.keys()
            while (chapters.hasNext()) {
                val chapterName = chapters.next()
                val chapterData = subjectData.getJSONObject(chapterName)
                val knowledgePoints = chapterData.keys()
                while (knowledgePoints.hasNext()) {
                    val kpName = knowledgePoints.next()
                    val weight = chapterData.getDouble(kpName).toFloat()
                    weightsMap[kpName] = weight
                }
            }
        }
        return weightsMap
    }

    /**
     * 重新加载考纲数据（用于考纲更新时）
     */
    suspend fun reloadSyllabus(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SYLLABUS_LOADED, false).apply()
        loadSyllabusAndUpdateWeights(context, kpRepository)
    }
}