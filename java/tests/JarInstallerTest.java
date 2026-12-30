import dev.lardex.z230cl.java.*;
import java.io.*;
import java.nio.file.*;
import java.util.jar.*;

public class JarInstallerTest {
    public static void main(String[] a) throws Exception {
        Path dir = Files.createTempDirectory("z230java");
        Path jar = dir.resolve("Demo.jar");
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("MIDlet-Name", "Demo");
        mf.getMainAttributes().putValue("MIDlet-Vendor", "Antonio");
        mf.getMainAttributes().putValue("MIDlet-Version", "1.0");
        mf.getMainAttributes().putValue("MIDlet-1", "Demo,,DemoMidlet");
        mf.getMainAttributes().putValue("MicroEdition-Configuration", "CLDC-1.1");
        mf.getMainAttributes().putValue("MicroEdition-Profile", "MIDP-2.0");
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jar), mf)) {
            jos.putNextEntry(new JarEntry("DemoMidlet.class"));
            jos.write(new byte[]{(byte)0xCA,(byte)0xFE,(byte)0xBA,(byte)0xBE}); // placeholder class
            jos.closeEntry();
        }
        MidletSuite s = new JarInstaller().inspect(jar.toFile());
        System.out.println("suite=" + s.name + " vendor=" + s.vendor
                + " midlet=" + s.midlets.get(0)[2] + " id=" + s.id.substring(0, 12));
        HeapBudget h = new HeapBudget(Z230JavaProfile.HEAP_BYTES);
        h.charge(1024); System.out.println("heap used=" + h.used() + "/" + h.limit());
        System.out.println("props=" + Z230JavaProfile.systemProperties());
        if (!s.name.equals("Demo") || s.midlets.size() != 1) throw new AssertionError("parse failed");
        System.out.println("OK");
    }
}
