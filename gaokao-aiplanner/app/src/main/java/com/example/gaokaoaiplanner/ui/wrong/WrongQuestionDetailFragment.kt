package com.example.gaokaoaiplanner.ui.wrong

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.task.TaskGenerator
import com.example.gaokaoaiplanner.core.task.PlanMode
import com.example.gaokaoaiplanner.data.local.entity.LearningTask
import com.example.gaokaoaiplanner.databinding.FragmentWrongDetailBinding
import kotlinx.coroutines.launch

class WrongQuestionDetailFragment : Fragment() {

    private var _binding: FragmentWrongDetailBinding? = null
    private val binding get() = _binding!!

    private val args: WrongQuestionDetailFragmentArgs by navArgs()
    private val app get() = GaokaoAIPlannerApp.instance
    
    private val subjects = listOf("语文", "数学", "英语", "物理", "化学", "生物", "其他")
    private var currentSubject: String = "其他"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWrongDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupSubjectSpinner()
        loadWrongQuestion()
    }
    
    private fun setupSubjectSpinner() {
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, subjects)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spinnerSubject.adapter = adapter
        
        binding.spinnerSubject.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View?, position: Int, id: Long) {
                currentSubject = subjects[position]
            }
            
            override fun onNothingSelected(parent: AdapterView<*>) {}
        }
    }

    private fun loadWrongQuestion() {
        lifecycleScope.launch {
            val wrongQuestion = app.wrongQuestionRepository.getWrongQuestionById(args.wrongQuestionId)
            wrongQuestion?.let { wq ->
                binding.tvExamPoint.text = wq.examPoint
                currentSubject = wq.subject  // 设置当前科目
                
                // 设置Spinner的选中项
                val subjectIndex = subjects.indexOf(wq.subject)
                if (subjectIndex >= 0) {
                    binding.spinnerSubject.setSelection(subjectIndex)
                }
                
                binding.tvErrorType.text = "错误类型: ${getErrorTypeText(wq.errorType)}"
                binding.tvErrorCount.text = "错误次数: ${wq.errorCount}"
                binding.chipHighFreq.visibility = if (wq.isHighFreq) View.VISIBLE else View.GONE
                
                // 将JSON格式的题目特征转换为可读文本
                binding.tvQuestionFeature.text = formatQuestionFeature(wq.questionFeature)
                
                // 【阶段五UI集成】加载并显示AI深度分析结果
                displayAIAnalysis(wq)

                binding.btnAddToTask.setOnClickListener {
                    addToTask(wq)
                }
                
                // 添加保存按钮，用于保存科目修改
                binding.btnSaveSubject.setOnClickListener {
                    saveSubjectChange(wq)
                }
            } ?: run {
                Toast.makeText(requireContext(), "错题不存在", Toast.LENGTH_SHORT).show()
                findNavController().navigateUp()
            }
        }
    }

    /**
     * 将错误类型枚举转换为中文
     */
    private fun getErrorTypeText(errorType: com.example.gaokaoaiplanner.data.local.entity.WrongQuestion.ErrorType): String {
        return when (errorType) {
            com.example.gaokaoaiplanner.data.local.entity.WrongQuestion.ErrorType.MISREAD -> "审题错误"
            com.example.gaokaoaiplanner.data.local.entity.WrongQuestion.ErrorType.CALCULATION_ERROR -> "计算错误"
            com.example.gaokaoaiplanner.data.local.entity.WrongQuestion.ErrorType.CONCEPT_CONFUSION -> "概念混淆"
            com.example.gaokaoaiplanner.data.local.entity.WrongQuestion.ErrorType.METHOD_WRONG -> "方法错误"
            com.example.gaokaoaiplanner.data.local.entity.WrongQuestion.ErrorType.OTHER -> "其他"
        }
    }

    /**
     * 将JSON格式的题目特征转换为可读的中文描述
     */
    private fun formatQuestionFeature(jsonString: String): String {
        if (jsonString.isEmpty()) {
            return "无题目特征记录"
        }
        
        return try {
            val json = org.json.JSONObject(jsonString)
            val questionNumber = json.optString("questionNumber", "未知")
            val userAnswer = json.optString("userAnswer", "未作答")
            val standardAnswer = json.optString("standardAnswer", "未知")
            val knowledgePoint = json.optString("knowledgePoint", "未知")
            val questionType = json.optString("questionType", "未知")
            val difficulty = json.optInt("difficulty", 3)
            val errorReason = json.optString("errorReason", "")
            
            buildString {
                appendLine("题号: $questionNumber")
                appendLine("题型: $questionType")
                appendLine("考点: $knowledgePoint")
                appendLine("难度: ${"★".repeat(difficulty)}${"☆".repeat(5 - difficulty)}")
                appendLine("你的答案: $userAnswer")
                appendLine("正确答案: $standardAnswer")
                if (errorReason.isNotEmpty()) {
                    appendLine("错误原因: $errorReason")
                }
            }.trimEnd()
        } catch (e: Exception) {
            // 如果解析失败，返回原始字符串
            jsonString.ifEmpty { "无题目特征记录" }
        }
    }

    private fun addToTask(wrongQuestion: com.example.gaokaoaiplanner.data.local.entity.WrongQuestion) {
        lifecycleScope.launch {
            try {
                val config = app.systemConfigRepository.getOrCreateConfig()
                val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
                val ability = abilities.find { it.knowledgePoint == wrongQuestion.examPoint }

                if (ability != null) {
                    val task = TaskGenerator.generateSingleTask(
                        ability, PlanMode.BALANCED, config, wrongQuestion.id
                    )
                    if (task != null) {
                        app.learningTaskRepository.insertTask(task)
                        Toast.makeText(requireContext(), "已加入今日任务", Toast.LENGTH_SHORT).show()
                        findNavController().navigateUp()
                    } else {
                        Toast.makeText(requireContext(), "该知识点已有未完成任务", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(requireContext(), "未找到对应知识点", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "添加失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    /**
     * 【阶段五UI集成】显示AI深度分析结果
     */
    private fun displayAIAnalysis(wrongQuestion: com.example.gaokaoaiplanner.data.local.entity.WrongQuestion) {
        // 检查是否有AI分析结果（存储在analysisText字段）
        if (wrongQuestion.analysisText.isNullOrEmpty()) {
            binding.cardAiAnalysis.visibility = View.GONE
            return
        }
        
        // 解析analysisText中的各个部分
        try {
            val analysisText = wrongQuestion.analysisText
            
            // 提取各个字段
            val rootCause = extractField(analysisText, "【根本原因】")
            val knowledgeGap = extractField(analysisText, "【知识盲区】")
            val thinkingError = extractField(analysisText, "【思维误区】")
            val improvementSuggestion = extractField(analysisText, "【改进建议】")
            val relatedConcepts = extractField(analysisText, "【关联概念】")
            
            // 显示卡片
            binding.cardAiAnalysis.visibility = View.VISIBLE
            
            // 填充内容
            if (!rootCause.isNullOrEmpty()) {
                binding.tvRootCause.text = "🔍 根本原因：$rootCause"
                binding.tvRootCause.visibility = View.VISIBLE
            } else {
                binding.tvRootCause.visibility = View.GONE
            }
            
            if (!knowledgeGap.isNullOrEmpty()) {
                binding.tvKnowledgeGap.text = "📚 知识盲区：$knowledgeGap"
                binding.tvKnowledgeGap.visibility = View.VISIBLE
            } else {
                binding.tvKnowledgeGap.visibility = View.GONE
            }
            
            if (!thinkingError.isNullOrEmpty()) {
                binding.tvThinkingError.text = "💭 思维误区：$thinkingError"
                binding.tvThinkingError.visibility = View.VISIBLE
            } else {
                binding.tvThinkingError.visibility = View.GONE
            }
            
            if (!improvementSuggestion.isNullOrEmpty()) {
                binding.tvImprovementSuggestion.text = "✨ 改进建议：$improvementSuggestion"
                binding.tvImprovementSuggestion.visibility = View.VISIBLE
            } else {
                binding.tvImprovementSuggestion.visibility = View.GONE
            }
            
            if (!relatedConcepts.isNullOrEmpty()) {
                binding.tvRelatedConcepts.text = "🔗 $relatedConcepts"
                binding.tvRelatedConcepts.visibility = View.VISIBLE
            } else {
                binding.tvRelatedConcepts.visibility = View.GONE
            }
            
        } catch (e: Exception) {
            android.util.Log.e("WrongQuestionDetail", "解析AI分析结果失败: ${e.message}", e)
            binding.cardAiAnalysis.visibility = View.GONE
        }
    }
    
    /**
     * 从analysisText中提取指定字段的内容
     */
    private fun extractField(text: String, fieldName: String): String? {
        val startIndex = text.indexOf(fieldName)
        if (startIndex == -1) return null
        
        val contentStart = startIndex + fieldName.length
        // 找到下一个字段标记或结尾
        val nextFieldMarkers = listOf("【根本原因】", "【知识盲区】", "【思维误区】", "【改进建议】", "【关联概念】", "【同类题型】")
        var endIndex = text.length
        
        for (marker in nextFieldMarkers) {
            if (marker != fieldName) {
                val markerIndex = text.indexOf(marker, contentStart)
                if (markerIndex != -1 && markerIndex < endIndex) {
                    endIndex = markerIndex
                }
            }
        }
        
        return text.substring(contentStart, endIndex).trim()
    }

    /**
     * 保存科目修改
     */
    private fun saveSubjectChange(wrongQuestion: com.example.gaokaoaiplanner.data.local.entity.WrongQuestion) {
        lifecycleScope.launch {
            try {
                // 更新数据库中的科目字段
                val updatedQuestion = wrongQuestion.copy(subject = currentSubject)
                app.wrongQuestionRepository.updateWrongQuestion(updatedQuestion)
                
                Toast.makeText(requireContext(), "科目已更新为: $currentSubject", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "保存失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}