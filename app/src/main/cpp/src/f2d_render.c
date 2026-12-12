/* ============================================================
 * Forge2D :: f2d_render.c
 * ============================================================ */
#include "f2d_render.h"

#include <GLES3/gl3.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "f2d_core.h"

typedef struct {
    float x, y, u, v;
    float r, g, b, a;
} Vertex;

static const char* VS_SRC =
    "#version 300 es\n"
    "layout(location=0) in vec2 a_pos;\n"
    "layout(location=1) in vec2 a_uv;\n"
    "layout(location=2) in vec4 a_color;\n"
    "uniform mat4 u_proj;\n"
    "out vec2 v_uv;\n"
    "out vec4 v_color;\n"
    "void main(){\n"
    "  v_uv = a_uv; v_color = a_color;\n"
    "  gl_Position = u_proj * vec4(a_pos, 0.0, 1.0);\n"
    "}\n";

static const char* FS_SRC =
    "#version 300 es\n"
    "precision mediump float;\n"
    "in vec2 v_uv;\n"
    "in vec4 v_color;\n"
    "uniform sampler2D u_tex;\n"
    "out vec4 fragColor;\n"
    "void main(){\n"
    "  vec4 t = texture(u_tex, v_uv);\n"
    "  fragColor = t * v_color;\n"
    "}\n";

static Vertex* g_verts = NULL;
static unsigned int* g_indices = NULL;
static Renderer* g_active = NULL;

int f2d_tex_lookup(const char* name) {
    if (!g_active || !name) return -1;
    return f2d_render_find_tex(g_active, name);
}

int f2d_tex_name_of(int id, char* out, int cap) {
    if (!g_active || id <= 0) return 0;
    for (int i = 0; i < g_active->tex_count; i++) {
        if (g_active->tex[i].id == (unsigned int)id) {
            if (out && cap > 0) snprintf(out, (size_t)cap, "%s", g_active->tex[i].name);
            return 1;
        }
    }
    return 0;
}

static unsigned int compile_shader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, NULL);
    glCompileShader(s);
    GLint ok = 0;
    glGetShaderiv(s, GL_COMPILE_STATUS, &ok);
    if (!ok) {
        char log[512];
        glGetShaderInfoLog(s, sizeof(log), NULL, log);
        f2d_log(F2D_LOG_ERROR, "shader compile failed: %s", log);
        glDeleteShader(s);
        return 0;
    }
    return s;
}

int f2d_render_init(Renderer* r) {
    memset(r, 0, sizeof(Renderer));
    g_active = r;
    GLuint vs = compile_shader(GL_VERTEX_SHADER, VS_SRC);
    GLuint fs = compile_shader(GL_FRAGMENT_SHADER, FS_SRC);
    if (!vs || !fs) return 0;
    r->prog = glCreateProgram();
    glAttachShader(r->prog, vs);
    glAttachShader(r->prog, fs);
    glLinkProgram(r->prog);
    GLint linked = 0;
    glGetProgramiv(r->prog, GL_LINK_STATUS, &linked);
    if (!linked) {
        char log[512];
        glGetProgramInfoLog(r->prog, sizeof(log), NULL, log);
        f2d_log(F2D_LOG_ERROR, "program link failed: %s", log);
        return 0;
    }
    glDeleteShader(vs);
    glDeleteShader(fs);
    r->u_proj = glGetUniformLocation(r->prog, "u_proj");

    glGenVertexArrays(1, &r->vao);
    glBindVertexArray(r->vao);
    glGenBuffers(1, &r->vbo);
    glBindBuffer(GL_ARRAY_BUFFER, r->vbo);
    glBufferData(GL_ARRAY_BUFFER, sizeof(Vertex) * F2D_MAX_QUADS * 4, NULL, GL_DYNAMIC_DRAW);
    glGenBuffers(1, &r->ibo);
    glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, r->ibo);
    g_indices = (unsigned int*)malloc(sizeof(unsigned int) * F2D_MAX_QUADS * 6);
    for (int i = 0; i < F2D_MAX_QUADS; i++) {
        unsigned int b = (unsigned int)(i * 4);
        g_indices[i * 6 + 0] = b + 0;
        g_indices[i * 6 + 1] = b + 1;
        g_indices[i * 6 + 2] = b + 2;
        g_indices[i * 6 + 3] = b + 0;
        g_indices[i * 6 + 4] = b + 2;
        g_indices[i * 6 + 5] = b + 3;
    }
    glBufferData(GL_ELEMENT_ARRAY_BUFFER, sizeof(unsigned int) * F2D_MAX_QUADS * 6, g_indices, GL_STATIC_DRAW);
    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(sizeof(float) * 2));
    glEnableVertexAttribArray(2);
    glVertexAttribPointer(2, 4, GL_FLOAT, GL_FALSE, sizeof(Vertex), (void*)(sizeof(float) * 4));
    glBindVertexArray(0);

    g_verts = (Vertex*)malloc(sizeof(Vertex) * F2D_MAX_QUADS * 4);

    /* 1x1 white, premultiplied */
    unsigned char white[4] = {255, 255, 255, 255};
    r->white_tex = (unsigned int)f2d_render_upload(r, white, 1, 1, -1);

    glDisable(GL_DEPTH_TEST);
    glDisable(GL_CULL_FACE);
    glEnable(GL_BLEND);
    glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA); /* premultiplied alpha */
    f2d_log(F2D_LOG_INFO, "render: GLES %s", (const char*)glGetString(GL_VERSION));
    return 1;
}

void f2d_render_shutdown(Renderer* r) {
    if (r->prog) glDeleteProgram(r->prog);
    if (r->vao) glDeleteVertexArrays(1, &r->vao);
    if (r->vbo) glDeleteBuffers(1, &r->vbo);
    if (r->ibo) glDeleteBuffers(1, &r->ibo);
    if (g_verts) { free(g_verts); g_verts = NULL; }
    if (g_indices) { free(g_indices); g_indices = NULL; }
    memset(r, 0, sizeof(Renderer));
}

int f2d_render_upload(Renderer* r, const unsigned char* rgba, int w, int h, int reuse_id) {
    GLuint id = 0;
    if (reuse_id > 0) {
        id = (GLuint)reuse_id;
    } else {
        glGenTextures(1, &id);
    }
    glBindTexture(GL_TEXTURE_2D, id);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);
    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba);

    int found = -1;
    for (int i = 0; i < r->tex_count; i++) {
        if (r->tex[i].id == (unsigned int)reuse_id) { found = i; break; }
    }
    if (found >= 0) {
        r->tex[found].w = w;
        r->tex[found].h = h;
    } else if (r->tex_count < F2D_MAX_TEXTURES) {
        r->tex[r->tex_count].id = (unsigned int)id;
        r->tex[r->tex_count].w = w;
        r->tex[r->tex_count].h = h;
        r->tex[r->tex_count].refs = 1;
        r->tex_count++;
    }
    return (int)id;
}

int f2d_render_upload_named(Renderer* r, const char* name, const unsigned char* rgba, int w, int h) {
    int existing = -1;
    for (int i = 0; i < r->tex_count; i++) {
        if (name && r->tex[i].name[0] && strcmp(r->tex[i].name, name) == 0) {
            existing = (int)r->tex[i].id;
            break;
        }
    }
    int id = f2d_render_upload(r, rgba, w, h, existing);
    for (int i = 0; i < r->tex_count; i++) {
        if (r->tex[i].id == (unsigned int)id) {
            snprintf(r->tex[i].name, sizeof(r->tex[i].name), "%s", name ? name : "");
            break;
        }
    }
    return id;
}

int f2d_render_find_tex(Renderer* r, const char* name) {
    if (!name || !name[0]) return -1;
    for (int i = 0; i < r->tex_count; i++) {
        if (r->tex[i].name[0] && strcmp(r->tex[i].name, name) == 0) return (int)r->tex[i].id;
    }
    return -1;
}

void f2d_render_delete_texture(Renderer* r, int id) {
    if (id <= 0) return;
    GLuint gid = (GLuint)id;
    glDeleteTextures(1, &gid);
    for (int i = 0; i < r->tex_count; i++) {
        if (r->tex[i].id == (unsigned int)id) {
            for (int j = i; j < r->tex_count - 1; j++) r->tex[j] = r->tex[j + 1];
            r->tex_count--;
            break;
        }
    }
}

F2DTexInfo* f2d_render_texinfo(Renderer* r, int id) {
    for (int i = 0; i < r->tex_count; i++) {
        if (r->tex[i].id == (unsigned int)id) return &r->tex[i];
    }
    return NULL;
}

static void flush(Renderer* r) {
    if (r->quad_count == 0) return;
    glUseProgram(r->prog);
    glUniformMatrix4fv(r->u_proj, 1, GL_FALSE, r->proj);
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D, r->cur_tex);
    glBindVertexArray(r->vao);
    glBindBuffer(GL_ARRAY_BUFFER, r->vbo);
    glBufferSubData(GL_ARRAY_BUFFER, 0, (GLsizeiptr)(sizeof(Vertex) * 4 * r->quad_count), g_verts);
    glDrawElements(GL_TRIANGLES, r->quad_count * 6, GL_UNSIGNED_INT, 0);
    glBindVertexArray(0);
    r->draw_calls++;
    r->quads_drawn += r->quad_count;
    r->quad_count = 0;
}

void f2d_render_begin(Renderer* r, int fb_w, int fb_h, float cam_x, float cam_y, float zoom) {
    r->width = fb_w;
    r->height = fb_h;
    r->cam_x = cam_x;
    r->cam_y = cam_y;
    r->zoom = zoom < 0.05f ? 0.05f : zoom;
    r->quad_count = 0;
    r->draw_calls = 0;
    r->quads_drawn = 0;
    r->cur_tex = r->white_tex;

    glViewport(0, 0, fb_w, fb_h);
    glClearColor(0.02f, 0.024f, 0.035f, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);

    float half_w = (float)fb_w * 0.5f / r->zoom;
    float half_h = (float)fb_h * 0.5f / r->zoom;
    mat4_ortho(r->proj, cam_x - half_w, cam_x + half_w, cam_y + half_h, cam_y - half_h);
}

void f2d_render_end(Renderer* r) { flush(r); }

static void set_tex(Renderer* r, unsigned int tex) {
    if (tex == 0) tex = r->white_tex;
    if (r->quad_count == 0) {
        r->cur_tex = tex;
        return;
    }
    if (r->cur_tex != tex) {
        flush(r);
        r->cur_tex = tex;
    }
}

static inline void put_vertex(Vertex* v, float x, float y, float u, float vv, Color c) {
    v->x = x; v->y = y; v->u = u; v->v = vv;
    /* premultiply */
    v->r = c.r * c.a; v->g = c.g * c.a; v->b = c.b * c.a; v->a = c.a;
}

static void push_quad(Renderer* r, Vec2 a, Vec2 b, Vec2 c, Vec2 d, unsigned int tex,
                      Rect uv, Color tint) {
    if (r->quad_count >= F2D_MAX_QUADS) flush(r);
    set_tex(r, tex);
    if (r->quad_count >= F2D_MAX_QUADS) flush(r);
    Vertex* v = &g_verts[r->quad_count * 4];
    put_vertex(&v[0], a.x, a.y, uv.x, uv.y, tint);
    put_vertex(&v[1], b.x, b.y, uv.x + uv.w, uv.y, tint);
    put_vertex(&v[2], c.x, c.y, uv.x + uv.w, uv.y + uv.h, tint);
    put_vertex(&v[3], d.x, d.y, uv.x, uv.y + uv.h, tint);
    r->quad_count++;
}

void f2d_draw_sprite(Renderer* r, int tex, Mat3 m, Vec2 size, Rect uv, Color tint, bool flip_x, bool flip_y) {
    float u0 = uv.x, v0 = uv.y, u1 = uv.x + uv.w, v1 = uv.y + uv.h;
    if (flip_x) { float t = u0; u0 = u1; u1 = t; }
    if (flip_y) { float t = v0; v0 = v1; v1 = t; }
    Vec2 a = mat3_apply(m, v2(0, 0));
    Vec2 b = mat3_apply(m, v2(size.x, 0));
    Vec2 c = mat3_apply(m, v2(size.x, size.y));
    Vec2 d = mat3_apply(m, v2(0, size.y));
    if (r->quad_count >= F2D_MAX_QUADS) flush(r);
    set_tex(r, tex > 0 ? (unsigned)tex : r->white_tex);
    if (r->quad_count >= F2D_MAX_QUADS) flush(r);
    Vertex* v = &g_verts[r->quad_count * 4];
    put_vertex(&v[0], a.x, a.y, u0, v0, tint);
    put_vertex(&v[1], b.x, b.y, u1, v0, tint);
    put_vertex(&v[2], c.x, c.y, u1, v1, tint);
    put_vertex(&v[3], d.x, d.y, u0, v1, tint);
    r->quad_count++;
}

void f2d_draw_quad(Renderer* r, Vec2 a, Vec2 b, Vec2 c, Vec2 d, int tex, Rect uv, Color tint) {
    push_quad(r, a, b, c, d, tex > 0 ? (unsigned)tex : r->white_tex, uv, tint);
}

void f2d_draw_rect(Renderer* r, Rect rect, float rot, Color c) {
    Mat3 m = mat3_make(1, 1, rot, rect.x + rect.w * 0.5f, rect.y + rect.h * 0.5f);
    Mat3 t = mat3_make(1, 1, 0, -rect.w * 0.5f, -rect.h * 0.5f);
    Mat3 full = mat3_mul(m, t);
    f2d_draw_sprite(r, -1, full, v2(rect.w, rect.h), (Rect){0, 0, 1, 1}, c, false, false);
}

void f2d_draw_line(Renderer* r, Vec2 a, Vec2 b, float thickness, Color c) {
    Vec2 dir = v2_sub(b, a);
    float len = v2_len(dir);
    if (len < 0.0001f) return;
    Vec2 n = v2(-dir.y / len * thickness * 0.5f, dir.x / len * thickness * 0.5f);
    push_quad(r, v2_add(a, n), v2_add(b, n), v2_sub(b, n), v2_sub(a, n), r->white_tex, (Rect){0, 0, 1, 1}, c);
}

void f2d_draw_rect_outline(Renderer* r, Rect rect, float rot, float thickness, Color c) {
    Mat3 m = mat3_make(1, 1, rot, rect.x + rect.w * 0.5f, rect.y + rect.h * 0.5f);
    Vec2 p0 = mat3_apply(m, v2(-rect.w * 0.5f, -rect.h * 0.5f));
    Vec2 p1 = mat3_apply(m, v2(rect.w * 0.5f, -rect.h * 0.5f));
    Vec2 p2 = mat3_apply(m, v2(rect.w * 0.5f, rect.h * 0.5f));
    Vec2 p3 = mat3_apply(m, v2(-rect.w * 0.5f, rect.h * 0.5f));
    f2d_draw_line(r, p0, p1, thickness, c);
    f2d_draw_line(r, p1, p2, thickness, c);
    f2d_draw_line(r, p2, p3, thickness, c);
    f2d_draw_line(r, p3, p0, thickness, c);
}

void f2d_draw_circle(Renderer* r, Vec2 center, float radius, Color c, int segments) {
    if (segments < 6) segments = 6;
    for (int i = 0; i < segments; i++) {
        float a0 = (float)i / (float)segments * F2D_TAU;
        float a1 = (float)(i + 1) / (float)segments * F2D_TAU;
        Vec2 p0 = v2(center.x + cosf(a0) * radius, center.y + sinf(a0) * radius);
        Vec2 p1 = v2(center.x + cosf(a1) * radius, center.y + sinf(a1) * radius);
        push_quad(r, center, p0, p1, p1, r->white_tex, (Rect){0.5f, 0.5f, 0, 0}, c);
    }
}

void f2d_draw_text(Renderer* r, int font_tex, Vec2 pos, const char* text, float scale, Color c, int align) {
    if (!text || !text[0]) return;
    F2DTexInfo* info = f2d_render_texinfo(r, font_tex);
    if (!info || info->w <= 0) return;
    float cw = (float)info->w / (float)F2D_FONT_COLS * scale;
    float ch = (float)info->h / (float)F2D_FONT_ROWS * scale;
    float cw_n = 1.0f / (float)F2D_FONT_COLS;
    float ch_n = 1.0f / (float)F2D_FONT_ROWS;
    float total = 0;
    for (const char* p = text; *p; p++) total += cw;
    float x = pos.x;
    if (align == 1) x -= total * 0.5f;
    else if (align == 2) x -= total;
    for (const char* p = text; *p; p++) {
        unsigned char ch_ = (unsigned char)*p;
        if (ch_ < 32 || ch_ >= 32 + F2D_FONT_COLS * F2D_FONT_ROWS) { x += cw; continue; }
        if (ch_ != ' ') {
            int gi = ch_ - 32;
            int col = gi % F2D_FONT_COLS;
            int row = gi / F2D_FONT_COLS;
            Rect uv = {(float)col * cw_n, (float)row * ch_n, cw_n, ch_n};
            Mat3 m = mat3_make(1, 1, 0, x, pos.y);
            f2d_draw_sprite(r, font_tex, m, v2(cw, ch), uv, c, false, false);
        }
        x += cw;
    }
}