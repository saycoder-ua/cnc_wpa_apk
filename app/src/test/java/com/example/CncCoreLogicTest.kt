package com.example

import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.MovementType
import com.example.data.ProductionOrderEntity
import com.example.data.ShiftChecklistEntity
import com.example.data.ShiftHandoverEntity
import com.example.data.SosAlertEntity
import com.example.data.SosCategory
import com.example.data.SosStatus
import com.example.data.TimesheetEntryEntity
import com.example.data.UserRole
import com.example.data.WorkshopConfig
import com.example.data.labelFor
import com.example.domain.AnalyticsEngine
import com.example.domain.CheckItemResult
import com.example.domain.CsvExporter
import com.example.domain.InventoryCalculator
import com.example.domain.PayrollCalculator
import com.example.domain.QrPairingCodec
import com.example.domain.ShiftChecklistHelper
import com.example.security.PinSecurity
import com.example.sync.PendingSyncSummary
import com.example.sync.SyncMergeEngine
import com.example.sync.WorkshopSnapshot
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CncCoreLogicTest {
  @Test
  fun pinHashing_verifiesCorrectPinAndRejectsWrongPin() {
    val hash = PinSecurity.hashPin("4821")
    assertTrue(PinSecurity.verifyPin("4821", hash))
    assertFalse(PinSecurity.verifyPin("0000", hash))
    assertFalse(hash.contains("4821"))
  }

  @Test
  fun csvSanitizer_neutralizesFormulaInjection() {
    assertEquals("\"'=SUM(A1:A2)\"", PinSecurity.sanitizeCsvCell("=SUM(A1:A2)"))
    assertEquals("\"'+1234\"", PinSecurity.sanitizeCsvCell("+1234"))
    assertEquals("\"Обычный текст\"", PinSecurity.sanitizeCsvCell("Обычный текст"))
  }

  @Test
  fun barStock_calculatesRemainingPartsCorrectly() {
    val machine =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Test",
        machineType = "Токарный",
        barStockEnabled = true,
        barLengthMm = 3000.0,
        partLengthMm = 47.0,
        cutoffMm = 3.0,
        barRemainingMm = 235.0,
      )
    assertEquals(4, machine.barPartsRemaining)
  }

  @Test
  fun payrollCalculator_sumsRegularOvertimeNightBonusAndPenalties() {
    val emp =
      EmployeeEntity(
        id = "e-1",
        fullName = "Test Operator",
        role = UserRole.OPERATOR.name,
        pinHash = "x",
        hourlyRate = 1000.0,
        shiftType = "SHIFT_12H",
      )
    val entry =
      TimesheetEntryEntity(
        id = "e-1_2026-12-01",
        employeeId = "e-1",
        dateIso = "2026-12-01",
        shiftTemplateId = "s",
        shiftLabel = "Н12",
        plannedHours = 12.0,
        actualHours = 12.0,
        overtimeHours = 2.0,
        nightHours = 8.0,
        multiplier = 1.0,
        bonusAmount = 500.0,
        penaltyAmount = 200.0,
      )
    val summary =
      PayrollCalculator.calculateMonthly(
        employee = emp,
        entries = listOf(entry),
        config = WorkshopConfig(nightShiftBonusPct = 20, overtimeMultiplier = 1.5),
      )
    // Regular: 10h * 1000 = 10000; Overtime: 2h * 1000 * 1.5 = 3000; Night: 8h * 1000 * 0.2 = 1600; +500 -200 = 14900
    assertEquals(14900.0, summary.totalPay, 0.01)
  }

  @Test
  fun syncMergeEngine_mergesByMachineVersionAndAdvancesSosMonotonically() {
    val localMachine =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        status = MachineStatus.RUNNING.name,
        completedQty = 50,
        updatedAt = 1000L,
        version = 1L,
      )
    val remoteMachineNewer = localMachine.copy(completedQty = 65, updatedAt = 2000L, version = 2L)

    val localSosOpen =
      SosAlertEntity(
        id = "sos-1",
        machineId = "m-1",
        machineName = "ЧПУ-01",
        category = SosCategory.TOOL.name,
        requestedByEmployeeId = "e-1",
        requestedByName = "Op",
        createdAt = 1000L,
        status = SosStatus.OPEN.name,
      )
    val remoteSosAccepted =
      localSosOpen.copy(
        status = SosStatus.ACCEPTED.name,
        acceptedByName = "Admin",
        responseTimeSec = 42L,
      )

    val merged =
      SyncMergeEngine.merge(
        local = WorkshopSnapshot(machines = listOf(localMachine), sosAlerts = listOf(localSosOpen)),
        remote = WorkshopSnapshot(machines = listOf(remoteMachineNewer), sosAlerts = listOf(remoteSosAccepted)),
      )
    assertEquals(65, merged.snapshot.machines.first().completedQty)
    assertEquals(SosStatus.ACCEPTED.name, merged.snapshot.sosAlerts.first().status)
    assertEquals(42L, merged.snapshot.sosAlerts.first().responseTimeSec)
  }

  @Test
  fun currencyFormatting_usesHryvniaSignNotRuble() {
    val formatted = com.example.domain.FormatUtils.formatCurrency(15400.0)
    assertTrue("Expected ₴ symbol in '$formatted'", formatted.contains("₴"))
    assertFalse("Did not expect ₽ symbol in '$formatted'", formatted.contains("₽"))
  }

  @Test
  fun ukrainianLocalization_providesAll11DowntimeReasonsAndAdminTab() {
    val uk = com.example.data.stringsFor(com.example.data.AppLanguage.UK)
    assertEquals("Адмін", uk.tabAdmin)
    assertEquals("Верстати", uk.tabMachines)
    assertEquals("₴", uk.currencyLabel)
    for (code in 1..11) {
      val label = com.example.data.DowntimeCatalog.labelFor(code, com.example.data.AppLanguage.UK)
      assertTrue("Missing UK label for downtime #$code", label.isNotBlank() && label != "Без причини")
    }
  }

  @Test
  fun analyticsEngine_computesOeeParetoScrapAndPayroll() {
    val now = 10_000_000L
    val machine =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        status = MachineStatus.PAUSED.name,
        completedQty = 90,
        scrapQty = 10,
        cycleTimeSec = 10,
        elapsedRunMillis = 1_000_000L, // 1000s run
      )
    val dts =
      listOf(
        DowntimeEventEntity(id = "d1", machineId = "m-1", machineCode = "ЧПУ-01", reasonCode = 5, reasonLabel = "Поломка", startedAt = now - 600_000L, endedAt = now, durationSec = 600L),
        DowntimeEventEntity(id = "d2", machineId = "m-1", machineCode = "ЧПУ-01", reasonCode = 2, reasonLabel = "Інструмент", startedAt = now - 400_000L, endedAt = now, durationSec = 400L),
      )
    val oee = AnalyticsEngine.computeOee(listOf(machine), dts, now).first()
    // Availability = 1000 / 2000 = 0.5, Performance = (100 * 10) / 1000 = 1.0, Quality = 90 / 100 = 0.9
    assertEquals(0.5, oee.availability, 0.01)
    assertEquals(1.0, oee.performance, 0.01)
    assertEquals(0.9, oee.quality, 0.01)
    assertEquals(0.45, oee.oee, 0.01)

    val pareto = AnalyticsEngine.computeDowntimePareto(dts, now, AppLanguage.UK)
    assertEquals(2, pareto.size)
    assertEquals(5, pareto[0].reasonCode)
    assertEquals(60.0, pareto[0].sharePct, 0.1)
    assertEquals(100.0, pareto.last().cumulativePct, 0.1)

    val defects =
      listOf(
        DefectRecordEntity(id = "b1", machineId = "m-1", machineCode = "ЧПУ-01", partCode = "A", qty = 3, reason = "Різьба", operatorName = "Іван"),
        DefectRecordEntity(id = "b2", machineId = "m-1", machineCode = "ЧПУ-01", partCode = "A", qty = 1, reason = "Шорсткість", operatorName = "Іван"),
      )
    val scrapByReason = AnalyticsEngine.computeScrapByReason(defects)
    assertEquals("Різьба", scrapByReason[0].label)
    assertEquals(75.0, scrapByReason[0].sharePct, 0.1)

    val emp = EmployeeEntity(id = "e1", fullName = "Олег", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 500.0, shiftType = "SHIFT_12H")
    val ts = TimesheetEntryEntity(id = "e1_2026-12-01", employeeId = "e1", dateIso = "2026-12-01", shiftTemplateId = "s", shiftLabel = "Д12", plannedHours = 12.0, actualHours = 10.0)
    val payroll = AnalyticsEngine.computePayrollComparison(listOf(emp), listOf(ts), YearMonth.of(2026, 12), WorkshopConfig(language = AppLanguage.UK))
    assertEquals(5000.0, payroll.first().totalPay, 0.01)
    assertEquals(100.0, payroll.first().shareOfPayrollPct, 0.1)
  }

  @Test
  fun qrPairingCodec_roundTripsDeepLinkAndRejectsGarbage() {
    val uri = QrPairingCodec.buildPairingUri("https://cnc.workshop.ua", "my-secret-xkey", AppLanguage.UK)
    assertTrue(uri.startsWith("cncwpa://pair?"))
    assertFalse(uri.contains("pin="))

    val parsed = QrPairingCodec.parsePairingText(uri)
    assertNotNull(parsed)
    assertEquals("https://cnc.workshop.ua", parsed!!.serverUrl)
    assertEquals("my-secret-xkey", parsed.accessKey)
    assertEquals(AppLanguage.UK, parsed.language)

    val plain = QrPairingCodec.parsePairingText("http://192.168.1.50:3000/")
    assertNotNull(plain)
    assertEquals("http://192.168.1.50:3000", plain!!.serverUrl)

    assertNull(QrPairingCodec.parsePairingText("not a valid link"))
    assertNull(QrPairingCodec.parsePairingText("   "))
  }

  @Test
  fun cycleTimeFormatting_handlesMinutesAndSeconds() {
    assertEquals(2 to 15, com.example.domain.FormatUtils.splitCycleTime(135))
    assertEquals(135, com.example.domain.FormatUtils.combineCycleTime(2, 15))
    assertEquals(119, com.example.domain.FormatUtils.combineCycleTime(1, 99))
    assertEquals("2 хв 15 с", com.example.domain.FormatUtils.formatCycleTime(135, AppLanguage.UK))
    assertEquals("2 мин 15 с", com.example.domain.FormatUtils.formatCycleTime(135, AppLanguage.RU))
    assertEquals("52 с", com.example.domain.FormatUtils.formatCycleTime(52, AppLanguage.UK))
  }

  @Test
  fun paretoFilters_returnAll11ReasonsAndFilterByDateAndWorkshop() {
    val now = 20_000_000_000L
    val dayMs = 86_400_000L
    val m1 = MachineEntity(id = "m-1", code = "ЧПУ-01", name = "Haas", machineType = "Токарный", workshop = "Цех №1")
    val m2 = MachineEntity(id = "m-2", code = "ЧПУ-02", name = "DMG", machineType = "Фрезерный", workshop = "Цех №2")
    val dts =
      listOf(
        DowntimeEventEntity(id = "d1", machineId = "m-1", machineCode = "ЧПУ-01", reasonCode = 2, reasonLabel = "Інструмент", startedAt = now - 3_600_000L, endedAt = now, durationSec = 1800L),
        DowntimeEventEntity(id = "d2", machineId = "m-2", machineCode = "ЧПУ-02", reasonCode = 5, reasonLabel = "Аварія", startedAt = now - 10 * dayMs, endedAt = now - 10 * dayMs + 3600_000L, durationSec = 3600L),
      )

    val all11 = AnalyticsEngine.computeDowntimePareto(dts, now, AppLanguage.UK, listOf(m1, m2), includeAllReasons = true)
    assertEquals(11, all11.size)
    assertEquals(5, all11[0].reasonCode)
    assertEquals(2, all11[1].reasonCode)
    assertEquals(100.0, all11.last().cumulativePct, 0.1)

    val workshop1Only =
      AnalyticsEngine.computeDowntimePareto(
        downtimes = dts,
        nowMillis = now,
        lang = AppLanguage.UK,
        machines = listOf(m1, m2),
        workshop = "Цех №1",
        includeAllReasons = true,
      )
    assertEquals(11, workshop1Only.size)
    assertEquals(2, workshop1Only[0].reasonCode)
    assertEquals(30.0, workshop1Only[0].totalMinutes, 0.1)
    assertEquals(100.0, workshop1Only[0].sharePct, 0.1)

    val last7Days =
      AnalyticsEngine.computeDowntimePareto(
        downtimes = dts,
        nowMillis = now,
        lang = AppLanguage.UK,
        machines = listOf(m1, m2),
        fromMillis = now - 7 * dayMs,
        toMillis = now,
        includeAllReasons = true,
      )
    assertEquals(2, last7Days[0].reasonCode)
    assertEquals(1, last7Days.sumOf { it.eventsCount })
  }

  @Test
  fun inventoryCalculator_handlesBarDeductionAndLowStockAlerts() {
    val barByPieces =
      InventoryItemEntity(
        id = "inv-1",
        sku = "BR-45-30",
        name = "Пруток 45 Ø30",
        category = InventoryCategory.BAR_STOCK.name,
        diameterMm = 30.0,
        materialGrade = "Сталь 45",
        quantity = 10.0,
        minQuantity = 4.0,
        unit = "шт",
      )
    val barByMeters = barByPieces.copy(id = "inv-2", unit = "м")

    assertEquals(1.0, InventoryCalculator.computeBarDeductionQty(barByPieces, 3000.0), 0.001)
    assertEquals(3.0, InventoryCalculator.computeBarDeductionQty(barByMeters, 3000.0), 0.001)
    assertEquals(0.1, InventoryCalculator.computeBarDeductionQty(barByMeters, 50.0), 0.001)

    // Crossing from above min to equal/below min triggers alert
    assertTrue(InventoryCalculator.shouldTriggerLowStockAlert(previousQty = 5.0, newQty = 4.0, minQuantity = 4.0))
    // Dropping further while already below min triggers alert
    assertTrue(InventoryCalculator.shouldTriggerLowStockAlert(previousQty = 3.0, newQty = 2.0, minQuantity = 4.0))
    // Receipt staying below or equal does not trigger alert (newQty > previousQty)
    assertFalse(InventoryCalculator.shouldTriggerLowStockAlert(previousQty = 2.0, newQty = 4.0, minQuantity = 4.0))
    // Above min never triggers alert
    assertFalse(InventoryCalculator.shouldTriggerLowStockAlert(previousQty = 8.0, newQty = 6.0, minQuantity = 4.0))
    // Negative min threshold disables alert
    assertFalse(InventoryCalculator.shouldTriggerLowStockAlert(previousQty = 2.0, newQty = 1.0, minQuantity = -1.0))

    assertEquals("4", InventoryCalculator.formatQty(4.0))
    assertEquals("2.5", InventoryCalculator.formatQty(2.5))
  }

  @Test
  fun syncMergeAndQueue_includeOrdersHandoversInventoryAndChecklists() {
    val localOrder = ProductionOrderEntity(id = "ord-1", machineId = "m-1", partCode = "A-10", targetQty = 100, completedQty = 20, updatedAt = 1000L, version = 1L, synced = false)
    val remoteOrder = localOrder.copy(completedQty = 55, updatedAt = 2000L, version = 2L, synced = false)
    val localItem = InventoryItemEntity(id = "inv-1", sku = "SKU-1", name = "Пластина", quantity = 10.0, minQuantity = 3.0, updatedAt = 1000L, version = 1L, synced = false)
    val remoteItem = localItem.copy(quantity = 7.0, updatedAt = 3000L, version = 2L, synced = false)
    val handover = ShiftHandoverEntity(id = "sh-1", shiftLabel = "Д12", handoverFromName = "Іван", synced = false)
    val movement = InventoryMovementEntity(id = "mv-1", itemId = "inv-1", itemName = "Пластина", type = MovementType.ISSUE.name, quantityDelta = -2.0, balanceAfter = 8.0, synced = false)
    val checklist = ShiftChecklistEntity(id = "chk-1", machineId = "m-1", machineCode = "ЧПУ-01", operatorName = "Іван", overallStatus = "PASSED", synced = false)

    val pending =
      PendingSyncSummary.fromData(
        productionOrders = listOf(localOrder),
        shiftHandovers = listOf(handover),
        inventoryItems = listOf(localItem),
        inventoryMovements = listOf(movement),
        shiftChecklists = listOf(checklist),
      )
    assertEquals(5, pending.total)

    val report =
      SyncMergeEngine.merge(
        local = WorkshopSnapshot(productionOrders = listOf(localOrder), inventoryItems = listOf(localItem)),
        remote = WorkshopSnapshot(
          productionOrders = listOf(remoteOrder),
          shiftHandovers = listOf(handover),
          inventoryItems = listOf(remoteItem),
          inventoryMovements = listOf(movement),
          shiftChecklists = listOf(checklist),
        ),
      )
    assertEquals(1, report.ordersMerged)
    assertEquals(55, report.snapshot.productionOrders.first().completedQty)
    assertTrue(report.snapshot.productionOrders.first().synced)
    assertEquals(1, report.inventoryMerged)
    assertEquals(7.0, report.snapshot.inventoryItems.first().quantity, 0.001)
    assertEquals(1, report.snapshot.shiftHandovers.size)
    assertEquals(1, report.snapshot.inventoryMovements.size)
    assertEquals(1, report.snapshot.shiftChecklists.size)
    assertEquals(3, report.eventsAdded)
  }

  @Test
  fun shiftChecklistHelper_roundTripsJsonAndComputesStatus() {
    val allOk = ShiftChecklistHelper.defaultResults()
    assertEquals("PASSED", ShiftChecklistHelper.computeOverallStatus(allOk))

    val withWarn = allOk + ("coolant" to CheckItemResult.WARN)
    assertEquals("WARNING", ShiftChecklistHelper.computeOverallStatus(withWarn))

    val withFail = withWarn + ("estop" to CheckItemResult.FAIL)
    assertEquals("FAILED", ShiftChecklistHelper.computeOverallStatus(withFail))

    val encoded = ShiftChecklistHelper.encodeChecks(withFail)
    val decoded = ShiftChecklistHelper.decodeChecks(encoded)
    assertEquals(CheckItemResult.WARN, decoded["coolant"])
    assertEquals(CheckItemResult.FAIL, decoded["estop"])
    assertEquals(CheckItemResult.OK, decoded["chuck"])
    assertEquals("Не пройдено", ShiftChecklistHelper.overallLabel("FAILED", AppLanguage.UK))
    assertEquals("Принят", ShiftChecklistHelper.overallLabel("PASSED", AppLanguage.RU))
  }

  @Test
  fun inventoryCsvExport_sanitizesFormulasAndContainsLowStatus() {
    val item =
      InventoryItemEntity(
        id = "inv-1",
        sku = "=CMD",
        name = "Пластина MGMN",
        category = InventoryCategory.INSERT.name,
        quantity = 2.0,
        minQuantity = 5.0,
        unit = "шт",
      )
    val csv = CsvExporter.buildInventoryCsv(listOf(item), AppLanguage.UK)
    assertTrue(csv.contains("'=CMD"))
    assertTrue(csv.contains("МАЛО"))
    assertFalse(csv.contains("₽"))

    val mv =
      InventoryMovementEntity(
        id = "mv-1",
        itemId = "inv-1",
        itemName = "Пластина MGMN",
        type = MovementType.ISSUE.name,
        quantityDelta = -2.0,
        balanceAfter = 2.0,
        employeeName = "+Коваль",
        machineCode = "ЧПУ-01",
      )
    val mvCsv = CsvExporter.buildInventoryMovementsCsv(listOf(mv), AppLanguage.RU)
    assertTrue(mvCsv.contains("'+Коваль"))
    assertTrue(mvCsv.contains("ЧПУ-01"))
    assertFalse(mvCsv.contains("₽"))
  }

  @Test
  fun toolWearEngine_computesLevelsEtaAndWorkshopFilter() {
    val now = 10_000_000_000L
    val m1 =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Токарный Haas",
        workshop = "Цех А",
        machineType = "Токарный",
        status = MachineStatus.RUNNING.name,
        completedQty = 115,
        targetQty = 200,
        cycleTimeSec = 60,
        elapsedRunMillis = 2 * 3_600_000L,
        lastTickMillis = now,
      )
    val m2 =
      MachineEntity(
        id = "m-2",
        code = "ЧПУ-02",
        name = "Фрезерный DMG",
        workshop = "Цех Б",
        machineType = "Фрезерный",
        status = MachineStatus.RUNNING.name,
        completedQty = 30,
        targetQty = 200,
        cycleTimeSec = 90,
        elapsedRunMillis = 3_600_000L,
        lastTickMillis = now,
      )
    val insert =
      InventoryItemEntity(
        id = "ins-1",
        sku = "CNMG-12",
        name = "Пластина CNMG",
        category = InventoryCategory.INSERT.name,
        quantity = 10.0,
        minQuantity = 5.0,
      )
    val mill =
      InventoryItemEntity(
        id = "mill-1",
        sku = "EM-10",
        name = "Фреза Ø10",
        category = InventoryCategory.END_MILL.name,
        quantity = 6.0,
        minQuantity = 2.0,
      )
    val mv =
      InventoryMovementEntity(
        id = "mv-tool-1",
        itemId = "ins-1",
        itemName = "Пластина CNMG",
        type = MovementType.ISSUE.name,
        quantityDelta = -1.0,
        balanceAfter = 10.0,
        machineId = "m-1",
        machineCode = "ЧПУ-01",
        createdAt = now - (115 * 60_000L),
      )

    val all =
      com.example.domain.ToolWearEngine.computeForecast(
        machines = listOf(m1, m2),
        inventoryItems = listOf(insert, mill),
        movements = listOf(mv),
        nowMillis = now,
      )
    assertEquals(2, all.size)
    assertEquals("m-1", all[0].machineId)
    assertEquals(com.example.domain.ToolWearLevel.CRITICAL, all[0].level)
    assertEquals(com.example.domain.ToolWearLevel.OK, all[1].level)

    val filtered =
      com.example.domain.ToolWearEngine.computeForecast(
        machines = listOf(m1, m2),
        inventoryItems = listOf(insert, mill),
        movements = listOf(mv),
        nowMillis = now,
        workshopFilter = "Цех Б",
      )
    assertEquals(1, filtered.size)
    assertEquals("m-2", filtered[0].machineId)
  }

  @Test
  fun telegramBotFormatter_escapesHtmlAndParsesCommands() {
    assertEquals("&lt;b&gt;A&amp;B&lt;/b&gt;", com.example.domain.TelegramBotFormatter.escapeHtml("<b>A&B</b>"))
    assertEquals("▓▓▓▓░░░░", com.example.domain.TelegramBotFormatter.progressBar(0.5f, 8))

    assertTrue(com.example.domain.TelegramBotFormatter.parseCommand("/status") is com.example.domain.TelegramBotCommand.Status)
    assertTrue(com.example.domain.TelegramBotFormatter.parseCommand("📊 Статус") is com.example.domain.TelegramBotCommand.Status)
    val startCmd = com.example.domain.TelegramBotFormatter.parseCommand("/start_machine ЧПУ-01")
    assertTrue(startCmd is com.example.domain.TelegramBotCommand.StartMachine)
    assertEquals("ЧПУ-01", (startCmd as com.example.domain.TelegramBotCommand.StartMachine).code)

    val pauseCmd = com.example.domain.TelegramBotFormatter.parseCommand("/pause ЧПУ-02 инструмент")
    assertTrue(pauseCmd is com.example.domain.TelegramBotCommand.PauseMachine)
    assertEquals("ЧПУ-02", (pauseCmd as com.example.domain.TelegramBotCommand.PauseMachine).code)
    assertEquals("инструмент", pauseCmd.reasonNote)

    assertTrue(com.example.domain.TelegramBotFormatter.parseCommand("/pause_all") is com.example.domain.TelegramBotCommand.PauseAll)
    assertTrue(com.example.domain.TelegramBotFormatter.parseCommand("⏸ Стоп усе") is com.example.domain.TelegramBotCommand.PauseAll)
    val acceptCmd = com.example.domain.TelegramBotFormatter.parseCommand("/accept_sos abc123")
    assertTrue(acceptCmd is com.example.domain.TelegramBotCommand.AcceptSos)
    assertEquals("abc123", (acceptCmd as com.example.domain.TelegramBotCommand.AcceptSos).idPrefix)

    val dashHtml =
      com.example.domain.TelegramBotFormatter.formatStatusDashboard(
        workshopName = "Цех <1&2>",
        machines = emptyList(),
        sosAlerts = emptyList(),
        inventoryItems = emptyList(),
        nowMillis = 1_700_000_000_000L,
        lang = AppLanguage.UK,
      )
    assertTrue(dashHtml.contains("Цех &lt;1&amp;2&gt;"))
    assertFalse(dashHtml.contains("₽"))
  }

  @Test
  fun localSyncHttpServer_detectsIpv4String() {
    val ip = com.example.sync.LocalSyncHttpServer.detectLanIpv4()
    assertTrue(ip.isNotBlank())
    assertTrue(ip.split(".").size == 4)
  }

  @Test
  fun qualityToleranceEngine_evaluatesPassWarnFailAndBatchVerdict() {
    val pass = com.example.domain.QualityToleranceEngine.evaluateMeasurement(24.0, -0.02, 0.0, 23.99)
    val warnLow = com.example.domain.QualityToleranceEngine.evaluateMeasurement(24.0, -0.02, 0.0, 23.982)
    val warnHigh = com.example.domain.QualityToleranceEngine.evaluateMeasurement(24.0, -0.02, 0.0, 23.998)
    val failLow = com.example.domain.QualityToleranceEngine.evaluateMeasurement(24.0, -0.02, 0.0, 23.979)
    val failHigh = com.example.domain.QualityToleranceEngine.evaluateMeasurement(24.0, -0.02, 0.0, 24.002)

    assertEquals(com.example.domain.MeasurementVerdict.PASS, pass)
    assertEquals(com.example.domain.MeasurementVerdict.WARN, warnLow)
    assertEquals(com.example.domain.MeasurementVerdict.WARN, warnHigh)
    assertEquals(com.example.domain.MeasurementVerdict.FAIL, failLow)
    assertEquals(com.example.domain.MeasurementVerdict.FAIL, failHigh)

    val mPass = com.example.domain.MeasurementItem("Ø", 24.0, -0.02, 0.0, 23.99)
    val mWarn = com.example.domain.MeasurementItem("L", 68.0, -0.1, 0.1, 68.09)
    val mFail = com.example.domain.MeasurementItem("R", 10.0, -0.05, 0.05, 10.12)

    assertEquals(
      com.example.domain.MeasurementVerdict.PASS,
      com.example.domain.QualityToleranceEngine.computeBatchVerdict(listOf(mPass)),
    )
    assertEquals(
      com.example.domain.MeasurementVerdict.WARN,
      com.example.domain.QualityToleranceEngine.computeBatchVerdict(listOf(mPass, mWarn)),
    )
    assertEquals(
      com.example.domain.MeasurementVerdict.FAIL,
      com.example.domain.QualityToleranceEngine.computeBatchVerdict(listOf(mPass, mWarn, mFail)),
    )
  }

  @Test
  fun analyticsEngine_groupsScrapByOperationAndTool() {
    val defects =
      listOf(
        DefectRecordEntity("d1", "m1", "CNC-1", "P-1", 3, "Размер", operationName = "Токарна чистова", toolRef = "CNMG 120408"),
        DefectRecordEntity("d2", "m1", "CNC-1", "P-1", 2, "Скол", operationName = "Токарна чистова", toolRef = "TNMG 160404"),
        DefectRecordEntity("d3", "m2", "CNC-2", "P-2", 5, "Резьба", operationName = "Різьба", toolRef = "CNMG 120408"),
      )

    val byOp = AnalyticsEngine.computeScrapByOperation(defects)
    assertEquals(2, byOp.size)
    assertEquals("Токарна чистова", byOp[0].label)
    assertEquals(5, byOp[0].qty)
    assertEquals(50.0, byOp[0].sharePct, 0.01)

    val byTool = AnalyticsEngine.computeScrapByTool(defects)
    assertEquals(2, byTool.size)
    assertEquals("CNMG 120408", byTool[0].label)
    assertEquals(8, byTool[0].qty)
    assertEquals(80.0, byTool[0].sharePct, 0.01)
  }

  @Test
  fun csvExporter_buildQualityCsv_sanitizesAndLocalizes() {
    val q =
      com.example.data.QualityInspectionEntity(
        id = "otk-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        workshop = "Цех №1",
        partCode = "=SUM(A1:A2)",
        batchCode = "B-42",
        operationName = "Фрезерування",
        toolRef = "Фреза Ø10",
        inspectorName = "Коваленко",
        verdict = "WARN",
        note = "На межі",
        createdAt = 1_700_000_000_000L,
      )
    val csv = CsvExporter.buildQualityCsv(listOf(q), AppLanguage.UK)
    assertTrue(csv.contains("Вердикт"))
    assertTrue(csv.contains("На межі"))
    assertTrue(csv.contains("'=SUM(A1:A2)"))
    assertFalse(csv.contains("₽"))
  }

  @Test
  fun syncMergeEngine_deduplicatesQualityInspectionsAndCountsPending() {
    val q1 =
      com.example.data.QualityInspectionEntity(
        id = "otk-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        partCode = "Вал-24",
        verdict = "PASS",
        synced = false,
      )
    val q2 =
      com.example.data.QualityInspectionEntity(
        id = "otk-2",
        machineId = "m2",
        machineCode = "ЧПУ-02",
        partCode = "Втулка",
        verdict = "FAIL",
        synced = true,
      )
    val merged =
      SyncMergeEngine.merge(
        local = WorkshopSnapshot(qualityInspections = listOf(q1)),
        remote = WorkshopSnapshot(qualityInspections = listOf(q1.copy(synced = true), q2)),
      )
    assertEquals(2, merged.snapshot.qualityInspections.size)
    val summary = PendingSyncSummary.fromData(qualityInspections = listOf(q1, q2))
    assertEquals(1, summary.qualityInspections)
    assertEquals(1, summary.total)
  }
}

