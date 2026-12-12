package com.vibetoon.domain.project

/**
 * Спринт 66: импорт нескольких картинок (PNG, JPEG) за один раз из меню «＋ → Картинка».
 *
 * Правила (чистая логика, unit-тесты):
 *  - формат определяется по MIME, а если его нет или он общий (application/octet-stream) - по расширению;
 *  - PNG и JPEG (и WebP, который принимал прежний одиночный импорт) - картинки; GIF в пакете не принимается (GIF -
 *    анимация, импортируется по одному как покадровый слой); прочее - «формат не поддерживается»;
 *  - за раз не больше [MAX_FILES] файлов (каждая картинка - текстура в памяти видеокарты): лишние получают причину
 *    «превышен лимит файлов за раз», а не теряются молча;
 *  - каждый файл обрабатывается отдельно: ошибка одного не отменяет остальные; итог - сколько добавлено и список
 *    файлов с причинами.
 */
object ImageBatchImport {
    const val MAX_FILES = 50

    enum class Format { PNG, JPEG, WEBP, GIF, UNSUPPORTED }

    /** Причины отказа (русские ключи словаря i18n - переводятся при показе). */
    const val REASON_FORMAT = "формат не поддерживается (нужен PNG или JPEG)"
    const val REASON_GIF = "GIF импортируется по одному (анимация)"
    const val REASON_LIMIT = "превышен лимит файлов за раз"
    const val REASON_DECODE = "файл повреждён или не читается"
    const val REASON_MEMORY = "не хватает памяти для картинки"
    const val REASON_CLOSED = "проект закрыт во время импорта"

    fun classify(mime: String?, name: String?): Format {
        val m = mime?.trim()?.lowercase()?.substringBefore(';')
        when (m) {
            "image/png", "image/x-png", "image/apng" -> return Format.PNG
            "image/jpeg", "image/jpg", "image/pjpeg" -> return Format.JPEG
            "image/webp" -> return Format.WEBP
            "image/gif" -> return Format.GIF
        }
        // MIME нет или он неинформативный - по расширению; явный другой MIME (image/bmp, video/*) - не картинка пакета
        if (m != null && m.isNotEmpty() && m != "application/octet-stream" && m != "image/*" && !m.startsWith("binary/")) return Format.UNSUPPORTED
        return when (name?.substringAfterLast('.', "")?.lowercase()) {
            "png" -> Format.PNG
            "jpg", "jpeg", "jpe", "jfif" -> Format.JPEG
            "webp" -> Format.WEBP
            "gif" -> Format.GIF
            else -> Format.UNSUPPORTED
        }
    }

    data class Entry(val index: Int, val name: String, val format: Format)
    data class Failure(val index: Int, val name: String, val reason: String)
    data class Plan(val accepted: List<Entry>, val rejected: List<Failure>)

    /** Какие из выбранных файлов пойдут в декодирование (по порядку выбора) и какие отклонены сразу. */
    fun plan(files: List<Pair<String?, String?>>, maxFiles: Int = MAX_FILES): Plan {
        val accepted = ArrayList<Entry>()
        val rejected = ArrayList<Failure>()
        files.forEachIndexed { i, (mime, rawName) ->
            val name = rawName?.takeIf { it.isNotBlank() } ?: "#${i + 1}"
            when (val f = classify(mime, rawName)) {
                Format.GIF -> rejected += Failure(i, name, REASON_GIF)
                Format.UNSUPPORTED -> rejected += Failure(i, name, REASON_FORMAT)
                else -> if (accepted.size >= maxFiles) rejected += Failure(i, name, REASON_LIMIT) else accepted += Entry(i, name, f)
            }
        }
        return Plan(accepted, rejected.sortedBy { it.index })
    }

    /** Причина ошибки декодирования/загрузки для пользователя. */
    fun reasonOf(t: Throwable): String = when (t) {
        is OutOfMemoryError -> REASON_MEMORY
        else -> if (t.cause is OutOfMemoryError || t.message?.contains("memory", ignoreCase = true) == true) REASON_MEMORY else REASON_DECODE
    }

    /**
     * Итоговое сообщение (русский шаблон словаря, значения подставляются): [okCount] из [total]; [failures] - уже
     * переведённый список «файл: причина». null - сообщать нечего (ничего не выбрано).
     */
    fun summary(okCount: Int, total: Int, failures: String): String? = when {
        total <= 0 -> null
        failures.isEmpty() -> "Импортировано картинок: $okCount"
        okCount == 0 -> "Картинки не импортированы. Ошибки: $failures"
        else -> "Импортировано картинок: $okCount из $total. Ошибки: $failures"
    }

    /** Список ошибок в порядке выбора, причины переводятся [tr]. */
    fun failureList(failures: List<Failure>, tr: (String) -> String = { it }): String =
        failures.sortedBy { it.index }.joinToString("; ") { "${it.name}: ${tr(it.reason)}" }
}
