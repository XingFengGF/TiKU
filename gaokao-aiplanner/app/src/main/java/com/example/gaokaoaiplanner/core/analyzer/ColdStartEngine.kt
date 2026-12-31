package com.example.gaokaoaiplanner.core.analyzer

import android.content.Context
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

object ColdStartEngine {

    data class AbilityProfile(
        val knowledgePoint: String,
        val initialMastery: Float,
        val confidenceInterval: Pair<Float, Float>,
        val recommendedAction: String
    )

    data class AssessmentResult(
        val profiles: List<AbilityProfile>,
        val averageMastery: Float,
        val weakPoints: List<AbilityProfile>,
        val strongPoints: List<AbilityProfile>
    )

    private const val POPULATION_PRIORS_FILE = "population_priors.json"

    /**
     * 建立冷启动能力画像
     * @param context 上下文
     * @param assessmentAnswers 摸底测试答案
     * @param examScore 模考成绩（可选）
     * @return 能力画像
     */
    suspend fun buildAbilityProfile(
        context: Context,
        assessmentAnswers: Map<Long, Boolean>? = null,
        examScore: Map<String, Float>? = null
    ): AssessmentResult = withContext(Dispatchers.IO) {
        val populationPriors = loadPopulationPriors(context)
        val knowledgePoints = loadKnowledgePoints()
        
        val profiles = mutableListOf<AbilityProfile>()
        
        // 处理模考成绩
        if (examScore != null) {
            // 基于模考成绩推断知识点掌握度
            profiles.addAll(inferFromExamScore(examScore, populationPriors))
        }
        // 处理摸底测试
        else if (assessmentAnswers != null) {
            // 基于摸底测试结果计算掌握度
            profiles.addAll(calculateFromAssessment(assessmentAnswers, knowledgePoints, populationPriors))
        }
        // 完全冷启动
        else {
            // 使用群体先验数据
            profiles.addAll(usePopulationPriors(populationPriors))
        }
        
        val averageMastery = profiles.map { it.initialMastery }.average().toFloat()
        val weakPoints = profiles.filter { it.initialMastery < 0.6f }.sortedBy { it.initialMastery }
        val strongPoints = profiles.filter { it.initialMastery > 0.8f }.sortedByDescending { it.initialMastery }
        
        AssessmentResult(
            profiles = profiles,
            averageMastery = averageMastery,
            weakPoints = weakPoints,
            strongPoints = strongPoints
        )
    }

    /**
     * 加载群体先验数据
     */
    private fun loadPopulationPriors(context: Context): JSONObject {
        val inputStream = context.assets.open(POPULATION_PRIORS_FILE)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val jsonString = reader.use { it.readText() }
        return JSONObject(jsonString)
    }

    /**
     * 加载知识点数据
     */
    private fun loadKnowledgePoints(): List<KnowledgePointAbility> {
        // 这里应该从数据库加载知识点数据
        // 暂时返回空列表，实际实现时需要从知识库加载
        return emptyList()
    }

    /**
     * 基于模考成绩推断知识点掌握度
     */
    private fun inferFromExamScore(
        examScore: Map<String, Float>,
        populationPriors: JSONObject
    ): List<AbilityProfile> {
        val profiles = mutableListOf<AbilityProfile>()
        
        // 遍历每个学科的成绩
        examScore.forEach { (subject, score) ->
            val subjectPriors = populationPriors.optJSONObject(subject) ?: return@forEach
            val knowledgePoints = subjectPriors.keys()
            
            while (knowledgePoints.hasNext()) {
                val kpName = knowledgePoints.next()
                val kpData = subjectPriors.getJSONObject(kpName)
                
                // 基于学科成绩和知识点相关性推断掌握度
                val baseMastery = score / 100f
                val correlation = kpData.optDouble("correlation", 0.5)
                val adjustedMastery = (baseMastery * correlation + 0.5 * (1 - correlation)).toFloat()
                
                val confidenceInterval = Pair(
                    kotlin.math.max(0f, adjustedMastery - 0.15f),
                    kotlin.math.min(1f, adjustedMastery + 0.15f)
                )
                
                val recommendedAction = when {
                    adjustedMastery < 0.4 -> "基础复习"
                    adjustedMastery < 0.7 -> "强化训练"
                    else -> "保持巩固"
                }
                
                profiles.add(AbilityProfile(
                    knowledgePoint = kpName,
                    initialMastery = adjustedMastery,
                    confidenceInterval = confidenceInterval,
                    recommendedAction = recommendedAction
                ))
            }
        }
        
        return profiles
    }

    /**
     * 基于摸底测试结果计算掌握度
     */
    private fun calculateFromAssessment(
        assessmentAnswers: Map<Long, Boolean>,
        knowledgePoints: List<KnowledgePointAbility>,
        populationPriors: JSONObject
    ): List<AbilityProfile> {
        val profiles = mutableListOf<AbilityProfile>()
        
        // 计算答对的比例
        val correctCount = assessmentAnswers.values.count { it }
        val totalCount = assessmentAnswers.size
        val correctRate = if (totalCount > 0) correctCount.toFloat() / totalCount else 0.5f
        
        // 遍历知识点，使用贝叶斯更新计算掌握度
        knowledgePoints.forEach { kp ->
            val subject = kp.subject
            val kpName = kp.knowledgePoint
            
            // 获取群体先验数据
            val subjectPriors = populationPriors.optJSONObject(subject) ?: return@forEach
            val kpData = subjectPriors.optJSONObject(kpName) ?: return@forEach
            
            val priorMastery = kpData.optDouble("averageMastery", 0.5).toFloat()
            val variance = kpData.optDouble("variance", 0.1).toFloat()
            
            // 贝叶斯更新
            val likelihood = if (assessmentAnswers.containsKey(kp.id)) {
                if (assessmentAnswers[kp.id] == true) 0.8f else 0.2f
            } else {
                // 对于未测试的知识点，使用群体先验
                priorMastery
            }
            
            // 简化的贝叶斯更新
            val posteriorMastery = (priorMastery * 0.7 + likelihood * 0.3).toFloat()
            
            val confidenceInterval = Pair(
                kotlin.math.max(0f, posteriorMastery - variance),
                kotlin.math.min(1f, posteriorMastery + variance)
            )
            
            val recommendedAction = when {
                posteriorMastery < 0.4 -> "基础复习"
                posteriorMastery < 0.7 -> "强化训练"
                else -> "保持巩固"
            }
            
            profiles.add(AbilityProfile(
                knowledgePoint = kpName,
                initialMastery = posteriorMastery.toFloat(),
                confidenceInterval = confidenceInterval,
                recommendedAction = recommendedAction
            ))
        }
        
        return profiles
    }

    /**
     * 使用群体先验数据
     */
    private fun usePopulationPriors(populationPriors: JSONObject): List<AbilityProfile> {
        val profiles = mutableListOf<AbilityProfile>()
        
        val subjects = populationPriors.keys()
        while (subjects.hasNext()) {
            val subject = subjects.next()
            val subjectPriors = populationPriors.getJSONObject(subject)
            val knowledgePoints = subjectPriors.keys()
            
            while (knowledgePoints.hasNext()) {
                val kpName = knowledgePoints.next()
                val kpData = subjectPriors.getJSONObject(kpName)
                
                val averageMastery = kpData.optDouble("averageMastery", 0.5).toFloat()
                val variance = kpData.optDouble("variance", 0.1).toFloat()
                
                val confidenceInterval = Pair(
                    kotlin.math.max(0f, averageMastery - variance),
                    kotlin.math.min(1f, averageMastery + variance)
                )
                
                val recommendedAction = when {
                    averageMastery < 0.4 -> "基础复习"
                    averageMastery < 0.7 -> "强化训练"
                    else -> "保持巩固"
                }
                
                profiles.add(AbilityProfile(
                    knowledgePoint = kpName,
                    initialMastery = averageMastery,
                    confidenceInterval = confidenceInterval,
                    recommendedAction = recommendedAction
                ))
            }
        }
        
        return profiles
    }

    /**
     * 生成自适应摸底测试题目
     * @param context 上下文
     * @param count 题目数量
     * @return 题目ID列表
     */
    suspend fun generateAdaptiveAssessment(
        context: Context,
        count: Int = 15
    ): List<Long> = withContext(Dispatchers.IO) {
        // 基于IRT选择信息量最大的题目
        // 这里应该从数据库选择高区分度的题目
        // 暂时返回空列表，实际实现时需要从题库加载
        emptyList()
    }
}