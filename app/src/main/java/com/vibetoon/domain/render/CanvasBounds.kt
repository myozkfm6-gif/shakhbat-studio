package com.vibetoon.domain.render

/**
 * 0.6.2: границы рабочей области (кадра анимации) на экране во время вставки и подгонки картинки, фона или фрагмента.
 * В редакторе содержимое за кадром видно на сером «монтажном столе» (экспорт обрезан кадром), и большая картинка
 * закрывала собой край кадра - было не понять, что попадёт в анимацию. Пока видна рамка трансформации, поверх
 * рисуется контур кадра, а всё за ним слегка затемняется. Чистая геометрия, без Compose.
 */
object CanvasBounds {
    /** Затемнение за кадром (альфа чёрного): содержимое видно, но ясно, что оно вне анимации. */
    const val DIM_ALPHA = 0.35f

    /**
     * Четыре угла кадра на экране по часовой (левый верхний, правый верхний, правый нижний, левый нижний): 8 чисел.
     * Учитывает зум, сдвиг, поворот и отражение вида. null - вид или кадр ещё не известны.
     */
    fun screenQuad(camera: Camera, viewW: Float, viewH: Float, canvasW: Int, canvasH: Int): FloatArray? {
        if (!(viewW > 0f) || !(viewH > 0f) || canvasW <= 0 || canvasH <= 0) return null
        val cw = canvasW.toFloat(); val ch = canvasH.toFloat()
        val pts = arrayOf(0f to 0f, cw to 0f, cw to ch, 0f to ch)
        val out = FloatArray(8)
        for ((i, p) in pts.withIndex()) {
            val (sx, sy) = camera.toScreen(p.first, p.second, viewW, viewH, canvasW, canvasH)
            if (!sx.isFinite() || !sy.isFinite()) return null
            out[i * 2] = sx; out[i * 2 + 1] = sy
        }
        return out
    }

    /**
     * Показывать границы кадра: идёт подгонка - видна рамка трансформации слоя ([layerFrame]), выделения
     * ([selectionFrame]) или вставленной картинки ([placing]); во время воспроизведения - нет.
     */
    fun shown(layerFrame: Boolean, selectionFrame: Boolean, placing: Boolean, playing: Boolean): Boolean =
        !playing && (layerFrame || selectionFrame || placing)

    /**
     * 0.8.4: постоянные границы кадра (как рамка камеры в ToonSquid): настройка «Границы кадра» (vt_app, [PREF],
     * по умолчанию вкл.) - кадр обведён и всё за ним затемнено всегда, а не только при подгонке. Кадр - то, что попадёт в
     * экспорт: слой «Камера» двигает сцену внутри этого кадра (SceneBuilder.cameraView), поэтому рамка совпадает с
     * рендером и экспортом при любом зуме, сдвиге, повороте и отражении вида и любой ориентации экрана.
     */
    const val PREF = "canvas_frame_bounds"

    /** Рисовать постоянную рамку: настройка вкл. и вид известен; при подгонке её рисует рамка трансформации (без двойного затемнения). */
    fun persistentShown(setting: Boolean, fittingNow: Boolean): Boolean = setting && !fittingNow

    /** Затемнение за кадром у постоянной рамки: чуть сильнее при камере в проекте (видно, что вне кадра камеры). */
    fun persistentDim(hasCamera: Boolean): Float = if (hasCamera) 0.5f else DIM_ALPHA

    /**
     * 0.8.6: оверлей камеры как в ToonSquid. Границы документа и рамка камеры разделены:
     *  - без слоя «Камера» холст чистый - ни постоянной рамки, ни пунктира, ни затемнения, которые ездили бы за зумом и
     *    сдвигом вида (граница кадра появляется только при подгонке картинки/фрагмента, если они вышли за кадр, -
     *    [shown] + [exceeds], как в 0.6.2);
     *  - со слоем «Камера» - чёткая сплошная рамка кадра камеры (то, что попадёт в экспорт) и равномерное
     *    полупрозрачное серое затемнение всего, что за ней (содержимое видно сквозь него). Учитываются зум, сдвиг,
     *    поворот и отражение вида ([screenQuad] - те же формулы Camera.toScreen, что у рендера).
     * Показ: настройка «Границы кадра» ([PREF], видимость рамки) и в сцене есть камера; затемнение - отдельной
     * настройкой «Затемнение за камерой» ([PREF_DIM]). Пока видна рамка подгонки, оверлей рисует она (без двойного
     * затемнения).
     */
    const val PREF_DIM = "camera_outside_dim"
    /** Равномерное серое затемнение за кадром камеры (альфа) - как в ToonSquid: содержимое видно, но приглушено. */
    const val OUTSIDE_ALPHA = 0.55f
    /** Серый затемнения (RGB одинаковые): не чёрный - за кадром видно рисунок, а не «дыру». */
    const val OUTSIDE_GRAY = 0x40
    /** Толщина рамки камеры, dp: тонкая сплошная линия (без пунктира) с тёмной подложкой для контраста. */
    const val FRAME_DP = 1.25f

    /** Рисовать оверлей камеры: настройка видимости вкл., в текущей сцене есть слой «Камера», и сейчас не идёт подгонка. */
    fun cameraOverlayShown(setting: Boolean, hasCamera: Boolean, fittingNow: Boolean = false): Boolean =
        setting && hasCamera && !fittingNow

    /** В текущей сцене есть камера для оверлея: слой «Камера» есть, не выключен глазом и виден в сцене кадра. */
    fun cameraPresent(cameraId: Int, hiddenByEye: Boolean, inScene: Boolean): Boolean = cameraId >= 0 && !hiddenByEye && inScene

    /** Альфа серого за кадром камеры: 0 - затемнение выключено (рамка остаётся). */
    fun outsideAlpha(dimSetting: Boolean): Float = if (dimSetting) OUTSIDE_ALPHA else 0f

    /**
     * Граница кадра во время подгонки (рамка слоя/выделения [frame]): с оверлеем камеры - всегда (её рисует рамка
     * подгонки вместо [cameraOverlayShown]); без камеры - только если рамка выходит за кадр ([exceeds]).
     */
    fun fittingBoundsShown(cameraOverlay: Boolean, frame: FloatArray, quad: FloatArray): Boolean =
        cameraOverlay || exceeds(frame, quad)

    /** Рамка [frame] (8 чисел: 4 угла) хотя бы одним углом вне кадра [quad] - содержимое выходит за кадр. */
    fun exceeds(frame: FloatArray, quad: FloatArray): Boolean {
        if (frame.size < 8 || quad.size < 8) return false
        for (i in 0 until 4) if (!inside(quad, frame[i * 2], frame[i * 2 + 1])) return true
        return false
    }

    /** Точка внутри выпуклого четырёхугольника [q] (любой обход, допуск 0.5 px). */
    fun inside(q: FloatArray, x: Float, y: Float): Boolean {
        var sign = 0
        for (i in 0 until 4) {
            val ax = q[i * 2]; val ay = q[i * 2 + 1]
            val bx = q[(i + 1) % 4 * 2]; val by = q[(i + 1) % 4 * 2 + 1]
            val cross = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
            val len = kotlin.math.hypot(bx - ax, by - ay).coerceAtLeast(1e-6f)
            val d = cross / len
            if (kotlin.math.abs(d) <= 0.5f) continue
            val s = if (d > 0) 1 else -1
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }
}
