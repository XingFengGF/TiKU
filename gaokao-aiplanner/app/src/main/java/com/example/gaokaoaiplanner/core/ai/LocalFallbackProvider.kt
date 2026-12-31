package com.example.gaokaoaiplanner.core.ai

object LocalFallbackProvider {

    private val motivationFallbacks = listOf(
        "每一个清晨都是新的起跑线",
        "今天的努力，是明日考场上的底气",
        "保持节奏，稳步前行",
        "你的坚持，终将美好",
        "专注当下，未来可期"
    )

    private val briefingFallbacks = listOf(
        "今日状态平稳，按计划推进即可",
        "能量充足，可挑战薄弱知识点",
        "保持当前节奏，进步在点滴间",
        "注意劳逸结合，效率更重要",
        "今日适合巩固基础，稳扎稳打"
    )

    private val recoveryFallbacks = listOf(
        "适当休息是为了更好地出发",
        "状态起伏是常态，给自己一点空间",
        "今天减少任务量，调整节奏"
    )

    fun getFallback(scene: AIScene): String {
        return when (scene) {
            AIScene.MORNING_MOTIVATION,
            AIScene.DAY_MOTIVATION,
            AIScene.NIGHT_MOTIVATION,
            AIScene.LOW_ENERGY_WARNING,
            AIScene.HIGH_ENERGY_ENCOURAGE -> motivationFallbacks.random()
            AIScene.DAILY_BRIEFING -> briefingFallbacks.random()
            AIScene.RECOVERY_SUGGESTION -> recoveryFallbacks.random()
            AIScene.EXAM_ANALYSIS -> ""
            AIScene.FEW_SHOT_TRACING -> "基于模考成绩，建议重点关注基础知识巩固。"
        }
    }
    
    /**
     * 获取回退响应，支持少样本知识追踪
     * @param prompt 提示词
     * @param scene AI场景
     * @return 回退响应
     */
    fun getFallbackResponse(prompt: String, scene: AIScene): String {
        return when (scene) {
            AIScene.FEW_SHOT_TRACING -> "基于模考成绩，我们建议您重点关注基础知识的巩固，特别是高频考点。"
            else -> getFallback(scene)
        }
    }
}
