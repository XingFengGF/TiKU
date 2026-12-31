package com.example.gaokaoaiplanner.ui.tiku

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.network.TikuServerClient
import com.example.gaokaoaiplanner.databinding.FragmentTikuQuestionBankBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 题库浏览 Fragment
 * 从服务器搜索和浏览题目
 */
class TikuQuestionBankFragment : Fragment() {

    private var _binding: FragmentTikuQuestionBankBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: TikuQuestionAdapter
    private var currentSubject: String = "数学"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTikuQuestionBankBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 读取从上传页面传递过来的科目参数
        arguments?.getString("subject")?.let {
            currentSubject = it
            // 更新Spinner选中项（会在 setupSubjectFilter 之后设置）
        }

        setupRecyclerView()
        setupSubjectFilter()
        
        // 如果从Bundle中获取了科目，设置Spinner选中项
        arguments?.getString("subject")?.let { subject ->
            val subjects = arrayOf("数学", "物理", "化学", "生物", "语文", "英语")
            val subjectIndex = subjects.indexOf(subject)
            if (subjectIndex >= 0) {
                binding.spSubject.setSelection(subjectIndex)
            }
        }
        
        setupSearchButton()
        setupGenerateExamButton()
        setupSyncKnowledgePointsButton()
        loadQuestions()
    }

    private fun setupRecyclerView() {
        adapter = TikuQuestionAdapter(viewLifecycleOwner.lifecycleScope)
        binding.rvQuestions.layoutManager = LinearLayoutManager(requireContext())
        binding.rvQuestions.adapter = adapter
    }

    private fun setupSubjectFilter() {
        val subjects = arrayOf("数学", "物理", "化学", "生物", "语文", "英语")
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, subjects)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        binding.spSubject.adapter = adapter
        
        binding.spSubject.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                currentSubject = subjects[position]
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
        }
    }

    private fun setupSearchButton() {
        binding.btnSearch.setOnClickListener {
            lifecycleScope.launch {
                binding.progressBar.visibility = View.VISIBLE
                val difficultyMinIndex = binding.spDifficultyMin.selectedItemPosition
                val difficultyMaxIndex = binding.spDifficultyMax.selectedItemPosition
                
                val questions = TikuServerClient.searchQuestions(
                    subject = currentSubject,
                    knowledgePointId = null,
                    questionType = null,
                    difficultyMin = if (difficultyMinIndex > 0) difficultyMinIndex else null,
                    difficultyMax = if (difficultyMaxIndex > 0) difficultyMaxIndex else null,
                    limit = 20
                )
                if (questions != null) {
                    adapter.submitList(questions)
                    binding.tvResultCount.text = "共 ${questions.length()} 题"
                    binding.tvEmptyState.visibility = View.GONE
                } else {
                    Toast.makeText(context, "搜索失败，请检查服务器连接", Toast.LENGTH_SHORT).show()
                    binding.tvEmptyState.visibility = View.VISIBLE
                }
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun setupGenerateExamButton() {
        binding.btnGenerateExam.setOnClickListener {
            lifecycleScope.launch {
                binding.progressBar.visibility = View.VISIBLE
                binding.btnGenerateExam.text = "组卷中..."

                // 根据当前用户水平生成组卷规则
                val rules = generateRulesBasedOnAbility()

                // 当用户没有薄弱知识点时，使用服务器预置的试卷模板组卷
                val questions = if (rules.isEmpty()) {
                    TikuServerClient.generateExam(
                        subject = currentSubject,
                        rules = emptyList(),
                        totalMax = 20,
                        useTemplate = true  // 使用服务器模板
                    )
                } else {
                    // 有薄弱知识点时，使用基于能力的自定义规则
                    TikuServerClient.generateExam(
                        subject = currentSubject,
                        rules = rules,
                        totalMax = 20,
                        useTemplate = false
                    )
                }
                
                if (questions != null) {
                    adapter.submitList(questions)
                    binding.tvResultCount.text = "智能组卷: ${questions.length()} 题"
                    binding.tvEmptyState.visibility = View.GONE
                    Toast.makeText(context, "组卷完成！", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "组卷失败", Toast.LENGTH_SHORT).show()
                    binding.tvEmptyState.visibility = View.VISIBLE
                }

                binding.progressBar.visibility = View.GONE
                binding.btnGenerateExam.text = "根据水平智能组卷"
            }
        }
    }

    /**
     * 根据用户当前能力水平生成组卷规则
     * 核心逻辑：薄弱知识点多出题，难度略高于当前水平
     */
    private suspend fun generateRulesBasedOnAbility(): List<TikuServerClient.ExamRule> =
        withContext(Dispatchers.IO) {
            val app = requireActivity().application as com.example.gaokaoaiplanner.GaokaoAIPlannerApp
            val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()

            // 筛选当前科目的薄弱知识点（能力分 < 70）
            val weakPoints = abilities
                .filter { it.subject == currentSubject && it.abilityScore < 70 }
                .sortedBy { it.abilityScore }
                .take(5)  // 取最薄弱的5个知识点

            return@withContext weakPoints.map { ability ->
                // 难度略高于当前水平（+1），但不低于1
                val minDiff = maxOf(1, (ability.abilityScore / 20).coerceIn(1, 4))
                val maxDiff = minOf(5, minDiff + 2)

                TikuServerClient.ExamRule(
                    knowledgePointId = ability.id.toInt(),
                    questionType = null,  // 不限题型
                    difficultyMin = minDiff,
                    difficultyMax = maxDiff,
                    count = when {
                        ability.abilityScore < 40 -> 8   // 很薄弱：多练
                        ability.abilityScore < 60 -> 5   // 中等：适量
                        else -> 3                         // 接近掌握：少量
                    }
                )
            }
        }

    /**
     * 设置同步知识点按钮
     */
    private fun setupSyncKnowledgePointsButton() {
        binding.btnSyncKnowledgePoints.setOnClickListener {
            lifecycleScope.launch {
                binding.progressBar.visibility = View.VISIBLE
                binding.btnSyncKnowledgePoints.isEnabled = false
                binding.btnSyncKnowledgePoints.text = "同步中..."

                try {
                    val app = requireActivity().application as com.example.gaokaoaiplanner.GaokaoAIPlannerApp
                    
                    // 获取所有知识点
                    val abilities = withContext(Dispatchers.IO) {
                        app.knowledgePointAbilityRepository.getAllAbilitiesSync()
                    }

                    if (abilities.isEmpty()) {
                        Toast.makeText(context, "没有可同步的知识点", Toast.LENGTH_SHORT).show()
                        binding.progressBar.visibility = View.GONE
                        binding.btnSyncKnowledgePoints.isEnabled = true
                        binding.btnSyncKnowledgePoints.text = "🔄 同步知识点到服务器"
                        return@launch
                    }

                    // 转换为JSON格式
                    val knowledgePointsJson = abilities.map { ability ->
                        org.json.JSONObject().apply {
                            put("subject", ability.subject)
                            put("knowledge_point", ability.knowledgePoint)
                            put("ability_score", ability.abilityScore)
                            put("exam_frequency", ability.examFrequency)
                            put("exam_score_weight", ability.examScoreWeight)
                            put("average_learning_hours", ability.averageLearningHours)
                            put("error_penalty_factor", ability.errorPenaltyFactor)
                        }
                    }.toString()

                    // 调用同步API
                    val success = TikuServerClient.syncKnowledgePoints(knowledgePointsJson)

                    if (success) {
                        Toast.makeText(context, "✅ 成功同步 ${abilities.size} 个知识点", Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, "❌ 同步失败，请检查服务器连接", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "同步异常: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    binding.progressBar.visibility = View.GONE
                    binding.btnSyncKnowledgePoints.isEnabled = true
                    binding.btnSyncKnowledgePoints.text = "🔄 同步知识点到服务器"
                }
            }
        }
    }

    private fun loadQuestions() {
        // 初始加载当前科目的题目
        lifecycleScope.launch {
            val questions = TikuServerClient.searchQuestions(
                subject = currentSubject,
                limit = 20
            )
            if (questions != null) {
                adapter.submitList(questions)
                binding.tvResultCount.text = "共 ${questions.length()} 题"
                binding.tvEmptyState.visibility = View.GONE
            } else {
                binding.tvEmptyState.visibility = View.VISIBLE
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
