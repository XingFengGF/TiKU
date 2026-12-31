package com.example.gaokaoaiplanner.ui.path

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.ai.AILearningPathOptimizer
import com.example.gaokaoaiplanner.databinding.FragmentLearningPathBinding
import kotlinx.coroutines.launch

/**
 * 学习路径可视化Fragment
 * 展示AI生成的个性化学习路径和瓶颈分析
 */
class LearningPathFragment : Fragment() {

    private var _binding: FragmentLearningPathBinding? = null
    private val binding get() = _binding!!

    private val app by lazy { GaokaoAIPlannerApp.instance }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLearningPathBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        setupUI()
        loadLearningPath()
    }

    private fun setupUI() {
        // 返回按钮
        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        // 刷新按钮
        binding.btnRefresh.setOnClickListener {
            loadLearningPath()
        }
    }

    private fun loadLearningPath() {
        lifecycleScope.launch {
            try {
                binding.progressBar.visibility = View.VISIBLE
                binding.tvEmptyHint.visibility = View.GONE
                binding.cardPathList.visibility = View.GONE
                binding.cardBottleneck.visibility = View.GONE

                // 获取当前科目（默认数学）
                val subject = arguments?.getString("subject") ?: "数学"
                
                // 调用AI学习路径优化器
                val pathResult = AILearningPathOptimizer.generateLearningPath(subject)
                
                if (pathResult == null || pathResult.nodes.isEmpty()) {
                    binding.tvEmptyHint.text = "暂无学习路径数据\n请先上传试卷或完成评估"
                    binding.tvEmptyHint.visibility = View.VISIBLE
                    return@launch
                }

                // 显示学习路径列表
                displayLearningPath(pathResult)
                
                // 显示瓶颈分析
                displayBottleneckAnalysis(pathResult)
                
            } catch (e: Exception) {
                android.util.Log.e("LearningPath", "加载学习路径失败: ${e.message}", e)
                Toast.makeText(requireContext(), "加载失败: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                binding.progressBar.visibility = View.GONE
            }
        }
    }

    private fun displayLearningPath(pathResult: AILearningPathOptimizer.LearningPath) {
        binding.cardPathList.visibility = View.VISIBLE
        
        // 构建路径节点文本
        val sb = StringBuilder()
        sb.appendLine("📍 AI推荐学习路径（共${pathResult.nodes.size}个节点）\n")
        
        pathResult.nodes.forEachIndexed { index, node ->
            val priorityIcon = when {
                node.priority >= 8 -> "🔴"
                node.priority >= 5 -> "🟡"
                else -> "🟢"
            }
            
            sb.appendLine("$priorityIcon ${index + 1}. ${node.knowledgePointName}")
            sb.appendLine("   优先级: ${node.priority}/10 | 预计学习: ${node.estimatedSessions}次")
            sb.appendLine("   当前能力: ${node.currentLevel}分 → 目标: ${node.targetLevel}分")
            if (node.reason.isNotEmpty()) {
                sb.appendLine("   💡 ${node.reason}")
            }
            sb.appendLine()
        }
        
        sb.appendLine("\n📊 预期提分: ${pathResult.expectedScoreGain}分")
        sb.appendLine("⏱️ 总学习时间: ${pathResult.totalEstimatedSessions}次")
        if (pathResult.strategy.isNotEmpty()) {
            sb.appendLine("\n🎯 学习策略: ${pathResult.strategy}")
        }
        
        binding.tvPathNodes.text = sb.toString()
    }

    private fun displayBottleneckAnalysis(pathResult: AILearningPathOptimizer.LearningPath) {
        if (pathResult.bottleneckAnalysis.isEmpty()) {
            binding.cardBottleneck.visibility = View.GONE
            return
        }
        
        binding.cardBottleneck.visibility = View.VISIBLE
        binding.tvBottleneckAnalysis.text = pathResult.bottleneckAnalysis
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
