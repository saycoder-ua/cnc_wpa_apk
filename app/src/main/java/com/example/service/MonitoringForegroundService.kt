package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.AppLanguage
import com.example.data.CncDatabase
import com.example.data.DowntimeCatalog
import com.example.data.MachineStatus
import com.example.data.SosStatus
import com.example.data.WorkshopPreferences
import com.example.data.labelFor
import com.example.data.localizedLabel
import com.example.sync.CncServerClient
import com.example.sync.NetworkResult
import com.example.sync.SyncMergeEngine
import com.example.sync.WorkshopSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service (dataSync) that keeps workshop monitoring active while the screen
 * is off, syncing with the configured Node.js server and firing high-priority local
 * sound/vibration notifications for new SOS alerts, alarms, and downtimes.
 */
class MonitoringForegroundService : Service() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var pollingJob: Job? = null
  private val notifiedSosIds = mutableSetOf<String>()
  private val lastSosRemindAt = mutableMapOf<String, Long>()
  private val lastMachineStatusMap = mutableMapOf<String, String>()

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      pollingJob?.cancel()
      ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val prefs = WorkshopPreferences(this)
    val cfg = prefs.loadConfig()
    val statusText =
      if (cfg.serverUrl.isBlank()) {
        if (cfg.language == AppLanguage.UK) "Локальний моніторинг SOS і простоїв активний"
        else "Локальный мониторинг SOS и простоев активен"
      } else {
        if (cfg.language == AppLanguage.UK) "Підключено до сервера · моніторинг активний"
        else "Подключено к серверу · мониторинг активен"
      }
    val stopLabel = if (cfg.language == AppLanguage.UK) "Зупинити" else "Остановить"

    val notification = CncNotificationHelper.buildServiceNotification(this, statusText, stopLabel)
    val fgsType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
      } else {
        0
      }
    ServiceCompat.startForeground(this, CncNotificationHelper.SERVICE_NOTIFICATION_ID, notification, fgsType)

    if (pollingJob?.isActive != true) {
      pollingJob = serviceScope.launch { runMonitorLoop() }
    }
    return START_STICKY
  }

  private suspend fun runMonitorLoop() {
    val db = CncDatabase.getInstance(applicationContext)
    val prefs = WorkshopPreferences(applicationContext)

    // Seed baseline so we only alert immediately on NEW events; still-open SOS will remind periodically
    val initialNow = System.currentTimeMillis()
    db.sosDao().getAll().filter { it.statusEnum == SosStatus.OPEN }.forEach {
      notifiedSosIds += it.id
      lastSosRemindAt[it.id] = initialNow
    }
    db.machineDao().getAll().forEach { lastMachineStatusMap[it.id] = it.status }

    while (serviceScope.isActive) {
      val cfg = prefs.loadConfig()
      val intervalSec = if (cfg.autoSyncIntervalSec >= 15) cfg.autoSyncIntervalSec else 30

      if (cfg.serverUrl.isNotBlank() && cfg.serverKey.isNotBlank()) {
        val local =
          WorkshopSnapshot(
            machines = db.machineDao().getAll(),
            downtimes = db.downtimeDao().getAll(),
            defects = db.defectDao().getAll(),
            sosAlerts = db.sosDao().getAll(),
            employees = db.employeeDao().getAll(),
            shiftTemplates = db.shiftTemplateDao().getAll(),
            timesheets = db.timesheetDao().getAll(),
            registrations = db.registrationDao().getAll(),
            auditLogs = db.auditDao().getRecent(200),
            productionOrders = db.productionOrderDao().getAll(),
            inventoryItems = db.inventoryDao().getAllItems(),
            inventoryMovements = db.inventoryDao().getAllMovements(),
            qualityInspections = db.qualityInspectionDao().getAll(),
            maintenanceTasks = db.maintenanceDao().getAll(),
            techCards = db.techCardDao().getAll(),
          )
        when (val res = CncServerClient.sync(cfg.serverUrl, cfg.serverKey, local, cfg.deviceId)) {
          is NetworkResult.Success -> {
            val merged = SyncMergeEngine.merge(local, res.data).snapshot
            if (merged.machines.isNotEmpty()) db.machineDao().upsertAll(merged.machines)
            if (merged.downtimes.isNotEmpty()) db.downtimeDao().upsertAll(merged.downtimes)
            if (merged.defects.isNotEmpty()) db.defectDao().upsertAll(merged.defects)
            if (merged.sosAlerts.isNotEmpty()) db.sosDao().upsertAll(merged.sosAlerts)
            if (merged.timesheets.isNotEmpty()) db.timesheetDao().upsertAll(merged.timesheets)
            if (merged.productionOrders.isNotEmpty()) db.productionOrderDao().upsertAll(merged.productionOrders)
            if (merged.inventoryItems.isNotEmpty()) db.inventoryDao().upsertAllItems(merged.inventoryItems)
            if (merged.inventoryMovements.isNotEmpty()) db.inventoryDao().insertAllMovements(merged.inventoryMovements)
            if (merged.qualityInspections.isNotEmpty()) db.qualityInspectionDao().upsertAll(merged.qualityInspections)
            if (merged.maintenanceTasks.isNotEmpty()) db.maintenanceDao().upsertAll(merged.maintenanceTasks)
            if (merged.techCards.isNotEmpty()) db.techCardDao().upsertAll(merged.techCards)
            prefs.saveConfig(cfg.copy(lastSyncAt = System.currentTimeMillis()))
          }
          is NetworkResult.Error -> {
            // Stay resilient offline and retry next tick
          }
        }
      }

      // Inspect Room state for new or still-active SOS and new machine ALARM/PAUSED transitions
      val now = System.currentTimeMillis()
      val sosOpen = db.sosDao().getAll().filter { it.statusEnum == SosStatus.OPEN }
      val openIds = sosOpen.map { it.id }.toSet()
      notifiedSosIds.retainAll(openIds)
      lastSosRemindAt.keys.retainAll(openIds)

      for (alert in sosOpen) {
        val isNew = notifiedSosIds.add(alert.id)
        val lastReminded = lastSosRemindAt[alert.id] ?: 0L
        val shouldRemind = !isNew && (now - lastReminded >= SOS_REMINDER_INTERVAL_MS)
        if (isNew || shouldRemind) {
          lastSosRemindAt[alert.id] = now
          val prefix =
            if (isNew) "🚨 SOS"
            else if (cfg.language == AppLanguage.UK) "🔔 Повтор SOS" else "🔔 Повтор SOS"
          val title = "$prefix: ${alert.categoryEnum.localizedLabel(cfg.language)}"
          val body = "${alert.machineName} — ${alert.message.ifBlank { alert.requestedByName }}"
          CncNotificationHelper.showSosAlert(applicationContext, alert.id.hashCode(), title, body)
        }
      }

      val machines = db.machineDao().getAll()
      for (m in machines) {
        val prev = lastMachineStatusMap[m.id]
        if (prev != null && prev != m.status && (m.statusEnum == MachineStatus.ALARM || m.statusEnum == MachineStatus.PAUSED)) {
          val reason = DowntimeCatalog.labelFor(m.currentDowntimeReasonCode, cfg.language)
          val title =
            if (m.statusEnum == MachineStatus.ALARM) "⚠️ ${m.code}: ${m.statusEnum.localizedLabel(cfg.language)}"
            else "⏸ ${m.code}: ${m.statusEnum.localizedLabel(cfg.language)}"
          CncNotificationHelper.showDowntimeAlert(applicationContext, m.id.hashCode(), title, "${m.name} · $reason")
        }
        lastMachineStatusMap[m.id] = m.status
      }

      // Check cutting tool remaining life (<10%) and moto-hour maintenance alerts
      runCatching {
        ToolAndMaintenanceAlertCoordinator.checkAndDispatch(applicationContext, db, prefs, now)
      }

      val stoppedCount = machines.count { it.statusEnum == MachineStatus.ALARM || it.statusEnum == MachineStatus.PAUSED }
      val liveText =
        if (cfg.language == AppLanguage.UK) {
          "Активних SOS: ${sosOpen.size} · Зупинено: $stoppedCount"
        } else {
          "Активных SOS: ${sosOpen.size} · Остановлено: $stoppedCount"
        }
      val stopLabel = if (cfg.language == AppLanguage.UK) "Зупинити" else "Остановить"
      CncNotificationHelper.updateServiceNotification(applicationContext, liveText, stopLabel)

      delay(intervalSec * 1000L)
    }
  }

  override fun onDestroy() {
    pollingJob?.cancel()
    serviceScope.cancel()
    super.onDestroy()
  }

  companion object {
    const val ACTION_START = "com.example.action.START_MONITOR"
    const val ACTION_STOP = "com.example.action.STOP_MONITOR"
    private const val SOS_REMINDER_INTERVAL_MS = 120_000L

    fun start(context: Context) {
      val intent = Intent(context, MonitoringForegroundService::class.java).setAction(ACTION_START)
      ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
      val intent = Intent(context, MonitoringForegroundService::class.java).setAction(ACTION_STOP)
      context.startService(intent)
    }
  }
}
