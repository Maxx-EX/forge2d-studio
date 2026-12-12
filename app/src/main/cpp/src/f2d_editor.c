/* ============================================================
 * Forge2D :: f2d_editor.c
 * Native services for the editor: the highlighter, the completion
 * engine and tilemap authoring. Kept in C because they run on every
 * keystroke and on every drag frame.
 * ============================================================ */
#include "f2d_editor.h"

#include <ctype.h>
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* ------------------------------------------------------------------ */
/* vocabulary                                                          */
/* ------------------------------------------------------------------ */
static const char* const KWORDS[] = {
    "on", "if", "else", "while", "var", "let", "return",
    "break", "continue", "and", "or", "not", "true", "false",
    NULL
};

static const char* const EVENTS[] = {
    "start", "update", "collide", "touch", NULL
};

static const char* const BUILTINS[] = {
    /* actions */
    "move", "setpos", "push", "impulse", "scale", "rotate", "tint", "alpha",
    "visible", "show", "hide", "text", "emit", "spawn", "destroy", "log",
    "play", "loop_sound", "restart", "goto_scene",
    "shake", "fade", "time_scale", "cam_bounds", "cam_free",
    /* queries */
    "getx", "gety", "getvx", "getvy", "find_x", "find_y",
    "find_tag_x", "find_tag_y", "tag_count", "dist", "dist_to",
    "action", "overlap", "hits", "count", "pressed", "axis",
    /* math */
    "rand", "abs", "sin", "cos", "floor", "ceil", "round", "sqrt",
    "sign", "min", "max", "clamp",
    /* read-only-ish builtin variables */
    "x", "y", "vx", "vy", "grounded", "ix", "iy", "dt", "time",
    "cam_x", "cam_y", "time_scale", "self", "rot",
    NULL
};

static int in_list(const char* const* list, const char* s, int len) {
    for (int i = 0; list[i]; i++) {
        if ((int)strlen(list[i]) == len && strncmp(list[i], s, (size_t)len) == 0) return 1;
    }
    return 0;
}

static int is_ident_start(int c) { return isalpha(c) || c == '_'; }
static int is_ident(int c) { return isalnum(c) || c == '_'; }

/* ------------------------------------------------------------------ */
/* highlighter                                                         */
/* ------------------------------------------------------------------ */
int f2d_editor_highlight(const char* src, int* out, int max_triples) {
    if (!src || !out || max_triples <= 0) return 0;
    int count = 0;
    int i = 0;
    int after_on = 0;

    while (src[i]) {
        int c = (unsigned char)src[i];

        /* comments: # ... and // ... */
        if (c == '#' || (c == '/' && src[i + 1] == '/')) {
            int start = i;
            while (src[i] && src[i] != '\n') i++;
            if (count < max_triples) {
                out[count * 3 + 0] = start;
                out[count * 3 + 1] = i - start;
                out[count * 3 + 2] = F2D_HL_COMMENT;
                count++;
            }
            continue;
        }

        /* strings */
        if (c == '"' || c == '\'') {
            int quote = c;
            int start = i++;
            while (src[i] && src[i] != quote && src[i] != '\n') {
                if (src[i] == '\\' && src[i + 1]) i++;
                i++;
            }
            if (src[i] == quote) i++;
            if (count < max_triples) {
                out[count * 3 + 0] = start;
                out[count * 3 + 1] = i - start;
                out[count * 3 + 2] = F2D_HL_STRING;
                count++;
            }
            after_on = 0;
            continue;
        }

        /* numbers */
        if (isdigit(c)) {
            int start = i;
            while (isdigit((unsigned char)src[i])) i++;
            if (src[i] == '.') {
                i++;
                while (isdigit((unsigned char)src[i])) i++;
            }
            if (count < max_triples) {
                out[count * 3 + 0] = start;
                out[count * 3 + 1] = i - start;
                out[count * 3 + 2] = F2D_HL_NUMBER;
                count++;
            }
            after_on = 0;
            continue;
        }

        /* identifiers */
        if (is_ident_start(c)) {
            int start = i;
            while (is_ident((unsigned char)src[i])) i++;
            int len = i - start;
            int kind = 0;
            if (in_list(EVENTS, src + start, len) && after_on) kind = F2D_HL_EVENT;
            else if (in_list(KWORDS, src + start, len)) kind = F2D_HL_KEYWORD;
            else if (in_list(BUILTINS, src + start, len)) kind = F2D_HL_BUILTIN;

            if (kind && count < max_triples) {
                out[count * 3 + 0] = start;
                out[count * 3 + 1] = len;
                out[count * 3 + 2] = kind;
                count++;
            }
            after_on = (len == 2 && strncmp(src + start, "on", 2) == 0);
            continue;
        }

        if (c != ' ' && c != '\t' && c != '\n' && c != '\r') after_on = 0;
        i++;
    }
    return count;
}

/* ------------------------------------------------------------------ */
/* completion                                                          */
/* ------------------------------------------------------------------ */
static int name_exists(char names[][32], int n, const char* s) {
    for (int i = 0; i < n; i++) {
        if (strcmp(names[i], s) == 0) return 1;
    }
    return 0;
}

static int ci_prefix(const char* candidate, const char* prefix, int plen) {
    if (plen == 0) return 1;
    for (int i = 0; i < plen; i++) {
        int a = tolower((unsigned char)candidate[i]);
        int b = tolower((unsigned char)prefix[i]);
        if (a != b) return 0;
        if (!candidate[i]) return 0;
    }
    return 1;
}

int f2d_editor_complete(const char* src, int caret, char* buf, int buf_cap, int* kinds, int max_items) {
    if (!src || !buf || !kinds || max_items <= 0) return 0;

    int len = (int)strlen(src);
    if (caret < 0) caret = 0;
    if (caret > len) caret = len;

    /* the word being typed */
    int w0 = caret;
    while (w0 > 0 && is_ident((unsigned char)src[w0 - 1])) w0--;
    char prefix[32];
    int plen = caret - w0;
    if (plen >= 32) plen = 31;
    memcpy(prefix, src + w0, (size_t)plen);
    prefix[plen] = 0;

    /* collect user variables declared with var/let, plus every identifier used */
    char user[128][32];
    int nuser = 0;
    int i = 0;
    while (src[i] && nuser < 128) {
        if (is_ident_start((unsigned char)src[i])) {
            int start = i;
            while (is_ident((unsigned char)src[i])) i++;
            int l = i - start;
            if (l >= 32) continue;
            char tmp[32];
            memcpy(tmp, src + start, (size_t)l);
            tmp[l] = 0;
            if (in_list(KWORDS, tmp, l) || in_list(EVENTS, tmp, l) || in_list(BUILTINS, tmp, l)) continue;
            if (!name_exists(user, nuser, tmp)) {
                memcpy(user[nuser], tmp, sizeof(tmp));
                nuser++;
            }
        } else {
            i++;
        }
    }

    int n = 0;
    int used = 0;

    /* user vars first — most useful while typing */
    for (int k = 0; k < nuser && n < max_items; k++) {
        if (strcmp(user[k], prefix) == 0) continue;
        if (!ci_prefix(user[k], prefix, plen)) continue;
        int need = (int)strlen(user[k]) + 1;
        if (used + need >= buf_cap) break;
        memcpy(buf + used, user[k], (size_t)need);
        used += need;
        kinds[n++] = F2D_CP_VAR;
    }

    /* builtins */
    for (int k = 0; BUILTINS[k] && n < max_items; k++) {
        if (strcmp(BUILTINS[k], prefix) == 0) continue;
        if (!ci_prefix(BUILTINS[k], prefix, plen)) continue;
        int need = (int)strlen(BUILTINS[k]) + 1;
        if (used + need >= buf_cap) break;
        memcpy(buf + used, BUILTINS[k], (size_t)need);
        used += need;
        kinds[n++] = F2D_CP_BUILTIN;
    }

    /* keywords */
    for (int k = 0; KWORDS[k] && n < max_items; k++) {
        if (strcmp(KWORDS[k], prefix) == 0) continue;
        if (!ci_prefix(KWORDS[k], prefix, plen)) continue;
        int need = (int)strlen(KWORDS[k]) + 1;
        if (used + need >= buf_cap) break;
        memcpy(buf + used, KWORDS[k], (size_t)need);
        used += need;
        kinds[n++] = F2D_CP_KEYWORD;
    }

    /* events, only when the previous token was `on` */
    {
        int j = w0 - 1;
        while (j >= 0 && (src[j] == ' ' || src[j] == '\t')) j--;
        if (j >= 1 && src[j] == 'n' && src[j - 1] == 'o') {
            for (int k = 0; EVENTS[k] && n < max_items; k++) {
                if (strcmp(EVENTS[k], prefix) == 0) continue;
                if (!ci_prefix(EVENTS[k], prefix, plen)) continue;
                int need = (int)strlen(EVENTS[k]) + 1;
                if (used + need >= buf_cap) break;
                memcpy(buf + used, EVENTS[k], (size_t)need);
                used += need;
                kinds[n++] = F2D_CP_KEYWORD;
            }
        }
    }

    return n;
}

int f2d_editor_word_at(const char* src, int caret, char* out, int cap) {
    if (!src || !out || cap <= 1) return 0;
    int len = (int)strlen(src);
    if (caret < 0) caret = 0;
    if (caret > len) caret = len;
    int a = caret;
    while (a > 0 && is_ident((unsigned char)src[a - 1])) a--;
    int b = a;
    while (b < len && is_ident((unsigned char)src[b])) b++;
    int l = b - a;
    if (l >= cap) l = cap - 1;
    memcpy(out, src + a, (size_t)l);
    out[l] = 0;
    return l;
}

/* ------------------------------------------------------------------ */
/* tilemap authoring                                                   */
/* ------------------------------------------------------------------ */
static int tm_ready(Node* n) {
    return n && n->alive && n->tm.data && n->tm.cols > 0 && n->tm.rows > 0;
}

int f2d_tile_set(Node* n, int col, int row, int tile) {
    if (!tm_ready(n)) return 0;
    if (col < 0 || row < 0 || col >= n->tm.cols || row >= n->tm.rows) return 0;
    n->tm.data[row * n->tm.cols + col] = (uint8_t)(tile < 0 ? 0 : (tile > 255 ? 255 : tile));
    return 1;
}

int f2d_tile_get(Node* n, int col, int row) {
    if (!tm_ready(n)) return 0;
    if (col < 0 || row < 0 || col >= n->tm.cols || row >= n->tm.rows) return 0;
    return n->tm.data[row * n->tm.cols + col];
}

/* flood fill on 4-neighbours, replacing `replace` with `tile` */
int f2d_tile_fill(Node* n, int col, int row, int tile, int replace) {
    if (!tm_ready(n)) return 0;
    if (col < 0 || row < 0 || col >= n->tm.cols || row >= n->tm.rows) return 0;
    if (tile == replace) return 0;
    int w = n->tm.cols, h = n->tm.rows;
    int total = w * h;
    /* explicit stack on the heap keeps this off the small thread stack */
    int* stack = (int*)malloc(sizeof(int) * (size_t)total);
    if (!stack) return 0;
    int sp = 0, painted = 0;
    stack[sp++] = row * w + col;
    while (sp > 0) {
        int idx = stack[--sp];
        if (n->tm.data[idx] != (uint8_t)replace) continue;
        n->tm.data[idx] = (uint8_t)tile;
        painted++;
        int cx = idx % w, cy = idx / w;
        if (cx > 0) stack[sp++] = idx - 1;
        if (cx + 1 < w) stack[sp++] = idx + 1;
        if (cy > 0) stack[sp++] = idx - w;
        if (cy + 1 < h) stack[sp++] = idx + w;
    }
    free(stack);
    return painted;
}

int f2d_tile_rect(Node* n, int c0, int r0, int c1, int r1, int tile) {
    if (!tm_ready(n)) return 0;
    if (c0 > c1) { int t = c0; c0 = c1; c1 = t; }
    if (r0 > r1) { int t = r0; r0 = r1; r1 = t; }
    if (c0 < 0) c0 = 0;
    if (r0 < 0) r0 = 0;
    if (c1 >= n->tm.cols) c1 = n->tm.cols - 1;
    if (r1 >= n->tm.rows) r1 = n->tm.rows - 1;
    int painted = 0;
    for (int r = r0; r <= r1; r++) {
        for (int c = c0; c <= c1; c++) {
            n->tm.data[r * n->tm.cols + c] = (uint8_t)tile;
            painted++;
        }
    }
    return painted;
}

int f2d_tile_resize(Node* n, int cols, int rows) {
    if (!n || !n->alive) return 0;
    if (cols <= 0 || rows <= 0 || cols > 512 || rows > 512) return 0;
    int need = cols * rows;
    uint8_t* fresh = (uint8_t*)calloc((size_t)need, 1);
    if (!fresh) return 0;
    /* preserve the overlapping region so resizing never eats art */
    if (n->tm.data) {
        int cw = cols < n->tm.cols ? cols : n->tm.cols;
        int ch = rows < n->tm.rows ? rows : n->tm.rows;
        for (int r = 0; r < ch; r++) {
            memcpy(fresh + r * cols, n->tm.data + r * n->tm.cols, (size_t)cw);
        }
    }
    if (n->tm.data) free(n->tm.data);
    n->tm.data = fresh;
    n->tm.cap = need;
    n->tm.cols = cols;
    n->tm.rows = rows;
    n->size = v2((float)cols * n->tm.tile, (float)rows * n->tm.tile);
    return 1;
}

int f2d_tile_count_nonzero(Node* n) {
    if (!tm_ready(n)) return 0;
    int total = n->tm.cols * n->tm.rows;
    int c = 0;
    for (int i = 0; i < total; i++) if (n->tm.data[i]) c++;
    return c;
}

void f2d_tile_world_to_cell(Node* n, float wx, float wy, int* col, int* row) {
    int c = -1, r = -1;
    if (n && n->alive && n->tm.tile > 0.0001f) {
        float lx = wx - n->pos.x;
        float ly = wy - n->pos.y;
        c = (int)floorf(lx / n->tm.tile);
        r = (int)floorf(ly / n->tm.tile);
    }
    if (col) *col = c;
    if (row) *row = r;
}