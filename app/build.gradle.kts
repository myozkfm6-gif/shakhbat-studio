import java.text.SimpleDateFormat
import java.util.Date

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vibetoon"
    compileSdk = 36   // quickjs-kt (سكربتات OpenBone) يطلب 36 للترجمة فقط؛ targetSdk ما تغير
    ndkVersion = "27.0.12077973" // точно как в SDK Manager -> NDK (Side by side)

    defaultConfig {
        applicationId = "com.shakhbat.studio"
        minSdk = 26
        targetSdk = 35
        versionCode = 123
        versionName = "0.8.24"
        // пакет 14: короткий хеш коммита сборки (в CI - GITHUB_SHA) - виден в окне экспорта, чтобы проверять, какая сборка установлена
        // اختبار المحاكي الآلي فقط: يسمح لأمر adb بإرسال رسالة لمكاري. مطفأ بكل نسخة عادية.
        buildConfigField("boolean", "SMOKE", if (System.getenv("MERSAM_SMOKE") == "1") "true" else "false")
        buildConfigField("String", "BUILD_ID", "\"" + (System.getenv("GITHUB_SHA")?.take(7) ?: "local") + "\"")

        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++17")
                arguments += listOf(
                    "-DANDROID_STL=c++_static",
                    "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"
                )
            }
        }
        // Собираем только эти ABI: реальные телефоны и эмулятор x86_64
        // спринт 66: + armeabi-v7a - 32-битные старые телефоны (Android 8+, OpenGL ES 3.0). 64-битные устройства
        // по-прежнему получают свою arm64-библиотеку: скорость и точность на них не меняются
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // Публичный тестовый ключ только для debug. Никогда не использовать для релизов.
    signingConfigs {
        getByName("debug") {
            // مرسام: مفتاح تجربة خاص بالمستودع الخاص (ليس مفتاح نشر)
            storeFile = file("debug-signing/mersam-debug.p12")
            storeType = "PKCS12"
            storePassword = "android"
            keyAlias = "mersam-debug"
            keyPassword = "android"
        }
    }

    buildTypes {
        // Спринт 59: тестовая сборка, которую ставят на телефон и планшет, - не debuggable. В debuggable-сборке ART
        // не оптимизирует код, а Compose собирает отладочные данные для каждого модификатора - отсюда рывки при
        // прокрутке списков. Ключ подписи и имя файла (vibetoon-debug.apk) прежние, установка поверх старой версии
        // работает. Профилировать можно и так (<profileable> в манифесте); для пошаговой отладки в Android Studio
        // временно верните isDebuggable = true.
        debug {
            isDebuggable = false
        }
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // (kotlinOptions صار خطأ بـ Kotlin 2.4؛ نفس الإعداد بـ compilerOptions تحت)
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // ROBO_DIR: مجلد فيه android-all-instrumented (بيئة بدون إنترنت كامل)، SHOT_DIR: وين تنحفظ لقطات الشاشات
        unitTests.all { t ->
            System.getenv("ROBO_DIR")?.let { t.systemProperty("robolectric.offline", "true"); t.systemProperty("robolectric.dependency.dir", it) }
            System.getenv("SHOT_DIR")?.let { t.systemProperty("shot.dir", it) }
        }
    }
}

dependencies {
    implementation(project(":mersam-core"))
    implementation(project(":openbone-android"))   // OpenBone (MIT): المشغل الأصلي + OpenBoneView
    implementation("androidx.webkit:webkit:1.12.1")   // WebViewAssetLoader لمحرر OpenBone الأصلي
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.annotation:annotation:1.9.1")
    // 0.4.0: чтение QR-кодов кистей с фото/скриншота (генератор QR - свой, domain/qr)
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
    // لقطات شاشات Compose على الجهاز الافتراضي (Robolectric) بدون محاكي: نشوف الشاشة صورة حقيقية
    testImplementation("org.robolectric:robolectric:4.14.1")
}

// По запросу (задача exportDebugApk) debug-APK копируется в Downloads\VibeToon\apk с именем VibeToon-<дата-время>-debug.apk,
// а документы (docs/) - в Downloads\VibeToon (README, CHANGELOG, architecture, testing, commits).
val exportRoot = File(System.getProperty("user.home"), "Downloads/VibeToon")
val exportDocs = tasks.register<Copy>("exportDocs") {
    from(rootProject.file("docs"))
    into(exportRoot)
}
val exportDebugApk = tasks.register<Copy>("exportDebugApk") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.dir("outputs/apk/debug")) { include("app-debug.apk") }
    into(File(exportRoot, "apk"))
    rename { "VibeToon-" + SimpleDateFormat("yyyyMMdd-HHmm").format(Date()) + "-debug.apk" }
    finalizedBy(exportDocs)
}
// APK в папку копируется только по запросу: gradlew assembleDebug exportDebugApk

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// ───── محرر OpenBone الأصلي (MIT): ينبني من openbone/upstream بـ pnpm ويندمج بالـ APK تحت assets/openbone/editor ─────
// المصدر ما يتغير؛ نشغل نفس أمر البناء الأصلي (pnpm build) وننسخ الناتج. الأمثلة وMediaPipe جوه الناتج نفسه.
val openboneUp = rootProject.file("openbone/upstream")
val openboneOut = layout.buildDirectory.dir("generated/openbone-assets")
fun pnpm(vararg a: String): List<String> =
    if (System.getenv("OPENBONE_PNPM") != null) listOf(System.getenv("OPENBONE_PNPM")) + a
    else listOf("npx", "--yes", "pnpm@10.34.10") + a
val openboneInstall by tasks.registering(Exec::class) {
    workingDir = openboneUp
    commandLine(pnpm("install", "--frozen-lockfile", "--filter", "@openbone/editor..."))
    inputs.file(openboneUp.resolve("pnpm-lock.yaml"))
    outputs.dir(openboneUp.resolve("node_modules"))
}
val openboneEditor by tasks.registering(Exec::class) {
    dependsOn(openboneInstall)
    workingDir = openboneUp
    commandLine(pnpm("build"))
    inputs.files(fileTree(openboneUp) { include("apps/editor/**", "packages/**", "examples/**", "scripts/**"); exclude("**/node_modules/**", "apps/editor/dist/**", "**/test/**") })
    outputs.dir(openboneUp.resolve("apps/editor/dist"))
}
val openboneAssets by tasks.registering(Sync::class) {
    dependsOn(openboneEditor)
    from(openboneUp.resolve("apps/editor/dist")); into(openboneOut.map { it.dir("openbone/editor") })
}
android.sourceSets["main"].assets.srcDir(openboneOut)
tasks.named("preBuild") { dependsOn(openboneAssets) }

// ───── «هيكل»: محرر Rigby2D الأصلي (MIT أو Apache-2.0) ─────
// المصدر الأصلي (rigby2d/upstream، بدون ملفات العلامة المحمية) + طبقة شخبط (rigby2d/shakhbat: أيقونات Lucide،
// شعار محايد، الأمثلة تنزل من موقعهم عند الطلب، والترجمة العربية) تنجمع بمجلد البناء وتنبني بأمر البناء الأصلي (vite build).
val rigbyUp = rootProject.file("rigby2d/upstream")
val rigbyOverlay = rootProject.file("rigby2d/shakhbat")
val rigbyWork = layout.buildDirectory.dir("rigby2d-src")
val rigbyOut = layout.buildDirectory.dir("generated/rigby-assets")
val rigbyPrepare by tasks.registering(Sync::class) {
    from(rigbyUp); from(rigbyOverlay) { exclude("branding/README.md") }
    duplicatesStrategy = DuplicatesStrategy.INCLUDE   // ملفات الطبقة تغطي الأصلية بنفس المسار
    into(rigbyWork)
    preserve { include("node_modules/**") }
}
val rigbyInstall by tasks.registering(Exec::class) {
    dependsOn(rigbyPrepare)
    workingDir(rigbyWork)
    commandLine("npm", "ci", "--no-audit", "--no-fund", "--ignore-scripts")
    inputs.file(rigbyUp.resolve("package-lock.json"))
    outputs.dir(rigbyWork.map { it.dir("node_modules") })
}
val rigbyEditor by tasks.registering(Exec::class) {
    dependsOn(rigbyInstall)
    workingDir(rigbyWork)
    val out = rigbyOut.map { it.dir("rigby2d/editor") }
    commandLine("npx", "vite", "build", "--outDir", out.get().asFile.path, "--emptyOutDir")
    inputs.files(fileTree(rigbyUp) { include("src/**", "branding/**", "index.html", "panel.html", "render.html", "splash.html", "vite.config.js", "public/**") })
    inputs.dir(rigbyOverlay)
    outputs.dir(out)
}
android.sourceSets["main"].assets.srcDir(rigbyOut)
tasks.named("preBuild") { dependsOn(rigbyEditor) }
