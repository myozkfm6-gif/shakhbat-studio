#pragma once
#include <cstdint>

// 0.7.9: общий VBO/IBO сеток (meshVbo_/meshIbo_) перезаливался glBufferData на КАЖДОЙ отрисовке слоя-сетки - и при
// панорамировании/масштабе холста, и при повторах кадра, пока догружаются текстуры (экспорт: до 500 повторов), хотя
// сетка не менялась. Теперь заливка пропускается, если в буфере уже лежит ровно эта сетка:
// - ключ - адрес геометрии в meshes_ И поколение setMeshes (адрес после clear() может достаться новой сетке);
// - сброс: каждый setMeshes (новое поколение), новый GL-контекст и release() (буфер прошлого контекста недействителен);
// - привязки буферов (GL_ARRAY_BUFFER, IBO в VAO) ставятся как раньше - меняется только число заливок.
namespace vt::meshupload {

struct Slot {
    const void* mesh = nullptr;
    uint64_t gen = 0;
    bool valid = false;
};

// Нужно ли заливать сетку [mesh] поколения [gen]; при true слот запоминает её (вызывающий обязан залить).
inline bool needsUpload(Slot& s, const void* mesh, uint64_t gen) {
    if (s.valid && s.mesh == mesh && s.gen == gen) return false;
    s.mesh = mesh;
    s.gen = gen;
    s.valid = mesh != nullptr;
    return true;
}

inline void invalidate(Slot& s) { s = Slot{}; }

}  // namespace vt::meshupload
