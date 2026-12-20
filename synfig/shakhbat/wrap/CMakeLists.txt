# Shakhbat: build synfig-core (unchanged sources, small Android patches applied
# by prepare.py) for Android. Mirrors the variables the top-level synfig
# CMakeLists sets, then builds the core library, its modules and the CLI.
cmake_minimum_required(VERSION 3.10)
project(synfig-android C CXX)
set(STUDIO_VERSION_MAJOR 1)
set(STUDIO_VERSION_MINOR 5)
set(STUDIO_VERSION_PATCH 5)
# libxml++ 2.6 headers still use std::auto_ptr
# (the core keeps its own C++11 standard settings)
set(SYNFIG_SRC "" CACHE PATH "synfig source root")
list(APPEND CMAKE_MODULE_PATH "${SYNFIG_SRC}/cmake")
set(SYNFIG_BUILD_ROOT ${CMAKE_BINARY_DIR}/output)
set(CMAKE_ARCHIVE_OUTPUT_DIRECTORY ${SYNFIG_BUILD_ROOT}/lib)
set(CMAKE_LIBRARY_OUTPUT_DIRECTORY ${SYNFIG_BUILD_ROOT}/lib)
set(CMAKE_RUNTIME_OUTPUT_DIRECTORY ${SYNFIG_BUILD_ROOT}/bin)
add_compile_definitions(_LIBCPP_ENABLE_CXX17_REMOVED_AUTO_PTR)
find_package(PkgConfig REQUIRED)
add_subdirectory(${SYNFIG_SRC}/synfig-core/src synfig-core)

# Shakhbat JNI bridge
add_library(shakhbat_synfig SHARED ${CMAKE_CURRENT_LIST_DIR}/../jni/synfig_jni.cpp)
target_link_libraries(shakhbat_synfig PRIVATE libsynfig log)
target_include_directories(shakhbat_synfig PRIVATE ${SYNFIG_SRC}/synfig-core/src ${CMAKE_BINARY_DIR}/synfig-core)
