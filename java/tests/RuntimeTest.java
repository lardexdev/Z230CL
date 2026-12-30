import dev.lardex.z230cl.java.*;
import javax.microedition.lcdui.*;
import javax.microedition.m3g.*;
import javax.microedition.rms.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;

public class RuntimeTest {
    static int checks;
    static void check(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError("FAIL: " + what);
        System.out.println("ok - " + what);
    }
    static class FakeHost implements HostBridge {
        final File root; int[] lastFrame; int frames, tones, vibrates;
        final java.util.List<String> sms = new ArrayList<>(), logs = new ArrayList<>();
        FakeHost(File root) { this.root = root; }
        public void presentFrame(int[] f) { lastFrame = f; frames++; }
        public void flashBacklight(int ms) {}
        public void vibrate(int ms) { vibrates++; }
        public void playTone(int note, int ms, int vol) { tones++; }
        public void playAudio(byte[] d, String t, int loop) {}
        public void stopAudio() {}
        public void sendSms(String a, String t) { sms.add(a + ":" + t); }
        public void sendSmsBinary(String a, byte[] p, int port) { sms.add(a + ":bin" + p.length); }
        public InputStream openHttp(String u, String m, byte[] b, Map<String,String> h) {
            return new ByteArrayInputStream(new byte[0]);
        }
        public File suiteDataDir(String id) { return new File(root, "efs/java/" + id); }
        public File sdcardDir() { return new File(root, "sdcard"); }
        public void log(String tag, String msg) { logs.add(tag + ": " + msg); }
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("z230cl-java-test");
        File sdcard = new File(tmp.toFile(), "sdcard");
        sdcard.mkdirs();
        // Build demo JAR from compiled DemoMidlet classes (passed as arg dir)
        File classesDir = new File(args[0]);
        File jar = new File(sdcard, "Demo.jar");
        Manifest mf = new Manifest();
        mf.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        mf.getMainAttributes().putValue("MIDlet-Name", "Demo");
        mf.getMainAttributes().putValue("MIDlet-Vendor", "Antonio");
        mf.getMainAttributes().putValue("MIDlet-Version", "1.0");
        mf.getMainAttributes().putValue("MIDlet-1", "Demo,,DemoMidlet");
        mf.getMainAttributes().putValue("MicroEdition-Configuration", "CLDC-1.1");
        mf.getMainAttributes().putValue("MicroEdition-Profile", "MIDP-2.0");
        try (JarOutputStream jos = new JarOutputStream(new FileOutputStream(jar), mf)) {
            for (File f : classesDir.listFiles((d, n) -> n.startsWith("DemoMidlet"))) {
                jos.putNextEntry(new JarEntry(f.getName()));
                jos.write(Files.readAllBytes(f.toPath()));
                jos.closeEntry();
            }
        }
        Files.writeString(new File(sdcard, "Demo.jad").toPath(),
                "MIDlet-Name: Demo\nMIDlet-Jar-URL: Demo.jar\n");

        FakeHost host = new FakeHost(tmp.toFile());
        MidletManager mgr = new MidletManager(host);
        java.util.List<MidletSuite> suites = mgr.scanSuites();
        check(suites.size() == 1, "scan sdcard finds 1 suite");
        MidletSuite suite = mgr.install(suites.get(0).jar);
        check(suite.name.equals("Demo") && suite.midlets.get(0)[2].equals("DemoMidlet"),
                "JAR/JAD parsed: " + suite.name);

        mgr.start(suite, 0);
        check(mgr.state() == MidletRuntime.State.ACTIVE, "MIDlet ACTIVE after startApp");
        check(host.frames > 0 && host.lastFrame.length == 176 * 220, "frame presented 176x220");
        check((host.lastFrame[20 * 176 + 20] & 0xFFFFFF) == 0xFF0000, "red rect painted by MIDlet canvas");
        check((host.lastFrame[5 * 176 + 5] & 0xFFFFFF) == 0x0000FF, "blue background painted");
        check(host.tones == 1, "JSR135 playTone reached host");
        check(host.sms.equals(java.util.List.of("+390000000000:ciao")), "JSR120 SMS sent via fake modem: " + host.sms);

        String log = (String) Class.forName("DemoMidlet", true,
                mgr.midlet().getClass().getClassLoader()).getField("log").get(null);
        check(log.contains("start;") && log.contains("rms=42;") && log.contains("sms-sent;"),
                "MIDlet log: " + log);

        // RMS persisted on internal-storage path
        File rms = new File(host.suiteDataDir(suite.id), "rms/scores.rms");
        check(rms.isFile() && rms.length() > 0, "RMS file on disk: " + rms);

        // Simulated keypad: D-pad up (-1) and softkey right (Exit command)
        mgr.keyEvent(KeyMap.toMidp(KeyMap.Key.UP), true);
        log = (String) Class.forName("DemoMidlet", true,
                mgr.midlet().getClass().getClassLoader()).getField("log").get(null);
        check(log.contains("key:-1/1;"), "key UP mapped to MIDP -1 / game UP: " + log);

        mgr.flipChanged(false);
        check(mgr.state() == MidletRuntime.State.PAUSED, "flip closed -> pauseApp");
        mgr.flipChanged(true);
        check(mgr.state() == MidletRuntime.State.ACTIVE, "flip open -> startApp again");

        mgr.keyEvent(KeyMap.toMidp(KeyMap.Key.SOFT_RIGHT), true);
        log = (String) Class.forName("DemoMidlet", true,
                mgr.midlet().getClass().getClassLoader()).getField("log").get(null);
        check(log.contains("cmd:Exit;"), "softkey fired Exit command: " + log);
        mgr.destroy(true);
        check(mgr.state() == MidletRuntime.State.DESTROYED, "destroyApp done");

        // RMS reopen: data survives
        RecordStore.setRootDir(new File(host.suiteDataDir(suite.id), "rms"));
        RecordStore rs = RecordStore.openRecordStore("scores", false);
        check(new String(rs.getRecord(1)).equals("42"), "RMS record survives reopen");
        int id2 = rs.addRecord("hello".getBytes(), 0, 5);
        rs.setRecord(id2, "world".getBytes(), 0, 5);
        check(new String(rs.getRecord(id2)).equals("world"), "RMS setRecord");
        RecordEnumeration en = rs.enumerateRecords(null, null, false);
        check(en.numRecords() == 2, "RMS enumeration count");
        rs.deleteRecord(id2);
        check(rs.getNumRecords() == 1, "RMS deleteRecord");
        rs.closeRecordStore();

        // LCDUI screens render
        Display display = new Display(host);
        javax.microedition.lcdui.List list = new javax.microedition.lcdui.List("Menu", javax.microedition.lcdui.List.IMPLICIT, new String[]{"Giochi", "Messaggi", "Contatti"}, null);
        display.setCurrent(list);
        check((host.lastFrame[2 * 176 + 2] & 0xFFFFFF) == 0x204060, "List highlight bar rendered");
        Form form = new Form("Contatto");
        form.append(new StringItem("Nome:", "Antonio"));
        form.append(new TextField("Telefono", "333", 20, TextField.PHONENUMBER));
        form.append(new Gauge("Volume", true, 10, 7));
        display.setCurrent(form);
        check(host.frames > 2, "Form rendered");
        TextBox box = new TextBox("SMS", "ciao", 160, TextField.ANY);
        display.setCurrent(box);
        box.typeChar('!');
        check(box.getString().equals("ciao!"), "TextBox text entry");

        // Game API: sprite + layer manager
        Image sheet = Image.createImage(16, 16);
        Graphics sg = sheet.getGraphics();
        sg.setColor(0xFF00FF); sg.fillRect(0, 0, 16, 16);
        javax.microedition.lcdui.game.Sprite sprite =
                new javax.microedition.lcdui.game.Sprite(sheet, 8, 8);
        sprite.setPosition(30, 40);
        Image screen = Image.createImage(176, 220);
        Graphics g = screen.getGraphics();
        g.setColor(0x000000); g.fillRect(0, 0, 176, 220);
        sprite.paint(g);
        int[] px = new int[1]; screen.getRGB(px, 0, 1, 32, 42, 1, 1);
        check((px[0] & 0xFFFFFF) == 0xFF00FF, "Sprite painted magenta");

        // JSR 184: render a red triangle, check center pixel
        VertexArray pos = new VertexArray(3, 3, 4);
        pos.set(0, 3, new short[]{-1, -1, 0, 1, -1, 0, 0, 1, 0});
        // short values are raw; scale positions down via VertexBuffer scale
        VertexBuffer vb = new VertexBuffer();
        vb.setPositions(pos, 0.5f, new float[]{0, 0, 0});
        vb.setDefaultColor(0xFFFF0000);
        Appearance app = new Appearance();
        PolygonMode pm = new PolygonMode(); pm.setCulling(PolygonMode.CULL_NONE);
        app.setPolygonMode(pm);
        Mesh mesh = new Mesh(vb, new TriangleStripArray(0, new int[]{3}), app);
        World world = new World();
        Camera cam = new Camera();
        cam.setPerspective(60, 176f / 220f, 0.1f, 100);
        cam.setTranslation(0, 0, 3);
        world.addChild(cam); world.setActiveCamera(cam);
        world.addChild(mesh);
        Background bg = new Background(); bg.setColor(0x000000);
        world.setBackground(bg);
        Image target = Image.createImage(176, 220);
        Graphics3D g3 = Graphics3D.getInstance();
        g3.bindTarget(target);
        g3.render(world);
        g3.releaseTarget();
        target.getRGB(px, 0, 1, 88, 110, 1, 1);
        check((px[0] & 0xFFFFFF) == 0xFF0000,
                "M3G triangle center red: " + Integer.toHexString(px[0]));
        target.getRGB(px, 0, 1, 2, 2, 1, 1);
        check((px[0] & 0xFFFFFF) == 0x000000, "M3G background black");

        // Heap budget + JAR limit enforcement
        HeapBudget heap = new HeapBudget(Z230JavaProfile.HEAP_BYTES);
        heap.charge(1024);
        boolean oom = false;
        try { heap.charge(Z230JavaProfile.HEAP_BYTES); } catch (OutOfMemoryError e) { oom = true; }
        check(oom, "2MB heap budget enforced");
        File big = new File(sdcard, "Big.jar");
        try (JarOutputStream jos = new JarOutputStream(new FileOutputStream(big), mf)) {
            jos.putNextEntry(new JarEntry("pad.bin"));
            jos.write(new byte[400 * 1024]);
            jos.closeEntry();
        }
        boolean rejected = false;
        try { new JarInstaller().inspect(big); }
        catch (JarInstaller.InstallException e) { rejected = true; }
        check(rejected, "JAR >300KB rejected");

        System.out.println("ALL " + checks + " CHECKS PASSED");
    }
}
