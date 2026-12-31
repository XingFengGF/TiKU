from PIL import Image, ImageDraw, ImageFont

img = Image.new('RGB', (1000, 300), color='white')
draw = ImageDraw.Draw(img)

try:
    font = ImageFont.truetype("/usr/share/fonts/truetype/droid/DroidSansFallbackFull.ttf", 20)
except:
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc", 20)
    except:
        font = ImageFont.load_default()

y = 20
lines = [
    "1. 已知集合A={x|x>2}，则A的补集是？",
    "A. {x|x<=2}  B. {x|x<2}  C. {x|x>=2}  D. {x|x=2}",
    "解：补集即全集减去A，故选A。",
    "2. 计算 (1+i)^2 的结果。",
    "答案：2i"
]
for line in lines:
    draw.text((20, y), line, fill='black', font=font)
    y += 30
img.save("/opt/tiku/papers/test.png")
print("[✓] 测试图片已生成: /opt/tiku/papers/test.png")
