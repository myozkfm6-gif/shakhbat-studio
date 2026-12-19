// OpenBone runtime (MIT, UX Century) — المصدر الأصلي بدون أي تعديل من openbone/upstream؛ هذا الملف ربط بناء فقط.
plugins { `java-library` }
val up = rootProject.file("openbone/upstream/runtimes/java/openbone-runtime")
sourceSets["main"].java.setSrcDirs(listOf(up.resolve("src/main/java")))
java { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
tasks.withType<JavaCompile>().configureEach { options.release.set(11); options.encoding = "UTF-8" }
