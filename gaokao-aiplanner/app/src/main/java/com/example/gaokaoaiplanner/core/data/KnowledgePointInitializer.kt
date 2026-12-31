package com.example.gaokaoaiplanner.core.data

import android.content.Context
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.repository.AbilityDimensionRepository
import com.example.gaokaoaiplanner.data.repository.KnowledgePointAbilityRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.BufferedReader
import java.io.InputStreamReader

object KnowledgePointInitializer {

    private const val PREFS_NAME = "app_prefs"
    private const val KEY_PHYSICS_INITIALIZED = "physics_kp_initialized"
    private const val KEY_MATH_INITIALIZED = "math_kp_initialized"
    private const val KEY_CHEMISTRY_INITIALIZED = "chemistry_kp_initialized"
    private const val KEY_BIOLOGY_INITIALIZED = "biology_kp_initialized"

    suspend fun initializeIfNeeded(
        context: Context,
        kpRepository: KnowledgePointAbilityRepository,
        dimensionRepo: AbilityDimensionRepository? = null
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        
        // 初始化物理知识点
        if (!prefs.getBoolean(KEY_PHYSICS_INITIALIZED, false)) {
            initializeSubject(context, "physics_knowledge_points.json", KEY_PHYSICS_INITIALIZED, kpRepository, dimensionRepo, "物理")
        }
        
        // 初始化数学知识点
        if (!prefs.getBoolean(KEY_MATH_INITIALIZED, false)) {
            initializeSubject(context, "math_knowledge_points.json", KEY_MATH_INITIALIZED, kpRepository, dimensionRepo, "数学")
        }
        
        // 初始化化学知识点
        if (!prefs.getBoolean(KEY_CHEMISTRY_INITIALIZED, false)) {
            initializeSubject(context, "chemistry_knowledge_points.json", KEY_CHEMISTRY_INITIALIZED, kpRepository, dimensionRepo, "化学")
        }
        
        // 初始化生物知识点
        if (!prefs.getBoolean(KEY_BIOLOGY_INITIALIZED, false)) {
            initializeSubject(context, "biology_knowledge_points.json", KEY_BIOLOGY_INITIALIZED, kpRepository, dimensionRepo, "生物")
        }
    }
    
    private suspend fun initializeSubject(
        context: Context,
        fileName: String,
        prefKey: String,
        kpRepository: KnowledgePointAbilityRepository,
        dimensionRepo: AbilityDimensionRepository?,
        subjectName: String
    ) {
        withContext(Dispatchers.IO) {
            try {
                val jsonString = loadJsonFromAssets(context, fileName)
                insertKnowledgePointsFromJson(jsonString, kpRepository, dimensionRepo)
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit().putBoolean(prefKey, true).apply()
                android.util.Log.d("KnowledgePointInitializer", "${subjectName} knowledge points initialized successfully")
            } catch (e: Exception) {
                android.util.Log.e("KnowledgePointInitializer", "${subjectName} knowledge points initialization failed: ${e.message}", e)
            }
        }
    }

    private fun loadJsonFromAssets(context: Context, fileName: String): String {
        val inputStream = context.assets.open(fileName)
        val reader = BufferedReader(InputStreamReader(inputStream))
        return reader.use { it.readText() }
    }

    private suspend fun insertKnowledgePointsFromJson(
        jsonString: String,
        kpRepository: KnowledgePointAbilityRepository,
        dimensionRepo: AbilityDimensionRepository?
    ) {
        val rootArray = JSONArray(jsonString)
        val allEntities = mutableListOf<KnowledgePointAbility>()
        val parentChildRelations = mutableListOf<Pair<String, String>>() // (childKey, parentKey)
        
        // 首先收集所有实体和父子关系
        for (i in 0 until rootArray.length()) {
            val chapterObj = rootArray.getJSONObject(i)
            val subject = chapterObj.getString("subject")
            val chapterEntity = KnowledgePointAbility(
                subject = subject,
                knowledgePoint = chapterObj.getString("knowledgePoint"),
                abilityScore = KnowledgePointAbility.INITIAL_SCORE,
                correctRate = 0.5f,
                timeDecayFactor = 1.0f,
                errorPenaltyFactor = 1.0f,
                examFrequency = 3,
                updateTime = System.currentTimeMillis(),
                parentId = null,
                level = chapterObj.getInt("level"),
                sortOrder = chapterObj.getInt("sortOrder"),
                dimensionId = null,
                importanceFactor = 0.0f
            )
            allEntities.add(chapterEntity)
            val chapterKey = "${subject}_${chapterEntity.knowledgePoint}"
            
            if (chapterObj.has("children")) {
                val childrenArray = chapterObj.getJSONArray("children")
                collectKnowledgePointEntities(childrenArray, chapterKey, subject, allEntities, parentChildRelations, dimensionRepo)
            }
        }
        
        // 批量插入所有实体
        val insertedIds = kpRepository.insertAbilities(allEntities)
        
        // 构建ID映射
        val idMap = mutableMapOf<String, Long>()
        for ((index, entity) in allEntities.withIndex()) {
            val key = "${entity.subject}_${entity.knowledgePoint}"
            idMap[key] = insertedIds[index]
        }
        
        // 更新父子关系
        val entitiesToUpdate = mutableListOf<KnowledgePointAbility>()
        for (entity in allEntities) {
            val entityKey = "${entity.subject}_${entity.knowledgePoint}"
            val parentRelation = parentChildRelations.find { it.first == entityKey }
            if (parentRelation != null) {
                val parentId = idMap[parentRelation.second]
                if (parentId != null) {
                    val updatedEntity = entity.copy(parentId = parentId)
                    entitiesToUpdate.add(updatedEntity)
                }
            }
        }
        
        if (entitiesToUpdate.isNotEmpty()) {
            kpRepository.updateAbilities(entitiesToUpdate)
        }
    }

    private suspend fun collectKnowledgePointEntities(
        jsonArray: JSONArray,
        parentKey: String?,
        subject: String,
        allEntities: MutableList<KnowledgePointAbility>,
        parentChildRelations: MutableList<Pair<String, String>>,
        dimensionRepo: AbilityDimensionRepository?
    ) {
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val knowledgePoint = obj.getString("knowledgePoint")
            val dimensionId = dimensionRepo?.let { inferDimensionId(subject, knowledgePoint, it) }
            
            val entity = KnowledgePointAbility(
                subject = subject,
                knowledgePoint = knowledgePoint,
                abilityScore = KnowledgePointAbility.INITIAL_SCORE,
                correctRate = 0.5f,
                timeDecayFactor = 1.0f,
                errorPenaltyFactor = 1.0f,
                examFrequency = 3,
                updateTime = System.currentTimeMillis(),
                parentId = null, // 暂时设为null，后续通过关系更新
                level = obj.getInt("level"),
                sortOrder = obj.getInt("sortOrder"),
                dimensionId = dimensionId,
                importanceFactor = 0.0f
            )
            allEntities.add(entity)
            val entityKey = "${subject}_${entity.knowledgePoint}"
            
            // 记录父子关系
            if (parentKey != null) {
                parentChildRelations.add(entityKey to parentKey)
            }
            
            if (obj.has("children")) {
                val childrenArray = obj.getJSONArray("children")
                collectKnowledgePointEntities(childrenArray, entityKey, subject, allEntities, parentChildRelations, dimensionRepo)
            }
        }
    }

    /**
     * 根据知识点名称关键词推断维度 ID
     */
    private suspend fun inferDimensionId(
        subject: String,
        knowledgePoint: String,
        dimensionRepo: AbilityDimensionRepository
    ): Long? {
        val dimensions = dimensionRepo.getDimensionsBySubject(subject)
        val kpLower = knowledgePoint.lowercase()

        return when (subject) {
            "物理" -> {
                when {
                    kpLower.contains("图像") || kpLower.contains("图象") ->
                        dimensions.find { it.dimensionName == "图像分析" }?.id
                    kpLower.contains("模型") || kpLower.contains("问题") ->
                        dimensions.find { it.dimensionName == "模型建构" }?.id
                    kpLower.contains("实验") ->
                        dimensions.find { it.dimensionName == "实验探究" }?.id
                    kpLower.contains("数学") || kpLower.contains("向量") || kpLower.contains("微元") ->
                        dimensions.find { it.dimensionName == "数学工具" }?.id
                    kpLower.contains("概念") || kpLower.contains("定律") || kpLower.contains("定义") ->
                        dimensions.find { it.dimensionName == "概念理解" }?.id
                    else ->
                        dimensions.find { it.dimensionName == "规律应用" }?.id
                }
            }
            else -> null
        }
    }
}
