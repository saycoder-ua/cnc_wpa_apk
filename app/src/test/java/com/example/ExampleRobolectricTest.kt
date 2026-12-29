package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `quality measurements and backup json round trip`() {
    val measurements =
      listOf(
        com.example.domain.MeasurementItem("Діаметр Ø", 24.0, -0.02, 0.0, 23.99),
        com.example.domain.MeasurementItem("Довжина L", 68.0, -0.1, 0.1, 68.12),
      )
    val encoded = com.example.domain.QualityToleranceEngine.encodeMeasurements(measurements)
    val decoded = com.example.domain.QualityToleranceEngine.decodeMeasurements(encoded)
    org.junit.Assert.assertEquals(2, decoded.size)
    org.junit.Assert.assertEquals("Діаметр Ø", decoded[0].paramName)
    org.junit.Assert.assertEquals(com.example.domain.MeasurementVerdict.PASS, decoded[0].verdict)
    org.junit.Assert.assertEquals(com.example.domain.MeasurementVerdict.FAIL, decoded[1].verdict)

    val defect =
      com.example.data.DefectRecordEntity(
        id = "d-otk-1",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        partCode = "Вал-24",
        qty = 3,
        reason = "Размер вне допуска",
        operationName = "Токарна чистова",
        toolRef = "CNMG 120408",
        photoPath = "/tmp/defect_01.jpg",
      )
    val inspection =
      com.example.data.QualityInspectionEntity(
        id = "otk-10",
        machineId = "m1",
        machineCode = "ЧПУ-01",
        workshop = "Цех №1",
        partCode = "Вал-24",
        batchCode = "B-2026-10",
        operationName = "Токарна чистова",
        toolRef = "CNMG 120408",
        inspectorName = "Бондаренко",
        verdict = "FAIL",
        measurementsJson = encoded,
        note = "Перевищення довжини",
        photoPath = "/tmp/otk_10.jpg",
      )
    val json =
      com.example.domain.BackupJsonCodec.snapshotToJson(
        com.example.sync.WorkshopSnapshot(
          defects = listOf(defect),
          qualityInspections = listOf(inspection),
        )
      )
    val restored = com.example.domain.BackupJsonCodec.jsonToSnapshot(json)
    org.junit.Assert.assertEquals(1, restored.defects.size)
    org.junit.Assert.assertEquals("Токарна чистова", restored.defects[0].operationName)
    org.junit.Assert.assertEquals("CNMG 120408", restored.defects[0].toolRef)
    org.junit.Assert.assertEquals("/tmp/defect_01.jpg", restored.defects[0].photoPath)

    org.junit.Assert.assertEquals(1, restored.qualityInspections.size)
    org.junit.Assert.assertEquals("B-2026-10", restored.qualityInspections[0].batchCode)
    org.junit.Assert.assertEquals("FAIL", restored.qualityInspections[0].verdict)
    org.junit.Assert.assertEquals("/tmp/otk_10.jpg", restored.qualityInspections[0].photoPath)
  }

  @Test
  fun `fileProvider creates camera capture uri inside defect_photos`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val (file, uri) = com.example.util.DefectPhotoStorage.createCameraCaptureTarget(context)
    assertTrue(file.absolutePath.contains("defect_photos"))
    assertTrue(uri.toString().startsWith("content://${context.packageName}.fileprovider"))
    com.example.util.DefectPhotoStorage.deletePhotoIfExists(file.absolutePath)
  }

  @Test
  fun `telegram inline keyboards build valid navigation and control callbacks`() {
    val f = com.example.domain.TelegramBotFormatter
    val navJson = f.quickNavInlineKeyboard(com.example.data.AppLanguage.RU)
    val navRows = navJson.getJSONArray("inline_keyboard")
    assertTrue(navRows.length() == 3)
    val navCallbacks =
      buildList {
        for (i in 0 until navRows.length()) {
          val row = navRows.getJSONArray(i)
          for (j in 0 until row.length()) {
            add(row.getJSONObject(j).getString("callback_data"))
          }
        }
      }
    assertTrue(navCallbacks.containsAll(listOf("nav:status", "nav:machines", "nav:report", "nav:sos", "nav:otk", "nav:stock", "nav:tool", "nav:control")))

    val running =
      com.example.data.MachineEntity(
        id = "m-1",
        code = "ЧПУ-01",
        name = "Haas",
        machineType = "Токарный",
        status = com.example.data.MachineStatus.RUNNING.name,
        completedQty = 25,
        targetQty = 50,
      )
    val paused =
      running.copy(
        id = "m-2",
        code = "ЧПУ-02",
        status = com.example.data.MachineStatus.PAUSED.name,
      )
    val sos =
      com.example.data.SosAlertEntity(
        id = "sos-123456",
        machineId = "m-1",
        machineName = "ЧПУ-01",
        category = com.example.data.SosCategory.TOOL.name,
        requestedByEmployeeId = "e-1",
        requestedByName = "Op",
        status = com.example.data.SosStatus.OPEN.name,
      )

    val ctrlNormal = f.controlPanelInlineKeyboard(listOf(running, paused), listOf(sos), confirmPauseAll = false, lang = com.example.data.AppLanguage.RU)
    val ctrlCallbacks =
      buildList {
        val rows = ctrlNormal.getJSONArray("inline_keyboard")
        for (i in 0 until rows.length()) {
          val row = rows.getJSONArray(i)
          for (j in 0 until row.length()) {
            add(row.getJSONObject(j).getString("callback_data"))
          }
        }
      }
    assertTrue(ctrlCallbacks.contains("ctrl:pause:m-1"))
    assertTrue(ctrlCallbacks.contains("ctrl:start:m-2"))
    assertTrue(ctrlCallbacks.contains("ctrl:info:m-1"))
    assertTrue(ctrlCallbacks.contains("ctrl:accept_sos:123456"))
    assertTrue(ctrlCallbacks.contains("ctrl:pause_all_ask"))

    val ctrlConfirm = f.controlPanelInlineKeyboard(listOf(running), emptyList(), confirmPauseAll = true, lang = com.example.data.AppLanguage.RU)
    val confirmCallbacks =
      buildList {
        val rows = ctrlConfirm.getJSONArray("inline_keyboard")
        for (i in 0 until rows.length()) {
          val row = rows.getJSONArray(i)
          for (j in 0 until row.length()) {
            add(row.getJSONObject(j).getString("callback_data"))
          }
        }
      }
    assertTrue(confirmCallbacks.contains("ctrl:pause_all_confirm"))

    val sosKb = f.sosInlineKeyboard(listOf(sos), com.example.data.AppLanguage.UK)
    val firstSosBtn = sosKb.getJSONArray("inline_keyboard").getJSONArray(0).getJSONObject(0)
    org.junit.Assert.assertEquals("ctrl:accept_sos:123456", firstSosBtn.getString("callback_data"))
  }

  @Test
  fun `workshopPreferences persists updated access matrix for all roles including QC and Storekeeper`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = com.example.data.WorkshopPreferences(context)
    val initial = com.example.data.DefaultPermissions.defaultMap().toMutableMap()
    val customQc = initial[com.example.data.UserRole.QC_INSPECTOR]!!.copy(
      canManageInventory = true,
      canViewAnalytics = false,
    )
    val customStore = initial[com.example.data.UserRole.STOREKEEPER]!!.copy(
      canViewQuality = true,
    )
    initial[com.example.data.UserRole.QC_INSPECTOR] = customQc
    initial[com.example.data.UserRole.STOREKEEPER] = customStore

    prefs.savePermissions(initial)
    val loaded = prefs.loadPermissions()

    assertTrue(loaded.containsKey(com.example.data.UserRole.QC_INSPECTOR))
    assertTrue(loaded.containsKey(com.example.data.UserRole.STOREKEEPER))
    assertTrue(loaded[com.example.data.UserRole.QC_INSPECTOR]!!.canInspectQuality)
    assertTrue(loaded[com.example.data.UserRole.QC_INSPECTOR]!!.canManageInventory)
    org.junit.Assert.assertFalse(loaded[com.example.data.UserRole.QC_INSPECTOR]!!.canViewAnalytics)
    assertTrue(loaded[com.example.data.UserRole.STOREKEEPER]!!.canManageInventory)
    assertTrue(loaded[com.example.data.UserRole.STOREKEEPER]!!.canViewQuality)
  }

  @Test
  fun `backup json round trips machine setup cards smed timers and maintenance tasks`() {
    val m =
      com.example.data.MachineEntity(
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
      com.example.data.ProductionOrderEntity(
        id = "ord-1",
        machineId = "m-1",
        partCode = "Корпус-12",
        programNumber = "O0888",
        setupNotes = "Тиски 160",
        drawingPhotoPath = "/tmp/ord_drw.jpg",
        setupTargetMin = 35,
      )
    val mnt =
      com.example.data.MaintenanceTaskEntity(
        id = "mnt-1",
        machineId = "m-1",
        machineCode = "ЧПУ-01",
        title = "Замена фильтра",
        intervalHours = 200.0,
        lastDoneMotoHours = 150.0,
        version = 2L,
        updatedAt = 2000L,
      )

    val json =
      com.example.domain.BackupJsonCodec.snapshotToJson(
        com.example.sync.WorkshopSnapshot(
          machines = listOf(m),
          productionOrders = listOf(ord),
          maintenanceTasks = listOf(mnt),
        )
      )
    val restored = com.example.domain.BackupJsonCodec.jsonToSnapshot(json)

    org.junit.Assert.assertEquals("O0777", restored.machines.first().programNumber)
    org.junit.Assert.assertEquals("Патрон Ø200, G54", restored.machines.first().setupNotes)
    org.junit.Assert.assertEquals("/tmp/drawing.jpg", restored.machines.first().drawingPhotoPath)
    org.junit.Assert.assertEquals(25, restored.machines.first().setupTargetMin)
    org.junit.Assert.assertEquals(342.5, restored.machines.first().baseMotoHours, 0.01)

    org.junit.Assert.assertEquals("O0888", restored.productionOrders.first().programNumber)
    org.junit.Assert.assertEquals(35, restored.productionOrders.first().setupTargetMin)
    org.junit.Assert.assertEquals("Замена фильтра", restored.maintenanceTasks.first().title)
    org.junit.Assert.assertEquals(200.0, restored.maintenanceTasks.first().intervalHours, 0.01)
  }

  @Test
  fun `workshopPreferences persists tool and maintenance alert toggles and cooldowns`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = com.example.data.WorkshopPreferences(context)
    val updated = prefs.loadConfig().copy(tgNotifyToolMaint = false, pushNotifyToolMaint = false)
    prefs.saveConfig(updated)
    val reloaded = prefs.loadConfig()
    org.junit.Assert.assertFalse(reloaded.tgNotifyToolMaint)
    org.junit.Assert.assertFalse(reloaded.pushNotifyToolMaint)

    prefs.saveAlertCooldowns(mapOf("push|tool:m1:i1:0" to 123456L, "tg|maint:t1:0:OVERDUE" to 789012L))
    val loadedCooldowns = prefs.loadAlertCooldowns()
    org.junit.Assert.assertEquals(123456L, loadedCooldowns["push|tool:m1:i1:0"])
    org.junit.Assert.assertEquals(789012L, loadedCooldowns["tg|maint:t1:0:OVERDUE"])
  }

  @Test
  fun `coordinator dispatches push notifications once per cooldown for tool life below 10pct and due maintenance`() =
    kotlinx.coroutines.runBlocking {
      val app = ApplicationProvider.getApplicationContext<android.app.Application>()
      org.robolectric.Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
      val nm = app.getSystemService(android.app.NotificationManager::class.java)
      val shadowNm = org.robolectric.Shadows.shadowOf(nm)
      nm.cancelAll()

      val prefs = com.example.data.WorkshopPreferences(app)
      prefs.saveAlertCooldowns(emptyMap())
      prefs.saveConfig(
        prefs.loadConfig().copy(
          pushNotifyToolMaint = true,
          tgNotifyToolMaint = false, // avoid network call in local Robolectric test
          telegramBotToken = "",
        )
      )

      val db = androidx.room.Room.inMemoryDatabaseBuilder(app, com.example.data.CncDatabase::class.java)
        .allowMainThreadQueries()
        .build()
      try {
        val now = 2_000_000_000L
        val machine =
          com.example.data.MachineEntity(
            id = "m-alert-1",
            code = "ЧПУ-07",
            name = "Doosan",
            machineType = "Токарный",
            workshop = "Цех №1",
            completedQty = 114, // 114/120 = 95% wear -> 5% remaining life (<10%)
            cycleTimeSec = 25,
            baseMotoHours = 205.0,
          )
        val tool =
          com.example.data.InventoryItemEntity(
            id = "inv-tool-1",
            sku = "WNMG-08",
            name = "Пластина WNMG",
            category = com.example.data.InventoryCategory.INSERT.name,
            quantity = 8.0,
          )
        val move =
          com.example.data.InventoryMovementEntity(
            id = "mv-tool-1",
            itemId = "inv-tool-1",
            itemName = "Пластина WNMG",
            type = com.example.data.MovementType.ISSUE.name,
            quantityDelta = -1.0,
            balanceAfter = 8.0,
            machineId = "m-alert-1",
            machineCode = "ЧПУ-07",
            createdAt = now - 3_600_000L * 2,
          )
        val maintTask =
          com.example.data.MaintenanceTaskEntity(
            id = "mnt-alert-1",
            machineId = "m-alert-1",
            machineCode = "ЧПУ-07",
            title = "Замена масла шпинделя",
            category = "Шпиндель",
            intervalHours = 200.0,
            warningBeforeHours = 15.0,
            lastDoneMotoHours = 0.0, // due at 200, current 205 -> OVERDUE
          )
        db.machineDao().upsert(machine)
        db.inventoryDao().upsertItem(tool)
        db.inventoryDao().insertMovement(move)
        db.maintenanceDao().upsert(maintTask)

        val first = com.example.service.ToolAndMaintenanceAlertCoordinator.checkAndDispatch(app, db, prefs, now)
        org.junit.Assert.assertEquals(1, first.pushToolSent)
        org.junit.Assert.assertEquals(1, first.pushMaintSent)
        org.junit.Assert.assertEquals(2, shadowNm.allNotifications.size)

        // Second immediate call must be deduplicated cleanly
        val second = com.example.service.ToolAndMaintenanceAlertCoordinator.checkAndDispatch(app, db, prefs, now + 60_000L)
        org.junit.Assert.assertEquals(0, second.totalPushSent)
        org.junit.Assert.assertEquals(2, shadowNm.allNotifications.size)
      } finally {
        db.close()
      }
    }

  @Test
  fun `techCards backup json round trips with program version and drawing path`() {
    val card =
      com.example.data.TechCardEntity(
        id = "tc-test-1",
        partCode = "Фланец-90",
        partName = "Фланец переходной",
        machineId = "m-02",
        machineCode = "ЧПУ-02",
        programNumber = "O0090",
        programVersion = "2.3",
        material = "Ст.45 Ø95",
        cycleTimeSec = 75,
        setupTargetMin = 25,
        setupNotes = "G54 Z0 от торца",
        cuttingToolsNote = "T1: CNMG 120408",
        drawingPhotoPath = "/tmp/drawing_90.jpg",
        isActiveVersion = true,
        authorName = "Соколов",
        updatedAt = 1_700_000_000L,
        version = 3L,
      )
    val json =
      com.example.domain.BackupJsonCodec.snapshotToJson(
        com.example.sync.WorkshopSnapshot(techCards = listOf(card))
      )
    val restored = com.example.domain.BackupJsonCodec.jsonToSnapshot(json)
    org.junit.Assert.assertEquals(1, restored.techCards.size)
    val r = restored.techCards[0]
    org.junit.Assert.assertEquals("Фланец-90", r.partCode)
    org.junit.Assert.assertEquals("O0090", r.programNumber)
    org.junit.Assert.assertEquals("2.3", r.programVersion)
    org.junit.Assert.assertEquals(75, r.cycleTimeSec)
    org.junit.Assert.assertEquals("/tmp/drawing_90.jpg", r.drawingPhotoPath)
    org.junit.Assert.assertEquals("T1: CNMG 120408", r.cuttingToolsNote)
    org.junit.Assert.assertTrue(r.isActiveVersion)
    org.junit.Assert.assertEquals(3L, r.version)
  }
}



