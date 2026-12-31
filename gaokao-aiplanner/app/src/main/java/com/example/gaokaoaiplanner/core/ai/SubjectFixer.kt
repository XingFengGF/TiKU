package com.example.gaokaoaiplanner.core.ai

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 学科分类修复工具
 * 用于批量修复现有数据的学科分类
 */
object SubjectFixer {

    private val app get() = GaokaoAIPlannerApp.instance

    /**
     * 修复所有错题的学科分类（智能混合策略）
     * @return 修复的数量
     */
    suspend fun fixWrongQuestionSubjects(): Int = withContext(Dispatchers.IO) {
        val allQuestions = app.wrongQuestionRepository.getAllWrongQuestionsSync()
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            
        android.util.Log.i("SubjectFixer", "========== 开始修复错题 ==========")
        android.util.Log.i("SubjectFixer", "总错题数: ${allQuestions.size}")
        android.util.Log.i("SubjectFixer", "知识库知识点数: ${allAbilities.size}")
                
        // 统计需要修复的数量
        val needFixCount = allQuestions.count { it.subject == "其他" }
        android.util.Log.i("SubjectFixer", "待修复错题数（科目=其他）: $needFixCount")
            
        if (needFixCount == 0) {
            android.util.Log.w("SubjectFixer", "⚠️ 没有需要修复的错题（所有错题已有科目分类）")
            return@withContext 0
        }
                
        // 构建知识点到学科的映射缓存（使用可变 Map）
        val knowledgePointCache: MutableMap<String, String> = mutableMapOf()
        // 初始化缓存：从知识库加载已有的学科标签
        for (ability in allAbilities) {
            knowledgePointCache[ability.knowledgePoint] = ability.subject
        }
            
        android.util.Log.d("SubjectFixer", "缓存初始化完成，共 ${knowledgePointCache.size} 个知识点标签")
                
        var fixedCount = 0
        var aiCallCount = 0
        var cacheHitCount = 0
        var otherCount = 0  // AI 仍返回“其他”的数量
            
        for (question in allQuestions) {
            // 如果当前科目是“其他”，尝试重新判断
            if (question.subject == "其他") {
                var inferredSubject: String
                        
                // 1. 先查缓存：如果知识点在知识库中已有学科标签，直接使用
                if (knowledgePointCache.containsKey(question.examPoint)) {
                    inferredSubject = knowledgePointCache.getValue(question.examPoint)
                    cacheHitCount++
                    android.util.Log.d("SubjectFixer", "✅ 缓存命中: ${question.examPoint} -> $inferredSubject")
                } else {
                    // 2. 缓存未命中，调用 AI 分类
                    android.util.Log.d("SubjectFixer", "🤖 调用 AI 分类: ${question.examPoint}")
                    inferredSubject = AISubjectClassifier.classifySubject(question.examPoint)
                    aiCallCount++
                                        
                    // 3. 将 AI 分类结果加入缓存（避免重复调用）
                    if (inferredSubject != "其他") {
                        knowledgePointCache.put(question.examPoint, inferredSubject)
                        android.util.Log.d("SubjectFixer", "💾 加入缓存: ${question.examPoint} -> $inferredSubject")
                    } else {
                        otherCount++
                        android.util.Log.w("SubjectFixer", "⚠️ AI 返回'其他': ${question.examPoint}")
                    }
                }
                            
                if (inferredSubject != "其他") {
                    val updatedQuestion = question.copy(subject = inferredSubject)
                    app.wrongQuestionRepository.updateWrongQuestion(updatedQuestion)
                    fixedCount++
                            
                    android.util.Log.d("SubjectFixer", "✅ 修复成功: ${question.examPoint} -> $inferredSubject")
                } else {
                    android.util.Log.w("SubjectFixer", "❌ 无法修复: ${question.examPoint}")
                }
                            
                // 每调用5次 AI，暂停一下避免请求过于频繁
                if (aiCallCount > 0 && aiCallCount % 5 == 0) {
                    kotlinx.coroutines.delay(1000)
                }
            }
        }
            
        android.util.Log.i("SubjectFixer", "========== 修复完成 ==========")
        android.util.Log.i("SubjectFixer", "总错题数: ${allQuestions.size}")
        android.util.Log.i("SubjectFixer", "待修复数: $needFixCount")
        android.util.Log.i("SubjectFixer", "成功修复: $fixedCount")
        android.util.Log.i("SubjectFixer", "缓存命中: $cacheHitCount")
        android.util.Log.i("SubjectFixer", "AI 调用: $aiCallCount")
        android.util.Log.i("SubjectFixer", "仍为其他: $otherCount")
        android.util.Log.i("SubjectFixer", "================================")
            
        return@withContext fixedCount
    }

    /**
     * 修复所有知识点能力的学科分类（智能混合策略）
     * @return 修复的数量
     */
    suspend fun fixKnowledgePointSubjects(): Int = withContext(Dispatchers.IO) {
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        var fixedCount = 0
        var aiCallCount = 0
    
        for (ability in allAbilities) {
            // 如果当前科目是“其他”或空字符串，尝试用 AI 重新判断
            if (ability.subject == "其他" || ability.subject.isEmpty()) {
                val inferredSubject = AISubjectClassifier.classifySubject(ability.knowledgePoint)
                aiCallCount++
                    
                if (inferredSubject != "其他") {
                    val updatedAbility = ability.copy(subject = inferredSubject)
                    app.knowledgePointAbilityRepository.updateAbility(updatedAbility)
                    fixedCount++
                        
                    android.util.Log.d("SubjectFixer", "AI修复知识点科目: ${ability.knowledgePoint} -> $inferredSubject")
                }
                    
                // 每调用5次 AI，暂停一下避免请求过于频繁
                if (aiCallCount % 5 == 0) {
                    kotlinx.coroutines.delay(1000)
                }
            }
        }
    
        android.util.Log.i("SubjectFixer", "共修复 $fixedCount 个知识点的科目分类（AI调用 $aiCallCount 次）")
        return@withContext fixedCount
    }

    /**
     * 修复所有相关数据（错题 + 知识点）
     * @return 总修复数量
     */
    suspend fun fixAllSubjects(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        android.util.Log.i("SubjectFixer", "========================================")
        android.util.Log.i("SubjectFixer", "开始执行批量修复...")
        android.util.Log.i("SubjectFixer", "========================================")
        
        val wrongQuestionFixed = fixWrongQuestionSubjects()
        val knowledgePointFixed = fixKnowledgePointSubjects()
        
        android.util.Log.i("SubjectFixer", "========================================")
        android.util.Log.i("SubjectFixer", "最终结果：")
        android.util.Log.i("SubjectFixer", "• 错题修复: $wrongQuestionFixed 个")
        android.util.Log.i("SubjectFixer", "• 知识点修复: $knowledgePointFixed 个")
        android.util.Log.i("SubjectFixer", "========================================")
        
        return@withContext Pair(wrongQuestionFixed, knowledgePointFixed)
    }

    /**
     * 获取各科目统计数据
     */
    suspend fun getSubjectStatistics(): Map<String, Int> = withContext(Dispatchers.IO) {
        val allQuestions = app.wrongQuestionRepository.getAllWrongQuestionsSync()
        val statistics = mutableMapOf<String, Int>()

        // 统计错题科目分布
        for (question in allQuestions) {
            statistics[question.subject] = (statistics[question.subject] ?: 0) + 1
        }

        return@withContext statistics.toSortedMap()
    }
}
