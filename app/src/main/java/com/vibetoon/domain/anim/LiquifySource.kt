package com.vibetoon.domain.anim

import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath

/**
 * 0.5.3: откуда Liquify берёт пиксели и когда его рабочий буфер ещё годится.
 *
 * Баг (жалоба пользователя, видео): покадровая анимация, «+ Кадр» / «Дубль кадра» / «Вставить» между рисунками,
 * 4+ мазка кистью, затем Liquify - поверх рисунка кадра проявлялся ПЕРВЫЙ кадр анимации, а Undo оставлял квадратные
 * обрывки мазков. Причина: Liquify брал файл СЛОЯ (`MediaItem.file` - это рисунок первого кадра: при первом «+ Кадр»
 * список рисунков начинается с `FrameCell(0, m.file)`), а не рисунок кадра под плейхедом. Пока мазки кисти не были
 * записаны в файл, Liquify читал текстуру (правильно); после автосохранения (обычно как раз через несколько мазков)
 * - декодировал файл первого кадра, деформировал его и загружал ЦЕЛИКОМ в текстуру слоя. Патч Undo («до») тоже был из
 * первого кадра: Undo возвращал в прямоугольник мазка чужие пиксели, а Undo штрихов кисти - свои прямоугольники
 * поверх - отсюда «окаймовки». К тому же буфер держался на слой, а не на рисунок: после смены кадра следующий мазок
 * мог деформировать рисунок прошлого кадра.
 *
 * Теперь: (1) рисунок - тот, что показан на кадре ([pick]); пока рисунок кадра подменяется или после Play ещё не лёг в
 * текстуру - мазок не начинается; в пустом промежутке рисунка нет; (2) рабочий буфер привязан к [Key] - слой, файл
 * рисунка и поколение содержимого слоя (меняется при любой правке пикселей не самим Liquify, при подмене рисунка и
 * шагах истории); (3) мазок обновляет в текстуре только изменённые прямоугольники, а не всю текстуру. Чистые функции -
 * JVM-тесты.
 */
object LiquifySource {
    /** Рабочий буфер Liquify годен, пока совпадают слой [layer], файл рисунка [file] и поколение содержимого [gen]. */
    data class Key(val layer: Int, val file: String, val gen: Long)

    /** Что деформировать на текущем кадре. */
    sealed class Pick {
        /** Рисунок [file] (у слоя без кадров - его файл, у покадрового - рисунок кадра). */
        data class Drawing(val file: String) : Pick()
        /** Покадровый слой в пустом промежутке (прежний рисунок закончился своей длиной): деформировать нечего. */
        object EmptyFrame : Pick()
        /** Рисунок кадра ещё не в текстуре слоя (подмена рисунка, после Play): мазок по прежнему рисунку испортил бы его. */
        object Loading : Pick()
    }

    /**
     * Рисунок для Liquify на кадре [frame]. [baseFile] - файл слоя (у покадрового слоя это рисунок первого кадра!),
     * [cells] - рисунки слоя, [shown] - рисунок, который сейчас лежит в текстуре слоя, [swapping] - идёт подмена
     * рисунка, [playHold] - после Play полный рисунок ещё грузится (на экране - текстура Play).
     */
    fun pick(baseFile: String, cells: List<FrameCell>, frame: Int, duration: Int, shown: String?, swapping: Boolean, playHold: Boolean): Pick {
        if (cells.isEmpty()) return if (swapping) Pick.Loading else Pick.Drawing(baseFile)
        val cell = FrameMath.visible(cells, frame, duration) ?: return Pick.EmptyFrame
        if (swapping || playHold || shown != cell.file) return Pick.Loading
        return Pick.Drawing(cell.file)
    }

    /** Откуда читать пиксели: файл, если он есть и текстура не новее; иначе текстура слоя (то, что видно на экране). */
    enum class From { FILE, TEXTURE }

    fun from(fileExists: Boolean, textureNewer: Boolean): From = if (fileExists && !textureNewer) From.FILE else From.TEXTURE

    /** Пиксели из файла годятся, только если их размер - размер текстуры слоя ([texture] null - размер ещё не известен). */
    fun sizeMatches(w: Int, h: Int, texture: IntArray?): Boolean =
        w > 0 && h > 0 && (texture == null || texture.size < 2 || (texture[0] == w && texture[1] == h))

    /** Участок мазка можно класть прямо в текстуру: её размер известен и равен размеру буфера w x h. */
    fun sizeKnownAndMatches(w: Int, h: Int, texture: IntArray?): Boolean =
        w > 0 && h > 0 && texture != null && texture.size >= 2 && texture[0] == w && texture[1] == h

    /** Можно ли продолжить с буфером [buffer] для цели [want]: только тот же слой, тот же рисунок и то же поколение. */
    fun reuse(buffer: Key?, want: Key): Boolean = buffer != null && buffer == want

    /**
     * Буфер с ключом [buffer] после собственной правки Liquify: поколение слоя [layer] сменилось с [before] на [after] -
     * ключ догоняет его. Если до правки буфер уже отставал (слой правил кто-то другой), ключ не трогается: следующий
     * мазок перечитает пиксели.
     */
    fun afterOwnEdit(buffer: Key?, layer: Int, before: Long, after: Long): Key? =
        if (buffer != null && buffer.layer == layer && buffer.gen == before) buffer.copy(gen = after) else buffer
}
