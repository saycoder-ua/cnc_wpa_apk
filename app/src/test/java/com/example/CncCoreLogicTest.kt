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

  @Test
  fun telegramBotFormatter_parsesControlOtkAndCallbackDataAndFormatsReports() {
    val f = com.example.domain.TelegramBotFormatter
    assertEquals(com.example.domain.TelegramBotCommand.Control, f.parseCommand("/control"))
    assertEquals(com.example.domain.TelegramBotCommand.Control, f.parseCommand("🎛 Управление"))
    assertEquals(com.example.domain.TelegramBotCommand.Control, f.parseCommand("🎛 Керування"))
    assertEquals(com.example.domain.TelegramBotCommand.Otk, f.parseCommand("/otk"))
    assertEquals(com.example.domain.TelegramBotCommand.Otk, f.parseCommand("🔬 ОТК"))

    assertEquals(com.example.domain.TelegramBotCommand.Status, f.parseCallbackData("nav:status"))
    assertEquals(com.example.domain.TelegramBotCommand.Control, f.parseCallbackData("nav:control"))
    assertEquals(com.example.domain.TelegramBotCommand.Otk, f.parseCallbackData("nav:otk"))
    assertEquals(com.example.domain.TelegramBotCommand.StartMachineById("m-1"), f.parseCallbackData("ctrl:start:m-1"))
    assertEquals(com.example.domain.TelegramBotCommand.PauseMachineById("m-2"), f.parseCallbackData("ctrl:pause:m-2"))
    assertEquals(com.example.domain.TelegramBotCommand.MachineInfo("m-3"), f.parseCallbackData("ctrl:info:m-3"))
    assertEquals(com.example.domain.TelegramBotCommand.PauseAllAsk, f.parseCallbackData("ctrl:pause_all_ask"))
    assertEquals(com.example.domain.TelegramBotCommand.PauseAllConfirm, f.parseCallbackData("ctrl:pause_all_confirm"))
    assertEquals(com.example.domain.TelegramBotCommand.AcceptSosById("abc123"), f.parseCallbackData("ctrl:accept_sos:abc123"))

    val machines =
      listOf(
        MachineEntity(id = "m-1", code = "ЧПУ-01", name = "Haas", machineType = "Токарный", status = MachineStatus.RUNNING.name, completedQty = 40, targetQty = 100)
      )
    val panelNormal = f.formatControlPanel("Цех <1>", machines, emptyList(), 1_700_000_000_000L, AppLanguage.RU, confirmPauseAll = false)
    assertTrue(panelNormal.contains("Цех &lt;1&gt;"))
    assertTrue(panelNormal.contains("1/1"))
    val panelConfirm = f.formatControlPanel("Цех 1", machines, emptyList(), 1_700_000_000_000L, AppLanguage.RU, confirmPauseAll = true)
    assertTrue(panelConfirm.contains("Подтвердите остановку ВСЕХ"))

    val otk =
      f.formatOtkReport(
        inspections = listOf(
          com.example.data.QualityInspectionEntity(id = "q1", machineId = "m-1", machineCode = "ЧПУ-01", partCode = "P<1>", batchCode = "B1", verdict = "PASS")
        ),
        defects = listOf(DefectRecordEntity("d1", "m-1", "ЧПУ-01", "P<1>", 2, "Скол", operationName = "Чернова", toolRef = "CNMG")),
        lang = AppLanguage.UK,
      )
    assertTrue(otk.contains("Звіт ОТК"))
    assertTrue(otk.contains("P&lt;1&gt;"))
    assertFalse(otk.contains("₽"))
  }

  @Test
  fun rolePermissions_configureQcInspectorAndStorekeeperCorrectly() {
    val qc = com.example.data.DefaultPermissions.forRole(UserRole.QC_INSPECTOR)
    assertTrue(qc.canViewQuality)
    assertTrue(qc.canInspectQuality)
    assertTrue(qc.canReportScrap)
    assertTrue(qc.canViewAnalytics)
    assertFalse(qc.canManageInventory)
    assertFalse(qc.canControlMachines)

    val store = com.example.data.DefaultPermissions.forRole(UserRole.STOREKEEPER)
    assertTrue(store.canViewInventory)
    assertTrue(store.canManageInventory)
    assertTrue(store.canAcceptSos)
    assertFalse(store.canInspectQuality)
    assertFalse(store.canViewQuality)
    assertFalse(store.canManageSettings)

    val op = com.example.data.DefaultPermissions.forRole(UserRole.OPERATOR)
    assertTrue(op.canControlMachines)
    assertFalse(op.canInspectQuality)
    assertFalse(op.canManageInventory)
  }

  @Test
  fun shiftScheduleHelper_resolvesShiftsAndFiltersMachinesRealtime() {
    val opDay = EmployeeEntity(id = "e-day", fullName = "Петров", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 100.0, shiftType = "SHIFT_12_DAY")
    val opNight = EmployeeEntity(id = "e-night", fullName = "Иванов", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 100.0, shiftType = "SHIFT_12_NIGHT")
    val empMap = listOf(opDay, opNight).associateBy { it.id }

    val dateIso = "2026-12-28"
    val ts = TimesheetEntryEntity(id = "e-day_$dateIso", employeeId = "e-day", dateIso = dateIso, shiftTemplateId = "s", shiftLabel = "5/2", plannedHours = 8.0, actualHours = 8.0)

    val m1 = MachineEntity(id = "m1", code = "ЧПУ-01", name = "Haas", machineType = "Токарный", workshop = "Цех 1", status = MachineStatus.RUNNING.name, assignedOperatorId = "e-day")
    val m2 = MachineEntity(id = "m2", code = "ЧПУ-02", name = "DMG", machineType = "Фрезерный", workshop = "Цех 2", status = MachineStatus.PAUSED.name, assignedOperatorId = "e-night")
    val m3 = MachineEntity(id = "m3", code = "ЧПУ-03", name = "Doosan", machineType = "Токарный", workshop = "Цех 1", status = MachineStatus.IDLE.name, assignedOperatorId = null)

    val all = listOf(m1, m2, m3)
    assertEquals(1, com.example.domain.ShiftScheduleHelper.filterMachinesRealtime(all, empMap, listOf(ts), dateIso, workshopFilter = "Цех 2").size)
    assertEquals(listOf("m1"), com.example.domain.ShiftScheduleHelper.filterMachinesRealtime(all, empMap, listOf(ts), dateIso, statusFilter = MachineStatus.RUNNING).map { it.id })
    // Timesheet override changes e-day from Д12 to 5/2 on dateIso
    assertEquals(listOf("m1"), com.example.domain.ShiftScheduleHelper.filterMachinesRealtime(all, empMap, listOf(ts), dateIso, shiftFilter = "5/2").map { it.id })
    assertEquals(listOf("m2"), com.example.domain.ShiftScheduleHelper.filterMachinesRealtime(all, empMap, listOf(ts), dateIso, shiftFilter = "Н12").map { it.id })
    assertEquals(listOf("m3"), com.example.domain.ShiftScheduleHelper.filterMachinesRealtime(all, empMap, listOf(ts), dateIso, shiftFilter = com.example.domain.ShiftScheduleHelper.SHIFT_UNASSIGNED_KEY).map { it.id })
  }

  @Test
  fun inventoryCsvCodec_parsesStockAndMovementsWithSanitization() {
    val stockCsv =
      "\uFEFFAртикул;Наименование;Категория;Марка;Ø мм;Длина мм;Остаток;Мин. остаток;Ед.;Стеллаж/место\n" +
        "'=BR-45;Пруток Ст.45;Пруток;Сталь 45;40;3000;15;4;шт;А-1\n" +
        ";;;Сталь;;;\n" // invalid empty row skipped
    val parsedStock = com.example.domain.InventoryCsvCodec.parseInventoryCsv(stockCsv)
    assertEquals(1, parsedStock.rows.size)
    assertEquals(1, parsedStock.skippedLines)
    assertEquals("=BR-45", parsedStock.rows[0].sku)
    assertEquals(InventoryCategory.BAR_STOCK, parsedStock.rows[0].category)
    assertEquals(15.0, parsedStock.rows[0].quantity, 0.001)

    val mvCsv =
      "Операція;Артикул або Позиція;Кількість;Співробітник;Верстат;Коментар\n" +
        "Прихід;BR-45;5;Мельник;;Накладна 1\n" +
        "Видача;CNMG-12;2;Петров;ЧПУ-01;Заміна"
    val parsedMv = com.example.domain.InventoryCsvCodec.parseMovementsCsv(mvCsv)
    assertEquals(2, parsedMv.rows.size)
    assertEquals(MovementType.RECEIPT, parsedMv.rows[0].type)
    assertEquals(5.0, parsedMv.rows[0].amount, 0.001)
    assertEquals(MovementType.ISSUE, parsedMv.rows[1].type)
    assertEquals("ЧПУ-01", parsedMv.rows[1].machineCode)
  }

  @Test
  fun planningAndMaintenanceEngine_computesEtaSmedAndMaintenanceAlerts() {
    val now = 2_000_000_000L
    val machineSetup =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        status = MachineStatus.SETUP.name,
        currentOrder = "Вал-24",
        targetQty = 50,
        completedQty = 10,
        cycleTimeSec = 30,
        elapsedRunMillis = 3_600_000L * 2, // 2h run
        baseMotoHours = 100.0, // total 102.0 m/h
        setupTargetMin = 20,
        setupElapsedMillis = 10 * 60_000L, // 10 min already elapsed -> 10 min setup remaining
        setupStartedAtMillis = now - 7 * 60_000L, // total 17 min (85% -> WARNING)
        programNumber = "O0100",
        setupNotes = "G54 / 3-кулач.",
      )
    val queued =
      ProductionOrderEntity(
        id = "ord-q1",
        machineId = "m-1",
        partCode = "Втулка-40",
        targetQty = 20,
        completedQty = 0,
        cycleTimeSec = 45,
        priority = 2,
        status = "QUEUED",
      )

    // Remaining active = 40 * 30s = 1200s; remaining setup offset = (20-17)*60 = 180s -> 1380s
    val eta = com.example.domain.PlanningAndMaintenanceEngine.computeOrderEta(machineSetup, listOf(queued), now)
    assertEquals(40, eta.remainingParts)
    assertEquals(1200L, eta.activeRemainingSec)
    assertEquals(now + 1380_000L, eta.activeEtaMillis)
    assertEquals(1, eta.queuedCount)
    assertEquals(900L, eta.queuedTotalSec)
    assertEquals(now + (1380L + 900L) * 1000L, eta.totalQueueEtaMillis)
    assertFalse(eta.isBlocked)

    // SMED warning vs exceeded
    val smedWarn = com.example.domain.PlanningAndMaintenanceEngine.evaluateSmed(machineSetup, now)
    assertEquals(com.example.domain.SmedLevel.WARNING, smedWarn.level)
    assertTrue(smedWarn.isInSetup)

    val machineExceeded = machineSetup.copy(id = "m-2", code = "ЧПУ-02", setupStartedAtMillis = now - 15 * 60_000L) // 10 + 15 = 25m > 20m
    val smedExceeded = com.example.domain.PlanningAndMaintenanceEngine.evaluateSmed(machineExceeded, now)
    assertEquals(com.example.domain.SmedLevel.EXCEEDED, smedExceeded.level)
    assertEquals(5L, smedExceeded.overrunMin)

    val workshopSmed = com.example.domain.PlanningAndMaintenanceEngine.evaluateWorkshopSmed(listOf(machineSetup, machineExceeded), now)
    assertEquals(2, workshopSmed.activeSetupMachines.size)
    assertEquals(1, workshopSmed.exceededCount)

    // Maintenance tasks: m-1 has 102.0 moto-hours
    val tOverdue =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-1",
        machineId = "m-1",
        machineCode = "ЧПУ-01",
        title = "Замена масла",
        intervalHours = 100.0,
        warningBeforeHours = 15.0,
        lastDoneMotoHours = 0.0,
      )
    val tDueSoon =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-2",
        machineId = "m-1",
        machineCode = "ЧПУ-01",
        title = "Чистка фильтра СОЖ",
        intervalHours = 50.0,
        warningBeforeHours = 15.0,
        lastDoneMotoHours = 60.0, // due at 110 -> 8h remaining <= 15h
      )
    val tOk =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-3",
        machineId = "m-1",
        machineCode = "ЧПУ-01",
        title = "Ревизия шпинделя",
        intervalHours = 500.0,
        warningBeforeHours = 30.0,
        lastDoneMotoHours = 50.0, // due at 550 -> 448h remaining
      )

    val evaluated =
      com.example.domain.PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
        tasks = listOf(tOk, tDueSoon, tOverdue),
        machines = listOf(machineSetup),
        nowMillis = now,
      )
    assertEquals(com.example.domain.MaintenanceStatus.OVERDUE, evaluated[0].status)
    assertEquals(com.example.domain.MaintenanceStatus.DUE_SOON, evaluated[1].status)
    assertEquals(com.example.domain.MaintenanceStatus.OK, evaluated[2].status)

    val maintSummary = com.example.domain.PlanningAndMaintenanceEngine.summarizeWorkshopMaintenance(evaluated)
    assertEquals(1, maintSummary.overdueCount)
    assertEquals(1, maintSummary.dueSoonCount)
    assertEquals(1, maintSummary.okCount)
    assertEquals(2, maintSummary.urgentTasks.size)
  }

  @Test
  fun syncMerge_preservesSetupCardsAndMaintenanceTasks() {
    val m =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        programNumber = "O0777",
        setupNotes = "Патрон Ø200, G54",
        drawingPhotoPath = "/tmp/drawing.jpg",
        setupTargetMin = 25,
        setupElapsedMillis = 900_000L,
        setupStartedAtMillis = 1000L,
        baseMotoHours = 342.5,
      )
    val ord =
      ProductionOrderEntity(
        id = "ord-1",
        machineId = "m-1",
        partCode = "Корпус-12",
        programNumber = "O0888",
        setupNotes = "Тиски 160",
        drawingPhotoPath = "/tmp/ord_drw.jpg",
        setupTargetMin = 35,
      )
    val mntLocal =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-1",
        machineId = "m-1",
        machineCode = "ЧПУ-01",
        title = "Замена фильтра",
        intervalHours = 200.0,
        lastDoneMotoHours = 150.0,
        version = 1L,
        updatedAt = 1000L,
        synced = false,
      )
    val mntRemoteNewer = mntLocal.copy(lastDoneMotoHours = 342.5, version = 2L, updatedAt = 2000L, synced = false)

    val snap = WorkshopSnapshot(machines = listOf(m), productionOrders = listOf(ord), maintenanceTasks = listOf(mntLocal))
    val pending = PendingSyncSummary.fromData(maintenanceTasks = listOf(mntLocal))
    assertEquals(1, pending.maintenanceTasks)
    assertEquals(1, pending.total)

    val merged =
      SyncMergeEngine.merge(
        local = snap,
        remote = WorkshopSnapshot(maintenanceTasks = listOf(mntRemoteNewer)),
      )
    assertEquals(1, merged.snapshot.maintenanceTasks.size)
    assertEquals(342.5, merged.snapshot.maintenanceTasks.first().lastDoneMotoHours, 0.01)
    assertTrue(merged.snapshot.maintenanceTasks.first().synced)
    assertEquals("O0777", merged.snapshot.machines.first().programNumber)
    assertEquals(342.5, merged.snapshot.machines.first().baseMotoHours, 0.01)
    assertEquals("O0888", merged.snapshot.productionOrders.first().programNumber)
  }

  @Test
  fun toolAndMaintenanceAlertEngine_triggersBelow10PctLifeAndDeduplicatesWithEscalation() {
    val now = 2_000_000_000L
    // Insert limit = 120 parts. At 105 parts -> wearPct = 87.5% -> remaining = 12.5% (>=10% -> no alert)
    val machineSafe =
      MachineEntity(
        id = "m-safe",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        workshop = "Цех 1",
        completedQty = 105,
        cycleTimeSec = 30,
        elapsedRunMillis = 3_600_000L, // 1.0 h
        baseMotoHours = 100.0, // total 101.0 m/h
      )
    // At 112 parts -> wearPct = 93.33% -> remaining = 6.67% (<10% -> triggers alert!)
    val machineCritical =
      machineSafe.copy(
        id = "m-crit",
        code = "ЧПУ-02",
        completedQty = 112,
      )
    val insert =
      InventoryItemEntity(
        id = "inv-ins",
        sku = "CNMG-12",
        name = "Пластина CNMG",
        category = InventoryCategory.INSERT.name,
        quantity = 10.0,
      )
    val mvSafe =
      InventoryMovementEntity(
        id = "mv-1",
        itemId = "inv-ins",
        itemName = "Пластина CNMG",
        type = MovementType.ISSUE.name,
        quantityDelta = -1.0,
        balanceAfter = 10.0,
        machineId = "m-safe",
        machineCode = "ЧПУ-01",
        createdAt = now - 3_600_000L * 2,
      )
    val mvCrit =
      mvSafe.copy(
        id = "mv-2",
        machineId = "m-crit",
        machineCode = "ЧПУ-02",
      )

    val taskDueSoon =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-1",
        machineId = "m-safe",
        machineCode = "ЧПУ-01",
        title = "Замена фильтра СОЖ",
        category = "СОЖ / Фильтры",
        intervalHours = 50.0,
        warningBeforeHours = 10.0,
        lastDoneMotoHours = 56.0, // due at 106 -> 5h left <= 10h -> DUE_SOON
        lastDoneAt = 1_000L,
      )
    val taskOk =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-2",
        machineId = "m-safe",
        machineCode = "ЧПУ-01",
        title = "Проверка шпинделя",
        intervalHours = 500.0,
        warningBeforeHours = 25.0,
        lastDoneMotoHours = 80.0, // due at 580 -> OK
        lastDoneAt = 1_000L,
      )

    val eval =
      com.example.domain.ToolAndMaintenanceAlertEngine.evaluateAll(
        machines = listOf(machineSafe, machineCritical),
        inventoryItems = listOf(insert),
        movements = listOf(mvSafe, mvCrit),
        maintenanceTasks = listOf(taskDueSoon, taskOk),
        nowMillis = now,
      )
    assertEquals(1, eval.toolAlerts.size)
    assertEquals("m-crit", eval.toolAlerts[0].forecast.machineId)
    assertTrue(eval.toolAlerts[0].remainingLifePct < 10.0)
    assertEquals(1, eval.maintenanceAlerts.size)
    assertEquals("mnt-1", eval.maintenanceAlerts[0].evaluated.task.id)
    assertEquals(com.example.domain.MaintenanceStatus.DUE_SOON, eval.maintenanceAlerts[0].evaluated.status)

    // Initial filter: both Push and Telegram see pending alerts
    val pushFirst =
      com.example.domain.ToolAndMaintenanceAlertEngine.filterPendingForChannel(
        com.example.domain.ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
        eval,
        emptyMap(),
        now,
      )
    assertEquals(1, pushFirst.toolAlerts.size)
    assertEquals(1, pushFirst.maintenanceAlerts.size)

    // Record sent timestamps -> within cooldown window no duplicate fires on Push, while TG remains pending
    val sentMap =
      mapOf(
        com.example.domain.ToolAndMaintenanceAlertEngine.scopedKey(
          com.example.domain.ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
          eval.toolAlerts[0].key,
        ) to now,
        com.example.domain.ToolAndMaintenanceAlertEngine.scopedKey(
          com.example.domain.ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
          eval.maintenanceAlerts[0].key,
        ) to now,
      )
    val pushRetrySoon =
      com.example.domain.ToolAndMaintenanceAlertEngine.filterPendingForChannel(
        com.example.domain.ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
        eval,
        sentMap,
        now + 60_000L,
      )
    assertTrue(pushRetrySoon.isEmpty)

    val tgFirst =
      com.example.domain.ToolAndMaintenanceAlertEngine.filterPendingForChannel(
        com.example.domain.ToolAndMaintenanceAlertEngine.CHANNEL_TELEGRAM,
        eval,
        sentMap,
        now + 60_000L,
      )
    assertEquals(1, tgFirst.toolAlerts.size)
    assertEquals(1, tgFirst.maintenanceAlerts.size)

    // Escalate DUE_SOON -> OVERDUE (+6h moto-hours): new key bypasses DUE_SOON cooldown immediately
    val machineOverdue = machineSafe.copy(baseMotoHours = 107.0) // total 108.0 > 106.0 -> OVERDUE
    val evalEscalated =
      com.example.domain.ToolAndMaintenanceAlertEngine.evaluateAll(
        machines = listOf(machineOverdue, machineCritical),
        inventoryItems = listOf(insert),
        movements = listOf(mvSafe, mvCrit),
        maintenanceTasks = listOf(taskDueSoon, taskOk),
        nowMillis = now + 60_000L,
      )
    val pushEscalated =
      com.example.domain.ToolAndMaintenanceAlertEngine.filterPendingForChannel(
        com.example.domain.ToolAndMaintenanceAlertEngine.CHANNEL_PUSH,
        evalEscalated,
        sentMap,
        now + 60_000L,
      )
    assertEquals(0, pushEscalated.toolAlerts.size)
    assertEquals(1, pushEscalated.maintenanceAlerts.size)
    assertEquals(com.example.domain.MaintenanceStatus.OVERDUE, pushEscalated.maintenanceAlerts[0].evaluated.status)

    // Issuing a fresh tool resets lastIssuedAt -> alert key drops and clears during pruning
    val mvNewTool = mvCrit.copy(id = "mv-3", createdAt = now + 120_000L)
    val evalNewTool =
      com.example.domain.ToolAndMaintenanceAlertEngine.evaluateAll(
        machines = listOf(machineSafe, machineCritical.copy(completedQty = 5)),
        inventoryItems = listOf(insert),
        movements = listOf(mvSafe, mvNewTool),
        maintenanceTasks = listOf(taskOk),
        nowMillis = now + 120_000L,
      )
    assertTrue(evalNewTool.toolAlerts.isEmpty())
    assertTrue(evalNewTool.maintenanceAlerts.isEmpty())
    val pruned =
      com.example.domain.ToolAndMaintenanceAlertEngine.pruneCooldowns(
        sentMap,
        evalNewTool.activeKeys,
        now + 120_000L,
      )
    assertTrue(pruned.isEmpty())
  }

  @Test
  fun telegramBotFormatter_formatsToolLifeAndMaintenanceAlertsSafely() {
    val forecast =
      com.example.domain.ToolWearForecastItem(
        itemId = "inv-1",
        itemName = "Фреза <Ø10>",
        sku = "EM&10",
        category = InventoryCategory.END_MILL,
        machineId = "m-1",
        machineCode = "ЧПУ-03",
        workshop = "Цех 1",
        partsUsed = 205,
        partsLimit = 220,
        hoursUsed = 5.6,
        hoursLimit = 6.0,
        wearPct = 93.2,
        remainingParts = 15,
        remainingHours = 0.4,
        estimatedReplaceInHours = 0.4,
        lastIssuedAt = 1_000L,
        level = com.example.domain.ToolWearLevel.CRITICAL,
      )
    val toolHtml = com.example.domain.TelegramBotFormatter.formatToolLifeAlert(forecast, 6.8, AppLanguage.RU)
    assertTrue(toolHtml.contains("<10%"))
    assertTrue(toolHtml.contains("Фреза &lt;Ø10&gt;"))
    assertTrue(toolHtml.contains("EM&amp;10"))
    assertTrue(toolHtml.contains("6.8%"))
    assertFalse(toolHtml.contains("₽"))

    val ev =
      com.example.domain.EvaluatedMaintenanceTask(
        task =
          com.example.data.MaintenanceTaskEntity(
            id = "mnt-9",
            machineId = "m-1",
            machineCode = "ЧПУ-03",
            title = "Замена <масла>",
            category = "Шпиндель",
            intervalHours = 200.0,
            lastDoneMotoHours = 100.0,
            notes = "Проверить сальник",
          ),
        currentMotoHours = 305.5,
        elapsedSinceDoneHours = 205.5,
        nextDueMotoHours = 300.0,
        remainingHours = -5.5,
        progressFraction = 1.0f,
        status = com.example.domain.MaintenanceStatus.OVERDUE,
      )
    val maintHtml = com.example.domain.TelegramBotFormatter.formatMaintenanceAlert(ev, AppLanguage.UK)
    assertTrue(maintHtml.contains("ПРОСТРОЧЕНО"))
    assertTrue(maintHtml.contains("Замена &lt;масла&gt;"))
    assertTrue(maintHtml.contains("+5.5"))
    assertFalse(maintHtml.contains("₽"))
  }

  @Test
  fun syncMergeEngine_mergesTechCardsByVersionAndTimestamp() {
    val localOld =
      com.example.data.TechCardEntity(
        id = "tc-10",
        partCode = "Вал-10",
        programNumber = "O0010",
        programVersion = "1.0",
        isActiveVersion = true,
        updatedAt = 1_000L,
        version = 1L,
        synced = false,
      )
    val remoteNewer =
      localOld.copy(
        programVersion = "1.1",
        setupNotes = "Обновлена подача",
        updatedAt = 2_000L,
        version = 2L,
        synced = false,
      )
    val remoteArchived =
      com.example.data.TechCardEntity(
        id = "tc-10-arch",
        partCode = "Вал-10",
        programNumber = "O0010",
        programVersion = "0.9",
        isActiveVersion = false,
        updatedAt = 500L,
        version = 1L,
        synced = false,
      )

    val summary = PendingSyncSummary.fromData(techCards = listOf(localOld, remoteArchived))
    assertEquals(2, summary.techCards)
    assertEquals(2, summary.total)

    val report =
      SyncMergeEngine.merge(
        local = WorkshopSnapshot(techCards = listOf(localOld)),
        remote = WorkshopSnapshot(techCards = listOf(remoteNewer, remoteArchived)),
      )
    assertEquals(2, report.techCardsMerged)
    assertEquals(2, report.snapshot.techCards.size)
    // Active version sorted ahead of archived for the same partCode
    assertEquals("tc-10", report.snapshot.techCards[0].id)
    assertEquals("1.1", report.snapshot.techCards[0].programVersion)
    assertTrue(report.snapshot.techCards[0].synced)
    assertFalse(report.snapshot.techCards[1].isActiveVersion)
    assertTrue(report.snapshot.techCards[1].synced)
  }

  @Test
  fun planningAndMaintenanceEngine_computeNextStop_picksNearestBetweenBarAndSeries() {
    // Case 1: Bar runs out before series ends -> BAR_EMPTY, critical (2 parts * 60s = 120s <= 3min)
    val barFirst =
      MachineEntity(
        id = "m-bar",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        currentOrder = "Вал-10",
        targetQty = 50,
        completedQty = 10, // 40 series parts left
        cycleTimeSec = 60,
        barStockEnabled = true,
        barLengthMm = 1000.0,
        partLengthMm = 47.0,
        cutoffMm = 3.0, // pitch = 50mm
        barRemainingMm = 120.0, // floor(120/50) = 2 parts left
      )
    val barStop = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(barFirst)
    assertEquals(com.example.domain.NextStopReason.BAR_EMPTY, barStop.reason)
    assertEquals(2, barStop.remainingParts)
    assertEquals(120L, barStop.remainingSec)
    assertEquals(2, barStop.barPartsLeft)
    assertEquals(40, barStop.seriesPartsLeft)
    assertTrue(barStop.isUrgent)
    assertTrue(barStop.isCritical)

    // Case 2: Series ends before bar runs out -> SERIES_END, urgent (6 parts * 60s = 360s <= 15min, not critical)
    val seriesFirst = barFirst.copy(completedQty = 44, barRemainingMm = 900.0) // 6 series vs 18 bar
    val seriesStop = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(seriesFirst)
    assertEquals(com.example.domain.NextStopReason.SERIES_END, seriesStop.reason)
    assertEquals(6, seriesStop.remainingParts)
    assertEquals(360L, seriesStop.remainingSec)
    assertTrue(seriesStop.isUrgent)
    assertFalse(seriesStop.isCritical)

    // Case 3: Bar disabled, long series remaining -> SERIES_END, not urgent
    val noBar =
      barFirst.copy(
        barStockEnabled = false,
        targetQty = 100,
        completedQty = 20,
        cycleTimeSec = 60,
      )
    val noBarStop = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(noBar)
    assertEquals(com.example.domain.NextStopReason.SERIES_END, noBarStop.reason)
    assertEquals(80, noBarStop.remainingParts)
    assertEquals(4800L, noBarStop.remainingSec)
    assertNull(noBarStop.barPartsLeft)
    assertFalse(noBarStop.isUrgent)
    assertFalse(noBarStop.isCritical)

    // Case 4: No order and bar disabled -> NONE
    val idle =
      MachineEntity(
        id = "m-idle",
        code = "ЧПУ-09",
        name = "Idle",
        machineType = "Токарный",
        currentOrder = "",
        targetQty = 0,
        barStockEnabled = false,
      )
    val noneStop = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(idle)
    assertEquals(com.example.domain.NextStopReason.NONE, noneStop.reason)
    assertEquals(0, noneStop.remainingParts)
    assertEquals(0L, noneStop.remainingSec)
    assertFalse(noneStop.isUrgent)
    assertFalse(noneStop.isCritical)
  }

  @Test
  fun telegramBotFormatter_formatMachineDetail_escapesHtmlAndIncludesKeyMetrics() {
    val now = 2_000_000_000L
    val machine =
      MachineEntity(
        id = "m-1",
        code = "ЧПУ<01>",
        name = "Haas & Co",
        workshop = "Цех <A>",
        machineType = "Токарный",
        status = MachineStatus.PAUSED.name,
        currentDowntimeReasonCode = 2,
        currentOrder = "Вал & Шпиндель",
        targetQty = 100,
        completedQty = 40,
        scrapQty = 3,
        cycleTimeSec = 60,
        elapsedRunMillis = 3_600_000L,
        baseMotoHours = 120.0,
        barStockEnabled = true,
        barLengthMm = 1000.0,
        partLengthMm = 47.0,
        cutoffMm = 3.0,
        barRemainingMm = 260.0, // 5 parts left < 60 series parts -> BAR_EMPTY
        barTotalCount = 4,
        autoPauseOnLowBar = true,
        programNumber = "O<100>",
        setupNotes = "G54 & патрон",
        setupTargetMin = 20,
      )
    val overdue =
      com.example.domain.EvaluatedMaintenanceTask(
        task =
          com.example.data.MaintenanceTaskEntity(
            id = "mnt-1",
            machineId = "m-1",
            machineCode = "ЧПУ<01>",
            title = "Замена <масла>",
            category = "Шпиндель",
            intervalHours = 100.0,
            lastDoneMotoHours = 10.0,
          ),
        currentMotoHours = 121.0,
        elapsedSinceDoneHours = 111.0,
        nextDueMotoHours = 110.0,
        remainingHours = -11.0,
        progressFraction = 1f,
        status = com.example.domain.MaintenanceStatus.OVERDUE,
      )

    val htmlRu =
      com.example.domain.TelegramBotFormatter.formatMachineDetail(
        machine = machine,
        operatorName = "Петров <И.>",
        queuedOrdersCount = 2,
        openSosCount = 1,
        evaluatedMaint = listOf(overdue),
        nowMillis = now,
        lang = AppLanguage.RU,
        senderName = "Мастер & Админ",
      )
    assertTrue(htmlRu.contains("ЧПУ&lt;01&gt;"))
    assertTrue(htmlRu.contains("Haas &amp; Co"))
    assertTrue(htmlRu.contains("Цех &lt;A&gt;"))
    assertTrue(htmlRu.contains("Петров &lt;И.&gt;"))
    assertTrue(htmlRu.contains("Вал &amp; Шпиндель"))
    assertTrue(htmlRu.contains("До конца прутка"))
    assertTrue(htmlRu.contains("автопауза"))
    assertTrue(htmlRu.contains("O&lt;100&gt;"))
    assertTrue(htmlRu.contains("G54 &amp; патрон"))
    assertTrue(htmlRu.contains("121.0 м/ч"))
    assertTrue(htmlRu.contains("Замена &lt;масла&gt;"))
    assertTrue(htmlRu.contains("ПРОСРОЧЕНО"))
    assertTrue(htmlRu.contains("Очередь заказов"))
    assertTrue(htmlRu.contains("Мастер &amp; Админ"))
    assertFalse(htmlRu.contains("₽"))

    val htmlUk =
      com.example.domain.TelegramBotFormatter.formatMachineDetail(
        machine = machine,
        operatorName = "Коваленко",
        queuedOrdersCount = 0,
        openSosCount = 0,
        evaluatedMaint = emptyList(),
        nowMillis = now,
        lang = AppLanguage.UK,
      )
    assertTrue(htmlUk.contains("До кінця прутка"))
    assertTrue(htmlUk.contains("121.0 м/г"))
    assertFalse(htmlUk.contains("₽"))
  }

  @Test
  fun shiftScheduleHelper_resolvesCurrentWorkshopShiftDayNightAndOvernight() {
    val zone = java.time.ZoneId.systemDefault()
    val monDayMillis = java.time.LocalDateTime.of(2026, 12, 28, 10, 30).atZone(zone).toInstant().toEpochMilli()
    val dayShift = com.example.domain.ShiftScheduleHelper.resolveCurrentWorkshopShift(monDayMillis, AppLanguage.RU)
    assertFalse(dayShift.isNight)
    assertEquals("Д12", dayShift.shortCode)
    assertEquals("2026-12-28", dayShift.todayIso)
    assertEquals("2026-12-28", dayShift.shiftDateIso)
    assertTrue(dayShift.isWeekdayOfficeHours)
    assertEquals("См.1 · Д12 · 08–20", dayShift.headerLabel(AppLanguage.RU))
    assertEquals("Зм.1 · Д12 · 08–20", dayShift.headerLabel(AppLanguage.UK))

    val eveningNightMillis = java.time.LocalDateTime.of(2026, 12, 28, 22, 15).atZone(zone).toInstant().toEpochMilli()
    val eveningShift = com.example.domain.ShiftScheduleHelper.resolveCurrentWorkshopShift(eveningNightMillis, AppLanguage.RU)
    assertTrue(eveningShift.isNight)
    assertEquals("Н12", eveningShift.shortCode)
    assertEquals("2026-12-28", eveningShift.todayIso)
    assertEquals("2026-12-28", eveningShift.shiftDateIso)
    assertFalse(eveningShift.isWeekdayOfficeHours)

    val overnightMillis = java.time.LocalDateTime.of(2026, 12, 29, 2, 0).atZone(zone).toInstant().toEpochMilli()
    val overnightShift = com.example.domain.ShiftScheduleHelper.resolveCurrentWorkshopShift(overnightMillis, AppLanguage.UK)
    assertTrue(overnightShift.isNight)
    assertEquals("Н12", overnightShift.shortCode)
    assertEquals("2026-12-29", overnightShift.todayIso)
    assertEquals("2026-12-28", overnightShift.shiftDateIso)
    assertEquals("Зм.2 · Н12 · 20–08", overnightShift.headerLabel(AppLanguage.UK))

    val sunDayMillis = java.time.LocalDateTime.of(2026, 12, 27, 11, 0).atZone(zone).toInstant().toEpochMilli()
    val sunDayShift = com.example.domain.ShiftScheduleHelper.resolveCurrentWorkshopShift(sunDayMillis, AppLanguage.RU)
    assertFalse(sunDayShift.isNight)
    assertFalse(sunDayShift.isWeekdayOfficeHours)
  }

  @Test
  fun shiftScheduleHelper_filtersEmployeesOnShiftWithTimesheetOverride() {
    val zone = java.time.ZoneId.systemDefault()
    val empDay = EmployeeEntity(id = "e-day", fullName = "Ковалёв", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 100.0, shiftType = "SHIFT_12_DAY")
    val empNight = EmployeeEntity(id = "e-night", fullName = "Морозова", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 100.0, shiftType = "SHIFT_12_NIGHT")
    val empOffice = EmployeeEntity(id = "e-52", fullName = "Соколов", role = UserRole.ADMIN.name, pinHash = "x", hourlyRate = 150.0, shiftType = "SHIFT_5_2")
    val empInactive = EmployeeEntity(id = "e-off", fullName = "Архив", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 100.0, shiftType = "SHIFT_12_DAY", isActive = false)
    val all = listOf(empDay, empNight, empOffice, empInactive)

    val monDayShift = com.example.domain.ShiftScheduleHelper.resolveCurrentWorkshopShift(
      java.time.LocalDateTime.of(2026, 12, 28, 10, 0).atZone(zone).toInstant().toEpochMilli(),
    )
    assertEquals(
      listOf("e-day", "e-52"),
      com.example.domain.ShiftScheduleHelper.employeesOnShift(all, emptyList(), monDayShift).map { it.id },
    )

    // Timesheet overrides: e-day moved to night, e-night moved to day on 2026-12-28
    val tsOverride = listOf(
      TimesheetEntryEntity(id = "t1", employeeId = "e-day", dateIso = "2026-12-28", shiftTemplateId = "n", shiftLabel = "Н12", plannedHours = 12.0, actualHours = 12.0),
      TimesheetEntryEntity(id = "t2", employeeId = "e-night", dateIso = "2026-12-28", shiftTemplateId = "d", shiftLabel = "Д12", plannedHours = 12.0, actualHours = 12.0),
    )
    assertEquals(
      listOf("e-night", "e-52"),
      com.example.domain.ShiftScheduleHelper.employeesOnShift(all, tsOverride, monDayShift).map { it.id },
    )

    val overnightShift = com.example.domain.ShiftScheduleHelper.resolveCurrentWorkshopShift(
      java.time.LocalDateTime.of(2026, 12, 29, 3, 0).atZone(zone).toInstant().toEpochMilli(),
    )
    // Overnight at 03:00 on Dec 29 matches the Dec 28 night timesheet entry for e-day
    assertEquals(
      listOf("e-day"),
      com.example.domain.ShiftScheduleHelper.employeesOnShift(all, tsOverride, overnightShift).map { it.id },
    )
  }

  @Test
  fun shiftScheduleHelper_fourBrigadeCycleRotatesWithNoGaps() {
    val anchor = com.example.domain.ShiftScheduleHelper.DEFAULT_CYCLE_ANCHOR
    val expected = listOf(
      com.example.domain.BrigadeDayPhase.DAY,
      com.example.domain.BrigadeDayPhase.NIGHT,
      com.example.domain.BrigadeDayPhase.RECOVERY,
      com.example.domain.BrigadeDayPhase.OFF,
    )
    for (offset in 0L until 8L) {
      val date = anchor.plusDays(offset)
      val summary = com.example.domain.ShiftScheduleHelper.resolveDayScheduleSummary(date, anchor)
      val rotating = com.example.domain.ShiftBrigade.rotatingBrigades.map { summary[it] }
      assertEquals(1, rotating.count { it == com.example.domain.BrigadeDayPhase.DAY })
      assertEquals(1, rotating.count { it == com.example.domain.BrigadeDayPhase.NIGHT })
      assertEquals(1, rotating.count { it == com.example.domain.BrigadeDayPhase.RECOVERY })
      assertEquals(1, rotating.count { it == com.example.domain.BrigadeDayPhase.OFF })
      val officeExpected =
        if (date.dayOfWeek.value in 1..5) com.example.domain.BrigadeDayPhase.OFFICE_5_2
        else com.example.domain.BrigadeDayPhase.OFF
      assertEquals(officeExpected, summary[com.example.domain.ShiftBrigade.SHIFT_5_2])
    }
    // Brigade 1 must progress Day → Night → Recovery → Off → Day
    val b1Cycle = (0L until 4L).map {
      com.example.domain.ShiftScheduleHelper.resolveBrigadePhase(
        com.example.domain.ShiftBrigade.BRIGADE_1,
        anchor.plusDays(it),
        anchor,
      )
    }
    assertEquals(expected, b1Cycle)
  }

  @Test
  fun planningEngine_computeNextStopTicksLiveWithNowMillis() {
    val t0 = 1_000_000_000L
    val running = MachineEntity(
      id = "m-live",
      code = "ЧПУ-01",
      name = "Haas",
      machineType = "Токарный",
      status = MachineStatus.RUNNING.name,
      targetQty = 10,
      completedQty = 5,
      cycleTimeSec = 60,
      lastTickMillis = t0,
      barStockEnabled = false,
    )
    val stopAtT0 = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(running, t0)
    val stopAtT10 = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(running, t0 + 10_000L)
    assertEquals(300L, stopAtT0.remainingSec)
    assertEquals(290L, stopAtT10.remainingSec)
    assertTrue(stopAtT10.progressFraction > stopAtT0.progressFraction)

    val paused = running.copy(status = MachineStatus.PAUSED.name)
    val pausedStop = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(paused, t0 + 25_000L)
    assertEquals(300L, pausedStop.remainingSec)
  }

  @Test
  fun qualityToleranceEngine_evaluateRunningMachinesOtkSortsAndClassifies() {
    val now = 10_000_000_000L
    val mOk = MachineEntity(id = "m-ok", code = "ЧПУ-01", name = "A", machineType = "T", status = MachineStatus.RUNNING.name)
    val mWarn = MachineEntity(id = "m-warn", code = "ЧПУ-02", name = "B", machineType = "T", status = MachineStatus.RUNNING.name)
    val mOver = MachineEntity(id = "m-over", code = "ЧПУ-03", name = "C", machineType = "T", status = MachineStatus.RUNNING.name)
    val mNever = MachineEntity(id = "m-never", code = "ЧПУ-04", name = "D", machineType = "T", status = MachineStatus.RUNNING.name)
    val mPaused = MachineEntity(id = "m-paused", code = "ЧПУ-05", name = "E", machineType = "T", status = MachineStatus.PAUSED.name)

    val inspections = listOf(
      com.example.data.QualityInspectionEntity(id = "q1", machineId = "m-ok", machineCode = "ЧПУ-01", workshop = "Ц1", partCode = "P", batchCode = "B", inspectorName = "OTK", verdict = "PASS", measurementsJson = "[]", createdAt = now - 1_800_000L), // 30m -> OK
      com.example.data.QualityInspectionEntity(id = "q2", machineId = "m-warn", machineCode = "ЧПУ-02", workshop = "Ц1", partCode = "P", batchCode = "B", inspectorName = "OTK", verdict = "PASS", measurementsJson = "[]", createdAt = now - 5_400_000L), // 90m -> WARNING
      com.example.data.QualityInspectionEntity(id = "q3", machineId = "m-over", machineCode = "ЧПУ-03", workshop = "Ц1", partCode = "P", batchCode = "B", inspectorName = "OTK", verdict = "PASS", measurementsJson = "[]", createdAt = now - 7_500_000L), // 125m -> OVERDUE
    )

    val res = com.example.domain.QualityToleranceEngine.evaluateRunningMachinesOtk(
      machines = listOf(mOk, mWarn, mOver, mNever, mPaused),
      inspections = inspections,
      nowMillis = now,
    )
    assertEquals(listOf("m-never", "m-over", "m-warn", "m-ok"), res.map { it.machine.id })
    assertEquals(com.example.domain.OtkTimerLevel.OVERDUE, res[0].level)
    assertEquals(null, res[0].elapsedSinceCheckSec)
    assertEquals(com.example.domain.OtkTimerLevel.OVERDUE, res[1].level)
    assertEquals(7_500L, res[1].elapsedSinceCheckSec)
    assertEquals(com.example.domain.OtkTimerLevel.WARNING, res[2].level)
    assertEquals(com.example.domain.OtkTimerLevel.OK, res[3].level)
  }

  @Test
  fun payrollCalculator_calculateByBrigadeSeparatesOperatorsSettersAndMonth() {
    val op1 = EmployeeEntity(id = "op1", fullName = "Оператор 1", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 200.0, shiftType = "BRIGADE_1")
    val set1 = EmployeeEntity(id = "set1", fullName = "Наладчик 1", role = UserRole.SETTER.name, pinHash = "x", hourlyRate = 300.0, shiftType = "BRIGADE_1")
    val op2 = EmployeeEntity(id = "op2", fullName = "Оператор 2", role = UserRole.OPERATOR.name, pinHash = "x", hourlyRate = 250.0, shiftType = "BRIGADE_2")
    val admin5 = EmployeeEntity(id = "adm5", fullName = "Админ 5", role = UserRole.ADMIN.name, pinHash = "x", hourlyRate = 400.0, shiftType = "SHIFT_5_2")

    val entries = listOf(
      TimesheetEntryEntity(id = "op1_2026-12-01", employeeId = "op1", dateIso = "2026-12-01", shiftTemplateId = "s", shiftLabel = "Д12", plannedHours = 12.0, actualHours = 10.0),
      TimesheetEntryEntity(id = "set1_2026-12-01", employeeId = "set1", dateIso = "2026-12-01", shiftTemplateId = "s", shiftLabel = "Д12", plannedHours = 12.0, actualHours = 8.0),
      TimesheetEntryEntity(id = "op2_2026-12-01", employeeId = "op2", dateIso = "2026-12-01", shiftTemplateId = "s", shiftLabel = "Н12", plannedHours = 12.0, actualHours = 12.0),
      TimesheetEntryEntity(id = "adm5_2026-12-01", employeeId = "adm5", dateIso = "2026-12-01", shiftTemplateId = "s", shiftLabel = "5/2", plannedHours = 8.0, actualHours = 8.0),
      // Previous month entry must be ignored
      TimesheetEntryEntity(id = "op1_2026-11-30", employeeId = "op1", dateIso = "2026-11-30", shiftTemplateId = "s", shiftLabel = "Д12", plannedHours = 12.0, actualHours = 12.0),
    )

    val byBrigade = com.example.domain.PayrollCalculator.calculateByBrigade(
      employees = listOf(op1, set1, op2, admin5),
      entries = entries,
      monthPrefix = "2026-12",
      config = WorkshopConfig(),
    )
    assertEquals(5, byBrigade.size)

    val b1 = byBrigade.first { it.brigade == com.example.domain.ShiftBrigade.BRIGADE_1 }
    assertEquals(2000.0, b1.operatorPay, 0.01)
    assertEquals(2400.0, b1.setterPay, 0.01)
    assertEquals(0.0, b1.otherPay, 0.01)
    assertEquals(1, b1.operatorCount)
    assertEquals(1, b1.setterCount)

    val b2 = byBrigade.first { it.brigade == com.example.domain.ShiftBrigade.BRIGADE_2 }
    assertEquals(3000.0, b2.operatorPay, 0.01)
    assertEquals(0.0, b2.setterPay, 0.01)

    val b5 = byBrigade.first { it.brigade == com.example.domain.ShiftBrigade.SHIFT_5_2 }
    assertEquals(3200.0, b5.otherPay, 0.01)
    assertEquals(0.0, b5.operatorAndSetterPay, 0.01)
  }

  @Test
  fun syncMergeEngine_mergesDowntimesDefectsTimesheetsCommutatively() {
    val dtOpen = DowntimeEventEntity(
      id = "dt-1", machineId = "m1", machineCode = "ЧПУ-01", reasonCode = 2,
      reasonLabel = "Инструмент", note = "Замена пластины", startedAt = 1000L, endedAt = null, durationSec = 0L, synced = false,
    )
    val dtClosed = dtOpen.copy(endedAt = 2200L, durationSec = 1200L, note = "", synced = false)

    val dfBase = DefectRecordEntity(
      id = "df-1", machineId = "m1", machineCode = "ЧПУ-01", partCode = "A1",
      qty = 2, reason = "Резьба", note = "", operatorName = "Іван", operationName = "OP-10", toolRef = "", photoPath = "", createdAt = 5000L, synced = false,
    )
    val dfEnriched = dfBase.copy(note = "Скол кромки", toolRef = "T04", photoPath = "/tmp/p.jpg", operationName = "", synced = false)

    val tsA = TimesheetEntryEntity(
      id = "op1_2026-12-01", employeeId = "op1", dateIso = "2026-12-01", shiftTemplateId = "s", shiftLabel = "Д12",
      plannedHours = 12.0, actualHours = 10.0, note = "Device A", updatedAt = 9000L, updatedByDeviceId = "dev-A", version = 2L, synced = false,
    )
    val tsB = tsA.copy(actualHours = 12.0, note = "", updatedByDeviceId = "dev-B", synced = false)

    val snapA = com.example.sync.WorkshopSnapshot(downtimes = listOf(dtOpen), defects = listOf(dfBase), timesheets = listOf(tsA))
    val snapB = com.example.sync.WorkshopSnapshot(downtimes = listOf(dtClosed), defects = listOf(dfEnriched), timesheets = listOf(tsB))

    val ab = com.example.sync.SyncMergeEngine.merge(snapA, snapB)
    val ba = com.example.sync.SyncMergeEngine.merge(snapB, snapA)

    // Commutative convergence regardless of sync order
    assertEquals(ab.snapshot.downtimes, ba.snapshot.downtimes)
    assertEquals(ab.snapshot.defects, ba.snapshot.defects)
    assertEquals(ab.snapshot.timesheets, ba.snapshot.timesheets)

    // Downtime closed beats open and preserves non-blank note
    val mergedDt = ab.snapshot.downtimes.single()
    assertEquals(2200L, mergedDt.endedAt)
    assertEquals(1200L, mergedDt.durationSec)
    assertEquals("Замена пластины", mergedDt.note)
    assertTrue(mergedDt.synced)

    // Defect fills missing metadata from both copies
    val mergedDf = ab.snapshot.defects.single()
    assertEquals("Скол кромки", mergedDf.note)
    assertEquals("OP-10", mergedDf.operationName)
    assertEquals("T04", mergedDf.toolRef)
    assertEquals("/tmp/p.jpg", mergedDf.photoPath)

    // Timesheet tie-break is deterministic (dev-B > dev-A) and preserves note
    val mergedTs = ab.snapshot.timesheets.single()
    assertEquals("dev-B", mergedTs.updatedByDeviceId)
    assertEquals(12.0, mergedTs.actualHours, 0.001)
    assertEquals("Device A", mergedTs.note)
    assertTrue(ab.conflictsResolved >= 3)
  }

  @Test
  fun syncMergeEngine_recordsConflictJournalEntriesWithRules() {
    val mLocal =
      MachineEntity(
        id = "m1",
        code = "ЧПУ-01",
        name = "Токарный",
        workshop = "Цех 1",
        machineType = "Токарный",
        status = MachineStatus.PAUSED.name,
        completedQty = 10,
        updatedAt = 2000L,
        updatedByDeviceId = "dev-a",
        version = 1L,
      )
    val mRemote = mLocal.copy(status = MachineStatus.RUNNING.name, completedQty = 15, updatedByDeviceId = "dev-b")

    val dtOpen =
      DowntimeEventEntity(
        id = "dt-conflict-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        reasonCode = 2,
        reasonLabel = "Инструмент",
        note = "Локальная заметка",
        startedAt = 1000L,
        endedAt = null,
        durationSec = 0L,
      )
    val dtClosed = dtOpen.copy(endedAt = 1600L, durationSec = 600L, note = "")

    val dfA =
      DefectRecordEntity(
        id = "df-conflict-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        partCode = "A1",
        qty = 2,
        reason = "Резьба",
        note = "",
        toolRef = "T04",
        createdAt = 5000L,
      )
    val dfB = dfA.copy(note = "Удаленная заметка", toolRef = "")

    val sosOpen =
      SosAlertEntity(
        id = "sos-1",
        machineId = "m1",
        machineName = "ЧПУ-01",
        category = SosCategory.TOOL.name,
        message = "Сломан резец",
        requestedByEmployeeId = "emp-1",
        requestedByName = "Иван",
        createdAt = 3000L,
        status = SosStatus.OPEN.name,
      )
    val sosResolved = sosOpen.copy(status = SosStatus.RESOLVED.name, resolvedAt = 4000L)

    val report =
      SyncMergeEngine.merge(
        WorkshopSnapshot(
          machines = listOf(mLocal),
          downtimes = listOf(dtOpen),
          defects = listOf(dfA),
          sosAlerts = listOf(sosOpen),
        ),
        WorkshopSnapshot(
          machines = listOf(mRemote),
          downtimes = listOf(dtClosed),
          defects = listOf(dfB),
          sosAlerts = listOf(sosResolved),
        ),
      )

    assertTrue(report.conflictsResolved >= 4)
    assertEquals(report.conflictsResolved, report.conflicts.size)
    assertTrue(report.conflicts.any { it.entityType == "machine" && it.resolutionRule == "TIE_BREAK" && it.winnerDeviceId == "dev-b" })
    assertTrue(report.conflicts.any { it.entityType == "downtime" && it.resolutionRule == "CLOSED_WINS" })
    assertTrue(report.conflicts.any { it.entityType == "defect" && it.resolutionRule == "UUID_MERGE" })
    assertTrue(report.conflicts.any { it.entityType == "sos" && it.resolutionRule == "SOS_MONOTONIC" && it.entityId == "ЧПУ-01" })
  }

  @Test
  fun telegramDailyShiftDigest_formatsShiftPayrollOtkAndParsesCommand() {
    assertEquals(com.example.domain.TelegramBotCommand.Digest, com.example.domain.TelegramBotFormatter.parseCommand("/digest"))
    assertEquals(com.example.domain.TelegramBotCommand.Digest, com.example.domain.TelegramBotFormatter.parseCommand("сводка"))

    val dateIso = "2026-12-29"
    val now =
      java.time.LocalDate.parse(dateIso)
        .atTime(20, 0)
        .atZone(java.time.ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    val empOp =
      EmployeeEntity(
        id = "emp-op-1",
        fullName = "Ковалёв Андрей",
        role = UserRole.OPERATOR.name,
        shiftType = "Смена 1",
        hourlyRate = 200.0,
        pinHash = "h",
        isActive = true,
      )
    val empSetter =
      EmployeeEntity(
        id = "emp-set-1",
        fullName = "Лисенко Игорь",
        role = UserRole.SETTER.name,
        shiftType = "Смена 1",
        hourlyRate = 250.0,
        pinHash = "h",
        isActive = true,
      )
    val m1 =
      MachineEntity(
        id = "m1",
        code = "ЧПУ-01",
        name = "Токарный 1",
        workshop = "Цех 1",
        machineType = "Токарный",
        status = MachineStatus.RUNNING.name,
        targetQty = 100,
        completedQty = 65,
        scrapQty = 2,
      )
    val dt =
      DowntimeEventEntity(
        id = "dt-day-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        reasonCode = 2,
        reasonLabel = "Инструмент",
        startedAt = now - 1_800_000L,
        endedAt = now - 600_000L,
        durationSec = 1200L,
      )
    val df =
      DefectRecordEntity(
        id = "df-day-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        partCode = "P-1",
        qty = 2,
        reason = "Размер",
        createdAt = now - 1_000_000L,
      )
    val sos =
      SosAlertEntity(
        id = "sos-day-1",
        machineId = "m1",
        machineName = "ЧПУ-01",
        category = SosCategory.QC.name,
        message = "Проверить конус",
        requestedByEmployeeId = "emp-op-1",
        requestedByName = "Ковалёв Андрей",
        createdAt = now - 900_000L,
        status = SosStatus.OPEN.name,
      )
    val tsOp =
      TimesheetEntryEntity(
        id = "emp-op-1_$dateIso",
        employeeId = "emp-op-1",
        dateIso = dateIso,
        shiftTemplateId = "d12",
        shiftLabel = "Д12",
        plannedHours = 12.0,
        actualHours = 10.0,
      )
    val tsSet =
      TimesheetEntryEntity(
        id = "emp-set-1_$dateIso",
        employeeId = "emp-set-1",
        dateIso = dateIso,
        shiftTemplateId = "d12",
        shiftLabel = "Д12",
        plannedHours = 12.0,
        actualHours = 10.0,
      )

    val html =
      com.example.domain.TelegramBotFormatter.formatDailyShiftDigest(
        workshopName = "Цех ЧПУ №1",
        dateIso = dateIso,
        machines = listOf(m1),
        downtimes = listOf(dt),
        defects = listOf(df),
        sosAlerts = listOf(sos),
        employees = listOf(empOp, empSetter),
        timesheets = listOf(tsOp, tsSet),
        inspections = emptyList(),
        config = WorkshopConfig(workshopName = "Цех ЧПУ №1", language = AppLanguage.RU),
        nowMillis = now,
        conflictsResolvedToday = 3,
      )

    assertTrue(html.contains("Итоговая сводка смен"))
    assertTrue(html.contains(dateIso))
    assertTrue(html.contains("65 / 100"))
    assertTrue(html.contains("См.1"))
    assertTrue(html.contains("₴"))
    assertTrue(html.contains("Решено конфликтов синхр.: <b>3</b>"))
    assertTrue(html.contains("ОТК > 2 ч: <b>1</b>"))
  }

  @Test
  fun pendingSyncSummary_computesSyncedProgressFractionCorrectly() {
    val summary =
      PendingSyncSummary.fromData(
        downtimes =
          listOf(
            DowntimeEventEntity(
              id = "d1", machineId = "m1", machineCode = "ЧПУ-01",
              reasonCode = 1, reasonLabel = "Переналадка", startedAt = 1000L, synced = true,
            ),
            DowntimeEventEntity(
              id = "d2", machineId = "m1", machineCode = "ЧПУ-01",
              reasonCode = 5, reasonLabel = "Поломка / ремонт", startedAt = 2000L, synced = false,
            ),
          ),
        defects =
          listOf(
            DefectRecordEntity(
              id = "f1", machineId = "m1", machineCode = "ЧПУ-01",
              partCode = "A1", qty = 1, reason = "Скол", createdAt = 3000L, synced = true,
            ),
            DefectRecordEntity(
              id = "f2", machineId = "m1", machineCode = "ЧПУ-01",
              partCode = "A2", qty = 1, reason = "Резьба", createdAt = 4000L, synced = true,
            ),
          ),
      )

    assertEquals(4, summary.totalTracked)
    assertEquals(1, summary.total)
    assertEquals(0.75f, summary.syncedProgressFraction(), 0.001f)
    // Extra outbox queue count (2 > 1) lowers visible progress to 2/4 = 0.50
    assertEquals(0.50f, summary.syncedProgressFraction(extraPendingQueueCount = 2), 0.001f)
  }

  @Test
  fun telegramServerAlarmAndSosReports_formatRichHtmlAlerts() {
    val machine =
      MachineEntity(
        id = "m1",
        code = "ЧПУ-03",
        name = "Фрезер Haas",
        workshop = "Цех 1",
        machineType = "Фрезерный",
        status = MachineStatus.ALARM.name,
        currentOrder = "З-420",
        targetQty = 200,
        completedQty = 120,
        barStockEnabled = true,
        barLengthMm = 3000.0,
        barRemainingMm = 1500.0,
        barTotalCount = 4,
        currentDowntimeReasonCode = 5,
      )
    val downtime =
      DowntimeEventEntity(
        id = "dt-alarm",
        machineId = "m1",
        machineCode = "ЧПУ-03",
        reasonCode = 5,
        reasonLabel = "Поломка / ремонт",
        note = "Ошибка привода оси X",
        startedAt = 10_000L,
      )
    val alarmHtml =
      com.example.domain.TelegramBotFormatter.formatServerAlarmReport(
        workshopName = "Цех ЧПУ №1",
        machine = machine,
        downtime = downtime,
        operatorName = "Петренко Максим",
        nowMillis = 20_000L,
        lang = AppLanguage.RU,
        sourceLabel = "LAN / PWA клиент",
      )
    assertTrue(alarmHtml.contains("ТРЕВОГА / ALARM НА СТАНКЕ"))
    assertTrue(alarmHtml.contains("ЧПУ-03"))
    assertTrue(alarmHtml.contains("Ошибка привода оси X"))
    assertTrue(alarmHtml.contains("120/200 шт"))
    assertTrue(alarmHtml.contains("LAN / PWA клиент"))

    val sos =
      SosAlertEntity(
        id = "sos-99",
        machineId = "m1",
        machineName = "ЧПУ-03 · Фрезер Haas",
        category = SosCategory.TOOL.name,
        message = "Срочно нужен сверло 8.5 мм",
        requestedByEmployeeId = "emp-op-2",
        requestedByName = "Петренко Максим",
        createdAt = 21_000L,
        status = SosStatus.OPEN.name,
      )
    val sosHtml =
      com.example.domain.TelegramBotFormatter.formatServerSosReport(
        workshopName = "Цех ЧПУ №1",
        alert = sos,
        machine = machine,
        nowMillis = 22_000L,
        lang = AppLanguage.RU,
        sourceLabel = "LAN / PWA клиент",
      )
    assertTrue(sosHtml.contains("МГНОВЕННЫЙ ВЫЗОВ SOS"))
    assertTrue(sosHtml.contains("ЧПУ-03 · Фрезер Haas"))
    assertTrue(sosHtml.contains("Срочно нужен сверло 8.5 мм"))
    assertTrue(sosHtml.contains("Петренко Максим"))
    assertTrue(sosHtml.contains("LAN / PWA клиент"))
  }

  @Test
  fun machineEntity_liveBarConsumption_derivesRemainingMmAndCountdownFromPartLength() {
    val t0 = 5_000_000L
    // partLength = 57mm + cutoff = 3mm => 60mm/part at 60s/part => 1.0 mm/sec
    val running =
      MachineEntity(
        id = "m-bar-live",
        code = "ЧПУ-01",
        name = "Haas ST-20Y",
        machineType = "Токарный",
        status = MachineStatus.RUNNING.name,
        targetQty = 200,
        completedQty = 10,
        cycleTimeSec = 60,
        lastTickMillis = t0,
        barStockEnabled = true,
        barLengthMm = 3000.0,
        partLengthMm = 57.0,
        cutoffMm = 3.0,
        barRemainingMm = 600.0,
      )
    assertEquals(600.0, running.liveBarRemainingMm(t0), 0.01)
    assertEquals(10, running.liveBarPartsRemaining(t0))
    assertEquals(600L, running.liveBarRemainingSec(t0))
    assertEquals(0.20f, running.liveBarFillFraction(t0), 0.001f)

    // After 90 seconds running => 90mm consumed => 510mm left => 8 whole parts => 510s remaining
    val t90 = t0 + 90_000L
    assertEquals(510.0, running.liveBarRemainingMm(t90), 0.01)
    assertEquals(8, running.liveBarPartsRemaining(t90))
    assertEquals(510L, running.liveBarRemainingSec(t90))
    assertEquals(0.17f, running.liveBarFillFraction(t90), 0.001f)

    val stopAt90 = com.example.domain.PlanningAndMaintenanceEngine.computeNextStop(running, t90)
    assertEquals(com.example.domain.NextStopReason.BAR_EMPTY, stopAt90.reason)
    assertEquals(8, stopAt90.remainingParts)
    assertEquals(510L, stopAt90.remainingSec)

    // When paused, bar consumption stops advancing with time
    val paused = running.copy(status = MachineStatus.PAUSED.name)
    assertEquals(600.0, paused.liveBarRemainingMm(t90), 0.01)
    assertEquals(600L, paused.liveBarRemainingSec(t90))
  }

  @Test
  fun shiftScheduleHelper_computeBalancedBrigadeAssignments_distributesAllStaffEvenly() {
    val staff =
      listOf(
        EmployeeEntity("a1", "Админ", UserRole.ADMIN.name, "h", 900.0, "BRIGADE_1"),
        EmployeeEntity("s1", "Кладовщик", UserRole.STOREKEEPER.name, "h", 650.0, "SHIFT_12H"),
        EmployeeEntity("o1", "Оператор 1", UserRole.OPERATOR.name, "h", 680.0, "SHIFT_12_DAY"),
        EmployeeEntity("o2", "Оператор 2", UserRole.OPERATOR.name, "h", 680.0, "BRIGADE_1"),
        EmployeeEntity("o3", "Оператор 3", UserRole.OPERATOR.name, "h", 680.0, "BRIGADE_1"),
        EmployeeEntity("o4", "Оператор 4", UserRole.OPERATOR.name, "h", 680.0, "BRIGADE_1"),
        EmployeeEntity("q1", "ОТК 1", UserRole.QC_INSPECTOR.name, "h", 740.0, "SHIFT_5_2"),
        EmployeeEntity("q2", "ОТК 2", UserRole.QC_INSPECTOR.name, "h", 740.0, ""),
        EmployeeEntity("n1", "Наладчик 1", UserRole.SETTER.name, "h", 820.0, "2/2"),
        EmployeeEntity("n2", "Наладчик 2", UserRole.SETTER.name, "h", 820.0, "2/2"),
      )

    // Force rebalance puts office roles on SHIFT_5_2 and spreads shop-floor roles across brigades 1..4
    val updates =
      com.example.domain.ShiftScheduleHelper.computeBalancedBrigadeAssignments(
        employees = staff,
        forceRebalance = true,
        nowMillis = 1234L,
      )
    val merged = staff.map { orig -> updates.firstOrNull { it.id == orig.id } ?: orig }.associateBy { it.id }
    assertEquals("SHIFT_5_2", merged["a1"]?.shiftType)
    assertEquals("SHIFT_5_2", merged["s1"]?.shiftType)

    val opBrigades = listOf("o1", "o2", "o3", "o4").map { merged[it]?.shiftType }
    assertEquals(4, opBrigades.toSet().size)
    assertTrue(opBrigades.all { it in setOf("BRIGADE_1", "BRIGADE_2", "BRIGADE_3", "BRIGADE_4") })
    assertTrue(merged["q1"]?.shiftType != merged["q2"]?.shiftType)
    assertTrue(merged["n1"]?.shiftType != merged["n2"]?.shiftType)
  }

  @Test
  fun payrollCalculator_fourShiftDateRange_filtersOperatorsAndSettersAcrossBrigades() {
    val employees =
      listOf(
        EmployeeEntity("op1", "Оператор Б1", UserRole.OPERATOR.name, "h", 600.0, "BRIGADE_1"),
        EmployeeEntity("set1", "Наладчик Б1", UserRole.SETTER.name, "h", 800.0, "BRIGADE_1"),
        EmployeeEntity("qc1", "ОТК Б1", UserRole.QC_INSPECTOR.name, "h", 750.0, "BRIGADE_1"),
        EmployeeEntity("op2", "Оператор Б2", UserRole.OPERATOR.name, "h", 700.0, "BRIGADE_2"),
        EmployeeEntity("set4", "Наладчик Б4", UserRole.SETTER.name, "h", 850.0, "BRIGADE_4"),
        EmployeeEntity("adm", "Админ 5/2", UserRole.ADMIN.name, "h", 950.0, "SHIFT_5_2"),
      )
    val cfg = WorkshopConfig(overtimeMultiplier = 1.5, nightShiftBonusPct = 20)
    val entries =
      listOf(
        // Inside 2026-12-01..2026-12-10
        TimesheetEntryEntity("e1", "op1", "2026-12-02", "s1", "Д12", 11.5, 11.5, 0.0, 0.0, 1.0, 500.0, 0.0),
        TimesheetEntryEntity("e2", "set1", "2026-12-03", "s2", "Н12", 11.5, 12.5, 1.0, 8.0, 1.0, 0.0, 0.0),
        TimesheetEntryEntity("e3", "qc1", "2026-12-02", "s1", "Д12", 11.5, 11.5, 0.0, 0.0, 1.0, 0.0, 0.0),
        TimesheetEntryEntity("e4", "op2", "2026-12-05", "s1", "Д12", 11.5, 10.0, 0.0, 0.0, 1.0, 0.0, 0.0),
        // Outside date filter (2026-12-20)
        TimesheetEntryEntity("e5", "op2", "2026-12-20", "s1", "Д12", 11.5, 10.0, 0.0, 0.0, 1.0, 0.0, 0.0),
        TimesheetEntryEntity("e6", "set4", "2026-12-08", "s1", "Д12", 11.5, 10.0, 0.0, 0.0, 1.0, 0.0, 0.0),
        TimesheetEntryEntity("e7", "adm", "2026-12-02", "s5", "5/2", 8.0, 8.0, 0.0, 0.0, 1.0, 0.0, 0.0),
      )

    val report =
      com.example.domain.PayrollCalculator.calculateFourShiftPayrollByDateRange(
        employees = employees,
        entries = entries,
        startDateIso = "2026-12-01",
        endDateIso = "2026-12-10",
        config = cfg,
      )

    assertEquals(4, report.rows.size)
    val b1 = report.rows[0]
    assertEquals(com.example.domain.ShiftBrigade.BRIGADE_1, b1.brigade)
    // Only op1 (not qc1!) counted for operators: 11.5 * 600 + 500 = 7400
    assertEquals(1, b1.operatorCount)
    assertEquals(7400.0, b1.operatorTotalPay, 0.01)
    // set1: base 11.5 * 800 = 9200, ot 1 * 800 * 1.5 = 1200, night 8 * 800 * 0.2 = 1280 => 11680
    assertEquals(1, b1.setterCount)
    assertEquals(9200.0, b1.setterBasePay, 0.01)
    assertEquals(1280.0, b1.setterNightPay, 0.01)
    assertEquals(1200.0, b1.setterOvertimeAndBonusPay, 0.01)
    assertEquals(11680.0, b1.setterTotalPay, 0.01)

    // b2 should exclude 2026-12-20 entry => 10 * 700 = 7000
    val b2 = report.rows[1]
    assertEquals(7000.0, b2.operatorTotalPay, 0.01)
    assertEquals(0.0, report.rows[2].totalPay, 0.01)
    // b4 setter: 10 * 850 = 8500
    assertEquals(8500.0, report.rows[3].setterTotalPay, 0.01)
    // Admin 5/2 is excluded from the 4-shift operator/setter report
    assertEquals(14400.0, report.totalOperatorPay, 0.01)
    assertEquals(20180.0, report.totalSetterPay, 0.01)
  }
}
