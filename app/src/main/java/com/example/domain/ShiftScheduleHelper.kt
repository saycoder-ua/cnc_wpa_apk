package com.example.domain

import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.TimesheetEntryEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Daily phase of a rotating 4-brigade CNC workshop cycle:
 * Day 12h (08:00–20:00) → Night 12h (20:00–08:00) → Recovery ("Отсыпной") → Day Off ("Выходной").
 * Plus OFFICE_5_2 for the 5th shift (08:00–17:00 Mon–Fri).
 */
enum class BrigadeDayPhase(
  val shortCode: String,
  val labelRu: String,
  val labelUk: String,
  val isWorking: Boolean,
) {
  DAY("Д12", "День 12ч (08–20)", "День 12г (08–20)", true),
  NIGHT("Н12", "Ночь 12ч (20–08)", "Ніч 12г (20–08)", true),
  RECOVERY("ОТС", "Отсыпной", "Відсипний", false),
  OFF("ВЫХ", "Выходной", "Вихідний", false),
  OFFICE_5_2("5/2", "5/2 (08–17)", "5/2 (08–17)", true);

  fun label(lang: AppLanguage): String = if (lang == AppLanguage.UK) labelUk else labelRu
}

/**
 * Workshop shift brigades:
 * - Brigades 1..4 rotate continuously: 12h Day (08–20) → 12h Night (20–08) → Recovery → Off.
 * - Brigade 5 (SHIFT_5_2) covers office/support staff on Mon–Fri 08:00–17:00.
 */
enum class ShiftBrigade(
  val code: String,
  val shortCode: String,
  val titleRu: String,
  val titleUk: String,
  val templateId: String,
  val brigadeNumber: Int,
  val isRotating: Boolean,
) {
  BRIGADE_1("BRIGADE_1", "См.1", "Смена 1 (Д/Н/Отс/Вых)", "Зміна 1 (Д/Н/Відс/Вих)", "shift-12-day", 1, true),
  BRIGADE_2("BRIGADE_2", "См.2", "Смена 2 (Д/Н/Отс/Вых)", "Зміна 2 (Д/Н/Відс/Вих)", "shift-12-night", 2, true),
  BRIGADE_3("BRIGADE_3", "См.3", "Смена 3 (Д/Н/Отс/Вых)", "Зміна 3 (Д/Н/Відс/Вих)", "shift-12-day", 3, true),
  BRIGADE_4("BRIGADE_4", "См.4", "Смена 4 (Д/Н/Отс/Вых)", "Зміна 4 (Д/Н/Відс/Вих)", "shift-12-day", 4, true),
  SHIFT_5_2("SHIFT_5_2", "См.5", "Смена 5 · 5/2 (08–17)", "Зміна 5 · 5/2 (08–17)", "shift-5-2", 5, false);

  fun title(lang: AppLanguage): String = if (lang == AppLanguage.UK) titleUk else titleRu

  fun chipLabel(lang: AppLanguage): String = if (lang == AppLanguage.UK) "Зм.$brigadeNumber" else "См.$brigadeNumber"

  companion object {
    val rotatingBrigades: List<ShiftBrigade> = listOf(BRIGADE_1, BRIGADE_2, BRIGADE_3, BRIGADE_4)
    private val canonicalCodes: Set<String> = entries.map { it.code }.toSet()

    fun isCanonicalCode(raw: String?): Boolean =
      raw?.trim()?.uppercase() in canonicalCodes

    fun fromCode(raw: String?): ShiftBrigade =
      when (raw?.trim()?.uppercase()) {
        "BRIGADE_1", "B1", "СМ.1", "ЗМ.1", "SHIFT_1", "SHIFT_12_DAY", "DAY", "Д12" -> BRIGADE_1
        "BRIGADE_2", "B2", "СМ.2", "ЗМ.2", "SHIFT_2", "SHIFT_12_NIGHT", "NIGHT", "Н12" -> BRIGADE_2
        "BRIGADE_3", "B3", "СМ.3", "ЗМ.3", "SHIFT_3", "SHIFT_12H", "2/2" -> BRIGADE_3
        "BRIGADE_4", "B4", "СМ.4", "ЗМ.4", "SHIFT_4" -> BRIGADE_4
        "SHIFT_5_2", "BRIGADE_5", "B5", "СМ.5", "ЗМ.5", "5/2", "5_2" -> SHIFT_5_2
        else -> BRIGADE_1
      }
  }
}

data class ResolvedEmployeeShift(
  val shiftLabel: String,
  val fromTimesheet: Boolean,
  val plannedOrActualHours: Double,
  val phase: BrigadeDayPhase = BrigadeDayPhase.DAY,
)

/**
 * Resolves the 4-brigade rotating CNC shift schedule (12h Day / 12h Night / Recovery / Off)
 * plus the 5th administrative/support shift (5/2, 08:00–17:00), honoring explicit timesheet
 * overrides when present.
 */
object ShiftScheduleHelper {
  const val SHIFT_UNASSIGNED_KEY = "__UNASSIGNED__"

  /**
   * Default anchor date where Brigade 1 starts on DAY (08–20), Brigade 2 on NIGHT (20–08),
   * Brigade 3 on RECOVERY ("Отсыпной"), Brigade 4 on OFF ("Выходной").
   */
  val DEFAULT_CYCLE_ANCHOR: LocalDate = LocalDate.of(2026, 12, 28)

  fun dateIsoFromMillis(nowMillis: Long): String =
    Instant.ofEpochMilli(nowMillis)
      .atZone(ZoneId.systemDefault())
      .toLocalDate()
      .format(DateTimeFormatter.ISO_LOCAL_DATE)

  fun parseIsoDate(dateIso: String): LocalDate =
    runCatching { LocalDate.parse(dateIso.trim(), DateTimeFormatter.ISO_LOCAL_DATE) }
      .getOrDefault(LocalDate.now())

  /**
   * Computes a brigade's scheduled phase on [date] under the 4-day rotating cycle.
   * For any given date, exactly one of Brigades 1..4 is DAY and one is NIGHT.
   */
  fun resolveBrigadePhase(
    brigade: ShiftBrigade,
    date: LocalDate,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): BrigadeDayPhase {
    if (!brigade.isRotating) {
      return if (date.dayOfWeek.value in 1..5) BrigadeDayPhase.OFFICE_5_2 else BrigadeDayPhase.OFF
    }
    val deltaDays = ChronoUnit.DAYS.between(anchorDate, date)
    val index = Math.floorMod(deltaDays + (brigade.brigadeNumber - 1).toLong(), 4L).toInt()
    return when (index) {
      0 -> BrigadeDayPhase.DAY
      1 -> BrigadeDayPhase.NIGHT
      2 -> BrigadeDayPhase.RECOVERY
      else -> BrigadeDayPhase.OFF
    }
  }

  /**
   * Returns the rotating brigade scheduled for DAY or NIGHT on [date].
   */
  fun activeBrigadeForSlot(
    date: LocalDate,
    isNight: Boolean,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): ShiftBrigade {
    val target = if (isNight) BrigadeDayPhase.NIGHT else BrigadeDayPhase.DAY
    return ShiftBrigade.rotatingBrigades.firstOrNull { resolveBrigadePhase(it, date, anchorDate) == target }
      ?: if (isNight) ShiftBrigade.BRIGADE_2 else ShiftBrigade.BRIGADE_1
  }

  fun resolveDayScheduleSummary(
    date: LocalDate,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): Map<ShiftBrigade, BrigadeDayPhase> =
    ShiftBrigade.entries.associateWith { resolveBrigadePhase(it, date, anchorDate) }

  fun resolveEmployeeShift(
    employee: EmployeeEntity,
    timesheets: List<TimesheetEntryEntity>,
    dateIso: String,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): ResolvedEmployeeShift {
    val entry =
      timesheets.firstOrNull {
        it.employeeId == employee.id && it.dateIso == dateIso && it.actualHours > 0.0
      }
    val brigade = ShiftBrigade.fromCode(employee.shiftType)
    val date = parseIsoDate(dateIso)
    val defaultPhase = resolveBrigadePhase(brigade, date, anchorDate)
    if (entry != null) {
      val lbl = entry.shiftLabel.ifBlank { defaultPhase.shortCode }
      val phase = phaseFromLabel(lbl, defaultPhase)
      return ResolvedEmployeeShift(
        shiftLabel = lbl,
        fromTimesheet = true,
        plannedOrActualHours = entry.actualHours,
        phase = phase,
      )
    }
    return ResolvedEmployeeShift(
      shiftLabel = defaultPhase.shortCode,
      fromTimesheet = false,
      plannedOrActualHours = 0.0,
      phase = defaultPhase,
    )
  }

  private fun phaseFromLabel(label: String, fallback: BrigadeDayPhase): BrigadeDayPhase {
    val upper = label.trim().uppercase()
    return when {
      upper.startsWith("Н") || upper.contains("NIGHT") || upper.contains("НОЧ") || upper.contains("НІЧ") -> BrigadeDayPhase.NIGHT
      upper.startsWith("ОТС") || upper.contains("ВІДС") || upper.contains("REC") -> BrigadeDayPhase.RECOVERY
      upper.startsWith("ВЫХ") || upper.startsWith("ВИХ") || upper.contains("OFF") -> BrigadeDayPhase.OFF
      upper.contains("5/2") -> BrigadeDayPhase.OFFICE_5_2
      upper.startsWith("Д") || upper.contains("DAY") || upper.contains("ДЕН") || upper.contains("ДНЕВ") || upper.contains("2/2") -> BrigadeDayPhase.DAY
      else -> fallback
    }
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
    val defaults = listOf("Д12", "Н12", "5/2", "ОТС", "ВЫХ")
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

  /**
   * Resolves which workshop shift brigade is active right now based on local wall-clock time.
   * Day shift: 08:00–19:59 (plus 5th shift 5/2 on weekdays 08:00–16:59).
   * Night shift: 20:00–07:59 (attributes 00:00–07:59 to the shift date started the previous evening).
   */
  fun resolveCurrentWorkshopShift(
    nowMillis: Long,
    lang: AppLanguage = AppLanguage.RU,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): CurrentWorkshopShift {
    val zdt = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
    val hour = zdt.hour
    val today = zdt.toLocalDate()
    val isNight = hour >= 20 || hour < 8
    val isWeekday = zdt.dayOfWeek.value in 1..5
    val shiftDate = if (hour < 8) today.minusDays(1) else today
    val todayIso = today.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val shiftDateIso = shiftDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
    val activeBrigade = activeBrigadeForSlot(shiftDate, isNight, anchorDate)
    val shortCode = if (isNight) "Н12" else "Д12"
    val hoursLabel = if (isNight) "20:00–08:00" else "08:00–20:00"
    val hoursCompact = if (isNight) "20–08" else "08–20"
    val shiftName =
      when {
        isNight && lang == AppLanguage.UK -> "Нічна"
        isNight -> "Ночная"
        lang == AppLanguage.UK -> "Денна"
        else -> "Дневная"
      }
    return CurrentWorkshopShift(
      brigade = activeBrigade,
      shortCode = shortCode,
      shiftName = shiftName,
      hoursLabel = hoursLabel,
      hoursCompact = hoursCompact,
      todayIso = todayIso,
      shiftDateIso = shiftDateIso,
      isNight = isNight,
      isWeekdayOfficeHours = isWeekday && hour in 8..16,
    )
  }

  /**
   * Returns true if the given active employee is expected on the currently running shift.
   * Uses explicit today/active-shift timesheet entry when present; otherwise uses the 4-brigade cycle.
   */
  fun isEmployeeOnShift(
    employee: EmployeeEntity,
    timesheets: List<TimesheetEntryEntity>,
    currentShift: CurrentWorkshopShift,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): Boolean {
    if (!employee.isActive) return false
    val relevantDates =
      if (currentShift.isNight) setOf(currentShift.shiftDateIso, currentShift.todayIso)
      else setOf(currentShift.todayIso)
    val entry =
      timesheets.firstOrNull {
        it.employeeId == employee.id && it.dateIso in relevantDates && it.actualHours > 0.0
      }
    if (entry != null) {
      val lbl = entry.shiftLabel.trim().uppercase()
      return if (currentShift.isNight) {
        lbl.startsWith("Н") || lbl.contains("NIGHT") || lbl.contains("НОЧ") || lbl.contains("НІЧ")
      } else {
        lbl.startsWith("Д") || lbl.contains("DAY") || lbl.contains("5/2") || lbl.contains("2/2") ||
          lbl.contains("ДЕН") || lbl.contains("ДНЕВ")
      }
    }
    val brigade = ShiftBrigade.fromCode(employee.shiftType)
    val shiftDate = parseIsoDate(currentShift.shiftDateIso)
    val phase = resolveBrigadePhase(brigade, shiftDate, anchorDate)
    return if (currentShift.isNight) {
      phase == BrigadeDayPhase.NIGHT
    } else {
      when (phase) {
        BrigadeDayPhase.DAY -> true
        BrigadeDayPhase.OFFICE_5_2 -> currentShift.isWeekdayOfficeHours
        BrigadeDayPhase.NIGHT, BrigadeDayPhase.RECOVERY, BrigadeDayPhase.OFF -> false
      }
    }
  }

  fun employeesOnShift(
    employees: List<EmployeeEntity>,
    timesheets: List<TimesheetEntryEntity>,
    currentShift: CurrentWorkshopShift,
    anchorDate: LocalDate = DEFAULT_CYCLE_ANCHOR,
  ): List<EmployeeEntity> =
    employees.filter { isEmployeeOnShift(it, timesheets, currentShift, anchorDate) }

  /**
   * Distributes employees across the 4 rotating brigades (2 operators, 1 QC, 1 setter per brigade)
   * and the 5th 5/2 shift (Admin, Storekeeper, Accountant).
   *
   * When [forceRebalance] is false, employees already assigned to an appropriate canonical shift
   * keep their shift while legacy/unassigned staff are placed into the least-loaded brigade for their role.
   * When [forceRebalance] is true, all staff are balanced evenly across brigades 1..4 and 5/2.
   */
  fun computeBalancedBrigadeAssignments(
    employees: List<EmployeeEntity>,
    forceRebalance: Boolean = false,
    nowMillis: Long = System.currentTimeMillis(),
  ): List<EmployeeEntity> {
    if (employees.isEmpty()) return emptyList()

    val rotatingCountsByBrigade = ShiftBrigade.rotatingBrigades.associateWith { 0 }.toMutableMap()
    val roleCountsByBrigade =
      ShiftBrigade.rotatingBrigades.associateWith { mutableMapOf<com.example.data.UserRole, Int>() }

    fun recordAssignment(brigade: ShiftBrigade, role: com.example.data.UserRole) {
      if (!brigade.isRotating) return
      rotatingCountsByBrigade[brigade] = (rotatingCountsByBrigade[brigade] ?: 0) + 1
      val roleMap = roleCountsByBrigade[brigade] ?: return
      roleMap[role] = (roleMap[role] ?: 0) + 1
    }

    val fixed = mutableMapOf<String, ShiftBrigade>()
    val toPlace = mutableListOf<EmployeeEntity>()

    employees.forEach { emp ->
      val isOfficeRole =
        emp.roleEnum == com.example.data.UserRole.ADMIN ||
          emp.roleEnum == com.example.data.UserRole.STOREKEEPER ||
          emp.roleEnum == com.example.data.UserRole.ACCOUNTANT
      if (isOfficeRole) {
        fixed[emp.id] = ShiftBrigade.SHIFT_5_2
      } else if (!forceRebalance && ShiftBrigade.isCanonicalCode(emp.shiftType)) {
        val current = ShiftBrigade.fromCode(emp.shiftType)
        if (current.isRotating) {
          fixed[emp.id] = current
          recordAssignment(current, emp.roleEnum)
        } else {
          toPlace += emp
        }
      } else {
        toPlace += emp
      }
    }

    // Place remaining shop-floor staff (preferring keeping existing rotating brigade first when rebalancing)
    val sortedToPlace =
      toPlace.sortedWith(
        compareBy<EmployeeEntity>({ it.roleEnum.ordinal }, {
          val cur = ShiftBrigade.fromCode(it.shiftType)
          if (ShiftBrigade.isCanonicalCode(it.shiftType) && cur.isRotating) cur.brigadeNumber else 99
        }, { it.fullName })
      )

    sortedToPlace.forEach { emp ->
      val chosen =
        ShiftBrigade.rotatingBrigades.minWith(
          compareBy<ShiftBrigade>(
            { roleCountsByBrigade[it]?.get(emp.roleEnum) ?: 0 },
            { rotatingCountsByBrigade[it] ?: 0 },
            {
              val cur = ShiftBrigade.fromCode(emp.shiftType)
              if (ShiftBrigade.isCanonicalCode(emp.shiftType) && cur == it) 0 else 1
            },
            { it.brigadeNumber },
          )
        )
      fixed[emp.id] = chosen
      recordAssignment(chosen, emp.roleEnum)
    }

    return employees.mapNotNull { emp ->
      val target = fixed[emp.id] ?: return@mapNotNull null
      if (emp.shiftType != target.code) {
        emp.copy(shiftType = target.code, updatedAt = nowMillis)
      } else {
        null
      }
    }
  }
}

data class CurrentWorkshopShift(
  val brigade: ShiftBrigade,
  val shortCode: String,
  val shiftName: String,
  val hoursLabel: String,
  val hoursCompact: String,
  val todayIso: String,
  val shiftDateIso: String,
  val isNight: Boolean,
  val isWeekdayOfficeHours: Boolean,
) {
  fun headerLabel(lang: AppLanguage): String {
    val prefix = if (lang == AppLanguage.UK) "Зм." else "См."
    return "$prefix${brigade.brigadeNumber} · $shortCode · $hoursCompact"
  }

  fun bannerLabel(): String {
    val prefix = "Смена ${brigade.brigadeNumber}"
    val officeSuffix = if (isWeekdayOfficeHours) " + 5/2" else ""
    return "$prefix · $shiftName $shortCode ($hoursCompact)$officeSuffix"
  }
}
