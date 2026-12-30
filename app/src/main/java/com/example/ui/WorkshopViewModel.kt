package com.example.ui

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppLanguage
import com.example.data.AuditLogEntity
import com.example.data.CncDatabase
import com.example.data.DefectRecordEntity
import com.example.data.DefaultPermissions
import com.example.data.DowntimeCatalog
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.MaintenanceTaskEntity
import com.example.data.MovementType
import com.example.data.ProductionOrderEntity
import com.example.data.QualityInspectionEntity
import com.example.data.RegistrationRequestEntity
import com.example.data.RequestStatus
import com.example.data.RolePermission
import com.example.data.ShiftChecklistEntity
import com.example.data.ShiftHandoverEntity
import com.example.data.ShiftTemplateEntity
import com.example.data.SosAlertEntity
import com.example.data.SosCategory
import com.example.data.SosStatus
import com.example.data.SyncStateKind
import com.example.data.TechCardEntity
import com.example.data.TimesheetEntryEntity
import com.example.data.UserRole
import com.example.data.WorkshopConfig
import com.example.data.WorkshopPreferences
import com.example.data.WorkshopSeeder
import com.example.data.labelFor
import com.example.data.localizedLabel
import com.example.domain.BackupJsonCodec
import com.example.domain.CheckItemResult
import com.example.domain.CsvExporter
import com.example.domain.FormatUtils
import com.example.domain.InventoryCalculator
import com.example.domain.InventoryCsvCodec
import com.example.domain.MeasurementItem
import com.example.domain.MeasurementVerdict
import com.example.domain.PayrollCalculator
import com.example.domain.QrPairingCodec
import com.example.domain.QualityToleranceEngine
import com.example.domain.ShiftChecklistHelper
import com.example.domain.TelegramBotCommand
import com.example.domain.TelegramBotFormatter
import com.example.domain.ToolWearEngine
import com.example.security.PinSecurity
import com.example.service.CncNotificationHelper
import com.example.service.MonitoringForegroundService
import com.example.service.ToolAndMaintenanceAlertCoordinator
import com.example.sync.CncServerClient
import com.example.sync.GoogleSheetsClient
import com.example.sync.LocalServerStatus
import com.example.sync.LocalSyncHttpServer
import com.example.sync.NetworkResult
import com.example.sync.OfflineMutation
import com.example.sync.OfflineSyncQueueStore
import com.example.sync.PendingSyncSummary
import com.example.sync.SyncConflictLogStore
import com.example.sync.SyncConflictRecord
import com.example.sync.SyncMergeEngine
import com.example.sync.TelegramBotClient
import com.example.sync.TelegramUpdate
import com.example.sync.WorkshopSnapshot
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject

class WorkshopViewModel(application: Application) : AndroidViewModel(application) {
  private val db = CncDatabase.getInstance(application)
  private val prefs = WorkshopPreferences(application)
  private val offlineQueueStore = OfflineSyncQueueStore(application)
  val offlineQueueCount: StateFlow<Int> = offlineQueueStore.pendingCount
  val offlineQueueItems: StateFlow<List<OfflineMutation>> = offlineQueueStore.items

  private val conflictLogStore = SyncConflictLogStore(application)
  val syncConflicts: StateFlow<List<SyncConflictRecord>> = conflictLogStore.records

  private val connectivityManager =
    application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
  private var networkCallbackRegistered = false
  private val reconnectCallback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        val cfg = _config.value
        val hasServer = cfg.serverUrl.isNotBlank() && cfg.serverKey.isNotBlank()
        val hasPending = offlineQueueStore.pendingCount.value > 0
        if (hasServer && (hasPending || cfg.autoSyncIntervalSec > 0) && _syncState.value != SyncStateKind.SYNCING) {
          syncNow(silent = true)
        }
      }

      override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!validated) return
        val cfg = _config.value
        val hasServer = cfg.serverUrl.isNotBlank() && cfg.serverKey.isNotBlank()
        if (hasServer && offlineQueueStore.pendingCount.value > 0 && _syncState.value != SyncStateKind.SYNCING) {
          syncNow(silent = true)
        }
      }
    }

  private val _config = MutableStateFlow(prefs.loadConfig())
  val config: StateFlow<WorkshopConfig> = _config.asStateFlow()

  private val _permissions = MutableStateFlow(prefs.loadPermissions())
  val permissions: StateFlow<Map<UserRole, RolePermission>> = _permissions.asStateFlow()

  private val _currentUser = MutableStateFlow<EmployeeEntity?>(null)
  val currentUser: StateFlow<EmployeeEntity?> = _currentUser.asStateFlow()

  private val _lastEmployeeId = MutableStateFlow(prefs.loadLastEmployeeId())
  val lastEmployeeId: StateFlow<String?> = _lastEmployeeId.asStateFlow()

  private val _nowMillis = MutableStateFlow(System.currentTimeMillis())
  val nowMillis: StateFlow<Long> = _nowMillis.asStateFlow()

  private val _syncState =
    MutableStateFlow(
      if (prefs.loadConfig().serverUrl.isBlank()) SyncStateKind.LOCAL else SyncStateKind.SYNCED
    )
  val syncState: StateFlow<SyncStateKind> = _syncState.asStateFlow()

  private val _selectedMonth = MutableStateFlow(YearMonth.now())
  val selectedMonth: StateFlow<YearMonth> = _selectedMonth.asStateFlow()

  private val _selectedEmployeeIdForTimesheet = MutableStateFlow<String?>(null)
  val selectedEmployeeIdForTimesheet: StateFlow<String?> =
    _selectedEmployeeIdForTimesheet.asStateFlow()

  private val _loginError = MutableStateFlow<String?>(null)
  val loginError: StateFlow<String?> = _loginError.asStateFlow()

  private val _lastPingLatencyMs = MutableStateFlow<Long?>(null)
  val lastPingLatencyMs: StateFlow<Long?> = _lastPingLatencyMs.asStateFlow()

  private var failedAttempts = 0
  private var lockoutUntilMillis = 0L

  private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 10)
  val snackbarMessages = _snackbarMessages.asSharedFlow()

  private val alarmTelegramDispatchedKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())
  private val sosTelegramDispatchedIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

  private val localSyncServer =
    LocalSyncHttpServer(
      workshopNameProvider = { _config.value.workshopName },
      deviceIdProvider = { _config.value.deviceId },
      mergeHandler = { incoming ->
        val local = collectSnapshot()
        val prevMachineStatusById = local.machines.associate { it.id to it.statusEnum }
        val prevSosIds = local.sosAlerts.map { it.id }.toSet()
        val merged = SyncMergeEngine.merge(local, incoming)
        applySnapshot(merged.snapshot)
        if (merged.conflicts.isNotEmpty()) {
          conflictLogStore.appendAll(merged.conflicts, source = "LAN_CLIENT")
        }
        checkToolAndMaintenanceAlertsNow()
        dispatchInstantServerAlertsAsync(
          merged = merged.snapshot,
          prevMachineStatusById = prevMachineStatusById,
          prevSosIds = prevSosIds,
        )
        merged.snapshot
      },
      assetProvider = { path -> readPwaAsset(path) },
    )
  val localServerStatus: StateFlow<LocalServerStatus> = localSyncServer.status

  private var lastTgUpdateOffset = 0L
  private var tgUpdatesPrimedForToken = ""
  private var lastAutoSentQrFingerprint: String? = null

  val machines: StateFlow<List<MachineEntity>> =
    db.machineDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val downtimes: StateFlow<List<DowntimeEventEntity>> =
    db.downtimeDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val defects: StateFlow<List<DefectRecordEntity>> =
    db.defectDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val sosAlerts: StateFlow<List<SosAlertEntity>> =
    db.sosDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val employees: StateFlow<List<EmployeeEntity>> =
    db.employeeDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val shiftTemplates: StateFlow<List<ShiftTemplateEntity>> =
    db.shiftTemplateDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val timesheets: StateFlow<List<TimesheetEntryEntity>> =
    db.timesheetDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val registrations: StateFlow<List<RegistrationRequestEntity>> =
    db.registrationDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val auditLogs: StateFlow<List<AuditLogEntity>> =
    db.auditDao().observeRecent(200).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val productionOrders: StateFlow<List<ProductionOrderEntity>> =
    db.productionOrderDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val shiftHandovers: StateFlow<List<ShiftHandoverEntity>> =
    db.shiftHandoverDao().observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val inventoryItems: StateFlow<List<InventoryItemEntity>> =
    db.inventoryDao().observeAllItems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val inventoryMovements: StateFlow<List<InventoryMovementEntity>> =
    db.inventoryDao().observeRecentMovements().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val shiftChecklists: StateFlow<List<ShiftChecklistEntity>> =
    db.shiftChecklistDao().observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val qualityInspections: StateFlow<List<QualityInspectionEntity>> =
    db.qualityInspectionDao().observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val maintenanceTasks: StateFlow<List<MaintenanceTaskEntity>> =
    db.maintenanceDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val techCards: StateFlow<List<TechCardEntity>> =
    db.techCardDao().observeAll().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pendingSyncSummary: StateFlow<PendingSyncSummary> =
    combine(
        combine(downtimes, defects, sosAlerts, timesheets, productionOrders) { dt, df, sos, ts, ord ->
          PendingSyncSummary(
            downtimes = dt.count { !it.synced },
            defects = df.count { !it.synced },
            sosAlerts = sos.count { !it.synced },
            timesheets = ts.count { !it.synced },
            productionOrders = ord.count { !it.synced },
            totalTracked = dt.size + df.size + sos.size + ts.size + ord.size,
          )
        },
        combine(shiftHandovers, inventoryItems, inventoryMovements, shiftChecklists, auditLogs) { h, inv, mv, cl, aud ->
          PendingSyncSummary(
            shiftHandovers = h.count { !it.synced },
            inventoryItems = inv.count { !it.synced },
            inventoryMovements = mv.count { !it.synced },
            shiftChecklists = cl.count { !it.synced },
            auditLogs = aud.count { !it.synced },
            totalTracked = h.size + inv.size + mv.size + cl.size + aud.size,
          )
        },
        combine(qualityInspections, maintenanceTasks, techCards) { qi, mnt, tc ->
          intArrayOf(
            qi.count { !it.synced },
            mnt.count { !it.synced },
            tc.count { !it.synced },
            qi.size + mnt.size + tc.size,
          )
        },
      ) { a, b, c ->
        PendingSyncSummary(
          downtimes = a.downtimes,
          defects = a.defects,
          sosAlerts = a.sosAlerts,
          timesheets = a.timesheets,
          productionOrders = a.productionOrders,
          shiftHandovers = b.shiftHandovers,
          inventoryItems = b.inventoryItems,
          inventoryMovements = b.inventoryMovements,
          shiftChecklists = b.shiftChecklists,
          qualityInspections = c[0],
          maintenanceTasks = c[1],
          techCards = c[2],
          auditLogs = b.auditLogs,
          totalTracked = a.totalTracked + b.totalTracked + c[3],
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PendingSyncSummary())

  init {
    viewModelScope.launch {
      WorkshopSeeder.seedIfEmpty(db, _config.value.deviceId)
      if (!prefs.isBrigadeRosterV2Seeded()) {
        WorkshopSeeder.ensureFourBrigadeRoster(db)
        prefs.markBrigadeRosterV2Seeded()
      }
      if (!prefs.isMillingBarV3Seeded()) {
        WorkshopSeeder.ensureMillingBarDefaults(db)
        prefs.markMillingBarV3Seeded()
      }
      if (!prefs.isBrigadeTimesheetsV4Seeded()) {
        WorkshopSeeder.ensureFourBrigadeTimesheetsSeeded(db, _config.value.deviceId)
        prefs.markBrigadeTimesheetsV4Seeded()
      }
      WorkshopSeeder.seedInventoryIfEmpty(db)
      WorkshopSeeder.seedQualityInspectionsIfEmpty(db)
      WorkshopSeeder.seedMaintenanceIfEmpty(db)
      WorkshopSeeder.seedTechCardsIfEmpty(db)
    }
    if (_config.value.backgroundMonitorEnabled && CncNotificationHelper.hasNotificationPermission(getApplication())) {
      runCatching { MonitoringForegroundService.start(getApplication()) }
    }
    runCatching {
      connectivityManager?.registerDefaultNetworkCallback(reconnectCallback)
      networkCallbackRegistered = true
    }
    // Live 1-second clock tick for series timers & SOS response waiting timers
    viewModelScope.launch {
      while (true) {
        delay(1000L)
        _nowMillis.value = System.currentTimeMillis()
      }
    }
    // Optional background auto-sync loop for real-time remote Admin Dashboard updates
    viewModelScope.launch {
      var elapsedSec = 0
      while (true) {
        delay(1000L)
        val interval = _config.value.autoSyncIntervalSec
        if (interval > 0 && _config.value.serverUrl.isNotBlank() && _config.value.serverKey.isNotBlank()) {
          elapsedSec++
          if (elapsedSec >= interval && _syncState.value != SyncStateKind.SYNCING) {
            elapsedSec = 0
            syncNow(silent = true)
          }
        } else {
          elapsedSec = 0
        }
      }
    }
    // Telegram bot getUpdates polling loop for monitoring & admin-only remote commands
    viewModelScope.launch {
      while (true) {
        delay(3500L)
        val cfg = _config.value
        val token = cfg.telegramBotToken.trim()
        if (!cfg.tgBotPollingEnabled || token.isEmpty() || (cfg.telegramAdminId.isBlank() && cfg.telegramChatId.isBlank())) {
          continue
        }
        if (tgUpdatesPrimedForToken != token) {
          lastTgUpdateOffset = 0L
        }
        when (val res = TelegramBotClient.getUpdates(token, lastTgUpdateOffset)) {
          is NetworkResult.Success -> {
            val updates = res.data
            if (tgUpdatesPrimedForToken != token) {
              // Skip backlog of old messages when starting polling for this token
              tgUpdatesPrimedForToken = token
              val maxId = updates.maxOfOrNull { it.updateId } ?: 0L
              if (maxId > 0L) lastTgUpdateOffset = maxId + 1L
            } else {
              for (u in updates) {
                if (u.updateId >= lastTgUpdateOffset) {
                  lastTgUpdateOffset = u.updateId + 1L
                }
                handleTelegramUpdate(u)
              }
            }
          }
          is NetworkResult.Error -> Unit
        }
      }
    }
    // Automated Push & Telegram monitor for cutting tool remaining life (<10%) & scheduled maintenance
    viewModelScope.launch {
      delay(2500L)
      while (true) {
        runCatching {
          ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
        }
        delay(30_000L)
      }
    }
    // Automated end-of-day shift summary digest in Telegram (runs once per day at configured hour)
    viewModelScope.launch {
      delay(5000L)
      while (true) {
        runCatching { maybeDispatchScheduledDailyDigest() }
        delay(60_000L)
      }
    }
  }

  override fun onCleared() {
    if (networkCallbackRegistered) {
      runCatching { connectivityManager?.unregisterNetworkCallback(reconnectCallback) }
      networkCallbackRegistered = false
    }
    localSyncServer.stop()
    super.onCleared()
  }

  private fun readPwaAsset(requestPath: String): Pair<String, ByteArray>? {
    val clean =
      when (requestPath) {
        "/", "/index.html" -> "pwa/index.html" to "text/html; charset=utf-8"
        "/manifest.webmanifest", "/manifest.json" -> "pwa/manifest.webmanifest" to "application/manifest+json; charset=utf-8"
        "/sw.js" -> "pwa/sw.js" to "application/javascript; charset=utf-8"
        "/sync-store.js" -> "pwa/sync-store.js" to "application/javascript; charset=utf-8"
        else -> return null
      }
    return runCatching {
      val bytes = getApplication<Application>().assets.open(clean.first).use { it.readBytes() }
      clean.second to bytes
    }.getOrNull()
  }

  fun currentPermissions(): RolePermission {
    val user = _currentUser.value ?: return DefaultPermissions.forRole(UserRole.VIEWER)
    return _permissions.value[user.roleEnum] ?: DefaultPermissions.forRole(user.roleEnum)
  }

  fun canControlMachine(machine: MachineEntity): Boolean {
    val user = _currentUser.value ?: return false
    if (user.roleEnum == UserRole.ADMIN) return true
    val p = currentPermissions()
    if (!p.canControlMachines) return false
    if (p.canControlAllMachines) return true
    return machine.assignedOperatorId == user.id || user.assignedMachineSet.contains(machine.id)
  }

  // ---- Authentication & PIN ----

  fun clearLoginError() {
    _loginError.value = null
  }

  fun loginWithPin(employeeId: String, pin: String) {
    val now = System.currentTimeMillis()
    if (now < lockoutUntilMillis) {
      val waitSec = ((lockoutUntilMillis - now) / 1000L).coerceAtLeast(1L)
      _loginError.value = "Слишком много попыток. Повторите через $waitSec сек."
      return
    }
    viewModelScope.launch {
      val emp = db.employeeDao().getById(employeeId)
      if (emp == null || !emp.isActive) {
        _loginError.value = "Учётная запись отключена или не найдена"
        return@launch
      }
      if (PinSecurity.verifyPin(pin, emp.pinHash)) {
        failedAttempts = 0
        lockoutUntilMillis = 0L
        _loginError.value = null
        _currentUser.value = emp
        _lastEmployeeId.value = emp.id
        prefs.saveLastEmployeeId(emp.id)
        _selectedEmployeeIdForTimesheet.value = emp.id
        if (emp.roleEnum == UserRole.ADMIN) {
          updateLocalServerState(isAdmin = true)
          if (_config.value.localServerEnabled) {
            sendLocalServerQrToTelegram(manual = false)
          }
        } else {
          localSyncServer.stop()
        }
        logAudit("LOGIN", emp.fullName, "Вход в систему (${emp.roleEnum.labelRu})")
      } else {
        failedAttempts++
        if (failedAttempts >= 5) {
          lockoutUntilMillis = System.currentTimeMillis() + 30_000L
          failedAttempts = 0
          _loginError.value = "5 неверных попыток. Блокировка на 30 сек."
        } else {
          _loginError.value = "Неверный PIN (попытка $failedAttempts из 5)"
        }
      }
    }
  }

  fun logout() {
    val user = _currentUser.value
    if (user != null) {
      viewModelScope.launch { logAudit("LOGOUT", user.fullName, "Выход с экрана блокировки") }
    }
    localSyncServer.stop()
    _currentUser.value = null
  }

  fun changeOwnPin(newPin: String) {
    val user = _currentUser.value ?: return
    if (newPin.length < 4 || newPin.length > 8 || !newPin.all { it.isDigit() }) {
      emitMessage("PIN должен содержать от 4 до 8 цифр")
      return
    }
    if (newPin == "0000") {
      emitMessage("Заводской PIN 0000 запрещён — выберите другой")
      return
    }
    viewModelScope.launch {
      val updated =
        user.copy(
          pinHash = PinSecurity.hashPin(newPin),
          mustChangePin = false,
          updatedAt = System.currentTimeMillis(),
        )
      db.employeeDao().upsert(updated)
      _currentUser.value = updated
      logAudit("PIN_CHANGED", user.fullName, "PIN-код успешно изменён")
      emitMessage("PIN-код обновлён")
    }
  }

  // ---- Machine Control, Timers, 11 Downtime Reasons, Bar Stock, Defects ----

  fun startOrResumeMachine(machine: MachineEntity) {
    if (!canControlMachine(machine)) {
      emitMessage("Недостаточно прав для управления станком ${machine.code}")
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val openDt = db.downtimeDao().getOpenForMachine(machine.id)
      if (openDt != null) {
        val durSec = ((now - openDt.startedAt) / 1000L).coerceAtLeast(0L)
        db.downtimeDao().upsert(openDt.copy(endedAt = now, durationSec = durSec, synced = false))
        offlineQueueStore.enqueue("downtime", openDt.id, now, 2L, _config.value.deviceId)
      }
      val committedSetupMs = machine.currentSetupMillis(now)
      val start = if (machine.seriesStartMillis == 0L) now else machine.seriesStartMillis
      val updated =
        machine.copy(
          status = MachineStatus.RUNNING.name,
          seriesStartMillis = start,
          lastTickMillis = now,
          setupElapsedMillis = committedSetupMs,
          setupStartedAtMillis = 0L,
          currentDowntimeReasonCode = null,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)
      logAudit(
        "MACHINE_RUN",
        machine.code,
        if (machine.statusEnum == MachineStatus.SETUP) {
          "Запуск после наладки (SMED: ${FormatUtils.formatDurationShortSec(committedSetupMs / 1000L)})"
        } else {
          "Запуск / возобновление серии"
        },
      )
      emitMessage("${machine.code}: запущен")
    }
  }

  fun startMachineSetup(machine: MachineEntity, resetSetupTimer: Boolean = false) {
    val lang = _config.value.language
    if (!canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для наладки ${machine.code}"
        else "Недостаточно прав для наладки ${machine.code}"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val elapsed = machine.currentElapsedRunMillis(now)
      val baseSetupMs =
        if (resetSetupTimer) 0L
        else if (machine.statusEnum == MachineStatus.SETUP && machine.setupStartedAtMillis > 0L) {
          machine.currentSetupMillis(now)
        } else {
          machine.setupElapsedMillis
        }
      val openDt = db.downtimeDao().getOpenForMachine(machine.id)
      if (openDt != null) {
        val durSec = ((now - openDt.startedAt) / 1000L).coerceAtLeast(0L)
        db.downtimeDao().upsert(openDt.copy(endedAt = now, durationSec = durSec, synced = false))
      }
      val committedBarMm = if (machine.barStockEnabled) machine.liveBarRemainingMm(now) else machine.barRemainingMm
      val updated =
        machine.copy(
          status = MachineStatus.SETUP.name,
          elapsedRunMillis = elapsed,
          lastTickMillis = now,
          barRemainingMm = committedBarMm,
          setupElapsedMillis = baseSetupMs,
          setupStartedAtMillis = now,
          currentDowntimeReasonCode = 1,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)
      val user = _currentUser.value
      val reasonLabel = DowntimeCatalog.labelFor(1)
      db.downtimeDao().upsert(
        DowntimeEventEntity(
          id = UUID.randomUUID().toString(),
          machineId = machine.id,
          machineCode = machine.code,
          reasonCode = 1,
          reasonLabel = reasonLabel,
          note =
            if (machine.programNumber.isNotBlank()) "SMED наладка · УП ${machine.programNumber}"
            else "SMED наладка",
          startedAt = now,
          operatorId = user?.id,
          operatorName = user?.fullName.orEmpty(),
        )
      )
      logAudit("MACHINE_SETUP", machine.code, "Запущен таймер SMED (цель ${machine.setupTargetMin} мин)")
      emitMessage(
        if (lang == AppLanguage.UK) "${machine.code}: наладка SMED запущена (ціль ${machine.setupTargetMin} хв)"
        else "${machine.code}: наладка SMED запущена (цель ${machine.setupTargetMin} мин)"
      )
    }
  }

  fun saveMachineSetupCard(
    machine: MachineEntity,
    programNumber: String,
    setupNotes: String,
    drawingPhotoPath: String,
    setupTargetMin: Int,
  ) {
    val lang = _config.value.language
    if (!canControlMachine(machine) && _currentUser.value?.roleEnum != UserRole.ADMIN) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для зміни карти наладки"
        else "Недостаточно прав для изменения карты наладки"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val cleanProgram = programNumber.trim()
      val cleanNotes = setupNotes.trim()
      val cleanPhoto = drawingPhotoPath.trim()
      val cleanTarget = setupTargetMin.coerceIn(5, 480)
      db.machineDao().upsert(
        machine.copy(
          programNumber = cleanProgram,
          setupNotes = cleanNotes,
          drawingPhotoPath = cleanPhoto,
          setupTargetMin = cleanTarget,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      )
      val activeOrder = db.productionOrderDao().getForMachine(machine.id).firstOrNull { it.status == "ACTIVE" }
      if (activeOrder != null) {
        db.productionOrderDao().upsert(
          activeOrder.copy(
            programNumber = cleanProgram,
            setupNotes = cleanNotes,
            drawingPhotoPath = cleanPhoto,
            setupTargetMin = cleanTarget,
            updatedAt = now,
            version = activeOrder.version + 1,
            synced = false,
          )
        )
      }
      logAudit("SETUP_CARD_SAVE", machine.code, "УП: ${cleanProgram.ifBlank { "-" }}, SMED: $cleanTarget мин")
      emitMessage(
        if (lang == AppLanguage.UK) "${machine.code}: карту наладки збережено"
        else "${machine.code}: карта наладки сохранена"
      )
    }
  }

  fun pauseMachineWithReason(machine: MachineEntity, reasonCode: Int, note: String, isAlarm: Boolean = false) {
    if (!canControlMachine(machine)) {
      emitMessage("Недостаточно прав для остановки ${machine.code}")
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val elapsed = machine.currentElapsedRunMillis(now)
      val reasonLabel = DowntimeCatalog.labelFor(reasonCode)
      val targetStatus = if (isAlarm || reasonCode == 5) MachineStatus.ALARM else if (reasonCode == 1) MachineStatus.SETUP else MachineStatus.PAUSED
      val newSetupElapsed =
        if (machine.statusEnum == MachineStatus.SETUP) machine.currentSetupMillis(now)
        else machine.setupElapsedMillis
      val newSetupStarted =
        when {
          targetStatus == MachineStatus.SETUP && machine.setupStartedAtMillis > 0L -> machine.setupStartedAtMillis
          targetStatus == MachineStatus.SETUP -> now
          else -> 0L
        }
      val committedBarMm = if (machine.barStockEnabled) machine.liveBarRemainingMm(now) else machine.barRemainingMm
      val updated =
        machine.copy(
          status = targetStatus.name,
          elapsedRunMillis = elapsed,
          lastTickMillis = now,
          barRemainingMm = committedBarMm,
          setupElapsedMillis = newSetupElapsed,
          setupStartedAtMillis = newSetupStarted,
          currentDowntimeReasonCode = reasonCode,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)

      val openDt = db.downtimeDao().getOpenForMachine(machine.id)
      if (openDt != null) {
        val durSec = ((now - openDt.startedAt) / 1000L).coerceAtLeast(0L)
        db.downtimeDao().upsert(openDt.copy(endedAt = now, durationSec = durSec, synced = false))
        offlineQueueStore.enqueue("downtime", openDt.id, now, 2L, _config.value.deviceId)
      }
      val user = _currentUser.value
      val newDt =
        DowntimeEventEntity(
          id = UUID.randomUUID().toString(),
          machineId = machine.id,
          machineCode = machine.code,
          reasonCode = reasonCode,
          reasonLabel = reasonLabel,
          note = note.trim(),
          startedAt = now,
          operatorId = user?.id,
          operatorName = user?.fullName.orEmpty(),
        )
      db.downtimeDao().upsert(newDt)
      offlineQueueStore.enqueue("downtime", newDt.id, now, 1L, _config.value.deviceId)
      logAudit("MACHINE_PAUSE", machine.code, "Причина #$reasonCode: $reasonLabel")
      emitMessage("${machine.code}: ${DowntimeCatalog.labelFor(reasonCode, _config.value.language)}")
      if (isAlarm || reasonCode == 5) {
        val lang = _config.value.language
        CncNotificationHelper.showDowntimeAlert(
          context = getApplication(),
          notificationId = machine.id.hashCode(),
          title = "⚠️ ${machine.code}: ${targetStatus.localizedLabel(lang)}",
          body = "${machine.name} · ${DowntimeCatalog.labelFor(reasonCode, lang)}${if (note.isNotBlank()) " — ${note.trim()}" else ""}",
        )
      }
      if (targetStatus == MachineStatus.ALARM) {
        dispatchServerAlarmReport(
          machine = updated,
          downtime = newDt,
          operatorName = user?.fullName.orEmpty(),
          sourceLabel = "Сервер / Цех",
        )
      } else {
        val esc = TelegramBotFormatter::escapeHtml
        notifyTelegramIfConfigured(
          isEnabled = _config.value.tgNotifyPause,
          text = "⏸ <b>${esc(machine.code)}</b> (${esc(machine.name)})\nСтатус: ${esc(targetStatus.labelRu)}\nПричина: ${esc(reasonLabel)}${if (note.isNotBlank()) "\nКомментарий: <i>${esc(note.trim())}</i>" else ""}",
        )
      }
    }
  }

  fun pauseAllRunningMachines() {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) {
      emitMessage("Массовая пауза доступна только администратору")
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val running = db.machineDao().getAll().filter { it.statusEnum == MachineStatus.RUNNING }
      for (m in running) {
        val updated =
          m.copy(
            status = MachineStatus.PAUSED.name,
            elapsedRunMillis = m.currentElapsedRunMillis(now),
            lastTickMillis = now,
            barRemainingMm = if (m.barStockEnabled) m.liveBarRemainingMm(now) else m.barRemainingMm,
            currentDowntimeReasonCode = 11,
            updatedAt = now,
            updatedByDeviceId = _config.value.deviceId,
            version = m.version + 1,
          )
        db.machineDao().upsert(updated)
        db.downtimeDao()
          .upsert(
            DowntimeEventEntity(
              id = UUID.randomUUID().toString(),
              machineId = m.id,
              machineCode = m.code,
              reasonCode = 11,
              reasonLabel = DowntimeCatalog.labelFor(11),
              note = "Массовая пауза администратором",
              startedAt = now,
              operatorId = user.id,
              operatorName = user.fullName,
            )
          )
      }
      logAudit("PAUSE_ALL", "Цех", "Остановлено станков: ${running.size}")
      emitMessage("Остановлено станков: ${running.size}")
      if (running.isNotEmpty()) {
        notifyTelegramIfConfigured(
          isEnabled = _config.value.tgNotifyPause,
          text = "🛑 <b>Массовая пауза</b> (/pause_all)\nОстановлено станков: <b>${running.size}</b>\nИнициатор: ${TelegramBotFormatter.escapeHtml(user.fullName)}",
        )
      }
    }
  }

  fun adjustCompletedQty(machine: MachineEntity, delta: Int) {
    if (!canControlMachine(machine)) {
      emitMessage("Нет прав на изменение выработки ${machine.code}")
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val newQty = (machine.completedQty + delta).coerceAtLeast(0)
      val actualDelta = newQty - machine.completedQty
      var newBarRemaining = machine.barRemainingMm
      var newStatus = machine.status
      var newReason = machine.currentDowntimeReasonCode
      var newElapsed = machine.elapsedRunMillis
      var autoPaused = false

      if (machine.barStockEnabled && actualDelta != 0) {
        newBarRemaining = (machine.barRemainingMm - actualDelta * machine.stepPerPartMm).coerceIn(0.0, machine.barLengthMm.coerceAtLeast(machine.barRemainingMm))
        val remainingParts = kotlin.math.floor(newBarRemaining / machine.stepPerPartMm).toInt()
        if (actualDelta > 0 && remainingParts <= 0 && machine.autoPauseOnLowBar && machine.statusEnum == MachineStatus.RUNNING) {
          newStatus = MachineStatus.PAUSED.name
          newReason = 3 // Waiting for material / bar
          newElapsed = machine.currentElapsedRunMillis(now)
          autoPaused = true
        }
      }

      val resetTick = autoPaused || (actualDelta > 0 && machine.statusEnum == MachineStatus.RUNNING)
      val committedElapsed =
        if (resetTick && machine.statusEnum == MachineStatus.RUNNING) machine.currentElapsedRunMillis(now)
        else newElapsed
      val updated =
        machine.copy(
          completedQty = newQty,
          barRemainingMm = newBarRemaining,
          status = newStatus,
          currentDowntimeReasonCode = newReason,
          elapsedRunMillis = committedElapsed,
          lastTickMillis = if (resetTick) now else machine.lastTickMillis,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)

      // Keep active queued order progress in sync with machine part counter
      if (actualDelta != 0) {
        val activeOrder = db.productionOrderDao().getForMachine(machine.id).firstOrNull { it.status == "ACTIVE" }
        if (activeOrder != null) {
          db.productionOrderDao().upsert(activeOrder.copy(completedQty = newQty))
        }
      }

      if (autoPaused) {
        val user = _currentUser.value
        val lang = _config.value.language
        db.downtimeDao()
          .upsert(
            DowntimeEventEntity(
              id = UUID.randomUUID().toString(),
              machineId = machine.id,
              machineCode = machine.code,
              reasonCode = 3,
              reasonLabel = DowntimeCatalog.labelFor(3),
              note = "Автопауза: закончился пруток",
              startedAt = now,
              operatorId = user?.id,
              operatorName = user?.fullName.orEmpty(),
            )
          )
        logAudit("BAR_AUTOPAUSE", machine.code, "Автопауза: остаток прутка ${"%.0f".format(newBarRemaining)} мм")
        val barMsg =
          if (lang == AppLanguage.UK) "${machine.code}: автопауза — закінчився пруток!"
          else "${machine.code}: автопауза — закончился пруток!"
        emitMessage(barMsg)
        CncNotificationHelper.showDowntimeAlert(
          context = getApplication(),
          notificationId = machine.id.hashCode() + 31,
          title = "⚠️ ${machine.code}: ${if (lang == AppLanguage.UK) "Пруток закінчився" else "Пруток закончился"}",
          body = barMsg,
        )
        notifyTelegramIfConfigured(
          isEnabled = _config.value.tgNotifyLowBar,
          text = "⚠️ <b>${TelegramBotFormatter.escapeHtml(machine.code)}</b>: автопауза!\nЗакончился пруток (остаток ${"%.0f".format(newBarRemaining)} мм). Загрузите новый пруток.",
        )
      }
      if (actualDelta != 0) {
        ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
      }
    }
  }

  fun reloadBarStock(
    machine: MachineEntity,
    newBarLengthMm: Double = machine.barLengthMm,
    inventoryItemId: String? = machine.barMaterialItemId,
  ) {
    val lang = _config.value.language
    if (!canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Немає прав на заміну прутка ${machine.code}"
        else "Нет прав на замену прутка ${machine.code}"
      )
      return
    }
    viewModelScope.launch {
      val len = newBarLengthMm.coerceAtLeast(100.0)
      val effectiveItemId = inventoryItemId?.takeIf { it.isNotBlank() }
      val updated =
        machine.copy(
          barStockEnabled = true,
          barLengthMm = len,
          barRemainingMm = len,
          barTotalCount = machine.barTotalCount + 1,
          barMaterialItemId = effectiveItemId,
          updatedAt = System.currentTimeMillis(),
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)
      val actor = _currentUser.value
      var deductSuffix = ""
      if (effectiveItemId != null) {
        val invItem = db.inventoryDao().getItemById(effectiveItemId)
        if (invItem != null) {
          val deductQty = InventoryCalculator.computeBarDeductionQty(invItem, len)
          applyInventoryDelta(
            item = invItem,
            type = MovementType.AUTO_DEDUCT,
            delta = -deductQty,
            employeeId = actor?.id,
            employeeName = actor?.fullName.orEmpty(),
            machineId = machine.id,
            machineCode = machine.code,
            note =
              if (lang == AppLanguage.UK) "Автосписання при заміні прутка #${updated.barTotalCount}"
              else "Автосписание при замене прутка #${updated.barTotalCount}",
          )
          deductSuffix =
            if (lang == AppLanguage.UK) " · списано ${InventoryCalculator.formatQty(deductQty)} ${invItem.unit}"
            else " · списано ${InventoryCalculator.formatQty(deductQty)} ${invItem.unit}"
        }
      }
      logAudit(
        "BAR_RELOAD",
        machine.code,
        "Loaded new bar ${"%.0f".format(len)} mm (#${updated.barTotalCount})$deductSuffix",
      )
      emitMessage(
        if (lang == AppLanguage.UK) "${machine.code}: завантажено пруток ${"%.0f".format(len)} мм$deductSuffix"
        else "${machine.code}: загружен пруток ${"%.0f".format(len)} мм$deductSuffix"
      )
    }
  }

  fun quickEnableBarStock(machine: MachineEntity) {
    val lang = _config.value.language
    if (!canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Немає прав на налаштування прутка ${machine.code}"
        else "Нет прав на настройку прутка ${machine.code}"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val isMilling = machine.machineType.contains("фрез", ignoreCase = true)
      val barLen = if (machine.barLengthMm > 0.0) machine.barLengthMm else if (isMilling) 2000.0 else 3000.0
      val partLen = if (machine.partLengthMm > 0.0) machine.partLengthMm else if (isMilling) 120.0 else 45.0
      val cutoff = if (machine.cutoffMm > 0.0) machine.cutoffMm else 3.0
      val rem = if (machine.barRemainingMm > 0.0) machine.barRemainingMm.coerceAtMost(barLen) else barLen
      val updated =
        machine.copy(
          barStockEnabled = true,
          barLengthMm = barLen,
          partLengthMm = partLen,
          cutoffMm = cutoff,
          barRemainingMm = rem,
          barTotalCount = machine.barTotalCount.coerceAtLeast(1),
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)
      logAudit("BAR_ENABLE", machine.code, "Включена шкала прутка: ${barLen.toInt()} мм (дет. ${partLen.toInt()} мм)")
      emitMessage(
        if (lang == AppLanguage.UK) "${machine.code}: шкалу прутка увімкнено"
        else "${machine.code}: шкала прутка включена"
      )
    }
  }

  // ---- Warehouse / Inventory (Bar Stock & Tooling) ----

  fun saveInventoryItem(item: InventoryItemEntity, isNew: Boolean) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !currentPermissions().canManageInventory) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для зміни складу"
        else "Недостаточно прав для изменения склада"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val clean =
        item.copy(
          sku = item.sku.trim().uppercase(),
          name = item.name.trim(),
          materialGrade = item.materialGrade.trim(),
          location = item.location.trim(),
          unit = item.unit.trim().ifBlank { "шт" },
          quantity = item.quantity.coerceAtLeast(0.0),
          minQuantity = item.minQuantity.coerceAtLeast(0.0),
          updatedAt = now,
          version = if (isNew) 1L else item.version + 1L,
          synced = false,
        )
      db.inventoryDao().upsertItem(clean)
      if (isNew && clean.quantity > 0.0) {
        db.inventoryDao().insertMovement(
          InventoryMovementEntity(
            id = "mv-${UUID.randomUUID().toString().take(8)}",
            itemId = clean.id,
            itemName = clean.name,
            type = MovementType.RECEIPT.name,
            quantityDelta = clean.quantity,
            balanceAfter = clean.quantity,
            employeeId = user.id,
            employeeName = user.fullName,
            note = if (lang == AppLanguage.UK) "Початковий залишок" else "Начальный остаток",
            createdAt = now,
          )
        )
      }
      logAudit(if (isNew) "INV_ADD" else "INV_EDIT", clean.sku.ifBlank { clean.name }, "${clean.name}: ${InventoryCalculator.formatQty(clean.quantity)} ${clean.unit}")
      emitMessage(
        if (isNew) {
          if (lang == AppLanguage.UK) "Позицію додано: ${clean.name}" else "Позиция добавлена: ${clean.name}"
        } else {
          if (lang == AppLanguage.UK) "Позицію оновлено: ${clean.name}" else "Позиция обновлена: ${clean.name}"
        }
      )
    }
  }

  fun deleteInventoryItem(item: InventoryItemEntity) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !currentPermissions().canManageInventory) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для видалення позицій складу"
        else "Недостаточно прав для удаления позиций склада"
      )
      return
    }
    viewModelScope.launch {
      db.inventoryDao().deleteItemById(item.id)
      logAudit("INV_DELETE", item.sku.ifBlank { item.name }, item.name)
      emitMessage(
        if (lang == AppLanguage.UK) "Видалено зі складу: ${item.name}"
        else "Удалено со склада: ${item.name}"
      )
    }
  }

  fun recordInventoryMovement(
    item: InventoryItemEntity,
    type: MovementType,
    amount: Double,
    employeeId: String?,
    employeeName: String,
    machineId: String?,
    machineCode: String,
    note: String,
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (amount <= 0.0) {
      emitMessage(if (lang == AppLanguage.UK) "Вкажіть кількість більше 0" else "Укажите количество больше 0")
      return
    }
    viewModelScope.launch {
      val current = db.inventoryDao().getItemById(item.id) ?: item
      val delta =
        when (type) {
          MovementType.RECEIPT -> amount
          MovementType.ISSUE, MovementType.AUTO_DEDUCT -> -amount
          MovementType.ADJUST -> amount - current.quantity
        }
      val newBal =
        applyInventoryDelta(
          item = current,
          type = type,
          delta = delta,
          employeeId = employeeId ?: user.id,
          employeeName = employeeName.trim().ifBlank { user.fullName },
          machineId = machineId,
          machineCode = machineCode,
          note = note.trim(),
        )
      logAudit("INV_${type.name}", current.sku.ifBlank { current.name }, "${type.labelRu}: ${InventoryCalculator.formatQty(delta)} → ${InventoryCalculator.formatQty(newBal)} ${current.unit}")
      emitMessage(
        "${current.name}: ${type.localizedLabel(lang)} (${InventoryCalculator.formatQty(newBal)} ${current.unit})"
      )
      ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
    }
  }

  private suspend fun applyInventoryDelta(
    item: InventoryItemEntity,
    type: MovementType,
    delta: Double,
    employeeId: String?,
    employeeName: String,
    machineId: String?,
    machineCode: String,
    note: String,
  ): Double {
    val now = System.currentTimeMillis()
    val prevQty = item.quantity
    val newQty = (prevQty + delta).coerceAtLeast(0.0)
    db.inventoryDao().upsertItem(item.copy(quantity = newQty, updatedAt = now, version = item.version + 1L, synced = false))
    db.inventoryDao().insertMovement(
      InventoryMovementEntity(
        id = "mv-${UUID.randomUUID().toString().take(8)}",
        itemId = item.id,
        itemName = item.name,
        type = type.name,
        quantityDelta = if (newQty == 0.0 && prevQty + delta < 0.0) -prevQty else delta,
        balanceAfter = newQty,
        employeeId = employeeId,
        employeeName = employeeName,
        machineId = machineId,
        machineCode = machineCode,
        note = note,
        createdAt = now,
      )
    )

    if (InventoryCalculator.shouldTriggerLowStockAlert(prevQty, newQty, item.minQuantity)) {
      val lang = _config.value.language
      val title =
        if (lang == AppLanguage.UK) "📦 Низький залишок: ${item.name}"
        else "📦 Низкий остаток: ${item.name}"
      val body =
        if (lang == AppLanguage.UK) {
          "Залишилось ${InventoryCalculator.formatQty(newQty)} ${item.unit} (мін: ${InventoryCalculator.formatQty(item.minQuantity)} ${item.unit})" +
            (if (item.location.isNotBlank()) " · ${item.location}" else "")
        } else {
          "Осталось ${InventoryCalculator.formatQty(newQty)} ${item.unit} (мин: ${InventoryCalculator.formatQty(item.minQuantity)} ${item.unit})" +
            (if (item.location.isNotBlank()) " · ${item.location}" else "")
        }
      CncNotificationHelper.showLowStockAlert(
        context = getApplication(),
        notificationId = item.id.hashCode() + 700,
        title = title,
        body = body,
      )
      val esc = TelegramBotFormatter::escapeHtml
      notifyTelegramIfConfigured(
        isEnabled = _config.value.tgNotifyLowBar,
        text = "<b>${esc(title)}</b>\n${esc(body)}" +
          (if (employeeName.isNotBlank()) "\n${if (lang == AppLanguage.UK) "Останній рух" else "Последнее движение"}: ${esc(employeeName)}" else "") +
          (if (machineCode.isNotBlank()) " (${esc(machineCode)})" else ""),
      )
    }
    return newQty
  }

  fun importInventoryCsv(rawCsv: String) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !currentPermissions().canManageInventory) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав на імпорт складу" else "Нет прав на импорт склада")
      return
    }
    val parsed = InventoryCsvCodec.parseInventoryCsv(rawCsv)
    if (parsed.rows.isEmpty()) {
      val firstErr = parsed.errors.firstOrNull().orEmpty()
      emitMessage(
        if (lang == AppLanguage.UK) "Не вдалося імпортувати CSV: $firstErr"
        else "Не удалось импортировать CSV: $firstErr"
      )
      return
    }
    viewModelScope.launch {
      val existing = db.inventoryDao().getAllItems()
      val bySku = existing.filter { it.sku.isNotBlank() }.associateBy { it.sku.uppercase() }.toMutableMap()
      val byName = existing.associateBy { it.name.lowercase() }.toMutableMap()
      val now = System.currentTimeMillis()
      var created = 0
      var updated = 0

      for (row in parsed.rows) {
        val match =
          (row.sku.takeIf { it.isNotBlank() }?.let { bySku[it.uppercase()] })
            ?: byName[row.name.lowercase()]
        if (match != null) {
          val delta = row.quantity - match.quantity
          val saved =
            match.copy(
              sku = row.sku.ifBlank { match.sku },
              name = row.name.ifBlank { match.name },
              category = row.category.name,
              materialGrade = row.materialGrade.ifBlank { match.materialGrade },
              diameterMm = if (row.diameterMm > 0.0) row.diameterMm else match.diameterMm,
              unitLengthMm = if (row.unitLengthMm > 0.0) row.unitLengthMm else match.unitLengthMm,
              quantity = row.quantity,
              minQuantity = row.minQuantity,
              unit = row.unit.ifBlank { match.unit },
              location = row.location.ifBlank { match.location },
              updatedAt = now,
              version = match.version + 1L,
              synced = false,
            )
          db.inventoryDao().upsertItem(saved)
          if (kotlin.math.abs(delta) > 0.0001) {
            db.inventoryDao().insertMovement(
              InventoryMovementEntity(
                id = "mv-${UUID.randomUUID().toString().take(8)}",
                itemId = saved.id,
                itemName = saved.name,
                type = MovementType.ADJUST.name,
                quantityDelta = delta,
                balanceAfter = saved.quantity,
                employeeId = user.id,
                employeeName = user.fullName,
                note = if (lang == AppLanguage.UK) "Імпорт CSV залишків" else "Импорт CSV остатков",
                createdAt = now,
              )
            )
          }
          if (saved.sku.isNotBlank()) bySku[saved.sku.uppercase()] = saved
          byName[saved.name.lowercase()] = saved
          updated++
        } else {
          val newItem =
            InventoryItemEntity(
              id = "inv-${UUID.randomUUID().toString().take(8)}",
              sku = row.sku,
              name = row.name,
              category = row.category.name,
              materialGrade = row.materialGrade,
              diameterMm = row.diameterMm,
              unitLengthMm = row.unitLengthMm,
              quantity = row.quantity,
              minQuantity = row.minQuantity,
              unit = row.unit,
              location = row.location,
              updatedAt = now,
              version = 1L,
              synced = false,
            )
          db.inventoryDao().upsertItem(newItem)
          if (newItem.quantity > 0.0) {
            db.inventoryDao().insertMovement(
              InventoryMovementEntity(
                id = "mv-${UUID.randomUUID().toString().take(8)}",
                itemId = newItem.id,
                itemName = newItem.name,
                type = MovementType.RECEIPT.name,
                quantityDelta = newItem.quantity,
                balanceAfter = newItem.quantity,
                employeeId = user.id,
                employeeName = user.fullName,
                note = if (lang == AppLanguage.UK) "Імпорт CSV (нова позиція)" else "Импорт CSV (новая позиция)",
                createdAt = now,
              )
            )
          }
          if (newItem.sku.isNotBlank()) bySku[newItem.sku.uppercase()] = newItem
          byName[newItem.name.lowercase()] = newItem
          created++
        }
      }
      logAudit("INV_CSV_IMPORT", "Склад", "Создано: $created, обновлено: $updated, пропущено: ${parsed.skippedLines}")
      emitMessage(
        if (lang == AppLanguage.UK) "CSV залишки: +$created нових, $updated оновлено"
        else "CSV остатки: +$created новых, $updated обновлено"
      )
    }
  }

  fun importInventoryMovementsCsv(rawCsv: String) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !currentPermissions().canManageInventory) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав на імпорт рухів" else "Нет прав на импорт движений")
      return
    }
    val parsed = InventoryCsvCodec.parseMovementsCsv(rawCsv)
    if (parsed.rows.isEmpty()) {
      val firstErr = parsed.errors.firstOrNull().orEmpty()
      emitMessage(
        if (lang == AppLanguage.UK) "Не вдалося прочитати таблицю рухів: $firstErr"
        else "Не удалось прочитать таблицу движений: $firstErr"
      )
      return
    }
    viewModelScope.launch {
      val items = db.inventoryDao().getAllItems().toMutableList()
      val machineByCode = db.machineDao().getAll().associateBy { it.code.uppercase() }
      var applied = 0
      var notFound = 0

      for (row in parsed.rows) {
        val ref = row.itemSkuOrName.trim()
        val idx =
          items.indexOfFirst {
            (it.sku.isNotBlank() && it.sku.equals(ref, ignoreCase = true)) ||
              it.name.equals(ref, ignoreCase = true)
          }
        if (idx < 0) {
          notFound++
          continue
        }
        val current = items[idx]
        val delta =
          when (row.type) {
            MovementType.RECEIPT -> row.amount
            MovementType.ISSUE, MovementType.AUTO_DEDUCT -> -row.amount
            MovementType.ADJUST -> row.amount - current.quantity
          }
        val machine = row.machineCode.takeIf { it.isNotBlank() }?.let { machineByCode[it.uppercase()] }
        val newBal =
          applyInventoryDelta(
            item = current,
            type = row.type,
            delta = delta,
            employeeId = user.id,
            employeeName = row.employeeName.ifBlank { user.fullName },
            machineId = machine?.id,
            machineCode = machine?.code ?: row.machineCode,
            note = row.note.ifBlank { if (lang == AppLanguage.UK) "Імпорт CSV" else "Импорт CSV" },
          )
        items[idx] = current.copy(quantity = newBal, version = current.version + 1L)
        applied++
      }
      logAudit("INV_MV_CSV_IMPORT", "Склад", "Проведено: $applied, не найдено: $notFound")
      emitMessage(
        if (lang == AppLanguage.UK) "Проведено операцій: $applied${if (notFound > 0) ", не знайдено: $notFound" else ""}"
        else "Проведено операций: $applied${if (notFound > 0) ", не найдено: $notFound" else ""}"
      )
    }
  }

  fun toggleAutoPauseBar(machine: MachineEntity, enabled: Boolean) {
    if (!canControlMachine(machine)) return
    viewModelScope.launch {
      db.machineDao()
        .upsert(
          machine.copy(
            autoPauseOnLowBar = enabled,
            updatedAt = System.currentTimeMillis(),
            updatedByDeviceId = _config.value.deviceId,
            version = machine.version + 1,
          )
        )
    }
  }

  fun reportDefect(
    machine: MachineEntity,
    qty: Int,
    reason: String,
    note: String,
    operationName: String = "",
    toolRef: String = "",
    photoPath: String = "",
    sendToTelegram: Boolean = false,
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canReportScrap && user.roleEnum != UserRole.ADMIN) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав для реєстрації браку" else "Нет прав для регистрации брака")
      return
    }
    if (qty <= 0 || reason.isBlank()) {
      emitMessage(
        if (lang == AppLanguage.UK) "Вкажіть кількість (> 0) та причину браку"
        else "Укажите количество (> 0) и причину брака"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val updated =
        machine.copy(
          scrapQty = machine.scrapQty + qty,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      db.machineDao().upsert(updated)
      val record =
        DefectRecordEntity(
          id = UUID.randomUUID().toString(),
          machineId = machine.id,
          machineCode = machine.code,
          partCode = machine.currentOrder.ifBlank { if (lang == AppLanguage.UK) "Без замовлення" else "Без заказа" },
          qty = qty,
          reason = reason.trim(),
          note = note.trim(),
          operatorId = user.id,
          operatorName = user.fullName,
          operationName = operationName.trim(),
          toolRef = toolRef.trim(),
          photoPath = photoPath.trim(),
          createdAt = now,
          synced = false,
        )
      db.defectDao().upsert(record)
      offlineQueueStore.enqueue("defect", record.id, now, 1L, _config.value.deviceId)
      val opSuffix = listOf(operationName.trim(), toolRef.trim()).filter { it.isNotBlank() }.joinToString(" · ")
      logAudit(
        "DEFECT_ADD",
        machine.code,
        "Брак: $qty шт — ${reason.trim()}${if (opSuffix.isNotBlank()) " [$opSuffix]" else ""}",
      )
      emitMessage(
        if (lang == AppLanguage.UK) "Зареєстровано брак: $qty шт (${machine.code})"
        else "Зарегистрирован брак: $qty шт (${machine.code})"
      )
      if (sendToTelegram) {
        sendDefectRecordToTelegramInternal(record, showFeedback = true)
      }
    }
  }

  fun saveQualityInspection(
    machine: MachineEntity,
    partCode: String,
    batchCode: String,
    operationName: String,
    toolRef: String,
    measurements: List<MeasurementItem>,
    note: String,
    photoPath: String,
    sendToTelegram: Boolean,
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !currentPermissions().canInspectQuality) {
      emitMessage(
        if (lang == AppLanguage.UK) "Заміри ОТК доступні ролі ОТК або адміністратору"
        else "Замеры ОТК доступны роли ОТК или администратору"
      )
      return
    }
    if (measurements.isEmpty()) {
      emitMessage(
        if (lang == AppLanguage.UK) "Додайте хоча б один замір"
        else "Добавьте хотя бы один замер"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val verdictEnum = QualityToleranceEngine.computeBatchVerdict(measurements)
      val record =
        QualityInspectionEntity(
          id = "otk-${UUID.randomUUID().toString().take(8)}",
          machineId = machine.id,
          machineCode = machine.code,
          workshop = machine.workshop,
          partCode = partCode.trim().ifBlank { machine.currentOrder.ifBlank { "Без детали" } },
          batchCode = batchCode.trim(),
          operationName = operationName.trim(),
          toolRef = toolRef.trim(),
          inspectorId = user.id,
          inspectorName = user.fullName,
          verdict = verdictEnum.name,
          measurementsJson = QualityToleranceEngine.encodeMeasurements(measurements),
          note = note.trim(),
          photoPath = photoPath.trim(),
          createdAt = now,
          synced = false,
        )
      db.qualityInspectionDao().upsert(record)
      val verdictText = verdictEnum.label(lang)
      logAudit(
        "OTK_INSPECTION",
        machine.code,
        "$verdictText · ${record.partCode}${if (record.batchCode.isNotBlank()) " · ${record.batchCode}" else ""}",
      )
      emitMessage(
        if (lang == AppLanguage.UK) "Замір ОТК збережено: ${machine.code} ($verdictText)"
        else "Замер ОТК сохранён: ${machine.code} ($verdictText)"
      )
      if (sendToTelegram) {
        sendInspectionToTelegramInternal(record, showFeedback = true)
      }
    }
  }

  fun sendDefectPhotoTelegram(defect: DefectRecordEntity) {
    viewModelScope.launch {
      sendDefectRecordToTelegramInternal(defect, showFeedback = true)
    }
  }

  fun sendInspectionTelegram(inspection: QualityInspectionEntity) {
    viewModelScope.launch {
      sendInspectionToTelegramInternal(inspection, showFeedback = true)
    }
  }

  private suspend fun sendDefectRecordToTelegramInternal(
    defect: DefectRecordEntity,
    showFeedback: Boolean,
  ) {
    val cfg = _config.value
    val lang = cfg.language
    val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
    if (cfg.telegramBotToken.isBlank() || targetChat.isBlank()) {
      if (showFeedback) {
        emitMessage(
          if (lang == AppLanguage.UK) "Вкажіть токен бота і Chat ID у Налаштуваннях Telegram"
          else "Укажите токен бота и Chat ID в Настройках Telegram"
        )
      }
      return
    }
    val esc = TelegramBotFormatter::escapeHtml
    val caption =
      buildString {
        appendLine("🛑 <b>${if (lang == AppLanguage.UK) "БРАК" else "БРАК"} · ${esc(defect.machineCode)}</b>")
        appendLine("${if (lang == AppLanguage.UK) "Деталь" else "Деталь"}: <code>${esc(defect.partCode)}</code> · <b>${defect.qty} шт</b>")
        appendLine("${if (lang == AppLanguage.UK) "Причина" else "Причина"}: ${esc(defect.reason)}")
        if (defect.operationName.isNotBlank()) {
          appendLine("${if (lang == AppLanguage.UK) "Операція" else "Операция"}: ${esc(defect.operationName)}")
        }
        if (defect.toolRef.isNotBlank()) {
          appendLine("${if (lang == AppLanguage.UK) "Інструмент" else "Инструмент"}: ${esc(defect.toolRef)}")
        }
        if (defect.operatorName.isNotBlank()) {
          appendLine("Оператор: ${esc(defect.operatorName)}")
        }
        if (defect.note.isNotBlank()) {
          appendLine("<i>${esc(defect.note)}</i>")
        }
      }.trim()
    val photoFile = defect.photoPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    val result =
      if (photoFile != null) {
        TelegramBotClient.sendPhoto(cfg.telegramBotToken, targetChat, photoFile, caption, htmlMode = true)
      } else {
        TelegramBotClient.sendMessage(
          botToken = cfg.telegramBotToken,
          chatId = targetChat,
          text = caption,
          htmlMode = true,
          replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(lang),
        )
      }
    if (showFeedback) {
      when (result) {
        is NetworkResult.Success -> emitMessage(result.data)
        is NetworkResult.Error -> emitMessage(result.messageRu)
      }
    }
  }

  private suspend fun sendInspectionToTelegramInternal(
    inspection: QualityInspectionEntity,
    showFeedback: Boolean,
  ) {
    val cfg = _config.value
    val lang = cfg.language
    val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
    if (cfg.telegramBotToken.isBlank() || targetChat.isBlank()) {
      if (showFeedback) {
        emitMessage(
          if (lang == AppLanguage.UK) "Вкажіть токен бота і Chat ID у Налаштуваннях Telegram"
          else "Укажите токен бота и Chat ID в Настройках Telegram"
        )
      }
      return
    }
    val esc = TelegramBotFormatter::escapeHtml
    val verdictEnum = runCatching { MeasurementVerdict.valueOf(inspection.verdict) }.getOrDefault(MeasurementVerdict.PASS)
    val badge =
      when (verdictEnum) {
        MeasurementVerdict.PASS -> "✅"
        MeasurementVerdict.WARN -> "⚠️"
        MeasurementVerdict.FAIL -> "🛑"
      }
    val items = QualityToleranceEngine.decodeMeasurements(inspection.measurementsJson)
    val caption =
      buildString {
        appendLine("$badge <b>${if (lang == AppLanguage.UK) "ОТК" else "ОТК"} · ${esc(inspection.machineCode)} (${esc(verdictEnum.label(lang))})</b>")
        appendLine("${if (lang == AppLanguage.UK) "Деталь" else "Деталь"}: <code>${esc(inspection.partCode)}</code>${if (inspection.batchCode.isNotBlank()) " · ${esc(inspection.batchCode)}" else ""}")
        if (inspection.operationName.isNotBlank() || inspection.toolRef.isNotBlank()) {
          appendLine(
            listOf(inspection.operationName, inspection.toolRef)
              .filter { it.isNotBlank() }
              .joinToString(" · ") { esc(it) }
          )
        }
        items.take(6).forEach { m ->
          val icon = when (m.verdict) {
            MeasurementVerdict.PASS -> "•"
            MeasurementVerdict.WARN -> "⚠"
            MeasurementVerdict.FAIL -> "✗"
          }
          appendLine("$icon ${esc(m.paramName)}: <b>${"%.3f".format(m.actual)}</b> (${"%.2f".format(m.nominal)})")
        }
        if (inspection.inspectorName.isNotBlank()) {
          appendLine("${if (lang == AppLanguage.UK) "Контролер" else "Контролёр"}: ${esc(inspection.inspectorName)}")
        }
        if (inspection.note.isNotBlank()) {
          appendLine("<i>${esc(inspection.note)}</i>")
        }
      }.trim()
    val photoFile = inspection.photoPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    val result =
      if (photoFile != null) {
        TelegramBotClient.sendPhoto(cfg.telegramBotToken, targetChat, photoFile, caption, htmlMode = true)
      } else {
        TelegramBotClient.sendMessage(
          botToken = cfg.telegramBotToken,
          chatId = targetChat,
          text = caption,
          htmlMode = true,
          replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(lang),
        )
      }
    if (showFeedback) {
      when (result) {
        is NetworkResult.Success -> emitMessage(result.data)
        is NetworkResult.Error -> emitMessage(result.messageRu)
      }
    }
  }

  fun saveMachine(machine: MachineEntity, isNew: Boolean) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для збереження параметрів верстата"
        else "Недостаточно прав для сохранения параметров станка"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val safeLen = machine.barLengthMm.coerceAtLeast(0.0)
      val safeRemaining =
        if (machine.barStockEnabled) machine.barRemainingMm.coerceIn(0.0, safeLen.coerceAtLeast(machine.barRemainingMm))
        else 0.0
      val safeWorkshop = machine.workshop.trim().ifBlank { "Цех №1" }
      db.machineDao()
        .upsert(
          machine.copy(
            workshop = safeWorkshop,
            barLengthMm = safeLen,
            barRemainingMm = safeRemaining,
            updatedAt = now,
            updatedByDeviceId = _config.value.deviceId,
            version = if (isNew) 1L else machine.version + 1,
          )
        )
      logAudit(if (isNew) "MACHINE_ADD" else "MACHINE_EDIT", machine.code, "${machine.name} · $safeWorkshop · ${machine.currentOrder}")
      emitMessage(
        if (isNew) {
          if (lang == AppLanguage.UK) "Верстат ${machine.code} додано" else "Станок ${machine.code} добавлен"
        } else {
          if (lang == AppLanguage.UK) "Верстат ${machine.code} оновлено" else "Станок ${machine.code} обновлён"
        }
      )
    }
  }

  fun deleteMachine(machine: MachineEntity) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN) {
      emitMessage(
        if (lang == AppLanguage.UK) "Видалення верстатів доступне лише адміністратору"
        else "Удаление станков доступно только администратору"
      )
      return
    }
    viewModelScope.launch {
      db.machineDao().deleteById(machine.id)
      logAudit("MACHINE_DELETE", machine.code, "${machine.name} · ${machine.workshop}")
      emitMessage(
        if (lang == AppLanguage.UK) "Верстат ${machine.code} видалено з цеху"
        else "Станок ${machine.code} удалён из цеха"
      )
    }
  }

  // ---- SOS Alerts ----

  fun createSosAlert(machineId: String, category: SosCategory, message: String) {
    val user = _currentUser.value ?: return
    if (!currentPermissions().canUseSos && user.roleEnum != UserRole.ADMIN) {
      emitMessage("Нет прав на вызов SOS")
      return
    }
    viewModelScope.launch {
      val machine = db.machineDao().getById(machineId)
      val machineName = machine?.let { "${it.code} · ${it.name}" } ?: "Цех"
      val now = System.currentTimeMillis()
      val alert =
        SosAlertEntity(
          id = UUID.randomUUID().toString(),
          machineId = machineId,
          machineName = machineName,
          category = category.name,
          message = message.trim(),
          requestedByEmployeeId = user.id,
          requestedByName = user.fullName,
          createdAt = now,
          status = SosStatus.OPEN.name,
        )
      db.sosDao().upsert(alert)
      val lang = _config.value.language
      logAudit("SOS_CREATED", machineName, "${category.labelRu}: ${message.trim()}")
      emitMessage("SOS: ${category.localizedLabel(lang)}")
      CncNotificationHelper.showSosAlert(
        context = getApplication(),
        notificationId = alert.id.hashCode(),
        title = "🚨 SOS: ${category.localizedLabel(lang)}",
        body = "$machineName — ${message.ifBlank { user.fullName }}",
      )
      dispatchServerSosReport(
        alert = alert,
        machine = machine,
        sourceLabel = "Сервер / Цех",
      )
    }
  }

  fun acceptSosAlert(alert: SosAlertEntity) {
    val user = _currentUser.value ?: return
    if (!currentPermissions().canAcceptSos && user.roleEnum != UserRole.ADMIN) {
      emitMessage("Отметка «Принял» доступна администратору или назначенным ролям")
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val reactionSec = ((now - alert.createdAt) / 1000L).coerceAtLeast(0L)
      db.sosDao()
        .upsert(
          alert.copy(
            acceptedByEmployeeId = user.id,
            acceptedByName = user.fullName,
            acceptedAt = now,
            responseTimeSec = reactionSec,
            status = SosStatus.ACCEPTED.name,
            synced = false,
          )
        )
      logAudit("SOS_ACCEPTED", alert.machineName, "Принял ${user.fullName} за ${FormatUtils.formatDurationShortSec(reactionSec)}")
      emitMessage("Вызов принят (реакция: ${FormatUtils.formatDurationShortSec(reactionSec)})")
      val esc = TelegramBotFormatter::escapeHtml
      notifyTelegramIfConfigured(
        isEnabled = _config.value.tgNotifySos,
        text = "✅ <b>SOS ПРИНЯТ</b>\nСтанок: <b>${esc(alert.machineName)}</b>\nКатегория: ${esc(alert.categoryEnum.labelRu)}\nПринял: ${esc(user.fullName)}\nВремя реакции: <b>${FormatUtils.formatDurationShortSec(reactionSec)}</b>",
      )
    }
  }

  fun resolveSosAlert(alert: SosAlertEntity) {
    val user = _currentUser.value ?: return
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      db.sosDao()
        .upsert(
          alert.copy(
            acceptedByEmployeeId = alert.acceptedByEmployeeId ?: user.id,
            acceptedByName = alert.acceptedByName ?: user.fullName,
            acceptedAt = alert.acceptedAt ?: now,
            responseTimeSec = alert.responseTimeSec ?: ((now - alert.createdAt) / 1000L).coerceAtLeast(0L),
            resolvedAt = now,
            status = SosStatus.RESOLVED.name,
            synced = false,
          )
        )
      logAudit("SOS_RESOLVED", alert.machineName, "Решено (${alert.categoryEnum.labelRu})")
      emitMessage("Вызов SOS закрыт")
    }
  }

  // ---- Timesheet, Shifts & Payroll ----

  fun shiftMonth(deltaMonths: Int) {
    _selectedMonth.value = _selectedMonth.value.plusMonths(deltaMonths.toLong())
  }

  fun selectTimesheetEmployee(employeeId: String) {
    val user = _currentUser.value ?: return
    val canViewAll = currentPermissions().canViewAllTimesheets || user.roleEnum == UserRole.ADMIN
    _selectedEmployeeIdForTimesheet.value = if (canViewAll) employeeId else user.id
  }

  fun addShiftTemplate(
    name: String,
    shortCode: String,
    hours: Double,
    nightHours: Double,
    startHour: Int,
    endHour: Int,
    multiplier: Double,
  ) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN && !currentPermissions().canEditTimesheet) {
      emitMessage("Недостаточно прав для добавления смен")
      return
    }
    if (name.isBlank() || hours <= 0.0) {
      emitMessage("Укажите название и длительность смены")
      return
    }
    viewModelScope.launch {
      val tpl =
        ShiftTemplateEntity(
          id = "shift-${UUID.randomUUID().toString().take(8)}",
          name = name.trim(),
          shortCode = shortCode.trim().ifBlank { name.trim().take(4).uppercase() },
          hours = hours.coerceIn(0.5, 24.0),
          nightHours = nightHours.coerceIn(0.0, hours),
          startHour = startHour.coerceIn(0, 23),
          endHour = endHour.coerceIn(0, 23),
          multiplier = multiplier.coerceIn(0.5, 3.0),
          isDefault = false,
        )
      db.shiftTemplateDao().upsert(tpl)
      logAudit("SHIFT_ADD", tpl.name, "${tpl.hours} ч, коэф. ${tpl.multiplier}")
      emitMessage("Добавлена смена: ${tpl.name}")
    }
  }

  fun saveTimesheetEntry(
    employeeId: String,
    dateIso: String,
    shiftTemplate: ShiftTemplateEntity?,
    actualHours: Double,
    overtimeHours: Double,
    nightHours: Double,
    bonusAmount: Double,
    penaltyAmount: Double,
    note: String,
  ) {
    val user = _currentUser.value ?: return
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) {
      emitMessage("Нет прав на редактирование табеля")
      return
    }
    viewModelScope.launch {
      val id = "${employeeId}_$dateIso"
      val existing = db.timesheetDao().getAll().firstOrNull { it.id == id }
      val entry =
        TimesheetEntryEntity(
          id = id,
          employeeId = employeeId,
          dateIso = dateIso,
          shiftTemplateId = shiftTemplate?.id ?: "custom",
          shiftLabel = shiftTemplate?.shortCode ?: "Своя",
          plannedHours = shiftTemplate?.hours ?: actualHours,
          actualHours = actualHours.coerceIn(0.0, 24.0),
          overtimeHours = overtimeHours.coerceIn(0.0, 16.0),
          nightHours = nightHours.coerceIn(0.0, actualHours),
          multiplier = shiftTemplate?.multiplier ?: 1.0,
          bonusAmount = bonusAmount.coerceAtLeast(0.0),
          penaltyAmount = penaltyAmount.coerceAtLeast(0.0),
          note = note.trim(),
          updatedAt = System.currentTimeMillis(),
          updatedByDeviceId = _config.value.deviceId,
          version = (existing?.version ?: 0L) + 1L,
          synced = false,
        )
      db.timesheetDao().upsert(entry)
      offlineQueueStore.enqueue("timesheet", entry.id, entry.updatedAt, entry.version, entry.updatedByDeviceId)
      logAudit("TIMESHEET_EDIT", dateIso, "Часы: ${entry.actualHours}, смена: ${entry.shiftLabel}")
      emitMessage("Сохранено за $dateIso")
    }
  }

  fun deleteTimesheetEntry(entryId: String) {
    val user = _currentUser.value ?: return
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) return
    viewModelScope.launch {
      db.timesheetDao().deleteById(entryId)
      logAudit("TIMESHEET_DELETE", entryId, "Удалена запись табеля")
      emitMessage("Запись удалена")
    }
  }

  fun deleteTimesheetEntryByEmployeeDate(employeeId: String, dateIso: String) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) return
    viewModelScope.launch {
      val id = "${employeeId}_$dateIso"
      db.timesheetDao().deleteById(id)
      logAudit("TIMESHEET_DELETE", id, "Сброшена смена на дату $dateIso (по графику)")
      emitMessage(
        if (lang == AppLanguage.UK) "Скинуто за $dateIso"
        else "Сброшено за $dateIso"
      )
    }
  }

  fun fillWindowByBrigadeCycle(startDateIso: String, daysCount: Int = 7) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав на планування графіка" else "Нет прав на планирование графика")
      return
    }
    viewModelScope.launch {
      val start = com.example.domain.ShiftScheduleHelper.parseIsoDate(startDateIso)
      val count = daysCount.coerceIn(1, 31)
      val employees = db.employeeDao().getAll().filter { it.isActive }
      val templates = db.shiftTemplateDao().getAll().associateBy { it.id }
      val existingMap = db.timesheetDao().getAll().associateBy { it.id }
      val fmt = DateTimeFormatter.ISO_LOCAL_DATE
      val now = System.currentTimeMillis()
      val batch = mutableListOf<TimesheetEntryEntity>()

      for (emp in employees) {
        val brigade = com.example.domain.ShiftBrigade.fromCode(emp.shiftType)
        for (offset in 0 until count) {
          val date = start.plusDays(offset.toLong())
          val phase = com.example.domain.ShiftScheduleHelper.resolveBrigadePhase(brigade, date)
          if (!phase.isWorking) continue
          val dateIso = date.format(fmt)
          val id = "${emp.id}_$dateIso"
          if (existingMap.containsKey(id)) continue // preserve manual overrides
          val tplId =
            when (phase) {
              com.example.domain.BrigadeDayPhase.NIGHT -> "shift-12-night"
              com.example.domain.BrigadeDayPhase.OFFICE_5_2 -> "shift-5-2"
              else -> "shift-12-day"
            }
          val tpl = templates[tplId]
          val planned = tpl?.hours ?: if (phase == com.example.domain.BrigadeDayPhase.OFFICE_5_2) 8.0 else 11.5
          val nightHrs = tpl?.nightHours ?: if (phase == com.example.domain.BrigadeDayPhase.NIGHT) 8.0 else 0.0
          batch +=
            TimesheetEntryEntity(
              id = id,
              employeeId = emp.id,
              dateIso = dateIso,
              shiftTemplateId = tpl?.id ?: tplId,
              shiftLabel = tpl?.shortCode ?: phase.shortCode,
              plannedHours = planned,
              actualHours = planned,
              overtimeHours = 0.0,
              nightHours = nightHrs,
              multiplier = tpl?.multiplier ?: 1.0,
              updatedAt = now,
              updatedByDeviceId = _config.value.deviceId,
              version = 1L,
              synced = false,
            )
        }
      }

      if (batch.isNotEmpty()) {
        db.timesheetDao().upsertAll(batch)
        batch.forEach { entry ->
          offlineQueueStore.enqueue("timesheet", entry.id, entry.updatedAt, entry.version, entry.updatedByDeviceId)
        }
        logAudit("SHIFT_FILL_CYCLE", startDateIso, "Заполнено смен по циклам: ${batch.size} на $count дн.")
        emitMessage(
          if (lang == AppLanguage.UK) "Заповнено змін по циклу: ${batch.size}"
          else "Заполнено смен по циклу: ${batch.size}"
        )
      } else {
        emitMessage(
          if (lang == AppLanguage.UK) "Усі робочі зміни за період вже заповнені"
          else "Все рабочие смены за период уже заполнены"
        )
      }
    }
  }

  fun fillTimesheetRange(
    employeeId: String,
    month: YearMonth,
    startDay: Int,
    endDay: Int,
    template: ShiftTemplateEntity,
    skipWeekends: Boolean,
    everyOtherTwoDays: Boolean,
  ) {
    val user = _currentUser.value ?: return
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) {
      emitMessage("Нет прав на заполнение табеля")
      return
    }
    viewModelScope.launch {
      val s = startDay.coerceIn(1, month.lengthOfMonth())
      val e = endDay.coerceIn(s, month.lengthOfMonth())
      val existingMap = db.timesheetDao().getAll().associateBy { it.id }
      val fmt = DateTimeFormatter.ISO_LOCAL_DATE
      val now = System.currentTimeMillis()
      val batch = mutableListOf<TimesheetEntryEntity>()
      var offset = 0
      for (day in s..e) {
        val date = LocalDate.of(month.year, month.monthValue, day)
        val dow = date.dayOfWeek.value
        if (skipWeekends && dow >= 6) continue
        if (everyOtherTwoDays && (offset % 4 >= 2)) {
          offset++
          continue
        }
        offset++
        val dateIso = date.format(fmt)
        val id = "${employeeId}_$dateIso"
        val prev = existingMap[id]
        batch +=
          TimesheetEntryEntity(
            id = id,
            employeeId = employeeId,
            dateIso = dateIso,
            shiftTemplateId = template.id,
            shiftLabel = template.shortCode,
            plannedHours = template.hours,
            actualHours = template.hours,
            overtimeHours = 0.0,
            nightHours = template.nightHours,
            multiplier = template.multiplier,
            updatedAt = now,
            updatedByDeviceId = _config.value.deviceId,
            version = (prev?.version ?: 0L) + 1L,
            synced = false,
          )
      }
      db.timesheetDao().upsertAll(batch)
      batch.forEach { entry ->
        offlineQueueStore.enqueue("timesheet", entry.id, entry.updatedAt, entry.version, entry.updatedByDeviceId)
      }
      logAudit("TIMESHEET_FILL_RANGE", month.toString(), "Заполнено смен: ${batch.size} (${template.name})")
      emitMessage("Заполнено дней: ${batch.size}")
    }
  }

  fun assignEmployeeShiftBrigade(employee: EmployeeEntity, shiftType: String) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав на зміну графіка" else "Нет прав на изменение графика")
      return
    }
    viewModelScope.launch {
      val updated = employee.copy(shiftType = shiftType, updatedAt = System.currentTimeMillis())
      db.employeeDao().upsert(updated)
      if (_currentUser.value?.id == updated.id) _currentUser.value = updated
      val brigade = com.example.domain.ShiftBrigade.fromCode(shiftType)
      logAudit("SHIFT_BRIGADE", employee.fullName, "Бригада: ${brigade.shortCode}")
      emitMessage("${employee.fullName}: ${brigade.shortCode}")
    }
  }

  fun autoDistributeEmployeesToShifts() {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав на розподіл змін" else "Нет прав на распределение смен")
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val all = db.employeeDao().getAll()
      val updates = com.example.domain.ShiftScheduleHelper.computeBalancedBrigadeAssignments(all, forceRebalance = true, nowMillis = now)
      if (updates.isNotEmpty()) {
        db.employeeDao().upsertAll(updates)
        _currentUser.value?.let { cur ->
          updates.firstOrNull { it.id == cur.id }?.let { _currentUser.value = it }
        }
        logAudit("SHIFT_AUTO_DISTRIBUTE", "Персонал", "Распределено сотрудников по сменам: ${updates.size}")
        emitMessage(
          if (lang == AppLanguage.UK) "Розподілено по змінах: ${updates.size} прац."
          else "Распределено по сменам: ${updates.size} сотр."
        )
      } else {
        emitMessage(
          if (lang == AppLanguage.UK) "Усі співробітники вже збалансовані по змінах 1–5"
          else "Все сотрудники уже распределены по сменам 1–5"
        )
      }
    }
  }

  fun assignEmployeesToShiftForDate(
    employeeIds: List<String>,
    dateIso: String,
    template: ShiftTemplateEntity,
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) {
      emitMessage(if (lang == AppLanguage.UK) "Немає прав на розподіл змін" else "Нет прав на распределение смен")
      return
    }
    if (employeeIds.isEmpty()) return
    viewModelScope.launch {
      val existingMap = db.timesheetDao().getAll().associateBy { it.id }
      val now = System.currentTimeMillis()
      val batch =
        employeeIds.map { empId ->
          val id = "${empId}_$dateIso"
          val prev = existingMap[id]
          TimesheetEntryEntity(
            id = id,
            employeeId = empId,
            dateIso = dateIso,
            shiftTemplateId = template.id,
            shiftLabel = template.shortCode,
            plannedHours = template.hours,
            actualHours = template.hours,
            overtimeHours = 0.0,
            nightHours = template.nightHours,
            multiplier = template.multiplier,
            updatedAt = now,
            updatedByDeviceId = _config.value.deviceId,
            version = (prev?.version ?: 0L) + 1L,
            synced = false,
          )
        }
      db.timesheetDao().upsertAll(batch)
      batch.forEach { entry ->
        offlineQueueStore.enqueue("timesheet", entry.id, entry.updatedAt, entry.version, entry.updatedByDeviceId)
      }
      logAudit("SHIFT_DISTRIBUTION", dateIso, "Назначено сотрудников: ${batch.size} (${template.shortCode})")
      emitMessage(
        if (lang == AppLanguage.UK) "Призначено зміну ${template.shortCode} на $dateIso (${batch.size} осіб)"
        else "Назначена смена ${template.shortCode} на $dateIso (${batch.size} чел.)"
      )
    }
  }

  fun copyPreviousTimesheetDay(employeeId: String, targetDateIso: String) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (!currentPermissions().canEditTimesheet && user.roleEnum != UserRole.ADMIN) return
    viewModelScope.launch {
      val allForEmp = db.timesheetDao().getAll().filter { it.employeeId == employeeId && it.dateIso < targetDateIso && it.actualHours > 0.0 }
      val prev = allForEmp.maxByOrNull { it.dateIso }
      if (prev == null) {
        emitMessage(if (lang == AppLanguage.UK) "Немає попередньої зміни для копіювання" else "Нет предыдущей смены для копирования")
        return@launch
      }
      val existing = db.timesheetDao().getAll().firstOrNull { it.id == "${employeeId}_$targetDateIso" }
      val copyEntry =
        prev.copy(
          id = "${employeeId}_$targetDateIso",
          dateIso = targetDateIso,
          bonusAmount = 0.0,
          penaltyAmount = 0.0,
          updatedAt = System.currentTimeMillis(),
          updatedByDeviceId = _config.value.deviceId,
          version = (existing?.version ?: 0L) + 1L,
          synced = false,
        )
      db.timesheetDao().upsert(copyEntry)
      emitMessage(
        if (lang == AppLanguage.UK) "Скопійовано зміну ${copyEntry.shiftLabel} на $targetDateIso"
        else "Скопирована смена ${copyEntry.shiftLabel} на $targetDateIso"
      )
    }
  }

  // ---- Employee Registration & Admin Management ----

  fun createRegistrationRequest(
    fullName: String,
    desiredRole: UserRole,
    telegramId: String,
    comment: String,
    onExportJsonReady: (String) -> Unit,
  ) {
    if (fullName.isBlank()) {
      emitMessage("Введите ФИО сотрудника")
      return
    }
    viewModelScope.launch {
      val safeRole = if (desiredRole == UserRole.ADMIN) UserRole.OPERATOR else desiredRole
      val request =
        RegistrationRequestEntity(
          id = UUID.randomUUID().toString(),
          fullName = fullName.trim(),
          desiredRole = safeRole.name,
          telegramId = telegramId.filter { it.isDigit() || it == '-' }.take(20),
          comment = comment.trim(),
          createdAt = System.currentTimeMillis(),
          status = RequestStatus.PENDING.name,
        )
      val json = BackupJsonCodec.createRegistrationFileJson(request)
      db.registrationDao().upsert(request.copy(exportedPayloadJson = json))
      emitMessage("Заявка сформирована. Передайте файл администратору.")
      onExportJsonReady(json)
    }
  }

  fun importRegistrationFile(rawJson: String) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) {
      emitMessage("Подключение файла сотрудника доступно только администратору")
      return
    }
    val parsed = BackupJsonCodec.parseRegistrationFileJson(rawJson)
    if (parsed == null) {
      emitMessage("Не удалось прочитать файл сотрудника — неверный формат JSON")
      return
    }
    viewModelScope.launch {
      db.registrationDao().upsert(parsed)
      logAudit("REGISTRATION_IMPORTED", parsed.fullName, "Импортирован файл заявки (${parsed.desiredRole})")
      emitMessage("Файл подключён: ${parsed.fullName}. Подтвердите в списке заявок.")
    }
  }

  fun approveRegistrationRequest(
    request: RegistrationRequestEntity,
    initialPin: String,
    hourlyRate: Double,
    assignedMachineIds: String,
  ) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) return
    if (initialPin.length < 4 || !initialPin.all { it.isDigit() } || initialPin == "0000") {
      emitMessage("Задайте PIN от 4 цифр (кроме 0000)")
      return
    }
    viewModelScope.launch {
      val emp =
        EmployeeEntity(
          id = "emp-${UUID.randomUUID().toString().take(8)}",
          fullName = request.fullName,
          role = request.desiredRole,
          pinHash = PinSecurity.hashPin(initialPin),
          hourlyRate = hourlyRate.coerceAtLeast(0.0),
          shiftType = "BRIGADE_1",
          telegramId = request.telegramId,
          assignedMachineIds = assignedMachineIds,
          isActive = true,
          mustChangePin = true,
          accessKeyHash = PinSecurity.hashToken(PinSecurity.generateAccessKeyToken()),
          updatedAt = System.currentTimeMillis(),
        )
      db.employeeDao().upsert(emp)
      db.registrationDao().upsert(request.copy(status = RequestStatus.APPROVED.name))
      logAudit("EMPLOYEE_APPROVED", emp.fullName, "Роль: ${emp.roleEnum.labelRu}, ставка: ${emp.hourlyRate} ₴/год")
      emitMessage("Сотрудник подключён: ${emp.fullName}")
    }
  }

  fun rejectRegistrationRequest(request: RegistrationRequestEntity) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) return
    viewModelScope.launch {
      db.registrationDao().upsert(request.copy(status = RequestStatus.REJECTED.name))
      logAudit("REGISTRATION_REJECTED", request.fullName, "Заявка отклонена")
    }
  }

  fun saveEmployee(
    existing: EmployeeEntity?,
    fullName: String,
    role: UserRole,
    hourlyRate: Double,
    telegramId: String,
    assignedMachineIds: String,
    newPin: String,
    shiftType: String = existing?.shiftType ?: "BRIGADE_1",
    isActive: Boolean = existing?.isActive ?: true,
  ) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) {
      emitMessage("Только администратор может изменять сотрудников")
      return
    }
    if (fullName.isBlank()) {
      emitMessage("Введите ФИО сотрудника")
      return
    }
    if (existing == null && (newPin.length < 4 || !newPin.all { it.isDigit() } || newPin == "0000")) {
      emitMessage("Укажите новый PIN от 4 цифр (кроме 0000)")
      return
    }
    viewModelScope.launch {
      val pinHash =
        if (newPin.isNotBlank() && newPin.length >= 4 && newPin.all { it.isDigit() }) {
          PinSecurity.hashPin(newPin)
        } else {
          existing?.pinHash ?: return@launch
        }
      val emp =
        EmployeeEntity(
          id = existing?.id ?: "emp-${UUID.randomUUID().toString().take(8)}",
          fullName = fullName.trim(),
          role = role.name,
          pinHash = pinHash,
          hourlyRate = hourlyRate.coerceAtLeast(0.0),
          shiftType = shiftType.ifBlank { "BRIGADE_1" },
          telegramId = telegramId.filter { it.isDigit() || it == '-' }.take(20),
          assignedMachineIds = assignedMachineIds,
          isActive = isActive,
          mustChangePin = if (existing == null) true else if (newPin.isNotBlank()) true else existing.mustChangePin,
          accessKeyHash = existing?.accessKeyHash ?: PinSecurity.hashToken(PinSecurity.generateAccessKeyToken()),
          updatedAt = System.currentTimeMillis(),
        )
      db.employeeDao().upsert(emp)
      if (_currentUser.value?.id == emp.id) _currentUser.value = emp
      logAudit(if (existing == null) "EMPLOYEE_ADD" else "EMPLOYEE_EDIT", emp.fullName, "${emp.roleEnum.labelRu}, ${emp.hourlyRate} ₴/год")
      emitMessage("Сотрудник сохранён")
    }
  }

  fun deleteEmployee(emp: EmployeeEntity) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) return
    if (emp.id == user.id) {
      emitMessage("Нельзя удалить собственную учётную запись администратора")
      return
    }
    viewModelScope.launch {
      db.employeeDao().deleteById(emp.id)
      logAudit("EMPLOYEE_REVOKE", emp.fullName, "Учётная запись удалена, ссылка доступа отозвана")
      emitMessage("Доступ отозван: ${emp.fullName}")
    }
  }

  fun updateRolePermission(permission: RolePermission) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN || permission.role == UserRole.ADMIN) return
    val updated = _permissions.value.toMutableMap().apply { put(permission.role, permission) }
    _permissions.value = updated
    prefs.savePermissions(updated)
    viewModelScope.launch {
      logAudit("ACCESS_MATRIX", permission.role.labelRu, "Обновлены права вкладки/действий")
      emitMessage("Права роли «${permission.role.labelRu}» сохранены")
    }
  }

  // ---- Config, Server Sync, Telegram, Google Sheets, Backups ----

  fun saveConfig(newConfig: WorkshopConfig) {
    val ensuredKey =
      if (newConfig.localServerKey.isBlank()) PinSecurity.generateAccessKeyToken().take(24)
      else newConfig.localServerKey.trim()
    val fixed = newConfig.copy(localServerKey = ensuredKey)
    _config.value = fixed
    prefs.saveConfig(fixed)
    _syncState.value =
      if (fixed.serverUrl.isBlank()) SyncStateKind.LOCAL else SyncStateKind.SYNCED
    updateLocalServerState(isAdmin = _currentUser.value?.roleEnum == UserRole.ADMIN)
    viewModelScope.launch { logAudit("SETTINGS_SAVE", "Настройки", "Обновлена конфигурация цеха") }
    emitMessage(if (fixed.language == AppLanguage.UK) "Налаштування збережено" else "Настройки сохранены")
    checkToolAndMaintenanceAlertsNow()
  }

  fun setLocalServerEnabled(enabled: Boolean) {
    val ensuredKey =
      if (_config.value.localServerKey.isBlank()) PinSecurity.generateAccessKeyToken().take(24)
      else _config.value.localServerKey
    val updated = _config.value.copy(localServerEnabled = enabled, localServerKey = ensuredKey)
    _config.value = updated
    prefs.saveConfig(updated)
    updateLocalServerState(isAdmin = _currentUser.value?.roleEnum == UserRole.ADMIN)
    viewModelScope.launch {
      logAudit("LOCAL_SERVER", "HTTP", if (enabled) "ENABLED:${updated.localServerPort}" else "DISABLED")
    }
    emitMessage(
      if (enabled) {
        if (updated.language == AppLanguage.UK) "Локальний сервер увімкнено (порт ${updated.localServerPort})"
        else "Локальный сервер включён (порт ${updated.localServerPort})"
      } else {
        if (updated.language == AppLanguage.UK) "Локальний сервер вимкнено — можна підключити віддалений"
        else "Локальный сервер выключен — можно подключить удалённый"
      }
    )
  }

  fun regenerateLocalServerKey() {
    val newKey = PinSecurity.generateAccessKeyToken().take(24)
    val updated = _config.value.copy(localServerKey = newKey)
    _config.value = updated
    prefs.saveConfig(updated)
    if (updated.localServerEnabled && _currentUser.value?.roleEnum == UserRole.ADMIN) {
      localSyncServer.stop()
      localSyncServer.start(updated.localServerPort, newKey)
    }
    viewModelScope.launch { logAudit("LOCAL_SERVER_KEY", "HTTP", "Ключ доступу перегенеровано") }
    emitMessage(
      if (updated.language == AppLanguage.UK) "Новий ключ локального сервера створено"
      else "Новый ключ локального сервера создан"
    )
  }

  fun sendLocalServerQrToTelegram(manual: Boolean = false) {
    viewModelScope.launch {
      val cfg = _config.value
      val lang = cfg.language
      val uk = lang == AppLanguage.UK
      val token = cfg.telegramBotToken.trim()
      val targetChatId = cfg.telegramAdminId.ifBlank { cfg.telegramChatId }.trim()
      if (token.isEmpty() || targetChatId.isEmpty()) {
        if (manual) {
          emitMessage(
            if (uk) "Вкажіть Telegram Bot Token і Chat ID / Admin ID в налаштуваннях"
            else "Укажите Telegram Bot Token и Chat ID / Admin ID в настройках"
          )
        }
        return@launch
      }
      if (!cfg.localServerEnabled) {
        if (manual) {
          emitMessage(
            if (uk) "Спочатку увімкніть локальний сервер"
            else "Сначала включите локальный сервер"
          )
        }
        return@launch
      }

      // Wait briefly for embedded HTTP server to finish binding its LAN socket.
      var status = localSyncServer.status.value
      var waitedMs = 0L
      while ((!status.isRunning || status.lanUrl.isBlank()) && waitedMs < 3500L) {
        delay(250L)
        waitedMs += 250L
        status = localSyncServer.status.value
      }
      if (!status.isRunning || status.lanUrl.isBlank()) {
        if (manual) {
          emitMessage(
            if (uk) "Локальний сервер ще не запущено або немає Wi-Fi IP"
            else "Локальный сервер ещё не запущен или нет Wi-Fi IP"
          )
        }
        return@launch
      }

      val fingerprint = "${status.lanUrl}|${cfg.localServerKey}"
      if (!manual && lastAutoSentQrFingerprint == fingerprint) {
        return@launch
      }

      val pairingUri =
        com.example.domain.QrPairingCodec.buildPairingUri(
          serverUrl = status.lanUrl,
          accessKey = cfg.localServerKey,
          language = lang,
        )
      val qrFile =
        com.example.domain.QrBitmapGenerator.savePngFile(
          cacheDir = getApplication<Application>().cacheDir,
          content = pairingUri,
          sizePx = 640,
        )
      val esc = TelegramBotFormatter::escapeHtml
      val caption =
        if (uk) {
          "📡 <b>CNC Plus WPA · Локальний сервер запущено</b>\n" +
            "Адреса: <code>${esc(status.lanUrl)}</code>\n" +
            "Відскануйте QR-код у додатку на екрані входу («Скан QR сервера») в тій самій Wi-Fi мережі."
        } else {
          "📡 <b>CNC Plus WPA · Локальный сервер запущен</b>\n" +
            "Адрес: <code>${esc(status.lanUrl)}</code>\n" +
            "Отсканируйте QR-код в приложении на экране входа («Скан QR сервера») в той же Wi-Fi сети."
        }

      try {
        val result =
          if (qrFile != null) {
            TelegramBotClient.sendPhoto(
              botToken = token,
              chatId = targetChatId,
              photoFile = qrFile,
              caption = caption,
              htmlMode = true,
            )
          } else {
            TelegramBotClient.sendMessage(
              botToken = token,
              chatId = targetChatId,
              text = caption,
              htmlMode = true,
            )
          }
        when (result) {
          is NetworkResult.Success -> {
            lastAutoSentQrFingerprint = fingerprint
            logAudit("LOCAL_SERVER_QR_TG", status.lanUrl, "QR-код локального сервера отправлен в Telegram")
            emitMessage(
              if (uk) "QR-код сервера відправлено в Telegram"
              else "QR-код сервера отправлен в Telegram"
            )
          }
          is NetworkResult.Error -> {
            if (manual) emitMessage(result.messageRu)
          }
        }
      } finally {
        qrFile?.delete()
      }
    }
  }

  private fun updateLocalServerState(isAdmin: Boolean) {
    val cfg = _config.value
    if (isAdmin && cfg.localServerEnabled) {
      localSyncServer.start(cfg.localServerPort, cfg.localServerKey)
    } else {
      localSyncServer.stop()
    }
  }

  fun toggleTheme() {
    val updated = _config.value.copy(darkTheme = !_config.value.darkTheme)
    _config.value = updated
    prefs.saveConfig(updated)
  }

  fun setLanguage(language: AppLanguage) {
    val updated = _config.value.copy(language = language)
    _config.value = updated
    prefs.saveConfig(updated)
  }

  fun setAutoSyncInterval(seconds: Int) {
    val updated = _config.value.copy(autoSyncIntervalSec = seconds)
    _config.value = updated
    prefs.saveConfig(updated)
    emitMessage(
      if (seconds == 0) {
        if (updated.language == AppLanguage.UK) "Автосинхронізацію вимкнено" else "Автосинхронизация выключена"
      } else {
        if (updated.language == AppLanguage.UK) "Автооновлення кожні $seconds сек" else "Автообновление каждые $seconds сек"
      }
    )
  }

  // ---- Background Monitoring Service & Local Urgent Alerts ----

  fun setBackgroundMonitorEnabled(enabled: Boolean) {
    val updated = _config.value.copy(backgroundMonitorEnabled = enabled)
    _config.value = updated
    prefs.saveConfig(updated)
    val app = getApplication<Application>()
    runCatching {
      if (enabled) MonitoringForegroundService.start(app) else MonitoringForegroundService.stop(app)
    }
    emitMessage(
      if (enabled) {
        if (updated.language == AppLanguage.UK) "Фоновий моніторинг SOS і простоїв увімкнено"
        else "Фоновый мониторинг SOS и простоев включён"
      } else {
        if (updated.language == AppLanguage.UK) "Фоновий моніторинг зупинено"
        else "Фоновый мониторинг остановлен"
      }
    )
    viewModelScope.launch { logAudit("BG_MONITOR", "Service", if (enabled) "START" else "STOP") }
  }

  fun sendTestLocalNotification() {
    val lang = _config.value.language
    val app = getApplication<Application>()
    if (!CncNotificationHelper.hasNotificationPermission(app)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Дозвольте сповіщення для додатку в налаштуваннях Android"
        else "Разрешите уведомления для приложения в настройках Android"
      )
      return
    }
    CncNotificationHelper.showSosAlert(
      context = app,
      notificationId = 9901,
      title = if (lang == AppLanguage.UK) "🚨 Тест SOS-сигналу" else "🚨 Тест SOS-сигнала",
      body =
        if (lang == AppLanguage.UK) "Перевірка звуку та вібрації цехових сповіщень CNC Plus WPA"
        else "Проверка звука и вибрации цеховых уведомлений CNC Plus WPA",
    )
    emitMessage(
      if (lang == AppLanguage.UK) "Тестове сповіщення надіслано" else "Тестовое уведомление отправлено"
    )
  }

  // ---- Production Order Queue per Machine ----

  fun addProductionOrder(
    machineId: String,
    partCode: String,
    material: String,
    targetQty: Int,
    cycleTimeSec: Int,
    programNumber: String = "",
    setupNotes: String = "",
    drawingPhotoPath: String = "",
    setupTargetMin: Int = 30,
  ) {
    if (partCode.isBlank()) return
    val lang = _config.value.language
    viewModelScope.launch {
      val existing = db.productionOrderDao().getForMachine(machineId)
      val hasActive = existing.any { it.status == "ACTIVE" }
      val nextPriority = (existing.maxOfOrNull { it.priority } ?: 0) + 1
      val now = System.currentTimeMillis()
      val order =
        ProductionOrderEntity(
          id = "ord-${UUID.randomUUID().toString().take(8)}",
          machineId = machineId,
          partCode = partCode.trim(),
          material = material.trim(),
          targetQty = targetQty.coerceAtLeast(1),
          completedQty = 0,
          cycleTimeSec = cycleTimeSec.coerceAtLeast(1),
          priority = nextPriority,
          status = if (hasActive) "QUEUED" else "ACTIVE",
          programNumber = programNumber.trim(),
          setupNotes = setupNotes.trim(),
          drawingPhotoPath = drawingPhotoPath.trim(),
          setupTargetMin = setupTargetMin.coerceIn(5, 480),
          createdAt = now,
          updatedAt = now,
        )
      db.productionOrderDao().upsert(order)
      if (!hasActive) {
        val m = db.machineDao().getById(machineId)
        if (m != null) {
          db.machineDao().upsert(
            m.copy(
              currentOrder = order.partCode,
              targetQty = order.targetQty,
              completedQty = 0,
              cycleTimeSec = order.cycleTimeSec,
              programNumber = order.programNumber.ifBlank { m.programNumber },
              setupNotes = order.setupNotes.ifBlank { m.setupNotes },
              drawingPhotoPath = order.drawingPhotoPath.ifBlank { m.drawingPhotoPath },
              setupTargetMin = order.setupTargetMin,
              updatedAt = now,
              version = m.version + 1,
            )
          )
        }
      }
      logAudit("ORDER_ADD", order.partCode, "Machine $machineId · qty ${order.targetQty}")
      emitMessage(
        if (lang == AppLanguage.UK) "Замовлення додано в чергу: ${order.partCode}"
        else "Заказ добавлен в очередь: ${order.partCode}"
      )
    }
  }

  fun activateProductionOrder(machine: MachineEntity, order: ProductionOrderEntity) {
    if (!canControlMachine(machine)) return
    val lang = _config.value.language
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val list = db.productionOrderDao().getForMachine(machine.id)
      list.forEach { o ->
        if (o.id == order.id) {
          db.productionOrderDao().upsert(o.copy(status = "ACTIVE", updatedAt = now, version = o.version + 1, synced = false))
        } else if (o.status == "ACTIVE") {
          db.productionOrderDao().upsert(o.copy(status = "QUEUED", updatedAt = now, version = o.version + 1, synced = false))
        }
      }
      db.machineDao().upsert(
        machine.copy(
          currentOrder = order.partCode,
          targetQty = order.targetQty,
          completedQty = order.completedQty,
          cycleTimeSec = order.cycleTimeSec,
          programNumber = order.programNumber.ifBlank { machine.programNumber },
          setupNotes = order.setupNotes.ifBlank { machine.setupNotes },
          drawingPhotoPath = order.drawingPhotoPath.ifBlank { machine.drawingPhotoPath },
          setupTargetMin = order.setupTargetMin.coerceIn(5, 480),
          setupElapsedMillis = 0L,
          setupStartedAtMillis = if (machine.statusEnum == MachineStatus.SETUP) now else 0L,
          seriesStartMillis = now,
          elapsedRunMillis = 0L,
          lastTickMillis = if (machine.statusEnum == MachineStatus.RUNNING) now else 0L,
          updatedAt = now,
          updatedByDeviceId = _config.value.deviceId,
          version = machine.version + 1,
        )
      )
      logAudit("ORDER_SWITCH", machine.code, "Active -> ${order.partCode}")
      emitMessage(
        if (lang == AppLanguage.UK) "${machine.code}: перемкнено на ${order.partCode}"
        else "${machine.code}: переключено на ${order.partCode}"
      )
    }
  }

  fun completeAndPromoteNextOrder(machine: MachineEntity) {
    if (!canControlMachine(machine)) return
    val lang = _config.value.language
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val list = db.productionOrderDao().getForMachine(machine.id)
      val currentActive = list.firstOrNull { it.status == "ACTIVE" }
      if (currentActive != null) {
        db.productionOrderDao().upsert(
          currentActive.copy(
            status = "DONE",
            completedQty = machine.completedQty,
            updatedAt = now,
            version = currentActive.version + 1,
            synced = false,
          )
        )
      }
      val nextOrder = list.filter { it.status == "QUEUED" && it.id != currentActive?.id }.minByOrNull { it.priority }
      if (nextOrder != null) {
        db.productionOrderDao().upsert(nextOrder.copy(status = "ACTIVE", updatedAt = now, version = nextOrder.version + 1, synced = false))
        db.machineDao().upsert(
          machine.copy(
            currentOrder = nextOrder.partCode,
            targetQty = nextOrder.targetQty,
            completedQty = nextOrder.completedQty,
            cycleTimeSec = nextOrder.cycleTimeSec,
            programNumber = nextOrder.programNumber.ifBlank { machine.programNumber },
            setupNotes = nextOrder.setupNotes.ifBlank { machine.setupNotes },
            drawingPhotoPath = nextOrder.drawingPhotoPath.ifBlank { machine.drawingPhotoPath },
            setupTargetMin = nextOrder.setupTargetMin.coerceIn(5, 480),
            setupElapsedMillis = 0L,
            setupStartedAtMillis = if (machine.statusEnum == MachineStatus.SETUP) now else 0L,
            seriesStartMillis = now,
            elapsedRunMillis = 0L,
            lastTickMillis = if (machine.statusEnum == MachineStatus.RUNNING) now else 0L,
            updatedAt = now,
            version = machine.version + 1,
          )
        )
        emitMessage(
          if (lang == AppLanguage.UK) "${machine.code}: наступна серія ${nextOrder.partCode}"
          else "${machine.code}: следующая серия ${nextOrder.partCode}"
        )
      } else {
        db.machineDao().upsert(
          machine.copy(
            currentOrder = "",
            updatedAt = now,
            version = machine.version + 1,
          )
        )
        emitMessage(
          if (lang == AppLanguage.UK) "${machine.code}: серію завершено, черга порожня"
          else "${machine.code}: серия завершена, очередь пуста"
        )
      }
      logAudit("ORDER_COMPLETE", machine.code, currentActive?.partCode ?: "-")
    }
  }

  fun deleteProductionOrder(orderId: String) {
    viewModelScope.launch {
      db.productionOrderDao().deleteById(orderId)
    }
  }

  // ---- Preventive Maintenance Regulations (Moto-Hours) ----

  fun saveMaintenanceTask(
    existing: MaintenanceTaskEntity?,
    machine: MachineEntity,
    title: String,
    category: String,
    intervalHours: Double,
    warningBeforeHours: Double,
    notes: String,
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для редагування ТО"
        else "Недостаточно прав для редактирования ТО"
      )
      return
    }
    if (title.isBlank() || intervalHours <= 0.0) {
      emitMessage(
        if (lang == AppLanguage.UK) "Вкажіть назву регламенту ТО та інтервал"
        else "Укажите название регламента ТО и интервал"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val safeInterval = intervalHours.coerceIn(1.0, 20_000.0)
      val safeWarn = warningBeforeHours.coerceIn(0.0, safeInterval * 0.5)
      val task =
        MaintenanceTaskEntity(
          id = existing?.id ?: "mnt-${UUID.randomUUID().toString().take(8)}",
          machineId = machine.id,
          machineCode = machine.code,
          title = title.trim(),
          category = category.trim().ifBlank { "СОЖ / Фильтры" },
          intervalHours = safeInterval,
          warningBeforeHours = safeWarn,
          lastDoneMotoHours = existing?.lastDoneMotoHours ?: machine.totalMotoHours(now),
          lastDoneAt = existing?.lastDoneAt ?: now,
          lastDoneByName = existing?.lastDoneByName ?: user.fullName,
          notes = notes.trim(),
          updatedAt = now,
          version = (existing?.version ?: 0L) + 1L,
          synced = false,
        )
      db.maintenanceDao().upsert(task)
      logAudit(if (existing == null) "MAINT_ADD" else "MAINT_EDIT", machine.code, "${task.title} (${safeInterval.toInt()} ч)")
      emitMessage(
        if (lang == AppLanguage.UK) "Регламент ТО збережено: ${machine.code}"
        else "Регламент ТО сохранён: ${machine.code}"
      )
      ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
    }
  }

  // ---- Electronic Tech Cards & NC Program Versions ----

  fun saveTechCard(card: TechCardEntity, archivePreviousVersions: Boolean = false) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    val canManage =
      user.roleEnum == UserRole.ADMIN ||
        user.roleEnum == UserRole.OPERATOR ||
        user.roleEnum == UserRole.QC_INSPECTOR ||
        user.roleEnum == UserRole.SETTER
    if (!canManage) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для редагування техкарт"
        else "Недостаточно прав для редактирования техкарт"
      )
      return
    }
    if (card.partCode.isBlank() || card.programNumber.isBlank()) {
      emitMessage(
        if (lang == AppLanguage.UK) "Вкажіть код деталі та номер УП"
        else "Укажите код детали и номер УП"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val cleanVersion = card.programVersion.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
      if (archivePreviousVersions && card.isActiveVersion) {
        val existingForPart = db.techCardDao().getForPartCode(card.partCode.trim())
        val archived =
          existingForPart
            .filter { it.id != card.id && it.isActiveVersion }
            .map { it.copy(isActiveVersion = false, updatedAt = now, version = it.version + 1L, synced = false) }
        if (archived.isNotEmpty()) {
          db.techCardDao().upsertAll(archived)
        }
      }
      val saved =
        card.copy(
          partCode = card.partCode.trim(),
          programNumber = card.programNumber.trim(),
          programVersion = cleanVersion,
          authorName = user.fullName,
          updatedAt = now,
          version = card.version + 1L,
          synced = false,
        )
      db.techCardDao().upsert(saved)
      logAudit("TECH_CARD_SAVE", saved.partCode, "${saved.programNumber} v$cleanVersion")
      emitMessage(
        if (lang == AppLanguage.UK) "Техкарту збережено: ${saved.partCode} (v$cleanVersion)"
        else "Техкарта сохранена: ${saved.partCode} (v$cleanVersion)"
      )
    }
  }

  fun deleteTechCard(card: TechCardEntity) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN &&
      user.roleEnum != UserRole.OPERATOR &&
      user.roleEnum != UserRole.QC_INSPECTOR &&
      user.roleEnum != UserRole.SETTER
    ) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для видалення техкарти"
        else "Недостаточно прав для удаления техкарты"
      )
      return
    }
    viewModelScope.launch {
      db.techCardDao().deleteById(card.id)
      val ver = card.programVersion.trim().removePrefix("v").removePrefix("V")
      logAudit("TECH_CARD_DELETE", card.partCode, "${card.programNumber} v$ver")
      emitMessage(
        if (lang == AppLanguage.UK) "Техкарту видалено: ${card.partCode}"
        else "Техкарта удалена: ${card.partCode}"
      )
    }
  }

  fun applyTechCardToMachine(card: TechCardEntity, machine: MachineEntity) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN && !canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для керування верстатом ${machine.code}"
        else "Недостаточно прав для управления станком ${machine.code}"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val ver = card.programVersion.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
      val updatedMachine =
        machine.copy(
          programNumber = "${card.programNumber} v$ver",
          setupNotes = card.setupNotes.ifBlank { machine.setupNotes },
          drawingPhotoPath = card.drawingPhotoPath.ifBlank { machine.drawingPhotoPath },
          setupTargetMin = card.setupTargetMin.coerceIn(1, 600),
          cycleTimeSec = card.cycleTimeSec.coerceIn(1, 86_400),
          updatedAt = now,
          version = machine.version + 1L,
        )
      db.machineDao().upsert(updatedMachine)

      val activeOrder = db.productionOrderDao().getForMachine(machine.id).firstOrNull { it.status == "ACTIVE" }
      if (activeOrder != null) {
        db.productionOrderDao().upsert(
          activeOrder.copy(
            programNumber = "${card.programNumber} v$ver",
            setupNotes = card.setupNotes.ifBlank { activeOrder.setupNotes },
            drawingPhotoPath = card.drawingPhotoPath.ifBlank { activeOrder.drawingPhotoPath },
            setupTargetMin = card.setupTargetMin.coerceIn(1, 600),
            cycleTimeSec = card.cycleTimeSec.coerceIn(1, 86_400),
            updatedAt = now,
            version = activeOrder.version + 1L,
            synced = false,
          )
        )
      }
      logAudit("TECH_CARD_APPLY", machine.code, "${card.partCode} → ${card.programNumber} v$ver")
      emitMessage(
        if (lang == AppLanguage.UK) "Техкарту ${card.partCode} (v$ver) застосовано до ${machine.code}"
        else "Техкарта ${card.partCode} (v$ver) применена к ${machine.code}"
      )
    }
  }

  fun completeMaintenanceTask(
    task: MaintenanceTaskEntity,
    machine: MachineEntity?,
    note: String = "",
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (machine != null && user.roleEnum != UserRole.ADMIN && !canControlMachine(machine)) {
      emitMessage(
        if (lang == AppLanguage.UK) "Недостатньо прав для відмітки ТО"
        else "Недостаточно прав для отметки ТО"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val currentMoto = machine?.totalMotoHours(now) ?: task.lastDoneMotoHours
      val updated =
        task.copy(
          lastDoneMotoHours = currentMoto,
          lastDoneAt = now,
          lastDoneByName = user.fullName,
          notes = note.trim().ifBlank { task.notes },
          updatedAt = now,
          version = task.version + 1L,
          synced = false,
        )
      db.maintenanceDao().upsert(updated)
      logAudit("MAINT_DONE", task.machineCode, "${task.title} @ ${"%.1f".format(currentMoto)} м/ч")
      emitMessage(
        if (lang == AppLanguage.UK) "ТО виконано: ${task.machineCode} (${"%.1f".format(currentMoto)} м/г)"
        else "ТО выполнено: ${task.machineCode} (${"%.1f".format(currentMoto)} м/ч)"
      )
      val esc = TelegramBotFormatter::escapeHtml
      notifyTelegramIfConfigured(
        isEnabled = _config.value.tgNotifyPause,
        text = "🛠 <b>${if (lang == AppLanguage.UK) "ТО ВИКОНАНО" else "ТО ВЫПОЛНЕНО"} · ${esc(task.machineCode)}</b>\n" +
          "${esc(task.title)} (${esc(task.category)})\n" +
          "${if (lang == AppLanguage.UK) "Мотогодини" else "Моточасы"}: <b>${"%.1f".format(currentMoto)}</b>\n" +
          "${if (lang == AppLanguage.UK) "Виконавець" else "Исполнитель"}: ${esc(user.fullName)}",
      )
      ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
    }
  }

  fun deleteMaintenanceTask(task: MaintenanceTaskEntity) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    if (user.roleEnum != UserRole.ADMIN) {
      emitMessage(
        if (lang == AppLanguage.UK) "Видалення регламентів ТО доступне лише адміністратору"
        else "Удаление регламентов ТО доступно только администратору"
      )
      return
    }
    viewModelScope.launch {
      db.maintenanceDao().deleteById(task.id)
      logAudit("MAINT_DELETE", task.machineCode, task.title)
      emitMessage(if (lang == AppLanguage.UK) "Регламент ТО видалено" else "Регламент ТО удалён")
    }
  }

  // ---- Shift Handover Summary Log ----

  fun recordShiftHandover(shiftLabel: String, handoverToName: String, note: String) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    viewModelScope.launch {
      val allMachines = db.machineDao().getAll()
      val produced = allMachines.sumOf { it.completedQty }
      val scrap = allMachines.sumOf { it.scrapQty }
      val dtCount = db.downtimeDao().getAll().size
      val openSos = db.sosDao().getAll().count { it.statusEnum == SosStatus.OPEN }
      val record =
        ShiftHandoverEntity(
          id = "ho-${UUID.randomUUID().toString().take(8)}",
          shiftLabel = shiftLabel.trim().ifBlank { if (lang == AppLanguage.UK) "Зміна 12 год" else "Смена 12 ч" },
          handoverFromName = user.fullName,
          handoverToName = handoverToName.trim(),
          producedQty = produced,
          scrapQty = scrap,
          downtimeCount = dtCount,
          openSosCount = openSos,
          note = note.trim(),
          createdAt = System.currentTimeMillis(),
        )
      db.shiftHandoverDao().upsert(record)
      logAudit("SHIFT_HANDOVER", record.shiftLabel, "${user.fullName} -> ${handoverToName.ifBlank { "-" }}")
      emitMessage(
        if (lang == AppLanguage.UK) "Здачу зміни зафіксовано" else "Сдача смены зафиксирована"
      )
      val esc = TelegramBotFormatter::escapeHtml
      val tgText =
        buildString {
          appendLine("📋 <b>${if (lang == AppLanguage.UK) "ЗДАЧА ЗМІНИ" else "СДАЧА СМЕНЫ"} · ${esc(record.shiftLabel)}</b>")
          appendLine("──────────────────")
          appendLine("👤 ${if (lang == AppLanguage.UK) "Здав" else "Сдал"}: <b>${esc(record.handoverFromName)}</b> → Прийняв: <b>${esc(record.handoverToName.ifBlank { "-" })}</b>")
          appendLine("📦 ${if (lang == AppLanguage.UK) "Випуск" else "Выпуск"}: <b>${record.producedQty} шт</b> · Брак: <b>${record.scrapQty} шт</b>")
          appendLine("⏱ Простоїв: ${record.downtimeCount} · SOS: ${record.openSosCount}")
          if (record.note.isNotBlank()) appendLine("📝 <i>${esc(record.note)}</i>")
        }
      notifyTelegramIfConfigured(_config.value.tgNotifyShiftReport, tgText)
    }
  }

  // ---- QR / Deep-Link Quick Server Pairing ----

  fun applyQrPairing(raw: String): Boolean {
    val parsed = QrPairingCodec.parsePairingText(raw)
    val lang = _config.value.language
    if (parsed == null) {
      emitMessage(
        if (lang == AppLanguage.UK) "Невірний QR або адреса сервера"
        else "Неверный QR или адрес сервера"
      )
      return false
    }
    val updated =
      _config.value.copy(
        serverUrl = parsed.serverUrl,
        serverKey = if (parsed.accessKey.isNotBlank()) parsed.accessKey else _config.value.serverKey,
        language = parsed.language ?: _config.value.language,
      )
    _config.value = updated
    prefs.saveConfig(updated)
    _syncState.value = SyncStateKind.SYNCING
    viewModelScope.launch {
      logAudit("QR_PAIR", parsed.serverUrl, "Server linked via QR/deep link")
      when (val pingRes = CncServerClient.ping(updated.serverUrl, updated.serverKey)) {
        is NetworkResult.Success -> {
          _lastPingLatencyMs.value = pingRes.data.latencyMs
          emitMessage(
            if (updated.language == AppLanguage.UK) {
              "Сервер підключено (${pingRes.data.latencyMs} мс) — синхронізація…"
            } else {
              "Сервер подключён (${pingRes.data.latencyMs} мс) — синхронизация…"
            }
          )
          syncNow(silent = false)
        }
        is NetworkResult.Error -> {
          _lastPingLatencyMs.value = null
          _syncState.value = SyncStateKind.OFFLINE_ERROR
          emitMessage(
            if (updated.language == AppLanguage.UK) {
              "QR збережено (${parsed.serverUrl}), але сервер недоступний: ${pingRes.messageRu}"
            } else {
              "QR сохранён (${parsed.serverUrl}), но сервер недоступен: ${pingRes.messageRu}"
            }
          )
        }
      }
    }
    return true
  }

  fun pingServer() {
    val cfg = _config.value
    viewModelScope.launch {
      emitMessage(if (cfg.language == AppLanguage.UK) "Перевірка зв'язку з сервером…" else "Проверка связи с сервером…")
      when (val res = CncServerClient.ping(cfg.serverUrl, cfg.serverKey)) {
        is NetworkResult.Success -> {
          _lastPingLatencyMs.value = res.data.latencyMs
          _syncState.value = SyncStateKind.SYNCED
          emitMessage(res.data.message)
        }
        is NetworkResult.Error -> {
          _lastPingLatencyMs.value = null
          _syncState.value = SyncStateKind.OFFLINE_ERROR
          emitMessage(res.messageRu)
        }
      }
    }
  }

  fun syncNow(silent: Boolean = false) {
    val cfg = _config.value
    if (cfg.serverUrl.isBlank()) {
      _syncState.value = SyncStateKind.LOCAL
      if (!silent) {
        emitMessage(
          if (cfg.language == AppLanguage.UK) "Локальний режим: задайте адресу сервера в «Ще → Сервер»"
          else "Локальный режим: адрес сервера не задан в «Ещё → Сервер»"
        )
      }
      return
    }
    viewModelScope.launch {
      _syncState.value = SyncStateKind.SYNCING
      val started = System.currentTimeMillis()
      val local = collectSnapshot()
      when (val res = CncServerClient.sync(cfg.serverUrl, cfg.serverKey, local, cfg.deviceId)) {
        is NetworkResult.Success -> {
          _lastPingLatencyMs.value = (System.currentTimeMillis() - started).coerceAtLeast(1L)
          val report = SyncMergeEngine.merge(local, res.data)
          applySnapshot(report.snapshot)
          offlineQueueStore.markSyncedUpTo(started)
          if (report.conflicts.isNotEmpty()) {
            conflictLogStore.appendAll(report.conflicts, source = "SERVER_SYNC")
          }
          val updatedCfg = cfg.copy(lastSyncAt = System.currentTimeMillis())
          _config.value = updatedCfg
          prefs.saveConfig(updatedCfg)
          _syncState.value = SyncStateKind.SYNCED
          ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
          val uk = cfg.language == AppLanguage.UK
          if (!silent) {
            logAudit(
              "SYNC_OK",
              "Сервер",
              "Станков: ${report.machinesMerged}, простои: ${report.downtimesMerged}, брак: ${report.defectsMerged}, табель: ${report.timesheetsMerged}, заказы: ${report.ordersMerged}, склад: ${report.inventoryMerged}, событий: ${report.eventsAdded}, конфликтов решено: ${report.conflictsResolved}",
            )
            emitMessage(
              if (uk) {
                "Синхронізовано (верст.: ${report.machinesMerged}, простої: ${report.downtimesMerged}, брак: ${report.defectsMerged}, табель: ${report.timesheetsMerged}, конфл.: ${report.conflictsResolved})"
              } else {
                "Синхронизировано (ст.: ${report.machinesMerged}, простои: ${report.downtimesMerged}, брак: ${report.defectsMerged}, табель: ${report.timesheetsMerged}, конфл.: ${report.conflictsResolved})"
              }
            )
          }
        }
        is NetworkResult.Error -> {
          _syncState.value = SyncStateKind.OFFLINE_ERROR
          if (!silent) emitMessage(res.messageRu)
        }
      }
    }
  }

  fun clearSyncConflicts() {
    conflictLogStore.clear()
    val uk = _config.value.language == AppLanguage.UK
    emitMessage(if (uk) "Журнал конфліктів очищено" else "Журнал конфликтов очищен")
  }

  private suspend fun buildDailyShiftDigestText(now: Long = System.currentTimeMillis()): Pair<String, String> {
    val cfg = _config.value
    val dateIso = LocalDate.now().toString()
    val dayStart = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val text =
      TelegramBotFormatter.formatDailyShiftDigest(
        workshopName = cfg.workshopName,
        dateIso = dateIso,
        machines = db.machineDao().getAll(),
        downtimes = db.downtimeDao().getAll(),
        defects = db.defectDao().getAll(),
        sosAlerts = db.sosDao().getAll(),
        employees = db.employeeDao().getAll(),
        timesheets = db.timesheetDao().getAll(),
        inspections = db.qualityInspectionDao().getAll(),
        config = cfg,
        nowMillis = now,
        conflictsResolvedToday = conflictLogStore.countSince(dayStart),
      )
    return dateIso to text
  }

  private suspend fun maybeDispatchScheduledDailyDigest() {
    val cfg = _config.value
    if (!cfg.tgDailyDigestEnabled) return
    val token = cfg.telegramBotToken.trim()
    val target = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }.trim()
    if (token.isEmpty() || target.isEmpty()) return
    val nowTime = java.time.LocalDateTime.now()
    val todayIso = nowTime.toLocalDate().toString()
    if (cfg.lastDailyDigestDateIso == todayIso) return
    if (nowTime.hour < cfg.tgDailyDigestHour) return

    val (_, html) = buildDailyShiftDigestText(System.currentTimeMillis())
    val res = TelegramBotClient.sendMessage(token, target, html, htmlMode = true)
    if (res is NetworkResult.Success) {
      val updated = _config.value.copy(lastDailyDigestDateIso = todayIso)
      _config.value = updated
      prefs.saveConfig(updated)
      logAudit("TG_DAILY_DIGEST", todayIso, "Автосводка смен отправлена в Telegram")
    }
  }

  fun sendDailyShiftDigestToTelegram() {
    val cfg = _config.value
    val uk = cfg.language == AppLanguage.UK
    val token = cfg.telegramBotToken.trim()
    val target = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }.trim()
    if (token.isEmpty() || target.isEmpty()) {
      emitMessage(
        if (uk) "Вкажіть токен бота і Chat/Admin ID в налаштуваннях Telegram"
        else "Укажите токен бота и Chat/Admin ID в настройках Telegram"
      )
      return
    }
    viewModelScope.launch {
      val (dateIso, html) = buildDailyShiftDigestText(System.currentTimeMillis())
      when (val res = TelegramBotClient.sendMessage(token, target, html, htmlMode = true)) {
        is NetworkResult.Success -> {
          val updated = _config.value.copy(lastDailyDigestDateIso = dateIso)
          _config.value = updated
          prefs.saveConfig(updated)
          logAudit("TG_DAILY_DIGEST", dateIso, "Ручная сводка смен отправлена в Telegram")
          emitMessage(if (uk) "Підсумкове зведення змін відправлено в Telegram" else "Итоговая сводка смен отправлена в Telegram")
        }
        is NetworkResult.Error -> emitMessage(res.messageRu)
      }
    }
  }

  fun testTelegram() {
    val cfg = _config.value
    val uk = cfg.language == AppLanguage.UK
    if (cfg.telegramAdminId.isBlank()) {
      emitMessage(
        if (uk) "Вкажіть особистий «Telegram ID адміністратора»"
        else "Укажите личный «Telegram ID администратора»"
      )
      return
    }
    viewModelScope.launch {
      val text =
        buildString {
          appendLine("✅ <b>${if (uk) "Зв'язок з CNC Plus WPA активний" else "Связь с CNC Plus WPA активна"}</b>")
          appendLine("──────────────────")
          appendLine("🏭 ${if (uk) "Цех" else "Цех"}: <b>${TelegramBotFormatter.escapeHtml(cfg.workshopName)}</b>")
          appendLine("📱 ${if (uk) "Пристрій" else "Устройство"}: <code>${TelegramBotFormatter.escapeHtml(cfg.deviceId)}</code>")
          appendLine("🛡 ${if (uk) "Адмін ID перевірено" else "Админ ID проверен"}: <code>${TelegramBotFormatter.escapeHtml(cfg.telegramAdminId)}</code>")
          appendLine()
          appendLine(if (uk) "Натисніть кнопку нижче або надішліть /status" else "Нажмите кнопку ниже или отправьте /status")
        }
      val target = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
      when (
        val res =
          TelegramBotClient.sendMessage(
            botToken = cfg.telegramBotToken,
            chatId = target,
            text = text,
            htmlMode = true,
            replyMarkupJson = TelegramBotFormatter.replyKeyboard(cfg.language),
          )
      ) {
        is NetworkResult.Success -> {
          logAudit("TG_TEST_OK", "Telegram", "HTML тест + клавіатуру доставлено")
          emitMessage(res.data)
        }
        is NetworkResult.Error -> emitMessage(res.messageRu)
      }
    }
  }

  fun setupTelegramBotMenu() {
    val cfg = _config.value
    val uk = cfg.language == AppLanguage.UK
    if (cfg.telegramBotToken.isBlank()) {
      emitMessage(if (uk) "Вкажіть токен Telegram-бота" else "Укажите токен Telegram-бота")
      return
    }
    viewModelScope.launch {
      val menuRes =
        TelegramBotClient.setMyCommands(
          cfg.telegramBotToken,
          TelegramBotFormatter.botCommandsList(cfg.language),
        )
      val target = cfg.telegramAdminId.ifBlank { cfg.telegramChatId }
      if (target.isNotBlank()) {
        TelegramBotClient.sendMessage(
          botToken = cfg.telegramBotToken,
          chatId = target,
          text = TelegramBotFormatter.formatHelpMenu(cfg.workshopName, cfg.language),
          htmlMode = true,
          replyMarkupJson = TelegramBotFormatter.replyKeyboard(cfg.language),
        )
      }
      when (menuRes) {
        is NetworkResult.Success -> {
          logAudit("TG_MENU_SET", "Telegram", "Оновлено команди та клавіатуру бота")
          emitMessage(if (uk) "Меню команд та клавіатуру бота оновлено" else "Меню команд и клавиатуру бота обновлено")
        }
        is NetworkResult.Error -> emitMessage(menuRes.messageRu)
      }
    }
  }

  fun sendShiftReportToTelegram() {
    val cfg = _config.value
    val user = _currentUser.value ?: return
    val uk = cfg.language == AppLanguage.UK
    if (!currentPermissions().canExportReports && user.roleEnum != UserRole.ADMIN) {
      emitMessage(if (uk) "Недостатньо прав для відправки звіту" else "Недостаточно прав для отправки отчёта")
      return
    }
    viewModelScope.launch {
      val allMachines = db.machineDao().getAll()
      val allSos = db.sosDao().getAll()
      val allInv = db.inventoryDao().getAllItems()
      val allMv = db.inventoryDao().getAllMovements()
      val now = System.currentTimeMillis()
      val forecasts = ToolWearEngine.computeForecast(allMachines, allInv, allMv, now)
      val text =
        TelegramBotFormatter.formatShiftReport(
          workshopName = cfg.workshopName,
          machines = allMachines,
          sosAlerts = allSos,
          inventoryItems = allInv,
          forecasts = forecasts,
          nowMillis = now,
          lang = cfg.language,
        )
      when (
        val res =
          TelegramBotClient.sendMessage(
            botToken = cfg.telegramBotToken,
            chatId = cfg.telegramChatId.ifBlank { cfg.telegramAdminId },
            text = text,
            htmlMode = true,
            replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
          )
      ) {
        is NetworkResult.Success -> {
          logAudit("TG_REPORT_SENT", "Telegram", "Отправлен подробный HTML-отчёт смены")
          emitMessage(if (uk) "Детальний звіт надіслано в Telegram" else "Подробный отчёт отправлен в Telegram")
        }
        is NetworkResult.Error -> emitMessage(res.messageRu)
      }
    }
  }

  fun sendToolWearReportToTelegram() {
    val cfg = _config.value
    val uk = cfg.language == AppLanguage.UK
    viewModelScope.launch {
      val allMachines = db.machineDao().getAll()
      val allInv = db.inventoryDao().getAllItems()
      val allMv = db.inventoryDao().getAllMovements()
      val forecasts = ToolWearEngine.computeForecast(allMachines, allInv, allMv, System.currentTimeMillis())
      val text = TelegramBotFormatter.formatToolWearReport(forecasts, cfg.language)
      when (
        val res =
          TelegramBotClient.sendMessage(
            botToken = cfg.telegramBotToken,
            chatId = cfg.telegramChatId.ifBlank { cfg.telegramAdminId },
            text = text,
            htmlMode = true,
            replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
          )
      ) {
        is NetworkResult.Success -> {
          logAudit("TG_TOOL_REPORT", "Telegram", "Надіслано прогноз зносу інструменту")
          emitMessage(if (uk) "Прогноз зносу надіслано в Telegram" else "Прогноз износа отправлен в Telegram")
        }
        is NetworkResult.Error -> emitMessage(res.messageRu)
      }
    }
  }

  fun sendMachineReportToTelegram(machine: MachineEntity) {
    val cfg = _config.value
    val uk = cfg.language == AppLanguage.UK
    val user = _currentUser.value
    val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
    if (cfg.telegramBotToken.isBlank() || targetChat.isBlank()) {
      emitMessage(
        if (uk) "Налаштуйте Telegram-бот у розділі «Ще»"
        else "Настройте Telegram-бот в разделе «Ещё»"
      )
      return
    }
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val freshMachine = db.machineDao().getById(machine.id) ?: machine
      val operatorName =
        freshMachine.assignedOperatorId?.let { id -> db.employeeDao().getById(id)?.fullName }.orEmpty()
      val queuedCount = db.productionOrderDao().getForMachine(freshMachine.id).count { it.status == "QUEUED" }
      val openSosCount =
        db.sosDao().getAll().count { it.machineId == freshMachine.id && it.statusEnum == SosStatus.OPEN }
      val maintTasks = db.maintenanceDao().getForMachine(freshMachine.id)
      val evaluatedMaint =
        com.example.domain.PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
          tasks = maintTasks,
          machines = listOf(freshMachine),
          nowMillis = now,
        )
      val text =
        TelegramBotFormatter.formatMachineDetail(
          machine = freshMachine,
          operatorName = operatorName,
          queuedOrdersCount = queuedCount,
          openSosCount = openSosCount,
          evaluatedMaint = evaluatedMaint,
          nowMillis = now,
          lang = cfg.language,
          senderName = user?.fullName.orEmpty(),
        )
      when (
        val res =
          TelegramBotClient.sendMessage(
            botToken = cfg.telegramBotToken,
            chatId = targetChat,
            text = text,
            htmlMode = true,
            replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
          )
      ) {
        is NetworkResult.Success -> {
          logAudit("TG_MACHINE_INFO", freshMachine.code, "Отправлена сводка по станку в Telegram")
          emitMessage(
            if (uk) "Зведення ${freshMachine.code} надіслано в Telegram"
            else "Сводка ${freshMachine.code} отправлена в Telegram"
          )
        }
        is NetworkResult.Error -> emitMessage(res.messageRu)
      }
    }
  }

  private suspend fun startMachineFromTelegram(m: MachineEntity, senderName: String, now: Long) {
    val openDt = db.downtimeDao().getOpenForMachine(m.id)
    if (openDt != null) {
      val durSec = ((now - openDt.startedAt) / 1000L).coerceAtLeast(0L)
      db.downtimeDao().upsert(openDt.copy(endedAt = now, durationSec = durSec, synced = false))
    }
    db.machineDao().upsert(
      m.copy(
        status = MachineStatus.RUNNING.name,
        seriesStartMillis = if (m.seriesStartMillis == 0L) now else m.seriesStartMillis,
        lastTickMillis = now,
        setupElapsedMillis = m.currentSetupMillis(now),
        setupStartedAtMillis = 0L,
        currentDowntimeReasonCode = null,
        updatedAt = now,
        updatedByDeviceId = "tg-bot",
        version = m.version + 1,
      )
    )
    logAudit("TG_START_MACHINE", m.code, "Запущено через Telegram: $senderName")
  }

  private suspend fun pauseMachineFromTelegram(
    m: MachineEntity,
    note: String,
    senderName: String,
    now: Long,
  ) {
    val elapsed = m.currentElapsedRunMillis(now)
    db.machineDao().upsert(
      m.copy(
        status = MachineStatus.PAUSED.name,
        elapsedRunMillis = elapsed,
        lastTickMillis = now,
        currentDowntimeReasonCode = 11,
        updatedAt = now,
        updatedByDeviceId = "tg-bot",
        version = m.version + 1,
      )
    )
    val openDt = db.downtimeDao().getOpenForMachine(m.id)
    if (openDt != null) {
      val durSec = ((now - openDt.startedAt) / 1000L).coerceAtLeast(0L)
      db.downtimeDao().upsert(openDt.copy(endedAt = now, durationSec = durSec, synced = false))
    }
    db.downtimeDao().upsert(
      DowntimeEventEntity(
        id = UUID.randomUUID().toString(),
        machineId = m.id,
        machineCode = m.code,
        reasonCode = 11,
        reasonLabel = DowntimeCatalog.labelFor(11),
        note = note,
        startedAt = now,
        operatorName = "TG: $senderName",
      )
    )
    logAudit("TG_PAUSE_MACHINE", m.code, "Пауза через Telegram ($senderName): $note")
  }

  private suspend fun pauseAllFromTelegram(senderName: String, now: Long, uk: Boolean): Int {
    val running = db.machineDao().getAll().filter { it.statusEnum == MachineStatus.RUNNING }
    val note = if (uk) "Масова пауза з Telegram" else "Массовая пауза из Telegram"
    for (m in running) {
      pauseMachineFromTelegram(m, note, senderName, now)
    }
    logAudit("TG_PAUSE_ALL", "Цех", "Остановлено через Telegram ($senderName): ${running.size}")
    return running.size
  }

  private suspend fun handleTelegramUpdate(update: TelegramUpdate) {
    val cfg = _config.value
    val token = cfg.telegramBotToken.trim()
    val adminId = cfg.telegramAdminId.trim()
    val reportChatId = cfg.telegramChatId.trim()
    val isAdminSender = adminId.isNotEmpty() && update.senderUserId == adminId
    val isAllowedChat =
      isAdminSender ||
        (adminId.isNotEmpty() && update.chatId == adminId) ||
        (reportChatId.isNotEmpty() && update.chatId == reportChatId)
    if (!isAllowedChat) {
      if (update.isCallback && update.callbackQueryId.isNotBlank()) {
        TelegramBotClient.answerCallbackQuery(token, update.callbackQueryId)
      }
      return
    }

    val lang = cfg.language
    val uk = lang == AppLanguage.UK
    val now = System.currentTimeMillis()
    val cmd =
      if (update.isCallback) TelegramBotFormatter.parseCallbackData(update.callbackData)
      else TelegramBotFormatter.parseCommand(update.text)

    var replyText: String? = null
    var replyMarkup: org.json.JSONObject? = null
    var callbackToast = ""
    var callbackAlert = false

    val deniedMsg =
      if (uk) "Команда керування доступна лише адміністратору (Admin ID)."
      else "Команда управления доступна только администратору (Admin ID)."

    when (cmd) {
      TelegramBotCommand.Help -> {
        replyText = TelegramBotFormatter.formatHelpMenu(cfg.workshopName, lang)
        replyMarkup =
          if (update.isCallback) TelegramBotFormatter.quickNavInlineKeyboard(lang)
          else TelegramBotFormatter.replyKeyboard(lang)
      }

      TelegramBotCommand.Status -> {
        replyText =
          TelegramBotFormatter.formatStatusDashboard(
            workshopName = cfg.workshopName,
            machines = db.machineDao().getAll(),
            sosAlerts = db.sosDao().getAll(),
            inventoryItems = db.inventoryDao().getAllItems(),
            nowMillis = now,
            lang = lang,
          )
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.Machines -> {
        replyText = TelegramBotFormatter.formatMachinesList(db.machineDao().getAll(), now, lang)
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.Control -> {
        val machines = db.machineDao().getAll()
        val sos = db.sosDao().getAll()
        replyText = TelegramBotFormatter.formatControlPanel(cfg.workshopName, machines, sos, now, lang)
        replyMarkup = TelegramBotFormatter.controlPanelInlineKeyboard(machines, sos, confirmPauseAll = false, lang = lang)
      }

      TelegramBotCommand.Sos -> {
        val sos = db.sosDao().getAll()
        replyText = TelegramBotFormatter.formatSosList(sos, now, lang)
        replyMarkup = TelegramBotFormatter.sosInlineKeyboard(sos, lang)
      }

      TelegramBotCommand.Stock -> {
        replyText = TelegramBotFormatter.formatLowStockReport(db.inventoryDao().getAllItems(), lang)
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.Otk -> {
        replyText =
          TelegramBotFormatter.formatOtkReport(
            inspections = db.qualityInspectionDao().getAll(),
            defects = db.defectDao().getAll(),
            lang = lang,
          )
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.ToolWear -> {
        val forecasts =
          ToolWearEngine.computeForecast(
            db.machineDao().getAll(),
            db.inventoryDao().getAllItems(),
            db.inventoryDao().getAllMovements(),
            now,
          )
        replyText = TelegramBotFormatter.formatToolWearReport(forecasts, lang)
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.Report -> {
        val machines = db.machineDao().getAll()
        val inv = db.inventoryDao().getAllItems()
        val mv = db.inventoryDao().getAllMovements()
        val forecasts = ToolWearEngine.computeForecast(machines, inv, mv, now)
        replyText =
          TelegramBotFormatter.formatShiftReport(
            workshopName = cfg.workshopName,
            machines = machines,
            sosAlerts = db.sosDao().getAll(),
            inventoryItems = inv,
            forecasts = forecasts,
            nowMillis = now,
            lang = lang,
          )
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.Digest -> {
        val (_, digestHtml) = buildDailyShiftDigestText(now)
        replyText = digestHtml
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      TelegramBotCommand.Kpi -> {
        replyText =
          TelegramBotFormatter.formatKpiSummary(
            workshopName = cfg.workshopName,
            machines = db.machineDao().getAll(),
            sosAlerts = db.sosDao().getAll(),
            handovers = db.shiftHandoverDao().getAll(),
            nowMillis = now,
            lang = lang,
          )
        replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
      }

      is TelegramBotCommand.MachineInfo -> {
        val m = db.machineDao().getAll().firstOrNull { it.id == cmd.id || it.code.equals(cmd.id, ignoreCase = true) }
        if (m == null) {
          callbackToast = if (uk) "Верстат не знайдено" else "Станок не найден"
        } else {
          val runStr = FormatUtils.formatDurationHms(m.currentElapsedRunMillis(now))
          callbackToast =
            "${m.code}: ${m.statusEnum.localizedLabel(lang)} · ${m.completedQty}/${m.targetQty} · $runStr"
          callbackAlert = true
        }
      }

      is TelegramBotCommand.StartMachine -> {
        if (!isAdminSender) {
          logAudit("TG_DENIED", "start_machine", "Unauthorized user ${update.senderUserId}")
          replyText = "⛔ $deniedMsg"
        } else if (cmd.code.isBlank()) {
          replyText = "Формат: <code>/start_machine ЧПУ-01</code>"
        } else {
          val m =
            db.machineDao().getAll().firstOrNull {
              it.code.equals(cmd.code, ignoreCase = true) || it.id.equals(cmd.code, ignoreCase = true)
            }
          if (m == null) {
            replyText = "⚠️ ${if (uk) "Верстат не знайдено" else "Станок не найден"}: <code>${TelegramBotFormatter.escapeHtml(cmd.code)}</code>"
          } else {
            startMachineFromTelegram(m, update.senderName, now)
            replyText = "🟢 <b>${TelegramBotFormatter.escapeHtml(m.code)}</b> — ${if (uk) "запущено через Telegram" else "запущен через Telegram"}"
            replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
          }
        }
      }

      is TelegramBotCommand.StartMachineById -> {
        if (!isAdminSender) {
          logAudit("TG_DENIED", "start_machine_btn", "Unauthorized user ${update.senderUserId}")
          callbackToast = "⛔ $deniedMsg"
          callbackAlert = true
        } else {
          val m = db.machineDao().getAll().firstOrNull { it.id == cmd.id }
          if (m != null) {
            startMachineFromTelegram(m, update.senderName, now)
            callbackToast = "🟢 ${m.code}: ${if (uk) "запущено" else "запущен"}"
          } else {
            callbackToast = if (uk) "Верстат не знайдено" else "Станок не найден"
          }
          val machines = db.machineDao().getAll()
          val sos = db.sosDao().getAll()
          replyText = TelegramBotFormatter.formatControlPanel(cfg.workshopName, machines, sos, now, lang)
          replyMarkup = TelegramBotFormatter.controlPanelInlineKeyboard(machines, sos, confirmPauseAll = false, lang = lang)
        }
      }

      is TelegramBotCommand.PauseMachine -> {
        if (!isAdminSender) {
          logAudit("TG_DENIED", "pause", "Unauthorized user ${update.senderUserId}")
          replyText = "⛔ $deniedMsg"
        } else if (cmd.code.isBlank()) {
          replyText = "Формат: <code>/pause ЧПУ-01 причина</code>"
        } else {
          val m =
            db.machineDao().getAll().firstOrNull {
              it.code.equals(cmd.code, ignoreCase = true) || it.id.equals(cmd.code, ignoreCase = true)
            }
          if (m == null) {
            replyText = "⚠️ ${if (uk) "Верстат не знайдено" else "Станок не найден"}: <code>${TelegramBotFormatter.escapeHtml(cmd.code)}</code>"
          } else {
            val note = cmd.reasonNote.ifBlank { if (uk) "Пауза з Telegram" else "Пауза из Telegram" }
            pauseMachineFromTelegram(m, note, update.senderName, now)
            replyText = "🟡 <b>${TelegramBotFormatter.escapeHtml(m.code)}</b> — ${if (uk) "зупинено (пауза)" else "остановлен (пауза)"}\n<i>${TelegramBotFormatter.escapeHtml(note)}</i>"
            replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
          }
        }
      }

      is TelegramBotCommand.PauseMachineById -> {
        if (!isAdminSender) {
          logAudit("TG_DENIED", "pause_machine_btn", "Unauthorized user ${update.senderUserId}")
          callbackToast = "⛔ $deniedMsg"
          callbackAlert = true
        } else {
          val m = db.machineDao().getAll().firstOrNull { it.id == cmd.id }
          if (m != null) {
            val note = if (uk) "Пауза з Telegram" else "Пауза из Telegram"
            pauseMachineFromTelegram(m, note, update.senderName, now)
            callbackToast = "🟡 ${m.code}: ${if (uk) "пауза" else "пауза"}"
          } else {
            callbackToast = if (uk) "Верстат не знайдено" else "Станок не найден"
          }
          val machines = db.machineDao().getAll()
          val sos = db.sosDao().getAll()
          replyText = TelegramBotFormatter.formatControlPanel(cfg.workshopName, machines, sos, now, lang)
          replyMarkup = TelegramBotFormatter.controlPanelInlineKeyboard(machines, sos, confirmPauseAll = false, lang = lang)
        }
      }

      TelegramBotCommand.PauseAllAsk -> {
        if (!isAdminSender) {
          logAudit("TG_DENIED", "pause_all_ask", "Unauthorized user ${update.senderUserId}")
          callbackToast = "⛔ $deniedMsg"
          callbackAlert = true
        } else {
          val machines = db.machineDao().getAll()
          val sos = db.sosDao().getAll()
          replyText = TelegramBotFormatter.formatControlPanel(cfg.workshopName, machines, sos, now, lang, confirmPauseAll = true)
          replyMarkup = TelegramBotFormatter.controlPanelInlineKeyboard(machines, sos, confirmPauseAll = true, lang = lang)
        }
      }

      TelegramBotCommand.PauseAllConfirm,
      TelegramBotCommand.PauseAll -> {
        if (!isAdminSender) {
          logAudit("TG_DENIED", "pause_all", "Unauthorized user ${update.senderUserId}")
          if (update.isCallback) {
            callbackToast = "⛔ $deniedMsg"
            callbackAlert = true
          } else {
            replyText = "⛔ $deniedMsg"
          }
        } else {
          val count = pauseAllFromTelegram(update.senderName, now, uk)
          if (update.isCallback) {
            callbackToast = "🛑 ${if (uk) "Зупинено верстатів" else "Остановлено станков"}: $count"
            val machines = db.machineDao().getAll()
            val sos = db.sosDao().getAll()
            replyText = TelegramBotFormatter.formatControlPanel(cfg.workshopName, machines, sos, now, lang)
            replyMarkup = TelegramBotFormatter.controlPanelInlineKeyboard(machines, sos, confirmPauseAll = false, lang = lang)
          } else {
            replyText = "🛑 <b>${if (uk) "Масова пауза виконана" else "Массовая пауза выполнена"}</b>\n${if (uk) "Зупинено верстатів" else "Остановлено станков"}: <b>$count</b>"
            replyMarkup = TelegramBotFormatter.quickNavInlineKeyboard(lang)
          }
        }
      }

      is TelegramBotCommand.AcceptSos,
      is TelegramBotCommand.AcceptSosById -> {
        val prefix =
          when (cmd) {
            is TelegramBotCommand.AcceptSos -> cmd.idPrefix
            is TelegramBotCommand.AcceptSosById -> cmd.idPrefix
            else -> ""
          }
        if (!isAdminSender) {
          logAudit("TG_DENIED", "accept_sos", "Unauthorized user ${update.senderUserId}")
          if (update.isCallback) {
            callbackToast = "⛔ $deniedMsg"
            callbackAlert = true
          } else {
            replyText = "⛔ ${if (uk) "Прийняття SOS з бота доступне лише адміністратору." else "Принятие SOS из бота доступно только администратору."}"
          }
        } else {
          val openAlerts = db.sosDao().getAll().filter { it.statusEnum == SosStatus.OPEN }
          val target =
            if (prefix.isBlank()) openAlerts.firstOrNull()
            else openAlerts.firstOrNull { it.id.endsWith(prefix, ignoreCase = true) || it.id.startsWith(prefix, ignoreCase = true) }
          if (target == null) {
            if (update.isCallback) {
              callbackToast = if (uk) "SOS вже оброблено" else "SOS уже обработан"
            } else {
              replyText = "✅ ${if (uk) "Відкритого SOS за таким ID не знайдено." else "Открытого SOS по такому ID не найдено."}"
            }
          } else {
            val reactionSec = ((now - target.createdAt) / 1000L).coerceAtLeast(0L)
            db.sosDao().upsert(
              target.copy(
                acceptedByName = "TG: ${update.senderName.ifBlank { "Admin" }}",
                acceptedAt = now,
                responseTimeSec = reactionSec,
                status = SosStatus.ACCEPTED.name,
                synced = false,
              )
            )
            logAudit("TG_SOS_ACCEPTED", target.machineName, "Прийнято через Telegram за ${FormatUtils.formatDurationShortSec(reactionSec)}")
            if (update.isCallback) {
              callbackToast = "✅ SOS ${target.machineName}: ${FormatUtils.formatDurationShortSec(reactionSec, lang)}"
              val sos = db.sosDao().getAll()
              replyText = TelegramBotFormatter.formatSosList(sos, now, lang)
              replyMarkup = TelegramBotFormatter.sosInlineKeyboard(sos, lang)
            } else {
              replyText = "✅ <b>SOS ${if (uk) "прийнято" else "принят"}</b> · ${TelegramBotFormatter.escapeHtml(target.machineName)}\n⏱ ${if (uk) "Реакція" else "Реакция"}: <b>${FormatUtils.formatDurationShortSec(reactionSec)}</b>"
              replyMarkup = TelegramBotFormatter.sosInlineKeyboard(db.sosDao().getAll(), lang)
            }
          }
        }
      }

      is TelegramBotCommand.Unknown -> {
        if (update.isCallback) {
          callbackToast = if (uk) "Невідома кнопка" else "Неизвестная кнопка"
        }
      }
    }

    if (update.isCallback && update.callbackQueryId.isNotBlank()) {
      TelegramBotClient.answerCallbackQuery(
        botToken = token,
        callbackQueryId = update.callbackQueryId,
        text = callbackToast,
        showAlert = callbackAlert,
      )
    }

    if (replyText != null) {
      if (update.isCallback && update.messageId > 0L) {
        TelegramBotClient.editMessageText(
          botToken = token,
          chatId = update.chatId,
          messageId = update.messageId,
          text = replyText,
          htmlMode = true,
          replyMarkupJson = replyMarkup ?: TelegramBotFormatter.quickNavInlineKeyboard(lang),
        )
      } else {
        TelegramBotClient.sendMessage(
          botToken = token,
          chatId = update.chatId,
          text = replyText,
          htmlMode = true,
          replyMarkupJson = replyMarkup ?: TelegramBotFormatter.replyKeyboard(lang),
        )
      }
    }
  }

  fun pushToGoogleSheets(sheetToken: String) {
    val cfg = _config.value
    viewModelScope.launch {
      val snapshot = collectSnapshot()
      when (val res = GoogleSheetsClient.pushSnapshot(cfg.googleSheetsWebhookUrl, sheetToken, snapshot)) {
        is NetworkResult.Success -> {
          logAudit("GSHEETS_SYNC", "Google Таблица", "Выгружены данные")
          emitMessage(res.data)
        }
        is NetworkResult.Error -> emitMessage(res.messageRu)
      }
    }
  }

  suspend fun buildBackupJson(): String {
    val snapshot = collectSnapshot()
    logAudit("BACKUP_EXPORT", "JSON", "Экспортирована резервная копия (PIN защищены хешем)")
    return BackupJsonCodec.snapshotToJson(snapshot).toString(2)
  }

  fun restoreBackupJson(rawJson: String) {
    val user = _currentUser.value ?: return
    if (user.roleEnum != UserRole.ADMIN) {
      emitMessage("Восстановление копии доступно только администратору")
      return
    }
    viewModelScope.launch {
      runCatching {
          val parsed = BackupJsonCodec.jsonToSnapshot(JSONObject(rawJson))
          val merged = SyncMergeEngine.merge(collectSnapshot(), parsed)
          applySnapshot(merged.snapshot)
          logAudit("BACKUP_IMPORT", "JSON", "Объединено: станков ${merged.machinesMerged}, табель ${merged.timesheetsMerged}")
          emitMessage("Копия объединена (станков: ${merged.machinesMerged}, табель: ${merged.timesheetsMerged})")
        }
        .onFailure { emitMessage("Ошибка чтения JSON-копии") }
    }
  }

  suspend fun buildTimesheetCsv(): String {
    val ym = _selectedMonth.value
    val monthIso = ym.toString()
    val user = _currentUser.value
    val canAll = currentPermissions().canViewAllTimesheets || user?.roleEnum == UserRole.ADMIN
    val emps = db.employeeDao().getAll().filter { canAll || it.id == user?.id }
    val entries = db.timesheetDao().getAll().filter { canAll || it.employeeId == user?.id }
    logAudit("EXPORT_CSV", "Табель $monthIso", "Экспорт CSV")
    return CsvExporter.buildTimesheetCsv(monthIso, emps, entries, _config.value)
  }

  suspend fun buildMachinesCsv(): String {
    logAudit("EXPORT_CSV", "Станки и брак", "Экспорт CSV")
    return CsvExporter.buildMachinesCsv(db.machineDao().getAll()) +
      "\n\n" +
      CsvExporter.buildDefectsCsv(db.defectDao().getAll())
  }

  suspend fun buildInventoryCsv(): String {
    val lang = _config.value.language
    logAudit("EXPORT_CSV", "Склад залишки", "Экспорт CSV")
    return CsvExporter.buildInventoryCsv(db.inventoryDao().getAllItems(), lang)
  }

  suspend fun buildInventoryMovementsCsv(): String {
    val lang = _config.value.language
    logAudit("EXPORT_CSV", "Склад рух", "Экспорт CSV")
    return CsvExporter.buildInventoryMovementsCsv(db.inventoryDao().getAllMovements(), lang)
  }

  suspend fun buildQualityCsv(): String {
    val lang = _config.value.language
    logAudit("EXPORT_CSV", "ОТК заміри", "Экспорт CSV")
    return CsvExporter.buildQualityCsv(db.qualityInspectionDao().getAll(), lang)
  }

  fun submitShiftChecklist(
    machine: MachineEntity,
    results: Map<String, CheckItemResult>,
    note: String,
  ) {
    val user = _currentUser.value ?: return
    val lang = _config.value.language
    viewModelScope.launch {
      val overall = ShiftChecklistHelper.computeOverallStatus(results)
      val entity =
        ShiftChecklistEntity(
          id = "chk-${UUID.randomUUID().toString().take(8)}",
          machineId = machine.id,
          machineCode = machine.code,
          operatorId = user.id,
          operatorName = user.fullName,
          overallStatus = overall,
          checksJson = ShiftChecklistHelper.encodeChecks(results),
          note = note,
          createdAt = System.currentTimeMillis(),
          synced = false,
        )
      db.shiftChecklistDao().upsert(entity)
      val label = ShiftChecklistHelper.overallLabel(overall, lang)
      logAudit("SHIFT_CHECKLIST", machine.code, "$label · ${user.fullName}${if (note.isNotBlank()) " · $note" else ""}")
      if (overall == "FAILED" || overall == "WARNING") {
        val issues =
          ShiftChecklistHelper.items
            .filter { (results[it.key] ?: CheckItemResult.OK) != CheckItemResult.OK }
            .joinToString(", ") { "${it.title(lang)} (${results[it.key]?.label(lang)})" }
        val esc = TelegramBotFormatter::escapeHtml
        val tgText =
          buildString {
            appendLine(if (overall == "FAILED") "🚨 <b>Чек-лист НЕ пройдено: ${esc(machine.code)}</b>" else "⚠️ <b>Зауваження чек-листа: ${esc(machine.code)}</b>")
            appendLine("Оператор: ${esc(user.fullName)}")
            if (issues.isNotBlank()) appendLine("Пункти: ${esc(issues)}")
            if (note.isNotBlank()) appendLine("Коментар: <i>${esc(note)}</i>")
          }
        notifyTelegramIfConfigured(_config.value.tgNotifyPause, tgText)
      }
      emitMessage(
        if (lang == AppLanguage.UK) "Чек-лист ${machine.code}: $label"
        else "Чек-лист ${machine.code}: $label"
      )
    }
  }

  fun calculatePayrollFor(employee: EmployeeEntity, month: YearMonth) =
    PayrollCalculator.calculateMonthly(
      employee = employee,
      entries = timesheets.value.filter { it.employeeId == employee.id && it.dateIso.startsWith(month.toString()) },
      config = _config.value,
    )

  private suspend fun collectSnapshot(): WorkshopSnapshot =
    WorkshopSnapshot(
      machines = db.machineDao().getAll(),
      downtimes = db.downtimeDao().getAll(),
      defects = db.defectDao().getAll(),
      sosAlerts = db.sosDao().getAll(),
      employees = db.employeeDao().getAll(),
      shiftTemplates = db.shiftTemplateDao().getAll(),
      timesheets = db.timesheetDao().getAll(),
      registrations = db.registrationDao().getAll(),
      auditLogs = db.auditDao().getRecent(200),
      productionOrders = db.productionOrderDao().getAll(),
      shiftHandovers = db.shiftHandoverDao().getAll(),
      inventoryItems = db.inventoryDao().getAllItems(),
      inventoryMovements = db.inventoryDao().getAllMovements(),
      shiftChecklists = db.shiftChecklistDao().getAll(),
      qualityInspections = db.qualityInspectionDao().getAll(),
      maintenanceTasks = db.maintenanceDao().getAll(),
      techCards = db.techCardDao().getAll(),
    )

  private suspend fun applySnapshot(snapshot: WorkshopSnapshot) {
    if (snapshot.machines.isNotEmpty()) db.machineDao().upsertAll(snapshot.machines)
    if (snapshot.downtimes.isNotEmpty()) db.downtimeDao().upsertAll(snapshot.downtimes)
    if (snapshot.defects.isNotEmpty()) db.defectDao().upsertAll(snapshot.defects)
    if (snapshot.sosAlerts.isNotEmpty()) db.sosDao().upsertAll(snapshot.sosAlerts)
    if (snapshot.employees.isNotEmpty()) db.employeeDao().upsertAll(snapshot.employees)
    if (snapshot.shiftTemplates.isNotEmpty()) db.shiftTemplateDao().upsertAll(snapshot.shiftTemplates)
    if (snapshot.timesheets.isNotEmpty()) db.timesheetDao().upsertAll(snapshot.timesheets)
    if (snapshot.registrations.isNotEmpty()) db.registrationDao().upsertAll(snapshot.registrations)
    if (snapshot.auditLogs.isNotEmpty()) db.auditDao().insertAll(snapshot.auditLogs)
    if (snapshot.productionOrders.isNotEmpty()) db.productionOrderDao().upsertAll(snapshot.productionOrders)
    if (snapshot.shiftHandovers.isNotEmpty()) db.shiftHandoverDao().upsertAll(snapshot.shiftHandovers)
    if (snapshot.inventoryItems.isNotEmpty()) db.inventoryDao().upsertAllItems(snapshot.inventoryItems)
    if (snapshot.inventoryMovements.isNotEmpty()) db.inventoryDao().insertAllMovements(snapshot.inventoryMovements)
    if (snapshot.shiftChecklists.isNotEmpty()) db.shiftChecklistDao().upsertAll(snapshot.shiftChecklists)
    if (snapshot.qualityInspections.isNotEmpty()) db.qualityInspectionDao().upsertAll(snapshot.qualityInspections)
    if (snapshot.maintenanceTasks.isNotEmpty()) db.maintenanceDao().upsertAll(snapshot.maintenanceTasks)
    if (snapshot.techCards.isNotEmpty()) db.techCardDao().upsertAll(snapshot.techCards)
  }

  private fun dispatchInstantServerAlertsAsync(
    merged: WorkshopSnapshot,
    prevMachineStatusById: Map<String, MachineStatus>,
    prevSosIds: Set<String>,
  ) {
    val newlyAlarmed =
      merged.machines.filter { m ->
        m.statusEnum == MachineStatus.ALARM && prevMachineStatusById[m.id] != MachineStatus.ALARM
      }
    val newOpenSos =
      merged.sosAlerts.filter { s ->
        s.statusEnum == SosStatus.OPEN && !prevSosIds.contains(s.id)
      }
    if (newlyAlarmed.isEmpty() && newOpenSos.isEmpty()) return

    val lang = _config.value.language
    val machinesById = merged.machines.associateBy { it.id }
    val empById = merged.employees.associateBy { it.id }
    val openDowntimesByMachine =
      merged.downtimes
        .filter { it.endedAt == null }
        .sortedByDescending { it.startedAt }
        .associateBy { it.machineId }

    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
      for (m in newlyAlarmed) {
        val dt = openDowntimesByMachine[m.id]
        CncNotificationHelper.showDowntimeAlert(
          context = getApplication(),
          notificationId = m.id.hashCode(),
          title = "🚨 ${m.code}: ${MachineStatus.ALARM.localizedLabel(lang)}",
          body = dt?.reasonLabel ?: DowntimeCatalog.labelFor(m.currentDowntimeReasonCode ?: 5, lang),
        )
        val opName = dt?.operatorName?.ifBlank { null } ?: m.assignedOperatorId?.let { empById[it]?.fullName }.orEmpty()
        dispatchServerAlarmReport(
          machine = m,
          downtime = dt,
          operatorName = opName,
          sourceLabel = if (lang == AppLanguage.UK) "LAN / PWA клієнт" else "LAN / PWA клиент",
        )
      }
      for (sos in newOpenSos) {
        CncNotificationHelper.showSosAlert(
          context = getApplication(),
          notificationId = sos.id.hashCode(),
          title = "🚨 SOS: ${sos.categoryEnum.localizedLabel(lang)}",
          body = "${sos.machineName} — ${sos.message.ifBlank { sos.requestedByName }}",
        )
        dispatchServerSosReport(
          alert = sos,
          machine = machinesById[sos.machineId],
          sourceLabel = if (lang == AppLanguage.UK) "LAN / PWA клієнт" else "LAN / PWA клиент",
        )
      }
    }
  }

  private suspend fun dispatchServerAlarmReport(
    machine: MachineEntity,
    downtime: DowntimeEventEntity?,
    operatorName: String,
    sourceLabel: String,
  ) {
    val key = "${machine.id}:${machine.updatedAt}:${machine.version}"
    if (!alarmTelegramDispatchedKeys.add(key)) return
    val cfg = _config.value
    if (cfg.telegramBotToken.isBlank()) return
    val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
    if (targetChat.isBlank()) return

    val now = System.currentTimeMillis()
    val html =
      TelegramBotFormatter.formatServerAlarmReport(
        workshopName = cfg.workshopName,
        machine = machine,
        downtime = downtime,
        operatorName = operatorName,
        nowMillis = now,
        lang = cfg.language,
        sourceLabel = sourceLabel,
      )
    val res =
      TelegramBotClient.sendMessage(
        botToken = cfg.telegramBotToken,
        chatId = targetChat,
        text = html,
        htmlMode = true,
        replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
      )
    if (res is NetworkResult.Success) {
      logAudit("TG_SERVER_ALARM", machine.code, "Мгновенный отчёт ALARM отправлен в Telegram ($sourceLabel)")
    }
  }

  private suspend fun dispatchServerSosReport(
    alert: SosAlertEntity,
    machine: MachineEntity?,
    sourceLabel: String,
  ) {
    if (!sosTelegramDispatchedIds.add(alert.id)) return
    val cfg = _config.value
    if (!cfg.tgNotifySos || cfg.telegramBotToken.isBlank()) return
    val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
    if (targetChat.isBlank()) return

    val now = System.currentTimeMillis()
    val html =
      TelegramBotFormatter.formatServerSosReport(
        workshopName = cfg.workshopName,
        alert = alert,
        machine = machine,
        nowMillis = now,
        lang = cfg.language,
        sourceLabel = sourceLabel,
      )
    val res =
      TelegramBotClient.sendMessage(
        botToken = cfg.telegramBotToken,
        chatId = targetChat,
        text = html,
        htmlMode = true,
        replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
      )
    if (res is NetworkResult.Success) {
      logAudit("TG_SERVER_SOS", alert.machineName, "Мгновенный отчёт SOS отправлен в Telegram ($sourceLabel)")
    }
  }

  private suspend fun notifyTelegramIfConfigured(isEnabled: Boolean, text: String) {
    val cfg = _config.value
    if (!isEnabled || cfg.telegramBotToken.isBlank()) return
    val targetChat = cfg.telegramChatId.ifBlank { cfg.telegramAdminId }
    if (targetChat.isBlank()) return
    TelegramBotClient.sendMessage(
      botToken = cfg.telegramBotToken,
      chatId = targetChat,
      text = text,
      htmlMode = true,
      replyMarkupJson = TelegramBotFormatter.quickNavInlineKeyboard(cfg.language),
    )
  }

  private suspend fun logAudit(action: String, target: String, details: String) {
    val user = _currentUser.value
    db.auditDao()
      .insert(
        AuditLogEntity(
          id = UUID.randomUUID().toString(),
          timestamp = System.currentTimeMillis(),
          actorId = user?.id ?: "system",
          actorName = user?.fullName ?: "Система",
          actorRole = user?.role ?: "SYSTEM",
          action = action,
          target = target,
          details = details,
        )
      )
  }

  private fun checkToolAndMaintenanceAlertsNow() {
    viewModelScope.launch {
      runCatching {
        ToolAndMaintenanceAlertCoordinator.checkAndDispatch(getApplication(), db, prefs)
      }
    }
  }

  private fun emitMessage(message: String) {
    _snackbarMessages.tryEmit(message)
  }
}
