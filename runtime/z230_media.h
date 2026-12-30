#pragma once
/*
 * Z230CL media HLE traps: audio / camera / video through the shim
 * (shim/z230_shim.h) to Android APIs (AudioTrack/AudioRecord,
 * Camera2, MediaRecorder, MediaPlayer/MediaCodec).
 *
 * Trap encoding: guest code executes ARM `swi Z230_SWI_MEDIA_BASE+id`
 * (Thumb `swi` carries only 8 bits, so Thumb guest code reaches these
 * through the ARM veneer the translator emits for HLE calls, or by
 * calling the zsh_* C API directly once Samsung API boundaries are
 * known). runtime.c routes exit_reason=1 (SWI/HLE stop) with
 * hle_arg = SWI immediate to z230_hle_swi(); the dispatcher in
 * shim/z230_media_traps.c recognises this range and services it.
 *
 * Register convention (AAPCS-like):
 *   r0..r3 = arguments (see per-trap notes), r0 = ZshResult on return,
 *   r1..r3 preserved unless noted. Guest pointers are 32-bit guest
 *   addresses; the dispatcher validates them against GuestState.mem
 *   before dereferencing (out-of-range -> ZSH_EINVAL, never a host
 *   crash). Path arguments point at NUL-terminated canonical guest
 *   paths ("efs:/...", "sdcard:/..."), max ZSH_PATH_MAX bytes.
 */
#include <stdint.h>

#define Z230_SWI_MEDIA_BASE 0x5A2300u /* SWI imm24 range 0x5A2300..0x5A23FF */

typedef enum {
    /* audio */
    Z230_TRAP_AUDIO_PCM_START = 0x00, /* r0=rate r1=channels r2=route */
    Z230_TRAP_AUDIO_PCM_WRITE = 0x01, /* r0=guest ptr s16 r1=frames */
    Z230_TRAP_AUDIO_PLAY_FILE = 0x02, /* r0=path ptr r1=loop_count */
    Z230_TRAP_AUDIO_PAUSE     = 0x03,
    Z230_TRAP_AUDIO_RESUME    = 0x04,
    Z230_TRAP_AUDIO_STOP      = 0x05,
    Z230_TRAP_AUDIO_TONE      = 0x06, /* r0=freq_hz r1=ms r2=volume */
    Z230_TRAP_AUDIO_NOTE      = 0x07, /* r0=midi r1=ms r2=volume */
    Z230_TRAP_AUDIO_SET_VOL   = 0x08, /* r0=route r1=volume0_100 */
    Z230_TRAP_AUDIO_GET_VOL   = 0x09, /* r0=route -> r0=volume */
    Z230_TRAP_AUDIO_SET_MUTE  = 0x0A, /* r0=muted */
    Z230_TRAP_AUDIO_REC_START = 0x0B, /* r0=path r1=codec r2=rate r3=ch */
    Z230_TRAP_AUDIO_REC_STOP  = 0x0C,
    Z230_TRAP_AUDIO_IS_PLAYING = 0x0D, /* -> r0=0/1 */
    /* camera */
    Z230_TRAP_CAMERA_PREVIEW_START = 0x20, /* r0=facing r1=fps */
    Z230_TRAP_CAMERA_PREVIEW_STOP  = 0x21,
    Z230_TRAP_CAMERA_CAPTURE       = 0x22, /* r0=path r1=w|(h<<16) r2=quality */
    Z230_TRAP_CAMERA_SET_FLASH     = 0x23, /* r0=ZshFlashMode */
    Z230_TRAP_CAMERA_SET_ZOOM      = 0x24, /* r0=zoom_x100 (100..800) */
    Z230_TRAP_CAMERA_GET_ZOOM      = 0x25, /* -> r0=zoom_x100 */
    Z230_TRAP_CAMERA_SET_DISPLAY   = 0x26, /* r0=ZshDisplay preview target */
    /* video */
    Z230_TRAP_VIDEO_REC_START = 0x30, /* r0=path r1=w|(h<<16) r2=fps|(codec<<16) r3=bitrate */
    Z230_TRAP_VIDEO_REC_STOP  = 0x31,
    Z230_TRAP_VIDEO_PLAY      = 0x32, /* r0=path r1=loop_count */
    Z230_TRAP_VIDEO_PAUSE     = 0x33,
    Z230_TRAP_VIDEO_RESUME    = 0x34,
    Z230_TRAP_VIDEO_STOP      = 0x35,
    Z230_TRAP_VIDEO_SEEK      = 0x36, /* r0=position_ms */
    Z230_TRAP_VIDEO_POSITION  = 0x37, /* r0=guest ptr u32[2] {pos,dur} */
    Z230_TRAP_VIDEO_IS_PLAYING = 0x38
} Z230MediaTrap;

static inline int z230_is_media_swi(uint32_t imm) {
    return (imm & ~0xFFu) == Z230_SWI_MEDIA_BASE;
}

struct GuestState;
struct ZshShim;
/* Service one media SWI. Returns 1 if imm was a media trap (r0 set to
 * the ZshResult / query value), 0 if not ours (caller falls through to
 * the generic HLE handler). Implemented in shim/z230_media_traps.c. */
int z230_media_hle_swi(struct ZshShim *shim, struct GuestState *guest,
                       uint32_t imm);
