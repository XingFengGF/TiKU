# 高考AI学习计划师 — 问题修复文档

> **版本**: v1.0 | **日期**: 2026-05-01
> **范围**: 截图Bug + 代码审查发现的所有问题

---

## 问题总览

| # | 严重度 | 问题 | 文件 | 状态 |
|---|--------|------|------|------|
| 1 | 🔴 严重 | 入库崩溃：`length=0; index=0` | `DeepKnowledgeTracing.kt` | 待修复 |
| 2 | 🟡 中等 | TokenBudgetManager 未被任何模块集成 | 6个AI模块 | 待修复 |
| 3 | 🟡 中等 | TokenBudgetManager 日限额重置逻辑Bug | `TokenBudgetManager.kt` | 待修复 |
| 4 | 🟢 轻微 | UserPersonaEngine 绕过Repository直接访问DAO | `UserPersonaEngine.kt` | 待修复 |
| 5 | 🟢 轻微 | AIScoreAdvisor 冗余数据库查询 | `AIScoreAdvisor.kt` | 待修复 |
| 6 | 🟢 轻微 | 入库失败时暴露技术错误信息给用户 | `ExamConfirmFragment.kt` | 待修复 |
| 7 | 💡 建议 | LearningPathFragment 用纯文本展示节点 | `LearningPathFragment.kt` | 建议优化 |

---

## 问题1：入库崩溃 `length=0; index=0`（🔴 严重）

### 现象

用户在"识别结果确认"页面点击"确认入库"时，弹出Toast：`入库失败: length=0; index=0`，导致所有题目无法入库。

### 根因分析

**调用链**：
```
ExamConfirmFragment.commitConfirmedResults()  (第70行)
  → AbilityCalculator.processAnswerWithIRT()  (第494行)
    → IRTEbbinghausAnalyzer.processAnswerEvent()  (第550行)
      → DeepKnowledgeTracing.predictMasteryProbability(emptySequence, ability.id)  (第561行)
        → transformerLayer()  (第104行)
          → multiHeadAttention()  (第296行)
            → computeAttentionWeights()  (第320行)
              → q[0].size  ← 💥 崩溃！q是空数组
```

**直接原因**：`processAnswerEvent` 调用 `predictMasteryProbability` 时，传入的 `sequence` 参数是空序列（`AnswerSequence(emptyList(), emptyList(), emptyList())`，见第556行默认参数）。空序列经过 `clipSequence` 后仍为空，生成空嵌入数组，然后在 `computeAttentionWeights` 第359行执行 `q[0].size` 时，因为 `q` 是长度为0的数组，抛出 `ArrayIndexOutOfBoundsException: length=0; index=0`。

### 修复方案

在 `DeepKnowledgeTracing.predictMasteryProbability()` 方法开头添加空序列保护：

**文件**: `app/src/main/java/com/example/gaokaoaiplanner/core/analyzer/DeepKnowledgeTracing.kt`

```kotlin
// ===== 修改前（第81-89行）=====
fun predictMasteryProbability(
    sequence: AnswerSequence,
    targetKnowledgePointId: Long
): PredictionResult {
    val startTime = System.currentTimeMillis()

    // 处理序列长度
    val clippedSequence = clipSequence(sequence)
    val sequenceLength = clippedSequence.knowledgePointIds.size

// ===== 修改后 =====
fun predictMasteryProbability(
    sequence: AnswerSequence,
    targetKnowledgePointId: Long
): PredictionResult {
    val startTime = System.currentTimeMillis()

    // 【修复】空序列直接返回默认预测，避免空数组访问崩溃
    if (sequence.knowledgePointIds.isEmpty()) {
        return PredictionResult(
            knowledgePointId = targetKnowledgePointId,
            masteryProbability = 0.5f,  // 无数据时返回中性预测
            confidence = 0.1f           // 低置信度
        )
    }

    // 处理序列长度
    val clippedSequence = clipSequence(sequence)
    val sequenceLength = clippedSequence.knowledgePointIds.size
```

---

## 问题2：TokenBudgetManager 未被集成（🟡 中等）

### 现象

`TokenBudgetManager.kt` 已实现完整的Token预算管理功能（月度预算、场景日限额、消耗统计），但6个AI模块中没有任何一个调用 `canAfford()` 或 `recordUsage()`，导致Token消耗完全没有监控。

### 修复方案

在每个AI模块的 `generateContent()` 调用前后集成预算检查和记录。

**文件1**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/UserPersonaEngine.kt`

在 `refreshPersona()` 方法中，AI调用前添加预算检查：

```kotlin
// ===== 在第68行之前添加 =====

// Token预算检查
if (!TokenBudgetManager.canAfford("persona", 5000L)) {
    Log.w(TAG, "Token预算不足，跳过画像更新")
    return@withContext app.userPersonaSnapshotRepository.getLatestSnapshotSync()
}

val prompt = buildPersonaPrompt(localProfile, previousSnapshot, forceFullUpdate)
val aiResponse = AIDispatcher.generateContent(prompt)

// Token消耗记录
TokenBudgetManager.recordUsage("persona", prompt.length, aiResponse.length)
```

**文件2**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/DeepErrorAnalyzer.kt`

在 `analyzeSingleError()` 方法中：

```kotlin
// ===== 在AI调用前添加 =====
if (!TokenBudgetManager.canAfford("error_analysis", 2000L)) {
    Log.w(TAG, "Token预算不足，跳过单题分析")
    return@withContext null
}

val prompt = buildSingleAnalysisPrompt(wrongQuestion, personaSummary)
val response = AIDispatcher.generateContent(prompt)
TokenBudgetManager.recordUsage("error_analysis", prompt.length, response.length)
```

在 `analyzeBatchErrors()` 方法中：

```kotlin
// ===== 在AI调用前添加 =====
if (!TokenBudgetManager.canAfford("error_analysis", 5000L)) {
    Log.w(TAG, "Token预算不足，跳过批量分析")
    return@withContext BatchAnalysisResult(emptyList(), emptyList(), "Token预算不足", emptyList())
}

val prompt = buildBatchAnalysisPrompt(questionsToAnalyze, personaSummary)
val response = AIDispatcher.generateContent(prompt)
TokenBudgetManager.recordUsage("error_analysis", prompt.length, response.length)
```

在 `analyzeSubjectErrors()` 方法中：

```kotlin
// ===== 在AI调用前添加 =====
if (!TokenBudgetManager.canAfford("error_analysis", 3000L)) {
    return@withContext "$subject 科目分析Token预算不足，请稍后重试"
}

val prompt = /* ... */
val response = AIDispatcher.generateContent(prompt)
TokenBudgetManager.recordUsage("error_analysis", prompt.length, response.length)
```

**文件3**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/AILearningPathOptimizer.kt`

在 `predictMasteryForSubject()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("mastery_prediction", 4000L)) {
    Log.w(TAG, "Token预算不足，跳过掌握率预测")
    return@withContext emptyList()
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("mastery_prediction", prompt.length, response.length)
```

在 `generateLearningPath()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("learning_path", 5000L)) {
    Log.w(TAG, "Token预算不足，跳过学习路径生成")
    return@withContext null
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("learning_path", prompt.length, response.length)
```

在 `analyzeBottlenecks()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("learning_path", 3000L)) {
    return@withContext "分析Token预算不足，请稍后重试"
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("learning_path", prompt.length, response.length)
```

**文件4**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/SmartTaskEnhancer.kt`

在 `enhanceDailyTasks()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("task_enhancement", 3000L)) {
    Log.w(TAG, "Token预算不足，跳过任务增强")
    // 降级：返回原始任务
    return@withContext tasks.map { EnhancedTask(it.originalTask, 5, "", "", 30, 3) }
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("task_enhancement", prompt.length, response.length)
```

在 `generateDailyPlanSummary()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("task_enhancement", 1500L)) {
    return@withContext "今日有${tasks.size}个学习任务，加油！"
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("task_enhancement", prompt.length, response.length)
```

**文件5**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/AIScoreAdvisor.kt`

在 `predictWithAI()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("score_advisor", 3000L)) {
    Log.w(TAG, "Token预算不足，跳过AI分数预测")
    return@withContext null
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("score_advisor", prompt.length, response.length)
```

在 `generateSprintStrategy()` 方法中：

```kotlin
if (!TokenBudgetManager.canAfford("score_advisor", 3000L)) {
    return@withContext "策略生成Token预算不足，请稍后重试"
}
// ... AI调用后 ...
TokenBudgetManager.recordUsage("score_advisor", prompt.length, response.length)
```

**文件6**: `app/src/main/java/com/example/gaokaoaiplanner/GaokaoAIPlannerApp.kt`

在 `onCreate()` 中初始化 TokenBudgetManager：

```kotlin
// ===== 在 localModelManager.initialize() 附近添加 =====
com.example.gaokaoaiplanner.core.ai.TokenBudgetManager.init(this)
```

---

## 问题3：TokenBudgetManager 日限额重置逻辑Bug（🟡 中等）

### 现象

当场景A先调用 `getSceneDailyUsage("persona")` 时，会设置 `daily_reset_time` 为今天。之后场景B调用 `getSceneDailyUsage("error_analysis")` 时，发现 `resetTime >= getDayStart()`，不会重置自己的计数器，导致场景B的日限额使用了昨天的残留值。

### 修复方案

**文件**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/TokenBudgetManager.kt`

```kotlin
// ===== 修改前（第122-129行）=====
private fun getSceneDailyUsage(scene: String): Long {
    val resetTime = prefs.getLong("daily_reset_time", 0)
    if (resetTime < getDayStart()) {
        prefs.edit().putLong("daily_${scene}_used", 0).apply()
        return 0
    }
    return prefs.getLong("daily_${scene}_used", 0)
}

// ===== 修改后 =====
private fun getSceneDailyUsage(scene: String): Long {
    val resetTime = prefs.getLong("daily_reset_time", 0)
    if (resetTime < getDayStart()) {
        // 【修复】新的一天，重置所有场景的计数器，而不仅是当前场景
        val editor = prefs.edit()
        editor.putLong("daily_reset_time", System.currentTimeMillis())
        SCENE_BUDGET_RATIOS.keys.forEach { s ->
            editor.putLong("daily_${s}_used", 0)
        }
        editor.putLong("daily_other_used", 0)
        editor.apply()
        return 0
    }
    return prefs.getLong("daily_${scene}_used", 0)
}
```

同时优化 `recordUsage` 合并为一次 `edit()` 调用：

```kotlin
// ===== 修改前（第89-100行）=====
fun recordUsage(scene: String, promptLength: Int, responseLength: Int) {
    val estimatedTokens = ((promptLength + responseLength) * 1.5).toLong()

    val monthlyUsed = getMonthlyUsage()
    prefs.edit()
        .putLong("monthly_used", monthlyUsed + estimatedTokens)
        .putLong("monthly_reset_time", getMonthStart())
        .apply()

    val sceneDailyUsed = getSceneDailyUsage(scene)
    prefs.edit()
        .putLong("daily_${scene}_used", sceneDailyUsed + estimatedTokens)
        .putLong("daily_reset_time", getDayStart())
        .apply()
    // ...
}

// ===== 修改后 =====
fun recordUsage(scene: String, promptLength: Int, responseLength: Int) {
    val estimatedTokens = ((promptLength + responseLength) * 1.5).toLong()

    val monthlyUsed = getMonthlyUsage()
    val sceneDailyUsed = getSceneDailyUsage(scene)

    prefs.edit()
        .putLong("monthly_used", monthlyUsed + estimatedTokens)
        .putLong("monthly_reset_time", getMonthStart())
        .putLong("daily_${scene}_used", sceneDailyUsed + estimatedTokens)
        .putLong("daily_reset_time", System.currentTimeMillis())
        .apply()

    Log.d(TAG, "Token消耗: 场景=$scene, 约${estimatedTokens}tokens, " +
            "月累计=${monthlyUsed + estimatedTokens}")
}
```

---

## 问题4：UserPersonaEngine 绕过Repository直接访问DAO（🟢 轻微）

### 现象

`UserPersonaEngine.kt` 第86行直接调用 `app.database.userPersonaSnapshotDao().trimOldSnapshots()`，绕过了Repository层，与同文件中其他地方使用Repository的风格不一致。

### 修复方案

**步骤1**: 在 `UserPersonaSnapshotRepository.kt` 中添加方法：

```kotlin
// ===== UserPersonaSnapshotRepository.kt 添加 =====
suspend fun trimOldSnapshots(keepCount: Int = UserPersonaSnapshot.MAX_SNAPSHOTS) =
    dao.trimOldSnapshots(keepCount)
```

**步骤2**: 修改 `UserPersonaEngine.kt` 第86行：

```kotlin
// ===== 修改前 =====
app.database.userPersonaSnapshotDao().trimOldSnapshots(UserPersonaSnapshot.MAX_SNAPSHOTS)

// ===== 修改后 =====
app.userPersonaSnapshotRepository.trimOldSnapshots(UserPersonaSnapshot.MAX_SNAPSHOTS)
```

---

## 问题5：AIScoreAdvisor 冗余数据库查询（🟢 轻微）

### 现象

`AIScoreAdvisor.kt` 第58行获取了 `persona` 变量但从未使用，只使用了 `personaSummary`（第59行）。`getCurrentPersona()` 是一个挂起函数，会执行一次不必要的数据库查询。

### 修复方案

**文件**: `app/src/main/java/com/example/gaokaoaiplanner/core/ai/AIScoreAdvisor.kt`

```kotlin
// ===== 修改前（第58-59行）=====
val persona = UserPersonaEngine.getCurrentPersona()
val personaSummary = UserPersonaEngine.getPersonaSummary()

// ===== 修改后 =====
val personaSummary = UserPersonaEngine.getPersonaSummary()
```

---

## 问题6：入库失败时暴露技术错误信息（🟢 轻微）

### 现象

截图中的错误信息 `入库失败: length=0; index=0` 是直接将 `e.message` 展示给用户，这是Java异常的技术描述，普通用户无法理解。

### 修复方案

**文件**: `app/src/main/java/com/example/gaokaoaiplanner/ui/exam/ExamConfirmFragment.kt`

```kotlin
// ===== 修改前（第84-89行）=====
} catch (e: Exception) {
    Toast.makeText(
        requireContext(),
        "入库失败: ${e.message}",
        Toast.LENGTH_LONG
    ).show()

// ===== 修改后 =====
} catch (e: IndexOutOfBoundsException) {
    android.util.Log.e("ExamConfirm", "入库数据异常", e)
    Toast.makeText(
        requireContext(),
        "部分题目数据不完整，请重新拍照识别或跳过该题",
        Toast.LENGTH_LONG
    ).show()
} catch (e: Exception) {
    android.util.Log.e("ExamConfirm", "入库失败", e)
    Toast.makeText(
        requireContext(),
        "入库失败，请稍后重试",
        Toast.LENGTH_LONG
    ).show()
```

---

## 问题7：LearningPathFragment 用纯文本展示节点（💡 建议）

### 现象

学习路径页面使用单个 `TextView` + `StringBuilder` 展示所有路径节点，当节点数量较多时缺乏视觉层次感。

### 建议方案

后续迭代中改用 `RecyclerView` + 自定义 `ViewHolder`，每个节点使用独立卡片展示，包含：
- 优先级标签（高/中/低）
- 知识点名称和科目
- 当前能力分 → 目标能力分（进度条）
- 推荐理由
- 预计学习次数

此为体验优化，不影响功能，可安排在后续版本中实施。

---

## 修复优先级建议

| 顺序 | 问题 | 预计改动量 | 说明 |
|------|------|-----------|------|
| **1** | 问题1：入库崩溃 | ~5行 | 用户直接遇到的阻断性Bug，立即修复 |
| **2** | 问题6：错误信息优化 | ~10行 | 与问题1一起修复，改善用户体验 |
| **3** | 问题3：Token日限额Bug | ~15行 | 防止Token统计不准确 |
| **4** | 问题2：TokenBudgetManager集成 | ~60行 | 6个文件各加2-3行 |
| **5** | 问题4：Repository绕过 | ~5行 | 架构一致性 |
| **6** | 问题5：冗余查询 | ~1行 | 删除一行代码 |
| **7** | 问题7：UI优化 | 后续版本 | 不影响功能 |
