# VibeToon 0.3.x: заметки к релизу / release notes (0.3.0 – 0.3.9)

Готовые тексты для GitHub Releases (Markdown) и Telegram-канала (простой текст с эмодзи). Скопируйте нужный блок целиком.

---

## 🇷🇺 GitHub Releases (RU)

> ⚠️ **Перед обновлением:** сохраните важные проекты в `.tsproj` («Экспорт проекта») и сделайте копию настроек (Настройки → Backup → «Резервная копия вручную») **вне приложения** (в «Файлы», облако или на компьютер). Свои кисти и текстуры входят в копию настроек.

### 🖌 Рисование и кисти
- **Свои кисти с текстурами** (как в ibisPaint): «Конструктор кистей…» (меню кистей ⋮ и Настройки → Tools), 7 вкладок и 58 параметров (форма, разброс, тип, узор, динамика, смешивание), кончик и узор из PNG, живая песочница.
- **Пакет `.vtbrush`**: экспорт одной кисти или всех, импорт с проверкой; кисти и текстуры — в резервной копии настроек.
- **Своя кисть на холсте рисует так же, как в песочнице**: сужение пером, точки в начале и конце штриха, смещение узора, «Сбросить кисть», сохранённая кисть сразу активна, выбранная кисть и ластик сохраняются между запусками.
- **Мини-превью мазка** своей кисти в списке; адаптивный конструктор (телефон и планшет, портрет и ландшафт); свои крупные ползунки с точной протяжкой и кнопками − / +.
- **Лассо-заливка** — обведите область, и она зальётся цветом.
- **Скорость → толщина** (−100…200): быстрый штрих тоньше или толще.
- **Симметрия**: замок оси, радиальная симметрия 2–12 лучей, поворот оси, «Отзеркалить существующий слой».
- **Liquify отменяется** одним «Отменить», как любой мазок.
- **Окно цвета в портрете** — компактная раскладка без прокрутки вбок.
- **Рисование за прежними границами слоя (0.3.9)**: у повёрнутого, уменьшенного или сдвинутого слоя мазок больше не обрывается о «невидимую стену» — слой сам расширяется до краёв холста, один шаг «Отменить».

### ✂️ Выделение (0.3.9)
- **Гладкий край лассо и овала**: без лесенки, мягкие «Очистить», вырезание и лассо-заливка; векторный бегущий контур.
- **Живой перенос**: выделенный кусок едет за пальцем (Прямоугольник, Овал, Лассо, Палочка, два пальца, рамка «Трансформ»), без «телепорта» после отпускания; чёткая рамка выделения видна всегда, в том числе после переноса.
- **Ручки рамки слоя**: масштаб за углы, растяжение за стороны, поворот со снапом 15°, подписи «120 %» / «35°».

### 📤 Экспорт и проект (0.3.9)
- **Без серого фона**: MP4 прозрачного проекта — белый, чёрный или хромакей; PNG, GIF, MOV, PNG-последовательность — переключатель «Прозрачный фон».
- **Фон проекта меняется в настройках** (Настройки → «О проекте»), с «Отменить».
- **Большие проекты (100+ слоёв)**: на время экспорта все слои остаются в памяти GPU — ни один слой не пропадает из файла.

### 🎞 Таймлайн и покадровая анимация
- **Миниатюры рисунков на таймлайне** (как в Aseprite), красная рамка выбранного рисунка, высокая дорожка покадрового слоя (84 dp).
- **Ручки длины рисунка** на краях, перенос рисунка пальцем.
- **Буфер рисунков**: «Копировать рисунки», «Вырезать рисунки», «Вставить рисунки» (в том числе блоком со сдвигом следующих).
- **Быстрая протяжка плейхеда без белого холста** (предзагрузка рисунков), кнопка звука 🔈 / 🔇 у дорожек аудио и видео, звезда FX у ключей эффектов, новый значок кальки.

### 📈 Ключи, графики и твиннинг
- **Окно графика как в Alight Motion**: вкладки «Безье», «Пресеты», «Физика», «Цикл»; быстрые формы; точный захват узлов и усиков (красный In, синий Out); значения ниже 0 % и выше 100 % (перелёт и замах).
- **Физика между двумя ключами** без дублирования ключей: «Отскок», «Упругость», «Пружина», «Колебания»; «Превратить в узлы» для ручной правки.
- **Меню ⋮**: «Копировать», «Вставить», «Сохранить…», «Сбросить»; **«Мои кривые»** во всех проектах.
- **Окно графика без тряски**: сетка с шагом 25 %, плавное расширение, строка перелёта всегда на месте.
- **Зацикленные кривые** (вкладка «Цикл»): «Повтор», «Туда-обратно», «Со смещением», 2…16 циклов на отрезке до следующего ключа; голубое кольцо на таймлайне; сохраняется, копируется, отменяется.
- **Калька (Onion Skin) для анимации по ключам**: призраки «через N кадров» или «на соседних ключах», в том числе для персонажей с костями; касание призрака выбирает слой; без потери FPS.

### 🎓 Уроки (RU/EN)
- Новые уроки **«Рисование»** и **«Своя кисть»**, обновлённые «Ключи и графики» и «Покадровая анимация»; аудит всех уроков.
- **Урок знает, где кнопка**: подсветка, подсказка «правее / ниже, за краем панели», пульсирующие стрелки к скрытым кнопкам, конкретный путь, если панель закрыта.
- **Урок по окну графика (0.3.8)**: окно, узлы и усики, перелёт и замах, физика, пресеты, цикл, режимы и число циклов — с подсветкой внутри окна; урок сам открывает окно и нужную вкладку.

### ⚙️ Интерфейс и производительность
- **Масштаб интерфейса** (Настройки → Display), «Скрывать рамку выделения при рисовании», «Стрелки к скрытым кнопкам в уроках».
- **Автоподгонка импорта** PNG/JPEG/MP4 в холст, превью пропорций нового проекта.
- **Оптимизация**: кэш эффектов в Play, разбор кривых один раз на ключ, лёгкие призраки кальки, исправления памяти и кэшей.

### ✅ Качество
- Более 1900 автотестов поведения (Kotlin + нативные C++), сборка и тесты в CI на каждый коммит.

---

## 🇬🇧 GitHub Releases (EN)

> ⚠️ **Before updating:** save important projects as `.tsproj` ("Export project") and make a settings copy (Settings → Backup → "Manual Backup") **outside the app** (Files, cloud or a computer). Custom brushes and textures are included in the settings copy.

### 🖌 Drawing and brushes
- **Custom textured brushes** (like ibisPaint): "Brush studio…" (brush menu ⋮ and Settings → Tools), 7 tabs and 58 parameters (shape, scatter, type, pattern, dynamics, blending), PNG tip and pattern, live sandbox.
- **`.vtbrush` packages**: export one brush or all, safe import; brushes and textures are part of the settings backup.
- **A custom brush paints on the canvas exactly like in the sandbox**: pen tapering, dots at stroke start and end, pattern offset, "Reset brush", a saved brush becomes active at once, the chosen brush and eraser persist across launches.
- **Mini stroke previews** in the brush list; adaptive Brush Studio (phone and tablet, portrait and landscape); its own large sliders with fine drag and − / + buttons.
- **Lasso fill**: circle an area and it fills with colour.
- **Speed → thickness** (−100…200): fast strokes get thinner or thicker.
- **Symmetry**: axis lock, radial symmetry with 2–12 rays, axis rotation, "Mirror existing layer".
- **Liquify can be undone** with one "Undo", like any stroke.
- **Colour picker in portrait**: compact layout, no sideways scrolling.
- **Painting past the old layer bounds (0.3.9)**: on a rotated, shrunk or moved layer the stroke no longer stops at an "invisible wall" — the layer grows to the canvas edges by itself, one "Undo" step.

### ✂️ Selection (0.3.9)
- **Smooth lasso and oval edges**: no staircase; soft "Clear", cut and lasso fill; vector marching-ants outline.
- **Live move**: the selected piece follows your finger (Rectangle, Oval, Lasso, Wand, two fingers, the "Transform" box), no "teleport" after release; a clear selection frame is always visible, including after the move.
- **Layer frame handles**: scale by corners, stretch by sides, rotate with 15° snapping, "120 %" / "35°" labels.

### 📤 Export and project (0.3.9)
- **No grey background**: MP4 of a transparent project gets white, black or chroma green; PNG, GIF, MOV and PNG sequence have a "Transparent background" switch.
- **Project background can be changed in Settings** (Settings → "About project"), undoable.
- **Big projects (100+ layers)**: every layer stays in GPU memory during export — no layer goes missing from the file.

### 🎞 Timeline and frame-by-frame
- **Drawing thumbnails on the timeline** (like Aseprite), red frame around the selected drawing, tall frame-by-frame track (84 dp).
- **Length handles** on drawing edges, move a drawing with your finger.
- **Drawing clipboard**: "Copy drawings", "Cut drawings", "Paste drawings" (as a block, shifting the following ones).
- **Fast scrubbing without a white canvas** (drawing preload), 🔈 / 🔇 sound button on audio and video tracks, FX star on effect keys, new onion-skin icon.

### 📈 Keys, graphs and tweening
- **Alight Motion-style graph window**: "Bezier", "Presets", "Physics" and "Loop" tabs; quick shapes; precise node and handle grabbing (red In, blue Out); values below 0 % and above 100 % (overshoot and anticipation).
- **Physics between two keys** without duplicating keys: "Bounce", "Elastic", "Spring", "Oscillation"; "Convert to nodes" for manual editing.
- **⋮ menu**: "Copy", "Paste", "Save…", "Reset"; **"My curves"** across all projects.
- **Jitter-free graph window**: 25 % grid steps, smooth widening, the overshoot line always stays in place.
- **Looped curves** ("Loop" tab): "Repeat", "Ping-pong", "Offset", 2…16 cycles over the span to the next key; cyan ring on the timeline; saved, copied and undoable.
- **Onion skin for keyframe animation**: ghosts "every N frames" or "on neighbouring keys", including rigged characters with bones; tapping a ghost selects the layer; no FPS loss.

### 🎓 Tutorials (RU/EN)
- New **"Drawing"** and **"Custom brush"** lessons; updated "Keys and graphs" and "Frame-by-frame animation"; all lessons audited.
- **Lessons know where a button is**: highlight, "to the right / below, past the panel edge" hints, pulsing arrows to hidden buttons, a concrete route when a panel is closed.
- **Graph window lesson (0.3.8)**: the window, nodes and handles, overshoot and anticipation, physics, presets, loop, loop modes and cycle count — highlighted inside the window; the lesson opens the window and the right tab by itself.

### ⚙️ Interface and performance
- **UI scale** (Settings → Display), "Hide selection frame while drawing", "Arrows to hidden buttons in lessons".
- **Auto-fit import** of PNG/JPEG/MP4 into the canvas, aspect preview for new projects.
- **Optimisation**: effect cache during Play, curves parsed once per key, lightweight onion ghosts, memory and cache fixes.

### ✅ Quality
- 1900+ behaviour autotests (Kotlin + native C++), build and tests in CI on every commit.

---

## 📣 Telegram (RU)

🎉 VibeToon 0.3 — большое обновление!

⚠️ Перед обновлением сохраните проекты в .tsproj и сделайте резервную копию настроек (Настройки → Backup) ВНЕ приложения.

🖌 Рисование
• Свои кисти с текстурами: конструктор, 58 параметров, живая песочница, пакеты .vtbrush
• Своя кисть на холсте — как в песочнице; превью мазков
• Лассо-заливка, скорость → толщина
• Симметрия: замок, 2–12 лучей, отзеркаливание слоя
• Liquify отменяется
• Мазок больше не обрывается о прежнюю рамку повёрнутого слоя

✂️ Выделение
• Гладкий край лассо и овала
• Кусок едет за пальцем при переносе, рамка выделения видна всегда
• Ручки рамки слоя: масштаб, растяжение, поворот

📤 Экспорт
• MP4 без серого фона: белый, чёрный, хромакей; прозрачные PNG / GIF / MOV
• Фон проекта меняется в настройках
• Большие проекты на 100+ слоёв экспортируются целиком

🎞 Таймлайн
• Миниатюры рисунков, ручки длины, перенос пальцем
• Копировать / вырезать / вставить рисунки
• Быстрая протяжка без белого холста, кнопка звука у дорожек

📈 Графики и твиннинг
• Окно графика как в Alight Motion: Безье, пресеты, физика, перелёт и замах
• Отскок, упругость, пружина, колебания — без лишних ключей
• Зацикленные кривые: повтор, туда-обратно, со смещением
• «Мои кривые» во всех проектах; окно без тряски
• Калька для анимации по ключам, в том числе с костями

🎓 Уроки
• Новые: «Рисование», «Своя кисть», урок по окну графика и циклам
• Подсветка кнопок, стрелки к скрытым кнопкам, подсказки «где кнопка»

⚙️ Масштаб интерфейса, автоподгонка импорта, оптимизация FPS и памяти

📥 APK — в релизе на GitHub (ссылка ниже)

---

## 📣 Telegram (EN)

🎉 VibeToon 0.3 is a big update!

⚠️ Before updating, save your projects as .tsproj and back up your settings (Settings → Backup) OUTSIDE the app.

🖌 Drawing
• Custom textured brushes: Brush Studio, 58 parameters, live sandbox, .vtbrush packages
• A custom brush paints on the canvas just like in the sandbox; stroke previews
• Lasso fill, speed → thickness
• Symmetry: lock, 2–12 rays, mirror an existing layer
• Liquify is undoable
• Strokes no longer stop at the old frame of a rotated layer

✂️ Selection
• Smooth lasso and oval edges
• The piece follows your finger when moving, the selection frame is always visible
• Layer frame handles: scale, stretch, rotate

📤 Export
• MP4 without a grey background: white, black, chroma green; transparent PNG / GIF / MOV
• Project background can be changed in Settings
• Big projects with 100+ layers export completely

🎞 Timeline
• Drawing thumbnails, length handles, move with your finger
• Copy / cut / paste drawings
• Fast scrubbing without a white canvas, sound button on tracks

📈 Graphs and tweening
• Alight Motion-style graph window: Bezier, presets, physics, overshoot and anticipation
• Bounce, elastic, spring, oscillation — no extra keys
• Looped curves: repeat, ping-pong, offset
• "My curves" across projects; jitter-free window
• Onion skin for keyframe animation, including bones

🎓 Tutorials
• New: "Drawing", "Custom brush", a graph window and loops lesson
• Button highlights, arrows to hidden buttons, "where is the button" hints

⚙️ UI scale, auto-fit import, FPS and memory optimisation

📥 APK — in the GitHub release (link below)
