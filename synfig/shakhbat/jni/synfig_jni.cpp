// Shakhbat <-> synfig-core bridge.
// Opens .sif/.sifz/.sfg documents with synfig's own loader, renders frames with
// synfig's own renderer into an Android bitmap buffer, edits layer parameters,
// saves with synfig's own writer and exports through synfig's registered
// targets (png, gif, png-spritesheet, ...). Nothing here re-implements synfig.
#include <jni.h>
#include <android/log.h>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include <synfig/canvas.h>
#include <synfig/canvasfilenaming.h>
#include <synfig/color/pixelformat.h>
#include <synfig/filesystemnative.h>
#include <synfig/layer.h>
#include <synfig/loadcanvas.h>
#include <synfig/main.h>
#include <synfig/module.h>
#include <synfig/paramdesc.h>
#include <synfig/progresscallback.h>
#include <synfig/renddesc.h>
#include <synfig/savecanvas.h>
#include <synfig/target.h>
#include <synfig/target_scanline.h>
#include <synfig/angle.h>
#include <synfig/base_types.h>
#include <synfig/value.h>
#include <synfig/vector.h>

using namespace synfig;

namespace {

std::mutex g_lock;
synfig::Main* g_main = nullptr;
std::string g_error;

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, "ShakhbatSynfig", __VA_ARGS__)

struct Log : ProgressCallback {
	bool task(const String& s) override { LOGI("task: %s", s.c_str()); return true; }
	bool error(const String& s) override { g_error = s; LOGI("error: %s", s.c_str()); return true; }
	bool warning(const String& s) override { LOGI("warning: %s", s.c_str()); return true; }
	bool amount_complete(int, int) override { return true; }
};
Log g_progress;

struct Doc {
	Canvas::Handle canvas;
	std::vector<Layer::Handle> layers; // root layers, top first
	void refresh() {
		layers.clear();
		for (auto it = canvas->begin(); it != canvas->end(); ++it) layers.push_back(*it);
	}
};

// Renders one frame of a canvas into straight-alpha RGBA rows.
class MemoryTarget : public Target_Scanline {
public:
	std::vector<Color> rows;
	std::vector<unsigned char>* out = nullptr;
	int w = 0, h = 0;
	bool set_rend_desc(RendDesc* d) override { desc = *d; w = desc.get_w(); h = desc.get_h(); return true; }
	bool start_frame(ProgressCallback*) override { rows.assign((size_t)w, Color()); out->assign((size_t)w * h * 4, 0); return true; }
	void end_frame() override {}
	int line = 0;
	Color* start_scanline(int y) override { line = y; return rows.data(); }
	bool end_scanline() override {
		color_to_pixelformat(out->data() + (size_t)line * w * 4, rows.data(), PF_RGB | PF_A, nullptr, w);
		return true;
	}
};

std::string jstr(JNIEnv* e, jstring s) {
	if (!s) return {};
	const char* c = e->GetStringUTFChars(s, nullptr);
	std::string r(c);
	e->ReleaseStringUTFChars(s, c);
	return r;
}

Doc* doc(jlong h) { return reinterpret_cast<Doc*>(h); }

Layer::Handle layer_at(jlong h, jint i) {
	Doc* d = doc(h);
	if (!d || i < 0 || i >= (jint)d->layers.size()) return nullptr;
	return d->layers[i];
}

// param kinds exposed to the editor
enum Kind { K_OTHER = 0, K_REAL, K_BOOL, K_INT, K_COLOR, K_ANGLE, K_VECTOR };

int kind_of(const ValueBase& v) {
	const Type& t = v.get_type();
	if (t == type_real) return K_REAL;
	if (t == type_bool) return K_BOOL;
	if (t == type_integer) return K_INT;
	if (t == type_color) return K_COLOR;
	if (t == type_angle) return K_ANGLE;
	if (t == type_vector) return K_VECTOR;
	return K_OTHER;
}

std::vector<ParamDesc> params_of(const Layer::Handle& l) {
	std::vector<ParamDesc> r;
	for (const auto& p : l->get_param_vocab()) if (!p.get_hidden()) r.push_back(p);
	return r;
}

} // namespace

extern "C" {

#define FN(name) JNICALL Java_com_shakhbat_synfig_SynfigNative_##name

JNIEXPORT jstring FN(init)(JNIEnv* e, jclass, jstring moduleList, jstring root) {
	std::lock_guard<std::mutex> g(g_lock);
	if (g_main) return e->NewStringUTF("");
	setenv("SYNFIG_MODULE_LIST", jstr(e, moduleList).c_str(), 1);
	try {
		g_main = new synfig::Main(jstr(e, root), &g_progress);
	} catch (std::exception& x) {
		return e->NewStringUTF(x.what());
	} catch (...) {
		return e->NewStringUTF("synfig init failed");
	}
	return e->NewStringUTF("");
}

JNIEXPORT jstring FN(lastError)(JNIEnv* e, jclass) { return e->NewStringUTF(g_error.c_str()); }

JNIEXPORT jint FN(moduleCount)(JNIEnv*, jclass) { return (jint)Module::book().size(); }

JNIEXPORT jstring FN(targets)(JNIEnv* e, jclass) {
	std::string r;
	for (const auto& t : Target::book()) { if (!r.empty()) r += ","; r += t.first; }
	return e->NewStringUTF(r.c_str());
}

JNIEXPORT jlong FN(open)(JNIEnv* e, jclass, jstring path) {
	std::lock_guard<std::mutex> g(g_lock);
	g_error.clear();
	std::string p = jstr(e, path);
	try {
		FileSystem::Handle fs = CanvasFileNaming::make_filesystem(p);
		if (!fs) { g_error = "cannot open container " + p; return 0; }
		LoadingIssues issues;
		Canvas::Handle c = open_canvas_as(fs->get_identifier(CanvasFileNaming::project_file(p)), p, issues);
		if (!c) { g_error = issues.errors; if (g_error.empty()) g_error = "load failed"; return 0; }
		Doc* d = new Doc();
		d->canvas = c;
		d->refresh();
		return reinterpret_cast<jlong>(d);
	} catch (std::exception& x) {
		g_error = x.what();
	} catch (...) {
		g_error = "load failed";
	}
	return 0;
}

JNIEXPORT void FN(free)(JNIEnv*, jclass, jlong h) {
	std::lock_guard<std::mutex> g(g_lock);
	delete doc(h);
}

// [w, h, fps, begin, end, layers]
JNIEXPORT jdoubleArray FN(info)(JNIEnv* e, jclass, jlong h) {
	Doc* d = doc(h);
	const RendDesc& r = d->canvas->rend_desc();
	double v[6] = { (double)r.get_w(), (double)r.get_h(), (double)r.get_frame_rate(),
		(double)r.get_time_start(), (double)r.get_time_end(), (double)d->layers.size() };
	jdoubleArray a = e->NewDoubleArray(6);
	e->SetDoubleArrayRegion(a, 0, 6, v);
	return a;
}

JNIEXPORT jstring FN(layerName)(JNIEnv* e, jclass, jlong h, jint i) {
	Layer::Handle l = layer_at(h, i);
	return e->NewStringUTF(l ? l->get_non_empty_description().c_str() : "");
}

JNIEXPORT jstring FN(layerType)(JNIEnv* e, jclass, jlong h, jint i) {
	Layer::Handle l = layer_at(h, i);
	return e->NewStringUTF(l ? l->get_name().c_str() : "");
}

JNIEXPORT jboolean FN(layerActive)(JNIEnv*, jclass, jlong h, jint i) {
	Layer::Handle l = layer_at(h, i);
	return l && l->active();
}

JNIEXPORT void FN(setLayerActive)(JNIEnv*, jclass, jlong h, jint i, jboolean on) {
	std::lock_guard<std::mutex> g(g_lock);
	Layer::Handle l = layer_at(h, i);
	if (l) l->set_active(on);
}

JNIEXPORT jint FN(paramCount)(JNIEnv*, jclass, jlong h, jint i) {
	Layer::Handle l = layer_at(h, i);
	return l ? (jint)params_of(l).size() : 0;
}

JNIEXPORT jstring FN(paramName)(JNIEnv* e, jclass, jlong h, jint i, jint p) {
	Layer::Handle l = layer_at(h, i);
	auto ps = params_of(l);
	return e->NewStringUTF(p >= 0 && p < (jint)ps.size() ? ps[p].get_name().c_str() : "");
}

JNIEXPORT jstring FN(paramLabel)(JNIEnv* e, jclass, jlong h, jint i, jint p) {
	Layer::Handle l = layer_at(h, i);
	auto ps = params_of(l);
	return e->NewStringUTF(p >= 0 && p < (jint)ps.size() ? ps[p].get_local_name().c_str() : "");
}

// [kind, animated, a, b, c, d]
JNIEXPORT jdoubleArray FN(paramGet)(JNIEnv* e, jclass, jlong h, jint i, jint p) {
	std::lock_guard<std::mutex> g(g_lock);
	double v[6] = {0, 0, 0, 0, 0, 0};
	Layer::Handle l = layer_at(h, i);
	auto ps = l ? params_of(l) : std::vector<ParamDesc>();
	if (p >= 0 && p < (jint)ps.size()) {
		const String name = ps[p].get_name();
		ValueBase val = l->get_param(name);
		v[0] = kind_of(val);
		v[1] = l->dynamic_param_list().count(name) ? 1 : 0;
		switch ((int)v[0]) {
		case K_REAL: v[2] = val.get(Real()); break;
		case K_BOOL: v[2] = val.get(bool()) ? 1 : 0; break;
		case K_INT: v[2] = val.get(int()); break;
		case K_ANGLE: v[2] = Angle::deg(val.get(Angle())).get(); break;
		case K_VECTOR: { Vector x = val.get(Vector()); v[2] = x[0]; v[3] = x[1]; break; }
		case K_COLOR: { Color c = val.get(Color()); v[2] = c.get_r(); v[3] = c.get_g(); v[4] = c.get_b(); v[5] = c.get_a(); break; }
		}
	}
	jdoubleArray a = e->NewDoubleArray(6);
	e->SetDoubleArrayRegion(a, 0, 6, v);
	return a;
}

JNIEXPORT jboolean FN(paramSet)(JNIEnv* e, jclass, jlong h, jint i, jint p, jdoubleArray in) {
	std::lock_guard<std::mutex> g(g_lock);
	Layer::Handle l = layer_at(h, i);
	if (!l) return false;
	auto ps = params_of(l);
	if (p < 0 || p >= (jint)ps.size()) return false;
	const String name = ps[p].get_name();
	if (l->dynamic_param_list().count(name)) return false; // animated: edit keyframes in the studio
	double v[4] = {0, 0, 0, 0};
	e->GetDoubleArrayRegion(in, 0, std::min<jsize>(4, e->GetArrayLength(in)), v);
	ValueBase cur = l->get_param(name);
	ValueBase nv;
	switch (kind_of(cur)) {
	case K_REAL: nv = ValueBase(Real(v[0])); break;
	case K_BOOL: nv = ValueBase(v[0] != 0); break;
	case K_INT: nv = ValueBase(int(v[0])); break;
	case K_ANGLE: nv = ValueBase(Angle::deg(v[0])); break;
	case K_VECTOR: nv = ValueBase(Vector(v[0], v[1])); break;
	case K_COLOR: nv = ValueBase(Color(v[0], v[1], v[2], v[3])); break;
	default: return false;
	}
	nv.copy_properties_of(cur);
	bool ok = l->set_param(name, nv);
	if (ok) l->changed();
	return ok;
}

JNIEXPORT jboolean FN(render)(JNIEnv* e, jclass, jlong h, jdouble time, jobject buf, jint w, jint hh) {
	std::lock_guard<std::mutex> g(g_lock);
	Doc* d = doc(h);
	auto* dst = static_cast<unsigned char*>(e->GetDirectBufferAddress(buf));
	if (!d || !dst || w <= 0 || hh <= 0) return false;
	try {
		std::vector<unsigned char> px;
		etl::handle<MemoryTarget> t(new MemoryTarget());
		t->out = &px;
		RendDesc r = d->canvas->rend_desc();
		r.set_flags(RendDesc::PX_ASPECT | RendDesc::IM_SPAN);
		r.set_wh(w, hh);
		r.set_time(Time(time));
		t->set_canvas(d->canvas);
		t->set_rend_desc(&r);
		t->set_quality(4);
		if (!t->render(nullptr)) { g_error = "render failed"; return false; }
		// straight alpha RGBA -> premultiplied RGBA for ARGB_8888 bitmaps
		const size_t n = (size_t)w * hh;
		// never read or write past either buffer, whatever the target produced
		if (px.size() < n * 4 || e->GetDirectBufferCapacity(buf) < (jlong)(n * 4)) { g_error = "render produced a short frame"; return false; }
		for (size_t k = 0; k < n; ++k) {
			const unsigned a = px[k * 4 + 3];
			dst[k * 4 + 0] = (unsigned char)(px[k * 4 + 0] * a / 255);
			dst[k * 4 + 1] = (unsigned char)(px[k * 4 + 1] * a / 255);
			dst[k * 4 + 2] = (unsigned char)(px[k * 4 + 2] * a / 255);
			dst[k * 4 + 3] = (unsigned char)a;
		}
		return true;
	} catch (std::exception& x) {
		g_error = x.what();
	} catch (...) {
		g_error = "render failed";
	}
	return false;
}

JNIEXPORT jboolean FN(save)(JNIEnv* e, jclass, jlong h, jstring path) {
	std::lock_guard<std::mutex> g(g_lock);
	Doc* d = doc(h);
	std::string p = jstr(e, path);
	try {
		return save_canvas(FileSystemNative::instance()->get_identifier(p), d->canvas);
	} catch (std::exception& x) {
		g_error = x.what();
	}
	return false;
}

// Export the whole animation (or one frame when single) with a synfig target.
JNIEXPORT jboolean FN(exportTo)(JNIEnv* e, jclass, jlong h, jstring target, jstring path, jint w, jint hh, jboolean single, jdouble time) {
	std::lock_guard<std::mutex> g(g_lock);
	Doc* d = doc(h);
	g_error.clear();
	try {
		TargetParam params;
		Target::Handle t = Target::create(jstr(e, target), filesystem::Path(jstr(e, path)), params);
		if (!t) { g_error = "unknown target"; return false; }
		RendDesc r = d->canvas->rend_desc();
		r.set_flags(RendDesc::PX_ASPECT | RendDesc::IM_SPAN);
		if (w > 0 && hh > 0) r.set_wh(w, hh);
		if (single) r.set_time(Time(time));
		t->set_canvas(d->canvas);
		if (!t->set_rend_desc(&r)) { g_error = "target refused the size"; return false; }
		t->set_quality(3);
		return t->render(&g_progress);
	} catch (std::exception& x) {
		g_error = x.what();
	} catch (...) {
		g_error = "export failed";
	}
	return false;
}

} // extern "C"
