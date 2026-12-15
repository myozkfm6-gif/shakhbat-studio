#pragma once

// 0.6.1 (Redmi Note 13 Pro+ 5G 23090RA98G, Mali-G610 MC4 - продолжение 0.6.0): штрих «пунктиром» и пропадающие куски
// при зуме. Холст показывает слой mip-уровнями (минимизация GL_LINEAR_MIPMAP_LINEAR / textureLod), поэтому любой
// пакет штампов, не дошедший до уменьшенных уровней, при обычном зуме выглядит дырой, хотя уровень 0 верный.
// 0.6.0 заменил на Mali glGenerateMipmap цепочкой glBlitFramebuffer после КАЖДОГО пакета штампов - путь стал надёжнее,
// но всё ещё зависел от того, что драйвер пересчитывает уменьшенные уровни текстуры, которая в этот момент прикреплена
// к FBO рисования (layerFbo_) и в которую только что рисовали.
//
// Безопасный путь 0.6.1 (Mali, Immortalis и GPU с неизвестным GL_RENDERER) этой зависимости не имеет вовсе:
//  1. на время штриха у текстуры слоя GL_TEXTURE_BASE_LEVEL = 0 и GL_TEXTURE_MAX_LEVEL = 0 - холст при любом зуме
//     берёт пиксели из уровня 0, куда штрих пишется рисованием (запись через FBO на Mali видна всегда);
//  2. после пакета штампов mip-уровни не пересчитываются (нечего терять между пакетами);
//  3. в конце штриха (запись, отмена, сброс) текстура открепляется от FBO рисования, диапазон уровней
//     возвращается (MAX_LEVEL = 1000, значение GL по умолчанию; у неизменяемой текстуры GL сам ограничит его
//     числом уровней), и все уровни строятся ОДИН раз цепочкой blit (запасной путь - glGenerateMipmap);
//  4. патч прямоугольника (Undo, смаз) на слое с открытым штрихом mip-уровни не трогает - их соберёт конец штриха.
// Остальные GPU - как раньше (решение владельца: mip-уровни во время штриха после каждого пакета, glGenerateMipmap).
// Чистая логика без GL: решения проверяются в app/src/test/cpp/StrokeMipPolicyTest.cpp.

namespace vt::strokemip {

// Значение GL_TEXTURE_MAX_LEVEL по умолчанию (спецификация GLES 3).
constexpr int kGlDefaultMaxLevel = 1000;

// Слой во время штриха показывается только уровнем 0 ([safeMips] - безопасный путь mip-уровней этого GPU).
inline bool lod0DuringStroke(bool safeMips) { return safeMips; }

// GL_TEXTURE_MAX_LEVEL текстуры слоя во время штриха.
inline int maxLevelDuringStroke(bool lod0) { return lod0 ? 0 : kGlDefaultMaxLevel; }

// GL_TEXTURE_MAX_LEVEL после штриха (и у текстур вне штриха).
inline int maxLevelAtRest() { return kGlDefaultMaxLevel; }

// Пересчитывать mip-уровни после пакета штампов: только вне безопасного пути (как до 0.6.1).
inline bool mipsAfterBatch(bool lod0Active) { return !lod0Active; }

// Пересчитывать mip-уровни после записи прямоугольника (Undo-патч, смаз) в слой [sameLayer] - слой открытого штриха.
inline bool mipsAfterPatch(bool lod0Active, bool sameLayer) { return !(lod0Active && sameLayer); }

// В конце штриха (запись, отмена, сброс): вернуть диапазон уровней и собрать все уровни один раз.
inline bool mipsAtEnd(bool lod0Active) { return lod0Active; }

// Текстура, у которой штрих менял диапазон уровней, ещё та же (не удалена и не подменена) - её можно вернуть.
// [tex] - текстура штриха, [current] - текстура слоя сейчас (0 - слоя нет).
inline bool canRestore(unsigned tex, unsigned current) { return tex != 0 && tex == current; }

}  // namespace vt::strokemip
