package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PrecisionManufacturing
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppLanguage
import com.example.data.AppTab
import com.example.data.DefaultPermissions
import com.example.data.LocalStrings
import com.example.data.SosStatus
import com.example.data.SyncStateKind
import com.example.data.UserRole
import com.example.data.localizedLabel
import com.example.data.stringsFor
import com.example.domain.ShiftScheduleHelper
import com.example.ui.WorkshopViewModel
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.FloorScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MachinesScreen
import com.example.ui.screens.MandatoryPinChangeDialog
import com.example.ui.screens.QualityScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SosScreen
import com.example.ui.screens.SyncQueueDialog
import com.example.ui.screens.TechCardsScreen
import com.example.ui.screens.TimesheetScreen
import com.example.ui.theme.CncTheme
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning

class MainActivity : ComponentActivity() {
  private val vm: WorkshopViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    handlePairingIntent(intent)
    setContent {
      val config by vm.config.collectAsStateWithLifecycle()
      val strings = remember(config.language) { stringsFor(config.language) }
      CompositionLocalProvider(LocalStrings provides strings) {
        CncTheme(darkTheme = config.darkTheme) {
          CncAppRoot(vm = vm)
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    handlePairingIntent(intent)
  }

  private fun handlePairingIntent(intent: Intent?) {
    if (intent?.action == Intent.ACTION_VIEW) {
      val data = intent.data?.toString()
      if (!data.isNullOrBlank() && data.startsWith("cncwpa://", ignoreCase = true)) {
        vm.applyQrPairing(data)
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CncAppRoot(vm: WorkshopViewModel) {
  val s = LocalStrings.current
  val currentUser by vm.currentUser.collectAsStateWithLifecycle()
  val config by vm.config.collectAsStateWithLifecycle()
  val employees by vm.employees.collectAsStateWithLifecycle()
  val machines by vm.machines.collectAsStateWithLifecycle()
  val downtimes by vm.downtimes.collectAsStateWithLifecycle()
  val defects by vm.defects.collectAsStateWithLifecycle()
  val sosAlerts by vm.sosAlerts.collectAsStateWithLifecycle()
  val shiftTemplates by vm.shiftTemplates.collectAsStateWithLifecycle()
  val timesheets by vm.timesheets.collectAsStateWithLifecycle()
  val registrations by vm.registrations.collectAsStateWithLifecycle()
  val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
  val productionOrders by vm.productionOrders.collectAsStateWithLifecycle()
  val shiftHandovers by vm.shiftHandovers.collectAsStateWithLifecycle()
  val inventoryItems by vm.inventoryItems.collectAsStateWithLifecycle()
  val inventoryMovements by vm.inventoryMovements.collectAsStateWithLifecycle()
  val shiftChecklists by vm.shiftChecklists.collectAsStateWithLifecycle()
  val qualityInspections by vm.qualityInspections.collectAsStateWithLifecycle()
  val maintenanceTasks by vm.maintenanceTasks.collectAsStateWithLifecycle()
  val techCards by vm.techCards.collectAsStateWithLifecycle()
  val pendingSyncSummary by vm.pendingSyncSummary.collectAsStateWithLifecycle()
  val offlineQueueCount by vm.offlineQueueCount.collectAsStateWithLifecycle()
  val offlineQueueItems by vm.offlineQueueItems.collectAsStateWithLifecycle()
  val syncConflicts by vm.syncConflicts.collectAsStateWithLifecycle()
  val permissions by vm.permissions.collectAsStateWithLifecycle()
  val nowMillis by vm.nowMillis.collectAsStateWithLifecycle()
  val syncState by vm.syncState.collectAsStateWithLifecycle()
  val localServerStatus by vm.localServerStatus.collectAsStateWithLifecycle()
  var showSyncQueueDialog by remember { mutableStateOf(false) }
  val lastPingLatencyMs by vm.lastPingLatencyMs.collectAsStateWithLifecycle()
  val selectedMonth by vm.selectedMonth.collectAsStateWithLifecycle()
  val selectedEmployeeId by vm.selectedEmployeeIdForTimesheet.collectAsStateWithLifecycle()
  val lastEmployeeId by vm.lastEmployeeId.collectAsStateWithLifecycle()
  val loginError by vm.loginError.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  LaunchedEffect(Unit) {
    vm.snackbarMessages.collect { msg ->
      snackbarHostState.showSnackbar(msg)
    }
  }

  val user = currentUser
  if (user == null) {
    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { _ ->
      LoginScreen(
        workshopName = config.workshopName,
        language = config.language,
        onSetLanguage = vm::setLanguage,
        employees = employees,
        timesheets = timesheets,
        nowMillis = nowMillis,
        serverUrl = config.serverUrl,
        syncState = syncState,
        lastEmployeeId = lastEmployeeId,
        loginError = loginError,
        onClearError = vm::clearLoginError,
        onLogin = vm::loginWithPin,
        onApplyQrPairing = vm::applyQrPairing,
        onSyncNow = { vm.syncNow(silent = false) },
        onRegisterNewEmployee = vm::createRegistrationRequest,
      )
    }
    return
  }

  val isAdmin = user.roleEnum == UserRole.ADMIN
  val userPerm = permissions[user.roleEnum] ?: DefaultPermissions.forRole(user.roleEnum)
  val visibleTabs =
    remember(isAdmin, userPerm) {
      buildList {
        if (isAdmin || userPerm.canViewAnalytics) add(AppTab.ADMIN_DASHBOARD)
        if (isAdmin || userPerm.canViewFloor) add(AppTab.FLOOR)
        if (isAdmin || userPerm.canViewMachines) add(AppTab.MACHINES)
        if (isAdmin || userPerm.canViewInventory) add(AppTab.INVENTORY)
        if (isAdmin || userPerm.canViewQuality) add(AppTab.QUALITY)
        if (isAdmin || userPerm.canViewMachines || userPerm.canViewQuality) add(AppTab.TECH_CARDS)
        if (isAdmin || userPerm.canUseSos || userPerm.canAcceptSos) add(AppTab.SOS)
        if (isAdmin || userPerm.canViewTimesheet) add(AppTab.TIMESHEET)
        add(AppTab.SETTINGS)
      }
    }

  val openSosCount = sosAlerts.count { it.statusEnum == SosStatus.OPEN }
  val lowStockCount = remember(inventoryItems) { inventoryItems.count { it.isLowStock } }
  var currentTab by rememberSaveable(user.id) {
    mutableStateOf(
      if (isAdmin) AppTab.ADMIN_DASHBOARD
      else if (visibleTabs.contains(AppTab.FLOOR)) AppTab.FLOOR
      else visibleTabs.first()
    )
  }
  if (!visibleTabs.contains(currentTab)) {
    currentTab = visibleTabs.first()
  }

  BackHandler(enabled = currentTab != visibleTabs.first()) {
    currentTab = visibleTabs.first()
  }

  val syncRotation =
    if (syncState == SyncStateKind.SYNCING) {
      val transition = rememberInfiniteTransition(label = "syncSpin")
      val angle by
        transition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(animation = tween(900, easing = LinearEasing), repeatMode = RepeatMode.Restart),
          label = "syncAngle",
        )
      angle
    } else {
      0f
    }

  val syncTint =
    when (syncState) {
      SyncStateKind.SYNCED -> StatusRunning
      SyncStateKind.SYNCING -> MaterialTheme.colorScheme.primary
      SyncStateKind.OFFLINE_ERROR -> StatusPaused
      SyncStateKind.LOCAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  val currentWorkshopShift = remember(nowMillis / 60_000L, config.language) {
    ShiftScheduleHelper.resolveCurrentWorkshopShift(nowMillis, config.language)
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      snackbarHost = { SnackbarHost(snackbarHostState) },
      topBar = {
        Surface(
          color = MaterialTheme.colorScheme.surface,
          tonalElevation = 1.dp,
          modifier = Modifier.fillMaxWidth().statusBarsPadding(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier =
                Modifier.fillMaxWidth()
                  .heightIn(min = 48.dp)
                  .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Text(
                    text =
                      if (currentTab == AppTab.QUALITY) {
                        if (s.lang == AppLanguage.UK) "ОТК та заміри" else "ОТК и замеры"
                      } else {
                        currentTab.localizedLabel(s)
                      },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Surface(
                    shape = RoundedCornerShape(99.dp),
                    color =
                      if (currentWorkshopShift.isNight) Color(0xFF1E293B).copy(alpha = 0.85f)
                      else StatusPaused.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("topbar_shift_badge"),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                      Icon(
                        imageVector =
                          if (currentWorkshopShift.isNight) Icons.Outlined.NightsStay
                          else Icons.Outlined.WbSunny,
                        contentDescription = null,
                        tint = if (currentWorkshopShift.isNight) Color(0xFF93C5FD) else StatusPaused,
                        modifier = Modifier.size(12.dp),
                      )
                      Text(
                        text = currentWorkshopShift.headerLabel(s.lang),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (currentWorkshopShift.isNight) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                      )
                    }
                  }
                }
                Text(
                  text = "${user.fullName} · ${user.roleEnum.localizedLabel(s.lang)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              IconButton(
                onClick = { showSyncQueueDialog = true },
                modifier = Modifier.testTag("topbar_sync_button"),
              ) {
                val badgeCount = maxOf(pendingSyncSummary.total, offlineQueueCount)
                if (badgeCount > 0) {
                  BadgedBox(
                    badge = {
                      Badge(
                        containerColor = if (syncState == SyncStateKind.OFFLINE_ERROR) StatusAlarm else StatusPaused,
                      ) {
                        Text(
                          text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                        )
                      }
                    }
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.Sync,
                      contentDescription = s.syncTooltip,
                      tint = syncTint,
                      modifier = Modifier.size(20.dp).rotate(syncRotation),
                    )
                  }
                } else {
                  Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = s.syncTooltip,
                    tint = syncTint,
                    modifier = Modifier.size(20.dp).rotate(syncRotation),
                  )
                }
              }
              IconButton(
                onClick = vm::logout,
                modifier = Modifier.testTag("topbar_lock_button"),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Lock,
                  contentDescription = s.switchUser,
                  modifier = Modifier.size(20.dp),
                )
              }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
          }
        }
      },
      bottomBar = {
        if (!useRail) {
          ScrollableBottomNavBar(
            tabs = visibleTabs,
            currentTab = currentTab,
            openSosCount = openSosCount,
            lowStockCount = lowStockCount,
            onSelectTab = { currentTab = it },
          )
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            modifier = Modifier.fillMaxHeight().navigationBarsPadding().verticalScroll(rememberScrollState()),
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            visibleTabs.forEach { tab ->
              val selected = currentTab == tab
              NavigationRailItem(
                selected = selected,
                onClick = { currentTab = tab },
                modifier = Modifier.testTag("rail_${tab.route}"),
                icon = {
                  TabIconWithBadge(
                    tab = tab,
                    selected = selected,
                    openSosCount = openSosCount,
                    lowStockCount = lowStockCount,
                  )
                },
                label = { Text(tab.localizedLabel(s), maxLines = 1) },
              )
            }
          }
        }

        Box(
          modifier = Modifier.weight(1f).fillMaxHeight(),
          contentAlignment = Alignment.TopCenter,
        ) {
          Column(modifier = Modifier.fillMaxSize().widthIn(max = 960.dp)) {
            val queueDisplayCount = maxOf(pendingSyncSummary.total, offlineQueueCount)
            if (syncState == SyncStateKind.OFFLINE_ERROR || (config.serverUrl.isNotBlank() && queueDisplayCount > 0)) {
              val uk = s.lang == AppLanguage.UK
              val isErr = syncState == SyncStateKind.OFFLINE_ERROR
              Surface(
                color = (if (isErr) StatusAlarm else StatusPaused).copy(alpha = 0.14f),
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { showSyncQueueDialog = true }
                    .testTag("offline_sync_banner"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text =
                      buildString {
                        if (isErr) {
                          append(if (uk) "Офлайн · у черзі: $queueDisplayCount" else "Офлайн · в очереди: $queueDisplayCount")
                        } else {
                          append(if (uk) "Очікує синхронізації: $queueDisplayCount" else "Ожидает синхронизации: $queueDisplayCount")
                        }
                        if (syncConflicts.isNotEmpty()) {
                          append(if (uk) " · конфл.: ${syncConflicts.size}" else " · конфл.: ${syncConflicts.size}")
                        }
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isErr) StatusAlarm else StatusPaused,
                  )
                  Text(
                    text = if (uk) "Журнал" else "Журнал",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isErr) StatusAlarm else StatusPaused,
                  )
                }
              }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
              when (currentTab) {
                AppTab.ADMIN_DASHBOARD ->
                  AdminDashboardScreen(
                    machines = machines,
                    downtimes = downtimes,
                    defects = defects,
                    sosAlerts = sosAlerts,
                    employees = employees,
                    timesheets = timesheets,
                    shiftHandovers = shiftHandovers,
                    selectedMonth = selectedMonth,
                    config = config,
                    nowMillis = nowMillis,
                    syncState = syncState,
                    lastPingLatencyMs = lastPingLatencyMs,
                    autoSyncIntervalSec = config.autoSyncIntervalSec,
                    onSetAutoSync = vm::setAutoSyncInterval,
                    onSetBackgroundMonitor = vm::setBackgroundMonitorEnabled,
                    onRecordHandover = vm::recordShiftHandover,
                    onSyncNow = { vm.syncNow(silent = false) },
                    onAcceptSos = vm::acceptSosAlert,
                    onResolveSos = vm::resolveSosAlert,
                    onStartMachine = vm::startOrResumeMachine,
                    onQuickPauseMachine = { m -> vm.pauseMachineWithReason(m, 11, "Адмін-панель", false) },
                    onPauseAllConfirm = vm::pauseAllRunningMachines,
                    orders = productionOrders,
                    maintenanceTasks = maintenanceTasks,
                    onCompleteMaintenanceTask = vm::completeMaintenanceTask,
                    inventoryItems = inventoryItems,
                    inventoryMovements = inventoryMovements,
                    onSendToolWearTelegram = vm::sendToolWearReportToTelegram,
                    isAdmin = isAdmin,
                    canControlAllMachines = isAdmin || userPerm.canControlAllMachines,
                  )
                AppTab.FLOOR ->
                  FloorScreen(
                    workshopName = config.workshopName,
                    machines = machines,
                    sosAlerts = sosAlerts,
                    nowMillis = nowMillis,
                    userRole = user.roleEnum,
                    canAcceptSos = userPerm.canAcceptSos,
                    onAcceptSos = vm::acceptSosAlert,
                    onOpenSosTab = { currentTab = AppTab.SOS },
                    onOpenMachinesTab = { currentTab = AppTab.MACHINES },
                    onPauseAllConfirm = vm::pauseAllRunningMachines,
                    onSyncClick = { vm.syncNow(silent = false) },
                    employees = employees,
                    timesheets = timesheets,
                    inventoryItems = inventoryItems,
                    canPauseAll = isAdmin || userPerm.canControlAllMachines,
                    canControl = vm::canControlMachine,
                    canReportScrap = isAdmin || userPerm.canReportScrap,
                    onStartMachine = vm::startOrResumeMachine,
                    onPauseMachineWithReason = vm::pauseMachineWithReason,
                    onReportDefect = vm::reportDefect,
                  )
                AppTab.MACHINES ->
                  MachinesScreen(
                    machines = machines,
                    downtimes = downtimes,
                    defects = defects,
                    orders = productionOrders,
                    inventoryItems = inventoryItems,
                    checklists = shiftChecklists,
                    maintenanceTasks = maintenanceTasks,
                    employees = employees,
                    currentUser = user,
                    nowMillis = nowMillis,
                    canControl = vm::canControlMachine,
                    canReportScrap = userPerm.canReportScrap,
                    onStart = vm::startOrResumeMachine,
                    onStartSetup = vm::startMachineSetup,
                    onSaveSetupCard = vm::saveMachineSetupCard,
                    onPauseWithReason = vm::pauseMachineWithReason,
                    onAdjustQty = vm::adjustCompletedQty,
                    onReloadBar = vm::reloadBarStock,
                    onQuickEnableBar = vm::quickEnableBarStock,
                    onToggleAutoPauseBar = vm::toggleAutoPauseBar,
                    onReportDefect = vm::reportDefect,
                    onSaveMachine = vm::saveMachine,
                    onDeleteMachine = vm::deleteMachine,
                    onAddOrder = vm::addProductionOrder,
                    onActivateOrder = vm::activateProductionOrder,
                    onPromoteNextOrder = vm::completeAndPromoteNextOrder,
                    onDeleteOrder = vm::deleteProductionOrder,
                    onSubmitChecklist = vm::submitShiftChecklist,
                    onQuickIssueInventory = vm::recordInventoryMovement,
                    onSaveMaintenanceTask = vm::saveMaintenanceTask,
                    onCompleteMaintenanceTask = vm::completeMaintenanceTask,
                    onDeleteMaintenanceTask = vm::deleteMaintenanceTask,
                    canUseSos = isAdmin || userPerm.canUseSos,
                    onCreateSos = vm::createSosAlert,
                    onSendMachineTelegram = vm::sendMachineReportToTelegram,
                  )
                AppTab.INVENTORY ->
                  InventoryScreen(
                    items = inventoryItems,
                    movements = inventoryMovements,
                    employees = employees,
                    machines = machines,
                    currentUser = user,
                    canEditStock = isAdmin || userPerm.canManageInventory,
                    onSaveItem = vm::saveInventoryItem,
                    onDeleteItem = vm::deleteInventoryItem,
                    onRecordMovement = vm::recordInventoryMovement,
                    onBuildInventoryCsv = vm::buildInventoryCsv,
                    onBuildMovementsCsv = vm::buildInventoryMovementsCsv,
                    onImportInventoryCsv = vm::importInventoryCsv,
                    onImportMovementsCsv = vm::importInventoryMovementsCsv,
                  )
                AppTab.QUALITY ->
                  QualityScreen(
                    machines = machines,
                    inspections = qualityInspections,
                    defects = defects,
                    inventoryItems = inventoryItems,
                    canInspectQuality = isAdmin || userPerm.canInspectQuality,
                    canReportScrap = isAdmin || userPerm.canReportScrap,
                    onSaveInspection = vm::saveQualityInspection,
                    onReportDefect = vm::reportDefect,
                    onSendDefectPhotoTelegram = vm::sendDefectPhotoTelegram,
                    onSendInspectionTelegram = vm::sendInspectionTelegram,
                    onBuildQualityCsv = vm::buildQualityCsv,
                    nowMillis = nowMillis,
                  )
                AppTab.TECH_CARDS ->
                  TechCardsScreen(
                    techCards = techCards,
                    machines = machines,
                    orders = productionOrders,
                    canEdit =
                      isAdmin ||
                        user.roleEnum == UserRole.OPERATOR ||
                        user.roleEnum == UserRole.QC_INSPECTOR ||
                        user.roleEnum == UserRole.SETTER,
                    canApplyToMachine = { m -> isAdmin || vm.canControlMachine(m) },
                    onSaveTechCard = vm::saveTechCard,
                    onDeleteTechCard = vm::deleteTechCard,
                    onApplyToMachine = vm::applyTechCardToMachine,
                  )
                AppTab.SOS ->
                  SosScreen(
                    machines = machines,
                    sosAlerts = sosAlerts,
                    nowMillis = nowMillis,
                    canUseSos = userPerm.canUseSos,
                    canAcceptSos = userPerm.canAcceptSos,
                    userRole = user.roleEnum,
                    onCreateSos = vm::createSosAlert,
                    onAcceptSos = vm::acceptSosAlert,
                    onResolveSos = vm::resolveSosAlert,
                  )
                AppTab.TIMESHEET ->
                  TimesheetScreen(
                    currentUser = user,
                    employees = employees,
                    shiftTemplates = shiftTemplates,
                    timesheets = timesheets,
                    config = config,
                    selectedMonth = selectedMonth,
                    selectedEmployeeId = selectedEmployeeId,
                    canViewAll = userPerm.canViewAllTimesheets,
                    canEdit = userPerm.canEditTimesheet,
                    canExport = userPerm.canExportReports,
                    onShiftMonth = vm::shiftMonth,
                    onSelectEmployee = vm::selectTimesheetEmployee,
                    onAddShiftTemplate = vm::addShiftTemplate,
                    onSaveEntry = vm::saveTimesheetEntry,
                    onDeleteEntry = vm::deleteTimesheetEntry,
                    onFillRange = vm::fillTimesheetRange,
                    onBuildCsv = vm::buildTimesheetCsv,
                    machines = machines,
                    onAssignEmployeeBrigade = vm::assignEmployeeShiftBrigade,
                    onAssignEmployeesToDate = vm::assignEmployeesToShiftForDate,
                    onCopyPreviousDay = vm::copyPreviousTimesheetDay,
                    onSaveEmployee = vm::saveEmployee,
                    onAutoDistributeBrigades = vm::autoDistributeEmployeesToShifts,
                    onDeleteEntryByEmpDate = vm::deleteTimesheetEntryByEmployeeDate,
                    onFillCycleWindow = vm::fillWindowByBrigadeCycle,
                  )
                AppTab.SETTINGS ->
                  SettingsScreen(
                    currentUser = user,
                    employees = employees,
                    machines = machines,
                    registrations = registrations,
                    auditLogs = auditLogs,
                    permissions = permissions,
                    config = config,
                    onSaveConfig = vm::saveConfig,
                    onSetLanguage = vm::setLanguage,
                    onSetAutoSync = vm::setAutoSyncInterval,
                    onSetBackgroundMonitor = vm::setBackgroundMonitorEnabled,
                    onTestLocalNotification = vm::sendTestLocalNotification,
                    onApplyQrPairing = vm::applyQrPairing,
                    onToggleTheme = vm::toggleTheme,
                    onChangeOwnPin = vm::changeOwnPin,
                    onPingServer = vm::pingServer,
                    onSyncNow = { vm.syncNow(silent = false) },
                    onTestTelegram = vm::testTelegram,
                    onSendShiftReportTelegram = vm::sendShiftReportToTelegram,
                    onPushGoogleSheets = vm::pushToGoogleSheets,
                    onImportRegistrationJson = vm::importRegistrationFile,
                    onApproveRegistration = vm::approveRegistrationRequest,
                    onRejectRegistration = vm::rejectRegistrationRequest,
                    onSaveEmployee = vm::saveEmployee,
                    onDeleteEmployee = vm::deleteEmployee,
                    onUpdateRolePermission = vm::updateRolePermission,
                    onBuildBackupJson = vm::buildBackupJson,
                    onRestoreBackupJson = vm::restoreBackupJson,
                    onBuildTimesheetCsv = vm::buildTimesheetCsv,
                    onBuildMachinesCsv = vm::buildMachinesCsv,
                    onBuildInventoryCsv = vm::buildInventoryCsv,
                    onBuildInventoryMovementsCsv = vm::buildInventoryMovementsCsv,
                    localServerStatus = localServerStatus,
                    onSetLocalServerEnabled = vm::setLocalServerEnabled,
                    onRegenerateLocalServerKey = vm::regenerateLocalServerKey,
                    onSendLocalServerQrTelegram = { vm.sendLocalServerQrToTelegram(manual = true) },
                    onSetupTelegramMenu = vm::setupTelegramBotMenu,
                    onSendDailyDigestTelegram = vm::sendDailyShiftDigestToTelegram,
                    onLogout = vm::logout,
                  )
              }
            }
          }
        }
      }
    }
  }

  if (showSyncQueueDialog) {
    SyncQueueDialog(
      syncState = syncState,
      serverConfigured = config.serverUrl.isNotBlank(),
      lastSyncAt = config.lastSyncAt,
      summary = pendingSyncSummary,
      lastPingLatencyMs = lastPingLatencyMs,
      offlineQueueCount = offlineQueueCount,
      offlineQueueItems = offlineQueueItems,
      conflicts = syncConflicts,
      onSyncNow = { vm.syncNow(silent = false) },
      onPingServer = vm::pingServer,
      onClearConflicts = vm::clearSyncConflicts,
      onDismiss = { showSyncQueueDialog = false },
    )
  }

  if (user.mustChangePin) {
    MandatoryPinChangeDialog(
      employeeName = user.fullName,
      onConfirmChange = vm::changeOwnPin,
    )
  }
}

@Composable
private fun ScrollableBottomNavBar(
  tabs: List<AppTab>,
  currentTab: AppTab,
  openSosCount: Int,
  lowStockCount: Int,
  onSelectTab: (AppTab) -> Unit,
) {
  val s = LocalStrings.current
  Surface(
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 2.dp,
    modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars),
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        tabs.forEach { tab ->
          val isSelected = currentTab == tab
          val contentColor =
            if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
          val labelColor =
            if (isSelected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant
          val indicatorColor =
            if (isSelected) MaterialTheme.colorScheme.secondaryContainer
            else Color.Transparent

          Column(
            modifier =
              Modifier.widthIn(min = 60.dp)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Tab, onClick = { onSelectTab(tab) })
                .semantics { selected = isSelected }
                .padding(horizontal = 5.dp, vertical = 2.dp)
                .testTag("nav_${tab.route}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Box(
              modifier =
                Modifier.width(44.dp)
                  .height(24.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(indicatorColor),
              contentAlignment = Alignment.Center,
            ) {
              CompositionLocalProvider(LocalContentColor provides contentColor) {
                TabIconWithBadge(
                  tab = tab,
                  selected = isSelected,
                  openSosCount = openSosCount,
                  lowStockCount = lowStockCount,
                )
              }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
              text = tab.localizedLabel(s),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
              color = labelColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TabIconWithBadge(
  tab: AppTab,
  selected: Boolean,
  openSosCount: Int,
  lowStockCount: Int,
) {
  val s = LocalStrings.current
  val icon: ImageVector =
    when (tab) {
      AppTab.ADMIN_DASHBOARD -> if (selected) Icons.Filled.AdminPanelSettings else Icons.Outlined.AdminPanelSettings
      AppTab.FLOOR -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
      AppTab.MACHINES -> if (selected) Icons.Filled.PrecisionManufacturing else Icons.Outlined.PrecisionManufacturing
      AppTab.INVENTORY -> if (selected) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2
      AppTab.QUALITY -> if (selected) Icons.Filled.FactCheck else Icons.Outlined.FactCheck
      AppTab.TECH_CARDS -> if (selected) Icons.Filled.MenuBook else Icons.Outlined.MenuBook
      AppTab.SOS -> if (selected) Icons.Filled.ReportProblem else Icons.Outlined.ReportProblem
      AppTab.TIMESHEET -> if (selected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
      AppTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
    }
  when {
    tab == AppTab.SOS && openSosCount > 0 ->
      BadgedBox(
        badge = {
          Badge(containerColor = StatusAlarm) {
            Text(openSosCount.toString())
          }
        }
      ) {
        Icon(icon, contentDescription = tab.localizedLabel(s))
      }
    tab == AppTab.INVENTORY && lowStockCount > 0 ->
      BadgedBox(
        badge = {
          Badge(containerColor = StatusPaused) {
            Text(lowStockCount.toString())
          }
        }
      ) {
        Icon(icon, contentDescription = tab.localizedLabel(s))
      }
    else -> Icon(icon, contentDescription = tab.localizedLabel(s))
  }
}
