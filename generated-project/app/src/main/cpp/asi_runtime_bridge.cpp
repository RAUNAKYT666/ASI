#include <jni.h>
#include <cstdint>
#include <cstring>
#include "include/asi_runtime.h"

namespace {

constexpr uint32_t kMachOMagic64 = 0xFEEDFACF;
constexpr uint32_t kMachOCigam64 = 0xCFFAEDFE;
constexpr uint32_t kFatMagic = 0xCAFEBABE;
constexpr uint32_t kFatCigam = 0xBEBAFECA;

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeGetProtocolVersion(
    JNIEnv* env,
    jobject /* thiz */) {
    return env->NewStringUTF(asi::kAsiRuntimeProtocolVersion);
}

JNIEXPORT jstring JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeGetTargetAbi(
    JNIEnv* env,
    jobject /* thiz */) {
#if defined(__aarch64__)
    return env->NewStringUTF("arm64-v8a");
#elif defined(__arm__)
    return env->NewStringUTF("armeabi-v7a");
#elif defined(__x86_64__)
    return env->NewStringUTF("x86_64");
#else
    return env->NewStringUTF("unknown");
#endif
}

JNIEXPORT jint JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeGetSubsystemState(
    JNIEnv* env,
    jobject /* thiz */) {
    // Future native runtime components (Mach-O loader, dyld linker, Darwin syscall shim)
    // are not yet implemented in Milestone 1.
    return static_cast<jint>(asi::SubsystemInitState::DYLD_LOADER_MISSING);
}

JNIEXPORT jint JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeProbeMachOMagic(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray headerBytes) {
    if (headerBytes == nullptr) {
        return -1;
    }
    jsize len = env->GetArrayLength(headerBytes);
    if (len < 4) {
        return 0;
    }
    jbyte raw[4]{};
    env->GetByteArrayRegion(headerBytes, 0, 4, raw);
    uint32_t magic = 0;
    std::memcpy(&magic, raw, sizeof(uint32_t));
    if (magic == kMachOMagic64 || magic == kMachOCigam64) {
        return 64;
    }
    if (magic == kFatMagic || magic == kFatCigam) {
        return 2;
    }
    return 0;
}

}  // extern "C"
