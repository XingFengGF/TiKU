package com.example.gaokaoaiplanner.ui.assessment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.gaokaoaiplanner.core.analyzer.AdaptiveTestEngine

import com.example.gaokaoaiplanner.databinding.FragmentAdaptiveTestBinding
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import kotlin.math.pow

/**
 * 自适应测试界面
 * 基于IRT选择信息量最大的题目，实现个性化测试
 */
class AdaptiveTestFragment : Fragment() {

    private var _binding: FragmentAdaptiveTestBinding? = null
    private val binding get() = _binding!!
    private lateinit var testEngine: AdaptiveTestEngine
    
    data class QuestionInfo(
        val id: Long,
        val content: String,
        val knowledgePoint: String,
        val knowledgePointId: Long,
        val difficulty: Float?,
        val discrimination: Float?,
        val guessing: Float?,
        val upperBound: Float?
    )

    // 测试状态
    data class TestState(
        val currentQuestion: QuestionInfo? = null,
        val currentTheta: Double = 0.0,
        val thetaStandardError: Double = 1.0,
        val answeredQuestions: List<Pair<QuestionInfo, Boolean>> = emptyList(),
        val testLength: Int = 0,
        val isComplete: Boolean = false
    )
    
    // 测试报告
    data class TestReport(
        val abilityScore: Float,
        val accuracy: Float,
        val correctCount: Int,
        val totalQuestions: Int,
        val testLength: Int,
        val errorPatterns: List<ErrorPattern>,
        val recommendations: List<String>
    )
    
    data class ErrorPattern(
        val knowledgePoint: String,
        val errorCount: Int,
        val errorRate: Float
    )
    
    private var testState: TestState? = null
    private var questions: List<QuestionInfo> = emptyList()
    private var remainingQuestions: List<QuestionInfo> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdaptiveTestBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 初始化测试引擎
        testEngine = AdaptiveTestEngine

        // 加载测试题目
        loadQuestions()

        // 设置按钮点击事件
        binding.btnStartTest.setOnClickListener {
            startTest()
        }

        binding.btnSubmitAnswer.setOnClickListener {
            submitAnswer()
        }

        binding.btnNextQuestion.setOnClickListener {
            nextQuestion()
        }

        binding.btnFinishTest.setOnClickListener {
            finishTest()
        }
    }

    /**
     * 加载测试题目
     */
    private fun loadQuestions() {
        // 这里应该从数据库或网络加载题目
        // 示例：加载模拟题目
        questions = generateMockQuestions()
        binding.tvQuestionCount.text = "共 ${questions.size} 道题目"
    }

    /**
     * 开始测试
     */
    private fun startTest() {
        if (questions.isEmpty()) {
            binding.tvTestStatus.text = "没有可用的测试题目"
            return
        }

        // 初始化测试状态
        remainingQuestions = questions.shuffled()
        testState = TestState(
            currentQuestion = remainingQuestions.firstOrNull(),
            currentTheta = 0.0,
            thetaStandardError = 1.0,
            answeredQuestions = emptyList(),
            testLength = 0,
            isComplete = false
        )
        updateTestUI()

        // 隐藏开始按钮，显示测试界面
        binding.startTestContainer.visibility = View.GONE
        binding.testContainer.visibility = View.VISIBLE
    }

    /**
     * 提交答案
     */
    private fun submitAnswer() {
        val isCorrect = binding.radioGroupAnswer.checkedRadioButtonId == binding.radioCorrect.id
        
        testState?.let { state ->
            // 处理答题结果
            val currentQuestion = state.currentQuestion
            if (currentQuestion != null) {
                val updatedAnsweredQuestions = state.answeredQuestions + Pair(currentQuestion, isCorrect)
                val newTheta = calculateNewTheta(state.currentTheta, currentQuestion, isCorrect)
                val newStandardError = calculateStandardError(newTheta, updatedAnsweredQuestions)
                
                testState = state.copy(
                    answeredQuestions = updatedAnsweredQuestions,
                    currentTheta = newTheta,
                    thetaStandardError = newStandardError,
                    testLength = state.testLength + 1
                )
                
                // 选择下一题
                selectNextQuestion()
            }
            
            updateTestUI()

            // 显示答题结果
            binding.answerResultContainer.visibility = View.VISIBLE
            binding.tvAnswerResult.text = if (isCorrect) "回答正确！" else "回答错误"
        }
    }

    /**
     * 下一题
     */
    private fun nextQuestion() {
        // 隐藏答案结果，准备下一题
        binding.answerResultContainer.visibility = View.GONE
        updateTestUI()
    }

    /**
     * 结束测试
     */
    private fun finishTest() {
        testState?.let { state ->
            val report = generateTestReport(state)
            showTestReport(report)
        }
    }

    /**
     * 更新测试UI
     */
    private fun updateTestUI() {
        testState?.let { state ->
            // 更新测试状态
            binding.tvTestStatus.text = "测试进度: ${state.testLength}/$MAX_TEST_LENGTH"
            binding.tvCurrentTheta.text = "当前能力: ${String.format("%.2f", state.currentTheta)}"
            binding.tvStandardError.text = "标准误: ${String.format("%.3f", state.thetaStandardError)}"

            // 更新当前题目
            state.currentQuestion?.let { question ->
                binding.tvQuestionText.text = question.content
                binding.tvQuestionKnowledgePoint.text = "知识点: ${question.knowledgePoint}"
                binding.tvQuestionDifficulty.text = "难度: ${String.format("%.2f", question.difficulty ?: 0f)}"

                // 重置答案选择
                binding.radioGroupAnswer.clearCheck()
            }

            // 更新按钮状态
            binding.btnSubmitAnswer.isEnabled = state.currentQuestion != null
            binding.btnNextQuestion.isEnabled = state.currentQuestion != null
            binding.btnFinishTest.isEnabled = state.isComplete

            // 如果测试完成，显示完成提示
            if (state.isComplete) {
                binding.tvTestStatus.text = "测试完成！"
                binding.btnFinishTest.visibility = View.VISIBLE
                binding.btnSubmitAnswer.isEnabled = false
                binding.btnNextQuestion.isEnabled = false
            }
        }
    }

    /**
     * 显示测试报告
     */
    private fun showTestReport(report: TestReport) {
        // 隐藏测试界面，显示报告界面
        binding.testContainer.visibility = View.GONE
        binding.reportContainer.visibility = View.VISIBLE

        // 更新报告内容
        binding.tvReportAbilityScore.text = "能力分: ${report.abilityScore}"
        binding.tvReportAccuracy.text = "准确率: ${(report.accuracy * 100).toInt()}%"
        binding.tvReportCorrectCount.text = "正确: ${report.correctCount}/${report.totalQuestions}"
        binding.tvReportTestLength.text = "测试长度: ${report.testLength}"

        // 显示错误模式
        val errorPatternsText = report.errorPatterns.joinToString("\n") {
            "${it.knowledgePoint}: ${it.errorCount}次错误 (${(it.errorRate * 100).toInt()}%)"
        }
        binding.tvErrorPatterns.text = errorPatternsText

        // 显示推荐
        val recommendationsText = report.recommendations.joinToString("\n• ", "• ")
        binding.tvRecommendations.text = recommendationsText
    }

    /**
     * 生成模拟题目
     */
    private fun generateMockQuestions(): List<QuestionInfo> {
        return listOf(
            QuestionInfo(
                id = 1,
                content = "下列关于函数f(x) = x²的说法，正确的是？",
                knowledgePoint = "函数性质",
                knowledgePointId = 1,
                difficulty = 0.0f,
                discrimination = 1.0f,
                guessing = 0.25f,
                upperBound = 0.95f
            ),
            QuestionInfo(
                id = 2,
                content = "在等差数列中，首项a1=1，公差d=2，求a10的值。",
                knowledgePoint = "数列",
                knowledgePointId = 2,
                difficulty = -0.5f,
                discrimination = 1.2f,
                guessing = 0.2f,
                upperBound = 0.95f
            ),
            QuestionInfo(
                id = 3,
                content = "计算定积分∫₀¹ x² dx的值。",
                knowledgePoint = "微积分",
                knowledgePointId = 3,
                difficulty = 0.5f,
                discrimination = 1.5f,
                guessing = 0.1f,
                upperBound = 0.95f
            ),
            QuestionInfo(
                id = 4,
                content = "已知向量a=(1,2)，b=(3,4)，求a·b的值。",
                knowledgePoint = "向量",
                knowledgePointId = 4,
                difficulty = -0.3f,
                discrimination = 1.0f,
                guessing = 0.2f,
                upperBound = 0.95f
            ),
            QuestionInfo(
                id = 5,
                content = "解不等式x² - 5x + 6 < 0。",
                knowledgePoint = "不等式",
                knowledgePointId = 5,
                difficulty = 0.2f,
                discrimination = 1.1f,
                guessing = 0.25f,
                upperBound = 0.95f
            )
        )
    }

    /**
     * 选择下一题
     */
    private fun selectNextQuestion() {
        testState?.let { state ->
            if (state.testLength >= MAX_TEST_LENGTH || remainingQuestions.isEmpty()) {
                // 测试完成
                testState = state.copy(isComplete = true, currentQuestion = null)
            } else {
                // 从剩余题目中选择下一个
                val nextQuestion = remainingQuestions.firstOrNull()
                remainingQuestions = remainingQuestions.drop(1)
                testState = state.copy(currentQuestion = nextQuestion)
            }
        }
    }

    /**
     * 计算新的能力值
     */
    private fun calculateNewTheta(currentTheta: Double, question: QuestionInfo, isCorrect: Boolean): Double {
        val D = 1.7
        val a = question.discrimination?.toDouble() ?: 1.0
        val b = question.difficulty?.toDouble() ?: 0.0
        
        val expTerm = kotlin.math.exp(D * a * (currentTheta - b))
        val p = expTerm / (1.0 + expTerm)
        
        val gradient = if (isCorrect) {
            D * a * (1.0 - p)
        } else {
            -D * a * p
        }
        
        val learningRate = 0.1
        return currentTheta + learningRate * gradient
    }

    /**
     * 计算标准误
     */
    private fun calculateStandardError(theta: Double, answeredQuestions: List<Pair<QuestionInfo, Boolean>>): Double {
        if (answeredQuestions.isEmpty()) return 1.0
        
        var information = 0.0
        for ((question, _) in answeredQuestions) {
            val D = 1.7
            val a = question.discrimination?.toDouble() ?: 1.0
            val b = question.difficulty?.toDouble() ?: 0.0
            
            val expTerm = kotlin.math.exp(D * a * (theta - b))
            val p = expTerm / (1.0 + expTerm)
            val q = 1.0 - p
            
            information += (D * a).pow(2) * p * q
        }
        
        return if (information > 0) 1.0 / kotlin.math.sqrt(information) else 1.0
    }

    /**
     * 生成测试报告
     */
    private fun generateTestReport(state: TestState): TestReport {
        val answeredQuestions = state.answeredQuestions
        val totalQuestions = answeredQuestions.size
        val correctCount = answeredQuestions.count { it.second }
        val accuracy = if (totalQuestions > 0) correctCount.toFloat() / totalQuestions else 0f
        
        // 计算错误模式
        val errorPatterns = answeredQuestions
            .filter { !it.second }
            .groupBy { it.first.knowledgePoint }
            .map { (kp, errors) ->
                ErrorPattern(
                    knowledgePoint = kp,
                    errorCount = errors.size,
                    errorRate = errors.size.toFloat() / totalQuestions.coerceAtLeast(1)
                )
            }
        
        // 生成推荐
        val recommendations = mutableListOf<String>()
        if (accuracy < 0.6) {
            recommendations.add("建议加强基础知识学习")
        }
        if (errorPatterns.isNotEmpty()) {
            recommendations.add("重点关注以下知识点：${errorPatterns.joinToString { it.knowledgePoint }}")
        }
        if (state.currentTheta < -0.5) {
            recommendations.add("建议从更基础的题目开始练习")
        } else if (state.currentTheta > 0.5) {
            recommendations.add("可以尝试更具挑战性的题目")
        }
        if (recommendations.isEmpty()) {
            recommendations.add("继续保持，稳步提升！")
        }
        
        return TestReport(
            abilityScore = state.currentTheta.toFloat(),
            accuracy = accuracy,
            correctCount = correctCount,
            totalQuestions = totalQuestions,
            testLength = state.testLength,
            errorPatterns = errorPatterns,
            recommendations = recommendations
        )
    }

    /**
     * 扩展函数：格式化浮点数
     */
    private fun Float.format(digits: Int) = String.format("%.${digits}f", this)

    companion object {
        const val MAX_TEST_LENGTH = 20
        
        fun newInstance(): AdaptiveTestFragment {
            return AdaptiveTestFragment()
        }
    }
}