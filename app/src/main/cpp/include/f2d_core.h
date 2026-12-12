/* ============================================================
 * Forge2D :: f2d_core.h
 * Logging, string builder, arena allocator, small utilities.
 * ============================================================ */
#ifndef F2D_CORE_H
#define F2D_CORE_H

#include <stdarg.h>
#include <stdbool.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

/* ---------------- logging ---------------- */
#define F2D_LOG_INFO 0
#define F2D_LOG_WARN 1
#define F2D_LOG_ERROR 2

void f2d_log(int level, const char* fmt, ...);
/* Returns the pending log lines as one '\n' separated string and clears
 * the read cursor. The pointer stays valid until the next drain. */
const char* f2d_log_drain(void);
void f2d_log_clear(void);
void f2d_log_mark(const char* tag);

/* ---------------- string builder ---------------- */
typedef struct {
    char* data;
    int len;
    int cap;
} StrBuf;

void sb_init(StrBuf* sb);
void sb_free(StrBuf* sb);
void sb_clear(StrBuf* sb);
void sb_puts(StrBuf* sb, const char* s);
void sb_putc(StrBuf* sb, char c);
void sb_printf(StrBuf* sb, const char* fmt, ...);
void sb_putf(StrBuf* sb, float v);       /* compact float, max 3 decimals */
void sb_putf2(StrBuf* sb, float v);      /* 2 decimals */
void sb_json_escaped(StrBuf* sb, const char* s);
char* sb_take(StrBuf* sb);               /* malloc'd copy, sb reset */

/* ---------------- arena ---------------- */
typedef struct ArenaBlock ArenaBlock;
typedef struct {
    ArenaBlock* head;
    size_t block_size;
} Arena;

void arena_init(Arena* a, size_t block_size);
void* arena_alloc(Arena* a, size_t size);
void arena_reset(Arena* a);
void arena_destroy(Arena* a);

/* ---------------- utilities ---------------- */
char* f2d_strdup(const char* s);
uint32_t f2d_hash(const char* s);
int f2d_color_to_abgr(const char* hex);  /* "#rrggbb" or "#aarrggbb" -> 0xAABBGGRR */

#endif /* F2D_CORE_H */