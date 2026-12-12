/* ============================================================
 * Forge2D :: f2d_jni.c
 * The only place where Java and C shake hands.
 * ============================================================ */
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "f2d_core.h"
#include "f2d_editor.h"
#include "f2d_engine.h"
#include "f2d_scene.h"
#include "f2d_script.h"

#define PACKAGE "com/forge2d/studio/engine/NativeEngine"
#define FN(name) Java_com_forge2d_studio_engine_NativeEngine_##name

static void throw_illegal(JNIEnv* env, const char* msg) {
    jclass cls = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (cls) (*env)->ThrowNew(env, cls, msg);
}

JNIEXPORT jboolean JNICALL FN(nativeInit)(JNIEnv* env, jclass cls, jint w, jint h) {
    (void)env; (void)cls;
    return f2d_engine_init(w, h) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL FN(nativeResize)(JNIEnv* env, jclass cls, jint w, jint h) {
    (void)env; (void)cls;
    f2d_engine_resize(w, h);
}

JNIEXPORT void JNICALL FN(nativeFrame)(JNIEnv* env, jclass cls, jfloat dt) {
    (void)env; (void)cls;
    f2d_engine_frame(dt);
}

JNIEXPORT void JNICALL FN(nativeShutdown)(JNIEnv* env, jclass cls) {
    (void)env; (void)cls;
    f2d_engine_shutdown();
}

JNIEXPORT jfloatArray JNICALL FN(nativeStats)(JNIEnv* env, jclass cls) {
    (void)cls;
    F2DStats s = f2d_engine_stats();
    jfloat buf[7];
    buf[0] = s.fps;
    buf[1] = s.frame_ms;
    buf[2] = (jfloat)s.draw_calls;
    buf[3] = (jfloat)s.quads;
    buf[4] = (jfloat)s.nodes;
    buf[5] = (jfloat)s.bodies;
    buf[6] = (jfloat)s.particles;
    jfloatArray arr = (*env)->NewFloatArray(env, 7);
    (*env)->SetFloatArrayRegion(env, arr, 0, 7, buf);
    return arr;
}

JNIEXPORT jstring JNICALL FN(nativeLog)(JNIEnv* env, jclass cls) {
    (void)cls;
    const char* txt = f2d_log_drain();
    return (*env)->NewStringUTF(env, txt ? txt : "");
}

JNIEXPORT void JNICALL FN(nativeClearLog)(JNIEnv* env, jclass cls) {
    (void)env; (void)cls;
    f2d_log_clear();
}

/* ---------------- scene ---------------- */
JNIEXPORT void JNICALL FN(nativeNewScene)(JNIEnv* env, jclass cls, jstring name) {
    (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    Scene* s = f2d_engine_scene();
    f2d_scene_clear(s);
    snprintf(s->name, sizeof(s->name), "%s", n ? n : "Scene");
    (*env)->ReleaseStringUTFChars(env, name, n);
}

JNIEXPORT void JNICALL FN(nativeLoadScene)(JNIEnv* env, jclass cls, jstring json) {
    (void)cls;
    const char* j = (*env)->GetStringUTFChars(env, json, NULL);
    f2d_engine_load_scene_json(j);
    (*env)->ReleaseStringUTFChars(env, json, j);
}

JNIEXPORT jstring JNICALL FN(nativeSaveScene)(JNIEnv* env, jclass cls) {
    (void)cls;
    char* json = f2d_engine_save_scene_json();
    jstring out = (*env)->NewStringUTF(env, json ? json : "{}");
    if (json) free(json);
    return out;
}

JNIEXPORT void JNICALL FN(nativeSetSceneFloat)(JNIEnv* env, jclass cls, jstring key, jfloat v) {
    (void)cls;
    const char* k = (*env)->GetStringUTFChars(env, key, NULL);
    Scene* s = f2d_engine_scene();
    if (k) {
        if (strcmp(k, "gravityX") == 0) s->gravity.x = v;
        else if (strcmp(k, "gravityY") == 0) s->gravity.y = v;
        else if (strcmp(k, "camX") == 0) f2d_engine_set_camera(v, f2d_engine_cam_y(), 1);
    }
    (*env)->ReleaseStringUTFChars(env, key, k);
}

/* ---------------- nodes ---------------- */
JNIEXPORT jint JNICALL FN(nativeAddNode)(JNIEnv* env, jclass cls, jint kind, jstring name, jfloat x, jfloat y) {
    (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    Scene* s = f2d_engine_scene();
    int idx = f2d_node_add(s, n, x, y);
    if (idx >= 0) {
        Node* nd = &s->nodes[idx];
        nd->kind = kind;
        if (kind == NODE_TILEMAP) nd->anchor = v2(0, 0);
        if (kind == NODE_LABEL) {
            snprintf(nd->text, sizeof(nd->text), "Label");
            nd->size = v2(160, 40);
        }
        if (kind == NODE_PARTICLES) {
            nd->size = v2(8, 8);
            nd->em.playing = true;
        }
    }
    (*env)->ReleaseStringUTFChars(env, name, n);
    return idx;
}

JNIEXPORT void JNICALL FN(nativeDeleteNode)(JNIEnv* env, jclass cls, jint id) {
    (void)env; (void)cls;
    f2d_script_detach_node(id);
    f2d_node_remove(f2d_engine_scene(), id);
}

JNIEXPORT void JNICALL FN(nativeRenameNode)(JNIEnv* env, jclass cls, jint id, jstring name) {
    (void)cls;
    Scene* s = f2d_engine_scene();
    if (id < 0 || id >= F2D_MAX_NODES || !s->nodes[id].alive) return;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    snprintf(s->nodes[id].name, sizeof(s->nodes[id].name), "%s", n ? n : "Node");
    (*env)->ReleaseStringUTFChars(env, name, n);
}

JNIEXPORT void JNICALL FN(nativeSetParent)(JNIEnv* env, jclass cls, jint id, jint parent) {
    (void)env; (void)cls;
    f2d_node_set_parent(f2d_engine_scene(), id, parent);
}

JNIEXPORT void JNICALL FN(nativeSetFloat)(JNIEnv* env, jclass cls, jint id, jstring key, jfloat v) {
    (void)cls;
    Scene* s = f2d_engine_scene();
    if (id < 0 || id >= F2D_MAX_NODES) return;
    Node* n = &s->nodes[id];
    if (!n->alive) return;
    const char* k = (*env)->GetStringUTFChars(env, key, NULL);
    if (!k) return;
    if (!strcmp(k, "x")) n->pos.x = v;
    else if (!strcmp(k, "y")) n->pos.y = v;
    else if (!strcmp(k, "sx")) n->scale.x = v;
    else if (!strcmp(k, "sy")) n->scale.y = v;
    else if (!strcmp(k, "rot")) n->rot = F2D_DEG2RAD(v);
    else if (!strcmp(k, "w")) n->size.x = v;
    else if (!strcmp(k, "h")) n->size.y = v;
    else if (!strcmp(k, "ax")) n->anchor.x = v;
    else if (!strcmp(k, "ay")) n->anchor.y = v;
    else if (!strcmp(k, "z")) n->z = (int)v;
    else if (!strcmp(k, "visible")) n->visible = v != 0;
    else if (!strcmp(k, "tex")) n->tex = (int)v;
    else if (!strcmp(k, "alpha")) n->tint.a = v;
    else if (!strcmp(k, "red")) n->tint.r = v;
    else if (!strcmp(k, "green")) n->tint.g = v;
    else if (!strcmp(k, "blue")) n->tint.b = v;
    else if (!strcmp(k, "flipX")) n->flip_x = v != 0;
    else if (!strcmp(k, "flipY")) n->flip_y = v != 0;
    else if (!strcmp(k, "uvX")) n->uv.x = v;
    else if (!strcmp(k, "uvY")) n->uv.y = v;
    else if (!strcmp(k, "uvW")) n->uv.w = v;
    else if (!strcmp(k, "uvH")) n->uv.h = v;
    else if (!strcmp(k, "animMode")) n->anim.mode = (int)v;
    else if (!strcmp(k, "frames")) {
        n->anim.frame_count = (int)v < 1 ? 1 : (int)v;
        if (n->anim.frame >= n->anim.frame_count) n->anim.frame = 0;
    }
    else if (!strcmp(k, "fps")) n->anim.fps = v;
    else if (!strcmp(k, "frame")) n->anim.frame = f2d_clampi((int)v, 0, n->anim.frame_count - 1);
    else if (!strcmp(k, "animPlaying")) n->anim.playing = v != 0;
    else if (!strcmp(k, "animLoop")) n->anim.loop = v != 0;
    else if (!strcmp(k, "fontScale")) n->font_scale = v;
    else if (!strcmp(k, "align")) n->align = (int)v;
    else if (!strcmp(k, "bodyOn")) {
        n->has_body = v != 0;
        if (n->has_body) {
            n->body.half = v2(n->size.x * 0.5f, n->size.y * 0.5f);
        }
    }
    else if (!strcmp(k, "bodyType")) n->body.type = (int)v;
    else if (!strcmp(k, "bodyShape")) n->body.shape = (int)v;
    else if (!strcmp(k, "bodyHW")) n->body.half.x = v;
    else if (!strcmp(k, "bodyHH")) n->body.half.y = v;
    else if (!strcmp(k, "bodyGrav")) n->body.gravity = v;
    else if (!strcmp(k, "bodyRest")) n->body.restitution = v;
    else if (!strcmp(k, "bodyFric")) n->body.friction = v;
    else if (!strcmp(k, "bodyVX")) n->body.vel.x = v;
    else if (!strcmp(k, "bodyVY")) n->body.vel.y = v;
    else if (!strcmp(k, "oneWay")) n->body.one_way = v != 0;
    else if (!strcmp(k, "emRate")) n->em.rate = (int)v;
    else if (!strcmp(k, "emLife")) n->em.life = v;
    else if (!strcmp(k, "emSpeed")) { n->em.speed_min = v * 0.4f; n->em.speed_max = v; }
    else if (!strcmp(k, "emSize")) { n->em.size_min = v * 0.4f; n->em.size_max = v; }
    else if (!strcmp(k, "emSpread")) n->em.spread = v;
    else if (!strcmp(k, "emGravity")) n->em.gravity.y = v;
    else if (!strcmp(k, "emPlaying")) n->em.playing = v != 0;
    else if (!strcmp(k, "tmTile")) n->tm.tile = v;
    else if (!strcmp(k, "tmSetCols")) n->tm.set_cols = (int)v;
    else if (!strcmp(k, "tmSetRows")) n->tm.set_rows = (int)v;
    (*env)->ReleaseStringUTFChars(env, key, k);
}

JNIEXPORT void JNICALL FN(nativeSetStr)(JNIEnv* env, jclass cls, jint id, jstring key, jstring value) {
    (void)cls;
    Scene* s = f2d_engine_scene();
    if (id < 0 || id >= F2D_MAX_NODES || !s->nodes[id].alive) return;
    Node* n = &s->nodes[id];
    const char* k = (*env)->GetStringUTFChars(env, key, NULL);
    const char* v = (*env)->GetStringUTFChars(env, value, NULL);
    if (k && v) {
        if (!strcmp(k, "name")) snprintf(n->name, sizeof(n->name), "%s", v);
        else if (!strcmp(k, "tag")) snprintf(n->tag, sizeof(n->tag), "%s", v);
        else if (!strcmp(k, "text")) snprintf(n->text, sizeof(n->text), "%s", v);
        else if (!strcmp(k, "tex")) n->tex = v[0] ? f2d_tex_lookup(v) : -1;
        else if (!strcmp(k, "tmTex")) n->tm.tex = v[0] ? f2d_tex_lookup(v) : -1;
        else if (!strcmp(k, "script")) {
            if (v[0]) {
                int inst = f2d_script_attach(s, id, v);
                n->script = inst;
            } else {
                f2d_script_detach_node(id);
                n->script = -1;
            }
        }
    }
    if (k) (*env)->ReleaseStringUTFChars(env, key, k);
    if (v) (*env)->ReleaseStringUTFChars(env, value, v);
}

JNIEXPORT jint JNICALL FN(nativePick)(JNIEnv* env, jclass cls, jfloat sx, jfloat sy) {
    (void)env; (void)cls;
    float wx = 0, wy = 0;
    f2d_engine_screen_to_world(sx, sy, &wx, &wy);
    return f2d_node_pick(f2d_engine_scene(), v2(wx, wy), false);
}

JNIEXPORT jfloatArray JNICALL FN(nativeScreenToWorld)(JNIEnv* env, jclass cls, jfloat sx, jfloat sy) {
    (void)cls;
    float wx = 0, wy = 0;
    f2d_engine_screen_to_world(sx, sy, &wx, &wy);
    jfloat buf[2] = {wx, wy};
    jfloatArray arr = (*env)->NewFloatArray(env, 2);
    (*env)->SetFloatArrayRegion(env, arr, 0, 2, buf);
    return arr;
}

/* ---------------- tilemap ---------------- */
JNIEXPORT void JNICALL FN(nativeTilemapInit)(JNIEnv* env, jclass cls, jint id, jint cols, jint rows, jfloat tile) {
    (void)env; (void)cls;
    Scene* s = f2d_engine_scene();
    if (id < 0 || id >= F2D_MAX_NODES || !s->nodes[id].alive) return;
    Node* n = &s->nodes[id];
    if (cols < 0) cols = 0;
    if (rows < 0) rows = 0;
    f2d_tilemap_resize(&n->tm, cols, rows);
    n->tm.tile = tile;
    n->size = v2((float)cols * tile, (float)rows * tile);
}

JNIEXPORT void JNICALL FN(nativeTileSet)(JNIEnv* env, jclass cls, jint id, jint index, jint value) {
    (void)env; (void)cls;
    Scene* s = f2d_engine_scene();
    if (id < 0 || id >= F2D_MAX_NODES || !s->nodes[id].alive) return;
    Node* n = &s->nodes[id];
    int total = n->tm.cols * n->tm.rows;
    if (!n->tm.data || index < 0 || index >= total) return;
    n->tm.data[index] = (uint8_t)f2d_clampi(value, 0, 255);
}

/* ---------------- textures / audio ---------------- */
JNIEXPORT jint JNICALL FN(nativeUploadTexture)(JNIEnv* env, jclass cls, jstring name, jobject buffer, jint w, jint h) {
    (void)cls;
    void* data = (*env)->GetDirectBufferAddress(env, buffer);
    if (!data) {
        throw_illegal(env, "texture buffer must be direct");
        return -1;
    }
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    int id = f2d_render_upload_named(f2d_engine_renderer(), n ? n : "", (const unsigned char*)data, w, h);
    (*env)->ReleaseStringUTFChars(env, name, n);
    return id;
}

JNIEXPORT jintArray JNICALL FN(nativeRegisterSound)(JNIEnv* env, jclass cls, jstring name, jobject buffer, jint frames, jint rate) {
    (void)cls;
    void* data = (*env)->GetDirectBufferAddress(env, buffer);
    jint out[2] = {-1, -1};
    if (data) {
        int id = f2d_audio_load((const short*)data, frames, rate);
        out[0] = id;
        const char* n = (*env)->GetStringUTFChars(env, name, NULL);
        if (id >= 0 && n) f2d_engine_register_sound(n, id);
        if (n) (*env)->ReleaseStringUTFChars(env, name, n);
    }
    jintArray arr = (*env)->NewIntArray(env, 2);
    (*env)->SetIntArrayRegion(env, arr, 0, 2, out);
    return arr;
}

JNIEXPORT void JNICALL FN(nativePlaySound)(JNIEnv* env, jclass cls, jstring name) {
    (void)env; (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    int id = f2d_engine_sound_by_name(n);
    if (id >= 0) f2d_engine_play_sound(id, 1.0f, false);
    (*env)->ReleaseStringUTFChars(env, name, n);
}

/* ---------------- scripts ---------------- */
JNIEXPORT jint JNICALL FN(nativeCompileScript)(JNIEnv* env, jclass cls, jstring name, jstring src) {
    (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    const char* s = (*env)->GetStringUTFChars(env, src, NULL);
    int idx = f2d_script_compile(n, s);
    (*env)->ReleaseStringUTFChars(env, name, n);
    (*env)->ReleaseStringUTFChars(env, src, s);
    return idx;
}

JNIEXPORT jstring JNICALL FN(nativeScriptError)(JNIEnv* env, jclass cls, jint idx) {
    (void)cls;
    return (*env)->NewStringUTF(env, f2d_script_error(idx));
}

/* ---------------- runtime control ---------------- */
JNIEXPORT void JNICALL FN(nativeSetPlaying)(JNIEnv* env, jclass cls, jboolean playing) {
    (void)env; (void)cls;
    f2d_engine_set_playing(playing == JNI_TRUE);
}

JNIEXPORT void JNICALL FN(nativeSetEditing)(JNIEnv* env, jclass cls, jboolean editing) {
    (void)env; (void)cls;
    f2d_engine_set_editing(editing == JNI_TRUE);
}

JNIEXPORT void JNICALL FN(nativeSetGrid)(JNIEnv* env, jclass cls, jboolean on, jfloat size) {
    (void)env; (void)cls;
    f2d_engine_set_grid(on == JNI_TRUE, size);
}

JNIEXPORT void JNICALL FN(nativeSetCamera)(JNIEnv* env, jclass cls, jfloat x, jfloat y, jfloat zoom) {
    (void)env; (void)cls;
    f2d_engine_set_camera(x, y, zoom);
}

JNIEXPORT void JNICALL FN(nativeSetCamTarget)(JNIEnv* env, jclass cls, jint id) {
    (void)env; (void)cls;
    f2d_engine_set_cam_target(id);
}

JNIEXPORT void JNICALL FN(nativeSelect)(JNIEnv* env, jclass cls, jint id) {
    (void)env; (void)cls;
    f2d_engine_select(id);
}

JNIEXPORT void JNICALL FN(nativeSetAxis)(JNIEnv* env, jclass cls, jint idx, jfloat v) {
    (void)env; (void)cls;
    f2d_engine_set_axis(idx, v);
}

JNIEXPORT void JNICALL FN(nativeAction)(JNIEnv* env, jclass cls, jstring name, jboolean down) {
    (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    f2d_engine_action(n, down == JNI_TRUE);
    (*env)->ReleaseStringUTFChars(env, name, n);
}

JNIEXPORT void JNICALL FN(nativeTouch)(JNIEnv* env, jclass cls, jint phase, jfloat sx, jfloat sy) {
    (void)env; (void)cls;
    float wx = 0, wy = 0;
    f2d_engine_screen_to_world(sx, sy, &wx, &wy);
    f2d_engine_touch(phase, wx, wy);
}

JNIEXPORT void JNICALL FN(nativeBurst)(JNIEnv* env, jclass cls, jint id) {
    (void)env; (void)cls;
    f2d_emitter_burst(f2d_engine_scene(), id, 16);
}

JNIEXPORT void JNICALL FN(nativeRegisterScene)(JNIEnv* env, jclass cls, jstring name, jstring json) {
    (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    const char* j = (*env)->GetStringUTFChars(env, json, NULL);
    f2d_engine_register_scene(n, j);
    (*env)->ReleaseStringUTFChars(env, name, n);
    (*env)->ReleaseStringUTFChars(env, json, j);
}

JNIEXPORT void JNICALL FN(nativeRestart)(JNIEnv* env, jclass cls) {
    (void)env; (void)cls;
    f2d_engine_restart();
}

JNIEXPORT void JNICALL FN(nativeGotoScene)(JNIEnv* env, jclass cls, jstring name) {
    (void)cls;
    const char* n = (*env)->GetStringUTFChars(env, name, NULL);
    f2d_engine_goto_scene(n);
    (*env)->ReleaseStringUTFChars(env, name, n);
}

JNIEXPORT jstring JNICALL FN(nativeVersion)(JNIEnv* env, jclass cls) {
    (void)cls;
    return (*env)->NewStringUTF(env, F2D_VERSION " " F2D_BUILD_CODENAME);
}

/* ============================================================
 * editor services: highlighter / completion / tilemap authoring
 * ============================================================ */
JNIEXPORT jintArray JNICALL FN(nativeHighlight)(JNIEnv* env, jclass cls, jstring src) {
    (void)cls;
    static int buf[4096 * 3];
    const char* s = (*env)->GetStringUTFChars(env, src, NULL);
    int n = s ? f2d_editor_highlight(s, buf, 4096) : 0;
    if (s) (*env)->ReleaseStringUTFChars(env, src, s);
    jintArray arr = (*env)->NewIntArray(env, n * 3);
    if (arr && n > 0) (*env)->SetIntArrayRegion(env, arr, 0, n * 3, (const jint*)buf);
    return arr;
}

JNIEXPORT jobjectArray JNICALL FN(nativeComplete)(JNIEnv* env, jclass cls, jstring src, jint caret, jintArray kindOut) {
    (void)cls;
    static char names[F2D_CP_MAX][32];
    static char pack[F2D_CP_MAX * 32];
    int kinds[F2D_CP_MAX];
    const char* s = (*env)->GetStringUTFChars(env, src, NULL);
    int n = s ? f2d_editor_complete(s, caret, pack, (int)sizeof(pack), kinds, F2D_CP_MAX) : 0;
    if (s) (*env)->ReleaseStringUTFChars(env, src, s);

    /* split the packed NUL-separated names */
    int off = 0;
    for (int i = 0; i < n; i++) {
        int l = (int)strlen(pack + off);
        if (l > 31) l = 31;
        memcpy(names[i], pack + off, (size_t)l);
        names[i][l] = 0;
        off += (int)strlen(pack + off) + 1;
    }

    jclass strCls = (*env)->FindClass(env, "java/lang/String");
    jobjectArray out = (*env)->NewObjectArray(env, n, strCls, NULL);
    for (int i = 0; i < n && out; i++) {
        jstring js = (*env)->NewStringUTF(env, names[i]);
        (*env)->SetObjectArrayElement(env, out, i, js);
        (*env)->DeleteLocalRef(env, js);
    }
    if (kindOut) (*env)->SetIntArrayRegion(env, kindOut, 0, n, (const jint*)kinds);
    return out;
}

static Node* node_of(int id) {
    Scene* s = f2d_engine_scene();
    if (id < 0 || id >= F2D_MAX_NODES) return NULL;
    if (!s->nodes[id].alive) return NULL;
    return &s->nodes[id];
}

JNIEXPORT jint JNICALL FN(nativeTilePaint)(JNIEnv* env, jclass cls, jint id, jint col, jint row, jint tile) {
    (void)env; (void)cls;
    return f2d_tile_set(node_of(id), col, row, tile);
}

JNIEXPORT jint JNICALL FN(nativeTileGet)(JNIEnv* env, jclass cls, jint id, jint col, jint row) {
    (void)env; (void)cls;
    return f2d_tile_get(node_of(id), col, row);
}

JNIEXPORT jint JNICALL FN(nativeTileFill)(JNIEnv* env, jclass cls, jint id, jint col, jint row, jint tile, jint replace) {
    (void)env; (void)cls;
    return f2d_tile_fill(node_of(id), col, row, tile, replace);
}

JNIEXPORT jint JNICALL FN(nativeTileRect)(JNIEnv* env, jclass cls, jint id, jint c0, jint r0, jint c1, jint r1, jint tile) {
    (void)env; (void)cls;
    return f2d_tile_rect(node_of(id), c0, r0, c1, r1, tile);
}

JNIEXPORT jint JNICALL FN(nativeTileResize)(JNIEnv* env, jclass cls, jint id, jint cols, jint rows) {
    (void)env; (void)cls;
    return f2d_tile_resize(node_of(id), cols, rows);
}

JNIEXPORT jintArray JNICALL FN(nativeTileInfo)(JNIEnv* env, jclass cls, jint id) {
    (void)cls;
    Node* n = node_of(id);
    jint buf[5] = {0, 0, 0, 0, 0};
    if (n) {
        buf[0] = n->tm.cols;
        buf[1] = n->tm.rows;
        buf[2] = (jint)n->tm.tile;
        buf[3] = n->tm.set_cols;
        buf[4] = n->tm.set_rows;
    }
    jintArray arr = (*env)->NewIntArray(env, 5);
    (*env)->SetIntArrayRegion(env, arr, 0, 5, buf);
    return arr;
}

JNIEXPORT jintArray JNICALL FN(nativeTileCells)(JNIEnv* env, jclass cls, jint id) {
    (void)cls;
    Node* n = node_of(id);
    if (!n || !n->tm.data || n->tm.cols <= 0) return NULL;
    int total = n->tm.cols * n->tm.rows;
    jint* tmp = (jint*)malloc(sizeof(jint) * (size_t)total);
    if (!tmp) return NULL;
    for (int i = 0; i < total; i++) tmp[i] = n->tm.data[i];
    jintArray arr = (*env)->NewIntArray(env, total);
    if (arr) (*env)->SetIntArrayRegion(env, arr, 0, total, tmp);
    free(tmp);
    return arr;
}

JNIEXPORT jint JNICALL FN(nativeTileSetCells)(JNIEnv* env, jclass cls, jint id, jintArray cells) {
    (void)cls;
    Node* n = node_of(id);
    if (!n || !n->tm.data) return 0;
    int total = n->tm.cols * n->tm.rows;
    int given = (*env)->GetArrayLength(env, cells);
    if (given < total) total = given;
    jint* tmp = (jint*)malloc(sizeof(jint) * (size_t)total);
    if (!tmp) return 0;
    (*env)->GetIntArrayRegion(env, cells, 0, total, tmp);
    for (int i = 0; i < total; i++) n->tm.data[i] = (uint8_t)(tmp[i] < 0 ? 0 : (tmp[i] > 255 ? 255 : tmp[i]));
    free(tmp);
    return total;
}

/* sets tileset texture + grid + tile size in one shot (after an import) */
JNIEXPORT void JNICALL FN(nativeTileSetup)(JNIEnv* env, jclass cls, jint id, jstring texName, jint tilePx, jint setCols, jint setRows) {
    (void)cls;
    Node* n = node_of(id);
    if (!n) return;
    const char* tn = (*env)->GetStringUTFChars(env, texName, NULL);
    if (tn) {
        n->tm.tex = f2d_tex_lookup(tn);
        (*env)->ReleaseStringUTFChars(env, texName, tn);
    }
    n->tm.tile = (float)(tilePx > 0 ? tilePx : 32);
    n->tm.set_cols = setCols > 0 ? setCols : 8;
    n->tm.set_rows = setRows > 0 ? setRows : 8;
    n->size = v2((float)n->tm.cols * n->tm.tile, (float)n->tm.rows * n->tm.tile);
}

JNIEXPORT jintArray JNICALL FN(nativeTileWorldToCell)(JNIEnv* env, jclass cls, jint id, jfloat wx, jfloat wy) {
    (void)cls;
    int c = -1, r = -1;
    f2d_tile_world_to_cell(node_of(id), wx, wy, &c, &r);
    jint buf[2] = {c, r};
    jintArray arr = (*env)->NewIntArray(env, 2);
    (*env)->SetIntArrayRegion(env, arr, 0, 2, buf);
    return arr;
}

JNIEXPORT jfloatArray JNICALL FN(nativeWorldToScreen)(JNIEnv* env, jclass cls, jfloat wx, jfloat wy) {
    (void)cls;
    float sx = 0, sy = 0;
    f2d_engine_world_to_screen(wx, wy, &sx, &sy);
    jfloat buf[2] = {sx, sy};
    jfloatArray arr = (*env)->NewFloatArray(env, 2);
    (*env)->SetFloatArrayRegion(env, arr, 0, 2, buf);
    return arr;
}

/* one round-trip per painted cell: world point -> cell -> write */
JNIEXPORT jint JNICALL FN(nativePaintWorld)(JNIEnv* env, jclass cls, jint id, jfloat wx, jfloat wy, jint tile) {
    (void)env; (void)cls;
    Node* n = node_of(id);
    if (!n) return 0;
    int c = -1, r = -1;
    f2d_tile_world_to_cell(n, wx, wy, &c, &r);
    if (!f2d_tile_set(n, c, r, tile)) return -1;
    return r * n->tm.cols + c + 1;
}

/* ------------------------------------------------------------------ */
/* 3.2 runtime knobs                                                   */
/* ------------------------------------------------------------------ */
JNIEXPORT void JNICALL FN(nativeTimeScale)(JNIEnv* env, jclass cls, jfloat v) {
    (void)env; (void)cls;
    f2d_engine_set_time_scale(v);
}

JNIEXPORT jfloat JNICALL FN(nativeGetTimeScale)(JNIEnv* env, jclass cls) {
    (void)env; (void)cls;
    return f2d_engine_time_scale();
}

JNIEXPORT void JNICALL FN(nativeCamBounds)(JNIEnv* env, jclass cls, jfloat x, jfloat y, jfloat w, jfloat h) {
    (void)env; (void)cls;
    f2d_engine_set_camera_bounds(x, y, w, h);
}

JNIEXPORT void JNICALL FN(nativeCamFree)(JNIEnv* env, jclass cls) {
    (void)env; (void)cls;
    f2d_engine_clear_camera_bounds();
}

JNIEXPORT void JNICALL FN(nativeFade)(JNIEnv* env, jclass cls, jfloat dur) {
    (void)env; (void)cls;
    f2d_engine_fade(dur);
}

/* ------------------------------------------------------------------ */
/* sprite authoring (asset picker)                                     */
/* ------------------------------------------------------------------ */
JNIEXPORT void JNICALL FN(nativeSetSprite)(JNIEnv* env, jclass cls, jint id, jstring tex,
                                           jfloat u, jfloat v, jfloat w, jfloat h,
                                           jint frames, jfloat fps) {
    (void)env; (void)cls;
    Node* n = node_of(id);
    if (!n) return;
    const char* t = (*env)->GetStringUTFChars(env, tex, NULL);
    if (n->kind == NODE_EMPTY || n->kind == NODE_LABEL) n->kind = NODE_SPRITE;
    n->tex = (t && t[0]) ? f2d_tex_lookup(t) : -1;
    n->uv = (Rect){u, v, w, h};
    int f = frames > 0 ? frames : 1;
    n->anim.mode = f > 1 ? 1 : 0;
    n->anim.frame = 0;
    n->anim.frame_count = f;
    n->anim.fps = fps > 0 ? fps : 10.0f;
    n->anim.t = 0;
    n->anim.playing = true;
    n->anim.loop = true;
    if (t) (*env)->ReleaseStringUTFChars(env, tex, t);
}

/* ------------------------------------------------------------------ */
/* animation authoring (anim page)                                     */
/* ------------------------------------------------------------------ */
JNIEXPORT void JNICALL FN(nativeSetAnim)(JNIEnv* env, jclass cls, jint id, jint mode,
                                         jint frames, jfloat fps, jboolean loop,
                                         jboolean pingpong, jfloat frameW) {
    (void)env; (void)cls;
    Node* n = node_of(id);
    if (!n) return;
    int f = frames > 0 ? frames : 1;
    n->anim.mode = mode;
    n->anim.frame = 0;
    n->anim.frame_count = f;
    n->anim.fps = fps > 0 ? fps : 10.0f;
    n->anim.t = 0;
    n->anim.playing = true;
    n->anim.loop = loop;
    n->anim.pingpong = pingpong;
    n->anim.dir = 1;
    if (frameW > 0.001f) n->uv.w = frameW;
}

JNIEXPORT void JNICALL FN(nativePlayAnim)(JNIEnv* env, jclass cls, jint id, jboolean play) {
    (void)env; (void)cls;
    Node* n = node_of(id);
    if (!n) return;
    n->anim.playing = play;
}
