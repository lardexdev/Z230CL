/* Z230CL HLE shim core: validation + state + backend dispatch.
 * See z230_shim.h for the contract. C99 + pthread (event queue / fb lock);
 * pthread is in bionic libc on Android, -pthread on host tests. */
#include "z230_shim.h"

#include <math.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>

struct ZshShim {
    ZshBackend be;
    pthread_mutex_t lock;         /* event queue, key state, framebuffers */
    ZshEventCallback cb;
    void *cb_user;
    ZshEvent queue[ZSH_EVENT_QUEUE];
    int q_head, q_tail, q_count;
    uint32_t q_dropped;

    uint16_t fb_main[ZSH_LCD_W * ZSH_LCD_H];
    uint16_t fb_outer[ZSH_OUTER_W * ZSH_OUTER_H];
    uint16_t present_scratch[ZSH_LCD_W * ZSH_LCD_H];
    ZshRect dirty[2];
    int has_dirty[2];
    int backlight[2];

    uint8_t key_down[ZSH_KEY_COUNT];
    int flip_open;

    int audio_playing, audio_paused, audio_is_pcm_stream, audio_channels;
    int audio_recording;
    int volume[ZSH_ROUTE_COUNT];
    int muted;
    char record_path[ZSH_PATH_MAX];

    int camera_previewing;
    ZshFlashMode flash;
    int camera_zoom_x100;
    ZshDisplay preview_display;
    int video_recording, video_playing, video_paused;
    char video_record_path[ZSH_PATH_MAX];
    char video_play_path[ZSH_PATH_MAX];

    struct { int used; int flags; int64_t host_handle; } files[ZSH_MAX_OPEN_FILES];

    ZshCallState call_state;
    ZshRegState reg_state;
    int signal;
    int battery_pct, battery_charging;
};

/* ---------------- helpers ---------------- */

static int clampi(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }

static void copy_str(char *dst, size_t cap, const char *src) {
    if (!cap) return;
    if (!src) src = "";
    size_t n = strlen(src);
    if (n >= cap) n = cap - 1;
    memcpy(dst, src, n);
    dst[n] = 0;
}

const char *zsh_volume_name(ZshVolume volume) {
    switch (volume) {
        case ZSH_VOLUME_FACTORYFS: return "factoryfs";
        case ZSH_VOLUME_RSRC:      return "rsrc";
        case ZSH_VOLUME_EFS:       return "efs";
        case ZSH_VOLUME_SDCARD:    return "sdcard";
        default:                   return "";
    }
}

int zsh_validate_guest_path(const char *path, ZshVolume *volume_out) {
    if (!path || !path[0]) return ZSH_EINVAL;
    size_t len = strlen(path);
    if (len >= ZSH_PATH_MAX) return ZSH_EINVAL;
    const char *colon = strchr(path, ':');
    if (!colon || colon == path) return ZSH_EINVAL;
    size_t vlen = (size_t)(colon - path);
    ZshVolume vol = ZSH_VOLUME_COUNT;
    for (int i = 0; i < ZSH_VOLUME_COUNT; i++) {
        const char *name = zsh_volume_name((ZshVolume)i);
        if (strlen(name) == vlen && strncmp(path, name, vlen) == 0) {
            vol = (ZshVolume)i;
            break;
        }
    }
    if (vol == ZSH_VOLUME_COUNT) return ZSH_EINVAL;
    const char *rest = colon + 1;
    if (rest[0] != '/') return ZSH_EINVAL;
    /* Reject backslash, control chars, empty and ".." components. A bare
     * "efs:/" (volume root) is valid for listing/stat. */
    for (const char *p = rest; *p; p++) {
        unsigned char c = (unsigned char)*p;
        if (c == '\\' || c < 0x20 || c == 0x7f) return ZSH_EINVAL;
        if (p[0] == '/' && p[1] == '/') return ZSH_EINVAL;
        if ((p == rest || p[-1] == '/') && p[0] == '.' && p[1] == '.' &&
            (p[2] == '/' || p[2] == 0))
            return ZSH_EINVAL;
    }
    if (volume_out) *volume_out = vol;
    return ZSH_OK;
}

static int validate_writable_path(const char *path) {
    ZshVolume vol;
    int rc = zsh_validate_guest_path(path, &vol);
    if (rc != ZSH_OK) return rc;
    if (vol == ZSH_VOLUME_FACTORYFS || vol == ZSH_VOLUME_RSRC)
        return ZSH_EPERM;
    /* Writing the volume root itself makes no sense. */
    const char *rest = strchr(path, ':') + 1;
    if (strcmp(rest, "/") == 0) return ZSH_EINVAL;
    return ZSH_OK;
}

int zsh_key_ascii(ZshKey key) {
    if (key >= ZSH_KEY_NUM0 && key <= ZSH_KEY_NUM9)
        return '0' + (key - ZSH_KEY_NUM0);
    if (key == ZSH_KEY_STAR) return '*';
    if (key == ZSH_KEY_POUND) return '#';
    return 0;
}

void zsh_yuv420_to_rgb565(const uint8_t *y, const uint8_t *u,
                          const uint8_t *v, int src_w, int src_h,
                          int y_stride, int uv_stride,
                          uint16_t *dst, int dst_w, int dst_h,
                          int dst_stride_px) {
    if (!y || !u || !v || !dst || src_w <= 0 || src_h <= 0 ||
        dst_w <= 0 || dst_h <= 0)
        return;
    for (int dy = 0; dy < dst_h; dy++) {
        int sy = dy * src_h / dst_h;
        const uint8_t *yrow = y + (size_t)sy * y_stride;
        const uint8_t *urow = u + (size_t)(sy / 2) * uv_stride;
        const uint8_t *vrow = v + (size_t)(sy / 2) * uv_stride;
        uint16_t *drow = dst + (size_t)dy * dst_stride_px;
        for (int dx = 0; dx < dst_w; dx++) {
            int sx = dx * src_w / dst_w;
            int yy = yrow[sx];
            int uu = urow[sx / 2] - 128;
            int vv = vrow[sx / 2] - 128;
            /* BT.601 limited-range approximation, integer math. */
            int r = yy + (359 * vv >> 8);
            int g = yy - (88 * uu >> 8) - (183 * vv >> 8);
            int b = yy + (454 * uu >> 8);
            drow[dx] = zsh_rgb565(clampi(r, 0, 255), clampi(g, 0, 255),
                                  clampi(b, 0, 255));
        }
    }
}

/* ---------------- lifecycle / events ---------------- */

ZshShim *zsh_create(const ZshBackend *backend) {
    ZshShim *s = (ZshShim *)calloc(1, sizeof(ZshShim));
    if (!s) return NULL;
    if (backend) s->be = *backend;
    pthread_mutex_init(&s->lock, NULL);
    s->flip_open = 1;
    s->backlight[0] = s->backlight[1] = 100;
    for (int i = 0; i < ZSH_ROUTE_COUNT; i++) s->volume[i] = 70;
    s->reg_state = ZSH_REG_HOME;
    s->signal = 80;
    s->battery_pct = 100;
    s->camera_zoom_x100 = 100;
    s->preview_display = ZSH_DISPLAY_MAIN;
    return s;
}

void zsh_destroy(ZshShim *s) {
    if (!s) return;
    /* Best-effort stop of anything the host is doing for us. */
    if (s->audio_playing && s->be.audio_stop) s->be.audio_stop(s->be.ctx);
    if (s->audio_recording && s->be.audio_record_stop)
        s->be.audio_record_stop(s->be.ctx);
    if (s->camera_previewing && s->be.camera_preview_stop)
        s->be.camera_preview_stop(s->be.ctx);
    if (s->video_recording && s->be.video_record_stop)
        s->be.video_record_stop(s->be.ctx);
    if (s->video_playing && s->be.video_stop) s->be.video_stop(s->be.ctx);
    for (int i = 0; i < ZSH_MAX_OPEN_FILES; i++)
        if (s->files[i].used && s->be.fs_close)
            s->be.fs_close(s->be.ctx, s->files[i].host_handle);
    pthread_mutex_destroy(&s->lock);
    free(s);
}

void zsh_set_event_callback(ZshShim *s, ZshEventCallback cb, void *user) {
    if (!s) return;
    pthread_mutex_lock(&s->lock);
    s->cb = cb;
    s->cb_user = user;
    pthread_mutex_unlock(&s->lock);
}

static void apply_event_state(ZshShim *s, const ZshEvent *ev) {
    switch (ev->type) {
        case ZSH_EVENT_AUDIO_ENDED:
        case ZSH_EVENT_AUDIO_ERROR:
            s->audio_playing = 0; s->audio_paused = 0;
            s->audio_is_pcm_stream = 0;
            break;
        case ZSH_EVENT_RECORD_ENDED: s->audio_recording = 0; break;
        case ZSH_EVENT_CAMERA_ERROR: s->camera_previewing = 0; break;
        case ZSH_EVENT_VIDEO_RECORD_ENDED: s->video_recording = 0; break;
        case ZSH_EVENT_VIDEO_ENDED:
        case ZSH_EVENT_VIDEO_ERROR:
            s->video_playing = 0; s->video_paused = 0;
            break;
        case ZSH_EVENT_CALL_STATE:
            s->call_state = (ZshCallState)ev->code;
            if (s->call_state == ZSH_CALL_ENDED) s->call_state = ZSH_CALL_IDLE;
            break;
        case ZSH_EVENT_REGISTRATION:
            s->reg_state = (ZshRegState)ev->code;
            s->signal = clampi(ev->value, 0, 100);
            break;
        case ZSH_EVENT_BATTERY:
            s->battery_pct = clampi(ev->value, 0, 100);
            s->battery_charging = ev->code != 0;
            break;
        default: break;
    }
}

int zsh_post_event(ZshShim *s, const ZshEvent *event) {
    if (!s || !event || event->type == ZSH_EVENT_NONE) return ZSH_EINVAL;
    ZshEvent ev = *event;
    ev.path[sizeof(ev.path) - 1] = 0;
    ev.address[sizeof(ev.address) - 1] = 0;
    ev.text[sizeof(ev.text) - 1] = 0;
    ZshEventCallback cb;
    void *user;
    pthread_mutex_lock(&s->lock);
    apply_event_state(s, &ev);
    if (ev.type != ZSH_EVENT_CAMERA_FRAME) {  /* frames: callback only */
        if (s->q_count == ZSH_EVENT_QUEUE) {
            s->q_head = (s->q_head + 1) % ZSH_EVENT_QUEUE;  /* drop oldest */
            s->q_count--;
            s->q_dropped++;
        }
        s->queue[s->q_tail] = ev;
        s->q_tail = (s->q_tail + 1) % ZSH_EVENT_QUEUE;
        s->q_count++;
    }
    cb = s->cb;
    user = s->cb_user;
    pthread_mutex_unlock(&s->lock);
    if (cb) cb(user, &ev);
    return ZSH_OK;
}

int zsh_poll_event(ZshShim *s, ZshEvent *out) {
    if (!s || !out) return 0;
    pthread_mutex_lock(&s->lock);
    if (s->q_count == 0) {
        pthread_mutex_unlock(&s->lock);
        return 0;
    }
    *out = s->queue[s->q_head];
    s->q_head = (s->q_head + 1) % ZSH_EVENT_QUEUE;
    s->q_count--;
    pthread_mutex_unlock(&s->lock);
    return 1;
}

int zsh_event_count(ZshShim *s) {
    if (!s) return 0;
    pthread_mutex_lock(&s->lock);
    int n = s->q_count;
    pthread_mutex_unlock(&s->lock);
    return n;
}

uint32_t zsh_events_dropped(ZshShim *s) {
    if (!s) return 0;
    pthread_mutex_lock(&s->lock);
    uint32_t n = s->q_dropped;
    pthread_mutex_unlock(&s->lock);
    return n;
}

static void post_simple(ZshShim *s, ZshEventType type, int code, int value,
                        const char *path) {
    ZshEvent ev;
    memset(&ev, 0, sizeof(ev));
    ev.type = type;
    ev.code = code;
    ev.value = value;
    copy_str(ev.path, sizeof(ev.path), path);
    zsh_post_event(s, &ev);
}

/* ---------------- display ---------------- */

static int display_dims(ZshDisplay d, int *w, int *h) {
    if (d == ZSH_DISPLAY_MAIN) { *w = ZSH_LCD_W; *h = ZSH_LCD_H; return 1; }
    if (d == ZSH_DISPLAY_OUTER) { *w = ZSH_OUTER_W; *h = ZSH_OUTER_H; return 1; }
    return 0;
}

static uint16_t *fb_of(ZshShim *s, ZshDisplay d) {
    return d == ZSH_DISPLAY_OUTER ? s->fb_outer : s->fb_main;
}

uint16_t *zsh_display_framebuffer(ZshShim *s, ZshDisplay display,
                                  int *w_out, int *h_out) {
    int w, h;
    if (!s || !display_dims(display, &w, &h)) return NULL;
    if (w_out) *w_out = w;
    if (h_out) *h_out = h;
    return fb_of(s, display);
}

void zsh_display_mark_dirty(ZshShim *s, ZshDisplay display, ZshRect rect) {
    int w, h;
    if (!s || !display_dims(display, &w, &h)) return;
    int x0 = clampi(rect.x, 0, w), y0 = clampi(rect.y, 0, h);
    int x1 = clampi(rect.x + rect.w, 0, w), y1 = clampi(rect.y + rect.h, 0, h);
    if (x1 <= x0 || y1 <= y0) return;
    pthread_mutex_lock(&s->lock);
    if (!s->has_dirty[display]) {
        s->dirty[display] = (ZshRect){x0, y0, x1 - x0, y1 - y0};
        s->has_dirty[display] = 1;
    } else {
        ZshRect *d = &s->dirty[display];
        int dx1 = d->x + d->w, dy1 = d->y + d->h;
        if (x0 < d->x) d->x = x0;
        if (y0 < d->y) d->y = y0;
        if (x1 > dx1) dx1 = x1;
        if (y1 > dy1) dy1 = y1;
        d->w = dx1 - d->x;
        d->h = dy1 - d->y;
    }
    pthread_mutex_unlock(&s->lock);
}

int zsh_display_clear(ZshShim *s, ZshDisplay display, uint16_t color) {
    int w, h;
    if (!s || !display_dims(display, &w, &h)) return ZSH_EINVAL;
    pthread_mutex_lock(&s->lock);
    uint16_t *fb = fb_of(s, display);
    for (int i = 0; i < w * h; i++) fb[i] = color;
    pthread_mutex_unlock(&s->lock);
    zsh_display_mark_dirty(s, display, (ZshRect){0, 0, w, h});
    return ZSH_OK;
}

int zsh_display_pixel(ZshShim *s, ZshDisplay display, int x, int y,
                      uint16_t color) {
    int w, h;
    if (!s || !display_dims(display, &w, &h)) return ZSH_EINVAL;
    if (x < 0 || y < 0 || x >= w || y >= h) return ZSH_OK;  /* clipped */
    pthread_mutex_lock(&s->lock);
    fb_of(s, display)[y * w + x] = color;
    pthread_mutex_unlock(&s->lock);
    zsh_display_mark_dirty(s, display, (ZshRect){x, y, 1, 1});
    return ZSH_OK;
}

int zsh_display_fill_rect(ZshShim *s, ZshDisplay display,
                          int x, int y, int w, int h, uint16_t color) {
    int dw, dh;
    if (!s || !display_dims(display, &dw, &dh)) return ZSH_EINVAL;
    int x0 = clampi(x, 0, dw), y0 = clampi(y, 0, dh);
    int x1 = clampi(x + w, 0, dw), y1 = clampi(y + h, 0, dh);
    if (x1 <= x0 || y1 <= y0) return ZSH_OK;
    pthread_mutex_lock(&s->lock);
    uint16_t *fb = fb_of(s, display);
    for (int yy = y0; yy < y1; yy++)
        for (int xx = x0; xx < x1; xx++) fb[yy * dw + xx] = color;
    pthread_mutex_unlock(&s->lock);
    zsh_display_mark_dirty(s, display, (ZshRect){x0, y0, x1 - x0, y1 - y0});
    return ZSH_OK;
}

int zsh_display_blit565(ZshShim *s, ZshDisplay display, int dx, int dy,
                        int w, int h, const uint16_t *src, int src_stride_px) {
    int dw, dh;
    if (!s || !src || w <= 0 || h <= 0 || src_stride_px < w ||
        !display_dims(display, &dw, &dh))
        return ZSH_EINVAL;
    pthread_mutex_lock(&s->lock);
    uint16_t *fb = fb_of(s, display);
    for (int yy = 0; yy < h; yy++) {
        int ty = dy + yy;
        if (ty < 0 || ty >= dh) continue;
        for (int xx = 0; xx < w; xx++) {
            int tx = dx + xx;
            if (tx < 0 || tx >= dw) continue;
            fb[ty * dw + tx] = src[yy * src_stride_px + xx];
        }
    }
    pthread_mutex_unlock(&s->lock);
    zsh_display_mark_dirty(s, display, (ZshRect){dx, dy, w, h});
    return ZSH_OK;
}

int zsh_display_present(ZshShim *s, ZshDisplay display) {
    int w, h;
    if (!s || !display_dims(display, &w, &h)) return ZSH_EINVAL;
    if (!s->be.display_present) return ZSH_ENOTSUP;
    ZshRect dirty;
    pthread_mutex_lock(&s->lock);
    memcpy(s->present_scratch, fb_of(s, display),
           (size_t)w * h * sizeof(uint16_t));
    dirty = s->has_dirty[display] ? s->dirty[display]
                                  : (ZshRect){0, 0, w, h};
    s->has_dirty[display] = 0;
    pthread_mutex_unlock(&s->lock);
    return s->be.display_present(s->be.ctx, display, s->present_scratch,
                                 w, h, w, dirty);
}

int zsh_display_set_backlight(ZshShim *s, ZshDisplay display, int level) {
    int w, h;
    if (!s || !display_dims(display, &w, &h) || level < 0 || level > 100)
        return ZSH_EINVAL;
    s->backlight[display] = level;
    if (!s->be.display_backlight) return ZSH_ENOTSUP;
    return s->be.display_backlight(s->be.ctx, display, level);
}

int zsh_vibrate(ZshShim *s, int millis) {
    if (!s || millis <= 0 || millis > 10000) return ZSH_EINVAL;
    if (!s->be.vibrate) return ZSH_ENOTSUP;
    return s->be.vibrate(s->be.ctx, millis);
}

/* ---------------- keypad / flip ---------------- */

int zsh_inject_key(ZshShim *s, ZshKey key, int down) {
    if (!s || key < 0 || key >= ZSH_KEY_COUNT) return ZSH_EINVAL;
    pthread_mutex_lock(&s->lock);
    int was = s->key_down[key];
    s->key_down[key] = down != 0;
    pthread_mutex_unlock(&s->lock);
    if (was == (down != 0)) return ZSH_OK;  /* duplicate: no phantom event */
    post_simple(s, ZSH_EVENT_KEY, key, down != 0, NULL);
    return ZSH_OK;
}

int zsh_inject_flip(ZshShim *s, int open) {
    if (!s) return ZSH_EINVAL;
    pthread_mutex_lock(&s->lock);
    int changed = s->flip_open != (open != 0);
    s->flip_open = open != 0;
    pthread_mutex_unlock(&s->lock);
    if (changed) post_simple(s, ZSH_EVENT_FLIP, 0, open != 0, NULL);
    return ZSH_OK;
}

int zsh_key_is_down(ZshShim *s, ZshKey key) {
    if (!s || key < 0 || key >= ZSH_KEY_COUNT) return 0;
    pthread_mutex_lock(&s->lock);
    int d = s->key_down[key];
    pthread_mutex_unlock(&s->lock);
    return d;
}

int zsh_flip_is_open(ZshShim *s) { return s ? s->flip_open : 0; }

/* ---------------- audio ---------------- */

static int valid_rate_channels(int rate, int channels) {
    return rate >= 4000 && rate <= 48000 && (channels == 1 || channels == 2);
}

static int audio_replace_current(ZshShim *s) {
    if (!s->audio_playing) return ZSH_OK;
    int rc = s->be.audio_stop ? s->be.audio_stop(s->be.ctx) : ZSH_OK;
    s->audio_playing = 0;
    s->audio_paused = 0;
    s->audio_is_pcm_stream = 0;
    s->audio_channels = 0;
    return rc;
}

int zsh_audio_play_pcm_start(ZshShim *s, int sample_rate, int channels,
                             ZshAudioRoute route) {
    if (!s || !valid_rate_channels(sample_rate, channels) ||
        route < 0 || route >= ZSH_ROUTE_COUNT)
        return ZSH_EINVAL;
    if (!s->be.audio_play_pcm_start) return ZSH_ENOTSUP;
    audio_replace_current(s);
    int rc = s->be.audio_play_pcm_start(s->be.ctx, sample_rate, channels, route);
    if (rc == ZSH_OK) {
        s->audio_playing = 1;
        s->audio_paused = 0;
        s->audio_is_pcm_stream = 1;
        s->audio_channels = channels;
    }
    return rc;
}

int zsh_audio_pcm_channels(ZshShim *s) {
    return (s && s->audio_is_pcm_stream) ? s->audio_channels : 0;
}

int zsh_audio_play_pcm_write(ZshShim *s, const int16_t *samples, size_t frames) {
    if (!s || !samples || frames == 0) return ZSH_EINVAL;
    if (!s->audio_playing || !s->audio_is_pcm_stream) return ZSH_ESTATE;
    if (!s->be.audio_play_pcm_write) return ZSH_ENOTSUP;
    return s->be.audio_play_pcm_write(s->be.ctx, samples, frames);
}

int zsh_audio_play_file(ZshShim *s, const char *guest_path, int loop_count) {
    if (!s || loop_count == 0 || loop_count < -1) return ZSH_EINVAL;
    int rc = zsh_validate_guest_path(guest_path, NULL);
    if (rc != ZSH_OK) return rc;
    if (!s->be.audio_play_file) return ZSH_ENOTSUP;
    audio_replace_current(s);
    rc = s->be.audio_play_file(s->be.ctx, guest_path, loop_count);
    if (rc == ZSH_OK) {
        s->audio_playing = 1;
        s->audio_paused = 0;
        s->audio_is_pcm_stream = 0;
    }
    return rc;
}

int zsh_audio_play_buffer(ZshShim *s, const uint8_t *data, size_t len,
                          ZshAudioCodec codec, int loop_count) {
    if (!s || !data || len == 0 || codec < 0 || codec > ZSH_AUDIO_MMF ||
        loop_count == 0 || loop_count < -1)
        return ZSH_EINVAL;
    if (!s->be.audio_play_buffer) return ZSH_ENOTSUP;
    audio_replace_current(s);
    int rc = s->be.audio_play_buffer(s->be.ctx, data, len, codec, loop_count);
    if (rc == ZSH_OK) {
        s->audio_playing = 1;
        s->audio_paused = 0;
        s->audio_is_pcm_stream = 0;
    }
    return rc;
}

int zsh_audio_pause(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->audio_playing || s->audio_paused) return ZSH_ESTATE;
    int rc = s->be.audio_pause ? s->be.audio_pause(s->be.ctx) : ZSH_ENOTSUP;
    if (rc == ZSH_OK) s->audio_paused = 1;
    return rc;
}

int zsh_audio_resume(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->audio_playing || !s->audio_paused) return ZSH_ESTATE;
    int rc = s->be.audio_resume ? s->be.audio_resume(s->be.ctx) : ZSH_ENOTSUP;
    if (rc == ZSH_OK) s->audio_paused = 0;
    return rc;
}

int zsh_audio_stop(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->audio_playing) return ZSH_OK;
    int rc = s->be.audio_stop ? s->be.audio_stop(s->be.ctx) : ZSH_OK;
    s->audio_playing = 0;
    s->audio_paused = 0;
    s->audio_is_pcm_stream = 0;
    return rc;
}

int zsh_audio_is_playing(ZshShim *s) {
    return s && s->audio_playing && !s->audio_paused;
}
int zsh_audio_is_paused(ZshShim *s) { return s && s->audio_paused; }

int zsh_audio_tone(ZshShim *s, int freq_hz, int duration_ms, int volume) {
    if (!s || freq_hz < 20 || freq_hz > 20000 || duration_ms <= 0 ||
        duration_ms > 60000 || volume < 0 || volume > 100)
        return ZSH_EINVAL;
    if (s->muted || volume == 0) return ZSH_OK;
    if (!s->be.audio_tone) return ZSH_ENOTSUP;
    return s->be.audio_tone(s->be.ctx, freq_hz, duration_ms, volume);
}

int zsh_audio_note(ZshShim *s, int midi_note, int duration_ms, int volume) {
    if (midi_note < 0 || midi_note > 127) return ZSH_EINVAL;
    int freq = (int)(440.0 * pow(2.0, (midi_note - 69) / 12.0) + 0.5);
    return zsh_audio_tone(s, freq, duration_ms, volume);
}

int zsh_audio_set_volume(ZshShim *s, ZshAudioRoute route, int volume) {
    if (!s || route < 0 || route >= ZSH_ROUTE_COUNT ||
        volume < 0 || volume > 100)
        return ZSH_EINVAL;
    s->volume[route] = volume;
    if (!s->be.audio_set_volume) return ZSH_OK;  /* bookkeeping still done */
    return s->be.audio_set_volume(s->be.ctx, route, s->muted ? 0 : volume);
}

int zsh_audio_get_volume(ZshShim *s, ZshAudioRoute route) {
    if (!s || route < 0 || route >= ZSH_ROUTE_COUNT) return ZSH_EINVAL;
    return s->volume[route];
}

int zsh_audio_set_mute(ZshShim *s, int muted) {
    if (!s) return ZSH_EINVAL;
    s->muted = muted != 0;
    if (s->be.audio_set_volume)
        for (int i = 0; i < ZSH_ROUTE_COUNT; i++)
            s->be.audio_set_volume(s->be.ctx, (ZshAudioRoute)i,
                                   s->muted ? 0 : s->volume[i]);
    return ZSH_OK;
}

int zsh_audio_is_muted(ZshShim *s) { return s && s->muted; }

int zsh_audio_record_start(ZshShim *s, const char *guest_path,
                           ZshAudioCodec format, int sample_rate,
                           int channels) {
    if (!s || !valid_rate_channels(sample_rate, channels) ||
        (format != ZSH_AUDIO_PCM16 && format != ZSH_AUDIO_AMR_NB &&
         format != ZSH_AUDIO_AAC))
        return ZSH_EINVAL;
    int rc = validate_writable_path(guest_path);
    if (rc != ZSH_OK) return rc;
    if (s->audio_recording) return ZSH_EBUSY;
    if (!s->be.audio_record_start) return ZSH_ENOTSUP;
    rc = s->be.audio_record_start(s->be.ctx, guest_path, format,
                                  sample_rate, channels);
    if (rc == ZSH_OK) {
        s->audio_recording = 1;
        copy_str(s->record_path, sizeof(s->record_path), guest_path);
    }
    return rc;
}

int zsh_audio_record_stop(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->audio_recording) return ZSH_ESTATE;
    int rc = s->be.audio_record_stop ? s->be.audio_record_stop(s->be.ctx)
                                     : ZSH_OK;
    s->audio_recording = 0;
    if (rc == ZSH_OK)
        post_simple(s, ZSH_EVENT_RECORD_ENDED, 0, 0, s->record_path);
    return rc;
}

int zsh_audio_is_recording(ZshShim *s) { return s && s->audio_recording; }

/* ---------------- camera / video ---------------- */

int zsh_camera_preview_start(ZshShim *s, ZshCameraFacing facing, int fps) {
    if (!s || (facing != ZSH_CAMERA_BACK && facing != ZSH_CAMERA_FRONT) ||
        fps <= 0 || fps > 60)
        return ZSH_EINVAL;
    if (s->camera_previewing) return ZSH_OK;
    if (!s->be.camera_preview_start) return ZSH_ENOTSUP;
    int rc = s->be.camera_preview_start(s->be.ctx, facing, fps);
    if (rc == ZSH_OK) s->camera_previewing = 1;
    return rc;
}

int zsh_camera_preview_stop(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->camera_previewing) return ZSH_OK;
    if (s->video_recording) return ZSH_EBUSY;  /* recorder owns the session */
    int rc = s->be.camera_preview_stop ? s->be.camera_preview_stop(s->be.ctx)
                                       : ZSH_OK;
    s->camera_previewing = 0;
    return rc;
}

int zsh_camera_is_previewing(ZshShim *s) { return s && s->camera_previewing; }

int zsh_camera_capture(ZshShim *s, const char *guest_path,
                       int width, int height, int jpeg_quality) {
    if (!s || width < 0 || height < 0 || width > 8192 || height > 8192 ||
        jpeg_quality < 0 || jpeg_quality > 100)
        return ZSH_EINVAL;
    int rc = validate_writable_path(guest_path);
    if (rc != ZSH_OK) return rc;
    if (!s->be.camera_capture) return ZSH_ENOTSUP;
    return s->be.camera_capture(s->be.ctx, guest_path, width, height,
                                jpeg_quality);
}

int zsh_camera_set_flash(ZshShim *s, ZshFlashMode mode) {
    if (!s || mode < ZSH_FLASH_OFF || mode > ZSH_FLASH_TORCH)
        return ZSH_EINVAL;
    s->flash = mode;
    if (!s->be.camera_set_flash) return ZSH_OK;
    return s->be.camera_set_flash(s->be.ctx, mode);
}

int zsh_camera_set_zoom(ZshShim *s, int zoom_x100) {
    if (!s || zoom_x100 < 100 || zoom_x100 > 800) return ZSH_EINVAL;
    if (s->be.camera_set_zoom) {
        int rc = s->be.camera_set_zoom(s->be.ctx, zoom_x100);
        if (rc != ZSH_OK) return rc;
    }
    s->camera_zoom_x100 = zoom_x100;
    return ZSH_OK;
}

int zsh_camera_get_zoom(ZshShim *s) { return s ? s->camera_zoom_x100 : ZSH_EINVAL; }

int zsh_camera_set_preview_display(ZshShim *s, ZshDisplay display) {
    if (!s || (display != ZSH_DISPLAY_MAIN && display != ZSH_DISPLAY_OUTER))
        return ZSH_EINVAL;
    s->preview_display = display;
    return ZSH_OK;
}

ZshDisplay zsh_camera_get_preview_display(ZshShim *s) {
    return s ? s->preview_display : ZSH_DISPLAY_MAIN;
}

int zsh_camera_frame_in_display(ZshShim *s, ZshDisplay display,
                                const uint16_t *pixels, int w, int h) {
    if (!s || !pixels || w <= 0 || h <= 0 ||
        (display != ZSH_DISPLAY_MAIN && display != ZSH_DISPLAY_OUTER))
        return ZSH_EINVAL;
    int dw = display == ZSH_DISPLAY_MAIN ? ZSH_LCD_W : ZSH_OUTER_W;
    int dh = display == ZSH_DISPLAY_MAIN ? ZSH_LCD_H : ZSH_OUTER_H;
    uint16_t *fb = display == ZSH_DISPLAY_MAIN ? s->fb_main : s->fb_outer;
    pthread_mutex_lock(&s->lock);
    if (w == dw && h == dh) {
        memcpy(fb, pixels, (size_t)dw * dh * sizeof(uint16_t));
    } else {  /* nearest-neighbour scale into the target LCD */
        for (int y = 0; y < dh; y++) {
            const uint16_t *row = pixels + (size_t)(y * h / dh) * w;
            for (int x = 0; x < dw; x++)
                fb[y * dw + x] = row[x * w / dw];
        }
    }
    s->dirty[display] = (ZshRect){0, 0, dw, dh};
    s->has_dirty[display] = 1;
    pthread_mutex_unlock(&s->lock);
    int rc = zsh_display_present(s, display);
    post_simple(s, ZSH_EVENT_CAMERA_FRAME, 0, (int)display, NULL);
    return rc;
}

int zsh_camera_frame_in(ZshShim *s, const uint16_t *pixels, int w, int h) {
    if (!s) return ZSH_EINVAL;
    return zsh_camera_frame_in_display(s, s->preview_display, pixels, w, h);
}

int zsh_video_record_start(ZshShim *s, const char *guest_path,
                           int width, int height, int fps,
                           int bitrate_bps, ZshVideoCodec codec) {
    if (!s || width <= 0 || height <= 0 || width > 4096 || height > 4096 ||
        fps <= 0 || fps > 60 || bitrate_bps < 0 ||
        codec < ZSH_VIDEO_H263 || codec > ZSH_VIDEO_H264)
        return ZSH_EINVAL;
    int rc = validate_writable_path(guest_path);
    if (rc != ZSH_OK) return rc;
    if (s->video_recording) return ZSH_EBUSY;
    if (s->video_playing) return ZSH_EBUSY;
    if (!s->be.video_record_start) return ZSH_ENOTSUP;
    rc = s->be.video_record_start(s->be.ctx, guest_path, width, height, fps,
                                  bitrate_bps, codec);
    if (rc == ZSH_OK) {
        s->video_recording = 1;
        s->camera_previewing = 1;  /* recorder runs a preview session */
        copy_str(s->video_record_path, sizeof(s->video_record_path), guest_path);
    }
    return rc;
}

int zsh_video_record_stop(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->video_recording) return ZSH_ESTATE;
    int rc = s->be.video_record_stop ? s->be.video_record_stop(s->be.ctx)
                                     : ZSH_OK;
    s->video_recording = 0;
    if (rc == ZSH_OK)
        post_simple(s, ZSH_EVENT_VIDEO_RECORD_ENDED, 0, 0,
                    s->video_record_path);
    return rc;
}

int zsh_video_is_recording(ZshShim *s) { return s && s->video_recording; }

int zsh_video_play(ZshShim *s, const char *guest_path, int loop_count) {
    if (!s || loop_count == 0 || loop_count < -1) return ZSH_EINVAL;
    int rc = zsh_validate_guest_path(guest_path, NULL);
    if (rc != ZSH_OK) return rc;
    if (s->video_recording) return ZSH_EBUSY;
    if (!s->be.video_play) return ZSH_ENOTSUP;
    if (s->video_playing && s->be.video_stop) s->be.video_stop(s->be.ctx);
    rc = s->be.video_play(s->be.ctx, guest_path, loop_count);
    if (rc == ZSH_OK) {
        s->video_playing = 1;
        s->video_paused = 0;
        copy_str(s->video_play_path, sizeof(s->video_play_path), guest_path);
    } else {
        s->video_playing = 0;
    }
    return rc;
}

int zsh_video_pause(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->video_playing || s->video_paused) return ZSH_ESTATE;
    int rc = s->be.video_pause ? s->be.video_pause(s->be.ctx) : ZSH_ENOTSUP;
    if (rc == ZSH_OK) s->video_paused = 1;
    return rc;
}

int zsh_video_resume(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->video_playing || !s->video_paused) return ZSH_ESTATE;
    int rc = s->be.video_resume ? s->be.video_resume(s->be.ctx) : ZSH_ENOTSUP;
    if (rc == ZSH_OK) s->video_paused = 0;
    return rc;
}

int zsh_video_stop(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (!s->video_playing) return ZSH_OK;
    int rc = s->be.video_stop ? s->be.video_stop(s->be.ctx) : ZSH_OK;
    s->video_playing = 0;
    s->video_paused = 0;
    return rc;
}

int zsh_video_seek(ZshShim *s, int position_ms) {
    if (!s || position_ms < 0) return ZSH_EINVAL;
    if (!s->video_playing) return ZSH_ESTATE;
    if (!s->be.video_seek) return ZSH_ENOTSUP;
    return s->be.video_seek(s->be.ctx, position_ms);
}

int zsh_video_position(ZshShim *s, int *position_ms, int *duration_ms) {
    if (!s || !position_ms || !duration_ms) return ZSH_EINVAL;
    *position_ms = 0;
    *duration_ms = -1;
    if (!s->be.video_position) return ZSH_ENOTSUP;
    return s->be.video_position(s->be.ctx, position_ms, duration_ms);
}

int zsh_video_is_playing(ZshShim *s) {
    return s && s->video_playing && !s->video_paused;
}

/* ---------------- filesystem ---------------- */

static int file_slot(ZshShim *s, int handle) {
    if (!s || handle < 0 || handle >= ZSH_MAX_OPEN_FILES ||
        !s->files[handle].used)
        return -1;
    return handle;
}

int zsh_fs_open(ZshShim *s, const char *guest_path, int flags,
                int *handle_out) {
    if (!s || !handle_out) return ZSH_EINVAL;
    if (!(flags & (ZSH_FS_READ | ZSH_FS_WRITE))) return ZSH_EINVAL;
    if (flags & ~(ZSH_FS_READ | ZSH_FS_WRITE | ZSH_FS_CREATE |
                  ZSH_FS_TRUNC | ZSH_FS_APPEND))
        return ZSH_EINVAL;
    ZshVolume vol;
    int rc = zsh_validate_guest_path(guest_path, &vol);
    if (rc != ZSH_OK) return rc;
    if ((flags & (ZSH_FS_WRITE | ZSH_FS_CREATE | ZSH_FS_TRUNC |
                  ZSH_FS_APPEND)) &&
        (vol == ZSH_VOLUME_FACTORYFS || vol == ZSH_VOLUME_RSRC))
        return ZSH_EPERM;
    int slot = -1;
    for (int i = 0; i < ZSH_MAX_OPEN_FILES; i++)
        if (!s->files[i].used) { slot = i; break; }
    if (slot < 0) return ZSH_ENOMEM;
    if (!s->be.fs_open) return ZSH_ENOTSUP;
    int64_t host = -1;
    rc = s->be.fs_open(s->be.ctx, guest_path, flags, &host);
    if (rc != ZSH_OK) return rc;
    s->files[slot].used = 1;
    s->files[slot].flags = flags;
    s->files[slot].host_handle = host;
    *handle_out = slot;
    return ZSH_OK;
}

int zsh_fs_close(ZshShim *s, int handle) {
    if (file_slot(s, handle) < 0) return ZSH_EINVAL;
    int rc = s->be.fs_close ? s->be.fs_close(s->be.ctx,
                                             s->files[handle].host_handle)
                            : ZSH_OK;
    s->files[handle].used = 0;
    return rc;
}

int zsh_fs_read(ZshShim *s, int handle, uint8_t *buf, size_t len,
                size_t *read_out) {
    if (file_slot(s, handle) < 0 || !buf || !read_out) return ZSH_EINVAL;
    *read_out = 0;
    if (!(s->files[handle].flags & ZSH_FS_READ)) return ZSH_EPERM;
    if (!s->be.fs_read) return ZSH_ENOTSUP;
    return s->be.fs_read(s->be.ctx, s->files[handle].host_handle, buf, len,
                         read_out);
}

int zsh_fs_write(ZshShim *s, int handle, const uint8_t *buf, size_t len,
                 size_t *written_out) {
    if (file_slot(s, handle) < 0 || !buf || !written_out) return ZSH_EINVAL;
    *written_out = 0;
    if (!(s->files[handle].flags & ZSH_FS_WRITE)) return ZSH_EPERM;
    if (!s->be.fs_write) return ZSH_ENOTSUP;
    return s->be.fs_write(s->be.ctx, s->files[handle].host_handle, buf, len,
                          written_out);
}

int zsh_fs_seek(ZshShim *s, int handle, int64_t offset, int whence,
                int64_t *pos_out) {
    if (file_slot(s, handle) < 0 || whence < 0 || whence > 2)
        return ZSH_EINVAL;
    if (!s->be.fs_seek) return ZSH_ENOTSUP;
    return s->be.fs_seek(s->be.ctx, s->files[handle].host_handle, offset,
                         whence, pos_out);
}

int zsh_fs_stat(ZshShim *s, const char *guest_path, ZshStat *out) {
    if (!s || !out) return ZSH_EINVAL;
    int rc = zsh_validate_guest_path(guest_path, NULL);
    if (rc != ZSH_OK) return rc;
    if (!s->be.fs_stat) return ZSH_ENOTSUP;
    return s->be.fs_stat(s->be.ctx, guest_path, out);
}

int zsh_fs_exists(ZshShim *s, const char *guest_path) {
    ZshStat st;
    int rc = zsh_fs_stat(s, guest_path, &st);
    if (rc == ZSH_OK) return 1;
    if (rc == ZSH_ENOENT) return 0;
    return rc;
}

int zsh_fs_list(ZshShim *s, const char *guest_dir, ZshDirEntry *entries,
                int max_entries, int *count_out) {
    if (!s || !entries || max_entries <= 0 || !count_out) return ZSH_EINVAL;
    *count_out = 0;
    int rc = zsh_validate_guest_path(guest_dir, NULL);
    if (rc != ZSH_OK) return rc;
    if (!s->be.fs_list) return ZSH_ENOTSUP;
    return s->be.fs_list(s->be.ctx, guest_dir, entries, max_entries, count_out);
}

int zsh_fs_mkdir(ZshShim *s, const char *guest_path) {
    if (!s) return ZSH_EINVAL;
    int rc = validate_writable_path(guest_path);
    if (rc != ZSH_OK) return rc;
    if (!s->be.fs_mkdir) return ZSH_ENOTSUP;
    return s->be.fs_mkdir(s->be.ctx, guest_path);
}

int zsh_fs_remove(ZshShim *s, const char *guest_path) {
    if (!s) return ZSH_EINVAL;
    int rc = validate_writable_path(guest_path);
    if (rc != ZSH_OK) return rc;
    if (!s->be.fs_remove) return ZSH_ENOTSUP;
    return s->be.fs_remove(s->be.ctx, guest_path);
}

int zsh_fs_rename(ZshShim *s, const char *from, const char *to) {
    if (!s) return ZSH_EINVAL;
    int rc = validate_writable_path(from);
    if (rc != ZSH_OK) return rc;
    rc = validate_writable_path(to);
    if (rc != ZSH_OK) return rc;
    if (!s->be.fs_rename) return ZSH_ENOTSUP;
    return s->be.fs_rename(s->be.ctx, from, to);
}

int zsh_fs_volume_info(ZshShim *s, ZshVolume volume,
                       uint64_t *total_bytes, uint64_t *free_bytes) {
    if (!s || volume < 0 || volume >= ZSH_VOLUME_COUNT ||
        !total_bytes || !free_bytes)
        return ZSH_EINVAL;
    if (!s->be.fs_volume_info) return ZSH_ENOTSUP;
    return s->be.fs_volume_info(s->be.ctx, volume, total_bytes, free_bytes);
}

/* ---------------- telephony (fake modem) ---------------- */

static int valid_number(const char *number) {
    if (!number || !number[0]) return 0;
    size_t n = strlen(number);
    if (n > 32) return 0;
    for (size_t i = 0; i < n; i++) {
        char c = number[i];
        if (!(c >= '0' && c <= '9') && c != '+' && c != '*' && c != '#')
            return 0;
    }
    return 1;
}

int zsh_tel_registration(ZshShim *s, ZshRegState *state, int *signal0_100) {
    if (!s || !state || !signal0_100) return ZSH_EINVAL;
    if (s->be.tel_registration) {
        int rc = s->be.tel_registration(s->be.ctx, state, signal0_100);
        if (rc == ZSH_OK) {
            s->reg_state = *state;
            s->signal = clampi(*signal0_100, 0, 100);
            *signal0_100 = s->signal;
        }
        return rc;
    }
    *state = s->reg_state;
    *signal0_100 = s->signal;
    return ZSH_OK;
}

int zsh_tel_dial(ZshShim *s, const char *number) {
    if (!s || !valid_number(number)) return ZSH_EINVAL;
    if (s->call_state != ZSH_CALL_IDLE) return ZSH_EBUSY;
    if (!s->be.tel_dial) return ZSH_ENOTSUP;
    int rc = s->be.tel_dial(s->be.ctx, number);
    if (rc == ZSH_OK) s->call_state = ZSH_CALL_DIALING;
    return rc;
}

int zsh_tel_answer(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (s->call_state != ZSH_CALL_RINGING) return ZSH_ESTATE;
    int rc = s->be.tel_answer ? s->be.tel_answer(s->be.ctx) : ZSH_ENOTSUP;
    if (rc == ZSH_OK) s->call_state = ZSH_CALL_ACTIVE;
    return rc;
}

int zsh_tel_hangup(ZshShim *s) {
    if (!s) return ZSH_EINVAL;
    if (s->call_state == ZSH_CALL_IDLE) return ZSH_OK;
    int rc = s->be.tel_hangup ? s->be.tel_hangup(s->be.ctx) : ZSH_OK;
    s->call_state = ZSH_CALL_IDLE;
    return rc;
}

ZshCallState zsh_tel_call_state(ZshShim *s) {
    return s ? s->call_state : ZSH_CALL_IDLE;
}

int zsh_tel_send_sms(ZshShim *s, const char *address, const char *text) {
    if (!s || !valid_number(address) || !text || !text[0] ||
        strlen(text) > 1600)
        return ZSH_EINVAL;
    if (!s->be.tel_send_sms) return ZSH_ENOTSUP;
    return s->be.tel_send_sms(s->be.ctx, address, text);
}

int zsh_tel_send_sms_binary(ZshShim *s, const char *address,
                            const uint8_t *data, size_t len, int port) {
    if (!s || !valid_number(address) || !data || len == 0 || len > 140 ||
        port < 0 || port > 65535)
        return ZSH_EINVAL;
    if (!s->be.tel_send_sms_binary) return ZSH_ENOTSUP;
    return s->be.tel_send_sms_binary(s->be.ctx, address, data, len, port);
}

int zsh_tel_battery(ZshShim *s, int *percent, int *charging) {
    if (!s || !percent || !charging) return ZSH_EINVAL;
    if (s->be.tel_battery) {
        int rc = s->be.tel_battery(s->be.ctx, percent, charging);
        if (rc == ZSH_OK) {
            s->battery_pct = clampi(*percent, 0, 100);
            s->battery_charging = *charging != 0;
            *percent = s->battery_pct;
        }
        return rc;
    }
    *percent = s->battery_pct;
    *charging = s->battery_charging;
    return ZSH_OK;
}

int zsh_tel_imei(ZshShim *s, char *buf, size_t cap) {
    if (!s || !buf || cap < 16) return ZSH_EINVAL;
    if (!s->be.tel_imei) return ZSH_ENOTSUP;
    return s->be.tel_imei(s->be.ctx, buf, cap);
}
