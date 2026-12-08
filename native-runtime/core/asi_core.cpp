#include <jni.h>
#include <string>

static const char* ASI_VERSION = "0.1.0";

extern "C"
JNIEXPORT jstring JNICALL
Java_com_asi_manager_NativeBridge_getRuntimeVersion(
    JNIEnv* env,
    jobject /* this */
) {
    return env->NewStringUTF(ASI_VERSION);
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_com_asi_manager_NativeBridge_isRuntimeAvailable(
    JNIEnv* /* env */,
    jobject /* this */
) {
    return JNI_FALSE;
}
