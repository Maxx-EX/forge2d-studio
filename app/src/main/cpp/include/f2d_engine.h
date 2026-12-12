/* ============================================================
 * Forge2D :: f2d_engine.h
 * Engine facade: owns the active scene, the renderer, the camera,
 * the runtime clock and the frame scheduler.
 * ============================================================ */
#ifndef F2D_ENGINE_H
#define F2D_ENGINE_H

#include "f2d_audio.h"
#include "f2d_math.h"
#include "f2d_physics.h"
#include "f2d_render.h"
#include "f2d_scene.h"
#include "f2d_script.h"

#define F2D_VERSION "3.3.0"
#define F2D_BUILD_CODENAME "Obsidian"

typedef struct {
    float fps;
    int draw_calls;
    int quads;
    int nodes;
    int bodies;
    int particles;
    float frame_ms;
} F2DStats;

int  f2d_engine_init(int w, int h);
void f2d_engine_shutdown(void);
void f2d_engine_resize(int w, int h);
void f2d_engine_frame(float dt);

Scene* f2d_engine_scene(void);
Renderer* f2d_engine_renderer(void);

void f2d_engine_set_playing(bool playing);
bool f2d_engine_playing(void);
void f2d_engine_set_editing(bool editing);
void f2d_engine_set_grid(bool on, float size);
void f2d_engine_set_camera(float x, float y, float zoom);
void f2d_engine_set_cam_target(int node);
int  f2d_engine_selected(void);
void f2d_engine_select(int node);
void f2d_engine_shake(float amp, float dur);
/* 3.2 runtime polish */
void  f2d_engine_set_time_scale(float v);
float f2d_engine_time_scale(void);
void  f2d_engine_set_camera_bounds(float x, float y, float w, float h);
void  f2d_engine_clear_camera_bounds(void);
void  f2d_engine_fade(float dur);
F2DStats f2d_engine_stats(void);
void f2d_engine_set_bg(float r, float g, float b);

/* scene registry for goto_scene() */
void f2d_engine_register_scene(const char* name, const char* json);
void f2d_engine_load_scene_json(const char* json);
char* f2d_engine_save_scene_json(void);
void f2d_engine_restart(void);
void f2d_engine_goto_scene(const char* name);

/* input */
void f2d_engine_set_axis(int idx, float v);
void f2d_engine_action(const char* name, bool down);
void f2d_engine_touch(int phase, float world_x, float world_y);
void f2d_engine_screen_to_world(float sx, float sy, float* wx, float* wy);
void f2d_engine_world_to_screen(float wx, float wy, float* sx, float* sy);

/* script-visible engine state */
float f2d_engine_time(void);
float f2d_engine_cam_x(void);
float f2d_engine_cam_y(void);
float f2d_engine_input_axis(int idx);
bool f2d_engine_input_action(const char* name);
void f2d_engine_set_label(int node, const char* text);
void f2d_engine_log_line(const char* text);

/* audio helper used by the script layer */
int  f2d_engine_sound_by_name(const char* name);
void f2d_engine_play_sound(int id, float vol, bool loop);
void f2d_engine_register_sound(const char* name, int id);

#endif /* F2D_ENGINE_H */