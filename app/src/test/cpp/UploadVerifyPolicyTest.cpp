// 0.5.6: проверка записи рисунка в существующую текстуру слоя (Realme RMX3085 - холст пустой, миниатюры есть).
#include "render/UploadVerifyPolicy.h"

#include <cassert>
#include <cstdio>
#include <vector>

using namespace vt::uploadverify;

static std::vector<uint8_t> canvas(int w, int h) { return std::vector<uint8_t>(static_cast<size_t>(w) * h * 4, 0); }
static void dot(std::vector<uint8_t>& c, int w, int x, int y, uint8_t r, uint8_t g, uint8_t b, uint8_t a) {
    uint8_t* p = &c[(static_cast<size_t>(y) * w + x) * 4];
    p[0] = r; p[1] = g; p[2] = b; p[3] = a;
}

int main() {
    // ---- путь записи: PBO -> прямой glTexSubImage2D -> новая текстура
    State s;
    assert(reuseAllowed(s) && pboAllowed(s) && shouldVerify(s));
    for (int i = 0; i < kChecksPerPath; ++i) s = after(s, true, true);
    assert(!shouldVerify(s) && pboAllowed(s));       // путь надёжен - дальше без чтения текселей
    s = after(s, true, true);
    assert(s.checked == kChecksPerPath);              // счётчик не растёт бесконечно

    State m;
    m = after(m, true, true);
    m = after(m, false, true);                         // PBO записал неверно
    assert(m.pboOff && !m.reuseOff && reuseAllowed(m) && !pboAllowed(m));
    assert(m.checked == 0 && shouldVerify(m));         // прямой путь проверяется с нуля
    m = after(m, false, false);                        // и прямой неверно
    assert(m.reuseOff && !reuseAllowed(m) && !pboAllowed(m) && !shouldVerify(m));
    m = after(m, true, false);
    assert(m.reuseOff);                                // выключенный путь не включается сам

    State d;
    d.pboOff = true;
    d = after(d, false, true);                         // запись «через PBO» при выключенном PBO не бывает - не включает
    assert(d.reuseOff);

    // ---- 0.5.6 (дополнение): Mali - сразу новая текстура на каждый рисунок кадра
    assert(rewriteUnsafeGpu("Mali-G76 MC4"));       // Realme RMX3085 (Helio G95)
    assert(rewriteUnsafeGpu("Mali-G52 MC2"));       // Redmi Note (Helio G99/G100)
    assert(rewriteUnsafeGpu("ARM Mali-G57"));
    assert(rewriteUnsafeGpu("mali-t880"));          // регистр не важен
    assert(!rewriteUnsafeGpu("Adreno (TM) 650"));
    assert(!rewriteUnsafeGpu("PowerVR Rogue GE8320"));
    assert(rewriteUnsafeGpu("Immortalis-G715"));    // старшая линейка ARM, тот же драйвер Mali
    assert(!rewriteUnsafeGpu("Adreno (TM) 740"));
    assert(containsNoCase("XMALIX", "mali") && !containsNoCase("MAL", "mali") && !containsNoCase("abc", ""));
    assert(!rewriteUnsafeGpu("Mal"));
    assert(!rewriteUnsafeGpu(""));
    assert(!rewriteUnsafeGpu(nullptr));
    State mali = initial("Mali-G76 MC4");
    assert(mali.reuseOff && mali.byGpu && !reuseAllowed(mali) && !pboAllowed(mali) && !shouldVerify(mali));
    mali = after(mali, true, false);
    assert(mali.reuseOff);                            // удачная проверка не возвращает перезапись на Mali
    State adreno = initial("Adreno (TM) 650");
    assert(!adreno.reuseOff && !adreno.byGpu && reuseAllowed(adreno) && shouldVerify(adreno));
    assert(!initial(nullptr).reuseOff);               // нет имени GPU - прежний путь с проверкой
    State err = afterWriteError(initial("Adreno (TM) 650"));
    assert(err.reuseOff && !err.byGpu && !reuseAllowed(err) && !shouldVerify(err));
    err = after(err, true, false);
    assert(err.reuseOff);                             // ошибка записи не забывается до нового контекста

    // ---- выбор текселей
    const int w = 128, h = 64;
    auto empty = canvas(w, h);
    assert(pickSamples(empty.data(), w, h).empty());   // пустой рисунок не проверяется
    assert(pickSamples(nullptr, w, h).empty());
    assert(pickSamples(empty.data(), 0, h).empty());

    // штрих маркера: сплошная полоса 6x6 чёрного непрозрачного
    auto stroke = canvas(w, h);
    for (int y = 20; y < 26; ++y) for (int x = 40; x < 46; ++x) dot(stroke, w, x, y, 0, 0, 0, 255);
    auto ss = pickSamples(stroke.data(), w, h);
    assert(!ss.empty() && static_cast<int>(ss.size()) <= kMaxSamples);
    for (const Sample& e : ss) {
        assert(e.px[3] >= kOpaque);
        assert(e.x >= 40 && e.x < 46 && e.y >= 20 && e.y < 26);
    }
    // в середине полосы блок 2x2 сплошной - есть и проверка mip-уровня
    bool anyMip = false;
    for (const Sample& e : ss) if (e.hasMip) {
        anyMip = true;
        assert(e.mx == (e.x & ~1) / 2 && e.my == (e.y & ~1) / 2);
        assert(e.mip[3] == 255 && e.mip[0] == 0);
    }
    assert(anyMip);

    // тонкий штрих в 1 пиксель между узлами сетки находится построчным поиском
    auto thin = canvas(w, h);
    dot(thin, w, 3, 3, 10, 20, 30, 255);
    auto ts = pickSamples(thin.data(), w, h);
    assert(ts.size() == 1 && ts[0].x == 3 && ts[0].y == 3 && !ts[0].hasMip);
    assert(ts[0].px[0] == 10 && ts[0].px[1] == 20 && ts[0].px[2] == 30);

    // полупрозрачный край (сглаживание) не берётся - пустая текстура его не отличила бы надёжно
    auto soft = canvas(w, h);
    dot(soft, w, 64, 32, 50, 50, 50, 120);
    assert(pickSamples(soft.data(), w, h).empty());

    // нечётные размеры: уровень 1 у драйверов считается по-разному - mip не проверяется
    const int ow = 129, oh = 65;
    auto odd = canvas(ow, oh);
    for (int y = 0; y < oh; ++y) for (int x = 0; x < ow; ++x) dot(odd, ow, x, y, 255, 0, 0, 255);
    auto os = pickSamples(odd.data(), ow, oh);
    assert(!os.empty());
    for (const Sample& e : os) assert(!e.hasMip);

    // резкая граница цветов в блоке 2x2: фильтр уменьшения - выбор драйвера, mip не проверяется (без ложной тревоги)
    auto mix = canvas(4, 4);
    dot(mix, 4, 0, 0, 0, 0, 0, 255); dot(mix, 4, 1, 0, 255, 0, 0, 255);
    dot(mix, 4, 0, 1, 0, 255, 0, 255); dot(mix, 4, 1, 1, 0, 0, 255, 255);
    Sample mx = makeSample(mix.data(), 4, 4, 1, 1);
    assert(!mx.hasMip && mx.px[0] == 0 && mx.px[2] == 255);

    // почти однотонный блок: среднее с округлением
    auto near4 = canvas(4, 4);
    dot(near4, 4, 2, 2, 100, 50, 10, 255); dot(near4, 4, 3, 2, 104, 50, 10, 255);
    dot(near4, 4, 2, 3, 100, 54, 10, 255); dot(near4, 4, 3, 3, 104, 54, 14, 251);
    Sample nm = makeSample(near4.data(), 4, 4, 3, 2);
    assert(nm.hasMip && nm.mx == 1 && nm.my == 1);
    assert(nm.mip[0] == 102 && nm.mip[1] == 52 && nm.mip[2] == 11 && nm.mip[3] == 254);

    // ---- сравнение
    const uint8_t want[4] = {0, 0, 0, 255};
    const uint8_t blank[4] = {0, 0, 0, 0};          // пустая текстура (симптом RMX3085)
    const uint8_t close[4] = {2, 1, 0, 253};
    assert(near(want, want, kTolerance));
    assert(near(want, close, kTolerance));
    assert(!near(want, blank, kTolerance));
    assert(!near(want, blank, kMipTolerance));
    const uint8_t old[4] = {255, 255, 255, 255};    // прежний рисунок слоя вместо нового
    assert(!near(want, old, kMipTolerance));

    // ---- 0.6.0: Redmi Note 13 Pro+ 5G (23090RA98G) - Mali-G610 MC4: запись в существующую текстуру выключена, mip -
    // цепочкой blit (штрих «пунктиром» из-за glGenerateMipmap)
    {
        const State g610 = initial("Mali-G610 MC4");
        assert(g610.reuseOff && g610.byGpu && mipsByBlit(g610) && !reuseAllowed(g610));
        assert(mipsByBlit(initial("Immortalis-G715")));
        assert(!mipsByBlit(initial("Adreno (TM) 735")) && !mipsByBlit(initial("PowerVR Rogue GE8320")));
        // ошибка записи на не-Mali выключает перезапись, но mip остаются у glGenerateMipmap (там он верен)
        State adreno = initial("Adreno (TM) 650");
        adreno.reuseOff = true;
        assert(!mipsByBlit(adreno));
        // уровни - как у glTexStorage2D слоёв (1 + floor(log2(max)))
        assert(mipLevels(1, 1) == 1 && mipLevels(2, 1) == 2 && mipLevels(2048, 1536) == 12 && mipLevels(1920, 1080) == 11);
        assert(mipLevels(0, 0) == 0 && mipLevels(-5, 3) == 2);
        assert(levelSide(1920, 0) == 1920 && levelSide(1920, 1) == 960 && levelSide(1080, 10) == 1 && levelSide(1080, 40) == 1);
        assert(levelSide(0, 1) == 0 && levelSide(16, -1) == 0);
    }

    std::puts("UploadVerifyPolicyTest OK");
    return 0;
}
