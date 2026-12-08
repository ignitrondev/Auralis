package com.ignitrondev.auralis.desktop

import com.ignitrondev.auralis.provider.api.PlayableStream
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import javafx.application.Platform
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import javafx.util.Duration
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

internal class DesktopAudioPlayer(
    private val onPlayingChanged: (Boolean) -> Unit,
    private val onProgressChanged: (positionMs: Long, durationMs: Long) -> Unit,
    private val onEnded: () -> Unit,
    private val onError: (String) -> Unit,
) : AutoCloseable {
    private var mediaPlayer: MediaPlayer? = null
    private val proxy = LocalAudioStreamProxy()

    @Volatile
    private var currentVolume: Double = 0.85

    fun play(stream: PlayableStream) {
        val localUrl = try {
            proxy.register(stream)
        } catch (error: Exception) {
            onPlayingChanged(false)
            onError(error.message ?: "Could not prepare the local audio stream.")
            return
        }
        onFx {
            try {
                mediaPlayer?.dispose()
                val media = Media(localUrl)
                val next = MediaPlayer(media)
                next.volume = currentVolume
                mediaPlayer = next
                media.setOnError {
                    onPlayingChanged(false)
                    onError(media.error?.message ?: "Could not load this audio stream.")
                }
                next.currentTimeProperty().addListener { _, _, newTime ->
                    val posMs = newTime?.toMillis()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    val totalMs = next.totalDuration?.takeIf { !it.isUnknown && !it.isIndefinite }?.toMillis()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    onProgressChanged(posMs, totalMs)
                }
                next.setOnReady {
                    val totalMs = next.totalDuration?.takeIf { !it.isUnknown && !it.isIndefinite }?.toMillis()?.toLong()?.coerceAtLeast(0L) ?: 0L
                    onProgressChanged(0L, totalMs)
                    next.play()
                    onPlayingChanged(true)
                }
                next.setOnError {
                    onPlayingChanged(false)
                    onError(next.error?.message ?: "This audio format is not supported by the desktop player.")
                }
                next.setOnEndOfMedia {
                    onPlayingChanged(false)
                    onEnded()
                }
            } catch (error: Exception) {
                onPlayingChanged(false)
                onError(error.message ?: "Could not start the desktop audio player.")
            }
        }
    }

    fun seekTo(positionMs: Long) {
        onFx {
            val current = mediaPlayer ?: return@onFx
            val total = current.totalDuration?.takeIf { !it.isUnknown && !it.isIndefinite }?.toMillis() ?: return@onFx
            val clamped = positionMs.toDouble().coerceIn(0.0, total)
            current.seek(Duration.millis(clamped))
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f).toDouble()
        currentVolume = clamped
        onFx {
            mediaPlayer?.volume = clamped
        }
    }

    fun toggle() {
        onFx {
            val current = mediaPlayer ?: return@onFx
            if (current.status == MediaPlayer.Status.PLAYING) {
                current.pause()
                onPlayingChanged(false)
            } else {
                current.play()
                onPlayingChanged(true)
            }
        }
    }

    override fun close() {
        proxy.close()
        onFx {
            mediaPlayer?.dispose()
            mediaPlayer = null
            Platform.exit()
        }
    }

    private fun onFx(block: () -> Unit) {
        startJavaFx()
        if (Platform.isFxApplicationThread()) block() else Platform.runLater(block)
    }

    private companion object {
        val started = AtomicBoolean(false)

        fun startJavaFx() {
            if (!started.compareAndSet(false, true)) return
            val ready = CountDownLatch(1)
            Platform.startup {
                Platform.setImplicitExit(false)
                ready.countDown()
            }
            ready.await()
        }
    }
}

private class LocalAudioStreamProxy : AutoCloseable {
    private val tokenCounter = AtomicLong(0L)
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "orbiters-audio-proxy").apply { isDaemon = true }
    }

    @Volatile
    private var activeToken: Long = -1L

    @Volatile
    private var activeStream: PlayableStream? = null

    @Volatile
    private var server: HttpServer? = null

    fun register(stream: PlayableStream): String {
        val httpServer = ensureStarted()
        val token = tokenCounter.incrementAndGet()
        activeStream = stream
        activeToken = token
        val extension = extensionForMime(stream.mimeType)
        return "http://127.0.0.1:${httpServer.address.port}/stream/$token.$extension"
    }

    @Synchronized
    private fun ensureStarted(): HttpServer {
        server?.let { return it }
        val created = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        created.executor = executor
        created.createContext("/stream/") { exchange -> handleExchange(exchange) }
        created.start()
        server = created
        return created
    }

    private fun handleExchange(exchange: HttpExchange) {
        try {
            val path = exchange.requestURI.path.removePrefix("/stream/")
            val token = path.substringBefore('.').toLongOrNull()
            val stream = activeStream
            if (token == null || token != activeToken || stream == null) {
                exchange.sendResponseHeaders(404, -1L)
                return
            }

            val totalLength = resolveContentLength(stream)
            val contentType = normalizeContentType(stream.mimeType)
            val rangeHeader = exchange.requestHeaders.getFirst("Range")
            val byteRange = parseRangeHeader(rangeHeader, totalLength)

            exchange.responseHeaders.set("Content-Type", contentType)
            exchange.responseHeaders.set("Accept-Ranges", "bytes")
            exchange.responseHeaders.set("Cache-Control", "no-store")

            if (exchange.requestMethod.equals("HEAD", ignoreCase = true)) {
                if (totalLength != null && totalLength > 0L) {
                    exchange.responseHeaders.set("Content-Length", totalLength.toString())
                }
                exchange.sendResponseHeaders(200, -1L)
                return
            }

            if (byteRange != null) {
                val rangeLength = byteRange.second - byteRange.first + 1L
                if (totalLength != null && totalLength > 0L) {
                    exchange.responseHeaders.set("Content-Range", "bytes ${byteRange.first}-${byteRange.second}/$totalLength")
                }
                exchange.sendResponseHeaders(206, rangeLength)
                streamRange(stream, byteRange.first, byteRange.second, exchange)
            } else if (totalLength != null && totalLength > 0L) {
                exchange.sendResponseHeaders(200, totalLength)
                streamRange(stream, 0L, totalLength - 1L, exchange)
            } else {
                exchange.sendResponseHeaders(200, 0L)
                streamUnbounded(stream, exchange)
            }
        } catch (_: IOException) {
        } catch (_: Throwable) {
            try {
                exchange.sendResponseHeaders(502, -1L)
            } catch (_: Throwable) {
            }
        } finally {
            try {
                exchange.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun resolveContentLength(stream: PlayableStream): Long? {
        stream.contentLengthBytes?.takeIf { it > 0L }?.let { return it }
        val connection = openUpstream(stream, rangeStart = 0L, rangeEnd = 0L)
        return try {
            val code = connection.responseCode
            if (code == 206) {
                val contentRange = connection.getHeaderField("Content-Range")
                contentRange?.substringAfter('/', "")?.trim()?.toLongOrNull()?.takeIf { it > 0L }
            } else if (code in 200..299) {
                connection.contentLengthLong.takeIf { it > 0L }
            } else {
                null
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun streamRange(
        stream: PlayableStream,
        start: Long,
        end: Long,
        exchange: HttpExchange,
    ) {
        val output = exchange.responseBody
        val maxChunk = stream.chunkSizeBytes?.takeIf { it > 0L } ?: DEFAULT_CHUNK_BYTES
        val buffer = ByteArray(BUFFER_SIZE)
        var cursor = start
        while (cursor <= end) {
            val chunkEnd = min(end, cursor + maxChunk - 1L)
            val connection = openUpstream(stream, rangeStart = cursor, rangeEnd = chunkEnd)
            try {
                val code = connection.responseCode
                if (code !in 200..299) {
                    throw IOException("upstream HTTP $code")
                }
                connection.inputStream.use { input ->
                    var copied = 0L
                    val expected = chunkEnd - cursor + 1L
                    while (copied < expected) {
                        val toRead = min(buffer.size.toLong(), expected - copied).toInt()
                        val read = input.read(buffer, 0, toRead)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read
                    }
                    if (copied == 0L) break
                    cursor += copied
                }
            } finally {
                connection.disconnect()
            }
        }
        output.flush()
    }

    private fun streamUnbounded(stream: PlayableStream, exchange: HttpExchange) {
        val connection = openUpstream(stream, rangeStart = null, rangeEnd = null)
        try {
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("upstream HTTP $code")
            }
            val buffer = ByteArray(BUFFER_SIZE)
            val output = exchange.responseBody
            connection.inputStream.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                }
            }
            output.flush()
        } finally {
            connection.disconnect()
        }
    }

    private fun openUpstream(
        stream: PlayableStream,
        rangeStart: Long?,
        rangeEnd: Long?,
    ): HttpURLConnection {
        val connection = (URI.create(stream.url).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            for ((key, value) in stream.headers) {
                if (!key.equals("Range", ignoreCase = true)) {
                    setRequestProperty(key, value)
                }
            }
            if (rangeStart != null) {
                val rangeValue = if (rangeEnd != null) "bytes=$rangeStart-$rangeEnd" else "bytes=$rangeStart-"
                setRequestProperty("Range", rangeValue)
            }
        }
        return connection
    }

    private fun parseRangeHeader(header: String?, totalLength: Long?): Pair<Long, Long>? {
        if (header == null || !header.startsWith("bytes=", ignoreCase = true)) return null
        val spec = header.substringAfter('=').substringBefore(',').trim()
        val parts = spec.split('-')
        if (parts.size != 2) return null
        val start = parts[0].trim().toLongOrNull() ?: return null
        if (start < 0L) return null
        val parsedEnd = parts[1].trim().toLongOrNull()
        val end = when {
            parsedEnd != null && totalLength != null -> min(parsedEnd, totalLength - 1L)
            parsedEnd != null -> parsedEnd
            totalLength != null -> totalLength - 1L
            else -> return null
        }
        if (end < start) return null
        return start to end
    }

    private fun extensionForMime(mimeType: String?): String {
        val normalized = mimeType.orEmpty().lowercase()
        return when {
            normalized.contains("mpeg") || normalized.contains("mp3") -> "mp3"
            normalized.contains("mp4") || normalized.contains("m4a") || normalized.contains("aac") -> "m4a"
            else -> "m4a"
        }
    }

    private fun normalizeContentType(mimeType: String?): String {
        val base = mimeType?.substringBefore(';')?.trim().orEmpty()
        return if (base.isNotEmpty()) base else "audio/mp4"
    }

    override fun close() {
        activeStream = null
        activeToken = -1L
        try {
            server?.stop(0)
        } catch (_: Throwable) {
        }
        server = null
        executor.shutdownNow()
    }

    private companion object {
        const val BUFFER_SIZE = 32 * 1024
        const val DEFAULT_CHUNK_BYTES = 512L * 1024L
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 25_000
    }
}
