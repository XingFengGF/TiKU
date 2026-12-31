#!/usr/bin/env python3
"""
快速验证测试脚本
"""
import sys
import os

# 添加项目路径
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

# 临时设置环境变量
os.environ["TIKU_SSD_ROOT"] = os.path.dirname(os.path.abspath(__file__))


def test_imports():
    """
    测试模块导入
    """
    print("=" * 50)
    print("1. 测试模块导入")
    print("=" * 50)
    
    try:
        from models import (
            init_db, get_ai_config, get_server_config,
            get_question_count
        )
        print("  ✅ models 模块导入成功")
        
        from services.ai_client import (
            call_vision_api, call_text_api, test_ai_connection
        )
        print("  ✅ ai_client 模块导入成功")
        
        from services.image_utils import (
            pdf_to_images, image_to_base64,
            crop_image, save_image_webp, compute_md5
        )
        print("  ✅ image_utils 模块导入成功")
        
        from services.prompts import (
            PROMPT_QUESTION_CUTTING, PROMPT_ANSWER_MATCHING,
            PROMPT_CONNECTION_TEST
        )
        print("  ✅ prompts 模块导入成功")
        
        return True
    except Exception as e:
        print(f"  ❌ 导入失败: {str(e)}")
        import traceback
        traceback.print_exc()
        return False


def test_database():
    """
    测试数据库
    """
    print("\n" + "=" * 50)
    print("2. 测试数据库操作")
    print("=" * 50)
    
    try:
        from models import init_db, get_ai_config, get_server_config
        
        init_db()
        print("  ✅ 数据库初始化成功")
        
        ai_config = get_ai_config()
        if ai_config:
            print(f"  ✅ AI配置读取成功: 模型={ai_config['vision_model']}")
        
        server_config = get_server_config()
        if server_config:
            print(f"  ✅ 服务器配置读取成功: 内网地址={server_config['internal_url']}")
        
        return True
    except Exception as e:
        print(f"  ❌ 数据库测试失败: {str(e)}")
        import traceback
        traceback.print_exc()
        return False


def test_fastapi():
    """
    测试FastAPI应用
    """
    print("\n" + "=" * 50)
    print("3. 测试FastAPI应用")
    print("=" * 50)
    
    try:
        from main import app
        print("  ✅ FastAPI应用创建成功")
        print(f"  📋 路由数量: {len(app.routes)}")
        
        # 列出一些关键路由
        api_routes = [route for route in app.routes if hasattr(route, "path") and "/api/v1" in route.path]
        print(f"  📋 API路由数量: {len(api_routes)}")
        
        for route in api_routes[:10]:  # 只显示前10个
            methods = list(route.methods) if hasattr(route, "methods") else []
            print(f"     {methods} {route.path}")
        
        return True
    except Exception as e:
        print(f"  ❌ FastAPI测试失败: {str(e)}")
        import traceback
        traceback.print_exc()
        return False


def main():
    print("\n" + "=" * 50)
    print("  题库服务器快速验证")
    print("=" * 50 + "\n")
    
    all_passed = True
    all_passed &= test_imports()
    all_passed &= test_database()
    all_passed &= test_fastapi()
    
    print("\n" + "=" * 50)
    if all_passed:
        print("  ✅ 所有测试通过！")
    else:
        print("  ❌ 部分测试失败")
    print("=" * 50)
    
    return 0 if all_passed else 1


if __name__ == "__main__":
    exit_code = main()
    sys.exit(exit_code)
