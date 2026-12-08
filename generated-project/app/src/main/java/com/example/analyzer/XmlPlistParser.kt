package com.example.analyzer

import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Parses XML-formatted Apple Info.plist files safely without resolving external DTDs/entities.
 */
object XmlPlistParser {

    fun isXmlPlist(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        val prefix = String(bytes, 0, minOf(bytes.size, 256), StandardCharsets.UTF_8).trimStart()
        return prefix.startsWith("<?xml") || prefix.startsWith("<plist") || prefix.startsWith("<!DOCTYPE plist")
    }

    fun parse(bytes: ByteArray): AppBundleMetadata {
        if (!isXmlPlist(bytes)) {
            return AppBundleMetadata(
                plistFormat = PlistFormat.UNKNOWN,
                parseError = "Info.plist does not begin with a valid XML plist header."
            )
        }

        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isValidating = false
                isExpandEntityReferences = false
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            }
            val builder = factory.newDocumentBuilder().apply {
                setEntityResolver { _, _ -> InputSource(StringReader("")) }
            }
            val doc = builder.parse(ByteArrayInputStream(bytes))
            val rootDict = findFirstChildElement(doc.documentElement, "dict")
                ?: return AppBundleMetadata(
                    plistFormat = PlistFormat.XML,
                    parseError = "XML plist root does not contain a top-level <dict>."
                )

            val rootMap = parseDict(rootDict, depth = 0)
            PlistMetadataMapper.fromDictionary(rootMap, PlistFormat.XML)
        } catch (e: Exception) {
            AppBundleMetadata(
                plistFormat = PlistFormat.XML,
                parseError = "Malformed XML Info.plist: ${e.message ?: "parse error"}"
            )
        }
    }

    private fun findFirstChildElement(parent: Element?, tagName: String): Element? {
        if (parent == null) return null
        if (parent.tagName == tagName) return parent
        var child = parent.firstChild
        while (child != null) {
            if (child.nodeType == Node.ELEMENT_NODE && (child as Element).tagName == tagName) {
                return child
            }
            child = child.nextSibling
        }
        return null
    }

    private fun parseDict(dictElem: Element, depth: Int): Map<String, Any?> {
        if (depth > 24) throw IllegalStateException("Plist nesting depth exceeded")
        val result = LinkedHashMap<String, Any?>()
        var currentKey: String? = null
        var child = dictElem.firstChild

        while (child != null) {
            if (child.nodeType == Node.ELEMENT_NODE) {
                val elem = child as Element
                if (elem.tagName == "key") {
                    currentKey = elem.textContent.trim()
                } else {
                    val value = parseValue(elem, depth + 1)
                    if (currentKey != null) {
                        result[currentKey] = value
                        currentKey = null
                    }
                }
            }
            child = child.nextSibling
        }
        return result
    }

    private fun parseArray(arrayElem: Element, depth: Int): List<Any?> {
        if (depth > 24) throw IllegalStateException("Plist nesting depth exceeded")
        val list = ArrayList<Any?>()
        var child = arrayElem.firstChild
        while (child != null) {
            if (child.nodeType == Node.ELEMENT_NODE) {
                list.add(parseValue(child as Element, depth + 1))
            }
            child = child.nextSibling
        }
        return list
    }

    private fun parseValue(elem: Element, depth: Int): Any? {
        return when (elem.tagName) {
            "dict" -> parseDict(elem, depth)
            "array" -> parseArray(elem, depth)
            "string" -> elem.textContent
            "integer" -> elem.textContent.trim().toLongOrNull()
            "real" -> elem.textContent.trim().toDoubleOrNull()
            "true" -> true
            "false" -> false
            "date", "data" -> elem.textContent.trim()
            else -> null
        }
    }
}

internal object PlistMetadataMapper {
    @Suppress("UNCHECKED_CAST")
    fun fromDictionary(dict: Map<String, Any?>, format: PlistFormat): AppBundleMetadata {
        val iconCandidates = LinkedHashSet<String>()

        (dict["CFBundleIconFiles"] as? List<*>)?.forEach { item ->
            (item as? String)?.takeIf { it.isNotBlank() }?.let { iconCandidates.add(it) }
        }
        (dict["CFBundleIconFile"] as? String)?.takeIf { it.isNotBlank() }?.let { iconCandidates.add(it) }

        val cfIcons = dict["CFBundleIcons"] as? Map<*, *>
        val primaryIcon = cfIcons?.get("CFBundlePrimaryIcon") as? Map<*, *>
        (primaryIcon?.get("CFBundleIconFiles") as? List<*>)?.forEach { item ->
            (item as? String)?.takeIf { it.isNotBlank() }?.let { iconCandidates.add(it) }
        }
        (primaryIcon?.get("CFBundleIconName") as? String)?.takeIf { it.isNotBlank() }?.let {
            iconCandidates.add(it)
        }

        val supportedPlatforms = (dict["CFBundleSupportedPlatforms"] as? List<*>)
            ?.mapNotNull { it as? String }
            .orEmpty()

        val deviceFamilies = (dict["UIDeviceFamily"] as? List<*>)
            ?.mapNotNull { (it as? Number)?.toInt() }
            .orEmpty()

        return AppBundleMetadata(
            bundleIdentifier = dict["CFBundleIdentifier"] as? String,
            displayName = dict["CFBundleDisplayName"] as? String,
            bundleName = dict["CFBundleName"] as? String,
            executableName = dict["CFBundleExecutable"] as? String,
            shortVersion = dict["CFBundleShortVersionString"] as? String,
            bundleVersion = dict["CFBundleVersion"] as? String,
            minimumOsVersion = dict["MinimumOSVersion"] as? String,
            supportedPlatforms = supportedPlatforms,
            deviceFamilies = deviceFamilies,
            iconCandidates = iconCandidates.toList(),
            plistFormat = format,
            rawKeyCount = dict.size,
            parseError = null
        )
    }
}
