package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeCatalog
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.MaintenanceTaskEntity
import com.example.data.MovementType
import com.example.data.ProductionOrderEntity
import com.example.data.ShiftChecklistEntity
import com.example.data.SosCategory
import com.example.data.UserRole
import com.example.data.labelFor
import com.example.data.localizedLabel
import com.example.domain.CheckItemResult
import com.example.domain.EvaluatedMaintenanceTask
import com.example.domain.FormatUtils
import com.example.domain.InventoryCalculator
import com.example.domain.MaintenanceStatus
import com.example.domain.NextStopReason
import com.example.domain.PlanningAndMaintenanceEngine
import com.example.domain.QualityToleranceEngine
import com.example.domain.ShiftChecklistHelper
import com.example.domain.SmedLevel
import com.example.util.DefectPhotoStorage
import com.example.ui.components.BarStockGauge
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.PhotoAttachmentControl
import com.example.ui.components.StatusPill
import com.example.ui.components.machineStatusBg
import com.example.ui.components.machineStatusColor
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSetup
import java.util.UUID

private enum class MachineFilter {
  ALL,
  RUNNING,
  STOPPED,
  ALARM,
  MINE;

  fun label(lang: AppLanguage): String =
    when (this) {
      ALL -> if (lang == AppLanguage.UK) "Усі" else "Все"
      RUNNING -> if (lang == AppLanguage.UK) "Робота" else "Работа"
      STOPPED -> if (lang == AppLanguage.UK) "Простій" else "Простой"
      ALARM -> if (lang == AppLanguage.UK) "Аварія" else "Авария"
      MINE -> if (lang == AppLanguage.UK) "Мої" else "Мои"
    }
}

@Composable
fun MachinesScreen(
  machines: List<MachineEntity>,
  downtimes: List<DowntimeEventEntity>,
  defects: List<DefectRecordEntity>,
  orders: List<ProductionOrderEntity>,
  inventoryItems: List<InventoryItemEntity>,
  checklists: List<ShiftChecklistEntity>,
  maintenanceTasks: List<MaintenanceTaskEntity> = emptyList(),
  employees: List<EmployeeEntity>,
  currentUser: EmployeeEntity,
  nowMillis: Long,
  canControl: (MachineEntity) -> Boolean,
  canReportScrap: Boolean,
  onStart: (MachineEntity) -> Unit,
  onStartSetup: (MachineEntity, Boolean) -> Unit,
  onSaveSetupCard: (MachineEntity, String, String, String, Int) -> Unit,
  onPauseWithReason: (MachineEntity, Int, String, Boolean) -> Unit,
  onAdjustQty: (MachineEntity, Int) -> Unit,
  onReloadBar: (MachineEntity, Double, String?) -> Unit,
  onQuickEnableBar: (MachineEntity) -> Unit = {},
  onToggleAutoPauseBar: (MachineEntity, Boolean) -> Unit,
  onReportDefect: (
    machine: MachineEntity,
    qty: Int,
    reason: String,
    note: String,
    operationName: String,
    toolRef: String,
    photoPath: String,
    sendToTelegram: Boolean,
  ) -> Unit,
  onSaveMachine: (MachineEntity, Boolean) -> Unit,
  onDeleteMachine: (MachineEntity) -> Unit,
  onAddOrder: (
    machineId: String,
    partCode: String,
    material: String,
    targetQty: Int,
    cycleTimeSec: Int,
    programNumber: String,
    setupNotes: String,
    drawingPhotoPath: String,
    setupTargetMin: Int,
  ) -> Unit,
  onActivateOrder: (MachineEntity, ProductionOrderEntity) -> Unit,
  onPromoteNextOrder: (MachineEntity) -> Unit,
  onDeleteOrder: (String) -> Unit,
  onSubmitChecklist: (MachineEntity, Map<String, CheckItemResult>, String) -> Unit,
  onQuickIssueInventory: (
    item: InventoryItemEntity,
    type: MovementType,
    amount: Double,
    employeeId: String?,
    employeeName: String,
    machineId: String?,
    machineCode: String,
    note: String,
  ) -> Unit,
  onSaveMaintenanceTask: (
    existing: MaintenanceTaskEntity?,
    machine: MachineEntity,
    title: String,
    category: String,
    intervalHours: Double,
    warningBeforeHours: Double,
    notes: String,
  ) -> Unit,
  onCompleteMaintenanceTask: (MaintenanceTaskEntity, MachineEntity?, String) -> Unit,
  onDeleteMaintenanceTask: (MaintenanceTaskEntity) -> Unit,
  canUseSos: Boolean = true,
  onCreateSos: (machineId: String, category: SosCategory, message: String) -> Unit = { _, _, _ -> },
  onSendMachineTelegram: (MachineEntity) -> Unit = {},
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val isAdmin = currentUser.roleEnum == UserRole.ADMIN
  val availableWorkshops = remember(machines) {
    (machines.map { it.workshop.trim() }.filter { it.isNotEmpty() } + listOf("Цех №1", "Цех №2")).distinct().sorted()
  }
  val filterWorkshops = remember(machines) {
    machines.map { it.workshop.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val barInventoryItems = remember(inventoryItems) {
    inventoryItems.filter { it.categoryEnum == InventoryCategory.BAR_STOCK }
  }
  var selectedFilter by remember { mutableStateOf(MachineFilter.ALL) }
  var selectedWorkshop by remember { mutableStateOf<String?>(null) }
  var expandedIdsCsv by rememberSaveable { mutableStateOf("") }
  val expandedIds = remember(expandedIdsCsv) { expandedIdsCsv.split(',').filter { it.isNotBlank() }.toSet() }
  fun toggleExpanded(machineId: String) {
    val next = if (expandedIds.contains(machineId)) expandedIds - machineId else expandedIds + machineId
    expandedIdsCsv = next.joinToString(",")
  }
  var pauseTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var sosTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var defectTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var historyTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var queueTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var barReloadTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var checklistTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var quickIssueTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var setupTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var maintenanceTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var deleteTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var editTarget by remember { mutableStateOf<Pair<MachineEntity, Boolean>?>(null) }

  val filtered =
    remember(machines, selectedFilter, selectedWorkshop, currentUser) {
      machines.filter { m ->
        val workshopOk = selectedWorkshop == null || m.workshop == selectedWorkshop
        val statusOk =
          when (selectedFilter) {
            MachineFilter.ALL -> true
            MachineFilter.RUNNING -> m.statusEnum == MachineStatus.RUNNING
            MachineFilter.STOPPED -> m.statusEnum == MachineStatus.PAUSED || m.statusEnum == MachineStatus.SETUP || m.statusEnum == MachineStatus.IDLE
            MachineFilter.ALARM -> m.statusEnum == MachineStatus.ALARM
            MachineFilter.MINE -> m.assignedOperatorId == currentUser.id || currentUser.assignedMachineSet.contains(m.id)
          }
        workshopOk && statusOk
      }
    }

  val empMap = remember(employees) { employees.associateBy { it.id } }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      if (currentUser.roleEnum == UserRole.ADMIN) {
        FloatingActionButton(
          onClick = {
            val nextNum = (machines.size + 1).toString().padStart(2, '0')
            editTarget =
              MachineEntity(
                id = "m-${UUID.randomUUID().toString().take(6)}",
                code = "ЧПУ-$nextNum",
                name = "",
                machineType = "Токарный",
                assignedOperatorId = employees.firstOrNull { it.roleEnum == UserRole.OPERATOR }?.id,
              ) to true
          },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("add_machine_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = if (uk) "Додати верстат" else "Добавить станок")
        }
      }
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPad ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPad)) {
      if (filterWorkshops.size > 1) {
        LazyRow(
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          item {
            FilterChip(
              selected = selectedWorkshop == null,
              onClick = { selectedWorkshop = null },
              label = { Text(if (uk) "Усі цехи" else "Все цеха") },
              modifier = Modifier.testTag("machines_workshop_all"),
            )
          }
          items(filterWorkshops) { ws ->
            FilterChip(
              selected = selectedWorkshop == ws,
              onClick = { selectedWorkshop = ws },
              label = { Text(ws) },
              modifier = Modifier.testTag("machines_workshop_${ws.replace(" ", "_")}"),
            )
          }
        }
      }

      LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(MachineFilter.entries) { filter ->
          FilterChip(
            selected = selectedFilter == filter,
            onClick = { selectedFilter = filter },
            label = { Text(filter.label(s.lang)) },
            modifier = Modifier.testTag("machine_filter_${filter.name.lowercase()}"),
          )
        }
      }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 72.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(filtered, key = { it.id }) { m ->
          val controllable = canControl(m)
          val opName = empMap[m.assignedOperatorId]?.fullName ?: s.unassigned
          val machineOrders = orders.filter { it.machineId == m.id }
          val latestChecklist = checklists.firstOrNull { it.machineId == m.id }
          val evaluatedMaint =
            PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
              tasks = maintenanceTasks.filter { it.machineId == m.id },
              machines = listOf(m),
              nowMillis = nowMillis,
            )
          MachineDetailCard(
            machine = m,
            operatorName = opName,
            machineOrders = machineOrders,
            latestChecklist = latestChecklist,
            evaluatedMaint = evaluatedMaint,
            nowMillis = nowMillis,
            expanded = expandedIds.contains(m.id),
            onToggleExpand = { toggleExpanded(m.id) },
            controllable = controllable,
            isAdmin = isAdmin,
            canReportScrap = canReportScrap || isAdmin,
            canUseSos = canUseSos || isAdmin,
            onStart = { onStart(m) },
            onStartSetup = { onStartSetup(m, false) },
            onSetupCardClick = { setupTarget = m },
            onMaintenanceClick = { maintenanceTarget = m },
            onPauseClick = { pauseTarget = m },
            onSosClick = { sosTarget = m },
            onSendTelegramClick = { onSendMachineTelegram(m) },
            onDefectClick = { defectTarget = m },
            onQueueClick = { queueTarget = m },
            onHistoryClick = { historyTarget = m },
            onChecklistClick = { checklistTarget = m },
            onQuickIssueClick = { quickIssueTarget = m },
            onEditClick = { editTarget = m to false },
            onDeleteClick = { deleteTarget = m },
            onAdjustQty = { delta -> onAdjustQty(m, delta) },
            onReloadBar = { barReloadTarget = m },
            onQuickEnableBar = { onQuickEnableBar(m) },
            onToggleAutoPause = { enabled -> onToggleAutoPauseBar(m, enabled) },
          )
        }
      }
    }
  }

  pauseTarget?.let { target ->
    BackHandler { pauseTarget = null }
    DowntimeReasonDialog(
      machine = target,
      onDismiss = { pauseTarget = null },
      onConfirm = { code, note, isAlarm ->
        pauseTarget = null
        onPauseWithReason(target, code, note, isAlarm)
      },
    )
  }

  sosTarget?.let { target ->
    BackHandler { sosTarget = null }
    QuickSosDialog(
      machine = target,
      onDismiss = { sosTarget = null },
      onConfirm = { category, msg ->
        sosTarget = null
        onCreateSos(target.id, category, msg)
      },
    )
  }

  defectTarget?.let { target ->
    BackHandler { defectTarget = null }
    val toolSuggestions =
      remember(inventoryItems) {
        inventoryItems
          .filter {
            it.categoryEnum == InventoryCategory.INSERT ||
              it.categoryEnum == InventoryCategory.END_MILL ||
              it.categoryEnum == InventoryCategory.DRILL
          }
          .map { it.sku.ifBlank { it.name } }
          .distinct()
      }
    ReportDefectDialog(
      machine = target,
      toolSuggestions = toolSuggestions,
      onDismiss = { defectTarget = null },
      onConfirm = { qty, reason, note, opName, toolRef, photoPath, sendTg ->
        defectTarget = null
        onReportDefect(target, qty, reason, note, opName, toolRef, photoPath, sendTg)
      },
    )
  }

  historyTarget?.let { target ->
    BackHandler { historyTarget = null }
    MachineHistoryDialog(
      machine = target,
      downtimes = downtimes.filter { it.machineId == target.id },
      defects = defects.filter { it.machineId == target.id },
      onDismiss = { historyTarget = null },
    )
  }

  queueTarget?.let { target ->
    BackHandler { queueTarget = null }
    val liveTarget = machines.firstOrNull { it.id == target.id } ?: target
    OrderQueueDialog(
      machine = liveTarget,
      orders = orders.filter { it.machineId == liveTarget.id },
      nowMillis = nowMillis,
      controllable = canControl(liveTarget),
      onDismiss = { queueTarget = null },
      onAddOrder = { code, mat, qty, cyc, prog, notes, photo, smedMin ->
        onAddOrder(liveTarget.id, code, mat, qty, cyc, prog, notes, photo, smedMin)
      },
      onActivateOrder = { order ->
        onActivateOrder(liveTarget, order)
        queueTarget = null
      },
      onPromoteNext = {
        onPromoteNextOrder(liveTarget)
        queueTarget = null
      },
      onDeleteOrder = onDeleteOrder,
    )
  }

  checklistTarget?.let { target ->
    BackHandler { checklistTarget = null }
    PreShiftChecklistDialog(
      machine = target,
      latestChecklist = checklists.firstOrNull { it.machineId == target.id },
      onDismiss = { checklistTarget = null },
      onSubmit = { results, note ->
        checklistTarget = null
        onSubmitChecklist(target, results, note)
      },
    )
  }

  quickIssueTarget?.let { target ->
    BackHandler { quickIssueTarget = null }
    QuickIssueToolDialog(
      machine = target,
      inventoryItems = inventoryItems,
      employees = employees,
      currentUser = currentUser,
      onDismiss = { quickIssueTarget = null },
      onIssue = onQuickIssueInventory,
    )
  }

  setupTarget?.let { target ->
    BackHandler { setupTarget = null }
    val liveTarget = machines.firstOrNull { it.id == target.id } ?: target
    SetupCardDialog(
      machine = liveTarget,
      nowMillis = nowMillis,
      controllable = canControl(liveTarget) || isAdmin,
      onStartSetup = { reset -> onStartSetup(liveTarget, reset) },
      onSave = { prog, notes, photo, targetMin ->
        onSaveSetupCard(liveTarget, prog, notes, photo, targetMin)
      },
      onDismiss = { setupTarget = null },
    )
  }

  maintenanceTarget?.let { target ->
    BackHandler { maintenanceTarget = null }
    val liveTarget = machines.firstOrNull { it.id == target.id } ?: target
    val evalTasks =
      PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
        tasks = maintenanceTasks.filter { it.machineId == liveTarget.id },
        machines = listOf(liveTarget),
        nowMillis = nowMillis,
      )
    MachineMaintenanceDialog(
      machine = liveTarget,
      tasks = evalTasks,
      nowMillis = nowMillis,
      controllable = canControl(liveTarget) || isAdmin,
      isAdmin = isAdmin,
      onCompleteTask = { task, note -> onCompleteMaintenanceTask(task, liveTarget, note) },
      onAddTask = { title, cat, interval, warn, note ->
        onSaveMaintenanceTask(null, liveTarget, title, cat, interval, warn, note)
      },
      onDeleteTask = onDeleteMaintenanceTask,
      onDismiss = { maintenanceTarget = null },
    )
  }

  barReloadTarget?.let { target ->
    BackHandler { barReloadTarget = null }
    var selectedInvId by remember(target.id) { mutableStateOf(target.barMaterialItemId) }
    var showBarScanner by remember(target.id) { mutableStateOf(false) }
    val selectedInvItem = barInventoryItems.firstOrNull { it.id == selectedInvId }
    AlertDialog(
      onDismissRequest = { barReloadTarget = null },
      icon = { Icon(Icons.Outlined.Refresh, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
      title = {
        Text(
          if (uk) "Заміна прутка · ${target.code}"
          else "Замена прутка · ${target.code}"
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          val liveRemMm = target.liveBarRemainingMm(nowMillis)
          val liveRemParts = target.liveBarPartsRemaining(nowMillis)
          Text(
            if (uk) {
              "Поточний залишок: ${"%.0f".format(liveRemMm)} мм ($liveRemParts ${s.pcs}).\n" +
                "Завантажити новий пруток #${target.barTotalCount + 1} довжиною ${"%.0f".format(target.barLengthMm)} мм?"
            } else {
              "Текущий остаток: ${"%.0f".format(liveRemMm)} мм ($liveRemParts ${s.pcs}).\n" +
                "Загрузить новый пруток #${target.barTotalCount + 1} длиной ${"%.0f".format(target.barLengthMm)} мм?"
            }
          )
          if (barInventoryItems.isNotEmpty()) {
            HorizontalDivider()
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (uk) "Автосписання зі складу:" else "Автосписание со склада:",
                style = MaterialTheme.typography.labelMedium,
              )
              OutlinedButton(
                onClick = { showBarScanner = true },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(48.dp).testTag("bar_reload_scan_btn"),
              ) {
                Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (uk) "Скан ID" else "Скан ID", maxLines = 1)
              }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(
                  selected = selectedInvId == null,
                  onClick = { selectedInvId = null },
                  label = { Text(if (uk) "Без списання" else "Без списания") },
                )
              }
              items(barInventoryItems) { barItem ->
                FilterChip(
                  selected = selectedInvId == barItem.id,
                  onClick = { selectedInvId = barItem.id },
                  label = {
                    Text("${barItem.materialGrade.ifBlank { barItem.name }} Ø${InventoryCalculator.formatQty(barItem.diameterMm)} (${InventoryCalculator.formatQty(barItem.quantity)})")
                  },
                )
              }
            }
            if (selectedInvItem != null) {
              Text(
                text =
                  if (uk) "Буде списано: 1 ${selectedInvItem.unit} (${selectedInvItem.name}, залишок: ${InventoryCalculator.formatQty(selectedInvItem.quantity)})"
                  else "Будет списано: 1 ${selectedInvItem.unit} (${selectedInvItem.name}, остаток: ${InventoryCalculator.formatQty(selectedInvItem.quantity)})",
                style = MaterialTheme.typography.bodySmall,
                color = if (selectedInvItem.isLowStock) StatusAlarm else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            barReloadTarget = null
            onReloadBar(target, target.barLengthMm, selectedInvId)
          },
          modifier = Modifier.testTag("confirm_bar_reload_btn"),
        ) {
          Text(if (uk) "Замінити" else "Заменить")
        }
      },
      dismissButton = {
        TextButton(onClick = { barReloadTarget = null }) { Text(s.cancel) }
      },
    )
    if (showBarScanner) {
      BackHandler { showBarScanner = false }
      BarcodeScannerDialog(
        title = if (uk) "Сканувати ID прутка" else "Сканировать ID прутка",
        hint =
          if (uk) "Наведіть на QR або штрих-код прутка на складі"
          else "Наведите на QR или штрих-код прутка на складе",
        onDismiss = { showBarScanner = false },
        onCodeScanned = { rawCode ->
          showBarScanner = false
          val q = rawCode.trim()
          val matched =
            barInventoryItems.firstOrNull {
              it.id.equals(q, ignoreCase = true) ||
                (it.sku.isNotBlank() && it.sku.equals(q, ignoreCase = true))
            } ?: barInventoryItems.firstOrNull {
              it.name.contains(q, ignoreCase = true) || it.sku.contains(q, ignoreCase = true)
            }
          if (matched != null) {
            selectedInvId = matched.id
          }
        },
      )
    }
  }

  deleteTarget?.let { target ->
    BackHandler { deleteTarget = null }
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = StatusAlarm) },
      title = {
        Text(
          if (uk) "Видалити верстат ${target.code}?"
          else "Удалить станок ${target.code}?"
        )
      },
      text = {
        Text(
          if (uk) "Верстат «${target.name}» (${target.workshop}) буде видалено з цеху. Дію неможливо скасувати."
          else "Станок «${target.name}» (${target.workshop}) будет удалён из цеха. Действие нельзя отменить."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            deleteTarget = null
            onDeleteMachine(target)
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
          modifier = Modifier.testTag("confirm_delete_machine_btn"),
        ) {
          Text(s.delete)
        }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text(s.cancel) }
      },
    )
  }

  editTarget?.let { (target, isNew) ->
    BackHandler { editTarget = null }
    EditMachineDialog(
      initial = target,
      isNew = isNew,
      employees = employees,
      availableWorkshops = availableWorkshops,
      barInventoryItems = barInventoryItems,
      onDismiss = { editTarget = null },
      onSave = { updated ->
        editTarget = null
        onSaveMachine(updated, isNew)
      },
    )
  }
}

@Composable
private fun MachineDetailCard(
  machine: MachineEntity,
  operatorName: String,
  machineOrders: List<ProductionOrderEntity>,
  latestChecklist: ShiftChecklistEntity?,
  evaluatedMaint: List<EvaluatedMaintenanceTask>,
  nowMillis: Long,
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  controllable: Boolean,
  isAdmin: Boolean,
  canReportScrap: Boolean,
  canUseSos: Boolean,
  onStart: () -> Unit,
  onStartSetup: () -> Unit,
  onSetupCardClick: () -> Unit,
  onMaintenanceClick: () -> Unit,
  onPauseClick: () -> Unit,
  onSosClick: () -> Unit,
  onSendTelegramClick: () -> Unit,
  onDefectClick: () -> Unit,
  onQueueClick: () -> Unit,
  onHistoryClick: () -> Unit,
  onChecklistClick: () -> Unit,
  onQuickIssueClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
  onAdjustQty: (Int) -> Unit,
  onReloadBar: () -> Unit,
  onQuickEnableBar: () -> Unit,
  onToggleAutoPause: (Boolean) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val statusColor = machineStatusColor(machine.statusEnum)
  val statusBg = machineStatusBg(machine.statusEnum)
  val elapsed = machine.currentElapsedRunMillis(nowMillis)
  val nextStop = remember(machine, nowMillis / 1000L) { PlanningAndMaintenanceEngine.computeNextStop(machine, nowMillis) }
  val liveBarMm = remember(machine, nowMillis / 1000L) { machine.liveBarRemainingMm(nowMillis) }
  val liveBarParts = remember(machine, nowMillis / 1000L) { machine.liveBarPartsRemaining(nowMillis) }
  val liveBarSec = remember(machine, nowMillis / 1000L) { machine.liveBarRemainingSec(nowMillis) }
  val queuedOrdersCount = machineOrders.count { it.status == "QUEUED" }
  val etaSummary = remember(machine, machineOrders, nowMillis / 15_000L) {
    PlanningAndMaintenanceEngine.computeOrderEta(machine, machineOrders, nowMillis)
  }
  val smedEval = PlanningAndMaintenanceEngine.evaluateSmed(machine, nowMillis)
  val motoHours = machine.totalMotoHours(nowMillis)
  val overdueMaintCount = evaluatedMaint.count { it.status == MaintenanceStatus.OVERDUE }
  val dueSoonMaintCount = evaluatedMaint.count { it.status == MaintenanceStatus.DUE_SOON }
  val chevronAngle by animateFloatAsState(targetValue = if (expanded) 180f else 0f, label = "cardChevron")

  val timerColor =
    when {
      machine.statusEnum == MachineStatus.ALARM || nextStop.isCritical -> StatusAlarm
      nextStop.isUrgent || machine.statusEnum == MachineStatus.PAUSED -> StatusPaused
      machine.statusEnum == MachineStatus.SETUP -> StatusSetup
      machine.statusEnum == MachineStatus.RUNNING -> StatusRunning
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  val borderColor =
    when {
      machine.statusEnum == MachineStatus.ALARM -> StatusAlarm
      overdueMaintCount > 0 -> StatusAlarm.copy(alpha = 0.65f)
      nextStop.isCritical && machine.statusEnum == MachineStatus.RUNNING -> StatusAlarm.copy(alpha = 0.55f)
      else -> null
    }

  IndustrialCard(borderColor = borderColor) {
    // 1. Compact Header: Code + Status + Telegram quick send
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = machine.code,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          StatusPill(
            label = machine.statusEnum.localizedLabel(s.lang),
            color = statusColor,
            backgroundColor = statusBg,
            pulsing = machine.statusEnum == MachineStatus.RUNNING || machine.statusEnum == MachineStatus.ALARM,
          )
        }
        Spacer(Modifier.height(2.dp))
        Text(
          text = "${machine.name} · $operatorName",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      IconButton(
        onClick = onSendTelegramClick,
        modifier = Modifier.testTag("tg_machine_btn_${machine.id}"),
      ) {
        Icon(
          Icons.Outlined.Send,
          contentDescription = if (uk) "Надіслати в Telegram" else "Отправить в Telegram",
          tint = MaterialTheme.colorScheme.primary,
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    // 2. Hero Countdown Timer to Nearest Stop (Bar End or Series End)
    Surface(
      shape = RoundedCornerShape(14.dp),
      color = timerColor.copy(alpha = 0.10f),
      border = BorderStroke(1.dp, timerColor.copy(alpha = 0.35f)),
      modifier = Modifier.fillMaxWidth().testTag("next_stop_box_${machine.id}"),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                Icons.Outlined.Timer,
                contentDescription = null,
                tint = timerColor,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = nextStop.reason.label(s.lang),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = timerColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            val subText =
              when {
                machine.currentDowntimeReasonCode != null && machine.statusEnum != MachineStatus.RUNNING ->
                  DowntimeCatalog.labelFor(machine.currentDowntimeReasonCode, s.lang)
                nextStop.reason == NextStopReason.BAR_EMPTY ->
                  "${if (uk) "Залишок" else "Остаток"}: ${nextStop.remainingParts} ${s.pcs} · ${machine.currentOrder.ifBlank { s.noOrder }}"
                nextStop.reason == NextStopReason.SERIES_END ->
                  "${machine.completedQty}/${machine.targetQty} ${s.pcs} · ${machine.currentOrder.ifBlank { s.noOrder }}"
                else -> machine.currentOrder.ifBlank { s.seriesNotSet }
              }
            Text(
              text = subText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.width(8.dp))
          MonoValue(
            text =
              if (nextStop.reason == NextStopReason.NONE) "--:--:--"
              else FormatUtils.formatDurationHms(nextStop.remainingSec * 1000L),
            color = timerColor,
            fontSizeSp = 24,
            fontWeight = FontWeight.Bold,
          )
        }
        if (nextStop.reason != NextStopReason.NONE) {
          Spacer(Modifier.height(8.dp))
          LinearProgressIndicator(
            progress = { nextStop.progressFraction },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
            color = timerColor,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round,
          )
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    // 2.5 Always-visible Bar / Workpiece Stock Consumption Gauge + Quick Bar Replacement / Enable Button
    if (machine.barStockEnabled && machine.barLengthMm > 0.0) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth().testTag("bar_gauge_box_${machine.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          BarStockGauge(
            remainingMm = liveBarMm,
            totalMm = machine.barLengthMm,
            partsLeft = liveBarParts,
            partLengthMm = machine.partLengthMm,
            cutoffMm = machine.cutoffMm,
            remainingSec = liveBarSec,
            isRunning = machine.statusEnum == MachineStatus.RUNNING,
            barNumber = machine.barTotalCount.coerceAtLeast(1),
            lang = s.lang,
            modifier = Modifier.weight(1f),
          )
          if (controllable) {
            OutlinedButton(
              onClick = onReloadBar,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("reload_bar_btn_${machine.id}"),
            ) {
              Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(
                text = "${s.barReloadPrefix}${machine.barTotalCount + 1}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
              )
            }
          }
        }
      }
      Spacer(Modifier.height(8.dp))
    } else {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().testTag("bar_disabled_box_${machine.id}"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text =
              if (uk) "Шкала прутка / заготовки вимкнена"
              else "Шкала прутка / заготовки выключена",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
          if (controllable) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
              onClick = onQuickEnableBar,
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
              modifier = Modifier.heightIn(min = 48.dp).testTag("enable_bar_btn_${machine.id}"),
            ) {
              Text(
                text = if (uk) "Увімкнути" else "Включить",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
              )
            }
          }
        }
      }
      Spacer(Modifier.height(8.dp))
    }

    // 3. ONLY TWO Primary Shop-Floor Buttons on Collapsed View: Простой (Downtime) & SOS
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Button(
        onClick = onPauseClick,
        enabled = controllable,
        colors = ButtonDefaults.buttonColors(containerColor = StatusPaused),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).height(52.dp).testTag("pause_btn_${machine.id}"),
      ) {
        Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text = if (uk) "Простій" else "Простой",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
      Button(
        onClick = onSosClick,
        enabled = canUseSos,
        colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.weight(1f).height(52.dp).testTag("sos_btn_${machine.id}"),
      ) {
        Icon(Icons.Outlined.ReportProblem, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text = "SOS",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
    }

    // 4. Expand / Collapse Bar with subtle attention hint chips
    Spacer(Modifier.height(6.dp))
    val alertHints =
      buildList {
        if (overdueMaintCount > 0) add(if (uk) "ТО!" else "ТО!")
        if (machine.statusEnum == MachineStatus.SETUP) add("SMED")
        if (machine.statusEnum != MachineStatus.RUNNING && controllable) add(if (uk) "Пуск" else "Пуск")
        if (machine.barStockEnabled && liveBarParts <= 8) add(if (uk) "Пруток" else "Пруток")
      }
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(10.dp))
          .clickable(onClick = onToggleExpand)
          .padding(horizontal = 6.dp)
          .testTag("expand_machine_btn_${machine.id}"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text =
            if (expanded) {
              if (uk) "Згорнути" else "Свернуть"
            } else {
              if (uk) "Детальніше та дії" else "Подробнее и действия"
            },
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
          maxLines = 1,
        )
        if (!expanded && alertHints.isNotEmpty()) {
          StatusPill(
            label = alertHints.joinToString(" · "),
            color = if (overdueMaintCount > 0) StatusAlarm else StatusPaused,
            backgroundColor = (if (overdueMaintCount > 0) StatusAlarm else StatusPaused).copy(alpha = 0.14f),
          )
        }
      }
      Icon(
        imageVector = Icons.Outlined.ExpandMore,
        contentDescription =
          if (expanded) {
            if (uk) "Згорнути картку" else "Свернуть карточку"
          } else {
            if (uk) "Розгорнути картку" else "Развернуть карточку"
          },
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(24.dp).rotate(chevronAngle),
      )
    }

    // 5. Expandable Details & Full Controls Panel
    AnimatedVisibility(
      visible = expanded,
      enter = expandVertically() + fadeIn(),
      exit = shrinkVertically() + fadeOut(),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))

        // Quick Start / Resume button when machine is not running
        if (controllable && machine.statusEnum != MachineStatus.RUNNING) {
          Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = StatusRunning),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("run_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.startBtn, fontWeight = FontWeight.Bold)
          }
          Spacer(Modifier.height(10.dp))
        }

        // Metadata & order progress + elapsed run time
        Text(
          text = "${machine.workshop} · ${machine.machineType}",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = machine.currentOrder.ifBlank { s.seriesNotSet },
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                "${s.cycleLabel}: ${FormatUtils.formatCycleTime(machine.cycleTimeSec, s.lang)} · ${s.outputLabel}: ${machine.completedQty}/${machine.targetQty} ${s.pcs}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (etaSummary.activeEtaMillis != null) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp),
              ) {
                Icon(
                  Icons.Outlined.Schedule,
                  contentDescription = null,
                  tint = if (etaSummary.isBlocked) StatusPaused else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(13.dp),
                )
                val etaStr = FormatUtils.formatTimeShort(etaSummary.activeEtaMillis)
                val queueEtaStr =
                  if (queuedOrdersCount > 0 && etaSummary.totalQueueEtaMillis != null) {
                    " · ${if (uk) "черга до" else "очередь до"} ${FormatUtils.formatTimeShort(etaSummary.totalQueueEtaMillis)}"
                  } else ""
                Text(
                  text = "${if (uk) "Готово ≈" else "Готово ≈"} $etaStr$queueEtaStr",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = if (etaSummary.isBlocked) StatusPaused else MaterialTheme.colorScheme.primary,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = if (uk) "В роботі" else "В работе",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MonoValue(
              text = FormatUtils.formatDurationHms(elapsed),
              color = statusColor,
              fontSizeSp = 15,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = "${s.scrapKpi}: ${machine.scrapQty} ${s.pcs}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
              color = if (machine.scrapQty > 0) StatusAlarm else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Quick part counter controls
        if (controllable) {
          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedButton(
              onClick = { onAdjustQty(-1) },
              modifier = Modifier.weight(0.75f).height(48.dp),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(0.dp),
            ) { Text("−1", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold) }
            Button(
              onClick = { onAdjustQty(1) },
              modifier = Modifier.weight(1f).height(48.dp).testTag("add_part_1_${machine.id}"),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(0.dp),
            ) { Text("+1 дет.", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold) }
            OutlinedButton(
              onClick = { onAdjustQty(10) },
              modifier = Modifier.weight(0.9f).height(48.dp).testTag("add_part_10_${machine.id}"),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(0.dp),
            ) { Text("+10", fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold) }
          }
        }

        // Setup Card & SMED Interactive Strip
        Spacer(Modifier.height(10.dp))
        val smedColor =
          when {
            smedEval.level == SmedLevel.EXCEEDED -> StatusAlarm
            smedEval.level == SmedLevel.WARNING -> StatusPaused
            smedEval.isInSetup -> StatusSetup
            else -> MaterialTheme.colorScheme.primary
          }
        Surface(
          onClick = onSetupCardClick,
          shape = RoundedCornerShape(10.dp),
          color =
            if (smedEval.isInSetup) smedColor.copy(alpha = 0.10f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          border =
            BorderStroke(
              1.dp,
              if (smedEval.isInSetup || smedEval.level == SmedLevel.EXCEEDED) smedColor.copy(alpha = 0.55f)
              else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            ),
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("setup_card_btn_${machine.id}"),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = smedColor, modifier = Modifier.size(16.dp))
                Text(
                  text =
                    if (machine.programNumber.isNotBlank()) "УП: ${machine.programNumber}"
                    else if (uk) "Карта наладки (вказати УП)"
                    else "Карта наладки (указать УП)",
                  style =
                    MaterialTheme.typography.labelMedium.copy(
                      fontFamily =
                        if (machine.programNumber.isNotBlank()) MonoFontFamily
                        else MaterialTheme.typography.labelMedium.fontFamily,
                      fontWeight = FontWeight.SemiBold,
                    ),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (machine.drawingPhotoPath.isNotBlank()) {
                  Icon(
                    Icons.Outlined.PhotoCamera,
                    contentDescription = if (uk) "Є креслення" else "Есть чертёж",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp),
                  )
                }
              }
              val minUnit = if (uk) "хв" else "мин"
              Text(
                text = "${FormatUtils.formatDurationHms(smedEval.setupMillis)} / ${smedEval.targetMin}$minUnit",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = smedColor,
              )
            }
            if (smedEval.isInSetup || smedEval.setupMillis > 0L) {
              LinearProgressIndicator(
                progress = { smedEval.fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
                color = smedColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
              )
            }
            if (machine.setupNotes.isNotBlank()) {
              Text(
                text = machine.setupNotes,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Auto-Pause setting for bar stock (gauge & reload button are always visible on card)
        if (machine.barStockEnabled && controllable) {
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(s.autoPauseBar, style = MaterialTheme.typography.bodySmall)
            Switch(
              checked = machine.autoPauseOnLowBar,
              onCheckedChange = onToggleAutoPause,
            )
          }
        }

        // Secondary Actions: Scrap + Checklist
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (canReportScrap) {
            OutlinedButton(
              onClick = onDefectClick,
              modifier = Modifier.weight(1f).height(48.dp).testTag("defect_btn_${machine.id}"),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusAlarm, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.scrapBtn, color = StatusAlarm, maxLines = 1)
            }
          }
          val clColor =
            when (latestChecklist?.overallStatus) {
              "FAILED" -> StatusAlarm
              "WARNING" -> StatusPaused
              "PASSED" -> StatusRunning
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
          OutlinedButton(
            onClick = onChecklistClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("checklist_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = clColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text =
                if (latestChecklist != null) ShiftChecklistHelper.overallLabel(latestChecklist.overallStatus, s.lang)
                else "Чек-лист",
              color = if (latestChecklist != null) clColor else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Quick Tool Issue + SMED Start
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onQuickIssueClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("quick_issue_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uk) "Видати інстр." else "Выдать инстр.", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          if (controllable) {
            val inSetup = machine.statusEnum == MachineStatus.SETUP
            OutlinedButton(
              onClick = if (inSetup) onSetupCardClick else onStartSetup,
              modifier = Modifier.weight(1f).height(48.dp).testTag("setup_btn_${machine.id}"),
              shape = RoundedCornerShape(12.dp),
              border = if (inSetup) BorderStroke(1.5.dp, StatusSetup) else ButtonDefaults.outlinedButtonBorder(enabled = true),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(
                Icons.Outlined.Timer,
                contentDescription = null,
                tint = if (inSetup) StatusSetup else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text =
                  if (inSetup) {
                    if (uk) "SMED триває" else "SMED идёт"
                  } else {
                    if (uk) "Наладка SMED" else "Наладка SMED"
                  },
                color = if (inSetup) StatusSetup else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        // Maintenance + Order Queue
        Spacer(Modifier.height(8.dp))
        val maintColor =
          when {
            overdueMaintCount > 0 -> StatusAlarm
            dueSoonMaintCount > 0 -> StatusPaused
            else -> MaterialTheme.colorScheme.onSurfaceVariant
          }
        val motoUnit = if (uk) "м/г" else "м/ч"
        val maintBadge =
          when {
            overdueMaintCount > 0 -> " · $overdueMaintCount!"
            dueSoonMaintCount > 0 -> " · $dueSoonMaintCount"
            else -> ""
          }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onMaintenanceClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("maintenance_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
            border =
              if (overdueMaintCount > 0) BorderStroke(1.5.dp, StatusAlarm)
              else if (dueSoonMaintCount > 0) BorderStroke(1.2.dp, StatusPaused)
              else ButtonDefaults.outlinedButtonBorder(enabled = true),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.Build, contentDescription = null, tint = maintColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text = "ТО · ${"%.0f".format(motoHours)} $motoUnit$maintBadge",
              color = if (overdueMaintCount > 0 || dueSoonMaintCount > 0) maintColor else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = onQueueClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("queue_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.Queue, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text =
                if (queuedOrdersCount > 0) "${if (uk) "Черга" else "Очередь"} ($queuedOrdersCount)"
                else if (uk) "Черга" else "Очередь",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        // Send full snapshot to Telegram + History
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onSendTelegramClick,
            modifier = Modifier.weight(1.2f).height(48.dp).testTag("tg_machine_expanded_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.Send, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (uk) "У Telegram" else "В Telegram",
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
            )
          }
          OutlinedButton(
            onClick = onHistoryClick,
            modifier = Modifier.weight(1f).height(48.dp).testTag("history_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uk) "Історія" else "История", maxLines = 1)
          }
        }

        // Admin / Control Params & Delete Row
        if (controllable || isAdmin) {
          Spacer(Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (controllable) {
              TextButton(
                onClick = onEditClick,
                modifier = Modifier.heightIn(min = 48.dp).testTag("edit_machine_btn_${machine.id}"),
              ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.paramsTooltip)
              }
            }
            if (isAdmin) {
              TextButton(
                onClick = onDeleteClick,
                modifier = Modifier.heightIn(min = 48.dp).testTag("delete_machine_btn_${machine.id}"),
              ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = StatusAlarm, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(s.delete, color = StatusAlarm)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun DowntimeReasonDialog(
  machine: MachineEntity,
  onDismiss: () -> Unit,
  onConfirm: (code: Int, note: String, isAlarm: Boolean) -> Unit,
) {
  var selectedCode by remember { mutableIntStateOf(machine.currentDowntimeReasonCode ?: 1) }
  var note by remember { mutableStateOf("") }
  var markAlarm by remember { mutableStateOf(false) }

  val s = LocalStrings.current
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${s.downtimeTitlePrefix} (${machine.code})") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
          text = s.downtimeSubtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(bottom = 8.dp),
        )
        DowntimeCatalog.all.forEach { reason ->
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .height(48.dp)
                .testTag("downtime_reason_${reason.code}")
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = selectedCode == reason.code,
              onClick = {
                selectedCode = reason.code
                markAlarm = reason.code == 5
              },
            )
            Text(
              text = "${reason.code}. ${DowntimeCatalog.labelFor(reason.code, s.lang)}",
              style = MaterialTheme.typography.bodyMedium,
              color = if (reason.isCritical) StatusAlarm else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(s.commentOptional) },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 2,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedCode, note, markAlarm) },
        colors = ButtonDefaults.buttonColors(containerColor = if (markAlarm) StatusAlarm else StatusPaused),
        modifier = Modifier.testTag("confirm_downtime_button"),
      ) {
        Text(if (markAlarm) MachineStatus.ALARM.localizedLabel(s.lang) else s.stopBtn)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
internal fun ReportDefectDialog(
  machine: MachineEntity,
  toolSuggestions: List<String>,
  onDismiss: () -> Unit,
  onConfirm: (Int, String, String, String, String, String, Boolean) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  var qtyStr by remember { mutableStateOf("1") }
  var reason by remember(s.lang) { mutableStateOf(s.defectPresets.first()) }
  var opName by remember { mutableStateOf(QualityToleranceEngine.operationPresets(s.lang).first()) }
  var toolRef by remember { mutableStateOf(toolSuggestions.firstOrNull().orEmpty()) }
  var note by remember { mutableStateOf("") }
  var photoPath by remember { mutableStateOf("") }
  var sendTg by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${s.defectTitlePrefix} (${machine.code})") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(
          value = qtyStr,
          onValueChange = { qtyStr = it.filter { c -> c.isDigit() }.take(4) },
          label = { Text(s.qtyPcsLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("defect_qty_input"),
        )
        Text(s.typicalReasons, style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(s.defectPresets) { p ->
            FilterChip(selected = reason == p, onClick = { reason = p }, label = { Text(p) })
          }
        }
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text(s.defectReasonLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(if (uk) "Операція:" else "Операция:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(QualityToleranceEngine.operationPresets(s.lang)) { preset ->
            FilterChip(selected = opName == preset, onClick = { opName = preset }, label = { Text(preset) })
          }
        }
        OutlinedTextField(
          value = toolRef,
          onValueChange = { toolRef = it },
          label = { Text(if (uk) "Інструмент / пластина" else "Инструмент / пластина") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (toolSuggestions.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(toolSuggestions.take(6)) { t ->
              FilterChip(selected = toolRef == t, onClick = { toolRef = t }, label = { Text(t) })
            }
          }
        }
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(s.noteLabel) },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 2,
        )
        PhotoAttachmentControl(
          photoPath = photoPath,
          onPhotoPathChange = { photoPath = it },
          testTagPrefix = "defect_photo",
        )
        FilterChip(
          selected = sendTg,
          onClick = { sendTg = !sendTg },
          leadingIcon = { Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Надіслати в Telegram" else "Отправить в Telegram") },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(qtyStr.toIntOrNull() ?: 1, reason, note, opName, toolRef, photoPath, sendTg) },
        enabled = (qtyStr.toIntOrNull() ?: 0) > 0 && reason.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
        modifier = Modifier.testTag("confirm_defect_button"),
      ) {
        Text(s.recordDefectBtn)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun MachineHistoryDialog(
  machine: MachineEntity,
  downtimes: List<DowntimeEventEntity>,
  defects: List<DefectRecordEntity>,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${machine.code} · ${machine.name}") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${s.downtimesSection} (${downtimes.size})", style = MaterialTheme.typography.titleSmall)
        if (downtimes.isEmpty()) {
          Text(s.noDowntimes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          downtimes.take(8).forEach { dt ->
            val durLabel =
              if (dt.endedAt != null) FormatUtils.formatDurationShortSec(dt.durationSec, s.lang)
              else if (uk) "активний" else "активен"
            Text(
              text = "• ${FormatUtils.formatDateTime(dt.startedAt)} — ${DowntimeCatalog.labelFor(dt.reasonCode, s.lang)} ($durLabel)${if (dt.note.isNotBlank()) " · ${dt.note}" else ""}",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text("${s.defectsSection} (${defects.size})", style = MaterialTheme.typography.titleSmall)
        if (defects.isEmpty()) {
          Text(s.noDefects, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          defects.take(8).forEach { d ->
            val meta = listOfNotNull(d.operationName.takeIf { it.isNotBlank() }, d.toolRef.takeIf { it.isNotBlank() }).joinToString(" · ")
            Text(
              text = "• ${FormatUtils.formatDateTime(d.createdAt)} — ${d.qty} ${s.pcs}: ${d.reason}" +
                (if (meta.isNotBlank()) " [$meta]" else "") +
                (if (d.photoPath.isNotBlank()) " 📷" else "") +
                " (${d.operatorName})",
              style = MaterialTheme.typography.bodySmall,
              color = StatusAlarm,
            )
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(s.close) } },
  )
}

@Composable
private fun EditMachineDialog(
  initial: MachineEntity,
  isNew: Boolean,
  employees: List<EmployeeEntity>,
  availableWorkshops: List<String>,
  barInventoryItems: List<InventoryItemEntity>,
  onDismiss: () -> Unit,
  onSave: (MachineEntity) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val (initCycleMin, initCycleSec) = FormatUtils.splitCycleTime(initial.cycleTimeSec)
  var code by remember { mutableStateOf(initial.code) }
  var name by remember { mutableStateOf(initial.name) }
  var type by remember { mutableStateOf(initial.machineType) }
  var workshop by remember { mutableStateOf(initial.workshop.ifBlank { "Цех №1" }) }
  var order by remember { mutableStateOf(initial.currentOrder) }
  var targetQty by remember { mutableStateOf(initial.targetQty.toString()) }
  var cycleMin by remember { mutableStateOf(initCycleMin.toString()) }
  var cycleSec by remember { mutableStateOf(initCycleSec.toString()) }
  var barEnabled by remember { mutableStateOf(initial.barStockEnabled) }
  var autoPauseOnLowBar by remember { mutableStateOf(initial.autoPauseOnLowBar) }
  var barLen by remember { mutableStateOf((if (initial.barLengthMm > 0.0) initial.barLengthMm else 3000.0).toInt().toString()) }
  var barRemaining by remember {
    val defaultRem = if (isNew || initial.barRemainingMm <= 0.0) (if (initial.barLengthMm > 0.0) initial.barLengthMm else 3000.0) else initial.barRemainingMm
    mutableStateOf(defaultRem.toInt().toString())
  }
  var barMaterialItemId by remember { mutableStateOf(initial.barMaterialItemId) }
  var partLen by remember { mutableStateOf((if (initial.partLengthMm > 0.0) initial.partLengthMm else 45.0).toString()) }
  var cutoff by remember { mutableStateOf((if (initial.cutoffMm > 0.0) initial.cutoffMm else 3.0).toString()) }
  var opId by remember { mutableStateOf(initial.assignedOperatorId) }
  var baseMotoStr by remember { mutableStateOf(initial.baseMotoHours.toInt().toString()) }
  var smedTargetStr by remember { mutableStateOf(initial.setupTargetMin.toString()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (isNew) s.newMachineTitle else "${s.paramsTitlePrefix} ${initial.code}") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text(if (uk) "Код (напр. ЧПУ-07)" else "Код (напр. ЧПУ-07)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (uk) "Модель верстата" else "Модель станка") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = type, onValueChange = { type = it }, label = { Text(if (uk) "Тип (Токарний / Фрезерний)" else "Тип (Токарный / Фрезерный)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
          value = workshop,
          onValueChange = { workshop = it },
          label = { Text(if (uk) "Цех" else "Цех") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("machine_workshop_input"),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(availableWorkshops) { ws ->
            FilterChip(
              selected = workshop == ws,
              onClick = { workshop = ws },
              label = { Text(ws) },
            )
          }
        }
        OutlinedTextField(value = order, onValueChange = { order = it }, label = { Text(if (uk) "Поточна серія / деталь" else "Текущая серия / деталь") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
          value = targetQty,
          onValueChange = { targetQty = it.filter { c -> c.isDigit() } },
          label = { Text(if (uk) "План, шт" else "План, шт") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(
          text = if (uk) "Час циклу деталі (хвилини і секунди):" else "Время цикла детали (минуты и секунды):",
          style = MaterialTheme.typography.labelMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = cycleMin,
            onValueChange = { cycleMin = it.filter { c -> c.isDigit() }.take(3) },
            label = { Text(if (uk) "Хвилини" else "Минуты") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_machine_cycle_min"),
          )
          OutlinedTextField(
            value = cycleSec,
            onValueChange = {
              val digits = it.filter { c -> c.isDigit() }.take(2)
              val v = digits.toIntOrNull()
              cycleSec = if (v != null && v > 59) "59" else digits
            },
            label = { Text(if (uk) "Секунди (0–59)" else "Секунды (0–59)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_machine_cycle_sec"),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = baseMotoStr,
            onValueChange = { baseMotoStr = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text(if (uk) "Мотогодини, м/г" else "Моточасы, м/ч") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_machine_moto_hours"),
          )
          OutlinedTextField(
            value = smedTargetStr,
            onValueChange = { smedTargetStr = it.filter { c -> c.isDigit() }.take(3) },
            label = { Text(if (uk) "SMED норма, хв" else "SMED норма, мин") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("edit_machine_smed_target"),
          )
        }
        Text(if (uk) "Оператор:" else "Оператор:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(employees.filter { it.roleEnum == UserRole.OPERATOR || it.roleEnum == UserRole.ADMIN }) { emp ->
            FilterChip(
              selected = opId == emp.id,
              onClick = { opId = emp.id },
              label = { Text(emp.fullName.substringBefore(" ")) },
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (uk) "Шкала витрати прутка" else "Шкала расхода прутка",
            style = MaterialTheme.typography.bodyMedium,
          )
          Switch(
            checked = barEnabled,
            onCheckedChange = { barEnabled = it },
            modifier = Modifier.testTag("edit_machine_bar_enabled"),
          )
        }
        if (barEnabled) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(s.autoPauseBar, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Switch(
              checked = autoPauseOnLowBar,
              onCheckedChange = { autoPauseOnLowBar = it },
              modifier = Modifier.testTag("edit_machine_bar_autopause"),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = barLen,
              onValueChange = { barLen = it.filter { c -> c.isDigit() } },
              label = { Text("${s.barLabel} мм") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = partLen,
              onValueChange = { partLen = it.filter { c -> c.isDigit() || c == '.' } },
              label = { Text(if (uk) "Дет. мм" else "Дет. мм") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = cutoff,
              onValueChange = { cutoff = it.filter { c -> c.isDigit() || c == '.' } },
              label = { Text(if (uk) "Відріз мм" else "Отрез мм") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          OutlinedTextField(
            value = barRemaining,
            onValueChange = { barRemaining = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text(if (uk) "Залишок прутка, мм" else "Остаток прутка, мм") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_machine_bar_remaining"),
          )
          if (barInventoryItems.isNotEmpty()) {
            Text(
              text = if (uk) "Позиція складу для автосписання:" else "Позиция склада для автосписания:",
              style = MaterialTheme.typography.labelMedium,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              item {
                FilterChip(
                  selected = barMaterialItemId == null,
                  onClick = { barMaterialItemId = null },
                  label = { Text("—") },
                )
              }
              items(barInventoryItems) { barItem ->
                FilterChip(
                  selected = barMaterialItemId == barItem.id,
                  onClick = { barMaterialItemId = barItem.id },
                  label = {
                    Text("${barItem.materialGrade.ifBlank { barItem.name }} Ø${InventoryCalculator.formatQty(barItem.diameterMm)}")
                  },
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val len = (barLen.toDoubleOrNull() ?: 3000.0).coerceAtLeast(0.0)
          val remInput = barRemaining.toDoubleOrNull()
          val rem =
            when {
              !barEnabled -> 0.0
              remInput != null -> remInput.coerceIn(0.0, len.coerceAtLeast(remInput))
              isNew -> len
              else -> initial.barRemainingMm.coerceIn(0.0, len)
            }
          val combinedCycle = FormatUtils.combineCycleTime(
            minutes = cycleMin.toIntOrNull() ?: 0,
            seconds = cycleSec.toIntOrNull() ?: 0,
          )
          onSave(
            initial.copy(
              code = code.trim(),
              name = name.trim().ifBlank { code.trim() },
              machineType = type.trim(),
              workshop = workshop.trim().ifBlank { "Цех №1" },
              currentOrder = order.trim(),
              targetQty = targetQty.toIntOrNull() ?: 100,
              cycleTimeSec = combinedCycle,
              assignedOperatorId = opId,
              barStockEnabled = barEnabled,
              barLengthMm = len,
              barRemainingMm = rem,
              autoPauseOnLowBar = if (barEnabled) autoPauseOnLowBar else false,
              barMaterialItemId = if (barEnabled) barMaterialItemId else null,
              partLengthMm = partLen.toDoubleOrNull() ?: 40.0,
              cutoffMm = cutoff.toDoubleOrNull() ?: 3.0,
              baseMotoHours = (baseMotoStr.toDoubleOrNull() ?: initial.baseMotoHours).coerceAtLeast(0.0),
              setupTargetMin = (smedTargetStr.toIntOrNull() ?: initial.setupTargetMin).coerceIn(5, 480),
            )
          )
        },
        enabled = code.isNotBlank(),
        modifier = Modifier.testTag("save_machine_btn"),
      ) {
        Text(s.save)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}
