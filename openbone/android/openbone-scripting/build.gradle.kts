// OpenBone scripting (QuickJS عبر quickjs-kt) — المصدر الأصلي بدون تعديل؛ ربط بناء فقط، بنفس اعتماديات الأصل.
plugins { id("org.jetbrains.kotlin.jvm"); `java-library` }
val up = rootProject.file("openbone/upstream/runtimes/java/openbone-scripting")
sourceSets["main"].java.setSrcDirs(emptyList<Any>())
kotlin { sourceSets["main"].kotlin.setSrcDirs(listOf(up.resolve("src/main/kotlin"))) }
dependencies {
    api(project(":openbone-runtime"))
    api("io.github.dokar3:quickjs-kt:1.0.15")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
}
java { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) } }
