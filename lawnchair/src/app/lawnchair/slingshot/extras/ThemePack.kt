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
package app.lawnchair.slingshot.extras

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import app.lawnchair.preferences2.PreferenceManager2
import com.android.launcher3.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Slingshot 2.0.33 theme packs. A `.slingshottheme` file is a ZIP in the same family as
 * `.slingshotbackup` (manifest.json + one data entry). It holds only look settings:
 * grid, icons, folders, dock, page effects and colours. No app list or personal data is inside.
 */
object ThemePack {
    const val EXTENSION = "slingshottheme"
    const val MIME_TYPE = "application/zip"
    const val FORMAT_NAME = "slingshot-theme"
    const val FORMAT_VERSION = 1
    const val MANIFEST_ENTRY = "manifest.json"
    const val THEME_ENTRY = "theme.json"

    private const val MAX_BYTES = 2 * 1024 * 1024

    private val THEME_HINTS = listOf(
        "grid", "column", "row", "icon", "folder", "dock", "hotseat", "theme",
        "effect", "color", "colour", "blur", "wallpaper", "label", "shape",
        "themed", "background", "style", "padding", "bar", "dark", "pure_black",
    )

    private val SHARED_PREFS_FILES = listOf(
        "slingshot_app_categories",
        "slingshot_drawer_tabs",
        "slingshot_small_wins",
        "slingshot_subgrid",
        "slingshot_dock_search",
        "slingshot_free_placement",
        "slingshot_live_cards",
    )

    data class Summary(
        val appVersion: String,
        val entries: Int,
        val sections: List<String>,
    )

    fun generateFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date())
        return "Slingshot_Theme_$stamp.$EXTENSION"
    }

    private fun isThemeKey(name: String): Boolean {
        val lower = name.lowercase(Locale.US)
        return THEME_HINTS.any { it in lower }
    }

    private fun sectionOf(name: String): String {
        val lower = name.lowercase(Locale.US)
        return when {
            "icon" in lower || "label" in lower || "themed" in lower || "shape" in lower -> "Icons"
            "folder" in lower -> "Folders"
            "dock" in lower || "hotseat" in lower -> "Dock"
            "effect" in lower || "blur" in lower -> "Page effects"
            "grid" in lower || "column" in lower || "row" in lower || "padding" in lower -> "Grid"
            "color" in lower || "colour" in lower || "theme" in lower || "dark" in lower -> "Colours"
            else -> "Other look settings"
        }
    }

    private suspend fun buildThemeJson(context: Context): JSONObject {
        val root = JSONObject()
        root.put("format", FORMAT_NAME)
        root.put("version", FORMAT_VERSION)
        root.put("createdAt", System.currentTimeMillis())

        val ds = JSONArray()
        val prefs = PreferenceManager2.getInstance(context).preferencesDataStore.data.first()
        val sections = sortedSetOf<String>()
        for ((key, value) in prefs.asMap()) {
            val name = key.name
            if (!isThemeKey(name)) continue
            val item = JSONObject()
            item.put("name", name)
            when (value) {
                is Boolean -> { item.put("type", "boolean"); item.put("value", value) }
                is Int -> { item.put("type", "int"); item.put("value", value) }
                is Long -> { item.put("type", "long"); item.put("value", value) }
                is Float -> { item.put("type", "float"); item.put("value", value.toDouble()) }
                is String -> { item.put("type", "string"); item.put("value", value) }
                is Set<*> -> {
                    item.put("type", "string_set")
                    item.put("value", JSONArray(value.map { it.toString() }))
                }
                else -> continue
            }
            ds.put(item)
            sections += sectionOf(name)
        }

        val shared = JSONObject()
        for (file in SHARED_PREFS_FILES) {
            val sp = context.getSharedPreferences(file, Context.MODE_PRIVATE)
            if (sp.all.isEmpty()) continue
            val obj = JSONObject()
            for ((key, value) in sp.all) {
                when (value) {
                    is Boolean -> obj.put(key, JSONObject().put("type", "boolean").put("value", value))
                    is Int -> obj.put(key, JSONObject().put("type", "int").put("value", value))
                    is Long -> obj.put(key, JSONObject().put("type", "long").put("value", value))
                    is Float -> obj.put(key, JSONObject().put("type", "float").put("value", value.toDouble()))
                    is String -> obj.put(key, JSONObject().put("type", "string").put("value", value))
                    is Set<*> -> obj.put(key, JSONObject().put("type", "string_set").put("value", JSONArray(value.map { it.toString() })))
                }
            }
            shared.put(file, obj)
            if (obj.length() > 0) sections += if (file.contains("category") || file.contains("drawer")) "App drawer" else "Look details"
        }
        root.put("datastore", ds)
        root.put("shared", shared)
        root.put("sections", JSONArray(sections.toList()))
        return root
    }

    private suspend fun writePack(context: Context, output: java.io.OutputStream): Int = withContext(Dispatchers.IO) {
        val theme = buildThemeJson(context)
        val manifest = JSONObject()
            .put("format", FORMAT_NAME)
            .put("version", FORMAT_VERSION)
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("versionCode", BuildConfig.VERSION_CODE)
            .put("createdAt", System.currentTimeMillis())
            .put("contents", "settings-only")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(THEME_ENTRY))
            zip.write(theme.toString().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        theme.optJSONArray("datastore")?.length() ?: 0
    }

    /** Writes the pack to the file the user picked. */
    suspend fun export(context: Context, uri: Uri): Result<Int> = runCatching {
        val out = context.contentResolver.openOutputStream(uri) ?: error("Cannot open output file")
        out.use { writePack(context, it) }
    }

    /** Writes the pack to a cache file for Android's share sheet. */
    suspend fun exportToCache(context: Context): Result<File> = runCatching {
        val dir = File(context.cacheDir, "themes").apply { mkdirs() }
        val file = File(dir, generateFileName())
        file.outputStream().use { writePack(context, it) }
        file
    }

    private suspend fun readEntries(context: Context, uri: Uri): Pair<JSONObject, JSONObject> = withContext(Dispatchers.IO) {
        var manifest: JSONObject? = null
        var theme: JSONObject? = null
        var total = 0
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val bytes = readLimited(zip, MAX_BYTES - total)
                    total += bytes.size
                    if (entry.name == MANIFEST_ENTRY) {
                        manifest = JSONObject(String(bytes, Charsets.UTF_8))
                    } else if (entry.name == THEME_ENTRY) {
                        theme = JSONObject(String(bytes, Charsets.UTF_8))
                    }
                    zip.closeEntry()
                }
            }
        } ?: error("Cannot open theme file")
        val m = manifest ?: error("Missing manifest")
        val t = theme ?: error("Missing theme data")
        check(m.optString("format") == FORMAT_NAME && m.optInt("version") == FORMAT_VERSION) {
            "Not a supported Slingshot theme pack"
        }
        check(t.optString("format") == FORMAT_NAME) { "Theme data is not valid" }
        m to t
    }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
        check(limit >= 0) { "Theme file is too large" }
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var read = 0
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            read += n
            check(read <= limit && read <= MAX_BYTES) { "Theme file is too large" }
            buffer.write(chunk, 0, n)
        }
        return buffer.toByteArray()
    }

    private fun summary(manifest: JSONObject, theme: JSONObject): Summary {
        val sections = theme.optJSONArray("sections")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }
        }.orEmpty()
        val dsCount = theme.optJSONArray("datastore")?.length() ?: 0
        val shared = theme.optJSONObject("shared")
        val sharedCount = shared?.keys()?.asSequence()?.sumOf { key ->
            shared.optJSONObject(key)?.length() ?: 0
        } ?: 0
        return Summary(
            appVersion = manifest.optString("appVersion"),
            entries = dsCount + sharedCount,
            sections = sections,
        )
    }

    /** Reads a theme pack and describes it without changing any setting. */
    suspend fun preview(context: Context, uri: Uri): Result<Summary> = runCatching {
        val (manifest, theme) = readEntries(context, uri)
        summary(manifest, theme)
    }

    /** Applies the settings from a theme pack. Launcher restart shows every change. */
    suspend fun import(context: Context, uri: Uri): Result<Summary> = runCatching {
        val (manifest, theme) = readEntries(context, uri)
        val entries = theme.optJSONArray("datastore") ?: JSONArray()
        val toApply = ArrayList<Pair<Preferences.Key<Any>, Any>>()
        for (i in 0 until entries.length()) {
            val item = entries.optJSONObject(i) ?: continue
            val name = item.optString("name")
            if (!isThemeKey(name)) continue
            @Suppress("UNCHECKED_CAST")
            val key = runCatching {
                Preferences.Key::class.java
                    .getDeclaredConstructor(String::class.java)
                    .apply { isAccessible = true }
                    .newInstance(name) as Preferences.Key<Any>
            }.getOrNull() ?: continue
            val value: Any = when (item.optString("type")) {
                "boolean" -> item.optBoolean("value")
                "int" -> item.optInt("value")
                "long" -> item.optLong("value")
                "float" -> item.optDouble("value").toFloat()
                "string" -> item.optString("value")
                "string_set" -> {
                    val arr = item.optJSONArray("value") ?: JSONArray()
                    (0 until arr.length()).map { arr.optString(it) }.toSet()
                }
                else -> continue
            }
            toApply.add(Pair(key, value))
        }
        if (toApply.isNotEmpty()) {
            PreferenceManager2.getInstance(context).preferencesDataStore.edit { prefs ->
                for ((key, value) in toApply) {
                    @Suppress("UNCHECKED_CAST")
                    prefs[key as Preferences.Key<Any>] = value
                }
            }
        }
        theme.optJSONObject("shared")?.let { shared ->
            for (file in SHARED_PREFS_FILES) {
                val obj = shared.optJSONObject(file) ?: continue
                val editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit()
                for (key in obj.keys().asSequence().toList()) {
                    val item = obj.optJSONObject(key) ?: continue
                    when (item.optString("type")) {
                        "boolean" -> editor.putBoolean(key, item.optBoolean("value"))
                        "int" -> editor.putInt(key, item.optInt("value"))
                        "long" -> editor.putLong(key, item.optLong("value"))
                        "float" -> editor.putFloat(key, item.optDouble("value").toFloat())
                        "string" -> editor.putString(key, item.optString("value"))
                        "string_set" -> {
                            val arr = item.optJSONArray("value") ?: JSONArray()
                            editor.putStringSet(key, (0 until arr.length()).map { arr.optString(it) }.toSet())
                        }
                    }
                }
                editor.apply()
            }
        }
        summary(manifest, theme)
    }
}
