// اختبارات المطابقة الأصلية (كل حالات conformance/expected) على المشغل المنقول — المصدر بدون تعديل.
plugins { java }
val up = rootProject.file("openbone/upstream/runtimes/java/openbone-conformance")
sourceSets["test"].java.setSrcDirs(listOf(up.resolve("src/test/java"), up.resolve("src/runner/java")))
sourceSets["test"].resources.setSrcDirs(listOf(up.resolve("src/test/resources")))
dependencies {
    testImplementation(project(":openbone-runtime"))
    testRuntimeOnly(project(":openbone-scripting"))
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}
java { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
tasks.withType<JavaCompile>().configureEach { options.release.set(11); options.encoding = "UTF-8" }
tasks.test {
    useJUnitPlatform()
    systemProperty("openbone.repo", rootProject.file("openbone/upstream").canonicalPath)
    System.getProperty("openbone.only")?.let { systemProperty("openbone.only", it) }
    maxHeapSize = "2g"
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
