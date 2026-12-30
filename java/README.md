# Z230CL Java ME layer

Java ME for the Samsung SGH-Z230 compatibility layer: **MIDP 2.0 / CLDC 1.1,
JSR 120 (WMA, SMS only), JSR 135 (MMAPI), JSR 184 (M3G)**, max JAR 300 KB,
2 MB Java heap budget, 176×220 display. Profile source:
https://www.gtrxac.fi/wiki/Samsung_SGH-Z230

This is a **real, running implementation**, not a skeleton: the MIDP/LCDUI/
RMS/JSR APIs below are implemented in this directory, a demo MIDlet is
compiled against them, packaged as a JAR, loaded from the virtual microSD,
and executed end-to-end by the lifecycle manager in the tests.

## Verdict: separate MIDlet runtime, not the Samsung JVM, not Jazelle

- MIDlets run in a **host runtime** (`MidletManager` + the `javax.microedition`
  implementation here), reading user-supplied JAR/JAD from internal storage
  `files/z230/sdcard/`, RMS/data under `files/z230/efs/java/<suiteId>/rms/`.
- The translated Samsung firmware is **not** asked to run Java. Its JVM is
  proprietary, inside the still-encrypted `VMSZZ.bin`, and would need the
  whole REX/Samsung native API surface shimmed before it could start a MIDlet.
- **BXJ/Jazelle**: only the architecturally defined *trivial* implementation
  (`BxjTrap`, `native/z230_bxj.h`): CP14 JIDR/JMCR/JOSCR read-as-zero,
  writes ignored, `BXJ Rm` = branch to the guest JVM's own software fallback
  handler, CPSR.J stays clear, every hit logged with guest PC. Real Jazelle
  DBX is impossible on AArch64 (no BXJ) and its register/stack ABI is
  undocumented and licence-gated. No bytecode is executed by the CL core;
  no Unicorn anywhere.

## What truly runs today (verified by tests)

Run: `JAVAC=<jdk>/bin/javac JAVA=<jdk>/bin/java sh tests/run.sh`
(27 checks in `RuntimeTest`, plus `JarInstallerTest` and `ExtraTest`.)

| Area | Implementation | Verified |
|---|---|---|
| JAR/JAD install | `JarInstaller`: manifest+JAD parse, MIDlet-1..n, class presence, CLDC check, SHA-256 suite id, 300 KB limit, recursive scan of `files/z230/sdcard` | scan/install, >300 KB rejected |
| JAR→DEX conversion | `DexConverter` + Google D8 9.6.3 (`tools/fetch-tools.sh`, pinned+checksum-verified from dl.google.com): only `.class` entries → `files/z230/efs/java/<id>/classes.dex` (read-only 0444, Android 14+), original JAR kept as `suite.jar` for resources, `suite.properties`, idempotent reinstall; `--lib` = compiled API jar + `android-34.jar`, desugaring ON, min-api 26 (dex 038). `DexFile` strictly verifies magic/header tables/SHA-1/Adler-32 | `DexConverterTest` 30 checks: DemoMidlet.jar → dex 038, strings/types/methods/class_defs, no `javax.*` class_defs, no StringConcatFactory, resources only in suite.jar, corrupted dex rejected |
| Lifecycle | `MidletManager`: load MIDlet class from JAR, `startApp/pauseApp/destroyApp`, notifyDestroyed/Paused, flip close→pause, flip open→resume | ACTIVE/PAUSED/DESTROYED transitions |
| LCDUI Canvas | `Canvas`, `Display` (title/ticker/softkey bar), `Graphics` software rasterizer: lines, rects, arcs, triangles, RGB, images, regions, copyArea, 7-row bitmap text (ASCII+Latin-1+symbols), clipping/translation, alpha blend | MIDlet paints red rect/blue bg/text; pixels asserted |
| LCDUI screens | `List` (implicit/exclusive/multiple, D-pad, select command), `Form`+`StringItem/TextField/ChoiceGroup/Gauge/ImageItem/Spacer/DateField/CustomItem`, `TextBox` text entry, `Alert`, `Ticker`, commands/softkeys | List highlight, Form, TextBox typing |
| Game API | `GameCanvas` key states + flush, `Sprite` frames/transforms/collision, `TiledLayer` animated tiles, `LayerManager` view window | sprite/tile pixels, collision, key-state bits |
| Key mapping | `KeyMap`: simulated Z230 keypad → MIDP codes (Samsung softkeys −6/−7, clear −8, D-pad −1..−5), multi-tap table; softkeys fire commands; List/TextBox routing in manager | UP key, Exit softkey |
| RMS | `RecordStore` file-backed, atomic rewrite (tmp+rename), add/set/delete/get/enumerate/filter/comparator/listeners, under `efs/java/<id>/rms/` | persist across reopen, enumeration |
| JSR 120 | `MessageConnection` SMS text/binary send via fake modem (`HostBridge`), inbound queue + listener, segmentation count | send + receive + listener |
| JSR 135 | `Manager`, `Player` state machine + events, `VolumeControl`, `ToneControl` sequence playback, sampled data handed to CL audio shim | tone player lifecycle/events, playTone |
| GCF/HTTP | `Connector` http/https (`HttpConnectionImpl`), sms/cbs; socket/datagram explicitly unsupported | URL/property handling; live socket test skipped in this VM (network sandbox intercepts loopback TCP) |
| JSR 184 | Scene graph (`World/Group/Node/Camera/Light/Background/Sprite3D`), `Transform` math, `Mesh/MorphingMesh/SkinnedMesh/VertexBuffer/TriangleStripArray`, `Appearance/Material/PolygonMode/CompositingMode/Fog/Texture2D/Image2D`, keyframe animation (`KeyframeSequence/AnimationTrack/AnimationController`, `Object3D.animate`), `.m3g` `Loader` (identifier, zlib/uncompressed sections, Adler32, all serializable object types, external .m3g/PNG references, user IDs/parameters), software `Graphics3D`: projection, z-buffer, culling, flat/Gouraud vertex color, diffuse+emissive, directional/ambient lighting, nearest texture modulate/replace | red triangle center pixel, black background; byte-built .m3g fixtures (all object types, zlib, checksum failure, external refs, animate) in `M3gLoaderTest` |
| Heap/JAR limits | `HeapBudget` accounting (2 MB, throws `OutOfMemoryError`), JAR size gate | both enforced in tests |
| Images | `Image` ARGB, mutable/immutable, RGB, region/transform; PNG/JPEG decode via ImageIO on host JVM | PNG pixel |

## Partial / honest limits (implemented, not complete)

- **M3G**: `.m3g` `Loader` parses the full file format, but rendering is
  still partial: no skinning/morph deformation (`SkinnedMesh`/`MorphingMesh`
  store/query data only), `Sprite3D` not drawn, no specular, no mipmapping,
  no near-plane clipping (triangles crossing camera dropped), texture
  transform ignored, node alignment stored but not applied. Enough for
  simple M3G scenes, not a full JSR 184 renderer.
- **MMAPI**: sampled-media duration unknown (−1) until the audio shim reports
  it; video capture/playback is delegated to the host shim, not decoded here;
  tone sequence parsing is simplified JTS (no blocks/repeat).
- **LCDUI**: `drawRoundRect/fillRoundRect` render as rects; font is one
  7-row bitmap covering ASCII + full Latin-1 (àèéìòù äöü ß ñ ç …) + common
  symbols (€ £ ¥ © ® ° ± × ÷ arrows ♥ ★ ● ■ ▲▼◀▶ …), generated from DejaVu
  Sans by `tools/gen_bitmap_font.py` (uncovered chars → `?`); no pointer
  events (Z230 has no touchscreen);
  `Alert` timeout auto-dismiss not wired; Form item focus traversal is minimal.
- **Heap budget** is accounting, not a hard ART cap: charges happen where the
  runtime/converter instruments allocations. On the host JVM path it is only
  exercised directly, not per-MIDlet-allocation.
- **Security model**: MIDlet permissions are permissive (`checkPermission`
  allows); signed-suite verification, push registry persistence, and
  per-suite network/SMS consent UI are not implemented. Run MIDlets in a
  dedicated Android process (`:midlet`) so a crash/OOM cannot take the CL down.
- Vendor APIs (Nokia/Samsung/etc. extensions some games use) are absent.

## Blocked / not done (needs other workstreams)

1. **On-device conversion of a brand-new JAR**: conversion itself is done
   (`DexConverter`/D8, above) and the Android shell launches converted
   suites (`MidletDexLoader`: `DexClassLoader` over read-only
   `efs/java/<id>/classes.dex`, resources from `suite.jar`, fed into
   `MidletManager.start(suite, idx, loader)`). What is NOT done: running
   the conversion on the phone. D8 is JVM bytecode and Android has no
   `java` binary, so a JAR dropped on the virtual microSD must first be
   converted on a host JVM (or pre-converted into `efs/java/<id>/`); the
   shell lists such suites as "da convertire". A true on-device converter
   would be a dexlib2-based class-file→dex writer (the J2ME-Loader route),
   vendored only after a licence audit. On-device launch is compile- and
   dex-verified (`cl/android/compile-check.sh`), not yet run on a phone.
2. **Firmware decryption**: nothing here depends on it. Java works from
   user JARs on `files/z230/sdcard` whether or not `VMSZZ.bin` is decrypted.
   If the Samsung JVM is ever reached via BXJ, the trap logs it and branches
   to its software fallback; whether that path can actually boot a MIDlet
   depends on decryption + REX shim completeness.
3. **Android image decode**: `Image.createImage(byte[])` uses ImageIO (host).
   Android shell must supply a BitmapFactory-backed decoder.
4. **Real modem/SMS/audio**: `HostBridge` is the boundary; fake modem, audio
   shim, and LCD presentation live in the CL host, not here.

## Why not just embed an existing J2ME emulator?

Researched options (licensing matters for redistribution):

- **J2ME Loader** (Android, Apache-2.0, converts JAR→DEX at install, runs on
  ART, M3G + Mascot Capsule, high compatibility) — best Android base and the
  model for our DEX-conversion step; embedding the whole app would duplicate
  our LCD/keypad/FS/modem boundaries, so we implement the API layer against
  `HostBridge` and adopt its conversion approach. Check third-party component
  licences individually before vendoring any of its code.
  https://emulation.gametechwiki.com/index.php/J2ME_Loader
- **phoneME** (Sun reference CLDC/MIDP, GPLv2, incomplete source release,
  Linux/ARM era) — copyleft + porting cost to Android ARM64; reference only.
  https://en.wikipedia.org/wiki/PhoneME
- **FreeJ2ME / FreeJ2ME-Plus** (GPLv3, host-JVM desktop/libretro, M3G in Plus)
  — desktop-oriented, copyleft.
  https://docs.libretro.com/library/freej2me/
- **MicroEmulator** (LGPLv2.1/Apache-2.0/MPL component-dependent, MIDP 2.0/
  CLDC 1.1, JSR 75/82/120/135, **no JSR 184**) — closest in spirit; old and
  missing M3G. https://en.m.wikipedia.org/wiki/MicroEmulator#Usage
- **SquirrelJME** (MPL-2.0, own VM, WIP compatibility) — clean-room VM route
  if a true 2 MB heap cap ever matters more than compatibility.

Our implementation is original code written for the Z230 profile and the CL
host boundary; no emulator code is copied in this directory.

## Layout

```
src/dev/lardex/z230cl/java/   profile, installer, manager, keymap, host bridge,
                              SMS/media/HTTP impls, heap budget, BXJ trap,
                              DexConverter (JAR->DEX via D8), DexFile (verify)
src/javax/microedition/       midlet, lcdui (+game), rms, io, media, m3g
src/javax/wireless/messaging/ JSR 120 API
native/z230_bxj.h             lifter contract for BXJ/CP14
tests/                        DemoMidlet + RuntimeTest + ExtraTest + FontTest
                              + DexConverterTest + run.sh
tools/                        gen_bitmap_font.py (DejaVu Sans -> BitmapFont tables),
                              fetch-tools.sh + r8-9.6.3.jar + android-34.jar
                              (pinned, checksum-verified; deletable/re-fetchable)
```

## Next steps (in order)

1. Run the Android shell on a real phone/emulator (DexClassLoader launch,
   LCD/keypad/flip), then `:midlet` process isolation + BitmapFactory image
   decoder. On-device JAR conversion only via a licence-audited dexlib2
   converter (see Blocked #1).
2. Allocation instrumentation in the converter to charge `HeapBudget`.
3. M3G skinning/morph deformation + sprite rendering if a target game
   needs it; vendor API stubs
   driven by actual JARs Antonio wants to run.
4. Push registry + SMS consent, signed-suite handling.
