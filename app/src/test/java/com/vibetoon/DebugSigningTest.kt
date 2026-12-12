package com.vibetoon

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest

class DebugSigningTest {
    private fun file(path: String) = listOf(File(path), File("app/$path")).first { it.exists() }
    @Test fun checkedInDebugCertificateIsStableAndConfiguredForDebugOnly() {
        val store = KeyStore.getInstance("PKCS12")
        file("debug-signing/mersam-debug.p12").inputStream().use { store.load(it, "android".toCharArray()) }
        assertTrue(store.isKeyEntry("mersam-debug"))  // مرسام: مفتاح تجربة جديد للمعرف com.shakhbat.studio
        val digest = MessageDigest.getInstance("SHA-256").digest(store.getCertificate("mersam-debug").encoded)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        assertEquals("c025a1b1446c35d254bb84d8b63f60231e14ae2164a9187257e30a377ebb429e", digest)
        val build = file("debug-signing/mersam-debug.p12").absoluteFile.parentFile.parentFile.resolve("build.gradle.kts").readText()
        assertTrue(build.contains("applicationId = \"com.shakhbat.studio\""))
        assertTrue(build.contains("debug-signing/mersam-debug.p12"))
        assertTrue(build.contains("getByName(\"debug\")"))
    }
    @Test fun workflowVerifiesPackageAndCertificateBeforeUploadingDirectApk() {
        val workflow = listOf(File("../.github/workflows/android-build.yml"), File(".github/workflows/android-build.yml")).first { it.exists() }.readText()
        assertTrue(workflow.contains("02e8a1d469bb32a6cd30e43659e927068a5daa752bd7055b16a81a36f3b88003"))
        assertTrue(workflow.contains("package: name='com.vibetoon'"))
        assertTrue(workflow.indexOf("Verify debug package and signing certificate") < workflow.indexOf("Upload direct APK without ZIP"))
        assertTrue(workflow.contains("archive: false"))
        assertTrue(workflow.contains("path: vibetoon-debug.apk"))
    }
}
