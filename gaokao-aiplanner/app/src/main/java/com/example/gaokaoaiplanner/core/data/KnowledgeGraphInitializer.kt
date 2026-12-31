package com.example.gaokaoaiplanner.core.data

import com.example.gaokaoaiplanner.core.analyzer.KnowledgeGraph
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlin.random.Random

/**
 * 知识图谱初始化器
 * 构建知识点之间的关联关系
 * 
 * 核心功能：
 * 1. 读取知识点数据
 * 2. 构建知识点关联网络
 * 3. 初始化知识图谱
 * 
 * 设计考虑：
 * - 自动化：自动分析知识点之间的关联
 * - 灵活性：支持不同学科的知识点关联
 * - 可配置：支持调整关联强度和类型
 */
object KnowledgeGraphInitializer {

    // 关联类型
    private const val RELATIONSHIP_PREREQUISITE = "prerequisite" // 前置知识
    private const val RELATIONSHIP_SIMILAR = "similar"         // 相似知识
    private const val RELATIONSHIP_DEPENDENCY = "dependency"   // 依赖关系
    private const val RELATIONSHIP_PART_OF = "part_of"         // 组成部分

    /**
     * 初始化知识图谱
     * 
     * @param knowledgePoints 知识点列表
     */
    fun initialize(knowledgePoints: List<KnowledgePointAbility>) {
        // 清除现有关联
        KnowledgeGraph.clear()

        // 按学科分组知识点
        val knowledgePointsBySubject = knowledgePoints.groupBy { it.subject }

        // 为每个学科构建知识图谱
        for ((subject, subjectKnowledgePoints) in knowledgePointsBySubject) {
            buildSubjectKnowledgeGraph(subject, subjectKnowledgePoints)
        }

        // 构建跨学科关联
        buildCrossSubjectRelationships(knowledgePoints)

        println("知识图谱初始化完成，包含 ${KnowledgeGraph.size()} 个知识点")
    }

    /**
     * 构建学科内知识图谱
     */
    private fun buildSubjectKnowledgeGraph(subject: String, knowledgePoints: List<KnowledgePointAbility>) {
        // 1. 基于知识点层级构建父子关系
        buildHierarchicalRelationships(knowledgePoints)

        // 2. 基于知识点相似度构建关联
        buildSimilarityRelationships(knowledgePoints)

        // 3. 基于知识点重要性构建关联
        buildImportanceRelationships(knowledgePoints)
    }

    /**
     * 构建层级关系（父子关系）
     */
    private fun buildHierarchicalRelationships(knowledgePoints: List<KnowledgePointAbility>) {
        // 按层级分组
        val levelMap = knowledgePoints.groupBy { it.level }
        val levels = levelMap.keys.sorted()

        // 为每个层级的知识点构建与下一层级的关联
        for (i in 0 until levels.size - 1) {
            val currentLevel = levels[i]
            val nextLevel = levels[i + 1]
            
            val currentLevelPoints = levelMap[currentLevel] ?: emptyList()
            val nextLevelPoints = levelMap[nextLevel] ?: emptyList()

            // 为当前层级的每个知识点关联到下一层级的相关知识点
            for (currentPoint in currentLevelPoints) {
                for (nextPoint in nextLevelPoints) {
                    // 基于知识点名称的相似度计算关联度
                    val similarity = calculateNameSimilarity(currentPoint.knowledgePoint, nextPoint.knowledgePoint)
                    if (similarity > 0.3f) { // 相似度阈值
                        KnowledgeGraph.addEdge(
                            sourceId = currentPoint.id,
                            targetId = nextPoint.id,
                            weight = similarity,
                            relationship = RELATIONSHIP_PART_OF,
                            direction = KnowledgeGraph.KnowledgeEdge.Direction.UNIDIRECTIONAL
                        )
                    }
                }
            }
        }
    }

    /**
     * 构建相似度关系
     */
    private fun buildSimilarityRelationships(knowledgePoints: List<KnowledgePointAbility>) {
        // 计算所有知识点对之间的相似度
        for (i in knowledgePoints.indices) {
            for (j in i + 1 until knowledgePoints.size) {
                val point1 = knowledgePoints[i]
                val point2 = knowledgePoints[j]
                
                // 计算相似度
                val similarity = calculateOverallSimilarity(point1, point2)
                if (similarity > 0.4f) { // 相似度阈值
                    KnowledgeGraph.addEdge(
                        sourceId = point1.id,
                        targetId = point2.id,
                        weight = similarity,
                        relationship = RELATIONSHIP_SIMILAR,
                        direction = KnowledgeGraph.KnowledgeEdge.Direction.BIDIRECTIONAL
                    )
                }
            }
        }
    }

    /**
     * 构建重要性关系
     */
    private fun buildImportanceRelationships(knowledgePoints: List<KnowledgePointAbility>) {
        // 按重要性排序
        val sortedByImportance = knowledgePoints.sortedByDescending { it.importanceFactor }

        // 为重要知识点关联到其他相关知识点
        for (i in sortedByImportance.indices) {
            val importantPoint = sortedByImportance[i]
            if (importantPoint.importanceFactor < 0.5f) break // 只处理重要性较高的知识点

            for (j in sortedByImportance.indices) {
                if (i == j) continue
                
                val otherPoint = sortedByImportance[j]
                val similarity = calculateOverallSimilarity(importantPoint, otherPoint)
                
                if (similarity > 0.3f) {
                    KnowledgeGraph.addEdge(
                        sourceId = importantPoint.id,
                        targetId = otherPoint.id,
                        weight = similarity * 0.8f, // 重要知识点的关联权重稍低
                        relationship = RELATIONSHIP_DEPENDENCY,
                        direction = KnowledgeGraph.KnowledgeEdge.Direction.UNIDIRECTIONAL
                    )
                }
            }
        }
    }

    /**
     * 构建跨学科关联
     */
    private fun buildCrossSubjectRelationships(knowledgePoints: List<KnowledgePointAbility>) {
        // 找出不同学科中名称相似的知识点
        for (i in knowledgePoints.indices) {
            for (j in i + 1 until knowledgePoints.size) {
                val point1 = knowledgePoints[i]
                val point2 = knowledgePoints[j]
                
                // 只处理不同学科的知识点
                if (point1.subject != point2.subject) {
                    val similarity = calculateNameSimilarity(point1.knowledgePoint, point2.knowledgePoint)
                    if (similarity > 0.6f) { // 跨学科相似度阈值更高
                        KnowledgeGraph.addEdge(
                            sourceId = point1.id,
                            targetId = point2.id,
                            weight = similarity * 0.7f, // 跨学科关联权重稍低
                            relationship = RELATIONSHIP_SIMILAR,
                            direction = KnowledgeGraph.KnowledgeEdge.Direction.BIDIRECTIONAL
                        )
                    }
                }
            }
        }
    }

    /**
     * 计算知识点名称相似度
     */
    private fun calculateNameSimilarity(name1: String, name2: String): Float {
        val words1 = name1.split(" ", "-", "_", "(", ")", "[", "]")
        val words2 = name2.split(" ", "-", "_", "(", ")", "[", "]")
        
        val commonWords = words1.intersect(words2.toSet())
        val totalWords = words1.union(words2.toSet())
        
        return if (totalWords.isEmpty()) 0.0f else commonWords.size.toFloat() / totalWords.size
    }

    /**
     * 计算知识点整体相似度
     */
    private fun calculateOverallSimilarity(point1: KnowledgePointAbility, point2: KnowledgePointAbility): Float {
        // 名称相似度
        val nameSimilarity = calculateNameSimilarity(point1.knowledgePoint, point2.knowledgePoint)
        
        // 层级相似度（层级越接近，相似度越高）
        val levelSimilarity = 1.0f - kotlin.math.abs(point1.level - point2.level).toFloat() / 5.0f
        
        // 重要性相似度
        val importanceSimilarity = 1.0f - kotlin.math.abs(point1.importanceFactor - point2.importanceFactor)
        
        // 加权平均
        return (nameSimilarity * 0.5f + levelSimilarity * 0.3f + importanceSimilarity * 0.2f)
    }

    /**
     * 手动添加特定的知识点关联
     * 用于处理一些特殊的关联关系
     */
    fun addManualRelationships() {
        // 这里可以添加一些手动定义的关联关系
        // 例如：数学的代数与物理的力学之间的关联
        // KnowledgeGraph.addEdge(algebraId, mechanicsId, 0.6f, "related", KnowledgeGraph.KnowledgeEdge.Direction.BIDIRECTIONAL)
    }

    /**
     * 生成模拟的知识图谱数据（用于测试）
     */
    fun generateMockGraph(knowledgePoints: List<KnowledgePointAbility>) {
        // 清除现有关联
        KnowledgeGraph.clear()

        // 为每个知识点添加一些随机关联
        for (point in knowledgePoints) {
            // 为每个知识点添加3-5个关联
            val numRelationships = Random.nextInt(3, 6)
            val relatedPoints = knowledgePoints
                .filter { it.id != point.id }
                .shuffled()
                .take(numRelationships)

            for (relatedPoint in relatedPoints) {
                val weight = Random.nextFloat() * 0.5f + 0.5f // 0.5-1.0
                val relationship = listOf(RELATIONSHIP_PREREQUISITE, RELATIONSHIP_SIMILAR, RELATIONSHIP_DEPENDENCY).random()
                val direction = if (relationship == RELATIONSHIP_SIMILAR) {
                    KnowledgeGraph.KnowledgeEdge.Direction.BIDIRECTIONAL
                } else {
                    KnowledgeGraph.KnowledgeEdge.Direction.UNIDIRECTIONAL
                }

                KnowledgeGraph.addEdge(
                    sourceId = point.id,
                    targetId = relatedPoint.id,
                    weight = weight,
                    relationship = relationship,
                    direction = direction
                )
            }
        }

        println("模拟知识图谱生成完成，包含 ${KnowledgeGraph.size()} 个知识点")
    }
}