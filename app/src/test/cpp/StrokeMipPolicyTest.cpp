// 0.6.1: безопасный путь mip-уровней во время штриха (render/StrokeMipPolicy.h) для Mali / Immortalis / неизвестного
// GPU (Redmi Note 13 Pro+ 5G 23090RA98G, Mali-G610: штрих «пунктиром» и пропадающие куски при зуме). Модель текстуры
// повторяет порядок вызовов Paint.cpp (paintBegin -> paintDabs/paintBake -> paintRestore -> paintEnd/отмена/сброс) и
// проверяет: во время штриха холст при любом зуме берёт пиксели только из уровня 0, mip-уровни собираются ровно один
// раз в конце, диапазон уровней всегда возвращается; на остальных GPU - прежний порядок (mip после каждого пакета).
#include <cassert>
#include <cstdio>

#include "render/StrokeMipPolicy.h"
#include "render/UploadVerifyPolicy.h"

using namespace vt;

namespace {

// Модель текстуры слоя: какой уровень видит холст и сколько раз строились mip-уровни.
struct Tex {
    unsigned id = 7;
    int levels = 12;
    int maxLevel = strokemip::kGlDefaultMaxLevel;
    int fresh0 = 0;        // пакетов штампов в уровне 0
    int freshMips = 0;     // пакетов, дошедших до уменьшенных уровней
    int rebuilds = 0;
    bool attached = true;  // прикреплена к FBO рисования
    // уровень, который холст берёт при зуме [lod] (textureLod / минимизация ограничены MAX_LEVEL)
    int sampled(int lod) const { const int top = maxLevel < levels - 1 ? maxLevel : levels - 1; return lod < top ? lod : top; }
    // пиксели штриха, видимые при зуме [lod]
    int visible(int lod) const { return sampled(lod) == 0 ? fresh0 : freshMips; }
};

// Повтор логики Paint.cpp на модели.
struct Painter {
    uploadverify::State gpu;
    Tex tex;
    bool lod0 = false;
    unsigned lodTex = 0;
    bool active = false;

    void begin() {
        active = true;
        lod0 = strokemip::lod0DuringStroke(uploadverify::mipsByBlit(gpu)) && tex.id != 0;
        lodTex = lod0 ? tex.id : 0;
        if (lod0) tex.maxLevel = strokemip::maxLevelDuringStroke(true);
        tex.attached = true;
    }
    void rebuild() { ++tex.rebuilds; tex.freshMips = tex.fresh0; }
    void bake() {
        ++tex.fresh0;
        if (!strokemip::mipsAfterBatch(lod0)) return;
        rebuild();
    }
    void patch(bool sameLayer) { ++tex.fresh0; if (strokemip::mipsAfterPatch(lod0, active && sameLayer)) rebuild(); }
    void lodEnd(unsigned current) {
        if (!strokemip::mipsAtEnd(lod0)) { lod0 = false; lodTex = 0; return; }
        const unsigned t = lodTex;
        lod0 = false; lodTex = 0;
        if (!strokemip::canRestore(t, current)) return;
        tex.attached = false;
        tex.maxLevel = strokemip::maxLevelAtRest();
        rebuild();
    }
    void end() { active = false; lodEnd(tex.id); }
    void cancel() { active = false; tex.fresh0 = tex.freshMips; if (strokemip::mipsAtEnd(lod0)) lodEnd(tex.id); else rebuild(); }
};

}  // namespace

int main() {
    // ---- GPU: Mali, Immortalis и GPU без GL_RENDERER - безопасный путь; Adreno / PowerVR - прежний
    assert(uploadverify::mipsByBlit(uploadverify::initial("Mali-G610 MC4")));
    assert(uploadverify::mipsByBlit(uploadverify::initial("Immortalis-G720")));
    assert(uploadverify::mipsByBlit(uploadverify::initial("ANGLE (ARM, Mali-G610 MC4, OpenGL ES 3.2)")));
    assert(uploadverify::mipsByBlit(uploadverify::initial(nullptr)));
    assert(uploadverify::mipsByBlit(uploadverify::initial("")));
    assert(!uploadverify::initial(nullptr).reuseOff);   // неизвестный GPU: перезапись рисунков кадра не выключается
    assert(!uploadverify::mipsByBlit(uploadverify::initial("Adreno (TM) 740")));
    assert(!uploadverify::mipsByBlit(uploadverify::initial("PowerVR B-Series BXM-8-256")));
    assert(!uploadverify::mipsByBlit(uploadverify::initial("Xclipse 940")));

    // ---- чистые решения
    assert(strokemip::lod0DuringStroke(true) && !strokemip::lod0DuringStroke(false));
    assert(strokemip::maxLevelDuringStroke(true) == 0);
    assert(strokemip::maxLevelDuringStroke(false) == strokemip::kGlDefaultMaxLevel);
    assert(strokemip::maxLevelAtRest() == 1000);
    assert(!strokemip::mipsAfterBatch(true) && strokemip::mipsAfterBatch(false));
    assert(!strokemip::mipsAfterPatch(true, true) && strokemip::mipsAfterPatch(true, false) && strokemip::mipsAfterPatch(false, true));
    assert(strokemip::mipsAtEnd(true) && !strokemip::mipsAtEnd(false));
    assert(strokemip::canRestore(5, 5) && !strokemip::canRestore(5, 6) && !strokemip::canRestore(0, 0) && !strokemip::canRestore(5, 0));

    // ---- Mali-G610: штрих из 40 пакетов при любом зуме виден целиком на каждом шаге, mip собираются один раз
    {
        Painter p; p.gpu = uploadverify::initial("Mali-G610 MC4");
        p.begin();
        assert(p.tex.maxLevel == 0);
        for (int i = 0; i < 40; ++i) {
            p.bake();
            for (int lod = 0; lod < p.tex.levels; ++lod) assert(p.tex.visible(lod) == p.tex.fresh0);   // ни одной дыры
        }
        p.patch(true);   // смаз / Undo-патч посреди штриха
        assert(p.tex.rebuilds == 0);
        p.end();
        assert(p.tex.rebuilds == 1 && !p.tex.attached && p.tex.maxLevel == strokemip::kGlDefaultMaxLevel);
        for (int lod = 0; lod < p.tex.levels; ++lod) assert(p.tex.visible(lod) == p.tex.fresh0);
        assert(p.tex.sampled(5) == 5);   // после штриха - снова плавные уменьшенные уровни
    }
    // ---- отмена штриха на Mali: уровни возвращаются и собираются один раз
    {
        Painter p; p.gpu = uploadverify::initial("Mali-G610 MC4");
        p.begin(); p.bake(); p.bake(); p.cancel();
        assert(p.tex.rebuilds == 1 && p.tex.maxLevel == 1000 && !p.lod0);
    }
    // ---- текстура слоя подменена посреди штриха: параметры чужой текстуры не трогаются, состояние сброшено
    {
        Painter p; p.gpu = uploadverify::initial("Mali-G610 MC4");
        p.begin(); p.bake();
        p.active = false; p.lodEnd(99);
        assert(!p.lod0 && p.lodTex == 0 && p.tex.rebuilds == 0);
        p.begin(); assert(p.lod0 && p.tex.maxLevel == 0);   // следующий штрих - снова безопасный путь
        p.end(); assert(p.tex.maxLevel == 1000);
    }
    // ---- патч другого слоя во время штриха - его уровни сразу
    {
        Painter p; p.gpu = uploadverify::initial("Mali-G610 MC4");
        p.begin(); p.patch(false);
        assert(p.tex.rebuilds == 1);
        p.end();
    }
    // ---- Adreno: как до 0.6.1 - уровень по умолчанию, mip после каждого пакета, конец штриха ничего не добавляет
    {
        Painter p; p.gpu = uploadverify::initial("Adreno (TM) 740");
        p.begin();
        assert(p.tex.maxLevel == strokemip::kGlDefaultMaxLevel && !p.lod0);
        for (int i = 0; i < 5; ++i) p.bake();
        assert(p.tex.rebuilds == 5);
        p.end();
        assert(p.tex.rebuilds == 5 && p.tex.attached);
    }
    std::puts("StrokeMipPolicyTest OK");
    return 0;
}
