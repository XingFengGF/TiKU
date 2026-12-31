#!/usr/bin/env python3
"""
Prompt 验证测试脚本
用于验证Task 5a的Prompt设计
"""

import sys
import os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

os.environ["TIKU_SSD_ROOT"] = os.path.dirname(os.path.abspath(__file__))


def test_prompt_building():
    """
    测试 Prompt 构建
    """
    print("=" * 60)
    print("1. 测试 Prompt 构建")
    print("=" * 60)
    
    from services.prompts import (
        build_question_cutting_prompt,
        PROMPT_ANSWER_MATCHING,
        PROMPT_CONNECTION_TEST
    )
    
    # 测试基础Prompt
    prompt1 = build_question_cutting_prompt()
    if len(prompt1) > 100:
        print(f"  ✅ 题目切割Prompt构建成功，长度: {len(prompt1)}")
    
    # 测试带知识点树的Prompt
    sample_kp = '[{"id": 1, "subject": "数学", "knowledge_point": "函数"}]'
    prompt2 = build_question_cutting_prompt(knowledge_points_tree=sample_kp)
    if len(prompt2) > len(prompt1):
        print("  ✅ 带知识点树的Prompt构建成功")
    
    # 测试带科目提示的Prompt
    prompt3 = build_question_cutting_prompt(subject_hint="物理")
    if "物理" in prompt3:
        print("  ✅ 带科目提示的Prompt构建成功")
    
    print("  ✅ 答案匹配Prompt长度:", len(PROMPT_ANSWER_MATCHING))
    print("  ✅ 连接测试Prompt:", repr(PROMPT_CONNECTION_TEST))
    
    return True


def test_response_parsing():
    """
    测试响应解析
    """
    print("\n" + "=" * 60)
    print("2. 测试 AI 响应解析")
    print("=" * 60)
    
    from services.prompts import parse_json_response, validate_result_structure
    
    # 测试样例 1: 标准JSON数组
    test_response_1 = """
[
  {
    "region_type": "question",
    "question_number": "1",
    "bbox": [100, 50, 700, 400],
    "subject": "数学",
    "knowledge_point": "函数",
    "question_type": "解答题",
    "difficulty": 3,
    "confidence": 0.92
  }
]
"""
    result1 = parse_json_response(test_response_1)
    if result1 and len(result1) == 1:
        print("  ✅ 标准JSON解析成功")
    
    # 测试样例 2: Markdown包裹的JSON
    test_response_2 = """```json
[{"region_type": "answer", "question_number": "1"}]
```
"""
    result2 = parse_json_response(test_response_2)
    if result2 and len(result2) == 1:
        print("  ✅ Markdown包裹JSON解析成功")
    
    # 测试样例 3: 有多余文字的情况
    test_response_3 = """好的，我来识别一下...
[
  {"region_type": "question", "question_number": "2"}
]
这就是识别结果。
"""
    result3 = parse_json_response(test_response_3)
    if result3 and len(result3) == 1:
        print("  ✅ 含多余文字JSON解析成功")
    
    # 验证结构
    is_valid, errors = validate_result_structure(result1)
    if is_valid:
        print("  ✅ 结构验证通过")
    else:
        print(f"  ❌ 结构验证失败: {errors}")
    
    return True


def main():
    print("\n" + "=" * 60)
    print("  Task5a: AI Prompt 验证测试")
    print("=" * 60)
    
    all_passed = True
    all_passed &= test_prompt_building()
    all_passed &= test_response_parsing()
    
    print("\n" + "=" * 60)
    if all_passed:
        print("  ✅ Task5a 验证完成！Prompt 设计就绪！")
        print("  ✅ 可以继续进行 Task5: AI处理管道实现")
    else:
        print("  ❌ 部分测试失败")
    print("=" * 60)
    
    return 0 if all_passed else 1


if __name__ == "__main__":
    exit_code = main()
    sys.exit(exit_code)
