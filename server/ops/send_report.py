"""يرسل صور وملف تقرير لصاحب البوت. الاستعمال: python3 send_report.py DIR"""
import sys
import tg

R = sys.argv[1].rstrip("/") + "/"
_, c = tg.creds()
items = [("physics-14.png", "photo", "⚛️ غرفة الفيزياء: 14 نظام اشتغلت على السيرفر (14/14)"),
         ("physics-muscle.png", "photo", "💪 العضلة: تنقبض وتنتفخ بحجم ثابت"),
         ("game-assets.png", "photo", "🧩 غرفة أصول الألعاب: بلاط 47 + خريطة عمودية + أطلس"),
         ("M9_REPORT_AR.md", "document", "📄 تقرير م9 الكامل: شنو اشتغل فعلاً وشنو جزئي وليش")]
for name, kind, cap in items:
    print(name, "sent" if tg.send_file(c, R + name, kind, cap) else "FAILED")
