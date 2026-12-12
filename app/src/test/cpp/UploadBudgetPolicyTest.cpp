// 0.4.0: предел загрузок текстур за кадр GL (Play - рисунки кадра за один vsync) и готовый альфа-канал.
#include "render/UploadBudgetPolicy.h"
#include "render/UploadBufferPolicy.h"

#include <cassert>
#include <cstdio>
#include <vector>

using namespace vt::uploadbudget;

int main() {
    const size_t tex2k = 2048u * 2048u * 4u;   // рисунок 2048x2048 RGBA = 16 МБ
    // вне Play - прежние 16 МБ: после одного рисунка 2048² кадр GL заканчивает загрузки
    assert(mayTakeMore(0, false));
    assert(!mayTakeMore(tex2k, false));
    // Play: рисунки четырёх покадровых слоёв 2048² ложатся в один кадр GL
    size_t uploaded = 0;
    int taken = 0;
    while (taken < 4 && mayTakeMore(uploaded, true)) { uploaded += tex2k; ++taken; }
    assert(taken == 4);
    assert(!mayTakeMore(uploaded, true));
    // первая загрузка кадра берётся всегда, даже больше предела
    assert(mayTakeMore(0, true) && mayTakeMore(0, false));
    assert(bytesPerFrame(true) > bytesPerFrame(false));
    // предел помещается в 32-битный size_t (armeabi-v7a)
    assert(kPlaybackBytesPerFrame < static_cast<size_t>(0x7fffffff));

    // альфа-канал с потока загрузчика подходит только точного размера
    assert(alphaReady(16, 4, 4));
    assert(!alphaReady(15, 4, 4));
    assert(!alphaReady(0, 0, 0));
    assert(!alphaReady(16, -4, -4));
    assert(alphaReady(2048u * 2048u, 2048, 2048));

    // выбор буфера пула без временного вектора ёмкостей - тот же ответ, что bestFit
    const size_t fullHd = 1920u * 1080u * 4u;
    std::vector<std::vector<unsigned char>> pool(4);
    pool[0].reserve(fullHd * 2); pool[1].reserve(fullHd + 4096); pool[2].reserve(fullHd); pool[3].reserve(4096);
    std::vector<size_t> caps;
    for (const auto& b : pool) caps.push_back(b.capacity());
    for (size_t need : {fullHd, fullHd + 100, static_cast<size_t>(4000), fullHd * 3}) {
        const int a = vt::uploadbuf::bestFit(caps, need);
        const int b = vt::uploadbuf::bestFitIn(pool, need);
        assert(a == b);
    }
    assert(vt::uploadbuf::bestFitIn(std::vector<std::vector<unsigned char>>{}, 10) == -1);
    std::puts("UploadBudgetPolicyTest OK");
    return 0;
}
