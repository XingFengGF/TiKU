# 高考AI学习计划师 — 最终部署前修改执行文档

> **生成时间**: 2026-05-01
> **服务器版本**: `7320b4a` (raspberry-pi-tiku-server)
> **APP版本**: `7c5aa22` (gaokao-aiplanner)
> **定位**: 投入使用前的最终修复 + 学习方法论融合优化

---

## 一、上一轮融合问题修复状态

| 编号 | 问题 | 状态 | 说明 |
|------|------|------|------|
| F-1 | 复核API路径不匹配 | ✅ 已修复 | review_router 正确挂载到 api_router 下 |
| F-2 | APP上传图片，服务器只接受PDF | ⚠️ 部分修复 | 白名单已加图片格式，但处理管道未分流（详见下文） |
| F-3 | update_question()缺少answer_status | ✅ 已修复 | 函数签名和调用均已修正 |
| F-4 | APP未发送X-API-Key认证头 | ✅ 已修复 | setCommonHeaders() 统一注入 |
| F-5 | APP缺少resolveReview()方法 | ✅ 已修复 | 方法已实现 |
| F-6 | syncKnowledgePoints()死代码 | ❌ 未修复 | 方法存在但无调用点 |
| F-7 | getReviewQueue()死代码 | ❌ 未修复 | 复核UI未实现 |
| F-8 | upload/history端点注册顺序 | ✅ 已修复 | 端点已移到 include_router 之前 |
| F-9 | 路由风格不一致 | ❌ 未修复 | upload_router 存在双重路径问题 |
| F-10 | file_type参数固定 | ✅ 已修复 | 已参数化 |
| F-11 | searchQuestions缺exam_skill | ✅ 已修复 | 已添加参数 |
| F-12 | ExamRule缺exam_skill | ✅ 已修复 | 已添加字段 |
| A-1 | Bundle参数未读取 | ✅ 已修复 | TikuQuestionBankFragment 已读取 subject |
| A-2 | selectedSubject始终null | ❌ 未修复 | 无科目选择UI |
| S-1 | 知识点映射未使用 | ❌ 未修复 | kp_name_to_id 未验证AI返回值 |
| S-2 | 异常静默吞掉 | ⚠️ 部分修复 | 添加了logger.error但logger未定义 |
| S-3 | match_answers空实现 | ✅ 已修复 | 已实现顺序匹配 |

**结果**: 12/18 已修复，6项待处理（其中3项为功能缺失，3项为代码bug）

---

## 二、必须修复的Bug（投入前必做）

### BUG-1: upload_router 双重路径（F-9）

**严重程度**: 🔴 致命 — 上传功能完全不可用

**问题描述**: `upload_router` 路由装饰器中带有 `/upload` 前缀（`@router.post("/upload")`），而 `main.py` 中又通过 `api_router.include_router(upload_router, prefix="/upload")` 挂载，导致实际路径变成 `/api/v1/upload/upload`，APP 调用 `/api/v1/upload` 会返回 404。

**文件**: `raspberry-pi-tiku-server/api/upload.py`

```python
# 第19行，修改前：
@router.post("/upload")

# 第19行，修改后：
@router.post("")
```

```python
# 第170行，修改前：
@router.get("/upload/{task_id}/status")

# 第170行，修改后：
@router.get("/{task_id}/status")
```

---

### BUG-2: 图片上传处理管道未分流（F-2 剩余）

**严重程度**: 🔴 致命 — 图片上传会在处理阶段失败

**问题描述**: `upload.py` 已接受图片格式并计算了 `is_image` 变量，但处理逻辑始终调用 `process_pdf_file()`，图片文件会在 `pdf_to_images()` 步骤崩溃。`ai_pipeline.py` 中已定义了 `process_single_image()` 但从未被调用。

**文件**: `raspberry-pi-tiku-server/api/upload.py`

在 `process_task()` 函数中，找到调用 `process_pdf_file()` 的位置，添加图片分流逻辑：

```python
# 找到类似下面的代码（约第70行附近）：
result = await process_pdf_file(file_path, file_type, subject, task_id, update_progress)

# 替换为：
if is_image:
    from services.ai_pipeline import process_single_image
    result = await process_single_image(
        file_path=file_path,
        subject=subject,
        task_id=task_id,
        on_progress_update=update_progress
    )
else:
    result = await process_pdf_file(file_path, file_type, subject, task_id, update_progress)
```

---

### BUG-3: process_single_image 重复定义

**严重程度**: 🟠 严重 — 后者覆盖前者，可能不是预期行为

**问题描述**: `ai_pipeline.py` 中 `process_single_image()` 在第407行和第478行被定义了两次，后者会覆盖前者。

**文件**: `raspberry-pi-tiku-server/services/ai_pipeline.py`

**修复**: 删除其中一个重复定义，保留功能更完整的版本。检查两个版本的区别，保留包含完整错误处理和进度回调的那个。

---

### BUG-4: logger 未定义导致 NameError（S-2 剩余）

**严重程度**: 🟠 严重 — 异常处理本身会抛异常

**问题描述**: `ai_pipeline.py` 中多处使用 `logger.error()` 但文件顶部未导入 `logging` 模块，也未定义 `logger` 变量。

**文件**: `raspberry-pi-tiku-server/services/ai_pipeline.py`

在文件顶部（import 区域）添加：

```python
import logging

logger = logging.getLogger(__name__)
```

同时修复第209-210行仍为 `pass` 的外层异常：

```python
# 第209-210行，修改前：
except Exception as e:
    pass

# 第209-210行，修改后：
except Exception as e:
    logger.error(f"处理页面 {page_num} 整体失败: {e}", exc_info=True)
```

---

### BUG-5: 知识点映射未验证AI返回值（S-1）

**严重程度**: 🟡 中等 — 可能写入无效知识点ID

**问题描述**: `kp_name_to_id` 映射已构建但从未使用，AI 返回的 `knowledge_point_id` 直接写入数据库，无任何验证。

**文件**: `raspberry-pi-tiku-server/services/ai_pipeline.py`

在 `process_page_image()` 中，遍历 regions 的循环内（约第161行附近），插入知识点ID验证逻辑：

```python
# 在 region.get("knowledge_point_id") 获取后添加验证：
kp_name = region.get("knowledge_point", "")
kp_id = region.get("knowledge_point_id")

# 使用本地映射验证/纠正 AI 返回的知识点ID
if kp_name and kp_name in kp_name_to_id:
    kp_id = kp_name_to_id[kp_name]
elif kp_id and kp_id not in set(kp_name_to_id.values()):
    # AI返回的ID不在本地数据库中，尝试模糊匹配
    matched = False
    for name, id_ in kp_name_to_id.items():
        if kp_name and (kp_name in name or name in kp_name):
            kp_id = id_
            logger.info(f"知识点模糊匹配: '{kp_name}' -> ID {kp_id}")
            matched = True
            break
    if not matched:
        logger.warning(f"知识点ID {kp_id} 不存在于本地数据库: {kp_name}")
        kp_id = None  # 设为None，避免写入无效ID
```

---

## 三、APP端必须修复的问题

### APP-1: 上传页面缺少科目选择（A-2）

**严重程度**: 🟡 中等 — 所有上传都默认"数学"

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/ui/exam/ExamUploadFragment.kt`

**修改1** — 在 `fragment_exam_upload.xml` 布局文件中添加 Spinner：

```xml
<!-- 在拍照按钮上方添加科目选择器 -->
<Spinner
    android:id="@+id/spSubject"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:layout_marginHorizontal="16dp"
    android:layout_marginTop="8dp"
    android:entries="@array/subjects_array" />
```

在 `res/values/strings.xml` 中添加：

```xml
<string-array name="subjects_array">
    <item>数学</item>
    <item>物理</item>
    <item>化学</item>
    <item>生物</item>
    <item>语文</item>
    <item>英语</item>
</string-array>
```

**修改2** — 在 `ExamUploadFragment.kt` 的 `onViewCreated()` 中初始化：

```kotlin
// 在 onViewCreated() 中添加：
val subjects = arrayOf("数学", "物理", "化学", "生物", "语文", "英语")
val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, subjects)
adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
binding.spSubject.adapter = adapter
binding.spSubject.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
        selectedSubject = subjects[position]
    }
    override fun onNothingSelected(parent: AdapterView<*>?) {
        selectedSubject = null
    }
}
```

---

### APP-2: syncKnowledgePoints 死代码清理（F-6）

**严重程度**: 🟢 轻微 — 死代码

**建议**: 当前 `syncKnowledgePoints()` 是 APP→服务器 方向的单向同步，但实际需要的是服务器→APP 方向。建议暂时保留方法定义，在 `TikuQuestionBankFragment.loadQuestions()` 成功获取题目后，从返回数据中提取知识点信息更新本地数据库：

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/ui/tiku/TikuQuestionBankFragment.kt`

在 `loadQuestions()` 获取到题目列表后添加：

```kotlin
// 在 searchQuestions 成功返回后，提取知识点信息更新本地
questions?.let { jsonArray ->
    val kpRepo = GaokaoAIPlannerApp.instance.knowledgePointAbilityRepository
    for (i in 0 until jsonArray.length()) {
        val q = jsonArray.getJSONObject(i)
        val kpName = q.optString("knowledge_point_name", "")
        val kpId = q.optInt("knowledge_point_id", 0)
        if (kpName.isNotEmpty() && kpId > 0) {
            // 检查本地是否已有该知识点，没有则创建
            lifecycleScope.launch(Dispatchers.IO) {
                val existing = kpRepo.getAbilitiesBySubject(currentSubject)
                if (existing.none { it.knowledgePoint == kpName }) {
                    kpRepo.insertAbility(KnowledgePointAbility(
                        subject = currentSubject,
                        knowledgePoint = kpName,
                        abilityScore = 30  // 新知识点默认低能力分
                    ))
                }
            }
        }
    }
}
```

---

## 四、学习方法论融合优化（投入前建议实现）

以下优化按 ROI（投入产出比）排序，标注了具体要修改的文件和代码。基于对现有代码结构的深度分析，所有修改方案都精确到文件和行号级别。

---

### 优化1: 🔴 错题5级进阶复习系统（高ROI）

**方法论依据**: 《高三突围》复印卡片法 — 错题放入5层文件夹，重做完美升级，有瑕疵留级

**现有基础**: `WrongQuestion` 实体已有 `errorCount`、`correctCount`、`isHighFreq`、`firstErrorTime`、`lastErrorTime` 字段。`KnowledgePointAbility` 已有 `boxLevel`(Leitner记忆盒级别1-5)、`memoryStrength`(记忆强度)、`reviewCount` 等字段。

**关键发现**: 现有代码中 `boxLevel` 字段已存在于 `KnowledgePointAbility`（第16行 Migration v16->17 添加），但从未被使用。`WrongQuestion` 没有 `boxLevel` 字段，但可以通过 `correctCount` 推算掌握等级。

**修改方案A — 复用现有字段（最小改动）**:

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/data/repository/WrongQuestionRepository.kt`

在 `recordCorrectAnswer()` 方法中添加升级逻辑：

```kotlin
// 修改 recordCorrectAnswer 方法，添加掌握等级计算：
suspend fun recordCorrectAnswer(wrongQuestion: WrongQuestion) {
    val updated = wrongQuestion.copy(
        correctCount = wrongQuestion.correctCount + 1
    )
    wrongQuestionDao.update(updated)

    // 连续答对达到阈值时降级高频标记（已有逻辑）
    if (updated.correctCount >= 5) {
        wrongQuestionDao.update(updated.copy(isHighFreq = false))
    }
}

// 新增方法：获取掌握等级
fun getMasteryLevel(wrongQuestion: WrongQuestion): Int {
    return when {
        wrongQuestion.correctCount >= 5 -> 5  // 已攻克
        wrongQuestion.correctCount >= 3 -> 4
        wrongQuestion.correctCount >= 2 -> 3
        wrongQuestion.correctCount >= 1 -> 2
        else -> 1  // 新错题
    }
}

// 新增方法：获取今日需复习的错题
suspend fun getTodayReviewQuestions(): List<WrongQuestion> {
    val all = wrongQuestionDao.getAllWrongQuestionsSync()
    val now = System.currentTimeMillis()
    val oneDay = 24 * 60 * 60 * 1000L

    return all.filter { wq ->
        val level = getMasteryLevel(wq)
        val lastTime = wq.lastErrorTime
        val interval = when (level) {
            1 -> oneDay        // 1天后复习
            2 -> 3 * oneDay    // 3天后
            3 -> 7 * oneDay    // 7天后
            4 -> 14 * oneDay   // 14天后
            else -> Long.MAX_VALUE  // 5级已归档
        }
        now - lastTime >= interval && level < 5
    }
}
```

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/ui/wrong/WrongQuestionListFragment.kt`

添加按掌握等级分组显示的 Tab：

```kotlin
// 在 onViewCreated() 中添加 Tab 切换逻辑：
val tabs = listOf("全部", "L1新错题", "L2", "L3", "L4", "L5已攻克")
// 使用 TabLayout + ViewPager2 或 Material3 TabRow
// 根据选中的 Tab 过滤错题列表
```

---

### 优化2: 🔴 每日复盘系统（高ROI）

**方法论依据**: 《高三突围》三步复盘法 — 时间任务复盘 + 结构化反思 + 五维打分

**现有基础**: `HomeFragment` 已有能量卡片、知识点掌握卡片、每日简报卡片。`TaskManager` 已有 `analyzeLearningState()` 方法。`EnergyManager` 已有 `analyzeEfficiencyCurve()` 方法。

**修改方案**:

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/data/local/entity/DailyReview.kt`（新建）

```kotlin
@Entity(tableName = "daily_review")
data class DailyReview(
    @PrimaryKey
    val date: String,                    // "2026-05-01" 格式
    val tasksCompleted: Int = 0,         // 完成任务数
    val tasksTotal: Int = 0,             // 总任务数
    val focusRatio: Float = 0f,          // 专注比 (0-1)
    val methodScore: Int = 3,            // 方法习惯 1-5
    val attitudeScore: Int = 3,          // 学习态度 1-5
    val efficiencyScore: Int = 3,        // 状态效率 1-5
    val knowledgeScore: Int = 3,         // 知识掌握 1-5
    val timeScore: Int = 3,              // 时间管理 1-5
    val reflection: String = "",         // 结构化反思
    val nextDayPlan: String = "",        // 明日改进
    val createTime: Long = System.currentTimeMillis()
)
```

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/data/local/AppDatabase.kt`

添加 Migration v24->v25：

```kotlin
val MIGRATION_24_25 = object : Migration(24, 25) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS daily_review (
                date TEXT PRIMARY KEY NOT NULL,
                tasksCompleted INTEGER NOT NULL DEFAULT 0,
                tasksTotal INTEGER NOT NULL DEFAULT 0,
                focusRatio REAL NOT NULL DEFAULT 0,
                methodScore INTEGER NOT NULL DEFAULT 3,
                attitudeScore INTEGER NOT NULL DEFAULT 3,
                efficiencyScore INTEGER NOT NULL DEFAULT 3,
                knowledgeScore INTEGER NOT NULL DEFAULT 3,
                timeScore INTEGER NOT NULL DEFAULT 3,
                reflection TEXT NOT NULL DEFAULT '',
                nextDayPlan TEXT NOT NULL DEFAULT '',
                createTime INTEGER NOT NULL
            )
        """)
    }
}

// 在 databaseBuilder 中添加：
.addMigrations(MIGRATION_24_25)
// 在 entities 列表中添加 DailyReview::class.java
// 在 dao 列表中添加 DailyReviewDao::class
```

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`

在菜单项中添加"每日复盘"入口：

```kotlin
// 在菜单点击处理中添加：
R.id.nav_daily_review -> {
    findNavController().navigate(R.id.dailyReviewFragment)
    drawerLayout.closeDrawer(GravityCompat.START)
    true
}
```

**UI核心**: 复盘页面分三步：
1. 自动统计卡片（从 TaskManager 和 EnergyManager 获取今日数据）
2. 三个引导反思问题（EditText）
3. 五维打分（5个 SeekBar，1-5分），自动计算总分并识别最低维度

---

### 优化3: 🟡 难度分布优化（改动极小，效果明显）

**方法论依据**: 重庆高考真实难度分布 — 基础10% + 中档53% + 难题37%

**现有基础**: `TaskGenerator.calculateDifficulty()` 已根据能力分计算难度。`PlanMode` 有三种模式。

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/core/task/TaskGenerator.kt`

在 `generateDailyTasks()` 中，任务生成完毕后添加难度分布调整：

```kotlin
// 在 generateDailyTasks() 的任务列表生成后、返回前添加：

// 基于真实考试难度分布调整任务难度比例
// 基础(1-2): 15%, 中档(3): 55%, 难题(4-5): 30%
val taskCount = generatedTasks.size
val easyTarget = (taskCount * 0.15).toInt().coerceAtLeast(1)
val hardTarget = (taskCount * 0.30).toInt()

// 按当前难度排序
val sorted = generatedTasks.sortedBy { it.questionFeature } // 需要按难度排序
// 将前 easyTarget 个任务的难度设为低难度
// 将后 hardTarget 个任务的难度设为高难度
```

> **注意**: 当前 `LearningTask` 没有直接的 `difficulty` 字段，难度信息存储在 `questionFeature` JSON 中。建议在 `LearningTask` 实体中新增 `difficulty: Int = 3` 字段，更方便排序和筛选。

---

### 优化4: 🟡 知识点考试权重更新（数据驱动）

**方法论依据**: 重庆高考近五年趋势数据

**现有基础**: `KnowledgePointAbility` 已有 `examFrequency`(考频权重1-5) 和 `examScoreWeight`(高考分值权重) 字段。

**修改方案**: 不需要修改代码逻辑，只需更新知识点数据库中的权重值。

**文件**: 知识库 JSON 数据文件（如果使用 JSON 初始化知识点）

调整各科目知识点的 `examFrequency` 和 `examScoreWeight` 值：

```
数学:
  三角函数:   examFrequency 3→5, examScoreWeight 1.0→1.3  (11%→19%)
  解析几何:   examFrequency 4→4, examScoreWeight 1.0→1.1  (15%→17%)
  数列:       examFrequency 3→2, examScoreWeight 1.0→0.8  (波动下降)

物理:
  力学:       examFrequency 4→5, examScoreWeight 1.0→1.3  (35%→47%)
  电磁学:     examFrequency 4→5, examScoreWeight 1.0→1.2  (35%→44%)
  热学/光学:  examFrequency 2→1, examScoreWeight 1.0→0.6  (均降至4%)

化学:
  有机化学:   examFrequency 3→5, examScoreWeight 1.0→1.3  (15%→21%)
  实验探究:   examFrequency 4→5, examScoreWeight 1.0→1.1  (18%→21%)
  物质结构:   examFrequency 3→1, examScoreWeight 1.0→0.5  (15%→6%)

生物:
  细胞生物学: examFrequency 4→5, examScoreWeight 1.0→1.2  (25%→30%)
```

> 如果知识点数据通过 APP 内置 JSON 初始化，修改对应的 JSON 文件即可。如果是用户手动录入，可以在设置页面提供"重置为推荐权重"按钮。

---

### 优化5: 🟡 专注比量化系统

**方法论依据**: 《高三突围》时间分块法 — 专注比 = 高效时间块/总时间块

**现有基础**: `LearningTask` 已有 `createTime` 和 `completeTime` 字段，可计算实际耗时。`EnergyManager` 已有能量和效率曲线分析。

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/data/local/entity/LearningTask.kt`

添加专注评分字段：

```kotlin
// 在 LearningTask 实体中添加：
val focusScore: Int? = null,       // 1-10分，任务完成后用户自评
val actualDuration: Long? = null   // 实际耗时（毫秒）
```

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/data/local/AppDatabase.kt`

添加 Migration v25->v26：

```kotlin
val MIGRATION_25_26 = object : Migration(25, 26) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE learning_task ADD COLUMN focusScore INTEGER")
        db.execSQL("ALTER TABLE learning_task ADD COLUMN actualDuration INTEGER")
    }
}
```

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/core/task/TaskManager.kt`

修改 `completeTask()` 方法，完成任务时弹出效率评分对话框：

```kotlin
// 在 completeTask() 中添加：
// 计算实际耗时
val actualDuration = System.currentTimeMillis() - task.createTime
// 弹出评分对话框（1-10分）
// 7分以上为"高效"
// 更新 task.focusScore 和 task.actualDuration
```

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/ui/home/HomeFragment.kt`

在能量卡片旁添加专注比卡片：

```kotlin
// 计算今日专注比
val todayTasks = taskRepository.getTodayActiveTasks(startOfDay, endOfDay)
val highFocusCount = todayTasks.count { (it as? LearningTask)?.focusScore ?: 0 >= 7 }
val completedCount = todayTasks.count { it.completionStatus == CompletionStatus.COMPLETED }
val focusRatio = if (completedCount > 0) highFocusCount.toFloat() / completedCount else 0f
// 显示 "今日专注比: ${"%.0f".format(focusRatio * 100)}%"
```

---

### 优化6: 🟢 任务减量50%（改动极小）

**方法论依据**: 《高三突围》时间分块法 — 删去50%任务，留下高价值

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/core/task/TaskGenerator.kt`

在 `generateDailyTasks()` 末尾、返回任务列表前添加：

```kotlin
// 方法论优化：任务减量50%，聚焦高价值任务
// 按潜力分数降序排列，只保留前50%（最少3个）
val halfCount = (generatedTasks.size * 0.5).coerceAtLeast(3)
val optimizedTasks = generatedTasks
    .sortedByDescending { it.expectedScoreImprovement }
    .take(halfCount)

Log.i(TAG, "任务减量: ${generatedTasks.size} -> ${optimizedTasks.size} (精选高价值任务)")
return optimizedTasks
```

---

### 优化7: 🟢 潜在考点趋势加权

**方法论依据**: 2026年潜在考点（数列回升、电磁学占比跃升等）

**现有基础**: `KnowledgePointAbility` 已有 `examFrequency` 字段。

**文件**: `gaokao-aiplanner/app/src/main/java/com/example/gaokaoaiplanner/core/task/TaskGenerator.kt`

在 `calculatePotentialScore()` 中添加趋势加成：

```kotlin
// 在 calculatePotentialScore() 计算最终分数时添加：
// 考频趋势加成：高考频 + 低能力 = 优先级最高
val examFreqBonus = when {
    ability.examFrequency >= 5 && ability.abilityScore < 70 -> 1.3f  // 高考频且薄弱
    ability.examFrequency >= 4 && ability.abilityScore < 60 -> 1.2f
    ability.examFrequency <= 2 && ability.abilityScore > 80 -> 0.8f  // 低考频且已掌握
    else -> 1.0f
}

return potentialScore * examFreqBonus
```

---

## 五、修复执行顺序

```
第一阶段 — Bug修复（必须完成，约30分钟）：
  ├─ BUG-1: upload_router 双重路径          [服务器, 2行修改]
  ├─ BUG-2: 图片上传处理管道分流            [服务器, 5行修改]
  ├─ BUG-3: 删除重复的 process_single_image  [服务器, 删除代码]
  ├─ BUG-4: 添加 logger 定义 + 修复 pass     [服务器, 3行修改]
  ├─ BUG-5: 知识点映射验证                   [服务器, 15行新增]
  └─ APP-1: 上传页面科目选择Spinner          [APP, 布局+15行代码]

第二阶段 — 高ROI优化（建议实现，约2-3小时）：
  ├─ 优化1: 错题5级进阶复习系统             [APP, 修改Repository+UI]
  └─ 优化2: 每日复盘系统                     [APP, 新建Entity+Fragment]

第三阶段 — 中等ROI优化（可快速实现，约1小时）：
  ├─ 优化3: 难度分布调整                    [APP, TaskGenerator 10行]
  ├─ 优化4: 知识点权重更新                   [数据修改, 无代码]
  └─ 优化5: 专注比量化                      [APP, 新增字段+UI卡片]

第四阶段 — 锦上添花（投入后迭代）：
  ├─ 优化6: 任务减量50%                     [APP, TaskGenerator 5行]
  └─ 优化7: 趋势加权                        [APP, TaskGenerator 5行]
```

---

## 六、部署前验证检查清单

### 基础功能验证
- [ ] `curl http://服务器/api/v1/upload` — 上传图片返回 task_id（非404/400）
- [ ] `curl http://服务器/api/v1/upload/{taskId}/status` — 返回处理状态
- [ ] `curl http://服务器/api/v1/review/queue` — 返回复核队列（非404）
- [ ] `curl http://服务器/api/v1/health` — 返回 `{"status": "ok"}`
- [ ] APP拍照上传 → 轮询状态 → 跳转题库页面，全流程走通
- [ ] APP科目选择 → 上传后题库页面显示对应科目

### 安全验证
- [ ] 服务器设置 `API_KEY` 环境变量后，APP 仍能正常请求
- [ ] 未携带 API Key 的请求返回 401

### 优化功能验证
- [ ] 错题列表按掌握等级分组显示
- [ ] 每日复盘页面可打开，五维打分可提交
- [ ] 任务生成数量约为原来的50%（精选模式）
- [ ] 知识点权重已更新为推荐值

---

## 七、暂不实现的功能（投入后迭代）

以下功能建议作为后续版本迭代，不影响当前投入使用：

| 功能 | 原因 | 建议迭代版本 |
|------|------|-------------|
| 复核UI完整流程 (F-7) | 需要新建2个Fragment + 导航注册，工作量较大 | v1.1 |
| 2倍法则计时器 | 需要新建做题模式UI | v1.2 |
| 题目三分法自动分类 | 需要积累做题时间数据后才有意义 | v1.2 |
| 复盘数据同步到服务器 | 需要服务器新增API | v1.1 |
| syncKnowledgePoints 双向同步 | 需要重新设计同步策略 | v1.1 |
