"""
数据库连接和模型模块
基于 SQLite 的题库数据库，使用 WAL 模式提高并发性能
"""

import os
import logging
import sqlite3
import uuid
from contextlib import contextmanager
from typing import List, Optional, Dict, Any


# 数据库配置
TIKU_SSD_ROOT = os.environ.get("TIKU_SSD_ROOT", "/mnt/ssd/tiku")
DB_DIR = os.path.join(TIKU_SSD_ROOT, "database")
DB_PATH = os.path.join(DB_DIR, "tiku.db")

logger = logging.getLogger(__name__)


def init_db():
    """
    初始化数据库，创建所有表和默认配置
    """
    os.makedirs(DB_DIR, exist_ok=True)
    
    with get_db() as conn:
        cursor = conn.cursor()
        
        # 创建 questions 表
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS questions (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                uuid TEXT UNIQUE NOT NULL,
                subject TEXT NOT NULL,
                knowledge_point_id INTEGER,
                knowledge_point_name TEXT,
                question_type TEXT,
                exam_skill TEXT DEFAULT '',
                difficulty INTEGER CHECK(difficulty BETWEEN 1 AND 5),
                question_text TEXT DEFAULT '',
                analysis_text TEXT DEFAULT '',
                error_types TEXT DEFAULT '[]',
                question_number INTEGER,
                page_num INTEGER,
                bbox_x1 INTEGER,
                bbox_y1 INTEGER,
                bbox_x2 INTEGER,
                bbox_y2 INTEGER,
                is_complete INTEGER DEFAULT 1,
                difficulty_calibrated INTEGER,
                question_image_path TEXT DEFAULT "",
                answer_image_path TEXT,
                answer_status TEXT DEFAULT 'none',
                has_analysis INTEGER DEFAULT 0,
                source_file TEXT,
                confidence REAL DEFAULT 1.0,
                needs_review INTEGER DEFAULT 0,
                md5_hash TEXT,
                is_deleted INTEGER DEFAULT 0,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        
        # 创建索引
        cursor.execute("""
            CREATE INDEX IF NOT EXISTS idx_subject_knowledge_difficulty 
            ON questions(subject, knowledge_point_id, difficulty)
        """)
        cursor.execute("""
            CREATE INDEX IF NOT EXISTS idx_needs_review 
            ON questions(needs_review)
        """)
        
        # 创建 knowledge_points 表
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS knowledge_points (
                id INTEGER PRIMARY KEY,
                subject TEXT NOT NULL,
                knowledge_point TEXT NOT NULL,
                parent_id INTEGER,
                level INTEGER DEFAULT 1,
                sort_order INTEGER DEFAULT 0
            )
        """)
        
        cursor.execute("""
            CREATE UNIQUE INDEX IF NOT EXISTS idx_kp_unique 
            ON knowledge_points(subject, knowledge_point, parent_id)
        """)
        
        # 创建 upload_tasks 表
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS upload_tasks (
                task_id TEXT PRIMARY KEY,
                status TEXT DEFAULT 'processing',
                progress INTEGER DEFAULT 0,
                message TEXT,
                file_path TEXT,
                total_pages INTEGER DEFAULT 0,
                current_page INTEGER DEFAULT 0,
                retry_count INTEGER DEFAULT 0,
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        
        # 创建 ai_config 表
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS ai_config (
                id INTEGER PRIMARY KEY CHECK(id = 1),
                provider TEXT NOT NULL DEFAULT 'custom',
                api_base_url TEXT NOT NULL DEFAULT 'https://api.xiaomimimo.com/v1',
                api_key TEXT NOT NULL DEFAULT '',
                vision_model TEXT NOT NULL DEFAULT 'MiMo-V2.5',
                text_model TEXT NOT NULL DEFAULT 'MiMo-V2.5',
                max_tokens INTEGER DEFAULT 8192,
                temperature REAL DEFAULT 0.1,
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        
        # 插入默认AI配置
        cursor.execute("""
            INSERT OR IGNORE INTO ai_config (id) VALUES (1)
        """)
        
        # 创建 server_config 表
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS server_config (
                id INTEGER PRIMARY KEY CHECK(id = 1),
                internal_url TEXT NOT NULL DEFAULT 'http://192.168.1.100:8843',
                public_url TEXT NOT NULL DEFAULT '',
                address_pool TEXT DEFAULT '',
                updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
            )
        """)
        
        cursor.execute("""
            INSERT OR IGNORE INTO server_config (id) VALUES (1)
        """)

        # 创建 question_figures 表
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS question_figures (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                question_uuid TEXT NOT NULL,
                figure_type TEXT NOT NULL,
                figure_content TEXT NOT NULL,
                figure_label TEXT DEFAULT '',
                bbox_in_page TEXT DEFAULT '',
                created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                FOREIGN KEY (question_uuid) REFERENCES questions(uuid)
            )
        """)

        cursor.execute("""
            CREATE INDEX IF NOT EXISTS idx_qf_question_uuid
            ON question_figures(question_uuid)
        """)

        cursor.execute("""
            CREATE INDEX IF NOT EXISTS idx_qf_figure_type
            ON question_figures(figure_type)
        """)

        conn.commit()
        
        # 在单独的连接中设置WAL模式和其他优化（避免事务中修改）
        wal_conn = sqlite3.connect(DB_PATH)
        wal_conn.execute("PRAGMA journal_mode=WAL")
        wal_conn.execute("PRAGMA synchronous=NORMAL")
        wal_conn.execute("PRAGMA cache_size=-64000")  # 64MB 缓存
        wal_conn.execute("PRAGMA temp_store=MEMORY")
        wal_conn.execute("PRAGMA mmap_size=268435456")  # 256MB 内存映射
        wal_conn.execute("PRAGMA foreign_keys=ON")
        wal_conn.commit()
        wal_conn.close()
        
        # ===== 数据库迁移：添加新字段 =====
        try:
            with get_db() as conn:
                existing_columns = [row[1] for row in conn.execute("PRAGMA table_info(questions)").fetchall()]
                new_columns = {
                    "question_text": "TEXT DEFAULT ''",
                    "analysis_text": "TEXT DEFAULT ''",
                    "error_types": "TEXT DEFAULT '[]'",
                    "question_number": "INTEGER",
                    "page_num": "INTEGER",
                    "bbox_x1": "INTEGER",
                    "bbox_y1": "INTEGER",
                    "bbox_x2": "INTEGER",
                    "bbox_y2": "INTEGER",
                    "is_complete": "INTEGER DEFAULT 1",
                    "difficulty_calibrated": "INTEGER",
                    "review_notes": "TEXT DEFAULT ''",
                    "confidence_score": "REAL",
                    "cross_page_merged": "INTEGER DEFAULT 0",
                    "answer_text": "TEXT DEFAULT ''",
                    "source_page_image": "TEXT DEFAULT ''",
                    "region_coords": "TEXT DEFAULT ''",
                }
                for col_name, col_def in new_columns.items():
                    if col_name not in existing_columns:
                        conn.execute(f"ALTER TABLE questions ADD COLUMN {col_name} {col_def}")
                        logger.info(f"迁移: 添加字段 questions.{col_name}")
                conn.commit()

                # 迁移: server_config 表添加 use_legacy_pipeline 字段
                try:
                    cursor.execute("SELECT use_legacy_pipeline FROM server_config LIMIT 1")
                except Exception:
                    conn.execute("ALTER TABLE server_config ADD COLUMN use_legacy_pipeline INTEGER DEFAULT 0")
                    conn.commit()
                    logger.info("迁移: 添加字段 server_config.use_legacy_pipeline")
        except Exception as e:
            logger.error(f"数据库迁移失败: {e}", exc_info=True)


@contextmanager
def get_db():
    """
    数据库连接上下文管理器
    """
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row  # 让返回的行可以像字典一样访问
    try:
        yield conn
    finally:
        conn.close()


# ========== 数据库操作函数 ==========

def get_ai_config() -> Optional[Dict[str, Any]]:
    """
    获取AI配置
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("SELECT * FROM ai_config WHERE id = 1")
        row = cursor.fetchone()
        return dict(row) if row else None


def update_ai_config(
    provider: Optional[str] = None,
    api_base_url: Optional[str] = None,
    api_key: Optional[str] = None,
    vision_model: Optional[str] = None,
    text_model: Optional[str] = None,
    max_tokens: Optional[int] = None,
    temperature: Optional[float] = None
):
    """
    更新AI配置
    """
    with get_db() as conn:
        cursor = conn.cursor()
        
        updates = []
        params = []
        
        if provider is not None:
            updates.append("provider = ?")
            params.append(provider)
        if api_base_url is not None:
            updates.append("api_base_url = ?")
            params.append(api_base_url)
        if api_key is not None:
            updates.append("api_key = ?")
            params.append(api_key)
        if vision_model is not None:
            updates.append("vision_model = ?")
            params.append(vision_model)
        if text_model is not None:
            updates.append("text_model = ?")
            params.append(text_model)
        if max_tokens is not None:
            updates.append("max_tokens = ?")
            params.append(max_tokens)
        if temperature is not None:
            updates.append("temperature = ?")
            params.append(temperature)
        
        if updates:
            updates.append("updated_at = CURRENT_TIMESTAMP")
            sql = f"UPDATE ai_config SET {', '.join(updates)} WHERE id = 1"
            cursor.execute(sql, params)
            conn.commit()


def get_server_config() -> Optional[Dict[str, Any]]:
    """
    获取服务器配置
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("SELECT * FROM server_config WHERE id = 1")
        row = cursor.fetchone()
        return dict(row) if row else None


def update_server_config(
    internal_url: Optional[str] = None,
    public_url: Optional[str] = None,
    address_pool: Optional[str] = None,
    use_legacy_pipeline: Optional[int] = None
):
    """
    更新服务器配置
    """
    with get_db() as conn:
        cursor = conn.cursor()
        
        updates = []
        params = []
        
        if internal_url is not None:
            updates.append("internal_url = ?")
            params.append(internal_url)
        if public_url is not None:
            updates.append("public_url = ?")
            params.append(public_url)
        if address_pool is not None:
            updates.append("address_pool = ?")
            params.append(address_pool)
        if use_legacy_pipeline is not None:
            updates.append("use_legacy_pipeline = ?")
            params.append(use_legacy_pipeline)
        
        if updates:
            updates.append("updated_at = CURRENT_TIMESTAMP")
            sql = f"UPDATE server_config SET {', '.join(updates)} WHERE id = 1"
            cursor.execute(sql, params)
            conn.commit()


def create_upload_task(task_id: str, file_path: str, total_pages: int = 0):
    """
    创建上传任务
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            INSERT INTO upload_tasks (task_id, file_path, total_pages, status)
            VALUES (?, ?, ?, 'processing')
        """, (task_id, file_path, total_pages))
        conn.commit()


def get_upload_task(task_id: str) -> Optional[Dict[str, Any]]:
    """
    获取上传任务状态
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("SELECT * FROM upload_tasks WHERE task_id = ?", (task_id,))
        row = cursor.fetchone()
        return dict(row) if row else None


def update_upload_task(
    task_id: str,
    status: Optional[str] = None,
    progress: Optional[int] = None,
    current_page: Optional[int] = None,
    message: Optional[str] = None,
    retry_count: Optional[int] = None
):
    """
    更新上传任务状态
    """
    with get_db() as conn:
        cursor = conn.cursor()
        
        updates = []
        params = []
        
        if status is not None:
            updates.append("status = ?")
            params.append(status)
        if progress is not None:
            updates.append("progress = ?")
            params.append(progress)
        if current_page is not None:
            updates.append("current_page = ?")
            params.append(current_page)
        if message is not None:
            updates.append("message = ?")
            params.append(message)
        if retry_count is not None:
            updates.append("retry_count = ?")
            params.append(retry_count)
        
        if updates:
            updates.append("updated_at = CURRENT_TIMESTAMP")
            sql = f"UPDATE upload_tasks SET {', '.join(updates)} WHERE task_id = ?"
            params.append(task_id)
            cursor.execute(sql, params)
            conn.commit()


def get_active_upload_tasks() -> List[Dict[str, Any]]:
    """
    获取所有活跃的上传任务
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT * FROM upload_tasks 
            WHERE status = 'processing'
            ORDER BY created_at DESC
        """)
        rows = cursor.fetchall()
        return [dict(row) for row in rows]


def clear_all_knowledge_points():
    """
    清空所有知识点（用于同步）
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("DELETE FROM knowledge_points")
        conn.commit()


def insert_knowledge_point(
    kp_id: str,
    subject: str,
    knowledge_point: str,
    parent_id: Optional[str] = None,
    level: int = 1,
    sort_order: int = 0
):
    """
    插入单个知识点
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            INSERT OR REPLACE INTO knowledge_points 
            (id, subject, knowledge_point, parent_id, level, sort_order)
            VALUES (?, ?, ?, ?, ?, ?)
        """, (kp_id, subject, knowledge_point, parent_id, level, sort_order))
        conn.commit()


def get_knowledge_points(subject: Optional[str] = None) -> List[Dict[str, Any]]:
    """
    获取知识点列表
    """
    with get_db() as conn:
        cursor = conn.cursor()
        if subject:
            cursor.execute("""
                SELECT * FROM knowledge_points 
                WHERE subject = ?
                ORDER BY level, sort_order
            """, (subject,))
        else:
            cursor.execute("""
                SELECT * FROM knowledge_points 
                ORDER BY level, sort_order
            """)
        rows = cursor.fetchall()
        return [dict(row) for row in rows]


def insert_question(
    question_uuid: Optional[str] = None,
    subject: str = "",
    knowledge_point_id: Optional[int] = None,
    knowledge_point_name: str = "",
    question_type: str = "",
    exam_skill: str = "",
    difficulty: int = 3,
    question_image_path: str = "",
    answer_image_path: Optional[str] = None,
    source_file: str = "",
    confidence: float = 1.0,
    needs_review: int = 0,
    md5_hash: str = "",
    question_text="",
    analysis_text="",
    error_types="[]",
    question_number=None,
    page_num=None,
    bbox_x1=None,
    bbox_y1=None,
    bbox_x2=None,
    bbox_y2=None,
    is_complete=1,
    difficulty_calibrated=None,
    answer_text="",
    source_page_image="",
    region_coords="",
) -> int:
    """
    插入题目，返回新插入的ID
    """
    with get_db() as conn:
        if question_uuid is None:
            question_uuid = str(uuid.uuid4())
        
        cursor = conn.cursor()
        cursor.execute("""
            INSERT INTO questions (
                uuid, subject, knowledge_point_id, knowledge_point_name,
                question_type, exam_skill, difficulty, question_image_path, 
                answer_image_path, source_file, confidence, 
                needs_review, md5_hash, question_text, analysis_text, error_types,
                question_number, page_num, bbox_x1, bbox_y1, bbox_x2, bbox_y2,
                is_complete, difficulty_calibrated,
                answer_text, source_page_image, region_coords
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """, (
            question_uuid, subject, knowledge_point_id, knowledge_point_name,
            question_type, exam_skill, difficulty, question_image_path,
            answer_image_path, source_file, confidence,
            needs_review, md5_hash, question_text, analysis_text, error_types,
            question_number, page_num, bbox_x1, bbox_y1, bbox_x2, bbox_y2,
            is_complete, difficulty_calibrated,
            answer_text, source_page_image, region_coords
        ))
        conn.commit()
        return cursor.lastrowid


def get_question_by_uuid(uuid: str) -> Optional[Dict[str, Any]]:
    """
    根据UUID获取题目
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT * FROM questions 
            WHERE uuid = ? AND is_deleted = 0
        """, (uuid,))
        row = cursor.fetchone()
        return dict(row) if row else None


def update_question(
    uuid: str,
    subject: Optional[str] = None,
    knowledge_point_id: Optional[int] = None,
    knowledge_point_name: Optional[str] = None,
    question_type: Optional[str] = None,
    exam_skill: Optional[str] = None,
    difficulty: Optional[int] = None,
    answer_status: Optional[str] = None,
    answer_image_path: Optional[str] = None,
    needs_review: Optional[int] = None,
    question_text=None,
    analysis_text=None,
    error_types=None,
    difficulty_calibrated=None,
    is_complete=None,
    answer_text=None,
    source_page_image=None,
    region_coords=None,
):
    """
    更新题目信息
    """
    with get_db() as conn:
        cursor = conn.cursor()
        
        updates = []
        params = []
        
        if subject is not None:
            updates.append("subject = ?")
            params.append(subject)
        if knowledge_point_id is not None:
            updates.append("knowledge_point_id = ?")
            params.append(knowledge_point_id)
        if knowledge_point_name is not None:
            updates.append("knowledge_point_name = ?")
            params.append(knowledge_point_name)
        if question_type is not None:
            updates.append("question_type = ?")
            params.append(question_type)
        if exam_skill is not None:
            updates.append("exam_skill = ?")
            params.append(exam_skill)
        if difficulty is not None:
            updates.append("difficulty = ?")
            params.append(difficulty)
        if answer_status is not None:
            updates.append("answer_status = ?")
            params.append(answer_status)
        if answer_image_path is not None:
            updates.append("answer_image_path = ?")
            params.append(answer_image_path)
        if needs_review is not None:
            updates.append("needs_review = ?")
            params.append(needs_review)
        if question_text is not None:
            updates.append("question_text = ?")
            params.append(question_text)
        if analysis_text is not None:
            updates.append("analysis_text = ?")
            params.append(analysis_text)
        if error_types is not None:
            updates.append("error_types = ?")
            params.append(error_types)
        if difficulty_calibrated is not None:
            updates.append("difficulty_calibrated = ?")
            params.append(difficulty_calibrated)
        if is_complete is not None:
            updates.append("is_complete = ?")
            params.append(is_complete)
        if answer_text is not None:
            updates.append("answer_text = ?")
            params.append(answer_text)
        if source_page_image is not None:
            updates.append("source_page_image = ?")
            params.append(source_page_image)
        if region_coords is not None:
            updates.append("region_coords = ?")
            params.append(region_coords)

        if updates:
            updates.append("updated_at = CURRENT_TIMESTAMP")
            sql = f"UPDATE questions SET {', '.join(updates)} WHERE uuid = ?"
            params.append(uuid)
            cursor.execute(sql, params)
            conn.commit()


def search_questions(
    subject: Optional[str] = None,
    knowledge_point_id: Optional[int] = None,
    question_type: Optional[str] = None,
    exam_skill: Optional[str] = None,
    difficulty_min: Optional[int] = None,
    difficulty_max: Optional[int] = None,
    exclude_uuids: Optional[List[str]] = None,
    keyword: Optional[str] = None,
    needs_review: Optional[int] = None,
    limit: int = 200,
    offset: int = 0,
    return_count: bool = False
) -> Any:
    """
    搜索题目
    """
    with get_db() as conn:
        cursor = conn.cursor()
        
        conditions = ["is_deleted = 0"]
        params = []
        
        if subject:
            conditions.append("subject = ?")
            params.append(subject)
        if knowledge_point_id:
            conditions.append("knowledge_point_id = ?")
            params.append(knowledge_point_id)
        if question_type:
            conditions.append("question_type = ?")
            params.append(question_type)
        if exam_skill:
            conditions.append("exam_skill LIKE ?")
            params.append(f"%{exam_skill}%")
        if difficulty_min:
            conditions.append("difficulty >= ?")
            params.append(difficulty_min)
        if difficulty_max:
            conditions.append("difficulty <= ?")
            params.append(difficulty_max)
        if keyword:
            conditions.append("(question_text LIKE ? OR answer_text LIKE ? OR knowledge_point_name LIKE ?)")
            params.extend([f"%{keyword}%", f"%{keyword}%", f"%{keyword}%"])
        if needs_review is not None:
            conditions.append("needs_review = ?")
            params.append(needs_review)
        if exclude_uuids and len(exclude_uuids) > 0:
            placeholders = ",".join(["?"] * len(exclude_uuids))
            conditions.append(f"uuid NOT IN ({placeholders})")
            params.extend(exclude_uuids)
        
        where_clause = " AND ".join(conditions) if conditions else "1=1"
        
        sql = f"""
            SELECT * FROM questions 
            WHERE {where_clause}
            ORDER BY created_at DESC
            LIMIT ? OFFSET ?
        """
        params.append(limit)
        params.append(offset)
        
        total_count = 0
        if return_count:
            count_sql = f"SELECT COUNT(*) FROM questions WHERE {where_clause}"
            cursor.execute(count_sql, list(params[:-2]))
            total_count = cursor.fetchone()[0]
        cursor.execute(sql, params)
        rows = cursor.fetchall()
        if return_count:
            return {"questions": [dict(row) for row in rows], "total_count": total_count, "limit": limit, "offset": offset}
        return [dict(row) for row in rows]


def get_questions_need_review() -> List[Dict[str, Any]]:
    """
    获取需要复核的题目
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT * FROM questions 
            WHERE needs_review = 1 AND is_deleted = 0
            ORDER BY created_at DESC
        """)
        rows = cursor.fetchall()
        return [dict(row) for row in rows]


def get_question_count() -> int:
    """
    获取题目总数
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("SELECT COUNT(*) FROM questions WHERE is_deleted = 0")
        return cursor.fetchone()[0]


def get_needs_review_count() -> int:
    """
    获取待复核题目数
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT COUNT(*) FROM questions
            WHERE needs_review = 1 AND is_deleted = 0
        """)
        return cursor.fetchone()[0]


def delete_question(uuid: str) -> bool:
    """
    删除题目（软删除，将 is_deleted 设为 1）
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("UPDATE questions SET is_deleted = 1 WHERE uuid = ?", (uuid,))
        conn.commit()
        return cursor.rowcount > 0


def delete_questions_batch(uuids: List[str]) -> int:
    """
    批量删除题目（软删除）
    """
    if not uuids:
        return 0
    with get_db() as conn:
        cursor = conn.cursor()
        placeholders = ",".join(["?"] * len(uuids))
        cursor.execute(f"UPDATE questions SET is_deleted = 1 WHERE uuid IN ({placeholders})", uuids)
        conn.commit()
        return cursor.rowcount

# ========== question_figures CRUD ==========

def insert_question_figure(
    question_uuid: str,
    figure_type: str,
    figure_content: str,
    figure_label: str = "",
    bbox_in_page: str = ""
) -> int:
    """
    插入题目插图，返回新插入的ID
    figure_type: "render"（可绘制代码）或 "cropped"（裁切图）
    figure_content: 绘制代码(SVG/LaTeX/TikZ) 或 裁切图片路径
    bbox_in_page: 仅裁切型需要的像素bbox JSON
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            INSERT INTO question_figures (
                question_uuid, figure_type, figure_content, figure_label, bbox_in_page
            ) VALUES (?, ?, ?, ?, ?)
        """, (question_uuid, figure_type, figure_content, figure_label, bbox_in_page))
        conn.commit()
        return cursor.lastrowid


def get_figures_by_question_uuid(question_uuid: str) -> List[Dict[str, Any]]:
    """
    获取题目的所有插图
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT * FROM question_figures
            WHERE question_uuid = ?
            ORDER BY created_at ASC
        """, (question_uuid,))
        rows = cursor.fetchall()
        return [dict(row) for row in rows]


def get_figure_by_id(figure_id: int) -> Optional[Dict[str, Any]]:
    """
    根据ID获取插图
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("""
            SELECT * FROM question_figures
            WHERE id = ?
        """, (figure_id,))
        row = cursor.fetchone()
        return dict(row) if row else None


def update_question_figure(
    figure_id: int,
    figure_type: Optional[str] = None,
    figure_content: Optional[str] = None,
    figure_label: Optional[str] = None,
    bbox_in_page: Optional[str] = None,
):
    """
    更新题目插图
    """
    with get_db() as conn:
        cursor = conn.cursor()

        updates = []
        params = []

        if figure_type is not None:
            updates.append("figure_type = ?")
            params.append(figure_type)
        if figure_content is not None:
            updates.append("figure_content = ?")
            params.append(figure_content)
        if figure_label is not None:
            updates.append("figure_label = ?")
            params.append(figure_label)
        if bbox_in_page is not None:
            updates.append("bbox_in_page = ?")
            params.append(bbox_in_page)

        if updates:
            sql = f"UPDATE question_figures SET {', '.join(updates)} WHERE id = ?"
            params.append(figure_id)
            cursor.execute(sql, params)
            conn.commit()


def delete_question_figure(figure_id: int) -> bool:
    """
    删除题目插图
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("DELETE FROM question_figures WHERE id = ?", (figure_id,))
        conn.commit()
        return cursor.rowcount > 0


def delete_figures_by_question_uuid(question_uuid: str) -> int:
    """
    删除题目的所有插图
    """
    with get_db() as conn:
        cursor = conn.cursor()
        cursor.execute("DELETE FROM question_figures WHERE question_uuid = ?", (question_uuid,))
        conn.commit()
        return cursor.rowcount
