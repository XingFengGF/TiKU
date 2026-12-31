package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlin.math.exp
import kotlin.math.pow

object AdaptiveTestEngine {

    data class QuestionInfo(
        val questionId: Long,
        val difficulty: Float,  // 题目难度参数 b
        val discrimination: Float,  // 题目区分度参数 a
        val knowledgePointId: Long
    )

    data class AdaptiveResult(
        val recommendedQuestions: List<QuestionInfo>,
        val estimatedAbility: Float,
        val confidence: Float
    )

    /**
     * 基于IRT选择难度匹配的题目
     * @param ability 知识点能力
     * @param availableQuestions 可用题目
     * @param count 题目数量
     * @return 推荐题目列表
     */
    fun selectAdaptiveQuestions(
        ability: KnowledgePointAbility,
        availableQuestions: List<QuestionInfo>,
        count: Int
    ): List<QuestionInfo> {
        // 基于IRT选择信息量最大的题目
        val theta = ability.theta
        
        val scoredQuestions = availableQuestions.map { question ->
            val info = calculateItemInformation(theta, question.difficulty, question.discrimination)
            question to info
        }
        
        // 按信息量降序排序，选择前count个题目
        return scoredQuestions
            .sortedByDescending { it.second }
            .take(count)
            .map { it.first }
    }

    /**
     * 计算题目信息量
     * @param theta 学生能力
     * @param difficulty 题目难度
     * @param discrimination 题目区分度
     * @return 信息量
     */
    private fun calculateItemInformation(
        theta: Float,
        difficulty: Float,
        discrimination: Float
    ): Float {
        val D = 1.7f // IRT参数
        val a = discrimination
        val b = difficulty
        
        val expTerm = exp(D * a * (theta - b))
        val p = expTerm / (1f + expTerm)
        val q = 1f - p
        
        // 信息量公式: I(theta) = (D*a)^2 * p * q
        return (D * a).pow(2) * p * q
    }

    /**
     * 动态调整题量
     * @param ability 知识点能力
     * @param baseQuestionCount 基础题量
     * @return 调整后的题量
     */
    fun adjustQuestionCount(ability: KnowledgePointAbility, baseQuestionCount: Int): Int {
        val masteryProbability = ability.masteryProbability
        
        return when {
            masteryProbability >= 0.85 -> maxOf(5, baseQuestionCount / 2) // 掌握度高，减少题量
            masteryProbability >= 0.7 -> baseQuestionCount // 掌握度中等，保持题量
            else -> baseQuestionCount + 5 // 掌握度低，增加题量
        }
    }

    /**
     * 更新学生能力参数
     * @param ability 知识点能力
     * @param question 题目信息
     * @param isCorrect 是否正确
     * @return 更新后的能力参数
     */
    fun updateAbility(ability: KnowledgePointAbility, question: QuestionInfo, isCorrect: Boolean): Float {
        val D = 1.7f
        val a = question.discrimination
        val b = question.difficulty
        val theta = ability.theta
        
        // 计算似然函数的导数
        val expTerm = exp(D * a * (theta - b))
        val p = expTerm / (1f + expTerm)
        
        val gradient = if (isCorrect) {
            D * a * (1f - p)
        } else {
            -D * a * p
        }
        
        // 梯度上升法更新theta
        val learningRate = 0.1f
        return theta + learningRate * gradient
    }

    /**
     * 计算连续正确题数对题量的影响
     * @param consecutiveCorrect 连续正确题数
     * @param currentQuestionCount 当前题量
     * @return 调整后的题量
     */
    fun adjustQuestionCountByPerformance(consecutiveCorrect: Int, currentQuestionCount: Int): Int {
        return when {
            consecutiveCorrect >= 3 -> maxOf(5, currentQuestionCount - 3) // 连续3题正确，减少题量
            consecutiveCorrect == 0 -> currentQuestionCount + 2 // 连续错误，增加题量
            else -> currentQuestionCount // 保持题量
        }
    }
}