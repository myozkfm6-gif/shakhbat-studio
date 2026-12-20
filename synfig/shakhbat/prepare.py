#!/usr/bin/env python3
"""Copy synfig sources into a work tree and apply Shakhbat's Android patches.

usage: prepare.py <synfig-upstream> <work-root>
Each patch is an exact text replacement that must apply once; the script
fails loudly when upstream changes so nothing is patched silently.
"""
import hashlib
import shutil
import sys
from pathlib import Path

up, work = Path(sys.argv[1]), Path(sys.argv[2])
dst = work / "synfig-src"
# skip when neither the sources nor these patches changed, so builds stay incremental
h = hashlib.sha256(Path(__file__).read_bytes())
for f in sorted(p for d in ("synfig-core", "cmake") for p in (up / d).rglob("*") if p.is_file()):
    h.update(str(f.relative_to(up)).encode()); h.update(f.read_bytes())
stamp = work / "synfig-src.stamp"
if dst.exists() and stamp.exists() and stamp.read_text() == h.hexdigest():
    print("sources unchanged", dst)
    sys.exit(0)
if dst.exists():
    shutil.rmtree(dst)
dst.mkdir(parents=True)
shutil.copytree(up / "synfig-core", dst / "synfig-core")
shutil.copytree(up / "cmake", dst / "cmake")


def patch(rel, old, new):
    p = dst / rel
    s = p.read_text()
    if s.count(old) != 1:
        sys.exit(f"patch does not apply to {rel}: {old[:60]!r}")
    p.write_text(s.replace(old, new))


# 1. Android: modules ship inside the APK as lib<name>.so. The system loader
#    finds them by bare name, which libltdl cannot do (it only opens files it
#    finds on disk), so open them with dlopen/dlsym there.
patch("synfig-core/src/synfig/module.cpp",
      "#include <ltdl.h>\n",
      "#include <ltdl.h>\n#ifdef __ANDROID__\n#include <dlfcn.h>\n#endif\n")
patch("synfig-core/src/synfig/module.cpp",
      """	lt_dlhandle module;

	if(callback)callback->task(strprintf(_("Attempting to register \\"%s\\""),module_name.c_str()));

	module=lt_dlopenext((std::string("lib")+module_name).c_str());
	if(!module)module=lt_dlopenext(module_name.c_str());
	Type::initialize_all();
""",
      """	lt_dlhandle module;

	if(callback)callback->task(strprintf(_("Attempting to register \\"%s\\""),module_name.c_str()));

#ifdef __ANDROID__
	{
		void* so = dlopen((std::string("lib") + module_name + ".so").c_str(), RTLD_NOW | RTLD_GLOBAL);
		Type::initialize_all();
		if (!so) {
			if(callback)callback->warning(strprintf(_("Unable to find module \\"%s\\" (%s)"), module_name.c_str(), dlerror()));
			return false;
		}
		Module::constructor_type ctor = (Module::constructor_type)dlsym(so, (module_name + "_LTX_new_instance").c_str());
		// layer modules declare MODULE_INVENTORY_BEGIN(libmod_x): the entry point carries the lib prefix
		if (!ctor) ctor = (Module::constructor_type)dlsym(so, ("lib" + module_name + "_LTX_new_instance").c_str());
		if (!ctor) {
			if(callback)callback->error(strprintf(_("Unable to find entrypoint in module \\"%s\\" (%s)"), module_name.c_str(), dlerror()));
			return false;
		}
		Handle m = etl::handle<Module>((*ctor)(callback));
		if (!m) {
			if(callback)callback->error(_("Entrypoint did not return a module."));
			return false;
		}
		Register(m);
		if(callback)callback->task(strprintf(_("Success for \\"%s\\""),module_name.c_str()));
		return true;
	}
#endif
	module=lt_dlopenext((std::string("lib")+module_name).c_str());
	if(!module)module=lt_dlopenext(module_name.c_str());
	Type::initialize_all();
""")
stamp.write_text(h.hexdigest())
print("prepared", dst)
