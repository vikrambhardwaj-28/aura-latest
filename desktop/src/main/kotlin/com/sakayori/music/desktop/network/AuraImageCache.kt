package com.sakayori.music.desktop.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.io.File
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ArtworkPalette(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
)

/**
 * Bounded O(1) LRU memory + SSD disk artwork loader with automatic Retina high-res URL upgrade
 * and multi-zone dominant color palette extraction for Apple Music mesh gradients.
 */
object AuraImageCache {
    private const val MAX_MEMORY_IMAGES = 140
    private const val MAX_ACCENT_ENTRIES = 48
    private const val MAX_DISK_BYTES = 256L * 1024L * 1024L

    private val sizeRegex = Regex("""=w\d+-h\d+[^&?]*""")
    private val squareSizeRegex = Regex("""=s\d+[^&?]*""")

    private val client = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(8, TimeUnit.SECONDS)
                readTimeout(12, TimeUnit.SECONDS)
            }
        }
    }

    private val memoryCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                size > MAX_MEMORY_IMAGES
        }
    )

    private val paletteCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, ArtworkPalette>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtworkPalette>?): Boolean =
                size > MAX_ACCENT_ENTRIES
        }
    )

    private val cacheDir: File by lazy {
        File(System.getProperty("user.home"), ".aura-music/cache/images").apply { mkdirs() }
    }

    fun upgradeArtworkUrl(url: String?, highRes: Boolean = false): String {
        if (url.isNullOrBlank()) return ""
        val targetSize = if (highRes) 1200 else 544
        return if (url.contains("lh3.googleusercontent.com") || url.contains("yt3.ggpht.com") || url.contains("yt3.googleusercontent.com")) {
            when {
                sizeRegex.containsMatchIn(url) -> sizeRegex.replace(url, "=w$targetSize-h$targetSize-l90-rj")
                squareSizeRegex.containsMatchIn(url) -> squareSizeRegex.replace(url, "=s$targetSize")
                else -> url
            }
        } else {
            url
        }
    }

    fun diskSizeBytes(): Long {
        if (!cacheDir.exists()) return 0L
        return cacheDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun clearCaches() {
        memoryCache.clear()
        paletteCache.clear()
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    private fun hashUrl(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun loadBitmap(url: String?, highRes: Boolean = false): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        val resolvedUrl = upgradeArtworkUrl(url, highRes)
        memoryCache[resolvedUrl]?.let { return it }

        return withContext(Dispatchers.IO) {
            memoryCache[resolvedUrl]?.let { return@withContext it }
            fetchBytesAndDecode(resolvedUrl)?.also {
                memoryCache[resolvedUrl] = it
            } ?: if (resolvedUrl != url) {
                fetchBytesAndDecode(url)?.also {
                    memoryCache[resolvedUrl] = it
                }
            } else {
                null
            }
        }
    }

    private suspend fun fetchBytesAndDecode(url: String): ImageBitmap? {
        val cacheFile = File(cacheDir, hashUrl(url))
        val bytes: ByteArray? = try {
            if (cacheFile.exists() && cacheFile.length() > 0) {
                cacheFile.setLastModified(System.currentTimeMillis())
                cacheFile.readBytes()
            } else {
                val downloaded = client.get(url).readRawBytes()
                if (downloaded.isNotEmpty()) {
                    cacheFile.writeBytes(downloaded)
                    trimDiskCacheIfNeeded()
                }
                downloaded
            }
        } catch (_: Throwable) {
            null
        }
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
    }

    suspend fun extractAccentColor(url: String?, fallback: Color): Color =
        extractPalette(url, fallback).primary

    suspend fun extractPalette(url: String?, fallback: Color): ArtworkPalette {
        if (url.isNullOrBlank()) {
            return ArtworkPalette(fallback, fallback.copy(alpha = 0.7f), Color(0xFF1F2742))
        }
        val key = upgradeArtworkUrl(url, highRes = false)
        paletteCache[key]?.let { return it }
        val bitmap = loadBitmap(url, highRes = false)
            ?: return ArtworkPalette(fallback, fallback.copy(alpha = 0.7f), Color(0xFF1F2742))

        return withContext(Dispatchers.Default) {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) {
                return@withContext ArtworkPalette(fallback, fallback, Color(0xFF1F2742))
            }
            val pixels = IntArray(w * h)
            bitmap.readPixels(pixels)

            val topColor = sampleRegionAccent(pixels, w, h, 0, h / 2, fallback)
            val bottomColor = sampleRegionAccent(pixels, w, h, h / 2, h, topColor)
            val fullColor = sampleRegionAccent(pixels, w, h, 0, h, fallback)

            ArtworkPalette(
                primary = fullColor,
                secondary = topColor,
                tertiary = bottomColor,
            ).also { paletteCache[key] = it }
        }
    }

    private fun sampleRegionAccent(
        pixels: IntArray,
        w: Int,
        h: Int,
        yStart: Int,
        yEnd: Int,
        fallback: Color,
    ): Color {
        val stepX = max(1, w / 14)
        val stepY = max(1, (yEnd - yStart) / 8)
        var bestScore = -1f
        var bestColor = fallback
        var y = yStart + stepY / 2
        while (y < yEnd) {
            val rowOffset = y * w
            var x = stepX / 2
            while (x < w) {
                val argb = pixels[rowOffset + x]
                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val saturation = if (maxC > 0f) (maxC - minC) / maxC else 0f
                val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (luminance in 0.12f..0.88f) {
                    val score = saturation * 2.4f + (1f - abs(luminance - 0.50f)) * 0.5f
                    if (score > bestScore) {
                        bestScore = score
                        bestColor = Color(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f), 1f)
                    }
                }
                x += stepX
            }
            y += stepY
        }
        return bestColor
    }

    private fun trimDiskCacheIfNeeded() {
        val files = cacheDir.listFiles() ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_DISK_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total <= (MAX_DISK_BYTES * 0.8).toLong()) return
            total -= file.length()
            file.delete()
        }
    }
}

@Composable
fun AuraArtwork(
    url: String?,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    accentColor: Color = Color(0xFF7B5CFF),
    highRes: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, url, highRes) {
        value = AuraImageCache.loadBitmap(url, highRes = highRes)
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF141824),
                        accentColor.copy(alpha = 0.18f),
                        Color(0xFF0A0D14),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            androidx.compose.foundation.Image(
                bitmap = loaded,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = contentDescription,
                tint = Color.White.copy(alpha = 0.32f),
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
