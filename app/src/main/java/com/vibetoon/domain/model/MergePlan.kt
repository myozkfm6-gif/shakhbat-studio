package com.vibetoon.domain.model

/**
 * Спринт 54: план «Слить в один слой» (кнопка мультивыбора, «Слить вниз», «Слить все видимые»).
 *
 * Раньше «Слить вместе» всегда делало снимок текущего кадра в НОВЫЙ слой «Слияние (N)» в корне: ключи, кости и
 * деформеры пропадали, слой уезжал из своей группы. Теперь основной путь - как Merge Down в ToonSquid: верхние слои
 * накладываются в пиксели НИЖНЕГО выбранного слоя, а он сохраняет id, группу, ключи, привязку к кости, сетку и
 * эффекты (блик, слитый в анимированную чёлку, двигается вместе с ней). Снимок остаётся запасным путём для слоёв,
 * которые нельзя слить в пиксели (вектор, текст, видео, слои с эффектами/деформерами сверху). Группы никогда не
 * создаются: выбранная группа - отказ с подсказкой (раньше её молча пропускали). Чистая функция - unit-тест.
 *
 * 0.5.3: защита символов и покадровых слоёв. Плоское слияние (снимок кадра) с экземпляром символа или покадровым слоем
 * из нескольких рисунков молча уничтожало внутреннюю анимацию символа и все рисунки, кроме текущего (жалоба: «лицо»
 * символом + покадровые слои). Теперь вместо снимка - [Result.Guard]: пользователь выбирает [Choice] - группу или общий
 * символ (анимация сохраняется), копию кадра в новый слой (исходные слои остаются, скрытыми) или слияние с потерей.
 */
object MergePlan {
    /** Узел в выделении. Список передаётся снизу вверх (видимый порядок). */
    data class Node(
        val id: Int,
        val isGroup: Boolean = false,
        /** Растровые пиксели правятся напрямую (картинка без рисунков покадровки или слой PSD). */
        val pixel: Boolean = true,
        /** Может быть нижним (целевым): обычный режим наложения, без цветокоррекции и обрезки, не служит маской. */
        val targetOk: Boolean = true,
        /** Может быть верхним: без эффектов, деформеров, маски, пути, обрезки и цветокоррекции. */
        val plainTop: Boolean = true,
        val visible: Boolean = true,
        val locked: Boolean = false,
        /** Есть ключи, привязка к кости/слою или деформеры. */
        val animated: Boolean = false,
        /** 0.5.3: экземпляр символа - у него своя внутренняя анимация (формы, кадры, ключи времени). */
        val symbol: Boolean = false,
        /** 0.5.3: покадровый слой из нескольких рисунков - снимок оставил бы только рисунок текущего кадра. */
        val frames: Boolean = false
    )

    sealed class Result {
        data class Refuse(val reason: String) : Result()
        /** Пиксели [tops] (снизу вверх) накладываются на [target]; [topsAnimated] - ключи верхних застынут на текущем кадре. */
        data class Pixels(val target: Int, val tops: List<Int>, val targetAnimated: Boolean, val topsAnimated: Boolean) : Result()
        /** Запасной путь: снимок текущего кадра; [losesAnimation] - анимация будет запечена. */
        data class Snapshot(val leaves: List<Int>, val losesAnimation: Boolean) : Result()
        /**
         * 0.5.3: плоское слияние уничтожило бы анимацию символов [symbols] или рисунки покадровых слоёв [frames] -
         * сначала спросить пользователя ([Choice]); [leaves] - все выбранные слои снизу вверх.
         */
        data class Guard(val leaves: List<Int>, val symbols: List<Int>, val frames: List<Int>) : Result()
    }

    /** 0.5.3: что сделать со слоями, среди которых символ или покадровый слой. */
    enum class Choice {
        /** «Объединить в группу» - слои вместе, анимация каждого сохраняется (рекомендуется). */
        GROUP,
        /** «Создать общий символ» - слои становятся одним символом, внутренняя анимация сохраняется. */
        SYMBOL,
        /** «Запечь кадр в новый слой» - копия текущего кадра поверх; исходные слои не меняются и скрываются. */
        BAKE_COPY,
        /** «Слить с потерей анимации» - прежний снимок кадра, исходные слои удаляются (Undo вернёт). */
        FLATTEN
    }

    /** Варианты окна по порядку: сохраняющие анимацию - первыми; слияние с потерей - последним. */
    fun choices(): List<Choice> = listOf(Choice.GROUP, Choice.SYMBOL, Choice.BAKE_COPY, Choice.FLATTEN)

    /** Сохраняет ли вариант внутреннюю анимацию символов и все рисунки покадровых слоёв в проекте. */
    fun keepsAnimation(choice: Choice): Boolean = choice != Choice.FLATTEN

    const val GROUP = "Группы не сливаются: откройте группу и отметьте нужные слои внутри"
    const val TOO_FEW = "Для слияния нужно минимум два обычных слоя"
    const val LOCKED = "Слой заблокирован"
    const val HIDDEN = "Скрытый слой не сливается: включите глаз у всех сливаемых слоёв"

    fun plan(bottomUp: List<Node>): Result {
        if (bottomUp.any { it.isGroup }) return Result.Refuse(GROUP)
        if (bottomUp.size < 2) return Result.Refuse(TOO_FEW)
        if (bottomUp.any { it.locked }) return Result.Refuse(LOCKED)
        if (bottomUp.any { !it.visible }) return Result.Refuse(HIDDEN)
        val target = bottomUp.first()
        val tops = bottomUp.drop(1)
        // 0.5.3: символ и покадровый слой в пиксели не сливаются, а снимок уничтожил бы их анимацию - сначала спросить
        if (bottomUp.any { it.symbol || it.frames })
            return Result.Guard(bottomUp.map { it.id }, bottomUp.filter { it.symbol }.map { it.id }, bottomUp.filter { it.frames }.map { it.id })
        if (target.pixel && target.targetOk && tops.all { it.pixel && it.plainTop })
            return Result.Pixels(target.id, tops.map { it.id }, target.animated, tops.any { it.animated })
        return Result.Snapshot(bottomUp.map { it.id }, bottomUp.any { it.animated })
    }

    /**
     * Верхний слой выходит за рамку нижнего. Если нижний анимирован, лучше сохранить анимацию и обрезать край
     * (пользователь получает предупреждение); статичные слои без потерь сливаются снимком.
     */
    fun clipOutside(targetAnimated: Boolean): Boolean = targetAnimated

    /** 0.5.4: длина определения и режим экземпляра общего символа ([keepTiming]). */
    data class Timing(val duration: Int, val mode: Int)

    /**
     * 0.5.4: «Создать общий символ» не должен менять темп анимации: экземпляр «Играть один раз» от начала своей плашки
     * [clipStart] (внутренний кадр = кадр сцены − начало), длина определения - не меньше остатка проекта [projectFrames]
     * после начала плашки (иначе символ замер бы раньше, чем кончалась анимация слоёв).
     */
    fun keepTiming(symDur: Int, projectFrames: Int, clipStart: Int): Timing =
        Timing(maxOf(symDur, projectFrames - clipStart.coerceAtLeast(0), 1), com.vibetoon.domain.project.SymbolPlayback.ONCE)

    /**
     * 0.5.3: «Запечь кадр в новый слой» - куда встаёт новый слой в корневом порядке [rootBottomUp] (снизу вверх): сразу
     * над [anchor] (верхний из сливаемых или его корневая группа); нет якоря в корне - наверх.
     */
    fun bakeOrder(rootBottomUp: List<Int>, anchor: Int?, newId: Int): List<Int> =
        if (anchor != null && anchor in rootBottomUp) rootBottomUp.flatMap { if (it == anchor) listOf(it, newId) else listOf(it) }
        else rootBottomUp + newId
}
