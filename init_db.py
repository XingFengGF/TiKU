#!/usr/bin/env python3
"""
数据库初始化脚本
"""
import sys
import os

# 添加项目路径
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from models import init_db, get_ai_config, get_server_config


def main():
    print("=" * 50)
    print("初始化题库数据库")
    print("=" * 50)
    
    try:
        init_db()
        print("\n✅ 数据库初始化完成！")
        
        print("\n📋 当前AI配置：")
        ai_config = get_ai_config()
        if ai_config:
            print(f"  - 提供商: {ai_config['provider']}")
            print(f"  - API地址: {ai_config['api_base_url']}")
            print(f"  - 视觉模型: {ai_config['vision_model']}")
            print(f"  - 文本模型: {ai_config['text_model']}")
        
        print("\n🌐 当前服务器配置：")
        server_config = get_server_config()
        if server_config:
            print(f"  - 内网地址: {server_config['internal_url']}")
            print(f"  - 公网地址: {server_config['public_url'] or '(未配置)'}")
        
        print("\n✅ 所有配置已准备就绪！")
        return 0
        
    except Exception as e:
        print(f"\n❌ 初始化失败: {str(e)}")
        import traceback
        traceback.print_exc()
        return 1


if __name__ == "__main__":
    exit_code = main()
    sys.exit(exit_code)
