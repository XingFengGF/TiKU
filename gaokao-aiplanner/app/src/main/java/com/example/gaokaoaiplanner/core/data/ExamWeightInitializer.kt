package com.example.gaokaoaiplanner.core.data

import android.content.Context
import com.example.gaokaoaiplanner.data.repository.KnowledgePointAbilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.InputStream

/**
 * 重庆考纲分值初始化器
 */
object ExamWeightInitializer {

    private const val PREFS_NAME = "exam_weight_prefs"
    private const val KEY_INITIALIZED = "exam_weight_initialized"

    /**
     * 初始化考纲分值（仅执行一次）
     */
    suspend fun initializeIfNeeded(
        context: Context,
        repository: KnowledgePointAbilityRepository
    ) = withContext(Dispatchers.IO) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_INITIALIZED, false)) {
            return@withContext
        }

        try {
            val inputStream: InputStream = context.assets.open("chongqing_exam_weights.json")
            val jsonString = inputStream.bufferedReader().use { it.readText() }
            val jsonObject = JSONObject(jsonString)
            
            // 读取物理考纲分值
            if (jsonObject.has("physics")) {
                val physicsWeights = jsonObject.getJSONObject("physics")
                updateSubjectWeights(physicsWeights, repository, "物理")
            }
            
            // 读取数学考纲分值
            if (jsonObject.has("math")) {
                val mathWeights = jsonObject.getJSONObject("math")
                updateSubjectWeights(mathWeights, repository, "数学")
            }
            
            // 读取化学考纲分值
            if (jsonObject.has("chemistry")) {
                val chemistryWeights = jsonObject.getJSONObject("chemistry")
                updateSubjectWeights(chemistryWeights, repository, "化学")
            }
            
            // 读取生物考纲分值
            if (jsonObject.has("biology")) {
                val biologyWeights = jsonObject.getJSONObject("biology")
                updateSubjectWeights(biologyWeights, repository, "生物")
            }
            
            // 标记为已初始化
            prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
            
            android.util.Log.d("ExamWeightInitializer", "考纲分值初始化完成")
        } catch (e: Exception) {
            android.util.Log.e("ExamWeightInitializer", "考纲分值初始化失败: ${e.message}", e)
        }
    }

    private suspend fun updateSubjectWeights(
        weightsJson: JSONObject,
        repository: KnowledgePointAbilityRepository,
        subject: String
    ) {
        val categories = weightsJson.keys()
        
        while (categories.hasNext()) {
            val category = categories.next()
            val pointsJson = weightsJson.getJSONObject(category)
            val pointNames = pointsJson.keys()
            
            while (pointNames.hasNext()) {
                val pointName = pointNames.next()
                val weight = pointsJson.getInt(pointName).toFloat()
                
                // 查找匹配的知识点并更新权重
                val knowledgePoints = repository.getAllAbilitiesSync()
                knowledgePoints.forEach { kp ->
                    if (kp.subject == subject && (kp.knowledgePoint.contains(pointName) || pointName.contains(kp.knowledgePoint))) {
                        val updated = kp.copy(examScoreWeight = weight)
                        repository.updateAbility(updated)
                    }
                }
            }
        }
    }
}
