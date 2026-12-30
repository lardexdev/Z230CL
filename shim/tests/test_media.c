/* Media shim tests: YUV420->RGB565 known vectors, frame scaling to
 * main 176x220 / outer 96x96, camera zoom + preview-display state,
 * and the SWI trap dispatcher (runtime/z230_media.h) against a mock
 * backend. No Android, no device. */
#include "../z230_shim.h"
#include "../../runtime/guest.h"
#include "../../runtime/z230_media.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static int checks, failures;
#define CHECK(cond) do { checks++; if (!(cond)) { failures++; \
    printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond); } } while (0)
#define CHECK_EQ(a, b) do { long long _a = (long long)(a), _b = (long long)(b); \
    checks++; if (_a != _b) { failures++; \
    printf("FAIL %s:%d: %s=%lld != %s=%lld\n", __FILE__, __LINE__, \
           #a, _a, #b, _b); } } while (0)

/* ---- mock backend recording media calls ---- */
typedef struct {
    int present_w[2], present_h[2], present_calls;
    uint16_t present_px[2][176 * 220];
    int zoom, zoom_calls, flash, preview_calls, capture_calls;
    int tone_freq, tone_ms, pcm_frames, pcm_last_first, rec_calls;
    char last_path[ZSH_PATH_MAX];
} Mock;

static int mock_present(void *ctx, ZshDisplay d, const uint16_t *px,
                        int w, int h, int stride, ZshRect dirty) {
    Mock *m = ctx; (void)dirty;
    m->present_calls++;
    m->present_w[d] = w; m->present_h[d] = h;
    for (int y = 0; y < h; y++)
        memcpy(&m->present_px[d][y * w], px + (size_t)y * stride,
               (size_t)w * sizeof(uint16_t));
    return ZSH_OK;
}
static int mock_zoom(void *ctx, int z) { Mock *m = ctx; m->zoom = z; m->zoom_calls++; return ZSH_OK; }
static int mock_flash(void *ctx, ZshFlashMode f) { ((Mock *)ctx)->flash = f; return ZSH_OK; }
static int mock_preview(void *ctx, ZshCameraFacing f, int fps) {
    (void)f; (void)fps; ((Mock *)ctx)->preview_calls++; return ZSH_OK;
}
static int mock_stop(void *ctx) { (void)ctx; return ZSH_OK; }
static int mock_capture(void *ctx, const char *path, int w, int h, int q) {
    Mock *m = ctx; (void)w; (void)h; (void)q;
    m->capture_calls++;
    snprintf(m->last_path, sizeof m->last_path, "%s", path);
    return ZSH_OK;
}
static int mock_tone(void *ctx, int freq, int ms, int vol) {
    Mock *m = ctx; (void)vol; m->tone_freq = freq; m->tone_ms = ms; return ZSH_OK;
}
static int mock_pcm_start(void *ctx, int rate, int ch, ZshAudioRoute r) {
    (void)ctx; (void)rate; (void)ch; (void)r; return ZSH_OK;
}
static int mock_pcm_write(void *ctx, const int16_t *s, size_t frames) {
    Mock *m = ctx; m->pcm_frames += (int)frames; m->pcm_last_first = s[0];
    return ZSH_OK;
}
static int mock_rec_start(void *ctx, const char *path, ZshAudioCodec c,
                          int rate, int ch) {
    Mock *m = ctx; (void)c; (void)rate; (void)ch; m->rec_calls++;
    snprintf(m->last_path, sizeof m->last_path, "%s", path);
    return ZSH_OK;
}
static int mock_video_pos(void *ctx, int *pos, int *dur) {
    (void)ctx; *pos = 1234; *dur = 5678; return ZSH_OK;
}

static ZshShim *make_shim(Mock *m) {
    ZshBackend be;
    memset(&be, 0, sizeof be);
    be.ctx = m;
    be.display_present = mock_present;
    be.camera_set_zoom = mock_zoom;
    be.camera_set_flash = mock_flash;
    be.camera_preview_start = mock_preview;
    be.camera_preview_stop = mock_stop;
    be.camera_capture = mock_capture;
    be.audio_tone = mock_tone;
    be.audio_play_pcm_start = mock_pcm_start;
    be.audio_play_pcm_write = mock_pcm_write;
    be.audio_record_start = mock_rec_start;
    be.audio_record_stop = mock_stop;
    be.video_position = mock_video_pos;
    return zsh_create(&be);
}

/* BT.601 limited-range vectors through the C converter (same math as
 * Yuv565.java). Expected RGB565 computed independently:
 *   black Y=16,U=V=128   -> (16,16,16)      -> 0x1082
 *   white Y=235,U=V=128  -> (235,235,235)   -> 0xEF5D
 *   red   Y=81,U=90,V=240 -> r=238,g=15,b=13 -> 0xE861
 *   blue  Y=41,U=240,V=110 -> r=15,g=16,b=239 -> 0x089D
 *   green Y=145,U=54,V=34 -> r=13,g=239,b=13 -> 0x0F61
 */
static void test_yuv_vectors(void) {
    static const struct { uint8_t y, u, v; uint16_t want; } vec[] = {
        {16, 128, 128, 0x1082}, {235, 128, 128, 0xEF5D},
        {81, 90, 240, 0xE861}, {41, 240, 110, 0x089D},
        {145, 54, 34, 0x0F61},
    };
    for (size_t i = 0; i < sizeof vec / sizeof vec[0]; i++) {
        uint8_t y[4], u[1], v[1];
        uint16_t dst[4];
        memset(y, vec[i].y, sizeof y);
        u[0] = vec[i].u; v[0] = vec[i].v;
        zsh_yuv420_to_rgb565(y, u, v, 2, 2, 2, 1, dst, 2, 2, 2);
        for (int k = 0; k < 4; k++) CHECK_EQ(dst[k], vec[i].want);
    }
    /* Strided source + scaled destination: 4x4 quadrants -> 2x2 picks
     * top-left pixel of each quadrant (nearest neighbour). */
    uint8_t y[16], u[4], v[4];
    uint16_t dst[4];
    memset(y, 16, sizeof y); memset(u, 128, sizeof u); memset(v, 128, sizeof v);
    y[0] = 235; y[2] = 235; y[8] = 235; y[10] = 16;
    zsh_yuv420_to_rgb565(y, u, v, 4, 4, 4, 2, dst, 2, 2, 2);
    CHECK_EQ(dst[0], 0xEF5D); CHECK_EQ(dst[1], 0xEF5D);
    CHECK_EQ(dst[2], 0xEF5D); CHECK_EQ(dst[3], 0x1082);
    /* NULL / degenerate input is a no-op, not a crash. */
    zsh_yuv420_to_rgb565(NULL, u, v, 4, 4, 4, 2, dst, 2, 2, 2);
    zsh_yuv420_to_rgb565(y, u, v, 0, 4, 4, 2, dst, 2, 2, 2);
    CHECK(1);
}

static void test_frame_scaling(void) {
    Mock m; memset(&m, 0, sizeof m);
    ZshShim *s = make_shim(&m);
    CHECK(s != NULL);
    /* 352x440 (2x main) checker of 2px blocks -> exact downscale. */
    static uint16_t big[352 * 440];
    for (int y = 0; y < 440; y++)
        for (int x = 0; x < 352; x++)
            big[y * 352 + x] = ((x / 2 + y / 2) & 1) ? 0xFFFF : 0x0000;
    CHECK_EQ(zsh_camera_frame_in(s, big, 352, 440), ZSH_OK);
    CHECK_EQ(m.present_w[0], 176); CHECK_EQ(m.present_h[0], 220);
    CHECK_EQ(m.present_px[0][0], 0x0000);
    CHECK_EQ(m.present_px[0][1], 0xFFFF);
    CHECK_EQ(m.present_px[0][176], 0xFFFF);
    CHECK_EQ(m.present_px[0][176 * 220 - 1], ((175 + 219) & 1) ? 0xFFFF : 0);
    /* Outer display: same frame scaled to 96x96. */
    CHECK_EQ(zsh_camera_frame_in_display(s, ZSH_DISPLAY_OUTER, big, 352, 440),
             ZSH_OK);
    CHECK_EQ(m.present_w[1], 96); CHECK_EQ(m.present_h[1], 96);
    CHECK_EQ(m.present_px[1][0], 0x0000);
    /* Preview target switch: frame_in now lands on outer. */
    CHECK_EQ(zsh_camera_get_preview_display(s), ZSH_DISPLAY_MAIN);
    CHECK_EQ(zsh_camera_set_preview_display(s, ZSH_DISPLAY_OUTER), ZSH_OK);
    int before = m.present_calls;
    static uint16_t small[96 * 96];
    for (int i = 0; i < 96 * 96; i++) small[i] = 0xF800;
    CHECK_EQ(zsh_camera_frame_in(s, small, 96, 96), ZSH_OK);
    CHECK_EQ(m.present_calls, before + 1);
    CHECK_EQ(m.present_px[1][95 * 96 + 95], 0xF800);
    CHECK_EQ(zsh_camera_set_preview_display(s, (ZshDisplay)7), ZSH_EINVAL);
    CHECK_EQ(zsh_camera_frame_in(s, NULL, 96, 96), ZSH_EINVAL);
    CHECK_EQ(zsh_camera_frame_in(s, small, 0, 96), ZSH_EINVAL);
    zsh_destroy(s);
}

static void test_zoom_state(void) {
    Mock m; memset(&m, 0, sizeof m);
    ZshShim *s = make_shim(&m);
    CHECK_EQ(zsh_camera_get_zoom(s), 100);
    CHECK_EQ(zsh_camera_set_zoom(s, 250), ZSH_OK);
    CHECK_EQ(zsh_camera_get_zoom(s), 250);
    CHECK_EQ(m.zoom, 250); CHECK_EQ(m.zoom_calls, 1);
    CHECK_EQ(zsh_camera_set_zoom(s, 99), ZSH_EINVAL);
    CHECK_EQ(zsh_camera_set_zoom(s, 801), ZSH_EINVAL);
    CHECK_EQ(zsh_camera_get_zoom(s), 250); /* unchanged on error */
    CHECK_EQ(zsh_camera_set_zoom(s, 800), ZSH_OK);
    CHECK_EQ(zsh_camera_set_zoom(NULL, 200), ZSH_EINVAL);
    zsh_destroy(s);
    /* No backend: zoom is shim state only, still validated. */
    ZshShim *bare = zsh_create(NULL);
    CHECK_EQ(zsh_camera_set_zoom(bare, 300), ZSH_OK);
    CHECK_EQ(zsh_camera_get_zoom(bare), 300);
    zsh_destroy(bare);
}

static void test_traps(void) {
    Mock m; memset(&m, 0, sizeof m);
    ZshShim *s = make_shim(&m);
    static uint8_t mem[65536];
    memset(mem, 0, sizeof mem);
    GuestState g;
    memset(&g, 0, sizeof g);
    g.mem = mem; g.mem_size = sizeof mem; g.mem_base = 0x10000000u;
    /* Not a media SWI: not ours. */
    CHECK_EQ(z230_media_hle_swi(s, &g, 0x1234), 0);
    CHECK(z230_is_media_swi(Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_TONE));
    CHECK(!z230_is_media_swi(Z230_SWI_MEDIA_BASE + 0x100));
    /* Tone trap. */
    g.r[0] = 440; g.r[1] = 120; g.r[2] = 80;
    CHECK_EQ(z230_media_hle_swi(s, &g,
             Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_TONE), 1);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    CHECK_EQ(m.tone_freq, 440); CHECK_EQ(m.tone_ms, 120);
    /* Zoom set/get traps. */
    g.r[0] = 400;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_SET_ZOOM);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK); CHECK_EQ(m.zoom, 400);
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_GET_ZOOM);
    CHECK_EQ(g.r[0], 400);
    g.r[0] = 50; /* below 1.00x */
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_SET_ZOOM);
    CHECK_EQ((int32_t)g.r[0], ZSH_EINVAL);
    /* Capture trap with guest path pointer. */
    const char *path = "sdcard:/camera/IMG0001.jpg";
    memcpy(mem + 0x1000, path, strlen(path) + 1);
    g.r[0] = 0x10000000u + 0x1000;
    g.r[1] = 1280 | (960 << 16); g.r[2] = 85;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_CAPTURE);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    CHECK_EQ(m.capture_calls, 1);
    CHECK(strcmp(m.last_path, path) == 0);
    /* Bad guest pointers are rejected, never dereferenced. */
    g.r[0] = 0x20000000u; /* outside window */
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_CAPTURE);
    CHECK_EQ((int32_t)g.r[0], ZSH_EINVAL);
    g.r[0] = 0x10000000u + 0xFFF0; /* unterminated at window end */
    memset(mem + 0xFFF0, 'A', 16);
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_CAPTURE);
    CHECK_EQ((int32_t)g.r[0], ZSH_EINVAL);
    /* Read-only volume capture is refused by shim validation. */
    const char *ro = "factoryfs:/x.jpg";
    memcpy(mem + 0x1100, ro, strlen(ro) + 1);
    g.r[0] = 0x10000000u + 0x1100;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_CAMERA_CAPTURE);
    CHECK_EQ((int32_t)g.r[0], ZSH_EPERM);
    /* PCM stream traps: start mono, write frames from guest memory. */
    g.r[0] = 8000; g.r[1] = 1; g.r[2] = ZSH_ROUTE_SPEAKER;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_PCM_START);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    int16_t samples[300];
    for (int i = 0; i < 300; i++) samples[i] = (int16_t)(i - 150);
    memcpy(mem + 0x2000, samples, sizeof samples);
    g.r[0] = 0x10000000u + 0x2000; g.r[1] = 300;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_PCM_WRITE);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    CHECK_EQ(m.pcm_frames, 300);
    CHECK_EQ(m.pcm_last_first, 106); /* 2nd chunk starts at sample 256 */
    /* Oversized write crossing the window end is rejected whole. */
    g.r[0] = 0x10000000u + 0xF000; g.r[1] = 8192;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_PCM_WRITE);
    CHECK_EQ((int32_t)g.r[0], ZSH_EINVAL);
    CHECK_EQ(m.pcm_frames, 300);
    /* Mic record trap -> guest file. */
    const char *rec = "efs:/voice/memo.amr";
    memcpy(mem + 0x1200, rec, strlen(rec) + 1);
    g.r[0] = 0x10000000u + 0x1200; g.r[1] = ZSH_AUDIO_AMR_NB;
    g.r[2] = 8000; g.r[3] = 1;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_REC_START);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    CHECK_EQ(m.rec_calls, 1);
    CHECK(strcmp(m.last_path, rec) == 0);
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_AUDIO_REC_STOP);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    /* Video position trap writes {pos,dur} into guest memory. */
    g.r[0] = 0x10000000u + 0x3000;
    z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + Z230_TRAP_VIDEO_POSITION);
    CHECK_EQ((int32_t)g.r[0], ZSH_OK);
    uint32_t posdur[2];
    memcpy(posdur, mem + 0x3000, 8);
    CHECK_EQ(posdur[0], 1234); CHECK_EQ(posdur[1], 5678);
    /* Unknown media id -> ENOTSUP, still ours. */
    CHECK_EQ(z230_media_hle_swi(s, &g, Z230_SWI_MEDIA_BASE + 0x7F), 1);
    CHECK_EQ((int32_t)g.r[0], ZSH_ENOTSUP);
    zsh_destroy(s);
}

int main(void) {
    test_yuv_vectors();
    test_frame_scaling();
    test_zoom_state();
    test_traps();
    printf("media tests: %d checks, %d failures\n", checks, failures);
    return failures ? 1 : 0;
}
