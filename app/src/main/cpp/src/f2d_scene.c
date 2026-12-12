/* ============================================================
 * Forge2D :: f2d_scene.c
 * Scene graph, component storage, tweening, particles, serialization.
 * ============================================================ */
#include "f2d_scene.h"

#include <stdio.h>

#include "f2d_json.h"
#include "f2d_render.h"

/* provided by f2d_script.c (kept as extern to avoid a header cycle) */
extern const char* f2d_script_name(int idx);
extern int f2d_script_attach(Scene* s, int node, const char* name);

/* ============================================================
 * lifecycle
 * ============================================================ */
void f2d_scene_init(Scene* s) {
    memset(s, 0, sizeof(Scene));
    snprintf(s->name, sizeof(s->name), "Scene");
    s->bg = rgba(0.05f, 0.06f, 0.09f, 1.0f);
    s->gravity = v2(0, 0);
    s->next_id = 1;
    s->simulate = false;
    for (int i = 0; i < F2D_MAX_NODES; i++) s->nodes[i].parent = -1;
}

void f2d_tilemap_free(Tilemap* t) {
    if (t->data) free(t->data);
    t->data = NULL;
    t->cap = 0;
    t->cols = t->rows = 0;
}

void f2d_tilemap_resize(Tilemap* t, int cols, int rows) {
    if (cols < 0) cols = 0;
    if (rows < 0) rows = 0;
    int need = cols * rows;
    if (need > t->cap) {
        free(t->data);
        t->data = (uint8_t*)calloc((size_t)need, 1);
        t->cap = need;
    } else {
        memset(t->data, 0, (size_t)t->cap);
    }
    t->cols = cols;
    t->rows = rows;
}

void f2d_scene_clear(Scene* s) {
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        if (s->nodes[i].alive) {
            f2d_tilemap_free(&s->nodes[i].tm);
            s->nodes[i].alive = false;
        }
    }
    s->count = 0;
    memset(s->particles, 0, sizeof(s->particles));
    memset(s->tweens, 0, sizeof(s->tweens));
    s->particle_cursor = 0;
}

/* ============================================================
 * node management
 * ============================================================ */
static int alloc_node(Scene* s) {
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        if (!s->nodes[i].alive) {
            Node* n = &s->nodes[i];
            f2d_tilemap_free(&n->tm);
            memset(n, 0, sizeof(Node));
            n->alive = true;
            n->parent = -1;
            n->first_child = -1;
            n->next_sibling = -1;
            n->pos = v2(0, 0);
            n->scale = v2(1, 1);
            n->rot = 0;
            n->size = v2(64, 64);
            n->anchor = v2(0.5f, 0.5f);
            n->tint = rgba(1, 1, 1, 1);
            n->visible = true;
            n->z = 0;
            n->kind = NODE_EMPTY;
            n->uv = (Rect){0, 0, 1, 1};
            n->anim.frame_count = 1;
            n->anim.fps = 8;
            n->anim.loop = true;
            n->anim.dir = 1;
            n->font_scale = 1.0f;
            n->script = -1;
            n->tex = -1;
            n->font_tex = -1;
            n->tm.tex = -1;
            n->tm.set_cols = 8;
            n->tm.set_rows = 8;
            n->tm.tile = 16;
            n->em.life = 1.0f;
            n->em.rate = 12;
            n->em.speed_min = 20;
            n->em.speed_max = 60;
            n->em.spread = 360;
            n->em.size_min = 2;
            n->em.size_max = 5;
            n->em.c0 = rgba(1, 0.85f, 0.4f, 1);
            n->em.c1 = rgba(1, 0.2f, 0.1f, 0);
            n->em.gravity = v2(0, 0);
            n->body.type = BODY_TYPE_STATIC;
            n->body.shape = SHAPE_BOX;
            n->body.restitution = 0.0f;
            n->body.friction = 0.2f;
            n->body.gravity = 1.0f;
            n->body.layer = 1;
            n->body.mask = 0xFFFF;
            s->count++;
            return i;
        }
    }
    f2d_log(F2D_LOG_ERROR, "scene: node capacity (%d) exhausted", F2D_MAX_NODES);
    return -1;
}

int f2d_node_add(Scene* s, const char* name, float x, float y) {
    int idx = alloc_node(s);
    if (idx < 0) return -1;
    Node* n = &s->nodes[idx];
    snprintf(n->name, sizeof(n->name), "%s", name && name[0] ? name : "Node");
    n->pos = v2(x, y);
    n->body.half = v2(n->size.x * 0.5f, n->size.y * 0.5f);
    s->next_id++;
    return idx;
}

static void unlink_from_parent(Scene* s, int child) {
    int p = s->nodes[child].parent;
    if (p < 0) return;
    Node* pn = &s->nodes[p];
    if (pn->first_child == child) {
        pn->first_child = s->nodes[child].next_sibling;
    } else {
        int c = pn->first_child;
        while (c >= 0) {
            if (s->nodes[c].next_sibling == child) {
                s->nodes[c].next_sibling = s->nodes[child].next_sibling;
                break;
            }
            c = s->nodes[c].next_sibling;
        }
    }
    s->nodes[child].parent = -1;
    s->nodes[child].next_sibling = -1;
}

void f2d_node_set_parent(Scene* s, int child, int parent) {
    if (child < 0 || child >= F2D_MAX_NODES || !s->nodes[child].alive) return;
    if (parent == child) return;
    /* prevent cycles: walk up from parent */
    int w = parent;
    int guard = 0;
    while (w >= 0 && guard++ < F2D_MAX_NODES) {
        if (w == child) return;
        w = s->nodes[w].parent;
    }
    unlink_from_parent(s, child);
    if (parent < 0 || parent >= F2D_MAX_NODES || !s->nodes[parent].alive) return;
    s->nodes[child].parent = parent;
    s->nodes[child].next_sibling = s->nodes[parent].first_child;
    s->nodes[parent].first_child = child;
}

void f2d_node_remove(Scene* s, int idx) {
    if (idx < 0 || idx >= F2D_MAX_NODES || !s->nodes[idx].alive) return;
    /* children first */
    int c = s->nodes[idx].first_child;
    while (c >= 0) {
        int next = s->nodes[c].next_sibling;
        f2d_node_remove(s, c);
        c = next;
    }
    unlink_from_parent(s, idx);
    /* kill pending tweens */
    for (int i = 0; i < F2D_MAX_TWEENS; i++) {
        if (s->tweens[i].alive && s->tweens[i].node == idx) s->tweens[i].alive = false;
    }
    f2d_tilemap_free(&s->nodes[idx].tm);
    s->nodes[idx].alive = false;
    if (s->count > 0) s->count--;
}

int f2d_node_find(Scene* s, const char* name) {
    if (!name) return -1;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        if (s->nodes[i].alive && strcmp(s->nodes[i].name, name) == 0) return i;
    }
    return -1;
}

int f2d_node_find_tag(Scene* s, const char* tag, int start) {
    if (!tag) return -1;
    for (int i = start + 1; i < F2D_MAX_NODES; i++) {
        if (s->nodes[i].alive && strcmp(s->nodes[i].tag, tag) == 0) return i;
    }
    return -1;
}

Mat3 f2d_node_world_matrix(Scene* s, int idx) {
    Mat3 out = mat3_identity();
    int chain[32];
    int depth = 0;
    int cur = idx;
    while (cur >= 0 && depth < 32) {
        chain[depth++] = cur;
        cur = s->nodes[cur].parent;
    }
    for (int i = depth - 1; i >= 0; i--) {
        Node* n = &s->nodes[chain[i]];
        float c = cosf(n->rot), sn = sinf(n->rot);
        Mat3 m;
        m.m[0] = c * n->scale.x;
        m.m[1] = sn * n->scale.x;
        m.m[2] = -sn * n->scale.y;
        m.m[3] = c * n->scale.y;
        Vec2 off = v2(-n->anchor.x * n->size.x, -n->anchor.y * n->size.y);
        m.m[4] = n->pos.x + (m.m[0] * off.x + m.m[2] * off.y);
        m.m[5] = n->pos.y + (m.m[1] * off.x + m.m[3] * off.y);
        out = mat3_mul(out, m);
    }
    return out;
}

Vec2 f2d_node_world_pos(Scene* s, int idx) {
    Mat3 m = f2d_node_world_matrix(s, idx);
    Vec2 center = v2(s->nodes[idx].size.x * 0.5f, s->nodes[idx].size.y * 0.5f);
    return mat3_apply(m, center);
}

Rect f2d_node_world_rect(Scene* s, int idx) {
    Mat3 m = f2d_node_world_matrix(s, idx);
    Node* n = &s->nodes[idx];
    Vec2 pts[4];
    pts[0] = mat3_apply(m, v2(0, 0));
    pts[1] = mat3_apply(m, v2(n->size.x, 0));
    pts[2] = mat3_apply(m, v2(n->size.x, n->size.y));
    pts[3] = mat3_apply(m, v2(0, n->size.y));
    float minx = pts[0].x, maxx = pts[0].x, miny = pts[0].y, maxy = pts[0].y;
    for (int i = 1; i < 4; i++) {
        if (pts[i].x < minx) minx = pts[i].x;
        if (pts[i].x > maxx) maxx = pts[i].x;
        if (pts[i].y < miny) miny = pts[i].y;
        if (pts[i].y > maxy) maxy = pts[i].y;
    }
    return (Rect){minx, miny, maxx - minx, maxy - miny};
}

static bool point_in_tri(Vec2 p, Vec2 a, Vec2 b, Vec2 c) {
    float d1 = (p.x - b.x) * (a.y - b.y) - (a.x - b.x) * (p.y - b.y);
    float d2 = (p.x - c.x) * (b.y - c.y) - (b.x - c.x) * (p.y - c.y);
    float d3 = (p.x - a.x) * (c.y - a.y) - (c.x - a.x) * (p.y - a.y);
    bool neg = (d1 < 0) || (d2 < 0) || (d3 < 0);
    bool pos = (d1 > 0) || (d2 > 0) || (d3 > 0);
    return !(neg && pos);
}

int f2d_node_pick(Scene* s, Vec2 world, bool skip_tilemap) {
    int best = -1;
    int best_z = -1000000;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* n = &s->nodes[i];
        if (!n->alive || !n->visible) continue;
        if (n->kind == NODE_EMPTY) continue;
        if (skip_tilemap && n->kind == NODE_TILEMAP) continue;
        Mat3 m = f2d_node_world_matrix(s, i);
        Vec2 a = mat3_apply(m, v2(0, 0));
        Vec2 b = mat3_apply(m, v2(n->size.x, 0));
        Vec2 c = mat3_apply(m, v2(n->size.x, n->size.y));
        Vec2 d = mat3_apply(m, v2(0, n->size.y));
        bool hit = point_in_tri(world, a, b, c) || point_in_tri(world, a, c, d);
        if (hit) {
            int z = n->z;
            /* deeper nodes win ties, later nodes win ties */
            if (z > best_z || (z == best_z)) {
                best_z = z;
                best = i;
            }
        }
    }
    return best;
}

/* ============================================================
 * tween / particles
 * ============================================================ */
void f2d_tween_add(Scene* s, int node, int prop, float to, float dur, bool loop, bool yoyo) {
    for (int i = 0; i < F2D_MAX_TWEENS; i++) {
        if (!s->tweens[i].alive) {
            Tween* t = &s->tweens[i];
            t->alive = true;
            t->node = node;
            t->prop = prop;
            t->to = to;
            t->dur = dur < 0.01f ? 0.01f : dur;
            t->t = 0;
            t->loop = loop;
            t->yoyo = yoyo;
            t->dir = 1;
            Node* n = &s->nodes[node];
            switch (prop) {
                case TWEEN_X: t->from = n->pos.x; break;
                case TWEEN_Y: t->from = n->pos.y; break;
                case TWEEN_ROT: t->from = n->rot; break;
                case TWEEN_SCALE: t->from = n->scale.x; break;
                default: t->from = n->tint.a; break;
            }
            return;
        }
    }
}

static void spawn_particle(Scene* s, int owner, Emitter* em, Vec2 at) {
    for (int k = 0; k < 8; k++) {
        int slot = (s->particle_cursor + k) % F2D_MAX_PARTICLES;
        if (!s->particles[slot].alive) {
            Particle* p = &s->particles[slot];
            float ang;
            if (em->spread >= 359.0f) {
                ang = (float)(rand() % 6283) / 1000.0f;
            } else {
                float half = F2D_DEG2RAD(em->spread * 0.5f);
                float base = F2D_DEG2RAD(em->angle);
                ang = base + ((float)(rand() % 1000) / 1000.0f * 2.0f - 1.0f) * half;
            }
            float sp = em->speed_min + ((float)(rand() % 1000) / 1000.0f) * (em->speed_max - em->speed_min);
            p->pos = at;
            p->vel = v2(cosf(ang) * sp, sinf(ang) * sp);
            p->max_life = em->life * (0.7f + (float)(rand() % 100) / 300.0f);
            p->life = p->max_life;
            p->size = em->size_min + ((float)(rand() % 1000) / 1000.0f) * (em->size_max - em->size_min);
            p->rot = (float)(rand() % 360);
            p->rot_speed = (float)((rand() % 200) - 100) * 0.5f;
            p->c0 = em->c0;
            p->c1 = em->c1;
            p->gravity = em->gravity;
            p->owner = owner;
            p->alive = true;
            s->particle_cursor = slot + 1;
            return;
        }
    }
}

void f2d_emitter_burst(Scene* s, int node, int count) {
    if (node < 0 || node >= F2D_MAX_NODES || !s->nodes[node].alive) return;
    Node* n = &s->nodes[node];
    Vec2 at = f2d_node_world_pos(s, node);
    for (int i = 0; i < count; i++) spawn_particle(s, node, &n->em, at);
}

/* ============================================================
 * update
 * ============================================================ */
void f2d_scene_update(Scene* s, float dt) {
    if (dt > 0.1f) dt = 0.1f;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* n = &s->nodes[i];
        if (!n->alive) continue;
        if (n->kind == NODE_SPRITE && n->anim.mode == 1 && n->anim.playing && n->anim.frame_count > 1) {
            n->anim.t += dt * n->anim.fps;
            while (n->anim.t >= 1.0f) {
                n->anim.t -= 1.0f;
                n->anim.frame += n->anim.dir;
                if (n->anim.frame >= n->anim.frame_count) {
                    if (n->anim.loop) {
                        if (n->anim.pingpong) {
                            n->anim.dir = -1;
                            n->anim.frame = n->anim.frame_count - 2;
                        } else {
                            n->anim.frame = 0;
                        }
                    } else {
                        n->anim.frame = n->anim.frame_count - 1;
                        n->anim.playing = false;
                    }
                } else if (n->anim.frame < 0) {
                    if (n->anim.loop) {
                        n->anim.dir = 1;
                        n->anim.frame = 1;
                    } else {
                        n->anim.frame = 0;
                    }
                }
            }
        }
        if (n->kind == NODE_PARTICLES && n->em.playing) {
            n->em.acc += dt * (float)n->em.rate;
            Vec2 at = f2d_node_world_pos(s, i);
            while (n->em.acc >= 1.0f) {
                n->em.acc -= 1.0f;
                spawn_particle(s, i, &n->em, at);
            }
        }
    }

    for (int i = 0; i < F2D_MAX_PARTICLES; i++) {
        Particle* p = &s->particles[i];
        if (!p->alive) continue;
        p->life -= dt;
        if (p->life <= 0) {
            p->alive = false;
            continue;
        }
        p->vel.x += p->gravity.x * dt;
        p->vel.y += p->gravity.y * dt;
        p->pos.x += p->vel.x * dt;
        p->pos.y += p->vel.y * dt;
        p->rot += p->rot_speed * dt;
    }

    for (int i = 0; i < F2D_MAX_TWEENS; i++) {
        Tween* t = &s->tweens[i];
        if (!t->alive) continue;
        Node* n = &s->nodes[t->node];
        if (!n->alive) { t->alive = false; continue; }
        t->t += dt * (float)t->dir;
        float k = f2d_clampf(t->t / t->dur, 0, 1);
        float e = ease_in_out_sine(k);
        float v = f2d_lerpf(t->from, t->to, e);
        switch (t->prop) {
            case TWEEN_X: n->pos.x = v; break;
            case TWEEN_Y: n->pos.y = v; break;
            case TWEEN_ROT: n->rot = v; break;
            case TWEEN_SCALE: n->scale.x = n->scale.y = v; break;
            default: n->tint.a = v; break;
        }
        if (t->t >= t->dur) {
            if (t->yoyo) {
                t->dir = -1;
                t->t = t->dur;
                float tmp = t->from; t->from = t->to; t->to = tmp;
                /* swap back on return leg */
            } else if (t->loop) {
                t->t = 0;
            } else {
                t->alive = false;
            }
        } else if (t->t <= 0 && t->dir < 0) {
            t->alive = false;
        }
    }
}

/* ============================================================
 * serialization
 * ============================================================ */
static void color_to_hex(StrBuf* b, Color c) {
    int r = (int)(f2d_clampf(c.r, 0, 1) * 255.0f + 0.5f);
    int g = (int)(f2d_clampf(c.g, 0, 1) * 255.0f + 0.5f);
    int bl = (int)(f2d_clampf(c.b, 0, 1) * 255.0f + 0.5f);
    int a = (int)(f2d_clampf(c.a, 0, 1) * 255.0f + 0.5f);
    sb_printf(b, "\"#%02x%02x%02x%02x\"", a, r, g, bl);
}

void f2d_scene_to_json(Scene* s, StrBuf* out) {
    sb_putc(out, '{');
    sb_puts(out, "\"name\":"); sb_json_escaped(out, s->name);
    sb_puts(out, ",\"bg\":"); color_to_hex(out, s->bg);
    sb_puts(out, ",\"gravity\":[");
    sb_putf(out, s->gravity.x); sb_putc(out, ','); sb_putf(out, s->gravity.y);
    sb_puts(out, "],\"nodes\":[");
    bool first = true;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* n = &s->nodes[i];
        if (!n->alive) continue;
        if (!first) sb_putc(out, ',');
        first = false;
        sb_putc(out, '{');
        sb_puts(out, "\"id\":"); sb_printf(out, "%d", i);
        sb_puts(out, ",\"name\":"); sb_json_escaped(out, n->name);
        sb_puts(out, ",\"parent\":"); sb_printf(out, "%d", n->parent);
        sb_puts(out, ",\"kind\":"); sb_printf(out, "%d", n->kind);
        sb_puts(out, ",\"tag\":"); sb_json_escaped(out, n->tag);
        sb_puts(out, ",\"x\":"); sb_putf(out, n->pos.x);
        sb_puts(out, ",\"y\":"); sb_putf(out, n->pos.y);
        sb_puts(out, ",\"sx\":"); sb_putf(out, n->scale.x);
        sb_puts(out, ",\"sy\":"); sb_putf(out, n->scale.y);
        sb_puts(out, ",\"rot\":"); sb_putf(out, n->rot);
        sb_puts(out, ",\"w\":"); sb_putf(out, n->size.x);
        sb_puts(out, ",\"h\":"); sb_putf(out, n->size.y);
        sb_puts(out, ",\"ax\":"); sb_putf(out, n->anchor.x);
        sb_puts(out, ",\"ay\":"); sb_putf(out, n->anchor.y);
        sb_puts(out, ",\"tint\":"); color_to_hex(out, n->tint);
        sb_puts(out, ",\"visible\":"); sb_puts(out, n->visible ? "true" : "false");
        sb_puts(out, ",\"z\":"); sb_printf(out, "%d", n->z);
        sb_puts(out, ",\"tex\":");
        {
            char tname[32];
            if (n->tex > 0 && f2d_tex_name_of(n->tex, tname, (int)sizeof(tname))) sb_json_escaped(out, tname);
            else sb_puts(out, "\"\"");
        }
        sb_puts(out, ",\"fontTex\":");
        {
            char tname[32];
            if (n->font_tex > 0 && f2d_tex_name_of(n->font_tex, tname, (int)sizeof(tname))) sb_json_escaped(out, tname);
            else sb_puts(out, "\"font\"");
        }
        {
            char tname[32];
            sb_puts(out, ",\"tmTex\":");
            if (n->tm.tex > 0 && f2d_tex_name_of(n->tm.tex, tname, (int)sizeof(tname))) sb_json_escaped(out, tname);
            else sb_puts(out, "\"\"");
        }
        sb_puts(out, ",\"flipX\":"); sb_puts(out, n->flip_x ? "true" : "false");
        sb_puts(out, ",\"flipY\":"); sb_puts(out, n->flip_y ? "true" : "false");
        sb_puts(out, ",\"uv\":[");
        sb_putf(out, n->uv.x); sb_putc(out, ',');
        sb_putf(out, n->uv.y); sb_putc(out, ',');
        sb_putf(out, n->uv.w); sb_putc(out, ',');
        sb_putf(out, n->uv.h); sb_puts(out, "]");
        sb_puts(out, ",\"anim\":{\"mode\":"); sb_printf(out, "%d", n->anim.mode);
        sb_puts(out, ",\"frames\":"); sb_printf(out, "%d", n->anim.frame_count);
        sb_puts(out, ",\"fps\":"); sb_putf(out, n->anim.fps);
        sb_puts(out, ",\"playing\":"); sb_puts(out, n->anim.playing ? "true" : "false");
        sb_puts(out, ",\"loop\":"); sb_puts(out, n->anim.loop ? "true" : "false");
        sb_puts(out, ",\"pingpong\":"); sb_puts(out, n->anim.pingpong ? "true" : "false");
        sb_puts(out, "}");
        sb_puts(out, ",\"text\":"); sb_json_escaped(out, n->text);
        sb_puts(out, ",\"fontScale\":"); sb_putf(out, n->font_scale);
        sb_puts(out, ",\"align\":"); sb_printf(out, "%d", n->align);
        sb_puts(out, ",\"body\":{\"on\":");
        sb_puts(out, n->has_body ? "true" : "false");
        sb_puts(out, ",\"type\":"); sb_printf(out, "%d", n->body.type);
        sb_puts(out, ",\"shape\":"); sb_printf(out, "%d", n->body.shape);
        sb_puts(out, ",\"hw\":"); sb_putf(out, n->body.half.x);
        sb_puts(out, ",\"hh\":"); sb_putf(out, n->body.half.y);
        sb_puts(out, ",\"vx\":"); sb_putf(out, n->body.vel.x);
        sb_puts(out, ",\"vy\":"); sb_putf(out, n->body.vel.y);
        sb_puts(out, ",\"grav\":"); sb_putf(out, n->body.gravity);
        sb_puts(out, ",\"rest\":"); sb_putf(out, n->body.restitution);
        sb_puts(out, ",\"fric\":"); sb_putf(out, n->body.friction);
        sb_puts(out, ",\"layer\":"); sb_printf(out, "%u", n->body.layer);
        sb_puts(out, ",\"mask\":"); sb_printf(out, "%u", n->body.mask);
        sb_puts(out, ",\"oneWay\":"); sb_puts(out, n->body.one_way ? "true" : "false");
        sb_puts(out, "}");
        sb_puts(out, ",\"tm\":{\"cols\":"); sb_printf(out, "%d", n->tm.cols);
        sb_puts(out, ",\"rows\":"); sb_printf(out, "%d", n->tm.rows);
        sb_puts(out, ",\"tile\":"); sb_putf(out, n->tm.tile);
        sb_puts(out, ",\"setCols\":"); sb_printf(out, "%d", n->tm.set_cols);
        sb_puts(out, ",\"setRows\":"); sb_printf(out, "%d", n->tm.set_rows);
        sb_puts(out, ",\"tiles\":[");
        for (int t = 0; t < n->tm.cols * n->tm.rows; t++) {
            if (t) sb_putc(out, ',');
            sb_printf(out, "%d", n->tm.data ? n->tm.data[t] : 0);
        }
        sb_puts(out, "]}");
        sb_puts(out, ",\"em\":{\"rate\":"); sb_printf(out, "%d", n->em.rate);
        sb_puts(out, ",\"life\":"); sb_putf(out, n->em.life);
        sb_puts(out, ",\"spdMin\":"); sb_putf(out, n->em.speed_min);
        sb_puts(out, ",\"spdMax\":"); sb_putf(out, n->em.speed_max);
        sb_puts(out, ",\"spread\":"); sb_putf(out, n->em.spread);
        sb_puts(out, ",\"angle\":"); sb_putf(out, n->em.angle);
        sb_puts(out, ",\"sizeMin\":"); sb_putf(out, n->em.size_min);
        sb_puts(out, ",\"sizeMax\":"); sb_putf(out, n->em.size_max);
        sb_puts(out, ",\"gx\":"); sb_putf(out, n->em.gravity.x);
        sb_puts(out, ",\"gy\":"); sb_putf(out, n->em.gravity.y);
        sb_puts(out, ",\"playing\":"); sb_puts(out, n->em.playing ? "true" : "false");
        sb_puts(out, "}");
        sb_puts(out, ",\"script\":");
        if (n->script >= 0) sb_json_escaped(out, f2d_script_name(n->script));
        else sb_puts(out, "\"\"");
        sb_putc(out, '}');
    }
    sb_puts(out, "]}");
}

static Color color_from_json(const JsonValue* obj, const char* key, Color fb) {
    JsonValue* v = json_obj_get(obj, key);
    if (!v) return fb;
    if (v->type != JSON_STR || !v->str) return fb;
    const char* h = v->str;
    if (*h == '#') h++;
    int len = (int)strlen(h);
    unsigned int a = 255, r = 255, g = 255, b = 255;
    if (len >= 8) {
        sscanf(h, "%2x%2x%2x%2x", &a, &r, &g, &b);
    } else if (len >= 6) {
        sscanf(h, "%2x%2x%2x", &r, &g, &b);
    }
    return rgba(r / 255.0f, g / 255.0f, b / 255.0f, a / 255.0f);
}

bool f2d_scene_from_json(Scene* s, const JsonValue* root) {
    if (!root || root->type != JSON_OBJ) return false;
    f2d_scene_clear(s);
    const char* nm = json_str(json_obj_get(root, "name"), "Scene");
    snprintf(s->name, sizeof(s->name), "%s", nm);
    s->bg = color_from_json(root, "bg", s->bg);
    JsonValue* g = json_arr(root, "gravity");
    if (g && g->count >= 2) {
        s->gravity = v2((float)g->items[0]->num, (float)g->items[1]->num);
    }
    JsonValue* nodes = json_arr(root, "nodes");
    if (!nodes) return true;
    /* first pass: create nodes in order, remembering old id -> new index */
    int map[F2D_MAX_NODES];
    for (int i = 0; i < F2D_MAX_NODES; i++) map[i] = -1;
    for (int i = 0; i < nodes->count; i++) {
        const JsonValue* jn = nodes->items[i];
        if (!jn || jn->type != JSON_OBJ) continue;
        const char* name = json_str(json_obj_get(jn, "name"), "Node");
        int idx = f2d_node_add(s, name, json_float(jn, "x", 0), json_float(jn, "y", 0));
        if (idx < 0) break;
        int old = json_int(jn, "id", i);
        if (old >= 0 && old < F2D_MAX_NODES) map[old] = idx;
        Node* n = &s->nodes[idx];
        n->kind = json_int(jn, "kind", NODE_EMPTY);
        const char* tag = json_str(json_obj_get(jn, "tag"), "");
        snprintf(n->tag, sizeof(n->tag), "%s", tag);
        n->pos = v2(json_float(jn, "x", 0), json_float(jn, "y", 0));
        n->scale = v2(json_float(jn, "sx", 1), json_float(jn, "sy", 1));
        n->rot = json_float(jn, "rot", 0);
        n->size = v2(json_float(jn, "w", 64), json_float(jn, "h", 64));
        n->anchor = v2(json_float(jn, "ax", 0.5f), json_float(jn, "ay", 0.5f));
        n->tint = color_from_json(jn, "tint", rgba(1, 1, 1, 1));
        n->visible = json_bool(jn, "visible", true);
        n->z = json_int(jn, "z", 0);
        {
            const char* texn = json_str(json_obj_get(jn, "tex"), "");
            n->tex = texn[0] ? f2d_tex_lookup(texn) : -1;
            const char* ftn = json_str(json_obj_get(jn, "fontTex"), "font");
            n->font_tex = (ftn && ftn[0]) ? f2d_tex_lookup(ftn) : -1;
            if (n->font_tex < 0) n->font_tex = f2d_tex_lookup("font");
            const char* tn = json_str(json_obj_get(jn, "tmTex"), "");
            n->tm.tex = tn[0] ? f2d_tex_lookup(tn) : -1;
        }
        n->flip_x = json_bool(jn, "flipX", false);
        n->flip_y = json_bool(jn, "flipY", false);
        JsonValue* uv = json_arr(jn, "uv");
        if (uv && uv->count >= 4) {
            n->uv = (Rect){(float)uv->items[0]->num, (float)uv->items[1]->num,
                           (float)uv->items[2]->num, (float)uv->items[3]->num};
        }
        JsonValue* an = json_obj_get(jn, "anim");
        if (an) {
            n->anim.mode = json_int(an, "mode", 0);
            n->anim.frame_count = json_int(an, "frames", 1);
            if (n->anim.frame_count < 1) n->anim.frame_count = 1;
            n->anim.fps = json_float(an, "fps", 8);
            n->anim.playing = json_bool(an, "playing", true);
            n->anim.loop = json_bool(an, "loop", true);
            n->anim.pingpong = json_bool(an, "pingpong", false);
        }
        const char* txt = json_str(json_obj_get(jn, "text"), "");
        snprintf(n->text, sizeof(n->text), "%s", txt);
        n->font_scale = json_float(jn, "fontScale", 1.0f);
        n->align = json_int(jn, "align", 0);
        JsonValue* bd = json_obj_get(jn, "body");
        if (bd) {
            n->has_body = json_bool(bd, "on", false);
            n->body.type = json_int(bd, "type", BODY_TYPE_STATIC);
            n->body.shape = json_int(bd, "shape", SHAPE_BOX);
            n->body.half = v2(json_float(bd, "hw", n->size.x * 0.5f),
                              json_float(bd, "hh", n->size.y * 0.5f));
            n->body.vel = v2(json_float(bd, "vx", 0), json_float(bd, "vy", 0));
            n->body.gravity = json_float(bd, "grav", 1.0f);
            n->body.restitution = json_float(bd, "rest", 0.0f);
            n->body.friction = json_float(bd, "fric", 0.2f);
            n->body.layer = (uint32_t)json_int(bd, "layer", 1);
            n->body.mask = (uint32_t)json_int(bd, "mask", 0xFFFF);
            n->body.one_way = json_bool(bd, "oneWay", false);
        }
        JsonValue* tm = json_obj_get(jn, "tm");
        if (tm) {
            int cols = json_int(tm, "cols", 0);
            int rows = json_int(tm, "rows", 0);
            n->tm.tile = json_float(tm, "tile", 16);
            n->tm.set_cols = json_int(tm, "setCols", 8);
            n->tm.set_rows = json_int(tm, "setRows", 8);
            if (cols > 0 && rows > 0 && cols * rows <= 65536) {
                f2d_tilemap_resize(&n->tm, cols, rows);
                JsonValue* tiles = json_arr(tm, "tiles");
                if (tiles) {
                    int cnt = tiles->count < cols * rows ? tiles->count : cols * rows;
                    for (int t = 0; t < cnt; t++) {
                        n->tm.data[t] = (uint8_t)f2d_clampi((int)tiles->items[t]->num, 0, 255);
                    }
                }
            }
        }
        JsonValue* em = json_obj_get(jn, "em");
        if (em) {
            n->em.rate = json_int(em, "rate", 12);
            n->em.life = json_float(em, "life", 1.0f);
            n->em.speed_min = json_float(em, "spdMin", 20);
            n->em.speed_max = json_float(em, "spdMax", 60);
            n->em.spread = json_float(em, "spread", 360);
            n->em.angle = json_float(em, "angle", 0);
            n->em.size_min = json_float(em, "sizeMin", 2);
            n->em.size_max = json_float(em, "sizeMax", 5);
            n->em.gravity = v2(json_float(em, "gx", 0), json_float(em, "gy", 0));
            n->em.playing = json_bool(em, "playing", false);
        }
        const char* script = json_str(json_obj_get(jn, "script"), "");
        if (script && script[0]) {
            /* deferred: scripts compiled after all nodes exist */
        }
    }
    /* second pass: parenting */
    for (int i = 0; i < nodes->count; i++) {
        const JsonValue* jn = nodes->items[i];
        if (!jn || jn->type != JSON_OBJ) continue;
        int old = json_int(jn, "id", i);
        int old_parent = json_int(jn, "parent", -1);
        if (old < 0 || old >= F2D_MAX_NODES) continue;
        int child = map[old];
        int parent = (old_parent >= 0 && old_parent < F2D_MAX_NODES) ? map[old_parent] : -1;
        if (child >= 0 && parent >= 0) f2d_node_set_parent(s, child, parent);
    }
    /* third pass: attach scripts */
    for (int i = 0; i < nodes->count; i++) {
        const JsonValue* jn = nodes->items[i];
        if (!jn || jn->type != JSON_OBJ) continue;
        const char* script = json_str(json_obj_get(jn, "script"), "");
        int old = json_int(jn, "id", i);
        if (script && script[0] && old >= 0 && old < F2D_MAX_NODES && map[old] >= 0) {
            f2d_script_attach(s, map[old], script);
        }
    }
    return true;
}