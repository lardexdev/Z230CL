# HLE shim

The guest-facing C API that replaces the Qualcomm REX / Samsung kernel
boundary for translated SGH-Z230 code, plus its Android host backend.

```
guest code (AOT-translated, later)
    |  zsh_* calls                      ^  ZshEvent queue + callback
    v                                   |
shim/z230_shim.c   validation, state machines, framebuffers,
                   event queue, backend dispatch
    |  ZshBackend vtable                ^  zsh_post_event /
    v                                   |  zsh_camera_frame_in / inject
android/app/src/main/cpp/z230cl.cpp   JNI backend (libz230cl)
    |                                   ^
    v                                   |
AudioBridge / CameraBridge / MainActivity / POSIX files
  AudioTrack, AudioRecord, MediaCodec, MediaPlayer,
  Camera2 preview/capture, MediaRecorder, LCD, fake modem,
  files/z230/{factoryfs,rsrc,efs,sdcard}
```

## API surface (`z230_shim.h`)

- **Display**: 176x220 main + 96x96 outer RGB565 framebuffers owned by
  the shim (clear/pixel/rect/blit/dirty/present), backlight, vibrate.
- **Keypad/flip**: host injects keys (order matches `KeyMap.Key`
  ordinals) and flip; guest polls events or registers a callback, and
  can query held keys / flip state. Duplicate presses are suppressed.
- **Audio**: streaming PCM out, file/buffer playback (MP3/AMR/MIDI/
  WAV/AAC/MMF), pause/resume/stop, tone by frequency or MIDI note,
  per-route volume + mute, recording to a guest file (PCM16→WAV via
  AudioRecord, AMR-NB/AAC via MediaRecorder; `RECORD_AUDIO`).
- **Camera**: preview (Camera2 YUV_420_888 → rotated/centre-cropped
  176x220 RGB565 into the main framebuffer, presented to the LCD),
  JPEG capture to `efs:/` or `sdcard:/`, flash modes (`CAMERA`).
- **Video**: record via MediaRecorder surface (H.263/MPEG-4/H.264,
  3GP/MP4, AMR-NB/AAC audio), playback via MediaCodec decode to
  RGB565 frames + MediaPlayer audio, pause/resume/seek/position.
- **Filesystem**: canonical guest paths `<volume>:/...` over
  `files/z230/{factoryfs,rsrc,efs,sdcard}` (first two read-only),
  open/read/write/seek/stat/list/mkdir/remove/rename/volume info.
  `..`, backslashes and host paths are rejected in the shim core and
  again in the Java bridges.
- **Telephony**: fake modem only — registration/signal, dial (auto-
  answers), answer/hangup, SMS + binary SMS (shown/logged, never sent;
  no `SEND_SMS`/`CALL_PHONE` permission), battery, fake IMEI.
- **Events**: one queue + optional callback for keys, flip, audio/
  record/camera/video completion and errors, incoming SMS/calls,
  registration, battery, storage. Camera frames notify the callback
  only (too frequent to queue).

## Honest status

- The shim core is host-tested with a mock backend
  (`make -C shim check`, 349 checks). The Java bridges compile against
  the real API-34 `android.jar` and dex cleanly
  (`android/compile-check.sh`); the JNI C++ syntax-checks against the
  JDK `jni.h`. **None of this has run on a phone/emulator yet**, and no
  Gradle/NDK build has been run in this environment (CMake + Gradle
  wiring is in place).
- **No Samsung guest code runs against the shim yet.** Firmware payload
  decryption is still the blocker (8-byte ECB scheme, algorithm/key
  unidentified). The `zsh_*` names/signatures are the CL's own design,
  not recovered Samsung APIs; once decryption lands, the real Samsung
  API layer will be adapted behind this boundary.
- The shell drives the guest API today through the Camera/Foto buttons
  (`nativeCameraPreview`/`nativeCameraCapture`, or the bridges
  directly if `libz230cl.so` is absent), which exercises preview →
  framebuffer → LCD and capture → `sdcard:/Photos/*.jpg` end to end
  on device once built.
- Known approximations: video playback A/V sync is start-together +
  shared pause/seek with no drift correction; camera orientation
  assumes a portrait-held phone (sensor orientation rotation);
  capture size is the supported JPEG size closest to the request.
