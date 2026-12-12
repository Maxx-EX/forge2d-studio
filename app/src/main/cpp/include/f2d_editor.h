/* ============================================================
 * Forge2D :: f2d_editor.h
 * The C half of the in-app editor: syntax highlighting, code
 * completion and tilemap authoring. These are the parts where a
 * per-keystroke callback into the JVM would be too expensive, so
 * they run in native code and hand back flat int arrays.
 * ============================================================ */
#ifndef F2D_EDITOR_H
#define F2D_EDITOR_H

#include <stdint.h>

#include "f2d_scene.h"

/* highlight token kinds */
#define F2D_HL_KEYWORD 1
#define F2D_HL_BUILTIN 2
#define F2D_HL_STRING 3
#define F2D_HL_NUMBER 4
#define F2D_HL_COMMENT 5
#define F2D_HL_EVENT 6

/* completion entry kinds */
#define F2D_CP_KEYWORD 1
#define F2D_CP_BUILTIN 2
#define F2D_CP_VAR 3

#define F2D_CP_MAX 24

/*
 * Tokenises `src` into (start, len, kind) triples written into `out`.
 * Only decorated spans are emitted; the UI renders everything else in
 * the default colour. Returns the number of triples written.
 */
int f2d_editor_highlight(const char* src, int* out, int max_triples);

/*
 * Prefix completion for the caret position. Fills `buf` (name\0name\0...)
 * and `kinds`. Returns the number of completions.
 */
int f2d_editor_complete(const char* src, int caret, char* buf, int buf_cap, int* kinds, int max_items);

/* the identifier touching `caret` (empty when the caret is not on a word) */
int f2d_editor_word_at(const char* src, int caret, char* out, int cap);

/* ---- tilemap authoring ---- */
int f2d_tile_set(Node* n, int col, int row, int tile);
int f2d_tile_get(Node* n, int col, int row);
int f2d_tile_fill(Node* n, int col, int row, int tile, int replace);
int f2d_tile_rect(Node* n, int c0, int r0, int c1, int r1, int tile);
int f2d_tile_resize(Node* n, int cols, int rows);
int f2d_tile_count_nonzero(Node* n);
/* converts a world point to the tile cell under it (respects node pos/tile size) */
void f2d_tile_world_to_cell(Node* n, float wx, float wy, int* col, int* row);

#endif /* F2D_EDITOR_H */