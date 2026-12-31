package com.example.gaokaoaiplanner.core.ai

import android.content.Context
import android.content.SharedPreferences
import android.util.LruCache
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

object AIDispatcher {

    private const val PREF_NAME = "ai_cooldown"
    private const val COOLDOWN_MINUTES = 5L
    private const val REQUEST_TIMEOUT_SECONDS = 15L

    // 【修复】使用 LruCache 限制大小，避免内存泄漏
    private val modelPerformanceCache = LruCache<String, ModelPerformance>(50)

    // 【修复】请求队列控制 - 使用 Mutex 保证线程安全
    private val aiRequestMutex = Mutex()
    private var isAIRequestInProgress = false

    // AI响应缓存
    private val aiResponseCache = LruCache<String, CachedResponse>(100)

    private lateinit var prefs: SharedPreferences
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)  // 建立连接超时 - 增加到30秒
        .readTimeout(60, TimeUnit.SECONDS)    // 读取响应超时 - 增加到60秒，视觉模型需要更长时间
        .writeTimeout(60, TimeUnit.SECONDS)    // 写入请求超时 - 保持60秒
        .build()

    // 模型性能评估数据类
    data class ModelPerformance(
        val modelName: String,
        val successRate: Float,
        val averageResponseTime: Long,
        val lastUsed: Long
    )

    // 缓存响应数据类
    data class CachedResponse(
        val response: String,
        val timestamp: Long
    )

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    suspend fun requestAIGeneration(
        scene: AIScene,
        contextData: Map<String, Any>
    ): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            // 1. 如果AI建议被关闭，走本地fallback
            if (config?.aiSuggestionEnabled == false) {
                return@withContext PromptBuilder.sanitizeResponse(
                    LocalFallbackProvider.getFallback(scene)
                )
            }

            // 2. 本地AI启用
            if (config?.localModelEnabled == true) {
                // 判断是否应该使用本地推理
                val shouldUseLocal = shouldUseLocalInference(scene, config!!)
                if (shouldUseLocal) {
                    val result = executeLocalInference(scene, contextData)
                    if (result != null) return@withContext PromptBuilder.sanitizeResponse(result)
                    // 本地失败，记录日志，继续走云端（如果允许）
                    android.util.Log.w("AIDispatcher", "Local inference failed, falling back to cloud")
                }
            }

            // 3. 云端API调用
            return@withContext executeCloudInference(scene, contextData)
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "网络请求超时: ${e.message}", e)
            PromptBuilder.sanitizeResponse("网络请求超时，请检查网络连接后重试")
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络IO异常: ${e.message}", e)
            PromptBuilder.sanitizeResponse("网络连接失败，请检查网络设置")
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "AI请求异常: ${e.message}", e)
            PromptBuilder.sanitizeResponse(LocalFallbackProvider.getFallback(scene))
        }
    }
    
    /**
     * 判断是否应该使用本地推理
     */
    private fun shouldUseLocalInference(scene: AIScene, config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig): Boolean {
        val policy = RoutingPolicyManager.determinePolicy(scene, config)
        return RoutingPolicyManager.shouldUseLocalInference(policy)
    }
    
    /**
     * 执行本地推理
     */
    private suspend fun executeLocalInference(
        scene: AIScene, 
        contextData: Map<String, Any>
    ): String? {
        return try {
            val localModelManager = LocalModelManager.getInstance()
            val enabledModels = localModelManager.getEnabledModels().first()
            
            if (enabledModels.isEmpty()) {
                return null
            }
            
            val downloadedEnabledModels = enabledModels.filter { model -> model.isDownloaded }
            if (downloadedEnabledModels.isEmpty()) {
                return null
            }
            
            // 使用第一个可用的本地模型
            val modelToUse = downloadedEnabledModels.first()
            val prompt = PromptBuilder.build(scene, contextData)
            
            val response = localModelManager.runInference(
                modelId = modelToUse.id,
                prompt = prompt,
                maxTokens = 100,
                temperature = 0.7f
            )
            
            if (response.isNotEmpty()) response else null
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "本地模型推理失败: ${e.message}", e)
            null
        }
    }
    
    /**
     * 执行云端推理
     */
    private suspend fun executeCloudInference(
        scene: AIScene, 
        contextData: Map<String, Any>
    ): String {
        val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
        val config = repo.getSystemConfigSync()

        if (isInCooldown(scene)) {
            return PromptBuilder.sanitizeResponse(
                LocalFallbackProvider.getFallback(scene)
            )
        }

        // 生成缓存键
        val cacheKey = generateCacheKey(scene, contextData)
        
        // 检查缓存
        val cachedResponse = getCachedResponse(cacheKey)
        if (cachedResponse != null) {
            return PromptBuilder.sanitizeResponse(cachedResponse)
        }

        // 请求队列控制：使用 Mutex 检查是否有AI请求正在进行
        if (!aiRequestMutex.tryLock()) {
            android.util.Log.w("AIDispatcher", "AI请求正在进行中，跳过")
            return PromptBuilder.sanitizeResponse(
                LocalFallbackProvider.getFallback(scene)
            )
        }

        try {
            // 安全检查：确保必要配置都存在
            val provider = config?.apiProvider
            val apiKey = config?.apiKey
            
            if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                return PromptBuilder.sanitizeResponse(
                    LocalFallbackProvider.getFallback(scene)
                )
            }

            val prompt = PromptBuilder.build(scene, contextData)
            val baseUrl = config?.apiBaseUrl ?: ""

            // 智能模型选择：优先使用用户配置的模型
            val model = if (config?.textModel.isNullOrEmpty()) {
                selectBestModel(scene, "")
            } else {
                config?.textModel ?: "glm-4-flash"
            }

            // 标记AI请求开始
            isAIRequestInProgress = true
            
            // 增加重试机制
            var response = ""
            var success = false
            repeat(2) { attempt ->
                if (success) return@repeat
                try {
                    response = callAPI(provider, apiKey, model, prompt, baseUrl)
                    if (response.isNotEmpty()) {
                        android.util.Log.d("AIDispatcher", "云端推理成功（尝试 ${attempt + 1}/2）")
                        success = true
                    } else {
                        android.util.Log.w("AIDispatcher", "云端推理返回空结果（尝试 ${attempt + 1}/2）")
                        if (attempt < 1) kotlinx.coroutines.delay(2000)
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    android.util.Log.w("AIDispatcher", "云端推理超时（尝试 ${attempt + 1}/2）：${e.message}")
                    if (attempt < 1) kotlinx.coroutines.delay(3000)
                } catch (e: Exception) {
                    android.util.Log.e("AIDispatcher", "云端推理异常：${e.message}", e)
                    // 遇到非超时异常，直接退出
                }
            }
            
            if (response.isNotEmpty()) {
                updateCooldown(scene)
                // 存储到缓存
                cacheResponse(cacheKey, response)
                return PromptBuilder.sanitizeResponse(response)
            } else {
                return PromptBuilder.sanitizeResponse(LocalFallbackProvider.getFallback(scene))
            }
        } finally {
            // 【修复】释放锁并重置标志
            isAIRequestInProgress = false
            aiRequestMutex.unlock()
        }
    }

    private fun callAPI(provider: String, apiKey: String, model: String, prompt: String, baseUrl: String = ""): String {
        val startTime = System.currentTimeMillis()
        
        // 智能路由：根据provider自动选择API
        val result = when {
            // 智谱AI - 使用内置地址
            provider.contains("智谱") -> {
                val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://open.bigmodel.cn/api/paas/v4"
                callZhipuAPI(apiKey, model, prompt, actualBaseUrl)
            }
            // 小米MiMo - 使用内置地址
            provider.contains("小米") || provider.contains("mimo") || provider.contains("MiMo") -> {
                val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://token-plan-cn.xiaomimimo.com/v1"
                callGenericTextAPI(apiKey, model, prompt, actualBaseUrl)
            }
            // 其他提供商 - 必须配置baseUrl
            else -> {
                if (baseUrl.isNotEmpty()) {
                    callGenericTextAPI(apiKey, model, prompt, baseUrl)
                } else {
                    android.util.Log.e("AIDispatcher", "未配置 baseUrl，且不支持的提供商: $provider")
                    ""
                }
            }
        }
        
        val endTime = System.currentTimeMillis()
        val responseTime = endTime - startTime
        
        // 更新模型性能评估缓存
        updateModelPerformance(model, result.isNotEmpty(), responseTime)
        
        return result
    }

    private fun callZhipuAPI(apiKey: String, model: String, prompt: String, baseUrl: String = ""): String {
        return try {
            val url = if (baseUrl.isNotEmpty()) {
                "$baseUrl/chat/completions"
            } else {
                "https://open.bigmodel.cn/api/paas/v4/chat/completions"
            }
            // 标准化模型名称为小写
            val normalizedModel = model.lowercase().ifEmpty { "glm-4-flash" }
            val json = JSONObject().apply {
                put("model", normalizedModel)
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", prompt)
                    })
                })
                put("temperature", 0.7)
                put("max_tokens", 2048)  // 增加max_tokens以防止JSON被截断
            }

            val request = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $apiKey")
                .addHeader("Content-Type", "application/json")
                .post(json.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    android.util.Log.e("AIDispatcher", "API请求失败：HTTP ${response.code}")
                    return ""
                }
                val body = response.body?.string() ?: return ""
                return parseZhipuResponse(body)
            }
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "API请求超时: ${e.message}", e)
            ""
        } catch (e: java.net.UnknownHostException) {
            android.util.Log.e("AIDispatcher", "网络连接失败: ${e.message}", e)
            ""
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络IO异常: ${e.message}", e)
            ""
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "API调用异常: ${e.message}", e)
            ""
        }
    }

    private fun parseZhipuResponse(json: String): String {
        return try {
            android.util.Log.d("AIDispatcher", "开始解析响应，长度: ${json.length}")
            val obj = JSONObject(json)
            val choices = obj.getJSONArray("choices")
            if (choices.length() > 0) {
                val content = choices.getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
                    .trim()
                android.util.Log.d("AIDispatcher", "解析成功，内容长度: ${content.length}")
                content
            } else {
                android.util.Log.e("AIDispatcher", "解析失败：choices数组为空")
                ""
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "解析智谱响应失败: ${e.message}", e)
            android.util.Log.e("AIDispatcher", "原始JSON: ${json.take(200)}...")
            ""
        }
    }

    /**
     * 小米 MiMo 文本 API
     * 使用 OpenAI 兼容格式
     */
    private fun callXiaomiTextAPI(apiKey: String, model: String, prompt: String, baseUrl: String = ""): String {
        val url = if (baseUrl.isNotEmpty()) {
            "$baseUrl/v1/chat/completions"
        } else {
            "https://api.mimo.com/v1/chat/completions"  // 示例地址，需替换为真实地址
        }
        
        val normalizedModel = model.lowercase().ifEmpty { "mimo-v2.5" }
        
        android.util.Log.d("AIDispatcher", "发送小米 MiMo 文本请求：url=$url, model=$normalizedModel")
        
        val json = JSONObject().apply {
            put("model", normalizedModel)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
            put("max_tokens", 2048)
        }
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    android.util.Log.e("AIDispatcher", "小米 MiMo 文本 API 请求失败：HTTP ${response.code}")
                    return ""
                }
                val body = response.body?.string() ?: return ""
                return parseGenericResponse(body)
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "小米 MiMo 文本 API 调用异常: ${e.message}", e)
            ""
        }
    }

    /**
     * 通用 OpenAI 格式文本 API
     * 支持任何兼容 OpenAI 格式的提供商
     */
    private fun callGenericTextAPI(apiKey: String, model: String, prompt: String, baseUrl: String = ""): String {
        val url = if (baseUrl.isNotEmpty()) {
            if (baseUrl.endsWith("/v1/chat/completions") || baseUrl.endsWith("/chat/completions")) {
                baseUrl
            } else if (baseUrl.endsWith("/v1")) {
                "$baseUrl/chat/completions"
            } else {
                "$baseUrl/v1/chat/completions"
            }
        } else {
            android.util.Log.e("AIDispatcher", "未配置 baseUrl，无法调用通用文本 API")
            return ""
        }
        
        android.util.Log.d("AIDispatcher", "发送通用文本请求：url=$url, model=$model")
        
        val json = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
            put("max_tokens", 2048)
        }
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    android.util.Log.e("AIDispatcher", "通用文本 API 请求失败：HTTP ${response.code}")
                    return ""
                }
                val body = response.body?.string() ?: return ""
                return parseGenericResponse(body)
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "通用文本 API 调用异常: ${e.message}", e)
            ""
        }
    }

    private fun isInCooldown(scene: AIScene): Boolean {
        val lastTime = prefs.getLong("cooldown_${scene.name}", 0L)
        val elapsed = System.currentTimeMillis() - lastTime
        return elapsed < TimeUnit.MINUTES.toMillis(COOLDOWN_MINUTES)
    }

    private fun updateCooldown(scene: AIScene) {
        prefs.edit().putLong("cooldown_${scene.name}", System.currentTimeMillis()).apply()
    }

    /**
     * 智能模型选择：基于场景类型和模型性能评估缓存选择最佳模型
     */
    private fun selectBestModel(scene: AIScene, userSelectedModel: String): String {
        // 场景推荐模型映射
        val sceneModelRecommendations = mapOf<AIScene, List<String>>(
            AIScene.EXAM_ANALYSIS to listOf("glm-4.7", "glm-5", "glm-4.6"),
            AIScene.FEW_SHOT_TRACING to listOf("glm-4.7-flash", "glm-4.6", "glm-4-flash"),
            AIScene.DAILY_BRIEFING to listOf("glm-4.7-flash", "glm-4-flash", "glm-4.5-air"),
            AIScene.MORNING_MOTIVATION to listOf("glm-4.7-flash", "glm-4-flash", "glm-4.5-air")
        )

        // 获取场景推荐模型列表
        val recommendedModels = sceneModelRecommendations[scene] ?: listOf("glm-4-flash", "glm-4.5-air")

        // 如果用户选择了模型且在推荐列表中，优先使用
        if (userSelectedModel.isNotEmpty() && recommendedModels.contains(userSelectedModel)) {
            return userSelectedModel
        }

        // 从推荐模型中选择性能最佳的模型
        val bestModel = recommendedModels
            .mapNotNull { modelName -> modelPerformanceCache.get(modelName) }
            .maxByOrNull { performance ->
                // 综合考虑成功率和响应时间
                performance.successRate * 0.7 + (1.0 - performance.averageResponseTime / 10000.0) * 0.3
            }

        return bestModel?.modelName ?: recommendedModels.first()
    }

    /**
     * 更新模型性能评估缓存
     */
    private fun updateModelPerformance(modelName: String, success: Boolean, responseTime: Long) {
        val currentPerformance = modelPerformanceCache.get(modelName)
        val now = System.currentTimeMillis()

        val newPerformance = if (currentPerformance != null) {
            val totalRequests = 10.0f // 滑动窗口大小
            val newSuccessRate = (
                currentPerformance.successRate * (totalRequests - 1) + (if (success) 1.0f else 0.0f)
            ) / totalRequests
            val newResponseTime = (
                currentPerformance.averageResponseTime * (totalRequests - 1) + responseTime
            ) / totalRequests.toLong()

            currentPerformance.copy(
                successRate = newSuccessRate,
                averageResponseTime = newResponseTime.toLong(),
                lastUsed = now
            )
        } else {
            ModelPerformance(
                modelName = modelName,
                successRate = if (success) 1.0f else 0.0f,
                averageResponseTime = responseTime,
                lastUsed = now
            )
        }

        modelPerformanceCache.put(modelName, newPerformance)
    }

    suspend fun requestExamAnalysis(imageBase64: String): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            // 请求队列控制：使用 Mutex 检查是否有AI请求正在进行
            if (!aiRequestMutex.tryLock()) {
                android.util.Log.w("AIDispatcher", "AI请求正在进行中，跳过")
                return@withContext ""
            }

            try {
                // 安全检查：确保必要配置都存在
                val provider = config?.apiProvider
                val apiKey = config?.apiKey
                
                if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                    android.util.Log.e("AIDispatcher", "API配置缺失：provider=$provider, apiKey=${if (apiKey.isNullOrEmpty()) "空" else "已设置"}")
                    return@withContext ""
                }

                val prompt = PromptBuilder.buildExamAnalysisPrompt()
                val model = config?.imageModel ?: config?.textModel ?: "glm-4v"  // 默认使用glm-4v
                val baseUrl = config?.apiBaseUrl ?: ""

                android.util.Log.d("AIDispatcher", "开始调用视觉API：provider=$provider, model=$model, baseUrl=${if (baseUrl.isEmpty()) "默认" else baseUrl}")

                // 重试机制：最多尝试3次（增加重试次数）
                var lastException: Exception? = null
                // 标记AI请求开始
                isAIRequestInProgress = true
                
                repeat(3) { attempt ->
                    try {
                        val result = callVisionAPI(provider, apiKey, model, prompt, imageBase64, baseUrl)
                        if (result.isEmpty()) {
                            android.util.Log.e("AIDispatcher", "视觉API返回空结果，可能是模型不支持或请求格式错误")
                        } else {
                            android.util.Log.d("AIDispatcher", "视觉API调用成功，返回长度：${result.length}")
                        }
                        return@withContext result
                    } catch (e: java.net.SocketTimeoutException) {
                        lastException = e
                        android.util.Log.w("AIDispatcher", "视觉API超时（尝试 ${attempt + 1}/3）：${e.message}")
                        if (attempt < 2) {
                            kotlinx.coroutines.delay(3000L * (attempt + 1)) // 递增等待时间：3秒、6秒
                        }
                    } catch (e: java.io.IOException) {
                        android.util.Log.e("AIDispatcher", "网络IO异常：${e.message}", e)
                        return@withContext ""
                    } catch (e: Exception) {
                        android.util.Log.e("AIDispatcher", "视觉API调用异常：${e.message}", e)
                        return@withContext ""
                    }
                }
                
                android.util.Log.e("AIDispatcher", "视觉API重试失败", lastException)
                ""
            } finally {
                // 【修复】释放锁并重置标志
                isAIRequestInProgress = false
                aiRequestMutex.unlock()
            }
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "网络请求超时: ${e.message}", e)
            ""
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络连接失败: ${e.message}", e)
            ""
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "考试分析异常: ${e.message}", e)
            ""
        }
    }

    data class ConnectionTestResult(
        val success: Boolean,
        val message: String
    )

    suspend fun testConnection(provider: String, apiKey: String, model: String, baseUrl: String = ""): ConnectionTestResult = withContext(Dispatchers.IO) {
        try {
            val testPrompt = "你好，请回复OK"
            val result = when {
                // 智谱AI
                provider.contains("智谱") -> {
                    val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://open.bigmodel.cn/api/paas/v4"
                    testZhipuConnection(apiKey, model, testPrompt, actualBaseUrl)
                }
                // 小米MiMo
                provider.contains("小米") || provider.contains("mimo") || provider.contains("MiMo") -> {
                    val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://token-plan-cn.xiaomimimo.com/v1"
                    testGenericConnection(apiKey, model, testPrompt, actualBaseUrl)
                }
                // 其他厂商 - 需要配置baseUrl
                else -> {
                    if (baseUrl.isNotEmpty()) {
                        testGenericConnection(apiKey, model, testPrompt, baseUrl)
                    } else {
                        ConnectionTestResult(false, "不支持的API厂商或未配置Base URL")
                    }
                }
            }
            result
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "网络请求超时: ${e.message}", e)
            ConnectionTestResult(false, "网络请求超时，请检查网络连接")
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络连接失败: ${e.message}", e)
            ConnectionTestResult(false, "网络连接失败，请检查网络设置")
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "连接测试异常: ${e.message}", e)
            ConnectionTestResult(false, "网络错误：${e.message}")
        }
    }

    suspend fun testVisionConnection(provider: String, apiKey: String, model: String, baseUrl: String = ""): ConnectionTestResult = withContext(Dispatchers.IO) {
        try {
            // 使用一个简单的文本请求测试图像模型连接
            val testPrompt = "请描述这张图片"
            val result = when {
                // 智谱AI
                provider.contains("智谱") -> {
                    val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://open.bigmodel.cn/api/paas/v4"
                    testZhipuVisionConnection(apiKey, model, testPrompt, actualBaseUrl)
                }
                // 小米MiMo
                provider.contains("小米") || provider.contains("mimo") || provider.contains("MiMo") -> {
                    val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://token-plan-cn.xiaomimimo.com/v1"
                    testGenericVisionConnection(apiKey, model, testPrompt, actualBaseUrl)
                }
                // 其他厂商 - 需要配置baseUrl
                else -> {
                    if (baseUrl.isNotEmpty()) {
                        testGenericVisionConnection(apiKey, model, testPrompt, baseUrl)
                    } else {
                        ConnectionTestResult(false, "不支持的API厂商或未配置Base URL")
                    }
                }
            }
            result
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "网络请求超时: ${e.message}", e)
            ConnectionTestResult(false, "网络请求超时，请检查网络连接")
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络连接失败: ${e.message}", e)
            ConnectionTestResult(false, "网络连接失败，请检查网络设置")
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "视觉连接测试异常: ${e.message}", e)
            ConnectionTestResult(false, "网络错误：${e.message}")
        }
    }

    suspend fun fetchAvailableModels(provider: String, apiKey: String, baseUrl: String = ""): List<String> = withContext(Dispatchers.IO) {
        // 智谱等国内厂商不支持动态获取模型列表，直接返回预设
        return@withContext getFallbackModels()
    }

    private fun testZhipuConnection(apiKey: String, model: String, prompt: String, baseUrl: String = ""): ConnectionTestResult {
        val url = if (baseUrl.isNotEmpty()) {
            "$baseUrl/chat/completions"
        } else {
            "https://open.bigmodel.cn/api/paas/v4/chat/completions"
        }
        // 标准化模型名称为小写
        val normalizedModel = model.lowercase().ifEmpty { "glm-4-flash" }
        val json = JSONObject().apply {
            put("model", normalizedModel)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
            put("max_tokens", 10)
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            return when {
                response.isSuccessful -> {
                    val body = response.body?.string() ?: ""
                    val content = parseZhipuResponse(body)
                    if (content.isNotEmpty()) {
                        ConnectionTestResult(true, "API响应正常")
                    } else {
                        ConnectionTestResult(false, "API返回空响应")
                    }
                }
                response.code == 401 -> ConnectionTestResult(false, "API密钥无效")
                response.code == 403 -> ConnectionTestResult(false, "无访问权限")
                response.code == 429 -> ConnectionTestResult(false, "请求过于频繁")
                else -> ConnectionTestResult(false, "HTTP错误：${response.code}")
            }
        }
    }

    private fun testZhipuVisionConnection(apiKey: String, model: String, prompt: String, baseUrl: String = ""): ConnectionTestResult {
        val url = if (baseUrl.isNotEmpty()) {
            "$baseUrl/chat/completions"
        } else {
            "https://open.bigmodel.cn/api/paas/v4/chat/completions"
        }
        // 标准化模型名称为小写，默认使用glm-4v（支持Base64且稳定）
        val normalizedModel = model.lowercase().ifEmpty { "glm-4v" }
        // 使用文本请求测试，不发送实际图片
        val json = JSONObject().apply {
            put("model", normalizedModel)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
            put("max_tokens", 10)
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            return when {
                response.isSuccessful -> {
                    val body = response.body?.string() ?: ""
                    val content = parseZhipuResponse(body)
                    if (content.isNotEmpty()) {
                        ConnectionTestResult(true, "图像模型API响应正常")
                    } else {
                        ConnectionTestResult(false, "API返回空响应")
                    }
                }
                response.code == 401 -> ConnectionTestResult(false, "API密钥无效")
                response.code == 403 -> ConnectionTestResult(false, "无访问权限")
                response.code == 429 -> ConnectionTestResult(false, "请求过于频繁")
                else -> ConnectionTestResult(false, "HTTP错误：${response.code}")
            }
        }
    }

    /**
     * 通用OpenAI格式连接测试（文本）
     */
    private fun testGenericConnection(apiKey: String, model: String, prompt: String, baseUrl: String): ConnectionTestResult {
        val url = if (baseUrl.endsWith("/chat/completions") || baseUrl.endsWith("/v1/chat/completions")) {
            baseUrl
        } else {
            "$baseUrl/chat/completions"
        }
        
        android.util.Log.d("AIDispatcher", "测试通用文本连接：url=$url, model=$model")
        
        val json = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
            put("max_tokens", 50)  // 增加到50，避免回复被截断
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseBody = response.body?.string() ?: ""
            android.util.Log.d("AIDispatcher", "测试响应码: ${response.code}")
            android.util.Log.d("AIDispatcher", "测试响应体: $responseBody")
            
            return when {
                response.isSuccessful -> {
                    val content = parseGenericResponse(responseBody)
                    if (content.isNotEmpty()) {
                        ConnectionTestResult(true, "API响应正常")
                    } else {
                        ConnectionTestResult(false, "API返回空响应，请检查API Key和模型名称")
                    }
                }
                response.code == 401 -> ConnectionTestResult(false, "API密钥无效")
                response.code == 403 -> ConnectionTestResult(false, "无访问权限")
                response.code == 429 -> ConnectionTestResult(false, "请求过于频繁")
                else -> ConnectionTestResult(false, "HTTP错误：${response.code}, 响应: ${responseBody.take(200)}")
            }
        }
    }

    /**
     * 通用OpenAI格式连接测试（视觉）
     */
    private fun testGenericVisionConnection(apiKey: String, model: String, prompt: String, baseUrl: String): ConnectionTestResult {
        val url = if (baseUrl.endsWith("/chat/completions") || baseUrl.endsWith("/v1/chat/completions")) {
            baseUrl
        } else {
            "$baseUrl/chat/completions"
        }
        
        android.util.Log.d("AIDispatcher", "测试通用视觉连接：url=$url, model=$model")
        
        // 使用文本请求测试，不发送实际图片
        val json = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
            put("temperature", 0.7)
            put("max_tokens", 50)  // 增加到50，避免回复被截断
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            return when {
                response.isSuccessful -> {
                    val body = response.body?.string() ?: ""
                    val content = parseGenericResponse(body)
                    if (content.isNotEmpty()) {
                        ConnectionTestResult(true, "图像模型API响应正常")
                    } else {
                        ConnectionTestResult(false, "API返回空响应")
                    }
                }
                response.code == 401 -> ConnectionTestResult(false, "API密钥无效")
                response.code == 403 -> ConnectionTestResult(false, "无访问权限")
                response.code == 429 -> ConnectionTestResult(false, "请求过于频繁")
                else -> ConnectionTestResult(false, "HTTP错误：${response.code}")
            }
        }
    }

    /**
     * 获取预设的模型列表（用于不支持动态获取的厂商）
     * 注意：智谱、月之暗面、百度、阿里等国内厂商均不提供模型列表API
     * 更新时间：2026-04-19，基于智谱官方最新模型列表
     */
    /**
     * 生成缓存键
     */
    private fun generateCacheKey(scene: AIScene, contextData: Map<String, Any>): String {
        return "${scene.name}_${contextData.hashCode()}"
    }

    /**
     * 检查缓存是否有效
     */
    private fun isCacheValid(cachedResponse: CachedResponse): Boolean {
        val sevenDaysInMillis = 7 * 24 * 60 * 60 * 1000L
        return System.currentTimeMillis() - cachedResponse.timestamp < sevenDaysInMillis
    }

    /**
     * 从缓存获取响应
     */
    private fun getCachedResponse(cacheKey: String): String? {
        val cachedResponse = aiResponseCache.get(cacheKey)
        return if (cachedResponse != null && isCacheValid(cachedResponse)) {
            cachedResponse.response
        } else {
            aiResponseCache.remove(cacheKey)
            null
        }
    }

    /**
     * 存储响应到缓存
     */
    private fun cacheResponse(cacheKey: String, response: String) {
        aiResponseCache.put(cacheKey, CachedResponse(response, System.currentTimeMillis()))
        // 清理过期缓存
        cleanupExpiredCache()
    }

    /**
     * 清理过期缓存
     */
    private fun cleanupExpiredCache() {
        // LruCache 自动管理大小，无需手动清理
        // 这里可以添加额外的清理逻辑（如按时间）
    }

    private fun getFallbackModels(): List<String> {
        return listOf(
            // === 智谱 GLM 文本系列 ===
            "glm-5",
            "glm-5-turbo",
            "glm-4.7",
            "glm-4.7-flashx",
            "glm-4.7-flash",
            "glm-4.6",
            "glm-4.5-air",
            "glm-4.5-airx",
            "glm-4-long",
            "glm-4-flashx-250414",
            "glm-z1-rumination-32b-0414",
            
            // === 智谱 GLM 视觉系列 ===
            // 注意：glm-4v-flash不支持Base64，仅支持URL；其他模型支持Base64
            "glm-5v-turbo",
            "glm-4.6v",           // ✅ 推荐：支持Base64，性能好
            "glm-4v-plus-0111",   // ✅ 支持Base64
            "glm-4v",             // ✅ 支持Base64
            "glm-4v-flash",       // ❌ 不支持Base64，仅支持URL
            
            // === 智谱图像生成 ===
            "glm-image",
            "cogview-4",
            "cogview-3-flash",
            
            // === 智谱视频生成 ===
            "cogvideox-flash",
            
            // === 智谱语音系列 ===
            "glm-4-voice",
            "glm-asr",
            "glm-tts",
            
            // === 智谱 OCR ===
            "glm-ocr",
            
            // === 智谱 Embedding ===
            "embedding-2",
            "embedding-3",
            
            // === 月之暗面 Kimi ===
            "moonshot-v1-8k",
            "moonshot-v1-32k",
            "moonshot-v1-128k",
            
            // === 百度文心 ===
            "ernie-bot-4.0",
            "ernie-bot-8k",
            "ernie-bot-turbo",
            
            // === 阿里通义千问 ===
            "qwen-max",
            "qwen-plus",
            "qwen-turbo",
            "qwen-vl-max",
            "qwen-vl-plus"
        )
    }

    private fun callVisionAPI(provider: String, apiKey: String, model: String, prompt: String, imageBase64: String, baseUrl: String = ""): String {
        val startTime = System.currentTimeMillis()
        
        // 智能路由：根据provider自动选择API
        val result = when {
            // 智谱AI - 使用内置地址
            provider.contains("智谱") -> {
                val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://open.bigmodel.cn/api/paas/v4"
                callZhipuVisionAPI(apiKey, model, prompt, imageBase64, actualBaseUrl)
            }
            // 小米MiMo - 使用内置地址
            provider.contains("小米") || provider.contains("mimo") || provider.contains("MiMo") -> {
                val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://token-plan-cn.xiaomimimo.com/v1"
                callGenericVisionAPI(apiKey, model, prompt, imageBase64, actualBaseUrl)
            }
            // 其他提供商 - 必须配置baseUrl
            else -> {
                if (baseUrl.isNotEmpty()) {
                    callGenericVisionAPI(apiKey, model, prompt, imageBase64, baseUrl)
                } else {
                    android.util.Log.e("AIDispatcher", "未配置 baseUrl，且不支持的提供商: $provider")
                    ""
                }
            }
        }
        
        val endTime = System.currentTimeMillis()
        val responseTime = endTime - startTime
        
        // 更新模型性能评估缓存
        updateModelPerformance(model, result.isNotEmpty(), responseTime)
        
        return result
    }

    /**
     * 调用视觉API处理多张图片
     * @param imagesBase64 Base64图片列表（第一张是试卷，第二张是答题卡）
     */
    private fun callVisionAPIWithMultipleImages(
        provider: String, 
        apiKey: String, 
        model: String, 
        prompt: String, 
        imagesBase64: List<String>, 
        baseUrl: String = ""
    ): String {
        val startTime = System.currentTimeMillis()
        
        // 智能路由：根据provider自动选择API
        val result = when {
            // 智谱AI - 使用内置地址
            provider.contains("智谱") -> {
                val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://open.bigmodel.cn/api/paas/v4"
                callZhipuVisionAPIWithMultipleImages(apiKey, model, prompt, imagesBase64, actualBaseUrl)
            }
            // 小米MiMo - 使用内置地址
            provider.contains("小米") || provider.contains("mimo") || provider.contains("MiMo") -> {
                val actualBaseUrl = if (baseUrl.isNotEmpty()) baseUrl else "https://token-plan-cn.xiaomimimo.com/v1"
                callGenericVisionAPIWithMultipleImages(apiKey, model, prompt, imagesBase64, actualBaseUrl)
            }
            // 其他提供商 - 必须配置baseUrl
            else -> {
                if (baseUrl.isNotEmpty()) {
                    callGenericVisionAPIWithMultipleImages(apiKey, model, prompt, imagesBase64, baseUrl)
                } else {
                    android.util.Log.e("AIDispatcher", "未配置 baseUrl，且不支持的提供商: $provider")
                    ""
                }
            }
        }
        
        val endTime = System.currentTimeMillis()
        val responseTime = endTime - startTime
        
        // 更新模型性能评估缓存
        updateModelPerformance(model, result.isNotEmpty(), responseTime)
        
        return result
    }

    private fun callZhipuVisionAPI(apiKey: String, model: String, prompt: String, imageBase64: String, baseUrl: String = ""): String {
        return callZhipuVisionAPIWithMultipleImages(apiKey, model, prompt, listOf(imageBase64), baseUrl)
    }

    /**
     * 智谱视觉API - 支持多张图片
     */
    private fun callZhipuVisionAPIWithMultipleImages(
        apiKey: String, 
        model: String, 
        prompt: String, 
        imagesBase64: List<String>,
        baseUrl: String = ""
    ): String {
        val url = if (baseUrl.isNotEmpty()) {
            "$baseUrl/chat/completions"
        } else {
            "https://open.bigmodel.cn/api/paas/v4/chat/completions"
        }
        
        // 标准化模型名称为小写，默认使用glm-4v（支持Base64且稳定）
        val normalizedModel = model.lowercase().ifEmpty { "glm-4v" }
        
        android.util.Log.d("AIDispatcher", "发送视觉请求：url=$url, model=$normalizedModel, 图片数量=${imagesBase64.size}")
        
        val json = JSONObject().apply {
            put("model", normalizedModel)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", JSONArray().apply {
                        // 添加所有图片
                        imagesBase64.forEachIndexed { index, imageBase64 ->
                            val cleanBase64 = imageBase64
                                .replace("\n", "")
                                .replace("\r", "")
                                .replace(" ", "")
                                .replace("data:image/jpeg;base64,", "")
                                .replace("data:image/png;base64,", "")
                            
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$cleanBase64")
                                })
                            })
                            
                            // 给每张图片添加说明文字
                            val label = when (index) {
                                0 -> "这是原始试卷（包含题目和标准答案）"
                                1 -> "这是学生的手写答题卡（有分数标注）"
                                else -> "第${index + 1}张图片"
                            }
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", label)
                            })
                        }
                        
                        // 最后添加分析指令
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", prompt)
                        })
                    })
                })
            })
            put("temperature", 0.1)
            put("max_tokens", 4096)  // 增加到4096，避免JSON被截断
            put("stream", false)  // 明确指定不使用流式输出
        }
        
        android.util.Log.d("AIDispatcher", "请求JSON: ${json.toString().take(200)}...")
        
        // 打印完整请求体用于调试（仅前500字符）
        val fullJson = json.toString()
        if (fullJson.length > 500) {
            android.util.Log.d("AIDispatcher", "完整请求体(前500字符): ${fullJson.substring(0, 500)}...")
        } else {
            android.util.Log.d("AIDispatcher", "完整请求体: $fullJson")
        }

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errorCode = response.code
                val errorBody = response.body?.string() ?: ""
                android.util.Log.e("AIDispatcher", "视觉API请求失败：HTTP $errorCode")
                android.util.Log.e("AIDispatcher", "错误详情: $errorBody")
                android.util.Log.e("AIDispatcher", "请求模型: $normalizedModel")
                android.util.Log.e("AIDispatcher", "图片数量: ${imagesBase64.size}")
                
                // 根据错误码返回具体信息
                return when (errorCode) {
                    401 -> ""
                    403 -> ""
                    429 -> ""  // 请求过于频繁
                    else -> ""
                }
            }
            
            val body = response.body?.string()
            if (body.isNullOrEmpty()) {
                android.util.Log.e("AIDispatcher", "视觉API返回空响应")
                return ""
            }
            
            // 打印原始响应用于调试
            android.util.Log.d("AIDispatcher", "视觉API原始响应: ${body.take(500)}...")
            android.util.Log.d("AIDispatcher", "视觉API响应成功，解析JSON")
            return parseZhipuResponse(body)
        }
    }

    /**
     * 小米 MiMo 视觉 API
     * 使用 OpenAI 兼容格式
     */
    private fun callXiaomiVisionAPI(apiKey: String, model: String, prompt: String, imageBase64: String, baseUrl: String = ""): String {
        // 小米 MiMo API 地址（需要根据实际文档调整）
        val url = if (baseUrl.isNotEmpty()) {
            "$baseUrl/v1/chat/completions"
        } else {
            "https://api.mimo.com/v1/chat/completions"  // 示例地址，需替换为真实地址
        }
        
        // 标准化模型名称
        val normalizedModel = model.lowercase().ifEmpty { "mimo-v2.5" }
        
        // 清理 Base64 字符串
        val cleanBase64 = imageBase64
            .replace("\n", "")
            .replace("\r", "")
            .replace(" ", "")
            .replace("data:image/jpeg;base64,", "")
            .replace("data:image/png;base64,", "")
        
        android.util.Log.d("AIDispatcher", "发送小米 MiMo 请求：url=$url, model=$normalizedModel")
        
        val json = JSONObject().apply {
            put("model", normalizedModel)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", JSONArray().apply {
                        // 图片内容
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/jpeg;base64,$cleanBase64")
                            })
                        })
                        // 文本内容
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", prompt)
                        })
                    })
                })
            })
            put("temperature", 0.1)
            put("max_tokens", 2048)
        }
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errorCode = response.code
                val errorBody = response.body?.string() ?: ""
                android.util.Log.e("AIDispatcher", "小米 MiMo API 请求失败：HTTP $errorCode")
                android.util.Log.e("AIDispatcher", "错误详情: $errorBody")
                return ""
            }
            
            val body = response.body?.string()
            if (body.isNullOrEmpty()) {
                android.util.Log.e("AIDispatcher", "小米 MiMo API 返回空响应")
                return ""
            }
            
            android.util.Log.d("AIDispatcher", "小米 MiMo API 响应成功")
            return parseGenericResponse(body)  // 使用通用解析
        }
    }

    /**
     * 通用 OpenAI 格式视觉 API
     * 支持任何兼容 OpenAI 格式的提供商
     */
    private fun callGenericVisionAPI(apiKey: String, model: String, prompt: String, imageBase64: String, baseUrl: String = ""): String {
        return callGenericVisionAPIWithMultipleImages(apiKey, model, prompt, listOf(imageBase64), baseUrl)
    }

    /**
     * 通用 OpenAI 格式视觉 API - 支持多张图片
     */
    private fun callGenericVisionAPIWithMultipleImages(
        apiKey: String, 
        model: String, 
        prompt: String, 
        imagesBase64: List<String>,
        baseUrl: String = ""
    ): String {
        val url = if (baseUrl.isNotEmpty()) {
            if (baseUrl.endsWith("/v1/chat/completions") || baseUrl.endsWith("/chat/completions")) {
                baseUrl
            } else if (baseUrl.endsWith("/v1")) {
                "$baseUrl/chat/completions"
            } else {
                "$baseUrl/v1/chat/completions"
            }
        } else {
            android.util.Log.e("AIDispatcher", "未配置 baseUrl，无法调用通用视觉 API")
            return ""
        }
        
        android.util.Log.d("AIDispatcher", "发送通用视觉请求：url=$url, model=$model, 图片数量=${imagesBase64.size}")
        
        val json = JSONObject().apply {
            put("model", model)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", JSONArray().apply {
                        // 添加所有图片
                        imagesBase64.forEachIndexed { index, imageBase64 ->
                            val cleanBase64 = imageBase64
                                .replace("\n", "")
                                .replace("\r", "")
                                .replace(" ", "")
                                .replace("data:image/jpeg;base64,", "")
                                .replace("data:image/png;base64,", "")
                            
                            put(JSONObject().apply {
                                put("type", "image_url")
                                put("image_url", JSONObject().apply {
                                    put("url", "data:image/jpeg;base64,$cleanBase64")
                                })
                            })
                            
                            // 给每张图片添加说明文字
                            val label = when (index) {
                                0 -> "这是原始试卷（包含题目和标准答案）"
                                1 -> "这是学生的手写答题卡（有分数标注）"
                                else -> "第${index + 1}张图片"
                            }
                            put(JSONObject().apply {
                                put("type", "text")
                                put("text", label)
                            })
                        }
                        
                        // 最后添加分析指令
                        put(JSONObject().apply {
                            put("type", "text")
                            put("text", prompt)
                        })
                    })
                })
            })
            put("temperature", 0.1)
            put("max_tokens", 4096)  // 增加到4096，避免JSON被截断
        }
        
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(json.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errorCode = response.code
                val errorBody = response.body?.string() ?: ""
                android.util.Log.e("AIDispatcher", "通用视觉 API 请求失败：HTTP $errorCode")
                android.util.Log.e("AIDispatcher", "错误详情: $errorBody")
                return ""
            }
            
            val body = response.body?.string()
            if (body.isNullOrEmpty()) {
                android.util.Log.e("AIDispatcher", "通用视觉 API 返回空响应")
                return ""
            }
            
            android.util.Log.d("AIDispatcher", "通用视觉 API 响应成功")
            return parseGenericResponse(body)
        }
    }

    /**
     * 解析通用 OpenAI 格式响应
     */
    private fun parseGenericResponse(responseBody: String): String {
        return try {
            val json = JSONObject(responseBody)
            val choices = json.getJSONArray("choices")
            if (choices.length() > 0) {
                val firstChoice = choices.getJSONObject(0)
                val message = firstChoice.getJSONObject("message")
                
                // 优先读取 content，如果为空则尝试 reasoning_content（小米MiMo等模型）
                val content = message.optString("content", "")
                if (content.isNotEmpty()) {
                    return content
                }
                
                // 尝试 reasoning_content
                val reasoningContent = message.optString("reasoning_content", "")
                if (reasoningContent.isNotEmpty()) {
                    android.util.Log.d("AIDispatcher", "使用 reasoning_content 作为回复")
                    return reasoningContent
                }
                
                android.util.Log.e("AIDispatcher", "响应中 content 和 reasoning_content 都为空")
                ""
            } else {
                android.util.Log.e("AIDispatcher", "响应中没有 choices")
                ""
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "解析通用响应失败: ${e.message}")
            ""
        }
    }

    /**
     * 两阶段 AI 调用：OCR 提取 + 文本分析
     * @param imageBase64 图片 Base64
     * @return 结构化分析结果 JSON
     */
    suspend fun analyzeExamWithTwoStage(imageBase64: String): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            // 请求队列控制：使用 Mutex 检查是否有AI请求正在进行
            if (!aiRequestMutex.tryLock()) {
                android.util.Log.w("AIDispatcher", "AI请求正在进行中，跳过")
                return@withContext ""
            }

            val provider = config?.apiProvider
            val apiKey = config?.apiKey
            
            if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                aiRequestMutex.unlock()
                return@withContext ""
            }

            try {
                // 标记AI请求开始
                isAIRequestInProgress = true
            
            // 阶段1：使用视觉模型提取文本（轻量级）
            android.util.Log.d("AIDispatcher", "阶段1：OCR 文本提取")
            val ocrPrompt = "请识别这张试卷图片中的所有题目，包括题号、题目内容、用户答案。只返回纯文本，不要分析。"
            val ocrModel = config?.imageModel ?: "glm-4v-flash"  // 使用快速视觉模型
            
            // 增加重试机制处理阶段1
            var ocrText = ""
            var ocrSuccess = false
            repeat(2) { attempt ->
                if (ocrSuccess) return@repeat
                try {
                    ocrText = callVisionAPI(provider, apiKey, ocrModel, ocrPrompt, imageBase64, config?.apiBaseUrl ?: "")
                    if (ocrText.isNotEmpty()) {
                        ocrSuccess = true
                        android.util.Log.d("AIDispatcher", "阶段1 OCR 成功（尝试 ${attempt + 1}/2）")
                    } else {
                        android.util.Log.w("AIDispatcher", "阶段1 OCR 返回空结果（尝试 ${attempt + 1}/2）")
                        if (attempt < 1) kotlinx.coroutines.delay(2000)
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    android.util.Log.w("AIDispatcher", "阶段1 OCR 超时（尝试 ${attempt + 1}/2）：${e.message}")
                    if (attempt < 1) kotlinx.coroutines.delay(3000)
                } catch (e: Exception) {
                    android.util.Log.e("AIDispatcher", "阶段1 OCR 异常：${e.message}", e)
                    // 遇到非超时异常，直接退出
                }
            }
            
            if (!ocrSuccess || ocrText.isEmpty()) {
                android.util.Log.e("AIDispatcher", "阶段1 OCR 失败，所有重试均无效")
                return@withContext ""
            }
            
            android.util.Log.d("AIDispatcher", "阶段1 完成，提取文本长度: ${ocrText.length}")
            
            // 阶段2：使用文本大模型进行结构化分析
            android.util.Log.d("AIDispatcher", "阶段2：文本结构化分析")
            
            // 构建更明确的Prompt，强调JSON格式
            val analysisPrompt = """
                ${PromptBuilder.buildExamAnalysisPrompt()}
                
                【重要提示】
                以下是OCR识别出的题目文本，请根据这些内容生成JSON数组：
                
                $ocrText
                
                请严格按照上述JSON格式要求输出，不要有任何额外内容。
            """.trimIndent()
            
            val textModel = config?.textModel ?: "glm-4-flash"  // 使用文本模型
            
            // 增加重试机制处理阶段2
            var analysisResult = ""
            var analysisSuccess = false
            repeat(2) { attempt ->
                if (analysisSuccess) return@repeat
                try {
                    analysisResult = callAPI(provider, apiKey, textModel, analysisPrompt, config?.apiBaseUrl ?: "")
                    if (analysisResult.isNotEmpty()) {
                        analysisSuccess = true
                        android.util.Log.d("AIDispatcher", "阶段2 分析成功（尝试 ${attempt + 1}/2）")
                    } else {
                        android.util.Log.w("AIDispatcher", "阶段2 分析返回空结果（尝试 ${attempt + 1}/2）")
                        if (attempt < 1) kotlinx.coroutines.delay(2000)
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    android.util.Log.w("AIDispatcher", "阶段2 分析超时（尝试 ${attempt + 1}/2）：${e.message}")
                    if (attempt < 1) kotlinx.coroutines.delay(3000)
                } catch (e: Exception) {
                    android.util.Log.e("AIDispatcher", "阶段2 分析异常：${e.message}", e)
                    // 遇到非超时异常，直接退出
                }
            }
            
            if (!analysisSuccess || analysisResult.isEmpty()) {
                android.util.Log.e("AIDispatcher", "阶段2 分析失败，所有重试均无效")
                return@withContext ""
            }
            
            android.util.Log.d("AIDispatcher", "阶段2 完成，分析结果长度: ${analysisResult.length}")
            
            return@withContext analysisResult
            } finally {
                // 【修复】释放锁并重置标志
                isAIRequestInProgress = false
                aiRequestMutex.unlock()
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "两阶段分析异常: ${e.message}", e)
            return@withContext ""
        }
    }

    /**
     * 大模型直接分析（模式B）
     * 使用单个大模型一次性完成OCR+分析，不需要两阶段
     * 适用于 MiMo 等大参数模型
     */
    suspend fun callDirectAnalysis(base64Image: String, prompt: String): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            val provider = config?.apiProvider
            val apiKey = config?.apiKey

            if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                android.util.Log.e("AIDispatcher", "API未配置")
                return@withContext ""
            }

            // 使用 withLock 等待锁释放
            aiRequestMutex.withLock {
                try {
                    // 标记AI请求开始
                    isAIRequestInProgress = true

                    // 模式B优先使用配置的大模型
                    val model = config?.imageModel ?: "mimo-v2.5"
                    val baseUrl = config?.apiBaseUrl ?: ""

                    android.util.Log.d("AIDispatcher", "模式B：大模型直接分析，model=$model")

                    // 使用视觉API进行单阶段识别
                    val result = callVisionAPI(provider, apiKey, model, prompt, base64Image, baseUrl)

                    android.util.Log.d("AIDispatcher", "模式B分析完成，结果长度=${result.length}")
                    result
                } finally {
                    // 重置标志
                    isAIRequestInProgress = false
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "模式B分析异常: ${e.message}", e)
            return@withContext ""
        }
    }

    /**
     * 双图分析（试卷 + 答题卡）
     * @param examPaperBase64 原始试卷图片Base64
     * @param answerSheetBase64 手写答题卡图片Base64
     * @param subject 科目
     * @param knowledgePoints 可用知识点列表（JSON数组字符串）
     * @return AI分析结果的JSON字符串
     */
    suspend fun callDualImageAnalysis(
        examPaperBase64: String,
        answerSheetBase64: String,
        subject: String,
        knowledgePoints: String
    ): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            // 请求队列控制：使用 Mutex 检查是否有AI请求正在进行
            if (!aiRequestMutex.tryLock()) {
                android.util.Log.w("AIDispatcher", "AI请求正在进行中，跳过")
                return@withContext ""
            }

            val provider = config?.apiProvider
            val apiKey = config?.apiKey
            
            if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                aiRequestMutex.unlock()
                return@withContext ""
            }

            try {
                // 标记AI请求开始
                isAIRequestInProgress = true
            
            // 构建双图分析Prompt
            val prompt = PromptBuilder.buildDualImageAnalysisPrompt(subject, knowledgePoints)
            
            // 模式B优先使用配置的大模型
            val model = config?.imageModel ?: "mimo-v2.5"
            val baseUrl = config?.apiBaseUrl ?: ""
            
            android.util.Log.d("AIDispatcher", "双图分析：model=$model, subject=$subject")
            
            // 调用视觉API，传入两张图片
            val result = callVisionAPIWithMultipleImages(
                provider, apiKey, model, prompt, 
                listOf(examPaperBase64, answerSheetBase64), 
                baseUrl
            )
            
            android.util.Log.d("AIDispatcher", "双图分析完成，结果长度=${result.length}")
            return@withContext result
            } finally {
                // 释放锁并重置标志
                isAIRequestInProgress = false
                aiRequestMutex.unlock()
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "双图分析异常: ${e.message}", e)
            return@withContext ""
        }
    }

    /**
     * 生成内容：直接调用大模型生成内容
     * @param prompt 提示词
     * @return 生成的内容
     */
    suspend fun generateContent(prompt: String): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            val provider = config?.apiProvider
            val apiKey = config?.apiKey
            
            if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                return@withContext ""
            }

            val model = config?.textModel ?: "glm-4-flash"
            val baseUrl = config?.apiBaseUrl ?: ""
            
            // 增加重试机制
            var response = ""
            var success = false
            repeat(2) { attempt ->
                if (success) return@repeat
                try {
                    response = callAPI(provider, apiKey, model, prompt, baseUrl)
                    if (response.isNotEmpty()) {
                        android.util.Log.d("AIDispatcher", "生成内容成功（尝试 ${attempt + 1}/2）")
                        success = true
                    } else {
                        android.util.Log.w("AIDispatcher", "生成内容返回空结果（尝试 ${attempt + 1}/2）")
                        if (attempt < 1) kotlinx.coroutines.delay(2000)
                    }
                } catch (e: java.net.SocketTimeoutException) {
                    android.util.Log.w("AIDispatcher", "生成内容超时（尝试 ${attempt + 1}/2）：${e.message}")
                    if (attempt < 1) kotlinx.coroutines.delay(3000)
                } catch (e: Exception) {
                    android.util.Log.e("AIDispatcher", "生成内容异常：${e.message}", e)
                    // 遇到非超时异常，直接退出
                }
            }
            
            response
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "网络请求超时: ${e.message}", e)
            ""
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络连接失败: ${e.message}", e)
            ""
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "生成内容失败: ${e.message}", e)
            ""
        }
    }
    
    /**
     * 生成内容，支持少样本知识追踪
     * @param prompt 提示词
     * @param scene AI场景
     * @return 生成的内容
     */
    suspend fun generateContent(prompt: String, scene: AIScene): String {
        return try {
            val response = generateContent(prompt)
            response ?: ""
        } catch (e: java.net.SocketTimeoutException) {
            android.util.Log.e("AIDispatcher", "网络请求超时: ${e.message}", e)
            // 使用本地回退
            LocalFallbackProvider.getFallbackResponse(prompt, scene)
        } catch (e: java.io.IOException) {
            android.util.Log.e("AIDispatcher", "网络连接失败: ${e.message}", e)
            // 使用本地回退
            LocalFallbackProvider.getFallbackResponse(prompt, scene)
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "生成内容失败: ${e.message}", e)
            // 使用本地回退
            LocalFallbackProvider.getFallbackResponse(prompt, scene)
        }
    }

    /**
     * AI全模态模式：直接识别和分析试卷图片
     * 适用于 MiMo 等支持多模态的大模型，一步完成OCR+分析
     * @param imageBase64 图片Base64编码
     * @return JSON数组格式的分析结果
     */
    suspend fun analyzeExamDirect(imageBase64: String): String = withContext(Dispatchers.IO) {
        try {
            val repo = GaokaoAIPlannerApp.instance.systemConfigRepository
            val config = repo.getSystemConfigSync()

            val provider = config?.apiProvider
            val apiKey = config?.apiKey

            if (provider.isNullOrEmpty() || apiKey.isNullOrEmpty()) {
                android.util.Log.e("AIDispatcher", "API未配置")
                return@withContext ""
            }

            // 使用 withLock 等待锁释放
            aiRequestMutex.withLock {
                try {
                    // 标记AI请求开始
                    isAIRequestInProgress = true

                    // AI全模态模式提示词
                    val prompt = """请分析这张试卷图片，识别所有题目信息。

【重要】你必须严格按照以下JSON格式返回，不要有任何解释、分析或额外文字。只返回JSON数组！

JSON格式：
[
  {"questionNumber": "1", "questionType": "选择题", "standardAnswer": "A", "knowledgePoint": "知识点", "difficulty": 2},
  {"questionNumber": "2", "questionType": "填空题", "standardAnswer": "答案内容", "knowledgePoint": "知识点", "difficulty": 3}
]

要求：
1. 识别每道题的题号（只写数字，如"1"、"2"）
2. 判断题目类型（选择题/填空题/解答题/判断题）
3. 提取标准答案
4. 标注考点/知识点
5. 评估难度（1-5，1最简单，5最难）

直接返回JSON数组，不要写任何其他内容！"""

                    // 使用配置的视觉模型
                    val model = config?.imageModel ?: "mimo-v2.5"
                    val baseUrl = config?.apiBaseUrl ?: ""

                    android.util.Log.d("AIDispatcher", "AI全模态模式：直接识别分析，model=$model")

                    // 直接调用视觉API，一步完成识别和分析
                    var result = ""
                    var success = false
                    repeat(2) { attempt ->
                        if (success) return@repeat
                        try {
                            result = callVisionAPI(provider, apiKey, model, prompt, imageBase64, baseUrl)
                            if (result.isNotEmpty()) {
                                android.util.Log.d("AIDispatcher", "AI全模态识别成功（尝试 ${attempt + 1}/2）")
                                success = true
                            } else {
                                android.util.Log.w("AIDispatcher", "AI全模态返回空结果（尝试 ${attempt + 1}/2）")
                                if (attempt < 1) kotlinx.coroutines.delay(2000)
                            }
                        } catch (e: java.net.SocketTimeoutException) {
                            android.util.Log.w("AIDispatcher", "AI全模态超时（尝试 ${attempt + 1}/2）：${e.message}")
                            if (attempt < 1) kotlinx.coroutines.delay(3000)
                        } catch (e: Exception) {
                            android.util.Log.e("AIDispatcher", "AI全模态异常：${e.message}", e)
                        }
                    }

                    result
                } finally {
                    // 重置标志
                    isAIRequestInProgress = false
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("AIDispatcher", "AI全模态模式异常: ${e.message}", e)
            return@withContext ""
        }
    }
}