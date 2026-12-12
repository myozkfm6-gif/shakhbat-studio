// 0.5.0: «Разрешение при Play» - уменьшенный буфер сцены только во время Play кадра редактора.
#include "render/PlaybackScalePolicy.h"

#include <cassert>
#include <cmath>
#include <cstdio>
#include <limits>

using namespace vt::playscale;

int main() {
    // мусор из Kotlin не ломает кадр
    assert(sanitize(std::numeric_limits<float>::quiet_NaN()) == 1.f);
    assert(sanitize(std::numeric_limits<float>::infinity()) == 1.f);
    assert(sanitize(-std::numeric_limits<float>::infinity()) == 1.f);
    assert(sanitize(2.f) == 1.f);
    assert(sanitize(0.98f) == 1.f);           // почти 100% - без лишнего буфера
    assert(sanitize(0.75f) == 0.75f);
    assert(sanitize(0.5f) == 0.5f);
    assert(sanitize(0.1f) == kMinScale);      // не меньше четверти стороны
    assert(sanitize(0.f) == kMinScale);

    // полное качество: пауза, экспорт, снимки (формы, миниатюры) и штрих - всегда 100%
    assert(active(true, 0.5f, false, 0u, false));
    assert(!active(false, 0.5f, false, 0u, false));   // пауза
    assert(!active(true, 0.5f, true, 0u, false));     // экспорт
    assert(!active(true, 0.5f, false, 7u, false));    // снимок в свой FBO
    assert(!active(true, 0.5f, false, 0u, true));     // идёт штрих
    assert(!active(true, 1.f, false, 0u, false));     // «Выкл.»
    assert(!active(true, 0.99f, false, 0u, false));
    assert(!active(true, 0.1f, false, 0u, false));    // несанированный мусор не включает проход

    // размер буфера: половина экрана 1080x2400 -> 540x1200 (вчетверо меньше пикселей)
    assert(scaled(1080, 0.5f) == 540);
    assert(scaled(2400, 0.5f) == 1200);
    assert(scaled(1080, 0.75f) == 810);
    assert(scaled(1, 0.25f) == 1);
    assert(scaled(0, 0.5f) == 1);
    assert(scaled(-5, 0.5f) == 1);
    assert(scaled(1000, 1.f) == 1000);
    const long full = 1080L * 2400L, half = static_cast<long>(scaled(1080, 0.5f)) * scaled(2400, 0.5f);
    assert(half * 4 == full);

    // камера: сдвиг в пикселях окна масштабируется вместе с буфером
    assert(std::fabs(scaledOffset(100.f, 0.5f) - 50.f) < 1e-6f);
    assert(needsRealloc(0, 0, 540, 1200));
    assert(!needsRealloc(540, 1200, 540, 1200));
    assert(needsRealloc(540, 1200, 1200, 540));   // поворот экрана во время Play

    std::puts("PlaybackScalePolicyTest OK");
    return 0;
}
