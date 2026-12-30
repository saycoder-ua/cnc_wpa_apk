package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.ZoomIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.MaintenanceTaskEntity
import com.example.data.MovementType
import com.example.data.ShiftChecklistEntity
import com.example.data.SosCategory
import com.example.data.SyncStateKind
import com.example.data.localizedLabel
import com.example.domain.CheckItemResult
import com.example.domain.EvaluatedMaintenanceTask
import com.example.domain.FormatUtils
import com.example.domain.InventoryCalculator
import com.example.domain.MaintenanceStatus
import com.example.domain.PlanningAndMaintenanceEngine
import com.example.domain.ShiftChecklistHelper
import com.example.domain.SmedLevel
import com.example.sync.PendingSyncSummary
import com.example.ui.components.PhotoAttachmentControl
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSetup
import com.example.util.DefectPhotoStorage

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
  lastPingLatencyMs: Long? = null,
  offlineQueueCount: Int = 0,
  offlineQueueItems: List<com.example.sync.OfflineMutation> = emptyList(),
  conflicts: List<com.example.sync.SyncConflictRecord> = emptyList(),
  onPingServer: (() -> Unit)? = null,
  onClearConflicts: (() -> Unit)? = null,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var activeTab by remember { mutableStateOf(0) } // 0 = Status/Queue, 1 = Conflicts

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
          text = if (uk) "Синхронізація та конфлікти" else "Синхронизация и конфликты",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusPill(label = statusLabel, color = statusColor, backgroundColor = statusColor.copy(alpha = 0.14f))
          if (lastPingLatencyMs != null) {
            Text(
              text = "${lastPingLatencyMs} ms",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
              color = if (lastPingLatencyMs < 500) StatusRunning else StatusPaused,
            )
          }
        }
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

        // Switch between Queue and Conflict Journal
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = activeTab == 0,
            onClick = { activeTab = 0 },
            label = {
              Text(
                if (uk) "Черга (${maxOf(summary.total, offlineQueueCount)})"
                else "Очередь (${maxOf(summary.total, offlineQueueCount)})",
                maxLines = 1,
              )
            },
            modifier = Modifier.weight(1f).testTag("sync_tab_queue"),
          )
          FilterChip(
            selected = activeTab == 1,
            onClick = { activeTab = 1 },
            label = {
              Text(
                if (uk) "Конфлікти (${conflicts.size})"
                else "Конфликты (${conflicts.size})",
                maxLines = 1,
              )
            },
            modifier = Modifier.weight(1f).testTag("sync_tab_conflicts"),
          )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

        if (activeTab == 0) {
          val pendingDisplay = maxOf(summary.total, offlineQueueCount)
          val denominator = maxOf(summary.totalTracked, pendingDisplay)
          val syncedCount = (denominator - pendingDisplay).coerceAtLeast(0)
          val progressFraction = summary.syncedProgressFraction(offlineQueueCount)
          val progressPct = (progressFraction * 100f).toInt().coerceIn(0, 100)

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("sync_progress_card"),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text =
                    if (syncState == SyncStateKind.SYNCING) {
                      if (uk) "Відправка оффлайн-записів…" else "Отправка оффлайн-записей…"
                    } else {
                      if (uk) "Прогрес синхронізації" else "Прогресс синхронизации"
                    },
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text = if (denominator > 0) "$syncedCount/$denominator ($progressPct%)" else "100%",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                  color = if (pendingDisplay == 0) StatusRunning else StatusPaused,
                )
              }
              if (syncState == SyncStateKind.SYNCING) {
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).testTag("sync_progress_bar"),
                  color = MaterialTheme.colorScheme.primary,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  strokeCap = StrokeCap.Round,
                )
              } else {
                LinearProgressIndicator(
                  progress = { progressFraction },
                  modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).testTag("sync_progress_bar"),
                  color = if (pendingDisplay == 0) StatusRunning else StatusPaused,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  strokeCap = StrokeCap.Round,
                )
              }
              Text(
                text =
                  if (pendingDisplay == 0) {
                    if (uk) "Черга порожня — усі оффлайн-записи синхронізовано"
                    else "Очередь пуста — все оффлайн-записи синхронизированы"
                  } else {
                    if (uk) "Очікує відправки: $pendingDisplay"
                    else "Ожидает отправки: $pendingDisplay"
                  },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          SyncQueueRow(if (uk) "Записів у БД без синхр." else "Записей в БД без синхр.", summary.total, highlight = summary.total > 0)
          SyncQueueRow(if (uk) "Журнал оффлайн-операцій" else "Журнал оффлайн-операций", offlineQueueCount, highlight = offlineQueueCount > 0)
          if (summary.downtimes > 0) SyncQueueRow(if (uk) "Простої" else "Простои", summary.downtimes)
          if (summary.defects > 0) SyncQueueRow(if (uk) "Брак" else "Брак", summary.defects)
          if (summary.sosAlerts > 0) SyncQueueRow("SOS", summary.sosAlerts)
          if (summary.timesheets > 0) SyncQueueRow(if (uk) "Табель" else "Табель", summary.timesheets)
          if (summary.productionOrders > 0) SyncQueueRow(if (uk) "Замовлення" else "Заказы", summary.productionOrders)
          if (summary.shiftHandovers > 0) SyncQueueRow(if (uk) "Здачі змін" else "Сдачи смен", summary.shiftHandovers)
          if (summary.inventoryItems > 0) SyncQueueRow(if (uk) "Склад (позиції)" else "Склад (позиции)", summary.inventoryItems)
          if (summary.inventoryMovements > 0) SyncQueueRow(if (uk) "Склад (рух)" else "Склад (движения)", summary.inventoryMovements)
          if (summary.shiftChecklists > 0) SyncQueueRow(if (uk) "Чек-листи" else "Чек-листы", summary.shiftChecklists)
          if (summary.maintenanceTasks > 0) SyncQueueRow(if (uk) "Регламенти ТО" else "Регламенты ТО", summary.maintenanceTasks)
          if (summary.techCards > 0) SyncQueueRow(if (uk) "Техкарти" else "Техкарты", summary.techCards)
          if (summary.auditLogs > 0) SyncQueueRow(if (uk) "Аудит" else "Аудит", summary.auditLogs)

          Column(
            modifier = Modifier.fillMaxWidth().testTag("sync_queue_itemized_log"),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text =
                if (uk) "Деталізований журнал черги (${offlineQueueItems.size}):"
                else "Детализированный журнал очереди (${offlineQueueItems.size}):",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (offlineQueueItems.isEmpty()) {
              Text(
                text =
                  if (summary.total > 0) {
                    if (uk) "Несинхронізовані записи враховані в таблицях БД вище — натисніть «Синхронізувати»."
                    else "Несинхронизированные записи учтены в таблицах БД выше — нажмите «Синхронизировать»."
                  } else {
                    if (uk) "Усі записи локально позначені як синхронізовані."
                    else "Все записи локально отмечены как синхронизированные."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = if (summary.total == 0) StatusRunning else StatusPaused,
              )
            } else {
              offlineQueueItems.take(40).forEach { m ->
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = "${localizedMutationEntityLabel(m.entityType, uk)} · v${m.version}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                        color = StatusPaused,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Text(
                        text = FormatUtils.formatTimeShort(m.updatedAt),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Text(
                        text = "ID: ${m.entityId.take(24)}${if (m.deviceId.isNotBlank()) " · ${m.deviceId.take(10)}" else ""}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Text(
                        text = if (uk) "Очікує" else "Ожидает",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusPaused,
                      )
                    }
                  }
                }
              }
            }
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
          if (onPingServer != null && serverConfigured) {
            OutlinedButton(
              onClick = onPingServer,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sync_dialog_ping_btn"),
            ) {
              Text(if (uk) "Перевірити зв'язок (ping)" else "Проверить связь (ping)")
            }
          }
        } else {
          if (conflicts.isEmpty()) {
            Text(
              text =
                if (uk) "Конфліктів синхронізації ще не зафіксовано. Усі злиття простоїв, браку та табеля виконуються автоматично без втрат."
                else "Конфликтов синхронизации ещё не зафиксировано. Все слияния простоев, брака и табеля выполняются автоматически без потерь.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          } else {
            conflicts.take(25).forEach { c ->
              Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                      text = "${c.entityType.uppercase()} · ${c.resolutionRule}",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = FormatUtils.formatTimeShort(c.timestamp),
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Text(
                    text = c.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text =
                      "${c.source}${if (c.winnerDeviceId.isNotBlank()) " · winner: ${c.winnerDeviceId}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
            if (onClearConflicts != null) {
              TextButton(
                onClick = onClearConflicts,
                modifier = Modifier.align(Alignment.End).testTag("sync_clear_conflicts_btn"),
              ) {
                Text(if (uk) "Очистити журнал" else "Очистить журнал", color = StatusAlarm)
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSyncNow()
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

private fun localizedMutationEntityLabel(entityType: String, uk: Boolean): String =
  when (entityType.lowercase()) {
    "machine" -> if (uk) "Верстат" else "Станок"
    "downtime" -> if (uk) "Простій" else "Простой"
    "defect" -> if (uk) "Брак" else "Брак"
    "sos" -> "SOS"
    "timesheet" -> if (uk) "Табель" else "Табель"
    "order" -> if (uk) "Замовлення" else "Заказ"
    "inventory" -> if (uk) "Склад" else "Склад"
    "maintenance" -> if (uk) "ТО" else "ТО"
    "techcard" -> if (uk) "Техкарта" else "Техкарта"
    "handover" -> if (uk) "Здача зміни" else "Сдача смены"
    else -> entityType.uppercase()
  }

@Composable
fun SetupCardDialog(
  machine: MachineEntity,
  nowMillis: Long,
  controllable: Boolean,
  onStartSetup: (resetTimer: Boolean) -> Unit,
  onSave: (programNumber: String, setupNotes: String, drawingPhotoPath: String, setupTargetMin: Int) -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var programNumber by remember(machine.id) { mutableStateOf(machine.programNumber) }
  var setupNotes by remember(machine.id) { mutableStateOf(machine.setupNotes) }
  var drawingPhotoPath by remember(machine.id) { mutableStateOf(machine.drawingPhotoPath) }
  var setupTargetStr by remember(machine.id) { mutableStateOf(machine.setupTargetMin.toString()) }
  var showZoomDrawing by remember { mutableStateOf(false) }

  val smed = PlanningAndMaintenanceEngine.evaluateSmed(machine, nowMillis)
  val smedColor =
    when (smed.level) {
      SmedLevel.EXCEEDED -> StatusAlarm
      SmedLevel.WARNING -> StatusPaused
      SmedLevel.NORMAL -> if (smed.isInSetup) StatusSetup else StatusRunning
    }
  val minUnit = if (uk) "хв" else "мин"

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(
          text = if (uk) "Карта наладки · ${machine.code}" else "Карта наладки · ${machine.code}",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = machine.currentOrder.ifBlank { machine.name },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // SMED Live Timer Card
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = smedColor.copy(alpha = 0.12f),
          border = BorderStroke(1.dp, smedColor.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Timer, contentDescription = null, tint = smedColor, modifier = Modifier.size(18.dp))
                Text(
                  text = if (uk) "Таймер SMED" else "Таймер SMED",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              StatusPill(
                label =
                  if (smed.isInSetup) smed.level.label(s.lang)
                  else if (uk) "Очікує" else "Ожидание",
                color = smedColor,
                backgroundColor = smedColor.copy(alpha = 0.18f),
                pulsing = smed.isInSetup,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = FormatUtils.formatDurationHms(smed.setupMillis),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                color = smedColor,
              )
              Text(
                text =
                  if (uk) "Норма: ${smed.targetMin} $minUnit" +
                    (if (smed.overrunMin > 0L) " (+${smed.overrunMin} $minUnit)" else "")
                  else "Норма: ${smed.targetMin} $minUnit" +
                    (if (smed.overrunMin > 0L) " (+${smed.overrunMin} $minUnit)" else ""),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                color = smedColor,
              )
            }
            LinearProgressIndicator(
              progress = { smed.fraction.coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
              color = smedColor,
              trackColor = MaterialTheme.colorScheme.surfaceVariant,
              strokeCap = StrokeCap.Round,
            )
            if (controllable) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                if (!smed.isInSetup) {
                  Button(
                    onClick = { onStartSetup(false) },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusSetup),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("setup_start_btn"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                  ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                      text = if (smed.setupMillis > 0L) {
                        if (uk) "Продовжити" else "Продолжить"
                      } else {
                        if (uk) "Почати SMED" else "Начать SMED"
                      },
                      maxLines = 1,
                    )
                  }
                }
                if (smed.setupMillis > 0L || smed.isInSetup) {
                  OutlinedButton(
                    onClick = { onStartSetup(true) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("setup_reset_btn"),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                  ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (uk) "Новий замір" else "Новый замер", maxLines = 1)
                  }
                }
              }
            }
          }
        }

        OutlinedTextField(
          value = programNumber,
          onValueChange = { if (controllable) programNumber = it },
          readOnly = !controllable,
          label = { Text(if (uk) "Номер УП (ЧПУ-програма)" else "Номер УП (ЧПУ-программа)") },
          placeholder = { Text("O0420 / NC-105") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("setup_program_input"),
        )

        OutlinedTextField(
          value = setupTargetStr,
          onValueChange = { if (controllable) setupTargetStr = it.filter { ch -> ch.isDigit() }.take(3) },
          readOnly = !controllable,
          label = { Text(if (uk) "Норматив SMED ($minUnit)" else "Норматив SMED ($minUnit)") },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("setup_target_input"),
        )

        OutlinedTextField(
          value = setupNotes,
          onValueChange = { if (controllable) setupNotes = it },
          readOnly = !controllable,
          label = { Text(if (uk) "Карта наладки (оснастка, G54, виліт)" else "Карта наладки (оснастка, G54, вылет)") },
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("setup_notes_input"),
        )

        Text(
          text = if (uk) "Креслення / ескіз наладки" else "Чертёж / эскиз наладки",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val previewBmp = remember(drawingPhotoPath) { DefectPhotoStorage.loadPreviewBitmap(drawingPhotoPath, 600) }
        if (previewBmp != null) {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable { showZoomDrawing = true }
                .testTag("setup_drawing_zoom_btn"),
          ) {
            Image(
              bitmap = previewBmp.asImageBitmap(),
              contentDescription = if (uk) "Креслення наладки" else "Чертёж наладки",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
              modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.Outlined.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(if (uk) "Збільшити" else "Увеличить", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        } else if (!controllable) {
          Text(
            text = if (uk) "Фото креслення не прикріплене" else "Фото чертежа не прикреплено",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        if (controllable) {
          PhotoAttachmentControl(
            photoPath = drawingPhotoPath,
            onPhotoPathChange = { drawingPhotoPath = it },
            testTagPrefix = "setup_drawing",
          )
        }
      }
    },
    confirmButton = {
      if (controllable) {
        Button(
          onClick = {
            onSave(
              programNumber.trim(),
              setupNotes.trim(),
              drawingPhotoPath.trim(),
              (setupTargetStr.toIntOrNull() ?: machine.setupTargetMin).coerceIn(5, 480),
            )
            onDismiss()
          },
          modifier = Modifier.testTag("setup_save_btn"),
        ) {
          Text(s.save)
        }
      } else {
        TextButton(onClick = onDismiss) { Text(s.close) }
      }
    },
    dismissButton = {
      if (controllable) {
        TextButton(onClick = onDismiss) { Text(s.cancel) }
      }
    },
  )

  if (showZoomDrawing && drawingPhotoPath.isNotBlank()) {
    val fullBmp = remember(drawingPhotoPath) { DefectPhotoStorage.loadPreviewBitmap(drawingPhotoPath, 1400) }
    if (fullBmp != null) {
      Dialog(
        onDismissRequest = { showZoomDrawing = false },
        properties = DialogProperties(usePlatformDefaultWidth = false),
      ) {
        BackHandler { showZoomDrawing = false }
        Box(
          modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.94f)).padding(16.dp),
        ) {
          Image(
            bitmap = fullBmp.asImageBitmap(),
            contentDescription = if (uk) "Креслення наладки" else "Чертёж наладки",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
          )
          Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
          ) {
            IconButton(
              onClick = { showZoomDrawing = false },
              modifier = Modifier.testTag("setup_zoom_close_btn"),
            ) {
              Icon(Icons.Outlined.Close, contentDescription = s.close, tint = Color.White)
            }
          }
        }
      }
    }
  }
}

@Composable
fun MachineMaintenanceDialog(
  machine: MachineEntity,
  tasks: List<EvaluatedMaintenanceTask>,
  nowMillis: Long,
  controllable: Boolean,
  isAdmin: Boolean,
  onCompleteTask: (MaintenanceTaskEntity, String) -> Unit,
  onAddTask: (title: String, category: String, intervalHours: Double, warnBeforeHours: Double, notes: String) -> Unit,
  onDeleteTask: (MaintenanceTaskEntity) -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val totalMoto = machine.totalMotoHours(nowMillis)
  val motoUnit = if (uk) "м/г" else "м/ч"
  val hourUnit = if (uk) "год" else "ч"

  var showAddForm by remember { mutableStateOf(tasks.isEmpty() && controllable) }
  var title by remember { mutableStateOf("") }
  val categories = remember(s.lang) { PlanningAndMaintenanceEngine.maintenanceCategories(s.lang) }
  var category by remember(s.lang) { mutableStateOf(categories.first()) }
  var intervalStr by remember { mutableStateOf("250") }
  var warnStr by remember { mutableStateOf("20") }
  var notes by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Text(
            text = if (uk) "Регламент ТО · ${machine.code}" else "Регламент ТО · ${machine.code}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        Text(
          text =
            if (uk) "Наробіток: ${"%.1f".format(totalMoto)} $motoUnit"
            else "Наработка: ${"%.1f".format(totalMoto)} $motoUnit",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.primary,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (tasks.isEmpty()) {
          Text(
            text = if (uk) "Для цього верстата регламенти ТО ще не налаштовані." else "Для этого станка регламенты ТО ещё не настроены.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          tasks.forEach { ev ->
            val stColor =
              when (ev.status) {
                MaintenanceStatus.OVERDUE -> StatusAlarm
                MaintenanceStatus.DUE_SOON -> StatusPaused
                MaintenanceStatus.OK -> StatusRunning
              }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = stColor.copy(alpha = 0.08f),
              border = BorderStroke(1.dp, stColor.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().testTag("maint_card_${ev.task.id}"),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = ev.task.title,
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = ev.task.category,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Spacer(Modifier.width(6.dp))
                  StatusPill(
                    label = ev.status.label(s.lang),
                    color = stColor,
                    backgroundColor = stColor.copy(alpha = 0.16f),
                    pulsing = ev.status == MaintenanceStatus.OVERDUE,
                  )
                }

                LinearProgressIndicator(
                  progress = { ev.progressFraction },
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                  color = stColor,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  strokeCap = StrokeCap.Round,
                )

                val remText =
                  if (ev.remainingHours <= 0.0) {
                    val over = -ev.remainingHours
                    if (uk) "Прострочено на ${"%.1f".format(over)} $hourUnit"
                    else "Просрочено на ${"%.1f".format(over)} $hourUnit"
                  } else {
                    if (uk) "Залишилось ${"%.1f".format(ev.remainingHours)} $hourUnit (до ${"%.0f".format(ev.nextDueMotoHours)} $motoUnit)"
                    else "Осталось ${"%.1f".format(ev.remainingHours)} $hourUnit (до ${"%.0f".format(ev.nextDueMotoHours)} $motoUnit)"
                  }

                Text(
                  text = remText,
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                  color = stColor,
                )

                if (ev.task.lastDoneAt > 0L) {
                  Text(
                    text =
                      if (uk) "Минуле ТО: ${FormatUtils.formatDateTime(ev.task.lastDoneAt)} (${"%.1f".format(ev.task.lastDoneMotoHours)} $motoUnit) · ${ev.task.lastDoneByName}"
                      else "Прошлое ТО: ${FormatUtils.formatDateTime(ev.task.lastDoneAt)} (${"%.1f".format(ev.task.lastDoneMotoHours)} $motoUnit) · ${ev.task.lastDoneByName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                if (controllable || isAdmin) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    if (controllable) {
                      Button(
                        onClick = { onCompleteTask(ev.task, "") },
                        colors = ButtonDefaults.buttonColors(containerColor = if (ev.status == MaintenanceStatus.OVERDUE) StatusAlarm else StatusRunning),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("complete_maint_${ev.task.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                      ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (uk) "Виконати ТО" else "Выполнить ТО", maxLines = 1)
                      }
                    }
                    if (isAdmin) {
                      IconButton(
                        onClick = { onDeleteTask(ev.task) },
                        modifier = Modifier.testTag("delete_maint_${ev.task.id}"),
                      ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = StatusAlarm)
                      }
                    }
                  }
                }
              }
            }
          }
        }

        if (controllable) {
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
          OutlinedButton(
            onClick = { showAddForm = !showAddForm },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("toggle_add_maint_btn"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              if (showAddForm) {
                if (uk) "Сховати форму ТО" else "Скрыть форму ТО"
              } else {
                if (uk) "Додати регламент ТО" else "Добавить регламент ТО"
              }
            )
          }

          if (showAddForm) {
            OutlinedTextField(
              value = title,
              onValueChange = { title = it },
              label = { Text(if (uk) "Назва регламенту (напр. Заміна ЗОР)" else "Название регламента (напр. Замена СОЖ)") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("maint_title_input"),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(categories) { cat ->
                FilterChip(
                  selected = category == cat,
                  onClick = { category = cat },
                  label = { Text(cat) },
                )
              }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = intervalStr,
                onValueChange = { intervalStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(if (uk) "Інтервал, $hourUnit" else "Интервал, $hourUnit") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("maint_interval_input"),
              )
              OutlinedTextField(
                value = warnStr,
                onValueChange = { warnStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text(if (uk) "Попередити за" else "Предупр. за") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
            }
            OutlinedTextField(
              value = notes,
              onValueChange = { notes = it },
              label = { Text(s.noteLabel) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            val intervalVal = intervalStr.toDoubleOrNull() ?: 0.0
            Button(
              enabled = title.isNotBlank() && intervalVal > 0.0,
              onClick = {
                onAddTask(
                  title.trim(),
                  category.trim(),
                  intervalVal,
                  warnStr.toDoubleOrNull() ?: 20.0,
                  notes.trim(),
                )
                title = ""
                notes = ""
                showAddForm = false
              },
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_maint_task_btn"),
            ) {
              Text(if (uk) "Зберегти регламент" else "Сохранить регламент")
            }
          }
        }
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text(s.close) }
    },
  )
}

@Composable
internal fun QuickSosDialog(
  machine: MachineEntity,
  onDismiss: () -> Unit,
  onConfirm: (category: SosCategory, message: String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var selectedCategory by remember { mutableStateOf(SosCategory.SETTER) }
  var message by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Outlined.ReportProblem, contentDescription = null, tint = StatusAlarm) },
    title = {
      Text(
        text = "SOS · ${machine.code}",
        fontWeight = FontWeight.Bold,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = machine.name,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val categories =
          listOf(
            Triple(SosCategory.SETTER, Icons.Outlined.Engineering, StatusAlarm),
            Triple(SosCategory.TOOL, Icons.Outlined.Build, StatusPaused),
            Triple(SosCategory.MATERIAL, Icons.Outlined.Inventory2, MaterialTheme.colorScheme.primary),
            Triple(SosCategory.QC, Icons.Outlined.FactCheck, StatusSetup),
          )
        categories.chunked(2).forEach { rowItems ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            rowItems.forEach { (cat, icon, accent) ->
              val isSelected = selectedCategory == cat
              Surface(
                onClick = { selectedCategory = cat },
                shape = RoundedCornerShape(12.dp),
                color =
                  if (isSelected) accent.copy(alpha = 0.16f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border =
                  BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant,
                  ),
                modifier =
                  Modifier.weight(1f)
                    .heightIn(min = 60.dp)
                    .testTag("quick_sos_cat_${cat.name.lowercase()}"),
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = cat.localizedLabel(s.lang),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
        OutlinedTextField(
          value = message,
          onValueChange = { message = it },
          label = {
            Text(if (uk) "Коментар (необов'язково)" else "Комментарий (необязательно)")
          },
          singleLine = false,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("quick_sos_message_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedCategory, message.trim()) },
        colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
        modifier = Modifier.heightIn(min = 48.dp).testTag("quick_sos_confirm_btn"),
      ) {
        Icon(Icons.Outlined.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if (uk) "Викликати SOS" else "Вызвать SOS", fontWeight = FontWeight.Bold)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.heightIn(min = 48.dp),
      ) { Text(s.cancel) }
    },
  )
}

