package com.vibetoon.domain.raster

/**
 * 0.8.16: защита «Заливки» от случайных касаний на сенсорном экране. Раньше заливка срабатывала в момент касания -
 * первое касание при попытке сдвинуть или приблизить холст двумя пальцами, смазанное или задетое касание сразу
 * заливало область (вплоть до всего холста). Теперь касание только «взводит» заливку, а выполняется она при
 * отпускании, если палец почти не сдвинулся ([slopPx]) и жест не прерван вторым пальцем (камера: сдвиг/зум) или
 * системой. Чистый Kotlin - проверяется юнит-тестами (Release0816Test).
 */
class FillTap(private val slopPx: Float) {
    private var x0 = 0f
    private var y0 = 0f
    /** Заливка взведена касанием и ждёт отпускания. */
    var armed = false
        private set
    /** Палец ушёл дальше [slopPx] - это перетаскивание/смаз, а не тап. */
    var moved = false
        private set

    fun down(x: Float, y: Float) { x0 = x; y0 = y; armed = true; moved = false }

    fun move(x: Float, y: Float) {
        if (!armed || moved) return
        if (!x.isFinite() || !y.isFinite()) { moved = true; return }
        val dx = x - x0; val dy = y - y0
        if (dx * dx + dy * dy > slopPx * slopPx) moved = true
    }

    /** Второй палец (сдвиг/зум холста), отмена системой, смена инструмента - заливки не будет. */
    fun cancel() { armed = false; moved = false }

    /** Отпускание: true - залить в точке касания ([x], [y]); взвод снимается в любом случае. */
    fun up(): Boolean {
        val ok = armed && !moved
        armed = false; moved = false
        return ok
    }

    val x: Float get() = x0
    val y: Float get() = y0
}
