package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.security.PinSecurity
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@Database(
  entities =
    [
      MachineEntity::class,
      DowntimeEventEntity::class,
      DefectRecordEntity::class,
      SosAlertEntity::class,
      EmployeeEntity::class,
      ShiftTemplateEntity::class,
      TimesheetEntryEntity::class,
      RegistrationRequestEntity::class,
      AuditLogEntity::class,
      ProductionOrderEntity::class,
      ShiftHandoverEntity::class,
      InventoryItemEntity::class,
      InventoryMovementEntity::class,
      ShiftChecklistEntity::class,
      QualityInspectionEntity::class,
      MaintenanceTaskEntity::class,
      TechCardEntity::class,
    ],
  version = 8,
  exportSchema = false,
)
abstract class CncDatabase : RoomDatabase() {
  abstract fun machineDao(): MachineDao
  abstract fun downtimeDao(): DowntimeDao
  abstract fun defectDao(): DefectDao
  abstract fun sosDao(): SosDao
  abstract fun employeeDao(): EmployeeDao
  abstract fun shiftTemplateDao(): ShiftTemplateDao
  abstract fun timesheetDao(): TimesheetDao
  abstract fun registrationDao(): RegistrationDao
  abstract fun auditDao(): AuditDao
  abstract fun productionOrderDao(): ProductionOrderDao
  abstract fun shiftHandoverDao(): ShiftHandoverDao
  abstract fun inventoryDao(): InventoryDao
  abstract fun shiftChecklistDao(): ShiftChecklistDao
  abstract fun qualityInspectionDao(): QualityInspectionDao
  abstract fun maintenanceDao(): MaintenanceDao
  abstract fun techCardDao(): TechCardDao

  companion object {
    @Volatile private var instance: CncDatabase? = null

    val MIGRATION_2_3 =
      object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE machines ADD COLUMN workshop TEXT NOT NULL DEFAULT 'Цех №1'")
        }
      }

    val MIGRATION_3_4 =
      object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE machines ADD COLUMN barMaterialItemId TEXT")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `inventory_items` (
              `id` TEXT NOT NULL,
              `sku` TEXT NOT NULL,
              `name` TEXT NOT NULL,
              `category` TEXT NOT NULL,
              `materialGrade` TEXT NOT NULL,
              `diameterMm` REAL NOT NULL,
              `unitLengthMm` REAL NOT NULL,
              `unit` TEXT NOT NULL,
              `quantity` REAL NOT NULL,
              `minQuantity` REAL NOT NULL,
              `location` TEXT NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `inventory_movements` (
              `id` TEXT NOT NULL,
              `itemId` TEXT NOT NULL,
              `itemName` TEXT NOT NULL,
              `type` TEXT NOT NULL,
              `quantityDelta` REAL NOT NULL,
              `balanceAfter` REAL NOT NULL,
              `employeeId` TEXT,
              `employeeName` TEXT NOT NULL,
              `machineId` TEXT,
              `machineCode` TEXT NOT NULL,
              `note` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_4_5 =
      object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE production_orders ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE production_orders ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE production_orders ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE shift_handovers ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE inventory_items ADD COLUMN version INTEGER NOT NULL DEFAULT 1")
          db.execSQL("ALTER TABLE inventory_items ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE inventory_movements ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `shift_checklists` (
              `id` TEXT NOT NULL,
              `machineId` TEXT NOT NULL,
              `machineCode` TEXT NOT NULL,
              `operatorId` TEXT,
              `operatorName` TEXT NOT NULL,
              `overallStatus` TEXT NOT NULL,
              `checksJson` TEXT NOT NULL,
              `note` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `synced` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_5_6 =
      object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE defect_records ADD COLUMN operationName TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE defect_records ADD COLUMN toolRef TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE defect_records ADD COLUMN photoPath TEXT NOT NULL DEFAULT ''")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `quality_inspections` (
              `id` TEXT NOT NULL,
              `machineId` TEXT NOT NULL,
              `machineCode` TEXT NOT NULL,
              `workshop` TEXT NOT NULL,
              `partCode` TEXT NOT NULL,
              `batchCode` TEXT NOT NULL,
              `operationName` TEXT NOT NULL,
              `toolRef` TEXT NOT NULL,
              `inspectorId` TEXT,
              `inspectorName` TEXT NOT NULL,
              `verdict` TEXT NOT NULL,
              `measurementsJson` TEXT NOT NULL,
              `note` TEXT NOT NULL,
              `photoPath` TEXT NOT NULL,
              `createdAt` INTEGER NOT NULL,
              `synced` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_6_7 =
      object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL("ALTER TABLE machines ADD COLUMN programNumber TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE machines ADD COLUMN setupNotes TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE machines ADD COLUMN drawingPhotoPath TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE machines ADD COLUMN setupTargetMin INTEGER NOT NULL DEFAULT 30")
          db.execSQL("ALTER TABLE machines ADD COLUMN setupElapsedMillis INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE machines ADD COLUMN setupStartedAtMillis INTEGER NOT NULL DEFAULT 0")
          db.execSQL("ALTER TABLE machines ADD COLUMN baseMotoHours REAL NOT NULL DEFAULT 0.0")
          db.execSQL("ALTER TABLE production_orders ADD COLUMN programNumber TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE production_orders ADD COLUMN setupNotes TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE production_orders ADD COLUMN drawingPhotoPath TEXT NOT NULL DEFAULT ''")
          db.execSQL("ALTER TABLE production_orders ADD COLUMN setupTargetMin INTEGER NOT NULL DEFAULT 30")
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `maintenance_tasks` (
              `id` TEXT NOT NULL,
              `machineId` TEXT NOT NULL,
              `machineCode` TEXT NOT NULL,
              `title` TEXT NOT NULL,
              `category` TEXT NOT NULL,
              `intervalHours` REAL NOT NULL,
              `warningBeforeHours` REAL NOT NULL,
              `lastDoneMotoHours` REAL NOT NULL,
              `lastDoneAt` INTEGER NOT NULL,
              `lastDoneByName` TEXT NOT NULL,
              `notes` TEXT NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `version` INTEGER NOT NULL,
              `synced` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
        }
      }

    val MIGRATION_7_8 =
      object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
          db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tech_cards` (
              `id` TEXT NOT NULL,
              `partCode` TEXT NOT NULL,
              `partName` TEXT NOT NULL,
              `machineId` TEXT NOT NULL,
              `machineCode` TEXT NOT NULL,
              `programNumber` TEXT NOT NULL,
              `programVersion` TEXT NOT NULL,
              `material` TEXT NOT NULL,
              `cycleTimeSec` INTEGER NOT NULL,
              `setupTargetMin` INTEGER NOT NULL,
              `setupNotes` TEXT NOT NULL,
              `cuttingToolsNote` TEXT NOT NULL,
              `drawingPhotoPath` TEXT NOT NULL,
              `isActiveVersion` INTEGER NOT NULL,
              `authorName` TEXT NOT NULL,
              `updatedAt` INTEGER NOT NULL,
              `version` INTEGER NOT NULL,
              `synced` INTEGER NOT NULL,
              PRIMARY KEY(`id`)
            )
            """.trimIndent()
          )
        }
      }

    fun getInstance(context: Context): CncDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                CncDatabase::class.java,
                "cnc_plus_wpa.db",
              )
              .addMigrations(
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
              )
              .fallbackToDestructiveMigration(dropAllTables = true)
              .build()
              .also { instance = it }
        }
    }
  }
}

/**
 * First-launch workshop initializer matching CNC Plus WPA README defaults
 * (Admin PIN 0000 flagged mustChangePin = true, demo operators 1111/2222).
 */
object WorkshopSeeder {
  private fun newSeedEmployee(
    id: String,
    fullName: String,
    role: UserRole,
    pin: String,
    hourlyRate: Double,
    brigade: com.example.domain.ShiftBrigade,
    assignedMachineIds: String = "",
    mustChangePin: Boolean = false,
    now: Long,
  ): EmployeeEntity =
    EmployeeEntity(
      id = id,
      fullName = fullName,
      role = role.name,
      pinHash = PinSecurity.hashPin(pin),
      hourlyRate = hourlyRate,
      shiftType = brigade.code,
      telegramId = "",
      assignedMachineIds = assignedMachineIds,
      isActive = true,
      mustChangePin = mustChangePin,
      accessKeyHash = PinSecurity.hashToken(PinSecurity.generateAccessKeyToken()),
      updatedAt = now,
    )

  /**
   * 4 rotating brigades (Day 12h → Night 12h → Recovery → Off):
   *   each brigade has 2 operators, 1 QC inspector (ОТК), 1 setter (Наладчик).
   * 5th shift (SHIFT_5_2, 08:00–17:00 Mon–Fri): Admin, Storekeeper, Accountant.
   */
  private fun buildFourBrigadeRoster(now: Long): List<EmployeeEntity> =
    listOf(
      // Brigade 1 (Смена 1)
      newSeedEmployee("emp-op-1", "Ковалёв Андрей", UserRole.OPERATOR, "1111", 680.0, com.example.domain.ShiftBrigade.BRIGADE_1, "m-01,m-02,m-03", now = now),
      newSeedEmployee("emp-b1-op2", "Петренко Максим", UserRole.OPERATOR, "1112", 670.0, com.example.domain.ShiftBrigade.BRIGADE_1, "m-04,m-05,m-06", now = now),
      newSeedEmployee("emp-qc-1", "Бондаренко Ольга", UserRole.QC_INSPECTOR, "4444", 740.0, com.example.domain.ShiftBrigade.BRIGADE_1, now = now),
      newSeedEmployee("emp-b1-set", "Лисенко Игорь", UserRole.SETTER, "1114", 820.0, com.example.domain.ShiftBrigade.BRIGADE_1, "m-01,m-02,m-03,m-04,m-05,m-06", now = now),
      // Brigade 2 (Смена 2)
      newSeedEmployee("emp-op-2", "Морозова Елена", UserRole.OPERATOR, "2222", 710.0, com.example.domain.ShiftBrigade.BRIGADE_2, "m-01,m-02,m-03", now = now),
      newSeedEmployee("emp-b2-op2", "Ткаченко Олег", UserRole.OPERATOR, "2221", 675.0, com.example.domain.ShiftBrigade.BRIGADE_2, "m-04,m-05,m-06", now = now),
      newSeedEmployee("emp-b2-qc", "Савченко Анна", UserRole.QC_INSPECTOR, "2223", 735.0, com.example.domain.ShiftBrigade.BRIGADE_2, now = now),
      newSeedEmployee("emp-b2-set", "Гриценко Виктор", UserRole.SETTER, "2224", 820.0, com.example.domain.ShiftBrigade.BRIGADE_2, "m-01,m-02,m-03,m-04,m-05,m-06", now = now),
      // Brigade 3 (Смена 3)
      newSeedEmployee("emp-b3-op1", "Шевченко Денис", UserRole.OPERATOR, "3331", 685.0, com.example.domain.ShiftBrigade.BRIGADE_3, "m-01,m-02,m-03", now = now),
      newSeedEmployee("emp-b3-op2", "Полищук Наталия", UserRole.OPERATOR, "3332", 680.0, com.example.domain.ShiftBrigade.BRIGADE_3, "m-04,m-05,m-06", now = now),
      newSeedEmployee("emp-b3-qc", "Захаренко Марина", UserRole.QC_INSPECTOR, "3334", 740.0, com.example.domain.ShiftBrigade.BRIGADE_3, now = now),
      newSeedEmployee("emp-b3-set", "Мельничук Тарас", UserRole.SETTER, "3335", 820.0, com.example.domain.ShiftBrigade.BRIGADE_3, "m-01,m-02,m-03,m-04,m-05,m-06", now = now),
      // Brigade 4 (Смена 4)
      newSeedEmployee("emp-b4-op1", "Романюк Алексей", UserRole.OPERATOR, "4441", 690.0, com.example.domain.ShiftBrigade.BRIGADE_4, "m-01,m-02,m-03", now = now),
      newSeedEmployee("emp-b4-op2", "Гончар Татьяна", UserRole.OPERATOR, "4442", 675.0, com.example.domain.ShiftBrigade.BRIGADE_4, "m-04,m-05,m-06", now = now),
      newSeedEmployee("emp-b4-qc", "Марченко Юлия", UserRole.QC_INSPECTOR, "4443", 735.0, com.example.domain.ShiftBrigade.BRIGADE_4, now = now),
      newSeedEmployee("emp-b4-set", "Василенко Роман", UserRole.SETTER, "4445", 820.0, com.example.domain.ShiftBrigade.BRIGADE_4, "m-01,m-02,m-03,m-04,m-05,m-06", now = now),
      // Shift 5 (5/2, 08:00–17:00 Mon–Fri)
      newSeedEmployee("emp-admin", "Соколов Дмитрий", UserRole.ADMIN, "0000", 950.0, com.example.domain.ShiftBrigade.SHIFT_5_2, mustChangePin = true, now = now),
      newSeedEmployee("emp-store-1", "Мельник Сергей", UserRole.STOREKEEPER, "5555", 650.0, com.example.domain.ShiftBrigade.SHIFT_5_2, now = now),
      newSeedEmployee("emp-acc-1", "Волкова Ирина", UserRole.ACCOUNTANT, "3333", 780.0, com.example.domain.ShiftBrigade.SHIFT_5_2, now = now),
    )

  /**
   * One-time upgrade for existing installations: migrates legacy shift codes on seeded
   * staff to the 4-brigade cycle + 5th 5/2 shift and inserts missing shift workers.
   */
  suspend fun ensureFourBrigadeRoster(db: CncDatabase) {
    val existing = db.employeeDao().getAll()
    if (existing.isEmpty()) return
    val now = System.currentTimeMillis()
    val existingById = existing.associateBy { it.id }
    val legacyToBrigade =
      mapOf(
        "emp-op-1" to com.example.domain.ShiftBrigade.BRIGADE_1.code,
        "emp-qc-1" to com.example.domain.ShiftBrigade.BRIGADE_1.code,
        "emp-op-2" to com.example.domain.ShiftBrigade.BRIGADE_2.code,
        "emp-admin" to com.example.domain.ShiftBrigade.SHIFT_5_2.code,
        "emp-store-1" to com.example.domain.ShiftBrigade.SHIFT_5_2.code,
        "emp-acc-1" to com.example.domain.ShiftBrigade.SHIFT_5_2.code,
      )
    val legacyCodes = setOf("SHIFT_12_DAY", "SHIFT_12_NIGHT", "SHIFT_12H", "2/2")
    val updates = mutableListOf<EmployeeEntity>()
    legacyToBrigade.forEach { (id, targetCode) ->
      val emp = existingById[id] ?: return@forEach
      val shouldMigrate =
        emp.shiftType in legacyCodes || (id == "emp-qc-1" && emp.shiftType == "SHIFT_5_2")
      if (shouldMigrate && emp.shiftType != targetCode) {
        val patchedMachines =
          if (id == "emp-op-2" && emp.assignedMachineIds == "m-04,m-05,m-06") "m-01,m-02,m-03"
          else emp.assignedMachineIds
        updates += emp.copy(shiftType = targetCode, assignedMachineIds = patchedMachines, updatedAt = now)
      }
    }
    buildFourBrigadeRoster(now).forEach { candidate ->
      if (!existingById.containsKey(candidate.id)) {
        updates += candidate
      }
    }
    val previewMerged =
      existing.map { e -> updates.firstOrNull { it.id == e.id } ?: e } +
        updates.filter { u -> existing.none { it.id == u.id } }
    val balancedExtras =
      com.example.domain.ShiftScheduleHelper.computeBalancedBrigadeAssignments(
        employees = previewMerged,
        forceRebalance = false,
        nowMillis = now,
      )
    val updatesById = (updates + balancedExtras).associateBy { it.id }.values.toList()
    if (updatesById.isNotEmpty()) {
      db.employeeDao().upsertAll(updatesById)
    }
  }

  /**
   * One-time migration for pre-seeded milling machines (m-04, m-05) that previously had
   * barStockEnabled = false and zero dimensions so every seeded machine has a working bar/strip scale.
   */
  suspend fun ensureMillingBarDefaults(db: CncDatabase) {
    val now = System.currentTimeMillis()
    val machines = db.machineDao().getAll()
    val patches =
      machines.mapNotNull { m ->
        val untouchedZero = !m.barStockEnabled && m.barLengthMm == 0.0 && m.partLengthMm == 0.0 && m.barTotalCount == 0
        if (!untouchedZero) return@mapNotNull null
        when (m.id) {
          "m-04" ->
            m.copy(
              barStockEnabled = true,
              barLengthMm = 2000.0,
              partLengthMm = 140.0,
              cutoffMm = 4.0,
              barRemainingMm = 1180.0,
              barTotalCount = 2,
              updatedAt = now,
            )
          "m-05" ->
            m.copy(
              barStockEnabled = true,
              barLengthMm = 1500.0,
              partLengthMm = 85.0,
              cutoffMm = 3.0,
              barRemainingMm = 1420.0,
              barTotalCount = 1,
              updatedAt = now,
            )
          else -> null
        }
      }
    if (patches.isNotEmpty()) {
      db.machineDao().upsertAll(patches)
    }
  }

  /**
   * Builds cycle-accurate timesheet entries for the current month up to today
   * across Brigades 1..4 (Д12 / Н12 / Отс / Вых) and Shift 5 (5/2).
   */
  private fun buildCycleTimesheetsForEmployees(
    employees: List<EmployeeEntity>,
    deviceId: String,
    now: Long,
    skipEmployeeIds: Set<String> = emptySet(),
  ): List<TimesheetEntryEntity> {
    val today = LocalDate.now()
    val fmt = DateTimeFormatter.ISO_LOCAL_DATE
    val result = mutableListOf<TimesheetEntryEntity>()
    val maxDay = today.dayOfMonth.coerceAtLeast(1)
    for (emp in employees) {
      if (!emp.isActive || emp.id in skipEmployeeIds) continue
      val brigade = com.example.domain.ShiftBrigade.fromCode(emp.shiftType)
      for (day in 1..maxDay) {
        val date = today.withDayOfMonth(day)
        val dateIso = date.format(fmt)
        val phase = com.example.domain.ShiftScheduleHelper.resolveBrigadePhase(brigade, date)
        if (!phase.isWorking) continue
        val isOffice = phase == com.example.domain.BrigadeDayPhase.OFFICE_5_2
        val isNight = phase == com.example.domain.BrigadeDayPhase.NIGHT
        val planned = if (isOffice) 8.0 else 11.5
        val hasOvertime = !isOffice && (day + brigade.brigadeNumber) % 6 == 0 && emp.roleEnum != UserRole.QC_INSPECTOR
        val overtime = if (hasOvertime) 1.5 else 0.0
        val bonus = if (!isOffice && day == 10 && emp.roleEnum == UserRole.OPERATOR) 1200.0 else 0.0
        result +=
          TimesheetEntryEntity(
            id = "${emp.id}_$dateIso",
            employeeId = emp.id,
            dateIso = dateIso,
            shiftTemplateId =
              when {
                isOffice -> "shift-5-2"
                isNight -> "shift-12-night"
                else -> "shift-12-day"
              },
            shiftLabel = phase.shortCode,
            plannedHours = planned,
            actualHours = planned + overtime,
            overtimeHours = overtime,
            nightHours = if (isNight) 8.0 else 0.0,
            bonusAmount = bonus,
            updatedAt = now,
            updatedByDeviceId = deviceId,
          )
      }
    }
    return result
  }

  /**
   * One-time backfill for existing databases that previously only had seeded timesheets
   * for op1/op2/admin/accountant, ensuring all 4 brigades' operators and setters show
   * accurate payroll analytics and schedule entries.
   */
  suspend fun ensureFourBrigadeTimesheetsSeeded(db: CncDatabase, deviceId: String) {
    val employees = db.employeeDao().getAll()
    if (employees.isEmpty()) return
    val monthPrefix = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"))
    val existingMonth = db.timesheetDao().getAll().filter { it.dateIso.startsWith(monthPrefix) }
    val alreadyHasEntries = existingMonth.map { it.employeeId }.toSet()
    val missingEntries =
      buildCycleTimesheetsForEmployees(
        employees = employees,
        deviceId = deviceId,
        now = System.currentTimeMillis(),
        skipEmployeeIds = alreadyHasEntries,
      )
    if (missingEntries.isNotEmpty()) {
      db.timesheetDao().upsertAll(missingEntries)
    }
  }

  suspend fun seedIfEmpty(db: CncDatabase, deviceId: String) {
    if (db.employeeDao().getAll().isNotEmpty()) return

    val now = System.currentTimeMillis()

    val adminId = "emp-admin"
    val op1Id = "emp-op-1"
    val op2Id = "emp-op-2"
    val accId = "emp-acc-1"

    val employees = buildFourBrigadeRoster(now)

    val shiftTemplates =
      listOf(
        ShiftTemplateEntity(
          id = "shift-12-day",
          name = "Дневная 12 ч",
          shortCode = "Д12",
          hours = 11.5,
          nightHours = 0.0,
          startHour = 8,
          endHour = 20,
          multiplier = 1.0,
          isDefault = true,
        ),
        ShiftTemplateEntity(
          id = "shift-12-night",
          name = "Ночная 12 ч",
          shortCode = "Н12",
          hours = 11.5,
          nightHours = 8.0,
          startHour = 20,
          endHour = 8,
          multiplier = 1.0,
          isDefault = true,
        ),
        ShiftTemplateEntity(
          id = "shift-5-2",
          name = "Пятидневка 5/2",
          shortCode = "5/2",
          hours = 8.0,
          nightHours = 0.0,
          startHour = 8,
          endHour = 17,
          multiplier = 1.0,
          isDefault = true,
        ),
      )

    val machines =
      listOf(
        MachineEntity(
          id = "m-01",
          code = "ЧПУ-01",
          name = "Haas ST-20Y",
          machineType = "Токарный",
          workshop = "Цех №1",
          status = MachineStatus.RUNNING.name,
          assignedOperatorId = op1Id,
          currentOrder = "Вал-420-А (Ст.45)",
          targetQty = 240,
          completedQty = 168,
          scrapQty = 2,
          cycleTimeSec = 135,
          seriesStartMillis = now - 8_400_000L,
          elapsedRunMillis = 7_920_000L,
          lastTickMillis = now,
          barStockEnabled = true,
          barLengthMm = 3000.0,
          partLengthMm = 68.0,
          cutoffMm = 3.0,
          barRemainingMm = 1490.0,
          barTotalCount = 4,
          autoPauseOnLowBar = true,
          barMaterialItemId = "inv-bar-1",
          programNumber = "O4201_VAL420.NC",
          setupNotes = "Кулачки Ø40, G54 торец +0.2 мм, вылет 72 мм. Черновой CNMG, чистовой VCMT.",
          setupTargetMin = 25,
          setupElapsedMillis = 1_140_000L, // 19 мин
          baseMotoHours = 1248.5,
          updatedAt = now,
          updatedByDeviceId = deviceId,
        ),
        MachineEntity(
          id = "m-02",
          code = "ЧПУ-02",
          name = "DMG Mori CLX 350",
          machineType = "Токарный",
          workshop = "Цех №1",
          status = MachineStatus.RUNNING.name,
          assignedOperatorId = op1Id,
          currentOrder = "Втулка-118 (БрАЖ)",
          targetQty = 500,
          completedQty = 412,
          scrapQty = 1,
          cycleTimeSec = 34,
          seriesStartMillis = now - 14_000_000L,
          elapsedRunMillis = 12_900_000L,
          lastTickMillis = now,
          barStockEnabled = true,
          barLengthMm = 2500.0,
          partLengthMm = 28.0,
          cutoffMm = 2.5,
          barRemainingMm = 215.0, // Low bar warning visual!
          barTotalCount = 5,
          autoPauseOnLowBar = true,
          barMaterialItemId = "inv-bar-2",
          programNumber = "O1180_VTULKA.NC",
          setupNotes = "Цанга Ø32, расточной Ø16 T04, проверка Ø18 H7 калибром.",
          setupTargetMin = 20,
          setupElapsedMillis = 960_000L, // 16 мин
          baseMotoHours = 980.2,
          updatedAt = now,
          updatedByDeviceId = deviceId,
        ),
        MachineEntity(
          id = "m-03",
          code = "ЧПУ-03",
          name = "Doosan Puma 2100",
          machineType = "Токарный",
          workshop = "Цех №1",
          status = MachineStatus.PAUSED.name,
          assignedOperatorId = op1Id,
          currentOrder = "Штуцер-M20 (12Х18Н10Т)",
          targetQty = 300,
          completedQty = 114,
          scrapQty = 3,
          cycleTimeSec = 65,
          seriesStartMillis = now - 9_200_000L,
          elapsedRunMillis = 6_400_000L,
          lastTickMillis = now - 420_000L,
          currentDowntimeReasonCode = 2,
          barStockEnabled = true,
          barLengthMm = 3000.0,
          partLengthMm = 54.0,
          cutoffMm = 3.0,
          barRemainingMm = 2280.0,
          barTotalCount = 2,
          autoPauseOnLowBar = true,
          barMaterialItemId = "inv-bar-3",
          programNumber = "O2044_M20_SS.NC",
          setupNotes = "Нержавейка 12Х18Н10Т, резец резьбовой 16ER 1.5ISO T07, подача СОЖ max.",
          setupTargetMin = 35,
          setupElapsedMillis = 1_800_000L,
          baseMotoHours = 1615.0,
          updatedAt = now,
          updatedByDeviceId = deviceId,
        ),
        MachineEntity(
          id = "m-04",
          code = "ЧПУ-04",
          name = "Haas VF-2SS",
          machineType = "Фрезерный",
          workshop = "Цех №2",
          status = MachineStatus.RUNNING.name,
          assignedOperatorId = op2Id,
          currentOrder = "Корпус-74 (Д16Т)",
          targetQty = 80,
          completedQty = 54,
          scrapQty = 0,
          cycleTimeSec = 240,
          seriesStartMillis = now - 13_500_000L,
          elapsedRunMillis = 12_100_000L,
          lastTickMillis = now,
          barStockEnabled = true,
          barLengthMm = 2000.0,
          partLengthMm = 140.0,
          cutoffMm = 4.0,
          barRemainingMm = 1180.0,
          barTotalCount = 2,
          autoPauseOnLowBar = false,
          programNumber = "O0740_KORPUS.NC",
          setupNotes = "Тиски Lang #1-#2, привязка щупом Renishaw по центру заготовки (G54).",
          setupTargetMin = 40,
          setupElapsedMillis = 2_100_000L,
          baseMotoHours = 742.8,
          updatedAt = now,
          updatedByDeviceId = deviceId,
        ),
        MachineEntity(
          id = "m-05",
          code = "ЧПУ-05",
          name = "Fanuc Robodrill",
          machineType = "Фрезерный",
          workshop = "Цех №2",
          status = MachineStatus.SETUP.name,
          assignedOperatorId = op2Id,
          currentOrder = "Кронштейн-205 (АМг6)",
          targetQty = 150,
          completedQty = 0,
          scrapQty = 0,
          cycleTimeSec = 95,
          seriesStartMillis = 0L,
          elapsedRunMillis = 0L,
          lastTickMillis = 0L,
          currentDowntimeReasonCode = 1,
          barStockEnabled = true,
          barLengthMm = 1500.0,
          partLengthMm = 85.0,
          cutoffMm = 3.0,
          barRemainingMm = 1420.0,
          barTotalCount = 1,
          autoPauseOnLowBar = false,
          programNumber = "O2051_BRACKET.NC",
          setupNotes = "Нулевая точка G55 левый передний угол плиты, фреза Ø10 AlTiN T03 + сверло Ø6.8 T06.",
          setupTargetMin = 25,
          setupElapsedMillis = 0L,
          setupStartedAtMillis = now - 1_140_000L, // Live SMED 19 min / 25 min target!
          baseMotoHours = 518.4,
          updatedAt = now,
          updatedByDeviceId = deviceId,
        ),
        MachineEntity(
          id = "m-06",
          code = "ЧПУ-06",
          name = "Citizen Cincom L20",
          machineType = "Автомат продольного точения",
          workshop = "Цех №2",
          status = MachineStatus.ALARM.name,
          assignedOperatorId = op2Id,
          currentOrder = "Ось-8x45 (40Х)",
          targetQty = 1000,
          completedQty = 620,
          scrapQty = 5,
          cycleTimeSec = 22,
          seriesStartMillis = now - 16_000_000L,
          elapsedRunMillis = 13_200_000L,
          lastTickMillis = now - 180_000L,
          currentDowntimeReasonCode = 5,
          barStockEnabled = true,
          barLengthMm = 3000.0,
          partLengthMm = 45.0,
          cutoffMm = 2.0,
          barRemainingMm = 940.0,
          barTotalCount = 9,
          autoPauseOnLowBar = true,
          barMaterialItemId = "inv-bar-4",
          programNumber = "O8045_CITIZEN.NC",
          setupNotes = "Люнетная втулка Ø20, вылет 47 мм, масло режущее синтетика.",
          setupTargetMin = 45,
          setupElapsedMillis = 2_400_000L,
          baseMotoHours = 2104.0,
          updatedAt = now,
          updatedByDeviceId = deviceId,
        ),
      )

    val dayMs = 86_400_000L
    val downtimes =
      listOf(
        DowntimeEventEntity(
          id = "dt-1",
          machineId = "m-03",
          machineCode = "ЧПУ-03",
          reasonCode = 2,
          reasonLabel = DowntimeCatalog.labelFor(2),
          note = "Скол отрезной пластины MGMN300",
          startedAt = now - 420_000L,
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
        ),
        DowntimeEventEntity(
          id = "dt-2",
          machineId = "m-06",
          machineCode = "ЧПУ-06",
          reasonCode = 5,
          reasonLabel = DowntimeCatalog.labelFor(5),
          note = "Ошибка сервопривода оси Z1",
          startedAt = now - 180_000L,
          operatorId = op2Id,
          operatorName = "Морозова Елена",
        ),
        DowntimeEventEntity(
          id = "dt-3",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          reasonCode = 4,
          reasonLabel = DowntimeCatalog.labelFor(4),
          note = "Плановый замер партии 100 шт",
          startedAt = now - 5_400_000L,
          endedAt = now - 4_920_000L,
          durationSec = 480L,
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
        ),
        DowntimeEventEntity(
          id = "dt-4",
          machineId = "m-02",
          machineCode = "ЧПУ-02",
          reasonCode = 3,
          reasonLabel = DowntimeCatalog.labelFor(3),
          note = "Ожидание прутка БрАЖ Ø32",
          startedAt = now - 2 * dayMs,
          endedAt = now - 2 * dayMs + 2_100_000L,
          durationSec = 2100L,
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
        ),
        DowntimeEventEntity(
          id = "dt-5",
          machineId = "m-05",
          machineCode = "ЧПУ-05",
          reasonCode = 1,
          reasonLabel = DowntimeCatalog.labelFor(1),
          note = "Переналадка оснастки под новую серию",
          startedAt = now - 3 * dayMs,
          endedAt = now - 3 * dayMs + 2_700_000L,
          durationSec = 2700L,
          operatorId = op2Id,
          operatorName = "Морозова Елена",
        ),
        DowntimeEventEntity(
          id = "dt-6",
          machineId = "m-04",
          machineCode = "ЧПУ-04",
          reasonCode = 6,
          reasonLabel = DowntimeCatalog.labelFor(6),
          note = "Плановое ТО СОЖ и фильтров",
          startedAt = now - 4 * dayMs,
          endedAt = now - 4 * dayMs + 1_800_000L,
          durationSec = 1800L,
          operatorId = op2Id,
          operatorName = "Морозова Елена",
        ),
        DowntimeEventEntity(
          id = "dt-7",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          reasonCode = 2,
          reasonLabel = DowntimeCatalog.labelFor(2),
          note = "Замена черновой пластины CNMG",
          startedAt = now - 5 * dayMs,
          endedAt = now - 5 * dayMs + 1_320_000L,
          durationSec = 1320L,
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
        ),
        DowntimeEventEntity(
          id = "dt-8",
          machineId = "m-06",
          machineCode = "ЧПУ-06",
          reasonCode = 5,
          reasonLabel = DowntimeCatalog.labelFor(5),
          note = "Сброс датчика двери",
          startedAt = now - 12 * dayMs,
          endedAt = now - 12 * dayMs + 3_300_000L,
          durationSec = 3300L,
          operatorId = op2Id,
          operatorName = "Морозова Елена",
        ),
        DowntimeEventEntity(
          id = "dt-9",
          machineId = "m-03",
          machineCode = "ЧПУ-03",
          reasonCode = 7,
          reasonLabel = DowntimeCatalog.labelFor(7),
          note = "Ожидание программы ЧПУ от технолога",
          startedAt = now - 15 * dayMs,
          endedAt = now - 15 * dayMs + 1_500_000L,
          durationSec = 1500L,
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
        ),
        DowntimeEventEntity(
          id = "dt-10",
          machineId = "m-04",
          machineCode = "ЧПУ-04",
          reasonCode = 8,
          reasonLabel = DowntimeCatalog.labelFor(8),
          note = "Очистка стружки из конвейера",
          startedAt = now - 18 * dayMs,
          endedAt = now - 18 * dayMs + 900_000L,
          durationSec = 900L,
          operatorId = op2Id,
          operatorName = "Морозова Елена",
        ),
      )

    val defects =
      listOf(
        DefectRecordEntity(
          id = "def-1",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          partCode = "Вал-420-А",
          qty = 2,
          reason = "Выход за допуск Ø24 h7",
          note = "При нагреве резца",
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
          operationName = "Токарна чистова",
          toolRef = "CNMG 120408",
          createdAt = now - 3_600_000L,
        ),
        DefectRecordEntity(
          id = "def-2",
          machineId = "m-03",
          machineCode = "ЧПУ-03",
          partCode = "Штуцер-M20",
          qty = 3,
          reason = "Задир резьбы",
          operatorId = op1Id,
          operatorName = "Ковалёв Андрей",
          operationName = "Різьба",
          toolRef = "MGMN300-M",
          createdAt = now - 1_800_000L,
        ),
        DefectRecordEntity(
          id = "def-3",
          machineId = "m-06",
          machineCode = "ЧПУ-06",
          partCode = "Ось-8x45",
          qty = 5,
          reason = "Биение торца",
          operatorId = op2Id,
          operatorName = "Морозова Елена",
          operationName = "Відрізка",
          toolRef = "MGMN300-M",
          createdAt = now - 900_000L,
        ),
      )

    val sosAlerts =
      listOf(
        SosAlertEntity(
          id = "sos-1",
          machineId = "m-06",
          machineName = "ЧПУ-06 · Citizen Cincom L20",
          category = SosCategory.SETTER.name,
          message = "Ошибка сервопривода Z1, требуется наладчик",
          requestedByEmployeeId = op2Id,
          requestedByName = "Морозова Елена",
          createdAt = now - 165_000L,
          status = SosStatus.OPEN.name,
        ),
        SosAlertEntity(
          id = "sos-2",
          machineId = "m-03",
          machineName = "ЧПУ-03 · Doosan Puma 2100",
          category = SosCategory.TOOL.name,
          message = "Нужны отрезные пластины 3 мм (нержавейка)",
          requestedByEmployeeId = op1Id,
          requestedByName = "Ковалёв Андрей",
          createdAt = now - 620_000L,
          acceptedByEmployeeId = adminId,
          acceptedByName = "Соколов Дмитрий",
          acceptedAt = now - 535_000L,
          responseTimeSec = 85L,
          status = SosStatus.ACCEPTED.name,
        ),
        SosAlertEntity(
          id = "sos-3",
          machineId = "m-02",
          machineName = "ЧПУ-02 · DMG Mori CLX 350",
          category = SosCategory.MATERIAL.name,
          message = "Подвезти пруток БрАЖ Ø32",
          requestedByEmployeeId = op1Id,
          requestedByName = "Ковалёв Андрей",
          createdAt = now - 3_900_000L,
          acceptedByEmployeeId = adminId,
          acceptedByName = "Соколов Дмитрий",
          acceptedAt = now - 3_780_000L,
          responseTimeSec = 120L,
          resolvedAt = now - 3_300_000L,
          status = SosStatus.RESOLVED.name,
        ),
      )

    // Seed sample timesheet entries for current month up to today across all 4 rotating brigades + 5/2
    val timesheets = buildCycleTimesheetsForEmployees(employees, deviceId, now)

    val initialAudit =
      listOf(
        AuditLogEntity(
          id = UUID.randomUUID().toString(),
          timestamp = now - 600_000L,
          actorId = adminId,
          actorName = "Система",
          actorRole = UserRole.ADMIN.name,
          action = "INIT",
          target = "CNC Plus WPA",
          details = "Созданы стартовые учётные записи. Требуется смена заводского PIN администратора (0000).",
        )
      )

    val sampleOrders =
      listOf(
        ProductionOrderEntity(
          id = "ord-1",
          machineId = "m-01",
          partCode = "Вал-420-А",
          material = "Ст.45 Ø40",
          targetQty = 240,
          completedQty = 168,
          cycleTimeSec = 52,
          priority = 1,
          status = "ACTIVE",
        ),
        ProductionOrderEntity(
          id = "ord-2",
          machineId = "m-01",
          partCode = "Фланець-88",
          material = "40Х Ø60",
          targetQty = 120,
          completedQty = 0,
          cycleTimeSec = 78,
          priority = 2,
          status = "QUEUED",
        ),
        ProductionOrderEntity(
          id = "ord-3",
          machineId = "m-02",
          partCode = "Втулка-118",
          material = "БрАЖ Ø32",
          targetQty = 500,
          completedQty = 412,
          cycleTimeSec = 34,
          priority = 1,
          status = "ACTIVE",
        ),
        ProductionOrderEntity(
          id = "ord-4",
          machineId = "m-02",
          partCode = "Шайба-M16",
          material = "Ст.20 Ø28",
          targetQty = 800,
          completedQty = 0,
          cycleTimeSec = 19,
          priority = 2,
          status = "QUEUED",
        ),
        ProductionOrderEntity(
          id = "ord-5",
          machineId = "m-04",
          partCode = "Корпус-74",
          material = "Д16Т плита",
          targetQty = 80,
          completedQty = 54,
          cycleTimeSec = 240,
          priority = 1,
          status = "ACTIVE",
        ),
      )

    val sampleHandovers =
      listOf(
        ShiftHandoverEntity(
          id = "ho-1",
          shiftLabel = "Нічна 12 год",
          handoverFromName = "Морозова Елена",
          handoverToName = "Ковалёв Андрей",
          producedQty = 485,
          scrapQty = 4,
          downtimeCount = 3,
          openSosCount = 0,
          note = "На ЧПУ-02 залишилось мало прутка БрАЖ Ø32, перевірити різець на ЧПУ-03.",
          createdAt = now - 28_800_000L,
        ),
        ShiftHandoverEntity(
          id = "ho-2",
          shiftLabel = "Денна 12 год",
          handoverFromName = "Ковалёв Андрей",
          handoverToName = "Соколов Дмитрий",
          producedQty = 612,
          scrapQty = 6,
          downtimeCount = 2,
          openSosCount = 1,
          note = "Серія Вал-420-А йде стабільно. На ЧПУ-06 помилка Z1 — викликано налагоджувальника.",
          createdAt = now - 3_600_000L,
        ),
      )

    db.employeeDao().upsertAll(employees)
    db.shiftTemplateDao().upsertAll(shiftTemplates)
    db.machineDao().upsertAll(machines)
    db.downtimeDao().upsertAll(downtimes)
    db.defectDao().upsertAll(defects)
    db.sosDao().upsertAll(sosAlerts)
    db.timesheetDao().upsertAll(timesheets)
    db.auditDao().insertAll(initialAudit)
    db.productionOrderDao().upsertAll(sampleOrders)
    db.shiftHandoverDao().upsertAll(sampleHandovers)
    seedInventoryIfEmpty(db)
    seedQualityInspectionsIfEmpty(db)
    seedMaintenanceIfEmpty(db)
    seedTechCardsIfEmpty(db)
  }

  suspend fun seedTechCardsIfEmpty(db: CncDatabase) {
    if (db.techCardDao().getAll().isNotEmpty()) return
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    val samples =
      listOf(
        TechCardEntity(
          id = "tc-1",
          partCode = "Вал-420-А",
          partName = "Вал приводной Ø24 h7",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          programNumber = "O0420",
          programVersion = "2.1",
          material = "Ст.45 Ø40",
          cycleTimeSec = 42,
          setupTargetMin = 25,
          setupNotes = "G54 Z0 от торца. Контроль биения ≤0.02 мм на длине 68 мм.",
          cuttingToolsNote = "T1: CNMG 120408 (черновая); T2: DNMG 110404 (чистовая); T3: MGMN300-M (отрезка)",
          isActiveVersion = true,
          authorName = "Соколов Дмитрий",
          updatedAt = now - 2 * dayMs,
        ),
        TechCardEntity(
          id = "tc-1-old",
          partCode = "Вал-420-А",
          partName = "Вал приводной Ø24 h7",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          programNumber = "O0420",
          programVersion = "1.0",
          material = "Ст.45 Ø40",
          cycleTimeSec = 48,
          setupTargetMin = 30,
          setupNotes = "Архивная ревизия: увеличена подача чистового прохода в v2.1.",
          cuttingToolsNote = "T1: CNMG 120408; T2: DNMG 110404",
          isActiveVersion = false,
          authorName = "Соколов Дмитрий",
          updatedAt = now - 14 * dayMs,
        ),
        TechCardEntity(
          id = "tc-2",
          partCode = "Втулка-118",
          partName = "Втулка дистанционная Ø32/Ø18 H7",
          machineId = "m-02",
          machineCode = "ЧПУ-02",
          programNumber = "O0118",
          programVersion = "1.4",
          material = "Д16Т Ø36",
          cycleTimeSec = 31,
          setupTargetMin = 20,
          setupNotes = "Расточка Ø18 H7 с корректором износа. Обдув стружки перед замером.",
          cuttingToolsNote = "T1: CNMG 120408; T4: Сверло Ø16.5; T5: Расточной резец S12M",
          isActiveVersion = true,
          authorName = "Ковалёв Андрей",
          updatedAt = now - 4 * dayMs,
        ),
        TechCardEntity(
          id = "tc-3",
          partCode = "Ось-8x45",
          partName = "Ось штифтовая Ø8x45",
          machineId = "m-06",
          machineCode = "ЧПУ-06",
          programNumber = "O0085",
          programVersion = "3.0",
          material = "40Х Ø10",
          cycleTimeSec = 19,
          setupTargetMin = 15,
          setupNotes = "Автоподатчик прутка. Проверка торцевого биения каждые 50 шт.",
          cuttingToolsNote = "T1: WNMG 060404; T3: MGMN300-M",
          isActiveVersion = true,
          authorName = "Морозова Елена",
          updatedAt = now - dayMs,
        ),
      )
    db.techCardDao().upsertAll(samples)
  }

  suspend fun seedMaintenanceIfEmpty(db: CncDatabase) {
    if (db.maintenanceDao().getAll().isNotEmpty()) return
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L
    val samples =
      listOf(
        MaintenanceTaskEntity(
          id = "mnt-1",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          title = "Заміна фільтрів і концентрату ЗОР",
          category = "СОЖ / Фильтры",
          intervalHours = 250.0,
          warningBeforeHours = 20.0,
          lastDoneMotoHours = 1015.0, // Current ~1250.7 -> next due 1265 (~14h left -> DUE_SOON)
          lastDoneAt = now - 18 * dayMs,
          lastDoneByName = "Ковалёв Андрей",
          notes = "Рефрактометр 7% Blasocut",
          updatedAt = now,
        ),
        MaintenanceTaskEntity(
          id = "mnt-2",
          machineId = "m-02",
          machineCode = "ЧПУ-02",
          title = "Перевірка мастила напрямних і патрона",
          category = "Смазка / Направляющие",
          intervalHours = 150.0,
          warningBeforeHours = 15.0,
          lastDoneMotoHours = 910.0, // Current ~983.8 -> ~76h left -> OK
          lastDoneAt = now - 9 * dayMs,
          lastDoneByName = "Ковалёв Андрей",
          updatedAt = now,
        ),
        MaintenanceTaskEntity(
          id = "mnt-3",
          machineId = "m-03",
          machineCode = "ЧПУ-03",
          title = "ТО гідростанції та ременів приводу",
          category = "Шпиндель / Охлаждение",
          intervalHours = 500.0,
          warningBeforeHours = 30.0,
          lastDoneMotoHours = 1100.0, // Current ~1616.8 -> next due 1600 -> OVERDUE by ~16.8h!
          lastDoneAt = now - 42 * dayMs,
          lastDoneByName = "Соколов Дмитрий",
          notes = "Заміна масла HLP-46 та перевірка тиску",
          updatedAt = now,
        ),
        MaintenanceTaskEntity(
          id = "mnt-4",
          machineId = "m-04",
          machineCode = "ЧПУ-04",
          title = "Промивка чилера охолодження шпинделя",
          category = "Шпиндель / Охлаждение",
          intervalHours = 300.0,
          warningBeforeHours = 25.0,
          lastDoneMotoHours = 620.0, // Current ~746.1 -> ~174h left -> OK
          lastDoneAt = now - 14 * dayMs,
          lastDoneByName = "Морозова Елена",
          updatedAt = now,
        ),
        MaintenanceTaskEntity(
          id = "mnt-5",
          machineId = "m-06",
          machineCode = "ЧПУ-06",
          title = "Ревізія сервоосі Z1 і пневмоблоку",
          category = "Пневматика / Защита",
          intervalHours = 200.0,
          warningBeforeHours = 20.0,
          lastDoneMotoHours = 1890.0, // Current ~2107.6 -> OVERDUE by ~17.6h!
          lastDoneAt = now - 25 * dayMs,
          lastDoneByName = "Соколов Дмитрий",
          updatedAt = now,
        ),
      )
    db.maintenanceDao().upsertAll(samples)
  }

  suspend fun seedQualityInspectionsIfEmpty(db: CncDatabase) {
    if (db.qualityInspectionDao().getAll().isNotEmpty()) return
    val now = System.currentTimeMillis()
    val samples =
      listOf(
        QualityInspectionEntity(
          id = "qc-1",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          workshop = "Цех №1",
          partCode = "Вал-420-А",
          batchCode = "П-104",
          operationName = "Токарна чистова",
          toolRef = "CNMG 120408",
          inspectorId = "emp-admin",
          inspectorName = "Соколов Дмитрий",
          verdict = "PASS",
          measurementsJson =
            """[{"param":"Діаметр Ø24 h7","nominal":24.0,"minTol":-0.021,"maxTol":0.0,"actual":23.991},{"param":"Довжина L","nominal":68.0,"minTol":-0.1,"maxTol":0.1,"actual":68.01}]""",
          note = "Перша деталь серії відповідає кресленню",
          createdAt = now - 5_400_000L,
        ),
        QualityInspectionEntity(
          id = "qc-2",
          machineId = "m-02",
          machineCode = "ЧПУ-02",
          workshop = "Цех №1",
          partCode = "Втулка-118",
          batchCode = "П-207",
          operationName = "Токарна чистова",
          toolRef = "CNMG 120408",
          inspectorId = "emp-admin",
          inspectorName = "Соколов Дмитрий",
          verdict = "WARN",
          measurementsJson =
            """[{"param":"Зовнішній Ø32","nominal":32.0,"minTol":-0.025,"maxTol":0.025,"actual":32.023},{"param":"Внутр. Ø18 H7","nominal":18.0,"minTol":0.0,"maxTol":0.018,"actual":18.009}]""",
          note = "Ø32 біля верхньої межі — перевірити коректор",
          createdAt = now - 2_700_000L,
        ),
        QualityInspectionEntity(
          id = "qc-3",
          machineId = "m-06",
          machineCode = "ЧПУ-06",
          workshop = "Цех №2",
          partCode = "Ось-8x45",
          batchCode = "П-312",
          operationName = "Відрізка",
          toolRef = "MGMN300-M",
          inspectorId = "emp-op-2",
          inspectorName = "Морозова Елена",
          verdict = "FAIL",
          measurementsJson =
            """[{"param":"Биття торця","nominal":0.0,"minTol":0.0,"maxTol":0.03,"actual":0.048},{"param":"Довжина L","nominal":45.0,"minTol":-0.05,"maxTol":0.05,"actual":45.02}]""",
          note = "Перевищено биття торця, замінити відрізну пластину",
          createdAt = now - 1_200_000L,
        ),
      )
    db.qualityInspectionDao().upsertAll(samples)
  }

  suspend fun seedInventoryIfEmpty(db: CncDatabase) {
    if (db.inventoryDao().getAllItems().isNotEmpty()) return
    val now = System.currentTimeMillis()
    val dayMs = 86_400_000L

    val items =
      listOf(
        InventoryItemEntity(
          id = "inv-bar-1",
          sku = "BR-ST45-40",
          name = "Пруток Ст.45 Ø40",
          category = InventoryCategory.BAR_STOCK.name,
          materialGrade = "Ст.45",
          diameterMm = 40.0,
          unitLengthMm = 3000.0,
          unit = "шт",
          quantity = 14.0,
          minQuantity = 5.0,
          location = "Стелаж А-1",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-bar-2",
          sku = "BR-BRAZH-32",
          name = "Пруток БрАЖ Ø32",
          category = InventoryCategory.BAR_STOCK.name,
          materialGrade = "БрАЖ",
          diameterMm = 32.0,
          unitLengthMm = 2500.0,
          unit = "шт",
          quantity = 2.0, // Low stock!
          minQuantity = 4.0,
          location = "Стелаж А-2",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-bar-3",
          sku = "BR-12X18-30",
          name = "Пруток 12Х18Н10Т Ø30",
          category = InventoryCategory.BAR_STOCK.name,
          materialGrade = "12Х18Н10Т",
          diameterMm = 30.0,
          unitLengthMm = 3000.0,
          unit = "шт",
          quantity = 7.0,
          minQuantity = 3.0,
          location = "Стелаж А-3",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-bar-4",
          sku = "BR-40X-20",
          name = "Пруток 40Х Ø20",
          category = InventoryCategory.BAR_STOCK.name,
          materialGrade = "40Х",
          diameterMm = 20.0,
          unitLengthMm = 3000.0,
          unit = "шт",
          quantity = 11.0,
          minQuantity = 5.0,
          location = "Стелаж Б-1",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-ins-1",
          sku = "PL-MGMN300",
          name = "Пластина відрізна MGMN300-M",
          category = InventoryCategory.INSERT.name,
          materialGrade = "Твердий сплав",
          diameterMm = 3.0,
          unitLengthMm = 0.0,
          unit = "шт",
          quantity = 3.0, // Low stock!
          minQuantity = 10.0,
          location = "Шафа І-1",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-ins-2",
          sku = "PL-CNMG120408",
          name = "Пластина токарна CNMG 120408",
          category = InventoryCategory.INSERT.name,
          materialGrade = "Твердий сплав",
          diameterMm = 12.7,
          unitLengthMm = 0.0,
          unit = "шт",
          quantity = 24.0,
          minQuantity = 10.0,
          location = "Шафа І-1",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-mill-1",
          sku = "FR-EM10-Z4",
          name = "Фреза кінцева Ø10 Z4 AlTiN",
          category = InventoryCategory.END_MILL.name,
          materialGrade = "VHM",
          diameterMm = 10.0,
          unitLengthMm = 72.0,
          unit = "шт",
          quantity = 6.0,
          minQuantity = 3.0,
          location = "Шафа І-2",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-drill-1",
          sku = "SV-6.8-HSS",
          name = "Свердло Ø6.8 мм під M8",
          category = InventoryCategory.DRILL.name,
          materialGrade = "HSS-Co",
          diameterMm = 6.8,
          unitLengthMm = 109.0,
          unit = "шт",
          quantity = 2.0, // Low stock!
          minQuantity = 4.0,
          location = "Шафа І-3",
          updatedAt = now,
        ),
        InventoryItemEntity(
          id = "inv-cool-1",
          sku = "COOL-20L",
          name = "ЗОР концентрат Blasocut",
          category = InventoryCategory.COOLANT.name,
          materialGrade = "Емульсія",
          diameterMm = 0.0,
          unitLengthMm = 0.0,
          unit = "л",
          quantity = 18.0,
          minQuantity = 10.0,
          location = "Бокс ЗОР",
          updatedAt = now,
        ),
      )

    val movements =
      listOf(
        InventoryMovementEntity(
          id = "mv-1",
          itemId = "inv-bar-1",
          itemName = "Пруток Ст.45 Ø40",
          type = MovementType.RECEIPT.name,
          quantityDelta = 15.0,
          balanceAfter = 15.0,
          employeeId = "emp-admin",
          employeeName = "Соколов Дмитрий",
          note = "Поставка від постачальника",
          createdAt = now - 3 * dayMs,
        ),
        InventoryMovementEntity(
          id = "mv-2",
          itemId = "inv-bar-1",
          itemName = "Пруток Ст.45 Ø40",
          type = MovementType.AUTO_DEDUCT.name,
          quantityDelta = -1.0,
          balanceAfter = 14.0,
          employeeId = "emp-op-1",
          employeeName = "Ковалёв Андрей",
          machineId = "m-01",
          machineCode = "ЧПУ-01",
          note = "Автосписання при заміні прутка #4",
          createdAt = now - 12_000_000L,
        ),
        InventoryMovementEntity(
          id = "mv-3",
          itemId = "inv-ins-1",
          itemName = "Пластина відрізна MGMN300-M",
          type = MovementType.ISSUE.name,
          quantityDelta = -2.0,
          balanceAfter = 3.0,
          employeeId = "emp-op-1",
          employeeName = "Ковалёв Андрей",
          machineId = "m-03",
          machineCode = "ЧПУ-03",
          note = "Видача після сколу пластини",
          createdAt = now - 3_600_000L,
        ),
        InventoryMovementEntity(
          id = "mv-4",
          itemId = "inv-mill-1",
          itemName = "Фреза кінцева Ø10 Z4 AlTiN",
          type = MovementType.ISSUE.name,
          quantityDelta = -1.0,
          balanceAfter = 6.0,
          employeeId = "emp-op-2",
          employeeName = "Морозова Елена",
          machineId = "m-04",
          machineCode = "ЧПУ-04",
          note = "Вільна видача на фрезерну серію",
          createdAt = now - dayMs,
        ),
      )

    db.inventoryDao().upsertAllItems(items)
    db.inventoryDao().insertAllMovements(movements)
  }
}
