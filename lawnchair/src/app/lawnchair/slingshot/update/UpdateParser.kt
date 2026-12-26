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

import java.io.File
import java.net.URI
import java.security.MessageDigest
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
    /** GitHub asset digest, for example `sha256:0123...`. Missing on old releases. */
    val apkDigest: String? = null,
)

/**
 * Slingshot 2.0.28: decides when the settings page shows the update banner. The banner only
 * appears for a release the update flow can check, name and download: a newer build with a
 * build number, a version name and a usable APK link and digest. An installed build the check
 * cannot name (build 0 or an empty version name) never shows the banner.
 */
object UpdateBannerPolicy {
    fun releaseFor(status: SlingshotUpdater.UpdateStatus?): ReleaseInfo? {
        status ?: return null
        if (!status.isNewer) return null
        if (status.currentVersionCode <= 0 || status.currentVersionName.isBlank()) return null
        val release = status.release ?: return null
        if (release.version.isBlank() || release.versionCode <= 0) return null
        if (ReleaseParser.downloadUrlProblem(release.apkUrl) != null) return null
        if (ReleaseParser.digestProblem(release.apkDigest) != null) return null
        return release
    }
}

object ReleaseParser {
    const val REPO_OWNER = "dirtymangotini-byte"
    const val REPO_NAME = "slingshot-launcher"
    const val RELEASES_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    /** Largest update APK accepted, in bytes. */
    const val MAX_APK_BYTES = 160L * 1024 * 1024

    /** Most redirects followed while downloading one asset. */
    const val MAX_REDIRECTS = 5

    /** Hosts GitHub uses for release downloads and their redirects. */
    val RELEASE_REDIRECT_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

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
            apkDigest = apk?.get("digest")?.jsonPrimitive?.content,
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

    /**
     * Returns a plain reason when [url] is not an https asset link under this app's own GitHub
     * releases path. Returns null when the URL is acceptable.
     */
    fun downloadUrlProblem(url: String?): String? {
        if (url.isNullOrBlank()) return "Release has no APK asset"
        val uri = runCatching { URI(url) }.getOrNull() ?: return "Release APK link is not a valid URL"
        if (!"https".equals(uri.scheme, ignoreCase = true)) {
            return "Release APK link is not https; download refused"
        }
        if (uri.userInfo != null) return "Release APK link has an unexpected user name; download refused"
        if (uri.port != -1 && uri.port != 443) return "Release APK link has an unexpected port; download refused"
        val host = uri.host?.lowercase() ?: return "Release APK link has no host; download refused"
        if (host != "github.com") return "Release APK link is not on github.com; download refused"
        val path = uri.rawPath ?: ""
        val prefix = "/$REPO_OWNER/$REPO_NAME/releases/download/"
        if (!path.startsWith(prefix)) {
            return "Release APK link is not under this app's GitHub releases; download refused"
        }
        return null
    }

    /**
     * Returns a plain reason when a redirect from [previousUrl] to [location] leaves https or
     * the GitHub download hosts. Returns null when the redirect is acceptable.
     */
    fun redirectProblem(previousUrl: String, location: String?): String? {
        if (location.isNullOrBlank()) return "Update download redirected without a target; download refused"
        val base = runCatching { URI(previousUrl) }.getOrNull()
            ?: return "Update download started from an invalid URL"
        val next = runCatching { base.resolve(location) }.getOrNull()
            ?: return "Update download redirected to an invalid URL; download refused"
        if (!"https".equals(next.scheme, ignoreCase = true)) {
            return "Update download redirected away from https; download refused"
        }
        if (next.userInfo != null) return "Update download redirected to an unexpected user name; download refused"
        if (next.port != -1 && next.port != 443) return "Update download redirected to an unexpected port; download refused"
        val host = next.host?.lowercase() ?: return "Update download redirected to a host without a name; download refused"
        if (host !in RELEASE_REDIRECT_HOSTS) {
            return "Update download redirected to an unexpected host ($host); download refused"
        }
        return null
    }

    /** Parses `sha256:<64 hex digits>` into the lower-case hex value, or returns null. */
    fun parseSha256Digest(digest: String?): String? {
        val match = Regex("^sha256:([0-9a-fA-F]{64})$").matchEntire(digest?.trim().orEmpty()) ?: return null
        return match.groupValues[1].lowercase()
    }

    /** Returns a plain reason when [digest] is missing or not a SHA-256 value, or null when it is usable. */
    fun digestProblem(digest: String?): String? {
        if (digest.isNullOrBlank()) {
            return "Release asset has no SHA-256 digest; download refused"
        }
        if (parseSha256Digest(digest) == null) {
            return "Release asset digest is not a SHA-256 value; download refused"
        }
        return null
    }

    /** SHA-256 of a file as lower-case hex. */
    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Returns a plain reason when [file] does not match [digest], or null when it matches. */
    fun fileDigestProblem(file: File, digest: String?): String? {
        digestProblem(digest)?.let { return it }
        val expected = parseSha256Digest(digest) ?: return "Release asset digest is not a SHA-256 value; download refused"
        val actual = sha256Hex(file)
        if (actual != expected) {
            return "Update APK SHA-256 does not match the release asset digest; download refused"
        }
        return null
    }
}
