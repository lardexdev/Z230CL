package dev.lardex.z230cl.java;

/** SGH-Z230 Java ME profile (reported: MIDP 2.0 / CLDC 1.1, JSR 120/135/184). */
public final class Z230JavaProfile {
    public static final int DISPLAY_W = 176, DISPLAY_H = 220;
    public static final int MAX_JAR_BYTES = 300 * 1024;   // "300 KB"; verify unit on device data
    public static final int HEAP_BYTES = 2 * 1024 * 1024;  // emulated budget, see HeapBudget
    public static final String CONFIGURATION = "CLDC-1.1";
    public static final String PROFILES = "MIDP-2.0";
    public static final String PLATFORM = "SHP/VPP/R5";    // from Z230 user-agent evidence

    private Z230JavaProfile() {}

    /** System properties the MIDlet runtime must present (microedition.*). */
    public static java.util.Map<String, String> systemProperties() {
        java.util.Map<String, String> p = new java.util.LinkedHashMap<>();
        p.put("microedition.configuration", CONFIGURATION);
        p.put("microedition.profiles", PROFILES);
        p.put("microedition.platform", PLATFORM);
        p.put("microedition.locale", "it-IT");
        p.put("microedition.encoding", "ISO-8859-1");
        p.put("wireless.messaging.sms.smsc", "");          // JSR 120, SMS only on Z230
        p.put("microedition.media.version", "1.1");        // JSR 135
        p.put("microedition.m3g.version", "1.1");          // JSR 184
        p.put("supports.mixing", "true");
        p.put("supports.audio.capture", "true");
        p.put("supports.video.capture", "true");
        p.put("supports.recording", "true");
        return p;
    }
}
