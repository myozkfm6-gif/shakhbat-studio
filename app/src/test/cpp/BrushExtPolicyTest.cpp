// Нативный тест 0.3.0: расширенные параметры своих кистей - разбор массива из Kotlin, режимы смешивания штриха,
// проверка текстур и вытеснение кэша текстур кончиков/узоров.
#include "render/BrushExtPolicy.h"
#include <cassert>
#include <cmath>
#include <cstdio>
#include <limits>
#include <vector>

using namespace vt::brushext;

static bool near(float a, float b) { return std::fabs(a - b) < 1e-5f; }

int main() {
    // 1. Нет массива / короткий массив - кисть как в 0.2 (кончика и узора нет, обычное смешивание).
    {
        const Ext d = unpack(nullptr, 0);
        assert(d.tipStrength == 0.f && d.patMode == 0 && d.blend == 0 && d.type == 0 && d.hsv == 0);
        float shortArr[3] = {1.f, 1.f, 2.f};
        const Ext s = unpack(shortArr, 3);
        assert(s.type == 0 && s.tipStrength == 0.f);
    }
    // 2. Значения переносятся по полям; NaN, бесконечность и выход за пределы - в допустимое.
    {
        float v[kCount] = {};
        v[kTipStrength] = 0.7f; v[kShapeSmoothing] = 0.2f; v[kType] = 2.f; v[kBlend] = 3.f; v[kPatMode] = 1.f;
        v[kPatStrength] = 0.5f; v[kPatLower] = 0.25f; v[kPatScale] = 2.f; v[kPatAngle] = 1.f; v[kPatOffX] = 10.f; v[kPatOffY] = -10.f;
        v[kPatSmoothing] = 0.f; v[kHsv] = 1.f;
        const Ext e = unpack(v, kCount);
        assert(near(e.tipStrength, 0.7f) && near(e.shapeSmoothing, 0.2f) && e.type == 2 && e.blend == 3 && e.patMode == 1);
        assert(near(e.patStrength, 0.5f) && near(e.patLower, 0.25f) && near(e.patScale, 2.f) && near(e.patAngle, 1.f));
        assert(near(e.patOffX, 10.f) && near(e.patOffY, -10.f) && e.patSmoothing == 0.f && e.hsv == 1);

        const float nan = std::numeric_limits<float>::quiet_NaN(), inf = std::numeric_limits<float>::infinity();
        float b[kCount] = {nan, inf, 99.f, -5.f, nan, 7.f, -1.f, 0.f, inf, 1e9f, -1e9f, nan, 3.f};
        const Ext x = unpack(b, kCount);
        assert(x.tipStrength == 0.f);            // NaN -> нет кончика
        assert(x.shapeSmoothing == 1.f);         // бесконечность -> по умолчанию
        assert(x.type == 3 && x.blend == 0);     // за пределами - к краю диапазона (0.8.17: 3 - обводка)
        assert(x.patMode == 0);                  // NaN -> узора нет
        assert(x.patStrength == 1.f && x.patLower == 0.f && near(x.patScale, 0.1f) && x.patAngle == 0.f);
        assert(x.patOffX == 4096.f && x.patOffY == -4096.f && x.patSmoothing == 1.f && x.hsv == 1);
    }
    // 3. Текстуры: только 4..256 по сторонам и достаточно байт.
    {
        assert(validTexture(256, 256, 65536));
        assert(validTexture(4, 4, 16));
        assert(!validTexture(257, 4, 1 << 20));
        assert(!validTexture(3, 64, 1 << 20));
        assert(!validTexture(64, 64, 64 * 64 - 1));
        assert(!validTexture(0, 0, 0));
        assert(!validTexture(-4, 8, 100));
    }
    // 4. Смешивание: модель на CPU по тем же множителям, что уходят в glBlendFuncSeparate.
    {
        const float src[4] = {0.5f, 0.f, 0.f, 0.5f};          // красный 100 %, альфа 0.5 (premultiplied)
        const float dst[4] = {0.f, 0.f, 0.6f, 0.6f};          // синий, альфа 0.6
        const float empty[4] = {0.f, 0.f, 0.f, 0.f};
        float o[4];
        blendModel(bakeBlend(0, false, false), src, dst, o);   // поверх: s + d (1 - sa)
        assert(near(o[0], 0.5f) && near(o[2], 0.3f) && near(o[3], 0.8f));
        blendModel(bakeBlend(1, false, false), src, dst, o);   // сложение: цвет s + d, альфа как поверх
        assert(near(o[0], 0.5f) && near(o[2], 0.6f) && near(o[3], 0.8f));
        blendModel(bakeBlend(2, false, false), src, dst, o);   // экран: s + d - s d
        assert(near(o[0], 0.5f) && near(o[2], 0.6f) && near(o[3], 0.8f));
        const float grey[4] = {0.5f, 0.5f, 0.5f, 1.f};
        blendModel(bakeBlend(2, false, false), grey, grey, o);
        assert(near(o[0], 0.75f) && near(o[3], 1.f));          // экран светлее обоих, но не выше 1
        blendModel(bakeBlend(3, false, false), src, dst, o);   // позади: d + s (1 - da)
        assert(near(o[0], 0.2f) && near(o[2], 0.6f) && near(o[3], 0.8f));
        const float opaque[4] = {0.f, 0.f, 1.f, 1.f};
        blendModel(bakeBlend(3, false, false), src, opaque, o); // позади непрозрачного - ничего не меняется
        assert(near(o[0], 0.f) && near(o[2], 1.f) && near(o[3], 1.f));
        blendModel(bakeBlend(3, false, false), src, empty, o);  // на пустом - как обычная кисть
        assert(near(o[0], 0.5f) && near(o[3], 0.5f));
        // ластик и замок прозрачности не зависят от режима кисти
        for (int m = 0; m < 4; ++m) {
            blendModel(bakeBlend(m, true, false), src, dst, o);
            assert(near(o[2], 0.3f) && near(o[3], 0.3f));        // dst * (1 - маска)
            blendModel(bakeBlend(m, false, true), src, dst, o);
            assert(near(o[3], 0.6f));                            // альфа слоя не меняется
            assert(near(o[0], 0.3f));                            // цвет кисти * альфа слоя
            blendModel(bakeBlend(m, true, true), src, dst, o);
            assert(near(o[2], 0.6f) && near(o[3], 0.6f));        // ластик под замком ничего не стирает
        }
        // неизвестный режим - обычный
        blendModel(bakeBlend(42, false, false), src, dst, o);
        assert(near(o[2], 0.3f));
    }
    // 5. Кэш: вытесняется самая старая запись, но не текстуры текущего штриха; кэш не полон - ничего.
    {
        std::vector<CacheEntry> e;
        for (uint64_t i = 1; i <= 4; ++i) e.push_back({i * 100, i});
        assert(pickEvict(e, 0, 0, 5) == -1);
        assert(pickEvict(e, 0, 0, 4) == 0);
        assert(pickEvict(e, 100, 0, 4) == 1);
        assert(pickEvict(e, 100, 200, 4) == 2);
        std::vector<CacheEntry> busy = {{7, 1}, {8, 2}};
        assert(pickEvict(busy, 7, 8, 2) == -1);
    }
    // 6. 0.8.17: «Обводка». Поле - максимум «конусов» штампов (GL_MAX); круг одним штрихом с перекрытием начала и конца:
    //    внутри мазка (ближе r*(1-ring) к осевой) - только цвет кисти, кайма - лишь у внешнего контура объединения,
    //    без внутренних линий и завитков на перекрытии; кайма темнее того же оттенка.
    {
        assert(outlineUsesMax(kTypeOutline, 0) && outlineUsesMax(kTypeOutline, 1) && !outlineUsesMax(kTypeOutline, 2));
        assert(!outlineUsesMax(0, 0) && !outlineUsesMax(1, 1));
        float v[kCount] = {};
        v[kType] = 3.f; v[kOutlineRing] = 0.3f; v[kOutlineDark] = 0.5f;
        const Ext e = unpack(v, kCount);
        assert(e.type == kTypeOutline && near(e.outlineRing, 0.3f) && near(e.outlineDark, 0.5f));
        float bad[kCount] = {};
        bad[kOutlineRing] = 5.f; bad[kOutlineDark] = -1.f;
        const Ext b2 = unpack(bad, kCount);
        assert(near(b2.outlineRing, 0.9f) && near(b2.outlineDark, 0.f));
        const float fill[3] = {0.2f, 0.6f, 1.0f};
        float ring[3];
        outlineRingColor(fill, 0.5f, ring);
        assert(near(ring[0], 0.1f) && near(ring[1], 0.3f) && near(ring[2], 0.5f));   // тот же оттенок, темнее
        const int N = 140; const float cx = 70.f, cy = 70.f, R = 40.f, r = 16.f;
        static float field[N][N][4];
        for (auto& row : field) for (auto& f : row) for (float& c : f) c = 0.f;
        // штрих по кругу 0..400 градусов: 40 градусов перекрытия начала и конца; каналы копятся GL_MAX
        for (float deg = 0.f; deg <= 400.f; deg += 1.f) {
            const float a = deg * 3.14159265f / 180.f;
            const float dx = cx + R * std::cos(a), dy = cy + R * std::sin(a);
            for (int y = 0; y < N; ++y) for (int x = 0; x < N; ++x) {
                float dab[4];
                outlineDabField(std::hypot(x - dx, y - dy), r, e.outlineRing, dab);
                for (int c = 0; c < 4; ++c) field[y][x][c] = std::max(field[y][x][c], dab[c]);
            }
        }
        // 0.8.18: буфер мазка 8-битный - квантуем, как GPU
        for (auto& row : field) for (auto& f : row) for (float& c : f) c = std::round(c * 255.f) / 255.f;
        int ringPx = 0, innerPx = 0, edgePx = 0;
        for (int y = 0; y < N; ++y) for (int x = 0; x < N; ++x) {
            const float dc = std::fabs(std::hypot(x - cx, y - cy) - R);   // расстояние до осевой круга
            float px[4];
            outlinePixel(field[y][x], fill, e.outlineDark, px);
            if (dc < r * (1.f - e.outlineRing) - 1.5f) {
                // внутри мазка - чистый цвет кисти, в том числе на перекрытии начала и конца
                assert(near(px[3], 1.f) && near(px[0], fill[0]) && near(px[1], fill[1]) && near(px[2], fill[2]));
                ++innerPx;
            } else if (dc > r * (1.f - e.outlineRing) + 1.5f && dc < r - 1.5f) {
                // полоса у внешнего края - кайма
                assert(px[3] > 0.99f && near(px[0], ring[0]) && near(px[2], ring[2]));
                ++ringPx;
            } else if (dc > r + 1.f) {
                assert(px[3] == 0.f);   // снаружи пусто
            } else if (dc > r - 0.5f && dc < r + 0.5f) {
                assert(px[3] > 0.f);    // на самом краю - есть покрытие
            }
            // сглаживание: покрытие края плавно следует расстоянию (не лесенка из 0/1 и не шире ~1.5 px)
            if (dc > r - 1.f && dc < r + 1.f) {
                const float want = std::min(1.f, std::max(0.f, r + 0.5f - dc));
                assert(std::fabs(px[3] - want) < 0.2f);
                if (px[3] > 0.05f && px[3] < 0.95f) ++edgePx;
            }
        }
        assert(innerPx > 500 && ringPx > 300);
        assert(edgePx > 200);   // полупрозрачные пиксели по всему контуру - край сглажен
        // точка на перекрытии и точка вне его - один и тот же цвет (перекрытие не темнее и без линий)
        float a0[4], a1[4];
        outlinePixel(field[70][110], fill, e.outlineDark, a0);        // угол 0 (перекрытие)
        outlinePixel(field[110][70], fill, e.outlineDark, a1);        // угол 90 (без перекрытия)
        for (int c = 0; c < 4; ++c) assert(near(a0[c], a1[c]));
        // восьмёрка: самопересечение в центре не даёт ни каймы, ни швов внутри заливки
        static float f8[N][N][4];
        for (auto& row : f8) for (auto& f : row) for (float& c : f) c = 0.f;
        for (float t = 0.f; t <= 6.2832f; t += 0.01f) {
            const float dx = cx + 45.f * std::sin(t), dy = cy + 25.f * std::sin(2.f * t);
            for (int y = 40; y < 100; ++y) for (int x = 20; x < 120; ++x) {
                float dab[4];
                outlineDabField(std::hypot(x - dx, y - dy), 10.f, e.outlineRing, dab);
                for (int c = 0; c < 4; ++c) f8[y][x][c] = std::max(f8[y][x][c], dab[c]);
            }
        }
        for (int y = 64; y <= 76; ++y) for (int x = 64; x <= 76; ++x) {
            float px[4];
            outlinePixel(f8[y][x], fill, e.outlineDark, px);
            assert(near(px[3], 1.f) && near(px[0], fill[0]) && near(px[2], fill[2]));
        }
        float g[kCount] = {};
        g[kGrainSlab] = 0.4f;
        assert(near(unpack(g, kCount).grainSlab, 0.4f));
        g[kGrainSlab] = 9.f;
        assert(near(unpack(g, kCount).grainSlab, 2.f));
    }
    {
        // 0.8.19: путь штриха и нажим в штампах, нажим -> зерно, объём текстуры, процедурные штриховки
        static_assert(kCount >= 20, "brushext: 20 полей (0.8.19), 21 - 0.8.20");
        float v[kCount] = {};
        v[kAux] = 1.f; v[kPressureGrain] = 0.7f; v[kGrainShade] = 0.5f; v[kHatchSpacing] = 0.2f;
        Ext e = unpack(v, kCount);
        assert(e.aux == 1 && near(e.pressureGrain, 0.7f) && near(e.grainShade, 0.5f) && near(e.hatchSpacing, 0.2f));
        // разброс цвета занимает поля 6-8 штампа - путь и нажим там не передаются
        v[kHsv] = 1.f;
        assert(unpack(v, kCount).aux == 0);
        // мусор из Kotlin не ломает шейдер
        float bad[kCount] = {};
        bad[kPressureGrain] = std::nanf(""); bad[kGrainShade] = 9.f; bad[kHatchSpacing] = -3.f; bad[kAux] = 7.f;
        const Ext b = unpack(bad, kCount);
        assert(near(b.pressureGrain, 0.f) && near(b.grainShade, 1.f) && near(b.hatchSpacing, 0.f) && b.aux == 1);
        // старый массив (16 полей 0.8.18) - новые поля выключены
        float old16[16] = {};
        const Ext o = unpack(old16, 16);
        assert(o.aux == 0 && near(o.pressureGrain, 0.f) && near(o.grainShade, 0.f));
        // режимы по пути штриха без пути в штампах - прежние режимы 0.8.18
        assert(effectiveGrainMode(kGrainStroke, 0) == 4 && effectiveGrainMode(kHatchAlong, 0) == 4);
        assert(effectiveGrainMode(kHatchAcross, 0) == 3 && effectiveGrainMode(kHatchCross, 0) == 3);
        for (int m = 5; m <= 8; ++m) assert(effectiveGrainMode(m, 1) == m);
        for (int m = 0; m <= 4; ++m) assert(effectiveGrainMode(m, 1) == m && effectiveGrainMode(m, 0) == m);
        // нажим -> зерно: слабый нажим - меньше краски на тех же «вершинах» зерна, сильный - насыщеннее; k = 0 - без изменений
        for (float g = 0.f; g <= 1.f; g += 0.1f) assert(near(grainPressure(g, 0.3f, 0.f, 1.f), g));
        float light = 0.f, firm = 0.f;
        for (float g = 0.f; g <= 1.f; g += 0.05f) { light += grainPressure(g, 0.15f, 1.f, 1.f); firm += grainPressure(g, 1.f, 1.f, 1.f); }
        assert(light < firm * 0.75f);
        assert(near(grainPressure(0.15f, 0.f, 1.f, 1.f), 0.f));      // слабый нажим - впадины без краски (рассыпчато)
        assert(grainPressure(0.6f, 1.f, 1.f, 1.f) > 0.75f);           // сильный - плотно
        assert(grainPressure(0.6f, 0.5f, 1.f, 0.2f) < grainPressure(0.6f, 0.5f, 1.f, 1.f));   // у края штампа реже
        // объём: покрытие тянется к 1, впадины темнее; 0 - как раньше
        assert(near(grainAlpha(0.3f, 0.f), 0.3f) && near(grainTone(0.3f, 0.f), 1.f));
        assert(near(grainAlpha(0.f, 1.f), 1.f) && near(grainTone(0.f, 1.f), 0.5f) && near(grainTone(1.f, 1.f), 1.f));
        assert(grainAlpha(0.2f, 0.75f) > 0.75f);
    }
    {
        // 0.8.20: радиус кисти, сухой маркер-лента, связанные штампы (лента штриховок, капсулы «Обводки»)
        static_assert(kCount == 21, "brushext: 21 поле (0.8.20)");
        float v[kCount] = {};
        v[kAux] = 1.f; v[kBrushRadius] = 35.f;
        assert(near(unpack(v, kCount).brushRadius, 35.f));
        v[kBrushRadius] = std::nanf("");
        assert(near(unpack(v, kCount).brushRadius, 0.f));
        v[kBrushRadius] = 1e9f;
        assert(unpack(v, kCount).brushRadius <= 750.f);
        float old20[20] = {};
        assert(near(unpack(old20, 20).brushRadius, 0.f));
        // лента сухого маркера без пути в штампах - волокна по движению (режим 4)
        assert(effectiveGrainMode(kRibbon, 1) == kRibbon && effectiveGrainMode(kRibbon, 0) == 4);
        // какие кисти связываются: штриховки и маркер - лентой, «Обводка» (не ластик) - капсулами, остальные - штампы
        for (int m = kHatchAlong; m <= kRibbon; ++m) assert(linkMode(m, 0, 0) == kLinkRibbon);
        for (int m = 0; m < kHatchAlong; ++m) assert(linkMode(m, 0, 0) == kLinkNone);
        assert(linkMode(0, kTypeOutline, 0) == kLinkCapsule && linkMode(0, kTypeOutline, 2) == kLinkNone);
        // цепочка: штрих по прямой - каждый штамп получает предыдущий, первый - себя
        auto dab = [](float x, float y, float r, float arc) {
            std::vector<float> d(kDabFields, 0.f);
            d[0] = x; d[1] = y; d[2] = r; d[3] = 1.f; d[kFieldArc] = arc; d[kFieldArc + 1] = 1.f;
            return d;
        };
        std::vector<float> dabs;
        for (int i = 0; i < 6; ++i) { auto d = dab(10.f + 4.f * i, 50.f, 20.f, 4.f * i); dabs.insert(dabs.end(), d.begin(), d.end()); }
        DabChain ch;
        std::vector<float> pairs;
        chainPairs(ch, dabs.data(), 3, pairs);   // штрих приходит пачками - цепочка продолжается между пачками
        assert(pairs.size() == 3u * 2 * kDabFields);
        assert(near(pairs[0], 10.f) && near(pairs[kDabFields], 10.f));   // первый - сам с собой
        assert(near(pairs[2 * kDabFields], 10.f) && near(pairs[3 * kDabFields], 14.f));
        chainPairs(ch, dabs.data() + 3 * kDabFields, 3, pairs);
        assert(near(pairs[0], 18.f) && near(pairs[kDabFields], 22.f));   // продолжение из прошлой пачки
        // новый штрих (путь с нуля) и зеркало симметрии не соединяются с чужим концом
        auto fresh = dab(300.f, 300.f, 20.f, 0.f);
        chainPairs(ch, fresh.data(), 1, pairs);
        assert(near(pairs[0], 300.f) && near(pairs[kDabFields], 300.f));
        std::vector<float> two;
        for (int i = 0; i < 3; ++i) {
            auto a = dab(100.f + 4.f * i, 100.f, 10.f, 4.f * i); auto b = dab(500.f - 4.f * i, 100.f, 10.f, 4.f * i);
            two.insert(two.end(), a.begin(), a.end()); two.insert(two.end(), b.begin(), b.end());
        }
        DabChain sym;
        chainPairs(sym, two.data(), 6, pairs);
        for (int i = 2; i < 6; ++i) assert(std::fabs(pairs[i * 2 * kDabFields] - pairs[i * 2 * kDabFields + kDabFields]) <= 4.01f);
        // скачок пути (NaN, назад, слишком далеко) - не продолжение
        auto a = dab(0.f, 0.f, 10.f, 10.f), b = dab(4.f, 0.f, 10.f, 14.f);
        assert(dabContinues(a.data(), b.data()) && !dabContinues(b.data(), a.data()));
        b[kFieldArc] = std::nanf(""); assert(!dabContinues(a.data(), b.data()));
        b[kFieldArc] = 500.f; b[0] = 490.f; assert(!dabContinues(a.data(), b.data()));
        // рамка кусков для запекания охватывает оба штампа пары с запасом
        float box[4];
        pairBounds(pairs.data(), 6, 2.f, box);
        assert(box[0] <= 100.f - 12.f && box[2] >= 500.f + 12.f);
    }
    {
        // 0.8.21: «Нажим → зерно» как вычитание текстуры в Krita; «Объём» - фактура при сильном нажиме; сдвиг зерна на штрих
        // уголь (объём 0): сильный нажим - середина плотная даже во впадинах, мягкий край штампа рассыпается («пылинки»)
        assert(grainPressure(0.f, 1.f, 1.f, 1.f, 0.f) > 0.99f && grainPressure(0.4f, 1.f, 1.f, 1.f, 0.f) > 0.99f);
        assert(grainPressure(0.f, 1.f, 1.f, 0.3f, 0.f) < 0.15f && grainPressure(1.f, 1.f, 1.f, 0.3f, 0.f) > 0.4f);
        // слабый нажим - рассыпчато: впадины пустые, середина зерна вдвое реже, чем при сильном (прозрачность штриха
        // от нажима даёт «Нажим → непрозрачность»)
        assert(near(grainPressure(0.f, 0.2f, 1.f, 1.f, 0.f), 0.f));
        assert(grainPressure(0.5f, 0.2f, 1.f, 1.f, 0.f) < 0.6f * grainPressure(0.5f, 1.f, 1.f, 1.f, 0.f));
        // плавно: покрытие не убывает с нажимом
        for (float g = 0.f; g <= 1.f; g += 0.1f) {
            float prev = -1.f;
            for (float p = 0.f; p <= 1.f; p += 0.05f) { const float v = grainPressure(g, p, 1.f, 1.f, 0.f); assert(v >= prev - 1e-6f); prev = v; }
        }
        // пастель (объём 0.7): при сильном нажиме фактура остаётся (впадина заметно светлее вершины), но насыщеннее, чем при слабом
        const float pitFirm = grainPressure(0.f, 1.f, 1.f, 1.f, 0.7f), topFirm = grainPressure(1.f, 1.f, 1.f, 1.f, 0.7f);
        assert(topFirm > 0.99f && pitFirm < 0.8f && pitFirm > 0.4f);
        float sumLight = 0.f, sumFirm = 0.f;
        for (float g = 0.f; g <= 1.f; g += 0.05f) { sumLight += grainPressure(g, 0.2f, 1.f, 1.f, 0.7f); sumFirm += grainPressure(g, 1.f, 1.f, 1.f, 0.7f); }
        assert(sumLight < sumFirm * 0.7f);
        // сдвиг зерна: 0 - без сдвига, у разных штрихов разный, детерминирован, в пределах 512 px
        float o0[2], o1[2], o2[2], o1b[2];
        grainOffset(0, o0); grainOffset(1, o1); grainOffset(2, o2); grainOffset(1, o1b);
        assert(o0[0] == 0.f && o0[1] == 0.f);
        assert(o1[0] == o1b[0] && o1[1] == o1b[1]);
        assert(std::fabs(o1[0] - o2[0]) + std::fabs(o1[1] - o2[1]) > 1.f);
        for (uint32_t s = 1; s < 200; ++s) { float o[2]; grainOffset(s, o); assert(o[0] >= 0.f && o[0] < 512.f && o[1] >= 0.f && o[1] < 512.f); }
    }
    std::puts("BrushExtPolicyTest OK");
    return 0;
}
