/* ============================================================
 * Forge2D :: f2d_audio.h
 * AAudio low latency mixer: 16 voices, linear resample, loop points.
 * ============================================================ */
#ifndef F2D_AUDIO_H
#define F2D_AUDIO_H

#include <stdbool.h>

#define F2D_MAX_SOUNDS 64

int  f2d_audio_init(void);
void f2d_audio_shutdown(void);
bool f2d_audio_ready(void);

/* Registers a mono 16-bit PCM buffer. Returns sound id (>=0) or -1. */
int  f2d_audio_load(const short* pcm, int frames, int sample_rate);
void f2d_audio_play(int id, float volume, float pitch, bool loop);
void f2d_audio_stop(int id);
void f2d_audio_stop_all(void);
void f2d_audio_set_master(float v);
int  f2d_audio_voice_count(void);

#endif /* F2D_AUDIO_H */