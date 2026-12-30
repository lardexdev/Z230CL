#pragma once
/*
 * Z230CL HLE shim — guest-facing C API.
 *
 * This is the boundary that replaces the Qualcomm REX / Samsung kernel
 * services for translated SGH-Z230 guest code (and, later, for the Samsung
 * API layer once the firmware payloads are decrypted and the real API
 * surface is known). Guest code calls the zsh_* functions below; the shim
 * validates arguments and state, then dispatches to a host backend
 * (ZshBackend vtable). On Android the backend is the JNI bridge in
 * android/app/src/main/cpp, which forwards to AudioBridge/CameraBridge
 * (AudioTrack/AudioRecord/MediaCodec/MediaPlayer, Camera2/MediaRecorder)
 * and to the shell LCD/keypad/filesystem. On the host, tests plug in a
 * mock backend (shim/tests/test_shim.c).
 *
 * Honest status: the shim and its Android bridges are implemented and
 * host-tested, but no Samsung guest code runs against it yet — the
 * firmware payloads are still encrypted (see top-level README). Function
 * names/signatures here are the CL's own design, NOT recovered Samsung
 * APIs; they will be adapted behind this boundary once decryption lands.
 *
 * Conventions
 *   - Every fallible call returns a ZshResult (ZSH_OK == 0, negative
 *     errors). No errno, no exceptions across the boundary.
 *   - Guest paths are canonical "<volume>:/<relative/path>" strings, e.g.
 *     "efs:/camera/IMG0001.jpg", "sdcard:/Videos/clip.3gp". Volumes map to
 *     files/z230/{factoryfs,rsrc,efs,sdcard} on Android internal storage.
 *     factoryfs/rsrc are read-only. ".." components, absolute host paths
 *     and backslashes are rejected (ZSH_EINVAL / ZSH_EPERM).
 *   - Volumes/levels are 0..100. Times are milliseconds. Audio PCM is
 *     interleaved signed 16-bit. Display/camera pixels are RGB565.
 *   - Threading: guest calls are expected from one guest thread (REX task
 *     model). Host entry points (zsh_post_event, zsh_inject_key/flip,
 *     zsh_camera_frame_in) are safe to call from Android callback threads;
 *     the event queue and framebuffers are internally locked. The event
 *     callback runs on the posting thread and must not block; it may call
 *     zsh_poll_event / query functions.
 */
#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* ---------------- constants ---------------- */

#define ZSH_LCD_W        176
#define ZSH_LCD_H        220
#define ZSH_OUTER_W      96
#define ZSH_OUTER_H      96
#define ZSH_PATH_MAX     256
#define ZSH_EVENT_QUEUE  128
#define ZSH_MAX_OPEN_FILES 32

typedef enum {
    ZSH_OK        = 0,
    ZSH_EINVAL    = -1,  /* bad argument (range, NULL, malformed path) */
    ZSH_ENOTSUP   = -2,  /* backend does not implement this operation */
    ZSH_EBUSY     = -3,  /* conflicting operation already in progress */
    ZSH_EPERM     = -4,  /* permission denied (Android runtime permission,
                            read-only volume, fake-modem policy) */
    ZSH_EIO       = -5,  /* host I/O / device error */
    ZSH_ENOMEM    = -6,
    ZSH_ESTATE    = -7,  /* call not valid in current state */
    ZSH_ENOENT    = -8   /* file/volume/object not found */
} ZshResult;

/* ---------------- events ---------------- */

typedef enum {
    ZSH_EVENT_NONE = 0,
    ZSH_EVENT_KEY,               /* code=ZshKey, value=1 down / 0 up */
    ZSH_EVENT_FLIP,              /* value=1 open / 0 closed */
    ZSH_EVENT_AUDIO_ENDED,       /* playback finished; path=file if any */
    ZSH_EVENT_AUDIO_ERROR,       /* code=ZshResult */
    ZSH_EVENT_RECORD_ENDED,      /* audio recording finished; path=file */
    ZSH_EVENT_CAMERA_FRAME,      /* preview frame in framebuffer (callback
                                    only, never queued: too frequent) */
    ZSH_EVENT_CAMERA_CAPTURED,   /* path=JPEG guest path */
    ZSH_EVENT_CAMERA_ERROR,      /* code=ZshResult */
    ZSH_EVENT_VIDEO_RECORD_ENDED,/* path=video guest path */
    ZSH_EVENT_VIDEO_ENDED,       /* video playback finished; path=file */
    ZSH_EVENT_VIDEO_ERROR,       /* code=ZshResult */
    ZSH_EVENT_SMS_RECEIVED,      /* address=sender, text=body (fake modem) */
    ZSH_EVENT_CALL_STATE,        /* code=ZshCallState, address=peer */
    ZSH_EVENT_REGISTRATION,      /* code=ZshRegState, value=signal 0..100 */
    ZSH_EVENT_BATTERY,           /* value=percent, code=1 if charging */
    ZSH_EVENT_STORAGE            /* sdcard mounted/removed; value=1/0 */
} ZshEventType;

typedef struct {
    ZshEventType type;
    int32_t  code;
    int32_t  value;
    uint64_t timestamp_ms;       /* host monotonic clock, 0 if unknown */
    char     path[ZSH_PATH_MAX]; /* guest path involved, or "" */
    char     address[64];        /* phone number involved, or "" */
    char     text[256];          /* SMS body / short message, or "" */
} ZshEvent;

typedef void (*ZshEventCallback)(void *user, const ZshEvent *event);

/* ---------------- keypad / flip ---------------- */

/* Order matches dev.lardex.z230cl.java.KeyMap.Key ordinals so the Android
 * shell can forward keys without a translation table. */
typedef enum {
    ZSH_KEY_SOFT_LEFT = 0, ZSH_KEY_SOFT_RIGHT, ZSH_KEY_CALL, ZSH_KEY_END,
    ZSH_KEY_CLEAR, ZSH_KEY_UP, ZSH_KEY_DOWN, ZSH_KEY_LEFT, ZSH_KEY_RIGHT,
    ZSH_KEY_OK,
    ZSH_KEY_NUM0, ZSH_KEY_NUM1, ZSH_KEY_NUM2, ZSH_KEY_NUM3, ZSH_KEY_NUM4,
    ZSH_KEY_NUM5, ZSH_KEY_NUM6, ZSH_KEY_NUM7, ZSH_KEY_NUM8, ZSH_KEY_NUM9,
    ZSH_KEY_STAR, ZSH_KEY_POUND,
    ZSH_KEY_VOLUME_UP, ZSH_KEY_VOLUME_DOWN, ZSH_KEY_CAMERA, ZSH_KEY_POWER,
    ZSH_KEY_COUNT
} ZshKey;

/* ---------------- display ---------------- */

typedef enum { ZSH_DISPLAY_MAIN = 0, ZSH_DISPLAY_OUTER = 1 } ZshDisplay;

typedef struct { int x, y, w, h; } ZshRect;

static inline uint16_t zsh_rgb565(int r, int g, int b) {
    return (uint16_t)(((r & 0xf8) << 8) | ((g & 0xfc) << 3) | (b >> 3));
}

/* ---------------- audio ---------------- */

typedef enum {
    ZSH_AUDIO_PCM16 = 0,  /* raw interleaved s16 (record: WAV container) */
    ZSH_AUDIO_AMR_NB,     /* AMR-NB 8 kHz mono (Z230 voice recorder) */
    ZSH_AUDIO_MP3,
    ZSH_AUDIO_MIDI,
    ZSH_AUDIO_WAV,
    ZSH_AUDIO_AAC,
    ZSH_AUDIO_MMF         /* Samsung SMAF ringtone container */
} ZshAudioCodec;

typedef enum {
    ZSH_ROUTE_EARPIECE = 0,
    ZSH_ROUTE_SPEAKER,
    ZSH_ROUTE_HEADSET,
    ZSH_ROUTE_COUNT
} ZshAudioRoute;

/* ---------------- camera / video ---------------- */

typedef enum { ZSH_CAMERA_BACK = 0, ZSH_CAMERA_FRONT = 1 } ZshCameraFacing;
typedef enum {
    ZSH_FLASH_OFF = 0, ZSH_FLASH_AUTO, ZSH_FLASH_ON, ZSH_FLASH_TORCH
} ZshFlashMode;

typedef enum {
    ZSH_VIDEO_H263 = 0,   /* Z230 native camcorder codec (3GP) */
    ZSH_VIDEO_MPEG4,
    ZSH_VIDEO_H264
} ZshVideoCodec;

/* ---------------- filesystem ---------------- */

typedef enum {
    ZSH_VOLUME_FACTORYFS = 0,  /* extracted FactoryFs, read-only */
    ZSH_VOLUME_RSRC,           /* extracted resources, read-only */
    ZSH_VOLUME_EFS,            /* writable internal storage */
    ZSH_VOLUME_SDCARD,         /* writable virtual microSD */
    ZSH_VOLUME_COUNT
} ZshVolume;

enum {  /* zsh_fs_open flags */
    ZSH_FS_READ   = 1 << 0,
    ZSH_FS_WRITE  = 1 << 1,
    ZSH_FS_CREATE = 1 << 2,
    ZSH_FS_TRUNC  = 1 << 3,
    ZSH_FS_APPEND = 1 << 4
};

typedef struct {
    uint64_t size;
    uint64_t modified_ms;  /* Unix epoch ms, 0 if unknown */
    int      is_dir;
} ZshStat;

typedef struct {
    char     name[128];
    uint64_t size;
    int      is_dir;
} ZshDirEntry;

/* ---------------- telephony (fake modem) ---------------- */

typedef enum {
    ZSH_REG_NONE = 0, ZSH_REG_SEARCHING, ZSH_REG_HOME,
    ZSH_REG_ROAMING, ZSH_REG_DENIED
} ZshRegState;

typedef enum {
    ZSH_CALL_IDLE = 0, ZSH_CALL_DIALING, ZSH_CALL_RINGING,
    ZSH_CALL_ACTIVE, ZSH_CALL_HELD, ZSH_CALL_ENDED
} ZshCallState;

/* ---------------- host backend ---------------- */
/*
 * Implemented by the host (JNI/Android bridges, or a mock in tests).
 * Any pointer may be NULL: the shim then returns ZSH_ENOTSUP for that
 * operation (state-only operations such as volume bookkeeping still work).
 * Backend functions return ZshResult. They are called on the guest thread
 * and must not block indefinitely; long work (camera open, decode) happens
 * on host threads and reports back through zsh_post_event.
 */
typedef struct ZshBackend {
    void *ctx;

    /* display: present a full RGB565 frame (dirty = changed sub-rect) */
    int (*display_present)(void *ctx, ZshDisplay display,
                           const uint16_t *pixels, int w, int h,
                           int stride_px, ZshRect dirty);
    int (*display_backlight)(void *ctx, ZshDisplay display, int level0_100);
    int (*vibrate)(void *ctx, int millis);

    /* audio */
    int (*audio_play_pcm_start)(void *ctx, int sample_rate, int channels,
                                ZshAudioRoute route);
    int (*audio_play_pcm_write)(void *ctx, const int16_t *samples,
                                size_t frames);
    int (*audio_play_file)(void *ctx, const char *guest_path, int loop_count);
    int (*audio_play_buffer)(void *ctx, const uint8_t *data, size_t len,
                             ZshAudioCodec codec, int loop_count);
    int (*audio_pause)(void *ctx);
    int (*audio_resume)(void *ctx);
    int (*audio_stop)(void *ctx);
    int (*audio_tone)(void *ctx, int freq_hz, int duration_ms, int volume);
    int (*audio_set_volume)(void *ctx, ZshAudioRoute route, int volume0_100);
    int (*audio_record_start)(void *ctx, const char *guest_path,
                              ZshAudioCodec format, int sample_rate,
                              int channels);
    int (*audio_record_stop)(void *ctx);

    /* camera: preview frames come back via zsh_camera_frame_in() already
     * converted to 176x220 RGB565 by the host; capture writes a JPEG to
     * the guest path and posts ZSH_EVENT_CAMERA_CAPTURED. */
    int (*camera_preview_start)(void *ctx, ZshCameraFacing facing, int fps);
    int (*camera_preview_stop)(void *ctx);
    int (*camera_capture)(void *ctx, const char *guest_path,
                          int width, int height, int jpeg_quality0_100);
    int (*camera_set_flash)(void *ctx, ZshFlashMode mode);
    /* digital zoom x100 (100 = 1.0x); host clamps to sensor maximum */
    int (*camera_set_zoom)(void *ctx, int zoom_x100);

    /* video: record via host camcorder; playback decodes frames into the
     * main framebuffer through zsh_camera_frame_in() + audio out. */
    int (*video_record_start)(void *ctx, const char *guest_path,
                              int width, int height, int fps,
                              int bitrate_bps, ZshVideoCodec codec);
    int (*video_record_stop)(void *ctx);
    int (*video_play)(void *ctx, const char *guest_path, int loop_count);
    int (*video_pause)(void *ctx);
    int (*video_resume)(void *ctx);
    int (*video_stop)(void *ctx);
    int (*video_seek)(void *ctx, int position_ms);
    int (*video_position)(void *ctx, int *position_ms, int *duration_ms);

    /* filesystem: handles are host-chosen int64 values */
    int (*fs_open)(void *ctx, const char *guest_path, int flags,
                   int64_t *handle_out);
    int (*fs_close)(void *ctx, int64_t handle);
    int (*fs_read)(void *ctx, int64_t handle, uint8_t *buf, size_t len,
                   size_t *read_out);
    int (*fs_write)(void *ctx, int64_t handle, const uint8_t *buf,
                    size_t len, size_t *written_out);
    int (*fs_seek)(void *ctx, int64_t handle, int64_t offset, int whence,
                   int64_t *pos_out);
    int (*fs_stat)(void *ctx, const char *guest_path, ZshStat *out);
    int (*fs_list)(void *ctx, const char *guest_dir, ZshDirEntry *entries,
                   int max_entries, int *count_out);
    int (*fs_mkdir)(void *ctx, const char *guest_path);
    int (*fs_remove)(void *ctx, const char *guest_path);
    int (*fs_rename)(void *ctx, const char *from, const char *to);
    int (*fs_volume_info)(void *ctx, ZshVolume volume,
                          uint64_t *total_bytes, uint64_t *free_bytes);

    /* telephony: fake modem only — never a real call/SMS. */
    int (*tel_registration)(void *ctx, ZshRegState *state, int *signal0_100);
    int (*tel_dial)(void *ctx, const char *number);
    int (*tel_answer)(void *ctx);
    int (*tel_hangup)(void *ctx);
    int (*tel_send_sms)(void *ctx, const char *address, const char *text);
    int (*tel_send_sms_binary)(void *ctx, const char *address,
                               const uint8_t *data, size_t len, int port);
    int (*tel_battery)(void *ctx, int *percent, int *charging);
    int (*tel_imei)(void *ctx, char *buf, size_t cap);
} ZshBackend;

/* ---------------- shim lifecycle / events ---------------- */

typedef struct ZshShim ZshShim;

/* backend may be NULL (all host ops then return ZSH_ENOTSUP). The backend
 * struct is copied; ctx must outlive the shim. */
ZshShim *zsh_create(const ZshBackend *backend);
void     zsh_destroy(ZshShim *shim);

void zsh_set_event_callback(ZshShim *shim, ZshEventCallback cb, void *user);
/* Guest side: dequeue one event. Returns 1 if an event was returned. */
int  zsh_poll_event(ZshShim *shim, ZshEvent *out);
int  zsh_event_count(ZshShim *shim);          /* queued, not yet polled */
uint32_t zsh_events_dropped(ZshShim *shim);   /* queue overflow counter */
/* Host side: deliver an event (queued + callback). Updates shim state for
 * *_ENDED / CALL_STATE / REGISTRATION / BATTERY events. */
int  zsh_post_event(ZshShim *shim, const ZshEvent *event);

/* Pure helpers (also used by the Android bridges' native side). */
/* Validate a canonical guest path; optionally return its volume. */
int  zsh_validate_guest_path(const char *path, ZshVolume *volume_out);
const char *zsh_volume_name(ZshVolume volume);  /* "factoryfs" etc. */
int  zsh_key_ascii(ZshKey key);  /* '0'..'9','*','#' or 0 */
/* Convert one YUV420 planar frame (I420 layout, given strides) to RGB565,
 * nearest-neighbour scaled/cropped by the caller via src rect. */
void zsh_yuv420_to_rgb565(const uint8_t *y, const uint8_t *u,
                          const uint8_t *v, int src_w, int src_h,
                          int y_stride, int uv_stride,
                          uint16_t *dst, int dst_w, int dst_h,
                          int dst_stride_px);

/* ---------------- display (guest) ---------------- */

/* Direct framebuffer access (RGB565, stride = width). Writes through this
 * pointer bypass dirty tracking: call zsh_display_mark_dirty afterwards. */
uint16_t *zsh_display_framebuffer(ZshShim *shim, ZshDisplay display,
                                  int *w_out, int *h_out);
int  zsh_display_clear(ZshShim *shim, ZshDisplay display, uint16_t color);
int  zsh_display_pixel(ZshShim *shim, ZshDisplay display, int x, int y,
                       uint16_t color);
int  zsh_display_fill_rect(ZshShim *shim, ZshDisplay display,
                           int x, int y, int w, int h, uint16_t color);
int  zsh_display_blit565(ZshShim *shim, ZshDisplay display, int dx, int dy,
                         int w, int h, const uint16_t *src, int src_stride_px);
void zsh_display_mark_dirty(ZshShim *shim, ZshDisplay display, ZshRect rect);
/* Present framebuffer to the host LCD. */
int  zsh_display_present(ZshShim *shim, ZshDisplay display);
int  zsh_display_set_backlight(ZshShim *shim, ZshDisplay display,
                               int level0_100);
int  zsh_vibrate(ZshShim *shim, int millis);

/* ---------------- keypad / flip ---------------- */

/* Host side: physical key/flip from the shell. Queues + callbacks an event
 * and updates key state. Duplicate press of a held key is ignored. */
int  zsh_inject_key(ZshShim *shim, ZshKey key, int down);
int  zsh_inject_flip(ZshShim *shim, int open);
/* Guest side queries. */
int  zsh_key_is_down(ZshShim *shim, ZshKey key);
int  zsh_flip_is_open(ZshShim *shim);

/* ---------------- audio (guest) ---------------- */

/* Streaming PCM out (AudioTrack on Android). One playback at a time:
 * starting a new playback replaces the current one. loop_count: 1 = once,
 * n = n times, -1 = forever (file/buffer playback). */
int  zsh_audio_play_pcm_start(ZshShim *shim, int sample_rate, int channels,
                              ZshAudioRoute route);
int  zsh_audio_play_pcm_write(ZshShim *shim, const int16_t *samples,
                              size_t frames);
int  zsh_audio_play_file(ZshShim *shim, const char *guest_path,
                         int loop_count);
int  zsh_audio_play_buffer(ZshShim *shim, const uint8_t *data, size_t len,
                           ZshAudioCodec codec, int loop_count);
int  zsh_audio_pause(ZshShim *shim);
int  zsh_audio_resume(ZshShim *shim);
int  zsh_audio_stop(ZshShim *shim);
int  zsh_audio_is_playing(ZshShim *shim);
int  zsh_audio_pcm_channels(ZshShim *shim); /* 0 if no PCM stream */
int  zsh_audio_is_paused(ZshShim *shim);
/* DTMF/keypad tone by frequency, or MIDI note (69 = A4 440 Hz). */
int  zsh_audio_tone(ZshShim *shim, int freq_hz, int duration_ms, int volume);
int  zsh_audio_note(ZshShim *shim, int midi_note, int duration_ms, int volume);
int  zsh_audio_set_volume(ZshShim *shim, ZshAudioRoute route, int volume0_100);
int  zsh_audio_get_volume(ZshShim *shim, ZshAudioRoute route);
int  zsh_audio_set_mute(ZshShim *shim, int muted);
int  zsh_audio_is_muted(ZshShim *shim);
/* Recording to a guest file (efs/sdcard only). PCM16 writes a WAV file,
 * AMR_NB an .amr file on Android. Completion posts ZSH_EVENT_RECORD_ENDED
 * when stopped (host may also post it). Needs RECORD_AUDIO permission. */
int  zsh_audio_record_start(ZshShim *shim, const char *guest_path,
                            ZshAudioCodec format, int sample_rate,
                            int channels);
int  zsh_audio_record_stop(ZshShim *shim);
int  zsh_audio_is_recording(ZshShim *shim);

/* ---------------- camera (guest + host frame in) ---------------- */

/* Preview frames arrive through zsh_camera_frame_in() (host side) already
 * at 176x220 RGB565, are copied into the main framebuffer and presented.
 * Needs CAMERA permission. */
int  zsh_camera_preview_start(ZshShim *shim, ZshCameraFacing facing, int fps);
int  zsh_camera_preview_stop(ZshShim *shim);
int  zsh_camera_is_previewing(ZshShim *shim);
/* Capture a JPEG to efs:/ or sdcard:/ path. Async on Android: completion
 * posts ZSH_EVENT_CAMERA_CAPTURED with the path. width/height 0 = host
 * default (largest sensible still size). */
int  zsh_camera_capture(ZshShim *shim, const char *guest_path,
                        int width, int height, int jpeg_quality0_100);
int  zsh_camera_set_flash(ZshShim *shim, ZshFlashMode mode);
/* Digital zoom, 100..800 (1.00x..8.00x); host may clamp lower. */
int  zsh_camera_set_zoom(ZshShim *shim, int zoom_x100);
int  zsh_camera_get_zoom(ZshShim *shim);
/* Which LCD preview/video frames land on (main 176x220, outer 96x96
 * when the flip is closed). Default main. */
int  zsh_camera_set_preview_display(ZshShim *shim, ZshDisplay display);
ZshDisplay zsh_camera_get_preview_display(ZshShim *shim);
/* Host side: one preview/video frame, RGB565 w*h (176x220 expected;
 * other sizes are nearest-neighbour scaled into the main LCD). */
int  zsh_camera_frame_in(ZshShim *shim, const uint16_t *pixels, int w, int h);
/* Same, explicitly to one display (nearest-neighbour scaled). */
int  zsh_camera_frame_in_display(ZshShim *shim, ZshDisplay display,
                                 const uint16_t *pixels, int w, int h);

/* ---------------- video (guest) ---------------- */

/* Record to efs:/ or sdcard:/ (3GP/MP4 on Android via MediaRecorder).
 * Needs CAMERA + RECORD_AUDIO. Z230 native size is 176x144 QCIF. */
int  zsh_video_record_start(ZshShim *shim, const char *guest_path,
                            int width, int height, int fps,
                            int bitrate_bps, ZshVideoCodec codec);
int  zsh_video_record_stop(ZshShim *shim);
int  zsh_video_is_recording(ZshShim *shim);
/* Playback: decoded frames land in the main framebuffer (host side
 * zsh_camera_frame_in), audio goes to the speaker route. */
int  zsh_video_play(ZshShim *shim, const char *guest_path, int loop_count);
int  zsh_video_pause(ZshShim *shim);
int  zsh_video_resume(ZshShim *shim);
int  zsh_video_stop(ZshShim *shim);
int  zsh_video_seek(ZshShim *shim, int position_ms);
int  zsh_video_position(ZshShim *shim, int *position_ms, int *duration_ms);
int  zsh_video_is_playing(ZshShim *shim);

/* ---------------- filesystem (guest) ---------------- */

int  zsh_fs_open(ZshShim *shim, const char *guest_path, int flags,
                 int *handle_out);   /* shim handle >= 0 */
int  zsh_fs_close(ZshShim *shim, int handle);
int  zsh_fs_read(ZshShim *shim, int handle, uint8_t *buf, size_t len,
                 size_t *read_out);
int  zsh_fs_write(ZshShim *shim, int handle, const uint8_t *buf, size_t len,
                  size_t *written_out);
/* whence: 0=SET, 1=CUR, 2=END (SEEK_* values). */
int  zsh_fs_seek(ZshShim *shim, int handle, int64_t offset, int whence,
                 int64_t *pos_out);
int  zsh_fs_stat(ZshShim *shim, const char *guest_path, ZshStat *out);
int  zsh_fs_exists(ZshShim *shim, const char *guest_path);  /* 1/0, <0 err */
int  zsh_fs_list(ZshShim *shim, const char *guest_dir, ZshDirEntry *entries,
                 int max_entries, int *count_out);
int  zsh_fs_mkdir(ZshShim *shim, const char *guest_path);
int  zsh_fs_remove(ZshShim *shim, const char *guest_path);
int  zsh_fs_rename(ZshShim *shim, const char *from, const char *to);
int  zsh_fs_volume_info(ZshShim *shim, ZshVolume volume,
                        uint64_t *total_bytes, uint64_t *free_bytes);

/* ---------------- telephony (guest, fake modem) ---------------- */

int  zsh_tel_registration(ZshShim *shim, ZshRegState *state,
                          int *signal0_100);
int  zsh_tel_dial(ZshShim *shim, const char *number);
int  zsh_tel_answer(ZshShim *shim);
int  zsh_tel_hangup(ZshShim *shim);
ZshCallState zsh_tel_call_state(ZshShim *shim);
int  zsh_tel_send_sms(ZshShim *shim, const char *address, const char *text);
int  zsh_tel_send_sms_binary(ZshShim *shim, const char *address,
                             const uint8_t *data, size_t len, int port);
int  zsh_tel_battery(ZshShim *shim, int *percent, int *charging);
int  zsh_tel_imei(ZshShim *shim, char *buf, size_t cap);

#ifdef __cplusplus
}
#endif
