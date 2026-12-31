package com.example.gaokaoaiplanner.core.analyzer

import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility

/**
 * 知识图谱引擎
 * 构建知识点关联网络，实现知识迁移学习
 * 
 * 核心功能：
 * 1. 知识点关联关系管理
 * 2. 知识迁移学习
 * 3. 知识点重要性分析
 * 4. 知识点聚类
 * 
 * 设计考虑：
 * - 高效：使用邻接表存储关联关系
 * - 可扩展：支持动态添加知识点和关联
 * - 实用：提供简洁的API接口
 */
object KnowledgeGraph {

    // 知识点关联关系（邻接表）
    private val adjacencyList = mutableMapOf<Long, MutableList<KnowledgeEdge>>()

    /**
     * 知识边数据类
     * 表示两个知识点之间的关联关系
     */
    data class KnowledgeEdge(
        val targetId: Long,          // 目标知识点ID
        val weight: Float,           // 关联权重（0-1）
        val relationship: String,    // 关系类型（如：依赖、相似、前置）
        val direction: Direction     // 关系方向
    ) {
        enum class Direction {
            UNIDIRECTIONAL,  // 单向关系
            BIDIRECTIONAL    // 双向关系
        }
    }

    /**
     * 知识迁移结果
     */
    data class KnowledgeTransferResult(
        val knowledgePointId: Long,  // 知识点ID
        val transferValue: Float,    // 迁移值
        val confidence: Float        // 迁移置信度
    )

    /**
     * 添加知识点关联
     */
    fun addEdge(sourceId: Long, targetId: Long, weight: Float, relationship: String, direction: KnowledgeEdge.Direction = KnowledgeEdge.Direction.UNIDIRECTIONAL) {
        // 确保权重在0-1之间
        val normalizedWeight = weight.coerceIn(0.0f, 1.0f)

        // 添加源到目标的边
        adjacencyList.getOrPut(sourceId) { mutableListOf() }.add(
            KnowledgeEdge(targetId, normalizedWeight, relationship, direction)
        )

        // 如果是双向关系，添加目标到源的边
        if (direction == KnowledgeEdge.Direction.BIDIRECTIONAL) {
            adjacencyList.getOrPut(targetId) { mutableListOf() }.add(
                KnowledgeEdge(sourceId, normalizedWeight, relationship, direction)
            )
        }
    }

    /**
     * 获取知识点的关联知识点
     */
    fun getRelatedKnowledgePoints(knowledgePointId: Long): List<KnowledgeEdge> {
        return adjacencyList.getOrDefault(knowledgePointId, emptyList())
    }

    /**
     * 计算知识迁移
     * 当一个知识点被掌握时，相关知识点的掌握概率会得到提升
     */
    fun calculateKnowledgeTransfer(sourceAbility: KnowledgePointAbility, isCorrect: Boolean): List<KnowledgeTransferResult> {
        val transferResults = mutableListOf<KnowledgeTransferResult>()
        val relatedEdges = getRelatedKnowledgePoints(sourceAbility.id)

        // 计算基础迁移值
        val baseTransferValue = if (isCorrect) {
            // 答对时，迁移值与掌握概率相关
            0.1f * sourceAbility.masteryProbability
        } else {
            // 答错时，迁移值较小
            0.02f * (1 - sourceAbility.masteryProbability)
        }

        for (edge in relatedEdges) {
            // 计算迁移值：基础迁移值 * 关联权重
            val transferValue = baseTransferValue * edge.weight
            
            // 计算置信度：基于关联权重和源知识点的掌握概率
            val confidence = edge.weight * sourceAbility.masteryProbability

            transferResults.add(
                KnowledgeTransferResult(
                    knowledgePointId = edge.targetId,
                    transferValue = transferValue,
                    confidence = confidence
                )
            )
        }

        return transferResults
    }

    /**
     * 计算知识点的重要性
     * 基于入度和关联权重
     */
    fun calculateKnowledgePointImportance(knowledgePointId: Long): Float {
        var importance = 0.0f
        
        // 检查有多少知识点指向当前知识点
        for ((sourceId, edges) in adjacencyList) {
            for (edge in edges) {
                if (edge.targetId == knowledgePointId) {
                    importance += edge.weight
                }
            }
        }

        // 归一化重要性
        return importance.coerceIn(0.0f, 1.0f)
    }

    /**
     * 执行知识迁移，更新相关知识点的能力
     */
    fun applyKnowledgeTransfer(sourceAbility: KnowledgePointAbility, isCorrect: Boolean, abilities: Map<Long, KnowledgePointAbility>): Map<Long, KnowledgePointAbility> {
        val transferResults = calculateKnowledgeTransfer(sourceAbility, isCorrect)
        val updatedAbilities = mutableMapOf<Long, KnowledgePointAbility>()

        for (result in transferResults) {
            val targetAbility = abilities[result.knowledgePointId]
            if (targetAbility != null) {
                // 更新掌握概率
                val newMasteryProbability = (targetAbility.masteryProbability + result.transferValue).coerceIn(0.0f, 1.0f)
                // 更新能力分
                val newAbilityScore = (newMasteryProbability * 100).toInt().coerceIn(0, 100)
                
                updatedAbilities[result.knowledgePointId] = targetAbility.copy(
                    masteryProbability = newMasteryProbability,
                    abilityScore = newAbilityScore,
                    updateTime = System.currentTimeMillis()
                )
            }
        }

        return updatedAbilities
    }

    /**
     * 检查知识点之间是否存在路径
     */
    fun hasPath(sourceId: Long, targetId: Long): Boolean {
        val visited = mutableSetOf<Long>()
        return dfs(sourceId, targetId, visited)
    }

    /**
     * 深度优先搜索
     */
    private fun dfs(currentId: Long, targetId: Long, visited: MutableSet<Long>): Boolean {
        if (currentId == targetId) return true
        if (visited.contains(currentId)) return false
        
        visited.add(currentId)
        val edges = getRelatedKnowledgePoints(currentId)
        
        for (edge in edges) {
            if (dfs(edge.targetId, targetId, visited)) {
                return true
            }
        }
        
        return false
    }

    /**
     * 计算两个知识点之间的最短路径长度
     */
    fun calculateShortestPathLength(sourceId: Long, targetId: Long): Int? {
        if (sourceId == targetId) return 0
        
        val visited = mutableSetOf<Long>()
        val queue = ArrayDeque<Pair<Long, Int>>()
        queue.addLast(Pair(sourceId, 0))
        visited.add(sourceId)
        
        while (queue.isNotEmpty()) {
            val (currentId, distance) = queue.removeFirst()
            val edges = getRelatedKnowledgePoints(currentId)
            
            for (edge in edges) {
                if (edge.targetId == targetId) {
                    return distance + 1
                }
                if (!visited.contains(edge.targetId)) {
                    visited.add(edge.targetId)
                    queue.add(Pair(edge.targetId, distance + 1))
                }
            }
        }
        
        return null // 没有路径
    }

    /**
     * 清除所有关联关系
     */
    fun clear() {
        adjacencyList.clear()
    }

    /**
     * 获取知识图谱的大小
     */
    fun size(): Int {
        return adjacencyList.size
    }

    /**
     * 检查知识图谱是否为空
     */
    fun isEmpty(): Boolean {
        return adjacencyList.isEmpty()
    }
}