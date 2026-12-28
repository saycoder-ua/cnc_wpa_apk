package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Queue
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.MovementType
import com.example.data.ProductionOrderEntity
import com.example.data.ShiftChecklistEntity
import com.example.data.UserRole
import com.example.data.labelFor
import com.example.data.localizedLabel
import com.example.domain.CheckItemResult
import com.example.domain.FormatUtils
import com.example.domain.InventoryCalculator
import com.example.domain.QualityToleranceEngine
import com.example.domain.ShiftChecklistHelper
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
  employees: List<EmployeeEntity>,
  currentUser: EmployeeEntity,
  nowMillis: Long,
  canControl: (MachineEntity) -> Boolean,
  canReportScrap: Boolean,
  onStart: (MachineEntity) -> Unit,
  onPauseWithReason: (MachineEntity, Int, String, Boolean) -> Unit,
  onAdjustQty: (MachineEntity, Int) -> Unit,
  onReloadBar: (MachineEntity, Double, String?) -> Unit,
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
  onAddOrder: (machineId: String, partCode: String, material: String, targetQty: Int, cycleTimeSec: Int) -> Unit,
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
  var pauseTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var defectTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var historyTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var queueTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var barReloadTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var checklistTarget by remember { mutableStateOf<MachineEntity?>(null) }
  var quickIssueTarget by remember { mutableStateOf<MachineEntity?>(null) }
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
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp),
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
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(filtered, key = { it.id }) { m ->
          val controllable = canControl(m)
          val opName = empMap[m.assignedOperatorId]?.fullName ?: s.unassigned
          val queuedCount = orders.count { it.machineId == m.id && it.status == "QUEUED" }
          val latestChecklist = checklists.firstOrNull { it.machineId == m.id }
          MachineDetailCard(
            machine = m,
            operatorName = opName,
            queuedOrdersCount = queuedCount,
            latestChecklist = latestChecklist,
            nowMillis = nowMillis,
            controllable = controllable,
            isAdmin = isAdmin,
            canReportScrap = canReportScrap || isAdmin,
            onStart = { onStart(m) },
            onPauseClick = { pauseTarget = m },
            onDefectClick = { defectTarget = m },
            onQueueClick = { queueTarget = m },
            onHistoryClick = { historyTarget = m },
            onChecklistClick = { checklistTarget = m },
            onQuickIssueClick = { quickIssueTarget = m },
            onEditClick = { editTarget = m to false },
            onDeleteClick = { deleteTarget = m },
            onAdjustQty = { delta -> onAdjustQty(m, delta) },
            onReloadBar = { barReloadTarget = m },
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
    OrderQueueDialog(
      machine = target,
      orders = orders.filter { it.machineId == target.id },
      controllable = canControl(target),
      onDismiss = { queueTarget = null },
      onAddOrder = { code, mat, qty, cyc -> onAddOrder(target.id, code, mat, qty, cyc) },
      onActivateOrder = { order ->
        onActivateOrder(target, order)
        queueTarget = null
      },
      onPromoteNext = {
        onPromoteNextOrder(target)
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
          Text(
            if (uk) {
              "Поточний залишок: ${"%.0f".format(target.barRemainingMm)} мм (${target.barPartsRemaining} ${s.pcs}).\n" +
                "Завантажити новий пруток #${target.barTotalCount + 1} довжиною ${"%.0f".format(target.barLengthMm)} мм?"
            } else {
              "Текущий остаток: ${"%.0f".format(target.barRemainingMm)} мм (${target.barPartsRemaining} ${s.pcs}).\n" +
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
  queuedOrdersCount: Int,
  latestChecklist: ShiftChecklistEntity?,
  nowMillis: Long,
  controllable: Boolean,
  isAdmin: Boolean,
  canReportScrap: Boolean,
  onStart: () -> Unit,
  onPauseClick: () -> Unit,
  onDefectClick: () -> Unit,
  onQueueClick: () -> Unit,
  onHistoryClick: () -> Unit,
  onChecklistClick: () -> Unit,
  onQuickIssueClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
  onAdjustQty: (Int) -> Unit,
  onReloadBar: () -> Unit,
  onToggleAutoPause: (Boolean) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val statusColor = machineStatusColor(machine.statusEnum)
  val statusBg = machineStatusBg(machine.statusEnum)
  val elapsed = machine.currentElapsedRunMillis(nowMillis)
  val estRemainingSec =
    ((machine.targetQty - machine.completedQty).coerceAtLeast(0) * machine.cycleTimeSec).toLong()

  IndustrialCard(borderColor = if (machine.statusEnum == MachineStatus.ALARM) StatusAlarm else null) {
    // Header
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
            color = MaterialTheme.colorScheme.primary,
          )
          StatusPill(
            label = machine.statusEnum.localizedLabel(LocalStrings.current.lang),
            color = statusColor,
            backgroundColor = statusBg,
            pulsing = machine.statusEnum == MachineStatus.RUNNING || machine.statusEnum == MachineStatus.ALARM,
          )
        }
        Spacer(Modifier.height(4.dp))
        Text(text = machine.name, style = MaterialTheme.typography.titleMedium)
        Text(
          text = "${machine.workshop} · ${machine.machineType} · $operatorName",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row {
        IconButton(onClick = onQueueClick, modifier = Modifier.testTag("queue_btn_${machine.id}")) {
          Icon(
            Icons.Outlined.Queue,
            contentDescription = if (uk) "Черга замовлень" else "Очередь заказов",
            tint = if (queuedOrdersCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        IconButton(onClick = onHistoryClick, modifier = Modifier.testTag("history_btn_${machine.id}")) {
          Icon(Icons.Outlined.History, contentDescription = s.historyTooltip)
        }
        if (controllable) {
          IconButton(onClick = onEditClick, modifier = Modifier.testTag("edit_machine_btn_${machine.id}")) {
            Icon(Icons.Outlined.Edit, contentDescription = s.paramsTooltip)
          }
        }
        if (isAdmin) {
          IconButton(onClick = onDeleteClick, modifier = Modifier.testTag("delete_machine_btn_${machine.id}")) {
            Icon(
              Icons.Outlined.DeleteOutline,
              contentDescription = if (uk) "Видалити верстат" else "Удалить станок",
              tint = StatusAlarm,
            )
          }
        }
      }
    }

    Spacer(Modifier.height(10.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(Modifier.height(10.dp))

    // Order & Live Timer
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
            "${s.cycleLabel}: ${FormatUtils.formatCycleTime(machine.cycleTimeSec, s.lang)} · ${s.leftApprox} ≈ ${FormatUtils.formatDurationHms(estRemainingSec * 1000L)}" +
              (if (queuedOrdersCount > 0) " · ${if (uk) "черга" else "очередь"}: $queuedOrdersCount" else ""),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      MonoValue(
        text = FormatUtils.formatDurationHms(elapsed),
        color = statusColor,
        fontSizeSp = 19,
        fontWeight = FontWeight.Bold,
      )
    }

    if (machine.currentDowntimeReasonCode != null && machine.statusEnum != MachineStatus.RUNNING) {
      Spacer(Modifier.height(6.dp))
      Text(
        text = "${s.reasonPrefix} #${machine.currentDowntimeReasonCode}: ${DowntimeCatalog.labelFor(machine.currentDowntimeReasonCode, s.lang)}",
        style = MaterialTheme.typography.labelMedium,
        color = statusColor,
      )
    }

    Spacer(Modifier.height(10.dp))

    // Order progress + scrap counter
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = "${s.outputLabel}: ${machine.completedQty} / ${machine.targetQty} ${s.pcs}",
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
      )
      Text(
        text = "${s.scrapKpi}: ${machine.scrapQty} ${s.pcs}",
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
        color = if (machine.scrapQty > 0) StatusAlarm else MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Spacer(Modifier.height(5.dp))
    LinearProgressIndicator(
      progress = { machine.orderProgressFraction },
      modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
      color = StatusRunning,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
      strokeCap = StrokeCap.Round,
    )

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

    // Bar Stock section with Auto-Pause
    if (machine.barStockEnabled) {
      Spacer(Modifier.height(12.dp))
      BarStockGauge(
        remainingMm = machine.barRemainingMm,
        totalMm = machine.barLengthMm,
        partsLeft = machine.barPartsRemaining,
      )
      if (controllable) {
        Spacer(Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.autoPauseBar, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.width(8.dp))
            Switch(
              checked = machine.autoPauseOnLowBar,
              onCheckedChange = onToggleAutoPause,
            )
          }
          TextButton(
            onClick = onReloadBar,
            modifier = Modifier.height(48.dp).testTag("reload_bar_btn_${machine.id}"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("${s.barReloadPrefix}${machine.barTotalCount + 1}")
          }
        }
      }
    }

    // Action Buttons: Run / Pause (11 reasons) / Defect
    Spacer(Modifier.height(10.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (controllable) {
        if (machine.statusEnum != MachineStatus.RUNNING) {
          Button(
            onClick = onStart,
            colors = ButtonDefaults.buttonColors(containerColor = StatusRunning),
            modifier = Modifier.weight(1.2f).height(48.dp).testTag("run_btn_${machine.id}"),
            shape = RoundedCornerShape(12.dp),
          ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(s.startBtn)
          }
        }
        Button(
          onClick = onPauseClick,
          colors = ButtonDefaults.buttonColors(containerColor = StatusPaused),
          modifier = Modifier.weight(1.2f).height(48.dp).testTag("pause_btn_${machine.id}"),
          shape = RoundedCornerShape(12.dp),
        ) {
          Icon(Icons.Outlined.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(s.pauseBtn)
        }
      }
      if (canReportScrap) {
        OutlinedButton(
          onClick = onDefectClick,
          modifier = Modifier.weight(1f).height(48.dp).testTag("defect_btn_${machine.id}"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 6.dp),
        ) {
          Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusAlarm, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(s.scrapBtn, color = StatusAlarm, maxLines = 1)
        }
      }
    }

    // Secondary Shop-Floor Actions: Pre-Shift Checklist + Quick Tool Issue
    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
            if (latestChecklist != null) {
              ShiftChecklistHelper.overallLabel(latestChecklist.overallStatus, s.lang)
            } else {
              if (uk) "Чек-лист" else "Чек-лист"
            },
          color = if (latestChecklist != null) clColor else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      OutlinedButton(
        onClick = onQuickIssueClick,
        modifier = Modifier.weight(1f).height(48.dp).testTag("quick_issue_btn_${machine.id}"),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
      ) {
        Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
          text = if (uk) "Видати інстр." else "Выдать инстр.",
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun DowntimeReasonDialog(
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
private fun ReportDefectDialog(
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
  var barLen by remember { mutableStateOf(initial.barLengthMm.toInt().toString()) }
  var barRemaining by remember {
    mutableStateOf(if (isNew) initial.barLengthMm.toInt().toString() else initial.barRemainingMm.toInt().toString())
  }
  var barMaterialItemId by remember { mutableStateOf(initial.barMaterialItemId) }
  var partLen by remember { mutableStateOf(initial.partLengthMm.toString()) }
  var cutoff by remember { mutableStateOf(initial.cutoffMm.toString()) }
  var opId by remember { mutableStateOf(initial.assignedOperatorId) }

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
          Text(s.autoPauseBar, style = MaterialTheme.typography.bodyMedium)
          Switch(checked = barEnabled, onCheckedChange = { barEnabled = it })
        }
        if (barEnabled) {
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
              barMaterialItemId = if (barEnabled) barMaterialItemId else null,
              partLengthMm = partLen.toDoubleOrNull() ?: 40.0,
              cutoffMm = cutoff.toDoubleOrNull() ?: 3.0,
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
