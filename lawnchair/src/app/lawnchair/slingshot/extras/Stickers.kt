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
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import androidx.core.content.FileProvider
import app.lawnchair.LawnchairLauncher
import com.android.launcher3.CellLayout
import com.android.launcher3.Utilities
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

/** One image sticker placed on a home screen page. Coordinates are 0..1 of the page. */
data class Sticker(
    val id: String,
    val file: String,
    val page: Int,
    val x: Float,
    val y: Float,
    val scale: Float,
    val rotation: Float,
)

/** Slingshot 2.0.33 local sticker store. Images live in app files, never on a server. */
object StickerStore {
    const val PREFS = "slingshot_stickers"
    private const val KEY = "items"
    const val DIR = "stickers"
    const val ENTRY = "stickers.json"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun dir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    fun all(context: Context): List<Sticker> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val file = o.optString("file")
                if (file.isBlank() || !File(dir(context), file).exists()) return@mapNotNull null
                Sticker(
                    id = o.optString("id"),
                    file = file,
                    page = o.optInt("page", 0),
                    x = o.optDouble("x", 0.5).toFloat(),
                    y = o.optDouble("y", 0.5).toFloat(),
                    scale = o.optDouble("scale", 1.0).toFloat(),
                    rotation = o.optDouble("rotation", 0.0).toFloat(),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveAll(context: Context, stickers: List<Sticker>) {
        val arr = JSONArray()
        stickers.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("file", s.file)
                    .put("page", s.page)
                    .put("x", s.x.toDouble())
                    .put("y", s.y.toDouble())
                    .put("scale", s.scale.toDouble())
                    .put("rotation", s.rotation.toDouble()),
            )
        }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }

    /** Copies the picked image into app storage and adds it as a sticker. */
    fun addFromUri(context: Context, uri: Uri, page: Int = 0): Sticker? {
        return runCatching {
            val original = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return null
            val maxSide = 512
            val ratio = minOf(1f, maxSide.toFloat() / maxOf(original.width, original.height).coerceAtLeast(1))
            val bitmap = if (ratio < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * ratio).toInt().coerceAtLeast(1),
                    (original.height * ratio).toInt().coerceAtLeast(1),
                    true,
                )
            } else {
                original
            }
            val id = "sticker_${System.nanoTime()}"
            val file = File(dir(context), "$id.png")
            file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            val sticker = Sticker(id, file.name, page, 0.5f, 0.5f, 1f, 0f)
            saveAll(context, all(context) + sticker)
            sticker
        }.getOrNull()
    }

    fun move(context: Context, id: String, x: Float, y: Float, scale: Float? = null, rotation: Float? = null) {
        val next = all(context).map {
            if (it.id == id) {
                it.copy(
                    x = x.coerceIn(0f, 1f),
                    y = y.coerceIn(0f, 1f),
                    scale = scale ?: it.scale,
                    rotation = rotation ?: it.rotation,
                )
            } else {
                it
            }
        }
        saveAll(context, next)
    }

    fun remove(context: Context, id: String) {
        all(context).firstOrNull { it.id == id }?.let { File(dir(context), it.file).delete() }
        saveAll(context, all(context).filterNot { it.id == id })
    }

    fun exportJson(context: Context): String {
        val arr = JSONArray()
        all(context).forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("file", s.file)
                    .put("page", s.page)
                    .put("x", s.x.toDouble())
                    .put("y", s.y.toDouble())
                    .put("scale", s.scale.toDouble())
                    .put("rotation", s.rotation.toDouble()),
            )
        }
        return arr.toString()
    }

    fun restoreJson(context: Context, json: String?, archive: ZipFile) {
        val stickers = runCatching {
            val arr = JSONArray(json ?: return)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val file = o.optString("file").substringAfterLast('/')
                if (file.isBlank()) return@mapNotNull null
                Sticker(
                    id = o.optString("id").ifBlank { file },
                    file = file,
                    page = o.optInt("page", 0),
                    x = o.optDouble("x", 0.5).toFloat(),
                    y = o.optDouble("y", 0.5).toFloat(),
                    scale = o.optDouble("scale", 1.0).toFloat(),
                    rotation = o.optDouble("rotation", 0.0).toFloat(),
                )
            }
        }.getOrDefault(emptyList())
        if (stickers.isEmpty()) return
        val targetDir = dir(context)
        stickers.forEach { s ->
            val entry = archive.getEntry("stickers/${s.file}") ?: archive.getEntry("stickers\\${s.file}") ?: return@forEach
            runCatching {
                archive.getInputStream(entry).use { input ->
                    File(targetDir, s.file).outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        val existing = all(context).filterNot { e -> stickers.any { it.id == e.id } }
        saveAll(context, existing + stickers)
    }

    fun writeFiles(context: Context, zip: ZipOutputStream) {
        all(context).forEach { s ->
            val file = File(dir(context), s.file)
            if (!file.exists()) return@forEach
            zip.putNextEntry(ZipEntry("stickers/${s.file}"))
            file.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}

/** Draws saved stickers over a home screen page without taking touches from icons. */
class StickerOverlayView(context: Context) : View(context) {
    private val stickers = StickerStore.all(context)
    private val bitmaps = HashMap<String, Bitmap?>()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val page = (tag as? Int) ?: 0
        val base = minOf(width, height) * 0.28f
        for (sticker in stickers) {
            if (sticker.page != page) continue
            val bitmap = bitmaps.getOrPut(sticker.file) {
                BitmapFactory.decodeFile(File(StickerStore.dir(context), sticker.file).path)
            } ?: continue
            val scale = sticker.scale.coerceIn(0.3f, 3f) * base / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            val cx = sticker.x * width
            val cy = sticker.y * height
            val save = canvas.save()
            canvas.rotate(sticker.rotation, cx, cy)
            canvas.drawBitmap(bitmap, cx - w / 2f, cy - h / 2f, null)
            canvas.restoreToCount(save)
        }
    }

    companion object {
        const val TAG = "slingshot_sticker_overlay"

        fun install(workspace: com.android.launcher3.Workspace<*>?, context: Context) {
            workspace ?: return
            if (!ExtrasPrefs.stickers(context) || StickerStore.all(context).isEmpty()) return
            for (index in 0 until workspace.pageCount) {
                val page = workspace.getPageAt(index) as? CellLayout ?: continue
                val existing = page.findViewWithTag<View>(TAG)
                if (existing != null) page.removeView(existing)
                val overlay = StickerOverlayView(context).apply { tag = index }
                page.addView(
                    overlay,
                    ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
                )
            }
        }
    }
}

/** "Share home screen picture": draws the current home screen and opens Android's share sheet. */
object HomeScreenPicture {
    fun capture(context: Context): Bitmap? {
        val launcher = LawnchairLauncher.instance ?: return null
        val view: View = launcher.workspace ?: return null
        if (view.width <= 0 || view.height <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            bitmap
        }.getOrNull()
    }

    fun share(context: Context, bitmap: Bitmap): Boolean = runCatching {
        val dir = File(context.cacheDir, "pictures").apply { mkdirs() }
        val file = File(dir, "slingshot_home_${System.nanoTime()}.png")
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(send, "Share home screen picture").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        true
    }.getOrDefault(false)
}
