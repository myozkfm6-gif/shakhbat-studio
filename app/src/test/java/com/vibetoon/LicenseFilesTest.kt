package com.vibetoon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Лицензия проекта и уведомления о сторонних компонентах: LICENSE в корне (оба автора, оба репозитория, подтверждена
 * обоими - со ссылками на подтверждения), список сторонних лицензий в корне и его копия внутри APK совпадают,
 * лицензия psd_sdk на месте.
 */
class LicenseFilesTest {
    private fun root(name: String): File = listOf(File("../$name"), File(name)).firstOrNull { it.exists() } ?: File("../$name")
    private fun app(path: String): File = listOf(File("app/$path"), File(path)).firstOrNull { it.exists() } ?: File(path)   // из корня - сначала app/

    @Test
    fun licenseNamesBothAuthorsAndBothRepositories() {
        val t = root("LICENSE").readText()
        for (s in listOf(
            "hochykvasik", "wsplrt", "https://github.com/hochykvasik", "https://github.com/wsplrt",
            "https://github.com/hochykvasik/VibeToon_app", "https://github.com/wsplrt/VibeToonPcPort"
        )) assertTrue("LICENSE: $s", t.contains(s))
        // взаимные права, без авторства за фрагмент, оба - авторы, обязательное указание обоих, сторонние лицензии
        for (s in listOf("Mutual grant", "each\n    borrowed fragment", "does not mean that each of them\n    wrote every file",
                "must name BOTH", "Neither author may be omitted", "Third-Party Material keeps its own licenses",
                "Non-Commercial Purposes only", "Private use"))
            assertTrue("LICENSE: $s", t.contains(s))
        assertTrue(t.contains("ОБОИХ авторов, hochykvasik и wsplrt"))
        // 0.5.2: автор Windows-порта сменил аккаунт GitHub - в лицензии только новый аккаунт и новый адрес порта
        assertFalse("старый аккаунт", t.contains("gladok1123"))
    }

    @Test
    fun licenseRecordsBothConfirmationsWithLinks() {
        val t = root("LICENSE").readText()
        // п. 11.2: после обоих подтверждений блок STATUS заменён записью «кто, дата, ссылка»
        val status = t.substringBefore("VibeToon Joint License, Version 1.0\n\nCopyright")
        assertTrue(status.startsWith("=====") && status.contains("STATUS / СТАТУС: CONFIRMED BY BOTH PARTICIPANTS"))
        for (s in listOf("PROPOSED DRAFT", "NOT YET CONFIRMED", "pending", "ожидается", "ЕЩЁ НЕ ПОДТВЕРЖДЁН"))
            assertFalse("STATUS: $s", status.contains(s))
        assertTrue(status.contains("hochykvasik - confirmed / подтверждено 2026-12-03 15:03 UTC\n" +
            "    https://github.com/hochykvasik/VibeToon_app/pull/9#issuecomment-7382476301"))
        assertTrue(status.contains("wsplrt      - confirmed / подтверждено 2026-12-03 14:54 UTC\n" +
            "    https://github.com/hochykvasik/VibeToon_app/pull/9#issuecomment-7382239880"))
        // сам текст лицензии не менялся: согласие обоих и порядок вступления в силу на месте
        assertTrue(t.contains("requires the consent of both Participants"))
        assertTrue(t.contains("the STATUS block at the top of this file is\n     replaced by a record of the confirmations"))
    }

    @Test
    fun thirdPartyNoticesShippedAndKept() {
        val rootNotices = root("THIRD_PARTY_NOTICES.txt").readText()
        val apkNotices = app("src/main/assets/licenses/THIRD_PARTY_NOTICES.txt").readText()
        assertEquals("копия в APK совпадает с корневым файлом", rootNotices, apkNotices)
        val psd = app("src/main/cpp/third_party/psd_sdk/LICENSE").readText()
        assertTrue(psd.contains("Molecular Matters GmbH") && psd.contains("BSD 2-Clause"))
        assertTrue("полный текст BSD psd_sdk", rootNotices.contains(psd.trim()))
        for (s in listOf("com.google.zxing:core", "Apache License", "Version 2.0, January 2004", "material-icons-extended", "kotlinx.coroutines", "JUnit"))
            assertTrue("THIRD_PARTY_NOTICES: $s", rootNotices.contains(s))
    }

    @Test
    fun everyBundledDependencyIsListed() {
        val gradle = app("build.gradle.kts").readText()
        val notices = root("THIRD_PARTY_NOTICES.txt").readText()
        val deps = Regex("implementation\\(\"([^:\"]+):([^:\"]+)").findAll(gradle).map { it.groupValues[2] }.toList()
        assertTrue(deps.isNotEmpty())
        for (d in deps) {
            val listed = notices.contains(d) || (d.startsWith("compose-bom")) || (d == "ui" && notices.contains("Jetpack Compose (ui"))
            assertTrue("зависимость $d не указана в THIRD_PARTY_NOTICES", listed)
        }
    }
}
