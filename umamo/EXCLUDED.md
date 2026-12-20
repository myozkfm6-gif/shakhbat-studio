# ملفات أومامو الي ما انحطت بالمستودع

| الملف | السبب | البديل |
|---|---|---|
| `module/ui/src/commonMain/composeResources/font/noto_sans_cjk_{jp,kr,sc,tc,hk}_regular.otf` (5 ملفات، ~80 م.ب، ترخيص OFL-1.1) | حجم كبير جداً للمستودع والـ APK | أندرويد فيه خطوط Noto CJK بالنظام؛ `tools/umamo/prepare.py` يخلي خط الواجهة Inter مع رجوع لخط النظام، فالنص الصيني/الياباني/الكوري يبقى ينعرض. |

كل باقي ملفات المستودع الأصلي (الكود، الاختبارات، الوثائق، الأيقونات، خط Inter) منسوخة كما هي.  المصدر الكامل:
`https://github.com/umamoorg/umamo` عند الالتزام المذكور بـ `UPSTREAM_COMMIT`.
