# البناء والتطوير

## المتطلبات
- JDK 17، Android SDK 35، NDK 27.0.12077973، CMake (من SDK Manager).

## الأوامر
```bash
./gradlew :mersam-core:test          # اختبارات مكاري والمحرك الجديد (JVM، سريعة)
./gradlew testDebugUnitTest          # اختبارات المحرر الأصلية (~2400)
./gradlew assembleDebug              # app/build/outputs/apk/debug/app-debug.apk
```
المفتاح: `app/debug-signing/mersam-debug.p12` (تجربة فقط، كلمة المرور android).

## البناء الآلي
`.github/workflows/mersam.yml` على الفرع `claude/mersam-studio`: الاختبارات ← APK ← نسخة اختبار بخطاف adb ← محاكي أندرويد 13: يفتح كل الأقسام ويطلب من مكاري (صورة، سكتش، مشي، ورقة شخصية، فيديو 20 ثانية، تغيير لون) ويحفظ اللقطات والملفات الناتجة كـ artifact باسم `mersam-smoke`.

## البنية
```
mersam-core/            منطق مكاري والرسم (بدون أندرويد)
  art/                  الشخصيات، الوضعيات، الهيكل، الرسام، الخلفيات، المشهد، العظام، IK
  makari/               الفهم، القصة، الإنتاج، المخرج، الاستمرارية، مزامنة الفم، المعرفة، الأدوات
  resources/makari/     قاعدة المعرفة (32 قسم)
app/src/main/java/com/mersam/android/
  ui/                   الواجهة (Compose)
  prod/                 مدير الإنتاج، ستوديو أندرويد
  media/                MP4، GIF، النطق، المؤثرات
  ai/                   المزودون (Keystore)
  diag/                 مركز الأخطاء
app/src/main/java/com/vibetoon/   المحرر الأصلي (معدّل بأقل حد)
app/src/main/cpp/                 محرك العرض الأصلي
```

## إضافة شي جديد
- حركة: `Poses.kt` (مفاتيح PoseKey) + اسمها بقاموس `Understand.MOTIONS`.
- خلفية: `Backgrounds.kt` (دالة + Info بكلمات عربية).
- شخصية: `Cast` بـ`Character.kt` بلوحة ألوان برموز.
- درس: ملف md بمجلد `resources/makari/<قسم>/` بالأقسام العشرة، ثم سطر بـ`index.txt`.
- أداة: `Tools.ALL` بـ`Tools.kt` + اختبار بـ`ToolsTest`.
