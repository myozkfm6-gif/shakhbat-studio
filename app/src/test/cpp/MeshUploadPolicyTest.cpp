// 0.7.9: сетка заливается в общий VBO только когда в нём другая сетка или другое поколение setMeshes.
#include "render/MeshUploadPolicy.h"
#include <cassert>
#include <cstdio>
#include <vector>

using namespace vt::meshupload;

namespace {
// Модель буфера: что в нём лежит после последовательности отрисовок (эталон - заливка на каждой отрисовке, как в 0.7.8).
struct Mesh { std::vector<float> verts; };
}

int main() {
    Slot s;
    Mesh a{{1, 2, 3, 4}}, b{{5, 6, 7, 8}};
    // первая отрисовка - заливка, повтор той же сетки того же поколения - без заливки
    assert(needsUpload(s, &a, 1));
    assert(!needsUpload(s, &a, 1));
    assert(!needsUpload(s, &a, 1));
    // другая сетка - заливка; возврат к первой - снова заливка (в буфере одна сетка)
    assert(needsUpload(s, &b, 1));
    assert(needsUpload(s, &a, 1));
    // новое поколение (setMeshes) с тем же адресом - заливка (адрес после clear() мог достаться новой сетке)
    assert(needsUpload(s, &a, 2));
    assert(!needsUpload(s, &a, 2));
    // новый контекст / release
    invalidate(s);
    assert(needsUpload(s, &a, 2));
    // nullptr не запоминается
    Slot n;
    assert(needsUpload(n, nullptr, 0));
    assert(needsUpload(n, nullptr, 0));

    // эквивалентность: содержимое буфера после любой последовательности = содержимому при заливке на каждой отрисовке
    {
        Slot slot;
        std::vector<float> cached, every;
        std::vector<Mesh> pool{{{1}}, {{2}}, {{3}}};
        uint64_t gen = 1;
        unsigned seed = 79;
        for (int step = 0; step < 5000; ++step) {
            seed = seed * 1103515245u + 12345u;
            const int op = (seed >> 16) % 10;
            if (op == 0) {   // setMeshes: новое поколение, содержимое сеток меняется на тех же адресах
                ++gen;
                for (auto& m : pool) m.verts[0] += 10;
                invalidate(slot);
                continue;
            }
            if (op == 1) { invalidate(slot); continue; }   // новый контекст: буфер пуст
            Mesh& m = pool[(seed >> 8) % pool.size()];
            if (needsUpload(slot, &m, gen)) cached = m.verts;
            every = m.verts;
            assert(cached == every);
        }
    }
    std::printf("MeshUploadPolicyTest OK\n");
    return 0;
}
