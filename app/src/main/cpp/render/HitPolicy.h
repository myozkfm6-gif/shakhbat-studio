#pragma once
#include <algorithm>
#include <cmath>
#include <cstddef>
#include <cstdint>

// 0.6.6: касание текста по пути. Картинка такого текста - вся фигура пути (часто во весь холст), и прежнее правило
// «текст ловится по всей рамке» (kHitBbox) забирало касания у слоёв под ним. Теперь текст по пути ловится по буквам:
// непрозрачный пиксель в радиусе допуска (тонкие буквы попадаются пальцем), остальной охват пропускает касание ниже.
namespace vt::hitpolicy {
constexpr int kHitNear = 64;          // флаг слоя: проверка альфы с допуском (текст по пути)
constexpr float kNearScreenPx = 14.f; // допуск в пикселях экрана
constexpr int kMaxRadius = 48;        // допуск в текселях - не больше (огромный текст на маленьком экране)
constexpr int kMaxSamples = 13;       // выборок по стороне квадрата допуска: не больше 169 чтений на касание

// Допуск в текселях: [screenLen] - длина стороны текстуры (texW текселей) на экране, пикселей.
inline int radius(float screenLen, int texW) {
    if (!(screenLen > 1e-3f) || texW <= 0) return 1;
    const float r = kNearScreenPx * static_cast<float>(texW) / screenLen;
    return std::max(1, std::min(kMaxRadius, static_cast<int>(std::ceil(r))));
}

// Есть ли непрозрачный (> thr) тексель в квадрате [cx ± r, cy ± r]; шаг выборки растёт с радиусом.
inline bool alphaNear(const uint8_t* a, int w, int h, int cx, int cy, int r, uint8_t thr = 20) {
    if (!a || w <= 0 || h <= 0) return false;
    r = std::max(0, r);
    const int step = std::max(1, (2 * r + kMaxSamples - 1) / kMaxSamples);
    for (int oy = -r; oy <= r; oy += step) {
        const int y = std::min(h - 1, std::max(0, cy + oy));
        for (int ox = -r; ox <= r; ox += step) {
            const int x = std::min(w - 1, std::max(0, cx + ox));
            if (a[static_cast<size_t>(y) * w + x] > thr) return true;
        }
    }
    // центр - всегда (шаг мог его перешагнуть)
    const int x = std::min(w - 1, std::max(0, cx)), y = std::min(h - 1, std::max(0, cy));
    return a[static_cast<size_t>(y) * w + x] > thr;
}
}  // namespace vt::hitpolicy
