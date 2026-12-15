#pragma once

// 0.8.2: «живой» показ кисти деформации (Сжатие, Расширение, Толкание, Вихрь) на планшете. В 0.8.1 каждый показ мазка
// шёл через paintRestore: запись прямоугольника + пересборка ВСЕХ mip-уровней слоя (у 2048² - 11 уровней, blit-цепочка
// или glGenerateMipmap) + сброс кэшей - до 30 раз в секунду. На планшете это и было «рывками»: кадр ждал пересборку.
//
// Живой показ (Renderer::livePatchBegin / livePatch / livePatchEnd):
//  1. в начале мазка у текстуры слоя GL_TEXTURE_BASE_LEVEL = 0 и GL_TEXTURE_MAX_LEVEL = 0 (как у безопасного пути
//     штриха, StrokeMipPolicy): холст при любом зуме берёт свежие пиксели уровня 0, уменьшенные уровни не нужны;
//  2. каждый показ - только glTexSubImage2D грязного прямоугольника в уровень 0 (без mip-уровней);
//  3. в конце мазка диапазон уровней возвращается и уровни собираются ОДИН раз (или их соберёт следующая запись
//     прямоугольника - запись мазка в историю / возврат при отмене, тогда [rebuild] = false).
// Живой показ не открывается на слое с открытым штрихом рисования (у него свой диапазон уровней) и на другой
// текстуре: тогда показ идёт прежним путём (paintRestore). Чистая логика без GL: app/src/test/cpp/LivePatchPolicyTest.cpp.

namespace vt::livepatch {

// GL_TEXTURE_MAX_LEVEL текстуры слоя во время живого показа: только уровень 0.
constexpr int kLiveMaxLevel = 0;
// GL_TEXTURE_MAX_LEVEL после живого показа (значение GL по умолчанию, как StrokeMipPolicy::maxLevelAtRest).
constexpr int kRestMaxLevel = 1000;

// Можно открыть живой показ слоя [layerId] с текстурой [tex]: текстура есть и на слое нет открытого штриха рисования
// ([paintActive], [paintLayer]) - его уровнями управляет StrokeMipPolicy.
inline bool canBegin(unsigned tex, bool paintActive, int paintLayer, int layerId) {
    return tex != 0 && layerId >= 0 && !(paintActive && paintLayer == layerId);
}

// Запись прямоугольника идёт живым путём (без mip-уровней): открыт живой показ этого слоя и текстура та же
// (не удалена и не подменена сменой рисунка кадра). Иначе - прежний путь с mip-уровнями.
inline bool accept(int liveLayer, unsigned liveTex, int layerId, unsigned tex) {
    return liveLayer >= 0 && liveTex != 0 && liveLayer == layerId && liveTex == tex;
}

// После живой записи прямоугольника mip-уровни не пересобираются (соберёт конец мазка).
inline bool mipsAfterLivePatch() { return false; }

// Конец показа: вернуть диапазон уровней можно только той же текстуре ([liveTex] == [current]).
inline bool canRestore(unsigned liveTex, unsigned current) { return liveTex != 0 && liveTex == current; }

// Конец показа: собрать уровни сразу ([rebuild]) - или их соберёт следующая запись прямоугольника (история мазка).
inline bool mipsAtEnd(bool restored, bool rebuild) { return restored && rebuild; }

}  // namespace vt::livepatch
