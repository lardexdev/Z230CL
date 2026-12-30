package dev.lardex.z230cl;

import android.content.Context;
import android.util.Log;
import dalvik.system.DexClassLoader;
import dev.lardex.z230cl.java.DexConverter;
import dev.lardex.z230cl.java.DexFile;
import dev.lardex.z230cl.java.MidletSuite;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Loads a converted MIDlet suite on ART.
 *
 * Install layout (internal storage, written by DexConverter at install):
 *   files/z230/efs/java/&lt;suiteId&gt;/classes.dex  (+ classes2.dex if multidex)
 *   files/z230/efs/java/&lt;suiteId&gt;/suite.jar    (original JAR: resources)
 *   files/z230/efs/java/&lt;suiteId&gt;/rms/         (RecordStore data)
 *
 * Android 14+ (targetSdk 34) refuses dynamically loaded code from writable
 * files, so every dex is verified (DexFile: magic, header tables, SHA-1,
 * Adler-32) and forced read-only (mode 0444) before DexClassLoader sees it.
 * The optimized/odex dir lives in the app code-cache (private, writable);
 * since API 26 DexClassLoader's optimizedDirectory is ignored by ART, but a
 * valid private dir is still passed for older devices.
 *
 * Parent classloader = the app classloader, which contains our
 * javax.microedition.* API implementation: the MIDlet subclass in the suite
 * dex therefore extends the very same MIDlet class the runtime drives.
 * Resources are NOT in the dex (classes only); getResourceAsStream falls
 * back to suite.jar, which is how MIDlets load images/.m3g/text.
 */
public final class MidletDexLoader {
    private static final String TAG = "Z230MidletDex";

    private final Context context;
    private final File z230Root;   // files/z230
    private final File efsJava;    // files/z230/efs/java

    public MidletDexLoader(Context context, File z230Root) {
        this.context = context.getApplicationContext();
        this.z230Root = z230Root;
        this.efsJava = new File(z230Root, "efs/java");
    }

    public File suiteDir(String suiteId) { return new File(efsJava, suiteId); }
    public File efsJavaDir() { return efsJava; }
    public File z230Root() { return z230Root; }

    /** Dex files installed for this suite (empty if not converted yet). */
    public List<File> dexFiles(MidletSuite suite) {
        if (suite.dexFiles != null && !suite.dexFiles.isEmpty()) return suite.dexFiles;
        return DexConverter.listDexFiles(suiteDir(suite.id));
    }

    public boolean isConverted(MidletSuite suite) {
        List<File> dex = dexFiles(suite);
        return !dex.isEmpty() && dex.get(0).isFile()
                && resourcesJar(suite).isFile();
    }

    public File resourcesJar(MidletSuite suite) {
        if (suite.resourcesJar != null) return suite.resourcesJar;
        return new File(suiteDir(suite.id), "suite.jar");
    }

    /**
     * Create the DexClassLoader for a converted suite. Feed the result to
     * MidletManager.start(suite, midletIndex, loader) for the full runtime
     * (Display/RMS/Connector/Media wiring), or use load() below for the
     * standalone reflection lifecycle bridge.
     */
    public ClassLoader createClassLoader(MidletSuite suite) throws IOException {
        List<File> dex = dexFiles(suite);
        if (dex.isEmpty())
            throw new FileNotFoundException("suite " + suite.name + " not converted: no "
                    + new File(suiteDir(suite.id), "classes.dex")
                    + " (convert the JAR with DexConverter/D8, see cl/java/README.md)");
        List<String> dexPaths = new ArrayList<>();
        for (File f : dex) {
            DexFile parsed = DexFile.parse(f);          // strict verify before load
            if (!DexConverter.makeReadOnly(f) || !DexConverter.isReadOnly(f))
                throw new IOException("cannot make dex read-only (Android 14+ requires it): " + f);
            Log.i(TAG, "dex " + f.getName() + " " + parsed + " read-only OK");
            dexPaths.add(f.getAbsolutePath());
        }
        File optimizedDir = new File(context.getCodeCacheDir(), "z230-dex-opt/" + suite.id);
        if (!optimizedDir.isDirectory() && !optimizedDir.mkdirs())
            throw new IOException("cannot create optimized dir " + optimizedDir);
        File resJar = resourcesJar(suite);
        ClassLoader parent = MidletDexLoader.class.getClassLoader();
        return new ResourceDexClassLoader(
                String.join(File.pathSeparator, dexPaths),
                optimizedDir.getAbsolutePath(),
                null,                       // no native libs in MIDlet suites
                parent,
                resJar.isFile() ? resJar : null);
    }

    /** DexClassLoader + resource lookup into suite.jar (dex holds classes only). */
    static final class ResourceDexClassLoader extends DexClassLoader {
        private final File resourcesJar;
        private ZipFile zip;

        ResourceDexClassLoader(String dexPath, String optimizedDir, String libPath,
                               ClassLoader parent, File resourcesJar) {
            super(dexPath, optimizedDir, libPath, parent);
            this.resourcesJar = resourcesJar;
        }

        @Override public InputStream getResourceAsStream(String name) {
            InputStream in = super.getResourceAsStream(name);
            if (in != null || resourcesJar == null) return in;
            String entry = name.startsWith("/") ? name.substring(1) : name;
            try {
                synchronized (this) {
                    if (zip == null) zip = new ZipFile(resourcesJar);
                    ZipEntry e = zip.getEntry(entry);
                    if (e == null) return null;
                    // Copy out: ZipFile streams are not safe to hand to MIDlet
                    // code that may read after another resource is opened.
                    try (InputStream zin = zip.getInputStream(e)) {
                        return new java.io.ByteArrayInputStream(zin.readAllBytes());
                    }
                }
            } catch (IOException ex) {
                Log.w(TAG, "resource " + name + " from " + resourcesJar + ": " + ex);
                return null;
            }
        }

        @Override public URL getResource(String name) {
            URL url = super.getResource(name);
            if (url != null || resourcesJar == null) return url;
            String entry = name.startsWith("/") ? name.substring(1) : name;
            try (ZipFile z = new ZipFile(resourcesJar)) {
                if (z.getEntry(entry) == null) return null;
            } catch (IOException ex) {
                return null;
            }
            try {
                return new URL("jar:" + resourcesJar.toURI().toURL() + "!/" + entry);
            } catch (Exception ex) {
                return null;
            }
        }
    }

    // ------------------------------------------------------------------
    // Standalone lifecycle bridge (reflection to the MIDlet API).
    // MainActivity normally launches through MidletManager, which adds
    // Display/RMS/keys; this bridge is the same lifecycle without the
    // manager, e.g. for a headless suite check.
    // ------------------------------------------------------------------

    public enum State { NEW, ACTIVE, PAUSED, DESTROYED, FAILED }

    public static final class LoadedMidlet {
        private final ClassLoader loader;
        private final Object midlet;      // javax.microedition.midlet.MIDlet
        private State state = State.NEW;

        LoadedMidlet(ClassLoader loader, Object midlet) {
            this.loader = loader; this.midlet = midlet;
        }
        public ClassLoader classLoader() { return loader; }
        public Object midlet() { return midlet; }
        public State state() { return state; }

        public synchronized void start() throws Exception {
            invokeLifecycle("startApp");
            state = State.ACTIVE;
        }
        public synchronized void pause() {
            if (state != State.ACTIVE) return;
            try { invokeLifecycle("pauseApp"); } catch (Exception e) { Log.w(TAG, "pauseApp: " + e); }
            state = State.PAUSED;
        }
        public synchronized void resume() throws Exception {
            if (state != State.PAUSED) return;
            invokeLifecycle("startApp");   // MIDP: resume is startApp again
            state = State.ACTIVE;
        }
        public synchronized boolean destroy(boolean unconditional) {
            try {
                findLifecycle("destroyApp", boolean.class).invoke(midlet, unconditional);
            } catch (InvocationTargetException e) {
                if (!unconditional) {
                    Log.i(TAG, "destroyApp refused: " + e.getCause());
                    return false;
                }
            } catch (Exception e) {
                Log.w(TAG, "destroyApp: " + e);
            }
            state = State.DESTROYED;
            return true;
        }
        /** Flip mapping: closed flip pauses the MIDlet, open flip resumes it. */
        public synchronized void flipChanged(boolean open) {
            if (!open) pause();
            else {
                try { resume(); }
                catch (Exception e) { state = State.FAILED; Log.e(TAG, "resume on flip open", e); }
            }
        }

        private Method findLifecycle(String name, Class<?>... args) throws Exception {
            Class<?> c = midlet.getClass();
            while (c != null) {
                try {
                    Method m = c.getDeclaredMethod(name, args);
                    m.setAccessible(true);
                    return m;
                } catch (NoSuchMethodException e) {
                    c = c.getSuperclass();
                }
            }
            throw new NoSuchMethodException(name + " on " + midlet.getClass());
        }
        private void invokeLifecycle(String name) throws Exception {
            try {
                findLifecycle(name).invoke(midlet);
            } catch (InvocationTargetException e) {
                if (e.getCause() instanceof Exception ex) throw ex;
                throw e;
            }
        }
    }

    /** Instantiate the suite's MIDlet class from its dex (no startApp yet). */
    public LoadedMidlet load(MidletSuite suite, int midletIndex) throws Exception {
        ClassLoader loader = createClassLoader(suite);
        String className = suite.midlets.get(midletIndex)[2];
        Class<?> cls = Class.forName(className, true, loader);
        Class<?> midletBase = Class.forName(
                "javax.microedition.midlet.MIDlet", false,
                MidletDexLoader.class.getClassLoader());
        if (!midletBase.isAssignableFrom(cls))
            throw new IllegalStateException(className + " is not a MIDlet");
        Constructor<?> ctor = cls.getDeclaredConstructor();
        ctor.setAccessible(true);
        return new LoadedMidlet(loader, ctor.newInstance());
    }
}
