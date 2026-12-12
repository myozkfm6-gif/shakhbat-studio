package com.vibetoon.domain.paint

/**
 * 0.3.3: живой мазок песочницы конструктора кистей без лагов.
 *
 * Было (0.3.2): на каждое движение пальца песочница целиком пересчитывалась на GPU - все штампы всех мазков заново,
 * затем чтение всей картинки (до 1.5 Мп, 6 МБ) обратно в память и копия в Bitmap. Чем длиннее мазок и чем больше
 * экран планшета, тем медленнее: на мощных планшетах мазок отставал от пера.
 *
 * Стало: во время мазка на GPU уходят только новые штампы (очередь [queue] склеивает штампы, накопившиеся, пока
 * предыдущий запрос ещё рисуется: одновременно не больше одного запроса - естественный троттлинг по скорости GPU);
 * обратно читается только изменённый прямоугольник, он вклеивается в копию картинки [mirror] ([patch]).
 * Полный пересчёт - только при смене параметров кисти и размера поля ([setFull]).
 *
 * Границы мазков не склеиваются: «конец мазка» и «начало следующего» всегда в разных запросах (иначе буфер мазка
 * очистился бы раньше, чем прежний мазок ляжет на холст). Чистая логика - Release033BrushTest.
 */
class SandboxLive {
    companion object {
        const val RESET = 4
        const val BEGIN = 1
        const val END = 2
    }

    class Request(val dabs: FloatArray, val flags: Int) {
        val count: Int get() = dabs.size / DabStroker.STRIDE
    }

    private class Seg(var flags: Int) {
        var dabs = FloatArray(256)
        var size = 0
        var ended = false
        fun add(d: FloatArray) {
            if (size + d.size > dabs.size) dabs = dabs.copyOf(maxOf(dabs.size * 2, size + d.size))
            System.arraycopy(d, 0, dabs, size, d.size)
            size += d.size
        }
    }

    private val segs = ArrayDeque<Seg>()
    /** Запрос отправлен на GPU и ещё не вернулся. */
    var inFlight = false
        private set

    var width = 0
        private set
    var height = 0
        private set
    /** Копия картинки песочницы (RGBA premultiplied, строка 0 - верх) или null - картинки ещё нет. */
    var mirror: ByteArray? = null
        private set

    /** Новый мазок; [reset] - холст песочницы пуст (первый мазок после «Очистить» или смены размера). */
    fun begin(reset: Boolean) {
        segs.addLast(Seg(BEGIN or (if (reset) RESET else 0)))
    }

    /** Новые штампы текущего мазка. Без [begin] - игнорируются. */
    fun queue(d: FloatArray) {
        if (d.isEmpty()) return
        val s = segs.lastOrNull()?.takeIf { !it.ended } ?: return
        s.add(d)
    }

    /** Мазок закончен (буфер мазка ляжет на холст). */
    fun end() {
        segs.lastOrNull()?.takeIf { !it.ended }?.ended = true
    }

    /** Есть ли что отправлять. */
    val hasWork: Boolean get() = segs.firstOrNull()?.let { it.size > 0 || it.flags != 0 || it.ended } == true

    /** Следующий запрос (null - занято или нечего слать). Отметка [inFlight] ставится сразу. */
    fun next(): Request? {
        if (inFlight) return null
        val s = segs.firstOrNull() ?: return null
        if (s.size == 0 && s.flags == 0 && !s.ended) return null
        val flags = s.flags or (if (s.ended) END else 0)
        val d = s.dabs.copyOf(s.size)
        s.size = 0; s.flags = 0
        if (s.ended) segs.removeFirst()
        inFlight = true
        return Request(d, flags)
    }

    /** Запрос вернулся с GPU. */
    fun done() { inFlight = false }

    /** Всё сбросить (очистка, закрытие конструктора, полный пересчёт). */
    fun clear() {
        segs.clear(); inFlight = false; mirror = null; width = 0; height = 0
    }

    /** Отменить неотправленные запросы (полный пересчёт заменит картинку); идущий запрос остаётся в пути. */
    fun dropQueued() { segs.clear() }

    /** Полная картинка [w] x [h] после пересчёта; false - размер не сходится. */
    fun setFull(bytes: ByteArray?, w: Int, h: Int): Boolean {
        if (bytes == null || w <= 0 || h <= 0 || bytes.size < w.toLong() * h * 4) return false
        width = w; height = h
        mirror = bytes
        return true
    }

    /**
     * Вклеить прямоугольник [rect] = x, y, w, h (пиксели RGBA [bytes], строка 0 - верх). Копии ещё нет - создаётся
     * пустая картинка [w] x [h]. false - прямоугольник не помещается или данных не хватает (картинка не меняется).
     */
    fun patch(rect: IntArray, bytes: ByteArray?, w: Int, h: Int): Boolean {
        if (bytes == null || rect.size < 4 || w <= 0 || h <= 0) return false
        val x = rect[0]; val y = rect[1]; val rw = rect[2]; val rh = rect[3]
        if (rw <= 0 || rh <= 0 || x < 0 || y < 0 || x + rw > w || y + rh > h) return false
        if (bytes.size < rw.toLong() * rh * 4) return false
        if (mirror == null || width != w || height != h) { mirror = ByteArray(w * h * 4); width = w; height = h }
        val m = mirror!!
        for (row in 0 until rh) System.arraycopy(bytes, row * rw * 4, m, ((y + row) * w + x) * 4, rw * 4)
        return true
    }
}
