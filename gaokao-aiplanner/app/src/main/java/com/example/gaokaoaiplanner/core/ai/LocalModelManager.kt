
package com.example.gaokaoaiplanner.core.ai

import android.content.Context
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.localai.ModelDownloader
import com.example.gaokaoaiplanner.data.local.dao.LocalModelDao
import com.example.gaokaoaiplanner.data.local.entity.LocalModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class LocalModelManager(
    private val context: Context,
    private val localModelDao: LocalModelDao
) {
    private val downloader by lazy {
        ModelDownloader(context)
    }
    
    private val inference by lazy {
        LocalModelInference(context)
    }
    
    fun close() {
        inference.close()
    }
    
    suspend fun initialize() {
        withContext(Dispatchers.IO) {
            val existingModels = localModelDao.getAllModels().first()
            if (existingModels.isEmpty()) {
                insertPresetModels()
            }
        }
    }
    
    private suspend fun insertPresetModels() {
        val presetModels = createPresetModels()
        localModelDao.insertModels(presetModels)
    }
    
    private fun createPresetModels(): List<LocalModel> {
        return listOf(
            LocalModel(
                id = "qwen-3.5-0.6b",
                name = "Qwen3.5-0.6B-Instruct",
                displayName = "通义千问轻量版",
                description = "0.6B 参数，INT4 量化后约 500MB，任意手机流畅运行，中文语义理解同级顶尖",
                modelSize = "500MB",
                modelType = LocalModel.ModelType.QWEN_0_6B,
                downloadUrl = "https://modelscope.cn/api/v1/models/Qwen/Qwen3.5-0.6B-Instruct/repo",
                mirrorSource = LocalModel.MirrorSource.MODEL_SCOPE,
                ramRequirement = 1024,
                cpuRequirement = 2
            ),
            LocalModel(
                id = "minicpm-4.0-0.5b",
                name = "MiniCPM4.0-0.5B",
                displayName = "面壁智能轻量版",
                description = "0.5B 参数，INT4 量化后约 450MB，极致轻量化，基准测试全面超越同级",
                modelSize = "450MB",
                modelType = LocalModel.ModelType.MINICPM_0_5B,
                downloadUrl = "https://modelscope.cn/api/v1/models/OpenBMB/MiniCPM4.0-0.5B/repo",
                mirrorSource = LocalModel.MirrorSource.MODEL_SCOPE,
                ramRequirement = 1024,
                cpuRequirement = 2
            ),
            LocalModel(
                id = "gemma-4-e2b",
                name = "Gemma 4-E2B",
                displayName = "Gemma理科版",
                description = "2B 参数，INT4 量化后约 1.5GB，理科/英文题目理解能力极强，幻觉率极低",
                modelSize = "1.5GB",
                modelType = LocalModel.ModelType.GEMMA_4_E2B,
                downloadUrl = "https://modelscope.cn/api/v1/models/gemma/Gemma-4-E2B/repo",
                mirrorSource = LocalModel.MirrorSource.MODEL_SCOPE,
                ramRequirement = 4096,
                cpuRequirement = 4
            ),
            LocalModel(
                id = "qwen-3.5-2b",
                name = "Qwen3.5-2B-Instruct",
                displayName = "通义千问教育版",
                description = "2B 参数，INT4 量化后约 1.8GB，中文教育场景优化标杆，题目批改、正误判断首选",
                modelSize = "1.8GB",
                modelType = LocalModel.ModelType.QWEN_3_5_2B,
                downloadUrl = "https://modelscope.cn/api/v1/models/Qwen/Qwen3.5-2B-Instruct/repo",
                mirrorSource = LocalModel.MirrorSource.MODEL_SCOPE,
                ramRequirement = 4096,
                cpuRequirement = 4
            ),
            LocalModel(
                id = "minicpm-4.0-2b",
                name = "MiniCPM4.0-2B",
                displayName = "面壁智能均衡版",
                description = "2B 参数，INT4 量化后约 1.7GB，自研推理框架，端侧速度快 5 倍，长文本理解能力突出",
                modelSize = "1.7GB",
                modelType = LocalModel.ModelType.MINICPM_4_0_2B,
                downloadUrl = "https://modelscope.cn/api/v1/models/OpenBMB/MiniCPM4.0-2B/repo",
                mirrorSource = LocalModel.MirrorSource.MODEL_SCOPE,
                ramRequirement = 4096,
                cpuRequirement = 4
            )
        )
    }
    
    fun getAllModels(): Flow<List<LocalModel>> = localModelDao.getAllModels()
    
    fun getEnabledModels(): Flow<List<LocalModel>> = localModelDao.getEnabledModels()
    
    fun getDownloadedModels(): Flow<List<LocalModel>> = localModelDao.getDownloadedModels()
    
    suspend fun downloadModel(modelId: String, progressCallback: (Int, Long, Long) -> Unit = { _, _, _ -> }): Boolean {
        val model = localModelDao.getModelById(modelId) ?: return false
        
        var success = false
        val destinationPath = "${context.filesDir}/models/${model.id}.gguf"
        
        downloader.downloadModel(
            modelId = model.id,
            downloadUrl = model.downloadUrl ?: "",
            destinationPath = destinationPath,
            onProgress = { progress, current, total ->
                progressCallback(progress, current, total)
            },
            onComplete = {
                kotlinx.coroutines.runBlocking {
                    localModelDao.markModelDownloaded(modelId, destinationPath)
                    success = true
                }
            },
            onError = {
                success = false
            }
        )
        
        // 等待下载完成
        while (!success) {
            kotlinx.coroutines.delay(100)
        }
        
        return success
    }
    
    suspend fun enableModel(modelId: String, enabled: Boolean) {
        localModelDao.updateModelEnabled(modelId, enabled)
    }
    
    suspend fun isLocalModelEnabled(): Boolean {
        val config = GaokaoAIPlannerApp.instance.systemConfigRepository.getSystemConfigSync()
        return config?.localModelEnabled ?: false
    }
    
    suspend fun enableLocalModel(enabled: Boolean) {
        GaokaoAIPlannerApp.instance.systemConfigRepository.updateLocalModelEnabled(enabled)
    }
    
    suspend fun runInference(
        modelId: String,
        prompt: String,
        maxTokens: Int = 100,
        temperature: Float = 0.7f
    ): String = withContext(Dispatchers.IO) {
        val model = localModelDao.getModelById(modelId) ?: return@withContext ""
        if (!model.isDownloaded) return@withContext ""
        
        localModelDao.updateLastUsed(modelId, System.currentTimeMillis())
        
        inference.runInference(model, prompt, maxTokens, temperature)
    }
    
    companion object {
        fun getInstance(): LocalModelManager {
            return LocalModelManager(
                GaokaoAIPlannerApp.instance,
                GaokaoAIPlannerApp.instance.database.localModelDao()
            )
        }
    }
}
