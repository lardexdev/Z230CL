# Z230CL

A native Android compatibility layer for Samsung SGH-Z230 software.

**No Samsung firmware is included in this repository.** Users must supply their
own legally obtained firmware files. No proprietary Samsung/Qualcomm code,
resources, or firmware payloads are distributed here.

## Goal

Run the SGH-Z230 software natively on Android (ARM64):

- Replace the Qualcomm REX / Samsung kernel boundary with a high-level
  compatibility shim (tasks, signals, timers, heap, display, keypad, flip,
  filesystem, audio, fake modem/SIM/SMS/sockets).
- Translate ARMv5TEJ guest code ahead of time to AArch64. No Unicorn Engine,
  no conventional CPU emulator as the core.
- Simulated controls: 176x220 main display, 96x96 outer display, touch
  keypad (softkeys, D-pad/OK, call/end, 0-9/*/#, volume, camera, power, flip).
- Filesystem contents are extracted to and used from a folder on Android
  internal storage: `files/z230/{factoryfs,rsrc,efs,sdcard}`.
- Animations, menu, contacts, messages, games and Java ME (MIDP 2.0 /
  CLDC 1.1, JSR 120/135/184) in parallel.

## Status

Host-tested modules (no working Samsung OS yet — firmware payload decryption
is the current blocker; payloads use an 8-byte ECB scheme, algorithm/key not
yet identified, Bada SEED and simple XOR ruled out):

- `translator/` + `runtime/` — ARMv5TEJ (ARM+Thumb) to C AOT lifter and
  guest dispatcher/memory/HLE hooks. 121/121 differential checks pass;
  generated C compiles for AArch64.
- `java/` — Java ME runtime: JAR/JAD installer, LCDUI, game API, RMS,
  JSR 120/135/184 (software M3G renderer + `.m3g` Loader), JAR-to-DEX
  conversion with D8, Latin-1 bitmap font. 499 checks pass.
- `games/` — input chords/repeat, 176x220 + 96x96 RGB565 framebuffer,
  8-channel PCM mixer, RMS persistence, JAR/JAD scanner. Tests pass.
- `apps/` — Samsung footer/FAT16/RC1/RC2/IMRC parsers, GSM 03.38 SMS PDU,
  MMS, contacts/messages/settings store, SHP menu tree, animation player.
  16/16 tests pass.
- `android/` — Android shell: LCD, outer display, keypad, flip pause/resume,
  DexClassLoader MIDlet launching from internal storage.

Known limits: on-device JAR conversion needs a dexlib2-based converter
(D8 is a JVM tool); no APK/emulator run yet; M3G not tested against
third-party files; DSP/coprocessor/Jazelle instructions trap to HLE.

## Roadmap

1. Decrypt firmware payloads (Wine + community tools on copies; then a
   native decryptor). Firmware itself is never committed here.
2. Reverse the decrypted main binary: load base, entry, REX task table,
   Samsung APIs, MMIO, SWI/BXJ inventory.
3. Complete the REX/Samsung HLE shim against the real APIs.
4. Boot to the Samsung animation/menu rendered by translated code, then
   contacts/messages, games/Java, browser.
5. APK builds and releases via GitHub Actions; test on real Android hardware.

## Layout

```
translator/  ARMv5TEJ -> C AOT lifter
runtime/     guest state, dispatcher, memory, HLE hooks
java/        Java ME (MIDP2/CLDC1.1) runtime + DEX conversion
games/       input, framebuffer, audio mixer, RMS, JAR scanner
apps/        resource/filesystem/SMS/MMS parsers, stores, menu, animations
android/     Android shell app
tests/       translator differential tests
```
