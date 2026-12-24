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
package app.lawnchair.slingshot.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Pure update logic: parse a GitHub release JSON and compare build numbers. */
data class ReleaseInfo(
    val tag: String,
    val version: String,
    val versionCode: Int,
    val apkUrl: String?,
    val apkName: String?,
    val body: String,
    val htmlUrl: String,
)

object ReleaseParser {
    const val REPO_OWNER = "dirtymangotini-byte"
    const val REPO_NAME = "slingshot-launcher"
    const val RELEASES_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    fun parseReleaseJson(json: String): ReleaseInfo? = runCatching {
        val obj = Json.parseToJsonElement(json).jsonObject
        if (obj["message"]?.jsonPrimitive?.content == "Not Found") return null
        val tag = obj["tag_name"]?.jsonPrimitive?.content ?: return null
        val body = obj["body"]?.jsonPrimitive?.content ?: ""
        val assets = obj["assets"]?.jsonArray ?: return null
        val apk = assets.map { it.jsonObject }.firstOrNull {
            it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true
        }
        val version = tag.removePrefix("v").removePrefix("V")
        ReleaseInfo(
            tag = tag,
            version = version,
            versionCode = parseBuildNumber(body),
            apkUrl = apk?.get("browser_download_url")?.jsonPrimitive?.content,
            apkName = apk?.get("name")?.jsonPrimitive?.content,
            body = body,
            htmlUrl = obj["html_url"]?.jsonPrimitive?.content ?: "",
        )
    }.getOrNull()

    /** Release bodies written by the workflow contain a line `versionCode: <n>`. */
    fun parseBuildNumber(body: String): Int {
        val code = Regex("(?i)versionCode\\s*[:=]\\s*(\\d+)").find(body)?.groupValues?.get(1)?.toIntOrNull()
        if (code != null) return code
        return Regex("(?i)build\\s*[:=]\\s*(\\d+)").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    /**
     * Returns true when [remote] is newer than the running app.
     * The build number is compared first. If a release has no build number, the version name
     * (semantic version) is compared instead.
     */
    fun isNewer(remoteCode: Int, remoteVersion: String, currentCode: Int, currentVersion: String): Boolean {
        if (remoteCode > 0) return remoteCode > currentCode
        return compareVersions(remoteVersion, currentVersion) > 0
    }

    /** Compares dotted versions numerically. Returns 1, 0 or -1. */
    fun compareVersions(a: String, b: String): Int {
        val pa = a.split("-", "+").first().split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.split("-", "+").first().split(".").map { it.toIntOrNull() ?: 0 }
        val size = maxOf(pa.size, pb.size)
        for (i in 0 until size) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return if (x > y) 1 else -1
        }
        return 0
    }

    fun apkAssetName(version: String): String = "slingshot-$version-debug.apk"
}
