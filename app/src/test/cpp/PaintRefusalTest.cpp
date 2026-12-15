// 0.6.0: коды отказа штриха/градиента (render/PaintRefusal.h) - контракт с Kotlin (domain/paint/PaintRefusal.kt),
// и перезапуск проверки способа копии «до штриха» после отказа (PaintBackupPolicy::retryAfterBroken).
#include <cassert>
#include <cstdio>

#include "render/PaintBackupPolicy.h"
#include "render/PaintRefusal.h"

int main() {
    using namespace vt::paintrefusal;
    // значения кодов - те же, что в PaintRefusal.kt (менять нельзя)
    assert(kNone == 0 && kNoTexture == 1 && kNoContext == 2 && kNoMemory == 3);
    assert(kNotRenderable == 4 && kBackupFailed == 5 && kGlError == 6 && kReplaced == 7 && kCount == 8);
    for (int c = 0; c < kCount; ++c) assert(valid(c));
    assert(!valid(-1) && !valid(kCount));
    // перезагрузка рисунка лечит только отсутствующую / неполную / заменённую текстуру
    assert(needsReload(kNoTexture) && needsReload(kNotRenderable) && needsReload(kReplaced));
    assert(!needsReload(kNone) && !needsReload(kNoMemory) && !needsReload(kBackupFailed) && !needsReload(kGlError) && !needsReload(kNoContext));

    using namespace vt::paintbackup;
    // оба способа копии не совпали - следующий штрих проверяет их заново, а не отказывает до перезапуска
    assert(afterCheck(kCopyBlit, false) == kCopyBroken);
    assert(retryAfterBroken(kCopyBroken));
    assert(!retryAfterBroken(kCopyUnknown) && !retryAfterBroken(kCopyShader) && !retryAfterBroken(kCopyBlit));
    std::puts("PaintRefusalTest OK");
    return 0;
}
