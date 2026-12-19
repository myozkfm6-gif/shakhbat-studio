# هيكل (Haykal) — مبني على Rigby2D

- `upstream/`: مصدر Rigby2D (commit d073a78، ترخيص MIT أو Apache-2.0) بدون 420 ملفاً يمنع ترخيصها إعادة التوزيع
  (العلامة، الشعارات، مجموعة أيقونات «Rigby line»، شخصيات العرض NILA وRigbytron والمشهد والماموث، وأصوات العروض، وفيلم الماموث بشاشة «الجديد»).
  القائمة الكاملة في `EXCLUDED.txt`.
- `shakhbat/`: تعديلات شخبط، تُنسخ فوق المصدر وقت البناء (`app/build.gradle.kts`: rigbyPrepare/rigbyInstall/rigbyEditor):
  الجدول العربي (2792 نصاً)، العربية لغة افتراضية، شعار هيكل المحايد، أيقونات Lucide، العروض تتنزل من موقع Rigby2D عند طلبها.
- الترجمة: `tools/rigby2d/ar-chunks/*.json` ثم `python3 tools/rigby2d/make_ar.py`.
- الاختبار: انسخ upstream ثم shakhbat فوقه، `npm ci`، `node --test test/*.test.js`.
  النتيجة: 750 ناجح، 0 فاشل (مع إرجاع ملفات العرض المحمية في نسخة الاختبار فقط، لأن 74 اختباراً تحتاجها).
