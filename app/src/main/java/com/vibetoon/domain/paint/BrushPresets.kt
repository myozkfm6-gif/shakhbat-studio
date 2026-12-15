package com.vibetoon.domain.paint

/** Пресет кисти: название для меню и все настройки (размер, форма, жёсткость, режим, зерно). Цвет не входит - берётся текущий. */
data class BrushPreset(val id: String, val title: String, val params: BrushParams)

/** Базовые кисти и ластики. Размеры - диаметр в пикселях слоя. */
object BrushPresets {
    val brushes: List<BrushPreset> = listOf(
        BrushPreset(
            "pen", "Перо",
            BrushParams(size = 10f, spacing = 0.1f, minSizePercent = 0.25f, hardness = 1f, mode = StrokeMode.CAP_OPACITY, presetId = "pen")
        ),
        BrushPreset(
            "marker", "Маркер",
            BrushParams(size = 40f, spacing = 0.2f, minSizePercent = 0.3f, hardness = 0.85f, mode = StrokeMode.CAP_OPACITY, presetId = "marker")
        ),
        BrushPreset(
            "airbrush", "Аэрограф",
            BrushParams(size = 90f, spacing = 0.1f, minSizePercent = 0.4f, flow = 0.12f, hardness = 0f, mode = StrokeMode.ACCUMULATE, presetId = "airbrush")
        ),
        BrushPreset(
            "pencil", "Карандаш",
            BrushParams(
                size = 12f, spacing = 0.12f, minSizePercent = 0.35f, flow = 0.55f, hardness = 0.7f, mode = StrokeMode.ACCUMULATE,
                grain = GrainKind.PENCIL, grainMode = GrainMode.CANVAS, rotation = DabRotation.TRAJECTORY, grainScale = 1f, grainContrast = 1f, presetId = "pencil"
            )
        ),
        BrushPreset(
            "screentone", "Скринтон мелкий",
            BrushParams(
                size = 80f, spacing = 0.2f, minSizePercent = 1f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
                grain = GrainKind.SCREENTONE, grainMode = GrainMode.CANVAS, grainScale = 1f, grainContrast = 1f, presetId = "screentone"
            )
        ),
        BrushPreset(
            "square", "Квадратный маркер",
            BrushParams(
                size = 24f, spacing = 0.25f, minSizePercent = 0.5f, hardness = 1f, mode = StrokeMode.CAP_OPACITY, shape = BrushShape.SQUARE,
                roundness = 0.4f, rotation = DabRotation.TRAJECTORY, presetId = "square"
            )
        ),
        BrushPreset(
            "ink", "Ручка (Ink)",
            BrushParams(size = 14f, spacing = 0.08f, minSizePercent = 0.05f, hardness = 1f, mode = StrokeMode.CAP_OPACITY, taperPx = 40f, presetId = "ink")
        ),
        BrushPreset(
            "dense", "Плотный маркер",
            BrushParams(size = 60f, spacing = 0.15f, minSizePercent = 1f, flow = 1f, hardness = 1f, mode = StrokeMode.CAP_OPACITY, presetId = "dense")
        ),
        BrushPreset(
            "screentone_coarse", "Скринтон крупный",
            BrushParams(
                size = 80f, spacing = 0.2f, minSizePercent = 1f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
                grain = GrainKind.SCREENTONE_COARSE, grainMode = GrainMode.CANVAS, presetId = "screentone_coarse"
            )
        ),
        BrushPreset(
            "pixel", "Пиксельная",
            BrushParams(size = 4f, spacing = 0.5f, minSizePercent = 1f, hardness = 1f, mode = StrokeMode.CAP_OPACITY, shape = BrushShape.SQUARE, pixelSnap = true, presetId = "pixel")
        ),
        BrushPreset(
            "soft_edge", "Градиентная",
            BrushParams(size = 50f, spacing = 0.1f, minSizePercent = 0.3f, hardness = 0.25f, curve = 1, mode = StrokeMode.CAP_OPACITY, presetId = "soft_edge")
        ),
        // 0.8.20: штриховки - лента между соседними штампами (GrainGl.linked): «═» - цельные линии вдоль штриха, при слабом
        // нажиме лента уже (линии сходятся) и прозрачнее; «║» - ряд прямоугольных карандашных штрихов поперёк пути,
        // которые поворачиваются вместе со штрихом. Шаг 0.06 - куски ленты короткие, изгиб плавный.
        // 0.8.21 (как в Krita): узор - от размера кисти, без фактуры на линиях; «═» - 6 плотных линий, «║» - плотные
        // прямоугольники с мягкими светлыми пятнами; слабый нажим или быстрый штрих - лента уже (speedSize 60)
        BrushPreset(
            "hline", "Штриховка ═",
            BrushParams(
                size = 70f, spacing = HATCH_SPACING, minSizePercent = 0.55f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
                grain = GrainKind.HLINES, grainMode = GrainMode.MOVING, rotation = DabRotation.TRAJECTORY, presetId = "hline",
                ext = BrushExtras(pressureOpacity = 0.5f, speedSize = HATCH_SPEED_SIZE)
            )
        ),
        BrushPreset(
            "vline", "Штриховка ║",
            BrushParams(
                size = 70f, spacing = HATCH_SPACING, minSizePercent = 0.6f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
                grain = GrainKind.VLINES, grainMode = GrainMode.MOVING, rotation = DabRotation.TRAJECTORY, presetId = "vline",
                ext = BrushExtras(pressureOpacity = 0.6f, speedSize = HATCH_SPEED_SIZE)
            )
        )
    )

    /**
     * 0.8.17: 11 новых кистей. Все собраны из параметров движка (тип, зерно, разброс, концы, режим смешивания), поэтому
     * работают в конструкторе кистей, в .vtbrush/QR и в превью как обычные. «Обводка» - свой тип штампа (BrushType.OUTLINE):
     * внутри цвет кисти, снаружи кайма темнее; круг одним штрихом остаётся одним контуром без завитков.
     */
    /** 0.8.19: шаг штампов «Обводки» (0.8.17-0.8.18 - 0.06). */
    /** 0.8.20: капсулы между штампами (GrainGl.linked) - край без волн при любом шаге: 0.3 (0.8.19 - 0.1, 0.8.17 - 0.06). */
    const val OUTLINE_SPACING = 0.3f

    /** 0.8.20: шаг штампов штриховок-лент: кусок ленты около 5 px у кисти 70 px - изгиб без изломов линий. */
    const val HATCH_SPACING = 0.06f

    /** 0.8.21: «Скорость → толщина» штриховок: быстрый штрих - лента до 0.6 ширины (линии тоньше), как в Krita. */
    const val HATCH_SPEED_SIZE = 60

    val added0817: List<BrushPreset> = listOf(
        // 0.8.19: шаг 0.1 вместо 0.06 - на 40 % меньше штампов у быстрого штриха пером; край поля - объединение кругов,
        // волна края от шага s - s^2/(8r): < 0.15 px снаружи и у каймы при любом радиусе (OUTLINE_SPACING, Release0819Test)
        BrushPreset("outline", "Обводка", BrushParams(size = 28f, spacing = OUTLINE_SPACING, minSizePercent = 0.45f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
            presetId = "outline", ext = BrushExtras(type = BrushType.OUTLINE))),
        // 0.8.18: мягкие полупрозрачные наплывы - малый flow копится к середине, мокрая кайма у края, зерно бумаги на холсте
        // 0.8.20: мягкая акварель без резкой каймы: очень мягкий край, малый flow - полупрозрачные плавные наплывы, слабое
        // зерно бумаги; слабый нажим - прозрачнее
        BrushPreset("watercolor", "Акварель", BrushParams(size = 70f, spacing = 0.1f, minSizePercent = 0.55f, flow = 0.24f, opacity = 0.9f, hardness = 0.3f,
            mode = StrokeMode.ACCUMULATE, grain = GrainKind.PAPER, grainMode = GrainMode.CANVAS, grainScale = 1.4f, grainContrast = 0.7f, presetId = "watercolor",
            ext = BrushExtras(type = BrushType.WATERCOLOR, jitterSize = 0.08f, jitterOpacity = 0.15f, pressureOpacity = 0.5f))),
        // 0.8.18: плотный скошенный штрих с волокнами подсохшего маркера вдоль движения, край без дыр.
        // 0.8.19: волокна в координатах штриха (GrainGl.GL_STROKE) - непрерывно изгибаются, без полос-кусков и лесенки;
        // мягкие (низкий контраст, «Объём текстуры» - тон, а не прозрачные полосы), край сглажен
        // 0.8.20: квадратная форма - плоская прямоугольная лента (GrainGl.GL_RIBBON): квадратные концы, край без лесенки,
        // мягкие размытые волокна вдоль штриха; слабый нажим - прозрачнее, как маркер в Krita
        BrushPreset("dry_marker", "Сухой маркер", BrushParams(size = 52f, spacing = 0.08f, minSizePercent = 0.85f, flow = 1f, hardness = 0.85f, mode = StrokeMode.CAP_OPACITY,
            shape = BrushShape.SQUARE, roundness = 0.58f, rotation = DabRotation.TRAJECTORY, grain = GrainKind.STREAKS, grainMode = GrainMode.MOVING,
            grainScale = 1.25f, grainContrast = 0.85f, presetId = "dry_marker",
            ext = BrushExtras(endOpacity = 0.35f, endLengthPx = 70f, grainShade = 0.55f, pressureOpacity = 0.55f))),
        BrushPreset("gpen", "G-перо", BrushParams(size = 12f, spacing = 0.05f, minSizePercent = 0.02f, hardness = 1f, mode = StrokeMode.CAP_OPACITY, taperPx = 24f,
            presetId = "gpen", ext = BrushExtras(startThickness = 0.1f, startLengthPx = 30f, endThickness = 0.05f, endLengthPx = 60f, pressureGamma = 1.3f))),
        // 0.8.18: пастель (мел) - белые крапинки по всему мазку, зерно неподвижно на холсте (без дыр кусками).
        // 0.8.19: слабый нажим - рассыпчато и зернисто, сильный - насыщенно («Нажим → зерно», «Нажим → непрозрачность»)
        // 0.8.21: «Объём» 0.7 - при сильном нажиме мелкое зерно остаётся (насыщеннее, но не плоско), слабый - прозрачнее
        BrushPreset("chalk", "Пастель", BrushParams(size = 34f, spacing = 0.08f, minSizePercent = 0.6f, flow = 0.95f, hardness = 0.7f, mode = StrokeMode.CAP_OPACITY,
            grain = GrainKind.CHALK, grainMode = GrainMode.CANVAS, grainScale = 1f, grainContrast = 1.1f, presetId = "chalk",
            ext = BrushExtras(jitterSize = 0.06f, pressureGrain = 1f, grainShade = 0.7f, pressureOpacity = 0.4f))),
        // 0.8.18: гуашь - плотный укрывистый мазок, волокна щетины и рваный фактурный край (встроенный кончик).
        // 0.8.19: объём - следы щетины по пути штриха как рельеф (впадины темнее), краска остаётся плотной
        BrushPreset("gouache", "Гуашь", BrushParams(size = 46f, spacing = 0.05f, minSizePercent = 0.75f, flow = 1f, opacity = 1f, hardness = 0.9f,
            mode = StrokeMode.CAP_OPACITY, rotation = DabRotation.TRAJECTORY, grain = GrainKind.STREAKS, grainMode = GrainMode.MOVING,
            grainScale = 1.4f, grainContrast = 1.25f, presetId = "gouache",
            ext = BrushExtras(tipId = BuiltinBrushTextures.BRISTLE.id, tipStrength = 1f, grainShade = 0.85f))),
        // 0.8.18: уголь - плотная середина, крошащийся зернистый край, мягкие начало и конец.
        // 0.8.19: не «маркер с текстурой сверху»: лёгкий нажим - рассыпчатое зерно с просветами, которые не
        // закрашиваются повторными штампами; сильный - плотнее и темнее (нажим меняет зерно и непрозрачность)
        // 0.8.20: накопление «поверх» закрашивало просветы зерна повторными штампами - ровный «акриловый» слой. Теперь
        // максимум: просветы зерна остаются просветами при любом числе штампов, рассыпчатость и плотность - от нажима
        // 0.8.21 (как в Krita): зерно «вычитается» из формы штампа - сильный нажим даёт плотную середину, мягкий край
        // рассыпается на «пылинки»; у каждого штриха зерно бумаги сдвинуто - повторный штрих наслаивается, а не «стирает»
        // и не повторяет те же дыры. Зерно мельче (0.45) - крошка, а не пятна
        BrushPreset("charcoal", "Уголь", BrushParams(size = 28f, spacing = 0.06f, minSizePercent = 0.45f, flow = 0.9f, hardness = 0.6f, mode = StrokeMode.CAP_OPACITY,
            grain = GrainKind.PENCIL, grainMode = GrainMode.CANVAS, grainScale = 0.45f, grainContrast = 1.3f, presetId = "charcoal",
            ext = BrushExtras(tipId = BuiltinBrushTextures.CHARCOAL.id, tipStrength = 1f, jitterSize = 0.1f, pressureGrain = 1f, pressureOpacity = 0.55f,
                startThickness = 0.5f, startLengthPx = 30f, endThickness = 0.4f, endOpacity = 0.5f, endLengthPx = 60f))),
        BrushPreset("splatter", "Брызги", BrushParams(size = 60f, spacing = 0.6f, minSizePercent = 0.3f, hardness = 0.9f, mode = StrokeMode.CAP_OPACITY, presetId = "splatter",
            ext = BrushExtras(jitterVertical = 1.5f, jitterSize = 0.8f, jitterSpacing = 0.6f, jitterOpacity = 0.3f))),
        // 0.8.18: чёткие линии без полупрозрачных промежутков - наложение штрихов не темнеет пятнами.
        // 0.8.19: сетка в координатах штриха (GrainGl.GL_HATCH_CROSS) - изгибается и поворачивается вместе со штрихом
        // 0.8.20: лента между штампами - сетка цельная, без наложенных копий; слабый нажим - прозрачнее и тоньше
        BrushPreset("crosshatch", "Перекрёстная штриховка", BrushParams(size = 70f, spacing = HATCH_SPACING, minSizePercent = 1f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
            grain = GrainKind.CROSSHATCH, grainMode = GrainMode.MOVING, rotation = DabRotation.TRAJECTORY, grainContrast = 1.6f, presetId = "crosshatch",
            ext = BrushExtras(pressureOpacity = 0.5f, speedSize = HATCH_SPEED_SIZE))),
        BrushPreset("soft_glow", "Мягкое свечение", BrushParams(size = 90f, spacing = 0.1f, minSizePercent = 0.5f, flow = 0.22f, opacity = 0.85f, hardness = 0f,
            mode = StrokeMode.ACCUMULATE, presetId = "soft_glow", ext = BrushExtras(blend = BrushBlend.ADD))),
        BrushPreset("ribbon", "Лента", BrushParams(size = 32f, spacing = 0.04f, minSizePercent = 0.6f, hardness = 1f, mode = StrokeMode.CAP_OPACITY,
            roundness = 0.15f, presetId = "ribbon", ext = BrushExtras(initialAngleDeg = 45f)))
    )

    /** Три ластика: жёсткий круглый, мягкий, прямоугольный. */
    val erasers: List<BrushPreset> = listOf(
        BrushPreset("e_hard", "Жёсткий ластик", BrushParams(size = 40f, spacing = 0.15f, minSizePercent = 0.5f, hardness = 1f, mode = StrokeMode.ERASE, presetId = "e_hard")),
        BrushPreset("e_soft", "Мягкий ластик", BrushParams(size = 80f, spacing = 0.12f, minSizePercent = 0.5f, hardness = 0.1f, mode = StrokeMode.ERASE, presetId = "e_soft")),
        BrushPreset("e_square", "Квадратный ластик", BrushParams(size = 40f, spacing = 0.2f, minSizePercent = 0.5f, hardness = 1f, mode = StrokeMode.ERASE, shape = BrushShape.SQUARE, presetId = "e_square"))
    )

    /** 0.8.18: новые кисти релиза (в меню - после кистей 0.8.17). */
    val added0818: List<BrushPreset> = listOf(
        // 0.8.18: хайлайтер - плотный верх, мягкий полупрозрачный низ и бока (встроенный кончик)
        BrushPreset("highlighter", "Хайлайтер", BrushParams(size = 42f, spacing = 0.06f, minSizePercent = 0.9f, flow = 1f, opacity = 0.85f, hardness = 1f,
            mode = StrokeMode.CAP_OPACITY, presetId = "highlighter",
            ext = BrushExtras(tipId = BuiltinBrushTextures.HIGHLIGHTER.id, tipStrength = 1f)))
    )

    /** Все встроенные кисти (без ластиков): базовые, 0.8.17 и 0.8.18. */
    fun allBrushes(): List<BrushPreset> = brushes + added0817 + added0818
    fun all(): List<BrushPreset> = brushes + added0817 + added0818 + erasers
    fun byId(id: String): BrushPreset? = all().firstOrNull { it.id == id }

    /**
     * S-образный мазок для превью: точки вдоль кривой с имитацией давления (в начале 0.05, в середине 1.0).
     * 0.3.3: кисть масштабируется целиком (размер, пределы толщины, сужения) - см. [BrushPreviewPlan].
     */
    fun previewDabs(p: BrushParams, w: Int, h: Int): FloatArray = BrushPreviewPlan.dabs(p, w, h)
}
