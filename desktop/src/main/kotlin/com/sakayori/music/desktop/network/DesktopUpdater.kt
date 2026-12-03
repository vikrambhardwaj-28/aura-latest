package com.sakayori.music.desktop.network

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class DesktopReleaseUpdate(
    val version: String,
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val assetName: String,
    val downloadUrl: String,
    val assetSizeBytes: Long,
    val htmlUrl: String,
    val sourceName: String = "markiv.site",
)

enum class UpdateState {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    INSTALLING,
    ERROR,
}

/**
 * Self-contained Desktop Auto-Updater checking GitHub Releases (vikrambhardwaj-28/aura-latest)
 * with live progress download and one-click Windows (.exe/.msi) & macOS (.dmg) installation.
 */
object DesktopUpdater {
    const val WEBSITE_HOME_URL = "https://markiv.site"
    private const val WEBSITE_MANIFEST_URL = "https://markiv.site/version.json"
    private const val REPO_OWNER = "vikrambhardwaj-28"
    private const val REPO_NAME = "aura-latest"
    private const val LATEST_API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    val currentVersion: String by lazy {
        runCatching {
            DesktopUpdater::class.java.getResourceAsStream("/aura-version.txt")
                ?.bufferedReader()
                ?.readText()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
        }.getOrNull() ?: "1.0.0"
    }

    private val json = Json { ignoreUnknownKeys = true }

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    var state by mutableStateOf(UpdateState.IDLE)
        private set

    var availableUpdate by mutableStateOf<DesktopReleaseUpdate?>(null)
        private set

    var bannerDismissed by mutableStateOf(false)
        private set

    var downloadProgress by mutableFloatStateOf(0f)
        private set

    var downloadedBytes by mutableLongStateOf(0L)
        private set

    var totalBytes by mutableLongStateOf(0L)
        private set

    var errorMessage by mutableStateOf<String?>(null)
        private set

    private var downloadJob: Job? = null

    fun dismissBanner() {
        bannerDismissed = true
    }

    fun reopenBanner() {
        if (availableUpdate != null) {
            bannerDismissed = false
        }
    }

    fun checkForUpdates(scope: CoroutineScope, manual: Boolean = false) {
        if (state == UpdateState.CHECKING || state == UpdateState.DOWNLOADING || state == UpdateState.INSTALLING) {
            return
        }
        scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                state = UpdateState.CHECKING
                errorMessage = null
            }

            val result = runCatching { fetchLatestRelease() }
            withContext(Dispatchers.Main) {
                result.onSuccess { release ->
                    if (release != null && isNewerVersion(release.version, currentVersion)) {
                        availableUpdate = release
                        bannerDismissed = false
                        state = UpdateState.AVAILABLE
                    } else {
                        availableUpdate = null
                        state = if (manual) UpdateState.UP_TO_DATE else UpdateState.IDLE
                    }
                }.onFailure { err ->
                    if (manual) {
                        errorMessage = err.message ?: "Unable to check for updates"
                        state = UpdateState.ERROR
                    } else {
                        state = UpdateState.IDLE
                    }
                }
            }
        }
    }

    fun startDownloadAndInstall(
        scope: CoroutineScope,
        onPrepareExit: () -> Unit,
        onExitApp: () -> Unit,
    ) {
        val update = availableUpdate ?: return
        if (state == UpdateState.DOWNLOADING || state == UpdateState.INSTALLING) return

        downloadJob?.cancel()
        downloadJob = scope.launch(Dispatchers.IO) {
            withContext(Dispatchers.Main) {
                state = UpdateState.DOWNLOADING
                downloadProgress = 0f
                downloadedBytes = 0L
                totalBytes = update.assetSizeBytes
                errorMessage = null
                bannerDismissed = false
            }

            val result = runCatching {
                val updatesDir = File(System.getProperty("user.home"), ".aura-music/updates").apply { mkdirs() }
                val targetFile = File(updatesDir, update.assetName)
                val partFile = File(updatesDir, "${update.assetName}.part")

                val req = Request.Builder()
                    .url(update.downloadUrl)
                    .header("User-Agent", "AuraMusic-Desktop/${currentVersion}")
                    .get()
                    .build()

                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Download failed (HTTP ${resp.code})")
                    }
                    val body = resp.body
                    val contentLen = body.contentLength().takeIf { it > 0L } ?: update.assetSizeBytes
                    withContext(Dispatchers.Main) { totalBytes = contentLen }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            var copied = 0L
                            var lastUiTick = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                copied += read
                                val now = System.currentTimeMillis()
                                if (now - lastUiTick >= 80L || copied == contentLen) {
                                    lastUiTick = now
                                    val frac = if (contentLen > 0L) (copied.toFloat() / contentLen.toFloat()).coerceIn(0f, 1f) else 0f
                                    withContext(Dispatchers.Main) {
                                        downloadedBytes = copied
                                        downloadProgress = frac
                                    }
                                }
                            }
                        }
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }
                targetFile
            }

            result.onSuccess { installerFile ->
                withContext(Dispatchers.Main) {
                    state = UpdateState.INSTALLING
                }
                launchInstallerAndExit(installerFile, onPrepareExit, onExitApp)
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    errorMessage = err.message ?: "Update download failed"
                    state = UpdateState.ERROR
                }
            }
        }
    }

    private fun fetchLatestRelease(): DesktopReleaseUpdate? {
        val siteRelease = runCatching { fetchFromWebsiteManifest() }.getOrNull()
        val githubRelease = runCatching { fetchFromGitHubReleases() }.getOrNull()

        return when {
            siteRelease != null && githubRelease != null -> {
                if (isNewerVersion(githubRelease.version, siteRelease.version)) githubRelease else siteRelease
            }
            siteRelease != null -> siteRelease
            githubRelease != null -> githubRelease
            else -> {
                // Re-run website manifest so any network error surfaces on manual check
                fetchFromWebsiteManifest() ?: fetchFromGitHubReleases()
            }
        }
    }

    private fun resolveWebsiteUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        return if (trimmed.startsWith("/")) "$WEBSITE_HOME_URL$trimmed" else "$WEBSITE_HOME_URL/$trimmed"
    }

    private fun fetchFromWebsiteManifest(): DesktopReleaseUpdate? {
        val cacheBustUrl = "$WEBSITE_MANIFEST_URL?t=${System.currentTimeMillis()}"
        val req = Request.Builder()
            .url(cacheBustUrl)
            .header("Accept", "application/json")
            .header("Cache-Control", "no-cache, no-store")
            .header("Pragma", "no-cache")
            .header("User-Agent", "AuraMusic-Desktop/${currentVersion}")
            .get()
            .build()

        val rawBody = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("markiv.site returned HTTP ${resp.code}")
            }
            resp.body.string()
        }

        val root = json.parseToJsonElement(rawBody).jsonObject
        val platforms = root["platforms"]?.jsonObject ?: return null
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val platformKey = when {
            os.contains("win") -> "windows"
            os.contains("mac") -> "macos"
            else -> "linux"
        }
        val platformObj = platforms[platformKey]?.jsonObject ?: return null
        val rawVersion = platformObj["version"]?.jsonPrimitive?.content.orEmpty()
        val version = normalizeVersion(rawVersion)
        if (version.isBlank()) return null

        val rawDl = platformObj["downloadUrl"]?.jsonPrimitive?.content.orEmpty()
            .ifBlank { platformObj["msiUrl"]?.jsonPrimitive?.content.orEmpty() }
            .ifBlank { platformObj["portableUrl"]?.jsonPrimitive?.content.orEmpty() }
        val downloadUrl = resolveWebsiteUrl(rawDl)
        if (downloadUrl.isBlank()) return null

        val tagName = platformObj["tag"]?.jsonPrimitive?.content.orEmpty().ifBlank { "v$version" }
        val defaultAssetName = downloadUrl.substringAfterLast('/').substringBefore('?').ifBlank {
            if (os.contains("win")) "Aura-Music-Windows-x64.exe" else "Aura-Music-macOS-AppleSilicon.dmg"
        }
        val assetName = platformObj["assetName"]?.jsonPrimitive?.content.orEmpty().ifBlank { defaultAssetName }
        val sizeBytes = platformObj["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L
        val releaseNotes = platformObj["releaseNotes"]?.jsonPrimitive?.content.orEmpty()
        val htmlUrl = resolveWebsiteUrl(
            platformObj["pageUrl"]?.jsonPrimitive?.content.orEmpty().ifBlank { WEBSITE_HOME_URL }
        )

        return DesktopReleaseUpdate(
            version = version,
            tagName = tagName,
            releaseName = "Aura Music $tagName",
            releaseNotes = releaseNotes,
            assetName = assetName,
            downloadUrl = downloadUrl,
            assetSizeBytes = sizeBytes,
            htmlUrl = htmlUrl,
            sourceName = "markiv.site",
        )
    }

    private fun fetchFromGitHubReleases(): DesktopReleaseUpdate? {
        val req = Request.Builder()
            .url(LATEST_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "AuraMusic-Desktop/${currentVersion}")
            .get()
            .build()

        val rawBody = http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("GitHub API returned HTTP ${resp.code}")
            }
            resp.body.string()
        }

        val root = json.parseToJsonElement(rawBody).jsonObject
        val tagName = root["tag_name"]?.jsonPrimitive?.content.orEmpty()
        val version = normalizeVersion(tagName)
        if (version.isBlank()) return null

        val releaseName = root["name"]?.jsonPrimitive?.content.orEmpty().ifBlank { "Aura Music $tagName" }
        val releaseNotes = root["body"]?.jsonPrimitive?.content.orEmpty()
        val htmlUrl = root["html_url"]?.jsonPrimitive?.content.orEmpty()
        val assets = root["assets"]?.jsonArray.orEmpty()

        val os = System.getProperty("os.name").orEmpty().lowercase()
        val preferredOrder = when {
            os.contains("win") -> listOf(".exe", ".msi", ".zip")
            os.contains("mac") -> listOf(".dmg")
            else -> listOf(".appimage", ".deb", ".tar.gz")
        }

        var chosenName = ""
        var chosenUrl = ""
        var chosenSize = 0L

        for (ext in preferredOrder) {
            for (elem in assets) {
                val obj = elem.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                val dl = obj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                val size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L
                val lower = name.lowercase()
                val matchesOs = when {
                    os.contains("win") -> lower.contains("windows") || lower.endsWith(".exe") || lower.endsWith(".msi")
                    os.contains("mac") -> lower.contains("mac") || lower.endsWith(".dmg")
                    else -> true
                }
                if (matchesOs && lower.endsWith(ext) && dl.isNotBlank()) {
                    chosenName = name
                    chosenUrl = dl
                    chosenSize = size
                    break
                }
            }
            if (chosenUrl.isNotBlank()) break
        }

        if (chosenUrl.isBlank()) return null

        return DesktopReleaseUpdate(
            version = version,
            tagName = tagName,
            releaseName = releaseName,
            releaseNotes = releaseNotes,
            assetName = chosenName,
            downloadUrl = chosenUrl,
            assetSizeBytes = chosenSize,
            htmlUrl = htmlUrl,
            sourceName = "GitHub",
        )
    }

    private suspend fun launchInstallerAndExit(
        installerFile: File,
        onPrepareExit: () -> Unit,
        onExitApp: () -> Unit,
    ) {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        runCatching {
            if (os.contains("win")) {
                when {
                    installerFile.name.endsWith(".exe", ignoreCase = true) -> {
                        ProcessBuilder("cmd.exe", "/c", "start", "", installerFile.absolutePath).start()
                    }
                    installerFile.name.endsWith(".msi", ignoreCase = true) -> {
                        ProcessBuilder("cmd.exe", "/c", "start", "", "msiexec.exe", "/i", installerFile.absolutePath).start()
                    }
                    else -> {
                        ProcessBuilder("explorer.exe", "/select,${installerFile.absolutePath}").start()
                    }
                }
                withContext(Dispatchers.Main) {
                    onPrepareExit()
                }
                kotlinx.coroutines.delay(350L)
                withContext(Dispatchers.Main) {
                    onExitApp()
                }
            } else if (os.contains("mac")) {
                val appDest = File("/Applications/Aura Music.app")
                val runningFromApplications = runCatching {
                    val loc = DesktopUpdater::class.java.protectionDomain.codeSource?.location?.path.orEmpty()
                    loc.contains("/Applications/Aura Music.app")
                }.getOrDefault(false)

                if (runningFromApplications && appDest.exists() && installerFile.name.endsWith(".dmg", ignoreCase = true)) {
                    val scriptFile = File(installerFile.parentFile, "apply_update.sh")
                    scriptFile.writeText(
                        """
                        #!/bin/bash
                        sleep 1
                        MNT="/tmp/aura_music_update_mnt"
                        mkdir -p "${'$'}MNT"
                        hdiutil detach "${'$'}MNT" >/dev/null 2>&1 || true
                        if hdiutil attach "${installerFile.absolutePath}" -nobrowse -readonly -mountpoint "${'$'}MNT" >/dev/null 2>&1; then
                          if [ -d "${'$'}MNT/Aura Music.app" ]; then
                            rm -rf "/Applications/Aura Music.app.old"
                            mv "/Applications/Aura Music.app" "/Applications/Aura Music.app.old" || true
                            if ditto "${'$'}MNT/Aura Music.app" "/Applications/Aura Music.app"; then
                              xattr -cr "/Applications/Aura Music.app" >/dev/null 2>&1 || true
                              rm -rf "/Applications/Aura Music.app.old"
                              hdiutil detach "${'$'}MNT" >/dev/null 2>&1 || true
                              open -a "/Applications/Aura Music.app"
                              exit 0
                            else
                              mv "/Applications/Aura Music.app.old" "/Applications/Aura Music.app" >/dev/null 2>&1 || true
                            fi
                          fi
                          hdiutil detach "${'$'}MNT" >/dev/null 2>&1 || true
                        fi
                        open "${installerFile.absolutePath}"
                        """.trimIndent() + "\n"
                    )
                    scriptFile.setExecutable(true)
                    ProcessBuilder("/usr/bin/nohup", "/bin/bash", scriptFile.absolutePath).start()
                    withContext(Dispatchers.Main) {
                        onPrepareExit()
                    }
                    kotlinx.coroutines.delay(300L)
                    withContext(Dispatchers.Main) {
                        onExitApp()
                    }
                } else {
                    ProcessBuilder("open", installerFile.absolutePath).start()
                    withContext(Dispatchers.Main) {
                        state = UpdateState.READY_TO_INSTALL
                    }
                }
            } else {
                if (java.awt.Desktop.isDesktopSupported()) {
                    java.awt.Desktop.getDesktop().open(installerFile)
                }
                withContext(Dispatchers.Main) {
                    state = UpdateState.READY_TO_INSTALL
                }
            }
        }.onFailure { err ->
            withContext(Dispatchers.Main) {
                errorMessage = err.message ?: "Failed to launch installer"
                state = UpdateState.ERROR
            }
        }
    }

    private fun normalizeVersion(raw: String): String {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+').substringBefore('-')
        return Regex("""\d+(?:\.\d+)*""").find(cleaned)?.value ?: ""
    }

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val cParts = normalizeVersion(candidate).split('.').map { it.toIntOrNull() ?: 0 }
        val curParts = normalizeVersion(current).split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(cParts.size, curParts.size)
        for (i in 0 until maxLen) {
            val a = cParts.getOrElse(i) { 0 }
            val b = curParts.getOrElse(i) { 0 }
            if (a > b) return true
            if (a < b) return false
        }
        return false
    }
}
