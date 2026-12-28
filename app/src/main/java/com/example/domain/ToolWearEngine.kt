package com.example.domain

import com.example.data.AppLanguage
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.MachineEntity
import com.example.data.MovementType
import kotlin.math.max
import kotlin.math.min

enum class ToolWearLevel {
  OK,
  SOON,
  CRITICAL;

  fun label(lang: AppLanguage): String =
    when (this) {
      OK -> if (lang == AppLanguage.UK) "Норма" else "Норма"
      SOON -> if (lang == AppLanguage.UK) "Скоро заміна" else "Скоро замена"
      CRITICAL -> if (lang == AppLanguage.UK) "Замінити!" else "Заменить!"
    }
}

data class ToolWearForecastItem(
  val itemId: String,
  val itemName: String,
  val sku: String,
  val category: InventoryCategory,
  val machineId: String,
  val machineCode: String,
  val workshop: String,
  val partsUsed: Int,
  val partsLimit: Int,
  val hoursUsed: Double,
  val hoursLimit: Double,
  val wearPct: Double, // 0..100+
  val remainingParts: Int,
  val remainingHours: Double,
  val estimatedReplaceInHours: Double,
  val lastIssuedAt: Long?,
  val level: ToolWearLevel,
)

/**
 * Pure-Kotlin analytical engine forecasting cutting tool replacement
 * based on machine completed parts, spindle run time, cycle time, and tool issue movements.
 */
object ToolWearEngine {
  fun defaultLimitParts(category: InventoryCategory): Int =
    when (category) {
      InventoryCategory.INSERT -> 120
      InventoryCategory.END_MILL -> 220
      InventoryCategory.DRILL -> 180
      else -> 0
    }

  fun defaultLimitHours(category: InventoryCategory): Double =
    when (category) {
      InventoryCategory.INSERT -> 2.5
      InventoryCategory.END_MILL -> 6.0
      InventoryCategory.DRILL -> 4.0
      else -> 0.0
    }

  fun computeForecast(
    machines: List<MachineEntity>,
    inventoryItems: List<InventoryItemEntity>,
    movements: List<InventoryMovementEntity>,
    nowMillis: Long,
    workshopFilter: String? = null,
  ): List<ToolWearForecastItem> {
    val cuttingTools =
      inventoryItems.filter {
        it.categoryEnum == InventoryCategory.INSERT ||
          it.categoryEnum == InventoryCategory.END_MILL ||
          it.categoryEnum == InventoryCategory.DRILL
      }
    if (cuttingTools.isEmpty() || machines.isEmpty()) return emptyList()

    val targetMachines =
      machines.filter { workshopFilter == null || it.workshop == workshopFilter }
    if (targetMachines.isEmpty()) return emptyList()

    val toolById = cuttingTools.associateBy { it.id }
    val issueMoves =
      movements
        .filter {
          (it.typeEnum == MovementType.ISSUE || it.typeEnum == MovementType.AUTO_DEDUCT) &&
            !it.machineId.isNullOrBlank() &&
            toolById.containsKey(it.itemId)
        }
        .sortedByDescending { it.createdAt }

    val pairs = mutableListOf<Pair<MachineEntity, InventoryItemEntity>>()
    val seenKeys = mutableSetOf<String>()

    // 1. Explicitly issued tool-to-machine links from movement ledger
    for (mv in issueMoves) {
      val m = targetMachines.firstOrNull { it.id == mv.machineId } ?: continue
      val t = toolById[mv.itemId] ?: continue
      val key = "${m.id}_${t.id}"
      if (seenKeys.add(key)) {
        pairs += m to t
      }
    }

    // 2. If a machine has no linked tool issues yet, assign the most relevant category tool for proactive forecasting
    for (m in targetMachines) {
      if (pairs.none { it.first.id == m.id }) {
        val preferred =
          if (m.machineType.contains("токар", ignoreCase = true)) {
            cuttingTools.firstOrNull { it.categoryEnum == InventoryCategory.INSERT }
          } else {
            cuttingTools.firstOrNull { it.categoryEnum == InventoryCategory.END_MILL }
              ?: cuttingTools.firstOrNull { it.categoryEnum == InventoryCategory.DRILL }
          } ?: cuttingTools.firstOrNull()
        if (preferred != null && seenKeys.add("${m.id}_${preferred.id}")) {
          pairs += m to preferred
        }
      }
    }

    return pairs
      .map { (machine, tool) ->
        val lastIssue =
          issueMoves.firstOrNull { it.machineId == machine.id && it.itemId == tool.id }
        val limitParts = defaultLimitParts(tool.categoryEnum).coerceAtLeast(1)
        val limitHours = defaultLimitHours(tool.categoryEnum).coerceAtLeast(0.5)

        val totalRunHours = machine.currentElapsedRunMillis(nowMillis) / 3_600_000.0
        val effectivePartsUsed =
          if (lastIssue != null) {
            val cycleH = (machine.cycleTimeSec.coerceAtLeast(5)) / 3600.0
            val hoursSinceIssue = ((nowMillis - lastIssue.createdAt).coerceAtLeast(0L) / 3_600_000.0)
            val estFromTime = (hoursSinceIssue / cycleH).toInt()
            min(machine.completedQty.coerceAtLeast(0), max(estFromTime, 0))
          } else {
            machine.completedQty.coerceAtLeast(0) % (limitParts + 15)
          }

        val effectiveHoursUsed =
          if (lastIssue != null) {
            min(totalRunHours, (nowMillis - lastIssue.createdAt).coerceAtLeast(0L) / 3_600_000.0)
          } else {
            totalRunHours % (limitHours + 0.5)
          }

        val partsWear = (effectivePartsUsed.toDouble() / limitParts.toDouble()) * 100.0
        val hoursWear = (effectiveHoursUsed / limitHours) * 100.0
        val wearPct = max(partsWear, hoursWear).coerceAtLeast(0.0)

        val remainingParts = (limitParts - effectivePartsUsed).coerceAtLeast(0)
        val remainingHoursByLimit = (limitHours - effectiveHoursUsed).coerceAtLeast(0.0)
        val remainingHoursByCycle = remainingParts * (machine.cycleTimeSec.coerceAtLeast(5) / 3600.0)
        val estimatedReplaceInHours =
          if (wearPct >= 100.0) 0.0
          else min(remainingHoursByLimit, remainingHoursByCycle).coerceAtLeast(0.0)

        val level =
          when {
            wearPct >= 90.0 -> ToolWearLevel.CRITICAL
            wearPct >= 65.0 -> ToolWearLevel.SOON
            else -> ToolWearLevel.OK
          }

        ToolWearForecastItem(
          itemId = tool.id,
          itemName = tool.name,
          sku = tool.sku,
          category = tool.categoryEnum,
          machineId = machine.id,
          machineCode = machine.code,
          workshop = machine.workshop,
          partsUsed = effectivePartsUsed,
          partsLimit = limitParts,
          hoursUsed = effectiveHoursUsed,
          hoursLimit = limitHours,
          wearPct = wearPct,
          remainingParts = remainingParts,
          remainingHours = remainingHoursByLimit,
          estimatedReplaceInHours = estimatedReplaceInHours,
          lastIssuedAt = lastIssue?.createdAt,
          level = level,
        )
      }
      .sortedByDescending { it.wearPct }
  }
}
