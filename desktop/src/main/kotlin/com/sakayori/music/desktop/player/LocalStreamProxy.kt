package com.sakayori.music.desktop.player

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Built-in loopback HTTP Byte-Range proxy on 127.0.0.1 backed by OkHttpClient.
 * Avoids native Windows/libmpv TLS, CA bundle, proxy, and User-Agent rejections on googlevideo.com streams.
 */
object LocalStreamProxy {
    private data class UpstreamTrack(
        val url: String,
        val userAgent: String,
        val contentType: String,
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

    fun register(gen: Int, url: String, userAgent: String, mimeType: String): String? {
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
        tracks[gen] = UpstreamTrack(url = url, userAgent = userAgent, contentType = contentType)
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

            val reqBuilder = Request.Builder()
                .url(track.url)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
            if (track.userAgent.isNotBlank()) {
                reqBuilder.header("User-Agent", track.userAgent)
            }
            if (!rangeHeader.isNullOrBlank()) {
                reqBuilder.header("Range", rangeHeader)
            }

            if (method == "HEAD") {
                reqBuilder.head()
            } else {
                reqBuilder.get()
            }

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
        } catch (_: Throwable) {
            runCatching { exchange.close() }
        } finally {
            runCatching { exchange.close() }
        }
    }
}
