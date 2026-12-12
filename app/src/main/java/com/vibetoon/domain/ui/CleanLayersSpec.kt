package com.vibetoon.domain.ui

/**
 * 0.4.1: панель «Слои» в рисовании поверх чистого холста - крупная и понятная, как в ibisPaint: большие строки-карточки
 * с миниатюрой, глазом и непрозрачностью, под списком - ползунок непрозрачности выбранного слоя с «−/+» и крупные
 * действия с подписями. Без лишних режимов (мультивыбор, вид «Список», кости, маски - в обычной вкладке «Слои»).
 *
 * Добавление слоя - одна большая кнопка «Слой для рисования» (раньше в быстром меню было «Пиксельный», и новичок
 * не понимал, какой слой выбрать); рядом «Ещё» - покадровая анимация и папка, тоже простыми словами.
 *
 * 0.4.2: художникам нужны профессиональные функции и здесь - вернулись замок прозрачности (Alpha Lock), обтравочная маска
 * (Clip), список режимов наложения как в ibisPaint, замок слоя на строке и добавление векторного слоя и группы.
 *
 * Чистая логика (размеры, порядок, подписи, шаг непрозрачности), unit-тесты ([com.vibetoon.Release041CleanLayersTest],
 * [com.vibetoon.Release042Test]).
 */
object CleanLayersSpec {
    /** Высота строки-карточки: не меньше 56 dp (миниатюра 44+ dp и глаз 44 dp помещаются с отступами). */
    fun rowDp(tablet: Boolean): Float = if (tablet) 76f else 64f
    fun thumbDp(tablet: Boolean): Float = rowDp(tablet) - 12f
    /** Кнопка глаза и кнопки действий - не меньше минимального касания. */
    const val BUTTON_DP = CleanDrawLayout.MIN_TOUCH_DP + 4f

    /** 0.4.3: промежуток между строками, ширина ручки ≡, зона автопрокрутки у края списка и наибольший шаг за кадр. */
    const val ROW_GAP_DP = 4f
    const val HANDLE_DP = 36f
    const val DRAG_EDGE_DP = 48f
    const val DRAG_STEP_DP = 16f

    /**
     * 0.4.3: над каким слоем встаёт новый: над выбранным (та же папка, соседнее место - сразу видно, где он), если выбранный
     * есть в списке [ids]; иначе null - наверх списка (там, где начинается видимая часть).
     */
    fun addAbove(selected: Int?, ids: List<Int>): Int? = selected?.takeIf { it in ids }

    /** 0.4.3: строку [offset]..[offset]+[size] нужно докрутить в окно [viewStart]..[viewEnd] (null - строка вне экрана). */
    fun needsScroll(offset: Int?, size: Int, viewStart: Int, viewEnd: Int): Boolean =
        offset == null || offset < viewStart || offset + size > viewEnd

    /** 0.4.5: длина имени слоя (как в LayerProps.normalized). */
    const val MAX_NAME = 80

    /**
     * 0.4.5: новое имя из окна «Имя слоя» (долгое нажатие на строку): управляющие символы и переводы строк убираются,
     * пробелы по краям - тоже, не длиннее [MAX_NAME]. null - менять нечего (пусто или то же имя [current]).
     */
    fun renamed(input: String, current: String?): String? {
        val t = input.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().take(MAX_NAME).trim()
        return t.takeIf { it.isNotEmpty() && it != current }
    }

    /**
     * 0.5.3: окно «Имя слоя» открывается с выделенным целиком текущим именем (начало, конец выделения): первая же буква
     * заменяет имя, стереть его - одна клавиша. Имя длиннее [MAX_NAME] обрезается так же, как при вводе.
     */
    fun renameStart(current: String?): Pair<String, IntRange> {
        val t = (current ?: "").take(MAX_NAME)
        return t to (0 until t.length)
    }

    /** 0.5.3: «Готово» доступно, только если имя изменится (пустое и прежнее имя - нет, как [renamed]). */
    fun canRename(input: String, current: String?): Boolean = renamed(input, current) != null

    enum class Add { DRAWING, VECTOR, FRAMES, FOLDER, IMAGE, REFERENCE }
    enum class Action { UP, DOWN, DUPLICATE, MERGE_DOWN, CLEAR, DELETE }

    /** Большая кнопка - первая; остальные - в «Ещё». */
    val ADD = listOf(Add.DRAWING, Add.VECTOR, Add.FRAMES, Add.FOLDER, Add.IMAGE, Add.REFERENCE)

    /**
     * 0.4.7: вставка PNG/JPEG прямо в режиме рисования. Картинка - новый слой: вписывается в холст целиком (пропорции,
     * по центру), затем включается «Трансформ» для размещения. «Референс» встаёт ПОД выбранный слой с прозрачностью
     * [REFERENCE_OPACITY] - поза/образец просвечивает, а рисуете на слое выше. Одна запись Undo на вставку.
     */
    data class ImagePlacement(val below: Boolean, val opacity: Float)
    const val REFERENCE_OPACITY = 0.5f
    /** Типы файлов окна выбора: PNG (с прозрачностью) и JPEG. */
    val IMAGE_TYPES = arrayOf("image/png", "image/jpeg")
    fun isImage(a: Add): Boolean = a == Add.IMAGE || a == Add.REFERENCE
    fun placement(a: Add): ImagePlacement? = when (a) {
        Add.IMAGE -> ImagePlacement(below = false, opacity = 1f)
        Add.REFERENCE -> ImagePlacement(below = true, opacity = REFERENCE_OPACITY)
        else -> null
    }
    val ACTIONS = listOf(Action.UP, Action.DOWN, Action.DUPLICATE, Action.MERGE_DOWN, Action.CLEAR, Action.DELETE)

    fun addTitle(a: Add): String = when (a) {
        Add.DRAWING -> "Слой для рисования"
        Add.VECTOR -> "Векторный слой"
        Add.FRAMES -> "Покадровая анимация (лесенка)"
        Add.FOLDER -> "Группа (папка)"
        Add.IMAGE -> "Картинка (PNG/JPEG)"
        Add.REFERENCE -> "Референс под слоем"
    }

    fun addHint(a: Add): String = when (a) {
        Add.DRAWING -> "Пустой прозрачный слой: рисуйте кистью, стирайте ластиком"
        Add.VECTOR -> "Линии и фигуры остаются гладкими при любом увеличении"
        Add.FRAMES -> "Слой, где у каждого кадра свой рисунок: «+ Кадр» на таймлайне"
        Add.FOLDER -> "Группа: соберите в неё слои, чтобы двигать и прятать их вместе"
        Add.IMAGE -> "Новый слой над выбранным: картинка вписывается в холст, разместите её рамкой «Трансформ»"
        Add.REFERENCE -> "Образец позы под выбранным слоем, прозрачность 50%: обводите на слое выше"
    }

    fun actionTitle(a: Action): String = when (a) {
        Action.UP -> "Выше"
        Action.DOWN -> "Ниже"
        Action.DUPLICATE -> "Копия"
        Action.MERGE_DOWN -> "Слить вниз"
        Action.CLEAR -> "Очистить"
        Action.DELETE -> "Удалить"
    }

    /** Действия, доступные слою: у папки нет «Слить вниз» и «Очистить». */
    fun actionsFor(isGroup: Boolean): List<Action> =
        if (isGroup) ACTIONS.filter { it != Action.MERGE_DOWN && it != Action.CLEAR } else ACTIONS

    /** Тип слоя простыми словами (подпись под именем): «Картинка» без кадров - рисунок, с кадрами - покадровый. */
    fun friendlyType(type: String, frames: Boolean): String = when {
        frames -> "Покадровый"
        type == "Картинка" || type == "Пиксели" -> "Рисунок"
        type == "Группа" -> "Папка"
        else -> type
    }

    /**
     * 0.4.2: режимы наложения в порядке и с названиями как в ibisPaint (ключи - те же 4-символьные ключи PSD, что в обычной
     * вкладке «Слои» и в рендере, см. LayerBlend). Названия русские: перевод EN/zh-CN - через таблицу строк.
     */
    val BLEND_MODES: List<Pair<String, String>> = listOf(
        "norm" to "Обычный", "mul " to "Умножение", "lddg" to "Сложение", "over" to "Перекрытие",
        "dark" to "Затенение", "lite" to "Осветление", "scrn" to "Экран (смешивание)", "sLit" to "Мягкий свет",
        "div " to "Осветление основы", "idiv" to "Затемнение основы"
    )

    fun blendTitle(key: String): String = BLEND_MODES.firstOrNull { it.first == key }?.second ?: "Обычный"

    /** 0.4.2: переключатели выбранного слоя (как в ibisPaint): замок прозрачности и обтравочная маска; у папки их нет. */
    enum class Prop { ALPHA_LOCK, CLIP }

    fun propsFor(isGroup: Boolean): List<Prop> = if (isGroup) emptyList() else listOf(Prop.ALPHA_LOCK, Prop.CLIP)

    fun propTitle(p: Prop): String = when (p) {
        Prop.ALPHA_LOCK -> "Замок прозрачности"
        Prop.CLIP -> "Обтравочная маска"
    }

    /** Короткая метка на строке слоя (значки: α - замок прозрачности, ↳ - обтравка, режим - если не «Обычный»). */
    fun badges(alphaLock: Boolean, clip: Boolean, blend: String): String = buildList {
        if (clip) add("↳")
        if (alphaLock) add("α")
        if (blend != "norm" && BLEND_MODES.any { it.first == blend }) add("◐")
    }.joinToString(" ")

    /** «−/+» у ползунка непрозрачности: шаг 1 %, 0..100 %. */
    fun opacityStep(opacity: Float, deltaPercent: Int): Float {
        val cur = if (opacity.isFinite()) Math.round(opacity.coerceIn(0f, 1f) * 100f) else 100
        return ((cur + deltaPercent).coerceIn(0, 100)) / 100f
    }

    fun percent(opacity: Float): String = "${Math.round((if (opacity.isFinite()) opacity else 1f).coerceIn(0f, 1f) * 100f)}%"

    /** Ширина карточки слоёв: шире обычных всплывающих панелей (как в ibisPaint), но в пределах экрана. */
    fun panelWidth(s: CleanDrawLayout.Spec): Float {
        val tablet = minOf(s.widthDp, s.heightDp) >= 600f
        val room = s.widthDp - CleanDrawLayout.EDGE_DP - CleanDrawLayout.bottomPanelEndInset(s)
        // низкий ландшафт телефона: список и управление стоят рядом - карточке нужна ширина, высоты мало
        val cap = if (tablet) 480f else if (s.topVertical) SIDE_PANEL_MAX_DP else 420f
        return minOf(room, cap)
    }

    /** Шапка панели: кнопка «Слой для рисования» и «Ещё». */
    const val HEADER_DP = BUTTON_DP + 6f
    /**
     * Управление выбранным слоем под списком: разделитель, строка непрозрачности, строка режима наложения с замком
     * прозрачности и обтравкой (0.4.2), строка действий.
     */
    const val CONTROLS_DP = 8f + BUTTON_DP + BUTTON_DP + BUTTON_DP + 8f
    /** Колонка управления справа от списка (низкий ландшафт): 3 действия в ряд по 72 dp + отступы. */
    const val SIDE_CONTROLS_DP = 3 * 72f + 24f
    const val SIDE_PANEL_MAX_DP = 600f

    /**
     * Управление выбранным слоем - справа от списка, если под ним списку остаётся меньше двух строк (телефон в
     * альбомной ориентации): иначе в низком окне виден бы был один слой или меньше. [heightDp] - высота панели.
     */
    fun sideBySide(heightDp: Float, tablet: Boolean): Boolean = heightDp - HEADER_DP - CONTROLS_DP < 2 * rowDp(tablet)

    /** Сколько строк списка видно целиком при высоте панели [heightDp]. */
    fun visibleRows(heightDp: Float, tablet: Boolean): Int {
        val list = heightDp - HEADER_DP - (if (sideBySide(heightDp, tablet)) 0f else CONTROLS_DP)
        return (list / (rowDp(tablet) + 4f)).toInt().coerceAtLeast(0)
    }
}
