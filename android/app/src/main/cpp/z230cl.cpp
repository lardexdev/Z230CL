// Z230CL native core: HLE shim host backend + JNI bridge.
//
// Guest code (AOT-translated Samsung firmware, once decryption lands)
// calls the C shim API in shim/z230_shim.h. This file implements the
// ZshBackend vtable on Android:
//   display/keypad/flip  -> MainActivity LCD (presentRgb565) / inject
//   audio                -> AudioBridge (AudioTrack/AudioRecord/
//                           MediaCodec/MediaPlayer)
//   camera/video record  -> CameraBridge (Camera2/MediaRecorder)
//   video playback       -> AudioBridge MediaCodec decode -> RGB565 frames
//   filesystem           -> POSIX files under files/z230/{factoryfs,rsrc,
//                           efs,sdcard}
//   telephony            -> fake modem (logged/shown, never a real
//                           call/SMS; no SEND_SMS/CALL_PHONE permission)
// Java bridges report async events/frames back through
// MainActivity.nativeBridgeEvent / nativeCameraFrame, which post into
// the shim event queue. Until guest code exists, the shell drives the
// same guest API through nativeCameraPreview/nativeCameraCapture.
#include <jni.h>

#include <cerrno>
#include <chrono>
#include <cstring>
#include <string>
#include <thread>
#include <vector>

#include <dirent.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <sys/statvfs.h>
#include <unistd.h>

#include "z230_shim.h"

namespace {

JavaVM *g_vm = nullptr;
jobject g_activity = nullptr;      // MainActivity, global ref
jobject g_audio = nullptr;         // AudioBridge, global ref
jobject g_camera = nullptr;        // CameraBridge, global ref
ZshShim *g_shim = nullptr;
std::string g_root;                // .../files/z230
int g_pcm_channels = 1;

struct Methods {
    jmethodID present_rgb565 = nullptr;   // MainActivity
    jmethodID set_backlight = nullptr;
    jmethodID vibrate_ms = nullptr;
    jmethodID on_shim_event = nullptr;
    jmethodID fake_modem_sms = nullptr;
    jmethodID battery_info = nullptr;
    // AudioBridge
    jmethodID audio_pcm_start = nullptr;
    jmethodID audio_pcm_write = nullptr;
    jmethodID audio_play_file = nullptr;
    jmethodID audio_play_buffer = nullptr;
    jmethodID audio_pause = nullptr;
    jmethodID audio_resume = nullptr;
    jmethodID audio_stop = nullptr;
    jmethodID audio_tone = nullptr;
    jmethodID audio_set_volume = nullptr;
    jmethodID audio_record_start = nullptr;
    jmethodID audio_record_stop = nullptr;
    jmethodID video_play = nullptr;
    jmethodID video_pause = nullptr;
    jmethodID video_resume = nullptr;
    jmethodID video_stop = nullptr;
    jmethodID video_seek = nullptr;
    jmethodID video_position = nullptr;
    // CameraBridge
    jmethodID camera_preview_start = nullptr;
    jmethodID camera_preview_stop = nullptr;
    jmethodID camera_capture = nullptr;
    jmethodID camera_set_flash = nullptr;
    jmethodID camera_set_zoom = nullptr;
    jmethodID video_record_start = nullptr;
    jmethodID video_record_stop = nullptr;
};
Methods g_m;

JNIEnv *get_env() {
    JNIEnv *env = nullptr;
    if (!g_vm) return nullptr;
    if (g_vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6) ==
        JNI_OK)
        return env;
#ifdef __ANDROID__
    if (g_vm->AttachCurrentThread(&env, nullptr) == JNI_OK) return env;
#else  // desktop JDK jni.h takes void** (host syntax-check only)
    if (g_vm->AttachCurrentThread(reinterpret_cast<void **>(&env),
                                  nullptr) == JNI_OK)
        return env;
#endif
    return nullptr;
}

bool clear_exception(JNIEnv *env) {
    if (env->ExceptionCheck()) {
        env->ExceptionDescribe();
        env->ExceptionClear();
        return true;
    }
    return false;
}

// Call an int-returning bridge method; ZSH_EIO on any JNI failure.
template <typename... Args>
int call_int(jobject target, jmethodID method, Args... args) {
    JNIEnv *env = get_env();
    if (!env || !target || !method) return ZSH_ENOTSUP;
    jint rc = env->CallIntMethod(target, method, args...);
    if (clear_exception(env)) return ZSH_EIO;
    return rc;
}

jstring jstr(JNIEnv *env, const char *s) {
    return env->NewStringUTF(s ? s : "");
}

// ---------------------------------------------------------- display/input

int be_display_present(void *, ZshDisplay display, const uint16_t *pixels,
                       int w, int h, int stride_px, ZshRect) {
    JNIEnv *env = get_env();
    if (!env || !g_activity || !g_m.present_rgb565) return ZSH_ENOTSUP;
    jshortArray arr = env->NewShortArray(w * h);
    if (!arr) return ZSH_ENOMEM;
    if (stride_px == w) {
        env->SetShortArrayRegion(
                arr, 0, w * h,
                reinterpret_cast<const jshort *>(pixels));
    } else {
        std::vector<jshort> packed(w * h);
        for (int y = 0; y < h; y++)
            memcpy(&packed[y * w], pixels + y * stride_px,
                   w * sizeof(uint16_t));
        env->SetShortArrayRegion(arr, 0, w * h, packed.data());
    }
    env->CallVoidMethod(g_activity, g_m.present_rgb565, arr,
                        static_cast<jint>(display), w, h);
    env->DeleteLocalRef(arr);
    return clear_exception(env) ? ZSH_EIO : ZSH_OK;
}

int be_display_backlight(void *, ZshDisplay, int level) {
    JNIEnv *env = get_env();
    if (!env || !g_activity || !g_m.set_backlight) return ZSH_ENOTSUP;
    env->CallVoidMethod(g_activity, g_m.set_backlight, level);
    return clear_exception(env) ? ZSH_EIO : ZSH_OK;
}

int be_vibrate(void *, int millis) {
    JNIEnv *env = get_env();
    if (!env || !g_activity || !g_m.vibrate_ms) return ZSH_ENOTSUP;
    env->CallVoidMethod(g_activity, g_m.vibrate_ms, millis);
    return clear_exception(env) ? ZSH_EIO : ZSH_OK;
}

// ------------------------------------------------------------------ audio

int be_audio_pcm_start(void *, int sample_rate, int channels,
                       ZshAudioRoute route) {
    g_pcm_channels = channels;
    return call_int(g_audio, g_m.audio_pcm_start, sample_rate, channels,
                    static_cast<jint>(route));
}

int be_audio_pcm_write(void *, const int16_t *samples, size_t frames) {
    JNIEnv *env = get_env();
    if (!env || !g_audio || !g_m.audio_pcm_write) return ZSH_ENOTSUP;
    jsize count = static_cast<jsize>(frames * g_pcm_channels);
    jshortArray arr = env->NewShortArray(count);
    if (!arr) return ZSH_ENOMEM;
    env->SetShortArrayRegion(arr, 0, count,
                             reinterpret_cast<const jshort *>(samples));
    jint rc = env->CallIntMethod(g_audio, g_m.audio_pcm_write, arr);
    env->DeleteLocalRef(arr);
    return clear_exception(env) ? ZSH_EIO : rc;
}

int be_audio_play_file(void *, const char *guest_path, int loop_count) {
    JNIEnv *env = get_env();
    if (!env) return ZSH_ENOTSUP;
    jstring path = jstr(env, guest_path);
    int rc = call_int(g_audio, g_m.audio_play_file, path, loop_count);
    env->DeleteLocalRef(path);
    return rc;
}

int be_audio_play_buffer(void *, const uint8_t *data, size_t len,
                         ZshAudioCodec codec, int loop_count) {
    JNIEnv *env = get_env();
    if (!env || !g_audio || !g_m.audio_play_buffer) return ZSH_ENOTSUP;
    jbyteArray arr = env->NewByteArray(static_cast<jsize>(len));
    if (!arr) return ZSH_ENOMEM;
    env->SetByteArrayRegion(arr, 0, static_cast<jsize>(len),
                            reinterpret_cast<const jbyte *>(data));
    jint rc = env->CallIntMethod(g_audio, g_m.audio_play_buffer, arr,
                                 static_cast<jint>(codec), loop_count);
    env->DeleteLocalRef(arr);
    return clear_exception(env) ? ZSH_EIO : rc;
}

int be_audio_pause(void *) { return call_int(g_audio, g_m.audio_pause); }
int be_audio_resume(void *) { return call_int(g_audio, g_m.audio_resume); }
int be_audio_stop(void *) { return call_int(g_audio, g_m.audio_stop); }

int be_audio_tone(void *, int freq_hz, int duration_ms, int volume) {
    return call_int(g_audio, g_m.audio_tone, freq_hz, duration_ms, volume);
}

int be_audio_set_volume(void *, ZshAudioRoute route, int volume) {
    return call_int(g_audio, g_m.audio_set_volume,
                    static_cast<jint>(route), volume);
}

int be_audio_record_start(void *, const char *guest_path,
                          ZshAudioCodec format, int sample_rate,
                          int channels) {
    JNIEnv *env = get_env();
    if (!env) return ZSH_ENOTSUP;
    jstring path = jstr(env, guest_path);
    int rc = call_int(g_audio, g_m.audio_record_start, path,
                      static_cast<jint>(format), sample_rate, channels);
    env->DeleteLocalRef(path);
    return rc;
}

int be_audio_record_stop(void *) {
    return call_int(g_audio, g_m.audio_record_stop);
}

// ----------------------------------------------------------------- camera

int be_camera_preview_start(void *, ZshCameraFacing facing, int fps) {
    return call_int(g_camera, g_m.camera_preview_start,
                    static_cast<jint>(facing), fps);
}
int be_camera_preview_stop(void *) {
    return call_int(g_camera, g_m.camera_preview_stop);
}
int be_camera_capture(void *, const char *guest_path, int w, int h,
                      int quality) {
    JNIEnv *env = get_env();
    if (!env) return ZSH_ENOTSUP;
    jstring path = jstr(env, guest_path);
    int rc = call_int(g_camera, g_m.camera_capture, path, w, h, quality);
    env->DeleteLocalRef(path);
    return rc;
}
int be_camera_set_flash(void *, ZshFlashMode mode) {
    return call_int(g_camera, g_m.camera_set_flash, static_cast<jint>(mode));
}
int be_camera_set_zoom(void *, int zoom_x100) {
    return call_int(g_camera, g_m.camera_set_zoom, zoom_x100);
}

// ------------------------------------------------------------------ video

int be_video_record_start(void *, const char *guest_path, int w, int h,
                          int fps, int bitrate, ZshVideoCodec codec) {
    JNIEnv *env = get_env();
    if (!env) return ZSH_ENOTSUP;
    jstring path = jstr(env, guest_path);
    int rc = call_int(g_camera, g_m.video_record_start, path, w, h, fps,
                      bitrate, static_cast<jint>(codec));
    env->DeleteLocalRef(path);
    return rc;
}
int be_video_record_stop(void *) {
    return call_int(g_camera, g_m.video_record_stop);
}
int be_video_play(void *, const char *guest_path, int loop_count) {
    JNIEnv *env = get_env();
    if (!env) return ZSH_ENOTSUP;
    jstring path = jstr(env, guest_path);
    int rc = call_int(g_audio, g_m.video_play, path, loop_count);
    env->DeleteLocalRef(path);
    return rc;
}
int be_video_pause(void *) { return call_int(g_audio, g_m.video_pause); }
int be_video_resume(void *) { return call_int(g_audio, g_m.video_resume); }
int be_video_stop(void *) { return call_int(g_audio, g_m.video_stop); }
int be_video_seek(void *, int position_ms) {
    return call_int(g_audio, g_m.video_seek, position_ms);
}
int be_video_position(void *, int *position_ms, int *duration_ms) {
    JNIEnv *env = get_env();
    if (!env || !g_audio || !g_m.video_position) return ZSH_ENOTSUP;
    auto arr = static_cast<jintArray>(
            env->CallObjectMethod(g_audio, g_m.video_position));
    if (clear_exception(env) || !arr) return ZSH_EIO;
    jint values[2] = {0, -1};
    env->GetIntArrayRegion(arr, 0, 2, values);
    env->DeleteLocalRef(arr);
    *position_ms = values[0];
    *duration_ms = values[1];
    return ZSH_OK;
}

// ------------------------------------------------------------- filesystem

// "efs:/camera/x.jpg" -> "<root>/efs/camera/x.jpg" (path already
// validated by the shim core).
std::string host_path(const char *guest_path) {
    const char *colon = strchr(guest_path, ':');
    if (!colon) return "";
    std::string volume(guest_path, colon);
    return g_root + "/" + volume + (colon + 1);
}

void make_parent_dirs(const std::string &path) {
    size_t slash = path.find_last_of('/');
    if (slash == std::string::npos || slash == 0) return;
    std::string dir = path.substr(0, slash);
    for (size_t i = 1; i <= dir.size(); i++) {
        if (i == dir.size() || dir[i] == '/') {
            std::string part = dir.substr(0, i);
            mkdir(part.c_str(), 0770);
        }
    }
}

int errno_result() {
    switch (errno) {
        case ENOENT: return ZSH_ENOENT;
        case EACCES: case EPERM: case EROFS: return ZSH_EPERM;
        case ENOMEM: return ZSH_ENOMEM;
        case EINVAL: case ENOTDIR: case EISDIR: return ZSH_EINVAL;
        default: return ZSH_EIO;
    }
}

struct HostFile { int fd; };

int be_fs_open(void *, const char *guest_path, int flags, int64_t *out) {
    std::string path = host_path(guest_path);
    if (path.empty()) return ZSH_EINVAL;
    int oflags = 0;
    bool rd = flags & ZSH_FS_READ, wr = flags & ZSH_FS_WRITE;
    oflags |= rd && wr ? O_RDWR : wr ? O_WRONLY : O_RDONLY;
    if (flags & ZSH_FS_CREATE) oflags |= O_CREAT;
    if (flags & ZSH_FS_TRUNC) oflags |= O_TRUNC;
    if (flags & ZSH_FS_APPEND) oflags |= O_APPEND;
    if (flags & ZSH_FS_CREATE) make_parent_dirs(path);
    int fd = open(path.c_str(), oflags, 0660);
    if (fd < 0) return errno_result();
    auto *file = new HostFile{fd};
    *out = reinterpret_cast<int64_t>(file);
    return ZSH_OK;
}

int be_fs_close(void *, int64_t handle) {
    auto *file = reinterpret_cast<HostFile *>(handle);
    if (!file) return ZSH_EINVAL;
    int rc = close(file->fd) == 0 ? ZSH_OK : errno_result();
    delete file;
    return rc;
}

int be_fs_read(void *, int64_t handle, uint8_t *buf, size_t len,
               size_t *read_out) {
    auto *file = reinterpret_cast<HostFile *>(handle);
    if (!file) return ZSH_EINVAL;
    ssize_t n = read(file->fd, buf, len);
    if (n < 0) return errno_result();
    *read_out = static_cast<size_t>(n);
    return ZSH_OK;
}

int be_fs_write(void *, int64_t handle, const uint8_t *buf, size_t len,
                size_t *written_out) {
    auto *file = reinterpret_cast<HostFile *>(handle);
    if (!file) return ZSH_EINVAL;
    ssize_t n = write(file->fd, buf, len);
    if (n < 0) return errno_result();
    *written_out = static_cast<size_t>(n);
    return ZSH_OK;
}

int be_fs_seek(void *, int64_t handle, int64_t offset, int whence,
               int64_t *pos_out) {
    auto *file = reinterpret_cast<HostFile *>(handle);
    if (!file) return ZSH_EINVAL;
    off_t pos = lseek(file->fd, static_cast<off_t>(offset), whence);
    if (pos < 0) return errno_result();
    if (pos_out) *pos_out = pos;
    return ZSH_OK;
}

int be_fs_stat(void *, const char *guest_path, ZshStat *out) {
    std::string path = host_path(guest_path);
    struct stat st {};
    if (stat(path.c_str(), &st) != 0) return errno_result();
    out->size = static_cast<uint64_t>(st.st_size);
    out->modified_ms = static_cast<uint64_t>(st.st_mtime) * 1000;
    out->is_dir = S_ISDIR(st.st_mode) ? 1 : 0;
    return ZSH_OK;
}

int be_fs_list(void *, const char *guest_dir, ZshDirEntry *entries,
               int max_entries, int *count_out) {
    std::string path = host_path(guest_dir);
    DIR *dir = opendir(path.c_str());
    if (!dir) return errno_result();
    int count = 0;
    struct dirent *ent;
    while (count < max_entries && (ent = readdir(dir)) != nullptr) {
        if (strcmp(ent->d_name, ".") == 0 || strcmp(ent->d_name, "..") == 0)
            continue;
        ZshDirEntry &e = entries[count];
        memset(&e, 0, sizeof(e));
        strncpy(e.name, ent->d_name, sizeof(e.name) - 1);
        struct stat st {};
        std::string full = path + "/" + ent->d_name;
        if (stat(full.c_str(), &st) == 0) {
            e.size = static_cast<uint64_t>(st.st_size);
            e.is_dir = S_ISDIR(st.st_mode) ? 1 : 0;
        }
        count++;
    }
    closedir(dir);
    *count_out = count;
    return ZSH_OK;
}

int be_fs_mkdir(void *, const char *guest_path) {
    std::string path = host_path(guest_path);
    make_parent_dirs(path + "/.keep");
    if (mkdir(path.c_str(), 0770) != 0 && errno != EEXIST)
        return errno_result();
    return ZSH_OK;
}

int be_fs_remove(void *, const char *guest_path) {
    std::string path = host_path(guest_path);
    if (unlink(path.c_str()) == 0) return ZSH_OK;
    if (errno == EISDIR || errno == EPERM) {
        if (rmdir(path.c_str()) == 0) return ZSH_OK;
    }
    return errno_result();
}

int be_fs_rename(void *, const char *from, const char *to) {
    std::string dst = host_path(to);
    make_parent_dirs(dst);
    if (rename(host_path(from).c_str(), dst.c_str()) != 0)
        return errno_result();
    return ZSH_OK;
}

int be_fs_volume_info(void *, ZshVolume volume, uint64_t *total,
                      uint64_t *free_bytes) {
    std::string path = g_root + "/" + zsh_volume_name(volume);
    struct statvfs vfs {};
    if (statvfs(path.c_str(), &vfs) != 0) return errno_result();
    *total = static_cast<uint64_t>(vfs.f_blocks) * vfs.f_frsize;
    *free_bytes = static_cast<uint64_t>(vfs.f_bavail) * vfs.f_frsize;
    return ZSH_OK;
}

// ------------------------------------------------- telephony (fake modem)

int be_tel_registration(void *, ZshRegState *state, int *signal) {
    *state = ZSH_REG_HOME;
    *signal = 80;
    return ZSH_OK;
}

int be_tel_dial(void *, const char *number) {
    // Fake modem: the "network" answers after a short delay.
    std::string num = number;
    std::thread([num]() {
        std::this_thread::sleep_for(std::chrono::milliseconds(800));
        if (!g_shim) return;
        if (zsh_tel_call_state(g_shim) != ZSH_CALL_DIALING) return;
        ZshEvent ev{};
        ev.type = ZSH_EVENT_CALL_STATE;
        ev.code = ZSH_CALL_ACTIVE;
        strncpy(ev.address, num.c_str(), sizeof(ev.address) - 1);
        zsh_post_event(g_shim, &ev);
    }).detach();
    return ZSH_OK;
}

int be_tel_answer(void *) { return ZSH_OK; }
int be_tel_hangup(void *) { return ZSH_OK; }

int be_tel_send_sms(void *, const char *address, const char *text) {
    JNIEnv *env = get_env();
    if (!env || !g_activity || !g_m.fake_modem_sms) return ZSH_ENOTSUP;
    jstring addr = jstr(env, address);
    jstring body = jstr(env, text);
    env->CallVoidMethod(g_activity, g_m.fake_modem_sms, addr, body);
    env->DeleteLocalRef(addr);
    env->DeleteLocalRef(body);
    return clear_exception(env) ? ZSH_EIO : ZSH_OK;
}

int be_tel_send_sms_binary(void *, const char *address, const uint8_t *,
                           size_t len, int port) {
    char body[64];
    snprintf(body, sizeof(body), "[binary SMS %zuB port %d]", len, port);
    return be_tel_send_sms(nullptr, address, body);
}

int be_tel_battery(void *, int *percent, int *charging) {
    JNIEnv *env = get_env();
    if (!env || !g_activity || !g_m.battery_info) return ZSH_ENOTSUP;
    auto arr = static_cast<jintArray>(
            env->CallObjectMethod(g_activity, g_m.battery_info));
    if (clear_exception(env) || !arr) return ZSH_EIO;
    jint values[2] = {100, 0};
    env->GetIntArrayRegion(arr, 0, 2, values);
    env->DeleteLocalRef(arr);
    *percent = values[0];
    *charging = values[1];
    return ZSH_OK;
}

int be_tel_imei(void *, char *buf, size_t cap) {
    // Fake modem identity; deliberately not the phone's real IMEI.
    if (cap < 16) return ZSH_EINVAL;
    memcpy(buf, "000000000000000", 16);
    return ZSH_OK;
}

// ------------------------------------------------------------- shim event

void on_shim_event(void *, const ZshEvent *ev) {
    if (ev->type == ZSH_EVENT_CAMERA_FRAME) return;  // too frequent for UI
    JNIEnv *env = get_env();
    if (!env || !g_activity || !g_m.on_shim_event) return;
    jstring path = jstr(env, ev->path);
    jstring address = jstr(env, ev->address);
    jstring text = jstr(env, ev->text);
    env->CallVoidMethod(g_activity, g_m.on_shim_event,
                        static_cast<jint>(ev->type), ev->code, ev->value,
                        path, address, text);
    env->DeleteLocalRef(path);
    env->DeleteLocalRef(address);
    env->DeleteLocalRef(text);
    clear_exception(env);
}

ZshBackend make_backend() {
    ZshBackend be{};
    be.display_present = be_display_present;
    be.display_backlight = be_display_backlight;
    be.vibrate = be_vibrate;
    be.audio_play_pcm_start = be_audio_pcm_start;
    be.audio_play_pcm_write = be_audio_pcm_write;
    be.audio_play_file = be_audio_play_file;
    be.audio_play_buffer = be_audio_play_buffer;
    be.audio_pause = be_audio_pause;
    be.audio_resume = be_audio_resume;
    be.audio_stop = be_audio_stop;
    be.audio_tone = be_audio_tone;
    be.audio_set_volume = be_audio_set_volume;
    be.audio_record_start = be_audio_record_start;
    be.audio_record_stop = be_audio_record_stop;
    be.camera_preview_start = be_camera_preview_start;
    be.camera_preview_stop = be_camera_preview_stop;
    be.camera_capture = be_camera_capture;
    be.camera_set_flash = be_camera_set_flash;
    be.camera_set_zoom = be_camera_set_zoom;
    be.video_record_start = be_video_record_start;
    be.video_record_stop = be_video_record_stop;
    be.video_play = be_video_play;
    be.video_pause = be_video_pause;
    be.video_resume = be_video_resume;
    be.video_stop = be_video_stop;
    be.video_seek = be_video_seek;
    be.video_position = be_video_position;
    be.fs_open = be_fs_open;
    be.fs_close = be_fs_close;
    be.fs_read = be_fs_read;
    be.fs_write = be_fs_write;
    be.fs_seek = be_fs_seek;
    be.fs_stat = be_fs_stat;
    be.fs_list = be_fs_list;
    be.fs_mkdir = be_fs_mkdir;
    be.fs_remove = be_fs_remove;
    be.fs_rename = be_fs_rename;
    be.fs_volume_info = be_fs_volume_info;
    be.tel_registration = be_tel_registration;
    be.tel_dial = be_tel_dial;
    be.tel_answer = be_tel_answer;
    be.tel_hangup = be_tel_hangup;
    be.tel_send_sms = be_tel_send_sms;
    be.tel_send_sms_binary = be_tel_send_sms_binary;
    be.tel_battery = be_tel_battery;
    be.tel_imei = be_tel_imei;
    return be;
}

jmethodID method(JNIEnv *env, jobject obj, const char *name,
                 const char *sig) {
    jclass cls = env->GetObjectClass(obj);
    jmethodID id = env->GetMethodID(cls, name, sig);
    env->DeleteLocalRef(cls);
    if (!id) clear_exception(env);
    return id;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *) {
    g_vm = vm;
    return JNI_VERSION_1_6;
}

JNIEXPORT jint JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeInit(JNIEnv *env, jobject thiz,
                                               jstring root, jobject audio,
                                               jobject camera) {
    if (g_shim) return ZSH_OK;
    const char *root_chars = env->GetStringUTFChars(root, nullptr);
    g_root = root_chars ? root_chars : "";
    if (root_chars) env->ReleaseStringUTFChars(root, root_chars);
    g_activity = env->NewGlobalRef(thiz);
    g_audio = env->NewGlobalRef(audio);
    g_camera = env->NewGlobalRef(camera);

    g_m.present_rgb565 = method(env, thiz, "presentRgb565", "([SIII)V");
    g_m.set_backlight = method(env, thiz, "setBacklightLevel", "(I)V");
    g_m.vibrate_ms = method(env, thiz, "vibrateMs", "(I)V");
    g_m.on_shim_event = method(env, thiz, "onShimEvent",
                               "(IIILjava/lang/String;Ljava/lang/String;"
                               "Ljava/lang/String;)V");
    g_m.fake_modem_sms = method(env, thiz, "fakeModemSms",
                                "(Ljava/lang/String;Ljava/lang/String;)V");
    g_m.battery_info = method(env, thiz, "batteryInfo", "()[I");

    g_m.audio_pcm_start = method(env, audio, "playPcmStart", "(III)I");
    g_m.audio_pcm_write = method(env, audio, "playPcmWrite", "([S)I");
    g_m.audio_play_file =
            method(env, audio, "playFile", "(Ljava/lang/String;I)I");
    g_m.audio_play_buffer = method(env, audio, "playBuffer", "([BII)I");
    g_m.audio_pause = method(env, audio, "pausePlayback", "()I");
    g_m.audio_resume = method(env, audio, "resumePlayback", "()I");
    g_m.audio_stop = method(env, audio, "stopPlayback", "()I");
    g_m.audio_tone = method(env, audio, "playTone", "(III)I");
    g_m.audio_set_volume = method(env, audio, "setVolume", "(II)I");
    g_m.audio_record_start = method(env, audio, "startRecording",
                                    "(Ljava/lang/String;III)I");
    g_m.audio_record_stop = method(env, audio, "stopRecording", "()I");
    g_m.video_play =
            method(env, audio, "startVideoPlayback", "(Ljava/lang/String;I)I");
    g_m.video_pause = method(env, audio, "pauseVideo", "()I");
    g_m.video_resume = method(env, audio, "resumeVideo", "()I");
    g_m.video_stop = method(env, audio, "stopVideo", "()I");
    g_m.video_seek = method(env, audio, "seekVideo", "(I)I");
    g_m.video_position = method(env, audio, "videoPosition", "()[I");

    g_m.camera_preview_start = method(env, camera, "startPreview", "(II)I");
    g_m.camera_preview_stop = method(env, camera, "stopPreview", "()I");
    g_m.camera_capture =
            method(env, camera, "capture", "(Ljava/lang/String;III)I");
    g_m.camera_set_flash = method(env, camera, "setFlash", "(I)I");
    g_m.camera_set_zoom = method(env, camera, "setZoom", "(I)I");
    g_m.video_record_start = method(env, camera, "startVideoRecord",
                                    "(Ljava/lang/String;IIIII)I");
    g_m.video_record_stop = method(env, camera, "stopVideoRecord", "()I");

    ZshBackend backend = make_backend();
    g_shim = zsh_create(&backend);
    if (!g_shim) return ZSH_ENOMEM;
    zsh_set_event_callback(g_shim, on_shim_event, nullptr);
    return ZSH_OK;
}

JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeShutdown(JNIEnv *env, jobject) {
    if (g_shim) {
        zsh_destroy(g_shim);
        g_shim = nullptr;
    }
    if (g_activity) env->DeleteGlobalRef(g_activity);
    if (g_audio) env->DeleteGlobalRef(g_audio);
    if (g_camera) env->DeleteGlobalRef(g_camera);
    g_activity = g_audio = g_camera = nullptr;
}

JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeKey(JNIEnv *, jobject, jint code,
                                              jboolean down) {
    if (g_shim) zsh_inject_key(g_shim, static_cast<ZshKey>(code), down);
}

JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeFlip(JNIEnv *, jobject,
                                               jboolean open) {
    if (g_shim) zsh_inject_flip(g_shim, open);
}

// Async event from AudioBridge/CameraBridge -> shim event queue.
JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeBridgeEvent(JNIEnv *env, jobject,
                                                      jint type, jint code,
                                                      jstring path) {
    if (!g_shim) return;
    ZshEvent ev{};
    ev.type = static_cast<ZshEventType>(type);
    ev.code = code;
    if (path) {
        const char *chars = env->GetStringUTFChars(path, nullptr);
        if (chars) {
            strncpy(ev.path, chars, sizeof(ev.path) - 1);
            env->ReleaseStringUTFChars(path, chars);
        }
    }
    zsh_post_event(g_shim, &ev);
}

// One 176x220 RGB565 preview/video frame from the bridges.
JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeCameraFrame(JNIEnv *env, jobject,
                                                      jshortArray pixels) {
    if (!g_shim || !pixels) return;
    jsize len = env->GetArrayLength(pixels);
    if (len != ZSH_LCD_W * ZSH_LCD_H) return;
    jshort *data = env->GetShortArrayElements(pixels, nullptr);
    if (!data) return;
    zsh_camera_frame_in(g_shim, reinterpret_cast<const uint16_t *>(data),
                        ZSH_LCD_W, ZSH_LCD_H);
    env->ReleaseShortArrayElements(pixels, data, JNI_ABORT);
}

// Shell-driven guest-API calls (until translated guest code exists).
JNIEXPORT jint JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeCameraPreview(JNIEnv *, jobject,
                                                        jboolean on) {
    if (!g_shim) return ZSH_ENOTSUP;
    return on ? zsh_camera_preview_start(g_shim, ZSH_CAMERA_BACK, 15)
              : zsh_camera_preview_stop(g_shim);
}

JNIEXPORT jint JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeCameraCapture(JNIEnv *env, jobject,
                                                        jstring guest_path) {
    if (!g_shim || !guest_path) return ZSH_ENOTSUP;
    const char *chars = env->GetStringUTFChars(guest_path, nullptr);
    if (!chars) return ZSH_EINVAL;
    int rc = zsh_camera_capture(g_shim, chars, 1280, 1024, 85);
    env->ReleaseStringUTFChars(guest_path, chars);
    return rc;
}

}  // extern "C"
