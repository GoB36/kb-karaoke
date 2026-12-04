package com.kb.karaoke.network

import com.kb.karaoke.model.NasConfig
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Local loopback HTTP proxy (127.0.0.1) that attaches Basic Auth headers and forwards
 * byte-range requests to a WebDAV/HTTP NAS so LibVLC can stream and seek smoothly.
 */
class LocalAuthProxy {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val executor = Executors.newCachedThreadPool()
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var running = false
    @Volatile
    private var nasConfig: NasConfig = NasConfig()

    fun updateConfig(config: NasConfig) {
        nasConfig = config
    }

    fun start(): Int {
        val existing = serverSocket
        if (running && existing != null && !existing.isClosed) {
            return existing.localPort
        }
        val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        serverSocket = socket
        running = true
        executor.execute {
            while (running && !socket.isClosed) {
                try {
                    val clientSocket = socket.accept()
                    executor.execute { handleClient(clientSocket) }
                } catch (_: Exception) {
                    if (!running) break
                }
            }
        }
        return socket.localPort
    }

    fun buildProxiedUrl(remoteUrl: String): String {
        val port = start()
        val encoded = URLEncoder.encode(remoteUrl, "UTF-8")
        return "http://127.0.0.1:$port/stream?url=$encoded"
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        executor.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
        socket.use { sock ->
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase()
            val target = parts[1]

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(':').trim()
                }
            }

            val rawUrl = target.substringAfter("url=", "")
            val remoteUrl = URLDecoder.decode(rawUrl, "UTF-8")
            if (!remoteUrl.startsWith("http://", true) && !remoteUrl.startsWith("https://", true)) {
                val err = "HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n"
                sock.getOutputStream().write(err.toByteArray())
                return
            }

            val reqBuilder = Request.Builder().url(remoteUrl)
            if (method == "HEAD") {
                reqBuilder.head()
            } else {
                reqBuilder.get()
            }
            if (!rangeHeader.isNullOrBlank()) {
                reqBuilder.header("Range", rangeHeader)
            }
            val cfg = nasConfig
            if (cfg.username.isNotBlank() || cfg.password.isNotBlank()) {
                reqBuilder.header("Authorization", Credentials.basic(cfg.username, cfg.password))
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val out = sock.getOutputStream()
                val statusLine = "HTTP/1.1 ${resp.code} ${resp.message.ifBlank { "OK" }}\r\n"
                val sb = StringBuilder(statusLine)
                resp.header("Content-Type")?.let { sb.append("Content-Type: ").append(it).append("\r\n") }
                resp.header("Content-Length")?.let { sb.append("Content-Length: ").append(it).append("\r\n") }
                resp.header("Content-Range")?.let { sb.append("Content-Range: ").append(it).append("\r\n") }
                resp.header("Accept-Ranges")?.let { sb.append("Accept-Ranges: ").append(it).append("\r\n") }
                sb.append("Connection: close\r\n\r\n")
                out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))

                if (method != "HEAD") {
                    val bodyStream = resp.body?.byteStream()
                    if (bodyStream != null) {
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = bodyStream.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                out.flush()
            }
        }
    }
}
