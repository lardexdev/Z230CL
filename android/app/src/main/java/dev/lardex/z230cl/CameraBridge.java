package dev.lardex.z230cl;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureFailure;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.util.Range;
import android.util.Size;
import android.view.Surface;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Android camera side of the HLE shim (shim/z230_shim.h), via Camera2.
 * Called from the JNI backend on behalf of guest code; also usable
 * directly by the shell. All methods return ZshResult codes.
 *
 *   preview  -> ImageReader YUV_420_888, converted/rotated/cropped to
 *               176x220 RGB565 and delivered to Listener.onFrame
 *               (JNI copies it into the shim framebuffer and presents)
 *   capture  -> ImageReader JPEG, written to the guest path under
 *               files/z230/{efs,sdcard}; EV_CAMERA_CAPTURED on success
 *   video    -> MediaRecorder surface added to the capture session
 *               (H.263/MPEG-4/H.264 in 3GP/MP4, AMR-NB/AAC audio);
 *               needs CAMERA + RECORD_AUDIO
 *
 * Preview/capture/record are asynchronous: start calls return OK once
 * the request is accepted, failures arrive as EV_CAMERA_ERROR /
 * EV_VIDEO_ERROR events (the C shim clears its previewing state then).
 * Orientation assumes a portrait-held phone: frames are rotated by the
 * sensor orientation. Capture size: the JPEG reader is sized to the
 * supported size closest to the request (default ~1280x1024, the Z230's
 * 1.3 MP class); changing size reconfigures the session.
 */
public final class CameraBridge {
    private static final String TAG = "Z230Camera";

    // ZshResult / ZshEventType / enums, mirroring shim/z230_shim.h
    static final int OK = 0, EINVAL = -1, EBUSY = -3, EPERM = -4, EIO = -5,
            ESTATE = -7;
    static final int EV_CAMERA_CAPTURED = 7, EV_CAMERA_ERROR = 8,
            EV_VIDEO_ERROR = 11;
    static final int FACING_BACK = 0, FACING_FRONT = 1;
    static final int FLASH_OFF = 0, FLASH_AUTO = 1, FLASH_ON = 2,
            FLASH_TORCH = 3;
    static final int VIDEO_H263 = 0, VIDEO_MPEG4 = 1, VIDEO_H264 = 2;

    public interface Listener {
        /** One preview frame, 176x220 RGB565. Called on the camera thread. */
        void onFrame(short[] rgb565, int w, int h);
        void onEvent(int eventType, int code, String guestPath);
    }

    private final Context context;
    private final File z230Root;
    private final Listener listener;

    private HandlerThread thread;
    private Handler handler;
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader previewReader;
    private ImageReader jpegReader;
    private Size previewSize = new Size(640, 480);
    private Size jpegSize = new Size(1280, 960);
    private Size[] jpegSizes;  // supported JPEG sizes, from openCamera
    private int sensorOrientation = 90;
    private int facing = FACING_BACK;
    private int fps = 15;
    private int flashMode = FLASH_OFF;
    private int zoomX100 = 100;          // digital zoom, 100 = 1.00x
    private Rect activeArray;            // SENSOR_INFO_ACTIVE_ARRAY_SIZE
    private float maxZoom = 1f;          // SCALER_AVAILABLE_MAX_DIGITAL_ZOOM
    private boolean opening;
    private Runnable pendingAfterConfigure;

    private MediaRecorder recorder;
    private boolean recording;
    private String recordGuestPath;

    private String captureGuestPath;
    private int captureQuality = 85;

    public CameraBridge(Context context, File z230Root, Listener listener) {
        this.context = context.getApplicationContext();
        this.z230Root = z230Root;
        this.listener = listener;
    }

    private void event(int type, int code, String path) {
        if (listener != null) listener.onEvent(type, code, path);
    }

    private boolean hasPermission(String permission) {
        return context.checkSelfPermission(permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    private synchronized Handler ensureThread() {
        if (thread == null) {
            thread = new HandlerThread("z230-camera");
            thread.start();
            handler = new Handler(thread.getLooper());
        }
        return handler;
    }

    // ------------------------------------------------------------ preview

    public synchronized int startPreview(int facing, int fps) {
        if (!hasPermission(Manifest.permission.CAMERA)) {
            event(EV_CAMERA_ERROR, EPERM, null);
            return EPERM;
        }
        this.facing = facing;
        this.fps = Math.max(1, Math.min(60, fps));
        if (device != null) return OK;      // already open
        if (opening) return OK;             // open in flight
        opening = true;
        Handler h = ensureThread();
        h.post(this::openCamera);
        return OK;
    }

    private void openCamera() {
        try {
            CameraManager cm = (CameraManager) context.getSystemService(
                    Context.CAMERA_SERVICE);
            if (cm == null) throw new CameraAccessException(
                    CameraAccessException.CAMERA_ERROR, "no CameraManager");
            String chosenId = null;
            CameraCharacteristics chosenChars = null;
            int wantFacing = facing == FACING_FRONT
                    ? CameraCharacteristics.LENS_FACING_FRONT
                    : CameraCharacteristics.LENS_FACING_BACK;
            for (String id : cm.getCameraIdList()) {
                CameraCharacteristics chars = cm.getCameraCharacteristics(id);
                Integer f = chars.get(CameraCharacteristics.LENS_FACING);
                if (chosenId == null || (f != null && f == wantFacing)) {
                    chosenId = id;
                    chosenChars = chars;
                    if (f != null && f == wantFacing) break;
                }
            }
            if (chosenId == null) throw new CameraAccessException(
                    CameraAccessException.CAMERA_ERROR, "no camera");
            activeArray = chosenChars.get(
                    CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            Float mz = chosenChars.get(
                    CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            maxZoom = mz != null && mz > 1f ? mz : 1f;
            Integer orient = chosenChars.get(
                    CameraCharacteristics.SENSOR_ORIENTATION);
            sensorOrientation = orient != null ? orient : 90;
            StreamConfigurationMap map = chosenChars.get(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map != null) {
                previewSize = chooseSize(
                        map.getOutputSizes(ImageFormat.YUV_420_888),
                        640, 480);
                jpegSizes = map.getOutputSizes(ImageFormat.JPEG);
                jpegSize = chooseSize(jpegSizes, 1280, 1024);
            }
            cm.openCamera(chosenId, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice cam) {
                    synchronized (CameraBridge.this) {
                        device = cam;
                        opening = false;
                    }
                    createReadersAndConfigure(null);
                }

                @Override public void onDisconnected(CameraDevice cam) {
                    cam.close();
                    synchronized (CameraBridge.this) {
                        if (device == cam) device = null;
                        opening = false;
                    }
                    event(EV_CAMERA_ERROR, EIO, null);
                }

                @Override public void onError(CameraDevice cam, int error) {
                    cam.close();
                    synchronized (CameraBridge.this) {
                        if (device == cam) device = null;
                        opening = false;
                    }
                    Log.w(TAG, "camera error " + error);
                    event(EV_CAMERA_ERROR, EIO, null);
                }
            }, handler);
        } catch (Exception e) {
            Log.w(TAG, "openCamera: " + e);
            synchronized (this) { opening = false; }
            event(EV_CAMERA_ERROR,
                    e instanceof SecurityException ? EPERM : EIO, null);
        }
    }

    private static Size chooseSize(Size[] sizes, int wantW, int wantH) {
        if (sizes == null || sizes.length == 0) return new Size(wantW, wantH);
        Size best = sizes[0];
        long bestScore = Long.MAX_VALUE;
        for (Size s : sizes) {
            long score = Math.abs((long) s.getWidth() * s.getHeight()
                    - (long) wantW * wantH);
            if (score < bestScore) {
                bestScore = score;
                best = s;
            }
        }
        return best;
    }

    private void createReadersAndConfigure(Runnable afterConfigure) {
        synchronized (this) {
            if (previewReader == null) {
                previewReader = ImageReader.newInstance(previewSize.getWidth(),
                        previewSize.getHeight(), ImageFormat.YUV_420_888, 2);
                previewReader.setOnImageAvailableListener(reader -> {
                    Image image = reader.acquireLatestImage();
                    if (image == null) return;
                    try {
                        short[] frame = Yuv565.convert(image,
                                sensorOrientation, 176, 220);
                        if (listener != null) listener.onFrame(frame, 176, 220);
                    } finally {
                        image.close();
                    }
                }, handler);
            }
            if (jpegReader == null) {
                jpegReader = ImageReader.newInstance(jpegSize.getWidth(),
                        jpegSize.getHeight(), ImageFormat.JPEG, 1);
                jpegReader.setOnImageAvailableListener(reader -> {
                    Image image = reader.acquireLatestImage();
                    if (image == null) return;
                    try {
                        ByteBuffer buf = image.getPlanes()[0].getBuffer();
                        byte[] jpeg = new byte[buf.remaining()];
                        buf.get(jpeg);
                        String guestPath;
                        synchronized (CameraBridge.this) {
                            guestPath = captureGuestPath;
                        }
                        File out = GuestPaths.resolve(z230Root, guestPath, true);
                        if (out == null) {
                            event(EV_CAMERA_ERROR, EINVAL, guestPath);
                            return;
                        }
                        if (out.getParentFile() != null)
                            out.getParentFile().mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            fos.write(jpeg);
                        }
                        event(EV_CAMERA_CAPTURED, OK, guestPath);
                    } catch (IOException e) {
                        Log.w(TAG, "save JPEG: " + e);
                        event(EV_CAMERA_ERROR, EIO, captureGuestPath);
                    } finally {
                        image.close();
                    }
                }, handler);
            }
        }
        configureSession(afterConfigure);
    }

    private void configureSession(Runnable afterConfigure) {
        CameraDevice cam;
        List<Surface> surfaces = new ArrayList<>();
        synchronized (this) {
            cam = device;
            if (cam == null) return;
            if (previewReader != null) surfaces.add(previewReader.getSurface());
            if (jpegReader != null) surfaces.add(jpegReader.getSurface());
            if (recording && recorder != null)
                surfaces.add(recorder.getSurface());
            if (session != null) {
                session.close();
                session = null;
            }
            pendingAfterConfigure = afterConfigure;
        }
        try {
            cam.createCaptureSession(surfaces,
                    new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(
                                CameraCaptureSession s) {
                            Runnable pending;
                            synchronized (CameraBridge.this) {
                                session = s;
                                pending = pendingAfterConfigure;
                                pendingAfterConfigure = null;
                            }
                            startRepeating();
                            if (pending != null) pending.run();
                        }

                        @Override public void onConfigureFailed(
                                CameraCaptureSession s) {
                            Log.w(TAG, "session configure failed");
                            event(EV_CAMERA_ERROR, EIO, null);
                        }
                    }, handler);
        } catch (CameraAccessException e) {
            Log.w(TAG, "createCaptureSession: " + e);
            event(EV_CAMERA_ERROR, EIO, null);
        }
    }

    private void startRepeating() {
        CameraDevice cam;
        CameraCaptureSession s;
        synchronized (this) {
            cam = device;
            s = session;
        }
        if (cam == null || s == null || previewReader == null) return;
        try {
            CaptureRequest.Builder b = cam.createCaptureRequest(
                    recording ? CameraDevice.TEMPLATE_RECORD
                            : CameraDevice.TEMPLATE_PREVIEW);
            b.addTarget(previewReader.getSurface());
            if (recording && recorder != null)
                b.addTarget(recorder.getSurface());
            b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    new Range<>(Math.min(fps, 15), fps));
            applyFlash(b);
            applyZoom(b);
            s.setRepeatingRequest(b.build(), null, handler);
        } catch (CameraAccessException e) {
            Log.w(TAG, "setRepeatingRequest: " + e);
        }
    }

    private void applyFlash(CaptureRequest.Builder b) {
        switch (flashMode) {
            case FLASH_AUTO:
                b.set(CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
                b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
                break;
            case FLASH_ON:
                b.set(CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH);
                b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
                break;
            case FLASH_TORCH:
                b.set(CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_ON);
                b.set(CaptureRequest.FLASH_MODE,
                        CaptureRequest.FLASH_MODE_TORCH);
                break;
            default:
                b.set(CaptureRequest.CONTROL_AE_MODE,
                        CaptureRequest.CONTROL_AE_MODE_ON);
                b.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
                break;
        }
    }

    public synchronized int stopPreview() {
        if (recording) return EBUSY;
        closeCameraLocked();
        return OK;
    }

    private void closeCameraLocked() {
        if (session != null) { session.close(); session = null; }
        if (device != null) { device.close(); device = null; }
        if (previewReader != null) { previewReader.close(); previewReader = null; }
        if (jpegReader != null) { jpegReader.close(); jpegReader = null; }
        opening = false;
    }

    // ------------------------------------------------------------ capture

    public synchronized int capture(String guestPath, int width, int height,
                                    int jpegQuality) {
        if (!hasPermission(Manifest.permission.CAMERA)) {
            event(EV_CAMERA_ERROR, EPERM, guestPath);
            return EPERM;
        }
        if (GuestPaths.resolve(z230Root, guestPath, true) == null)
            return EINVAL;
        captureGuestPath = guestPath;
        captureQuality = jpegQuality <= 0 ? 85 : Math.min(100, jpegQuality);
        Runnable shoot = this::doCapture;
        if (device == null) {
            // Open the camera first; shoot once the session is configured.
            int rc = startPreview(facing, fps);
            if (rc != OK) return rc;
            // Chain after configure: poll via handler until session exists.
            Handler h = ensureThread();
            h.post(new Runnable() {
                int tries;
                @Override public void run() {
                    synchronized (CameraBridge.this) {
                        if (session != null) {
                            doCapture();
                            return;
                        }
                    }
                    if (++tries < 100) h.postDelayed(this, 100);
                    else event(EV_CAMERA_ERROR, EIO, guestPath);
                }
            });
            return OK;
        }
        if (width > 0 && height > 0 && jpegSizes != null
                && !chooseSize(jpegSizes, width, height).equals(jpegSize)) {
            // Resize the JPEG reader to the supported size closest to
            // the request and reconfigure; shoot afterwards.
            jpegSize = chooseSize(jpegSizes, width, height);
            if (jpegReader != null) { jpegReader.close(); jpegReader = null; }
            createReadersAndConfigure(shoot);
            return OK;
        }
        doCapture();
        return OK;
    }

    private void doCapture() {
        CameraDevice cam;
        CameraCaptureSession s;
        synchronized (this) {
            cam = device;
            s = session;
        }
        if (cam == null || s == null || jpegReader == null) {
            event(EV_CAMERA_ERROR, ESTATE, captureGuestPath);
            return;
        }
        try {
            CaptureRequest.Builder b = cam.createCaptureRequest(
                    CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(jpegReader.getSurface());
            b.set(CaptureRequest.JPEG_QUALITY, (byte) captureQuality);
            b.set(CaptureRequest.JPEG_ORIENTATION, sensorOrientation);
            applyFlash(b);
            applyZoom(b);
            s.capture(b.build(), new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureFailed(
                        CameraCaptureSession session, CaptureRequest request,
                        CaptureFailure failure) {
                    event(EV_CAMERA_ERROR, EIO, captureGuestPath);
                }

                @Override public void onCaptureCompleted(
                        CameraCaptureSession session, CaptureRequest request,
                        TotalCaptureResult result) {
                    // JPEG itself arrives via the ImageReader listener.
                }
            }, handler);
        } catch (CameraAccessException e) {
            Log.w(TAG, "capture: " + e);
            event(EV_CAMERA_ERROR, EIO, captureGuestPath);
        }
    }

    /** Digital zoom x100 (100..800), clamped to the sensor maximum.
     * Applies to the repeating preview/record request and stills. */
    public synchronized int setZoom(int zoomX100) {
        if (zoomX100 < 100 || zoomX100 > 800) return EINVAL;
        this.zoomX100 = zoomX100;
        if (session != null) startRepeating();
        return OK;
    }

    public synchronized int getZoom() { return zoomX100; }

    private void applyZoom(CaptureRequest.Builder b) {
        Rect aa;
        int z;
        float mz;
        synchronized (this) { aa = activeArray; z = zoomX100; mz = maxZoom; }
        if (aa == null || z <= 100) return;
        float zoom = Math.min(z / 100f, mz);
        if (zoom <= 1f) return;
        int cropW = Math.max(1, (int) (aa.width() / zoom));
        int cropH = Math.max(1, (int) (aa.height() / zoom));
        int left = aa.left + (aa.width() - cropW) / 2;
        int top = aa.top + (aa.height() - cropH) / 2;
        b.set(CaptureRequest.SCALER_CROP_REGION,
                new Rect(left, top, left + cropW, top + cropH));
    }

    public synchronized int setFlash(int mode) {
        flashMode = mode;
        if (session != null) startRepeating();
        return OK;
    }

    // -------------------------------------------------------- video record

    public synchronized int startVideoRecord(String guestPath, int width,
                                             int height, int fps,
                                             int bitrateBps, int codec) {
        if (recording) return EBUSY;
        if (!hasPermission(Manifest.permission.CAMERA)
                || !hasPermission(Manifest.permission.RECORD_AUDIO)) {
            event(EV_VIDEO_ERROR, EPERM, guestPath);
            return EPERM;
        }
        File out = GuestPaths.resolve(z230Root, guestPath, true);
        if (out == null) return EINVAL;
        if (out.getParentFile() != null) out.getParentFile().mkdirs();
        this.fps = Math.max(1, Math.min(60, fps));
        recordGuestPath = guestPath;
        try {
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            boolean threeGp = guestPath.toLowerCase().endsWith(".3gp");
            recorder.setOutputFormat(threeGp
                    ? MediaRecorder.OutputFormat.THREE_GPP
                    : MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(switch (codec) {
                case VIDEO_H263 -> MediaRecorder.VideoEncoder.H263;
                case VIDEO_MPEG4 -> MediaRecorder.VideoEncoder.MPEG_4_SP;
                default -> MediaRecorder.VideoEncoder.H264;
            });
            recorder.setAudioEncoder(threeGp
                    ? MediaRecorder.AudioEncoder.AMR_NB
                    : MediaRecorder.AudioEncoder.AAC);
            recorder.setVideoSize(Math.max(176, width & ~1),
                    Math.max(144, height & ~1));
            recorder.setVideoFrameRate(this.fps);
            recorder.setVideoEncodingBitRate(
                    bitrateBps > 0 ? bitrateBps : 512000);
            recorder.setOrientationHint(sensorOrientation);
            recorder.setOutputFile(out.getAbsolutePath());
            recorder.prepare();
        } catch (Exception e) {
            Log.w(TAG, "prepare recorder: " + e);
            releaseRecorderLocked();
            event(EV_VIDEO_ERROR, EIO, guestPath);
            return EIO;
        }
        recording = true;
        Runnable begin = () -> {
            synchronized (CameraBridge.this) {
                if (!recording || recorder == null) return;
                try {
                    recorder.start();
                } catch (Exception e) {
                    Log.w(TAG, "recorder.start: " + e);
                    recording = false;
                    releaseRecorderLocked();
                    event(EV_VIDEO_ERROR, EIO, recordGuestPath);
                }
            }
        };
        if (device == null) {
            int rc = startPreview(facing, this.fps);
            if (rc != OK) {
                recording = false;
                releaseRecorderLocked();
                return rc;
            }
            Handler h = ensureThread();
            h.post(new Runnable() {
                int tries;
                @Override public void run() {
                    synchronized (CameraBridge.this) {
                        if (session != null && recorder != null) {
                            // Session was configured without the recorder
                            // surface; reconfigure including it, then start.
                            configureSession(begin);
                            return;
                        }
                    }
                    if (++tries < 100) h.postDelayed(this, 100);
                    else {
                        synchronized (CameraBridge.this) {
                            recording = false;
                            releaseRecorderLocked();
                        }
                        event(EV_VIDEO_ERROR, EIO, guestPath);
                    }
                }
            });
        } else {
            configureSession(begin);
        }
        return OK;
    }

    public synchronized int stopVideoRecord() {
        if (!recording) return ESTATE;
        recording = false;
        try {
            if (recorder != null) recorder.stop();
        } catch (Exception e) {
            // stop() right after start() can throw; file may be unusable.
            Log.w(TAG, "recorder.stop: " + e);
        }
        releaseRecorderLocked();
        if (device != null) configureSession(null);
        return OK;
    }

    private void releaseRecorderLocked() {
        if (recorder != null) {
            try { recorder.reset(); } catch (Exception ignored) {}
            recorder.release();
            recorder = null;
        }
    }

    public synchronized boolean isRecording() { return recording; }

    public void close() {
        synchronized (this) {
            if (recording) {
                recording = false;
                try {
                    if (recorder != null) recorder.stop();
                } catch (Exception ignored) {}
                releaseRecorderLocked();
            }
            closeCameraLocked();
            if (thread != null) {
                thread.quitSafely();
                thread = null;
                handler = null;
            }
        }
    }
}
