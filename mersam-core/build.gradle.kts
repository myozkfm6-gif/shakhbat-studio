// نواة مرسام: الرسم والشخصيات والقصة والتحريك ومزامنة الفم. كود Kotlin نقي بلا أندرويد، يُختبر على JVM بسرعة.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    // معاينات الرسم (PNG) تُكتب في build/mersam-previews حتى أراجعها بالعين
    systemProperty("mersam.previews", layout.buildDirectory.dir("mersam-previews").get().asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
    maxHeapSize = "2g"
}
