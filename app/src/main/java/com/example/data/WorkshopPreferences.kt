package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import java.util.UUID
import org.json.JSONObject

/**
 * Private app-scoped SharedPreferences wrapper for connection settings,
 * Telegram configuration (seeded from BuildConfig / .env without hardcoding secrets),
 * language preference (UK / RU), auto-sync interval, theme, and role permissions.
 */
class WorkshopPreferences(context: Context) {
  private val prefs: SharedPreferences =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun loadConfig(): WorkshopConfig {
    val existingDeviceId = prefs.getString(KEY_DEVICE_ID, null)
    val deviceId =
      if (existingDeviceId.isNullOrBlank()) {
        "and-${UUID.randomUUID().toString().take(8)}".also {
          prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }
      } else {
        existingDeviceId
      }

    val langCode = prefs.getString(KEY_LANGUAGE, AppLanguage.UK.code) ?: AppLanguage.UK.code
    val lang = if (langCode == AppLanguage.RU.code) AppLanguage.RU else AppLanguage.UK

    // Read BuildConfig defaults injected by Secrets Gradle Plugin (no hardcoded bot token in Kotlin!)
    val rawBuildToken = runCatching { BuildConfig.TELEGRAM_BOT_TOKEN }.getOrDefault("")
    val defaultTgToken =
      if (rawBuildToken.isBlank() || rawBuildToken == "YOUR_TELEGRAM_BOT_TOKEN") "" else rawBuildToken
    val defaultTgAdmin = runCatching { BuildConfig.TELEGRAM_ADMIN_ID }.getOrDefault("294782364")
    val defaultTgChat = runCatching { BuildConfig.TELEGRAM_CHAT_ID }.getOrDefault("-1001204264982")

    val rawLocalKey = prefs.getString(KEY_LOCAL_SERVER_KEY, null)
    val localServerKey =
      if (rawLocalKey.isNullOrBlank()) {
        com.example.security.PinSecurity.generateAccessKeyToken().take(24).also {
          prefs.edit().putString(KEY_LOCAL_SERVER_KEY, it).apply()
        }
      } else {
        rawLocalKey
      }

    return WorkshopConfig(
      workshopName = prefs.getString(KEY_WORKSHOP_NAME, "Цех ЧПУ №1") ?: "Цех ЧПУ №1",
      language = lang,
      deviceId = deviceId,
      serverUrl = prefs.getString(KEY_SERVER_URL, "") ?: "",
      serverKey = prefs.getString(KEY_SERVER_KEY, "") ?: "",
      autoSyncIntervalSec = prefs.getInt(KEY_AUTO_SYNC_SEC, 0),
      backgroundMonitorEnabled = prefs.getBoolean(KEY_BG_MONITOR, false),
      telegramBotToken = prefs.getString(KEY_TG_TOKEN, null)?.ifBlank { defaultTgToken } ?: defaultTgToken,
      telegramChatId = prefs.getString(KEY_TG_CHAT_ID, null)?.ifBlank { defaultTgChat } ?: defaultTgChat,
      telegramAdminId = prefs.getString(KEY_TG_ADMIN_ID, null)?.ifBlank { defaultTgAdmin } ?: defaultTgAdmin,
      tgNotifySos = prefs.getBoolean(KEY_TG_SOS, true),
      tgNotifyPause = prefs.getBoolean(KEY_TG_PAUSE, true),
      tgNotifyLowBar = prefs.getBoolean(KEY_TG_LOW_BAR, true),
      tgNotifyShiftReport = prefs.getBoolean(KEY_TG_SHIFT, true),
      tgNotifyToolMaint = prefs.getBoolean(KEY_TG_TOOL_MAINT, true),
      pushNotifyToolMaint = prefs.getBoolean(KEY_PUSH_TOOL_MAINT, true),
      googleSheetsWebhookUrl = prefs.getString(KEY_GS_URL, "") ?: "",
      darkTheme = prefs.getBoolean(KEY_DARK_THEME, true),
      lastSyncAt = prefs.getLong(KEY_LAST_SYNC, 0L),
      nightShiftBonusPct = prefs.getInt(KEY_NIGHT_BONUS, 20),
      overtimeMultiplier = prefs.getFloat(KEY_OT_MULT, 1.5f).toDouble(),
      localServerEnabled = prefs.getBoolean(KEY_LOCAL_SERVER_ENABLED, true),
      localServerPort = prefs.getInt(KEY_LOCAL_SERVER_PORT, 8080).coerceIn(1024, 65535),
      localServerKey = localServerKey,
      tgBotPollingEnabled = prefs.getBoolean(KEY_TG_BOT_POLLING, true),
      tgDailyDigestEnabled = prefs.getBoolean(KEY_TG_DAILY_DIGEST, true),
      tgDailyDigestHour = prefs.getInt(KEY_TG_DAILY_DIGEST_HOUR, 20).coerceIn(0, 23),
      lastDailyDigestDateIso = prefs.getString(KEY_LAST_DAILY_DIGEST_DATE, "") ?: "",
    )
  }

  fun saveConfig(config: WorkshopConfig) {
    prefs
      .edit()
      .putString(KEY_WORKSHOP_NAME, config.workshopName.trim())
      .putString(KEY_LANGUAGE, config.language.code)
      .putString(KEY_SERVER_URL, config.serverUrl.trim().trimEnd('/'))
      .putString(KEY_SERVER_KEY, config.serverKey.trim())
      .putInt(KEY_AUTO_SYNC_SEC, config.autoSyncIntervalSec.coerceAtLeast(0))
      .putBoolean(KEY_BG_MONITOR, config.backgroundMonitorEnabled)
      .putString(KEY_TG_TOKEN, config.telegramBotToken.trim())
      .putString(KEY_TG_CHAT_ID, config.telegramChatId.trim())
      .putString(KEY_TG_ADMIN_ID, config.telegramAdminId.trim())
      .putBoolean(KEY_TG_SOS, config.tgNotifySos)
      .putBoolean(KEY_TG_PAUSE, config.tgNotifyPause)
      .putBoolean(KEY_TG_LOW_BAR, config.tgNotifyLowBar)
      .putBoolean(KEY_TG_SHIFT, config.tgNotifyShiftReport)
      .putBoolean(KEY_TG_TOOL_MAINT, config.tgNotifyToolMaint)
      .putBoolean(KEY_PUSH_TOOL_MAINT, config.pushNotifyToolMaint)
      .putString(KEY_GS_URL, config.googleSheetsWebhookUrl.trim())
      .putBoolean(KEY_DARK_THEME, config.darkTheme)
      .putLong(KEY_LAST_SYNC, config.lastSyncAt)
      .putInt(KEY_NIGHT_BONUS, config.nightShiftBonusPct.coerceIn(0, 100))
      .putFloat(KEY_OT_MULT, config.overtimeMultiplier.coerceIn(1.0, 3.0).toFloat())
      .putBoolean(KEY_LOCAL_SERVER_ENABLED, config.localServerEnabled)
      .putInt(KEY_LOCAL_SERVER_PORT, config.localServerPort.coerceIn(1024, 65535))
      .putString(KEY_LOCAL_SERVER_KEY, config.localServerKey.trim())
      .putBoolean(KEY_TG_BOT_POLLING, config.tgBotPollingEnabled)
      .putBoolean(KEY_TG_DAILY_DIGEST, config.tgDailyDigestEnabled)
      .putInt(KEY_TG_DAILY_DIGEST_HOUR, config.tgDailyDigestHour.coerceIn(0, 23))
      .putString(KEY_LAST_DAILY_DIGEST_DATE, config.lastDailyDigestDateIso)
      .apply()
  }

  fun loadLastEmployeeId(): String? = prefs.getString(KEY_LAST_EMPLOYEE, null)

  fun saveLastEmployeeId(id: String) {
    prefs.edit().putString(KEY_LAST_EMPLOYEE, id).apply()
  }

  fun loadPermissions(): Map<UserRole, RolePermission> {
    val raw = prefs.getString(KEY_PERMISSIONS_JSON, null) ?: return DefaultPermissions.defaultMap()
    return runCatching {
        val root = JSONObject(raw)
        UserRole.entries.associateWith { role ->
          val def = DefaultPermissions.forRole(role)
          val obj = root.optJSONObject(role.name) ?: return@associateWith def
          if (role == UserRole.ADMIN) {
            def
          } else {
            RolePermission(
              role = role,
              canViewFloor = obj.optBoolean("canViewFloor", def.canViewFloor),
              canViewMachines = obj.optBoolean("canViewMachines", def.canViewMachines),
              canControlMachines = obj.optBoolean("canControlMachines", def.canControlMachines),
              canControlAllMachines =
                obj.optBoolean("canControlAllMachines", def.canControlAllMachines),
              canViewInventory = obj.optBoolean("canViewInventory", def.canViewInventory),
              canManageInventory = obj.optBoolean("canManageInventory", def.canManageInventory),
              canViewQuality = obj.optBoolean("canViewQuality", def.canViewQuality),
              canInspectQuality = obj.optBoolean("canInspectQuality", def.canInspectQuality),
              canReportScrap = obj.optBoolean("canReportScrap", def.canReportScrap),
              canUseSos = obj.optBoolean("canUseSos", def.canUseSos),
              canAcceptSos = obj.optBoolean("canAcceptSos", def.canAcceptSos),
              canViewTimesheet = obj.optBoolean("canViewTimesheet", def.canViewTimesheet),
              canViewAllTimesheets = obj.optBoolean("canViewAllTimesheets", def.canViewAllTimesheets),
              canEditTimesheet = obj.optBoolean("canEditTimesheet", def.canEditTimesheet),
              canViewAnalytics = obj.optBoolean("canViewAnalytics", def.canViewAnalytics),
              canExportReports = obj.optBoolean("canExportReports", def.canExportReports),
              canManageSettings = obj.optBoolean("canManageSettings", def.canManageSettings),
            )
          }
        }
      }
      .getOrDefault(DefaultPermissions.defaultMap())
  }

  fun savePermissions(map: Map<UserRole, RolePermission>) {
    val root = JSONObject()
    map.forEach { (role, p) ->
      root.put(
        role.name,
        JSONObject()
          .put("canViewFloor", p.canViewFloor)
          .put("canViewMachines", p.canViewMachines)
          .put("canControlMachines", p.canControlMachines)
          .put("canControlAllMachines", p.canControlAllMachines)
          .put("canViewInventory", p.canViewInventory)
          .put("canManageInventory", p.canManageInventory)
          .put("canViewQuality", p.canViewQuality)
          .put("canInspectQuality", p.canInspectQuality)
          .put("canReportScrap", p.canReportScrap)
          .put("canUseSos", p.canUseSos)
          .put("canAcceptSos", p.canAcceptSos)
          .put("canViewTimesheet", p.canViewTimesheet)
          .put("canViewAllTimesheets", p.canViewAllTimesheets)
          .put("canEditTimesheet", p.canEditTimesheet)
          .put("canViewAnalytics", p.canViewAnalytics)
          .put("canExportReports", p.canExportReports)
          .put("canManageSettings", p.canManageSettings),
      )
    }
    prefs.edit().putString(KEY_PERMISSIONS_JSON, root.toString()).apply()
  }

  @Synchronized
  fun loadAlertCooldowns(): Map<String, Long> {
    val raw = prefs.getString(KEY_ALERT_COOLDOWNS_JSON, null) ?: return emptyMap()
    return runCatching {
        val obj = JSONObject(raw)
        val result = mutableMapOf<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val ts = obj.optLong(k, 0L)
          if (ts > 0L) result[k] = ts
        }
        result
      }
      .getOrDefault(emptyMap())
  }

  @Synchronized
  fun saveAlertCooldowns(map: Map<String, Long>) {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k, v) }
    prefs.edit().putString(KEY_ALERT_COOLDOWNS_JSON, obj.toString()).apply()
  }

  fun isBrigadeRosterV2Seeded(): Boolean = prefs.getBoolean(KEY_BRIGADE_ROSTER_V2_SEEDED, false)

  fun markBrigadeRosterV2Seeded() {
    prefs.edit().putBoolean(KEY_BRIGADE_ROSTER_V2_SEEDED, true).apply()
  }

  fun isMillingBarV3Seeded(): Boolean = prefs.getBoolean(KEY_MILLING_BAR_V3_SEEDED, false)

  fun markMillingBarV3Seeded() {
    prefs.edit().putBoolean(KEY_MILLING_BAR_V3_SEEDED, true).apply()
  }

  fun isBrigadeTimesheetsV4Seeded(): Boolean = prefs.getBoolean(KEY_BRIGADE_TIMESHEETS_V4_SEEDED, false)

  fun markBrigadeTimesheetsV4Seeded() {
    prefs.edit().putBoolean(KEY_BRIGADE_TIMESHEETS_V4_SEEDED, true).apply()
  }

  companion object {
    private const val PREFS_NAME = "cnc_plus_wpa_prefs"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_WORKSHOP_NAME = "workshop_name"
    private const val KEY_LANGUAGE = "language_code"
    private const val KEY_SERVER_URL = "server_url"
    private const val KEY_SERVER_KEY = "server_key"
    private const val KEY_AUTO_SYNC_SEC = "auto_sync_sec"
    private const val KEY_BG_MONITOR = "bg_monitor_enabled"
    private const val KEY_TG_TOKEN = "tg_token"
    private const val KEY_TG_CHAT_ID = "tg_chat_id"
    private const val KEY_TG_ADMIN_ID = "tg_admin_id"
    private const val KEY_TG_SOS = "tg_sos"
    private const val KEY_TG_PAUSE = "tg_pause"
    private const val KEY_TG_LOW_BAR = "tg_low_bar"
    private const val KEY_TG_SHIFT = "tg_shift"
    private const val KEY_TG_TOOL_MAINT = "tg_tool_maint"
    private const val KEY_PUSH_TOOL_MAINT = "push_tool_maint"
    private const val KEY_GS_URL = "gs_url"
    private const val KEY_DARK_THEME = "dark_theme"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val KEY_NIGHT_BONUS = "night_bonus"
    private const val KEY_OT_MULT = "ot_mult"
    private const val KEY_LAST_EMPLOYEE = "last_employee"
    private const val KEY_PERMISSIONS_JSON = "permissions_json"
    private const val KEY_LOCAL_SERVER_ENABLED = "local_server_enabled"
    private const val KEY_LOCAL_SERVER_PORT = "local_server_port"
    private const val KEY_LOCAL_SERVER_KEY = "local_server_key"
    private const val KEY_TG_BOT_POLLING = "tg_bot_polling"
    private const val KEY_TG_DAILY_DIGEST = "tg_daily_digest_enabled"
    private const val KEY_TG_DAILY_DIGEST_HOUR = "tg_daily_digest_hour"
    private const val KEY_LAST_DAILY_DIGEST_DATE = "last_daily_digest_date_iso"
    private const val KEY_ALERT_COOLDOWNS_JSON = "alert_cooldowns_json"
    private const val KEY_BRIGADE_ROSTER_V2_SEEDED = "brigade_roster_v2_seeded"
    private const val KEY_MILLING_BAR_V3_SEEDED = "milling_bar_v3_seeded"
    private const val KEY_BRIGADE_TIMESHEETS_V4_SEEDED = "brigade_timesheets_v4_seeded"
  }
}
