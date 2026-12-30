package com.example.domain

import com.example.data.AppLanguage
import com.example.data.AuditLogEntity
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.MachineEntity
import com.example.data.MaintenanceTaskEntity
import com.example.data.MovementType
import com.example.data.ProductionOrderEntity
import com.example.data.RegistrationRequestEntity
import com.example.data.RequestStatus
import com.example.data.ShiftChecklistEntity
import com.example.data.ShiftHandoverEntity
import com.example.data.ShiftTemplateEntity
import com.example.data.SosAlertEntity
import com.example.data.TimesheetEntryEntity
import com.example.data.UserRole
import com.example.data.WorkshopConfig
import com.example.data.localizedLabel
import com.example.security.PinSecurity
import com.example.sync.WorkshopSnapshot
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class PayrollSummary(
  val employeeId: String,
  val employeeName: String,
  val hourlyRate: Double,
  val shiftsCount: Int,
  val totalHours: Double,
  val regularHours: Double,
  val overtimeHours: Double,
  val nightHours: Double,
  val basePay: Double,
  val overtimePay: Double,
  val nightBonusPay: Double,
  val manualBonuses: Double,
  val manualPenalties: Double,
  val totalPay: Double,
)

object PayrollCalculator {
  fun dayPay(
    entry: TimesheetEntryEntity,
    hourlyRate: Double,
    overtimeMultiplier: Double = 1.5,
    nightBonusPct: Int = 20,
  ): Double {
    val regularHours = (entry.actualHours - entry.overtimeHours).coerceAtLeast(0.0)
    val base = regularHours * hourlyRate * entry.multiplier
    val overtime = entry.overtimeHours.coerceAtLeast(0.0) * hourlyRate * overtimeMultiplier
    val night = entry.nightHours.coerceAtLeast(0.0) * hourlyRate * (nightBonusPct / 100.0)
    return (base + overtime + night + entry.bonusAmount - entry.penaltyAmount).coerceAtLeast(0.0)
  }

  fun calculateMonthly(
    employee: EmployeeEntity,
    entries: List<TimesheetEntryEntity>,
    config: WorkshopConfig,
  ): PayrollSummary {
    val activeEntries = entries.filter { it.actualHours > 0.0 || it.bonusAmount != 0.0 || it.penaltyAmount != 0.0 }
    val totalHours = activeEntries.sumOf { it.actualHours }
    val overtimeHours = activeEntries.sumOf { it.overtimeHours }
    val regularHours = (totalHours - overtimeHours).coerceAtLeast(0.0)
    val nightHours = activeEntries.sumOf { it.nightHours }
    val basePay = activeEntries.sumOf { (it.actualHours - it.overtimeHours).coerceAtLeast(0.0) * employee.hourlyRate * it.multiplier }
    val overtimePay = overtimeHours * employee.hourlyRate * config.overtimeMultiplier
    val nightBonusPay = nightHours * employee.hourlyRate * (config.nightShiftBonusPct / 100.0)
    val manualBonuses = activeEntries.sumOf { it.bonusAmount }
    val manualPenalties = activeEntries.sumOf { it.penaltyAmount }
    val total = (basePay + overtimePay + nightBonusPay + manualBonuses - manualPenalties).coerceAtLeast(0.0)
    return PayrollSummary(
      employeeId = employee.id,
      employeeName = employee.fullName,
      hourlyRate = employee.hourlyRate,
      shiftsCount = activeEntries.count { it.actualHours > 0.0 },
      totalHours = totalHours,
      regularHours = regularHours,
      overtimeHours = overtimeHours,
      nightHours = nightHours,
      basePay = basePay,
      overtimePay = overtimePay,
      nightBonusPay = nightBonusPay,
      manualBonuses = manualBonuses,
      manualPenalties = manualPenalties,
      totalPay = total,
    )
  }

  /**
   * Aggregates monthly payroll accruals grouped by [ShiftBrigade], separating
   * operators ([UserRole.OPERATOR]), setters ([UserRole.SETTER]), and other roles.
   */
  fun calculateByBrigade(
    employees: List<EmployeeEntity>,
    entries: List<TimesheetEntryEntity>,
    monthPrefix: String,
    config: WorkshopConfig,
  ): List<BrigadePayrollBreakdown> {
    val entriesByEmp =
      entries
        .filter { it.dateIso.startsWith(monthPrefix) }
        .groupBy { it.employeeId }

    return ShiftBrigade.entries.map { brigade ->
      val brigadeEmployees = employees.filter { ShiftBrigade.fromCode(it.shiftType) == brigade }
      var operatorPay = 0.0
      var setterPay = 0.0
      var otherPay = 0.0
      var operatorHours = 0.0
      var setterHours = 0.0
      var totalHours = 0.0
      var operatorCount = 0
      var setterCount = 0
      var shiftCount = 0

      for (emp in brigadeEmployees) {
        val empEntries = entriesByEmp[emp.id].orEmpty()
        val summary = calculateMonthly(emp, empEntries, config)
        totalHours += summary.totalHours
        shiftCount += summary.shiftsCount
        when (emp.roleEnum) {
          UserRole.OPERATOR -> {
            operatorCount++
            operatorPay += summary.totalPay
            operatorHours += summary.totalHours
          }
          UserRole.SETTER -> {
            setterCount++
            setterPay += summary.totalPay
            setterHours += summary.totalHours
          }
          else -> {
            otherPay += summary.totalPay
          }
        }
      }

      BrigadePayrollBreakdown(
        brigade = brigade,
        operatorPay = operatorPay,
        setterPay = setterPay,
        otherPay = otherPay,
        totalPay = operatorPay + setterPay + otherPay,
        operatorHours = operatorHours,
        setterHours = setterHours,
        totalHours = totalHours,
        operatorCount = operatorCount,
        setterCount = setterCount,
        shiftCount = shiftCount,
      )
    }
  }

  /**
   * Calculates detailed earnings breakdown for [UserRole.OPERATOR] and [UserRole.SETTER]
   * across the 4 production shifts ([ShiftBrigade.rotatingBrigades]) within an inclusive
   * ISO date window [startDateIso]..[endDateIso].
   */
  fun calculateFourShiftPayrollByDateRange(
    employees: List<EmployeeEntity>,
    entries: List<TimesheetEntryEntity>,
    startDateIso: String,
    endDateIso: String,
    config: WorkshopConfig,
  ): FourShiftPayrollReport {
    val fromIso = minOf(startDateIso, endDateIso)
    val toIso = maxOf(startDateIso, endDateIso)
    val entriesByEmp =
      entries
        .filter { it.dateIso in fromIso..toIso }
        .groupBy { it.employeeId }

    val rows =
      ShiftBrigade.rotatingBrigades.map { brigade ->
        val shiftStaff =
          employees.filter { emp ->
            ShiftBrigade.fromCode(emp.shiftType) == brigade &&
              (emp.roleEnum == UserRole.OPERATOR || emp.roleEnum == UserRole.SETTER)
          }

        var opCount = 0
        var opShifts = 0
        var opHours = 0.0
        var opOtHours = 0.0
        var opNightHours = 0.0
        var opBase = 0.0
        var opNight = 0.0
        var opOtBonus = 0.0
        var opTotal = 0.0

        var setCount = 0
        var setShifts = 0
        var setHours = 0.0
        var setOtHours = 0.0
        var setNightHours = 0.0
        var setBase = 0.0
        var setNight = 0.0
        var setOtBonus = 0.0
        var setTotal = 0.0

        val empItems = mutableListOf<EmployeeShiftPayrollItem>()

        for (emp in shiftStaff) {
          val summary = calculateMonthly(emp, entriesByEmp[emp.id].orEmpty(), config)
          empItems += EmployeeShiftPayrollItem(emp, summary)
          val extraPay = (summary.overtimePay + summary.manualBonuses - summary.manualPenalties).coerceAtLeast(0.0)
          when (emp.roleEnum) {
            UserRole.OPERATOR -> {
              opCount++
              opShifts += summary.shiftsCount
              opHours += summary.totalHours
              opOtHours += summary.overtimeHours
              opNightHours += summary.nightHours
              opBase += summary.basePay
              opNight += summary.nightBonusPay
              opOtBonus += extraPay
              opTotal += summary.totalPay
            }
            UserRole.SETTER -> {
              setCount++
              setShifts += summary.shiftsCount
              setHours += summary.totalHours
              setOtHours += summary.overtimeHours
              setNightHours += summary.nightHours
              setBase += summary.basePay
              setNight += summary.nightBonusPay
              setOtBonus += extraPay
              setTotal += summary.totalPay
            }
            else -> Unit
          }
        }

        FourShiftPayrollRow(
          brigade = brigade,
          operatorCount = opCount,
          operatorShiftCount = opShifts,
          operatorHours = opHours,
          operatorOvertimeHours = opOtHours,
          operatorNightHours = opNightHours,
          operatorBasePay = opBase,
          operatorNightPay = opNight,
          operatorOvertimeAndBonusPay = opOtBonus,
          operatorTotalPay = opTotal,
          setterCount = setCount,
          setterShiftCount = setShifts,
          setterHours = setHours,
          setterOvertimeHours = setOtHours,
          setterNightHours = setNightHours,
          setterBasePay = setBase,
          setterNightPay = setNight,
          setterOvertimeAndBonusPay = setOtBonus,
          setterTotalPay = setTotal,
          employeeItems = empItems.sortedWith(compareByDescending<EmployeeShiftPayrollItem> { it.summary.totalPay }.thenBy { it.employee.roleEnum.ordinal }),
        )
      }

    return FourShiftPayrollReport(
      startDateIso = fromIso,
      endDateIso = toIso,
      rows = rows,
    )
  }
}

data class BrigadePayrollBreakdown(
  val brigade: ShiftBrigade,
  val operatorPay: Double,
  val setterPay: Double,
  val otherPay: Double,
  val totalPay: Double,
  val operatorHours: Double,
  val setterHours: Double,
  val totalHours: Double,
  val operatorCount: Int,
  val setterCount: Int,
  val shiftCount: Int,
) {
  val operatorAndSetterPay: Double get() = operatorPay + setterPay
}

data class EmployeeShiftPayrollItem(
  val employee: EmployeeEntity,
  val summary: PayrollSummary,
)

data class FourShiftPayrollRow(
  val brigade: ShiftBrigade,
  val operatorCount: Int,
  val operatorShiftCount: Int,
  val operatorHours: Double,
  val operatorOvertimeHours: Double,
  val operatorNightHours: Double,
  val operatorBasePay: Double,
  val operatorNightPay: Double,
  val operatorOvertimeAndBonusPay: Double,
  val operatorTotalPay: Double,
  val setterCount: Int,
  val setterShiftCount: Int,
  val setterHours: Double,
  val setterOvertimeHours: Double,
  val setterNightHours: Double,
  val setterBasePay: Double,
  val setterNightPay: Double,
  val setterOvertimeAndBonusPay: Double,
  val setterTotalPay: Double,
  val employeeItems: List<EmployeeShiftPayrollItem>,
) {
  val totalPay: Double get() = operatorTotalPay + setterTotalPay
  val totalHours: Double get() = operatorHours + setterHours
  val totalShifts: Int get() = operatorShiftCount + setterShiftCount
  val totalExtraPay: Double get() = operatorNightPay + operatorOvertimeAndBonusPay + setterNightPay + setterOvertimeAndBonusPay
}

data class FourShiftPayrollReport(
  val startDateIso: String,
  val endDateIso: String,
  val rows: List<FourShiftPayrollRow>,
) {
  val totalOperatorPay: Double get() = rows.sumOf { it.operatorTotalPay }
  val totalSetterPay: Double get() = rows.sumOf { it.setterTotalPay }
  val totalPay: Double get() = rows.sumOf { it.totalPay }
  val totalOperatorHours: Double get() = rows.sumOf { it.operatorHours }
  val totalSetterHours: Double get() = rows.sumOf { it.setterHours }
  val totalHours: Double get() = totalOperatorHours + totalSetterHours
  val totalOvertimeAndNightPay: Double get() = rows.sumOf { it.totalExtraPay }
}

object CsvExporter {
  fun buildTimesheetCsv(
    monthIso: String,
    employees: List<EmployeeEntity>,
    entries: List<TimesheetEntryEntity>,
    config: WorkshopConfig,
  ): String {
    val sb = StringBuilder()
    sb.appendLine("Співробітник;Роль;Ставка ₴/год;Дата;Зміна;Години;Понаднорм.;Нічні;Премія ₴;Утримання ₴;Нараховано ₴;Коментар")
    val empMap = employees.associateBy { it.id }
    val filtered = entries.filter { it.dateIso.startsWith(monthIso) }.sortedWith(compareBy({ it.employeeId }, { it.dateIso }))
    for (e in filtered) {
      val emp = empMap[e.employeeId] ?: continue
      val pay = PayrollCalculator.dayPay(e, emp.hourlyRate, config.overtimeMultiplier, config.nightShiftBonusPct)
      val row =
        listOf(
          PinSecurity.sanitizeCsvCell(emp.fullName),
          PinSecurity.sanitizeCsvCell(emp.roleEnum.labelRu),
          "%.0f".format(emp.hourlyRate),
          PinSecurity.sanitizeCsvCell(e.dateIso),
          PinSecurity.sanitizeCsvCell(e.shiftLabel),
          "%.1f".format(e.actualHours),
          "%.1f".format(e.overtimeHours),
          "%.1f".format(e.nightHours),
          "%.0f".format(e.bonusAmount),
          "%.0f".format(e.penaltyAmount),
          "%.0f".format(pay),
          PinSecurity.sanitizeCsvCell(e.note),
        )
      sb.appendLine(row.joinToString(";"))
    }
    return sb.toString()
  }

  fun buildMachinesCsv(machines: List<MachineEntity>): String {
    val sb = StringBuilder()
    sb.appendLine("Код;Станок;Тип;Цех;Статус;Заказ;План;Готово;Брак;Остаток прутка мм;Деталей с прутка")
    for (m in machines) {
      val row =
        listOf(
          PinSecurity.sanitizeCsvCell(m.code),
          PinSecurity.sanitizeCsvCell(m.name),
          PinSecurity.sanitizeCsvCell(m.machineType),
          PinSecurity.sanitizeCsvCell(m.workshop),
          PinSecurity.sanitizeCsvCell(m.statusEnum.labelRu),
          PinSecurity.sanitizeCsvCell(m.currentOrder),
          m.targetQty.toString(),
          m.completedQty.toString(),
          m.scrapQty.toString(),
          "%.0f".format(m.barRemainingMm),
          m.barPartsRemaining.toString(),
        )
      sb.appendLine(row.joinToString(";"))
    }
    return sb.toString()
  }

  fun buildDefectsCsv(defects: List<DefectRecordEntity>): String {
    val sb = StringBuilder()
    sb.appendLine("Станок;Деталь;Кол-во;Причина;Оператор;Комментарий")
    for (d in defects) {
      val row =
        listOf(
          PinSecurity.sanitizeCsvCell(d.machineCode),
          PinSecurity.sanitizeCsvCell(d.partCode),
          d.qty.toString(),
          PinSecurity.sanitizeCsvCell(d.reason),
          PinSecurity.sanitizeCsvCell(d.operatorName),
          PinSecurity.sanitizeCsvCell(d.note),
        )
      sb.appendLine(row.joinToString(";"))
    }
    return sb.toString()
  }

  fun buildInventoryCsv(items: List<InventoryItemEntity>, lang: AppLanguage = AppLanguage.UK): String {
    val sb = StringBuilder()
    sb.appendLine(
      if (lang == AppLanguage.UK) {
        "Артикул;Найменування;Категорія;Марка;Ø мм;Довжина мм;Залишок;Мін. залишок;Од.;Стеллаж/місце;Статус"
      } else {
        "Артикул;Наименование;Категория;Марка;Ø мм;Длина мм;Остаток;Мин. остаток;Ед.;Стеллаж/место;Статус"
      }
    )
    for (item in items) {
      val status =
        when {
          item.isEmpty -> if (lang == AppLanguage.UK) "ПУСТО" else "ПУСТО"
          item.isLowStock -> if (lang == AppLanguage.UK) "МАЛО" else "МАЛО"
          else -> "OK"
        }
      val row =
        listOf(
          PinSecurity.sanitizeCsvCell(item.sku),
          PinSecurity.sanitizeCsvCell(item.name),
          PinSecurity.sanitizeCsvCell(item.categoryEnum.localizedLabel(lang)),
          PinSecurity.sanitizeCsvCell(item.materialGrade),
          if (item.diameterMm > 0.0) "%.1f".format(item.diameterMm) else "",
          if (item.unitLengthMm > 0.0) "%.0f".format(item.unitLengthMm) else "",
          InventoryCalculator.formatQty(item.quantity),
          InventoryCalculator.formatQty(item.minQuantity),
          PinSecurity.sanitizeCsvCell(item.unit),
          PinSecurity.sanitizeCsvCell(item.location),
          status,
        )
      sb.appendLine(row.joinToString(";"))
    }
    return sb.toString()
  }

  fun buildInventoryMovementsCsv(
    movements: List<InventoryMovementEntity>,
    lang: AppLanguage = AppLanguage.UK,
  ): String {
    val sb = StringBuilder()
    sb.appendLine(
      if (lang == AppLanguage.UK) {
        "Дата;Операція;Позиція;Зміна;Залишок після;Співробітник;Верстат;Коментар"
      } else {
        "Дата;Операция;Позиция;Изменение;Остаток после;Сотрудник;Станок;Комментарий"
      }
    )
    for (m in movements) {
      val row =
        listOf(
          PinSecurity.sanitizeCsvCell(FormatUtils.formatDateTime(m.createdAt)),
          PinSecurity.sanitizeCsvCell(m.typeEnum.localizedLabel(lang)),
          PinSecurity.sanitizeCsvCell(m.itemName),
          InventoryCalculator.formatQty(m.quantityDelta),
          InventoryCalculator.formatQty(m.balanceAfter),
          PinSecurity.sanitizeCsvCell(m.employeeName),
          PinSecurity.sanitizeCsvCell(m.machineCode),
          PinSecurity.sanitizeCsvCell(m.note),
        )
      sb.appendLine(row.joinToString(";"))
    }
    return sb.toString()
  }

  fun buildQualityCsv(
    inspections: List<com.example.data.QualityInspectionEntity>,
    lang: AppLanguage = AppLanguage.UK,
  ): String {
    val sb = StringBuilder()
    sb.appendLine(
      if (lang == AppLanguage.UK) {
        "Дата;Цех;Верстат;Деталь;Партія;Операція;Інструмент;Контролер;Вердикт;Коментар"
      } else {
        "Дата;Цех;Станок;Деталь;Партия;Операция;Инструмент;Контролер;Вердикт;Комментарий"
      }
    )
    for (q in inspections) {
      val row =
        listOf(
          PinSecurity.sanitizeCsvCell(FormatUtils.formatDateTime(q.createdAt)),
          PinSecurity.sanitizeCsvCell(q.workshop),
          PinSecurity.sanitizeCsvCell(q.machineCode),
          PinSecurity.sanitizeCsvCell(q.partCode),
          PinSecurity.sanitizeCsvCell(q.batchCode),
          PinSecurity.sanitizeCsvCell(q.operationName),
          PinSecurity.sanitizeCsvCell(q.toolRef),
          PinSecurity.sanitizeCsvCell(q.inspectorName),
          PinSecurity.sanitizeCsvCell(QualityToleranceEngine.verdictLabel(q.verdict, lang)),
          PinSecurity.sanitizeCsvCell(q.note),
        )
      sb.appendLine(row.joinToString(";"))
    }
    return sb.toString()
  }
}

/**
 * JSON serializer for full backups, server sync payloads, and employee registration files.
 * Note: Backups include hashed PINs only (never plaintext PINs).
 */
object BackupJsonCodec {
  const val FORMAT_VERSION = "2.4.0"

  fun createRegistrationFileJson(request: RegistrationRequestEntity): String {
    return JSONObject()
      .put("type", "cnc_employee_registration")
      .put("formatVersion", FORMAT_VERSION)
      .put("id", request.id)
      .put("fullName", request.fullName)
      .put("desiredRole", request.desiredRole)
      .put("telegramId", request.telegramId)
      .put("comment", request.comment)
      .put("createdAt", request.createdAt)
      .toString(2)
  }

  fun parseRegistrationFileJson(rawJson: String): RegistrationRequestEntity? {
    return runCatching {
        val obj = JSONObject(rawJson)
        val fullName = obj.optString("fullName").trim()
        if (fullName.isEmpty() || fullName.length > 120) return null
        val roleStr = obj.optString("desiredRole", UserRole.OPERATOR.name)
        val validRole = runCatching { UserRole.valueOf(roleStr) }.getOrDefault(UserRole.OPERATOR)
        val safeRole = if (validRole == UserRole.ADMIN) UserRole.OPERATOR else validRole
        RegistrationRequestEntity(
          id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
          fullName = fullName,
          desiredRole = safeRole.name,
          telegramId = obj.optString("telegramId").filter { it.isDigit() || it == '-' }.take(20),
          comment = obj.optString("comment").take(300),
          createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
          status = RequestStatus.PENDING.name,
          exportedPayloadJson = rawJson,
        )
      }
      .getOrNull()
  }

  fun snapshotToJson(snapshot: WorkshopSnapshot): JSONObject {
    return JSONObject()
      .put("app", "CNC Plus WPA")
      .put("version", FORMAT_VERSION)
      .put("exportedAt", System.currentTimeMillis())
      .put("machines", JSONArray().apply { snapshot.machines.forEach { put(machineToJson(it)) } })
      .put("downtimes", JSONArray().apply { snapshot.downtimes.forEach { put(downtimeToJson(it)) } })
      .put("defects", JSONArray().apply { snapshot.defects.forEach { put(defectToJson(it)) } })
      .put("sos", JSONArray().apply { snapshot.sosAlerts.forEach { put(sosToJson(it)) } })
      .put("employees", JSONArray().apply { snapshot.employees.forEach { put(employeeToJson(it)) } })
      .put("shiftTemplates", JSONArray().apply { snapshot.shiftTemplates.forEach { put(shiftToJson(it)) } })
      .put("timesheet", JSONArray().apply { snapshot.timesheets.forEach { put(timesheetToJson(it)) } })
      .put("registrations", JSONArray().apply { snapshot.registrations.forEach { put(regToJson(it)) } })
      .put("audit", JSONArray().apply { snapshot.auditLogs.forEach { put(auditToJson(it)) } })
      .put("productionOrders", JSONArray().apply { snapshot.productionOrders.forEach { put(orderToJson(it)) } })
      .put("shiftHandovers", JSONArray().apply { snapshot.shiftHandovers.forEach { put(handoverToJson(it)) } })
      .put("inventoryItems", JSONArray().apply { snapshot.inventoryItems.forEach { put(inventoryItemToJson(it)) } })
      .put("inventoryMovements", JSONArray().apply { snapshot.inventoryMovements.forEach { put(movementToJson(it)) } })
      .put("shiftChecklists", JSONArray().apply { snapshot.shiftChecklists.forEach { put(checklistToJson(it)) } })
      .put("qualityInspections", JSONArray().apply { snapshot.qualityInspections.forEach { put(qualityToJson(it)) } })
      .put("maintenanceTasks", JSONArray().apply { snapshot.maintenanceTasks.forEach { put(maintenanceToJson(it)) } })
      .put("techCards", JSONArray().apply { snapshot.techCards.forEach { put(techCardToJson(it)) } })
  }

  fun jsonToSnapshot(root: JSONObject): WorkshopSnapshot {
    val machines = parseArray(root.optJSONArray("machines")) { jsonToMachine(it) }
    val downtimes = parseArray(root.optJSONArray("downtimes")) { jsonToDowntime(it) }
    val defects = parseArray(root.optJSONArray("defects")) { jsonToDefect(it) }
    val sos = parseArray(root.optJSONArray("sos")) { jsonToSos(it) }
    val employees = parseArray(root.optJSONArray("employees")) { jsonToEmployee(it) }
    val shifts = parseArray(root.optJSONArray("shiftTemplates")) { jsonToShift(it) }
    val timesheets = parseArray(root.optJSONArray("timesheet")) { jsonToTimesheet(it) }
    val regs = parseArray(root.optJSONArray("registrations")) { jsonToReg(it) }
    val audits = parseArray(root.optJSONArray("audit")) { jsonToAudit(it) }
    val orders = parseArray(root.optJSONArray("productionOrders")) { jsonToOrder(it) }
    val handovers = parseArray(root.optJSONArray("shiftHandovers")) { jsonToHandover(it) }
    val invItems = parseArray(root.optJSONArray("inventoryItems")) { jsonToInventoryItem(it) }
    val invMovements = parseArray(root.optJSONArray("inventoryMovements")) { jsonToMovement(it) }
    val checklists = parseArray(root.optJSONArray("shiftChecklists")) { jsonToChecklist(it) }
    val quality = parseArray(root.optJSONArray("qualityInspections")) { jsonToQuality(it) }
    val maintenance = parseArray(root.optJSONArray("maintenanceTasks")) { jsonToMaintenance(it) }
    val techCards = parseArray(root.optJSONArray("techCards")) { jsonToTechCard(it) }
    return WorkshopSnapshot(
      machines = machines,
      downtimes = downtimes,
      defects = defects,
      sosAlerts = sos,
      employees = employees,
      shiftTemplates = shifts,
      timesheets = timesheets,
      registrations = regs,
      auditLogs = audits,
      productionOrders = orders,
      shiftHandovers = handovers,
      inventoryItems = invItems,
      inventoryMovements = invMovements,
      shiftChecklists = checklists,
      qualityInspections = quality,
      maintenanceTasks = maintenance,
      techCards = techCards,
    )
  }

  private fun <T> parseArray(arr: JSONArray?, mapper: (JSONObject) -> T?): List<T> {
    if (arr == null) return emptyList()
    val out = mutableListOf<T>()
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      mapper(obj)?.let { out += it }
    }
    return out
  }

  private fun machineToJson(m: MachineEntity) =
    JSONObject()
      .put("id", m.id)
      .put("code", m.code)
      .put("name", m.name)
      .put("machineType", m.machineType)
      .put("workshop", m.workshop)
      .put("status", m.status)
      .put("assignedOperatorId", m.assignedOperatorId ?: JSONObject.NULL)
      .put("currentOrder", m.currentOrder)
      .put("targetQty", m.targetQty)
      .put("completedQty", m.completedQty)
      .put("scrapQty", m.scrapQty)
      .put("cycleTimeSec", m.cycleTimeSec)
      .put("seriesStartMillis", m.seriesStartMillis)
      .put("elapsedRunMillis", m.elapsedRunMillis)
      .put("lastTickMillis", m.lastTickMillis)
      .put("currentDowntimeReasonCode", m.currentDowntimeReasonCode ?: JSONObject.NULL)
      .put("barStockEnabled", m.barStockEnabled)
      .put("barLengthMm", m.barLengthMm)
      .put("partLengthMm", m.partLengthMm)
      .put("cutoffMm", m.cutoffMm)
      .put("barRemainingMm", m.barRemainingMm)
      .put("barTotalCount", m.barTotalCount)
      .put("autoPauseOnLowBar", m.autoPauseOnLowBar)
      .put("barMaterialItemId", m.barMaterialItemId ?: JSONObject.NULL)
      .put("programNumber", m.programNumber)
      .put("setupNotes", m.setupNotes)
      .put("drawingPhotoPath", m.drawingPhotoPath)
      .put("setupTargetMin", m.setupTargetMin)
      .put("setupElapsedMillis", m.setupElapsedMillis)
      .put("setupStartedAtMillis", m.setupStartedAtMillis)
      .put("baseMotoHours", m.baseMotoHours)
      .put("updatedAt", m.updatedAt)
      .put("updatedByDeviceId", m.updatedByDeviceId)
      .put("version", m.version)

  private fun jsonToMachine(o: JSONObject): MachineEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return MachineEntity(
      id = id,
      code = o.optString("code", id),
      name = o.optString("name", id),
      machineType = o.optString("machineType", "Токарный"),
      workshop = o.optString("workshop", "Цех №1").ifBlank { "Цех №1" },
      status = o.optString("status", "IDLE"),
      assignedOperatorId = if (o.isNull("assignedOperatorId")) null else o.optString("assignedOperatorId"),
      currentOrder = o.optString("currentOrder"),
      targetQty = o.optInt("targetQty", 0),
      completedQty = o.optInt("completedQty", 0),
      scrapQty = o.optInt("scrapQty", 0),
      cycleTimeSec = o.optInt("cycleTimeSec", 60),
      seriesStartMillis = o.optLong("seriesStartMillis", 0L),
      elapsedRunMillis = o.optLong("elapsedRunMillis", 0L),
      lastTickMillis = o.optLong("lastTickMillis", 0L),
      currentDowntimeReasonCode = if (o.isNull("currentDowntimeReasonCode")) null else o.optInt("currentDowntimeReasonCode"),
      barStockEnabled = o.optBoolean("barStockEnabled", false),
      barLengthMm = o.optDouble("barLengthMm", 0.0),
      partLengthMm = o.optDouble("partLengthMm", 0.0),
      cutoffMm = o.optDouble("cutoffMm", 0.0),
      barRemainingMm = o.optDouble("barRemainingMm", 0.0),
      barTotalCount = o.optInt("barTotalCount", 0),
      autoPauseOnLowBar = o.optBoolean("autoPauseOnLowBar", true),
      barMaterialItemId = if (o.isNull("barMaterialItemId")) null else o.optString("barMaterialItemId").ifBlank { null },
      programNumber = o.optString("programNumber", ""),
      setupNotes = o.optString("setupNotes", ""),
      drawingPhotoPath = o.optString("drawingPhotoPath", ""),
      setupTargetMin = o.optInt("setupTargetMin", 30),
      setupElapsedMillis = o.optLong("setupElapsedMillis", 0L),
      setupStartedAtMillis = o.optLong("setupStartedAtMillis", 0L),
      baseMotoHours = o.optDouble("baseMotoHours", 0.0),
      updatedAt = o.optLong("updatedAt", 0L),
      updatedByDeviceId = o.optString("updatedByDeviceId"),
      version = o.optLong("version", 1L),
    )
  }

  private fun downtimeToJson(d: DowntimeEventEntity) =
    JSONObject()
      .put("id", d.id)
      .put("machineId", d.machineId)
      .put("machineCode", d.machineCode)
      .put("reasonCode", d.reasonCode)
      .put("reasonLabel", d.reasonLabel)
      .put("note", d.note)
      .put("startedAt", d.startedAt)
      .put("endedAt", d.endedAt ?: JSONObject.NULL)
      .put("durationSec", d.durationSec)
      .put("operatorId", d.operatorId ?: JSONObject.NULL)
      .put("operatorName", d.operatorName)

  private fun jsonToDowntime(o: JSONObject): DowntimeEventEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return DowntimeEventEntity(
      id = id,
      machineId = o.optString("machineId"),
      machineCode = o.optString("machineCode"),
      reasonCode = o.optInt("reasonCode", 11),
      reasonLabel = o.optString("reasonLabel"),
      note = o.optString("note"),
      startedAt = o.optLong("startedAt", 0L),
      endedAt = if (o.isNull("endedAt")) null else o.optLong("endedAt"),
      durationSec = o.optLong("durationSec", 0L),
      operatorId = if (o.isNull("operatorId")) null else o.optString("operatorId"),
      operatorName = o.optString("operatorName"),
      synced = true,
    )
  }

  private fun defectToJson(d: DefectRecordEntity) =
    JSONObject()
      .put("id", d.id)
      .put("machineId", d.machineId)
      .put("machineCode", d.machineCode)
      .put("partCode", d.partCode)
      .put("qty", d.qty)
      .put("reason", d.reason)
      .put("note", d.note)
      .put("operatorId", d.operatorId ?: JSONObject.NULL)
      .put("operatorName", d.operatorName)
      .put("operationName", d.operationName)
      .put("toolRef", d.toolRef)
      .put("photoPath", d.photoPath)
      .put("createdAt", d.createdAt)

  private fun jsonToDefect(o: JSONObject): DefectRecordEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return DefectRecordEntity(
      id = id,
      machineId = o.optString("machineId"),
      machineCode = o.optString("machineCode"),
      partCode = o.optString("partCode"),
      qty = o.optInt("qty", 1),
      reason = o.optString("reason"),
      note = o.optString("note"),
      operatorId = if (o.isNull("operatorId")) null else o.optString("operatorId"),
      operatorName = o.optString("operatorName"),
      operationName = o.optString("operationName"),
      toolRef = o.optString("toolRef"),
      photoPath = o.optString("photoPath"),
      createdAt = o.optLong("createdAt", 0L),
      synced = true,
    )
  }

  private fun sosToJson(s: SosAlertEntity) =
    JSONObject()
      .put("id", s.id)
      .put("machineId", s.machineId)
      .put("machineName", s.machineName)
      .put("category", s.category)
      .put("message", s.message)
      .put("requestedByEmployeeId", s.requestedByEmployeeId)
      .put("requestedByName", s.requestedByName)
      .put("createdAt", s.createdAt)
      .put("acceptedByEmployeeId", s.acceptedByEmployeeId ?: JSONObject.NULL)
      .put("acceptedByName", s.acceptedByName ?: JSONObject.NULL)
      .put("acceptedAt", s.acceptedAt ?: JSONObject.NULL)
      .put("responseTimeSec", s.responseTimeSec ?: JSONObject.NULL)
      .put("resolvedAt", s.resolvedAt ?: JSONObject.NULL)
      .put("status", s.status)

  private fun jsonToSos(o: JSONObject): SosAlertEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return SosAlertEntity(
      id = id,
      machineId = o.optString("machineId"),
      machineName = o.optString("machineName"),
      category = o.optString("category", "SETTER"),
      message = o.optString("message"),
      requestedByEmployeeId = o.optString("requestedByEmployeeId"),
      requestedByName = o.optString("requestedByName"),
      createdAt = o.optLong("createdAt", 0L),
      acceptedByEmployeeId = if (o.isNull("acceptedByEmployeeId")) null else o.optString("acceptedByEmployeeId"),
      acceptedByName = if (o.isNull("acceptedByName")) null else o.optString("acceptedByName"),
      acceptedAt = if (o.isNull("acceptedAt")) null else o.optLong("acceptedAt"),
      responseTimeSec = if (o.isNull("responseTimeSec")) null else o.optLong("responseTimeSec"),
      resolvedAt = if (o.isNull("resolvedAt")) null else o.optLong("resolvedAt"),
      status = o.optString("status", "OPEN"),
      synced = true,
    )
  }

  private fun employeeToJson(e: EmployeeEntity) =
    JSONObject()
      .put("id", e.id)
      .put("fullName", e.fullName)
      .put("role", e.role)
      .put("pinHash", e.pinHash)
      .put("hourlyRate", e.hourlyRate)
      .put("shiftType", e.shiftType)
      .put("telegramId", e.telegramId)
      .put("assignedMachineIds", e.assignedMachineIds)
      .put("isActive", e.isActive)
      .put("mustChangePin", e.mustChangePin)
      .put("accessKeyHash", e.accessKeyHash)
      .put("updatedAt", e.updatedAt)

  private fun jsonToEmployee(o: JSONObject): EmployeeEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return EmployeeEntity(
      id = id,
      fullName = o.optString("fullName"),
      role = o.optString("role", "OPERATOR"),
      pinHash = o.optString("pinHash"),
      hourlyRate = o.optDouble("hourlyRate", 0.0),
      shiftType = o.optString("shiftType", "BRIGADE_1"),
      telegramId = o.optString("telegramId"),
      assignedMachineIds = o.optString("assignedMachineIds"),
      isActive = o.optBoolean("isActive", true),
      mustChangePin = o.optBoolean("mustChangePin", false),
      accessKeyHash = o.optString("accessKeyHash"),
      updatedAt = o.optLong("updatedAt", 0L),
    )
  }

  private fun shiftToJson(s: ShiftTemplateEntity) =
    JSONObject()
      .put("id", s.id)
      .put("name", s.name)
      .put("shortCode", s.shortCode)
      .put("hours", s.hours)
      .put("nightHours", s.nightHours)
      .put("startHour", s.startHour)
      .put("endHour", s.endHour)
      .put("multiplier", s.multiplier)
      .put("isDefault", s.isDefault)

  private fun jsonToShift(o: JSONObject): ShiftTemplateEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return ShiftTemplateEntity(
      id = id,
      name = o.optString("name"),
      shortCode = o.optString("shortCode"),
      hours = o.optDouble("hours", 8.0),
      nightHours = o.optDouble("nightHours", 0.0),
      startHour = o.optInt("startHour", 8),
      endHour = o.optInt("endHour", 17),
      multiplier = o.optDouble("multiplier", 1.0),
      isDefault = o.optBoolean("isDefault", false),
    )
  }

  private fun timesheetToJson(t: TimesheetEntryEntity) =
    JSONObject()
      .put("id", t.id)
      .put("employeeId", t.employeeId)
      .put("dateIso", t.dateIso)
      .put("shiftTemplateId", t.shiftTemplateId)
      .put("shiftLabel", t.shiftLabel)
      .put("plannedHours", t.plannedHours)
      .put("actualHours", t.actualHours)
      .put("overtimeHours", t.overtimeHours)
      .put("nightHours", t.nightHours)
      .put("multiplier", t.multiplier)
      .put("bonusAmount", t.bonusAmount)
      .put("penaltyAmount", t.penaltyAmount)
      .put("note", t.note)
      .put("updatedAt", t.updatedAt)
      .put("updatedByDeviceId", t.updatedByDeviceId)
      .put("version", t.version)

  private fun jsonToTimesheet(o: JSONObject): TimesheetEntryEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return TimesheetEntryEntity(
      id = id,
      employeeId = o.optString("employeeId"),
      dateIso = o.optString("dateIso"),
      shiftTemplateId = o.optString("shiftTemplateId"),
      shiftLabel = o.optString("shiftLabel"),
      plannedHours = o.optDouble("plannedHours", 0.0),
      actualHours = o.optDouble("actualHours", 0.0),
      overtimeHours = o.optDouble("overtimeHours", 0.0),
      nightHours = o.optDouble("nightHours", 0.0),
      multiplier = o.optDouble("multiplier", 1.0),
      bonusAmount = o.optDouble("bonusAmount", 0.0),
      penaltyAmount = o.optDouble("penaltyAmount", 0.0),
      note = o.optString("note"),
      updatedAt = o.optLong("updatedAt", 0L),
      updatedByDeviceId = o.optString("updatedByDeviceId"),
      version = o.optLong("version", 1L),
      synced = true,
    )
  }

  private fun regToJson(r: RegistrationRequestEntity) =
    JSONObject()
      .put("id", r.id)
      .put("fullName", r.fullName)
      .put("desiredRole", r.desiredRole)
      .put("telegramId", r.telegramId)
      .put("comment", r.comment)
      .put("createdAt", r.createdAt)
      .put("status", r.status)

  private fun jsonToReg(o: JSONObject): RegistrationRequestEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return RegistrationRequestEntity(
      id = id,
      fullName = o.optString("fullName"),
      desiredRole = o.optString("desiredRole", "OPERATOR"),
      telegramId = o.optString("telegramId"),
      comment = o.optString("comment"),
      createdAt = o.optLong("createdAt", 0L),
      status = o.optString("status", "PENDING"),
    )
  }

  private fun auditToJson(a: AuditLogEntity) =
    JSONObject()
      .put("id", a.id)
      .put("timestamp", a.timestamp)
      .put("actorId", a.actorId)
      .put("actorName", a.actorName)
      .put("actorRole", a.actorRole)
      .put("action", a.action)
      .put("target", a.target)
      .put("details", a.details)

  private fun jsonToAudit(o: JSONObject): AuditLogEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return AuditLogEntity(
      id = id,
      timestamp = o.optLong("timestamp", 0L),
      actorId = o.optString("actorId"),
      actorName = o.optString("actorName"),
      actorRole = o.optString("actorRole"),
      action = o.optString("action"),
      target = o.optString("target"),
      details = o.optString("details"),
      synced = true,
    )
  }

  private fun orderToJson(p: ProductionOrderEntity) =
    JSONObject()
      .put("id", p.id)
      .put("machineId", p.machineId)
      .put("partCode", p.partCode)
      .put("material", p.material)
      .put("targetQty", p.targetQty)
      .put("completedQty", p.completedQty)
      .put("cycleTimeSec", p.cycleTimeSec)
      .put("priority", p.priority)
      .put("status", p.status)
      .put("programNumber", p.programNumber)
      .put("setupNotes", p.setupNotes)
      .put("drawingPhotoPath", p.drawingPhotoPath)
      .put("setupTargetMin", p.setupTargetMin)
      .put("createdAt", p.createdAt)
      .put("updatedAt", p.updatedAt)
      .put("version", p.version)

  private fun jsonToOrder(o: JSONObject): ProductionOrderEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return ProductionOrderEntity(
      id = id,
      machineId = o.optString("machineId"),
      partCode = o.optString("partCode"),
      material = o.optString("material"),
      targetQty = o.optInt("targetQty", 0),
      completedQty = o.optInt("completedQty", 0),
      cycleTimeSec = o.optInt("cycleTimeSec", 60),
      priority = o.optInt("priority", 1),
      status = o.optString("status", "QUEUED"),
      programNumber = o.optString("programNumber", ""),
      setupNotes = o.optString("setupNotes", ""),
      drawingPhotoPath = o.optString("drawingPhotoPath", ""),
      setupTargetMin = o.optInt("setupTargetMin", 30),
      createdAt = o.optLong("createdAt", 0L),
      updatedAt = o.optLong("updatedAt", o.optLong("createdAt", 0L)),
      version = o.optLong("version", 1L),
      synced = true,
    )
  }

  private fun handoverToJson(h: ShiftHandoverEntity) =
    JSONObject()
      .put("id", h.id)
      .put("shiftLabel", h.shiftLabel)
      .put("handoverFromName", h.handoverFromName)
      .put("handoverToName", h.handoverToName)
      .put("producedQty", h.producedQty)
      .put("scrapQty", h.scrapQty)
      .put("downtimeCount", h.downtimeCount)
      .put("openSosCount", h.openSosCount)
      .put("note", h.note)
      .put("createdAt", h.createdAt)

  private fun jsonToHandover(o: JSONObject): ShiftHandoverEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return ShiftHandoverEntity(
      id = id,
      shiftLabel = o.optString("shiftLabel"),
      handoverFromName = o.optString("handoverFromName"),
      handoverToName = o.optString("handoverToName"),
      producedQty = o.optInt("producedQty", 0),
      scrapQty = o.optInt("scrapQty", 0),
      downtimeCount = o.optInt("downtimeCount", 0),
      openSosCount = o.optInt("openSosCount", 0),
      note = o.optString("note"),
      createdAt = o.optLong("createdAt", 0L),
      synced = true,
    )
  }

  private fun inventoryItemToJson(item: InventoryItemEntity) =
    JSONObject()
      .put("id", item.id)
      .put("sku", item.sku)
      .put("name", item.name)
      .put("category", item.category)
      .put("materialGrade", item.materialGrade)
      .put("diameterMm", item.diameterMm)
      .put("unitLengthMm", item.unitLengthMm)
      .put("unit", item.unit)
      .put("quantity", item.quantity)
      .put("minQuantity", item.minQuantity)
      .put("location", item.location)
      .put("updatedAt", item.updatedAt)
      .put("version", item.version)

  private fun jsonToInventoryItem(o: JSONObject): InventoryItemEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return InventoryItemEntity(
      id = id,
      sku = o.optString("sku"),
      name = o.optString("name", id),
      category = o.optString("category", InventoryCategory.BAR_STOCK.name),
      materialGrade = o.optString("materialGrade"),
      diameterMm = o.optDouble("diameterMm", 0.0),
      unitLengthMm = o.optDouble("unitLengthMm", 0.0),
      unit = o.optString("unit", "шт"),
      quantity = o.optDouble("quantity", 0.0),
      minQuantity = o.optDouble("minQuantity", 0.0),
      location = o.optString("location"),
      updatedAt = o.optLong("updatedAt", 0L),
      version = o.optLong("version", 1L),
      synced = true,
    )
  }

  private fun movementToJson(m: InventoryMovementEntity) =
    JSONObject()
      .put("id", m.id)
      .put("itemId", m.itemId)
      .put("itemName", m.itemName)
      .put("type", m.type)
      .put("quantityDelta", m.quantityDelta)
      .put("balanceAfter", m.balanceAfter)
      .put("employeeId", m.employeeId ?: JSONObject.NULL)
      .put("employeeName", m.employeeName)
      .put("machineId", m.machineId ?: JSONObject.NULL)
      .put("machineCode", m.machineCode)
      .put("note", m.note)
      .put("createdAt", m.createdAt)

  private fun jsonToMovement(o: JSONObject): InventoryMovementEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return InventoryMovementEntity(
      id = id,
      itemId = o.optString("itemId"),
      itemName = o.optString("itemName"),
      type = o.optString("type", MovementType.ISSUE.name),
      quantityDelta = o.optDouble("quantityDelta", 0.0),
      balanceAfter = o.optDouble("balanceAfter", 0.0),
      employeeId = if (o.isNull("employeeId")) null else o.optString("employeeId").ifBlank { null },
      employeeName = o.optString("employeeName"),
      machineId = if (o.isNull("machineId")) null else o.optString("machineId").ifBlank { null },
      machineCode = o.optString("machineCode"),
      note = o.optString("note"),
      createdAt = o.optLong("createdAt", 0L),
      synced = true,
    )
  }

  private fun checklistToJson(c: ShiftChecklistEntity) =
    JSONObject()
      .put("id", c.id)
      .put("machineId", c.machineId)
      .put("machineCode", c.machineCode)
      .put("operatorId", c.operatorId ?: JSONObject.NULL)
      .put("operatorName", c.operatorName)
      .put("overallStatus", c.overallStatus)
      .put("checksJson", c.checksJson)
      .put("note", c.note)
      .put("createdAt", c.createdAt)

  private fun jsonToChecklist(o: JSONObject): ShiftChecklistEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return ShiftChecklistEntity(
      id = id,
      machineId = o.optString("machineId"),
      machineCode = o.optString("machineCode"),
      operatorId = if (o.isNull("operatorId")) null else o.optString("operatorId").ifBlank { null },
      operatorName = o.optString("operatorName"),
      overallStatus = o.optString("overallStatus", "PASSED"),
      checksJson = o.optString("checksJson", "{}"),
      note = o.optString("note"),
      createdAt = o.optLong("createdAt", 0L),
      synced = true,
    )
  }

  private fun qualityToJson(q: com.example.data.QualityInspectionEntity) =
    JSONObject()
      .put("id", q.id)
      .put("machineId", q.machineId)
      .put("machineCode", q.machineCode)
      .put("workshop", q.workshop)
      .put("partCode", q.partCode)
      .put("batchCode", q.batchCode)
      .put("operationName", q.operationName)
      .put("toolRef", q.toolRef)
      .put("inspectorId", q.inspectorId ?: JSONObject.NULL)
      .put("inspectorName", q.inspectorName)
      .put("verdict", q.verdict)
      .put("measurementsJson", q.measurementsJson)
      .put("note", q.note)
      .put("photoPath", q.photoPath)
      .put("createdAt", q.createdAt)

  private fun jsonToQuality(o: JSONObject): com.example.data.QualityInspectionEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return com.example.data.QualityInspectionEntity(
      id = id,
      machineId = o.optString("machineId"),
      machineCode = o.optString("machineCode"),
      workshop = o.optString("workshop", "Цех №1"),
      partCode = o.optString("partCode"),
      batchCode = o.optString("batchCode"),
      operationName = o.optString("operationName"),
      toolRef = o.optString("toolRef"),
      inspectorId = if (o.isNull("inspectorId")) null else o.optString("inspectorId").ifBlank { null },
      inspectorName = o.optString("inspectorName"),
      verdict = o.optString("verdict", "PASS"),
      measurementsJson = o.optString("measurementsJson", "[]"),
      note = o.optString("note"),
      photoPath = o.optString("photoPath"),
      createdAt = o.optLong("createdAt", 0L),
      synced = true,
    )
  }

  private fun maintenanceToJson(t: MaintenanceTaskEntity) =
    JSONObject()
      .put("id", t.id)
      .put("machineId", t.machineId)
      .put("machineCode", t.machineCode)
      .put("title", t.title)
      .put("category", t.category)
      .put("intervalHours", t.intervalHours)
      .put("warningBeforeHours", t.warningBeforeHours)
      .put("lastDoneMotoHours", t.lastDoneMotoHours)
      .put("lastDoneAt", t.lastDoneAt)
      .put("lastDoneByName", t.lastDoneByName)
      .put("notes", t.notes)
      .put("updatedAt", t.updatedAt)
      .put("version", t.version)

  private fun jsonToMaintenance(o: JSONObject): MaintenanceTaskEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return MaintenanceTaskEntity(
      id = id,
      machineId = o.optString("machineId"),
      machineCode = o.optString("machineCode"),
      title = o.optString("title"),
      category = o.optString("category", "СОЖ / Фильтры"),
      intervalHours = o.optDouble("intervalHours", 250.0),
      warningBeforeHours = o.optDouble("warningBeforeHours", 20.0),
      lastDoneMotoHours = o.optDouble("lastDoneMotoHours", 0.0),
      lastDoneAt = o.optLong("lastDoneAt", 0L),
      lastDoneByName = o.optString("lastDoneByName"),
      notes = o.optString("notes"),
      updatedAt = o.optLong("updatedAt", 0L),
      version = o.optLong("version", 1L),
      synced = true,
    )
  }

  private fun techCardToJson(tc: com.example.data.TechCardEntity) =
    JSONObject()
      .put("id", tc.id)
      .put("partCode", tc.partCode)
      .put("partName", tc.partName)
      .put("machineId", tc.machineId)
      .put("machineCode", tc.machineCode)
      .put("programNumber", tc.programNumber)
      .put("programVersion", tc.programVersion)
      .put("material", tc.material)
      .put("cycleTimeSec", tc.cycleTimeSec)
      .put("setupTargetMin", tc.setupTargetMin)
      .put("setupNotes", tc.setupNotes)
      .put("cuttingToolsNote", tc.cuttingToolsNote)
      .put("drawingPhotoPath", tc.drawingPhotoPath)
      .put("isActiveVersion", tc.isActiveVersion)
      .put("authorName", tc.authorName)
      .put("updatedAt", tc.updatedAt)
      .put("version", tc.version)

  private fun jsonToTechCard(o: JSONObject): com.example.data.TechCardEntity? {
    val id = o.optString("id")
    if (id.isBlank()) return null
    return com.example.data.TechCardEntity(
      id = id,
      partCode = o.optString("partCode"),
      partName = o.optString("partName"),
      machineId = o.optString("machineId"),
      machineCode = o.optString("machineCode"),
      programNumber = o.optString("programNumber"),
      programVersion = o.optString("programVersion", "1.0"),
      material = o.optString("material"),
      cycleTimeSec = o.optInt("cycleTimeSec", 60),
      setupTargetMin = o.optInt("setupTargetMin", 30),
      setupNotes = o.optString("setupNotes"),
      cuttingToolsNote = o.optString("cuttingToolsNote"),
      drawingPhotoPath = o.optString("drawingPhotoPath"),
      isActiveVersion = o.optBoolean("isActiveVersion", true),
      authorName = o.optString("authorName"),
      updatedAt = o.optLong("updatedAt", 0L),
      version = o.optLong("version", 1L),
      synced = true,
    )
  }
}
