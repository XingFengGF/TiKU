package com.example.gaokaoaiplanner.data.repository

import com.example.gaokaoaiplanner.data.local.dao.WrongQuestionDao
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import kotlinx.coroutines.flow.Flow

class WrongQuestionRepository(
    private val wrongQuestionDao: WrongQuestionDao
) {

    fun getAllWrongQuestions(): Flow<List<WrongQuestion>> =
        wrongQuestionDao.getAllWrongQuestions()

    fun getWrongQuestionsByExamPoint(examPoint: String): Flow<List<WrongQuestion>> =
        wrongQuestionDao.getWrongQuestionsByExamPoint(examPoint)

    fun getWrongQuestionsByErrorType(errorType: WrongQuestion.ErrorType): Flow<List<WrongQuestion>> =
        wrongQuestionDao.getWrongQuestionsByErrorType(errorType)

    suspend fun getWrongQuestionById(id: Long): WrongQuestion? =
        wrongQuestionDao.getWrongQuestionById(id)

    fun getWrongQuestionsByKnowledgePoint(knowledgePointId: Long): Flow<List<WrongQuestion>> =
        wrongQuestionDao.getWrongQuestionsByKnowledgePoint(knowledgePointId)

    suspend fun insertWrongQuestion(wrongQuestion: WrongQuestion): Long =
        wrongQuestionDao.insertWrongQuestion(wrongQuestion)

    suspend fun updateWrongQuestion(wrongQuestion: WrongQuestion) =
        wrongQuestionDao.updateWrongQuestion(wrongQuestion)

    suspend fun deleteWrongQuestion(wrongQuestion: WrongQuestion) =
        wrongQuestionDao.deleteWrongQuestion(wrongQuestion)

    suspend fun deleteWrongQuestionById(id: Long) =
        wrongQuestionDao.deleteWrongQuestionById(id)

    suspend fun deleteAllWrongQuestions() =        wrongQuestionDao.deleteAllWrongQuestions()

    suspend fun getWrongQuestionByExamPointSync(examPoint: String): WrongQuestion? =        wrongQuestionDao.getWrongQuestionByExamPoint(examPoint)

    fun getHighFreqWrongQuestions(): Flow<List<WrongQuestion>> =        wrongQuestionDao.getHighFreqWrongQuestions()

    suspend fun getAllWrongQuestionsSync(): List<WrongQuestion> =        wrongQuestionDao.getAllWrongQuestionsSync()

    suspend fun getWrongQuestionsBySubjectSync(subject: String): List<WrongQuestion> =
        wrongQuestionDao.getWrongQuestionsBySubjectSync(subject)

    suspend fun recordCorrectAnswer(wrongQuestion: WrongQuestion): WrongQuestion {
        val updatedQuestion = wrongQuestion.copy(
            correctCount = wrongQuestion.correctCount + 1
        )
        updateWrongQuestion(updatedQuestion)
        
        // 检查是否需要移出高频错题
        if (updatedQuestion.isHighFreq && updatedQuestion.correctCount >= 5) {
            val downgradedQuestion = updatedQuestion.copy(
                isHighFreq = false,
                correctCount = 0
            )
            updateWrongQuestion(downgradedQuestion)
            return downgradedQuestion
        }
        
        return updatedQuestion
    }

    suspend fun recordWrongAnswer(wrongQuestion: WrongQuestion): WrongQuestion {
        val updatedQuestion = wrongQuestion.copy(
            errorCount = wrongQuestion.errorCount + 1,
            correctCount = 0, // 答错后重置连续答对次数
            lastErrorTime = System.currentTimeMillis()
        )
        updateWrongQuestion(updatedQuestion)
        return updatedQuestion
    }

    suspend fun downgradeHighFreqQuestions() {
        val allQuestions = getAllWrongQuestionsSync()
        allQuestions.forEach { question ->
            if (question.isHighFreq && question.correctCount >= 5) {
                val downgradedQuestion = question.copy(
                    isHighFreq = false,
                    correctCount = 0
                )
                updateWrongQuestion(downgradedQuestion)
            }
        }
    }

    // ===== 5级进阶复习系统 =====

    /**
     * 获取错题的掌握等级（1-5级）
     */
    fun getMasteryLevel(wrongQuestion: WrongQuestion): Int {
        return when {
            wrongQuestion.correctCount >= 5 -> 5  // 已攻克
            wrongQuestion.correctCount >= 3 -> 4
            wrongQuestion.correctCount >= 2 -> 3
            wrongQuestion.correctCount >= 1 -> 2
            else -> 1  // 新错题
        }
    }

    /**
     * 获取今日需复习的错题（基于Leitner盒子算法）
     */
    suspend fun getTodayReviewQuestions(): List<WrongQuestion> {
        val all = getAllWrongQuestionsSync()
        val now = System.currentTimeMillis()
        val oneDay = 24 * 60 * 60 * 1000L

        return all.filter { wq ->
            val level = getMasteryLevel(wq)
            val lastTime = wq.lastErrorTime
            val interval = when (level) {
                1 -> oneDay        // 1天后复习
                2 -> 3 * oneDay    // 3天后
                3 -> 7 * oneDay    // 7天后
                4 -> 14 * oneDay   // 14天后
                else -> Long.MAX_VALUE  // 5级已归档
            }
            now - lastTime >= interval && level < 5
        }
    }

    /**
     * 按掌握等级获取错题
     */
    suspend fun getWrongQuestionsByLevel(level: Int): List<WrongQuestion> {
        val all = getAllWrongQuestionsSync()
        return if (level == 0) {
            all  // 0表示全部
        } else {
            all.filter { getMasteryLevel(it) == level }
        }
    }
}