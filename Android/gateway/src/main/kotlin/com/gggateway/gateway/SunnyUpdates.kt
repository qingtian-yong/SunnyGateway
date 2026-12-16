package com.gggateway.gateway

import kotlinx.serialization.json.JsonArray
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Stable SunnyGateway releases use v1.4 or v1.4.1, unlike the upstream Android tags. */
object SunnyUpdates {
    private const val REPO = "qingtian-yong/SunnyGateway"
    const val RELEASES = "https://github.com/$REPO/releases"
    private val client by lazy { OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).build() }

    class Update internal constructor(val version: String) {
        val download = "$RELEASES/download/v$version/SunnyGateway-$version.apk"
        val notes = "$RELEASES/tag/v$version"
    }

    private fun parse(version: String): AppReleaseVersion? =
        AppReleaseVersion.parse(if (version.count { it == '.' } == 1) "$version.0" else version)

    @JvmStatic fun due(lastCheck: Long, now: Long): Boolean =
        lastCheck <= 0L || now < lastCheck || now - lastCheck >= TimeUnit.DAYS.toMillis(1)

    internal fun select(body: String, installed: String): Update? {
        val current = parse(installed.removeSuffix("-dev")) ?: throw IOException("Unknown installed version")
        val releases = parseJson(body) as? JsonArray ?: throw IOException("Invalid release list")
        val latest = releases.mapNotNull { release ->
            if (release["draft"].boolean != false || release["prerelease"].boolean != false) return@mapNotNull null
            val tag = release["tag_name"].text?.takeIf { it.startsWith('v') } ?: return@mapNotNull null
            val version = tag.drop(1)
            val numeric = parse(version) ?: return@mapNotNull null
            val apk = release["assets"].items.any {
                it["name"].text == "SunnyGateway-$version.apk" &&
                    it["state"].text == "uploaded" && (it["size"].long ?: 0) > 0
            }
            if (apk) numeric to version else null
        }.maxByOrNull { it.first } ?: throw IOException("No stable APK")
        return if (latest.first > current) Update(latest.second) else null
    }

    @JvmStatic fun check(installed: String): Update? {
        val request = Request.Builder()
            .url("https://api.github.com/repos/$REPO/releases?per_page=30")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SunnyGateway/$installed")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("GitHub HTTP ${response.code}")
            return select(response.body?.string() ?: throw IOException("No response"), installed)
        }
    }
}
