package com.vibetoon.domain.tutorial

/**
 * 0.3.6: где сейчас кнопка урока - геометрия вместо общей фразы «кнопка не видна: выберите слой или откройте панель».
 *
 * Для каждой цели известны её полный прямоугольник в окне ([full], без обрезки - `positionInWindow` + размер) и
 * прямоугольник ближайшего обрезающего её контейнера ([clip]: видимая часть прокручиваемой строки/столбца - Row/Column
 * с прокруткой, LazyRow/LazyColumn, панель). По ним:
 *  - [Kind.VISIBLE] - видно не меньше [VISIBLE_SHARE] площади кнопки (в контейнере и в области редактора);
 *  - [Kind.SCROLL] - кнопка в смонтированной панели, но за её краем: [dir] - в какой стороне кнопка (содержимое
 *    дальше вправо, влево, ниже, выше). Палец ведут В ОБРАТНУЮ сторону: кнопка правее - провести справа налево;
 *  - [Kind.PANEL_HIDDEN] - сам контейнер не на экране (свёрнутая или закрытая панель);
 *  - [Kind.NOT_MOUNTED] - кнопки сейчас нет в интерфейсе (другой режим, вкладка, подменю, не выбран слой).
 * Чистая функция (JVM-тесты); Compose лишь измеряет прямоугольники.
 */
object CoachScroll {
    const val VISIBLE_SHARE = 0.6f

    enum class Kind { VISIBLE, SCROLL, PANEL_HIDDEN, NOT_MOUNTED }

    /** В какой стороне кнопка относительно видимой части контейнера. */
    enum class Dir { RIGHT, LEFT, DOWN, UP }

    data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
        val w get() = r - l
        val h get() = b - t
        val area get() = if (w > 0f && h > 0f) w * h else 0f
        fun valid() = l.isFinite() && t.isFinite() && r.isFinite() && b.isFinite()
        fun intersect(o: Box): Box? {
            val x0 = maxOf(l, o.l); val y0 = maxOf(t, o.t); val x1 = minOf(r, o.r); val y1 = minOf(b, o.b)
            return if (x1 > x0 && y1 > y0) Box(x0, y0, x1, y1) else null
        }
    }

    data class Place(val kind: Kind, val dir: Dir? = null)

    /**
     * Где цель: [full] - полный прямоугольник (null - не смонтирована), [clip] - видимая часть обрезающего
     * контейнера (null - не обрезана), [viewport] - область редактора.
     */
    fun classify(full: Box?, clip: Box?, viewport: Box): Place {
        if (full == null || !full.valid() || full.area <= 0f) return Place(Kind.NOT_MOUNTED)
        val area = clip?.let { c -> c.intersect(viewport) } ?: viewport
        if (clip != null && (clip.intersect(viewport) == null || clip.area <= 0f)) return Place(Kind.PANEL_HIDDEN)
        val seen = full.intersect(area)?.area ?: 0f
        if (seen >= full.area * VISIBLE_SHARE) return Place(Kind.VISIBLE)
        // крупная цель (содержимое панели) больше окна: видна, если занимает большую часть видимой области
        if (seen > 0f && seen >= area.area * 0.5f) return Place(Kind.VISIBLE)
        // какая сторона кнопки дальше всего за краем видимой части - туда и листать
        val over = mapOf(
            Dir.RIGHT to (full.r - area.r), Dir.LEFT to (area.l - full.l),
            Dir.DOWN to (full.b - area.b), Dir.UP to (area.t - full.t)
        ).filterValues { it > 0f }
        val dir = over.maxByOrNull { it.value }?.key ?: return Place(Kind.PANEL_HIDDEN)
        return Place(Kind.SCROLL, dir)
    }

    /**
     * Подсказка для [Kind.SCROLL] (русский шаблон; перевод - таблица строк): где кнопка и куда вести пальцем.
     * Формулировка без двусмысленности «прокрутить вправо»: названо и где кнопка, и направление движения пальца.
     */
    fun hint(dir: Dir): String = when (dir) {
        Dir.RIGHT -> "«{}» правее, за краем панели «{}»: проведите по панели пальцем справа налево - кнопки уедут влево, и она появится"
        Dir.LEFT -> "«{}» левее, за краем панели «{}»: проведите по панели пальцем слева направо - кнопки уедут вправо, и она появится"
        Dir.DOWN -> "«{}» ниже, за краем панели «{}»: проведите по панели пальцем снизу вверх - список уедет вверх, и она появится"
        Dir.UP -> "«{}» выше, за краем панели «{}»: проведите по панели пальцем сверху вниз - список уедет вниз, и она появится"
    }

    /**
     * Название панели для подсказки «за краем панели …» из описания места в уроке [where]: часть до запятой, «;» или
     * скобки («строка рисунков, после …» -> «строка рисунков»); места вида «над холстом…» - «панель над холстом».
     */
    fun panelOf(where: String): String {
        val head = where.substringBefore(',').substringBefore(';').substringBefore(" (").trim()
        return when {
            Regex("^над холстом").containsMatchIn(head) -> "панель над холстом"
            head.startsWith("строка рисунков") -> "строка рисунков"
            else -> head
        }
    }

    /** Подставляет [label] и [panel] в шаблон [hint]. */
    fun fill(template: String, label: String, panel: String): String = template.replaceFirst("{}", label).replaceFirst("{}", panel)

    /**
     * Стрелка у края видимой части контейнера в сторону кнопки: центр стрелки (x, y) и угол (0 - вправо, 90 - вниз),
     * отступ [inset] внутрь от края. Стрелка рисуется без касаний (не перекрывает кнопки).
     */
    fun arrow(place: Place, full: Box, clip: Box?, viewport: Box, inset: Float): Triple<Float, Float, Float>? {
        if (place.kind != Kind.SCROLL || place.dir == null) return null
        val a = clip?.intersect(viewport) ?: viewport
        val cy = ((maxOf(full.t, a.t) + minOf(full.b, a.b)) / 2f).let { if (it.isFinite() && it in a.t..a.b) it else (a.t + a.b) / 2f }
        val cx = ((maxOf(full.l, a.l) + minOf(full.r, a.r)) / 2f).let { if (it.isFinite() && it in a.l..a.r) it else (a.l + a.r) / 2f }
        return when (place.dir) {
            Dir.RIGHT -> Triple(a.r - inset, cy, 0f)
            Dir.LEFT -> Triple(a.l + inset, cy, 180f)
            Dir.DOWN -> Triple(cx, a.b - inset, 90f)
            Dir.UP -> Triple(cx, a.t + inset, 270f)
        }
    }

    /**
     * Как попасть туда, где кнопка (для [Kind.NOT_MOUNTED] / [Kind.PANEL_HIDDEN]), по описанию места из урока [where]:
     * конкретное действие или null (тогда показывается само место).
     */
    fun route(where: String): String? = ROUTES.firstOrNull { it.first.containsMatchIn(where) }?.second

    /** Описание места из урока (регулярное выражение, без учёта регистра) -> как туда попасть. Порядок важен. */
    private val ROUTES: List<Pair<Regex, String>> = listOf(
        // 0.3.8: окно графика (урок «Ключи и графики»): сначала места внутри окна, потом - как его открыть
        "^.*под режимами" to "выберите режим цикла: «Повтор», «Туда-обратно» или «Со смещением» - ползунок появится под ними",
        "^.*вкладка «Безье»" to "откройте вкладку «Безье»; у физической кривой узлов нет - нажмите «Превратить в узлы»",
        "^.*окн[оеа] графика" to "откройте окно графика: поставьте плейхед на ключ ◆ (или выделите ключи) и нажмите «Кривые (Easing)» на панели таймлайна (на телефоне - под «Ещё» ⋮)",
        // 0.4.0: рисование поверх чистого холста
        "^.*(нижняя панель рисования|нижней панели рисования|верхние круглые кнопки)" to "включите полный экран (кнопка «Полный экран» вверху), затем круглую кнопку кисти в правом верхнем углу",
        "^.*(правый верхний угол|правом верхнем углу)" to "включите полный экран кнопкой «Полный экран» на верхней панели (на телефоне - под «Ещё» ⋮)",
        "^.*режиме «Кости»" to "переключите режим вверху на «Кости»",
        "^.*режиме «Сетка»" to "переключите режим вверху на «Сетка»",
        "^.*конструктора? кистей" to "откройте конструктор кистей: панель кисти над холстом → меню кистей → ⋮",
        "^.*строка рисунков" to "выберите слой в списке или на таймлайне - строка рисунков появится над дорожками",
        "^.*строка действий с ключами" to "выберите слой с ключами на таймлайне - строка появится над дорожками",
        "^.*Лассо" to "выберите инструмент «Лассо» в левой панели",
        "^.*(панель кисти|панели кисти|меню «Направляющие»|меню кистей)" to "выберите инструмент «Кисть» в левой панели - панель кисти появится над холстом",
        "^.*(правой панели|правая панель|над списком слоёв|Свойства)" to "откройте правую панель (кнопка «Правая панель» вверху или ручка у правого края холста) и нужную вкладку",
        "^.*меню «Действия»" to "откройте меню «Действия» (☰ вверху)",
        "^.*(панель инструментов таймлайна|первая строка таймлайна|панель воспроизведения)" to "разверните таймлайн (потяните его ручку вверх); на телефоне часть кнопок - под «Ещё» ⋮",
        "^.*выбраны слои" to "выберите слой на холсте или в списке слоёв"
    ).map { (re, r) -> Regex(re, RegexOption.IGNORE_CASE) to r }
}
