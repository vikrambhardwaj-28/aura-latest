/**
 * Sakayori Music Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.sakayori.music.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.sakayori.music.BuildConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val description: String,
    val releaseDate: String,
    val assets: List<ReleaseAsset>,
    val versionCode: Int = 0,
    val sourceName: String = "markiv.site",
)

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val size: Long,
    val architecture: String,
    val variant: String // "foss" or "gms"
)

enum class AndroidUpdateState {
    IDLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR,
}

object Updater {
    const val WEBSITE_HOME_URL = "https://markiv.site"
    private const val WEBSITE_MANIFEST_URL = "https://markiv.site/version.json"

    private val client = HttpClient()
    var lastCheckTime = -1L
        private set

    private var cachedReleaseInfo: ReleaseInfo? = null
    private var cachedAllReleases: List<ReleaseInfo> = emptyList()

    private const val CHECK_INTERVAL_MILLIS = 30 * 60 * 1000L // 30 minutes
    private const val GITHUB_API_BASE = "https://api.github.com/repos/vikrambhardwaj-28/aura-latest"

    // Reactive Compose state for in-app Liquid Glass banner & Settings updater UI
    var latestReleaseState by mutableStateOf<ReleaseInfo?>(null)
        private set
    var updateAvailableState by mutableStateOf(false)
        private set
    var bannerDismissed by mutableStateOf(false)
        private set
    var downloadState by mutableStateOf(AndroidUpdateState.IDLE)
        private set
    var downloadProgress by mutableFloatStateOf(0f)
        private set
    var downloadedBytes by mutableLongStateOf(0L)
        private set
    var totalBytes by mutableLongStateOf(0L)
        private set
    var downloadError by mutableStateOf<String?>(null)
        private set

    private var downloadJob: Job? = null

    fun dismissBanner() {
        bannerDismissed = true
    }

    private fun extractNumericVersion(raw: String): String {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+').substringBefore('-')
        return Regex("""\d+(?:\.\d+)*""").find(cleaned)?.value ?: ""
    }

    /**
     * Compares two version strings.
     * Returns: 1 if v1 > v2, -1 if v1 < v2, 0 if equal
     */
    fun compareVersions(v1: String, v2: String): Int {
        val n1 = extractNumericVersion(v1)
        val n2 = extractNumericVersion(v2)
        if (n1.isEmpty() && n2.isEmpty()) return 0
        if (n1.isEmpty()) return -1
        if (n2.isEmpty()) return 1

        val v1Parts = n1.split(".").map { it.toIntOrNull() ?: 0 }
        val v2Parts = n2.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLength = maxOf(v1Parts.size, v2Parts.size)

        for (i in 0 until maxLength) {
            val part1 = v1Parts.getOrNull(i) ?: 0
            val part2 = v2Parts.getOrNull(i) ?: 0
            when {
                part1 > part2 -> return 1
                part1 < part2 -> return -1
            }
        }
        return 0
    }

    /**
     * Checks if the latest version is newer than the current version.
     * Returns true if an update is available (latestVersion > currentVersion)
     */
    fun isUpdateAvailable(currentVersion: String, latestVersion: String): Boolean {
        return compareVersions(latestVersion, currentVersion) > 0
    }

    fun isReleaseNewer(releaseInfo: ReleaseInfo): Boolean {
        val cmp = compareVersions(releaseInfo.versionName, BuildConfig.BASE_VERSION_NAME)
        if (cmp > 0) return true
        if (cmp == 0 && releaseInfo.versionCode > BuildConfig.VERSION_CODE) return true
        return false
    }

    /**
     * Get the current app's architecture and variant
     */
    private fun getCurrentAppVariant(): Pair<String, String> {
        val architecture = BuildConfig.ARCHITECTURE
        val variant = if (BuildConfig.CAST_AVAILABLE) "gms" else "foss"
        return architecture to variant
    }

    private fun resolveWebsiteUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return if (trimmed.startsWith("/")) "$WEBSITE_HOME_URL$trimmed" else "$WEBSITE_HOME_URL/$trimmed"
    }

    /**
     * Parse release assets from GitHub API response
     */
    private fun parseAssets(assetsArray: JSONArray): List<ReleaseAsset> {
        val assets = mutableListOf<ReleaseAsset>()

        for (i in 0 until assetsArray.length()) {
            val asset = assetsArray.getJSONObject(i)
            val name = asset.getString("name")

            if (!name.endsWith(".apk", ignoreCase = true)) continue

            val downloadUrl = asset.getString("browser_download_url")
            val size = asset.getLong("size")

            val (arch, variant) = when {
                name == "Aura-Music-Android.apk" -> "universal" to "foss"
                name == "Aura-Music-Android-GMS.apk" -> "universal" to "gms"
                name == "AuraMusic.apk" -> "universal" to "foss"
                name == "AuraMusic-with-Google-Cast.apk" -> "universal" to "gms"
                name.startsWith("app-") && name.endsWith("-release.apk") -> {
                    val arch = name.removePrefix("app-").removeSuffix("-release.apk")
                    arch to "foss"
                }
                name.startsWith("app-") && name.endsWith("-with-Google-Cast.apk") -> {
                    val arch = name.removePrefix("app-").removeSuffix("-with-Google-Cast.apk")
                    arch to "gms"
                }
                else -> "universal" to "foss"
            }

            assets.add(ReleaseAsset(name, downloadUrl, size, arch, variant))
        }

        return assets
    }

    private suspend fun fetchFromWebsiteManifest(): ReleaseInfo? {
        val cacheBustUrl = "$WEBSITE_MANIFEST_URL?t=${System.currentTimeMillis()}"
        val response = client.get(cacheBustUrl) {
            header("Accept", "application/json")
            header("Cache-Control", "no-cache, no-store")
            header("Pragma", "no-cache")
        }.bodyAsText()

        val root = JSONObject(response)
        val platforms = root.optJSONObject("platforms") ?: return null
        val androidObj = platforms.optJSONObject("android") ?: return null

        val rawVersion = androidObj.optString("version").trim()
        val version = extractNumericVersion(rawVersion).ifBlank { rawVersion }
        if (version.isBlank()) return null

        val tag = androidObj.optString("tag").ifBlank { "v$version" }
        val versionCode = androidObj.optInt("versionCode", 0)
        val releaseDate = androidObj.optString("updatedAt").ifBlank { root.optString("updatedAt") }
        val releaseNotes = androidObj.optString("releaseNotes")
        val sizeBytes = androidObj.optLong("sizeBytes", 0L)

        val fossUrl = resolveWebsiteUrl(androidObj.optString("downloadUrl"))
        val gmsUrl = resolveWebsiteUrl(androidObj.optString("gmsDownloadUrl").ifBlank { fossUrl })
        val fossName = androidObj.optString("assetName").ifBlank { "Aura-Music-Android.apk" }
        val gmsName = androidObj.optString("gmsAssetName").ifBlank { "Aura-Music-Android-GMS.apk" }

        val assets = buildList {
            if (fossUrl.isNotBlank()) {
                add(ReleaseAsset(fossName, fossUrl, sizeBytes, "universal", "foss"))
            }
            if (gmsUrl.isNotBlank()) {
                add(ReleaseAsset(gmsName, gmsUrl, sizeBytes, "universal", "gms"))
            }
        }
        if (assets.isEmpty()) return null

        return ReleaseInfo(
            tagName = tag,
            versionName = version,
            description = releaseNotes,
            releaseDate = releaseDate,
            assets = assets,
            versionCode = versionCode,
            sourceName = "markiv.site",
        )
    }

    private suspend fun fetchFromGitHubLatest(): ReleaseInfo? {
        val response = client.get("$GITHUB_API_BASE/releases/latest").bodyAsText()
        val json = JSONObject(response)
        val assets = parseAssets(json.getJSONArray("assets"))
        if (assets.isEmpty()) return null

        val tagName = json.getString("tag_name")
        val rawName = json.optString("name").ifBlank { tagName }
        val normalized = extractNumericVersion(tagName)
            .ifBlank { extractNumericVersion(rawName) }
            .ifBlank { tagName.removePrefix("v") }

        return ReleaseInfo(
            tagName = tagName,
            versionName = normalized,
            description = json.optString("body"),
            releaseDate = json.optString("published_at"),
            assets = assets,
            versionCode = 0,
            sourceName = "GitHub",
        )
    }

    /**
     * Fetch latest release from markiv.site (primary) and GitHub Releases (fallback/comparison)
     */
    suspend fun getLatestRelease(forceRefresh: Boolean = false): Result<ReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (cachedReleaseInfo != null && !forceRefresh) {
                    return@runCatching cachedReleaseInfo!!
                }

                var siteErr: Throwable? = null
                var ghErr: Throwable? = null

                val siteRelease = runCatching { fetchFromWebsiteManifest() }
                    .onFailure { siteErr = it }
                    .getOrNull()
                val ghRelease = runCatching { fetchFromGitHubLatest() }
                    .onFailure { ghErr = it }
                    .getOrNull()

                val releaseInfo = when {
                    siteRelease != null && ghRelease != null -> {
                        if (compareVersions(ghRelease.versionName, siteRelease.versionName) > 0) {
                            ghRelease
                        } else {
                            siteRelease
                        }
                    }
                    siteRelease != null -> siteRelease
                    ghRelease != null -> ghRelease
                    else -> throw (siteErr ?: ghErr ?: IllegalStateException("No Android release found"))
                }

                cachedReleaseInfo = releaseInfo
                lastCheckTime = System.currentTimeMillis()
                withContext(Dispatchers.Main) {
                    latestReleaseState = releaseInfo
                    updateAvailableState = isReleaseNewer(releaseInfo)
                    if (updateAvailableState) {
                        bannerDismissed = false
                    }
                }
                releaseInfo
            }
        }

    /**
     * Fetch all releases from GitHub API (paginated)
     */
    suspend fun getAllReleases(forceRefresh: Boolean = false): Result<List<ReleaseInfo>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (cachedAllReleases.isNotEmpty() && !forceRefresh) {
                    return@runCatching cachedAllReleases
                }

                val releases = mutableListOf<ReleaseInfo>()
                var page = 1
                var hasMore = true

                while (hasMore && page <= 10) {
                    val response = client.get("$GITHUB_API_BASE/releases?page=$page&per_page=30")
                        .bodyAsText()
                    val json = JSONArray(response)

                    if (json.length() == 0) {
                        hasMore = false
                        break
                    }

                    for (i in 0 until json.length()) {
                        val releaseObj = json.getJSONObject(i)
                        val tagName = releaseObj.getString("tag_name")
                        val rawName = releaseObj.optString("name").ifBlank { tagName }
                        val normalized = extractNumericVersion(tagName)
                            .ifBlank { extractNumericVersion(rawName) }
                            .ifBlank { tagName.removePrefix("v") }
                        releases.add(
                            ReleaseInfo(
                                tagName = tagName,
                                versionName = normalized,
                                description = releaseObj.optString("body"),
                                releaseDate = releaseObj.optString("published_at"),
                                assets = parseAssets(releaseObj.getJSONArray("assets")),
                                sourceName = "GitHub",
                            )
                        )
                    }

                    page++
                }

                cachedAllReleases = releases
                releases
            }
        }

    /**
     * Get the download URL for the correct app variant
     */
    fun getDownloadUrlForCurrentVariant(releaseInfo: ReleaseInfo): String? {
        val (currentArch, currentVariant) = getCurrentAppVariant()

        return releaseInfo.assets
            .find { it.architecture == currentArch && it.variant == currentVariant }
            ?.downloadUrl
            ?: releaseInfo.assets.find { it.variant == currentVariant }?.downloadUrl
            ?: releaseInfo.assets.firstOrNull()?.downloadUrl
    }

    fun getAssetForCurrentVariant(releaseInfo: ReleaseInfo): ReleaseAsset? {
        val (currentArch, currentVariant) = getCurrentAppVariant()
        return releaseInfo.assets.find { it.architecture == currentArch && it.variant == currentVariant }
            ?: releaseInfo.assets.find { it.variant == currentVariant }
            ?: releaseInfo.assets.firstOrNull()
    }

    /**
     * Get all available download URLs for a release
     */
    fun getAllDownloadUrls(releaseInfo: ReleaseInfo): Map<String, String> {
        return releaseInfo.assets.associate { "${it.architecture}-${it.variant}" to it.downloadUrl }
    }

    /**
     * Check if update is needed (respects 30-minute cache unless forced)
     */
    suspend fun checkForUpdate(forceRefresh: Boolean = false): Result<Pair<ReleaseInfo?, Boolean>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val shouldFetch = forceRefresh ||
                    (System.currentTimeMillis() - lastCheckTime) > CHECK_INTERVAL_MILLIS

                if (!shouldFetch && cachedReleaseInfo != null) {
                    val hasUpdate = isReleaseNewer(cachedReleaseInfo!!)
                    withContext(Dispatchers.Main) {
                        latestReleaseState = cachedReleaseInfo
                        updateAvailableState = hasUpdate
                    }
                    return@runCatching cachedReleaseInfo!! to hasUpdate
                }

                val result = getLatestRelease(forceRefresh = true)
                if (result.isSuccess) {
                    val releaseInfo = result.getOrThrow()
                    val hasUpdate = isReleaseNewer(releaseInfo)
                    releaseInfo to hasUpdate
                } else {
                    throw result.exceptionOrNull() ?: Exception("Unknown error")
                }
            }
        }

    /**
     * Downloads the APK from markiv.site / GitHub with live progress and launches the Android installer.
     */
    fun downloadAndInstallUpdate(
        context: Context,
        scope: CoroutineScope,
        releaseInfo: ReleaseInfo? = cachedReleaseInfo ?: latestReleaseState,
    ) {
        val release = releaseInfo ?: return
        val asset = getAssetForCurrentVariant(release) ?: return
        if (downloadState == AndroidUpdateState.DOWNLOADING) return

        val appContext = context.applicationContext
        downloadJob?.cancel()
        downloadJob = scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                downloadState = AndroidUpdateState.DOWNLOADING
                downloadProgress = 0f
                downloadedBytes = 0L
                totalBytes = asset.size
                downloadError = null
            }

            val result = runCatching {
                val baseCache = appContext.externalCacheDir ?: appContext.cacheDir
                val updatesDir = File(baseCache, "updates").apply { mkdirs() }
                val safeName = asset.name.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                    .let { if (it.endsWith(".apk", ignoreCase = true)) it else "$it.apk" }
                val targetFile = File(updatesDir, safeName)
                val partFile = File(updatesDir, "$safeName.part")

                val conn = openConnectionWithRedirects(asset.downloadUrl)
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) {
                        throw IllegalStateException("Download failed (HTTP $code)")
                    }
                    val len = conn.contentLengthLong.takeIf { it > 0L } ?: asset.size
                    withContext(Dispatchers.Main) { totalBytes = len }

                    conn.inputStream.use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var copied = 0L
                            var lastTick = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                copied += read
                                val now = System.currentTimeMillis()
                                if (now - lastTick >= 80L || (len > 0L && copied >= len)) {
                                    lastTick = now
                                    val frac = if (len > 0L) (copied.toFloat() / len.toFloat()).coerceIn(0f, 1f) else 0f
                                    withContext(Dispatchers.Main) {
                                        downloadedBytes = copied
                                        downloadProgress = frac
                                    }
                                }
                            }
                        }
                    }
                } finally {
                    conn.disconnect()
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                targetFile
            }

            withContext(Dispatchers.Main) {
                result.onSuccess { apkFile ->
                    downloadState = AndroidUpdateState.READY_TO_INSTALL
                    launchApkInstaller(appContext, apkFile, asset.downloadUrl)
                }.onFailure { err ->
                    downloadError = err.message ?: "Failed to download update"
                    downloadState = AndroidUpdateState.ERROR
                }
            }
        }
    }

    private fun openConnectionWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "AuraMusic-Android/${BuildConfig.BASE_VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Empty redirect location")
                currentUrl = URL(URL(currentUrl), loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun launchApkInstaller(context: Context, apkFile: File, fallbackUrl: String) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(permIntent)
                return
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.FileProvider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }.onFailure {
            runCatching {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(browserIntent)
            }
        }
    }

    /**
     * Get the download URL for the correct app variant
     * Returns null if no matching asset is found
     */
    fun getLatestDownloadUrl(): String? {
        return cachedReleaseInfo?.let { getDownloadUrlForCurrentVariant(it) }
    }

    /**
     * Get the latest release info (cached)
     */
    fun getCachedLatestRelease(): ReleaseInfo? = cachedReleaseInfo
}
