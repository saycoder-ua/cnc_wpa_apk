package com.example.domain

import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.TimesheetEntryEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Standard shift brigades / schedule profiles for CNC workshop employees.
 */
enum class ShiftBrigade(
  val code: String,
  val shortCode: String,
  val titleRu: String,
  val titleUk: String,
  val templateId: String,
) {
  SHIFT_12_DAY("SHIFT_12_DAY", "Д12", "Дневная 12 ч (08–20)", "Денна 12 год (08–20)", "shift-12-day"),
  SHIFT_12_NIGHT("SHIFT_12_NIGHT", "Н12", "Ночная 12 ч (20–08)", "Нічна 12 год (20–08)", "shift-12-night"),
  SHIFT_5_2("SHIFT_5_2", "5/2", "Пятидневка 5/2 (08–17)", "П'ятиденка 5/2 (08–17)", "shift-5-2"),
  SHIFT_12H("SHIFT_12H", "2/2", "Сменный 2/2 (12 ч)", "Змінний 2/2 (12 год)", "shift-12-day");

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.UK) titleUk else titleRu

  companion object {
    fun fromCode(raw: String?): ShiftBrigade =
      when (raw?.trim()?.uppercase()) {
        "SHIFT_12_DAY", "DAY", "Д12" -> SHIFT_12_DAY
        "SHIFT_12_NIGHT", "NIGHT", "Н12" -> SHIFT_12_NIGHT
        "SHIFT_5_2", "5/2", "5_2" -> SHIFT_5_2
        else -> SHIFT_12H
      }
  }
}

data class ResolvedEmployeeShift(
  val shiftLabel: String,
  val fromTimesheet: Boolean,
  val plannedOrActualHours: Double,
)

/**
 * Resolves employee shifts from today's timesheet entries and default brigade assignments,
 * and filters live machines by workshop, machine status, and operator's active shift.
 */
object ShiftScheduleHelper {
  const val SHIFT_UNASSIGNED_KEY = "__UNASSIGNED__"

  fun dateIsoFromMillis(nowMillis: Long): String =
    Instant.ofEpochMilli(nowMillis)
      .atZone(ZoneId.systemDefault())
      .toLocalDate()
      .format(DateTimeFormatter.ISO_LOCAL_DATE)

  fun resolveEmployeeShift(
    employee: EmployeeEntity,
    timesheets: List<TimesheetEntryEntity>,
    dateIso: String,
  ): ResolvedEmployeeShift {
    val entry =
      timesheets.firstOrNull {
        it.employeeId == employee.id && it.dateIso == dateIso && it.actualHours > 0.0
      }
    if (entry != null) {
      return ResolvedEmployeeShift(
        shiftLabel = entry.shiftLabel.ifBlank { ShiftBrigade.fromCode(employee.shiftType).shortCode },
        fromTimesheet = true,
        plannedOrActualHours = entry.actualHours,
      )
    }
    val brigade = ShiftBrigade.fromCode(employee.shiftType)
    return ResolvedEmployeeShift(
      shiftLabel = brigade.shortCode,
      fromTimesheet = false,
      plannedOrActualHours = 0.0,
    )
  }

  fun resolveMachineOperatorShiftLabel(
    machine: MachineEntity,
    empMap: Map<String, EmployeeEntity>,
    timesheets: List<TimesheetEntryEntity>,
    dateIso: String,
  ): String? {
    val op = machine.assignedOperatorId?.let { empMap[it] } ?: return null
    return resolveEmployeeShift(op, timesheets, dateIso).shiftLabel
  }

  fun availableShiftLabels(
    machines: List<MachineEntity>,
    empMap: Map<String, EmployeeEntity>,
    timesheets: List<TimesheetEntryEntity>,
    dateIso: String,
  ): List<String> {
    val fromMachines =
      machines.mapNotNull { m ->
        resolveMachineOperatorShiftLabel(m, empMap, timesheets, dateIso)
      }
    val defaults = listOf("Д12", "Н12", "5/2", "2/2")
    return (fromMachines + defaults.filter { it in fromMachines }).distinct()
  }

  fun filterMachinesRealtime(
    machines: List<MachineEntity>,
    empMap: Map<String, EmployeeEntity>,
    timesheets: List<TimesheetEntryEntity>,
    dateIso: String,
    workshopFilter: String? = null,
    statusFilter: MachineStatus? = null,
    shiftFilter: String? = null,
  ): List<MachineEntity> {
    return machines.filter { m ->
      val wsOk = workshopFilter.isNullOrBlank() || m.workshop == workshopFilter
      val statusOk = statusFilter == null || m.statusEnum == statusFilter
      val shiftOk =
        when {
          shiftFilter.isNullOrBlank() -> true
          shiftFilter == SHIFT_UNASSIGNED_KEY -> m.assignedOperatorId.isNullOrBlank() || empMap[m.assignedOperatorId] == null
          else -> resolveMachineOperatorShiftLabel(m, empMap, timesheets, dateIso)?.equals(shiftFilter, ignoreCase = true) == true
        }
      wsOk && statusOk && shiftOk
    }
  }
}
