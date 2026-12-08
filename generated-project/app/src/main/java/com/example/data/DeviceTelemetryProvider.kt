package com.example.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.util.Locale

data class DeviceTelemetry(
    val androidVersionLabel: String,
    val apiLevel: Int,
    val deviceModel: String,
    val primaryCpuAbi: String,
    val supportedAbis: List<String>,
    val isArm64Device: Boolean,
    val availableMemoryBytes: Long,
    val totalMemoryBytes: Long,
    val availableStorageBytes: Long,
    val totalStorageBytes: Long
)

class DeviceTelemetryProvider(private val context: Context) {

    fun capture(): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val statFs = runCatching {
            StatFs(Environment.getDataDirectory().path)
        }.getOrNull()

        val availStorage = statFs?.availableBytes ?: 0L
        val totalStorage = statFs?.totalBytes ?: 0L
        val abis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val primaryAbi = abis.firstOrNull() ?: "unknown"
        val isArm64 = abis.any { it.equals("arm64-v8a", ignoreCase = true) }

        return DeviceTelemetry(
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            apiLevel = Build.VERSION.SDK_INT,
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.titlecase(Locale.US) }} ${Build.MODEL}",
            primaryCpuAbi = primaryAbi,
            supportedAbis = abis,
            isArm64Device = isArm64,
            availableMemoryBytes = memInfo.availMem,
            totalMemoryBytes = memInfo.totalMem,
            availableStorageBytes = availStorage,
            totalStorageBytes = totalStorage
        )
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        else -> "$bytes B"
    }
}
