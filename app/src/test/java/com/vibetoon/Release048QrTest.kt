package com.vibetoon

import com.vibetoon.domain.paint.BrushExtras
import com.vibetoon.domain.paint.BrushParams
import com.vibetoon.domain.paint.BrushPreset
import com.vibetoon.domain.paint.BrushQr
import com.vibetoon.domain.paint.BrushTexture
import com.vibetoon.domain.paint.BrushType
import com.vibetoon.domain.paint.PatternMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.4.8: кисть через QR с телефона на планшет. Было: текстура, не поместившаяся в QR (~2,2 КБ), шла только ссылкой - на
 * другом устройстве её нет, и кисть молча рисовала простым круглым штампом. Стало: текстура уменьшается до 128…16 px и
 * едет внутри QR (узор на холсте того же размера), ссылка - последний вариант, а импорт без текстуры показывает окно.
 */
class Release048QrTest {
    private fun root(): File = listOf(File("src/main/java/com/vibetoon"), File("app/src/main/java/com/vibetoon")).first { it.isDirectory }
    private fun kt(path: String) = File(root(), path).readText()
    private fun noisy(seed: Long, side: Int): BrushTexture { val r = java.util.Random(seed); return BrushTexture(side, side, ByteArray(side * side) { r.nextInt(256).toByte() }) }

    private fun brush(tip: String?, pattern: String?, mode: PatternMode, type: BrushType = BrushType.MONO) = BrushPreset("user_3", "Карандаш с бумагой",
        BrushParams(size = 30f, spacing = 0.1f, ext = BrushExtras.DEFAULT.copy(tipId = tip, tipStrength = 0.8f, patternId = pattern,
            patternMode = mode, patternStrength = 0.7f, patternScale = 1.5f, type = type, jitterAngle = 0.5f)))

    @Test fun largeTipArrivesReducedInsteadOfAPlainRoundDab() {
        val tip = noisy(11, 256)
        val p = brush(tip.id, null, PatternMode.CANVAS)
        val enc = BrushQr.encode(p, mapOf(tip.id to tip))!!
        assertTrue(enc.text.length <= BrushQr.CAPACITY)
        assertTrue("уменьшена: ${enc.reducedSide}", enc.reducedSide in BrushQr.REDUCED_SIDES.toList())
        assertTrue(enc.referencedOnly.isEmpty())
        // на планшете своих текстур нет - кончик всё равно приезжает
        val q = BrushQr.decode(enc.text, emptySet(), emptyMap())
        assertTrue(BrushQr.report(q), q.ok)
        val got = q.result!!.items.single().params
        val id = got.ext.tipId
        assertNotNull("кончик не потерян", id)
        val t = q.result!!.textures[id]!!
        assertTrue(maxOf(t.w, t.h) <= enc.reducedSide)
        assertTrue(q.missingTextures.isEmpty())
        // остальные параметры - как у исходной кисти
        assertEquals(p.params.size, got.size, 0.01f); assertEquals(p.params.ext.tipStrength, got.ext.tipStrength, 0.01f)
        assertEquals(p.params.ext.jitterAngle, got.ext.jitterAngle, 0.01f)
    }

    @Test fun canvasPatternKeepsItsSizeOnTheCanvas() {
        val pat = noisy(12, 128)
        val r = BrushQr.reduced(brush(null, pat.id, PatternMode.CANVAS), mapOf(pat.id to pat), 32)!!
        assertEquals("узор в 4 раза меньше - масштаб в 4 раза больше", 1.5f * 4f, r.first.params.ext.patternScale, 1e-4f)
        assertEquals(32, r.second.getValue(r.first.params.ext.patternId!!).w)
        // узор по штампу и двойная кисть тянутся по штампу - масштаб не меняется
        assertEquals(1.5f, BrushQr.reduced(brush(null, pat.id, PatternMode.DAB), mapOf(pat.id to pat), 32)!!.first.params.ext.patternScale, 1e-4f)
        assertEquals(1.5f, BrushQr.reduced(brush(null, pat.id, PatternMode.CANVAS, BrushType.DUAL), mapOf(pat.id to pat), 32)!!.first.params.ext.patternScale, 1e-4f)
        // масштаб в пределах ползунка
        val huge = brush(null, pat.id, PatternMode.CANVAS).let { it.copy(params = it.params.copy(ext = it.params.ext.copy(patternScale = 6f))) }
        assertEquals(10f, BrushQr.reduced(huge, mapOf(pat.id to pat), 16)!!.first.params.ext.patternScale, 1e-4f)
        // уменьшать нечего
        assertNull(BrushQr.reduced(brush(null, pat.id, PatternMode.CANVAS), mapOf(pat.id to pat), 128))
    }

    @Test fun missingTextureIsExplainedNotSilent() {
        val tip = noisy(13, 128)
        val p = brush(tip.id, null, PatternMode.CANVAS)
        val bare = BrushQr.encode(p, emptyMap())!!.text.length
        val enc = BrushQr.encode(p, mapOf(tip.id to tip), capacity = bare + 30)!!
        val q = BrushQr.decode(enc.text, emptySet(), emptyMap())
        assertEquals(1, q.missingTextures.size)
        val msg = BrushQr.report(q)
        assertTrue(msg, msg.contains("штамп круглый") && msg.contains(".vtbrush"))
        val vm = kt("ui/MainViewModel.kt")
        assertTrue(vm.contains("_brushQrNotice") && vm.contains("fun dismissBrushQrNotice()"))
        val studio = kt("ui/shell/BrushStudioDialog.kt")
        assertTrue(studio.contains("vm.brushQrNotice.collectAsState()") && studio.contains("\"Кисть без текстуры\"") && studio.contains("\"Понятно\""))
        assertTrue(kt("ui/shell/BrushQrDialog.kt").contains("enc.reducedSide > 0"))
    }
}
