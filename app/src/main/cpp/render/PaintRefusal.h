#pragma once
// 0.6.0: почему GL не открыл штрих или градиент. Раньше paintBegin отвечал только false, и художник видел одно
// «Слой не готов к рисованию» на любую причину (градиент на слое-рисунке так и не понимал, что делать).
// Код передаётся в Kotlin (RenderNative.paintRefusal), сообщение и действие - domain/paint/PaintRefusal.kt.
// Значения кодов - часть контракта с Kotlin: не менять, только добавлять.
// Чистая логика - тест app/src/test/cpp/PaintRefusalTest.cpp.

namespace vt::paintrefusal {

constexpr int kNone = 0;            // штрих открыт
constexpr int kNoTexture = 1;       // текстуры слоя нет в видеопамяти (выгружена, ещё грузится) или размер 0
constexpr int kNoContext = 2;       // GL ещё не готов: нет буфера вершин или шейдеров кисти
constexpr int kNoMemory = 3;        // не хватило видеопамяти на буферы штриха (размер слоя)
constexpr int kNotRenderable = 4;   // текстура слоя не принимает запись (FBO неполный)
constexpr int kBackupFailed = 5;    // копия «до штриха» не сделана (без неё Undo записал бы мусор)
constexpr int kGlError = 6;         // ошибка GL при открытии
constexpr int kReplaced = 7;        // текстура слоя заменена во время штриха (новый рисунок кадра)
constexpr int kCount = 8;

inline bool valid(int code) { return code >= kNone && code < kCount; }
// Причины, которые лечатся повторной загрузкой рисунка слоя в видеопамять.
inline bool needsReload(int code) { return code == kNoTexture || code == kNotRenderable || code == kReplaced; }

}  // namespace vt::paintrefusal
