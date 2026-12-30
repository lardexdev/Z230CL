#pragma once
/* Z230CL games layer — real host implementation (C99, POSIX + zlib).
 * Shared by native translated Samsung games (via HLE shim) and MIDlet
 * games (via host MIDP2 runtime). No stubs: every function below is
 * implemented in games.c and exercised by tests.c.
 *
 * Storage layout under Android internal storage base (files/z230):
 *   efs/java/rms/<midlet>/<store>.rms   RMS record stores
 *   efs/java/midlets/                   installed MIDlets
 *   sdcard/Games/                       user JAR/JAD drop folder
 */
#include <stdint.h>
#include <stddef.h>
#ifdef __cplusplus
extern "C" {
#endif

#define Z230_LCD_W 176
#define Z230_LCD_H 220
#define Z230_OUTER_W 96
#define Z230_OUTER_H 96
#define Z230_MIDP_MAX_JAR (300*1024)
#define Z230_MIDP_HEAP (2*1024*1024)

/* ---------------- input ---------------- */
typedef enum {
  ZG_KEY_NONE=0, ZG_UP, ZG_DOWN, ZG_LEFT, ZG_RIGHT, ZG_FIRE,
  ZG_SOFT_LEFT, ZG_SOFT_RIGHT, ZG_CLEAR,
  ZG_CALL, ZG_END, ZG_VOL_UP, ZG_VOL_DOWN, ZG_CAMERA, ZG_POWER,
  ZG_FLIP_OPEN, ZG_FLIP_CLOSE, ZG_KEY_COUNT
} ZgKey;
typedef struct {
  ZgKey key; int ascii;      /* '0'-'9','*','#' or 0 */
  uint8_t down; uint8_t repeat; uint64_t t_ms;
} ZgKeyEvent;
/* MIDP GameCanvas.getKeyStates() bits */
#define ZG_STATE_UP    (1<<1)
#define ZG_STATE_LEFT  (1<<2)
#define ZG_STATE_RIGHT (1<<5)
#define ZG_STATE_DOWN  (1<<6)
#define ZG_STATE_FIRE  (1<<8)
#define ZG_STATE_GAME_A (1<<9)
#define ZG_STATE_GAME_B (1<<10)
#define ZG_STATE_GAME_C (1<<11)
#define ZG_STATE_GAME_D (1<<12)

#define ZG_INPUT_QUEUE 256
typedef struct {
  ZgKeyEvent q[ZG_INPUT_QUEUE]; int head, tail, count;
  uint8_t key_down[ZG_KEY_COUNT];
  uint8_t ascii_down[128];
  uint64_t down_since[ZG_KEY_COUNT]; uint64_t ascii_since[128];
  uint64_t last_repeat[ZG_KEY_COUNT]; uint64_t ascii_last_repeat[128];
  int repeat_delay_ms, repeat_rate_ms;   /* default 500 / 100 */
  uint32_t dropped;                      /* queue overflow counter */
} ZgInput;
void zg_input_init(ZgInput *in);
/* Push a physical press/release. Chords: any number held at once.
 * Duplicate press of an already-down key is ignored (no phantom repeats). */
void zg_input_push(ZgInput *in, ZgKey key, int ascii, int down, uint64_t t_ms);
/* Generate keyRepeated events for held keys. Call every frame/tick. */
void zg_input_tick(ZgInput *in, uint64_t t_ms);
int  zg_input_poll(ZgInput *in, ZgKeyEvent *ev);       /* 1 = event */
uint32_t zg_input_key_states(const ZgInput *in);       /* ZG_STATE_* */
int  zg_input_is_down(const ZgInput *in, ZgKey key, int ascii);
/* MIDP keycode: FIRE=-5 SOFT_LEFT=-6 SOFT_RIGHT=-7 CLEAR=-8 (Samsung
 * convention, verify post-decryption), digits/star/hash = ASCII,
 * D-pad also reports 2/8/4/6 via zg_input_ascii_for(). */
int  zg_midp_keycode(const ZgKeyEvent *e);
int  zg_input_ascii_for(ZgKey key);  /* UP->'2' DOWN->'8' LEFT->'4' RIGHT->'6' else 0 */

/* ---------------- framebuffer ---------------- */
typedef struct { int x, y, w, h; } ZgRect;
typedef struct {
  int w, h;
  uint16_t *back, *front;    /* RGB565, w*h each */
  ZgRect dirty; int has_dirty;
  uint64_t frames_flushed;
} ZgFb;
int  zg_fb_init(ZgFb *fb, int w, int h);        /* 176x220 or 96x96 */
void zg_fb_free(ZgFb *fb);
static inline uint16_t zg_rgb565(int r,int g,int b){
  return (uint16_t)(((r&0xf8)<<8)|((g&0xfc)<<3)|(b>>3)); }
void zg_fb_clear(ZgFb *fb, uint16_t color);
void zg_fb_pixel(ZgFb *fb, int x, int y, uint16_t color);
uint16_t zg_fb_get(const ZgFb *fb, int x, int y);   /* back buffer, 0 if OOB */
void zg_fb_fill_rect(ZgFb *fb, int x,int y,int w,int h, uint16_t color);
/* Blit RGB565 sprite with clipping; transparent!=0: skip pixels == key. */
void zg_fb_blit565(ZgFb *fb, int dx,int dy,int w,int h,const uint16_t *src,
                   int src_stride_px,int transparent,uint16_t key);
/* Blit packed RGB888 (3 bytes/px). */
void zg_fb_blit888(ZgFb *fb, int dx,int dy,int w,int h,const uint8_t *src,
                   int src_stride_bytes);
/* Copy dirty rect back->front; returns flushed rect (w=0 if nothing). */
ZgRect zg_fb_flush(ZgFb *fb);
/* Integer nearest-neighbor scale of front buffer into ARGB8888 dst
 * (dst_w x dst_h, stride in pixels), letterboxed with bg color.
 * Returns the destination rect actually drawn. */
ZgRect zg_fb_present_argb(const ZgFb *fb, uint32_t *dst,int dst_w,int dst_h,
                          int dst_stride_px,uint32_t bg_argb);
/* Scale math alone: largest integer scale fitting dst, centered. */
ZgRect zg_fb_scale_rect(int src_w,int src_h,int dst_w,int dst_h,int *scale_out);

/* ---------------- audio mixer ---------------- */
#define ZG_AUDIO_CHANNELS 8
typedef struct {
  const int16_t *pcm; size_t frames; int channels; /* 1 or 2, caller-owned */
  int sample_rate; double pos; int loop; int playing;
  int vol;        /* 0..100 */
  int pan;        /* -100 left .. 100 right */
  /* tone generator (used when pcm==NULL) */
  int tone_hz; int tone_square; uint64_t tone_left_frames; double tone_phase;
} ZgChannel;
typedef struct {
  ZgChannel ch[ZG_AUDIO_CHANNELS];
  int out_rate; int master_vol; int silent;
} ZgMixer;
void zg_mixer_init(ZgMixer *m, int out_rate);
/* Start PCM playback on channel 0..7. Returns 0 ok, -1 bad args. */
int  zg_mixer_play_pcm(ZgMixer *m,int ch,const int16_t *pcm,size_t frames,
                       int channels,int sample_rate,int loop,int vol,int pan);
/* Tone (MIDP Manager.playTone / ToneControl): duration_ms, square!=0. */
int  zg_mixer_play_tone(ZgMixer *m,int ch,int freq_hz,int duration_ms,
                        int vol,int square);
void zg_mixer_stop(ZgMixer *m,int ch);
void zg_mixer_set_master(ZgMixer *m,int vol0_100,int silent);
/* Mix into interleaved stereo int16 out (frames*2 samples), additive
 * with hard clipping. Advances playback positions / loop / tone phase. */
void zg_mixer_mix(ZgMixer *m, int16_t *out_stereo, size_t frames);
int  zg_mixer_channel_playing(const ZgMixer *m,int ch);
/* Parse RIFF/WAV PCM (8/16-bit): fills info, data points into buf. */
typedef struct { int channels,sample_rate,bits; const uint8_t *data;
                 size_t data_bytes; size_t frames; } ZgWav;
int  zg_wav_parse(const uint8_t *buf,size_t len,ZgWav *out);
/* Convert parsed WAV to malloc'd interleaved int16 (caller frees).
 * 8-bit unsigned -> 16-bit. Returns frames or -1. */
long zg_wav_to_pcm16(const ZgWav *w, int16_t **out);

/* ---------------- storage / RMS ---------------- */
/* Create files/z230 layout under base: efs/java/{rms,midlets}, sdcard/Games.
 * Returns 0 ok. Paths written into out buffers if non-NULL. */
int zg_storage_init(const char *base_dir, char *rms_root,size_t rms_cap,
                    char *games_dir,size_t games_cap);
/* RMS record store: real on-disk format, atomic rewrite (tmp+rename).
 * Store file: <base>/efs/java/rms/<midlet>/<store>.rms
 * Records have stable IDs (MIDP RecordStore semantics: IDs never reused
 * within a store's lifetime; next_id persisted in header). */
typedef struct ZgRms ZgRms;
ZgRms *zg_rms_open(const char *base_dir,const char *midlet,const char *store,
                   int create_if_missing);
void   zg_rms_close(ZgRms *r);
int    zg_rms_add(ZgRms *r,const uint8_t *data,size_t len); /* record id >0, -1 err */
int    zg_rms_get(ZgRms *r,int id,uint8_t **out,size_t *len); /* malloc'd out */
int    zg_rms_set(ZgRms *r,int id,const uint8_t *data,size_t len);
int    zg_rms_delete_record(ZgRms *r,int id);
int    zg_rms_count(const ZgRms *r);
int    zg_rms_ids(const ZgRms *r,int *ids,int max);  /* returns count */
size_t zg_rms_size(const ZgRms *r);                  /* total record bytes */
int    zg_rms_delete_store(const char *base_dir,const char *midlet,
                           const char *store);
/* List store names for a midlet. Returns count, names malloc'd array. */
int    zg_rms_list_stores(const char *base_dir,const char *midlet,
                          char ***names_out);
void   zg_free_names(char **names,int count);

/* ---------------- JAR/JAD scanner ---------------- */
typedef struct {
  char path[1024];        /* .jar path (or .jad if jar missing) */
  char jad_path[1024];    /* paired .jad or "" */
  char name[128];         /* MIDlet-Name */
  char vendor[128];       /* MIDlet-Vendor */
  char version[64];       /* MIDlet-Version */
  char midlet_class[256]; /* from MIDlet-1 */
  char profile[64];       /* MicroEdition-Profile e.g. MIDP-2.0 */
  char configuration[64]; /* MicroEdition-Configuration e.g. CLDC-1.1 */
  long jar_size;          /* bytes, -1 if jar missing */
  int  oversize;          /* jar_size > 300KB guest limit */
  int  has_manifest;      /* MANIFEST.MF parsed from jar */
  int  jad_only;          /* no jar file found */
} ZgMidletInfo;
/* Scan a Games folder (non-recursive) for .jar/.jad, pair them by
 * basename, parse MANIFEST.MF (stored or deflated) and JAD properties.
 * Returns count >=0, *out malloc'd array (free with zg_free_midlets). */
int  zg_scan_games(const char *dir, ZgMidletInfo **out);
void zg_free_midlets(ZgMidletInfo *list,int count);
/* Parse one JAR's manifest. 0 ok. Fills fields of info (name etc.). */
int  zg_jar_manifest(const char *jar_path, ZgMidletInfo *info);
/* Parse JAD properties text file into info. 0 ok. */
int  zg_jad_parse(const char *jad_path, ZgMidletInfo *info);

#ifdef __cplusplus
}
#endif
