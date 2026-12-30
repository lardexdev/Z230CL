#!/bin/sh
# Compile-check the Android shell + MIDlet runtime/API layer against the real
# Android 14 platform android.jar, then dex the result with D8 (min-api 26)
# and verify the dex. This is the verification available without an Android
# SDK/Gradle install or a device; it proves the Java sources compile against
# Android APIs and produce ART-loadable bytecode. It does NOT prove on-device
# behaviour (DexClassLoader, LCD, keypad) — that needs a phone/emulator.
set -eu
cd "$(dirname "$0")"

JDK=${JDK:-../../tools/jdk}
[ -x "$JDK/bin/javac" ] || JDK=${JAVA_HOME:-}
JAVAC=${JAVAC:-$JDK/bin/javac}
JAVA=${JAVA:-$JDK/bin/java}
ANDROID_JAR=${ANDROID_JAR:-../java/tools/android-34.jar}
R8_JAR=${R8_JAR:-../java/tools/r8-9.6.3.jar}
[ -f "$ANDROID_JAR" ] && [ -f "$R8_JAR" ] || {
  echo "missing tools: run ../java/tools/fetch-tools.sh first" >&2; exit 1; }

OUT=$(mktemp -d /tmp/z230cl-android-check.XXXXXX)
echo "output: $OUT"
find app/src/main/java ../java/src -name '*.java' > "$OUT/sources.txt"
echo "sources: $(wc -l < "$OUT/sources.txt")"
# javac --release 17: java.* from the JDK 17 ct.sym, android.* from the real
# API-34 android.jar on the classpath (bootclasspath is rejected at target
# 17). The D8 step below, with android.jar as --lib, then flags references
# to classes Android does not have.
"$JAVAC" --release 17 -cp "$ANDROID_JAR" \
  -Xlint:-options -d "$OUT/classes" @"$OUT/sources.txt"
echo "javac vs android.jar (API 34): OK ($(find "$OUT/classes" -name '*.class' | wc -l) classes)"

mkdir -p "$OUT/dex"
"$JAVA" -cp "$R8_JAR" com.android.tools.r8.D8 --release --min-api 26 \
  --lib "$ANDROID_JAR" --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')
ls -lh "$OUT/dex"
python3 - "$OUT/dex/classes.dex" <<'PY'
import struct, sys
d = open(sys.argv[1], 'rb').read()
assert d[:4] == b'dex\n' and d[7] == 0, d[:8]
u32 = lambda o: struct.unpack_from('<I', d, o)[0]
print(f"shell dex: magic dex\\n{d[4:7].decode()} size={len(d)} "
      f"strings={u32(56)} types={u32(64)} methods={u32(88)} class_defs={u32(96)}")
for needle in [b'MidletDexLoader', b'MainActivity', b'AndroidHostBridge',
               b'AudioBridge', b'CameraBridge',
               b'Ljavax/microedition/midlet/MIDlet;', b'DexClassLoader']:
    assert needle in d, needle
    print("  contains", needle.decode())
PY
echo "Android compile-check: OK"
