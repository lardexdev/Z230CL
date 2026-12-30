package dev.lardex.z230cl;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Android audio/video-playback side of the HLE shim (shim/z230_shim.h).
 * Called from the JNI backend (android/app/src/main/cpp) on behalf of
 * guest code; also usable directly by the shell. All methods return
 * ZshResult codes mirroring the C header.
 *
 *   PCM streaming   -> AudioTrack (MODE_STREAM)
 *   tone/note       -> synthesized sine, AudioTrack (MODE_STATIC)
 *   file/buffer     -> MediaPlayer; AMR/AAC buffers are decoded with
 *                      MediaExtractor+MediaCodec into an AudioTrack
 *   recording       -> AudioRecord -> WAV file (PCM16), or MediaRecorder
 *                      -> AMR-NB / AAC file; needs RECORD_AUDIO
 *   video playback  -> MediaCodec video track decoded to 176x220 RGB565
 *                      frames (FrameListener -> shim framebuffer) with
 *                      the audio track played by MediaPlayer alongside
 *                      (approximate A/V sync: both start together and
 *                      share pause/seek; no drift correction yet)
 *
 * Async completions/errors are reported through Listener with
 * ZshEventType codes; synchronous stops do not emit events (the C shim
 * posts *_ENDED itself where the contract requires it).
 */
public final class AudioBridge {
    private static final String TAG = "Z230Audio";

    // ZshResult
    static final int OK = 0, EINVAL = -1, ENOTSUP = -2, EBUSY = -3,
            EPERM = -4, EIO = -5, ESTATE = -7, ENOENT = -8;
    // ZshEventType
    static final int EV_AUDIO_ENDED = 3, EV_AUDIO_ERROR = 4,
            EV_RECORD_ENDED = 5, EV_VIDEO_ENDED = 10, EV_VIDEO_ERROR = 11;
    // ZshAudioCodec
    static final int CODEC_PCM16 = 0, CODEC_AMR_NB = 1, CODEC_MP3 = 2,
            CODEC_MIDI = 3, CODEC_WAV = 4, CODEC_AAC = 5, CODEC_MMF = 6;
    // ZshAudioRoute
    static final int ROUTE_EARPIECE = 0, ROUTE_SPEAKER = 1, ROUTE_HEADSET = 2;

    public interface Listener {
        void onEvent(int eventType, int code, String guestPath);
    }

    /** Decoded video frames, 176x220 RGB565, for the shim framebuffer. */
    public interface FrameListener {
        void onFrame(short[] rgb565, int w, int h);
    }

    private final Context context;
    private final File z230Root;
    private final Listener listener;
    private volatile FrameListener frameListener;

    private enum Mode { NONE, PCM, PLAYER, CODEC }
    private Mode mode = Mode.NONE;
    private AudioTrack pcmTrack;
    private AudioTrack toneTrack;
    private MediaPlayer player;
    private int playerLoopsLeft;
    private String playerGuestPath;
    private volatile boolean codecStop;
    private volatile boolean codecPaused;
    private Thread codecThread;

    private AudioRecord recorder;
    private MediaRecorder mediaRecorder;
    private Thread recordThread;
    private volatile boolean recordStop;
    private String recordGuestPath;

    private volatile boolean videoStop;
    private volatile boolean videoPaused;
    private volatile int videoSeekRequestMs = -1;
    private Thread videoThread;
    private MediaPlayer videoAudioPlayer;
    private volatile int videoPositionMs;
    private volatile int videoDurationMs = -1;
    private String videoGuestPath;

    public AudioBridge(Context context, File z230Root, Listener listener) {
        this.context = context.getApplicationContext();
        this.z230Root = z230Root;
        this.listener = listener;
    }

    public void setFrameListener(FrameListener l) { frameListener = l; }

    private void event(int type, int code, String path) {
        if (listener != null) listener.onEvent(type, code, path);
    }

    private boolean hasRecordPermission() {
        return context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    // ------------------------------------------------------------ PCM out

    public synchronized int playPcmStart(int sampleRate, int channels, int route) {
        stopPlaybackLocked();
        try {
            int channelMask = channels == 2
                    ? AudioFormat.CHANNEL_OUT_STEREO
                    : AudioFormat.CHANNEL_OUT_MONO;
            int minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) return EIO;
            pcmTrack = new AudioTrack.Builder()
                    .setAudioAttributes(attributesForRoute(route))
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(channelMask)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuf, sampleRate * channels))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            pcmTrack.play();
            mode = Mode.PCM;
            return OK;
        } catch (Exception e) {
            Log.w(TAG, "playPcmStart: " + e);
            return EIO;
        }
    }

    /** Blocking write of interleaved s16 samples (guest thread). */
    public int playPcmWrite(short[] samples) {
        AudioTrack track;
        synchronized (this) { track = mode == Mode.PCM ? pcmTrack : null; }
        if (track == null || samples == null || samples.length == 0)
            return ESTATE;
        int written = track.write(samples, 0, samples.length);
        return written < 0 ? EIO : OK;
    }

    private static AudioAttributes attributesForRoute(int route) {
        AudioAttributes.Builder b = new AudioAttributes.Builder();
        if (route == ROUTE_EARPIECE) {
            b.setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
             .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
        } else {
            b.setUsage(AudioAttributes.USAGE_MEDIA)
             .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC);
        }
        return b.build();
    }

    // ------------------------------------------------- file/buffer playback

    public synchronized int playFile(String guestPath, int loopCount) {
        File f = GuestPaths.resolve(z230Root, guestPath, false);
        if (f == null) return EINVAL;
        if (!f.isFile()) return ENOENT;
        return playFileLocked(f, guestPath, loopCount);
    }

    public synchronized int playBuffer(byte[] data, int codec, int loopCount) {
        if (data == null || data.length == 0) return EINVAL;
        String ext = switch (codec) {
            case CODEC_AMR_NB -> ".amr";
            case CODEC_MP3 -> ".mp3";
            case CODEC_MIDI -> ".mid";
            case CODEC_AAC -> ".aac";
            case CODEC_MMF -> ".mmf";
            default -> ".wav";
        };
        try {
            File tmp = new File(context.getCacheDir(), "z230-shim-audio" + ext);
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(data);
            }
            // AMR/AAC go through MediaCodec (the guest voice-note path);
            // everything else through MediaPlayer.
            if (codec == CODEC_AMR_NB || codec == CODEC_AAC)
                return playEncodedLocked(tmp, null, loopCount);
            return playFileLocked(tmp, null, loopCount);
        } catch (IOException e) {
            Log.w(TAG, "playBuffer: " + e);
            return EIO;
        }
    }

    private int playFileLocked(File f, String guestPath, int loopCount) {
        stopPlaybackLocked();
        try {
            player = new MediaPlayer();
            player.setAudioAttributes(attributesForRoute(ROUTE_SPEAKER));
            player.setDataSource(f.getAbsolutePath());
            playerLoopsLeft = loopCount;
            playerGuestPath = guestPath;
            player.setLooping(loopCount < 0);
            player.setOnCompletionListener(mp -> {
                synchronized (AudioBridge.this) {
                    if (player != mp) return;
                    if (playerLoopsLeft > 1) {
                        playerLoopsLeft--;
                        mp.seekTo(0);
                        mp.start();
                        return;
                    }
                    String path = playerGuestPath;
                    stopPlaybackLocked();
                    event(EV_AUDIO_ENDED, OK, path);
                }
            });
            player.setOnErrorListener((mp, what, extra) -> {
                synchronized (AudioBridge.this) {
                    if (player == mp) {
                        String path = playerGuestPath;
                        stopPlaybackLocked();
                        event(EV_AUDIO_ERROR, EIO, path);
                    }
                }
                return true;
            });
            player.prepare();
            player.start();
            mode = Mode.PLAYER;
            return OK;
        } catch (Exception e) {
            Log.w(TAG, "playFile " + f + ": " + e);
            stopPlaybackLocked();
            return EIO;
        }
    }

    /** MediaExtractor + MediaCodec decode to AudioTrack (AMR/AAC/...). */
    private int playEncodedLocked(File f, String guestPath, int loopCount) {
        stopPlaybackLocked();
        codecStop = false;
        codecPaused = false;
        mode = Mode.CODEC;
        codecThread = new Thread(() -> decodeAudioLoop(f, guestPath, loopCount),
                "z230-codec-audio");
        codecThread.setDaemon(true);
        codecThread.start();
        return OK;
    }

    private void decodeAudioLoop(File f, String guestPath, int loopCount) {
        int loops = loopCount;
        while (!codecStop && loops != 0) {
            if (loops > 0) loops--;
            if (!decodeAudioOnce(f)) {
                if (!codecStop) event(EV_AUDIO_ERROR, EIO, guestPath);
                break;
            }
            if (loopCount < 0) loops = -1;
        }
        synchronized (this) {
            if (mode == Mode.CODEC) mode = Mode.NONE;
        }
        if (!codecStop) event(EV_AUDIO_ENDED, OK, guestPath);
    }

    private boolean decodeAudioOnce(File f) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        AudioTrack track = null;
        try {
            extractor.setDataSource(f.getAbsolutePath());
            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    trackIndex = i;
                    format = fmt;
                    break;
                }
            }
            if (trackIndex < 0) return false;
            extractor.selectTrack(trackIndex);
            String mime = format.getString(MediaFormat.KEY_MIME);
            int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE)
                    ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 8000;
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)
                    ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();
            int channelMask = channels == 2
                    ? AudioFormat.CHANNEL_OUT_STEREO
                    : AudioFormat.CHANNEL_OUT_MONO;
            int minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask,
                    AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(attributesForRoute(ROUTE_SPEAKER))
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(channelMask)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuf, 8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            while (!outputDone && !codecStop) {
                while (codecPaused && !codecStop) Thread.sleep(20);
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer in = codec.getInputBuffer(inIndex);
                        int size = extractor.readSampleData(in, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex >= 0) {
                    ByteBuffer out = codec.getOutputBuffer(outIndex);
                    if (info.size > 0 && out != null) {
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        byte[] bytes = new byte[info.size];
                        out.get(bytes);
                        track.write(bytes, 0, bytes.length);
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        outputDone = true;
                }
            }
            return true;
        } catch (Exception e) {
            Log.w(TAG, "decodeAudio " + f + ": " + e);
            return false;
        } finally {
            if (track != null) {
                try { track.stop(); } catch (Exception ignored) {}
                track.release();
            }
            if (codec != null) {
                try { codec.stop(); } catch (Exception ignored) {}
                codec.release();
            }
            extractor.release();
        }
    }

    // ------------------------------------------------------- transport

    public synchronized int pausePlayback() {
        switch (mode) {
            case PCM:
                if (pcmTrack != null) pcmTrack.pause();
                return OK;
            case PLAYER:
                if (player != null && player.isPlaying()) player.pause();
                return OK;
            case CODEC:
                codecPaused = true;
                return OK;
            default:
                return ESTATE;
        }
    }

    public synchronized int resumePlayback() {
        switch (mode) {
            case PCM:
                if (pcmTrack != null) pcmTrack.play();
                return OK;
            case PLAYER:
                if (player != null) player.start();
                return OK;
            case CODEC:
                codecPaused = false;
                return OK;
            default:
                return ESTATE;
        }
    }

    public synchronized int stopPlayback() {
        stopPlaybackLocked();
        return OK;
    }

    private void stopPlaybackLocked() {
        codecStop = true;
        codecPaused = false;
        if (pcmTrack != null) {
            try { pcmTrack.stop(); } catch (Exception ignored) {}
            pcmTrack.release();
            pcmTrack = null;
        }
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            player.release();
            player = null;
        }
        mode = Mode.NONE;
    }

    // ------------------------------------------------------------ tone

    public synchronized int playTone(int freqHz, int durationMs, int volume) {
        final int sampleRate = 22050;
        int frames = Math.max(1, sampleRate * durationMs / 1000);
        double amp = Math.max(0, Math.min(100, volume)) / 100.0 * 0.6;
        short[] pcm = new short[frames];
        for (int i = 0; i < frames; i++) {
            double env = Math.min(1.0,
                    Math.min(i, frames - i) / (sampleRate * 0.005));
            pcm[i] = (short) (Math.sin(2 * Math.PI * freqHz * i / sampleRate)
                    * amp * env * 32767);
        }
        try {
            if (toneTrack != null) {
                try { toneTrack.stop(); } catch (Exception ignored) {}
                toneTrack.release();
            }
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
            return OK;
        } catch (Exception e) {
            Log.w(TAG, "playTone " + freqHz + ": " + e);
            return EIO;
        }
    }

    // ---------------------------------------------------------- volume

    public int setVolume(int route, int volume0_100) {
        AudioManager am = (AudioManager) context.getSystemService(
                Context.AUDIO_SERVICE);
        if (am == null) return EIO;
        int stream = route == ROUTE_EARPIECE
                ? AudioManager.STREAM_VOICE_CALL : AudioManager.STREAM_MUSIC;
        int max = am.getStreamMaxVolume(stream);
        int level = Math.round(Math.max(0, Math.min(100, volume0_100))
                / 100f * max);
        try {
            am.setStreamVolume(stream, level, 0);
        } catch (SecurityException e) {
            // Do-not-disturb policy can block this; track gain still applies.
            Log.w(TAG, "setStreamVolume: " + e);
        }
        synchronized (this) {
            float gain = volume0_100 / 100f;
            if (pcmTrack != null) pcmTrack.setVolume(gain);
            if (player != null) player.setVolume(gain, gain);
        }
        return OK;
    }

    // -------------------------------------------------------- recording

    public synchronized int startRecording(String guestPath, int format,
                                           int sampleRate, int channels) {
        if (recorder != null || mediaRecorder != null) return EBUSY;
        if (!hasRecordPermission()) {
            event(EV_AUDIO_ERROR, EPERM, guestPath);
            return EPERM;
        }
        File out = GuestPaths.resolve(z230Root, guestPath, true);
        if (out == null) return EINVAL;
        if (out.getParentFile() != null) out.getParentFile().mkdirs();
        recordGuestPath = guestPath;
        try {
            if (format == CODEC_AMR_NB || format == CODEC_AAC) {
                mediaRecorder = new MediaRecorder();
                mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                if (format == CODEC_AMR_NB) {
                    mediaRecorder.setOutputFormat(
                            MediaRecorder.OutputFormat.AMR_NB);
                    mediaRecorder.setAudioEncoder(
                            MediaRecorder.AudioEncoder.AMR_NB);
                    mediaRecorder.setAudioSamplingRate(8000);
                    mediaRecorder.setAudioChannels(1);
                } else {
                    mediaRecorder.setOutputFormat(
                            MediaRecorder.OutputFormat.MPEG_4);
                    mediaRecorder.setAudioEncoder(
                            MediaRecorder.AudioEncoder.AAC);
                    mediaRecorder.setAudioSamplingRate(sampleRate);
                    mediaRecorder.setAudioChannels(channels);
                }
                mediaRecorder.setOutputFile(out.getAbsolutePath());
                mediaRecorder.prepare();
                mediaRecorder.start();
                return OK;
            }
            // PCM16 -> WAV via AudioRecord.
            int channelMask = channels == 2
                    ? AudioFormat.CHANNEL_IN_STEREO
                    : AudioFormat.CHANNEL_IN_MONO;
            int minBuf = AudioRecord.getMinBufferSize(sampleRate, channelMask,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) return EIO;
            recorder = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(channelMask)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuf, sampleRate * 2))
                    .build();
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED) {
                recorder.release();
                recorder = null;
                return EIO;
            }
            recordStop = false;
            recorder.startRecording();
            final AudioRecord rec = recorder;
            recordThread = new Thread(
                    () -> recordWavLoop(rec, out, sampleRate, channels),
                    "z230-record");
            recordThread.setDaemon(true);
            recordThread.start();
            return OK;
        } catch (Exception e) {
            Log.w(TAG, "startRecording " + guestPath + ": " + e);
            stopRecordingLocked();
            return EIO;
        }
    }

    private void recordWavLoop(AudioRecord rec, File out, int sampleRate,
                               int channels) {
        long dataBytes = 0;
        try (RandomAccessFile raf = new RandomAccessFile(out, "rw")) {
            raf.setLength(0);
            raf.write(new byte[44]);  // WAV header patched at the end
            byte[] buf = new byte[4096];
            while (!recordStop) {
                int n = rec.read(buf, 0, buf.length);
                if (n > 0) {
                    raf.write(buf, 0, n);
                    dataBytes += n;
                } else if (n < 0) {
                    break;
                }
            }
            raf.seek(0);
            raf.write(wavHeader(sampleRate, channels, dataBytes));
        } catch (IOException e) {
            Log.w(TAG, "recordWav " + out + ": " + e);
            event(EV_AUDIO_ERROR, EIO, recordGuestPath);
        }
    }

    private static byte[] wavHeader(int sampleRate, int channels, long dataBytes) {
        ByteBuffer b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        int byteRate = sampleRate * channels * 2;
        b.put("RIFF".getBytes());
        b.putInt((int) (36 + dataBytes));
        b.put("WAVEfmt ".getBytes());
        b.putInt(16);
        b.putShort((short) 1);              // PCM
        b.putShort((short) channels);
        b.putInt(sampleRate);
        b.putInt(byteRate);
        b.putShort((short) (channels * 2));
        b.putShort((short) 16);
        b.put("data".getBytes());
        b.putInt((int) dataBytes);
        return b.array();
    }

    public synchronized int stopRecording() {
        if (recorder == null && mediaRecorder == null) return ESTATE;
        stopRecordingLocked();
        return OK;
    }

    private void stopRecordingLocked() {
        recordStop = true;
        if (recorder != null) {
            try { recorder.stop(); } catch (Exception ignored) {}
        }
        if (recordThread != null) {
            try { recordThread.join(2000); } catch (InterruptedException ignored) {}
            recordThread = null;
        }
        if (recorder != null) {
            recorder.release();
            recorder = null;
        }
        if (mediaRecorder != null) {
            try { mediaRecorder.stop(); } catch (Exception ignored) {}
            mediaRecorder.release();
            mediaRecorder = null;
        }
    }

    // ---------------------------------------------------- video playback

    public synchronized int startVideoPlayback(String guestPath, int loopCount) {
        File f = GuestPaths.resolve(z230Root, guestPath, false);
        if (f == null) return EINVAL;
        if (!f.isFile()) return ENOENT;
        stopVideoLocked();
        videoStop = false;
        videoPaused = false;
        videoSeekRequestMs = -1;
        videoGuestPath = guestPath;
        videoThread = new Thread(
                () -> decodeVideoLoop(f, guestPath, loopCount), "z230-video");
        videoThread.setDaemon(true);
        videoThread.start();
        return OK;
    }

    private void decodeVideoLoop(File f, String guestPath, int loopCount) {
        int loops = loopCount;
        boolean ok = true;
        while (!videoStop && loops != 0) {
            if (loops > 0) loops--;
            ok = decodeVideoOnce(f);
            if (!ok) break;
            if (loopCount < 0) loops = -1;
        }
        stopVideoAudio();
        if (!videoStop)
            event(ok ? EV_VIDEO_ENDED : EV_VIDEO_ERROR, ok ? OK : EIO, guestPath);
    }

    private boolean decodeVideoOnce(File f) {
        MediaExtractor extractor = new MediaExtractor();
        MediaCodec codec = null;
        try {
            extractor.setDataSource(f.getAbsolutePath());
            int trackIndex = -1;
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat fmt = extractor.getTrackFormat(i);
                String mime = fmt.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("video/")) {
                    trackIndex = i;
                    format = fmt;
                    break;
                }
            }
            if (trackIndex < 0) return false;
            extractor.selectTrack(trackIndex);
            if (format.containsKey(MediaFormat.KEY_DURATION))
                videoDurationMs = (int) (format.getLong(
                        MediaFormat.KEY_DURATION) / 1000);
            String mime = format.getString(MediaFormat.KEY_MIME);
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(format, null, null, 0);
            codec.start();
            startVideoAudio(f);

            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputDone = false, outputDone = false;
            long startWallMs = System.currentTimeMillis();
            long startPtsMs = -1;
            while (!outputDone && !videoStop) {
                int seek = videoSeekRequestMs;
                if (seek >= 0) {
                    videoSeekRequestMs = -1;
                    extractor.seekTo(seek * 1000L,
                            MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                    codec.flush();
                    inputDone = false;
                    startPtsMs = -1;
                    startWallMs = System.currentTimeMillis();
                    synchronized (this) {
                        if (videoAudioPlayer != null)
                            videoAudioPlayer.seekTo(seek);
                    }
                }
                while (videoPaused && !videoStop) Thread.sleep(20);
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer in = codec.getInputBuffer(inIndex);
                        int size = extractor.readSampleData(in, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size,
                                    extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex >= 0) {
                    long ptsMs = info.presentationTimeUs / 1000;
                    videoPositionMs = (int) ptsMs;
                    if (startPtsMs < 0) {
                        startPtsMs = ptsMs;
                        startWallMs = System.currentTimeMillis();
                    }
                    // Pace frames to presentation time.
                    long due = startWallMs + (ptsMs - startPtsMs);
                    long sleep = due - System.currentTimeMillis();
                    if (sleep > 0 && sleep < 1000) Thread.sleep(sleep);
                    if (info.size > 0) {
                        android.media.Image image = codec.getOutputImage(outIndex);
                        if (image != null) {
                            short[] frame = Yuv565.convert(image, 0, 176, 220);
                            image.close();
                            FrameListener fl = frameListener;
                            if (fl != null) fl.onFrame(frame, 176, 220);
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0)
                        outputDone = true;
                }
            }
            return true;
        } catch (Exception e) {
            Log.w(TAG, "decodeVideo " + f + ": " + e);
            return false;
        } finally {
            if (codec != null) {
                try { codec.stop(); } catch (Exception ignored) {}
                codec.release();
            }
            extractor.release();
        }
    }

    private void startVideoAudio(File f) {
        stopVideoAudio();
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(attributesForRoute(ROUTE_SPEAKER));
            mp.setDataSource(f.getAbsolutePath());
            mp.prepare();
            if (videoDurationMs < 0) videoDurationMs = mp.getDuration();
            mp.start();
            synchronized (this) { videoAudioPlayer = mp; }
        } catch (Exception e) {
            // Video-only file (or no audio track): frames still play.
            Log.i(TAG, "video audio track: " + e);
        }
    }

    private void stopVideoAudio() {
        MediaPlayer mp;
        synchronized (this) {
            mp = videoAudioPlayer;
            videoAudioPlayer = null;
        }
        if (mp != null) {
            try { mp.stop(); } catch (Exception ignored) {}
            mp.release();
        }
    }

    public synchronized int pauseVideo() {
        videoPaused = true;
        if (videoAudioPlayer != null && videoAudioPlayer.isPlaying())
            videoAudioPlayer.pause();
        return OK;
    }

    public synchronized int resumeVideo() {
        videoPaused = false;
        if (videoAudioPlayer != null) videoAudioPlayer.start();
        return OK;
    }

    public int stopVideo() {
        synchronized (this) { stopVideoLocked(); }
        return OK;
    }

    private void stopVideoLocked() {
        videoStop = true;
        videoPaused = false;
        stopVideoAudio();
    }

    public int seekVideo(int positionMs) {
        videoSeekRequestMs = Math.max(0, positionMs);
        return OK;
    }

    /** {positionMs, durationMs}; duration -1 if unknown. */
    public int[] videoPosition() {
        return new int[]{videoPositionMs, videoDurationMs};
    }

    public void close() {
        synchronized (this) {
            stopPlaybackLocked();
            stopRecordingLocked();
            stopVideoLocked();
            if (toneTrack != null) {
                try { toneTrack.stop(); } catch (Exception ignored) {}
                toneTrack.release();
                toneTrack = null;
            }
        }
    }
}
