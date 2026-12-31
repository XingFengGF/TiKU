# 高考AI学习计划师 (Gaokao AI Planner)

<div align="center">

![Platform](https://img.shields.io/badge/platform-Android-blue.svg)
![API](https://img.shields.io/badge/min%20API-24-green.svg)
![Kotlin](https://img.shields.io/badge/kotlin-1.9.22-purple.svg)
![Status](https://img.shields.io/badge/status-private-red.svg)

**专为高考学生设计的智能学习规划助手**

[功能特性](#-功能特性) • [技术架构](#-技术架构) • [快速开始](#-快速开始) • [开发指南](#-开发指南)

</div>

---

## 📖 项目简介

高考AI学习计划师是一款基于Android平台的智能学习管理应用，采用**iOS极简设计风格**，通过AI技术和科学算法帮助高三学生：

- 🎯 **精准定位薄弱知识点** - 基于IRT模型和艾宾浩斯遗忘曲线
- 📊 **智能生成学习计划** - 三档模式动态调整任务量
- 💪 **能量管理系统** - 避免过度学习，保持最佳状态
- 🔮 **高考分数预测** - 基于能力分的线性回归模型
- 📸 **试卷智能识别** - 多模态AI自动分析错题

> **核心理念**: 只做学习规划，不介入解题，不生成习题

---

## ✨ 功能特性

### 🏠 首页模块
- **高考倒计时** - 精确到秒的实时倒计时
- **能量环显示** - 可视化学习能量值(0-100)
- **智能励志语** - 基于场景和能量的个性化激励
- **每日简报** - AI生成的学习总结和建议

### 📋 计划模块
- **三档计划模式**
  - 🔥 极限提分: 8-12个任务/天
  - ⚖️ 均衡稳步: 5-8个任务/天
  - 🌱 轻松保基: 3-5个任务/天
- **智能熔断** - 低能量/低效率时自动减负
- **任务左滑跳过** - 灵活调整学习计划

### 📊 统计模块
- **能力趋势图** - 30天能力分变化折线图
- **分科雷达图** - 五维学科能力分析
- **知识点掌握分布** - 柱状图展示强弱项
- **错题统计分析** - 错误类型饼图

### ⚙️ 设置模块
- **API配置** - 支持智谱GLM、百度文心等多厂商
- **主题切换** - 浅色/深色/跟随系统
- **本地AI模型** - 离线推理支持(ONNX Runtime)
- **数据管理** - 导出/导入/清除数据

### 📈 能力分析
- **总体能力评估** - 7级评定(卓越→需努力)
- **高考分数预测** - 线性模型预测总分
- **分科能力卡片** - 5科目独立展示
- **知识点详情** - 星级评分+状态标识

### 📸 试卷识别
- **拍照/相册导入** - 支持多种图片格式
- **智能压缩** - 自动优化图片大小(<800KB)
- **两阶段AI分析**
  - 阶段1: OCR文本提取
  - 阶段2: 结构化JSON解析
- **自动入库** - 更新能力分、生成错题、推荐任务

---

## 🏗️ 技术架构

### 架构图

```
┌─────────────────────────────────────┐
│         UI Layer (Jetpack)          │
│  Home | Plan | Stats | Settings     │
└──────────────┬──────────────────────┘
               │ ViewModel + LiveData
┌──────────────▼──────────────────────┐
│      Business Logic Layer           │
│  AI | Calculator | Task | Energy    │
└──────────────┬──────────────────────┘
               │ Repository Pattern
┌──────────────▼──────────────────────┐
│        Data Layer (Room)            │
│   6 Tables | 6 DAOs | 6 Repos      │
└─────────────────────────────────────┘
```

### 核心技术栈

| 类别 | 技术 | 版本 |
|------|------|------|
| **语言** | Kotlin | 1.9.22 |
| **架构** | MVVM + Repository | - |
| **数据库** | Room | 2.6.1 |
| **异步** | Coroutines + Flow | 1.7.3 |
| **UI** | Android Jetpack | - |
| **导航** | Navigation Component | 2.7.6 |
| **网络** | OkHttp + Retrofit | 4.12.0 / 2.9.0 |
| **图表** | MPAndroidChart | v3.1.0 |
| **动画** | Lottie | 6.4.0 |
| **本地AI** | ONNX Runtime | 1.18.0 |
| **后台任务** | WorkManager | 2.9.0 |

### 设计模式

- **MVVM**: 分离视图和业务逻辑
- **Repository**: 统一数据访问接口
- **Singleton**: AI调度器、能量管理器
- **Strategy**: 三档计划模式切换
- **Observer**: LiveData响应式更新
- **Factory**: Prompt构造器

---

## 🗄️ 数据库设计

### 核心表结构

#### 1. knowledge_point_ability (知识点能力分)
```sql
id, subject, knowledgePoint, abilityScore(0-100), 
correctRate, timeDecayFactor, examFrequency(1-5), updateTime
```

#### 2. learning_task (学习任务)
```sql
id, knowledgePointId, taskType, completionStatus, 
completionRate, expectedScoreImprovement, createTime
```

#### 3. wrong_question (错题库)
```sql
id, examPoint, errorType, errorCount, questionFeature, 
inputMethod, isHighFreq, firstErrorTime, lastErrorTime
```

#### 4. exam_record (试卷记录)
```sql
id, imagePath, multimodalResult, judgmentResult, 
relatedKnowledgePoints, uploadTime
```

#### 5. system_config (系统配置)
```sql
id, apiProvider, textModel, imageModel, apiKey, 
gaokaoDate, uiMode, dailyTaskLimit
```

#### 6. energy_log (能量日志)
```sql
id, timestamp, energyValue(0-100), triggerReason, taskCompletionRate
```

---

## 🧮 核心算法

### 1. 能力分计算 (IRT模型)

**答对题目:**
```kotlin
能力提升 = 2 × (1 + 正确率)
新正确率 = 原正确率 + (1 - 原正确率) × 0.15
衰减因子 *= 0.98  // 更稳定
```

**答错题目:**
```kotlin
能力下降 = 1 × (1.5 - 正确率)
新正确率 = 原正确率 × 0.80
衰减因子 += 0.05  // 更不稳定
```

### 2. 时间衰减 (艾宾浩斯遗忘曲线)

```kotlin
// 每7天衰减10%，指数衰减
新分数 = 原分数 × 0.9^n  // n为完整周期数
```

### 3. 能量管理

| 事件 | 能量变化 |
|------|----------|
| 完成任务(100%) | +10 |
| 跳过任务 | -15 |
| 每日衰减 | -5 |
| 能量恢复(<15) | +20 |
| 能量恢复(<30) | +15 |
| 能量恢复(<50) | +10 |

### 4. 高考分数预测

```kotlin
预测分 = 600 + (平均能力分 - 50) × 3
```

### 5. 任务生成算法

```kotlin
1. 筛选薄弱知识点 (能力分 < 60)
2. 按考频加权排序 (考频权重70%)
3. 根据模式选择数量 (3-12个)
4. 生成WEAKNESS_IMPROVEMENT任务
```

---

## 🚀 快速开始

### 环境要求

- **Android Studio**: Hedgehog (2023.1.1) 或更高
- **JDK**: 17
- **Gradle**: 8.3.0
- **Min SDK**: 24 (Android 7.0)
- **Target SDK**: 34 (Android 14)

### 安装步骤

1. **克隆仓库**
```bash
git clone https://github.com/yourusername/gaokao-aiplanner.git
cd gaokao-aiplanner
```

2. **配置API密钥** (可选)
```kotlin
// app/src/main/java/.../SettingsFragment.kt
// 或在应用内设置页面配置
apiProvider = "智谱GLM"
apiKey = "your-api-key-here"
```

3. **构建项目**
```bash
./gradlew build
```

4. **运行应用**
```bash
./gradlew installDebug
```

### 首次使用

1. 打开应用，查看高考倒计时
2. (可选) 在设置页配置API密钥
3. 点击首页"拍照识别"上传第一张试卷
4. 等待AI分析(3-5秒)
5. 查看生成的任务和错题
6. 开始今日学习计划

---

## 📁 项目结构

```
app/src/main/java/com/example/gaokaoaiplanner/
├── core/                      # 核心业务逻辑
│   ├── ai/                    # AI相关
│   │   ├── AIDispatcher.kt   # AI请求调度
│   │   ├── PromptBuilder.kt  # Prompt构造
│   │   └── SceneTrigger.kt   # 场景触发器
│   ├── calculator/            # 计算引擎
│   │   └── AbilityCalculator.kt  # 统一计算器
│   ├── task/                  # 任务管理
│   │   ├── TaskGenerator.kt  # 任务生成
│   │   └── TaskManager.kt    # 任务调度
│   ├── energy/                # 能量管理
│   │   └── EnergyManager.kt  # 能量中心
│   ├── time/                  # 时间管理
│   │   └── TimeManager.kt    # 倒计时工具
│   └── ocr/                   # 试卷识别
│       └── ExamAnalyzer.kt   # 试卷分析器
├── data/                      # 数据层
│   ├── local/                 # 本地数据
│   │   ├── AppDatabase.kt    # 数据库配置
│   │   ├── entity/           # 实体类(6个)
│   │   └── dao/              # DAO接口(6个)
│   └── repository/           # 仓库(6个)
├── ui/                        # UI层
│   ├── MainActivity.kt       # 主活动
│   ├── home/                 # 首页
│   ├── plan/                 # 计划页
│   ├── stats/                # 统计页
│   ├── settings/             # 设置页
│   └── analysis/             # 能力分析页
├── model/                     # 数据模型
└── GaokaoAIPlannerApp.kt     # Application类
```

---

## 🔧 开发指南

### 代码规范

#### 命名约定
- **类名**: PascalCase (`AbilityCalculator`)
- **函数/变量**: camelCase (`calculateAbilityAfterAnswer`)
- **常量**: UPPER_SNAKE_CASE (`MAX_SCORE`)
- **包名**: lowercase (`core.calculator`)

#### 注释规范
```kotlin
/**
 * 根据答题正误更新知识点能力分
 * @param currentScore 当前能力分 (0-100)
 * @param isCorrect 本次答题是否正确
 * @return 更新结果
 */
fun calculateAbilityAfterAnswer(...): AbilityUpdateResult
```

### 添加新功能

1. **数据层**: 在`data/local/entity`创建Entity，在`dao`添加DAO方法
2. **Repository**: 在`data/repository`实现数据访问接口
3. **业务逻辑**: 在`core`包下创建功能模块
4. **UI层**: 在`ui`包下创建Fragment和布局
5. **注册**: 在`nav_graph.xml`添加路由

### 调试技巧

#### 日志标签
```kotlin
android.util.Log.d("AIDispatcher", "消息内容")
android.util.Log.e("ExamAnalyzer", "错误信息", exception)
```

#### 数据库检查
```bash
adb shell
run-as com.example.gaokaoaiplanner
ls databases/
sqlite3 gaokao_ai_planner.db
.tables
```

#### 性能监控
- 启用StrictMode检测内存泄漏
- 使用Android Profiler分析CPU/内存
- Lottie动画性能监控已集成

---

## 🧪 测试

### 运行测试

```bash
# 单元测试
./gradlew test

# UI测试
./gradlew connectedAndroidTest

# 代码覆盖率
./gradlew jacocoTestReport
```

### 测试覆盖

- ✅ AbilityCalculator纯函数测试
- ✅ 数据库Migration测试
- ✅ UI组件Smoke测试
- ⏳ AI集成测试(Mock)
- ⏳ 端到端流程测试

---

## 📊 性能优化

### 已实现的优化

1. **图片压缩**: 超过800KB自动压缩至1024px
2. **AI缓存**: 相同请求7天内不重复调用
3. **协程并发**: 并行加载首页数据
4. **Choreographer**: 60fps流畅倒计时
5. **内存管理**: 低内存时释放ONNX模型
6. **懒加载**: RecyclerView按需加载
7. **连接池**: OkHttp自动复用HTTP连接

### 性能指标

| 指标 | 目标 | 实际 |
|------|------|------|
| 冷启动时间 | <2s | ~1.5s |
| APK大小 | <20MB | ~18MB |
| 内存占用 | <100MB | ~85MB |
| AI响应时间 | <5s | ~3s |
| 帧率 | 60fps | 58-60fps |

---

## 🔐 隐私与安全

### 数据安全

- ✅ **本地存储**: 所有数据保存在设备本地
- ✅ **无云端同步**: 不上传任何个人信息
- ✅ **API密钥加密**: SharedPreferences安全存储
- ✅ **权限最小化**: 仅请求必要权限

### 所需权限

```xml
<uses-permission android:name="android.permission.CAMERA" />
<uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE" />
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

---



## 🙏 致谢

感谢以下开源项目和技术：

- **[JetBrains](https://www.jetbrains.com/)** - Kotlin编程语言
- **[Google](https://developer.android.com/)** - Android Jetpack组件
- **[智谱AI](https://open.bigmodel.cn/)** - GLM视觉API
- **[MPAndroidChart](https://github.com/PhilJay/MPAndroidChart)** - 图表库
- **[Lottie](https://airbnb.io/lottie/)** - 动画库
- **[ONNX Runtime](https://onnxruntime.ai/)** - 本地AI推理

---

## 📞 联系方式

- **项目负责人**: 2703446109@qq.com
- **问题反馈**: 请通过邮件联系

---

## 🌟 Star History

如果这个项目对你有帮助，请给它一个⭐️ Star！

**Made with ❤️ for Gaokao Students**

© 2026 Gaokao AI Planner Team. All rights reserved.

[⬆ 返回顶部](#高考ai学习计划师-gaokao-ai-planner)
