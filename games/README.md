# Z230CL games layer

## What shipped (researched 2026-12-30)
- Manual: "Enjoy Java-based embedded games and download new games"; menu
  File manager > Games & More = "embedded Java games and downloaded Java
  applications", Play/Options/Lock/Delete/Rename/Details/Network settings.
  No game titles named in manual; spec sheets only say "Games: JAVA downloadable".
  => Embedded titles are region/carrier/firmware dependent and UNVERIFIED.
  Do not invent a list. Ground truth = decrypted FactoryFs: scan
  files/z230/factoryfs for *.jar/*.jad + MIDlet-Name in MANIFEST.MF/JAD,
  plus .rc1 strings. Until decryption, titles unknown.
- Java: MIDP 2.0 / CLDC 1.1, max JAR 300 KB, heap 2 MB,
  JSR 120 WMA (SMS), JSR 135 MMAPI, JSR 184 M3G.
  Sources: manualmachine.com/samsung/sghz230/513666-user-manual,
  gtrxac.fi/wiki/Samsung_SGH-Z230, mobilespecs.net SGH-Z230.

## Two game kinds, one host surface
1. Native Samsung games (if any in VMSZZ.bin): ARMv5TEJ code AOT-translated
   like rest of firmware; calls Samsung/REX display/keypad/audio APIs ->
   HLE shim. No separate game engine; they inherit framebuffer/input/audio
   below. Discovery: strings/xrefs after decryption; may be none, all Java.
2. Java MIDlet games (embedded + downloaded JAR/JAD in Games & More):
   NOT translated ARM. Guest Java VM in firmware is bypassed; MIDlets run
   on host MIDP2/CLDC1.1 runtime (own JVM/interpreter or embedded
   open MIDP impl) bridged to same framebuffer/input/audio/RMS storage.
   Jazelle/BXJ in translated code traps to this runtime if ever reached.
   Limits enforced as guest: 300 KB JAR, 2 MB heap, 176x220 canvas.
   RMS + installed MIDlets persist in files/z230/efs/java/{rms,midlets};
   user JARs dropped in files/z230/sdcard/Games appear in Games & More.
   M3G (JSR184) -> software renderer into framebuffer first, GLES later.
   MMAPI (JSR135) -> audio interface below. WMA -> fake modem SMS shim.

## Framebuffer
- Main 176x220 TFT 262K: guest RGB565 (verify RGB666 packing post-decrypt),
  stride 352 B, 77,440 B/frame. Double-buffered; guest flush rect ->
  host present, integer nearest-neighbor scale, letterbox, no smoothing.
- MIDP Canvas/GameCanvas: full-screen 176x220, offscreen Image same format;
  flushGraphics(rect) maps 1:1. No status bar unless MIDlet not fullscreen
  (then Samsung softkey bar height TBD from firmware, default 0/full).
- Outer 96x96 only when flip closed; games pause (MIDP pauseApp / native
  suspend event), resume on open. Frame pacing: guest timer/vsync shim,
  cap present 60 Hz, game logic on guest clock not host wall drift.

## Input / keypad mapping
Simulated keypad (touch) + Android keys + BT keyboard -> one event queue,
press/release/hold with timestamps; repeat generated guest-side/MIDP-side.
Native: Samsung key codes (TBD post-decrypt) via shim key event.
MIDP: keyPressed/keyReleased/keyRepeated + GameCanvas getKeyStates bits.
  D-pad Up/Down/Left/Right -> UP/DOWN/LEFT/RIGHT actions, also 2/8/4/6
  reported as keys (games use either; deliver both, no double action:
  action from D-pad, keycode from numeric).
  OK/Confirm -> FIRE action + keycode -5 (Samsung MIDP convention, verify).
  Left/Right softkey -> -6 / -7 (verify Samsung), Clear/Delete -> -8.
  0-9,*,# -> '0'-'9','*','#'. Call/End, volume, camera, power, flip:
  host/system events, not MIDP keys; End long-press = exit MIDlet prompt,
  flip close = pause. Volume -> audio gain, not guest key.
Multi-touch keypad must support chords (D-pad + 5/fire simultaneously);
track per-key state bitmap, no single-key assumption.

## Audio
- Formats: MID, MMF/SMAF, AMR, MP3, AAC/AAC+, RA; synth Yamaha MA-5?
  64-voice (unverified "?"). Native games: Samsung audio API -> shim.
  MIDP: MMAPI Player (MIDI/WAV/AMR/MP3), ToneControl, Manager.playTone.
- Host: decode MIDI/MMF via synth (GM soundfont approx, MA-5 timbre not
  exact), PCM formats via Android codecs; mix music+SFX, per-profile
  volume, silent profile mutes game audio. Low-latency SFX path separate
  from music stream. Vibration (MIDP Display.vibrate / native) -> Android
  vibrator, duration capped. Backlight flash -> no-op/log.
- Call/SMS interruption: pause game + audio, resume after; fake modem
  events take priority like real phone.

## Files (implemented, not skeleton)
- games.h / games.c: full host implementation, C99 + POSIX + zlib.
  Input: 256-event ring queue, chords (per-key state), duplicate-press
  suppression, key-repeat generation (500ms delay / 100ms rate),
  GameCanvas getKeyStates bits incl GAME_A-D, MIDP keycodes.
  Framebuffer: 176x220 + 96x96 RGB565 double buffer, pixel/fill/
  blit565 (clip+transparency key)/blit888, dirty-rect union, flush
  back->front, integer nearest-neighbor present to ARGB8888 letterbox.
  Audio: 8-channel PCM mixer (mono/stereo, linear resample, loop,
  volume, pan, master/silent, hard clipping), sine/square tone
  generator with fade-out, RIFF/WAV PCM 8/16-bit parse+convert.
  Storage: creates files/z230/{efs/java/{rms,midlets},sdcard/Games};
  RMS record stores on disk (atomic tmp+rename, stable never-reused
  record IDs, add/get/set/delete/enumerate/list/delete-store,
  path-traversal rejected).
  Scanner: Games folder .jar/.jad pairing, MANIFEST.MF from ZIP
  central directory (stored + deflated via zlib), JAD properties,
  MIDlet-1 class, profile/configuration, 300KB oversize flag.
- tests.c + Makefile: `make check` compiles and runs host tests
  (input chords/repeat, fb flush/scale/present, mixer loop/pan/clip/
  resample/tone/WAV, RMS persistence across reopen, JAR/JAD scan).
  Verified: ALL TESTS PASS on host gcc. Android/NDK build not yet run.
- TODO post-decryption: embedded JAR inventory, Samsung key codes,
  softkey bar height, RGB packing, native-game existence, MA-5 confirm,
  MIDI/MMF synth + AMR/MP3/AAC decode (Android codecs, not in games.c).
