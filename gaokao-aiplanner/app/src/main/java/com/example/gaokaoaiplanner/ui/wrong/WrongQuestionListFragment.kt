package com.example.gaokaoaiplanner.ui.wrong

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.databinding.FragmentWrongListBinding
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class WrongQuestionListFragment : Fragment() {

    private var _binding: FragmentWrongListBinding? = null
    private val binding get() = _binding!!

    private val app get() = GaokaoAIPlannerApp.instance
    private lateinit var adapter: WrongQuestionAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWrongListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = WrongQuestionAdapter { wrongQuestion ->
            val action = WrongQuestionListFragmentDirections.actionWrongListToDetail(wrongQuestion.id)
            findNavController().navigate(action)
        }

        binding.rvWrongQuestions.layoutManager = LinearLayoutManager(requireContext())
        binding.rvWrongQuestions.adapter = adapter

        binding.chipGroupFilter.setOnCheckedStateChangeListener { _, _ ->
            loadWrongQuestions()
        }

        binding.chipGroupSubject.setOnCheckedStateChangeListener { _, _ ->
            loadWrongQuestions()
        }

        binding.btnExportWrong.setOnClickListener {
            findNavController().navigate(R.id.exportCenterFragment)
        }

        binding.btnOrganize.setOnClickListener {
            findNavController().navigate(R.id.action_wrong_list_to_organize)
        }

        loadWrongQuestions()
    }

    private fun loadWrongQuestions() {
        val selectedLevel = getSelectedLevel()  // 0=全部, 1-5=等级, -1=今日待复习
        val selectedSubject = getSelectedSubject()
        
        lifecycleScope.launch {
            val questions = when (selectedLevel) {
                -1 -> {
                    // 今日待复习（基于Leitner间隔算法）
                    kotlinx.coroutines.flow.flowOf(
                        app.wrongQuestionRepository.getTodayReviewQuestions()
                    )
                }
                0 -> {
                    app.wrongQuestionRepository.getAllWrongQuestions()
                }
                else -> {
                    // 按掌握等级筛选
                    kotlinx.coroutines.flow.flowOf(
                        app.wrongQuestionRepository.getWrongQuestionsByLevel(selectedLevel)
                    )
                }
            }
            
            questions.collectLatest { list ->
                if (!isAdded || _binding == null) return@collectLatest
                val filteredList = if (selectedSubject != "全部") {
                    list.filter { it.subject == selectedSubject }
                } else {
                    list
                }
                adapter.submitList(filteredList)
                binding.tvEmpty.visibility = if (filteredList.isEmpty()) View.VISIBLE else View.GONE
                // 更新空提示文字
                binding.tvEmpty.text = if (selectedLevel == -1) "今日无需复习的错题" else "暂无错题记录"
            }
        }
    }

    /**
     * 获取选中的等级
     * @return 0=全部, 1-5=对应等级, -1=今日待复习
     */
    private fun getSelectedLevel(): Int {
        return when (binding.chipGroupFilter.checkedChipId) {
            R.id.chip_level_1 -> 1
            R.id.chip_level_2 -> 2
            R.id.chip_level_3 -> 3
            R.id.chip_level_4 -> 4
            R.id.chip_level_5 -> 5
            R.id.chip_today_review -> -1  // 今日待复习
            else -> 0  // 全部
        }
    }

    private fun getSelectedSubject(): String {
        return when (binding.chipGroupSubject.checkedChipId) {
            R.id.chip_subject_all -> "全部"
            R.id.chip_subject_chinese -> "语文"
            R.id.chip_subject_math -> "数学"
            R.id.chip_subject_english -> "英语"
            R.id.chip_subject_physics -> "物理"
            R.id.chip_subject_chemistry -> "化学"
            R.id.chip_subject_biology -> "生物"
            R.id.chip_subject_other -> "其他"
            else -> "全部"
        }
    }

    private fun inferSubject(knowledgePoint: String): String {
        val kpLower = knowledgePoint.lowercase()
        
        // 语文 - 优先检查
        if (kpLower.contains("文言") || kpLower.contains("古诗") || kpLower.contains("诗词") ||
            kpLower.contains("作文") || kpLower.contains("阅读理") || kpLower.contains("现代文") ||
            kpLower.contains("文学") || kpLower.contains("修辞") || kpLower.contains("语法") ||
            kpLower.contains("标点") || kpLower.contains("病句") || kpLower.contains("默写")) {
            return "语文"
        }
        
        // 英语 - 优先检查
        if (kpLower.contains("英语") || kpLower.contains("english") || kpLower.contains("单词") ||
            kpLower.contains("词汇") || kpLower.contains("语法") && kpLower.contains("英语") ||
            kpLower.contains("听力") || kpLower.contains("完形") || kpLower.contains("填空") ||
            kpLower.contains("阅读理解") && kpLower.contains("英语") ||
            kpLower.contains("写作") && kpLower.contains("英语") ||
            kpLower.contains("短语") || kpLower.contains("句型") || kpLower.contains("时态") ||
            kpLower.contains("语态") || kpLower.contains("从句") && kpLower.contains("英语")) {
            return "英语"
        }
        
        // 数学
        if (kpLower.contains("函数") || kpLower.contains("导数") || kpLower.contains("几何") ||
            kpLower.contains("代数") || kpLower.contains("三角") || kpLower.contains("统计") ||
            kpLower.contains("概率") || kpLower.contains("数列") || kpLower.contains("不等式") ||
            kpLower.contains("集合") || kpLower.contains("逻辑") || kpLower.contains("向量") ||
            kpLower.contains("复数") || kpLower.contains("立体几何") || kpLower.contains("解析几何") ||
            kpLower.contains("方程") || kpLower.contains("矩阵") || kpLower.contains("排列组合")) {
            return "数学"
        }
        
        // 物理
        if (kpLower.contains("电磁") || kpLower.contains("力学") || kpLower.contains("光学") ||
            kpLower.contains("热学") || kpLower.contains("原子") || kpLower.contains("动量") ||
            kpLower.contains("能量") || kpLower.contains("电路") || kpLower.contains("磁场") ||
            kpLower.contains("电场") || kpLower.contains("万有引力") || kpLower.contains("振动") ||
            kpLower.contains("波") || kpLower.contains("相对论") || kpLower.contains("牛顿") ||
            kpLower.contains("加速度") || kpLower.contains("速度") || kpLower.contains("力")) {
            return "物理"
        }
        
        // 化学
        if (kpLower.contains("有机") || kpLower.contains("反应") ||
            kpLower.contains("元素") || kpLower.contains("化合物") || kpLower.contains("化学方程式") ||
            kpLower.contains("酸碱") || kpLower.contains("氧化还原") || kpLower.contains("化学键") ||
            kpLower.contains("摩尔") || kpLower.contains("溶液") || kpLower.contains("电化学") ||
            kpLower.contains("化学平衡") || kpLower.contains("热化学") || kpLower.contains("离子") ||
            kpLower.contains("沉淀") || kpLower.contains("催化剂") || kpLower.contains("同分异构")) {
            return "化学"
        }
        
        // 生物
        if (kpLower.contains("细胞") || kpLower.contains("遗传") ||
            kpLower.contains("进化") || kpLower.contains("生态") || kpLower.contains("代谢") ||
            kpLower.contains("免疫") || kpLower.contains("神经") || kpLower.contains("植物") ||
            kpLower.contains("动物") || kpLower.contains("微生物") || kpLower.contains("生物技术") ||
            kpLower.contains("基因") || kpLower.contains("dna") || kpLower.contains("蛋白质") ||
            kpLower.contains("光合作用") || kpLower.contains("呼吸作用") || kpLower.contains("染色体")) {
            return "生物"
        }
        
        // 如果都不匹配，返回“其他”
        return "其他"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}