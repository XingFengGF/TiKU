package com.example.gaokaoaiplanner.core.ai

import android.content.Context
import android.content.SharedPreferences
import android.util.Log

/**
 * Token预算管理器
 *
 * 核心职责：
 * 1. 追踪Token消耗
 * 2. 按场景分配预算
 * 3. 防止超量消耗
 * 4. 提供消耗统计
 *
 * 设计考虑：
 * - 轻量级：使用SharedPreferences存储，不增加数据库负担
 * - 保守估算：按字符数×1.5估算Token数（中文约1.5 token/字）
 * - 场景优先级：高价值场景优先分配预算
 */
object TokenBudgetManager {

    private const val TAG = "TokenBudgetManager"
    private const val PREF_NAME = "token_budget"

    // 月度总预算（16亿Token，但这里设一个安全上限）
    private const val MONTHLY_BUDGET = 1_000_000_000L  // 10亿Token安全上限

    // 各场景预算分配比例
    private val SCENE_BUDGET_RATIOS = mapOf(
        "persona" to 0.15f,       // 用户画像 15%
        "error_analysis" to 0.25f, // 错因分析 25%
        "mastery_prediction" to 0.20f, // 掌握率预测 20%
        "learning_path" to 0.15f,  // 学习路径 15%
        "task_enhancement" to 0.10f, // 任务增强 10%
        "score_advisor" to 0.10f,  // 分数预测 10%
        "other" to 0.05f           // 其他 5%
    )

    // 场景日消耗上限（防止单次异常消耗过多）
    private val DAILY_LIMITS = mapOf(
        "persona" to 20_000L,
        "error_analysis" to 50_000L,
        "mastery_prediction" to 30_000L,
        "learning_path" to 20_000L,
        "task_enhancement" to 15_000L,
        "score_advisor" to 15_000L,
        "other" to 10_000L
    )

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    /**
     * 检查是否允许调用AI
     * @param scene 场景名称
     * @param estimatedTokens 预估Token数
     * @return true=允许调用
     */
    fun canAfford(scene: String, estimatedTokens: Long = 5000L): Boolean {
        // Token预算检查已禁用
        return true
    }

    /**
     * 记录Token消耗
     */
    fun recordUsage(scene: String, promptLength: Int, responseLength: Int) {
        val estimatedTokens = ((promptLength + responseLength) * 1.5).toLong()

        val monthlyUsed = getMonthlyUsage()
        val sceneDailyUsed = getSceneDailyUsage(scene)

        prefs.edit()
            .putLong("monthly_used", monthlyUsed + estimatedTokens)
            .putLong("monthly_reset_time", getMonthStart())
            .putLong("daily_${scene}_used", sceneDailyUsed + estimatedTokens)
            .putLong("daily_reset_time", System.currentTimeMillis())
            .apply()

        Log.d(TAG, "Token消耗: 场景=$scene, 约${estimatedTokens}tokens, " +
                "月累计=${monthlyUsed + estimatedTokens}")
    }

    /**
     * 获取月度使用量
     */
    fun getMonthlyUsage(): Long {
        val resetTime = prefs.getLong("monthly_reset_time", 0)
        if (resetTime < getMonthStart()) {
            // 新的月份，重置
            prefs.edit().putLong("monthly_used", 0).apply()
            return 0
        }
        return prefs.getLong("monthly_used", 0)
    }

    /**
     * 获取场景日使用量
     */
    private fun getSceneDailyUsage(scene: String): Long {
        val resetTime = prefs.getLong("daily_reset_time", 0)
        if (resetTime < getDayStart()) {
            // 【修复】新的一天，重置所有场景的计数器，而不仅是当前场景
            val editor = prefs.edit()
            editor.putLong("daily_reset_time", System.currentTimeMillis())
            SCENE_BUDGET_RATIOS.keys.forEach { s ->
                editor.putLong("daily_${s}_used", 0)
            }
            editor.putLong("daily_other_used", 0)
            editor.apply()
            return 0
        }
        return prefs.getLong("daily_${scene}_used", 0)
    }

    /**
     * 获取消耗统计摘要
     */
    fun getUsageSummary(): String {
        val monthlyUsed = getMonthlyUsage()
        val percentage = (monthlyUsed * 100.0 / MONTHLY_BUDGET)
        return "本月已用约${monthlyUsed / 1_000_000}M Token (${"%.2f".format(percentage)}%)"
    }

    private fun getMonthStart(): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    private fun getDayStart(): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}