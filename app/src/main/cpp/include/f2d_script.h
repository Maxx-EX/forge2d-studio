/* ============================================================
 * Forge2D :: f2d_script.h
 * ForgeScript (.fgs) — a small tree-walking scripting language so a
 * game can be built end-to-end inside the editor without recompiling.
 * ============================================================ */
#ifndef F2D_SCRIPT_H
#define F2D_SCRIPT_H

#include "f2d_scene.h"

#define F2D_MAX_PROGRAMS 96
#define F2D_MAX_INSTANCES 256

typedef enum {
    EVT_START = 0,
    EVT_UPDATE = 1,
    EVT_COLLIDE = 2,
    EVT_TOUCH = 3
} ScriptEvent;

void f2d_script_init(void);
void f2d_script_shutdown(void);

/* Compiles (or replaces) a named program. Returns program index or -1. */
int f2d_script_compile(const char* name, const char* source);
int f2d_script_find(const char* name);
const char* f2d_script_name(int idx);
const char* f2d_script_error(int idx);

/* Binds a program to a node. Returns instance index or -1. */
int f2d_script_attach(Scene* s, int node, const char* name);
void f2d_script_detach_node(int node);

void f2d_script_update(Scene* s, float dt);
void f2d_script_event(Scene* s, int node, int evt, const char* arg, float a, float b);

#endif /* F2D_SCRIPT_H */