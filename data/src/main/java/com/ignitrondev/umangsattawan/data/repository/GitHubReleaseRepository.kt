/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.data.repository

import com.ignitrondev.umangsattawan.domain.update.AppRelease
import com.ignitrondev.umangsattawan.domain.update.AppReleaseRepository
import com.ignitrondev.umangsattawan.domain.update.AppVersion
import com.ignitrondev.umangsattawan.domain.update.ReleaseMedia
import com.ignitrondev.umangsattawan.domain.update.ReleaseMediaType
import com.ignitrondev.umangsattawan.domain.update.parseReleaseBody
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Raised when GitHub Releases cannot be read (rate limit, network error, or HTTP error). */
class GitHubUpdateException(
    message: String,
    val isRateLimited: Boolean = false,
    cause: Throwable? = null,
) : IOException(message, cause)

/**
 * Fetches the latest published release from GitHub Releases REST API for `UmangSattawan/Velvet`
 * without Firebase or any custom backend database.
 */
@Singleton
internal class GitHubReleaseRepository @Inject constructor() : AppReleaseRepository {

    private val client: HttpClient by lazy {
        HttpClient(OkHttp) {
            expectSuccess = false
            engine {
                config {
                    connectTimeout(5, TimeUnit.SECONDS)
                    readTimeout(8, TimeUnit.SECONDS)
                    callTimeout(10, TimeUnit.SECONDS)
                    followRedirects(true)
                }
            }
        }
    }

    override suspend fun releases(): List<AppRelease> = withContext(Dispatchers.IO) {
        val response = try {
            client.get(LATEST_RELEASE_URL) {
                header(HttpHeaders.Accept, GITHUB_ACCEPT_HEADER)
                header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                header(HttpHeaders.UserAgent, USER_AGENT)
            }
        } catch (e: IOException) {
            throw GitHubUpdateException("Network unavailable while checking for updates", cause = e)
        }

        val statusCode = response.status.value
        if (statusCode == 404) {
            // Repository has no published releases yet — treat as up to date.
            return@withContext emptyList()
        }
        if (statusCode == 403 || statusCode == 429) {
            throw GitHubUpdateException(
                message = "GitHub API rate limit reached (HTTP $statusCode)",
                isRateLimited = true,
            )
        }
        if (!response.status.isSuccess()) {
            throw GitHubUpdateException("GitHub Releases API returned HTTP $statusCode")
        }

        val bodyText = response.bodyAsText()
        val parsed = parseGitHubLatestRelease(bodyText)
        if (parsed != null) listOf(parsed) else emptyList()
    }

    companion object {
        const val REPO_OWNER = "UmangSattawan"
        const val REPO_NAME = "Velvet"
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
        private const val GITHUB_ACCEPT_HEADER = "application/vnd.github+json"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val USER_AGENT = "Velvet-Android"
    }
}

private val releaseJson = Json { ignoreUnknownKeys = true }

/**
 * Pure JSON parser for GitHub's `/releases/latest` payload:
 * - Strips any leading `v`/`V` prefix from `tag_name` via [AppVersion.parse].
 * - Prefers the direct `.apk` asset `browser_download_url` and falls back to `html_url`.
 * - Parses Markdown release notes into clean headings and items.
 */
internal fun parseGitHubLatestRelease(jsonText: String): AppRelease? {
    val root = runCatching { releaseJson.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
    if (root.booleanField("draft") == true) return null

    val tagName = root.stringField("tag_name") ?: return null
    val version = AppVersion.parse(tagName) ?: return null

    val htmlUrl = root.stringField("html_url")?.takeIf(::isSafeHttpUrl) ?: return null
    val apkUrl = extractApkDownloadUrl(root)
    val rawBody = root.stringField("body")
    val parsedBody = parseReleaseBody(rawBody)
    val assetMedia = extractReleaseMediaAssets(root)
    val combinedMedia = (parsedBody.media + assetMedia).distinctBy { it.url }
    val publishedAt = root.stringField("published_at")

    return AppRelease(
        version = version,
        pageUrl = htmlUrl,
        apkUrl = apkUrl,
        notes = parsedBody.notes,
        media = combinedMedia,
        publishedAt = publishedAt,
    )
}

private fun extractApkDownloadUrl(root: JsonObject): String? {
    val assets = runCatching { root["assets"]?.jsonArray }.getOrNull() ?: return null
    var firstApkByUrl: String? = null
    for (element in assets) {
        val asset = runCatching { element.jsonObject }.getOrNull() ?: continue
        val name = asset.stringField("name").orEmpty()
        val url = asset.stringField("browser_download_url")?.takeIf(::isSafeHttpUrl) ?: continue
        if (name.endsWith(".apk", ignoreCase = true)) {
            return url
        }
        if (firstApkByUrl == null && url.substringBefore('?').endsWith(".apk", ignoreCase = true)) {
            firstApkByUrl = url
        }
    }
    return firstApkByUrl
}

/**
 * Extracts image or video files uploaded directly as GitHub Release binary assets ("Attach binaries").
 * `.apk` and non-media files (checksums, zips, text) are ignored.
 */
private fun extractReleaseMediaAssets(root: JsonObject): List<ReleaseMedia> {
    val assets = runCatching { root["assets"]?.jsonArray }.getOrNull() ?: return emptyList()
    val results = mutableListOf<ReleaseMedia>()
    for (element in assets) {
        val asset = runCatching { element.jsonObject }.getOrNull() ?: continue
        val name = asset.stringField("name").orEmpty()
        if (name.endsWith(".apk", ignoreCase = true)) continue
        val url = asset.stringField("browser_download_url")?.takeIf(::isSafeHttpUrl) ?: continue
        val contentType = asset.stringField("content_type").orEmpty().lowercase()
        val lowerPath = name.ifBlank { url.substringBefore('?') }.lowercase()
        val mediaType = when {
            contentType.startsWith("image/") || ASSET_IMAGE_EXTENSIONS.any { lowerPath.endsWith(it) } ->
                ReleaseMediaType.IMAGE
            contentType.startsWith("video/") || ASSET_VIDEO_EXTENSIONS.any { lowerPath.endsWith(it) } ->
                ReleaseMediaType.VIDEO
            else -> null
        } ?: continue
        val caption = cleanAssetCaption(name)
        results += ReleaseMedia(url = url, type = mediaType, caption = caption)
    }
    return results
}

private fun cleanAssetCaption(fileName: String): String? {
    val base = fileName.substringBeforeLast('.').trim()
    if (base.isBlank()) return null
    val lower = base.lowercase()
    if (ASSET_GENERIC_NAME_REGEX.matches(lower)) return null
    return base.replace('_', ' ').replace('-', ' ').replace(Regex("""\s{2,}"""), " ").trim()
        .takeIf { it.isNotEmpty() }
}

private val ASSET_IMAGE_EXTENSIONS = setOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".avif")
private val ASSET_VIDEO_EXTENSIONS = setOf(".mp4", ".mov", ".webm", ".mkv", ".m4v")
private val ASSET_GENERIC_NAME_REGEX = Regex("""^(?:img|image|photo|screenshot|screen_recording|vid|video|pxl|dsc)[-_0-9a-z]*$""")

private fun JsonObject.stringField(name: String): String? =
    this[name]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

private fun JsonObject.booleanField(name: String): Boolean? =
    this[name]?.jsonPrimitive?.booleanOrNull

private fun isSafeHttpUrl(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
