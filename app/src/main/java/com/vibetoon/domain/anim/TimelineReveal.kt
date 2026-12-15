package com.vibetoon.domain.anim

import com.vibetoon.domain.model.TreeRow
import com.vibetoon.domain.project.Clip
import com.vibetoon.domain.project.FrameCell
import com.vibetoon.domain.project.FrameMath
import com.vibetoon.nativebridge.LayerInfo
import com.vibetoon.nativebridge.LayerKind

/**
 * 0.8.3: созданный или изменённый слой и рисунок сразу и точно видны на таймлайне.
 *
 * Было (проверка 0.8.2 на устройстве): новый слой или новый рисунок покадрового слоя появлялся в списке слоёв и в
 * уведомлении, но не на таймлайне. Причины, найденные в коде:
 *  1. Покадровый слой, поставленный плашкой на отрезок (например, между флажками): «+ Кадр», «Дубль кадра», «Вставить»
 *     и перенос рисунка ставили рисунок за край плашки. Рисунки лежат на кадрах проекта, а плашка - окно видимости, -
 *     новый рисунок был скрыт и на холсте, и на таймлайне (полоска рисунков обрезается краем плашки). Теперь плашка
 *     растёт ровно до нового рисунка ([coverClip]) в той же записи Undo.
 *  2. Новый слой внутри свёрнутой группы: строка не попадала в дерево таймлайна (вид «Список» панели слоёв показывает
 *     дерево развёрнутым). Теперь группы-предки нового слоя раскрываются ([expandFor]).
 *  3. «Режим ключей» показывал только слои с ключами: новый слой и покадровый слой без ключей пропадали. Теперь в
 *     режиме видны и слои с рисунками, и выбранный слой ([keyModeIds]).
 *  4. Сдвиг маркеров формы символа переносил рисунки участников, но полоски рисунков таймлайна не пересчитывались.
 * Чистые функции - Release083TimelineRevealTest.
 */
object TimelineReveal {

    /**
     * Плашка [clip], расширенная так, чтобы отрезок кадров [from, to) был внутри неё, или null - менять нечего:
     * отрезок уже виден, отрезок пустой, или плашка не «прямая» (скорость не 1x, реверс, стоп-кадр, цикл - там кадр
     * проекта не совпадает с кадром рисунка, и рост плашки сдвинул бы показ). [onlyIfStartOutside] - расширять, только
     * если начало отрезка вне плашки (перенос рисунка: рисунок, начатый внутри плашки, остаётся как был).
     * Результат - в границах проекта [duration]; остальные поля плашки сохраняются.
     */
    fun coverClip(clip: Clip, from: Int, to: Int, duration: Int, onlyIfStartOutside: Boolean = false): Clip? {
        if (duration < 1 || to <= from) return null
        if (clip.speed != 1f || clip.reverse || clip.freeze || clip.loop) return null
        val f = from.coerceIn(0, duration - 1)
        val t = to.coerceIn(f + 1, duration)
        val startInside = f >= clip.start && f < clip.end
        if (onlyIfStartOutside && startInside) return null
        if (f >= clip.start && t <= clip.end) return null
        val s = minOf(clip.start, f)
        val e = maxOf(clip.end, t)
        val out = Clip.clamped(s, e, duration, clip)
        return out.takeIf { it != clip }
    }

    /**
     * Отрезок рисунка, видимого на кадре [frame]: [начало, конец). Конец - своя длина рисунка, иначе до следующего
     * рисунка, но не дальше [fallbackLen] кадров (последний рисунок без длины тянется до конца проекта - плашку до
     * конца проекта не растягиваем). null - рисунков нет.
     */
    fun cellRange(cells: List<FrameCell>, frame: Int, duration: Int, fallbackLen: Int): IntArray? {
        val c = FrameMath.active(cells, frame) ?: return null
        val spanEnd = FrameMath.end(cells, c, duration)
        val end = if (c.hold > 0) c.start + c.hold else minOf(spanEnd, c.start + fallbackLen.coerceAtLeast(1))
        return intArrayOf(c.start, maxOf(end, c.start + 1))
    }

    /** id слоёв, которых не было в [before] (первое построение после открытия проекта - [before] пустой - не в счёт). */
    fun newIds(before: Set<Int>, after: Collection<Int>): Set<Int> =
        if (before.isEmpty()) emptySet() else after.filterTo(HashSet()) { it !in before }

    /**
     * Набор свёрнутых групп без групп-предков слоёв [ids]: новый слой не прячется в свёрнутой папке. Если раскрывать
     * нечего - тот же объект [collapsed] (без лишней пересборки строк). Циклы в иерархии не зацикливают.
     */
    fun expandFor(ids: Collection<Int>, layers: List<LayerInfo>, collapsed: Set<Int>): Set<Int> {
        if (ids.isEmpty() || collapsed.isEmpty()) return collapsed
        val parentOf = HashMap<Int, Int>(layers.size * 2).apply { for (l in layers) put(l.id, l.parentId) }
        var out: HashSet<Int>? = null
        for (id in ids) {
            val seen = HashSet<Int>()
            var p = parentOf[id] ?: continue
            while (p >= 0 && seen.add(p)) {
                if (p in collapsed) (out ?: HashSet(collapsed).also { out = it }).remove(p)
                p = parentOf[p] ?: break
            }
        }
        return out ?: collapsed
    }

    /**
     * Слои, видимые в «Режиме ключей»: слои с ключами [keyed], покадровые слои с рисунками [cellIds] (их рисунки - те же
     * опорные кадры) и выбранные слои [selection] (только что созданный слой виден сразу). Группы-предки добавляет
     * [KeyMode.rows].
     */
    fun keyModeIds(keyed: Set<Int>, cellIds: Collection<Int>, selection: Collection<Int>): Set<Int> {
        if (cellIds.isEmpty() && selection.isEmpty()) return keyed
        val out = HashSet<Int>(keyed)
        out += cellIds
        out += selection
        return out
    }

    /** Строки «Режима ключей» с учётом [keyModeIds]: рисунки и выбор добавляют только слои (выбранная группа - нет). */
    fun keyModeRows(rows: List<TreeRow>, keyed: Set<Int>, cellIds: Collection<Int>, selection: Collection<Int>): List<TreeRow> {
        val plain = HashSet<Int>(rows.size * 2)
        for (r in rows) if (r.layer.kind == LayerKind.LAYER) plain += r.layer.id
        return KeyMode.rows(rows, keyModeIds(keyed, cellIds.filter { it in plain }, selection.filter { it in plain }))
    }

    /**
     * Полоска рисунка покадрового слоя на таймлайне: [начало, конец) в кадрах и признак «за плашкой». Рисунок, который
     * начинается внутри плашки, обрезается её краем (как раньше); рисунок целиком за плашкой показывается своей длиной,
     * но бледно - он есть, но скрыт плашкой (раньше - узкая чёрточка в 1 кадр, которую не было видно).
     */
    fun cellStrip(spanStart: Int, spanEnd: Int, clipStart: Int, clipEnd: Int): Triple<Int, Int, Boolean> {
        val outside = spanStart >= clipEnd || spanEnd <= clipStart
        if (outside) return Triple(spanStart, maxOf(spanEnd, spanStart + 1), true)
        val end = minOf(spanEnd, maxOf(clipEnd, spanStart + 1))
        return Triple(spanStart, end, false)
    }

    /**
     * Прокрутка строк таймлайна к строке выбранного слоя [top]..[bottom] (px содержимого) при прокрутке [scroll], высоте
     * окна [viewport] и пределе [max]. [newSelection] - выбран другой слой: к верху строки, как раньше. Иначе (строка
     * сменила место: создан слой, свёрнута папка) - только если строка не видна целиком; null - прокручивать не нужно.
     */
    fun rowScrollTarget(top: Int, bottom: Int, scroll: Int, viewport: Int, max: Int, newSelection: Boolean): Int? {
        val hi = max.coerceAtLeast(0)
        if (newSelection) return top.coerceIn(0, hi)
        if (viewport <= 0) return null
        if (top >= scroll && bottom <= scroll + viewport) return null
        val target = if (top < scroll || bottom - top >= viewport) top else bottom - viewport
        return target.coerceIn(0, hi).takeIf { it != scroll }
    }
}
