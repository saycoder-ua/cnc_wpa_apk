package com.example.domain

import com.example.data.AppLanguage
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.MaintenanceTaskEntity
import com.example.data.ProductionOrderEntity
import kotlin.math.roundToLong

enum class SmedLevel {
  NORMAL,
  WARNING,
  EXCEEDED;

  fun label(lang: AppLanguage): String =
    when (this) {
      NORMAL -> if (lang == AppLanguage.UK) "В нормі SMED" else "В норме SMED"
      WARNING -> if (lang == AppLanguage.UK) "Близько ліміту" else "Близко к лимиту"
      EXCEEDED -> if (lang == AppLanguage.UK) "Перевищення SMED" else "Превышение SMED"
    }
}

data class SmedEvaluation(
  val machineId: String,
  val machineCode: String,
  val setupMillis: Long,
  val targetMin: Int,
  val fraction: Float,
  val overrunMin: Long,
  val level: SmedLevel,
  val isInSetup: Boolean,
)

data class WorkshopSmedSummary(
  val activeSetupMachines: List<SmedEvaluation>,
  val exceededCount: Int,
  val trackedCount: Int,
  val avgSetupMin: Double,
)

enum class MaintenanceStatus {
  OK,
  DUE_SOON,
  OVERDUE;

  fun label(lang: AppLanguage): String =
    when (this) {
      OK -> "OK"
      DUE_SOON -> if (lang == AppLanguage.UK) "СКОРО ТО" else "СКОРО ТО"
      OVERDUE -> if (lang == AppLanguage.UK) "ПРОСТРОЧЕНО" else "ПРОСРОЧЕНО"
    }
}

data class EvaluatedMaintenanceTask(
  val task: MaintenanceTaskEntity,
  val currentMotoHours: Double,
  val elapsedSinceDoneHours: Double,
  val nextDueMotoHours: Double,
  val remainingHours: Double,
  val progressFraction: Float,
  val status: MaintenanceStatus,
)

data class WorkshopMaintenanceSummary(
  val overdueCount: Int,
  val dueSoonCount: Int,
  val okCount: Int,
  val urgentTasks: List<EvaluatedMaintenanceTask>,
)

data class OrderEtaSummary(
  val machineId: String,
  val machineCode: String,
  val partCode: String,
  val remainingParts: Int,
  val activeRemainingSec: Long,
  val activeEtaMillis: Long?,
  val queuedCount: Int,
  val queuedParts: Int,
  val queuedTotalSec: Long,
  val totalQueueEtaMillis: Long?,
  val isBlocked: Boolean,
)

enum class NextStopReason {
  BAR_EMPTY,
  SERIES_END,
  NONE;

  fun label(lang: AppLanguage): String =
    when (this) {
      BAR_EMPTY -> if (lang == AppLanguage.UK) "До кінця прутка" else "До конца прутка"
      SERIES_END -> if (lang == AppLanguage.UK) "До кінця серії" else "До конца серии"
      NONE -> if (lang == AppLanguage.UK) "Без ліміту" else "Без лимита"
    }

  fun shortLabel(lang: AppLanguage): String =
    when (this) {
      BAR_EMPTY -> if (lang == AppLanguage.UK) "Пруток" else "Пруток"
      SERIES_END -> if (lang == AppLanguage.UK) "Серія" else "Серия"
      NONE -> "—"
    }
}

data class NextStopInfo(
  val reason: NextStopReason,
  val remainingParts: Int,
  val remainingSec: Long,
  val progressFraction: Float,
  val barPartsLeft: Int?,
  val seriesPartsLeft: Int?,
  val isUrgent: Boolean,
  val isCritical: Boolean,
)

/**
 * Pure domain calculations for:
 * - Production order completion time & ETA forecasting
 * - SMED setup duration evaluation
 * - Moto-hour preventive maintenance schedule checks
 */
object PlanningAndMaintenanceEngine {

  fun computeOrderEta(
    machine: MachineEntity,
    ordersForMachine: List<ProductionOrderEntity>,
    nowMillis: Long,
  ): OrderEtaSummary {
    val activeRemainingParts =
      if (machine.currentOrder.isBlank() && machine.targetQty <= 0) 0
      else (machine.targetQty - machine.completedQty).coerceAtLeast(0)
    val activeRemainingSec =
      activeRemainingParts.toLong() * machine.cycleTimeSec.coerceAtLeast(1).toLong()

    val setupOffsetSec =
      if (machine.statusEnum == MachineStatus.SETUP) {
        val elapsedSetupSec = machine.currentSetupMillis(nowMillis) / 1000L
        val targetSetupSec = machine.setupTargetMin.coerceAtLeast(1) * 60L
        (targetSetupSec - elapsedSetupSec).coerceAtLeast(0L)
      } else {
        0L
      }

    val queued = ordersForMachine.filter { it.status == "QUEUED" }.sortedBy { it.priority }
    val queuedParts = queued.sumOf { (it.targetQty - it.completedQty).coerceAtLeast(0) }
    val queuedTotalSec =
      queued.sumOf { order ->
        val rem = (order.targetQty - order.completedQty).coerceAtLeast(0).toLong()
        val cyc = order.cycleTimeSec.coerceAtLeast(1).toLong()
        rem * cyc
      }

    val isBlocked =
      machine.statusEnum == MachineStatus.ALARM ||
        machine.statusEnum == MachineStatus.PAUSED ||
        machine.statusEnum == MachineStatus.IDLE

    val activeEtaMillis =
      if (machine.currentOrder.isNotBlank() && activeRemainingParts > 0) {
        nowMillis + (activeRemainingSec + setupOffsetSec) * 1000L
      } else if (machine.currentOrder.isNotBlank() && machine.targetQty > 0) {
        nowMillis
      } else {
        null
      }

    val totalQueueEtaMillis =
      if (queued.isNotEmpty() || activeEtaMillis != null) {
        val baseSec = activeRemainingSec + setupOffsetSec + queuedTotalSec
        nowMillis + baseSec * 1000L
      } else {
        null
      }

    return OrderEtaSummary(
      machineId = machine.id,
      machineCode = machine.code,
      partCode = machine.currentOrder,
      remainingParts = activeRemainingParts,
      activeRemainingSec = activeRemainingSec,
      activeEtaMillis = activeEtaMillis,
      queuedCount = queued.size,
      queuedParts = queuedParts,
      queuedTotalSec = queuedTotalSec,
      totalQueueEtaMillis = totalQueueEtaMillis,
      isBlocked = isBlocked,
    )
  }

  /**
   * Computes the countdown to the nearest expected stop for a CNC machine:
   * either end of bar stock or end of the current production series.
   */
  fun computeNextStop(machine: MachineEntity, nowMillis: Long? = null): NextStopInfo {
    val cycleSec = machine.cycleTimeSec.coerceAtLeast(1).toLong()
    val seriesPartsLeft: Int? =
      if (machine.currentOrder.isBlank() && machine.targetQty <= 0) null
      else (machine.targetQty - machine.completedQty).coerceAtLeast(0)
    val barPartsLeft: Int? =
      if (machine.barStockEnabled && machine.barLengthMm > 0.0) {
        if (nowMillis != null) machine.liveBarPartsRemaining(nowMillis) else machine.barPartsRemaining.coerceAtLeast(0)
      } else {
        null
      }

    val reason: NextStopReason
    val remainingParts: Int
    val baseProgress: Float
    when {
      barPartsLeft != null && seriesPartsLeft != null -> {
        if (barPartsLeft < seriesPartsLeft) {
          reason = NextStopReason.BAR_EMPTY
          remainingParts = barPartsLeft
          baseProgress =
            (1f - (if (nowMillis != null) machine.liveBarFillFraction(nowMillis) else machine.barFillFraction)).coerceIn(0f, 1f)
        } else {
          reason = NextStopReason.SERIES_END
          remainingParts = seriesPartsLeft
          baseProgress = machine.orderProgressFraction
        }
      }
      barPartsLeft != null -> {
        reason = NextStopReason.BAR_EMPTY
        remainingParts = barPartsLeft
        baseProgress =
          (1f - (if (nowMillis != null) machine.liveBarFillFraction(nowMillis) else machine.barFillFraction)).coerceIn(0f, 1f)
      }
      seriesPartsLeft != null -> {
        reason = NextStopReason.SERIES_END
        remainingParts = seriesPartsLeft
        baseProgress = machine.orderProgressFraction
      }
      else -> {
        reason = NextStopReason.NONE
        remainingParts = 0
        baseProgress = 0f
      }
    }

    val baseRemainingSec = remainingParts.toLong() * cycleSec
    val liveElapsedSec =
      if (
        nowMillis != null &&
          reason != NextStopReason.NONE &&
          machine.statusEnum == MachineStatus.RUNNING &&
          machine.lastTickMillis > 0L &&
          nowMillis > machine.lastTickMillis
      ) {
        ((nowMillis - machine.lastTickMillis) / 1000L).coerceAtLeast(0L)
      } else {
        0L
      }
    val remainingSec =
      if (nowMillis != null && reason == NextStopReason.BAR_EMPTY) {
        machine.liveBarRemainingSec(nowMillis)
      } else {
        (baseRemainingSec - liveElapsedSec).coerceAtLeast(0L)
      }
    val progress =
      when {
        reason == NextStopReason.NONE -> baseProgress
        nowMillis != null && reason == NextStopReason.BAR_EMPTY -> baseProgress
        baseRemainingSec <= 0L -> baseProgress
        else -> {
          val elapsedFraction = (liveElapsedSec.toFloat() / baseRemainingSec.toFloat()).coerceIn(0f, 1f)
          (baseProgress + (1f - baseProgress) * elapsedFraction).coerceIn(0f, 1f)
        }
      }
    val isCritical =
      reason != NextStopReason.NONE && (remainingSec <= 3 * 60L || remainingParts <= 2)
    val isUrgent =
      reason != NextStopReason.NONE && (remainingSec <= 15 * 60L || remainingParts <= 8)

    return NextStopInfo(
      reason = reason,
      remainingParts = remainingParts,
      remainingSec = remainingSec,
      progressFraction = progress,
      barPartsLeft = barPartsLeft,
      seriesPartsLeft = seriesPartsLeft,
      isUrgent = isUrgent,
      isCritical = isCritical,
    )
  }

  fun formatDurationCompactSec(seconds: Long, lang: AppLanguage): String {
    val safe = seconds.coerceAtLeast(0L)
    val h = safe / 3600L
    val m = (safe % 3600L) / 60L
    val hUnit = if (lang == AppLanguage.UK) "год" else "ч"
    val mUnit = if (lang == AppLanguage.UK) "хв" else "мин"
    return when {
      h > 0L && m > 0L -> "$h$hUnit $m$mUnit"
      h > 0L -> "$h$hUnit"
      m > 0L -> "$m$mUnit"
      else -> "<1$mUnit"
    }
  }

  fun evaluateSmed(machine: MachineEntity, nowMillis: Long): SmedEvaluation {
    val setupMs = machine.currentSetupMillis(nowMillis).coerceAtLeast(0L)
    val targetMin = machine.setupTargetMin.coerceAtLeast(1)
    val targetMs = targetMin * 60_000L
    val fraction = (setupMs.toDouble() / targetMs.toDouble()).toFloat().coerceIn(0f, 1.5f)
    val level =
      when {
        setupMs > targetMs -> SmedLevel.EXCEEDED
        setupMs >= (targetMs * 0.8).roundToLong() -> SmedLevel.WARNING
        else -> SmedLevel.NORMAL
      }
    val overrunMin =
      if (setupMs > targetMs) ((setupMs - targetMs) / 60_000L).coerceAtLeast(1L) else 0L
    return SmedEvaluation(
      machineId = machine.id,
      machineCode = machine.code,
      setupMillis = setupMs,
      targetMin = targetMin,
      fraction = fraction,
      overrunMin = overrunMin,
      level = level,
      isInSetup = machine.statusEnum == MachineStatus.SETUP,
    )
  }

  fun evaluateWorkshopSmed(
    machines: List<MachineEntity>,
    nowMillis: Long,
  ): WorkshopSmedSummary {
    val evals = machines.map { evaluateSmed(it, nowMillis) }
    val active = evals.filter { it.isInSetup }
    val withHistory = evals.filter { it.setupMillis > 0L }
    val exceeded = active.count { it.level == SmedLevel.EXCEEDED }
    val avgMin =
      if (withHistory.isEmpty()) 0.0
      else withHistory.map { it.setupMillis / 60_000.0 }.average()
    return WorkshopSmedSummary(
      activeSetupMachines = active.sortedByDescending { it.fraction },
      exceededCount = exceeded,
      trackedCount = withHistory.size,
      avgSetupMin = avgMin,
    )
  }

  fun evaluateMaintenanceTask(
    task: MaintenanceTaskEntity,
    machine: MachineEntity?,
    nowMillis: Long,
  ): EvaluatedMaintenanceTask {
    val currentMoto = machine?.totalMotoHours(nowMillis) ?: task.lastDoneMotoHours
    val interval = task.intervalHours.coerceAtLeast(1.0)
    val warnBefore = task.warningBeforeHours.coerceIn(0.0, interval * 0.5)
    val nextDue = task.lastDoneMotoHours + interval
    val elapsedSinceDone = (currentMoto - task.lastDoneMotoHours).coerceAtLeast(0.0)
    val remaining = nextDue - currentMoto
    val progress = (elapsedSinceDone / interval).toFloat().coerceIn(0f, 1f)
    val status =
      when {
        remaining <= 0.0 -> MaintenanceStatus.OVERDUE
        remaining <= warnBefore -> MaintenanceStatus.DUE_SOON
        else -> MaintenanceStatus.OK
      }
    return EvaluatedMaintenanceTask(
      task = task,
      currentMotoHours = currentMoto,
      elapsedSinceDoneHours = elapsedSinceDone,
      nextDueMotoHours = nextDue,
      remainingHours = remaining,
      progressFraction = progress,
      status = status,
    )
  }

  fun evaluateAllMaintenanceTasks(
    tasks: List<MaintenanceTaskEntity>,
    machines: List<MachineEntity>,
    nowMillis: Long,
  ): List<EvaluatedMaintenanceTask> {
    val machineMap = machines.associateBy { it.id }
    return tasks
      .map { task -> evaluateMaintenanceTask(task, machineMap[task.machineId], nowMillis) }
      .sortedWith(
        compareBy<EvaluatedMaintenanceTask> {
          when (it.status) {
            MaintenanceStatus.OVERDUE -> 0
            MaintenanceStatus.DUE_SOON -> 1
            MaintenanceStatus.OK -> 2
          }
        }.thenBy { it.remainingHours }
      )
  }

  fun summarizeWorkshopMaintenance(
    evaluated: List<EvaluatedMaintenanceTask>,
  ): WorkshopMaintenanceSummary {
    val overdue = evaluated.count { it.status == MaintenanceStatus.OVERDUE }
    val soon = evaluated.count { it.status == MaintenanceStatus.DUE_SOON }
    val ok = evaluated.count { it.status == MaintenanceStatus.OK }
    val urgent = evaluated.filter { it.status != MaintenanceStatus.OK }
    return WorkshopMaintenanceSummary(
      overdueCount = overdue,
      dueSoonCount = soon,
      okCount = ok,
      urgentTasks = urgent,
    )
  }

  fun maintenanceCategories(lang: AppLanguage): List<String> =
    if (lang == AppLanguage.UK) {
      listOf("ЗОР / Фільтри", "Змащення / Напрямні", "Шпиндель / Охолодження", "Пневматика / Захист")
    } else {
      listOf("СОЖ / Фильтры", "Смазка / Направляющие", "Шпиндель / Охлаждение", "Пневматика / Защита")
    }
}
