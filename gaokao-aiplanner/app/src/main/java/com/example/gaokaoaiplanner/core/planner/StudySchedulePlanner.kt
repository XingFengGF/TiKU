package com.example.gaokaoaiplanner.core.planner

import com.example.gaokaoaiplanner.GaokaoAIPlannerApp
import com.example.gaokaoaiplanner.core.time.TimeManager
import com.example.gaokaoaiplanner.data.local.entity.KnowledgePointAbility
import com.example.gaokaoaiplanner.data.local.entity.SystemConfig
import java.text.SimpleDateFormat
import java.util.*
import com.example.gaokaoaiplanner.core.planner.RLPathPlanner

/**
 * 个性化作息规划引擎
 * 
 * 基于以下因素生成每日学习计划：
 * 1. 时间场景（清晨/日间/深夜）
 * 2. 当前能量值
 * 3. 学科能力分（薄弱点优先）
 * 4. 知识点考频权重
 * 5. 遗忘曲线（需要复习的知识点）
 */
object StudySchedulePlanner {
    // 添加RLPathPlanner实例
    private val rlPathPlanner = RLPathPlanner()
    
    data class StudySession(
        val startTime: String,          // 开始时间 "HH:mm"
        val endTime: String,            // 结束时间 "HH:mm"
        val subject: String,            // 学科
        val knowledgePoint: String,     // 知识点
        val sessionType: SessionType,   // 学习类型
        val priority: Priority,         // 优先级
        val estimatedDuration: Int,     // 预计时长（分钟）
        val reason: String              // 推荐理由
    )
    
    enum class SessionType {
        NEW_LEARNING,      // 新知识学习
        REVIEW,            // 复习巩固
        PRACTICE,          // 专项练习
        TEST,              // 模拟测试
        REST               // 休息
    }
    
    enum class Priority {
        URGENT,    // 紧急（薄弱点+高频考点）
        HIGH,      // 高优先级
        MEDIUM,    // 中等
        LOW        // 低优先级
    }
    
    data class DailySchedule(
        val date: String,
        val sessions: List<StudySession>,
        val totalStudyTime: Int,  // 总学习时长（分钟）
        val energyForecast: List<EnergyForecast>  // 能量预测
    )
    
    data class EnergyForecast(
        val timeSlot: String,
        val predictedEnergy: Int,
        val recommendedActivity: String
    )
    
    /**
     * 生成今日学习计划
     */
    suspend fun generateTodaySchedule(): DailySchedule {
        val app = GaokaoAIPlannerApp.instance
        
        // 获取所有能力数据
        val allAbilities = app.knowledgePointAbilityRepository.getAllAbilitiesSync()
        val config = app.systemConfigRepository.getSystemConfigSync()
        
        if (allAbilities.isEmpty()) {
            return createEmptySchedule()
        }
        
        // 生成RL学习路径（如果设置了目标分数）
        if (config?.targetGaokaoScore ?: 0 > 0) {
            val daysRemaining = calculateDaysRemaining()
            val learningPath = generateTargetDrivenPath(allAbilities, config!!.targetGaokaoScore.toFloat(), daysRemaining)
            // 可以使用学习路径优化时间安排
        }
        
        // 获取当前能量值
        val latestEnergyLog = app.energyLogRepository.getLatestEnergyLog()
        val currentEnergy = latestEnergyLog?.energyValue ?: 50  // 默认50
        
        // 识别薄弱知识点
        val weakPoints = identifyWeakPoints(allAbilities)
        
        // 识别需要复习的知识点（基于遗忘曲线）
        val reviewPoints = identifyReviewPoints(allAbilities)
        
        // 生成时间段安排
        val sessions = generateTimeSlots(weakPoints, reviewPoints, currentEnergy)
        
        // 计算总学习时长
        val totalStudyTime = sessions.filter { it.sessionType != SessionType.REST }
            .sumOf { it.estimatedDuration }
        
        // 生成能量预测
        val energyForecast = forecastEnergy(currentEnergy, sessions)
        
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
        
        return DailySchedule(
            date = today,
            sessions = sessions,
            totalStudyTime = totalStudyTime,
            energyForecast = energyForecast
        )
    }
    
    /**
     * 识别薄弱知识点（能力分<60且考频>=3，同时考虑考纲分值权重）
     */
    private fun identifyWeakPoints(abilities: List<KnowledgePointAbility>): List<KnowledgePointAbility> {
        return abilities
            .filter { it.abilityScore < 60 && it.examFrequency >= 3 }
            .sortedBy { 
                // 综合考虑能力分（越低越优先）和考纲分值权重（越高越优先）
                it.abilityScore - it.examScoreWeight * 2
            }
            .take(5)  // 最多5个
    }
    
    /**
     * 识别需要复习的知识点（距离上次复习超过3天）
     */
    private fun identifyReviewPoints(abilities: List<KnowledgePointAbility>): List<KnowledgePointAbility> {
        val now = System.currentTimeMillis()
        val threeDaysInMillis = 3 * 24 * 60 * 60 * 1000L
        
        return abilities
            .filter { now - it.lastReviewTime > threeDaysInMillis }
            .sortedByDescending { it.memoryStrength }  // 记忆强度低的优先
            .take(5)
    }
    
    /**
     * 生成时间段安排
     */
    private fun generateTimeSlots(
        weakPoints: List<KnowledgePointAbility>,
        reviewPoints: List<KnowledgePointAbility>,
        currentEnergy: Int
    ): List<StudySession> {
        val sessions = mutableListOf<StudySession>()
        
        // 根据当前能量值调整学习计划
        val energyLevel = when {
            currentEnergy >= 80 -> EnergyLevel.HIGH
            currentEnergy >= 50 -> EnergyLevel.MEDIUM
            else -> EnergyLevel.LOW
        }
        
        // 清晨时段（6:30-8:00）- 适合记忆类科目
        sessions.addAll(generateMorningSessions(reviewPoints, energyLevel))
        
        // 上午时段（9:00-11:30）- 高效学习期
        sessions.addAll(generateMorningPeakSessions(weakPoints, energyLevel))
        
        // 下午时段（14:00-17:00）- 理综/文综训练
        sessions.addAll(generateAfternoonSessions(weakPoints, energyLevel))
        
        // 晚间时段（19:00-21:30）- 复习巩固
        sessions.addAll(generateEveningSessions(reviewPoints, weakPoints, energyLevel))
        
        // 睡前时段（22:00-22:30）- 轻松复习
        sessions.add(generateBedtimeSession(reviewPoints, energyLevel))
        
        return sessions.sortedBy { it.startTime }
    }
    
    /**
     * 能量水平枚举
     */
    private enum class EnergyLevel {
        HIGH,    // 高能量（80-100）
        MEDIUM,  // 中等能量（50-79）
        LOW      // 低能量（0-49）
    }
    
    /**
     * 清晨时段（6:30-8:00）- 英语听力/语文背诵
     */
    private fun generateMorningSessions(
        reviewPoints: List<KnowledgePointAbility>,
        energyLevel: EnergyLevel
    ): List<StudySession> {
        val sessions = mutableListOf<StudySession>()
        
        // 6:30-7:00 英语单词/听力
        val englishReview = reviewPoints.find { it.subject == "英语" }
        if (englishReview != null) {
            sessions.add(
                StudySession(
                    startTime = "06:30",
                    endTime = "07:00",
                    subject = "英语",
                    knowledgePoint = englishReview.knowledgePoint,
                    sessionType = SessionType.REVIEW,
                    priority = when (energyLevel) {
                        EnergyLevel.HIGH -> Priority.HIGH
                        else -> Priority.MEDIUM
                    },
                    estimatedDuration = 30,
                    reason = "🌅 清晨记忆力最佳，适合英语背诵"
                )
            )
        } else {
            sessions.add(
                StudySession(
                    startTime = "06:30",
                    endTime = "07:00",
                    subject = "英语",
                    knowledgePoint = "单词记忆",
                    sessionType = SessionType.REVIEW,
                    priority = Priority.MEDIUM,
                    estimatedDuration = 30,
                    reason = "🌅 清晨黄金记忆时段"
                )
            )
        }
        
        // 7:10-7:40 语文古诗文
        sessions.add(
            StudySession(
                startTime = "07:10",
                endTime = "07:40",
                subject = "语文",
                knowledgePoint = "古诗文背诵",
                sessionType = SessionType.REVIEW,
                priority = Priority.MEDIUM,
                estimatedDuration = 30,
                reason = "📖 晨读提升语感"
            )
        )
        
        return sessions
    }
    
    /**
     * 上午高效期（9:00-11:30）- 数学/物理重难点
     */
    private fun generateMorningPeakSessions(
        weakPoints: List<KnowledgePointAbility>,
        energyLevel: EnergyLevel
    ): List<StudySession> {
        val sessions = mutableListOf<StudySession>()
        
        // 根据能量水平调整学习内容
        when (energyLevel) {
            EnergyLevel.HIGH -> {
                // 高能量：攻克最薄弱学科
                val weakestSubject = weakPoints.firstOrNull()
                if (weakestSubject != null) {
                    sessions.add(
                        StudySession(
                            startTime = "09:00",
                            endTime = "10:30",
                            subject = weakestSubject.subject,
                            knowledgePoint = weakestSubject.knowledgePoint,
                            sessionType = SessionType.NEW_LEARNING,
                            priority = Priority.URGENT,
                            estimatedDuration = 90,
                            reason = "⚡ 上午精力充沛，攻克薄弱环节"
                        )
                    )
                }
                
                // 第二薄弱点
                if (weakPoints.size > 1) {
                    val secondWeakest = weakPoints[1]
                    sessions.add(
                        StudySession(
                            startTime = "10:45",
                            endTime = "11:30",
                            subject = secondWeakest.subject,
                            knowledgePoint = secondWeakest.knowledgePoint,
                            sessionType = SessionType.PRACTICE,
                            priority = Priority.HIGH,
                            estimatedDuration = 45,
                            reason = "💪 趁热打铁，强化训练"
                        )
                    )
                }
            }
            EnergyLevel.MEDIUM -> {
                // 中等能量：专注一个薄弱点
                val weakestSubject = weakPoints.firstOrNull()
                if (weakestSubject != null) {
                    sessions.add(
                        StudySession(
                            startTime = "09:00",
                            endTime = "10:15",
                            subject = weakestSubject.subject,
                            knowledgePoint = weakestSubject.knowledgePoint,
                            sessionType = SessionType.NEW_LEARNING,
                            priority = Priority.HIGH,
                            estimatedDuration = 75,
                            reason = "💡 集中精力攻克一个重点难点"
                        )
                    )
                    
                    // 中间休息
                    sessions.add(
                        StudySession(
                            startTime = "10:15",
                            endTime = "10:30",
                            subject = "休息",
                            knowledgePoint = "短暂休息",
                            sessionType = SessionType.REST,
                            priority = Priority.LOW,
                            estimatedDuration = 15,
                            reason = "☕ 短暂休息，恢复精力"
                        )
                    )
                    
                    // 第二部分学习
                    if (weakPoints.size > 1) {
                        val secondWeakest = weakPoints[1]
                        sessions.add(
                            StudySession(
                                startTime = "10:30",
                                endTime = "11:30",
                                subject = secondWeakest.subject,
                                knowledgePoint = secondWeakest.knowledgePoint,
                                sessionType = SessionType.PRACTICE,
                                priority = Priority.MEDIUM,
                                estimatedDuration = 60,
                                reason = "📝 巩固训练，强化理解"
                            )
                        )
                    }
                }
            }
            EnergyLevel.LOW -> {
                // 低能量：减轻学习负担，注重基础
                val weakestSubject = weakPoints.firstOrNull()
                if (weakestSubject != null) {
                    sessions.add(
                        StudySession(
                            startTime = "09:00",
                            endTime = "10:00",
                            subject = weakestSubject.subject,
                            knowledgePoint = weakestSubject.knowledgePoint,
                            sessionType = SessionType.REVIEW,
                            priority = Priority.MEDIUM,
                            estimatedDuration = 60,
                            reason = "🌱 低能量状态，从基础复习开始"
                        )
                    )
                    
                    // 休息
                    sessions.add(
                        StudySession(
                            startTime = "10:00",
                            endTime = "10:20",
                            subject = "休息",
                            knowledgePoint = "休息",
                            sessionType = SessionType.REST,
                            priority = Priority.LOW,
                            estimatedDuration = 20,
                            reason = "😴 充分休息，恢复能量"
                        )
                    )
                    
                    // 轻量学习
                    sessions.add(
                        StudySession(
                            startTime = "10:20",
                            endTime = "11:00",
                            subject = "语文",
                            knowledgePoint = "阅读理解",
                            sessionType = SessionType.PRACTICE,
                            priority = Priority.LOW,
                            estimatedDuration = 40,
                            reason = "📚 轻量学习，保持状态"
                        )
                    )
                }
            }
        }
        
        return sessions
    }
    
    /**
     * 下午时段（14:00-17:00）- 综合科目训练
     */
    private fun generateAfternoonSessions(
        weakPoints: List<KnowledgePointAbility>,
        energyLevel: EnergyLevel
    ): List<StudySession> {
        val sessions = mutableListOf<StudySession>()
        
        when (energyLevel) {
            EnergyLevel.HIGH -> {
                // 高能量：理综/文综专项训练
                val scienceSubjects = listOf("物理", "化学", "生物")
                val artsSubjects = listOf("政治", "历史", "地理")
                
                val afternoonWeakPoint = weakPoints.find { 
                    it.subject in scienceSubjects || it.subject in artsSubjects 
                }
                
                if (afternoonWeakPoint != null) {
                    sessions.add(
                        StudySession(
                            startTime = "14:00",
                            endTime = "15:30",
                            subject = afternoonWeakPoint.subject,
                            knowledgePoint = afternoonWeakPoint.knowledgePoint,
                            sessionType = SessionType.PRACTICE,
                            priority = Priority.HIGH,
                            estimatedDuration = 90,
                            reason = "🧪 下午适合实验题/案例分析训练"
                        )
                    )
                }
                
                // 模拟考试
                sessions.add(
                    StudySession(
                        startTime = "15:45",
                        endTime = "17:00",
                        subject = "综合",
                        knowledgePoint = "模拟测试",
                        sessionType = SessionType.TEST,
                        priority = Priority.MEDIUM,
                        estimatedDuration = 75,
                        reason = "📝 限时训练，提升应试能力"
                    )
                )
            }
            EnergyLevel.MEDIUM -> {
                // 中等能量：适度训练
                val scienceSubjects = listOf("物理", "化学", "生物")
                val artsSubjects = listOf("政治", "历史", "地理")
                
                val afternoonWeakPoint = weakPoints.find { 
                    it.subject in scienceSubjects || it.subject in artsSubjects 
                }
                
                if (afternoonWeakPoint != null) {
                    sessions.add(
                        StudySession(
                            startTime = "14:00",
                            endTime = "15:15",
                            subject = afternoonWeakPoint.subject,
                            knowledgePoint = afternoonWeakPoint.knowledgePoint,
                            sessionType = SessionType.PRACTICE,
                            priority = Priority.MEDIUM,
                            estimatedDuration = 75,
                            reason = "🧪 针对性训练，巩固知识点"
                        )
                    )
                }
                
                // 休息
                sessions.add(
                    StudySession(
                        startTime = "15:15",
                        endTime = "15:30",
                        subject = "休息",
                        knowledgePoint = "休息",
                        sessionType = SessionType.REST,
                        priority = Priority.LOW,
                        estimatedDuration = 15,
                        reason = "☕ 短暂休息，恢复精力"
                    )
                )
                
                // 轻量测试
                sessions.add(
                    StudySession(
                        startTime = "15:30",
                        endTime = "16:30",
                        subject = "综合",
                        knowledgePoint = "小型测试",
                        sessionType = SessionType.TEST,
                        priority = Priority.LOW,
                        estimatedDuration = 60,
                        reason = "📝 轻量测试，检验学习成果"
                    )
                )
            }
            EnergyLevel.LOW -> {
                // 低能量：减轻负担
                sessions.add(
                    StudySession(
                        startTime = "14:00",
                        endTime = "14:45",
                        subject = "英语",
                        knowledgePoint = "听力练习",
                        sessionType = SessionType.REVIEW,
                        priority = Priority.LOW,
                        estimatedDuration = 45,
                        reason = "🎧 听力练习，轻松学习"
                    )
                )
                
                // 休息
                sessions.add(
                    StudySession(
                        startTime = "14:45",
                        endTime = "15:15",
                        subject = "休息",
                        knowledgePoint = "休息",
                        sessionType = SessionType.REST,
                        priority = Priority.LOW,
                        estimatedDuration = 30,
                        reason = "😴 充分休息，恢复能量"
                    )
                )
                
                // 阅读
                sessions.add(
                    StudySession(
                        startTime = "15:15",
                        endTime = "16:00",
                        subject = "语文",
                        knowledgePoint = "阅读理解",
                        sessionType = SessionType.PRACTICE,
                        priority = Priority.LOW,
                        estimatedDuration = 45,
                        reason = "📚 阅读练习，保持状态"
                    )
                )
            }
        }
        
        return sessions
    }
    
    /**
     * 晚间时段（19:00-21:30）- 复习巩固
     */
    private fun generateEveningSessions(
        reviewPoints: List<KnowledgePointAbility>,
        weakPoints: List<KnowledgePointAbility>,
        energyLevel: EnergyLevel
    ): List<StudySession> {
        val sessions = mutableListOf<StudySession>()
        
        when (energyLevel) {
            EnergyLevel.HIGH -> {
                // 高能量：错题整理 + 薄弱点专项
                sessions.add(
                    StudySession(
                        startTime = "19:00",
                        endTime = "20:00",
                        subject = "全科",
                        knowledgePoint = "错题回顾",
                        sessionType = SessionType.REVIEW,
                        priority = Priority.HIGH,
                        estimatedDuration = 60,
                        reason = "📚 晚间复盘，查漏补缺"
                    )
                )
                
                // 薄弱点专项
                val eveningWeakPoint = weakPoints.drop(2).firstOrNull()
                if (eveningWeakPoint != null) {
                    sessions.add(
                        StudySession(
                            startTime = "20:15",
                            endTime = "21:15",
                            subject = eveningWeakPoint.subject,
                            knowledgePoint = eveningWeakPoint.knowledgePoint,
                            sessionType = SessionType.PRACTICE,
                            priority = Priority.MEDIUM,
                            estimatedDuration = 60,
                            reason = "🎯 针对性强化训练"
                        )
                    )
                }
            }
            EnergyLevel.MEDIUM -> {
                // 中等能量：错题整理 + 轻量学习
                sessions.add(
                    StudySession(
                        startTime = "19:00",
                        endTime = "19:45",
                        subject = "全科",
                        knowledgePoint = "错题回顾",
                        sessionType = SessionType.REVIEW,
                        priority = Priority.MEDIUM,
                        estimatedDuration = 45,
                        reason = "📚 晚间复盘，查漏补缺"
                    )
                )
                
                // 休息
                sessions.add(
                    StudySession(
                        startTime = "19:45",
                        endTime = "20:00",
                        subject = "休息",
                        knowledgePoint = "休息",
                        sessionType = SessionType.REST,
                        priority = Priority.LOW,
                        estimatedDuration = 15,
                        reason = "☕ 短暂休息，恢复精力"
                    )
                )
                
                // 轻量学习
                val reviewPoint = reviewPoints.firstOrNull()
                if (reviewPoint != null) {
                    sessions.add(
                        StudySession(
                            startTime = "20:00",
                            endTime = "20:45",
                            subject = reviewPoint.subject,
                            knowledgePoint = reviewPoint.knowledgePoint,
                            sessionType = SessionType.REVIEW,
                            priority = Priority.LOW,
                            estimatedDuration = 45,
                            reason = "🔄 复习巩固，强化记忆"
                        )
                    )
                }
            }
            EnergyLevel.LOW -> {
                // 低能量：轻松复习
                sessions.add(
                    StudySession(
                        startTime = "19:00",
                        endTime = "19:30",
                        subject = "全科",
                        knowledgePoint = "错题快速回顾",
                        sessionType = SessionType.REVIEW,
                        priority = Priority.LOW,
                        estimatedDuration = 30,
                        reason = "📋 快速回顾错题，加深印象"
                    )
                )
                
                // 休息
                sessions.add(
                    StudySession(
                        startTime = "19:30",
                        endTime = "19:50",
                        subject = "休息",
                        knowledgePoint = "休息",
                        sessionType = SessionType.REST,
                        priority = Priority.LOW,
                        estimatedDuration = 20,
                        reason = "😴 充分休息，恢复能量"
                    )
                )
                
                // 轻松阅读
                sessions.add(
                    StudySession(
                        startTime = "19:50",
                        endTime = "20:30",
                        subject = "语文",
                        knowledgePoint = "作文素材积累",
                        sessionType = SessionType.REVIEW,
                        priority = Priority.LOW,
                        estimatedDuration = 40,
                        reason = "📖 轻松阅读，积累素材"
                    )
                )
            }
        }
        
        return sessions
    }
    
    /**
     * 睡前时段（22:00-22:30）- 轻松复习
     */
    private fun generateBedtimeSession(
        reviewPoints: List<KnowledgePointAbility>,
        energyLevel: EnergyLevel
    ): StudySession {
        val bedtimeSubject = reviewPoints.lastOrNull()?.subject ?: "英语"
        
        return when (energyLevel) {
            EnergyLevel.HIGH -> {
                StudySession(
                    startTime = "22:00",
                    endTime = "22:30",
                    subject = bedtimeSubject,
                    knowledgePoint = "快速浏览",
                    sessionType = SessionType.REVIEW,
                    priority = Priority.LOW,
                    estimatedDuration = 30,
                    reason = "😴 睡前记忆巩固，利用睡眠效应"
                )
            }
            EnergyLevel.MEDIUM -> {
                StudySession(
                    startTime = "22:00",
                    endTime = "22:25",
                    subject = bedtimeSubject,
                    knowledgePoint = "快速浏览",
                    sessionType = SessionType.REVIEW,
                    priority = Priority.LOW,
                    estimatedDuration = 25,
                    reason = "🌙 睡前轻松复习，巩固记忆"
                )
            }
            EnergyLevel.LOW -> {
                StudySession(
                    startTime = "22:00",
                    endTime = "22:20",
                    subject = "休息",
                    knowledgePoint = "准备睡觉",
                    sessionType = SessionType.REST,
                    priority = Priority.LOW,
                    estimatedDuration = 20,
                    reason = "😴 低能量状态，早点休息恢复"
                )
            }
        }
    }
    
    /**
     * 预测能量变化
     */
    private fun forecastEnergy(
        initialEnergy: Int,
        sessions: List<StudySession>
    ): List<EnergyForecast> {
        val forecasts = mutableListOf<EnergyForecast>()
        var currentEnergy = initialEnergy.toFloat()
        
        val timeSlots = listOf("06:30", "09:00", "14:00", "19:00", "22:00")
        
        timeSlots.forEach { time ->
            // 简单模拟能量消耗
            currentEnergy -= 5f
            currentEnergy = currentEnergy.coerceIn(0f, 100f)
            
            val activity = when {
                currentEnergy > 70 -> "高效学习"
                currentEnergy > 40 -> "正常学习"
                currentEnergy > 20 -> "轻度复习"
                else -> "建议休息"
            }
            
            forecasts.add(
                EnergyForecast(
                    timeSlot = time,
                    predictedEnergy = currentEnergy.toInt(),
                    recommendedActivity = activity
                )
            )
        }
        
        return forecasts
    }
    
    /**
     * 生成目标驱动的学习路径
     */
    fun generateTargetDrivenPath(
        abilities: List<KnowledgePointAbility>,
        targetScore: Float,
        daysRemaining: Int
    ): List<RLPathPlanner.LearningPathItem> {
        return rlPathPlanner.generateLearningPath(abilities, targetScore, daysRemaining)
    }
    
    /**
     * 计算剩余天数
     */
    private suspend fun calculateDaysRemaining(): Int {
        val app = GaokaoAIPlannerApp.instance
        val config = app.systemConfigRepository.getSystemConfigSync()
        val examDateMillis = config?.gaokaoDate ?: return 30
        val now = System.currentTimeMillis()
        val days = (examDateMillis - now) / (1000 * 60 * 60 * 24)
        return maxOf(1, days.toInt())
    }
    
    /**
     * 创建空计划
     */
    private fun createEmptySchedule(): DailySchedule {
        return DailySchedule(
            date = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date()),
            sessions = emptyList(),
            totalStudyTime = 0,
            energyForecast = emptyList()
        )
    }
}
