package com.example.sync

import com.example.domain.BackupJsonCodec
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

sealed interface NetworkResult<out T> {
  data class Success<T>(val data: T) : NetworkResult<T>
  data class Error(val messageRu: String) : NetworkResult<Nothing>
}

object WorkshopHttpClient {
  val client: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .writeTimeout(10, TimeUnit.SECONDS)
      .build()
  }

  val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  fun normalizeServerUrl(raw: String): String? {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isEmpty()) return null
    val parsed = trimmed.toHttpUrlOrNull() ?: return null
    if (parsed.scheme != "http" && parsed.scheme != "https") return null
    return parsed.toString().trimEnd('/')
  }
}

data class PingInfo(val latencyMs: Long, val message: String, val isHttps: Boolean)

/**
 * HTTP sync client compatible with CNC Plus WPA Node.js server (`/api/ping`, `/api/sync`).
 * Access key is always transmitted in the `x-key` HTTP header, never in the URL query string.
 */
object CncServerClient {
  suspend fun ping(serverUrl: String, accessKey: String): NetworkResult<PingInfo> =
    withContext(Dispatchers.IO) {
      val base =
        WorkshopHttpClient.normalizeServerUrl(serverUrl)
          ?: return@withContext NetworkResult.Error("Невірна адреса сервера (http:// або https://)")
      val isHttps = base.startsWith("https://")
      val requestBuilder =
        Request.Builder().url("$base/api/ping").get().addHeader("Accept", "application/json")
      if (accessKey.isNotBlank()) {
        requestBuilder.addHeader("x-key", accessKey.trim())
      }
      val started = System.currentTimeMillis()
      try {
        WorkshopHttpClient.client.newCall(requestBuilder.build()).execute().use { resp ->
          val latency = (System.currentTimeMillis() - started).coerceAtLeast(1L)
          if (resp.isSuccessful) {
            NetworkResult.Success(
              PingInfo(
                latencyMs = latency,
                message = "Сервер доступний (${latency} мс, ${if (isHttps) "HTTPS" else "LAN HTTP"})",
                isHttps = isHttps,
              )
            )
          } else if (resp.code == 401 || resp.code == 403) {
            NetworkResult.Error("Доступ відхилено (HTTP ${resp.code}). Перевірте ключ x-key.")
          } else {
            NetworkResult.Error("Відповідь сервера: HTTP ${resp.code} (${latency} мс)")
          }
        }
      } catch (e: IOException) {
        NetworkResult.Error("Немає зв'язку з сервером: ${e.localizedMessage ?: "тайм-аут"}")
      }
    }

  suspend fun sync(
    serverUrl: String,
    accessKey: String,
    localSnapshot: WorkshopSnapshot,
    deviceId: String,
  ): NetworkResult<WorkshopSnapshot> =
    withContext(Dispatchers.IO) {
      val base =
        WorkshopHttpClient.normalizeServerUrl(serverUrl)
          ?: return@withContext NetworkResult.Error("Адрес сервера не задан")
      if (accessKey.isBlank()) {
        return@withContext NetworkResult.Error("Не указан личный ключ доступа (x-key)")
      }
      val payload =
        JSONObject()
          .put("deviceId", deviceId)
          .put("timestamp", System.currentTimeMillis())
          .put("state", BackupJsonCodec.snapshotToJson(localSnapshot))
          .toString()
      val request =
        Request.Builder()
          .url("$base/api/sync")
          .post(payload.toRequestBody(WorkshopHttpClient.jsonMediaType))
          .addHeader("x-key", accessKey.trim())
          .addHeader("Accept", "application/json")
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          val body = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            return@withContext NetworkResult.Error(
              if (resp.code == 401 || resp.code == 403) "Неверный ключ x-key (HTTP ${resp.code})"
              else "Ошибка синхронизации: HTTP ${resp.code}"
            )
          }
          val root = JSONObject(body)
          val remoteJson = root.optJSONObject("state") ?: root
          val parsed = BackupJsonCodec.jsonToSnapshot(remoteJson)
          NetworkResult.Success(parsed)
        }
      } catch (e: Exception) {
        NetworkResult.Error("Ошибка обмена с сервером: ${e.localizedMessage ?: "неизвестно"}")
      }
    }
}

data class TelegramUpdate(
  val updateId: Long,
  val chatId: String,
  val senderUserId: String,
  val senderName: String,
  val text: String,
  val messageId: Long = 0L,
  val callbackQueryId: String = "",
  val callbackData: String = "",
  val isCallback: Boolean = false,
)

/**
 * Direct Telegram Bot API client for rich HTML alerts, inline quick-navigation keyboards,
 * callback_query handling, command menu, and remote control polling.
 * Tokens are supplied by the user in Settings and never hardcoded or logged.
 */
object TelegramBotClient {
  suspend fun sendMessage(
    botToken: String,
    chatId: String,
    text: String,
    htmlMode: Boolean = true,
    replyMarkupJson: JSONObject? = null,
  ): NetworkResult<String> =
    withContext(Dispatchers.IO) {
      val cleanToken = botToken.trim()
      val cleanChatId = chatId.trim()
      if (cleanToken.isEmpty() || cleanChatId.isEmpty()) {
        return@withContext NetworkResult.Error("Вкажіть токен бота і Chat ID у налаштуваннях Telegram")
      }
      val body =
        JSONObject()
          .put("chat_id", cleanChatId)
          .put("text", text)
          .put("disable_web_page_preview", true)
          .apply {
            if (htmlMode) put("parse_mode", "HTML")
            if (replyMarkupJson != null) put("reply_markup", replyMarkupJson)
          }
          .toString()
      val request =
        Request.Builder()
          .url("https://api.telegram.org/bot$cleanToken/sendMessage")
          .post(body.toRequestBody(WorkshopHttpClient.jsonMediaType))
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          if (resp.isSuccessful) {
            NetworkResult.Success("Повідомлення надіслано в Telegram")
          } else {
            // Fallback to plain text if HTML entity failed
            if (htmlMode && resp.code == 400) {
              val plainBody =
                JSONObject()
                  .put("chat_id", cleanChatId)
                  .put("text", text.replace(Regex("<[^>]+>"), ""))
                  .put("disable_web_page_preview", true)
                  .apply { if (replyMarkupJson != null) put("reply_markup", replyMarkupJson) }
                  .toString()
              val retryReq =
                Request.Builder()
                  .url("https://api.telegram.org/bot$cleanToken/sendMessage")
                  .post(plainBody.toRequestBody(WorkshopHttpClient.jsonMediaType))
                  .build()
              WorkshopHttpClient.client.newCall(retryReq).execute().use { r2 ->
                if (r2.isSuccessful) return@withContext NetworkResult.Success("Повідомлення надіслано в Telegram")
              }
            }
            NetworkResult.Error("Telegram відхилив запит (HTTP ${resp.code}). Перевірте токен, Chat ID та /start у бота.")
          }
        }
      } catch (e: IOException) {
        NetworkResult.Error("Немає зв'язку з Telegram API: ${e.localizedMessage ?: "помилка мережі"}")
      }
    }

  suspend fun editMessageText(
    botToken: String,
    chatId: String,
    messageId: Long,
    text: String,
    htmlMode: Boolean = true,
    replyMarkupJson: JSONObject? = null,
  ): NetworkResult<String> =
    withContext(Dispatchers.IO) {
      val cleanToken = botToken.trim()
      val cleanChatId = chatId.trim()
      if (cleanToken.isEmpty() || cleanChatId.isEmpty() || messageId <= 0L) {
        return@withContext sendMessage(cleanToken, cleanChatId, text, htmlMode, replyMarkupJson)
      }
      val body =
        JSONObject()
          .put("chat_id", cleanChatId)
          .put("message_id", messageId)
          .put("text", text)
          .put("disable_web_page_preview", true)
          .apply {
            if (htmlMode) put("parse_mode", "HTML")
            if (replyMarkupJson != null) put("reply_markup", replyMarkupJson)
          }
          .toString()
      val request =
        Request.Builder()
          .url("https://api.telegram.org/bot$cleanToken/editMessageText")
          .post(body.toRequestBody(WorkshopHttpClient.jsonMediaType))
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          val respText = resp.body?.string().orEmpty()
          if (resp.isSuccessful || respText.contains("message is not modified", ignoreCase = true)) {
            NetworkResult.Success("Оновлено")
          } else {
            // Fallback to new message if message can no longer be edited
            sendMessage(cleanToken, cleanChatId, text, htmlMode, replyMarkupJson)
          }
        }
      } catch (e: IOException) {
        NetworkResult.Error("Немає зв'язку з Telegram API: ${e.localizedMessage ?: "помилка мережі"}")
      }
    }

  suspend fun answerCallbackQuery(
    botToken: String,
    callbackQueryId: String,
    text: String = "",
    showAlert: Boolean = false,
  ): NetworkResult<String> =
    withContext(Dispatchers.IO) {
      val cleanToken = botToken.trim()
      if (cleanToken.isEmpty() || callbackQueryId.isBlank()) {
        return@withContext NetworkResult.Success("")
      }
      val body =
        JSONObject()
          .put("callback_query_id", callbackQueryId)
          .apply {
            if (text.isNotBlank()) put("text", text.take(190))
            if (showAlert) put("show_alert", true)
          }
          .toString()
      val request =
        Request.Builder()
          .url("https://api.telegram.org/bot$cleanToken/answerCallbackQuery")
          .post(body.toRequestBody(WorkshopHttpClient.jsonMediaType))
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          if (resp.isSuccessful) NetworkResult.Success("OK")
          else NetworkResult.Error("HTTP ${resp.code}")
        }
      } catch (e: IOException) {
        NetworkResult.Error(e.localizedMessage ?: "Network error")
      }
    }

  suspend fun getUpdates(
    botToken: String,
    offset: Long,
  ): NetworkResult<List<TelegramUpdate>> =
    withContext(Dispatchers.IO) {
      val cleanToken = botToken.trim()
      if (cleanToken.isEmpty()) return@withContext NetworkResult.Success(emptyList())
      val url =
        "https://api.telegram.org/bot$cleanToken/getUpdates?timeout=0&limit=20&offset=$offset&allowed_updates=%5B%22message%22%2C%22callback_query%22%5D"
      val request = Request.Builder().url(url).get().build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          if (!resp.isSuccessful) {
            return@withContext NetworkResult.Error("Telegram getUpdates HTTP ${resp.code}")
          }
          val root = JSONObject(resp.body?.string().orEmpty())
          if (!root.optBoolean("ok", false)) {
            return@withContext NetworkResult.Error("Telegram API повернув помилку")
          }
          val arr = root.optJSONArray("result") ?: return@withContext NetworkResult.Success(emptyList())
          val list = mutableListOf<TelegramUpdate>()
          for (i in 0 until arr.length()) {
            val u = arr.optJSONObject(i) ?: continue
            val updateId = u.optLong("update_id", 0L)

            val cq = u.optJSONObject("callback_query")
            if (cq != null) {
              val cqId = cq.optString("id")
              val data = cq.optString("data").trim()
              val from = cq.optJSONObject("from")
              val msg = cq.optJSONObject("message")
              val chatId = msg?.optJSONObject("chat")?.optLong("id")?.toString().orEmpty()
              val messageId = msg?.optLong("message_id", 0L) ?: 0L
              if (data.isNotEmpty() && chatId.isNotEmpty()) {
                list +=
                  TelegramUpdate(
                    updateId = updateId,
                    chatId = chatId,
                    senderUserId = from?.optLong("id")?.toString().orEmpty(),
                    senderName = formatSenderName(from),
                    text = data,
                    messageId = messageId,
                    callbackQueryId = cqId,
                    callbackData = data,
                    isCallback = true,
                  )
              }
              continue
            }

            val msg = u.optJSONObject("message") ?: continue
            val text = msg.optString("text").trim()
            if (text.isEmpty()) continue
            val chat = msg.optJSONObject("chat") ?: continue
            val from = msg.optJSONObject("from")
            list +=
              TelegramUpdate(
                updateId = updateId,
                chatId = chat.optLong("id").toString(),
                senderUserId = from?.optLong("id")?.toString().orEmpty(),
                senderName = formatSenderName(from),
                text = text,
                messageId = msg.optLong("message_id", 0L),
              )
          }
          NetworkResult.Success(list)
        }
      } catch (e: Exception) {
        NetworkResult.Error(e.localizedMessage ?: "Помилка опитування Telegram")
      }
    }

  private fun formatSenderName(from: JSONObject?): String =
    listOfNotNull(
      from?.optString("first_name")?.takeIf { it.isNotBlank() },
      from?.optString("last_name")?.takeIf { it.isNotBlank() },
    ).joinToString(" ").ifBlank { from?.optString("username").orEmpty() }

  suspend fun setMyCommands(botToken: String, commands: List<Pair<String, String>>): NetworkResult<String> =
    withContext(Dispatchers.IO) {
      val cleanToken = botToken.trim()
      if (cleanToken.isEmpty()) return@withContext NetworkResult.Error("Не вказано токен бота")
      val arr = org.json.JSONArray()
      commands.forEach { (cmd, desc) ->
        arr.put(JSONObject().put("command", cmd).put("description", desc))
      }
      val body = JSONObject().put("commands", arr).toString()
      val request =
        Request.Builder()
          .url("https://api.telegram.org/bot$cleanToken/setMyCommands")
          .post(body.toRequestBody(WorkshopHttpClient.jsonMediaType))
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          if (resp.isSuccessful) NetworkResult.Success("Меню команд бота оновлено")
          else NetworkResult.Error("Помилка setMyCommands: HTTP ${resp.code}")
        }
      } catch (e: IOException) {
        NetworkResult.Error("Немає зв'язку з Telegram API")
      }
    }

  suspend fun sendPhoto(
    botToken: String,
    chatId: String,
    photoFile: File,
    caption: String,
    htmlMode: Boolean = true,
  ): NetworkResult<String> =
    withContext(Dispatchers.IO) {
      val cleanToken = botToken.trim()
      val cleanChatId = chatId.trim()
      if (cleanToken.isEmpty() || cleanChatId.isEmpty()) {
        return@withContext NetworkResult.Error("Вкажіть токен бота і Chat ID у налаштуваннях Telegram")
      }
      if (!photoFile.exists() || photoFile.length() == 0L) {
        return@withContext sendMessage(cleanToken, cleanChatId, caption, htmlMode = htmlMode)
      }
      val mimeType =
        when (photoFile.extension.lowercase()) {
          "png" -> "image/png"
          "webp" -> "image/webp"
          else -> "image/jpeg"
        }
      val bodyBuilder =
        MultipartBody.Builder()
          .setType(MultipartBody.FORM)
          .addFormDataPart("chat_id", cleanChatId)
          .addFormDataPart("caption", caption.take(1000))
          .addFormDataPart(
            "photo",
            photoFile.name,
            photoFile.asRequestBody(mimeType.toMediaType()),
          )
      if (htmlMode) {
        bodyBuilder.addFormDataPart("parse_mode", "HTML")
      }
      val request =
        Request.Builder()
          .url("https://api.telegram.org/bot$cleanToken/sendPhoto")
          .post(bodyBuilder.build())
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          if (resp.isSuccessful) {
            NetworkResult.Success("Фото надіслано в Telegram")
          } else {
            // Fallback to text alert if Telegram rejects photo
            sendMessage(cleanToken, cleanChatId, caption, htmlMode = htmlMode)
          }
        }
      } catch (e: IOException) {
        NetworkResult.Error("Немає зв'язку з Telegram API: ${e.localizedMessage ?: "помилка мережі"}")
      }
    }
}

/**
 * Pushes workshop snapshot to Google Apps Script webhook (`google/Code.gs`).
 */
object GoogleSheetsClient {
  suspend fun pushSnapshot(
    webhookUrl: String,
    token: String,
    snapshot: WorkshopSnapshot,
  ): NetworkResult<String> =
    withContext(Dispatchers.IO) {
      val normalized =
        WorkshopHttpClient.normalizeServerUrl(webhookUrl)
          ?: return@withContext NetworkResult.Error("Укажите корректный HTTPS URL веб-приложения Google Apps Script")
      if (!normalized.startsWith("https://")) {
        return@withContext NetworkResult.Error("Для Google Таблицы требуется HTTPS-ссылка")
      }
      val payload =
        BackupJsonCodec.snapshotToJson(snapshot).put("token", token.trim()).toString()
      val request =
        Request.Builder()
          .url(normalized)
          .post(payload.toRequestBody(WorkshopHttpClient.jsonMediaType))
          .build()
      try {
        WorkshopHttpClient.client.newCall(request).execute().use { resp ->
          if (resp.isSuccessful) {
            NetworkResult.Success("Данные отправлены в Google Таблицу")
          } else {
            NetworkResult.Error("Ошибка Google Таблицы (HTTP ${resp.code})")
          }
        }
      } catch (e: IOException) {
        NetworkResult.Error("Не удалось подключиться к Google Apps Script")
      }
    }
}
