/* ============================================================
 * Forge2D :: f2d_json.c
 * Hand written recursive descent JSON parser (no malloc storm,
 * no external dependency, no surprises).
 * ============================================================ */
#include "f2d_json.h"

#include <ctype.h>
#include <math.h>
#include <stdlib.h>
#include <string.h>

static JsonValue* jv_new(JsonType t) {
    JsonValue* v = (JsonValue*)calloc(1, sizeof(JsonValue));
    if (!v) return NULL;
    v->type = t;
    return v;
}

void json_free(JsonValue* v) {
    if (!v) return;
    if (v->str) free(v->str);
    for (int i = 0; i < v->count; i++) {
        if (v->items) json_free(v->items[i]);
        if (v->keys && v->keys[i]) free(v->keys[i]);
    }
    if (v->items) free(v->items);
    if (v->keys) free(v->keys);
    free(v);
}

static void jv_push(JsonValue* arr, const char* key, JsonValue* child) {
    if (arr->count + 1 > arr->cap) {
        int cap = arr->cap ? arr->cap * 2 : 8;
        arr->items = (JsonValue**)realloc(arr->items, sizeof(JsonValue*) * (size_t)cap);
        if (arr->type == JSON_OBJ) {
            arr->keys = (char**)realloc(arr->keys, sizeof(char*) * (size_t)cap);
        }
        arr->cap = cap;
    }
    arr->items[arr->count] = child;
    if (arr->type == JSON_OBJ) {
        arr->keys[arr->count] = key ? f2d_strdup(key) : f2d_strdup("");
    }
    arr->count++;
}

typedef struct {
    const char* p;
    int depth;
    bool failed;
} JParser;

static void jskip(JParser* jp) {
    while (*jp->p && (unsigned char)*jp->p <= ' ') jp->p++;
}

static JsonValue* jparse_value(JParser* jp);

static void jparse_string_raw(JParser* jp, StrBuf* out) {
    if (*jp->p != '"') { jp->failed = true; return; }
    jp->p++;
    while (*jp->p && *jp->p != '"') {
        char c = *jp->p++;
        if (c == '\\') {
            char e = *jp->p++;
            switch (e) {
                case 'n': sb_putc(out, '\n'); break;
                case 't': sb_putc(out, '\t'); break;
                case 'r': sb_putc(out, '\r'); break;
                case 'b': sb_putc(out, '\b'); break;
                case 'f': sb_putc(out, '\f'); break;
                case '"': sb_putc(out, '"'); break;
                case '\\': sb_putc(out, '\\'); break;
                case '/': sb_putc(out, '/'); break;
                case 'u': {
                    unsigned int cp = 0;
                    for (int i = 0; i < 4 && *jp->p; i++) {
                        char h = *jp->p++;
                        cp <<= 4;
                        if (h >= '0' && h <= '9') cp |= (unsigned)(h - '0');
                        else if (h >= 'a' && h <= 'f') cp |= (unsigned)(h - 'a' + 10);
                        else if (h >= 'A' && h <= 'F') cp |= (unsigned)(h - 'A' + 10);
                    }
                    /* encode UTF-8 (BMP only, surrogate pairs are rare in scenes) */
                    if (cp < 0x80) {
                        sb_putc(out, (char)cp);
                    } else if (cp < 0x800) {
                        sb_putc(out, (char)(0xC0 | (cp >> 6)));
                        sb_putc(out, (char)(0x80 | (cp & 0x3F)));
                    } else {
                        sb_putc(out, (char)(0xE0 | (cp >> 12)));
                        sb_putc(out, (char)(0x80 | ((cp >> 6) & 0x3F)));
                        sb_putc(out, (char)(0x80 | (cp & 0x3F)));
                    }
                    break;
                }
                default: sb_putc(out, e); break;
            }
        } else {
            sb_putc(out, c);
        }
    }
    if (*jp->p == '"') jp->p++;
    else jp->failed = true;
}

static JsonValue* jparse_string(JParser* jp) {
    StrBuf sb;
    sb_init(&sb);
    jparse_string_raw(jp, &sb);
    JsonValue* v = jv_new(JSON_STR);
    v->str = sb_take(&sb);
    return v;
}

static JsonValue* jparse_number(JParser* jp) {
    char buf[64];
    int n = 0;
    while (*jp->p && n < 63 &&
           (isdigit((unsigned char)*jp->p) || *jp->p == '-' || *jp->p == '+' ||
            *jp->p == '.' || *jp->p == 'e' || *jp->p == 'E')) {
        buf[n++] = *jp->p++;
    }
    buf[n] = '\0';
    JsonValue* v = jv_new(JSON_NUM);
    v->num = atof(buf);
    return v;
}

static JsonValue* jparse_array(JParser* jp) {
    jp->p++; /* [ */
    JsonValue* arr = jv_new(JSON_ARR);
    jskip(jp);
    if (*jp->p == ']') { jp->p++; return arr; }
    while (*jp->p && !jp->failed) {
        jskip(jp);
        JsonValue* item = jparse_value(jp);
        if (!item) break;
        jv_push(arr, NULL, item);
        jskip(jp);
        if (*jp->p == ',') { jp->p++; continue; }
        if (*jp->p == ']') { jp->p++; break; }
        jp->failed = true;
        break;
    }
    return arr;
}

static JsonValue* jparse_object(JParser* jp) {
    jp->p++; /* { */
    JsonValue* obj = jv_new(JSON_OBJ);
    jskip(jp);
    if (*jp->p == '}') { jp->p++; return obj; }
    while (*jp->p && !jp->failed) {
        jskip(jp);
        if (*jp->p != '"') { jp->failed = true; break; }
        StrBuf key;
        sb_init(&key);
        jparse_string_raw(jp, &key);
        char* k = sb_take(&key);
        jskip(jp);
        if (*jp->p != ':') { jp->failed = true; free(k); break; }
        jp->p++;
        jskip(jp);
        JsonValue* val = jparse_value(jp);
        if (!val) { free(k); break; }
        jv_push(obj, k, val);
        free(k);
        jskip(jp);
        if (*jp->p == ',') { jp->p++; continue; }
        if (*jp->p == '}') { jp->p++; break; }
        jp->failed = true;
        break;
    }
    return obj;
}

static JsonValue* jparse_value(JParser* jp) {
    if (jp->depth++ > 64) { jp->failed = true; return NULL; }
    jskip(jp);
    JsonValue* v = NULL;
    char c = *jp->p;
    if (c == '{') {
        v = jparse_object(jp);
    } else if (c == '[') {
        v = jparse_array(jp);
    } else if (c == '"') {
        v = jparse_string(jp);
    } else if (c == 't' && strncmp(jp->p, "true", 4) == 0) {
        jp->p += 4;
        v = jv_new(JSON_BOOL);
        v->boolean = true;
    } else if (c == 'f' && strncmp(jp->p, "false", 5) == 0) {
        jp->p += 5;
        v = jv_new(JSON_BOOL);
        v->boolean = false;
    } else if (c == 'n' && strncmp(jp->p, "null", 4) == 0) {
        jp->p += 4;
        v = jv_new(JSON_NULL);
    } else {
        v = jparse_number(jp);
    }
    jp->depth--;
    return v;
}

JsonValue* json_parse(const char* text) {
    if (!text) return NULL;
    JParser jp;
    jp.p = text;
    jp.depth = 0;
    jp.failed = false;
    JsonValue* v = jparse_value(&jp);
    if (jp.failed && v) {
        json_free(v);
        return NULL;
    }
    return v;
}

JsonValue* json_obj_get(const JsonValue* obj, const char* key) {
    if (!obj || obj->type != JSON_OBJ || !key) return NULL;
    for (int i = 0; i < obj->count; i++) {
        if (obj->keys && obj->keys[i] && strcmp(obj->keys[i], key) == 0) {
            return obj->items[i];
        }
    }
    return NULL;
}

const char* json_str(const JsonValue* v, const char* fallback) {
    if (!v || v->type != JSON_STR || !v->str) return fallback;
    return v->str;
}

double json_num(const JsonValue* obj, const char* key, double fallback) {
    JsonValue* v = json_obj_get(obj, key);
    if (!v) return fallback;
    if (v->type == JSON_NUM) return v->num;
    if (v->type == JSON_BOOL) return v->boolean ? 1.0 : 0.0;
    if (v->type == JSON_STR) return atof(v->str);
    return fallback;
}

int json_int(const JsonValue* obj, const char* key, int fallback) {
    return (int)lround(json_num(obj, key, (double)fallback));
}

float json_float(const JsonValue* obj, const char* key, float fallback) {
    return (float)json_num(obj, key, (double)fallback);
}

bool json_bool(const JsonValue* obj, const char* key, bool fallback) {
    JsonValue* v = json_obj_get(obj, key);
    if (!v) return fallback;
    if (v->type == JSON_BOOL) return v->boolean;
    if (v->type == JSON_NUM) return v->num != 0.0;
    if (v->type == JSON_STR) return strcmp(v->str, "true") == 0 || strcmp(v->str, "1") == 0;
    return fallback;
}

JsonValue* json_arr(const JsonValue* obj, const char* key) {
    JsonValue* v = json_obj_get(obj, key);
    if (!v || v->type != JSON_ARR) return NULL;
    return v;
}

int json_len(const JsonValue* v) { return v ? v->count : 0; }