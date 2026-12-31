package com.example.gaokaoaiplanner.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.ai.AISubjectClassifier
import com.example.gaokaoaiplanner.databinding.FragmentAiTestBinding
import kotlinx.coroutines.launch

/**
 * AI 分类测试页面
 * 用于调试和测试 AI 学科分类功能
 */
class AiTestFragment : Fragment() {

    private var _binding: FragmentAiTestBinding? = null
    private val binding get() = _binding!!

    private val app get() = GaokaoAIPlannerApp.instance

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAiTestBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupListeners()
    }

    private fun setupListeners() {
        // 测试单个知识点
        binding.btnTestSingle.setOnClickListener {
            val knowledgePoint = binding.etKnowledgePoint.text.toString().trim()
            if (knowledgePoint.isEmpty()) {
                Toast.makeText(requireContext(), "请输入知识点", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            binding.tvResult.text = "正在分析..."
            binding.btnTestSingle.isEnabled = false

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val subject = AISubjectClassifier.classifySubject(knowledgePoint)
                    
                    binding.tvResult.text = buildString {
                        append("知识点: $knowledgePoint\n")
                        append("分类结果: $subject\n")
                        append("\n")
                        append("说明:\n")
                        when (subject) {
                            "其他" -> append("⚠️ AI 无法识别或返回空响应")
                            else -> append("✅ AI 成功分类")
                        }
                    }

                    Toast.makeText(requireContext(), "分类完成: $subject", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    binding.tvResult.text = "错误: ${e.message}"
                    Toast.makeText(requireContext(), "分类失败: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    binding.btnTestSingle.isEnabled = true
                }
            }
        }

        // 批量测试
        binding.btnTestBatch.setOnClickListener {
            val testPoints = listOf(
                "牛顿第二定律",
                "函数单调性",
                "细胞分裂",
                "氧化还原反应",
                "文言文阅读",
                "电磁感应",
                "三角函数",
                "光合作用"
            )

            binding.tvResult.text = "开始批量测试...\n\n"
            binding.btnTestBatch.isEnabled = false

            viewLifecycleOwner.lifecycleScope.launch {
                var successCount = 0
                var otherCount = 0

                for (point in testPoints) {
                    val subject = AISubjectClassifier.classifySubject(point)
                    
                    binding.tvResult.append("$point -> $subject\n")
                    
                    if (subject != "其他") {
                        successCount++
                    } else {
                        otherCount++
                    }

                    // 暂停一下，避免请求过快
                    kotlinx.coroutines.delay(1000)
                }

                binding.tvResult.append("\n========== 统计 ==========\n")
                binding.tvResult.append("总数: ${testPoints.size}\n")
                binding.tvResult.append("成功: $successCount\n")
                binding.tvResult.append("其他: $otherCount\n")
                binding.tvResult.append("成功率: ${successCount * 100 / testPoints.size}%\n")

                binding.btnTestBatch.isEnabled = true

                Toast.makeText(
                    requireContext(),
                    "批量测试完成！成功: $successCount, 其他: $otherCount",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        // 清空结果
        binding.btnClear.setOnClickListener {
            binding.tvResult.text = ""
            binding.etKnowledgePoint.text.clear()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
