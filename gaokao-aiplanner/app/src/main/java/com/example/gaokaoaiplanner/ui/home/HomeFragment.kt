package com.example.gaokaoaiplanner.ui.home

import android.animation.AnimatorInflater
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import com.example.gaokaoaiplanner.core.animation.AnimationManager
import com.example.gaokaoaiplanner.core.animation.AnimationPerformanceMonitor
import android.app.DatePickerDialog
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.transition.TransitionInflater
import android.util.Log
import android.view.Choreographer
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.view.MenuHost
import androidx.core.view.MenuProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.R
import com.example.gaokaoaiplanner.core.ai.AIDispatcher
import com.example.gaokaoaiplanner.core.ai.SceneTrigger
import com.example.gaokaoaiplanner.core.ai.UserPersonaEngine
import com.example.gaokaoaiplanner.core.energy.EnergyManager
import com.example.gaokaoaiplanner.core.theme.ThemeHelper
import com.example.gaokaoaiplanner.core.theme.ThemeManager
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.EnergyLog
import com.example.gaokaoaiplanner.databinding.FragmentHomeBinding
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date
import kotlin.math.pow

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val app by lazy { GaokaoAIPlannerApp.instance }
    private val handler = Handler(Looper.getMainLooper())
    private var countdownRunnable: Runnable? = null
    private var energyRunnable: Runnable? = null
    private var countdownCallback: Choreographer.FrameCallback? = null
    private var energyCallback: Choreographer.FrameCallback? = null
    private var lastCountdownUpdateTime = 0L
    private var lastEnergyUpdateTime = 0L
    private val COUNTDOWN_UPDATE_INTERVAL = 1000L // 1秒更新一次倒计时
    private val ENERGY_UPDATE_INTERVAL = 10000L // 10秒更新一次能量值
    private var examDate = Date(TimeManager.getGaokaoTimestamp())

    private val energyManager = EnergyManager
    private lateinit var themeManager: ThemeManager
    private var soundPool: SoundPool? = null
    private var completeSoundId: Int = 0
    
    // 动画相关常量
    private val CARD_ANIMATION_DURATION = 300L
    private val CARD_CLICK_ANIMATION_DURATION = 150L
    private val DOUBLE_CLICK_TIMEOUT = 300L // 双击超时时间
    private var lastClickTime = 0L // 上次点击时间
    
    // AI引擎相关
    private var hasRefreshedPersonaToday = false // 今日是否已刷新用户画像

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
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        themeManager = ThemeManager(requireContext())
        
        // 立即执行的关键操作
        setupMenu()
        setupUI()
        setupCardClickAnimations()
        
        // 延迟执行的非关键操作
        viewLifecycleOwner.lifecycleScope.launch {
            // 等待UI绘制完成
            delay(100)
            
            // 启动卡片加载动画
            startCardLoadAnimation()
            
            // 并行加载数据，提高响应速度
            val loadJob = launch {
                loadData()
            }
            
            val energyJob = launch {
                loadEnergyData()
            }
            
            val sceneJob = launch {
                checkTimeScene()
            }
            
            val gaokaoJob = launch {
                checkGaokaoDay()
            }
            
            // 等待所有并行任务完成
            listOf(loadJob, energyJob, sceneJob, gaokaoJob).forEach { it.join() }
            
            // 数据加载完成后，启动倒计时定时器
            startCountdownTimer()
            
            // 启动能量刷新定时器
            startEnergyRefreshTimer()
        }
        
        // 延迟执行的次要操作
        viewLifecycleOwner.lifecycleScope.launch {
            // 等待更多时间，确保UI完全就绪
            delay(500)
            
            // 并行执行次要操作
            launch {
                setupSceneTrigger()
            }
            
            launch {
                initSoundPool()
            }
            
            launch {
                updateSmartMotivation()
            }
            
            launch {
                loadWeakestDimension()
            }
            
            launch {
                loadKnowledgeStatus()  // 加载知识点掌握情况
            }
        }
    }
    
    /**
     * 启动卡片加载动画
     */
    private fun startCardLoadAnimation() {
        val cards = listOf(
            binding.cardCountdown,
            binding.cardEnergy,
            binding.cardMotivation,
            binding.cardAnalysis
        )
        
        cards.forEachIndexed { index, card ->
            // 确保卡片初始可见
            card.alpha = 1f
            card.scaleX = 1f
            card.scaleY = 1f
            
            // 暂时禁用加载动画，避免空白问题
            // val delay = index * 100L
            // val animatorSet = AnimationManager.getCardLoadAnimation()
            // animatorSet.startDelay = delay
            // AnimationPerformanceMonitor.monitor(animatorSet, "CardLoadAnimation")
            // AnimationManager.runAnimation(card, animatorSet)
        }
    }
    
    /**
     * 为卡片添加点击动画效果
     */
    private fun addCardClickAnimation(card: View) {
        card.setOnTouchListener { v, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    // 按下时缩小 - 使用缓存的动画
                    val pressAnimation = AnimationManager.getPressAnimation()
                    AnimationPerformanceMonitor.monitor(pressAnimation, "PressAnimation")
                    AnimationManager.runAnimation(v, pressAnimation)
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    // 抬起或取消时恢复 - 使用缓存的动画
                    val releaseAnimation = AnimationManager.getReleaseAnimation()
                    AnimationPerformanceMonitor.monitor(releaseAnimation, "ReleaseAnimation")
                    AnimationManager.runAnimation(v, releaseAnimation)
                }
            }
            false // 返回 false 让点击事件继续传递
        }
    }
    
    /**
     * 执行双击反馈动画
     */
    private fun performDoubleClickAnimation(view: View) {
        // 使用缓存的缩放反馈动画
        val animatorSet = AnimationManager.getScaleFeedbackAnimation()
        AnimationPerformanceMonitor.monitor(animatorSet, "DoubleClickAnimation")
        AnimationManager.runAnimation(view, animatorSet)
        
        // 显示双击反馈提示
        Toast.makeText(requireContext(), "双击反馈", Toast.LENGTH_SHORT).show()
    }
    
    /**
     * 设置卡片点击动画
     */
    private fun setupCardClickAnimations() {
        val clickableCards = listOf(
            binding.cardCountdown,
            binding.cardEnergy,
            binding.cardMotivation,
            binding.cardAnalysis,
            binding.cardDiagnosis,
            binding.cardDailyBriefing
        )
        
        clickableCards.forEach { card ->
            addCardClickAnimation(card)
        }
    }

    private fun setupMenu() {
        val menuHost: MenuHost = requireActivity()
        menuHost.addMenuProvider(object : MenuProvider {
            override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
                menuInflater.inflate(R.menu.home_menu, menu)
            }

            override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
                return when (menuItem.itemId) {
                    R.id.action_upload -> {
                        findNavController().navigate(R.id.examUploadFragment)
                        true
                    }
                    R.id.action_wrong_book -> {
                        findNavController().navigate(R.id.wrongQuestionListFragment)
                        true
                    }
                    R.id.action_knowledge_tree -> {
                        findNavController().navigate(R.id.knowledgeTreeFragment)
                        true
                    }
                    R.id.action_export -> {
                        findNavController().navigate(R.id.exportCenterFragment)
                        true
                    }
                    R.id.action_stats -> {
                        findNavController().navigate(R.id.statsFragment)
                        true
                    }
                    R.id.action_calibrate_date -> {
                        showDatePicker()
                        true
                    }
                    else -> false
                }
            }
        }, viewLifecycleOwner, Lifecycle.State.RESUMED)
    }

    private fun setupUI() {
        // 设置SwipeRefreshLayout的自定义颜色
        binding.swipeRefresh.setColorSchemeResources(R.color.primary, R.color.secondary, R.color.ios_primary)
        binding.swipeRefresh.setProgressBackgroundColorSchemeResource(R.color.background_card)
        
        binding.swipeRefresh.setOnRefreshListener {
            loadData()
        }

        // 快捷操作按钮
        binding.btnUploadExam.setOnClickListener {
            findNavController().navigate(R.id.examUploadFragment)
        }

        binding.btnWrongQuestions.setOnClickListener {
            findNavController().navigate(R.id.wrongQuestionListFragment)
        }

        binding.btnExport.setOnClickListener {
            findNavController().navigate(R.id.exportCenterFragment)
        }
        
        // 能力分析报告入口 - 使用双击检测的点击处理
        binding.cardAnalysis.setOnClickListener {
            handleCardClick(binding.cardAnalysis) { 
                findNavController().navigate(R.id.analysisFragment)
            }
        }
        
        // 题库组卷入入口 - 使用双击检测的点击处理
        binding.cardTikuBank.setOnClickListener {
            handleCardClick(binding.cardTikuBank) { 
                findNavController().navigate(R.id.tikuQuestionBankFragment)
            }
        }
        
        // AI学习路径入口 - 使用双击检测的点击处理
        binding.cardAiLearningPath.setOnClickListener {
            handleCardClick(binding.cardAiLearningPath) {
                // 【修改】自动选择第一个有活动记录的科目
                lifecycleScope.launch {
                    val activeSubject = getFirstActiveSubject() ?: "数学"
                    val bundle = Bundle().apply {
                        putString("subject", activeSubject)
                    }
                    findNavController().navigate(R.id.learningPathFragment, bundle)
                }
            }
        }
        
        // 能量卡片功能设置
        setupEnergyUI()
    }
    
    /**
     * 获取第一个有活动记录的科目
     * 有活动记录 = abilityScore != 初始值(50)
     */
    private suspend fun getFirstActiveSubject(): String? {
        return try {
            val abilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            abilities
                .filter { it.abilityScore != 50 } // 50 是初始值
                .map { it.subject }
                .distinct()
                .firstOrNull()
        } catch (e: Exception) {
            android.util.Log.e("HomeFragment", "获取活动科目失败: ${e.message}", e)
            null
        }
    }
    
    /**
     * 处理卡片点击，支持双击检测
     */
    private fun handleCardClick(card: View, onClick: () -> Unit) {
        card.setOnClickListener {
            val currentTime = System.currentTimeMillis()
            if (currentTime - lastClickTime < DOUBLE_CLICK_TIMEOUT) {
                // 双击事件
                performDoubleClickAnimation(card)
            } else {
                // 单击事件
                onClick()
            }
            lastClickTime = currentTime
        }
    }

    private fun setupSceneTrigger() {
        SceneTrigger.setMotivationCallback { message ->
            // 检查Fragment是否仍然 attached 且 binding 有效
            if (isAdded && _binding != null) {
                activity?.runOnUiThread {
                    // 再次检查，防止在runOnUiThread期间Fragment被销毁
                    if (_binding != null) {
                        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
                    }
                }
            }
        }

        SceneTrigger.setBriefingCallback { briefing ->
            // 检查Fragment是否仍然 attached 且 binding 有效
            if (isAdded && _binding != null) {
                activity?.runOnUiThread {
                    // 再次检查，防止在runOnUiThread期间Fragment被销毁
                    if (_binding != null) {
                        binding.tvDailyBriefing.text = briefing
                        binding.cardDailyBriefing.visibility = View.VISIBLE
                    }
                }
            }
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
                SoundPool(1, AudioManager.STREAM_NOTIFICATION, 0)
            }
            // Commented out due to missing sound resource
            // completeSoundId = soundPool?.load(requireContext(), R.raw.notification_decorator_confirm, 1) ?: 0
        } catch (e: Exception) {
            soundPool = null
            completeSoundId = 0
        }
    }

    private fun setupEnergyUI() {
        binding.btnReduceLoad.setOnClickListener {
            lifecycleScope.launch {
                val result = energyManager.reduceTaskLoad()
                Snackbar.make(binding.root, result.message, Snackbar.LENGTH_LONG).show()
                loadEnergyData()
            }
        }

        binding.cardEnergy.setOnClickListener {
            lifecycleScope.launch {
                val recent = app.energyLogRepository.getRecentEnergyValues(3)
                val trend = recent.joinToString(" → ") { it.toString() }
                Toast.makeText(requireContext(), "近3日能量: $trend", Toast.LENGTH_LONG).show()
            }
        }
    }

    private suspend fun loadEnergyData() {
        val currentEnergy = energyManager.getCurrentEnergy()
        updateEnergyDisplay(currentEnergy)
    }

    private fun updateEnergyDisplay(energy: Int) {
        // 动画更新能量值
        animateEnergyValue(energy)
        
        // 直接更新进度条
        binding.progressEnergy.progress = energy
        binding.tvEnergyState.text = energyManager.getEnergyStateDescription(energy)

        if (energy >= 100) {
            binding.tvEnergyValue.setTextColor(resources.getColor(R.color.ios_warning, null))
            Toast.makeText(requireContext(), "🎉 能量已满！今天状态极佳", Toast.LENGTH_SHORT).show()
        } else {
            val color = energyManager.getEnergyColor(energy)
            binding.tvEnergyValue.setTextColor(color)
        }
    }

    private fun animateEnergyValue(targetEnergy: Int) {
        val currentEnergy = binding.tvEnergyValue.text.toString().toIntOrNull() ?: 0
        
        // 使用ValueAnimator代替手动帧动画，提高性能
        val animator = ValueAnimator.ofInt(currentEnergy, targetEnergy)
        animator.duration = 500L // 动画持续时间
        animator.addUpdateListener { animation ->
            // 检查 Fragment 是否仍然有效
            if (!isAdded || _binding == null) {
                animator.cancel()
                return@addUpdateListener
            }
            val animatedValue = animation.animatedValue as Int
            binding.tvEnergyValue.text = animatedValue.toString()
        }
        animator.start()
    }

    private fun onTaskCompletedWithFeedback(taskView: View) {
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
            taskView.postDelayed({ ringtone?.stop() }, 2000)
        } catch (e: Exception) {
            // 静默失败，不影响主流程
        }

        // 使用缓存的缩放反馈动画
        val animSet = AnimationManager.getScaleFeedbackAnimation()
        AnimationPerformanceMonitor.monitor(animSet, "TaskCompleteAnimation")
        AnimationManager.runAnimation(taskView, animSet)

        lifecycleScope.launch {
            val newEnergy = energyManager.updateEnergy(5, EnergyLog.TriggerReason.TASK_COMPLETED)
            updateEnergyDisplay(newEnergy)
        }
    }

    private fun loadData() {
        viewLifecycleOwner.lifecycleScope.launch {
            val config = withContext(Dispatchers.IO) {
                app.systemConfigRepository.getSystemConfigSync()
            }

            config?.let {
                examDate = if (it.gaokaoDate > 0) {
                    Date(it.gaokaoDate)
                } else {
                    Date(TimeManager.getGaokaoTimestamp())
                }
            } ?: run {
                examDate = Date(TimeManager.getGaokaoTimestamp())
            }

            updateCountdownDisplay()
            checkSprintBanner()
            checkFirstTimeLocalAIGuide()

            // 更新 Widget 数据
            app.updateWidgetData()

            binding.swipeRefresh.isRefreshing = false
        }
    }
    
    /**
     * 检查是否首次启动，显示本地AI引导
     */
    private fun checkFirstTimeLocalAIGuide() {
        val sharedPreferences = requireContext().getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
        val hasShownLocalAIGuide = sharedPreferences.getBoolean("has_shown_local_ai_guide", false)
        
        if (!hasShownLocalAIGuide) {
            // 显示本地AI引导卡片
            showLocalAIGuideCard()
            // 标记已显示
            sharedPreferences.edit().putBoolean("has_shown_local_ai_guide", true).apply()
        }
    }
    
    /**
     * 显示本地AI引导卡片
     */
    private fun showLocalAIGuideCard() {
        val snackbar = Snackbar.make(binding.root, "💡 您可以开启本地AI，离线也能获得智能建议，完全免费，隐私安全。", Snackbar.LENGTH_LONG)
        snackbar.setAction("去设置") {
            findNavController().navigate(R.id.settingsFragment)
        }
        snackbar.show()
    }

    private fun checkSprintBanner() {
        val binding = _binding ?: return
        val daysUntilExam = TimeManager.getDaysUntilExam()
        if (daysUntilExam <= 30) {
            binding.tvSprintBanner.visibility = View.VISIBLE
            binding.tvSprintBanner.text = "🎯 考前冲刺模式已开启，聚焦高频易错点"
        } else {
            binding.tvSprintBanner.visibility = View.GONE
        }
    }

    private fun startCountdownTimer() {
        // 先移除之前的回调，避免重复
        countdownRunnable?.let { handler.removeCallbacks(it) }
        countdownCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        
        countdownCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                // 检查 binding 是否有效
                if (_binding == null) {
                    return
                }
                
                val currentTime = System.currentTimeMillis()
                // 只在间隔时间到了且可见状态下更新
                if (isVisible && currentTime - lastCountdownUpdateTime >= COUNTDOWN_UPDATE_INTERVAL) {
                    updateCountdownDisplay()
                    checkSprintBanner()
                    checkTimeScene() // 检查时间场景和主题切换
                    lastCountdownUpdateTime = currentTime
                }
                
                // 继续注册下一帧回调
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        
        // 启动Choreographer回调
        Choreographer.getInstance().postFrameCallback(countdownCallback!!)
    }

    private fun startEnergyRefreshTimer() {
        // 先移除之前的回调，避免重复
        energyRunnable?.let { handler.removeCallbacks(it) }
        energyCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        
        energyCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                // 检查 binding 是否有效
                if (_binding == null) {
                    return
                }
                
                val currentTime = System.currentTimeMillis()
                // 只在间隔时间到了且可见状态下更新
                if (isVisible && currentTime - lastEnergyUpdateTime >= ENERGY_UPDATE_INTERVAL) {
                    viewLifecycleOwner.lifecycleScope.launch {
                        loadEnergyData()
                    }
                    lastEnergyUpdateTime = currentTime
                }
                
                // 继续注册下一帧回调
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        
        // 启动Choreographer回调
        Choreographer.getInstance().postFrameCallback(energyCallback!!)
    }

    private fun updateCountdownDisplay() {
        val binding = _binding ?: return

        val now = Date()
        val diff = examDate.time - now.time

        if (diff <= 0) {
            binding.tvCountdownDays.text = "0"
            binding.tvCountdownTime.text = "00:00:00"
            binding.tvCountdownSeconds.text = "0"
            return
        }

        val secondsTotal = diff / 1000
        val days = secondsTotal / 86400
        val hours = (secondsTotal % 86400) / 3600
        val minutes = (secondsTotal % 3600) / 60
        val seconds = secondsTotal % 60
        
        // 计算总小时数（包含天数转换）
        val totalHours = secondsTotal / 3600
        val remainingMinutes = (secondsTotal % 3600) / 60
        val remainingSeconds = secondsTotal % 60

        binding.tvCountdownDays.text = days.toString()
        binding.tvCountdownTime.text = String.format("%02d:%02d:%02d", hours, minutes, seconds)
        binding.tvCountdownSeconds.text = String.format("%,d", secondsTotal)
    }

    private fun checkTimeScene() {
        viewLifecycleOwner.lifecycleScope.launch {
            val currentScene = TimeManager.getCurrentTimeScene()
            val config = withContext(Dispatchers.IO) {
                app.systemConfigRepository.getSystemConfigSync()
            }

            if (config?.timeScene != currentScene) {
                app.systemConfigRepository.updateTimeScene(currentScene)
                // 检查并切换主题
                ThemeHelper.checkAndSwitchToNightMode(requireContext(), themeManager)
                updateNightMode()
            } else {
                // 即使场景未变化，也检查主题是否需要切换（例如应用启动时）
                ThemeHelper.checkAndSwitchToNightMode(requireContext(), themeManager, showDialog = false)
            }
        }
    }

    private fun updateNightMode() {
        if (themeManager.isDarkMode()) {
            requireActivity().window.decorView.setBackgroundColor(resources.getColor(android.R.color.black))
        } else {
            requireActivity().window.decorView.setBackgroundColor(resources.getColor(R.color.ios_background))
        }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance()
        val datePickerDialog = DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                val selectedCalendar = Calendar.getInstance()
                selectedCalendar.set(year, month, dayOfMonth, 9, 0, 0)
                selectedCalendar.set(Calendar.MILLISECOND, 0)
                examDate = selectedCalendar.time

                viewLifecycleOwner.lifecycleScope.launch {
                    app.systemConfigRepository.updateGaokaoDate(examDate.time)
                }
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        datePickerDialog.show()
    }

    /**
     * 更新智能励志话语 - 使用AI根据用户状态生成个性化励志语
     */
    private suspend fun updateSmartMotivation() {
        try {
            val energy = energyManager.getCurrentEnergy()
            
            // 获取今日任务（使用当前时间的当天0点）
            val calendar = Calendar.getInstance()
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            val startOfDay = calendar.timeInMillis
            
            val tasks = app.learningTaskRepository.getTodayTasks(startOfDay)
            val completedTasks = tasks.count { it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED }
            
            // 获取错题数量
            val wrongQuestions = withContext(Dispatchers.IO) {
                app.wrongQuestionRepository.getAllWrongQuestionsSync()
            }
            
            // 获取距离高考天数
            val daysUntilExam = TimeManager.getDaysUntilExam()
            
            // 构建上下文数据
            val contextData = mapOf(
                "energy" to energy,
                "completedTasks" to completedTasks,
                "totalTasks" to tasks.size,
                "wrongCount" to wrongQuestions.size,
                "daysUntilExam" to daysUntilExam
            )
            
            // 调用AI生成励志语（根据时间场景选择）
            val currentTimeScene = TimeManager.getCurrentTimeScene()
            val scene = when (currentTimeScene) {
                com.example.gaokaoaiplanner.data.local.entity.SystemConfig.TimeScene.MORNING -> com.example.gaokaoaiplanner.core.ai.AIScene.MORNING_MOTIVATION
                com.example.gaokaoaiplanner.data.local.entity.SystemConfig.TimeScene.NIGHT -> com.example.gaokaoaiplanner.core.ai.AIScene.NIGHT_MOTIVATION
                else -> com.example.gaokaoaiplanner.core.ai.AIScene.DAY_MOTIVATION
            }
            
            val motivation = AIDispatcher.requestAIGeneration(
                scene = scene,
                contextData = contextData
            )
            
            activity?.runOnUiThread {
                binding.tvMotivationQuote.text = motivation
            }
        } catch (e: Exception) {
            android.util.Log.e("HomeFragment", "AI生成励志语失败，使用fallback: ${e.message}", e)
            // 如果AI调用失败，使用本地fallback
            fallbackMotivation()
        }
    }
    
    /**
     * Fallback：当AI不可用时使用本地生成的励志语
     */
    private suspend fun fallbackMotivation() {
        val energy = energyManager.getCurrentEnergy()
        
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val startOfDay = calendar.timeInMillis
        
        val tasks = app.learningTaskRepository.getTodayTasks(startOfDay)
        val completedTasks = tasks.count { it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED }
        
        val wrongQuestions = withContext(Dispatchers.IO) {
            app.wrongQuestionRepository.getAllWrongQuestionsSync()
        }
        
        val motivation = generateSmartMotivation(energy, completedTasks, tasks.size, wrongQuestions.size)
        
        activity?.runOnUiThread {
            binding.tvMotivationQuote.text = motivation
        }
    }

    /**
     * 根据用户状态生成智能励志语
     */
    private fun generateSmartMotivation(
        energy: Int,
        completedTasks: Int,
        totalTasks: Int,
        wrongCount: Int
    ): String {
        return when {
            // 高能量状态
            energy >= 80 -> {
                when {
                    completedTasks == 0 -> "💪 能量满满！今天是你超越自我的绝佳时机，开始行动吧！"
                    completedTasks < totalTasks / 2 -> "🚀 状态极佳！已完成 $completedTasks/$totalTasks 个任务，继续保持这股势头！"
                    else -> "✨ 太棒了！今日任务完成率 ${if (totalTasks > 0) completedTasks * 100 / totalTasks else 0}%，你就是高考战场上的王者！"
                }
            }
            // 中等能量状态
            energy >= 50 -> {
                when {
                    completedTasks == 0 -> "🌟 新的一天，新的开始。每一步努力都在靠近梦想，加油！"
                    completedTasks < totalTasks / 2 -> "📈 稳扎稳打，已完成 $completedTasks/$totalTasks 个任务。坚持就是胜利！"
                    else -> "🎯 进度良好！完成 ${if (totalTasks > 0) completedTasks * 100 / totalTasks else 0}% 的任务，离目标又近了一步！"
                }
            }
            // 低能量状态
            energy >= 30 -> {
                when {
                    completedTasks == 0 -> "🌱 状态需要调整，没关系。从小事做起，慢慢找回节奏。"
                    completedTasks < totalTasks / 2 -> "💡 虽然有些疲惫，但你已经完成了 $completedTasks 个任务。适当休息后继续前进！"
                    else -> "🌈 在状态不佳的情况下依然完成了这么多任务，你的毅力令人钦佩！"
                }
            }
            // 极低能量状态
            else -> {
                when {
                    wrongCount > 10 -> "⚠️ 错题较多，建议先整理思路。记住：休息是为了更好地出发！"
                    completedTasks == 0 -> "😴 能量较低，不妨先休息一下。调整好状态再战，效率更高！"
                    else -> "🌙 今天辛苦了！已完成 $completedTasks 个任务。好好休息，明天继续加油！"
                }
            }
        }
    }

    /**
     * 加载最弱维度诊断信息
     */
    private suspend fun loadWeakestDimension() {
        try {
            val subject = "物理" // 可改为当前选中科目
            val dimensions = app.abilityDimensionRepository.getDimensionsBySubject(subject)
            if (dimensions.isEmpty()) return
            
            val userDims = app.userDimensionAbilityRepository.getAllDimensionAbilities()
            val dimMap = userDims.associateBy { it.dimensionId }
            
            var minScore = 100
            var weakDim: com.example.gaokaoaiplanner.data.local.entity.AbilityDimension? = null
            
            for (dim in dimensions) {
                val score = dimMap[dim.id]?.abilityScore ?: 50
                if (score < minScore) {
                    minScore = score
                    weakDim = dim
                }
            }
            
            weakDim?.let {
                activity?.runOnUiThread {
                    binding.tvDiagnosis.text = "你的${it.dimensionName}维度较弱（${minScore}分），建议加强${it.description}"
                    binding.cardDiagnosis.visibility = View.VISIBLE
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("HomeFragment", "加载维度诊断失败: ${e.message}", e)
        }
    }
    
    /**
     * 加载知识点掌握情况
     */
    private suspend fun loadKnowledgeStatus() {
        try {
            val allAbilities = withContext(Dispatchers.IO) {
                app.knowledgePointAbilityRepository.getAllAbilitiesSync()
            }
            
            if (allAbilities.isEmpty()) {
                activity?.runOnUiThread {
                    binding.cardKnowledgeStatus.visibility = View.GONE
                }
                return
            }
            
            // 计算已掌握和薄弱知识点数量
            val masteredCount = allAbilities.count { it.abilityScore >= 70 }
            val weakCount = allAbilities.count { it.abilityScore < 60 }
            val totalCount = allAbilities.size
            val masteryRate = if (totalCount > 0) (masteredCount * 100 / totalCount) else 0
            
            // 获取薄弱知识点TOP5
            val weakPoints = allAbilities
                .filter { it.abilityScore < 60 }
                .sortedBy { it.abilityScore }
                .take(5)
            
            activity?.runOnUiThread {
                // 更新掌握情况卡片
                binding.tvMasteredCount.text = masteredCount.toString()
                binding.tvWeakCount.text = weakCount.toString()
                binding.tvMasteryRate.text = "$masteryRate%"
                binding.progressMastery.progress = masteryRate
                
                // 显示卡片
                binding.cardKnowledgeStatus.visibility = View.VISIBLE
                
                // 更新薄弱知识点列表
                updateWeakPointsList(weakPoints)
            }
        } catch (e: Exception) {
            android.util.Log.e("HomeFragment", "加载知识点掌握情况失败: ${e.message}", e)
        }
    }
    
    /**
     * 更新薄弱知识点列表
     */
    private fun updateWeakPointsList(weakPoints: List<com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility>) {
        if (weakPoints.isEmpty()) {
            binding.weakPointsRecycler.visibility = View.GONE
            return
        }
        
        binding.weakPointsRecycler.visibility = View.VISIBLE
        
        // 设置LayoutManager（如果还没有设置）
        if (binding.weakPointsRecycler.layoutManager == null) {
            binding.weakPointsRecycler.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(requireContext())
        }
        
        // 创建并设置Adapter
        val adapter = WeakPointAdapter(weakPoints)
        binding.weakPointsRecycler.adapter = adapter
    }

    /**
     * 检测是否为高考当日
     */
    private fun checkGaokaoDay() {
        val daysUntil = TimeManager.getDaysUntilExam()
        android.util.Log.d("HomeFragment", "距离高考还有 $daysUntil 天")
        
        if (daysUntil == 0L) {
            android.util.Log.d("HomeFragment", "今天是高考日，显示鼓励界面")
            showGaokaoDayUI()
        } else {
            // 确保在非高考日恢复正常的UI
            restoreNormalUI()
        }
    }
    
    /**
     * 恢复正常的UI显示
     * 【修复】只恢复始终显示的卡片，其他卡片由数据加载方法自行控制显隐
     */
    private fun restoreNormalUI() {
        binding.cardCountdown.visibility = View.VISIBLE
        binding.cardEnergy.visibility = View.VISIBLE
        binding.cardMotivation.visibility = View.VISIBLE
        // cardDiagnosis 不在这里强制设为 VISIBLE
        // 因为 loadWeakestDimension() 行815已经设为 VISIBLE，无数据时保持 GONE
        // weakPointsRecycler 不在这里强制设为 VISIBLE
        // 因为 updateWeakPointsList() 行876已经设为 VISIBLE，行872已经设为 GONE
        // todayTasksRecycler 不在这里强制设为 VISIBLE
        // 因为该列表的数据加载在其他地方处理，如果强制设为 VISIBLE 会覆盖空状态
    }

    /**
     * 显示高考当日鼓励界面
     */
    private fun showGaokaoDayUI() {
        binding.cardCountdown.visibility = View.GONE
        binding.cardEnergy.visibility = View.GONE
        binding.cardMotivation.visibility = View.GONE
        binding.cardDiagnosis.visibility = View.GONE
        binding.tvSprintBanner.visibility = View.GONE
        
        // 隐藏任务列表和弱项知识点
        binding.todayTasksRecycler.visibility = View.GONE
        binding.weakPointsRecycler.visibility = View.GONE
        
        // 显示鼓励信息和高考当日入口
        binding.tvMotivationQuote.text = "🎉 高考出征！相信自己，你已全力以赴！\n\n💪 保持平常心，发挥最佳水平\n✨ 每一道题都是你努力的见证\n🌟 加油，未来的大学生！"
        binding.cardMotivation.visibility = View.VISIBLE
        
        // 添加高考当日详情按钮
        binding.cardMotivation.setOnClickListener {
            findNavController().navigate(R.id.gaokaoDayFragment)
        }
    }

    override fun onPause() {
        super.onPause()
        // 移除定时器回调，防止在后台运行时访问已销毁的 binding
        countdownRunnable?.let { handler.removeCallbacks(it) }
        energyRunnable?.let { handler.removeCallbacks(it) }
        countdownCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        energyCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
    }

    override fun onResume() {
        super.onResume()
        // 只有在 binding 有效时才启动定时器
        if (_binding != null) {
            startCountdownTimer()
            startEnergyRefreshTimer()
        }
        checkTimeScene()
        checkGaokaoDay() // 检测是否为高考当日
        
        // 【阶段四集成点1】每日首次打开时增量更新用户画像
        refreshPersonaIfNeeded()
    }

    /**
     * 【阶段四集成点1】每日首次打开时增量更新用户画像
     */
    private fun refreshPersonaIfNeeded() {
        val prefs = requireContext().getSharedPreferences("ai_engine_prefs", android.content.Context.MODE_PRIVATE)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date())
        val lastRefreshDate = prefs.getString("last_persona_refresh_date", "")
        
        if (lastRefreshDate != today && !hasRefreshedPersonaToday) {
            hasRefreshedPersonaToday = true
            prefs.edit().putString("last_persona_refresh_date", today).apply()
            
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    // 检查Fragment是否仍然活跃
                    if (!isAdded || _binding == null) {
                        Log.d("HomeFragment", "Fragment已销毁，跳过用户画像更新")
                        return@launch
                    }
                    
                    Log.d("HomeFragment", "开始增量更新用户画像...")
                    UserPersonaEngine.refreshPersona(forceFullUpdate = false)
                    Log.d("HomeFragment", "用户画像增量更新完成")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    // Fragment被销毁导致的取消，这是正常行为
                    Log.d("HomeFragment", "用户画像更新已取消（Fragment已销毁）")
                } catch (e: Exception) {
                    Log.e("HomeFragment", "用户画像增量更新失败: ${e.message}", e)
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // 【修复】清除 SceneTrigger 回调，防止内存泄漏
        SceneTrigger.setMotivationCallback {}  // 设置为空lambda而不是null
        SceneTrigger.setBriefingCallback {}  // 设置为空lambda而不是null
        
        countdownRunnable?.let { handler.removeCallbacks(it) }
        energyRunnable?.let { handler.removeCallbacks(it) }
        countdownCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        energyCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        countdownRunnable = null
        energyRunnable = null
        countdownCallback = null
        energyCallback = null
        soundPool?.release()
        soundPool = null
        // 清理与当前视图相关的动画资源（不清除全局缓存）
        _binding?.root?.let { AnimationManager.cancelAnimations(it) }
        AnimationPerformanceMonitor.clear()
        _binding = null
    }
}