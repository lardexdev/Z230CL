#include <jni.h>
// TODO: link AOT guest blocks + REX shim; keys/flip enqueue guest events.
extern "C" JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeKey(JNIEnv*,jobject,jint,jboolean){}
extern "C" JNIEXPORT void JNICALL
Java_dev_lardex_z230cl_MainActivity_nativeFlip(JNIEnv*,jobject,jboolean){}
