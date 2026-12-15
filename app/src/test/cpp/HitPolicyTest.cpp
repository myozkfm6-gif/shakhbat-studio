// Нативный тест касания текста по пути (0.6.6): по буквам с допуском, а не по всей рамке картинки пути.
#include "render/HitPolicy.h"
#include "render/MaskPolicy.h"
#include <cassert>
#include <cstdio>
#include <vector>

using namespace vt::hitpolicy;

int main() {
    // флаг не пересекается с остальными флагами слоёв и групп
    static_assert((kHitNear & (1 | 2 | vt::maskpolicy::kMaskSrc | vt::maskpolicy::kMasked | vt::maskpolicy::kMaskInvert | 32)) == 0, "flag bit is free");
    assert(vt::maskpolicy::hittable(kHitNear));

    // допуск: 14 px экрана; текстура 2048 на 1024 px экрана - 28 текселей; потолок 48
    assert(radius(1024.f, 2048) == 28);
    assert(radius(100.f, 4096) == kMaxRadius);
    assert(radius(4096.f, 512) == 2);
    assert(radius(0.f, 512) == 1 && radius(100.f, 0) == 1);

    // картинка 200×200: одна «буква» - вертикальная линия шириной 3 текселя в x = 100..102
    const int w = 200, h = 200;
    std::vector<uint8_t> a(static_cast<size_t>(w) * h, 0);
    for (int y = 40; y < 160; ++y) for (int x = 100; x <= 102; ++x) a[static_cast<size_t>(y) * w + x] = 255;
    assert(alphaNear(a.data(), w, h, 101, 100, 0));           // точно в букву
    assert(alphaNear(a.data(), w, h, 112, 100, 12));          // рядом - в допуске
    assert(!alphaNear(a.data(), w, h, 130, 100, 12));         // дальше - мимо (касание уходит слою ниже)
    assert(!alphaNear(a.data(), w, h, 20, 20, kMaxRadius));   // пустой охват пути - мимо
    assert(alphaNear(a.data(), w, h, 60, 100, 48));           // большой радиус с шагом всё равно находит тонкую линию
    assert(alphaNear(a.data(), w, h, 199, 199, 0) == false);  // край без выхода за массив
    assert(!alphaNear(nullptr, w, h, 1, 1, 3));
    std::puts("HitPolicyTest OK");
    return 0;
}
