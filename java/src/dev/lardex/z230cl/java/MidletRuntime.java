package dev.lardex.z230cl.java;

/**
 * Separate MIDlet runtime boundary. Primary implementation plan: adapted
 * J2ME-Loader core (Apache-2.0) converting JAR classes to DEX at install
 * time and running them on ART in a dedicated Android process (":midlet"),
 * against CL-provided javax.microedition implementations backed by HostBridge.
 * The Samsung guest JVM is NOT executed for this (see README, BXJ section).
 */
public interface MidletRuntime {
    enum State { INSTALLED, ACTIVE, PAUSED, DESTROYED, FAILED }

    /** Scan sdcardDir for .jar (+ optional .jad), validate profile limits, list suites. */
    java.util.List<MidletSuite> scanSuites() throws java.io.IOException;

    /** Install = parse manifest/JAD, convert classes to DEX (read-only file), copy resources. */
    MidletSuite install(java.io.File jar) throws Exception;

    void start(MidletSuite suite, int midletIndex);
    void pause();
    void resume();
    void destroy(boolean unconditional);

    /** Simulated Z230 keypad -> MIDP Canvas key codes (Samsung softkey codes, see README). */
    void keyEvent(int midpKeyCode, boolean down);
    void flipChanged(boolean open);          // closed flip pauses MIDlet, outer LCD shows clock
    void onSms(String from, String text, int port); // JSR 120 inbound / push registry

    State state();
    HeapBudget heap();
}
