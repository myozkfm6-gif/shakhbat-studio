# توثيق واجهات شخبط (الجيل الثاني)

## 1. بروتوكول أوامر الرسم (DCP v1)
الكود في `mersam-core/src/main/kotlin/com/shakhbat/dcp/`.

النموذج أو المخطط المحلي يرجع **بيانات JSON بس**. المحرك ما ينفذ أي كود يجي من النموذج. كل مستند يمر على `Validator.check` قبل التنفيذ، وبعدين `Runner` ينفذ الأوامر وحدة وحدة على دوال المحرك الحقيقية (`scriptBrush` و`scriptDown/Move/Up` و`scriptLassoFill`… بـ`MainViewModel`)، بإحداثيات المستند مو بلمس شاشة.

```json
{
  "dcp": 1, "task": "t-123", "document": "d-1", "revision": 0,
  "canvas": {"w": 1080, "h": 1080},
  "groups": [{"id": "g0", "region": "construct", "label": "سكتش البناء"}],
  "ops": [
    {"seq": 0, "op": "layer.new", "group": "g0", "layer": "L0", "name": "سكتش"},
    {"seq": 1, "op": "tool.brush", "group": "g0", "tool": "pencil", "color": "#FF333333", "size": 8, "opacity": 0.5, "hardness": 0.8},
    {"seq": 2, "op": "stroke", "group": "g0", "pts": [[100, 200, 0.6, 0], [140, 210, 0.8, 16]]},
    {"seq": 3, "op": "fill.lasso", "group": "g0", "poly": [100, 100, 200, 100, 150, 200], "color": "#FFF2C14E", "opacity": 1},
    {"seq": 4, "op": "checkpoint", "group": "g0", "label": "خلص البناء"}
  ]
}
```

| الأمر | الحقول | المعنى |
|---|---|---|
| `layer.new` | `layer`, `name` | طبقة جديدة بمفتاح محلي (`L0`…) |
| `layer.use` | `layer` | تحديد الطبقة |
| `layer.visible` | `layer`, `visible` | إظهار أو إخفاء (لخطوط البناء المؤقتة) |
| `layer.clear` | `layer` | مسح طبقة (يستخدمه التصحيح الموضعي) |
| `tool.brush` | `tool`, `color` (#AARRGGBB), `size`, `opacity`, `hardness` | اختيار أداة: فرشاة أو ممحاة |
| `stroke` | `pts`: `[x, y, ضغط, زمن م.ث]` | ضربة واحدة قابلة للتراجع |
| `fill.lasso` | `poly`, `color`, `opacity` | تعبئة منطقة |
| `checkpoint` | `label` | نقطة حفظ: الاستئناف يبدأ من آخر وحدة منها |

**التحقق (`Validator`):** إصدار البروتوكول، مقاس اللوحة 16..8192، حد لعدد الأوامر، أرقام `seq` متزايدة (المكرر ينرفض)، المجموعة معرّفة، الطبقة منشأة قبل استخدامها وما تنعرف مرتين، أداة موجودة بالمحرك، الحجم 0.5..400، الشفافية 0.05..1، الصلابة 0..1، لون الفرشاة مو شفاف، الضربة بعد اختيار طبقة وأداة، 2..الحد الأقصى من النقاط، كل النقاط داخل اللوحة، الضغط 0..1، وشكل التلوين 3 نقاط أو أكثر ومساحته مو صفر.

**التحكم (`LivePainter`):**
- `pause`: يوقف الأوامر الجديدة فوراً.
- `resume`: يكمل من آخر أمر نجح.
- `undo`: يرجع آخر ضربة.
- `undoGroup`: يرجع آخر مجموعة.
- `cancel`: يلغي بأمان، والي انرسم يبقى.
- السرعة الافتراضية 1× (متوسطة).
- حالة التشغيل تنحفظ بملف جانبي `files/shakhbat/paint/<project>.json`، ومنه يكمل الرسم بعد إغلاق التطبيق.

**التصحيح الموضعي:**
- `Correction.fromNew(old, new, regions)` يمسح بس طبقات المجموعات الملموسة ويعيد رسمها.
- `Correction.merged` يحفظ المستند الكامل المحدث.
- إذا تغيرت بنية الرسمة يرجع `null`، وما يعيد كل الشغل بصمت.

**المراجعة البصرية:** `Critic.review(doc, raster, paper)` ياخذ لقطة اللوحة الحقيقية (`scriptSnapshot`) ويقارنها بأقنعة الألوان المتوقعة لكل مجموعة حسب الخطة (المرئي منها بعد تغطية المجموعات اللاحقة). الملاحظات تنعرض بعد كل رسمة.

## 2. الفنان وملف الشخصية
- `Artist.respond(text, bibles, hasDrawing, newId) → Turn(text, Action)`، والأفعال:
  - `Draw`: رسم.
  - `Propose`: يقترح ويستنى «ابدأ الرسم».
  - `Correct`: تصحيح جزء.
  - `NewCharacter`: مسودة ملف شخصية.
  - `Approve`: اعتماد.
  - `Ctl`: وقف/كمل/تراجع/إلغاء.
  - `Produce`: يحول لخط الإنتاج.
  - `None`.
- `Bible`: هوية الشخصية والألوان والنسب ورقم الإصدار، ويا تاريخ التعديلات. التخزين في `files/shakhbat/bibles/*.json`.
- `Consistency.evaluate(bible, …)`: يقارن الألوان والنسب بين الزوايا والتعابير.

## 3. مزودو النماذج (`com.shakhbat.ai.Llm` و`ProviderStore`)
- البروتوكولات:
  - `openai`: `/chat/completions` و`/models`.
  - `openai-direct`: Pollinations.
  - `gemini`: `models/{m}:generateContent`، والمفتاح بترويسة `x-goog-api-key`.
  - `anthropic`: `/messages`.
  - `horde`: تجريبي وغير مدعوم للمحادثة.
- `Llm.test`: يرسل `Reply exactly: SHAKHBAT_CONNECTION_OK` بس، وماكو أي بيانات للمستخدم بالطلب.
- `Llm.models`: يجيب قائمة النماذج ويا القدرات والمجانية، إذا المزود يرجعها.
- `Llm.remaining`: يقرأ ترويسات `x-ratelimit-remaining-*` إذا المزود رجعها. إذا ما موجودة تنعرض «غير متاح من المزود».
- **المفاتيح:**
  - تنشفر AES-GCM بمفتاح داخل Android Keystore.
  - ما تنعرض إلا مخفية.
  - تنمسح ويا المزود.
  - ما تطلع وية الـAPK ولا بـGit ولا بالسجلات (`ErrorCenter.mask`).
- **السلسلة المجانية:**
  - مطفية افتراضياً.
  - لما تتفعل تضيف OVHcloud ثم Kilo.
  - المزودين ذوي الثقة الواطية والتجريبيين ما ينضافون أبداً.

## 4. FreeImgGen (`com.shakhbat.net.FreeImgGen` و`ImageJobs`)
تحويل لكود Python الي أرسلته، بعد مراجعته:
- `POST {api}/api/generate` بجسم `{prompt, aspectRatio}`، وترويسة `X-Anon-Id` بمعرف زائر **ثابت لكل تثبيت**. الكود الأصلي كان يبدل المعرف بكل محاولة حتى يتجاوز الحد اليومي للخدمة، وهذا ما انقل: إذا رجع `daily_limit` نوقف ونكول للمستخدم.
- المتابعة: `GET /api/tasks/{id}` لحد ما تصير الحالة `done` أو `failed` أو `expired`.
- رابط النتيجة يتنزل للجهاز.
- النسب المدعومة: 1:1، 16:9، 4:3، 3:4، 9:16.
- الأخطاء المعالجة:
  - `daily_limit`
  - `one_at_a_time`
  - `cooldown` مع `Retry-After`
  - `rate_limited`
  - `queue_full`
  - `content_blocked`
  - الشبكة والمهلة
- إعادة المحاولة تتبع الإعدادات (المحاولات والانتظار).
- `ImageJobs`:
  - طابور بمهمة وحدة بنفس الوقت.
  - سجل المهام بـ`files/shakhbat/images/history.json`.
  - المهام الجارية ترجع للطابور بعد إعادة الفتح.
  - كل نتيجة تنضاف للمعرض كـ«مرجع».
- **ما انضاف من الكود الأصلي:**
  - خادم HTTP المحلي: الطلب يتنفذ داخل التطبيق مباشرة، فما نحتاج منفذ مفتوح على الهاتف.
  - `PUBLIC`: ماكو رابط عام.
- **تنبيه:** FreeImgGen يولد صورة مرجع بس. ما يرسم ضربات وما يحرك.

## 5. قاعدة الأعمال (`com.shakhbat.data.Works`)
SQLite بملف `shakhbat_works.db`.

جدول `works`، حقوله:
- `id`
- `name`
- `project_id`
- `kind`
- `origin`
- `thumb`
- `file`
- `created`
- `updated`
- `layers`
- `frames`
- `duration_ms`
- `folder`
- `state`
- `review`
- `spec`

وجدول `folders`، وبيه المجلد «رسماتي» (`mine`).

الدوال:
- `list`
- `rename`: يغير اسم المشروع هم.
- `move`
- `createFolder`
- `delete(ids, withProjects)`: المشروع ما ينحذف إلا إذا `withProjects = true` بعد تأكيد صريح.
- `projectExists`: «فتح بالاستوديو» يفتح المشروع بطبقاته، وإذا انحذف يوضح هذا ويعرض المعاينة بس.

## 6. نقاط فحص المحاكي (بنسخة الاختبار بس، `BuildConfig.SMOKE`)
| الإضافة | العمل |
|---|---|
| `mersam.page` | يفتح قسم |
| `mersam.say` | يرسل رسالة لشخبط |
| `mersam.img` | يطلب صورة من FreeImgGen |
| `mersam.works` | يكتب عدد أعمال المعرض بالسجل |
| `mersam.probe` | يختبر المزودين الي بدون مفتاح بنص الاختبار الثابت |

نسخة المستخدم العادية ما بيها هذي النقاط.
