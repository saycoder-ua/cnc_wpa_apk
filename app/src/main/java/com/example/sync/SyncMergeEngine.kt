package com.example.sync

import com.example.data.AuditLogEntity
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.MachineEntity
import com.example.data.MaintenanceTaskEntity
import com.example.data.ProductionOrderEntity
import com.example.data.QualityInspectionEntity
import com.example.data.RegistrationRequestEntity
import com.example.data.ShiftChecklistEntity
import com.example.data.ShiftHandoverEntity
import com.example.data.ShiftTemplateEntity
import com.example.data.SosAlertEntity
import com.example.data.SosStatus
import com.example.data.TechCardEntity
import com.example.data.TimesheetEntryEntity

/**
 * Snapshot transferred during server sync and full JSON backups.
 * Note: Employee PIN hashes are preserved for server sync only when Admin exports;
 * never expose raw PINs (none exist in this schema).
 */
data class WorkshopSnapshot(
  val machines: List<MachineEntity> = emptyList(),
  val downtimes: List<DowntimeEventEntity> = emptyList(),
  val defects: List<DefectRecordEntity> = emptyList(),
  val sosAlerts: List<SosAlertEntity> = emptyList(),
  val employees: List<EmployeeEntity> = emptyList(),
  val shiftTemplates: List<ShiftTemplateEntity> = emptyList(),
  val timesheets: List<TimesheetEntryEntity> = emptyList(),
  val registrations: List<RegistrationRequestEntity> = emptyList(),
  val auditLogs: List<AuditLogEntity> = emptyList(),
  val productionOrders: List<ProductionOrderEntity> = emptyList(),
  val shiftHandovers: List<ShiftHandoverEntity> = emptyList(),
  val inventoryItems: List<InventoryItemEntity> = emptyList(),
  val inventoryMovements: List<InventoryMovementEntity> = emptyList(),
  val shiftChecklists: List<ShiftChecklistEntity> = emptyList(),
  val qualityInspections: List<QualityInspectionEntity> = emptyList(),
  val maintenanceTasks: List<MaintenanceTaskEntity> = emptyList(),
  val techCards: List<TechCardEntity> = emptyList(),
)

data class MergeReport(
  val snapshot: WorkshopSnapshot,
  val machinesMerged: Int,
  val timesheetsMerged: Int,
  val eventsAdded: Int,
  val ordersMerged: Int = 0,
  val inventoryMerged: Int = 0,
  val techCardsMerged: Int = 0,
  val downtimesMerged: Int = 0,
  val defectsMerged: Int = 0,
  val conflictsResolved: Int = 0,
  val conflicts: List<SyncConflictRecord> = emptyList(),
)

data class PendingSyncSummary(
  val downtimes: Int = 0,
  val defects: Int = 0,
  val sosAlerts: Int = 0,
  val timesheets: Int = 0,
  val productionOrders: Int = 0,
  val shiftHandovers: Int = 0,
  val inventoryItems: Int = 0,
  val inventoryMovements: Int = 0,
  val shiftChecklists: Int = 0,
  val qualityInspections: Int = 0,
  val maintenanceTasks: Int = 0,
  val techCards: Int = 0,
  val auditLogs: Int = 0,
  val totalTracked: Int = 0,
) {
  val total: Int
    get() =
      downtimes +
        defects +
        sosAlerts +
        timesheets +
        productionOrders +
        shiftHandovers +
        inventoryItems +
        inventoryMovements +
        shiftChecklists +
        qualityInspections +
        maintenanceTasks +
        techCards +
        auditLogs

  fun syncedProgressFraction(extraPendingQueueCount: Int = 0): Float {
    val effectivePending = maxOf(total, extraPendingQueueCount)
    if (effectivePending <= 0) return 1f
    val denominator = maxOf(totalTracked, effectivePending)
    if (denominator <= 0) return 0f
    return ((denominator - effectivePending).toFloat() / denominator.toFloat()).coerceIn(0f, 1f)
  }

  companion object {
    fun fromData(
      downtimes: List<DowntimeEventEntity> = emptyList(),
      defects: List<DefectRecordEntity> = emptyList(),
      sosAlerts: List<SosAlertEntity> = emptyList(),
      timesheets: List<TimesheetEntryEntity> = emptyList(),
      productionOrders: List<ProductionOrderEntity> = emptyList(),
      shiftHandovers: List<ShiftHandoverEntity> = emptyList(),
      inventoryItems: List<InventoryItemEntity> = emptyList(),
      inventoryMovements: List<InventoryMovementEntity> = emptyList(),
      shiftChecklists: List<ShiftChecklistEntity> = emptyList(),
      qualityInspections: List<QualityInspectionEntity> = emptyList(),
      maintenanceTasks: List<MaintenanceTaskEntity> = emptyList(),
      techCards: List<TechCardEntity> = emptyList(),
      auditLogs: List<AuditLogEntity> = emptyList(),
    ): PendingSyncSummary =
      PendingSyncSummary(
        downtimes = downtimes.count { !it.synced },
        defects = defects.count { !it.synced },
        sosAlerts = sosAlerts.count { !it.synced },
        timesheets = timesheets.count { !it.synced },
        productionOrders = productionOrders.count { !it.synced },
        shiftHandovers = shiftHandovers.count { !it.synced },
        inventoryItems = inventoryItems.count { !it.synced },
        inventoryMovements = inventoryMovements.count { !it.synced },
        shiftChecklists = shiftChecklists.count { !it.synced },
        qualityInspections = qualityInspections.count { !it.synced },
        maintenanceTasks = maintenanceTasks.count { !it.synced },
        techCards = techCards.count { !it.synced },
        auditLogs = auditLogs.count { !it.synced },
        totalTracked =
          downtimes.size +
            defects.size +
            sosAlerts.size +
            timesheets.size +
            productionOrders.size +
            shiftHandovers.size +
            inventoryItems.size +
            inventoryMovements.size +
            shiftChecklists.size +
            qualityInspections.size +
            maintenanceTasks.size +
            techCards.size +
            auditLogs.size,
      )
  }
}

/**
 * Implements conflict-free, commutative merge semantics shared between the Android app
 * and the bundled PWA offline `localStorage` client (`assets/pwa/sync-store.js`):
 * - Machines, timesheets, orders, inventory items, maintenance, and tech cards merge per ID
 *   using LWW (updatedAt -> version -> deterministic lexical tie-breaker).
 * - Downtimes prefer closed over open; when both are closed, the latest `endedAt` / longest
 *   `durationSec` wins while preserving non-blank notes.
 * - Defects deduplicate by UUID and fill missing optional metadata (`note`, `operationName`,
 *   `toolRef`, `photoPath`) from whichever copy contains it.
 * - SOS alerts advance monotonically (OPEN -> ACCEPTED -> RESOLVED).
 */
object SyncMergeEngine {
  fun merge(local: WorkshopSnapshot, remote: WorkshopSnapshot): MergeReport {
    var conflictsResolved = 0
    val nowTs = System.currentTimeMillis()
    val conflictRecords = mutableListOf<SyncConflictRecord>()
    fun logConflict(type: String, id: String, summary: String, winnerDevice: String, rule: String) {
      conflictsResolved++
      conflictRecords +=
        SyncConflictRecord(
          id = "${type}:${id}:${rule}:${nowTs}_${conflictsResolved}",
          timestamp = nowTs,
          entityType = type,
          entityId = id,
          summary = summary,
          winnerDeviceId = winnerDevice,
          resolutionRule = rule,
        )
    }

    var machinesChanged = 0
    val machineMap = local.machines.associateBy { it.id }.toMutableMap()
    for (r in remote.machines) {
      val l = machineMap[r.id]
      if (l == null) {
        machineMap[r.id] = r
        machinesChanged++
      } else if (
        shouldAcceptRemote(
          l.version,
          l.updatedAt,
          r.version,
          r.updatedAt,
          "${l.updatedByDeviceId}|${l.status}|${l.completedQty}|${l.scrapQty}",
          "${r.updatedByDeviceId}|${r.status}|${r.completedQty}|${r.scrapQty}",
        )
      ) {
        if (l.version != r.version || l.updatedAt != r.updatedAt || l != r) {
          logConflict(
            type = "machine",
            id = r.code.ifBlank { r.id },
            summary = "${r.code}: ${l.status}→${r.status} · ${l.completedQty}→${r.completedQty} шт",
            winnerDevice = r.updatedByDeviceId,
            rule = if (r.updatedAt == l.updatedAt && r.version == l.version) "TIE_BREAK" else "LWW",
          )
        }
        machineMap[r.id] = r
        machinesChanged++
      }
    }

    var timesheetsChanged = 0
    val timesheetMap = local.timesheets.associateBy { it.id }.toMutableMap()
    for (r in remote.timesheets) {
      val l = timesheetMap[r.id]
      if (l == null) {
        timesheetMap[r.id] = r.copy(synced = true)
        timesheetsChanged++
      } else {
        val merged = mergeSingleTimesheet(l, r)
        if (merged != l.copy(synced = true)) {
          logConflict(
            type = "timesheet",
            id = r.id,
            summary = "${r.dateIso} (${r.shiftLabel}): ${l.actualHours}→${merged.actualHours} ч",
            winnerDevice = merged.updatedByDeviceId,
            rule = if (r.updatedAt == l.updatedAt && r.version == l.version) "TIE_BREAK" else "LWW",
          )
          timesheetMap[r.id] = merged
          timesheetsChanged++
        } else {
          timesheetMap[r.id] = merged
        }
      }
    }

    val downtimeMap = local.downtimes.associateBy { it.id }.toMutableMap()
    var eventsAdded = 0
    var downtimesMerged = 0
    for (r in remote.downtimes) {
      val l = downtimeMap[r.id]
      if (l == null) {
        downtimeMap[r.id] = r.copy(synced = true)
        eventsAdded++
        downtimesMerged++
      } else {
        val merged = mergeSingleDowntime(l, r)
        val normalizedLocal = l.copy(synced = true)
        if (merged != normalizedLocal) {
          val dtRule =
            if (l.endedAt == null && merged.endedAt != null) "CLOSED_WINS" else "LONGEST_CLOSED"
          logConflict(
            type = "downtime",
            id = r.machineCode.ifBlank { r.id },
            summary = "${r.machineCode} #${r.reasonCode}: ${merged.durationSec}с${if (merged.note.isNotBlank()) " (${merged.note.take(24)})" else ""}",
            winnerDevice = "",
            rule = dtRule,
          )
          downtimesMerged++
        }
        downtimeMap[r.id] = merged
      }
    }

    val defectMap = local.defects.associateBy { it.id }.toMutableMap()
    var defectsMerged = 0
    for (r in remote.defects) {
      val l = defectMap[r.id]
      if (l == null) {
        defectMap[r.id] = r.copy(synced = true)
        eventsAdded++
        defectsMerged++
      } else {
        val merged = mergeSingleDefect(l, r)
        val normalizedLocal = l.copy(synced = true)
        if (merged != normalizedLocal) {
          logConflict(
            type = "defect",
            id = r.machineCode.ifBlank { r.id },
            summary = "${r.machineCode}: ${merged.qty} шт · ${merged.reason.take(24)}",
            winnerDevice = "",
            rule = "UUID_MERGE",
          )
          defectsMerged++
        }
        defectMap[r.id] = merged
      }
    }

    val sosMap = local.sosAlerts.associateBy { it.id }.toMutableMap()
    for (r in remote.sosAlerts) {
      val l = sosMap[r.id]
      if (l == null) {
        sosMap[r.id] = r.copy(synced = true)
        eventsAdded++
      } else if (sosRank(r.statusEnum) > sosRank(l.statusEnum)) {
        logConflict(
          type = "sos",
          id = r.machineName.ifBlank { r.id },
          summary = "SOS ${r.machineName}: ${l.status}→${r.status}",
          winnerDevice = "",
          rule = "SOS_MONOTONIC",
        )
        sosMap[r.id] = r.copy(synced = true)
      } else if (sosRank(r.statusEnum) == sosRank(l.statusEnum)) {
        val winner =
          if (
            (r.resolvedAt ?: 0L) > (l.resolvedAt ?: 0L) ||
              (r.acceptedAt ?: 0L) > (l.acceptedAt ?: 0L)
          ) {
            r.copy(synced = true)
          } else {
            l.copy(synced = true)
          }
        sosMap[r.id] = winner
      }
    }

    val employeeMap = local.employees.associateBy { it.id }.toMutableMap()
    for (r in remote.employees) {
      val l = employeeMap[r.id]
      if (
        l == null ||
          shouldAcceptRemote(
            0L,
            l.updatedAt,
            0L,
            r.updatedAt,
            "${l.fullName}|${l.role}|${l.shiftType}",
            "${r.fullName}|${r.role}|${r.shiftType}",
          )
      ) {
        if (l != null && l != r) {
          logConflict("employee", r.fullName.ifBlank { r.id }, "${r.fullName}: ${r.shiftType}", "", "LWW")
        }
        employeeMap[r.id] = r
      }
    }

    val shiftMap = local.shiftTemplates.associateBy { it.id }.toMutableMap()
    for (r in remote.shiftTemplates) {
      if (!shiftMap.containsKey(r.id)) {
        shiftMap[r.id] = r
      }
    }

    val regMap = local.registrations.associateBy { it.id }.toMutableMap()
    for (r in remote.registrations) {
      if (!regMap.containsKey(r.id)) {
        regMap[r.id] = r
        eventsAdded++
      }
    }

    val auditMap = local.auditLogs.associateBy { it.id }.toMutableMap()
    for (r in remote.auditLogs) {
      if (!auditMap.containsKey(r.id)) {
        auditMap[r.id] = r.copy(synced = true)
      }
    }

    var ordersChanged = 0
    val orderMap = local.productionOrders.associateBy { it.id }.toMutableMap()
    for (r in remote.productionOrders) {
      val l = orderMap[r.id]
      if (l == null) {
        orderMap[r.id] = r.copy(synced = true)
        ordersChanged++
      } else if (
        shouldAcceptRemote(
          l.version,
          l.updatedAt,
          r.version,
          r.updatedAt,
          "${l.status}|${l.completedQty}|${l.priority}",
          "${r.status}|${r.completedQty}|${r.priority}",
        )
      ) {
        if (l.copy(synced = true) != r.copy(synced = true)) conflictsResolved++
        orderMap[r.id] = r.copy(synced = true)
        ordersChanged++
      }
    }

    val handoverMap = local.shiftHandovers.associateBy { it.id }.toMutableMap()
    for (r in remote.shiftHandovers) {
      if (!handoverMap.containsKey(r.id)) {
        handoverMap[r.id] = r.copy(synced = true)
        eventsAdded++
      }
    }

    var inventoryChanged = 0
    val inventoryMap = local.inventoryItems.associateBy { it.id }.toMutableMap()
    for (r in remote.inventoryItems) {
      val l = inventoryMap[r.id]
      if (l == null) {
        inventoryMap[r.id] = r.copy(synced = true)
        inventoryChanged++
      } else if (
        shouldAcceptRemote(
          l.version,
          l.updatedAt,
          r.version,
          r.updatedAt,
          "${l.quantity}|${l.location}|${l.name}",
          "${r.quantity}|${r.location}|${r.name}",
        )
      ) {
        if (l.copy(synced = true) != r.copy(synced = true)) conflictsResolved++
        inventoryMap[r.id] = r.copy(synced = true)
        inventoryChanged++
      }
    }

    val movementMap = local.inventoryMovements.associateBy { it.id }.toMutableMap()
    for (r in remote.inventoryMovements) {
      if (!movementMap.containsKey(r.id)) {
        movementMap[r.id] = r.copy(synced = true)
        eventsAdded++
      }
    }

    val checklistMap = local.shiftChecklists.associateBy { it.id }.toMutableMap()
    for (r in remote.shiftChecklists) {
      if (!checklistMap.containsKey(r.id)) {
        checklistMap[r.id] = r.copy(synced = true)
        eventsAdded++
      }
    }

    val qualityMap = local.qualityInspections.associateBy { it.id }.toMutableMap()
    for (r in remote.qualityInspections) {
      if (!qualityMap.containsKey(r.id)) {
        qualityMap[r.id] = r.copy(synced = true)
        eventsAdded++
      }
    }

    val maintMap = local.maintenanceTasks.associateBy { it.id }.toMutableMap()
    for (r in remote.maintenanceTasks) {
      val l = maintMap[r.id]
      if (
        l == null ||
          shouldAcceptRemote(
            l.version,
            l.updatedAt,
            r.version,
            r.updatedAt,
            "${l.lastDoneAt}|${l.lastDoneMotoHours}|${l.title}",
            "${r.lastDoneAt}|${r.lastDoneMotoHours}|${r.title}",
          )
      ) {
        if (l != null && l.copy(synced = true) != r.copy(synced = true)) conflictsResolved++
        maintMap[r.id] = r.copy(synced = true)
      }
    }

    var techCardsChanged = 0
    val techCardMap = local.techCards.associateBy { it.id }.toMutableMap()
    for (r in remote.techCards) {
      val l = techCardMap[r.id]
      if (l == null) {
        techCardMap[r.id] = r.copy(synced = true)
        techCardsChanged++
      } else if (
        shouldAcceptRemote(
          l.version,
          l.updatedAt,
          r.version,
          r.updatedAt,
          "${l.programVersion}|${l.isActiveVersion}|${l.partCode}",
          "${r.programVersion}|${r.isActiveVersion}|${r.partCode}",
        )
      ) {
        if (l.copy(synced = true) != r.copy(synced = true)) conflictsResolved++
        techCardMap[r.id] = r.copy(synced = true)
        techCardsChanged++
      }
    }

    return MergeReport(
      snapshot =
        WorkshopSnapshot(
          machines = machineMap.values.sortedBy { it.code },
          downtimes = downtimeMap.values.sortedByDescending { it.startedAt },
          defects = defectMap.values.sortedByDescending { it.createdAt },
          sosAlerts = sosMap.values.sortedByDescending { it.createdAt },
          employees = employeeMap.values.sortedBy { it.fullName },
          shiftTemplates = shiftMap.values.toList(),
          timesheets = timesheetMap.values.sortedByDescending { it.dateIso },
          registrations = regMap.values.sortedByDescending { it.createdAt },
          auditLogs = auditMap.values.sortedByDescending { it.timestamp },
          productionOrders = orderMap.values.sortedWith(compareBy({ it.priority }, { it.createdAt })),
          shiftHandovers = handoverMap.values.sortedByDescending { it.createdAt },
          inventoryItems = inventoryMap.values.sortedBy { it.name },
          inventoryMovements = movementMap.values.sortedByDescending { it.createdAt },
          shiftChecklists = checklistMap.values.sortedByDescending { it.createdAt },
          qualityInspections = qualityMap.values.sortedByDescending { it.createdAt },
          maintenanceTasks = maintMap.values.sortedWith(compareBy({ it.machineCode }, { it.title })),
          techCards =
            techCardMap.values.sortedWith(
              compareBy<TechCardEntity> { it.partCode }
                .thenByDescending { it.isActiveVersion }
                .thenByDescending { it.updatedAt }
            ),
        ),
      machinesMerged = machinesChanged,
      timesheetsMerged = timesheetsChanged,
      eventsAdded = eventsAdded,
      ordersMerged = ordersChanged,
      inventoryMerged = inventoryChanged,
      techCardsMerged = techCardsChanged,
      downtimesMerged = downtimesMerged,
      defectsMerged = defectsMerged,
      conflictsResolved = conflictsResolved,
      conflicts = conflictRecords,
    )
  }

  /**
   * Commutative merge for two versions of the same timesheet entry (`employeeId_dateIso`).
   */
  fun mergeSingleTimesheet(local: TimesheetEntryEntity, remote: TimesheetEntryEntity): TimesheetEntryEntity {
    val winner =
      if (
        shouldAcceptRemote(
          local.version,
          local.updatedAt,
          remote.version,
          remote.updatedAt,
          "${local.updatedByDeviceId}|${local.actualHours}|${local.overtimeHours}|${local.bonusAmount}|${local.penaltyAmount}|${local.note}",
          "${remote.updatedByDeviceId}|${remote.actualHours}|${remote.overtimeHours}|${remote.bonusAmount}|${remote.penaltyAmount}|${remote.note}",
        )
      ) {
        remote
      } else {
        local
      }
    val other = if (winner === remote) local else remote
    val mergedNote = winner.note.ifBlank { other.note }
    return winner.copy(note = mergedNote, synced = true)
  }

  /**
   * Commutative merge for two versions of the same downtime event UUID:
   * - Closed always wins over open.
   * - If both are closed, prefer the later `endedAt`, then larger `durationSec`.
   * - Preserve non-blank `note` and `operatorName` deterministically.
   */
  fun mergeSingleDowntime(local: DowntimeEventEntity, remote: DowntimeEventEntity): DowntimeEventEntity {
    val lClosed = local.endedAt != null
    val rClosed = remote.endedAt != null
    val winner =
      when {
        rClosed && !lClosed -> remote
        lClosed && !rClosed -> local
        lClosed && rClosed -> {
          val lEnd = local.endedAt ?: 0L
          val rEnd = remote.endedAt ?: 0L
          when {
            rEnd > lEnd -> remote
            rEnd < lEnd -> local
            remote.durationSec > local.durationSec -> remote
            remote.durationSec < local.durationSec -> local
            else -> if ("${remote.reasonLabel}|${remote.note}" > "${local.reasonLabel}|${local.note}") remote else local
          }
        }
        else -> {
          when {
            remote.startedAt < local.startedAt -> remote
            remote.startedAt > local.startedAt -> local
            else -> if ("${remote.reasonLabel}|${remote.note}" > "${local.reasonLabel}|${local.note}") remote else local
          }
        }
      }
    val other = if (winner === remote) local else remote
    return winner.copy(
      note = winner.note.ifBlank { other.note },
      operatorName = winner.operatorName.ifBlank { other.operatorName },
      operatorId = winner.operatorId ?: other.operatorId,
      synced = true,
    )
  }

  /**
   * Commutative merge for two versions of the same defect record UUID:
   * preserves richer non-blank metadata and latest `createdAt` / higher `qty` tie-breaker.
   */
  fun mergeSingleDefect(local: DefectRecordEntity, remote: DefectRecordEntity): DefectRecordEntity {
    val winner =
      when {
        remote.createdAt > local.createdAt -> remote
        remote.createdAt < local.createdAt -> local
        remote.qty > local.qty -> remote
        remote.qty < local.qty -> local
        else -> if ("${remote.reason}|${remote.note}" > "${local.reason}|${local.note}") remote else local
      }
    val other = if (winner === remote) local else remote
    return winner.copy(
      note = winner.note.ifBlank { other.note },
      operationName = winner.operationName.ifBlank { other.operationName },
      toolRef = winner.toolRef.ifBlank { other.toolRef },
      photoPath = winner.photoPath.ifBlank { other.photoPath },
      operatorName = winner.operatorName.ifBlank { other.operatorName },
      operatorId = winner.operatorId ?: other.operatorId,
      synced = true,
    )
  }

  private fun shouldAcceptRemote(
    localVersion: Long,
    localUpdatedAt: Long,
    remoteVersion: Long,
    remoteUpdatedAt: Long,
    localTieBreaker: String = "",
    remoteTieBreaker: String = "",
  ): Boolean {
    return when {
      remoteUpdatedAt > localUpdatedAt -> true
      remoteUpdatedAt < localUpdatedAt -> false
      remoteVersion > localVersion -> true
      remoteVersion < localVersion -> false
      else -> remoteTieBreaker > localTieBreaker
    }
  }

  private fun sosRank(status: SosStatus): Int =
    when (status) {
      SosStatus.OPEN -> 0
      SosStatus.ACCEPTED -> 1
      SosStatus.RESOLVED -> 2
    }
}
