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
        versionCode = 125
        versionName = "0.8.26"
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
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))   // Compose 1.11.2: نفس إصدار أومامو
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.annotation:annotation:1.9.1")
    // 0.4.0: чтение QR-кодов кистей с фото/скриншота (генератор QR - свой, domain/qr)
    implementation("com.google.zxing:core:3.5.3")

    // أومامو (GPL-3.0، بموافقة أصحابه): وحداته الأصلية تُبنى من umamo/ بأداة بنائه هو (umamoAars) وتنضاف هنا
    implementation(fileTree(rootProject.layout.buildDirectory.dir("umamo-aars")) { include("*.aar") })
    implementation("org.jetbrains.compose.components:components-resources:1.11.1")
    implementation("org.jetbrains.compose.runtime:runtime:1.11.1")
    implementation("org.jetbrains.compose.foundation:foundation:1.11.1")
    implementation("org.jetbrains.compose.ui:ui:1.11.1")
    implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.9.6")
    implementation("org.jetbrains.kotlin:kotlin-reflect:2.4.10")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.9.0")
    implementation("org.jetbrains.kotlinx:atomicfu:0.28.0")
    implementation("app.cash.sqldelight:android-driver:2.3.2")
    implementation("com.squareup.okio:okio:3.17.0")
    implementation("io.github.vinceglb:filekit-core:0.14.2")
    implementation("io.github.vinceglb:filekit-dialogs:0.14.2")
    implementation("org.jdom:jdom:1.1.3")
    implementation("androidx.documentfile:documentfile:1.1.0")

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
// Compose 1.11: معلومات المصدر (للمعاينة والأدوات فقط) تكبّر دوال التطبيق الكبيرة (TimelinePanel) فوق حد 64KB للدالة
composeCompiler { includeSourceInformation.set(false) }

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

// ───── أومامو (Umamo، GPL-3.0 بموافقة أصحابه): محرر الدمى ثنائية الأبعاد الأصلي ─────
// المصدر الأصلي (umamo/upstream، بدون خطوط Noto CJK الكبيرة) + طبقة شخبط (umamo/shakhbat: جهاز رسم GLES 3.0،
// سياق EGL، العربي) تنجمع بمجلد البناء بـ tools/umamo/prepare.py، وتنبني وحداته بأداة بنائه هو (gradlew الخاص بيه)
// لمكتبات AAR تنضاف للتطبيق، وملفات العارض تتولد من نسخة سطح المكتب الأصلية.
val umamoUp = rootProject.file("umamo/upstream")
val umamoOverlay = rootProject.file("umamo/shakhbat")
val umamoWork = rootProject.layout.buildDirectory.dir("umamo-work")
val umamoModules = listOf("format", "geometry", "reimport", "storage", "settings", "render", "runtime", "interop", "edit", "ui")
val umamoPrepare by tasks.registering(Exec::class) {
    commandLine("python3", rootProject.file("tools/umamo/prepare.py").path, umamoUp.path, umamoOverlay.path, umamoWork.get().asFile.path)
    inputs.dir(umamoUp); inputs.dir(umamoOverlay); inputs.file(rootProject.file("tools/umamo/prepare.py"))
    outputs.dir(umamoWork.map { it.dir("shakhbat-android-viewport") })
    outputs.upToDateWhen { umamoWork.get().file("gradlew").asFile.exists() }
}
val umamoBuild by tasks.registering(Exec::class) {
    dependsOn(umamoPrepare)
    workingDir(umamoWork)
    commandLine(listOf("./gradlew", "--no-daemon", "-q") + umamoModules.map { ":$it:assembleAndroidMain" } +
        listOf(":ui:prepareComposeResourcesTaskForCommonMain"))
    inputs.dir(umamoUp); inputs.dir(umamoOverlay)
    outputs.files(umamoModules.map { m -> umamoWork.map { it.file("module/$m/build/outputs/aar/$m.aar") } })
    outputs.dir(umamoWork.map { it.dir("module/ui/build/generated/compose/resourceGenerator/preparedResources/commonMain/composeResources") })
}
val umamoAars by tasks.registering(Sync::class) {
    dependsOn(umamoBuild)
    umamoModules.forEach { m -> from(umamoWork.map { it.file("module/$m/build/outputs/aar/$m.aar") }) }
    into(rootProject.layout.buildDirectory.dir("umamo-aars"))
}
val umamoResOut = layout.buildDirectory.dir("generated/umamo-assets")
val umamoResources by tasks.registering(Sync::class) {
    dependsOn(umamoBuild)
    // موارد Compose Multiplatform بأندرويد تنقرا من assets/composeResources/<الحزمة>/
    from(umamoWork.map { it.dir("module/ui/build/generated/compose/resourceGenerator/preparedResources/commonMain/composeResources") })
    into(umamoResOut.map { it.dir("composeResources/org.umamo.ui.resources") })
}
android.sourceSets["main"].assets.srcDir(umamoResOut)
android.sourceSets["main"].java.srcDir(umamoWork.map { it.dir("shakhbat-android-viewport") })
tasks.named("preBuild") { dependsOn(umamoAars, umamoResources) }

// ───── محرر أياتسوري الأصلي (GPL-3.0، بموافقة): Rust + egui + wgpu، ينبني من ayatsuri/upstream بـ cargo ─────
// نسخة العمل = المصدر + طبقة شخبط (غلاف android_main، نوافذ ملفات الأندرويد بدل rfd، العربي) بـ tools/ayatsuri/prepare.py.
// الناتج libayatsuri_android.so لكل معمارية، ويشغله AyatsuriActivity (NativeActivity).
val ayatsuriUp = rootProject.file("ayatsuri/upstream")
val ayatsuriOverlay = rootProject.file("ayatsuri/shakhbat")
val ayatsuriWork = rootProject.layout.buildDirectory.dir("ayatsuri-work")
val ayatsuriTarget = rootProject.layout.buildDirectory.dir("ayatsuri-target")
val ayatsuriJni = layout.buildDirectory.dir("generated/ayatsuri-jni")
val ayatsuriAbis = mapOf("arm64-v8a" to "aarch64-linux-android", "armeabi-v7a" to "armv7-linux-androideabi", "x86_64" to "x86_64-linux-android")
val ayatsuriPrepare by tasks.registering(Exec::class) {
    inputs.dir(ayatsuriUp); inputs.dir(ayatsuriOverlay); inputs.file(rootProject.file("tools/ayatsuri/prepare.py"))
    outputs.dir(ayatsuriWork)
    commandLine("python3", rootProject.file("tools/ayatsuri/prepare.py").path, ayatsuriUp.path, ayatsuriOverlay.path, ayatsuriWork.get().asFile.path)
}
val ayatsuriBuild by tasks.registering(Exec::class) {
    dependsOn(ayatsuriPrepare)
    inputs.dir(ayatsuriUp); inputs.dir(ayatsuriOverlay)
    outputs.dir(ayatsuriJni)
    workingDir(ayatsuriWork)
    val ndk = android.ndkDirectory
    val bin = File(ndk, "toolchains/llvm/prebuilt/linux-x86_64/bin")
    environment("ANDROID_NDK_HOME", ndk.path)
    environment("CARGO_TARGET_DIR", ayatsuriTarget.get().asFile.path)
    for ((_, triple) in ayatsuriAbis) {
        val clang = if (triple.startsWith("armv7")) "armv7a-linux-androideabi26-clang" else "$triple" + "26-clang"
        val key = triple.replace('-', '_')
        environment("CC_$key", File(bin, clang).path)
        environment("CXX_$key", File(bin, "$clang++").path)
        environment("AR_$key", File(bin, "llvm-ar").path)
        environment("CARGO_TARGET_${key.uppercase()}_LINKER", File(bin, clang).path)
    }
    val targets = ayatsuriAbis.values.flatMap { listOf("--target", it) }
    commandLine(listOf("sh", "-c", "rustup target add ${ayatsuriAbis.values.joinToString(" ")} >/dev/null 2>&1; exec \"$@\"", "sh",
        "cargo", "build", "--release", "--locked", "-p", "ayatsuri-android") + targets)
    doLast {
        for ((abi, triple) in ayatsuriAbis) {
            val so = ayatsuriTarget.get().file("$triple/release/libayatsuri_android.so").asFile
            check(so.isFile) { "missing $so" }
            so.copyTo(ayatsuriJni.get().file("$abi/libayatsuri_android.so").asFile, overwrite = true)
        }
    }
}
android.sourceSets["main"].jniLibs.srcDir(ayatsuriJni)
tasks.named("preBuild") { dependsOn(ayatsuriBuild) }

// ───── مشغّل PSD2Live الأصلي (p2l_runtime، MIT) + جسر JNI صغير (psd2live/shakhbat/p2l-jni) ─────
// الناتج libshakhbat_p2l.so لكل معمارية، وتستعمله غرفة PSD2Live (P2lNative).
val p2lCrate = rootProject.file("psd2live/shakhbat/p2l-jni")
val p2lTarget = rootProject.layout.buildDirectory.dir("p2l-target")
val p2lJni = layout.buildDirectory.dir("generated/p2l-jni")
val p2lBuild by tasks.registering(Exec::class) {
    inputs.dir(p2lCrate); inputs.dir(rootProject.file("psd2live/upstream/runtime/src")); inputs.file(rootProject.file("psd2live/upstream/runtime/Cargo.toml"))
    outputs.dir(p2lJni)
    workingDir(p2lCrate)
    val ndk = android.ndkDirectory
    val bin = File(ndk, "toolchains/llvm/prebuilt/linux-x86_64/bin")
    environment("CARGO_TARGET_DIR", p2lTarget.get().asFile.path)
    for ((_, triple) in ayatsuriAbis) {
        val clang = if (triple.startsWith("armv7")) "armv7a-linux-androideabi26-clang" else "$triple" + "26-clang"
        environment("CARGO_TARGET_${triple.uppercase().replace('-', '_')}_LINKER", File(bin, clang).path)
        environment("CC_${triple.replace('-', '_')}", File(bin, clang).path)
        environment("AR_${triple.replace('-', '_')}", File(bin, "llvm-ar").path)
    }
    val targets = ayatsuriAbis.values.flatMap { listOf("--target", it) }
    commandLine(listOf("cargo", "build", "--release", "--locked", "--lib") + targets)
    doLast {
        for ((abi, triple) in ayatsuriAbis) {
            val so = p2lTarget.get().file("$triple/release/libshakhbat_p2l.so").asFile
            check(so.isFile) { "missing $so" }
            so.copyTo(p2lJni.get().file("$abi/libshakhbat_p2l.so").asFile, overwrite = true)
        }
    }
}
android.sourceSets["main"].jniLibs.srcDir(p2lJni)
tasks.named("preBuild") { dependsOn(p2lBuild) }

// ───── نواة Synfig الأصلية (synfig-core ووحداتها، GPL-3.0) + جسر JNI (synfig/shakhbat) ─────
// تنبني من المصدر بكل مكتباتها (glib/glibmm، libxml، fftw، png، jpeg، freetype، harfbuzz، OpenEXR...) لكل معمارية.
// أول بناء طويل؛ بعده يعيد بس الي تغيّر (العمل محفوظ بـ build/synfig-work).
val synfigWork = rootProject.layout.buildDirectory.dir("synfig-work")
val synfigJni = layout.buildDirectory.dir("generated/synfig-jni")
val synfigBuild by tasks.registering(Exec::class) {
    inputs.dir(rootProject.file("synfig/shakhbat")); inputs.dir(rootProject.file("synfig/upstream/synfig-core/src"))
    outputs.dir(synfigJni)
    environment("ANDROID_NDK_HOME", android.ndkDirectory.path)
    commandLine(listOf("bash", rootProject.file("synfig/shakhbat/build-all.sh").path, synfigWork.get().asFile.path, synfigJni.get().asFile.path) + ayatsuriAbis.keys)
}
android.sourceSets["main"].jniLibs.srcDir(synfigJni)
tasks.named("preBuild") { dependsOn(synfigBuild) }
