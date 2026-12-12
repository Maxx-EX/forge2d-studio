/* ============================================================
 * Forge2D :: f2d_scene.h
 * Sparse-component scene graph. Every node owns a transform and may
 * own a render component (sprite / label / tilemap / particles), a
 * rigid body, a script instance and animation state.
 * ============================================================ */
#ifndef F2D_SCENE_H
#define F2D_SCENE_H

#include "f2d_core.h"
#include "f2d_math.h"

typedef struct JsonValue JsonValue;

#define F2D_MAX_NODES 2048
#define F2D_MAX_PARTICLES 3072
#define F2D_MAX_TWEENS 96
#define F2D_MAX_SCRIPTS 256

typedef enum {
    NODE_EMPTY = 0,
    NODE_SPRITE,
    NODE_LABEL,
    NODE_TILEMAP,
    NODE_PARTICLES
} NodeKind;

typedef enum {
    BODY_TYPE_NONE = 0,
    BODY_TYPE_STATIC,
    BODY_TYPE_DYNAMIC,
    BODY_TYPE_TRIGGER
} BodyType;

typedef enum { SHAPE_BOX = 0, SHAPE_CIRCLE } ShapeType;
typedef enum { ALIGN_LEFT = 0, ALIGN_CENTER, ALIGN_RIGHT } TextAlign;

typedef struct {
    int mode;          /* 0 = still, 1 = horizontal strip sheet */
    int frame;
    int frame_count;
    float fps;
    float t;
    bool playing;
    bool loop;
    bool pingpong;
    int dir;
} SpriteAnim;

typedef struct {
    int shape;
    int type;
    Vec2 half;         /* half extents / radius */
    Vec2 vel;
    float gravity;     /* multiplier of world gravity, 0 = floating */
    float restitution;
    float friction;
    uint32_t layer;
    uint32_t mask;
    bool grounded;
    bool one_way;
} PhysBody;

typedef struct {
    int tex;               /* tileset texture id */
    int cols, rows;        /* map size */
    float tile;            /* tile size in world units */
    int set_cols, set_rows;/* tileset grid */
    uint8_t* data;
    int cap;
} Tilemap;

typedef struct {
    Vec2 pos, vel;
    float life, max_life;
    float size, rot, rot_speed;
    Color c0, c1;
    Vec2 gravity;
    int owner;
    bool alive;
} Particle;

typedef struct {
    int rate;               /* particles / second */
    float life;
    float speed_min, speed_max;
    float spread;           /* degrees */
    float angle;
    float size_min, size_max;
    Color c0, c1;
    Vec2 gravity;
    bool playing;
    bool burst;             /* one-shot burst when triggered */
    float acc;
} Emitter;

typedef struct {
    bool alive;
    char name[40];
    int parent;
    int first_child;
    int next_sibling;

    Vec2 pos;
    Vec2 scale;
    float rot;
    Vec2 size;
    Vec2 anchor;
    Color tint;
    bool visible;
    int z;
    char tag[24];

    int kind;
    /* sprite */
    int tex;
    Rect uv;
    bool flip_x, flip_y;
    SpriteAnim anim;
    /* label */
    char text[128];
    int font_tex;
    float font_scale;
    int align;
    bool shadow;
    /* tilemap */
    Tilemap tm;
    /* particles */
    Emitter em;
    /* physics */
    bool has_body;
    PhysBody body;
    /* script */
    int script;
} Node;

typedef enum {
    TWEEN_X = 0, TWEEN_Y, TWEEN_ROT, TWEEN_SCALE, TWEEN_ALPHA
} TweenProp;

typedef struct {
    bool alive;
    int node;
    int prop;
    float from, to;
    float dur, t;
    bool loop, yoyo;
    int dir;
} Tween;

typedef struct {
    Node nodes[F2D_MAX_NODES];
    int count;
    Particle particles[F2D_MAX_PARTICLES];
    int particle_cursor;
    Tween tweens[F2D_MAX_TWEENS];
    char name[64];
    Color bg;
    Vec2 gravity;
    int next_id;             /* debug: monotonically increasing stamp */
    bool simulate;
} Scene;

void f2d_scene_init(Scene* s);
void f2d_scene_clear(Scene* s);

int f2d_node_add(Scene* s, const char* name, float x, float y);
void f2d_node_remove(Scene* s, int idx);
int f2d_node_find(Scene* s, const char* name);
int f2d_node_find_tag(Scene* s, const char* tag, int start);
void f2d_node_set_parent(Scene* s, int child, int parent);
Mat3 f2d_node_world_matrix(Scene* s, int idx);
Vec2 f2d_node_world_pos(Scene* s, int idx);
Rect f2d_node_world_rect(Scene* s, int idx);
int f2d_node_pick(Scene* s, Vec2 world, bool skip_tilemap);

void f2d_tilemap_resize(Tilemap* t, int cols, int rows);
void f2d_tilemap_free(Tilemap* t);

void f2d_scene_update(Scene* s, float dt);
void f2d_scene_draw(Scene* s, void* renderer);

/* tween */
void f2d_tween_add(Scene* s, int node, int prop, float to, float dur, bool loop, bool yoyo);

/* particles */
void f2d_emitter_burst(Scene* s, int node, int count);

/* serialization */
void f2d_scene_to_json(Scene* s, StrBuf* out);
bool f2d_scene_from_json(Scene* s, const JsonValue* root);

#endif /* F2D_SCENE_H */