// Спринт 65: пакеты Kotlin -> C++ и прямоугольники пикселей (см. render/PackPolicy.h).
#include "render/PackPolicy.h"
#include <cassert>
#include <climits>
#include <cmath>
#include <cstdio>
#include <limits>

using namespace vt::pack;

int main() {
    // Warp: 32 числа на слой. Обрезанный массив - применяются целые записи, а не «ничего» (раньше - прежние Warp)
    static_assert(fixedPrefix(3, 96, 32) == 3, "all fit");
    static_assert(fixedPrefix(3, 95, 32) == 2, "last record cut");
    static_assert(fixedPrefix(3, 0, 32) == 0, "empty data clears the section");
    static_assert(fixedPrefix(-1, 96, 32) == 0, "negative count");
    static_assert(fixedPrefix(2, 1000, 9) == 2, "extra data ignored");
    static_assert(fixedPrefix(5, 40, 0) == 0, "bad stride");

    // Эффекты: отрицательный счётчик не уменьшает требуемую длину (раньше [-5, 5] при 0 данных читал 50 float).
    // Правило префикса - при любом шаге записи (до 0.7.3 был 10)
    const int evil[] = {-5, 5};
    assert(effectPrefix(evil, 2, 0, 10) == 1);       // второй слой не помещается
    assert(effectPrefix(evil, 2, 50, 10) == 2);
    const int ok[] = {2, 0, 1};
    assert(effectPrefix(ok, 3, 30, 10) == 3);
    assert(effectPrefix(ok, 3, 29, 10) == 2);        // первые два слоя (2 + 0 эффектов) целы
    assert(effectPrefix(ok, 3, 19, 10) == 0);
    assert(effectPrefix(nullptr, 3, 100, 10) == 0);
    const int huge[] = {INT_MAX, 1};
    assert(effectPrefix(huge, 2, 100, 10) == 0);     // без переполнения int
    // 0.7.3: запись - 18 чисел [тип, p0..p7, время, x0..x7] (как EffectMath.RECORD), шаг по умолчанию - kFxStride
    static_assert(kFxStride == 18, "effect record = type + 8 params + time + 8 extras");
    assert(effectPrefix(ok, 3, 3 * kFxStride) == 3);
    assert(effectPrefix(ok, 3, 3 * kFxStride - 1) == 2);
    assert(effectPrefix(ok, 3, 30) == 0);             // старый шаг 10 не принимается за целые записи
    assert(effectPrefix(evil, 2, 5 * kFxStride) == 2);

    // Конечные числа
    const float good[] = {1.f, 0.f, -2.5f};
    const float nan[] = {1.f, std::numeric_limits<float>::quiet_NaN(), 0.f};
    const float inf[] = {std::numeric_limits<float>::infinity()};
    assert(allFinite(good, 3));
    assert(!allFinite(nan, 3));
    assert(!allFinite(inf, 1));
    assert(allFinite(good, 0));
    assert(!allFinite(nullptr, 1));

    // Прямоугольник Undo/Redo
    static_assert(rectInside(0, 0, 64, 64, 64, 64), "whole texture");
    static_assert(!rectInside(1, 0, 64, 64, 64, 64), "one column outside");
    static_assert(!rectInside(-1, 0, 4, 4, 64, 64), "negative x");
    static_assert(!rectInside(0, 0, 0, 4, 64, 64), "empty");
    static_assert(!rectInside(INT_MAX - 2, 0, 10, 1, 64, 64), "int overflow of x + w rejected");
    static_assert(!rectInside(0, 0, 4, 4, 0, 0), "texture without size");

    // Размер данных пикселей
    static_assert(rgbaBytes(2, 3) == 24, "small");
    static_assert(rgbaBytes(4096, 4096) == 4096LL * 4096 * 4, "max");
    static_assert(rgbaBytes(4097, 4096) == -1, "over max");
    static_assert(rgbaBytes(50000, 50000) == -1, "w*h*4 would overflow int");
    static_assert(rgbaBytes(0, 10) == -1, "empty");
    static_assert(rgbaBytes(-4, -4) == -1, "negative");

    std::printf("PackPolicyTest OK\n");
    return 0;
}
