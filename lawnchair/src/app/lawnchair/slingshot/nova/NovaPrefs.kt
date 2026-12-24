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

import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

/** A value read from a Nova `nova.xml` preferences file. */
data class NovaPref(val type: String, val value: String)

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

    fun parse(input: InputStream): NovaPrefs {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(input)
        val root = doc.documentElement ?: return NovaPrefs(emptyMap())
        val result = LinkedHashMap<String, NovaPref>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) ?: continue
            if (node.nodeType != org.w3c.dom.Node.ELEMENT_NODE) continue
            val element = node as org.w3c.dom.Element
            val name = element.getAttribute("name")
            if (name.isNullOrEmpty()) continue
            val type = element.tagName
            val value = if (type == "string") {
                element.textContent ?: ""
            } else {
                element.getAttribute("value")
            }
            result[name] = NovaPref(type, value)
        }
        return NovaPrefs(result)
    }
}
