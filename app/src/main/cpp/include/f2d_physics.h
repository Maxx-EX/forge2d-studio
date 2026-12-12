/* ============================================================
 * Forge2D :: f2d_physics.h
 * Gen-3 impulse-free rigibody-lite solver: swept AABB / circle bodies,
 * tilemap collision, one-way platforms, trigger volumes, contact events.
 * ============================================================ */
#ifndef F2D_PHYSICS_H
#define F2D_PHYSICS_H

#include <stdint.h>

#include "f2d_math.h"
#include "f2d_scene.h"

#define F2D_MAX_CONTACTS 256

void f2d_physics_step(Scene* s, float dt);

int  f2d_physics_contact_count(void);
bool f2d_physics_contact(int i, int* a, int* b);

/* Raycast against all bodies honouring layer masks. Returns node index or -1. */
int f2d_physics_raycast(Scene* s, Vec2 from, Vec2 to, uint32_t mask, Vec2* hit);

/* Count of entities currently overlapping the given node (trigger queries). */
int f2d_physics_overlap_count(Scene* s, int node);

#endif /* F2D_PHYSICS_H */