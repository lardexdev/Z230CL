package dev.lardex.z230cl;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.BatteryManager;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import dev.lardex.z230cl.java.JarInstaller;
import dev.lardex.z230cl.java.KeyMap;
import dev.lardex.z230cl.java.MidletManager;
import dev.lardex.z230cl.java.MidletRuntime;
import dev.lardex.z230cl.java.MidletSuite;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * SGH-Z230 compatibility-layer shell.
 *
 * 176x220 main LCD (96x96 outer LCD when the flip is closed), simulated
 * keypad with real press/release, flip open/close, and the MIDlet launch
 * path: suites are scanned from files/z230/sdcard, converted suites live in
 * files/z230/efs/java/&lt;id&gt;/classes.dex and are launched through
 * MidletDexLoader (DexClassLoader, read-only dex) + MidletManager
 * (startApp/pauseApp/destroyApp, keypad/flip routing, Display/RMS).
 * Keys/flip also go to the native CL core (libz230cl) when it is present;
 * the Java/MIDlet path works without it.
 */
public class MainActivity extends Activity implements AndroidHostBridge.Presenter {
    private static final String TAG = "Z230CL";
    private static final boolean NATIVE_LOADED = loadNative();

    private static boolean loadNative() {
        try {
            System.loadLibrary("z230cl");
            return true;
        } catch (UnsatisfiedLinkError e) {
            Log.w(TAG, "libz230cl not present, Java/MIDlet path only: " + e.getMessage());
            return false;
        }
    }

    native void nativeKey(int code, boolean down);
    native void nativeFlip(boolean open);
    // HLE shim (shim/z230_shim.h) host side, see cpp/z230cl.cpp.
    native int nativeInit(String z230Root, AudioBridge audio, CameraBridge camera);
    native void nativeShutdown();
    native void nativeBridgeEvent(int type, int code, String guestPath);
    native void nativeCameraFrame(short[] rgb565176x220);
    native int nativeCameraPreview(boolean on);
    native int nativeCameraCapture(String guestPath);

    private File z230Root;
    private AndroidHostBridge host;
    private AudioBridge audioBridge;
    private CameraBridge cameraBridge;
    private boolean cameraPreviewOn;
    private MidletManager manager;
    private MidletDexLoader dexLoader;
    private final JarInstaller installer = new JarInstaller();
    private final List<MidletSuite> suites = new ArrayList<>();

    private ImageView lcdView;
    private TextView statusView;
    private Spinner suiteSpinner;
    private Bitmap lcdBitmap;
    private boolean flipOpen = true;
    private boolean pausedBySystem;
    private int[] lastFrame;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        z230Root = new File(getFilesDir(), "z230");
        for (String d : new String[]{"factoryfs", "rsrc", "efs", "efs/java",
                "efs/camera", "efs/voice", "sdcard", "sdcard/Photos",
                "sdcard/Videos", "sdcard/Music"})
            new File(z230Root, d).mkdirs();

        host = new AndroidHostBridge(this, z230Root, this);
        // HLE shim bridges: guest audio/camera/video cross to Android APIs
        // through these (via the JNI backend when libz230cl is present,
        // directly from the shell buttons below when it is not).
        audioBridge = new AudioBridge(this, z230Root, this::onBridgeEvent);
        audioBridge.setFrameListener((frame, w, h) -> onBridgeFrame(frame));
        cameraBridge = new CameraBridge(this, z230Root, new CameraBridge.Listener() {
            @Override public void onFrame(short[] frame, int w, int h) {
                onBridgeFrame(frame);
            }
            @Override public void onEvent(int type, int code, String path) {
                onBridgeEvent(type, code, path);
            }
        });
        if (NATIVE_LOADED)
            nativeInit(z230Root.getAbsolutePath(), audioBridge, cameraBridge);
        manager = new MidletManager(host);
        dexLoader = new MidletDexLoader(this, z230Root);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFF202028);

        statusView = new TextView(this);
        statusView.setTextColor(Color.WHITE);
        statusView.setTextSize(13);
        statusView.setPadding(12, 8, 12, 8);
        col.addView(statusView);

        lcdBitmap = Bitmap.createBitmap(176, 220, Bitmap.Config.ARGB_8888);
        lcdBitmap.eraseColor(0xFF102040);
        lcdView = new ImageView(this);
        lcdView.setImageBitmap(lcdBitmap);
        lcdView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        lcdView.setAdjustViewBounds(true);
        lcdView.setBackgroundColor(Color.BLACK);
        col.addView(lcdView, new LinearLayout.LayoutParams(-1, 0, 3));

        LinearLayout suiteRow = new LinearLayout(this);
        suiteSpinner = new Spinner(this);
        suiteRow.addView(suiteSpinner, new LinearLayout.LayoutParams(0, -2, 2));
        Button refresh = new Button(this);
        refresh.setText("Aggiorna");
        refresh.setOnClickListener(v -> refreshSuites());
        suiteRow.addView(refresh, new LinearLayout.LayoutParams(0, -2, 1));
        Button launch = new Button(this);
        launch.setText("Avvia");
        launch.setOnClickListener(v -> launchSelected());
        suiteRow.addView(launch, new LinearLayout.LayoutParams(0, -2, 1));
        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(v -> stopMidlet());
        suiteRow.addView(stop, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(suiteRow);

        LinearLayout cameraRow = new LinearLayout(this);
        Button cameraToggle = new Button(this);
        cameraToggle.setText("Camera: anteprima");
        cameraToggle.setOnClickListener(v -> toggleCameraPreview());
        cameraRow.addView(cameraToggle, new LinearLayout.LayoutParams(0, -2, 1));
        Button capture = new Button(this);
        capture.setText("Foto");
        capture.setOnClickListener(v -> capturePhoto());
        cameraRow.addView(capture, new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(cameraRow);

        // Simulated Z230 keypad: label -> key. Touch down/up = press/release.
        Object[][][] rows = {
                {{"Soft L", KeyMap.Key.SOFT_LEFT}, {"▲", KeyMap.Key.UP}, {"Soft R", KeyMap.Key.SOFT_RIGHT}},
                {{"◀", KeyMap.Key.LEFT}, {"OK", KeyMap.Key.OK}, {"▶", KeyMap.Key.RIGHT}},
                {{"Call", KeyMap.Key.CALL}, {"▼", KeyMap.Key.DOWN}, {"End", KeyMap.Key.END}},
                {{"1", KeyMap.Key.NUM1}, {"2", KeyMap.Key.NUM2}, {"3", KeyMap.Key.NUM3}},
                {{"4", KeyMap.Key.NUM4}, {"5", KeyMap.Key.NUM5}, {"6", KeyMap.Key.NUM6}},
                {{"7", KeyMap.Key.NUM7}, {"8", KeyMap.Key.NUM8}, {"9", KeyMap.Key.NUM9}},
                {{"*", KeyMap.Key.STAR}, {"0", KeyMap.Key.NUM0}, {"#", KeyMap.Key.POUND}},
                {{"Vol-", KeyMap.Key.VOLUME_DOWN}, {"C", KeyMap.Key.CLEAR}, {"Vol+", KeyMap.Key.VOLUME_UP}},
        };
        for (Object[][] row : rows) {
            LinearLayout r = new LinearLayout(this);
            for (Object[] pair : row) {
                Button btn = new Button(this);
                btn.setText((String) pair[0]);
                final KeyMap.Key key = (KeyMap.Key) pair[1];
                btn.setOnTouchListener((v, ev) -> {
                    if (ev.getAction() == MotionEvent.ACTION_DOWN) keyEvent(key, true);
                    else if (ev.getAction() == MotionEvent.ACTION_UP
                            || ev.getAction() == MotionEvent.ACTION_CANCEL) keyEvent(key, false);
                    return false;   // keep button press visuals
                });
                r.addView(btn, new LinearLayout.LayoutParams(0, -2, 1));
            }
            col.addView(r);
        }
        Button flip = new Button(this);
        flip.setText("Flip: apri/chiudi");
        flip.setOnClickListener(v -> setFlip(!flipOpen));
        col.addView(flip);

        setContentView(col);
        drawIdleScreen();
        refreshSuites();
        status("SGH-Z230 CL — " + (NATIVE_LOADED ? "core nativo OK" : "solo Java/MIDlet")
                + " — JAR in files/z230/sdcard");
    }

    // ------------------------------------------------------------- suites

    /** Scan sdcard JARs + installed suites, merge by suite id. */
    private void refreshSuites() {
        Map<String, MidletSuite> byId = new LinkedHashMap<>();
        try {
            for (MidletSuite s : installer.loadInstalled(dexLoader.efsJavaDir()))
                byId.put(s.id, s);
        } catch (Exception e) {
            Log.w(TAG, "loadInstalled: " + e);
        }
        try {
            for (MidletSuite s : installer.scan(host.sdcardDir())) {
                installer.attachInstalled(s, dexLoader.efsJavaDir());
                byId.putIfAbsent(s.id, s);
            }
        } catch (Exception e) {
            Log.w(TAG, "scan sdcard: " + e);
        }
        suites.clear();
        suites.addAll(byId.values());
        List<String> labels = new ArrayList<>();
        for (MidletSuite s : suites)
            labels.add(s.name + (dexLoader.isConverted(s) ? "  [dex ✓]" : "  [da convertire]"));
        if (labels.isEmpty()) labels.add("(nessuna suite: metti un .jar in files/z230/sdcard)");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        suiteSpinner.setAdapter(adapter);
        status(suites.size() + " suite trovate");
    }

    private void launchSelected() {
        int idx = suiteSpinner.getSelectedItemPosition();
        if (idx < 0 || idx >= suites.size()) {
            status("Nessuna suite selezionata");
            return;
        }
        MidletSuite suite = suites.get(idx);
        if (!dexLoader.isConverted(suite)) {
            // Honest boundary: D8 conversion runs on a host JVM (cl/java
            // DexConverter); there is no java binary on Android to run it here.
            status(suite.name + ": manca classes.dex in efs/java/"
                    + suite.id.substring(0, 8) + "… — converti il JAR con DexConverter (PC)");
            return;
        }
        stopMidlet();
        try {
            ClassLoader loader = dexLoader.createClassLoader(suite);
            manager.start(suite, 0, loader);
            setFlip(true, false);
            status(suite.name + " avviata (" + manager.state() + ")");
        } catch (Throwable t) {
            Log.e(TAG, "launch " + suite.name, t);
            status("Avvio fallito: " + t);
        }
    }

    private void stopMidlet() {
        if (manager.state() == MidletRuntime.State.ACTIVE
                || manager.state() == MidletRuntime.State.PAUSED) {
            manager.destroy(true);
            status("MIDlet fermata");
            drawIdleScreen();
        }
    }

    // ------------------------------------------------------------- input

    private void keyEvent(KeyMap.Key key, boolean down) {
        if (NATIVE_LOADED) nativeKey(key.ordinal(), down);
        if (manager.state() == MidletRuntime.State.ACTIVE)
            manager.keyEvent(KeyMap.toMidp(key), down);
    }

    private void setFlip(boolean open) { setFlip(open, true); }

    private void setFlip(boolean open, boolean notifyManager) {
        flipOpen = open;
        if (NATIVE_LOADED) nativeFlip(open);
        if (notifyManager) manager.flipChanged(open);   // close=pauseApp, open=startApp
        if (open) {
            if (lastFrame != null) presentFrame(lastFrame);
            else drawIdleScreen();
            status("Flip aperto — LCD 176x220");
        } else {
            drawOuterScreen();
            status("Flip chiuso — LCD esterno 96x96, MIDlet in pausa");
        }
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        KeyMap.Key key = mapHardwareKey(keyCode);
        if (key != null) { keyEvent(key, true); return true; }
        return super.onKeyDown(keyCode, event);
    }

    @Override public boolean onKeyUp(int keyCode, KeyEvent event) {
        KeyMap.Key key = mapHardwareKey(keyCode);
        if (key != null) { keyEvent(key, false); return true; }
        return super.onKeyUp(keyCode, event);
    }

    private KeyMap.Key mapHardwareKey(int keyCode) {
        return switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP -> KeyMap.Key.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN -> KeyMap.Key.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT -> KeyMap.Key.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT -> KeyMap.Key.RIGHT;
            case KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> KeyMap.Key.OK;
            case KeyEvent.KEYCODE_BACK -> KeyMap.Key.SOFT_RIGHT;
            case KeyEvent.KEYCODE_DEL -> KeyMap.Key.CLEAR;
            case KeyEvent.KEYCODE_VOLUME_UP -> KeyMap.Key.VOLUME_UP;
            case KeyEvent.KEYCODE_VOLUME_DOWN -> KeyMap.Key.VOLUME_DOWN;
            case KeyEvent.KEYCODE_0 -> KeyMap.Key.NUM0;
            case KeyEvent.KEYCODE_1 -> KeyMap.Key.NUM1;
            case KeyEvent.KEYCODE_2 -> KeyMap.Key.NUM2;
            case KeyEvent.KEYCODE_3 -> KeyMap.Key.NUM3;
            case KeyEvent.KEYCODE_4 -> KeyMap.Key.NUM4;
            case KeyEvent.KEYCODE_5 -> KeyMap.Key.NUM5;
            case KeyEvent.KEYCODE_6 -> KeyMap.Key.NUM6;
            case KeyEvent.KEYCODE_7 -> KeyMap.Key.NUM7;
            case KeyEvent.KEYCODE_8 -> KeyMap.Key.NUM8;
            case KeyEvent.KEYCODE_9 -> KeyMap.Key.NUM9;
            case KeyEvent.KEYCODE_STAR -> KeyMap.Key.STAR;
            case KeyEvent.KEYCODE_POUND -> KeyMap.Key.POUND;
            default -> null;
        };
    }

    // ------------------------------------------------------------- LCD

    @Override public void presentFrame(int[] argb176x220) {
        lastFrame = argb176x220;
        if (!flipOpen) return;               // outer LCD is showing
        runOnUiThread(() -> {
            lcdBitmap.setPixels(argb176x220, 0, 176, 0, 0, 176, 220);
            lcdView.invalidate();
        });
    }

    @Override public void flashBacklight(int millis) {
        runOnUiThread(() -> {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            float before = lp.screenBrightness;
            lp.screenBrightness = 1.0f;
            getWindow().setAttributes(lp);
            lcdView.postDelayed(() -> {
                WindowManager.LayoutParams p = getWindow().getAttributes();
                p.screenBrightness = before;
                getWindow().setAttributes(p);
            }, Math.max(1, millis));
        });
    }

    @Override public void status(String message) {
        runOnUiThread(() -> statusView.setText(message));
    }

    private void drawIdleScreen() {
        Canvas c = new Canvas(lcdBitmap);
        c.drawColor(0xFF102040);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(20);
        c.drawText("SGH-Z230", 88, 90, p);
        p.setTextSize(13);
        c.drawText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(new Date()), 88, 120, p);
        c.drawText("176x220", 88, 145, p);
        lcdView.invalidate();
    }

    private void drawOuterScreen() {
        Canvas c = new Canvas(lcdBitmap);
        c.drawColor(Color.BLACK);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF66CCFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(22);
        // 96x96 outer LCD centred in the 176x220 bitmap
        c.drawText(new SimpleDateFormat("HH:mm", Locale.ITALY).format(new Date()), 88, 105, p);
        p.setTextSize(11);
        c.drawText("SGH-Z230", 88, 130, p);
        lcdView.invalidate();
    }

    // ------------------------------------------------- HLE shim bridges

    /** Async event from AudioBridge/CameraBridge -> shim event queue. */
    private void onBridgeEvent(int type, int code, String guestPath) {
        if (NATIVE_LOADED) nativeBridgeEvent(type, code, guestPath);
        else onShimEvent(type, code, 0, guestPath, "", "");
    }

    /** Preview/video frame (176x220 RGB565) -> shim framebuffer -> LCD. */
    private void onBridgeFrame(short[] rgb565) {
        if (NATIVE_LOADED) nativeCameraFrame(rgb565);
        else presentRgb565(rgb565, 0, 176, 220);
    }

    private boolean ensureCameraPermissions() {
        boolean camera = checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
        if (camera && mic) return true;
        requestPermissions(new String[]{Manifest.permission.CAMERA,
                Manifest.permission.RECORD_AUDIO}, 230);
        status("Permessi camera/microfono richiesti");
        return false;
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 230)
            status("Permessi: riprova Camera/Foto");
    }

    private void toggleCameraPreview() {
        if (cameraPreviewOn) {
            int rc = NATIVE_LOADED ? nativeCameraPreview(false)
                    : cameraBridge.stopPreview();
            cameraPreviewOn = false;
            status("Camera anteprima fermata (" + rc + ")");
            drawIdleScreen();
            return;
        }
        if (!ensureCameraPermissions()) return;
        int rc = NATIVE_LOADED ? nativeCameraPreview(true)
                : cameraBridge.startPreview(CameraBridge.FACING_BACK, 15);
        cameraPreviewOn = rc == 0;
        status(cameraPreviewOn ? "Camera anteprima 176x220…"
                : "Camera non avviata (" + rc + ")");
    }

    private void capturePhoto() {
        if (!ensureCameraPermissions()) return;
        String name = "IMG_" + new SimpleDateFormat("yyyyMMdd_HHmmss",
                Locale.ITALY).format(new Date()) + ".jpg";
        String guestPath = "sdcard:/Photos/" + name;
        int rc = NATIVE_LOADED ? nativeCameraCapture(guestPath)
                : cameraBridge.capture(guestPath, 1280, 1024, 85);
        status(rc == 0 ? "Foto in corso → " + guestPath
                : "Foto non avviata (" + rc + ")");
    }

    // Called from the JNI shim backend (any thread).

    /** Present an RGB565 frame from the shim (display 0=main, 1=outer). */
    public void presentRgb565(short[] pixels, int display, int w, int h) {
        int[] argb = new int[w * h];
        for (int i = 0; i < pixels.length && i < argb.length; i++) {
            int px = pixels[i] & 0xffff;
            int r = (px >> 11) & 0x1f, g = (px >> 5) & 0x3f, b = px & 0x1f;
            argb[i] = 0xff000000 | ((r << 3 | r >> 2) << 16)
                    | ((g << 2 | g >> 4) << 8) | (b << 3 | b >> 2);
        }
        if (display == 0 && w == 176 && h == 220) {
            presentFrame(argb);
        } else if (display == 1 && w == 96 && h == 96 && !flipOpen) {
            runOnUiThread(() -> {
                lcdBitmap.setPixels(argb, 0, 96, 40, 62, 96, 96);
                lcdView.invalidate();
            });
        }
    }

    public void setBacklightLevel(int level0_100) {
        runOnUiThread(() -> {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = Math.max(0.01f, level0_100 / 100f);
            getWindow().setAttributes(lp);
        });
    }

    public void vibrateMs(int millis) { host.vibrate(millis); }

    /** Shim event notification (guest-visible events also queue natively). */
    public void onShimEvent(int type, int code, int value, String path,
                            String address, String text) {
        Log.i(TAG, "shim event type=" + type + " code=" + code
                + " path=" + path + " addr=" + address);
        switch (type) {
            case 5 -> status("Registrazione salvata: " + path);
            case 7 -> status("Foto salvata: " + path);
            case 8 -> status("Errore camera (" + code + ")");
            case 9 -> status("Video salvato: " + path);
            case 10 -> status("Video finito: " + path);
            case 11 -> status("Errore video (" + code + ")");
            case 12 -> status("SMS (modem finto) da " + address + ": " + text);
            case 13 -> status("Chiamata (modem finto) stato " + code
                    + " " + address);
            default -> { /* keys/flip/audio: log only */ }
        }
    }

    /** Fake modem SMS sink: shown/logged, never sent for real. */
    public void fakeModemSms(String address, String text) {
        host.sendSms(address, text);
    }

    /** {percent, charging} for the shim battery query. */
    public int[] batteryInfo() {
        Intent intent = registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (intent == null) return new int[]{100, 0};
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int statusCode = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int percent = level >= 0 && scale > 0 ? level * 100 / scale : 100;
        int charging = statusCode == BatteryManager.BATTERY_STATUS_CHARGING
                || statusCode == BatteryManager.BATTERY_STATUS_FULL ? 1 : 0;
        return new int[]{percent, charging};
    }

    // ------------------------------------------------------------- lifecycle

    @Override protected void onPause() {
        super.onPause();
        if (manager.state() == MidletRuntime.State.ACTIVE) {
            manager.pause();
            pausedBySystem = true;
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (pausedBySystem && flipOpen
                && manager.state() == MidletRuntime.State.PAUSED) {
            manager.resume();
        }
        pausedBySystem = false;
    }

    @Override protected void onDestroy() {
        manager.destroy(true);
        if (NATIVE_LOADED) nativeShutdown();
        if (cameraBridge != null) cameraBridge.close();
        if (audioBridge != null) audioBridge.close();
        host.close();
        super.onDestroy();
    }
}
