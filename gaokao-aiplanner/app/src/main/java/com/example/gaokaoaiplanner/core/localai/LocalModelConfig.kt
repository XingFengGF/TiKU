package com.example.gaokaoaiplanner.core.localai

import com.example.gaokaoaiplanner.data.local.entity.LocalModel

/**
 * 本地模型配置工具类
 */
object LocalModelConfig {
    
    /**
     * 根据设备RAM和模型需求计算性能评级
     */
    fun getPerformanceRating(model: LocalModel, deviceRamGB: Int): String {
        val modelRamMB = model.ramRequirement
        val deviceRamMB = deviceRamGB * 1024
        
        // 计算可用内存比例（假设系统占用30%）
        val availableRamMB = (deviceRamMB * 0.7).toInt()
        val ratio = availableRamMB.toFloat() / modelRamMB
        
        return when {
            ratio >= 2.0 -> "Excellent"  // 充足
            ratio >= 1.5 -> "Good"       // 良好
            ratio >= 1.0 -> "Fair"       // 一般
            else -> "Poor"               // 不足
        }
    }
    
    /**
     * 推荐适合设备的模型
     */
    fun recommendForDevice(deviceRamGB: Int): String {
        return when {
            deviceRamGB >= 8 -> "qwen2-1.5b-instruct-q4_k_m"
            deviceRamGB >= 6 -> "qwen2-0.5b-instruct-q4_k_m"
            else -> "tinyllama-1.1b-chat-v1.0-q4_k_m"
        }
    }
    
    /**
     * 获取推荐理由
     */
    fun getRecommendationReason(modelId: String): String {
        return when (modelId) {
            "qwen2-1.5b-instruct-q4_k_m" -> "该模型在性能和准确度之间取得了良好的平衡，适合大多数设备"
            "qwen2-0.5b-instruct-q4_k_m" -> "该模型体积较小，运行速度快，适合中低配设备"
            "tinyllama-1.1b-chat-v1.0-q4_k_m" -> "该模型非常轻量，适合低配设备或需要快速响应的场景"
            else -> "通用推荐模型"
        }
    }
    
    /**
     * 按推荐顺序排序模型列表
     */
    fun sortModelsByRecommendation(models: List<LocalModel>, recommendedModelId: String): List<LocalModel> {
        return models.sortedBy { model ->
            if (model.id == recommendedModelId) 0 else 1
        }
    }
}
