// 0.8.2: живой показ кисти деформации (render/LivePatchPolicy.h). Модель текстуры повторяет порядок вызовов
// Paint.cpp (livePatchBegin -> livePatch xN -> livePatchEnd -> paintRestore записи мазка) и проверяет: во время мазка
// холст при любом зуме видит свежие пиксели уровня 0, mip-уровни за мазок собираются ровно один раз, диапазон уровней
// всегда возвращается; подменённая текстура и слой с открытым штрихом идут прежним путём.
#include <cassert>
#include <cstdio>

#include "render/LivePatchPolicy.h"

using namespace vt;

namespace {

struct Tex {
    unsigned id = 9;
    int levels = 12;
    int maxLevel = livepatch::kRestMaxLevel;
    int fresh0 = 0;      // записей в уровне 0
    int freshMips = 0;   // записей, дошедших до уменьшенных уровней
    int rebuilds = 0;
    int sampled(int lod) const { const int top = maxLevel < levels - 1 ? maxLevel : levels - 1; return lod < top ? lod : top; }
    int visible(int lod) const { return sampled(lod) == 0 ? fresh0 : freshMips; }
    void rebuild() { if (maxLevel > 0) { freshMips = fresh0; ++rebuilds; } }
};

struct Model {
    Tex tex;
    int liveLayer = -1;
    unsigned liveTex = 0;
    bool paintActive = false;
    int paintLayer = -1;

    bool begin(int layer) {
        if (!livepatch::canBegin(tex.id, paintActive, paintLayer, layer)) return false;
        liveLayer = layer; liveTex = tex.id; tex.maxLevel = livepatch::kLiveMaxLevel;
        return true;
    }
    // livePatch: живая запись или прежний путь (paintRestore: запись + mip-уровни)
    void patch(int layer) {
        ++tex.fresh0;
        if (livepatch::accept(liveLayer, liveTex, layer, tex.id)) { if (livepatch::mipsAfterLivePatch()) tex.rebuild(); }
        else tex.rebuild();
    }
    void end(bool rebuild) {
        const bool restored = livepatch::canRestore(liveTex, tex.id);
        if (restored) tex.maxLevel = livepatch::kRestMaxLevel;
        if (livepatch::mipsAtEnd(restored, rebuild)) tex.rebuild();
        liveLayer = -1; liveTex = 0;
    }
};

void freshAtAnyZoomDuringStroke() {
    Model m;
    assert(m.begin(3));
    for (int i = 1; i <= 50; ++i) {
        m.patch(3);
        for (int lod = 0; lod < 12; ++lod) assert(m.tex.visible(lod) == i);   // при любом зуме - свежие пиксели
    }
    assert(m.tex.rebuilds == 0);   // 50 показов без единой пересборки уровней (0.8.1: 50 пересборок)
    m.end(false);
    assert(m.tex.maxLevel == livepatch::kRestMaxLevel);
    m.patch(3);                    // запись мазка в историю (paintRestore) собирает уровни
    assert(m.tex.rebuilds == 1);
    for (int lod = 0; lod < 12; ++lod) assert(m.tex.visible(lod) == 51);
}

void endWithRebuild() {
    Model m;
    assert(m.begin(1));
    m.patch(1); m.patch(1);
    m.end(true);
    assert(m.tex.rebuilds == 1 && m.tex.maxLevel == livepatch::kRestMaxLevel);
    for (int lod = 0; lod < 12; ++lod) assert(m.tex.visible(lod) == 2);
}

void replacedTextureFallsBack() {
    Model m;
    assert(m.begin(2));
    m.patch(2);
    m.tex.id = 10; m.tex.maxLevel = livepatch::kRestMaxLevel;   // смена рисунка кадра: новая текстура
    m.patch(2);
    assert(m.tex.rebuilds == 1);    // новая текстура - прежний путь с уровнями
    m.end(true);
    assert(m.tex.maxLevel == livepatch::kRestMaxLevel);   // чужой текстуре диапазон не трогаем
    assert(m.tex.rebuilds == 1);
}

void otherLayerAndOpenStroke() {
    Model m;
    m.paintActive = true; m.paintLayer = 4;
    assert(!m.begin(4));            // слой открытого штриха - уровнями управляет StrokeMipPolicy
    assert(m.begin(5));
    assert(!livepatch::accept(m.liveLayer, m.liveTex, 6, m.tex.id));   // запись в другой слой - прежний путь
    assert(livepatch::accept(m.liveLayer, m.liveTex, 5, m.tex.id));
    assert(!livepatch::canBegin(0, false, -1, 1));
    assert(!livepatch::canBegin(7, false, -1, -1));
    assert(!livepatch::accept(-1, 7, -1, 7));
    assert(!livepatch::accept(3, 0, 3, 0));
    assert(!livepatch::canRestore(0, 0));
    assert(!livepatch::mipsAtEnd(false, true));
}

}  // namespace

int main() {
    freshAtAnyZoomDuringStroke();
    endWithRebuild();
    replacedTextureFallsBack();
    otherLayerAndOpenStroke();
    std::printf("LivePatchPolicyTest: OK\n");
    return 0;
}
