// 0.4.7: правила выборки слоёв-картинок (анизотропия, шейдерный запасной путь, смещение mip).
#include <cassert>
#include <cmath>
#include <cstdio>

#include "render/SamplingPolicy.h"

using namespace vt::sampling;

int main() {
    // нет расширения или драйвер не даёт анизотропии - выключено
    assert(anisotropyLevel(false, 16.f) == 1.f);
    assert(anisotropyLevel(true, 1.f) == 1.f);
    assert(anisotropyLevel(true, 0.f) == 1.f);
    // предел 8, меньший предел драйвера сохраняется
    assert(anisotropyLevel(true, 16.f) == kMaxAnisotropy);
    assert(anisotropyLevel(true, 4.f) == 4.f);
    // шейдерный путь включается только без аппаратной анизотропии
    assert(shaderTaps(8.f) == 1);
    assert(shaderTaps(1.f) == kShaderTaps);
    // смещение mip: экспорт чётче редактора, оба к более чёткому уровню и не дальше полступени
    assert(layerLodBias(true) == -0.5f);
    assert(layerLodBias(false) < 0.f && layerLodBias(false) > layerLodBias(true));
    // равномерное уменьшение - одна выборка (обычный трилинейный texture())
    assert(tapsFor(3.f, 3.f, 8) == 1);
    assert(tapsFor(1.f, 1.f, 8) == 1);
    // сплющивание 8:1 (как на скриншоте: высота сжата в 8 раз) - 8 выборок, уровень mip по слабой оси (0, а не 3)
    assert(tapsFor(8.f, 1.f, 8) == 8);
    assert(std::fabs(lodFor(8.f, 8, 0.f)) < 1e-6f);
    // без анизотропии тот же случай дал бы уровень 3 - размытие в 8 раз по второй оси
    assert(std::fabs(lodFor(8.f, 1, 0.f) - 3.f) < 1e-5f);
    // сильнее предела - выборки ограничены, уровень поднимается ровно настолько, насколько нужно
    assert(tapsFor(32.f, 1.f, 8) == 8);
    assert(std::fabs(lodFor(32.f, 8, 0.f) - 2.f) < 1e-5f);
    // увеличение - уровень 0 (не отрицательный)
    assert(lodFor(0.5f, 1, -0.25f) == 0.f);
    // вырожденные значения не ломают расчёт
    assert(tapsFor(0.f, 0.f, 8) == 1);
    assert(tapsFor(5.f, 0.f, 8) == 8);
    assert(tapsFor(5.f, 1.f, 1) == 1);
    assert(lodFor(0.f, 8, 0.f) == 0.f);
    std::puts("SamplingPolicyTest OK");
    return 0;
}
