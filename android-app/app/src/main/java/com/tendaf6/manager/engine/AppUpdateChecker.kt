package com.tendaf6.manager.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

const val GITHUB_REPO_OWNER = "mh-mahim"
const val GITHUB_REPO_NAME = "tenda-f6-manager"
const val GITHUB_REPO_URL = "https://github.com/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME"
const val GITHUB_RELEASES_URL = "$GITHUB_REPO_URL/releases"
const val GITHUB_ISSUES_URL = "$GITHUB_REPO_URL/issues"
const val DEVELOPER_EMAIL = "mahimmdmh@gmail.com"
const val UPDATE_CHECK_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = GITHUB_RELEASES_URL,
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
)

data class AppReleaseInfo(
    val tagName: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String,
    val releaseNotes: String,
    val apkSizeBytes: Long,
)

object AppUpdateChecker {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * Proper semantic version comparison:
     * "v1.0.10" > "1.0.2" -> true
     * "v1.0.1" > "1.0.1" -> false
     */
    fun isNewerVersion(remoteTag: String, currentVersion: String): Boolean {
        val remoteParts = parseVersionParts(remoteTag)
        val localParts = parseVersionParts(currentVersion)
        if (remoteParts.isEmpty() || localParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').mapNotNull { it.trim().toIntOrNull() }
    }

    suspend fun fetchLatestRelease(currentVersion: String): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$GITHUB_REPO_OWNER/$GITHUB_REPO_NAME/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "TendaF6Manager/$currentVersion")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        403, 429 -> "GitHub rate limit reached. Try again later."
                        404 -> "No published release found yet."
                        else -> "GitHub returned HTTP ${resp.code}."
                    }
                    error(hint)
                }
                val raw = resp.body?.string().orEmpty()
                val dto = json.decodeFromString<GitHubReleaseDto>(raw)
                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                AppReleaseInfo(
                    tagName = dto.tagName.ifBlank { dto.name },
                    apkDownloadUrl = apkAsset?.browserDownloadUrl.orEmpty().ifBlank { dto.htmlUrl },
                    releasePageUrl = dto.htmlUrl.ifBlank { GITHUB_RELEASES_URL },
                    releaseNotes = dto.body.trim(),
                    apkSizeBytes = apkAsset?.size ?: 0L,
                )
            }
        }
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return "APK"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return "%.1f MB".format(mb)
    }
}
