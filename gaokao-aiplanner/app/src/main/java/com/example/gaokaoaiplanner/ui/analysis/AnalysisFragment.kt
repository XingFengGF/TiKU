package com.example.gaokaoaiplanner.ui.analysis

import android.os.Bundle
import android.transition.TransitionInflater
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.databinding.FragmentAnalysisBinding
import com.example.gaokaoaiplanner.core.calculator.AbilityCalculator
import com.example.gaokaoaiplanner.core.predictor.ScorePredictor
import com.example.gaokaoaiplanner.core.analyzer.AbilityAnalyzer
import com.example.gaokaoaiplanner.core.ai.AIScoreAdvisor
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AnalysisFragment : Fragment() {

    private var _binding: FragmentAnalysisBinding? = null
    private val binding get() = _binding!!

    private val app by lazy { GaokaoAIPlannerApp.instance }
    private val calculator = AbilityCalculator

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 设置进入和退出动画
        enterTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_in)
        exitTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_out)
        reenterTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_in)
        returnTransition = TransitionInflater.from(requireContext()).inflateTransition(R.transition.fade_out)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAnalysisBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupUI()
        loadData()
    }

    private fun setupUI() {
        // 返回按钮
        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        // 刷新按钮
        binding.btnRefresh.setOnClickListener {
            loadData()
        }
    }

    private fun loadData() {
        lifecycleScope.launch {
            try {
                // 加载所有能力数据
                val abilities = withContext(Dispatchers.IO) {
                    app.knowledgePointAbilityRepository.getAllAbilitiesSync()
                }
                
                if (abilities.isEmpty()) {
                    if (!isAdded || _binding == null) return@launch
                    showEmptyState()
                    return@launch
                }

                if (!isAdded || _binding == null) return@launch
                hideEmptyState()
                
                // 获取用户配置
                val config = withContext(Dispatchers.IO) {
                    app.systemConfigRepository.getSystemConfigSync()
                }
                val predictionMode = config?.scorePredictionMode 
                    ?: com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.AI_ANALYSIS
                val manualTargetScore = config?.targetGaokaoScore ?: 650
                
                // 计算总体能力
                val overallAbility = calculateOverallAbility(abilities)
                updateOverallDisplay(overallAbility)
                
                // 计算各科能力
                val subjectAbilities = calculateSubjectAbilities(abilities)
                updateSubjectDisplay(subjectAbilities)
                
                // 根据模式预测高考分数
                val (predictedScore, targetScore) = when (predictionMode) {
                    com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.AI_ANALYSIS -> {
                        // 【阶段四集成点4】使用AI增强分数预测
                        try {
                            android.util.Log.d("AnalysisFragment", "开始AI增强分数预测...")
                            val aiPrediction = AIScoreAdvisor.predictWithAI()
                            if (aiPrediction != null) {
                                android.util.Log.d("AnalysisFragment", "AI预测完成: ${aiPrediction.predictedScore}")
                                Pair(aiPrediction.predictedScore, calculateDynamicTarget(aiPrediction.predictedScore.toInt()).toFloat())
                            } else {
                                android.util.Log.w("AnalysisFragment", "AI预测返回null，降级到公式预测")
                                val result = ScorePredictor.predict()
                                Pair(result.totalScore, calculateDynamicTarget(result.totalScore.toInt()).toFloat())
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("AnalysisFragment", "AI预测失败，降级到公式预测: ${e.message}", e)
                            // 降级方案：使用原有的公式预测
                            val result = ScorePredictor.predict()
                            Pair(result.totalScore, calculateDynamicTarget(result.totalScore.toInt()).toFloat())
                        }
                    }
                    com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.MANUAL_SET -> {
                        Pair(manualTargetScore.toFloat(), manualTargetScore.toFloat())
                    }
                }
                
                updateScorePrediction(predictedScore, targetScore, predictionMode)
                
                // 执行深度能力分析
                val analysisResult = AbilityAnalyzer.analyze()
                displayAnalysisSuggestions(analysisResult.studySuggestions)
                
                // 显示知识点详情
                displayKnowledgePoints(abilities)
                
            } catch (e: Exception) {
                if (!isAdded || _binding == null) return@launch
                Toast.makeText(requireContext(), "加载失败: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * 计算总体能力分（所有知识点的平均分）
     */
    private fun calculateOverallAbility(abilities: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>): Int {
        if (abilities.isEmpty()) return 0
        return abilities.map { it.abilityScore }.average().toInt()
    }

    /**
     * 计算各科能力分
     */
    private fun calculateSubjectAbilities(
        abilities: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>
    ): Map<String, Int> {
        return abilities.groupBy { it.subject }
            .mapValues { (_, points) ->
                points.map { it.abilityScore }.average().toInt()
            }
    }

    /**
     * 基于各科能力的高考分数预测（推荐）
     * 
     * 假设：
     * - 能力分80 = 该科目满分的80%
     * - 高考总分750分（语数英各150，综合300）
     */
    private fun predictGaokaoScoreBySubjects(subjectAbilities: Map<String, Int>): Int {
        // 科目满分配置（可根据省份调整）
        val subjectMaxScores = mapOf(
            "语文" to 150,
            "数学" to 150,
            "英语" to 150,
            "物理" to 110,
            "化学" to 100,
            "生物" to 90,
            "政治" to 100,
            "历史" to 100,
            "地理" to 100
        )
        
        var totalScore = 0
        var hasData = false
        
        subjectAbilities.forEach { (subject, ability) ->
            val maxScore = subjectMaxScores[subject] ?: 0
            if (maxScore > 0) {
                // 能力分转换为实际得分：能力分 × 满分 / 100
                val predictedSubjectScore = (ability * maxScore / 100).toInt()
                totalScore += predictedSubjectScore
                hasData = true
            }
        }
        
        // 如果没有数据，返回默认值
        if (!hasData) return 600
        
        return totalScore.coerceIn(0, 750)
    }

    /**
     * 根据当前能力动态设定合理目标
     * 目标 = 当前预测分 + 提升空间
     */
    private fun calculateDynamicTarget(predictedScore: Int): Int {
        val improvementRoom = when {
            predictedScore < 450 -> 100   // 低分段有较大提升空间
            predictedScore < 550 -> 70    // 中低分段
            predictedScore < 600 -> 50    // 中等分段
            predictedScore < 650 -> 30    // 中高分段
            predictedScore < 700 -> 20    // 高分段
            else -> 10                     // 顶尖分段提升困难
        }
        return (predictedScore + improvementRoom).coerceAtMost(750)
    }

    /**
     * 更新总体能力显示
     */
    private fun updateOverallDisplay(overallAbility: Int) {
        binding.tvOverallAbility.text = overallAbility.toString()
        
        // 设置进度条
        binding.progressOverall.progress = overallAbility
        
        // 根据能力分设置颜色
        val colorRes = when {
            overallAbility >= 80 -> R.color.ios_success
            overallAbility >= 60 -> R.color.ios_primary
            overallAbility >= 40 -> R.color.ios_warning
            else -> R.color.ios_error
        }
        binding.tvOverallAbility.setTextColor(resources.getColor(colorRes, null))
        
        // 能力等级描述
        val levelDesc = when {
            overallAbility >= 90 -> "卓越"
            overallAbility >= 80 -> "优秀"
            overallAbility >= 70 -> "良好"
            overallAbility >= 60 -> "中等"
            overallAbility >= 50 -> "及格"
            overallAbility >= 40 -> "待提升"
            else -> "需努力"
        }
        binding.tvAbilityLevel.text = levelDesc
    }

    /**
     * 更新各科能力显示
     */
    private fun updateSubjectDisplay(subjectAbilities: Map<String, Int>) {
        val subjects = listOf("数学", "物理", "化学", "生物", "语文", "英语")
        val subjectViews = listOf(
            binding.cardMath to binding.tvMathAbility,
            binding.cardPhysics to binding.tvPhysicsAbility,
            binding.cardChemistry to binding.tvChemistryAbility,
            binding.cardBiology to binding.tvBiologyAbility,
            binding.cardChinese to binding.tvChineseAbility,
            binding.cardEnglish to binding.tvEnglishAbility
        )

        subjects.forEachIndexed { index, subject ->
            val (cardView, textView) = subjectViews[index]
            val ability = subjectAbilities[subject] ?: 0
            
            textView.text = "$ability 分"
            
            // 根据分数设置颜色
            val colorRes = when {
                ability >= 80 -> R.color.ios_success
                ability >= 60 -> R.color.ios_primary
                ability >= 40 -> R.color.ios_warning
                else -> R.color.ios_error
            }
            textView.setTextColor(resources.getColor(colorRes, null))
            
            // 点击卡片可以查看该科目详情（未来扩展）
            cardView.setOnClickListener {
                Toast.makeText(requireContext(), "$subject 能力: $ability 分", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * 更新分数预测显示
     */
    private fun updateScorePrediction(
        predictedScore: Float, 
        targetScore: Float,
        predictionMode: com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode
    ) {
        binding.tvPredictedScore.text = predictedScore.toInt().toString()
        
        // 显示预测模式
        val modeText = when (predictionMode) {
            com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.AI_ANALYSIS -> "🤖 AI智能分析"
            com.example.gaokaoaiplanner.data.local.entity.SystemConfig.ScorePredictionMode.MANUAL_SET -> "✏️ 手动设置"
        }
        
        // 分数段描述
        val scoreDesc = when {
            predictedScore >= 680 -> "冲刺顶尖名校"
            predictedScore >= 650 -> "有望985高校"
            predictedScore >= 600 -> "稳定211高校"
            predictedScore >= 550 -> "本科稳妥"
            predictedScore >= 500 -> "本科有机会"
            else -> "需要加倍努力"
        }
        binding.tvScoreDescription.text = "$modeText · $scoreDesc"
        
        // 与目标分数对比
        val gap = targetScore - predictedScore
        if (gap > 0) {
            binding.tvScoreGap.text = "距离目标还差 ${gap.toInt()} 分（加油！）"
            binding.tvScoreGap.setTextColor(resources.getColor(R.color.ios_warning, null))
        } else if (gap < 0) {
            binding.tvScoreGap.text = "已超越目标 ${(-gap).toInt()} 分！🎉"
            binding.tvScoreGap.setTextColor(resources.getColor(R.color.ios_success, null))
        } else {
            binding.tvScoreGap.text = "刚好达到目标！保持住！✨"
            binding.tvScoreGap.setTextColor(resources.getColor(R.color.ios_primary, null))
        }
    }

    /**
     * 显示知识点详情列表
     */
    private fun displayKnowledgePoints(
        abilities: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>
    ) {
        // 按能力分排序，弱项在前
        val sortedAbilities = abilities.sortedBy { it.abilityScore }
        
        // 构建显示文本
        val sb = StringBuilder()
        sb.appendLine("📊 知识点掌握情况（共${abilities.size}个）\n")
        
        // 按科目分组
        val groupedBySubject = sortedAbilities.groupBy { it.subject }
        
        groupedBySubject.forEach { (subject, points) ->
            sb.appendLine("【$subject】")
            points.forEach { point ->
                val stars = "★".repeat(point.abilityScore / 20) + "☆".repeat(5 - point.abilityScore / 20)
                val status = when {
                    point.abilityScore >= 80 -> "✅"
                    point.abilityScore >= 60 -> "⚠️"
                    else -> "❌"
                }
                sb.appendLine("  $status ${point.knowledgePoint}: ${point.abilityScore}分 $stars")
            }
            sb.appendLine()
        }
        
        binding.tvKnowledgePoints.text = sb.toString()
    }

    /**
     * 显示空状态
     */
    private fun showEmptyState() {
        binding.layoutContent.visibility = View.GONE
        binding.layoutEmpty.visibility = View.VISIBLE
        binding.tvEmptyHint.text = "暂无能力数据\n请上传试卷开始学习"
    }

    /**
     * 隐藏空状态
     */
    private fun hideEmptyState() {
        binding.layoutContent.visibility = View.VISIBLE
        binding.layoutEmpty.visibility = View.GONE
    }
    
    /**
     * 显示能力分析建议
     */
    private fun displayAnalysisSuggestions(suggestions: List<String>) {
        if (suggestions.isEmpty()) return
        
        // 将建议拼接成文本，显示在知识点详情上方
        val suggestionsText = suggestions.joinToString("\n\n") { "• $it" }
        
        // 这里可以扩展UI来专门显示建议
        // 暂时先通过Toast显示最重要的建议
        if (suggestions.isNotEmpty()) {
            activity?.runOnUiThread {
                Toast.makeText(requireContext(), suggestions.first(), Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
