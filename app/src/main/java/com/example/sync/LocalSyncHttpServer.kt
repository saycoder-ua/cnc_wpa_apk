package com.example.sync

import com.example.domain.BackupJsonCodec
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

data class LocalServerStatus(
  val isRunning: Boolean = false,
  val port: Int = 8080,
  val lanUrl: String = "",
  val lastClientSyncAt: Long = 0L,
  val syncCount: Int = 0,
  val errorMessage: String? = null,
)

/**
 * Lightweight embedded LAN HTTP/1.1 sync server launched when an Admin signs in.
 * Implements `/api/ping` and `/api/sync` compatible with [CncServerClient].
 * Authenticates sync requests using constant-time verification of the `x-key` header.
 */
class LocalSyncHttpServer(
  private val workshopNameProvider: () -> String,
  private val deviceIdProvider: () -> String,
  private val mergeHandler: suspend (WorkshopSnapshot) -> WorkshopSnapshot,
  private val assetProvider: ((String) -> Pair<String, ByteArray>?)? = null,
) {
  private val running = AtomicBoolean(false)
  private val syncCount = AtomicInteger(0)
  private val lastClientAt = AtomicLong(0L)
  private var serverSocket: ServerSocket? = null
  private val executor = Executors.newCachedThreadPool()

  private val _status = MutableStateFlow(LocalServerStatus())
  val status: StateFlow<LocalServerStatus> = _status.asStateFlow()

  private var activePort: Int = 8080
  private var activeKey: String = ""

  fun start(port: Int, accessKey: String) {
    val cleanPort = port.coerceIn(1024, 65535)
    val cleanKey = accessKey.trim()
    if (running.get() && activePort == cleanPort && activeKey == cleanKey) {
      return
    }
    stop()
    if (cleanKey.isBlank()) {
      _status.value =
        LocalServerStatus(
          isRunning = false,
          port = cleanPort,
          errorMessage = "Не задано ключ доступу локального сервера",
        )
      return
    }

    activePort = cleanPort
    activeKey = cleanKey
    running.set(true)

    executor.execute {
      try {
        val ss =
          ServerSocket().apply {
            reuseAddress = true
            bind(java.net.InetSocketAddress(cleanPort), 32)
          }
        serverSocket = ss
        val ip = detectLanIpv4()
        val url = "http://$ip:$cleanPort"
        _status.value =
          LocalServerStatus(
            isRunning = true,
            port = cleanPort,
            lanUrl = url,
            lastClientSyncAt = lastClientAt.get(),
            syncCount = syncCount.get(),
            errorMessage = null,
          )
        while (running.get()) {
          val client =
            try {
              ss.accept()
            } catch (_: SocketException) {
              break
            }
          executor.execute { handleClient(client) }
        }
      } catch (e: Exception) {
        if (running.get()) {
          _status.value =
            LocalServerStatus(
              isRunning = false,
              port = cleanPort,
              errorMessage = e.localizedMessage ?: "Помилка запуску сервера",
            )
        }
      } finally {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        if (_status.value.isRunning) {
          _status.value = _status.value.copy(isRunning = false)
        }
      }
    }
  }

  fun stop() {
    running.set(false)
    runCatching { serverSocket?.close() }
    serverSocket = null
    _status.value =
      _status.value.copy(
        isRunning = false,
        errorMessage = null,
      )
  }

  private fun handleClient(socket: Socket) {
    socket.use { sock ->
      sock.soTimeout = 10_000
      val input = BufferedInputStream(sock.getInputStream())
      val output = sock.getOutputStream()

      val headerBytes = readUntilHeaderEnd(input) ?: return
      val headerText = headerBytes.toString(Charsets.ISO_8859_1)
      val lines = headerText.split("\r\n")
      if (lines.isEmpty()) return

      val reqParts = lines[0].split(" ")
      if (reqParts.size < 2) {
        writeJsonResponse(output, 400, "Bad Request", """{"ok":false,"error":"Malformed request"}""")
        return
      }
      val method = reqParts[0].uppercase()
      val path = reqParts[1].substringBefore("?")

      val headers = mutableMapOf<String, String>()
      for (i in 1 until lines.size) {
        val idx = lines[i].indexOf(':')
        if (idx > 0) {
          headers[lines[i].substring(0, idx).trim().lowercase()] = lines[i].substring(idx + 1).trim()
        }
      }

      if (method == "OPTIONS") {
        writeJsonResponse(output, 204, "No Content", "")
        return
      }

      when {
        method == "GET" && path == "/api/ping" -> {
          val providedKey = headers["x-key"] ?: headers["x-access-key"] ?: ""
          if (providedKey.isNotEmpty() && !constantTimeEquals(providedKey, activeKey)) {
            writeJsonResponse(output, 401, "Unauthorized", """{"ok":false,"error":"Invalid x-key"}""")
            return
          }
          val resp =
            JSONObject()
              .put("ok", true)
              .put("app", "CNC Plus WPA")
              .put("mode", "android_lan_host")
              .put("workshop", workshopNameProvider())
              .put("deviceId", deviceIdProvider())
              .put("timestamp", System.currentTimeMillis())
              .toString()
          writeJsonResponse(output, 200, "OK", resp)
        }
        method == "POST" && path == "/api/sync" -> {
          val providedKey = headers["x-key"] ?: headers["x-access-key"] ?: ""
          if (!constantTimeEquals(providedKey, activeKey)) {
            writeJsonResponse(output, 401, "Unauthorized", """{"ok":false,"error":"Unauthorized"}""")
            return
          }
          val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
          if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
            writeJsonResponse(output, 413, "Payload Too Large", """{"ok":false,"error":"Body too large"}""")
            return
          }
          val bodyBytes = readExactBytes(input, contentLength)
          val bodyStr = String(bodyBytes, StandardCharsets.UTF_8)
          val result =
            runCatching {
              val root = JSONObject(bodyStr)
              val stateObj = root.optJSONObject("state") ?: root
              val incoming = BackupJsonCodec.jsonToSnapshot(stateObj)
              val merged = runBlocking { mergeHandler(incoming) }
              val now = System.currentTimeMillis()
              lastClientAt.set(now)
              val count = syncCount.incrementAndGet()
              _status.value =
                _status.value.copy(
                  isRunning = running.get(),
                  lastClientSyncAt = now,
                  syncCount = count,
                )
              JSONObject()
                .put("ok", true)
                .put("timestamp", now)
                .put("state", BackupJsonCodec.snapshotToJson(merged))
                .toString()
            }
          result
            .onSuccess { json -> writeJsonResponse(output, 200, "OK", json) }
            .onFailure {
              writeJsonResponse(output, 400, "Bad Request", """{"ok":false,"error":"Invalid sync payload"}""")
            }
        }
        method == "GET" && path.startsWith("/api/").not() -> {
          val asset = assetProvider?.invoke(path)
          if (asset != null) {
            val cacheHeader =
              if (path == "/sw.js" || path == "/" || path == "/index.html") {
                "no-cache"
              } else {
                "public, max-age=3600"
              }
            writeRawResponse(output, 200, "OK", asset.first, asset.second, cacheHeader)
          } else {
            writeJsonResponse(output, 404, "Not Found", """{"ok":false,"error":"Not found"}""")
          }
        }
        else -> {
          writeJsonResponse(output, 404, "Not Found", """{"ok":false,"error":"Not found"}""")
        }
      }
    }
  }

  private fun readUntilHeaderEnd(input: BufferedInputStream): ByteArray? {
    val buf = ByteArrayOutputStream()
    var prev3 = 0
    var prev2 = 0
    var prev1 = 0
    while (buf.size() < MAX_HEADER_BYTES) {
      val b = input.read()
      if (b == -1) return null
      buf.write(b)
      if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
        return buf.toByteArray()
      }
      prev3 = prev2
      prev2 = prev1
      prev1 = b
    }
    return null
  }

  private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray {
    if (length <= 0) return ByteArray(0)
    val out = ByteArray(length)
    var read = 0
    while (read < length) {
      val n = input.read(out, read, length - read)
      if (n <= 0) break
      read += n
    }
    return if (read == length) out else out.copyOf(read)
  }

  private fun writeJsonResponse(output: java.io.OutputStream, code: Int, reason: String, body: String) {
    writeRawResponse(
      output = output,
      code = code,
      reason = reason,
      contentType = "application/json; charset=utf-8",
      bodyBytes = body.toByteArray(StandardCharsets.UTF_8),
      cacheControl = "no-store",
    )
  }

  private fun writeRawResponse(
    output: java.io.OutputStream,
    code: Int,
    reason: String,
    contentType: String,
    bodyBytes: ByteArray,
    cacheControl: String = "no-store",
  ) {
    val header =
      buildString {
        append("HTTP/1.1 $code $reason\r\n")
        append("Content-Type: $contentType\r\n")
        append("Content-Length: ${bodyBytes.size}\r\n")
        append("Cache-Control: $cacheControl\r\n")
        append("Connection: close\r\n")
        append("Access-Control-Allow-Origin: *\r\n")
        append("Access-Control-Allow-Headers: Content-Type, x-key, x-access-key\r\n")
        append("Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n")
        append("\r\n")
      }
    output.write(header.toByteArray(Charsets.ISO_8859_1))
    if (bodyBytes.isNotEmpty()) output.write(bodyBytes)
    output.flush()
  }

  private fun constantTimeEquals(a: String, b: String): Boolean {
    return MessageDigest.isEqual(
      a.toByteArray(StandardCharsets.UTF_8),
      b.toByteArray(StandardCharsets.UTF_8),
    )
  }

  companion object {
    private const val MAX_HEADER_BYTES = 16 * 1024
    private const val MAX_BODY_BYTES = 5 * 1024 * 1024

    fun detectLanIpv4(): String {
      return runCatching {
          val candidates = mutableListOf<String>()
          val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
          while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
              val addr = addrs.nextElement()
              if (addr is Inet4Address && !addr.isLoopbackAddress) {
                val ip = addr.hostAddress ?: continue
                if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                  candidates.add(0, ip)
                } else {
                  candidates.add(ip)
                }
              }
            }
          }
          candidates.firstOrNull() ?: "127.0.0.1"
        }
        .getOrDefault("127.0.0.1")
    }
  }
}
