"""ترميز إطارات شفافة إلى WebP متحرك بنفس عدد الإطارات والمدة الأصلية (30 إطار/ثانية).

مدة الإطار 1000/30 مللي ثانية ليست عدداً صحيحاً، فتتناوب المدد 33/33/34 حتى يبقى المجموع مطابقاً للأصل.
الاستخدام: python3 -I encode_webp.py <مجلد_الإطارات> <الملف_الخارج> <الضلع_بالبكسل>
"""
import sys
from pathlib import Path
from PIL import Image

src, dst, side = Path(sys.argv[1]), sys.argv[2], int(sys.argv[3])
frames = [Image.open(f).convert("RGBA").resize((side, side), Image.LANCZOS) for f in sorted(src.glob("*.png"))]
durs = [34 if i % 3 == 2 else 33 for i in range(len(frames))]
frames[0].save(dst, save_all=True, append_images=frames[1:], duration=durs, loop=0, quality=72, method=6, lossless=False, alpha_quality=90)
print(dst, len(frames), "frames", sum(durs), "ms")
