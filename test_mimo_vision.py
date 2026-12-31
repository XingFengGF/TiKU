import base64
import asyncio
from PIL import Image
from services.image_utils import image_to_base64
from services.ai_client import call_vision_api

IMAGE_PATH = "/mnt/ssd/tiku/images/questions/page_fdd4e76e_4.webp"

PROMPT = """你是一个专业的数学题库提取引擎。请仔细观察这张图片中的题目，并严格按照以下格式输出三道：

【题目】（使用 LaTeX 写出完整题目原文，所有数学符号和公式必须用 $...$ 或 $$...$$ 包裹）
【答案】（给出最终答案，选择题写选项字母，填空题写数值或表达式，解答题写最终结果）
【知识点】（列出主要知识点，用逗号分隔，如：集合的运算，一元二次不等式）

注意：
- 如果图片中有多道题，如一道一道输出，格式同上，题与题之间用"---"分隔。
- 不要遗漏任何题目，包括图片边缘的小题。
- 如果实在无法看清，保留原样，不要猜测。
"""

async def test_mimo():
    print("=" * 60)
    print("MiMo Vision 测试 - 公式密集题")
    print("=" * 60)
    print(f"图片: {IMAGE_PATH}\n")

    img = Image.open(IMAGE_PATH)
    print(f"图片尺寸: {img.size}\n")

    image_b64 = image_to_base64(img)

    print("正在调用 MiMo Vision API...")
    response = await call_vision_api(image_b64, PROMPT)

    if "error" in response:
        print(f"❌ 调用失败: {response['error']}")
        return

    if "choices" in response and len(response["choices"]) > 0:
        content = response["choices"][0].get("message", {}).get("content", "")
        print("=" * 60)
        print("📤 MiMo 返回结果:")
        print("=" * 60)
        print(content)
        print("=" * 60)

        print("\n✅ 判断标准检查:")
        print("  • LaTeX 中 x² 显示为 x^2:", "✅" if "x^2" in content or "$x^2$" in content or "y^{2}" in content else "❌")
        print("  • 集合有花括号:", "✅" if "{" in content else "❌")
        print("  • 无乱码:", "✅" if "�" not in content else "❌")
    else:
        print(f"❌ 无有效响应: {response}")

if __name__ == "__main__":
    asyncio.run(test_mimo())