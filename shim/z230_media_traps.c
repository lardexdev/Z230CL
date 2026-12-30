/* Media HLE trap dispatcher: guest SWI (runtime/z230_media.h) -> shim
 * zsh_* calls -> Android bridges. Guest pointers are validated against
 * the guest memory window; nothing here dereferences a raw guest
 * address. Path strings are copied out (bounded) before use. */
#include "z230_shim.h"
#include "../runtime/guest.h"
#include "../runtime/z230_media.h"

#include <string.h>

/* Resolve [addr, addr+len) inside guest memory, or NULL. */
static const uint8_t *guest_ptr(GuestState *g, uint32_t addr, size_t len) {
    if (!g || !g->mem) return NULL;
    if (addr < g->mem_base) return NULL;
    uint64_t off = (uint64_t)(addr - g->mem_base);
    if (off + len > g->mem_size || off + len < off) return NULL;
    return g->mem + off;
}

/* Copy a NUL-terminated guest path into buf. 0 ok, -1 invalid. */
static int guest_path(GuestState *g, uint32_t addr, char *buf, size_t cap) {
    const uint8_t *p = guest_ptr(g, addr, 1);
    if (!p) return -1;
    size_t avail = g->mem_size - (size_t)(p - g->mem);
    size_t n = 0;
    while (n < avail && n + 1 < cap && p[n]) {
        buf[n] = (char)p[n];
        n++;
    }
    if (n >= avail || p[n] != 0) return -1; /* unterminated / too long */
    buf[n] = 0;
    return 0;
}

int z230_media_hle_swi(ZshShim *shim, GuestState *g, uint32_t imm) {
    if (!z230_is_media_swi(imm)) return 0;
    if (!shim || !g) return 1; /* ours, but nowhere to service it */
    uint32_t id = imm - Z230_SWI_MEDIA_BASE;
    uint32_t r0 = g->r[0], r1 = g->r[1], r2 = g->r[2], r3 = g->r[3];
    char path[ZSH_PATH_MAX];
    int rc;
    switch (id) {
    case Z230_TRAP_AUDIO_PCM_START:
        rc = zsh_audio_play_pcm_start(shim, (int)r0, (int)r1,
                                      (ZshAudioRoute)r2);
        break;
    case Z230_TRAP_AUDIO_PCM_WRITE: {
        /* frames of interleaved s16; channel count is shim state, the
         * backend write takes frames, so validate a generous bound:
         * at most 2 channels worth of samples must be in-window. */
        int ch = zsh_audio_pcm_channels(shim);
        if (ch <= 0) { rc = ZSH_ESTATE; break; }
        if (r1 > 1u << 20) { rc = ZSH_EINVAL; break; }
        const uint8_t *p = guest_ptr(g, r0, (size_t)r1 * ch * 2);
        if (!p) { rc = ZSH_EINVAL; break; }
        /* Guest memory may be unaligned for int16_t on the host; copy
         * in chunks through a small aligned buffer. */
        rc = ZSH_OK;
        uint32_t done = 0;
        while (done < r1) {
            int16_t buf[512];
            uint32_t chunk = r1 - done;
            if (chunk > 256) chunk = 256; /* frames, <=2ch => <=512 s16 */
            memcpy(buf, p + (size_t)done * ch * 2, (size_t)chunk * ch * 2);
            rc = zsh_audio_play_pcm_write(shim, buf, chunk);
            if (rc != ZSH_OK) break;
            done += chunk;
        }
        break;
    }
    case Z230_TRAP_AUDIO_PLAY_FILE:
        rc = guest_path(g, r0, path, sizeof path)
                 ? ZSH_EINVAL
                 : zsh_audio_play_file(shim, path, (int)r1);
        break;
    case Z230_TRAP_AUDIO_PAUSE:  rc = zsh_audio_pause(shim); break;
    case Z230_TRAP_AUDIO_RESUME: rc = zsh_audio_resume(shim); break;
    case Z230_TRAP_AUDIO_STOP:   rc = zsh_audio_stop(shim); break;
    case Z230_TRAP_AUDIO_TONE:
        rc = zsh_audio_tone(shim, (int)r0, (int)r1, (int)r2); break;
    case Z230_TRAP_AUDIO_NOTE:
        rc = zsh_audio_note(shim, (int)r0, (int)r1, (int)r2); break;
    case Z230_TRAP_AUDIO_SET_VOL:
        rc = zsh_audio_set_volume(shim, (ZshAudioRoute)r0, (int)r1); break;
    case Z230_TRAP_AUDIO_GET_VOL:
        rc = zsh_audio_get_volume(shim, (ZshAudioRoute)r0); break;
    case Z230_TRAP_AUDIO_SET_MUTE:
        rc = zsh_audio_set_mute(shim, (int)r0); break;
    case Z230_TRAP_AUDIO_REC_START:
        rc = guest_path(g, r0, path, sizeof path)
                 ? ZSH_EINVAL
                 : zsh_audio_record_start(shim, path, (ZshAudioCodec)r1,
                                          (int)r2, (int)r3);
        break;
    case Z230_TRAP_AUDIO_REC_STOP: rc = zsh_audio_record_stop(shim); break;
    case Z230_TRAP_AUDIO_IS_PLAYING: rc = zsh_audio_is_playing(shim); break;
    case Z230_TRAP_CAMERA_PREVIEW_START:
        rc = zsh_camera_preview_start(shim, (ZshCameraFacing)r0, (int)r1);
        break;
    case Z230_TRAP_CAMERA_PREVIEW_STOP:
        rc = zsh_camera_preview_stop(shim); break;
    case Z230_TRAP_CAMERA_CAPTURE:
        rc = guest_path(g, r0, path, sizeof path)
                 ? ZSH_EINVAL
                 : zsh_camera_capture(shim, path, (int)(r1 & 0xFFFF),
                                      (int)(r1 >> 16), (int)r2);
        break;
    case Z230_TRAP_CAMERA_SET_FLASH:
        rc = zsh_camera_set_flash(shim, (ZshFlashMode)r0); break;
    case Z230_TRAP_CAMERA_SET_ZOOM:
        rc = zsh_camera_set_zoom(shim, (int)r0); break;
    case Z230_TRAP_CAMERA_GET_ZOOM:
        rc = zsh_camera_get_zoom(shim); break;
    case Z230_TRAP_CAMERA_SET_DISPLAY:
        rc = zsh_camera_set_preview_display(shim, (ZshDisplay)r0); break;
    case Z230_TRAP_VIDEO_REC_START:
        rc = guest_path(g, r0, path, sizeof path)
                 ? ZSH_EINVAL
                 : zsh_video_record_start(shim, path, (int)(r1 & 0xFFFF),
                                          (int)(r1 >> 16), (int)(r2 & 0xFFFF),
                                          (int)r3,
                                          (ZshVideoCodec)(r2 >> 16));
        break;
    case Z230_TRAP_VIDEO_REC_STOP: rc = zsh_video_record_stop(shim); break;
    case Z230_TRAP_VIDEO_PLAY:
        rc = guest_path(g, r0, path, sizeof path)
                 ? ZSH_EINVAL
                 : zsh_video_play(shim, path, (int)r1);
        break;
    case Z230_TRAP_VIDEO_PAUSE:  rc = zsh_video_pause(shim); break;
    case Z230_TRAP_VIDEO_RESUME: rc = zsh_video_resume(shim); break;
    case Z230_TRAP_VIDEO_STOP:   rc = zsh_video_stop(shim); break;
    case Z230_TRAP_VIDEO_SEEK:   rc = zsh_video_seek(shim, (int)r0); break;
    case Z230_TRAP_VIDEO_POSITION: {
        int pos = 0, dur = 0;
        rc = zsh_video_position(shim, &pos, &dur);
        if (rc == ZSH_OK) {
            const uint8_t *p = guest_ptr(g, r0, 8);
            if (!p) rc = ZSH_EINVAL;
            else {
                uint32_t v[2] = {(uint32_t)pos, (uint32_t)dur};
                memcpy((uint8_t *)p, v, 8); /* guest mem is writable */
            }
        }
        break;
    }
    case Z230_TRAP_VIDEO_IS_PLAYING: rc = zsh_video_is_playing(shim); break;
    default:
        rc = ZSH_ENOTSUP;
        break;
    }
    g->r[0] = (uint32_t)rc;
    return 1;
}
