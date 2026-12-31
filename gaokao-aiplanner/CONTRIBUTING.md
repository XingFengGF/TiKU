# 贡献指南

感谢你对高考AI学习计划师项目的关注！我们欢迎所有形式的贡献。

## 📋 目录

- [行为准则](#行为准则)
- [如何贡献](#如何贡献)
- [开发环境设置](#开发环境设置)
- [代码规范](#代码规范)
- [提交Pull Request](#提交pull-request)
- [报告Bug](#报告bug)
- [提出建议](#提出建议)

---

## 行为准则

本项目采用[Contributor Covenant](https://www.contributor-covenant.org/)行为准则。参与即表示同意遵守该准则。请尊重所有贡献者。

---

## 如何贡献

### 1. Fork仓库

点击GitHub页面右上角的"Fork"按钮，创建自己的副本。

### 2. 克隆到本地

```bash
git clone https://github.com/yourusername/gaokao-aiplanner.git
cd gaokao-aiplanner
```

### 3. 添加上游远程仓库

```bash
git remote add upstream https://github.com/original-owner/gaokao-aiplanner.git
```

### 4. 创建特性分支

```bash
git checkout -b feature/your-feature-name
# 或
git checkout -b fix/issue-description
```

**分支命名规范:**
- `feature/xxx` - 新功能
- `fix/xxx` - Bug修复
- `docs/xxx` - 文档更新
- `refactor/xxx` - 代码重构
- `test/xxx` - 测试相关

### 5. 进行开发

按照[开发环境设置](#开发环境设置)配置环境，开始编码。

### 6. 提交更改

```bash
git add .
git commit -m "feat: 添加新功能描述"
```

**Commit消息规范:**
```
类型: 简短描述

详细说明（可选）

- 具体改动1
- 具体改动2

Closes #123
```

**类型说明:**
- `feat`: 新功能
- `fix`: Bug修复
- `docs`: 文档变更
- `style`: 代码格式(不影响功能)
- `refactor`: 重构
- `test`: 测试相关
- `chore`: 构建过程或辅助工具变动

### 7. 同步上游更新

```bash
git fetch upstream
git rebase upstream/main
```

### 8. 推送分支

```bash
git push origin feature/your-feature-name
```

### 9. 提交Pull Request

在GitHub上打开Pull Request，填写清晰的描述。

---

## 开发环境设置

### 必需软件

- **Android Studio**: Hedgehog (2023.1.1) 或更高
- **JDK**: 17
- **Gradle**: 8.3.0 (项目自带wrapper)
- **Git**: 最新版本

### 快速启动

```bash
# 1. 克隆项目
git clone https://github.com/yourusername/gaokao-aiplanner.git
cd gaokao-aiplanner

# 2. 用Android Studio打开项目
# File -> Open -> 选择项目根目录

# 3. 等待Gradle同步完成

# 4. 运行应用
# 点击 Run 按钮或按 Shift+F10
```

### 验证环境

```bash
# 检查Java版本
java -version  # 应显示 JDK 17

# 检查Gradle版本
./gradlew --version  # 应显示 Gradle 8.3.0

# 运行测试
./gradlew test
```

---

## 代码规范

### Kotlin风格指南

遵循[Kotlin官方代码风格](https://kotlinlang.org/docs/coding-conventions.html)。

#### 命名约定

```kotlin
// ✅ 正确
class AbilityCalculator
fun calculateScore()
val MAX_SCORE = 100
private val _binding = MutableStateFlow<Int>()

// ❌ 错误
class ability_calculator
fun Calculate_Score()
val maxScore = 100
private val binding = MutableStateFlow<Int>()
```

#### 注释规范

```kotlin
/**
 * 根据答题正误更新知识点能力分
 * 
 * @param currentScore 当前能力分 (0-100)
 * @param isCorrect 本次答题是否正确
 * @param errorPenaltyFactor 错误惩罚系数
 * @return 更新结果
 */
fun calculateAbilityAfterAnswer(
    currentScore: Int,
    isCorrect: Boolean,
    errorPenaltyFactor: Float = 1.0f
): AbilityUpdateResult {
    // 实现细节...
}
```

#### 代码格式化

使用Android Studio内置格式化:
```
Code -> Reformat Code (Ctrl+Alt+L / Cmd+Option+L)
```

### 架构原则

1. **MVVM模式**: UI层只负责展示，业务逻辑在ViewModel
2. **Repository模式**: 数据访问统一通过Repository
3. **纯函数优先**: 计算类不依赖状态，便于测试
4. **协程异步**: 所有IO操作使用协程
5. **LiveData响应式**: UI观察LiveData自动更新

### 性能要求

- ✅ 主线程不做耗时操作
- ✅ 图片超过800KB必须压缩
- ✅ 列表使用RecyclerView + ViewHolder
- ✅ 避免内存泄漏(Activity/Fragment引用)
- ✅ Lottie动画及时释放

---

## 提交Pull Request

### PR模板

```markdown
## 描述
简要说明这个PR做了什么改动

## 相关Issue
Closes #123

## 改动类型
- [ ] Bug修复
- [ ] 新功能
- [ ] 文档更新
- [ ] 代码重构
- [ ] 性能优化

## 测试
- [ ] 已添加单元测试
- [ ] 已进行手动测试
- [ ] 所有测试通过

## 截图(如适用)
添加UI变化的截图

## 检查清单
- [ ] 代码遵循项目规范
- [ ] 添加了必要的注释
- [ ] 更新了文档
- [ ] 没有引入新的警告
- [ ] 通过了CI检查
```

### 审查流程

1. **自动化检查**: CI运行测试和lint检查
2. **代码审查**: 至少1名维护者审查
3. **反馈修改**: 根据评论修改代码
4. **合并**: 审查通过后合并到main分支

---

## 报告Bug

### Bug报告模板

```markdown
**Bug描述**
清晰简洁地描述bug是什么

**复现步骤**
1. 打开应用
2. 点击 '...'
3. 滚动到 '....'
4. 看到错误

**预期行为**
清晰描述期望发生什么

**实际行为**
清晰描述实际发生了什么

**截图**
如果适用，添加截图帮助解释问题

**设备信息:**
 - 设备: [e.g. Pixel 6]
 - OS: [e.g. Android 13]
 - 应用版本: [e.g. 1.0.0]

**日志**
```
粘贴相关logcat日志
```

**其他信息**
任何你认为有帮助的额外信息
```

### 提交位置

[GitHub Issues](https://github.com/yourusername/gaokao-aiplanner/issues)

---

## 提出建议

### 功能请求模板

```markdown
**功能描述**
清晰描述你想要的功能

**使用场景**
说明这个功能解决什么问题

**替代方案**
描述你考虑过的替代解决方案

**其他信息**
任何有助于理解的截图、mockup等
```

---

## 常见问题

### Q: 我的PR多久会被审查？
A: 通常在1-3个工作日内，复杂功能可能需要更长时间。

### Q: 我可以同时提交多个PR吗？
A: 可以，但建议每个PR专注于一个功能或修复。

### Q: 如何保持我的fork同步？
A: 定期执行:
```bash
git fetch upstream
git checkout main
git merge upstream/main
git push origin main
```

### Q: 需要签署CLA吗？
A: 目前不需要，但请确保你有权贡献代码。

---

## 资源链接

- [Kotlin官方文档](https://kotlinlang.org/docs/home.html)
- [Android开发者指南](https://developer.android.com/guide)
- [Jetpack Compose教程](https://developer.android.com/jetpack/compose)
- [Git工作流指南](https://www.atlassian.com/git/tutorials/comparing-workflows)

---

## 联系我们

如有任何问题，请:
- 创建[GitHub Issue](https://github.com/yourusername/gaokao-aiplanner/issues)
- 发送邮件至: support@gaokaoai.com

---

**感谢你的贡献！** 🎉
