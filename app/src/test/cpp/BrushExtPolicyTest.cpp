// Нативный тест 0.3.0: расширенные параметры своих кистей - разбор массива из Kotlin, режимы смешивания штриха,
// проверка текстур и вытеснение кэша текстур кончиков/узоров.
#include "render/BrushExtPolicy.h"
#include <cassert>
#include <cmath>
#include <cstdio>
#include <limits>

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
        assert(x.type == 2 && x.blend == 0);     // за пределами - к краю диапазона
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
    std::puts("BrushExtPolicyTest OK");
    return 0;
}
