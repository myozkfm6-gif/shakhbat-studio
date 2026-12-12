package com.vibetoon.domain.render

import java.util.concurrent.atomic.AtomicBoolean

/**
 * 0.4.0: сцена кадра и рисунки покадровых слоёв этого кадра появляются на экране вместе.
 *
 * Было: при смене кадра сцена уходила в GL сразу, а рисунок покадрового слоя декодировался и грузился чуть позже -
 * один-два vsync на экране была сцена нового кадра с рисунком старого (мигание коротких кадров при Play и протяжке).
 *
 * Теперь смена кадра «взводит» барьер ([arm]); каждая начатая подмена рисунка берёт [Hold] и отпускает его, как
 * только загрузка поставлена в очередь GL. GL-поток забирает новую сцену только когда барьер снят ([settled]) - тогда
 * сцена и загрузки рисунков применяются в одном кадре. Барьер не держит дольше таймаута (медленный диск, сохранение
 * рисунка): тогда сцена показывается как раньше. Повторный [arm] (следующий кадр) делает прежние Hold недействительными.
 * Без Android - JVM-тест; потокобезопасен (UI-поток, пул декодирования, GL-поток).
 */
class ScenePresentFence(private val clock: () -> Long = System::nanoTime) {
    private val lock = Any()
    private var gen = 0L
    private var pending = 0
    private var deadline = 0L

    /** Вызывается, когда барьер снят отпусканием последнего Hold (из потока, который его отпустил). */
    @Volatile var onSettled: (() -> Unit)? = null

    /** Удержание барьера одной подменой рисунка; [release] можно вызывать повторно - считается один раз. */
    inner class Hold internal constructor(private val g: Long) {
        private val done = AtomicBoolean(false)
        fun release() { if (done.compareAndSet(false, true)) releaseGen(g) }
    }

    /** Новый кадр: прежние удержания недействительны; возвращает удержание «кадр собирается» (отпустить после запуска подмен). */
    fun arm(timeoutNanos: Long): Hold = synchronized(lock) {
        gen++
        pending = 1
        deadline = clock() + timeoutNanos.coerceAtLeast(0L)
        Hold(gen)
    }

    /** Удержание для ещё одной подмены рисунка; null - барьер не взведён или уже снят (подмена вне смены кадра). */
    fun hold(): Hold? = synchronized(lock) {
        if (pending <= 0 || clock() >= deadline) null else { pending++; Hold(gen) }
    }

    private fun releaseGen(g: Long) {
        val settledNow = synchronized(lock) {
            if (g != gen || pending <= 0) false else { pending--; pending == 0 }
        }
        if (settledNow) onSettled?.invoke()
    }

    /** Можно показывать новую сцену: все подмены поставлены в очередь или вышел таймаут. */
    fun settled(): Boolean = synchronized(lock) { pending <= 0 || clock() >= deadline }

    /** Сколько ещё ждать до таймаута (нс, 0 - уже можно). */
    fun remainingNanos(): Long = synchronized(lock) { if (pending <= 0) 0L else (deadline - clock()).coerceAtLeast(0L) }

    /** Число незавершённых удержаний текущего кадра (для тестов и метрик). */
    fun pendingCount(): Int = synchronized(lock) { pending }
}
