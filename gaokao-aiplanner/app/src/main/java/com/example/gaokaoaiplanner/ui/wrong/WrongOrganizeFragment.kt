package com.example.gaokaoaiplanner.ui.wrong

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.ai.AISubjectClassifier
import com.example.gaokaoaiplanner.data.local.entity.WrongQuestion
import com.example.gaokaoaiplanner.databinding.FragmentWrongOrganizeBinding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WrongOrganizeFragment : Fragment() {

    private var _binding: FragmentWrongOrganizeBinding? = null
    private val binding get() = _binding!!

    private val app get() = GaokaoAIPlannerApp.instance
    private lateinit var adapter: UnclassifiedQuestionAdapter
    private var unclassifiedQuestions = listOf<WrongQuestion>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWrongOrganizeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        loadStatistics()
        setupListeners()
    }

    private fun setupRecyclerView() {
        adapter = UnclassifiedQuestionAdapter { question ->
            // 点击错题，可以手动选择科目
            showSubjectSelectionDialog(question)
        }

        binding.rvUnclassifiedQuestions.layoutManager = LinearLayoutManager(requireContext())
        binding.rvUnclassifiedQuestions.adapter = adapter
        
        // 初始化时设置空列表，避免 "No adapter attached" 警告
        adapter.submitList(emptyList())
    }

    private fun setupListeners() {
        binding.btnAiClassify.setOnClickListener {
            startAIClassification()
        }
    }

    private fun loadStatistics() {
        viewLifecycleOwner.lifecycleScope.launch {
            // 加载所有错题
            app.wrongQuestionRepository.getAllWrongQuestions().collectLatest { allQuestions ->
                if (!isAdded || _binding == null) return@collectLatest

                unclassifiedQuestions = allQuestions.filter { it.subject == "其他" }
                
                // 更新统计
                binding.tvTotalCount.text = allQuestions.size.toString()
                binding.tvUnclassifiedCount.text = unclassifiedQuestions.size.toString()
                binding.tvClassifiedCount.text = (allQuestions.size - unclassifiedQuestions.size).toString()

                // 更新列表
                adapter.submitList(unclassifiedQuestions)
                
                // 显示/隐藏空状态
                binding.tvEmpty.visibility = if (unclassifiedQuestions.isEmpty()) View.VISIBLE else View.GONE
                binding.rvUnclassifiedQuestions.visibility = if (unclassifiedQuestions.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    private fun startAIClassification() {
        if (unclassifiedQuestions.isEmpty()) {
            Toast.makeText(requireContext(), "没有待分类的错题", Toast.LENGTH_SHORT).show()
            return
        }

        // 显示进度卡片
        binding.cardProgress.visibility = View.VISIBLE
        binding.btnAiClassify.isEnabled = false
        binding.btnAiClassify.text = "AI 分析中..."

        viewLifecycleOwner.lifecycleScope.launch {
            var processedCount = 0
            val totalCount = unclassifiedQuestions.size

            try {
                for (question in unclassifiedQuestions) {
                    if (!isAdded || _binding == null) break

                    // 调用 AI 分类
                    val subject = withContext(Dispatchers.IO) {
                        AISubjectClassifier.classifySubject(question.examPoint)
                    }
                    
                    if (subject != "其他") {
                        // 更新数据库
                        val updatedQuestion = question.copy(subject = subject)
                        app.wrongQuestionRepository.updateWrongQuestion(updatedQuestion)
                    }

                    processedCount++

                    // 更新进度
                    activity?.runOnUiThread {
                        val progress = (processedCount * 100 / totalCount).coerceIn(0, 100)
                        binding.progressBar.progress = progress
                        binding.tvProgressDetail.text = "正在处理第 $processedCount / $totalCount 个错题"
                    }

                    // 每5次暂停一下，避免请求过于频繁
                    if (processedCount % 5 == 0) {
                        delay(1000)
                    }
                }

                // 完成
                activity?.runOnUiThread {
                    Toast.makeText(
                        requireContext(),
                        "✅ AI 分类完成！共处理 $processedCount 个错题",
                        Toast.LENGTH_LONG
                    ).show()

                    binding.cardProgress.visibility = View.GONE
                    binding.btnAiClassify.isEnabled = true
                    binding.btnAiClassify.text = "🤖 AI 智能分类所有未分类错题"
                }

            } catch (e: Exception) {
                activity?.runOnUiThread {
                    Toast.makeText(
                        requireContext(),
                        "❌ 分类失败: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()

                    binding.cardProgress.visibility = View.GONE
                    binding.btnAiClassify.isEnabled = true
                    binding.btnAiClassify.text = "🤖 AI 智能分类所有未分类错题"
                }
            }
        }
    }

    private fun showSubjectSelectionDialog(question: WrongQuestion) {
        val subjects = arrayOf("语文", "数学", "英语", "物理", "化学", "生物", "政治", "历史", "地理", "其他")
        
        android.app.AlertDialog.Builder(requireContext())
            .setTitle("选择学科")
            .setMessage("为错题「${question.examPoint}」选择所属学科：")
            .setItems(subjects) { _, which ->
                val selectedSubject = subjects[which]
                
                viewLifecycleOwner.lifecycleScope.launch {
                    val updatedQuestion = question.copy(subject = selectedSubject)
                    app.wrongQuestionRepository.updateWrongQuestion(updatedQuestion)
                    
                    Toast.makeText(requireContext(), "已设置为: $selectedSubject", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
