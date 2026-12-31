
"""
加密解密工具模块
"""

import os
from cryptography.fernet import Fernet
from dotenv import load_dotenv

load_dotenv()

# 从环境变量或自动生成密钥
SECRET_KEY = os.getenv("TIKU_SECRET_KEY")
if not SECRET_KEY:
    SECRET_KEY = Fernet.generate_key().decode()
    print("⚠️ 自动生成了新的加密密钥，建议在环境变量中设置 TIKU_SECRET_KEY")

try:
    fernet = Fernet(SECRET_KEY.encode())
except Exception:
    SECRET_KEY = Fernet.generate_key().decode()
    fernet = Fernet(SECRET_KEY.encode())


def encrypt_data(data: str) -&gt; str:
    """加密字符串"""
    if not data:
        return data
    return fernet.encrypt(data.encode()).decode()


def decrypt_data(encrypted: str) -&gt; str:
    """解密字符串"""
    if not encrypted:
        return encrypted
    try:
        return fernet.decrypt(encrypted.encode()).decode()
    except Exception:
        # 如果解密失败，可能是没有加密过，直接返回
        return encrypted
