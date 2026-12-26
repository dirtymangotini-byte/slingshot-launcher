/*
 * Copyright 2026 Slingshot contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package app.lawnchair.slingshot.nova

import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

/** A value read from a Nova `nova.xml` preferences file. */
data class NovaPref(val type: String, val value: String)

/** A `nova.xml` file was too large or was not in the plain Android SharedPreferences XML subset. */
class NovaPrefsException(message: String) : Exception(message)

/**
 * Pure JVM representation of the values in a Nova Launcher `nova.xml` backup file.
 * Works on Android and in JVM unit tests.
 */
data class NovaPrefs(val values: Map<String, NovaPref>) {

    fun string(key: String): String? = values[key]?.value

    fun int(key: String): Int? = values[key]?.value?.trim()?.toIntOrNull()

    fun boolean(key: String): Boolean? = when (values[key]?.value?.trim()?.lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }

    val size: Int get() = values.size
}

object NovaPrefsParser {

    /** `nova.xml` is a small settings file. Anything larger is rejected before parsing. */
    const val MAX_BYTES = 4L * 1024 * 1024

    private val ALLOWED_TYPES = setOf("string", "int", "long", "float", "double", "boolean", "set")
    private val FORBIDDEN_XML = Regex("(?i)<!\\s*(DOCTYPE|ENTITY)\\b")

    fun parse(input: InputStream): NovaPrefs {
        val bytes = readBounded(input)
        rejectDoctype(bytes)
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            isValidating = false
            runCatching { isXIncludeAware = false }
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "") }
            runCatching { setAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "") }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        val root = doc.documentElement ?: throw NovaPrefsException("nova.xml has no root element")
        if (root.tagName != "map") {
            throw NovaPrefsException("nova.xml is not a Nova preferences file (root is <${root.tagName}>)")
        }
        val result = LinkedHashMap<String, NovaPref>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) ?: continue
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val element = node as Element
            val name = element.getAttribute("name")
            if (name.isNullOrEmpty()) continue
            val type = element.tagName
            if (type !in ALLOWED_TYPES) {
                throw NovaPrefsException("nova.xml contains an unsupported value type: <$type>")
            }
            val value = if (type == "string") {
                element.textContent ?: ""
            } else {
                element.getAttribute("value")
            }
            result[name] = NovaPref(type, value)
        }
        return NovaPrefs(result)
    }

    /** Reads at most [MAX_BYTES] and rejects a longer file instead of loading it into memory. */
    private fun readBounded(input: InputStream): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(32 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            total += read
            if (total > MAX_BYTES) {
                throw NovaPrefsException("nova.xml is larger than ${MAX_BYTES / (1024 * 1024)} MB")
            }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    /** Rejects DTD and entity declarations before the XML parser sees them. */
    private fun rejectDoctype(bytes: ByteArray) {
        val utf8 = String(bytes, Charsets.UTF_8)
        if (FORBIDDEN_XML.containsMatchIn(utf8)) {
            throw NovaPrefsException("nova.xml contains a DTD or entity declaration, which is not allowed")
        }
        // A UTF-16 file can hide ASCII markup from the UTF-8 scan. Nova writes UTF-8, so reject
        // UTF-16 byte order marks and raw NUL bytes instead of trying to parse them.
        if (bytes.size >= 2) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if ((b0 == 0xFE && b1 == 0xFF) || (b0 == 0xFF && b1 == 0xFE)) {
                throw NovaPrefsException("nova.xml uses an unsupported text encoding")
            }
        }
        if (bytes.any { it == 0.toByte() }) {
            throw NovaPrefsException("nova.xml uses an unsupported text encoding")
        }
    }
}
