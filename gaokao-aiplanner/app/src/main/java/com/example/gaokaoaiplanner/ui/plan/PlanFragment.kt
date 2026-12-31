package com.example.gaokaoaiplanner.ui.plan

import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.transition.TransitionInflater
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.planner.StudySchedulePlanner
import com.example.gaokaoaiplanner.core.task.PlanMode
import com.example.gaokaoaiplanner.core.task.TaskGenerator
import com.example.gaokaoaiplanner.core.task.TaskManager
import com.example.gaokaoaiplanner.databinding.FragmentPlanBinding
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PlanFragment : Fragment() {

    private var _binding: FragmentPlanBinding? = null
    private val binding get() = _binding!!

    private val app by lazy { GaokaoAIPlannerApp.instance }
    private var currentMode = PlanMode.BALANCED
    private var taskAdapter: TaskAdapter? = null
    private var soundPool: SoundPool? = null
    private var completeSoundId: Int = 0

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
        _binding = FragmentPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        
        // 立即执行的关键操作
        setupRecyclerView()
        setupModeToggle()
        setupFuseSettings()
        
        // 延迟执行的非关键操作
        viewLifecycleOwner.lifecycleScope.launch {
            // 等待UI绘制完成
            delay(100)
            
            // 加载任务（关键功能）
            loadTasks()
        }
        
        // 延迟执行的次要操作
        viewLifecycleOwner.lifecycleScope.launch {
            // 等待更多时间
            delay(500)
            
            // 初始化音效池
            initSoundPool()
            
            // 加载今日学习计划
            loadTodaySchedule()
        }
    }

    private fun initSoundPool() {
        try {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            soundPool = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                SoundPool.Builder()
                    .setMaxStreams(1)
                    .setAudioAttributes(audioAttributes)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                SoundPool(1, android.media.AudioManager.STREAM_NOTIFICATION, 0)
            }
            // Commented out due to missing sound resource
            // completeSoundId = soundPool?.load(requireContext(), R.raw.notification_decorator_confirm, 1) ?: 0
        } catch (e: Exception) {
            soundPool = null
            completeSoundId = 0
        }
    }

    private fun setupModeToggle() {
        binding.toggleGroupMode.check(R.id.btn_mode_balanced)

        binding.toggleGroupMode.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                currentMode = when (checkedId) {
                    R.id.btn_mode_extreme -> PlanMode.EXTREME
                    R.id.btn_mode_easy -> PlanMode.EASY
                    else -> PlanMode.BALANCED
                }
                lifecycleScope.launch {
                    val tasks = TaskManager.regenerateTasks(currentMode)
                    updateTaskList(tasks)
                }
            }
        }
    }

    private fun setupRecyclerView() {
        binding.rvTasks.layoutManager = LinearLayoutManager(requireContext())
        // 优化RecyclerView动画性能
        binding.rvTasks.itemAnimator = androidx.recyclerview.widget.DefaultItemAnimator().apply {
            // 缩短动画持续时间以提高性能
            addDuration = 200
            removeDuration = 200
            moveDuration = 200
            changeDuration = 200
            // 启用动画批量处理
            supportsChangeAnimations = true
        }
        // 启用硬件加速
        binding.rvTasks.setHasFixedSize(true)
        binding.rvTasks.setItemViewCacheSize(10)
    }

    private fun setupFuseSettings() {
        binding.btnFuseSettings.setOnClickListener {
            showFuseSettingsDialog()
        }
    }

    private fun loadTasks() {
        lifecycleScope.launch {
            val tasks = TaskManager.getTodayTasks()
            updateTaskList(tasks)
        }
    }
    
    /**
     * 加载今日学习计划
     */
    private fun loadTodaySchedule() {
        lifecycleScope.launch {
            try {
                val schedule = StudySchedulePlanner.generateTodaySchedule()
                
                if (schedule.sessions.isNotEmpty()) {
                    // 显示卡片
                    binding.cardTodaySchedule.visibility = View.VISIBLE
                    
                    // 更新摘要信息
                    binding.tvScheduleSummary.text = "总学习时长：${schedule.totalStudyTime}分钟"
                    
                    // 显示第一项任务
                    val firstSession = schedule.sessions.firstOrNull { 
                        it.startTime > getCurrentTime() 
                    } ?: schedule.sessions.firstOrNull()
                    
                    if (firstSession != null) {
                        binding.tvFirstSession.text = "下一项：${firstSession.startTime} ${firstSession.subject} - ${firstSession.knowledgePoint}"
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    /**
     * 获取当前时间（HH:mm格式）
     */
    private fun getCurrentTime(): String {
        val calendar = java.util.Calendar.getInstance()
        val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
        val minute = calendar.get(java.util.Calendar.MINUTE)
        return String.format("%02d:%02d", hour, minute)
    }
    
    /**
     * 播放任务完成动画
     */
    private fun animateTaskCompletion(taskId: Long) {
        viewLifecycleOwner.lifecycleScope.launch {
            // 等待一下，让用户看到勾选效果
            kotlinx.coroutines.delay(300)
            
            // RecyclerView会自动处理排序和移动动画
            // AsyncListDiffer会触发动画效果
        }
    }
    
    /**
     * 显示庆祝对话框
     */
    private fun showCelebrationDialog(completedCount: Int, totalCount: Int) {
        // 先播放礼花动画
        showConfettiAnimation()
        
        // 延迟显示对话框，让用户先看到礼花
        viewLifecycleOwner.lifecycleScope.launch {
            kotlinx.coroutines.delay(1500)
            
            val dialog = androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("🎉 太棒了！")
                .setMessage("今日 $completedCount/$totalCount 个任务全部完成！\n\n你今天的表现非常出色，继续保持！")
                .setPositiveButton("再添加任务") { _, _ ->
                    // 生成更多任务
                    lifecycleScope.launch {
                        val config = app.systemConfigRepository.getOrCreateConfig()
                        val newTasks = TaskGenerator.generateDailyTasks(
                            PlanMode.BALANCED,  // 使用均衡模式
                            config
                        )
                        if (newTasks.isNotEmpty()) {
                            Toast.makeText(requireContext(), "已添加 ${newTasks.size} 个新任务", Toast.LENGTH_SHORT).show()
                            updateTaskList(newTasks)
                        } else {
                            Toast.makeText(requireContext(), "没有更多适合的任务了", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .setNegativeButton("今天休息") { dialog, _ ->
                    dialog.dismiss()
                    Toast.makeText(requireContext(), "好好休息，明天继续加油！💪", Toast.LENGTH_SHORT).show()
                }
                .setCancelable(false)
                .create()
            
            dialog.show()
        }
    }
    
    /**
     * 显示礼花动画
     */
    private fun showConfettiAnimation() {
        // 使用简单的View动画模拟礼花效果
        val decorView = requireActivity().window.decorView as android.view.ViewGroup
        
        // 创建多个彩色圆点作为礼花
        val colors = listOf(
            android.graphics.Color.RED,
            android.graphics.Color.YELLOW,
            android.graphics.Color.GREEN,
            android.graphics.Color.BLUE,
            android.graphics.Color.MAGENTA,
            android.graphics.Color.CYAN
        )
        
        for (i in 0 until 30) {
            val confetti = android.view.View(requireContext()).apply {
                setBackgroundColor(colors[i % colors.size])
                val size = (10..20).random()
                layoutParams = android.view.ViewGroup.LayoutParams(size, size)
                x = (Math.random() * decorView.width).toFloat()
                y = -size.toFloat()
            }
            
            decorView.addView(confetti)
            
            // 动画：下落 + 旋转
            confetti.animate()
                .translationY(decorView.height.toFloat())
                .rotationBy((360..720).random().toFloat())
                .setDuration((1500..2500).random().toLong())
                .withEndAction {
                    decorView.removeView(confetti)
                }
                .start()
        }
    }

    private suspend fun updateTaskList(tasks: List<com.example.gaokaoaiplanner.data.local.entity.LearningTask>) {
        val mutableTasks = tasks.toMutableList()
        
        // 获取所有知识点信息，构建ID到(学科, 知识点)的映射
        val knowledgePointMap = withContext(Dispatchers.IO) {
            app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        }
            .associate { ability -> ability.id to (ability.subject to ability.knowledgePoint) }
        
        if (taskAdapter == null) {
            taskAdapter = TaskAdapter(
                requireContext(),
                onTaskChecked = { task, isChecked ->
                    if (isChecked) {
                        // 【修复】使用系统默认通知音效
                        try {
                            val soundUri = android.media.RingtoneManager.getDefaultUri(
                                android.media.RingtoneManager.TYPE_NOTIFICATION
                            )
                            val ringtone = android.media.RingtoneManager.getRingtone(
                                requireContext(), soundUri
                            )
                            ringtone?.play()
                            // 2秒后自动停止
                            binding.root.postDelayed({ ringtone?.stop() }, 2000)
                        } catch (e: Exception) {
                            // 静默失败，不影响主流程
                        }
                        
                        lifecycleScope.launch {
                            val result = TaskManager.completeTask(task.id)
                            
                            // 播放完成动画
                            animateTaskCompletion(task.id)
                            
                            taskAdapter?.updateTasks(result.updatedTasks)
                            
                            // 检查是否全部完成
                            if (result.allCompleted) {
                                showCelebrationDialog(result.completedCount, result.totalCount)
                            }
                        }
                    }
                },
                onTaskSkipped = { task ->
                    lifecycleScope.launch {
                        TaskManager.skipTask(task.id)
                        Toast.makeText(requireContext(), "任务已跳过，能量-15", Toast.LENGTH_SHORT).show()
                    }
                },
                knowledgePointMap = knowledgePointMap
            )
            taskAdapter?.updateTasks(mutableTasks)
            binding.rvTasks.adapter = taskAdapter

            val itemTouchHelper = ItemTouchHelper(SwipeToSkipCallback(requireContext(), taskAdapter!!))
            itemTouchHelper.attachToRecyclerView(binding.rvTasks)
        } else {
            // 直接更新任务列表，触发动画
            taskAdapter?.updateTasks(tasks)
        }
    }

    private fun showFuseSettingsDialog() {
        val dialogView = LayoutInflater.from(requireContext())
            .inflate(R.layout.dialog_fuse_settings, null)

        val dialog = AlertDialog.Builder(requireContext())
            .setView(dialogView)
            .create()

        val seekTaskLimit = dialogView.findViewById<SeekBar>(R.id.seek_task_limit)
        val tvTaskLimitValue = dialogView.findViewById<android.widget.TextView>(R.id.tv_task_limit_value)
        val seekImprovementCap = dialogView.findViewById<SeekBar>(R.id.seek_improvement_cap)
        val tvImprovementCapValue = dialogView.findViewById<android.widget.TextView>(R.id.tv_improvement_cap_value)
        val switchHardProblems = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switch_hard_problems)
        val switchAutoReduce = dialogView.findViewById<com.google.android.material.switchmaterial.SwitchMaterial>(R.id.switch_auto_reduce)
        val btnSaveFuse = dialogView.findViewById<MaterialButton>(R.id.btn_save_fuse)

        lifecycleScope.launch {
            val config = withContext(Dispatchers.IO) {
                app.systemConfigRepository.getSystemConfigSync()
            }
            config?.let {
                seekTaskLimit.progress = it.dailyTaskLimit - 1
                tvTaskLimitValue.text = it.dailyTaskLimit.toString()
                val capProgress = ((it.dailyImprovementCap - 1.5f) / 0.5f).toInt()
                seekImprovementCap.progress = capProgress.coerceIn(0, 5)
                tvImprovementCapValue.text = String.format("%.1f", it.dailyImprovementCap)
                switchHardProblems.isChecked = it.allowHardProblems
                switchAutoReduce.isChecked = it.autoReduceOnLowEnergy
            }
        }

        seekTaskLimit.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = progress + 1
                tvTaskLimitValue.text = value.toString()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        seekImprovementCap.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = 1.5f + progress * 0.5f
                tvImprovementCapValue.text = String.format("%.1f", value)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        btnSaveFuse.setOnClickListener {
            val taskLimit = seekTaskLimit.progress + 1
            val improvementCap = 1.5f + seekImprovementCap.progress * 0.5f
            val allowHard = switchHardProblems.isChecked
            val autoReduce = switchAutoReduce.isChecked

            lifecycleScope.launch {
                app.systemConfigRepository.updateDailyTaskLimit(taskLimit)
                app.systemConfigRepository.updateDailyImprovementCap(improvementCap)
                app.systemConfigRepository.updateAllowHardProblems(allowHard)
                app.systemConfigRepository.updateAutoReduceOnLowEnergy(autoReduce)
                Toast.makeText(requireContext(), "熔断设置已保存", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        soundPool?.release()
        soundPool = null
        _binding = null
    }
}
