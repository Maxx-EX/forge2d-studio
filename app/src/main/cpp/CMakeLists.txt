cmake_minimum_required(VERSION 3.22.1)

project(forge2d C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

add_library(forge2d SHARED
        src/f2d_core.c
        src/f2d_json.c
        src/f2d_scene.c
        src/f2d_render.c
        src/f2d_physics.c
        src/f2d_audio.c
        src/f2d_script.c
        src/f2d_engine.c
        src/f2d_editor.c
        src/f2d_jni.c)

target_include_directories(forge2d PRIVATE include)

target_compile_options(forge2d PRIVATE
        -Wall
        -Wextra
        -Wno-unused-parameter
        -Wno-sign-compare
        -O3
        -fno-math-errno
        -fomit-frame-pointer
        -fvisibility=hidden
        -ffunction-sections
        -fdata-sections)

# Java_com_* entry points must stay exported even with -fvisibility=hidden
target_compile_options(forge2d PRIVATE -Wno-incompatible-pointer-types)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)
find_library(GLES_LIB GLESv3)
find_library(AAUDIO_LIB aaudio)

target_link_options(forge2d PRIVATE -Wl,--gc-sections -Wl,--as-needed)

target_link_libraries(forge2d
        ${LOG_LIB}
        ${ANDROID_LIB}
        ${GLES_LIB}
        ${AAUDIO_LIB}
        m)