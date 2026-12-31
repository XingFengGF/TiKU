package com.example.gaokaoaiplanner.core.ocr

import android.util.Log
import com.example.gaokaoaiplanner.model.ExamQuestionItem
import io.mockk.every
import io.mockk.mockkStatic
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class ExamAnalyzerTest {

    @Before
    fun setUp() {
        // Mock Android Log class
        mockkStatic(Log::class)
        every { Log.d(any(), any<String>()) } returns 0
        every { Log.e(any(), any<String>()) } returns 0
        every { Log.w(any(), any<String>()) } returns 0
    }

    @Test
    fun `parseExamResponse should parse valid JSON correctly`() {
        val jsonResponse = """
            [
                {
                    "questionNumber": "1",
                    "userAnswer": "A",
                    "standardAnswer": "A",
                    "isCorrect": "correct",
                    "knowledgePoint": "函数",
                    "questionType": "选择题",
                    "difficulty": 3,
                    "errorReason": "",
                    "confidence": 0.9
                },
                {
                    "questionNumber": "2",
                    "userAnswer": "B",
                    "standardAnswer": "C",
                    "isCorrect": "wrong",
                    "knowledgePoint": "几何",
                    "questionType": "填空题",
                    "difficulty": 4,
                    "errorReason": "计算错误",
                    "confidence": 0.8
                }
            ]
        """.trimIndent()
        
        val result = ExamAnalyzer.parseExamResponse(jsonResponse)
        
        assertEquals(2, result.size)
        
        val firstItem = result[0]
        assertEquals("1", firstItem.questionNumber)
        assertEquals("A", firstItem.userAnswer)
        assertEquals("A", firstItem.standardAnswer)
        assertTrue(firstItem.aiJudgedCorrect)
        assertEquals("函数", firstItem.knowledgePoint)
        assertEquals("选择题", firstItem.questionType)
        assertEquals(3, firstItem.difficulty)
        assertEquals("", firstItem.errorReason)
        assertEquals(0.9f, firstItem.confidence, 0.01f)
        
        val secondItem = result[1]
        assertEquals("2", secondItem.questionNumber)
        assertEquals("B", secondItem.userAnswer)
        assertEquals("C", secondItem.standardAnswer)
        assertFalse(secondItem.aiJudgedCorrect)
        assertEquals("几何", secondItem.knowledgePoint)
        assertEquals("填空题", secondItem.questionType)
        assertEquals(4, secondItem.difficulty)
        assertEquals("计算错误", secondItem.errorReason)
        assertEquals(0.8f, secondItem.confidence, 0.01f)
    }

    @Test
    fun `parseExamResponse should handle missing fields`() {
        val jsonResponse = """
            [
                {
                    "questionNumber": "1",
                    "isCorrect": "correct"
                }
            ]
        """.trimIndent()
        
        val result = ExamAnalyzer.parseExamResponse(jsonResponse)
        
        assertEquals(1, result.size)
        val item = result[0]
        assertEquals("1", item.questionNumber)
        assertEquals("", item.userAnswer)
        assertEquals("", item.standardAnswer)
        assertTrue(item.aiJudgedCorrect)
        assertEquals("未知", item.knowledgePoint)
        assertEquals("未知", item.questionType)
        assertEquals(3, item.difficulty)
        assertEquals("", item.errorReason)
        assertEquals(0.8f, item.confidence, 0.01f)
    }

    @Test
    fun `parseExamResponse should handle partial correctness`() {
        val jsonResponse = """
            [
                {
                    "questionNumber": "1",
                    "isCorrect": "partial"
                }
            ]
        """.trimIndent()
        
        val result = ExamAnalyzer.parseExamResponse(jsonResponse)
        
        assertEquals(1, result.size)
        val item = result[0]
        assertFalse(item.aiJudgedCorrect)
    }

    @Test
    fun `parseExamResponse should return empty list for empty JSON array`() {
        val jsonResponse = "[]"
        
        val result = ExamAnalyzer.parseExamResponse(jsonResponse)
        
        assertTrue(result.isEmpty())
    }
}
