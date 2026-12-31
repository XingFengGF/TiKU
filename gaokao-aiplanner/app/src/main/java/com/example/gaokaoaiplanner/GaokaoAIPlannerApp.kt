package com.example.gaokaoaiplanner

import android.app.Application
import com.example.gaokaoaiplanner.core.AppLogger
import com.example.gaokaoaiplanner.data.local.AppDatabase
import com.example.gaokaoaiplanner.data.repository.*
import com.example.gaokaoaiplanner.core.calculator.AbilityCalculator
import com.example.gaokaoaiplanner.core.ai.SceneTrigger
import com.example.gaokaoaiplanner.core.time.TimeUpdateScheduler
import com.example.gaokaoaiplanner.core.data.KnowledgePointInitializer
import com.example.gaokaoaiplanner.core.data.DimensionInitializer
import com.example.gaokaoaiplanner.core.data.KnowledgeGraphInitializer
import com.example.gaokaoaiplanner.core.theme.ThemeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first

class GaokaoAIPlannerApp : Application() {

    // 【修复】Application 级别的 CoroutineScope，用于全局协程管理
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }

    val localModelManager: com.example.gaokaoaiplanner.core.ai.LocalModelManager by lazy {
        com.example.gaokaoaiplanner.core.ai.LocalModelManager.getInstance()
    }

    val knowledgePointAbilityRepository: KnowledgePointAbilityRepository by lazy {
        KnowledgePointAbilityRepository(database.knowledgePointAbilityDao())
    }

    val learningTaskRepository: LearningTaskRepository by lazy {
        LearningTaskRepository(database.learningTaskDao())
    }

    val wrongQuestionRepository: WrongQuestionRepository by lazy {
        WrongQuestionRepository(database.wrongQuestionDao())
    }

    val examRecordRepository: ExamRecordRepository by lazy {
        ExamRecordRepository(database.examRecordDao())
    }

    val systemConfigRepository: SystemConfigRepository by lazy {
        SystemConfigRepository(database.systemConfigDao())
    }

    val energyLogRepository: EnergyLogRepository by lazy {
        EnergyLogRepository(database.energyLogDao())
    }

    val abilityCalculator: AbilityCalculator by lazy {
        AbilityCalculator()
    }

    val abilityDimensionRepository: AbilityDimensionRepository by lazy {
        AbilityDimensionRepository(database.abilityDimensionDao())
    }

    val userDimensionAbilityRepository: UserDimensionAbilityRepository by lazy {
        UserDimensionAbilityRepository(database.userDimensionAbilityDao())
    }

    val mockExamRecordRepository: MockExamRecordRepository by lazy {
        MockExamRecordRepository(database.mockExamRecordDao())
    }

    val userPersonaSnapshotRepository: UserPersonaSnapshotRepository by lazy {
        UserPersonaSnapshotRepository(database.userPersonaSnapshotDao())
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        
        // 初始化日志系统（根据 BuildConfig.DEBUG 自动判断）
        val isDebug = applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0
        AppLogger.init(isDebug)
        
        // 初始化主题模式（关键，立即执行）
        ThemeManager(this).applyTheme()
        
        // 延迟初始化非关键服务
        applicationScope.launch {
            // 1. 启动时间更新调度器
            TimeUpdateScheduler.start(this@GaokaoAIPlannerApp)
            
            // 2. 初始化场景触发器（必须在主线程）
            withContext(Dispatchers.Main) {
                SceneTrigger.init(this@GaokaoAIPlannerApp)
            }
            
            // 3. 初始化本地模型管理器
            localModelManager.initialize()
            
            // 4. 初始化Token预算管理器
            com.example.gaokaoaiplanner.core.ai.TokenBudgetManager.init(this@GaokaoAIPlannerApp)
            
            // 5. 模型预热
            warmupLocalModel()
        }
        
        // 5. 内存监控
        setupMemoryMonitoring()
        
        // 延迟初始化数据相关任务（这些任务可以在应用启动后后台执行）
        applicationScope.launch {
            // 等待1秒，确保应用界面已经显示
            kotlinx.coroutines.delay(1000)
            
            // 【修复】为每个初始化步骤添加独立的 try-catch，防止一个失败影响其他
            try { 
                DimensionInitializer.initializeIfNeeded(
                    this@GaokaoAIPlannerApp,
                    abilityDimensionRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "维度初始化失败", e) 
            }
            
            try { 
                KnowledgePointInitializer.initializeIfNeeded(
                    this@GaokaoAIPlannerApp,
                    knowledgePointAbilityRepository,
                    abilityDimensionRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "知识点初始化失败", e) 
            }
            
            try { 
                com.example.gaokaoaiplanner.core.data.ExamWeightInitializer.initializeIfNeeded(
                    this@GaokaoAIPlannerApp,
                    knowledgePointAbilityRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "考纲权重初始化失败", e) 
            }
            
            try { 
                com.example.gaokaoaiplanner.core.data.ExamFrequencyManager.loadPhysicsExamFrequency(
                    this@GaokaoAIPlannerApp,
                    knowledgePointAbilityRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "物理考频加载失败", e) 
            }
            
            try { 
                com.example.gaokaoaiplanner.core.data.ExamFrequencyManager.loadMathExamFrequency(
                    this@GaokaoAIPlannerApp,
                    knowledgePointAbilityRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "数学考频加载失败", e) 
            }
            
            try { 
                com.example.gaokaoaiplanner.core.data.ExamFrequencyManager.loadChemistryExamFrequency(
                    this@GaokaoAIPlannerApp,
                    knowledgePointAbilityRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "化学考频加载失败", e) 
            }
            
            try { 
                com.example.gaokaoaiplanner.core.data.ExamFrequencyManager.loadBiologyExamFrequency(
                    this@GaokaoAIPlannerApp,
                    knowledgePointAbilityRepository
                )
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "生物考频加载失败", e) 
            }
            
            try { 
                val knowledgePoints = knowledgePointAbilityRepository.getAllAbilitiesSync()
                KnowledgeGraphInitializer.initialize(knowledgePoints)
            } catch (e: Exception) { 
                android.util.Log.e("GaokaoAIPlannerApp", "知识图谱初始化失败", e) 
            }
            
            // 6. 用户画像初始化（首次启动时生成基础画像）
            try {
                val existingPersona = userPersonaSnapshotRepository.getLatestSnapshotSync()
                if (existingPersona == null) {
                    // 等待5秒，让数据初始化完成
                    kotlinx.coroutines.delay(5000)
                    // 尝试生成用户画像（如果数据不足会跳过）
                    com.example.gaokaoaiplanner.core.ai.UserPersonaEngine.refreshPersona(forceFullUpdate = false)
                }
            } catch (e: Exception) {
                android.util.Log.e("GaokaoAIPlannerApp", "用户画像初始化失败", e)
            }
        }
    }

    companion object {
        lateinit var instance: GaokaoAIPlannerApp
            private set
    }
    
    /**
     * 模型预热
     */
    private suspend fun warmupLocalModel() {
        try {
            val config = systemConfigRepository.getSystemConfigSync()
            if (config?.localModelEnabled == true) {
                val enabledModels: List<com.example.gaokaoaiplanner.data.local.entity.LocalModel> = localModelManager.getEnabledModels().first()
                val downloadedEnabledModels = enabledModels.filter { model -> model.isDownloaded }
                
                if (downloadedEnabledModels.isNotEmpty()) {
                    // 预热第一个模型
                    val modelToWarmup = downloadedEnabledModels.first()
                    // 执行一个简单的推理来预热模型
                    localModelManager.runInference(
                        modelId = modelToWarmup.id,
                        prompt = "你好",
                        maxTokens = 10,
                        temperature = 0.7f
                    )
                    android.util.Log.d("GaokaoAIPlannerApp", "Local model warmed up: ${modelToWarmup.displayName}")
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("GaokaoAIPlannerApp", "Model warmup failed: ${e.message}")
        }
    }
    
    /**
     * 设置内存监控
     */
    private fun setupMemoryMonitoring() {
        // 注册内存状态回调
        registerComponentCallbacks(object : android.content.ComponentCallbacks2 {
            override fun onLowMemory() {
                // 内存不足时，释放模型
                try {
                    localModelManager.close()
                    android.util.Log.d("GaokaoAIPlannerApp", "Memory low, model released")
                } catch (e: Exception) {
                    // 忽略异常
                }
            }
            
            override fun onTrimMemory(level: Int) {
                when (level) {
                    android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW,
                    android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                        // 运行时内存不足，释放模型
                        try {
                            localModelManager.close()
                            android.util.Log.d("GaokaoAIPlannerApp", "Memory trimmed, model released")
                        } catch (e: Exception) {
                            // 忽略异常
                        }
                    }
                }
            }
            
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
                // 配置变化时不做处理
            }
        })
    }
    
    override fun onTerminate() {
        super.onTerminate()
        // 【修复】取消所有协程
        applicationScope.cancel()
        // 关闭本地模型管理器，释放资源
        runCatching { localModelManager.close() }
    }
    
    /**
     * 更新 Widget 数据
     */
    fun updateWidgetData() {
        applicationScope.launch {
            try {
                val prefs = getSharedPreferences("widget_data", MODE_PRIVATE)
                
                // 获取今日任务数
                val startOfDay = com.example.gaokaoaiplanner.core.time.TimeManager.getStartOfDay()
                val todayTasks = learningTaskRepository.getTodayTasks(startOfDay)
                val completedTasks = todayTasks.count { 
                    it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED 
                }
                
                // 获取能量值
                val energyValue = com.example.gaokaoaiplanner.core.energy.EnergyManager.getCurrentEnergy()
                
                // 获取高考日期
                val config = systemConfigRepository.getSystemConfigSync()
                val gaokaoDate = if (config?.gaokaoDate != null && config.gaokaoDate > 0) {
                    // 将时间戳转换为 yyyy-MM-dd 格式
                    val calendar = java.util.Calendar.getInstance()
                    calendar.timeInMillis = config.gaokaoDate
                    String.format("%04d-%02d-%02d", 
                        calendar.get(java.util.Calendar.YEAR),
                        calendar.get(java.util.Calendar.MONTH) + 1,
                        calendar.get(java.util.Calendar.DAY_OF_MONTH))
                } else {
                    // 默认使用当年6月7日
                    val calendar = java.util.Calendar.getInstance()
                    val year = calendar.get(java.util.Calendar.YEAR)
                    "$year-06-07"
                }
                
                // 保存到 SharedPreferences
                prefs.edit()
                    .putInt("today_tasks", completedTasks)
                    .putInt("energy_value", energyValue)
                    .putString("gaokao_date", gaokaoDate)
                    .apply()
                
                // 触发 Widget 更新
                com.example.gaokaoaiplanner.widget.ExamWidgetProvider.updateAllWidgets(this@GaokaoAIPlannerApp)
            } catch (e: Exception) {
                android.util.Log.e("GaokaoAIPlannerApp", "更新 Widget 数据失败", e)
            }
        }
    }
}
