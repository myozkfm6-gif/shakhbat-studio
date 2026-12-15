package com.vibetoon.domain.render

/**
 * 0.6.0: после открытия проекта холст перерисовывается сам, пока рисунки слоёв не легли в видеопамять.
 *
 * Жалоба: при открытии проекта калька видна, а линия текущего кадра появляется только после первого касания. Холст
 * рисуется по запросу (RENDERMODE_WHEN_DIRTY): если последняя загрузка рисунка легла в текстуру уже после последнего
 * запрошенного кадра (подмена кадра отказалась из-за устаревшего билета, барьер показа снялся без нового кадра), то
 * следующий кадр рисовался только по касанию. Теперь после открытия кадры запрашиваются каждые [STEP_MS], пока идут
 * загрузки и подмены рисунков, и ещё [EXTRA_FRAMES] шагов после них; в конце видимые рисунки покадровых слоёв
 * сверяются с текстурами (рисунка нет - подменяется заново). Не дольше [MAX_MS].
 */
object OpenRenderKick {
    const val STEP_MS = 60L
    const val EXTRA_FRAMES = 4
    const val MAX_MS = 8_000L

    /** Продолжать запрашивать кадры: [busy] - есть загрузки / подмены, [extraLeft] - сколько шагов после них осталось. */
    fun keepKicking(elapsedMs: Long, busy: Boolean, extraLeft: Int): Boolean =
        elapsedMs in 0 until MAX_MS && (busy || extraLeft > 0)

    /** Счётчик шагов «после загрузок»: пока заняты - полный запас, потом убывает до 0. */
    fun nextExtra(busy: Boolean, extraLeft: Int): Int = if (busy) EXTRA_FRAMES else (extraLeft - 1).coerceAtLeast(0)

    /** Рисунок покадрового слоя виден на кадре, но текстуры у слоя нет - подменить заново. */
    fun needsResync(visibleCell: Boolean, textureSize: IntArray?): Boolean =
        visibleCell && (textureSize == null || textureSize.size < 2 || textureSize[0] <= 0 || textureSize[1] <= 0)
}
