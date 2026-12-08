#ifndef ASI_RUNTIME_H
#define ASI_RUNTIME_H

#include <cstdint>

namespace asi {

constexpr const char* kAsiRuntimeProtocolVersion = "0.1.0-prep";

enum class SubsystemInitState : int32_t {
    UNINITIALIZED = 0,
    BRIDGE_ONLY = 1,
    DYLD_LOADER_MISSING = 2,
    KERNEL_SHIM_MISSING = 3,
    READY = 4
};

struct AbiTargetInfo {
    const char* primary_abi;
    bool supports_arm64_page_translation;
    bool has_macho_loader;
    bool has_objc_runtime_shim;
    bool has_darwin_syscall_translator;
};

}  // namespace asi

#endif  // ASI_RUNTIME_H
