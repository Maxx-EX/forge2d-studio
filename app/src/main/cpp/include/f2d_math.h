/* ============================================================
 * Forge2D :: f2d_math.h
 * Generation-3 self-developed 2D engine :: math layer
 * --------------------------------------------
 * Pure C11, no dependencies. Affine 2x3 transforms only, because
 * a 2D engine that carries 4x4 math around is a 3D engine in denial.
 * ============================================================ */
#ifndef F2D_MATH_H
#define F2D_MATH_H

#include <math.h>
#include <stdbool.h>
#include <stdint.h>

#define F2D_PI 3.14159265358979323846
#define F2D_TAU (F2D_PI * 2.0)
#define F2D_DEG2RAD(d) ((d) * (F2D_PI / 180.0))
#define F2D_RAD2DEG(r) ((r) * (180.0 / F2D_PI))

typedef struct { float x, y; } Vec2;

typedef struct { float r, g, b, a; } Color;

/* Row-major 2x3 affine transform:
 *   | m0 m2 m4 |
 *   | m1 m3 m5 |
 *   | 0  0  1  |
 */
typedef struct { float m[6]; } Mat3;

typedef struct { float x, y, w, h; } Rect;

static inline Vec2 v2(float x, float y) { Vec2 v; v.x = x; v.y = y; return v; }
static inline Vec2 v2_add(Vec2 a, Vec2 b) { return v2(a.x + b.x, a.y + b.y); }
static inline Vec2 v2_sub(Vec2 a, Vec2 b) { return v2(a.x - b.x, a.y - b.y); }
static inline Vec2 v2_mul(Vec2 a, float s) { return v2(a.x * s, a.y * s); }
static inline float v2_dot(Vec2 a, Vec2 b) { return a.x * b.x + a.y * b.y; }
static inline float v2_len(Vec2 a) { return sqrtf(a.x * a.x + a.y * a.y); }
static inline Vec2 v2_norm(Vec2 a) {
    float l = v2_len(a);
    if (l < 1e-6f) return v2(0, 0);
    return v2(a.x / l, a.y / l);
}

static inline Color rgba(float r, float g, float b, float a) {
    Color c; c.r = r; c.g = g; c.b = b; c.a = a; return c;
}

static inline float f2d_absf(float v) { return v < 0 ? -v : v; }
static inline float f2d_minf(float a, float b) { return a < b ? a : b; }
static inline float f2d_maxf(float a, float b) { return a > b ? a : b; }
static inline float f2d_clampf(float v, float lo, float hi) {
    return v < lo ? lo : (v > hi ? hi : v);
}
static inline float f2d_lerpf(float a, float b, float t) { return a + (b - a) * t; }
static inline int f2d_clampi(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

static inline Mat3 mat3_identity(void) {
    Mat3 r; r.m[0] = 1; r.m[1] = 0; r.m[2] = 0; r.m[3] = 1; r.m[4] = 0; r.m[5] = 0; return r;
}

static inline Mat3 mat3_make(float sx, float sy, float rot, float tx, float ty) {
    float c = cosf(rot), s = sinf(rot);
    Mat3 r;
    r.m[0] = c * sx;  r.m[1] = s * sx;
    r.m[2] = -s * sy; r.m[3] = c * sy;
    r.m[4] = tx;      r.m[5] = ty;
    return r;
}

/* out = a * b  (apply b first, then a) */
static inline Mat3 mat3_mul(Mat3 a, Mat3 b) {
    Mat3 r;
    r.m[0] = a.m[0] * b.m[0] + a.m[2] * b.m[1];
    r.m[1] = a.m[1] * b.m[0] + a.m[3] * b.m[1];
    r.m[2] = a.m[0] * b.m[2] + a.m[2] * b.m[3];
    r.m[3] = a.m[1] * b.m[2] + a.m[3] * b.m[3];
    r.m[4] = a.m[0] * b.m[4] + a.m[2] * b.m[5] + a.m[4];
    r.m[5] = a.m[1] * b.m[4] + a.m[3] * b.m[5] + a.m[5];
    return r;
}

static inline Vec2 mat3_apply(Mat3 m, Vec2 p) {
    return v2(m.m[0] * p.x + m.m[2] * p.y + m.m[4],
              m.m[1] * p.x + m.m[3] * p.y + m.m[5]);
}

/* Column-major 4x4 orthographic projection for GLES (maps world -> clip). */
static inline void mat4_ortho(float out[16], float left, float right, float bottom, float top) {
    float rl = (right - left);
    float tb = (top - bottom);
    for (int i = 0; i < 16; i++) out[i] = 0.0f;
    out[0] = 2.0f / rl;
    out[5] = 2.0f / tb;
    out[10] = -1.0f;
    out[12] = -(right + left) / rl;
    out[13] = -(top + bottom) / tb;
    out[15] = 1.0f;
}

static inline bool rect_overlap(Rect a, Rect b) {
    if (a.x > b.x + b.w || b.x > a.x + a.w) return false;
    if (a.y > b.y + b.h || b.y > a.y + a.h) return false;
    return true;
}

static inline bool rect_contains(Rect r, Vec2 p) {
    return p.x >= r.x && p.x <= r.x + r.w && p.y >= r.y && p.y <= r.y + r.h;
}

static inline float ease_out_cubic(float t) {
    float f = 1.0f - f2d_clampf(t, 0, 1);
    return 1.0f - f * f * f;
}
static inline float ease_in_out_sine(float t) {
    return -(cosf(F2D_PI * f2d_clampf(t, 0, 1)) - 1.0f) / 2.0f;
}

#endif /* F2D_MATH_H */