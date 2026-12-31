package com.example.gaokaoaiplanner.core.ai

import com.example.gaokaoaiplanner.data.local.entity.SystemConfig

/**
 * AI路由策略管理器
 * 负责决定何时使用本地模型，何时使用云端API
 */
object RoutingPolicyManager {
    
    /**
     * 路由策略枚举
     */
    enum class RoutingPolicy {
        LOCAL_ONLY,      // 仅使用本地模型
        CLOUD_ONLY,      // 仅使用云端API
        LOCAL_FIRST,     // 优先本地，失败则云端
        CLOUD_FIRST,     // 优先云端，失败则本地
        HYBRID           // 混合模式（根据场景智能选择）
    }
    
    /**
     * 根据场景和配置确定路由策略
     */
    fun determinePolicy(scene: AIScene, config: SystemConfig): RoutingPolicy {
        // 如果启用了仅本地AI模式，强制使用本地
        if (config.localAIOnlyMode) {
            return RoutingPolicy.LOCAL_ONLY
        }
        
        // 如果本地AI未启用，使用云端
        if (!config.localModelEnabled) {
            return RoutingPolicy.CLOUD_ONLY
        }
        
        // 根据场景类型智能选择
        return when (scene) {
            // 简单场景可以使用本地模型
            AIScene.MORNING_MOTIVATION,
            AIScene.DAY_MOTIVATION,
            AIScene.NIGHT_MOTIVATION,
            AIScene.LOW_ENERGY_WARNING,
            AIScene.HIGH_ENERGY_ENCOURAGE -> RoutingPolicy.LOCAL_FIRST
            
            // 复杂分析场景优先云端
            AIScene.EXAM_ANALYSIS,
            AIScene.FEW_SHOT_TRACING -> RoutingPolicy.CLOUD_FIRST
            
            // 日常简报使用混合模式
            AIScene.DAILY_BRIEFING,
            AIScene.RECOVERY_SUGGESTION -> RoutingPolicy.HYBRID
        }
    }
    
    /**
     * 判断是否应该使用本地推理
     */
    fun shouldUseLocalInference(policy: RoutingPolicy): Boolean {
        return when (policy) {
            RoutingPolicy.LOCAL_ONLY -> true
            RoutingPolicy.LOCAL_FIRST -> true
            RoutingPolicy.HYBRID -> true  // 混合模式下可以尝试本地
            RoutingPolicy.CLOUD_ONLY -> false
            RoutingPolicy.CLOUD_FIRST -> false
        }
    }
}
