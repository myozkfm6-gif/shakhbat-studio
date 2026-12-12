package com.vibetoon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 0.3.1: связь доменных правил с таймлайном, ViewModel и окном цвета (поведение правил - в Release031TimelineColorTest).
 */
class Release031WiringTest {
    private fun kt(p: String) = File("src/main/java/com/vibetoon/$p").readText()
    private val timeline by lazy { kt("ui/timeline/TimelinePanel.kt") }
    private val vm by lazy { kt("ui/MainViewModel.kt") }
    private val picker by lazy { kt("ui/inspector/ColorPicker.kt") }

    @Test fun thumbnailsAreDrawnFromCacheOnlyForVisibleTiles() {
        assertTrue(timeline.contains("tp.drawable(x0, tw, minTile, vis0, vis1)"))
        assertTrue(timeline.contains("vm.frameThumb(l.id, s, decode = true)"))
        // миниатюры перерисовывают только отрисовку полос (версия читается в draw), без перекомпоновки панели
        assertTrue(timeline.contains("if (frameThumbVer >= 0 && tp.drawable("))
        assertTrue(vm.contains("decode && com.vibetoon.domain.perf.FrameThumbPolicy.mayDecode(_playing.value)"))
    }

    @Test fun paintSaveAndProjectSwitchInvalidateThumbs() {
        val save = vm.substringAfter("private suspend fun writePaintedLayer(").substringBefore("private fun writeLayerPng(")
        assertTrue(save.contains("frameThumbs.invalidate(destination); postFrameThumbRedraw()"))
        assertTrue(vm.contains("videoThumbs.clear()\n        frameThumbs.clear()"))
        assertTrue(vm.contains("frameThumbs.trim(level)"))
        assertTrue(vm.contains("frameThumbs.release()"))
        assertTrue(vm.contains("cellFileIndex = media.filter { it.kind == MediaKind.IMAGE && it.cells.isNotEmpty() }"))
    }

    @Test fun selectedCellAndRowAreOutlined() {
        assertTrue(timeline.contains("val selCell = if (isSel) tp.spanAt(cs, frame) else null"))
        assertTrue(timeline.contains("if (selCell == s)"))
        assertTrue(timeline.contains(".then(if (l.id in selection) Modifier.border(1.5.dp, accent) else Modifier)"))
    }

    @Test fun muteButtonsAreReactiveAndUndoable() {
        assertTrue(timeline.contains("MuteButton(a.muted) { vm.toggleMuted(a.id) }"))
        assertTrue(timeline.contains("if (l.id in soundIds) MuteButton(l.id in mutedIds) { vm.toggleMuted(l.id) }"))
        assertTrue(timeline.contains("L(com.vibetoon.domain.project.AudioMute.actionLabel(muted))"))
        assertTrue(timeline.contains("tooltip = { PlainTooltip {"))
        val setMuted = vm.substringAfter("fun setMuted(id: Int, on: Boolean) {").substringBefore("fun toggleMuted(")
        assertTrue(setMuted.contains("AudioMute.set(media, id, on) ?: return"))
        assertTrue("одна запись Undo до изменения", setMuted.indexOf("checkpoint(\"mute\$id\", force = true)") < setMuted.indexOf("media[i] = next[i]"))
        assertTrue(setMuted.contains("pushAudioMix()"))
        // pushAudioMix вызывается из rebuildLayers (Undo/Redo) - кнопки следят за тем же состоянием
        val mix = vm.substringAfter("private fun pushAudioMix() {").substringBefore("private val _soundIds")
        assertTrue(mix.contains("_mutedIds.value = muted") && mix.contains("_soundIds.value ="))
    }

    @Test fun colorPickerAdaptsToWidthWithoutScrollingChips() {
        assertTrue(picker.contains("val spec = ColorPickerLayout.spec(maxWidth.value)"))
        assertTrue(picker.contains("Modifier.weight(1f).height(36.dp)"))
        assertTrue(picker.contains("role = Role.Tab"))
        assertFalse("чипы режимов в прокрутке обрезались в портрете", picker.contains("FilterChip("))
        assertTrue(picker.contains("ChannelSlider(ch[2].label, vi, ch[2].max, ch[2].suffix"))
        assertTrue(picker.contains("Sliders(spec.fieldDp)"))
    }

    @Test fun newStringsHaveEnglishPairs() {
        val pairs = File("../tools/i18n/pairs2.py").readText()
        assertTrue(pairs.contains("\nВыключить звук|Mute sound\n"))
        assertTrue(pairs.contains("\nВключить звук|Unmute sound\n"))
    }
}
