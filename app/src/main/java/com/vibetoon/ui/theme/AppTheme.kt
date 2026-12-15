package com.vibetoon.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp
import java.util.Locale

/** Один из 8 акцентных цветов: ключ имени (русский текст, переводится таблицей) и цвет. */
class Accent(val name: String, val color: Color)

/** Фиксированный список акцентов (как на референсе): индиго, красный, зелёный, фиолетовый, оранжевый, розовый, голубой, графитовый. */
val ACCENTS: List<Accent> = listOf(
    Accent("Индиго", Color(0xFF4558E8)),
    Accent("Красный", Color(0xFFE84747)),
    Accent("Зелёный", Color(0xFF2FBF62)),
    Accent("Фиолетовый", Color(0xFFAA4BE8)),
    Accent("Оранжевый", Color(0xFFEB9438)),
    Accent("Розовый", Color(0xFFE848C8)),
    Accent("Голубой", Color(0xFF3FA6EA)),
    Accent("Графитовый", Color(0xFF70757D))
)

/** Что выбрано в настройках внешнего вида; хранится в SharedPreferences и мгновенно применяется (все поля - состояние Compose). */
class AppSettings(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("vt_app", Context.MODE_PRIVATE)
    /** Спринт 39: окно цвета (последние цвета, режим) - отдельный раздел резервной копии. */
    private val colorPrefs = context.applicationContext.getSharedPreferences("vt_colors", Context.MODE_PRIVATE)

    /** "ru", "en", "zh" (0.4.2), "ja" (0.4.8) или пусто (ещё не выбран - берётся язык системы). */
    var lang by mutableStateOf(p.getString("lang", "") ?: "")
    /** "light", "dark" или "system". */
    var theme by mutableStateOf(p.getString("theme", "system") ?: "system")
    var accent by mutableIntStateOf(p.getInt("accent", 0).coerceIn(0, ACCENTS.size - 1))
    var onboarded by mutableStateOf(p.getBoolean("onboarded", false))
    /** Режим левши: панель инструментов уезжает вправо, панель слоёв влево. */
    var leftHanded by mutableStateOf(p.getBoolean("left", false))
    /** Вспомогательная сетка редактора; не влияет на содержимое проекта и экспорт. */
    var showGrid by mutableStateOf(p.getBoolean("show_grid", false))
    var gridCells by mutableIntStateOf(com.vibetoon.domain.render.CanvasGrid.density(p.getInt("grid_cells", 16)))
    fun saveGrid() { p.edit().putBoolean("show_grid", showGrid).putInt("grid_cells", gridCells).apply() }
    var resetFrameAfterPause by mutableStateOf(p.getBoolean("reset_frame_after_pause", false))
    var compatibleVideoExport by mutableStateOf(p.getBoolean("compatible_video_export", false))
    fun saveExport() { p.edit().putBoolean("compatible_video_export", compatibleVideoExport).putBoolean("perf_hud", perfHud).apply() }
    /** Панель метрик производительности поверх холста (время кадра, отсечённые слои, проходы эффектов). */
    var perfHud by mutableStateOf(p.getBoolean("perf_hud", false))
    /** 0.8.8: «Бета» - 2D-контроллер параметров (выключен - редактор работает как в 0.8.7). */
    var paramPadBeta by mutableStateOf(p.getBoolean(com.vibetoon.domain.anim.ParamPad.PREF, false))
    fun saveParamPadBeta() { p.edit().putBoolean(com.vibetoon.domain.anim.ParamPad.PREF, paramPadBeta).apply() }
    /** 0.5.0: «Разрешение при Play» - код режима PlaybackProxy.Mode (off / auto / 75 / 50), по умолчанию «Авто». */
    var playProxy by mutableStateOf(com.vibetoon.domain.render.PlaybackProxy.Mode.of(p.getString(com.vibetoon.domain.render.PlaybackProxy.PREF, null)).code)
    fun savePlayProxy() { p.edit().putString(com.vibetoon.domain.render.PlaybackProxy.PREF, playProxy).apply() }
    /** Векторный режим работы: кисть/ластик автоматически выбирают или создают слой по типу инструмента. */
    var vectorWorkflow by mutableStateOf(p.getBoolean("vector_workflow", false))
    /** Авто-режим пиксельного редактирования: при выборе кисти/ластика слой выбирается или создаётся сам. */
    var autoPixelEdit by mutableStateOf(p.getBoolean("auto_pixel_edit", false))
    /** Ластик и смаз (smudge) действуют только на выбранных слоях с путями (векторных). */
    var onlyEraseSelectedPaths by mutableStateOf(p.getBoolean("only_erase_selected_paths", false))
    /** Временные опорные точки: пивот действует только на время жеста и не сохраняется в проект. */
    var temporaryPivots by mutableStateOf(p.getBoolean("temporary_pivots", false))
    /** Правка опорной точки слоя включена (пивот перетаскивается на холсте). */
    var pivotEditing by mutableStateOf(p.getBoolean("pivot_editing", true))
    /** 0.3.9: рамка с ручками у выделенного слоя (углы, стороны, поворот) - трансформация одним пальцем. */
    var transformHandles by mutableStateOf(p.getBoolean("transform_handles", true))
    /** 0.6.0: рамка с ручками по нарисованному (границы по альфе), а не по рамке слоя размером с холст. */
    var transformFrameByDrawing by mutableStateOf(p.getBoolean(com.vibetoon.domain.ui.HandleFrame.PREF, com.vibetoon.domain.ui.HandleFrame.DEFAULT))
    var rotateCanvas by mutableStateOf(p.getBoolean("rotate_canvas_2f", true))
    fun savePixelModes() { p.edit().putBoolean("rotate_canvas_2f", rotateCanvas).putBoolean("vector_workflow", vectorWorkflow).putBoolean("auto_pixel_edit", autoPixelEdit).putBoolean("only_erase_selected_paths", onlyEraseSelectedPaths).putBoolean("temporary_pivots", temporaryPivots).putBoolean("pivot_editing", pivotEditing).putBoolean("transform_handles", transformHandles).putBoolean(com.vibetoon.domain.ui.HandleFrame.PREF, transformFrameByDrawing).apply() }
    var checkerThumbnails by mutableStateOf(p.getBoolean("checker_thumbnails", false))
    /** Спринт 31: плавное появление панелей и окон (вместе с системным масштабом анимаций; 0 в Android - мгновенно). */
    var uiAnimations by mutableStateOf(p.getBoolean("ui_animations", true))
    fun saveMotion() { p.edit().putBoolean("ui_animations", uiAnimations).apply() }
    // До появления настройки звук при скраббинге был включён всегда.
    var audioWhileScrubbing by mutableStateOf(p.getBoolean("audio_while_scrubbing", true))
    /** Пакет 23: PSD Import Mode (код PsdInsertPlan.Mode: 0 слои как в файле, 1 одним слоем, 2 слои как кадры). */
    var psdImportMode by mutableStateOf(p.getInt("psd_import_mode", 0))
    fun savePsdImportMode() { p.edit().putInt("psd_import_mode", psdImportMode).apply() }
    /** Пакет 22: Show Symbol Context (по умолчанию вкл.) и Symbol Context Opacity в процентах (5-100, по умолчанию 30). */
    var symbolContext by mutableStateOf(p.getBoolean("symbol_context", true))
    var symbolContextOpacity by mutableStateOf(p.getInt("symbol_context_opacity", com.vibetoon.domain.render.SymbolContext.DEFAULT_OPACITY_PERCENT))
    fun saveSymbolContext() { p.edit().putBoolean("symbol_context", symbolContext).putInt("symbol_context_opacity", symbolContextOpacity).apply() }
    fun savePlaybackAndDisplay() { p.edit().putBoolean("reset_frame_after_pause", resetFrameAfterPause).putBoolean("checker_thumbnails", checkerThumbnails).putBoolean("audio_while_scrubbing", audioWhileScrubbing).apply() }
    // Значения по умолчанию сохраняют прежнее поведение редактора.
    var autoKeyframes by mutableStateOf(p.getBoolean("auto_keyframes", false))
    var shapeAssist by mutableStateOf(p.getBoolean("shape_assist", false))
    var touchDetection by mutableStateOf(p.getBoolean("touch_detection", false))
    var doubleTapMultiSelect by mutableStateOf(p.getBoolean("double_tap_multi_select", false))
    var manualSelectionClose by mutableStateOf(p.getBoolean("manual_selection_close", false))
    var showMotionPath by mutableStateOf(p.getBoolean("show_motion_path", false))
    /** 0.6.6: пунктир траектории эффекта «Движение по пути» во время Play (по умолчанию включён). */
    var showFxPathsOnPlay by mutableStateOf(p.getBoolean(com.vibetoon.domain.ui.FxTrajectory.PREF, com.vibetoon.domain.ui.FxTrajectory.DEFAULT))
    /** 0.3.6: стрелки у края панели к кнопке урока, которая за краем прокрутки. */
    var coachArrows by mutableStateOf(p.getBoolean("coach_arrows", true))
    var refocusButton by mutableStateOf(p.getBoolean("refocus_button", false))
    var followCamera by mutableStateOf(p.getBoolean("follow_camera", false))
    var longPressPicker by mutableStateOf(p.getBoolean("long_press_picker", false))
    var fingerDrawing by mutableStateOf(p.getBoolean("finger_drawing", true))
    var cursorEnabled by mutableStateOf(p.getBoolean("cursor_enabled", true))
    var cursorHoverPreview by mutableStateOf(p.getBoolean("cursor_hover_preview", false))
    var quickSelection by mutableStateOf(p.getBoolean("quick_selection", false))
    var selectLayersOnCanvas by mutableStateOf(p.getBoolean("select_layers_canvas", true))
    fun saveSprint68() { p.edit().putBoolean("shape_assist", shapeAssist).putBoolean("touch_detection", touchDetection).putBoolean("double_tap_multi_select", doubleTapMultiSelect).putBoolean("manual_selection_close", manualSelectionClose).putBoolean("show_motion_path", showMotionPath).putBoolean(com.vibetoon.domain.ui.FxTrajectory.PREF, showFxPathsOnPlay).putBoolean("coach_arrows", coachArrows).putBoolean("refocus_button", refocusButton).putBoolean("follow_camera", followCamera).putBoolean("long_press_picker", longPressPicker).putBoolean("finger_drawing", fingerDrawing).putBoolean("cursor_enabled", cursorEnabled).putBoolean("cursor_hover_preview", cursorHoverPreview).putBoolean("select_layers_canvas", selectLayersOnCanvas).putBoolean("quick_selection", quickSelection).apply() }
    /** Stylus sprint: кривая нажима пера (строка PressureCurve), стабилизация 1–10, ластик на обратном конце пера, индикатор нажима на холсте. */
    var pressureCurve by mutableStateOf(com.vibetoon.domain.input.PressureCurve.decode(p.getString("pressure_curve", null)).encode())
    var stabilization by mutableStateOf(p.getInt("stabilization", com.vibetoon.domain.input.StrokeStabilizer.DEFAULT_LEVEL).coerceIn(1, 10))
    /** Спринт 66: интерполяция штриха между точками касания (StrokeCurve: 0 - отрезки, 1 - мягкая, 2 - сильная). */
    var strokeInterpolation by mutableStateOf(com.vibetoon.domain.paint.StrokeCurve.sanitize(p.getInt(com.vibetoon.domain.paint.StrokeCurve.PREF, com.vibetoon.domain.paint.StrokeCurve.DEFAULT)))
    /** 0.3.0: «Скорость → толщина» -100..1000 (100 - выкл; предел кисти 500, аэрограф/скринтон 1000), см. SpeedThickness. */
    var speedThickness by mutableStateOf(com.vibetoon.domain.paint.SpeedThickness.sanitizePref(p.getInt(com.vibetoon.domain.paint.SpeedThickness.PREF, com.vibetoon.domain.paint.SpeedThickness.NEUTRAL)))
    /** 0.8.20: «Нажим → прозрачность» 0..100 % (только перо; маркер, «Обводка» и ластик - без неё), см. PressureOpacity. */
    var pressureOpacity by mutableStateOf(com.vibetoon.domain.paint.PressureOpacity.sanitize(p.getInt("pressure_opacity", com.vibetoon.domain.paint.PressureOpacity.DEFAULT)))   // ключ = PressureOpacity.PREF
    var stylusEraserTip by mutableStateOf(p.getBoolean("stylus_eraser_tip", true))
    var pressureHud by mutableStateOf(p.getBoolean("pressure_hud", false))
    /** 0.8.1: круг курсора кисти по нажиму пера (PressureCursor); выключено - круг фиксированного размера. */
    var pressureCursor by mutableStateOf(p.getBoolean(com.vibetoon.domain.input.PressureCursor.PREF, com.vibetoon.domain.input.PressureCursor.DEFAULT))
    /** Спринт 40: наклон пера меняет кисть (TiltMath.Mode: 0 - не влияет, 1 - толщина, 2 - штриховка, 3 - плоское перо) и сила 0..100. */
    var stylusTilt by mutableStateOf(com.vibetoon.domain.input.TiltMath.Mode.of(p.getInt("stylus_tilt", 0)).id)
    var stylusTiltStrength by mutableStateOf(p.getInt("stylus_tilt_strength", com.vibetoon.domain.input.TiltMath.DEFAULT_STRENGTH).coerceIn(0, 100))
    /** Спринт 44: кнопка на корпусе пера (StylusButtons.Action: 0 - не использовать, 1 - ластик, пока зажата, 2 - пипетка). */
    var stylusButton by mutableStateOf(com.vibetoon.domain.input.StylusButtons.Action.of(p.getInt(com.vibetoon.domain.input.StylusButtons.PREF, com.vibetoon.domain.input.StylusButtons.DEFAULT.id)).id)
    /** 0.8.22: «Пальцем не рисовать после пера» (как «Рисование касанием: авто» в Krita), фильтр ладони по пятну касания, отклик пера на панелях. */
    var touchPaintAuto by mutableStateOf(p.getBoolean("touch_paint_auto", true))   // ключ = TouchPaintPolicy.PREF_AUTO
    var palmContactFilter by mutableStateOf(p.getBoolean("palm_contact_filter", true))   // ключ = TouchPaintPolicy.PREF_PALM
    var penPanelResponse by mutableStateOf(com.vibetoon.domain.input.PenPanelResponse.sanitize(p.getInt("pen_panel_response", com.vibetoon.domain.input.PenPanelResponse.DEFAULT)))   // ключ = PenPanelResponse.PREF
    fun saveStylus() { p.edit().putBoolean("touch_paint_auto", touchPaintAuto).putBoolean("palm_contact_filter", palmContactFilter).putInt("pen_panel_response", com.vibetoon.domain.input.PenPanelResponse.sanitize(penPanelResponse)).putString("pressure_curve", pressureCurve).putInt("stabilization", stabilization.coerceIn(1, 10)).putBoolean("stylus_eraser_tip", stylusEraserTip).putBoolean("pressure_hud", pressureHud).putBoolean(com.vibetoon.domain.input.PressureCursor.PREF, pressureCursor).putInt("stylus_tilt", stylusTilt).putInt("stylus_tilt_strength", stylusTiltStrength.coerceIn(0, 100)).putInt(com.vibetoon.domain.input.StylusButtons.PREF, stylusButton).putInt(com.vibetoon.domain.paint.StrokeCurve.PREF, com.vibetoon.domain.paint.StrokeCurve.sanitize(strokeInterpolation)).putInt(com.vibetoon.domain.paint.SpeedThickness.PREF, com.vibetoon.domain.paint.SpeedThickness.sanitizePref(speedThickness)).putInt(com.vibetoon.domain.paint.PressureOpacity.PREF, com.vibetoon.domain.paint.PressureOpacity.sanitize(pressureOpacity)).apply() }
    fun resetStylus() {
        pressureCurve = com.vibetoon.domain.input.PressureCurve.DEFAULT_ENCODED; stabilization = com.vibetoon.domain.input.StrokeStabilizer.DEFAULT_LEVEL
        stylusEraserTip = true; pressureHud = false; pressureCursor = com.vibetoon.domain.input.PressureCursor.DEFAULT
        stylusTilt = 0; stylusTiltStrength = com.vibetoon.domain.input.TiltMath.DEFAULT_STRENGTH
        strokeInterpolation = com.vibetoon.domain.paint.StrokeCurve.DEFAULT
        speedThickness = com.vibetoon.domain.paint.SpeedThickness.NEUTRAL
        pressureOpacity = com.vibetoon.domain.paint.PressureOpacity.DEFAULT
        touchPaintAuto = com.vibetoon.domain.input.TouchPaintPolicy.DEFAULT_AUTO; palmContactFilter = com.vibetoon.domain.input.TouchPaintPolicy.DEFAULT_PALM
        penPanelResponse = com.vibetoon.domain.input.PenPanelResponse.DEFAULT
        stylusButton = com.vibetoon.domain.input.StylusButtons.DEFAULT.id; saveStylus()
        forcedTaperMode = 0; forcedTaperStart = com.vibetoon.domain.paint.ForcedTaper.DEFAULT_START_DP; forcedTaperEnd = com.vibetoon.domain.paint.ForcedTaper.DEFAULT_END_DP
        forcedTaperTip = com.vibetoon.domain.paint.ForcedTaper.DEFAULT_TIP; forcedTaperFade = com.vibetoon.domain.paint.ForcedTaper.DEFAULT_FADE
        forcedTaperSpeed = com.vibetoon.domain.paint.ForcedTaper.DEFAULT_SPEED; saveForcedTaper()
    }
    // ключи пера всегда есть в настройках, чтобы «Manual Backup» сохранял их и с типами по умолчанию
    init { if (!p.contains("pressure_curve") || !p.contains("stabilization")) saveStylus() }
    init { if (!p.contains("stylus_tilt")) saveStylus() }   // спринт 40: ключи наклона тоже попадают в Manual Backup
    init { if (!p.contains(com.vibetoon.domain.input.StylusButtons.PREF)) saveStylus() }   // спринт 44: и кнопка пера
    init { if (!p.contains(com.vibetoon.domain.paint.StrokeCurve.PREF)) saveStylus() }   // спринт 66: и интерполяция штриха (Manual Backup)
    init { if (!p.contains(com.vibetoon.domain.paint.SpeedThickness.PREF)) saveStylus() }   // 0.3.0: и «Скорость → толщина»
    init { if (!p.contains(com.vibetoon.domain.paint.PressureOpacity.PREF)) saveStylus() }   // 0.8.20: и «Нажим → прозрачность» (Manual Backup)
    /** 0.4.8: «Принудительное ослабление» (ForcedTaper, ключи "forced_taper", "forced_taper_start"...): режим, длины начала/конца (dp), толщина и непрозрачность концов (%), скорость. */
    var forcedTaperMode by mutableStateOf(com.vibetoon.domain.paint.ForcedTaper.Mode.of(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF, 0)).id)
    var forcedTaperStart by mutableStateOf(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_START, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_START_DP).coerceIn(0, com.vibetoon.domain.paint.ForcedTaper.MAX_DP))
    var forcedTaperEnd by mutableStateOf(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_END, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_END_DP).coerceIn(0, com.vibetoon.domain.paint.ForcedTaper.MAX_DP))
    var forcedTaperTip by mutableStateOf(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_TIP, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_TIP).coerceIn(0, 100))
    var forcedTaperFade by mutableStateOf(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_FADE, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_FADE).coerceIn(0, 100))
    var forcedTaperSpeed by mutableStateOf(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_SPEED, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_SPEED).coerceIn(com.vibetoon.domain.paint.SpeedThickness.MIN, com.vibetoon.domain.paint.SpeedThickness.SLIDER_MAX))
    fun forcedTaper(): com.vibetoon.domain.paint.ForcedTaper.Settings = com.vibetoon.domain.paint.ForcedTaper.Settings(
        com.vibetoon.domain.paint.ForcedTaper.Mode.of(forcedTaperMode), forcedTaperStart, forcedTaperEnd, forcedTaperTip, forcedTaperFade, forcedTaperSpeed).sanitized()
    fun saveForcedTaper() {
        val s = forcedTaper()
        p.edit().putInt(com.vibetoon.domain.paint.ForcedTaper.PREF, s.mode.id).putInt(com.vibetoon.domain.paint.ForcedTaper.PREF_START, s.startDp)
            .putInt(com.vibetoon.domain.paint.ForcedTaper.PREF_END, s.endDp).putInt(com.vibetoon.domain.paint.ForcedTaper.PREF_TIP, s.tip)
            .putInt(com.vibetoon.domain.paint.ForcedTaper.PREF_FADE, s.fade).putInt(com.vibetoon.domain.paint.ForcedTaper.PREF_SPEED, s.speed).apply()
    }
    private fun loadForcedTaper() {
        forcedTaperMode = com.vibetoon.domain.paint.ForcedTaper.Mode.of(p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF, 0)).id
        forcedTaperStart = p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_START, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_START_DP).coerceIn(0, com.vibetoon.domain.paint.ForcedTaper.MAX_DP)
        forcedTaperEnd = p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_END, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_END_DP).coerceIn(0, com.vibetoon.domain.paint.ForcedTaper.MAX_DP)
        forcedTaperTip = p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_TIP, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_TIP).coerceIn(0, 100)
        forcedTaperFade = p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_FADE, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_FADE).coerceIn(0, 100)
        forcedTaperSpeed = p.getInt(com.vibetoon.domain.paint.ForcedTaper.PREF_SPEED, com.vibetoon.domain.paint.ForcedTaper.DEFAULT_SPEED).coerceIn(com.vibetoon.domain.paint.SpeedThickness.MIN, com.vibetoon.domain.paint.SpeedThickness.SLIDER_MAX)
    }
    init { if (!p.contains(com.vibetoon.domain.paint.ForcedTaper.PREF)) saveForcedTaper() }   // 0.4.8: ключи попадают в Manual Backup
    var stepFrames by mutableStateOf(p.getBoolean("step_frames", true))
    var quickDeleteDrawing by mutableStateOf(p.getBoolean("quick_delete_drawing", false))
    var selectionMaskVisible by mutableStateOf(p.getBoolean("selection_mask_visible", true))
    var boneColors by mutableStateOf(p.getBoolean("bone_colors", false))
    /** 0.3.0: скрывать жёлтую рамку выделения, пока выбрана кисть или ластик (только отображение). */
    var hideFramePainting by mutableStateOf(p.getBoolean(com.vibetoon.domain.ui.SelectionFrameVisibility.PREF, false))
    /** 0.3.0: масштаб интерфейса в процентах (пределы по устройству и ориентации - UiScale.effective). */
    var uiScalePercent by mutableStateOf(com.vibetoon.domain.ui.UiScale.sanitize(p.getInt(com.vibetoon.domain.ui.UiScale.PREF, com.vibetoon.domain.ui.UiScale.DEFAULT)))
    fun saveRelease030() { p.edit().putBoolean(com.vibetoon.domain.ui.SelectionFrameVisibility.PREF, hideFramePainting).putInt(com.vibetoon.domain.ui.UiScale.PREF, com.vibetoon.domain.ui.UiScale.sanitize(uiScalePercent)).apply() }
    init { if (!p.contains(com.vibetoon.domain.ui.UiScale.PREF)) saveRelease030() }   // 0.3.0: ключи попадают в Manual Backup
    fun saveSprint67() { p.edit().putBoolean("auto_keyframes", autoKeyframes).putBoolean("step_frames", stepFrames).putBoolean("quick_delete_drawing", quickDeleteDrawing).putBoolean("selection_mask_visible", selectionMaskVisible).putBoolean("bone_colors", boneColors).apply() }
    /** Касание двумя пальцами - Undo, тремя - Redo (по умолчанию выключено, чтобы не мешать жестам камеры). */
    /** Пакет 10: «Import Images as Symbols» - «+ Изображение» сразу создаёт символ с экземпляром. */
    var importImagesAsSymbols by mutableStateOf(p.getBoolean("import_images_as_symbols", false))
    /** Пакет 12: Resolution Limit - картинки при импорте уменьшаются до длинной стороны холста. */
    var resolutionLimit by mutableStateOf(p.getBoolean("import_resolution_limit", false))
    /** Пакет 16: замки слоёв PSD переносятся при импорте; текст PSD - картинкой (выкл. - редактируемый текст). */
    var importLayerLocks by mutableStateOf(p.getBoolean("import_layer_locks", false))
    var importTextAsPixels by mutableStateOf(p.getBoolean("import_text_as_pixels", true))
    /** Пакет 17: «+ Изображение» вписывает картинку в рисунок выбранного слоя-картинки (на плейхеде). */
    var importIntoDrawing by mutableStateOf(p.getBoolean("import_into_drawing", false))
    fun saveImport() { p.edit().putBoolean("import_images_as_symbols", importImagesAsSymbols).putBoolean("import_resolution_limit", resolutionLimit)
        .putBoolean("import_layer_locks", importLayerLocks).putBoolean("import_text_as_pixels", importTextAsPixels).putBoolean("import_into_drawing", importIntoDrawing).apply() }
    /** Спринт 41: проект продлевается под длину добавленного аудио и видео (по умолчанию вкл.). */
    var autoExtendMedia by mutableStateOf(p.getBoolean("auto_extend_media", true))
    /** Спринт 41: импорт и экспорт видео продолжаются в фоне (служба с уведомлением; по умолчанию вкл.). */
    var backgroundWork by mutableStateOf(p.getBoolean("background_work", true))
    /** Спринт 41: «Добавить ключ» и автоключ кости ставят ключи всей цепочке (родители и дочерние кости). */
    var boneChainKeys by mutableStateOf(p.getBoolean("bone_chain_keys", true))
    fun saveSprint41() { p.edit().putBoolean("auto_extend_media", autoExtendMedia).putBoolean("background_work", backgroundWork).putBoolean("bone_chain_keys", boneChainKeys).apply() }
    // ключи есть в Manual Backup с первого запуска (копия переносит только записанные настройки)
    init { if (!p.contains("auto_extend_media") || !p.contains("background_work") || !p.contains("bone_chain_keys")) saveSprint41() }
    var tap2Undo by mutableStateOf(p.getBoolean("tap2", false))
    var tap3Redo by mutableStateOf(p.getBoolean("tap3", false))
    fun saveGestures() { p.edit().putBoolean("tap2", tap2Undo).putBoolean("tap3", tap3Redo).apply() }
    /** Свои клавиши: действие -> код клавиши Android (только отличающиеся от умолчания). */
    val hotkeys = androidx.compose.runtime.mutableStateMapOf<com.vibetoon.domain.HotkeyAction, Int>().also { m ->
        for (a in com.vibetoon.domain.HotkeyAction.values()) p.getInt("hk_" + a.name, -1).takeIf { it >= 0 }?.let { m[a] = it }
    }
    fun setHotkey(a: com.vibetoon.domain.HotkeyAction, code: Int) {
        if (code == com.vibetoon.domain.Hotkeys.DEFAULTS.getValue(a)) { hotkeys.remove(a); p.edit().remove("hk_" + a.name).apply() }
        else { hotkeys[a] = code; p.edit().putInt("hk_" + a.name, code).apply() }
    }
    fun resetHotkeys() { hotkeys.clear(); val e = p.edit(); for (a in com.vibetoon.domain.HotkeyAction.values()) e.remove("hk_" + a.name); e.apply() }

    /**
     * Спринт 49: свои кривые плавности (UserCurves) - общие для всех проектов. Лежат в «vt_app», поэтому попадают в
     * «Резервную копию вручную» и восстанавливаются «Импортом копии»; при обновлении APK не теряются.
     */
    var userCurves by mutableStateOf(com.vibetoon.domain.anim.UserCurves.decode(p.getString(com.vibetoon.domain.anim.UserCurves.PREF, null)))
        private set
    fun saveUserCurves(list: List<com.vibetoon.domain.anim.UserCurves.Saved>) {
        userCurves = list
        // commit: своя кривая записана сразу (не теряется, если приложение закроют сразу после сохранения)
        p.edit().putString(com.vibetoon.domain.anim.UserCurves.PREF, com.vibetoon.domain.anim.UserCurves.encode(list)).commit()
    }

    val effectiveLang: String get() = com.vibetoon.domain.settings.AppLanguage.effective(lang, Locale.getDefault().language)

    fun save() {
        p.edit().putString("lang", lang).putString("theme", theme).putInt("accent", accent).putBoolean("onboarded", onboarded).putBoolean("left", leftHanded).apply()
    }

    fun reset() { lang = ""; theme = "system"; accent = 0; save(); uiScalePercent = com.vibetoon.domain.ui.UiScale.DEFAULT; saveRelease030() }

    /** Пакет 10: «Reset» во вкладке «Отображение» - значения отображения по умолчанию. */
    fun resetDisplay() {
        leftHanded = false; showGrid = false; gridCells = com.vibetoon.domain.render.CanvasGrid.density(16)
        checkerThumbnails = false; selectionMaskVisible = true; boneColors = false; hideFramePainting = false
        symbolContext = true; symbolContextOpacity = com.vibetoon.domain.render.SymbolContext.DEFAULT_OPACITY_PERCENT
        uiAnimations = true
        save(); saveGrid(); savePlaybackAndDisplay(); saveSprint67(); saveSymbolContext(); saveMotion(); saveRelease030()
    }

    /** Пакет 10: резервная копия всех настроек (JSON) для «Manual Backup». */
    fun backupJson(): String = com.vibetoon.domain.settings.SettingsBackup.encode(p.all, colors = colorPrefs.all)

    /** Пакет 10: «Import Backup» - значения записываются с типами текущих настроек и сразу применяются. */
    fun importBackup(text: String): Boolean {
        val values = com.vibetoon.domain.settings.SettingsBackup.decode(text) ?: return false
        val cur = p.all
        val e = p.edit()
        for ((k, v) in values) {
            // спринт 61: тип - по текущему значению ключа (SettingsBackup.restorable), неподходящее пропускается
            when (val r = com.vibetoon.domain.settings.SettingsBackup.restorable(cur[k], v)) {
                is Float -> e.putFloat(k, r)
                is Long -> e.putLong(k, r)
                is Int -> e.putInt(k, r)
                is Boolean -> e.putBoolean(k, r)
                is String -> e.putString(k, r)
                else -> Unit
            }
        }
        e.commit()
        // спринт 39: последние цвета и режим окна цвета (в старых копиях раздела нет - ничего не меняется)
        val colors = com.vibetoon.domain.settings.SettingsBackup.decodeColors(text)
        if (colors.isNotEmpty()) {
            val ce = colorPrefs.edit()
            (colors["recent"] as? String)?.let { ce.putString("recent", it) }
            (colors["mode"] as? Number)?.let { ce.putInt("mode", it.toInt()) }
            ce.commit()
        }
        reload()
        return true
    }

    /** Перечитать все значения из настроек (после импорта копии). */
    private fun reload() {
        lang = p.getString("lang", "") ?: ""
        theme = p.getString("theme", "system") ?: "system"
        accent = p.getInt("accent", 0).coerceIn(0, ACCENTS.size - 1)
        onboarded = p.getBoolean("onboarded", false)
        leftHanded = p.getBoolean("left", false)
        showGrid = p.getBoolean("show_grid", false)
        gridCells = com.vibetoon.domain.render.CanvasGrid.density(p.getInt("grid_cells", 16))
        resetFrameAfterPause = p.getBoolean("reset_frame_after_pause", false)
        compatibleVideoExport = p.getBoolean("compatible_video_export", false)
        perfHud = p.getBoolean("perf_hud", false)
        paramPadBeta = p.getBoolean(com.vibetoon.domain.anim.ParamPad.PREF, false)
        playProxy = com.vibetoon.domain.render.PlaybackProxy.Mode.of(p.getString(com.vibetoon.domain.render.PlaybackProxy.PREF, null)).code
        vectorWorkflow = p.getBoolean("vector_workflow", false)
        autoPixelEdit = p.getBoolean("auto_pixel_edit", false)
        onlyEraseSelectedPaths = p.getBoolean("only_erase_selected_paths", false)
        temporaryPivots = p.getBoolean("temporary_pivots", false)
        pivotEditing = p.getBoolean("pivot_editing", true)
        transformHandles = p.getBoolean("transform_handles", true)
        transformFrameByDrawing = p.getBoolean(com.vibetoon.domain.ui.HandleFrame.PREF, com.vibetoon.domain.ui.HandleFrame.DEFAULT)
        rotateCanvas = p.getBoolean("rotate_canvas_2f", true)
        checkerThumbnails = p.getBoolean("checker_thumbnails", false)
        uiAnimations = p.getBoolean("ui_animations", true)
        symbolContext = p.getBoolean("symbol_context", true)
        psdImportMode = p.getInt("psd_import_mode", 0)
        symbolContextOpacity = p.getInt("symbol_context_opacity", com.vibetoon.domain.render.SymbolContext.DEFAULT_OPACITY_PERCENT)
        audioWhileScrubbing = p.getBoolean("audio_while_scrubbing", true)
        autoKeyframes = p.getBoolean("auto_keyframes", false)
        shapeAssist = p.getBoolean("shape_assist", false)
        touchDetection = p.getBoolean("touch_detection", false)
        doubleTapMultiSelect = p.getBoolean("double_tap_multi_select", false)
        manualSelectionClose = p.getBoolean("manual_selection_close", false)
        showMotionPath = p.getBoolean("show_motion_path", false)
        showFxPathsOnPlay = p.getBoolean(com.vibetoon.domain.ui.FxTrajectory.PREF, com.vibetoon.domain.ui.FxTrajectory.DEFAULT)
        coachArrows = p.getBoolean("coach_arrows", true)
        refocusButton = p.getBoolean("refocus_button", false)
        followCamera = p.getBoolean("follow_camera", false)
        longPressPicker = p.getBoolean("long_press_picker", false)
        fingerDrawing = p.getBoolean("finger_drawing", true)
        pressureCurve = com.vibetoon.domain.input.PressureCurve.decode(p.getString("pressure_curve", null)).encode()
        stabilization = p.getInt("stabilization", com.vibetoon.domain.input.StrokeStabilizer.DEFAULT_LEVEL).coerceIn(1, 10)
        stylusEraserTip = p.getBoolean("stylus_eraser_tip", true)
        touchPaintAuto = p.getBoolean("touch_paint_auto", true)
        palmContactFilter = p.getBoolean("palm_contact_filter", true)
        penPanelResponse = com.vibetoon.domain.input.PenPanelResponse.sanitize(p.getInt("pen_panel_response", com.vibetoon.domain.input.PenPanelResponse.DEFAULT))
        pressureHud = p.getBoolean("pressure_hud", false)
        pressureCursor = p.getBoolean(com.vibetoon.domain.input.PressureCursor.PREF, com.vibetoon.domain.input.PressureCursor.DEFAULT)
        stylusTilt = com.vibetoon.domain.input.TiltMath.Mode.of(p.getInt("stylus_tilt", 0)).id
        stylusTiltStrength = p.getInt("stylus_tilt_strength", com.vibetoon.domain.input.TiltMath.DEFAULT_STRENGTH).coerceIn(0, 100)
        stylusButton = com.vibetoon.domain.input.StylusButtons.Action.of(p.getInt(com.vibetoon.domain.input.StylusButtons.PREF, com.vibetoon.domain.input.StylusButtons.DEFAULT.id)).id
        strokeInterpolation = com.vibetoon.domain.paint.StrokeCurve.sanitize(p.getInt(com.vibetoon.domain.paint.StrokeCurve.PREF, com.vibetoon.domain.paint.StrokeCurve.DEFAULT))
        speedThickness = com.vibetoon.domain.paint.SpeedThickness.sanitizePref(p.getInt(com.vibetoon.domain.paint.SpeedThickness.PREF, com.vibetoon.domain.paint.SpeedThickness.NEUTRAL))
        pressureOpacity = com.vibetoon.domain.paint.PressureOpacity.sanitize(p.getInt(com.vibetoon.domain.paint.PressureOpacity.PREF, com.vibetoon.domain.paint.PressureOpacity.DEFAULT))
        loadForcedTaper()
        cursorEnabled = p.getBoolean("cursor_enabled", true)
        cursorHoverPreview = p.getBoolean("cursor_hover_preview", false)
        quickSelection = p.getBoolean("quick_selection", false)
        selectLayersOnCanvas = p.getBoolean("select_layers_canvas", true)
        stepFrames = p.getBoolean("step_frames", true)
        quickDeleteDrawing = p.getBoolean("quick_delete_drawing", false)
        selectionMaskVisible = p.getBoolean("selection_mask_visible", true)
        boneColors = p.getBoolean("bone_colors", false)
        hideFramePainting = p.getBoolean(com.vibetoon.domain.ui.SelectionFrameVisibility.PREF, false)
        uiScalePercent = com.vibetoon.domain.ui.UiScale.sanitize(p.getInt(com.vibetoon.domain.ui.UiScale.PREF, com.vibetoon.domain.ui.UiScale.DEFAULT))
        importImagesAsSymbols = p.getBoolean("import_images_as_symbols", false)
        resolutionLimit = p.getBoolean("import_resolution_limit", false)
        autoExtendMedia = p.getBoolean("auto_extend_media", true)
        backgroundWork = p.getBoolean("background_work", true)
        boneChainKeys = p.getBoolean("bone_chain_keys", true)
        importLayerLocks = p.getBoolean("import_layer_locks", false)
        importTextAsPixels = p.getBoolean("import_text_as_pixels", true)
        importIntoDrawing = p.getBoolean("import_into_drawing", false)
        tap2Undo = p.getBoolean("tap2", false)
        tap3Redo = p.getBoolean("tap3", false)
        hotkeys.clear()
        for (a in com.vibetoon.domain.HotkeyAction.values()) p.getInt("hk_" + a.name, -1).takeIf { it >= 0 }?.let { hotkeys[a] = it }
        userCurves = com.vibetoon.domain.anim.UserCurves.decode(p.getString(com.vibetoon.domain.anim.UserCurves.PREF, null))   // спринт 49
    }
}

val LocalAppSettings = compositionLocalOf<AppSettings?> { null }

/** 0.3.0: настоящий размер окна в dp (ширина, высота) - до масштаба интерфейса; для пределов масштаба в настройках. */
val LocalRealScreenDp = compositionLocalOf { 0 to 0 }

private fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t)

/** Цветовая схема M3 из акцентного цвета: светлая (светлые панели, тёмный текст) или тёмная (глубокие серые панели, светлый текст). */
fun schemeFor(accent: Color, dark: Boolean): ColorScheme {
    val white = Color.White
    val black = Color.Black
    return if (!dark) lightColorScheme(
        primary = accent,
        onPrimary = if (accent.luminance() > 0.55f) black else white,
        primaryContainer = mix(accent, white, 0.82f),
        onPrimaryContainer = mix(accent, black, 0.55f),
        secondary = mix(accent, Color(0xFF5F6368), 0.55f),
        onSecondary = white,
        secondaryContainer = mix(accent, white, 0.88f),
        onSecondaryContainer = mix(accent, black, 0.6f),
        tertiary = mix(accent, Color(0xFF6D4C41), 0.4f),
        background = mix(white, accent, 0.025f),
        onBackground = Color(0xFF1B1B1F),
        surface = mix(white, accent, 0.03f),
        onSurface = Color(0xFF1B1B1F),
        surfaceVariant = mix(white, accent, 0.11f),
        onSurfaceVariant = Color(0xFF45464F),
        outline = Color(0xFF767680)
    ) else darkColorScheme(
        primary = mix(accent, white, 0.3f),
        onPrimary = mix(accent, black, 0.75f),
        primaryContainer = mix(accent, black, 0.5f),
        onPrimaryContainer = mix(accent, white, 0.82f),
        secondary = mix(accent, white, 0.55f),
        onSecondary = mix(accent, black, 0.8f),
        secondaryContainer = mix(accent, black, 0.62f),
        onSecondaryContainer = mix(accent, white, 0.85f),
        tertiary = mix(accent, white, 0.5f),
        background = mix(Color(0xFF111113), accent, 0.04f),
        onBackground = Color(0xFFE6E6EA),
        surface = mix(Color(0xFF17171A), accent, 0.04f),
        onSurface = Color(0xFFE6E6EA),
        surfaceVariant = mix(Color(0xFF2A2A2F), accent, 0.08f),
        onSurfaceVariant = Color(0xFFC6C6D0),
        outline = Color(0xFF8E8E98)
    )
}

/** Единый премиальный стиль скруглений: панели и диалоги 16-24 dp. */
val VibeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun isDarkNow(settings: AppSettings): Boolean = when (settings.theme) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}

@Composable
fun VibeTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = isDarkNow(settings)
    MaterialTheme(colorScheme = schemeFor(ACCENTS[settings.accent].color, dark), shapes = VibeShapes, content = content)
}
