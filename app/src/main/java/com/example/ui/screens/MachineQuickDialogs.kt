package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MovementType
import com.example.data.ShiftChecklistEntity
import com.example.data.SyncStateKind
import com.example.data.localizedLabel
import com.example.domain.CheckItemResult
import com.example.domain.FormatUtils
import com.example.domain.InventoryCalculator
import com.example.domain.ShiftChecklistHelper
import com.example.sync.PendingSyncSummary
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning

@Composable
fun PreShiftChecklistDialog(
  machine: MachineEntity,
  latestChecklist: ShiftChecklistEntity?,
  onDismiss: () -> Unit,
  onSubmit: (results: Map<String, CheckItemResult>, note: String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val results = remember(machine.id) {
    mutableStateMapOf<String, CheckItemResult>().apply {
      putAll(ShiftChecklistHelper.defaultResults())
    }
  }
  var note by remember(machine.id) { mutableStateOf("") }
  val overall = ShiftChecklistHelper.computeOverallStatus(results)
  val overallColor =
    when (overall) {
      "FAILED" -> StatusAlarm
      "WARNING" -> StatusPaused
      else -> StatusRunning
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(
          text = if (uk) "Приймання ${machine.code}" else "Приёмка ${machine.code}",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = if (uk) "Чек-лист перед зміною" else "Чек-лист перед сменой",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (latestChecklist != null) {
          val prevColor =
            when (latestChecklist.overallStatus) {
              "FAILED" -> StatusAlarm
              "WARNING" -> StatusPaused
              else -> StatusRunning
            }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = if (uk) "Останній: ${FormatUtils.formatDateTime(latestChecklist.createdAt)}"
                  else "Последний: ${FormatUtils.formatDateTime(latestChecklist.createdAt)}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (latestChecklist.operatorName.isNotBlank()) {
                  Text(
                    text = latestChecklist.operatorName,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              StatusPill(
                label = ShiftChecklistHelper.overallLabel(latestChecklist.overallStatus, s.lang),
                color = prevColor,
                backgroundColor = prevColor.copy(alpha = 0.14f),
              )
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (uk) "Результат:" else "Итог:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          StatusPill(
            label = ShiftChecklistHelper.overallLabel(overall, s.lang),
            color = overallColor,
            backgroundColor = overallColor.copy(alpha = 0.15f),
          )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        ShiftChecklistHelper.items.forEach { item ->
          val current = results[item.key] ?: CheckItemResult.OK
          Surface(
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(
              1.dp,
              when (current) {
                CheckItemResult.FAIL -> StatusAlarm.copy(alpha = 0.6f)
                CheckItemResult.WARN -> StatusPaused.copy(alpha = 0.6f)
                CheckItemResult.OK -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
              },
            ),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = item.title(s.lang),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                CheckItemResult.entries.forEach { option ->
                  FilterChip(
                    selected = current == option,
                    onClick = { results[item.key] = option },
                    label = {
                      Text(
                        text = option.label(s.lang),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelSmall,
                      )
                    },
                    modifier = Modifier.weight(1f).testTag("checklist_${item.key}_${option.code}"),
                  )
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(if (uk) "Коментар / зауваження" else "Комментарий / замечания") },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("checklist_note_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(results.toMap(), note.trim()) },
        modifier = Modifier.testTag("checklist_submit_button"),
      ) {
        Text(if (uk) "Зберегти чек-лист" else "Сохранить чек-лист")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(if (uk) "Скасувати" else "Отмена") }
    },
  )
}

@Composable
fun QuickIssueToolDialog(
  machine: MachineEntity,
  inventoryItems: List<InventoryItemEntity>,
  employees: List<EmployeeEntity>,
  currentUser: EmployeeEntity,
  onDismiss: () -> Unit,
  onIssue: (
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
  var search by remember { mutableStateOf("") }
  var selectedCategory by remember { mutableStateOf<InventoryCategory?>(null) }
  var selectedItem by remember(inventoryItems) {
    mutableStateOf(
      inventoryItems.firstOrNull {
        it.categoryEnum != InventoryCategory.BAR_STOCK && it.quantity > 0.0
      } ?: inventoryItems.firstOrNull()
    )
  }
  var qtyText by remember { mutableStateOf("1") }
  val defaultEmp =
    remember(machine.assignedOperatorId, employees, currentUser) {
      employees.firstOrNull { it.id == machine.assignedOperatorId } ?: currentUser
    }
  var employeeName by remember(defaultEmp.id) { mutableStateOf(defaultEmp.fullName) }
  var selectedEmployeeId by remember(defaultEmp.id) { mutableStateOf<String?>(defaultEmp.id) }
  var note by remember { mutableStateOf("") }

  val filtered =
    remember(inventoryItems, search, selectedCategory) {
      val q = search.trim().lowercase()
      inventoryItems.filter { item ->
        val catOk = selectedCategory == null || item.categoryEnum == selectedCategory
        val qOk =
          q.isEmpty() ||
            item.name.lowercase().contains(q) ||
            item.sku.lowercase().contains(q) ||
            item.materialGrade.lowercase().contains(q)
        catOk && qOk
      }
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(
          text = if (uk) "Видача на ${machine.code}" else "Выдача на ${machine.code}",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = if (uk) "Швидке списання інструменту зі складу" else "Быстрое списание инструмента со склада",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = search,
          onValueChange = { search = it },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
          placeholder = { Text(if (uk) "Пошук пластини, фрези, марки…" else "Поиск пластины, фрезы, марки…") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("quick_issue_search"),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedCategory == null,
              onClick = { selectedCategory = null },
              label = { Text(if (uk) "Усі" else "Все") },
            )
          }
          items(InventoryCategory.entries.filter { it != InventoryCategory.OTHER }) { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
              label = { Text(cat.localizedLabel(s.lang)) },
            )
          }
        }

        if (filtered.isEmpty()) {
          Text(
            text = if (uk) "На складі не знайдено позицій" else "На складе не найдено позиций",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 170.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            filtered.take(20).forEach { item ->
              val isSelected = selectedItem?.id == item.id
              val stockColor =
                when {
                  item.isEmpty -> StatusAlarm
                  item.isLowStock -> StatusPaused
                  else -> StatusRunning
                }
              Surface(
                onClick = { selectedItem = item },
                shape = RoundedCornerShape(10.dp),
                color =
                  if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border =
                  if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                  else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().testTag("quick_issue_item_${item.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = item.name,
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = listOfNotNull(
                        item.sku.takeIf { it.isNotBlank() },
                        item.materialGrade.takeIf { it.isNotBlank() },
                      ).joinToString(" · "),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "${InventoryCalculator.formatQty(item.quantity)} ${item.unit}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFontFamily,
                    color = stockColor,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = qtyText,
          onValueChange = { qtyText = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
          label = {
            val unit = selectedItem?.unit ?: "шт"
            Text(if (uk) "Кількість ($unit)" else "Количество ($unit)")
          },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          modifier = Modifier.fillMaxWidth().testTag("quick_issue_qty"),
        )

        OutlinedTextField(
          value = employeeName,
          onValueChange = {
            employeeName = it
            selectedEmployeeId = employees.firstOrNull { emp -> emp.fullName.equals(it.trim(), ignoreCase = true) }?.id
          },
          label = { Text(if (uk) "Оператор (прізвище)" else "Оператор (фамилия)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("quick_issue_employee"),
        )

        if (employees.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(employees) { emp ->
              FilterChip(
                selected = selectedEmployeeId == emp.id,
                onClick = {
                  selectedEmployeeId = emp.id
                  employeeName = emp.fullName
                },
                label = { Text(emp.fullName.substringBefore(" ")) },
              )
            }
          }
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(if (uk) "Примітка (необов'язково)" else "Примечание (необязательно)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      val item = selectedItem
      val amount = qtyText.replace(',', '.').toDoubleOrNull() ?: 0.0
      Button(
        enabled = item != null && amount > 0.0 && employeeName.isNotBlank(),
        onClick = {
          if (item != null) {
            onIssue(
              item,
              MovementType.ISSUE,
              amount,
              selectedEmployeeId,
              employeeName.trim(),
              machine.id,
              machine.code,
              note.trim().ifBlank {
                if (uk) "Видача з картки ${machine.code}" else "Выдача с карточки ${machine.code}"
              },
            )
            onDismiss()
          }
        },
        modifier = Modifier.testTag("quick_issue_confirm"),
      ) {
        Text(if (uk) "Видати" else "Выдать")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(if (uk) "Скасувати" else "Отмена") }
    },
  )
}

@Composable
fun SyncQueueDialog(
  syncState: SyncStateKind,
  serverConfigured: Boolean,
  lastSyncAt: Long,
  summary: PendingSyncSummary,
  onSyncNow: () -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val (statusLabel, statusColor, icon) =
    when (syncState) {
      SyncStateKind.SYNCED -> Triple(
        if (uk) "Синхронізовано" else "Синхронизировано",
        StatusRunning,
        Icons.Outlined.CheckCircle,
      )
      SyncStateKind.SYNCING -> Triple(
        if (uk) "Синхронізація…" else "Синхронизация…",
        MaterialTheme.colorScheme.primary,
        Icons.Outlined.Sync,
      )
      SyncStateKind.OFFLINE_ERROR -> Triple(
        if (uk) "Офлайн / помилка зв'язку" else "Офлайн / ошибка связи",
        StatusAlarm,
        Icons.Outlined.CloudOff,
      )
      SyncStateKind.LOCAL -> Triple(
        if (uk) "Локальний режим" else "Локальный режим",
        StatusPaused,
        Icons.Outlined.CloudQueue,
      )
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = statusColor, modifier = Modifier.size(22.dp))
        Text(
          text = if (uk) "Черга синхронізації" else "Очередь синхронизации",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    },
    text = {
      Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusPill(label = statusLabel, color = statusColor, backgroundColor = statusColor.copy(alpha = 0.14f))
        Text(
          text =
            if (lastSyncAt > 0L) {
              val ts = FormatUtils.formatDateTime(lastSyncAt)
              if (uk) "Остання синхр.: $ts" else "Последняя синхр.: $ts"
            } else {
              if (uk) "Синхронізація ще не виконувалась" else "Синхронизация ещё не выполнялась"
            },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        SyncQueueRow(if (uk) "Усього в черзі" else "Всего в очереди", summary.total, highlight = summary.total > 0)
        if (summary.downtimes > 0) SyncQueueRow(if (uk) "Простої" else "Простои", summary.downtimes)
        if (summary.defects > 0) SyncQueueRow(if (uk) "Брак" else "Брак", summary.defects)
        if (summary.sosAlerts > 0) SyncQueueRow("SOS", summary.sosAlerts)
        if (summary.timesheets > 0) SyncQueueRow(if (uk) "Табель" else "Табель", summary.timesheets)
        if (summary.productionOrders > 0) SyncQueueRow(if (uk) "Замовлення" else "Заказы", summary.productionOrders)
        if (summary.shiftHandovers > 0) SyncQueueRow(if (uk) "Здачі змін" else "Сдачи смен", summary.shiftHandovers)
        if (summary.inventoryItems > 0) SyncQueueRow(if (uk) "Склад (позиції)" else "Склад (позиции)", summary.inventoryItems)
        if (summary.inventoryMovements > 0) SyncQueueRow(if (uk) "Склад (рух)" else "Склад (движения)", summary.inventoryMovements)
        if (summary.shiftChecklists > 0) SyncQueueRow(if (uk) "Чек-листи" else "Чек-листы", summary.shiftChecklists)
        if (summary.auditLogs > 0) SyncQueueRow(if (uk) "Аудит" else "Аудит", summary.auditLogs)
        if (summary.total == 0) {
          Text(
            text = if (uk) "Усі записи локально позначені як синхронізовані." else "Все записи локально отмечены как синхронизированные.",
            style = MaterialTheme.typography.bodySmall,
            color = StatusRunning,
          )
        }
        if (!serverConfigured) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusPaused, modifier = Modifier.size(16.dp))
            Text(
              text = if (uk) "Адресу сервера не задано («Налаштування → Сервер»)." else "Адрес сервера не задан («Настройки → Сервер»).",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSyncNow()
          onDismiss()
        },
        modifier = Modifier.testTag("sync_queue_now_button"),
      ) {
        Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (uk) "Синхронізувати" else "Синхронизировать")
      }
    },
    dismissButton = {
      OutlinedButton(onClick = onDismiss) { Text(if (uk) "Закрити" else "Закрыть") }
    },
  )
}

@Composable
private fun SyncQueueRow(label: String, count: Int, highlight: Boolean = false) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(
      text = label,
      style = if (highlight) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
      fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
    )
    Text(
      text = count.toString(),
      style = MaterialTheme.typography.labelLarge,
      fontFamily = MonoFontFamily,
      color = if (highlight) StatusPaused else MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
