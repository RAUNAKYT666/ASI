#include <jni.h>
#include <cstdint>
#include <cstring>
#include <limits>
#include <new>
#include <vector>
#include <sys/mman.h>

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

constexpr size_t kMaxSegments = 256;
constexpr size_t kMaxSegmentBytes = 16 * 1024 * 1024;
constexpr size_t kMaxTotalBytes = 64 * 1024 * 1024;

uint32_t ReadU32(const uint8_t* data, size_t offset) {
    return static_cast<uint32_t>(data[offset]) |
           (static_cast<uint32_t>(data[offset + 1]) << 8) |
           (static_cast<uint32_t>(data[offset + 2]) << 16) |
           (static_cast<uint32_t>(data[offset + 3]) << 24);
}

bool IsRangeValid(size_t offset, size_t length, size_t total) {
    return offset <= total && length <= total - offset;
}

int32_t InspectMachOLoadCommands(
    const uint8_t* data,
    size_t size
) {
    if (data == nullptr || size < kMachHeader64Size) {
        return -1;
    }

    if (ReadU32(data, 0) != kMachOMagic64) {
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

            if (commandSize < expectedSize ||
                fileOffset > size ||
                fileSize > size - fileOffset) {
                return -2;
            }
        }

        offset += commandSize;
    }

    return offset == commandsEnd
        ? static_cast<int32_t>(commandCount)
        : -2;
}

struct MappedSegment {
    void* address = MAP_FAILED;
    size_t size = 0;
};

struct MappingHandle {
    std::vector<MappedSegment> segments;

    ~MappingHandle() {
        for (const auto& segment : segments) {
            if (segment.address != MAP_FAILED) {
                munmap(segment.address, segment.size);
            }
        }
    }
};

} // namespace

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeGetProtocolVersion(
    JNIEnv* env,
    jobject
) {
    return env->NewStringUTF("0.2.0-native-mapping");
}

JNIEXPORT jstring JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeGetTargetAbi(
    JNIEnv* env,
    jobject
) {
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
    JNIEnv*,
    jobject
) {
    return static_cast<jint>(
        asi::SubsystemInitState::DYLD_LOADER_MISSING
    );
}

JNIEXPORT jint JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeProbeMachOMagic(
    JNIEnv* env,
    jobject,
    jbyteArray headerBytes
) {
    if (headerBytes == nullptr) return -1;

    if (env->GetArrayLength(headerBytes) < 4) return 0;

    jbyte raw[4]{};
    env->GetByteArrayRegion(headerBytes, 0, 4, raw);

    if (env->ExceptionCheck()) return -1;

    uint32_t magic = 0;
    std::memcpy(&magic, raw, sizeof(magic));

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
    jobject,
    jbyteArray binaryBytes
) {
    if (binaryBytes == nullptr) return -1;

    const jsize length = env->GetArrayLength(binaryBytes);
    if (length < static_cast<jsize>(kMachHeader64Size)) return -1;

    jbyte* bytes = env->GetByteArrayElements(binaryBytes, nullptr);
    if (bytes == nullptr) return -1;

    const int32_t result = InspectMachOLoadCommands(
        reinterpret_cast<const uint8_t*>(bytes),
        static_cast<size_t>(length)
    );

    env->ReleaseByteArrayElements(binaryBytes, bytes, JNI_ABORT);
    return static_cast<jint>(result);
}

/*
 * Creates temporary native memory images for validated Mach-O segments.
 * This stages bytes only. It does NOT execute iOS code.
 */
JNIEXPORT jlong JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeMapSegments(
    JNIEnv* env,
    jobject,
    jbyteArray binary,
    jlongArray sourceOffsets,
    jlongArray copySizes,
    jlongArray mappedSizes,
    jlongArray destinationOffsets,
    jintArray protections
) {
    if (!binary || !sourceOffsets || !copySizes ||
        !mappedSizes || !destinationOffsets || !protections) {
        return 0;
    }

    const jsize count = env->GetArrayLength(sourceOffsets);

    if (count <= 0 || count > static_cast<jsize>(kMaxSegments)) {
        return 0;
    }

    if (env->GetArrayLength(copySizes) != count ||
        env->GetArrayLength(mappedSizes) != count ||
        env->GetArrayLength(destinationOffsets) != count ||
        env->GetArrayLength(protections) != count) {
        return 0;
    }

    const jsize binaryLength = env->GetArrayLength(binary);
    if (binaryLength <= 0) return 0;

    std::vector<jlong> sources(count);
    std::vector<jlong> copies(count);
    std::vector<jlong> sizes(count);
    std::vector<jlong> destinations(count);
    std::vector<jint> permissions(count);

    env->GetLongArrayRegion(sourceOffsets, 0, count, sources.data());
    env->GetLongArrayRegion(copySizes, 0, count, copies.data());
    env->GetLongArrayRegion(mappedSizes, 0, count, sizes.data());
    env->GetLongArrayRegion(
        destinationOffsets, 0, count, destinations.data()
    );
    env->GetIntArrayRegion(protections, 0, count, permissions.data());

    if (env->ExceptionCheck()) return 0;

    size_t total = 0;

    for (jsize i = 0; i < count; ++i) {
        if (sources[i] < 0 || copies[i] < 0 ||
            sizes[i] <= 0 || destinations[i] < 0) {
            return 0;
        }

        const uint64_t source = static_cast<uint64_t>(sources[i]);
        const uint64_t copy = static_cast<uint64_t>(copies[i]);
        const uint64_t mapped = static_cast<uint64_t>(sizes[i]);
        const uint64_t destination =
            static_cast<uint64_t>(destinations[i]);

        if (mapped > kMaxSegmentBytes ||
            mapped > kMaxTotalBytes - total ||
            source > static_cast<uint64_t>(binaryLength) ||
            copy > static_cast<uint64_t>(binaryLength) - source ||
            destination > mapped ||
            copy > mapped - destination) {
            return 0;
        }

        // Reject invalid permission bits and writable-executable regions.
        if (permissions[i] < 0 ||
            (permissions[i] & ~7) != 0 ||
            ((permissions[i] & 2) && (permissions[i] & 4))) {
            return 0;
        }

        total += static_cast<size_t>(mapped);
    }

    jbyte* binaryData = env->GetByteArrayElements(binary, nullptr);
    if (!binaryData) return 0;

    MappingHandle* handle = nullptr;

    try {
        handle = new MappingHandle();
        handle->segments.reserve(count);

        for (jsize i = 0; i < count; ++i) {
            const size_t mappedSize = static_cast<size_t>(sizes[i]);

            void* memory = mmap(
                nullptr,
                mappedSize,
                PROT_READ | PROT_WRITE,
                MAP_PRIVATE | MAP_ANONYMOUS,
                -1,
                0
            );

            if (memory == MAP_FAILED) {
                delete handle;
                env->ReleaseByteArrayElements(binary, binaryData, JNI_ABORT);
                return 0;
            }

            handle->segments.push_back({memory, mappedSize});

            if (copies[i] > 0) {
                std::memcpy(
                    static_cast<uint8_t*>(memory) + destinations[i],
                    reinterpret_cast<const uint8_t*>(binaryData) + sources[i],
                    static_cast<size_t>(copies[i])
                );
            }
        }
    } catch (const std::bad_alloc&) {
        delete handle;
        handle = nullptr;
    }

    env->ReleaseByteArrayElements(binary, binaryData, JNI_ABORT);

    return reinterpret_cast<jlong>(handle);
}

JNIEXPORT jboolean JNICALL
Java_com_example_bridge_NativeRuntimeBridge_nativeReleaseMappedSegments(
    JNIEnv*,
    jobject,
    jlong handleValue
) {
    if (handleValue == 0) return JNI_FALSE;

    auto* handle = reinterpret_cast<MappingHandle*>(handleValue);
    delete handle;

    return JNI_TRUE;
}

} // extern "C"
