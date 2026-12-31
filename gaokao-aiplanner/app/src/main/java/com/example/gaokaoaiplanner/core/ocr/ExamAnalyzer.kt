package com.example.gaokaoaiplanner.core.ocr

import android.net.Uri
import android.util.Base64
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.ai.AIDispatcher
import com.example.gaokaoaiplanner.core.ai.KnowledgePointMatcher
import com.example.gaokaoaiplanner.core.calculator.AbilityCalculator
import com.example.gaokaoaiplanner.data.local.entity.ExamRecord
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import com.example.gaokaoaiplanner.model.ExamQuestionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.InputStream

object ExamAnalyzer {

    private val app get() = GaokaoAIPlannerApp.instance
    private val calculator = AbilityCalculator()

    data class ExamAnalysisResult(
        val totalQuestions: Int,
        val correctCount: Int,
        val wrongCount: Int,
        val partialCount: Int,
        val wrongQuestionsSaved: Int,
        val abilityUpdates: Map<String, Int>
    )

    suspend fun analyzeExam(imageUri: Uri): ExamAnalysisResult = withContext(Dispatchers.IO) {
        // 【修复】使用 use 确保 InputStream 在异常时也能正确关闭
        val originalBytes = app.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取图片")
        
        android.util.Log.d("ExamAnalyzer", "原始图片大小: ${originalBytes.size / 1024}KB")
        
        // 如果图片超过800KB或尺寸过大，进行压缩
        val compressedBytes = if (originalBytes.size > 800 * 1024) {
            compressImage(originalBytes)
        } else {
            // 即使小于800KB，也检查是否需要尺寸压缩
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size)
            if (bitmap != null && (bitmap.width > 1024 || bitmap.height > 1024)) {
                compressImage(originalBytes)
            } else {
                originalBytes
            }
        }
        
        android.util.Log.d("ExamAnalyzer", "压缩后图片大小: ${compressedBytes.size / 1024}KB")
        
        val base64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)

        // 根据识别模式选择不同的处理方式
        val recognitionMode = app.systemConfigRepository.getSystemConfigSync()?.recognitionMode ?: "ocr"
        android.util.Log.d("ExamAnalyzer", "当前识别模式: $recognitionMode")
        
        val response = if (recognitionMode == "ai_direct") {
            // AI全模态模式：直接让AI识别并分析图片
            android.util.Log.d("ExamAnalyzer", "使用AI全模态模式，直接识别和分析")
            AIDispatcher.analyzeExamDirect(base64)
        } else {
            // OCR模式：先提取文本，再分析
            android.util.Log.d("ExamAnalyzer", "使用OCR模式，两阶段识别")
            AIDispatcher.analyzeExamWithTwoStage(base64)
        }
        
        if (response.isBlank()) {
            throw IllegalStateException("AI 识别失败，请检查网络或 API 配置")
        }

        android.util.Log.d("ExamAnalyzer", "AI原始响应: $response")
        
        // 检查是否返回了特殊标记
        if (response.contains("<|observation|>") || response.contains("<|assistant|>")) {
            android.util.Log.e("ExamAnalyzer", "AI返回特殊标记，可能图片不清晰或无法识别")
            android.util.Log.e("ExamAnalyzer", "原始响应: $response")
            throw IllegalStateException("AI无法识别图片内容，请确保：\n1. 图片清晰可读\n2. 光线充足\n3. 试卷平整无褶皱\n4. 包含完整题目")
        }

        val jsonArray = extractJsonArray(response)
        val records = mutableListOf<ExamRecord>()
        val wrongQuestions = mutableListOf<WrongQuestion>()
        val abilityUpdates = mutableMapOf<String, Pair<Int, Int>>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val questionNumber = obj.optString("questionNumber", "${i+1}")
            val userAnswer = obj.optString("userAnswer", "")
            val standardAnswer = obj.optString("standardAnswer", "")
            val isCorrectStr = obj.optString("isCorrect", "wrong")
            val knowledgePoint = obj.optString("knowledgePoint", "未知")
            val questionType = obj.optString("questionType", "未知")
            val difficulty = obj.optInt("difficulty", 3)
            val errorReason = obj.optString("errorReason", "")

            // 使用KnowledgePointMatcher匹配知识点和学科
            val (matchedKnowledgePoint, subject) = KnowledgePointMatcher.matchKnowledgePoint(knowledgePoint)
            val kpLower = matchedKnowledgePoint.lowercase()
            if (subject == "其他" && (
                kpLower.contains("怎么") || 
                kpLower.contains("如何") || 
                kpLower.contains("使用") || 
                kpLower.contains("deepseek")
            )) {
                android.util.Log.w("ExamAnalyzer", "丢弃包含敏感关键词的知识点: $matchedKnowledgePoint")
                continue
            }

            val isCorrect = when (isCorrectStr.lowercase()) {
                "correct" -> true
                "partial" -> false
                else -> false
            }

            val judgmentResult = when (isCorrectStr.lowercase()) {
                "correct" -> ExamRecord.JudgmentResult.CORRECT
                "wrong" -> ExamRecord.JudgmentResult.INCORRECT
                else -> ExamRecord.JudgmentResult.UNKNOWN
            }

            val record = ExamRecord(
                imagePath = imageUri.toString(),
                multimodalResult = obj.toString(),
                judgmentResult = judgmentResult,
                relatedKnowledgePoints = matchedKnowledgePoint,
                uploadTime = System.currentTimeMillis(),
                isProcessed = true
            )
            records.add(record)

            val current = abilityUpdates[matchedKnowledgePoint] ?: (0 to 0)
            abilityUpdates[matchedKnowledgePoint] = (current.first + (if (isCorrect) 1 else 0)) to (current.second + 1)

            if (!isCorrect) {
                val existingWrong = app.wrongQuestionRepository.getWrongQuestionByExamPointSync(matchedKnowledgePoint)
                val wrongQuestion: WrongQuestion
                if (existingWrong != null) {
                    val newErrorCount = existingWrong.errorCount + 1
                    wrongQuestion = existingWrong.copy(
                        errorCount = newErrorCount,
                        isHighFreq = newErrorCount >= 2,
                        lastErrorTime = System.currentTimeMillis()
                    )
                } else {
                    wrongQuestion = WrongQuestion(
                        examPoint = matchedKnowledgePoint,
                        subject = subject, // 使用 AI 分配的科目
                        errorType = when {
                            errorReason.contains("计算") -> WrongQuestion.ErrorType.CALCULATION_ERROR
                            errorReason.contains("概念") -> WrongQuestion.ErrorType.CONCEPT_CONFUSION
                            errorReason.contains("审题") -> WrongQuestion.ErrorType.MISREAD
                            else -> WrongQuestion.ErrorType.OTHER
                        },
                        errorCount = 1,
                        questionFeature = obj.toString(),
                        inputMethod = WrongQuestion.InputMethod.MULTIMODAL_SCAN,
                        isHighFreq = false,
                        firstErrorTime = System.currentTimeMillis(),
                        lastErrorTime = System.currentTimeMillis()
                    )
                }
                wrongQuestions.add(wrongQuestion)
            }
        }

        app.examRecordRepository.insertRecords(records)

        var wrongSaved = 0
        wrongQuestions.forEach { wq ->
            if (wq.id == 0L) {
                app.wrongQuestionRepository.insertWrongQuestion(wq)
            } else {
                app.wrongQuestionRepository.updateWrongQuestion(wq)
            }
            wrongSaved++
        }

        val finalAbilityMap = mutableMapOf<String, Int>()
        abilityUpdates.forEach { (knowledgePoint, stats) ->
            val (correct, total) = stats
            // 使用KnowledgePointMatcher匹配知识点和学科
            val (matchedKnowledgePoint, subject) = KnowledgePointMatcher.matchKnowledgePoint(knowledgePoint)
            val existingAbility = app.knowledgePointAbilityRepository.getAbilityByKnowledgePoint(matchedKnowledgePoint)
            if (existingAbility != null) {
                val newCorrectRate = if (total > 0) correct.toFloat() / total else existingAbility.correctRate
                val isCorrect = correct > 0
                // 使用IRT模型更新能力值（替代旧的calculateAbilityAfterAnswer）
                val updated = AbilityCalculator.processAnswerWithIRT(
                    ability = existingAbility,
                    isCorrect = isCorrect
                )
                app.knowledgePointAbilityRepository.updateAbility(updated)
                finalAbilityMap[matchedKnowledgePoint] = updated.abilityScore
                
                // 更新维度分（如果有关联的维度）
                existingAbility.dimensionId?.let { dimensionId ->
                    updateDimensionScore(dimensionId, isCorrect, existingAbility.examFrequency)
                }
            } else {
                val newAbility = KnowledgePointAbility(
                    subject = subject,
                    knowledgePoint = matchedKnowledgePoint,
                    abilityScore = 50,
                    correctRate = correct.toFloat() / total,
                    timeDecayFactor = 1.0f,
                    errorPenaltyFactor = 1.0f,
                    examFrequency = 3,
                    updateTime = System.currentTimeMillis()
                )
                app.knowledgePointAbilityRepository.insertAbility(newAbility)
                finalAbilityMap[matchedKnowledgePoint] = 50
            }
        }

        val totalQuestions = jsonArray.length()
        val correctCount = records.count { it.judgmentResult == ExamRecord.JudgmentResult.CORRECT }
        val wrongCount = records.count { it.judgmentResult == ExamRecord.JudgmentResult.INCORRECT }

        ExamAnalysisResult(
            totalQuestions = totalQuestions,
            correctCount = correctCount,
            wrongCount = wrongCount,
            partialCount = 0,
            wrongQuestionsSaved = wrongSaved,
            abilityUpdates = finalAbilityMap
        )
    }

    private fun extractJsonArray(response: String): JSONArray {
        // 首先清理可能的markdown代码块标记
        var cleanedResponse = response.trim()
        
        // 移除开头的 ```json 或 ``` 标记
        if (cleanedResponse.startsWith("```json")) {
            cleanedResponse = cleanedResponse.substring(7)
        } else if (cleanedResponse.startsWith("```")) {
            cleanedResponse = cleanedResponse.substring(3)
        }
        
        // 移除结尾的 ``` 标记
        if (cleanedResponse.endsWith("```")) {
            cleanedResponse = cleanedResponse.substring(0, cleanedResponse.length - 3)
        }
        
        cleanedResponse = cleanedResponse.trim()
        
        android.util.Log.d("ExamAnalyzer", "清理后的响应前100字符: ${cleanedResponse.take(100)}")
        
        // 尝试直接解析整个响应为JSON数组
        try {
            return JSONArray(cleanedResponse)
        } catch (e: Exception) {
            android.util.Log.w("ExamAnalyzer", "直接解析失败，尝试提取JSON数组: ${e.message}")
        }
        
        // 如果直接解析失败，使用正则提取JSON数组
        // 使用更强大的正则：匹配最外层的完整JSON数组
        val jsonPattern = Regex("\\[[\\s\\S]*\\]")
        val matchResult = jsonPattern.find(cleanedResponse)
        if (matchResult != null) {
            try {
                val jsonString = matchResult.value
                android.util.Log.d("ExamAnalyzer", "提取到的JSON长度: ${jsonString.length}")
                return JSONArray(jsonString)
            } catch (e: Exception) {
                android.util.Log.e("ExamAnalyzer", "解析JSON数组失败: ${e.message}")
                android.util.Log.e("ExamAnalyzer", "提取的JSON片段: ${matchResult.value.take(200)}")
                android.util.Log.e("ExamAnalyzer", "原始响应: $response")
                throw e
            }
        }
        
        // 【容错处理】如果仍然失败，尝试修复不完整的JSON
        android.util.Log.w("ExamAnalyzer", "标准解析失败，尝试修复不完整JSON")
        val fixedJson = fixIncompleteJson(cleanedResponse)
        if (fixedJson != null) {
            try {
                android.util.Log.d("ExamAnalyzer", "修复后的JSON长度: ${fixedJson.length}")
                return JSONArray(fixedJson)
            } catch (e: Exception) {
                android.util.Log.e("ExamAnalyzer", "修复后仍然解析失败: ${e.message}")
            }
        }
        
        // 如果没有找到JSON数组，抛出异常
        android.util.Log.e("ExamAnalyzer", "未找到JSON数组，原始响应: $response")
        android.util.Log.e("ExamAnalyzer", "清理后的响应: $cleanedResponse")
        
        // 检查是否是纯文本（非JSON格式）
        if (!cleanedResponse.contains("[") && !cleanedResponse.contains("{")) {
            throw IllegalStateException(
                "AI返回的不是JSON格式，可能是Prompt设置问题。\n" +
                "请尝试：\n" +
                "1. 重新拍照，确保试卷清晰\n" +
                "2. 检查API配置是否正确\n" +
                "3. 联系开发者修复Prompt"
            )
        }
        
        throw IllegalStateException("无法解析AI返回的JSON，请重试或联系开发者")
    }
    
    /**
     * 修复不完整的JSON字符串
     * @param json 可能不完整的JSON字符串
     * @return 修复后的JSON字符串，如果无法修复则返回null
     */
    private fun fixIncompleteJson(json: String): String? {
        var fixed = json.trim()
        
        // 步骤①：修复缺失的括号
        if (fixed.startsWith("[") && !fixed.endsWith("]")) {
            android.util.Log.w("ExamAnalyzer", "检测到JSON数组缺少结尾 ]，尝试修复")
            
            // 从后往前找最后一个完整的 }
            val lastBraceIndex = fixed.lastIndexOf('}')
            if (lastBraceIndex > 0) {
                // 截取到最后一个完整的对象，然后补上 ]
                fixed = fixed.substring(0, lastBraceIndex + 1) + "]"
                android.util.Log.d("ExamAnalyzer", "已补全JSON数组结尾，新长度: ${fixed.length}")
            } else {
                android.util.Log.w("ExamAnalyzer", "未找到完整的对象结尾，无法自动修复")
                return null
            }
        }
        
        // 步骤②：修复行内未终止的字符串（移除字符串值内部的换行符）
        // 这个比较简单粗暴：将多行字符串合并为单行
        // 注意：这只适用于简单的JSON，复杂嵌套可能需要更智能的处理
        fixed = fixed.replace("\"[^\"]*\n[^\"]*\"".toRegex()) { match ->
            match.value.replace("\n", "\\n")
        }
        
        // 再次尝试验证是否为合法JSON
        return if (fixed.startsWith("[") && fixed.contains("}")) {
            fixed
        } else {
            null
        }
    }
    
    /**
     * 更新维度能力分
     */
    private suspend fun updateDimensionScore(dimensionId: Long, isCorrect: Boolean, difficulty: Int) {
        val currentDim = app.userDimensionAbilityRepository.getByDimensionId(dimensionId)
        val (newScore, confidence) = calculator.calculateDimensionScore(
            currentDim,
            isCorrect,
            difficulty
        )
        val updatedDim = com.example.gaokaoaiplanner.data.local.entity.UserDimensionAbility(
            id = currentDim?.id ?: 0,
            dimensionId = dimensionId,
            abilityScore = newScore,
            confidenceLevel = confidence,
            sampleCount = (currentDim?.sampleCount ?: 0) + 1,
            lastUpdated = System.currentTimeMillis()
        )
        app.userDimensionAbilityRepository.insertOrUpdate(updatedDim)
    }

    /**
     * 解析 AI 响应为临时题目列表（不入库）
     * @param response AI 返回的 JSON 字符串
     * @return 题目列表
     */
    fun parseExamResponse(response: String): List<ExamQuestionItem> {
        val jsonArray = extractJsonArray(response)
        val items = mutableListOf<ExamQuestionItem>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val questionNumber = obj.optString("questionNumber", "${i+1}")
            val userAnswer = obj.optString("userAnswer", "")
            val standardAnswer = obj.optString("standardAnswer", "")
            val isCorrectStr = obj.optString("isCorrect", "wrong")
            val knowledgePoint = obj.optString("knowledgePoint", "未知")
            val questionType = obj.optString("questionType", "未知")
            val difficulty = obj.optInt("difficulty", 3)
            val errorReason = obj.optString("errorReason", "")
            val confidence = obj.optDouble("confidence", 0.8).toFloat() // 默认为0.8

            val aiJudgedCorrect = when (isCorrectStr.lowercase()) {
                "correct" -> true
                else -> false
            }

            items.add(ExamQuestionItem(
                questionNumber = questionNumber,
                userAnswer = userAnswer,
                standardAnswer = standardAnswer,
                aiJudgedCorrect = aiJudgedCorrect,
                userConfirmedCorrect = aiJudgedCorrect, // 默认与 AI 判断一致
                knowledgePoint = knowledgePoint,
                questionType = questionType,
                difficulty = difficulty,
                errorReason = errorReason,
                confidence = confidence
            ))
        }

        return items
    }

    /**
     * 提交确认后的结果并入库
     * @param imageUri 图片 URI
     * @param confirmedItems 用户确认后的题目列表
     * @return 分析结果
     */
    suspend fun commitConfirmedResults(
        imageUri: Uri,
        confirmedItems: List<ExamQuestionItem>
    ): ExamAnalysisResult = withContext(Dispatchers.IO) {
        val records = mutableListOf<ExamRecord>()
        val wrongQuestions = mutableListOf<WrongQuestion>()
        val abilityUpdates = mutableMapOf<String, Pair<Int, Int>>()

        // 1. 创建 ExamRecord 和统计信息
        confirmedItems.forEach { item ->
            val judgmentResult = if (item.userConfirmedCorrect) {
                ExamRecord.JudgmentResult.CORRECT
            } else {
                ExamRecord.JudgmentResult.INCORRECT
            }

            val record = ExamRecord(
                imagePath = imageUri.toString(),
                multimodalResult = "",
                judgmentResult = judgmentResult,
                relatedKnowledgePoints = item.knowledgePoint,
                uploadTime = System.currentTimeMillis(),
                isProcessed = true
            )
            records.add(record)

            val current = abilityUpdates[item.knowledgePoint] ?: (0 to 0)
            abilityUpdates[item.knowledgePoint] = 
                (current.first + (if (item.userConfirmedCorrect) 1 else 0)) to (current.second + 1)

            // 2. 处理错题
            if (!item.userConfirmedCorrect) {
                val existingWrong = app.wrongQuestionRepository.getWrongQuestionByExamPointSync(item.knowledgePoint)
                val wrongQuestion: WrongQuestion
                if (existingWrong != null) {
                    val newErrorCount = existingWrong.errorCount + 1
                    wrongQuestion = existingWrong.copy(
                        errorCount = newErrorCount,
                        isHighFreq = newErrorCount >= 2,
                        lastErrorTime = System.currentTimeMillis(),
                        // 更新更多信息
                        questionContent = if (existingWrong.questionContent.isEmpty()) item.knowledgePoint else existingWrong.questionContent,
                        userAnswer = if (existingWrong.userAnswer.isEmpty()) item.userAnswer else existingWrong.userAnswer,
                        correctAnswer = if (existingWrong.correctAnswer.isEmpty()) item.standardAnswer else existingWrong.correctAnswer,
                        errorReason = if (existingWrong.errorReason.isEmpty()) item.errorReason else existingWrong.errorReason,
                        difficulty = if (existingWrong.difficulty == 3) item.difficulty else existingWrong.difficulty
                    )
                } else {
                    // 【修复】使用 KnowledgePointMatcher 匹配科目
                    val (matchedKnowledgePoint, subject) = KnowledgePointMatcher.matchKnowledgePoint(item.knowledgePoint)
                    wrongQuestion = WrongQuestion(
                        examPoint = matchedKnowledgePoint,
                        subject = subject,
                        errorType = when {
                            item.errorReason.contains("计算") -> WrongQuestion.ErrorType.CALCULATION_ERROR
                            item.errorReason.contains("概念") -> WrongQuestion.ErrorType.CONCEPT_CONFUSION
                            item.errorReason.contains("审题") -> WrongQuestion.ErrorType.MISREAD
                            item.errorReason.contains("方法") -> WrongQuestion.ErrorType.METHOD_WRONG
                            else -> WrongQuestion.ErrorType.OTHER
                        },
                        errorCount = 1,
                        questionFeature = "",
                        inputMethod = WrongQuestion.InputMethod.MULTIMODAL_SCAN,
                        isHighFreq = false,
                        firstErrorTime = System.currentTimeMillis(),
                        lastErrorTime = System.currentTimeMillis(),
                        // 【新增】完整记录题目信息
                        questionContent = item.knowledgePoint,
                        userAnswer = item.userAnswer,
                        correctAnswer = item.standardAnswer,
                        errorReason = item.errorReason,
                        difficulty = item.difficulty,
                        knowledgeTags = item.questionType
                    )
                }
                wrongQuestions.add(wrongQuestion)
            }
        }

        // 3. 入库 ExamRecord
        app.examRecordRepository.insertRecords(records)

        // 4. 入库/更新 WrongQuestion
        var wrongSaved = 0
        wrongQuestions.forEach { wq ->
            if (wq.id == 0L) {
                app.wrongQuestionRepository.insertWrongQuestion(wq)
            } else {
                app.wrongQuestionRepository.updateWrongQuestion(wq)
            }
            wrongSaved++
        }

        // 5. 更新知识点能力分和维度分
        val finalAbilityMap = mutableMapOf<String, Int>()
        abilityUpdates.forEach { (knowledgePoint, stats) ->
            val (correct, total) = stats
            // 使用KnowledgePointMatcher匹配知识点和学科
            val (matchedKnowledgePoint, subject) = KnowledgePointMatcher.matchKnowledgePoint(knowledgePoint)
            val existingAbility = app.knowledgePointAbilityRepository.getAbilityByKnowledgePoint(matchedKnowledgePoint)
            if (existingAbility != null) {
                val newCorrectRate = if (total > 0) correct.toFloat() / total else existingAbility.correctRate
                val isCorrect = correct > 0
                // 使用IRT模型更新能力值（替代旧的calculateAbilityAfterAnswer）
                val updated = AbilityCalculator.processAnswerWithIRT(
                    ability = existingAbility,
                    isCorrect = isCorrect
                )
                app.knowledgePointAbilityRepository.updateAbility(updated)
                finalAbilityMap[matchedKnowledgePoint] = updated.abilityScore

                // 更新维度分
                existingAbility.dimensionId?.let { dimensionId ->
                    updateDimensionScore(dimensionId, isCorrect, existingAbility.examFrequency)
                }
            } else {
                val newAbility = KnowledgePointAbility(
                    subject = subject,
                    knowledgePoint = matchedKnowledgePoint,
                    abilityScore = 50,
                    correctRate = correct.toFloat() / total,
                    timeDecayFactor = 1.0f,
                    errorPenaltyFactor = 1.0f,
                    examFrequency = 3,
                    updateTime = System.currentTimeMillis()
                )
                app.knowledgePointAbilityRepository.insertAbility(newAbility)
                finalAbilityMap[matchedKnowledgePoint] = 50
            }
        }

        val totalQuestions = confirmedItems.size
        val correctCount = records.count { it.judgmentResult == ExamRecord.JudgmentResult.CORRECT }
        val wrongCount = records.count { it.judgmentResult == ExamRecord.JudgmentResult.INCORRECT }

        ExamAnalysisResult(
            totalQuestions = totalQuestions,
            correctCount = correctCount,
            wrongCount = wrongCount,
            partialCount = 0,
            wrongQuestionsSaved = wrongSaved,
            abilityUpdates = finalAbilityMap
        )
    }
    
    /**
     * 压缩图片（最大边长1920px，JPEG质量80%）
     */
    private fun compressImage(originalBytes: ByteArray): ByteArray {
        return try {
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(originalBytes, 0, originalBytes.size)
                ?: return originalBytes
            
            // 第一步：尺寸压缩（限制最大边长为1920）
            val maxDimension = 1920
            val scaledBitmap = if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
                val scale = minOf(
                    maxDimension.toFloat() / bitmap.width,
                    maxDimension.toFloat() / bitmap.height
                )
                android.graphics.Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt(),
                    (bitmap.height * scale).toInt(),
                    true
                ).also { 
                    if (it != bitmap) bitmap.recycle()
                }
            } else {
                bitmap
            }
            
            android.util.Log.d("ExamAnalyzer", "缩放后尺寸: ${scaledBitmap.width}x${scaledBitmap.height}")
            
            // 第二步：质量压缩（固定80%质量）
            val quality = 80
            val output = ByteArrayOutputStream()
            scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, quality, output)
            
            scaledBitmap.recycle()
            
            android.util.Log.d("ExamAnalyzer", "压缩后大小: ${output.size() / 1024}KB, 质量: $quality%")
            output.toByteArray()
        } catch (e: Exception) {
            android.util.Log.e("ExamAnalyzer", "图片压缩失败: ${e.message}")
            originalBytes
        }
    }
}