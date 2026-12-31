
"""
FastAPI 主入口 (完整版)
"""

import os
from typing import List
# 注意：SUDO_PASSWORD 应通过环境变量设置，不要硬编码在代码中
import time
from dotenv import load_dotenv
from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles
from contextlib import asynccontextmanager

# 加载环境变量
load_dotenv()

# 从环境变量读取配置
CORS_ALLOWED_ORIGINS = os.getenv("CORS_ALLOWED_ORIGINS", "*")
ALLOWED_ORIGINS = CORS_ALLOWED_ORIGINS.split(",") if "," in CORS_ALLOWED_ORIGINS else [CORS_ALLOWED_ORIGINS]


@asynccontextmanager
async def lifespan(app: FastAPI):
    print("=" * 70)
    print("  📚 树莓派题库服务器 (Tiku Server)")
    print("=" * 70)
    
    from models import init_db
    init_db()
    print("  ✅ 数据库初始化")

    import asyncio
    await asyncio.sleep(3)

    try:
        import sqlite3, os, time as _time
        conn = sqlite3.connect('/mnt/ssd/tiku/database/tiku.db')
        c = conn.cursor()
        c.execute("UPDATE upload_tasks SET status='queued', progress=0, message='服务重启，等待重新处理' WHERE status='processing'")
        reset_count = c.rowcount
        conn.commit()
        if reset_count > 0:
            import logging
            logging.getLogger(__name__).info(f"服务启动: 重置了 {reset_count} 个卡住的processing任务")
        c.execute("SELECT task_id, file_path FROM upload_tasks WHERE status='queued' ORDER BY created_at")
        queued = c.fetchall()
        conn.close()
        from services.task_queue import task_queue, QueuedTask, TaskPriority
        requeued = 0
        for task_id, file_path in queued:
            if not os.path.exists(file_path):
                continue
            ext = os.path.splitext(file_path)[1].lower()
            is_image = ext in ('.jpg', '.jpeg', '.png', '.bmp', '.gif', '.webp')
            file_type = "image" if is_image else "pdf"
            priority = TaskPriority.HIGH.value if is_image else TaskPriority.NORMAL.value
            queued_task = QueuedTask(priority=priority, created_at=_time.time(), task_id=task_id, file_path=file_path, file_type=file_type, subject="", total_pages=1)
            await task_queue.submit(queued_task)
            requeued += 1
        if requeued > 0:
            import logging
            logging.getLogger(__name__).info(f"服务启动: 重新提交了 {requeued} 个排队任务")
    except Exception as e:
        import logging
        logging.getLogger(__name__).error(f"服务启动重排队列失败: {e}", exc_info=True)

    try:
        from services.ai_question_fixer import resume_interrupted_fullscan
        resumed = resume_interrupted_fullscan()
        if resumed:
            import logging
            logging.getLogger(__name__).info("服务启动: 已自动恢复中断的全库扫描任务")
    except Exception as e:
        import logging
        logging.getLogger(__name__).error(f"服务启动恢复全库扫描失败: {e}", exc_info=True)
    
    yield
    
    print("\n" + "=" * 70)
    print("  题库服务器已停止")
    print("=" * 70)


app = FastAPI(
    title="Tiku Server API",
    description="树莓派题库服务器 - 完整 REST API",
    version="1.0.0",
    lifespan=lifespan
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=ALLOWED_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


# ========== 简单的 API Key 认证中间件 ==========
API_KEY = os.getenv("API_KEY", "")  # 从环境变量读取 API Key

@app.middleware("http")
async def verify_api_key(request: Request, call_next):
    """
    简单的 API Key 验证中间件
    如果设置了 API_KEY 环境变量，则所有请求都需要携带该密钥
    """
    # 以下路径不需要认证
    exempt_paths = [
        "/docs",
        "/openapi.json",
        "/api/v1/health",
    ]
    
    # 检查是否在豁免列表中
    if request.url.path in exempt_paths:
        return await call_next(request)
    
    # 如果未设置 API_KEY，则不启用认证（向后兼容）
    if not API_KEY:
        return await call_next(request)
    
    # 获取请求中的 API Key
    api_key = request.headers.get("X-API-Key", "")
    
    # 也支持查询参数方式
    if not api_key:
        api_key = request.query_params.get("api_key", "")
    
    # 验证 API Key
    if api_key != API_KEY:
        from fastapi.responses import JSONResponse
        return JSONResponse(
            status_code=401,
            content={"detail": "无效的 API Key"}
        )
    
    return await call_next(request)

try:
    from services.image_utils import get_images_dir
    images_dir = get_images_dir()
    if os.path.exists(images_dir):
        app.mount("/images", StaticFiles(directory=images_dir), name="images")
except Exception:
    pass


# ========== API 路由整合 ==========
from api.upload import router as upload_router
from api.review import router as review_router
from api.fix_questions import router as fix_router
from fastapi import APIRouter

api_router = APIRouter(prefix="/api/v1")


# ========== 工具函数 ==========
def build_question_url(request: Request, relative_path: str) -> str:
    host = request.headers.get("host", "localhost:8000")
    scheme = request.headers.get("X-Forwarded-Proto", "http")
    if relative_path.startswith("/"):
        relative_path = relative_path[1:]
    return f"{scheme}://{host}/{relative_path}"


# ========== 健康检查 ==========
@api_router.get("/health")
async def health_check():
    """
    健康检查接口
    APP 端调用此接口验证服务器连接是否正常
    """
    import time
    from models import get_server_config
    
    # 获取服务器配置
    server_config = get_server_config()
    
    return {
        "status": "ok",
        "version": "1.0.0",
        "timestamp": int(time.time()),
        "server_url": server_config.get("internal_url", "") if server_config else "",
        "message": "题库服务器运行正常"
    }


# ========== AI 配置 ==========
@api_router.get("/ai/config")
async def get_ai_config():
    from models import get_ai_config
    config = get_ai_config()
    if config:
        api_key = config.get("api_key", "")
        if len(api_key) > 8:
            config["api_key"] = api_key[:4] + "****" + api_key[-4:]
        return config
    return {"error": "配置未找到"}


@api_router.put("/ai/config")
async def update_ai_config(request: Request):
    body = await request.json()
    from models import update_ai_config
    update_ai_config(
        provider=body.get("provider"),
        api_base_url=body.get("api_base_url"),
        api_key=body.get("api_key"),
        vision_model=body.get("vision_model"),
        text_model=body.get("text_model"),
        max_tokens=body.get("max_tokens"),
        temperature=body.get("temperature")
    )
    return {"status": "ok"}


@api_router.post("/ai/test")
async def test_ai_connection():
    from services.ai_client import test_ai_connection
    return await test_ai_connection()


# ========== 服务器配置 ==========
@api_router.get("/server/config")
async def get_server_config():
    from models import get_server_config
    return get_server_config()


@api_router.put("/server/config")
async def update_server_config(request: Request):
    body = await request.json()
    from models import update_server_config
    update_server_config(
        internal_url=body.get("internal_url"),
        public_url=body.get("public_url"),
        address_pool=body.get("address_pool"),
        use_legacy_pipeline=body.get("use_legacy_pipeline")
    )
    return {"status": "ok"}


# ========== 内网穿透配置 ==========
FRPC_CONFIG_PATH = "/opt/leqing/frpc.toml"
FRPC_SERVICE = "frpc.service"


@api_router.get("/server/frpc-config")
async def get_frpc_config():
    """获取 frp 客户端配置"""
    import os
    if not os.path.exists(FRPC_CONFIG_PATH):
        return {
            "enabled": False,
            "server_addr": "",
            "server_port": 7000,
            "token": "",
            "local_port": 80,
            "remote_port": 43743,
            "use_encryption": True,
            "use_compression": False,
            "proxy_name": "tiku-web"
        }
    
    try:
        with open(FRPC_CONFIG_PATH, "r") as f:
            content = f.read()
        
        # 解析 TOML 配置
        config = {
            "enabled": True,
            "server_addr": "",
            "server_port": 7000,
            "token": "",
            "local_port": 80,
            "remote_port": 43743,
            "use_encryption": True,
            "use_compression": False,
            "proxy_name": "tiku-web"
        }
        
        for line in content.split("\n"):
            line = line.strip()
            if line.startswith("serverAddr"):
                config["server_addr"] = line.split("=")[1].strip().strip('"')
            elif line.startswith("serverPort"):
                config["server_port"] = int(line.split("=")[1].strip())
            elif line.startswith("auth.token"):
                config["token"] = line.split("=")[1].strip().strip('"')
            elif line.startswith("localPort"):
                config["local_port"] = int(line.split("=")[1].strip())
            elif line.startswith("remotePort"):
                config["remote_port"] = int(line.split("=")[1].strip())
            elif line.startswith("name"):
                config["proxy_name"] = line.split("=")[1].strip().strip('"')
            elif "useEncryption" in line:
                config["use_encryption"] = "true" in line.lower()
            elif "useCompression" in line:
                config["use_compression"] = "true" in line.lower()
        
        return config
    except Exception as e:
        return {"error": str(e)}


@api_router.put("/server/frpc-config")
async def update_frpc_config(request: Request):
    """更新 frp 客户端配置"""
    body = await request.json()
    import os
    
    config_content = f'''serverAddr = "{body.get("server_addr", "sg-1.lcf.im")}"
serverPort = {body.get("server_port", 7000)}
auth.token = "{body.get("token", "")}"

[[proxies]]
name = "{body.get("proxy_name", "tiku-web")}"
type = "tcp"
localIP = "127.0.0.1"
localPort = {body.get("local_port", 80)}
remotePort = {body.get("remote_port", 43743)}
transport.useEncryption = {"true" if body.get("use_encryption", True) else "false"}
transport.useCompression = {"true" if body.get("use_compression", False) else "false"}
'''
    
    os.makedirs(os.path.dirname(FRPC_CONFIG_PATH), exist_ok=True)
    with open(FRPC_CONFIG_PATH, "w") as f:
        f.write(config_content)
    
    return {"status": "ok", "message": "配置已保存"}


@api_router.post("/server/frpc/restart")
async def restart_frpc():
    """重启 frp 客户端服务"""
    import subprocess
    try:
        subprocess.run(
            ["sudo", "-S", "systemctl", "restart", FRPC_SERVICE],
            input=os.getenv("SUDO_PASSWORD", "") + "\n",
            text=True,
            capture_output=True,
            timeout=10
        )
        return {"status": "ok", "message": "服务已重启"}
    except Exception as e:
        return {"status": "error", "message": str(e)}


@api_router.get("/server/frpc/status")
async def get_frpc_status():
    """获取 frp 客户端状态"""
    import subprocess
    try:
        result = subprocess.run(
            ["sudo", "-S", "systemctl", "status", FRPC_SERVICE, "--no-pager"],
            input=os.getenv("SUDO_PASSWORD", "") + "\n",
            text=True,
            capture_output=True,
            timeout=5
        )
        output = result.stdout + result.stderr
        
        is_active = "active (running)" in output
        last_logs = []
        for line in output.split("\n")[-10:]:
            if line.strip():
                last_logs.append(line.strip())
        
        return {
            "is_active": is_active,
            "logs": last_logs
        }
    except Exception as e:
        return {"is_active": False, "logs": [str(e)]}


@api_router.post("/server/frpc/enable")
async def enable_frpc():
    """启用 frp 客户端开机自启"""
    import subprocess
    try:
        subprocess.run(
            ["sudo", "-S", "systemctl", "enable", FRPC_SERVICE],
            input=os.getenv("SUDO_PASSWORD", "") + "\n",
            text=True,
            capture_output=True,
            timeout=5
        )
        subprocess.run(
            ["sudo", "-S", "systemctl", "start", FRPC_SERVICE],
            input=os.getenv("SUDO_PASSWORD", "") + "\n",
            text=True,
            capture_output=True,
            timeout=5
        )
        return {"status": "ok", "message": "服务已启用并启动"}
    except Exception as e:
        return {"status": "error", "message": str(e)}


@api_router.post("/server/frpc/disable")
async def disable_frpc():
    """禁用 frp 客户端"""
    import subprocess
    try:
        subprocess.run(
            ["sudo", "-S", "systemctl", "stop", FRPC_SERVICE],
            input=os.getenv("SUDO_PASSWORD", "") + "\n",
            text=True,
            capture_output=True,
            timeout=5
        )
        subprocess.run(
            ["sudo", "-S", "systemctl", "disable", FRPC_SERVICE],
            input=os.getenv("SUDO_PASSWORD", "") + "\n",
            text=True,
            capture_output=True,
            timeout=5
        )
        return {"status": "ok", "message": "服务已停止并禁用"}
    except Exception as e:
        return {"status": "error", "message": str(e)}



# ========== Kairo 内网穿透管理 ==========
KAIRO_CLI = "/home/post/.config/Kairo/bin/cli/kairo-cli"
FRPC_PATH = "/home/post/.config/Kairo/frpc/frpc"
KAIRO_SETTINGS = "/home/post/.config/Kairo/Settings.json"


@api_router.get("/server/kairo/status")
async def get_kairo_status():
    """获取 Kairo 内网穿透状态"""
    import subprocess
    import json
    
    # 检查进程是否运行
    try:
        result = subprocess.run(
            ["pgrep", "-f", "kairo-cli.*--proxy"],
            capture_output=True,
            text=True,
            timeout=5
        )
        is_running = result.returncode == 0
    except Exception:
        is_running = False
    
    # 读取配置信息
    config = {}
    if os.path.exists(KAIRO_SETTINGS):
        try:
            with open(KAIRO_SETTINGS, "r") as f:
                config = json.load(f)
        except Exception:
            pass
    
    # 获取隧道列表
    tunnels = []
    auth_error = False
    try:
        result = subprocess.run(
            [KAIRO_CLI, "--list", "--frpc-path", FRPC_PATH],
            capture_output=True,
            text=True,
            timeout=10
        )
        output = result.stdout
        
        # 检测认证错误
        if "401" in output or "Unauthorized" in output:
            auth_error = True
        
        # 解析隧道信息
        in_table = False
        for line in output.split("\n"):
            if "序号" in line and "ID" in line:
                in_table = True
                continue
            if in_table and line.strip() and "──" not in line and "使用以下命令" not in line:
                parts = line.split()
                if len(parts) >= 6:
                    tunnels.append({
                        "id": parts[1],
                        "name": parts[2],
                        "type": parts[3],
                        "local_address": parts[4],
                        "node": " ".join(parts[5:])
                    })
    except Exception as e:
        pass
    
    return {
        "is_running": is_running,
        "username": config.get("Username", ""),
        "user_id": config.get("ID"),
        "has_token": bool(config.get("AccessToken")) and not auth_error,
        "token_expired": auth_error,
        "tunnels": tunnels,
        "tunnel_count": len(tunnels)
    }


@api_router.post("/server/kairo/start")
async def start_kairo(request: Request):
    """启动 Kairo 内网穿透"""
    import subprocess
    
    body = await request.json()
    tunnel_ids = body.get("tunnel_ids", "all")  # "all" 或逗号分隔的 ID
    
    try:
        # 先停止已有的进程
        subprocess.run(["pkill", "-f", "kairo-cli.*--proxy"], capture_output=True)
        
        # 构建命令
        cmd = [KAIRO_CLI, "--frpc-path", FRPC_PATH]
        if tunnel_ids == "all":
            cmd.extend(["--proxy", "all"])
        else:
            cmd.extend(["--proxy", tunnel_ids])
        
        # 后台启动
        subprocess.Popen(
            cmd,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            start_new_session=True
        )
        
        return {"status": "ok", "message": "Kairo 已启动"}
    except Exception as e:
        return {"status": "error", "message": str(e)}


@api_router.post("/server/kairo/stop")
async def stop_kairo():
    """停止 Kairo 内网穿透"""
    import subprocess
    
    try:
        subprocess.run(["pkill", "-f", "kairo-cli"], capture_output=True, timeout=5)
        return {"status": "ok", "message": "Kairo 已停止"}
    except Exception as e:
        return {"status": "error", "message": str(e)}


@api_router.get("/server/kairo/oauth-url")
async def get_kairo_oauth_url():
    """获取 OAuth 授权 URL"""
    import subprocess
    
    try:
        result = subprocess.run(
            [KAIRO_CLI, "--oauth"],
            capture_output=True,
            text=True,
            timeout=10
        )
        output = result.stdout + result.stderr
        
        # 提取 URL
        url_match = None
        for line in output.split("\n"):
            if "https://dashboard.locyanfrp.cn" in line:
                url_match = line.strip()
                break
        
        if url_match:
            return {"oauth_url": url_match}
        else:
            return {"error": "无法获取授权 URL"}
    except Exception as e:
        return {"error": str(e)}


@api_router.post("/server/kairo/authenticate")
async def authenticate_kairo(request: Request):
    """使用授权码认证"""
    import subprocess
    
    body = await request.json()
    auth_code = body.get("code")
    
    if not auth_code:
        return {"status": "error", "message": "缺少授权码"}
    
    try:
        result = subprocess.run(
            [KAIRO_CLI, "--code", auth_code, "--frpc-path", FRPC_PATH],
            capture_output=True,
            text=True,
            timeout=30
        )
        output = result.stdout + result.stderr
        
        if result.returncode == 0 or "登录成功" in output:
            return {"status": "ok", "message": "认证成功", "output": output}
        else:
            return {"status": "error", "message": "认证失败", "output": output}
    except Exception as e:
        return {"status": "error", "message": str(e)}

# ========== 服务器监控 ==========
@api_router.get("/server/stats")
async def get_server_stats():
    import psutil
    import os
    from models import get_question_count, get_needs_review_count, get_active_upload_tasks

    cpu_percent = psutil.cpu_percent(interval=0.1)
    memory = psutil.virtual_memory()
    disk = psutil.disk_usage('/')

    cpu_temp = None
    try:
        temps = psutil.sensors_temperatures()
        if "cpu-thermal" in temps:
            cpu_temp = temps["cpu-thermal"][0].current
        elif "coretemp" in temps:
            cpu_temp = temps["coretemp"][0].current
    except Exception:
        pass

    # 项目磁盘空间统计
    ssd_root = os.environ.get("TIKU_SSD_ROOT", "/mnt/ssd/tiku")
    project_size = 0
    images_size = 0
    database_size = 0

    if os.path.exists(ssd_root):
        for root, dirs, files in os.walk(ssd_root):
            for file in files:
                filepath = os.path.join(root, file)
                try:
                    size = os.path.getsize(filepath)
                    project_size += size
                    rel_path = os.path.relpath(filepath, ssd_root)
                    if rel_path.startswith("images"):
                        images_size += size
                except Exception:
                    pass

    db_path = os.path.join(ssd_root, "database", "tiku.db")
    if os.path.exists(db_path):
        database_size = os.path.getsize(db_path)

    # 题目统计
    from services.question_fixer import question_fixer
    question_fixer.init_broken_db()
    broken_stats = question_fixer.get_broken_stats()

    return {
        "cpu_percent": cpu_percent,
        "memory_percent": memory.percent,
        "disk_usage_percent": round(disk.percent, 1),
        "disk_free_gb": round(disk.free / (1024**3), 1),
        "cpu_temperature": cpu_temp,
        "uptime_seconds": int(time.time() - psutil.boot_time()),
        "active_ai_tasks": 0,
        "question_count": get_question_count(),
        "needs_review_count": get_needs_review_count(),
        "active_upload_tasks_count": len(get_active_upload_tasks()),
        "project_stats": {
            "total_mb": round(project_size / (1024**2), 1),
            "images_mb": round(images_size / (1024**2), 1),
            "database_mb": round(database_size / (1024**2), 1),
            "broken_questions": broken_stats.get("total", 0)
        }
    }


@api_router.get("/server/tasks")
async def get_server_tasks():
    from models import get_active_upload_tasks
    return get_active_upload_tasks()




# ========== 题目搜索 ==========


@api_router.post("/questions/sync")
async def sync_question_from_app(request: Request):
    """
    APP端同步题目到服务器
    AI识别完成后，APP端调用此接口将题目数据同步到服务器
    """
    import uuid as uuid_module
    import logging
    logger = logging.getLogger(__name__)
    
    try:
        body = await request.json()
        
        question_uuid = body.get("uuid") or str(uuid_module.uuid4())
        subject = body.get("subject", "")
        knowledge_point_name = body.get("knowledge_point", "")
        question_type = body.get("question_type", "")
        difficulty = body.get("difficulty", 3)
        question_text = body.get("question_text", "")
        answer_text = body.get("answer_text", "")
        formulas = body.get("formulas", [])
        confidence = body.get("confidence", 0.8)
        source_file = body.get("source_file", "app_sync")
        
        from models import insert_question, get_question_by_uuid
        existing = get_question_by_uuid(question_uuid)
        
        if existing:
            from models import update_question
            update_question(
                uuid=question_uuid,
                question_text=question_text,
                answer_text=answer_text,
                knowledge_point_name=knowledge_point_name,
                question_type=question_type,
                difficulty=difficulty
            )
            logger.info(f"APP同步更新题目: {question_uuid}")
        else:
            insert_question(
                question_uuid=question_uuid,
                subject=subject,
                knowledge_point_name=knowledge_point_name,
                question_type=question_type,
                difficulty=difficulty,
                question_text=question_text,
                answer_text=answer_text,
                source_file=source_file,
                confidence=confidence,
                needs_review=0,
                question_image_path="",
                error_types=str(formulas) if formulas else "[]",
                is_complete=1
            )
            logger.info(f"APP同步新增题目: {question_uuid}")
        
        return {"status": "ok", "uuid": question_uuid}
    
    except Exception as e:
        logger.error(f"APP同步题目失败: {e}", exc_info=True)
        from fastapi.responses import JSONResponse
        return JSONResponse(status_code=500, content={"detail": str(e)})

@api_router.get("/questions/search")
async def search_questions(
    request: Request,
    subject: str = None,
    knowledge_point_id: int = None,
    question_type: str = None,
    exam_skill: str = None,
    difficulty_min: int = None,
    difficulty_max: int = None,
    exclude_uuids: str = None,
    keyword: str = None,
    needs_review: int = None,
    limit: int = 50,
    offset: int = 0
):
    exclude_list = exclude_uuids.split(",") if exclude_uuids else []
    from models import search_questions
    result_data = search_questions(
        subject=subject,
        knowledge_point_id=knowledge_point_id,
        question_type=question_type,
        exam_skill=exam_skill,
        difficulty_min=difficulty_min,
        difficulty_max=difficulty_max,
        exclude_uuids=exclude_list,
        keyword=keyword,
        needs_review=needs_review,
        limit=limit,
        offset=offset,
        return_count=True
    )
    questions = result_data.get("questions", result_data) if isinstance(result_data, dict) else result_data
    result = []
    for q in questions:
        q_dict = dict(q)
        if q_dict.get("question_image_path"):
            q_dict["question_image_url"] = build_question_url(request, q_dict["question_image_path"])
        if q_dict.get("answer_image_path"):
            q_dict["answer_image_url"] = build_question_url(request, q_dict["answer_image_path"])
        if q_dict.get("source_page_image"):
            q_dict["source_page_image_url"] = build_question_url(request, q_dict["source_page_image"])
        result.append(q_dict)
    total_count = result_data.get("total_count", len(result)) if isinstance(result_data, dict) else len(result)
    return {"questions": result, "total_count": total_count, "limit": limit, "offset": offset}


# ========== 题目删除 ==========
@api_router.delete("/questions/{uuid}")
async def delete_question(uuid: str):
    from models import delete_question
    success = delete_question(uuid)
    return {"success": success, "deleted": uuid}


@api_router.post("/questions/batch-delete")
async def batch_delete_questions(uuids: List[str]):
    from models import delete_questions_batch
    count = delete_questions_batch(uuids)
    return {"success": True, "deleted_count": count, "requested": len(uuids)}



# ========== 试卷# ========== 题目插图查询 ==========
@api_router.get("/questions/{uuid}/figures")
async def get_question_figures(uuid: str):
    """获取题目的插图列表"""
    from models import get_figures_by_question_uuid, get_question_by_uuid
    
    question = get_question_by_uuid(uuid)
    if not question:
        from fastapi.responses import JSONResponse
        return JSONResponse(status_code=404, content={"detail": "题目不存在"})
    
    figures = get_figures_by_question_uuid(uuid)
    return {"figures": [dict(f) for f in figures]}



# ========== 试卷结构模板（基于2024+高考模式）==========
EXAM_TEMPLATES = {
    "数学": {
        "description": "2024+模式: 8单选+3多选+3填空+5解答",
        "rules": [
            {"question_type": "选择题", "difficulty_min": 1, "difficulty_max": 2, "count": 8},
            {"question_type": "选择题", "difficulty_min": 2, "difficulty_max": 3, "count": 3},
            {"question_type": "填空题", "difficulty_min": 1, "difficulty_max": 3, "count": 3},
            {"question_type": "解答题", "difficulty_min": 2, "difficulty_max": 3, "count": 2},
            {"question_type": "解答题", "difficulty_min": 3, "difficulty_max": 4, "count": 2},
            {"question_type": "解答题", "difficulty_min": 4, "difficulty_max": 5, "count": 1},
        ],
        "total_max": 22,
        "difficulty_distribution": {"基础": 0.10, "中档": 0.53, "难题": 0.37}
    },
    "物理": {
        "description": "2023+模式: 全部必考，无选考",
        "rules": [
            {"question_type": "选择题", "difficulty_min": 1, "difficulty_max": 3, "count": 7},
            {"question_type": "选择题", "difficulty_min": 2, "difficulty_max": 4, "count": 3},
            {"question_type": "实验题", "difficulty_min": 2, "difficulty_max": 3, "count": 1},
            {"question_type": "解答题", "difficulty_min": 2, "difficulty_max": 4, "count": 2},
            {"question_type": "解答题", "difficulty_min": 3, "difficulty_max": 5, "count": 2},
        ],
        "total_max": 15,
        "difficulty_distribution": {"基础": 0.10, "中档": 0.53, "难题": 0.37}
    },
    "化学": {
        "description": "2023+模式: 有机化学必考",
        "rules": [
            {"question_type": "选择题", "difficulty_min": 1, "difficulty_max": 3, "count": 7},
            {"question_type": "选择题", "difficulty_min": 2, "difficulty_max": 4, "count": 3},
            {"question_type": "实验题", "difficulty_min": 2, "difficulty_max": 4, "count": 1},
            {"question_type": "工业流程题", "difficulty_min": 3, "difficulty_max": 4, "count": 1},
            {"question_type": "反应原理题", "difficulty_min": 3, "difficulty_max": 4, "count": 1},
            {"question_type": "解答题", "difficulty_min": 3, "difficulty_max": 5, "count": 2},
        ],
        "total_max": 15,
        "difficulty_distribution": {"基础": 0.10, "中档": 0.53, "难题": 0.37}
    },
    "生物": {
        "description": "2024+模式: 选择题15×3分",
        "rules": [
            {"question_type": "选择题", "difficulty_min": 1, "difficulty_max": 3, "count": 10},
            {"question_type": "选择题", "difficulty_min": 2, "difficulty_max": 4, "count": 5},
            {"question_type": "填空题", "difficulty_min": 2, "difficulty_max": 4, "count": 2},
            {"question_type": "解答题", "difficulty_min": 3, "difficulty_max": 5, "count": 3},
        ],
        "total_max": 20,
        "difficulty_distribution": {"基础": 0.10, "中档": 0.53, "难题": 0.37}
    },
    "语文": {
        "description": "标准模式",
        "rules": [
            {"question_type": "默写题", "difficulty_min": 1, "difficulty_max": 2, "count": 1},
            {"question_type": "文言文阅读", "difficulty_min": 2, "difficulty_max": 4, "count": 1},
            {"question_type": "诗词鉴赏", "difficulty_min": 2, "difficulty_max": 3, "count": 1},
            {"question_type": "现代文阅读", "difficulty_min": 2, "difficulty_max": 4, "count": 2},
            {"question_type": "语言文字运用", "difficulty_min": 2, "difficulty_max": 3, "count": 2},
            {"question_type": "作文", "difficulty_min": 3, "difficulty_max": 4, "count": 1},
        ],
        "total_max": 8,
        "difficulty_distribution": {"基础": 0.15, "中档": 0.55, "难题": 0.30}
    },
    "英语": {
        "description": "标准模式",
        "rules": [
            {"question_type": "阅读理解", "difficulty_min": 2, "difficulty_max": 4, "count": 4},
            {"question_type": "七选五", "difficulty_min": 2, "difficulty_max": 3, "count": 1},
            {"question_type": "完形填空", "difficulty_min": 2, "difficulty_max": 4, "count": 1},
            {"question_type": "语法填空", "difficulty_min": 2, "difficulty_max": 3, "count": 1},
            {"question_type": "短文改错", "difficulty_min": 2, "difficulty_max": 3, "count": 1},
            {"question_type": "应用文写作", "difficulty_min": 3, "difficulty_max": 4, "count": 1},
        ],
        "total_max": 9,
        "difficulty_distribution": {"基础": 0.15, "中档": 0.55, "难题": 0.30}
    }
}


# ========== 智能组卷 ==========
@api_router.post("/exams/generate")
async def generate_exam(request: Request):
    try:
        body = await request.json()
    except Exception as e:
        import logging
        logging.getLogger(__name__).error(f"请求体解析失败: {e}")
        return {"questions": [], "error": f"请求体解析失败: {str(e)}"}
    
    subject = body.get("subject")
    rules = body.get("rules", [])
    exclude_uuids = body.get("exclude_uuids") or []
    total_max = body.get("total_max", 100)
    use_template = body.get("use_template", False)
    
    from models import search_questions
    
    # 如果没有传入 rules 且请求使用模板，则使用预置的试卷结构
    if not rules and use_template and subject in EXAM_TEMPLATES:
        template = EXAM_TEMPLATES[subject]
        rules = template["rules"]
        total_max = template["total_max"]
        import logging
        logging.getLogger(__name__).info(f"使用{subject}试卷模板: {template['description']}")
    
    if not rules:
        rules = [{"question_type": None, "count": total_max}]
    
    all_questions = []
    used_uuids = set(exclude_uuids)
    
    for rule in rules:
        try:
            questions = search_questions(
                subject=subject,
                knowledge_point_id=rule.get("knowledge_point_id"),
                question_type=rule.get("question_type"),
                exam_skill=rule.get("exam_skill"),
                difficulty_min=rule.get("difficulty_min"),
                difficulty_max=rule.get("difficulty_max"),
                exclude_uuids=list(used_uuids),
                limit=rule.get("count", 1)
            )
            selected = questions[:rule.get("count", 1)]
            all_questions.extend(selected)
            for q in selected:
                q_uuid = q.get("uuid") or q.get("id")
                if q_uuid:
                    used_uuids.add(str(q_uuid))
            if len(all_questions) >= total_max:
                break
        except Exception as e:
            import logging
            logging.getLogger(__name__).error(f"组卷规则执行失败: {str(e)}, rule={rule}")
            continue
    
    result = []
    for q in all_questions[:total_max]:
        try:
            q_dict = dict(q)
            if q_dict.get("question_image_path"):
                q_dict["question_image_url"] = build_question_url(request, q_dict["question_image_path"])
            if q_dict.get("answer_image_path"):
                q_dict["answer_image_url"] = build_question_url(request, q_dict["answer_image_path"])
            result.append(q_dict)
        except Exception as e:
            import logging
            logging.getLogger(__name__).error(f"题目处理失败: {str(e)}")
            result.append(dict(q))
    
    total_count = len(result)

    formatted_lines = []
    for i, q in enumerate(result):
        qt = q.get("question_text", "") or ""
        at = q.get("answer_text", "") or ""
        analysis = q.get("analysis_text", "") or ""
        qtype = q.get("question_type", "") or ""
        diff = q.get("difficulty", "")
        kp = q.get("knowledge_point_name", "") or ""
        uuid_val = q.get("uuid", "")
        line = f"{i+1}. [{qtype}][难度{diff}][{kp}]"
        if qt:
            line += f"\n题目: {qt[:300]}"
        if at:
            line += f"\n答案: {at[:200]}"
        if analysis:
            line += f"\n解析: {analysis[:200]}"
        line += f"\n[UUID:{uuid_val}]"
        formatted_lines.append(line)
    formatted_text = "\n\n".join(formatted_lines)

    return {"questions": result, "total_count": total_count, "formatted_text": formatted_text}


# ========== 知识点同步 ==========
@api_router.post("/sync/knowledge_points")
async def sync_knowledge_points(request: Request):
    """
    同步知识点接口
    APP 端调用此接口上传所有知识点数据
    
    注意：APP 端发送的 knowledge_points 可能是：
    1. 直接的数组对象: [{"id": "...", ...}]
    2. JSON 字符串: "[{\"id\": \"...\", ...}]"
    """
    import logging
    import json
    logger = logging.getLogger(__name__)
    
    try:
        body = await request.json()
        knowledge_points_raw = body.get("knowledge_points", [])
        
        # 处理 APP 端发送的 JSON 字符串格式
        if isinstance(knowledge_points_raw, str):
            logger.info("检测到 knowledge_points 是字符串，尝试解析 JSON")
            try:
                knowledge_points = json.loads(knowledge_points_raw)
                logger.info(f"成功解析 JSON 字符串，得到 {len(knowledge_points)} 条知识点")
            except json.JSONDecodeError as e:
                logger.error(f"JSON 解析失败: {e}")
                from fastapi.responses import JSONResponse
                return JSONResponse(
                    status_code=400,
                    content={"detail": f"JSON 格式错误: {str(e)}"}
                )
        else:
            knowledge_points = knowledge_points_raw
        
        logger.info(f"收到知识点同步请求，共 {len(knowledge_points)} 条")
        
        from models import clear_all_knowledge_points, insert_knowledge_point
        
        # 清空旧数据
        logger.info("开始清空旧知识点数据...")
        clear_all_knowledge_points()
        logger.info("清空完成")
        
        count = 0
        
        for kp in knowledge_points:
            try:
                # 处理可能的数据类型转换
                kp_id = str(kp.get("id", ""))
                subject = str(kp.get("subject", ""))
                knowledge_point = str(kp.get("knowledge_point", ""))
                parent_id = kp.get("parent_id")
                if parent_id is not None:
                    parent_id = str(parent_id)
                level = int(kp.get("level", 1))
                sort_order = int(kp.get("sort_order", 0))
                
                insert_knowledge_point(
                    kp_id=kp_id,
                    subject=subject,
                    knowledge_point=knowledge_point,
                    parent_id=parent_id,
                    level=level,
                    sort_order=sort_order
                )
                count += 1
                
                # 处理子知识点
                for child in kp.get("children", []):
                    child_id = str(child.get("id", ""))
                    child_subject = str(child.get("subject", ""))
                    child_kp = str(child.get("knowledge_point", ""))
                    child_parent_id = child.get("parent_id")
                    if child_parent_id is not None:
                        child_parent_id = str(child_parent_id)
                    child_level = int(child.get("level", 2))
                    child_sort_order = int(child.get("sort_order", 0))
                    
                    insert_knowledge_point(
                        kp_id=child_id,
                        subject=child_subject,
                        knowledge_point=child_kp,
                        parent_id=child_parent_id,
                        level=child_level,
                        sort_order=child_sort_order
                    )
                    count += 1
                    
            except Exception as e:
                logger.error(f"插入知识点失败: ID={kp.get('id')}, 错误={type(e).__name__}: {e}", exc_info=True)
                raise
        
        logger.info(f"知识点同步完成，共插入 {count} 条")
        return {"status": "ok", "count": count}
        
    except Exception as e:
        logger.error(f"知识点同步接口异常: {type(e).__name__}: {e}", exc_info=True)
        from fastapi.responses import JSONResponse
        return JSONResponse(
            status_code=500,
            content={"detail": f"同步失败: {str(e)}"}
        )


@api_router.get("/upload/history")
async def get_upload_history(limit: int = 20):
    """获取上传历史记录"""
    import json
    
    if not os.path.exists(UPLOAD_HISTORY_FILE):
        return {"history": []}
    
    try:
        with open(UPLOAD_HISTORY_FILE, "r") as f:
            history = json.load(f)
        
        # 按时间倒序排列
        history.sort(key=lambda x: x.get("timestamp", 0), reverse=True)
        
        return {"history": history[:limit]}
    except Exception as e:
        return {"history": [], "error": str(e)}


@api_router.post("/upload/history/clear")
async def clear_upload_history():
    """清空上传历史"""
    import json
    
    try:
        if os.path.exists(UPLOAD_HISTORY_FILE):
            os.remove(UPLOAD_HISTORY_FILE)
        return {"status": "ok", "message": "历史已清空"}
    except Exception as e:
        return {"status": "error", "message": str(e)}


# ========== 注册所有路由 ==========


@app.on_event("startup")
async def requeue_stuck_tasks():
    import sqlite3, os, asyncio, time
    await asyncio.sleep(3)
    try:
        conn = sqlite3.connect('/mnt/ssd/tiku/database/tiku.db')
        c = conn.cursor()
        c.execute("UPDATE upload_tasks SET status='queued', progress=0, message='服务重启，等待重新处理' WHERE status='processing'")
        reset_count = c.rowcount
        conn.commit()
        if reset_count > 0:
            import logging
            logging.getLogger(__name__).info(f"服务启动: 重置了 {reset_count} 个卡住的processing任务")
        c.execute("SELECT task_id, file_path FROM upload_tasks WHERE status='queued' ORDER BY created_at")
        queued = c.fetchall()
        conn.close()
        from services.task_queue import task_queue, QueuedTask, TaskPriority
        requeued = 0
        for task_id, file_path in queued:
            if not os.path.exists(file_path):
                continue
            ext = os.path.splitext(file_path)[1].lower()
            is_image = ext in ('.jpg', '.jpeg', '.png', '.bmp', '.gif', '.webp')
            file_type = "image" if is_image else "pdf"
            priority = TaskPriority.HIGH.value if is_image else TaskPriority.NORMAL.value
            queued_task = QueuedTask(priority=priority, created_at=time.time(), task_id=task_id, file_path=file_path, file_type=file_type, subject="", total_pages=1)
            await task_queue.submit(queued_task)
            requeued += 1
        if requeued > 0:
            import logging
            logging.getLogger(__name__).info(f"服务启动: 重新提交了 {requeued} 个排队任务")
    except Exception as e:
        import logging
        logging.getLogger(__name__).error(f"服务启动重排队列失败: {e}", exc_info=True)

    try:
        from services.ai_question_fixer import resume_interrupted_fullscan
        resumed = resume_interrupted_fullscan()
        if resumed:
            logging.getLogger(__name__).info("服务启动: 已自动恢复中断的全库扫描任务")
    except Exception as e:
        import logging
        logging.getLogger(__name__).error(f"服务启动恢复全库扫描失败: {e}", exc_info=True)

# 将 upload_router 和 review_router 挂载到 api_router 下
api_router.include_router(upload_router, prefix="/upload", tags=["上传"])
api_router.include_router(review_router, prefix="/review", tags=["复核"])
api_router.include_router(fix_router, tags=["题目修复"])

# 队列状态API


@api_router.get("/upload/processing-progress")
async def get_processing_progress():
    import sqlite3
    conn = sqlite3.connect('/mnt/ssd/tiku/database/tiku.db')
    conn.row_factory = sqlite3.Row
    c = conn.cursor()
    c.execute("SELECT COUNT(*) FROM upload_tasks WHERE status='processing'")
    processing_count = c.fetchone()[0]
    c.execute("SELECT COUNT(*) FROM upload_tasks WHERE status='queued'")
    queued_count = c.fetchone()[0]
    c.execute("SELECT COUNT(*) FROM upload_tasks WHERE status='completed'")
    completed_count = c.fetchone()[0]
    c.execute("SELECT COUNT(*) FROM upload_tasks WHERE status='failed'")
    failed_count = c.fetchone()[0]
    c.execute("SELECT task_id, progress, message, current_page, total_pages FROM upload_tasks WHERE status='processing' ORDER BY updated_at DESC")
    active_tasks = [dict(row) for row in c.fetchall()]
    c.execute("SELECT COUNT(*) FROM questions WHERE is_deleted=0")
    total_questions = c.fetchone()[0]
    c.execute("SELECT COUNT(*) FROM questions WHERE needs_review=1 AND is_deleted=0")
    needs_review = c.fetchone()[0]
    conn.close()
    return {
        "processing": processing_count,
        "queued": queued_count,
        "completed": completed_count,
        "failed": failed_count,
        "total_tasks": processing_count + queued_count + completed_count + failed_count,
        "active_tasks": active_tasks,
        "total_questions": total_questions,
        "needs_review": needs_review,
        "remaining": processing_count + queued_count
    }



@api_router.post("/upload/requeue-all")
async def requeue_all_stuck_tasks():
    import sqlite3, os, time
    from services.task_queue import task_queue, QueuedTask, TaskPriority
    
    conn = sqlite3.connect('/mnt/ssd/tiku/database/tiku.db')
    c = conn.cursor()
    
    c.execute("UPDATE upload_tasks SET status='queued', progress=0, message='手动重新排队' WHERE status='processing'")
    reset_count = c.rowcount
    conn.commit()
    
    c.execute("SELECT task_id, file_path FROM upload_tasks WHERE status='queued' ORDER BY created_at")
    queued = c.fetchall()
    conn.close()
    
    requeued = 0
    skipped = 0
    for task_id, file_path in queued:
        if not os.path.exists(file_path):
            skipped += 1
            continue
        ext = os.path.splitext(file_path)[1].lower()
        is_image = ext in ('.jpg', '.jpeg', '.png', '.bmp', '.gif', '.webp')
        file_type = "image" if is_image else "pdf"
        priority = TaskPriority.HIGH.value if is_image else TaskPriority.NORMAL.value
        queued_task = QueuedTask(priority=priority, created_at=time.time(), task_id=task_id, file_path=file_path, file_type=file_type, subject="", total_pages=1)
        await task_queue.submit(queued_task)
        requeued += 1
    
    return {"reset_processing": reset_count, "requeued": requeued, "skipped_missing": skipped, "queue_length": task_queue._queue.qsize()}



@api_router.get("/system/storage")
async def get_system_storage():
    import os
    try:
        import psutil
        disk = psutil.disk_usage('/')
        system_info = {"total_gb": round(disk.total / (1024**3), 2), "used_gb": round(disk.used / (1024**3), 2), "free_gb": round(disk.free / (1024**3), 2), "percent": disk.percent}
    except ImportError:
        st = os.statvfs('/')
        total = st.f_blocks * st.f_frsize
        free = st.f_bavail * st.f_frsize
        used = total - free
        system_info = {"total_gb": round(total / (1024**3), 2), "used_gb": round(used / (1024**3), 2), "free_gb": round(free / (1024**3), 2), "percent": round(used / total * 100, 1) if total > 0 else 0}
    ssd_root = os.environ.get("TIKU_SSD_ROOT", "/mnt/ssd/tiku")
    project_size = images_size = database_size = uploads_size = source_pages_size = 0
    if os.path.exists(ssd_root):
        for root, dirs, files in os.walk(ssd_root):
            for file in files:
                filepath = os.path.join(root, file)
                try:
                    size = os.path.getsize(filepath)
                    project_size += size
                    rel_path = os.path.relpath(filepath, ssd_root)
                    if rel_path.startswith("images/questions"): images_size += size
                    elif rel_path.startswith("images/source_pages"): source_pages_size += size
                    elif rel_path.startswith("database"): database_size += size
                    elif rel_path.startswith("uploads"): uploads_size += size
                except Exception: pass
    import sqlite3
    db_path = os.path.join(ssd_root, "database", "tiku.db")
    question_count = broken_count = 0
    if os.path.exists(db_path):
        try:
            conn = sqlite3.connect(db_path)
            c = conn.cursor()
            c.execute("SELECT COUNT(*) FROM questions WHERE is_deleted=0")
            question_count = c.fetchone()[0]
            c.execute("SELECT COUNT(*) FROM broken_questions WHERE fix_status='pending'")
            broken_count = c.fetchone()[0]
            conn.close()
        except Exception: pass
    return {"system": system_info, "project": {"total_mb": round(project_size / (1024**2), 2), "images_mb": round(images_size / (1024**2), 2), "source_pages_mb": round(source_pages_size / (1024**2), 2), "database_mb": round(database_size / (1024**2), 2), "uploads_mb": round(uploads_size / (1024**2), 2), "other_mb": round((project_size - images_size - database_size - uploads_size - source_pages_size) / (1024**2), 2)}, "questions": {"total": question_count, "broken_pending": broken_count}, "path": ssd_root}

@api_router.get("/upload/queue-status")
async def get_queue_status():
    from services.task_queue import task_queue
    return task_queue.get_stats()

@api_router.post("/upload/{task_id}/cancel")
async def cancel_upload_task(task_id: str):
    from services.task_queue import task_queue
    success = await task_queue.cancel_task(task_id)
    return {"status": "cancelled" if success else "not_found", "task_id": task_id}

# 统一挂载 api_router
app.include_router(api_router)


# ========== 前端静态文件服务 ==========
from fastapi.responses import FileResponse
import os as _os

_web_dist = _os.path.join(_os.path.dirname(_os.path.abspath(__file__)), "web", "dist")
if _os.path.isdir(_web_dist):
    app.mount("/assets", StaticFiles(directory=_os.path.join(_web_dist, "assets")), name="web-assets")

    @app.get("/favicon.svg")
    async def web_favicon():
        return FileResponse(_os.path.join(_web_dist, "favicon.svg"))

    @app.get("/icons.svg")
    async def web_icons():
        return FileResponse(_os.path.join(_web_dist, "icons.svg"))

    @app.get("/")
    async def web_index():
        return FileResponse(_os.path.join(_web_dist, "index.html"))

    @app.get("/{path:path}")
    async def web_catch_all(path: str):
        file_path = _os.path.join(_web_dist, path)
        if _os.path.isfile(file_path):
            return FileResponse(file_path)
        return FileResponse(_os.path.join(_web_dist, "index.html"))


if __name__ == "__main__":
    import uvicorn
    uvicorn.run(
        "main:app",
        host="0.0.0.0",
        port=8000,
        reload=True
    )
