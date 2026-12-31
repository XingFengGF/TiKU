# Tiku - 题库系统

树莓派 AI 题库系统，支持试卷管理、OCR识别、AI辅助出题、题目录入与分类。

## 功能特性

- 📄 **试卷PDF上传与解析** — 上传试卷PDF，自动解析提取题目
- 🔍 **OCR图片识别** — 支持图片中题目的OCR识别与录入
- 🤖 **AI辅助出题与解题** — 基于AI模型智能生成题目及解答
- 🏷️ **题目分类与标签管理** — 灵活的分类体系与多标签管理
- 🔎 **题库搜索与筛选** — 按科目、难度、标签等多维度检索
- ⚡ **FastAPI高性能后端** — 异步框架，响应迅速
- 🗄️ **SQLite轻量存储** — 零配置，适合树莓派部署

## 技术架构

```
Python3 + FastAPI + SQLite + OCR
```

| 组件       | 说明                  |
| ---------- | --------------------- |
| Python 3   | 运行环境              |
| FastAPI    | 高性能异步Web框架     |
| SQLite     | 轻量级嵌入式数据库    |
| OCR        | 图片文字识别引擎      |

## 快速开始

### 一键部署（树莓派）

```bash
chmod +x deploy.sh
sudo ./deploy.sh
```

部署完成后访问：`http://<树莓派IP>:8000`

### 手动部署

```bash
# 安装依赖
pip3 install -r requirements.txt

# 初始化数据库
python3 init_db.py

# 启动服务
python3 -m uvicorn main:app --host 0.0.0.0 --port 8000
```

## 服务管理

```bash
# 查看服务状态
sudo systemctl status tiku

# 停止服务
sudo systemctl stop tiku

# 重启服务
sudo systemctl restart tiku

# 查看日志
sudo journalctl -u tiku -f
```

## 端口

| 端口 | 用途     |
| ---- | -------- |
| 8000 | Web服务  |

## License

[MIT](LICENSE)
