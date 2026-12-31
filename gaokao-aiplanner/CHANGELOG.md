# 更新日志

所有重要变更都将在此文档中记录。

格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)，
项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

---

## [未发布]

### 新增
- 试卷智能识别功能（两阶段AI分析）
- 能量管理系统（分级恢复机制）
- 智能熔断算法（低能量自动减负）
- 本地AI模型支持（ONNX Runtime离线推理）

### 优化
- 首页数据并行加载，提升启动速度
- AI响应缓存机制（7天有效期）
- 图片自动压缩（>800KB时压缩至1024px）
- Choreographer实现60fps流畅倒计时

### 修复
- 修复Fragment销毁时的NullPointerException
- 修复AI返回非JSON格式的解析错误
- 修复网络超时问题（增加重试机制）
- 修复数据库迁移失败问题

---

## [1.0.0] - 2026-04-26

### 核心功能
- 🎯 **知识点追踪**: IRT模型 + 艾宾浩斯遗忘曲线
- 📊 **三档计划模式**: 极限提分/均衡稳步/轻松保基
- 💪 **能量管理**: 0-100能量值可视化
- 🔮 **分数预测**: 线性回归模型预测高考总分
- 📸 **试卷识别**: 多模态AI自动分析错题
- 📈 **数据统计**: 能力趋势图、雷达图、饼图

### 技术特性
- MVVM架构 + Repository模式
- Room数据库（6张表）
- Kotlin Coroutines + Flow异步处理
- MPAndroidChart图表可视化
- Lottie动画效果
- WorkManager后台任务调度

### UI设计
- iOS极简风格
- Material Design 3组件
- 浅色/深色主题切换
- 流畅的页面转场动画
- 响应式布局适配

---

## 版本说明

### 版本号规则

采用 `主版本号.次版本号.修订号` 格式：

- **主版本号**: 不兼容的API修改或重大功能更新
- **次版本号**: 向下兼容的功能性新增
- **修订号**: 向下兼容的问题修正

### 变更类型标识

- `新增`: 新功能或特性
- `优化`: 性能改进或体验优化
- `修复`: Bug修复
- `变更`: 现有功能的修改
- `废弃`: 即将移除的功能
- `移除`: 已移除的功能
- `安全`: 安全相关修复

---

## 开发路线

### v1.1.0 (计划中)
- [ ] 添加学习日历视图
- [ ] 支持多用户切换
- [ ] 增加番茄钟功能
- [ ] 优化AI Prompt模板

### v1.2.0 (计划中)
- [ ] 导出PDF学习报告
- [ ] 添加语音提醒
- [ ] 支持自定义主题色
- [ ] 集成更多AI厂商

### v2.0.0 (远期规划)
- [ ] Jetpack Compose重构UI
- [ ] 云端数据同步
- [ ] 社交分享功能
- [ ] AI个性化推荐引擎

---

## 贡献者

感谢以下贡献者:

- [@YourName](https://github.com/yourusername) - 项目创始人

[查看完整贡献者列表](https://github.com/yourusername/gaokao-aiplanner/graphs/contributors)

---

## 相关链接

- [GitHub仓库](https://github.com/yourusername/gaokao-aiplanner)
- [问题反馈](https://github.com/yourusername/gaokao-aiplanner/issues)
- [项目文档](README.md)
- [贡献指南](CONTRIBUTING.md)

---

**注意**: 
- `[未发布]` 部分包含尚未发布的变更
- 日期格式为 `YYYY-MM-DD`
- 按时间倒序排列（最新版本在前）
