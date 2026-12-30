#!/bin/sh
# Compile runtime + demo MIDlet, jar the MIDlet, run end-to-end test.
set -e
cd "$(dirname "$0")/.."
JAVAC=${JAVAC:-javac}; JAVA=${JAVA:-java}
rm -rf tests/classes tests/demo-classes
mkdir -p tests/classes tests/demo-classes
$JAVAC --release 17 -d tests/classes $(find src -name '*.java')
# API jar = compiled javax.microedition + runtime, used as D8 --lib classpath
JAR=${JAR:-jar}
(cd tests/classes && $JAR cf ../z230-api.jar .)
$JAVAC --release 17 -cp tests/classes -d tests/demo-classes tests/DemoMidlet.java
$JAVAC --release 17 -cp tests/classes -d tests/classes tests/RuntimeTest.java tests/JarInstallerTest.java tests/ExtraTest.java tests/M3gLoaderTest.java tests/FontTest.java tests/DexConverterTest.java
$JAVA -cp tests/classes RuntimeTest tests/demo-classes
$JAVA -cp tests/classes JarInstallerTest
$JAVA -cp tests/classes ExtraTest
$JAVA -cp tests/classes M3gLoaderTest
$JAVA -cp tests/classes FontTest
if [ -f tools/r8-9.6.3.jar ] && [ -f tools/android-34.jar ]; then
  $JAVA -cp tests/classes DexConverterTest tests/demo-classes \
    tools/r8-9.6.3.jar tests/z230-api.jar tools/android-34.jar
else
  echo "SKIP DexConverterTest: run tools/fetch-tools.sh first (D8 + android.jar)"
fi
