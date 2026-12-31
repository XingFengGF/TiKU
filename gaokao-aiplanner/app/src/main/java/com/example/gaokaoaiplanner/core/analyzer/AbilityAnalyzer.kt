package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.pow

/**
 * 能力分析引擎 - 深度学情诊断系统
 * 
 * 提供多维度能力分析：
 * 1. 能力雷达图数据（学科维度）
 * 2. 知识点掌握度矩阵
 * 3. 学习趋势分析
 * 4. 薄弱环节诊断
 * 5. 提分潜力评估
 */
object AbilityAnalyzer {
    
    data class AbilityAnalysisResult(
        val overallAbility: Float,              // 总体能力分（0-100）
        val subjectAbilities: Map<String, SubjectAbility>,  // 各科能力分析
        val knowledgeMatrix: List<KnowledgePointDetail>,    // 知识点详情矩阵
        val learningTrend: LearningTrend,       // 学习趋势
        val weakPoints: List<WeakPointDiagnosis>,  // 薄弱点诊断
        val improvementPotential: ImprovementPotential,  // 提分潜力
        val studySuggestions: List<String>      // 学习建议
    )
    
    data class SubjectAbility(
        val subject: String,
        val abilityScore: Float,        // 能力分 0-100
        val masteryRate: Float,         // 掌握率 0-100%
        val estimatedScore: Float,      // 预估得分
        val fullScore: Float,           // 满分
        val knowledgePointCount: Int,   // 知识点数量
        val trend: String,              // 趋势：上升/稳定/下滑
        val rankInSubjects: Int         // 在 all subjects 中的排名
    )
    
    data class KnowledgePointDetail(
        val subject: String,
        val knowledgePoint: String,
        val abilityScore: Int,
        val correctRate: Float,
        val examFrequency: Int,
        val lastUpdateTime: Long,
        val daysSinceLastStudy: Long,
        val status: String  // "精通"/"良好"/"待提升"/"薄弱"
    )
    
    data class LearningTrend(
        val trend: String,              // "上升"/"稳定"/"下滑"
        val changeRate: Float,          // 变化率 %
        val recentScores: List<Float>,  // 最近5次预测分
        val bestScore: Float,           // 历史最高分
        val averageScore: Float         // 平均分
    )
    
    data class WeakPointDiagnosis(
        val subject: String,
        val knowledgePoint: String,
        val abilityScore: Int,
        val impactOnTotal: Float,       // 对总分的影响
        val improvementPriority: String, // "紧急"/"重要"/"一般"
        val estimatedImprovementDays: Int,  // 预计提升天数
        val suggestion: String          // 改进建议
    )
    
    data class ImprovementPotential(
        val currentScore: Float,
        val maxPotentialScore: Float,   // 最大潜力分
        val improvementSpace: Float,    // 提升空间
        val quickWinPoints: List<String>,  // 快速提分点
        val longTermPoints: List<String>   // 长期提升点
    )
    
    /**
     * 执行全面能力分析
     */
    suspend fun analyze(): AbilityAnalysisResult {
        val app = GaokaoAIPlannerApp.instance
        
        // 获取所有能力数据
        val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val config = app.systemConfigRepository.getSystemConfigSync()
        
        if (abilities.isEmpty()) {
            return createEmptyResult()
        }
        
        // 1. 计算总体能力
        val overallAbility = calculateOverallAbility(abilities)
        
        // 2. 分析各科能力
        val subjectAbilities = analyzeSubjectAbilities(abilities, config)
        
        // 3. 构建知识点矩阵
        val knowledgeMatrix = buildKnowledgeMatrix(abilities)
        
        // 4. 分析学习趋势
        val learningTrend = analyzeLearningTrend(config)
        
        // 5. 诊断薄弱点
        val weakPoints = diagnoseWeakPoints(abilities, subjectAbilities)
        
        // 6. 评估提分潜力
        val improvementPotential = evaluateImprovementPotential(
            abilities, 
            subjectAbilities, 
            config?.targetGaokaoScore?.toFloat() ?: 650f
        )
        
        // 7. 生成学习建议
        val suggestions = generateStudySuggestions(
            overallAbility,
            subjectAbilities,
            weakPoints,
            improvementPotential
        )
        
        return AbilityAnalysisResult(
            overallAbility = overallAbility,
            subjectAbilities = subjectAbilities,
            knowledgeMatrix = knowledgeMatrix,
            learningTrend = learningTrend,
            weakPoints = weakPoints,
            improvementPotential = improvementPotential,
            studySuggestions = suggestions
        )
    }
    
    /**
     * 计算总体能力分
     */
    private fun calculateOverallAbility(abilities: List<KnowledgePointAbility>): Float {
        if (abilities.isEmpty()) return 0f
        
        // 加权平均：考虑考频权重
        val weightedSum = abilities.sumOf { it.abilityScore * it.examFrequency }
        val totalWeight = abilities.sumOf { it.examFrequency }.coerceAtLeast(1)
        
        return (weightedSum.toFloat() / totalWeight).coerceIn(0f, 100f)
    }
    
    /**
     * 分析各科能力
     */
    private fun analyzeSubjectAbilities(
        abilities: List<KnowledgePointAbility>,
        config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?
    ): Map<String, SubjectAbility> {
        val subjectFullScores = parseSubjectFullScores(config?.subjectFullScores)
        val defaultFullScores = mapOf(
            "语文" to 150f, "数学" to 150f, "英语" to 150f,
            "物理" to 100f, "化学" to 100f, "生物" to 100f,
            "政治" to 100f, "历史" to 100f, "地理" to 100f
        )
        
        val grouped = abilities.groupBy { it.subject }
        val subjectList = mutableListOf<SubjectAbility>()
        
        grouped.forEach { (subject, points) ->
            // 计算学科能力分（加权平均）
            val weightedSum = points.sumOf { it.abilityScore * it.examFrequency }
            val totalWeight = points.sumOf { it.examFrequency }.coerceAtLeast(1)
            val abilityScore = (weightedSum.toFloat() / totalWeight).coerceIn(0f, 100f)
            
            // 计算掌握率
            val masteryRate = abilityScore
            
            // 预估得分
            val fullScore = subjectFullScores[subject] ?: defaultFullScores[subject] ?: 150f
            val estimatedScore = fullScore * masteryRate / 100f
            
            subjectList.add(
                SubjectAbility(
                    subject = subject,
                    abilityScore = abilityScore,
                    masteryRate = masteryRate,
                    estimatedScore = estimatedScore,
                    fullScore = fullScore,
                    knowledgePointCount = points.size,
                    trend = determineSubjectTrend(points),
                    rankInSubjects = 0  // 稍后计算排名
                )
            )
        }
        
        // 计算排名（按能力分降序）
        val sorted = subjectList.sortedByDescending { it.abilityScore }
        val ranked = sorted.mapIndexed { index, sa ->
            sa.copy(rankInSubjects = index + 1)
        }
        
        return ranked.associateBy { it.subject }
    }
    
    /**
     * 判断学科趋势
     */
    private fun determineSubjectTrend(points: List<KnowledgePointAbility>): String {
        // 基于更新时间判断：近期更新的知识点多且能力提升，则为上升
        val now = System.currentTimeMillis()
        val recentPoints = points.filter { now - it.updateTime < 7 * 24 * 60 * 60 * 1000 } // 7天内
        
        return when {
            recentPoints.isEmpty() -> "稳定"
            recentPoints.all { it.abilityScore >= 70 } -> "上升"
            recentPoints.any { it.abilityScore < 40 } -> "下滑"
            else -> "稳定"
        }
    }
    
    /**
     * 构建知识点矩阵
     */
    private fun buildKnowledgeMatrix(abilities: List<KnowledgePointAbility>): List<KnowledgePointDetail> {
        val now = System.currentTimeMillis()
        
        return abilities.map { ability ->
            val daysSinceStudy = (now - ability.updateTime) / (24 * 60 * 60 * 1000)
            
            val status = when {
                ability.abilityScore >= 80 -> "精通"
                ability.abilityScore >= 60 -> "良好"
                ability.abilityScore >= 40 -> "待提升"
                else -> "薄弱"
            }
            
            KnowledgePointDetail(
                subject = ability.subject,
                knowledgePoint = ability.knowledgePoint,
                abilityScore = ability.abilityScore,
                correctRate = ability.correctRate,
                examFrequency = ability.examFrequency,
                lastUpdateTime = ability.updateTime,
                daysSinceLastStudy = daysSinceStudy,
                status = status
            )
        }.sortedBy { it.abilityScore }  // 薄弱点在前
    }
    
    /**
     * 分析学习趋势
     */
    private fun analyzeLearningTrend(config: com.example.gaokaoaiplanner.data.local.entity.SystemConfig?): LearningTrend {
        val historyJson = config?.predictedScoreHistory
        val lastScore = config?.lastPredictedScore
        
        if (historyJson.isNullOrEmpty()) {
            return LearningTrend(
                trend = "无数据",
                changeRate = 0f,
                recentScores = emptyList(),
                bestScore = 0f,
                averageScore = 0f
            )
        }
        
        try {
            val history = JSONArray(historyJson)
            val scores = mutableListOf<Float>()
            
            // 提取最近5次分数
            for (i in maxOf(0, history.length() - 5) until history.length()) {
                val record = history.getJSONObject(i)
                scores.add(record.getDouble("score").toFloat())
            }
            
            if (scores.isEmpty()) {
                return LearningTrend("无数据", 0f, emptyList(), 0f, 0f)
            }
            
            val bestScore = scores.maxOrNull() ?: 0f
            val averageScore = scores.average().toFloat()
            
            // 计算趋势
            val trend = when {
                scores.size < 2 -> "稳定"
                scores.last() > scores.first() + 5 -> "上升"
                scores.last() < scores.first() - 5 -> "下滑"
                else -> "稳定"
            }
            
            // 计算变化率
            val changeRate = if (scores.size >= 2 && scores.first() > 0) {
                ((scores.last() - scores.first()) / scores.first() * 100).coerceIn(-50f, 50f)
            } else {
                0f
            }
            
            return LearningTrend(
                trend = trend,
                changeRate = changeRate,
                recentScores = scores,
                bestScore = bestScore,
                averageScore = averageScore
            )
        } catch (e: Exception) {
            return LearningTrend("解析失败", 0f, emptyList(), 0f, 0f)
        }
    }
    
    /**
     * 诊断薄弱点
     */
    private fun diagnoseWeakPoints(
        abilities: List<KnowledgePointAbility>,
        subjectAbilities: Map<String, SubjectAbility>
    ): List<WeakPointDiagnosis> {
        // 筛选薄弱知识点（能力分<60）
        val weakPoints = abilities.filter { it.abilityScore < 60 }
            .sortedBy { it.abilityScore }
            .take(10)  // 取最薄弱的10个
        
        return weakPoints.map { ability ->
            val subjectAbility = subjectAbilities[ability.subject]
            val fullScore = subjectAbility?.fullScore ?: 150f
            
            // 计算对总分的影响
            val impactOnTotal = (fullScore * (60 - ability.abilityScore) / 100f).coerceAtLeast(0f)
            
            // 确定优先级
            val priority = when {
                ability.abilityScore < 30 -> "紧急"
                ability.abilityScore < 45 -> "重要"
                else -> "一般"
            }
            
            // 估算提升天数（基于当前正确率和考频）
            val improvementDays = estimateImprovementDays(ability)
            
            // 生成建议
            val suggestion = generateWeakPointSuggestion(ability, priority)
            
            WeakPointDiagnosis(
                subject = ability.subject,
                knowledgePoint = ability.knowledgePoint,
                abilityScore = ability.abilityScore,
                impactOnTotal = impactOnTotal,
                improvementPriority = priority,
                estimatedImprovementDays = improvementDays,
                suggestion = suggestion
            )
        }
    }
    
    /**
     * 估算提升所需天数
     */
    private fun estimateImprovementDays(ability: KnowledgePointAbility): Int {
        val gap = 60 - ability.abilityScore  // 达到及格线的差距
        val learningSpeed = when {
            ability.correctRate > 0.7 -> 3  // 正确率高，提升快
            ability.correctRate > 0.5 -> 5
            ability.correctRate > 0.3 -> 7
            else -> 10
        }
        
        return (gap * learningSpeed / 10).coerceIn(1, 30)
    }
    
    /**
     * 生成薄弱点改进建议
     */
    private fun generateWeakPointSuggestion(
        ability: KnowledgePointAbility,
        priority: String
    ): String {
        return when (priority) {
            "紧急" -> "立即复习${ability.knowledgePoint}基础概念，每天练习5题"
            "重要" -> "重点攻克${ability.knowledgePoint}，建议专项训练3天"
            else -> "安排时间巩固${ability.knowledgePoint}，每周复习2次"
        }
    }
    
    /**
     * 评估提分潜力
     */
    private fun evaluateImprovementPotential(
        abilities: List<KnowledgePointAbility>,
        subjectAbilities: Map<String, SubjectAbility>,
        targetScore: Float
    ): ImprovementPotential {
        // 当前预估总分
        val currentScore = subjectAbilities.values.map { it.estimatedScore }.sum()
        
        // 最大潜力分（假设所有知识点都达到90分）
        val maxPotentialScore = subjectAbilities.values.map { subject ->
            subject.fullScore * 0.9f  // 90%掌握率
        }.sum()
        
        val improvementSpace = (maxPotentialScore - currentScore).coerceAtLeast(0f)
        
        // 快速提分点：能力分40-60的知识点（提升空间大且难度适中）
        val quickWinPoints = abilities
            .filter { it.abilityScore in 40..60 }
            .sortedByDescending { it.examFrequency }  // 高频考点优先
            .take(5)
            .map { "${it.subject}-${it.knowledgePoint}" }
        
        // 长期提升点：能力分<40的知识点（需要长期积累）
        val longTermPoints = abilities
            .filter { it.abilityScore < 40 }
            .sortedBy { it.abilityScore }
            .take(5)
            .map { "${it.subject}-${it.knowledgePoint}" }
        
        return ImprovementPotential(
            currentScore = currentScore,
            maxPotentialScore = maxPotentialScore,
            improvementSpace = improvementSpace,
            quickWinPoints = quickWinPoints,
            longTermPoints = longTermPoints
        )
    }
    
    /**
     * 生成学习建议
     */
    private fun generateStudySuggestions(
        overallAbility: Float,
        subjectAbilities: Map<String, SubjectAbility>,
        weakPoints: List<WeakPointDiagnosis>,
        improvementPotential: ImprovementPotential
    ): List<String> {
        val suggestions = mutableListOf<String>()
        
        // 基于总体能力的建议
        when {
            overallAbility >= 80 -> suggestions.add("🎯 状态优秀！保持当前节奏，适当挑战压轴题")
            overallAbility >= 60 -> suggestions.add("📈 稳步提升中！重点关注薄弱环节，争取突破瓶颈")
            overallAbility >= 40 -> suggestions.add("💪 打好基础是关键！从薄弱知识点开始，循序渐进")
            else -> suggestions.add("🌱 不要气馁！从最基础的知识点开始，每天进步一点点")
        }
        
        // 基于优势学科的建议
        val bestSubject = subjectAbilities.values.maxByOrNull { it.abilityScore }
        if (bestSubject != null && bestSubject.abilityScore >= 75) {
            suggestions.add("⭐ ${bestSubject.subject}是你的优势学科，可以保持并适当拓展")
        }
        
        // 基于薄弱点的建议
        if (weakPoints.isNotEmpty()) {
            val urgentPoints = weakPoints.filter { it.improvementPriority == "紧急" }
            if (urgentPoints.isNotEmpty()) {
                suggestions.add("⚠️ 优先解决${urgentPoints.take(2).joinToString("、") { it.knowledgePoint }}")
            }
        }
        
        // 基于提分潜力的建议
        if (improvementPotential.quickWinPoints.isNotEmpty()) {
            suggestions.add("🚀 快速提分点：${improvementPotential.quickWinPoints.take(3).joinToString("、")}")
        }
        
        return suggestions.take(5)  // 最多5条建议
    }
    
    /**
     * 解析科目满分配置
     */
    private fun parseSubjectFullScores(jsonString: String?): Map<String, Float> {
        if (jsonString.isNullOrEmpty()) return emptyMap()
        
        return try {
            val json = JSONObject(jsonString)
            val result = mutableMapOf<String, Float>()
            json.keys().forEach { key ->
                result[key] = json.getDouble(key).toFloat()
            }
            result
        } catch (e: Exception) {
            emptyMap()
        }
    }
    
    /**
     * 创建空结果
     */
    private fun createEmptyResult(): AbilityAnalysisResult {
        return AbilityAnalysisResult(
            overallAbility = 0f,
            subjectAbilities = emptyMap(),
            knowledgeMatrix = emptyList(),
            learningTrend = LearningTrend("无数据", 0f, emptyList(), 0f, 0f),
            weakPoints = emptyList(),
            improvementPotential = ImprovementPotential(0f, 0f, 0f, emptyList(), emptyList()),
            studySuggestions = listOf("请先上传试卷开始学习")
        )
    }
}
