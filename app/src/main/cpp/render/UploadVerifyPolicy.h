#pragma once
// 0.5.6 (Realme RMX3085, Android 13, Mali): проверка записи рисунка в УЖЕ существующую текстуру слоя.
//
// Рисунок кадра того же размера пишется в прежнюю текстуру слоя (пакет 29: без новой памяти) - через PBO
// (спринт 31) или glTexSubImage2D, затем glGenerateMipmap. На части драйверов эта запись молча не доходит до GPU:
// glGetError чист, карта альфы на CPU (рамка выделения) уже новая, а холст показывает пустоту или прежний рисунок.
// Новая текстура (первый показ слоя, калька, рисунки Play) при этом рисуется верно.
//
// Поэтому первые записи каждого пути проверяются чтением нескольких текселей (уровень 0 и mip-уровень 1).
// Не совпало: PBO выключается (дальше прямой glTexSubImage2D, проверка заново), не совпало и так - запись в
// существующую текстуру выключается совсем (каждый рисунок - новой текстурой, как при первом показе). Рисунок,
// на котором нашлась ошибка, сразу загружается заново новой текстурой - пользователь не видит пустого кадра.
// Состояние живёт в рендерере (новый GL-контекст - новый рендерер - проверка заново).
// Чистая логика - тест app/src/test/cpp/UploadVerifyPolicyTest.cpp.

#include <cstddef>
#include <cstdint>
#include <cstdlib>
#include <vector>

namespace vt::uploadverify {

// Сколько удачных записей подряд проверяется на каждом пути (потом путь считается надёжным).
constexpr int kChecksPerPath = 6;
// Сколько текселей читается за одну проверку (чтение текселя ждёт GPU - держим мало).
constexpr int kMaxSamples = 6;
// Тексель берётся только из почти непрозрачного места рисунка (там пустая текстура точно отличается).
constexpr int kOpaque = 200;
// Допуск уровня 0 (RGBA8 -> RGBA8 - точное совпадение, запас на округление драйвера).
constexpr int kTolerance = 3;
// Допуск mip-уровня 1 (среднее 2x2 у разных драйверов округляется по-разному).
constexpr int kMipTolerance = 24;
// Mip-уровень проверяется только по почти однотонному блоку 2x2: фильтр уменьшения - выбор драйвера, а у однотонного
// блока любой фильтр даёт тот же цвет (без ложной тревоги на резкой границе штриха).
constexpr int kMipUniform = 12;

struct State {
    bool pboOff = false;     // PBO на этом устройстве пишет неверно - только прямой glTexSubImage2D
    bool reuseOff = false;   // запись в существующую текстуру неверна - каждый рисунок новой текстурой
    int checked = 0;         // удачных проверок на текущем пути
    bool byGpu = false;      // reuseOff задан сразу по GL_RENDERER (Mali), без проверки
    bool safeMips = false;   // 0.6.1: mip-уровни - безопасным путём (Mali, Immortalis, GL_RENDERER не прочитан)
};

// 0.5.6 (дополнение, Realme RMX3085 / Mali-G76, Redmi Note - Mali-G52): на Mali перезапись существующей текстуры
// рисунком кадра не видна на холсте и тогда, когда чтение текселей через FBO возвращает верные данные - проверка выше
// её не ловит (после обновления приложения кадры 1-2 пустые, виден только кадр, загруженный первым). Поэтому на Mali
// существующая текстура кадра не перезаписывается вовсе: каждый рисунок - новая текстура (glGenTextures +
// glTexStorage2D), как у первого показа, который на этих устройствах виден всегда.
// Подстрока [needle] (строчные латинские буквы) в [s] без учёта регистра.
inline bool containsNoCase(const char* s, const char* needle) {
    if (!s || !needle || !*needle) return false;
    for (; *s; ++s) {
        const char* a = s; const char* b = needle;
        while (*a && *b && static_cast<char>(*a >= 'A' && *a <= 'Z' ? *a + 32 : *a) == *b) { ++a; ++b; }
        if (!*b) return true;
    }
    return false;
}

// Mali и Immortalis (старшая линейка ARM на том же драйвере Mali).
inline bool rewriteUnsafeGpu(const char* renderer) {
    return containsNoCase(renderer, "mali") || containsNoCase(renderer, "immortalis");
}

// 0.6.1: GL_RENDERER не прочитан (null или пустая строка) - GPU неизвестен. Mip-уровни на таком устройстве строятся
// безопасным путём (StrokeMipPolicy): он стоит одну цепочку blit в конце штриха, а ошибка выбора на Mali - дырявый штрих.
inline bool unknownGpu(const char* renderer) { return !renderer || !*renderer; }

// Состояние нового GL-контекста: на Mali запись в существующую текстуру выключена сразу (проверять нечего).
inline State initial(const char* renderer) {
    State s;
    if (rewriteUnsafeGpu(renderer)) { s.reuseOff = true; s.byGpu = true; }
    s.safeMips = s.byGpu || unknownGpu(renderer);   // 0.6.1
    return s;
}

// 0.6.0 (Redmi Note 13 Pro+ 5G 23090RA98G, Mali-G610 MC4): кусочки штриха на холсте пропадали (штрих «пунктиром»),
// хотя уровень 0 текстуры слоя верный. Холст при обычном зуме показывает слой mip-уровнями, а glGenerateMipmap на
// существующей текстуре, в которую только что рисовали через FBO, на драйвере Mali часть пакетов штампов молча не
// пересчитывает - в уменьшенных уровнях остаются дыры. Запись через FBO (рисование) на Mali видна всегда, поэтому
// там mip-уровни строятся цепочкой glBlitFramebuffer (уровень i -> i+1), а не glGenerateMipmap. Та же замена - у
// восстановления прямоугольника (Undo-патч, смаз), отмены штриха, градиента и перезаписи рисунка кадра.
// 0.6.1: и на GPU с непрочитанным GL_RENDERER ([State::safeMips]).
inline bool mipsByBlit(const State& s) { return s.byGpu || s.safeMips; }
// Число mip-уровней текстуры w x h (как в glTexStorage2D слоёв): 1 + floor(log2(max(w, h))).
inline int mipLevels(int w, int h) {
    int m = w > h ? w : h;
    if (m <= 0) return 0;
    int n = 1;
    while (m > 1) { m >>= 1; ++n; }
    return n;
}
// Размер стороны mip-уровня [level] (не меньше 1).
inline int levelSide(int side, int level) {
    if (side <= 0 || level < 0) return 0;
    const int s = level >= 31 ? 0 : side >> level;
    return s > 0 ? s : 1;
}

inline bool reuseAllowed(const State& s) { return !s.reuseOff; }
inline bool pboAllowed(const State& s) { return !s.reuseOff && !s.pboOff; }
inline bool shouldVerify(const State& s) { return !s.reuseOff && s.checked < kChecksPerPath; }

// Итог проверки записи ([viaPbo] - запись шла через PBO). Ошибка PBO - дальше прямой путь (и его проверка с нуля),
// ошибка прямого пути - запись в существующую текстуру выключается.
inline State after(State s, bool ok, bool viaPbo) {
    if (ok) { if (s.checked < kChecksPerPath) ++s.checked; return s; }
    if (viaPbo && !s.pboOff) { s.pboOff = true; s.checked = 0; return s; }
    s.reuseOff = true;
    return s;
}

// 0.5.6 (дополнение): ошибка GL при записи в существующую текстуру (glTexSubImage2D/PBO/glGenerateMipmap) - запись
// в существующие текстуры выключается до нового контекста: этот рисунок и все следующие идут новой текстурой.
inline State afterWriteError(State s) {
    s.reuseOff = true;
    return s;
}

struct Sample {
    int x = 0, y = 0;            // тексель уровня 0
    uint8_t px[4] = {0, 0, 0, 0};
    bool hasMip = false;         // блок 2x2 непрозрачный, однотонный, размеры чётные - проверяется и mip-уровень 1
    int mx = 0, my = 0;
    uint8_t mip[4] = {0, 0, 0, 0};
};

inline const uint8_t* at(const uint8_t* rgba, int w, int x, int y) {
    return rgba + (static_cast<size_t>(y) * static_cast<size_t>(w) + static_cast<size_t>(x)) * 4u;
}

inline Sample makeSample(const uint8_t* rgba, int w, int h, int x, int y) {
    Sample s;
    s.x = x; s.y = y;
    const uint8_t* p = at(rgba, w, x, y);
    for (int c = 0; c < 4; ++c) s.px[c] = p[c];
    if (w >= 2 && h >= 2 && (w % 2) == 0 && (h % 2) == 0) {
        const int bx = x & ~1, by = y & ~1;
        const uint8_t* q[4] = {at(rgba, w, bx, by), at(rgba, w, bx + 1, by), at(rgba, w, bx, by + 1), at(rgba, w, bx + 1, by + 1)};
        bool solid = true;
        for (const uint8_t* e : q) if (e[3] < kOpaque) solid = false;
        for (int c = 0; c < 4 && solid; ++c) {
            int lo = 255, hi = 0;
            for (const uint8_t* e : q) { lo = e[c] < lo ? e[c] : lo; hi = e[c] > hi ? e[c] : hi; }
            if (hi - lo > kMipUniform) solid = false;
        }
        if (solid) {
            s.hasMip = true;
            s.mx = bx / 2; s.my = by / 2;
            for (int c = 0; c < 4; ++c) s.mip[c] = static_cast<uint8_t>((q[0][c] + q[1][c] + q[2][c] + q[3][c] + 2) / 4);
        }
    }
    return s;
}

// Тексели для проверки: сначала по сетке ~64x64 (разные места рисунка), если мало - построчно до [maxN].
// Пустой (прозрачный) рисунок - пустой список: проверять нечего, запись не засчитывается.
inline std::vector<Sample> pickSamples(const uint8_t* rgba, int w, int h, int maxN = kMaxSamples) {
    std::vector<Sample> out;
    if (!rgba || w <= 0 || h <= 0 || maxN <= 0) return out;
    const int sx = w / 64 > 1 ? w / 64 : 1, sy = h / 64 > 1 ? h / 64 : 1;
    for (int y = sy / 2; y < h && static_cast<int>(out.size()) < maxN; y += sy)
        for (int x = sx / 2; x < w && static_cast<int>(out.size()) < maxN; x += sx)
            if (at(rgba, w, x, y)[3] >= kOpaque) out.push_back(makeSample(rgba, w, h, x, y));
    if (!out.empty()) return out;
    // тонкий штрих между узлами сетки: построчный поиск (только в окне проверки - первые записи пути)
    for (int y = 0; y < h && static_cast<int>(out.size()) < maxN; ++y)
        for (int x = 0; x < w && static_cast<int>(out.size()) < maxN; ++x)
            if (at(rgba, w, x, y)[3] >= kOpaque) { out.push_back(makeSample(rgba, w, h, x, y)); x += 8; }
    return out;
}

inline bool near(const uint8_t* want, const uint8_t* got, int tol) {
    for (int c = 0; c < 4; ++c) if (std::abs(static_cast<int>(want[c]) - static_cast<int>(got[c])) > tol) return false;
    return true;
}

}  // namespace vt::uploadverify
