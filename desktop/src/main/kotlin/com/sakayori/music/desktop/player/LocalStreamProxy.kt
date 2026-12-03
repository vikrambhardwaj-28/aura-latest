package com.sakayori.music.desktop.player

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Built-in loopback HTTP Byte-Range proxy on 127.0.0.1 backed by OkHttpClient.
 * Translates open-ended player requests (e.g. libmpv/FFmpeg `Range: bytes=0-` or no Range)
 * into bounded 1 MB `Range` requests upstream so googlevideo.com never rejects with 403 Forbidden
 * and never throttles playback to 32 KB/s.
 */
object LocalStreamProxy {
    private const val CHUNK_SIZE_BYTES = 1024L * 1024L // 1 MB bounded upstream chunks

    private data class UpstreamTrack(
        val url: String,
        val userAgent: String,
        val contentType: String,
        @Volatile var totalLength: Long = -1L,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val tracks = ConcurrentHashMap<Int, UpstreamTrack>()

    @Volatile
    private var server: HttpServer? = null

    @Volatile
    private var port: Int = -1

    private val initLock = Any()

    fun register(
        gen: Int,
        url: String,
        userAgent: String,
        mimeType: String,
        contentLength: Long = -1L,
    ): String? {
        ensureStarted()
        val p = port
        if (p <= 0) return null

        val contentType = when {
            mimeType.contains("webm", ignoreCase = true) -> "audio/webm"
            mimeType.contains("mp4", ignoreCase = true) -> "audio/mp4"
            mimeType.contains("mpeg", ignoreCase = true) -> "audio/mpeg"
            else -> "audio/mp4"
        }
        val ext = when (contentType) {
            "audio/webm" -> "webm"
            "audio/mpeg" -> "mp3"
            else -> "m4a"
        }

        // Keep only recent entries
        tracks.keys.filter { it < gen - 4 }.forEach { tracks.remove(it) }
        tracks[gen] = UpstreamTrack(
            url = url,
            userAgent = userAgent,
            contentType = contentType,
            totalLength = contentLength.takeIf { it > 0L } ?: -1L,
        )
        return "http://127.0.0.1:$p/stream/$gen.$ext"
    }

    fun shutdown() {
        synchronized(initLock) {
            runCatching { server?.stop(0) }
            server = null
            port = -1
            tracks.clear()
        }
    }

    private fun ensureStarted() {
        if (server != null && port > 0) return
        synchronized(initLock) {
            if (server != null && port > 0) return
            runCatching {
                val loopback = InetAddress.getByName("127.0.0.1")
                val srv = HttpServer.create(InetSocketAddress(loopback, 0), 32)
                srv.executor = Executors.newCachedThreadPool { r ->
                    Thread(r, "aura-stream-proxy").apply { isDaemon = true }
                }
                srv.createContext("/stream/") { exchange ->
                    handleRequest(exchange)
                }
                srv.start()
                port = srv.address.port
                server = srv
            }
        }
    }

    private fun resolveTotalLength(track: UpstreamTrack): Long {
        val existing = track.totalLength
        if (existing > 0L) return existing

        val req = Request.Builder()
            .url(track.url)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
            .header("Range", "bytes=0-1023")
            .apply {
                if (track.userAgent.isNotBlank()) header("User-Agent", track.userAgent)
            }
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.code !in 200..299) return@use
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange
                    ?.substringAfter('/', "")
                    ?.trim()
                    ?.toLongOrNull()
                val total = totalFromRange ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                if (total > 0L) {
                    track.totalLength = total
                }
            }
        }
        return track.totalLength
    }

    private fun parseRangeHeader(rangeHeader: String?, totalLength: Long): Pair<Long, Long>? {
        if (rangeHeader.isNullOrBlank()) return 0L to (totalLength - 1L)
        val match = Regex("""bytes=(\d*)-(\d*)""", RegexOption.IGNORE_CASE).find(rangeHeader.trim())
            ?: return 0L to (totalLength - 1L)
        val startGroup = match.groupValues[1]
        val endGroup = match.groupValues[2]

        val start: Long
        val end: Long
        if (startGroup.isEmpty() && endGroup.isNotEmpty()) {
            // Suffix range: bytes=-500
            val suffix = endGroup.toLongOrNull() ?: return null
            start = (totalLength - suffix).coerceAtLeast(0L)
            end = totalLength - 1L
        } else {
            start = startGroup.toLongOrNull() ?: 0L
            end = if (endGroup.isNotEmpty()) {
                (endGroup.toLongOrNull() ?: (totalLength - 1L)).coerceAtMost(totalLength - 1L)
            } else {
                totalLength - 1L
            }
        }
        if (start < 0L || start >= totalLength || end < start) return null
        return start to end
    }

    private fun handleRequest(exchange: HttpExchange) {
        try {
            val path = exchange.requestURI.path.orEmpty()
            val genStr = path.substringAfter("/stream/", "").substringBefore('.')
            val gen = genStr.toIntOrNull()
            val track = gen?.let { tracks[it] }
            if (track == null) {
                exchange.sendResponseHeaders(404, -1)
                exchange.close()
                return
            }

            val method = exchange.requestMethod.uppercase()
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            val totalLength = resolveTotalLength(track)

            if (totalLength <= 0L) {
                // Fallback single pass when upstream length cannot be probed
                handleDirectPassthrough(exchange, track, method, rangeHeader)
                return
            }

            val parsedRange = parseRangeHeader(rangeHeader, totalLength)
            if (parsedRange == null) {
                exchange.responseHeaders.set("Content-Range", "bytes */$totalLength")
                exchange.sendResponseHeaders(416, -1)
                exchange.close()
                return
            }

            val (reqStart, reqEnd) = parsedRange
            val responseLength = reqEnd - reqStart + 1L
            val isPartial = !rangeHeader.isNullOrBlank()
            val statusCode = if (isPartial) 206 else 200

            val respHeaders = exchange.responseHeaders
            respHeaders.set("Content-Type", track.contentType)
            respHeaders.set("Accept-Ranges", "bytes")
            if (isPartial) {
                respHeaders.set("Content-Range", "bytes $reqStart-$reqEnd/$totalLength")
            }

            if (method == "HEAD") {
                respHeaders.set("Content-Length", responseLength.toString())
                exchange.sendResponseHeaders(statusCode, -1)
                return
            }

            exchange.sendResponseHeaders(statusCode, responseLength)
            exchange.responseBody.use { out ->
                var cursor = reqStart
                val buffer = ByteArray(32 * 1024)
                while (cursor <= reqEnd) {
                    val chunkEnd = minOf(reqEnd, cursor + CHUNK_SIZE_BYTES - 1L)
                    val upstreamReq = Request.Builder()
                        .url(track.url)
                        .header("Accept", "*/*")
                        .header("Accept-Encoding", "identity")
                        .header("Range", "bytes=$cursor-$chunkEnd")
                        .apply {
                            if (track.userAgent.isNotBlank()) header("User-Agent", track.userAgent)
                        }
                        .get()
                        .build()

                    var streamedBytes = 0L
                    client.newCall(upstreamReq).execute().use { resp ->
                        if (resp.code !in 200..299) {
                            throw IOException("Upstream chunk HTTP ${resp.code} for bytes=$cursor-$chunkEnd")
                        }
                        val input = resp.body.byteStream()
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            streamedBytes += read
                        }
                        out.flush()
                    }
                    if (streamedBytes <= 0L) break
                    cursor += streamedBytes
                }
            }
        } catch (_: Throwable) {
            runCatching { exchange.close() }
        } finally {
            runCatching { exchange.close() }
        }
    }

    private fun handleDirectPassthrough(
        exchange: HttpExchange,
        track: UpstreamTrack,
        method: String,
        rangeHeader: String?,
    ) {
        val reqBuilder = Request.Builder()
            .url(track.url)
            .header("Accept", "*/*")
            .header("Accept-Encoding", "identity")
        if (track.userAgent.isNotBlank()) {
            reqBuilder.header("User-Agent", track.userAgent)
        }
        val effectiveRange = if (rangeHeader.isNullOrBlank() || rangeHeader.trim().equals("bytes=0-", ignoreCase = true)) {
            "bytes=0-${CHUNK_SIZE_BYTES - 1L}"
        } else {
            rangeHeader
        }
        reqBuilder.header("Range", effectiveRange)
        if (method == "HEAD") reqBuilder.head() else reqBuilder.get()

        client.newCall(reqBuilder.build()).execute().use { resp ->
            val respHeaders = exchange.responseHeaders
            respHeaders.set("Content-Type", resp.header("Content-Type") ?: track.contentType)
            respHeaders.set("Accept-Ranges", "bytes")
            resp.header("Content-Range")?.let { respHeaders.set("Content-Range", it) }

            val body = resp.body
            val contentLen = resp.header("Content-Length")?.toLongOrNull() ?: body.contentLength()
            if (method == "HEAD") {
                if (contentLen >= 0) respHeaders.set("Content-Length", contentLen.toString())
                exchange.sendResponseHeaders(resp.code, -1)
                return
            }
            if (contentLen == 0L) {
                exchange.sendResponseHeaders(resp.code, -1)
                return
            }
            val sendLen = if (contentLen > 0L) contentLen else 0L
            exchange.sendResponseHeaders(resp.code, sendLen)
            exchange.responseBody.use { out ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
        }
    }
}
