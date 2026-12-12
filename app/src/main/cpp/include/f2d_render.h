/* ============================================================
 * Forge2D :: f2d_render.h
 * GLES 3.0 sprite batcher: one draw call per texture, premultiplied
 * alpha, orbitable ortho camera, quad / sprite / line / circle / text.
 * ============================================================ */
#ifndef F2D_RENDER_H
#define F2D_RENDER_H

#include "f2d_math.h"

#define F2D_MAX_QUADS 8192
#define F2D_MAX_TEXTURES 256
#define F2D_FONT_COLS 16
#define F2D_FONT_ROWS 6

typedef struct {
    unsigned int id;
    int w, h;
    int refs;
    char name[32];
} F2DTexInfo;

typedef struct {
    unsigned int prog;
    int u_proj;
    unsigned int vao;
    unsigned int vbo;
    unsigned int ibo;
    int quad_count;
    unsigned int cur_tex;
    unsigned int white_tex;
    F2DTexInfo tex[F2D_MAX_TEXTURES];
    int tex_count;
    float proj[16];
    int width, height;
    float cam_x, cam_y, zoom;
    int draw_calls;
    int quads_drawn;
    int stats_reset;
} Renderer;

int  f2d_render_init(Renderer* r);
void f2d_render_shutdown(Renderer* r);
void f2d_render_begin(Renderer* r, int fb_w, int fb_h, float cam_x, float cam_y, float zoom);
void f2d_render_end(Renderer* r);

int  f2d_render_upload(Renderer* r, const unsigned char* rgba, int w, int h, int reuse_id);
int  f2d_render_upload_named(Renderer* r, const char* name, const unsigned char* rgba, int w, int h);
int  f2d_render_find_tex(Renderer* r, const char* name);
int  f2d_tex_name_of(int id, char* out, int cap);
int  f2d_tex_lookup(const char* name);
void f2d_render_delete_texture(Renderer* r, int id);
F2DTexInfo* f2d_render_texinfo(Renderer* r, int id);

void f2d_draw_sprite(Renderer* r, int tex, Mat3 m, Vec2 size, Rect uv, Color tint, bool flip_x, bool flip_y);
void f2d_draw_quad(Renderer* r, Vec2 a, Vec2 b, Vec2 c, Vec2 d, int tex, Rect uv, Color tint);
void f2d_draw_rect(Renderer* r, Rect rect, float rot, Color c);
void f2d_draw_rect_outline(Renderer* r, Rect rect, float rot, float thickness, Color c);
void f2d_draw_line(Renderer* r, Vec2 a, Vec2 b, float thickness, Color c);
void f2d_draw_circle(Renderer* r, Vec2 center, float radius, Color c, int segments);
void f2d_draw_text(Renderer* r, int font_tex, Vec2 pos, const char* text, float scale, Color c, int align);

#endif /* F2D_RENDER_H */