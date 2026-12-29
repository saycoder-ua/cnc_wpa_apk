package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MachineDao {
  @Query("SELECT * FROM machines ORDER BY code ASC")
  fun observeAll(): Flow<List<MachineEntity>>

  @Query("SELECT * FROM machines ORDER BY code ASC")
  suspend fun getAll(): List<MachineEntity>

  @Query("SELECT * FROM machines WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): MachineEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(machine: MachineEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(machines: List<MachineEntity>)

  @Query("DELETE FROM machines WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface DowntimeDao {
  @Query("SELECT * FROM downtime_events ORDER BY startedAt DESC")
  fun observeAll(): Flow<List<DowntimeEventEntity>>

  @Query("SELECT * FROM downtime_events ORDER BY startedAt DESC")
  suspend fun getAll(): List<DowntimeEventEntity>

  @Query("SELECT * FROM downtime_events WHERE machineId = :machineId AND endedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
  suspend fun getOpenForMachine(machineId: String): DowntimeEventEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(event: DowntimeEventEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(events: List<DowntimeEventEntity>)
}

@Dao
interface DefectDao {
  @Query("SELECT * FROM defect_records ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<DefectRecordEntity>>

  @Query("SELECT * FROM defect_records ORDER BY createdAt DESC")
  suspend fun getAll(): List<DefectRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(record: DefectRecordEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(records: List<DefectRecordEntity>)
}

@Dao
interface SosDao {
  @Query("SELECT * FROM sos_alerts ORDER BY CASE WHEN status = 'OPEN' THEN 0 WHEN status = 'ACCEPTED' THEN 1 ELSE 2 END, createdAt DESC")
  fun observeAll(): Flow<List<SosAlertEntity>>

  @Query("SELECT * FROM sos_alerts ORDER BY createdAt DESC")
  suspend fun getAll(): List<SosAlertEntity>

  @Query("SELECT * FROM sos_alerts WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): SosAlertEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(alert: SosAlertEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(alerts: List<SosAlertEntity>)
}

@Dao
interface EmployeeDao {
  @Query("SELECT * FROM employees ORDER BY CASE WHEN role = 'ADMIN' THEN 0 WHEN role = 'ACCOUNTANT' THEN 1 WHEN role = 'OPERATOR' THEN 2 ELSE 3 END, fullName ASC")
  fun observeAll(): Flow<List<EmployeeEntity>>

  @Query("SELECT * FROM employees ORDER BY fullName ASC")
  suspend fun getAll(): List<EmployeeEntity>

  @Query("SELECT * FROM employees WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): EmployeeEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(employee: EmployeeEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(employees: List<EmployeeEntity>)

  @Update
  suspend fun update(employee: EmployeeEntity)

  @Query("DELETE FROM employees WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface ShiftTemplateDao {
  @Query("SELECT * FROM shift_templates ORDER BY isDefault DESC, name ASC")
  fun observeAll(): Flow<List<ShiftTemplateEntity>>

  @Query("SELECT * FROM shift_templates ORDER BY isDefault DESC, name ASC")
  suspend fun getAll(): List<ShiftTemplateEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(template: ShiftTemplateEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(templates: List<ShiftTemplateEntity>)

  @Query("DELETE FROM shift_templates WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface TimesheetDao {
  @Query("SELECT * FROM timesheet_entries ORDER BY dateIso DESC")
  fun observeAll(): Flow<List<TimesheetEntryEntity>>

  @Query("SELECT * FROM timesheet_entries ORDER BY dateIso DESC")
  suspend fun getAll(): List<TimesheetEntryEntity>

  @Query("SELECT * FROM timesheet_entries WHERE employeeId = :employeeId AND dateIso LIKE :monthPrefix ORDER BY dateIso ASC")
  suspend fun getForEmployeeMonth(employeeId: String, monthPrefix: String): List<TimesheetEntryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: TimesheetEntryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entries: List<TimesheetEntryEntity>)

  @Query("DELETE FROM timesheet_entries WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface RegistrationDao {
  @Query("SELECT * FROM registration_requests ORDER BY createdAt DESC")
  fun observeAll(): Flow<List<RegistrationRequestEntity>>

  @Query("SELECT * FROM registration_requests ORDER BY createdAt DESC")
  suspend fun getAll(): List<RegistrationRequestEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(request: RegistrationRequestEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(requests: List<RegistrationRequestEntity>)
}

@Dao
interface AuditDao {
  @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT :limit")
  fun observeRecent(limit: Int = 200): Flow<List<AuditLogEntity>>

  @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT :limit")
  suspend fun getRecent(limit: Int = 200): List<AuditLogEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entry: AuditLogEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(entries: List<AuditLogEntity>)
}

@Dao
interface ProductionOrderDao {
  @Query("SELECT * FROM production_orders ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 WHEN status = 'QUEUED' THEN 1 ELSE 2 END, priority ASC, createdAt ASC")
  fun observeAll(): Flow<List<ProductionOrderEntity>>

  @Query("SELECT * FROM production_orders ORDER BY createdAt ASC")
  suspend fun getAll(): List<ProductionOrderEntity>

  @Query("SELECT * FROM production_orders WHERE machineId = :machineId ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 WHEN status = 'QUEUED' THEN 1 ELSE 2 END, priority ASC, createdAt ASC")
  suspend fun getForMachine(machineId: String): List<ProductionOrderEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(order: ProductionOrderEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(orders: List<ProductionOrderEntity>)

  @Query("DELETE FROM production_orders WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface ShiftHandoverDao {
  @Query("SELECT * FROM shift_handovers ORDER BY createdAt DESC LIMIT 50")
  fun observeRecent(): Flow<List<ShiftHandoverEntity>>

  @Query("SELECT * FROM shift_handovers ORDER BY createdAt DESC")
  suspend fun getAll(): List<ShiftHandoverEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(handover: ShiftHandoverEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(handovers: List<ShiftHandoverEntity>)
}

@Dao
interface InventoryDao {
  @Query("SELECT * FROM inventory_items ORDER BY CASE WHEN quantity <= minQuantity THEN 0 ELSE 1 END, category ASC, name ASC")
  fun observeAllItems(): Flow<List<InventoryItemEntity>>

  @Query("SELECT * FROM inventory_items ORDER BY name ASC")
  suspend fun getAllItems(): List<InventoryItemEntity>

  @Query("SELECT * FROM inventory_items WHERE id = :id LIMIT 1")
  suspend fun getItemById(id: String): InventoryItemEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertItem(item: InventoryItemEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAllItems(items: List<InventoryItemEntity>)

  @Query("DELETE FROM inventory_items WHERE id = :id")
  suspend fun deleteItemById(id: String)

  @Query("SELECT * FROM inventory_movements ORDER BY createdAt DESC LIMIT 200")
  fun observeRecentMovements(): Flow<List<InventoryMovementEntity>>

  @Query("SELECT * FROM inventory_movements ORDER BY createdAt DESC")
  suspend fun getAllMovements(): List<InventoryMovementEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMovement(movement: InventoryMovementEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAllMovements(movements: List<InventoryMovementEntity>)
}

@Dao
interface ShiftChecklistDao {
  @Query("SELECT * FROM shift_checklists ORDER BY createdAt DESC LIMIT 200")
  fun observeRecent(): Flow<List<ShiftChecklistEntity>>

  @Query("SELECT * FROM shift_checklists ORDER BY createdAt DESC")
  suspend fun getAll(): List<ShiftChecklistEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(checklist: ShiftChecklistEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(checklists: List<ShiftChecklistEntity>)
}

@Dao
interface QualityInspectionDao {
  @Query("SELECT * FROM quality_inspections ORDER BY createdAt DESC LIMIT 200")
  fun observeRecent(): Flow<List<QualityInspectionEntity>>

  @Query("SELECT * FROM quality_inspections ORDER BY createdAt DESC")
  suspend fun getAll(): List<QualityInspectionEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(inspection: QualityInspectionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(inspections: List<QualityInspectionEntity>)

  @Query("DELETE FROM quality_inspections WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface MaintenanceDao {
  @Query("SELECT * FROM maintenance_tasks ORDER BY machineCode ASC, title ASC")
  fun observeAll(): Flow<List<MaintenanceTaskEntity>>

  @Query("SELECT * FROM maintenance_tasks ORDER BY machineCode ASC, title ASC")
  suspend fun getAll(): List<MaintenanceTaskEntity>

  @Query("SELECT * FROM maintenance_tasks WHERE machineId = :machineId ORDER BY title ASC")
  suspend fun getForMachine(machineId: String): List<MaintenanceTaskEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(task: MaintenanceTaskEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(tasks: List<MaintenanceTaskEntity>)

  @Query("DELETE FROM maintenance_tasks WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface TechCardDao {
  @Query("SELECT * FROM tech_cards ORDER BY partCode ASC, isActiveVersion DESC, updatedAt DESC")
  fun observeAll(): Flow<List<TechCardEntity>>

  @Query("SELECT * FROM tech_cards ORDER BY partCode ASC, isActiveVersion DESC, updatedAt DESC")
  suspend fun getAll(): List<TechCardEntity>

  @Query("SELECT * FROM tech_cards WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): TechCardEntity?

  @Query("SELECT * FROM tech_cards WHERE machineId = :machineId ORDER BY isActiveVersion DESC, updatedAt DESC")
  suspend fun getForMachine(machineId: String): List<TechCardEntity>

  @Query("SELECT * FROM tech_cards WHERE partCode = :partCode ORDER BY isActiveVersion DESC, updatedAt DESC")
  suspend fun getForPartCode(partCode: String): List<TechCardEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(card: TechCardEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(cards: List<TechCardEntity>)

  @Query("DELETE FROM tech_cards WHERE id = :id")
  suspend fun deleteById(id: String)
}

