# 高考AI学习计划师 - 深度AI整合优化执行计划

> **版本**: v1.0 | **创建日期**: 2026-05-01  
> **目标**: 通过新增模块深度整合AI能力，实现「越用越懂用户，精准快速提分」  
> **核心原则**: 零侵入现有代码，不修改服务器连接/API调用逻辑

---

## 📋 执行概览

| 阶段 | 工作内容 | 预计工作量 | 优先级 | 依赖关系 |
|------|---------|-----------|--------|---------|
| **阶段一** | 数据库与基础架构准备 | 2-3小时 | P0 (最高) | 无 |
| **阶段二** | 核心AI引擎开发 | 8-10小时 | P0 | 阶段一完成 |
| **阶段三** | Repository与DAO补充 | 1-2小时 | P0 | 阶段一完成 |
| **阶段四** | 集成与触发点配置 | 3-4小时 | P1 | 阶段二、三完成 |
| **阶段五** | Token预算管理 | 1小时 | P2 | 阶段二完成 |
| **阶段六** | 测试与验证 | 2-3小时 | P1 | 阶段四完成 |

---

## 🎯 阶段一：数据库与基础架构准备（P0）

### 任务1.1：创建UserPersonaSnapshot实体
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/local/entity/UserPersonaSnapshot.kt`

**工作内容**:
- [ ] 创建Room实体类，包含所有字段（学习风格、学科能力、错误模式等）
- [ ] 添加索引和约束
- [ ] 编写数据类伴生对象（MAX_SNAPSHOTS常量）

**验收标准**:
- 编译通过
- Room能正确识别@Entity注解
- 所有字段类型正确（String/Int/Float/Long）

**参考文档**: 优化手册第2.2节（第96-153行）

---

### 任务1.2：创建UserPersonaSnapshotDao
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/local/dao/UserPersonaSnapshotDao.kt`

**工作内容**:
- [ ] 定义@Dao接口
- [ ] 实现insert方法（返回Long）
- [ ] 实现update方法
- [ ] 实现getLatestSnapshot（suspend函数）
- [ ] 实现observeLatestSnapshot（Flow）
- [ ] 实现getRecentSnapshots（支持limit参数）
- [ ] 实现trimOldSnapshots（清理旧快照）
- [ ] 实现getCount

**验收标准**:
- 所有SQL查询语法正确
- Flow观察者能正常工作
- trimOldSnapshots能正确保留最新的N条记录

**参考文档**: 优化手册第2.3节（第155-189行）

---

### 任务1.3：更新AppDatabase
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/local/AppDatabase.kt`

**工作内容**:
- [ ] 在entities数组中添加`UserPersonaSnapshot::class`
- [ ] 数据库版本号从当前版本升级到v27（或v26→v27）
- [ ] 添加抽象方法：`abstract fun userPersonaSnapshotDao(): UserPersonaSnapshotDao`
- [ ] 创建MIGRATION_26_27迁移对象
- [ ] 在getInstance中添加`.addMigrations(MIGRATION_26_27)`

**验收标准**:
- 数据库升级时不会丢失现有数据
- 新表user_persona_snapshot正确创建
- 应用启动时不崩溃

**参考文档**: 优化手册第7.1节（第2168-2224行）

---

### 任务1.4：创建UserPersonaSnapshotRepository
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/repository/UserPersonaSnapshotRepository.kt`

**工作内容**:
- [ ] 创建Repository类，接收UserPersonaSnapshotDao作为构造参数
- [ ] 实现observeLatest()方法（返回Flow）
- [ ] 实现getLatestSnapshotSync()方法（suspend）
- [ ] 实现getRecentSnapshots()方法
- [ ] 实现insert()方法
- [ ] 实现update()方法

**验收标准**:
- 所有方法正确委托给DAO
- Flow观察者能实时更新UI
- 同步方法在IO线程安全执行

**参考文档**: 优化手册第7.2节（第2253-2277行）

---

### 任务1.5：注册到Application
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/GaokaoAIPlannerApp.kt`

**工作内容**:
- [ ] 添加lazy属性：`val userPersonaSnapshotRepository: UserPersonaSnapshotRepository by lazy { ... }`
- [ ] 在onCreate的延迟初始化块中添加首次画像生成逻辑
- [ ] 添加异常处理，避免初始化失败导致应用崩溃

**验收标准**:
- Application能正常启动
- 首次启动时会在5秒后尝试生成画像
- 如果已有画像则跳过生成

**参考文档**: 优化手册第7.2节（第2226-2251行）

---

## 🚀 阶段二：核心AI引擎开发（P0）

### 任务2.1：开发UserPersonaEngine（用户画像引擎）
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/UserPersonaEngine.kt`

**工作内容**:
- [ ] 创建object单例，定义TAG常量
- [ ] 实现refreshPersona()主方法（支持forceFullUpdate参数）
- [ ] 实现getCurrentPersona()方法
- [ ] 实现getPersonaSummary()方法（供其他模块使用）
- [ ] 实现aggregateLocalData()私有方法（聚合本地数据为JSON）
- [ ] 实现buildPersonaPrompt()私有方法（构建AI Prompt）
- [ ] 实现parseAIResponseAndUpdate()私有方法
- [ ] 实现extractJsonFromResponse()私有方法（兼容多种JSON格式）
- [ ] 实现parsePersonaJson()私有方法
- [ ] 实现buildFallbackSnapshot()降级方案

**关键逻辑**:
1. 检查数据量是否达到最小阈值（MIN_DATA_POINTS_FOR_AI = 5）
2. 聚合知识点能力、错题、系统配置数据
3. 调用AIDispatcher.generateContent(prompt)
4. 解析AI响应并持久化
5. 清理旧快照（最多保留30个）

**验收标准**:
- 能成功调用AI并生成用户画像
- JSON解析容错性强（支持```json```包裹、直接JSON等多种格式）
- AI失败时能降级使用本地数据
- 画像能正确保存到数据库

**参考文档**: 优化手册第2.4节（第191-654行）

**预计代码量**: ~350行

---

### 任务2.2：开发DeepErrorAnalyzer（智能错因分析引擎）
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/DeepErrorAnalyzer.kt`

**工作内容**:
- [ ] 创建object单例
- [ ] 定义DeepAnalysis数据类（单题分析结果）
- [ ] 定义BatchAnalysisResult数据类（批量分析结果）
- [ ] 实现analyzeSingleError()方法
- [ ] 实现analyzeBatchErrors()方法（支持maxQuestions参数）
- [ ] 实现analyzeSubjectErrors()方法（科目级诊断）
- [ ] 实现buildSingleAnalysisPrompt()私有方法
- [ ] 实现buildBatchAnalysisPrompt()私有方法
- [ ] 实现parseSingleAnalysis()私有方法
- [ ] 实现parseBatchAnalysis()私有方法
- [ ] 实现updateWrongQuestionWithAnalysis()私有方法（回写数据库）
- [ ] 实现extractJson()私有方法

**关键逻辑**:
1. 单题分析：获取用户画像上下文 → 构建Prompt → 调用AI → 解析 → 回写WrongQuestion表
2. 批量分析：一次AI调用分析5-10道题，节省Token
3. 科目级分析：生成纯文本诊断报告

**验收标准**:
- 单题分析能正确回写errorReason和analysisText字段
- 批量分析能发现错误模式共性
- AI失败时有合理的降级处理
- 难度重新评估能更新difficulty字段

**参考文档**: 优化手册第3.2节（第666-1094行）

**预计代码量**: ~400行

---

### 任务2.3：开发AILearningPathOptimizer（学习路径优化器）
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/AILearningPathOptimizer.kt`

**工作内容**:
- [ ] 创建object单例
- [ ] 定义MasteryPrediction数据类（掌握率预测）
- [ ] 定义PathNode数据类（学习路径节点）
- [ ] 定义LearningPath数据类（完整学习路径）
- [ ] 实现predictMasteryForSubject()方法（替代DeepKnowledgeTracing）
- [ ] 实现generateLearningPath()方法（个性化路径）
- [ ] 实现analyzeBottlenecks()方法（瓶颈分析）
- [ ] 实现buildMasteryPredictionPrompt()私有方法
- [ ] 实现buildLearningPathPrompt()私有方法
- [ ] 实现parseMasteryPredictions()私有方法
- [ ] 实现parseLearningPath()私有方法
- [ ] 实现extractJson()私有方法

**关键逻辑**:
1. 掌握率预测：读取某科目所有知识点 → 结合错题数据 → AI预测真实掌握率 → 回写masteryProbability
2. 学习路径生成：筛选未掌握知识点 → AI排序优先级 → 回写importanceFactor
3. 瓶颈分析：识别平台期和低分知识点 → 生成突破建议

**验收标准**:
- 掌握率预测比随机Transformer更准确
- 学习路径按优先级排序（考虑提分空间×考频×薄弱程度）
- importanceFactor更新后TaskGenerator能感知
- 瓶颈分析给出具体可执行的突破策略

**参考文档**: 优化手册第4.2节（第1109-1594行）

**预计代码量**: ~450行

---

### 任务2.4：开发SmartTaskEnhancer（任务增强器）
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/SmartTaskEnhancer.kt`

**工作内容**:
- [ ] 创建object单例
- [ ] 定义EnhancedTask数据类
- [ ] 实现enhanceDailyTasks()方法（增强每日任务）
- [ ] 实现generateDailyPlanSummary()方法（生成今日计划摘要）
- [ ] 实现buildEnhancementPrompt()私有方法
- [ ] 实现parseEnhancements()私有方法
- [ ] 实现extractJson()私有方法

**关键逻辑**:
1. 读取TaskGenerator生成的原始任务列表
2. 获取用户画像和当前能量值
3. AI重新排序任务优先级（考虑疲劳模式、能量状态）
4. 为每个任务附加学习小贴士和推荐方法
5. 按AI优先级降序排列返回

**验收标准**:
- 低能量时降低高难度任务优先级
- 每个任务都有个性化的studyTip
- 降级方案返回原始任务（不做增强）
- schedulingTip给出最佳学习顺序建议

**参考文档**: 优化手册第5.2节（第1606-1853行）

**预计代码量**: ~250行

---

### 任务2.5：开发AIScoreAdvisor（分数预测顾问）
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/AIScoreAdvisor.kt`

**工作内容**:
- [ ] 创建object单例
- [ ] 定义AIPrediction数据类
- [ ] 定义SubjectPrediction数据类
- [ ] 实现predictWithAI()方法（AI增强分数预测）
- [ ] 实现generateSprintStrategy()方法（考前冲刺策略）
- [ ] 实现getSubjectFullScore()私有方法
- [ ] 实现parseAIPrediction()私有方法
- [ ] 实现extractJson()私有方法

**关键逻辑**:
1. 按学科聚合能力数据
2. 结合模考历史和用户画像
3. AI预测各科分数和总分
4. 给出分数区间（乐观/保守估计）
5. 识别快速提分点（quickWin）

**验收标准**:
- predictedScore合理（考虑当前能力和剩余时间）
- subjectBreakdown包含所有主要科目
- keyInsights指出关键瓶颈
- weeklyPlan给出每周重点
- 冲刺策略分三个阶段（巩固基础、突破薄弱、模考调整）

**参考文档**: 优化手册第6.2节（第1865-2162行）

**预计代码量**: ~300行

---

## 🔧 阶段三：Repository与DAO补充（P0）

### 任务3.1：补充WrongQuestionDao方法
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/local/dao/WrongQuestionDao.kt`

**工作内容**:
- [ ] 添加`getAllWrongQuestionsSync()`方法（@Query SELECT * ORDER BY lastErrorTime DESC）
- [ ] 添加`getWrongQuestionsBySubjectSync(subject: String)`方法
- [ ] 添加`updateWrongQuestion(question: WrongQuestion)`方法（@Update）

**验收标准**:
- 所有方法能正确执行SQL
- 按科目查询返回正确的错题列表
- 更新操作能持久化到数据库

**参考文档**: 优化手册第7.3节（第2305-2318行）

**注意**: 这些方法可能已存在，需先检查现有代码

---

### 任务3.2：补充WrongQuestionRepository方法
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/repository/WrongQuestionRepository.kt`

**工作内容**:
- [ ] 添加`getAllWrongQuestionsSync()`委托方法
- [ ] 添加`getWrongQuestionsBySubjectSync(subject: String)`委托方法
- [ ] 添加`updateWrongQuestion(question: WrongQuestion)`委托方法

**验收标准**:
- 所有方法正确委托给DAO
- suspend函数在IO线程执行

**参考文档**: 优化手册第7.3节（第2279-2303行）

---

### 任务3.3：补充KnowledgePointAbilityDao方法
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/local/dao/KnowledgePointAbilityDao.kt`

**工作内容**:
- [ ] 添加`getAbilitiesBySubjectSync(subject: String)`方法（@Query WHERE subject = :subject）

**验收标准**:
- 按科目查询返回该科目所有知识点能力数据

**参考文档**: 优化手册第7.4节（第2332-2339行）

---

### 任务3.4：补充KnowledgePointAbilityRepository方法
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/repository/KnowledgePointAbilityRepository.kt`

**工作内容**:
- [ ] 添加`getAbilitiesBySubjectSync(subject: String)`委托方法

**验收标准**:
- 正确委托给DAO

**参考文档**: 优化手册第7.4节（第2322-2330行）

---

### 任务3.5：补充MockExamRecordDao方法
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/local/dao/MockExamRecordDao.kt`

**工作内容**:
- [ ] 添加`getAllRecordsSync()`方法（@Query SELECT * ORDER BY examDate DESC）

**验收标准**:
- 返回所有模考记录，按日期降序

**参考文档**: 优化手册第7.5节（第2343-2348行）

---

### 任务3.6：补充MockExamRecordRepository方法
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/data/repository/MockExamRecordRepository.kt`

**工作内容**:
- [ ] 添加`getAllRecordsSync()`委托方法

**验收标准**:
- 正确委托给DAO

**参考文档**: 优化手册第7.5节

---

## 🔌 阶段四：集成与触发点配置（P1）

### 任务4.1：MainActivity/HomeFragment集成每日画像刷新
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/ui/MainActivity.kt` 或 `HomeFragment.kt`

**工作内容**:
- [ ] 添加防抖变量：`private var hasRefreshedPersonaToday = false`
- [ ] 在onResume()中检查是否需要刷新画像
- [ ] 使用lifecycleScope.launch异步调用UserPersonaEngine.refreshPersona(forceFullUpdate = false)
- [ ] 重置hasRefreshedPersonaToday的逻辑（如每日零点重置）

**验收标准**:
- 每日首次打开APP时触发增量画像更新
- 不会重复触发（防抖生效）
- 不影响APP启动速度

**参考文档**: 优化手册第7.6节场景1（第2354-2370行）

---

### 任务4.2：ExamAnalyzer集成全量画像更新和错题分析
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/analyzer/ExamAnalyzer.kt`

**工作内容**:
- [ ] 找到onExamAnalysisComplete()方法或试卷分析完成的回调位置
- [ ] 在分析完成后添加lifecycleScope.launch块
- [ ] 调用UserPersonaEngine.refreshPersona(forceFullUpdate = true)
- [ ] 获取最近8道错题
- [ ] 调用DeepErrorAnalyzer.analyzeBatchErrors(recentWrongQuestions)

**验收标准**:
- 试卷扫描分析完成后自动触发全量画像更新
- 批量分析最近错题并回写分析结果
- 不影响原有分析流程

**参考文档**: 优化手册第7.6节场景2（第2372-2384行）

---

### 任务4.3：TaskGenerator集成任务增强
**文件路径**: 需要找到调用TaskGenerator.generateDailyTasks()的位置

**工作内容**:
- [ ] 定位每日任务生成的代码位置（可能在HomeFragment或PlanFragment）
- [ ] 在获取tasks后添加：`val enhancedTasks = SmartTaskEnhancer.enhanceDailyTasks(tasks)`
- [ ] 使用enhancedTasks替代tasks进行UI展示
- [ ] 可选：调用SmartTaskEnhancer.generateDailyPlanSummary(tasks)生成今日计划摘要

**验收标准**:
- 任务列表按AI推荐的优先级排序
- 每个任务显示AI生成的学习小贴士
- 降级时仍能正常显示原始任务

**参考文档**: 优化手册第7.6节场景3（第2386-2391行）

---

### 任务4.4：分数预测页面集成AI预测
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/ui/analysis/AnalysisFragment.kt` 或相关分数页面

**工作内容**:
- [ ] 找到分数预测展示的UI位置
- [ ] 添加按钮或自动触发：`val aiPrediction = AIScoreAdvisor.predictWithAI()`
- [ ] 展示AI预测结果（predictedScore、confidence、subjectBreakdown）
- [ ] 可选：与ScorePredictor的公式预测对比展示
- [ ] 展示keyInsights和weeklyPlan

**验收标准**:
- AI预测结果清晰展示
- 分数区间（low-high）可视化
- 各科预测分和主要问题一目了然
- 加载状态友好（AI调用可能需要几秒）

**参考文档**: 优化手册第7.6节场景4（第2393-2397行）

---

### 任务4.5：错题复习页面集成深度分析
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/ui/wrong/` 相关Fragment

**工作内容**:
- [ ] 在错题详情页添加"深度分析"按钮
- [ ] 点击后调用DeepErrorAnalyzer.analyzeSingleError(wrongQuestion)
- [ ] 展示分析结果：rootCause、knowledgeGap、thinkingError、improvementSuggestion
- [ ] 展示relatedConcepts和similarQuestionTypes
- [ ] 添加"分析本科目所有高频错题"功能，调用analyzeSubjectErrors(subject)

**验收标准**:
- 单题分析结果清晰展示
- 改进建议具体可执行
- 科目级诊断报告格式化良好

**参考文档**: 优化手册第3节

---

### 任务4.6：学习路径页面集成AI路径优化
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/ui/plan/` 相关Fragment

**工作内容**:
- [ ] 在学习路径页面添加"AI优化路径"按钮
- [ ] 调用AILearningPathOptimizer.generateLearningPath(targetSubject = null, maxNodes = 15)
- [ ] 展示学习路径节点列表（按priority排序）
- [ ] 显示每个节点的reason和estimatedSessions
- [ ] 展示bottleneckAnalysis和strategy
- [ ] 可选：添加"分析学习瓶颈"功能，调用analyzeBottlenecks()

**验收标准**:
- 学习路径可视化展示（如时间线或卡片列表）
- 优先级高的知识点突出显示
- 预期提分和总学习时长清晰标注

**参考文档**: 优化手册第4节

---

### 任务4.7：考前冲刺页面集成冲刺策略
**文件路径**: 新建或现有冲刺规划页面

**工作内容**:
- [ ] 添加"生成冲刺策略"功能
- [ ] 计算距高考天数：daysLeft
- [ ] 调用AIScoreAdvisor.generateSprintStrategy(daysLeft)
- [ ] 展示三阶段策略（巩固基础、突破薄弱、模考调整）
- [ ] 展示每日时间安排建议
- [ ] 展示预期效果

**验收标准**:
- 冲刺策略分阶段清晰展示
- 每日安排考虑高效时段和疲劳模式
- 预期提分合理

**参考文档**: 优化手册第6.2节generateSprintStrategy方法

---

## 💰 阶段五：Token预算管理（P2）

### 任务5.1：开发TokenBudgetManager
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/TokenBudgetManager.kt`

**工作内容**:
- [ ] 创建object单例
- [ ] 定义常量：MONTHLY_BUDGET（10亿Token安全上限）
- [ ] 定义SCENE_BUDGET_RATIOS（各场景预算分配比例）
- [ ] 定义DAILY_LIMITS（各场景日消耗上限）
- [ ] 实现init(context: Context)方法（初始化SharedPreferences）
- [ ] 实现canAfford(scene: String, estimatedTokens: Long)方法
- [ ] 实现recordUsage(scene: String, promptLength: Int, responseLength: Int)方法
- [ ] 实现getMonthlyUsage()方法
- [ ] 实现getSceneDailyUsage(scene: String)私有方法
- [ ] 实现getUsageSummary()方法
- [ ] 实现getMonthStart()和getDayStart()私有方法

**验收标准**:
- 月度预算追踪准确
- 场景日限额有效防止异常消耗
- 新月份自动重置计数器
- getUsageSummary返回可读的统计信息

**参考文档**: 优化手册第8.3节（第2438-2602行）

**预计代码量**: ~150行

---

### 任务5.2：在各AI引擎中集成预算检查
**涉及文件**: 
- UserPersonaEngine.kt
- DeepErrorAnalyzer.kt
- AILearningPathOptimizer.kt
- SmartTaskEnhancer.kt
- AIScoreAdvisor.kt

**工作内容**:
- [ ] 在每个AI调用前添加预算检查：
  ```kotlin
  if (!TokenBudgetManager.canAfford("persona", 5000L)) {
      Log.w(TAG, "Token预算不足，跳过")
      return@withContext 降级方案
  }
  ```
- [ ] 在AI调用后记录消耗：
  ```kotlin
  val response = AIDispatcher.generateContent(prompt)
  TokenBudgetManager.recordUsage("persona", prompt.length, response.length)
  ```

**场景映射**:
- UserPersonaEngine → "persona"
- DeepErrorAnalyzer → "error_analysis"
- AILearningPathOptimizer → "mastery_prediction" 或 "learning_path"
- SmartTaskEnhancer → "task_enhancement"
- AIScoreAdvisor → "score_advisor"

**验收标准**:
- Token超限时优雅降级（不崩溃）
- 消耗记录准确
- 日志输出便于调试

**参考文档**: 优化手册第8.4节（第2604-2619行）

---

### 任务5.3：在Application中初始化TokenBudgetManager
**文件路径**: `app/src/main/java/com/example/gaokaoaiplanner/GaokaoAIPlannerApp.kt`

**工作内容**:
- [ ] 在onCreate()早期调用：`TokenBudgetManager.init(this)`

**验收标准**:
- TokenBudgetManager在所有AI调用前已初始化
- 不会因未初始化导致NullPointerException

---

## ✅ 阶段六：测试与验证（P1）

### 任务6.1：单元测试核心引擎
**涉及文件**: 
- UserPersonaEngine.kt
- DeepErrorAnalyzer.kt
- AILearningPathOptimizer.kt

**工作内容**:
- [ ] 测试UserPersonaEngine.aggregateLocalData()数据聚合逻辑
- [ ] 测试extractJsonFromResponse()的多种JSON格式兼容性
- [ ] 测试DeepErrorAnalyzer.parseSingleAnalysis()解析逻辑
- [ ] 测试AILearningPathOptimizer.parseLearningPath()解析逻辑
- [ ] Mock AIDispatcher.generateContent()返回固定JSON，验证解析正确性

**验收标准**:
- 所有单元测试通过
- JSON解析容错性强
- 边界情况处理正确（空数据、AI返回异常格式等）

---

### 任务6.2：数据库迁移测试
**工作内容**:
- [ ] 安装旧版本APP（v26数据库）
- [ ] 升级到新版本（v27数据库）
- [ ] 验证user_persona_snapshot表正确创建
- [ ] 验证现有数据未丢失（知识点能力、错题等）
- [ ] 验证插入和查询新表数据正常

**验收标准**:
- 迁移过程无崩溃
- 数据完整性保持
- 新表功能正常

---

### 任务6.3：端到端集成测试
**工作内容**:
- [ ] 模拟每日首次打开APP，验证画像刷新触发
- [ ] 模拟试卷扫描完成，验证全量画像更新和错题分析
- [ ] 模拟任务生成，验证任务增强生效
- [ ] 模拟分数预测页面，验证AI预测展示
- [ ] 模拟Token超限，验证降级行为

**验收标准**:
- 所有触发点正常工作
- UI展示符合预期
- 降级方案优雅（不崩溃、有提示）

---

### 任务6.4：性能测试
**工作内容**:
- [ ] 测量UserPersonaEngine.refreshPersona()执行时间（应<5秒）
- [ ] 测量DeepErrorAnalyzer.analyzeBatchErrors(8题)执行时间（应<10秒）
- [ ] 测量SmartTaskEnhancer.enhanceDailyTasks()执行时间（应<3秒）
- [ ] 验证AI调用不阻塞主线程
- [ ] 验证大数据量下（100+知识点）的性能

**验收标准**:
- 所有AI调用在后台线程执行
- 用户感知的延迟在可接受范围内
- 内存占用合理（无泄漏）

---

### 任务6.5：厂商切换测试
**工作内容**:
- [ ] 在SystemConfig中切换apiProvider为"智谱GLM"
- [ ] 配置智谱API Key和模型名
- [ ] 验证所有AI引擎仍能正常工作
- [ ] 切换回"小米MiMo"，验证恢复正常

**验收标准**:
- 厂商切换无需修改任何新模块代码
- AIDispatcher正确路由到不同API
- Prompt格式兼容不同厂商

**参考文档**: 优化手册第9节（第2623-2651行）

---

## 📊 质量检查清单

### 代码质量
- [ ] 所有新增文件遵循Kotlin编码规范
- [ ] 所有公共方法有KDoc注释
- [ ] 所有TAG常量定义正确
- [ ] 所有异常有try-catch处理和日志记录
- [ ] 所有suspend函数在Dispatchers.IO执行
- [ ] 无硬编码字符串（提取为常量）

### 安全性
- [ ] API Key不从代码中硬编码（从SystemConfig读取）
- [ ] 用户数据加密存储（Room默认不加密，需确认是否需要）
- [ ] 网络请求使用HTTPS（AIDispatcher已处理）
- [ ] 无敏感信息泄露到日志

### 兼容性
- [ ] 最低Android版本兼容（检查minSdkVersion）
- [ ] 不同屏幕尺寸UI适配
- [ ] 深色模式适配（如有UI改动）
- [ ] 横竖屏旋转不丢失状态

### 用户体验
- [ ] AI加载状态有友好提示（如Loading动画）
- [ ] AI失败时有明确错误提示
- [ ] 降级方案用户无感知或轻微感知
- [ ] 不增加额外操作步骤（自动化触发）

---

## 🚨 风险与应对

### 风险1：AI响应格式不稳定
**影响**: JSON解析失败导致功能不可用  
**应对**: 
- extractJsonFromResponse()支持多种格式（直接JSON、```json```包裹、提取{}）
- 所有解析有try-catch降级
- 记录原始响应到日志便于调试

### 风险2：Token消耗超预期
**影响**: 16亿Token提前耗尽  
**应对**:
- TokenBudgetManager严格限制日限额
- 批量分析代替单题分析（节省Token）
- 缓存AI分析结果（可选，AIAnalysisCache暂未实现）
- 监控月度消耗，设置预警

### 风险3：数据库迁移失败
**影响**: 用户升级后数据丢失  
**应对**:
- Migration SQL经过充分测试
- 提供fallback：迁移失败时重建数据库（用户需重新录入数据）
- 升级前备份关键数据

### 风险4：AI调用耗时过长
**影响**: 用户等待时间长，体验差  
**应对**:
- 所有AI调用异步执行
- UI显示Loading状态
- 设置超时时间（AIDispatcher内部应有timeout）
- 优先展示本地数据，AI结果到达后刷新

### 风险5：厂商API限流或不可用
**影响**: AI功能暂时不可用  
**应对**:
- AIDispatcher已有重试机制
- 降级方案不依赖AI
- 支持多厂商切换（手动或自动故障转移）

---

## 📝 交付物清单

### 新增文件（7个）
1. ✅ `data/local/entity/UserPersonaSnapshot.kt`
2. ✅ `data/local/dao/UserPersonaSnapshotDao.kt`
3. ✅ `data/repository/UserPersonaSnapshotRepository.kt`
4. ✅ `core/ai/UserPersonaEngine.kt`
5. ✅ `core/ai/DeepErrorAnalyzer.kt`
6. ✅ `core/ai/AILearningPathOptimizer.kt`
7. ✅ `core/ai/SmartTaskEnhancer.kt`
8. ✅ `core/ai/AIScoreAdvisor.kt`
9. ✅ `core/ai/TokenBudgetManager.kt`

### 修改文件（约10个，总计~85行改动）
1. ✅ `data/local/AppDatabase.kt`（+40行：实体、DAO、Migration）
2. ✅ `GaokaoAIPlannerApp.kt`（+15行：Repository注册、初始化）
3. ✅ `data/local/dao/WrongQuestionDao.kt`（+3行）
4. ✅ `data/repository/WrongQuestionRepository.kt`（+3行）
5. ✅ `data/local/dao/KnowledgePointAbilityDao.kt`（+3行）
6. ✅ `data/repository/KnowledgePointAbilityRepository.kt`（+3行）
7. ✅ `data/local/dao/MockExamRecordDao.kt`（+3行）
8. ✅ `data/repository/MockExamRecordRepository.kt`（+3行）
9. ✅ `MainActivity.kt` 或 `HomeFragment.kt`（+10行：触发点）
10. ✅ 其他触发点文件（按需）

### 文档
1. ✅ 本执行计划文档
2. ✅ 优化手册（已存在）

---

## 🔄 交接说明

### 如何与其他AI协作

#### 分工建议
- **AI助手A**: 负责阶段一（数据库与基础架构）
- **AI助手B**: 负责阶段二（核心AI引擎开发）- 可再细分为5个子任务
- **AI助手C**: 负责阶段三（Repository补充）和阶段四（集成）
- **AI助手D**: 负责阶段五（Token预算）和阶段六（测试）

#### 交接检查点
1. **阶段一完成后**: 确认数据库迁移成功，新表可读写
2. **阶段二完成后**: 确认所有AI引擎能独立运行（Mock测试）
3. **阶段三完成后**: 确认所有Repository方法可用
4. **阶段四完成后**: 确认所有触发点正常工作
5. **阶段五完成后**: 确认Token追踪准确
6. **阶段六完成后**: 确认所有测试通过

#### 沟通模板
```
【交接】阶段X完成
- 已完成任务: [列出]
- 遇到的问题: [如有]
- 下一步建议: [列出]
- 需要确认: [如有]
```

### 常见问题FAQ

**Q1: AIDispatcher.generateContent()在哪里？**  
A: 已存在于`AIDispatcher.kt`约第1654行，无需添加。

**Q2: 如何验证AI调用成功？**  
A: 查看Logcat日志，TAG为各引擎的TAG（如"UserPersonaEngine"），搜索"更新完成"或"分析完成"。

**Q3: Token预算不够怎么办？**  
A: 调整MONTHLY_BUDGET或DAILY_LIMITS常量，或优化Prompt减少长度。

**Q4: 数据库迁移失败如何恢复？**  
A: 卸载重装APP会重建数据库，但会丢失用户数据。建议在测试环境充分验证Migration。

**Q5: 如何切换到其他AI厂商？**  
A: 在APP的设置页面修改SystemConfig的apiProvider、apiKey、textModel即可，代码无需改动。

---

## 📅 时间估算

| 阶段 | 预计工时 | 累计工时 |
|------|---------|---------|
| 阶段一 | 2-3小时 | 3小时 |
| 阶段二 | 8-10小时 | 13小时 |
| 阶段三 | 1-2小时 | 15小时 |
| 阶段四 | 3-4小时 | 19小时 |
| 阶段五 | 1小时 | 20小时 |
| 阶段六 | 2-3小时 | 23小时 |
| **总计** | **17-23小时** | **约3个工作日** |

---

## ✨ 成功标准

### 功能完整性
- [ ] 5个核心AI引擎全部实现并集成
- [ ] 所有触发点正常工作
- [ ] Token预算管理生效
- [ ] 降级方案完善

### 代码质量
- [ ] 零侵入现有核心逻辑（TikuServerClient、AIDispatcher HTTP方法等）
- [ ] 所有新增代码有注释
- [ ] 无编译警告和错误
- [ ] 单元测试覆盖率>60%

### 用户体验
- [ ] AI功能自动化触发，用户无额外操作
- [ ] 加载状态友好
- [ ] 错误提示清晰
- [ ] 性能无明显下降

### 可维护性
- [ ] 代码结构清晰，模块职责单一
- [ ] 厂商切换无需改代码
- [ ] 日志完整便于调试
- [ ] 文档齐全

---

**最后更新**: 2026-05-01  
**维护者**: AI协作团队  
**备注**: 本执行计划基于`gaokao-aiplanner-optimization-manual.md`制定，严格执行可实现高质量交付。
