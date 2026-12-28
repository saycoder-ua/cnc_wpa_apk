package com.example.domain

import com.example.data.AppLanguage
import com.example.sync.WorkshopHttpClient
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class QrPairingPayload(
  val serverUrl: String,
  val accessKey: String = "",
  val language: AppLanguage? = null,
)

/**
 * Generates and parses QR / deep-link pairing codes (`cncwpa://pair?server=...&key=...&lang=uk`).
 * Uses pure JDK URI/URL codecs for portability across Android and JVM unit tests.
 * Never embeds plaintext employee PINs.
 */
object QrPairingCodec {
  fun buildPairingUri(serverUrl: String, accessKey: String, language: AppLanguage): String {
    val normalized = WorkshopHttpClient.normalizeServerUrl(serverUrl) ?: serverUrl.trim()
    val enc = StandardCharsets.UTF_8.name()
    val params = mutableListOf("server=${URLEncoder.encode(normalized, enc)}")
    if (accessKey.isNotBlank()) {
      params += "key=${URLEncoder.encode(accessKey.trim(), enc)}"
    }
    params += "lang=${URLEncoder.encode(language.code, enc)}"
    return "cncwpa://pair?${params.joinToString("&")}"
  }

  fun parsePairingText(raw: String): QrPairingPayload? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    return runCatching {
        if (trimmed.startsWith("cncwpa://", ignoreCase = true)) {
          val uri = URI(trimmed)
          val queryMap = parseQuery(uri.rawQuery.orEmpty())
          val rawServer = queryMap["server"] ?: return null
          val server = WorkshopHttpClient.normalizeServerUrl(rawServer) ?: return null
          val key = queryMap["key"].orEmpty().trim()
          val lang =
            when (queryMap["lang"]?.lowercase()) {
              "uk" -> AppLanguage.UK
              "ru" -> AppLanguage.RU
              else -> null
            }
          QrPairingPayload(serverUrl = server, accessKey = key, language = lang)
        } else if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
          val normalized = WorkshopHttpClient.normalizeServerUrl(trimmed) ?: return null
          QrPairingPayload(serverUrl = normalized)
        } else {
          null
        }
      }
      .getOrNull()
  }

  private fun parseQuery(rawQuery: String): Map<String, String> {
    if (rawQuery.isBlank()) return emptyMap()
    val enc = StandardCharsets.UTF_8.name()
    val out = mutableMapOf<String, String>()
    rawQuery.split("&").forEach { pair ->
      val idx = pair.indexOf('=')
      if (idx > 0) {
        val k = URLDecoder.decode(pair.substring(0, idx), enc)
        val v = URLDecoder.decode(pair.substring(idx + 1), enc)
        out[k] = v
      }
    }
    return out
  }
}
