import dev.lardex.z230cl.java.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.zip.ZipFile;

/**
 * End-to-end JAR -> DEX test: builds DemoMidlet.jar (classes + resources +
 * manifest), installs it through JarInstaller+DexConverter (real D8 from
 * tools/, API classes as --lib), and verifies the installed layout under
 * files/z230/efs/java/<suiteId>/ plus the dex itself (magic, header tables,
 * SHA-1/Adler-32, strings/types/methods/class_defs).
 *
 * Args: <demoClassesDir> <r8Jar> <apiJar> <androidJar>
 */
public class DexConverterTest {
    static int checks;
    static void check(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError("FAIL: " + what);
        System.out.println("ok - " + what);
    }

    public static void main(String[] args) throws Exception {
        File demoClasses = new File(args[0]);
        File d8Jar = new File(args[1]), apiJar = new File(args[2]), androidJar = new File(args[3]);

        Path tmp = Files.createTempDirectory("z230cl-dex-test");
        File sdcard = tmp.resolve("files/z230/sdcard").toFile();
        File efsJava = tmp.resolve("files/z230/efs/java").toFile();
        sdcard.mkdirs(); efsJava.mkdirs();

        // --- build DemoMidlet.jar: 2 classes + 2 resources + manifest
        File jar = new File(sdcard, "DemoMidlet.jar");
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("MIDlet-Name", "Demo");
        mf.getMainAttributes().putValue("MIDlet-Vendor", "Antonio");
        mf.getMainAttributes().putValue("MIDlet-Version", "1.0");
        mf.getMainAttributes().putValue("MIDlet-1", "Demo,/icon.png,DemoMidlet");
        mf.getMainAttributes().putValue("MicroEdition-Configuration", "CLDC-1.1");
        mf.getMainAttributes().putValue("MicroEdition-Profile", "MIDP-2.0");
        try (JarOutputStream jos = new JarOutputStream(new FileOutputStream(jar), mf)) {
            for (File f : demoClasses.listFiles((d, n) -> n.startsWith("DemoMidlet"))) {
                jos.putNextEntry(new JarEntry(f.getName()));
                jos.write(Files.readAllBytes(f.toPath()));
                jos.closeEntry();
            }
            jos.putNextEntry(new JarEntry("res/hello.txt"));
            jos.write("hello-z230-resource".getBytes());
            jos.closeEntry();
            jos.putNextEntry(new JarEntry("icon.png"));
            jos.write(new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3});
            jos.closeEntry();
        }
        System.out.println("DemoMidlet.jar = " + jar.length() + " B");

        // --- install = inspect + D8 conversion into efs/java/<id>/
        DexConverter converter = new DexConverter(new DexConverter.Config(d8Jar, apiJar, androidJar));
        JarInstaller installer = new JarInstaller();
        MidletSuite suite = installer.install(jar, efsJava, converter);
        System.out.println("suite id=" + suite.id.substring(0, 12) + " dir=" + suite.suiteDir);
        check(suite.isConverted(), "suite converted, dex present");
        check(suite.suiteDir.getPath().endsWith("efs/java/" + suite.id),
                "layout files/z230/efs/java/<suiteId>/");
        File dexFile = new File(suite.suiteDir, "classes.dex");
        check(dexFile.isFile() && dexFile.length() > 112, "classes.dex exists: " + dexFile.length() + " B");
        check(DexConverter.isReadOnly(dexFile),
                "classes.dex read-only mode 0444 (Android 14+ dynamic code rule)");
        check(new File(suite.suiteDir, "suite.jar").isFile(), "suite.jar kept for resources");
        check(new File(suite.suiteDir, "suite.properties").isFile(), "suite.properties written");
        check(new File(suite.suiteDir, "rms").isDirectory(), "rms/ dir created");

        // --- verify dex bytes + parsed header/tables
        byte[] raw = Files.readAllBytes(dexFile.toPath());
        check(raw[0] == 'd' && raw[1] == 'e' && raw[2] == 'x' && raw[3] == '\n' && raw[7] == 0,
                "dex magic dex\\n0xx\\0: " + new String(raw, 0, 7).replace("\n", "\\n"));
        DexFile dex = DexFile.parse(dexFile);   // throws on bad magic/tables/SHA-1/Adler-32
        System.out.println("dex: " + dex);
        check(dex.version >= 35 && dex.version <= 41, "dex version " + dex.version);
        check(dex.fileSize == raw.length, "header file_size == actual size");
        check(dex.classDefsSize >= 2, "class_defs >= 2: " + dex.classDefsSize);
        List<String> strings = dex.strings(), types = dex.types(), defined = dex.definedClasses();
        check(strings.contains("LDemoMidlet;"), "strings contain LDemoMidlet;");
        check(types.contains("LDemoMidlet;"), "types contain LDemoMidlet;");
        check(types.contains("Ljavax/microedition/midlet/MIDlet;"),
                "types reference javax.microedition.midlet.MIDlet (library, not copied)");
        check(defined.contains("LDemoMidlet;") && defined.contains("LDemoMidlet$DemoCanvas;"),
                "class_defs define DemoMidlet + DemoCanvas: " + defined);
        check(defined.stream().noneMatch(d -> d.startsWith("Ljavax/")),
                "no javax.microedition class_defs in dex (API stays library)");
        List<DexFile.MethodRef> methods = dex.methods();
        for (String m : new String[]{"startApp", "pauseApp", "destroyApp", "<init>"})
            check(methods.stream().anyMatch(r -> r.classDescriptor().equals("LDemoMidlet;")
                    && r.name().equals(m)), "methods contain DemoMidlet." + m);
        check(strings.stream().noneMatch(s -> s.contains("StringConcatFactory")),
                "desugared: no StringConcatFactory (absent in Android libcore)");
        check(strings.stream().noneMatch(s -> s.contains("hello-z230-resource")),
                "resources NOT in dex (dex = classes only)");

        // --- resources survive verbatim in suite.jar
        try (ZipFile z = new ZipFile(suite.resourcesJar)) {
            check(z.getEntry("res/hello.txt") != null && z.getEntry("icon.png") != null
                    && z.getEntry("META-INF/MANIFEST.MF") != null
                    && z.getEntry("DemoMidlet.class") != null,
                    "suite.jar keeps resources + manifest + original classes");
            String hello = new String(z.getInputStream(z.getEntry("res/hello.txt")).readAllBytes());
            check(hello.equals("hello-z230-resource"), "resource bytes intact: " + hello);
        }

        // --- idempotent reinstall + installed-suite discovery
        DexConverter.Result again = converter.convert(suite, efsJava);
        check(again.reused, "reinstall of same JAR reuses conversion");
        check(again.classCount == 2 && again.resourceCount == 3,
                "counts: classes=" + again.classCount + " resources=" + again.resourceCount
                        + " (manifest + res/hello.txt + icon.png)");
        List<MidletSuite> installed = installer.loadInstalled(efsJava);
        check(installed.size() == 1 && installed.get(0).id.equals(suite.id)
                && installed.get(0).midlets.get(0)[2].equals("DemoMidlet")
                && installed.get(0).isConverted(),
                "loadInstalled(efs/java) finds suite without sdcard JAR");
        MidletSuite fresh = installer.inspect(jar);
        check(!fresh.isConverted() && installer.attachInstalled(fresh, efsJava)
                && fresh.isConverted(), "attachInstalled links sdcard suite to existing dex");

        // --- failure modes are real errors, not silent skips
        File noClasses = new File(sdcard, "Empty.jar");
        try (JarOutputStream jos = new JarOutputStream(new FileOutputStream(noClasses), mf)) {
            jos.putNextEntry(new JarEntry("res/only.txt"));
            jos.write(1); jos.closeEntry();
        }
        boolean rejected = false;
        try { converter.convert(noClasses, new File(efsJava, "empty")); }
        catch (DexConverter.ConversionException e) { rejected = e.getMessage().contains("no .class"); }
        check(rejected, "JAR with no classes rejected by converter");

        byte[] corrupt = raw.clone();
        corrupt[corrupt.length - 1] ^= 0xFF;
        boolean corruptRejected = false;
        try { DexFile.parse(corrupt); }
        catch (DexFile.DexException e) { corruptRejected = true; }
        check(corruptRejected, "corrupted dex rejected (SHA-1/Adler-32)");

        System.out.println("ALL " + checks + " DEX CHECKS PASSED");
        System.out.println("installed layout:");
        try (var walk = Files.walk(tmp.resolve("files"))) {
            walk.filter(Files::isRegularFile).sorted().forEach(p ->
                    System.out.println("  " + tmp.relativize(p) + " (" + p.toFile().length() + " B)"));
        }
    }
}
