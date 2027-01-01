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
package app.lawnchair.slingshot.backup

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import app.lawnchair.backup.BackupPreview
import app.lawnchair.backup.LawnchairBackup
import app.lawnchair.slingshot.categories.DrawerGroupsCodec
import app.lawnchair.slingshot.extras.RestoreInPlacePatcher
import app.lawnchair.slingshot.extras.StickerStore
import app.lawnchair.slingshot.stack.WidgetStackBackup
import app.lawnchair.slingshot.stack.WidgetStackCodec
import app.lawnchair.slingshot.home.FreePlacementBackupExporter
import app.lawnchair.slingshot.home.FreePlacementCodec
import app.lawnchair.slingshot.home.IconGroupBackupExporter
import app.lawnchair.slingshot.home.IconGroupCodec
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.usage.PredictionRuleBackupExporter
import app.lawnchair.usage.PredictionRuleCodec
import com.android.launcher3.BuildConfig
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Slingshot's own backup format: `.slingshotbackup`.
 *
 * It is a ZIP file that holds:
 *  - `manifest.json` – format name, format version, app version, build number, time and contents
 *  - `widget_stacks.json` – readable copy of widget stack pages (2.0.6); optional on restore
 *  - `icon_groups.json` – readable copy of icon groups and their ordered apps (2.0.7); optional
 *  - `prediction_rules.json` – readable copy of app prediction rules (2.0.11) and custom rules (2.0.19); optional
 *  - `small_wins.json` – readable copy of the 2.0.13 settings (pure black, immersive,
 *    dark theme schedule, folder swipe, face-down screen off, drawer letter index); optional
 *  - `backup.zip` – the launcher layout database, settings and optional wallpaper/screenshot
 *
 * Learned prediction data (launch counts, launch times, learned places) stays in a private
 * preferences file on the phone and is NOT part of a backup.
 *
 * The layout and settings payload reuses Lawnchair's well-tested staged restore, so a restore
 * is applied on the next launcher start and is all or nothing.
 */
object SlingshotBackup {
    const val EXTENSION = "slingshotbackup"
    const val MIME_TYPE = "application/zip"
    const val FORMAT_NAME = "slingshot-backup"
    const val FORMAT_VERSION = 1
    const val MANIFEST_ENTRY = "manifest.json"
    const val PAYLOAD_ENTRY = "backup.zip"

    private const val TAG = "SlingshotBackup"

    data class Manifest(
        val format: String,
        val version: Int,
        val appVersion: String,
        val versionCode: Int,
        val createdAt: Long,
        val contents: Int,
    ) {
        fun isValid(): Boolean = format == FORMAT_NAME && version == FORMAT_VERSION
    }

    fun generateFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm").format(Date())
        return "Slingshot_Backup_$stamp.$EXTENSION"
    }

    fun manifestJson(contents: Int, createdAt: Long = System.currentTimeMillis()): String = buildString {
        append('{')
        append("\"format\":\"").append(FORMAT_NAME).append("\",")
        append("\"version\":").append(FORMAT_VERSION).append(',')
        append("\"appVersion\":\"").append(BuildConfig.VERSION_NAME).append("\",")
        append("\"versionCode\":").append(BuildConfig.VERSION_CODE).append(',')
        append("\"createdAt\":").append(createdAt).append(',')
        append("\"contents\":").append(contents)
        append('}')
    }

    fun parseManifest(text: String): Manifest? = runCatching {
        val obj = Json.parseToJsonElement(text).jsonObject
        Manifest(
            format = obj["format"]?.jsonPrimitive?.content ?: return null,
            version = obj["version"]?.jsonPrimitive?.intOrNull ?: return null,
            appVersion = obj["appVersion"]?.jsonPrimitive?.content ?: "",
            versionCode = obj["versionCode"]?.jsonPrimitive?.intOrNull ?: 0,
            createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: 0L,
            contents = obj["contents"]?.jsonPrimitive?.intOrNull ?: 1,
        ).takeIf { it.isValid() }
    }.getOrNull()

    suspend fun create(
        context: Context,
        uri: Uri,
        contents: Int,
        screenshot: Bitmap,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "slingshot_payload_${System.nanoTime()}.zip")
        try {
            LawnchairBackup.create(context, contents, screenshot, Uri.EMPTY, temp)
            val output = context.contentResolver.openOutputStream(uri)
                ?: error("Cannot open output file")
            output.use { os ->
                ZipOutputStream(os.buffered()).use { zip ->
                    zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                    zip.write(manifestJson(contents).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(WidgetStackCodec.ENTRY))
                    zip.write(WidgetStackBackup.exportJson(context).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(IconGroupCodec.ENTRY))
                    zip.write(IconGroupBackupExporter.exportJson(context).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(PredictionRuleCodec.ENTRY))
                    zip.write(PredictionRuleBackupExporter.exportJson(context).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(SmallWinsSettings.JSON_ENTRY))
                    zip.write(SmallWinsSettings.encodeJson(SmallWinsSettings.values(context)).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(FreePlacementCodec.ENTRY))
                    zip.write(FreePlacementBackupExporter.exportJson(context).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(DrawerGroupsCodec.ENTRY))
                    zip.write(DrawerGroupsBackup.exportJson(context).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry(StickerStore.ENTRY))
                    zip.write(StickerStore.exportJson(context).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                    StickerStore.writeFiles(context, zip)
                    zip.putNextEntry(ZipEntry(PAYLOAD_ENTRY))
                    temp.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to create Slingshot backup", t)
            Result.failure(t)
        } finally {
            temp.delete()
        }
    }

    /**
     * Reads a `.slingshotbackup` file, checks its manifest, stages the layout and settings, and
     * returns the parsed manifest. The caller restarts the launcher to apply the restore.
     */
    suspend fun restore(
        context: Context,
        uri: Uri,
        restoreInPlace: Boolean = false,
    ): Result<Manifest> = withContext(Dispatchers.IO) {
        val archive = File(context.cacheDir, "slingshot_restore_${System.nanoTime()}.archive")
        val payload = File(context.cacheDir, "slingshot_restore_${System.nanoTime()}.zip")
        try {
            // Stage the picked file first so the ZIP central directory (including Unix symlink
            // modes) can be checked before any entry is unpacked. The copy itself is bounded.
            context.contentResolver.openInputStream(uri)?.use { input ->
                archive.outputStream().use { out ->
                    ZipSafety.copyLimited(
                        input,
                        out,
                        ZipSafety.MAX_ARCHIVE_BYTES,
                        ZipBudget(ZipSafety.MAX_ARCHIVE_BYTES),
                    )
                }
            } ?: error("Cannot open backup file")
            val archiveContents = SlingshotArchiveReader.read(archive, payload)
            val stacksJson = archiveContents.stacksJson
            val groupsJson = archiveContents.groupsJson
            val rulesJson = archiveContents.rulesJson
            val smallWinsJson = archiveContents.smallWinsJson
            val freePlacementJson = archiveContents.freePlacementJson
            val drawerGroupsJson = archiveContents.drawerGroupsJson
            val parsed = archiveContents.manifestJson?.let { parseManifest(it) }
                ?: error("Missing or unsupported manifest")
            check(payload.exists()) { "Missing backup payload" }
            // Slingshot 2.0.33: optional in-place widget ids, then the normal staged restore.
            RestoreInPlacePatcher.patchPayload(context, payload, restoreInPlace)
            // 2.0.6 and newer: validate the readable stack entry when present. The stack rows are
            // also restored with launcher.db by the staged restore below.
            stacksJson?.let { text ->
                val stacks = WidgetStackCodec.decode(text)
                if (stacks == null) {
                    Log.w(TAG, "Ignoring unreadable widget_stacks.json; restoring launcher.db only")
                } else {
                    Log.d(TAG, "Backup has ${stacks.size} widget stack(s)")
                }
            }
            // 2.0.7 and newer: validate the readable icon group entry when present. Older
            // backups without it restore as before.
            groupsJson?.let { text ->
                val groups = IconGroupCodec.decode(text)
                if (groups == null) {
                    Log.w(TAG, "Ignoring unreadable icon_groups.json; restoring launcher.db only")
                } else {
                    val missing = groups.sumOf { group ->
                        group.apps.count { it.state == app.lawnchair.slingshot.home.IconGroupAppState.MISSING }
                    }
                    Log.d(TAG, "Backup has ${groups.size} icon group(s), $missing missing app(s)")
                }
            }
            // 2.0.11 and newer: validate the readable prediction rules entry when present.
            // Older backups without it restore as before and simply have no rules.
            val rules = PredictionRuleCodec.decodeBackupEntry(rulesJson)
            val customRules = PredictionRuleCodec.decodeAutomationBackupEntry(rulesJson)
            if (rules == null || customRules == null) {
                Log.w(TAG, "Ignoring unreadable prediction_rules.json; restoring launcher.db only")
            } else {
                Log.d(TAG, "Backup has ${rules.size} prediction rule(s) and ${customRules.size} custom rule(s)")
            }
            // 2.0.13 and newer: restore the small settings from the readable JSON entry.
            // Older backups without it restore as before and leave the current values alone.
            val smallWins = SmallWinsSettings.decodeJson(smallWinsJson)
            if (smallWins == null) {
                if (smallWinsJson != null) Log.w(TAG, "Ignoring unreadable small_wins.json")
            } else {
                SmallWinsSettings.setValues(context, smallWins)
                Log.d(TAG, "Backup has the 2.0.13 small settings")
            }
            // Slingshot 2.0.33: restore home screen stickers from the same backup file.
            runCatching {
                java.util.zip.ZipFile(archive).use { zip ->
                    val entry = zip.getEntry(StickerStore.ENTRY)
                    if (entry != null) {
                        val json = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                        StickerStore.restoreJson(context, json, zip)
                    }
                }
            }
            // Free placement: the same values are in the favorites rows of launcher.db. This
            // readable entry is validated here and ignored when unreadable, like the others.
            freePlacementJson?.let { text ->
                val free = FreePlacementCodec.decode(text)
                if (free == null) {
                    Log.w(TAG, "Ignoring unreadable free_placement.json; restoring launcher.db only")
                } else {
                    Log.d(TAG, "Backup has ${free.size} free-placed item(s)")
                }
            }
            // Tabs, folders, placement, per-app default flags and auto-place rules: apply the
            // readable entry when present. The same data also travels in slingshot_groups.xml
            // inside the staged payload, which covers older backups without this entry.
            drawerGroupsJson?.let { text ->
                if (DrawerGroupsBackup.applyJson(context, text)) {
                    Log.d(TAG, "Backup has " + (DrawerGroupsCodec.decode(text)?.groups?.size ?: 0) + " drawer group(s)")
                } else {
                    Log.w(TAG, "Ignoring unreadable drawer_groups.json; restoring payload only")
                }
            }
            val backup = LawnchairBackup(context, Uri.EMPTY, payload)
            backup.readInfoAndPreview()
            val contents = LawnchairBackup.INCLUDE_LAYOUT_AND_SETTINGS or
                (backup.info.contents and LawnchairBackup.INCLUDE_WALLPAPER)
            backup.restore(contents)
            Result.success(parsed)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to restore Slingshot backup", t)
            Result.failure(t)
        } finally {
            archive.delete()
            payload.delete()
        }
    }

    /**
     * Reads a `.slingshotbackup` file and returns what it contains, without changing anything on
     * the phone. Uses the same ZIP safety checks as [restore]. Bad files return a failure.
     */
    suspend fun preview(context: Context, uri: Uri): Result<BackupPreview> = withContext(Dispatchers.IO) {
        val archive = File(context.cacheDir, "slingshot_preview_${System.nanoTime()}.archive")
        val payload = File(context.cacheDir, "slingshot_preview_${System.nanoTime()}.zip")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                archive.outputStream().use { out ->
                    ZipSafety.copyLimited(
                        input,
                        out,
                        ZipSafety.MAX_ARCHIVE_BYTES,
                        ZipBudget(ZipSafety.MAX_ARCHIVE_BYTES),
                    )
                }
            } ?: error("Cannot open backup file")
            val contents = SlingshotArchiveReader.read(archive, payload)
            val manifest = contents.manifestJson?.let { parseManifest(it) }
                ?: error("Missing or unsupported manifest")
            check(payload.exists()) { "Missing backup payload" }
            val backup = LawnchairBackup(context, Uri.EMPTY, payload)
            backup.readInfoAndPreview()
            val readable = BackupPreview.fromReadable(
                stacksJson = contents.stacksJson,
                groupsJson = contents.groupsJson,
                rulesJson = contents.rulesJson,
                freePlacementJson = contents.freePlacementJson,
                smallWinsJson = contents.smallWinsJson,
                drawerGroupsJson = contents.drawerGroupsJson,
            )
            val merged = (backup.preview ?: BackupPreview())
                .mergeReadable(readable)
                .copy(appVersion = manifest.appVersion.takeIf { it.isNotBlank() })
            Result.success(merged)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to read Slingshot backup preview", t)
            Result.failure(t)
        } finally {
            archive.delete()
            payload.delete()
        }
    }

    /** Returns true when the manifest text describes a supported Slingshot backup. */
    fun isSupportedManifest(text: String): Boolean = parseManifest(text) != null
}
