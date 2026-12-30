package dev.lardex.z230cl.java;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.JarFile;
import java.util.jar.Manifest;

/**
 * Installer front-end (pure Java, no Android deps): validates a user-supplied
 * JAR against the Z230 profile, parses MIDlet attributes, and installs it:
 * .class entries are converted to DEX with D8 (DexConverter) into
 * files/z230/efs/java/<id>/classes.dex (marked read-only before
 * DexClassLoader touches it, Android 14+ dynamic-code-loading rule) and the
 * original JAR is kept verbatim as suite.jar for resources. Conversion runs
 * on a host JVM; see DexConverter for the on-device boundary.
 */
public final class JarInstaller {
    public static class InstallException extends Exception {
        public InstallException(String m) { super(m); }
    }

    public MidletSuite inspect(File jar) throws Exception {
        if (!jar.isFile()) throw new InstallException("not a file: " + jar);
        if (jar.length() > Z230JavaProfile.MAX_JAR_BYTES)
            throw new InstallException("JAR " + jar.length() + " B exceeds Z230 max "
                    + Z230JavaProfile.MAX_JAR_BYTES + " B");

        Map<String, String> attrs = new LinkedHashMap<>();
        List<String[]> midlets = new ArrayList<>();
        try (JarFile jf = new JarFile(jar)) {
            Manifest mf = jf.getManifest();
            if (mf == null) throw new InstallException("no META-INF/MANIFEST.MF");
            mf.getMainAttributes().forEach((k, v) -> attrs.put(k.toString(), v.toString()));
            // Optional JAD sibling overrides/adds attributes (MIDP install semantics).
            File jad = jadSibling(jar);
            if (jad != null) attrs.putAll(parseJad(jad));
            for (int i = 1; ; i++) {
                String v = attrs.get("MIDlet-" + i);
                if (v == null) break;
                String[] parts = v.split(",", -1);
                if (parts.length != 3) throw new InstallException("bad MIDlet-" + i + ": " + v);
                String cls = parts[2].trim().replace('.', '/') + ".class";
                if (jf.getEntry(cls) == null)
                    throw new InstallException("MIDlet class missing in JAR: " + parts[2].trim());
                midlets.add(new String[]{parts[0].trim(), parts[1].trim(), parts[2].trim()});
            }
        }
        if (midlets.isEmpty()) throw new InstallException("no MIDlet-1 attribute");
        String cfg = attrs.get("MicroEdition-Configuration");
        if (cfg != null && !cfg.startsWith("CLDC-1."))
            throw new InstallException("unsupported configuration: " + cfg);
        return new MidletSuite(sha256(jar), jar, jadSibling(jar), attrs, midlets);
    }

    /** Scan virtual microSD (files/z230/sdcard) recursively for installable JARs. */
    public List<MidletSuite> scan(File sdcardDir) throws Exception {
        List<MidletSuite> out = new ArrayList<>();
        Deque<File> stack = new ArrayDeque<>(List.of(sdcardDir));
        while (!stack.isEmpty()) {
            File[] kids = stack.pop().listFiles();
            if (kids == null) continue;
            Arrays.sort(kids);
            for (File f : kids) {
                if (f.isDirectory()) stack.push(f);
                else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".jar")) {
                    try { out.add(inspect(f)); }
                    catch (InstallException e) { /* listed as broken in UI, skipped here */ }
                }
            }
        }
        return out;
    }

    /**
     * Full install: inspect + convert classes to DEX under
     * efsJavaDir/&lt;suiteId&gt;/ (files/z230/efs/java/&lt;id&gt;/). Idempotent:
     * an up-to-date conversion of the same JAR bytes is reused.
     */
    public MidletSuite install(File jar, File efsJavaDir, DexConverter converter) throws Exception {
        MidletSuite suite = inspect(jar);
        DexConverter.Result r = converter.convert(suite, efsJavaDir);
        suite.suiteDir = r.suiteDir;
        suite.dexFiles = r.dexFiles;
        suite.resourcesJar = r.resourcesJar;
        new File(r.suiteDir, "rms").mkdirs();
        return suite;
    }

    /**
     * If this suite was already converted into efsJavaDir/&lt;id&gt;/, attach
     * the installed form (dex + suite.jar) to it. Returns true if converted.
     * This is how the Android shell launches a suite without re-converting.
     */
    public boolean attachInstalled(MidletSuite suite, File efsJavaDir) {
        File dir = new File(efsJavaDir, suite.id);
        List<File> dex = DexConverter.listDexFiles(dir);
        File res = new File(dir, "suite.jar");
        if (dex.isEmpty() || !res.isFile()) return false;
        suite.suiteDir = dir;
        suite.dexFiles = dex;
        suite.resourcesJar = res;
        return true;
    }

    /**
     * List suites already installed under efsJavaDir (files/z230/efs/java/),
     * reconstructed from suite.properties + suite.jar, without needing the
     * original JAR on the virtual microSD.
     */
    public List<MidletSuite> loadInstalled(File efsJavaDir) throws Exception {
        List<MidletSuite> out = new ArrayList<>();
        File[] dirs = efsJavaDir.listFiles(File::isDirectory);
        if (dirs == null) return out;
        Arrays.sort(dirs);
        for (File dir : dirs) {
            File res = new File(dir, "suite.jar");
            List<File> dex = DexConverter.listDexFiles(dir);
            if (!res.isFile() || dex.isEmpty()) continue;
            Properties p = new Properties();
            File props = new File(dir, "suite.properties");
            if (props.isFile())
                try (InputStream in = new FileInputStream(props)) { p.load(in); }
            Map<String, String> attrs = new LinkedHashMap<>();
            attrs.put("MIDlet-Name", p.getProperty("suite.name", dir.getName()));
            attrs.put("MIDlet-Vendor", p.getProperty("suite.vendor", ""));
            attrs.put("MIDlet-Version", p.getProperty("suite.version", ""));
            List<String[]> midlets = new ArrayList<>();
            for (int i = 1; ; i++) {
                String cls = p.getProperty("midlet." + i + ".class");
                if (cls == null) break;
                midlets.add(new String[]{
                        p.getProperty("midlet." + i + ".name", cls),
                        p.getProperty("midlet." + i + ".icon", ""), cls});
            }
            if (midlets.isEmpty()) continue;
            MidletSuite suite = new MidletSuite(
                    p.getProperty("suite.id", dir.getName()), res, null, attrs, midlets);
            suite.suiteDir = dir;
            suite.dexFiles = dex;
            suite.resourcesJar = res;
            out.add(suite);
        }
        return out;
    }

    static File jadSibling(File jar) {
        String n = jar.getName();
        File jad = new File(jar.getParentFile(), n.substring(0, n.length() - 4) + ".jad");
        return jad.isFile() ? jad : null;
    }

    static Map<String, String> parseJad(File jad) throws IOException {
        Map<String, String> m = new LinkedHashMap<>();
        for (String line : java.nio.file.Files.readAllLines(jad.toPath(), StandardCharsets.ISO_8859_1)) {
            int c = line.indexOf(':');
            if (c > 0) m.put(line.substring(0, c).trim(), line.substring(c + 1).trim());
        }
        return m;
    }

    static String sha256(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[8192]; int n;
            while ((n = in.read(buf)) > 0) d.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : d.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
