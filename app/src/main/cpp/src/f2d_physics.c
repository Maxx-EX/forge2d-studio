/* ============================================================
 * Forge2D :: f2d_physics.c
 * ============================================================ */
#include "f2d_physics.h"

#include <stdlib.h>
#include <string.h>

typedef struct { int a, b; } Contact;

static Contact g_contacts[F2D_MAX_CONTACTS];
static int g_contact_count = 0;

int f2d_physics_contact_count(void) { return g_contact_count; }

bool f2d_physics_contact(int i, int* a, int* b) {
    if (i < 0 || i >= g_contact_count) return false;
    if (a) *a = g_contacts[i].a;
    if (b) *b = g_contacts[i].b;
    return true;
}

static void add_contact(int a, int b) {
    for (int i = 0; i < g_contact_count; i++) {
        if ((g_contacts[i].a == a && g_contacts[i].b == b) ||
            (g_contacts[i].a == b && g_contacts[i].b == a)) {
            return;
        }
    }
    if (g_contact_count < F2D_MAX_CONTACTS) {
        g_contacts[g_contact_count].a = a;
        g_contacts[g_contact_count].b = b;
        g_contact_count++;
    }
}

/* body AABB in world space (axis aligned approximation of rotated boxes) */
static Rect body_rect(Scene* s, int idx) {
    Node* n = &s->nodes[idx];
    Vec2 c = f2d_node_world_pos(s, idx);
    float hw = n->body.half.x * f2d_absf(n->scale.x);
    float hh = n->body.half.y * f2d_absf(n->scale.y);
    if (n->body.shape == SHAPE_CIRCLE) {
        float r = n->body.half.x * f2d_absf(n->scale.x);
        hw = hh = r;
    }
    return (Rect){c.x - hw, c.y - hh, hw * 2, hh * 2};
}

static int g_ground_report[F2D_MAX_NODES];

void f2d_physics_step(Scene* s, float dt) {
    if (dt > 0.05f) dt = 0.05f;
    g_contact_count = 0;
    for (int i = 0; i < F2D_MAX_NODES; i++) g_ground_report[i] = 0;

    /* 1. integrate dynamic bodies */
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* n = &s->nodes[i];
        if (!n->alive || !n->has_body) continue;
        if (n->body.type != BODY_TYPE_DYNAMIC) continue;
        n->body.vel.x += s->gravity.x * n->body.gravity * dt;
        n->body.vel.y += s->gravity.y * n->body.gravity * dt;
        /* clamp terminal velocity so nothing tunnels */
        float vmax = 2400.0f;
        n->body.vel.x = f2d_clampf(n->body.vel.x, -vmax, vmax);
        n->body.vel.y = f2d_clampf(n->body.vel.y, -vmax, vmax);
        n->pos.x += n->body.vel.x * dt;
        n->pos.y += n->body.vel.y * dt;
        n->body.grounded = false;
    }

    /* 2. dynamic vs static / dynamic / trigger */
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* a = &s->nodes[i];
        if (!a->alive || !a->has_body) continue;
        if (a->body.type != BODY_TYPE_DYNAMIC) continue;
        for (int j = 0; j < F2D_MAX_NODES; j++) {
            if (i == j) continue;
            Node* b = &s->nodes[j];
            if (!b->alive || !b->has_body) continue;
            if (b->body.type == BODY_TYPE_NONE) continue;
            if ((a->body.mask & b->body.layer) == 0) continue;
            if ((b->body.mask & a->body.layer) == 0) continue;

            Rect ra = body_rect(s, i);
            Rect rb = body_rect(s, j);
            if (!rect_overlap(ra, rb)) continue;

            if (b->body.type == BODY_TYPE_TRIGGER) {
                add_contact(i, j);
                continue;
            }
            /* one-way platform: only when falling and previously above */
            if (b->body.one_way) {
                float aBottom = ra.y + ra.h;
                float bTop = rb.y;
                if (a->body.vel.y < 0) continue;
                if (aBottom - bTop > 12.0f) continue;
            }

            float dx1 = (rb.x + rb.w) - ra.x;       /* push right */
            float dx2 = (ra.x + ra.w) - rb.x;       /* push left */
            float dy1 = (rb.y + rb.h) - ra.y;       /* push down */
            float dy2 = (ra.y + ra.h) - rb.y;       /* push up */
            float mx = dx1 < dx2 ? dx1 : dx2;
            float my = dy1 < dy2 ? dy1 : dy2;

            if (my <= mx) {
                if (dy2 < dy1) {
                    a->pos.y -= my;
                    if (a->body.vel.y > 0) {
                        a->body.vel.y = -a->body.vel.y * a->body.restitution;
                        if (f2d_absf(a->body.vel.y) < 12.0f) a->body.vel.y = 0;
                    }
                    a->body.grounded = true;
                    g_ground_report[i] = 1;
                } else {
                    a->pos.y += my;
                    if (a->body.vel.y < 0) a->body.vel.y = -a->body.vel.y * a->body.restitution;
                }
                /* friction along x on ground */
                a->body.vel.x *= (1.0f - f2d_clampf(a->body.friction, 0, 1));
            } else {
                if (dx2 < dx1) {
                    a->pos.x -= mx;
                    if (a->body.vel.x > 0) a->body.vel.x = -a->body.vel.x * a->body.restitution;
                } else {
                    a->pos.x += mx;
                    if (a->body.vel.x < 0) a->body.vel.x = -a->body.vel.x * a->body.restitution;
                }
            }
            if (b->body.type == BODY_TYPE_DYNAMIC) {
                /* simple momentum transfer for dynamic-dynamic */
                Vec2 avg = v2((a->body.vel.x + b->body.vel.x) * 0.5f,
                              (a->body.vel.y + b->body.vel.y) * 0.5f);
                a->body.vel = v2(avg.x * 0.5f + a->body.vel.x * 0.5f,
                                 avg.y * 0.5f + a->body.vel.y * 0.5f);
            }
            add_contact(i, j);
        }
    }

    /* 3. static-vs-static triggers (puzzle zones, doors) */
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* a = &s->nodes[i];
        if (!a->alive || !a->has_body) continue;
        if (a->body.type != BODY_TYPE_TRIGGER) continue;
        for (int j = 0; j < F2D_MAX_NODES; j++) {
            if (i == j) continue;
            Node* b = &s->nodes[j];
            if (!b->alive || !b->has_body) continue;
            if (b->body.type != BODY_TYPE_DYNAMIC) continue;
            if ((a->body.mask & b->body.layer) == 0) continue;
            if (rect_overlap(body_rect(s, i), body_rect(s, j))) add_contact(i, j);
        }
    }

    /* 4. dynamic bodies vs tilemaps */
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* a = &s->nodes[i];
        if (!a->alive || !a->has_body || a->body.type != BODY_TYPE_DYNAMIC) continue;
        for (int t = 0; t < F2D_MAX_NODES; t++) {
            Node* tm = &s->nodes[t];
            if (!tm->alive || tm->kind != NODE_TILEMAP) continue;
            if (!tm->tm.data || tm->tm.cols <= 0) continue;
            Mat3 m = f2d_node_world_matrix(s, t);
            /* axis aligned tilemaps only (rotation ignored) */
            float tile = tm->tm.tile;
            Rect ar = body_rect(s, i);
            int c0 = (int)floorf((ar.x - m.m[4]) / tile);
            int c1 = (int)floorf((ar.x + ar.w - m.m[4]) / tile);
            int r0 = (int)floorf((ar.y - m.m[5]) / tile);
            int r1 = (int)floorf((ar.y + ar.h - m.m[5]) / tile);
            if (c0 < 0) c0 = 0;
            if (r0 < 0) r0 = 0;
            if (c1 >= tm->tm.cols) c1 = tm->tm.cols - 1;
            if (r1 >= tm->tm.rows) r1 = tm->tm.rows - 1;
            for (int rr = r0; rr <= r1; rr++) {
                for (int cc = c0; cc <= c1; cc++) {
                    int ti = tm->tm.data[rr * tm->tm.cols + cc];
                    if (ti == 0) continue;
                    Rect tr = {m.m[4] + cc * tile, m.m[5] + rr * tile, tile, tile};
                    Rect br = body_rect(s, i);
                    if (!rect_overlap(br, tr)) continue;
                    float dx1 = (tr.x + tr.w) - br.x;
                    float dx2 = (br.x + br.w) - tr.x;
                    float dy1 = (tr.y + tr.h) - br.y;
                    float dy2 = (br.y + br.h) - tr.y;
                    float mx = dx1 < dx2 ? dx1 : dx2;
                    float my = dy1 < dy2 ? dy1 : dy2;
                    if (my <= mx) {
                        if (dy2 < dy1) {
                            a->pos.y -= my;
                            if (a->body.vel.y > 0) a->body.vel.y = 0;
                            a->body.grounded = true;
                            g_ground_report[i] = 1;
                        } else {
                            a->pos.y += my;
                            if (a->body.vel.y < 0) a->body.vel.y = 0;
                        }
                        a->body.vel.x *= (1.0f - f2d_clampf(a->body.friction, 0, 1));
                    } else {
                        if (dx2 < dx1) {
                            a->pos.x -= mx;
                            if (a->body.vel.x > 0) a->body.vel.x = 0;
                        } else {
                            a->pos.x += mx;
                            if (a->body.vel.x < 0) a->body.vel.x = 0;
                        }
                    }
                    add_contact(i, t);
                }
            }
        }
    }

    for (int i = 0; i < F2D_MAX_NODES; i++) {
        if (s->nodes[i].alive && s->nodes[i].has_body && g_ground_report[i]) {
            s->nodes[i].body.grounded = true;
        }
    }
}

static bool ray_vs_rect(Vec2 from, Vec2 dir, float len, Rect r, float* out_t) {
    float tmin = 0.0f, tmax = len;
    float d[2] = {dir.x, dir.y};
    float f[2] = {from.x, from.y};
    float lo[2] = {r.x, r.y};
    float hi[2] = {r.x + r.w, r.y + r.h};
    for (int i = 0; i < 2; i++) {
        if (f2d_absf(d[i]) < 1e-6f) {
            if (f[i] < lo[i] || f[i] > hi[i]) return false;
        } else {
            float t1 = (lo[i] - f[i]) / d[i];
            float t2 = (hi[i] - f[i]) / d[i];
            if (t1 > t2) { float tmp = t1; t1 = t2; t2 = tmp; }
            if (t1 > tmin) tmin = t1;
            if (t2 < tmax) tmax = t2;
            if (tmin > tmax) return false;
        }
    }
    *out_t = tmin;
    return true;
}

int f2d_physics_raycast(Scene* s, Vec2 from, Vec2 to, uint32_t mask, Vec2* hit) {
    Vec2 d = v2_sub(to, from);
    float len = v2_len(d);
    if (len < 1e-5f) return -1;
    Vec2 dir = v2(d.x / len, d.y / len);
    int best = -1;
    float best_t = len;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* n = &s->nodes[i];
        if (!n->alive || !n->has_body) continue;
        if ((n->body.layer & mask) == 0) continue;
        Rect r = body_rect(s, i);
        float t;
        if (ray_vs_rect(from, dir, len, r, &t) && t <= best_t) {
            best_t = t;
            best = i;
        }
    }
    if (best >= 0 && hit) *hit = v2(from.x + dir.x * best_t, from.y + dir.y * best_t);
    return best;
}

int f2d_physics_overlap_count(Scene* s, int node) {
    if (node < 0 || !s->nodes[node].alive || !s->nodes[node].has_body) return 0;
    Rect a = body_rect(s, node);
    int count = 0;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        if (i == node) continue;
        if (!s->nodes[i].alive || !s->nodes[i].has_body) continue;
        if (rect_overlap(a, body_rect(s, i))) count++;
    }
    return count;
}