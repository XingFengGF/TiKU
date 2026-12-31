package com.example.gaokaoaiplanner.ui.stats

import android.os.Bundle
import android.transition.TransitionInflater
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.analyzer.IRTEbbinghausAnalyzer
import com.example.gaokaoaiplanner.core.energy.EnergyManager
import com.example.gaokaoaiplanner.data.local.entity.MockExamRecord
import com.example.gaokaoaiplanner.databinding.FragmentStatsBinding
import com.example.gaokaoaiplanner.ui.chart.ChartConfigurator
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay

class StatsFragment : Fragment() {

    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!

    private val app get() = GaokaoAIPlannerApp.instance
    private val energyManager = EnergyManager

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
        _binding = FragmentStatsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        loadStatistics()

        binding.btnExportStats.setOnClickListener {
            findNavController().navigate(R.id.exportCenterFragment)
        }

        binding.btnAddScore.setOnClickListener {
            findNavController().navigate(R.id.action_stats_to_add_score)
        }
    }

    private fun loadStatistics() {
        lifecycleScope.launch {
            // 加载平均能力分
            val avgAbility = app.knowledgePointAbilityRepository.getAverageAbilityScore()
            if (!isAdded || _binding == null) return@launch
            binding.tvAvgAbility.text = avgAbility?.let { String.format("%.1f", it) } ?: "--"

            // 加载任务完成率
            val startOfDay = com.example.gaokaoaiplanner.core.time.TimeManager.getStartOfDay()
            val todayTasks = app.learningTaskRepository.getTodayTasks(startOfDay)
            val completedTasks = todayTasks.count { 
                it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED 
            }
            val completionRate = if (todayTasks.isNotEmpty()) {
                (completedTasks.toFloat() / todayTasks.size * 100).toInt()
            } else {
                0
            }
            binding.tvTaskCompletion.text = "${completionRate}%"

            // 加载当前能量值
            val currentEnergy = energyManager.getCurrentEnergy()
            binding.tvCurrentEnergy.text = currentEnergy.toString()

            // 加载能量趋势
            val recentEnergy = app.energyLogRepository.getRecentEnergyValues(3)
            if (recentEnergy.size >= 2) {
                val trend = recentEnergy.joinToString(" → ") { it.toString() }
                binding.tvEnergyTrend.text = "近3日: $trend"
            } else {
                binding.tvEnergyTrend.text = "数据不足"
            }

            // 加载错题总数
            val wrongQuestions = withContext(Dispatchers.IO) {
                app.wrongQuestionRepository.getAllWrongQuestionsSync()
            }
            binding.tvWrongCount.text = wrongQuestions.size.toString()

            // 加载模考成绩对比
            loadMockExamComparison()
            
            // 📊 加载图表数据
            loadCharts()
        }
    }

    private fun loadMockExamComparison() {
        lifecycleScope.launch {
            val lastTwoRecords = app.mockExamRecordRepository.getLastTwoRecords()
            if (!isAdded || _binding == null) return@launch
            binding.layoutMockExamComparison.removeAllViews()

            if (lastTwoRecords.size >= 2) {
                val latestRecord = lastTwoRecords[0]
                val previousRecord = lastTwoRecords[1]

                // 创建对比视图
                val comparisonView = createComparisonView(latestRecord, previousRecord)
                binding.layoutMockExamComparison.addView(comparisonView)
            } else {
                // 显示暂无数据提示
                val noDataTextView = TextView(requireContext())
                noDataTextView.text = "暂无足够的模考数据进行对比"
                noDataTextView.textSize = 14f
                noDataTextView.setTextColor(resources.getColor(R.color.text_secondary, null))
                binding.layoutMockExamComparison.addView(noDataTextView)
            }
        }
    }

    private fun createComparisonView(latestRecord: MockExamRecord, previousRecord: MockExamRecord): View {
        val container = LinearLayout(requireContext())
        container.orientation = LinearLayout.VERTICAL
        container.setPadding(0, 8, 0, 8)

        // 考试信息
        val examInfoView = TextView(requireContext())
        examInfoView.text = "${latestRecord.examName} vs ${previousRecord.examName}"
        examInfoView.textSize = 14f
        examInfoView.setTextColor(resources.getColor(R.color.text_primary, null))
        examInfoView.setPadding(0, 0, 0, 8)
        container.addView(examInfoView)

        // 分数对比
        val scoreChange = latestRecord.score - previousRecord.score
        val scoreView = createComparisonRow("分数", latestRecord.score, previousRecord.score, scoreChange)
        container.addView(scoreView)

        // 班级/学校排名对比
        if (latestRecord.rank != null && previousRecord.rank != null) {
            val rankChange = previousRecord.rank - latestRecord.rank // 排名越小越好，所以正数表示进步
            val rankView = createComparisonRow("班级/学校排名", latestRecord.rank.toFloat(), previousRecord.rank.toFloat(), rankChange.toFloat())
            container.addView(rankView)
        }

        // 全市/全省排名对比
        if (latestRecord.totalRank != null && previousRecord.totalRank != null) {
            val totalRankChange = previousRecord.totalRank - latestRecord.totalRank // 排名越小越好，所以正数表示进步
            val totalRankView = createComparisonRow("全市/全省排名", latestRecord.totalRank.toFloat(), previousRecord.totalRank.toFloat(), totalRankChange.toFloat())
            container.addView(totalRankView)
        }

        return container
    }

    private fun createComparisonRow(label: String, currentValue: Float, previousValue: Float, change: Float): View {
        val row = LinearLayout(requireContext())
        row.orientation = LinearLayout.HORIZONTAL
        row.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )

        // 标签
        val labelView = TextView(requireContext())
        labelView.text = label
        labelView.textSize = 14f
        labelView.setTextColor(resources.getColor(R.color.text_secondary, null))
        labelView.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        )
        row.addView(labelView)

        // 当前值
        val currentValueView = TextView(requireContext())
        currentValueView.text = if (label.contains("排名")) {
            currentValue.toInt().toString()
        } else {
            String.format("%.1f", currentValue)
        }
        currentValueView.textSize = 14f
        currentValueView.setTextColor(resources.getColor(R.color.text_primary, null))
        currentValueView.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        )
        currentValueView.textAlignment = TextView.TEXT_ALIGNMENT_CENTER
        row.addView(currentValueView)

        // 变化
        val changeView = TextView(requireContext())
        val changeText = if (change > 0) {
            "↑ ${if (label.contains("排名")) change.toInt() else String.format("%.1f", change)}"
        } else if (change < 0) {
            "↓ ${if (label.contains("排名")) -change.toInt() else String.format("%.1f", -change)}"
        } else {
            "→ 0"
        }
        changeView.text = changeText
        changeView.textSize = 14f
        changeView.setTextColor(when {
            change > 0 -> android.graphics.Color.parseColor("#34C759") // ios_success
            change < 0 -> android.graphics.Color.parseColor("#FF3B30") // ios_error
            else -> resources.getColor(R.color.text_secondary, null)
        })
        changeView.layoutParams = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        )
        changeView.textAlignment = android.view.View.TEXT_ALIGNMENT_TEXT_END
        row.addView(changeView)

        return row
    }
    
    /**
     * 加载并显示图表
     */
    private var chartsInitialized = false
    
    private fun loadCharts() {
        if (chartsInitialized) return
        chartsInitialized = true
        
        lifecycleScope.launch {
            try {
                val allAbilities = withContext(Dispatchers.IO) {
                    app.knowledgePointAbilityRepository.getAllAbilitiesSync()
                }
                
                if (allAbilities.isEmpty()) {
                    return@launch
                }
                
                if (!isAdded || _binding == null) return@launch
                // 1. 学科能力雷达图
                setupSubjectRadarChart(allAbilities)
                
                // 其余图表延迟依次加载，避免同时创建6个图表卡顿
                delay(500)
                if (!isAdded || _binding == null) return@launch
                setupAbilityTrendChart()
                
                delay(300)
                if (!isAdded || _binding == null) return@launch
                setupWeakPointsHorizontalBarChart(allAbilities)
                
                delay(300)
                if (!isAdded || _binding == null) return@launch
                setupStudyTimePieChart()
                
                delay(300)
                if (!isAdded || _binding == null) return@launch
                setupKnowledgeScatterChart(allAbilities)
                
                delay(300)
                if (!isAdded || _binding == null) return@launch
                setupCombinedChart()
                
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    /**
     * 配置学科能力雷达图
     */
    private fun setupSubjectRadarChart(allAbilities: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>) {
        val groupedBySubject = allAbilities.groupBy { it.subject }
        
        // 选择前6个学科
        val subjects = groupedBySubject.keys.take(6).toList()
        val scores = subjects.map { subject ->
            IRTEbbinghausAnalyzer.calculateSubjectAbilityScore(groupedBySubject[subject]!!)
        }
        
        // 添加分数到标签中
        val labelsWithScores = subjects.mapIndexed { index, subject ->
            "$subject\n${scores[index].toInt()}分"
        }
        
        ChartConfigurator.setupRadarChart(
            chart = binding.radarChartSubjects,
            labels = labelsWithScores,
            values = scores
        )
    }
    
    /**
     * 配置能力趋势折线图（使用真实预测分数历史）
     */
    private suspend fun setupAbilityTrendChart() {
        // 从系统配置中获取预测分数历史
        val config = withContext(Dispatchers.IO) {
            app.systemConfigRepository.getSystemConfigSync()
        }
        val historyStr = config?.predictedScoreHistory
        
        if (historyStr.isNullOrEmpty()) {
            // 如果没有历史数据，显示空状态
            binding.lineChartTrend.clear()
            binding.lineChartTrend.setNoDataText("暂无预测分数历史数据")
            return
        }
        
        try {
            // 解析 JSON 格式的预测历史
            val jsonArray = org.json.JSONArray(historyStr)
            val dates = mutableListOf<String>()
            val scores = mutableListOf<Float>()
            
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val timestamp = obj.getLong("timestamp")
                val score = obj.getDouble("score").toFloat()
                
                // 格式化日期
                val calendar = java.util.Calendar.getInstance()
                calendar.timeInMillis = timestamp
                val dateStr = String.format("%02d/%02d", 
                    calendar.get(java.util.Calendar.MONTH) + 1,
                    calendar.get(java.util.Calendar.DAY_OF_MONTH))
                
                dates.add(dateStr)
                scores.add(score)
            }
            
            if (dates.isNotEmpty()) {
                ChartConfigurator.setupLineChart(
                    chart = binding.lineChartTrend,
                    dates = dates,
                    scores = scores,
                    label = "预测高考分数"
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            binding.lineChartTrend.clear()
            binding.lineChartTrend.setNoDataText("数据解析失败")
        }
    }
    
    /**
     * 配置薄弱知识点水平柱状图
     */
    private fun setupWeakPointsHorizontalBarChart(allAbilities: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>) {
        // 筛选最薄弱的10个知识点
        val weakPoints = allAbilities
            .sortedBy { it.abilityScore }
            .take(10)
        
        // 使用更清晰的标签格式：学科+完整知识点名称
        val labels = weakPoints.map { 
            "${it.subject}: ${it.knowledgePoint}"
        }
        val scores = weakPoints.map { it.abilityScore.toFloat() }
        
        ChartConfigurator.setupHorizontalBarChart(
            chart = binding.barChartWeakPoints,
            labels = labels,
            values = scores,
            title = "能力分"
        )
    }
    
    /**
     * 配置学习时间分布饼图（基于任务完成情况统计）
     */
    private suspend fun setupStudyTimePieChart() {
        // 获取最近7天的任务数据
        val since = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000
        val recentTasks = app.learningTaskRepository.getRecentTasks(7)
        
        if (recentTasks.isEmpty()) {
            binding.pieChartStudyTime.clear()
            binding.pieChartStudyTime.setNoDataText("暂无学习任务数据")
            return
        }
        
        // 按学科分组统计任务数量（作为学习时间的代理指标）
        val tasksBySubject = recentTasks.groupBy { task ->
            // 从知识点ID获取学科信息
            val ability = app.knowledgePointAbilityRepository.getAbilityById(task.knowledgePointId)
            ability?.subject ?: "其他"
        }
        
        // 取前6个学科
        val topSubjects = tasksBySubject.entries
            .sortedByDescending { it.value.size }
            .take(6)
        
        val subjects = topSubjects.map { it.key }
        val studyTime = topSubjects.map { it.value.size.toFloat() }  // 用任务数代表学习时间
        
        if (subjects.isNotEmpty()) {
            ChartConfigurator.setupPieChart(
                chart = binding.pieChartStudyTime,
                labels = subjects,
                values = studyTime
            )
        }
    }
    
    /**
     * 配置知识点能力散点图
     */
    private fun setupKnowledgeScatterChart(allAbilities: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>) {
        // 随机选择30个知识点进行展示
        val sampleAbilities = allAbilities.shuffled().take(30)
        val xValues = sampleAbilities.map { it.abilityScore.toFloat() }
        val yValues = sampleAbilities.map { it.masteryProbability?.toFloat() ?: 0f }
        // 使用完整标签：学科+知识点+分数
        val labels = sampleAbilities.map { 
            "${it.subject}\n${it.knowledgePoint}\n${it.abilityScore}分"
        }
        
        ChartConfigurator.setupScatterChart(
            chart = binding.scatterChartKnowledge,
            xValues = xValues,
            yValues = yValues,
            labels = labels
        )
    }
    
    /**
     * 配置能力分和任务完成度组合图（使用真实数据）
     */
    private suspend fun setupCombinedChart() {
        // 获取最近7天的数据
        val dates = mutableListOf<String>()
        val abilityScores = mutableListOf<Float>()
        val taskCompletion = mutableListOf<Float>()
        
        val calendar = java.util.Calendar.getInstance()
        for (i in 6 downTo 0) {
            calendar.timeInMillis = System.currentTimeMillis() - i * 24 * 60 * 60 * 1000
            val dayStart = calendar.timeInMillis
            calendar.add(java.util.Calendar.DAY_OF_MONTH, 1)
            val dayEnd = calendar.timeInMillis
            calendar.add(java.util.Calendar.DAY_OF_MONTH, -1)  // 恢复
            
            // 格式化日期
            val dateStr = String.format("%02d/%02d",
                calendar.get(java.util.Calendar.MONTH) + 1,
                calendar.get(java.util.Calendar.DAY_OF_MONTH))
            dates.add(dateStr)
            
            // 获取该天的任务完成率
            val dayTasks = app.learningTaskRepository.getTasksBetween(dayStart, dayEnd)
            val completedCount = dayTasks.count { 
                it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED 
            }
            val completionRate = if (dayTasks.isNotEmpty()) {
                (completedCount.toFloat() / dayTasks.size * 100)
            } else {
                0f
            }
            taskCompletion.add(completionRate)
            
            // 获取该天的平均能力分（简化：使用当前平均值）
            val avgAbility = app.knowledgePointAbilityRepository.getAverageAbilityScore() ?: 50f
            abilityScores.add(avgAbility)
        }
        
        ChartConfigurator.setupCombinedChart(
            chart = binding.combinedChart,
            dates = dates,
            lineValues = abilityScores,
            barValues = taskCompletion
        )
    }

    override fun onResume() {
        super.onResume()
        loadStatistics() // 每次返回时刷新数据
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}