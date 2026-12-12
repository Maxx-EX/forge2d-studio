/* ============================================================
 * Forge2D :: f2d_audio.c
 * ============================================================ */
#include "f2d_audio.h"

#include <aaudio/AAudio.h>
#include <stdlib.h>
#include <string.h>

#include "f2d_core.h"
#include "f2d_math.h"

#define VOICES 16
#define OUT_RATE 44100

typedef struct {
    short* pcm;
    int frames;
    int rate;
    bool used;
} Sample;

typedef struct {
    bool active;
    int sound;
    float pos;
    float step;
    float vol;
    bool loop;
} Voice;

static Sample g_samples[F2D_MAX_SOUNDS];
static int g_sample_count = 0;
static Voice g_voices[VOICES];
static AAudioStream* g_stream = NULL;
static float g_master = 0.9f;
static bool g_ready = false;

static aaudio_data_callback_result_t data_cb(AAudioStream* stream, void* user, void* audio, int32_t num_frames) {
    (void)stream;
    (void)user;
    short* out = (short*)audio;
    memset(out, 0, sizeof(short) * (size_t)num_frames);
    for (int v = 0; v < VOICES; v++) {
        Voice* vo = &g_voices[v];
        if (!vo->active) continue;
        if (vo->sound < 0 || vo->sound >= F2D_MAX_SOUNDS) { vo->active = false; continue; }
        Sample* s = &g_samples[vo->sound];
        if (!s->used || s->frames <= 0) { vo->active = false; continue; }
        for (int i = 0; i < num_frames; i++) {
            int i0 = (int)vo->pos;
            if (i0 >= s->frames) {
                if (vo->loop) {
                    vo->pos = 0;
                    i0 = 0;
                } else {
                    vo->active = false;
                    break;
                }
            }
            int i1 = i0 + 1 < s->frames ? i0 + 1 : i0;
            float frac = vo->pos - (float)i0;
            float smp = (float)s->pcm[i0] * (1.0f - frac) + (float)s->pcm[i1] * frac;
            int mix = out[i] + (int)(smp * vo->vol * g_master);
            if (mix > 32767) mix = 32767;
            if (mix < -32768) mix = -32768;
            out[i] = (short)mix;
            vo->pos += vo->step;
        }
    }
    return AAUDIO_CALLBACK_RESULT_CONTINUE;
}

int f2d_audio_init(void) {
    if (g_ready) return 1;
    memset(g_samples, 0, sizeof(g_samples));
    memset(g_voices, 0, sizeof(g_voices));
    g_sample_count = 0;

    AAudioStreamBuilder* builder = NULL;
    if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK || !builder) {
        f2d_log(F2D_LOG_WARN, "audio: AAudio unavailable, running silent");
        return 0;
    }
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_I16);
    AAudioStreamBuilder_setChannelCount(builder, 1);
    AAudioStreamBuilder_setSampleRate(builder, OUT_RATE);
    AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_LOW_LATENCY);
    AAudioStreamBuilder_setDataCallback(builder, data_cb, NULL);
    aaudio_result_t res = AAudioStreamBuilder_openStream(builder, &g_stream);
    AAudioStreamBuilder_delete(builder);
    if (res != AAUDIO_OK || !g_stream) {
        f2d_log(F2D_LOG_WARN, "audio: openStream failed (%d), running silent", (int)res);
        g_stream = NULL;
        return 0;
    }
    if (AAudioStream_requestStart(g_stream) != AAUDIO_OK) {
        f2d_log(F2D_LOG_WARN, "audio: start failed, running silent");
        AAudioStream_close(g_stream);
        g_stream = NULL;
        return 0;
    }
    g_ready = true;
    f2d_log(F2D_LOG_INFO, "audio: %d Hz low-latency stream up", (int)AAudioStream_getSampleRate(g_stream));
    return 1;
}

void f2d_audio_shutdown(void) {
    if (g_stream) {
        AAudioStream_requestStop(g_stream);
        AAudioStream_close(g_stream);
        g_stream = NULL;
    }
    for (int i = 0; i < F2D_MAX_SOUNDS; i++) {
        if (g_samples[i].pcm) free(g_samples[i].pcm);
        g_samples[i].pcm = NULL;
        g_samples[i].used = false;
    }
    g_sample_count = 0;
    g_ready = false;
}

bool f2d_audio_ready(void) { return g_ready; }

int f2d_audio_load(const short* pcm, int frames, int sample_rate) {
    if (!pcm || frames <= 0) return -1;
    int slot = -1;
    for (int i = 0; i < F2D_MAX_SOUNDS; i++) {
        if (!g_samples[i].used) { slot = i; break; }
    }
    if (slot < 0) return -1;
    short* copy = (short*)malloc(sizeof(short) * (size_t)frames);
    if (!copy) return -1;
    memcpy(copy, pcm, sizeof(short) * (size_t)frames);
    g_samples[slot].pcm = copy;
    g_samples[slot].frames = frames;
    g_samples[slot].rate = sample_rate > 0 ? sample_rate : OUT_RATE;
    g_samples[slot].used = true;
    g_sample_count++;
    return slot;
}

void f2d_audio_play(int id, float volume, float pitch, bool loop) {
    if (id < 0 || id >= F2D_MAX_SOUNDS || !g_samples[id].used) return;
    if (pitch <= 0.01f) pitch = 1.0f;
    for (int v = 0; v < VOICES; v++) {
        if (!g_voices[v].active) {
            g_voices[v].active = true;
            g_voices[v].sound = id;
            g_voices[v].pos = 0;
            g_voices[v].step = pitch * ((float)g_samples[id].rate / (float)OUT_RATE);
            g_voices[v].vol = volume < 0 ? 0 : (volume > 2 ? 2 : volume);
            g_voices[v].loop = loop;
            return;
        }
    }
}

void f2d_audio_stop(int id) {
    for (int v = 0; v < VOICES; v++) {
        if (g_voices[v].active && g_voices[v].sound == id) g_voices[v].active = false;
    }
}

void f2d_audio_stop_all(void) {
    for (int v = 0; v < VOICES; v++) g_voices[v].active = false;
}

void f2d_audio_set_master(float v) { g_master = f2d_clampf(v, 0, 2); }

int f2d_audio_voice_count(void) {
    int n = 0;
    for (int v = 0; v < VOICES; v++) if (g_voices[v].active) n++;
    return n;
}