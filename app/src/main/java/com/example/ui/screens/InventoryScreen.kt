package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Output
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MovementType
import com.example.data.UserRole
import com.example.data.localizedLabel
import com.example.domain.FormatUtils
import com.example.domain.InventoryCalculator
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import java.util.UUID

private enum class InventoryMode { STOCK, MOVEMENTS }

private enum class InventoryFilterChip {
  ALL,
  LOW,
  BAR_STOCK,
  INSERT,
  END_MILL,
  DRILL,
  COOLANT;

  fun label(lang: AppLanguage): String =
    when (this) {
      ALL -> if (lang == AppLanguage.UK) "Усі" else "Все"
      LOW -> if (lang == AppLanguage.UK) "Мало" else "Мало"
      BAR_STOCK -> InventoryCategory.BAR_STOCK.localizedLabel(lang)
      INSERT -> InventoryCategory.INSERT.localizedLabel(lang)
      END_MILL -> InventoryCategory.END_MILL.localizedLabel(lang)
      DRILL -> InventoryCategory.DRILL.localizedLabel(lang)
      COOLANT -> InventoryCategory.COOLANT.localizedLabel(lang)
    }
}

@Composable
fun InventoryScreen(
  items: List<InventoryItemEntity>,
  movements: List<InventoryMovementEntity>,
  employees: List<EmployeeEntity>,
  machines: List<MachineEntity>,
  currentUser: EmployeeEntity,
  canEditStock: Boolean,
  onSaveItem: (InventoryItemEntity, Boolean) -> Unit,
  onDeleteItem: (InventoryItemEntity) -> Unit,
  onRecordMovement: (
    item: InventoryItemEntity,
    type: MovementType,
    amount: Double,
    employeeId: String?,
    employeeName: String,
    machineId: String?,
    machineCode: String,
    note: String,
  ) -> Unit,
  onBuildInventoryCsv: suspend () -> String = { "" },
  onBuildMovementsCsv: suspend () -> String = { "" },
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val isAdmin = currentUser.roleEnum == UserRole.ADMIN
  val allowManage = isAdmin || canEditStock

  var mode by remember { mutableStateOf(InventoryMode.STOCK) }
  var selectedFilter by remember { mutableStateOf(InventoryFilterChip.ALL) }
  var searchQuery by remember { mutableStateOf("") }

  var issueTarget by remember { mutableStateOf<InventoryItemEntity?>(null) }
  var receiptTarget by remember { mutableStateOf<InventoryItemEntity?>(null) }
  var editTarget by remember { mutableStateOf<Pair<InventoryItemEntity, Boolean>?>(null) }
  var deleteTarget by remember { mutableStateOf<InventoryItemEntity?>(null) }
  var showScanner by remember { mutableStateOf(false) }

  val lowStockCount = remember(items) { items.count { it.isLowStock } }
  val totalBars = remember(items) {
    items.filter { it.categoryEnum == InventoryCategory.BAR_STOCK && it.unit.equals("шт", ignoreCase = true) }
      .sumOf { it.quantity }
  }

  val filteredItems = remember(items, selectedFilter, searchQuery) {
    val q = searchQuery.trim().lowercase()
    items.filter { item ->
      val catOk =
        when (selectedFilter) {
          InventoryFilterChip.ALL -> true
          InventoryFilterChip.LOW -> item.isLowStock
          InventoryFilterChip.BAR_STOCK -> item.categoryEnum == InventoryCategory.BAR_STOCK
          InventoryFilterChip.INSERT -> item.categoryEnum == InventoryCategory.INSERT
          InventoryFilterChip.END_MILL -> item.categoryEnum == InventoryCategory.END_MILL
          InventoryFilterChip.DRILL -> item.categoryEnum == InventoryCategory.DRILL
          InventoryFilterChip.COOLANT -> item.categoryEnum == InventoryCategory.COOLANT
        }
      val searchOk =
        q.isEmpty() ||
          item.name.lowercase().contains(q) ||
          item.sku.lowercase().contains(q) ||
          item.materialGrade.lowercase().contains(q) ||
          item.location.lowercase().contains(q) ||
          (item.diameterMm > 0.0 && InventoryCalculator.formatQty(item.diameterMm).contains(q))
      catOk && searchOk
    }
  }

  Scaffold(
    floatingActionButton = {
      if (allowManage && mode == InventoryMode.STOCK) {
        FloatingActionButton(
          onClick = {
            editTarget =
              InventoryItemEntity(
                id = "inv-${UUID.randomUUID().toString().take(8)}",
                sku = "",
                name = "",
                category = InventoryCategory.BAR_STOCK.name,
                unitLengthMm = 3000.0,
                unit = "шт",
                quantity = 0.0,
                minQuantity = 3.0,
              ) to true
          },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("add_inventory_item_fab"),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = if (uk) "Додати позицію" else "Добавить позицию")
        }
      }
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPad ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPad)) {
      // Top Mode Chips + CSV export
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = mode == InventoryMode.STOCK,
            onClick = { mode = InventoryMode.STOCK },
            leadingIcon = { Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (uk) "Залишки (${items.size})" else "Остатки (${items.size})") },
            modifier = Modifier.testTag("inventory_mode_stock"),
          )
          FilterChip(
            selected = mode == InventoryMode.MOVEMENTS,
            onClick = { mode = InventoryMode.MOVEMENTS },
            leadingIcon = { Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (uk) "Рух (${movements.size})" else "Движения (${movements.size})") },
            modifier = Modifier.testTag("inventory_mode_movements"),
          )
        }
        IconButton(
          onClick = {
            scope.launch {
              val csv = if (mode == InventoryMode.STOCK) onBuildInventoryCsv() else onBuildMovementsCsv()
              if (csv.isNotBlank()) {
                val title =
                  if (mode == InventoryMode.STOCK) {
                    if (uk) "Склад залишки CSV" else "Склад остатки CSV"
                  } else {
                    if (uk) "Склад рух CSV" else "Склад движения CSV"
                  }
                val share =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "$title · CNC Plus WPA")
                    putExtra(Intent.EXTRA_TEXT, csv)
                  }
                context.startActivity(Intent.createChooser(share, title))
              }
            }
          },
          modifier = Modifier.testTag("inventory_export_csv_btn"),
        ) {
          Icon(
            Icons.Outlined.FileDownload,
            contentDescription = if (uk) "Експорт CSV" else "Экспорт CSV",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      if (mode == InventoryMode.STOCK) {
        // KPI Summary Strip
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          InventoryKpiCard(
            label = if (uk) "Позицій" else "Позиций",
            value = items.size.toString(),
            accent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
          )
          InventoryKpiCard(
            label = if (uk) "Низький зал." else "Низкий ост.",
            value = lowStockCount.toString(),
            accent = if (lowStockCount > 0) StatusAlarm else StatusRunning,
            modifier = Modifier.weight(1f),
          )
          InventoryKpiCard(
            label = if (uk) "Прутків, шт" else "Прутков, шт",
            value = InventoryCalculator.formatQty(totalBars),
            accent = StatusPaused,
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(Modifier.height(8.dp))

        // Search by name / SKU / metal grade / diameter + QR/Barcode scan
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            placeholder = {
              Text(
                if (uk) "Пошук: назва, артикул, марка..."
                else "Поиск: название, артикул, марка..."
              )
            },
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("inventory_search_input"),
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(52.dp),
          ) {
            IconButton(
              onClick = { showScanner = true },
              modifier = Modifier.fillMaxSize().testTag("inventory_scan_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.QrCodeScanner,
                contentDescription = if (uk) "Сканувати штрих-код або QR" else "Сканировать штрих-код или QR",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
        }

        if (showScanner) {
          BackHandler { showScanner = false }
          BarcodeScannerDialog(
            title = if (uk) "Сканер інструменту / прутка" else "Сканер инструмента / прутка",
            hint =
              if (uk) "Наведіть на QR або штрих-код артикулу (SKU) чи ID позиції"
              else "Наведите на QR или штрих-код артикула (SKU) или ID позиции",
            onDismiss = { showScanner = false },
            onCodeScanned = { rawCode ->
              showScanner = false
              val q = rawCode.trim()
              val match =
                items.firstOrNull {
                  it.id.equals(q, ignoreCase = true) ||
                    (it.sku.isNotBlank() && it.sku.equals(q, ignoreCase = true))
                } ?: items.firstOrNull {
                  it.name.contains(q, ignoreCase = true) || it.sku.contains(q, ignoreCase = true)
                }
              if (match != null) {
                issueTarget = match
              } else {
                searchQuery = q
              }
            },
          )
        }

        // Category Filter Chips
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(InventoryFilterChip.entries) { chip ->
            val labelText =
              if (chip == InventoryFilterChip.LOW && lowStockCount > 0) "${chip.label(s.lang)} ($lowStockCount)"
              else chip.label(s.lang)
            FilterChip(
              selected = selectedFilter == chip,
              onClick = { selectedFilter = chip },
              label = { Text(labelText) },
              modifier = Modifier.testTag("inv_filter_${chip.name.lowercase()}"),
            )
          }
        }

        if (filteredItems.isEmpty()) {
          Column(
            modifier = Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
          ) {
            Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(
              text = if (uk) "Нічого не знайдено" else "Ничего не найдено",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(filteredItems, key = { it.id }) { item ->
              InventoryItemCard(
                item = item,
                isAdmin = isAdmin,
                allowManage = allowManage,
                onIssueClick = { issueTarget = item },
                onReceiptClick = { receiptTarget = item },
                onEditClick = { editTarget = item to false },
                onDeleteClick = { deleteTarget = item },
              )
            }
          }
        }
      } else {
        // Movement History Tab
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (movements.isEmpty()) {
            item {
              IndustrialCard {
                Text(
                  text = if (uk) "Історія руху поки порожня" else "История движений пока пуста",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          } else {
            items(movements, key = { it.id }) { mv ->
              val isReceipt = mv.quantityDelta >= 0.0
              val accent =
                when (mv.typeEnum) {
                  MovementType.RECEIPT -> StatusRunning
                  MovementType.AUTO_DEDUCT -> MaterialTheme.colorScheme.primary
                  MovementType.ISSUE -> StatusPaused
                  MovementType.ADJUST -> MaterialTheme.colorScheme.onSurfaceVariant
                }
              IndustrialCard {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  StatusPill(
                    label = mv.typeEnum.localizedLabel(s.lang),
                    color = accent,
                    backgroundColor = accent.copy(alpha = 0.14f),
                  )
                  MonoValue(
                    text = "${if (isReceipt) "+" else ""}${InventoryCalculator.formatQty(mv.quantityDelta)}",
                    color = if (isReceipt) StatusRunning else StatusAlarm,
                    fontSizeSp = 15,
                    fontWeight = FontWeight.Bold,
                  )
                }
                Spacer(Modifier.height(4.dp))
                Text(mv.itemName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val who = buildString {
                  if (mv.employeeName.isNotBlank()) append(mv.employeeName)
                  if (mv.machineCode.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(mv.machineCode)
                  }
                }
                if (who.isNotBlank()) {
                  Text(who, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "${if (uk) "Залишок" else "Остаток"}: ${InventoryCalculator.formatQty(mv.balanceAfter)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = FormatUtils.formatDateTime(mv.createdAt),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                if (mv.note.isNotBlank()) {
                  Spacer(Modifier.height(2.dp))
                  Text(mv.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
              }
            }
          }
          item { Spacer(Modifier.height(16.dp)) }
        }
      }
    }
  }

  issueTarget?.let { item ->
    BackHandler { issueTarget = null }
    IssueInventoryDialog(
      item = item,
      employees = employees,
      machines = machines,
      onDismiss = { issueTarget = null },
      onConfirm = { amount, empId, empName, machId, machCode, note ->
        issueTarget = null
        onRecordMovement(item, MovementType.ISSUE, amount, empId, empName, machId, machCode, note)
      },
    )
  }

  receiptTarget?.let { item ->
    BackHandler { receiptTarget = null }
    ReceiptInventoryDialog(
      item = item,
      onDismiss = { receiptTarget = null },
      onConfirm = { amount, note ->
        receiptTarget = null
        onRecordMovement(item, MovementType.RECEIPT, amount, currentUser.id, currentUser.fullName, null, "", note)
      },
    )
  }

  editTarget?.let { (item, isNew) ->
    BackHandler { editTarget = null }
    EditInventoryItemDialog(
      initial = item,
      isNew = isNew,
      onDismiss = { editTarget = null },
      onSave = { updated ->
        editTarget = null
        onSaveItem(updated, isNew)
      },
    )
  }

  deleteTarget?.let { item ->
    BackHandler { deleteTarget = null }
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = StatusAlarm) },
      title = { Text(if (uk) "Видалити позицію?" else "Удалить позицию?") },
      text = {
        Text(
          if (uk) "«${item.name}» буде видалено зі складу."
          else "«${item.name}» будет удалено со склада."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            deleteTarget = null
            onDeleteItem(item)
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
          modifier = Modifier.testTag("confirm_delete_inv_btn"),
        ) { Text(s.delete) }
      },
      dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(s.cancel) } },
    )
  }
}

@Composable
private fun InventoryKpiCard(
  label: String,
  value: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, LocalCncColors.current.cardBorder),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MonoValue(text = value, color = accent, fontSizeSp = 18, fontWeight = FontWeight.Bold)
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun InventoryItemCard(
  item: InventoryItemEntity,
  isAdmin: Boolean,
  allowManage: Boolean,
  onIssueClick: () -> Unit,
  onReceiptClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val statusColor =
    when {
      item.isEmpty -> StatusAlarm
      item.isLowStock -> StatusPaused
      else -> StatusRunning
    }
  val statusLabel =
    when {
      item.isEmpty -> if (uk) "ПУСТО" else "ПУСТО"
      item.isLowStock -> if (uk) "МАЛО" else "МАЛО"
      else -> "OK"
    }

  IndustrialCard(borderColor = if (item.isLowStock) statusColor.copy(alpha = 0.65f) else null) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusPill(label = statusLabel, color = statusColor, backgroundColor = statusColor.copy(alpha = 0.14f), pulsing = item.isEmpty)
          Text(
            text = item.categoryEnum.localizedLabel(s.lang),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (item.sku.isNotBlank()) {
            Text(
              text = item.sku,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
        Spacer(Modifier.height(4.dp))
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val specs = buildList {
          if (item.materialGrade.isNotBlank()) add(item.materialGrade)
          if (item.diameterMm > 0.0) add("Ø${InventoryCalculator.formatQty(item.diameterMm)} мм")
          if (item.unitLengthMm > 0.0) add("L=${InventoryCalculator.formatQty(item.unitLengthMm)} мм")
          if (item.location.isNotBlank()) add(item.location)
        }.joinToString(" · ")
        if (specs.isNotBlank()) {
          Text(
            text = specs,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Column(horizontalAlignment = Alignment.End) {
        MonoValue(
          text = "${InventoryCalculator.formatQty(item.quantity)} ${item.unit}",
          color = statusColor,
          fontSizeSp = 17,
          fontWeight = FontWeight.Bold,
        )
        Text(
          text = "${if (uk) "мін" else "мин"}: ${InventoryCalculator.formatQty(item.minQuantity)}",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(
      progress = { item.stockFraction },
      modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
      color = statusColor,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
      strokeCap = StrokeCap.Round,
    )

    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Button(
        onClick = onIssueClick,
        enabled = !item.isEmpty,
        modifier = Modifier.weight(1f).height(48.dp).testTag("inv_issue_btn_${item.id}"),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
      ) {
        Icon(Icons.Outlined.Output, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(if (uk) "Видати" else "Выдать", maxLines = 1)
      }
      if (allowManage) {
        OutlinedButton(
          onClick = onReceiptClick,
          modifier = Modifier.weight(1f).height(48.dp).testTag("inv_receipt_btn_${item.id}"),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (uk) "Прихід" else "Приход", maxLines = 1)
        }
        IconButton(onClick = onEditClick, modifier = Modifier.testTag("inv_edit_btn_${item.id}")) {
          Icon(Icons.Outlined.Edit, contentDescription = s.paramsTooltip)
        }
      }
      if (isAdmin) {
        IconButton(onClick = onDeleteClick, modifier = Modifier.testTag("inv_delete_btn_${item.id}")) {
          Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = StatusAlarm)
        }
      }
    }
  }
}

@Composable
private fun IssueInventoryDialog(
  item: InventoryItemEntity,
  employees: List<EmployeeEntity>,
  machines: List<MachineEntity>,
  onDismiss: () -> Unit,
  onConfirm: (amount: Double, empId: String?, empName: String, machineId: String?, machineCode: String, note: String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var qtyStr by remember { mutableStateOf("1") }
  var selectedEmp by remember { mutableStateOf(employees.firstOrNull { it.roleEnum == UserRole.OPERATOR } ?: employees.firstOrNull()) }
  var manualName by remember { mutableStateOf(selectedEmp?.fullName.orEmpty()) }
  var selectedMachine by remember { mutableStateOf<MachineEntity?>(null) }
  var note by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (uk) "Видача інструменту / матеріалу" else "Выдача инструмента / материала") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("${item.name} (${InventoryCalculator.formatQty(item.quantity)} ${item.unit})", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
          value = qtyStr,
          onValueChange = { qtyStr = it.filter { c -> c.isDigit() || c == '.' } },
          label = { Text("${if (uk) "Кількість" else "Количество"} (${item.unit})") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("issue_qty_input"),
        )
        Text(if (uk) "Кому (оберіть або введіть прізвище):" else "Кому (выберите или введите фамилию):", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(employees) { emp ->
            FilterChip(
              selected = selectedEmp?.id == emp.id,
              onClick = {
                selectedEmp = emp
                manualName = emp.fullName
              },
              label = { Text(emp.fullName.substringBefore(" ")) },
            )
          }
        }
        OutlinedTextField(
          value = manualName,
          onValueChange = {
            manualName = it
            if (selectedEmp?.fullName != it) selectedEmp = null
          },
          label = { Text(if (uk) "ПІБ / прізвище оператора" else "ФИО / фамилия оператора") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("issue_operator_name_input"),
        )
        Text(if (uk) "Верстат (необов'язково):" else "Станок (необязательно):", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedMachine == null,
              onClick = { selectedMachine = null },
              label = { Text("—") },
            )
          }
          items(machines) { m ->
            FilterChip(
              selected = selectedMachine?.id == m.id,
              onClick = { selectedMachine = m },
              label = { Text(m.code) },
            )
          }
        }
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(s.noteLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      val amount = qtyStr.toDoubleOrNull() ?: 0.0
      Button(
        onClick = {
          onConfirm(
            amount,
            selectedEmp?.id,
            manualName.trim(),
            selectedMachine?.id,
            selectedMachine?.code.orEmpty(),
            note,
          )
        },
        enabled = amount > 0.0 && manualName.isNotBlank(),
        modifier = Modifier.testTag("confirm_issue_btn"),
      ) { Text(if (uk) "Видати" else "Выдать") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun ReceiptInventoryDialog(
  item: InventoryItemEntity,
  onDismiss: () -> Unit,
  onConfirm: (amount: Double, note: String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var qtyStr by remember { mutableStateOf("5") }
  var note by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (uk) "Прихід на склад" else "Приход на склад") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(item.name, style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
          value = qtyStr,
          onValueChange = { qtyStr = it.filter { c -> c.isDigit() || c == '.' } },
          label = { Text("${if (uk) "Додати кількість" else "Добавить количество"} (${item.unit})") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("receipt_qty_input"),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(if (uk) "Постачальник / коментар" else "Поставщик / комментарий") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      val amount = qtyStr.toDoubleOrNull() ?: 0.0
      Button(
        onClick = { onConfirm(amount, note) },
        enabled = amount > 0.0,
        modifier = Modifier.testTag("confirm_receipt_btn"),
      ) { Text(if (uk) "Оприбуткувати" else "Оприходовать") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun EditInventoryItemDialog(
  initial: InventoryItemEntity,
  isNew: Boolean,
  onDismiss: () -> Unit,
  onSave: (InventoryItemEntity) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var sku by remember { mutableStateOf(initial.sku) }
  var name by remember { mutableStateOf(initial.name) }
  var category by remember { mutableStateOf(initial.categoryEnum) }
  var grade by remember { mutableStateOf(initial.materialGrade) }
  var diameter by remember { mutableStateOf(if (initial.diameterMm > 0.0) InventoryCalculator.formatQty(initial.diameterMm) else "") }
  var lengthMm by remember { mutableStateOf(if (initial.unitLengthMm > 0.0) InventoryCalculator.formatQty(initial.unitLengthMm) else "") }
  var unit by remember { mutableStateOf(initial.unit) }
  var qty by remember { mutableStateOf(InventoryCalculator.formatQty(initial.quantity)) }
  var minQty by remember { mutableStateOf(InventoryCalculator.formatQty(initial.minQuantity)) }
  var location by remember { mutableStateOf(initial.location) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        if (isNew) {
          if (uk) "Нова позиція складу" else "Новая позиция склада"
        } else {
          if (uk) "Редагувати позицію" else "Редактировать позицию"
        }
      )
    },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(InventoryCategory.entries) { cat ->
            FilterChip(
              selected = category == cat,
              onClick = { category = cat },
              label = { Text(cat.localizedLabel(s.lang)) },
            )
          }
        }
        OutlinedTextField(
          value = sku,
          onValueChange = { sku = it },
          label = { Text(if (uk) "Артикул (напр. BR-ST45-40)" else "Артикул (напр. BR-ST45-40)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(if (uk) "Назва позиції" else "Название позиции") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("inv_name_input"),
        )
        OutlinedTextField(
          value = grade,
          onValueChange = { grade = it },
          label = { Text(if (uk) "Марка металу / сплав" else "Марка металла / сплав") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = diameter,
            onValueChange = { diameter = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text("Ø, мм") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = lengthMm,
            onValueChange = { lengthMm = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text(if (uk) "Довжина, мм" else "Длина, мм") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = qty,
            onValueChange = { qty = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text(if (uk) "Залишок" else "Остаток") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = minQty,
            onValueChange = { minQty = it.filter { c -> c.isDigit() || c == '.' } },
            label = { Text(if (uk) "Мін. залишок" else "Мин. остаток") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = unit,
            onValueChange = { unit = it.take(6) },
            label = { Text(if (uk) "Од." else "Ед.") },
            singleLine = true,
            modifier = Modifier.weight(0.7f),
          )
        }
        OutlinedTextField(
          value = location,
          onValueChange = { location = it },
          label = { Text(if (uk) "Стелаж / комірка" else "Стеллаж / ячейка") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (category == InventoryCategory.BAR_STOCK) {
          Text(
            text =
              if (uk) "Підказка: при заміні прутка на станку можна вибрати цю позицію для автосписання."
              else "Подсказка: при замене прутка на станке можно выбрать эту позицию для автосписания.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            initial.copy(
              sku = sku,
              name = name,
              category = category.name,
              materialGrade = grade,
              diameterMm = diameter.toDoubleOrNull() ?: 0.0,
              unitLengthMm = lengthMm.toDoubleOrNull() ?: 0.0,
              unit = unit.ifBlank { "шт" },
              quantity = qty.toDoubleOrNull() ?: 0.0,
              minQuantity = minQty.toDoubleOrNull() ?: 0.0,
              location = location,
            )
          )
        },
        enabled = name.isNotBlank(),
        modifier = Modifier.testTag("save_inv_item_btn"),
      ) { Text(s.save) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}
