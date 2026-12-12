/* ============================================================
 * Forge2D :: f2d_core.c
 * ============================================================ */
#include "f2d_core.h"

#include <time.h>

/* ============================================================
 * Logging: fixed ring of lines, drained by the Kotlin console panel.
 * ============================================================ */
#define LOG_LINES 256
#define LOG_LINE_LEN 200

static char g_log_ring[LOG_LINES][LOG_LINE_LEN];
static int g_log_head = 0;   /* next write slot */
static int g_log_tail = 0;   /* next unread slot */
static int g_log_count = 0;
static StrBuf g_log_drain_buf;
static int g_log_drain_ready = 0;

void f2d_log(int level, const char* fmt, ...) {
    char line[LOG_LINE_LEN];
    const char* tag = level == F2D_LOG_ERROR ? "[E] " : (level == F2D_LOG_WARN ? "[W] " : "[I] ");
    int n = snprintf(line, sizeof(line), "%s", tag);
    va_list ap;
    va_start(ap, fmt);
    int m = vsnprintf(line + n, sizeof(line) - (size_t)n, fmt, ap);
    va_end(ap);
    (void)m;
    int idx = g_log_head;
    memcpy(g_log_ring[idx], line, LOG_LINE_LEN);
    g_log_ring[idx][LOG_LINE_LEN - 1] = '\0';
    g_log_head = (g_log_head + 1) % LOG_LINES;
    if (g_log_count < LOG_LINES) {
        g_log_count++;
    } else {
        g_log_tail = (g_log_tail + 1) % LOG_LINES;
    }
}

void f2d_log_clear(void) {
    g_log_head = g_log_tail = g_log_count = 0;
    sb_clear(&g_log_drain_buf);
    g_log_drain_ready = 0;
}

const char* f2d_log_drain(void) {
    if (!g_log_drain_ready) {
        sb_init(&g_log_drain_buf);
        g_log_drain_ready = 1;
    }
    sb_clear(&g_log_drain_buf);
    while (g_log_count > 0) {
        sb_puts(&g_log_drain_buf, g_log_ring[g_log_tail]);
        sb_putc(&g_log_drain_buf, '\n');
        g_log_tail = (g_log_tail + 1) % LOG_LINES;
        g_log_count--;
    }
    if (g_log_drain_buf.len == 0) sb_puts(&g_log_drain_buf, "");
    return g_log_drain_buf.data;
}

void f2d_log_mark(const char* tag) { f2d_log(F2D_LOG_INFO, "--- %s ---", tag); }

/* ============================================================
 * String builder
 * ============================================================ */
static void sb_reserve(StrBuf* sb, int extra) {
    if (sb->data == NULL) {
        sb->cap = 256;
        sb->len = 0;
        sb->data = (char*)malloc((size_t)sb->cap);
        sb->data[0] = '\0';
    }
    if (sb->len + extra + 1 > sb->cap) {
        int cap = sb->cap;
        while (cap < sb->len + extra + 1) cap *= 2;
        sb->data = (char*)realloc(sb->data, (size_t)cap);
        sb->cap = cap;
    }
}

void sb_init(StrBuf* sb) {
    sb->data = NULL;
    sb->len = 0;
    sb->cap = 0;
    sb_reserve(sb, 64);
    sb->data[0] = '\0';
}

void sb_free(StrBuf* sb) {
    if (sb->data) free(sb->data);
    sb->data = NULL;
    sb->len = sb->cap = 0;
}

void sb_clear(StrBuf* sb) {
    if (!sb->data) {
        sb_init(sb);
        return;
    }
    sb->len = 0;
    sb->data[0] = '\0';
}

void sb_puts(StrBuf* sb, const char* s) {
    if (!s) return;
    int n = (int)strlen(s);
    sb_reserve(sb, n);
    memcpy(sb->data + sb->len, s, (size_t)n);
    sb->len += n;
    sb->data[sb->len] = '\0';
}

void sb_putc(StrBuf* sb, char c) {
    sb_reserve(sb, 1);
    sb->data[sb->len++] = c;
    sb->data[sb->len] = '\0';
}

void sb_printf(StrBuf* sb, const char* fmt, ...) {
    char tmp[1024];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(tmp, sizeof(tmp), fmt, ap);
    va_end(ap);
    sb_puts(sb, tmp);
}

void sb_putf(StrBuf* sb, float v) {
    char tmp[32];
    snprintf(tmp, sizeof(tmp), "%.3f", v);
    /* strip trailing zeros */
    int n = (int)strlen(tmp);
    while (n > 1 && tmp[n - 1] == '0') tmp[--n] = '\0';
    if (n > 1 && tmp[n - 1] == '.') tmp[--n] = '\0';
    sb_puts(sb, tmp);
}

void sb_putf2(StrBuf* sb, float v) {
    char tmp[32];
    snprintf(tmp, sizeof(tmp), "%.2f", v);
    sb_puts(sb, tmp);
}

void sb_json_escaped(StrBuf* sb, const char* s) {
    if (!s) { sb_puts(sb, "\"\""); return; }
    sb_putc(sb, '"');
    for (const char* p = s; *p; p++) {
        unsigned char c = (unsigned char)*p;
        switch (c) {
            case '"': sb_puts(sb, "\\\""); break;
            case '\\': sb_puts(sb, "\\\\"); break;
            case '\n': sb_puts(sb, "\\n"); break;
            case '\r': sb_puts(sb, "\\r"); break;
            case '\t': sb_puts(sb, "\\t"); break;
            default:
                if (c < 0x20) {
                    sb_printf(sb, "\\u%04x", c);
                } else {
                    sb_putc(sb, (char)c);
                }
                break;
        }
    }
    sb_putc(sb, '"');
}

char* sb_take(StrBuf* sb) {
    char* out = sb->data;
    sb->data = NULL;
    sb->len = sb->cap = 0;
    sb_init(sb);
    if (!out) out = f2d_strdup("");
    return out;
}

/* ============================================================
 * Arena
 * ============================================================ */
struct ArenaBlock {
    ArenaBlock* next;
    size_t used;
    size_t size;
    /* data follows */
};

static size_t arena_capacity(const ArenaBlock* b) { return b->size; }

void arena_init(Arena* a, size_t block_size) {
    a->head = NULL;
    a->block_size = block_size < 4096 ? 4096 : block_size;
}

void* arena_alloc(Arena* a, size_t size) {
    size = (size + 15u) & ~(size_t)15u;
    ArenaBlock* b = a->head;
    if (b == NULL || b->used + size > arena_capacity(b)) {
        size_t bs = a->block_size;
        if (size + sizeof(ArenaBlock) > bs) bs = size + sizeof(ArenaBlock);
        ArenaBlock* nb = (ArenaBlock*)malloc(sizeof(ArenaBlock) + bs);
        if (!nb) return NULL;
        nb->next = a->head;
        nb->used = 0;
        nb->size = bs;
        a->head = nb;
        b = nb;
    }
    void* p = (char*)(b + 1) + b->used;
    b->used += size;
    return p;
}

void arena_reset(Arena* a) {
    ArenaBlock* b = a->head;
    while (b) {
        b->used = 0;
        b = b->next;
    }
}

void arena_destroy(Arena* a) {
    ArenaBlock* b = a->head;
    while (b) {
        ArenaBlock* n = b->next;
        free(b);
        b = n;
    }
    a->head = NULL;
}

/* ============================================================
 * Utilities
 * ============================================================ */
char* f2d_strdup(const char* s) {
    if (!s) return NULL;
    size_t n = strlen(s);
    char* out = (char*)malloc(n + 1);
    if (!out) return NULL;
    memcpy(out, s, n + 1);
    return out;
}

uint32_t f2d_hash(const char* s) {
    uint32_t h = 2166136261u;
    if (!s) return 0;
    while (*s) {
        h ^= (uint32_t)(unsigned char)*s++;
        h *= 16777619u;
    }
    return h;
}

static int hex_val(char c) {
    if (c >= '0' && c <= '9') return c - '0';
    if (c >= 'a' && c <= 'f') return c - 'a' + 10;
    if (c >= 'A' && c <= 'F') return c - 'A' + 10;
    return -1;
}

int f2d_color_to_abgr(const char* hex) {
    if (!hex) return 0xFFFFFFFF;
    if (*hex == '#') hex++;
    int len = (int)strlen(hex);
    unsigned int a = 255, r = 255, g = 255, b = 255;
    if (len >= 8) {
        a = (unsigned)((hex_val(hex[0]) << 4) | hex_val(hex[1]));
        r = (unsigned)((hex_val(hex[2]) << 4) | hex_val(hex[3]));
        g = (unsigned)((hex_val(hex[4]) << 4) | hex_val(hex[5]));
        b = (unsigned)((hex_val(hex[6]) << 4) | hex_val(hex[7]));
    } else if (len >= 6) {
        r = (unsigned)((hex_val(hex[0]) << 4) | hex_val(hex[1]));
        g = (unsigned)((hex_val(hex[2]) << 4) | hex_val(hex[3]));
        b = (unsigned)((hex_val(hex[4]) << 4) | hex_val(hex[5]));
    }
    /* stored as bytes in memory order R,G,B,A -> little endian int ABGR */
    return (int)((a << 24) | (b << 16) | (g << 8) | r);
}