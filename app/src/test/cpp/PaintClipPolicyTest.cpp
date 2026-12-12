// 0.4.4: выделение как маска рисования - правила PaintClipPolicy.h.
#include "render/PaintClipPolicy.h"
#include <cassert>
#include <cstdio>

using namespace vt::paintclip;

int main() {
    Clip c; c.key = 7; c.layer = 3; c.w = 100; c.h = 50; c.bx0 = 10; c.by0 = 5; c.bx1 = 40; c.by1 = 30;
    // только свой слой и свой размер текстуры
    assert(applies(c, 3, 100, 50));
    assert(!applies(c, 4, 100, 50));
    assert(!applies(c, 3, 120, 50));   // слой расширился - маска устарела
    { Clip off = c; off.key = 0; assert(!applies(off, 3, 100, 50)); }
    { Clip bad = c; bad.bx1 = 101; assert(!applies(bad, 3, 100, 50)); }
    { Clip empty = c; empty.bx1 = empty.bx0; assert(!applies(empty, 3, 100, 50)); }
    // загрузка текстуры - только при новом выделении или потере текстуры
    assert(needsUpload(0, false, 7));
    assert(!needsUpload(7, true, 7));
    assert(needsUpload(7, false, 7));
    assert(needsUpload(6, true, 7));
    assert(!needsUpload(7, true, 0));
    // прямоугольник штриха прижимается к охвату выделения
    { int x0 = 0, y0 = 0, x1 = 20, y1 = 20; assert(clampRect(c, x0, y0, x1, y1)); assert(x0 == 10 && y0 == 5 && x1 == 20 && y1 == 20); }
    { int x0 = 50, y0 = 0, x1 = 60, y1 = 10; assert(!clampRect(c, x0, y0, x1, y1)); }   // целиком снаружи
    { int x0 = 0, y0 = 0, x1 = 100, y1 = 50; assert(clampRect(c, x0, y0, x1, y1)); assert(x0 == 10 && x1 == 40 && y0 == 5 && y1 == 30); }
    // размер маски
    { size_t n = 0; assert(maskBytes(100, 50, n) && n == 5000); assert(!maskBytes(0, 5, n)); assert(!maskBytes(70000, 70000, n)); }
    assert(validBounds(10, 10, 0, 0, 10, 10));
    assert(!validBounds(10, 10, -1, 0, 10, 10));
    std::printf("PaintClipPolicyTest OK\n");
    return 0;
}
