package com.vibetoon

import com.vibetoon.domain.paint.BrushBlend
import com.vibetoon.domain.paint.BrushExchange
import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushGpu
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushSandbox
import com.vibetoon.domain.paint.BrushStudio
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushTextures
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.DabStroker
import com.vibetoon.domain.paint.GrainKind
import com.vibetoon.domain.paint.PatternMode
import com.vibetoon.domain.paint.SpeedThickness
import com.vibetoon.domain.paint.StrokeMode
import com.vibetoon.domain.paint.TextureError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 0.3.0: конструктор кистей (операции со списком, лимиты, откат при ошибке), песочница (накопление, переполнение,
 * пересчёт касаний), упаковка параметров для GPU и общая настройка «Скорость → толщина».
 */
class Release030StudioTest {
    private fun tex(seed: Int, side: Int = 16) = BrushTexture(side, side, ByteArray(side * side) { ((it * 37 + seed * 101) and 0xFF).toByte() })

    /** Шум без сжатия: PNG почти не меньше исходника - удобно проверять бюджет. */
    private fun noisy(seed: Int): BrushTexture {
        var x = seed.toLong() * 6364136223846793005L + 1
        return BrushTexture(256, 256, ByteArray(256 * 256) { x = x * 6364136223846793005L + 1442695040888963407L; (x ushr 33).toByte() })
    }

    private fun brush(id: String, ext: BrushExtras = BrushExtras.DEFAULT, mode: StrokeMode = StrokeMode.CAP_OPACITY) =
        BrushPreset(id, "B $id", BrushParams(presetId = id, mode = mode, ext = ext))

    // ---------------------------------------------------------------- конструктор

    @Test fun createUsesCurrentParamsWithoutColorAndFreshId() {
        val list = listOf(brush("user_1"))
        val r = BrushStudio.create(list, emptyMap(), BrushParams(size = 77f, color = 0xFFFF0000.toInt(), presetId = "pencil"))
        assertTrue(r.ok)
        assertEquals(2, r.list.size)
        val b = r.list.last()
        assertEquals("user_2", b.id)
        assertEquals(b.id, r.selected)
        assertEquals(77f, b.params.size, 0f)
        assertEquals(BrushParams().color, b.params.color)
        assertEquals(b.id, b.params.presetId)
    }

    @Test fun limitOf100IsEnforcedAndListUntouched() {
        val full = (1..BrushExchange.MAX_BRUSHES).map { brush("user_$it") }
        val c = BrushStudio.create(full, emptyMap(), BrushParams())
        assertFalse(c.ok); assertEquals(BrushStudio.ERR_FULL, c.error); assertTrue(c.list === full)
        val d = BrushStudio.duplicate(full, emptyMap(), "user_5")
        assertFalse(d.ok); assertTrue(d.list === full)
        val s = BrushStudio.save(full, emptyMap(), brush("user_new"), emptyMap())
        assertFalse(s.ok); assertEquals(full, s.list)
        // правка существующей кисти при полном списке разрешена
        val edit = BrushStudio.save(full, emptyMap(), full[3].copy(title = "Edited"), emptyMap())
        assertTrue(edit.ok); assertEquals("Edited", edit.list[3].title); assertEquals(100, edit.list.size)
    }

    @Test fun duplicateInsertsAfterOriginalAndSharesTextures() {
        val t = tex(1)
        val list = listOf(brush("user_1", BrushExtras(tipId = t.id)), brush("user_2"))
        val r = BrushStudio.duplicate(list, mapOf(t.id to t), "user_1")
        assertTrue(r.ok)
        assertEquals(listOf("user_1", "user_3", "user_2"), r.list.map { it.id })
        assertEquals("B user_1 (копия)", r.list[1].title)
        assertEquals(t.id, r.list[1].params.ext.tipId)
        assertEquals("user_3", r.list[1].params.presetId)
        assertEquals(setOf(t.id), r.textures.keys)
        assertFalse(BrushStudio.duplicate(list, emptyMap(), "nope").ok)
    }

    @Test fun duplicateTitleStaysWithinLimit() {
        val long = BrushPreset("user_1", "x".repeat(BrushExchange.MAX_TITLE), BrushParams(presetId = "user_1"))
        val r = BrushStudio.duplicate(listOf(long), emptyMap(), "user_1")
        assertTrue(r.list[1].title.length <= BrushExchange.MAX_TITLE)
        assertTrue(r.list[1].title.endsWith("(копия)"))
    }

    @Test fun renameCleansControlCharsAndKeepsOldOnBlank() {
        val list = listOf(brush("user_1"))
        assertEquals("Ink", BrushStudio.rename(list, emptyMap(), "user_1", "In\u0000k").list[0].title)
        assertEquals("B user_1", BrushStudio.rename(list, emptyMap(), "user_1", "   ").list[0].title)
        assertFalse(BrushStudio.rename(list, emptyMap(), "user_9", "x").ok)
    }

    @Test fun deleteDropsOrphanTexturesButKeepsShared() {
        val a = tex(1); val b = tex(2)
        val list = listOf(brush("user_1", BrushExtras(tipId = a.id, patternId = b.id)), brush("user_2", BrushExtras(patternId = b.id)))
        val r = BrushStudio.delete(list, mapOf(a.id to a, b.id to b), "user_1")
        assertTrue(r.ok)
        assertEquals(listOf("user_2"), r.list.map { it.id })
        assertEquals(setOf(b.id), r.textures.keys)
        assertEquals("user_2", r.selected)
        val last = BrushStudio.delete(r.list, r.textures, "user_2")
        assertTrue(last.list.isEmpty()); assertTrue(last.textures.isEmpty()); assertNull(last.selected)
    }

    @Test fun saveSanitizesDropsMissingTexturesAndKeepsColorNeutral() {
        val t = tex(3)
        val draft = BrushPreset("user_1", "Draft", BrushParams(presetId = "user_1", color = 0xFF00FF00.toInt(),
            ext = BrushExtras(tipId = t.id, patternId = "t0000000000000abc", blur = 5f, speedSize = 5000, startThickness = Float.NaN)))
        val r = BrushStudio.save(listOf(brush("user_1")), emptyMap(), draft, mapOf(t.id to t))
        assertTrue(r.ok)
        val e = r.list.single().params.ext
        assertEquals(t.id, e.tipId)
        assertNull("узор без текстуры выключается", e.patternId)
        assertEquals(1f, e.blur, 0f)
        assertEquals(SpeedThickness.MAX, e.speedSize)
        assertEquals(1f, e.startThickness, 0f)
        assertEquals(BrushParams().color, r.list.single().params.color)
        assertEquals(setOf(t.id), r.textures.keys)
    }

    @Test fun saveOfNewDraftGetsFreshIdNotBuiltinId() {
        val r = BrushStudio.save(listOf(brush("user_1")), emptyMap(), BrushPreset("pencil", "", BrushParams(presetId = "pencil")), emptyMap())
        assertTrue(r.ok)
        assertEquals("user_2", r.list.last().id)
        assertEquals("Своя кисть 2", r.list.last().title)
        assertEquals("pencil", BrushParams(presetId = "pencil").presetId)
    }

    @Test fun saveOverTextureBudgetRollsBack() {
        val list = listOf(brush("user_1"))
        val big = (1..20).map { noisy(it) }
        val usedBudget = BrushTextures.encodedSize(big)
        assertTrue("предпосылка: шум не помещается в бюджет", usedBudget > BrushTextures.BUDGET_BYTES)
        var cur = list; var textures = emptyMap<String, BrushTexture>()
        var failed: BrushStudio.Result? = null
        for ((i, t) in big.withIndex()) {
            val r = BrushStudio.save(cur, textures, brush("user_${i + 2}", BrushExtras(patternId = t.id)), mapOf(t.id to t))
            if (!r.ok) { failed = r; break }
            cur = r.list; textures = r.textures
        }
        assertNotNull(failed)
        assertEquals(TextureError.BUDGET.ru, failed!!.error)
        assertEquals(cur, failed.list)
        assertTrue(BrushTextures.encodedSize(textures.values) <= BrushTextures.BUDGET_BYTES)
    }

    @Test fun resetRestoresDefaultExtrasOnly() {
        val p = BrushParams(size = 50f, ext = BrushExtras(blur = 0.5f, type = BrushType.WATERCOLOR))
        val r = BrushStudio.reset(p)
        assertEquals(BrushExtras.DEFAULT, r.ext)
        assertEquals(50f, r.size, 0f)
    }

    @Test fun savedBrushSurvivesStorageRoundTrip() {
        val t = tex(4)
        val r = BrushStudio.save(emptyList(), emptyMap(), BrushPreset("", "Ink", BrushParams(ext = BrushExtras(tipId = t.id, type = BrushType.WATERCOLOR))), mapOf(t.id to t))
        val back = BrushExchange.loadFull(BrushExchange.encode(r.list, r.textures))
        assertEquals(r.list, back.items)
        assertEquals(t, back.textures[t.id])
    }

    // ---------------------------------------------------------------- песочница

    @Test fun sandboxAccumulatesAndClears() {
        val s = BrushSandbox(100, 50, maxDabs = 10)
        assertTrue(s.add(FloatArray(DabStroker.STRIDE * 4) { it.toFloat() }))
        assertEquals(4, s.count)
        assertTrue(s.add(FloatArray(0)))
        assertEquals(DabStroker.STRIDE * 4, s.snapshot().size)
        assertEquals(DabStroker.STRIDE.toFloat(), s.snapshot()[DabStroker.STRIDE], 0f)
        s.clear()
        assertEquals(0, s.count); assertEquals(0, s.snapshot().size)
    }

    @Test fun sandboxOverflowTruncatesAndReportsFull() {
        val s = BrushSandbox(100, 50, maxDabs = 10)
        assertFalse(s.add(FloatArray(DabStroker.STRIDE * 14)))
        assertEquals(10, s.count); assertTrue(s.full)
        assertFalse(s.add(FloatArray(DabStroker.STRIDE)))
        assertEquals(10, s.count)
        s.clear(); assertFalse(s.full)
        assertTrue(s.add(FloatArray(DabStroker.STRIDE * 3)))
    }

    @Test fun sandboxGrowsBufferBeyondInitialCapacity() {
        val s = BrushSandbox()
        repeat(5) { assertTrue(s.add(FloatArray(DabStroker.STRIDE * 900) { 1f })) }
        assertEquals(4500, s.count)
        assertEquals(4500 * DabStroker.STRIDE, s.snapshot().size)
    }

    @Test fun sandboxMapsTouchesThroughLetterbox() {
        val s = BrushSandbox(640, 360)
        // область 1280x1000: картинка 1280x720 по центру, сверху поле 140
        assertEquals(320f to 180f, s.toSandbox(640f, 500f, 1280f, 1000f))
        assertEquals(0f to 0f, s.toSandbox(0f, 140f, 1280f, 1000f))
        assertNull(s.toSandbox(640f, 50f, 1280f, 1000f))
        assertNull(s.toSandbox(10f, 10f, 0f, 100f))
        assertNull(s.toSandbox(Float.NaN, 10f, 100f, 100f))
        assertEquals(2f, s.scale(1280f, 1000f), 1e-6f)
        assertEquals(1f, s.scale(0f, 0f), 0f)
    }

    // ---------------------------------------------------------------- GPU

    @Test fun plainBrushNeedsNoGpuExtras() {
        assertNull(BrushGpu.pack(BrushParams(), emptyMap()))
        // ссылка на отсутствующую текстуру - тоже обычная кисть, а не сбой
        assertNull(BrushGpu.pack(BrushParams(ext = BrushExtras(tipId = "t0000000000000001", patternId = "t0000000000000002")), emptyMap()))
    }

    @Test fun packFollowsNativeFieldOrder() {
        val tip = tex(5); val pat = tex(6)
        val p = BrushParams(ext = BrushExtras(tipId = tip.id, tipStrength = 0.7f, shapeSmoothing = 0.4f, type = BrushType.WATERCOLOR,
            blend = BrushBlend.SCREEN, patternId = pat.id, patternMode = PatternMode.DAB, patternStrength = 0.6f, patternLower = 0.2f,
            patternScale = 2f, patternAngleDeg = 90f, patternOffsetX = 3f, patternOffsetY = -4f, patternSmoothing = 0.5f, jitterHue = 0.1f))
        val g = BrushGpu.pack(p, mapOf(tip.id to tip, pat.id to pat))!!
        assertEquals(BrushGpu.COUNT, g.ext.size)
        assertEquals(0.7f, g.ext[BrushGpu.TIP_STRENGTH], 0f)
        assertEquals(0.4f, g.ext[BrushGpu.SHAPE_SMOOTHING], 0f)
        assertEquals(1f, g.ext[BrushGpu.TYPE], 0f)
        assertEquals(2f, g.ext[BrushGpu.BLEND], 0f)
        assertEquals(2f, g.ext[BrushGpu.PAT_MODE], 0f)
        assertEquals(0.6f, g.ext[BrushGpu.PAT_STRENGTH], 0f)
        assertEquals(0.2f, g.ext[BrushGpu.PAT_LOWER], 0f)
        assertEquals(2f, g.ext[BrushGpu.PAT_SCALE], 0f)
        assertEquals((Math.PI / 2).toFloat(), g.ext[BrushGpu.PAT_ANGLE], 1e-6f)
        assertEquals(3f, g.ext[BrushGpu.PAT_OFF_X], 0f)
        assertEquals(-4f, g.ext[BrushGpu.PAT_OFF_Y], 0f)
        assertEquals(0.5f, g.ext[BrushGpu.PAT_SMOOTHING], 0f)
        assertEquals(1f, g.ext[BrushGpu.HSV], 0f)
        assertTrue(g.tip === tip); assertTrue(g.pattern === pat)
        assertEquals(java.lang.Long.parseUnsignedLong(tip.id.substring(1), 16), g.tipKey)
    }

    @Test fun dualWithoutPatternFallsBackToMono() {
        assertNull(BrushGpu.pack(BrushParams(ext = BrushExtras(type = BrushType.DUAL)), emptyMap()))
        val pat = tex(7)
        val g = BrushGpu.pack(BrushParams(ext = BrushExtras(type = BrushType.DUAL, patternId = pat.id, patternMode = PatternMode.CANVAS)), mapOf(pat.id to pat))!!
        assertEquals(BrushType.DUAL.gl.toFloat(), g.ext[BrushGpu.TYPE], 0f)
        assertEquals("двойная кисть - узор внутри штампа", PatternMode.DAB.gl.toFloat(), g.ext[BrushGpu.PAT_MODE], 0f)
        assertEquals(0f, g.ext[BrushGpu.TIP_STRENGTH], 0f)
    }

    @Test fun eraserIgnoresBlendAndColorJitter() {
        val e = BrushParams(mode = StrokeMode.ERASE, ext = BrushExtras(blend = BrushBlend.ADD, jitterHue = 1f, jitterBrightness = 1f))
        assertNull(BrushGpu.pack(e, emptyMap()))
        val t = tex(8)
        val g = BrushGpu.pack(e.copy(ext = e.ext.copy(tipId = t.id)), mapOf(t.id to t))!!
        assertEquals(0f, g.ext[BrushGpu.BLEND], 0f); assertEquals(0f, g.ext[BrushGpu.HSV], 0f)
    }

    @Test fun textureKeyRejectsBadIds() {
        assertEquals(0L, BrushGpu.key("nope"))
        assertEquals(0L, BrushGpu.key("t00000000000000ZZ"))
        assertEquals(1L, BrushGpu.key("t0000000000000000"))
        assertEquals(-1L, BrushGpu.key("tffffffffffffffff"))
    }

    // ---------------------------------------------------------------- «Скорость → толщина»: общая настройка

    @Test fun globalSpeedPrefIsSanitizedAndBrushValueWins() {
        assertEquals(SpeedThickness.MIN, SpeedThickness.sanitizePref(-5000))
        assertEquals(SpeedThickness.MAX_SPRAY, SpeedThickness.sanitizePref(99999))
        val plain = BrushParams()
        assertEquals(150, SpeedThickness.effective(plain, 150))
        assertEquals("обычная кисть не выше 500", SpeedThickness.MAX, SpeedThickness.effective(plain, 900))
        val spray = BrushParams(grain = GrainKind.SCREENTONE)
        assertTrue(SpeedThickness.isSprayLike(spray))
        assertEquals("скринтон - до 1000", 900, SpeedThickness.effective(spray, 900))
        val own = BrushParams(ext = BrushExtras(speedSize = 40))
        assertEquals(40, SpeedThickness.effective(own, 180))
    }

    @Test fun applyKeepsSameObjectWhenNeutral() {
        val p = BrushParams()
        assertTrue(SpeedThickness.apply(p, SpeedThickness.NEUTRAL) === p)
        assertEquals(30, SpeedThickness.apply(p, 30).ext.speedSize)
    }

    @Test fun speedUnitIsSafeOnBadInput() {
        assertEquals(1f, SpeedThickness.speedUnit(Float.NaN, 2f), 0f)
        assertEquals(1f, SpeedThickness.speedUnit(2f, 0f), 0f)
        assertEquals(1f, SpeedThickness.speedUnit(-1f, 2f), 0f)
        assertEquals(1.5f, SpeedThickness.speedUnit(3f, 2f), 1e-6f)
    }

    @Test fun globalSpeedChangesRealStrokeWidth() {
        fun widths(global: Int): Pair<Float, Float> {
            val p = SpeedThickness.apply(BrushParams(size = 40f, spacing = 0.1f), global)
            val st = DabStroker(p); st.pressureInput = false
            val out = ArrayList<Float>()
            fun take(d: FloatArray) { var i = 0; while (i < d.size) { out += d[i + 2]; i += DabStroker.STRIDE } }
            take(st.begin(0f, 0f, 1f, 0L))
            for (k in 1..10) take(st.add(k * 2f, 0f, 1f, k * 16L))            // медленно
            val slowMax = out.max(); out.clear()
            for (k in 1..20) take(st.add(20f + k * 60f, 0f, 1f, 160L + k * 8L))  // быстро
            take(st.end())
            return slowMax to out.min()
        }
        val (slowN, fastN) = widths(SpeedThickness.NEUTRAL)
        assertEquals(slowN, fastN, 1e-3f)
        val (_, fastThin) = widths(0)
        assertTrue("быстрый штрих тоньше при 0: $fastThin < $fastN", fastThin < fastN * 0.8f)
        val (_, fastThick) = widths(200)
        val thickMax = run {
            val p = SpeedThickness.apply(BrushParams(size = 40f, spacing = 0.1f), 200)
            val st = DabStroker(p); st.pressureInput = false
            var m = 0f
            fun take(d: FloatArray) { var i = 0; while (i < d.size) { m = maxOf(m, d[i + 2]); i += DabStroker.STRIDE } }
            take(st.begin(0f, 0f, 1f, 0L)); for (k in 1..20) take(st.add(k * 60f, 0f, 1f, k * 8L))
            m
        }
        assertTrue("быстрый штрих толще при 200: $thickMax > $slowN", thickMax > slowN * 1.2f)
        assertTrue(fastThick > 0f)
    }
}
