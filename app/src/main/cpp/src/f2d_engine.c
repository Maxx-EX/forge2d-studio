/* ============================================================
 * Forge2D :: f2d_engine.c
 * ============================================================ */
#include "f2d_engine.h"

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "f2d_core.h"
#include "f2d_json.h"

#define MAX_SCENE_SLOTS 12

typedef struct {
    char name[40];
    char* json;
    bool used;
} SceneSlot;

typedef struct {
    char name[32];
    bool down;
    int id;
} ActionSlot;

static struct {
    Scene scene;
    Renderer renderer;
    int fb_w, fb_h;
    float cam_x, cam_y, zoom;
    int cam_target;
    bool playing;
    bool editing;
    bool grid;
    float grid_size;
    float shake_amp, shake_dur, shake_t;
    float time_scale;
    bool cam_bounded;
    Rect cam_bounds;
    float fade_alpha, fade_speed;
    int selected;
    double time;
    float fps;
    float axis[2];
    ActionSlot actions[8];
    int action_count;
    SceneSlot slots[MAX_SCENE_SLOTS];
    struct { char name[32]; int id; } sounds[64];
    int sound_count;
    bool inited;
} E;

/* ============================================================
 * helpers exposed to the script VM
 * ============================================================ */
float f2d_engine_input_axis(int idx) {
    if (idx == 0) return E.axis[0];
    if (idx == 1) return E.axis[1];
    return 0;
}

bool f2d_engine_input_action(const char* name) {
    if (!name) return false;
    for (int i = 0; i < E.action_count; i++) {
        if (strcmp(E.actions[i].name, name) == 0) return E.actions[i].down;
    }
    return false;
}

float f2d_engine_time(void) { return (float)E.time; }
float f2d_engine_cam_x(void) { return E.cam_x; }
float f2d_engine_cam_y(void) { return E.cam_y; }

void f2d_engine_log_line(const char* text) { f2d_log(F2D_LOG_INFO, "%s", text ? text : ""); }

void f2d_engine_set_label(int node, const char* text) {
    if (node < 0 || node >= F2D_MAX_NODES) return;
    if (!E.scene.nodes[node].alive) return;
    snprintf(E.scene.nodes[node].text, sizeof(E.scene.nodes[node].text), "%s", text ? text : "");
}

int f2d_engine_sound_by_name(const char* name) {
    if (!name) return -1;
    for (int i = 0; i < E.sound_count; i++) {
        if (strcmp(E.sounds[i].name, name) == 0) return E.sounds[i].id;
    }
    return -1;
}

void f2d_engine_play_sound(int id, float vol, bool loop) {
    f2d_audio_play(id, vol, 1.0f, loop);
}

void f2d_engine_register_sound(const char* name, int id) {
    if (E.sound_count >= 64) return;
    snprintf(E.sounds[E.sound_count].name, sizeof(E.sounds[0].name), "%s", name);
    E.sounds[E.sound_count].id = id;
    E.sound_count++;
}

/* ============================================================
 * init / shutdown
 * ============================================================ */
int f2d_engine_init(int w, int h) {
    memset(&E, 0, sizeof(E));
    E.fb_w = w;
    E.fb_h = h;
    E.zoom = 1.0f;
    E.cam_target = -1;
    E.selected = -1;
    E.grid = true;
    E.grid_size = 32;
    E.editing = true;
    f2d_scene_init(&E.scene);
    if (!f2d_render_init(&E.renderer)) {
        f2d_log(F2D_LOG_ERROR, "renderer init failed");
        return 0;
    }
    f2d_audio_init();
    f2d_script_init();
    E.time_scale = 1.0f;
    E.inited = true;
    f2d_log(F2D_LOG_INFO, "Forge2D %s '%s' booted (%dx%d)", F2D_VERSION, F2D_BUILD_CODENAME, w, h);
    return 1;
}

void f2d_engine_shutdown(void) {
    if (!E.inited) return;
    f2d_script_shutdown();
    f2d_audio_shutdown();
    f2d_render_shutdown(&E.renderer);
    for (int i = 0; i < MAX_SCENE_SLOTS; i++) {
        if (E.slots[i].json) free(E.slots[i].json);
        E.slots[i].json = NULL;
    }
    f2d_scene_clear(&E.scene);
    E.inited = false;
}

void f2d_engine_resize(int w, int h) {
    E.fb_w = w > 0 ? w : 1;
    E.fb_h = h > 0 ? h : 1;
}

Scene* f2d_engine_scene(void) { return &E.scene; }
Renderer* f2d_engine_renderer(void) { return &E.renderer; }
void f2d_engine_set_playing(bool playing) {
    E.playing = playing;
    E.time = playing ? 0.0 : E.time;
    if (playing) {
        /* rewind transient state so a play session starts clean */
        for (int i = 0; i < F2D_MAX_INSTANCES; i++) { }
    }
}
bool f2d_engine_playing(void) { return E.playing; }
void f2d_engine_set_editing(bool e) { E.editing = e; }
void f2d_engine_set_grid(bool on, float size) {
    E.grid = on;
    if (size > 0) E.grid_size = size;
}
void f2d_engine_set_camera(float x, float y, float zoom) {
    E.cam_x = x;
    E.cam_y = y;
    E.zoom = zoom < 0.05f ? 0.05f : zoom;
}
void f2d_engine_set_cam_target(int node) { E.cam_target = node; }
int f2d_engine_selected(void) { return E.selected; }
void f2d_engine_set_time_scale(float v) {
    if (v < 0.0f) v = 0.0f;
    if (v > 4.0f) v = 4.0f;
    E.time_scale = v;
}

float f2d_engine_time_scale(void) { return E.time_scale; }

void f2d_engine_set_camera_bounds(float x, float y, float w, float h) {
    if (w < 0) w = 0;
    if (h < 0) h = 0;
    E.cam_bounds = (Rect){x, y, w, h};
    E.cam_bounded = (w > 1.0f && h > 1.0f);
}

void f2d_engine_clear_camera_bounds(void) { E.cam_bounded = false; }

/* full-screen dip to black; the game keeps running underneath */
void f2d_engine_fade(float dur) {
    if (dur < 0.05f) dur = 0.05f;
    E.fade_alpha = 1.0f;
    E.fade_speed = 1.0f / dur;
}

void f2d_engine_shake(float amp, float dur) {
    E.shake_amp = amp;
    E.shake_dur = dur > 0.01f ? dur : 0.25f;
    E.shake_t = E.shake_dur;
}

void f2d_engine_select(int node) { E.selected = node; }
void f2d_engine_set_bg(float r, float g, float b) {
    E.scene.bg = rgba(r, g, b, 1);
}

F2DStats f2d_engine_stats(void) {
    F2DStats st;
    memset(&st, 0, sizeof(st));
    st.fps = E.fps;
    st.draw_calls = E.renderer.draw_calls;
    st.quads = E.renderer.quads_drawn;
    st.nodes = E.scene.count;
    st.frame_ms = E.fps > 0.1f ? 1000.0f / E.fps : 0;
    int bodies = 0, parts = 0;
    for (int i = 0; i < F2D_MAX_NODES; i++) if (E.scene.nodes[i].alive && E.scene.nodes[i].has_body) bodies++;
    for (int i = 0; i < F2D_MAX_PARTICLES; i++) if (E.scene.particles[i].alive) parts++;
    st.bodies = bodies;
    st.particles = parts;
    return st;
}

/* ============================================================
 * scene registry
 * ============================================================ */
void f2d_engine_register_scene(const char* name, const char* json) {
    if (!name || !json) return;
    int slot = -1;
    for (int i = 0; i < MAX_SCENE_SLOTS; i++) {
        if (E.slots[i].used && strcmp(E.slots[i].name, name) == 0) { slot = i; break; }
        if (!E.slots[i].used && slot < 0) slot = i;
    }
    if (slot < 0) return;
    if (E.slots[slot].json) free(E.slots[slot].json);
    snprintf(E.slots[slot].name, sizeof(E.slots[slot].name), "%s", name);
    E.slots[slot].json = f2d_strdup(json);
    E.slots[slot].used = true;
}

void f2d_engine_load_scene_json(const char* json) {
    if (!json) return;
    JsonValue* root = json_parse(json);
    if (!root) {
        f2d_log(F2D_LOG_ERROR, "scene json parse failed");
        return;
    }
    f2d_scene_from_json(&E.scene, root);
    json_free(root);
    f2d_script_update(&E.scene, 0.0f); /* boot scripts silently */
    E.selected = -1;
    f2d_log(F2D_LOG_INFO, "scene '%s' loaded: %d nodes", E.scene.name, E.scene.count);
}

char* f2d_engine_save_scene_json(void) {
    StrBuf sb;
    sb_init(&sb);
    f2d_scene_to_json(&E.scene, &sb);
    return sb_take(&sb);
}

void f2d_engine_restart(void) {
    E.time = 0;
    /* reload from the registered slot matching the scene name when possible */
    for (int i = 0; i < MAX_SCENE_SLOTS; i++) {
        if (E.slots[i].used && strcmp(E.slots[i].name, E.scene.name) == 0) {
            f2d_engine_load_scene_json(E.slots[i].json);
            return;
        }
    }
    f2d_log(F2D_LOG_WARN, "restart: no snapshot for '%s'", E.scene.name);
}

void f2d_engine_goto_scene(const char* name) {
    if (!name) return;
    for (int i = 0; i < MAX_SCENE_SLOTS; i++) {
        if (E.slots[i].used && strcmp(E.slots[i].name, name) == 0) {
            E.time = 0;
            f2d_engine_load_scene_json(E.slots[i].json);
            return;
        }
    }
    f2d_log(F2D_LOG_WARN, "goto_scene: '%s' not registered", name);
}

/* ============================================================
 * input
 * ============================================================ */
void f2d_engine_set_axis(int idx, float v) {
    if (idx < 0 || idx > 1) return;
    E.axis[idx] = f2d_clampf(v, -1, 1);
}

void f2d_engine_action(const char* name, bool down) {
    if (!name || !name[0]) return;
    for (int i = 0; i < E.action_count; i++) {
        if (strcmp(E.actions[i].name, name) == 0) {
            E.actions[i].down = down;
            return;
        }
    }
    if (E.action_count < 8) {
        snprintf(E.actions[E.action_count].name, sizeof(E.actions[0].name), "%s", name);
        E.actions[E.action_count].down = down;
        E.action_count++;
    }
}

void f2d_engine_touch(int phase, float world_x, float world_y) {
    /* 0 down, 1 move, 2 up */
    if (phase == 0) {
        int hit = f2d_node_pick(&E.scene, v2(world_x, world_y), false);
        if (hit >= 0) f2d_script_event(&E.scene, hit, EVT_TOUCH, NULL, world_x, world_y);
        /* also let UI scripts with tag "input" receive taps */
        int idx = -1;
        while ((idx = f2d_node_find_tag(&E.scene, "input", idx)) >= 0) {
            f2d_script_event(&E.scene, idx, EVT_TOUCH, NULL, world_x, world_y);
        }
    }
}

void f2d_engine_screen_to_world(float sx, float sy, float* wx, float* wy) {
    float half_w = (float)E.fb_w * 0.5f;
    float half_h = (float)E.fb_h * 0.5f;
    if (wx) *wx = E.cam_x + (sx - half_w) / E.zoom;
    if (wy) *wy = E.cam_y + (sy - half_h) / E.zoom;
}

void f2d_engine_world_to_screen(float wx, float wy, float* sx, float* sy) {
    float half_w = (float)E.fb_w * 0.5f;
    float half_h = (float)E.fb_h * 0.5f;
    if (sx) *sx = (wx - E.cam_x) * E.zoom + half_w;
    if (sy) *sy = (wy - E.cam_y) * E.zoom + half_h;
}

/* ============================================================
 * drawing
 * ============================================================ */
typedef struct { int idx; int z; } DrawItem;

static int g_sort_key = 0;
static int cmp_draw(const void* a, const void* b) {
    const DrawItem* da = (const DrawItem*)a;
    const DrawItem* db = (const DrawItem*)b;
    if (da->z != db->z) return da->z - db->z;
    return da->idx - db->idx;
}

static void draw_grid(Renderer* r, Rect view) {
    float step = E.grid_size;
    if (step <= 1) step = 32;
    Color minor = rgba(0.75f, 0.85f, 1.0f, 0.045f);
    Color major = rgba(0.75f, 0.85f, 1.0f, 0.10f);
    float x0 = floorf(view.x / step) * step;
    float y0 = floorf(view.y / step) * step;
    for (float x = x0; x < view.x + view.w; x += step) {
        bool big = fabsf(fmodf(x, step * 4)) < 0.5f;
        f2d_draw_line(r, v2(x, view.y), v2(x, view.y + view.h), 1.0f / E.zoom, big ? major : minor);
    }
    for (float y = y0; y < view.y + view.h; y += step) {
        bool big = fabsf(fmodf(y, step * 4)) < 0.5f;
        f2d_draw_line(r, v2(view.x, y), v2(view.x + view.w, y), 1.0f / E.zoom, big ? major : minor);
    }
    /* axes */
    f2d_draw_line(r, v2(view.x, 0), v2(view.x + view.w, 0), 1.5f / E.zoom, rgba(1.0f, 0.32f, 0.42f, 0.35f));
    f2d_draw_line(r, v2(0, view.y), v2(0, view.y + view.h), 1.5f / E.zoom, rgba(0.30f, 0.72f, 1.0f, 0.35f));
}

static void draw_tilemap(Renderer* r, Node* n, Rect view) {
    if (!n->tm.data || n->tm.cols <= 0 || n->tm.rows <= 0) return;
    Mat3 m = f2d_node_world_matrix(&E.scene, (int)(n - E.scene.nodes));
    float tile = n->tm.tile;
    int set_cols = n->tm.set_cols > 0 ? n->tm.set_cols : 8;
    int set_rows = n->tm.set_rows > 0 ? n->tm.set_rows : 8;
    float uw = 1.0f / (float)set_cols;
    float uh = 1.0f / (float)set_rows;
    for (int row = 0; row < n->tm.rows; row++) {
        for (int col = 0; col < n->tm.cols; col++) {
            int ti = n->tm.data[row * n->tm.cols + col];
            if (ti == 0) continue;
            Vec2 p0 = mat3_apply(m, v2(col * tile, row * tile));
            Vec2 p1 = mat3_apply(m, v2((col + 1) * tile, row * tile));
            Vec2 p2 = mat3_apply(m, v2((col + 1) * tile, (row + 1) * tile));
            Vec2 p3 = mat3_apply(m, v2(col * tile, (row + 1) * tile));
            /* cheap cull */
            if (p0.x > view.x + view.w && p1.x > view.x + view.w) continue;
            if (p2.x < view.x && p3.x < view.x) continue;
            if (p0.y > view.y + view.h && p3.y > view.y + view.h) continue;
            if (p2.y < view.y && p1.y < view.y) continue;
            int li = ti - 1;
            int sx = li % set_cols;
            int sy = (li / set_cols) % set_rows;
            Rect uv = {(float)sx * uw, (float)sy * uh, uw, uh};
            f2d_draw_quad(r, p0, p1, p2, p3, n->tm.tex, uv, n->tint);
        }
    }
}

static void draw_particles(Renderer* r, Rect view) {
    for (int i = 0; i < F2D_MAX_PARTICLES; i++) {
        Particle* p = &E.scene.particles[i];
        if (!p->alive) continue;
        if (p->pos.x < view.x - 32 || p->pos.x > view.x + view.w + 32) continue;
        if (p->pos.y < view.y - 32 || p->pos.y > view.y + view.h + 32) continue;
        float life = p->max_life > 0 ? 1.0f - p->life / p->max_life : 1.0f;
        Color c = rgba(f2d_lerpf(p->c0.r, p->c1.r, life),
                       f2d_lerpf(p->c0.g, p->c1.g, life),
                       f2d_lerpf(p->c0.b, p->c1.b, life),
                       f2d_lerpf(p->c0.a, p->c1.a, life));
        float s = p->size;
        Mat3 m = mat3_make(1, 1, F2D_DEG2RAD(p->rot), p->pos.x - s * 0.5f, p->pos.y - s * 0.5f);
        f2d_draw_sprite(r, -1, m, v2(s, s), (Rect){0, 0, 1, 1}, c, false, false);
    }
}

/* ============================================================
 * frame
 * ============================================================ */
void f2d_engine_frame(float dt) {
    if (!E.inited) return;
    if (dt <= 0) dt = 0.016f;
    if (dt > 0.1f) dt = 0.1f;
    E.fps = E.fps * 0.9f + (1.0f / dt) * 0.1f;

    dt *= E.time_scale;

    /* ---- simulate ---- */
    if (E.playing) {
        E.time += dt;
        f2d_physics_step(&E.scene, dt);
        f2d_scene_update(&E.scene, dt);
        f2d_script_update(&E.scene, dt);
        /* contact events -> scripts */
        int cc = f2d_physics_contact_count();
        for (int i = 0; i < cc && i < 64; i++) {
            int a = -1, b = -1;
            if (!f2d_physics_contact(i, &a, &b)) continue;
            if (a < 0 || b < 0 || a >= F2D_MAX_NODES || b >= F2D_MAX_NODES) continue;
            if (!E.scene.nodes[a].alive || !E.scene.nodes[b].alive) continue;
            f2d_script_event(&E.scene, a, EVT_COLLIDE, E.scene.nodes[b].name, 0, 0);
            f2d_script_event(&E.scene, b, EVT_COLLIDE, E.scene.nodes[a].name, 0, 0);
        }
        if (E.cam_target >= 0 && E.scene.nodes[E.cam_target].alive) {
            Vec2 tp = f2d_node_world_pos(&E.scene, E.cam_target);
            float k = 1.0f - expf(-6.0f * dt);
            E.cam_x = f2d_lerpf(E.cam_x, tp.x, k);
            E.cam_y = f2d_lerpf(E.cam_y, tp.y, k);
        }
        if (E.cam_bounded) {
            float hw = (float)E.fb_w * 0.5f / E.zoom;
            float hh = (float)E.fb_h * 0.5f / E.zoom;
            float minx = E.cam_bounds.x + hw, maxx = E.cam_bounds.x + E.cam_bounds.w - hw;
            float miny = E.cam_bounds.y + hh, maxy = E.cam_bounds.y + E.cam_bounds.h - hh;
            E.cam_x = (minx > maxx) ? (E.cam_bounds.x + E.cam_bounds.w * 0.5f) : f2d_clampf(E.cam_x, minx, maxx);
            E.cam_y = (miny > maxy) ? (E.cam_bounds.y + E.cam_bounds.h * 0.5f) : f2d_clampf(E.cam_y, miny, maxy);
        }
    } else {
        f2d_scene_update(&E.scene, dt); /* keep authoring previews alive */
    }

    /* ---- render ---- */
    Renderer* r = &E.renderer;
    float shx = 0, shy = 0;
    if (E.shake_t > 0) {
        E.shake_t -= dt;
        if (E.shake_t < 0) E.shake_t = 0;
        float k = E.shake_dur > 0.001f ? (E.shake_t / E.shake_dur) : 0;
        float a = E.shake_amp * k * k;
        shx = sinf((float)E.time * 61.0f) * a;
        shy = cosf((float)E.time * 47.0f) * a;
    }
    f2d_render_begin(r, E.fb_w, E.fb_h, E.cam_x + shx, E.cam_y + shy, E.zoom);
    float half_w = (float)E.fb_w * 0.5f / E.zoom;
    float half_h = (float)E.fb_h * 0.5f / E.zoom;
    Rect view = {E.cam_x - half_w, E.cam_y - half_h, half_w * 2, half_h * 2};

    /* sky: banded vertical gradient derived from the scene background */
    {
        Color top = E.scene.bg;
        Color bot = rgba(top.r * 0.55f, top.g * 0.58f, top.b * 0.72f, 1.0f);
        const int BANDS = 18;
        for (int i = 0; i < BANDS; i++) {
            float t0 = (float)i / BANDS, t1 = (float)(i + 1) / BANDS;
            Color c = rgba(f2d_lerpf(top.r, bot.r, t0), f2d_lerpf(top.g, bot.g, t0),
                           f2d_lerpf(top.b, bot.b, t0), 1.0f);
            Rect band = {view.x, view.y + view.h * t0, view.w, view.h * (t1 - t0) + 0.5f};
            f2d_draw_rect(r, band, 0, c);
        }
    }

    if (E.editing && E.grid) draw_grid(r, view);

    DrawItem items[F2D_MAX_NODES];
    int count = 0;
    for (int i = 0; i < F2D_MAX_NODES; i++) {
        Node* n = &E.scene.nodes[i];
        if (!n->alive || !n->visible) continue;
        if (n->kind == NODE_EMPTY) continue;
        items[count].idx = i;
        items[count].z = n->z;
        count++;
    }
    (void)g_sort_key;
    if (count > 1) qsort(items, (size_t)count, sizeof(DrawItem), cmp_draw);

    for (int k = 0; k < count; k++) {
        int i = items[k].idx;
        Node* n = &E.scene.nodes[i];
        /* cull */
        Rect wr = f2d_node_world_rect(&E.scene, i);
        bool big_tilemap = n->kind == NODE_TILEMAP;
        if (!big_tilemap && !rect_overlap(wr, view)) continue;
        switch (n->kind) {
            case NODE_SPRITE: {
                Mat3 m = f2d_node_world_matrix(&E.scene, i);
                Rect uv = n->uv;
                if (n->anim.mode == 1 && n->anim.frame_count > 1) {
                    float fw = uv.w / (float)n->anim.frame_count;
                    int fr = f2d_clampi(n->anim.frame, 0, n->anim.frame_count - 1);
                    uv = (Rect){uv.x + fw * (float)fr, uv.y, fw, uv.h};
                }
                f2d_draw_sprite(r, n->tex, m, n->size, uv, n->tint, n->flip_x, n->flip_y);
                break;
            }
            case NODE_LABEL: {
                Vec2 wp = f2d_node_world_pos(&E.scene, i);
                float sc = n->font_scale;
                if (sc <= 0) sc = 1;
                Vec2 tp0 = v2(wp.x - n->size.x * 0.5f + n->size.x * n->anchor.x, wp.y - 30 * sc * 0.5f);
                float off = 1.6f * sc;
                Color sh = rgba(0.0f, 0.0f, 0.0f, 0.55f * n->tint.a);
                f2d_draw_text(r, n->font_tex, v2(tp0.x + off, tp0.y + off), n->text, sc, sh, n->align);
                f2d_draw_text(r, n->font_tex, tp0, n->text, sc, n->tint, n->align);
                break;
            }
            case NODE_TILEMAP:
                draw_tilemap(r, n, view);
                break;
            default:
                break;
        }
    }

    draw_particles(r, view);

    /* editor gizmos */
    if (E.editing) {
        for (int i = 0; i < F2D_MAX_NODES; i++) {
            Node* n = &E.scene.nodes[i];
            if (!n->alive) continue;
            if (n->has_body) {
                Rect wr = f2d_node_world_rect(&E.scene, i);
                Color c = n->body.type == BODY_TYPE_DYNAMIC ? rgba(0.35f, 0.85f, 0.55f, 0.75f)
                        : (n->body.type == BODY_TYPE_TRIGGER ? rgba(0.95f, 0.75f, 0.25f, 0.8f)
                                                            : rgba(0.45f, 0.6f, 0.95f, 0.7f));
                f2d_draw_rect_outline(r, wr, 0, 1.0f / E.zoom, c);
            }
        }
        if (E.selected >= 0 && E.selected < F2D_MAX_NODES && E.scene.nodes[E.selected].alive) {
            Rect wr = f2d_node_world_rect(&E.scene, E.selected);
            float t = 2.0f / E.zoom;
            Color acc = rgba(0.23f, 0.88f, 0.75f, 0.95f);
            f2d_draw_rect_outline(r, wr, 0, t, rgba(0.23f, 0.88f, 0.75f, 0.55f));
            /* corner handles */
            float hs = 5.0f / E.zoom;
            f2d_draw_rect(r, (Rect){wr.x - hs * 0.5f, wr.y - hs * 0.5f, hs, hs}, 0, acc);
            f2d_draw_rect(r, (Rect){wr.x + wr.w - hs * 0.5f, wr.y - hs * 0.5f, hs, hs}, 0, acc);
            f2d_draw_rect(r, (Rect){wr.x - hs * 0.5f, wr.y + wr.h - hs * 0.5f, hs, hs}, 0, acc);
            f2d_draw_rect(r, (Rect){wr.x + wr.w - hs * 0.5f, wr.y + wr.h - hs * 0.5f, hs, hs}, 0, acc);
            Vec2 p = f2d_node_world_pos(&E.scene, E.selected);
            f2d_draw_circle(r, p, 3.5f / E.zoom, rgba(0.23f, 0.88f, 0.75f, 0.95f), 12);
            f2d_draw_line(r, v2(p.x - 9.0f / E.zoom, p.y), v2(p.x + 9.0f / E.zoom, p.y), 1.0f / E.zoom, rgba(0.23f, 0.88f, 0.75f, 0.45f));
            f2d_draw_line(r, v2(p.x, p.y - 9.0f / E.zoom), v2(p.x, p.y + 9.0f / E.zoom), 1.0f / E.zoom, rgba(0.23f, 0.88f, 0.75f, 0.45f));
        }
    }

    /* transition fade */
    if (E.fade_alpha > 0.001f) {
        E.fade_alpha -= dt * E.fade_speed;
        if (E.fade_alpha < 0) E.fade_alpha = 0;
        f2d_draw_rect(r, view, 0, rgba(0.0f, 0.0f, 0.0f, E.fade_alpha));
    }

    f2d_render_end(r);
}