package com.example.gaokaoaiplanner.core.ai

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * AI 驱动的学科分类器
 * 使用大语言模型智能判断知识点所属学科
 */
object AISubjectClassifier {

    private val app get() = GaokaoAIPlannerApp.instance

    /**
     * 使用 AI 判断知识点的学科
     * @param knowledgePoint 知识点名称
     * @return 学科名称（语文/数学/英语/物理/化学/生物/政治/历史/地理/其他）
     */
    suspend fun classifySubject(knowledgePoint: String): String = withContext(Dispatchers.IO) {
        try {
            // 构建提示词
            val prompt = buildClassificationPrompt(knowledgePoint)
            
            android.util.Log.d("AISubjectClassifier", "========== 开始分类 ==========")
            android.util.Log.d("AISubjectClassifier", "知识点: $knowledgePoint")
            
            // 调用 AI
            val response = AIDispatcher.generateContent(prompt)
            
            android.util.Log.d("AISubjectClassifier", "AI原始响应: '$response'")
            android.util.Log.d("AISubjectClassifier", "响应长度: ${response.length}")
            
            if (response.isEmpty()) {
                android.util.Log.w("AISubjectClassifier", "⚠️ AI返回空响应，使用关键词匹配")
                val fallback = KnowledgePointMatcher.inferSubject(knowledgePoint)
                android.util.Log.d("AISubjectClassifier", "Fallback结果: $fallback")
                return@withContext fallback
            }
            
            // 解析响应
            val subject = parseSubjectFromResponse(response)
            
            android.util.Log.d("AISubjectClassifier", "最终分类结果: $knowledgePoint -> $subject")
            android.util.Log.d("AISubjectClassifier", "================================")
            
            return@withContext subject
        } catch (e: Exception) {
            android.util.Log.e("AISubjectClassifier", "❌ AI 分类异常: ${e.message}", e)
            // 失败时使用关键词匹配作为 fallback
            val fallback = KnowledgePointMatcher.inferSubject(knowledgePoint)
            android.util.Log.d("AISubjectClassifier", "异常Fallback结果: $fallback")
            return@withContext fallback
        }
    }

    /**
     * 批量分类多个知识点
     * @param knowledgePoints 知识点列表
     * @return 知识点到学科的映射
     */
    suspend fun batchClassify(knowledgePoints: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        
        for (kp in knowledgePoints) {
            val subject = classifySubject(kp)
            result[kp] = subject
            
            // 避免请求过于频繁
            kotlinx.coroutines.delay(500)
        }
        
        return result
    }

    /**
     * 构建分类提示词
     */
    private fun buildClassificationPrompt(knowledgePoint: String): String {
        return """
            你是一个高考教育专家。请判断以下知识点属于哪个学科。
    
            【待分类知识点】
            $knowledgePoint
    
            【可选学科（必须从中选择一个）】
            - 语文
            - 数学
            - 英语
            - 物理
            - 化学
            - 生物
            - 政治
            - 历史
            - 地理
    
            【判断规则】
            1. 根据知识点的核心内容判断所属学科
            2. 如果包含明显的学科特征词（如“函数”->数学，“电磁”->物理），直接归类
            3. 如果是跨学科内容，选择主要归属的学科
            4. 如果无法判断或不属于以上9个学科，返回“其他”
    
            【输出格式要求】
            - **只输出一个学科名称**
            - **不要有任何解释、标点或其他文字**
            - **例如：数学**
    
            【开始判断，只输出学科名称】
        """.trimIndent()
    }

    /**
     * 从 AI 响应中解析学科名称
     */
    private fun parseSubjectFromResponse(response: String): String {
        if (response.isEmpty()) {
            android.util.Log.w("AISubjectClassifier", "响应为空")
            return "其他"
        }
    
        // 清理响应文本
        val cleaned = response.trim()
            .replace("学科：", "")
            .replace("学科:", "")
            .replace("答案：", "")
            .replace("答案:", "")
            .replace("结果：", "")
            .replace("结果:", "")
            .replace("输出：", "")
            .replace("输出:", "")
            .replace("\"", "")  // 移除引号
            .replace("'", "")   // 移除单引号
            .trim()
    
        android.util.Log.d("AISubjectClassifier", "清理后的响应: '$cleaned'")
    
        // 提取第一个匹配的学科名称
        val validSubjects = listOf("语文", "数学", "英语", "物理", "化学", "生物", "政治", "历史", "地理")
            
        for (subject in validSubjects) {
            if (cleaned.contains(subject)) {
                android.util.Log.d("AISubjectClassifier", "匹配到学科: $subject")
                return subject
            }
        }
    
        // 如果没有找到有效学科，尝试模糊匹配
        val fuzzyMatch = fuzzyMatchSubject(cleaned)
        if (fuzzyMatch != "其他") {
            android.util.Log.d("AISubjectClassifier", "模糊匹配到学科: $fuzzyMatch")
            return fuzzyMatch
        }
    
        // 如果都没有找到，返回“其他”
        android.util.Log.w("AISubjectClassifier", "未匹配到有效学科，返回'其他'")
        return "其他"
    }
    
    /**
     * 模糊匹配学科（处理AI可能的错误输出）
     */
    private fun fuzzyMatchSubject(text: String): String {
        val lowerText = text.lowercase()
            
        // 数学相关
        if (lowerText.contains("math") || lowerText.contains("数学")) return "数学"
            
        // 物理相关
        if (lowerText.contains("physic") || lowerText.contains("物理")) return "物理"
            
        // 化学相关
        if (lowerText.contains("chem") || lowerText.contains("化学")) return "化学"
            
        // 生物相关
        if (lowerText.contains("bio") || lowerText.contains("生物")) return "生物"
            
        // 英语相关
        if (lowerText.contains("english") || lowerText.contains("英语")) return "英语"
            
        // 语文相关
        if (lowerText.contains("chinese") || lowerText.contains("语文")) return "语文"
            
        // 历史相关
        if (lowerText.contains("history") || lowerText.contains("历史")) return "历史"
            
        // 地理相关
        if (lowerText.contains("geograph") || lowerText.contains("地理")) return "地理"
            
        // 政治相关
        if (lowerText.contains("politic") || lowerText.contains("政治")) return "政治"
            
        return "其他"
    }
}
