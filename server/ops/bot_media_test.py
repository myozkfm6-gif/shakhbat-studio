#!/usr/bin/env python3
"""فحص البوت على السيرفر: صورة ← بكسل، فيديو ← بكسل، فيديو ← سكتش وخطوط.
نفس الدوال الي يشغلها البوت من تدزله صورة/فيديو بوصف، بس الملف مولد هنا (بدل تنزيله من تيليجرام).
النتائج تنرسل لصاحب البوت، فتشوفها بعينك."""
import io, os, subprocess, sys, tempfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tg, bot
from PIL import Image, ImageDraw


def photo() -> bytes:
    im = Image.new("RGB", (320, 240), (135, 200, 235))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 180, 320, 240], fill=(90, 170, 80))
    d.ellipse([240, 20, 290, 70], fill=(250, 210, 60))
    d.rectangle([90, 110, 190, 185], fill=(220, 120, 80)); d.polygon([(80, 112), (140, 60), (200, 112)], fill=(150, 60, 50))
    d.rectangle([128, 140, 152, 185], fill=(90, 50, 30))
    b = io.BytesIO(); im.save(b, "JPEG", quality=92); return b.getvalue()


def video() -> bytes:
    """كرة برتقالية تنط وتتحرك يمين، 2 ثانية."""
    with tempfile.TemporaryDirectory() as t:
        for i in range(24):
            im = Image.new("RGB", (320, 240), (245, 245, 240)); d = ImageDraw.Draw(im)
            x = 30 + i * 10; y = 170 - int(120 * abs((i % 12) - 6) / 6)
            d.ellipse([x, y, x + 44, y + 44], fill=(240, 130, 30), outline=(40, 40, 40), width=3)
            d.line([0, 216, 320, 216], fill=(60, 60, 60), width=3)
            im.save(f"{t}/f{i:03d}.png")
        out = f"{t}/v.mp4"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-framerate", "12", "-i", f"{t}/f%03d.png", "-pix_fmt", "yuv420p", out], check=True)
        return open(out, "rb").read()


tok, chat = tg.creds()
sent = []
orig_send, orig_bytes = bot.send, bot.send_bytes
bot.send = lambda text, *a, **k: (print("bot says:", text[:200]), orig_send(text))[1]
bot.send_bytes = lambda c, data, suffix, kind, cap: (sent.append((kind, len(data))), orig_bytes(c, data, suffix, kind, cap))[1]

media = {"photo": photo(), "video": video()}
bot.tg_file = lambda fid, tok, limit=0: media[fid]
for name, fn, args in (("photo -> pixel 32", bot.pixel_media, ("photo", tok, chat, "photo", "بكسل 32")),
                       ("video -> pixel 48", bot.pixel_media, ("video", tok, chat, "video", "بكسل 48")),
                       ("video -> sketch", bot.video_style, ("video", tok, chat, "sketch")),
                       ("video -> lineart", bot.video_style, ("video", tok, chat, "lineart"))):
    n = len(sent)
    fn(*args)
    print(f"{name}: {'PASS' if len(sent) > n else 'FAIL'} {sent[n:]}")
