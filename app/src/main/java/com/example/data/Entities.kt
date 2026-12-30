package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.floor

@Entity(tableName = "machines")
data class MachineEntity(
  @PrimaryKey val id: String,
  val code: String,
  val name: String,
  val machineType: String,
  val workshop: String = "Цех №1",
  val status: String = MachineStatus.IDLE.name,
  val assignedOperatorId: String? = null,
  val currentOrder: String = "",
  val targetQty: Int = 100,
  val completedQty: Int = 0,
  val scrapQty: Int = 0,
  val cycleTimeSec: Int = 45,
  val seriesStartMillis: Long = 0L,
  val elapsedRunMillis: Long = 0L,
  val lastTickMillis: Long = 0L,
  val currentDowntimeReasonCode: Int? = null,
  val barStockEnabled: Boolean = true,
  val barLengthMm: Double = 3000.0,
  val partLengthMm: Double = 42.0,
  val cutoffMm: Double = 3.0,
  val barRemainingMm: Double = 3000.0,
  val barTotalCount: Int = 1,
  val autoPauseOnLowBar: Boolean = true,
  val barMaterialItemId: String? = null,
  val programNumber: String = "",
  val setupNotes: String = "",
  val drawingPhotoPath: String = "",
  val setupTargetMin: Int = 30,
  val setupElapsedMillis: Long = 0L,
  val setupStartedAtMillis: Long = 0L,
  val baseMotoHours: Double = 0.0,
  val updatedAt: Long = System.currentTimeMillis(),
  val updatedByDeviceId: String = "",
  val version: Long = 1L,
) {
  val statusEnum: MachineStatus
    get() = runCatching { MachineStatus.valueOf(status) }.getOrDefault(MachineStatus.IDLE)

  val stepPerPartMm: Double
    get() = (partLengthMm + cutoffMm).coerceAtLeast(1.0)

  val barPartsRemaining: Int
    get() = if (!barStockEnabled) 0 else floor(barRemainingMm.coerceAtLeast(0.0) / stepPerPartMm).toInt()

  val barFillFraction: Float
    get() =
      if (!barStockEnabled || barLengthMm <= 0.0) 0f
      else (barRemainingMm / barLengthMm).toFloat().coerceIn(0f, 1f)

  val orderProgressFraction: Float
    get() = if (targetQty <= 0) 0f else (completedQty.toFloat() / targetQty.toFloat()).coerceIn(0f, 1f)

  /**
   * Bar consumption speed in mm/sec derived from (partLengthMm + cutoffMm) / cycleTimeSec.
   */
  fun barConsumptionRateMmPerSec(): Double {
    if (!barStockEnabled || barLengthMm <= 0.0) return 0.0
    return stepPerPartMm / cycleTimeSec.coerceAtLeast(1).toDouble()
  }

  private fun liveElapsedDeltaSec(nowMillis: Long): Double {
    return if (statusEnum == MachineStatus.RUNNING && lastTickMillis > 0L && nowMillis > lastTickMillis) {
      ((nowMillis - lastTickMillis) / 1000.0).coerceAtLeast(0.0)
    } else {
      0.0
    }
  }

  fun liveBarConsumedMm(nowMillis: Long): Double {
    if (!barStockEnabled || barLengthMm <= 0.0) return 0.0
    return liveElapsedDeltaSec(nowMillis) * barConsumptionRateMmPerSec()
  }

  fun liveBarRemainingMm(nowMillis: Long): Double {
    if (!barStockEnabled) return 0.0
    val maxBound = barLengthMm.coerceAtLeast(barRemainingMm)
    return (barRemainingMm - liveBarConsumedMm(nowMillis)).coerceIn(0.0, maxBound)
  }

  fun liveBarPartsRemaining(nowMillis: Long): Int {
    if (!barStockEnabled) return 0
    return floor(liveBarRemainingMm(nowMillis) / stepPerPartMm).toInt().coerceAtLeast(0)
  }

  fun liveBarFillFraction(nowMillis: Long): Float {
    if (!barStockEnabled || barLengthMm <= 0.0) return 0f
    return (liveBarRemainingMm(nowMillis) / barLengthMm).toFloat().coerceIn(0f, 1f)
  }

  fun liveBarRemainingSec(nowMillis: Long): Long {
    if (!barStockEnabled || barLengthMm <= 0.0) return 0L
    val remMm = liveBarRemainingMm(nowMillis)
    return floor((remMm / stepPerPartMm) * cycleTimeSec.coerceAtLeast(1).toDouble()).toLong().coerceAtLeast(0L)
  }

  fun currentElapsedRunMillis(nowMillis: Long): Long {
    return if (statusEnum == MachineStatus.RUNNING && lastTickMillis > 0L && nowMillis > lastTickMillis) {
      elapsedRunMillis + (nowMillis - lastTickMillis)
    } else {
      elapsedRunMillis
    }
  }

  fun currentSetupMillis(nowMillis: Long): Long {
    return if (statusEnum == MachineStatus.SETUP && setupStartedAtMillis > 0L && nowMillis > setupStartedAtMillis) {
      setupElapsedMillis + (nowMillis - setupStartedAtMillis)
    } else {
      setupElapsedMillis
    }
  }

  fun totalMotoHours(nowMillis: Long): Double {
    return (baseMotoHours + (currentElapsedRunMillis(nowMillis) / 3_600_000.0)).coerceAtLeast(0.0)
  }
}

@Entity(tableName = "downtime_events")
data class DowntimeEventEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val machineCode: String,
  val reasonCode: Int,
  val reasonLabel: String,
  val note: String = "",
  val startedAt: Long,
  val endedAt: Long? = null,
  val durationSec: Long = 0L,
  val operatorId: String? = null,
  val operatorName: String = "",
  val synced: Boolean = false,
)

@Entity(tableName = "defect_records")
data class DefectRecordEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val machineCode: String,
  val partCode: String,
  val qty: Int,
  val reason: String,
  val note: String = "",
  val operatorId: String? = null,
  val operatorName: String = "",
  val operationName: String = "",
  val toolRef: String = "",
  val photoPath: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val synced: Boolean = false,
)

@Entity(tableName = "sos_alerts")
data class SosAlertEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val machineName: String,
  val category: String,
  val message: String = "",
  val requestedByEmployeeId: String,
  val requestedByName: String,
  val createdAt: Long = System.currentTimeMillis(),
  val acceptedByEmployeeId: String? = null,
  val acceptedByName: String? = null,
  val acceptedAt: Long? = null,
  val responseTimeSec: Long? = null,
  val resolvedAt: Long? = null,
  val status: String = SosStatus.OPEN.name,
  val synced: Boolean = false,
) {
  val categoryEnum: SosCategory
    get() = runCatching { SosCategory.valueOf(category) }.getOrDefault(SosCategory.SETTER)

  val statusEnum: SosStatus
    get() = runCatching { SosStatus.valueOf(status) }.getOrDefault(SosStatus.OPEN)
}

@Entity(tableName = "employees")
data class EmployeeEntity(
  @PrimaryKey val id: String,
  val fullName: String,
  val role: String,
  val pinHash: String,
  val hourlyRate: Double,
  val shiftType: String,
  val telegramId: String = "",
  val assignedMachineIds: String = "",
  val isActive: Boolean = true,
  val mustChangePin: Boolean = false,
  val accessKeyHash: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
) {
  val roleEnum: UserRole
    get() = runCatching { UserRole.valueOf(role) }.getOrDefault(UserRole.OPERATOR)

  val assignedMachineSet: Set<String>
    get() = assignedMachineIds.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

@Entity(tableName = "shift_templates")
data class ShiftTemplateEntity(
  @PrimaryKey val id: String,
  val name: String,
  val shortCode: String,
  val hours: Double,
  val nightHours: Double = 0.0,
  val startHour: Int,
  val endHour: Int,
  val multiplier: Double = 1.0,
  val isDefault: Boolean = false,
)

@Entity(tableName = "timesheet_entries")
data class TimesheetEntryEntity(
  @PrimaryKey val id: String, // "${employeeId}_${dateIso}"
  val employeeId: String,
  val dateIso: String, // YYYY-MM-DD
  val shiftTemplateId: String,
  val shiftLabel: String,
  val plannedHours: Double,
  val actualHours: Double,
  val overtimeHours: Double = 0.0,
  val nightHours: Double = 0.0,
  val multiplier: Double = 1.0,
  val bonusAmount: Double = 0.0,
  val penaltyAmount: Double = 0.0,
  val note: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
  val updatedByDeviceId: String = "",
  val version: Long = 1L,
  val synced: Boolean = false,
)

@Entity(tableName = "registration_requests")
data class RegistrationRequestEntity(
  @PrimaryKey val id: String,
  val fullName: String,
  val desiredRole: String,
  val telegramId: String = "",
  val comment: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val status: String = RequestStatus.PENDING.name,
  val exportedPayloadJson: String = "",
) {
  val statusEnum: RequestStatus
    get() = runCatching { RequestStatus.valueOf(status) }.getOrDefault(RequestStatus.PENDING)
}

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
  @PrimaryKey val id: String,
  val timestamp: Long = System.currentTimeMillis(),
  val actorId: String,
  val actorName: String,
  val actorRole: String,
  val action: String,
  val target: String,
  val details: String = "",
  val synced: Boolean = false,
)

@Entity(tableName = "production_orders")
data class ProductionOrderEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val partCode: String,
  val material: String = "",
  val targetQty: Int = 100,
  val completedQty: Int = 0,
  val cycleTimeSec: Int = 60,
  val priority: Int = 1,
  val status: String = "QUEUED", // ACTIVE, QUEUED, DONE
  val programNumber: String = "",
  val setupNotes: String = "",
  val drawingPhotoPath: String = "",
  val setupTargetMin: Int = 30,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
  val version: Long = 1L,
  val synced: Boolean = false,
)

@Entity(tableName = "shift_handovers")
data class ShiftHandoverEntity(
  @PrimaryKey val id: String,
  val shiftLabel: String,
  val handoverFromName: String,
  val handoverToName: String = "",
  val producedQty: Int = 0,
  val scrapQty: Int = 0,
  val downtimeCount: Int = 0,
  val openSosCount: Int = 0,
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val synced: Boolean = false,
)

@Entity(tableName = "inventory_items")
data class InventoryItemEntity(
  @PrimaryKey val id: String,
  val sku: String,
  val name: String,
  val category: String = InventoryCategory.BAR_STOCK.name,
  val materialGrade: String = "",
  val diameterMm: Double = 0.0,
  val unitLengthMm: Double = 0.0,
  val unit: String = "шт",
  val quantity: Double = 0.0,
  val minQuantity: Double = 2.0,
  val location: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
  val version: Long = 1L,
  val synced: Boolean = false,
) {
  val categoryEnum: InventoryCategory
    get() = runCatching { InventoryCategory.valueOf(category) }.getOrDefault(InventoryCategory.OTHER)

  val isLowStock: Boolean
    get() = quantity <= minQuantity

  val isEmpty: Boolean
    get() = quantity <= 0.0

  val stockFraction: Float
    get() {
      val ref = (minQuantity * 2.5).coerceAtLeast(1.0)
      return (quantity / ref).toFloat().coerceIn(0f, 1f)
    }
}

@Entity(tableName = "inventory_movements")
data class InventoryMovementEntity(
  @PrimaryKey val id: String,
  val itemId: String,
  val itemName: String,
  val type: String = MovementType.ISSUE.name,
  val quantityDelta: Double,
  val balanceAfter: Double,
  val employeeId: String? = null,
  val employeeName: String = "",
  val machineId: String? = null,
  val machineCode: String = "",
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val synced: Boolean = false,
) {
  val typeEnum: MovementType
    get() = runCatching { MovementType.valueOf(type) }.getOrDefault(MovementType.ISSUE)
}

@Entity(tableName = "shift_checklists")
data class ShiftChecklistEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val machineCode: String,
  val operatorId: String? = null,
  val operatorName: String = "",
  val overallStatus: String = "PASSED", // PASSED, WARNING, FAILED
  val checksJson: String = "{}", // JSON map of checkKey -> OK | WARN | FAIL
  val note: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val synced: Boolean = false,
)

@Entity(tableName = "quality_inspections")
data class QualityInspectionEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val machineCode: String,
  val workshop: String = "Цех №1",
  val partCode: String,
  val batchCode: String = "",
  val operationName: String = "",
  val toolRef: String = "",
  val inspectorId: String? = null,
  val inspectorName: String = "",
  val verdict: String = "PASS", // PASS, WARN, FAIL
  val measurementsJson: String = "[]",
  val note: String = "",
  val photoPath: String = "",
  val createdAt: Long = System.currentTimeMillis(),
  val synced: Boolean = false,
)

@Entity(tableName = "maintenance_tasks")
data class MaintenanceTaskEntity(
  @PrimaryKey val id: String,
  val machineId: String,
  val machineCode: String,
  val title: String,
  val category: String = "СОЖ / Фильтры",
  val intervalHours: Double = 250.0,
  val warningBeforeHours: Double = 20.0,
  val lastDoneMotoHours: Double = 0.0,
  val lastDoneAt: Long = 0L,
  val lastDoneByName: String = "",
  val notes: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
  val version: Long = 1L,
  val synced: Boolean = false,
)

@Entity(tableName = "tech_cards")
data class TechCardEntity(
  @PrimaryKey val id: String,
  val partCode: String,
  val partName: String = "",
  val machineId: String = "",
  val machineCode: String = "",
  val programNumber: String,
  val programVersion: String = "1.0",
  val material: String = "",
  val cycleTimeSec: Int = 60,
  val setupTargetMin: Int = 30,
  val setupNotes: String = "",
  val cuttingToolsNote: String = "",
  val drawingPhotoPath: String = "",
  val isActiveVersion: Boolean = true,
  val authorName: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
  val version: Long = 1L,
  val synced: Boolean = false,
)

