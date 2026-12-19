pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ShakhbatStudio"
include(":app")
include(":mersam-core")

// OpenBone (MIT, UX Century): المصدر الأصلي كامل بـ openbone/upstream، وهاي ملفات ربط البناء فقط
listOf("openbone-runtime", "openbone-scripting", "openbone-android", "openbone-conformance").forEach {
    include(":$it"); project(":$it").projectDir = file("openbone/android/$it")
}
