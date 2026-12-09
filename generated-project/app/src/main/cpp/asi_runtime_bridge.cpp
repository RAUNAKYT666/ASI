#include <jni.h>
#include <cstdint>
#include <cstring>
#include <limits>
#include "include/asi_runtime.h"

namespace {

constexpr uint32_t kMachOMagic64 = 0xFEEDFACF;
constexpr uint32_t kMachOCigam64 = 0xCFFAEDFE;
constexpr uint32_t kFatMagic = 0xCAFEBABE;
constexpr uint32_t kFatCigam = 0xBEBAFECA;

constexpr uint32_t kLcSegment64 = 0x19;
constexpr uint32_t kMachHeader64Size = 32;
constexpr uint32_t kLoadCommandHeaderSize = 8;
constexpr uint32_t kSegmentCommand64Size = 72;
constexpr uint32_t kSection64Size = 80;

uint32_t ReadU32(const uint8_t* data, size_t offset) {
    return static_cast<uint32_t>(data[offset]) |
           (static_cast<uint32_t>(data[offset + 1]) << 8) |
           (static_cast<uint32_t>(data[offset + 2]) << 16) |
           (static_cast<uint32_t>(data[offset + 3]) << 24);
}

bool IsRangeValid(size_t offset, size_t length, size_t total) {
    return offset <= total && length <= total - offset;
}

int32_t InspectMachOLoadCommands(const uint8_t* data, size_t size) {
    if (data == nullptr || size < kMachHeader64Size) {
        return -1;
    }

    const uint32_t magic = ReadU32(data, 0);

    // This first loader milestone supports little-endian 64-bit Mach-O.
    if (magic != kMachOMagic64) {
        return -1;
    }

    const uint32_t commandCount = ReadU32(data, 16);
    const uint32_t commandBytes = ReadU32(data, 20);

    if (!IsRangeValid(kMachHeader64Size, commandBytes, size)) {
        return -2;
    }

    size_t offset = kMachHeader64Size;
    const size_t commandsEnd = offset + commandBytes;

    for (uint32_t i = 0; i < commandCount; ++i) {
        if (!IsRangeValid(offset, kLoadCommandHeaderSize, commandsEnd)) {
            return -2;
        }

        const uint32_t command = ReadU32(data, offset);
        const uint32_t commandSize = ReadU32(data, offset + 4);

        if (commandSize < kLoadCommandHeaderSize ||
            !IsRangeValid(offset, commandSize, commandsEnd)) {
            return -2;
        }

        if (command == kLcSegment64) {
            if (commandSize < kSegmentCommand64Size) {
                return -2;
            }

            const uint64_t fileOffset =
                static_cast<uint64_t>(ReadU32(data, offset + 40)) |
                (static_cast<uint64_t>(ReadU32(data, offset + 44)) << 32);

            const uint64_t fileSize =
                static_cast<uint64_t>(ReadU32(data, offset + 48)) |
                (static_cast<uint64_t>(ReadU32(data, offset + 52)) << 32);

            const uint32_t sectionCount = ReadU32(data, offset + 64);

            if (sectionCount >
                (std::numeric_limits<uint32_t>::max() -
                 kSegmentCommand64Size) / kSection64Size) {
                return -2;
            }

            const uint32_t expectedSize =
                kSegmentCommand64Size + sectionCount * kSection64Size;

            if (commandSize < expectedSize) {
                return -2;
            }

            if (fileOffset > size || fileSize > size - fileOffset) {
                return -2;
            }
        }

        offset += commandSize;
    }

    if (offset != commandsEnd) {
        return -2;
    }

    return static_cast<int32_t>(commandCount);
}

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
    // The Mach-O inspection foundation exists.
    // Full dyld loading and execution are not implemented yet.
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

    const jsize length = env->GetArrayLength(headerBytes);

    if (length < 4) {
        return 0;
    }

    jbyte raw[4]{};
    env->GetByteArrayRegion(headerBytes, 0, 4, raw);

    if (env->ExceptionCheck()) {
        return -1;
    }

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

JNIEXPORT jint JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeInspectMachOLoadCommands(
    JNIEnv* env,
    jobject /* thiz */,
    jbyteArray binaryBytes) {
    if (binaryBytes == nullptr) {
        return -1;
    }

    const jsize length = env->GetArrayLength(binaryBytes);

    if (length < static_cast<jsize>(kMachHeader64Size)) {
        return -1;
    }

    jbyte* bytes = env->GetByteArrayElements(binaryBytes, nullptr);

    if (bytes == nullptr) {
        return -1;
    }

    const int32_t result = InspectMachOLoadCommands(
        reinterpret_cast<const uint8_t*>(bytes),
        static_cast<size_t>(length)
    );

    env->ReleaseByteArrayElements(binaryBytes, bytes, JNI_ABORT);

    return static_cast<jint>(result);
}

}  // extern "C"
