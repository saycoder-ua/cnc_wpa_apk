package com.example.service

import android.content.Context
import com.example.data.AppLanguage
import com.example.data.AuditLogEntity
import com.example.data.CncDatabase
import com.example.data.WorkshopPreferences
import com.example.domain.MaintenanceStatus
import com.example.domain.TelegramBotFormatter
import com.example.domain.ToolAndMaintenanceAlertEngine
import com.example.sync.NetworkResult
import com.example.sync.TelegramBotClient
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AlertDispatchResult(
  val pushToolSent: Int = 0,
  val pushMaintSent: Int = 0,
  val tgToolSent: Int = 0,
  val tgMaintSent: Int = 0,
) {
  val totalPushSent: Int
    get() = pushToolSent + pushMaintSent

  val totalTelegramSent: Int
    get() = tgToolSent + tgMaintSent
}

/**
 * Thread-safe singleton coordinator shared by WorkshopViewModel and MonitoringForegroundService.
 * Guarantees at-most-once delivery per cooldown window across foreground & background monitors
 * for cutting tool life (< 10%) and scheduled/overdue equipment maintenance.
 */
object ToolAndMaintenanceAlertCoordinator {
  private val dispatchMutex = Mutex()

  suspend fun checkAndDispatch(
    context: Context,
    db: CncDatabase,
    prefs: WorkshopPreferences,
    nowMillis: Long = System.currentTimeMillis(),
  ): AlertDispatchResult =
    dispatchMutex.withLock {
      val cfg = prefs.loadConfig()
      val machines = db.machineDao().getAll()
      val inventoryItems = db.inventoryDao().getAllItems()
      val movements = db.inventoryDao().getAllMovements()
      val maintenanceTasks = db.maintenanceDao().getAll()

      val evaluation =
        ToolAndMaintenanceAlertEngine.evaluateAll(
          machines = machines,
          inventoryItems = inventoryItems,
          movements = movements,
          maintenanceTasks = maintenanceTasks,
          nowMillis = nowMillis,
        )

      val existingCooldowns = prefs.loadAlertCooldowns()
      val workingCooldowns =
        ToolAndMaintenanceAlertEngine.pruneCooldowns(
          existing = existingCooldowns,
          activeKeys = evaluation.activeKeys,
          nowMillis = nowMillis,
        ).toMutableMap()

      var pushToolSent = 0
      var pushMaintSent = 0
      var tgToolSent = 0
      var tgMaintSent = 0
      val uk = cfg.language == AppLanguage.UK
      val auditEntries = mutableListOf<AuditLogEntity>()

      // 1. Local Android Push Notifications
      if (cfg.pushNotifyToolMaint && CncNotificationHelper.hasNotificationPermission(context)) {
        val pushPending =
          ToolAndMaintenanceAlertEngine.filterPendingForChannel(
            channelPrefix = ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
            evaluation = evaluation,
            lastSentAtMap = workingCooldowns,
            nowMillis = nowMillis,
          )
        for (alert in pushPending.toolAlerts) {
          val f = alert.forecast
          val remStr = "%.1f%%".format(alert.remainingLifePct)
          val title =
            if (uk) "🛠 ${f.machineCode}: ресурс ${f.itemName} < 10%"
            else "🛠 ${f.machineCode}: ресурс ${f.itemName} < 10%"
          val body =
            if (uk) {
              "Залишок ресурсу: $remStr (${f.partsUsed}/${f.partsLimit} дет., залиш. ${f.remainingParts} дет.)"
            } else {
              "Остаток ресурса: $remStr (${f.partsUsed}/${f.partsLimit} дет., ост. ${f.remainingParts} дет.)"
            }
          CncNotificationHelper.showToolLifeAlert(
            context = context,
            notificationId = "tool_alert_${f.machineId}_${f.itemId}".hashCode(),
            title = title,
            body = body,
          )
          workingCooldowns[
            ToolAndMaintenanceAlertEngine.scopedKey(
              ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
              alert.key,
            )
          ] = nowMillis
          pushToolSent++
          auditEntries +=
            AuditLogEntity(
              id = UUID.randomUUID().toString(),
              timestamp = nowMillis,
              actorId = "system",
              actorName = "Мониторинг ТО",
              actorRole = "SYSTEM",
              action = "AUTO_ALERT_TOOL_PUSH",
              target = f.machineCode,
              details = "${f.itemName}: остаток ресурса $remStr",
            )
        }

        for (alert in pushPending.maintenanceAlerts) {
          val ev = alert.evaluated
          val isOverdue = ev.status == MaintenanceStatus.OVERDUE
          val title =
            when {
              isOverdue && uk -> "🔴 Прострочено ТО: ${ev.task.machineCode}"
              isOverdue -> "🔴 Просрочено ТО: ${ev.task.machineCode}"
              uk -> "🟡 Планове ТО: ${ev.task.machineCode}"
              else -> "🟡 Плановое ТО: ${ev.task.machineCode}"
            }
          val deltaText =
            if (isOverdue) {
              val over = "%.1f".format(-ev.remainingHours)
              if (uk) "прострочення +$over м/г" else "просрочка +$over м/ч"
            } else {
              val rem = "%.1f".format(ev.remainingHours.coerceAtLeast(0.0))
              if (uk) "залишилось $rem м/г" else "осталось $rem м/ч"
            }
          val body =
            "${ev.task.title} (${ev.task.category}) · ${"%.1f".format(ev.currentMotoHours)} / ${"%.1f".format(ev.nextDueMotoHours)} · $deltaText"
          CncNotificationHelper.showMaintenanceAlert(
            context = context,
            notificationId = "maint_alert_${ev.task.id}".hashCode(),
            title = title,
            body = body,
          )
          workingCooldowns[
            ToolAndMaintenanceAlertEngine.scopedKey(
              ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
              alert.key,
            )
          ] = nowMillis
          pushMaintSent++
          auditEntries +=
            AuditLogEntity(
              id = UUID.randomUUID().toString(),
              timestamp = nowMillis,
              actorId = "system",
              actorName = "Мониторинг ТО",
              actorRole = "SYSTEM",
              action = "AUTO_ALERT_MAINT_PUSH",
              target = ev.task.machineCode,
              details = "${ev.task.title} ($deltaText)",
            )
        }
      }

      // 2. Automated Telegram Bot Notifications
      val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }.trim()
      val botToken = cfg.telegramBotToken.trim()
      if (cfg.tgNotifyToolMaint && botToken.isNotEmpty() && targetChat.isNotEmpty()) {
        val tgPending =
          ToolAndMaintenanceAlertEngine.filterPendingForChannel(
            channelPrefix = ToolAndMaintenanceAlertEngine.CHANNEL_TELEGRAM,
            evaluation = evaluation,
            lastSentAtMap = workingCooldowns,
            nowMillis = nowMillis,
          )
        for (alert in tgPending.toolAlerts) {
          val text =
            TelegramBotFormatter.formatToolLifeAlert(
              item = alert.forecast,
              remainingLifePct = alert.remainingLifePct,
              lang = cfg.language,
            )
          val res =
            TelegramBotClient.sendMessage(
              botToken = botToken,
              chatId = targetChat,
              text = text,
              htmlMode = true,
              replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
            )
          if (res is NetworkResult.Success) {
            workingCooldowns[
              ToolAndMaintenanceAlertEngine.scopedKey(
                ToolAndMaintenanceAlertEngine.CHANNEL_TELEGRAM,
                alert.key,
              )
            ] = nowMillis
            tgToolSent++
            auditEntries +=
              AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestamp = nowMillis,
                actorId = "system",
                actorName = "Telegram AutoAlert",
                actorRole = "SYSTEM",
                action = "AUTO_ALERT_TOOL_TG",
                target = alert.forecast.machineCode,
                details = "${alert.forecast.itemName}: остаток ${"%.1f".format(alert.remainingLifePct)}%",
              )
            delay(120L)
          }
        }

        for (alert in tgPending.maintenanceAlerts) {
          val ev = alert.evaluated
          val text = TelegramBotFormatter.formatMaintenanceAlert(ev, cfg.language)
          val res =
            TelegramBotClient.sendMessage(
              botToken = botToken,
              chatId = targetChat,
              text = text,
              htmlMode = true,
              replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
            )
          if (res is NetworkResult.Success) {
            workingCooldowns[
              ToolAndMaintenanceAlertEngine.scopedKey(
                ToolAndMaintenanceAlertEngine.CHANNEL_TELEGRAM,
                alert.key,
              )
            ] = nowMillis
            tgMaintSent++
            auditEntries +=
              AuditLogEntity(
                id = UUID.randomUUID().toString(),
                timestamp = nowMillis,
                actorId = "system",
                actorName = "Telegram AutoAlert",
                actorRole = "SYSTEM",
                action = "AUTO_ALERT_MAINT_TG",
                target = ev.task.machineCode,
                details = "${ev.task.title} (${ev.status.name})",
              )
            delay(120L)
          }
        }
      }

      if (workingCooldowns != existingCooldowns) {
        prefs.saveAlertCooldowns(workingCooldowns)
      }
      if (auditEntries.isNotEmpty()) {
        db.auditDao().insertAll(auditEntries)
      }

      AlertDispatchResult(
        pushToolSent = pushToolSent,
        pushMaintSent = pushMaintSent,
        tgToolSent = tgToolSent,
        tgMaintSent = tgMaintSent,
      )
    }
}
