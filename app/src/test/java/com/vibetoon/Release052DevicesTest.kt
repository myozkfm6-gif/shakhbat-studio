package com.vibetoon

import com.vibetoon.domain.render.PlayCellTextures
import com.vibetoon.domain.render.PlaybackProxy
import com.vibetoon.domain.render.TextureBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.5.2: покадровая Play на устройствах пользователей - Redmi Pad SE (4 ГБ, экран 90 Гц, скромный GPU) и Redmi K60 Ultra
 * (12+ ГБ, экран 144 Гц). Память рисунков Play, ступени масштаба и окна «Авто» по времени, а не по числу vsync.
 */
class Release052DevicesTest {
    private fun file(p: String): File = listOf(File(p), File("app/$p")).first { it.exists() }
    private val vm by lazy { file("src/main/java/com/vibetoon/ui/MainViewModel.kt").readText() }

    private val gib = 1024L * 1024L * 1024L

    /** Бюджет рисунков Play: Redmi Pad SE (4 ГБ, свободно ~2 ГБ) и K60 Ultra (12 ГБ). */
    private val padSeBudget = PlayCellTextures.budget(TextureBudget.compute(4 * gib, 2 * gib, false, 16384))
    private val k60Budget = PlayCellTextures.budget(TextureBudget.compute(12 * gib, 6 * gib, false, 16384))

    @Test fun budgetsOfUserDevices() {
        // Pad SE: ~491 МБ текстур, рисунки Play - четверть (~123 МБ); K60 Ultra - потолок 256 МБ
        assertTrue(padSeBudget in 115L * TextureBudget.MIB..130L * TextureBudget.MIB)
        assertEquals(256L * TextureBudget.MIB, k60Budget)
    }

    @Test fun heavyFrameByFrameOnPadSeStaysOnGpuPath() {
        // 3 слоя по 24 рисунка, холст 1920x1080: в 50% ~199 МБ (не помещалось - прежний путь с загрузкой на каждом кадре)
        val cells = List(72) { 1920 to 1080 }
        assertTrue(cells.sumOf { (w, h) -> PlaybackProxy.cellBytes(w, h, 0.5f) } > padSeBudget)
        assertEquals(0.375f, PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, cells, padSeBudget)!!, 1e-6f)
        // тот же проект на K60 Ultra - 50% (запас памяти больше)
        assertEquals(0.5f, PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, cells, k60Budget)!!, 1e-6f)
        // лёгкий проект - полный размер на обоих
        val light = List(10) { 1920 to 1080 }   // 10 x 10.5 МБ (с mip) = 110.6 МБ
        assertEquals(1f, PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, light, padSeBudget)!!, 1e-6f)
        assertEquals(1f, PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, light, k60Budget)!!, 1e-6f)
    }

    @Test fun fixedModesFallBackToSmallerDrawingsInsteadOfOldPath() {
        val cells = List(16) { 2048 to 2048 }   // 75% - 192 МБ, 50% - 85 МБ
        assertEquals(0.5f, PlaybackProxy.cellScale(PlaybackProxy.Mode.P75, cells, 128L * TextureBudget.MIB)!!, 1e-6f)
        assertEquals(0.75f, PlaybackProxy.cellScale(PlaybackProxy.Mode.P75, cells, 256L * TextureBudget.MIB)!!, 1e-6f)
        assertEquals(0.375f, PlaybackProxy.cellScale(PlaybackProxy.Mode.P50, List(30) { 2048 to 2048 }, 128L * TextureBudget.MIB)!!, 1e-6f)
        // «Выкл» - строго полный размер (иначе прежний путь), никогда не уменьшает молча
        assertNull(PlaybackProxy.cellScale(PlaybackProxy.Mode.OFF, cells, 128L * TextureBudget.MIB))
        // «75%» никогда не крупнее 75%
        assertEquals(0.75f, PlaybackProxy.cellScale(PlaybackProxy.Mode.P75, cells, 4096L * TextureBudget.MIB)!!, 1e-6f)
        // не помещается и в 37.5% - прежний путь (частичный кэш не берётся)
        assertNull(PlaybackProxy.cellScale(PlaybackProxy.Mode.AUTO, List(400) { 2048 to 2048 }, padSeBudget))
    }

    @Test fun sceneBufferNeverBelowHalf() {
        // ступень 37.5% - только для рисунков Play; буфер сцены по-прежнему не ниже 50%
        assertEquals(0.5f, PlaybackProxy.sceneScale(PlaybackProxy.Mode.AUTO, 0.375f), 1e-6f)
        assertEquals(PlaybackProxy.MIN_SCALE, PlaybackProxy.AUTO_STEPS.last(), 1e-6f)
        assertEquals(0.375f, PlaybackProxy.CELL_STEPS.last(), 1e-6f)
    }

    @Test fun autoWindowsLastTheSameTimeOnHighRefreshScreens() {
        val g = PlaybackProxy.AutoScale.GRACE_TICKS
        val w = PlaybackProxy.AutoScale.WINDOW
        // 60 Гц и ниже - как раньше
        assertEquals(g, PlaybackProxy.AutoScale.ticksFor(g, 60f))
        assertEquals(g, PlaybackProxy.AutoScale.ticksFor(g, 30f))
        assertEquals(g, PlaybackProxy.AutoScale.ticksFor(g, Float.NaN))
        // Pad SE 90 Гц, K60 Ultra 144 Гц, предел 240 Гц
        assertEquals(45, PlaybackProxy.AutoScale.ticksFor(g, 90f))
        assertEquals(108, PlaybackProxy.AutoScale.ticksFor(w, 144f))
        assertEquals(PlaybackProxy.AutoScale.ticksFor(w, 240f), PlaybackProxy.AutoScale.ticksFor(w, 1000f))

        // постоянное отставание: на 60 Гц ступень на (g + w)-м вызове, на 144 Гц - через то же время (в 2.4 раза больше вызовов)
        fun firstStep(a: PlaybackProxy.AutoScale): Int { for (i in 1..2000) if (a.onTick(5)) return i; return -1 }
        val at60 = firstStep(PlaybackProxy.AutoScale(1f, 60f))
        val at144 = firstStep(PlaybackProxy.AutoScale(1f, 144f))
        val at90 = firstStep(PlaybackProxy.AutoScale(1f, 90f))
        assertEquals(g + w, at60)
        assertEquals(PlaybackProxy.AutoScale.ticksFor(g, 144f) + PlaybackProxy.AutoScale.ticksFor(w, 144f), at144)
        assertEquals(at60 / 60.0, at144 / 144.0, 0.02)
        assertEquals(at60 / 60.0, at90 / 90.0, 0.02)
        // по умолчанию (без частоты) - прежнее поведение
        assertEquals(g + w, firstStep(PlaybackProxy.AutoScale()))
    }

    @Test fun shortCatchUpOnFastScreenDoesNotDropQualityTwice() {
        // K60 Ultra 144 Гц: после первой ступени Play догоняет отставание ~0.4 с - раньше этого хватало на вторую ступень
        val a = PlaybackProxy.AutoScale(1f, 144f)
        while (!a.onTick(5)) Unit
        assertEquals(0.75f, a.scale, 1e-6f)
        repeat((0.6 * 144).toInt()) { assertFalse(a.onTick(3)) }   // 0.6 с догоняния - меньше разогрева и окна по времени
        assertEquals(0.75f, a.scale, 1e-6f)
    }

    @Test fun playUsesDisplayRefreshForAuto() {
        assertTrue(vm.contains("val autoHz = runCatching { RenderHost.view?.display?.refreshRate }.getOrNull()?.takeIf { it >= 20f } ?: 60f"))
        assertTrue(vm.contains("PlaybackProxy.AutoScale(com.vibetoon.domain.render.PlaybackProxy.autoStart(viewW.toInt(), viewH.toInt()), autoHz)"))
        // подпись onTick не менялась (проверки 0.5.0/0.5.1)
        assertTrue(vm.contains("Mode.AUTO && ready && playAuto.onTick(if (target >= f) target - f else 0)"))
    }
}
