package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeCatalog
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.MaintenanceTaskEntity
import com.example.data.ProductionOrderEntity
import com.example.data.ShiftHandoverEntity
import com.example.data.SosAlertEntity
import com.example.data.SosStatus
import com.example.data.SyncStateKind
import com.example.data.TimesheetEntryEntity
import com.example.data.WorkshopConfig
import com.example.data.labelFor
import com.example.data.localizedLabel
import com.example.data.localizedShort
import com.example.domain.FormatUtils
import com.example.domain.MaintenanceStatus
import com.example.domain.PlanningAndMaintenanceEngine
import com.example.domain.ShiftScheduleHelper
import com.example.domain.SmedLevel
import com.example.service.CncNotificationHelper
import java.time.YearMonth
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.machineStatusBg
import com.example.ui.components.machineStatusColor
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusIdle
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSetup

private enum class AdminDashMode { LIVE, ANALYTICS, HANDOVER }

/**
 * Real-time Administrative Monitoring Dashboard with 3 modes:
 * - LIVE: real-time heartbeat, plan radial arc, SOS SLA alerts, status distribution & controls
 * - ANALYTICS: OEE, 11-reason Downtime Pareto, Scrap analysis, Payroll comparison in UAH
 * - HANDOVER: Shift handover/acceptance log with KPI snapshot and operator comments
 */
@Composable
fun AdminDashboardScreen(
  machines: List<MachineEntity>,
  downtimes: List<DowntimeEventEntity>,
  defects: List<DefectRecordEntity>,
  sosAlerts: List<SosAlertEntity>,
  employees: List<EmployeeEntity>,
  timesheets: List<TimesheetEntryEntity>,
  shiftHandovers: List<ShiftHandoverEntity>,
  selectedMonth: YearMonth,
  config: WorkshopConfig,
  nowMillis: Long,
  syncState: SyncStateKind,
  lastPingLatencyMs: Long?,
  autoSyncIntervalSec: Int,
  onSetAutoSync: (Int) -> Unit,
  onSetBackgroundMonitor: (Boolean) -> Unit,
  onRecordHandover: (shiftLabel: String, handoverToName: String, note: String) -> Unit,
  onSyncNow: () -> Unit,
  onAcceptSos: (SosAlertEntity) -> Unit,
  onResolveSos: (SosAlertEntity) -> Unit,
  onStartMachine: (MachineEntity) -> Unit,
  onQuickPauseMachine: (MachineEntity) -> Unit,
  onPauseAllConfirm: () -> Unit,
  orders: List<ProductionOrderEntity> = emptyList(),
  maintenanceTasks: List<MaintenanceTaskEntity> = emptyList(),
  onCompleteMaintenanceTask: ((MaintenanceTaskEntity, MachineEntity?, String) -> Unit)? = null,
  inventoryItems: List<com.example.data.InventoryItemEntity> = emptyList(),
  inventoryMovements: List<com.example.data.InventoryMovementEntity> = emptyList(),
  onSendToolWearTelegram: (() -> Unit)? = null,
  isAdmin: Boolean = true,
  canControlAllMachines: Boolean = true,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  var mode by remember { mutableStateOf(AdminDashMode.LIVE) }
  val empMap = remember(employees) { employees.associateBy { it.id } }
  var showPauseAllDialog by remember { mutableStateOf(false) }

  var selectedWorkshop by remember { mutableStateOf<String?>(null) }
  var selectedStatus by remember { mutableStateOf<MachineStatus?>(null) }
  var selectedShift by remember { mutableStateOf<String?>(null) }

  val todayIso = remember(nowMillis / 60_000L) { ShiftScheduleHelper.dateIsoFromMillis(nowMillis) }
  val workshops = remember(machines) {
    machines.map { it.workshop.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val shiftLabels = remember(machines, empMap, timesheets, todayIso) {
    ShiftScheduleHelper.availableShiftLabels(machines, empMap, timesheets, todayIso)
  }
  val hasUnassigned = remember(machines, empMap) {
    machines.any { it.assignedOperatorId.isNullOrBlank() || empMap[it.assignedOperatorId] == null }
  }
  val hasActiveFilter = selectedWorkshop != null || selectedStatus != null || selectedShift != null

  val filteredMachines =
    remember(machines, empMap, timesheets, todayIso, selectedWorkshop, selectedStatus, selectedShift) {
      ShiftScheduleHelper.filterMachinesRealtime(
        machines = machines,
        empMap = empMap,
        timesheets = timesheets,
        dateIso = todayIso,
        workshopFilter = selectedWorkshop,
        statusFilter = selectedStatus,
        shiftFilter = selectedShift,
      )
    }
  val filteredIds = remember(filteredMachines) { filteredMachines.map { it.id }.toSet() }
  val allowControl = isAdmin || canControlAllMachines

  val notifPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) onSetBackgroundMonitor(true)
    }

  val totalTarget = filteredMachines.sumOf { it.targetQty.coerceAtLeast(0) }
  val totalDone = filteredMachines.sumOf { it.completedQty.coerceAtLeast(0) }
  val totalScrap = filteredMachines.sumOf { it.scrapQty.coerceAtLeast(0) }
  val planFraction = if (totalTarget <= 0) 0f else (totalDone.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f)
  val scrapRatePct = if ((totalDone + totalScrap) <= 0) 0.0 else (totalScrap.toDouble() / (totalDone + totalScrap).toDouble()) * 100.0

  val runningCount = filteredMachines.count { it.statusEnum == MachineStatus.RUNNING }
  val setupCount = filteredMachines.count { it.statusEnum == MachineStatus.SETUP }
  val pausedCount = filteredMachines.count { it.statusEnum == MachineStatus.PAUSED }
  val idleCount = filteredMachines.count { it.statusEnum == MachineStatus.IDLE }
  val alarmCount = filteredMachines.count { it.statusEnum == MachineStatus.ALARM }
  val utilizationPct = if (filteredMachines.isEmpty()) 0 else ((runningCount.toFloat() / filteredMachines.size.toFloat()) * 100).toInt()

  val activeSos =
    remember(sosAlerts, hasActiveFilter, filteredIds) {
      sosAlerts
        .filter { it.statusEnum != SosStatus.RESOLVED && (!hasActiveFilter || filteredIds.contains(it.machineId)) }
        .sortedBy { it.createdAt }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item {
        FilterChip(
          selected = mode == AdminDashMode.LIVE,
          onClick = { mode = AdminDashMode.LIVE },
          leadingIcon = { Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "LIVE" else "LIVE") },
          modifier = Modifier.testTag("admin_mode_live"),
        )
      }
      item {
        FilterChip(
          selected = mode == AdminDashMode.ANALYTICS,
          onClick = { mode = AdminDashMode.ANALYTICS },
          leadingIcon = { Icon(Icons.Outlined.Assessment, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Аналітика" else "Аналитика") },
          modifier = Modifier.testTag("admin_mode_analytics"),
        )
      }
      item {
        FilterChip(
          selected = mode == AdminDashMode.HANDOVER,
          onClick = { mode = AdminDashMode.HANDOVER },
          leadingIcon = { Icon(Icons.Outlined.AssignmentTurnedIn, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Зміна" else "Смена") },
          modifier = Modifier.testTag("admin_mode_handover"),
        )
      }
      item {
        FilterChip(
          selected = config.backgroundMonitorEnabled,
          onClick = {
            if (config.backgroundMonitorEnabled) {
              onSetBackgroundMonitor(false)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CncNotificationHelper.hasNotificationPermission(context)) {
              notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              onSetBackgroundMonitor(true)
            }
          },
          leadingIcon = {
            Icon(
              imageVector = if (config.backgroundMonitorEnabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = if (config.backgroundMonitorEnabled) StatusRunning else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          },
          label = { Text(if (uk) "Фон SOS" else "Фон SOS") },
          modifier = Modifier.testTag("admin_bg_monitor_chip"),
        )
      }
    }

    when (mode) {
      AdminDashMode.ANALYTICS -> {
        AdminAnalyticsList(
          machines = machines,
          downtimes = downtimes,
          defects = defects,
          employees = employees,
          timesheets = timesheets,
          selectedMonth = selectedMonth,
          config = config,
          nowMillis = nowMillis,
          inventoryItems = inventoryItems,
          inventoryMovements = inventoryMovements,
          maintenanceTasks = maintenanceTasks,
          onSendToolWearTelegram = onSendToolWearTelegram,
        )
      }
      AdminDashMode.HANDOVER -> {
        AdminShiftHandoverList(
          handovers = shiftHandovers,
          machines = machines,
          employees = employees,
          onRecordHandover = onRecordHandover,
        )
      }
      AdminDashMode.LIVE -> {
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
    // 1. Live Heartbeat Header & Auto-Refresh Controls
    item {
      IndustrialCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              StatusPill(
                label = s.adminDashLive,
                color = if (syncState == SyncStateKind.OFFLINE_ERROR) StatusPaused else StatusRunning,
                backgroundColor = if (syncState == SyncStateKind.OFFLINE_ERROR) LocalCncColors.current.pausedBg else LocalCncColors.current.runningBg,
                pulsing = true,
              )
              Text(
                text = s.adminDashTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                "${s.adminDashRefreshed}: ${FormatUtils.formatTimeSec(nowMillis)}" +
                  (if (lastPingLatencyMs != null) " · ${s.adminDashLatency}: ${lastPingLatencyMs} мс" else ""),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = onSyncNow, modifier = Modifier.testTag("admin_dash_refresh_btn")) {
            Icon(Icons.Outlined.Sync, contentDescription = s.syncTooltip, tint = MaterialTheme.colorScheme.primary)
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = "${s.adminDashAutoRefresh}:",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(0, 30, 60, 300)) { sec ->
              FilterChip(
                selected = autoSyncIntervalSec == sec,
                onClick = { onSetAutoSync(sec) },
                label = { Text(if (sec == 0) s.autoSyncOff else if (sec < 60) "${sec}с" else "${sec / 60}м") },
                modifier = Modifier.testTag("auto_sync_$sec"),
              )
            }
          }
        }
      }
    }

    // 1b. Real-Time Workshop / Status / Operator Shift Filters
    item {
      IndustrialCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              if (uk) "Фільтр верстатів (${filteredMachines.size}/${machines.size})"
              else "Фильтр станков (${filteredMachines.size}/${machines.size})",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          if (hasActiveFilter) {
            TextButton(
              onClick = {
                selectedWorkshop = null
                selectedStatus = null
                selectedShift = null
              },
              modifier = Modifier.testTag("admin_reset_filters_btn"),
            ) {
              Text(if (uk) "Скинути" else "Сбросить")
            }
          }
        }
        if (workshops.size > 1) {
          Spacer(Modifier.height(4.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = selectedWorkshop == null,
                onClick = { selectedWorkshop = null },
                label = { Text(if (uk) "Усі цехи" else "Все цеха") },
                modifier = Modifier.testTag("admin_filter_ws_all"),
              )
            }
            items(workshops) { ws ->
              FilterChip(
                selected = selectedWorkshop == ws,
                onClick = { selectedWorkshop = if (selectedWorkshop == ws) null else ws },
                label = { Text(ws) },
                modifier = Modifier.testTag("admin_filter_ws_${ws.replace(" ", "_")}"),
              )
            }
          }
        }
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedStatus == null,
              onClick = { selectedStatus = null },
              label = { Text(if (uk) "Статус: усі" else "Статус: все") },
              modifier = Modifier.testTag("admin_filter_status_all"),
            )
          }
          items(MachineStatus.entries) { st ->
            FilterChip(
              selected = selectedStatus == st,
              onClick = { selectedStatus = if (selectedStatus == st) null else st },
              label = { Text(st.localizedShort(s.lang)) },
              modifier = Modifier.testTag("admin_filter_status_${st.name.lowercase()}"),
            )
          }
        }
        if (shiftLabels.isNotEmpty() || hasUnassigned) {
          Spacer(Modifier.height(4.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = selectedShift == null,
                onClick = { selectedShift = null },
                label = { Text(if (uk) "Зміна: усі" else "Смена: все") },
                modifier = Modifier.testTag("admin_filter_shift_all"),
              )
            }
            items(shiftLabels) { lbl ->
              FilterChip(
                selected = selectedShift == lbl,
                onClick = { selectedShift = if (selectedShift == lbl) null else lbl },
                label = { Text("${if (uk) "Зміна" else "Смена"} $lbl") },
                modifier = Modifier.testTag("admin_filter_shift_$lbl"),
              )
            }
            if (hasUnassigned) {
              item {
                FilterChip(
                  selected = selectedShift == ShiftScheduleHelper.SHIFT_UNASSIGNED_KEY,
                  onClick = {
                    selectedShift =
                      if (selectedShift == ShiftScheduleHelper.SHIFT_UNASSIGNED_KEY) null
                      else ShiftScheduleHelper.SHIFT_UNASSIGNED_KEY
                  },
                  label = { Text(s.unassigned) },
                  modifier = Modifier.testTag("admin_filter_shift_unassigned"),
                )
              }
            }
          }
        }
      }
    }

    // 2. Plan Completion Hero Arc + KPIs
    item {
      IndustrialCard {
        SectionHeader(title = s.adminDashPlanTitle, subtitle = s.adminDashPlanSubtitle)
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Box(modifier = Modifier.size(116.dp), contentAlignment = Alignment.Center) {
            val track = MaterialTheme.colorScheme.surfaceVariant
            val arcColor =
              when {
                planFraction >= 0.75f -> StatusRunning
                planFraction >= 0.45f -> StatusPaused
                else -> MaterialTheme.colorScheme.primary
              }
            Canvas(modifier = Modifier.fillMaxSize()) {
              drawArc(
                color = track,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round),
              )
              drawArc(
                color = arcColor,
                startAngle = 135f,
                sweepAngle = 270f * planFraction,
                useCenter = false,
                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round),
              )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              MonoValue(
                text = "${(planFraction * 100).toInt()}%",
                color = arcColor,
                fontSizeSp = 24,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "$totalDone/$totalTarget",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminMetricRow(s.adminDashUtilization, "$utilizationPct% ($runningCount/${filteredMachines.size})", StatusRunning)
            AdminMetricRow(s.doneParts, "$totalDone ${s.pcs}", MaterialTheme.colorScheme.primary)
            AdminMetricRow(s.adminDashScrapRate, "${"%.1f".format(scrapRatePct)}% ($totalScrap ${s.pcs})", if (totalScrap > 0) StatusAlarm else StatusRunning)
          }
        }
        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))

        // Stacked Status Distribution Bar
        Text(text = s.adminDashStatusDist, style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        StatusDistributionBar(
          running = runningCount,
          setup = setupCount,
          paused = pausedCount,
          idle = idleCount,
          alarm = alarmCount,
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          LegendDot(MachineStatus.RUNNING.localizedShort(s.lang), runningCount, StatusRunning)
          LegendDot(MachineStatus.SETUP.localizedShort(s.lang), setupCount, StatusSetup)
          LegendDot(MachineStatus.PAUSED.localizedShort(s.lang), pausedCount, StatusPaused)
          LegendDot(MachineStatus.IDLE.localizedShort(s.lang), idleCount, StatusIdle)
          LegendDot(MachineStatus.ALARM.localizedShort(s.lang), alarmCount, StatusAlarm)
        }
      }
    }

    // 2b. SMED Setup Control, Moto-Hour Maintenance Alerts & Order ETA Forecast
    item {
      val smedSummary = remember(filteredMachines, nowMillis / 10_000L) {
        PlanningAndMaintenanceEngine.evaluateWorkshopSmed(filteredMachines, nowMillis)
      }
      val evaluatedMaint = remember(maintenanceTasks, filteredMachines, nowMillis / 30_000L) {
        PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
          tasks = maintenanceTasks.filter { filteredIds.contains(it.machineId) },
          machines = filteredMachines,
          nowMillis = nowMillis,
        )
      }
      val maintSummary = remember(evaluatedMaint) {
        PlanningAndMaintenanceEngine.summarizeWorkshopMaintenance(evaluatedMaint)
      }
      val etaList = remember(filteredMachines, orders, nowMillis / 15_000L) {
        filteredMachines.mapNotNull { m ->
          PlanningAndMaintenanceEngine.computeOrderEta(
            machine = m,
            ordersForMachine = orders.filter { it.machineId == m.id },
            nowMillis = nowMillis,
          ).takeIf { it.activeEtaMillis != null || it.queuedCount > 0 }
        }
      }
      val machineLookup = remember(filteredMachines) { filteredMachines.associateBy { it.id } }

      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // SMED & Preventive Maintenance Card
        IndustrialCard(
          borderColor =
            when {
              maintSummary.overdueCount > 0 || smedSummary.exceededCount > 0 -> StatusAlarm.copy(alpha = 0.5f)
              maintSummary.dueSoonCount > 0 || smedSummary.activeSetupMachines.isNotEmpty() -> StatusPaused.copy(alpha = 0.45f)
              else -> null
            },
          modifier = Modifier.testTag("admin_smed_maint_summary"),
        ) {
          SectionHeader(
            title = if (uk) "SMED-наладка та ТО по мотогодинах" else "SMED-наладка и ТО по моточасам",
            subtitle =
              if (uk) "Контроль переналадок та регламентів обслуговування"
              else "Контроль переналадок и регламентов обслуживания",
          )
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AdminBadgeStat(
              label = if (uk) "У наладці" else "В наладке",
              value = smedSummary.activeSetupMachines.size.toString(),
              color = StatusSetup,
              modifier = Modifier.weight(1f),
            )
            AdminBadgeStat(
              label = if (uk) "ТО простр." else "ТО проср.",
              value = maintSummary.overdueCount.toString(),
              color = if (maintSummary.overdueCount > 0) StatusAlarm else StatusRunning,
              modifier = Modifier.weight(1f),
            )
            AdminBadgeStat(
              label = if (uk) "Скоро ТО" else "Скоро ТО",
              value = maintSummary.dueSoonCount.toString(),
              color = if (maintSummary.dueSoonCount > 0) StatusPaused else StatusRunning,
              modifier = Modifier.weight(1f),
            )
          }

          if (smedSummary.activeSetupMachines.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Outlined.Timer, contentDescription = null, tint = StatusSetup, modifier = Modifier.size(16.dp))
              Text(
                text = if (uk) "Активні наладки SMED" else "Активные наладки SMED",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(Modifier.height(6.dp))
            smedSummary.activeSetupMachines.forEach { ev ->
              val m = machineLookup[ev.machineId]
              val smedCol =
                when (ev.level) {
                  SmedLevel.EXCEEDED -> StatusAlarm
                  SmedLevel.WARNING -> StatusPaused
                  SmedLevel.NORMAL -> StatusSetup
                }
              val minUnit = if (uk) "хв" else "мин"
              Column(modifier = Modifier.padding(vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${ev.machineCode}" + (if (!m?.programNumber.isNullOrBlank()) " · УП ${m?.programNumber}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = "${FormatUtils.formatDurationHms(ev.setupMillis)} / ${ev.targetMin}$minUnit",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = smedCol,
                  )
                }
                LinearProgressIndicator(
                  progress = { ev.fraction.coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                  color = smedCol,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  strokeCap = StrokeCap.Round,
                )
              }
            }
          }

          if (maintSummary.urgentTasks.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Outlined.Build, contentDescription = null, tint = StatusPaused, modifier = Modifier.size(16.dp))
              Text(
                text = if (uk) "Термінове обслуговування (ТО)" else "Срочное обслуживание (ТО)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Spacer(Modifier.height(6.dp))
            val hourUnit = if (uk) "год" else "ч"
            maintSummary.urgentTasks.take(4).forEach { ev ->
              val col = if (ev.status == MaintenanceStatus.OVERDUE) StatusAlarm else StatusPaused
              val m = machineLookup[ev.task.machineId]
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${ev.task.machineCode} · ${ev.task.title}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  val remLabel =
                    if (ev.remainingHours <= 0.0) {
                      if (uk) "Прострочено на ${"%.1f".format(-ev.remainingHours)} $hourUnit"
                      else "Просрочено на ${"%.1f".format(-ev.remainingHours)} $hourUnit"
                    } else {
                      if (uk) "Залишилось ${"%.1f".format(ev.remainingHours)} $hourUnit"
                      else "Осталось ${"%.1f".format(ev.remainingHours)} $hourUnit"
                    }
                  Text(
                    text = "${ev.status.label(s.lang)} · $remLabel",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = col,
                  )
                }
                if (allowControl && onCompleteMaintenanceTask != null) {
                  OutlinedButton(
                    onClick = { onCompleteMaintenanceTask(ev.task, m, "") },
                    modifier = Modifier.height(48.dp).testTag("admin_complete_maint_${ev.task.id}"),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                  ) {
                    Text(if (uk) "Виконати" else "Выполнить", style = MaterialTheme.typography.labelSmall)
                  }
                }
              }
            }
          }
        }

        // Order ETA Forecast Card
        if (etaList.isNotEmpty()) {
          IndustrialCard(modifier = Modifier.testTag("admin_eta_summary")) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              SectionHeader(
                title = if (uk) "Прогноз завершення замовлень (ETA)" else "Прогноз завершения заказов (ETA)",
              )
            }
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              etaList.forEach { eta ->
                val etaStr = eta.activeEtaMillis?.let { FormatUtils.formatTimeShort(it) } ?: "—"
                val durStr = PlanningAndMaintenanceEngine.formatDurationCompactSec(eta.activeRemainingSec, s.lang)
                val qLabel =
                  if (eta.queuedCount > 0 && eta.totalQueueEtaMillis != null) {
                    " · +${eta.queuedCount} (${FormatUtils.formatTimeShort(eta.totalQueueEtaMillis)})"
                  } else ""
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${eta.machineCode} · ${eta.partCode.ifBlank { "—" }}",
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${if (uk) "Залишок" else "Остаток"}: ${eta.remainingParts} ${s.pcs} ($durStr)$qLabel",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  StatusPill(
                    label =
                      if (eta.isBlocked) "⏸ $etaStr"
                      else "≈ $etaStr",
                    color = if (eta.isBlocked) StatusPaused else StatusRunning,
                    backgroundColor = (if (eta.isBlocked) StatusPaused else StatusRunning).copy(alpha = 0.14f),
                  )
                }
              }
            }
          }
        }
      }
    }

    // 3. Active SOS Alerts with Live Waiting Timer
    item {
      SectionHeader(
        title = "${s.adminDashActiveSos} (${activeSos.size})",
        subtitle = if (activeSos.isNotEmpty()) s.callsLogSubtitle else null,
      )
    }

    if (activeSos.isEmpty()) {
      item {
        IndustrialCard(borderColor = StatusRunning.copy(alpha = 0.4f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StatusRunning)
            Text(s.adminDashNoSos, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    } else {
      items(activeSos, key = { it.id }) { alert ->
        val isOpen = alert.statusEnum == SosStatus.OPEN
        val elapsedSec =
          if (alert.responseTimeSec != null && !isOpen) alert.responseTimeSec
          else ((nowMillis - alert.createdAt) / 1000L).coerceAtLeast(0L)
        val slaBreached = isOpen && elapsedSec >= 180L
        val borderColor = if (isOpen) StatusAlarm else StatusPaused
        val bg = if (isOpen) LocalCncColors.current.alarmBg else LocalCncColors.current.pausedBg

        IndustrialCard(borderColor = borderColor, containerColor = bg) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StatusPill(
                label = "${alert.categoryEnum.localizedLabel(s.lang)} · ${alert.statusEnum.localizedLabel(s.lang)}",
                color = borderColor,
                backgroundColor = borderColor.copy(alpha = 0.16f),
                pulsing = isOpen,
              )
              if (slaBreached) {
                Surface(shape = RoundedCornerShape(6.dp), color = StatusAlarm) {
                  Text(
                    text = s.adminDashSlaWarn,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
            MonoValue(
              text = FormatUtils.formatDurationShortSec(elapsedSec, s.lang),
              color = borderColor,
              fontSizeSp = 15,
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(alert.machineName, style = MaterialTheme.typography.titleSmall)
          if (alert.message.isNotBlank()) {
            Text(alert.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Text(
            text = "${s.calledBy}: ${alert.requestedByName}" +
              (if (alert.acceptedByName != null) " · ${s.adminDashAcceptedBy}: ${alert.acceptedByName}" else ""),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isOpen) {
              Button(
                onClick = { onAcceptSos(alert) },
                colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
                modifier = Modifier.height(48.dp).testTag("admin_accept_sos_${alert.id}"),
              ) {
                Text(s.acceptBtn, fontWeight = FontWeight.Bold)
              }
            }
            OutlinedButton(
              onClick = { onResolveSos(alert) },
              modifier = Modifier.height(48.dp).testTag("admin_resolve_sos_${alert.id}"),
            ) {
              Text(s.resolveBtn)
            }
          }
        }
      }
    }

    // 4. Plan Completion Horizontal Bar Chart per Machine (Compose Canvas)
    if (filteredMachines.isNotEmpty()) {
      item {
        IndustrialCard {
          SectionHeader(title = s.adminDashPlanByMachine)
          Spacer(Modifier.height(8.dp))
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            filteredMachines.forEach { m ->
              val pct = (m.orderProgressFraction * 100).toInt()
              val color = machineStatusColor(m.statusEnum)
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = m.code,
                  fontFamily = MonoFontFamily,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.width(56.dp),
                )
                Box(modifier = Modifier.weight(1f).height(14.dp)) {
                  val track = MaterialTheme.colorScheme.surfaceVariant
                  Canvas(modifier = Modifier.fillMaxSize()) {
                    val r = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    drawRoundRect(color = track, cornerRadius = r)
                    val w = size.width * m.orderProgressFraction
                    if (w > 2f) {
                      drawRoundRect(
                        color = color,
                        topLeft = Offset.Zero,
                        size = Size(w, size.height),
                        cornerRadius = r,
                      )
                    }
                  }
                }
                Text(
                  text = "$pct%",
                  fontFamily = MonoFontFamily,
                  fontSize = 12.sp,
                  color = color,
                  modifier = Modifier.width(38.dp),
                )
              }
            }
          }
        }
      }
    }

    // 5. All Machines Live Status List + Pause All Action
    item {
      SectionHeader(
        title = "${s.adminDashAllMachines} (${filteredMachines.size})",
        trailing = {
          if (allowControl) {
            OutlinedButton(
              onClick = { showPauseAllDialog = true },
              modifier = Modifier.height(48.dp).testTag("admin_pause_all_btn"),
              contentPadding = PaddingValues(horizontal = 10.dp),
            ) {
              Icon(Icons.Outlined.PauseCircle, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.pauseAll, maxLines = 1)
            }
          }
        },
      )
    }

    items(filteredMachines, key = { it.id }) { m ->
      val color = machineStatusColor(m.statusEnum)
      val bg = machineStatusBg(m.statusEnum)
      val opName = empMap[m.assignedOperatorId]?.fullName ?: s.unassigned
      val shiftLbl = ShiftScheduleHelper.resolveMachineOperatorShiftLabel(m, empMap, timesheets, todayIso)
      IndustrialCard(borderColor = if (m.statusEnum == MachineStatus.ALARM) StatusAlarm else null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(m.code, fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
              StatusPill(
                label = m.statusEnum.localizedLabel(s.lang),
                color = color,
                backgroundColor = bg,
                pulsing = m.statusEnum == MachineStatus.RUNNING || m.statusEnum == MachineStatus.ALARM,
              )
              if (!shiftLbl.isNullOrBlank()) {
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                  Text(
                    text = shiftLbl,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
              }
            }
            Spacer(Modifier.height(4.dp))
            Text("${m.name} · ${m.workshop} · $opName", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(m.currentOrder.ifBlank { s.noOrder }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            MonoValue(
              text = FormatUtils.formatDurationHms(m.currentElapsedRunMillis(nowMillis)),
              color = color,
              fontSizeSp = 14,
            )
            if (allowControl) {
              if (m.statusEnum == MachineStatus.RUNNING) {
                IconButton(onClick = { onQuickPauseMachine(m) }) {
                  Icon(Icons.Outlined.Pause, contentDescription = s.pauseBtn, tint = StatusPaused)
                }
              } else {
                IconButton(onClick = { onStartMachine(m) }) {
                  Icon(Icons.Outlined.PlayArrow, contentDescription = s.startBtn, tint = StatusRunning)
                }
              }
            }
          }
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
          progress = { m.orderProgressFraction },
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
          color = color,
          trackColor = MaterialTheme.colorScheme.surfaceVariant,
          strokeCap = StrokeCap.Round,
        )
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(
            text = "${m.completedQty}/${m.targetQty} ${s.pcs} · ${s.scrapKpi}: ${m.scrapQty}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (m.currentDowntimeReasonCode != null && m.statusEnum != MachineStatus.RUNNING) {
            Text(
              text = DowntimeCatalog.labelFor(m.currentDowntimeReasonCode, s.lang),
              style = MaterialTheme.typography.labelSmall,
              color = color,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          } else {
            val liveBarParts = m.liveBarPartsRemaining(nowMillis)
            if (m.barStockEnabled && liveBarParts <= 8) {
              Text(
                text = "${s.barLabel}: $liveBarParts ${s.pcs}",
                style = MaterialTheme.typography.labelSmall,
                color = if (liveBarParts <= 2) StatusAlarm else StatusPaused,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
      }
      }
    }
  }

  if (showPauseAllDialog) {
    AlertDialog(
      onDismissRequest = { showPauseAllDialog = false },
      icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusPaused) },
      title = { Text(s.pauseAllConfirmTitle) },
      text = { Text(s.pauseAllConfirmBody.format(runningCount)) },
      confirmButton = {
        Button(
          onClick = {
            showPauseAllDialog = false
            onPauseAllConfirm()
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusPaused),
        ) { Text(s.stopAllBtn) }
      },
      dismissButton = { TextButton(onClick = { showPauseAllDialog = false }) { Text(s.cancel) } },
    )
  }
}

@Composable
private fun AdminMetricRow(label: String, value: String, accent: Color) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    MonoValue(text = value, color = accent, fontSizeSp = 13, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun StatusDistributionBar(
  running: Int,
  setup: Int,
  paused: Int,
  idle: Int,
  alarm: Int,
) {
  val total = (running + setup + paused + idle + alarm).coerceAtLeast(1).toFloat()
  val segments =
    listOf(
      running to StatusRunning,
      setup to StatusSetup,
      paused to StatusPaused,
      idle to StatusIdle,
      alarm to StatusAlarm,
    )
  Canvas(modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(99.dp))) {
    var x = 0f
    segments.forEach { (count, color) ->
      if (count > 0) {
        val w = (count / total) * size.width
        drawRect(color = color, topLeft = Offset(x, 0f), size = Size(w, size.height))
        x += w
      }
    }
  }
}

@Composable
private fun LegendDot(label: String, count: Int, color: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
    Text("$label $count", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily)
  }
}

@Composable
private fun AdminBadgeStat(
  label: String,
  value: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.12f),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MonoValue(text = value, color = color, fontSizeSp = 16, fontWeight = FontWeight.Bold)
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
