package com.example.gaokaoaiplanner.core.ai

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object KnowledgePointMatcher {

    private val app get() = GaokaoAIPlannerApp.instance

    /**
     * 从考纲库中匹配最相似的知识点
     * @param input 输入的知识点文本
     * @return 匹配到的知识点和学科
     */
    suspend fun matchKnowledgePoint(input: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        
        if (allAbilities.isEmpty()) {
            // 如果考纲库为空，使用 AI 分类
            val subject = AISubjectClassifier.classifySubject(input)
            return@withContext Pair(input, subject)
        }

        var bestMatch: KnowledgePointAbility? = null
        var bestScore = 0.0

        for (ability in allAbilities) {
            val score = calculateSimilarity(input, ability.knowledgePoint)
            if (score > bestScore) {
                bestScore = score
                bestMatch = ability
            }
        }

        // 如果找到高相似度匹配（>0.6），直接使用知识库中的学科标签
        if (bestMatch != null && bestScore > 0.6) {
            android.util.Log.d("KnowledgePointMatcher", "高相似度匹配: $input -> ${bestMatch.knowledgePoint} (${bestMatch.subject})")
            return@withContext Pair(bestMatch.knowledgePoint, bestMatch.subject)
        }
        
        // 如果找到中等相似度匹配（0.3-0.6），使用 AI 确认学科
        if (bestMatch != null && bestScore > 0.3) {
            android.util.Log.d("KnowledgePointMatcher", "中等相似度匹配: $input -> ${bestMatch.knowledgePoint}，使用 AI 确认学科")
            val aiSubject = AISubjectClassifier.classifySubject(input)
            // 如果 AI 判断的学科与知识库一致，使用知识库的；否则使用 AI 的
            val finalSubject = if (aiSubject == bestMatch.subject || aiSubject == "其他") {
                bestMatch.subject  // 使用知识库标签
            } else {
                aiSubject  // 使用 AI 判断
            }
            return@withContext Pair(bestMatch.knowledgePoint, finalSubject)
        }

        // 如果没有找到匹配的知识点，使用 AI 分类
        val aiSubject = AISubjectClassifier.classifySubject(input)
        android.util.Log.d("KnowledgePointMatcher", "无匹配，AI 分类: $input -> $aiSubject")
        Pair(input, aiSubject)
    }

    /**
     * 计算两个字符串的相似度
     * @param s1 第一个字符串
     * @param s2 第二个字符串
     * @return 相似度得分（0-1）
     */
    private fun calculateSimilarity(s1: String, s2: String): Double {
        val lowerS1 = s1.lowercase()
        val lowerS2 = s2.lowercase()

        // 计算共同字符数
        val commonChars = lowerS1.toSet().intersect(lowerS2.toSet()).size
        // 计算最长字符串长度
        val maxLength = maxOf(lowerS1.length, lowerS2.length)

        return if (maxLength == 0) 0.0 else commonChars.toDouble() / maxLength
    }

    /**
     * 推断学科
     * @param knowledgePoint 知识点
     * @return 学科
     */
    internal fun inferSubject(knowledgePoint: String): String {
        val kpLower = knowledgePoint.lowercase()
        
        // 语文 - 优先检查
        if (kpLower.contains("文言") || kpLower.contains("古诗") || kpLower.contains("诗词") ||
            kpLower.contains("作文") || kpLower.contains("阅读理") || kpLower.contains("现代文") ||
            kpLower.contains("文学") || kpLower.contains("修辞") || kpLower.contains("语法") ||
            kpLower.contains("标点") || kpLower.contains("病句") || kpLower.contains("默写") ||
            kpLower.contains("语文")) {
            return "语文"
        }
        
        // 英语 - 优先检查
        if (kpLower.contains("英语") || kpLower.contains("english") || kpLower.contains("单词") ||
            kpLower.contains("词汇") || kpLower.contains("听力") || kpLower.contains("完形") ||
            kpLower.contains("填空") || kpLower.contains("短语") || kpLower.contains("句型") ||
            kpLower.contains("时态") || kpLower.contains("语态") || kpLower.contains("从句")) {
            return "英语"
        }
        
        // 数学
        if (kpLower.contains("函数") || kpLower.contains("导数") || kpLower.contains("几何") ||
            kpLower.contains("代数") || kpLower.contains("三角") || kpLower.contains("统计") ||
            kpLower.contains("概率") || kpLower.contains("数列") || kpLower.contains("不等式") ||
            kpLower.contains("集合") || kpLower.contains("逻辑") || kpLower.contains("向量") ||
            kpLower.contains("复数") || kpLower.contains("立体几何") || kpLower.contains("解析几何") ||
            kpLower.contains("方程") || kpLower.contains("矩阵") || kpLower.contains("排列组合") ||
            kpLower.contains("数学")) {
            return "数学"
        }
        
        // 物理
        if (kpLower.contains("电磁") || kpLower.contains("力学") || kpLower.contains("光学") ||
            kpLower.contains("热学") || kpLower.contains("原子") || kpLower.contains("动量") ||
            kpLower.contains("能量") || kpLower.contains("电路") || kpLower.contains("磁场") ||
            kpLower.contains("电场") || kpLower.contains("万有引力") || kpLower.contains("振动") ||
            kpLower.contains("波") || kpLower.contains("相对论") || kpLower.contains("牛顿") ||
            kpLower.contains("加速度") || kpLower.contains("速度") || kpLower.contains("力") ||
            kpLower.contains("物理")) {
            return "物理"
        }
        
        // 化学
        if (kpLower.contains("有机") || kpLower.contains("反应") ||
            kpLower.contains("元素") || kpLower.contains("化合物") || kpLower.contains("化学方程式") ||
            kpLower.contains("酸碱") || kpLower.contains("氧化还原") || kpLower.contains("化学键") ||
            kpLower.contains("摩尔") || kpLower.contains("溶液") || kpLower.contains("电化学") ||
            kpLower.contains("化学平衡") || kpLower.contains("热化学") || kpLower.contains("离子") ||
            kpLower.contains("沉淀") || kpLower.contains("催化剂") || kpLower.contains("同分异构") ||
            kpLower.contains("化学")) {
            return "化学"
        }
        
        // 生物
        if (kpLower.contains("细胞") || kpLower.contains("遗传") ||
            kpLower.contains("进化") || kpLower.contains("生态") || kpLower.contains("代谢") ||
            kpLower.contains("免疫") || kpLower.contains("神经") || kpLower.contains("植物") ||
            kpLower.contains("动物") || kpLower.contains("微生物") || kpLower.contains("生物技术") ||
            kpLower.contains("基因") || kpLower.contains("dna") || kpLower.contains("蛋白质") ||
            kpLower.contains("光合作用") || kpLower.contains("呼吸作用") || kpLower.contains("染色体") ||
            kpLower.contains("生物")) {
            return "生物"
        }
        
        // 政治
        if (kpLower.contains("政治") || kpLower.contains("哲学") || kpLower.contains("经济") ||
            kpLower.contains("法律") || kpLower.contains("政治生活") || kpLower.contains("文化")) {
            return "政治"
        }
        
        // 历史
        if (kpLower.contains("历史") || kpLower.contains("古代") || kpLower.contains("近代") ||
            kpLower.contains("现代") || kpLower.contains("历史事件") || kpLower.contains("历史人物")) {
            return "历史"
        }
        
        // 地理
        if (kpLower.contains("地理") || kpLower.contains("自然") || kpLower.contains("人文") ||
            kpLower.contains("地图") || kpLower.contains("气候") || kpLower.contains("地形") ||
            kpLower.contains("环境") || kpLower.contains("资源")) {
            return "地理"
        }
        
        return "其他"
    }
}