from rapidocr_onnxruntime import RapidOCR

img_path = "/opt/tiku/papers/test.png"
ocr = RapidOCR()
result, _ = ocr(img_path)

print("===== OCR 识别结果 =====")
if result:
    for line in result:
        bbox = line[0]
        text = line[1]
        conf = line[2]
        # conf 可能是字符串，直接打印
        print(f"置信度: {conf}")
        print(f"文本: {text}")
        print(f"坐标: {bbox}")
        print()
else:
    print("未识别到文字，请检查图片。")
