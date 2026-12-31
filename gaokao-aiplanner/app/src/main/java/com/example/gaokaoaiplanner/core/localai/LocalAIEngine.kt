package com.example.gaokaoaiplanner.core.localai

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.example.gaokaoaiplanner.data.local.entity.LocalModel
import kotlinx.coroutines.*
import java.io.File

class LocalAIEngine(private val context: Context) {
    
    companion object {
        @Volatile private var libraryLoaded = false
        
        init {
            try {
                System.loadLibrary("llama-android")
                libraryLoaded = true
                Log.d("LocalAIEngine", "llama-android library loaded successfully")
            } catch (e: Exception) {
                libraryLoaded = false
                Log.e("LocalAIEngine", "Failed to load llama-android library: ${e.message}")
            }
        }
        
        fun isLibraryLoaded(): Boolean {
            return libraryLoaded
        }
    }
    
    @Volatile private var isModelLoaded = false
    @Volatile private var currentModelPath: String? = null
    @Volatile private var inferenceMetrics = InferenceMetrics()
    
    // Native methods
    private external fun nativeLoadModel(modelPath: String, contextLength: Int): Boolean
    private external fun nativeInfer(prompt: String, maxTokens: Int): String
    private external fun nativeUnloadModel()
    private external fun nativeGetMemoryUsage(): Long
    
    /**
     * 加载模型
     * @param model 本地模型对象
     * @return 是否加载成功
     */
    suspend fun loadModel(model: LocalModel): Boolean = withContext(Dispatchers.IO) {
        try {
            // 检查库是否加载
            if (!isLibraryLoaded()) {
                Log.e("LocalAIEngine", "llama-android library not loaded, cannot load model")
                return@withContext false
            }
            
            val modelPath = model.modelPath
            if (modelPath.isNullOrEmpty() || !File(modelPath).exists()) {
                Log.e("LocalAIEngine", "Model file does not exist: $modelPath")
                return@withContext false
            }
            
            // 检查内存
            if (!checkMemoryRequirements(model)) {
                Log.e("LocalAIEngine", "Insufficient memory for model: ${model.displayName}")
                return@withContext false
            }
            
            // 卸载之前的模型
            if (isModelLoaded) {
                unloadModel()
            }
            
            val startTime = SystemClock.elapsedRealtime()
            val success = nativeLoadModel(modelPath, 2048) // 2048 context length
            val loadTime = SystemClock.elapsedRealtime() - startTime
            
            if (success) {
                isModelLoaded = true
                currentModelPath = modelPath
                inferenceMetrics.recordLoadTime(loadTime)
                Log.d("LocalAIEngine", "Model loaded successfully: ${model.displayName}, load time: $loadTime ms")
            } else {
                Log.e("LocalAIEngine", "Failed to load model: ${model.displayName}")
            }
            
            success
        } catch (e: Exception) {
            Log.e("LocalAIEngine", "Error loading model: ${e.message}")
            false
        }
    }
    
    /**
     * 执行推理
     * @param prompt 输入提示
     * @param maxTokens 最大生成token数
     * @return 推理结果
     */
    suspend fun infer(prompt: String, maxTokens: Int = 128): String? = withContext(Dispatchers.IO) {
        try {
            // 检查库是否加载
            if (!isLibraryLoaded()) {
                Log.e("LocalAIEngine", "llama-android library not loaded, cannot perform inference")
                return@withContext null
            }
            
            if (!isModelLoaded) {
                Log.e("LocalAIEngine", "No model loaded")
                return@withContext null
            }
            
            val startTime = SystemClock.elapsedRealtime()
            
            val result = withTimeoutOrNull(10000L) { // 10秒超时
                nativeInfer(prompt, maxTokens)
            }
            
            val inferenceTime = SystemClock.elapsedRealtime() - startTime
            
            if (result != null) {
                inferenceMetrics.recordInference(inferenceTime, maxTokens)
                Log.d("LocalAIEngine", "Inference completed in $inferenceTime ms, tokens: $maxTokens")
            } else {
                Log.e("LocalAIEngine", "Inference timed out")
            }
            
            result
        } catch (e: Exception) {
            Log.e("LocalAIEngine", "Error during inference: ${e.message}")
            null
        }
    }
    
    /**
     * 卸载模型
     */
    fun unloadModel() {
        try {
            if (isModelLoaded && isLibraryLoaded()) {
                nativeUnloadModel()
                isModelLoaded = false
                currentModelPath = null
                Log.d("LocalAIEngine", "Model unloaded successfully")
            } else if (isModelLoaded) {
                // 库未加载，但模型标记为已加载，重置状态
                isModelLoaded = false
                currentModelPath = null
                Log.d("LocalAIEngine", "Model state reset (library not loaded)")
            }
        } catch (e: Exception) {
            Log.e("LocalAIEngine", "Error unloading model: ${e.message}")
        }
    }
    
    /**
     * 检查内存要求
     */
    private fun checkMemoryRequirements(model: LocalModel): Boolean {
        val requiredRam = model.ramRequirement // MB
        val availableRam = getAvailableMemory()
        
        Log.d("LocalAIEngine", "Available RAM: ${availableRam/1024} MB, Required: ${requiredRam} MB")
        return availableRam >= requiredRam * 1024 * 1024L // 转换为字节
    }
    
    /**
     * 获取可用内存
     */
    private fun getAvailableMemory(): Long {
        val runtime = Runtime.getRuntime()
        return runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())
    }
    
    /**
     * 获取内存使用情况
     */
    fun getMemoryUsage(): Long {
        return try {
            if (isLibraryLoaded()) {
                nativeGetMemoryUsage()
            } else {
                Log.e("LocalAIEngine", "llama-android library not loaded, cannot get memory usage")
                0
            }
        } catch (e: Exception) {
            Log.e("LocalAIEngine", "Error getting memory usage: ${e.message}")
            0
        }
    }
    
    /**
     * 获取推理指标
     */
    fun getInferenceMetrics(): InferenceMetrics {
        return inferenceMetrics
    }
    
    /**
     * 清理资源
     */
    fun close() {
        unloadModel()
    }
    
    /**
     * 检查模型是否已加载
     */
    fun isModelLoaded(): Boolean {
        return isModelLoaded
    }
    
    /**
     * 获取当前加载的模型路径
     */
    fun getCurrentModelPath(): String? {
        return currentModelPath
    }
}