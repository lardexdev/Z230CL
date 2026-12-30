# Z230CL Android shell

176x220 main display, 96x96 outer display when flip closed, touch keypad
(softkeys, D-pad/OK, call/end, clear, 0-9, *, #, volume, flip) with real
press/release, hardware-key mapping. Filesystem extracted/used from internal
storage: `files/z230/{factoryfs,rsrc,efs,sdcard}`.
Native `libz230cl.so` (CMake, `app/src/main/cpp`) = JNI host backend for
the HLE shim (`../shim/z230_shim.h` + `z230_shim.c`) today; AOT-translated
guest blocks + dispatcher join it once firmware decryption lands. Loaded
guarded: the Java/MIDlet path, and the camera buttons via the bridges
directly, run without it.

## MIDlet launch path (real, wired end to end)

```
files/z230/sdcard/*.jar            user JARs (scanned, JarInstaller)
        |  install-time conversion (host JVM: cl/java DexConverter + D8)
        v
files/z230/efs/java/<suiteId>/classes.dex   read-only 0444 (Android 14+ rule)
files/z230/efs/java/<suiteId>/suite.jar     original JAR verbatim (resources)
files/z230/efs/java/<suiteId>/suite.properties
files/z230/efs/java/<suiteId>/rms/          RecordStore data
        |  MidletDexLoader.createClassLoader(suite)
        v
DexClassLoader(dexPath, codeCache/z230-dex-opt/<id>, parent = app loader)
        |  parent holds javax.microedition.* (cl/java/src, in the app dex)
        v
MidletManager.start(suite, 0, loader)  -> startApp/pauseApp/destroyApp,
keypad -> MIDP codes (KeyMap), flip close = pauseApp, flip open = startApp,
Display frames -> LCD bitmap, RMS/Connector/Media/SMS via AndroidHostBridge
```

- `MidletDexLoader` verifies every dex before load (`DexFile`: magic, header
  tables, SHA-1 + Adler-32), forces it read-only, and serves resources from
  `suite.jar` (the dex holds classes only) via a `DexClassLoader` subclass
  overriding `getResourceAsStream`/`getResource`. It also exposes a
  standalone reflection lifecycle bridge (`load()` → `LoadedMidlet`
  start/pause/resume/destroy/flipChanged) without the manager.
- `AndroidHostBridge` implements the CL `HostBridge`: LCD frame presentation,
  vibrator, backlight flash, JSR 135 tone synthesis (AudioTrack) and sampled
  media (MediaPlayer), HTTP via HttpURLConnection with the Z230 user-agent,
  storage dirs, and SMS to the **fake modem** (logged/queued/shown, never a
  real SMS; no SEND_SMS permission).
- `MainActivity`: suite spinner (installed suites from `efs/java` merged with
  sdcard scan, `[dex ✓]` vs `[da convertire]`), launch/stop, LCD bitmap,
  outer-LCD clock when flip closed, system pause/resume mapping, and the
  HLE shim wiring below.
- **HLE shim bridges** (`AudioBridge`, `CameraBridge`, JNI in
  `app/src/main/cpp/z230cl.cpp`): guest audio (PCM streaming/tone via
  AudioTrack, file/buffer via MediaPlayer, AMR/AAC via MediaCodec decode,
  recording via AudioRecord→WAV or MediaRecorder→AMR/AAC), camera
  (Camera2 preview converted to 176x220 RGB565 into the shim framebuffer
  and LCD, JPEG capture to `files/z230/{efs,sdcard}`), video (record via
  MediaRecorder surface; playback via MediaCodec frames + MediaPlayer
  audio), filesystem volumes and fake-modem telephony behind
  `shim/z230_shim.h`. `CAMERA`/`RECORD_AUDIO` are requested at runtime
  when first used (Camera/Foto buttons drive the guest API through
  `nativeCameraPreview`/`nativeCameraCapture`). No real calls/SMS ever.

## Honest limits

- **Conversion runs on a host JVM, not on the phone.** D8 is JVM bytecode and
  Android has no `java` binary. A JAR placed in `files/z230/sdcard` shows as
  "da convertire" until `DexConverter` (PC) has produced
  `efs/java/<id>/classes.dex`. On-device conversion would need a
  licence-audited dexlib2-based converter (J2ME-Loader route).
- **Not yet run on a phone/emulator.** Verification here is
  `compile-check.sh`: all shell + runtime/API sources compile against the
  real API-34 `android.jar` and dex cleanly with D8 (min-api 26). Gradle
  files (`settings.gradle`, `build.gradle`, `app/build.gradle`, AGP 8.7.3,
  compileSdk/targetSdk 34, minSdk 26, Java 17, sourceSets including
  `../../java/src`) are in place but no SDK/Gradle build was run in this VM.
- Single process for now (no `:midlet` isolation yet); a MIDlet crash/OOM can
  take the shell down. Image decode still uses the host ImageIO path
  reflectively — a BitmapFactory decoder is still owed by this shell.
- Shim bridges are compile/dex-verified only (JNI C++ syntax-checked
  against JDK `jni.h`); no Gradle/NDK build or on-device camera/audio
  run yet. Video playback A/V sync is approximate; camera orientation
  assumes portrait. Samsung firmware is still encrypted, so no guest
  code calls the shim yet — see `../shim/README.md`.

## Verify

```sh
sh compile-check.sh        # javac vs android.jar + D8 dex + dex content check
sh ../java/tests/run.sh    # runtime + JAR->DEX conversion tests (host JVM)
```
