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
package app.lawnchair.slingshot.home

import android.content.Context
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherSettings.Favorites
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** One free-placed home item as stored in `free_placement.json` in a `.slingshotbackup`. */
data class FreePlacementRecord(
    val itemId: Int,
    val screenId: Int,
    val container: Int,
    val freeX: Int,
    val freeY: Int,
    val freeW: Int,
    val freeH: Int,
)

/**
 * Readable copy of free positions and sizes. The same values live in the favorites columns of
 * `backup.zip` and are restored from there; this entry is validated on restore and makes the
 * free layout visible in the backup file.
 */
object FreePlacementCodec {
    const val ENTRY = "free_placement.json"
    const val VERSION = 1

    fun encode(records: List<FreePlacementRecord>): String = buildJsonObject {
        put("version", VERSION)
        put(
            "items",
            buildJsonArray {
                records.forEach { record ->
                    add(
                        buildJsonObject {
                            put("id", record.itemId)
                            put("screen", record.screenId)
                            put("container", record.container)
                            put("freeX", record.freeX)
                            put("freeY", record.freeY)
                            put("freeW", record.freeW)
                            put("freeH", record.freeH)
                        },
                    )
                }
            },
        )
    }.toString()

    fun decode(text: String): List<FreePlacementRecord>? = runCatching {
        val root = Json.parseToJsonElement(text).jsonObject
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: return null
        if (version > VERSION) return null
        val items = root["items"] as? JsonArray ?: return null
        items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            FreePlacementRecord(
                itemId = obj["id"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null,
                screenId = obj["screen"]?.jsonPrimitive?.intOrNull ?: 0,
                container = obj["container"]?.jsonPrimitive?.intOrNull ?: Favorites.CONTAINER_DESKTOP,
                freeX = (obj["freeX"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, FreePlacementGeometry.MAX),
                freeY = (obj["freeY"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, FreePlacementGeometry.MAX),
                freeW = (obj["freeW"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, FreePlacementGeometry.MAX),
                freeH = (obj["freeH"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, FreePlacementGeometry.MAX),
            )
        }
    }.getOrNull()
}

/** Reads the free-placed home rows from the launcher database for the backup entry. */
object FreePlacementBackupExporter {
    fun exportJson(context: Context): String {
        val records = ArrayList<FreePlacementRecord>()
        try {
            val db = LauncherAppState.getInstance(context).model.modelDbController.db
            db.query(
                Favorites.TABLE_NAME,
                arrayOf(
                    Favorites._ID,
                    Favorites.SCREEN,
                    Favorites.CONTAINER,
                    Favorites.FREE_X,
                    Favorites.FREE_Y,
                    Favorites.FREE_W,
                    Favorites.FREE_H,
                ),
                Favorites.CONTAINER + " = ? AND " + Favorites.FREE_W + " > 0",
                arrayOf(Favorites.CONTAINER_DESKTOP.toString()),
                null,
                null,
                Favorites._ID + " ASC",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    records.add(
                        FreePlacementRecord(
                            itemId = cursor.getInt(0),
                            screenId = cursor.getInt(1),
                            container = cursor.getInt(2),
                            freeX = cursor.getInt(3),
                            freeY = cursor.getInt(4),
                            freeW = cursor.getInt(5),
                            freeH = cursor.getInt(6),
                        ),
                    )
                }
            }
        } catch (_: Throwable) {
            // No database yet: write an empty, valid entry.
        }
        return FreePlacementCodec.encode(records)
    }
}
