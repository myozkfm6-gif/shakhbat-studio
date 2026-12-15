"""Упрощённый китайский (zh-CN) для tools/i18n/gen.py -> res/values-zh-rCN/strings.xml.

ZH: «английский текст|китайский перевод» (английский - тот же, что в pairs.py/pairs2.py; {} и \\n сохраняются).
ZH_BY_RU: «русский ключ|перевод» - когда один английский текст по-русски означает разное (Clip = отрезок таймлайна
и Clip = обтравочная маска). Терминология 2D-анимации (не дословный перевод):
  Onion Skin 洋葱皮 · Keyframe/key 关键帧 · Tweening 补间动画 · Frame-by-frame 逐帧动画 · Drawing Layer 绘画图层
  Alpha Lock 锁定透明度 · Clipping Mask 剪贴蒙版 · Blend Modes 混合模式 · Vector Layer 矢量图层 · Mesh Warp 网格变形
  Stabilizer 防抖 (smoothing 平滑度) · symbol 元件 · pin 图钉 · bone 骨骼 · mesh 网格 · Color Picker 取色器 · Liquify 液化
"""
ZH = r"""
Video MOV|视频 MOV
Image|图片
Image sequence|图片序列
Project (.tsproj)|项目 (.tsproj)
Audio only|仅音频
Export|导出
PNG (with transparency)|PNG（带透明）
GIF size and frame rate|GIF 尺寸和帧率
Transparent background|透明背景
Video settings: resolution and FPS|视频设置：分辨率和 FPS
Cancel|取消
Rendering…|渲染中…
Video ready|视频已就绪
File ready|文件已就绪
Share|分享
Close|关闭
Failed|失败
New text|新文本
Enter text|输入文本
Add|添加
Tap the canvas to pick a color|点按画布取色
Loading…|加载中…
Marker name|标记名称
Go to|转到
Delete|删除
Done|完成
Move|移动
Hide to edge|收到边缘
This symbol has no markers|此元件没有标记
Remove|移除
Time:|时间：
loop|循环
Pick marker|选择标记
Add time key|添加时间关键帧
Remove key|删除关键帧
Clear|清除
tint|着色
Brightness|亮度
Color Picker|取色器
Back|返回
Effect library|效果库
All|全部
Transform|变换
Text|文本
Clip|片段
Color correction|颜色校正
Effects|效果
Time|时间
Crop|裁剪
Drawing|绘画
Bone strength (skinning weight)|骨骼强度（蒙皮权重）
Line Boil, frames (0 = off)|线条抖动，帧数（0 = 关闭）
Layer effects|图层效果
+ Add effect|+ 添加效果
Up|上移
Down|下移
Delete effect|删除效果
Circle|圆形
Select a layer or group on the canvas or in the layer list|在画布或图层列表中选择图层或组
Aspect ratio|宽高比
Tip: hold a number and drag left or right|提示：按住数字并左右拖动
No parent (Unparent)|无父级（解除父级）
Parent|父级
Unlink|解除链接
Select a layer or group|选择图层或组
Start (frame)|开始（帧）
End (frame)|结束（帧）
Speed|速度
⏪ Reverse|⏪ 倒放
Freeze frame|定格帧
Loop|循环
Speed and Loop also change the timing of the layer's animation keys.|速度和循环也会改变图层动画关键帧的时间。
Exposure|曝光
Contrast|对比度
Saturation|饱和度
Hue|色相
Reset color|重置颜色
Size|大小
Import font (TTF, OTF)|导入字体（TTF、OTF）
Fill|填充
Solid|纯色
Gradient|渐变
Color wheel|色轮
Tap a color dot to pick a color on the HSV wheel|点按色点，在 HSV 色轮上取色
Angle|角度
Text effects|文字效果
Typewriter (by letter)|打字机（逐字）
Typing time|打字时间
Counter / timecode|计数器 / 时间码
Timecode MM:SS:FF|时间码 MM:SS:FF
From|从
To|到
Shake|抖动
Strength|强度
Frequency|频率
Text on path|路径文字
Arc bend|弧形弯曲
Font weight|字重
Character randomizer|字符随机
Reveal time|显示时间
Outline|描边
Outline width|描边宽度
Color|颜色
Name|名称
Custom|自定义
Resolution (px)|分辨率（像素）
Width|宽度
Height|高度
Frame rate|帧率
Background|背景
Create|创建
Your projects|我的项目
Create project|创建项目
Import project|导入项目
Import|导入
Export project|导出项目
New folder|新建文件夹
Create folder|创建文件夹
Help|帮助
No projects yet. Tap “+” at the top to create the first one.|还没有项目。点按顶部的“+”创建第一个。
Rename project|重命名项目
Save|保存
Delete project?|删除项目？
Rename|重命名
Duplicate|复制
No preview|无预览
Actions|操作
Next|下一步
Bones: add bone|骨骼：添加骨骼
Bones: lasso|骨骼：套索
Bones: move bones|骨骼：移动骨骼
Mesh|网格
Exit full screen|退出全屏
◀ Back to main scene|◀ 返回主场景
Markers|标记
Color Picker for the current color|为当前颜色取色
Projects|项目
Library|素材库
Asset library|素材库
Export…|导出…
Settings|设置
PSD file|PSD 文件
Image (PNG, JPG)|图片（PNG、JPG）
Video (MP4)|视频（MP4）
Audio (MP3, WAV)|音频（MP3、WAV）
Camera (Pan & Zoom)|摄像机（平移和缩放）
Reset canvas view|重置画布视图
Test PSD|测试 PSD
FX on: edits go to keys, off: to the base shape|FX 开启：编辑写入关键帧；关闭：写入基础形状
Undo|撤销
Redo|重做
Full screen|全屏
Right panel|右侧面板
More|更多
Hide right panel|隐藏右侧面板
Show right panel|显示右侧面板
Object|对象
Bones|骨骼
Erasers|橡皮擦
Brushes|画笔
Eraser|橡皮擦
Brush|画笔
New layer|新建图层
Shapes|形状
Path|路径
Line|直线
Rectangle|矩形
Ellipse|椭圆
Remove last|删除最后一个
Opac.|不透明
Hard.|硬度
Undo stroke|撤销笔画
Perspective: select a layer|透视：请选择图层
Reset|重置
Mesh: select a layer|网格：请选择图层
Tap the drawing to add a pin|点按绘画添加图钉
Tap adds a vertex|点按添加顶点
Tap a vertex to delete it, the mesh rebuilds|点按顶点将其删除，网格会重建
Swipe over the mesh: triangles are removed|在网格上滑动：三角形会被删除
Brush: swipe over the mesh to move vertices|画笔：在网格上滑动以移动顶点
Grab|抓取
Smooth|平滑
Bloat|膨胀
Pinch|收缩
Dup.|复制
Delete pin|删除图钉
Standard|标准
High|高
Auto mesh|自动网格
Warp: select a layer|网格变形：请选择图层
Auto bind|自动绑定
No parent|无父级
Selection|选区
Smudge|涂抹
Perspective|透视
+Bone|+骨骼
Lasso|套索
+Pin|+图钉
Pin|图钉
Cut|剪切
Layers|图层
Properties|属性
Deselect|取消选择
Create symbol|创建元件
Layers as frames|图层作为帧
Layers stacked|图层叠放
Layer name|图层名称
Multi-select|多选
Add layer|添加图层
Pixel|像素
Animation (frame-by-frame)|动画（逐帧动画）
Vector|矢量
Group|组
Audio|音频
Video|视频
Merge together|合并在一起
No bones: create one with the “Bones” tool|没有骨骼：用“骨骼”工具创建一个
Lock|锁定
Select|选择
Visibility|可见性
Select several|选择多个
Lock / unlock|锁定 / 解锁
Copy|复制
Paste above|粘贴到上方
Mask on/off|蒙版开/关
Rasterize|栅格化
Merge down|向下合并
Merge all visible|合并所有可见图层
Edit symbol|编辑元件
Pick marker (phoneme)|选择标记（音素）
Alpha lock|锁定透明度
Clipping mask|剪贴蒙版
none (root)|无（根）
Independent rotation|独立旋转
The bone does not inherit its parent's rotation but inherits position|骨骼不继承父级的旋转，但继承位置
Flip Canvas (horizontal)|翻转画布（水平）
Flip Canvas (vertical)|翻转画布（垂直）
Quick Layer Delete: drawing (otherwise animation)|快速删除图层：绘画（否则为动画）
Forward/Backward: frames (otherwise drawings)|前进/后退：帧（否则为绘画）
PSD Import Mode: layers as in file|PSD 导入模式：按文件中的图层
Keyboard shortcuts|键盘快捷键
coming later|稍后推出
Reset shortcuts|重置快捷键
Resolution|分辨率
These items are placeholders: values are not saved.|这些项目只是占位：数值不会保存。
Easing curve|缓动曲线
Presets|预设
Onion skin|洋葱皮
Depth: how many drawings back and forward|深度：向前和向后显示几张绘画
To start|到开头
Previous frame|上一帧
Play|播放
Pause|暂停
Next frame|下一帧
To end|到结尾
Effects (FX)|效果（FX）
Loop playback|循环播放
Switch scenes|切换场景
Scene 1|场景 1
Box-select keys|框选关键帧
Expand timeline|展开时间轴
Collapse timeline|折叠时间轴
Keys|关键帧
Paste|粘贴
Magnet|磁吸
Transform hierarchy|变换层级
Key mode|关键帧模式
Curves (Easing)|曲线（缓动）
Linear|线性
Ease in|缓入
Ease out|缓出
Ease in-out|缓入缓出
Add empty frame|添加空白帧
Duplicate frame|复制帧
Delete frame|删除帧
Extend|延长
Extend clip|延长片段
Split clip|拆分片段
Duplicate layer|复制图层
Stagger|错开
Previous marker|上一个标记
Frame marker|帧标记
Next marker|下一个标记
Reset transform|重置变换
Duration and FPS|时长和 FPS
Timeline settings|时间轴设置
Keys stay on their frame numbers.|关键帧保持在原来的帧号上。
Apply|应用
The last run ended with an error|上次运行以错误结束
The button is not visible right now: open the right panel or mode.|按钮现在不可见：请打开右侧面板或对应模式。
Place on current frame|放在当前帧
No markers yet. Go to a frame of the symbol and pick a name.|还没有标记。转到元件的某一帧并选择名称。
Appearance|外观
Theme|主题
Light|浅色
Dark|深色
System|跟随系统
Language|语言
Accent color|强调色
Get started|开始使用
Welcome to VibeToon|欢迎使用 VibeToon
Set up the look. You can change everything later in Settings → Appearance.|设置外观。之后可以在 设置 → 外观 中随时更改。
Русский|Русский
English|English
Selected color|所选颜色
Indigo|靛蓝
Red|红色
Green|绿色
Purple|紫色
Orange|橙色
Pink|粉色
Sky blue|天蓝
Graphite|石墨
Reset appearance|重置外观
Tutorials|教程
New project|新项目
Ruler|尺子
Straight ruler|直尺
Compass|圆规
Ruler and compass work only on raster layers|尺子和圆规只适用于栅格图层
Existing alpha|现有透明度
Guides and gradient work only on raster layers|参考线和渐变只适用于栅格图层
Gradient is unavailable on deformed layers or textures over 4 MP|变形图层或超过 4 MP 的纹理无法使用渐变
Could not apply gradient|无法应用渐变
Cross-layer paste supports transforms only; deformers and effects were not changed|跨图层粘贴只支持变换；变形器和效果未改变
Keys not pasted: incompatible track|关键帧未粘贴：轨道不兼容
Keys not pasted: occupied frame or outside project|关键帧未粘贴：帧已被占用或超出项目
Keys not pasted: layer was deleted|关键帧未粘贴：图层已删除
Quick layer selection by tap|点按快速选择图层
Flip X|水平翻转
Flip Y|垂直翻转
Partial: lines, ovals, rectangles and triangles after holding; no preview|部分支持：按住后识别直线、椭圆、矩形和三角形；无预览
Tap selects the layer directly, bypassing groups; pixel selection is unchanged|点按直接选中图层，跳过组；像素选区不变
Rotate −90°|旋转 −90°
Rotate +90°|旋转 +90°
Operation cancelled: layer boundary, 2048 limit or insufficient memory; pixels unchanged|操作已取消：图层边界、2048 限制或内存不足；像素未改变
Scale ½|缩放 ½
Scale ×2|缩放 ×2
Selection gesture cancelled: unsupported scale|选区手势已取消：不支持的缩放
Two fingers: rotate and scale the selection|双指：旋转和缩放选区
{} KB. Saved in the project folder; the gallery copy could not be created.|{} KB。已保存到项目文件夹；无法创建图库副本。
{}×{}, {} frames|{}×{}，{} 帧
Backup .tsproj: {}|备份 .tsproj：{}
  Markers  frame {}|  标记  第 {} 帧
 Key| 关键帧
Pin {}/{}|图钉 {}/{}
Could not prepare the canvas|无法准备画布
Layer changed: restore cancelled|图层已更改：恢复已取消
Could not restore texture; history is unchanged|无法恢复纹理；历史记录未改变
Canvas {}×{}: layers scaled. Undo is unavailable|画布 {}×{}：图层已缩放。无法撤销
Crop is unavailable in PSD projects: use Resize|PSD 项目无法裁剪：请使用调整大小
Bounds are outside the canvas or smaller than {} px|边界超出画布或小于 {} 像素
Canvas cropped to {}×{}. Undo is unavailable|画布已裁剪为 {}×{}。无法撤销
Transform Layer “Transform {}”: link layers via Parent, then move and rotate it in Properties|变换图层“变换 {}”：通过父级链接图层，然后在属性中移动和旋转它
Expected an object|应为对象
Project was created by a newer app version (v{})|项目由更新版本的应用创建（v{}）
Project ID is missing|缺少项目 ID
Project not found|未找到项目
Deformation bounds require format version 2|变形边界需要格式版本 2
Invalid group bounds|组边界无效
Invalid group ID|组 ID 无效
Invalid bounds coordinate|边界坐标无效
Warp grid dimensions require format version 3|网格变形尺寸需要格式版本 3
Invalid Warp grid dimensions|网格变形尺寸无效
Invalid Warp ID|网格变形 ID 无效
Invalid Warp grid size|网格变形大小无效
Dense Warp requires format version 4|密集网格变形需要格式版本 4
Invalid Warp grid|网格变形无效
Warp points are missing|缺少网格变形点
Invalid number of Warp points|网格变形点数量无效
Invalid Warp point|网格变形点无效
Damaged project file: {}|项目文件已损坏：{}
Extra data at position {}|位置 {} 有多余数据
{} (position {})|{}（位置 {}）
Unexpected end|意外结束
Nesting is too deep|嵌套过深
Damaged project file: Invalid data|项目文件已损坏：数据无效
Unexpected character '{}'|意外字符“{}”
Expected {}|应为 {}
Invalid number|数字无效
Unterminated string|字符串未结束
Incomplete escape|转义不完整
Unterminated array|数组未结束
Expected a comma or ]|应为逗号或 ]
Expected a key|应为键名
Expected ':'|应为“:”
Unterminated object|对象未结束
Expected a comma or }|应为逗号或 }
No active GL context|没有活动的 GL 上下文
Cancelled|已取消
The codec produced no frames|编解码器没有输出帧
No EGL configuration for the codec|编解码器没有 EGL 配置
The codec stalled while finishing|编解码器在收尾时卡住
Renderer is not ready|渲染器尚未就绪
Could not create image|无法创建图片
Could not write GIF|无法写入 GIF
Could not write ZIP|无法写入 ZIP
Could not write PSD|无法写入 PSD
Could not write audio|无法写入音频
Could not write video|无法写入视频
The project has no audio or it is still decoding: wait a few seconds and try again|项目没有音频或仍在解码：请等几秒后重试
Drag clip edges on the timeline, or drag the middle to move the selected clip. Speed and reverse work for audio; video support is in development. Speed and Loop also change the layer animation key timing.|在时间轴上拖动片段边缘，或拖动中间移动所选片段。速度和倒放适用于音频；视频支持正在开发中。速度和循环也会改变图层动画关键帧的时间。
{} KB. Saved in the project folder.|{} KB。已保存到项目文件夹。
{} KB|{} KB
{} MB|{} MB
{} GB|{} GB
Brush color and width|画笔颜色和宽度
First tap a node on the selected unlocked layer|先点按所选未锁定图层上的节点
Path color and width updated|路径颜色和宽度已更新
Prepare bounds|准备边界
Enable for group|为组启用
Frame not updated: scene build error|帧未更新：场景构建错误
Export stopped: frame {} could not be built|导出已停止：无法构建第 {} 帧
X divisions|X 分段
Dense Warp: static, FX off|密集网格变形：静态，FX 关闭
Dense Warp requires a regular layer and FX off|密集网格变形需要普通图层且 FX 关闭
Dense Warp is unavailable when control points have keys|控制点有关键帧时无法使用密集网格变形
Dense Warp is incompatible with this layer|密集网格变形与此图层不兼容
Y divisions|Y 分段
More than 3 divisions: in development|超过 3 个分段：开发中
Grid change is unavailable: points have temporary edits|无法更改网格：点有临时编辑
Grid unchanged: shape or keys are incompatible|网格未改变：形状或关键帧不兼容
Export stopped: unsupported group deformation or bounds|导出已停止：不支持的组变形或边界
Could not save video|无法保存视频
Prepare group bounds first|请先准备组边界
Reset the group deformers first|请先重置组变形器
Group deformation is unavailable for this content or bounds|此内容或边界无法使用组变形
Group deformation skipped: unsupported content or bounds|已跳过组变形：不支持的内容或边界
Remove bounds|移除边界
Group bounds removed|组边界已移除
Group bounds are already saved; deformation is in development|组边界已保存；变形功能开发中
No visible nonempty layers to define group bounds|没有可见的非空图层来确定组边界
Group bounds saved; deformation is in development|组边界已保存；变形功能开发中
Tutorial project|教程项目
The frame under the playhead at full canvas resolution. A copy is also saved to the gallery (Pictures/VibeToon).|播放头下的帧，按完整画布分辨率。副本也会保存到图库（Pictures/VibeToon）。
GIF {}×{}, {} frames|GIF {}×{}，{} 帧
Video {}×{}, {} frames, no audio|视频 {}×{}，{} 帧，无音频
Frame {} of {}|第 {}/{} 帧
{} KB. Saved to the project folder|{} KB。已保存到项目文件夹
{} KB. Saved to the project folder and the gallery.|{} KB。已保存到项目文件夹和图库。
Tap “＋ Add” to import a PSD, image, video or audio|点按“＋ 添加”导入 PSD、图片、视频或音频
Loading layers: {}/{}|正在加载图层：{}/{}
{}: {} textures ({} MB). Selected: {}|{}：{} 个纹理（{} MB）。已选：{}
Error: {}|错误：{}
Could not open the project|无法打开项目
Could not add the file|无法添加文件
Added: {}|已添加：{}
The camera already exists: select it in the layer list|摄像机已存在：请在图层列表中选择它
Camera|摄像机
Camera: X/Y - frame offset, Scale - zoom, Rotation - roll; keys on the timeline. The scene in the frame moves the opposite way - that is how a camera works|摄像机：X/Y——画面偏移，缩放——推拉，旋转——侧倾；关键帧在时间轴上。画面中的场景会向相反方向移动——这就是摄像机的工作方式
Text added|已添加文本
Could not add text|无法添加文本
Could not send the image to the renderer|无法将图片发送到渲染器
Could not send the text to the renderer|无法将文本发送到渲染器
Color Picker: tap the canvas to pick a color|取色器：点按画布取色
Color picked|已取色
The text was not drawn: {}|文本未绘制：{}
Font added: {}|已添加字体：{}
Could not add the font|无法添加字体
The selected object has no key on this frame|所选对象在此帧没有关键帧
No markers in this direction|此方向没有标记
Only images, video, text and audio can be split for now (PSD layers later)|目前只能拆分图片、视频、文本和音频（PSD 图层以后支持）
Place the playhead inside the selected layer's clip|请将播放头放在所选图层的片段内
Clip split at frame {}|片段已在第 {} 帧拆分
Only images, video, text and drawings can be duplicated|只能复制图片、视频、文本和绘画
Layer duplicated|图层已复制
The layer is locked: unlock it in the layer list|图层已锁定：请在图层列表中解锁
Only regular layers can be copied, not groups|只能复制普通图层，不能复制组
Layer “{}” copied|图层“{}”已复制
Copy a layer first|请先复制一个图层
The copied layer has been deleted|复制的图层已被删除
The layer is not loaded yet, try again|图层尚未加载，请重试
Layer pasted|图层已粘贴
Only an image or PSD layer can be cleared|只能清除图片或 PSD 图层
Layer cleared|图层已清除
Could not draw symbol “{}”: open and close it (the “Back to main scene” button)|无法绘制元件“{}”：请打开再关闭它（“返回主场景”按钮）
Create symbols on the main scene: leave symbol editing first|请在主场景中创建元件：先退出元件编辑
Select layers for the symbol|请为元件选择图层
A symbol definition cannot be put in a symbol: use its instance|元件定义不能放进元件：请使用它的实例
Symbols are nested too deeply (maximum {})|元件嵌套过深（最多 {} 层）
Symbol {}|元件 {}
Symbol “Symbol {}”: layers became frames ({}), markers by layer names. Double-tap opens it|元件“元件 {}”：图层变为帧（{}），标记按图层名称。双击打开
Symbol “Symbol {}” created: double-tap it to edit|元件“元件 {}”已创建：双击即可编辑
This is not a symbol: choose “Create symbol” first|这不是元件：请先选择“创建元件”
Editing “{}”: changes show in all instances|正在编辑“{}”：更改会显示在所有实例中
Marker “{}”: frame {}|标记“{}”：第 {} 帧
“{}” from frame {}|“{}”从第 {} 帧开始
Time key removed|时间关键帧已删除
Time keys cleared: the symbol loops again|时间关键帧已清除：元件重新循环播放
The symbol has no markers: double-tap to open it and add markers with the “Markers” button|元件没有标记：双击打开它，用“标记”按钮添加标记
Time key (Hold) at frame {}|第 {} 帧的时间关键帧（保持）
Onion skin on: previous drawing is red, next is green (needs a frame-by-frame layer)|洋葱皮已开启：上一张绘画为红色，下一张为绿色（需要逐帧动画图层）
Onion skin off|洋葱皮已关闭
Select an image layer (the “New layer” button): frame-by-frame animation lives on it|请选择图片图层（“新建图层”按钮）：逐帧动画在其上进行
No free frame before the end of the project|项目结束前没有空闲帧
Empty frame added: {}|已添加空白帧：{}
Could not copy the drawing|无法复制绘画
Frame duplicated: {}|帧已复制：{}
The last drawing cannot be deleted: a layer needs at least one|最后一张绘画不能删除：图层至少需要一张
Frame deleted, the previous one is held|帧已删除，保持上一帧
Merging needs at least two regular layers|合并至少需要两个普通图层
Could not build the layer, try again|无法构建图层，请重试
Merge ({})|合并（{}）
Layers merged: {}|图层已合并：{}
Select layers for the group|请为组选择图层
PSD layers and images/text cannot be mixed in one group: group them separately|PSD 图层和图片/文本不能混在一个组中：请分别编组
Not allowed: the group would be inside the selected layer|不允许：组会位于所选图层内部
Group {}|组 {}
Group created: {} layers|已创建组：{} 个图层
There is no regular layer below to merge with|下方没有可合并的普通图层
The layer is already raster|图层已经是栅格图层
Layer rasterized|图层已栅格化
Could not capture the frame|无法捕获帧
Could not capture frame {}|无法捕获第 {} 帧
FX on: point edits go to keys|FX 开启：点的编辑写入关键帧
FX off (Bind Pose): edits change the base shape|FX 关闭（绑定姿势）：编辑改变基础形状
Layer warp reset|图层网格变形已重置
Layer perspective reset|图层透视已重置
Could not open the image|无法打开图片
The layer is getting ready, repeat the stroke|图层正在准备，请再画一次
Liquify: select one layer (image or PSD layer)|液化：请选择一个图层（图片或 PSD 图层）
Brush: draw on an image layer (or create a “New layer”)|画笔：在图片图层上绘画（或创建“新建图层”）
Eraser: erases pixels of an image layer|橡皮擦：擦除图片图层的像素
There is no eraser on a vector layer: “Remove last” deletes a primitive|矢量图层没有橡皮擦：“删除最后一个”会删除一个图元
You can draw on an image layer: select one or create a “New layer”|可以在图片图层上绘画：请选择一个或创建“新建图层”
Drawing undo memory is full: old strokes can no longer be undone|绘画撤销内存已满：旧笔画无法再撤销
This stroke can no longer be undone: undo memory was freed|此笔画无法再撤销：撤销内存已释放
The drawing of this stroke was deleted: nothing to undo|此笔画的绘画已被删除：没有可撤销的内容
Could not create the layer in the renderer|无法在渲染器中创建图层
Drawing {}|绘画 {}
New layer “{}”: draw with the brush|新图层“{}”：用画笔绘画
Could not create the layer|无法创建图层
Vector layer “{}”: draw with the brush (path, line, rectangle, ellipse) or add “Shapes”|矢量图层“{}”：用画笔绘画（路径、直线、矩形、椭圆）或添加“形状”
Animation layer “{}”: draw, “Add empty frame” creates the next drawing|动画图层“{}”：绘画，“添加空白帧”创建下一张绘画
Background “{}” is filled with the project color and locked (unlock it in the layer list)|背景“{}”已用项目颜色填充并锁定（可在图层列表中解锁）
New layer “{}”|新图层“{}”
Empty group “Group {}”: drag layers into it with the ≡ handle|空组“组 {}”：用 ≡ 手柄把图层拖进去
Shape “{}” added to the vector layer|形状“{}”已添加到矢量图层
Loop on: playback restarts after the end|循环开启：播放结束后重新开始
Loop off: playback stops on the last frame|循环关闭：播放停在最后一帧
Magnet on: the playhead snaps to keys, markers and clip edges|磁吸开启：播放头吸附到关键帧、标记和片段边缘
Magnet off|磁吸关闭
Could not create the shape in the renderer|无法在渲染器中创建形状
Shape: {}|形状：{}
Shape “{}” added|已添加形状“{}”
Could not add the shape|无法添加形状
Mesh created from the outline: tap again to add a pin|已按轮廓创建网格：再点按一次添加图钉
No more than {} pins|图钉不超过 {} 个
Pin {}: drag it, the drawing follows the point|图钉 {}：拖动它，绘画会跟随该点
Select a pin (tap a green dot)|请选择图钉（点按绿色圆点）
Select a pin|请选择图钉
Pins returned to their original position|图钉已回到原始位置
Turn on FX (the sparkle button): pin keys are written in animation mode|请开启 FX（闪光按钮）：图钉关键帧在动画模式下写入
Pin key at frame {}|第 {} 帧的图钉关键帧
Select one layer to add an effect|请选择一个图层来添加效果
Select one layer|请选择一个图层
No more than {} effects per layer|每个图层最多 {} 个效果
Color Picker: tap the canvas to pick a color for the effect|取色器：点按画布为效果取色
Create a mesh first (“Generate”)|请先创建网格（“生成”）
Bone binding removed|骨骼绑定已移除
No bones: create a skeleton|没有骨骼：请创建骨架
Mesh bound to bones ({}): vertices move by weights|网格已绑定到骨骼（{}）：顶点按权重移动
Mesh: select a layer, then “Generate” or “+Mesh” (tap adds a vertex)|网格：选择图层，然后“生成”或“+网格”（点按添加顶点）
Mesh: {} vertices|网格：{} 个顶点
Layer mesh deleted|图层网格已删除
The last triangle cannot be deleted: use “Delete” mesh|最后一个三角形不能删除：请使用“删除”网格
Point deleted, mesh rebuilt ({} vertices)|点已删除，网格已重建（{} 个顶点）
The layer is fully transparent|图层完全透明
Outline mesh: {} vertices|轮廓网格：{} 个顶点
The layer is not loaded yet|图层尚未加载
Bone mode: “＋ Bone” and a finger drag draw a bone|骨骼模式：“＋ 骨骼”并用手指拖动绘制骨骼
Object mode|对象模式
Bones are created in Bind Pose mode|骨骼在绑定姿势模式下创建
Bind Pose: the skeleton is set up, the image is not deformed|绑定姿势：设置骨架，图像不变形
Animation: a bone moves its bound layers|动画：骨骼移动其绑定的图层
Select a bone first (“Bones” tool)|请先选择骨骼（“骨骼”工具）
The bone has no parent|骨骼没有父级
{}: now a root bone|{}：现在是根骨骼
Lasso: no layers inside the outline|套索：轮廓内没有图层
Layers lassoed: {}. Select a bone (“Select” tool) and tap “Bind”|已套选图层：{}。选择骨骼（“选择”工具）并点按“绑定”
Select a bone first (“Select” tool)|请先选择骨骼（“选择”工具）
Lasso some layers first|请先套选一些图层
Binding works in Bind Pose mode|绑定在绑定姿势模式下进行
Layers bound: {} to “{}” (manual)|已绑定图层：{} 到“{}”（手动）
Bone {}|骨骼 {}
Bone created, parent: {}|已创建骨骼，父级：{}
Root bone created|已创建根骨骼
Bones deleted: {}|已删除骨骼：{}
Auto bind works in Bind Pose mode|自动绑定在绑定姿势模式下进行
Create bones first|请先创建骨骼
No free layers intersect the bones|没有与骨骼相交的空闲图层
Auto bind: layers bound {}|自动绑定：已绑定 {} 个图层
Symbol|元件
Pixels|像素
Not allowed: the parent is itself bound to this layer|不允许：父级本身已绑定到此图层
Binding removed|绑定已移除
Bound to: {}|已绑定到：{}
Select two or more layers (the multi-select button)|请选择两个或更多图层（多选按钮）
Stagger: {} clips back to back, each end = next start|错开：{} 个片段首尾相接，每个结尾 = 下一个开头
Stagger: {} clips back to back; {} did not fit and hit the end of the project (increase the duration)|错开：{} 个片段首尾相接；{} 个放不下，碰到了项目结尾（请增加时长）
Not allowed: a group cannot go into itself|不允许：组不能放进自身
Images, video and text cannot be put into PSD groups yet|图片、视频和文本暂时不能放进 PSD 组
Layer moved out of the group|图层已移出组
Layer moved into “{}”|图层已移入“{}”
Layer order changed|图层顺序已更改
Keys deleted: {}|已删除关键帧：{}
No keys in the selection|选区中没有关键帧
Keys copied: {}|已复制关键帧：{}
Keys pasted: {}|已粘贴关键帧：{}
Deleted: {}|已删除：{}
Frame markers (frame {})|帧标记（第 {} 帧）
Symbol: {}|元件：{}
The symbol has no markers. Double-tap the symbol to open it: the “Markers” button names a frame.|元件没有标记。双击元件将其打开：“标记”按钮可为帧命名。
Keys: {}. A time key is always Hold: the symbol instantly jumps to the marker frame and holds it until the next key.|关键帧：{}。时间关键帧始终为保持：元件会立即跳到标记帧并保持到下一个关键帧。
No effects. Tap “+ Add effect”: Chroma key, Blur, Color correction, Pixelate, Glow, Shadow and more. The chain applies top to bottom.|没有效果。点按“+ 添加效果”：色度键、模糊、颜色校正、像素化、发光、阴影等。效果链从上到下应用。
“{}” will appear in one of the next stages|“{}”将在后续阶段推出
Selected: {} (edits apply to all)|已选：{}（编辑应用于全部）
Group: {}|组：{}
Layer: {}|图层：{}
Parent: {}|父级：{}
Bind to parent|绑定到父级
The layer follows the parent's move, rotation and scale (eyes move with the head).|图层跟随父级的移动、旋转和缩放（眼睛随头部移动）。
Drag clip edges on the timeline; drag the middle to move the selected clip.|在时间轴上拖动片段边缘；拖动中间移动所选片段。
Speed and reverse already work for audio; for video they will work together with video playback.|速度和倒放已适用于音频；视频将与视频播放一起支持。
Applied by the effects shader (like “Color correction” before the others). Saved in the project.|由效果着色器应用（像“颜色校正”一样排在其他效果之前）。保存在项目中。
The layer text is replaced by a number; “#” marks where the number goes (for example “$#”).|图层文本被数字替换；“#”标记数字的位置（例如“$#”）。
{} Hz|{} Hz
Allowed from {} to {} px|允许 {} 到 {} 像素
Aspect ratio {}|宽高比 {}
{} — coming soon|{} — 即将推出
Create a project first (“+” at the top), then tap “Walk through in the editor”|请先创建项目（顶部的“+”），然后点按“在编辑器中演示”
New project {}|新项目 {}
“{}” and all its files will be deleted permanently.|“{}”及其所有文件将被永久删除。
{} · step {} of {}|{} · 第 {}/{} 步
Skip|跳过
Tool settings “{}”|工具设置“{}”
Tool “{}”|工具“{}”
Liquify: drag over the image · brush {}|液化：在图像上拖动 · 画笔 {}
Perspective · FX on: corners go to keys|透视 · FX 开启：角点写入关键帧
Perspective · FX off: base shape|透视 · FX 关闭：基础形状
FX on: the pin goes to keys|FX 开启：图钉写入关键帧
FX off: drag the pin (binding shape)|FX 关闭：拖动图钉（绑定形状）
FX on: vertices go to keys|FX 开启：顶点写入关键帧
FX off: binding shape|FX 关闭：绑定形状
Warp · FX on: points go to keys|网格变形 · FX 开启：点写入关键帧
Warp · FX off: base shape|网格变形 · FX 关闭：基础形状
Bind ({})|绑定（{}）
Layers as frames: each layer becomes a separate frame of the symbol and a marker with the layer's name appears on that frame - handy for mouth shapes and drawing-based animation.\n\nLayers stacked: all layers stay together and visible at once (one compound object).|图层作为帧：每个图层成为元件的一个独立帧，并在该帧上出现以图层名称命名的标记——适合口型和逐帧动画。\n\n图层叠放：所有图层保持在一起并同时可见（一个复合对象）。
Layers: {}|图层：{}
Delete selected ({})|删除所选（{}）
Bind to bone ({})|绑定到骨骼（{}）
Bone: {}|骨骼：{}
No layers yet. Tap “+” at the top to add a PSD, image, video or text.|还没有图层。点按顶部的“+”添加 PSD、图片、视频或文本。
Length: {} px|长度：{} 像素
Layers bound: {}|已绑定图层：{}
Clips|片段
Memory|内存
Nodes: {}|节点：{}
Node {}|节点 {}
Double-tap the line for a new node, long-press a node to delete it. Drag a node and the red (In) / blue (Out) handles: that is how S-curves, springs and falloff are made. Time → right, value ↑ up.|双击曲线添加新节点，长按节点将其删除。拖动节点和红色（入）/ 蓝色（出）控制柄：S 曲线、弹簧和衰减就是这样做出来的。时间 → 向右，数值 ↑ 向上。
Opacity: {}%|不透明度：{}%
Red is the previous drawing, green is the next. Works on an image layer with frames (the “Add empty frame” button).|红色是上一张绘画，绿色是下一张。适用于带帧的图片图层（“添加空白帧”按钮）。
Selected: {}|已选：{}
Total frames (up to {})|总帧数（最多 {}）
Duration: {} (min:sec:frames)|时长：{}（分:秒:帧）
Enter numbers|输入数字
Interactive lesson|互动教程
A ready project with hints on the buttons|带按钮提示的现成项目
This is a ready project: three shapes on the canvas, each on its own layer. Hints will point out the main buttons one by one. “Skip” closes the lesson at any time.|这是一个现成的项目：画布上有三个形状，每个都在自己的图层上。提示会依次指出主要按钮。“跳过”可随时关闭教程。
Turn on “Brush” to draw on an image layer. The “New layer” button above the canvas creates a clean layer for a drawing.|开启“画笔”即可在图片图层上绘画。画布上方的“新建图层”按钮会为绘画创建一个干净的图层。
left tool panel|左侧工具面板
The layer list is on the right: the eye hides a layer, the ≡ handle changes order, the lock locks. Press and hold a layer row to open its menu.|图层列表在右侧：眼睛隐藏图层，≡ 手柄调整顺序，锁定按钮锁定图层。按住图层行可打开其菜单。
right panel|右侧面板
Timeline|时间轴
The red line is the current frame. Drag it along the ruler: near the screen edge the timeline scrolls by itself. “Play” starts playback.|红线是当前帧。沿标尺拖动它：靠近屏幕边缘时时间轴会自动滚动。“播放”开始播放。
playback bar|播放栏
Animating shapes|形状动画
Select a shape, move the playhead, move the shape and tap “Add Key”. Motion between keys is computed automatically. “Stagger” lines up the selected clips back to back.|选择一个形状，移动播放头，移动形状并点按“添加关键帧”。关键帧之间的运动会自动计算（补间动画）。“错开”会把所选片段首尾相接排好。
Done? Tap “Export”, choose MP4, GIF or an image and share the result.|完成了？点按“导出”，选择 MP4、GIF 或图片并分享结果。
top bar|顶部栏
You can repeat the lesson from the “Tutorials” section at any time.|可以随时在“教程”部分重新学习本课。
Canvas basics|画布基础
Your first project in 5 steps|5 步完成第一个项目
Create a project|创建项目
On the projects screen tap “＋” at the top, choose an aspect ratio and “Create”.|在项目屏幕点按顶部的“＋”，选择宽高比并点按“创建”。
top right of the projects screen|项目屏幕右上角
Add an image, video or audio|添加图片、视频或音频
In the editor open the actions menu and choose a file type. An image is placed in the center of the canvas.|在编辑器中打开操作菜单并选择文件类型。图片会放在画布中央。
top left of the editor|编辑器左上角
Move an object|移动对象
Tap an object to select it. One finger moves it, two fingers rotate and scale.|点按对象将其选中。单指移动，双指旋转和缩放。
Move the canvas itself|移动画布本身
With nothing selected, two fingers pan and zoom the view. To restore it: “Reset canvas view” in the actions menu.|未选中任何内容时，双指平移和缩放视图。要恢复：操作菜单中的“重置画布视图”。
Tapping an empty area clears the selection.|点按空白处会取消选择。
Undo and redo|撤销和重做
Any action can be undone.|任何操作都可以撤销。
The project saves itself a couple of seconds after an edit.|编辑后几秒钟项目会自动保存。
How to add and animate text|如何添加文本并制作动画
Caption, color and keys|标题、颜色和关键帧
Add text|添加文本
Tap the “Text” tool on the left, type the caption and confirm.|点按左侧的“文本”工具，输入标题并确认。
Adjust the look|调整外观
Select the text and open “Properties”: font, size, color, gradient.|选择文本并打开“属性”：字体、大小、颜色、渐变。
tab in the right panel|右侧面板中的标签页
Set the first key|设置第一个关键帧
Go to the frame you want and tap “Add Key” on the timeline.|转到需要的帧，在时间轴上点按“添加关键帧”。
first row of the timeline|时间轴第一行
Move it and set a second key|移动并设置第二个关键帧
Go to another frame, move the text and tap “Add Key” again. The text will move between the keys.|转到另一帧，移动文本，再次点按“添加关键帧”。文本会在关键帧之间移动。
Check the result|检查结果
Tap Play.|点按播放。
The f(x) curve button next to a key changes the smoothness of motion.|关键帧旁的 f(x) 曲线按钮可改变运动的平滑度。
Text can be bent: add Warp to it.|文本可以弯曲：给它添加网格变形。
How Bones and Bind Pose work|骨骼和绑定姿势如何工作
Skeleton, binding and animation|骨架、绑定和动画
Switch to bone mode|切换到骨骼模式
Choose “Bones” in the top bar. The skeleton tools appear on the left.|在顶部栏选择“骨骼”。骨架工具会出现在左侧。
mode switch at the top|顶部的模式切换
Create the first bone|创建第一根骨骼
Choose “+Bone” and drag on the canvas to set length and direction. The next bone started at the end of the selected one becomes its child.|选择“+骨骼”并在画布上拖动来设置长度和方向。从所选骨骼末端开始的下一根骨骼会成为它的子骨骼。
left panel in “Bones” mode|“骨骼”模式下的左侧面板
Set up the skeleton in Bind Pose|在绑定姿势中设置骨架
Turn on Bind Pose to move bones without distorting the image and fit the skeleton to the character.|开启绑定姿势，即可移动骨骼而不扭曲图像，让骨架贴合角色。
toggle at the top left of the canvas|画布左上角的开关
Bind layers|绑定图层
“Auto bind” binds layers by itself. For manual binding, select a bone with the “Bones” tool, then the “Lasso” tool - the ways to pick layers appear at the top.|“自动绑定”会自动绑定图层。手动绑定时，先用“骨骼”工具选择骨骼，再用“套索”工具——顶部会出现选择图层的方式。
floating panel on the canvas|画布上的浮动面板
Animate|制作动画
Switch the toggle to Animation, choose the “Bones” tool and drag the end of a bone.|把开关切换到动画，选择“骨骼”工具并拖动骨骼末端。
“Independent rotation” in bone properties keeps its angle while the parent rotates.|骨骼属性中的“独立旋转”会在父级旋转时保持自身角度。
Draw bones in order: shoulder → forearm → hand.|按顺序绘制骨骼：肩 → 前臂 → 手。
What are Mesh and Warp|什么是网格和网格变形
Two ways to bend an image|弯曲图像的两种方式
Select a layer|选择图层
Tap a layer on the canvas or in the layer list. Warp works with images, text and PSD layers.|在画布或图层列表中点按图层。网格变形适用于图片、文本和 PSD 图层。
Turn on Warp|开启网格变形
Scroll down the left panel and choose “Warp”. A grid of 16 points appears on the layer.|向下滚动左侧面板并选择“网格变形”。图层上会出现 16 个点的网格。
left panel, last tool|左侧面板，最后一个工具
Bend by the points|拖动点来弯曲
Drag any point: the image bends smoothly. This is how squash and stretch are made.|拖动任意点：图像会平滑弯曲。挤压和拉伸就是这样做的。
“Reset” in the floating panel removes the deformation.|浮动面板中的“重置”可移除变形。
Choose the FX mode|选择 FX 模式
FX off: an edit changes the base shape. FX on: an edit is written as a key on the current frame.|FX 关闭：编辑改变基础形状。FX 开启：编辑作为当前帧的关键帧写入。
top bar and timeline|顶部栏和时间轴
Mesh: a triangle grid|网格：三角网格
Switch to “Mesh” mode, select a layer and tap “Generate” (or “By outline”). Drag vertices, cut with the “Cut” tool, nudge softly with “Smudge”.|切换到“网格”模式，选择图层并点按“生成”（或“按轮廓”）。拖动顶点，用“剪切”工具切割，用“涂抹”轻轻推动。
Bind the mesh to bones|将网格绑定到骨骼
Create bones, then tap “Bones” in the mesh panel: vertices will move by bone weights instead of the whole layer.|创建骨骼，然后在网格面板点按“骨骼”：顶点会按骨骼权重移动，而不是整个图层移动。
Tapping “Bones” again removes the binding.|再次点按“骨骼”可移除绑定。
Perspective, Turbulent, Liquify|透视、湍流、液化
“Perspective” tilts a layer by 4 corners. “Effects → Turbulent Displace” adds waviness and Line Boil. “Liquify” pushes the image's pixels with a finger.|“透视”通过 4 个角倾斜图层。“效果 → 湍流置换”添加波动和线条抖动。“液化”用手指推动图像像素。
Set the shape with FX off first, then animate.|先在 FX 关闭时设置形状，再制作动画。
Layers and groups|图层和组
Dragging, swipes, multi-select|拖动、滑动、多选
Open the layer list|打开图层列表
Right panel, “Layers” tab.|右侧面板，“图层”标签页。
Move a layer into a group|把图层移入组
Press and hold a layer row and drag it onto a group: the layer becomes its child. Drag it onto a root layer: it leaves the group.|按住图层行并拖到组上：图层成为它的子级。拖到根图层上：图层离开组。
Swipes on a layer|图层上的滑动
A left swipe opens the layer menu, a right swipe turns on multi-select.|向左滑动打开图层菜单，向右滑动开启多选。
swipe right on a layer|在图层上向右滑动
Images and text cannot be put into PSD groups.|图片和文本不能放进 PSD 组。
Lip-sync: symbol, markers, time|口型同步：元件、标记、时间
The mouth speaks to the audio|嘴巴随音频说话
Draw the mouth shapes|画出口型
Turn on “Brush” and tap “New layer” in the drawing bar: each mouth shape (A, O, M, Rest...) is drawn on its own layer.|开启“画笔”并在绘画栏点按“新建图层”：每个口型（A、O、M、Rest...）画在单独的图层上。
brush bar on the canvas|画布上的画笔栏
Select the layers and create a symbol|选择图层并创建元件
Enter multi-select, mark the layers, press and hold a layer row and choose “Create symbol”. In the dialog choose “Layers as frames”: each layer becomes a frame of the symbol with a marker named after the layer.|进入多选，勾选图层，按住图层行并选择“创建元件”。在对话框中选择“图层作为帧”：每个图层成为元件的一帧，并带有以图层命名的标记。
icon above the layer list|图层列表上方的图标
“Layers stacked” keeps everything visible at once - for a compound character, not for lip-sync.|“图层叠放”让所有内容同时可见——适合复合角色，不适合口型同步。
Check the markers|检查标记
Double-tap a symbol (or “Edit symbol” in the layer menu) to open it. The “Markers” button at the top names the current frame (Rest, AI, E, O, U, MBF, L, W or your own). “◀ Back to main scene” returns.|双击元件（或图层菜单中的“编辑元件”）将其打开。顶部的“标记”按钮为当前帧命名（Rest、AI、E、O、U、MBF、L、W 或自定义）。“◀ 返回主场景”返回。
the “◀ Back to main scene” bar above the canvas|画布上方的“◀ 返回主场景”栏
Add audio|添加音频
“＋” → Audio. The project extends to the end of the sound by itself. The waveform shows on the audio bar; dragging the playhead along the ruler plays a short snippet - that is how you find each phoneme by ear.|“＋” → 音频。项目会自动延长到声音结尾。波形显示在音频条上；沿标尺拖动播放头会播放一小段——这样就能凭耳朵找到每个音素。
“＋” menu above the layer list|图层列表上方的“＋”菜单
Pick a marker on a frame|在帧上选择标记
Select the symbol on the main scene: in “Properties → Time” tap “Pick marker”. A floating panel with pictures opens: move it where convenient, hide it to the edge or close it with the cross. Stop the playhead on a sound and tap the right mouth.|在主场景选择元件：在“属性 → 时间”中点按“选择标记”。会打开带图片的浮动面板：把它移到方便的位置、收到边缘或用叉号关闭。把播放头停在某个声音上，点按正确的口型。
the “Properties” tab of the symbol|元件的“属性”标签页
The active marker has a purple frame.|当前标记带紫色边框。
Hold: instant switching|保持：即时切换
Each tap on a marker sets a Hold time key: the mouth does not scrub, it instantly becomes the chosen one and stays until the next key. Keys show as purple ticks on the symbol bar. The “key” icon sets a key with the current value manually.|每次点按标记都会设置一个保持时间关键帧：嘴巴不会过渡，而是立即变为所选口型并保持到下一个关键帧。关键帧在元件条上显示为紫色刻度。“关键帧”图标可用当前值手动设置关键帧。
Keys can be deleted (the “Remove key” button on the current frame) or all cleared: the symbol loops again.|关键帧可以删除（当前帧上的“删除关键帧”按钮），也可以全部清除：元件重新循环播放。
Timeline: keys, stagger, markers|时间轴：关键帧、错开、标记
Working with time quickly|快速处理时间
Turn on selection, box the keys, drag: they move together.|开启选择，框选关键帧并拖动：它们会一起移动。
Key selection|选择关键帧
second row of the timeline|时间轴第二行
Delete keys|删除关键帧
Select several layers and tap “Stagger”: the clips line up back to back: the end of one is the start of the next.|选择多个图层并点按“错开”：片段首尾相接排列：一个的结尾就是下一个的开头。
Select several layers and tap “Stagger”: the clips line up back to back.|选择多个图层并点按“错开”：片段首尾相接排列。
Panel size|面板大小
Drag the gray handle above the timeline up or down. Eject collapses the timeline.|上下拖动时间轴上方的灰色手柄。弹出按钮可折叠时间轴。
Collapse|折叠
A two-finger pinch on the timeline changes the time scale.|在时间轴上双指捏合可改变时间比例。
Walk through in the editor: buttons are highlighted|在编辑器中演示：按钮会被高亮
Tips|小贴士
Where: {}|位置：{}
Saved to the gallery|已保存到图库
Threshold|阈值
Expand|扩展
Gap|间隙
Oval|椭圆
Wand|魔棒
Invert|反选
Pen|钢笔
Remove point|删除点
Fill: tap a closed area (threshold, expand and gap are in the bar above the canvas)|填充：点按一个封闭区域（阈值、扩展和间隙在画布上方的栏中）
Selection: outline an area or tap with the wand; drag inside the selection to move it|选区：圈出区域或用魔棒点按；在选区内拖动可移动它
Smudge: drag across the drawing of an image layer|涂抹：在图片图层的绘画上拖动
Pen: tap to place points on a vector layer, “Done” finishes the outline, tapping the first point closes it|钢笔：在矢量图层上点按放置点，“完成”结束轮廓，点按第一个点会闭合轮廓
The tool works on an image layer: select one or create a “New layer”|此工具适用于图片图层：请选择一个或创建“新建图层”
The layer is getting ready, try again|图层正在准备，请重试
Nothing to fill here: the area is already this color or the tap hit a line|这里没有可填充的内容：区域已是此颜色，或点到了线条上
The selection is empty|选区为空
The pen draws on a vector layer: “＋” → “Vector”, then choose “Path” again|钢笔在矢量图层上绘制：“＋”→“矢量”，然后再次选择“路径”
An outline needs at least two points|轮廓至少需要两个点
Outline closed|轮廓已闭合
Outline added|已添加轮廓
Animation|动画
Search|搜索
Sort|排序
By date|按日期
By name|按名称
By size|按大小
No projects yet|还没有项目
Clear cache and unused files|清除缓存和未使用的文件
Delete folder|删除文件夹
Move to folder|移到文件夹
No folder|无文件夹
No folders yet: create one with the button at the top.|还没有文件夹：用顶部的按钮创建一个。
Backup .tsproj|备份 .tsproj
PNG sequence (ZIP)|PNG 序列（ZIP）
Audio only (WAV)|仅音频（WAV）
Layered PSD of the current frame: layers and groups are kept, blend modes too. Text, video, symbols and vector go as raster; layer opacity is baked into pixels.|当前帧的分层 PSD：保留图层和组，也保留混合模式。文本、视频、元件和矢量以栅格形式导出；图层不透明度烘焙到像素中。
All project tracks are mixed into one WAV (stereo 44.1 kHz) for the whole project duration.|项目所有音轨在整个项目时长内混合成一个 WAV（立体声 44.1 kHz）。
A backup of the project with all its files. It can be imported on the projects screen.|包含所有文件的项目备份。可以在项目屏幕导入。
Each frame is a PNG with a transparent background, all in one ZIP. For video with alpha, choose “MOV (alpha)”.|每一帧是一张透明背景的 PNG，全部打包在一个 ZIP 中。需要带透明通道的视频时，请选择“MOV（alpha）”。
Crop canvas|裁剪画布
Resize canvas|调整画布大小
Keep proportions|保持比例
Allowed from 64 to 4096 px. This cannot be undone with Undo.|允许 64 到 4096 像素。此操作无法撤销。
Resize scales layers with the canvas, Crop keeps the chosen frame. These actions cannot be undone with Undo.|调整大小会随画布缩放图层，裁剪会保留所选画面。这些操作无法撤销。
Backup .tsproj saved|备份 .tsproj 已保存
Could not save the backup|无法保存备份
Project imported|项目已导入
The file does not look like a VibeToon backup (.tsproj)|该文件看起来不是 VibeToon 备份（.tsproj）
Now: {} × {} px|当前：{} × {} 像素
Step (Hold)|阶梯（保持）
Stretch ×2|拉伸 ×2
Compress ÷2|压缩 ÷2
Reverse|倒放
Transform Layer (null)|变换图层（空对象）
Depth (parallax)|深度（视差）
To new layer|到新图层
Delete node|删除节点
Delete primitive|删除图元
Selection moved to layer “{}”: you can now bind it to a bone|选区已移到图层“{}”：现在可以把它绑定到骨骼
“To new layer” works on an image layer (not a PSD layer)|“到新图层”适用于图片图层（不是 PSD 图层）
Tap a primitive's node first|请先点按图元的节点
Keys reversed: {}|关键帧已反转：{}
Keys changed: {}|关键帧已更改：{}
Left|左
Center|居中
Right|右
Line spacing|行距
Letter spacing|字距
Volume|音量
Set key|设置关键帧
Key set|关键帧已设置
Keys: {}. Volume changes linearly between keys; it holds before the first and after the last. Works in playback, ruler scrubbing and WAV. MP4 has no audio yet.|关键帧：{}。音量在关键帧之间线性变化；第一个之前和最后一个之后保持不变。适用于播放、标尺拖动和 WAV。MP4 暂无音频。
Undo (with Ctrl)|撤销（配合 Ctrl）
Redo (with Ctrl)|重做（配合 Ctrl）
Play / pause|播放 / 暂停
Deselect tool|取消选择工具
Brush smaller|画笔变小
Brush bigger|画笔变大
Press the new key on the keyboard|按下键盘上的新按键
A physical keyboard is required. Undo and redo work with Ctrl.|需要实体键盘。撤销和重做配合 Ctrl 使用。
General|常规
Tools|工具
Display|显示
Gestures|手势
Keyboard|键盘
Backup|备份
Project Info|项目信息
Flip Canvas Horizontally|水平翻转画布
Flip Canvas Vertically|垂直翻转画布
Play Audio While Scrubbing|拖动时播放音频
Follow Camera|跟随摄像机
Reset Frame After Pause|暂停后重置帧
Vector Workflow|矢量工作流
Auto-Add Keys|自动添加关键帧
Layer Pivot Editing|编辑图层轴心
Temporary Pivots|临时轴心
Show Motion Path|显示运动路径
Quick Selection|快速选择
Auto Pixel Edit Mode|自动像素编辑模式
Manually Close Selections|手动闭合选区
Cursor Enabled|启用光标
Cursor Hover Preview|光标悬停预览
Only Erase/Smudge Selected Path Layers|仅擦除/涂抹所选路径图层
Import Images as Symbols|将图片导入为元件
Insert Images into Existing Drawing|将图片插入现有绘画
PSD Import Mode: layers as in the file|PSD 导入模式：按文件中的图层
Resolution Limit|分辨率上限
Import Layer Locked States|导入图层锁定状态
Import Text as Pixel Layer|将文本导入为像素图层
Left Handed|左手模式
Show Grid|显示网格
Show Symbol Context|显示元件上下文
Symbol Context Opacity|元件上下文不透明度
Checker Pattern in Thumbnails|缩略图中的棋盘格
Selection Mask Visibility|选区蒙版可见性
Bones Colors|骨骼颜色
Finger Drawing|手指绘画
Rotate Canvas 2 Fingers|双指旋转画布
Pinch to Refocus|捏合重新聚焦
Double Tap & Drag for Multi-select|双击并拖动进行多选
Select Layers on Canvas|在画布上选择图层
Touch Detection|触控检测
2 Finger Tap Undo|双指点按撤销
3 Finger Tap Redo|三指点按重做
Color Picker (Long Press)|取色器（长按）
Shape Assist|形状辅助
Import Backup|导入备份
Manual Backup|手动备份
My projects|我的项目
Layer has no animation: edits apply to all frames. To animate, add a key with the ◎ button on the timeline|图层没有动画：编辑应用于所有帧。要制作动画，请用时间轴上的 ◎ 按钮添加关键帧
Press Back again to return to the projects list|再按一次返回键回到项目列表
First lasso visible layers|请先套选可见图层
Select visible layers to bind to a bone|选择要绑定到骨骼的可见图层
Marker|马克笔
Airbrush|喷枪
Pencil|铅笔
Fine Screentone|细网点
Square Marker|方头马克笔
Ink Pen|墨水笔
Dense Marker|浓马克笔
Coarse Screentone|粗网点
Pixel Brush|像素画笔
Soft Brush|柔边画笔
Horizontal Hatching|水平排线
Vertical Hatching|垂直排线
Hard Eraser|硬橡皮擦
Soft Eraser|软橡皮擦
Square Eraser|方形橡皮擦
Heart|心形
Star|星形
Square|正方形
Triangle|三角形
Arrow|箭头
Speech Bubble|对话气泡
Shape: Circle|形状：圆形
Shape: Heart|形状：心形
Shape: Star|形状：星形
Shape: Square|形状：正方形
Shape: Triangle|形状：三角形
Shape: Arrow|形状：箭头
Shape: Speech Bubble|形状：对话气泡
Coming soon|即将推出
Unavailable settings are marked as coming soon.|不可用的设置标记为即将推出。
Start with the tutorial project|从教程项目开始
Ready-made shapes and hints help you learn the editor.|现成的形状和提示帮助你学习编辑器。
Start tutorial|开始教程
Could not create the tutorial project|无法创建教程项目
The interface language changes immediately.|界面语言会立即切换。
Shape “Circle” added|已添加形状“圆形”
Shape “Circle” added to the vector layer|形状“圆形”已添加到矢量图层
Shape “Square” added|已添加形状“正方形”
Shape “Square” added to the vector layer|形状“正方形”已添加到矢量图层
Shape “Triangle” added|已添加形状“三角形”
Shape “Triangle” added to the vector layer|形状“三角形”已添加到矢量图层
Shape “Star” added|已添加形状“星形”
Shape “Star” added to the vector layer|形状“星形”已添加到矢量图层
Shape “Arrow” added|已添加形状“箭头”
Shape “Arrow” added to the vector layer|形状“箭头”已添加到矢量图层
Shape “Heart” added|已添加形状“心形”
Shape “Heart” added to the vector layer|形状“心形”已添加到矢量图层
Shape “Speech Bubble” added|已添加形状“对话气泡”
Shape “Speech Bubble” added to the vector layer|形状“对话气泡”已添加到矢量图层
Cells across the canvas width|画布宽度上的格数
Chroma Key|色度键
Tolerance|容差
Softness|柔和度
Exposure (EV)|曝光（EV）
Hue, °|色相，°
Amount|数量
Gaussian Blur|高斯模糊
Radius|半径
Zoom Blur|缩放模糊
Motion Blur|运动模糊
Length|长度
Angle, °|角度，°
Pixelate|像素化
Pixel Size|像素大小
Tiles|平铺
Repeats|重复次数
Mirror|镜像
Mode (0 horizontal, 1 vertical, 2 both)|模式（0 水平，1 垂直，2 双向）
Wave|波浪
Amplitude|振幅
Wavelength|波长
Direction (0 / 1)|方向（0 / 1）
Glow|发光
Drop Shadow|投影
Offset X|偏移 X
Offset Y|偏移 Y
Blur|模糊
Opacity|不透明度
Vignette|暗角
Noise|噪点
Grain Size|颗粒大小
Frequency, 1/s|频率，1/秒
RGB Split / Glitch|RGB 分离 / 故障
Shift X|位移 X
Shift Y|位移 Y
Glitch, px|故障，像素
Glitch Frequency, 1/s|故障频率，1/秒
Pulse|脉冲
Scale ±|缩放 ±
Frequency, Hz|频率，Hz
Opacity ±|不透明度 ±
Center X|中心 X
Center Y|中心 Y
Displacement Map|置换贴图
Strength, px|强度，像素
Map Scale, px|贴图比例，像素
Rotation|旋转
Speed, °/s|速度，°/秒
Noise and Motion|噪点和运动
Stylize|风格化
Distortion|扭曲
Added: {}. Project extended to the end of the audio|已添加：{}。项目已延长到音频结尾
Added: {}. Project extended to its maximum duration; the end of the audio does not fit|已添加：{}。项目已延长到最大时长；音频结尾放不下
Clips split: {}|已拆分片段：{}
Place the playhead inside every selected layer’s clip|请把播放头放在每个所选图层的片段内
Your first project in 6 steps|6 步完成第一个项目
Try the test PSD|试试测试 PSD
Actions menu|操作菜单
actions menu|操作菜单
The menu is open and Test PSD is highlighted. Tap it yourself to experiment, or close the menu and continue with other tutorials. Loading it replaces the current PSD and its animation.|菜单已打开，“测试 PSD”已高亮。可以自己点按它试一试，也可以关闭菜单继续其他教程。加载它会替换当前的 PSD 及其动画。
Camera: Pan and Zoom|摄像机：平移和缩放
Move and zoom the frame|移动和缩放画面
Add a camera|添加摄像机
Choose “Camera (Pan & Zoom)” in the Actions menu. The camera is a separate layer; its position and scale can be animated with keys.|在操作菜单中选择“摄像机（平移和缩放）”。摄像机是一个单独的图层；它的位置和缩放可以用关键帧制作动画。
Set up motion|设置运动
Select the camera, change X, Y or Scale in Properties, and add keys on the timeline. Moving the view with fingers without a selection does not change the export.|选择摄像机，在属性中改变 X、Y 或缩放，并在时间轴上添加关键帧。未选中时用手指移动视图不会改变导出结果。
Timeline magnet|时间轴磁吸
Playhead snapping|播放头吸附
Enable snapping|开启吸附
Tap “Magnet” on the timeline. The playhead snaps to keys, markers and clip edges when dragged.|点按时间轴上的“磁吸”。拖动时播放头会吸附到关键帧、标记和片段边缘。
timeline bar|时间轴栏
Disable snapping|关闭吸附
Tap the button again to move the playhead freely.|再次点按按钮即可自由移动播放头。
Feature coming soon|功能即将推出
Current status|当前状态
The “Transform hierarchy” timeline button is not implemented yet. Use available groups and layer links for grouping.|时间轴的“变换层级”按钮尚未实现。请使用现有的组和图层链接来分组。
Keys and motion path|关键帧和运动路径
Keys are available; motion path is coming soon|关键帧可用；运动路径即将推出
Select a layer and add keys on different frames using Add Key. Select keys on the timeline to move them.|选择图层，用“添加关键帧”在不同帧上添加关键帧。在时间轴上选择关键帧可移动它们。
The “Key mode” button and motion path display are not implemented yet.|“关键帧模式”按钮和运动路径显示尚未实现。
Button coming soon|按钮即将推出
The “Extend” button is not implemented yet. You can change clip boundaries by dragging their edges on the timeline.|“延长”按钮尚未实现。可以在时间轴上拖动片段边缘来改变片段范围。
Preparing audio…|正在准备音频…
Audio preparation timed out|音频准备超时
Could not prepare audio|无法准备音频
Could not prepare the audio waveform|无法准备音频波形
The waveform did not appear on the timeline: open the track; the imported file was saved|波形没有出现在时间轴上：请打开音轨；导入的文件已保存
Automatic transform keys are unavailable when the clip is retimed|片段重定时后无法使用自动变换关键帧
Automatic keys are unavailable for this effect parameter|此效果参数无法使用自动关键帧
Layers, bones in animation mode, and effects; retiming and deformers are not supported|图层、动画模式下的骨骼和效果；不支持重定时和变形器
Brush and eraser: turning this off limits drawing to a stylus; other raster tools are unchanged|画笔和橡皮擦：关闭后只能用触控笔绘画；其他栅格工具不变
Brush and deformer cursor during touch|触摸时的画笔和变形器光标
Select layers by tapping the canvas; bones and the Color Picker are unaffected|点按画布选择图层；骨骼和取色器不受影响
Pen preview over the selected raster layer; requires device hover support|在所选栅格图层上显示笔的预览；需要设备支持悬停
Hold still in Transform mode; disabled while drawing or deforming|在变换模式下保持不动；绘画或变形时禁用
Double-tap to reset the canvas view|双击重置画布视图
Double-tap the focus button in the top bar; pinch gestures are unchanged|双击顶部栏的聚焦按钮；捏合手势不变
During playback, centers the selected layer or bone; export is unchanged|播放时将所选图层或骨骼居中；导出不变
Root layer or bone only: no parent, project camera or retiming; not exported|仅根图层或骨骼：无父级、项目摄像机或重定时；不导出
For raster lasso: return the end to the marked start before releasing; other selection methods are unchanged|栅格套索：松开前让终点回到标记的起点；其他选择方式不变
Lasso is not closed: return the end to the start and release|套索未闭合：让终点回到起点再松开
For raster lasso: close at the start or continue from the end; other selection methods are unchanged|栅格套索：在起点闭合或从终点继续；其他选择方式不变
Continue from the end or tap the start; cancel from the tool panel|从终点继续或点按起点；可在工具面板中取消
Contour is too long; start again|轮廓太长；请重新开始
Cancel contour|取消轮廓
Transform: double-tap and drag selects visible unlocked layers by their center; bones excluded|变换：双击并拖动会按中心选择可见的未锁定图层；不包括骨骼
No available layers inside the marquee|选框内没有可用图层
Selected layers: {}|已选图层：{}
Palm rejection: finger touches are ignored during pen contact and for 1.2 seconds afterward; hovering does not block touch|防误触：笔接触期间及之后 1.2 秒内忽略手指触摸；悬停不阻止触摸
Partial: straight lines with the raster brush after holding and releasing; ovals and rectangles are in development|部分支持：栅格画笔按住并松开后识别直线；椭圆和矩形开发中
Cut to new layer|剪切到新图层
Copy to new layer|复制到新图层
Preparing selection|正在准备选区
Creating layer, please wait|正在创建图层，请稍候
Only root PNG layers without animation, transforms, effects or groups are supported for now|目前只支持无动画、变换、效果或组的根 PNG 图层
Could not read layer pixels|无法读取图层像素
The layer size changed; make the selection again|图层大小已改变；请重新选择
The selection is empty or the layer is too large|选区为空或图层太大
Could not save the selection|无法保存选区
The layer changed; try again|图层已改变；请重试
Selection cut to a new layer|选区已剪切到新图层
Selection copied to a new layer|选区已复制到新图层
Shared curve|共享曲线
Fragment moved to a separate layer without clipping|片段已移到单独的图层，无剪贴
A key already exists at the destination; move cancelled|目标位置已有关键帧；移动已取消
part|部分
Moving beyond the layer bounds is not supported yet; pixels were not changed|暂不支持移出图层边界；像素未改变
Partial: raster brush lines, ovals and rectangles after holding and releasing; no preview|部分支持：栅格画笔按住并松开后识别直线、椭圆和矩形；无预览
GL did not respond; restore was cancelled without changes|GL 无响应；恢复已取消，未作更改
Move exceeds the safe size or memory limit; pixels were not changed|移动超出安全尺寸或内存限制；像素未改变
Could not safely restore the texture; saving is paused|无法安全恢复纹理；保存已暂停
Could not save the drawing; the project was not saved|无法保存绘画；项目未保存
Could not save the project; try saving again|无法保存项目；请再次尝试保存
Select a raster layer|请选择栅格图层
This layer type is not supported yet|暂不支持此图层类型
The layer must be visible and outside a group|图层必须可见且不在组内
Layer properties are not supported for this operation yet|此操作暂不支持图层属性
Linked layers are not supported yet|暂不支持链接的图层
A layer with a modified clip is not supported yet|暂不支持片段已修改的图层
A layer with animation keys is not supported yet|暂不支持带动画关键帧的图层
Layer transforms are not supported yet|暂不支持图层变换
Layer deformation is not supported yet|暂不支持图层变形
Layer effects are not supported yet|暂不支持图层效果
Clipping layers in the project are not supported yet|暂不支持项目中的剪贴图层
Select one PNG layer|请选择一个 PNG 图层
Not enough memory for the move; pixels were not changed|内存不足，无法移动；像素未改变
The result exceeds 2048 pixels or the selection is invalid; pixels were not changed|结果超过 2048 像素或选区无效；像素未改变
Moving beyond the layer requires PNG; GIF and other formats are not supported yet|移出图层需要 PNG；暂不支持 GIF 和其他格式
Cannot move: 2048 pixel limit or insufficient memory; pixels were not changed|无法移动：2048 像素限制或内存不足；像素未改变
Separating requires PNG; GIF and other formats are not supported yet|分离需要 PNG；暂不支持 GIF 和其他格式
Please wait for the current operation to finish|请等待当前操作完成
Stop playback before separating the selection|分离选区前请停止播放
Close or cancel the lasso outline first|请先闭合或取消套索轮廓
Select an area first|请先选择一个区域
Not enough memory to separate the selection; pixels were not changed|内存不足，无法分离选区；像素未改变
Could not load the new layer; pixels were not changed|无法加载新图层；像素未改变
Could not separate the selection; pixels were not changed|无法分离选区；像素未改变
Cannot safely preserve layer scale; pixels were not changed|无法安全保持图层缩放；像素未改变
Keys would collide; operation cancelled|关键帧会冲突；操作已取消
The layer and its groups must be visible and unlocked; PSD groups are not supported yet|图层及其所在组必须可见且未锁定；暂不支持 PSD 组
Perspective for groups: coming soon|组的透视：即将推出
Warp for groups: coming soon|组的网格变形：即将推出
Grid 4×4 · density: coming soon|网格 4×4 · 密度：即将推出
Stop playback before editing group effects|编辑组效果前请停止播放
Group effects with auto-key are not supported yet|暂不支持带自动关键帧的组效果
Group effects unavailable: check matching effect chains, keys, clipping and locks|组效果不可用：请检查效果链、关键帧、剪贴和锁定是否一致
Group: chains differ or layers, keys, clipping or locks are unsupported|组：效果链不同，或图层、关键帧、剪贴或锁定不受支持
Group: static effects apply to all nested layers; auto-key is not supported yet|组：静态效果应用于所有嵌套图层；暂不支持自动关键帧
Group: effect keys are created on child layers; no group diamond yet|组：效果关键帧创建在子图层上；暂无组菱形
Key effects on child layers|在子图层上设置效果关键帧
Cannot key group effects: check effects and matching tracks|无法为组效果设置关键帧：请检查效果和对应轨道
Effect keys added to child layers|效果关键帧已添加到子图层
Cannot move group keys: no key, boundary or frame collision|无法移动组关键帧：没有关键帧、到达边界或帧冲突
No matching group effect keys on this frame|此帧上没有对应的组效果关键帧
Key −1|关键帧 −1
Key +1|关键帧 +1
Groups|组
Drag clip edges on the timeline to change its bounds. The Split button cuts the clip at the current frame.|在时间轴上拖动片段边缘可改变其范围。“拆分”按钮在当前帧切开片段。
Clip bounds on the timeline|时间轴上的片段范围
Clip edges|片段边缘
Drag the yellow marker on the canvas; Pivot to Center puts the point in the middle of the frame. The pivot is saved in the project and used in export.|在画布上拖动黄色标记；“轴心居中”把点放到画面中间。轴心保存在项目中并用于导出。
Select layers and group them. The group rotates and scales around its pivot point.|选择图层并编组。组围绕其轴心旋转和缩放。
Motion path|运动路径
Turn on Show Motion Path in settings: the layer pivot path is drawn on the canvas. The path is not exported.|在设置中开启“显示运动路径”：画布上会绘制图层轴心的路径。路径不会导出。
Parent button in the inspector: the layer follows the parent's move, rotation and scale.|检查器中的父级按钮：图层跟随父级的移动、旋转和缩放。
Pivot point|轴心
Links|链接
Groups, links and pivots|组、链接和轴心
Compatible video export|兼容的视频导出
Form markers|形态标记
Hold (instant)|保持（即时）
Hold is an instant form change. Smooth/Linear play the symbol frames between two keys along a curve.|保持是即时的形态切换。平滑/线性会沿曲线播放两个关键帧之间的元件帧。
In the project|在项目中
Frame build time (UI) and draw time (GL), share of slow frames, off-screen layers and effect passes|帧构建时间（UI）和绘制时间（GL）、慢帧比例、屏幕外图层和效果通道
Time keys pasted: {}|已粘贴时间关键帧：{}
Markers pasted: {}|已粘贴标记：{}
The duplicate does not fit in the duration|副本超出时长，放不下
Keys: {}. A new key from a marker is Hold: the symbol instantly switches to that form and holds it until the next key. Without keys the symbol stays on its first frame.|关键帧：{}。由标记新建的关键帧为保持：元件会立即切换到该形态并保持到下一个关键帧。没有关键帧时元件停在第一帧。
Time keys not pasted: out of range or the symbol was deleted|时间关键帧未粘贴：超出范围或元件已删除
Markers deleted: {}|已删除标记：{}
Markers: {}|标记：{}
No markers selected|未选择标记
Markers unchanged: the frame is taken or outside the symbol|标记未改变：该帧已被占用或在元件之外
Markers mirrored|标记已镜像
Markers duplicated: {}|已复制标记：{}
Metrics: scrub or press Play|性能指标：拖动时间轴或按播放
No time key on this frame: pick a marker first|此帧没有时间关键帧：请先选择标记
Performance HUD|性能 HUD
Transition to the next key: {}|到下一个关键帧的过渡：{}
Transition: {} (keys: {})|过渡：{}（关键帧：{}）
Transition:|过渡：
Empty for now: imported pictures and layer drawings will appear here|暂时为空：导入的图片和图层绘画会显示在这里
A symbol without keys holds its first frame (Hold)|没有关键帧的元件保持第一帧（保持）
A symbol without keys loops its own animation|没有关键帧的元件循环播放自身动画
Markers copied: {}|已复制标记：{}
Hidden service files (thumbnail cache, Liquify, animation frames): {}|隐藏的服务文件（缩略图缓存、液化、动画帧）：{}
Hide files of deleted layers ({})|隐藏已删除图层的文件（{}）
Files of deleted layers ({})|已删除图层的文件（{}）
Loop without keys (inner animation repeats)|无关键帧时循环（内部动画重复）
frame 1 (Hold)|第 1 帧（保持）
looping|循环
Frame (UI): avg {} / p95 {} ms · GL: {} ms · slow {}% · layers {}, off-screen {} · FX scissored {}, passes {}, cached {} · groups cached {} · drawings cached {}%|帧（UI）：平均 {} / p95 {} ms · GL：{} ms · 慢帧 {}% · 图层 {}，屏幕外 {} · FX 裁剪 {}，通道 {}，缓存 {} · 组缓存 {} · 绘画缓存 {}%
“{}” from frame {} (Hold)|“{}”从第 {} 帧开始（保持）
Markers not moved: layer “{}” already has another drawing on the target frame|标记未移动：图层“{}”在目标帧上已有另一张绘画
Markers mirrored: their forms swapped places with them|标记已镜像：形态随之交换了位置
Could not draw symbol “{}”: the previous picture is kept, retrying on the next frame|无法绘制元件“{}”：保留上一张画面，下一帧重试
No keys in the selection: select keys with a marquee (selection button on the timeline)|选区中没有关键帧：用选框选择关键帧（时间轴上的选择按钮）
No time key picks the selected forms yet: pick a marker in the symbol panel on the stage|还没有时间关键帧选择所选形态：请在舞台上的元件面板中选择标记
The curve applies to layer keys; symbol time key transitions are set with the “Transition” buttons|曲线作用于图层关键帧；元件时间关键帧的过渡用“过渡”按钮设置
More instances of this symbol at the same spot: {}. Each shows its own form - delete or hide the extra one, otherwise two forms are visible at once.|同一位置还有此元件的其他实例：{}。每个实例显示自己的形态——请删除或隐藏多余的，否则会同时看到两个形态。
Not enough GPU memory for all symbol forms: some forms appear with a delay|GPU 内存不足以容纳所有元件形态：部分形态会延迟出现
Shared curve: symbol time keys|共享曲线：元件时间关键帧
Shared transition: {} (keys: {})|共享过渡：{}（关键帧：{}）
Transition from each selected key to the next. Between different forms the symbol always switches sharply (Hold) - intermediate forms are never shown.|从每个所选关键帧到下一个关键帧的过渡。不同形态之间元件总是硬切换（保持）——永远不会显示中间形态。
Stretch Axis|拉伸轴
Swing|摆动
Scale|缩放
Angle 1, °|角度 1，°
Angle 2, °|角度 2，°
Starting Phase|起始相位
Sine|正弦
Sawtooth|锯齿
Spin, Swing and Stretch Axis for a group are in development: turn the group into a symbol - its instance swings and stretches as a whole|组的旋转、摆动和拉伸轴正在开发中：把组转换成元件——它的实例会整体摆动和拉伸
Stop playback: a time key is placed on the paused frame|请停止播放：时间关键帧会放在暂停的帧上
Imported as symbol “Symbol {}”: double-tap opens editing|已导入为元件“元件 {}”：双击打开编辑
Inserted from the library: {}|已从素材库插入：{}
Group bounds are already saved|组边界已保存
Group bounds saved: now tap “Enable for group”|组边界已保存：现在点按“为组启用”
Smudge works only on selected path layers: select a vector layer|涂抹只适用于所选路径图层：请选择矢量图层
Pivot to center|轴心居中
Default pivot|默认轴心
Image as symbol|图片作为元件
Rotate canvas by 90°|画布旋转 90°
Reset canvas rotation (0°)|重置画布旋转（0°）
Color/width|颜色/宽度
On a vector layer the brush draws primitives (path, line, rectangle, ellipse); on a raster layer - pixels|在矢量图层上画笔绘制图元（路径、直线、矩形、椭圆）；在栅格图层上绘制像素
Picking the brush/eraser selects or creates a layer automatically|选择画笔/橡皮擦时会自动选择或创建图层
Eraser and smudge work only on selected path layers|橡皮擦和涂抹只适用于所选路径图层
The pivot applies only while dragging and is not saved|轴心只在拖动时生效，不会保存
Two-finger rotation after 8°, snaps to 0/90/180/270°; view only, export is unchanged|双指旋转超过 8° 后生效，吸附到 0/90/180/270°；仅影响视图，导出不变
Drag the layer pivot on the canvas; “Pivot to center” is in the inspector|在画布上拖动图层轴心；“轴心居中”在检查器中
Bone keys: {}|骨骼关键帧：{}
Selected key: {}|所选关键帧：{}
No key selected: tap a ◆ on the timeline|未选择关键帧：点按时间轴上的 ◆
◀ Previous key|◀ 上一个关键帧
◆ Add key|◆ 添加关键帧
Next key ▶|下一个关键帧 ▶
◇ Delete key|◇ 删除关键帧
Transition to the next key|到下一个关键帧的过渡
Graph…|曲线图…
This frame already has a bone key|此帧已有骨骼关键帧
Select a bone key on the timeline|请在时间轴上选择骨骼关键帧
No bone keys in this direction|此方向没有骨骼关键帧
Group: Spin, Swing and Stretch Axis work on the group itself; other effects are unavailable - the chains differ or there are unsupported layers, keys, clipping or locks|组：旋转、摆动和拉伸轴作用于组本身；其他效果不可用——效果链不同，或有不受支持的图层、关键帧、剪贴或锁定
Group: Spin, Swing and Stretch Axis apply to the group itself (around its pivot, keys on the group row); other effects go to the nested layers|组：旋转、摆动和拉伸轴作用于组本身（围绕其轴心，关键帧在组行上）；其他效果作用于嵌套图层
✕ Deselect|✕ 取消选择
Bone name|骨骼名称
For example: Forearm|例如：前臂
Rename bone|重命名骨骼
Scenes|场景
Scene|场景
Outside scenes|场景之外
Scenes split the shared timeline into parts: jump, Play and export per scene. Deleting a scene keeps its frames and keys.|场景把共享时间轴分成几部分：按场景跳转、播放和导出。删除场景会保留它的帧和关键帧。
No scenes yet: “+ New scene” turns the current timeline into the first scene.|还没有场景：“+ 新场景”会把当前时间轴变成第一个场景。
Scene name|场景名称
{} – {} · {} frames|{} – {} · {} 帧
Rename scene|重命名场景
Delete scene|删除场景
+ New scene|+ 新场景
Split at playhead|在播放头处拆分
◀ Previous|◀ 上一个
Next ▶|下一个 ▶
Play only the current scene|仅播放当前场景
Export only the current scene|仅导出当前场景
Only scene|仅场景
Too many scenes|场景太多
The project has reached its maximum length|项目已达到最大长度
Scene added at the end of the timeline|已在时间轴末尾添加场景
Put the playhead inside a scene, not on its first frame|请把播放头放在场景内，不要放在第一帧
Scene split at the playhead|场景已在播放头处拆分
Scene deleted, its frames stay on the timeline|场景已删除，它的帧保留在时间轴上
No scenes in this direction|此方向没有场景
Not allowed: a symbol instance cannot be inside its own definition|不允许：元件实例不能位于自身的定义中
Layer moved into the group and received its effects|图层已移入组并获得组的效果
Whole timeline|整个时间轴
Manage scenes…|管理场景…
Scene opened: Play, navigation and export stay inside it|场景已打开：播放、导航和导出都限定在其中
Showing the whole timeline|显示整个时间轴
Key mode: only layers with keys are shown|关键帧模式：只显示有关键帧的图层
Key mode off|关键帧模式已关闭
No keys in this direction|此方向没有关键帧
No keys on this frame|此帧没有关键帧
No keys|没有关键帧
All links removed|已移除所有链接
The clip already fills the scene|片段已填满场景
Clip extended to the end of the scene|片段已延长到场景结尾
Clip extended to the end of the project|片段已延长到项目结尾
Layers with keys: {}|有关键帧的图层：{}
◀ Key|◀ 关键帧
Key ▶|关键帧 ▶
Frame keys|帧关键帧
All keys|所有关键帧
All layers|所有图层
A linked layer repeats its parent's move, rotation and scale on top of its own transform; groups also pass their transform to nested layers.|链接的图层会在自身变换之上重复父级的移动、旋转和缩放；组也会把变换传给嵌套图层。
Selected layer|所选图层
none|无
Choose…|选择…
Link chain|链接链
Drives layers|驱动图层
Select a layer to assign its parent.|选择图层以指定其父级。
All links|所有链接
No links yet.|还没有链接。
Unlink all|全部解除链接
Settings backup saved|设置备份已保存
Could not save the settings backup|无法保存设置备份
Settings restored from the backup|已从备份恢复设置
This is not a VibeToon settings file|这不是 VibeToon 设置文件
Display settings reset|显示设置已重置
“+ Image” creates a symbol right away: the picture is the definition, the canvas gets an instance|“+ 图片”会立即创建元件：图片是定义，画布上放置一个实例
Sequence trimmed to {} frames (more cannot be imported at once)|序列已截取为 {} 帧（一次无法导入更多）
Sequence ({} frames) imported as symbol “Symbol {}”|序列（{} 帧）已导入为元件“元件 {}”
Sequence imported: {} frames. Project extended to the end of the sequence|已导入序列：{} 帧。项目已延长到序列结尾
Sequence imported: {} frames|已导入序列：{} 帧
Could not import the sequence|无法导入序列
Image sequence (frame-by-frame layer)|图片序列（逐帧动画图层）
Image sequence as symbol|图片序列作为元件
The project PSD is already split into layers; inserting another PSD from the library is coming soon|项目 PSD 已拆分为图层；从素材库插入另一个 PSD 即将推出
Could not insert the asset|无法插入素材
Asset file not found|未找到素材文件
Empty for now: imported images, videos, audio and layer drawings will appear here|暂时为空：导入的图片、视频、音频和图层绘画会显示在这里
Images|图片
Mute|静音
This video has no audio track|此视频没有音轨
Layer sound off|图层声音已关闭
Layer sound on|图层声音已开启
Keys: {}. Volume changes linearly between keys; it holds before the first and after the last. Works in playback, ruler scrubbing and WAV (for video - its own audio track). MP4 has no audio yet.|关键帧：{}。音量在关键帧之间线性变化；第一个之前和最后一个之后保持不变。适用于播放、标尺拖动和 WAV（视频使用其自身音轨）。MP4 暂无音频。
Key list|关键帧列表
All keys…|所有关键帧…
Tracks on this frame|此帧上的轨道
Custom curve|自定义曲线
Deformers only|仅变形器
This layer has no keys yet|此图层还没有关键帧
Delete key|删除关键帧
Interpolation applied to all keys: {}|插值已应用于所有关键帧：{}
A key's interpolation lasts until the next key; a layer key sets it for all of the layer's tracks on that frame (transform and deformers). Tap a row to go to the key.|关键帧的插值持续到下一个关键帧；图层关键帧会为该帧上图层的所有轨道（变换和变形器）设置插值。点按某行可转到该关键帧。
Flips the canvas view only; export is unchanged|只翻转画布视图；导出不变
Keys: {}|关键帧：{}
Video {}×{}, {} frames, with sound (AAC, stereo 44.1 kHz)|视频 {}×{}，{} 帧，带声音（AAC，立体声 44.1 kHz）
All project tracks (and the sound of video layers) are mixed into one WAV (stereo 44.1 kHz) for the whole project or scene. Muted tracks are skipped.|项目所有音轨（以及视频图层的声音）在整个项目或场景内混合成一个 WAV（立体声 44.1 kHz）。静音的音轨会被跳过。
Sound|声音
Sound in video|视频中的声音
Sound…|声音…
Could not add sound - the video was saved without sound|无法添加声音——视频已保存，没有声音
With sound: AAC, stereo 44.1 kHz|带声音：AAC，立体声 44.1 kHz
Mixing and encoding sound: {}%|正在混合和编码声音：{}%
Imported images are downscaled to the canvas's long side (512-2048 px): less memory and smaller project files; videos are unchanged|导入的图片会缩小到画布长边（512-2048 像素）：更省内存、项目文件更小；视频不变
Tool panel shown|工具面板已显示
Tool panel hidden: tap the tool again to bring it back|工具面板已隐藏：再次点按工具即可显示
Keys: {}. Volume changes linearly between keys; it holds before the first and after the last. Works in playback, ruler scrubbing, WAV and MP4 sound (for video - its own audio track).|关键帧：{}。音量在关键帧之间线性变化；第一个之前和最后一个之后保持不变。适用于播放、标尺拖动、WAV 和 MP4 声音（视频使用其自身音轨）。
The file does not look like a VibeToon project: use .tsproj, a .zip with project.json, project.json or a PSD|该文件看起来不是 VibeToon 项目：请使用 .tsproj、带 project.json 的 .zip、project.json 或 PSD
The project was created in a newer version of VibeToon: update the app and import again|该项目由更新版本的 VibeToon 创建：请更新应用后重新导入
The project file is damaged or truncated: project.json cannot be read|项目文件已损坏或不完整：无法读取 project.json
The archive is too large or contains too many files|压缩包太大或包含的文件太多
Not enough storage space on the device to import|设备存储空间不足，无法导入
Could not read the selected file|无法读取所选文件
Importing project…|正在导入项目…
The file is being unpacked and checked. Existing projects are not changed.|正在解压和检查文件。现有项目不会改变。
A project with this name already exists - the imported one got a different name, your project is unchanged.|已存在同名项目——导入的项目使用了其他名称，你的项目未改变。
All project files are in place.|所有项目文件齐全。
Files not found: {}. These layers will be empty; their data (keys, bones, effects) is kept.|未找到文件：{}。这些图层将为空；它们的数据（关键帧、骨骼、效果）会保留。
Fonts added: {}|已添加字体：{}
Missing fonts: {} - the text will use the default font|缺少字体：{} - 文本将使用默认字体
Undo import - delete this project; other projects are not affected.|撤销导入——删除此项目；其他项目不受影响。
Open|打开
Undo import|撤销导入
Import failed|导入失败
Existing projects were not changed.|现有项目未改变。
Choose another file|选择其他文件
The PSD opens in a new project: loading layers|PSD 在新项目中打开：正在加载图层
Import undone: the project was deleted|导入已撤销：项目已删除
Sound is off - the video will be silent|声音已关闭——视频将没有声音
Sound tracks in the video: {}|视频中的音轨：{}
All sound tracks are muted - the video will be silent|所有音轨都已静音——视频将没有声音
The sound is outside the exported range - the video will be silent|声音在导出范围之外——视频将没有声音
Sound volume is at zero - the video will be silent|音量为零——视频将没有声音
The sound file is missing from the project - the video will be silent|项目中缺少声音文件——视频将没有声音
Could not prepare the sound (the file cannot be decoded) - the video was saved without sound|无法准备声音（文件无法解码）——视频已保存，没有声音
Build {}|版本 {}
Drag clip edges on the timeline; drag the middle to move the selected clip. Speed, reverse and Loop work for sound and video; Loop repeats the clip until the end of the project or scene. Speed and Loop also change the timing of the layer's animation keys.|在时间轴上拖动片段边缘；拖动中间移动所选片段。速度、倒放和循环适用于声音和视频；循环会重复片段直到项目或场景结束。速度和循环也会改变图层动画关键帧的时间。
GIF trimmed to {} frames (more cannot be imported at once)|GIF 已截取为 {} 帧（一次无法导入更多）
GIF ({} frames) imported as symbol “Symbol {}”: it plays in a loop|GIF（{} 帧）已导入为元件“元件 {}”：循环播放
A GIF without animation was imported as an image|没有动画的 GIF 已作为图片导入
GIF imported: {} frames. Project extended to the end of the GIF|已导入 GIF：{} 帧。项目已延长到 GIF 结尾
GIF imported: {} frames|已导入 GIF：{} 帧
Could not read the GIF: the file is damaged or too large|无法读取 GIF：文件已损坏或太大
Could not import the GIF|无法导入 GIF
The GIF has no frames|GIF 没有帧
New PSD: a layer lock (pixels, position, whole layer) becomes a lock, a transparency lock becomes “Alpha lock”; projects already open are not changed|新 PSD：图层锁定（像素、位置、整个图层）变为锁定，透明度锁定变为“锁定透明度”；已打开的项目不变
Off: text layers of a new PSD become editable text (text, size, color, alignment; default font, above the PSD layers)|关闭：新 PSD 的文本图层变为可编辑文本（文本、大小、颜色、对齐；默认字体，位于 PSD 图层之上）
PSD text layers became editable text: {}; kept as images: {}|PSD 文本图层变为可编辑文本：{}；保留为图片：{}
PSD text layers became editable text: {}; locks imported: {}|PSD 文本图层变为可编辑文本：{}；已导入锁定：{}
PSD text layers became editable text: {}|PSD 文本图层变为可编辑文本：{}
PSD layer locks imported: {}|已导入 PSD 图层锁定：{}
With an image layer selected, “+ Image” fits the picture into its drawing at the playhead (keeping proportions, centered) instead of adding a new layer; Undo restores the drawing|选中图片图层时，“+ 图片”会把图片放进播放头处的绘画中（保持比例，居中），而不是添加新图层；撤销可恢复绘画
Picture inserted into the drawing “{}” at frame {}|图片已插入绘画“{}”（第 {} 帧）
The layer changed during insertion: the picture was not inserted|插入期间图层发生了变化：图片未插入
Could not read the layer drawing|无法读取图层绘画
Could not insert the picture into the drawing|无法将图片插入绘画
PNG was not written|PNG 未写入
Union|联合
Subtract|减去
Intersect|相交
Exclude|排除
Release|释放
Shapes united|形状已联合
The selected shape was subtracted from the shape below it|所选形状已从下方形状中减去
Only the overlap of the shapes remains|只保留形状的重叠部分
Only the non-overlapping parts remain|只保留不重叠的部分
There is no shape below the selected one: the operation uses the selected shape and the one drawn before it|所选形状下方没有形状：操作使用所选形状和在它之前绘制的形状
Lines and open polylines can’t be used in boolean operations: closed shapes are needed|直线和开放折线不能用于布尔运算：需要闭合形状
Only a boolean operation shape can be released|只能释放布尔运算形状
The shape was released into two shapes|形状已释放为两个形状
Nodes of a boolean operation shape can be moved; to delete a node, tap “Release” first|布尔运算形状的节点可以移动；要删除节点，请先点按“释放”
Smooth node|平滑节点
Corner|角点
Smooth path|平滑路径
Handles of a boolean operation shape can’t be edited: tap “Release” first|无法编辑布尔运算形状的控制柄：请先点按“释放”
Only pen paths have curve handles; lines, rectangles, ellipses and preset shapes don’t|只有钢笔路径有曲线控制柄；直线、矩形、椭圆和预设形状没有
This node has no handles|此节点没有控制柄
The node can’t be smoothed: it needs a neighboring node at a different position|无法平滑此节点：需要一个位置不同的相邻节点
Node smoothed: drag a handle to change the curve|节点已平滑：拖动控制柄改变曲线
The node is now a corner|节点已变为角点
Path smoothed|路径已平滑
Pen: tap to place points on a vector layer, drag from a new point to pull out curve handles, “Done” finishes the outline, tapping the first point closes it|钢笔：在矢量图层上点按放置点，从新点拖出曲线控制柄，“完成”结束轮廓，点按第一个点会闭合轮廓
Independent handles|独立控制柄
The node has no handles: tap “Smooth node” first or pull handles out with the pen|节点没有控制柄：请先点按“平滑节点”或用钢笔拉出控制柄
The node’s handles are independent: each moves on its own|节点的控制柄相互独立：各自单独移动
The node’s handles are linked: the second one is opposite the first again|节点的控制柄已链接：第二个重新与第一个对称
While editing a symbol, main scene layers are shown semi-transparent around it, aligned to the instance; they can’t be selected and aren’t exported|编辑元件时，主场景图层以半透明方式显示在其周围，与实例对齐；它们不能被选中，也不会导出
How visible the main scene is around the open symbol (5–100%)|打开的元件周围主场景的可见程度（5–100%）
Video as Symbol|视频作为元件
Video trimmed to {} frames (more cannot be imported at once)|视频已截取为 {} 帧（一次无法导入更多）
Video ({} frames) imported as symbol “Symbol {}”: it plays in a loop|视频（{} 帧）已导入为元件“元件 {}”：循环播放
{}. The sound is on a separate track|{}。声音在单独的音轨上
{}. Project extended to the end of the video|{}。项目已延长到视频结尾
The file contains no video|文件中没有视频
Could not read the video frames|无法读取视频帧
Could not import the video|无法导入视频
The project PSD is already split into layers: pick another PSD or “+ → PSD into current project”|项目 PSD 已拆分为图层：请选择其他 PSD 或“+ → PSD 导入当前项目”
This is not a PSD file|这不是 PSD 文件
Could not insert the PSD|无法插入 PSD
PSD file not found|未找到 PSD 文件
Could not read the PSD|无法读取 PSD
The PSD has no layers with pixels|PSD 中没有含像素的图层
The PSD has no visible layers with pixels|PSD 中没有含像素的可见图层
PSD “{}” inserted: {} layers|已插入 PSD“{}”：{} 个图层
PSD “{}” inserted as a single layer|PSD“{}”已作为单个图层插入
PSD “{}” inserted as a frame-by-frame layer: {} frames (more cannot be imported at once)|PSD“{}”已作为逐帧动画图层插入：{} 帧（一次无法导入更多）
PSD “{}” inserted as a frame-by-frame layer: {} frames|PSD“{}”已作为逐帧动画图层插入：{} 帧
PSD Import Mode|PSD 导入模式
For a PSD inserted into the current project (+ → “PSD into current project” or the library). A new project’s PSD is always split into layers as in the file|适用于插入当前项目的 PSD（+ →“PSD 导入当前项目”或素材库）。新项目的 PSD 总是按文件中的图层拆分
Layers as in file|按文件中的图层
Single layer|单个图层
PSD into current project|PSD 导入当前项目
Could not save library folders|无法保存素材库文件夹
Delete folder (files stay)|删除文件夹（文件保留）
+ Folder|+ 文件夹
Long-press a folder to rename or delete it; long-press a file to move it|长按文件夹可重命名或删除；长按文件可移动它
Long-press a file to put it into a folder|长按文件可把它放进文件夹
The folder is empty: long-press a file in another folder to put it here|文件夹为空：在其他文件夹中长按文件即可放到这里
Rename folder|重命名文件夹
Empty name, or such a folder already exists|名称为空，或该文件夹已存在
Create a folder first: “+ Folder”|请先创建文件夹：“+ 文件夹”
Remove from folder|从文件夹中移除
Scene canvas and transition|场景画布和转场
Canvas and transition|画布和转场
own background|独立背景
own layers|独立图层
+ Scene with a clean canvas|+ 空白画布场景
Transition into the scene|进入场景的转场
The first scene has no transition: a transition comes from the previous scene.|第一个场景没有转场：转场来自上一个场景。
There is a gap between this scene and the previous one: a transition is possible only between adjacent scenes.|此场景与上一个场景之间有空隙：只有相邻场景之间才能转场。
Dissolve|溶解
Through black|经过黑场
Through white|经过白场
Push left|向左推
{} frames · {}|{} 帧 · {}
The transition takes the last frames of the previous scene and the first frames of this one in equal parts. Dissolve and push change only the scenes’ own layers; through black/white changes the whole frame.|转场平均占用上一个场景的最后几帧和此场景的前几帧。溶解和推移只改变场景的独立图层；经过黑场/白场改变整个画面。
Scene background|场景背景
Same as project|与项目相同
Scene layers|场景图层
Checked: the layer is visible in this scene. Unchecking a shared layer makes it the own layer of the other scenes. Other scenes’ own layers are hidden here.|勾选：图层在此场景中可见。取消勾选共享图层会使它成为其他场景的独立图层。其他场景的独立图层在这里隐藏。
The project has no layers yet.|项目还没有图层。
in all scenes|在所有场景中
In all scenes|在所有场景中
scenes|场景
A layer must stay in at least one scene: use the eye in the Layers panel|图层至少要留在一个场景中：请使用图层面板中的眼睛
Scene with a clean canvas: new layers in it can be made its own in “Canvas and transition”|空白画布场景：其中的新图层可在“画布和转场”中设为它的独立图层
To top of group|到组顶部
To bottom of group|到组底部
The layer is already at the top of the group|图层已在组顶部
The layer is already at the bottom of the group|图层已在组底部
Layer moved to the top of the group|图层已移到组顶部
Layer moved to the bottom of the group|图层已移到组底部
Group created: {} layers (PSD and images mixed)|已创建组：{} 个图层（PSD 和图片混合）
Mask to Layer|蒙版转图层
Off|关
On|开
The GL context was lost while the app was in the background - export interrupted|应用在后台时 GL 上下文丢失——导出已中断
Export error|导出错误
Empty range|范围为空
The codec is not open|编解码器未打开
Invalid video size|视频尺寸无效
Frame sequence|帧序列
ToonSquid projects (.tsproj) can't be read directly: export the project from ToonSquid as PSD, GIF, video or a PNG sequence (ZIP) and import that file|无法直接读取 ToonSquid 项目（.tsproj）：请从 ToonSquid 导出为 PSD、GIF、视频或 PNG 序列（ZIP），再导入该文件
Unrecognized format. Supported: VibeToon .tsproj/.zip, PSD, Procreate, Lottie (.json/.lottie), OpenRaster (.ora), Krita (.kra), SVG and ZIP with PNG/JPEG frames|无法识别的格式。支持：VibeToon .tsproj/.zip、PSD、Procreate、Lottie（.json/.lottie）、OpenRaster（.ora）、Krita（.kra）、SVG 以及含 PNG/JPEG 帧的 ZIP
The file has no layers with pixels|文件中没有含像素的图层
Shape path animation is not imported (the first shape is used)|未导入形状路径动画（使用第一个形状）
Star and polygon roundness is not imported|未导入星形和多边形的圆角
Group animation inside a shape layer is not imported (the first position is used)|未导入形状图层内的组动画（使用第一个位置）
Skew is not imported|未导入倾斜
Gradients replaced with a solid color|渐变已替换为纯色
Fill color and opacity animation is not imported|未导入填充颜色和不透明度动画
Stroke width animation is not imported|未导入描边宽度动画
Dashed strokes are not imported|未导入虚线描边
Trim Paths is not imported|未导入修剪路径
Repeater is not imported|未导入中继器
Merge Paths is not imported|未导入合并路径
Round Corners is not imported|未导入圆角
Shape effects ({}) are not imported|未导入形状效果（{}）
The .lottie file has several animations - the first one was imported|.lottie 文件包含多个动画——已导入第一个
Composition {}×{} scaled down to {}×{}|合成 {}×{} 已缩小为 {}×{}
Frame rate {} rounded to {}|帧率 {} 已取整为 {}
Duration trimmed to {} frames|时长已截取为 {} 帧
Compositions are nested too deeply|合成嵌套过深
Lottie layers of type {} are not imported|未导入类型为 {} 的 Lottie 图层
3D layers imported as 2D|3D 图层已作为 2D 导入
Time Remap is not imported|未导入时间重映射
Auto-Orient is not imported|未导入自动定向
Lottie layer masks are not imported|未导入 Lottie 图层蒙版
Lottie layer effects are not imported|未导入 Lottie 图层效果
Track Matte is not imported: the matte layer is hidden|未导入轨道遮罩：遮罩图层已隐藏
Nested composition "{}" not found|未找到嵌套合成“{}”
Expressions are not imported|未导入表达式
Layers imported: {} (the maximum per import)|已导入图层：{}（单次导入上限）
Image for layer "{}" not found|未找到图层“{}”的图像
Some blend modes replaced with Normal|部分混合模式已替换为正常
Lottie text fonts replaced with the default font|Lottie 文本字体已替换为默认字体
OpenRaster text elements are not imported|未导入 OpenRaster 文本元素
Blend modes replaced with Normal: {}|混合模式已替换为正常：{}
Canvas {}×{} fitted into {}×{}|画布 {}×{} 已适配为 {}×{}
The Krita file has no merged image (mergedimage.png): save it in Krita as PSD or ORA|Krita 文件没有合并图像（mergedimage.png）：请在 Krita 中另存为 PSD 或 ORA
Krita: layers are stored in an internal format - the merged image was imported. For separate layers, save the file in Krita as PSD or ORA|Krita：图层以内部格式存储——已导入合并图像。需要分层时，请在 Krita 中另存为 PSD 或 ORA
Frames imported: {} of {}|已导入帧：{} / {}
Frames of different sizes stretched to {}×{}|不同尺寸的帧已拉伸为 {}×{}
Frames in file name order, one project frame each ({} fps)|按文件名顺序排列帧，每个占一个项目帧（{} fps）
Canvas {}×{} scaled down to {}×{}|画布 {}×{} 已缩小为 {}×{}
Animation Assist: frames are flattened (blend modes inside a frame act as Normal); onion skin and frame hold settings are not imported|Animation Assist：帧已合并（帧内混合模式按正常处理）；洋葱皮和帧保持设置未导入
Text layers imported as images: {}|文本图层已作为图片导入：{}
Layer masks baked into transparency|图层蒙版已烘焙为透明度
Imported from: {}|导入来源：{}
Not imported or simplified:|未导入或已简化：
The file from another app is damaged or uses an unsupported format version|来自其他应用的文件已损坏或使用了不受支持的格式版本
The file doesn't look like a project: use .tsproj, .zip with project.json, project.json, PSD, Procreate, Lottie, OpenRaster, Krita or SVG|该文件看起来不是项目：请使用 .tsproj、带 project.json 的 .zip、project.json、PSD、Procreate、Lottie、OpenRaster、Krita 或 SVG
Rough Animator projects can't be read directly: export the animation from Rough Animator as a PNG sequence (ZIP), GIF or video and import that file|无法直接读取 Rough Animator 项目：请从 Rough Animator 导出为 PNG 序列（ZIP）、GIF 或视频，再导入该文件
Not enough GPU memory: some layers are temporarily shown without updates. Hide unneeded layers - display will recover by itself|GPU 内存不足：部分图层暂时不更新显示。隐藏不需要的图层——显示会自行恢复
The layer image exceeds the GPU limit: the layer is shown without updates. Reduce its size|图层图像超出 GPU 限制：图层不更新显示。请减小其尺寸
Not enough GPU memory: some layer images in the file may not have updated ({})|GPU 内存不足：文件中部分图层图像可能未更新（{}）
no audio track|没有音轨
The audio has no usable samples|音频没有可用的采样
more than two channels|超过两个声道
A TTF or OTF font file is required|需要 TTF 或 OTF 字体文件
Could not open the file|无法打开文件
Could not read the font|无法读取字体
Could not read the image|无法读取图片
Could not decode the image|无法解码图片
Could not get a video frame|无法获取视频帧
Empty audio|音频为空
The audio codec produced no data|音频编解码器没有输出数据
Empty file after muxing|封装后文件为空
The audio codec stalled|音频编解码器卡住
The audio codec did not report its format|音频编解码器未报告格式
The video has no picture track|视频没有画面轨道
Could not save the project|无法保存项目
{} (copy)|{}（副本）
{} copy|{} 副本
{} (audio)|{}（音频）
Frame|帧
frame {}|第 {} 帧
Project|项目
Layer|图层
Back (overshoot)|回弹（过冲）
Codec started in phase {}|编解码器在阶段 {} 启动
Frame {} out of order (expected {}, phase {})|第 {} 帧顺序错误（应为 {}，阶段 {}）
Finished before the last frame ({}/{})|在最后一帧之前结束（{}/{}）
No grain|无纹理
Screentone|网点
Paper|纸张
Horizontal lines|水平线
Vertical lines|垂直线
Truncated Unicode escape|Unicode 转义不完整
Invalid Unicode escape|Unicode 转义无效
Invalid escape: {}|转义无效：{}
The GIF file is truncated|GIF 文件不完整
This is not a GIF|这不是 GIF
GIF is too large: {}×{}|GIF 太大：{}×{}
Pivot points require format version 5|轴心需要格式版本 5
Invalid pivot points|轴心无效
Invalid pivot id|轴心 ID 无效
Invalid pivot point|轴心点无效
Invalid pivot coordinate|轴心坐标无效
Transparent|透明
White|白色
Black|黑色
Gray|灰色
GL context lost|GL 上下文丢失
No compatible H.264 codec|没有兼容的 H.264 编解码器
The codec does not provide a YUV Image|编解码器不提供 YUV 图像
Cleaned up: cache {}, orphaned files {} ({})|已清理：缓存 {}，孤立文件 {}（{}）
{}. The sound is on a separate track. Project extended to the end of the video|{}。声音在单独的音轨上。项目已延长到视频结尾
Text is added via addText|文本通过 addText 添加
Camera is added via addCameraLayer|摄像机通过 addCameraLayer 添加
Transform Layer is created via addNullLayer|变换图层通过 addNullLayer 创建
Group is created via groupSelected|组通过 groupSelected 创建
Symbol is created via createSymbol|元件通过 createSymbol 创建
Could not save the drawing|无法保存绘画
Time keys cleared: the symbol holds its first frame|时间关键帧已清除：元件保持第一帧
Pivot X|轴心 X
Pivot Y|轴心 Y
{}  (custom)|{}  （自定义）
{} s|{} 秒
Flow|流量
Perspective for group: tap “Enable for group”|组的透视：点按“为组启用”
Warp for group: tap “Enable for group”|组的网格变形：点按“为组启用”
Smooth UI Animations|流畅的界面动画
Panels and windows appear smoothly; follows Android's “Animator duration scale” (0 turns animations off)|面板和窗口平滑出现；遵循 Android 的“动画程序时长调整”（0 关闭动画）
The device has no video encoder for this size|设备没有适合此尺寸的视频编码器
HEVC on this device cannot encode {}×{}: the video will be H.264|此设备上的 HEVC 无法编码 {}×{}：视频将使用 H.264
The device has no HEVC encoder: the video will be H.264|设备没有 HEVC 编码器：视频将使用 H.264
The device cannot encode {}×{} ({}): the video will be {}×{}|设备无法编码 {}×{}（{}）：视频将为 {}×{}
The encoder declares up to {} fps at {}×{}: the file is written at {} fps, but weaker devices may play it unevenly|编码器声明最高 {} fps（{}×{}）：文件按 {} fps 写入，但较弱的设备可能播放不流畅
Invalid frame rate|帧率无效
Invalid audio sample rate|音频采样率无效
The MOV file is already closed|MOV 文件已关闭
A MOV frame must be a PNG|MOV 帧必须是 PNG
The MOV file was created without audio|MOV 文件创建时没有音频
The MOV file has no frames|MOV 文件没有帧
No compatible HEVC codec for {}×{}|没有适合 {}×{} 的兼容 HEVC 编解码器
No compatible H.264 codec for {}×{}|没有适合 {}×{} 的兼容 H.264 编解码器
With sound: PCM 16-bit, stereo|带声音：PCM 16 位，立体声
MOV with alpha channel (lossless PNG): open it in After Effects, Premiere, Final Cut or DaVinci Resolve|带透明通道的 MOV（无损 PNG）：可在 After Effects、Premiere、Final Cut 或 DaVinci Resolve 中打开
Could not write the MOV file|无法写入 MOV 文件
Codec: {}, {}×{}, {} fps|编解码器：{}，{}×{}，{} fps
MOV (alpha)|MOV（alpha）
{} fps (project)|{} fps（项目）
QuickTime video with alpha channel: lossless PNG frames, PCM sound. Opens in After Effects, Premiere, Final Cut and DaVinci Resolve. Android cannot encode ProRes 4444, so the file is larger than MP4.|带透明通道的 QuickTime 视频：无损 PNG 帧，PCM 声音。可在 After Effects、Premiere、Final Cut 和 DaVinci Resolve 中打开。Android 无法编码 ProRes 4444，因此文件比 MP4 大。
MOV {}×{}, {} frames|MOV {}×{}，{} 帧
4K in MOV: each frame is a PNG of several megabytes, export is slow and the file is large|MOV 中的 4K：每帧都是几 MB 的 PNG，导出慢且文件大
GIF shows at most {} fps: project frames are thinned out|GIF 最多显示 {} fps：项目帧会被抽稀
Video settings: codec, resolution and FPS|视频设置：编解码器、分辨率和 FPS
The device has no HEVC encoder: only H.264 is available|设备没有 HEVC 编码器：只能使用 H.264
HEVC: the file is about half the size at the same quality, but old phones and Windows without the extension may not open it|HEVC：同等画质下文件约小一半，但旧手机和未装扩展的 Windows 可能无法打开
Custom frame rate (1-120 fps)|自定义帧率（1-120 fps）
The screen shows up to {} frames per second: some frames are skipped during playback, export keeps all of them|屏幕每秒最多显示 {} 帧：播放时会跳过部分帧，导出保留全部帧
Transform: corners and sides change size, skew or distortion; drag inside the box to move, the circle above the box (or outside) to rotate; Apply moves the pixels|变换：角和边改变大小、倾斜或扭曲；在框内拖动移动，拖动框上方的圆圈（或框外）旋转；“应用”会移动像素
Invalid transform values|变换数值无效
The box is degenerate, twisted or too small/large: fix it or cancel|变换框退化、扭曲或过小/过大：请修正或取消
Free|自由
Skew|倾斜
Proportional|等比例
Top-left corner|左上角
Top edge|上边
Top-right corner|右上角
Left edge|左边
Right edge|右边
Bottom-left corner|左下角
Bottom edge|下边
Bottom-right corner|右下角
Numbers…|数值…
New selection|新选区
Add to selection|添加到选区
Subtract from selection|从选区减去
Intersect with selection|与选区相交
Select all|全选
Expand by 2 px|扩展 2 像素
Contract by 2 px|收缩 2 像素
Guides|参考线
No guides|无参考线
Isometric grid|等距网格
Perspective: 1 point|透视：1 点
Perspective: 2 points|透视：2 点
Perspective: 3 points|透视：3 点
Ellipse and circle|椭圆和圆
No symmetry|无对称
Symmetry: vertical axis|对称：垂直轴
Symmetry: horizontal axis|对称：水平轴
Symmetry: both axes|对称：双轴
Symmetry: radial|对称：径向
Edit guides|编辑参考线
Snapping|吸附
Rays|射线
Reset guides|重置参考线
Numeric transform|数值变换
Values are applied on top of the box relative to the pivot point|数值相对于轴心叠加在变换框上
Width, %|宽度，%
Height, %|高度，%
Rotation, °|旋转，°
Skew X, °|倾斜 X，°
Skew Y, °|倾斜 Y，°
Offset X, px|偏移 X，像素
Offset Y, px|偏移 Y，像素
Flip horizontally|水平翻转
Flip vertically|垂直翻转
Width and height 1–800 %, skew below 85°|宽度和高度 1–800 %，倾斜小于 85°
Stylus|触控笔
Stylus sensitivity|触控笔灵敏度
The curve maps pen pressure (horizontal) to brush pressure (vertical): above the diagonal is softer, below is firmer. Applies to the brush and the eraser|曲线把笔压（水平）映射为画笔压力（垂直）：对角线以上更柔，以下更硬。适用于画笔和橡皮擦
Very soft|非常柔和
Soft curve|柔和曲线
Firm curve|硬朗曲线
Very firm|非常硬朗
Pressure curve graph|压力曲线图
Drag a node; tap an empty spot to add a node; double-tap a node to delete it|拖动节点；点按空白处添加节点；双击节点删除它
Draw here with the pen to test pressure|用笔在这里绘画来测试压力
Pen pressure: {} % → brush: {} %|笔压：{} % → 画笔：{} %
A finger or a pen without a pressure sensor draws at 100 % pressure|手指或没有压力传感器的笔以 100 % 压力绘画
Pen tilt: {}°|笔倾斜：{}°
Pen tilt: no data|笔倾斜：无数据
Stabilization: {}|防抖：{}
Stabilization|防抖
1 - nearly raw stroke, 10 - strong smoothing for clean lineart. On release the line tail catches up with the pen, so the ending is not lost. Works with the brush, eraser, guides and symmetry|1——几乎原始的笔画，10——强力平滑，适合干净的线稿。松开时线尾会追上笔尖，结尾不会丢失。适用于画笔、橡皮擦、参考线和对称
Eraser on the pen's back end|笔的尾端作为橡皮擦
Show pressure while drawing|绘画时显示压力
Palm rejection: “Gestures” tab → “Touch Detection”|防误触：“手势”标签页 →“触控检测”
Reset pen settings|重置笔设置
Stab.|防抖
Inner Glow|内发光
Halftone|半调
Line Boil|线条抖动
Spread|扩散
Intensity (alpha)|强度（alpha）
Mode|模式
Invert (from center)|反转（从中心）
Normal|正常
Screen|滤色
Multiply|正片叠底
Cell size|网格大小
Tone shift|色调偏移
Monochrome|单色
Monochrome on white|白底单色
Original colors|原始颜色
Noise scale|噪点比例
Boil rate, fps|抖动速率，fps
Noise type|噪点类型
Variants per loop (0 - no repeat)|每个循环的变体数（0——不重复）
Detail|细节
Seed|种子
Texture jitter|纹理抖动
Grainy|颗粒
Wavy|波浪
Glow inside the outline: never spills past the drawing's alpha|轮廓内发光：绝不会溢出绘画的透明区域
Halftone: dots live in canvas coordinates, the grid stays put when the view moves|半调：网点位于画布坐标中，视图移动时网格保持不动
Line Boil: the drawing changes at the boil rate, not at the project fps|线条抖动：绘画按抖动速率变化，而不是按项目 fps
The file doesn't look like SVG: there is no <svg> element|该文件看起来不是 SVG：没有 <svg> 元素
The SVG is damaged: XML markup error|SVG 已损坏：XML 标记错误
The SVG has no shapes that can be imported|SVG 中没有可导入的形状
The SVG is too large to import|SVG 太大，无法导入
SVG text isn't imported: convert text to paths in your SVG editor|未导入 SVG 文本：请在 SVG 编辑器中把文本转换为路径
Embedded SVG images aren't imported|未导入嵌入的 SVG 图片
SVG gradients were replaced with a solid color|SVG 渐变已替换为纯色
SVG patterns were replaced with gray|SVG 图案已替换为灰色
SVG clipping paths and masks aren't applied|未应用 SVG 剪切路径和蒙版
SVG filters (blur, shadows) aren't imported|未导入 SVG 滤镜（模糊、阴影）
SVG animation (SMIL) isn't imported|未导入 SVG 动画（SMIL）
Line markers (arrowheads) aren't imported|未导入线条标记（箭头）
Stroke caps and joins are always round|描边端点和连接始终为圆形
Complex SVG CSS selectors aren't supported|不支持复杂的 SVG CSS 选择器
DOCTYPE entities in SVG aren't supported|不支持 SVG 中的 DOCTYPE 实体
The SVG is very complex: the first {} shapes were imported|SVG 非常复杂：已导入前 {} 个形状
Too many top-level groups: all shapes are in one layer|顶层组太多：所有形状都在一个图层中
Select one layer (or a group with perspective enabled)|请选择一个图层（或已启用透视的组）
Skew is out of range (up to ±75°) for this layer|倾斜超出此图层的范围（最多 ±75°）
Layer skew changed (Undo restores the previous shape)|图层倾斜已更改（撤销可恢复之前的形状）
Select a vector layer|请选择矢量图层
The vector layer has no shapes|矢量图层没有形状
Tap a shape node first (or choose “All layer shapes”)|请先点按形状节点（或选择“图层所有形状”）
Shape transform: corners and sides change size, skew or distortion; inside the box moves, outside rotates; “Apply” saves|形状变换：角和边改变大小、倾斜或扭曲；框内移动，框外旋转；“应用”保存
The layer changed: transform canceled|图层已改变：变换已取消
The shapes can't be distorted this way: reduce the distortion|形状无法这样扭曲：请减小扭曲程度
Shapes transformed: rectangles, ellipses and preset shapes became paths, edit their nodes with the Pen|形状已变换：矩形、椭圆和预设形状已变为路径，用钢笔编辑它们的节点
SVG inserted: layers: {}, shapes: {}|已插入 SVG：图层：{}，形状：{}
Shape transform|形状变换
Skew/distort shape|倾斜/扭曲形状
All layer shapes|图层所有形状
Skew…|倾斜…
Straighten|拉直
Layer skew|图层倾斜
Skew is stored in the perspective corners: corner distortion and animation keys are kept|倾斜存储在透视角点中：角点扭曲和动画关键帧会保留
Skew from −75° to 75°|倾斜范围 −75° 到 75°
SVG import: what wasn't imported|SVG 导入：未导入的内容
Got it|知道了
SVG into current project (vector layers)|SVG 导入当前项目（矢量图层）
once, then the last frame|播放一次，然后停在最后一帧
Without time keys:|没有时间关键帧时：
Play Once|播放一次
Hold (first frame)|保持（第一帧）
Loop: the symbol's inner animation repeats over and over.|循环：元件的内部动画反复播放。
Play Once: the symbol's animation starts at the beginning of its timeline bar and stops on the last frame - on the canvas, during Play and in export.|播放一次：元件动画从其时间轴条的开头开始，停在最后一帧——在画布上、播放时和导出中都是如此。
Hold: the symbol stays on its first frame.|保持：元件停在第一帧。
Without keys the symbol plays once and holds its last frame|没有关键帧时元件播放一次并保持最后一帧
Onion skin on: long-press the button for before/after colors, depth and opacity (needs a frame-by-frame layer)|洋葱皮已开启：长按按钮可设置前后颜色、深度和不透明度（需要逐帧动画图层）
Drawings before (previous)|之前的绘画（上一张）
Drawings after (next)|之后的绘画（下一张）
Falloff: farther drawings are fainter|衰减：越远的绘画越淡
Tint with color (off - original drawing colors)|用颜色着色（关闭——绘画原色）
Out of Pegs: ghosts stay in place|脱离定位钉：残影留在原位
Out of Pegs: neighboring drawings stay where the layer was on their own frames (with transform keys) and don't move with the current drawing while it is being moved or transformed. Off - ghosts follow the layer's current position.|脱离定位钉：相邻的绘画停留在图层在各自帧上的位置（带变换关键帧），移动或变换当前绘画时不会跟着移动。关闭——残影跟随图层的当前位置。
Works on an image layer with frames (the “Add empty frame” button). Settings are kept in the app settings and in the settings backup.|适用于带帧的图片图层（“添加空白帧”按钮）。设置保存在应用设置和设置备份中。
Depth:|深度：
Color:|颜色：
HSV wheel|HSV 色轮
Path layer|路径图层
Bone layer (Bones)|骨骼图层（骨骼）
Bone layer|骨骼图层
Mask|蒙版
Mask off|蒙版关闭
Mask (inverted)|蒙版（反相）
On path|在路径上
Mask layer|蒙版图层
Add layer mask|添加图层蒙版
Delete layer mask|删除图层蒙版
Mask from layer above|用上方图层作蒙版
Edit mask|编辑蒙版
Go to layer|转到图层
Detach|分离
Along tangent|沿切线
Position|位置
Attach to path…|附加到路径…
Draw path|绘制路径
Arc|弧形
Bones of this layer|此图层的骨骼
Bones in layer: {}|图层中的骨骼：{}
Collect free bones ({})|收集空闲骨骼（{}）
On path “{}”|在路径“{}”上
Mask of layer “{}”: it is never drawn itself. The eraser hides the layer, the brush brings it back (inverted - the other way round).|图层“{}”的蒙版：它本身永远不会被绘制。橡皮擦隐藏图层，画笔把它恢复（反相时相反）。
Path layer: it is not drawn or exported. Attach layers to the path in their properties; transforming the path moves them along with it.|路径图层：不会被绘制或导出。在图层属性中把图层附加到路径；变换路径会带动它们一起移动。
Bone layer: the owner of a skeleton. Moving, rotating and scaling the layer moves all its bones and the layers bound to them; the eye hides the bones on the canvas.|骨骼图层：骨架的所有者。移动、旋转和缩放此图层会移动它的所有骨骼及绑定的图层；眼睛隐藏画布上的骨骼。
Path and bone layers are created from the “＋” menu|路径图层和骨骼图层从“＋”菜单创建
Bone layer created: the project's bones were moved into it|已创建骨骼图层：项目的骨骼已移入其中
Bone layer created: the “Bones” mode and “＋ Bone” draw bones of this layer|已创建骨骼图层：“骨骼”模式和“＋ 骨骼”绘制此图层的骨骼
There are no free bones|没有空闲骨骼
Free bones were moved into the bone layer|空闲骨骼已移入骨骼图层
Path layer created: draw the path with a finger or pick a ready one; layers are attached in their properties|已创建路径图层：用手指绘制路径或选择现成路径；在图层属性中附加图层
Select a path layer first|请先选择路径图层
Path replaced|路径已替换
Swipe across the canvas: the new path replaces the current one|在画布上滑动：新路径会替换当前路径
Path drawing off|绘制路径已关闭
Path drawn|路径已绘制
The path is too short: swipe farther|路径太短：请滑得更远一些
This layer can't be attached to a path|此图层无法附加到路径
Not possible: the path layer is bound to this layer|不可行：路径图层已绑定到此图层
Layer attached to path “{}”: move “Position on path” and set keys|图层已附加到路径“{}”：移动“路径上的位置”并设置关键帧
Layer detached from the path|图层已从路径分离
A layer can't be its own mask|图层不能作为自己的蒙版
This layer has its own mask: it can't be a mask|此图层有自己的蒙版：不能作为蒙版
A mask layer can't get its own mask|蒙版图层不能再有蒙版
This layer is already the mask of another layer|此图层已经是另一个图层的蒙版
Layer not found|未找到图层
A mask isn't available for this layer|此图层无法使用蒙版
The layer already has a mask|图层已有蒙版
Mask added and selected: the eraser hides the layer, the brush brings it back|蒙版已添加并选中：橡皮擦隐藏图层，画笔把它恢复
Could not create the mask|无法创建蒙版
There is no suitable layer above for a mask|上方没有适合作蒙版的图层
Layer “{}” became a mask: visible where it is opaque|图层“{}”已成为蒙版：不透明处可见
Mask unlinked: it is a regular layer now|蒙版已解除链接：现在是普通图层
A bone layer can't be duplicated: create a new one and draw bones|骨骼图层不能复制：请新建一个并绘制骨骼
Thumbnails|缩略图
List|列表
Search layers|搜索图层
Clear search|清除搜索
Collapse all|全部折叠
Expand all|全部展开
Nothing found: change the search or filter|没有找到：请修改搜索或筛选
Bone|骨骼
Collapse / expand|折叠 / 展开
Layers on path: {}|路径上的图层：{}
Found: {} of {}|找到：{} / {}
Drawings|绘画
Media|媒体
Masks|蒙版
Bones and paths|骨骼和路径
Custom brushes|自定义画笔
Save current as custom|将当前保存为自定义
Import brushes…|导入画笔…
Export brushes…|导出画笔…
Delete brush|删除画笔
Custom brushes: “⋮” → “Save current as custom” or “Import brushes…”|自定义画笔：“⋮”→“将当前保存为自定义”或“导入画笔…”
You already have 100 custom brushes: delete some|你已有 100 个自定义画笔：请删除一些
Brush saved: {}|画笔已保存：{}
Brush deleted: {}|画笔已删除：{}
Brushes exported: {}|已导出画笔：{}
Could not save the brush file|无法保存画笔文件
Custom brush|自定义画笔
Custom eraser|自定义橡皮擦
Custom brush {}|自定义画笔 {}
Custom eraser {}|自定义橡皮擦 {}
Recent colors|最近使用的颜色
Palettes|调色板
Palette|调色板
New palette from recent colors|用最近颜色新建调色板
Import palette…|导入调色板…
Export palettes…|导出调色板…
Delete palette|删除调色板
Palette saved|调色板已保存
Palette deleted|调色板已删除
The palette already has 64 colors|调色板已有 64 种颜色
Palettes exported: {}|已导出调色板：{}
Could not save the palette file|无法保存调色板文件
Direction|方向
Auto|自动
Left to right|从左到右
Right to left|从右到左
The text runs right to left (detected from the first letter)|文本从右向左书写（根据第一个字母检测）
The file is empty|文件为空
The file is too large (over 1 MB)|文件太大（超过 1 MB）
The file is damaged: it is not JSON|文件已损坏：不是 JSON
This is not a VibeToon brush file|这不是 VibeToon 画笔文件
This is not a palette file (use a VibeToon .json, a GIMP .gpl or a HEX list)|这不是调色板文件（请使用 VibeToon .json、GIMP .gpl 或 HEX 列表）
This is a palette file: import it in the color window|这是调色板文件：请在颜色窗口中导入
This is a brush file: import it in the brush menu|这是画笔文件：请在画笔菜单中导入
The file is from a newer VibeToon version: update the app|该文件来自更新版本的 VibeToon：请更新应用
The file has no valid brushes|文件中没有有效的画笔
The file has no colors|文件中没有颜色
Nothing to export|没有可导出的内容
Brushes imported: {}|已导入画笔：{}
Brushes imported: {}, damaged skipped: {}|已导入画笔：{}，跳过损坏的：{}
Brushes imported: {}, did not fit: {} (100 max)|已导入画笔：{}，放不下：{}（最多 100）
Palettes imported: {}, colors: {}|已导入调色板：{}，颜色：{}
Palettes imported: {}, colors: {}, skipped: {}|已导入调色板：{}，颜色：{}，跳过：{}
Palettes imported: {}, did not fit: {} (50 max)|已导入调色板：{}，放不下：{}（最多 50）
Pen tilt|笔倾斜
No effect|无效果
Thickness|粗细
Shading|阴影
Flat nib|扁平笔尖
Tilt strength: {} %|倾斜强度：{} %
Tilt strength|倾斜强度
Thickness: a tilted pen draws wider; Shading: wider and lighter, like a pencil on its side; Flat nib: the stamp flattens and turns with the pen direction. Works for the brush, the eraser and vector brushes except “Uniform”|粗细：倾斜的笔画得更宽；阴影：更宽更淡，像侧握铅笔；扁平笔尖：笔印变扁并随笔的方向旋转。适用于画笔、橡皮擦和除“均匀”以外的矢量画笔
No tilt sensor: the brush draws unchanged|没有倾斜传感器：画笔不变
Pen tilt {}°: does not affect the brush (choose a mode below)|笔倾斜 {}°：不影响画笔（请在下方选择模式）
Pen tilt {}° → thickness ×{}|笔倾斜 {}° → 粗细 ×{}
Pen tilt {}° → shading: thickness ×{}, density {} %|笔倾斜 {}° → 阴影：粗细 ×{}，密度 {} %
Pen tilt {}° → stamp flattened to {} % and turned with the pen|笔倾斜 {}° → 笔印压扁到 {} % 并随笔旋转
Uniform|均匀
By pressure|按压力
Ink|墨水
Calligraphy|书法
Layer dragging is off while searching or filtering|搜索或筛选时无法拖动图层
Drag layer|拖动图层
Bone keys on frame: {}|此帧上的骨骼关键帧：{}
Key and auto-key: the whole bone chain and other selected bones|关键帧和自动关键帧：整条骨骼链及其他所选骨骼
Key: selected bones|关键帧：所选骨骼
Extend project for audio and video|为音频和视频延长项目
Background import and export|后台导入和导出
Keys for the whole bone chain|为整条骨骼链设置关键帧
Layers, bones in animation mode and effects: the first edit on a frame > 0 adds the original key on frame 0. Mesh/Warp/perspective/pin deformations are always keyed when animation (FX) is on; retiming is not supported|图层、动画模式下的骨骼和效果：在第 0 帧之后的帧上首次编辑时，会在第 0 帧添加原始关键帧。动画（FX）开启时，网格/网格变形/透视/图钉变形总会设置关键帧；不支持重定时
"Add Key" and bone auto-key lock the pose of the whole chain (e.g. upper arm, forearm and hand) and other selected bones|“添加关键帧”和骨骼自动关键帧会锁定整条链（如上臂、前臂和手）及其他所选骨骼的姿势
Video import and export continue when the app is minimized: a service runs with a progress notification|最小化应用时视频导入和导出会继续：服务在运行并显示进度通知
If added audio or video is longer than the project, the project is extended to its end (up to the duration limit); Undo also reverts the extension|如果添加的音频或视频比项目长，项目会延长到其结尾（不超过时长上限）；撤销也会还原延长
Duration (min:sec)|时长（分:秒）
For example 1:30 or 0:05:12 (min:sec:frames)|例如 1:30 或 0:05:12（分:秒:帧）
Total frames|总帧数
Longest duration at this frame rate: {}|此帧率下的最长时长：{}
Import and export|导入和导出
Work continues in the background|工作在后台继续
VibeToon: exporting {} %|VibeToon：正在导出 {} %
VibeToon: exporting|VibeToon：正在导出
VibeToon: importing {} %|VibeToon：正在导入 {} %
VibeToon: importing|VibeToon：正在导入
VibeToon: background work|VibeToon：后台工作
Preparing frames|正在准备帧
Preparing media|正在准备媒体
you can minimize the app|可以最小化应用
Tap to return to VibeToon|点按返回 VibeToon
Tasks: {}|任务：{}
Hide panel|隐藏面板
Show panel|显示面板
Select all layer keys|选择图层所有关键帧
The layer has no keys|图层没有关键帧
Layer keys selected: {}|已选图层关键帧：{}
Color picked with the pen button|已用笔按钮取色
Pen tilt {}° → pen almost upright: the stamp does not change|笔倾斜 {}° → 笔几乎竖直：笔印不变
Do not use|不使用
Eraser while held|按住时为橡皮擦
Pen back end: eraser|笔的尾端：橡皮擦
Pen button pressed: {}|已按下笔按钮：{}
Pen button|笔按钮
Hold the barrel button and touch the canvas: "Eraser" erases with that stroke, "Color Picker" picks the color into the brush. Works with the brush; the pen's back end always wins over the button|按住笔杆按钮并触碰画布：“橡皮擦”用这一笔擦除，“取色器”把颜色取到画笔。适用于画笔；笔的尾端总是优先于按钮
Key curve|关键帧曲线
Key curve: frame {}|关键帧曲线：第 {} 帧
This key's tracks have different curves: a choice sets one for all|此关键帧的轨道曲线不同：选择后会统一设置
Only this key changes, up to the next one; other keys are untouched|只改变此关键帧到下一个关键帧之间；其他关键帧不受影响
Select one key: tap ◆ on the timeline|请选择一个关键帧：点按时间轴上的 ◆
Only the key on frame {}: other keys stay unchanged|仅第 {} 帧的关键帧：其他关键帧保持不变
App overview|应用概览
A one-minute tour: where everything is|一分钟导览：各功能在哪里
Hi! This is VibeToon|你好！这里是 VibeToon
A one-minute tour of the editor screen: canvas in the middle, tools on the left, layers and properties on the right, timeline at the bottom. Details are in the other Learn lessons. Skip closes the tour at any time.|编辑器屏幕一分钟导览：中间是画布，左侧是工具，右侧是图层和属性，底部是时间轴。详细内容见“学习”中的其他课程。“跳过”可随时关闭导览。
Top left: add an image, video, sound, PSD, text, a camera or a new layer. Next to it are Undo and Redo.|左上角：添加图片、视频、声音、PSD、文本、摄像机或新图层。旁边是撤销和重做。
top bar, left|顶部栏，左侧
Tools on the left|左侧工具
Transform moves, rotates and scales; below are Brush, Eraser, Fill, Text, Warp, Perspective and Liquify. The set changes with the mode.|变换用于移动、旋转和缩放；下方是画笔、橡皮擦、填充、文本、网格变形、透视和液化。工具组随模式变化。
Three modes|三种模式
Object is regular layer work, Bones is the character skeleton, Mesh softly deforms the picture.|对象用于常规图层操作，骨骼用于角色骨架，网格用于柔和地变形画面。
The layer list is on the right: the eye hides, the lock locks, dragging reorders and puts layers into groups. Long-press a row for the layer menu.|图层列表在右侧：眼睛隐藏，锁锁定，拖动可重新排序并把图层放进组。长按某行打开图层菜单。
Properties, effects and blending|属性、效果和混合
The Properties tab: position, opacity, color, Crop and Effects (blur, glow, Turbulent). The blend mode (Multiply, Screen...) is in the layer menu.|属性标签页：位置、不透明度、颜色、裁剪和效果（模糊、发光、湍流）。混合模式（正片叠底、滤色…）在图层菜单中。
Animating with keys|用关键帧制作动画
Select an object, put the playhead on a frame, change it and tap Add Key. Motion between keys is computed automatically; f(x) sets the easing.|选择对象，把播放头放到某一帧，修改它并点按“添加关键帧”。关键帧之间的运动会自动计算（补间动画）；f(x) 设置缓动。
In Bones mode the +Bone tool draws the skeleton by dragging on the canvas, Auto bind attaches layers to it. Drag a bone and the character moves.|在骨骼模式下，+骨骼工具通过在画布上拖动绘制骨架，自动绑定把图层附加到骨架上。拖动骨骼，角色就会动起来。
In Mesh mode select a layer and tap Generate or By contour: the mesh vertices bend the picture smoothly, like rubber.|在网格模式下选择图层并点按“生成”或“按轮廓”：网格顶点像橡皮一样平滑地弯曲画面。
Preview and export|预览和导出
Play shows the animation, Export saves MP4, GIF or images exactly as on the canvas. You can repeat the tour from Learn.|播放显示动画，导出会按画布上的样子保存为 MP4、GIF 或图片。可以在“学习”中重新观看导览。
The tour runs on the tutorial project with three shapes, so feel free to experiment.|导览在包含三个形状的教程项目上进行，尽管放心尝试。
Each topic in detail is in the cards below: canvas, text, bones, Mesh, layers, lip sync, timeline.|每个主题的详细内容见下方卡片：画布、文本、骨骼、网格、图层、口型同步、时间轴。
Interface tour|界面导览
Select a picture layer: crop works with PNG, drawings, text, video and PSD layers|请选择图片图层：裁剪适用于 PNG、绘画、文本、视频和 PSD 图层
Visible part: {}×{} px of {}×{}|可见部分：{}×{} 像素，共 {}×{}
Visible part of the picture|图片的可见部分
Top|上
Bottom|下
Fit to content|适配内容
The frame on the canvas is a preview: tap Apply to save the crop|画布上的框是预览：点按“应用”保存裁剪
The image file is not changed: edges are hidden on the canvas and in export and follow rotation, mesh and animation|图片文件不会改变：边缘在画布和导出中被隐藏，并跟随旋转、网格和动画
The layer picture is not loaded yet|图层图片尚未加载
The content fills the whole picture: nothing to crop|内容已填满整张图片：无需裁剪
The frame has not changed|框没有变化
Crop removed|已移除裁剪
Crop applied|已应用裁剪
Curve of selected keys ({})|所选关键帧的曲线（{}）
Keys: {} on layers: {} - one curve for all, other keys stay unchanged|关键帧：{}，图层：{} - 统一使用一条曲线，其他关键帧保持不变
Keys: {} - one curve for all, other keys stay unchanged|关键帧：{} - 统一使用一条曲线，其他关键帧保持不变
The selected keys have different curves: a choice sets one for all|所选关键帧的曲线不同：选择后会统一设置
Select keys on the timeline|请在时间轴上选择关键帧
Time key curve|时间关键帧曲线
Time key curve ({})|时间关键帧曲线（{}）
Between different forms the curve smoothly dissolves one form into the other, no other forms appear; within a form it drives its frames|在不同形态之间，曲线把一个形态平滑地溶解为另一个，不会出现其他形态；在同一形态内，它驱动该形态的帧
Date: newest first|日期：最新在前
Date: oldest first|日期：最早在前
Size: largest first|大小：最大在前
Size: smallest first|大小：最小在前
Custom order|自定义顺序
Projects moved out of the folder: {}|已移出文件夹的项目：{}
Projects moved to "{}": {}|已移到“{}”的项目：{}
Projects deleted: {}|已删除项目：{}
Nothing found|没有找到
The folder is empty. Drag a project here (long press and drop on the folder) or select projects and tap Move to folder.|文件夹为空。把项目拖到这里（长按后放到文件夹上），或选择项目后点按“移到文件夹”。
Move to folder (projects: {})|移到文件夹（项目：{}）
Create and move|创建并移动
Delete projects ({})?|删除项目（{}）？
The selected projects and all their files will be deleted permanently. Save any .tsproj backups you need first.|所选项目及其所有文件将被永久删除。请先保存需要的 .tsproj 备份。
Selected|已选择
Not selected|未选择
Projects: {}|项目：{}
Delete folder (projects stay)|删除文件夹（项目保留）
Transition from each selected key to the next: Hold switches the form instantly, the others smoothly dissolve the form into the next key's form along the curve (no other forms appear).|从每个所选关键帧到下一个关键帧的过渡：保持会立即切换形态，其他过渡会沿曲线把形态平滑溶解为下一个关键帧的形态（不出现其他形态）。
Hold switches the form instantly. Other transitions and a custom curve smoothly dissolve the form into the next key's form (no other forms appear); within one form they drive its frames.|保持会立即切换形态。其他过渡和自定义曲线会把形态平滑溶解为下一个关键帧的形态（不出现其他形态）；在同一形态内，它们驱动该形态的帧。
Loading project…|正在加载项目…
Release to move the project back to My projects|松开即可把项目移回“我的项目”
Drag here to remove from the folder|拖到这里从文件夹中移除
Curve copied: paste it onto another key or set of keys|曲线已复制：可粘贴到另一个关键帧或一组关键帧
Select a key: its curve will be copied|请选择关键帧：将复制它的曲线
Copy a curve first: Copy in the curve editor or Copy curve|请先复制曲线：在曲线编辑器中“复制”或“复制曲线”
Curve pasted (keys: {})|曲线已粘贴（关键帧：{}）
Copy curve|复制曲线
Paste curve|粘贴曲线
Save…|保存…
My curves|我的曲线
Delete curve “{}”?|删除曲线“{}”？
The curve will be removed from My curves. Keys that already use it will not change.|曲线将从“我的曲线”中移除。已经使用它的关键帧不会改变。
Overwrite|覆盖
Save curve|保存曲线
A curve with this name exists - it will be overwritten|已存在同名曲线——将被覆盖
The curve will appear in Presets → My curves in all projects|曲线会出现在所有项目的“预设 → 我的曲线”中
My curve|我的曲线
Curve overwritten: {}|曲线已覆盖：{}
Curve saved: {}|曲线已保存：{}
Point select|点选
Bones: point select|骨骼：点选
Point select: tap layers - a tap adds or removes a layer, a hold only adds|点选：点按图层——点按添加或移除图层，按住只添加
Lasso: draw around layers with your finger|套索：用手指圈住图层
Layer is locked|图层已锁定
No visible layer under your finger|手指下没有可见图层
Added layer “{}” (selected: {})|已添加图层“{}”（已选：{}）
Removed layer “{}” (selected: {})|已移除图层“{}”（已选：{}）
Layer “{}” is already selected (selected: {})|图层“{}”已被选中（已选：{}）
Only images, video, text, drawings and PSD layers can be duplicated|只能复制图片、视频、文本、绘画和 PSD 图层
A hidden layer can't be merged: turn on visibility for both layers|隐藏的图层无法合并：请打开两个图层的可见性
The layer changed: merge again|图层已改变：请重新合并
Merged down: the blended result is kept in the lower layer|已向下合并：混合结果保留在下方图层中
A PSD layer is already raster: draw, select and split parts right on it|PSD 图层已经是栅格图层：可以直接在上面绘画、选择和拆分部分
You can draw on an image layer or PSD layer: select one or create a New layer|可以在图片图层或 PSD 图层上绘画：请选择一个或创建新图层
PSD layer: first use Cut to new layer or Copy to new layer, then transform the part|PSD 图层：请先“剪切到新图层”或“复制到新图层”，再变换该部分
Select an image layer or PSD layer|请选择图片图层或 PSD 图层
The layer and its groups must be visible and unlocked|图层及其所在组必须可见且未锁定
Masked layers, mask layers and layers on a path aren't supported yet|暂不支持带蒙版的图层、蒙版图层和路径上的图层
A clipped layer sits above: the new layer would go under it and change the clipping|上方有剪贴图层：新图层会位于其下方并改变剪贴
The selection was made on another layer: select it or make the selection again|选区是在另一个图层上建立的：请选择该图层或重新建立选区
Group: effects apply to the whole group - on the canvas, in Play and export (keys on the group row). Below the group's own effects is the former shared chain of nested layers|组：效果作用于整个组——在画布上、播放和导出中（关键帧在组行上）。组自身效果下方是嵌套图层原来的共享效果链
Group: effects apply to the whole group - on the canvas, in Play and export (keys on the group row), regardless of the layers inside|组：效果作用于整个组——在画布上、播放和导出中（关键帧在组行上），与内部图层无关
Layer duplicated without animation|图层已复制，不含动画
Onion skin on: neighboring drawings, drawing layers or key animation (t ± step); long-press for depth, step, opacity and colors|洋葱皮已开启：相邻绘画、绘画图层或关键帧动画（t ± 步长）；长按设置深度、步长、不透明度和颜色
New frame length: {}|新帧长度：{}
New frame: {}, length {}|新帧：{}，长度 {}
Drawing layer length: {}|绘画图层长度：{}
Drawing length: {}|绘画长度：{}
No drawings in this direction|此方向没有绘画
Empty frame: there is no drawing here|空帧：这里没有绘画
Empty frame: a new drawing was created at frame {} - draw|空帧：已在第 {} 帧创建新绘画——开始画吧
New drawing “{}”: frames {}–{}, draw|新绘画“{}”：第 {}–{} 帧，开始画吧
The part was split into a new layer and moved: now you can move it separately|该部分已拆分到新图层并移动：现在可以单独移动它
back to back|首尾相接
back to back, gap {}|首尾相接，间隔 {}
cascade, step {}|阶梯，步长 {}
Stagger: {} clips, {}|错开：{} 个片段，{}
Stagger bottom to top: {} clips, {}|从下到上错开：{} 个片段，{}
Stagger: {} clips, {}; {} didn't fit in the project and stop at its end (increase the duration)|错开：{} 个片段，{}；{} 个放不进项目，停在项目结尾（请增加时长）
No flags: place a frame marker with the ⚑ button|没有旗标：用 ⚑ 按钮放置帧标记
The clip is already in place|片段已就位
Clip: frames {}–{} ({})|片段：第 {}–{} 帧（{}）
Step:|步长：
every|每帧
skip {}|跳过 {}
Onion skin during playback|播放时显示洋葱皮
Neighboring drawing layers (Drawing 1, Drawing 2…) too|也包括相邻的绘画图层（绘画 1、绘画 2…）
Works on a layer with frames (the + Frame button), on staggered drawing layers (ghosts are neighboring layers of the same group with their own clips) and on key animation. Settings are kept in the app settings and in the settings backup.|适用于带帧的图层（“+ 帧”按钮）、错开的绘画图层（残影是同组中带各自片段的相邻图层）以及关键帧动画。设置保存在应用设置和设置备份中。
< Frame|< 帧
Frame >|帧 >
+ Frame|+ 帧
Length:|长度：
One frame shorter|缩短一帧
One frame longer|延长一帧
New frame: {}|新帧：{}
Clip: flags and playhead|片段：旗标和播放头
Exact time…|精确时间…
Magnet (snap edges)|磁吸（吸附边缘）
Start to playhead|起点到播放头
End to playhead|终点到播放头
Trim left to playhead|左侧裁到播放头
Trim right to playhead|右侧裁到播放头
Start to flag|起点到旗标
End to flag|终点到旗标
Trim left to flag|左侧裁到旗标
Trim right to flag|右侧裁到旗标
Fit between flags|适配到旗标之间
Exact time|精确时间
Seconds|秒
Frames|帧
Start|起点
End|终点
Duration|时长
Frames {}–{}, duration {} fr. at {} fps|第 {}–{} 帧，时长 {} 帧，{} fps
Enter a number: 2.5, 2s, 48f or 1:05|输入数字：2.5、2s、48f 或 1:05
Suffixes: s - seconds, f - frames; comma or dot. The end is a boundary: a 2–5 s clip is visible up to the frame before 5 s.|后缀：s——秒，f——帧；逗号或点均可。终点是边界：2–5 秒的片段显示到 5 秒之前的那一帧。
Back to back|首尾相接
Cascade with offset|带偏移的阶梯
Gap between clips: {} fr.|片段间隔：{} 帧
Start offset of each next clip: {} fr.|每个后续片段的起点偏移：{} 帧
Direction: bottom to top (from the last selected)|方向：从下到上（从最后选择的开始）
Direction: top to bottom (in selection order)|方向：从上到下（按选择顺序）
Back to back: the next clip starts where the previous one ended (+ gap, minus - overlap). Cascade: starts shift by the step, lengths stay the same.|首尾相接：下一个片段从上一个结束处开始（+ 间隔，负值为重叠）。阶梯：起点按步长偏移，长度不变。
The layer has animation keys. How should it be copied?|该图层有动画关键帧。要如何复制？
With animation - a copy with all keys (transform, deformers, effects). Without animation - a clean layer without keys, posed as on the current frame.|带动画——复制所有关键帧（变换、变形器、效果）。不带动画——没有关键帧的干净图层，姿势与当前帧相同。
Without animation|不带动画
With animation|带动画
Could not move projects: {}|无法移动项目：{}
One frame shorter (hold)|缩短一帧（保持）
One frame longer (hold)|延长一帧（保持）
Import PSD, images, video or audio from “Actions” (top left); you can start drawing with the brush right away|从“操作”（左上角）导入 PSD、图片、视频或音频；也可以直接用画笔开始绘画
The project PSD is already split into layers: pick another PSD or “Actions” → “PSD into current project”|项目 PSD 已拆分为图层：请选择其他 PSD 或“操作”→“PSD 导入当前项目”
Bone layer created: the “Bones” mode and “+Bone” draw bones of this layer|已创建骨骼图层：“骨骼”模式和“+骨骼”绘制此图层的骨骼
Select a layer (or ⊕ → “Frame-by-frame animation (stepped)”): frame-by-frame animation lives on it|请选择图层（或 ⊕ →“逐帧动画（步进）”）：逐帧动画在该图层上进行
Animation layer “{}”: draw, “+ Frame” creates the next drawing|动画图层“{}”：开始画吧，“+ 帧”创建下一张绘画
Create a mesh first: “Auto mesh” or “+Pin” on the layer|请先创建网格：在图层上使用“自动网格”或“+图钉”
Mesh: select a layer and tap “Auto mesh”, or touch it with the “+Pin” tool|网格：选择图层并点按“自动网格”，或用“+图钉”工具触碰它
Bone mode: “+Bone” and a finger drag draw a bone|骨骼模式：“+骨骼”加手指拖动绘制骨骼
A one-minute tour of the editor: canvas in the middle, tools on the left, layers and properties on the right, timeline at the bottom. “Next” and “Back” flip the steps, “Skip” closes the tour. Details are in the other “Tutorials” lessons.|编辑器一分钟导览：中间是画布，左侧是工具，右侧是图层和属性，底部是时间轴。“下一步”和“上一步”翻页，“跳过”关闭导览。详细内容见“教程”中的其他课程。
The “Actions” menu|“操作”菜单
Top left: import PSD, SVG, images, sequences, video and sound, text, camera, canvas view, export and settings. Next to it are “Undo” and “Redo”.|左上角：导入 PSD、SVG、图片、序列、视频和声音，文本、摄像机、画布视图、导出和设置。旁边是“撤销”和“重做”。
“Transform” moves, rotates and scales; below it are Selection, Brush, Eraser, Smudge, Fill, Color Picker, Text, Path, Warp, Perspective and Liquify. In the “Bones” and “Mesh” modes their own tools appear at the top.|“变换”用于移动、旋转和缩放；下方是选择、画笔、橡皮擦、涂抹、填充、取色器、文本、路径、网格变形、透视和液化。在“骨骼”和“网格”模式下，顶部会出现各自的工具。
“Object” is regular layer work, “Bones” is the character skeleton, “Mesh” is a mesh with pins for soft image deformation.|“对象”用于常规图层操作，“骨骼”是角色骨架，“网格”是带图钉的网格，用于柔和地变形图像。
The “Layers” tab on the right: the eye hides, the lock locks, the ≡ handle on the right of a row reorders and puts the layer into a group. Hold a row for the layer menu. The ⊕ button above the list adds a new layer: “Drawing layer”, frame-by-frame animation, vector layer, group, background.|右侧的“图层”标签页：眼睛隐藏，锁锁定，行右侧的 ≡ 手柄可重新排序并把图层放进组。按住某行打开图层菜单。列表上方的 ⊕ 按钮添加新图层：“绘画图层”、逐帧动画、矢量图层、组、背景。
above the layer list|图层列表上方
The “Properties” tab: position, scale, rotation, color, “Crop” and “Effects” (blur, glow, Turbulent). Opacity “Opac.” and the blend mode (Multiply, Screen…) are below the layer list for the selected layer.|“属性”标签页：位置、缩放、旋转、颜色、“裁剪”和“效果”（模糊、发光、湍流）。所选图层的不透明度“不透明”和混合模式（正片叠底、滤色…）位于图层列表下方。
Select an object, put the playhead on a frame, change the object and tap “◆ Add Key”. Motion between keys is computed automatically; “Curves (Easing)” on the timeline toolbar sets the smoothness.|选择对象，把播放头放到某一帧，修改对象并点按“◆ 添加关键帧”。关键帧之间的运动会自动计算（补间动画）；时间轴工具栏上的“曲线（缓动）”设置平滑度。
Frame-by-frame animation|逐帧动画
Select a layer (or ⊕ → “Frame-by-frame animation (stepped)”): a drawings row appears below the playback bar. “+ Frame” adds the next blank drawing with the length “New frame: N” (you can drag the chip). “Length:” − / + changes the drawing length. “Onion skin” shows past drawings in red and future ones in green. Details are in the “Frame-by-frame animation” lesson.|选择图层（或 ⊕ →“逐帧动画（步进）”）：播放栏下方会出现绘画行。“+ 帧”添加下一张空白绘画，长度为“新帧：N”（可以拖动这个标签）。“长度：”− / + 改变绘画长度。“洋葱皮”用红色显示之前的绘画，用绿色显示之后的绘画。详细内容见“逐帧动画”课程。
drawings row below the playback bar (for the selected layer)|播放栏下方的绘画行（所选图层）
In the “Mesh” mode select a layer and tap “Auto mesh” - or touch the layer with the “+Pin” tool and the mesh is built automatically. Pins bend the image smoothly, like rubber: “+Pin” places a pin, “Pin” drags it.|在“网格”模式下选择图层并点按“自动网格”——或用“+图钉”工具触碰图层，网格会自动生成。图钉像橡皮一样平滑地弯曲图像：“+图钉”放置图钉，“图钉”拖动它。
Each topic in detail is in the cards below: canvas, text, frame-by-frame animation, bones, mesh, layers, lip sync, timeline.|每个主题的详细内容见下方卡片：画布、文本、逐帧动画、骨骼、网格、图层、口型同步、时间轴。
Drawings, frame length and onion skin|绘画、帧长度和洋葱皮
Frame-by-frame layer|逐帧动画图层
Tap ⊕ above the layer list and choose “Frame-by-frame animation (stepped)”. While the layer is selected, the drawings row is visible below the playback bar: “< Frame”, “Frame >”, “+ Frame”, “Duplicate frame”, “Delete frame”, “Length:” − / + and “New frame: N”.|点按图层列表上方的 ⊕ 并选择“逐帧动画（步进）”。选中该图层时，播放栏下方会显示绘画行：“< 帧”、“帧 >”、“+ 帧”、“复制帧”、“删除帧”、“长度：”− / + 和“新帧：N”。
⊕ button menu|⊕ 按钮菜单
First drawing|第一张绘画
Choose “Brush” and draw the first pose right on the canvas.|选择“画笔”，直接在画布上画出第一个姿势。
New frame length|新帧长度
The “New frame: N” chip is how many frames each new drawing holds. Drag it left or right with a finger: the number changes from 1 to 48 and is saved when you lift the finger. A tap opens a menu with a slider and quick values. 2 means animating “on twos”, 1 means “on ones”.|“新帧：N”标签表示每张新绘画持续多少帧。用手指向左或向右拖动它：数字在 1 到 48 之间变化，抬起手指时保存。点按会打开带滑块和快捷数值的菜单。2 表示“一拍二”，1 表示“一拍一”。
New frame: N|新帧：N
drawings row, at the end|绘画行，末尾
New frame|新帧
+ Frame: the next drawing|+ 帧：下一张绘画
“+ Frame” adds a blank drawing right after the current one, with the “New frame” length, and moves the playhead to it. Draw the next pose. Each drawing is a separate segment on the layer track.|“+ 帧”在当前绘画之后添加一张空白绘画，长度为“新帧”，并把播放头移到它上面。画出下一个姿势。每张绘画是图层轨道上的一个独立段。
drawings row|绘画行
Duplicate and delete|复制和删除
“Duplicate frame” copies the drawing under the playhead right after it, with the same length - handy for slightly adjusting a pose. “Delete frame” removes the drawing under the playhead; the last drawing of a layer cannot be deleted.|“复制帧”把播放头下的绘画以相同长度复制到其后——方便微调姿势。“删除帧”删除播放头下的绘画；图层的最后一张绘画不能删除。
Drawing length: − / + with hold|绘画长度：按住 − / +
“−” and “+” after “Length:” shorten or lengthen the drawing under the playhead by one frame. Hold the button and the length changes faster and faster (by 1, then by 2 and by 4 frames); release to stop. A drawing never overlaps the next one, and the whole series is undone with a single “Undo”. A short drawing leaves an empty gap: the layer is not visible there, and the brush starts a new drawing by itself.|“长度：”后的“−”和“+”把播放头下的绘画缩短或延长一帧。按住按钮，长度会越变越快（每次 1 帧，然后 2 帧、4 帧）；松开即停止。绘画不会覆盖下一张，整个连续操作只需一次“撤销”。短的绘画会留下空隙：那里图层不可见，画笔会自动开始一张新绘画。
drawings row, after “Length:”|绘画行，“长度：”之后
Moving between drawings|在绘画之间移动
“< Frame” and “Frame >” jump to the previous and next drawing. The “Previous frame” and “Next frame” arrows on the playback bar step one frame at a time; in “Settings” the “Forward/Backward: frames (otherwise drawings)” option switches them to jumping between drawings.|“< 帧”和“帧 >”跳到上一张和下一张绘画。播放栏上的“上一帧”和“下一帧”箭头每次移动一帧；在“设置”中，“前进/后退：帧（否则为绘画）”选项可把它们切换为在绘画之间跳转。
drawings row, on the left|绘画行，左侧
Drawings as separate layers|绘画作为独立图层
Each drawing can live on its own layer with its own clip (Drawing 1, Drawing 2… staggered). If the image has no drawings of its own, “+ Frame” creates a drawing layer above it, and its clip starts where the current one ends. “Duplicate frame” copies the layer right after it, “Length:” − / + change the clip length, “< Frame” and “Frame >” select the neighboring drawing layer.|每张绘画都可以放在自己的图层上，带有自己的片段（绘画 1、绘画 2… 错开）。如果图片没有自己的绘画，“+ 帧”会在其上方创建绘画图层，其片段从当前片段结束处开始。“复制帧”把图层复制到其后，“长度：”− / + 改变片段长度，“< 帧”和“帧 >”选择相邻的绘画图层。
Turn on “Onion skin” on the playback bar: neighboring drawings are shown semi-transparent - previous ones in red, next ones in green, the nearest one brighter. It works both on a layer with drawings and on drawing layers of one group.|打开播放栏上的“洋葱皮”：相邻的绘画以半透明显示——之前的为红色，之后的为绿色，最近的更亮。它既适用于带绘画的图层，也适用于同一组的绘画图层。
Onion skin settings|洋葱皮设置
Long-press the onion skin button: “Depth” (0-4 drawings before and after), “Opacity” and “Color” for each side, “Step” (every drawing or every 2nd-4th), “Onion skin during playback”, “Neighboring drawing layers… too”, “Falloff”, “Tint with color”, “Out of Pegs” and the “Tweening” section (onion skin for key animation). “Reset” restores the defaults.|长按洋葱皮按钮：“深度”（前后各 0-4 张绘画）、每一侧的“不透明度”和“颜色”、“步长”（每张或每隔 2-4 张）、“播放时显示洋葱皮”、“也包括相邻的绘画图层…”、“衰减”、“用颜色着色”、“脱离定位钉”以及“补间动画”部分（关键帧动画的洋葱皮）。“重置”恢复默认值。
long-press the onion skin button|长按洋葱皮按钮
Check it in motion|在运动中检查
“Play”: drawings change with their own lengths, empty gaps stay empty. Onion skin is visible during playback if “Onion skin during playback” is on. GIF and MP4 export shows the same segments.|“播放”：绘画按各自的长度切换，空隙保持为空。如果开启了“播放时显示洋葱皮”，播放时也能看到洋葱皮。GIF 和 MP4 导出显示相同的段落。
On twos (length 2) at 24 fps means 12 drawings per second: classic hand-drawn animation.|在 24 fps 下一拍二（长度 2）表示每秒 12 张绘画：经典的手绘动画。
Draw the key poses first, then add in-between poses, looking at the onion skin.|先画关键姿势，再参照洋葱皮添加中间画。
Drawings from older projects without a length hold until the next drawing, as before.|旧项目中没有长度的绘画会像以前一样保持到下一张绘画。
In the editor open “Actions” (top left) and choose the file type. An image is placed in the center of the canvas.|在编辑器中打开“操作”（左上角）并选择文件类型。图片会放在画布中央。
If nothing is selected, two fingers pan and zoom the view. To reset the view: “Reset canvas view” in “Actions” or double-tap the focus button on the top bar.|未选中任何内容时，双指平移和缩放视图。要重置视图：使用“操作”中的“重置画布视图”，或双击顶部栏的聚焦按钮。
the “Actions” menu|“操作”菜单
Go to the frame you need and tap “◆ Add Key” on the timeline.|转到需要的帧，在时间轴上点按“◆ 添加关键帧”。
Go to another frame, move the text and tap “◆ Add Key” again. The text will travel between the keys.|转到另一帧，移动文本，再次点按“◆ 添加关键帧”。文本会在关键帧之间移动。
Tap “Play”.|点按“播放”。
“Curves (Easing)” on the timeline toolbar changes how smooth the motion is.|时间轴工具栏上的“曲线（缓动）”改变运动的平滑程度。
Scroll down the left panel and choose “Warp”. A 4×4 grid (16 points) appears on the layer; “X divisions” and “Y divisions” make it denser.|向下滚动左侧面板并选择“网格变形”。图层上会出现 4×4 网格（16 个点）；“X 分段”和“Y 分段”可使其更密。
left panel, after “Path”|左侧面板，“路径”之后
Mesh: mesh and pins|网格：网格和图钉
Switch to the “Mesh” mode, select a layer and tap “Auto mesh” (“Standard” - fewer vertices, “High” - more). “+Pin” places pins (on a layer without a mesh the first touch builds one), “Pin” drags them, “Cut” cuts the mesh, “Brush” gently shifts vertices.|切换到“网格”模式，选择图层并点按“自动网格”（“标准”——顶点较少，“高”——顶点较多）。“+图钉”放置图钉（在没有网格的图层上，第一次触碰会生成网格），“图钉”拖动图钉，“剪切”切开网格，“画笔”轻轻移动顶点。
left panel in the “Mesh” mode|“网格”模式下的左侧面板
“Perspective” tilts a layer by its 4 corners. “Properties” → “Effects” → Turbulent Displace adds waviness and Line Boil. “Liquify” pushes image pixels with a finger.|“透视”按 4 个角倾斜图层。“属性”→“效果”→ 湍流置换增加波动和线条抖动。“液化”用手指推动图像像素。
Order, groups, swipes, multi-select|顺序、组、滑动、多选
Order and groups|顺序和组
Drag a row by the ≡ handle on the right: up and down reorders, onto a group makes the layer its child, onto a root layer takes it out of the group. A long press on the row itself opens the layer menu (rename, duplicate, merge down, create symbol…).|按住行右侧的 ≡ 手柄拖动：上下拖动重新排序，拖到组上使图层成为其子级，拖到根图层上把它移出组。长按行本身打开图层菜单（重命名、复制、向下合并、创建元件…）。
Swipes and multi-select|滑动和多选
Swiping a row to the left opens the layer menu, to the right adds the layer to the selection. The “Multi-select” button above the list turns on selecting several layers; “Delete selected”, “Merge into one layer” (the bottom layer keeps its animation) and “Group (folder)” appear below.|向左滑动某行打开图层菜单，向右滑动把图层加入选择。列表上方的“多选”按钮开启多个图层的选择；下方会出现“删除所选”、“合并为一个图层”（底部图层保留其动画）和“组（文件夹）”。
Opacity and blending|不透明度和混合
Select one layer: below the list you get “Opac.” (opacity), the blend mode button (Normal, Multiply, Screen…), “Alpha” (paint only over opaque pixels) and the “Clip” clipping mask.|选择一个图层：列表下方有“不透明”（不透明度）、混合模式按钮（正常、正片叠底、滤色…）、“锁透明”（锁定透明度：只在不透明像素上绘画）和“剪贴”（剪贴蒙版）。
The ⊕ button above the list: pixel, frame-by-frame animation, vector layer, group, background, camera, path layer and bone layer.|列表上方的 ⊕ 按钮：像素、逐帧动画、矢量图层、组、背景、摄像机、路径图层和骨骼图层。
The lock in a layer row protects it from accidental edits.|图层行中的锁可防止误编辑。
Turn on “Brush” and tap “New layer” in the brush panel: each mouth shape (A, O, M, Rest...) is drawn on its own layer.|打开“画笔”，在画笔面板中点按“新图层”：每个口型（A、O、M、Rest…）画在自己的图层上。
Turn on “Multi-select”, check the layers, press and hold a layer row and choose “Create symbol”. In the dialog choose “Layers as frames”: each layer becomes a symbol frame, and a marker with the layer name appears on that frame.|打开“多选”，勾选图层，按住图层行并选择“创建元件”。在对话框中选择“图层作为帧”：每个图层成为元件的一帧，该帧上会出现以图层名称命名的标记。
⊕ above the layer list → “Audio” (or “Actions” → “Audio (MP3, WAV)”). The project extends to the end of the sound automatically. The waveform is shown on the sound clip; dragging the playhead along the ruler plays a short snippet - this is how you find the start of each phoneme by ear.|图层列表上方的 ⊕ →“音频”（或“操作”→“音频（MP3、WAV）”）。项目会自动延长到声音结尾。声音片段上显示波形；沿标尺拖动播放头会播放一小段——用耳朵找到每个音素的开头。
⊕ button menu above the layer list|图层列表上方的 ⊕ 按钮菜单
Select the symbol on the main scene: in the “Properties” tab, “Time” section, tap “Pick marker”. A floating panel with pictures opens: drag it wherever you like, tuck it to the edge or close it with the cross. Stop the playhead on the sound and tap the mouth you need.|在主场景中选择元件：在“属性”标签页的“时间”部分点按“选择标记”。会打开带图片的浮动面板：把它拖到任意位置、收到边缘或用叉号关闭。把播放头停在声音上，点按需要的口型。
Tap “Box-select keys” next to “◆ Add Key”, draw a box around keys and drag - they move together. An action row appears: “Copy”, “Paste”, “Delete”, “Stretch ×2”, “Reverse”, shared curve.|点按“◆ 添加关键帧”旁的“框选关键帧”，在关键帧周围画框并拖动——它们会一起移动。会出现一行操作：“复制”、“粘贴”、“删除”、“拉伸 ×2”、“反转”、共享曲线。
Select several layers and tap “Stagger”: the clips line up end to end - the end of one matches the start of the next. Long press for settings: end to end with a gap or a cascade with an offset, and direction.|选择多个图层并点按“错开”：片段首尾相接排好——一个的结尾对齐下一个的开头。长按打开设置：带间隔的首尾相接或带偏移的阶梯，以及方向。
timeline toolbar (on a phone - “More” ⋮)|时间轴工具栏（手机上为“更多”⋮）
Clips to flags and playhead|片段对齐旗标和播放头
“Clip: flags and playhead” (ruler icon): start or end to the playhead or a flag, trimming, “Fit between flags” and “Exact time…” in seconds or frames.|“片段：旗标和播放头”（标尺图标）：起点或终点对齐播放头或旗标、裁剪、“适配到旗标之间”以及按秒或帧设置“精确时间…”。
timeline toolbar|时间轴工具栏
Frame markers|帧标记
“Frame marker” (flag) adds or removes a flag at the playhead; the neighboring buttons jump to the previous and next flag.|“帧标记”（旗标）在播放头处添加或移除旗标；相邻按钮跳到上一个和下一个旗标。
Drag the gray grip on the top edge of the timeline up or down. “Collapse timeline” (⏏) shrinks it to a single row.|上下拖动时间轴上边缘的灰色把手。“折叠时间轴”（⏏）把它缩成一行。
first timeline row, on the right|时间轴第一行，右侧
In “Actions” (or ⊕ above the layer list) choose “Camera (Pan & Zoom)”. The camera is a separate layer; its position and scale can be animated with keys.|在“操作”（或图层列表上方的 ⊕）中选择“摄像机（平移和缩放）”。摄像机是一个单独的图层；它的位置和缩放可以用关键帧制作动画。
Select the camera, change X, Y, Scale X or Scale Y in the “Properties” tab and set keys with “◆ Add Key”. Moving the view with your fingers without a selection does not change the export.|选择摄像机，在“属性”标签页中改变 X、Y、缩放 X 或缩放 Y，并用“◆ 添加关键帧”设置关键帧。未选中时用手指移动视图不会改变导出结果。
Snapping the playhead and clips|播放头和片段吸附
Tap “Magnet” on the timeline toolbar. While dragging, the playhead snaps to keys, markers and clip edges, and clip edges snap to flags, the playhead and edges of other clips.|点按时间轴工具栏上的“磁吸”。拖动时，播放头吸附到关键帧、标记和片段边缘，片段边缘吸附到旗标、播放头和其他片段的边缘。
Tap the button again to move the playhead and clips freely.|再次点按按钮即可自由移动播放头和片段。
Turn on “Multi-select”, check the layers and tap “Group (folder)”. A group rotates and scales around its own pivot.|打开“多选”，勾选图层并点按“组（文件夹）”。组围绕自己的轴心旋转和缩放。
“Bind to parent” in the “Properties” tab: the layer follows the parent's move, rotation and scale. All links are shown in the “Transform hierarchy” window.|“属性”标签页中的“绑定到父级”：图层跟随父级的移动、旋转和缩放。所有链接显示在“变换层级”窗口中。
The yellow marker on the canvas can be dragged; “Pivot to center” in the “Properties” tab puts the pivot in the center of the frame. The pivot is saved in the project and used in export.|画布上的黄色标记可以拖动；“属性”标签页中的“轴心居中”把轴心放到画面中央。轴心保存在项目中并用于导出。
Select a layer and set keys on different frames with the “◆ Add Key” button. Move keys with the “Box-select keys” tool; “Key list” shows all keys of the layer.|选择图层，用“◆ 添加关键帧”按钮在不同帧上设置关键帧。用“框选关键帧”工具移动关键帧；“关键帧列表”显示图层的所有关键帧。
Turn on “Show Motion Path” in “Settings”: the path of the layer pivot is drawn on the canvas. The path is not exported.|在“设置”中开启“显示运动路径”：画布上会绘制图层轴心的路径。路径不会导出。
Clip edges, split and extend|片段边缘、拆分和延长
Clip bounds change by dragging its edges on the timeline. “Split clip” (scissors) splits the clip at the playhead into two parts, “Extend clip” stretches the clips of the selected layers to the end of the scene or project.|在时间轴上拖动片段边缘可改变其范围。“拆分片段”（剪刀）在播放头处把片段拆成两部分，“延长片段”把所选图层的片段拉伸到场景或项目结尾。
The button is not visible right now: select a layer or open the right panel or mode (on a phone some timeline buttons are under “More” ⋮).|按钮现在不可见：请选择图层或打开右侧面板或相应模式（手机上部分时间轴按钮在“更多”⋮ 中）。
Merge into one layer|合并为一个图层
Group (folder)|组（文件夹）
Groups are not merged: open the group and check the layers inside it|组不会被合并：请打开组并检查其中的图层
The layer is locked|图层已锁定
A hidden layer is not merged: turn on the eye of every layer being merged|隐藏的图层不会被合并：请打开每个要合并图层的眼睛
The layers changed: merge again|图层已改变：请重新合并
Merged into “{}”, the animation is kept. The part of the upper layer outside the lower layer's frame was cut off (Undo restores it)|已合并到“{}”，动画保留。上方图层超出下方图层框的部分已被裁掉（撤销可恢复）
Merged into “{}”: the lower layer's animation is kept, the upper layers' keys froze at the current frame|已合并到“{}”：保留下方图层的动画，上方图层的关键帧冻结在当前帧
Merged into “{}”: the lower layer's keys, bones and deformers are kept|已合并到“{}”：保留下方图层的关键帧、骨骼和变形器
Merged into one layer “{}”|已合并为一个图层“{}”
Speed {}: clip {} → {} frames|速度 {}：片段 {} → {} 帧
Speed {}: clip {} → {} frames, the project was extended to the limit of {} frames|速度 {}：片段 {} → {} 帧，项目已延长到上限 {} 帧
Speed {}: the layer's keys and drawings were retimed, clip {} → {} frames, the project was extended to {} frames|速度 {}：图层的关键帧和绘画已重定时，片段 {} → {} 帧，项目已延长到 {} 帧
Speed {}: the layer's keys and drawings were retimed, clip {} → {} frames|速度 {}：图层的关键帧和绘画已重定时，片段 {} → {} 帧
Preparing Play…|正在准备播放…
Drag the clip edges on the timeline with a finger; drag the selected clip by its middle to move it. Speed 0.10x–3.0x: sound and video play their source faster or slower, an animated layer has all its keys, drawings and symbol time keys retimed (the clip stretches, the project is extended if needed). Reverse works for sound and video; Loop repeats the clip to the end of the project or scene.|用手指在时间轴上拖动片段边缘；按住所选片段中间拖动可移动它。速度 0.10x–3.0x：声音和视频以更快或更慢的速度播放源，动画图层的所有关键帧、绘画和元件时间关键帧都会重定时（片段拉伸，必要时项目会延长）。倒放适用于声音和视频；循环会重复片段直到项目或场景结束。
VibeToon: export finished|VibeToon：导出完成
VibeToon: export cancelled|VibeToon：导出已取消
VibeToon: export interrupted|VibeToon：导出已中断
VibeToon: export failed|VibeToon：导出失败
VibeToon: export waiting {} %|VibeToon：导出等待中 {} %
VibeToon: export waiting|VibeToon：导出等待中
Work is paused · return to VibeToon to continue|工作已暂停 · 返回 VibeToon 继续
Saved: {}|已保存：{}
The file was saved in the project folder|文件已保存在项目文件夹中
No file was written|未写入任何文件
Could not write the file|无法写入文件
Tap to open VibeToon|点按打开 VibeToon
The app was closed and the export stopped. Open the project and start the export again|应用已关闭，导出已停止。请打开项目并重新开始导出
The editor screen closed during the export. Start the export again|导出期间编辑器屏幕已关闭。请重新开始导出
The previous export did not finish: the system closed the app. Start the export again|上一次导出没有完成：系统关闭了应用。请重新开始导出
Wait for the export to finish or cancel it|请等待导出完成或取消导出
Export results|导出结果
Cancel export|取消导出
Export finished|导出完成
Export cancelled|导出已取消
Export interrupted|导出已中断
Export failed|导出失败
Project: {}|项目：{}
Open project|打开项目
Could not open the reference image|无法打开参考图
Drag to move the window|拖动以移动窗口
Reference|参考
Replace image|替换图片
Expand window|展开窗口
Collapse window|折叠窗口
Close reference|关闭参考
Drag to resize|拖动以调整大小
Reference window…|参考窗口…
Reference window|参考窗口
“Actions” → “Reference window…”: pick a sample image and it appears in a small window over the editor, keeping the pose, proportions and colors in view. Drag the window by its header, resize it with the corner, the dash button collapses it to a strip, the ✕ closes it. The reference never goes into the scene, the project or the export.|“操作”→“参考窗口…”：选择一张参考图，它会显示在编辑器上方的小窗口中，让姿势、比例和颜色一直在视野内。拖动标题栏移动窗口，拖动角调整大小，横线按钮把它折叠成一条，✕ 关闭。参考图永远不会进入场景、项目或导出。
A sample image over the canvas|画布上方的参考图
Open the window|打开窗口
Open “Actions” (top left) and choose “Reference window…”, then pick an image in the system file picker (PNG, JPEG or WebP). It appears in a small window over the editor.|打开“操作”（左上角）并选择“参考窗口…”，然后在系统文件选择器中选取图片（PNG、JPEG 或 WebP）。它会显示在编辑器上方的小窗口中。
Why it helps|有什么用
The sample stays in view: draw the pose, silhouette and proportions from it, check colors and details against a model sheet - without switching to the gallery or adding the picture to the project as a layer.|参考图始终在视野内：照着它画姿势、剪影和比例，对照设定图检查颜色和细节——无需切换到相册，也无需把图片作为图层加入项目。
Move and resize|移动和调整大小
Drag the window by the header labeled “Reference” - it stays on screen. The bottom-right corner resizes it, and the picture keeps its proportions. Put the window where it doesn't get in the way of drawing.|拖动标有“参考”的标题栏移动窗口——它始终留在屏幕上。右下角调整大小，图片保持比例。把窗口放在不妨碍绘画的位置。
Collapse, replace, close|折叠、替换、关闭
The dash button in the header collapses the window to a narrow strip, the square button expands it again. The image icon replaces the sample, the ✕ closes the window.|标题栏中的横线按钮把窗口折叠成窄条，方形按钮重新展开。图片图标替换参考图，✕ 关闭窗口。
Not part of the scene|不属于场景
The reference is just an interface window: it is not in the layers, on the canvas, in “Undo”, in the project file or in the export. When you switch to another project the window stays until you close it with the ✕.|参考图只是一个界面窗口：它不在图层、画布、“撤销”、项目文件或导出中。切换到其他项目时窗口会保留，直到你用 ✕ 关闭它。
The picture is scaled down to 1024 px on the long side, so the window uses almost no memory.|图片长边会缩小到 1024 像素，因此窗口几乎不占内存。
Need the sample inside the frame? Add it as a layer: “Actions” → “Image (PNG, JPG)”.|需要把参考图放进画面？把它作为图层添加：“操作”→“图片（PNG、JPG）”。
Drag to move the hint|拖动以移动提示
Collapse the hint|折叠提示
Expand the hint|展开提示
Close the lesson|关闭课程
Step {} of {}: {}|第 {}/{} 步：{}
Could not create the symbol: {}|无法创建元件：{}
“Layers as frames” needs at least two plain layers: symbol “Symbol {}” was created as a stack|“图层作为帧”至少需要两个普通图层：元件“元件 {}”已作为叠放创建
The project name cannot be empty|项目名称不能为空
Could not rename the project|无法重命名项目
Could not duplicate the project|无法复制项目
Could not delete the project|无法删除项目
Projects that could not be deleted: {}|无法删除的项目：{}
Maximum drawing length: {} frames|最大绘画长度：{} 帧
Select a layer to clear it|请选择要清除的图层
Only a drawing or vector layer can be cleared|只能清除绘画图层或矢量图层
Stop playback first|请先停止播放
The layer is already empty|图层已经是空的
Clear layer|清除图层
Clear the layer “{}”?|清除图层“{}”？
You can bring the drawing back with “Undo”|可以用“撤销”恢复绘画
Layer cleared: “Undo” brings the drawing back|图层已清除：“撤销”可恢复绘画
Smaller|更小
Larger|更大
Step {} of {}|第 {}/{} 步
Previous step|上一步
Next step|下一步
The drawing can't be read from video memory right now. Wait a second and try again.|现在无法从显存读取绘画。请稍等一秒再试。
The layer drawing could not be written to storage (no space or no access). Free up space and try again.|无法把图层绘画写入存储（空间不足或无权限）。请释放空间后重试。
The project file could not be written (no space or a storage error). Free up space and try again.|无法写入项目文件（空间不足或存储错误）。请释放空间后重试。
Saving is paused after a video memory failure so the project isn't damaged. Save a copy or leave.|显存故障后已暂停保存，以免项目损坏。请保存副本或退出。
Could not save the .tsproj backup: no space left|无法保存 .tsproj 备份：空间不足
Could not save the .tsproj backup: the file was not written|无法保存 .tsproj 备份：文件未写入
The .tsproj backup was saved from the last save: the latest edits are not included|.tsproj 备份来自上次保存：不包含最新的编辑
Please wait: a layer operation is running, then leave again|请稍候：图层操作正在进行，完成后再退出
The drawing isn't saved yet: the frame action was cancelled, the drawing is intact. Try again in a second|绘画尚未保存：帧操作已取消，绘画完好。请一秒后重试
Leave without the latest edits?|不保存最新编辑就退出？
Project not saved|项目未保存
Unsaved edits will be lost. The project will open as it was at the last save.|未保存的编辑将丢失。项目将按上次保存时的状态打开。
Save a .tsproj copy so you don't lose the project. The latest edits that could not be saved won't be in the copy.|请保存 .tsproj 副本以免丢失项目。无法保存的最新编辑不会包含在副本中。
Leave without edits|不保存退出
Retry saving|重试保存
Save .tsproj copy|保存 .tsproj 副本
Leave without the latest edits|不保存最新编辑就退出
Stay in the project|留在项目中
Too many Undo/Redo presses in a row: wait for them to finish|连续撤销/重做次数太多：请等待它们完成
Undo/Redo not applied: another operation is running. Try again|撤销/重做未执行：另一个操作正在进行。请重试
The frame changed during the operation: pixels unchanged|操作期间帧已改变：像素未改变
The fragment goes past the layer edge: make it smaller or cut it to a new layer|片段超出图层边缘：请缩小它或剪切到新图层
The whole fragment would leave the drawing: pixels unchanged|整个片段会移出绘画：像素未改变
The box is degenerate or the scale is out of range: pixels unchanged|变换框退化或缩放超出范围：像素未改变
Not enough memory for the operation; pixels unchanged|内存不足，无法执行操作；像素未改变
Operation not performed: pixels unchanged|操作未执行：像素未改变
The selection is on another layer: select that layer|选区在另一个图层上：请选择该图层
The frame drawing is still loading, try again|帧绘画仍在加载，请重试
The drawing size does not match the selection: select again|绘画尺寸与选区不符：请重新选择
Part of the fragment past the drawing edge was clipped (Undo restores it)|片段超出绘画边缘的部分已被裁掉（撤销可恢复）
On a frame-by-frame layer the fragment is moved and transformed right on the frame; it cannot be cut to a new layer yet|在逐帧动画图层上，片段直接在帧上移动和变换；暂时无法剪切到新图层
The layer changed: frame not added|图层已改变：帧未添加
The frame drawing was not loaded: not enough GPU memory. The layer shows the previous drawing|帧绘画未加载：GPU 内存不足。图层显示上一张绘画
No room for a new frame: the project has reached its maximum length|没有空间添加新帧：项目已达到最大长度
No room: the project has reached its maximum length|没有空间：项目已达到最大长度
{} · project extended to {} frames|{} · 项目已延长到 {} 帧
Drawing length: {} · following drawings shifted ({})|绘画长度：{} · 后续绘画已移动（{}）
The drawing cannot be moved here|绘画不能移到这里
Drawings swapped: {} ⇄ {}|绘画已交换：{} ⇄ {}
Drawing moved: {} → {}|绘画已移动：{} → {}
The pixels of this step were not restored: the drawing size changed|此步骤的像素未恢复：绘画尺寸已改变
Images imported: {}|已导入图片：{}
Images imported: {} of {}. Errors: {}|已导入图片：{} / {}。错误：{}
No images imported. Errors: {}|未导入图片。错误：{}
unsupported format (PNG or JPEG required)|不支持的格式（需要 PNG 或 JPEG）
GIF files are imported one at a time (animation)|GIF 文件一次导入一个（动画）
too many files at once|一次文件太多
the file is damaged or unreadable|文件已损坏或无法读取
not enough memory for the image|内存不足，无法加载图片
the project was closed during import|导入期间项目已关闭
Stroke interpolation|笔画插值
Soft|柔和
Strong|强
How touch points are joined. “Soft” (default, as before) is a smooth curve exactly through the points, “Strong” is even smoother: it damps hand jitter and slightly rounds sharp corners, “Off” uses straight segments (pixel art; fast arcs become polylines). Works with the brush, eraser, stabilization and symmetry; the ruler and gradient use exact points|触点的连接方式。“柔和”（默认，与以前相同）是精确经过各点的平滑曲线，“强”更平滑：抑制手抖并略微圆化尖角，“关”使用直线段（像素画；快速弧线会变成折线）。适用于画笔、橡皮擦、防抖和对称；标尺和渐变使用精确点
This device does not support OpenGL ES 3.0: the VibeToon canvas cannot run on it. Android 8.0+ with OpenGL ES 3.0 graphics is required (most devices since 2014)|此设备不支持 OpenGL ES 3.0：VibeToon 画布无法运行。需要 Android 8.0+ 和 OpenGL ES 3.0 图形（2014 年以来的大多数设备）
Open anyway|仍然打开
“Box-select keys”: draw around the key diamonds and an action row appears. “Copy” remembers the keys, “Cut” remembers and removes them, “Paste” places them starting at the playhead frame, “Duplicate” right after the selected ones. “Curves (Easing)” opens the smoothness graph: drag a node and its handles. Details are in the lesson on keys and graphs.|“框选关键帧”：圈住关键帧菱形，会出现一行操作。“复制”记住关键帧，“剪切”记住并删除，“粘贴”从播放头所在帧开始放置，“复制一份”放在所选关键帧之后。“曲线（缓动）”打开平滑度曲线图：拖动节点及其控制柄。详细内容见关键帧和曲线图课程。
“Duplicate” places a copy of the selected keys right after the last selected frame, handy for repeating a motion. Whatever you copied before stays: “Paste” still inserts the earlier keys. “Stretch ×2”, “Compress ÷2” and “Reverse” change the tempo and direction of the selected keys.|“复制一份”把所选关键帧的副本放在最后一个所选帧之后，方便重复动作。之前复制的内容保留：“粘贴”仍插入之前的关键帧。“拉伸 ×2”、“压缩 ÷2”和“反转”改变所选关键帧的节奏和方向。
“Copy curve” remembers the easing of the selected key, “Paste curve” gives it to all selected keys. In the graph window, the ⋮ menu in the title has “Copy”, “Paste” and “Save…” - the curve goes to “Presets” → “My curves” and is available in every project.|“复制曲线”记住所选关键帧的缓动，“粘贴曲线”把它赋给所有所选关键帧。在曲线图窗口中，标题栏的 ⋮ 菜单有“复制”、“粘贴”和“保存…”——曲线会进入“预设”→“我的曲线”，在每个项目中都可用。
“Copy” remembers the selected keys with all layer properties on those frames. “Cut” remembers and removes them. Place the playhead and tap “Paste”: the earliest key lands on the playhead frame and the spacing between keys is kept. If the target frames already have keys or the paste runs past the end of the project, nothing changes and a hint appears.|“复制”记住所选关键帧及这些帧上的所有图层属性。“剪切”记住并删除它们。放好播放头并点按“粘贴”：最早的关键帧落在播放头所在帧，关键帧之间的间距保持不变。如果目标帧已有关键帧或粘贴超出项目结尾，则不作更改并显示提示。
Paste onto another layer|粘贴到另一个图层
Select a shape, put the playhead on the first frame and tap “◆ Add Key”. Move the playhead further, move the shape and tap “◆ Add Key” again. Diamonds appear on the layer track: these are keys.|选择一个形状，把播放头放在第一帧并点按“◆ 添加关键帧”。把播放头往后移，移动形状，再次点按“◆ 添加关键帧”。图层轨道上会出现菱形：这些就是关键帧。
The selected node is yellow, with a red handle (In) and a blue one (Out). Your finger grabs the point closest to it, a touch right on the yellow node always grabs the node itself, and only that point moves until you lift the finger: neighbouring points stay put. Double-tap the line to add a node. Long-press a node without moving and release to delete it. Exact numbers go in the X and Y fields.|所选节点为黄色，带红色控制柄（入）和蓝色控制柄（出）。手指抓取离它最近的点，直接触碰黄色节点总是抓取节点本身，抬起手指前只有该点移动：相邻的点保持不动。双击线条添加节点。长按节点不移动再松开即可删除。精确数值填入 X 和 Y 字段。
Select keys|选择关键帧
Select one diamond: the “Properties” tab shows “Key curve” with the chips “Linear”, “Ease in”, “Ease out”, “Ease in-out”, “Step (Hold)” and “Graph…”. Only the transition from this key to the next one changes. For several keys at once use the “Shared curve” button in the action row.|选择一个菱形：“属性”标签页显示“关键帧曲线”，有“线性”、“缓入”、“缓出”、“缓入缓出”、“阶梯（保持）”和“曲线图…”标签。只改变从此关键帧到下一个关键帧的过渡。要一次设置多个关键帧，请使用操作行中的“共享曲线”按钮。
Each action is undone with a single “Undo”.|每个操作都可以用一次“撤销”撤回。
Symbol time keys (mouth markers, form changes) are copied with the same buttons, and their smoothness is set with the “Graph…” button in the action row.|元件时间关键帧（口型标记、形态切换）用同样的按钮复制，其平滑度用操作行中的“曲线图…”按钮设置。
Keys and graphs|关键帧和曲线图
Keys: copy, paste, graph|关键帧：复制、粘贴、曲线图
Copy keys and tune smoothness|复制关键帧并调整平滑度
Copy, Cut, Paste|复制、剪切、粘贴
The end nodes (start and finish) are fixed: only their handles can be dragged.|端点（起点和终点）是固定的：只能拖动它们的控制柄。
One key's curve and “Graph…”|单个关键帧的曲线和“曲线图…”
Curves (Easing): smoothness|曲线（缓动）：平滑度
Tap “Box-select keys” and draw around the diamonds with your finger, or long-press a diamond to add it to the selection. “Select all layer keys” takes every key of the selected layer. A short tap on a selected diamond deselects it, “✕ Deselect” deselects all.|点按“框选关键帧”并用手指圈住菱形，或长按菱形把它加入选择。“选择图层所有关键帧”选中所选图层的每个关键帧。短按已选菱形取消选择，“✕ 取消选择”全部取消。
Tap “Play”: the motion between keys follows the chosen curve. Key actions are unavailable during playback, so pause first.|点按“播放”：关键帧之间的运动遵循所选曲线。播放时关键帧操作不可用，请先暂停。
Your finger grabs the closest point and moves only that point until you lift it. Double-tap the line to add a node, long-press a node without moving to delete it. Drag the node and the red (In) / blue (Out) handles to make S-curves, springs and decay. Time → right, value ↑ up.|手指抓取最近的点，抬起前只移动该点。双击线条添加节点，长按节点不移动即可删除。拖动节点和红色（入）/蓝色（出）控制柄可做出 S 曲线、弹簧和衰减。时间 → 向右，数值 ↑ 向上。
Move a curve to other keys|把曲线用到其他关键帧
Set keys|设置关键帧
Put the playhead on a key and tap “Curves (Easing)” in the timeline toolbar (on a phone it is behind the “More” button). “Easing curve” opens: time to the next key runs to the right, the value goes up. “Presets” offer ready curves: Ease In (soft start), Ease Out (soft stop), Ease In-Out, Bounce, Elastic (spring).|把播放头放在关键帧上，点按时间轴工具栏中的“曲线（缓动）”（手机上在“更多”按钮后面）。会打开“缓动曲线”：到下一个关键帧的时间向右延伸，数值向上。“预设”提供现成曲线：缓入（柔和开始）、缓出（柔和停止）、缓入缓出、弹跳、弹性（弹簧）。
Copy the keys of one layer, select another layer and tap “Paste”: the motion moves over to it. This transfers the transform: position, rotation, scale. Keys of deformations (mesh, pins) and effects are not transferred to another layer: the paste is refused, a hint appears and nothing changes.|复制一个图层的关键帧，选择另一个图层并点按“粘贴”：动作就转移到它上面。转移的是变换：位置、旋转、缩放。变形（网格、图钉）和效果的关键帧不会转移到其他图层：粘贴会被拒绝，显示提示且不作更改。
You can grab a point near it rather than dead centre: it does not jump under the finger but travels along with it.|可以在点附近抓取，不必正中：它不会跳到手指下，而是跟着手指移动。
Nodes and handles on the graph|曲线图上的节点和控制柄
key action row (above the tracks)|关键帧操作行（轨道上方）
key action row|关键帧操作行
Brush created|画笔已创建
Copy created|副本已创建
Brush deleted|画笔已删除
No custom brushes to export|没有可导出的自定义画笔
Sandbox is full: tap Clear|试画区已满：点按“清除”
Brush not found|未找到画笔
Speed → thickness: {}|速度 → 粗细：{}
Speed → thickness|速度 → 粗细
100 is off. Below 100 a fast stroke gets thinner, above 100 thicker. The slider goes to 200; in the brush bar (Spd) you can set up to 500, or 1000 for airbrush and screentone. Speed is measured in screen dp and does not depend on zoom; pressure, tilt, stabilization and interpolation work together with it|100 为关闭。低于 100 时快速笔画变细，高于 100 时变粗。滑块最高 200；在画笔栏（速度）中最高可设 500，喷枪和网点可设 1000。速度按屏幕 dp 计算，与缩放无关；压力、倾斜、防抖和插值与它共同作用
Spd|速度
Brush studio…|画笔工作室…
Brush studio|画笔工作室
The brush studio is available in an open project|画笔工作室需在打开的项目中使用
Delete brush?|删除画笔？
New|新建
Import…|导入…
Export brush…|导出画笔…
Export all…|全部导出…
No custom brushes yet: New creates a brush from the current settings|还没有自定义画笔：“新建”用当前设置创建画笔
Sandbox: test canvas|试画区：测试画布
Draw here to try the brush|在这里绘画试试画笔
Reset brush|重置画笔
Basic|基本
Shape|形状
Jitter|抖动
Brush type|画笔类型
Pattern texture|图案纹理
Dynamics|动态
Start thickness|起笔粗细
End thickness|收笔粗细
Start opacity|起笔不透明度
End opacity|收笔不透明度
Start length|起笔长度
End length|收笔长度
Forced taper|强制笔锋
Without it only finger strokes taper; with a stylus pressure sets the thickness|关闭时只有手指笔画有笔锋；使用触控笔时由压力决定粗细
Tip|笔尖
Invert image|反转图像
Tip strength|笔尖强度
Initial angle|初始角度
Follow stroke rotation|跟随笔画旋转
Shape smoothing|形状平滑
Hardness|硬度
Spacing|间距
Sideways position|侧向位置
Within brush thickness|限制在画笔粗细内
Plain single-colour stamp|简单的单色笔印
Edges darker than the centre, strokes build up like watercolour|边缘比中心深，笔画像水彩一样叠加
Dual brush: the pattern texture shows inside every stamp (needs a pattern)|双重画笔：图案纹理显示在每个笔印内（需要图案）
Pattern|图案
Canvas|画布
Per stamp|每个笔印
Pattern opacity|图案不透明度
Lower limit|下限
Pattern smoothing|图案平滑
100 uses the global stylus setting. Below 100 a fast stroke gets thinner, above it thicker|100 使用全局触控笔设置。低于 100 快速笔画变细，高于 100 变粗
Speed → opacity|速度 → 不透明度
Speed → blur|速度 → 模糊
Pressure → thickness|压力 → 粗细
Pressure → opacity|压力 → 不透明度
Pressure → blur|压力 → 模糊
Pressure adjustment|压力调整
Min thickness|最小粗细
Max thickness|最大粗细
Blend mode|混合模式
The eraser always erases normally|橡皮擦总是正常擦除
Mono|单色
Watercolor|水彩
Dual|双重
Behind|背后
Choose image…|选择图片…
Texture not found: the brush draws without it|未找到纹理：画笔不使用纹理绘画
Brush texture is damaged: not a PNG|画笔纹理已损坏：不是 PNG
Brush texture: unsupported PNG (8-bit, non-interlaced required)|画笔纹理：不支持的 PNG（需要 8 位、非隔行）
Brush texture is too small (at least 4×4 px required)|画笔纹理太小（至少 4×4 像素）
Brush texture is too large (over 2048×2048 px)|画笔纹理太大（超过 2048×2048 像素）
Brush texture is damaged: PNG data cannot be read|画笔纹理已损坏：无法读取 PNG 数据
Brush texture is empty: the image has no shape|画笔纹理为空：图片没有形状
Not enough room for brush textures: delete unused brushes or use a smaller image|画笔纹理空间不足：请删除不用的画笔或使用更小的图片
File is too large (over 4 MB)|文件太大（超过 4 MB）
Landscape|横屏
Portrait|竖屏
Canvas preview|画布预览
UI scale: {}%|界面缩放：{}%
UI scale|界面缩放
Tablet: 90 to 125%|平板：90 到 125%
Phone, landscape: 80 to 110%|手机横屏：80 到 110%
Phone, portrait: 85 to 120%|手机竖屏：85 到 120%
Currently applied: {}% - more does not fit on this screen|当前应用：{}%——此屏幕放不下更大的值
Hide selection frame while drawing|绘画时隐藏选择框
The yellow frame of the selected layer stays hidden while the brush or eraser is active; selection and history are unchanged|画笔或橡皮擦启用时隐藏所选图层的黄色框；选择和历史记录不变
Lasso selection|套索选择
The “Lasso” chip above the canvas: circle the arm layers with a finger - all visible layers inside the outline get selected and outlined. Tap “Bind (…)” - the number in brackets is how many layers are selected; the cross next to it clears the selection.|画布上方的“套索”标签：用手指圈住手臂图层——轮廓内的所有可见图层都会被选中并描边。点按“绑定（…）”——括号中的数字是已选图层数；旁边的叉号清除选择。
The “Point select” chip: tap specific layers, neighbors are not picked up. A short tap adds or removes a layer, a long press (hold for half a second) only adds - so the selection cannot be cleared by accident. Dragging moves the canvas. Then “Bind (…)”.|“点选”标签：点按特定图层，不会选中相邻图层。短按添加或移除图层，长按（按住半秒）只添加——这样不会意外清空选择。拖动会移动画布。然后点按“绑定（…）”。
Binding works in Bind Pose mode; the bone is selected with the “Bones” tool.|绑定在绑定姿势模式下进行；用“骨骼”工具选择骨骼。
Bind (…)|绑定（…）
chip above the canvas while the “Lasso” tool is active|“套索”工具启用时画布上方的标签
above the canvas when layers are selected|选中图层时位于画布上方
Not visible right now: “{}” - {}|现在不可见：“{}”- {}
Lasso fill|套索填充
Lasso fill: outline an area - on release the outline closes and fills with the brush color|套索填充：圈出一个区域——松开时轮廓闭合并用画笔颜色填充
Brush color|画笔颜色
Erase|擦除
The previous fill is still being calculated, try again|上一次填充仍在计算，请重试
The canvas view changed while outlining: fill canceled|圈选时画布视图改变：填充已取消
The outline is too small or outside the layer: outline a larger area|轮廓太小或在图层外：请圈出更大的区域
Mute sound|静音
Unmute sound|取消静音
Finger: no pressure - "Pressure → …" have no effect; stroke ends taper by "Start length" and "End length"|手指：没有压力 -“压力 → …”无效；笔画两端按“起笔长度”和“收笔长度”收尖
Needs a tip image: "Choose image…" above|需要笔尖图片：上方的“选择图片…”
Needs a pattern image: "Choose image…" above|需要图案图片：上方的“选择图片…”
The angle shows on an image tip, a square or a flattened stamp (Aspect ratio below 100%)|角度在图片笔尖、方形或压扁的笔印（宽高比低于 100%）上可见
Works together with "Sideways position"|与“侧向位置”一起使用
Only a pen has pressure: no effect with a finger|只有笔有压力：用手指无效
A dual brush without a pattern draws like mono: choose an image on the "Pattern texture" tab|没有图案的双重画笔与单色相同：请在“图案纹理”标签页选择图片
Brush saved and selected: {}|画笔已保存并选中：{}
Brush studio: from the menu to a .vtbrush file|画笔工作室：从菜单到 .vtbrush 文件
Turn on the brush|打开画笔
Tap "Brush" on the toolbar: the brush panel appears above the canvas - size, opacity and the brush menu button. The lesson runs in a practice project, so feel free to mess up the canvas.|点按工具栏上的“画笔”：画布上方会出现画笔面板——大小、不透明度和画笔菜单按钮。课程在练习项目中进行，尽管随意画。
Brush menu|画笔菜单
The button with a stroke preview on the brush panel opens the brush menu: built-in and custom brushes. The lesson opens it for you.|画笔面板上带笔画预览的按钮打开画笔菜单：内置画笔和自定义画笔。课程会为你打开它。
brush panel above the canvas, the button with a stroke preview|画布上方的画笔面板，带笔画预览的按钮
Custom brushes: the ⋮ icon|自定义画笔：⋮ 图标
The brush menu has a ⋮ icon at the top right. Behind it are custom brushes: save current, import, export and the studio.|画笔菜单右上角有 ⋮ 图标。后面是自定义画笔：保存当前、导入、导出和工作室。
brush menu, the ⋮ icon at the top right|画笔菜单，右上角的 ⋮ 图标
In the ⋮ menu choose "Brush studio…". A window opens: custom brushes, a sandbox to try them and parameter tabs.|在 ⋮ 菜单中选择“画笔工作室…”。会打开一个窗口：自定义画笔、用来试画的试画区和参数标签页。
the ⋮ menu in the brush menu|画笔菜单中的 ⋮ 菜单
New brush|新画笔
"New" creates a brush from the current settings, "Duplicate" copies the selected one, "Delete" removes it. All edits stay a draft until you tap "Save".|“新建”用当前设置创建画笔，“复制”复制所选画笔，“删除”移除它。所有修改在点按“保存”之前都只是草稿。
brush studio, the button row at the top|画笔工作室，顶部按钮行
brush studio, below the sandbox|画笔工作室，试画区下方
The "Basic" tab: "Thickness", "Opacity", "Blur" and stroke ends - "Start thickness", "Start length", "End thickness", "End length". The ends taper with both a finger and a pen; with a pen the taper is also multiplied by pressure.|“基本”标签页：“粗细”、“不透明度”、“模糊”以及笔画两端 -“起笔粗细”、“起笔长度”、“收笔粗细”、“收笔长度”。手指和笔都会收尖；用笔时收尖还会乘以压力。
brush studio tabs|画笔工作室标签页
Tab parameters|标签页参数
brush studio, below the tabs|画笔工作室，标签页下方
The "Shape" tab: "Tip" → "Choose image…" makes the stamp from your image, "Tip strength" blends it with a circle. "Initial angle" and "Follow stroke rotation" turn the stamp, "Aspect ratio" flattens it, "Spacing" is the step between stamps: smaller is more solid.|“形状”标签页：“笔尖”→“选择图片…”用你的图片制作笔印，“笔尖强度”把它与圆形混合。“初始角度”和“跟随笔画旋转”转动笔印，“宽高比”压扁它，“间距”是笔印之间的步长：越小越实。
The "Jitter" tab: random variation of each stamp - "Sideways position" (with "Within brush thickness"), "Thickness", "Opacity", "Spacing", "Angle" and color: "Hue", "Saturation", "Brightness".|“抖动”标签页：每个笔印的随机变化 -“侧向位置”（配合“限制在画笔粗细内”）、“粗细”、“不透明度”、“间距”、“角度”以及颜色：“色相”、“饱和度”、“亮度”。
The "Brush type" tab: "Mono" is a plain stamp, "Watercolor" has a light center and a dark rim and strokes build up, "Dual" shows the pattern inside each stamp (needs a pattern image).|“画笔类型”标签页：“单色”是简单笔印，“水彩”中心浅边缘深且笔画叠加，“双重”在每个笔印内显示图案（需要图案图片）。
The "Pattern texture" tab: "Pattern" → "Choose image…". "Canvas" keeps the pattern on the paper, "Per stamp" moves it with the stamp. "Pattern opacity", "Lower limit", "Scale", "Angle", "Offset X" and "Offset Y" tune its look.|“图案纹理”标签页：“图案”→“选择图片…”。“画布”让图案固定在纸面上，“每个笔印”让它随笔印移动。“图案不透明度”、“下限”、“缩放”、“角度”、“偏移 X”和“偏移 Y”调整其外观。
The "Dynamics" tab: "Speed → thickness", "Speed → opacity", "Speed → blur" depend on how fast you draw. "Pressure → thickness", "Pressure → opacity" and "Pressure adjustment" work only with a pen: a finger has no pressure.|“动态”标签页：“速度 → 粗细”、“速度 → 不透明度”、“速度 → 模糊”取决于绘画速度。“压力 → 粗细”、“压力 → 不透明度”和“压力调整”只对笔有效：手指没有压力。
The "Settings" tab: "Min thickness" and "Max thickness" limit the stamp at any pressure and speed; "Blend mode" is how the stroke lies on the drawing: "Normal", "Add", "Screen", "Behind".|“设置”标签页：“最小粗细”和“最大粗细”限制任意压力和速度下的笔印；“混合模式”决定笔画如何叠在绘画上：“正常”、“添加”、“滤色”、“背后”。
Sandbox|试画区
Draw on the white area - this is the sandbox: the stroke uses the draft brush and the project does not change. After any slider the test strokes redraw by themselves. "Clear" wipes the area, "Reset brush" restores all parameters to defaults. In portrait, "Collapse sandbox" hides the area - more room for the sliders.|在白色区域绘画——这是试画区：笔画使用草稿画笔，项目不会改变。调整任意滑块后，测试笔画会自动重绘。“清除”擦掉区域，“重置画笔”把所有参数恢复为默认值。竖屏时，“收起试画区”会隐藏该区域，为滑块腾出更多空间。
brush studio, the white area|画笔工作室，白色区域
below the sandbox|试画区下方
Save and draw|保存并绘画
"Save" stores the brush and selects it for the canvas right away. Close the window with "Done" and draw: the brush also appears in the brush menu.|“保存”存储画笔并立即为画布选中它。用“完成”关闭窗口后开始绘画：画笔也会出现在画笔菜单中。
brush studio, right of the title|画笔工作室，标题右侧
.vtbrush file|.vtbrush 文件
"Export brush…" saves the selected brush as a .vtbrush file with its tip and pattern images, "Export all…" saves all custom brushes, "Import…" adds brushes from a file. This is how you share brushes and move them to another device.|“导出画笔…”把所选画笔连同笔尖和图案图片保存为 .vtbrush 文件，“全部导出…”保存所有自定义画笔，“导入…”从文件添加画笔。这样就能分享画笔或把它们移到其他设备。
A studio slider moves only when you rest your finger on it first and then drag sideways: a quick swipe in any direction scrolls the parameter list and does not change values.|工作室的滑块只有先把手指放在上面再横向拖动时才会移动：任意方向的快速滑动会滚动参数列表，不会改变数值。
The hint under a slider explains why it does not affect the stroke right now: no image, a round stamp or a finger without pressure.|滑块下方的提示说明它现在为何不影响笔画：没有图片、圆形笔印或手指没有压力。
The ends taper with both a finger and a pen: with a pen the taper is multiplied by pressure|手指和笔都会收尖：用笔时收尖会乘以压力
Pen: pressure sets thickness and opacity, the stroke ends taper by "Start length" and "End length"|笔：压力决定粗细和不透明度，笔画两端按“起笔长度”和“收笔长度”收尖
Select a raster layer with a drawing|请选择有绘画的栅格图层
Axis lock|锁定轴
Nothing to mirror: the layer is empty or the reflection falls outside it|没有可镜像的内容：图层为空或镜像落在图层之外
The axis is locked: remove the lock to rotate it|轴已锁定：解除锁定才能旋转
Symmetry axis locked|对称轴已锁定
Symmetry axis unlocked: in edit mode you can move and rotate it|对称轴已解锁：在编辑模式下可以移动和旋转它
Mirror existing layer|镜像现有图层
Axis rotation, °|轴旋转，°
Layer mirrored about the symmetry axis|图层已按对称轴镜像
Turn on symmetry first: X axis, Y axis, both or radial|请先开启对称：X 轴、Y 轴、双轴或径向
“Alpha lock” is on: turn it off to mirror the layer|“锁定透明度”已开启：关闭后才能镜像图层
Easing|缓动
Overshoot|过冲
Physics|物理
Bezier|贝塞尔
Sine: ease in|正弦：缓入
Sine: ease out|正弦：缓出
Sine: S-curve|正弦：S 曲线
Quad: ease in|二次：缓入
Quad: ease out|二次：缓出
Quad: S-curve|二次：S 曲线
Cubic: ease in|三次：缓入
Cubic: ease out|三次：缓出
Cubic: S-curve|三次：S 曲线
Expo: ease in|指数：缓入
Expo: ease out|指数：缓出
Expo: S-curve|指数：S 曲线
Anticipation at start|开始时预备动作
Overshoot at end|结束时过冲
Anticipation and overshoot|预备动作和过冲
Bounce|弹跳
Elastic|弹性
Spring|弹簧
Oscillation|振荡
Curve actions|曲线操作
Overshoot: +{}|过冲：+{}
Anticipation: -{}|预备动作：-{}
This is a physics curve: its shape is computed by a formula. To move nodes by hand, convert it to nodes.|这是物理曲线：形状由公式计算。要手动移动节点，请把它转换为节点。
Convert to nodes|转换为节点
Curves saved with “Save…” in the window menu will appear here|用窗口菜单中“保存…”保存的曲线会显示在这里
Oscillation between two keys is computed by a formula - no need to duplicate keys.|两个关键帧之间的振荡由公式计算——无需复制关键帧。
Pick a type: the key curve becomes a physics curve; tune the parameters below.|选择类型：关键帧曲线会变为物理曲线；在下方调整参数。
Bounce height|弹跳高度
Number of bounces|弹跳次数
Frequency (oscillations)|频率（振荡次数）
Damping|阻尼
Reset parameters|重置参数
Liquify: pick a layer and drag; undo a stroke with the Undo button|液化：选择图层并拖动；用撤销按钮撤回一笔
Overshoot and physics|过冲和物理
The value can go above 100 % and below 0 % - that is overshoot and anticipation; the grid is labeled in percent. The “Presets” tab has groups of ready shapes, “Physics” has bounce, elastic, spring and oscillation between two keys: amplitude, frequency and damping are set with sliders, no need to duplicate keys.|数值可以高于 100 % 或低于 0 %——这就是过冲和预备动作；网格以百分比标注。“预设”标签页有成组的现成形状，“物理”提供两个关键帧之间的弹跳、弹性、弹簧和振荡：振幅、频率和阻尼用滑块设置，无需复制关键帧。
On a wide screen the graph is on the left and the parameters on the right; in phone portrait the parameters are below the graph.|宽屏上曲线图在左、参数在右；手机竖屏时参数在曲线图下方。
Brush, eraser, fill and symmetry|画笔、橡皮擦、填充和对称
Tap “Brush” on the left panel and draw on the canvas. The “Brush panel” appears above the canvas: size, opacity, hardness and the color circle. The lesson runs in a practice project - feel free to make a mess.|点按左侧面板上的“画笔”并在画布上绘画。画布上方会出现“画笔面板”：大小、不透明度、硬度和颜色圆圈。课程在练习项目中进行——尽管随意画。
Brush panel|画笔面板
above the canvas when the brush or eraser is on|画笔或橡皮擦开启时位于画布上方
Eraser and undo|橡皮擦和撤销
“Eraser” erases with the same gesture as the brush, with its own size and hardness. To draw again, tap “Brush”. “Undo” on the top bar removes an extra stroke.|“橡皮擦”用与画笔相同的手势擦除，有自己的大小和硬度。要重新绘画，点按“画笔”。顶部栏的“撤销”去掉多余的一笔。
Fill and lasso fill|填充和套索填充
“Fill” paints a closed area with the brush color in one tap. “Lasso fill” fills the shape you outline with your finger: the outline closes itself when you lift it. Handy for flat color areas and shadows.|“填充”一次点按就用画笔颜色填满闭合区域。“套索填充”填充你用手指圈出的形状：抬起手指时轮廓自动闭合。适合平涂色块和阴影。
Smudge and color picker|涂抹和取色器
“Smudge” drags paint along your finger as if it were wet. “Color Picker” picks a color from the canvas with a tap - it becomes the brush color right away.|“涂抹”像颜料未干一样沿手指拖动颜色。“取色器”点按即可从画布取色——立即成为画笔颜色。
Ready-made and custom brushes|现成画笔和自定义画笔
The “Brushes” button with a stroke preview on the brush panel opens ready-made brushes and your own. How to build a brush with its own shape, texture and dynamics is covered in the separate “Custom brush” lesson.|画笔面板上带笔画预览的“画笔”按钮打开现成画笔和你自己的画笔。如何制作有独特形状、纹理和动态的画笔，见单独的“自定义画笔”课程。
Axis symmetry|轴对称
On the brush panel, “Guides” opens a menu (the lesson opens it for you). “Symmetry: vertical axis” mirrors the stroke left and right, “Symmetry: horizontal axis” - top and bottom, “Symmetry: both axes” - to four sides.|在画笔面板上，“参考线”打开菜单（课程会为你打开）。“对称：垂直轴”左右镜像笔画，“对称：水平轴”上下镜像，“对称：双轴”镜像到四个方向。
brush panel above the canvas|画布上方的画笔面板
the “Guides” menu on the brush panel|画笔面板上的“参考线”菜单
Axis lock and rotation|锁定轴和旋转
With “Edit guides” you can drag the axis on the canvas and rotate it by its handle. “Axis lock” pins it so it can’t be moved by accident, and “Axis rotation, °” sets the exact angle. If symmetry is off, the lesson turns on the vertical axis.|用“编辑参考线”可以在画布上拖动轴并用其手柄旋转。“锁定轴”把它固定，防止误移，“轴旋转，°”设置精确角度。如果对称已关闭，课程会开启垂直轴。
brush panel, when symmetry is on|画笔面板，对称开启时
brush panel, when the axis is not locked|画笔面板，轴未锁定时
Radial symmetry|径向对称
“Symmetry: radial” repeats the stroke in a circle around the center - for mandalas, flowers and snowflakes. “Rays” sets the number of copies, from 2 to 12. The lesson turns radial symmetry on for you.|“对称：径向”围绕中心循环重复笔画——适合曼陀罗、花朵和雪花。“射线”设置副本数，从 2 到 12。课程会为你开启径向对称。
brush panel, with radial symmetry|画笔面板，径向对称时
Mirror an existing drawing|镜像现有绘画
“Mirror existing layer” copies what is already drawn to the other side of the axis - for when half a character was drawn without symmetry. It is one action: a single “Undo” removes it. Locked and vector layers are not changed.|“镜像现有图层”把已画的内容复制到轴的另一侧——适用于半个角色是在没有对称时画的情况。这是一个操作：一次“撤销”即可撤回。锁定的图层和矢量图层不会改变。
Reset and what’s next|重置和下一步
“Reset guides” turns off symmetry and grids. Next: the “Custom brush” lesson about the brush builder and the “Frame-by-frame animation” lesson on bringing drawings to life.|“重置参考线”关闭对称和网格。下一步：介绍画笔构建器的“自定义画笔”课程，以及让绘画动起来的“逐帧动画”课程。
brush panel, when guides or symmetry are on|画笔面板，参考线或对称开启时
Size, opacity and hardness change by dragging the field on the brush panel; on a phone, hold your finger on the field first.|在画笔面板的字段上拖动可改变大小、不透明度和硬度；手机上请先把手指按在字段上。
Symmetry stays on until you turn it off: the No symmetry item in the guides menu.|对称会一直开启，直到你关闭它：参考线菜单中的“无对称”项。
Tweening (key animation)|补间动画（关键帧动画）
Onion skin for key animation|关键帧动画的洋葱皮
Ghosts:|残影：
Every N frames|每 N 帧
On neighboring keys|在相邻关键帧上
Frames between ghosts:|残影之间的帧数：
Motion path and key points|运动路径和关键点
Tweening: select a layer or group with keys - ghosts show where the object will be in N frames and where it was N frames ago (or at neighboring keys), with Bezier curves, overshoot and physics. A ghost is a light copy without effects or deformations, so FPS does not drop during Play and scrubbing. Tapping a ghost selects the layer itself.|补间动画：选择带关键帧的图层或组——残影显示对象 N 帧后会在哪里、N 帧前在哪里（或在相邻关键帧上），包括贝塞尔曲线、过冲和物理。残影是不含效果和变形的轻量副本，因此播放和拖动时间轴时 FPS 不会下降。点按残影会选中图层本身。
Select a shape with keys and turn on “Onion skin”: copies show where it was (red) and where it will be (green) - with curves and physics. Long-press the button: “Onion skin for key animation”, “Every N frames” or “On neighboring keys”, “Depth” and colors. “Motion path and key points” draws the path with key points.|选择带关键帧的形状并开启“洋葱皮”：副本显示它曾在哪里（红色）和将去哪里（绿色）——包括曲线和物理。长按按钮：“关键帧动画的洋葱皮”、“每 N 帧”或“在相邻关键帧上”、“深度”和颜色。“运动路径和关键点”绘制带关键点的路径。
playback bar; long-press for settings|播放栏；长按打开设置
A ghost is a light copy without effects or deformations: FPS does not drop while scrubbing or during Play. Tapping a ghost selects the shape itself.|残影是不含效果和变形的轻量副本：拖动时间轴或播放时 FPS 不会下降。点按残影会选中形状本身。
Brushes imported: {}, skipped with a damaged texture: {}|已导入画笔：{}，因纹理损坏跳过：{}
Drawing selection cleared|已清除绘画选择
Drawings selected: {} - “Copy” or “Cut”|已选绘画：{} -“复制”或“剪切”
Copying drawings works on a frame-by-frame layer (for a drawing layer use “Duplicate frame”)|复制绘画适用于逐帧动画图层（绘画图层请使用“复制帧”）
Drawings copied: {}|已复制绘画：{}
You cannot cut all drawings: the layer must keep at least one|不能剪切所有绘画：图层至少要保留一张
Drawings cut: {}|已剪切绘画：{}
The drawing clipboard is empty: use “Copy” or “Cut” first|绘画剪贴板为空：请先“复制”或“剪切”
The drawings in the clipboard are from another project|剪贴板中的绘画来自另一个项目
Pasting drawings works on a frame-by-frame layer (for a drawing layer use “Duplicate frame”)|粘贴绘画适用于逐帧动画图层（绘画图层请使用“复制帧”）
No room to paste: the maximum project length is reached|没有空间粘贴：已达到项目最大长度
The layer changed: drawings were not pasted|图层已改变：绘画未粘贴
Drawings pasted: {} from frame {}|已粘贴绘画：{}，从第 {} 帧开始
Properties: sliders and numbers|属性：滑块和数值
Select a shape and open “Properties”. At the top is a row of tabs: “Transform”, “Crop”, “Effects”; if the row does not fit, slide your finger sideways along it. To change a parameter, drag anywhere along its row: left for less, right for more, the number on the right updates at once. A vertical swipe scrolls the list and does not touch the values.|选择一个形状并打开“属性”。顶部是一行标签页：“变换”、“裁剪”、“效果”；如果一行放不下，用手指沿它横向滑动。要改变参数，沿其所在行任意位置拖动：向左减小，向右增大，右侧的数字立即更新。竖向滑动会滚动列表，不会改变数值。
properties tab row, right panel|属性标签页行，右侧面板
properties tab row|属性标签页行
right panel, below the properties tabs|右侧面板，属性标签页下方
Move a drawing|移动绘画
Drag a drawing’s segment on the layer track by its middle. The drawing under the playhead moves at once, any other one after a short hold (a quick swipe scrolls the timeline). The narrow edges of the segment change its length. Drop it on the start of another drawing to swap them. One “Undo” reverts the move.|按住图层轨道上绘画段的中间拖动。播放头下的绘画会立即移动，其他绘画需短暂按住（快速滑动会滚动时间轴）。段的窄边改变其长度。把它放到另一张绘画的开头可交换两者。一次“撤销”即可撤回移动。
Copy and paste drawings|复制和粘贴绘画
A long press on a drawing without moving selects it in blue, another one deselects it; this way you can select several. “Copy drawings” stores the selected ones or the drawing under the playhead, “Cut drawings” also removes them. “Paste drawings” places copies at the playhead (inside a drawing - right after it), the following ones shift.|长按绘画不移动会用蓝色选中它，再次长按取消选择；这样可以选择多张。“复制绘画”存储所选绘画或播放头下的绘画，“剪切绘画”还会删除它们。“粘贴绘画”把副本放在播放头处（在某张绘画内部时放在其后），后面的绘画顺延。
Copy drawings|复制绘画
Cut drawings|剪切绘画
Paste drawings|粘贴绘画
drawings row, after “Delete frame”|绘画行，“删除帧”之后
Paste and cut are reverted with one “Undo”; drawings are pasted as copies, the originals stay unchanged.|粘贴和剪切可用一次“撤销”撤回；绘画以副本形式粘贴，原件保持不变。
Not on screen now: “{}” ({}) - {}|现在不在屏幕上：“{}”（{}）- {}
Arrows to hidden buttons in lessons|课程中指向隐藏按钮的箭头
Tutorial Arrows|教程箭头
The lesson shows an arrow at the panel edge when the button is scrolled out of view; it does not block touches|按钮滚出视野时，课程会在面板边缘显示箭头；它不会阻挡触摸
Selected: {} ✕|已选：{} ✕
“{}” is further right, past the edge of the “{}”: swipe along the panel from right to left - the buttons move left and it appears|“{}”在更右边，超出“{}”的边缘：沿面板从右向左滑动——按钮左移后它就会出现
“{}” is further left, past the edge of the “{}”: swipe along the panel from left to right - the buttons move right and it appears|“{}”在更左边，超出“{}”的边缘：沿面板从左向右滑动——按钮右移后它就会出现
“{}” is further down, past the edge of the “{}”: swipe along the panel from bottom to top - the list moves up and it appears|“{}”在更下方，超出“{}”的边缘：沿面板从下向上滑动——列表上移后它就会出现
“{}” is further up, past the edge of the “{}”: swipe along the panel from top to bottom - the list moves down and it appears|“{}”在更上方，超出“{}”的边缘：沿面板从上向下滑动——列表下移后它就会出现
switch the mode at the top to “Bones”|把顶部的模式切换为“骨骼”
switch the mode at the top to “Mesh”|把顶部的模式切换为“网格”
open the brush studio: brush bar above the canvas → brush menu → ⋮|打开画笔工作室：画布上方的画笔栏 → 画笔菜单 → ⋮
select a layer in the list or on the timeline - the drawings row appears above the tracks|在列表或时间轴上选择图层——绘画行会出现在轨道上方
select a layer with keys on the timeline - the row appears above the tracks|在时间轴上选择带关键帧的图层——该行会出现在轨道上方
choose the “Lasso” tool in the left panel|在左侧面板中选择“套索”工具
choose the “Brush” tool in the left panel - the brush bar appears above the canvas|在左侧面板中选择“画笔”工具——画笔栏会出现在画布上方
open the right panel (the “Right panel” button at the top or the handle at the right edge of the canvas) and the needed tab|打开右侧面板（顶部的“右侧面板”按钮或画布右边缘的把手）和需要的标签页
open the “Actions” menu (☰ at the top)|打开“操作”菜单（顶部的 ☰）
expand the timeline (drag its handle up); on a phone some buttons are under “More” ⋮|展开时间轴（向上拖动其把手）；手机上部分按钮在“更多”⋮ 中
select a layer on the canvas or in the layers list|在画布或图层列表中选择图层
Fine adjustment|微调
brush studio|画笔工作室
left panel|左侧面板
brush menu|画笔菜单
bar above the canvas|画布上方的栏
brush bar|画笔栏
Loop ×{}|循环 ×{}
No loop|不循环
Repeat|重复
Ping-pong|往返
Offset|偏移
Cycles|周期
No overshoot or anticipation|无过冲或预备动作
The curve shape repeats over the span up to the next key - no need to duplicate keys. Nodes, presets and physics edit one cycle.|曲线形状在到下一个关键帧的区间内重复——无需复制关键帧。节点、预设和物理编辑的是一个周期。
Repeat: every cycle starts again from this key's value to the next one - it jumps back at the seams (sawtooth).|重复：每个周期都从此关键帧的值重新走到下一个关键帧——在接缝处跳回（锯齿）。
Ping-pong: even cycles run back along the same curve - no jumps at the seams.|往返：偶数周期沿同一曲线反向运行——接缝处没有跳变。
Offset: every cycle continues from where the previous one ended - the value moves to the next key in steps.|偏移：每个周期从上一个周期结束处继续——数值分步走向下一个关键帧。
An even number of ping-pong cycles brings the motion back to the start: the value will jump at the next key. Choose an odd number to reach the next key smoothly.|偶数个往返周期会让运动回到起点：数值会在下一个关键帧处跳变。选择奇数可平滑到达下一个关键帧。
The cyan line on the graph is the whole span with its cycles; dashes mark the cycle seams.|曲线图上的青色线是带周期的整个区间；虚线标出周期接缝。
choose a loop mode: “Repeat”, “Ping-pong” or “Offset” - the slider appears below them|选择循环模式：“重复”、“往返”或“偏移”——滑块会出现在它们下方
open the “Bezier” tab; a physics curve has no nodes - tap “Convert to nodes”|打开“贝塞尔”标签页；物理曲线没有节点——点按“转换为节点”
open the graph window: put the playhead on a key ◆ (or select keys) and tap “Curves (Easing)” on the timeline toolbar (on a phone - under “More” ⋮)|打开曲线图窗口：把播放头放在关键帧 ◆ 上（或选择关键帧），点按时间轴工具栏上的“曲线（缓动）”（手机上在“更多”⋮ 中）
Graph window|曲线图窗口
In the “Easing curve” window the horizontal axis is time from this key to the next, the vertical axis is the value: 0 % is this key's value, 100 % is the next key's. The grid is labelled in percent. Quick shapes sit above the tabs: a tap changes the curve at once. Everything applies immediately; “Done” just closes the window.|在“缓动曲线”窗口中，横轴是从此关键帧到下一个关键帧的时间，纵轴是数值：0 % 是此关键帧的值，100 % 是下一个关键帧的值。网格以百分比标注。快捷形状位于标签页上方：点按即可立即改变曲线。一切即时生效；“完成”只是关闭窗口。
Graph|曲线图
graph window: on the left or at the top|曲线图窗口：左侧或顶部
Quick shapes|快捷形状
graph window, above the tabs|曲线图窗口，标签页上方
graph window, at the bottom|曲线图窗口，底部
The buttons of this and the next steps are in the open graph window: open it with “Curves (Easing)” or “Shared curve”.|此步骤和后续步骤的按钮都在打开的曲线图窗口中：用“曲线（缓动）”或“共享曲线”打开它。
The “Bezier” tab. The selected node is yellow, with a red handle (In) and a blue one (Out). Your finger takes the nearest point and only it moves until you lift - neighbouring points stay put. Double-tap the line for a new node. Long-press a node without moving and release to delete it. Exact numbers - the X and Y fields under the tabs.|“贝塞尔”标签页。所选节点为黄色，带红色控制柄（入）和蓝色控制柄（出）。手指抓取最近的点，抬起前只有它移动——相邻的点保持不动。双击线条添加新节点。长按节点不移动再松开即可删除。精确数值——标签页下方的 X 和 Y 字段。
graph window, tabs|曲线图窗口，标签页
X and Y fields|X 和 Y 字段
graph window, “Bezier” tab|曲线图窗口，“贝塞尔”标签页
Overshoot and anticipation|过冲和预备动作
Pull the blue handle above 100 % - the motion shoots past the next key and comes back (overshoot); the red one below 0 % - a wind-up before the start (anticipation). The line above the quick shapes shows overshoot and anticipation in percent. While your finger is on the graph the window stays still; after you lift, the grid smoothly widens so the whole curve is visible.|把蓝色控制柄拉到 100 % 以上——运动会冲过下一个关键帧再返回（过冲）；把红色控制柄拉到 0 % 以下——开始前先蓄力（预备动作）。快捷形状上方的一行以百分比显示过冲和预备动作。手指在曲线图上时窗口保持不动；抬起后网格平滑扩展，使整条曲线可见。
Overshoot line|过冲行
graph window, above the quick shapes|曲线图窗口，快捷形状上方
A ready-made overshoot is the quick shape “Overshoot at end”.|现成的过冲是快捷形状“结束时过冲”。
The “Physics” tab: “Bounce”, “Elastic”, “Spring” and “Oscillation” are computed by a formula between two keys - no need to duplicate keys. Sliders set amplitude, frequency and damping. To tweak the shape by hand later, tap “Convert to nodes” on the “Bezier” tab.|“物理”标签页：“弹跳”、“弹性”、“弹簧”和“振荡”在两个关键帧之间按公式计算——无需复制关键帧。滑块设置振幅、频率和阻尼。之后要手动微调形状，请在“贝塞尔”标签页点按“转换为节点”。
Physics types|物理类型
graph window, “Physics” tab|曲线图窗口，“物理”标签页
Presets and your own curves|预设和你的曲线
The “Presets” tab holds groups of ready-made shapes: basic, easing, overshoot and physics. The ⋮ menu in the window header: “Copy”, “Paste”, “Save…” and “Reset”. A saved curve appears in “My curves” in every project - together with its loop, if one is on.|“预设”标签页有成组的现成形状：基础、缓动、过冲和物理。窗口标题栏的 ⋮ 菜单：“复制”、“粘贴”、“保存…”和“重置”。保存的曲线会出现在每个项目的“我的曲线”中——如果开启了循环，也会一起保存。
graph window, ⋮ in the header|曲线图窗口，标题栏中的 ⋮
Loop between keys|关键帧之间循环
The “Loop” tab: the curve shape repeats over the span up to the next key - no new keys needed. Nodes, presets and physics edit one cycle, while the cyan line on the graph shows the whole span and dashes mark the cycle seams. A key with a loop gets a small cyan ring on the timeline.|“循环”标签页：曲线形状在到下一个关键帧的区间内重复——无需新建关键帧。节点、预设和物理编辑的是一个周期，曲线图上的青色线显示整个区间，虚线标出周期接缝。带循环的关键帧在时间轴上有一个小青色圆环。
To loop a motion over the whole clip, put the second key at its end and set the number of cycles.|要让动作在整个片段上循环，把第二个关键帧放在片段结尾并设置周期数。
Loop modes|循环模式
“Repeat” - every cycle starts again from this key to the next, jumping back at the seams (sawtooth). “Ping-pong” - even cycles run back along the same curve, with no jumps. “Offset” - every cycle continues from where the previous one ended: the value climbs to the next key in steps. “No loop” turns the loop off.|“重复”——每个周期都从此关键帧重新走到下一个关键帧，在接缝处跳回（锯齿）。“往返”——偶数周期沿同一曲线反向运行，没有跳变。“偏移”——每个周期从上一个周期结束处继续：数值分步升到下一个关键帧。“不循环”关闭循环。
Loop mode|循环模式
graph window, “Loop” tab|曲线图窗口，“循环”标签页
Number of cycles|周期数
The “Cycles” slider goes from 2 to 99; the − and + buttons change it by one. One slider move is one “Undo” entry. For “Ping-pong” an odd number lands exactly on the next key, an even one brings the motion back to the start - there will be a jump at the key, and the window warns you. Tap “Play” and check.|“周期”滑块从 2 到 99；− 和 + 按钮每次改变 1。滑块的一次移动对应一条“撤销”记录。对于“往返”，奇数正好落在下一个关键帧上，偶数会让运动回到起点——关键帧处会跳变，窗口会提醒你。点按“播放”检查。
graph window, “Loop” tab, under the modes|曲线图窗口，“循环”标签页，模式下方
The slider appears once a loop mode is chosen.|选择循环模式后才会出现滑块。
graph window|曲线图窗口
Chroma key (green)|色度键（绿幕）
JPEG cannot store transparency: the background will be white. Choose PNG to keep transparency.|JPEG 无法保存透明度：背景将为白色。要保留透明度请选择 PNG。
Each frame is a PNG (with a transparent background if enabled), all in one ZIP. For video with alpha choose “MOV (alpha)”.|每帧都是一张 PNG（启用时背景透明），全部打包为一个 ZIP。需要带透明通道的视频请选择“MOV（alpha）”。
MP4 cannot store transparency: the transparent project background is filled with the chosen color. For transparent video choose “MOV (alpha)”; for animation, GIF or a PNG sequence.|MP4 无法保存透明度：透明的项目背景会用所选颜色填充。需要透明视频请选择“MOV（alpha）”；动画可选 GIF 或 PNG 序列。
MP4 background fill|MP4 背景填充
Not enough memory to extend the layer: the stroke stays within the old bounds|内存不足，无法扩展图层：笔画保留在原边界内
The layer is not loaded yet; the stroke stays within the old bounds|图层尚未加载；笔画保留在原边界内
Could not extend the layer: the stroke stays within the old bounds|无法扩展图层：笔画保留在原边界内
The frame drawing is still saving; the stroke stays within the old bounds|帧绘画仍在保存；笔画保留在原边界内
Could not extend the layer drawings: the stroke stays within the old bounds|无法扩展图层绘画：笔画保留在原边界内
Project background: transparent. PNG, GIF and MOV export will keep transparency|项目背景：透明。PNG、GIF 和 MOV 导出会保留透明度
Project background changed: the canvas and export use the new color|项目背景已更改：画布和导出使用新颜色
Layer transform handles|图层变换控制柄
A frame with handles around the selected layer: corners scale, sides stretch, the round handle rotates (15° steps). Scaling is around the pivot|所选图层周围带控制柄的框：角缩放，边拉伸，圆形控制柄旋转（15° 步进）。缩放以轴心为中心
Project background|项目背景
Custom background color…|自定义背景颜色…
Add a “Background” layer (you can paint a texture)|添加“背景”图层（可以绘制纹理）
The background changes immediately on the canvas and in export and is saved in the project (.tsproj). Transparent background: PNG, GIF and MOV keep transparency; MP4 and JPEG fill it with the chosen color. You can undo the change.|背景会立即在画布和导出中改变，并保存在项目（.tsproj）中。透明背景：PNG、GIF 和 MOV 保留透明度；MP4 和 JPEG 用所选颜色填充。此更改可以撤销。
Finish drawing|结束绘画
Round brush button|圆形画笔按钮
Ruler and symmetry|标尺和对称
Setting unavailable|设置不可用
Tool settings|工具设置
Finger (smudge)|手指（涂抹）
Drawing bar|绘画栏
Full bar|完整栏
Draw over the canvas|在画布上绘画
Stabilizer|防抖
This tool has no settings: use gestures right on the canvas|此工具没有设置：直接在画布上使用手势
Simplify and finish|简化和结束
Simplify bar|简化栏
Higher values give smoother lines but more lag behind your finger|数值越高线条越平滑，但越落后于手指
Clean canvas|干净画布
The top right corner of the clean canvas has two round buttons. “Draw over the canvas” turns on the drawing bar; tapping it again returns to plain viewing. “Exit full screen” brings back all editor panels. The lesson opens the clean canvas for you.|干净画布右上角有两个圆形按钮。“在画布上绘画”开启绘画栏；再次点按返回普通浏览。“退出全屏”恢复所有编辑器面板。课程会为你打开干净画布。
At the bottom: “Tools” (fill, lasso, finger, color picker, text), “Tool settings”, the “Color” wheel in the center and “Layers”. At the top: “Undo” and “Ruler and symmetry”. Brushes, symmetry and layers are the same as in the normal mode.|底部：“工具”（填充、套索、手指、取色器、文本）、“工具设置”、中间的“颜色”色轮和“图层”。顶部：“撤销”和“标尺和对称”。画笔、对称和图层与普通模式相同。
On the clean canvas two fingers rotate and zoom the view, while one finger or the stylus draws - just like in the normal mode.|在干净画布上，双指旋转和缩放视图，单指或触控笔绘画——与普通模式一样。
top round buttons while drawing over the canvas|在画布上绘画时顶部的圆形按钮
top bar, on the right (on a phone - in the ⋮ menu)|顶部栏右侧（手机上在 ⋮ 菜单中）
turn on full screen (the “Full screen” button at the top), then the round brush button in the top right corner|开启全屏（顶部的“全屏”按钮），然后点按右上角的圆形画笔按钮
turn on full screen with the “Full screen” button on the top bar (on a phone - under “More” ⋮)|用顶部栏的“全屏”按钮开启全屏（手机上在“更多”⋮ 中）
drawing bar at the bottom, center|底部绘画栏，中间
drawing bar at the bottom, left|底部绘画栏，左侧
drawing bar at the bottom, left of the color wheel|底部绘画栏，色轮左侧
drawing bar at the bottom, right|底部绘画栏，右侧
drawing bar at the bottom, right of the color wheel|底部绘画栏，色轮右侧
drawing bar at the bottom, at the right edge|底部绘画栏，右边缘
top right corner in full screen|全屏时的右上角
This is not a VibeToon brush QR code|这不是 VibeToon 画笔二维码
The brush QR code is damaged: scan it again|画笔二维码已损坏：请重新扫描
The QR code is from a newer VibeToon version: update the app|该二维码来自更新版本的 VibeToon：请更新应用
No QR code found in the picture: shoot it larger and straighter|图片中没有找到二维码：请拍得更大更正
Brush “{}” was imported without its texture: it is neither in the QR code nor on this device. Load the .vtbrush package with this brush to get the texture|画笔“{}”导入时没有纹理：二维码和本设备中都没有。请加载包含此画笔的 .vtbrush 包以获取纹理
Brush from QR code added: {}|已添加二维码中的画笔：{}
Brush QR code saved|画笔二维码已保存
Could not save the QR code|无法保存二维码
Brush via QR code|通过二维码传画笔
“QR code…” shows the QR code of the selected brush: another device scans it right off the screen, and the picture can be shared or saved. “From QR code…” reads a QR code from a camera shot or a picture. A large texture does not fit in a QR code - a .vtbrush file carries the brush with it.|“二维码…”显示所选画笔的二维码：另一台设备可以直接从屏幕上扫描，图片也可以分享或保存。“从二维码…”从相机拍摄或图片中读取二维码。大纹理放不进二维码——.vtbrush 文件可以连同纹理一起传送画笔。
QR code…|二维码…
From QR code…|从二维码…
Brush QR code|画笔二维码
The brush does not fit in a QR code: transfer it as a .vtbrush package|画笔放不进二维码：请用 .vtbrush 包传送
Scan it in VibeToon on another device: “Brush studio…” → “Import…” → “From QR code (picture)”|在另一台设备的 VibeToon 中扫描：“画笔工作室…”→“导入…”→“从二维码（图片）”
The texture did not fit in the QR code ({}): the recipient will get the brush without it. To send the brush with its texture, share the .vtbrush package|纹理放不进二维码（{}）：对方会收到不含纹理的画笔。要连同纹理发送，请分享 .vtbrush 包
Save PNG…|保存 PNG…
Brush from QR code|从二维码导入画笔
Shoot the QR code large and straight with the camera, or pick a picture with it (a screenshot, a received PNG)|用相机把二维码拍得大而正，或选择包含二维码的图片（截图、收到的 PNG）
Take a photo|拍照
The brush is added to your own; existing ones stay unchanged|画笔会添加到你的画笔中；现有画笔保持不变
Share…|分享…
Choose a picture|选择图片
drawing bar at the bottom|底部绘画栏
{} · project shortened to {} frames|{} · 项目已缩短为 {} 帧
Camera: move the camera right and the scene in the frame moves left; zoom in and everything gets bigger. This is camera logic, not a bug: the scene stays, the view moves|摄像机：摄像机向右移，画面中的场景就向左移；放大时一切都变大。这是摄像机的逻辑，不是错误：场景不动，视角在动
Layers and sliders|图层和滑块
Drawing layer|绘画图层
“Layers” panel on the clean canvas, top|干净画布上的“图层”面板，顶部
Layer types and the Camera layer|图层类型和摄像机图层
Which layer to pick and how the camera works|选哪种图层，摄像机如何工作
Where to add a layer|在哪里添加图层
The ⊕ button above the layer list opens the menu of types. A beginner usually needs only “Drawing layer”: an empty transparent layer for the brush and eraser.|图层列表上方的 ⊕ 按钮打开类型菜单。初学者通常只需要“绘画图层”：供画笔和橡皮擦使用的空白透明图层。
Drawing and frame-by-frame animation|绘画和逐帧动画
A drawing layer holds one drawing, you move it with keys. “Frame-by-frame animation (stepped)” is a layer where every frame has its own drawing: “+ Frame” on the timeline, frame length, onion skin. Details - the “Frame-by-frame animation” lesson.|绘画图层包含一张绘画，用关键帧移动它。“逐帧动画（步进）”是每帧都有自己绘画的图层：时间轴上的“+ 帧”、帧长度、洋葱皮。详细内容见“逐帧动画”课程。
Frame-by-frame animation (stepped)|逐帧动画（步进）
drawings row under the playback bar|播放栏下方的绘画行
Vector layer, text and pictures|矢量图层、文本和图片
A “Vector” layer stores lines as curves: you can edit them without losing quality. Text, pictures, video and sound are added from the “Actions” menu and become layers too.|“矢量”图层把线条存储为曲线：编辑时不损失画质。文本、图片、视频和声音从“操作”菜单添加，也会成为图层。
Groups and symbols|组和元件
A “Group” (folder) gathers layers: you can move, hide and animate them together. “Create symbol” in the layer menu turns layers into a symbol - a reusable object with its own time, for example a mouth for lip sync.|“组”（文件夹）汇集图层：可以一起移动、隐藏它们并制作动画。图层菜单中的“创建元件”把图层变成元件——一个有自己时间的可复用对象，例如用于口型同步的嘴巴。
long press on a layer row|长按图层行
Masks and clipping|蒙版和剪贴
“Add layer mask” hides part of a layer: the eraser on the mask hides, the brush brings it back. “Clip” shows a layer only where the layer below is painted - handy for shadows and highlights.|“添加图层蒙版”隐藏图层的一部分：在蒙版上用橡皮擦隐藏，用画笔恢复。“剪贴蒙版”只在下方图层已绘制的地方显示图层——适合画阴影和高光。
under the layer list when one layer is selected|选中一个图层时位于图层列表下方
Helper layers|辅助图层
“Path layer” sets a trajectory for other layers, “Bone layer (Bones)” is a skeleton for a character, “Transform Layer (null)” is an invisible holder: layers linked to it repeat its motion. These layers are not drawn in the export.|“路径图层”为其他图层设置轨迹，“骨骼图层（骨骼）”是角色的骨架，“变换图层（空）”是不可见的容器：链接到它的图层重复它的运动。这些图层在导出中不会被绘制。
Camera layer|摄像机图层
“Camera (Pan & Zoom)” is the viewer's look at the scene. It is not drawn: the frame shows what the camera sees. A project has one camera; X and Y move it, Scale zooms, Rotation rolls it.|“摄像机（平移和缩放）”是观众看场景的视角。它不会被绘制：画面显示摄像机看到的内容。一个项目只有一台摄像机；X 和 Y 移动它，缩放用于推拉，旋转让它倾斜。
⊕ button menu or “Actions”|⊕ 按钮菜单或“操作”
Why the scene moves the other way|为什么场景反方向移动
Move the camera right and the scene in the frame moves left; move it up and the scene goes down; zoom in and everything gets bigger. This is camera logic, not a bug or an inversion: the scene stays in place, the view moves. Films are shot the same way: to put the hero further left in the frame, the camera pans right.|摄像机向右移，画面中的场景就向左移；向上移，场景就向下；放大时一切都变大。这是摄像机的逻辑，不是错误或反转：场景留在原地，视角在动。电影也是这样拍的：要让主角在画面中更靠左，摄像机就向右摇。
right panel, next to the “Layers” tab|右侧面板，“图层”标签页旁边
How to animate the camera|如何为摄像机制作动画
Select the camera, press “◆ Add Key” on frame 0, go to another frame, change X, Y or Scale in the “Properties” tab and add a key again. The camera glides smoothly between the keys; the smoothness is set in “Curves (Easing)”.|选择摄像机，在第 0 帧按“◆ 添加关键帧”，转到另一帧，在“属性”标签页中改变 X、Y 或缩放，再次添加关键帧。摄像机在关键帧之间平滑移动（补间动画）；平滑度在“曲线（缓动）”中设置。
The camera hint in the “Properties” tab reminds you: the scene in the frame moves the opposite way - that is how it should be.|“属性”标签页中的摄像机提示提醒你：画面中的场景向相反方向移动——这是正常的。
Moving the view with your fingers on the canvas does not move the camera and does not change the export - it is only your view in the editor.|在画布上用手指移动视图不会移动摄像机，也不会改变导出——这只是你在编辑器中的视角。
The ⊕ button above the list: “Drawing layer”, “Frame-by-frame animation (stepped)”, vector layer, group, background, camera, path layer and bone layer.|列表上方的 ⊕ 按钮：“绘画图层”、“逐帧动画（步进）”、矢量图层、组、背景、摄像机、路径图层和骨骼图层。
Auto timeline length|自动时间轴长度
The project length follows the last drawing or layer: extend it past the end and the project grows, shorten it at the end and it shrinks. Undo reverts both|项目长度跟随最后一张绘画或图层：把它延长到结尾之后项目就变长，在结尾缩短它项目就变短。撤销可还原两者
Folder for layers|图层文件夹
An empty transparent layer: paint with the brush, erase with the eraser|空白透明图层：用画笔绘画，用橡皮擦擦除
A layer where every frame has its own drawing: “+ Frame” on the timeline|每帧都有自己绘画的图层：时间轴上的“+ 帧”
A group: put layers into it to move and hide them together|组：把图层放进去，可以一起移动和隐藏
Frame-by-frame|逐帧动画
Folder|文件夹
No layers yet: press “Drawing layer”|还没有图层：点按“绘画图层”
Project length follows by itself|项目长度自动跟随
Drag the edge of the last clip or drawing past the end of the timeline and the project gets longer; shorten it at the end and it shrinks. The length in the header changes right while you drag, “Undo” brings the old one back. Turn it off in “Duration and FPS” → “Auto timeline length”.|把最后一个片段或绘画的边缘拖过时间轴结尾，项目就变长；在结尾缩短它，项目就变短。拖动时标题中的长度会实时变化，“撤销”可恢复原长度。可在“时长和 FPS”→“自动时间轴长度”中关闭。
“Duration and FPS” window|“时长和 FPS”窗口
“Layers” panel on the clean canvas|干净画布上的“图层”面板
under the layer list|图层列表下方
“Full screen” on the top bar hides all editor panels: only the canvas stays, and you can freely rotate and zoom it with two fingers. Handy for viewing the whole drawing - and for drawing right in this view. On a phone the button hides in the ⋮ menu - the lesson points at it with a pulsing arrow. The rotation angle shows below the top buttons: tap it to reset to 0°.|顶部栏的“全屏”隐藏所有编辑器面板：只留下画布，可以用双指自由旋转和缩放。适合查看整幅绘画——也可以直接在这个视图中绘画。手机上该按钮藏在 ⋮ 菜单中——课程会用脉动箭头指向它。旋转角度显示在顶部按钮下方：轻点即可恢复为0°。
“Layers” opens a large panel: every layer has a thumbnail, an eye, a lock and its opacity in percent; at the bottom there is a slider with − and + and the actions. “Drawing layer” adds an empty layer, the ⋮ menu next to it adds a vector layer and a group (folder). On a phone in landscape the size and opacity sliders sit in one row with the bottom bar. The lesson opens the panel itself.|“图层”打开大面板：每个图层都有缩略图、眼睛、锁和不透明度百分比；底部有带 − 和 + 的滑块以及操作。“绘画图层”添加空白图层，旁边的 ⋮ 菜单添加矢量图层和组（文件夹）。手机横屏时，大小和不透明度滑块与底部栏位于同一行。课程会自动打开面板。
The “Simplify bar” arrow leaves only the brush, the eraser swap, color and exit at the bottom - more room for the canvas; the up arrow brings the full bar back. “Finish drawing” hides the bar and returns to plain viewing of the clean canvas.|“简化栏”箭头只在底部保留画笔、橡皮擦切换、颜色和退出——给画布留出更多空间；向上箭头恢复完整栏。“结束绘画”隐藏栏并返回干净画布的普通浏览。
Blending, Alpha Lock and Clip|混合模式、锁定透明度和剪贴蒙版
Under the layer list: “Blend mode” (Normal, Multiply, Overlay, Darken, Lighten and more), “Alpha lock” - the brush paints only over what is already drawn, “Clipping mask” - the layer shows only inside the layer below it. Select a layer first. The lesson opens the layers panel itself.|图层列表下方：“混合模式”（正常、正片叠底、叠加、变暗、变亮等），“锁定透明度”——画笔只在已画的内容上绘画，“剪贴蒙版”——图层只在下方图层内部显示。请先选择图层。课程会自动打开图层面板。
“Layers” panel on the clean canvas, under the list|干净画布上的“图层”面板，列表下方
Brush window|画笔窗口
For the brush and the eraser “Tool settings” opens the “Brushes” window: a brush list with stroke previews and sliders for size, opacity, hardness, smoothing and speed → thickness. The − and + buttons fine-tune, “Reset” restores the settings of the chosen brush. The lesson opens the window itself. The window sits below the round corner buttons, so they stay reachable.|对于画笔和橡皮擦，“工具设置”打开“画笔”窗口：带笔画预览的画笔列表，以及大小、不透明度、硬度、平滑度和速度 → 粗细滑块。− 和 + 按钮用于微调，“重置”恢复所选画笔的设置。课程会自动打开窗口。窗口位于角落圆形按钮下方，这些按钮仍可点击。
window over the clean canvas|干净画布上方的窗口
“Brushes” window|“画笔”窗口
“Brushes” window, under the sliders|“画笔”窗口，滑块下方
Eraser and gradient|橡皮擦和渐变
“Brush ↔ Eraser” on the bottom bar swaps the brush for the eraser and back with one tap. “Gradient” in the “Tools” menu: draw a line - the brush color fades smoothly to transparent from start to end. The lesson opens the menu itself.|底部栏上的“画笔 ↔ 橡皮擦”一次点按就在画笔和橡皮擦之间切换。“工具”菜单中的“渐变”：画一条线——画笔颜色从起点到终点平滑过渡到透明。课程会自动打开菜单。
drawing bar at the bottom, right of the brush button|底部绘画栏，画笔按钮右侧
“Tools” menu on the clean canvas|干净画布上的“工具”菜单
Brush ↔ Eraser|画笔 ↔ 橡皮擦
Smoothing|平滑度
Fine-tune…|微调…
Vector layer|矢量图层
Lines and shapes stay smooth at any zoom|线条和形状在任意缩放下都保持平滑
Layer lock|图层锁定
Overlay|叠加
Darken|变暗
Lighten|变亮
Soft light|柔光
Color dodge|颜色减淡
Color burn|颜色加深
mesh panel above the canvas|画布上方的网格面板
Layer order|图层顺序
Drag a row by the “≡” handle on the right: up or down changes the order, dropping it on a folder puts the layer inside. At the top and bottom edge the list scrolls by itself. A new layer appears right above the selected one, and the list scrolls to it. The lesson opens the panel itself.|按住右侧的“≡”手柄拖动行：向上或向下改变顺序，拖到文件夹上会把图层放进去。拖到列表顶部或底部边缘时，列表会自动滚动。新图层出现在所选图层正上方，列表会自动滚动到它。课程会自动打开面板。
“Layers” panel on the clean canvas, on the right of a layer row|干净画布上的“图层”面板，图层行右侧
Put the playhead on a key and tap “Curves (Easing)” in the timeline toolbar (on a phone the lesson opens the row under the ⋮ button itself). “Easing curve” opens: time to the next key runs to the right, the value goes up. “Presets” offer ready curves: Ease In (soft start), Ease Out (soft stop), Ease In-Out, Bounce, Elastic (spring).|把播放头放在关键帧上，点按时间轴工具栏中的“曲线（缓动）”（手机上课程会自动展开 ⋮ 按钮下的那一行）。会打开“缓动曲线”：到下一个关键帧的时间向右延伸，数值向上。“预设”提供现成曲线：缓入（柔和开始）、缓出（柔和停止）、缓入缓出、弹跳、弹性（弹簧）。
The “Cycles” slider goes from 2 to 99; the − and + buttons change it by one. One slider move is one “Undo” entry. For “Ping-pong” an odd number lands exactly on the next key, an even one brings the motion back to the start - there will be a jump at the key, and the window warns you. Tap “Done” and check Play.|“周期”滑块从 2 到 99；− 和 + 按钮每次改变 1。滑块的一次移动对应一条“撤销”记录。对于“往返”，奇数正好落在下一个关键帧上，偶数会让运动回到起点——关键帧处会跳变，窗口会提醒你。点按“完成”并用播放检查。
Drag the edge of the last clip or drawing past the end of the timeline, or move the whole clip to the right, and the project gets longer; at the window edge the timeline scrolls by itself. Shorten the clip at the end and the project shrinks. The length in the header changes at once, “Undo” brings the old one back. Turn it off in “Duration and FPS” → “Auto timeline length”.|把最后一个片段或绘画的边缘拖过时间轴结尾，或把整个片段向右移动，项目就会变长；拖到窗口边缘时时间轴会自动滚动。在结尾缩短片段，项目就变短。标题中的长度会立即变化，“撤销”可恢复原长度。可在“时长和 FPS”→“自动时间轴长度”中关闭。
“Properties” tab of the selected layer|所选图层的“属性”标签页
Fill is outside the selection: tap inside the selected area|填充在选区之外：请点按选区内部
Selection as a mask|选区作为蒙版
Outline an area with the “Selection” tool (lasso, rectangle, oval or magic wand) and turn on “Brush”: the brush, eraser, fill and smudge paint only inside the selection, the soft lasso edge partly. One stroke is one “Undo”. “Deselect” on the brush panel opens the whole layer again.|用“选区”工具圈出一个区域（套索、矩形、椭圆或魔棒），然后打开“画笔”：画笔、橡皮擦、填充和涂抹只在选区内部生效，套索的柔和边缘部分生效。一笔对应一次“撤销”。画笔面板上的“取消选择”会重新放开整个图层。
brush panel, while a selection exists|画笔面板，有选区时
Brush size and stylus|画笔大小和触控笔
While you drag the “Size” field on the brush panel, a circle of the future stroke shows in the middle of the canvas. The “Stylus” button next to “Stab.” opens quick pen settings: stabilization, pressure curve, interpolation, speed → thickness, tilt, eraser on the back end and palm rejection - the same as in the settings tab of the same name.|在画笔面板上拖动“大小”字段时，画布中央会显示即将画出的笔触圆圈。“防抖”旁边的“触控笔”按钮打开触控笔快速设置：防抖、压感曲线、插值、速度 → 粗细、倾斜、笔尾橡皮擦和防误触——与设置中同名标签页相同。
brush panel, right of “Stab.”|画笔面板，“防抖”右侧
Stabilizer, stylus and selection|防抖、触控笔和选区
“Stabilizer” at the top: the smoothing slider and quick pen settings (pressure, tilt, eraser on the pen end, palm rejection). “Selection” at the top: lasso, rectangle, oval, magic wand and deselecting; while a selection exists, the brush paints only inside it. The size slider at the bottom shows the brush circle on the canvas.|顶部的“防抖”：平滑滑块和触控笔快速设置（压感、倾斜、笔尾橡皮擦、防误触）。顶部的“选区”：套索、矩形、椭圆、魔棒和取消选择；有选区时，画笔只在选区内部绘画。底部的大小滑块会在画布上显示画笔圆圈。
Curve editing, pen button and test pad: “Settings” → “Stylus”|曲线编辑、笔按钮和测试区：“设置”→“触控笔”
Copy of the current brush: your edits will be saved as a custom brush|当前画笔的副本：你的修改将保存为自定义画笔
There are unsaved edits: “Done” will save them|有未保存的修改：“完成”会保存它们
Radial|径向
Rename layer|重命名图层
Radial and eraser gradient|径向渐变和擦除渐变
While “Gradient” is on, its settings show above the bottom bar. “Linear” runs the color from where you touch to where you lift. “Radial”: the first touch sets the center, dragging sets the radius. “Erase” erases the drawing from 100% to 0% for a soft fade to transparency. Any gradient stays inside the selection. The lesson turns the gradient on itself.|开启“渐变”时，底部栏上方会显示它的设置。“线性”让颜色从按下处延伸到抬起处。“径向”：第一次触摸确定中心，拖动确定半径。“擦除”把绘画从 100% 擦到 0%，柔和地过渡到透明。任何渐变都只在选区内部生效。课程会自动开启渐变。
row above the bottom drawing bar|底部绘画栏上方的一行
gradient settings row|渐变设置行
Long-press a layer row in the “Layers” panel: the “Layer name” window opens. Type a new name and tap Done - the name changes in the list and in the regular layers tab. Renaming is a separate history step: undo brings back the old name, redo the new one. The lesson opens the panel itself.|在“图层”面板中长按图层行：会打开“图层名称”窗口。输入新名称并点按完成——名称会在列表和常规图层标签页中同时更改。重命名是单独的历史步骤：撤销恢复原名称，重做恢复新名称。课程会自动打开面板。
The studio opens on the brush you are drawing with (a built-in one becomes a copy). “New” creates a brush from the current settings, “Duplicate” copies the selected one, “Delete” removes it. Edits are a draft: “Save” writes them, and “Done” also saves anything unsaved and closes the window.|画笔工作室会打开你正在使用的画笔（内置画笔会变成副本）。“新建”用当前设置创建画笔，“复制”复制所选画笔，“删除”将其移除。修改是草稿：“保存”写入修改，“完成”也会保存未保存的内容并关闭窗口。
“Save” writes the brush with all its settings (scatter, pattern, dynamics) and selects it at once. “Done” saves unsaved edits and closes the window. On the canvas and in the brush menu preview the stroke looks the same as in the sandbox.|“保存”会写入画笔的全部设置（散布、纹理、动态）并立即选中它。“完成”会保存未保存的修改并关闭窗口。画布上和画笔菜单预览中的笔触与沙盒中完全一致。
Drawing and clean canvas|绘画与干净画布
“Brush” on the left panel draws right on the canvas; a selection limits the brush, eraser, fill and gradient. “Full screen” hides the panels: the clean canvas has its own drawing bar. More in the “Drawing”, “Custom brush” and “Vectors” lessons.|左侧面板的“画笔”直接在画布上绘画；选区会限制画笔、橡皮擦、填充和渐变的范围。“全屏”隐藏所有面板：干净画布有自己的绘画栏。详见“绘画”“自定义画笔”和“矢量”课程。
On the brush bar, “Gradient” turns a drag into a smooth fill, with its settings next to it: “Linear” runs the color from touch to lift, “Radial” - the touch sets the center and the drag sets the radius, “Erase” fades the drawing smoothly to transparency. Everything stays inside the selection. The lesson turns the gradient on itself.|在画笔栏中，“渐变”把拖动变成平滑填充，旁边是它的设置：“线性”让颜色从按下处延伸到抬起处，“径向”——按下确定中心，拖动确定半径，“擦除”让绘画平滑过渡到透明。一切都只在选区内生效。课程会自动开启渐变。
brush bar above the canvas when the brush is on|画笔开启时画布上方的画笔栏
brush bar, right of “Gradient”|画笔栏，“渐变”右侧
A long press on a layer row opens its menu: “Rename” - type a name and tap “Done”. Renaming is a separate step, “Undo” brings back the old name. On the clean canvas the name window opens with a long press on a row in the large layers panel.|长按图层行会打开菜单：“重命名”——输入名称并点按“完成”。重命名是单独的步骤，“撤销”恢复原名称。在干净画布上，长按大图层面板中的行即可打开名称窗口。
A “Vector” layer stores lines as curves: you can edit them without losing quality. Text, pictures, video and sound are added from the “Actions” menu and become layers too. More about vectors in the “Vectors” lesson.|“矢量”图层把线条保存为曲线：编辑时不会损失画质。文字、图片、视频和声音从“操作”菜单添加，也会成为图层。矢量详见“矢量”课程。
“Reset guides” turns off symmetry and grids. Next: the “Custom brush” lesson about the brush builder, the “Vectors” lesson about lines and shapes without quality loss, and the “Frame-by-frame animation” lesson on bringing drawings to life.|“重置参考线”关闭对称和网格。下一步：介绍画笔构建器的“自定义画笔”课程，介绍无损线条和形状的“矢量”课程，以及让绘画动起来的“逐帧动画”课程。
Vectors|矢量
Vector layer: shapes, pen, nodes and SVG|矢量图层：形状、钢笔、节点和 SVG
A vector layer keeps lines and shapes as curves: you can scale them, drag their nodes and recolor them without losing sharpness. The ⊕ button above the layer list → “Vector”. On the brush and pen steps the lesson selects a vector layer itself or creates one.|矢量图层把线条和形状保存为曲线：可以放大、拖动节点、重新着色而不损失清晰度。图层列表上方的 ⊕ 按钮 → “矢量”。在画笔和钢笔步骤中，课程会自动选中或新建矢量图层。
The brush draws shapes|画笔绘制形状
Turn on the “Brush” on a vector layer: the brush bar shows “Path” (freehand line), “Line”, “Rectangle” and “Ellipse” - each gesture becomes a separate shape. “Fill” fills new closed shapes with the brush color, the outline width is the brush size. The lesson turns the brush on itself.|在矢量图层上开启“画笔”：画笔栏会出现“路径”（手绘线）、“直线”“矩形”和“椭圆”——每个手势都会成为单独的形状。“填充”用画笔颜色填充新的闭合形状，描边粗细就是画笔大小。课程会自动开启画笔。
brush bar of a vector layer|矢量图层的画笔栏
Vector brushes|矢量画笔
While “Path” is selected, stroke styles sit next to it: “Uniform” - one width, “By pressure” - width from pen pressure and tilt, “Ink” - pressure plus tapered ends, “Calligraphy” - a flat nib at 45° that works with a finger too. The stroke stays a vector: you can move its nodes with the pen later.|选中“路径”时，旁边是笔触样式：“均匀”——粗细一致，“按压力”——粗细随触控笔压力和倾斜变化，“墨水”——压力加两端渐细，“书法”——45° 扁平笔尖，手指也能用。笔触仍是矢量：之后可以用钢笔移动它的节点。
Ready shapes and editing|现成形状与编辑
“Shapes” on the brush bar add a circle, star, heart, arrow, speech bubble and more to the vector layer. “Remove last” takes off the last shape, “Clear” removes all shapes of the layer. “Color/width” recolors the shape selected with the pen using the brush color and size. Everything can be undone with “Undo”.|画笔栏中的“形状”向矢量图层添加圆形、星形、心形、箭头、对话气泡等。“删除最后一个”去掉最后一个形状，“清除”去掉图层的所有形状。“颜色/宽度”用画笔的颜色和大小重新设置钢笔选中的形状。一切都可以用“撤销”撤回。
Pen: precise outlines|钢笔：精确轮廓
The “Path” tool on the left panel is the pen. Tap to place points, dragging from a new point pulls out curve handles. “Done” finishes the outline, a tap on the first point or “Close” closes it, “Remove point” takes off the last one, “Cancel” drops the outline in progress. The lesson turns the pen on itself.|左侧面板的“路径”工具就是钢笔。点按放置节点，从新节点拖动可拉出曲线手柄。“完成”结束轮廓，点按第一个节点或“关闭”使其闭合，“删除点”去掉最后一个，“取消”放弃正在绘制的轮廓。课程会自动开启钢笔。
pen bar above the canvas|画布上方的钢笔栏
Nodes and handles|节点与手柄
When no outline is in progress, the pen edits finished shapes: touch a node and drag it or its handle. “Smooth node” makes a soft bend, “Corner” makes a sharp one, “Independent handles” splits the node handles, “Smooth path” smooths the whole outline. “Delete node” removes the selected node.|没有正在绘制的轮廓时，钢笔可以编辑已有形状：触摸节点并拖动它或它的手柄。“平滑节点”产生柔和弯曲，“角点”产生折角，“独立控制柄”分开节点的两个手柄，“平滑路径”平滑整个轮廓。“删除节点”删除选中的节点。
Union and subtract|合并与减去
Draw two closed shapes one over the other and touch a node of the top one with the pen. “Union” joins them, “Subtract” cuts the top one out of the bottom one, “Intersect” keeps the shared part, “Exclude” keeps everything except it. “Release” splits the result back into two shapes.|画两个上下重叠的闭合形状，用钢笔触摸上方形状的节点。“联合”把它们连成一体，“减去”从下方形状中挖去上方形状，“相交”保留公共部分，“排除”保留公共部分以外的一切。“释放”把结果重新分成两个形状。
Skew and distort|倾斜与扭曲
“Skew/distort shape” puts a frame around the selected shape, “All layer shapes” around the whole drawing. Drag the corners and sides: “Free”, “Skew”, “Distortion” and “Proportional” change how the frame behaves, “Numbers…” sets exact values. “Apply” keeps the result, “Cancel” restores it.|“倾斜/扭曲形状”在选中形状周围放置边框，“图层所有形状”则包围整幅绘画。拖动角和边：“自由”“倾斜”“扭曲”和“等比例”改变边框的行为，“数值…”输入精确值。“应用”保留结果，“取消”恢复原样。
SVG, animation and export|SVG、动画与导出
“Actions” → “SVG into current project (vector layers)” brings an SVG drawing in as vector layers. A vector layer is animated with “◆ Add Key” keys like any layer and is kept in the project and in exports. On the clean canvas a vector layer is added from the ⋮ menu of the layers panel.|“操作”→“SVG 导入当前项目（矢量图层）”把 SVG 绘画导入为矢量图层。矢量图层像其他图层一样用“◆ Add Key”关键帧制作动画，并保存在项目和导出中。在干净画布上，从图层面板的 ⋮ 菜单添加矢量图层。
Turn on “Fill” before you draw a shape: fill applies to new closed shapes.|在绘制形状之前开启“填充”：填充作用于新的闭合形状。
Every vector edit - a shape, a node, a boolean operation or a skew - is undone with one “Undo”.|每次矢量编辑——形状、节点、布尔运算或倾斜——都可以用一次“撤销”撤回。
pen bar above the canvas, after two points|画布上方的钢笔栏，放置两个节点后
pen bar above the canvas, after three points|画布上方的钢笔栏，放置三个节点后
Gradient on the brush bar|画笔栏中的渐变
Image (PNG/JPEG)|图片（PNG/JPEG）
Reference below layer|图层下方的参考图
A new layer above the selected one: the image fits the canvas, place it with the “Transform” frame|在所选图层上方新建图层：图片自动适应画布，用“变换”框调整位置
A pose reference below the selected layer at 50% opacity: trace it on the layer above|放在所选图层下方的姿势参考图，不透明度 50%：在上方图层上描线
Reference “{}” is below the layer: place it with the “Transform” frame, draw on the layer above|参考图“{}”已放在图层下方：用“变换”框调整位置，在上方图层上绘画
Image “{}” fits the canvas: place it with the “Transform” frame|图片“{}”已适应画布：用“变换”框调整位置
Image and reference|图片与参考图
The ⋮ menu in the “Layers” panel: “Image (PNG/JPEG)” adds a file as a new layer above the selected one, “Reference below layer” puts it underneath at 50% opacity so you can trace a pose. The image fits the canvas and “Transform” turns on right away: move, scale and rotate it with the frame without losing sharpness. One “Undo” removes the insert.|“图层”面板中的 ⋮ 菜单：“图片（PNG/JPEG）”把文件作为新图层添加到所选图层上方，“图层下方的参考图”把它放到下方并设为 50% 不透明度，方便描摹姿势。图片会自动适应画布，并立即开启“变换”：用变换框移动、缩放和旋转图片，清晰度不会下降。一次“撤销”即可移除插入的图片。
“Layers” panel on the clean canvas, ⋮ menu|干净画布上的“图层”面板，⋮ 菜单
Brush “{}” was imported without its texture: it is neither in the QR code nor on this device, so the dab is round. Load a .vtbrush package with this brush to get the texture|画笔“{}”导入时缺少纹理：二维码和本设备中都没有该纹理，因此笔刷印章为圆形。请载入包含此画笔的 .vtbrush 包以获取纹理
No pressure|无压感时
Always|始终
One frame earlier|提前一帧
One frame later|推后一帧
One second earlier|提前一秒
One second later|推后一秒
Start at current frame|从当前帧开始
Delete sound|删除声音
from {} · {}|从 {} · {}
Group selected: {} drawings - drag to move; “Duplicate group”, “−/+” and the handle change the whole group|已选中组：{} 张画——拖动可移动；“复制组”、“−/+”和手柄会修改整个组
The drawing group can't be moved here|无法将画组移到此处
Group length unchanged: drawings are already {} frames or there is no room|组长度未改变：画已是 {} 帧或没有空间
Length of group drawings ({}): {}|组内画的长度（{}）：{}
No room for copies: the project has reached its maximum duration|没有空间放置副本：项目已达到最大时长
A finger, a mouse or a pen without a pressure sensor draws lines of one width. Open “Stylus” on the brush panel and turn on forced taper: the No pressure mode tapers the stroke ends only without a sensor, the Always mode does it for a stylus too. Below are the start and end taper length, end width and opacity, and speed. “Stabilizer” works together with it.|手指、鼠标和无压感笔画出的线条粗细一致。打开画笔面板的“触控笔”并开启强制笔锋：无压感模式只在没有压感时自动收细笔画两端，始终模式对触控笔也生效。下方可设置起笔和收笔的收细长度、笔端粗细和不透明度以及速度。“防抖”可与其同时使用。
Sound in the layers panel|图层面板中的声音
If the project has music or voice, the “Layers” panel shows a “Sound” section under the layers: note icon, name, start and length of the track. The speaker mutes it, the ⋮ menu shifts the track by a frame or “One second later”, “Start at current frame” puts its start at the playhead, “Delete sound” removes the track. Up and Down change the order. Everything can be undone.|如果项目中有音乐或人声，“图层”面板的图层下方会出现“声音”区：音符图标、名称、音轨的起点和长度。扬声器按钮可静音，⋮ 菜单可将音轨移动一帧或“推后一秒”，“从当前帧开始”把起点放到播放头处，“删除声音”移除音轨。上移和下移改变顺序。所有操作都可撤销。
“Layers” panel on the clean canvas, below the layers (if the project has sound)|纯净画布上的“图层”面板，图层下方（项目中有声音时）
⋮ menu of the sound row in the “Layers” panel|“图层”面板中声音行的 ⋮ 菜单
Line follows your finger|线条跟随手指
With “Line”, “Rectangle” and “Ellipse”, while you drag, the shape shows as an outline with handle dots at the corners - it follows your finger without delay on any canvas. Lift your finger and the shape lands on the layer as a vector curve. In “Path” mode a thin guide shows the line at once, and the pressure width is drawn right after.|使用“直线”、“矩形”和“椭圆”时，拖动过程中图形显示为轮廓，角上带有手柄点——在任何画布上都无延迟地跟随手指。抬起手指后，图形会作为矢量曲线落到图层上。在“路径”模式下，细引导线会立即显示线条，压感粗细随后补绘。
Drawing group|画组
Long-press two or more drawings to select them - a blue group bracket appears above them. Drag any selected drawing and the whole group moves. “Duplicate group” copies it right after itself; “−” and “+” after “Group length:” and the right frame handle change the length of every drawing in the group. Each action is undone with a single “Undo”.|长按选中两张或更多画——上方会出现蓝色的组括号。拖动任意一张选中的画，整组都会移动。“复制组”会在其后紧接着复制一份，“组长度：”后的“−”和“+”以及边框右侧手柄会改变组内每张画的长度。每个操作都可以用一次“撤销”撤回。
With “Auto timeline length” the project grows or shrinks along with the group.|开启“自动时间轴长度”时，项目会随组一起变长或变短。
Textures were reduced to {} px to fit into the QR code: the dab shape and pattern are kept but get softer. For full quality use a .vtbrush package|纹理已缩小到 {} px 以放入二维码：印章形状和图案会保留，但会更柔和。完整质量请使用 .vtbrush 包
Brush without texture|画笔缺少纹理
Forced taper for this brush|此画笔强制笔锋
Even if it is off in “Stylus”: this brush always tapers its ends, with a pen too. Lengths come from the “Stylus” settings|即使在“触控笔”中已关闭：此画笔的两端也始终变细，用笔时也是如此。长度取自“触控笔”设置
Sound track|音轨
Sound actions|声音操作
Width at the ends|两端粗细
Opacity at the ends|两端不透明度
Speed → thickness without pressure|无压感时速度 → 粗细
Stroke ends taper by themselves when you draw with a finger, a mouse or a pen without a pressure sensor. “Always” - for a stylus too (together with pressure). Speed: below 100 a fast stroke is thinner. The brush's own taper wins; the eraser and pixel brush are not changed|用手指、鼠标或无压感笔绘画时，笔画两端会自动变细。“始终”——触控笔也生效（与压感叠加）。速度：低于 100 时快速笔画更细。画笔自身的入笔/收笔优先；橡皮擦和像素画笔不受影响
Stroke diagram|笔画示意
Duplicate group|复制组
Group length:|组长度：
Delete sound track|删除音轨
Delete bone|删除骨骼
Sound deleted: “{}”. Undo brings it back|已删除声音：“{}”。点“撤销”可恢复
Sound in the layer list|图层列表中的声音
Music and voice appear under the layers in the “Sound” section: a note, the name, start and length. A tap selects the track; the trash at the top next to “Undo” becomes “Delete sound track” and removes it at once. The speaker mutes the sound, ⋮ shifts the track. “Undo” brings back what was deleted.|音乐和配音显示在图层下方的“声音”区：音符图标、名称、起点和时长。轻点即可选中音轨，顶部“撤销”旁的垃圾桶会变成“删除音轨”，点一下立即删除。扬声器图标用于静音，⋮ 用于移动音轨。“撤销”可恢复已删除的音轨。
right panel “Layers”, under the layers (if the project has sound)|右侧“图层”面板，图层下方（项目中有声音时）
top bar, next to “Undo” (when a sound is selected)|顶部栏，“撤销”旁（选中声音时）
Select a bone with the “Bones” tool - the trash at the top next to “Undo” becomes “Delete bone”. The bone goes together with its children; layers bound to them are unbound and return to place. “Undo” brings back the whole skeleton.|用“骨骼”工具选中骨骼，顶部“撤销”旁的垃圾桶会变成“删除骨骼”。骨骼会连同子骨骼一起删除，绑定到它们的图层会解除绑定并回到原位。“撤销”可恢复整个骨架。
top bar, next to “Undo” (when a bone is selected)|顶部栏，“撤销”旁（选中骨骼时）
right panel “Layers”|右侧“图层”面板
Playback resolution|播放分辨率
During Play the frame is drawn into a reduced buffer and stretched to the screen - smoother on large canvases and slower devices. “Auto” lowers it to 75% and 50% only if Play falls behind. Pause, drawing and export are always 100%|播放时画面先绘制到缩小的缓冲区，再拉伸到屏幕：大画布和性能较弱的设备上更流畅。“自动”仅在播放跟不上时降到 75% 或 50%。暂停、绘画和导出始终为 100%
Smooth Play: playback resolution|流畅播放：播放分辨率
Each drawing goes into GPU memory once per Play, so new frames don't slow playback down. If Play still stutters, open “Settings”, the “General” tab, and use “Playback resolution”: “Auto” (default) lowers it to 75% and 50% only if Play falls behind. Pause, drawing and export are always at 100%.|每张画在一次播放中只载入 GPU 内存一次，因此新增帧不会拖慢播放。如果播放仍然卡顿，打开“设置”的“常规”选项卡，使用“播放分辨率”：“自动”（默认）仅在播放跟不上时降到 75% 或 50%。暂停、绘画和导出始终为 100%。
The layer isn't ready for drawing: stroke cancelled, try again|图层尚未准备好绘画：笔画已取消，请重试
The archive contains several projects: unzip it and import each project (.tsproj) separately|压缩包内有多个项目：请解压后分别导入每个项目（.tsproj）
The file is empty: it probably didn't finish downloading from the messenger or cloud. Wait for the download to finish and import again|文件为空：可能尚未从聊天应用或云盘下载完成。请等待下载完成后重新导入
This is a web page, not a project file: in the messenger or cloud, download the file itself, not a link to it|这是网页，而不是项目文件：请在聊天应用或云盘中下载文件本身，而不是文件链接
The .tsproj file is damaged or incomplete: save it again from the messenger or cloud and import again|.tsproj 文件已损坏或不完整：请从聊天应用或云盘重新保存后再导入
Light during Play: 1 drawing before and after|播放时精简：前后各 1 张绘画
Reset view|重置视图
Color Picker: drag over the canvas, release to pick the color|取色器：在画布上拖动，松开即取色
“Smudge” drags paint along your finger as if it were wet. “Color Picker”: press your finger on the canvas - a drop showing the color under its tip appears above it; drag and the color updates live, release and it becomes the brush color. The picker also takes colors from the reference window, and a long press on the canvas does the same without the tool.|“涂抹”像颜料未干一样沿手指拖动颜色。“取色器”：手指按住画布，上方会出现水滴形标记，显示尖端处的颜色；拖动时颜色实时更新，松开后即成为画笔颜色。取色器也能从参考窗口取色，在画布上长按无需切换工具也能取色。
Long-press the onion skin button: “Depth” (0-4 drawings before and after), “Opacity” and “Color” for each side, “Step” (every drawing or every 2nd-4th), “Onion skin during playback”, “Light during Play…”, “Neighboring drawing layers… too”, “Falloff”, “Tint with color”, “Out of Pegs” and the “Tweening” section (onion skin for key animation). “Reset” restores the defaults.|长按洋葱皮按钮：“深度”（前后各 0-4 张绘画）、每一侧的“不透明度”和“颜色”、“步长”（每张或每隔 2-4 张）、“播放时显示洋葱皮”、“播放时精简…”、“也包括相邻的绘画图层…”、“衰减”、“用颜色着色”、“脱离定位钉”以及“补间动画”部分（关键帧动画的洋葱皮）。“重置”恢复默认值。
“Play”: drawings change with their own lengths, empty gaps stay empty. Onion skin is visible during playback if “Onion skin during playback” is on: ghosts stay exactly in step with their frame without extra loading, and with “Light during Play…” you see one drawing before and after. On pause the onion skin is full again. GIF and MP4 export shows the same segments.|“播放”：绘画按各自的长度切换，空隙保持为空。如果开启了“播放时显示洋葱皮”，播放时也能看到洋葱皮：残影与所在帧严格同步，不会额外加载；开启“播放时精简…”后只显示前后各一张绘画。暂停时洋葱皮恢复完整。GIF 和 MP4 导出显示相同的段落。
Drag the window by the header labeled “Reference” - it stays on screen. Resize it by the left, right or bottom edge and by the bottom corners. Put the window where it doesn't get in the way of drawing.|拖动标有“参考”的标题栏移动窗口——它始终留在屏幕上。拖动左边、右边、下边或下方两角可调整大小。把窗口放在不妨碍绘画的位置。
Zoom and rotate the reference|缩放和旋转参考图
Inside the window, move the picture with one finger or a stylus; use two fingers to zoom and rotate it, just like the canvas. The crosshair button “Reset view” in the header puts the whole picture back in place.|在窗口内，用一根手指或触控笔移动图片，用两根手指缩放和旋转，与画布操作相同。标题栏中的准星按钮“重置视图”可将整张图片恢复原位。
Color from the reference|从参考图取色
Select “Color Picker” and touch the picture in the window, or just hold your finger on it: a drop with the color appears above your finger. Drag and the color updates live; release and it becomes the brush color. Transparent areas don't change the color.|选择“取色器”并触碰窗口中的图片，或直接在图片上长按：手指上方会出现显示颜色的水滴形标记。拖动时颜色实时更新，松开后即成为画笔颜色。透明区域不会改变颜色。
Liquify: the layer drawing changed during the stroke, repeat the stroke|液化：笔触期间图层绘画已更改，请重新涂抹
Please wait: the previous action is still being saved|请稍候：上一个操作仍在保存
Colored|彩色
No color (semi-transparent)|无颜色（半透明）
No color: neighboring drawings appear in their real colors, only semi-transparent - how much is set by each side's “Opacity”. The same on pause, while drawing, during Play (including the light mode) and on looped drawing layers.|无颜色：相邻绘画以其原本的颜色显示，只是半透明——透明程度由每一侧的“不透明度”决定。暂停、绘画、播放（包括精简模式）以及循环的绘画图层上都一样。
Bind a layer to a parent|将图层绑定到父级
The “Transform hierarchy” window|“变换层级”窗口
Animate the parent|为父级制作动画
Unlinking and undo|解除链接与撤销
1) Select the child layer, for example the eyes (several layers at once are fine). 2) “Properties” tab → “Bind to parent”. 3) In the list, tap the parent, for example the head: a layer, group or bone. The button will show “Parent: …”. The layer itself does not move - the parent drives it from now on.|1) 选择子图层，例如眼睛（也可以一次选多个图层）。2) “属性”选项卡 → “绑定到父级”。3) 在列表中点按父级，例如头部：图层、组或骨骼。按钮会显示“父级：…”。图层本身不会移动——从此由父级带动它。
The tree icon on the timeline toolbar. At the top is the selected layer: “Parent”, “Choose…” (change the parent), “Unlink”; below are the “Link chain” and “Groups” that pass the transform down. “All links” is a tree: tapping a row selects the layer, the broken-link icon removes one link, “Unlink all” removes them all.|时间轴工具栏上的树形图标。顶部是所选图层：“父级”、“选择…”（更换父级）、“解除链接”；下方是传递变换的“链接链”和“组”。“所有链接”是一棵树：点按一行即选择该图层，断链图标解除单个链接，“全部解除链接”一次解除全部。
Give the parent keys with “◆ Add Key”: the child repeats its move, rotation and scale and rotates around the parent's pivot. The child's own keys are added on top (the eyes blink while the head turns). Chains can be long: shoulder → elbow → hand. A loop is impossible: “Not allowed: the parent is itself bound to this layer”.|用“◆ Add Key”为父级设置关键帧：子级会重复它的移动、旋转和缩放，并围绕父级的锚点旋转。子级自己的关键帧叠加在上面（头转动时眼睛眨动）。链可以很长：肩 → 肘 → 手。不能形成循环：“不允许：父级本身已绑定到此图层”。
“No parent (Unparent)” in the “Properties” tab or “Unlink” in the hierarchy window gives the layer back its own transform. Each bind and unlink is one history step: “Undo” restores the previous parent. Links are saved in the project and work during Play and export.|“属性”选项卡中的“无父级（解除父级）”或层级窗口中的“解除链接”会让图层恢复自身的变换。每次绑定和解除都是一个历史步骤：“撤销”会恢复之前的父级。链接保存在项目中，并在播放和导出时生效。
Long-press the onion skin button: “Depth” (0-4 drawings before and after), “Opacity” and “Color” for each side, “Step” (every drawing or every 2nd-4th), “Onion skin during playback”, “Light during Play…”, “Neighboring drawing layers… too”, “Falloff”, “No color (semi-transparent)”, “Out of Pegs” and the “Tweening” section (onion skin for key animation). “Reset” restores the defaults.|长按洋葱皮按钮：“深度”（前后各 0-4 张绘画）、每一侧的“不透明度”和“颜色”、“步长”（每张或每隔 2-4 张）、“播放时显示洋葱皮”、“播放时精简…”、“也包括相邻的绘画图层…”、“衰减”、“无颜色（半透明）”、“脱离定位钉”以及“补间动画”部分（关键帧动画的洋葱皮）。“重置”恢复默认值。
Merging with a symbol|与元件合并
Merging a frame-by-frame layer|合并逐帧图层
The symbol has its own inner animation. A flat merge keeps only the current frame: the symbol's other forms will be lost.|元件有自己的内部动画。平面合并只保留当前帧：元件的其他形态将丢失。
The frame-by-frame layer has several drawings. A flat merge keeps only the drawing of the current frame.|逐帧图层包含多张画。平面合并只保留当前帧的画。
To combine parts with symbols without losing animation, use a Layer Group or the parenting Hierarchy instead of a flat layer merge|要在不丢失动画的情况下组合带元件的部件，请使用图层组或父子层级，而不是平面合并图层
To combine parts with symbols without losing animation, use a Layer Group or the parenting Hierarchy instead of a flat layer merge.|要在不丢失动画的情况下组合带元件的部件，请使用图层组或父子层级，而不是平面合并图层。
Combine into a group (animation is kept)|合并为组（保留动画）
Create a shared symbol (animation is kept)|创建共同元件（保留动画）
Bake the frame into a new layer (source layers are hidden)|将当前帧烘焙到新图层（源图层将被隐藏）
Merge and lose the animation (Undo restores)|合并并丢失动画（可撤销）
Frame baked into the new layer “{}”. The source layers are hidden but unchanged: the animation and other frames are kept (Undo removes the copy)|当前帧已烘焙到新图层“{}”。源图层已隐藏但未更改：动画和其他帧均保留（撤销可删除副本）
Layers merged: {}. These layers cannot be merged into the pixels of the lower one, so the animation froze on the current frame (Undo restores the layers)|已合并图层：{}。这些图层无法合并到下层的像素中，因此动画定格在当前帧（撤销可恢复图层）
Play is heavy for this device: the preview is lowered to 50%, pause and export stay at full quality. Faster: “Play only the current scene” (the “Scenes” window), fewer layers with effects, “Light during Play” for the onion skin|播放对此设备负担较重：预览已降至 50%，暂停和导出仍为完整质量。更快的方法：“仅播放当前场景”（“场景”窗口）、减少带效果的图层、洋葱皮的“播放时精简”
Play still lags even with a reduced “Playback resolution”: pause and export stay at full quality. Faster: “Play only the current scene” (the “Scenes” window), fewer layers with effects, “Light during Play” for the onion skin|即使降低了“播放分辨率”，播放仍然滞后：暂停和导出仍为完整质量。更快的方法：“仅播放当前场景”（“场景”窗口）、减少带效果的图层、洋葱皮的“播放时精简”
Pull up following drawings when shortening|缩短时前移后续绘画
When a drawing of a frame-by-frame layer gets shorter (“−”, the frame handle, a group), the following drawings move left into the freed frames; gaps between them are kept. Off: an empty gap stays, as before. Undo reverts it in one step|缩短逐帧图层中的绘画（“−”、边框手柄、组）时，后续绘画会左移填补空出的帧，它们之间的间隔保持不变。关闭：像以前一样留下空白间隔。撤销可一步还原
Drawing length: {} · following drawings pulled up ({})|绘画长度：{} · 后续绘画已前移（{}）
Could not create the project|无法创建项目
The studio opens on the brush you are drawing with (a built-in one becomes a copy). The top row: “New” (+) creates a brush from the current settings, “Duplicate” (two pages) copies the selected one, “Delete” (trash can) removes it. Edits are a draft: “Save” writes them, and “Done” also saves anything unsaved and closes the window.|画笔工作室会打开你正在使用的画笔（内置画笔会变成副本）。顶部一行：“新建”（+）用当前设置创建画笔，“复制”（两页图标）复制所选画笔，“删除”（垃圾桶）将其移除。修改是草稿：“保存”写入修改，“完成”也会保存未保存的内容并关闭窗口。
The “Export…” arrow offers: “To file (.vtbrush)” - the selected brush with its tip and pattern images, “All custom brushes to file (.vtbrush)” or “To QR code”. The “Import…” arrow: “From file (.vtbrush)” or “From QR code (picture)”. This is how you share brushes and move them to another device.|“导出…”箭头提供：“到文件（.vtbrush）”——所选画笔连同笔尖和图案图片，“所有自定义画笔到文件（.vtbrush）”或“到二维码”。“导入…”箭头：“从文件（.vtbrush）”或“从二维码（图片）”。这样就能分享画笔或把它们移到其他设备。
“To QR code” shows the QR code of the selected brush: another device scans it right off the screen, and the picture can be shared or saved. “From QR code (picture)” reads a QR code from a camera shot or a picture and selects the brush right away. A large texture does not fit in a QR code - a .vtbrush file carries the brush with it.|“到二维码”显示所选画笔的二维码：另一台设备可以直接从屏幕上扫描，图片也可以分享或保存。“从二维码（图片）”从相机拍摄或图片中读取二维码，并立即选中该画笔。大纹理放不进二维码——.vtbrush 文件可以连同纹理一起传送画笔。
Import brushes|导入画笔
Export brushes|导出画笔
From file (.vtbrush)|从文件（.vtbrush）
From QR code (picture)|从二维码（图片）
To file (.vtbrush)|到文件（.vtbrush）
All custom brushes to file (.vtbrush)|所有自定义画笔到文件（.vtbrush）
To QR code|到二维码
Brushes are added to your own; existing ones are not changed|画笔会添加到自定义画笔中，现有画笔不会改变
Save the copy of the built-in brush first (“Save”), then it can be exported as a file|请先保存内置画笔的副本（“保存”），然后才能导出为文件
brush studio, the up arrow in the top row|画笔工作室，顶部一行的向上箭头
brush studio, the down arrow in the top row|画笔工作室，顶部一行的向下箭头
the choice window after “Export…”|“导出…”之后的选择窗口
the choice window after “Import…”|“导入…”之后的选择窗口
Could not open the picture: choose a PNG or JPEG with a QR code|无法打开图片：请选择含二维码的 PNG 或 JPEG
Reading the QR code from the picture…|正在从图片读取二维码…
Reading the brush file…|正在读取画笔文件…
A VibeToon brush QR code works: a saved picture, a screenshot or a photo, with the whole code in the frame|可使用 VibeToon 画笔二维码：保存的图片、截图或照片均可，二维码需完整入镜
Another picture…|其他图片…
Another file…|其他文件…
Hide|隐藏
Collapse sandbox|收起试画区
Expand sandbox|展开试画区
below the sandbox, on the left (in portrait)|试画区下方左侧（竖屏）
Auto search found no QR code. Draw a frame around the code and tap “Recognize”|自动搜索未找到二维码。请用框圈出二维码，然后点击“识别”
Reading the selected area…|正在读取所选区域…
Recognize|识别
Whole image|整张图片
QR code not recognized. Try a sharper photo or screenshot, or the original PNG|无法识别二维码。请尝试更清晰的照片或截图，或使用原始 PNG
The frame is too small: enclose the whole QR code|框太小：请框住整个二维码
The mesh is now bound to the drawing on this frame: it no longer deforms the layer's other drawings|网格已绑定到此帧的画：不再变形该图层的其他画
The drawing with the mesh was deleted: create the mesh again (“Auto mesh”)|带网格的画已删除：请重新创建网格（“自动网格”）
This layer's mesh is on the drawing at frame {}. Go to it, or tap “Auto mesh” to move the mesh to this drawing|此图层的网格位于第 {} 帧的画上。请转到该画，或点按“自动网格”将网格移到此画
Mesh: {} vertices · mesh moved to this drawing|网格：{} 个顶点 · 网格已移到此画
Outline mesh: {} vertices · mesh moved to this drawing|轮廓网格：{} 个顶点 · 网格已移到此画
Mesh is on the drawing at frame {}|网格位于第 {} 帧的画上
The drawing with the mesh was deleted|带网格的画已删除
Go to mesh drawing|转到网格所在的画
Select all frames|选择所有帧
Frames selected: {} - a new effect will apply only to them|已选帧：{} - 新效果只会应用到这些帧
All frames of the layer selected: {}|已选中图层的所有帧：{}
Select frames by long-pressing drawings on a frame-by-frame layer|长按逐帧图层上的画来选择帧
To all frames|应用到所有帧
On all frames|作用于所有帧
To selected frames ({})|应用到所选帧（{}）
On frames: {}|作用帧数：{}
Effect “{}” - on all frames of the layer|效果“{}”——作用于图层的所有帧
Effect “{}” - on selected frames: {}|效果“{}”——作用于所选帧：{}
Per-frame effects are for frame-by-frame layers, not groups|按帧效果用于逐帧图层，不能用于组
Layer not ready for drawing: the layer's drawing is not loaded into video memory. Reloading it - try again in a second|图层无法绘画：图层的画尚未载入显存。正在重新载入——请稍后再试
Layer not ready for drawing: the canvas is still starting. Try again in a second|图层无法绘画：画布仍在启动。请稍后再试
Layer not ready for drawing: not enough video memory for the stroke buffer. Close other apps or make the layer smaller|图层无法绘画：显存不足，无法分配笔画缓冲区。请关闭其他应用或缩小图层
Layer not ready for drawing: the layer texture does not accept writing. Reloading the drawing - try again|图层无法绘画：图层纹理无法写入。正在重新载入画——请重试
Layer not ready for drawing: the layer texture does not accept writing. Save the project and open it again|图层无法绘画：图层纹理无法写入。请保存项目并重新打开
Layer not ready for drawing: the layer copy for Undo failed. Try again - the copy will be rechecked|图层无法绘画：用于撤销的图层副本创建失败。请重试——副本会重新检查
Layer not ready for drawing: GPU error at the start of the stroke. Try again|图层无法绘画：开始笔画时显卡出错。请重试
Layer not ready for drawing: the layer's drawing changed during the stroke. Try again|图层无法绘画：笔画过程中图层的画已更换。请重试
Place the pins of the first chain first|请先放置第一条链的图钉
New chain {}: tap to place its pins|新链 {}：轻点以放置它的图钉
Pin {}, chain {}/{}: drag it, the drawing follows the point|图钉 {}，链 {}/{}：拖动它，画会跟随该点
No mesh: nothing to erase|没有网格：无可擦除
No more than {} vertices|顶点不能超过 {} 个
There is already a mesh here|这里已有网格
Mesh brush: +{} vertices ({} total)|网格画笔：+{} 个顶点（共 {} 个）
You can't erase the whole mesh: use “Delete”|不能擦除整个网格：请使用“删除”
Mesh brush: paint an area - vertices will appear in it|网格画笔：涂抹一个区域——其中会出现顶点
Mesh eraser: swipe - triangles are erased|网格橡皮擦：划过——三角形会被擦除
Chain {}/{}|链 {}/{}
New chain|新链
Mesh brush|网格画笔
Mesh eraser|网格橡皮擦
Transform frame by drawing|按画内容的变换框
The handle frame is built around what is drawn, not the edges of a canvas-sized layer. For a group - around the drawings of all its layers. The round handle on top rotates without scaling|带控制柄的框按所画内容生成，而不是按画布大小的图层边缘。组则按其所有图层的画生成。顶部的圆形控制柄只旋转不缩放
Curve preview: a ball moves along it|曲线预览：小球沿曲线移动
The effect is already on these frames|效果已作用于这些帧
Points and lines|点和线
Points|点
Removal|删除
Start new line|新线条
Inner points|内部点
Auto-fill|自动填充
Clear points|清除点
Removal: tap a point to remove it with its lines, tap a line to remove only the line|删除：点按点会连同其线条一起删除，点按线条只删除该线条
Place points along the outline: each one connects to the previous one|沿轮廓放置点：每个点都会与上一个点相连
Outline closed: “Auto-fill” will build the triangles|轮廓已闭合：“自动填充”将生成三角形
Mesh points: drag a point, tap a line to add a point on it|网格点：拖动点，点按线条可在其上添加点
Points: {} · close the outline by tapping the first point|点数：{} · 点按第一个点以闭合轮廓
The point stopped here: the lines would cross|点已停止移动：否则线条会交叉
The line would cross another line - not drawn|该线条会与另一条线交叉——未绘制
Too close to another point|离另一个点太近
Outline closed: press “Auto-fill”|轮廓已闭合：请点按“自动填充”
Auto-fill: at least 3 points are needed|自动填充：至少需要 3 个点
Auto-fill: the outline is not closed - connect the last point to the first|自动填充：轮廓未闭合——请将最后一个点与第一个点相连
Auto-fill: lines cross - fix the outline|自动填充：线条交叉——请修正轮廓
Auto-fill: {} vertices, {} triangles|自动填充：{} 个顶点，{} 个三角形
Auto-fill: {} vertices, {} triangles · points outside the outline: {}|自动填充：{} 个顶点，{} 个三角形 · 轮廓外的点：{}
Mesh points removed|网格点已删除
Fill: tap a closed area; “All layers” also takes the outline from the line layer, “Gap” closes gaps|填充：点按闭合区域；“所有图层”也从线稿图层获取轮廓，“间隙”可封闭缺口
Empty frame: a new drawing was created - outline the area again|空白帧：已创建新画面——请再圈选一次区域
Empty frame: a new drawing was created for the fill|空白帧：已为填充创建新画面
The new drawing is still being prepared: tap with Fill again|新画面仍在准备中：请再用填充点按一次
The tap is outside the layer drawing: tap inside the frame|点按位置在图层画面之外：请在帧内点按
The fill reached the frame edges: the outline is not closed - increase “Gap”; “Undo” restores it|填充到达了帧边缘：轮廓未闭合——请增大“间隙”；“撤销”可恢复原样
The fill reached the frame edges: the outline is not closed or is on another layer - turn on “All layers” or increase “Gap”|填充到达了帧边缘：轮廓未闭合或位于其他图层——请开启“所有图层”或增大“间隙”
Stop playback, then try again|请停止播放后重试
First apply or cancel the selection transform|请先应用或取消选区变换
Fragment cut: go to another frame or layer and press “Paste fragment”|片段已剪切：转到其他帧或图层并点按“粘贴片段”
Fragment copied: go to another frame or layer and press “Paste fragment”|片段已复制：转到其他帧或图层并点按“粘贴片段”
The clipboard is empty: copy or cut a fragment first|剪贴板为空：请先复制或剪切片段
Paste goes into an image layer: select one or create a “New layer”|粘贴需要图像图层：请选择一个或创建“新建图层”
Empty frame: a new drawing was created for the paste|空白帧：已为粘贴创建新画面
The new drawing is still being prepared: paste again|新画面仍在准备中：请再次粘贴
The fragment is entirely outside the frame: nothing was pasted|片段完全在帧外：未粘贴
The fragment is already here: pixels did not change|片段已在此处：像素未改变
Fragment pasted, the part outside the frame was clipped; “Undo” removes the paste|片段已粘贴，超出帧的部分已裁掉；“撤销”可移除粘贴
Fragment pasted and selected: drag it with the “Selection” tool; “Undo” removes the paste|片段已粘贴并选中：用“选区”工具拖动它；“撤销”可移除粘贴
No mesh: “Auto mesh”, “Mesh brush” (the eraser removes extra) or manually “Points and lines” → “Auto-fill”|没有网格：“自动网格”、“网格画笔”（橡皮擦去除多余部分），或手动“点和线”→“自动填充”
In “Mesh” mode, select a layer. A mesh can be created automatically (“Auto mesh” or the first “+Pin” tap), with a brush (“Mesh brush” - over the painted area, “Mesh eraser” removes extra) or manually: “Points and lines” - points along the outline, close it and press “Auto-fill”. Pins bend the image smoothly, like rubber: “+Pin” places a pin, “Pin” drags it.|在“网格”模式下选择图层。网格可以自动创建（“自动网格”或首次用“+图钉”点按），用画笔创建（“网格画笔”按涂抹区域创建，“网格橡皮擦”去除多余部分），或手动创建：“点和线”沿轮廓放置点，闭合后点按“自动填充”。图钉像橡皮一样平滑地弯曲图片：“+图钉”放置图钉，“图钉”拖动它。
“Fill” paints a closed area with the brush color in one tap. “All layers” also takes the outline from visible layers in the same place (lines on a separate layer), and the gap closes gaps in the outline. On an empty frame of a frame-by-frame layer, the fill creates a new drawing. “Lasso fill” fills the shape you outline with your finger: the outline closes itself on release.|“填充”一次点按即可用画笔颜色填充闭合区域。“所有图层”也从同一位置的可见图层获取轮廓（线稿在单独图层上），间隙可封闭轮廓中的缺口。在逐帧图层的空白帧上，填充会创建新画面。“套索填充”填充您用手指圈出的形状：松开时轮廓自动闭合。
A fragment to another frame|把片段移到其他帧
Outline an area with the “Selection” tool and press “Copy fragment” or “Cut fragment”. Go to another frame or layer and press “Paste fragment”: it lands in the same place, with transparency, and is selected right away - drag it. On an empty frame of a frame-by-frame layer a new drawing is created first. One “Undo” reverts each operation.|用“选区”工具圈出一个区域，点按“复制片段”或“剪切片段”。转到其他帧或图层并点按“粘贴片段”：它会落在相同位置，保留透明度，并立即被选中——可以拖动它。在逐帧图层的空白帧上会先创建新画面。每个操作都可用一次“撤销”撤回。
Copy fragment|复制片段
above the canvas, when “Selection” is on|画布上方，开启“选区”时
Paste fragment|粘贴片段
Four ways to create a mesh|创建网格的四种方式
1) Automatically: “Auto mesh” or the first “+Pin” tap. 2) “Mesh brush”: paint an area and vertices appear in it. 3) “Mesh eraser” removes extra triangles. 4) Manually: “Points and lines” - points along the outline (each connects to the previous one), a tap on the first point closes the outline, then “Auto-fill”; “Inner points” add vertices inside.|1）自动：“自动网格”或首次用“+图钉”点按。2）“网格画笔”：涂抹一个区域，其中会出现顶点。3）“网格橡皮擦”去除多余的三角形。4）手动：“点和线”——沿轮廓放置点（每个点与上一个相连），点按第一个点闭合轮廓，然后点按“自动填充”；“内部点”会在内部添加顶点。
The ways combine: start with “Points and lines”, then add an area with the “Mesh brush” tool or remove extra with the “Mesh eraser” tool.|这些方式可以组合使用：先用“点和线”，再用“网格画笔”工具添加区域，或用“网格橡皮擦”工具去除多余部分。
Cut fragment|剪切片段
This layer|此图层
No mesh: “Auto mesh”, “Mesh brush” or “Points and lines” → “Auto-fill”|没有网格：“自动网格”、“网格画笔”或“点和线”→“自动填充”
Copy fragment (with Ctrl)|复制片段（配合 Ctrl）
Cut fragment (with Ctrl)|剪切片段（配合 Ctrl）
Paste fragment (with Ctrl)|粘贴片段（配合 Ctrl）
A physical keyboard is needed. Undo, redo, copying, cutting and pasting a fragment work together with Ctrl.|需要物理键盘。撤销、重做以及复制、剪切、粘贴片段需配合 Ctrl 使用。
With a keyboard: Ctrl+C, Ctrl+X, Ctrl+V.|键盘：Ctrl+C、Ctrl+X、Ctrl+V。
above the canvas, when “Fill” is on|画布上方，开启“填充”时
{} %/s|{} %/秒
Font library|字体库
As a block|整体
Turn on “Path brush” and swipe a finger or stylus across the canvas|打开“路径画笔”，用手指或触控笔在画布上划动
Diameter|直径
Closed|闭合
Path brush|路径画笔
Path brush is off|路径画笔已关闭
Draw again to replace the path. Ending near the start closes the path.|重新绘制即可替换路径。终点靠近起点时路径闭合。
Reverse direction|反向
Per letter|逐字
Along a path|沿路径
Path rotation|路径旋转
Position on path|路径上的位置
An edit will set a key on this frame|修改会在此帧设置关键帧
Anchor|锚点
Swipe a finger or stylus across the canvas: the text will follow the drawn path|用手指或触控笔在画布上划动：文字将沿绘制的路径排列
Sag|弯度
Straight line|直线
Straight line of text|直线文本
Text path drawn|文字路径已绘制
Text layout|文字排列
Your fonts are stored in the app: they are available in all texts and projects without picking the file again.|自定义字体保存在应用中：无需重新选择文件，即可在所有文字和项目中使用。
No custom fonts yet|还没有自定义字体
Custom path|自定义路径
Speed along path|沿路径速度
Corner rounding|圆角
Select a text layer first|请先选择文字图层
Sweep: speed, 1/s|扫光：速度，1/秒
Letters appear one by one|字母逐个出现
Nested layers|嵌套图层
Height, px|高度，px
Motion|运动
Move Along Path|沿路径运动
Taper length, px|尖细长度，px
For a line layer: stroke ends taper, “Thickness” thickens or thins, “Calligraphy” is an angled nib|用于线条图层：笔画末端变尖，“粗细”加粗或变细，“书法”为斜角笔尖
Letters jitter; strength and frequency with keys|字母抖动，强度和频率可设关键帧
End taper|末端尖细
Gold|金色
From the center|从中心
Frames per second|每秒帧数
Calligraphy, px|书法，px
Time Quantization|时间量化
Contour and line|轮廓与线条
Contour Gradient|轮廓渐变
Copies|副本数
Ice|冰
Edge softness|边缘柔和度
The weight changes from and to|字重从起始值变到结束值
Neon|霓虹
Edge roughness|边缘粗糙度
Fire|火焰
Frame Echo|帧回声
Color flows along the drawing's edge; key “Offset” or set “Speed” to make the color run around the contour|颜色沿绘画边缘流动；为“偏移”设置关键帧或设置“速度”，颜色就会沿轮廓流动
A smooth tween updates in steps (for example 8 or 12 frames per second) for a frame-by-frame look|平滑补间按步更新（例如每秒 8 或 12 帧），呈现逐帧动画质感
Along a wave|沿波浪
In a circle|沿圆周
By direction|按方向
In a line|沿直线
Shape rotation, °|形状旋转，°
Position, %|位置，%
A semi-transparent trail of previous frames, for tweens and frame-by-frame; “Tint” colors the trail|过去帧的半透明拖影，适用于补间和逐帧；“着色”为拖影上色
Appear|出现
Drawing Progress|绘制进度
Progress, %|进度，%
Path and time|路径与时间
Rainbow|彩虹
Duplicates the drawing: in a circle (radial repeat, “Angle” is the arc), in a line, along a wave or in a grid; keys on “Phase” make the copies run|复制绘画：沿圆周（径向重复，“角度”为弧度）、沿直线、沿波浪或成网格；为“相位”设置关键帧可让副本移动
Tip glow|笔尖发光
Edge Glow|边缘发光
A glow on the shape's border; “Sweep” runs a light band across the edge (Glow Scan)|沿形状边界发光；“扫光”让一道光带掠过边缘（Glow Scan）
Phase shift|相位偏移
In a grid|成网格
Speed, rev/s|速度，转/秒
The layer travels along the shape starting from its own place; keys on “Position” and “Speed” use curves. For your own drawn path use the “Path” layer → “Attach to path…”|图层从自身位置开始沿形状移动；“位置”和“速度”的关键帧带曲线。使用自己绘制的路径：“路径”图层 → “附加到路径…”
Random characters settle into the text|随机字符逐渐组成文本
Lines first|先显示线条
Method|方式
Line, arc or shape; position with keys|直线、弧线或形状；位置可设关键帧
Stroke Taper|描边收尖
Text on a path and contour|沿路径和轮廓排列文字
Thickness, px|粗细，px
Tint|着色
Sweep angle, °|扫光角度，°
Nib angle, °|笔尖角度，°
Phase|相位
Shape and path|形状与路径
Numbers and time|数字与时间
A number or time runs from and to|数字或时间从起始值跑到结束值
Step, px|步长，px
Step, frames|步长，帧
Sweep width|扫光宽度
Width, px|宽度，px
Speed, %/s|速度，%/秒
Group selected: the mesh belongs to layer “{}”|已选中组：网格属于图层“{}”
Go to meshed layer|转到有网格的图层
Choose a Path layer|选择“路径”图层
Cancel drawing|取消绘制
Detach from path|从路径分离
Redraw path|重新绘制路径
Swipe across the canvas: the layer will follow the drawn path|在画布上滑动：图层将沿绘制的路径移动
Swipe across the canvas: this will be the layer's path|在画布上滑动：这将成为图层的路径
The dashed line on the canvas shows the path shape and size|画布上的虚线表示路径的形状和大小
Path “{}” redrawn|路径“{}”已重新绘制
Path drawn: the layer follows it (the effect's Position and Speed)|路径已绘制：图层沿其移动（效果的“位置”和“速度”）
No custom path yet: draw one or choose a Path layer|尚未设置自定义路径：请绘制或选择“路径”图层
Custom path: layer “{}”, the layer follows it|自定义路径：图层“{}”，图层沿其移动
The layer moves along the shape (dashed on the canvas) starting from where it is; Position and Speed keys use curves. Custom path: draw a path with the button in the effect or choose a Path layer|图层从当前位置起沿形状（画布上的虚线）移动；“位置”和“速度”关键帧使用曲线。自定义路径：用效果中的按钮绘制路径，或选择“路径”图层
The layer is also attached to path “{}”: the offsets add up|图层还附加在路径“{}”上：偏移量会叠加
No Path layers: draw a path|没有“路径”图层：请绘制路径
Add the Move Along Path effect first|请先添加“沿路径运动”效果
Effect paths during playback|播放时显示效果轨迹
The dashed shape or custom path of the selected layer's Move Along Path effect stays visible during Play; not exported|所选图层“沿路径运动”效果的形状或自定义路径虚线在播放时也可见；不会导出
Text on a path, your own fonts and text effects are covered in the lesson “Text on a path, fonts and text effects”.|沿路径文字、自定义字体和文字效果，请看课程“沿路径文字、字体和文字效果”。
Text on a path, fonts and text effects|沿路径文字、字体和文字效果
Layout, path shapes, keys and your own fonts|排列、路径形状、关键帧和自定义字体
Where the text settings are|文字设置在哪里
Select a text layer: the Text tab opens in the Properties panel. Path layout, text effects and fonts exist only for text layers. To move an image, drawing, group, PSD layer or symbol along a path, use the Move Along Path effect (lesson “Effects: path, echo and groups”).|选择文本图层：“属性”面板会打开“文本”选项卡。沿路径排列、文字效果和字体只适用于文本图层。图片、绘画、组、PSD 图层或元件沿路径移动请用“沿路径运动”效果（课程“效果：路径、回声和组”）。
On the Text tab open Text effects → Shape and path → Text on a path and contour. In the Text layout block choose Straight line of text or Along a path. For a straight line, Text on path bends it into an arc: Arc bend from -100 to 100.|在“文本”选项卡中打开“文字效果”→“形状与路径”→“沿路径和轮廓排列文字”。在“文字排列”中选择“直线文本”或“沿路径”。直线文本时，“路径文字”把它弯成弧形：“弧形弯曲”从 -100 到 100。
Path shapes|路径形状
Along a path places the letters on a shape: Circle (Diameter), Oval and Rectangle (Width and Height, plus Corner rounding for the rectangle), Straight line (Length), Arc (Width and Sag). Path rotation turns the shape. The dashed line on the canvas is the path of the selected text.|“沿路径”把字母排在形状上：“圆形”（直径）、“椭圆”和“矩形”（宽度和高度，矩形还有“圆角”）、“直线”（长度）、“弧形”（宽度和弯度）。“路径旋转”旋转形状。画布上的虚线是所选文字的路径。
Custom path and the Path brush|自定义路径和“路径画笔”
Choose Custom path and turn on Path brush, then draw on the canvas with a finger or stylus: the text follows the drawn line. While the brush is on, canvas touches only draw the path: the layer does not move and no other layer gets selected. Ending near the start closes the path; Closed toggles it manually.|选择“自定义路径”并打开“路径画笔”，然后用手指或手写笔在画布上画：文字会沿画出的线排列。画笔开启时，触摸画布只绘制路径：图层不会移动，也不会选中其他图层。终点靠近起点会闭合路径，“闭合”可手动切换。
Text on a path is selected by tapping its letters (or near them): empty space inside a large path passes the tap to the layers below.|沿路径的文字通过点按字母（或其附近）选中：大路径内部的空白处会把点按传给下面的图层。
Position, speed and anchor|位置、速度和锚点
Position on path shifts the text along the path in percent; Speed along path moves it by itself during playback (%/s). Anchor is the Start, Center or End of the line. Per letter places each letter on the path, As a block places the whole line; Along tangent turns the letters along the line, Reverse direction runs the text the other way.|“路径上的位置”按百分比沿路径移动文字，“沿路径速度”在播放时自动移动它（%/秒）。“锚点”为行的“起点”、“居中”或“终点”。“逐字”把每个字母放到路径上，“整体”放整行；“沿切线”让字母顺着线旋转，“反向”让文字朝另一方向走。
Text parameter keys|文字参数关键帧
Under Arc bend, Position on path and the Shake effect parameters there is ◆ Add key: a key on the current frame with the parameter value; ◇ Delete key removes it. The hint “An edit will set a key on this frame” means the parameter already has keys and any edit becomes a key at once. Between keys the value changes smoothly, like a transform.|“弧形弯曲”、“路径上的位置”和“抖动”效果参数下方有“◆ 添加关键帧”：在当前帧以参数值设置关键帧；“◇ 删除关键帧”将其删除。提示“修改会在此帧设置关键帧”表示该参数已有关键帧，任何修改都会立即成为关键帧。关键帧之间数值平滑变化，与变换相同。
Text effects are grouped: Appear (Typewriter (by letter), Character randomizer), Numbers and time (Counter / timecode), Motion (Shake), Shape and path (Text on a path and contour), Font weight (Font weight). Tapping a card turns the effect on; its parameters are under the card. Effects combine: for example, a typewriter on a path.|“文字效果”按组排列：“出现”（“打字机（逐字）”、“字符随机”）、“数字与时间”（“计数器 / 时间码”）、“运动”（“抖动”）、“形状与路径”（“沿路径和轮廓排列文字”）、“字重”（“字重”）。点按卡片开启效果，参数在卡片下方。效果可以叠加：例如沿路径的打字机。
On the Text tab expand Font library and tap Import font (TTF, OTF). The font is stored in the app: it is available at once to all texts and other projects. A .tsproj file carries the text fonts with the project; on another device they appear after the file is opened.|在“文本”选项卡展开“字体库”并点按“导入字体（TTF、OTF）”。字体保存在应用中：所有文字和其他项目都能立即使用。.tsproj 文件会随项目带上文字字体，在其他设备上打开文件后即可使用。
Long text on a large path makes a heavy image: on a weak device reduce the font size or the path shape.|大路径上的长文字会生成很大的图像：在性能较弱的设备上请减小字号或路径形状。
Warp, Mesh and layer effects (Properties → Effects) also work on text: they bend the finished image of the text.|网格变形（Warp）、Mesh 和图层效果（“属性”→“效果”）也适用于文字：它们弯曲已生成的文字图像。
Effects: path, echo and groups|效果：路径、回声和组
Move Along Path, Frame Echo and effect keys|“沿路径运动”、“帧回声”和效果关键帧
Where the effects are|效果在哪里
Select a layer, open Properties → Effects and add an effect from the Path and time group: Move Along Path, Frame Echo, Time Quantization. The effects work on images, drawings and frame-by-frame layers, text, PSD layers, groups and symbol instances.|选择图层，打开“属性”→“效果”，从“路径与时间”组添加效果：“沿路径运动”、“帧回声”、“时间量化”。效果适用于图片、绘画和逐帧图层、文字、PSD 图层、组以及元件实例。
Shape is Circle, Oval, Rectangle, Straight line, Arc or Custom path. The layer moves along the shape from where it is; Position, % and Speed, %/s are animated with keys. The dashed line on the canvas shows the path; during Play it stays visible while the setting “Effect paths during playback” is on.|“形状”可选“圆形”、“椭圆”、“矩形”、“直线”、“弧形”或“自定义路径”。图层从当前位置沿形状移动，“位置，%”和“速度，%/秒”可用关键帧动画。画布上的虚线显示轨迹；开启“播放时显示效果轨迹”设置时，播放中也可见。
The effect's custom path|效果的自定义路径
Tap Draw path and draw on the canvas with a finger: a new path layer appears and the layer moves along it. While drawing, the canvas does not move or stretch the layer and does not select other layers; an accidental tap does not cancel drawing. Cancel drawing turns it off, Detach from path removes the attachment.|点按“绘制路径”并用手指在画布上画：会出现新的路径图层，图层沿它移动。绘制期间画布不会移动或拉伸图层，也不会选中其他图层；误点不会取消绘制。“取消绘制”关闭绘制，“从路径分离”解除附着。
A semi-transparent trail of past frames: Repeats, Step, frames, Opacity, Damping and Tint. For a frame-by-frame layer each copy shows the drawing of its frame. For a group or PSD layer the whole content is copied (up to 96 layers in a group): bones, meshes and links inside also repeat the pose of the past frame.|过去帧的半透明拖尾：“重复次数”、“步长，帧”、“不透明度”、“阻尼”和“着色”。逐帧图层的副本显示其所在帧的画。组和 PSD 图层复制全部内容（组内最多 96 个图层）：内部的骨骼、网格和链接也重现过去帧的姿态。
Effect keys|效果关键帧
Put the playhead on a frame, tap ◆ Add Key on the timeline and change the effect parameters: the values are written into that key. With the Auto-Add Keys setting a key is set automatically when you edit. Effect keys appear on the timeline as a star above the layer key.|把播放头放到某帧，点按时间轴上的“◆ Add Key”，然后修改效果参数：数值会写入该关键帧。开启“自动添加关键帧”设置时，修改会自动设置关键帧。效果关键帧在时间轴上显示为图层关键帧上方的星形。
Layer type specifics|各类图层的特点
Group: the effect moves the whole group, echoes copy its subtree. PSD layer: offsets are in the coordinates of the PSD fitted to the canvas. Symbol: the effect is on the instance, the form inside changes with its own animation. Text: Move Along Path carries the whole block; Text on a path and contour lays out the letters on the path. Hidden layers and mask layers produce no echoes.|组：效果移动整个组，回声复制其子树。PSD 图层：偏移使用适配到画布的 PSD 坐标。元件：效果作用于实例，内部形态按自身动画变化。文字：“沿路径运动”移动整个文本块，“沿路径和轮廓排列文字”把字母排在路径上。隐藏图层和蒙版图层不产生回声。
Several effects combine in card order: for example, Move Along Path and then Frame Echo makes the trail follow the path.|多个效果按卡片顺序叠加：例如先“沿路径运动”再“帧回声”，拖尾会沿轨迹出现。
On a weak device keep Repeats at 3-4 for large groups: each copy is one more drawing pass.|在性能较弱的设备上，大组的“重复次数”保持 3-4：每个副本都多一次绘制。
Text layout block|“文字排列”区
Text tab, right panel|“文本”选项卡，右侧面板
in the Font library block|在“字体库”区块中
Move Along Path card|“沿路径运动”卡片
under the parameter on the Text tab|在“文本”选项卡的参数下方
under the path shapes|在路径形状下方
path shapes, Text layout block|路径形状，“文字排列”区
path shapes|路径形状
Text tab|“文字”选项卡
Not possible: the Path layer is inside this group|不可行：路径图层位于此组内
Clip speed: slower|剪辑速度：更慢
Clip speed: faster|剪辑速度：更快
Speed {}: the layer's keys and drawings were retimed, clip {} → {} frames, the project length is back to {} frames|速度 {}：图层的关键帧和绘画已重定时，片段 {} → {} 帧，项目长度恢复为 {} 帧
The path shape is now the same on all frames: keys of this parameter were removed (Undo restores them)|路径形状现在在所有帧上相同：已移除该参数的关键帧（撤销可恢复）
The "Properties" tab: position, scale, rotation, color, "Crop", "Clip" (speed) and "Effects": color, blur, glow, contour and line, repeat, path and time, Turbulent. Opacity "Opac." and the blend mode (Multiply, Screen…) are under the layer list for the selected layer.|“属性”选项卡：位置、缩放、旋转、颜色、“裁剪”、“片段”（速度）和“效果”：颜色、模糊、发光、轮廓与线条、重复、路径与时间、Turbulent。不透明度“不透明”和混合模式（Multiply、Screen…）位于所选图层的图层列表下方。
Shape size and pivot point|形状大小与轴心
"Width, px" and "Height, px" change the shape size, "Shape rotation, °" rotates it, "Corner rounding" rounds the corners. The layer's pivot point does not move: the path changes around it. "Shape" and "Along tangent" are the same on all frames: a new shape instantly replaces the old one on the canvas, in Play and in export. Size and rotation are shared too while "Auto-Add Keys" is off.|“宽度，px”和“高度，px”改变形状大小，“形状旋转，°”旋转形状，“圆角”使角变圆。图层的轴心不会移动：路径围绕它变化。“形状”和“沿切线”在所有帧上相同：新形状会立即在画布、播放和导出中替换旧形状。关闭“自动添加关键帧”时，大小和旋转也是共用的。
"Along tangent" only rotates the layer along the line and does not move it off the path.|“沿切线”只会让图层沿线条旋转，不会使它偏离路径。
"Frames per second" sets how many times per second the layer motion updates, "Phase shift" shifts the steps, "Nested layers" steps the group contents too. Transform, effect keys, mesh vertices and pins, and Turbulent all move in steps. While the mesh is being edited in "Mesh" mode, it is shown on the current frame, where the key will go.|“每秒帧数”决定图层运动每秒更新几次，“相位偏移”移动步进，“嵌套图层”让组内内容也按步进变化。变换、效果关键帧、网格顶点与图钉以及 Turbulent 都按步进运动。在“网格”模式下编辑网格时，网格显示在当前帧，也就是关键帧将要写入的位置。
Contour, repeat and several effects|轮廓、重复与多个效果
The "Contour and line" group ("Drawing Progress", "Contour Gradient", "Stroke Taper", "Edge Glow") and "Repeat" are drawn after bones and mesh: the effect takes the already bent layer image. Effects stack in card order; a still layer with static effects is computed once and is not recalculated in Play.|“轮廓与线条”组（“绘制进度”、“轮廓渐变”、“描边收尖”、“边缘发光”）和“重复”在骨骼和网格之后绘制：效果使用已经弯曲的图层画面。效果按卡片顺序叠加；带静态效果的静止图层只计算一次，播放时不会重新计算。
Drag the yellow marker on the canvas; "Pivot to center" in the "Properties" tab puts the point in the center of the frame. The pivot is saved in the project and used in export. Effects, changing the path shape or size, and clip speed do not move the pivot point: it stays bound to the object.|拖动画布上的黄色标记；“属性”选项卡中的“轴心居中”把轴心放到边框中心。轴心保存在项目中，并在导出时生效。效果、更改路径形状或大小以及片段速度都不会移动轴心：它始终绑定在对象上。
Clip speed|片段速度
The "Clip" tab in "Properties": the "Speed" slider from 0.10x to 3.0x, the − / + buttons and quick values. For an animated layer the timing of all keys is recalculated, effect keys included: "Move Along Path" stays at its place on the path. The 1x value returns the keys exactly to their original frames, and so does "Undo".|“属性”中的“片段”选项卡：“速度”滑块范围 0.10x–3.0x，− / + 按钮和快速值。对动画图层，所有关键帧的时间都会重新计算，效果关键帧也一样：“沿路径运动”保持在路径上的原位置。1x 会把关键帧精确恢复到原来的帧，“撤销”也一样。
Custom colors|自定义颜色
Inside|内侧
Outside|外侧
Both|两侧
As a wave|波浪
One by one|依次
Side|位置
Custom colors: {} of {} - tap a circle to change the color|自定义颜色：{} / {} - 点按圆圈更改颜色
+ Color|+ 颜色
Remove color|移除颜色
Color flows along the drawing's edge: inside, outside or on both sides; “Custom colors” - up to 5 colors as a wave or one by one|颜色沿图形边缘流动：内侧、外侧或两侧；“自定义颜色”——最多 5 种颜色，以波浪或依次流动
Contour layer|轮廓图层
Contour: {}|轮廓：{}
No other layers: add a line layer|没有其他图层：请添加线稿图层
No contour layer|不使用轮廓图层
Contour layer: “{}” - the fill goes onto the active layer, the contour stays unchanged|轮廓图层：“{}”——填充落在当前图层，轮廓保持不变
The contour layer is gone: choose it again|轮廓图层已不存在：请重新选择
The contour layer is still loading: tap again|轮廓图层仍在加载：请再点按一次
The contour layer has no drawing on this frame|轮廓图层在此帧上没有绘图
The contour layer is not on the canvas: fill is unavailable|轮廓图层不在画布上：无法填充
Tap outside the contour layer: tap inside its drawing|点按位置在轮廓图层之外：请点按其绘图内部
The fill reached the frame edges: the outline on the contour layer is not closed - increase “Gap”; “Undo” restores it|填充到达了画面边缘：轮廓图层上的轮廓未闭合——请增大“间隙”；“撤销”可恢复原状
“Fill” paints a closed area with the brush color in one tap. “All layers” also takes the outline from visible layers in the same place, “Contour layer” takes it only from the chosen line layer: the color goes onto the active layer and the lines stay unchanged. The gap closes gaps. “Lasso fill” fills the shape you trace with your finger.|“填充”一次点按即可用画笔颜色填充封闭区域。“所有图层”还会从同一位置的可见图层获取轮廓，“轮廓图层”只从选定的线稿图层获取：颜色落在当前图层，线条保持不变。间隙用于闭合缝隙。“套索填充”填充你用手指描出的形状。
Contour Gradient: side and custom colors|轮廓渐变：位置与自定义颜色
“Side” chooses where the color flows: “Inside”, “Outside” (a band around the drawing) or “Both”. “Palette” - “Custom colors”: up to 5 colors, a circle changes its color, “+ Color” adds one. “As a wave” - all colors run along the contour, “One by one” - the whole contour changes colors in turn. “Speed, rev/s” moves them in Play and export.|“位置”选择颜色流动的地方：“内侧”、“外侧”（图形周围的一圈）或“两侧”。“调色板”——“自定义颜色”：最多 5 种颜色，点圆圈更改颜色，“+ 颜色”添加。“波浪”——所有颜色沿轮廓流动，“依次”——整个轮廓轮流变色。“速度，转/秒”在播放和导出中让它们移动。
Color flow|颜色流动
Fill color|填充颜色
Effect visibility|效果可见性
The effect is off: its settings and keys are kept - the eye icon turns it back on|效果已关闭：参数和关键帧都会保留——点眼睛图标即可重新开启
Pause to change the effect: effects can't be changed during playback|请先暂停再修改效果：播放时无法更改效果
Playing: pause to change effects|正在播放：暂停后才能修改效果
Effect “{}” is on|效果“{}”已开启
Effect “{}” is off: its settings and keys are kept|效果“{}”已关闭：参数和关键帧都会保留
Effect eye|效果的眼睛图标
“Effect visibility” is the eye in the card header: a disabled effect is not applied to the layer, group or symbol on the canvas, in Play or in export, while its settings and keys stay; tap again to turn it back on, and Undo restores the previous state. Effects can't be changed during Play: pause first.|“效果可见性”是卡片标题中的眼睛图标：关闭的效果不会作用于画布、播放和导出中的图层、组或元件，但参数和关键帧都会保留；再点一次即可重新开启，撤销可恢复原状。播放时无法修改效果：请先暂停。
“Fill” paints a closed area with the brush color in one tap. “All layers” also takes the outline from visible layers in the same place, “Contour layer” takes it only from the chosen line layer: the color goes onto the active layer and the lines stay unchanged. The gap closes gaps. “Lasso fill” fills the shape you trace with your finger. “Fill color” - the circle at the start of the row - changes the color right away.|“填充”一次点击即可用画笔颜色填充封闭区域。“所有图层”也会从同一位置的可见图层获取轮廓，“轮廓图层”只从所选线稿图层获取：颜色落在当前图层上，线条保持不变。间隙用于封闭缝隙。“套索填充”填充你用手指圈出的形状。“填充颜色”（行首的圆圈）可直接更改颜色。
effect card header|效果卡片标题
effect card header, “Effects” tab|效果卡片标题，“效果”选项卡
Asymmetric wave|不对称波
Steps|阶梯
Position X|位置 X
Position Y|位置 Y
All properties|所有属性
Separate keys: an edit keys only the changed property|分离关键帧：编辑只为改动的属性设置关键帧
Shared keys: a key sets all layer properties|共享关键帧：关键帧设置图层的所有属性
A key must keep at least one property: to remove the whole key, delete it|关键帧至少要保留一个属性：要整个移除关键帧，请删除它
Linked handles|联动手柄
Flat|水平
Balance|平衡
Symmetric|对称
Mirror shape|镜像形状
Reset cycle settings|重置循环设置
Balance 50 % is a symmetric wave; lower means a fast rise and a slow fall, higher means the opposite. Phase shift sets where in the cycle the motion starts.|平衡 50 % 为对称波；更小为快速上升、缓慢下降，更大则相反。相位偏移决定运动从循环的哪个位置开始。
With a phase shift or reverse the motion does not start at the key value: there will be a jump at the key.|有相位偏移或反向时，运动不从关键帧的值开始：关键帧处会跳变。
The cycle does not end at the next key's value: the value will jump there.|循环不在下一个关键帧的值结束：那里的值会跳变。
Key properties|关键帧属性
Separate keys|分离关键帧
Reset property curves|重置属性曲线
An edit keys only the changed property; “f(x)” means the property has its own curve (choose it in the “Graph…” window)|编辑只为改动的属性设置关键帧；“f(x)” 表示该属性有自己的曲线（在“图表…”窗口中选择它）
Tap a property to add it to the key or remove it; “Separate keys” makes an edit key only the changed property|点按属性可将其加入或移出关键帧；“分离关键帧”使编辑只为改动的属性设置关键帧
Linked handles and node shape|联动手柄与节点形状
“Bezier” tab, under the X and Y fields. With “Linked handles” on, the second handle of a smooth node turns along with the first, as in Alight Motion: an S-curve without a kink. “Smooth” puts the node's handles on one straight line, “Corner” removes them - a sharp kink at the node, “Flat” lays them horizontally - the value pauses for a moment (a wave peak).|“贝塞尔”标签页，X 和 Y 输入框下方。开启“联动手柄”后，平滑节点的第二个手柄会跟随第一个转动，与 Alight Motion 相同：S 形曲线没有折角。“平滑”让节点的两个手柄处于一条直线上，“角点”去掉手柄——节点处出现急转折，“水平”把手柄放平——数值在这一刻短暂停住（波峰）。
“Smooth” is available for inner nodes; the end nodes only move their handles.|“平滑”仅用于中间节点；两端节点只能拖动手柄。
Cycle settings|循环设置
Under the loop mode are fine settings. “Phase shift” starts the cycle from another point of the wave - identical motions on different layers stop matching. “Balance” 50 % is a symmetric wave; less - a fast rise and slow fall, more - the opposite. “Reverse” plays the cycle backwards, “Mirror shape” flips the wave. “Reset cycle settings” restores the default.|循环模式下方是细调。“相位偏移”让循环从波形的另一处开始——不同图层上相同的运动不再同步。“平衡” 50 % 是对称波形；更小——快速上升、缓慢下降，更大——相反。“倒放”让循环倒着播放，“镜像形状”翻转波形。“重置循环设置”恢复原样。
If the motion starts or ends off the key value, the window warns about the jump.|如果运动不在关键帧的数值上开始或结束，窗口会提示跳变。
A curve for each property|每个属性的曲线
For a transform key, chips at the top of the window: “All properties”, “Position X”, “Position Y”, “Rotation”, “Scale”, “Opacity”. Pick a property: only its curve changes - X smooth, Y with a bounce, like separate graphs in Alight Motion. The f(x) mark means the property has its own curve. “All properties” edits the key's shared curve.|变换关键帧的窗口顶部有标签：“所有属性”、“位置 X”、“位置 Y”、“旋转”、“缩放”、“不透明度”。选择一个属性：只改变它的曲线——X 平滑、Y 带回弹，就像 Alight Motion 中的独立曲线图。f(x) 标记表示该属性有自己的曲线。“所有属性”编辑关键帧的共用曲线。
graph window, above the overshoot line|曲线图窗口，过冲行上方
In “Key properties” (“Properties” tab), “Separate keys” keys only the changed property; “Reset property curves” brings back the shared curve.|在“关键帧属性”（“属性”标签页）中，“分离关键帧”只为改动的属性设置关键帧；“重置属性曲线”恢复共用曲线。
Deform|变形
Push|推移
Twirl|旋转扭曲
Pen pressure|笔压
Deform: stroke over the drawing - Pinch, Expand, Push or Twirl; lifting the pen is one Undo step|变形：在画面上涂抹——收缩、扩展、推移或旋转扭曲；抬笔即为一步撤销
Selection frame|选区变换框
Frame around the selection: inside moves, corners and sides resize, the circle above the frame rotates; “Apply” or “Cancel”. Touching far away starts a new selection|选区变换框：框内拖动为移动，角和边调整大小，拖动框上方的圆圈旋转；点“应用”或“取消”。在远处触摸开始新的选区
The selection is empty: outline a slightly larger area or zoom in on the canvas|选区为空：请圈选稍大一些的区域，或放大画布
Cursor circle follows pressure|光标圆圈随笔压变化
Lighter pressure - smaller circle, harder - bigger (from 30 % to the full brush size). Turn off to keep the circle the same size|笔压越轻圆圈越小，越重越大（从笔刷大小的 30 % 到 100 %）。关闭后圆圈大小保持不变
{} · layer clip: frames {}–{}|{} · 图层片段：第 {}–{} 帧
Protect clips from accidental touches|防止误触改动片段
Clip edges and clip moving respond only after a short hold of the finger in place (with a vibration); a quick swipe scrolls the timeline and does not change the length. Off - an edge follows a horizontal drag right away. Vertical scrolling never changes the length|图层片段的边缘和移动仅在手指原地短按住后生效（有振动反馈）；快速滑动只滚动时间轴，不改变长度。关闭时水平拖动边缘立即生效。两种情况下垂直滚动都不会改变长度
Open “Actions” (or ⊕ above the layer list) and choose “Camera (Pan & Zoom)”. A project has one camera: it is a separate layer that draws nothing - the frame shows what the camera sees.|打开“操作”（或图层列表上方的 ⊕），选择“摄像机（平移和缩放）”。一个项目只有一台摄像机：它是单独的图层，本身不绘制任何内容——画面中显示的是摄像机看到的内容。
The frame and its bounds|画面及其边界
Frame bounds|画面边界
Camera position|摄像机位置
Select the camera layer in the list and change X and Y on the “Properties” tab. When the camera moves right, the scene in the frame moves left; when it moves up, the scene moves down. That is expected: the scene stays still, the view moves.|在列表中选择摄像机图层，在“属性”选项卡中修改 X 和 Y。摄像机向右移动时，画面中的场景向左移动；向上移动时，场景向下移动。这是正常的：场景不动，移动的是视角。
Zoom and rotation|缩放和旋转
Scale X is the camera zoom: 100% is the whole frame, 200% is twice as close, 50% is twice as far. Rotation tilts the camera: the scene in the frame turns the opposite way around the frame center.|Scale X 是摄像机的缩放：100% 为完整画面，200% 为拉近一倍，50% 为拉远一倍。Rotation 使摄像机倾斜：画面中的场景绕画面中心向相反方向旋转。
Motion keys|运动关键帧
Put the playhead at the start and tap “◆ Add Key”. Go to another frame and change X, Y, Scale X or Rotation - a second key appears and the camera glides between them. Camera key diamonds can be moved on its timeline row.|将播放头放在开头并点按“◆ Add Key”。转到另一帧，修改 X、Y、Scale X 或 Rotation——会出现第二个关键帧，摄像机会在两者之间平滑移动。摄像机关键帧的菱形可以在其时间轴行上拖动。
Smooth motion|平滑运动
Select a key diamond and tap “Curves (Easing)”: “Ease in”, “Ease out” or a custom curve. The camera speeds up and slows down softly, without jerks.|选择关键帧菱形并点按“曲线（缓动）”：“缓入”、“缓出”或自定义曲线。摄像机会柔和地加速和减速，没有顿挫。
Parallax|视差
Other layers have “Depth (parallax)” on the “Properties” tab: at 0 the layer follows the camera fully; the higher the value, the farther the layer and the less it shifts and zooms. This way the background lags behind the character.|其他图层在“属性”选项卡中有“深度（视差）”：0 表示图层完全随摄像机移动；数值越大，图层越远，移动和缩放就越少。这样背景就会落后于角色。
To the music and checking|配合音乐与检查
Place “Frame marker” flags on the music beats and put camera keys on the flags. Tap “Play”: the outlined frame is exactly what the export will contain.|在音乐节拍上放置“帧标记”旗标，并在旗标处设置摄像机关键帧。点按“播放”：边框内的画面正是导出的内容。
The camera does not change the frame size: the export size is set by the project size.|摄像机不会改变画面尺寸：导出尺寸由项目尺寸决定。
Flags, scissors and clips|旗标、剪刀和片段
Marking up to music and editing several layers at once|按音乐标记并同时编辑多个图层
Place flags|放置旗标
Tap “Frame marker” - an orange flag appears at the playhead; tap again to remove it. “Previous marker” and “Next marker” move the playhead to the neighboring flag.|点按“帧标记”——播放头处会出现橙色旗标；再点一次即可移除。“上一个标记”和“下一个标记”会将播放头移到相邻的旗标。
Label and move a flag|为旗标命名并移动
Tapping a flag on the ruler moves the playhead to it; a second tap opens a menu: a label (for example, chorus or pose 2), “Go to”, “To playhead”, “Delete flag”. Hold a flag and slide along the ruler to move it. All flag edits can be undone with Undo and are saved in the project.|点按标尺上的旗标会将播放头移到该处，再点一次打开菜单：标签（例如副歌或姿势 2）、“转到”、“移到播放头”、“删除旗标”。按住旗标并沿标尺拖动即可移动。所有旗标编辑都可以用 Undo 撤销，并保存在项目中。
A long press on the flag button opens the list of all flags in the project.|长按旗标按钮可打开项目中所有旗标的列表。
Scissors on the selection|按选择剪切
Select several layers (long press a timeline row) and tap “Split clip”: every clip the playhead is inside is split, as one Undo step. Layers where the playhead is outside the clip stay unchanged. If drawings of a frame-by-frame layer are selected, their exposures are split.|选择多个图层（长按时间轴行），然后点按“拆分片段”：播放头所在的所有片段都会被拆分，只占一个 Undo 步骤。播放头不在片段内的图层保持不变。如果选中了逐帧图层的画作，则拆分它们的曝光。
Edges of all selected clips|所有选中片段的边缘
With several layers selected, drag the edge of any of their clips: the same edge moves on all selected clips at once. No clip gets shorter than one frame or goes past the project - when one hits a limit, all stop.|选中多个图层时，拖动其中任一片段的边缘：所有选中片段的同一边缘会同时移动。任何片段都不会短于一帧，也不会超出项目范围——只要有一个到达极限，全部停止。
Collapsing groups and names|折叠组与名称
Tapping a group row collapses it both in the layer list and on the timeline - animation and visibility are not affected. A double tap on a layer or group name on the timeline opens “Layer name”.|点按组所在的行会在图层列表和时间轴中同时折叠该组——不影响动画和可见性。在时间轴上双击图层或组的名称会打开“图层名称”。
Flags are handy on music beats: clip edges and keys snap to them while “Magnet” is on.|旗标适合放在音乐节拍上：开启“磁吸”时，片段边缘和关键帧会吸附到旗标。
Flag {}|旗标 {}
Flag removed|已移除旗标
The playhead is outside the clips of the selected layers: place it inside a clip|播放头不在所选图层的片段内：请将其放在片段内
The playhead is outside the selected drawings: place it inside a drawing's exposure|播放头不在所选画作内：请将其放在画作的曝光范围内
Drawings split: {} (frame {})|已拆分画作：{}（第 {} 帧）
Flag|旗标
Flag label|旗标标签
To playhead|移到播放头
Delete flag|删除旗标
Flags|旗标
No flags yet: place one at the playhead with the flag button|暂无旗标：用旗标按钮在播放头处放置一个
The photo has several QR codes: {}. Tap the code you need or draw a frame around it and press “Recognize”|照片中有多个二维码：{}。点按需要的二维码，或用框圈出它并点按“识别”
Code {} · brush|二维码 {} · 画笔
Code {} · other QR|二维码 {} · 其他二维码
Code {} · not read|二维码 {} · 未读取
The frame contains several QR codes: leave only one brush code in it|框内有多个二维码：请只保留一个画笔二维码
None of the codes found looks like a VibeToon brush code|找到的二维码都不像 VibeToon 画笔二维码
Smart length (visible window)|智能长度（按可见窗口）
Only drawings of a frame-by-frame layer can be cycled|只能循环逐帧图层的绘画
No room for repeats: the maximum project length has been reached|没有空间放置重复：已达到项目最大时长
Cycle: {} repeats, drawings are linked to the originals|循环：重复 {} 次，绘画与原稿关联
New layers: smart length - both clip edges are visible on the timeline|新图层：智能长度——片段两端都在时间轴上可见
New layers: whole timeline|新图层：整条时间轴
Dim outside camera|相机外变暗
Make cycle|循环
New layer: smart length (window)|新图层：智能长度（按窗口）
New layer: whole timeline|新图层：整条时间轴
Repeat once|重复 1 次
Repeat 2 times|重复 2 次
Repeat 3 times|重复 3 次
The frame and dimming appear when the scene has a “Camera” layer|场景中有“相机”图层时才显示边框和变暗
The frame is what goes into the export. With a camera it has a crisp outline and everything outside is evenly dimmed with gray - the artwork stays visible but muted. Without a camera the canvas is clean. “Frame bounds” and “Dim outside camera” in “Actions” turn the outline and the dimming on and off; the camera layer's eye hides both. Zooming and rotating the canvas only change your view in the editor; “Reset canvas view” restores the original.|画框就是导出的内容。有相机时，画框有清晰的边框，画框外的一切被均匀的灰色压暗——画面仍可见，但变得柔和。没有相机时画布是干净的。“操作”中的“画面边界”和“相机外变暗”分别开关边框和变暗；关闭相机图层的眼睛可同时隐藏两者。缩放和旋转画布只改变编辑器中的视角；“重置画布视图”可恢复原始视图。
Camera zoom stays sharp: the frame is rendered at the full project size, without an intermediate downscaled image.|相机放大保持清晰：画框按项目的完整尺寸渲染，没有中间的缩小图像。
Cycle drawings|循环绘画
Select the drawings of a cycle (a walk step, a flicker) or put the playhead on one drawing and tap “Make cycle” → “Repeat 2 times”. The repeats go right after the originals and the following drawings shift. The repeats are linked to the originals: draw on any of them and all of them change, and the repeats take no disk space.|选中一个循环的绘画（走路的一步、闪烁），或把播放头放在一张绘画上，点按“循环”→“重复 2 次”。重复紧接在原稿之后，后面的绘画顺延。重复与原稿关联：在任何一张上绘画，所有重复都会改变，而且重复不占用磁盘空间。
drawings row, after “Paste drawings”|绘画行，在“粘贴绘画”之后
To turn a repeat into a separate drawing, use “Duplicate frame” on it and delete the repeat.|要让某个重复成为独立的绘画，在它上面使用“复制帧”，然后删除该重复。
Frame durations|帧时长
Following frames shift; drawings and other lengths are kept|后面的帧会顺延，绘画和其他时长保持不变
All frames:|所有帧：
The layer has no drawings of its own|该图层没有自己的绘画
Frame {} · from {}|第 {} 帧 · 从 {} 开始
All frames length: {}|所有帧时长：{}
Length of each frame|每帧的时长
Tap “Frame durations” in the drawings row: a list of the layer's drawings opens, each with its own “−” and “+”. The following drawings shift, their lengths and content stay the same; the “All frames” buttons set one length for all of them. You can drag the red handle on the edge of the drawing under the playhead with your finger - the layer clip edge follows.|点按绘画行中的“帧时长”：会打开该图层的绘画列表，每张都有自己的“−”和“+”。后面的绘画会顺延，它们的时长和内容不变；“所有帧”按钮为全部设置同一时长。播放头下绘画边缘的红色手柄可以用手指拖动——图层片段的边缘会随之移动。
Each change is undone with a single “Undo”; the lengths are saved in .tsproj.|每次更改都可用一次“撤销”撤回，时长保存在 .tsproj 中。
Maximum number of controllers reached|控制器数量已达上限
Controller deleted|控制器已删除
Two shape keys would land on the same node: delete the extra key or choose a different number of divisions|两个形状关键帧会落在同一节点上：请删除多余的关键帧或选择其他分段数
The layer has no mesh: create one in Mesh mode (“Auto mesh”)|该图层没有网格：请在 Mesh 模式中创建（“自动网格”）
Layer changed: shapes of the previous mesh were reset (Undo restores them)|已更换图层：之前网格的形状已重置（撤销可恢复）
The layer mesh is on another drawing: go to it|该图层的网格在另一张绘画上：请前往该绘画
Place the point on a controller node|请将点放在控制器的节点上
The mesh changed: old shapes were reset, shape key added|网格已改变：旧形状已重置，已添加形状关键帧
Node shape updated|节点形状已更新
Shape key added|已添加形状关键帧
This node has no shape key|该节点没有形状关键帧
Shape key deleted|形状关键帧已删除
No controllers: ≡ → “New controller”|没有控制器：≡ → “新建控制器”
Choose a controller|请选择控制器
Choose a mesh layer: ≡ → “Mesh layer”|请选择带网格的图层：≡ → “网格图层”
The controller layer was deleted: the controller is inactive. ≡ → “Mesh layer”|控制器的图层已删除：控制器不起作用。≡ → “网格图层”
The layer mesh changed: the shapes don't fit and are inactive. ADD KEY records new ones|图层网格已改变：形状不匹配且不起作用。ADD KEY 会记录新的形状
Put the point on a node, edit the mesh with the Mesh tools, then ADD KEY|将点放在节点上，用 Mesh 工具编辑网格，然后点 ADD KEY
2D Parameter Controller (Beta)|2D 参数控制器（测试版）
Experimental: a panel with a 2D pad (like in Live2D) moves the Mesh by shape keys. Open it in Mesh mode with the “2D controller β” button. When off, everything works as before and the project's controllers are kept|实验功能：带 2D 面板的控制器（类似 Live2D）按形状关键帧移动 Mesh 网格。在 Mesh 模式中用“2D 控制器 β”按钮打开。关闭时一切照旧，项目中的控制器会保留
2D controller β|2D 控制器 β
Close the 2D controller|关闭 2D 控制器
2D controller|2D 控制器
New controller|新建控制器
Axes linked: 2D pad|轴已关联：2D 面板
Axes unlinked: two sliders|轴已解除关联：两个滑块
Controller menu|控制器菜单
Rename…|重命名…
Axes and divisions…|轴与分段…
Mesh layer…|网格图层…
Delete controller|删除控制器
between nodes|在节点之间
◆ Frame|◆ 帧
◇ Frame|◇ 帧
Delete the controller?|删除控制器？
The controller's shape keys and timeline keys will be deleted. You can revert this with Undo.|控制器的形状关键帧和时间轴关键帧将被删除。可用撤销恢复。
Controller 2D pad|控制器 2D 面板
Controller name|控制器名称
Axes and divisions|轴与分段
X axis (horizontal)|X 轴（水平）
Y axis (vertical)|Y 轴（垂直）
Shape keys stay at nodes with the same position. Node labels are, for example, “closed”, “half open”, “open”.|形状关键帧保留在位置相同的节点上。节点标签例如“闭合”“半开”“张开”。
Axis name|轴名称
Divisions|分段
single axis|单轴
Node|节点
Mesh layer|网格图层
The project has no mesh layers: select a layer, turn on Mesh mode and tap “Auto mesh” (or “Mesh brush”, “Points and lines”).|项目中没有带网格的图层：选择一个图层，打开 Mesh 模式并点按“自动网格”（或“网格画笔”“点与线”）。
Changing the layer resets the shapes: they were recorded for the vertices of the previous mesh (Undo restores them).|更换图层会重置形状：它们是为之前网格的顶点记录的（撤销可恢复）。
Mesh layers…|网格图层…
Mesh layers|网格图层
Check the layers this controller changes: one node key records the shapes of all checked layers.|勾选此控制器要改变的图层：一个节点关键帧会记录所有勾选图层的形状。
Layer deleted|图层已删除
inactive|不起作用
Unchecking removes this layer’s shapes (Undo restores them). A new layer gets shapes on the next ADD KEY.|取消勾选会删除该图层的形状（可撤销恢复）。新图层会在下次 ADD KEY 时获得形状。
Bind selected|绑定所选图层
The controller already has the maximum number of layers|该控制器的图层数量已达上限
Layer unbound: its shapes were removed (Undo restores them)|已解除图层绑定：其形状已删除（可撤销恢复）
No new mesh layers among the selected ones|所选图层中没有新的网格图层
Mesh layers bound: {}|已绑定网格图层：{}
Mesh changed on layers: {} - their old shapes were reset, key recorded|网格已改变的图层：{} - 其旧形状已重置，关键帧已记录
Node key updated: {} layers|节点关键帧已更新：{} 个图层
Shape key added: {} layers|已添加形状关键帧：{} 个图层
Bind mesh layers: ≡ → “Mesh layers”|请绑定网格图层：≡ → “网格图层”
The controller’s layers were deleted: the controller is inactive. ≡ → “Mesh layers”|控制器的图层已删除：控制器不起作用。≡ → “网格图层”
The bound layers have no mesh: create one in Mesh mode (“Auto mesh”)|绑定的图层没有网格：请在 Mesh 模式中创建（“自动网格”）
Mesh changed on layers: {} - their old shapes are inactive. ADD KEY records new ones|网格已改变的图层：{} - 其旧形状不起作用。ADD KEY 会记录新形状
Mesh layers: {} of {}. Put the point on a node, edit the meshes with Mesh tools, then ADD KEY|网格图层：{}/{}。将点放到节点上，用 Mesh 工具编辑网格，然后点 ADD KEY
Mesh edit not recorded: ADD KEY will record it into this node (or Undo)|网格修改尚未记录：ADD KEY 会把它记录到此节点（或撤销）
There is an unrecorded mesh or pin edit: ADD KEY records it into the point’s node|有未记录的网格或图钉修改：ADD KEY 会把它记录到当前点所在的节点
Node key recorded only for layer “{}”|节点关键帧仅为图层“{}”记录
New controller…|新建控制器…
Node label…|节点标签…
Node label|节点标签
ADD KEY only for layer|仅为图层 ADD KEY
Edit layer:|编辑图层：
Selected mesh layers will be bound to the controller. Axis and node names can be changed later.|选中的网格图层将绑定到控制器。轴和节点的名称以后可以修改。
Custom 2D (X × Y)|自定义 2D（X × Y）
Mouth: Mouth Form × Mouth Open|嘴：Mouth Form × Mouth Open
Vowels: MOUTH A I U E O|元音：MOUTH A I U E O
Eye: Eyeball X × Eyeball Y|眼睛：Eyeball X × Eyeball Y
Slider: one axis 0..1|滑块：单轴 0..1
Mouth|嘴
Vowels|元音
Eye|眼睛
Slider|滑块
Custom 2D|自定义 2D
Key recorded into a new node between nodes: {}|关键帧已记录到节点之间的新节点：{}
Key recorded into the nearest node: {}|关键帧已记录到最近的节点：{}
Edited layers bound to the controller: {}|已编辑的图层已绑定到控制器：{}
Edits on unbound layers: {}. ADD KEY binds them and records the shape|未绑定图层有编辑：{}。ADD KEY 会绑定它们并记录形状
ADD KEY adds a node|ADD KEY 将添加节点
Previous 2D controller key|上一个 2D 控制器关键帧
Next 2D controller key|下一个 2D 控制器关键帧
Collapse controller|折叠控制器
Expand controller|展开控制器
Collapse others|折叠其他
2D controller: edits wait for ADD KEY, no timeline keys are written|2D 控制器：编辑等待 ADD KEY，不写入时间轴关键帧
transform only|仅变换
Moving, scaling and rotating a layer with the Transform tool while the controller is open is also recorded into the key (the layer binds itself, no mesh needed).|控制器打开时，用“变换”工具对图层的移动、缩放和旋转也会记录到关键帧中（图层会自动绑定，无需网格）。
Transform recorded into the node key: layers {}|变换已记录到节点关键帧：图层 {}
Unrecorded layer transform: {}. ADD KEY records it into the point's node|未记录的图层变换：{}。ADD KEY 会将其记录到该点的节点
Ease in and out|缓入缓出
2D keys deleted: {}|已删除 2D 关键帧：{}
2D key transition|2D 关键帧过渡
Select 2D keys on the timeline|请在时间轴上选择 2D 关键帧
2D key curve|2D 关键帧曲线
How the axis value moves to the next key. The value stays within the axis range 0..1.|轴值向下一个关键帧的过渡方式。数值不会超出轴的范围 0..1。
There is already a key on this frame|此帧已有关键帧
Maximum number of folders reached|文件夹数量已达上限
Folder {}|文件夹 {}
2D keys|2D 关键帧
All controller keys|控制器的全部关键帧
Show axis rows|显示轴行
Hide axis rows|隐藏轴行
Controller key on the current frame|在当前帧添加控制器关键帧
Axis key on the current frame|在当前帧添加轴关键帧
Show the 2D controller window|显示 2D 控制器窗口
Expand the 2D controller window|展开 2D 控制器窗口
Collapse the 2D controller window to its title bar|将 2D 控制器窗口折叠为标题栏
New folder…|新建文件夹…
Hide at the edge|隐藏到边缘
Color and folder…|颜色和文件夹…
Remove the frame key|移除此帧关键帧
Expand folder|展开文件夹
Collapse folder|折叠文件夹
Label color|标签颜色
Controller|控制器
Label color: the controller's keys on the timeline|标签颜色：时间轴上控制器关键帧的颜色
Folder name|文件夹名称
Color label|颜色标签
Delete folder (controllers are kept)|删除文件夹（控制器会保留）
Axis slider|轴滑块
Axis key on this frame: tap to update, long press to remove|此帧的轴关键帧：点按更新，长按移除
Set an axis key on this frame|在此帧设置轴关键帧
2D key transition: {}|2D 关键帧过渡：{}
2D key curve: {}|2D 关键帧曲线：{}
Window size|窗口大小
Transition presets|过渡预设
Transition: Graph…|过渡：曲线图…
Centred slider: −1..0..1|居中滑块：−1..0..1
Centred slider|居中滑块
Neutral in the centre, shapes to the left (−1) and right (+1) - like HEART_EYES or brows in Live2D|中间为中性，形态向左（−1）和向右（+1）——如 Live2D 中的 HEART_EYES 或眉毛
Splatter|飞溅
Select 2 or more keys on the timeline|在时间轴上选择 2 个或更多关键帧
There are already 60 brush groups: delete the ones you don't need|画笔分组已达 60 个：请删除不需要的分组
Gouache|水粉
Ribbon|丝带
Chalk|粉笔
Soft Glow|柔光
Outline: brush colour inside, a darker rim of the same hue along the edge; a stroke that overlaps itself keeps a single contour|描边：内部为画笔颜色，边缘为同色相的较深轮廓；自身重叠的笔画仍只有一条外轮廓
Cross-Hatching|交叉排线
Dry Marker|干马克笔
Tempo of selected keys|所选关键帧的节奏
Charcoal|炭笔
Hold still in Transform mode or with the brush and eraser (also in full-screen drawing): the dot under your finger is undone and the Color Picker appears. Disabled while selecting or deforming|在变换模式下或使用画笔和橡皮擦时（包括全屏绘画）保持不动：手指下的点会被撤销并出现取色器。选择和变形时禁用
No brushes in this group yet: tap the folder icon on a brush → choose a group|此分组中还没有画笔：点击画笔旁的文件夹图标 → 选择分组
All brushes|全部画笔
Brush group|画笔分组
Group name|分组名称
For example: Lineart, Textures, Backgrounds|例如：线稿、纹理、背景
Recently used|最近使用
New brush group|新建画笔分组
New group…|新建分组…
Rename group|重命名分组
Remove from group|移出分组
Delete group (brushes are kept)|删除分组（画笔保留）
2D controller: a living eye|2D 控制器：灵动的眼睛
2D pad|2D 面板
“Box-select keys”: draw around the key diamonds and an action row appears. “Copy” remembers the keys, “Cut” remembers and removes them, “Paste” places them starting at the playhead frame, “Duplicate” (two sheets) right after the selected ones. “Curves (Easing)” opens the smoothness graph: drag a node and its handles. Details are in the lesson on keys and graphs.|“框选关键帧”：圈住关键帧菱形，会出现操作栏。“复制”记住关键帧，“剪切”记住并移除，“粘贴”从播放头所在帧开始放置，“复制一份”（两张纸图标）放在所选关键帧之后。“曲线（缓动）”打开缓动图：拖动节点及其手柄。详见关键帧与图表课程。
“Duplicate” (the two-sheets icon) places a copy of the selected keys right after the last selected frame, handy for repeating a motion. Whatever you copied before stays: “Paste” still inserts the earlier keys. “Reverse” (circular arrow) flips the order of the selected keys, “Delete keys” (trash can) removes them.|“复制一份”（两张纸图标）把所选关键帧的副本放在最后一个所选帧之后，便于重复动作。之前复制的内容仍保留：“粘贴”仍会插入原来的关键帧。“倒放”（环形箭头）反转所选关键帧的顺序，“删除关键帧”（垃圾桶）将其删除。
“Properties” → “Clip” → “Tempo of selected keys”|“属性”→“片段”→“所选关键帧的节奏”
Animate on the timeline|在时间轴上制作动画
Gaze and blink from four mesh layers|用四个网格图层制作视线与眨眼
Turn on the 2D controller|开启 2D 控制器
Select 2 or more keys on the timeline and open “Properties” → “Clip”: in “Tempo of selected keys”, “Stretch ×2” slows the motion down (keys spread twice as far apart) and “Compress ÷2” speeds it up. The speed of the whole clip is right next to it.|在时间轴上选择 2 个或更多关键帧，打开“属性”→“片段”：在“所选关键帧的节奏”中，“拉伸 ×2”让动作变慢（关键帧间距加倍），“压缩 ÷2”让动作变快。旁边是整个片段的速度。
Select the eyelid and eye-white layers, then “New controller…” → “Slider: one axis 0..1” and rename it “Blink”. Set the slider to 1, move the upper-eyelid vertices down to the lower lid (squeeze the eye white under the lids) and tap “ADD KEY”. Position 0 is the open eye.|选择眼睑和眼白图层，“新建控制器…”→“滑块：单轴 0..1”，重命名为“眨眼”。把滑块设为 1，将上眼睑的顶点拉到下眼睑处（把眼白压到眼睑下），然后点“ADD KEY”。位置 0 为睁眼。
Select the iris layer and both eyelid layers and tap “2D controller β”. In the controller window open the menu and choose “New controller…” → “Eye: Eyeball X × Eyeball Y”. The selected mesh layers are bound right away; you can change them later via “Mesh layers…”.|选择虹膜图层和两个眼睑图层，点“2D 控制器 β”。在控制器窗口中打开菜单，选择“新建控制器…”→“眼睛：Eyeball X × Eyeball Y”。所选的网格图层会立即绑定，之后可通过“网格图层…”更改。
Each part of the eye goes on its own layer, otherwise it can't move separately. Tap “Add layer” four times and draw from bottom to top: the eye white, the iris with the pupil, the lower lid with lashes, the upper lid with lashes. Naming the layers keeps things clear.|眼睛的每个部分都放在单独的图层上，否则无法单独移动。点四次“添加图层”，从下到上依次绘制：眼白、带瞳孔的虹膜、带睫毛的下眼睑、带睫毛的上眼睑。给图层命名可以避免混淆。
A shape key is set for all bound layers at once; “ADD KEY only for layer” in the menu sets it for one.|形状关键帧会同时设置给所有绑定的图层；菜单中的“仅为图层 ADD KEY”只设置一个图层。
Gaze keys: ADD KEY|视线关键帧：ADD KEY
The “Gaze” controller|“视线”控制器
The “Blink” controller|“眨眼”控制器
Tap “Box-select keys” next to “◆ Add Key”, draw a box around keys and drag - they move together. An action row appears: “Copy”, “Paste” and the icons “Shared curve” (graph), “Reverse” (circular arrow), “Duplicate” (two sheets) and “Delete keys” (trash can). Tempo (“Stretch ×2”, “Compress ÷2”) is in “Properties” → “Clip”.|点“◆ Add Key”旁的“框选关键帧”，圈住关键帧并拖动，它们会一起移动。会出现操作栏：“复制”、“粘贴”以及图标“共享曲线”（图表）、“倒放”（环形箭头）、“复制一份”（两张纸）和“删除关键帧”（垃圾桶）。节奏（“拉伸 ×2”、“压缩 ÷2”）在“属性”→“片段”中。
Switch to “Mesh” mode, select a layer and tap “Auto mesh”. Repeat for all four layers: “Standard” is enough for the iris, the lashed eyelids are better with “High” - the lid bends more smoothly.|切换到“网格”模式，选择图层并点“自动网格”。对四个图层都重复一遍：虹膜用“标准”就够了，带睫毛的眼睑最好用“高”——眼睑弯曲更平滑。
Drag the point on the 2D pad to the right edge, move the iris mesh vertices to the right (you can nudge the lids along) and tap “ADD KEY”. Do the same for left, up and down. Between nodes the shapes blend on their own: a point in between gives a diagonal glance.|把 2D 面板上的点拖到右边缘，将虹膜网格的顶点向右移动（眼睑也可以稍微跟着拉），然后点“ADD KEY”。左、上、下也同样操作。节点之间的形状会自动混合：中间的点就是斜视。
While the window is open, mesh edits wait for ADD KEY and don't write timeline keys.|窗口打开时，网格编辑会等待 ADD KEY，不会写入时间轴关键帧。
Try it right here in the app: draw an eye on four layers (upper lashes, iris with pupil, eye white, lower lashes), put a Mesh on each layer and experiment with the 2D controller keys: glancing sideways, blinking, squinting.|现在就在应用里试试：在四个图层上画一只眼睛（上睫毛、带瞳孔的虹膜、眼白、下睫毛），给每个图层加上网格，然后尝试 2D 控制器的关键帧：左右看、眨眼、眯眼。
Try it yourself|自己试试
Workflow: layers → a mesh on each layer → controller and keys. That way the key shapes sit on a finished mesh.|工作顺序：图层 → 每个图层的网格 → 控制器和关键帧。这样关键帧形状会建立在完成的网格上。
Put the playhead on a frame, move the controller point and tap “◆ Frame” - a key in the controller's colour appears in the “2D” group on the timeline. “Blink” keyed 0 → 1 → 0 over 3-4 frames makes a lively blink; the gaze follows a curve between keys.|把播放头放在某一帧，移动控制器的点并点“◆ 帧”——时间轴的“2D”组中会出现控制器颜色的关键帧。“眨眼”在 3-4 帧内设为 0 → 1 → 0 就是生动的眨眼；视线在关键帧之间沿曲线变化。
A mesh on every layer|每个图层一个网格
Key tempo|关键帧节奏
Four eye layers|眼睛的四个图层
This is a beta feature: “Settings” → “2D Parameter Controller (Beta)”. After that the “2D controller β” button appears in “Mesh” mode.|这是测试版功能：“设置”→“2D 参数控制器（测试版）”。之后在“网格”模式中会出现“2D 控制器 β”按钮。
“Properties” tabs|“属性”选项卡
2D controller window|2D 控制器窗口
2D controller window, at the bottom|2D 控制器窗口底部
key action row (graph icon)|关键帧操作栏（图表图标）
key action row (icon)|关键帧操作栏（图标）
2D controller window header|2D 控制器窗口标题栏
G-Pen|G笔
Fibers|纤维
Pastel|粉彩
Highlighter|荧光笔
Not a single cycle repeat fits before the end of the project|到项目结尾放不下任何一次循环重复
What works with the 2D controller|哪些工具适用于 2D 控制器
2D controller keys record only the deformation of layers with a mesh. These work: in “Mesh” mode the deforming “Brush” (pushes mesh vertices), dragging vertices and “Pin”, a mesh built with “Points and lines”, plus “Warp”, “Perspective” and “Transform”. “Deform” in drawing mode is a different tool: it changes the pixels of the drawing and cannot create 2D controller keys.|2D 控制器的关键帧只记录带网格图层的变形。可用的有：“网格”模式中的变形“画笔”（推动网格顶点）、拖动顶点和“图钉”、用“点和线”构建的网格，以及“网格变形”、“透视”和“变换”。绘画模式中的“变形”是另一种工具：它修改绘画的像素，无法创建 2D 控制器关键帧。
left panel in “Mesh” mode (mesh deform brush)|“网格”模式下的左侧面板（网格变形画笔）
left tool panel (not for the 2D controller)|左侧工具面板（不用于 2D 控制器）
The “Deform” brush edits the drawing itself - for the 2D controller use the “Brush” in “Mesh” mode.|“变形”画笔修改的是绘画本身——2D 控制器请使用“网格”模式中的“画笔”。
Custom cycle length…|自定义循环长度…
To the end of the project|直到项目结尾
Cycle: {} frames ×{}|循环：{} 帧 ×{}
Custom cycle length|自定义循环长度
Select the cycle drawings on a frame-by-frame layer or put the playhead on a drawing|在逐帧图层上选中循环的绘画，或将播放头放在一幅绘画上
One cycle: {} frames ({} s)|一个循环：{} 帧（{} 秒）
Cycle length, seconds|循环长度（秒）
Cycle length, frames|循环长度（帧）
Repeats: {} · total {} frames ({} s)|重复：{} · 共 {} 帧（{} 秒）
The length is rounded to whole cycles: the end meets the start seamlessly|长度取整到完整循环：结尾与开头无缝衔接
Enter a length greater than zero (at most {} cycles)|请输入大于零的长度（不超过 {} 个循环）
Texture volume|纹理体积
Pressure → grain|压力 → 颗粒
Works with grainy brushes: pencil, charcoal, pastel, dry marker, gouache|仅对带颗粒的画笔有效：铅笔、炭笔、粉彩、干马克笔、水粉
Pressure → transparency: {}%|压力 → 透明度：{}%
Pressure → transparency|压力 → 透明度
With «Pressure → grain»: how much texture stays at firm pressure («Pastel»). Without it: texture valleys are darker than the brush color («Gouache»)|开启「压力 → 颗粒」时：用力按压时保留多少纹理（「粉彩」）。未开启时：纹理凹处比画笔颜色更深（「水粉」）
Pen only: the lighter the pressure, the more transparent the stroke. 0 is off (the brushes keep their own values from the Brush Studio), 100 makes the lightest touch almost invisible. The brush sets thickness by pressure; this setting controls only transparency. The marker, Outline and eraser are not affected|仅限手写笔：压力越轻，笔触越透明。0 为关闭（保留「画笔工作室」中各画笔自己的数值），100 时最轻的触碰几乎看不见。粗细由画笔按压力决定，此设置只控制透明度。马克笔、「描边」和橡皮擦不受影响
To window|到窗口
Long hold|长按
Slide to edge|收到边缘
Close color window|关闭颜色窗口
Palm rejection|防误触（手掌）
Like Krita's «Touch painting: auto»: after the first pen touch, fingers and the palm no longer draw - fingers only pan, zoom and rotate the canvas, a two-finger tap is «Undo». Turn off if you draw with both a finger and a pen|类似 Krita 的「触摸绘画：自动」：手写笔第一次触碰后，手指和手掌不再绘画——手指只用于平移、缩放和旋转画布，双指轻点为「撤销」。如果你同时用手指和手写笔绘画，请关闭此项
How the pen behaves on the «Size» and «Opac.» fields and panel sliders. «After hold» (default): a pen swipe scrolls the row; the value changes only if you hold the pen on the field and then drag. «Long hold» is even safer. «Immediately» works as before. The brush row can also be scrolled by the grip strip on the left|手写笔在「大小」「不透明」字段和面板滑块上的行为。「按住后」（默认）：用笔滑动会滚动该行，只有在字段上按住笔再拖动时数值才会改变。「长按」更可靠。「立即」与以前相同。画笔行也可以通过左侧的拖动条滚动
A large touch area counts as a palm: the stroke it started is canceled and the touch does not trigger «Undo». Works on screens that report touch size|较大的触摸面积视为手掌：由它开始的笔触会被取消，该触摸不会触发「撤销」。适用于能报告触摸大小的屏幕
Palm by touch size|按触摸大小识别手掌
Stroke at the canvas edge: the layer is getting a margin beyond the edge, please wait|画布边缘的笔触：图层正在扩展到边缘之外，请稍候
Pen response on panels|手写笔在面板上的响应
No finger drawing after pen|使用手写笔后手指不绘画
Show color window|显示颜色窗口
After hold|按住后
Drag to scroll the panel|拖动以滚动面板
Expanding layer|正在扩展图层
Immediately|立即
"""

ZH_BY_RU = r"""
Alpha|锁透明
Clip|剪贴
"""
