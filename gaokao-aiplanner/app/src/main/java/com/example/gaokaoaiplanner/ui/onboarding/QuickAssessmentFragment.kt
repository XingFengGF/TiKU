package com.example.gaokaoaiplanner.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.analyzer.ColdStartEngine
import com.example.gaokaoaiplanner.databinding.FragmentQuickAssessmentBinding
import kotlinx.coroutines.launch

class QuickAssessmentFragment : Fragment() {

    private var _binding: FragmentQuickAssessmentBinding? = null
    private val binding get() = _binding!!

    private var currentQuestionIndex = 0
    private val answers = mutableMapOf<Long, Boolean>()
    private var testQuestions = listOf<Long>()
    private var timeLeft = 180 // 3分钟
    private var timer: kotlinx.coroutines.Job? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentQuickAssessmentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        startAssessment()
        
        binding.btnTrue.setOnClickListener {
            submitAnswer(true)
        }
        
        binding.btnFalse.setOnClickListener {
            submitAnswer(false)
        }
    }

    private fun startAssessment() {
        viewLifecycleOwner.lifecycleScope.launch {
            // 生成自适应测试题目
            testQuestions = ColdStartEngine.generateAdaptiveAssessment(requireContext(), 15)
            if (testQuestions.isNotEmpty()) {
                showNextQuestion()
                startTimer()
            } else {
                // 如果没有题目，使用模考成绩输入
                Toast.makeText(requireContext(), "没有可用的评估题目，请先录入试卷", Toast.LENGTH_SHORT).show()
                try {
                    findNavController().navigate(R.id.examUploadFragment)
                } catch (e: Exception) {
                    // 如果导航目标不存在，跳转到首页
                    try {
                        findNavController().navigate(R.id.homeFragment)
                    } catch (_: Exception) {}
                }
            }
        }
    }

    private fun showNextQuestion() {
        if (currentQuestionIndex < testQuestions.size) {
            val questionId = testQuestions[currentQuestionIndex]
            // 这里应该从题库加载题目内容
            // 暂时使用占位符
            binding.tvQuestion.text = "问题 ${currentQuestionIndex + 1}: 关于知识点的测试题目"
            binding.tvProgress.text = "${currentQuestionIndex + 1}/${testQuestions.size}"
        } else {
            // 测试完成
            finishAssessment()
        }
    }

    private fun submitAnswer(isCorrect: Boolean) {
        if (currentQuestionIndex < testQuestions.size) {
            val questionId = testQuestions[currentQuestionIndex]
            answers[questionId] = isCorrect
            currentQuestionIndex++
            showNextQuestion()
        }
    }

    private fun startTimer() {
        timer = viewLifecycleOwner.lifecycleScope.launch {
            while (timeLeft > 0) {
                if (!isAdded || _binding == null) return@launch
                binding.tvTimer.text = "剩余时间: ${timeLeft / 60}:${String.format("%02d", timeLeft % 60)}"
                kotlinx.coroutines.delay(1000)
                timeLeft--
            }
            // 时间到
            finishAssessment()
        }
    }

    private fun finishAssessment() {
        timer?.cancel()
        
        viewLifecycleOwner.lifecycleScope.launch {
            // 构建能力画像
            val result = ColdStartEngine.buildAbilityProfile(
                requireContext(),
                answers
            )
            
            // 保存能力画像结果
            // 这里应该将结果保存到数据库
            
            // 导航到结果页面
            Toast.makeText(requireContext(), "评估完成", Toast.LENGTH_SHORT).show()
            try {
                findNavController().navigate(R.id.analysisFragment)
            } catch (e: Exception) {
                try {
                    findNavController().navigate(R.id.homeFragment)
                } catch (_: Exception) {}
            }
        }
    }

    override fun onPause() {
        super.onPause()
        timer?.cancel()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer?.cancel()
    }
}