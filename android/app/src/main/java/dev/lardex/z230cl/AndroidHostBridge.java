package dev.lardex.z230cl;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import dev.lardex.z230cl.java.HostBridge;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * HostBridge implementation for the Android shell: everything the MIDlet
 * runtime needs from the phone, behind the same boundary the translated
 * Samsung firmware / CL host uses.
 *
 *   presentFrame  -> 176x220 ARGB frame to the LCD view (MainActivity)
 *   vibrate/flash -> Vibrator / activity backlight callback
 *   playTone      -> synthesized sine via AudioTrack (JSR 135 tone)
 *   playAudio     -> MediaPlayer over a cache file (sampled media)
 *   sendSms*      -> fake modem: logged + queued, NEVER a real SMS
 *                    (no SEND_SMS permission; the CL fake modem owns SMS)
 *   openHttp      -> HttpURLConnection (MIDP Connector http/https)
 *   storage       -> files/z230/{efs/java/<id>,sdcard} internal storage
 */
public final class AndroidHostBridge implements HostBridge {
    private static final String TAG = "Z230Host";

    public interface Presenter {
        void presentFrame(int[] argb176x220);
        void flashBacklight(int millis);
        void status(String message);
    }

    private final Context context;
    private final File z230Root;
    private final Presenter presenter;
    private final List<String> sentSms = new ArrayList<>();
    private MediaPlayer player;
    private AudioTrack toneTrack;

    public AndroidHostBridge(Context context, File z230Root, Presenter presenter) {
        this.context = context.getApplicationContext();
        this.z230Root = z230Root;
        this.presenter = presenter;
    }

    @Override public void presentFrame(int[] argb176x220) {
        if (presenter != null) presenter.presentFrame(argb176x220);
    }

    @Override public void flashBacklight(int millis) {
        if (presenter != null) presenter.flashBacklight(millis);
    }

    @Override public void vibrate(int millis) {
        try {
            Vibrator v = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            if (Build.VERSION.SDK_INT >= 26)
                v.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE));
            else
                v.vibrate(millis);
        } catch (Exception e) {
            Log.w(TAG, "vibrate: " + e);
        }
    }

    /** JSR 135 tone: MIDI note -> sine wave, duration ms, volume 0..100. */
    @Override public synchronized void playTone(int note, int durationMs, int volume) {
        stopToneLocked();
        final int sampleRate = 22050;
        final int frames = Math.max(1, sampleRate * durationMs / 1000);
        final double freq = 440.0 * Math.pow(2.0, (note - 69) / 12.0);
        final double amp = Math.max(0, Math.min(100, volume)) / 100.0 * 0.6;
        short[] pcm = new short[frames];
        for (int i = 0; i < frames; i++) {
            // short fade in/out to avoid clicks
            double env = Math.min(1.0, Math.min(i, frames - i) / (sampleRate * 0.005));
            pcm[i] = (short) (Math.sin(2 * Math.PI * freq * i / sampleRate) * amp * env * 32767);
        }
        try {
            toneTrack = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(pcm.length * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build();
            toneTrack.write(pcm, 0, pcm.length);
            toneTrack.play();
        } catch (Exception e) {
            Log.w(TAG, "playTone " + note + ": " + e);
        }
    }

    private void stopToneLocked() {
        if (toneTrack != null) {
            try { toneTrack.stop(); toneTrack.release(); } catch (Exception ignored) {}
            toneTrack = null;
        }
    }

    /** Sampled media (WAV/MP3/AMR...) via MediaPlayer; loopCount -1 = forever. */
    @Override public synchronized void playAudio(byte[] data, String contentType, int loopCount) {
        stopAudio();
        try {
            String ext = contentType != null && contentType.contains("mpeg") ? ".mp3"
                    : contentType != null && contentType.contains("amr") ? ".amr"
                    : contentType != null && contentType.contains("midi") ? ".mid" : ".wav";
            File tmp = new File(context.getCacheDir(), "z230-media" + ext);
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(data); }
            player = new MediaPlayer();
            player.setDataSource(tmp.getAbsolutePath());
            player.setLooping(loopCount < 0);
            player.setOnCompletionListener(mp -> { if (loopCount <= 1) stopAudio(); });
            player.prepare();
            player.start();
        } catch (Exception e) {
            Log.w(TAG, "playAudio " + contentType + " " + data.length + "B: " + e);
            stopAudio();
        }
    }

    @Override public synchronized void stopAudio() {
        stopToneLocked();
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
    }

    // Fake modem boundary: queued + logged + shown, never sent for real.
    @Override public void sendSms(String address, String text) {
        synchronized (sentSms) { sentSms.add(address + ": " + text); }
        Log.i(TAG, "SMS (fake modem) -> " + address + ": " + text);
        if (presenter != null) presenter.status("SMS (modem finto) → " + address + ": " + text);
    }

    @Override public void sendSmsBinary(String address, byte[] payload, int port) {
        synchronized (sentSms) { sentSms.add(address + ":bin" + payload.length + "@" + port); }
        Log.i(TAG, "SMS binary (fake modem) -> " + address + " port " + port
                + " " + payload.length + "B");
        if (presenter != null)
            presenter.status("SMS binario (modem finto) → " + address + ":" + port);
    }

    public List<String> sentSms() {
        synchronized (sentSms) { return new ArrayList<>(sentSms); }
    }

    @Override public InputStream openHttp(String url, String method, byte[] body,
                                          Map<String, String> headers) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestMethod(method == null ? "GET" : method);
        conn.setRequestProperty("User-Agent",
                "SAMSUNG-SGH-Z230/1.0 SHP/VPP/R5 Profile/MIDP-2.0 Configuration/CLDC-1.1");
        if (headers != null) headers.forEach(conn::setRequestProperty);
        if (body != null && body.length > 0) {
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = conn.getOutputStream()) { out.write(body); }
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) in = new java.io.ByteArrayInputStream(new byte[0]);
        // Buffer fully: MIDlet code reads on its own thread/timing and the
        // connection must not leak if the MIDlet abandons the stream.
        try (InputStream src = in; ByteArrayOutputStream buf = new ByteArrayOutputStream()) {
            src.transferTo(buf);
            return new java.io.ByteArrayInputStream(buf.toByteArray());
        } finally {
            conn.disconnect();
        }
    }

    @Override public File suiteDataDir(String suiteId) {
        File dir = new File(z230Root, "efs/java/" + suiteId);
        dir.mkdirs();
        return dir;
    }

    @Override public File sdcardDir() {
        File dir = new File(z230Root, "sdcard");
        dir.mkdirs();
        return dir;
    }

    @Override public void log(String tag, String message) {
        Log.i("Z230CL/" + tag, message);
    }

    public void close() { stopAudio(); }
}
