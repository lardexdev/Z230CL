/* Host unit tests for the HLE shim core with a mock backend.
 * Exercises validation, state machines, event queue/callback, display,
 * keypad, audio/camera/video dispatch, filesystem handles and the fake
 * modem boundary. No Android, no firmware. */
#include "../z230_shim.h"

#include <stdio.h>
#include <string.h>

static int checks, failures;
#define CHECK(cond) do { \
    checks++; \
    if (!(cond)) { failures++; \
        printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond); } \
} while (0)
#define CHECK_EQ(a, b) do { \
    long long _a = (long long)(a), _b = (long long)(b); checks++; \
    if (_a != _b) { failures++; \
        printf("FAIL %s:%d: %s=%lld != %s=%lld\n", \
               __FILE__, __LINE__, #a, _a, #b, _b); } \
} while (0)

/* ---------------- mock backend ---------------- */

typedef struct {
    int present_calls, last_present_w, last_present_h;
    uint16_t last_present_px0;
    ZshRect last_dirty;
    int backlight_calls, vibrate_ms;
    int pcm_start_calls, pcm_rate, pcm_channels;
    size_t pcm_frames_written;
    int play_file_calls, play_buffer_calls, pause_calls, resume_calls;
    int stop_calls, tone_calls, tone_freq, last_volume[ZSH_ROUTE_COUNT];
    int record_start_calls, record_stop_calls;
    char last_path[ZSH_PATH_MAX];
    int preview_start_calls, preview_stop_calls, capture_calls, flash_calls;
    int video_record_start_calls, video_record_stop_calls;
    int video_play_calls, video_stop_calls, video_seek_ms;
    /* tiny in-memory file */
    uint8_t file_data[4096];
    size_t file_len;
    int64_t file_pos;
    int file_open;
    int sms_calls, dial_calls, hangup_calls;
    char last_sms_addr[64], last_sms_text[256];
} Mock;

static int m_present(void *ctx, ZshDisplay d, const uint16_t *px, int w, int h,
                     int stride, ZshRect dirty) {
    Mock *m = ctx; (void)d; (void)stride;
    m->present_calls++; m->last_present_w = w; m->last_present_h = h;
    m->last_present_px0 = px[0]; m->last_dirty = dirty;
    return ZSH_OK;
}
static int m_backlight(void *ctx, ZshDisplay d, int level) {
    Mock *m = ctx; (void)d; (void)level; m->backlight_calls++; return ZSH_OK;
}
static int m_vibrate(void *ctx, int ms) {
    ((Mock *)ctx)->vibrate_ms = ms; return ZSH_OK;
}
static int m_pcm_start(void *ctx, int rate, int ch, ZshAudioRoute r) {
    Mock *m = ctx; (void)r;
    m->pcm_start_calls++; m->pcm_rate = rate; m->pcm_channels = ch;
    return ZSH_OK;
}
static int m_pcm_write(void *ctx, const int16_t *s, size_t frames) {
    Mock *m = ctx; (void)s; m->pcm_frames_written += frames; return ZSH_OK;
}
static int m_play_file(void *ctx, const char *path, int loop) {
    Mock *m = ctx; (void)loop;
    m->play_file_calls++;
    snprintf(m->last_path, sizeof(m->last_path), "%s", path);
    if (strstr(path, "missing")) return ZSH_ENOENT;
    return ZSH_OK;
}
static int m_play_buffer(void *ctx, const uint8_t *d, size_t len,
                         ZshAudioCodec c, int loop) {
    Mock *m = ctx; (void)d; (void)len; (void)c; (void)loop;
    m->play_buffer_calls++; return ZSH_OK;
}
static int m_pause(void *ctx) { ((Mock *)ctx)->pause_calls++; return ZSH_OK; }
static int m_resume(void *ctx) { ((Mock *)ctx)->resume_calls++; return ZSH_OK; }
static int m_stop(void *ctx) { ((Mock *)ctx)->stop_calls++; return ZSH_OK; }
static int m_tone(void *ctx, int freq, int dur, int vol) {
    Mock *m = ctx; (void)dur; (void)vol;
    m->tone_calls++; m->tone_freq = freq; return ZSH_OK;
}
static int m_set_volume(void *ctx, ZshAudioRoute r, int vol) {
    ((Mock *)ctx)->last_volume[r] = vol; return ZSH_OK;
}
static int m_record_start(void *ctx, const char *path, ZshAudioCodec f,
                          int rate, int ch) {
    Mock *m = ctx; (void)f; (void)rate; (void)ch;
    m->record_start_calls++;
    snprintf(m->last_path, sizeof(m->last_path), "%s", path);
    return ZSH_OK;
}
static int m_record_stop(void *ctx) {
    ((Mock *)ctx)->record_stop_calls++; return ZSH_OK;
}
static int m_preview_start(void *ctx, ZshCameraFacing f, int fps) {
    Mock *m = ctx; (void)f; (void)fps; m->preview_start_calls++; return ZSH_OK;
}
static int m_preview_stop(void *ctx) {
    ((Mock *)ctx)->preview_stop_calls++; return ZSH_OK;
}
static int m_capture(void *ctx, const char *path, int w, int h, int q) {
    Mock *m = ctx; (void)w; (void)h; (void)q;
    m->capture_calls++;
    snprintf(m->last_path, sizeof(m->last_path), "%s", path);
    return ZSH_OK;
}
static int m_flash(void *ctx, ZshFlashMode mode) {
    Mock *m = ctx; (void)mode; m->flash_calls++; return ZSH_OK;
}
static int m_vrec_start(void *ctx, const char *path, int w, int h, int fps,
                        int br, ZshVideoCodec c) {
    Mock *m = ctx; (void)w; (void)h; (void)fps; (void)br; (void)c;
    m->video_record_start_calls++;
    snprintf(m->last_path, sizeof(m->last_path), "%s", path);
    return ZSH_OK;
}
static int m_vrec_stop(void *ctx) {
    ((Mock *)ctx)->video_record_stop_calls++; return ZSH_OK;
}
static int m_vplay(void *ctx, const char *path, int loop) {
    Mock *m = ctx; (void)loop;
    m->video_play_calls++;
    snprintf(m->last_path, sizeof(m->last_path), "%s", path);
    return ZSH_OK;
}
static int m_vstop(void *ctx) { ((Mock *)ctx)->video_stop_calls++; return ZSH_OK; }
static int m_vseek(void *ctx, int pos) {
    ((Mock *)ctx)->video_seek_ms = pos; return ZSH_OK;
}
static int m_vpos(void *ctx, int *pos, int *dur) {
    (void)ctx; *pos = 1234; *dur = 60000; return ZSH_OK;
}
static int m_fs_open(void *ctx, const char *path, int flags, int64_t *h) {
    Mock *m = ctx;
    if (strstr(path, "missing") && !(flags & ZSH_FS_CREATE)) return ZSH_ENOENT;
    if (flags & ZSH_FS_TRUNC) m->file_len = 0;
    m->file_pos = (flags & ZSH_FS_APPEND) ? (int64_t)m->file_len : 0;
    m->file_open = 1;
    *h = 42;
    return ZSH_OK;
}
static int m_fs_close(void *ctx, int64_t h) {
    Mock *m = ctx; (void)h; m->file_open = 0; return ZSH_OK;
}
static int m_fs_read(void *ctx, int64_t h, uint8_t *buf, size_t len,
                     size_t *out) {
    Mock *m = ctx; (void)h;
    size_t avail = m->file_pos < (int64_t)m->file_len
                       ? m->file_len - (size_t)m->file_pos : 0;
    if (len > avail) len = avail;
    memcpy(buf, m->file_data + m->file_pos, len);
    m->file_pos += (int64_t)len;
    *out = len;
    return ZSH_OK;
}
static int m_fs_write(void *ctx, int64_t h, const uint8_t *buf, size_t len,
                      size_t *out) {
    Mock *m = ctx; (void)h;
    if ((size_t)m->file_pos + len > sizeof(m->file_data)) return ZSH_ENOMEM;
    memcpy(m->file_data + m->file_pos, buf, len);
    m->file_pos += (int64_t)len;
    if ((size_t)m->file_pos > m->file_len) m->file_len = (size_t)m->file_pos;
    *out = len;
    return ZSH_OK;
}
static int m_fs_seek(void *ctx, int64_t h, int64_t off, int whence,
                     int64_t *pos) {
    Mock *m = ctx; (void)h;
    int64_t base = whence == 0 ? 0 : whence == 1 ? m->file_pos
                                                 : (int64_t)m->file_len;
    m->file_pos = base + off;
    if (m->file_pos < 0) m->file_pos = 0;
    if (pos) *pos = m->file_pos;
    return ZSH_OK;
}
static int m_fs_stat(void *ctx, const char *path, ZshStat *out) {
    Mock *m = ctx;
    if (strstr(path, "missing")) return ZSH_ENOENT;
    out->size = m->file_len;
    out->modified_ms = 123456789;
    out->is_dir = path[strlen(path) - 1] == '/';
    return ZSH_OK;
}
static int m_fs_list(void *ctx, const char *dir, ZshDirEntry *e, int max,
                     int *count) {
    (void)ctx; (void)dir;
    if (max < 2) { *count = 0; return ZSH_OK; }
    memset(e, 0, sizeof(*e) * 2);
    snprintf(e[0].name, sizeof(e[0].name), "IMG0001.jpg");
    e[0].size = 54321;
    snprintf(e[1].name, sizeof(e[1].name), "Videos");
    e[1].is_dir = 1;
    *count = 2;
    return ZSH_OK;
}
static int m_ok_path(void *ctx, const char *p) { (void)ctx; (void)p; return ZSH_OK; }
static int m_rename(void *ctx, const char *a, const char *b) {
    (void)ctx; (void)a; (void)b; return ZSH_OK;
}
static int m_vol_info(void *ctx, ZshVolume v, uint64_t *t, uint64_t *f) {
    (void)ctx; (void)v; *t = 1u << 30; *f = 1u << 29; return ZSH_OK;
}
static int m_reg(void *ctx, ZshRegState *st, int *sig) {
    (void)ctx; *st = ZSH_REG_HOME; *sig = 75; return ZSH_OK;
}
static int m_dial(void *ctx, const char *n) {
    Mock *m = ctx; (void)n; m->dial_calls++; return ZSH_OK;
}
static int m_hangup(void *ctx) { ((Mock *)ctx)->hangup_calls++; return ZSH_OK; }
static int m_sms(void *ctx, const char *addr, const char *text) {
    Mock *m = ctx;
    m->sms_calls++;
    snprintf(m->last_sms_addr, sizeof(m->last_sms_addr), "%s", addr);
    snprintf(m->last_sms_text, sizeof(m->last_sms_text), "%s", text);
    return ZSH_OK;
}
static int m_sms_bin(void *ctx, const char *a, const uint8_t *d, size_t len,
                     int port) {
    (void)a; (void)d; (void)len; (void)port;
    ((Mock *)ctx)->sms_calls++; return ZSH_OK;
}
static int m_battery(void *ctx, int *pct, int *chg) {
    (void)ctx; *pct = 87; *chg = 1; return ZSH_OK;
}
static int m_imei(void *ctx, char *buf, size_t cap) {
    (void)ctx; snprintf(buf, cap, "000000000000000"); return ZSH_OK;
}

static ZshBackend mock_backend(Mock *m) {
    ZshBackend be;
    memset(&be, 0, sizeof(be));
    be.ctx = m;
    be.display_present = m_present;
    be.display_backlight = m_backlight;
    be.vibrate = m_vibrate;
    be.audio_play_pcm_start = m_pcm_start;
    be.audio_play_pcm_write = m_pcm_write;
    be.audio_play_file = m_play_file;
    be.audio_play_buffer = m_play_buffer;
    be.audio_pause = m_pause;
    be.audio_resume = m_resume;
    be.audio_stop = m_stop;
    be.audio_tone = m_tone;
    be.audio_set_volume = m_set_volume;
    be.audio_record_start = m_record_start;
    be.audio_record_stop = m_record_stop;
    be.camera_preview_start = m_preview_start;
    be.camera_preview_stop = m_preview_stop;
    be.camera_capture = m_capture;
    be.camera_set_flash = m_flash;
    be.video_record_start = m_vrec_start;
    be.video_record_stop = m_vrec_stop;
    be.video_play = m_vplay;
    be.video_pause = m_pause;
    be.video_resume = m_resume;
    be.video_stop = m_vstop;
    be.video_seek = m_vseek;
    be.video_position = m_vpos;
    be.fs_open = m_fs_open;
    be.fs_close = m_fs_close;
    be.fs_read = m_fs_read;
    be.fs_write = m_fs_write;
    be.fs_seek = m_fs_seek;
    be.fs_stat = m_fs_stat;
    be.fs_list = m_fs_list;
    be.fs_mkdir = m_ok_path;
    be.fs_remove = m_ok_path;
    be.fs_rename = m_rename;
    be.fs_volume_info = m_vol_info;
    be.tel_registration = m_reg;
    be.tel_dial = m_dial;
    be.tel_answer = m_hangup;
    be.tel_hangup = m_hangup;
    be.tel_send_sms = m_sms;
    be.tel_send_sms_binary = m_sms_bin;
    be.tel_battery = m_battery;
    be.tel_imei = m_imei;
    return be;
}

/* event callback recorder */
static int cb_events;
static ZshEvent cb_last;
static void on_event(void *user, const ZshEvent *ev) {
    (void)user;
    cb_events++;
    cb_last = *ev;
}

int main(void) {
    Mock m;
    memset(&m, 0, sizeof(m));
    ZshBackend be = mock_backend(&m);
    ZshShim *s = zsh_create(&be);
    CHECK(s != NULL);
    zsh_set_event_callback(s, on_event, NULL);
    ZshEvent ev;

    /* ---- path validation ---- */
    ZshVolume vol;
    CHECK_EQ(zsh_validate_guest_path("efs:/camera/IMG0001.jpg", &vol), ZSH_OK);
    CHECK_EQ(vol, ZSH_VOLUME_EFS);
    CHECK_EQ(zsh_validate_guest_path("sdcard:/", &vol), ZSH_OK);
    CHECK_EQ(zsh_validate_guest_path("/etc/passwd", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path("efs:/../secret", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path("efs:/a/../../b", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path("efs:\\windows", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path("unknown:/x", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path("efs:relative", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path("", NULL), ZSH_EINVAL);
    CHECK_EQ(zsh_validate_guest_path(NULL, NULL), ZSH_EINVAL);

    /* ---- display ---- */
    int w, h;
    uint16_t *fb = zsh_display_framebuffer(s, ZSH_DISPLAY_MAIN, &w, &h);
    CHECK(fb != NULL); CHECK_EQ(w, 176); CHECK_EQ(h, 220);
    CHECK_EQ(zsh_display_clear(s, ZSH_DISPLAY_MAIN, zsh_rgb565(255, 0, 0)),
             ZSH_OK);
    CHECK_EQ(fb[0], 0xf800);
    CHECK_EQ(zsh_display_fill_rect(s, ZSH_DISPLAY_MAIN, 10, 10, 20, 5, 0x07e0),
             ZSH_OK);
    CHECK_EQ(fb[10 * 176 + 10], 0x07e0);
    CHECK_EQ(zsh_display_pixel(s, ZSH_DISPLAY_MAIN, -5, 9999, 0xffff), ZSH_OK);
    uint16_t sprite[4] = {1, 2, 3, 4};
    CHECK_EQ(zsh_display_blit565(s, ZSH_DISPLAY_OUTER, 0, 0, 2, 2, sprite, 2),
             ZSH_OK);
    CHECK_EQ(zsh_display_present(s, ZSH_DISPLAY_MAIN), ZSH_OK);
    CHECK_EQ(m.present_calls, 1);
    CHECK_EQ(m.last_present_w, 176); CHECK_EQ(m.last_present_h, 220);
    CHECK_EQ(m.last_present_px0, 0xf800);
    CHECK_EQ(zsh_display_present(s, ZSH_DISPLAY_OUTER), ZSH_OK);
    CHECK_EQ(m.last_present_w, 96); CHECK_EQ(m.last_present_h, 96);
    CHECK_EQ(zsh_display_set_backlight(s, ZSH_DISPLAY_MAIN, 50), ZSH_OK);
    CHECK_EQ(zsh_display_set_backlight(s, ZSH_DISPLAY_MAIN, 101), ZSH_EINVAL);
    CHECK_EQ(zsh_vibrate(s, 200), ZSH_OK);
    CHECK_EQ(m.vibrate_ms, 200);
    CHECK_EQ(zsh_vibrate(s, 0), ZSH_EINVAL);

    /* YUV helper: neutral grey Y=128,U=V=128 -> r=g=b=128 */
    {
        uint8_t y[4] = {128, 128, 128, 128}, u[1] = {128}, v[1] = {128};
        uint16_t out[4];
        zsh_yuv420_to_rgb565(y, u, v, 2, 2, 2, 1, out, 2, 2, 2);
        CHECK_EQ(out[0], zsh_rgb565(128, 128, 128));
    }

    /* ---- keypad / flip / events ---- */
    CHECK_EQ(zsh_inject_key(s, ZSH_KEY_NUM5, 1), ZSH_OK);
    CHECK_EQ(zsh_inject_key(s, ZSH_KEY_NUM5, 1), ZSH_OK);  /* duplicate */
    CHECK_EQ(zsh_event_count(s), 1);
    CHECK(zsh_key_is_down(s, ZSH_KEY_NUM5));
    CHECK_EQ(zsh_key_ascii(ZSH_KEY_NUM5), '5');
    CHECK_EQ(zsh_key_ascii(ZSH_KEY_STAR), '*');
    CHECK_EQ(zsh_key_ascii(ZSH_KEY_OK), 0);
    CHECK_EQ(zsh_poll_event(s, &ev), 1);
    CHECK_EQ(ev.type, ZSH_EVENT_KEY);
    CHECK_EQ(ev.code, ZSH_KEY_NUM5);
    CHECK_EQ(ev.value, 1);
    CHECK_EQ(zsh_inject_key(s, ZSH_KEY_NUM5, 0), ZSH_OK);
    CHECK(!zsh_key_is_down(s, ZSH_KEY_NUM5));
    CHECK_EQ(zsh_inject_key(s, (ZshKey)999, 1), ZSH_EINVAL);
    CHECK_EQ(zsh_inject_flip(s, 0), ZSH_OK);
    CHECK(!zsh_flip_is_open(s));
    CHECK_EQ(zsh_inject_flip(s, 1), ZSH_OK);
    CHECK(zsh_flip_is_open(s));
    while (zsh_poll_event(s, &ev)) { }  /* drain */
    CHECK(cb_events >= 4);
    CHECK_EQ(zsh_post_event(s, &(ZshEvent){.type = ZSH_EVENT_NONE}),
             ZSH_EINVAL);

    /* queue overflow drops oldest, counts drops */
    for (int i = 0; i < ZSH_EVENT_QUEUE + 10; i++) {
        memset(&ev, 0, sizeof(ev));
        ev.type = ZSH_EVENT_BATTERY;
        ev.value = i % 101;
        CHECK_EQ(zsh_post_event(s, &ev), ZSH_OK);
    }
    CHECK_EQ(zsh_event_count(s), ZSH_EVENT_QUEUE);
    CHECK_EQ(zsh_events_dropped(s), 10);
    while (zsh_poll_event(s, &ev)) { }

    /* ---- audio playback ---- */
    int16_t pcm[480];
    memset(pcm, 0, sizeof(pcm));
    CHECK_EQ(zsh_audio_play_pcm_write(s, pcm, 240), ZSH_ESTATE);
    CHECK_EQ(zsh_audio_play_pcm_start(s, 8000, 1, ZSH_ROUTE_SPEAKER), ZSH_OK);
    CHECK(zsh_audio_is_playing(s));
    CHECK_EQ(zsh_audio_play_pcm_write(s, pcm, 240), ZSH_OK);
    CHECK_EQ(m.pcm_frames_written, 240);
    CHECK_EQ(zsh_audio_play_pcm_start(s, 999, 1, ZSH_ROUTE_SPEAKER),
             ZSH_EINVAL);
    CHECK_EQ(zsh_audio_pause(s), ZSH_OK);
    CHECK(zsh_audio_is_paused(s));
    CHECK(!zsh_audio_is_playing(s));
    CHECK_EQ(zsh_audio_pause(s), ZSH_ESTATE);
    CHECK_EQ(zsh_audio_resume(s), ZSH_OK);
    /* file playback replaces PCM stream */
    CHECK_EQ(zsh_audio_play_file(s, "sdcard:/Music/song.mp3", 1), ZSH_OK);
    CHECK_EQ(m.stop_calls, 1);
    CHECK(strcmp(m.last_path, "sdcard:/Music/song.mp3") == 0);
    CHECK_EQ(zsh_audio_play_file(s, "sdcard:/missing.mp3", 1), ZSH_ENOENT);
    CHECK(!zsh_audio_is_playing(s));
    CHECK_EQ(zsh_audio_play_file(s, "../escape.mp3", 1), ZSH_EINVAL);
    const uint8_t amr[] = "#!AMR\n....";
    CHECK_EQ(zsh_audio_play_buffer(s, amr, sizeof(amr), ZSH_AUDIO_AMR_NB, -1),
             ZSH_OK);
    CHECK_EQ(m.play_buffer_calls, 1);
    /* host reports end -> state cleared */
    memset(&ev, 0, sizeof(ev));
    ev.type = ZSH_EVENT_AUDIO_ENDED;
    CHECK_EQ(zsh_post_event(s, &ev), ZSH_OK);
    CHECK(!zsh_audio_is_playing(s));
    while (zsh_poll_event(s, &ev)) { }

    /* tone / note / volume / mute */
    CHECK_EQ(zsh_audio_tone(s, 941, 120, 80), ZSH_OK);   /* DTMF-ish */
    CHECK_EQ(m.tone_freq, 941);
    CHECK_EQ(zsh_audio_note(s, 69, 200, 100), ZSH_OK);
    CHECK_EQ(m.tone_freq, 440);
    CHECK_EQ(zsh_audio_tone(s, 5, 100, 50), ZSH_EINVAL);
    CHECK_EQ(zsh_audio_set_volume(s, ZSH_ROUTE_SPEAKER, 33), ZSH_OK);
    CHECK_EQ(zsh_audio_get_volume(s, ZSH_ROUTE_SPEAKER), 33);
    CHECK_EQ(m.last_volume[ZSH_ROUTE_SPEAKER], 33);
    CHECK_EQ(zsh_audio_set_volume(s, ZSH_ROUTE_SPEAKER, 101), ZSH_EINVAL);
    int tones_before = m.tone_calls;
    CHECK_EQ(zsh_audio_set_mute(s, 1), ZSH_OK);
    CHECK(zsh_audio_is_muted(s));
    CHECK_EQ(m.last_volume[ZSH_ROUTE_SPEAKER], 0);
    CHECK_EQ(zsh_audio_tone(s, 440, 100, 100), ZSH_OK);
    CHECK_EQ(m.tone_calls, tones_before);  /* muted: no backend call */
    CHECK_EQ(zsh_audio_set_mute(s, 0), ZSH_OK);
    CHECK_EQ(m.last_volume[ZSH_ROUTE_SPEAKER], 33);

    /* ---- audio recording ---- */
    CHECK_EQ(zsh_audio_record_stop(s), ZSH_ESTATE);
    CHECK_EQ(zsh_audio_record_start(s, "efs:/voice/memo.wav",
                                    ZSH_AUDIO_PCM16, 8000, 1), ZSH_OK);
    CHECK(zsh_audio_is_recording(s));
    CHECK_EQ(zsh_audio_record_start(s, "efs:/voice/other.wav",
                                    ZSH_AUDIO_PCM16, 8000, 1), ZSH_EBUSY);
    CHECK_EQ(zsh_audio_record_start(s, "factoryfs:/memo.wav",
                                    ZSH_AUDIO_PCM16, 8000, 1), ZSH_EPERM);
    CHECK_EQ(zsh_audio_record_stop(s), ZSH_OK);
    CHECK(!zsh_audio_is_recording(s));
    CHECK_EQ(zsh_poll_event(s, &ev), 1);
    CHECK_EQ(ev.type, ZSH_EVENT_RECORD_ENDED);
    CHECK(strcmp(ev.path, "efs:/voice/memo.wav") == 0);

    /* ---- camera ---- */
    CHECK_EQ(zsh_camera_preview_start(s, ZSH_CAMERA_BACK, 15), ZSH_OK);
    CHECK(zsh_camera_is_previewing(s));
    CHECK_EQ(zsh_camera_preview_start(s, ZSH_CAMERA_BACK, 15), ZSH_OK);
    CHECK_EQ(m.preview_start_calls, 1);  /* idempotent */
    CHECK_EQ(zsh_camera_preview_start(s, ZSH_CAMERA_BACK, 0), ZSH_EINVAL);
    CHECK_EQ(zsh_camera_set_flash(s, ZSH_FLASH_AUTO), ZSH_OK);
    CHECK_EQ(m.flash_calls, 1);
    CHECK_EQ(zsh_camera_capture(s, "sdcard:/Photos/IMG0001.jpg", 1280, 1024,
                                85), ZSH_OK);
    CHECK_EQ(m.capture_calls, 1);
    CHECK_EQ(zsh_camera_capture(s, "rsrc:/IMG.jpg", 0, 0, 85), ZSH_EPERM);
    /* preview frame in: full-size and scaled */
    static uint16_t frame[176 * 220];
    for (int i = 0; i < 176 * 220; i++) frame[i] = 0x001f;  /* blue */
    int presents_before = m.present_calls;
    int cb_before = cb_events;
    CHECK_EQ(zsh_camera_frame_in(s, frame, 176, 220), ZSH_OK);
    CHECK_EQ(m.present_calls, presents_before + 1);
    CHECK_EQ(fb[0], 0x001f);
    CHECK_EQ(cb_events, cb_before + 1);          /* callback notified */
    CHECK_EQ(cb_last.type, ZSH_EVENT_CAMERA_FRAME);
    CHECK_EQ(zsh_event_count(s), 0);             /* but not queued */
    uint16_t small[4] = {0xf800, 0xf800, 0xf800, 0xf800};
    CHECK_EQ(zsh_camera_frame_in(s, small, 2, 2), ZSH_OK);
    CHECK_EQ(fb[0], 0xf800);
    CHECK_EQ(fb[176 * 220 - 1], 0xf800);
    CHECK_EQ(zsh_camera_preview_stop(s), ZSH_OK);
    CHECK(!zsh_camera_is_previewing(s));

    /* ---- video record / play ---- */
    CHECK_EQ(zsh_video_record_start(s, "sdcard:/Videos/clip.3gp",
                                    176, 144, 15, 128000, ZSH_VIDEO_H263),
             ZSH_OK);
    CHECK(zsh_video_is_recording(s));
    CHECK(zsh_camera_is_previewing(s));  /* recorder owns preview session */
    CHECK_EQ(zsh_camera_preview_stop(s), ZSH_EBUSY);
    CHECK_EQ(zsh_video_play(s, "sdcard:/Videos/clip.3gp", 1), ZSH_EBUSY);
    CHECK_EQ(zsh_video_record_stop(s), ZSH_OK);
    CHECK_EQ(zsh_poll_event(s, &ev), 1);
    CHECK_EQ(ev.type, ZSH_EVENT_VIDEO_RECORD_ENDED);
    CHECK(strcmp(ev.path, "sdcard:/Videos/clip.3gp") == 0);
    CHECK_EQ(zsh_camera_preview_stop(s), ZSH_OK);

    CHECK_EQ(zsh_video_play(s, "sdcard:/Videos/clip.3gp", 1), ZSH_OK);
    CHECK(zsh_video_is_playing(s));
    CHECK_EQ(zsh_video_seek(s, 5000), ZSH_OK);
    CHECK_EQ(m.video_seek_ms, 5000);
    int pos, dur;
    CHECK_EQ(zsh_video_position(s, &pos, &dur), ZSH_OK);
    CHECK_EQ(pos, 1234); CHECK_EQ(dur, 60000);
    CHECK_EQ(zsh_video_pause(s), ZSH_OK);
    CHECK(!zsh_video_is_playing(s));
    CHECK_EQ(zsh_video_resume(s), ZSH_OK);
    memset(&ev, 0, sizeof(ev));
    ev.type = ZSH_EVENT_VIDEO_ENDED;
    snprintf(ev.path, sizeof(ev.path), "sdcard:/Videos/clip.3gp");
    CHECK_EQ(zsh_post_event(s, &ev), ZSH_OK);
    CHECK(!zsh_video_is_playing(s));
    while (zsh_poll_event(s, &ev)) { }

    /* ---- filesystem ---- */
    int fh;
    CHECK_EQ(zsh_fs_open(s, "efs:/notes.txt",
                         ZSH_FS_WRITE | ZSH_FS_CREATE | ZSH_FS_TRUNC, &fh),
             ZSH_OK);
    size_t n;
    CHECK_EQ(zsh_fs_write(s, fh, (const uint8_t *)"hello z230", 10, &n),
             ZSH_OK);
    CHECK_EQ(n, 10);
    uint8_t buf[64];
    CHECK_EQ(zsh_fs_read(s, fh, buf, sizeof(buf), &n), ZSH_EPERM);
    int64_t p;
    CHECK_EQ(zsh_fs_seek(s, fh, 0, 0, &p), ZSH_OK);
    CHECK_EQ(p, 0);
    CHECK_EQ(zsh_fs_close(s, fh), ZSH_OK);
    CHECK_EQ(zsh_fs_close(s, fh), ZSH_EINVAL);  /* double close */
    CHECK_EQ(zsh_fs_open(s, "efs:/notes.txt", ZSH_FS_READ, &fh), ZSH_OK);
    CHECK_EQ(zsh_fs_read(s, fh, buf, sizeof(buf), &n), ZSH_OK);
    CHECK_EQ(n, 10);
    CHECK(memcmp(buf, "hello z230", 10) == 0);
    CHECK_EQ(zsh_fs_close(s, fh), ZSH_OK);
    CHECK_EQ(zsh_fs_open(s, "factoryfs:/x.bin", ZSH_FS_WRITE, &fh), ZSH_EPERM);
    CHECK_EQ(zsh_fs_open(s, "efs:/missing.txt", ZSH_FS_READ, &fh), ZSH_ENOENT);
    CHECK_EQ(zsh_fs_open(s, "efs:/x", 0, &fh), ZSH_EINVAL);
    ZshStat st;
    CHECK_EQ(zsh_fs_stat(s, "efs:/notes.txt", &st), ZSH_OK);
    CHECK_EQ(st.size, 10);
    CHECK_EQ(zsh_fs_exists(s, "efs:/notes.txt"), 1);
    CHECK_EQ(zsh_fs_exists(s, "efs:/missing.txt"), 0);
    ZshDirEntry entries[4];
    int count;
    CHECK_EQ(zsh_fs_list(s, "sdcard:/Photos/", entries, 4, &count), ZSH_OK);
    CHECK_EQ(count, 2);
    CHECK(strcmp(entries[0].name, "IMG0001.jpg") == 0);
    CHECK(entries[1].is_dir);
    CHECK_EQ(zsh_fs_mkdir(s, "efs:/camera"), ZSH_OK);
    CHECK_EQ(zsh_fs_mkdir(s, "rsrc:/camera"), ZSH_EPERM);
    CHECK_EQ(zsh_fs_rename(s, "efs:/a.txt", "sdcard:/b.txt"), ZSH_OK);
    CHECK_EQ(zsh_fs_remove(s, "efs:/a.txt"), ZSH_OK);
    uint64_t total, freeb;
    CHECK_EQ(zsh_fs_volume_info(s, ZSH_VOLUME_SDCARD, &total, &freeb), ZSH_OK);
    CHECK(total > freeb);

    /* ---- telephony (fake modem) ---- */
    ZshRegState reg;
    int sig;
    CHECK_EQ(zsh_tel_registration(s, &reg, &sig), ZSH_OK);
    CHECK_EQ(reg, ZSH_REG_HOME);
    CHECK_EQ(sig, 75);
    CHECK_EQ(zsh_tel_answer(s), ZSH_ESTATE);
    CHECK_EQ(zsh_tel_dial(s, "+393331234567"), ZSH_OK);
    CHECK_EQ(zsh_tel_call_state(s), ZSH_CALL_DIALING);
    CHECK_EQ(zsh_tel_dial(s, "123"), ZSH_EBUSY);
    memset(&ev, 0, sizeof(ev));
    ev.type = ZSH_EVENT_CALL_STATE;
    ev.code = ZSH_CALL_ACTIVE;
    CHECK_EQ(zsh_post_event(s, &ev), ZSH_OK);
    CHECK_EQ(zsh_tel_call_state(s), ZSH_CALL_ACTIVE);
    CHECK_EQ(zsh_tel_hangup(s), ZSH_OK);
    CHECK_EQ(zsh_tel_call_state(s), ZSH_CALL_IDLE);
    /* incoming call + SMS via host events */
    memset(&ev, 0, sizeof(ev));
    ev.type = ZSH_EVENT_CALL_STATE;
    ev.code = ZSH_CALL_RINGING;
    snprintf(ev.address, sizeof(ev.address), "+390000000000");
    CHECK_EQ(zsh_post_event(s, &ev), ZSH_OK);
    CHECK_EQ(zsh_tel_answer(s), ZSH_OK);
    CHECK_EQ(zsh_tel_call_state(s), ZSH_CALL_ACTIVE);
    CHECK_EQ(zsh_tel_hangup(s), ZSH_OK);
    memset(&ev, 0, sizeof(ev));
    ev.type = ZSH_EVENT_SMS_RECEIVED;
    snprintf(ev.address, sizeof(ev.address), "+391234567890");
    snprintf(ev.text, sizeof(ev.text), "ciao");
    CHECK_EQ(zsh_post_event(s, &ev), ZSH_OK);
    int saw_sms = 0;
    while (zsh_poll_event(s, &ev))
        if (ev.type == ZSH_EVENT_SMS_RECEIVED &&
            strcmp(ev.text, "ciao") == 0)
            saw_sms = 1;
    CHECK(saw_sms);
    CHECK_EQ(zsh_tel_send_sms(s, "+393331234567", "test"), ZSH_OK);
    CHECK(strcmp(m.last_sms_text, "test") == 0);
    CHECK_EQ(zsh_tel_send_sms(s, "not-a-number", "x"), ZSH_EINVAL);
    const uint8_t bin[3] = {1, 2, 3};
    CHECK_EQ(zsh_tel_send_sms_binary(s, "+393331234567", bin, 3, 9200),
             ZSH_OK);
    int pct, chg;
    CHECK_EQ(zsh_tel_battery(s, &pct, &chg), ZSH_OK);
    CHECK_EQ(pct, 87); CHECK_EQ(chg, 1);
    char imei[32];
    CHECK_EQ(zsh_tel_imei(s, imei, sizeof(imei)), ZSH_OK);
    CHECK_EQ(strlen(imei), 15);

    zsh_destroy(s);

    /* ---- no backend: ENOTSUP, but state/bookkeeping still works ---- */
    ZshShim *bare = zsh_create(NULL);
    CHECK(bare != NULL);
    CHECK_EQ(zsh_audio_play_file(bare, "efs:/x.mp3", 1), ZSH_ENOTSUP);
    CHECK_EQ(zsh_camera_preview_start(bare, ZSH_CAMERA_BACK, 15),
             ZSH_ENOTSUP);
    CHECK_EQ(zsh_display_present(bare, ZSH_DISPLAY_MAIN), ZSH_ENOTSUP);
    CHECK_EQ(zsh_audio_set_volume(bare, ZSH_ROUTE_EARPIECE, 10), ZSH_OK);
    CHECK_EQ(zsh_audio_get_volume(bare, ZSH_ROUTE_EARPIECE), 10);
    CHECK_EQ(zsh_tel_send_sms(bare, "+39123", "x"), ZSH_ENOTSUP);
    ZshRegState r2; int s2;
    CHECK_EQ(zsh_tel_registration(bare, &r2, &s2), ZSH_OK);
    zsh_destroy(bare);
    zsh_destroy(NULL);

    printf("shim tests: %d checks, %d failures\n", checks, failures);
    return failures ? 1 : 0;
}
