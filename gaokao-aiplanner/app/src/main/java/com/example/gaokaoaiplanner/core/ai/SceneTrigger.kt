package com.example.gaokaoaiplanner.core.ai

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.calculator.AbilityCalculator
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Calendar

object SceneTrigger : DefaultLifecycleObserver {

    private var lastScene: SystemConfig.TimeScene? = null
    private var lastEnergy: Int = -1
    private var monitoringJob: Job? = null
    // 【修复】使用 Application 级别的 scope，避免内存泄漏
    private val scope get() = GaokaoAIPlannerApp.instance.applicationScope
    private val calculator = AbilityCalculator()

    private var onMotivationUpdate: ((String) -> Unit)? = null
    private var onBriefingUpdate: ((String) -> Unit)? = null

    fun init(context: Context) {
        AIDispatcher.init(context)
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
        startMonitoring()
    }

    fun setMotivationCallback(callback: (String) -> Unit) {
        onMotivationUpdate = callback
    }

    fun setBriefingCallback(callback: (String) -> Unit) {
        onBriefingUpdate = callback
    }

    private fun startMonitoring() {
        monitoringJob = scope.launch {
            while (true) {
                checkTimeSceneChange()
                checkEnergyChange()
                delay(60_000)
            }
        }
    }

    private suspend fun checkTimeSceneChange() {
        val currentScene = TimeManager.getCurrentTimeScene()
        if (lastScene != currentScene) {
            lastScene = currentScene
            val scene = when (currentScene) {
                SystemConfig.TimeScene.MORNING -> AIScene.MORNING_MOTIVATION
                SystemConfig.TimeScene.DAY -> AIScene.DAY_MOTIVATION
                SystemConfig.TimeScene.NIGHT -> AIScene.NIGHT_MOTIVATION
            }
            val contextData = mapOf(
                "timeScene" to currentScene.name,
                "hour" to Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            )
            val message = AIDispatcher.requestAIGeneration(scene, contextData)
            onMotivationUpdate?.invoke(message)
        }
    }

    private suspend fun checkEnergyChange() {
        val repo = GaokaoAIPlannerApp.instance.energyLogRepository
        val latest = repo.getLatestEnergyLog()?.energyValue ?: 50
        if (lastEnergy == -1) {
            lastEnergy = latest
            return
        }

        val crossedLow = lastEnergy >= 30 && latest < 30
        val crossedHigh = lastEnergy <= 70 && latest > 70

        if (crossedLow || crossedHigh) {
            val scene = if (crossedLow) AIScene.LOW_ENERGY_WARNING else AIScene.HIGH_ENERGY_ENCOURAGE
            val contextData = mapOf(
                "currentEnergy" to latest,
                "previousEnergy" to lastEnergy
            )
            val message = AIDispatcher.requestAIGeneration(scene, contextData)
            onMotivationUpdate?.invoke(message)
        }
        lastEnergy = latest
    }

    suspend fun onTaskCompleted(completionRate: Float) {
        val repo = GaokaoAIPlannerApp.instance.learningTaskRepository
        val startOfDay = TimeManager.getStartOfDay()
        val todayTasks = repo.getTodayTasks(startOfDay)
        val completedCount = todayTasks.count { it.completionStatus == com.example.gaokaoaiplanner.data.local.entity.LearningTask.CompletionStatus.COMPLETED }
        val totalCount = todayTasks.size
        if (totalCount > 0 && completedCount == totalCount) {
            generateDailyBriefing()
        }

        val energyHistory = getLastTwoDaysEnergy()
        val efficiencyHistory = getLastTwoDaysEfficiency()
        if (calculator.shouldSuggestRecoveryMode(efficiencyHistory, energyHistory)) {
            val message = AIDispatcher.requestAIGeneration(
                AIScene.RECOVERY_SUGGESTION,
                mapOf("energy" to energyHistory, "efficiency" to efficiencyHistory)
            )
            onBriefingUpdate?.invoke(message)
        }
    }

    suspend fun generateDailyBriefing() {
        val energyRepo = GaokaoAIPlannerApp.instance.energyLogRepository
        val abilityRepo = GaokaoAIPlannerApp.instance.knowledgePointAbilityRepository
        val currentEnergy = energyRepo.getLatestEnergyLog()?.energyValue ?: 50
        val avgAbility = abilityRepo.getAverageAbilityScore() ?: 60f

        val contextData = mapOf(
            "energy" to currentEnergy,
            "avgAbility" to avgAbility,
            "weakPoints" to abilityRepo.getWeakestPoints(3).joinToString { it.knowledgePoint }
        )
        val message = AIDispatcher.requestAIGeneration(AIScene.DAILY_BRIEFING, contextData)
        onBriefingUpdate?.invoke(message)
    }

    private suspend fun getLastTwoDaysEnergy(): List<Int> {
        val repo = GaokaoAIPlannerApp.instance.energyLogRepository
        return repo.getRecentEnergyValues(2)
    }

    private suspend fun getLastTwoDaysEfficiency(): List<Float> {
        val repo = GaokaoAIPlannerApp.instance.learningTaskRepository
        val startOfDay = TimeManager.getStartOfDay()
        return repo.getRecentCompletionRates(2)
    }

    override fun onDestroy(owner: LifecycleOwner) {
        monitoringJob?.cancel()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
    }
}
