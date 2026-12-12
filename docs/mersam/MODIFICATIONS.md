# الأجزاء الأصلية والأجزاء المعدلة — استوديو مرسام

استوديو مرسام نسخة **معدلة للاستخدام الشخصي غير التجاري** من **VibeToon** للمؤلفَين
hochykvasik (https://github.com/hochykvasik) و wsplrt (https://github.com/wsplrt)،
بموجب رخصة **VibeToon Joint License 1.0** (ملف `LICENSE` بجذر المشروع، محفوظ بدون أي تغيير).

> This is a modified, personal, non-commercial version of VibeToon
> (https://github.com/hochykvasik/VibeToon_app, https://github.com/wsplrt/VibeToonPcPort).
> The original LICENSE is kept unchanged. Commercial use requires prior written consent of both authors.

النسخة الأصلية كاملة محفوظة بالـ Git بالإيداع `c39ebb0` ("Original VibeToon source").
الأمر `git diff c39ebb0 HEAD` يعرض كل تعديل حرفياً.

## 1. أجزاء أصلية بدون تعديل
- محرك الرسم والعرض بـ C++/OpenGL: `app/src/main/cpp/**`.
- كل كود المحرر بـ Kotlin تحت `app/src/main/java/com/vibetoon/**`، عدا الملفين المذكورين بالقسم 2:
  الطبقات، الفرش، الخط الزمني، العظام، الشبكة، PSD، الصوت، التصدير، الإعدادات، الدروس.
- الاختبارات الأصلية (`app/src/test/**`)، عدا 4 ملفات بالقسم 2. اختبارات C++ الأصلية كلها.
- `LICENSE` و`docs/` الأصلية و`tools/`.

## 2. ملفات أصلية معدلة (ولماذا)
| الملف | التعديل |
|---|---|
| `settings.gradle.kts` | اسم المشروع MersamStudio وإضافة الوحدة `mersam-core` |
| `build.gradle.kts` | إضافة إضافة Kotlin JVM للوحدة الجديدة |
| `app/build.gradle.kts` | المعرف `com.mersam.studio`، مفتاح التجربة الجديد، الاعتماد على `mersam-core`، حقول BuildConfig (BUILD_ID، SMOKE) |
| `app/src/main/AndroidManifest.xml` | نقطة الدخول صارت `MersamActivity`، صلاحية INTERNET (للمزودين الاختياريين فقط)، إعداد أمان الشبكة (HTTPS فقط عدا 127.0.0.1)، المحرر الأصلي صار غير مُصدَّر ويُفتح من مرسام |
| `app/src/main/java/com/vibetoon/MainActivity.kt` | ثابت `EXTRA_OPEN` لفتح مشروع محدد من غرفة مكاري |
| `app/src/main/java/com/vibetoon/domain/settings/AppLanguage.kt` | إضافة العربية وجعلها اللغة الافتراضية |
| `app/src/main/res/values*/strings.xml` | اسم التطبيق «استوديو مرسام / MERSAM STUDIO» |
| `app/src/main/res/values-ar/strings.xml` (جديد) | تعريب كامل لكل نصوص المحرر |
| `THIRD_PARTY_NOTICES.txt` ونسخته بالـAPK | **إضافة** قسم لأيقونات Lucide بنهاية الملف، بدون حذف أو تغيير أي نص سابق |
| `app/debug-signing/` | حذف مفتاح VibeToon العام وإضافة مفتاح تجربة خاص بمرسام (`mersam-debug.p12`) |
| 4 اختبارات أصلية (`DebugSigningTest`، `DefaultNamesTest`، `Release042Test`، `Release048JaTest`) | تحدثت لتفحص السلوك الجديد (المفتاح الجديد، العربية افتراضية) بدل القديم |
| `.gitignore` | تجاهل `local.properties` و`.kotlin/` |

أسماء الدوال والواجهات البرمجية الأصلية **ما تغيرت** لأجل التعريب: التعريب بملفات النصوص فقط.

## 3. أجزاء جديدة بالكامل (من كتابة مرسام)
- `mersam-core/` — وحدة Kotlin مستقلة (بدون أندرويد) قابلة للاختبار:
  - `com.mersam.art`: الشخصيات (أدومي، مكاري، المعلم، الولد، البنت، الأم، الأب)، الوضعيات والحركات، الهيكل ثلاثي الأبعاد المبسط، الرسام، المستويات الخمسة، الخلفيات (14)، المشهد والإطار والطبقات، أوراق الشخصيات، تجهيز العظام، الحركة العكسية.
  - `com.mersam.makari`: فهم الطلب (أوضاع A–F)، كاتب القصة، مزامنة الفم، فحص الاستمرارية، الإنتاج ومراحله، المخرج، مكاري، المعرفة (RAG)، الموجهات، سجل الأدوات (29 أداة).
  - `resources/makari/`: 32 درس بقاعدة المعرفة.
- `app/src/main/java/com/mersam/android/` — الواجهة الجديدة (Compose، عربية من اليمين لليسار)، ستوديو أندرويد (حفظ الإطارات والطبقات بمشروع المحرر)، كاتب MP4 وGIF، النطق والمؤثرات، مدير الإنتاج، المزودون (Keystore)، مركز الأخطاء.
- `.github/workflows/mersam.yml` و`.github/ci/smoke.sh` — البناء والاختبار والتشغيل على محاكي أندرويد 13.
- `licenses/lucide-LICENSE.txt` و`docs/mersam/`.

## 4. حدود الاستخدام
- شخصي وغير تجاري فقط. لا بيع، لا خدمة مدفوعة، لا رفع لمتجر أو مستودع عام.
- اسم VibeToon لا يُستخدم اسماً للتطبيق؛ يُذكر فقط في الحقوق (شاشة «حول وحقوق» وهذا الملف).
