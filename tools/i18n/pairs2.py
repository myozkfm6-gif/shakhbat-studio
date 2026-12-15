# Сообщения, подсказки и туториалы. Шаблоны: {} - подставляемое значение (число или имя), порядок в EN тот же.
PAIRS2 = """
Линейка|Ruler
Обычная линейка|Straight ruler
Циркуль|Compass
Линейка и циркуль работают только на растровом слое|Ruler and compass work only on raster layers
По альфе рисунка|Existing alpha
Направляющие и градиент работают только на растровом слое|Guides and gradient work only on raster layers
Градиент недоступен для деформированного слоя или текстуры больше 4 Мп|Gradient is unavailable on deformed layers or textures over 4 MP
Не удалось применить градиент|Could not apply gradient
Вставка на другой слой доступна только для трансформации; деформации и эффекты не изменены|Cross-layer paste supports transforms only; deformers and effects were not changed
Ключи не вставлены: несовместимая дорожка|Keys not pasted: incompatible track
Ключи не вставлены: занятый кадр или выход за границы|Keys not pasted: occupied frame or outside project
Ключи не вставлены: слой удалён|Keys not pasted: layer was deleted
Быстрый выбор слоя касанием|Quick layer selection by tap
Отразить X|Flip X
Отразить Y|Flip Y
Частично: прямые, овалы, прямоугольники и треугольники после удержания; без предпросмотра|Partial: lines, ovals, rectangles and triangles after holding; no preview
Касание выбирает слой под пальцем сразу, минуя группы; выделение пикселей не меняется|Tap selects the layer directly, bypassing groups; pixel selection is unchanged
Повернуть −90°|Rotate −90°
Повернуть +90°|Rotate +90°
Операция не выполнена: граница слоя, предел 2048 или недостаточно памяти; пиксели не изменены|Operation cancelled: layer boundary, 2048 limit or insufficient memory; pixels unchanged
Размер ½|Scale ½
Размер ×2|Scale ×2
Жест выделения отменён: недопустимый масштаб|Selection gesture cancelled: unsupported scale
Два пальца: поворот и масштаб выделения|Two fingers: rotate and scale the selection
{} КБ. Сохранено в папку проекта; копию в галерею создать не удалось.|{} KB. Saved in the project folder; the gallery copy could not be created.
{}×{}, {} кадров|{}×{}, {} frames
Копия .tsproj: {}|Backup .tsproj: {}
  Маркеры  кадр {}|  Markers  frame {}
 Ключ| Key
Пин {}/{}|Pin {}/{}
Не удалось подготовить холст|Could not prepare the canvas
Слой изменился: восстановление отменено|Layer changed: restore cancelled
Не удалось восстановить текстуру; история не изменена|Could not restore texture; history is unchanged
Холст {}×{}: слои масштабированы. Отмена через Undo недоступна|Canvas {}×{}: layers scaled. Undo is unavailable
Обрезка недоступна в проекте с PSD: используйте Resize|Crop is unavailable in PSD projects: use Resize
Рамка выходит за холст или меньше {} px|Bounds are outside the canvas or smaller than {} px
Холст обрезан до {}×{}. Отмена через Undo недоступна|Canvas cropped to {}×{}. Undo is unavailable
Transform Layer «Transform {}»: привяжите к нему слои через «Родитель», двигайте и вращайте его в Свойствах|Transform Layer “Transform {}”: link layers via Parent, then move and rotate it in Properties
Ожидался объект|Expected an object
Проект создан в более новой версии приложения (v{})|Project was created by a newer app version (v{})
Нет id проекта|Project ID is missing
Проект не найден|Project not found
Области деформации требуют формат версии 2|Deformation bounds require format version 2
Некорректные области групп|Invalid group bounds
Некорректный id группы|Invalid group ID
Некорректная область группы|Invalid group bounds
Некорректная координата области|Invalid bounds coordinate
Размер сетки Warp требует формат версии 3|Warp grid dimensions require format version 3
Некорректные размеры сетки Warp|Invalid Warp grid dimensions
Некорректный id Warp|Invalid Warp ID
Некорректный размер Warp|Invalid Warp grid size
Плотный Warp требует формат версии 4|Dense Warp requires format version 4
Некорректная сетка Warp|Invalid Warp grid
Нет точек Warp|Warp points are missing
Некорректное число точек Warp|Invalid number of Warp points
Некорректная точка Warp|Invalid Warp point
Повреждённый файл проекта: {}|Damaged project file: {}
Лишние данные в позиции {}|Extra data at position {}
{} (позиция {})|{} (position {})
Неожиданный конец|Unexpected end
Слишком глубокая вложенность|Nesting is too deep
Повреждённый файл проекта: Неверные данные|Damaged project file: Invalid data
Неожиданный символ '{}'|Unexpected character '{}'
Ожидалось {}|Expected {}
Неверное число|Invalid number
Строка не закрыта|Unterminated string
Обрыв экранирования|Incomplete escape
Массив не закрыт|Unterminated array
Ожидалась запятая или ]|Expected a comma or ]
Ожидался ключ|Expected a key
Ожидалось ':'|Expected ':'
Объект не закрыт|Unterminated object
Ожидалась запятая или }|Expected a comma or }
Нет активного GL-контекста|No active GL context
Отменено|Cancelled
Кодек не выдал ни одного кадра|The codec produced no frames
Нет EGL-конфига для кодека|No EGL configuration for the codec
Кодек завис при завершении|The codec stalled while finishing
Рендерер не готов|Renderer is not ready
Не удалось создать изображение|Could not create image
Не удалось записать GIF|Could not write GIF
Не удалось записать ZIP|Could not write ZIP
Не удалось записать PSD|Could not write PSD
Не удалось записать аудио|Could not write audio
Не удалось записать видео|Could not write video
В проекте нет аудио или оно ещё декодируется: подождите пару секунд и повторите|The project has no audio or it is still decoding: wait a few seconds and try again
Края клипа тянутся пальцем на таймлайне, выбранный клип можно перетащить за середину. Скорость и реверс уже работают для звука; для видео они заработают вместе с воспроизведением видео. Скорость и Цикл меняют и время ключей анимации слоя.|Drag clip edges on the timeline, or drag the middle to move the selected clip. Speed and reverse work for audio; video support is in development. Speed and Loop also change the layer animation key timing.
{} КБ. Сохранено в папку проекта.|{} KB. Saved in the project folder.
{} КБ|{} KB
{} МБ|{} MB
{} ГБ|{} GB
Цвет и толщина кисти|Brush color and width
Сначала коснитесь узла выбранного незаблокированного слоя|First tap a node on the selected unlocked layer
Цвет и толщина контура обновлены|Path color and width updated
Подготовить область|Prepare bounds
Включить для группы|Enable for group
Кадр не обновлён: ошибка построения сцены|Frame not updated: scene build error
Экспорт остановлен: ошибка построения кадра {}|Export stopped: frame {} could not be built
Раздел X|X divisions
Плотный Warp: статический, FX выкл|Dense Warp: static, FX off
Плотный Warp: только обычный слой и FX выкл|Dense Warp requires a regular layer and FX off
Плотный Warp недоступен при ключах точек|Dense Warp is unavailable when control points have keys
Плотный Warp несовместим с содержимым слоя|Dense Warp is incompatible with this layer
Раздел Y|Y divisions
Более 3 делений: в разработке|More than 3 divisions: in development
Изменение сетки недоступно: есть временные правки точек|Grid change is unavailable: points have temporary edits
Сетка не изменена: форма или ключи несовместимы|Grid unchanged: shape or keys are incompatible
Экспорт остановлен: неподдерживаемая групповая деформация или область|Export stopped: unsupported group deformation or bounds
Не удалось сохранить видео|Could not save video
Сначала подготовьте область группы|Prepare group bounds first
Сначала сбросьте деформации группы|Reset the group deformers first
Групповая деформация недоступна для этого содержимого или области|Group deformation is unavailable for this content or bounds
Групповая деформация пропущена: неподдерживаемое содержимое или область|Group deformation skipped: unsupported content or bounds
Удалить область|Remove bounds
Область группы удалена|Group bounds removed
Область группы уже сохранена; деформация в разработке|Group bounds are already saved; deformation is in development
Нет видимых непустых слоёв для области группы|No visible nonempty layers to define group bounds
Область группы сохранена; деформация в разработке|Group bounds saved; deformation is in development
Учебный проект|Tutorial project
Кадр на плейхеде, полное разрешение холста. Копия сохраняется и в галерею (Pictures/VibeToon).|The frame under the playhead at full canvas resolution. A copy is also saved to the gallery (Pictures/VibeToon).
GIF {}×{}, {} кадров|GIF {}×{}, {} frames
Видео {}×{}, {} кадров, без звука|Video {}×{}, {} frames, no audio
Кадр {} из {}|Frame {} of {}
{} КБ. Сохранено в папку проекта|{} KB. Saved to the project folder
{} КБ. Сохранено в папку проекта и в галерею.|{} KB. Saved to the project folder and the gallery.
Нажмите «＋ Добавить», чтобы импортировать PSD, изображение, видео или аудио|Tap “＋ Add” to import a PSD, image, video or audio
Загрузка слоёв: {}/{}|Loading layers: {}/{}
{}: текстур {} ({} МБ). Выделено: {}|{}: {} textures ({} MB). Selected: {}
Ошибка: {}|Error: {}
Не удалось открыть проект|Could not open the project
Не удалось добавить файл|Could not add the file
Добавлено: {}|Added: {}
Камера уже есть: выберите её в списке слоёв|The camera already exists: select it in the layer list
Камера|Camera
Камера: X/Y - смещение кадра, Scale - приближение, Rotation - поворот; ключи на таймлайне. Сцена в кадре едет в обратную сторону - так работает камера|Camera: X/Y - frame offset, Scale - zoom, Rotation - roll; keys on the timeline. The scene in the frame moves the opposite way - that is how a camera works
Добавлен текст|Text added
Не удалось добавить текст|Could not add text
Не удалось передать изображение в графику|Could not send the image to the renderer
Не удалось передать текст в графику|Could not send the text to the renderer
Пипетка: коснитесь холста, чтобы взять цвет|Color Picker: tap the canvas to pick a color
Цвет взят|Color picked
Текст не отрисовался: {}|The text was not drawn: {}
Шрифт добавлен: {}|Font added: {}
Не удалось добавить шрифт|Could not add the font
На этом кадре нет ключа у выделенного объекта|The selected object has no key on this frame
Маркеров в этом направлении нет|No markers in this direction
Разрезать пока можно картинки, видео, текст и аудио (слои PSD - позже)|Only images, video, text and audio can be split for now (PSD layers later)
Поставьте плейхед внутри клипа выбранного слоя|Place the playhead inside the selected layer's clip
Клип разрезан на кадре {}|Clip split at frame {}
Дублировать можно картинки, видео, текст и рисунки|Only images, video, text and drawings can be duplicated
Слой продублирован|Layer duplicated
Слой заблокирован: снимите замок в списке слоёв|The layer is locked: unlock it in the layer list
Копируются только обычные слои, не группы|Only regular layers can be copied, not groups
Слой «{}» скопирован|Layer “{}” copied
Сначала скопируйте слой|Copy a layer first
Скопированный слой уже удалён|The copied layer has been deleted
Слой ещё не загружен, повторите|The layer is not loaded yet, try again
Слой вставлен|Layer pasted
Очистить можно слой-картинку или слой PSD|Only an image or PSD layer can be cleared
Слой очищен|Layer cleared
Не удалось нарисовать символ «{}»: откройте и закройте его (кнопка «На главную сцену»)|Could not draw symbol “{}”: open and close it (the “Back to main scene” button)
Создавайте символ на главной сцене: выйдите из редактирования символа|Create symbols on the main scene: leave symbol editing first
Выберите слои для символа|Select layers for the symbol
Определение символа нельзя класть в символ: берите его экземпляр|A symbol definition cannot be put in a symbol: use its instance
Слишком глубокая вложенность символов (максимум {})|Symbols are nested too deeply (maximum {})
Символ {}|Symbol {}
Символ «Символ {}»: слои стали кадрами ({}), маркеры по именам слоёв. Двойной тап открывает его|Symbol “Symbol {}”: layers became frames ({}), markers by layer names. Double-tap opens it
Символ «Символ {}» создан: двойной тап по нему открывает редактирование|Symbol “Symbol {}” created: double-tap it to edit
Это не символ: сначала выберите «Создать символ»|This is not a symbol: choose “Create symbol” first
Редактирование «{}»: правки видны во всех экземплярах|Editing “{}”: changes show in all instances
Маркер «{}»: кадр {}|Marker “{}”: frame {}
«{}» с кадра {}|“{}” from frame {}
Ключ времени удалён|Time key removed
Ключи времени очищены: символ снова идёт по кругу|Time keys cleared: the symbol loops again
У символа нет маркеров: откройте его двойным тапом и поставьте маркеры кнопкой «Маркеры»|The symbol has no markers: double-tap to open it and add markers with the “Markers” button
Ключ времени (Hold) на кадре {}|Time key (Hold) at frame {}
Калька включена: предыдущий рисунок красный, следующий зелёный (нужен покадровый слой)|Onion skin on: previous drawing is red, next is green (needs a frame-by-frame layer)
Калька выключена|Onion skin off
Выберите слой-картинку (кнопка «Новый слой») - на нём ведётся покадровая анимация|Select an image layer (the “New layer” button): frame-by-frame animation lives on it
Нет свободного кадра до конца проекта|No free frame before the end of the project
Пустой кадр добавлен: {}|Empty frame added: {}
Не удалось скопировать рисунок|Could not copy the drawing
Кадр продублирован: {}|Frame duplicated: {}
Последний рисунок удалить нельзя: у слоя должен остаться хотя бы один|The last drawing cannot be deleted: a layer needs at least one
Кадр удалён, держится предыдущий|Frame deleted, the previous one is held
Для слияния нужно минимум два обычных слоя|Merging needs at least two regular layers
Не удалось собрать слой, повторите|Could not build the layer, try again
Слияние ({})|Merge ({})
Слито слоёв: {}|Layers merged: {}
Отметьте слои для группы|Select layers for the group
Слои PSD и картинки/текст нельзя смешивать в одной группе: соберите их по отдельности|PSD layers and images/text cannot be mixed in one group: group them separately
Нельзя: группа внутри выбранного слоя|Not allowed: the group would be inside the selected layer
Группа {}|Group {}
Группа создана: слоёв {}|Group created: {} layers
Под слоем нет обычного слоя, с которым можно слить|There is no regular layer below to merge with
Слой уже растровый|The layer is already raster
Слой растрирован|Layer rasterized
Не удалось снять кадр|Could not capture the frame
Не удалось снять кадр {}|Could not capture frame {}
FX вкл: правки точек пишутся в ключевые кадры|FX on: point edits go to keys
FX выкл (Bind Pose): правки меняют базовую форму|FX off (Bind Pose): edits change the base shape
Warp слоя сброшен|Layer warp reset
Перспектива слоя сброшена|Layer perspective reset
Не удалось открыть картинку|Could not open the image
Слой готовится, повторите мазок|The layer is getting ready, repeat the stroke
Liquify: выберите один слой (картинка или слой PSD)|Liquify: select one layer (image or PSD layer)
Кисть: рисуйте на слое-картинке (или создайте «Новый слой»)|Brush: draw on an image layer (or create a “New layer”)
Ластик: стирает пиксели слоя-картинки|Eraser: erases pixels of an image layer
На векторном слое ластика нет: «Убрать последнюю» удаляет примитив|There is no eraser on a vector layer: “Remove last” deletes a primitive
Рисовать можно на слое-картинке: выберите его или создайте «Новый слой»|You can draw on an image layer: select one or create a “New layer”
Память Undo для рисунка заполнена: старые штрихи больше не отменяются|Drawing undo memory is full: old strokes can no longer be undone
Этот штрих уже нельзя отменить: память Undo освобождена|This stroke can no longer be undone: undo memory was freed
Рисунок этого штриха удалён: откатывать нечего|The drawing of this stroke was deleted: nothing to undo
Не удалось создать слой в графике|Could not create the layer in the renderer
Рисунок {}|Drawing {}
Новый слой «{}»: рисуйте кистью|New layer “{}”: draw with the brush
Не удалось создать слой|Could not create the layer
Векторный слой «{}»: рисуйте кистью (путь, линия, прямоугольник, эллипс) или добавляйте «Фигуры»|Vector layer “{}”: draw with the brush (path, line, rectangle, ellipse) or add “Shapes”
Анимационный слой «{}»: рисуйте, «Добавить пустой кадр» ставит следующий рисунок|Animation layer “{}”: draw, “Add empty frame” creates the next drawing
Фон «{}» залит цветом фона проекта и заблокирован (замок снимается в списке слоёв)|Background “{}” is filled with the project color and locked (unlock it in the layer list)
Новый слой «{}»|New layer “{}”
Пустая группа «Группа {}»: перетащите в неё слои ручкой ≡|Empty group “Group {}”: drag layers into it with the ≡ handle
Фигура «{}» добавлена в векторный слой|Shape “{}” added to the vector layer
Цикл включён: после конца проигрывание идёт с начала|Loop on: playback restarts after the end
Цикл выключен: проигрывание остановится на последнем кадре|Loop off: playback stops on the last frame
Магнит включён: плейхед прилипает к ключам, маркерам и краям клипов|Magnet on: the playhead snaps to keys, markers and clip edges
Магнит выключен|Magnet off
Не удалось создать фигуру в графике|Could not create the shape in the renderer
Фигура: {}|Shape: {}
Фигура «{}» добавлена|Shape “{}” added
Не удалось добавить фигуру|Could not add the shape
Сетка создана по контуру: тапните ещё раз, чтобы поставить пин|Mesh created from the outline: tap again to add a pin
Не больше {} пинов|No more than {} pins
Пин {}: тяните его, рисунок следует за точкой|Pin {}: drag it, the drawing follows the point
Выберите пин (тап по зелёной точке)|Select a pin (tap a green dot)
Выберите пин|Select a pin
Пины возвращены в исходное положение|Pins returned to their original position
Включите FX (кнопка со звёздами): ключи пинов пишутся в режиме анимации|Turn on FX (the sparkle button): pin keys are written in animation mode
Ключ пина на кадре {}|Pin key at frame {}
Выберите один слой, чтобы добавить эффект|Select one layer to add an effect
Выберите один слой|Select one layer
На слое не больше {} эффектов|No more than {} effects per layer
Пипетка: коснитесь холста, чтобы взять цвет для эффекта|Color Picker: tap the canvas to pick a color for the effect
Сначала создайте сетку («Сгенерировать»)|Create a mesh first (“Generate”)
Привязка к костям снята|Bone binding removed
Нет костей: создайте скелет|No bones: create a skeleton
Сетка привязана к костям ({}): вершины двигаются по весам|Mesh bound to bones ({}): vertices move by weights
Сетка: выберите слой, затем «Сгенерировать» или «+Сетка» (тап добавляет вершину)|Mesh: select a layer, then “Generate” or “+Mesh” (tap adds a vertex)
Сетка: {} вершин|Mesh: {} vertices
Сетка слоя удалена|Layer mesh deleted
Нельзя удалить последний треугольник: используйте «Удалить» сетку|The last triangle cannot be deleted: use “Delete” mesh
Точка удалена, сетка перестроена ({} вершин)|Point deleted, mesh rebuilt ({} vertices)
Слой полностью прозрачен|The layer is fully transparent
Сетка по контуру: {} вершин|Outline mesh: {} vertices
Слой ещё не загружен|The layer is not loaded yet
Режим костей: «＋ Кость» и протяжка пальцем рисуют кость|Bone mode: “＋ Bone” and a finger drag draw a bone
Режим объектов|Object mode
Кости создаются в режиме Bind Pose|Bones are created in Bind Pose mode
Bind Pose: скелет настраивается, картинка не деформируется|Bind Pose: the skeleton is set up, the image is not deformed
Animation: кость двигает привязанные слои|Animation: a bone moves its bound layers
Сначала выберите кость (инструмент «Кости»)|Select a bone first (“Bones” tool)
У кости нет родителя|The bone has no parent
{}: теперь корневая кость|{}: now a root bone
Лассо: слоёв внутри контура нет|Lasso: no layers inside the outline
Обведено слоёв: {}. Выберите кость (инструмент «Выбрать») и нажмите «Привязать»|Layers lassoed: {}. Select a bone (“Select” tool) and tap “Bind”
Сначала выберите кость (инструмент «Выбрать»)|Select a bone first (“Select” tool)
Сначала обведите слои лассо|Lasso some layers first
Привязка работает в режиме Bind Pose|Binding works in Bind Pose mode
Привязано слоёв: {} к «{}» (вручную)|Layers bound: {} to “{}” (manual)
Кость {}|Bone {}
Кость создана, родитель: {}|Bone created, parent: {}
Корневая кость создана|Root bone created
Костей удалено: {}|Bones deleted: {}
Автопривязка работает в режиме Bind Pose|Auto bind works in Bind Pose mode
Сначала создайте кости|Create bones first
Нет свободных слоёв, которые пересекают кости|No free layers intersect the bones
Автопривязка: слоёв привязано {}|Auto bind: layers bound {}
Символ|Symbol
Пиксели|Pixels
Нельзя: родитель сам привязан к этому слою|Not allowed: the parent is itself bound to this layer
Привязка снята|Binding removed
Привязано к: {}|Bound to: {}
Выделите два слоя или больше (кнопка мультивыбора)|Select two or more layers (the multi-select button)
Лесенка: {} клипов встык, конец каждого = началу следующего|Stagger: {} clips back to back, each end = next start
Лесенка: {} клипов встык; {} не поместились в проект и упёрлись в его конец (увеличьте длительность)|Stagger: {} clips back to back; {} did not fit and hit the end of the project (increase the duration)
Нельзя: группа не может войти сама в себя|Not allowed: a group cannot go into itself
Картинки, видео и текст пока нельзя класть в группы PSD|Images, video and text cannot be put into PSD groups yet
Слой вынесен из группы|Layer moved out of the group
Слой перенесён в «{}»|Layer moved into “{}”
Порядок слоёв изменён|Layer order changed
Ключей удалено: {}|Keys deleted: {}
В выделении нет ключей|No keys in the selection
Скопировано ключей: {}|Keys copied: {}
Вставлено ключей: {}|Keys pasted: {}
Удалено: {}|Deleted: {}
Маркеры кадров (кадр {})|Frame markers (frame {})
Символ: {}|Symbol: {}
У символа нет маркеров. Двойной тап по символу открывает его: кнопка «Маркеры» ставит имя на кадр.|The symbol has no markers. Double-tap the symbol to open it: the “Markers” button names a frame.
Ключей: {}. Ключ времени всегда Hold: символ мгновенно переключается на кадр маркера и держит его до следующего ключа.|Keys: {}. A time key is always Hold: the symbol instantly jumps to the marker frame and holds it until the next key.
Эффектов нет. Нажмите «+ Добавить эффект»: Хромакей, Размытие, Цветокоррекция, Пикселизация, Свечение, Тень и другие. Цепочка применяется сверху вниз.|No effects. Tap “+ Add effect”: Chroma key, Blur, Color correction, Pixelate, Glow, Shadow and more. The chain applies top to bottom.
«{}» появится на одном из следующих этапов|“{}” will appear in one of the next stages
Выбрано: {} (правка применяется ко всем)|Selected: {} (edits apply to all)
Группа: {}|Group: {}
Слой: {}|Layer: {}
Родитель: {}|Parent: {}
Привязать к родителю (Parent)|Bind to parent
Слой повторяет сдвиг, поворот и масштаб родителя (глаза двигаются вместе с головой).|The layer follows the parent's move, rotation and scale (eyes move with the head).
Края клипа тянутся пальцем на таймлайне, выбранный клип можно перетащить за середину.|Drag clip edges on the timeline; drag the middle to move the selected clip.
Скорость и реверс уже работают для звука; для видео они заработают вместе с воспроизведением видео.|Speed and reverse already work for audio; for video they will work together with video playback.
Применяется шейдером эффектов (как эффект «Цветокоррекция» перед остальными). Сохраняется в проекте.|Applied by the effects shader (like “Color correction” before the others). Saved in the project.
Текст слоя заменяется числом; «#» в тексте - место числа (например «$#»).|The layer text is replaced by a number; “#” marks where the number goes (for example “$#”).
{} Гц|{} Hz
Допустимо от {} до {} px|Allowed from {} to {} px
Пропорции {}|Aspect ratio {}
{} — в разработке|{} — coming soon
Сначала создайте проект («+» сверху), затем нажмите «Пройти в редакторе»|Create a project first (“+” at the top), then tap “Walk through in the editor”
Новый проект {}|New project {}
«{}» и все его файлы будут удалены без возможности восстановления.|“{}” and all its files will be deleted permanently.
{} · шаг {} из {}|{} · step {} of {}
Пропустить|Skip
Настройки инструмента «{}»|Tool settings “{}”
Инструмент «{}»|Tool “{}”
Liquify: проведите по картинке · кисть {}|Liquify: drag over the image · brush {}
Перспектива · FX вкл: углы пишутся в ключи|Perspective · FX on: corners go to keys
Перспектива · FX выкл: базовая форма|Perspective · FX off: base shape
FX вкл: пин пишется в ключи|FX on: the pin goes to keys
FX выкл: тяните пин (форма привязки)|FX off: drag the pin (binding shape)
FX вкл: вершины пишутся в ключи|FX on: vertices go to keys
FX выкл: форма привязки|FX off: binding shape
Warp · FX вкл: точки пишутся в ключи|Warp · FX on: points go to keys
Warp · FX выкл: базовая форма|Warp · FX off: base shape
Привязать ({})|Bind ({})
Слои как кадры: каждый слой станет отдельным кадром символа, а на кадре появится маркер с именем слоя - удобно для форм рта и анимации по рисункам.\\n\\nСлои стопкой: все слои остаются вместе и видны одновременно (один составной объект).|Layers as frames: each layer becomes a separate frame of the symbol and a marker with the layer's name appears on that frame - handy for mouth shapes and drawing-based animation.\\n\\nLayers stacked: all layers stay together and visible at once (one compound object).
Слоёв: {}|Layers: {}
Удалить выбранные ({})|Delete selected ({})
Привязать к кости ({})|Bind to bone ({})
Кость: {}|Bone: {}
Слоёв пока нет. Нажмите «+» вверху, чтобы добавить PSD, картинку, видео или текст.|No layers yet. Tap “+” at the top to add a PSD, image, video or text.
Длина: {} px|Length: {} px
Привязано слоёв: {}|Layers bound: {}
Клипы|Clips
Память|Memory
Узлов: {}|Nodes: {}
Узел {}|Node {}
Двойной тап по линии — новый узел, долгий тап по узлу — удалить. Тяните узел и красный (In) / синий (Out) усики: так делают S-образные кривые, пружины и затухание. Время → вправо, значение ↑ вверх.|Double-tap the line for a new node, long-press a node to delete it. Drag a node and the red (In) / blue (Out) handles: that is how S-curves, springs and falloff are made. Time → right, value ↑ up.
Прозрачность: {}%|Opacity: {}%
Красный - предыдущий рисунок, зелёный - следующий. Работает на слое-картинке с кадрами (кнопка «Добавить пустой кадр»).|Red is the previous drawing, green is the next. Works on an image layer with frames (the “Add empty frame” button).
Выбрано: {}|Selected: {}
Всего кадров (до {})|Total frames (up to {})
Длительность: {} (мин:сек:кадры)|Duration: {} (min:sec:frames)
Введите числа|Enter numbers
Интерактивный урок|Interactive lesson
Готовый проект с подсказками на кнопках|A ready project with hints on the buttons
Это готовый проект: на холсте три фигуры, каждая на своём слое. Подсказки по очереди покажут главные кнопки. Кнопка «Пропустить» закрывает урок в любой момент.|This is a ready project: three shapes on the canvas, each on its own layer. Hints will point out the main buttons one by one. “Skip” closes the lesson at any time.
Включите «Кисть», чтобы рисовать на слое-картинке. Кнопка «Новый слой» над холстом создаёт чистый слой для рисунка.|Turn on “Brush” to draw on an image layer. The “New layer” button above the canvas creates a clean layer for a drawing.
левая панель инструментов|left tool panel
Справа список слоёв: глаз скрывает слой, ручка ≡ меняет порядок, замок блокирует. Зажмите строку слоя, чтобы открыть меню.|The layer list is on the right: the eye hides a layer, the ≡ handle changes order, the lock locks. Press and hold a layer row to open its menu.
правая панель|right panel
Таймлайн|Timeline
Красная линия - текущий кадр. Тяните её по линейке: у края экрана таймлайн сам прокручивается. «Играть» запускает проигрывание.|The red line is the current frame. Drag it along the ruler: near the screen edge the timeline scrolls by itself. “Play” starts playback.
панель воспроизведения|playback bar
Анимация фигур|Animating shapes
Выберите фигуру, переставьте плейхед, подвиньте фигуру и нажмите «Add Key». Между ключами движение считается само. «Лесенка» выстраивает выбранные клипы встык.|Select a shape, move the playhead, move the shape and tap “Add Key”. Motion between keys is computed automatically. “Stagger” lines up the selected clips back to back.
Готово? Нажмите «Export», выберите MP4, GIF или картинку и поделитесь результатом.|Done? Tap “Export”, choose MP4, GIF or an image and share the result.
верхняя панель|top bar
Урок можно повторить из раздела «Обучение» в любой момент.|You can repeat the lesson from the “Tutorials” section at any time.
Основы работы с холстом|Canvas basics
Первый проект за 5 шагов|Your first project in 5 steps
Создайте проект|Create a project
На экране проектов нажмите «＋» сверху, выберите пропорции и «Создать».|On the projects screen tap “＋” at the top, choose an aspect ratio and “Create”.
правый верхний угол экрана проектов|top right of the projects screen
Добавьте картинку, видео или аудио|Add an image, video or audio
В редакторе откройте меню действий и выберите тип файла. Картинка встанет по центру холста.|In the editor open the actions menu and choose a file type. An image is placed in the center of the canvas.
левый верхний угол редактора|top left of the editor
Двигайте объект|Move an object
Тапните по объекту, чтобы выделить его. Один палец двигает, два пальца вращают и масштабируют.|Tap an object to select it. One finger moves it, two fingers rotate and scale.
Двигайте сам холст|Move the canvas itself
Если ничего не выделено, два пальца двигают и масштабируют вид. Вернуть вид: «Сбросить вид холста» в меню действий.|With nothing selected, two fingers pan and zoom the view. To restore it: “Reset canvas view” in the actions menu.
Тап в пустое место снимает выделение.|Tapping an empty area clears the selection.
Отмена и повтор|Undo and redo
Любое действие можно отменить.|Any action can be undone.
Проект сохраняется сам через пару секунд после правки.|The project saves itself a couple of seconds after an edit.
Как добавить и анимировать текст|How to add and animate text
Надпись, цвет и ключевые кадры|Caption, color and keys
Добавьте текст|Add text
Нажмите инструмент «Текст» слева, введите надпись и подтвердите.|Tap the “Text” tool on the left, type the caption and confirm.
Настройте вид|Adjust the look
Выделите текст и откройте вкладку «Свойства»: шрифт, размер, цвет, градиент.|Select the text and open “Properties”: font, size, color, gradient.
вкладка в правой панели|tab in the right panel
Поставьте первый ключ|Set the first key
Перейдите на нужный кадр и нажмите «Add Key» на таймлайне.|Go to the frame you want and tap “Add Key” on the timeline.
первая строка таймлайна|first row of the timeline
Сдвиньте и поставьте второй ключ|Move it and set a second key
Перейдите на другой кадр, подвиньте текст и снова нажмите «Add Key». Текст поедет между ключами.|Go to another frame, move the text and tap “Add Key” again. The text will move between the keys.
Проверьте результат|Check the result
Нажмите Play.|Tap Play.
Кнопка f(x)-кривой рядом с ключом меняет плавность движения.|The f(x) curve button next to a key changes the smoothness of motion.
Текст можно гнуть: добавьте к нему Warp.|Text can be bent: add Warp to it.
Как работают Кости и Bind Pose|How Bones and Bind Pose work
Скелет, привязка и анимация|Skeleton, binding and animation
Переключитесь в режим костей|Switch to bone mode
В верхней панели выберите «Кости». Слева появятся инструменты скелета.|Choose “Bones” in the top bar. The skeleton tools appear on the left.
переключатель режимов сверху|mode switch at the top
Создайте первую кость|Create the first bone
Выберите «+Кость» и проведите пальцем по холсту: задайте длину и направление. Следующая кость, начатая у конца выбранной, станет её дочерней.|Choose “+Bone” and drag on the canvas to set length and direction. The next bone started at the end of the selected one becomes its child.
левая панель в режиме «Кости»|left panel in “Bones” mode
Настройте скелет в Bind Pose|Set up the skeleton in Bind Pose
Включите Bind Pose, чтобы двигать кости, не искажая картинку, и подогнать скелет под персонажа.|Turn on Bind Pose to move bones without distorting the image and fit the skeleton to the character.
тумблер на холсте вверху слева|toggle at the top left of the canvas
Привяжите слои|Bind layers
«Автопривязка» привязывает слои сама. Для ручной привязки выберите кость инструментом «Кости», затем инструмент «Лассо» - сверху появятся способы выбора слоёв.|“Auto bind” binds layers by itself. For manual binding, select a bone with the “Bones” tool, then the “Lasso” tool - the ways to pick layers appear at the top.
плавающая панель на холсте|floating panel on the canvas
Анимируйте|Animate
Переключите тумблер на Animation, выберите инструмент «Кости» и тяните конец кости.|Switch the toggle to Animation, choose the “Bones” tool and drag the end of a bone.
«Независимый поворот» в свойствах кости сохраняет её угол, пока родитель вращается.|“Independent rotation” in bone properties keeps its angle while the parent rotates.
Рисуйте кости по порядку: плечо → предплечье → кисть.|Draw bones in order: shoulder → forearm → hand.
Что такое Mesh и Warp|What are Mesh and Warp
Два способа согнуть картинку|Two ways to bend an image
Выберите слой|Select a layer
Тапните по слою на холсте или в списке слоёв. Warp работает с картинками, текстом и слоями PSD.|Tap a layer on the canvas or in the layer list. Warp works with images, text and PSD layers.
Включите Warp|Turn on Warp
В левой панели прокрутите вниз и выберите «Warp». На слое появится решётка из 16 точек.|Scroll down the left panel and choose “Warp”. A grid of 16 points appears on the layer.
левая панель, последний инструмент|left panel, last tool
Гните за точки|Bend by the points
Потяните любую точку: картинка плавно изогнётся. Так делают сжатие и растяжение.|Drag any point: the image bends smoothly. This is how squash and stretch are made.
«Сбросить» в плавающей панели убирает деформацию.|“Reset” in the floating panel removes the deformation.
Выберите режим FX|Choose the FX mode
FX выключен: правка меняет базовую форму. FX включён: правка пишется ключом на текущем кадре.|FX off: an edit changes the base shape. FX on: an edit is written as a key on the current frame.
верхняя панель и таймлайн|top bar and timeline
Mesh: сетка из треугольников|Mesh: a triangle grid
Переключитесь в режим «Сетка», выберите слой и нажмите «Сгенерировать» (или «По контуру»). Тяните вершины, режьте инструментом «Разрез», мягко сдвигайте «Смазкой».|Switch to “Mesh” mode, select a layer and tap “Generate” (or “By outline”). Drag vertices, cut with the “Cut” tool, nudge softly with “Smudge”.
Привяжите сетку к костям|Bind the mesh to bones
Создайте кости, затем в панели сетки нажмите «Кости»: вершины будут двигаться по весам костей, а не слой целиком.|Create bones, then tap “Bones” in the mesh panel: vertices will move by bone weights instead of the whole layer.
Повторное нажатие «Кости» снимает привязку.|Tapping “Bones” again removes the binding.
Перспектива, Turbulent, Liquify|Perspective, Turbulent, Liquify
«Перспектива» наклоняет слой за 4 угла. «Эффекты → Turbulent Displace» добавляет волнистость и Line Boil. «Liquify» двигает пиксели картинки пальцем.|“Perspective” tilts a layer by 4 corners. “Effects → Turbulent Displace” adds waviness and Line Boil. “Liquify” pushes the image's pixels with a finger.
Сначала настройте форму при выключенном FX, потом анимируйте.|Set the shape with FX off first, then animate.
Слои и группы|Layers and groups
Перетаскивание, свайпы, мультивыбор|Dragging, swipes, multi-select
Откройте список слоёв|Open the layer list
Правая панель, вкладка «Слои».|Right panel, “Layers” tab.
Перенесите слой в группу|Move a layer into a group
Зажмите строку слоя и потяните на группу — слой станет дочерним. Потяните на слой в корне — слой выйдет из группы.|Press and hold a layer row and drag it onto a group: the layer becomes its child. Drag it onto a root layer: it leaves the group.
Свайпы по слою|Swipes on a layer
Свайп влево открывает меню слоя, свайп вправо включает мультивыбор.|A left swipe opens the layer menu, a right swipe turns on multi-select.
свайп вправо по слою|swipe right on a layer
Картинки и текст в группы PSD класть нельзя.|Images and text cannot be put into PSD groups.
Липсинг: символ, маркеры, время|Lip-sync: symbol, markers, time
Рот говорит под звук|The mouth speaks to the audio
Нарисуйте формы рта|Draw the mouth shapes
Включите «Кисть» и нажмите «Новый слой» в панели рисования: каждая форма рта (A, O, M, Rest...) рисуется на своём слое.|Turn on “Brush” and tap “New layer” in the drawing bar: each mouth shape (A, O, M, Rest...) is drawn on its own layer.
панель кисти на холсте|brush bar on the canvas
Выделите слои и создайте символ|Select the layers and create a symbol
Зайдите в мультивыбор, отметьте слои, зажмите строку слоя и выберите «Создать символ». В окне выберите «Слои как кадры»: каждый слой станет кадром символа, а на кадре появится маркер с именем слоя.|Enter multi-select, mark the layers, press and hold a layer row and choose “Create symbol”. In the dialog choose “Layers as frames”: each layer becomes a frame of the symbol with a marker named after the layer.
значок над списком слоёв|icon above the layer list
«Слои стопкой» оставляет всё видимым одновременно - для составного персонажа, а не для липсинга.|“Layers stacked” keeps everything visible at once - for a compound character, not for lip-sync.
Проверьте маркеры|Check the markers
Двойной тап по символу (или «Редактировать символ» в меню слоя) открывает его внутри. Кнопка «Маркеры» сверху ставит имя (Rest, AI, E, O, U, MBF, L, W или своё) на текущий кадр. «◀ На главную сцену» возвращает.|Double-tap a symbol (or “Edit symbol” in the layer menu) to open it. The “Markers” button at the top names the current frame (Rest, AI, E, O, U, MBF, L, W or your own). “◀ Back to main scene” returns.
плашка «◀ На главную сцену» над холстом|the “◀ Back to main scene” bar above the canvas
Добавьте звук|Add audio
«＋» → Аудио. Проект сам продлится до конца звука. Волна видна на плашке звука; перетаскивание плейхеда по линейке играет короткий фрагмент - так находят начало каждой фонемы на слух.|“＋” → Audio. The project extends to the end of the sound by itself. The waveform shows on the audio bar; dragging the playhead along the ruler plays a short snippet - that is how you find each phoneme by ear.
меню «＋» над списком слоёв|“＋” menu above the layer list
Выберите маркер на кадре|Pick a marker on a frame
Выделите символ на основной сцене: во вкладке «Свойства → Время» нажмите «Выбрать маркер». Откроется плавающая панель с картинками: перетащите её, куда удобно, спрячьте к краю или закройте крестиком. Остановите плейхед на звуке и тапните нужный рот.|Select the symbol on the main scene: in “Properties → Time” tap “Pick marker”. A floating panel with pictures opens: move it where convenient, hide it to the edge or close it with the cross. Stop the playhead on a sound and tap the right mouth.
вкладка «Свойства» у символа|the “Properties” tab of the symbol
Активный маркер подсвечен фиолетовой рамкой.|The active marker has a purple frame.
Hold: мгновенное переключение|Hold: instant switching
Каждый тап по маркеру ставит ключ времени Hold: рот не перематывается, а мгновенно становится выбранным и держится до следующего ключа. Ключи видны на плашке символа фиолетовыми засечками. Иконка «ключ» ставит ключ с текущим значением вручную.|Each tap on a marker sets a Hold time key: the mouth does not scrub, it instantly becomes the chosen one and stays until the next key. Keys show as purple ticks on the symbol bar. The “key” icon sets a key with the current value manually.
Ключи можно удалить (кнопка «Убрать ключ» на текущем кадре) или очистить все: символ снова пойдёт по кругу.|Keys can be deleted (the “Remove key” button on the current frame) or all cleared: the symbol loops again.
Таймлайн: ключи, лесенка, маркеры|Timeline: keys, stagger, markers
Быстрая работа со временем|Working with time quickly
Выделите ключи рамкой|Box-select keys
Включите выделение, обведите ключи, потяните — они сдвинутся вместе.|Turn on selection, box the keys, drag: they move together.
Выделение ключей|Key selection
вторая строка таймлайна|second row of the timeline
Удалить ключи|Delete keys
Выделите несколько слоёв и нажмите «Лесенка»: клипы встанут встык: конец одного совпадёт с началом следующего.|Select several layers and tap “Stagger”: the clips line up back to back: the end of one is the start of the next.
Выделите несколько слоёв и нажмите «Лесенка»: клипы встанут со сдвигом на кадр.|Select several layers and tap “Stagger”: the clips line up back to back.
Размер панели|Panel size
Потяните серый «хват» над таймлайном вверх или вниз. Eject сворачивает таймлайн.|Drag the gray handle above the timeline up or down. Eject collapses the timeline.
Свернуть|Collapse
Щипок двумя пальцами по таймлайну меняет масштаб времени.|A two-finger pinch on the timeline changes the time scale.
Пройти в редакторе: кнопки подсвечиваются|Walk through in the editor: buttons are highlighted
Советы|Tips
Где: {}|Where: {}
Сохранено в галерею|Saved to the gallery
Порог|Threshold
Расшир.|Expand
Зазор|Gap
Овал|Oval
Палочка|Wand
Инверсия|Invert
Снять|Deselect
Перо|Pen
Замкнуть|Close
Убрать точку|Remove point
Заливка: коснитесь замкнутой области (порог, расширение и зазор - в панели над холстом)|Fill: tap a closed area (threshold, expand and gap are in the bar above the canvas)
Выделение: обведите область или коснитесь палочкой; внутри выделения тяните, чтобы перенести|Selection: outline an area or tap with the wand; drag inside the selection to move it
Смазка: проведите по рисунку слоя-картинки|Smudge: drag across the drawing of an image layer
Перо: тапами ставьте точки на векторном слое, «Готово» завершает контур, тап по первой точке замыкает|Pen: tap to place points on a vector layer, “Done” finishes the outline, tapping the first point closes it
Инструмент работает на слое-картинке: выберите его или создайте «Новый слой»|The tool works on an image layer: select one or create a “New layer”
Слой готовится, повторите|The layer is getting ready, try again
Здесь нечего заливать: область уже этого цвета или точка попала на линию|Nothing to fill here: the area is already this color or the tap hit a line
Под выделением пусто|The selection is empty
Перо рисует на векторном слое: «＋» → «Векторный», затем снова выберите «Путь»|The pen draws on a vector layer: “＋” → “Vector”, then choose “Path” again
Для контура нужно хотя бы две точки|An outline needs at least two points
Контур замкнут|Outline closed
Контур добавлен|Outline added
Анимация|Animation
Вектор|Vector
Рисунок|Drawing
Поиск|Search
Сортировка|Sort
По дате|By date
По имени|By name
По размеру|By size
Проектов пока нет|No projects yet
Очистить кэш и лишние файлы|Clear cache and unused files
Удалить папку|Delete folder
В папку|Move to folder
Без папки|No folder
Папок пока нет: создайте её кнопкой сверху.|No folders yet: create one with the button at the top.
Резервная копия .tsproj|Backup .tsproj
PNG-последовательность (ZIP)|PNG sequence (ZIP)
Только аудио (WAV)|Audio only (WAV)
Многослойный PSD текущего кадра: слои и группы сохраняются, режимы наложения тоже. Текст, видео, символы и вектор идут как растр; прозрачность слоя запекается в пиксели.|Layered PSD of the current frame: layers and groups are kept, blend modes too. Text, video, symbols and vector go as raster; layer opacity is baked into pixels.
Все дорожки проекта сводятся в один WAV (стерео 44,1 кГц) на всю длительность проекта.|All project tracks are mixed into one WAV (stereo 44.1 kHz) for the whole project duration.
Резервная копия проекта со всеми файлами. Её можно импортировать на экране проектов.|A backup of the project with all its files. It can be imported on the projects screen.
Каждый кадр - PNG с прозрачным фоном, всё в одном ZIP. Для видео с альфой выберите «MOV (альфа)».|Each frame is a PNG with a transparent background, all in one ZIP. For video with alpha, choose “MOV (alpha)”.
Обрезать холст (Crop)|Crop canvas
Изменить размер холста (Resize)|Resize canvas
Сохранять пропорции|Keep proportions
Допустимо от 64 до 4096 px. Действие нельзя отменить через Undo.|Allowed from 64 to 4096 px. This cannot be undone with Undo.
Resize масштабирует слои вместе с холстом, Crop оставляет выбранную рамку. Эти действия нельзя отменить через Undo.|Resize scales layers with the canvas, Crop keeps the chosen frame. These actions cannot be undone with Undo.
Резервная копия .tsproj сохранена|Backup .tsproj saved
Не удалось сохранить копию|Could not save the backup
Проект импортирован|Project imported
Файл не похож на резервную копию VibeToon (.tsproj)|The file does not look like a VibeToon backup (.tsproj)
Сейчас: {} × {} px|Now: {} × {} px
Ступенька (Hold)|Step (Hold)
Растянуть ×2|Stretch ×2
Сжать ÷2|Compress ÷2
Реверс|Reverse
Transform Layer (null)|Transform Layer (null)
Глубина (параллакс)|Depth (parallax)
В новый слой|To new layer
Удалить узел|Delete node
Удалить примитив|Delete primitive
Выделение вынесено в слой «{}»: теперь его можно привязать к кости|Selection moved to layer “{}”: you can now bind it to a bone
«В новый слой» работает на слое-картинке (не на слое PSD)|“To new layer” works on an image layer (not a PSD layer)
Сначала коснитесь узла примитива|Tap a primitive's node first
Реверс ключей: {}|Keys reversed: {}
Ключи изменены: {}|Keys changed: {}
Слева|Left
По центру|Center
Справа|Right
Межстрочный|Line spacing
Межбуквенный|Letter spacing
Громкость|Volume
Поставить ключ|Set key
Ключ стоит|Key set
Ключей: {}. Громкость меняется линейно между ключами; до первого и после последнего держится. Работает при воспроизведении, прослушивании линейки и в WAV. В MP4 звука пока нет.|Keys: {}. Volume changes linearly between keys; it holds before the first and after the last. Works in playback, ruler scrubbing and WAV. MP4 has no audio yet.
Отменить (с Ctrl)|Undo (with Ctrl)
Повторить (с Ctrl)|Redo (with Ctrl)
Играть / пауза|Play / pause
Снять инструмент|Deselect tool
Кисть меньше|Brush smaller
Кисть больше|Brush bigger
Нажмите новую клавишу на клавиатуре|Press the new key on the keyboard
Нужна физическая клавиатура. Отмена и повтор работают вместе с Ctrl.|A physical keyboard is required. Undo and redo work with Ctrl.
Общие|General
Инструменты|Tools
Экран|Display
Жесты|Gestures
Клавиатура|Keyboard
Резервные копии|Backup
О проекте|Project Info
Отразить холст по горизонтали|Flip Canvas Horizontally
Отразить холст по вертикали|Flip Canvas Vertically
Звук при протяжке по линейке|Play Audio While Scrubbing
Быстрое удаление: рисунок (иначе анимация)|Quick Layer Delete: drawing (otherwise animation)
Следовать за камерой|Follow Camera
Вернуть кадр после паузы|Reset Frame After Pause
Вперёд/назад: кадры (иначе рисунки)|Forward/Backward: frames (otherwise drawings)
Векторный режим работы|Vector Workflow
Автодобавление ключей|Auto-Add Keys
Правка опорной точки слоя|Layer Pivot Editing
Временные опорные точки|Temporary Pivots
Показывать траекторию движения|Show Motion Path
Быстрое выделение|Quick Selection
Авто-режим правки пикселей|Auto Pixel Edit Mode
Замыкать выделение вручную|Manually Close Selections
Курсор включён|Cursor Enabled
Предпросмотр под курсором|Cursor Hover Preview
Стирать/размазывать только выбранные слои-контуры|Only Erase/Smudge Selected Path Layers
Импортировать картинки как символы|Import Images as Symbols
Вставлять картинки в существующий рисунок|Insert Images into Existing Drawing
Импорт PSD: слои как в файле|PSD Import Mode: layers as in the file
Ограничение разрешения|Resolution Limit
Переносить замки слоёв при импорте|Import Layer Locked States
Импортировать текст как пиксельный слой|Import Text as Pixel Layer
Режим левши|Left Handed
Показывать сетку|Show Grid
Показывать контекст символа|Show Symbol Context
Прозрачность контекста символа|Symbol Context Opacity
Шахматка в миниатюрах|Checker Pattern in Thumbnails
Видимость маски выделения|Selection Mask Visibility
Цвета костей|Bones Colors
Рисование пальцем|Finger Drawing
Поворот холста двумя пальцами|Rotate Canvas 2 Fingers
Щипок для смены фокуса|Pinch to Refocus
Двойное касание и перетаскивание: мультивыбор|Double Tap & Drag for Multi-select
Выбор слоёв на холсте|Select Layers on Canvas
Определение касаний|Touch Detection
Касание двумя пальцами: отмена|2 Finger Tap Undo
Касание тремя пальцами: повтор|3 Finger Tap Redo
Пипетка (долгое нажатие)|Color Picker (Long Press)
Помощь с фигурами|Shape Assist
Импортировать копию|Import Backup
Резервная копия вручную|Manual Backup
Мои работы|My projects
Слой без анимации: правка действует на все кадры. Чтобы анимировать, поставьте ключ кнопкой ◎ на таймлайне|Layer has no animation: edits apply to all frames. To animate, add a key with the ◎ button on the timeline
Нажмите «Назад» ещё раз, чтобы выйти в список проектов|Press Back again to return to the projects list
Сначала обведите видимые слои лассо|First lasso visible layers
Для привязки к кости выберите видимые слои|Select visible layers to bind to a bone
Маркер|Marker
Аэрограф|Airbrush
Карандаш|Pencil
Скринтон мелкий|Fine Screentone
Квадратный маркер|Square Marker
Ручка (Ink)|Ink Pen
Плотный маркер|Dense Marker
Скринтон крупный|Coarse Screentone
Пиксельная|Pixel Brush
Градиентная|Soft Brush
Штриховка ═|Horizontal Hatching
Штриховка ║|Vertical Hatching
Жёсткий ластик|Hard Eraser
Мягкий ластик|Soft Eraser
Квадратный ластик|Square Eraser
Сердце|Heart
Звезда|Star
Квадрат|Square
Треугольник|Triangle
Стрелка|Arrow
Диалог|Speech Bubble
Фигура: Круг|Shape: Circle
Фигура: Сердце|Shape: Heart
Фигура: Звезда|Shape: Star
Фигура: Квадрат|Shape: Square
Фигура: Треугольник|Shape: Triangle
Фигура: Стрелка|Shape: Arrow
Фигура: Диалог|Shape: Speech Bubble
В разработке|Coming soon
Недоступные пункты помечены как находящиеся в разработке.|Unavailable settings are marked as coming soon.
Рекомендуем начать с учебного проекта|Start with the tutorial project
Готовые фигуры и подсказки помогут освоить редактор.|Ready-made shapes and hints help you learn the editor.
Начать урок|Start tutorial
Не удалось создать учебный проект|Could not create the tutorial project
Язык интерфейса меняется сразу.|The interface language changes immediately.
Фигура «Круг» добавлена|Shape “Circle” added
Фигура «Круг» добавлена в векторный слой|Shape “Circle” added to the vector layer
Фигура «Квадрат» добавлена|Shape “Square” added
Фигура «Квадрат» добавлена в векторный слой|Shape “Square” added to the vector layer
Фигура «Треугольник» добавлена|Shape “Triangle” added
Фигура «Треугольник» добавлена в векторный слой|Shape “Triangle” added to the vector layer
Фигура «Звезда» добавлена|Shape “Star” added
Фигура «Звезда» добавлена в векторный слой|Shape “Star” added to the vector layer
Фигура «Стрелка» добавлена|Shape “Arrow” added
Фигура «Стрелка» добавлена в векторный слой|Shape “Arrow” added to the vector layer
Фигура «Сердце» добавлена|Shape “Heart” added
Фигура «Сердце» добавлена в векторный слой|Shape “Heart” added to the vector layer
Фигура «Диалог» добавлена|Shape “Speech Bubble” added
Фигура «Диалог» добавлена в векторный слой|Shape “Speech Bubble” added to the vector layer
Ячеек по ширине холста|Cells across the canvas width
Хромакей|Chroma Key
Допуск|Tolerance
Мягкость|Softness
Экспозиция (EV)|Exposure (EV)
Тон, °|Hue, °
Степень|Amount
Размытие по Гауссу|Gaussian Blur
Радиус|Radius
Радиальное размытие|Zoom Blur
Размытие в движении|Motion Blur
Длина|Length
Угол, °|Angle, °
Пикселизация|Pixelate
Размер пикселя|Pixel Size
Плитки|Tiles
Повторов|Repeats
Зеркало|Mirror
Режим (0 гор, 1 верт, 2 оба)|Mode (0 horizontal, 1 vertical, 2 both)
Волна|Wave
Амплитуда|Amplitude
Длина волны|Wavelength
Направление (0 / 1)|Direction (0 / 1)
Свечение|Glow
Тень|Drop Shadow
Смещение X|Offset X
Смещение Y|Offset Y
Размытие|Blur
Непрозрачность|Opacity
Виньетка|Vignette
Шум|Noise
Размер зерна|Grain Size
Частота, 1/с|Frequency, 1/s
RGB-разрыв / Глитч|RGB Split / Glitch
Сдвиг X|Shift X
Сдвиг Y|Shift Y
Глитч, px|Glitch, px
Частота глитча, 1/с|Glitch Frequency, 1/s
Пульсация|Pulse
Масштаб ±|Scale ±
Частота, Гц|Frequency, Hz
Непрозр. ±|Opacity ±
Центр X|Center X
Центр Y|Center Y
Карта смещения|Displacement Map
Сила, px|Strength, px
Масштаб карты, px|Map Scale, px
Вращение|Rotation
Скорость, °/с|Speed, °/s
Шум и Движение|Noise and Motion
Стилизация|Stylize
Искажение|Distortion
Добавлено: {}. Проект продлён до конца звука|Added: {}. Project extended to the end of the audio
Добавлено: {}. Проект продлён до максимума, конец звука не поместился|Added: {}. Project extended to its maximum duration; the end of the audio does not fit
Разрезано клипов: {}|Clips split: {}
Поставьте плейхед внутри клипа каждого выбранного слоя|Place the playhead inside every selected layer’s clip
Первый проект за 6 шагов|Your first project in 6 steps
Попробуйте тестовый PSD|Try the test PSD
Меню действий|Actions menu
меню действий|actions menu
Меню открыто, кнопка тестового PSD подсвечена. Нажмите её сами для эксперимента или закройте меню и продолжите другие уроки. Загрузка заменит текущий PSD и его анимацию.|The menu is open and Test PSD is highlighted. Tap it yourself to experiment, or close the menu and continue with other tutorials. Loading it replaces the current PSD and its animation.
Камера: Pan и Zoom|Camera: Pan and Zoom
Движение и приближение кадра|Move and zoom the frame
Добавьте камеру|Add a camera
В меню действий выберите «Камера (Pan & Zoom)». Камера — отдельный слой, её положение и масштаб можно анимировать ключами.|Choose “Camera (Pan & Zoom)” in the Actions menu. The camera is a separate layer; its position and scale can be animated with keys.
Настройте движение|Set up motion
Выберите камеру, измените X, Y или Scale в свойствах и поставьте ключи на таймлайне. Движение вида пальцами без выделения не меняет экспорт.|Select the camera, change X, Y or Scale in Properties, and add keys on the timeline. Moving the view with fingers without a selection does not change the export.
Магнит таймлайна|Timeline magnet
Привязка плейхеда|Playhead snapping
Включите магнит|Enable snapping
Нажмите «Магнит» на панели таймлайна. При перетаскивании плейхед притягивается к ключам, маркерам и краям клипов.|Tap “Magnet” on the timeline. The playhead snaps to keys, markers and clip edges when dragged.
панель таймлайна|timeline bar
Выключите магнит|Disable snapping
Нажмите кнопку ещё раз, чтобы свободно перемещать плейхед.|Tap the button again to move the playhead freely.
Функция в разработке|Feature coming soon
Текущий статус|Current status
Кнопка «Иерархия трансформаций» на таймлайне пока не реализована. Для группировки используйте доступные группы и связи слоёв.|The “Transform hierarchy” timeline button is not implemented yet. Use available groups and layer links for grouping.
Ключи и траектория|Keys and motion path
Ключи работают; траектория в разработке|Keys are available; motion path is coming soon
Выберите слой и добавьте ключи на разных кадрах кнопкой Add Key. Перемещайте ключи выделением на таймлайне.|Select a layer and add keys on different frames using Add Key. Select keys on the timeline to move them.
Кнопка «Режим ключей» и отображение траектории движения пока не реализованы.|The “Key mode” button and motion path display are not implemented yet.
Кнопка в разработке|Button coming soon
Кнопка «Расширить» пока не реализована. Границы клипа можно менять перетаскиванием его краёв на таймлайне.|The “Extend” button is not implemented yet. You can change clip boundaries by dragging their edges on the timeline.
Подготовка аудио…|Preparing audio…
Время подготовки аудио истекло|Audio preparation timed out
Не удалось подготовить аудио|Could not prepare audio
Не удалось подготовить волну аудио|Could not prepare the audio waveform
Волна не появилась на таймлайне: откройте дорожку; импортированный файл сохранён|The waveform did not appear on the timeline: open the track; the imported file was saved
Автоключ трансформации недоступен при ретайминге клипа|Automatic transform keys are unavailable when the clip is retimed
Автоключ этого параметра эффекта недоступен|Automatic keys are unavailable for this effect parameter
Слои, кости в режиме анимации и эффекты; ретайминг и деформации не поддерживаются|Layers, bones in animation mode, and effects; retiming and deformers are not supported
Кисть и ластик: при выключении рисует только перо; остальные растровые инструменты не меняются|Brush and eraser: turning this off limits drawing to a stylus; other raster tools are unchanged
Круг кисти и инструментов деформации во время касания|Brush and deformer cursor during touch
Выбор слоёв касанием холста; кости и пипетка не затрагиваются|Select layers by tapping the canvas; bones and the Color Picker are unaffected
Превью пера над выбранным растровым слоем; зависит от поддержки наведения устройством|Pen preview over the selected raster layer; requires device hover support
Удерживайте неподвижно в режиме Transform; при рисовании и деформации жест отключён|Hold still in Transform mode; disabled while drawing or deforming
Дважды нажмите, чтобы сбросить вид холста|Double-tap to reset the canvas view
Двойной тап по кнопке фокуса на верхней панели; жест щипка не меняется|Double-tap the focus button in the top bar; pinch gestures are unchanged
При воспроизведении центрирует выбранный слой или кость; не меняет экспорт|During playback, centers the selected layer or bone; export is unchanged
Только корневой слой или кость: без родителя, камеры проекта и ретайминга; не экспортируется|Root layer or bone only: no parent, project camera or retiming; not exported
Для растрового лассо: верните конец к отмеченному началу, прежде чем отпустить; остальные способы выделения не меняются|For raster lasso: return the end to the marked start before releasing; other selection methods are unchanged
Лассо не замкнуто: верните конец к началу и отпустите|Lasso is not closed: return the end to the start and release
Для растрового лассо: замкните у начала или продолжайте от конца; остальные способы выделения не меняются|For raster lasso: close at the start or continue from the end; other selection methods are unchanged
Продолжите от конца контура или коснитесь начала; отмена — в панели инструмента|Continue from the end or tap the start; cancel from the tool panel
Контур слишком длинный; начните заново|Contour is too long; start again
Отменить контур|Cancel contour
Transform: двойной тап и протяжка выбирают видимые незаблокированные слои по центру рамки; без костей|Transform: double-tap and drag selects visible unlocked layers by their center; bones excluded
В рамке нет доступных слоёв|No available layers inside the marquee
Выбрано слоёв: {}|Selected layers: {}
Защита от ладони: касания пальцем игнорируются во время касания пера и 1,2 секунды после него; наведение не блокирует палец|Palm rejection: finger touches are ignored during pen contact and for 1.2 seconds afterward; hovering does not block touch
Частично: только прямая растровой кистью после удержания и отпускания; овалы и прямоугольники — в разработке|Partial: straight lines with the raster brush after holding and releasing; ovals and rectangles are in development
Вырезать в новый слой|Cut to new layer
Копировать в новый слой|Copy to new layer
Подготовка выделения|Preparing selection
Создаём слой, пожалуйста, подождите|Creating layer, please wait
Пока доступны только корневые PNG без анимации, трансформаций, эффектов и групп|Only root PNG layers without animation, transforms, effects or groups are supported for now
Не удалось прочитать пиксели слоя|Could not read layer pixels
Размер слоя изменился: выделите область заново|The layer size changed; make the selection again
Под выделением пусто или слой слишком велик|The selection is empty or the layer is too large
Не удалось сохранить выделение|Could not save the selection
Слой изменился: повторите операцию|The layer changed; try again
Выделение вырезано в новый слой|Selection cut to a new layer
Выделение скопировано в новый слой|Selection copied to a new layer
Общая кривая|Shared curve
Фрагмент перенесён на отдельный слой без обрезки|Fragment moved to a separate layer without clipping
На целевом кадре уже есть ключ: перенос отменён|A key already exists at the destination; move cancelled
часть|part
Перенос за границу слоя пока не поддерживается; пиксели не изменены|Moving beyond the layer bounds is not supported yet; pixels were not changed
Частично: прямые, овалы и прямоугольники растровой кистью после удержания и отпускания; без предпросмотра|Partial: raster brush lines, ovals and rectangles after holding and releasing; no preview
GL не ответил: восстановление отменено без изменений|GL did not respond; restore was cancelled without changes
Перенос превышает безопасный предел размера или памяти; пиксели не изменены|Move exceeds the safe size or memory limit; pixels were not changed
Не удалось безопасно восстановить текстуру; сохранение приостановлено|Could not safely restore the texture; saving is paused
Не удалось сохранить рисунок; проект не сохранён|Could not save the drawing; the project was not saved
Не удалось сохранить проект; повторите сохранение|Could not save the project; try saving again
Выберите растровый слой|Select a raster layer
Этот тип слоя пока не поддерживается|This layer type is not supported yet
Слой должен быть видимым и находиться вне группы|The layer must be visible and outside a group
Свойства слоя пока не поддерживаются для этой операции|Layer properties are not supported for this operation yet
Связанные слои пока не поддерживаются|Linked layers are not supported yet
Слой с изменённым клипом пока не поддерживается|A layer with a modified clip is not supported yet
Слой с ключами анимации пока не поддерживается|A layer with animation keys is not supported yet
Трансформация слоя пока не поддерживается|Layer transforms are not supported yet
Деформация слоя пока не поддерживается|Layer deformation is not supported yet
Эффекты слоя пока не поддерживаются|Layer effects are not supported yet
Обтравочные слои в проекте пока не поддерживаются|Clipping layers in the project are not supported yet
Выберите один слой PNG|Select one PNG layer
Недостаточно запаса памяти для переноса; пиксели не изменены|Not enough memory for the move; pixels were not changed
Размер после переноса превышает 2048 пикселей или выделение некорректно; пиксели не изменены|The result exceeds 2048 pixels or the selection is invalid; pixels were not changed
Для переноса за границы нужен PNG; GIF и другие форматы пока не поддерживаются|Moving beyond the layer requires PNG; GIF and other formats are not supported yet
Не удалось перенести: предел 2048 пикселей или недостаточно памяти; пиксели не изменены|Cannot move: 2048 pixel limit or insufficient memory; pixels were not changed
Для отделения нужен PNG; GIF и другие форматы пока не поддерживаются|Separating requires PNG; GIF and other formats are not supported yet
Подождите завершения операции|Please wait for the current operation to finish
Остановите воспроизведение перед отделением|Stop playback before separating the selection
Сначала замкните или отмените контур лассо|Close or cancel the lasso outline first
Сначала выделите область|Select an area first
Недостаточно запаса памяти для отделения; пиксели не изменены|Not enough memory to separate the selection; pixels were not changed
Не удалось загрузить новый слой; пиксели не изменены|Could not load the new layer; pixels were not changed
Не удалось отделить выделение; пиксели не изменены|Could not separate the selection; pixels were not changed
Невозможно безопасно сохранить масштаб слоя; пиксели не изменены|Cannot safely preserve layer scale; pixels were not changed
Ключи совпадают после изменения: операция отменена|Keys would collide; operation cancelled
Слой и его группы должны быть видимы и разблокированы; группы PSD пока не поддерживаются|The layer and its groups must be visible and unlocked; PSD groups are not supported yet
Перспектива для групп: в разработке|Perspective for groups: coming soon
Warp для групп: в разработке|Warp for groups: coming soon
Сетка 4×4 · плотность: в разработке|Grid 4×4 · density: coming soon
Остановите воспроизведение перед редактированием эффектов группы|Stop playback before editing group effects
Групповые эффекты с автоключом пока не поддерживаются|Group effects with auto-key are not supported yet
Групповые эффекты недоступны: проверьте одинаковость цепочек, ключи, обтравку и блокировки|Group effects unavailable: check matching effect chains, keys, clipping and locks
Группа: цепочки различаются или есть неподдерживаемые слои, ключи, обтравка или блокировка|Group: chains differ or layers, keys, clipping or locks are unsupported
Группа: статические эффекты применяются ко всем вложенным слоям; автоключ пока не поддерживается|Group: static effects apply to all nested layers; auto-key is not supported yet
Группа: ключи эффектов создаются на вложенных слоях; ромба группы пока нет|Group: effect keys are created on child layers; no group diamond yet
Ключи эффектов на вложенных слоях|Key effects on child layers
Нельзя поставить групповые ключи: проверьте эффекты и совпадение дорожек|Cannot key group effects: check effects and matching tracks
Ключи эффектов поставлены на вложенных слоях|Effect keys added to child layers
Ключи группы нельзя сдвинуть: нет ключа, предел или совпадение кадров|Cannot move group keys: no key, boundary or frame collision
Нет совпадающих ключей эффектов группы на этом кадре|No matching group effect keys on this frame
Ключ −1|Key −1
Ключ +1|Key +1
Группы|Groups
Границы клипа меняются перетаскиванием его краёв на таймлайне. Кнопка «Разделить» разрезает клип на текущем кадре.|Drag clip edges on the timeline to change its bounds. The Split button cuts the clip at the current frame.
Границы клипа на таймлайне|Clip bounds on the timeline
Края клипа|Clip edges
Жёлтый маркер на холсте перетаскивается; «Пивот в центр» ставит точку в центр рамки. Пивот сохраняется в проекте и учитывается в экспорте.|Drag the yellow marker on the canvas; Pivot to Center puts the point in the middle of the frame. The pivot is saved in the project and used in export.
Выделите слои и соберите их в группу. Группа вращается и масштабируется вокруг своей опорной точки.|Select layers and group them. The group rotates and scales around its pivot point.
Траектория|Motion path
Включите «Показывать траекторию» в настройках: путь опорной точки слоя рисуется на холсте. Траектория не экспортируется.|Turn on Show Motion Path in settings: the layer pivot path is drawn on the canvas. The path is not exported.
Кнопка «Родитель» в инспекторе: слой повторяет сдвиг, поворот и масштаб родителя.|Parent button in the inspector: the layer follows the parent's move, rotation and scale.
Ключи и траектория движения|Keys and motion path
Опорная точка|Pivot point
Связи|Links
Группы, связи и опорные точки|Groups, links and pivots
Совместимый экспорт видео|Compatible video export
Маркеры форм|Form markers
Hold (резко)|Hold (instant)
Hold - резкая смена формы. Плавно/Линейно - кадры символа между двумя ключами проигрываются по кривой.|Hold is an instant form change. Smooth/Linear play the symbol frames between two keys along a curve.
В проекте|In the project
Время сборки кадра (UI) и отрисовки (GL), доля медленных кадров, слои вне экрана и проходы эффектов|Frame build time (UI) and draw time (GL), share of slow frames, off-screen layers and effect passes
Вставлено ключей времени: {}|Time keys pasted: {}
Вставлено маркеров: {}|Markers pasted: {}
Дубликат не помещается в длительность|The duplicate does not fit in the duration
Ключей: {}. Новый ключ из маркера - Hold: символ мгновенно переключается на форму и держит её до следующего ключа. Без ключей символ стоит на первом кадре.|Keys: {}. A new key from a marker is Hold: the symbol instantly switches to that form and holds it until the next key. Without keys the symbol stays on its first frame.
Ключи времени не вставлены: выход за границы или символ удалён|Time keys not pasted: out of range or the symbol was deleted
Маркеров удалено: {}|Markers deleted: {}
Маркеров: {}|Markers: {}
Маркеры не выбраны|No markers selected
Маркеры не изменены: занятый кадр или выход за границы символа|Markers unchanged: the frame is taken or outside the symbol
Маркеры отзеркалены|Markers mirrored
Маркеры продублированы: {}|Markers duplicated: {}
Метрики: прокрутите или запустите Play|Metrics: scrub or press Play
На этом кадре нет ключа времени: сначала выберите маркер|No time key on this frame: pick a marker first
Панель метрик производительности|Performance HUD
Переход к следующему ключу: {}|Transition to the next key: {}
Переход: {} (ключей: {})|Transition: {} (keys: {})
Переход:|Transition:
Плавно|Smooth
Пока пусто: импортированные картинки и рисунки слоёв появятся здесь|Empty for now: imported pictures and layer drawings will appear here
Символ без ключей держит первый кадр (Hold)|A symbol without keys holds its first frame (Hold)
Символ без ключей крутит свою анимацию по кругу|A symbol without keys loops its own animation
Скопировано маркеров: {}|Markers copied: {}
Скрыто служебных файлов (кэш миниатюр, Liquify, кадры анимации): {}|Hidden service files (thumbnail cache, Liquify, animation frames): {}
Скрыть файлы удалённых слоёв ({})|Hide files of deleted layers ({})
Файлы удалённых слоёв ({})|Files of deleted layers ({})
Цикл без ключей (внутренняя анимация по кругу)|Loop without keys (inner animation repeats)
кадр 1 (Hold)|frame 1 (Hold)
по кругу (цикл)|looping
Кадр (UI): ср {} / p95 {} мс · GL: {} мс · медленных {}% · слоёв {}, вне экрана {} · FX в рамке {}, проходов {}, из кэша {} · групп из кэша {} · рисунков из кэша {}%|Frame (UI): avg {} / p95 {} ms · GL: {} ms · slow {}% · layers {}, off-screen {} · FX scissored {}, passes {}, cached {} · groups cached {} · drawings cached {}%
«{}» с кадра {} (Hold)|“{}” from frame {} (Hold)
Маркеры не сдвинуты: на целевом кадре слоя «{}» уже есть другой рисунок|Markers not moved: layer “{}” already has another drawing on the target frame
Маркеры отзеркалены: формы поменялись местами вместе с ними|Markers mirrored: their forms swapped places with them
Не удалось нарисовать символ «{}»: прежняя картинка сохранена, повтор при следующем кадре|Could not draw symbol “{}”: the previous picture is kept, retrying on the next frame
В выделении нет ключей: выделите ключи рамкой (кнопка выделения на таймлайне)|No keys in the selection: select keys with a marquee (selection button on the timeline)
Выделенные формы ещё не выбраны ни одним ключом времени: выберите маркер в панели символа на сцене|No time key picks the selected forms yet: pick a marker in the symbol panel on the stage
Кривая - для ключей слоёв; переход ключей времени символа задаётся кнопками «Переход»|The curve applies to layer keys; symbol time key transitions are set with the “Transition” buttons
На том же месте ещё экземпляров этого символа: {}. Каждый показывает свою форму - лишний удалите или скройте, иначе видны две формы сразу.|More instances of this symbol at the same spot: {}. Each shows its own form - delete or hide the extra one, otherwise two forms are visible at once.
Не хватает памяти GPU для всех форм символа: часть форм показывается с задержкой|Not enough GPU memory for all symbol forms: some forms appear with a delay
Общая кривая: ключи времени символа|Shared curve: symbol time keys
Общий переход: {} (ключей: {})|Shared transition: {} (keys: {})
Переход от каждого выделенного ключа к следующему. Между разными формами символ всегда меняет форму резко (Hold) - промежуточные формы не показываются.|Transition from each selected key to the next. Between different forms the symbol always switches sharply (Hold) - intermediate forms are never shown.
Ось растяжения|Stretch Axis
Качание|Swing
Масштаб|Scale
Угол 1, °|Angle 1, °
Угол 2, °|Angle 2, °
Начальная фаза|Starting Phase
Синусоида|Sine
Меандр|Square
Пила|Sawtooth
Вращение, Качание и Ось растяжения для группы - В разработке: сделайте из группы символ, его экземпляр качается и растягивается целиком|Spin, Swing and Stretch Axis for a group are in development: turn the group into a symbol - its instance swings and stretches as a whole
Остановите воспроизведение: ключ времени ставится на кадр паузы|Stop playback: a time key is placed on the paused frame
Импортировано как символ «Символ {}»: двойной тап открывает редактирование|Imported as symbol “Symbol {}”: double-tap opens editing
Вставлено из библиотеки: {}|Inserted from the library: {}
Область группы уже сохранена|Group bounds are already saved
Область группы сохранена: теперь нажмите «Включить для группы»|Group bounds saved: now tap “Enable for group”
Смаз действует только на выбранных слоях-контурах: выберите векторный слой|Smudge works only on selected path layers: select a vector layer
Пивот в центр|Pivot to center
Пивот по умолчанию|Default pivot
Изображение как символ|Image as symbol
Повернуть холст на 90°|Rotate canvas by 90°
Сбросить поворот холста (0°)|Reset canvas rotation (0°)
Цвет/толщина|Color/width
Кисть на векторном слое рисует примитивы (путь, линия, прямоугольник, эллипс); на растровом - пиксели|On a vector layer the brush draws primitives (path, line, rectangle, ellipse); on a raster layer - pixels
При выборе кисти/ластика слой выбирается или создаётся автоматически|Picking the brush/eraser selects or creates a layer automatically
Ластик и смаз действуют только на выбранных слоях-контурах|Eraser and smudge work only on selected path layers
Пивот действует только на время перетаскивания и не сохраняется|The pivot applies only while dragging and is not saved
Поворот после 8° двумя пальцами, снап к 0/90/180/270°; только вид, экспорт не меняется|Two-finger rotation after 8°, snaps to 0/90/180/270°; view only, export is unchanged
Опорная точка слоя перетаскивается на холсте; «Пивот в центр» в инспекторе|Drag the layer pivot on the canvas; “Pivot to center” is in the inspector
Ключи кости: {}|Bone keys: {}
Выбран ключ: {}|Selected key: {}
Ключ не выбран: тапните ◆ на таймлайне|No key selected: tap a ◆ on the timeline
◀ Предыдущий ключ|◀ Previous key
◆ Добавить ключ|◆ Add key
Следующий ключ ▶|Next key ▶
◇ Удалить ключ|◇ Delete key
Переход к следующему ключу|Transition to the next key
График…|Graph…
На этом кадре ключ кости уже есть|This frame already has a bone key
Выберите ключ кости на таймлайне|Select a bone key on the timeline
Ключей кости в этом направлении нет|No bone keys in this direction
Группа: Вращение, Качание и Ось растяжения работают у самой группы; остальные эффекты недоступны - цепочки различаются или есть неподдерживаемые слои, ключи, обтравка или блокировка|Group: Spin, Swing and Stretch Axis work on the group itself; other effects are unavailable - the chains differ or there are unsupported layers, keys, clipping or locks
Группа: Вращение, Качание и Ось растяжения - у самой группы (вокруг её пивота, ключи на строке группы); остальные эффекты - на вложенных слоях|Group: Spin, Swing and Stretch Axis apply to the group itself (around its pivot, keys on the group row); other effects go to the nested layers
✕ Снять выделение|✕ Deselect
Имя кости|Bone name
Например: Предплечье|For example: Forearm
Переименовать кость|Rename bone
Сцены|Scenes
Сцена|Scene
Вне сцен|Outside scenes
Сцены делят общий таймлайн на части: переход, Play и экспорт по сцене. Удаление сцены не удаляет кадры и ключи.|Scenes split the shared timeline into parts: jump, Play and export per scene. Deleting a scene keeps its frames and keys.
Сцен пока нет: «+ Новая сцена» сделает текущий таймлайн первой сценой.|No scenes yet: “+ New scene” turns the current timeline into the first scene.
Имя сцены|Scene name
{} – {} · {} кадров|{} – {} · {} frames
Переименовать сцену|Rename scene
Удалить сцену|Delete scene
+ Новая сцена|+ New scene
Разрезать на плейхеде|Split at playhead
◀ Предыдущая|◀ Previous
Следующая ▶|Next ▶
Play только в текущей сцене|Play only the current scene
Экспорт только текущей сцены|Export only the current scene
Только сцена|Only scene
Слишком много сцен|Too many scenes
Проект достиг максимальной длительности|The project has reached its maximum length
Сцена добавлена в конец таймлайна|Scene added at the end of the timeline
Поставьте плейхед внутрь сцены, не на её первый кадр|Put the playhead inside a scene, not on its first frame
Сцена разрезана на плейхеде|Scene split at the playhead
Сцена удалена, кадры остались на таймлайне|Scene deleted, its frames stay on the timeline
Сцен в этом направлении нет|No scenes in this direction
Нельзя: экземпляр символа не может лежать внутри своего определения|Not allowed: a symbol instance cannot be inside its own definition
Слой перенесён в группу и получил её эффекты|Layer moved into the group and received its effects
Расширить клип|Extend clip
Весь таймлайн|Whole timeline
Управление сценами…|Manage scenes…
Открыта сцена: Play, переходы и экспорт - в её границах|Scene opened: Play, navigation and export stay inside it
Показан весь таймлайн|Showing the whole timeline
Режим ключей: показаны только слои с ключами|Key mode: only layers with keys are shown
Режим ключей выключен|Key mode off
Ключей в этом направлении нет|No keys in this direction
На этом кадре ключей нет|No keys on this frame
Ключей нет|No keys
Все привязки сняты|All links removed
Клип уже занимает всю сцену|The clip already fills the scene
Клип расширен до конца сцены|Clip extended to the end of the scene
Клип расширен до конца проекта|Clip extended to the end of the project
Слоёв с ключами: {}|Layers with keys: {}
◀ Ключ|◀ Key
Ключ ▶|Key ▶
Ключи кадра|Frame keys
Все ключи|All keys
Все слои|All layers
Привязанный слой повторяет сдвиг, поворот и масштаб родителя поверх своей трансформации; группы тоже передают трансформацию вложенным слоям.|A linked layer repeats its parent's move, rotation and scale on top of its own transform; groups also pass their transform to nested layers.
Выбран слой|Selected layer
нет|none
Выбрать…|Choose…
Цепочка привязок|Link chain
Ведёт слоёв|Drives layers
Выберите слой, чтобы назначить ему родителя.|Select a layer to assign its parent.
Все привязки|All links
Привязок пока нет.|No links yet.
Отвязать всё|Unlink all
Копия настроек сохранена|Settings backup saved
Не удалось сохранить копию настроек|Could not save the settings backup
Настройки восстановлены из копии|Settings restored from the backup
Это не файл настроек VibeToon|This is not a VibeToon settings file
Настройки отображения сброшены|Display settings reset
«+ Изображение» сразу создаёт символ: картинка - определение, на холсте - экземпляр|“+ Image” creates a symbol right away: the picture is the definition, the canvas gets an instance
Секвенция обрезана до {} кадров (больше за раз не импортируется)|Sequence trimmed to {} frames (more cannot be imported at once)
Секвенция ({} кадров) импортирована как символ «Символ {}»|Sequence ({} frames) imported as symbol “Symbol {}”
Секвенция импортирована: {} кадров. Проект продлён до конца секвенции|Sequence imported: {} frames. Project extended to the end of the sequence
Секвенция импортирована: {} кадров|Sequence imported: {} frames
Не удалось импортировать секвенцию|Could not import the sequence
Секвенция картинок|Image sequence
Секвенция картинок (покадровый слой)|Image sequence (frame-by-frame layer)
Секвенция картинок как символ|Image sequence as symbol
PSD проекта уже разложен на слои; вставка другого PSD из библиотеки - в разработке|The project PSD is already split into layers; inserting another PSD from the library is coming soon
Не удалось вставить ассет|Could not insert the asset
Файл ассета не найден|Asset file not found
Пока пусто: импортированные картинки, видео, аудио и рисунки слоёв появятся здесь|Empty for now: imported images, videos, audio and layer drawings will appear here
Картинки|Images
Без звука|Mute
В этом видео нет звуковой дорожки|This video has no audio track
Звук слоя выключен|Layer sound off
Звук слоя включён|Layer sound on
Ключей: {}. Громкость меняется линейно между ключами; до первого и после последнего держится. Работает при воспроизведении, прослушивании линейки и в WAV (у видео - его звуковая дорожка). В MP4 звука пока нет.|Keys: {}. Volume changes linearly between keys; it holds before the first and after the last. Works in playback, ruler scrubbing and WAV (for video - its own audio track). MP4 has no audio yet.
Список ключей|Key list
Всем ключам…|All keys…
Дорожек на кадре|Tracks on this frame
Своя кривая|Custom curve
Только деформации|Deformers only
У этого слоя пока нет ключей|This layer has no keys yet
Удалить ключ|Delete key
Интерполяция всем ключам: {}|Interpolation applied to all keys: {}
Интерполяция ключа действует до следующего ключа; ключ слоя задаёт её всем его дорожкам на этом кадре (трансформация и деформации). Тап по строке - перейти к ключу.|A key's interpolation lasts until the next key; a layer key sets it for all of the layer's tracks on that frame (transform and deformers). Tap a row to go to the key.
Отражение только вида холста; экспорт не меняется|Flips the canvas view only; export is unchanged
Ключей: {}|Keys: {}
Видео {}×{}, {} кадров, со звуком (AAC, стерео 44,1 кГц)|Video {}×{}, {} frames, with sound (AAC, stereo 44.1 kHz)
Все дорожки проекта (и звук видео-слоёв) сводятся в один WAV (стерео 44,1 кГц) на всю длительность проекта или сцены. Дорожки «Без звука» пропускаются.|All project tracks (and the sound of video layers) are mixed into one WAV (stereo 44.1 kHz) for the whole project or scene. Muted tracks are skipped.
Звук|Sound
Звук в видео|Sound in video
Звук…|Sound…
Звук добавить не удалось - видео сохранено без звука|Could not add sound - the video was saved without sound
Со звуком: AAC, стерео 44,1 кГц|With sound: AAC, stereo 44.1 kHz
Кодирование и сведение звука: {}%|Mixing and encoding sound: {}%
Картинки при импорте уменьшаются до длинной стороны холста (512-2048 px): меньше памяти и файлов проекта; видео не меняется|Imported images are downscaled to the canvas's long side (512-2048 px): less memory and smaller project files; videos are unchanged
Панель инструмента показана|Tool panel shown
Панель инструмента скрыта: тап по нему ещё раз вернёт её|Tool panel hidden: tap the tool again to bring it back
Ключей: {}. Громкость меняется линейно между ключами; до первого и после последнего держится. Работает при воспроизведении, прослушивании линейки, в WAV и в звуке MP4 (у видео - его звуковая дорожка).|Keys: {}. Volume changes linearly between keys; it holds before the first and after the last. Works in playback, ruler scrubbing, WAV and MP4 sound (for video - its own audio track).
Файл не похож на проект VibeToon: нужен .tsproj, .zip с project.json, project.json или PSD|The file does not look like a VibeToon project: use .tsproj, a .zip with project.json, project.json or a PSD
Проект создан в более новой версии VibeToon: обновите приложение и повторите импорт|The project was created in a newer version of VibeToon: update the app and import again
Файл проекта повреждён или обрезан: project.json не читается|The project file is damaged or truncated: project.json cannot be read
Архив слишком большой или содержит слишком много файлов|The archive is too large or contains too many files
Недостаточно места на устройстве для импорта|Not enough storage space on the device to import
Не удалось прочитать выбранный файл|Could not read the selected file
Импорт проекта…|Importing project…
Файл распаковывается и проверяется. Существующие проекты не меняются.|The file is being unpacked and checked. Existing projects are not changed.
Проект с таким именем уже есть - импортированный назван по-другому, ваш проект не изменён.|A project with this name already exists - the imported one got a different name, your project is unchanged.
Все файлы проекта на месте.|All project files are in place.
Не найдено файлов: {}. Эти слои будут пустыми; данные (ключи, кости, эффекты) сохранены.|Files not found: {}. These layers will be empty; their data (keys, bones, effects) is kept.
Добавлено шрифтов: {}|Fonts added: {}
Нет шрифтов: {} - текст покажется шрифтом по умолчанию|Missing fonts: {} - the text will use the default font
Отменить импорт - удалить этот проект; остальные проекты не затрагиваются.|Undo import - delete this project; other projects are not affected.
Открыть|Open
Отменить импорт|Undo import
Импорт не удался|Import failed
Существующие проекты не изменены.|Existing projects were not changed.
Выбрать другой файл|Choose another file
PSD откроется в новом проекте: слои загружаются|The PSD opens in a new project: loading layers
Импорт отменён: проект удалён|Import undone: the project was deleted
Звук выключен - видео без звука|Sound is off - the video will be silent
Звуковых дорожек в видео: {}|Sound tracks in the video: {}
Все звуковые дорожки «Без звука» - видео без звука|All sound tracks are muted - the video will be silent
Звук не попадает в экспортируемый отрезок - видео без звука|The sound is outside the exported range - the video will be silent
Громкость звука на нуле - видео без звука|Sound volume is at zero - the video will be silent
Файл звука не найден в проекте - видео без звука|The sound file is missing from the project - the video will be silent
Звук не удалось подготовить (файл не декодируется) - видео сохранено без звука|Could not prepare the sound (the file cannot be decoded) - the video was saved without sound
Сборка {}|Build {}
Края клипа тянутся пальцем на таймлайне, выбранный клип можно перетащить за середину. Скорость, реверс и Цикл работают для звука и видео; Цикл повторяет клип до конца проекта или сцены. Скорость и Цикл меняют и время ключей анимации слоя.|Drag clip edges on the timeline; drag the middle to move the selected clip. Speed, reverse and Loop work for sound and video; Loop repeats the clip until the end of the project or scene. Speed and Loop also change the timing of the layer's animation keys.
GIF обрезан до {} кадров (больше за раз не импортируется)|GIF trimmed to {} frames (more cannot be imported at once)
GIF ({} кадров) импортирован как символ «Символ {}»: крутится по кругу|GIF ({} frames) imported as symbol “Symbol {}”: it plays in a loop
GIF без анимации импортирован как картинка|A GIF without animation was imported as an image
GIF импортирован: {} кадров. Проект продлён до конца GIF|GIF imported: {} frames. Project extended to the end of the GIF
GIF импортирован: {} кадров|GIF imported: {} frames
GIF не прочитан: файл повреждён или слишком большой|Could not read the GIF: the file is damaged or too large
Не удалось импортировать GIF|Could not import the GIF
В GIF нет кадров|The GIF has no frames
Новый PSD: замок слоя (пиксели, положение, весь слой) - замок, замок прозрачности - «Замок прозрачности»; уже открытые проекты не меняются|New PSD: a layer lock (pixels, position, whole layer) becomes a lock, a transparency lock becomes “Alpha lock”; projects already open are not changed
Выкл.: текстовые слои нового PSD становятся редактируемым текстом (текст, размер, цвет, выравнивание; шрифт по умолчанию, поверх слоёв PSD)|Off: text layers of a new PSD become editable text (text, size, color, alignment; default font, above the PSD layers)
Текстовые слои PSD стали редактируемым текстом: {}; остались картинкой: {}|PSD text layers became editable text: {}; kept as images: {}
Текстовые слои PSD стали редактируемым текстом: {}; перенесено замков: {}|PSD text layers became editable text: {}; locks imported: {}
Текстовые слои PSD стали редактируемым текстом: {}|PSD text layers became editable text: {}
Перенесено замков слоёв PSD: {}|PSD layer locks imported: {}
Выбран слой-картинка: «+ Изображение» вписывает картинку в его рисунок на плейхеде (пропорции, по центру) вместо нового слоя; Undo возвращает рисунок|With an image layer selected, “+ Image” fits the picture into its drawing at the playhead (keeping proportions, centered) instead of adding a new layer; Undo restores the drawing
Картинка вставлена в рисунок «{}» на кадре {}|Picture inserted into the drawing “{}” at frame {}
Слой изменился во время вставки: картинка не вставлена|The layer changed during insertion: the picture was not inserted
Не удалось прочитать рисунок слоя|Could not read the layer drawing
Не удалось вставить картинку в рисунок|Could not insert the picture into the drawing
PNG не записан|PNG was not written
Объединить|Union
Вычесть|Subtract
Пересечь|Intersect
Исключить|Exclude
Разобрать|Release
Фигуры объединены|Shapes united
Выбранная фигура вычтена из фигуры под ней|The selected shape was subtracted from the shape below it
Осталось пересечение фигур|Only the overlap of the shapes remains
Осталось то, что не перекрывается|Only the non-overlapping parts remain
Под выбранной фигурой нет другой фигуры: операция берёт выбранную и предыдущую нарисованную|There is no shape below the selected one: the operation uses the selected shape and the one drawn before it
Линии и ломаные не участвуют в булевых операциях: нужны замкнутые фигуры|Lines and open polylines can’t be used in boolean operations: closed shapes are needed
Разобрать можно только фигуру булевой операции|Only a boolean operation shape can be released
Фигура разобрана на две|The shape was released into two shapes
Узлы фигуры булевой операции можно двигать; чтобы удалить узел, сначала нажмите «Разобрать»|Nodes of a boolean operation shape can be moved; to delete a node, tap “Release” first
Сгладить узел|Smooth node
Острый угол|Corner
Сгладить контур|Smooth path
У фигуры булевой операции ручки не правятся: сначала нажмите «Разобрать»|Handles of a boolean operation shape can’t be edited: tap “Release” first
Ручки кривых есть только у контуров пера; у линии, прямоугольника, эллипса и фигур их нет|Only pen paths have curve handles; lines, rectangles, ellipses and preset shapes don’t
У узла уже нет ручек|This node has no handles
Узел нельзя сгладить: нужен соседний узел в другом месте|The node can’t be smoothed: it needs a neighboring node at a different position
Узел сглажен: потяните ручку, чтобы изменить изгиб|Node smoothed: drag a handle to change the curve
Узел стал углом|The node is now a corner
Контур сглажен|Path smoothed
Перо: тапами ставьте точки на векторном слое, протяжка от новой точки вытягивает ручки кривой, «Готово» завершает контур, тап по первой точке замыкает|Pen: tap to place points on a vector layer, drag from a new point to pull out curve handles, “Done” finishes the outline, tapping the first point closes it
Независимые ручки|Independent handles
У узла нет ручек: сначала «Сгладить узел» или вытяните ручки пером|The node has no handles: tap “Smooth node” first or pull handles out with the pen
Ручки узла независимы: каждая двигается отдельно|The node’s handles are independent: each moves on its own
Ручки узла связаны: вторая снова напротив первой|The node’s handles are linked: the second one is opposite the first again
При редактировании символа слои главной сцены видны полупрозрачно вокруг него, выровненные по экземпляру; не выбираются и не экспортируются|While editing a symbol, main scene layers are shown semi-transparent around it, aligned to the instance; they can’t be selected and aren’t exported
Насколько видна главная сцена вокруг открытого символа (5-100%)|How visible the main scene is around the open symbol (5–100%)
Видео как символ|Video as Symbol
Видео обрезано до {} кадров (больше за раз не импортируется)|Video trimmed to {} frames (more cannot be imported at once)
Видео ({} кадров) импортировано как символ «Символ {}»: крутится по кругу|Video ({} frames) imported as symbol “Symbol {}”: it plays in a loop
{}. Звук - отдельная дорожка|{}. The sound is on a separate track
{}. Проект продлён до конца видео|{}. Project extended to the end of the video
В файле нет видео|The file contains no video
Не удалось получить кадры видео|Could not read the video frames
Не удалось импортировать видео|Could not import the video
PSD проекта уже разложен на слои: выберите другой PSD или «+ → PSD в текущий проект»|The project PSD is already split into layers: pick another PSD or “+ → PSD into current project”
Это не PSD-файл|This is not a PSD file
Не удалось вставить PSD|Could not insert the PSD
Файл PSD не найден|PSD file not found
Не удалось прочитать PSD|Could not read the PSD
В PSD нет слоёв с пикселями|The PSD has no layers with pixels
В PSD нет видимых слоёв с пикселями|The PSD has no visible layers with pixels
PSD «{}» вставлен: слоёв {}|PSD “{}” inserted: {} layers
PSD «{}» вставлен одним слоем|PSD “{}” inserted as a single layer
PSD «{}» вставлен как покадровый слой: кадров {} (больше за раз не импортируется)|PSD “{}” inserted as a frame-by-frame layer: {} frames (more cannot be imported at once)
PSD «{}» вставлен как покадровый слой: кадров {}|PSD “{}” inserted as a frame-by-frame layer: {} frames
Режим импорта PSD|PSD Import Mode
Для PSD, вставленного в текущий проект (+ → «PSD в текущий проект» или библиотека). PSD нового проекта всегда раскладывается слоями как в файле|For a PSD inserted into the current project (+ → “PSD into current project” or the library). A new project’s PSD is always split into layers as in the file
Слои как в файле|Layers as in file
Одним слоем|Single layer
PSD в текущий проект|PSD into current project
Не удалось сохранить папки библиотеки|Could not save library folders
Удалить папку (файлы останутся)|Delete folder (files stay)
+ Папка|+ Folder
Долгое нажатие на папку - переименовать или удалить; на файл - переложить|Long-press a folder to rename or delete it; long-press a file to move it
Долгое нажатие на файл - положить в папку|Long-press a file to put it into a folder
Папка пуста: долгое нажатие на файл в другой папке кладёт его сюда|The folder is empty: long-press a file in another folder to put it here
Переименовать папку|Rename folder
Пустое название или такая папка уже есть|Empty name, or such a folder already exists
Сначала создайте папку: «+ Папка»|Create a folder first: “+ Folder”
Убрать из папки|Remove from folder
Холст и переход сцены|Scene canvas and transition
Холст и переход|Canvas and transition
свой фон|own background
своих слоёв|own layers
+ Сцена с чистым холстом|+ Scene with a clean canvas
Переход в сцену|Transition into the scene
У первой сцены нет перехода: он идёт из предыдущей сцены.|The first scene has no transition: a transition comes from the previous scene.
Между этой и предыдущей сценой есть промежуток: переход возможен только у соседних сцен.|There is a gap between this scene and the previous one: a transition is possible only between adjacent scenes.
Без перехода|Cut
Растворение|Dissolve
Через чёрный|Through black
Через белый|Through white
Сдвиг влево|Push left
{} кадров · {}|{} frames · {}
Переход занимает поровну последние кадры предыдущей сцены и первые кадры этой. Растворение и сдвиг меняют только свои слои сцен; через чёрный/белый - весь кадр.|The transition takes the last frames of the previous scene and the first frames of this one in equal parts. Dissolve and push change only the scenes’ own layers; through black/white changes the whole frame.
Фон сцены|Scene background
Как у проекта|Same as project
Слои сцены|Scene layers
Галочка - слой виден в этой сцене. Снятая галочка у общего слоя делает его своим для остальных сцен. Свои слои других сцен здесь скрыты.|Checked: the layer is visible in this scene. Unchecking a shared layer makes it the own layer of the other scenes. Other scenes’ own layers are hidden here.
В проекте пока нет слоёв.|The project has no layers yet.
во всех сценах|in all scenes
Во всех сценах|In all scenes
сцен|scenes
Слой должен остаться хотя бы в одной сцене: используйте глаз в панели слоёв|A layer must stay in at least one scene: use the eye in the Layers panel
Сцена с чистым холстом: новые слои в ней можно сделать своими в «Холст и переход»|Scene with a clean canvas: new layers in it can be made its own in “Canvas and transition”
Наверх группы|To top of group
Вниз группы|To bottom of group
Слой уже наверху группы|The layer is already at the top of the group
Слой уже внизу группы|The layer is already at the bottom of the group
Слой перенесён наверх группы|Layer moved to the top of the group
Слой перенесён вниз группы|Layer moved to the bottom of the group
Группа создана: слоёв {} (PSD и картинки вперемешку)|Group created: {} layers (PSD and images mixed)
Маска по слою|Mask to Layer
Выкл|Off
Вкл|On
Контекст GL потерян, пока приложение было свёрнуто - экспорт прерван|The GL context was lost while the app was in the background - export interrupted
Ошибка экспорта|Export error
Пустой отрезок|Empty range
Кодек не открыт|The codec is not open
Некорректный размер видео|Invalid video size
Последовательность кадров|Frame sequence
Проект ToonSquid (.tsproj) не читается напрямую: экспортируйте его в ToonSquid в PSD, GIF, видео или последовательность PNG (ZIP) и импортируйте этот файл|ToonSquid projects (.tsproj) can't be read directly: export the project from ToonSquid as PSD, GIF, video or a PNG sequence (ZIP) and import that file
Формат не распознан. Поддерживаются: .tsproj/.zip VibeToon, PSD, Procreate, Lottie (.json/.lottie), OpenRaster (.ora), Krita (.kra), SVG и ZIP с кадрами PNG/JPEG|Unrecognized format. Supported: VibeToon .tsproj/.zip, PSD, Procreate, Lottie (.json/.lottie), OpenRaster (.ora), Krita (.kra), SVG and ZIP with PNG/JPEG frames
В файле нет слоёв с пикселями|The file has no layers with pixels
Анимация контуров фигур не переносится (взята первая форма)|Shape path animation is not imported (the first shape is used)
Скругление звёзд и многоугольников не переносится|Star and polygon roundness is not imported
Анимация групп внутри слоя-фигуры не переносится (взято первое положение)|Group animation inside a shape layer is not imported (the first position is used)
Перекос (skew) не переносится|Skew is not imported
Градиенты заменены сплошным цветом|Gradients replaced with a solid color
Анимация цвета и прозрачности заливок не переносится|Fill color and opacity animation is not imported
Анимация толщины обводки не переносится|Stroke width animation is not imported
Пунктир обводки не переносится|Dashed strokes are not imported
Trim Paths не переносится|Trim Paths is not imported
Repeater не переносится|Repeater is not imported
Merge Paths не переносится|Merge Paths is not imported
Round Corners не переносится|Round Corners is not imported
Эффекты фигур ({}) не переносятся|Shape effects ({}) are not imported
В файле .lottie несколько анимаций - импортирована первая|The .lottie file has several animations - the first one was imported
Композиция {}×{} уменьшена до {}×{}|Composition {}×{} scaled down to {}×{}
Частота кадров {} округлена до {}|Frame rate {} rounded to {}
Длительность обрезана до {} кадров|Duration trimmed to {} frames
Слишком глубокая вложенность композиций|Compositions are nested too deeply
Слои Lottie типа {} не переносятся|Lottie layers of type {} are not imported
3D-слои импортированы как 2D|3D layers imported as 2D
Time Remap не переносится|Time Remap is not imported
Auto-Orient не переносится|Auto-Orient is not imported
Маски слоёв Lottie не переносятся|Lottie layer masks are not imported
Эффекты слоёв Lottie не переносятся|Lottie layer effects are not imported
Track Matte не переносится: слой-подложка скрыт|Track Matte is not imported: the matte layer is hidden
Не найдена вложенная композиция «{}»|Nested composition "{}" not found
Выражения (expressions) не переносятся|Expressions are not imported
Импортировано слоёв: {} (больше за раз не импортируется)|Layers imported: {} (the maximum per import)
Не найдена картинка слоя «{}»|Image for layer "{}" not found
Некоторые режимы наложения заменены на Normal|Some blend modes replaced with Normal
Шрифты текста Lottie заменены шрифтом по умолчанию|Lottie text fonts replaced with the default font
Текстовые элементы OpenRaster не переносятся|OpenRaster text elements are not imported
Режимы наложения заменены на Normal: {}|Blend modes replaced with Normal: {}
Холст {}×{} вписан в {}×{}|Canvas {}×{} fitted into {}×{}
В файле Krita нет сведённой картинки (mergedimage.png): сохраните его в Krita в PSD или ORA|The Krita file has no merged image (mergedimage.png): save it in Krita as PSD or ORA
Krita: слои хранятся во внутреннем формате - импортирована сведённая картинка. Для отдельных слоёв сохраните файл в Krita как PSD или ORA|Krita: layers are stored in an internal format - the merged image was imported. For separate layers, save the file in Krita as PSD or ORA
Импортировано кадров: {} из {}|Frames imported: {} of {}
Кадры разного размера растянуты до {}×{}|Frames of different sizes stretched to {}×{}
Кадры по порядку имён файлов, по одному кадру проекта ({} fps)|Frames in file name order, one project frame each ({} fps)
Холст {}×{} уменьшен до {}×{}|Canvas {}×{} scaled down to {}×{}
Animation Assist: кадры сведены (режимы наложения внутри кадра - как Normal), настройки кальки и удержания кадров не переносятся|Animation Assist: frames are flattened (blend modes inside a frame act as Normal); onion skin and frame hold settings are not imported
Текстовые слои импортированы картинками: {}|Text layers imported as images: {}
Маски слоёв запечены в прозрачность|Layer masks baked into transparency
Импортировано из: {}|Imported from: {}
Не перенесено или упрощено:|Not imported or simplified:
Файл другого приложения повреждён или в неподдерживаемой версии формата|The file from another app is damaged or uses an unsupported format version
Файл не похож на проект: нужен .tsproj, .zip с project.json, project.json, PSD, Procreate, Lottie, OpenRaster, Krita или SVG|The file doesn't look like a project: use .tsproj, .zip with project.json, project.json, PSD, Procreate, Lottie, OpenRaster, Krita or SVG
Проект Rough Animator не читается напрямую: экспортируйте анимацию в Rough Animator как последовательность PNG (ZIP), GIF или видео и импортируйте этот файл|Rough Animator projects can't be read directly: export the animation from Rough Animator as a PNG sequence (ZIP), GIF or video and import that file
Не хватает памяти GPU: часть слоёв временно показана без обновления. Скройте лишние слои - показ восстановится сам|Not enough GPU memory: some layers are temporarily shown without updates. Hide unneeded layers - display will recover by itself
Картинка слоя больше предела GPU: слой показан без обновления. Уменьшите её размер|The layer image exceeds the GPU limit: the layer is shown without updates. Reduce its size
Не хватило памяти GPU: часть картинок слоёв в файле могла не обновиться ({})|Not enough GPU memory: some layer images in the file may not have updated ({})
нет аудиодорожки|no audio track
Аудио не содержит доступных сэмплов|The audio has no usable samples
каналов больше двух|more than two channels
Нужен файл шрифта TTF или OTF|A TTF or OTF font file is required
Не удалось открыть файл|Could not open the file
Не удалось прочитать шрифт|Could not read the font
Не удалось прочитать изображение|Could not read the image
Не удалось декодировать изображение|Could not decode the image
Не удалось получить кадр видео|Could not get a video frame
Пустой звук|Empty audio
Кодек звука не выдал данных|The audio codec produced no data
Пустой файл после сборки|Empty file after muxing
Кодек звука завис|The audio codec stalled
Кодек звука не сообщил формат|The audio codec did not report its format
В видео нет дорожки картинки|The video has no picture track
Не удалось сохранить проект|Could not save the project
{} (копия)|{} (copy)
{} копия|{} copy
{} (звук)|{} (audio)
Кадр|Frame
кадр {}|frame {}
Проект|Project
Слой|Layer
Back (перелёт)|Back (overshoot)
Запуск кодека в фазе {}|Codec started in phase {}
Кадр {} вне очереди (ожидается {}, фаза {})|Frame {} out of order (expected {}, phase {})
Завершение до последнего кадра ({}/{})|Finished before the last frame ({}/{})
Без зерна|No grain
Скринтон|Screentone
Бумага|Paper
Горизонтальные линии|Horizontal lines
Вертикальные линии|Vertical lines
Обрыв последовательности юникода|Truncated Unicode escape
Неверная последовательность юникода|Invalid Unicode escape
Неверное экранирование: {}|Invalid escape: {}
Файл GIF обрезан|The GIF file is truncated
Это не GIF|This is not a GIF
Слишком большой GIF: {}×{}|GIF is too large: {}×{}
Опорные точки требуют формат версии 5|Pivot points require format version 5
Некорректные опорные точки|Invalid pivot points
Некорректный id пивота|Invalid pivot id
Некорректная опорная точка|Invalid pivot point
Некорректная координата пивота|Invalid pivot coordinate
Прозрачный|Transparent
Белый|White
Чёрный|Black
Серый|Gray
GL-контекст потерян|GL context lost
Нет совместимого кодека H.264|No compatible H.264 codec
Кодек не предоставляет YUV Image|The codec does not provide a YUV Image
Очищено: кэш {}, лишних файлов {} ({})|Cleaned up: cache {}, orphaned files {} ({})
Не удалось импортировать|Import failed
{}. Звук - отдельная дорожка. Проект продлён до конца видео|{}. The sound is on a separate track. Project extended to the end of the video
Текст добавляется через addText|Text is added via addText
Камера добавляется через addCameraLayer|Camera is added via addCameraLayer
Transform Layer создаётся через addNullLayer|Transform Layer is created via addNullLayer
Группа создаётся через groupSelected|Group is created via groupSelected
Символ создаётся через createSymbol|Symbol is created via createSymbol
Не удалось сохранить рисунок|Could not save the drawing
Ключи времени очищены: символ держит первый кадр|Time keys cleared: the symbol holds its first frame
Пивот X|Pivot X
Пивот Y|Pivot Y
{}  (свой)|{}  (custom)
{} с|{} s
Поток|Flow
Перспектива для группы: нажмите «Включить для группы»|Perspective for group: tap “Enable for group”
Warp для группы: нажмите «Включить для группы»|Warp for group: tap “Enable for group”
Плавные анимации интерфейса|Smooth UI Animations
Панели и окна появляются плавно; учитывается «Масштаб длительности анимации» Android (0 - без анимации)|Panels and windows appear smoothly; follows Android's “Animator duration scale” (0 turns animations off)
На устройстве нет кодировщика видео для этого размера|The device has no video encoder for this size
HEVC на этом устройстве не берёт {}×{}: видео будет в H.264|HEVC on this device cannot encode {}×{}: the video will be H.264
На устройстве нет кодировщика HEVC: видео будет в H.264|The device has no HEVC encoder: the video will be H.264
Устройство не кодирует {}×{} ({}): видео будет {}×{}|The device cannot encode {}×{} ({}): the video will be {}×{}
Кодировщик заявляет до {} fps при {}×{}: файл записан с {} fps, но слабые устройства могут показывать его неплавно|The encoder declares up to {} fps at {}×{}: the file is written at {} fps, but weaker devices may play it unevenly
Некорректная частота кадров|Invalid frame rate
Некорректная частота звука|Invalid audio sample rate
MOV уже закрыт|The MOV file is already closed
Кадр MOV должен быть PNG|A MOV frame must be a PNG
MOV создан без звука|The MOV file was created without audio
В MOV нет ни одного кадра|The MOV file has no frames
Нет совместимого кодека HEVC для {}×{}|No compatible HEVC codec for {}×{}
Нет совместимого кодека H.264 для {}×{}|No compatible H.264 codec for {}×{}
Со звуком: PCM 16 бит, стерео|With sound: PCM 16-bit, stereo
MOV с альфа-каналом (PNG без потерь): откройте в After Effects, Premiere, Final Cut или DaVinci Resolve|MOV with alpha channel (lossless PNG): open it in After Effects, Premiere, Final Cut or DaVinci Resolve
Не удалось записать MOV|Could not write the MOV file
Кодек: {}, {}×{}, {} fps|Codec: {}, {}×{}, {} fps
MOV (альфа)|MOV (alpha)
{} fps (проект)|{} fps (project)
Видео QuickTime с альфа-каналом: кадры PNG без потерь, звук PCM. Открывается в After Effects, Premiere, Final Cut и DaVinci Resolve. ProRes 4444 Android не кодирует, файл крупнее MP4.|QuickTime video with alpha channel: lossless PNG frames, PCM sound. Opens in After Effects, Premiere, Final Cut and DaVinci Resolve. Android cannot encode ProRes 4444, so the file is larger than MP4.
MOV {}×{}, {} кадров|MOV {}×{}, {} frames
4K в MOV: каждый кадр - PNG в несколько мегабайт, экспорт долгий и файл большой|4K in MOV: each frame is a PNG of several megabytes, export is slow and the file is large
GIF показывает не больше {} fps: кадры проекта прорежены|GIF shows at most {} fps: project frames are thinned out
Настройки видео: кодек, разрешение и FPS|Video settings: codec, resolution and FPS
На устройстве нет кодировщика HEVC: доступен только H.264|The device has no HEVC encoder: only H.264 is available
HEVC: файл примерно вдвое меньше при том же качестве, но старые телефоны и Windows без расширения его могут не открыть|HEVC: the file is about half the size at the same quality, but old phones and Windows without the extension may not open it
Своя частота (1-120 fps)|Custom frame rate (1-120 fps)
Экран показывает до {} кадров в секунду: при просмотре часть кадров пропускается, в экспорт попадают все|The screen shows up to {} frames per second: some frames are skipped during playback, export keeps all of them
Трансформ: углы и стороны меняют размер, наклон или искажение; внутри рамки - перенос, кружок над рамкой (или снаружи) - поворот; «Применить» переносит пиксели|Transform: corners and sides change size, skew or distortion; drag inside the box to move, the circle above the box (or outside) to rotate; Apply moves the pixels
Недопустимые значения трансформации|Invalid transform values
Рамка вырождена, перекручена или слишком мала/велика: исправьте её или отмените|The box is degenerate, twisted or too small/large: fix it or cancel
Свободно|Free
Наклон|Skew
Пропорционально|Proportional
Центр|Center
Левый верхний угол|Top-left corner
Верхний край|Top edge
Правый верхний угол|Top-right corner
Левый край|Left edge
Правый край|Right edge
Левый нижний угол|Bottom-left corner
Нижний край|Bottom edge
Правый нижний угол|Bottom-right corner
Числа…|Numbers…
Новое выделение|New selection
Добавить к выделению|Add to selection
Вычесть из выделения|Subtract from selection
Пересечь с выделением|Intersect with selection
Выделить всё|Select all
Расширить на 2 px|Expand by 2 px
Сузить на 2 px|Contract by 2 px
Направляющие|Guides
Без направляющих|No guides
Изометрическая сетка|Isometric grid
Перспектива: 1 точка|Perspective: 1 point
Перспектива: 2 точки|Perspective: 2 points
Перспектива: 3 точки|Perspective: 3 points
Эллипс и круг|Ellipse and circle
Без симметрии|No symmetry
Симметрия: вертикальная ось|Symmetry: vertical axis
Симметрия: горизонтальная ось|Symmetry: horizontal axis
Симметрия: обе оси|Symmetry: both axes
Симметрия: радиальная|Symmetry: radial
Править направляющие|Edit guides
Притяжение|Snapping
Лучи|Rays
Сбросить направляющие|Reset guides
Трансформация числами|Numeric transform
Значения применяются поверх рамки относительно опорной точки|Values are applied on top of the box relative to the pivot point
Ширина, %|Width, %
Высота, %|Height, %
Поворот, °|Rotation, °
Наклон по X, °|Skew X, °
Наклон по Y, °|Skew Y, °
Сдвиг по X, px|Offset X, px
Сдвиг по Y, px|Offset Y, px
Отразить по горизонтали|Flip horizontally
Отразить по вертикали|Flip vertically
Ширина и высота 1–800 %, наклон меньше 85°|Width and height 1–800 %, skew below 85°
Стилус|Stylus
Чувствительность стилуса|Stylus sensitivity
Кривая переводит нажим пера (по горизонтали) в нажим кисти (по вертикали): выше диагонали - мягче, ниже - жёстче. Действует на кисть и ластик|The curve maps pen pressure (horizontal) to brush pressure (vertical): above the diagonal is softer, below is firmer. Applies to the brush and the eraser
Очень мягкая|Very soft
Мягкая кривая|Soft curve
Линейная|Linear
Жёсткая кривая|Firm curve
Очень жёсткая|Very firm
График кривой нажима|Pressure curve graph
Перетащите узел; коснитесь пустого места - новый узел; двойное касание узла - удалить|Drag a node; tap an empty spot to add a node; double-tap a node to delete it
Проведите пером здесь, чтобы проверить нажим|Draw here with the pen to test pressure
Нажим пера: {} % → кисть: {} %|Pen pressure: {} % → brush: {} %
Палец или перо без датчика нажима рисуют с нажимом 100 %|A finger or a pen without a pressure sensor draws at 100 % pressure
Наклон пера: {}°|Pen tilt: {}°
Наклон пера: нет данных|Pen tilt: no data
Стабилизация: {}|Stabilization: {}
Стабилизация|Stabilization
1 - почти сырой штрих, 10 - сильное сглаживание для чистого лайнарта. При отпускании хвост линии догоняет перо, конец не теряется. Работает с кистью, ластиком, направляющими и симметрией|1 - nearly raw stroke, 10 - strong smoothing for clean lineart. On release the line tail catches up with the pen, so the ending is not lost. Works with the brush, eraser, guides and symmetry
Ластик на обратном конце пера|Eraser on the pen's back end
Показывать нажим при рисовании|Show pressure while drawing
Защита от ладони: вкладка «Жесты» → «Определение касаний»|Palm rejection: “Gestures” tab → “Touch Detection”
Сбросить настройки пера|Reset pen settings
Стаб.|Stab.
Внутреннее свечение|Inner Glow
Полутон|Halftone
Живая линия|Line Boil
Распространение|Spread
Интенсивность (альфа)|Intensity (alpha)
Режим|Mode
Инверсия (от центра)|Invert (from center)
Обычный|Normal
Экран (наложение)|Screen
Добавление|Add
Умножение|Multiply
Размер ячейки|Cell size
Сдвиг тона|Tone shift
Монохром|Monochrome
Монохром на белом|Monochrome on white
Цвета рисунка|Original colors
Масштаб шума|Noise scale
Частота дрожания, fps|Boil rate, fps
Тип шума|Noise type
Вариантов в цикле (0 - без повтора)|Variants per loop (0 - no repeat)
Детализация|Detail
Зерно|Seed
Дрожание текстуры|Texture jitter
Плавный|Smooth
Зернистый|Grainy
Волнистый|Wavy
Свечение внутри контура: не выходит за альфу рисунка|Glow inside the outline: never spills past the drawing's alpha
Полутон: точки в координатах холста, сетка не плывёт при сдвиге вида|Halftone: dots live in canvas coordinates, the grid stays put when the view moves
Живая линия: рисунок меняется с частотой дрожания, а не с fps проекта|Line Boil: the drawing changes at the boil rate, not at the project fps
Файл не похож на SVG: нет элемента <svg>|The file doesn't look like SVG: there is no <svg> element
SVG повреждён: ошибка в разметке XML|The SVG is damaged: XML markup error
В SVG нет фигур, которые можно перенести|The SVG has no shapes that can be imported
SVG слишком большой для импорта|The SVG is too large to import
Текст SVG не переносится: переведите текст в кривые в редакторе SVG|SVG text isn't imported: convert text to paths in your SVG editor
Встроенные картинки SVG не переносятся|Embedded SVG images aren't imported
Градиенты SVG заменены сплошным цветом|SVG gradients were replaced with a solid color
Узоры (pattern) SVG заменены серым цветом|SVG patterns were replaced with gray
Обтравочные контуры и маски SVG не применяются|SVG clipping paths and masks aren't applied
Фильтры SVG (размытие, тени) не переносятся|SVG filters (blur, shadows) aren't imported
Анимация SVG (SMIL) не переносится|SVG animation (SMIL) isn't imported
Маркеры линий (стрелки на концах) не переносятся|Line markers (arrowheads) aren't imported
Концы и углы обводки всегда скруглены|Stroke caps and joins are always round
Сложные CSS-селекторы SVG не поддерживаются|Complex SVG CSS selectors aren't supported
Сущности DOCTYPE в SVG не поддерживаются|DOCTYPE entities in SVG aren't supported
SVG очень сложный: перенесены первые {} фигур|The SVG is very complex: the first {} shapes were imported
Слишком много групп верхнего уровня: все фигуры в одном слое|Too many top-level groups: all shapes are in one layer
Выберите один слой (или группу с включённой перспективой)|Select one layer (or a group with perspective enabled)
Наклон вне допустимого диапазона (до ±75°) для этого слоя|Skew is out of range (up to ±75°) for this layer
Наклон слоя изменён (Отменить возвращает прежнюю форму)|Layer skew changed (Undo restores the previous shape)
Выберите векторный слой|Select a vector layer
В векторном слое нет фигур|The vector layer has no shapes
Сначала коснитесь узла фигуры (или выберите «Все фигуры слоя»)|Tap a shape node first (or choose “All layer shapes”)
Трансформ фигур: углы и стороны меняют размер, наклон или искажение; внутри рамки - перенос, снаружи - поворот; «Применить» сохраняет|Shape transform: corners and sides change size, skew or distortion; inside the box moves, outside rotates; “Apply” saves
Слой изменился: трансформация отменена|The layer changed: transform canceled
Фигуры нельзя так исказить: уменьшите искажение|The shapes can't be distorted this way: reduce the distortion
Фигуры трансформированы: прямоугольники, эллипсы и фигуры стали контурами, их узлы правятся пером|Shapes transformed: rectangles, ellipses and preset shapes became paths, edit their nodes with the Pen
SVG вставлен: слоёв: {}, фигур: {}|SVG inserted: layers: {}, shapes: {}
Трансформ фигур|Shape transform
Наклон/искажение фигуры|Skew/distort shape
Все фигуры слоя|All layer shapes
Наклон…|Skew…
Выпрямить|Straighten
Наклон слоя|Layer skew
Наклон хранится в углах перспективы: искажение углов и ключи анимации сохраняются|Skew is stored in the perspective corners: corner distortion and animation keys are kept
Наклон от −75° до 75°|Skew from −75° to 75°
Импорт SVG: что не перенесено|SVG import: what wasn't imported
Понятно|Got it
SVG в текущий проект (векторные слои)|SVG into current project (vector layers)
один раз, затем последний кадр|once, then the last frame
Без ключей времени:|Without time keys:
Один раз|Play Once
Hold (первый кадр)|Hold (first frame)
Цикл: внутренняя анимация символа повторяется по кругу.|Loop: the symbol's inner animation repeats over and over.
Один раз: анимация символа идёт с начала его плашки на таймлайне и замирает на последнем кадре - на холсте, при Play и в экспорте.|Play Once: the symbol's animation starts at the beginning of its timeline bar and stops on the last frame - on the canvas, during Play and in export.
Hold: символ стоит на первом кадре.|Hold: the symbol stays on its first frame.
Символ без ключей проиграется один раз и замрёт на последнем кадре|Without keys the symbol plays once and holds its last frame
Калька включена: долгое нажатие на кнопку - цвета, глубина и прозрачность до/после (нужен покадровый слой)|Onion skin on: long-press the button for before/after colors, depth and opacity (needs a frame-by-frame layer)
Рисунки до (предыдущие)|Drawings before (previous)
Рисунки после (следующие)|Drawings after (next)
Затухание: дальние рисунки бледнее|Falloff: farther drawings are fainter
Тонировать цветом (выкл. - исходные цвета рисунков)|Tint with color (off - original drawing colors)
Out of Pegs: призраки на своих местах|Out of Pegs: ghosts stay in place
Out of Pegs: соседние рисунки стоят там, где слой был на их кадрах (с ключами трансформации), и не едут вместе с текущим рисунком, пока его двигают или трансформируют. Выкл. - призраки повторяют текущее положение слоя.|Out of Pegs: neighboring drawings stay where the layer was on their own frames (with transform keys) and don't move with the current drawing while it is being moved or transformed. Off - ghosts follow the layer's current position.
Работает на слое-картинке с кадрами (кнопка «Добавить пустой кадр»). Настройки сохраняются в настройках приложения и в резервной копии настроек.|Works on an image layer with frames (the “Add empty frame” button). Settings are kept in the app settings and in the settings backup.
Глубина:|Depth:
Цвет:|Color:
Круг HSV|HSV wheel
Слой-путь (Path)|Path layer
Слой костей (Bones)|Bone layer (Bones)
Слой костей|Bone layer
Маска|Mask
Маска выкл.|Mask off
Маска (инверсия)|Mask (inverted)
На пути|On path
Слой-маска|Mask layer
Добавить маску слоя|Add layer mask
Удалить маску слоя|Delete layer mask
Маска из слоя выше|Mask from layer above
Править маску|Edit mask
К слою|Go to layer
Отцепить|Detach
По касательной|Along tangent
Полож.|Position
Прикрепить к пути…|Attach to path…
Нарисовать путь|Draw path
Дуга|Arc
Кости этого слоя|Bones of this layer
Костей в слое: {}|Bones in layer: {}
Собрать свободные кости ({})|Collect free bones ({})
На пути «{}»|On path “{}”
Маска слоя «{}»: сама не рисуется. Ластик скрывает слой, кисть возвращает (с инверсией - наоборот).|Mask of layer “{}”: it is never drawn itself. The eraser hides the layer, the brush brings it back (inverted - the other way round).
Слой-путь: не рисуется и не экспортируется. Прикрепите слои к пути в их свойствах; трансформация пути двигает их вместе с ним.|Path layer: it is not drawn or exported. Attach layers to the path in their properties; transforming the path moves them along with it.
Слой костей: хозяин скелета. Сдвиг, поворот и масштаб слоя двигают все его кости и привязанные к ним слои; глаз скрывает кости на холсте.|Bone layer: the owner of a skeleton. Moving, rotating and scaling the layer moves all its bones and the layers bound to them; the eye hides the bones on the canvas.
Слой пути и слой костей создаются из меню «＋»|Path and bone layers are created from the “＋” menu
Слой костей создан: в него перенесены кости проекта|Bone layer created: the project's bones were moved into it
Слой костей создан: режим «Кости» и «＋ Кость» рисуют кости этого слоя|Bone layer created: the “Bones” mode and “＋ Bone” draw bones of this layer
Свободных костей нет|There are no free bones
Свободные кости перенесены в слой костей|Free bones were moved into the bone layer
Слой-путь создан: нарисуйте путь пальцем или выберите готовый; слои прикрепляются в их свойствах|Path layer created: draw the path with a finger or pick a ready one; layers are attached in their properties
Сначала выберите слой-путь|Select a path layer first
Путь заменён|Path replaced
Проведите пальцем по холсту: новый путь заменит текущий|Swipe across the canvas: the new path replaces the current one
Рисование пути выключено|Path drawing off
Путь нарисован|Path drawn
Слишком короткий путь: проведите пальцем дальше|The path is too short: swipe farther
Этот слой нельзя прикрепить к пути|This layer can't be attached to a path
Нельзя: слой-путь привязан к этому слою|Not possible: the path layer is bound to this layer
Слой прикреплён к пути «{}»: двигайте «Положение на пути» и ставьте ключи|Layer attached to path “{}”: move “Position on path” and set keys
Слой отцеплен от пути|Layer detached from the path
Слой не может быть маской самого себя|A layer can't be its own mask
У этого слоя своя маска: он не может быть маской|This layer has its own mask: it can't be a mask
Слой-маска не может получить свою маску|A mask layer can't get its own mask
Этот слой уже маска другого слоя|This layer is already the mask of another layer
Слой не найден|Layer not found
Маска недоступна для этого слоя|A mask isn't available for this layer
У слоя уже есть маска|The layer already has a mask
Маска добавлена и выбрана: ластик скрывает слой, кисть возвращает|Mask added and selected: the eraser hides the layer, the brush brings it back
Не удалось создать маску|Could not create the mask
Над слоем нет подходящего слоя для маски|There is no suitable layer above for a mask
Слой «{}» стал маской: видно там, где он непрозрачный|Layer “{}” became a mask: visible where it is opaque
Маска отвязана: теперь это обычный слой|Mask unlinked: it is a regular layer now
Слой костей не дублируется: создайте новый и нарисуйте кости|A bone layer can't be duplicated: create a new one and draw bones
Миниатюры|Thumbnails
Список|List
Поиск слоя|Search layers
Очистить поиск|Clear search
Свернуть все|Collapse all
Развернуть все|Expand all
Ничего не найдено: измените поиск или фильтр|Nothing found: change the search or filter
Кость|Bone
Свернуть / развернуть|Collapse / expand
Слоёв на пути: {}|Layers on path: {}
Найдено: {} из {}|Found: {} of {}
Рисунки|Drawings
Медиа|Media
Маски|Masks
Кости и пути|Bones and paths
Свои кисти|Custom brushes
Сохранить текущую как свою|Save current as custom
Импорт кистей…|Import brushes…
Экспорт кистей…|Export brushes…
Удалить кисть|Delete brush
Свои кисти: «⋮» → «Сохранить текущую как свою» или «Импорт кистей…»|Custom brushes: “⋮” → “Save current as custom” or “Import brushes…”
Своих кистей уже 100: удалите ненужные|You already have 100 custom brushes: delete some
Кисть сохранена: {}|Brush saved: {}
Кисть удалена: {}|Brush deleted: {}
Кисти экспортированы: {}|Brushes exported: {}
Не удалось сохранить файл кистей|Could not save the brush file
Своя кисть|Custom brush
Свой ластик|Custom eraser
Своя кисть {}|Custom brush {}
Свой ластик {}|Custom eraser {}
Последние цвета|Recent colors
Палитры|Palettes
Палитра|Palette
Новая палитра из последних цветов|New palette from recent colors
Импорт палитры…|Import palette…
Экспорт палитр…|Export palettes…
Удалить палитру|Delete palette
Палитра сохранена|Palette saved
Палитра удалена|Palette deleted
В палитре уже 64 цвета|The palette already has 64 colors
Палитры экспортированы: {}|Palettes exported: {}
Не удалось сохранить файл палитры|Could not save the palette file
Направление|Direction
Авто|Auto
Слева направо|Left to right
Справа налево|Right to left
Текст пишется справа налево (определено по первой букве)|The text runs right to left (detected from the first letter)
Файл пустой|The file is empty
Файл слишком большой (больше 1 МБ)|The file is too large (over 1 MB)
Файл повреждён: это не JSON|The file is damaged: it is not JSON
Это не файл кистей VibeToon|This is not a VibeToon brush file
Это не файл палитры (нужен .json VibeToon, .gpl GIMP или список HEX)|This is not a palette file (use a VibeToon .json, a GIMP .gpl or a HEX list)
Это файл палитры: импортируйте его в окне цвета|This is a palette file: import it in the color window
Это файл кистей: импортируйте его в меню кистей|This is a brush file: import it in the brush menu
Файл из более новой версии VibeToon: обновите приложение|The file is from a newer VibeToon version: update the app
В файле нет ни одной исправной кисти|The file has no valid brushes
В файле нет ни одного цвета|The file has no colors
Нечего экспортировать|Nothing to export
Импортировано кистей: {}|Brushes imported: {}
Импортировано кистей: {}, пропущено повреждённых: {}|Brushes imported: {}, damaged skipped: {}
Импортировано кистей: {}, не поместилось: {} (не больше 100)|Brushes imported: {}, did not fit: {} (100 max)
Импортировано палитр: {}, цветов: {}|Palettes imported: {}, colors: {}
Импортировано палитр: {}, цветов: {}, пропущено: {}|Palettes imported: {}, colors: {}, skipped: {}
Импортировано палитр: {}, не поместилось: {} (не больше 50)|Palettes imported: {}, did not fit: {} (50 max)
Наклон пера|Pen tilt
Не влияет|No effect
Толщина|Thickness
Штриховка|Shading
Плоское перо|Flat nib
Сила наклона: {} %|Tilt strength: {} %
Сила наклона|Tilt strength
Толщина - наклонённое перо рисует шире; Штриховка - шире и прозрачнее, как карандаш боком; Плоское перо - штамп сплющивается и поворачивается по направлению пера. Действует на кисть, ластик и векторные кисти, кроме «Ровная»|Thickness: a tilted pen draws wider; Shading: wider and lighter, like a pencil on its side; Flat nib: the stamp flattens and turns with the pen direction. Works for the brush, the eraser and vector brushes except “Uniform”
Датчика наклона нет: кисть рисует без изменений|No tilt sensor: the brush draws unchanged
Наклон пера {}°: не влияет на кисть (выберите режим ниже)|Pen tilt {}°: does not affect the brush (choose a mode below)
Наклон пера {}° → толщина ×{}|Pen tilt {}° → thickness ×{}
Наклон пера {}° → штриховка: толщина ×{}, плотность {} %|Pen tilt {}° → shading: thickness ×{}, density {} %
Наклон пера {}° → штамп сплющен до {} % и повёрнут по перу|Pen tilt {}° → stamp flattened to {} % and turned with the pen
Ровная|Uniform
По нажиму|By pressure
Тушь|Ink
Каллиграфия|Calligraphy
Перетаскивание слоёв выключено во время поиска и фильтра|Layer dragging is off while searching or filtering
Перетащить слой|Drag layer
Ключи костей на кадре: {}|Bone keys on frame: {}
Ключ и автоключ - всей цепочке кости и другим выбранным костям|Key and auto-key: the whole bone chain and other selected bones
Ключ - выбранным костям|Key: selected bones
Продлевать проект под аудио и видео|Extend project for audio and video
Импорт и экспорт в фоне|Background import and export
Ключи всей цепочке костей|Keys for the whole bone chain
Слои, кости в режиме анимации и эффекты: первая правка на кадре > 0 ставит исходный ключ на кадре 0. Деформации Mesh/Warp/перспективы/пинов ключуются всегда, когда включена анимация (FX); ретайминг не поддерживается|Layers, bones in animation mode and effects: the first edit on a frame > 0 adds the original key on frame 0. Mesh/Warp/perspective/pin deformations are always keyed when animation (FX) is on; retiming is not supported
«Добавить ключ» и автоключ кости фиксируют позу всей цепочки (например, плечо, предплечье и кисть) и других выбранных костей|"Add Key" and bone auto-key lock the pose of the whole chain (e.g. upper arm, forearm and hand) and other selected bones
Импорт и экспорт видео продолжаются, если свернуть приложение: идёт служба с уведомлением о ходе работы|Video import and export continue when the app is minimized: a service runs with a progress notification
Если добавленное аудио или видео длиннее проекта, проект продлевается до его конца (не дольше предела длительности); Undo отменяет и продление|If added audio or video is longer than the project, the project is extended to its end (up to the duration limit); Undo also reverts the extension
Длительность (мин:сек)|Duration (min:sec)
Например 1:30 или 0:05:12 (мин:сек:кадры)|For example 1:30 or 0:05:12 (min:sec:frames)
Всего кадров|Total frames
Наибольшая длительность при этой частоте: {}|Longest duration at this frame rate: {}
Импорт и экспорт|Import and export
Работа продолжается в фоне|Work continues in the background
VibeToon: экспорт {} %|VibeToon: exporting {} %
VibeToon: экспорт|VibeToon: exporting
VibeToon: импорт {} %|VibeToon: importing {} %
VibeToon: импорт|VibeToon: importing
VibeToon: фоновая работа|VibeToon: background work
Подготовка кадров|Preparing frames
Подготовка медиа|Preparing media
можно свернуть приложение|you can minimize the app
Нажмите, чтобы вернуться в VibeToon|Tap to return to VibeToon
Задач: {}|Tasks: {}
Скрыть панель|Hide panel
Показать панель|Show panel
Выбрать все ключи слоя|Select all layer keys
У слоя нет ключей|The layer has no keys
Выбрано ключей слоя: {}|Layer keys selected: {}
Цвет взят кнопкой пера|Color picked with the pen button
Наклон пера {}° → перо почти вертикально: штамп не меняется|Pen tilt {}° → pen almost upright: the stamp does not change
Не использовать|Do not use
Ластик, пока зажата|Eraser while held
Обратный конец пера: ластик|Pen back end: eraser
Кнопка пера нажата: {}|Pen button pressed: {}
Кнопка пера|Pen button
Зажмите кнопку на корпусе и коснитесь холста: «Ластик» стирает этим штрихом, «Пипетка» берёт цвет в кисть. Работает с кистью; обратный конец пера всегда важнее кнопки|Hold the barrel button and touch the canvas: "Eraser" erases with that stroke, "Color Picker" picks the color into the brush. Works with the brush; the pen's back end always wins over the button
Кривая ключа|Key curve
Кривая ключа: кадр {}|Key curve: frame {}
У дорожек этого ключа разные кривые: выбор задаст одну всем|This key's tracks have different curves: a choice sets one for all
Меняется только этот ключ, до следующего; остальные ключи не трогаются|Only this key changes, up to the next one; other keys are untouched
Выберите один ключ: тапните ◆ на таймлайне|Select one key: tap ◆ on the timeline
Только ключ кадра {}: остальные ключи не меняются|Only the key on frame {}: other keys stay unchanged
Обзор приложения|App overview
Минутный тур: где что лежит|A one-minute tour: where everything is
Привет! Это VibeToon|Hi! This is VibeToon
Минутный тур по экрану редактора: холст в центре, инструменты слева, слои и свойства справа, таймлайн внизу. Подробности - в остальных уроках «Обучения». «Пропустить» закрывает тур в любой момент.|A one-minute tour of the editor screen: canvas in the middle, tools on the left, layers and properties on the right, timeline at the bottom. Details are in the other Learn lessons. Skip closes the tour at any time.
Сверху слева: добавить картинку, видео, звук, PSD, текст, камеру или новый слой. Рядом - «Отменить» и «Повторить».|Top left: add an image, video, sound, PSD, text, a camera or a new layer. Next to it are Undo and Redo.
верхняя панель, слева|top bar, left
Инструменты слева|Tools on the left
«Трансформ» двигает, вращает и масштабирует; ниже - Кисть, Ластик, Заливка, Текст, Warp, Перспектива и Liquify. Набор меняется вместе с режимом.|Transform moves, rotates and scales; below are Brush, Eraser, Fill, Text, Warp, Perspective and Liquify. The set changes with the mode.
Три режима|Three modes
«Объект» - обычная работа со слоями, «Кости» - скелет персонажа, «Сетка» - Mesh для мягкой деформации картинки.|Object is regular layer work, Bones is the character skeleton, Mesh softly deforms the picture.
Список слоёв справа: глаз скрывает, замок блокирует, перетаскивание меняет порядок и кладёт в группы. Зажмите строку - меню слоя.|The layer list is on the right: the eye hides, the lock locks, dragging reorders and puts layers into groups. Long-press a row for the layer menu.
Свойства, эффекты и наложение|Properties, effects and blending
Вкладка «Свойства»: положение, прозрачность, цвет, «Обрезка» и «Эффекты» (размытие, свечение, Turbulent). Режим наложения (Multiply, Screen...) - в меню слоя.|The Properties tab: position, opacity, color, Crop and Effects (blur, glow, Turbulent). The blend mode (Multiply, Screen...) is in the layer menu.
Анимация ключами|Animating with keys
Выберите объект, поставьте плейхед на кадр, измените его и нажмите «Add Key». Между ключами движение считается само; f(x) задаёт плавность.|Select an object, put the playhead on a frame, change it and tap Add Key. Motion between keys is computed automatically; f(x) sets the easing.
В режиме «Кости» инструмент «+Кость» рисует скелет протяжкой по холсту, «Автопривязка» привязывает к нему слои. Тянете кость - двигается персонаж.|In Bones mode the +Bone tool draws the skeleton by dragging on the canvas, Auto bind attaches layers to it. Drag a bone and the character moves.
Сетка (Mesh)|Mesh
В режиме «Сетка» выберите слой и нажмите «Сгенерировать» или «По контуру»: вершины сетки гнут картинку плавно, как резину.|In Mesh mode select a layer and tap Generate or By contour: the mesh vertices bend the picture smoothly, like rubber.
Проверка и экспорт|Preview and export
«Играть» показывает анимацию, «Export» сохраняет MP4, GIF или картинки ровно так, как на холсте. Тур можно повторить из «Обучения».|Play shows the animation, Export saves MP4, GIF or images exactly as on the canvas. You can repeat the tour from Learn.
Тур проходит на учебном проекте с тремя фигурами - можно смело пробовать.|The tour runs on the tutorial project with three shapes, so feel free to experiment.
Каждая тема подробно - в карточках ниже: холст, текст, кости, Mesh, слои, липсинг, таймлайн.|Each topic in detail is in the cards below: canvas, text, bones, Mesh, layers, lip sync, timeline.
Обзор интерфейса|Interface tour
Выберите слой-картинку: обрезка работает с PNG, рисунками, текстом, видео и слоями PSD|Select a picture layer: crop works with PNG, drawings, text, video and PSD layers
Видимая часть: {}×{} px из {}×{}|Visible part: {}×{} px of {}×{}
Видимая часть картинки|Visible part of the picture
Сверху|Top
Снизу|Bottom
По содержимому|Fit to content
Рамка на холсте - предпросмотр: нажмите «Применить», чтобы сохранить обрезку|The frame on the canvas is a preview: tap Apply to save the crop
Файл картинки не меняется: края скрываются на холсте и в экспорте и едут вместе с поворотом, сеткой и анимацией|The image file is not changed: edges are hidden on the canvas and in export and follow rotation, mesh and animation
Картинка слоя ещё не загружена|The layer picture is not loaded yet
Содержимое занимает всю картинку: обрезать нечего|The content fills the whole picture: nothing to crop
Рамка не менялась|The frame has not changed
Обрезка снята|Crop removed
Обрезка применена|Crop applied
Кривая выбранных ключей ({})|Curve of selected keys ({})
Ключей: {} на слоях: {} - одна кривая всем, остальные ключи не меняются|Keys: {} on layers: {} - one curve for all, other keys stay unchanged
Ключей: {} - одна кривая всем, остальные ключи не меняются|Keys: {} - one curve for all, other keys stay unchanged
У выбранных ключей разные кривые: выбор задаст одну всем|The selected keys have different curves: a choice sets one for all
Выделите ключи на таймлайне|Select keys on the timeline
Кривая ключа времени|Time key curve
Кривая ключей времени ({})|Time key curve ({})
Между разными формами кривая плавно растворяет одну форму в другую, чужие формы не появляются; внутри формы ведёт её кадры|Between different forms the curve smoothly dissolves one form into the other, no other forms appear; within a form it drives its frames
Дата: сначала новые|Date: newest first
Дата: сначала старые|Date: oldest first
Размер: сначала большие|Size: largest first
Размер: сначала маленькие|Size: smallest first
Свой порядок|Custom order
Проектов перенесено из папки: {}|Projects moved out of the folder: {}
Проектов перенесено в «{}»: {}|Projects moved to "{}": {}
Удалено проектов: {}|Projects deleted: {}
Выбрать все|Select all
Ничего не найдено|Nothing found
Папка пуста. Перетащите сюда проект (долгое нажатие и перенос на папку) или выделите проекты и нажмите «В папку».|The folder is empty. Drag a project here (long press and drop on the folder) or select projects and tap Move to folder.
В папку (проектов: {})|Move to folder (projects: {})
Создать и перенести|Create and move
Удалить проекты ({})?|Delete projects ({})?
Выбранные проекты и все их файлы будут удалены без возможности восстановления. Сначала сохраните нужные копии .tsproj.|The selected projects and all their files will be deleted permanently. Save any .tsproj backups you need first.
Выбран|Selected
Не выбран|Not selected
Проектов: {}|Projects: {}
Удалить папку (проекты останутся)|Delete folder (projects stay)
Переход от каждого выделенного ключа к следующему: Hold - резкая смена формы, остальные - форма плавно растворяется в форму следующего ключа по кривой (чужие формы не появляются).|Transition from each selected key to the next: Hold switches the form instantly, the others smoothly dissolve the form into the next key's form along the curve (no other forms appear).
Hold - резкая смена формы. Остальные переходы и своя кривая плавно растворяют форму в форму следующего ключа (чужие формы не появляются); внутри одной формы ведут её кадры.|Hold switches the form instantly. Other transitions and a custom curve smoothly dissolve the form into the next key's form (no other forms appear); within one form they drive its frames.
Загрузка проекта…|Loading project…
Отпустите - проект вернётся в «Мои работы»|Release to move the project back to My projects
Перетащите сюда, чтобы убрать из папки|Drag here to remove from the folder
Кривая скопирована: вставьте её в другой ключ или набор ключей|Curve copied: paste it onto another key or set of keys
Выделите ключ: его кривая будет скопирована|Select a key: its curve will be copied
Сначала скопируйте кривую: «Копировать» в редакторе кривой или «Копировать кривую»|Copy a curve first: Copy in the curve editor or Copy curve
Кривая вставлена (ключей: {})|Curve pasted (keys: {})
Копировать кривую|Copy curve
Вставить кривую|Paste curve
Сохранить…|Save…
Мои кривые|My curves
Удалить кривую «{}»?|Delete curve “{}”?
Кривая пропадёт из «Моих кривых». Ключи, которым она уже назначена, не изменятся.|The curve will be removed from My curves. Keys that already use it will not change.
Перезаписать|Overwrite
Сохранить кривую|Save curve
Кривая с таким названием уже есть - она будет перезаписана|A curve with this name exists - it will be overwritten
Кривая появится в «Пресетах» → «Мои кривые» во всех проектах|The curve will appear in Presets → My curves in all projects
Моя кривая|My curve
Кривая перезаписана: {}|Curve overwritten: {}
Кривая сохранена: {}|Curve saved: {}
Точечный выбор|Point select
Кости: точечный выбор|Bones: point select
Точечный выбор: касайтесь слоёв - касание добавляет или снимает слой, удержание только добавляет|Point select: tap layers - a tap adds or removes a layer, a hold only adds
Лассо: обведите слои пальцем|Lasso: draw around layers with your finger
Слой закрыт замком|Layer is locked
Под пальцем нет видимого слоя|No visible layer under your finger
Добавлен слой «{}» (выбрано: {})|Added layer “{}” (selected: {})
Снят слой «{}» (выбрано: {})|Removed layer “{}” (selected: {})
Слой «{}» уже выбран (выбрано: {})|Layer “{}” is already selected (selected: {})
Дублировать можно картинки, видео, текст, рисунки и слои PSD|Only images, video, text, drawings and PSD layers can be duplicated
Скрытый слой не сливается: включите глаз у обоих слоёв|A hidden layer can't be merged: turn on visibility for both layers
Слой изменился: повторите слияние|The layer changed: merge again
Слито вниз: результат с режимом наложения сохранён в нижнем слое|Merged down: the blended result is kept in the lower layer
Слой PSD уже растровый: рисуйте, выделяйте и отделяйте части прямо на нём|A PSD layer is already raster: draw, select and split parts right on it
Рисовать можно на слое-картинке или слое PSD: выберите его или создайте «Новый слой»|You can draw on an image layer or PSD layer: select one or create a New layer
Слой PSD: сначала «Вырезать в новый слой» или «Копировать в новый слой», затем трансформируйте часть|PSD layer: first use Cut to new layer or Copy to new layer, then transform the part
Выберите слой-картинку или слой PSD|Select an image layer or PSD layer
Слой и его группы должны быть видимы и разблокированы|The layer and its groups must be visible and unlocked
Слой с маской, слой-маска и слой на пути пока не поддерживаются|Masked layers, mask layers and layers on a path aren't supported yet
Над слоем есть обтравочный слой: новый слой встал бы под ним и изменил обтравку|A clipped layer sits above: the new layer would go under it and change the clipping
Выделение сделано на другом слое: выберите его или выделите область заново|The selection was made on another layer: select it or make the selection again
Группа: эффекты применяются к группе целиком - на холсте, в Play и экспорте (ключи на строке группы). Ниже своих - прежняя общая цепочка вложенных слоёв|Group: effects apply to the whole group - on the canvas, in Play and export (keys on the group row). Below the group's own effects is the former shared chain of nested layers
Группа: эффекты применяются к группе целиком - на холсте, в Play и экспорте (ключи на строке группы), независимо от слоёв внутри|Group: effects apply to the whole group - on the canvas, in Play and export (keys on the group row), regardless of the layers inside
Слой продублирован без анимации|Layer duplicated without animation
Калька включена: соседние рисунки, слои-рисунки или анимация по ключам (t ± шаг); долгое нажатие - глубина, шаг, прозрачность и цвета|Onion skin on: neighboring drawings, drawing layers or key animation (t ± step); long-press for depth, step, opacity and colors
Длина нового кадра: {}|New frame length: {}
Новый кадр: {}, длина {}|New frame: {}, length {}
Длина слоя-рисунка: {}|Drawing layer length: {}
Длина рисунка: {}|Drawing length: {}
Рисунков в этом направлении нет|No drawings in this direction
Пустой кадр: здесь нет рисунка|Empty frame: there is no drawing here
Пустой кадр: создан новый рисунок на кадре {} - рисуйте|Empty frame: a new drawing was created at frame {} - draw
Новый рисунок «{}»: кадры {}–{}, рисуйте|New drawing “{}”: frames {}–{}, draw
Часть отделена в новый слой и перенесена: дальше её можно двигать отдельно|The part was split into a new layer and moved: now you can move it separately
встык|back to back
встык, промежуток {}|back to back, gap {}
каскад, шаг {}|cascade, step {}
Лесенка: {} клипов, {}|Stagger: {} clips, {}
Лесенка снизу вверх: {} клипов, {}|Stagger bottom to top: {} clips, {}
Лесенка: {} клипов, {}; {} не поместились в проект и упёрлись в его конец (увеличьте длительность)|Stagger: {} clips, {}; {} didn't fit in the project and stop at its end (increase the duration)
Флажков нет: поставьте маркер кадра кнопкой ⚑|No flags: place a frame marker with the ⚑ button
Плашка уже на месте|The clip is already in place
Плашка: кадры {}–{} ({})|Clip: frames {}–{} ({})
Шаг:|Step:
каждый|every
через {}|skip {}
Калька во время воспроизведения|Onion skin during playback
Соседние слои-рисунки (Рисунок 1, Рисунок 2…) тоже|Neighboring drawing layers (Drawing 1, Drawing 2…) too
Работает на слое с кадрами (кнопка «+ Кадр»), на рисунках-слоях лесенкой (призраки - соседние слои той же группы со своими плашками) и на анимации по ключам. Настройки сохраняются в настройках приложения и в резервной копии настроек.|Works on a layer with frames (the + Frame button), on staggered drawing layers (ghosts are neighboring layers of the same group with their own clips) and on key animation. Settings are kept in the app settings and in the settings backup.
< Кадр|< Frame
Кадр >|Frame >
+ Кадр|+ Frame
Дубль кадра|Duplicate frame
Длина:|Length:
Короче на кадр|One frame shorter
Длиннее на кадр|One frame longer
Новый кадр: {}|New frame: {}
Плашка: флажки и плейхед|Clip: flags and playhead
Точное время…|Exact time…
Магнит (прилипание краёв)|Magnet (snap edges)
Начало к плейхеду|Start to playhead
Конец к плейхеду|End to playhead
Обрезать слева до плейхеда|Trim left to playhead
Обрезать справа до плейхеда|Trim right to playhead
Начало к флажку|Start to flag
Конец к флажку|End to flag
Обрезать слева до флажка|Trim left to flag
Обрезать справа до флажка|Trim right to flag
Вписать между флажками|Fit between flags
Точное время|Exact time
Секунды|Seconds
Кадры|Frames
Начало|Start
Конец|End
Длительность|Duration
Кадры {}–{}, длительность {} кадр. при {} fps|Frames {}–{}, duration {} fr. at {} fps
Введите число: 2.5, 2с, 48к или 1:05|Enter a number: 2.5, 2s, 48f or 1:05
Суффиксы: с / s - секунды, к / f - кадры; запятая или точка. Конец - граница: плашка 2–5 с видна до кадра перед 5 с.|Suffixes: s - seconds, f - frames; comma or dot. The end is a boundary: a 2–5 s clip is visible up to the frame before 5 s.
Встык|Back to back
Каскад со сдвигом|Cascade with offset
Промежуток между плашками: {} кадр.|Gap between clips: {} fr.
Сдвиг начала каждой следующей: {} кадр.|Start offset of each next clip: {} fr.
Направление: снизу вверх (с последнего выбранного)|Direction: bottom to top (from the last selected)
Направление: сверху вниз (по порядку выбора)|Direction: top to bottom (in selection order)
Встык: следующая плашка начинается там, где кончилась предыдущая (+ промежуток, минус - нахлёст). Каскад: начала сдвигаются на шаг, длины не меняются.|Back to back: the next clip starts where the previous one ended (+ gap, minus - overlap). Cascade: starts shift by the step, lengths stay the same.
У слоя есть ключи анимации. Как сделать копию?|The layer has animation keys. How should it be copied?
С анимацией - копия со всеми ключами (трансформация, деформеры, эффекты). Без анимации - чистый слой без ключей, стоит как на текущем кадре.|With animation - a copy with all keys (transform, deformers, effects). Without animation - a clean layer without keys, posed as on the current frame.
Без анимации|Without animation
С анимацией|With animation
Не удалось перенести проектов: {}|Could not move projects: {}
Короче на кадр (удерживайте)|One frame shorter (hold)
Длиннее на кадр (удерживайте)|One frame longer (hold)
Импорт PSD, изображения, видео или аудио - в «Действиях» (сверху слева); рисовать можно сразу кистью|Import PSD, images, video or audio from “Actions” (top left); you can start drawing with the brush right away
PSD проекта уже разложен на слои: выберите другой PSD или «Действия» → «PSD в текущий проект»|The project PSD is already split into layers: pick another PSD or “Actions” → “PSD into current project”
Слой костей создан: режим «Кости» и «+Кость» рисуют кости этого слоя|Bone layer created: the “Bones” mode and “+Bone” draw bones of this layer
Выберите слой (или ⊕ → «Покадровая анимация (лесенка)») - на нём ведётся покадровая анимация|Select a layer (or ⊕ → “Frame-by-frame animation (stepped)”): frame-by-frame animation lives on it
Анимационный слой «{}»: рисуйте, «+ Кадр» ставит следующий рисунок|Animation layer “{}”: draw, “+ Frame” creates the next drawing
Сначала создайте сетку: «Авто-сетка» или «+Пин» по слою|Create a mesh first: “Auto mesh” or “+Pin” on the layer
Сетка: выберите слой и нажмите «Авто-сетка» или коснитесь его инструментом «+Пин»|Mesh: select a layer and tap “Auto mesh”, or touch it with the “+Pin” tool
Режим костей: «+Кость» и протяжка пальцем рисуют кость|Bone mode: “+Bone” and a finger drag draw a bone
Минутный тур по экрану редактора: холст в центре, инструменты слева, слои и свойства справа, таймлайн внизу. «Далее» и «Назад» листают шаги, «Пропустить» закрывает тур. Подробности - в остальных уроках «Обучения».|A one-minute tour of the editor: canvas in the middle, tools on the left, layers and properties on the right, timeline at the bottom. “Next” and “Back” flip the steps, “Skip” closes the tour. Details are in the other “Tutorials” lessons.
Меню «Действия»|The “Actions” menu
Сверху слева: импорт PSD, SVG, картинок, секвенций, видео и звука, текст, камера, вид холста, экспорт и настройки. Рядом - «Отменить» и «Повторить».|Top left: import PSD, SVG, images, sequences, video and sound, text, camera, canvas view, export and settings. Next to it are “Undo” and “Redo”.
«Трансформ» двигает, вращает и масштабирует; ниже - Выделение, Кисть, Ластик, Смазка, Заливка, Пипетка, Текст, Путь, Warp, Перспектива и Liquify. В режимах «Кости» и «Сетка» сверху появляются их инструменты.|“Transform” moves, rotates and scales; below it are Selection, Brush, Eraser, Smudge, Fill, Color Picker, Text, Path, Warp, Perspective and Liquify. In the “Bones” and “Mesh” modes their own tools appear at the top.
«Объект» - обычная работа со слоями, «Кости» - скелет персонажа, «Сетка» - Mesh и пины для мягкой деформации картинки.|“Object” is regular layer work, “Bones” is the character skeleton, “Mesh” is a mesh with pins for soft image deformation.
Вкладка «Слои» справа: глаз скрывает, замок блокирует, ручка ≡ справа в строке меняет порядок и кладёт слой в группу. Зажмите строку - меню слоя. Кнопка ⊕ над списком добавляет новый слой: «Слой для рисования», покадровую анимацию, векторный слой, группу, фон.|The “Layers” tab on the right: the eye hides, the lock locks, the ≡ handle on the right of a row reorders and puts the layer into a group. Hold a row for the layer menu. The ⊕ button above the list adds a new layer: “Drawing layer”, frame-by-frame animation, vector layer, group, background.
над списком слоёв|above the layer list
Вкладка «Свойства»: положение, масштаб, поворот, цвет, «Обрезка» и «Эффекты» (размытие, свечение, Turbulent). Прозрачность «Непр.» и режим наложения (Multiply, Screen…) - под списком слоёв у выбранного слоя.|The “Properties” tab: position, scale, rotation, color, “Crop” and “Effects” (blur, glow, Turbulent). Opacity “Opac.” and the blend mode (Multiply, Screen…) are below the layer list for the selected layer.
Выберите объект, поставьте плейхед на кадр, измените объект и нажмите «◆ Add Key». Между ключами движение считается само; «Кривые (Easing)» на панели инструментов таймлайна задают плавность.|Select an object, put the playhead on a frame, change the object and tap “◆ Add Key”. Motion between keys is computed automatically; “Curves (Easing)” on the timeline toolbar sets the smoothness.
Покадровая анимация|Frame-by-frame animation
Выберите слой (или ⊕ → «Покадровая анимация (лесенка)»): под панелью воспроизведения появится строка рисунков. «+ Кадр» ставит следующий чистый рисунок длиной «Новый кадр: N» (плашку можно тянуть). «Длина:» − / + меняет длину рисунка. «Калька (Onion Skin)» показывает прошлые рисунки красным, будущие зелёным. Подробно - урок «Покадровая анимация».|Select a layer (or ⊕ → “Frame-by-frame animation (stepped)”): a drawings row appears below the playback bar. “+ Frame” adds the next blank drawing with the length “New frame: N” (you can drag the chip). “Length:” − / + changes the drawing length. “Onion skin” shows past drawings in red and future ones in green. Details are in the “Frame-by-frame animation” lesson.
строка рисунков под панелью воспроизведения (у выбранного слоя)|drawings row below the playback bar (for the selected layer)
В режиме «Сетка» выберите слой и нажмите «Авто-сетка» - или инструментом «+Пин» коснитесь слоя, сетка построится сама. Пины гнут картинку плавно, как резину: «+Пин» ставит пин, «Пин» тянет его.|In the “Mesh” mode select a layer and tap “Auto mesh” - or touch the layer with the “+Pin” tool and the mesh is built automatically. Pins bend the image smoothly, like rubber: “+Pin” places a pin, “Pin” drags it.
Каждая тема подробно - в карточках ниже: холст, текст, покадровая анимация, кости, Mesh, слои, липсинг, таймлайн.|Each topic in detail is in the cards below: canvas, text, frame-by-frame animation, bones, mesh, layers, lip sync, timeline.
Рисунки, длина кадра и калька|Drawings, frame length and onion skin
Покадровый слой|Frame-by-frame layer
Нажмите ⊕ над списком слоёв и выберите «Покадровая анимация (лесенка)». Пока слой выбран, под панелью воспроизведения видна строка рисунков: «< Кадр», «Кадр >», «+ Кадр», «Дубль кадра», «Удалить кадр», «Длина:» − / + и «Новый кадр: N».|Tap ⊕ above the layer list and choose “Frame-by-frame animation (stepped)”. While the layer is selected, the drawings row is visible below the playback bar: “< Frame”, “Frame >”, “+ Frame”, “Duplicate frame”, “Delete frame”, “Length:” − / + and “New frame: N”.
меню кнопки ⊕|⊕ button menu
Первый рисунок|First drawing
Выберите «Кисть» и нарисуйте первую фазу прямо на холсте.|Choose “Brush” and draw the first pose right on the canvas.
Длина нового кадра|New frame length
Плашка «Новый кадр: N» - сколько кадров держится каждый новый рисунок. Ведите по ней пальцем влево или вправо: число меняется от 1 до 48 и сохраняется, когда палец отпущен. Касание открывает меню с ползунком и быстрыми значениями. 2 - анимация «на двойках», 1 - «на единицах».|The “New frame: N” chip is how many frames each new drawing holds. Drag it left or right with a finger: the number changes from 1 to 48 and is saved when you lift the finger. A tap opens a menu with a slider and quick values. 2 means animating “on twos”, 1 means “on ones”.
Новый кадр: N|New frame: N
строка рисунков, в конце|drawings row, at the end
Новый кадр|New frame
+ Кадр: следующий рисунок|+ Frame: the next drawing
«+ Кадр» ставит чистый рисунок сразу после текущего, длиной «Новый кадр», и переводит плейхед на него. Нарисуйте следующую фазу. Каждый рисунок - отдельный отрезок на дорожке слоя.|“+ Frame” adds a blank drawing right after the current one, with the “New frame” length, and moves the playhead to it. Draw the next pose. Each drawing is a separate segment on the layer track.
строка рисунков|drawings row
Дубль и удаление|Duplicate and delete
«Дубль кадра» копирует рисунок под плейхедом сразу следом, той же длины - удобно чуть поправить фазу. «Удалить кадр» убирает рисунок под плейхедом, последний рисунок слоя удалить нельзя.|“Duplicate frame” copies the drawing under the playhead right after it, with the same length - handy for slightly adjusting a pose. “Delete frame” removes the drawing under the playhead; the last drawing of a layer cannot be deleted.
Длина рисунка: − / + с удержанием|Drawing length: − / + with hold
«−» и «+» после «Длина:» укорачивают или удлиняют рисунок под плейхедом на кадр. Удерживайте кнопку - длина меняется всё быстрее (по 1, затем по 2 и по 4 кадра), отпустите - остановится. Рисунок не заходит на следующий, вся серия отменяется одним «Отменить». После короткого рисунка остаётся пустой промежуток: там слой не виден, а кисть сама начинает новый рисунок.|“−” and “+” after “Length:” shorten or lengthen the drawing under the playhead by one frame. Hold the button and the length changes faster and faster (by 1, then by 2 and by 4 frames); release to stop. A drawing never overlaps the next one, and the whole series is undone with a single “Undo”. A short drawing leaves an empty gap: the layer is not visible there, and the brush starts a new drawing by itself.
строка рисунков, после «Длина:»|drawings row, after “Length:”
Переход по рисункам|Moving between drawings
«< Кадр» и «Кадр >» прыгают к предыдущему и следующему рисунку. Стрелки «Предыдущий кадр» и «Следующий кадр» на панели воспроизведения шагают по одному кадру; в «Настройках» пункт «Вперёд/назад: кадры (иначе рисунки)» переключает их на прыжки по рисункам.|“< Frame” and “Frame >” jump to the previous and next drawing. The “Previous frame” and “Next frame” arrows on the playback bar step one frame at a time; in “Settings” the “Forward/Backward: frames (otherwise drawings)” option switches them to jumping between drawings.
строка рисунков, слева|drawings row, on the left
Рисунки отдельными слоями|Drawings as separate layers
Каждый рисунок можно вести отдельным слоем со своей плашкой (Рисунок 1, Рисунок 2… лесенкой). Если у картинки нет своих рисунков, «+ Кадр» создаёт слой-рисунок над текущим, его плашка начинается в конце текущей. «Дубль кадра» копирует слой следом, «Длина:» − / + меняют длину плашки, «< Кадр» и «Кадр >» выбирают соседний слой-рисунок.|Each drawing can live on its own layer with its own clip (Drawing 1, Drawing 2… staggered). If the image has no drawings of its own, “+ Frame” creates a drawing layer above it, and its clip starts where the current one ends. “Duplicate frame” copies the layer right after it, “Length:” − / + change the clip length, “< Frame” and “Frame >” select the neighboring drawing layer.
Включите «Калька (Onion Skin)» на панели воспроизведения: соседние рисунки видны полупрозрачно - предыдущие красным, следующие зелёным, ближайший ярче. Работает и на слое с рисунками, и на слоях-рисунках одной группы.|Turn on “Onion skin” on the playback bar: neighboring drawings are shown semi-transparent - previous ones in red, next ones in green, the nearest one brighter. It works both on a layer with drawings and on drawing layers of one group.
Настройки кальки|Onion skin settings
Долгое нажатие на кнопку кальки: «Глубина» (0-4 рисунка до и после), «Прозрачность» и «Цвет» каждой стороны, «Шаг» (каждый или через 1-3 рисунка), «Калька во время воспроизведения», «Соседние слои-рисунки… тоже», «Затухание», «Тонировать цветом», «Out of Pegs» и раздел «Твиннинг» (калька для анимации по ключам). «Сбросить» - исходные значения.|Long-press the onion skin button: “Depth” (0-4 drawings before and after), “Opacity” and “Color” for each side, “Step” (every drawing or every 2nd-4th), “Onion skin during playback”, “Neighboring drawing layers… too”, “Falloff”, “Tint with color”, “Out of Pegs” and the “Tweening” section (onion skin for key animation). “Reset” restores the defaults.
долгое нажатие на кнопку кальки|long-press the onion skin button
Проверьте в движении|Check it in motion
«Играть»: рисунки сменяются со своими длинами, пустые промежутки пусты. Калька в Play видна, если включена «Калька во время воспроизведения». Экспорт GIF и MP4 показывает те же отрезки.|“Play”: drawings change with their own lengths, empty gaps stay empty. Onion skin is visible during playback if “Onion skin during playback” is on. GIF and MP4 export shows the same segments.
На двойках (длина 2) при 24 fps - 12 рисунков в секунду: классика рисованной анимации.|On twos (length 2) at 24 fps means 12 drawings per second: classic hand-drawn animation.
Сначала нарисуйте ключевые позы, потом добавляйте промежуточные фазы между ними, глядя на кальку.|Draw the key poses first, then add in-between poses, looking at the onion skin.
Рисунки старых проектов без длины держатся до следующего рисунка, как раньше.|Drawings from older projects without a length hold until the next drawing, as before.
В редакторе откройте «Действия» (сверху слева) и выберите тип файла. Картинка встанет по центру холста.|In the editor open “Actions” (top left) and choose the file type. An image is placed in the center of the canvas.
Если ничего не выделено, два пальца двигают и масштабируют вид. Вернуть вид: «Сбросить вид холста» в «Действиях» или двойное касание кнопки фокуса на верхней панели.|If nothing is selected, two fingers pan and zoom the view. To reset the view: “Reset canvas view” in “Actions” or double-tap the focus button on the top bar.
меню «Действия»|the “Actions” menu
Перейдите на нужный кадр и нажмите «◆ Add Key» на таймлайне.|Go to the frame you need and tap “◆ Add Key” on the timeline.
Перейдите на другой кадр, подвиньте текст и снова нажмите «◆ Add Key». Текст поедет между ключами.|Go to another frame, move the text and tap “◆ Add Key” again. The text will travel between the keys.
Нажмите «Играть».|Tap “Play”.
«Кривые (Easing)» на панели инструментов таймлайна меняют плавность движения.|“Curves (Easing)” on the timeline toolbar changes how smooth the motion is.
В левой панели прокрутите вниз и выберите «Warp». На слое появится решётка 4×4 (16 точек); «Раздел X» и «Раздел Y» делают её гуще.|Scroll down the left panel and choose “Warp”. A 4×4 grid (16 points) appears on the layer; “X divisions” and “Y divisions” make it denser.
левая панель, после «Путь»|left panel, after “Path”
Mesh: сетка и пины|Mesh: mesh and pins
Переключитесь в режим «Сетка», выберите слой и нажмите «Авто-сетка» («Стандарт» - меньше вершин, «Высокая» - больше). «+Пин» ставит пины (на слое без сетки первое касание само строит её), «Пин» тянет их, «Разрез» режет сетку, «Кисть» мягко сдвигает вершины.|Switch to the “Mesh” mode, select a layer and tap “Auto mesh” (“Standard” - fewer vertices, “High” - more). “+Pin” places pins (on a layer without a mesh the first touch builds one), “Pin” drags them, “Cut” cuts the mesh, “Brush” gently shifts vertices.
левая панель в режиме «Сетка»|left panel in the “Mesh” mode
«Перспектива» наклоняет слой за 4 угла. «Свойства» → «Эффекты» → Turbulent Displace добавляет волнистость и Line Boil. «Liquify» двигает пиксели картинки пальцем.|“Perspective” tilts a layer by its 4 corners. “Properties” → “Effects” → Turbulent Displace adds waviness and Line Boil. “Liquify” pushes image pixels with a finger.
Порядок, группы, свайпы, мультивыбор|Order, groups, swipes, multi-select
Порядок и группы|Order and groups
Потяните строку за ручку ≡ справа: вверх-вниз меняет порядок, на группу - слой станет её дочерним, на слой в корне - выйдет из группы. Долгое нажатие на саму строку открывает меню слоя (переименовать, дублировать, слить вниз, создать символ…).|Drag a row by the ≡ handle on the right: up and down reorders, onto a group makes the layer its child, onto a root layer takes it out of the group. A long press on the row itself opens the layer menu (rename, duplicate, merge down, create symbol…).
Свайпы и мультивыбор|Swipes and multi-select
Свайп по строке влево открывает меню слоя, вправо - добавляет слой к выделению. Кнопка «Мультивыбор» над списком включает выбор нескольких слоёв; снизу появятся «Удалить выбранные», «Слить в один слой» (нижний слой сохраняет анимацию) и «Сгруппировать (папка)».|Swiping a row to the left opens the layer menu, to the right adds the layer to the selection. The “Multi-select” button above the list turns on selecting several layers; “Delete selected”, “Merge into one layer” (the bottom layer keeps its animation) and “Group (folder)” appear below.
Прозрачность и наложение|Opacity and blending
Выберите один слой: под списком появятся «Непр.» (прозрачность), кнопка режима наложения (Normal, Multiply, Screen…), «Alpha» (рисовать только по непрозрачному) и обтравка «Clip».|Select one layer: below the list you get “Opac.” (opacity), the blend mode button (Normal, Multiply, Screen…), “Alpha” (paint only over opaque pixels) and the “Clip” clipping mask.
Кнопка ⊕ над списком: пиксельный, анимационный (покадровый), векторный слой, группа, фон, камера, слой-путь и слой костей.|The ⊕ button above the list: pixel, frame-by-frame animation, vector layer, group, background, camera, path layer and bone layer.
Замок в строке слоя защищает его от случайных правок.|The lock in a layer row protects it from accidental edits.
Включите «Кисть» и нажмите «Новый слой» в панели кисти: каждая форма рта (A, O, M, Rest...) рисуется на своём слое.|Turn on “Brush” and tap “New layer” in the brush panel: each mouth shape (A, O, M, Rest...) is drawn on its own layer.
Включите «Мультивыбор», отметьте слои, зажмите строку слоя и выберите «Создать символ». В окне выберите «Слои как кадры»: каждый слой станет кадром символа, а на кадре появится маркер с именем слоя.|Turn on “Multi-select”, check the layers, press and hold a layer row and choose “Create symbol”. In the dialog choose “Layers as frames”: each layer becomes a symbol frame, and a marker with the layer name appears on that frame.
⊕ над списком слоёв → «Аудио» (или «Действия» → «Аудио (MP3, WAV)»). Проект сам продлится до конца звука. Волна видна на плашке звука; перетаскивание плейхеда по линейке играет короткий фрагмент - так находят начало каждой фонемы на слух.|⊕ above the layer list → “Audio” (or “Actions” → “Audio (MP3, WAV)”). The project extends to the end of the sound automatically. The waveform is shown on the sound clip; dragging the playhead along the ruler plays a short snippet - this is how you find the start of each phoneme by ear.
меню кнопки ⊕ над списком слоёв|⊕ button menu above the layer list
Выделите символ на основной сцене: во вкладке «Свойства», раздел «Время», нажмите «Выбрать маркер». Откроется плавающая панель с картинками: перетащите её, куда удобно, спрячьте к краю или закройте крестиком. Остановите плейхед на звуке и тапните нужный рот.|Select the symbol on the main scene: in the “Properties” tab, “Time” section, tap “Pick marker”. A floating panel with pictures opens: drag it wherever you like, tuck it to the edge or close it with the cross. Stop the playhead on the sound and tap the mouth you need.
Нажмите «Выделение ключей рамкой» рядом с «◆ Add Key», обведите ключи и потяните - они сдвинутся вместе. Появится строка действий: «Копировать», «Вставить», «Удалить», «Растянуть ×2», «Реверс», общая кривая.|Tap “Box-select keys” next to “◆ Add Key”, draw a box around keys and drag - they move together. An action row appears: “Copy”, “Paste”, “Delete”, “Stretch ×2”, “Reverse”, shared curve.
Выделите несколько слоёв и нажмите «Лесенка»: плашки встанут встык - конец одной совпадёт с началом следующей. Долгое нажатие - настройки: встык с промежутком или каскад со сдвигом, направление.|Select several layers and tap “Stagger”: the clips line up end to end - the end of one matches the start of the next. Long press for settings: end to end with a gap or a cascade with an offset, and direction.
панель инструментов таймлайна (на телефоне - «Ещё» ⋮)|timeline toolbar (on a phone - “More” ⋮)
Плашки к флажкам и плейхеду|Clips to flags and playhead
«Плашка: флажки и плейхед» (значок линейки): начало или конец к плейхеду или флажку, обрезка, «Вписать между флажками» и «Точное время…» в секундах или кадрах.|“Clip: flags and playhead” (ruler icon): start or end to the playhead or a flag, trimming, “Fit between flags” and “Exact time…” in seconds or frames.
панель инструментов таймлайна|timeline toolbar
Маркеры кадров|Frame markers
«Маркер кадра» (флажок) ставит или убирает флажок на плейхеде, соседние кнопки прыгают к предыдущему и следующему флажку.|“Frame marker” (flag) adds or removes a flag at the playhead; the neighboring buttons jump to the previous and next flag.
Потяните серый хват на верхней границе таймлайна вверх или вниз. «Свернуть таймлайн» (⏏) прячет его до одной строки.|Drag the gray grip on the top edge of the timeline up or down. “Collapse timeline” (⏏) shrinks it to a single row.
первая строка таймлайна, справа|first timeline row, on the right
В «Действиях» (или ⊕ над списком слоёв) выберите «Камера (Pan & Zoom)». Камера - отдельный слой, её положение и масштаб можно анимировать ключами.|In “Actions” (or ⊕ above the layer list) choose “Camera (Pan & Zoom)”. The camera is a separate layer; its position and scale can be animated with keys.
Выберите камеру, измените X, Y, Scale X или Scale Y во вкладке «Свойства» и поставьте ключи «◆ Add Key». Движение вида пальцами без выделения не меняет экспорт.|Select the camera, change X, Y, Scale X or Scale Y in the “Properties” tab and set keys with “◆ Add Key”. Moving the view with your fingers without a selection does not change the export.
Привязка плейхеда и плашек|Snapping the playhead and clips
Нажмите «Магнит» на панели инструментов таймлайна. Плейхед при перетаскивании прилипает к ключам, маркерам и краям клипов, а края плашек - к флажкам, плейхеду и краям других плашек.|Tap “Magnet” on the timeline toolbar. While dragging, the playhead snaps to keys, markers and clip edges, and clip edges snap to flags, the playhead and edges of other clips.
Нажмите кнопку ещё раз, чтобы свободно перемещать плейхед и плашки.|Tap the button again to move the playhead and clips freely.
Включите «Мультивыбор», отметьте слои и нажмите «Сгруппировать (папка)». Группа вращается и масштабируется вокруг своей опорной точки.|Turn on “Multi-select”, check the layers and tap “Group (folder)”. A group rotates and scales around its own pivot.
«Привязать к родителю (Parent)» во вкладке «Свойства»: слой повторяет сдвиг, поворот и масштаб родителя. Все связи видны в окне «Иерархия трансформаций».|“Bind to parent” in the “Properties” tab: the layer follows the parent's move, rotation and scale. All links are shown in the “Transform hierarchy” window.
Жёлтый маркер на холсте перетаскивается; «Пивот в центр» во вкладке «Свойства» ставит точку в центр рамки. Пивот сохраняется в проекте и учитывается в экспорте.|The yellow marker on the canvas can be dragged; “Pivot to center” in the “Properties” tab puts the pivot in the center of the frame. The pivot is saved in the project and used in export.
Выберите слой и поставьте ключи на разных кадрах кнопкой «◆ Add Key». Двигайте ключи инструментом «Выделение ключей рамкой»; «Список ключей» показывает все ключи слоя.|Select a layer and set keys on different frames with the “◆ Add Key” button. Move keys with the “Box-select keys” tool; “Key list” shows all keys of the layer.
Включите «Показывать траекторию движения» в «Настройках»: путь опорной точки слоя рисуется на холсте. Траектория не экспортируется.|Turn on “Show Motion Path” in “Settings”: the path of the layer pivot is drawn on the canvas. The path is not exported.
Края, разрез и расширение клипа|Clip edges, split and extend
Границы клипа меняются перетаскиванием его краёв на таймлайне. «Разрезать клип» (ножницы) делит клип на плейхеде на две части, «Расширить клип» тянет клипы выделенных слоёв до конца сцены или проекта.|Clip bounds change by dragging its edges on the timeline. “Split clip” (scissors) splits the clip at the playhead into two parts, “Extend clip” stretches the clips of the selected layers to the end of the scene or project.
Кнопка сейчас не видна: выберите слой или откройте нужную панель или режим (на телефоне часть кнопок таймлайна - под «Ещё» ⋮).|The button is not visible right now: select a layer or open the right panel or mode (on a phone some timeline buttons are under “More” ⋮).
Слить в один слой|Merge into one layer
Сгруппировать (папка)|Group (folder)
Группы не сливаются: откройте группу и отметьте нужные слои внутри|Groups are not merged: open the group and check the layers inside it
Слой заблокирован|The layer is locked
Скрытый слой не сливается: включите глаз у всех сливаемых слоёв|A hidden layer is not merged: turn on the eye of every layer being merged
Слои изменились: повторите слияние|The layers changed: merge again
Слито в «{}», анимация сохранена. Часть верхнего слоя за рамкой нижнего обрезана (Undo вернёт)|Merged into “{}”, the animation is kept. The part of the upper layer outside the lower layer's frame was cut off (Undo restores it)
Слито в «{}»: анимация нижнего слоя сохранена, ключи верхних застыли на текущем кадре|Merged into “{}”: the lower layer's animation is kept, the upper layers' keys froze at the current frame
Слито в «{}»: ключи, кости и деформеры нижнего слоя сохранены|Merged into “{}”: the lower layer's keys, bones and deformers are kept
Слито в один слой «{}»|Merged into one layer “{}”
Скорость {}: плашка {} → {} кадров|Speed {}: clip {} → {} frames
Скорость {}: плашка {} → {} кадров, проект продлён до предела {} кадров|Speed {}: clip {} → {} frames, the project was extended to the limit of {} frames
Скорость {}: ключи и рисунки слоя пересчитаны, плашка {} → {} кадров, проект продлён до {} кадров|Speed {}: the layer's keys and drawings were retimed, clip {} → {} frames, the project was extended to {} frames
Скорость {}: ключи и рисунки слоя пересчитаны, плашка {} → {} кадров|Speed {}: the layer's keys and drawings were retimed, clip {} → {} frames
Подготовка Play…|Preparing Play…
Края клипа тянутся пальцем на таймлайне, выбранный клип можно перетащить за середину. Скорость 0.10x–3.0x: у звука и видео играет источник, у анимированного слоя пересчитывается время всех его ключей, рисунков и ключей времени символа (плашка растягивается, проект при нужде продлевается). Реверс работает для звука и видео; Цикл повторяет клип до конца проекта или сцены.|Drag the clip edges on the timeline with a finger; drag the selected clip by its middle to move it. Speed 0.10x–3.0x: sound and video play their source faster or slower, an animated layer has all its keys, drawings and symbol time keys retimed (the clip stretches, the project is extended if needed). Reverse works for sound and video; Loop repeats the clip to the end of the project or scene.
VibeToon: экспорт завершён|VibeToon: export finished
VibeToon: экспорт отменён|VibeToon: export cancelled
VibeToon: экспорт прерван|VibeToon: export interrupted
VibeToon: экспорт не удался|VibeToon: export failed
VibeToon: экспорт ждёт {} %|VibeToon: export waiting {} %
VibeToon: экспорт ждёт|VibeToon: export waiting
Работа приостановлена · вернитесь в VibeToon, чтобы продолжить|Work is paused · return to VibeToon to continue
Сохранено: {}|Saved: {}
Файл сохранён в папку проекта|The file was saved in the project folder
Файл не записан|No file was written
Не удалось записать файл|Could not write the file
Нажмите, чтобы открыть VibeToon|Tap to open VibeToon
Приложение было закрыто, экспорт остановлен. Откройте проект и запустите экспорт снова|The app was closed and the export stopped. Open the project and start the export again
Экран редактора закрылся во время экспорта. Запустите экспорт снова|The editor screen closed during the export. Start the export again
Прошлый экспорт не завершился: приложение было закрыто системой. Запустите экспорт снова|The previous export did not finish: the system closed the app. Start the export again
Дождитесь окончания экспорта или отмените его|Wait for the export to finish or cancel it
Итоги экспорта|Export results
Отменить экспорт|Cancel export
Экспорт завершён|Export finished
Экспорт отменён|Export cancelled
Экспорт прерван|Export interrupted
Экспорт не удался|Export failed
Проект: {}|Project: {}
Открыть проект|Open project
Не удалось открыть картинку референса|Could not open the reference image
Перетащите, чтобы передвинуть окно|Drag to move the window
Референс|Reference
Заменить картинку|Replace image
Развернуть окно|Expand window
Свернуть окно|Collapse window
Закрыть референс|Close reference
Потяните, чтобы изменить размер|Drag to resize
Окно референса…|Reference window…
Окно референса|Reference window
«Действия» → «Окно референса…»: выберите картинку-образец, и она появится в небольшом окне поверх редактора - поза, пропорции и цвета всегда перед глазами. Окно тянется за шапку, уголок меняет размер, кнопка с чёрточкой сворачивает его в полоску, крестик ✕ закрывает. В сцену, проект и экспорт референс не попадает.|“Actions” → “Reference window…”: pick a sample image and it appears in a small window over the editor, keeping the pose, proportions and colors in view. Drag the window by its header, resize it with the corner, the dash button collapses it to a strip, the ✕ closes it. The reference never goes into the scene, the project or the export.
Картинка-образец поверх холста|A sample image over the canvas
Откройте окно|Open the window
Откройте «Действия» (сверху слева) и выберите «Окно референса…», затем картинку в системном окне выбора файлов (PNG, JPEG или WebP). Она появится в небольшом окне поверх редактора.|Open “Actions” (top left) and choose “Reference window…”, then pick an image in the system file picker (PNG, JPEG or WebP). It appears in a small window over the editor.
Зачем оно|Why it helps
Образец всегда перед глазами: по нему удобно рисовать позу, силуэт и пропорции, сверять цвета и детали с модель-листом - не переключаясь в галерею и не добавляя картинку слоем в проект.|The sample stays in view: draw the pose, silhouette and proportions from it, check colors and details against a model sheet - without switching to the gallery or adding the picture to the project as a layer.
Передвиньте и измените размер|Move and resize
Тяните окно за шапку со словом «Референс» - оно не уходит за край экрана. Уголок справа внизу меняет размер, картинка сохраняет пропорции. Положите окно туда, где оно не мешает рисовать.|Drag the window by the header labeled “Reference” - it stays on screen. The bottom-right corner resizes it, and the picture keeps its proportions. Put the window where it doesn't get in the way of drawing.
Сверните, замените, закройте|Collapse, replace, close
Кнопка с чёрточкой в шапке сворачивает окно в узкую полоску, кнопка-квадрат разворачивает обратно. Значок картинки заменяет образец, крестик ✕ закрывает окно.|The dash button in the header collapses the window to a narrow strip, the square button expands it again. The image icon replaces the sample, the ✕ closes the window.
Не часть сцены|Not part of the scene
Референс - только окно интерфейса: его нет в слоях, на холсте, в «Отменить», в файле проекта и в экспорте. При переходе к другому проекту окно остаётся, пока вы не закроете его крестиком.|The reference is just an interface window: it is not in the layers, on the canvas, in “Undo”, in the project file or in the export. When you switch to another project the window stays until you close it with the ✕.
Картинка уменьшается до 1024 px по длинной стороне - окно почти не занимает память.|The picture is scaled down to 1024 px on the long side, so the window uses almost no memory.
Нужен образец прямо в кадре? Добавьте его слоем: «Действия» → «Изображение (PNG, JPG)».|Need the sample inside the frame? Add it as a layer: “Actions” → “Image (PNG, JPG)”.
Перетащите, чтобы передвинуть подсказку|Drag to move the hint
Свернуть подсказку|Collapse the hint
Развернуть подсказку|Expand the hint
Закрыть урок|Close the lesson
Шаг {} из {}: {}|Step {} of {}: {}
Не удалось создать символ: {}|Could not create the symbol: {}
Для «Слоёв как кадров» нужны минимум два обычных слоя: символ «Символ {}» создан стопкой|“Layers as frames” needs at least two plain layers: symbol “Symbol {}” was created as a stack
Имя проекта не может быть пустым|The project name cannot be empty
Не удалось переименовать проект|Could not rename the project
Не удалось создать копию проекта|Could not duplicate the project
Не удалось удалить проект|Could not delete the project
Не удалось удалить проектов: {}|Projects that could not be deleted: {}
Максимальная длина рисунка: {} кадров|Maximum drawing length: {} frames
Выберите слой, чтобы очистить его|Select a layer to clear it
Очистить можно рисованный или векторный слой|Only a drawing or vector layer can be cleared
Остановите воспроизведение|Stop playback first
Слой уже пуст|The layer is already empty
Очистить слой|Clear layer
Очистить слой «{}»?|Clear the layer “{}”?
Рисунок можно вернуть кнопкой «Отменить»|You can bring the drawing back with “Undo”
Слой очищен: «Отменить» вернёт рисунок|Layer cleared: “Undo” brings the drawing back
Меньше|Smaller
Больше|Larger
Шаг {} из {}|Step {} of {}
Предыдущий шаг|Previous step
Следующий шаг|Next step
Рисунок временно не читается из видеопамяти. Подождите секунду и повторите.|The drawing can't be read from video memory right now. Wait a second and try again.
Рисунок слоя не удалось записать на диск (нет места или доступа). Освободите место и повторите.|The layer drawing could not be written to storage (no space or no access). Free up space and try again.
Файл проекта не удалось записать (нет места или ошибка памяти). Освободите место и повторите.|The project file could not be written (no space or a storage error). Free up space and try again.
После сбоя видеопамяти сохранение остановлено, чтобы не испортить проект. Сохраните копию или выйдите.|Saving is paused after a video memory failure so the project isn't damaged. Save a copy or leave.
Не удалось сохранить копию .tsproj: нет места|Could not save the .tsproj backup: no space left
Не удалось сохранить копию .tsproj: файл не записан|Could not save the .tsproj backup: the file was not written
Копия .tsproj сохранена из последнего сохранения: последние правки в неё не вошли|The .tsproj backup was saved from the last save: the latest edits are not included
Подождите: идёт операция со слоем, затем выйдите снова|Please wait: a layer operation is running, then leave again
Рисунок ещё не сохранён: действие с кадром отменено, рисунок цел. Повторите через секунду|The drawing isn't saved yet: the frame action was cancelled, the drawing is intact. Try again in a second
Выйти без последних правок?|Leave without the latest edits?
Проект не сохранён|Project not saved
Несохранённые правки будут потеряны. Проект откроется таким, каким был при последнем сохранении.|Unsaved edits will be lost. The project will open as it was at the last save.
Сохраните копию .tsproj, чтобы не потерять проект. Последние правки, которые не удалось сохранить, в копию не войдут.|Save a .tsproj copy so you don't lose the project. The latest edits that could not be saved won't be in the copy.
Выйти без правок|Leave without edits
Повторить сохранение|Retry saving
Сохранить копию .tsproj|Save .tsproj copy
Выйти без последних правок|Leave without the latest edits
Остаться в проекте|Stay in the project
Слишком много нажатий Undo/Redo подряд: дождитесь выполнения|Too many Undo/Redo presses in a row: wait for them to finish
Undo/Redo не выполнены: идёт другая операция. Повторите|Undo/Redo not applied: another operation is running. Try again
Кадр сменился во время операции: пиксели не изменены|The frame changed during the operation: pixels unchanged
Фрагмент выходит за границу слоя: уменьшите его или вырежьте в новый слой|The fragment goes past the layer edge: make it smaller or cut it to a new layer
Фрагмент целиком ушёл бы за край рисунка: пиксели не изменены|The whole fragment would leave the drawing: pixels unchanged
Рамка вырождена или масштаб вне пределов: пиксели не изменены|The box is degenerate or the scale is out of range: pixels unchanged
Недостаточно памяти для операции; пиксели не изменены|Not enough memory for the operation; pixels unchanged
Операция не выполнена: пиксели не изменены|Operation not performed: pixels unchanged
Выделение на другом слое: выберите его слой|The selection is on another layer: select that layer
Рисунок кадра ещё загружается, повторите|The frame drawing is still loading, try again
Размер рисунка не совпадает с выделением: выделите заново|The drawing size does not match the selection: select again
Часть фрагмента за краем рисунка обрезана (Undo вернёт)|Part of the fragment past the drawing edge was clipped (Undo restores it)
У покадрового слоя фрагмент переносится и трансформируется прямо на кадре; в новый слой его пока не вырезать|On a frame-by-frame layer the fragment is moved and transformed right on the frame; it cannot be cut to a new layer yet
Слой изменился: кадр не добавлен|The layer changed: frame not added
Рисунок кадра не загружен: не хватает памяти видеокарты. Слой показывает прежний рисунок|The frame drawing was not loaded: not enough GPU memory. The layer shows the previous drawing
Нет места для нового кадра: достигнута наибольшая длительность проекта|No room for a new frame: the project has reached its maximum length
Нет места: достигнута наибольшая длительность проекта|No room: the project has reached its maximum length
{} · проект удлинён до {} кадров|{} · project extended to {} frames
Длина рисунка: {} · следующие рисунки сдвинуты ({})|Drawing length: {} · following drawings shifted ({})
Рисунок нельзя перенести сюда|The drawing cannot be moved here
Рисунки поменялись местами: {} ⇄ {}|Drawings swapped: {} ⇄ {}
Рисунок перенесён: {} → {}|Drawing moved: {} → {}
Пиксели этого шага не восстановлены: размер рисунка изменился|The pixels of this step were not restored: the drawing size changed
Импортировано картинок: {}|Images imported: {}
Импортировано картинок: {} из {}. Ошибки: {}|Images imported: {} of {}. Errors: {}
Картинки не импортированы. Ошибки: {}|No images imported. Errors: {}
формат не поддерживается (нужен PNG или JPEG)|unsupported format (PNG or JPEG required)
GIF импортируется по одному (анимация)|GIF files are imported one at a time (animation)
превышен лимит файлов за раз|too many files at once
файл повреждён или не читается|the file is damaged or unreadable
не хватает памяти для картинки|not enough memory for the image
проект закрыт во время импорта|the project was closed during import
Интерполяция штриха|Stroke interpolation
Мягкая|Soft
Сильная|Strong
Какой кривой соединяются точки касания. «Мягкая» (по умолчанию, как раньше) - плавная кривая точно через точки, «Сильная» - ещё ровнее: гасит дрожание руки и слегка скругляет острые углы, «Выкл» - прямые отрезки (пиксель-арт, быстрые дуги станут ломаными). Работает с кистью, ластиком, стабилизацией и симметрией; линейка и градиент - по точным точкам|How touch points are joined. “Soft” (default, as before) is a smooth curve exactly through the points, “Strong” is even smoother: it damps hand jitter and slightly rounds sharp corners, “Off” uses straight segments (pixel art; fast arcs become polylines). Works with the brush, eraser, stabilization and symmetry; the ruler and gradient use exact points
Устройство не поддерживает OpenGL ES 3.0: холст VibeToon на нём не работает. Нужен Android 8.0+ с графикой OpenGL ES 3.0 (большинство устройств с 2014 года)|This device does not support OpenGL ES 3.0: the VibeToon canvas cannot run on it. Android 8.0+ with OpenGL ES 3.0 graphics is required (most devices since 2014)
Открыть всё равно|Open anyway
«Выделение ключей рамкой»: обведите ромбы ключей - появится строка действий. «Копировать» запоминает ключи, «Вырезать» запоминает и убирает, «Вставить» ставит их с кадра плейхеда, «Дублировать» - сразу после выделенных. «Кривые (Easing)» открывает график плавности: тяните узел и его усики. Подробно - урок про ключи и графики.|“Box-select keys”: draw around the key diamonds and an action row appears. “Copy” remembers the keys, “Cut” remembers and removes them, “Paste” places them starting at the playhead frame, “Duplicate” right after the selected ones. “Curves (Easing)” opens the smoothness graph: drag a node and its handles. Details are in the lesson on keys and graphs.
«Дублировать» ставит копию выделенных ключей сразу после последнего выделенного кадра - удобно повторить движение. Скопированное раньше при этом остаётся: «Вставить» вставит прежние ключи. «Растянуть ×2», «Сжать ÷2» и «Реверс» меняют темп и направление выделенных ключей.|“Duplicate” places a copy of the selected keys right after the last selected frame, handy for repeating a motion. Whatever you copied before stays: “Paste” still inserts the earlier keys. “Stretch ×2”, “Compress ÷2” and “Reverse” change the tempo and direction of the selected keys.
«Копировать кривую» запоминает плавность выделенного ключа, «Вставить кривую» даёт её всем выделенным ключам. В окне графика меню ⋮ в заголовке: «Копировать», «Вставить» и «Сохранить…» - кривая попадёт в «Пресеты» → «Мои кривые» и будет доступна во всех проектах.|“Copy curve” remembers the easing of the selected key, “Paste curve” gives it to all selected keys. In the graph window, the ⋮ menu in the title has “Copy”, “Paste” and “Save…” - the curve goes to “Presets” → “My curves” and is available in every project.
«Копировать» запоминает выделенные ключи вместе со всеми свойствами слоя на этих кадрах. «Вырезать» запоминает и убирает их. Поставьте плейхед и нажмите «Вставить»: самый ранний ключ встанет на кадр плейхеда, расстояния между ключами сохранятся. Если на нужных кадрах уже есть ключи или вставка выходит за конец проекта, ничего не меняется и появляется подсказка.|“Copy” remembers the selected keys with all layer properties on those frames. “Cut” remembers and removes them. Place the playhead and tap “Paste”: the earliest key lands on the playhead frame and the spacing between keys is kept. If the target frames already have keys or the paste runs past the end of the project, nothing changes and a hint appears.
Вставка на другой слой|Paste onto another layer
Выберите фигуру, поставьте плейхед на первый кадр и нажмите «◆ Add Key». Передвиньте плейхед дальше, сдвиньте фигуру и снова нажмите «◆ Add Key». На дорожке слоя появятся ромбы - это ключи.|Select a shape, put the playhead on the first frame and tap “◆ Add Key”. Move the playhead further, move the shape and tap “◆ Add Key” again. Diamonds appear on the layer track: these are keys.
Выбранный узел - жёлтый, у него красный усик (In) и синий (Out). Палец берёт ближайшую к нему точку, касание прямо по жёлтому узлу всегда берёт сам узел, и до отпускания двигается только она - соседние точки не сдвигаются. Двойной тап по линии - новый узел. Долгое нажатие на узел без движения и отпускание - удалить. Точные числа - поля X и Y.|The selected node is yellow, with a red handle (In) and a blue one (Out). Your finger grabs the point closest to it, a touch right on the yellow node always grabs the node itself, and only that point moves until you lift the finger: neighbouring points stay put. Double-tap the line to add a node. Long-press a node without moving and release to delete it. Exact numbers go in the X and Y fields.
Выделите ключи|Select keys
Выделите один ромб: во вкладке «Свойства» появится «Кривая ключа» с чипами «Линейно», «Плавное начало», «Плавный конец», «Плавно и там и там», «Ступенька (Hold)» и «График…». Меняется только переход от этого ключа до следующего. Для нескольких ключей сразу - кнопка «Общая кривая» в строке действий.|Select one diamond: the “Properties” tab shows “Key curve” with the chips “Linear”, “Ease in”, “Ease out”, “Ease in-out”, “Step (Hold)” and “Graph…”. Only the transition from this key to the next one changes. For several keys at once use the “Shared curve” button in the action row.
Каждое действие отменяется одним «Отменить».|Each action is undone with a single “Undo”.
Ключи времени символа (маркеры рта, смены формы) копируются теми же кнопками, а их плавность - кнопкой «График…» в строке действий.|Symbol time keys (mouth markers, form changes) are copied with the same buttons, and their smoothness is set with the “Graph…” button in the action row.
Ключи и графики|Keys and graphs
Ключи: копировать, вставить, график|Keys: copy, paste, graph
Копировать ключи и настроить плавность|Copy keys and tune smoothness
Копировать, Вырезать, Вставить|Copy, Cut, Paste
Крайние узлы (начало и конец) закреплены: тянутся только их усики.|The end nodes (start and finish) are fixed: only their handles can be dragged.
Кривая одного ключа и «График…»|One key's curve and “Graph…”
Кривые (Easing): плавность|Curves (Easing): smoothness
Нажмите «Выделение ключей рамкой» и обведите ромбы пальцем - или зажмите ромб, чтобы добавить его к выделению. «Выбрать все ключи слоя» берёт все ключи выбранного слоя. Короткий тап по выделенному ромбу снимает выделение с него, «✕ Снять выделение» - со всех.|Tap “Box-select keys” and draw around the diamonds with your finger, or long-press a diamond to add it to the selection. “Select all layer keys” takes every key of the selected layer. A short tap on a selected diamond deselects it, “✕ Deselect” deselects all.
Нажмите «Играть»: движение между ключами идёт по выбранной кривой. Во время проигрывания действия с ключами недоступны - сначала пауза.|Tap “Play”: the motion between keys follows the chosen curve. Key actions are unavailable during playback, so pause first.
Палец берёт ближайшую точку и до отпускания двигает только её. Двойной тап по линии — новый узел, долгое нажатие на узел без движения — удалить. Тяните узел и красный (In) / синий (Out) усики: так делают S-образные кривые, пружины и затухание. Время → вправо, значение ↑ вверх.|Your finger grabs the closest point and moves only that point until you lift it. Double-tap the line to add a node, long-press a node without moving to delete it. Drag the node and the red (In) / blue (Out) handles to make S-curves, springs and decay. Time → right, value ↑ up.
Перенести кривую на другие ключи|Move a curve to other keys
Поставьте ключи|Set keys
Поставьте плейхед на ключ и нажмите «Кривые (Easing)» на панели инструментов таймлайна (на телефоне - за кнопкой «Ещё»). Откроется «Кривая плавности»: вправо идёт время до следующего ключа, вверх - значение. «Пресеты» дают готовые кривые: Ease In (плавный старт), Ease Out (плавная остановка), Ease In-Out, Bounce (отскок), Elastic (пружина).|Put the playhead on a key and tap “Curves (Easing)” in the timeline toolbar (on a phone it is behind the “More” button). “Easing curve” opens: time to the next key runs to the right, the value goes up. “Presets” offer ready curves: Ease In (soft start), Ease Out (soft stop), Ease In-Out, Bounce, Elastic (spring).
Скопируйте ключи одного слоя, выберите другой слой и нажмите «Вставить» - движение перейдёт на него. Так переносится трансформация: положение, поворот, масштаб. Ключи деформаций (сетка, пины) и эффектов на другой слой не переносятся: вставка не выполнится, появится подсказка, ничего не изменится.|Copy the keys of one layer, select another layer and tap “Paste”: the motion moves over to it. This transfers the transform: position, rotation, scale. Keys of deformations (mesh, pins) and effects are not transferred to another layer: the paste is refused, a hint appears and nothing changes.
Точку можно взять рядом с ней, а не точно по центру: она не прыгает под палец, а едет вместе с ним.|You can grab a point near it rather than dead centre: it does not jump under the finger but travels along with it.
Узлы и усики на графике|Nodes and handles on the graph
строка действий с ключами (над дорожками)|key action row (above the tracks)
строка действий с ключами|key action row
Кисть создана|Brush created
Копия создана|Copy created
Кисть удалена|Brush deleted
Нет своих кистей для экспорта|No custom brushes to export
Песочница заполнена: нажмите «Очистить»|Sandbox is full: tap Clear
Кисть не найдена|Brush not found
Скорость → толщина: {}|Speed → thickness: {}
Скорость → толщина|Speed → thickness
100 - выключено. Меньше 100 - быстрый штрих тоньше, больше 100 - толще. Ползунок до 200; в панели кисти («Скор.») можно задать до 500, для аэрографа и скринтона - до 1000. Скорость считается в dp экрана и не зависит от зума; нажим, наклон, стабилизация и интерполяция работают вместе с ней|100 is off. Below 100 a fast stroke gets thinner, above 100 thicker. The slider goes to 200; in the brush bar (Spd) you can set up to 500, or 1000 for airbrush and screentone. Speed is measured in screen dp and does not depend on zoom; pressure, tilt, stabilization and interpolation work together with it
Скор.|Spd
Конструктор кистей…|Brush studio…
Конструктор кистей|Brush studio
Конструктор кистей доступен в открытом проекте|The brush studio is available in an open project
Удалить кисть?|Delete brush?
Новая|New
Импорт…|Import…
Экспорт кисти…|Export brush…
Экспорт всех…|Export all…
Своих кистей пока нет: «Новая» создаёт кисть из текущих настроек|No custom brushes yet: New creates a brush from the current settings
Песочница: пробный холст|Sandbox: test canvas
Проведите здесь, чтобы попробовать кисть|Draw here to try the brush
Сбросить кисть|Reset brush
Основные|Basic
Форма|Shape
Разброс|Jitter
Тип кисти|Brush type
Текстура узора|Pattern texture
Динамика|Dynamics
Толщина в начале|Start thickness
Толщина в конце|End thickness
Непрозрачность в начале|Start opacity
Непрозрачность в конце|End opacity
Длина начала|Start length
Длина конца|End length
Принудительное сужение|Forced taper
Без него концы сужаются только у пальца; у пера толщину задаёт нажим|Without it only finger strokes taper; with a stylus pressure sets the thickness
Кончик|Tip
Инвертировать картинку|Invert image
Сила кончика|Tip strength
Начальный угол|Initial angle
Поворот по штриху|Follow stroke rotation
Соотношение сторон|Aspect ratio
Сглаживание формы|Shape smoothing
Жёсткость|Hardness
Интервал|Spacing
Положение поперёк|Sideways position
Не дальше толщины кисти|Within brush thickness
Оттенок|Hue
Обычный штамп одним цветом|Plain single-colour stamp
Края темнее середины, мазки накапливаются, как акварель|Edges darker than the centre, strokes build up like watercolour
Вторая кисть: текстура узора проступает внутри каждого штампа (нужен узор)|Dual brush: the pattern texture shows inside every stamp (needs a pattern)
Узор|Pattern
По холсту|Canvas
По штампу|Per stamp
Непрозрачность узора|Pattern opacity
Нижний предел|Lower limit
Сглаживание узора|Pattern smoothing
100 - как в общей настройке пера. Меньше 100 - быстрый штрих тоньше, больше - толще|100 uses the global stylus setting. Below 100 a fast stroke gets thinner, above it thicker
Скорость → непрозрачность|Speed → opacity
Скорость → размытие|Speed → blur
Нажим → толщина|Pressure → thickness
Нажим → непрозрачность|Pressure → opacity
Нажим → размытие|Pressure → blur
Подстройка нажима|Pressure adjustment
Мин. толщина|Min thickness
Макс. толщина|Max thickness
Режим смешивания|Blend mode
Ластик всегда стирает обычным способом|The eraser always erases normally
Моно|Mono
Акварель|Watercolor
Двойная|Dual
Сложение|Add
Позади|Behind
Выбрать картинку…|Choose image…
Текстура не найдена: кисть рисует без неё|Texture not found: the brush draws without it
Экран (смешивание)|Screen
Текстура кисти повреждена: это не PNG|Brush texture is damaged: not a PNG
Текстура кисти: неподдерживаемый PNG (нужен 8-битный, без чересстрочности)|Brush texture: unsupported PNG (8-bit, non-interlaced required)
Текстура кисти слишком маленькая (нужно не меньше 4×4 px)|Brush texture is too small (at least 4×4 px required)
Текстура кисти слишком большая (больше 2048×2048 px)|Brush texture is too large (over 2048×2048 px)
Текстура кисти повреждена: данные PNG не читаются|Brush texture is damaged: PNG data cannot be read
Текстура кисти пустая: на картинке нет формы|Brush texture is empty: the image has no shape
Не хватает места для текстур кистей: удалите ненужные кисти или возьмите картинку меньше|Not enough room for brush textures: delete unused brushes or use a smaller image
Файл слишком большой (больше 4 МБ)|File is too large (over 4 MB)
Ландшафт|Landscape
Портрет|Portrait
Превью холста|Canvas preview
Масштаб интерфейса: {}%|UI scale: {}%
Масштаб интерфейса|UI scale
Планшет: от 90 до 125%|Tablet: 90 to 125%
Телефон, ландшафт: от 80 до 110%|Phone, landscape: 80 to 110%
Телефон, портрет: от 85 до 120%|Phone, portrait: 85 to 120%
Сейчас действует: {}% - больше не помещается на этом экране|Currently applied: {}% - more does not fit on this screen
Скрывать рамку выделения при рисовании|Hide selection frame while drawing
Жёлтая рамка выбранного слоя не мешает, пока выбрана кисть или ластик; выделение и история не меняются|The yellow frame of the selected layer stays hidden while the brush or eraser is active; selection and history are unchanged
Выбор лассо|Lasso selection
Чип «Лассо» над холстом: обведите пальцем слои руки - выберутся все видимые слои внутри контура, они подсветятся рамкой. Нажмите «Привязать (…)» - в скобках число выбранных слоёв; крестик рядом сбрасывает выбор.|The “Lasso” chip above the canvas: circle the arm layers with a finger - all visible layers inside the outline get selected and outlined. Tap “Bind (…)” - the number in brackets is how many layers are selected; the cross next to it clears the selection.
Чип «Точечный выбор»: касайтесь конкретных слоёв, соседние не захватываются. Короткое касание добавляет слой или снимает его, долгое нажатие (удерживайте полсекунды) только добавляет - так выбор случайно не сбросить. Протяжка двигает холст. Затем «Привязать (…)».|The “Point select” chip: tap specific layers, neighbors are not picked up. A short tap adds or removes a layer, a long press (hold for half a second) only adds - so the selection cannot be cleared by accident. Dragging moves the canvas. Then “Bind (…)”.
Привязка работает в режиме Bind Pose; кость выбирается инструментом «Кости».|Binding works in Bind Pose mode; the bone is selected with the “Bones” tool.
Привязать (…)|Bind (…)
чип над холстом при инструменте «Лассо»|chip above the canvas while the “Lasso” tool is active
над холстом, когда выбраны слои|above the canvas when layers are selected
Сейчас не видно: «{}» - {}|Not visible right now: “{}” - {}
Лассо-заливка|Lasso fill
Лассо-заливка: обведите область - при отпускании контур замкнётся и зальётся цветом кисти|Lasso fill: outline an area - on release the outline closes and fills with the brush color
Цвет кисти|Brush color
Стирать|Erase
Предыдущая заливка ещё считается, повторите|The previous fill is still being calculated, try again
Вид холста изменился во время обводки: заливка отменена|The canvas view changed while outlining: fill canceled
Контур слишком мал или вне слоя: обведите область побольше|The outline is too small or outside the layer: outline a larger area
Выключить звук|Mute sound
Включить звук|Unmute sound
Палец: нажима нет - «Нажим → …» не действуют, концы штриха сужаются по «Длина начала» и «Длина конца»|Finger: no pressure - "Pressure → …" have no effect; stroke ends taper by "Start length" and "End length"
Нужна картинка кончика: «Выбрать картинку…» выше|Needs a tip image: "Choose image…" above
Нужна картинка узора: «Выбрать картинку…» выше|Needs a pattern image: "Choose image…" above
Угол виден у кончика-картинки, квадрата или сплющенного штампа (Соотношение сторон меньше 100%)|The angle shows on an image tip, a square or a flattened stamp (Aspect ratio below 100%)
Действует вместе с «Положение поперёк»|Works together with "Sideways position"
Нажим есть только у пера: пальцем не действует|Only a pen has pressure: no effect with a finger
Двойная кисть без узора рисует как моно: выберите картинку на вкладке «Текстура узора»|A dual brush without a pattern draws like mono: choose an image on the "Pattern texture" tab
Кисть сохранена и выбрана: {}|Brush saved and selected: {}
Конструктор кистей: от меню до файла .vtbrush|Brush studio: from the menu to a .vtbrush file
Включите кисть|Turn on the brush
Нажмите «Кисть» на панели инструментов: над холстом появится панель кисти - размер, непрозрачность и кнопка меню кистей. Урок идёт в учебном проекте, холст можно смело пачкать.|Tap "Brush" on the toolbar: the brush panel appears above the canvas - size, opacity and the brush menu button. The lesson runs in a practice project, so feel free to mess up the canvas.
Меню кистей|Brush menu
Кнопка с превью мазка на панели кисти открывает меню кистей: готовые кисти и свои. Урок откроет его сам.|The button with a stroke preview on the brush panel opens the brush menu: built-in and custom brushes. The lesson opens it for you.
панель кисти над холстом, кнопка с превью мазка|brush panel above the canvas, the button with a stroke preview
Свои кисти: значок ⋮|Custom brushes: the ⋮ icon
В меню кистей справа вверху - значок ⋮. За ним свои кисти: сохранить текущую, импорт, экспорт и конструктор.|The brush menu has a ⋮ icon at the top right. Behind it are custom brushes: save current, import, export and the studio.
меню кистей, значок ⋮ справа вверху|brush menu, the ⋮ icon at the top right
В меню ⋮ выберите «Конструктор кистей…». Откроется окно: свои кисти, песочница для пробы и вкладки параметров.|In the ⋮ menu choose "Brush studio…". A window opens: custom brushes, a sandbox to try them and parameter tabs.
меню ⋮ в меню кистей|the ⋮ menu in the brush menu
Новая кисть|New brush
«Новая» создаёт кисть из текущих настроек, «Дублировать» - копию выбранной, «Удалить» убирает её. Все правки остаются черновиком, пока не нажата «Сохранить».|"New" creates a brush from the current settings, "Duplicate" copies the selected one, "Delete" removes it. All edits stay a draft until you tap "Save".
конструктор кистей, ряд кнопок сверху|brush studio, the button row at the top
конструктор кистей, под песочницей|brush studio, below the sandbox
Вкладка «Основные»: «Толщина», «Непрозрачность», «Размытие» и концы штриха - «Толщина в начале», «Длина начала», «Толщина в конце», «Длина конца». Концы сужаются и у пальца, и у пера; у пера сужение ещё и умножается на нажим.|The "Basic" tab: "Thickness", "Opacity", "Blur" and stroke ends - "Start thickness", "Start length", "End thickness", "End length". The ends taper with both a finger and a pen; with a pen the taper is also multiplied by pressure.
вкладки конструктора кистей|brush studio tabs
Параметры вкладки|Tab parameters
конструктор кистей, под вкладками|brush studio, below the tabs
Вкладка «Форма»: «Кончик» → «Выбрать картинку…» делает штамп из своей картинки, «Сила кончика» смешивает её с кругом. «Начальный угол» и «Поворот по штриху» поворачивают штамп, «Соотношение сторон» сплющивает, «Интервал» - шаг между штампами: меньше - сплошнее.|The "Shape" tab: "Tip" → "Choose image…" makes the stamp from your image, "Tip strength" blends it with a circle. "Initial angle" and "Follow stroke rotation" turn the stamp, "Aspect ratio" flattens it, "Spacing" is the step between stamps: smaller is more solid.
Вкладка «Разброс»: случайные отклонения каждого штампа - «Положение поперёк» (с «Не дальше толщины кисти»), «Толщина», «Непрозрачность», «Интервал», «Угол» и цвет: «Оттенок», «Насыщенность», «Яркость».|The "Jitter" tab: random variation of each stamp - "Sideways position" (with "Within brush thickness"), "Thickness", "Opacity", "Spacing", "Angle" and color: "Hue", "Saturation", "Brightness".
Вкладка «Тип кисти»: «Моно» - обычный штамп, «Акварель» - светлая середина и тёмная кайма, мазки копятся, «Двойная» - узор проступает внутри каждого штампа (нужна картинка узора).|The "Brush type" tab: "Mono" is a plain stamp, "Watercolor" has a light center and a dark rim and strokes build up, "Dual" shows the pattern inside each stamp (needs a pattern image).
Вкладка «Текстура узора»: «Узор» → «Выбрать картинку…». «По холсту» - узор лежит на бумаге, «По штампу» - едет со штампом. «Непрозрачность узора», «Нижний предел», «Масштаб», «Угол», «Смещение X» и «Смещение Y» настраивают его вид.|The "Pattern texture" tab: "Pattern" → "Choose image…". "Canvas" keeps the pattern on the paper, "Per stamp" moves it with the stamp. "Pattern opacity", "Lower limit", "Scale", "Angle", "Offset X" and "Offset Y" tune its look.
Вкладка «Динамика»: «Скорость → толщина», «Скорость → непрозрачность», «Скорость → размытие» зависят от быстроты штриха. «Нажим → толщина», «Нажим → непрозрачность» и «Подстройка нажима» действуют только у пера: у пальца нажима нет.|The "Dynamics" tab: "Speed → thickness", "Speed → opacity", "Speed → blur" depend on how fast you draw. "Pressure → thickness", "Pressure → opacity" and "Pressure adjustment" work only with a pen: a finger has no pressure.
Вкладка «Настройки»: «Мин. толщина» и «Макс. толщина» ограничивают штамп при любом нажиме и скорости; «Режим смешивания» - как мазок ложится на рисунок: «Обычный», «Сложение», «Экран (смешивание)», «Позади».|The "Settings" tab: "Min thickness" and "Max thickness" limit the stamp at any pressure and speed; "Blend mode" is how the stroke lies on the drawing: "Normal", "Add", "Screen", "Behind".
Песочница|Sandbox
Проведите по белому полю - это песочница: мазок рисуется черновиком кисти, проект не меняется. После любого ползунка пробные мазки перерисовываются сами. «Очистить» стирает поле, «Сбросить кисть» возвращает все параметры по умолчанию. В портрете «Свернуть песочницу» убирает поле - ползункам больше места.|Draw on the white area - this is the sandbox: the stroke uses the draft brush and the project does not change. After any slider the test strokes redraw by themselves. "Clear" wipes the area, "Reset brush" restores all parameters to defaults. In portrait, "Collapse sandbox" hides the area - more room for the sliders.
конструктор кистей, белое поле|brush studio, the white area
под песочницей|below the sandbox
Сохраните и рисуйте|Save and draw
«Сохранить» записывает кисть и сразу выбирает её для холста. Закройте окно кнопкой «Готово» и рисуйте: кисть появится и в меню кистей.|"Save" stores the brush and selects it for the canvas right away. Close the window with "Done" and draw: the brush also appears in the brush menu.
конструктор кистей, справа от заголовка|brush studio, right of the title
Файл .vtbrush|.vtbrush file
«Экспорт кисти…» сохраняет выбранную кисть файлом .vtbrush вместе с картинками кончика и узора, «Экспорт всех…» - все свои кисти, «Импорт…» добавляет кисти из файла. Так кистями делятся и переносят их на другое устройство.|"Export brush…" saves the selected brush as a .vtbrush file with its tip and pattern images, "Export all…" saves all custom brushes, "Import…" adds brushes from a file. This is how you share brushes and move them to another device.
Ползунок конструктора двигается только протяжкой вбок, если сначала задержать на нём палец: быстрый свайп в любую сторону прокручивает список параметров и значения не меняет.|A studio slider moves only when you rest your finger on it first and then drag sideways: a quick swipe in any direction scrolls the parameter list and does not change values.
Подсказка под ползунком объясняет, почему он сейчас не влияет на штрих: нет картинки, круглый штамп или палец без нажима.|The hint under a slider explains why it does not affect the stroke right now: no image, a round stamp or a finger without pressure.
Концы сужаются и у пальца, и у пера: у пера сужение умножается на нажим|The ends taper with both a finger and a pen: with a pen the taper is multiplied by pressure
Перо: толщину и непрозрачность задаёт нажим, концы штриха сужаются по «Длина начала» и «Длина конца»|Pen: pressure sets thickness and opacity, the stroke ends taper by "Start length" and "End length"
Выберите растровый слой с рисунком|Select a raster layer with a drawing
Замок оси|Axis lock
Нечего отзеркалить: слой пуст или отражение выходит за его края|Nothing to mirror: the layer is empty or the reflection falls outside it
Ось закреплена: снимите замок, чтобы повернуть|The axis is locked: remove the lock to rotate it
Ось симметрии закреплена|Symmetry axis locked
Ось симметрии освобождена: в режиме правки её можно двигать и поворачивать|Symmetry axis unlocked: in edit mode you can move and rotate it
Отзеркалить существующий слой|Mirror existing layer
Поворот оси, °|Axis rotation, °
Слой отзеркалён по оси симметрии|Layer mirrored about the symmetry axis
Сначала включите симметрию: ось X, ось Y, обе или радиальную|Turn on symmetry first: X axis, Y axis, both or radial
Включён «Замок прозрачности»: снимите его, чтобы отзеркалить слой|“Alpha lock” is on: turn it off to mirror the layer
Базовые|Basic
Плавность|Easing
Перелёт|Overshoot
Физика|Physics
Безье|Bezier
Синус: разгон|Sine: ease in
Синус: торможение|Sine: ease out
Синус: S-кривая|Sine: S-curve
Квадрат: разгон|Quad: ease in
Квадрат: торможение|Quad: ease out
Квадрат: S-кривая|Quad: S-curve
Куб: разгон|Cubic: ease in
Куб: торможение|Cubic: ease out
Куб: S-кривая|Cubic: S-curve
Экспонента: разгон|Expo: ease in
Экспонента: торможение|Expo: ease out
Экспонента: S-кривая|Expo: S-curve
Замах в начале|Anticipation at start
Перелёт в конце|Overshoot at end
Замах и перелёт|Anticipation and overshoot
Отскок|Bounce
Упругость|Elastic
Пружина|Spring
Колебания|Oscillation
Действия с кривой|Curve actions
Перелёт: +{}|Overshoot: +{}
Замах: -{}|Anticipation: -{}
Это физическая кривая: её форма считается по формуле. Чтобы двигать узлы вручную, превратите её в узлы.|This is a physics curve: its shape is computed by a formula. To move nodes by hand, convert it to nodes.
Превратить в узлы|Convert to nodes
Здесь появятся кривые, сохранённые через «Сохранить…» в меню окна|Curves saved with “Save…” in the window menu will appear here
Колебания между двумя ключами считаются формулой - ключи дублировать не нужно.|Oscillation between two keys is computed by a formula - no need to duplicate keys.
Выберите вид: кривая ключа заменится физической, параметры настраиваются ниже.|Pick a type: the key curve becomes a physics curve; tune the parameters below.
Высота отскока|Bounce height
Число отскоков|Number of bounces
Частота (колебаний)|Frequency (oscillations)
Затухание|Damping
Сбросить параметры|Reset parameters
Liquify: выберите слой и проведите пальцем; мазок отменяется кнопкой Undo|Liquify: pick a layer and drag; undo a stroke with the Undo button
Перелёт и физика|Overshoot and physics
Значение может уйти выше 100 % и ниже 0 % - это перелёт и замах, сетка подписана в процентах. Вкладка «Пресеты» - группы готовых форм, «Физика» - отскок, упругость, пружина и колебания между двумя ключами: амплитуда, частота и затухание настраиваются ползунками, ключи дублировать не нужно.|The value can go above 100 % and below 0 % - that is overshoot and anticipation; the grid is labeled in percent. The “Presets” tab has groups of ready shapes, “Physics” has bounce, elastic, spring and oscillation between two keys: amplitude, frequency and damping are set with sliders, no need to duplicate keys.
На широком экране график слева, параметры справа; в портрете телефона параметры под графиком.|On a wide screen the graph is on the left and the parameters on the right; in phone portrait the parameters are below the graph.
Кисть, ластик, заливка и симметрия|Brush, eraser, fill and symmetry
Нажмите «Кисть» на левой панели и проведите по холсту. Над холстом появится «Панель кисти»: размер, непрозрачность, жёсткость и кружок цвета. Урок идёт в учебном проекте - холст можно смело пачкать.|Tap “Brush” on the left panel and draw on the canvas. The “Brush panel” appears above the canvas: size, opacity, hardness and the color circle. The lesson runs in a practice project - feel free to make a mess.
Панель кисти|Brush panel
над холстом, когда включена кисть или ластик|above the canvas when the brush or eraser is on
Ластик и отмена|Eraser and undo
«Ластик» стирает тем же жестом, что и кисть, а размер и жёсткость у него свои. Вернуться к рисованию - снова «Кисть». Лишний штрих убирает «Отменить» на верхней панели.|“Eraser” erases with the same gesture as the brush, with its own size and hardness. To draw again, tap “Brush”. “Undo” on the top bar removes an extra stroke.
Заливка и лассо-заливка|Fill and lasso fill
«Заливка» закрашивает замкнутую область цветом кисти одним касанием. «Лассо-заливка» заливает фигуру, которую вы обводите пальцем: при отпускании контур замкнётся сам. Удобно для плоских пятен цвета и теней.|“Fill” paints a closed area with the brush color in one tap. “Lasso fill” fills the shape you outline with your finger: the outline closes itself when you lift it. Handy for flat color areas and shadows.
Смазка и пипетка|Smudge and color picker
«Смазка» размазывает краску по ходу пальца, как мокрую. «Пипетка» берёт цвет с холста касанием - он сразу становится цветом кисти.|“Smudge” drags paint along your finger as if it were wet. “Color Picker” picks a color from the canvas with a tap - it becomes the brush color right away.
Готовые и свои кисти|Ready-made and custom brushes
Кнопка «Кисти» с превью мазка на панели кисти открывает готовые кисти и ваши собственные. Как собрать свою кисть с формой, текстурой и динамикой - в отдельном уроке „Своя кисть“.|The “Brushes” button with a stroke preview on the brush panel opens ready-made brushes and your own. How to build a brush with its own shape, texture and dynamics is covered in the separate “Custom brush” lesson.
Симметрия по осям|Axis symmetry
На панели кисти «Направляющие» открывают меню (урок раскроет его сам). «Симметрия: вертикальная ось» повторяет штрих зеркально слева и справа, «Симметрия: горизонтальная ось» - сверху и снизу, «Симметрия: обе оси» - на четыре стороны.|On the brush panel, “Guides” opens a menu (the lesson opens it for you). “Symmetry: vertical axis” mirrors the stroke left and right, “Symmetry: horizontal axis” - top and bottom, “Symmetry: both axes” - to four sides.
панель кисти над холстом|brush panel above the canvas
меню «Направляющие» на панели кисти|the “Guides” menu on the brush panel
Замок и поворот оси|Axis lock and rotation
С «Править направляющие» ось можно тянуть по холсту и поворачивать за ручку. «Замок оси» закрепляет её, чтобы случайно не сдвинуть, а «Поворот оси, °» задаёт угол точно. Если симметрия выключена, урок включит вертикальную ось.|With “Edit guides” you can drag the axis on the canvas and rotate it by its handle. “Axis lock” pins it so it can’t be moved by accident, and “Axis rotation, °” sets the exact angle. If symmetry is off, the lesson turns on the vertical axis.
панель кисти, когда включена симметрия|brush panel, when symmetry is on
панель кисти, когда ось не заблокирована|brush panel, when the axis is not locked
Радиальная симметрия|Radial symmetry
«Симметрия: радиальная» повторяет штрих по кругу вокруг центра - для мандал, цветов и снежинок. «Лучи» задают число повторов, от 2 до 12. Урок включит радиальную симметрию сам.|“Symmetry: radial” repeats the stroke in a circle around the center - for mandalas, flowers and snowflakes. “Rays” sets the number of copies, from 2 to 12. The lesson turns radial symmetry on for you.
панель кисти, при радиальной симметрии|brush panel, with radial symmetry
Отзеркалить готовый рисунок|Mirror an existing drawing
«Отзеркалить существующий слой» переносит уже нарисованное на другую сторону оси - если половину персонажа нарисовали без симметрии. Это одно действие: его убирает одно «Отменить». Заблокированный и векторный слой не меняются.|“Mirror existing layer” copies what is already drawn to the other side of the axis - for when half a character was drawn without symmetry. It is one action: a single “Undo” removes it. Locked and vector layers are not changed.
Сброс и что дальше|Reset and what’s next
«Сбросить направляющие» выключает симметрию и сетки. Дальше - урок „Своя кисть“ про конструктор кистей и урок „Покадровая анимация“: как оживить нарисованное.|“Reset guides” turns off symmetry and grids. Next: the “Custom brush” lesson about the brush builder and the “Frame-by-frame animation” lesson on bringing drawings to life.
панель кисти, когда включены направляющие или симметрия|brush panel, when guides or symmetry are on
Размер, непрозрачность и жёсткость меняются протяжкой по полю на панели кисти; на телефоне сначала задержите палец на поле.|Size, opacity and hardness change by dragging the field on the brush panel; on a phone, hold your finger on the field first.
Симметрия остаётся включённой, пока её не выключить: пункт Без симметрии в меню направляющих.|Symmetry stays on until you turn it off: the No symmetry item in the guides menu.
Твиннинг (анимация по ключам)|Tweening (key animation)
Калька для анимации по ключам|Onion skin for key animation
Призраки:|Ghosts:
Через N кадров|Every N frames
На соседних ключах|On neighboring keys
Кадров между призраками:|Frames between ghosts:
Траектория движения и точки ключей|Motion path and key points
Твиннинг: выберите слой или группу с ключами - призраки покажут, где объект будет через N кадров и где был N кадров назад (или на соседних ключах), с кривыми Безье, перелётом и физикой. Призрак - лёгкая копия без эффектов и деформаций: при Play и скраббинге FPS не падает. Касание призрака выбирает сам слой.|Tweening: select a layer or group with keys - ghosts show where the object will be in N frames and where it was N frames ago (or at neighboring keys), with Bezier curves, overshoot and physics. A ghost is a light copy without effects or deformations, so FPS does not drop during Play and scrubbing. Tapping a ghost selects the layer itself.
Выберите фигуру с ключами и включите «Калька (Onion Skin)»: копии покажут, где она была (красным) и где будет (зелёным) - с кривыми и физикой. Долгое нажатие на кнопку: «Калька для анимации по ключам», «Через N кадров» или «На соседних ключах», «Глубина» и цвета. «Траектория движения и точки ключей» рисует путь с точками ключей.|Select a shape with keys and turn on “Onion skin”: copies show where it was (red) and where it will be (green) - with curves and physics. Long-press the button: “Onion skin for key animation”, “Every N frames” or “On neighboring keys”, “Depth” and colors. “Motion path and key points” draws the path with key points.
панель воспроизведения; долгое нажатие - настройки|playback bar; long-press for settings
Призрак - лёгкая копия без эффектов и деформаций: при скраббинге и Play FPS не падает. Касание призрака выбирает саму фигуру.|A ghost is a light copy without effects or deformations: FPS does not drop while scrubbing or during Play. Tapping a ghost selects the shape itself.
Импортировано кистей: {}, пропущено с повреждённой текстурой: {}|Brushes imported: {}, skipped with a damaged texture: {}
Выделение рисунков снято|Drawing selection cleared
Выделено рисунков: {} - «Копировать» или «Вырезать»|Drawings selected: {} - “Copy” or “Cut”
Копирование рисунков - на покадровом слое (у слоя-рисунка - «Дубль кадра»)|Copying drawings works on a frame-by-frame layer (for a drawing layer use “Duplicate frame”)
Скопировано рисунков: {}|Drawings copied: {}
Все рисунки вырезать нельзя: у слоя должен остаться хотя бы один|You cannot cut all drawings: the layer must keep at least one
Вырезано рисунков: {}|Drawings cut: {}
Буфер рисунков пуст: сначала «Копировать» или «Вырезать»|The drawing clipboard is empty: use “Copy” or “Cut” first
Рисунки в буфере - из другого проекта|The drawings in the clipboard are from another project
Вставка рисунков - на покадровом слое (у слоя-рисунка - «Дубль кадра»)|Pasting drawings works on a frame-by-frame layer (for a drawing layer use “Duplicate frame”)
Нет места для вставки: достигнута наибольшая длительность проекта|No room to paste: the maximum project length is reached
Слой изменился: рисунки не вставлены|The layer changed: drawings were not pasted
Вставлено рисунков: {} с кадра {}|Drawings pasted: {} from frame {}
Свойства: ползунки и числа|Properties: sliders and numbers
Выберите фигуру и откройте «Свойства». Сверху ряд вкладок: «Трансформация», «Обрезка», «Эффекты»; если ряд не помещается, ведите по нему пальцем вбок. Параметр меняется протяжкой по его строке в любом месте: влево - меньше, вправо - больше, число справа обновляется сразу. Вертикальный свайп листает список и значений не трогает.|Select a shape and open “Properties”. At the top is a row of tabs: “Transform”, “Crop”, “Effects”; if the row does not fit, slide your finger sideways along it. To change a parameter, drag anywhere along its row: left for less, right for more, the number on the right updates at once. A vertical swipe scrolls the list and does not touch the values.
ряд вкладок свойств, правая панель|properties tab row, right panel
ряд вкладок свойств|properties tab row
правая панель, под вкладками свойств|right panel, below the properties tabs
Передвинуть рисунок|Move a drawing
Тяните отрезок рисунка на дорожке слоя за середину. Рисунок под плейхедом едет сразу, другой - после короткого удержания пальца (быстрый свайп листает таймлайн). Узкие края отрезка меняют длину. Отпустите на начале другого рисунка - они поменяются местами. Перенос убирает одно «Отменить».|Drag a drawing’s segment on the layer track by its middle. The drawing under the playhead moves at once, any other one after a short hold (a quick swipe scrolls the timeline). The narrow edges of the segment change its length. Drop it on the start of another drawing to swap them. One “Undo” reverts the move.
Копировать и вставить рисунки|Copy and paste drawings
Долгое нажатие на рисунок без движения выделяет его голубым, повтор снимает; так выделяется несколько. «Копировать рисунки» запоминает выделенные или рисунок под плейхедом, «Вырезать рисунки» ещё и убирает их. «Вставить рисунки» ставит копии с плейхеда (внутри рисунка - сразу за ним), следующие сдвигаются.|A long press on a drawing without moving selects it in blue, another one deselects it; this way you can select several. “Copy drawings” stores the selected ones or the drawing under the playhead, “Cut drawings” also removes them. “Paste drawings” places copies at the playhead (inside a drawing - right after it), the following ones shift.
Копировать рисунки|Copy drawings
Вырезать рисунки|Cut drawings
Вставить рисунки|Paste drawings
строка рисунков, после «Удалить кадр»|drawings row, after “Delete frame”
Вставка и вырезание отменяются одним «Отменить»; рисунки вставляются копиями, исходные не меняются.|Paste and cut are reverted with one “Undo”; drawings are pasted as copies, the originals stay unchanged.
Сейчас не на экране: «{}» ({}) - {}|Not on screen now: “{}” ({}) - {}
Стрелки к скрытым кнопкам в уроках|Arrows to hidden buttons in lessons
Tutorial Arrows|Tutorial Arrows
Урок показывает стрелку у края панели, если нужная кнопка за краем прокрутки; касания не перекрывает|The lesson shows an arrow at the panel edge when the button is scrolled out of view; it does not block touches
Выделено: {} ✕|Selected: {} ✕
«{}» правее, за краем панели «{}»: проведите по панели пальцем справа налево - кнопки уедут влево, и она появится|“{}” is further right, past the edge of the “{}”: swipe along the panel from right to left - the buttons move left and it appears
«{}» левее, за краем панели «{}»: проведите по панели пальцем слева направо - кнопки уедут вправо, и она появится|“{}” is further left, past the edge of the “{}”: swipe along the panel from left to right - the buttons move right and it appears
«{}» ниже, за краем панели «{}»: проведите по панели пальцем снизу вверх - список уедет вверх, и она появится|“{}” is further down, past the edge of the “{}”: swipe along the panel from bottom to top - the list moves up and it appears
«{}» выше, за краем панели «{}»: проведите по панели пальцем сверху вниз - список уедет вниз, и она появится|“{}” is further up, past the edge of the “{}”: swipe along the panel from top to bottom - the list moves down and it appears
переключите режим вверху на «Кости»|switch the mode at the top to “Bones”
переключите режим вверху на «Сетка»|switch the mode at the top to “Mesh”
откройте конструктор кистей: панель кисти над холстом → меню кистей → ⋮|open the brush studio: brush bar above the canvas → brush menu → ⋮
выберите слой в списке или на таймлайне - строка рисунков появится над дорожками|select a layer in the list or on the timeline - the drawings row appears above the tracks
выберите слой с ключами на таймлайне - строка появится над дорожками|select a layer with keys on the timeline - the row appears above the tracks
выберите инструмент «Лассо» в левой панели|choose the “Lasso” tool in the left panel
выберите инструмент «Кисть» в левой панели - панель кисти появится над холстом|choose the “Brush” tool in the left panel - the brush bar appears above the canvas
откройте правую панель (кнопка «Правая панель» вверху или ручка у правого края холста) и нужную вкладку|open the right panel (the “Right panel” button at the top or the handle at the right edge of the canvas) and the needed tab
откройте меню «Действия» (☰ вверху)|open the “Actions” menu (☰ at the top)
разверните таймлайн (потяните его ручку вверх); на телефоне часть кнопок - под «Ещё» ⋮|expand the timeline (drag its handle up); on a phone some buttons are under “More” ⋮
выберите слой на холсте или в списке слоёв|select a layer on the canvas or in the layers list
Точная регулировка|Fine adjustment
конструктор кистей|brush studio
левая панель|left panel
меню кистей|brush menu
панель над холстом|bar above the canvas
панель кисти|brush bar
Цикл ×{}|Loop ×{}
Без цикла|No loop
Повтор|Repeat
Туда-обратно|Ping-pong
Со смещением|Offset
Циклов|Cycles
Без перелёта и замаха|No overshoot or anticipation
Форма кривой повторяется на отрезке до следующего ключа - дублировать ключи не нужно. Узлы, пресеты и физика правят один цикл.|The curve shape repeats over the span up to the next key - no need to duplicate keys. Nodes, presets and physics edit one cycle.
Повтор: каждый цикл заново от значения этого ключа до следующего - на стыках скачок назад (пила).|Repeat: every cycle starts again from this key's value to the next one - it jumps back at the seams (sawtooth).
Туда-обратно: чётные циклы идут обратно по той же кривой - без скачков на стыках.|Ping-pong: even cycles run back along the same curve - no jumps at the seams.
Со смещением: каждый цикл продолжает с места, где закончился предыдущий, - значение идёт к следующему ключу ступенями.|Offset: every cycle continues from where the previous one ended - the value moves to the next key in steps.
Чётное число циклов «Туда-обратно» возвращает движение к началу: на следующем ключе значение перескочит. Выберите нечётное число, чтобы прийти к следующему ключу плавно.|An even number of ping-pong cycles brings the motion back to the start: the value will jump at the next key. Choose an odd number to reach the next key smoothly.
Голубая линия на графике - весь отрезок с циклами, пунктир - стыки циклов.|The cyan line on the graph is the whole span with its cycles; dashes mark the cycle seams.
выберите режим цикла: «Повтор», «Туда-обратно» или «Со смещением» - ползунок появится под ними|choose a loop mode: “Repeat”, “Ping-pong” or “Offset” - the slider appears below them
откройте вкладку «Безье»; у физической кривой узлов нет - нажмите «Превратить в узлы»|open the “Bezier” tab; a physics curve has no nodes - tap “Convert to nodes”
откройте окно графика: поставьте плейхед на ключ ◆ (или выделите ключи) и нажмите «Кривые (Easing)» на панели таймлайна (на телефоне - под «Ещё» ⋮)|open the graph window: put the playhead on a key ◆ (or select keys) and tap “Curves (Easing)” on the timeline toolbar (on a phone - under “More” ⋮)
Окно графика|Graph window
В окне «Кривая плавности» по горизонтали - время от этого ключа до следующего, по вертикали - значение: 0 % - значение этого ключа, 100 % - следующего. Сетка подписана в процентах. Над вкладками - быстрые формы: касание сразу меняет кривую. Всё применяется сразу, «Готово» просто закрывает окно.|In the “Easing curve” window the horizontal axis is time from this key to the next, the vertical axis is the value: 0 % is this key's value, 100 % is the next key's. The grid is labelled in percent. Quick shapes sit above the tabs: a tap changes the curve at once. Everything applies immediately; “Done” just closes the window.
График|Graph
окно графика: слева или сверху|graph window: on the left or at the top
Быстрые формы|Quick shapes
окно графика, над вкладками|graph window, above the tabs
окно графика, внизу|graph window, at the bottom
Кнопки этого и следующих шагов - в открытом окне графика: откройте его кнопкой «Кривые (Easing)» или «Общая кривая».|The buttons of this and the next steps are in the open graph window: open it with “Curves (Easing)” or “Shared curve”.
Вкладка «Безье». Выбранный узел - жёлтый, у него красный усик (In) и синий (Out). Палец берёт ближайшую точку, и до отпускания двигается только она - соседние точки не сдвигаются. Двойной тап по линии - новый узел. Долгое нажатие на узел без движения и отпускание - удалить. Точные числа - поля X и Y под вкладками.|The “Bezier” tab. The selected node is yellow, with a red handle (In) and a blue one (Out). Your finger takes the nearest point and only it moves until you lift - neighbouring points stay put. Double-tap the line for a new node. Long-press a node without moving and release to delete it. Exact numbers - the X and Y fields under the tabs.
окно графика, вкладки|graph window, tabs
Поля X и Y|X and Y fields
окно графика, вкладка «Безье»|graph window, “Bezier” tab
Перелёт и замах|Overshoot and anticipation
Потяните синий усик выше 100 % - движение проскочит следующий ключ и вернётся (перелёт); красный ниже 0 % - замах перед стартом. Строка над быстрыми формами показывает перелёт и замах в процентах. Пока палец на графике, окно стоит; после отпускания сетка плавно расширяется, и кривая видна целиком.|Pull the blue handle above 100 % - the motion shoots past the next key and comes back (overshoot); the red one below 0 % - a wind-up before the start (anticipation). The line above the quick shapes shows overshoot and anticipation in percent. While your finger is on the graph the window stays still; after you lift, the grid smoothly widens so the whole curve is visible.
Строка перелёта|Overshoot line
окно графика, над быстрыми формами|graph window, above the quick shapes
Готовый перелёт - быстрая форма «Перелёт в конце».|A ready-made overshoot is the quick shape “Overshoot at end”.
Вкладка «Физика»: «Отскок», «Упругость», «Пружина» и «Колебания» считаются формулой между двумя ключами - ключи дублировать не нужно. Ползунки задают амплитуду, частоту и затухание. Чтобы потом поправить форму вручную, на вкладке «Безье» нажмите «Превратить в узлы».|The “Physics” tab: “Bounce”, “Elastic”, “Spring” and “Oscillation” are computed by a formula between two keys - no need to duplicate keys. Sliders set amplitude, frequency and damping. To tweak the shape by hand later, tap “Convert to nodes” on the “Bezier” tab.
Виды физики|Physics types
окно графика, вкладка «Физика»|graph window, “Physics” tab
Пресеты и свои кривые|Presets and your own curves
Вкладка «Пресеты» - группы готовых форм: базовые, плавность, перелёт и физика. Меню ⋮ в заголовке окна: «Копировать», «Вставить», «Сохранить…» и «Сбросить». Сохранённая кривая появится в «Мои кривые» во всех проектах - вместе с циклом, если он включён.|The “Presets” tab holds groups of ready-made shapes: basic, easing, overshoot and physics. The ⋮ menu in the window header: “Copy”, “Paste”, “Save…” and “Reset”. A saved curve appears in “My curves” in every project - together with its loop, if one is on.
окно графика, ⋮ в заголовке|graph window, ⋮ in the header
Цикл между ключами|Loop between keys
Вкладка «Цикл»: форма кривой повторяется на отрезке до следующего ключа - новые ключи не нужны. Узлы, пресеты и физика правят один цикл, а голубая линия на графике показывает весь отрезок, пунктир - стыки циклов. У ключа с циклом на таймлайне - маленькое голубое кольцо.|The “Loop” tab: the curve shape repeats over the span up to the next key - no new keys needed. Nodes, presets and physics edit one cycle, while the cyan line on the graph shows the whole span and dashes mark the cycle seams. A key with a loop gets a small cyan ring on the timeline.
Чтобы зациклить движение на всю плашку, поставьте второй ключ в её конец и задайте число циклов.|To loop a motion over the whole clip, put the second key at its end and set the number of cycles.
Режимы цикла|Loop modes
«Повтор» - каждый цикл заново от этого ключа к следующему, на стыках скачок назад (пила). «Туда-обратно» - чётные циклы идут обратно по той же кривой, без скачков. «Со смещением» - каждый цикл продолжает с места, где закончился предыдущий: значение идёт к следующему ключу ступенями. «Без цикла» выключает цикл.|“Repeat” - every cycle starts again from this key to the next, jumping back at the seams (sawtooth). “Ping-pong” - even cycles run back along the same curve, with no jumps. “Offset” - every cycle continues from where the previous one ended: the value climbs to the next key in steps. “No loop” turns the loop off.
Режим цикла|Loop mode
окно графика, вкладка «Цикл»|graph window, “Loop” tab
Число циклов|Number of cycles
Ползунок «Циклов» - от 2 до 99, кнопки − и + меняют на один. Одно движение ползунка - одна запись «Отменить». У «Туда-обратно» нечётное число приводит точно к следующему ключу, чётное возвращает движение к началу - на ключе будет скачок, окно предупредит. Нажмите «Играть» и проверьте.|The “Cycles” slider goes from 2 to 99; the − and + buttons change it by one. One slider move is one “Undo” entry. For “Ping-pong” an odd number lands exactly on the next key, an even one brings the motion back to the start - there will be a jump at the key, and the window warns you. Tap “Play” and check.
окно графика, вкладка «Цикл», под режимами|graph window, “Loop” tab, under the modes
Ползунок появляется, когда выбран режим цикла.|The slider appears once a loop mode is chosen.
окно графика|graph window
Хромакей (зелёный)|Chroma key (green)
JPEG не хранит прозрачность: фон будет белым. Для прозрачности выберите PNG.|JPEG cannot store transparency: the background will be white. Choose PNG to keep transparency.
Каждый кадр - PNG (с прозрачным фоном, если он включён), всё в одном ZIP. Для видео с альфой выберите «MOV (альфа)».|Each frame is a PNG (with a transparent background if enabled), all in one ZIP. For video with alpha choose “MOV (alpha)”.
MP4 не хранит прозрачность: прозрачный фон проекта будет залит выбранным цветом. Для прозрачного видео выберите «MOV (альфа)», для анимации - GIF или PNG-последовательность.|MP4 cannot store transparency: the transparent project background is filled with the chosen color. For transparent video choose “MOV (alpha)”; for animation, GIF or a PNG sequence.
Заливка фона MP4|MP4 background fill
Недостаточно памяти, чтобы расширить слой: мазок остаётся в прежних границах|Not enough memory to extend the layer: the stroke stays within the old bounds
Слой ещё не загружен, мазок в прежних границах|The layer is not loaded yet; the stroke stays within the old bounds
Не удалось расширить слой: мазок остаётся в прежних границах|Could not extend the layer: the stroke stays within the old bounds
Рисунок кадра ещё сохраняется: мазок в прежних границах|The frame drawing is still saving; the stroke stays within the old bounds
Не удалось расширить рисунки слоя: мазок остаётся в прежних границах|Could not extend the layer drawings: the stroke stays within the old bounds
Фон проекта: прозрачный. Экспорт PNG, GIF и MOV сохранит прозрачность|Project background: transparent. PNG, GIF and MOV export will keep transparency
Фон проекта изменён: холст и экспорт используют новый цвет|Project background changed: the canvas and export use the new color
Ручки трансформации слоя|Layer transform handles
Рамка с ручками у выделенного слоя: углы - масштаб, стороны - растяжение, круглая ручка - поворот (шаг 15°). Масштаб - вокруг опорной точки|A frame with handles around the selected layer: corners scale, sides stretch, the round handle rotates (15° steps). Scaling is around the pivot
Фон проекта|Project background
Свой цвет фона…|Custom background color…
Добавить слой «Фон» (можно рисовать текстуру)|Add a “Background” layer (you can paint a texture)
Фон меняется сразу на холсте и в экспорте и сохраняется в проекте (.tsproj). Прозрачный фон: PNG, GIF и MOV сохраняют прозрачность, MP4 и JPEG заливают его выбранным цветом. Изменение можно отменить через Undo.|The background changes immediately on the canvas and in export and is saved in the project (.tsproj). Transparent background: PNG, GIF and MOV keep transparency; MP4 and JPEG fill it with the chosen color. You can undo the change.
Закончить рисование|Finish drawing
Круглая кнопка кисти|Round brush button
Линейка и симметрия|Ruler and symmetry
Настройка недоступна|Setting unavailable
Настройки инструмента|Tool settings
Палец (смазка)|Finger (smudge)
Панель рисования|Drawing bar
Полная панель|Full bar
Рисовать поверх холста|Draw over the canvas
Стабилизатор|Stabilizer
У этого инструмента нет настроек: жесты - прямо на холсте|This tool has no settings: use gestures right on the canvas
Упростить и закончить|Simplify and finish
Упростить панель|Simplify bar
Чем больше, тем плавнее линия и сильнее отставание от пальца|Higher values give smoother lines but more lag behind your finger
Чистый холст|Clean canvas
В правом верхнем углу чистого холста - две круглые кнопки. «Рисовать поверх холста» включает панель рисования, повторное нажатие возвращает простой просмотр. «Выйти из полного экрана» возвращает все панели редактора. Урок откроет чистый холст сам.|The top right corner of the clean canvas has two round buttons. “Draw over the canvas” turns on the drawing bar; tapping it again returns to plain viewing. “Exit full screen” brings back all editor panels. The lesson opens the clean canvas for you.
Внизу: «Инструменты» (заливка, лассо, палец, пипетка, текст), «Настройки инструмента», круг «Цвет» по центру и «Слои». Сверху: «Отменить» и «Линейка и симметрия». Кисти, симметрия и слои те же, что в обычном режиме.|At the bottom: “Tools” (fill, lasso, finger, color picker, text), “Tool settings”, the “Color” wheel in the center and “Layers”. At the top: “Undo” and “Ruler and symmetry”. Brushes, symmetry and layers are the same as in the normal mode.
На чистом холсте два пальца вращают и масштабируют вид, а рисует один палец или перо - как в обычном режиме.|On the clean canvas two fingers rotate and zoom the view, while one finger or the stylus draws - just like in the normal mode.
верхние круглые кнопки при рисовании поверх холста|top round buttons while drawing over the canvas
верхняя панель, справа (на телефоне - в меню ⋮)|top bar, on the right (on a phone - in the ⋮ menu)
включите полный экран (кнопка «Полный экран» вверху), затем круглую кнопку кисти в правом верхнем углу|turn on full screen (the “Full screen” button at the top), then the round brush button in the top right corner
включите полный экран кнопкой «Полный экран» на верхней панели (на телефоне - под «Ещё» ⋮)|turn on full screen with the “Full screen” button on the top bar (on a phone - under “More” ⋮)
нижняя панель рисования, по центру|drawing bar at the bottom, center
нижняя панель рисования, слева|drawing bar at the bottom, left
нижняя панель рисования, слева от круга цвета|drawing bar at the bottom, left of the color wheel
нижняя панель рисования, справа|drawing bar at the bottom, right
нижняя панель рисования, справа от круга цвета|drawing bar at the bottom, right of the color wheel
нижняя панель рисования, у правого края|drawing bar at the bottom, at the right edge
правый верхний угол в полном экране|top right corner in full screen
Это не QR-код кисти VibeToon|This is not a VibeToon brush QR code
QR-код кисти повреждён: отсканируйте ещё раз|The brush QR code is damaged: scan it again
QR-код из более новой версии VibeToon: обновите приложение|The QR code is from a newer VibeToon version: update the app
На картинке не найден QR-код: снимите его крупнее и ровнее|No QR code found in the picture: shoot it larger and straighter
Кисть «{}» импортирована без текстуры: её нет в QR-коде и на этом устройстве. Загрузите пакет .vtbrush с этой кистью, чтобы получить текстуру|Brush “{}” was imported without its texture: it is neither in the QR code nor on this device. Load the .vtbrush package with this brush to get the texture
Кисть из QR-кода добавлена: {}|Brush from QR code added: {}
QR-код кисти сохранён|Brush QR code saved
Не удалось сохранить QR-код|Could not save the QR code
Кисть через QR-код|Brush via QR code
«QR-код…» показывает QR-код выбранной кисти: другое устройство сканирует его прямо с экрана, картинку можно отправить или сохранить. «Из QR-кода…» читает QR снимком камеры или с картинки. Большая текстура в QR-код не помещается - кисть с ней переносит файл .vtbrush.|“QR code…” shows the QR code of the selected brush: another device scans it right off the screen, and the picture can be shared or saved. “From QR code…” reads a QR code from a camera shot or a picture. A large texture does not fit in a QR code - a .vtbrush file carries the brush with it.
QR-код…|QR code…
Из QR-кода…|From QR code…
QR-код кисти|Brush QR code
Кисть не помещается в QR-код: перенесите её пакетом .vtbrush|The brush does not fit in a QR code: transfer it as a .vtbrush package
Отсканируйте в VibeToon на другом устройстве: «Конструктор кистей…» → «Импорт…» → «Из QR-кода (Картинка)»|Scan it in VibeToon on another device: “Brush studio…” → “Import…” → “From QR code (picture)”
Текстура не поместилась в QR-код ({}): получатель увидит кисть без неё. Чтобы передать кисть с текстурой, отправьте пакет .vtbrush|The texture did not fit in the QR code ({}): the recipient will get the brush without it. To send the brush with its texture, share the .vtbrush package
Сохранить PNG…|Save PNG…
Кисть из QR-кода|Brush from QR code
Снимите QR-код камерой крупно и ровно или выберите картинку с ним (скриншот, присланный PNG)|Shoot the QR code large and straight with the camera, or pick a picture with it (a screenshot, a received PNG)
Снять камерой|Take a photo
Кисть добавляется к своим, существующие не меняются|The brush is added to your own; existing ones stay unchanged
Поделиться…|Share…
Выбрать картинку|Choose a picture
нижняя панель рисования|drawing bar at the bottom
{} · проект укорочен до {} кадров|{} · project shortened to {} frames
Камера: двигаете камеру вправо - сцена в кадре едет влево, приближаете - всё становится крупнее. Это логика камеры, а не ошибка: сцена стоит, двигается взгляд|Camera: move the camera right and the scene in the frame moves left; zoom in and everything gets bigger. This is camera logic, not a bug: the scene stays, the view moves
Слои и ползунки|Layers and sliders
Слой для рисования|Drawing layer
панель «Слои» на чистом холсте, сверху|“Layers” panel on the clean canvas, top
Типы слоёв и слой Камера|Layer types and the Camera layer
Какой слой выбрать и как работает камера|Which layer to pick and how the camera works
Где добавить слой|Where to add a layer
Кнопка ⊕ над списком слоёв открывает меню типов. Новичку обычно нужен только «Слой для рисования»: пустой прозрачный слой для кисти и ластика.|The ⊕ button above the layer list opens the menu of types. A beginner usually needs only “Drawing layer”: an empty transparent layer for the brush and eraser.
Рисунок и покадровая анимация|Drawing and frame-by-frame animation
Слой для рисования хранит один рисунок, его двигают ключами. «Покадровая анимация (лесенка)» - слой, где у каждого кадра свой рисунок: «+ Кадр» на таймлайне, длина кадра, калька. Подробно - урок „Покадровая анимация“.|A drawing layer holds one drawing, you move it with keys. “Frame-by-frame animation (stepped)” is a layer where every frame has its own drawing: “+ Frame” on the timeline, frame length, onion skin. Details - the “Frame-by-frame animation” lesson.
Покадровая анимация (лесенка)|Frame-by-frame animation (stepped)
строка рисунков под панелью воспроизведения|drawings row under the playback bar
Векторный слой, текст и картинки|Vector layer, text and pictures
«Векторный» слой хранит линии как кривые: их можно править без потери качества. Текст, картинки, видео и звук добавляются из меню «Действия» и тоже становятся слоями.|A “Vector” layer stores lines as curves: you can edit them without losing quality. Text, pictures, video and sound are added from the “Actions” menu and become layers too.
Группы и символы|Groups and symbols
«Группа» (папка) собирает слои: их можно двигать, прятать и анимировать вместе. «Создать символ» в меню слоя превращает слои в символ - повторяемый объект со своим временем, например рот для липсинга.|A “Group” (folder) gathers layers: you can move, hide and animate them together. “Create symbol” in the layer menu turns layers into a symbol - a reusable object with its own time, for example a mouth for lip sync.
долгое нажатие на строку слоя|long press on a layer row
Маски и обтравка|Masks and clipping
«Добавить маску слоя» прячет часть слоя: ластик на маске скрывает, кисть возвращает. Обтравка «Clip» показывает слой только там, где нарисован слой под ним - удобно для теней и бликов.|“Add layer mask” hides part of a layer: the eraser on the mask hides, the brush brings it back. “Clip” shows a layer only where the layer below is painted - handy for shadows and highlights.
под списком слоёв, когда выбран один слой|under the layer list when one layer is selected
Служебные слои|Helper layers
«Слой-путь (Path)» задаёт траекторию для других слоёв, «Слой костей (Bones)» - скелет для персонажа, «Transform Layer (null)» - невидимый держатель: привязанные к нему слои повторяют его движение. Эти слои не рисуются в экспорте.|“Path layer” sets a trajectory for other layers, “Bone layer (Bones)” is a skeleton for a character, “Transform Layer (null)” is an invisible holder: layers linked to it repeat its motion. These layers are not drawn in the export.
Слой Камера|Camera layer
«Камера (Pan & Zoom)» - это взгляд зрителя на сцену. Она не рисуется: в кадр попадает то, что видит камера. В проекте одна камера; X и Y двигают её, Scale приближает, Rotation поворачивает.|“Camera (Pan & Zoom)” is the viewer's look at the scene. It is not drawn: the frame shows what the camera sees. A project has one camera; X and Y move it, Scale zooms, Rotation rolls it.
меню кнопки ⊕ или «Действия»|⊕ button menu or “Actions”
Почему сцена едет обратно|Why the scene moves the other way
Двигаете камеру вправо - сцена в кадре едет влево; вверх - сцена уходит вниз; приближаете - всё становится крупнее. Это логика камеры, а не ошибка и не инверсия: сцена стоит на месте, двигается взгляд. Так снимают и в кино: чтобы герой оказался левее в кадре, камеру ведут вправо.|Move the camera right and the scene in the frame moves left; move it up and the scene goes down; zoom in and everything gets bigger. This is camera logic, not a bug or an inversion: the scene stays in place, the view moves. Films are shot the same way: to put the hero further left in the frame, the camera pans right.
правая панель, рядом с вкладкой «Слои»|right panel, next to the “Layers” tab
Как анимировать камеру|How to animate the camera
Выберите камеру, на кадре 0 нажмите «◆ Add Key», перейдите на другой кадр, измените X, Y или Scale во вкладке «Свойства» и снова поставьте ключ. Между ключами камера плавно проедет; плавность настраивается в «Кривые (Easing)».|Select the camera, press “◆ Add Key” on frame 0, go to another frame, change X, Y or Scale in the “Properties” tab and add a key again. The camera glides smoothly between the keys; the smoothness is set in “Curves (Easing)”.
Подсказка у камеры во вкладке «Свойства» напоминает: сцена в кадре едет в обратную сторону - так и должно быть.|The camera hint in the “Properties” tab reminds you: the scene in the frame moves the opposite way - that is how it should be.
Движение вида пальцами по холсту не двигает камеру и не меняет экспорт - это только ваш взгляд в редакторе.|Moving the view with your fingers on the canvas does not move the camera and does not change the export - it is only your view in the editor.
Кнопка ⊕ над списком: «Слой для рисования», «Покадровая анимация (лесенка)», векторный слой, группа, фон, камера, слой-путь и слой костей.|The ⊕ button above the list: “Drawing layer”, “Frame-by-frame animation (stepped)”, vector layer, group, background, camera, path layer and bone layer.
Авто-длина таймлайна|Auto timeline length
Длина проекта следует за последним рисунком или слоем: удлинили его за конец - проект растёт, укоротили у конца - сжимается. Undo отменяет и то, и другое|The project length follows the last drawing or layer: extend it past the end and the project grows, shorten it at the end and it shrinks. Undo reverts both
Папка для слоёв|Folder for layers
Пустой прозрачный слой: рисуйте кистью, стирайте ластиком|An empty transparent layer: paint with the brush, erase with the eraser
Слой, где у каждого кадра свой рисунок: «+ Кадр» на таймлайне|A layer where every frame has its own drawing: “+ Frame” on the timeline
Группа: соберите в неё слои, чтобы двигать и прятать их вместе|A group: put layers into it to move and hide them together
Копия|Copy
Покадровый|Frame-by-frame
Папка|Folder
Слоёв пока нет: нажмите «Слой для рисования»|No layers yet: press “Drawing layer”
Длина проекта сама|Project length follows by itself
Потяните край последней плашки или рисунка за конец таймлайна - проект удлинится; укоротите его у конца - сожмётся. Длина в шапке меняется сразу, пока вы тянете, «Отменить» возвращает прежнюю. Выключается в «Длительность и FPS» → «Авто-длина таймлайна».|Drag the edge of the last clip or drawing past the end of the timeline and the project gets longer; shorten it at the end and it shrinks. The length in the header changes right while you drag, “Undo” brings the old one back. Turn it off in “Duration and FPS” → “Auto timeline length”.
окно «Длительность и FPS»|“Duration and FPS” window
панель «Слои» на чистом холсте|“Layers” panel on the clean canvas
под списком слоёв|under the layer list
«Полный экран» на верхней панели прячет все панели редактора: остаётся только холст, его можно свободно вращать и масштабировать двумя пальцами. Так удобно рассмотреть рисунок целиком - и рисовать прямо в этом виде. На телефоне кнопка спрятана в меню ⋮ - урок покажет его пульсирующей стрелкой. Угол поворота виден под верхними кнопками: касание по нему возвращает 0°.|“Full screen” on the top bar hides all editor panels: only the canvas stays, and you can freely rotate and zoom it with two fingers. Handy for viewing the whole drawing - and for drawing right in this view. On a phone the button hides in the ⋮ menu - the lesson points at it with a pulsing arrow. The rotation angle shows below the top buttons: tap it to reset to 0°.
«Слои» открывают крупную панель: у каждого слоя миниатюра, глаз, замок и непрозрачность в процентах, внизу ползунок с − и + и действия. «Слой для рисования» добавляет пустой слой, меню ⋮ рядом - векторный слой и группу (папку). На телефоне в альбомной ориентации ползунки размера и непрозрачности стоят в одной строке с нижней панелью. Урок откроет панель сам.|“Layers” opens a large panel: every layer has a thumbnail, an eye, a lock and its opacity in percent; at the bottom there is a slider with − and + and the actions. “Drawing layer” adds an empty layer, the ⋮ menu next to it adds a vector layer and a group (folder). On a phone in landscape the size and opacity sliders sit in one row with the bottom bar. The lesson opens the panel itself.
Стрелка «Упростить панель» оставляет внизу только кисть, смену на ластик, цвет и выход - холсту больше места; стрелка вверх возвращает полную панель. «Закончить рисование» убирает панель и возвращает простой просмотр чистого холста.|The “Simplify bar” arrow leaves only the brush, the eraser swap, color and exit at the bottom - more room for the canvas; the up arrow brings the full bar back. “Finish drawing” hides the bar and returns to plain viewing of the clean canvas.
Наложение, Alpha Lock и Clip|Blending, Alpha Lock and Clip
Под списком слоёв: «Режим наложения» (Обычный, Умножение, Перекрытие, Затенение, Осветление и другие), «Замок прозрачности» - кисть рисует только по уже нарисованному, «Обтравочная маска» - слой виден только внутри слоя под ним. Сначала выберите слой. Урок откроет панель слоёв сам.|Under the layer list: “Blend mode” (Normal, Multiply, Overlay, Darken, Lighten and more), “Alpha lock” - the brush paints only over what is already drawn, “Clipping mask” - the layer shows only inside the layer below it. Select a layer first. The lesson opens the layers panel itself.
панель «Слои» на чистом холсте, под списком|“Layers” panel on the clean canvas, under the list
Окно кистей|Brush window
У кисти и ластика «Настройки инструмента» открывают окно «Кисти»: список кистей с превью мазка и ползунки размера, непрозрачности, жёсткости, сглаживания и скорости → толщины. Кнопки − и + подстраивают точно, «Сброс» возвращает настройки выбранной кисти. Урок откроет окно сам. Окно стоит ниже круглых кнопок угла - они остаются доступны.|For the brush and the eraser “Tool settings” opens the “Brushes” window: a brush list with stroke previews and sliders for size, opacity, hardness, smoothing and speed → thickness. The − and + buttons fine-tune, “Reset” restores the settings of the chosen brush. The lesson opens the window itself. The window sits below the round corner buttons, so they stay reachable.
окно поверх чистого холста|window over the clean canvas
окно «Кисти»|“Brushes” window
окно «Кисти», под ползунками|“Brushes” window, under the sliders
Ластик и градиент|Eraser and gradient
«Кисть ↔ Ластик» на нижней панели одним касанием меняет кисть на ластик и обратно. «Градиент» в меню «Инструменты»: проведите линию - цвет кисти плавно уходит в прозрачность от начала к концу. Урок откроет меню сам.|“Brush ↔ Eraser” on the bottom bar swaps the brush for the eraser and back with one tap. “Gradient” in the “Tools” menu: draw a line - the brush color fades smoothly to transparent from start to end. The lesson opens the menu itself.
нижняя панель рисования, справа от кнопки кисти|drawing bar at the bottom, right of the brush button
меню «Инструменты» на чистом холсте|“Tools” menu on the clean canvas
Кисть ↔ Ластик|Brush ↔ Eraser
Сглаживание|Smoothing
Тонкая настройка…|Fine-tune…
Векторный слой|Vector layer
Группа (папка)|Group (folder)
Линии и фигуры остаются гладкими при любом увеличении|Lines and shapes stay smooth at any zoom
Замок слоя|Layer lock
Режим наложения|Blend mode
Перекрытие|Overlay
Затенение|Darken
Осветление|Lighten
Мягкий свет|Soft light
Осветление основы|Color dodge
Затемнение основы|Color burn
Alpha|Alpha
Clip|Clip
панель сетки над холстом|mesh panel above the canvas
Порядок слоёв|Layer order
Потяните строку за ручку «≡» справа: вверх или вниз меняет порядок, бросок на папку кладёт слой в неё. У верхнего и нижнего края список прокручивается сам. Новый слой встаёт прямо над выбранным, и список сам доезжает до него. Урок откроет панель сам.|Drag a row by the “≡” handle on the right: up or down changes the order, dropping it on a folder puts the layer inside. At the top and bottom edge the list scrolls by itself. A new layer appears right above the selected one, and the list scrolls to it. The lesson opens the panel itself.
панель «Слои» на чистом холсте, справа у строки слоя|“Layers” panel on the clean canvas, on the right of a layer row
Поставьте плейхед на ключ и нажмите «Кривые (Easing)» на панели инструментов таймлайна (на телефоне урок сам раскроет строку под кнопкой ⋮). Откроется «Кривая плавности»: вправо идёт время до следующего ключа, вверх - значение. «Пресеты» дают готовые кривые: Ease In (плавный старт), Ease Out (плавная остановка), Ease In-Out, Bounce (отскок), Elastic (пружина).|Put the playhead on a key and tap “Curves (Easing)” in the timeline toolbar (on a phone the lesson opens the row under the ⋮ button itself). “Easing curve” opens: time to the next key runs to the right, the value goes up. “Presets” offer ready curves: Ease In (soft start), Ease Out (soft stop), Ease In-Out, Bounce, Elastic (spring).
Ползунок «Циклов» - от 2 до 99, кнопки − и + меняют на один. Одно движение ползунка - одна запись «Отменить». У «Туда-обратно» нечётное число приводит точно к следующему ключу, чётное возвращает движение к началу - на ключе будет скачок, окно предупредит. Нажмите «Готово» и проверьте Play.|The “Cycles” slider goes from 2 to 99; the − and + buttons change it by one. One slider move is one “Undo” entry. For “Ping-pong” an odd number lands exactly on the next key, an even one brings the motion back to the start - there will be a jump at the key, and the window warns you. Tap “Done” and check Play.
Потяните край последней плашки или рисунка за конец таймлайна, или перенесите всю плашку вправо - проект удлинится; у края окна таймлайн листается сам. Укоротите плашку у конца - сожмётся. Длина в шапке меняется сразу, «Отменить» возвращает прежнюю. Выключается в «Длительность и FPS» → «Авто-длина таймлайна».|Drag the edge of the last clip or drawing past the end of the timeline, or move the whole clip to the right, and the project gets longer; at the window edge the timeline scrolls by itself. Shorten the clip at the end and the project shrinks. The length in the header changes at once, “Undo” brings the old one back. Turn it off in “Duration and FPS” → “Auto timeline length”.
вкладка «Свойства» у выбранного слоя|“Properties” tab of the selected layer
Заливка вне выделения: коснитесь внутри выделенной области|Fill is outside the selection: tap inside the selected area
Выделение как маска|Selection as a mask
Обведите область инструментом «Выделение» (лассо, прямоугольник, овал или палочка) и включите «Кисть»: кисть, ластик, заливка и смазка рисуют только внутри выделения, мягкий край лассо - частично. Один штрих - одно «Отменить». «Снять выделение» на панели кисти снова открывает весь слой.|Outline an area with the “Selection” tool (lasso, rectangle, oval or magic wand) and turn on “Brush”: the brush, eraser, fill and smudge paint only inside the selection, the soft lasso edge partly. One stroke is one “Undo”. “Deselect” on the brush panel opens the whole layer again.
панель кисти, пока есть выделение|brush panel, while a selection exists
Размер кисти и стилус|Brush size and stylus
Пока вы тянете поле «Размер» на панели кисти, в центре холста виден кружок будущего штриха. Кнопка «Стилус» рядом со «Стаб.» открывает быстрые настройки пера: стабилизация, кривая нажима, интерполяция, скорость → толщина, наклон, ластик на обратном конце и защита от ладони - те же, что в одноимённой вкладке настроек.|While you drag the “Size” field on the brush panel, a circle of the future stroke shows in the middle of the canvas. The “Stylus” button next to “Stab.” opens quick pen settings: stabilization, pressure curve, interpolation, speed → thickness, tilt, eraser on the back end and palm rejection - the same as in the settings tab of the same name.
панель кисти, справа от «Стаб.»|brush panel, right of “Stab.”
Стабилизатор, стилус и выделение|Stabilizer, stylus and selection
«Стабилизатор» вверху: ползунок сглаживания и быстрые настройки пера (нажим, наклон, ластик на конце пера, защита от ладони). «Выделение» вверху: лассо, прямоугольник, овал, палочка и снятие выделения; пока оно есть, кисть рисует только внутри. Ползунок размера внизу показывает кружок кисти на холсте.|“Stabilizer” at the top: the smoothing slider and quick pen settings (pressure, tilt, eraser on the pen end, palm rejection). “Selection” at the top: lasso, rectangle, oval, magic wand and deselecting; while a selection exists, the brush paints only inside it. The size slider at the bottom shows the brush circle on the canvas.
Кривая, кнопка пера и тестовая площадка - в «Настройки» → «Стилус»|Curve editing, pen button and test pad: “Settings” → “Stylus”
Копия текущей кисти: правки сохранятся как своя кисть|Copy of the current brush: your edits will be saved as a custom brush
Есть несохранённые правки: «Готово» сохранит их|There are unsaved edits: “Done” will save them
Линейный|Linear
Радиальный|Radial
Стирающий|Erase
Переименовать слой|Rename layer
Радиальный и стирающий градиент|Radial and eraser gradient
Пока включён «Градиент», над нижней панелью видны его настройки. «Линейный» ведёт цвет от точки касания к точке отпускания. «Радиальный»: первое касание ставит центр, протяжка задаёт радиус. «Стирающий» стирает рисунок от 100 % до 0 % - мягкий переход в прозрачность. Любой градиент остаётся внутри выделения. Урок включит градиент сам.|While “Gradient” is on, its settings show above the bottom bar. “Linear” runs the color from where you touch to where you lift. “Radial”: the first touch sets the center, dragging sets the radius. “Erase” erases the drawing from 100% to 0% for a soft fade to transparency. Any gradient stays inside the selection. The lesson turns the gradient on itself.
строка над нижней панелью рисования|row above the bottom drawing bar
строка настроек градиента|gradient settings row
Долго нажмите на строку слоя в панели «Слои»: откроется окно «Имя слоя». Введите новое название и нажмите Готово - имя сменится в списке и в обычной вкладке слоёв. Переименование - отдельный шаг истории: отмена возвращает прежнее имя, повтор - новое. Урок откроет панель сам.|Long-press a layer row in the “Layers” panel: the “Layer name” window opens. Type a new name and tap Done - the name changes in the list and in the regular layers tab. Renaming is a separate history step: undo brings back the old name, redo the new one. The lesson opens the panel itself.
Конструктор открывается на кисти, которой вы рисуете (встроенная станет копией). «Новая» создаёт кисть из текущих настроек, «Дублировать» - копию выбранной, «Удалить» убирает её. Правки - черновик: «Сохранить» записывает их, «Готово» тоже сохраняет несохранённое и закрывает окно.|The studio opens on the brush you are drawing with (a built-in one becomes a copy). “New” creates a brush from the current settings, “Duplicate” copies the selected one, “Delete” removes it. Edits are a draft: “Save” writes them, and “Done” also saves anything unsaved and closes the window.
«Сохранить» записывает кисть со всеми параметрами (разброс, узор, динамика) и сразу выбирает её. «Готово» сохраняет несохранённые правки и закрывает окно. На холсте и в превью меню кистей мазок такой же, как в песочнице.|“Save” writes the brush with all its settings (scatter, pattern, dynamics) and selects it at once. “Done” saves unsaved edits and closes the window. On the canvas and in the brush menu preview the stroke looks the same as in the sandbox.
Рисование и чистый холст|Drawing and clean canvas
«Кисть» на левой панели рисует прямо на холсте; выделение ограничивает кисть, ластик, заливку и градиент. «Полный экран» прячет панели: на чистом холсте есть своя панель рисования. Подробно - уроки „Рисование“, „Своя кисть“ и „Векторы“.|“Brush” on the left panel draws right on the canvas; a selection limits the brush, eraser, fill and gradient. “Full screen” hides the panels: the clean canvas has its own drawing bar. More in the “Drawing”, “Custom brush” and “Vectors” lessons.
На панели кисти «Градиент» превращает жест в плавную заливку, рядом - его настройки: «Линейный» ведёт цвет от касания к отпусканию, «Радиальный» - касание ставит центр, протяжка задаёт радиус, «Стирающий» плавно уводит рисунок в прозрачность. Всё остаётся внутри выделения. Урок включит градиент сам.|On the brush bar, “Gradient” turns a drag into a smooth fill, with its settings next to it: “Linear” runs the color from touch to lift, “Radial” - the touch sets the center and the drag sets the radius, “Erase” fades the drawing smoothly to transparency. Everything stays inside the selection. The lesson turns the gradient on itself.
панель кисти над холстом, когда включена кисть|brush bar above the canvas when the brush is on
панель кисти, справа от «Градиент»|brush bar, right of “Gradient”
Долгое нажатие на строку слоя открывает меню: «Переименовать» - введите имя и нажмите «Готово». Переименование - отдельный шаг, «Отменить» возвращает прежнее имя. На чистом холсте окно имени открывает долгое нажатие на строку в крупной панели слоёв.|A long press on a layer row opens its menu: “Rename” - type a name and tap “Done”. Renaming is a separate step, “Undo” brings back the old name. On the clean canvas the name window opens with a long press on a row in the large layers panel.
«Векторный» слой хранит линии как кривые: их можно править без потери качества. Текст, картинки, видео и звук добавляются из меню «Действия» и тоже становятся слоями. Подробно о векторах - урок „Векторы“.|A “Vector” layer stores lines as curves: you can edit them without losing quality. Text, pictures, video and sound are added from the “Actions” menu and become layers too. More about vectors in the “Vectors” lesson.
«Сбросить направляющие» выключает симметрию и сетки. Дальше - урок „Своя кисть“ про конструктор кистей, урок „Векторы“ про линии и фигуры без потери качества и урок „Покадровая анимация“: как оживить нарисованное.|“Reset guides” turns off symmetry and grids. Next: the “Custom brush” lesson about the brush builder, the “Vectors” lesson about lines and shapes without quality loss, and the “Frame-by-frame animation” lesson on bringing drawings to life.
Векторы|Vectors
Векторный слой: фигуры, перо, узлы и SVG|Vector layer: shapes, pen, nodes and SVG
Вектор хранит линии и фигуры как кривые: их можно увеличивать, двигать за узлы и перекрашивать без потери чёткости. Кнопка ⊕ над списком слоёв → «Векторный». На шагах про кисть и перо урок сам выберет векторный слой или создаст его.|A vector layer keeps lines and shapes as curves: you can scale them, drag their nodes and recolor them without losing sharpness. The ⊕ button above the layer list → “Vector”. On the brush and pen steps the lesson selects a vector layer itself or creates one.
Кисть рисует фигуры|The brush draws shapes
Включите «Кисть» на векторном слое: на панели кисти появятся «Путь» (линия от руки), «Линия», «Прямоугольник» и «Эллипс» - каждый жест становится отдельной фигурой. «Заливка» закрашивает новые замкнутые фигуры цветом кисти, толщина обводки - размер кисти. Урок включит кисть сам.|Turn on the “Brush” on a vector layer: the brush bar shows “Path” (freehand line), “Line”, “Rectangle” and “Ellipse” - each gesture becomes a separate shape. “Fill” fills new closed shapes with the brush color, the outline width is the brush size. The lesson turns the brush on itself.
панель кисти у векторного слоя|brush bar of a vector layer
Векторные кисти|Vector brushes
Пока выбран «Путь», рядом стили штриха: «Ровная» - одна толщина, «По нажиму» - толщина от нажима и наклона пера, «Тушь» - нажим и сужение на концах, «Каллиграфия» - плоское перо под 45°, работает и пальцем. Штрих остаётся вектором: его узлы потом можно двигать пером.|While “Path” is selected, stroke styles sit next to it: “Uniform” - one width, “By pressure” - width from pen pressure and tilt, “Ink” - pressure plus tapered ends, “Calligraphy” - a flat nib at 45° that works with a finger too. The stroke stays a vector: you can move its nodes with the pen later.
Готовые фигуры и правка|Ready shapes and editing
«Фигуры» на панели кисти добавляют на векторный слой круг, звезду, сердце, стрелку, облачко диалога и другие. «Убрать последнюю» снимает последнюю фигуру, «Очистить» - все фигуры слоя. «Цвет/толщина» перекрашивает фигуру, выбранную пером, цветом и размером кисти. Всё отменяется «Отменить».|“Shapes” on the brush bar add a circle, star, heart, arrow, speech bubble and more to the vector layer. “Remove last” takes off the last shape, “Clear” removes all shapes of the layer. “Color/width” recolors the shape selected with the pen using the brush color and size. Everything can be undone with “Undo”.
Перо: точные контуры|Pen: precise outlines
Инструмент «Путь» на левой панели - это перо. Тапами ставьте точки, протяжка от новой точки вытягивает ручки кривой. «Готово» завершает контур, тап по первой точке или «Замкнуть» замыкает его, «Убрать точку» снимает последнюю, «Отмена» сбрасывает начатый контур. Урок включит перо сам.|The “Path” tool on the left panel is the pen. Tap to place points, dragging from a new point pulls out curve handles. “Done” finishes the outline, a tap on the first point or “Close” closes it, “Remove point” takes off the last one, “Cancel” drops the outline in progress. The lesson turns the pen on itself.
панель пера над холстом|pen bar above the canvas
Узлы и ручки|Nodes and handles
Когда контур не начат, перо правит готовые фигуры: коснитесь узла и тяните его или его ручку. «Сгладить узел» даёт плавный изгиб, «Острый угол» - излом, «Независимые ручки» разводят ручки узла, «Сгладить контур» сглаживает весь контур. «Удалить узел» убирает выбранный узел.|When no outline is in progress, the pen edits finished shapes: touch a node and drag it or its handle. “Smooth node” makes a soft bend, “Corner” makes a sharp one, “Independent handles” splits the node handles, “Smooth path” smooths the whole outline. “Delete node” removes the selected node.
Объединить и вычесть|Union and subtract
Нарисуйте две замкнутые фигуры одну поверх другой и коснитесь пером узла верхней. «Объединить» склеивает их, «Вычесть» вырезает верхнюю из нижней, «Пересечь» оставляет общую часть, «Исключить» - всё, кроме общей. «Разобрать» снова делит результат на две фигуры.|Draw two closed shapes one over the other and touch a node of the top one with the pen. “Union” joins them, “Subtract” cuts the top one out of the bottom one, “Intersect” keeps the shared part, “Exclude” keeps everything except it. “Release” splits the result back into two shapes.
Наклон и искажение|Skew and distort
«Наклон/искажение фигуры» ставит рамку вокруг выбранной фигуры, «Все фигуры слоя» - вокруг всего рисунка. Тяните углы и стороны: «Свободно», «Наклон», «Искажение» и «Пропорционально» меняют поведение рамки, «Числа…» - точные значения. «Применить» закрепляет результат, «Отмена» возвращает как было.|“Skew/distort shape” puts a frame around the selected shape, “All layer shapes” around the whole drawing. Drag the corners and sides: “Free”, “Skew”, “Distortion” and “Proportional” change how the frame behaves, “Numbers…” sets exact values. “Apply” keeps the result, “Cancel” restores it.
SVG, анимация и экспорт|SVG, animation and export
«Действия» → «SVG в текущий проект (векторные слои)» переносит рисунок SVG в векторные слои. Векторный слой анимируется ключами «◆ Add Key», как любой слой, и сохраняется в проекте и в экспорте. На чистом холсте векторный слой добавляется из меню ⋮ панели слоёв.|“Actions” → “SVG into current project (vector layers)” brings an SVG drawing in as vector layers. A vector layer is animated with “◆ Add Key” keys like any layer and is kept in the project and in exports. On the clean canvas a vector layer is added from the ⋮ menu of the layers panel.
Включите «Заливка» до того, как нарисуете фигуру: заливка действует на новые замкнутые фигуры.|Turn on “Fill” before you draw a shape: fill applies to new closed shapes.
Каждая правка вектора - фигура, узел, булева операция или наклон - снимается одним «Отменить».|Every vector edit - a shape, a node, a boolean operation or a skew - is undone with one “Undo”.
панель пера над холстом, после двух точек|pen bar above the canvas, after two points
панель пера над холстом, после трёх точек|pen bar above the canvas, after three points
Градиент на панели кисти|Gradient on the brush bar
Картинка (PNG/JPEG)|Image (PNG/JPEG)
Референс под слоем|Reference below layer
Новый слой над выбранным: картинка вписывается в холст, разместите её рамкой «Трансформ»|A new layer above the selected one: the image fits the canvas, place it with the “Transform” frame
Образец позы под выбранным слоем, прозрачность 50%: обводите на слое выше|A pose reference below the selected layer at 50% opacity: trace it on the layer above
Референс «{}» под слоем: разместите рамкой «Трансформ», рисуйте на слое выше|Reference “{}” is below the layer: place it with the “Transform” frame, draw on the layer above
Картинка «{}» вписана в холст: разместите её рамкой «Трансформ»|Image “{}” fits the canvas: place it with the “Transform” frame
Картинка и референс|Image and reference
Меню ⋮ в панели «Слои»: «Картинка (PNG/JPEG)» добавляет файл новым слоем над выбранным, «Референс под слоем» - под ним с прозрачностью 50 %, чтобы обводить позу. Картинка вписывается в холст, и сразу включается «Трансформ»: двигайте, масштабируйте и поворачивайте её рамкой без потери чёткости. Вставку убирает одно «Отменить».|The ⋮ menu in the “Layers” panel: “Image (PNG/JPEG)” adds a file as a new layer above the selected one, “Reference below layer” puts it underneath at 50% opacity so you can trace a pose. The image fits the canvas and “Transform” turns on right away: move, scale and rotate it with the frame without losing sharpness. One “Undo” removes the insert.
панель «Слои» на чистом холсте, меню ⋮|“Layers” panel on the clean canvas, ⋮ menu
Кисть «{}» импортирована без текстуры: её нет в QR-коде и на этом устройстве, поэтому штамп круглый. Загрузите пакет .vtbrush с этой кистью, чтобы получить текстуру|Brush “{}” was imported without its texture: it is neither in the QR code nor on this device, so the dab is round. Load a .vtbrush package with this brush to get the texture
Без нажима|No pressure
Всегда|Always
Принудительное ослабление|Forced taper
На кадр раньше|One frame earlier
На кадр позже|One frame later
На секунду раньше|One second earlier
На секунду позже|One second later
Начать с текущего кадра|Start at current frame
Удалить звук|Delete sound
с {} · {}|from {} · {}
Выделена группа: {} рисунков - перетащите, чтобы перенести; «Дубль группы», «−/+» и ручка меняют всю группу|Group selected: {} drawings - drag to move; “Duplicate group”, “−/+” and the handle change the whole group
Группу рисунков нельзя перенести сюда|The drawing group can't be moved here
Длина группы не меняется: рисунки уже {} кадров или нет места|Group length unchanged: drawings are already {} frames or there is no room
Длина рисунков группы ({}): {}|Length of group drawings ({}): {}
Нет места для копий: достигнута наибольшая длительность проекта|No room for copies: the project has reached its maximum duration
Палец, мышь и перо без датчика рисуют линию одной толщины. Откройте «Стилус» на панели кисти и включите принудительное ослабление: режим без нажима сам сужает концы штриха только без датчика, режим всегда - и у стилуса. Ниже - длина сужения в начале и в конце, толщина и непрозрачность концов, скорость. «Стабилизатор» работает вместе с ним.|A finger, a mouse or a pen without a pressure sensor draws lines of one width. Open “Stylus” on the brush panel and turn on forced taper: the No pressure mode tapers the stroke ends only without a sensor, the Always mode does it for a stylus too. Below are the start and end taper length, end width and opacity, and speed. “Stabilizer” works together with it.
Звук в панели слоёв|Sound in the layers panel
Если в проекте есть музыка или голос, в панели «Слои» под слоями появляется раздел «Звук»: нота, имя, начало и длина дорожки. Динамик глушит звук, меню ⋮ сдвигает дорожку на кадр или «На секунду позже», «Начать с текущего кадра» ставит начало на бегунок, «Удалить звук» убирает дорожку. Выше и Ниже меняют порядок. Всё отменяется.|If the project has music or voice, the “Layers” panel shows a “Sound” section under the layers: note icon, name, start and length of the track. The speaker mutes it, the ⋮ menu shifts the track by a frame or “One second later”, “Start at current frame” puts its start at the playhead, “Delete sound” removes the track. Up and Down change the order. Everything can be undone.
панель «Слои» на чистом холсте, под слоями (если в проекте есть звук)|“Layers” panel on the clean canvas, below the layers (if the project has sound)
меню ⋮ строки звука в панели «Слои»|⋮ menu of the sound row in the “Layers” panel
Линия за пальцем|Line follows your finger
С кнопками «Линия», «Прямоугольник» и «Эллипс» фигура, пока вы ведёте пальцем, видна контуром с точками-ручками на углах - он идёт за пальцем без задержки на любом холсте. Отпустите палец - фигура встанет на слой векторной кривой. В режиме «Путь» тонкая направляющая показывает линию сразу, толщина по нажиму дорисовывается следом.|With “Line”, “Rectangle” and “Ellipse”, while you drag, the shape shows as an outline with handle dots at the corners - it follows your finger without delay on any canvas. Lift your finger and the shape lands on the layer as a vector curve. In “Path” mode a thin guide shows the line at once, and the pressure width is drawn right after.
Группа рисунков|Drawing group
Выделите долгим нажатием два рисунка или больше - над ними появится голубая скобка группы. Тяните любой выделенный рисунок - переедет вся группа. «Дубль группы» копирует её сразу следом, «−» и «+» после «Длина группы:» и правая ручка рамки меняют длину каждого рисунка группы. Каждое действие отменяется одним «Отменить».|Long-press two or more drawings to select them - a blue group bracket appears above them. Drag any selected drawing and the whole group moves. “Duplicate group” copies it right after itself; “−” and “+” after “Group length:” and the right frame handle change the length of every drawing in the group. Each action is undone with a single “Undo”.
С «Авто-длина таймлайна» проект удлиняется или укорачивается вслед за группой.|With “Auto timeline length” the project grows or shrinks along with the group.
Текстуры уменьшены до {} px, чтобы поместиться в QR-код: форма штампа и узор сохранятся, но станут мягче. Полное качество - пакет .vtbrush|Textures were reduced to {} px to fit into the QR code: the dab shape and pattern are kept but get softer. For full quality use a .vtbrush package
Кисть без текстуры|Brush without texture
Принудительное ослабление у этой кисти|Forced taper for this brush
Даже если в «Стилус» оно выключено: концы этой кисти сужаются всегда, и у пера тоже. Длины - из настроек «Стилус»|Even if it is off in “Stylus”: this brush always tapers its ends, with a pen too. Lengths come from the “Stylus” settings
Звуковая дорожка|Sound track
Действия со звуком|Sound actions
Толщина на концах|Width at the ends
Непрозрачность на концах|Opacity at the ends
Скорость → толщина без нажима|Speed → thickness without pressure
Концы штриха сами сужаются, когда рисуете пальцем, мышью или пером без датчика нажима. «Всегда» - и для стилуса (вместе с нажимом). Скорость: меньше 100 - быстрый штрих тоньше. Своё сужение кисти важнее; ластик и пиксельная кисть не меняются|Stroke ends taper by themselves when you draw with a finger, a mouse or a pen without a pressure sensor. “Always” - for a stylus too (together with pressure). Speed: below 100 a fast stroke is thinner. The brush's own taper wins; the eraser and pixel brush are not changed
Схема штриха|Stroke diagram
Дубль группы|Duplicate group
Длина группы:|Group length:
Удалить звуковую дорожку|Delete sound track
Удалить кость|Delete bone
Звук удалён: «{}». «Отменить» вернёт его|Sound deleted: “{}”. Undo brings it back
Звук в списке слоёв|Sound in the layer list
Музыка и голос видны под слоями в разделе «Звук»: нота, имя, начало и длина. Тап выбирает дорожку, корзина вверху рядом с «Отменить» становится «Удалить звуковую дорожку» и убирает её сразу. Динамик глушит звук, ⋮ сдвигает дорожку. «Отменить» вернёт удалённое.|Music and voice appear under the layers in the “Sound” section: a note, the name, start and length. A tap selects the track; the trash at the top next to “Undo” becomes “Delete sound track” and removes it at once. The speaker mutes the sound, ⋮ shifts the track. “Undo” brings back what was deleted.
правая панель «Слои», под слоями (если в проекте есть звук)|right panel “Layers”, under the layers (if the project has sound)
верхняя панель, рядом с «Отменить» (когда выбран звук)|top bar, next to “Undo” (when a sound is selected)
Выберите кость инструментом «Кости» - корзина вверху рядом с «Отменить» станет «Удалить кость». Кость уходит вместе с дочерними, привязанные к ним слои отвязываются и возвращаются на место. «Отменить» вернёт скелет целиком.|Select a bone with the “Bones” tool - the trash at the top next to “Undo” becomes “Delete bone”. The bone goes together with its children; layers bound to them are unbound and return to place. “Undo” brings back the whole skeleton.
верхняя панель, рядом с «Отменить» (когда выбрана кость)|top bar, next to “Undo” (when a bone is selected)
правая панель «Слои»|right panel “Layers”
Разрешение при Play|Playback resolution
Во время Play кадр рисуется в уменьшенный буфер и растягивается на экран - плавнее на больших холстах и слабых устройствах. «Авто» снижает до 75% и 50%, только если Play отстаёт. Пауза, рисование и экспорт - всегда 100%|During Play the frame is drawn into a reduced buffer and stretched to the screen - smoother on large canvases and slower devices. “Auto” lowers it to 75% and 50% only if Play falls behind. Pause, drawing and export are always 100%
Плавный Play: разрешение при Play|Smooth Play: playback resolution
Каждый рисунок попадает в память GPU один раз за Play, поэтому новые кадры не тормозят проигрывание. Если Play всё же дёргается, в «Настройках» на вкладке «Общие» есть «Разрешение при Play»: «Авто» (по умолчанию) снижает до 75% и 50%, только если Play отстаёт. Пауза, рисование и экспорт всегда в 100%.|Each drawing goes into GPU memory once per Play, so new frames don't slow playback down. If Play still stutters, open “Settings”, the “General” tab, and use “Playback resolution”: “Auto” (default) lowers it to 75% and 50% only if Play falls behind. Pause, drawing and export are always at 100%.
Слой не готов к рисованию: штрих отменён, повторите|The layer isn't ready for drawing: stroke cancelled, try again
В архиве несколько проектов: распакуйте его и импортируйте каждый проект (.tsproj) отдельно|The archive contains several projects: unzip it and import each project (.tsproj) separately
Файл пустой: похоже, он не докачался из мессенджера или облака. Дождитесь загрузки и повторите импорт|The file is empty: it probably didn't finish downloading from the messenger or cloud. Wait for the download to finish and import again
Это веб-страница, а не файл проекта: в мессенджере или облаке скачайте сам файл, а не ссылку на него|This is a web page, not a project file: in the messenger or cloud, download the file itself, not a link to it
Файл .tsproj повреждён или скачан не полностью: сохраните его из мессенджера или облака заново и повторите импорт|The .tsproj file is damaged or incomplete: save it again from the messenger or cloud and import again
Облегчённо при Play: по 1 рисунку до и после|Light during Play: 1 drawing before and after
Сбросить вид|Reset view
Пипетка: ведите по холсту, отпустите - цвет взят|Color Picker: drag over the canvas, release to pick the color
«Смазка» размазывает краску по ходу пальца, как мокрую. «Пипетка»: прижмите палец к холсту - над ним появится капля с цветом под остриём; ведите, цвет меняется на лету, и отпустите - он станет цветом кисти. Пипетка берёт цвет и с окна референса, а долгое нажатие на холсте делает то же без инструмента.|“Smudge” drags paint along your finger as if it were wet. “Color Picker”: press your finger on the canvas - a drop showing the color under its tip appears above it; drag and the color updates live, release and it becomes the brush color. The picker also takes colors from the reference window, and a long press on the canvas does the same without the tool.
Долгое нажатие на кнопку кальки: «Глубина» (0-4 рисунка до и после), «Прозрачность» и «Цвет» каждой стороны, «Шаг» (каждый или через 1-3 рисунка), «Калька во время воспроизведения», «Облегчённо при Play…», «Соседние слои-рисунки… тоже», «Затухание», «Тонировать цветом», «Out of Pegs» и раздел «Твиннинг» (калька для анимации по ключам). «Сбросить» - исходные значения.|Long-press the onion skin button: “Depth” (0-4 drawings before and after), “Opacity” and “Color” for each side, “Step” (every drawing or every 2nd-4th), “Onion skin during playback”, “Light during Play…”, “Neighboring drawing layers… too”, “Falloff”, “Tint with color”, “Out of Pegs” and the “Tweening” section (onion skin for key animation). “Reset” restores the defaults.
«Играть»: рисунки сменяются со своими длинами, пустые промежутки пусты. Калька в Play видна, если включена «Калька во время воспроизведения»: призраки идут точно со своим кадром, без лишней подгрузки, а с «Облегчённо при Play…» - по одному рисунку до и после. На паузе калька снова полная. Экспорт GIF и MP4 показывает те же отрезки.|“Play”: drawings change with their own lengths, empty gaps stay empty. Onion skin is visible during playback if “Onion skin during playback” is on: ghosts stay exactly in step with their frame without extra loading, and with “Light during Play…” you see one drawing before and after. On pause the onion skin is full again. GIF and MP4 export shows the same segments.
Тяните окно за шапку со словом «Референс» - оно не уходит за край экрана. Размер меняется за левую, правую или нижнюю сторону и за нижние уголки. Положите окно туда, где оно не мешает рисовать.|Drag the window by the header labeled “Reference” - it stays on screen. Resize it by the left, right or bottom edge and by the bottom corners. Put the window where it doesn't get in the way of drawing.
Приблизьте и поверните образец|Zoom and rotate the reference
Внутри окна картинку двигают одним пальцем или пером, двумя пальцами - масштабируют и поворачивают, как холст. Кнопка-прицел «Сбросить вид» в шапке возвращает картинку целиком на место.|Inside the window, move the picture with one finger or a stylus; use two fingers to zoom and rotate it, just like the canvas. The crosshair button “Reset view” in the header puts the whole picture back in place.
Цвет с референса|Color from the reference
Выберите «Пипетка» и коснитесь картинки в окне или просто задержите палец на ней: над пальцем появится капля с цветом. Ведите - цвет меняется на лету, отпустите - он станет цветом кисти. Прозрачные места цвет не меняют.|Select “Color Picker” and touch the picture in the window, or just hold your finger on it: a drop with the color appears above your finger. Drag and the color updates live; release and it becomes the brush color. Transparent areas don't change the color.
Liquify: рисунок слоя сменился во время мазка, повторите мазок|Liquify: the layer drawing changed during the stroke, repeat the stroke
Подождите: предыдущее действие ещё записывается|Please wait: the previous action is still being saved
Цветные|Colored
Без цвета (полупрозрачные)|No color (semi-transparent)
Без цвета: соседние рисунки видны в своих настоящих цветах, только полупрозрачно - насколько, задаёт «Прозрачность» каждой стороны. Так же на паузе, при рисовании, при Play (и облегчённо) и на зацикленных рисунках-слоях.|No color: neighboring drawings appear in their real colors, only semi-transparent - how much is set by each side's “Opacity”. The same on pause, while drawing, during Play (including the light mode) and on looped drawing layers.
Привяжите слой к родителю|Bind a layer to a parent
Окно «Иерархия трансформаций»|The “Transform hierarchy” window
Анимируйте родителя|Animate the parent
Отвязка и отмена|Unlinking and undo
1) Выберите слой-ребёнка, например глаза (можно сразу несколько слоёв). 2) Вкладка «Свойства» → «Привязать к родителю (Parent)». 3) В списке коснитесь родителя, например головы: слой, группа или кость. Кнопка покажет «Родитель: …». Сам слой не сдвигается - родитель ведёт его с этого момента.|1) Select the child layer, for example the eyes (several layers at once are fine). 2) “Properties” tab → “Bind to parent”. 3) In the list, tap the parent, for example the head: a layer, group or bone. The button will show “Parent: …”. The layer itself does not move - the parent drives it from now on.
Значок дерева на панели таймлайна. Сверху - выбранный слой: «Родитель», «Выбрать…» (сменить родителя), «Отвязать»; ниже «Цепочка привязок» и «Группы», через которые приходит трансформация. «Все привязки» - дерево: касание строки выбирает слой, значок разрыва снимает одну привязку, «Отвязать всё» - все сразу.|The tree icon on the timeline toolbar. At the top is the selected layer: “Parent”, “Choose…” (change the parent), “Unlink”; below are the “Link chain” and “Groups” that pass the transform down. “All links” is a tree: tapping a row selects the layer, the broken-link icon removes one link, “Unlink all” removes them all.
Поставьте родителю ключи «◆ Add Key»: ребёнок повторит его сдвиг, поворот и масштаб и вращается вокруг опорной точки родителя. Свои ключи ребёнка добавляются поверх (глаза моргают, пока голова поворачивается). Цепочка может быть длинной: плечо → локоть → кисть. Петлю сделать нельзя: «Нельзя: родитель сам привязан к этому слою».|Give the parent keys with “◆ Add Key”: the child repeats its move, rotation and scale and rotates around the parent's pivot. The child's own keys are added on top (the eyes blink while the head turns). Chains can be long: shoulder → elbow → hand. A loop is impossible: “Not allowed: the parent is itself bound to this layer”.
«Без родителя (Unparent)» во вкладке «Свойства» или «Отвязать» в окне иерархии возвращают слою его собственную трансформацию. Каждая привязка и отвязка - один шаг истории: «Отменить» вернёт прежнего родителя. Привязки сохраняются в проекте и работают при Play и экспорте.|“No parent (Unparent)” in the “Properties” tab or “Unlink” in the hierarchy window gives the layer back its own transform. Each bind and unlink is one history step: “Undo” restores the previous parent. Links are saved in the project and work during Play and export.
Долгое нажатие на кнопку кальки: «Глубина» (0-4 рисунка до и после), «Прозрачность» и «Цвет» каждой стороны, «Шаг» (каждый или через 1-3 рисунка), «Калька во время воспроизведения», «Облегчённо при Play…», «Соседние слои-рисунки… тоже», «Затухание», «Без цвета (полупрозрачные)», «Out of Pegs» и раздел «Твиннинг» (калька для анимации по ключам). «Сбросить» - исходные значения.|Long-press the onion skin button: “Depth” (0-4 drawings before and after), “Opacity” and “Color” for each side, “Step” (every drawing or every 2nd-4th), “Onion skin during playback”, “Light during Play…”, “Neighboring drawing layers… too”, “Falloff”, “No color (semi-transparent)”, “Out of Pegs” and the “Tweening” section (onion skin for key animation). “Reset” restores the defaults.
Слияние с символом|Merging with a symbol
Слияние покадрового слоя|Merging a frame-by-frame layer
У символа своя внутренняя анимация. Плоское слияние оставит только текущий кадр: остальные формы символа пропадут.|The symbol has its own inner animation. A flat merge keeps only the current frame: the symbol's other forms will be lost.
В покадровом слое несколько рисунков. Плоское слияние оставит только рисунок текущего кадра.|The frame-by-frame layer has several drawings. A flat merge keeps only the drawing of the current frame.
Для объединения частей с символами без потери анимации используйте Группу слоёв или Иерархию привязок, а не плоское слияние слоёв|To combine parts with symbols without losing animation, use a Layer Group or the parenting Hierarchy instead of a flat layer merge
Для объединения частей с символами без потери анимации используйте Группу слоёв или Иерархию привязок, а не плоское слияние слоёв.|To combine parts with symbols without losing animation, use a Layer Group or the parenting Hierarchy instead of a flat layer merge.
Объединить в группу (анимация сохранится)|Combine into a group (animation is kept)
Создать общий символ (анимация сохранится)|Create a shared symbol (animation is kept)
Запечь кадр в новый слой (исходные слои скроются)|Bake the frame into a new layer (source layers are hidden)
Слить с потерей анимации (Undo вернёт)|Merge and lose the animation (Undo restores)
Кадр запечён в новый слой «{}». Исходные слои скрыты, но не изменены: анимация и остальные кадры сохранены (Undo уберёт копию)|Frame baked into the new layer “{}”. The source layers are hidden but unchanged: the animation and other frames are kept (Undo removes the copy)
Слито слоёв: {}. Эти слои нельзя слить в пиксели нижнего, поэтому анимация застыла на текущем кадре (Undo вернёт слои)|Layers merged: {}. These layers cannot be merged into the pixels of the lower one, so the animation froze on the current frame (Undo restores the layers)
Play тяжёлый для этого устройства: показ снижен до 50%, пауза и экспорт - в полном качестве. Быстрее: «Play только в текущей сцене» (окно «Сцены»), меньше слоёв с эффектами, «Облегчённо при Play» у кальки|Play is heavy for this device: the preview is lowered to 50%, pause and export stay at full quality. Faster: “Play only the current scene” (the “Scenes” window), fewer layers with effects, “Light during Play” for the onion skin
Play отстаёт даже при уменьшенном «Разрешении при Play»: пауза и экспорт - в полном качестве. Быстрее: «Play только в текущей сцене» (окно «Сцены»), меньше слоёв с эффектами, «Облегчённо при Play» у кальки|Play still lags even with a reduced “Playback resolution”: pause and export stay at full quality. Faster: “Play only the current scene” (the “Scenes” window), fewer layers with effects, “Light during Play” for the onion skin
Подтягивать следующие рисунки при укорочении|Pull up following drawings when shortening
Укоротили рисунок покадрового слоя («−», ручка рамки, группа) - следующие рисунки сдвигаются влево на освободившиеся кадры, промежутки между ними сохраняются. Выкл. - остаётся пустой промежуток, как раньше. Undo отменяет одним шагом|When a drawing of a frame-by-frame layer gets shorter (“−”, the frame handle, a group), the following drawings move left into the freed frames; gaps between them are kept. Off: an empty gap stays, as before. Undo reverts it in one step
Длина рисунка: {} · следующие рисунки подтянуты ({})|Drawing length: {} · following drawings pulled up ({})
Не удалось создать проект|Could not create the project
Конструктор открывается на кисти, которой вы рисуете (встроенная станет копией). Ряд сверху: «Новая» (+) создаёт кисть из текущих настроек, «Дублировать» (две страницы) - копию выбранной, «Удалить» (корзина) убирает её. Правки - черновик: «Сохранить» записывает их, «Готово» тоже сохраняет несохранённое и закрывает окно.|The studio opens on the brush you are drawing with (a built-in one becomes a copy). The top row: “New” (+) creates a brush from the current settings, “Duplicate” (two pages) copies the selected one, “Delete” (trash can) removes it. Edits are a draft: “Save” writes them, and “Done” also saves anything unsaved and closes the window.
Стрелка «Экспорт…» предлагает: «В файл (.vtbrush)» - выбранная кисть с картинками кончика и узора, «Все свои кисти в файл (.vtbrush)» или «В QR-код». Стрелка «Импорт…»: «Из файла (.vtbrush)» или «Из QR-кода (Картинка)». Так кистями делятся и переносят их на другое устройство.|The “Export…” arrow offers: “To file (.vtbrush)” - the selected brush with its tip and pattern images, “All custom brushes to file (.vtbrush)” or “To QR code”. The “Import…” arrow: “From file (.vtbrush)” or “From QR code (picture)”. This is how you share brushes and move them to another device.
«В QR-код» показывает QR-код выбранной кисти: другое устройство сканирует его прямо с экрана, картинку можно отправить или сохранить. «Из QR-кода (Картинка)» читает QR снимком камеры или с картинки и сразу выбирает кисть. Большая текстура в QR-код не помещается - кисть с ней переносит файл .vtbrush.|“To QR code” shows the QR code of the selected brush: another device scans it right off the screen, and the picture can be shared or saved. “From QR code (picture)” reads a QR code from a camera shot or a picture and selects the brush right away. A large texture does not fit in a QR code - a .vtbrush file carries the brush with it.
Импорт кистей|Import brushes
Экспорт кистей|Export brushes
Из файла (.vtbrush)|From file (.vtbrush)
Из QR-кода (Картинка)|From QR code (picture)
В файл (.vtbrush)|To file (.vtbrush)
Все свои кисти в файл (.vtbrush)|All custom brushes to file (.vtbrush)
В QR-код|To QR code
Кисти добавляются к своим, существующие не меняются|Brushes are added to your own; existing ones are not changed
Копию встроенной кисти сначала сохраните («Сохранить»), затем её можно экспортировать файлом|Save the copy of the built-in brush first (“Save”), then it can be exported as a file
конструктор кистей, стрелка вверх в ряду сверху|brush studio, the up arrow in the top row
конструктор кистей, стрелка вниз в ряду сверху|brush studio, the down arrow in the top row
окно выбора после «Экспорт…»|the choice window after “Export…”
окно выбора после «Импорт…»|the choice window after “Import…”
Не удалось открыть картинку: выберите PNG или JPEG с QR-кодом|Could not open the picture: choose a PNG or JPEG with a QR code
Читаю QR-код с картинки…|Reading the QR code from the picture…
Читаю файл кистей…|Reading the brush file…
Подойдёт QR-код кисти из VibeToon: сохранённая картинка, скриншот или снимок, код целиком в кадре|A VibeToon brush QR code works: a saved picture, a screenshot or a photo, with the whole code in the frame
Другая картинка…|Another picture…
Другой файл…|Another file…
Скрыть|Hide
Свернуть песочницу|Collapse sandbox
Развернуть песочницу|Expand sandbox
под песочницей, слева (в портрете)|below the sandbox, on the left (in portrait)
Автопоиск не нашёл QR-код. Обведите код рамкой и нажмите «Распознать»|Auto search found no QR code. Draw a frame around the code and tap “Recognize”
Читаю выбранную область…|Reading the selected area…
Распознать|Recognize
Весь кадр|Whole image
QR-код не распознан. Попробуйте более чёткий кадр или скриншот либо исходный PNG|QR code not recognized. Try a sharper photo or screenshot, or the original PNG
Рамка слишком мала: обведите QR-код целиком|The frame is too small: enclose the whole QR code
Сетка привязана к рисунку на этом кадре: другие рисунки слоя она больше не деформирует|The mesh is now bound to the drawing on this frame: it no longer deforms the layer's other drawings
Рисунок с сеткой удалён: создайте сетку заново («Авто-сетка»)|The drawing with the mesh was deleted: create the mesh again (“Auto mesh”)
Сетка этого слоя - на рисунке кадра {}. Перейдите к нему или нажмите «Авто-сетка», чтобы перенести сетку на этот рисунок|This layer's mesh is on the drawing at frame {}. Go to it, or tap “Auto mesh” to move the mesh to this drawing
Сетка: {} вершин · сетка перенесена на этот рисунок|Mesh: {} vertices · mesh moved to this drawing
Сетка по контуру: {} вершин · сетка перенесена на этот рисунок|Outline mesh: {} vertices · mesh moved to this drawing
Сетка - на рисунке кадра {}|Mesh is on the drawing at frame {}
Рисунок с сеткой удалён|The drawing with the mesh was deleted
К рисунку с сеткой|Go to mesh drawing
Выбрать все кадры|Select all frames
Выделено кадров: {} - новый эффект добавится только на них|Frames selected: {} - a new effect will apply only to them
Выделены все кадры слоя: {}|All frames of the layer selected: {}
Выделите кадры долгим нажатием на рисунки покадрового слоя|Select frames by long-pressing drawings on a frame-by-frame layer
На все кадры|To all frames
На всех кадрах|On all frames
На выделенные кадры ({})|To selected frames ({})
На кадрах: {}|On frames: {}
Эффект «{}» - на всех кадрах слоя|Effect “{}” - on all frames of the layer
Эффект «{}» - на выделенных кадрах: {}|Effect “{}” - on selected frames: {}
Эффект на кадрах - у покадрового слоя, не у группы|Per-frame effects are for frame-by-frame layers, not groups
Слой не готов к рисованию: рисунок слоя не загружен в видеопамять. Загружаю его заново - повторите через секунду|Layer not ready for drawing: the layer's drawing is not loaded into video memory. Reloading it - try again in a second
Слой не готов к рисованию: холст ещё запускается. Повторите через секунду|Layer not ready for drawing: the canvas is still starting. Try again in a second
Слой не готов к рисованию: не хватает видеопамяти на буфер штриха. Закройте другие приложения или уменьшите слой|Layer not ready for drawing: not enough video memory for the stroke buffer. Close other apps or make the layer smaller
Слой не готов к рисованию: текстура слоя не принимает запись. Загружаю рисунок заново - повторите|Layer not ready for drawing: the layer texture does not accept writing. Reloading the drawing - try again
Слой не готов к рисованию: текстура слоя не принимает запись. Сохраните проект и откройте его заново|Layer not ready for drawing: the layer texture does not accept writing. Save the project and open it again
Слой не готов к рисованию: не удалась копия слоя для отмены (Undo). Повторите - копия проверится заново|Layer not ready for drawing: the layer copy for Undo failed. Try again - the copy will be rechecked
Слой не готов к рисованию: ошибка видеокарты при начале штриха. Повторите|Layer not ready for drawing: GPU error at the start of the stroke. Try again
Слой не готов к рисованию: рисунок слоя сменился во время штриха. Повторите|Layer not ready for drawing: the layer's drawing changed during the stroke. Try again
Сначала поставьте пины первой цепочки|Place the pins of the first chain first
Новая цепочка {}: тапами поставьте её пины|New chain {}: tap to place its pins
Пин {}, цепочка {}/{}: тяните его, рисунок следует за точкой|Pin {}, chain {}/{}: drag it, the drawing follows the point
Сетки нет: стирать нечего|No mesh: nothing to erase
Не больше {} вершин|No more than {} vertices
Здесь сетка уже есть|There is already a mesh here
Кисть сетки: +{} вершин (всего {})|Mesh brush: +{} vertices ({} total)
Нельзя стереть всю сетку: используйте «Удалить»|You can't erase the whole mesh: use “Delete”
Кисть сетки: закрасьте область - в ней появятся вершины|Mesh brush: paint an area - vertices will appear in it
Ластик сетки: проведите - треугольники стираются|Mesh eraser: swipe - triangles are erased
Цепочка {}/{}|Chain {}/{}
Новая цепочка|New chain
Кисть сетки|Mesh brush
Ластик сетки|Mesh eraser
Рамка трансформации по рисунку|Transform frame by drawing
Рамка с ручками строится по нарисованному, а не по краям слоя размером с холст. У группы - по рисункам всех её слоёв. Круглая ручка сверху поворачивает без масштаба|The handle frame is built around what is drawn, not the edges of a canvas-sized layer. For a group - around the drawings of all its layers. The round handle on top rotates without scaling
Предпросмотр кривой: шарик движется по ней|Curve preview: a ball moves along it
Эффект уже на этих кадрах|The effect is already on these frames
Точки и линии|Points and lines
Точки|Points
Удаление|Removal
Новая линия|Start new line
Внутренние точки|Inner points
Автозаполнение|Auto-fill
Очистить точки|Clear points
Удаление: тап по точке убирает её с линиями, по линии - только линию|Removal: tap a point to remove it with its lines, tap a line to remove only the line
Ставьте точки по контуру: каждая соединяется с предыдущей|Place points along the outline: each one connects to the previous one
Контур замкнут: «Автозаполнение» построит треугольники|Outline closed: “Auto-fill” will build the triangles
Точки сетки: тяните точку, тап по линии добавляет точку на ней|Mesh points: drag a point, tap a line to add a point on it
Точек: {} · замкните контур тапом по первой точке|Points: {} · close the outline by tapping the first point
Точка не сдвинулась дальше: линии пересеклись бы|The point stopped here: the lines would cross
Линия пересекла бы другую линию - не проведена|The line would cross another line - not drawn
Слишком близко к другой точке|Too close to another point
Контур замкнут: нажмите «Автозаполнение»|Outline closed: press “Auto-fill”
Автозаполнение: нужно хотя бы 3 точки|Auto-fill: at least 3 points are needed
Автозаполнение: контур не замкнут - соедините последнюю точку с первой|Auto-fill: the outline is not closed - connect the last point to the first
Автозаполнение: линии пересекаются - исправьте контур|Auto-fill: lines cross - fix the outline
Автозаполнение: {} вершин, {} треугольников|Auto-fill: {} vertices, {} triangles
Автозаполнение: {} вершин, {} треугольников · точек вне контура: {}|Auto-fill: {} vertices, {} triangles · points outside the outline: {}
Точки сетки удалены|Mesh points removed
Заливка: коснитесь замкнутой области; «Все слои» берёт контур и со слоя линий, «Зазор» закрывает щели|Fill: tap a closed area; “All layers” also takes the outline from the line layer, “Gap” closes gaps
Пустой кадр: создан новый рисунок - обведите область ещё раз|Empty frame: a new drawing was created - outline the area again
Пустой кадр: создан новый рисунок для заливки|Empty frame: a new drawing was created for the fill
Новый рисунок ещё готовится: коснитесь заливкой ещё раз|The new drawing is still being prepared: tap with Fill again
Касание вне рисунка слоя: коснитесь внутри кадра|The tap is outside the layer drawing: tap inside the frame
Заливка дошла до краёв кадра: контур не замкнут - увеличьте «Зазор»; «Отменить» вернёт как было|The fill reached the frame edges: the outline is not closed - increase “Gap”; “Undo” restores it
Заливка дошла до краёв кадра: контур не замкнут или он на другом слое - включите «Все слои» или увеличьте «Зазор»|The fill reached the frame edges: the outline is not closed or is on another layer - turn on “All layers” or increase “Gap”
Остановите воспроизведение, затем повторите|Stop playback, then try again
Сначала примените или отмените трансформ выделения|First apply or cancel the selection transform
Фрагмент вырезан: перейдите на другой кадр или слой и нажмите «Вставить фрагмент»|Fragment cut: go to another frame or layer and press “Paste fragment”
Фрагмент скопирован: перейдите на другой кадр или слой и нажмите «Вставить фрагмент»|Fragment copied: go to another frame or layer and press “Paste fragment”
Буфер пуст: сначала скопируйте или вырежьте фрагмент|The clipboard is empty: copy or cut a fragment first
Вставка - в слой-картинку: выберите его или создайте «Новый слой»|Paste goes into an image layer: select one or create a “New layer”
Пустой кадр: создан новый рисунок для вставки|Empty frame: a new drawing was created for the paste
Новый рисунок ещё готовится: повторите вставку|The new drawing is still being prepared: paste again
Фрагмент целиком за краем кадра: вставка не выполнена|The fragment is entirely outside the frame: nothing was pasted
Фрагмент уже здесь: пиксели не изменились|The fragment is already here: pixels did not change
Фрагмент вставлен, часть за краем кадра обрезана; «Отменить» уберёт вставку|Fragment pasted, the part outside the frame was clipped; “Undo” removes the paste
Фрагмент вставлен и выделен: тяните его инструментом «Выделение»; «Отменить» уберёт вставку|Fragment pasted and selected: drag it with the “Selection” tool; “Undo” removes the paste
Сетки нет: «Авто-сетка», «Кисть сетки» (ластик стирает лишнее) или вручную «Точки и линии» → «Автозаполнение»|No mesh: “Auto mesh”, “Mesh brush” (the eraser removes extra) or manually “Points and lines” → “Auto-fill”
В режиме «Сетка» выберите слой. Сетку можно создать автоматически («Авто-сетка» или первое касание «+Пин»), кистью («Кисть сетки» - по закрашенной области, «Ластик сетки» стирает лишнее) или вручную: «Точки и линии» - точки по контуру, замкните его и нажмите «Автозаполнение». Пины гнут картинку плавно, как резину: «+Пин» ставит пин, «Пин» тянет его.|In “Mesh” mode, select a layer. A mesh can be created automatically (“Auto mesh” or the first “+Pin” tap), with a brush (“Mesh brush” - over the painted area, “Mesh eraser” removes extra) or manually: “Points and lines” - points along the outline, close it and press “Auto-fill”. Pins bend the image smoothly, like rubber: “+Pin” places a pin, “Pin” drags it.
«Заливка» закрашивает замкнутую область цветом кисти одним касанием. «Все слои» берёт контур и с видимых слоёв того же места (линии на отдельном слое), зазор закрывает щели в контуре. На пустом кадре покадрового слоя заливка создаёт новый рисунок. «Лассо-заливка» заливает фигуру, которую вы обводите пальцем: при отпускании контур замкнётся сам.|“Fill” paints a closed area with the brush color in one tap. “All layers” also takes the outline from visible layers in the same place (lines on a separate layer), and the gap closes gaps in the outline. On an empty frame of a frame-by-frame layer, the fill creates a new drawing. “Lasso fill” fills the shape you outline with your finger: the outline closes itself on release.
Фрагмент на другой кадр|A fragment to another frame
Обведите область инструментом «Выделение» и нажмите «Копировать фрагмент» или «Вырезать фрагмент». Перейдите на другой кадр или слой и нажмите «Вставить фрагмент»: он встанет на то же место, с прозрачностью, и сразу будет выделен - тяните его. На пустом кадре покадрового слоя сначала создаётся новый рисунок. Каждую операцию снимает одно «Отменить».|Outline an area with the “Selection” tool and press “Copy fragment” or “Cut fragment”. Go to another frame or layer and press “Paste fragment”: it lands in the same place, with transparency, and is selected right away - drag it. On an empty frame of a frame-by-frame layer a new drawing is created first. One “Undo” reverts each operation.
Копировать фрагмент|Copy fragment
над холстом, когда включено «Выделение»|above the canvas, when “Selection” is on
Вставить фрагмент|Paste fragment
Четыре способа создать сетку|Four ways to create a mesh
1) Автоматически: «Авто-сетка» или первое касание «+Пин». 2) «Кисть сетки»: закрасьте область - в ней появятся вершины. 3) «Ластик сетки» стирает лишние треугольники. 4) Вручную: «Точки и линии» - точки по контуру (каждая соединяется с предыдущей), тап по первой точке замыкает контур, затем «Автозаполнение»; «Внутренние точки» добавят вершины внутри.|1) Automatically: “Auto mesh” or the first “+Pin” tap. 2) “Mesh brush”: paint an area and vertices appear in it. 3) “Mesh eraser” removes extra triangles. 4) Manually: “Points and lines” - points along the outline (each connects to the previous one), a tap on the first point closes the outline, then “Auto-fill”; “Inner points” add vertices inside.
Способы сочетаются: начните с «Точки и линии», затем добавьте область инструментом «Кисть сетки» или сотрите лишнее инструментом «Ластик сетки».|The ways combine: start with “Points and lines”, then add an area with the “Mesh brush” tool or remove extra with the “Mesh eraser” tool.
Вырезать фрагмент|Cut fragment
Этот слой|This layer
Сетки нет: «Авто-сетка», «Кисть сетки» или «Точки и линии» → «Автозаполнение»|No mesh: “Auto mesh”, “Mesh brush” or “Points and lines” → “Auto-fill”
Копировать фрагмент (с Ctrl)|Copy fragment (with Ctrl)
Вырезать фрагмент (с Ctrl)|Cut fragment (with Ctrl)
Вставить фрагмент (с Ctrl)|Paste fragment (with Ctrl)
Нужна физическая клавиатура. Отмена, повтор, копирование, вырезание и вставка фрагмента работают вместе с Ctrl.|A physical keyboard is needed. Undo, redo, copying, cutting and pasting a fragment work together with Ctrl.
С клавиатурой: Ctrl+C, Ctrl+X, Ctrl+V.|With a keyboard: Ctrl+C, Ctrl+X, Ctrl+V.
над холстом, когда включена «Заливка»|above the canvas, when “Fill” is on
{} %/с|{} %/s
Библиотека шрифтов|Font library
Блоком|As a block
Включите «Кисть пути» и проведите пальцем или стилусом по холсту|Turn on “Path brush” and swipe a finger or stylus across the canvas
Диаметр|Diameter
Замкнутый|Closed
Кисть пути|Path brush
Кисть пути выключена|Path brush is off
Нарисуйте заново, чтобы заменить путь. Конец рядом с началом замыкает путь.|Draw again to replace the path. Ending near the start closes the path.
Обратное направление|Reverse direction
По буквам|Per letter
По пути|Along a path
Поворот пути|Path rotation
Положение на пути|Position on path
Правка поставит ключ на этом кадре|An edit will set a key on this frame
Привязка|Anchor
Проведите пальцем или стилусом по холсту: текст ляжет на нарисованный путь|Swipe a finger or stylus across the canvas: the text will follow the drawn path
Прогиб|Sag
Прямая|Straight line
Прямая строка|Straight line of text
Путь текста нарисован|Text path drawn
Раскладка текста|Text layout
Свои шрифты хранятся в приложении: они доступны во всех текстах и проектах без повторного выбора файла.|Your fonts are stored in the app: they are available in all texts and projects without picking the file again.
Своих шрифтов пока нет|No custom fonts yet
Свой путь|Custom path
Скорость по пути|Speed along path
Скругление углов|Corner rounding
Сначала выберите текстовый слой|Select a text layer first
Блик: скорость, 1/с|Sweep: speed, 1/s
Буквы появляются по одной|Letters appear one by one
Вложенные слои|Nested layers
Высота, px|Height, px
Движение|Motion
Движение по пути|Move Along Path
Длина заострения, px|Taper length, px
Для слоя линий: концы штрихов заостряются, «Толщина» утолщает или утончает, «Каллиграфия» - перо под углом|For a line layer: stroke ends taper, “Thickness” thickens or thins, “Calligraphy” is an angled nib
Дрожание букв, сила и частота с ключами|Letters jitter; strength and frequency with keys
Заострение концов|End taper
Золото|Gold
Из центра|From the center
Кадров в секунду|Frames per second
Каллиграфия, px|Calligraphy, px
Квантование времени|Time Quantization
Контур и линия|Contour and line
Контурный градиент|Contour Gradient
Копий|Copies
Лёд|Ice
Мягкость края|Edge softness
Начертание|Font weight
Начертание меняется от и до|The weight changes from and to
Неон|Neon
Неровность края|Edge roughness
Огонь|Fire
Отголоски кадров|Frame Echo
Перелив цвета вдоль края рисунка; «Сдвиг» с ключами или «Скорость» - цвет бежит по контуру|Color flows along the drawing's edge; key “Offset” or set “Speed” to make the color run around the contour
Плавный твин обновляется шагами (например, 8 или 12 кадров в секунду) - фактура покадровой анимации|A smooth tween updates in steps (for example 8 or 12 frames per second) for a frame-by-frame look
По волне|Along a wave
По кругу|In a circle
По направлению|By direction
По прямой|In a line
Поворот фигуры, °|Shape rotation, °
Положение, %|Position, %
Полупрозрачный след прошлых кадров: твин и покадровая; «Тонировка» окрашивает след|A semi-transparent trail of previous frames, for tweens and frame-by-frame; “Tint” colors the trail
Появление|Appear
Прогресс рисования|Drawing Progress
Прогресс, %|Progress, %
Путь и время|Path and time
Радуга|Rainbow
Размножает рисунок: по кругу (радиальный повтор, «Угол» - дуга), по прямой, по волне или сеткой; ключи «Фазы» - копии бегут|Duplicates the drawing: in a circle (radial repeat, “Angle” is the arc), in a line, along a wave or in a grid; keys on “Phase” make the copies run
Свечение кончика|Tip glow
Свечение краёв|Edge Glow
Свечение по границе формы; «Блик» - световая полоса пробегает по краю (Glow Scan)|A glow on the shape's border; “Sweep” runs a light band across the edge (Glow Scan)
Сдвиг фазы|Phase shift
Сеткой|In a grid
Скорость, об/с|Speed, rev/s
Слой едет по фигуре, начиная со своего места; ключи «Положения» и «Скорости» - с кривыми. Свой нарисованный путь - слой «Путь» → «Прикрепить к пути…»|The layer travels along the shape starting from its own place; keys on “Position” and “Speed” use curves. For your own drawn path use the “Path” layer → “Attach to path…”
Случайные символы складываются в текст|Random characters settle into the text
Сначала линии|Lines first
Способ|Method
Строка, дуга или фигура; положение с ключами|Line, arc or shape; position with keys
Сужение обводки|Stroke Taper
Текст по пути и контуру|Text on a path and contour
Толщина, px|Thickness, px
Тонировка|Tint
Угол блика, °|Sweep angle, °
Угол пера, °|Nib angle, °
Фаза|Phase
Фигура|Shape
Форма и путь|Shape and path
Числа и время|Numbers and time
Число или время бежит от и до|A number or time runs from and to
Шаг, px|Step, px
Шаг, кадров|Step, frames
Ширина блика|Sweep width
Ширина, px|Width, px
Скорость, %/с|Speed, %/s
Выбрана группа: сетка - у слоя «{}»|Group selected: the mesh belongs to layer “{}”
К слою с сеткой|Go to meshed layer
Выбрать слой «Путь»|Choose a Path layer
Отменить рисование|Cancel drawing
Отцепить от пути|Detach from path
Перерисовать путь|Redraw path
Проведите пальцем по холсту: слой поедет по нарисованному пути|Swipe across the canvas: the layer will follow the drawn path
Проведите пальцем по холсту: это будет путь слоя|Swipe across the canvas: this will be the layer's path
Пунктир на холсте - фигура и размер пути|The dashed line on the canvas shows the path shape and size
Путь «{}» перерисован|Path “{}” redrawn
Путь нарисован: слой едет по нему («Положение» и «Скорость» эффекта)|Path drawn: the layer follows it (the effect's Position and Speed)
Свой путь не задан: нарисуйте его или выберите слой «Путь»|No custom path yet: draw one or choose a Path layer
Свой путь: слой «{}» - слой едет по нему|Custom path: layer “{}”, the layer follows it
Слой едет по фигуре (пунктир на холсте), начиная со своего места; ключи «Положения» и «Скорости» - с кривыми. «Свой путь» - нарисуйте путь кнопкой в эффекте или выберите слой «Путь»|The layer moves along the shape (dashed on the canvas) starting from where it is; Position and Speed keys use curves. Custom path: draw a path with the button in the effect or choose a Path layer
Слой ещё и прикреплён к пути «{}»: смещения складываются|The layer is also attached to path “{}”: the offsets add up
Слоёв «Путь» нет - нарисуйте путь|No Path layers: draw a path
Сначала добавьте эффект «Движение по пути»|Add the Move Along Path effect first
Траектории эффектов при воспроизведении|Effect paths during playback
Пунктир фигуры или своего пути эффекта «Движение по пути» у выбранного слоя виден и во время Play; не экспортируется|The dashed shape or custom path of the selected layer's Move Along Path effect stays visible during Play; not exported
Текст по пути, свои шрифты и эффекты текста - в уроке «Текст по пути, шрифты и эффекты текста».|Text on a path, your own fonts and text effects are covered in the lesson “Text on a path, fonts and text effects”.
Текст по пути, шрифты и эффекты текста|Text on a path, fonts and text effects
Раскладка, фигуры пути, ключи и свои шрифты|Layout, path shapes, keys and your own fonts
Где настройки текста|Where the text settings are
Выберите текстовый слой: на панели «Свойства» откроется вкладка «Текст». Раскладка по пути, эффекты текста и шрифты есть только у текстовых слоёв. Картинку, рисунок, группу, слой PSD или символ по пути ведёт эффект «Движение по пути» (урок «Эффекты: путь, отголоски и группы»).|Select a text layer: the Text tab opens in the Properties panel. Path layout, text effects and fonts exist only for text layers. To move an image, drawing, group, PSD layer or symbol along a path, use the Move Along Path effect (lesson “Effects: path, echo and groups”).
Во вкладке «Текст» откройте «Эффекты текста» → «Форма и путь» → «Текст по пути и контуру». В блоке «Раскладка текста» выберите «Прямая строка» или «По пути». У прямой строки «Текст по контуру» гнёт её дугой: «Изгиб дуги» от -100 до 100.|On the Text tab open Text effects → Shape and path → Text on a path and contour. In the Text layout block choose Straight line of text or Along a path. For a straight line, Text on path bends it into an arc: Arc bend from -100 to 100.
Фигуры пути|Path shapes
«По пути» кладёт буквы на фигуру: «Круг» (Диаметр), «Овал» и «Прямоугольник» (Ширина и Высота, у прямоугольника ещё «Скругление углов»), «Прямая» (Длина), «Дуга» (Ширина и Прогиб). «Поворот пути» вращает фигуру. Пунктир на холсте - путь выбранного текста.|Along a path places the letters on a shape: Circle (Diameter), Oval and Rectangle (Width and Height, plus Corner rounding for the rectangle), Straight line (Length), Arc (Width and Sag). Path rotation turns the shape. The dashed line on the canvas is the path of the selected text.
Свой путь и «Кисть пути»|Custom path and the Path brush
Выберите «Свой путь» и включите «Кисть пути», затем проведите пальцем или стилусом по холсту: текст ляжет на нарисованную линию. Пока кисть включена, касания холста только рисуют путь: слой не двигается и другой слой не выбирается. Конец рядом с началом замыкает путь, «Замкнутый» переключает это вручную.|Choose Custom path and turn on Path brush, then draw on the canvas with a finger or stylus: the text follows the drawn line. While the brush is on, canvas touches only draw the path: the layer does not move and no other layer gets selected. Ending near the start closes the path; Closed toggles it manually.
Текст на пути выбирается касанием по буквам (или рядом с ними): пустое место внутри большого пути пропускает касание к слоям под ним.|Text on a path is selected by tapping its letters (or near them): empty space inside a large path passes the tap to the layers below.
Положение, скорость и привязка|Position, speed and anchor
«Положение на пути» сдвигает текст вдоль пути в процентах, «Скорость по пути» ведёт его сам при воспроизведении (%/с). «Привязка» - «Начало», «Центр» или «Конец» строки. «По буквам» ставит на путь каждую букву, «Блоком» - строку целиком; «По касательной» поворачивает буквы вдоль линии, «Обратное направление» пускает текст в другую сторону.|Position on path shifts the text along the path in percent; Speed along path moves it by itself during playback (%/s). Anchor is the Start, Center or End of the line. Per letter places each letter on the path, As a block places the whole line; Along tangent turns the letters along the line, Reverse direction runs the text the other way.
Ключи параметров текста|Text parameter keys
Под «Изгиб дуги», «Положение на пути» и параметрами эффекта «Тряска» есть «◆ Добавить ключ»: ключ на текущем кадре со значением параметра; «◇ Удалить ключ» убирает его. Подпись «Правка поставит ключ на этом кадре» значит, что у параметра уже есть ключи и любая правка сразу станет ключом. Между ключами значение меняется плавно, как у трансформации.|Under Arc bend, Position on path and the Shake effect parameters there is ◆ Add key: a key on the current frame with the parameter value; ◇ Delete key removes it. The hint “An edit will set a key on this frame” means the parameter already has keys and any edit becomes a key at once. Between keys the value changes smoothly, like a transform.
«Эффекты текста» собраны в группы: «Появление» («Печать (по буквам)», «Рандомизатор символов»), «Числа и время» («Счётчик / таймкод»), «Движение» («Тряска»), «Форма и путь» («Текст по пути и контуру»), «Начертание» («Толщина шрифта»). Касание карточки включает эффект, его параметры - под карточкой. Эффекты складываются: например, печать по буквам на пути.|Text effects are grouped: Appear (Typewriter (by letter), Character randomizer), Numbers and time (Counter / timecode), Motion (Shake), Shape and path (Text on a path and contour), Font weight (Font weight). Tapping a card turns the effect on; its parameters are under the card. Effects combine: for example, a typewriter on a path.
Во вкладке «Текст» раскройте «Библиотека шрифтов» и нажмите «Импорт шрифта (TTF, OTF)». Шрифт хранится в приложении: он сразу доступен всем текстам и другим проектам. В файл .tsproj шрифты текста кладутся вместе с проектом, на другом устройстве они появятся после открытия файла.|On the Text tab expand Font library and tap Import font (TTF, OTF). The font is stored in the app: it is available at once to all texts and other projects. A .tsproj file carries the text fonts with the project; on another device they appear after the file is opened.
Длинный текст на большом пути - тяжёлая картинка: на слабом устройстве лучше уменьшить размер шрифта или фигуру пути.|Long text on a large path makes a heavy image: on a weak device reduce the font size or the path shape.
Warp, Mesh и эффекты слоя («Свойства» → «Эффекты») работают и с текстом: они гнут уже готовую картинку надписи.|Warp, Mesh and layer effects (Properties → Effects) also work on text: they bend the finished image of the text.
Эффекты: путь, отголоски и группы|Effects: path, echo and groups
«Движение по пути», «Отголоски кадров» и ключи эффектов|Move Along Path, Frame Echo and effect keys
Где эффекты|Where the effects are
Выберите слой, откройте «Свойства» → «Эффекты» и добавьте эффект из группы «Путь и время»: «Движение по пути», «Отголоски кадров», «Квантование времени». Эффекты работают у картинок, рисунков и покадровых слоёв, текста, слоёв PSD, групп и экземпляров символов.|Select a layer, open Properties → Effects and add an effect from the Path and time group: Move Along Path, Frame Echo, Time Quantization. The effects work on images, drawings and frame-by-frame layers, text, PSD layers, groups and symbol instances.
«Фигура» - «Круг», «Овал», «Прямоугольник», «Прямая», «Дуга» или «Свой путь». Слой едет по фигуре от своего места, «Положение, %» и «Скорость, %/с» анимируются ключами. Пунктир на холсте показывает траекторию; в Play он виден, пока включена настройка «Траектории эффектов при воспроизведении».|Shape is Circle, Oval, Rectangle, Straight line, Arc or Custom path. The layer moves along the shape from where it is; Position, % and Speed, %/s are animated with keys. The dashed line on the canvas shows the path; during Play it stays visible while the setting “Effect paths during playback” is on.
Свой путь эффекта|The effect's custom path
Нажмите «Нарисовать путь» и проведите пальцем по холсту: появится новый слой пути, слой поедет по нему. Пока идёт рисование, холст не двигает и не растягивает слой и не выбирает другие слои; случайный тап не отменяет рисование. «Отменить рисование» выключает его, «Отцепить от пути» снимает прикрепление.|Tap Draw path and draw on the canvas with a finger: a new path layer appears and the layer moves along it. While drawing, the canvas does not move or stretch the layer and does not select other layers; an accidental tap does not cancel drawing. Cancel drawing turns it off, Detach from path removes the attachment.
Полупрозрачный след прошлых кадров: «Повторов», «Шаг, кадров», «Непрозрачность», «Затухание» и «Тонировка». У покадрового слоя копия показывает рисунок своего кадра. У группы и слоя PSD копируется всё содержимое (до 96 слоёв в группе): кости, сетки и привязки внутри тоже повторяют позу прошлого кадра.|A semi-transparent trail of past frames: Repeats, Step, frames, Opacity, Damping and Tint. For a frame-by-frame layer each copy shows the drawing of its frame. For a group or PSD layer the whole content is copied (up to 96 layers in a group): bones, meshes and links inside also repeat the pose of the past frame.
Ключи эффектов|Effect keys
Поставьте плейхед на кадр, нажмите «◆ Add Key» на таймлайне и меняйте параметры эффекта - значения запишутся в этот ключ. С настройкой «Автодобавление ключей» ключ ставится сам при правке. Ключи эффекта видны на таймлайне звёздочкой над ключом слоя.|Put the playhead on a frame, tap ◆ Add Key on the timeline and change the effect parameters: the values are written into that key. With the Auto-Add Keys setting a key is set automatically when you edit. Effect keys appear on the timeline as a star above the layer key.
Особенности типов слоёв|Layer type specifics
Группа: эффект двигает всю группу, отголоски копируют её поддерево. Слой PSD: смещения в координатах PSD, вписанного в холст. Символ: эффект на экземпляре, форма внутри меняется своей анимацией. Текст: «Движение по пути» везёт весь блок, буквы по пути раскладывает «Текст по пути и контуру». Скрытый слой и слой-маска отголосков не дают.|Group: the effect moves the whole group, echoes copy its subtree. PSD layer: offsets are in the coordinates of the PSD fitted to the canvas. Symbol: the effect is on the instance, the form inside changes with its own animation. Text: Move Along Path carries the whole block; Text on a path and contour lays out the letters on the path. Hidden layers and mask layers produce no echoes.
Несколько эффектов складываются по порядку карточек: например, «Движение по пути», затем «Отголоски кадров» - след идёт по траектории.|Several effects combine in card order: for example, Move Along Path and then Frame Echo makes the trail follow the path.
На слабом устройстве держите «Повторов» 3-4 у больших групп: каждая копия - ещё один проход отрисовки.|On a weak device keep Repeats at 3-4 for large groups: each copy is one more drawing pass.
блок «Раскладка текста»|Text layout block
вкладка «Текст», правая панель|Text tab, right panel
в блоке «Библиотека шрифтов»|in the Font library block
карточка «Движение по пути»|Move Along Path card
под параметром во вкладке «Текст»|under the parameter on the Text tab
под фигурами пути|under the path shapes
фигуры пути, блок «Раскладка текста»|path shapes, Text layout block
фигуры пути|path shapes
вкладка «Текст»|Text tab
Нельзя: слой «Путь» лежит внутри этой группы|Not possible: the Path layer is inside this group
Скорость клипа: медленнее|Clip speed: slower
Скорость клипа: быстрее|Clip speed: faster
Скорость {}: ключи и рисунки слоя пересчитаны, плашка {} → {} кадров, длина проекта снова {} кадров|Speed {}: the layer's keys and drawings were retimed, clip {} → {} frames, the project length is back to {} frames
Фигура пути - одна на всех кадрах: ключи этого параметра сняты (Undo вернёт)|The path shape is now the same on all frames: keys of this parameter were removed (Undo restores them)
Вкладка «Свойства»: положение, масштаб, поворот, цвет, «Обрезка», «Клип» (скорость) и «Эффекты»: цвет, размытие, свечение, контур и линия, повтор, путь и время, Turbulent. Прозрачность «Непр.» и режим наложения (Multiply, Screen…) - под списком слоёв у выбранного слоя.|The "Properties" tab: position, scale, rotation, color, "Crop", "Clip" (speed) and "Effects": color, blur, glow, contour and line, repeat, path and time, Turbulent. Opacity "Opac." and the blend mode (Multiply, Screen…) are under the layer list for the selected layer.
Размер фигуры и опорная точка|Shape size and pivot point
«Ширина, px» и «Высота, px» меняют размер фигуры, «Поворот фигуры, °» вращает её, «Скругление углов» скругляет углы. Опорная точка слоя не сдвигается: путь меняется вокруг неё. «Фигура» и «По касательной» одни на всех кадрах: новая фигура сразу заменяет старую на холсте, в Play и экспорте. Размер и поворот тоже общие, пока выключено «Автодобавление ключей».|"Width, px" and "Height, px" change the shape size, "Shape rotation, °" rotates it, "Corner rounding" rounds the corners. The layer's pivot point does not move: the path changes around it. "Shape" and "Along tangent" are the same on all frames: a new shape instantly replaces the old one on the canvas, in Play and in export. Size and rotation are shared too while "Auto-Add Keys" is off.
«По касательной» только поворачивает слой вдоль линии и не сдвигает его с пути.|"Along tangent" only rotates the layer along the line and does not move it off the path.
«Кадров в секунду» - сколько раз в секунду обновляется движение слоя, «Сдвиг фазы» сдвигает шаги, «Вложенные слои» включает ступеньки и у содержимого группы. Шагами идут трансформация, ключи эффектов, вершины и пины сетки и Turbulent. Пока сетку правят в режиме «Сетка», она видна на текущем кадре - там, куда встанет ключ.|"Frames per second" sets how many times per second the layer motion updates, "Phase shift" shifts the steps, "Nested layers" steps the group contents too. Transform, effect keys, mesh vertices and pins, and Turbulent all move in steps. While the mesh is being edited in "Mesh" mode, it is shown on the current frame, where the key will go.
Контур, повтор и несколько эффектов|Contour, repeat and several effects
Группы «Контур и линия» («Прогресс рисования», «Контурный градиент», «Сужение обводки», «Свечение краёв») и «Повтор» рисуются после костей и сетки: эффект берёт уже согнутую картинку слоя. Эффекты складываются по порядку карточек; неподвижный слой со статичными эффектами считается один раз и не пересчитывается в Play.|The "Contour and line" group ("Drawing Progress", "Contour Gradient", "Stroke Taper", "Edge Glow") and "Repeat" are drawn after bones and mesh: the effect takes the already bent layer image. Effects stack in card order; a still layer with static effects is computed once and is not recalculated in Play.
Жёлтый маркер на холсте перетаскивается; «Пивот в центр» во вкладке «Свойства» ставит точку в центр рамки. Пивот сохраняется в проекте и учитывается в экспорте. Эффекты, смена фигуры и размера пути и скорость клипа опорную точку не двигают: она остаётся привязанной к объекту.|Drag the yellow marker on the canvas; "Pivot to center" in the "Properties" tab puts the point in the center of the frame. The pivot is saved in the project and used in export. Effects, changing the path shape or size, and clip speed do not move the pivot point: it stays bound to the object.
Скорость клипа|Clip speed
Вкладка «Клип» на панели «Свойства»: ползунок «Скорость» от 0.10x до 3.0x, кнопки − / + и быстрые значения. У анимированного слоя пересчитывается время всех ключей, и ключей эффектов тоже: «Движение по пути» остаётся на своём месте пути. Значение 1x возвращает ключи точно на исходные кадры, «Отменить» - тоже.|The "Clip" tab in "Properties": the "Speed" slider from 0.10x to 3.0x, the − / + buttons and quick values. For an animated layer the timing of all keys is recalculated, effect keys included: "Move Along Path" stays at its place on the path. The 1x value returns the keys exactly to their original frames, and so does "Undo".
Свои цвета|Custom colors
Внутри|Inside
Снаружи|Outside
Оба|Both
Волной|As a wave
По очереди|One by one
Сторона|Side
Течение|Color flow
Свои цвета: {} из {} - коснитесь кружка, чтобы сменить цвет|Custom colors: {} of {} - tap a circle to change the color
+ Цвет|+ Color
Убрать цвет|Remove color
Перелив цвета вдоль края рисунка: внутри, снаружи или с обеих сторон; «Свои цвета» - до 5 цветов волной или по очереди|Color flows along the drawing's edge: inside, outside or on both sides; “Custom colors” - up to 5 colors as a wave or one by one
Слой контура|Contour layer
Контур: {}|Contour: {}
Других слоёв нет: добавьте слой линий|No other layers: add a line layer
Без слоя контура|No contour layer
Слой контура: «{}» - заливка ложится на активный слой, контур не меняется|Contour layer: “{}” - the fill goes onto the active layer, the contour stays unchanged
Слоя контура больше нет: выберите его снова|The contour layer is gone: choose it again
Слой контура ещё загружается: коснитесь ещё раз|The contour layer is still loading: tap again
На этом кадре у слоя контура нет рисунка|The contour layer has no drawing on this frame
Слой контура не на холсте: заливка недоступна|The contour layer is not on the canvas: fill is unavailable
Касание вне слоя контура: коснитесь внутри его рисунка|Tap outside the contour layer: tap inside its drawing
Заливка дошла до краёв кадра: контур на слое контура не замкнут - увеличьте «Зазор»; «Отменить» вернёт как было|The fill reached the frame edges: the outline on the contour layer is not closed - increase “Gap”; “Undo” restores it
«Заливка» закрашивает замкнутую область цветом кисти одним касанием. «Все слои» берёт контур и с видимых слоёв того же места, «Слой контура» - только с выбранного слоя линий: цвет ложится на активный слой, линии не меняются. Зазор закрывает щели. «Лассо-заливка» заливает фигуру, которую вы обводите пальцем.|“Fill” paints a closed area with the brush color in one tap. “All layers” also takes the outline from visible layers in the same place, “Contour layer” takes it only from the chosen line layer: the color goes onto the active layer and the lines stay unchanged. The gap closes gaps. “Lasso fill” fills the shape you trace with your finger.
Контурный градиент: сторона и свои цвета|Contour Gradient: side and custom colors
«Сторона» выбирает, где идёт перелив: «Внутри», «Снаружи» (полоса вокруг рисунка) или «Оба». «Палитра» - «Свои цвета»: до 5 цветов, кружок меняет цвет, «+ Цвет» добавляет. «Волной» - все цвета бегут вдоль контура, «По очереди» - весь контур сменяет цвета. «Скорость, об/с» двигает их в Play и экспорте.|“Side” chooses where the color flows: “Inside”, “Outside” (a band around the drawing) or “Both”. “Palette” - “Custom colors”: up to 5 colors, a circle changes its color, “+ Color” adds one. “As a wave” - all colors run along the contour, “One by one” - the whole contour changes colors in turn. “Speed, rev/s” moves them in Play and export.
Цвет заливки|Fill color
Видимость эффекта|Effect visibility
Эффект выключен: параметры и ключи сохранены - значок глаза включит его снова|The effect is off: its settings and keys are kept - the eye icon turns it back on
Поставьте на паузу, чтобы изменить эффект: во время воспроизведения эффекты не меняются|Pause to change the effect: effects can't be changed during playback
Идёт воспроизведение: чтобы менять эффекты, поставьте на паузу|Playing: pause to change effects
Эффект «{}» включён|Effect “{}” is on
Эффект «{}» выключен: параметры и ключи сохранены|Effect “{}” is off: its settings and keys are kept
Глазик эффекта|Effect eye
«Видимость эффекта» - глазик в шапке карточки: выключенный эффект не применяется к слою, группе или символу на холсте, в Play и экспорте, а его параметры и ключи остаются; повторное касание включает его снова, отмена возвращает как было. Во время Play эффекты не меняются: поставьте на паузу.|“Effect visibility” is the eye in the card header: a disabled effect is not applied to the layer, group or symbol on the canvas, in Play or in export, while its settings and keys stay; tap again to turn it back on, and Undo restores the previous state. Effects can't be changed during Play: pause first.
«Заливка» закрашивает замкнутую область цветом кисти одним касанием. «Все слои» берёт контур и с видимых слоёв того же места, «Слой контура» - только с выбранного слоя линий: цвет ложится на активный слой, линии не меняются. Зазор закрывает щели. «Лассо-заливка» заливает фигуру, которую вы обводите пальцем. «Цвет заливки» - кружок в начале строки - меняет цвет сразу.|“Fill” paints a closed area with the brush color in one tap. “All layers” also takes the outline from visible layers in the same place, “Contour layer” takes it only from the chosen line layer: the color goes onto the active layer and the lines stay unchanged. The gap closes gaps. “Lasso fill” fills the shape you trace with your finger. “Fill color” - the circle at the start of the row - changes the color right away.
шапка карточки эффекта|effect card header
шапка карточки эффекта, вкладка «Эффекты»|effect card header, “Effects” tab
Циклы|Cycles
Асимметричная волна|Asymmetric wave
Пульс|Pulse
Шаги|Steps
Положение X|Position X
Положение Y|Position Y
Поворот|Rotation
Прозрачность|Opacity
Все свойства|All properties
Раздельные ключи: правка ставит ключ только изменённому свойству|Separate keys: an edit keys only the changed property
Общие ключи: ключ задаёт все свойства слоя|Shared keys: a key sets all layer properties
У ключа должно остаться хотя бы одно свойство: чтобы убрать ключ целиком, удалите его|A key must keep at least one property: to remove the whole key, delete it
Связанные усики|Linked handles
Сгладить|Smooth
Ровно|Flat
Баланс|Balance
Симметрично|Symmetric
Обратный ход|Reverse
Отразить форму|Mirror shape
Сбросить настройки цикла|Reset cycle settings
Баланс 50 % - симметричная волна; меньше - быстрый подъём и медленный спад, больше - наоборот. Сдвиг фазы - с какого места цикла начинается движение.|Balance 50 % is a symmetric wave; lower means a fast rise and a slow fall, higher means the opposite. Phase shift sets where in the cycle the motion starts.
Со сдвигом фазы или обратным ходом движение начинается не со значения ключа: на ключе будет скачок.|With a phase shift or reverse the motion does not start at the key value: there will be a jump at the key.
Цикл заканчивается не на значении следующего ключа: на нём значение перескочит.|The cycle does not end at the next key's value: the value will jump there.
Свойства ключа|Key properties
Раздельные ключи|Separate keys
Сбросить кривые свойств|Reset property curves
Правка ставит ключ только изменённому свойству; «f(x)» - у свойства своя кривая (выберите его в окне «График…»)|An edit keys only the changed property; “f(x)” means the property has its own curve (choose it in the “Graph…” window)
Тап по свойству добавляет его в ключ или убирает; «Раздельные ключи» - правка ставит ключ только изменённому свойству|Tap a property to add it to the key or remove it; “Separate keys” makes an edit key only the changed property
Связанные усики и форма узла|Linked handles and node shape
Вкладка «Безье», под полями X и Y. Когда включены «Связанные усики», второй усик гладкого узла поворачивается вслед за первым, как в Alight Motion: S-кривая без излома. «Сгладить» ставит усики узла на одну прямую, «Острый угол» убирает их - в узле резкий излом, «Ровно» кладёт их горизонтально - значение на миг замирает (пик волны).|“Bezier” tab, under the X and Y fields. With “Linked handles” on, the second handle of a smooth node turns along with the first, as in Alight Motion: an S-curve without a kink. “Smooth” puts the node's handles on one straight line, “Corner” removes them - a sharp kink at the node, “Flat” lays them horizontally - the value pauses for a moment (a wave peak).
«Сгладить» есть у внутренних узлов; у крайних узлов тянутся только усики.|“Smooth” is available for inner nodes; the end nodes only move their handles.
Настройка цикла|Cycle settings
Под режимом цикла - тонкая настройка. «Сдвиг фазы» начинает цикл с другого места волны - одинаковые движения разных слоёв не совпадают. «Баланс» 50 % - симметричная волна; меньше - быстрый подъём и медленный спад, больше - наоборот. «Обратный ход» проигрывает цикл назад, «Отразить форму» переворачивает волну. «Сбросить настройки цикла» вернёт как было.|Under the loop mode are fine settings. “Phase shift” starts the cycle from another point of the wave - identical motions on different layers stop matching. “Balance” 50 % is a symmetric wave; less - a fast rise and slow fall, more - the opposite. “Reverse” plays the cycle backwards, “Mirror shape” flips the wave. “Reset cycle settings” restores the default.
Если движение начнётся или закончится не на значении ключа, окно предупредит о скачке.|If the motion starts or ends off the key value, the window warns about the jump.
Кривая каждого свойства|A curve for each property
У ключа трансформации вверху окна - чипы «Все свойства», «Положение X», «Положение Y», «Поворот», «Масштаб», «Прозрачность». Выберите свойство: кривая меняется только у него - X плавно, Y с отскоком, как отдельные графики в Alight Motion. Отметка f(x) - у свойства своя кривая. «Все свойства» правят общую кривую ключа.|For a transform key, chips at the top of the window: “All properties”, “Position X”, “Position Y”, “Rotation”, “Scale”, “Opacity”. Pick a property: only its curve changes - X smooth, Y with a bounce, like separate graphs in Alight Motion. The f(x) mark means the property has its own curve. “All properties” edits the key's shared curve.
окно графика, над строкой перелёта|graph window, above the overshoot line
В «Свойства ключа» (вкладка «Свойства») «Раздельные ключи» ставят ключ только изменённому свойству; «Сбросить кривые свойств» вернёт общую кривую.|In “Key properties” (“Properties” tab), “Separate keys” keys only the changed property; “Reset property curves” brings back the shared curve.
Деформация|Deform
Сжатие|Pinch
Расширение|Expand
Толкание|Push
Вихрь|Twirl
Нажим пера|Pen pressure
Деформация: проведите по рисунку - Сжатие, Расширение, Толкание или Вихрь; отпускание - один шаг Undo|Deform: stroke over the drawing - Pinch, Expand, Push or Twirl; lifting the pen is one Undo step
Рамка выделения|Selection frame
Рамка по выделенному: внутри - перенос, углы и стороны - размер, кружок над рамкой - поворот; «Применить» или «Отмена». Касание вдали - новое выделение|Frame around the selection: inside moves, corners and sides resize, the circle above the frame rotates; “Apply” or “Cancel”. Touching far away starts a new selection
Выделение пустое: обведите область чуть крупнее или приблизьте холст|The selection is empty: outline a slightly larger area or zoom in on the canvas
Круг курсора по нажиму|Cursor circle follows pressure
Слабее нажим - меньше круг, сильнее - больше (от 30 % до полного размера кисти). Выключите, чтобы круг был всегда одного размера|Lighter pressure - smaller circle, harder - bigger (from 30 % to the full brush size). Turn off to keep the circle the same size
{} · плашка слоя: кадры {}–{}|{} · layer clip: frames {}–{}
Защита плашек от случайного касания|Protect clips from accidental touches
Край и перенос плашки слоя - только после короткого удержания пальца на месте (отклик вибрацией); быстрый свайп листает таймлайн и длину не меняет. Выкл. - край тянется сразу горизонтальным сдвигом. Вертикальная прокрутка длину не меняет в обоих случаях|Clip edges and clip moving respond only after a short hold of the finger in place (with a vibration); a quick swipe scrolls the timeline and does not change the length. Off - an edge follows a horizontal drag right away. Vertical scrolling never changes the length
Откройте «Действия» (или ⊕ над списком слоёв) и выберите «Камера (Pan & Zoom)». В проекте одна камера: это отдельный слой, он не рисуется - в кадр попадает то, что видит камера.|Open “Actions” (or ⊕ above the layer list) and choose “Camera (Pan & Zoom)”. A project has one camera: it is a separate layer that draws nothing - the frame shows what the camera sees.
Кадр и его границы|The frame and its bounds
Границы кадра|Frame bounds
Положение камеры|Camera position
Выберите слой камеры в списке и во вкладке «Свойства» измените X и Y. Камера едет вправо - сцена в кадре едет влево; вверх - сцена уходит вниз. Так и должно быть: сцена стоит, двигается взгляд.|Select the camera layer in the list and change X and Y on the “Properties” tab. When the camera moves right, the scene in the frame moves left; when it moves up, the scene moves down. That is expected: the scene stays still, the view moves.
Приближение и поворот|Zoom and rotation
Scale X - приближение камеры: 100% - весь кадр, 200% - вдвое ближе, 50% - вдвое дальше. Rotation наклоняет камеру: сцена в кадре поворачивается в обратную сторону вокруг центра кадра.|Scale X is the camera zoom: 100% is the whole frame, 200% is twice as close, 50% is twice as far. Rotation tilts the camera: the scene in the frame turns the opposite way around the frame center.
Ключи движения|Motion keys
Поставьте плейхед на начало и нажмите «◆ Add Key». Перейдите на другой кадр, измените X, Y, Scale X или Rotation - появится второй ключ, и камера плавно проедет между ними. Ромбы ключей камеры можно двигать на её строке таймлайна.|Put the playhead at the start and tap “◆ Add Key”. Go to another frame and change X, Y, Scale X or Rotation - a second key appears and the camera glides between them. Camera key diamonds can be moved on its timeline row.
Плавность движения|Smooth motion
Выберите ромб ключа и нажмите «Кривые (Easing)»: «Плавное начало», «Плавный конец» или своя кривая. Камера разгоняется и тормозит мягко, без рывков.|Select a key diamond and tap “Curves (Easing)”: “Ease in”, “Ease out” or a custom curve. The camera speeds up and slows down softly, without jerks.
Параллакс|Parallax
У других слоёв во вкладке «Свойства» есть «Глубина (параллакс)»: 0 - слой движется вместе с камерой полностью, чем больше - тем дальше слой и тем меньше он сдвигается и приближается. Так фон отстаёт от персонажа.|Other layers have “Depth (parallax)” on the “Properties” tab: at 0 the layer follows the camera fully; the higher the value, the farther the layer and the less it shifts and zooms. This way the background lags behind the character.
Под музыку и проверка|To the music and checking
Поставьте флажки «Маркер кадра» на долях музыки и ставьте ключи камеры на флажках. Нажмите «Играть»: кадр в рамке - ровно то, что будет в экспорте.|Place “Frame marker” flags on the music beats and put camera keys on the flags. Tap “Play”: the outlined frame is exactly what the export will contain.
Камера не меняет размер кадра: размер экспорта задаётся размером проекта.|The camera does not change the frame size: the export size is set by the project size.
Флажки, ножницы и плашки|Flags, scissors and clips
Разметка под музыку и правка нескольких слоёв сразу|Marking up to music and editing several layers at once
Поставьте флажки|Place flags
Нажмите «Маркер кадра» - на плейхеде появится оранжевый флажок; ещё раз - флажок убран. «Предыдущий маркер» и «Следующий маркер» переводят плейхед к соседнему флажку.|Tap “Frame marker” - an orange flag appears at the playhead; tap again to remove it. “Previous marker” and “Next marker” move the playhead to the neighboring flag.
Подпишите и перенесите флажок|Label and move a flag
Тап по флажку на линейке переводит к нему плейхед, второй тап открывает меню: подпись (например, припев или поза 2), «Перейти», «На плейхед», «Удалить флажок». Удерживайте флажок и ведите по линейке, чтобы перенести его. Все правки флажков отменяются кнопкой Undo и сохраняются в проекте.|Tapping a flag on the ruler moves the playhead to it; a second tap opens a menu: a label (for example, chorus or pose 2), “Go to”, “To playhead”, “Delete flag”. Hold a flag and slide along the ruler to move it. All flag edits can be undone with Undo and are saved in the project.
Долгое нажатие на кнопку флажка открывает список всех флажков проекта.|A long press on the flag button opens the list of all flags in the project.
Ножницы по выделению|Scissors on the selection
Выделите несколько слоёв (долгое нажатие на строку таймлайна) и нажмите «Разрезать клип»: разрежутся все плашки, внутри которых стоит плейхед, одним шагом Undo. Слои, где плейхед вне плашки, не меняются. Если выделены рисунки покадрового слоя, режутся их экспозиции.|Select several layers (long press a timeline row) and tap “Split clip”: every clip the playhead is inside is split, as one Undo step. Layers where the playhead is outside the clip stay unchanged. If drawings of a frame-by-frame layer are selected, their exposures are split.
Края всех выделенных плашек|Edges of all selected clips
При нескольких выделенных слоях потяните край любой из их плашек: тот же край сдвинется у всех выделенных сразу. Ни одна плашка не станет короче кадра и не выйдет за проект - упёрлась одна, стоят все.|With several layers selected, drag the edge of any of their clips: the same edge moves on all selected clips at once. No clip gets shorter than one frame or goes past the project - when one hits a limit, all stop.
Свёртка групп и имена|Collapsing groups and names
Тап по строке группы сворачивает её и в списке слоёв, и на таймлайне - на анимацию и видимость это не влияет. Двойной тап по имени слоя или группы на таймлайне открывает «Имя слоя».|Tapping a group row collapses it both in the layer list and on the timeline - animation and visibility are not affected. A double tap on a layer or group name on the timeline opens “Layer name”.
Флажки удобно ставить на доли музыки: края плашек и ключи прилипают к ним при включённом «Магнит».|Flags are handy on music beats: clip edges and keys snap to them while “Magnet” is on.
Флажок {}|Flag {}
Флажок убран|Flag removed
Плейхед вне плашек выбранных слоёв: поставьте его внутри плашки|The playhead is outside the clips of the selected layers: place it inside a clip
Плейхед вне выделенных рисунков: поставьте его внутри экспозиции рисунка|The playhead is outside the selected drawings: place it inside a drawing's exposure
Разрезано рисунков: {} (кадр {})|Drawings split: {} (frame {})
Флажок|Flag
Подпись флажка|Flag label
На плейхед|To playhead
Удалить флажок|Delete flag
Флажки|Flags
Флажков нет: поставьте флажок кнопкой с флажком на плейхеде|No flags yet: place one at the playhead with the flag button
На фото несколько QR-кодов: {}. Коснитесь нужного кода или обведите его рамкой и нажмите «Распознать»|The photo has several QR codes: {}. Tap the code you need or draw a frame around it and press “Recognize”
Код {} · кисть|Code {} · brush
Код {} · другой QR|Code {} · other QR
Код {} · не прочитан|Code {} · not read
В рамке несколько QR-кодов: оставьте в ней один код кисти|The frame contains several QR codes: leave only one brush code in it
Ни один из найденных кодов не похож на код кисти VibeToon|None of the codes found looks like a VibeToon brush code
Умная длина (по видимому окну)|Smart length (visible window)
На весь таймлайн|Whole timeline
Зациклить можно рисунки покадрового слоя|Only drawings of a frame-by-frame layer can be cycled
Нет места для повторов: достигнута наибольшая длительность проекта|No room for repeats: the maximum project length has been reached
Цикл: повторов {}, рисунки связаны с исходными|Cycle: {} repeats, drawings are linked to the originals
Новые слои: умная длина - оба края плашки видны на таймлайне|New layers: smart length - both clip edges are visible on the timeline
Новые слои: на весь таймлайн|New layers: whole timeline
Затемнение за камерой|Dim outside camera
Зациклить|Make cycle
Новый слой: умная длина (по окну)|New layer: smart length (window)
Новый слой: на весь таймлайн|New layer: whole timeline
Повторить 1 раз|Repeat once
Повторить 2 раза|Repeat 2 times
Повторить 3 раза|Repeat 3 times
Рамка и затемнение видны, когда в сцене есть слой «Камера»|The frame and dimming appear when the scene has a “Camera” layer
Кадр - то, что попадёт в экспорт. С камерой он обведён чёткой рамкой, а всё за ним ровно затемнено серым - рисунок виден, но приглушён. Без камеры холст чистый. «Границы кадра» и «Затемнение за камерой» в «Действиях» включают рамку и затемнение; глаз слоя камеры скрывает оба. Зум и поворот холста меняют только вид в редакторе; «Сбросить вид холста» вернёт исходный.|The frame is what goes into the export. With a camera it has a crisp outline and everything outside is evenly dimmed with gray - the artwork stays visible but muted. Without a camera the canvas is clean. “Frame bounds” and “Dim outside camera” in “Actions” turn the outline and the dimming on and off; the camera layer's eye hides both. Zooming and rotating the canvas only change your view in the editor; “Reset canvas view” restores the original.
Приближение камеры остаётся резким: кадр рисуется в полном размере проекта, без промежуточной уменьшенной картинки.|Camera zoom stays sharp: the frame is rendered at the full project size, without an intermediate downscaled image.
Зациклить рисунки|Cycle drawings
Выделите рисунки цикла (шаг ходьбы, мерцание) или поставьте плейхед на один рисунок и нажмите «Зациклить» → «Повторить 2 раза». Повторы встанут сразу за исходными, следующие рисунки сдвинутся. Повторы связаны с исходными: дорисуйте любой из них - изменятся все, и места на диске повторы не занимают.|Select the drawings of a cycle (a walk step, a flicker) or put the playhead on one drawing and tap “Make cycle” → “Repeat 2 times”. The repeats go right after the originals and the following drawings shift. The repeats are linked to the originals: draw on any of them and all of them change, and the repeats take no disk space.
строка рисунков, после «Вставить рисунки»|drawings row, after “Paste drawings”
Чтобы повтор стал отдельным рисунком, сделайте на нём «Дубль кадра» и удалите повтор.|To turn a repeat into a separate drawing, use “Duplicate frame” on it and delete the repeat.
Длительность кадров|Frame durations
Следующие кадры сдвигаются, рисунки и остальные длины сохраняются|Following frames shift; drawings and other lengths are kept
Всем кадрам:|All frames:
У слоя нет своих рисунков|The layer has no drawings of its own
Кадр {} · с {}|Frame {} · from {}
Длина всех кадров: {}|All frames length: {}
Длительность каждого кадра|Length of each frame
Нажмите «Длительность кадров» в строке рисунков: откроется список рисунков слоя, у каждого свои «−» и «+». Следующие рисунки сдвигаются, их длины и содержимое не меняются; кнопки «Всем кадрам» задают одну длину всем. Красную ручку на краю рисунка под плейхедом можно тянуть пальцем - край плашки слоя едет следом.|Tap “Frame durations” in the drawings row: a list of the layer's drawings opens, each with its own “−” and “+”. The following drawings shift, their lengths and content stay the same; the “All frames” buttons set one length for all of them. You can drag the red handle on the edge of the drawing under the playhead with your finger - the layer clip edge follows.
Каждое изменение отменяется одним «Отменить», длины сохраняются в .tsproj.|Each change is undone with a single “Undo”; the lengths are saved in .tsproj.
Контроллеров уже максимум|Maximum number of controllers reached
Контроллер удалён|Controller deleted
Два ключа формы попадут в один узел: удалите лишний ключ или выберите другое число делений|Two shape keys would land on the same node: delete the extra key or choose a different number of divisions
У слоя нет сетки: создайте её в режиме Mesh («Авто-сетка»)|The layer has no mesh: create one in Mesh mode (“Auto mesh”)
Слой сменён: формы прежней сетки сброшены (Undo вернёт)|Layer changed: shapes of the previous mesh were reset (Undo restores them)
Сетка слоя - на другом рисунке: перейдите к нему|The layer mesh is on another drawing: go to it
Поставьте точку на узел контроллера|Place the point on a controller node
Сетка изменилась: старые формы сброшены, ключ формы добавлен|The mesh changed: old shapes were reset, shape key added
Форма узла обновлена|Node shape updated
Ключ формы добавлен|Shape key added
На этом узле нет ключа формы|This node has no shape key
Ключ формы удалён|Shape key deleted
Нет контроллеров: ≡ → «Новый контроллер»|No controllers: ≡ → “New controller”
Выберите контроллер|Choose a controller
Выберите слой с сеткой: ≡ → «Слой с сеткой»|Choose a mesh layer: ≡ → “Mesh layer”
Слой контроллера удалён: контроллер не действует. ≡ → «Слой с сеткой»|The controller layer was deleted: the controller is inactive. ≡ → “Mesh layer”
Сетка слоя изменилась: формы не подходят и не действуют. ADD KEY запишет новые|The layer mesh changed: the shapes don't fit and are inactive. ADD KEY records new ones
Точку - на узел, правьте сетку инструментами Mesh, затем ADD KEY|Put the point on a node, edit the mesh with the Mesh tools, then ADD KEY
2D-контроллер параметров (Бета)|2D Parameter Controller (Beta)
Экспериментально: панель с 2D-площадкой (как в Live2D) двигает сетку Mesh по ключам форм. Открывается в режиме Mesh кнопкой «2D-контроллер β». Выключено - всё как раньше, контроллеры проекта сохраняются|Experimental: a panel with a 2D pad (like in Live2D) moves the Mesh by shape keys. Open it in Mesh mode with the “2D controller β” button. When off, everything works as before and the project's controllers are kept
2D-контроллер β|2D controller β
Закрыть 2D-контроллер|Close the 2D controller
2D-контроллер|2D controller
Новый контроллер|New controller
Оси связаны: 2D-площадка|Axes linked: 2D pad
Оси развязаны: два ползунка|Axes unlinked: two sliders
Меню контроллера|Controller menu
Переименовать…|Rename…
Оси и деления…|Axes and divisions…
Слой с сеткой…|Mesh layer…
Удалить контроллер|Delete controller
между узлами|between nodes
◆ Кадр|◆ Frame
◇ Кадр|◇ Frame
Удалить контроллер?|Delete the controller?
Ключи форм и ключи таймлайна контроллера будут удалены. Отменить можно через Undo.|The controller's shape keys and timeline keys will be deleted. You can revert this with Undo.
2D-площадка контроллера|Controller 2D pad
Имя контроллера|Controller name
Оси и деления|Axes and divisions
Ось X (по горизонтали)|X axis (horizontal)
Ось Y (по вертикали)|Y axis (vertical)
Ключи форм остаются в узлах с тем же положением. Подписи узлов - например «закрыт», «полуоткрыт», «открыт».|Shape keys stay at nodes with the same position. Node labels are, for example, “closed”, “half open”, “open”.
Имя оси|Axis name
Деления|Divisions
одна ось|single axis
Узел|Node
Слой с сеткой|Mesh layer
В проекте нет слоёв с сеткой: выберите слой, включите режим Mesh и нажмите «Авто-сетка» (или «Кисть сетки», «Точки и линии»).|The project has no mesh layers: select a layer, turn on Mesh mode and tap “Auto mesh” (or “Mesh brush”, “Points and lines”).
Смена слоя сбрасывает формы: они записаны под вершины прежней сетки (Undo вернёт).|Changing the layer resets the shapes: they were recorded for the vertices of the previous mesh (Undo restores them).
Слои с сеткой…|Mesh layers…
Слои с сеткой|Mesh layers
Отметьте слои, которые меняет этот контроллер: один ключ узла записывает формы всех отмеченных слоёв.|Check the layers this controller changes: one node key records the shapes of all checked layers.
Слой удалён|Layer deleted
не действует|inactive
Снятие отметки удаляет формы этого слоя (Undo вернёт). Новый слой получает формы при следующем ADD KEY.|Unchecking removes this layer’s shapes (Undo restores them). A new layer gets shapes on the next ADD KEY.
Привязать выделенные|Bind selected
Слоёв на контроллере уже максимум|The controller already has the maximum number of layers
Слой отвязан: его формы удалены (Undo вернёт)|Layer unbound: its shapes were removed (Undo restores them)
Среди выделенных нет новых слоёв с сеткой|No new mesh layers among the selected ones
Привязано слоёв с сеткой: {}|Mesh layers bound: {}
Сетка изменилась у слоёв: {} - их старые формы сброшены, ключ записан|Mesh changed on layers: {} - their old shapes were reset, key recorded
Ключ узла обновлён: слоёв {}|Node key updated: {} layers
Ключ формы добавлен: слоёв {}|Shape key added: {} layers
Привяжите слои с сеткой: ≡ → «Слои с сеткой»|Bind mesh layers: ≡ → “Mesh layers”
Слои контроллера удалены: контроллер не действует. ≡ → «Слои с сеткой»|The controller’s layers were deleted: the controller is inactive. ≡ → “Mesh layers”
У привязанных слоёв нет сетки: создайте её в режиме Mesh («Авто-сетка»)|The bound layers have no mesh: create one in Mesh mode (“Auto mesh”)
Сетка изменилась у слоёв: {} - их старые формы не действуют. ADD KEY запишет новые|Mesh changed on layers: {} - their old shapes are inactive. ADD KEY records new ones
Слоёв с сеткой: {} из {}. Точку - на узел, правьте сетки инструментами Mesh, затем ADD KEY|Mesh layers: {} of {}. Put the point on a node, edit the meshes with Mesh tools, then ADD KEY
Правка сетки не записана: ADD KEY запишет её в этот узел (или Undo)|Mesh edit not recorded: ADD KEY will record it into this node (or Undo)
Есть незаписанная правка сетки или пинов: ADD KEY запишет её в узел точки|There is an unrecorded mesh or pin edit: ADD KEY records it into the point’s node
Ключ узла записан только для слоя «{}»|Node key recorded only for layer “{}”
Новый контроллер…|New controller…
Подпись узла…|Node label…
Подпись узла|Node label
ADD KEY только для слоя|ADD KEY only for layer
Править слой:|Edit layer:
Выделенные слои с сеткой привяжутся к контроллеру. Имена осей и узлов можно поменять позже.|Selected mesh layers will be bound to the controller. Axis and node names can be changed later.
Свой 2D (X × Y)|Custom 2D (X × Y)
Рот: Mouth Form × Mouth Open|Mouth: Mouth Form × Mouth Open
Гласные: MOUTH A I U E O|Vowels: MOUTH A I U E O
Глаз: Eyeball X × Eyeball Y|Eye: Eyeball X × Eyeball Y
Ползунок: одна ось 0..1|Slider: one axis 0..1
Рот|Mouth
Гласные|Vowels
Глаз|Eye
Ползунок|Slider
Свой 2D|Custom 2D
Ключ записан в новый узел между узлами: {}|Key recorded into a new node between nodes: {}
Ключ записан в ближайший узел: {}|Key recorded into the nearest node: {}
Слои с правкой привязаны к контроллеру: {}|Edited layers bound to the controller: {}
Правка у слоёв без привязки: {}. ADD KEY привяжет их и запишет форму|Edits on unbound layers: {}. ADD KEY binds them and records the shape
ADD KEY добавит узел|ADD KEY adds a node
Предыдущий ключ 2D-контроллера|Previous 2D controller key
Следующий ключ 2D-контроллера|Next 2D controller key
Свернуть контроллер|Collapse controller
Развернуть контроллер|Expand controller
Свернуть остальные|Collapse others
2D-контроллер: правка ждёт ADD KEY, ключи таймлайна не пишутся|2D controller: edits wait for ADD KEY, no timeline keys are written
только трансформация|transform only
Сдвиг, масштаб и поворот слоя инструментом «Трансформация» при открытом контроллере тоже записываются в ключ (слой привяжется сам, сетка не нужна).|Moving, scaling and rotating a layer with the Transform tool while the controller is open is also recorded into the key (the layer binds itself, no mesh needed).
Трансформация записана в ключ узла: слоёв {}|Transform recorded into the node key: layers {}
Незаписанная трансформация слоёв: {}. ADD KEY запишет её в узел точки|Unrecorded layer transform: {}. ADD KEY records it into the point's node
Плавно в начале и в конце|Ease in and out
Удалено ключей 2D: {}|2D keys deleted: {}
Переход ключей 2D|2D key transition
Выберите ключи 2D на таймлайне|Select 2D keys on the timeline
Кривая ключей 2D|2D key curve
Переход значения оси к следующему ключу. Значение не выходит за пределы оси 0..1.|How the axis value moves to the next key. The value stays within the axis range 0..1.
Ключ на этом кадре уже стоит|There is already a key on this frame
Папок уже максимум|Maximum number of folders reached
Папка {}|Folder {}
Ключи 2D|2D keys
Все ключи контроллера|All controller keys
Показать строки осей|Show axis rows
Скрыть строки осей|Hide axis rows
Ключ контроллера на текущем кадре|Controller key on the current frame
Ключ оси на текущем кадре|Axis key on the current frame
Показать окно 2D-контроллера|Show the 2D controller window
Развернуть окно 2D-контроллера|Expand the 2D controller window
Свернуть окно 2D-контроллера в шапку|Collapse the 2D controller window to its title bar
Новая папка…|New folder…
Спрятать у края|Hide at the edge
Цвет и папка…|Color and folder…
Снять ключ кадра|Remove the frame key
Развернуть папку|Expand folder
Свернуть папку|Collapse folder
Цвет метки|Label color
Контроллер|Controller
Цвет метки: ключи контроллера на таймлайне|Label color: the controller's keys on the timeline
Имя папки|Folder name
Цветная метка|Color label
Удалить папку (контроллеры останутся)|Delete folder (controllers are kept)
Ползунок оси|Axis slider
Ключ оси на кадре: тап - обновить, долгое нажатие - снять|Axis key on this frame: tap to update, long press to remove
Поставить ключ оси на кадре|Set an axis key on this frame
Переход ключей 2D: {}|2D key transition: {}
Кривая ключей 2D: {}|2D key curve: {}
Размер окна|Window size
Пресеты перехода|Transition presets
Переход: График…|Transition: Graph…
Ползунок с центром: −1..0..1|Centred slider: −1..0..1
Ползунок с центром|Centred slider
Нейтраль в центре, формы влево (−1) и вправо (+1) - как HEART_EYES или брови в Live2D|Neutral in the centre, shapes to the left (−1) and right (+1) - like HEART_EYES or brows in Live2D
Брызги|Splatter
Выделите на таймлайне 2 и больше ключей|Select 2 or more keys on the timeline
Групп кистей уже 60: удалите ненужные|There are already 60 brush groups: delete the ones you don't need
Гуашь|Gouache
Лента|Ribbon
Мел|Chalk
Мягкое свечение|Soft Glow
Обводка: внутри цвет кисти, по краю кайма темнее того же оттенка; мазок, перекрывший сам себя, остаётся одним контуром|Outline: brush colour inside, a darker rim of the same hue along the edge; a stroke that overlaps itself keeps a single contour
Перекрёстная штриховка|Cross-Hatching
Сухой маркер|Dry Marker
Темп выделенных ключей|Tempo of selected keys
Уголь|Charcoal
Удерживайте неподвижно в режиме Transform или с кистью и ластиком (и в полном рисовании): точка под пальцем отменяется, появляется капля. При выделении и деформации жест отключён|Hold still in Transform mode or with the brush and eraser (also in full-screen drawing): the dot under your finger is undone and the Color Picker appears. Disabled while selecting or deforming
В группе пока нет кистей: «папка» у кисти → выберите группу|No brushes in this group yet: tap the folder icon on a brush → choose a group
Все кисти|All brushes
Группа кисти|Brush group
Имя группы|Group name
Например: Лайн, Текстуры, Фоны|For example: Lineart, Textures, Backgrounds
Недавние|Recently used
Новая группа кистей|New brush group
Новая группа…|New group…
Переименовать группу|Rename group
Убрать из группы|Remove from group
Удалить группу (кисти останутся)|Delete group (brushes are kept)
2D-контроллер: живой глаз|2D controller: a living eye
2D-площадка|2D pad
«Выделение ключей рамкой»: обведите ромбы ключей - появится строка действий. «Копировать» запоминает ключи, «Вырезать» запоминает и убирает, «Вставить» ставит их с кадра плейхеда, «Дублировать» (две страницы) - сразу после выделенных. «Кривые (Easing)» открывает график плавности: тяните узел и его усики. Подробно - урок про ключи и графики.|“Box-select keys”: draw around the key diamonds and an action row appears. “Copy” remembers the keys, “Cut” remembers and removes them, “Paste” places them starting at the playhead frame, “Duplicate” (two sheets) right after the selected ones. “Curves (Easing)” opens the smoothness graph: drag a node and its handles. Details are in the lesson on keys and graphs.
«Дублировать» (значок с двумя страницами) ставит копию выделенных ключей сразу после последнего выделенного кадра - удобно повторить движение. Скопированное раньше при этом остаётся: «Вставить» вставит прежние ключи. «Реверс» (круговая стрелка) разворачивает порядок выделенных ключей, «Удалить ключи» (корзина) убирает их.|“Duplicate” (the two-sheets icon) places a copy of the selected keys right after the last selected frame, handy for repeating a motion. Whatever you copied before stays: “Paste” still inserts the earlier keys. “Reverse” (circular arrow) flips the order of the selected keys, “Delete keys” (trash can) removes them.
«Свойства» → «Клип» → «Темп выделенных ключей»|“Properties” → “Clip” → “Tempo of selected keys”
Анимация на таймлайне|Animate on the timeline
Взгляд и моргание из четырёх слоёв с сеткой|Gaze and blink from four mesh layers
Включите 2D-контроллер|Turn on the 2D controller
Выделите на таймлайне 2 и больше ключей и откройте «Свойства» → «Клип»: в блоке «Темп выделенных ключей» «Растянуть ×2» замедляет движение (ключи расходятся вдвое), «Сжать ÷2» ускоряет. Рядом - скорость всего клипа.|Select 2 or more keys on the timeline and open “Properties” → “Clip”: in “Tempo of selected keys”, “Stretch ×2” slows the motion down (keys spread twice as far apart) and “Compress ÷2” speeds it up. The speed of the whole clip is right next to it.
Выделите слои век и белка, «Новый контроллер…» → «Ползунок: одна ось 0..1», переименуйте, например, в Моргание. Поставьте ползунок на 1, опустите вершины верхнего века к нижнему (белок сожмите под веки) и нажмите «ADD KEY». Положение 0 - открытый глаз.|Select the eyelid and eye-white layers, then “New controller…” → “Slider: one axis 0..1” and rename it “Blink”. Set the slider to 1, move the upper-eyelid vertices down to the lower lid (squeeze the eye white under the lids) and tap “ADD KEY”. Position 0 is the open eye.
Выделите слои радужки и обоих век и нажмите «2D-контроллер β». В окне контроллера откройте меню и выберите «Новый контроллер…» → «Глаз: Eyeball X × Eyeball Y». Выделенные слои с сеткой сразу привяжутся; позже их меняют через «Слои с сеткой…».|Select the iris layer and both eyelid layers and tap “2D controller β”. In the controller window open the menu and choose “New controller…” → “Eye: Eyeball X × Eyeball Y”. The selected mesh layers are bound right away; you can change them later via “Mesh layers…”.
Каждая часть глаза - на своём слое, иначе её не сдвинуть отдельно. Нажмите «Добавить слой» четыре раза и нарисуйте снизу вверх: белок глаза, радужку со зрачком, нижнее веко с ресницами, верхнее веко с ресницами. Имена слоёв помогут не запутаться.|Each part of the eye goes on its own layer, otherwise it can't move separately. Tap “Add layer” four times and draw from bottom to top: the eye white, the iris with the pupil, the lower lid with lashes, the upper lid with lashes. Naming the layers keeps things clear.
Ключ формы ставится для всех привязанных слоёв сразу; «ADD KEY только для слоя» в меню - для одного.|A shape key is set for all bound layers at once; “ADD KEY only for layer” in the menu sets it for one.
Ключи взгляда: ADD KEY|Gaze keys: ADD KEY
Контроллер взгляда|The “Gaze” controller
Контроллер моргания|The “Blink” controller
Нажмите «Выделение ключей рамкой» рядом с «◆ Add Key», обведите ключи и потяните - они сдвинутся вместе. Появится строка действий: «Копировать», «Вставить», значки «Общая кривая» (график), «Реверс» (круговая стрелка), «Дублировать» (две страницы) и «Удалить ключи» (корзина). Темп («Растянуть ×2», «Сжать ÷2») - в «Свойства» → «Клип».|Tap “Box-select keys” next to “◆ Add Key”, draw a box around keys and drag - they move together. An action row appears: “Copy”, “Paste” and the icons “Shared curve” (graph), “Reverse” (circular arrow), “Duplicate” (two sheets) and “Delete keys” (trash can). Tempo (“Stretch ×2”, “Compress ÷2”) is in “Properties” → “Clip”.
Переключитесь в режим «Сетка», выберите слой и нажмите «Авто-сетка». Повторите для всех четырёх слоёв: радужке хватит «Стандарт», векам с ресницами лучше «Высокая» - веко гнётся плавнее.|Switch to “Mesh” mode, select a layer and tap “Auto mesh”. Repeat for all four layers: “Standard” is enough for the iris, the lashed eyelids are better with “High” - the lid bends more smoothly.
Перетащите точку на 2D-площадке в правый край, сдвиньте вершины сетки радужки вправо (веки можно чуть подтянуть следом) и нажмите «ADD KEY». Так же сделайте влево, вверх и вниз. Между узлами формы смешиваются сами: точка посередине - взгляд наискосок.|Drag the point on the 2D pad to the right edge, move the iris mesh vertices to the right (you can nudge the lids along) and tap “ADD KEY”. Do the same for left, up and down. Between nodes the shapes blend on their own: a point in between gives a diagonal glance.
Пока окно открыто, правка сетки ждёт ADD KEY и не пишет ключи таймлайна.|While the window is open, mesh edits wait for ADD KEY and don't write timeline keys.
Попробуйте прямо здесь в приложении: нарисуйте глаз на четырёх слоях (ресницы сверху, радужка со зрачком, белок, ресницы снизу), наложите на каждый слой Mesh и поэкспериментируйте с ключами 2D-контроллера: взгляд в стороны, моргание, прищур.|Try it right here in the app: draw an eye on four layers (upper lashes, iris with pupil, eye white, lower lashes), put a Mesh on each layer and experiment with the 2D controller keys: glancing sideways, blinking, squinting.
Попробуйте сами|Try it yourself
Порядок работы: слои → сетка на каждом слое → контроллер и ключи. Так формы ключей ложатся на готовую сетку.|Workflow: layers → a mesh on each layer → controller and keys. That way the key shapes sit on a finished mesh.
Поставьте плейхед на кадр, сдвиньте точку контроллера и нажмите «◆ Кадр» - на таймлайне в группе «2D» появится ключ в цвете контроллера. Ключи моргания 0 → 1 → 0 за 3-4 кадра - живое моргание; взгляд между ключами идёт по кривой.|Put the playhead on a frame, move the controller point and tap “◆ Frame” - a key in the controller's colour appears in the “2D” group on the timeline. “Blink” keyed 0 → 1 → 0 over 3-4 frames makes a lively blink; the gaze follows a curve between keys.
Сетка на каждый слой|A mesh on every layer
Темп ключей|Key tempo
Четыре слоя глаза|Four eye layers
Это бета-функция: «Настройки» → «2D-контроллер параметров (Бета)». После этого в режиме «Сетка» появится кнопка «2D-контроллер β».|This is a beta feature: “Settings” → “2D Parameter Controller (Beta)”. After that the “2D controller β” button appears in “Mesh” mode.
вкладки «Свойства»|“Properties” tabs
окно 2D-контроллера|2D controller window
окно 2D-контроллера, внизу|2D controller window, at the bottom
строка действий с ключами (значок графика)|key action row (graph icon)
строка действий с ключами (значок)|key action row (icon)
шапка окна 2D-контроллера|2D controller window header
G-перо|G-Pen
Волокна|Fibers
Пастель|Pastel
Хайлайтер|Highlighter
До конца проекта не помещается ни одного повтора цикла|Not a single cycle repeat fits before the end of the project
Что работает с 2D-контроллером|What works with the 2D controller
Ключи 2D-контроллера запоминают только деформацию слоёв с сеткой. Работают: в режиме «Сетка» - деформирующая «Кисть» (толкает вершины сетки), перетаскивание вершин и «Пин», сетка из «Точки и линии», а также «Warp», «Перспектива» и «Трансформ». «Деформация» в режиме рисования - другой инструмент: она меняет пиксели рисунка, и ключи 2D-контроллера ею не создать.|2D controller keys record only the deformation of layers with a mesh. These work: in “Mesh” mode the deforming “Brush” (pushes mesh vertices), dragging vertices and “Pin”, a mesh built with “Points and lines”, plus “Warp”, “Perspective” and “Transform”. “Deform” in drawing mode is a different tool: it changes the pixels of the drawing and cannot create 2D controller keys.
левая панель в режиме «Сетка» (кисть деформации сетки)|left panel in “Mesh” mode (mesh deform brush)
левая панель инструментов (не для 2D-контроллера)|left tool panel (not for the 2D controller)
Кисть «Деформация» правит сам рисунок - для 2D-контроллера берите «Кисть» в режиме «Сетка».|The “Deform” brush edits the drawing itself - for the 2D controller use the “Brush” in “Mesh” mode.
Своя длина цикла…|Custom cycle length…
До конца проекта|To the end of the project
Цикл: {} кадров ×{}|Cycle: {} frames ×{}
Своя длина цикла|Custom cycle length
Выделите рисунки цикла на покадровом слое или поставьте плейхед на рисунок|Select the cycle drawings on a frame-by-frame layer or put the playhead on a drawing
Один цикл: {} кадров ({} с)|One cycle: {} frames ({} s)
Длина цикла, секунд|Cycle length, seconds
Длина цикла, кадров|Cycle length, frames
Повторов: {} · итого {} кадров ({} с)|Repeats: {} · total {} frames ({} s)
Длина округляется до целых циклов: стык конца и начала совпадает|The length is rounded to whole cycles: the end meets the start seamlessly
Введите длину больше нуля (не больше {} циклов)|Enter a length greater than zero (at most {} cycles)
Объём текстуры|Texture volume
Нажим → зерно|Pressure → grain
Действует у кисти с зерном: карандаш, уголь, пастель, сухой маркер, гуашь|Works with grainy brushes: pencil, charcoal, pastel, dry marker, gouache
Нажим → прозрачность: {}%|Pressure → transparency: {}%
Нажим → прозрачность|Pressure → transparency
С «Нажим → зерно»: сколько фактуры остаётся при сильном нажиме («Пастель»). Без него: впадины текстуры темнее цвета кисти («Гуашь»)|With «Pressure → grain»: how much texture stays at firm pressure («Pastel»). Without it: texture valleys are darker than the brush color («Gouache»)
Только перо: чем слабее нажим, тем прозрачнее мазок. 0 - выключено (остаются значения самих кистей из «Студии кистей»), 100 - при самом лёгком касании мазок почти невидим. Толщину по нажиму задаёт кисть, эта настройка - только прозрачность. Маркер, «Обводка» и ластик не меняются|Pen only: the lighter the pressure, the more transparent the stroke. 0 is off (the brushes keep their own values from the Brush Studio), 100 makes the lightest touch almost invisible. The brush sets thickness by pressure; this setting controls only transparency. The marker, Outline and eraser are not affected
В окно|To window
Долгое удержание|Long hold
Задвинуть к краю|Slide to edge
Закрыть окно цвета|Close color window
Защита от ладони|Palm rejection
Как «Рисование касанием: авто» в Krita: после первого касания пером палец и ладонь больше не рисуют - пальцы только двигают, масштабируют и поворачивают холст, касание двумя пальцами - «Отменить». Выключите, если рисуете и пальцем, и пером|Like Krita's «Touch painting: auto»: after the first pen touch, fingers and the palm no longer draw - fingers only pan, zoom and rotate the canvas, a two-finger tap is «Undo». Turn off if you draw with both a finger and a pen
Как перо ведёт себя на полях «Размер», «Непр.» и ползунках панелей. «После удержания» (по умолчанию) - свайп пером листает строку, значение меняется, только если подержать перо на поле и повести. «Долгое удержание» - ещё надёжнее. «Сразу» - как раньше. Строку кисти можно листать и за полоску-хват слева|How the pen behaves on the «Size» and «Opac.» fields and panel sliders. «After hold» (default): a pen swipe scrolls the row; the value changes only if you hold the pen on the field and then drag. «Long hold» is even safer. «Immediately» works as before. The brush row can also be scrolled by the grip strip on the left
Крупное пятно касания считается ладонью: начатый ею штрих отменяется, касание не делает «Отменить». Работает на экранах, которые сообщают размер касания|A large touch area counts as a palm: the stroke it started is canceled and the touch does not trigger «Undo». Works on screens that report touch size
Ладонь по размеру касания|Palm by touch size
Мазок у края холста: слой получает поле за краем, пожалуйста, подождите|Stroke at the canvas edge: the layer is getting a margin beyond the edge, please wait
Отклик пера на панелях|Pen response on panels
Пальцем не рисовать после пера|No finger drawing after pen
Показать окно цвета|Show color window
После удержания|After hold
Потяните, чтобы прокрутить панель|Drag to scroll the panel
Расширяем слой|Expanding layer
Сразу|Immediately
"""
