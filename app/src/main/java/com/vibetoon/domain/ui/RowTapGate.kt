package com.vibetoon.domain.ui

/**
 * 0.8.5: двойной тап по строке слоя или группы (таймлайн, панель слоёв) - «Имя слоя», без задержки обычного тапа.
 *
 * В 0.8.4 строка таймлайна ловила двойной тап через combinedClickable(onDoubleClick): так Compose ждёт ~300 мс, не
 * будет ли второго касания, и только потом выполняет обычный тап - выбор слоя и свёртка группы запаздывали на каждом
 * касании. Теперь первый тап срабатывает сразу, а второй тап по той же строке в пределах [windowMs] - переименование.
 * Если первый тап свернул или развернул группу, второй возвращает её как было ([Tap.revertToggle]): двойной тап по
 * группе только открывает имя, свёрнутость не меняется.
 */
class RowTapGate(val windowMs: Long = DOUBLE_TAP_MS) {
    /** [double] - это второй тап (переименование); [revertToggle] - вернуть свёртку группы, сделанную первым тапом. */
    data class Tap(val double: Boolean, val revertToggle: Boolean)

    private var lastId = NONE
    private var lastAt = 0L
    private var lastToggled = false

    /**
     * Тап по строке [rowId] в момент [nowMs]; [willToggle] - обычный тап свернёт или развернёт группу. Третий тап подряд
     * снова считается первым (тройной тап не открывает окно дважды).
     */
    fun onTap(rowId: Int, nowMs: Long, willToggle: Boolean): Tap {
        val dt = nowMs - lastAt
        if (rowId == lastId && dt in 0..windowMs) {
            val t = Tap(double = true, revertToggle = lastToggled)
            lastId = NONE
            return t
        }
        lastId = rowId; lastAt = nowMs; lastToggled = willToggle
        return Tap(double = false, revertToggle = false)
    }

    /** Забыть первый тап (мультивыделение, перетаскивание строки, Play). */
    fun reset() { lastId = NONE }

    companion object {
        /** Окно двойного тапа - как у системы (ViewConfiguration.getDoubleTapTimeout). */
        const val DOUBLE_TAP_MS = 300L
        private const val NONE = Int.MIN_VALUE
    }
}
