package com.vibetoon

import com.vibetoon.domain.settings.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.8: японский интерфейс (values-ja). Те же ключи и подстановки {}, что у русского, без кириллицы, реальный перевод
 * (кана/кандзи), термины 2D-анимации и рисования, короткие подписи кнопок, уроки на японском с теми же кнопками в 「」.
 */
class Release048JaTest {
    private fun file(p: String): File = listOf(File(p), File("app/$p")).first { it.exists() }
    private fun src(p: String) = file(p).readText()

    private fun res(dir: String): Map<String, String> =
        Regex("""<string name="([^"]+)">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).findAll(src("src/main/res/$dir/strings.xml"))
            .associate { it.groupValues[1] to it.groupValues[2].replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("\\'", "'").replace("\\\"", "\"") }

    private fun isJa(c: Char): Boolean {
        val s = Character.UnicodeScript.of(c.code)
        return s == Character.UnicodeScript.HIRAGANA || s == Character.UnicodeScript.KATAKANA || s == Character.UnicodeScript.HAN
    }

    @Test fun japaneseIsASupportedLanguageWithPlainLocale() {
        assertTrue(AppLanguage.SUPPORTED.any { it.first == "ja" && it.second == "日本語" })
        assertEquals("ja", AppLanguage.effective("", "ja"))
        assertEquals("ja", AppLanguage.effective(null, "ja"))
        assertEquals("ja", AppLanguage.effective("ja", "ru"))
        assertEquals("ar", AppLanguage.effective("", "ko"))  // مرسام
        // Locale("ja") без региона сам выбирает values-ja (в отличие от zh)
        assertEquals("ja" to "", AppLanguage.localeParts("ja"))
        assertEquals("zh" to "CN", AppLanguage.localeParts("zh"))
        // прежние языки на месте и в прежнем порядке
        assertEquals(listOf("ar", "en", "ru", "zh", "ja"), AppLanguage.SUPPORTED.map { it.first })  // مرسام: العربية أولاً
    }

    @Test fun japaneseHasSameKeysPlaceholdersAndNoCyrillic() {
        val ru = res("values"); val ja = res("values-ja")
        assertEquals(ru.keys, ja.keys)
        for (k in ru.keys) assertEquals("{} в $k", Regex("""\{\}""").findAll(ru.getValue(k)).count(), Regex("""\{\}""").findAll(ja.getValue(k)).count())
        val leaked = ja.filter { (_, v) -> v != "Русский" && Regex("\\p{IsCyrillic}").containsMatchIn(v) }
        assertTrue("кириллица в values-ja: $leaked", leaked.isEmpty())
        val real = ja.values.count { v -> v.any(::isJa) }
        assertTrue("мало японских строк: $real из ${ja.size}", real > ja.size * 95 / 100)
        // переносы строк (\n) сохранены там же, где у английского
        val en = res("values-en")
        for (k in en.keys) assertEquals("\\n в $k", en.getValue(k).split("\\n").size, ja.getValue(k).split("\\n").size)
    }

    @Test fun japaneseUsesAnimationAndDrawingTerminology() {
        val en = res("values-en"); val ja = res("values-ja")
        val terms = mapOf(
            "Onion skin" to "オニオンスキン", "Keys" to "キー", "Frame-by-frame" to "コマ撮り", "Drawing layer" to "描画レイヤー",
            "Alpha lock" to "透明ピクセルをロック", "Clipping mask" to "クリッピング", "Blend mode" to "描画モード", "Vector layer" to "ベクターレイヤー",
            "Stabilizer" to "手ブレ補正", "Tweening (key animation)" to "中割り", "Color Picker" to "スポイト", "Easing curve" to "イージングカーブ",
            "Gradient" to "グラデーション", "Camera" to "カメラ", "Tutorials" to "レッスン", "Undo" to "元に戻す", "Redo" to "やり直し",
            "Forced taper" to "強制入り抜き", "Layers" to "レイヤー", "Mask" to "マスク"
        )
        for ((e, j) in terms) {
            val keys = en.filterValues { it == e }.keys
            assertTrue("нет EN «$e»", keys.isNotEmpty())
            for (k in keys) assertTrue("$k: «${ja[k]}» должно содержать $j", ja.getValue(k).contains(j))
        }
        // термин проходит через все строки: где в EN он есть, в ja - его японский вариант
        for ((rx, j) in listOf(Regex("onion skin", RegexOption.IGNORE_CASE) to "オニオンスキン", Regex("vector layer", RegexOption.IGNORE_CASE) to "ベクターレイヤー",
                Regex("\\bstabiliz", RegexOption.IGNORE_CASE) to "手ブレ補正", Regex("clipping mask", RegexOption.IGNORE_CASE) to "クリッピング",
                Regex("\\bwarp\\b", RegexOption.IGNORE_CASE) to "ワープ", Regex("frame-by-frame", RegexOption.IGNORE_CASE) to "コマ撮り"))
            for ((k, v) in en) if (rx.containsMatchIn(v)) assertTrue("$k: «${ja[k]}» без $j", ja.getValue(k).contains(j))
    }

    @Test fun japaneseChipLabelsStayShort() {
        val en = res("values-en"); val ja = res("values-ja")
        fun jaOf(e: String) = en.filterValues { it == e }.keys.map { ja.getValue(it) }
        // узкие чипы панели кисти и строки слоя: не длиннее 4 знаков
        for (e in listOf("Opac.", "Hard.", "Dup.", "Stab.", "Spd", "Alpha")) for (j in jaOf(e)) assertTrue("$e → $j", j.length <= 4)
        // ширина в em: кана/кандзи ~1, латиница ~0.56. Короткие подписи (до 12 знаков в RU) не шире RU/EN больше чем на 6 em
        val ru = res("values")
        fun w(s: String) = s.sumOf { c -> when { isJa(c) || c in '\u3000'..'\u303F' || c in '\uFF00'..'\uFFEF' || c == 'ー' -> 1.0; c in "il.,:;|!' " -> 0.3; else -> 0.56 } }
        val wide = ru.keys.filter { ru.getValue(it).length <= 12 }.filter { k -> w(ja.getValue(k)) > maxOf(w(ru.getValue(k)), w(en.getValue(k))) + 6.0 }
        assertTrue("слишком длинные ja-подписи: ${wide.map { ja[it] }}", wide.isEmpty())
    }

    @Test fun japaneseTutorialsQuoteTheSameButtonsAsTheHighlights() {
        val ru = res("values"); val en = res("values-en"); val ja = res("values-ja")
        val byRu = HashMap<String, String>(); for ((k, v) in ru) byRu.putIfAbsent(v.replace("\\n", "\n"), k)
        val tut = src("src/main/java/com/vibetoon/ui/projects/TutorialsScreen.kt")
        val steps = Regex("""TutorialStep\("([^"]+)", "([^"]+)"""").findAll(tut).toList()
        var checked = 0
        for ((i, m) in steps.withIndex()) {
            val part = tut.substring(m.range.first, steps.getOrNull(i + 1)?.range?.first ?: tut.length)
            val key = byRu[m.groupValues[2]] ?: continue
            val plates = Regex("""UiButton\((?:null|Icons\.Default\.\w+|(?:com\.vibetoon\.ui\.)?VtIcons\.\w+), "([^"]+)"""").findAll(part).map { it.groupValues[1] }
            for (p in plates) {
                val pk = byRu[p] ?: continue
                if ("“${en.getValue(pk)}”" !in en.getValue(key)) continue
                checked++
                assertTrue("урок «${m.groupValues[1]}»: «${ja[pk]}» в 「」", "「${ja.getValue(pk)}」" in ja.getValue(key))
            }
        }
        assertTrue("проверено кнопок: $checked", checked > 200)
        // новые шаги 0.4.8 переведены
        for (s in listOf("強制入り抜き", "絵のグループ", "線が指についてくる", "レイヤーパネルの音声", "2〜99")) assertTrue(s, ja.values.any { s in it })
    }

    @Test fun generatorWritesJapaneseAndFailsOnMissingTranslations() {
        val gen = src("../tools/i18n/gen.py")
        assertTrue(gen.contains("values-ja"))
        assertTrue(gen.contains("from pairs_ja import JA, JA_BY_RU"))
        assertTrue(gen.contains("ja_missing") && gen.contains("sys.exit(1)"))
    }
}
