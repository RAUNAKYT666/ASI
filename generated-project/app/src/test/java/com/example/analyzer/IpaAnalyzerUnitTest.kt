package com.example.analyzer

import com.example.compatibility.CompatibilityEngine
import com.example.compatibility.CompatibilityStatus
import com.example.data.DeviceTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class IpaAnalyzerUnitTest {

    private val arm64Host = DeviceTelemetry(
        androidVersionLabel = "Android 14 (API 34)",
        apiLevel = 34,
        deviceModel = "Test ARM64 Device",
        primaryCpuAbi = "arm64-v8a",
        supportedAbis = listOf("arm64-v8a"),
        isArm64Device = true,
        availableMemoryBytes = 2L * 1024 * 1024 * 1024,
        totalMemoryBytes = 4L * 1024 * 1024 * 1024,
        availableStorageBytes = 32L * 1024 * 1024 * 1024,
        totalStorageBytes = 64L * 1024 * 1024 * 1024
    )

    @Test
    fun `binary plist parser decodes bplist00 dictionary metadata`() {
        val bplistBytes = buildMinimalBinaryPlist(
            mapOf(
                "CFBundleIdentifier" to "com.asi.test.binary",
                "CFBundleDisplayName" to "BinaryApp",
                "CFBundleExecutable" to "BinaryAppExec",
                "CFBundleShortVersionString" to "2.4.1",
                "MinimumOSVersion" to "15.0"
            )
        )

        assertTrue(BinaryPlistParser.isBinaryPlist(bplistBytes))
        val parsed = BinaryPlistParser.parse(bplistBytes)
        assertEquals(PlistFormat.BINARY, parsed.plistFormat)
        assertEquals("com.asi.test.binary", parsed.bundleIdentifier)
        assertEquals("BinaryApp", parsed.displayName)
        assertEquals("BinaryAppExec", parsed.executableName)
        assertEquals("2.4.1", parsed.shortVersion)
        assertEquals("15.0", parsed.minimumOsVersion)
    }

    @Test
    fun `xml plist parser decodes Info plist metadata with icons and nested dicts`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0">
            <dict>
                <key>CFBundleIdentifier</key>
                <string>com.asi.test.xml</string>
                <key>CFBundleDisplayName</key>
                <string>XmlApp</string>
                <key>CFBundleExecutable</key>
                <string>XmlExec</string>
                <key>CFBundleShortVersionString</key>
                <string>3.1.0</string>
                <key>CFBundleVersion</key>
                <string>310</string>
                <key>MinimumOSVersion</key>
                <string>16.0</string>
                <key>CFBundleIcons</key>
                <dict>
                    <key>CFBundlePrimaryIcon</key>
                    <dict>
                        <key>CFBundleIconFiles</key>
                        <array>
                            <string>AppIcon60x60</string>
                        </array>
                    </dict>
                </dict>
            </dict>
            </plist>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        assertTrue(XmlPlistParser.isXmlPlist(xml))
        val parsed = XmlPlistParser.parse(xml)
        assertEquals(PlistFormat.XML, parsed.plistFormat)
        assertEquals("com.asi.test.xml", parsed.bundleIdentifier)
        assertEquals("XmlApp", parsed.displayName)
        assertEquals("XmlExec", parsed.executableName)
        assertEquals("3.1.0", parsed.shortVersion)
        assertEquals("310", parsed.bundleVersion)
        assertEquals("16.0", parsed.minimumOsVersion)
        assertTrue(parsed.iconCandidates.contains("AppIcon60x60"))
    }

    @Test
    fun `macho parser inspects arm64 64-bit header dylibs build version and cryptid`() {
        val binary = buildSyntheticMachO64(
            cpuType = 0x0100000C,
            cpuSubType = 0,
            dylibPath = "/System/Library/Frameworks/Foundation.framework/Foundation",
            cryptId = 0,
            includeCodeSig = true
        )

        val result = MachOParser.inspect(binary)
        assertTrue(result.isValidMachO)
        assertFalse(result.isUniversalFatBinary)
        assertEquals(listOf("arm64"), result.architectures)
        assertTrue(result.linkedLibraries.contains("/System/Library/Frameworks/Foundation.framework/Foundation"))
        assertTrue(result.hasCodeSignature)
        assertFalse(result.hasEncryptionCryptId)
        assertEquals("16.0", result.minOsFromMachO)
    }

    @Test
    fun `macho parser detects FairPlay encryption when cryptid is non-zero`() {
        val encryptedBinary = buildSyntheticMachO64(
            cpuType = 0x0100000C,
            cpuSubType = 0,
            dylibPath = "/System/Library/Frameworks/UIKit.framework/UIKit",
            cryptId = 1,
            includeCodeSig = true
        )

        val result = MachOParser.inspect(encryptedBinary)
        assertTrue(result.isValidMachO)
        assertTrue(result.hasEncryptionCryptId)
    }

    @Test
    fun `macho parser handles universal fat header with multiple slices`() {
        val sliceArm64 = buildSyntheticMachO64(
            cpuType = 0x0100000C,
            cpuSubType = 0,
            dylibPath = "/usr/lib/libSystem.B.dylib",
            cryptId = 0,
            includeCodeSig = false
        )
        val sliceX64 = buildSyntheticMachO64(
            cpuType = 0x01000007,
            cpuSubType = 3,
            dylibPath = "/usr/lib/libSystem.B.dylib",
            cryptId = 0,
            includeCodeSig = false
        )

        val fatOffset1 = 48
        val fatOffset2 = fatOffset1 + sliceArm64.size
        val total = ByteArray(fatOffset2 + sliceX64.size)
        val header = ByteBuffer.wrap(total).order(ByteOrder.BIG_ENDIAN)
        header.putInt(0xCAFEBABE.toInt())
        header.putInt(2)
        // slice 1: arm64
        header.putInt(0x0100000C)
        header.putInt(0)
        header.putInt(fatOffset1)
        header.putInt(sliceArm64.size)
        header.putInt(14)
        // slice 2: x86_64
        header.putInt(0x01000007)
        header.putInt(3)
        header.putInt(fatOffset2)
        header.putInt(sliceX64.size)
        header.putInt(12)

        System.arraycopy(sliceArm64, 0, total, fatOffset1, sliceArm64.size)
        System.arraycopy(sliceX64, 0, total, fatOffset2, sliceX64.size)

        val result = MachOParser.inspect(total)
        assertTrue(result.isValidMachO)
        assertTrue(result.isUniversalFatBinary)
        assertEquals(listOf("arm64", "x86_64"), result.architectures)
    }

    @Test
    fun `zip traversal protection rejects unsafe paths`() {
        assertFalse(isSafeZipEntryPath("../outside.txt"))
        assertFalse(isSafeZipEntryPath("Payload/../../etc/passwd"))
        assertFalse(isSafeZipEntryPath("/Payload/Test.app/Info.plist"))
        assertFalse(isSafeZipEntryPath("Payload\\Test.app\\Info.plist"))
        assertTrue(isSafeZipEntryPath("Payload/Test.app/Info.plist"))
    }

    @Test
    fun `streaming ipa analyzer rejects path traversal archive`() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("Payload/../evil.sh"))
            zos.write("echo bad".toByteArray())
            zos.closeEntry()
        }
        val bytes = baos.toByteArray()
        val analyzer = StreamingIpaAnalyzer(iconOutputDir = File("build/tmp/test_icons"), strictZipValidation = true)
        val result = analyzer.analyze("bad.ipa", bytes.size.toLong(), { ByteArrayInputStream(bytes) })
        assertFalse(result.isValidZip)
        assertNotNull(result.failureReason)
        assertTrue(result.failureReason!!.contains("traversal", ignoreCase = true))
    }

    @Test
    fun `streaming ipa analyzer rejects non-zip payload`() {
        val garbage = "NOT_A_ZIP_ARCHIVE".toByteArray()
        val analyzer = StreamingIpaAnalyzer(iconOutputDir = File("build/tmp/test_icons"))
        val result = analyzer.analyze("corrupt.ipa", garbage.size.toLong(), { ByteArrayInputStream(garbage) })
        assertFalse(result.isValidZip)
        val report = CompatibilityEngine.evaluate(result, arm64Host)
        assertEquals(CompatibilityStatus.UNSUPPORTED_OR_INVALID, report.status)
    }

    @Test
    fun `streaming ipa analyzer inspects valid ipa with binary plist and flags simulator-only as unsupported`() {
        val bplist = buildMinimalBinaryPlist(
            mapOf(
                "CFBundleIdentifier" to "com.asi.sim.only",
                "CFBundleDisplayName" to "SimOnly",
                "CFBundleExecutable" to "SimExec",
                "CFBundleShortVersionString" to "1.0.0",
                "MinimumOSVersion" to "16.0"
            )
        )
        val simMachO = buildSyntheticMachO64(
            cpuType = 0x01000007, // x86_64
            cpuSubType = 3,
            dylibPath = "/System/Library/Frameworks/Foundation.framework/Foundation",
            cryptId = 0,
            includeCodeSig = false
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("Payload/SimOnly.app/Info.plist"))
            zos.write(bplist)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("Payload/SimOnly.app/SimExec"))
            zos.write(simMachO)
            zos.closeEntry()
        }
        val ipaBytes = baos.toByteArray()

        val analyzer = StreamingIpaAnalyzer(iconOutputDir = File("build/tmp/test_icons"))
        val result = analyzer.analyze("sim.ipa", ipaBytes.size.toLong(), { ByteArrayInputStream(ipaBytes) })

        assertTrue(result.isValidZip)
        assertTrue(result.hasPayloadDirectory)
        assertEquals("Payload/SimOnly.app", result.appBundleDirectory)
        assertEquals("com.asi.sim.only", result.metadata.bundleIdentifier)
        assertNotNull(result.machOInfo)
        assertEquals(listOf("x86_64"), result.machOInfo?.architectures)

        val report = CompatibilityEngine.evaluate(result, arm64Host)
        assertEquals(CompatibilityStatus.UNSUPPORTED_OR_INVALID, report.status)
        assertFalse(report.deviceArchCompatible)
    }

    @Test
    fun `compatibility engine produces honest compatible-for-analysis status for clean arm64 ipa`() {
        val bplist = buildMinimalBinaryPlist(
            mapOf(
                "CFBundleIdentifier" to "com.asi.arm64.sample",
                "CFBundleDisplayName" to "SampleARM64",
                "CFBundleExecutable" to "SampleExec",
                "CFBundleShortVersionString" to "1.2.0",
                "MinimumOSVersion" to "15.0"
            )
        )
        val arm64MachO = buildSyntheticMachO64(
            cpuType = 0x0100000C,
            cpuSubType = 0,
            dylibPath = "/System/Library/Frameworks/Foundation.framework/Foundation",
            cryptId = 0,
            includeCodeSig = true
        )

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("Payload/SampleARM64.app/Info.plist"))
            zos.write(bplist)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("Payload/SampleARM64.app/SampleExec"))
            zos.write(arm64MachO)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("Payload/SampleARM64.app/_CodeSignature/CodeResources"))
            zos.write("<plist/>".toByteArray())
            zos.closeEntry()
        }
        val ipaBytes = baos.toByteArray()

        val analyzer = StreamingIpaAnalyzer(iconOutputDir = File("build/tmp/test_icons"))
        val result = analyzer.analyze("sample.ipa", ipaBytes.size.toLong(), { ByteArrayInputStream(ipaBytes) })
        val report = CompatibilityEngine.evaluate(result, arm64Host)

        assertEquals(CompatibilityStatus.COMPATIBLE_FOR_ANALYSIS, report.status)
        assertTrue(report.deviceArchCompatible)
        assertTrue(report.detectedLimitations.any { it.contains("Native iOS runtime not installed") })
    }

    private fun buildSyntheticMachO64(
        cpuType: Int,
        cpuSubType: Int,
        dylibPath: String,
        cryptId: Int,
        includeCodeSig: Boolean
    ): ByteArray {
        val pathBytes = dylibPath.toByteArray(StandardCharsets.UTF_8) + byteArrayOf(0)
        val dylibCmdSize = ((24 + pathBytes.size + 7) / 8) * 8
        val buildVerCmdSize = 24
        val encCmdSize = 24
        val sigCmdSize = if (includeCodeSig) 16 else 0

        val nCmds = 3 + if (includeCodeSig) 1 else 0
        val sizeOfCmds = dylibCmdSize + buildVerCmdSize + encCmdSize + sigCmdSize
        val total = ByteArray(32 + sizeOfCmds)

        val buf = ByteBuffer.wrap(total).order(ByteOrder.LITTLE_ENDIAN)
        // mach_header_64 (32 bytes)
        buf.putInt(0xFEEDFACF.toInt())
        buf.putInt(cpuType)
        buf.putInt(cpuSubType)
        buf.putInt(0x2) // MH_EXECUTE
        buf.putInt(nCmds)
        buf.putInt(sizeOfCmds)
        buf.putInt(0x200085) // flags
        buf.putInt(0) // reserved

        // LC_LOAD_DYLIB
        val dylibStart = buf.position()
        buf.putInt(0x0C)
        buf.putInt(dylibCmdSize)
        buf.putInt(24) // name.offset
        buf.putInt(2) // timestamp
        buf.putInt(0x00010000) // current version
        buf.putInt(0x00010000) // compat version
        buf.put(pathBytes)
        buf.position(dylibStart + dylibCmdSize)

        // LC_BUILD_VERSION (iOS 16.0)
        buf.putInt(0x32)
        buf.putInt(buildVerCmdSize)
        buf.putInt(2) // PLATFORM_IOS
        buf.putInt(16 shl 16) // minos 16.0
        buf.putInt(16 shl 16) // sdk 16.0
        buf.putInt(0) // ntools

        // LC_ENCRYPTION_INFO_64
        buf.putInt(0x2C)
        buf.putInt(encCmdSize)
        buf.putInt(0x4000)
        buf.putInt(0x8000)
        buf.putInt(cryptId)
        buf.putInt(0)

        if (includeCodeSig) {
            buf.putInt(0x1D)
            buf.putInt(sigCmdSize)
            buf.putInt(0x9000)
            buf.putInt(0x100)
        }

        return total
    }

    private fun buildMinimalBinaryPlist(entries: Map<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("bplist00".toByteArray(StandardCharsets.US_ASCII))

        val numObjects = 1 + entries.size * 2
        val offsets = LongArray(numObjects)

        // Object 0: root dict (count = entries.size)
        offsets[0] = out.size().toLong()
        val count = entries.size
        out.write(0xD0 or count)
        // key refs: 1..count
        for (i in 1..count) out.write(i)
        // val refs: count+1 .. 2*count
        for (i in 1..count) out.write(count + i)

        var idx = 1
        entries.keys.forEach { key ->
            offsets[idx++] = out.size().toLong()
            val bytes = key.toByteArray(StandardCharsets.US_ASCII)
            if (bytes.size < 15) {
                out.write(0x50 or bytes.size)
            } else {
                out.write(0x5F)
                out.write(0x10)
                out.write(bytes.size)
            }
            out.write(bytes)
        }
        entries.values.forEach { value ->
            offsets[idx++] = out.size().toLong()
            val bytes = value.toByteArray(StandardCharsets.US_ASCII)
            if (bytes.size < 15) {
                out.write(0x50 or bytes.size)
            } else {
                out.write(0x5F)
                out.write(0x10)
                out.write(bytes.size)
            }
            out.write(bytes)
        }

        val offsetTableOffset = out.size().toLong()
        offsets.forEach { off ->
            out.write(((off shr 8) and 0xFF).toInt())
            out.write((off and 0xFF).toInt())
        }

        val trailer = ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN)
        trailer.put(ByteArray(6))
        trailer.put(2.toByte()) // offsetIntSize = 2
        trailer.put(1.toByte()) // objectRefSize = 1
        trailer.putLong(numObjects.toLong())
        trailer.putLong(0L)
        trailer.putLong(offsetTableOffset)
        out.write(trailer.array())
        return out.toByteArray()
    }
}
