// 0.3.0: расширенные параметры кисти (свои кисти): разбор упакованного массива из Kotlin (BrushGpu.pack), режимы
// смешивания штриха со слоем, проверка текстур кончика/узора и выбор вытесняемой текстуры кэша. Чистые правила без GL -
// проверяются нативным тестом в CI (BrushExtPolicyTest), Paint.cpp только переводит их в вызовы GL.
#pragma once

#include <cmath>
#include <cstdint>
#include <vector>

namespace vt {
namespace brushext {

// Порядок полей - как в BrushGpu.kt (менять только вместе).
enum Field : int {
    kTipStrength = 0,    // 0 - кончика нет (круг/квадрат как раньше)
    kShapeSmoothing,     // 0 - жёсткий порог маски кончика, 1 - плавная маска
    kType,               // 0 - моно, 1 - акварель, 2 - двойная, 3 - обводка (0.8.17)
    kBlend,              // 0 - обычный, 1 - сложение, 2 - экран, 3 - позади
    kPatMode,            // 0 - узора нет, 1 - на холсте, 2 - в штампе
    kPatStrength,
    kPatLower,
    kPatScale,
    kPatAngle,           // радианы
    kPatOffX,
    kPatOffY,
    kPatSmoothing,
    kHsv,                // 1 - у штампов есть разброс цвета (HSV в шейдере)
    kOutlineRing,        // 0.8.17: «Обводка» - доля радиуса под тёмную кайму (0.05..0.9)
    kOutlineDark,        // 0.8.17: насколько кайма темнее цвета кисти (0..1)
    kGrainSlab,          // 0.8.18: зерно «вдоль штриха» - полуширина полосы ближайших штампов (доля радиуса; 0 - нет)
    kAux,                // 0.8.19: 1 - штампы несут путь штриха (поле 6) и нажим (поле 7) вместо сдвигов цвета
    kPressureGrain,      // 0.8.19: «Нажим → зерно» 0..1 - слабый нажим рассыпает зерно, сильный насыщает
    kGrainShade,         // 0.8.19: «Объём текстуры» 0..1 - впадины зерна темнее цвета кисти
    kHatchSpacing,       // 0.8.19: базовый интервал кисти (шаг штампов для штриховки «║»; 0.8.20 - полшага у первого штампа ленты)
    kBrushRadius,        // 0.8.20: радиус кисти без нажима (px) - число линий «═» не меняется по штриху, при слабом нажиме они сходятся
    kCount = 21
};

constexpr int kMaxSide = 256;   // как BrushTextures.MAX_SIDE
constexpr int kMinSide = 4;
constexpr int kCacheMax = 24;   // текстур кончиков/узоров в GPU (по 64 КБ максимум)

struct Ext {
    float tipStrength = 0.f;
    float shapeSmoothing = 1.f;
    int type = 0;
    int blend = 0;
    int patMode = 0;
    float patStrength = 1.f, patLower = 0.f, patScale = 1.f, patAngle = 0.f, patOffX = 0.f, patOffY = 0.f, patSmoothing = 1.f;
    int hsv = 0;
    float outlineRing = 0.32f, outlineDark = 0.5f;
    float grainSlab = 0.f;
    int aux = 0;
    float pressureGrain = 0.f, grainShade = 0.f, hatchSpacing = 0.f;
    float brushRadius = 0.f;
};

constexpr int kTypeOutline = 3;

inline float clampf(float v, float lo, float hi, float def) {
    if (!std::isfinite(v)) return def;
    return v < lo ? lo : (v > hi ? hi : v);
}
inline float clamp01(float v) { return v < 0.f ? 0.f : (v > 1.f ? 1.f : v); }
inline int clampi(float v, int lo, int hi) {
    if (!std::isfinite(v)) return lo;
    const int i = static_cast<int>(std::lround(v));
    return i < lo ? lo : (i > hi ? hi : i);
}

// Массив короче kCount или null - значения по умолчанию (кисть как в 0.2). NaN/выход за пределы - в допустимое.
inline Ext unpack(const float* v, int n) {
    Ext e;
    if (!v || n < kCount) return e;
    e.tipStrength = clampf(v[kTipStrength], 0.f, 1.f, 0.f);
    e.shapeSmoothing = clampf(v[kShapeSmoothing], 0.f, 1.f, 1.f);
    e.type = clampi(v[kType], 0, kTypeOutline);
    e.blend = clampi(v[kBlend], 0, 3);
    e.patMode = clampi(v[kPatMode], 0, 2);
    e.patStrength = clampf(v[kPatStrength], 0.f, 1.f, 1.f);
    e.patLower = clampf(v[kPatLower], 0.f, 1.f, 0.f);
    e.patScale = clampf(v[kPatScale], 0.1f, 10.f, 1.f);
    e.patAngle = clampf(v[kPatAngle], -6.2832f, 6.2832f, 0.f);
    e.patOffX = clampf(v[kPatOffX], -4096.f, 4096.f, 0.f);
    e.patOffY = clampf(v[kPatOffY], -4096.f, 4096.f, 0.f);
    e.patSmoothing = clampf(v[kPatSmoothing], 0.f, 1.f, 1.f);
    e.hsv = clampi(v[kHsv], 0, 1);
    e.outlineRing = clampf(v[kOutlineRing], 0.05f, 0.9f, 0.32f);
    e.outlineDark = clampf(v[kOutlineDark], 0.f, 1.f, 0.5f);
    e.grainSlab = clampf(v[kGrainSlab], 0.f, 2.f, 0.f);
    e.aux = clampi(v[kAux], 0, 1);
    e.pressureGrain = clampf(v[kPressureGrain], 0.f, 1.f, 0.f);
    e.grainShade = clampf(v[kGrainShade], 0.f, 1.f, 0.f);
    e.hatchSpacing = clampf(v[kHatchSpacing], 0.f, 3.f, 0.f);
    e.brushRadius = clampf(v[kBrushRadius], 0.f, 750.f, 0.f);
    if (e.hsv == 1) e.aux = 0;   // поля 6-8 заняты сдвигами цвета
    return e;
}

// ---- 0.8.19: зерно по пути штриха и процедурные штриховки (GrainGl.kt) ----
// 0.8.20: kRibbon - плоская лента сухого маркера (квадратная форма, мягкие волокна вдоль штриха)
constexpr int kGrainStroke = 5, kHatchAlong = 6, kHatchAcross = 7, kHatchCross = 8, kRibbon = 9;

// Режим зерна для шейдера: режимам по пути штриха нужны путь и нажим в штампах; без них (старый Kotlin, разброс
// цвета) - режимы 0.8.18: волокна и «═» - полосой вдоль штриха (4), «║» и перекрёстная - на холсте (3).
inline int effectiveGrainMode(int mode, int aux) {
    if (mode < kGrainStroke || mode > kRibbon) return mode < 0 ? 0 : mode;
    if (aux) return mode;
    return (mode == kGrainStroke || mode == kHatchAlong || mode == kRibbon) ? 4 : 3;
}

// ---- 0.8.20: связанные штампы ----
// Штриховки, сухой маркер и «Обводка» рисуются не отдельными штампами, а кусками между соседними штампами штриха:
// лента (поперечные сечения в штампах, повёрнутых по касательной) или капсула (отрезок со скруглёнными концами).
// Каждый инстанс получает предыдущий штамп того же штриха: соседние куски делят одно сечение - линии непрерывны,
// без разрывов и наложенных копий на поворотах; у «Обводки» край - объединение капсул, без волн от шага.
constexpr int kLinkNone = 0, kLinkRibbon = 1, kLinkCapsule = 2;
constexpr int kDabFields = 9;   // DabStroker.STRIDE
constexpr int kFieldArc = 6;    // путь от начала штриха (px) - DabStroker.ARC

inline int linkMode(int grainMode, int type, int mode) {
    if (type == kTypeOutline && mode != 2) return kLinkCapsule;
    if (grainMode >= kHatchAlong && grainMode <= kRibbon) return kLinkRibbon;
    return kLinkNone;
}

// b - следующий штамп после a в том же штрихе: путь вырос примерно на расстояние между ними (у зеркальных штрихов
// симметрии и у нового штриха - нет). Слишком большой скачок пути - не продолжение.
inline bool dabContinues(const float* a, const float* b) {
    const float da = b[kFieldArc] - a[kFieldArc];
    if (!std::isfinite(da) || !(da > 1e-3f)) return false;
    const float rr = a[2] > b[2] ? a[2] : b[2];
    if (!std::isfinite(rr) || da > 4.f * rr + 16.f) return false;
    const float dx = b[0] - a[0], dy = b[1] - a[1];
    const float d = std::sqrt(dx * dx + dy * dy);
    return std::isfinite(d) && std::fabs(d - da) <= 0.25f * da + 0.75f;
}

// Концы штрихов, которые ещё могут продолжиться (по одному на штрих: зеркала симметрии - до 8 сразу).
struct DabChain {
    static constexpr int kTails = 8;
    float tail[kTails][kDabFields] = {};
    uint32_t use[kTails] = {};
    int count = 0;
    uint32_t clock = 0;
    void reset() { count = 0; clock = 0; }
};

// Пары для инстансов: на штамп 18 чисел - предыдущий штамп его штриха (9) и сам штамп (9). Первый штамп штриха
// (продолжения нет) получает себя же: шейдер достраивает полшага назад по касательной (лента) или круг (капсула).
inline void chainPairs(DabChain& c, const float* dabs, int n, std::vector<float>& out) {
    out.resize(static_cast<size_t>(n > 0 ? n : 0) * 2 * kDabFields);
    for (int i = 0; i < n; ++i) {
        const float* cur = dabs + static_cast<size_t>(i) * kDabFields;
        int best = -1;
        float bestErr = 0.f;
        for (int t = 0; t < c.count; ++t) {
            if (!dabContinues(c.tail[t], cur)) continue;
            const float dx = cur[0] - c.tail[t][0], dy = cur[1] - c.tail[t][1];
            const float err = std::fabs(std::sqrt(dx * dx + dy * dy) - (cur[kFieldArc] - c.tail[t][kFieldArc]));
            if (best < 0 || err < bestErr) { best = t; bestErr = err; }
        }
        float* o = out.data() + static_cast<size_t>(i) * 2 * kDabFields;
        const float* prev = best >= 0 ? c.tail[best] : cur;
        for (int f = 0; f < kDabFields; ++f) { o[f] = prev[f]; o[kDabFields + f] = cur[f]; }
        int slot = best;
        if (slot < 0) {
            if (c.count < DabChain::kTails) slot = c.count++;
            else { slot = 0; for (int t = 1; t < DabChain::kTails; ++t) if (c.use[t] < c.use[slot]) slot = t; }
        }
        for (int f = 0; f < kDabFields; ++f) c.tail[slot][f] = cur[f];
        c.use[slot] = ++c.clock;
    }
}

// Прямоугольник, который задевают куски (x0, y0, x1, y1; запас на сглаживание и концы ленты): запекание слоя.
inline void pairBounds(const float* pairs, int n, float pad, float box[4]) {
    box[0] = box[1] = 1e30f; box[2] = box[3] = -1e30f;
    for (int i = 0; i < n * 2; ++i) {
        const float* d = pairs + static_cast<size_t>(i) * kDabFields;
        const float r = std::fabs(d[2]) + pad;
        if (!std::isfinite(d[0]) || !std::isfinite(d[1]) || !std::isfinite(r)) continue;
        box[0] = std::fmin(box[0], d[0] - r); box[1] = std::fmin(box[1], d[1] - r);
        box[2] = std::fmax(box[2], d[0] + r); box[3] = std::fmax(box[3], d[1] + r);
    }
}

// Модель «Нажим → зерно» (та же формула в kDabFrag). 0.8.21 - как «вычитание» текстуры в Krita: возвращает покрытие
// пикселя (а не множитель зерна). g - зерно 0..1 после контраста, pressure - нажим, k - сила, shape - форма штампа 0..1,
// shade - «Объём» кисти: у кистей с нажимом на зерно это доля фактуры, которая остаётся при сильном нажиме.
// Покрытие = (форма - глубина впадин (1 - g) * depth) * gain. Слабый нажим - впадины глубокие: рассыпчато и прозрачно.
// Сильный: shade = 0 (уголь) - середина плотная, рассыпается только мягкий край штампа («пылинки»); shade > 0 (пастель) -
// насыщеннее, но фактура остаётся. k = 0, shape = 1 - покрытие равно зерну (как без настройки).
inline float grainPressure(float g, float pressure, float k, float shape, float shade = 0.f) {
    const float pr = clamp01(pressure);
    const float kk = clamp01(k);
    const float sh = clamp01(shade);
    const float depth = 1.f + 0.2f * kk - kk * pr * (0.95f - 0.35f * sh);
    const float gain = 1.f + kk * pr * (0.6f - 0.45f * sh);
    return clamp01((clamp01(shape) - (1.f - clamp01(g)) * depth) * gain);
}

// 0.8.21: сдвиг зерна холста (px) для штриха номер serial у кистей «Нажим → зерно»: повторный проход углём или пастелью
// ложится в другие впадины бумаги и наслаивается, а не повторяет те же дыры. Детерминирован (песочница пересчитывается так же).
inline void grainOffset(uint32_t serial, float out[2]) {
    if (serial == 0) { out[0] = out[1] = 0.f; return; }
    uint32_t h = serial * 2654435761u;
    h ^= h >> 16; h *= 2246822519u; h ^= h >> 13;
    out[0] = static_cast<float>(h & 1023u) * 0.5f;
    out[1] = static_cast<float>((h >> 10) & 1023u) * 0.5f;
}

// 0.8.19: «Объём текстуры» (shade 0..1): зерно становится рельефом, а не дырами - покрытие тянется к 1
// (густая краска закрывает впадины), а впадины темнее цвета кисти. shade = 0 - как раньше (альфа * g, тон 1).
inline float grainAlpha(float g, float shade) { const float s = clamp01(shade); return clamp01(g) * (1.f - s) + s; }
inline float grainTone(float g, float shade) { return 1.f - clamp01(shade) * 0.5f * (1.f - clamp01(g)); }

// ---- 0.8.17: кисть «Обводка» (как в ToonSquid): внутри - цвет кисти, снаружи - кайма темнее того же оттенка ----
// Штамп пишет в буфер мазка «конус» (1 в центре -> 0 у края), буфер копит GL_MAX: максимум конусов - поле расстояния
// до объединения штампов. Запекание переводит поле в два цвета по порогу [outlineRing]. Перекрытие мазка самим собой
// (круг одним штрихом) не даёт внутренних линий и завитков: кайма - только по внешнему контуру объединения.

// Буфер мазка обводки копится только максимумом (накопление «поверх» сломало бы поле расстояния).
inline bool outlineUsesMax(int type, int mode) { return type == kTypeOutline && mode != 2; }

// Цвет каймы: тот же оттенок, темнее на [dark] (0 - как кисть, 1 - чёрный).
inline void outlineRingColor(const float fill[3], float dark, float out[3]) {
    const float k = 1.f - clampf(dark, 0.f, 1.f, 0.5f);
    for (int c = 0; c < 3; ++c) out[c] = fill[c] * k;
}

// 0.8.18: поле обводки - в трёх каналах буфера мазка (все копятся GL_MAX, объединение штампов точное):
//   R - крутой спад у внешнего края: (r + 2 - d) / kOutlineRampPx, G - то же у границы заливки (радиус r*(1-ring)),
//   B и A - прежний «конус» 1 - d/r (ластик и совместимость).
// 0.8.17 брал край из конуса через fwidth: на 8 битах у широкой кисти край шёл лесенкой в 2 px (производные по
// четвёркам пикселей), кайма «пикселила». Крутой спад даёт 64 уровня на пиксель - край сглажен на любом радиусе.
constexpr float kOutlineRampPx = 4.f;


// Значения штампа в пикселе на расстоянии [dist] от центра (радиус [radius], доля каймы [ring]); out - RGBA.
inline void outlineDabField(float dist, float radius, float ring, float out[4]) {
    const float r = radius > 0.5f ? radius : 0.5f;
    const float rg = clampf(ring, 0.05f, 0.9f, 0.32f);
    out[0] = clamp01((r + 2.f - dist) / kOutlineRampPx);
    out[1] = clamp01((r * (1.f - rg) + 2.f - dist) / kOutlineRampPx);
    out[2] = out[3] = clamp01(1.f - dist / r);
}

// Покрытие (сглаживание ±0.5 px вокруг края) по значению крутого спада.
inline float outlineCover(float ramp) { return clamp01(ramp * kOutlineRampPx - 1.5f); }

// Пиксель запекания (модель kOutlineFrag на CPU - превью кистей и тест): [field] - RGBA буфера мазка 0..1.
// Результат - premultiplied RGBA 0..1: внутри цвет кисти, у края кайма темнее того же оттенка.
inline void outlinePixel(const float field[4], const float fill[3], float dark, float out[4]) {
    const float cover = outlineCover(field[0]);
    const float inner = outlineCover(field[1]);
    float rc[3];
    outlineRingColor(fill, dark, rc);
    for (int c = 0; c < 3; ++c) out[c] = (rc[c] + (fill[c] - rc[c]) * inner) * cover;
    out[3] = cover;
}

// Текстура маски из Kotlin: стороны в пределах и байт хватает (w * h, по байту на пиксель).
inline bool validTexture(int w, int h, long long len) {
    return w >= kMinSide && h >= kMinSide && w <= kMaxSide && h <= kMaxSide && len >= static_cast<long long>(w) * h;
}

// Множители смешивания запекания штриха (premultiplied): out = src * S + dst * D, отдельно для цвета и альфы.
enum Factor : int { kZero, kOne, kSrcAlpha, kOneMinusSrcAlpha, kDstAlpha, kOneMinusDstAlpha, kOneMinusSrcColor };
struct BlendFn { Factor srcRgb, dstRgb, srcA, dstA; };

// erase - ластик, alphaLock - замок прозрачности: у них свои правила, режим кисти не применяется.
inline BlendFn bakeBlend(int blend, bool erase, bool alphaLock) {
    if (alphaLock) return erase ? BlendFn{kZero, kOne, kZero, kOne} : BlendFn{kDstAlpha, kOneMinusSrcAlpha, kZero, kOne};
    if (erase) return BlendFn{kZero, kOneMinusSrcAlpha, kZero, kOneMinusSrcAlpha};
    switch (blend) {
        case 1: return BlendFn{kOne, kOne, kOne, kOneMinusSrcAlpha};                      // сложение: цвет светлеет, альфа как «поверх»
        case 2: return BlendFn{kOne, kOneMinusSrcColor, kOne, kOneMinusSrcAlpha};         // экран: s + d - s*d
        case 3: return BlendFn{kOneMinusDstAlpha, kOne, kOneMinusDstAlpha, kOne};         // позади: краска только под прозрачным
        default: return BlendFn{kOne, kOneMinusSrcAlpha, kOne, kOneMinusSrcAlpha};        // обычный «поверх»
    }
}

// Модель смешивания на CPU (тест): src/dst - premultiplied RGBA 0..1, результат обрезается до 1, как в RGBA8.
inline float factorValue(Factor f, const float* s, const float* d, int ch) {
    switch (f) {
        case kZero: return 0.f;
        case kOne: return 1.f;
        case kSrcAlpha: return s[3];
        case kOneMinusSrcAlpha: return 1.f - s[3];
        case kDstAlpha: return d[3];
        case kOneMinusDstAlpha: return 1.f - d[3];
        case kOneMinusSrcColor: return 1.f - s[ch];
    }
    return 0.f;
}
inline void blendModel(const BlendFn& fn, const float* s, const float* d, float* out) {
    for (int c = 0; c < 4; ++c) {
        const Factor sf = c < 3 ? fn.srcRgb : fn.srcA;
        const Factor df = c < 3 ? fn.dstRgb : fn.dstA;
        const float v = s[c] * factorValue(sf, s, d, c) + d[c] * factorValue(df, s, d, c);
        out[c] = v > 1.f ? 1.f : (v < 0.f ? 0.f : v);
    }
}

// Кэш текстур: какую запись вытеснить при переполнении - давно не использованную и не занятую текущим штрихом.
// -1 - вытеснять нечего (кэш не полон или всё занято).
struct CacheEntry { uint64_t key; uint64_t lastUse; };
inline int pickEvict(const std::vector<CacheEntry>& entries, uint64_t busyA, uint64_t busyB, int maxEntries = kCacheMax) {
    if (static_cast<int>(entries.size()) < maxEntries) return -1;
    int best = -1;
    for (int i = 0; i < static_cast<int>(entries.size()); ++i) {
        const auto& e = entries[i];
        if ((busyA && e.key == busyA) || (busyB && e.key == busyB)) continue;
        if (best < 0 || e.lastUse < entries[best].lastUse) best = i;
    }
    return best;
}

}  // namespace brushext
}  // namespace vt
