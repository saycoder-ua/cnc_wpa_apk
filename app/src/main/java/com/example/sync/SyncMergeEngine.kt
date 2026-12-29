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
      )
  }
}

/**
 * Implements conflict-free merge semantics inspired by CNC Plus WPA `js/merge.js`:
 * - Machines, timesheets, orders, and inventory items merge per ID (latest updatedAt/version wins)
 * - SOS alerts advance monotonically (OPEN -> ACCEPTED -> RESOLVED)
 * - Downtimes, defects, registrations, handovers, movements, checklists, and audit logs deduplicate by UUID
 */
object SyncMergeEngine {
  fun merge(local: WorkshopSnapshot, remote: WorkshopSnapshot): MergeReport {
    var machinesChanged = 0
    val machineMap = local.machines.associateBy { it.id }.toMutableMap()
    for (r in remote.machines) {
      val l = machineMap[r.id]
      if (l == null || shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt)) {
        machineMap[r.id] = r
        machinesChanged++
      }
    }

    var timesheetsChanged = 0
    val timesheetMap = local.timesheets.associateBy { it.id }.toMutableMap()
    for (r in remote.timesheets) {
      val l = timesheetMap[r.id]
      if (l == null || shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt)) {
        timesheetMap[r.id] = r.copy(synced = true)
        timesheetsChanged++
      }
    }

    val downtimeMap = local.downtimes.associateBy { it.id }.toMutableMap()
    var eventsAdded = 0
    for (r in remote.downtimes) {
      val l = downtimeMap[r.id]
      if (l == null) {
        downtimeMap[r.id] = r.copy(synced = true)
        eventsAdded++
      } else if (l.endedAt == null && r.endedAt != null) {
        downtimeMap[r.id] = r.copy(synced = true)
      }
    }

    val defectMap = local.defects.associateBy { it.id }.toMutableMap()
    for (r in remote.defects) {
      if (!defectMap.containsKey(r.id)) {
        defectMap[r.id] = r.copy(synced = true)
        eventsAdded++
      }
    }

    val sosMap = local.sosAlerts.associateBy { it.id }.toMutableMap()
    for (r in remote.sosAlerts) {
      val l = sosMap[r.id]
      if (l == null) {
        sosMap[r.id] = r.copy(synced = true)
        eventsAdded++
      } else if (sosRank(r.statusEnum) > sosRank(l.statusEnum)) {
        sosMap[r.id] = r.copy(synced = true)
      }
    }

    val employeeMap = local.employees.associateBy { it.id }.toMutableMap()
    for (r in remote.employees) {
      val l = employeeMap[r.id]
      if (l == null || r.updatedAt > l.updatedAt) {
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
      if (l == null || shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt)) {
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
      if (l == null || shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt)) {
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
      if (l == null || shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt)) {
        maintMap[r.id] = r.copy(synced = true)
      }
    }

    var techCardsChanged = 0
    val techCardMap = local.techCards.associateBy { it.id }.toMutableMap()
    for (r in remote.techCards) {
      val l = techCardMap[r.id]
      if (l == null || shouldAcceptRemote(l.version, l.updatedAt, r.version, r.updatedAt)) {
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
    )
  }

  private fun shouldAcceptRemote(
    localVersion: Long,
    localUpdatedAt: Long,
    remoteVersion: Long,
    remoteUpdatedAt: Long,
  ): Boolean {
    return when {
      remoteUpdatedAt > localUpdatedAt -> true
      remoteUpdatedAt < localUpdatedAt -> false
      else -> remoteVersion > localVersion
    }
  }

  private fun sosRank(status: SosStatus): Int =
    when (status) {
      SosStatus.OPEN -> 0
      SosStatus.ACCEPTED -> 1
      SosStatus.RESOLVED -> 2
    }
}
