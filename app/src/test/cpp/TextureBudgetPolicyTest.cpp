// Нативный тест бюджета текстур и LRU-вытеснения (пакет 29).
#include "render/TextureBudgetPolicy.h"
#include <cassert>
#include <cstdio>

using namespace vt::texbudget;

int main() {
    // Пределы бюджета.
    assert(clampBudget(0) == kDefaultBudget);
    assert(clampBudget(-5) == kDefaultBudget);
    assert(clampBudget(10 * kMiB) == kMinBudget);
    assert(clampBudget(int64_t(8000) * kMiB) == kMaxBudget);
    assert(clampBudget(int64_t(512) * kMiB) == 512 * kMiB);

    // Размер с mip-уровнями.
    assert(textureBytes(0, 10) == 0);
    assert(textureBytes(1024, 1024) == 1024u * 1024u * 4u * 4u / 3u);
    // спринт 66: без переполнения 32-битного size_t (armeabi-v7a): огромная текстура не «бесплатна» для бюджета
    assert(textureBytes(16384, 16384) > 1024u * kMiB);          // 1.33 ГБ с mip, не 0 после переполнения
    assert(!fits(768u * kMiB, textureBytes(16384, 16384), kMaxBudget));   // 0.7.7: потолок 2048 МБ

    // Замена того же размера памяти не требует, другого - требует полной новой.
    assert(uploadNeed(100, 100, true, 100, 100) == 0);
    assert(uploadNeed(100, 100, true, 200, 100) == textureBytes(200, 100));
    assert(uploadNeed(0, 0, false, 100, 100) == textureBytes(100, 100));

    std::vector<int> out;
    // Место есть - ничего не вытесняем.
    assert(plan({{1, 1, 50, false}}, 50, 40, 100, out) && out.empty());
    // Больше бюджета целиком - отказ без вытеснения.
    assert(!plan({{1, 1, 50, false}}, 50, 101, 100, out) && out.empty());

    // LRU: давно не использованные первыми, закреплённые не трогаем.
    std::vector<Candidate> c = {
        {1, 10, 30, false},   // свежая
        {2, 1, 30, false},    // самая старая
        {3, 5, 30, true},     // в сцене
        {4, 3, 10, false},
    };
    // занято 100 из 120, нужно 40: освободить >= 20 -> вытесняется только самая старая (30)
    assert(plan(c, 100, 40, 120, out));
    assert(out.size() == 1 && out[0] == 2);
    // нужно 60: освободить >= 40 -> 2 (30), затем 4 (10)
    assert(plan(c, 100, 60, 120, out));
    assert(out.size() == 2 && out[0] == 2 && out[1] == 4);
    // нужно 100: освободить >= 80, а доступно только 70 (закреплённая 3 не в счёт) -> отказ, ничего не вытесняем
    assert(!plan(c, 100, 100, 120, out) && out.empty());

    // При равной давности - сначала крупные.
    assert(plan({{1, 1, 10, false}, {2, 1, 40, false}}, 90, 30, 100, out));
    assert(out.size() == 1 && out[0] == 2);

    // Пустые записи не считаются.
    assert(!plan({{1, 1, 0, false}}, 100, 10, 100, out) && out.empty());

    // 0.7.7: потолок 2048 МБ (бюджет растёт, пока у планшета есть свободная память), 1.8 ГБ проходит без обрезки
    assert(kMaxBudget == 2048u * kMiB);
    assert(clampBudget(int64_t(1843) * kMiB) == 1843u * kMiB);

    // 0.7.7: явное освобождение (скрытый слой, далёкая плашка): только существующие и незакреплённые, без повторов,
    // в порядке запроса; закреплённые (в сцене, под кистью, изменённые, не разрешённые) не трогаются никогда
    {
        std::vector<Candidate> rc = {
            {10, 5, 40, false},   // скрытый слой
            {11, 9, 40, true},    // в сцене
            {12, 1, 0, false},    // пустая запись
            {13, 2, 20, false},   // далёкая плашка
        };
        std::vector<int> r = releasePlan(rc, {13, 10, 10, 11, 12, 99});
        assert(r.size() == 2 && r[0] == 13 && r[1] == 10);
        assert(releasePlan(rc, {}).empty());
        assert(releasePlan({}, {10, 11}).empty());
        assert(releasePlan(rc, {11}).empty());
    }

    std::puts("TextureBudgetPolicyTest OK");
    return 0;
}
