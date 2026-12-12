package com.vibetoon.domain.ui

/**
 * 0.5.2: пипетка с «каплей» (как в ibisPaint). Пока палец или перо прижаты (инструмент «Пипетка» или долгое нажатие
 * на холсте или в окне референса), над точкой касания висит капля - круг с цветом под остриём; цвет обновляется на
 * лету, пока палец движется, и применяется, когда палец отпущен.
 *
 * Чтение пикселя холста идёт через GL-поток (после ближайшего кадра) - запросы не копятся: пока ждём ответ, новые
 * точки только запоминаются (последняя), после ответа запрашивается самая свежая. Отпустили палец, а ответ на
 * последнюю точку ещё в пути - цвет применится, когда он придёт. Цвет null - под остриём нет цвета (мимо холста или
 * прозрачный пиксель референса): капля пустая, при отпускании цвет не меняется.
 * Чистая логика без Android - JVM-тесты.
 */
class EyedropperSession {
    enum class Source { CANVAS, REFERENCE }

    /** Капля: источник, точка острия (координаты слоя, где она рисуется) и цвет ARGB под остриём (null - нет). */
    data class Loupe(val source: Source, val x: Float, val y: Float, val color: Int?, val sampled: Boolean = false)

    data class Point(val x: Float, val y: Float)

    /** Ответ на пиксель: [next] - запросить следующую точку, [commit] - применить цвет (сеанс закончен). */
    data class Step(val next: Point?, val commit: Int?, val finished: Boolean = false)

    var loupe: Loupe? = null
        private set
    /** Номер сеанса: ответы прошлых сеансов отбрасываются. */
    var token: Int = 0
        private set
    private var inFlight = false
    private var pending: Point? = null
    private var ending = false

    val active: Boolean get() = loupe != null
    val waitingToCommit: Boolean get() = ending

    /** Начало: точка, которую надо прочитать сразу. */
    fun begin(source: Source, x: Float, y: Float): Point {
        token++
        loupe = Loupe(source, x, y, null)
        inFlight = true; pending = null; ending = false
        return Point(x, y)
    }

    /** Палец сдвинулся: точка для чтения сейчас или null (ждём ответ - точка запомнена). */
    fun move(x: Float, y: Float): Point? {
        val l = loupe ?: return null
        if (ending || !x.isFinite() || !y.isFinite()) return null
        loupe = l.copy(x = x, y = y)
        if (inFlight) { pending = Point(x, y); return null }
        inFlight = true
        return Point(x, y)
    }

    /** Пришёл цвет [color] сеанса [forToken]. */
    fun result(forToken: Int, color: Int?): Step {
        val l = loupe ?: return Step(null, null)
        if (forToken != token) return Step(null, null)
        inFlight = false
        loupe = l.copy(color = color, sampled = true)
        val p = pending
        pending = null
        if (p != null) { inFlight = true; return Step(p, null) }
        if (ending) { finish(); return Step(null, color, finished = true) }
        return Step(null, null)
    }

    /**
     * Палец отпущен ([commit] = true) или жест отменён. Возвращает цвет, который надо применить сейчас, или null:
     * отмена, цвета нет или ответ ещё в пути (тогда цвет придёт в [result]).
     */
    fun end(commit: Boolean): Int? {
        val l = loupe ?: return null
        if (!commit) { finish(); return null }
        if (inFlight || pending != null) { ending = true; return null }
        finish()
        return if (l.sampled) l.color else null
    }

    /** Страховка: ответ так и не пришёл (GL не рисует) - применить последний известный цвет и закончить. */
    fun forceEnd(forToken: Int): Int? {
        val l = loupe ?: return null
        if (forToken != token || !ending) return null
        finish()
        return if (l.sampled) l.color else null
    }

    private fun finish() {
        loupe = null; inFlight = false; pending = null; ending = false
    }

    companion object {
        /**
         * Цвет пикселя референса для кисти: ARGB без premultiply (как Bitmap.getPixel). Прозрачный (альфа 0) - цвета
         * нет; полупрозрачный - его настоящий цвет, непрозрачным (кисть берёт цвет, прозрачность - у кисти).
         */
        fun opaqueOrNull(argb: Int): Int? {
            val a = (argb ushr 24) and 0xFF
            if (a == 0) return null
            return argb or (0xFF shl 24)
        }

        /** Капля над остриём: центр круга на [lift] выше острия (dp), чтобы цвет не закрывал палец. */
        const val LIFT_DP = 58f
        const val RADIUS_DP = 30f
    }
}
