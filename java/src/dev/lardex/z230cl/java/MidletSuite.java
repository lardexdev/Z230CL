package dev.lardex.z230cl.java;

import java.io.File;
import java.util.List;

/** One installed MIDlet suite: source JAR on virtual microSD + converted form. */
public final class MidletSuite {
    public final String id;            // sha256 of JAR, hex
    public final File jar;             // files/z230/sdcard/.../*.jar (user supplied)
    public final File jad;             // optional sibling .jad, may be null
    public final String name, vendor, version;
    public final List<String[]> midlets; // each: {displayName, iconPath, className}
    public final java.util.Map<String, String> attributes;

    // Installed form, set by JarInstaller.install(...) after DEX conversion.
    // All null until then. Layout: files/z230/efs/java/<id>/{classes.dex,suite.jar,rms/}
    public File suiteDir;              // files/z230/efs/java/<id>
    public java.util.List<File> dexFiles; // classes.dex [, classes2.dex ...], read-only
    public File resourcesJar;          // suite.jar: original JAR verbatim (resources)

    public MidletSuite(String id, File jar, File jad, java.util.Map<String, String> attrs,
                       List<String[]> midlets) {
        this.id = id; this.jar = jar; this.jad = jad; this.attributes = attrs;
        this.midlets = midlets;
        this.name = attrs.getOrDefault("MIDlet-Name", jar.getName());
        this.vendor = attrs.getOrDefault("MIDlet-Vendor", "");
        this.version = attrs.getOrDefault("MIDlet-Version", "");
    }

    /** True once classes.dex exists in efs/java/&lt;id&gt;/ and can be DexClassLoader-ed. */
    public boolean isConverted() {
        return dexFiles != null && !dexFiles.isEmpty() && dexFiles.get(0).isFile();
    }
}
