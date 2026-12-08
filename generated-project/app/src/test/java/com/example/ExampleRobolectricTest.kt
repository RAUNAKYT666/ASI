package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.analyzer.PlistFormat
import com.example.analyzer.XmlPlistParser
import com.example.bridge.NativeRuntimeBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches ASI Manager`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ASI Manager", appName)
    }

    @Test
    fun `native runtime reports honest uninstalled state in milestone 1`() {
        val runtimeState = NativeRuntimeBridge.inspectRuntimeState()
        assertFalse(runtimeState.nativeLibraryAvailable)
        assertEquals("Native iOS runtime not installed.", runtimeState.statusHeadline)
    }

    @Test
    fun `xml plist parser extracts bundle metadata on android xml pull parser`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
            <plist version="1.0">
            <dict>
                <key>CFBundleIdentifier</key>
                <string>com.example.ios.demo</string>
                <key>CFBundleDisplayName</key>
                <string>DemoApp</string>
                <key>CFBundleExecutable</key>
                <string>DemoApp</string>
                <key>CFBundleShortVersionString</key>
                <string>1.0.4</string>
                <key>CFBundleVersion</key>
                <string>42</string>
                <key>MinimumOSVersion</key>
                <string>15.0</string>
            </dict>
            </plist>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)

        val meta = XmlPlistParser.parse(xml)
        assertEquals(PlistFormat.XML, meta.plistFormat)
        assertEquals("com.example.ios.demo", meta.bundleIdentifier)
        assertEquals("DemoApp", meta.displayName)
        assertEquals("DemoApp", meta.executableName)
        assertEquals("1.0.4", meta.shortVersion)
        assertEquals("42", meta.bundleVersion)
        assertEquals("15.0", meta.minimumOsVersion)
    }
}
