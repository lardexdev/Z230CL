package dev.lardex.z230cl.java;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Install-time JAR -&gt; DEX conversion for MIDlet suites, using Google's D8
 * (com.android.tools:r8, see tools/fetch-tools.sh for the pinned, checksum-
 * verified download from dl.google.com).
 *
 * Why D8 and why at install: ART cannot load JVM .class files, so the .class
 * entries of a MIDlet JAR are converted once, at install, to classes.dex.
 * Only classes go into the dex; the original JAR is kept verbatim as
 * suite.jar and serves all non-class resources (images, .m3g, text, manifest)
 * through the classloader's resource lookup (see MidletDexLoader).
 *
 * Library classpath: MIDlet classes reference javax.microedition.* /
 * javax.wireless.* (our compiled API, z230-api.jar) and java.lang.* (the
 * Android platform android.jar). Both are passed as D8 --lib so D8 knows the
 * type hierarchy; library classes are NOT copied into the output dex.
 * Desugaring stays ON (default): it rewrites invokedynamic string-concat /
 * lambdas / default-interface-methods into ART-runnable code. Real CLDC-era
 * MIDlets predate invokedynamic, but our own test MIDlet (compiled by a
 * modern javac) does not, and --no-desugaring would leave a
 * StringConcatFactory reference that does not exist in Android libcore.
 *
 * Installed layout (internal storage):
 *   files/z230/efs/java/&lt;suiteId&gt;/classes.dex   (read-only, Android 14+ rule)
 *   files/z230/efs/java/&lt;suiteId&gt;/classes2.dex  (only if multidex, read-only)
 *   files/z230/efs/java/&lt;suiteId&gt;/suite.jar     (original JAR, resources)
 *   files/z230/efs/java/&lt;suiteId&gt;/suite.properties
 *   files/z230/efs/java/&lt;suiteId&gt;/rms/          (RecordStore, MidletManager)
 *
 * Honest boundary: this converter shells out to a JVM running D8, so it runs
 * on the host/PC (and in tests). There is no `java` binary on Android and
 * D8's own bytecode is not ART-runnable, so on-device conversion of a brand
 * new JAR is NOT done by this class: the Android shell launches suites whose
 * dex already exists in efs/java/&lt;id&gt;/ (converted here / pre-converted)
 * and reports the rest as needing conversion. A future on-device converter
 * would be a dexlib2-based class-file-&gt;dex writer (the J2ME-Loader route),
 * vendored only after a licence audit.
 */
public final class DexConverter {
    public static class ConversionException extends Exception {
        public ConversionException(String m) { super(m); }
        public ConversionException(String m, Throwable t) { super(m, t); }
    }

    public static final class Config {
        /** java executable used to run D8 (host JVM). */
        public File javaExecutable = defaultJava();
        /** r8 jar containing com.android.tools.r8.D8 (tools/r8-9.6.3.jar). */
        public File d8Jar;
        /** Compiled javax.microedition API jar (library classpath). */
        public File apiJar;
        /** Android platform android.jar (library classpath), may be null. */
        public File androidJar;
        /** Minimum Android API for the dex. 26 = dex 038, invoke-custom era. */
        public int minApi = 26;
        public boolean desugar = true;
        public long timeoutSeconds = 180;

        public Config(File d8Jar, File apiJar, File androidJar) {
            this.d8Jar = d8Jar; this.apiJar = apiJar; this.androidJar = androidJar;
        }
        private static File defaultJava() {
            String home = System.getProperty("java.home");
            File exe = new File(home, "bin/java");
            return exe.isFile() ? exe : new File("java");
        }
    }

    public static final class Result {
        public final File suiteDir;
        public final List<File> dexFiles;      // classes.dex [, classes2.dex ...]
        public final File resourcesJar;        // suite.jar (original JAR verbatim)
        public final int classCount;           // .class entries converted
        public final int resourceCount;        // non-class entries kept in suite.jar
        public final int skippedCount;         // multi-release / signature entries skipped
        public final DexFile dex;              // parsed+verified primary dex
        public final String toolOutput;        // D8 stdout/stderr (warnings included)
        public final boolean reused;           // true if an up-to-date install was kept

        Result(File suiteDir, List<File> dexFiles, File resourcesJar, int classCount,
               int resourceCount, int skippedCount, DexFile dex, String toolOutput,
               boolean reused) {
            this.suiteDir = suiteDir; this.dexFiles = dexFiles;
            this.resourcesJar = resourcesJar; this.classCount = classCount;
            this.resourceCount = resourceCount; this.skippedCount = skippedCount;
            this.dex = dex; this.toolOutput = toolOutput; this.reused = reused;
        }
    }

    private final Config config;
    public DexConverter(Config config) { this.config = config; }

    /** Convert suite.jar into efsJavaDir/&lt;suite.id&gt;/ (idempotent). */
    public Result convert(MidletSuite suite, File efsJavaDir) throws Exception {
        File suiteDir = new File(efsJavaDir, suite.id);
        Result r = convert(suite.jar, suiteDir, false);
        writeSuiteProperties(suite, suiteDir, r);
        return r;
    }

    public Result convert(File midletJar, File suiteDir) throws Exception {
        return convert(midletJar, suiteDir, false);
    }

    public Result convert(File midletJar, File suiteDir, boolean force) throws Exception {
        if (!midletJar.isFile()) throw new ConversionException("not a file: " + midletJar);
        requireFile(config.d8Jar, "D8 jar (tools/fetch-tools.sh)");
        requireFile(config.apiJar, "API jar (javax.microedition library classpath)");
        if (config.androidJar != null) requireFile(config.androidJar, "android.jar");
        if (!config.javaExecutable.isFile() && !config.javaExecutable.getName().equals("java"))
            throw new ConversionException("java executable not found: " + config.javaExecutable
                    + " (D8 conversion runs on a host JVM, not on Android)");

        String sourceSha = JarInstaller.sha256(midletJar);
        File dexFile = new File(suiteDir, "classes.dex");
        File resourcesJar = new File(suiteDir, "suite.jar");
        File propsFile = new File(suiteDir, "suite.properties");
        if (!force && dexFile.isFile() && resourcesJar.isFile() && propsFile.isFile()) {
            Properties p = loadProps(propsFile);
            if (sourceSha.equals(p.getProperty("source.sha256"))) {
                DexFile dex = DexFile.parse(dexFile);   // re-verify before reuse
                return new Result(suiteDir, listDexFiles(suiteDir), resourcesJar,
                        intProp(p, "class.count"), intProp(p, "resource.count"),
                        intProp(p, "skipped.count"), dex, "(reused existing conversion)", true);
            }
        }

        // ---- split the JAR: classes -> staging classes.jar, rest stays in suite.jar
        Files.createDirectories(suiteDir.toPath());
        Path staging = Files.createTempDirectory(suiteDir.toPath(), ".convert-");
        try {
            int classCount = 0, resourceCount = 0, skipped = 0;
            Set<String> seenClasses = new HashSet<>();
            File classesJar = staging.resolve("classes.jar").toFile();
            try (ZipFile zip = new ZipFile(midletJar);
                 JarOutputStream jos = new JarOutputStream(
                         new BufferedOutputStream(Files.newOutputStream(classesJar.toPath())))) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry e = entries.nextElement();
                    String name = e.getName();
                    if (e.isDirectory()) continue;
                    if (name.startsWith("/") || name.contains("..\\") || name.contains("../"))
                        throw new ConversionException("unsafe JAR entry name: " + name);
                    boolean signature = name.startsWith("META-INF/")
                            && (name.endsWith(".SF") || name.endsWith(".RSA")
                            || name.endsWith(".DSA") || name.endsWith(".EC"));
                    if (name.startsWith("META-INF/versions/") || signature) { skipped++; continue; }
                    if (!name.endsWith(".class")) { resourceCount++; continue; }
                    if (!seenClasses.add(name))
                        throw new ConversionException("duplicate class entry in JAR: " + name);
                    jos.putNextEntry(new JarEntry(name));
                    try (InputStream in = zip.getInputStream(e)) { in.transferTo(jos); }
                    jos.closeEntry();
                    classCount++;
                }
            }
            if (classCount == 0)
                throw new ConversionException("no .class entries in " + midletJar.getName());

            // ---- run D8
            Path outDir = staging.resolve("out");
            Files.createDirectories(outDir);
            List<String> cmd = new ArrayList<>(List.of(
                    config.javaExecutable.getPath(), "-Xmx512m",
                    "-cp", config.d8Jar.getAbsolutePath(),
                    "com.android.tools.r8.D8",
                    "--release",
                    "--min-api", Integer.toString(config.minApi)));
            if (!config.desugar) cmd.add("--no-desugaring");
            if (config.androidJar != null) {
                cmd.add("--lib"); cmd.add(config.androidJar.getAbsolutePath());
            }
            cmd.add("--lib"); cmd.add(config.apiJar.getAbsolutePath());
            cmd.add("--output"); cmd.add(outDir.toString());
            cmd.add(classesJar.getAbsolutePath());

            Process proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String output;
            try (InputStream in = proc.getInputStream()) {
                output = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            if (!proc.waitFor(config.timeoutSeconds, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                throw new ConversionException("D8 timed out after " + config.timeoutSeconds + "s");
            }
            if (proc.exitValue() != 0)
                throw new ConversionException("D8 failed (exit " + proc.exitValue() + "):\n"
                        + tail(output, 4000));

            List<Path> produced = new ArrayList<>();
            try (var stream = Files.list(outDir)) {
                stream.filter(p -> p.getFileName().toString().matches("classes\\d*\\.dex"))
                        .sorted().forEach(produced::add);
            }
            if (produced.isEmpty()
                    || !produced.get(0).getFileName().toString().equals("classes.dex"))
                throw new ConversionException("D8 produced no classes.dex. Output:\n" + tail(output, 2000));

            // Verify every produced dex (magic, tables, SHA-1 + Adler-32) before install.
            DexFile primary = null;
            for (Path p : produced) {
                DexFile parsed = DexFile.parse(p.toFile());
                if (primary == null) primary = parsed;
            }

            // ---- install into suiteDir (replace any previous, read-only afterwards)
            for (File old : listDexFiles(suiteDir)) deleteWritable(old);
            List<File> installed = new ArrayList<>();
            for (Path p : produced) {
                File dest = new File(suiteDir, p.getFileName().toString());
                Files.move(p, dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
                makeReadOnly(dest);
                installed.add(dest);
            }
            deleteWritable(resourcesJar);
            Files.copy(midletJar.toPath(), resourcesJar.toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
            makeReadOnly(resourcesJar);

            Properties p = new Properties();
            p.setProperty("source.jar", midletJar.getName());
            p.setProperty("source.sha256", sourceSha);
            p.setProperty("class.count", Integer.toString(classCount));
            p.setProperty("resource.count", Integer.toString(resourceCount));
            p.setProperty("skipped.count", Integer.toString(skipped));
            p.setProperty("dex.count", Integer.toString(installed.size()));
            p.setProperty("dex.version", Integer.toString(primary.version));
            p.setProperty("min.api", Integer.toString(config.minApi));
            p.setProperty("desugaring", Boolean.toString(config.desugar));
            try (OutputStream os = Files.newOutputStream(propsFile.toPath())) {
                p.store(os, "Z230CL MIDlet suite install (DexConverter/D8)");
            }
            return new Result(suiteDir, installed, resourcesJar, classCount,
                    resourceCount, skipped, primary, output, false);
        } finally {
            deleteTree(staging);
        }
    }

    /** classes.dex, classes2.dex, ... present in a suite dir, in load order. */
    public static List<File> listDexFiles(File suiteDir) {
        List<File> out = new ArrayList<>();
        File first = new File(suiteDir, "classes.dex");
        if (first.isFile()) out.add(first);
        for (int i = 2; ; i++) {
            File f = new File(suiteDir, "classes" + i + ".dex");
            if (!f.isFile()) break;
            out.add(f);
        }
        return out;
    }

    /**
     * Android 14+ (targetSdk 34) refuses to load dynamically-loaded code from
     * a writable file: make the dex (and resource jar) read-only before
     * DexClassLoader ever sees it. Returns true if the file is not writable
     * afterwards.
     */
    public static boolean makeReadOnly(File f) {
        f.setWritable(false, false);
        try {
            Files.setPosixFilePermissions(f.toPath(),
                    EnumSet.of(java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                            java.nio.file.attribute.PosixFilePermission.GROUP_READ,
                            java.nio.file.attribute.PosixFilePermission.OTHERS_READ));
            // Check permission bits, not canWrite(): root bypasses mode bits,
            // but ART's Android 14 check is about the file mode for the app uid.
            var perms = Files.getPosixFilePermissions(f.toPath());
            return perms.stream().noneMatch(p -> p.name().endsWith("_WRITE"));
        } catch (Exception ignored) { /* non-POSIX fs: setWritable above is the contract */ }
        return !f.canWrite();
    }

    /** True if no write permission bit is set (POSIX), else !canWrite(). */
    public static boolean isReadOnly(File f) {
        try {
            return Files.getPosixFilePermissions(f.toPath()).stream()
                    .noneMatch(p -> p.name().endsWith("_WRITE"));
        } catch (Exception ignored) {
            return !f.canWrite();
        }
    }

    private void writeSuiteProperties(MidletSuite suite, File suiteDir, Result r) throws IOException {
        File propsFile = new File(suiteDir, "suite.properties");
        Properties p = propsFile.isFile() ? loadProps(propsFile) : new Properties();
        p.setProperty("suite.id", suite.id);
        p.setProperty("suite.name", suite.name);
        p.setProperty("suite.vendor", suite.vendor);
        p.setProperty("suite.version", suite.version);
        for (int i = 0; i < suite.midlets.size(); i++) {
            String[] m = suite.midlets.get(i);
            p.setProperty("midlet." + (i + 1) + ".name", m[0]);
            p.setProperty("midlet." + (i + 1) + ".icon", m[1]);
            p.setProperty("midlet." + (i + 1) + ".class", m[2]);
        }
        try (OutputStream os = Files.newOutputStream(propsFile.toPath())) {
            p.store(os, "Z230CL MIDlet suite install (DexConverter/D8)");
        }
    }

    private static void requireFile(File f, String what) throws ConversionException {
        if (f == null || !f.isFile())
            throw new ConversionException(what + " not found: " + f);
    }
    private static Properties loadProps(File f) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(f.toPath())) { p.load(in); }
        return p;
    }
    private static int intProp(Properties p, String key) {
        try { return Integer.parseInt(p.getProperty(key, "0")); }
        catch (NumberFormatException e) { return 0; }
    }
    private static String tail(String s, int max) {
        return s.length() <= max ? s : "..." + s.substring(s.length() - max);
    }
    private static void deleteWritable(File f) throws IOException {
        if (f.exists()) { f.setWritable(true, false); Files.delete(f.toPath()); }
    }
    private static void deleteTree(Path root) {
        try (var walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try { p.toFile().setWritable(true, false); Files.deleteIfExists(p); }
                catch (IOException ignored) {}
            });
        } catch (IOException ignored) {}
    }
}
