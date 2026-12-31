package com.example.gaokaoaiplanner.core.localai

/**
 * 推理性能监控指标
 */
class InferenceMetrics {
    private var totalInferences = 0
    private var totalInferenceTime = 0L
    private var totalTokens = 0
    private var maxInferenceTime = 0L
    private var minInferenceTime = Long.MAX_VALUE
    private var totalLoadTime = 0L
    private var loadCount = 0
    
    /**
     * 记录推理性能
     */
    fun recordInference(timeMs: Long, tokens: Int) {
        totalInferences++
        totalInferenceTime += timeMs
        totalTokens += tokens
        
        if (timeMs > maxInferenceTime) {
            maxInferenceTime = timeMs
        }
        
        if (timeMs < minInferenceTime) {
            minInferenceTime = timeMs
        }
    }
    
    /**
     * 记录模型加载时间
     */
    fun recordLoadTime(timeMs: Long) {
        totalLoadTime += timeMs
        loadCount++
    }
    
    /**
     * 获取平均推理时间
     */
    fun getAverageInferenceTime(): Long {
        return if (totalInferences > 0) {
            totalInferenceTime / totalInferences
        } else {
            0
        }
    }
    
    /**
     * 获取平均推理速度（tokens/秒）
     */
    fun getAverageTokensPerSecond(): Double {
        if (totalInferenceTime == 0L) return 0.0
        return (totalTokens * 1000.0) / totalInferenceTime
    }
    
    /**
     * 获取最大推理时间
     */
    fun getMaxInferenceTime(): Long {
        return if (maxInferenceTime > 0) maxInferenceTime else 0
    }
    
    /**
     * 获取最小推理时间
     */
    fun getMinInferenceTime(): Long {
        return if (minInferenceTime != Long.MAX_VALUE) minInferenceTime else 0
    }
    
    /**
     * 获取平均模型加载时间
     */
    fun getAverageLoadTime(): Long {
        return if (loadCount > 0) {
            totalLoadTime / loadCount
        } else {
            0
        }
    }
    
    /**
     * 获取总推理次数
     */
    fun getTotalInferences(): Int {
        return totalInferences
    }
    
    /**
     * 重置指标
     */
    fun reset() {
        totalInferences = 0
        totalInferenceTime = 0L
        totalTokens = 0
        maxInferenceTime = 0L
        minInferenceTime = Long.MAX_VALUE
        totalLoadTime = 0L
        loadCount = 0
    }
    
    override fun toString(): String {
        return "InferenceMetrics(" +
            "totalInferences=$totalInferences, " +
            "avgInferenceTime=${getAverageInferenceTime()}ms, " +
            "avgTokensPerSecond=${String.format("%.2f", getAverageTokensPerSecond())}, " +
            "maxInferenceTime=${getMaxInferenceTime()}ms, " +
            "minInferenceTime=${getMinInferenceTime()}ms, " +
            "avgLoadTime=${getAverageLoadTime()}ms" +
            ")"
    }
}