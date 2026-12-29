package com.example.domain

import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.MachineEntity
import com.example.data.MaintenanceTaskEntity

data class ToolLifeAlert(
  val key: String,
  val forecast: ToolWearForecastItem,
  val remainingLifePct: Double,
)

data class MaintenanceAlert(
  val key: String,
  val evaluated: EvaluatedMaintenanceTask,
)

data class AlertEvaluationResult(
  val toolAlerts: List<ToolLifeAlert>,
  val maintenanceAlerts: List<MaintenanceAlert>,
  val activeKeys: Set<String>,
)

data class ChannelPendingAlerts(
  val toolAlerts: List<ToolLifeAlert>,
  val maintenanceAlerts: List<MaintenanceAlert>,
) {
  val isEmpty: Boolean
    get() = toolAlerts.isEmpty() && maintenanceAlerts.isEmpty()
}

/**
 * Pure-Kotlin alert evaluator with per-channel cooldown deduplication.
 * Triggers when:
 * - Cutting tool remaining life drops strictly below 10% (wearPct > 90%).
 * - Equipment preventive maintenance reaches DUE_SOON or OVERDUE.
 */
object ToolAndMaintenanceAlertEngine {
  const val CRITICAL_REMAINING_LIFE_THRESHOLD_PCT = 10.0
  const val TOOL_ALERT_COOLDOWN_MS = 6L * 3_600_000L
  const val MAINT_OVERDUE_COOLDOWN_MS = 6L * 3_600_000L
  const val MAINT_DUE_SOON_COOLDOWN_MS = 12L * 3_600_000L
  const val CHANNEL_PUSH = "push"
  const val CHANNEL_TELEGRAM = "tg"
  private const val MAX_ENTRY_AGE_MS = 7L * 24L * 3_600_000L

  fun remainingLifePct(wearPct: Double): Double = (100.0 - wearPct).coerceIn(0.0, 100.0)

  fun evaluateAll(
    machines: List<MachineEntity>,
    inventoryItems: List<InventoryItemEntity>,
    movements: List<InventoryMovementEntity>,
    maintenanceTasks: List<MaintenanceTaskEntity>,
    nowMillis: Long,
  ): AlertEvaluationResult {
    val toolForecasts = ToolWearEngine.computeForecast(machines, inventoryItems, movements, nowMillis)
    val toolAlerts =
      toolForecasts.mapNotNull { forecast ->
        val remPct = remainingLifePct(forecast.wearPct)
        if (remPct < CRITICAL_REMAINING_LIFE_THRESHOLD_PCT) {
          ToolLifeAlert(
            key = toolAlertKey(forecast),
            forecast = forecast,
            remainingLifePct = remPct,
          )
        } else {
          null
        }
      }

    val evaluatedMaint =
      PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
        tasks = maintenanceTasks,
        machines = machines,
        nowMillis = nowMillis,
      )
    val maintAlerts =
      evaluatedMaint
        .filter { it.status == MaintenanceStatus.OVERDUE || it.status == MaintenanceStatus.DUE_SOON }
        .map { ev ->
          MaintenanceAlert(
            key = maintenanceAlertKey(ev),
            evaluated = ev,
          )
        }

    val activeKeys = buildSet {
      toolAlerts.forEach { add(it.key) }
      maintAlerts.forEach { add(it.key) }
    }
    return AlertEvaluationResult(
      toolAlerts = toolAlerts,
      maintenanceAlerts = maintAlerts,
      activeKeys = activeKeys,
    )
  }

  fun filterPendingForChannel(
    channelPrefix: String,
    evaluation: AlertEvaluationResult,
    lastSentAtMap: Map<String, Long>,
    nowMillis: Long,
  ): ChannelPendingAlerts {
    val pendingTools =
      evaluation.toolAlerts.filter { alert ->
        val scopedKey = scopedKey(channelPrefix, alert.key)
        val lastSent = lastSentAtMap[scopedKey]
        lastSent == null || (nowMillis - lastSent) >= TOOL_ALERT_COOLDOWN_MS
      }
    val pendingMaint =
      evaluation.maintenanceAlerts.filter { alert ->
        val scopedKey = scopedKey(channelPrefix, alert.key)
        val lastSent = lastSentAtMap[scopedKey]
        val cooldownMs =
          if (alert.evaluated.status == MaintenanceStatus.OVERDUE) MAINT_OVERDUE_COOLDOWN_MS
          else MAINT_DUE_SOON_COOLDOWN_MS
        lastSent == null || (nowMillis - lastSent) >= cooldownMs
      }
    return ChannelPendingAlerts(
      toolAlerts = pendingTools,
      maintenanceAlerts = pendingMaint,
    )
  }

  fun pruneCooldowns(
    existing: Map<String, Long>,
    activeKeys: Set<String>,
    nowMillis: Long,
  ): Map<String, Long> =
    existing.filter { (scoped, ts) ->
      val bareKey = scoped.substringAfter('|', missingDelimiterValue = scoped)
      bareKey in activeKeys && (nowMillis - ts) in 0L..MAX_ENTRY_AGE_MS
    }

  fun scopedKey(channelPrefix: String, alertKey: String): String = "$channelPrefix|$alertKey"

  fun toolAlertKey(forecast: ToolWearForecastItem): String =
    "tool:${forecast.machineId}:${forecast.itemId}:${forecast.lastIssuedAt ?: 0L}"

  fun maintenanceAlertKey(ev: EvaluatedMaintenanceTask): String =
    "maint:${ev.task.id}:${ev.task.lastDoneAt}:${ev.status.name}"
}
