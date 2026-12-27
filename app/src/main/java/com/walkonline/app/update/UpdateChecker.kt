package com.walkonline.app.update

import com.walkonline.app.geo.MiniJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val tagName: String,
    val notes: String,
    val pageUrl: String,
    /** Direct APK download, or null when the release has no .apk asset */
    val apkUrl: String?
) {
    val downloadUrl: String
        get() = apkUrl ?: pageUrl
}

/**
 * Looks up the latest published GitHub Release (drafts and pre-releases are excluded
 * by the API itself) and compares it with the installed version.
 */
object UpdateChecker {

    private const val REPOSITORY = "ylfeng250/walk-online"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPOSITORY/releases/latest"
    private const val TIMEOUT_MS = 10_000

    suspend fun fetchLatestRelease(userAgent: String): ReleaseInfo = withContext(Dispatchers.IO) {
        val connection = (URL(LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", userAgent)
        }
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("GitHub 返回 HTTP $code")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseLatestRelease(body) ?: throw IllegalStateException("无法解析 GitHub Release 信息")
        } finally {
            connection.disconnect()
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseLatestRelease(json: String): ReleaseInfo? {
        val root = runCatching { MiniJsonParser(json).parseValue() as? Map<String, Any?> }.getOrNull()
            ?: return null
        val tag = (root["tag_name"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val pageUrl = root["html_url"] as? String ?: return null
        val apkUrl = (root["assets"] as? List<Any?>).orEmpty()
            .mapNotNull { it as? Map<String, Any?> }
            .firstOrNull { (it["name"] as? String)?.endsWith(".apk", ignoreCase = true) == true }
            ?.get("browser_download_url") as? String
        return ReleaseInfo(
            versionName = normalizeVersion(tag),
            tagName = tag,
            notes = plainNotes(root["body"] as? String),
            pageUrl = pageUrl,
            apkUrl = apkUrl
        )
    }

    fun isNewer(candidate: String, installed: String): Boolean = compareVersions(candidate, installed) > 0

    /** Compares dotted numeric versions ("2.10.0" > "2.9.3"); a "v" prefix and "-suffix" are ignored. */
    fun compareVersions(a: String, b: String): Int {
        val left = versionParts(a)
        val right = versionParts(b)
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    private fun normalizeVersion(tag: String): String = tag.trim().removePrefix("v").removePrefix("V")

    private fun versionParts(version: String): List<Int> =
        normalizeVersion(version)
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** Release bodies are Markdown; strip the markup that would show up literally in a dialog. */
    private fun plainNotes(markdown: String?): String {
        if (markdown.isNullOrBlank()) return ""
        return markdown.lineSequence()
            .map { line ->
                line.trimEnd()
                    .replace(Regex("^\\s*#{1,6}\\s*"), "")
                    .replace(Regex("^\\s*>\\s?"), "")
                    .replace("**", "")
                    .replace("`", "")
            }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }
}
