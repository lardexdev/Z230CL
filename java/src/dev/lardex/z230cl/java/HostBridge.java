package dev.lardex.z230cl.java;

/**
 * Everything the MIDlet runtime needs from the Z230 CL host.
 * Implemented by the Android shell; the runtime must never touch Android
 * APIs, the guest framebuffer, or the fake modem directly.
 */
public interface HostBridge {
    /** Present one 176x220 ARGB frame into the CL main LCD. */
    void presentFrame(int[] argb176x220);
    /** Backlight / flip state changes requested by the MIDlet (Display.flashBacklight, vibrate). */
    void flashBacklight(int millis);
    void vibrate(int millis);

    /** JSR 135: play tone sequence / sampled audio through CL audio shim. */
    void playTone(int note, int durationMs, int volume);
    void playAudio(byte[] data, String contentType, int loopCount);
    void stopAudio();

    /** JSR 120 (SMS only): send via fake modem; inbound arrives via MidletRuntime.onSms. */
    void sendSms(String address, String text);
    void sendSmsBinary(String address, byte[] payload, int port);

    /** MIDP Connector http/https/socket/datagram -> Android network, policy-checked by host. */
    java.io.InputStream openHttp(String url, String method, byte[] body,
                                 java.util.Map<String, String> headers) throws java.io.IOException;

    /** RMS + JSR-75-style files live under files/z230/efs/java/<suiteId>/ (internal storage). */
    java.io.File suiteDataDir(String suiteId);
    /** Virtual microSD root: files/z230/sdcard (JARs are read from here). */
    java.io.File sdcardDir();

    void log(String tag, String message);
}
