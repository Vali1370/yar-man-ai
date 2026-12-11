cmake_minimum_required(VERSION 3.22.1)
project(dubfa_whisper_jni LANGUAGES C CXX)

if(NOT DEFINED WHISPER_ROOT OR NOT EXISTS "${WHISPER_ROOT}/CMakeLists.txt")
    message(FATAL_ERROR "WHISPER_ROOT must point to the pinned whisper.cpp checkout")
endif()

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(WHISPER_CURL OFF CACHE BOOL "" FORCE)
set(WHISPER_SDL2 OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
set(GGML_CUDA OFF CACHE BOOL "" FORCE)
set(GGML_METAL OFF CACHE BOOL "" FORCE)
set(GGML_BLAS OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
add_subdirectory("${WHISPER_ROOT}" "${CMAKE_BINARY_DIR}/whisper" EXCLUDE_FROM_ALL)

# Keep the native inference engine optimized even in the installable debug APK.
# AGP's Debug build type otherwise leaves whisper.cpp / ggml on unoptimized code,
# which can make tiny-model inference dramatically slower on mobile CPUs.
foreach(native_target whisper ggml ggml-base ggml-cpu)
    if(TARGET ${native_target})
        target_compile_options(${native_target} PRIVATE -O3)
    endif()
endforeach()

add_library(dubfa_whisper SHARED whisper_jni.cpp)
target_compile_features(dubfa_whisper PRIVATE cxx_std_17)
target_compile_options(dubfa_whisper PRIVATE -O3 -fvisibility=hidden)
target_include_directories(dubfa_whisper PRIVATE "${WHISPER_ROOT}/include")
find_library(log-lib log)
find_library(android-lib android)
target_link_libraries(dubfa_whisper PRIVATE whisper ${log-lib} ${android-lib})
