// OpenBone Android (OpenBoneView + CanvasRenderer + الصوت والخطوط) — المصدر الأصلي بدون تعديل؛ ربط بناء فقط.
plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }
val up = rootProject.file("openbone/upstream/runtimes/java/openbone-android")
android {
    namespace = "com.openbone.android"
    compileSdk = 36
    defaultConfig { minSdk = 26; consumerProguardFiles(up.resolve("consumer-rules.pro")) }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
    sourceSets["main"].java.setSrcDirs(listOf(up.resolve("src/main/kotlin")))
    sourceSets["main"].manifest.srcFile(up.resolve("src/main/AndroidManifest.xml"))
    sourceSets["test"].java.setSrcDirs(listOf(up.resolve("src/test/kotlin")))
    testOptions.unitTests.isReturnDefaultValues = true
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) } }
dependencies {
    api(project(":openbone-runtime"))
    api(project(":openbone-scripting"))
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
tasks.withType<Test>().configureEach { useJUnitPlatform() }
