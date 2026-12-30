package javax.microedition.midlet;

import java.util.Map;

/** MIDP 2.0 MIDlet base class. Lifecycle driven by dev.lardex MidletManager. */
public abstract class MIDlet {
    // Wired by the runtime before startApp(); not part of MIDP API.
    public static volatile Map<String, String> appProperties;
    public static volatile Runnable destroyedCallback;
    public static volatile Runnable pausedCallback;

    protected MIDlet() {}

    protected abstract void startApp() throws MIDletStateChangeException;
    protected abstract void pauseApp();
    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;

    public final String getAppProperty(String key) {
        Map<String, String> p = appProperties;
        return p == null ? null : p.get(key);
    }
    public final void notifyDestroyed() {
        Runnable r = destroyedCallback;
        if (r != null) r.run();
    }
    public final void notifyPaused() {
        Runnable r = pausedCallback;
        if (r != null) r.run();
    }
    public final void resumeRequest() { /* runtime polls state; see MidletManager.resume */ }
    public final boolean platformRequest(String url) { return false; }
    public final int checkPermission(String permission) { return 1; } // 1 = allowed (fake modem policy)
}
