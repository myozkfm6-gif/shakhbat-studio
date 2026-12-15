package com.vibetoon.domain.anim

import com.vibetoon.domain.model.LeafNode
import com.vibetoon.domain.model.Node
import com.vibetoon.domain.project.OnionTween
import com.vibetoon.domain.project.TextFx
import com.vibetoon.domain.project.TextPathMath
import com.vibetoon.domain.render.LayerTransform
import kotlin.math.floor

/**
 * 0.6.4: «Движение по пути» для рисунков, слоёв и групп. Слой едет по фигуре (круг, овал, прямоугольник, прямая, дуга -
 * та же модель пути, что у текста 0.6.3, с тем же кэшем геометрии и таблицей длин), начиная со своего места: при
 * положении 0 % смещение нулевое, поэтому добавление эффекта не сдвигает слой. Положение - ключевой параметр плюс
 * интеграл скорости (ключ на скорости не дёргает слой); замкнутая фигура - по кругу, открытая - туда и обратно.
 */
object MovePath {
    private val KIND_BY_OPTION = intArrayOf(TextPathMath.KIND_CIRCLE, TextPathMath.KIND_OVAL, TextPathMath.KIND_RECT, TextPathMath.KIND_LINE, TextPathMath.KIND_ARC)

    /** Фигура пути для параметров [p] эффекта (без аллокаций при повторе: TextPathMath.cached). */
    fun path(p: List<Float>): PathLayerMath.Path? {
        val opt = EffectMath.option(EffectMath.MOVE_PATH, 0, p.getOrElse(0) { 0f })
        if (opt == SHAPE_CUSTOM) return null   // 0.6.5: свой путь - слой «Путь» (смещение даёт прикрепление к нему)
        val kind = KIND_BY_OPTION[opt.coerceIn(0, KIND_BY_OPTION.lastIndex)]
        val w = p.getOrElse(1) { 400f }.takeIf { it.isFinite() }?.coerceIn(10f, 4000f) ?: 400f
        val h = p.getOrElse(2) { 260f }.takeIf { it.isFinite() }?.coerceIn(10f, 4000f) ?: 260f
        val fx = TextFx(layout = TextFx.LAYOUT_PATH, pathKind = kind, pathW = w, pathH = h,
            pathCorner = p.getOrElse(7) { 0.3f }.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.3f,
            pathRot = p.getOrElse(6) { 0f }.takeIf { it.isFinite() } ?: 0f)
        return TextPathMath.cached(fx, w, 48f)
    }

    /** 0.6.5: вариант «Фигуры» - свой путь (слой «Путь», нарисованный кнопкой в эффекте или выбранный из слоёв). */
    const val SHAPE_CUSTOM = 5

    fun custom(p: List<Float>): Boolean = EffectMath.option(EffectMath.MOVE_PATH, 0, p.getOrElse(0) { 0f }) == SHAPE_CUSTOM

    /**
     * 0.6.5: пунктир фигуры на холсте: точки фигуры (в единицах родителя слоя) относительно ТЕКУЩЕГО места слоя при
     * положении [percent] (с интегралом скорости) - фигура рисуется там, где слой по ней едет. null - свой путь или
     * вырожденная фигура. Второе значение - замкнута ли фигура.
     */
    fun guide(p: List<Float>, percent: Float): Pair<FloatArray, Boolean>? {
        val path = path(p) ?: return null
        val off = FloatArray(3)
        if (!place(p, percent, off)) return null
        val s0 = FloatArray(2)
        if (!TextPathMath.pointAt(path, 0f, s0)) return null
        val n = path.count
        val out = FloatArray(n * 2)
        for (k in 0 until n) {
            out[k * 2] = path.pts[k * 2] - s0[0] - off[0]
            out[k * 2 + 1] = path.pts[k * 2 + 1] - s0[1] - off[1]
        }
        return out to path.closed
    }

    /**
     * 0.6.5: положение на своём пути (слой прикреплён к слою «Путь», у эффекта «Фигура» = свой путь): к собственному
     * «Положению на пути» [base] добавляются ключевое «Положение» и интеграл «Скорости» эффекта; открытый путь - туда и
     * обратно, замкнутый - по кругу. «По касательной» эффекта поворачивает слой по направлению пути.
     * [places] - точки прикреплений без эффекта; меняются только слои с таким эффектом.
     */
    fun customPlaces(places: Map<Int, FloatArray>, attach: Map<Int, PathFollow.Attach>, paths: Map<Int, PathLayerMath.Path>,
                     fx: Map<Int, List<Effect>>, anim: Animation, frame: Int, fps: Int, base: (Int) -> Float): Map<Int, FloatArray> {
        if (attach.isEmpty() || fx.isEmpty()) return places
        var out: HashMap<Int, FloatArray>? = null
        for ((id, a) in attach) {
            val list = fx[id] ?: continue
            if (list.none { it.type == EffectMath.MOVE_PATH }) continue
            val cur = EffectTracks.at(id, list, anim, frame.toFloat())
            // 0.6.8: «По касательной» решает переключатель эффекта (свойство прикрепления слоя его больше не включает)
            var extra = 0f; var orient = false; var any = false
            for ((i, e) in list.withIndex()) if (e.type == EffectMath.MOVE_PATH && e.enabled && custom(cur[i].p)) {
                any = true
                extra += EffectTracks.movePercent(id, e, cur[i], anim, frame, fps)
                if (cur[i].p.getOrElse(5) { 1f } >= 0.5f) orient = true
            }
            if (!any) continue
            val path = paths[a.path] ?: continue
            val v = base(id) + extra
            val pct = if (path.closed) v else fraction(v, false) * 100f
            val pl = PathLayerMath.place(path, pct)
            (out ?: HashMap(places).also { out = it })[id] = floatArrayOf(pl.x, pl.y, if (orient) pl.angle else 0f)
        }
        return out ?: places
    }

    /**
     * 0.6.7: слои со своим путём «Движения по пути» (прикреплены к слою «Путь», у эффекта «Фигура» = свой путь), у которых
     * эффект действует на этом кадре. Их точка на пути - не место опорной точки, а сдвиг от своего места ([customShifts]).
     */
    fun customIds(attach: Map<Int, PathFollow.Attach>, fx: Map<Int, List<Effect>>, anim: Animation, frame: Int): Set<Int> {
        if (attach.isEmpty() || fx.isEmpty()) return emptySet()
        var out: HashSet<Int>? = null
        for (id in attach.keys) {
            val list = fx[id] ?: continue
            if (list.none { it.type == EffectMath.MOVE_PATH }) continue
            val cur = EffectTracks.at(id, list, anim, frame.toFloat())
            if (list.indices.any { i -> list[i].type == EffectMath.MOVE_PATH && list[i].enabled && custom(cur[i].p) }) (out ?: HashSet<Int>().also { out = it }) += id
        }
        return out ?: emptySet()
    }

    /**
     * 0.6.7: сдвиг слоя [id] по своему пути на кадре [frame] в [out] = [dx, dy, поворот] (единицы пути - холст без
     * трансформации слоя «Путь»): ΔP = C(s) - C(0), где s - собственное «Положение на пути» [base] плюс «Положение» и
     * интеграл «Скорости» эффекта. При s = 0 слой стоит на своём месте (раньше опорная точка прыгала в точку пути, и слой
     * с ключами или в сдвинутой группе ехал в стороне от нарисованной кривой). Поворот «По касательной» - разница углов
     * касательной (как у встроенных фигур). false - эффекта со своим путём нет. 0.6.8: «По касательной» - только
     * переключатель эффекта (поворот самого объекта; путь не поворачивается); вырожденный путь - нулевой сдвиг (true).
     */
    fun shiftAt(id: Int, list: List<Effect>, path: PathLayerMath.Path, anim: Animation, frame: Int, fps: Int, base: Float, out: FloatArray): Boolean {
        if (list.none { it.type == EffectMath.MOVE_PATH }) return false
        val cur = EffectTracks.at(id, list, anim, frame.toFloat())
        var extra = 0f; var orient = false; var any = false
        for ((i, e) in list.withIndex()) if (e.type == EffectMath.MOVE_PATH && e.enabled && custom(cur[i].p)) {
            any = true
            extra += EffectTracks.movePercent(id, e, cur[i], anim, frame, fps)
            if (cur[i].p.getOrElse(5) { 1f } >= 0.5f) orient = true
        }
        if (!any) return false
        if (path.count < 2 || !(path.length > 0f)) { out[0] = 0f; out[1] = 0f; out[2] = 0f; return true }
        val v = (if (base.isFinite()) base else 0f) + (if (extra.isFinite()) extra else 0f)
        val pct = if (path.closed) v else fraction(v, false) * 100f
        val p = PathLayerMath.place(path, pct)
        val p0 = PathLayerMath.place(path, 0f)
        out[0] = p.x - p0.x; out[1] = p.y - p0.y
        out[2] = if (orient) p.angle - p0.angle else 0f
        if (!out[0].isFinite() || !out[1].isFinite() || !out[2].isFinite()) { out[0] = 0f; out[1] = 0f; out[2] = 0f }
        return true
    }

    /** 0.6.7: сдвиги всех слоёв со своим путём на кадре [frame] (вход SceneBuilder.pathShifts); [base] - «Положение на пути» слоя. */
    fun customShifts(attach: Map<Int, PathFollow.Attach>, paths: Map<Int, PathLayerMath.Path>, fx: Map<Int, List<Effect>>,
                     anim: Animation, frame: Int, fps: Int, base: (Int) -> Float): Map<Int, FloatArray> {
        if (attach.isEmpty() || fx.isEmpty()) return emptyMap()
        var out: HashMap<Int, FloatArray>? = null
        for ((id, a) in attach) {
            val list = fx[id] ?: continue
            val path = paths[a.path] ?: continue
            val s = FloatArray(3)
            if (shiftAt(id, list, path, anim, frame, fps, base(id), s)) (out ?: HashMap<Int, FloatArray>().also { out = it })[id] = s
        }
        return out ?: emptyMap()
    }

    /**
     * 0.6.7: штрих «Нарисовать путь» [pts] (x, y, ...) переносится так, чтобы его начало (s = 0) совпало с опорной
     * точкой слоя [anchor]; без опорной точки или пустой штрих - как есть.
     */
    fun anchorStroke(pts: List<Float>, anchor: Pair<Float, Float>?): List<Float> {
        if (anchor == null || pts.size < 2) return pts
        val dx = anchor.first - pts[0]; val dy = anchor.second - pts[1]
        if (!dx.isFinite() || !dy.isFinite() || (dx == 0f && dy == 0f)) return pts
        val out = ArrayList<Float>(pts.size)
        for (k in pts.indices) out += pts[k] + if (k % 2 == 0) dx else dy
        return out
    }

    /**
     * 0.6.8: неподвижный пунктир своего пути: точки [path] относительно его начала C(0). Прикладывается к опорной
     * точке слоя В ПОКОЕ (без сдвига эффекта) - не зависит от кадра, положения и поворота «По касательной», поэтому на
     * Play и при протяжке стоит на месте, а опорная точка слоя едет по нему. null - вырожденный путь.
     */
    fun customGuide(path: PathLayerMath.Path): FloatArray? {
        if (path.count < 2) return null
        val ox = path.pts[0]; val oy = path.pts[1]
        val out = FloatArray(path.count * 2)
        for (k in 0 until path.count) { out[k * 2] = path.pts[k * 2] - ox; out[k * 2 + 1] = path.pts[k * 2 + 1] - oy }
        return out
    }

    /**
     * 0.6.8: неподвижный пунктир встроенной фигуры (в единицах родителя слоя) относительно её начала C(0) - точки,
     * где опорная точка слоя стоит при положении 0 %. Не зависит от кадра (раньше пунктир строился от центра рамки
     * слоя в текущей позе: с поворотом «По касательной» вокруг смещённой опорной точки он ездил и крутился).
     */
    fun restGuide(p: List<Float>): Pair<FloatArray, Boolean>? {
        val path = path(p) ?: return null
        val s0 = FloatArray(2)
        if (!TextPathMath.pointAt(path, 0f, s0)) return null
        val n = path.count
        val out = FloatArray(n * 2)
        for (k in 0 until n) { out[k * 2] = path.pts[k * 2] - s0[0]; out[k * 2 + 1] = path.pts[k * 2 + 1] - s0[1] }
        return out to path.closed
    }

    /**
     * 0.6.9: трансформация [t] со сдвигом своего пути [sh] (x, y на холсте, поворот) - как в SceneBuilder.local:
     * сдвиг переводится в оси родителя [parent] (только линейная часть), поворот добавляется. Опорная точка узла на
     * холсте после этого - ровно опорная точка в покое плюс (sh[0], sh[1]), то есть точка пути C(s).
     */
    fun withShift(t: LayerTransform, parent: com.vibetoon.domain.model.Affine2D, sh: FloatArray): LayerTransform {
        if (sh.size < 2) return t
        val inv = com.vibetoon.domain.model.Affine2D(parent.a, parent.b, parent.c, parent.d, 0f, 0f).inverse() ?: return t
        val ox = inv.applyX(sh[0], sh[1]); val oy = inv.applyY(sh[0], sh[1])
        val oa = sh.getOrElse(2) { 0f }
        return t.copy(dx = t.dx + (if (ox.isFinite()) ox else 0f), dy = t.dy + (if (oy.isFinite()) oy else 0f),
            rotation = t.rotation + (if (oa.isFinite()) oa else 0f))
    }

    /**
     * 0.7.0: параметры фигуры пути, которые правятся сразу на всех кадрах: «Фигура» и «По касательной» (варианты -
     * всегда), «Ширина», «Высота», «Поворот фигуры», «Скругление углов» - без автоключа. Раньше у слоя с ключами
     * (ромб «Движения по пути» хранит все параметры) правка писала ключ только на текущем кадре: на других кадрах
     * слой ехал по старой фигуре и старому размеру, а прицел опорной точки «прилипал» к прежнему месту.
     */
    fun shapeParam(param: Int, autoKey: Boolean): Boolean = when (param) {
        0, 5 -> true
        1, 2, 6, 7 -> !autoKey
        else -> false
    }

    /** 0.7.0: итог правки фигуры: новые эффекты, анимация без дорожек этих параметров, остальные правки, сняты ли ключи. */
    class ShapeEdit(val effects: List<Effect>, val anim: Animation, val rest: Map<Int, Float>, val flattened: Boolean)

    /**
     * 0.7.0: правка параметров фигуры ([shapeParam]) эффекта [index] слоя [layer]: значение пишется в сам эффект, дорожки
     * этих параметров снимаются - фигура и размер одни на всех кадрах (холст, Play, протяжка, экспорт). null - эффект не
     * «Движение по пути» или среди правок нет параметров фигуры. [ShapeEdit.flattened] - снятая дорожка менялась во времени.
     */
    fun shapeEdit(anim: Animation, layer: Int, effects: List<Effect>, index: Int, changes: Map<Int, Float>, autoKey: Boolean): ShapeEdit? {
        val e = effects.getOrNull(index) ?: return null
        if (e.type != EffectMath.MOVE_PATH) return null
        val shape = changes.filterKeys { it in e.p.indices && shapeParam(it, autoKey) }
        if (shape.isEmpty()) return null
        val p = e.p.toMutableList()
        for ((i, v) in shape) p[i] = EffectMath.clamp(e.type, i, v)
        var flattened = false
        var a = anim
        if (layer in 0..EffectTracks.MAX_LAYER && e.slot in 0 until EffectTracks.SLOTS) {
            val drop = HashSet<Int>()
            for (i in shape.keys) {
                if (i >= EffectTracks.PARAMS) continue
                val tid = EffectTracks.id(layer, e.slot, i)
                val tr = anim.tracks[tid] ?: continue
                drop += tid
                if (tr.keys.any { it.dx != tr.keys[0].dx }) flattened = true
            }
            if (drop.isNotEmpty()) a = anim.copy(tracks = anim.tracks - drop)
        }
        val list = effects.toMutableList().also { it[index] = e.copy(p = p) }
        return ShapeEdit(list, a, changes - shape.keys, flattened)
    }

    /**
     * 0.7.0: прикреплённые к слою «Путь» слои, у которых на этом кадре есть «Движение по пути» (любая фигура): их место
     * задаёт эффект, а не точка прикрепления. Раньше после смены «Свой путь» -> «Прямоугольник» прикрепление ставило
     * слой в точку старого пути (и пунктир показывал старый путь) - объект ехал по прежней форме.
     * 0.7.4: и с выключенным «глазиком» эффектом - слой стоит на своём месте (а не прыгает в точку пути); поэтому
     * сюда передаётся карта со всеми эффектами, включая выключенные.
     */
    fun ownIds(attach: Map<Int, PathFollow.Attach>, fx: Map<Int, List<Effect>>): Set<Int> {
        if (attach.isEmpty() || fx.isEmpty()) return emptySet()
        var out: HashSet<Int>? = null
        for (id in attach.keys) if (fx[id]?.any { it.type == EffectMath.MOVE_PATH } == true) (out ?: HashSet<Int>().also { out = it }) += id
        return out ?: emptySet()
    }

    /**
     * 0.7.0: сдвиг своего пути [sh] (единицы пути без трансформации слоя «Путь») - в оси холста с трансформацией слоя
     * «Путь» [pathWorld] (только линейная часть, на месте). В сцене слой привязан к слою «Путь», и привязка так же
     * масштабирует и поворачивает его сдвиг; пунктир строится той же матрицей.
     */
    fun scaledShift(sh: FloatArray, pathWorld: com.vibetoon.domain.model.Affine2D): FloatArray {
        if (sh.size < 2) return sh
        val x = pathWorld.a * sh[0] + pathWorld.c * sh[1]
        val y = pathWorld.b * sh[0] + pathWorld.d * sh[1]
        if (x.isFinite() && y.isFinite()) { sh[0] = x; sh[1] = y }
        return sh
    }

    /** Доля пути (0..1) из положения в процентах [percent]: замкнутый - по кругу, открытый - туда и обратно. */
    fun fraction(percent: Float, closed: Boolean): Float {
        val u = (if (percent.isFinite()) percent else 0f) / 100f
        if (closed) return u - floor(u)
        val m = u - 2f * floor(u / 2f)          // 0..2
        return if (m <= 1f) m else 2f - m
    }

    /**
     * Смещение слоя и поворот по касательной для параметров [p] при положении [percent] (%, уже с интегралом скорости)
     * в [out] = [dx, dy, rotation]. false - путь вырожден (смещения нет).
     */
    fun place(p: List<Float>, percent: Float, out: FloatArray): Boolean {
        val path = path(p) ?: return false
        val tmp = FloatArray(2)
        val len = path.length
        val d = fraction(percent, path.closed) * len
        if (!TextPathMath.pointAt(path, d, tmp)) return false
        val x = tmp[0]; val y = tmp[1]
        if (!TextPathMath.pointAt(path, 0f, tmp)) return false
        out[0] = x - tmp[0]; out[1] = y - tmp[1]
        out[2] = if (p.getOrElse(5) { 1f } >= 0.5f) {
            val win = (len * 0.01f).coerceAtLeast(2f)
            TextPathMath.angleAt(path, d, win, tmp) - TextPathMath.angleAt(path, 0f, win, tmp)
        } else 0f
        return true
    }
}

/**
 * 0.6.4: «Отголоски кадров» - полупрозрачные копии слоя в состояниях прошлых кадров (шаг, число, непрозрачность,
 * затухание, тонировка). Копия - лист сцены под исходным слоем (как калька), с трансформацией слоя на своём кадре и
 * рисунком своего кадра у покадрового слоя; в экспорте - так же.
 */
object FrameEcho {
    const val MAX = 8
    /** id копий: свой диапазон над призраками кальки (900 000 + слот), ниже Warp (1 000 000). */
    const val ID_BASE = 950_000
    private const val MEDIA_BASE = 100_000
    /** Слоёв с отголосками (по id) не больше: дальше диапазон упирается в id точек Warp. */
    const val MAX_OWNER = MEDIA_BASE + (1_000_000 - ID_BASE) / MAX - 1

    class Echo(val k: Int, val frame: Int, val alpha: Float, val tint: Float, val r: Float, val g: Float, val b: Float)

    fun id(owner: Int, k: Int): Int? =
        if (owner < MEDIA_BASE || owner > MAX_OWNER || k !in 1..MAX) null else ID_BASE + (owner - MEDIA_BASE) * MAX + (k - 1)

    fun isId(id: Int): Boolean = id >= ID_BASE && id < ID_BASE + (MAX_OWNER - MEDIA_BASE + 1) * MAX
    fun ownerOf(id: Int): Int = MEDIA_BASE + (id - ID_BASE) / MAX

    /**
     * Копии на кадре [frame] для параметров [p]: k-я - на кадре frame - k·шаг (не раньше [first]), непрозрачность
     * p2·(1 - p3)^(k-1). Пустой список - эффект ничего не рисует (кадр в начале, нулевая непрозрачность).
     */
    fun plan(p: List<Float>, frame: Int, first: Int = 0): List<Echo> {
        val n = p.getOrElse(0) { 4f }.let { if (it.isFinite()) Math.round(it).coerceIn(1, MAX) else 4 }
        val step = p.getOrElse(1) { 2f }.let { if (it.isFinite()) Math.round(it).coerceIn(1, 12) else 2 }
        val a0 = p.getOrElse(2) { 0.5f }.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.5f }
        val fade = p.getOrElse(3) { 0.5f }.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0.5f }
        val tint = p.getOrElse(4) { 0f }.let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
        val out = ArrayList<Echo>(n)
        var a = a0
        for (k in 1..n) {
            val f = frame - k * step
            if (f < first) break
            if (a > 0.004f) out += Echo(k, f, a, tint, p.getOrElse(5) { 0.45f }, p.getOrElse(6) { 0.6f }, p.getOrElse(7) { 1f })
            a *= (1f - fade)
        }
        return out
    }

    /**
     * Листья копий [echoes] (исходный id -> id копий, дальние первыми) встают в дерево прямо под своими исходными листьями,
     * с их местом и размером. Исходный лист не найден - копии не добавляются.
     */
    fun insert(roots: List<Node>, echoes: Map<Int, List<Int>>): List<Node> {
        if (echoes.isEmpty()) return roots
        var out = roots
        for ((src, ids) in echoes) {
            if (ids.isEmpty()) continue
            val leaf = find(out, src) ?: continue
            val nodes = ids.map { LeafNode(it, "echo", true, 1f, "norm", false, leaf.x, leaf.y, leaf.w, leaf.h) }
            out = OnionTween.insert(out, src, nodes)
        }
        return out
    }

    /**
     * Копия узла [src] слоя/группы [owner] на кадре этого кадра: id узла копии, кадр состояния, непрозрачность (её
     * получает только верхушка копии - [top]), тонировка и её цвет. [leaf] - копия листа (рисует текстуру [src]).
     * 0.6.5: у группы копируется всё поддерево (каждый узел - своя запись с общим [owner] и кадром).
     */
    class Copy(val id: Int, val owner: Int, val frame: Int, val alpha: Float, val tint: Float, val r: Float, val g: Float, val b: Float,
               val src: Int = owner, val leaf: Boolean = true, val top: Boolean = true) {
        /** Запись тонировки для шейдера (uMode 20, как у кальки) или null без тонировки (узел-группа - без проходов). */
        fun tintRecord(): FloatArray? = if (tint <= 0.004f || !leaf) null else floatArrayOf(TINT_MODE, r, g, b, tint, 0f, 0f, 0f, 0f, 0f)
    }

    /** uMode тонировки (тот же проход, что у призраков кальки). */
    const val TINT_MODE = 20f

    // ---- 0.6.5: отголоски групп и слоёв PSD ----
    // Копия группы - копия всего поддерева (как у кальки твиннинга): узлы получают id из своих пулов по пространству
    // координат (медиа - холст, PSD - координаты PSD; SceneBuilder переводит их по id), текстуры листьев - псевдонимы
    // исходных листьев (новых текстур нет). Число узлов ограничено: огромная группа не подвешивает кадр.
    /** Пул узлов копий в координатах холста: под пулом кальки твиннинга (899 000), выше костей. */
    const val GROUP_MEDIA_BASE = 800_000
    const val GROUP_MEDIA_SIZE = 99_000
    /** Пул узлов копий в координатах PSD: ниже MEDIA_ID_BASE и ниже пула кальки твиннинга PSD (99 000). */
    const val GROUP_PSD_BASE = 90_000
    const val GROUP_PSD_SIZE = 9_000
    /** Узлов в поддереве группы с отголосками - не больше (как у кальки твиннинга). */
    const val MAX_GROUP_NODES = OnionTween.MAX_NODES
    /** Узлов-копий групп и слоёв PSD на кадр - не больше (на каждое пространство). */
    const val MAX_POOL_NODES = 2048

    fun isPoolId(id: Int): Boolean = id in GROUP_MEDIA_BASE until GROUP_MEDIA_BASE + GROUP_MEDIA_SIZE || id in GROUP_PSD_BASE until GROUP_PSD_BASE + GROUP_PSD_SIZE

    /** Любой узел-копия «Отголосков» (лист слоя медиа или узел из пулов групп/PSD): на холсте не выбирается. */
    fun isAnyId(id: Int): Boolean = isId(id) || isPoolId(id)

    /**
     * Копии всех слоёв с эффектом на кадре [frame] (параметры - с ключами на этом кадре), не раньше [first]. Слой с
     * несколькими эффектами «Отголоски» - по первому. Порядок: дальние копии первыми (ниже в стопке).
     * 0.6.5: [roots] - дерево сцены: группа (и слой PSD) получает копии всего поддерева из пулов; без дерева - как в
     * 0.6.4, только листья слоёв медиа.
     */
    fun copies(fx: Map<Int, List<Effect>>, anim: Animation, frame: Int, first: Int = 0, roots: List<Node>? = null): List<Copy> {
        if (fx.isEmpty()) return emptyList()
        var out: ArrayList<Copy>? = null
        var media = 0; var psd = 0
        // порядок владельцев - по id: пулы раздаются одинаково от кадра к кадру
        for (owner in fx.keys.sorted()) {
            val list = fx.getValue(owner)
            if (list.none { it.type == EffectMath.FRAME_ECHO && it.enabled }) continue   // 0.7.4: выключенные «глазиком» - без копий
            val e = EffectTracks.at(owner, list, anim, frame.toFloat()).firstOrNull { it.type == EffectMath.FRAME_ECHO && it.enabled } ?: continue
            val plan = plan(e.p, frame, first)
            if (plan.isEmpty()) continue
            val node = roots?.let { OnionTween.find(it, owner) }
            if (roots != null && node == null) continue   // слоя нет в сцене (скрыт символом, удалён)
            val simple = node == null || (node is LeafNode && id(owner, 1) != null)
            if (simple) {
                for (c in plan.asReversed()) {
                    val id = id(owner, c.k) ?: continue
                    (out ?: ArrayList<Copy>().also { out = it }) += Copy(id, owner, c.frame, c.alpha, c.tint, c.r, c.g, c.b)
                }
                continue
            }
            val nodes = ArrayList<Node>()
            if (!collect(node!!, nodes)) continue   // слишком большая группа - без отголосков
            val nMedia = nodes.count { com.vibetoon.domain.model.SceneDomain.isMedia(it.id) }
            val nPsd = nodes.size - nMedia
            for (c in plan.asReversed()) {
                if (media + nMedia > minOf(MAX_POOL_NODES, GROUP_MEDIA_SIZE) || psd + nPsd > minOf(MAX_POOL_NODES, GROUP_PSD_SIZE)) break
                val dst = out ?: ArrayList<Copy>().also { out = it }
                for (n in nodes) {
                    val m = com.vibetoon.domain.model.SceneDomain.isMedia(n.id)
                    val id = if (m) GROUP_MEDIA_BASE + media++ else GROUP_PSD_BASE + psd++
                    dst += Copy(id, owner, c.frame, c.alpha, c.tint, c.r, c.g, c.b, src = n.id, leaf = n is LeafNode, top = n.id == owner)
                }
            }
        }
        return out ?: emptyList()
    }

    /** Узлы поддерева [node] (сам узел первым); false - больше [MAX_GROUP_NODES]. */
    private fun collect(node: Node, out: MutableList<Node>): Boolean {
        if (out.size >= MAX_GROUP_NODES) return false
        out += node
        if (node is com.vibetoon.domain.model.GroupNode) for (c in node.children) if (!collect(c, out)) return false
        return true
    }

    /**
     * 0.6.5: копии [copies] в дереве [roots]: лист слоя медиа - лист с местом и размером исходного (как в 0.6.4), группа
     * и слой PSD - копия поддерева из исходного дерева [source] (по умолчанию [roots]; копии других отголосков внутрь не
     * попадают). Копии встают под стопку обтравки своего слоя, дальние - ниже. Узел-верхушка - без обтравки и в обычном
     * режиме наложения (полупрозрачная копия группы изолирована: режимы и обтравка внутри неё работают как у оригинала).
     */
    fun insertCopies(roots: List<Node>, copies: List<Copy>, source: List<Node> = roots): List<Node> {
        if (copies.isEmpty()) return roots
        val leafCopies = LinkedHashMap<Int, MutableList<Int>>()
        // владелец -> (кадр копии -> src -> id) в порядке списка (дальние первыми)
        val treeCopies = LinkedHashMap<Int, LinkedHashMap<Int, HashMap<Int, Int>>>()
        for (c in copies) {
            if (c.src == c.owner && c.leaf && isId(c.id)) leafCopies.getOrPut(c.owner) { ArrayList() } += c.id
            else treeCopies.getOrPut(c.owner) { LinkedHashMap() }.getOrPut(c.frame) { HashMap() }[c.src] = c.id
        }
        var out = if (leafCopies.isEmpty()) roots else insert(roots, leafCopies)
        for ((owner, byFrame) in treeCopies) {
            val node = OnionTween.find(source, owner) ?: continue
            val made = byFrame.values.mapNotNull { ids -> copyTree(node, ids, true) }
            if (made.isNotEmpty()) out = OnionTween.insert(out, owner, made)
        }
        return out
    }

    /** Копия поддерева с id из [ids]; узел без id (дерево поменялось) - копия без него. */
    private fun copyTree(n: Node, ids: Map<Int, Int>, top: Boolean): Node? {
        val id = ids[n.id] ?: return null
        return when (n) {
            is LeafNode -> if (top) n.copy(id = id, name = "echo", clipped = false, blend = "norm") else n.copy(id = id, name = "echo")
            is com.vibetoon.domain.model.GroupNode -> n.copy(id = id, name = "echo", blend = if (top) "norm" else n.blend,
                children = n.children.mapNotNull { copyTree(it, ids, false) })
        }
    }

    /** Записи эффектов [records] с тонировкой копий (копия без тонировки - без проходов эффектов). */
    fun withTints(records: Map<Int, List<FloatArray>>, copies: List<Copy>): Map<Int, List<FloatArray>> {
        if (copies.isEmpty()) return records
        var out: HashMap<Int, List<FloatArray>>? = null
        for (c in copies) { val t = c.tintRecord() ?: continue; (out ?: HashMap(records).also { out = it })[c.id] = listOf(t) }
        return out ?: records
    }

    /** Исходный лист -> id копий (дальние первыми) для [insert]. */
    fun byOwner(copies: List<Copy>): Map<Int, List<Int>> =
        if (copies.isEmpty()) emptyMap() else LinkedHashMap<Int, MutableList<Int>>().apply { for (c in copies) getOrPut(c.owner) { ArrayList() } += c.id }

    /**
     * Таблица псевдонимов текстур [base] плюс копии [pairs] (id копии -> текстура-источник): копия рисует текстуру
     * своего слоя (или рисунка своего кадра). Без копий - та же таблица.
     */
    fun aliases(base: com.vibetoon.domain.render.TextureAliases, pairs: List<Pair<Int, Int>>): com.vibetoon.domain.render.TextureAliases {
        if (pairs.isEmpty()) return base
        val n0 = base.ids.size
        val n = n0 + pairs.size
        val ids = IntArray(n); val prim = IntArray(n); val fb = IntArray(n); val rects = FloatArray(n * 8)
        base.ids.copyInto(ids); base.primary.copyInto(prim); base.fallback.copyInto(fb); base.rects.copyInto(rects)
        // 0.6.5: у источника свой псевдоним (форма символа, рисунок Play) - копия рисует то же, что и он
        val at = if (n0 == 0) emptyMap() else HashMap<Int, Int>(n0 * 2).apply { for (i in 0 until n0) put(base.ids[i], i) }
        for ((j, pr) in pairs.withIndex()) {
            val i = n0 + j
            ids[i] = pr.first
            val k = at[pr.second]
            if (k != null) { prim[i] = base.primary[k]; fb[i] = base.fallback[k]; base.rects.copyInto(rects, i * 8, k * 8, k * 8 + 8) }
            else { prim[i] = pr.second; fb[i] = -1; FULL_RECT.copyInto(rects, i * 8) }
        }
        return com.vibetoon.domain.render.TextureAliases(ids, prim, fb, rects)
    }
    private val FULL_RECT = floatArrayOf(0f, 0f, 1f, 1f, 0f, 0f, 1f, 1f)

    /** Таблица слоя [table] с записями и для копий (опорная точка, обрезка, глубина - как у исходного слоя). */
    fun <V> withCopies(table: Map<Int, V>, copies: List<Copy>): Map<Int, V> {
        if (copies.isEmpty() || table.isEmpty()) return table
        var out: HashMap<Int, V>? = null
        for (c in copies) { val v = table[c.src] ?: continue; (out ?: HashMap(table).also { out = it })[c.id] = v }
        return out ?: table
    }

    fun find(list: List<Node>, id: Int): LeafNode? {
        for (n in list) {
            if (n.id == id && n is LeafNode) return n
            if (n is com.vibetoon.domain.model.GroupNode) find(n.children, id)?.let { return it }
        }
        return null
    }
}

/**
 * 0.6.4: «Квантование времени» - ключи слоя (и, по выбору, вложенных слоёв) оцениваются на ступенчатом кадре: плавный
 * твин обновляется [targetFps] раз в секунду, как покадровая анимация «на двойках/тройках».
 */
object TimeQuant {
    /** Кадр оценки для кадра [frame] проекта с частотой [projectFps] при [targetFps] обновлениях в секунду и сдвиге [phase]. */
    fun frame(frame: Int, projectFps: Int, targetFps: Float, phase: Float): Int {
        val fps = projectFps.coerceAtLeast(1).toFloat()
        val t = if (targetFps.isFinite()) targetFps.coerceIn(1f, fps) else fps
        val step = fps / t
        if (step <= 1.0001f || frame <= 0) return frame
        val off = (if (phase.isFinite()) phase.coerceIn(0f, 1f) else 0f) * step
        val q = floor((frame - off) / step) * step + off
        return floor(q + 1e-3f).toInt().coerceIn(0, frame)
    }

    /**
     * 0.7.1: кадр деформации слоя [id] (вершины сетки, пины ARAP, Turbulent Displace) при ступенчатых кадрах [quant]:
     * сетка шагает вместе с трансформацией слоя. Слой, сетку которого сейчас правят ([editing]), - на текущем кадре:
     * правка видна там, где ставится ключ.
     */
    fun deformFrame(id: Int, frame: Int, quant: Map<Int, Int>, editing: Boolean = false): Int =
        if (editing || quant.isEmpty()) frame else quant[id] ?: frame

    /**
     * Ступенчатые кадры слоёв на кадре [frame]: слой с эффектом и (если включены «Вложенные слои») его потомки ->
     * кадр оценки. Слои, у которых кадр совпал с [frame], в таблицу не попадают.
     */
    fun frames(fx: Map<Int, List<Effect>>, anim: Animation, frame: Int, projectFps: Int, childrenOf: (Int) -> List<Int>): Map<Int, Int> {
        if (fx.isEmpty()) return emptyMap()
        var out: HashMap<Int, Int>? = null
        for ((id, list) in fx) {
            if (list.none { it.type == EffectMath.TIME_QUANT && it.enabled }) continue   // 0.7.4: выключенное «глазиком» - без ступенек
            val e = EffectTracks.at(id, list, anim, frame.toFloat()).firstOrNull { it.type == EffectMath.TIME_QUANT && it.enabled } ?: continue
            val q = frame(frame, projectFps, e.p.getOrElse(0) { 8f }, e.p.getOrElse(1) { 0f })
            if (q == frame) continue
            val m = out ?: HashMap<Int, Int>().also { out = it }
            m[id] = q
            if (e.p.getOrElse(2) { 1f } >= 0.5f) {
                val stack = ArrayDeque(childrenOf(id)); var guard = 0
                while (stack.isNotEmpty() && guard++ < 4096) { val c = stack.removeFirst(); if (c !in m) m[c] = q; stack.addAll(childrenOf(c)) }
            }
        }
        return out ?: emptyMap()
    }
}
