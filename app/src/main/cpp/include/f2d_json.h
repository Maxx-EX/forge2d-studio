/* ============================================================
 * Forge2D :: f2d_json.h
 * Minimal, dependency free JSON reader + helpers used for scene
 * serialization and for shipping scenes to the Kotlin editor.
 * ============================================================ */
#ifndef F2D_JSON_H
#define F2D_JSON_H

#include <stdbool.h>
#include <stddef.h>

#include "f2d_core.h"

typedef enum {
    JSON_NULL = 0,
    JSON_BOOL,
    JSON_NUM,
    JSON_STR,
    JSON_ARR,
    JSON_OBJ
} JsonType;

typedef struct JsonValue JsonValue;

struct JsonValue {
    JsonType type;
    double num;
    bool boolean;
    char* str;
    JsonValue** items;   /* array elements or object values */
    char** keys;         /* object keys */
    int count;
    int cap;
};

JsonValue* json_parse(const char* text);
void json_free(JsonValue* v);

JsonValue* json_obj_get(const JsonValue* obj, const char* key);
const char* json_str(const JsonValue* v, const char* fallback);
double json_num(const JsonValue* obj, const char* key, double fallback);
int json_int(const JsonValue* obj, const char* key, int fallback);
float json_float(const JsonValue* obj, const char* key, float fallback);
bool json_bool(const JsonValue* obj, const char* key, bool fallback);
JsonValue* json_arr(const JsonValue* obj, const char* key);
int json_len(const JsonValue* v);

#endif /* F2D_JSON_H */