package com.vibetoon.domain.settings

/**
 * Спринт 30: язык интерфейса без Compose. То же правило, что у AppSettings.effectiveLang: выбранный в настройках
 * язык («ru»/«en»), а если выбран «Системный» (пусто) - русский только для русской системы, иначе английский.
 */
object AppLanguage {
    const val PREFS = "vt_app"
    const val KEY = "lang"

    /** 0.4.2: упрощённый китайский (values-zh-rCN). */
    const val ZH = "zh"
    /** 0.4.8: японский (values-ja). */
    const val JA = "ja"
    /** مرسام: العربية (values-ar)، وهي لغة التطبيق الافتراضية. */
    const val AR = "ar"
    /** Языки интерфейса: код - название на самом языке (кнопки выбора в настройках). */
    val SUPPORTED: List<Pair<String, String>> = listOf(AR to "العربية", "en" to "English", "ru" to "Русский", ZH to "简体中文", JA to "日本語")

    fun effective(saved: String?, systemLanguage: String): String =
        saved.orEmpty().takeIf { s -> SUPPORTED.any { it.first == s } }
            ?: when (systemLanguage) { "ru" -> "ru"; ZH -> ZH; JA -> JA; "en" -> "en"; else -> AR }

    /**
     * Язык и регион локали ресурсов: «zh» - Китай (папка values-zh-rCN; Locale("zh") без региона её не выбирает),
     * остальные - без региона (values / values-en / values-ja: Locale("ja") выбирает values-ja сам).
     */
    fun localeParts(lang: String): Pair<String, String> = if (lang == ZH) ZH to "CN" else lang to ""
}

/**
 * Спринт 30: стандартные имена, которые приложение даёт новым объектам. Это русские ключи словаря; при создании
 * объекта имя переводится на текущий язык приложения (ui.i18n.defaultName) и дальше хранится как обычное имя.
 * «Рисунок N», «Фигура: …», «Кость N» и «Сцена N» хранятся по-русски и переводятся при показе (DefaultLayerName,
 * DefaultBoneName, sceneDisplayName), поэтому их здесь нет.
 */
object DefaultNameKeys {
    val ALL: List<String> = listOf(
        "Новый проект", "{} (копия)", "{} копия", "Слой", "Анимация", "Вектор", "Фон", "Группа", "Текст", "Камера",
        "Видео", "{} (звук)", "Символ {}", "Группа {}", "Слияние ({})", "Кадр", "кадр {}"
    )
}
