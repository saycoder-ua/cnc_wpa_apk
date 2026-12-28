package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.LocalStrings
import com.example.data.ShiftTemplateEntity
import com.example.data.TimesheetEntryEntity
import com.example.data.UserRole
import com.example.data.WorkshopConfig
import com.example.data.localizedLabel
import com.example.domain.FormatUtils
import com.example.domain.PayrollCalculator
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.SectionHeader
import com.example.ui.components.shareTextContent
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun TimesheetScreen(
  currentUser: EmployeeEntity,
  employees: List<EmployeeEntity>,
  shiftTemplates: List<ShiftTemplateEntity>,
  timesheets: List<TimesheetEntryEntity>,
  config: WorkshopConfig,
  selectedMonth: YearMonth,
  selectedEmployeeId: String?,
  canViewAll: Boolean,
  canEdit: Boolean,
  canExport: Boolean,
  onShiftMonth: (Int) -> Unit,
  onSelectEmployee: (String) -> Unit,
  onAddShiftTemplate: (String, String, Double, Double, Int, Int, Double) -> Unit,
  onSaveEntry: (String, String, ShiftTemplateEntity?, Double, Double, Double, Double, Double, String) -> Unit,
  onDeleteEntry: (String) -> Unit,
  onFillRange: (String, YearMonth, Int, Int, ShiftTemplateEntity, Boolean, Boolean) -> Unit,
  onBuildCsv: suspend () -> String,
) {
  val s = LocalStrings.current
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  // Strict privacy isolation: non-admin/non-accountant ALWAYS sees ONLY themselves
  val effectiveEmployee =
    remember(currentUser, employees, selectedEmployeeId, canViewAll) {
      if (canViewAll || currentUser.roleEnum == UserRole.ADMIN) {
        employees.firstOrNull { it.id == selectedEmployeeId } ?: currentUser
      } else {
        currentUser
      }
    }

  val monthPrefix = selectedMonth.toString()
  val monthEntries =
    remember(timesheets, effectiveEmployee.id, monthPrefix) {
      timesheets.filter { it.employeeId == effectiveEmployee.id && it.dateIso.startsWith(monthPrefix) }
        .associateBy { it.dateIso }
    }

  val summary =
    remember(effectiveEmployee, monthEntries, config) {
      PayrollCalculator.calculateMonthly(effectiveEmployee, monthEntries.values.toList(), config)
    }

  var showRangeDialog by remember { mutableStateOf(false) }
  var showAddShiftDialog by remember { mutableStateOf(false) }
  var editDateIso by remember { mutableStateOf<String?>(null) }

  val daysInMonth = (1..selectedMonth.lengthOfMonth()).toList()
  val fmt = DateTimeFormatter.ISO_LOCAL_DATE

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Month Switcher
    item {
      IndustrialCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = { onShiftMonth(-1) }, modifier = Modifier.testTag("prev_month_btn")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = if (s.lang == AppLanguage.UK) "Попередній місяць" else "Предыдущий месяц")
          }
          Text(
            text = FormatUtils.formatMonth(selectedMonth, s.lang),
            style = MaterialTheme.typography.titleMedium,
          )
          IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.testTag("next_month_btn")) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = if (s.lang == AppLanguage.UK) "Наступний місяць" else "Следующий месяц")
          }
        }
      }
    }

    // Employee selector (Admin / Accountant only)
    if (canViewAll || currentUser.roleEnum == UserRole.ADMIN) {
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(employees, key = { it.id }) { emp ->
            FilterChip(
              selected = effectiveEmployee.id == emp.id,
              onClick = { onSelectEmployee(emp.id) },
              label = { Text(emp.fullName.substringBefore(" ")) },
              modifier = Modifier.testTag("ts_emp_${emp.id}"),
            )
          }
        }
      }
    }

    // Payroll Summary Card
    item {
      IndustrialCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(text = effectiveEmployee.fullName, style = MaterialTheme.typography.titleMedium)
            Text(
              text = "${effectiveEmployee.roleEnum.localizedLabel(s.lang)} · ${FormatUtils.formatCurrency(effectiveEmployee.hourlyRate)}/${s.hoursShort}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(s.toPayLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MonoValue(
              text = FormatUtils.formatCurrency(summary.totalPay),
              color = StatusRunning,
              fontSizeSp = 21,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          PayrollMiniMetric(s.shiftsLabel, "${summary.shiftsCount}")
          PayrollMiniMetric(s.hoursShort.uppercase(), "%.1f".format(summary.totalHours))
          PayrollMiniMetric(s.overtimeLabel, "%.1f".format(summary.overtimeHours))
          PayrollMiniMetric(s.nightLabel, "%.1f".format(summary.nightHours))
        }
        if (summary.manualBonuses > 0.0 || summary.manualPenalties > 0.0) {
          Spacer(Modifier.height(6.dp))
          Text(
            text = "${s.bonusesLabel}: +${FormatUtils.formatCurrency(summary.manualBonuses)} · ${s.penaltiesLabel}: −${FormatUtils.formatCurrency(summary.manualPenalties)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Action Bar
    if (canEdit || currentUser.roleEnum == UserRole.ADMIN || canExport) {
      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          if (canEdit || currentUser.roleEnum == UserRole.ADMIN) {
            Button(
              onClick = { showRangeDialog = true },
              modifier = Modifier.weight(1.2f).height(48.dp).testTag("fill_range_button"),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.fillRangeBtn, maxLines = 1)
            }
            OutlinedButton(
              onClick = { showAddShiftDialog = true },
              modifier = Modifier.weight(1f).height(48.dp).testTag("add_shift_template_button"),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.shiftBtn, maxLines = 1)
            }
          }
          if (canExport || currentUser.roleEnum == UserRole.ADMIN) {
            OutlinedButton(
              onClick = {
                scope.launch {
                  val csv = onBuildCsv()
                  shareTextContent(context, "Табель $monthPrefix (CSV)", csv)
                }
              },
              modifier = Modifier.height(48.dp).testTag("export_ts_csv_button"),
              shape = RoundedCornerShape(12.dp),
              contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
              Icon(Icons.Outlined.FileDownload, contentDescription = s.exportCsv, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    // Shift Template Legend
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(shiftTemplates, key = { it.id }) { tpl ->
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = "${tpl.shortCode}: ${tpl.name} (${tpl.hours}${s.hoursShort}${if (tpl.nightHours > 0) ", ${s.nightLabel.take(1).lowercase()}:${tpl.nightHours}" else ""})",
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }
    }

    item {
      SectionHeader(
        title = s.daysOfMonth,
        subtitle = if (canEdit || currentUser.roleEnum == UserRole.ADMIN) s.tapDayEdit else s.viewOnlyOwn,
      )
    }

    items(daysInMonth, key = { it }) { day ->
      val date = LocalDate.of(selectedMonth.year, selectedMonth.monthValue, day)
      val dateIso = date.format(fmt)
      val entry = monthEntries[dateIso]
      val dowShort = FormatUtils.formatDayOfWeekShort(dateIso, s.lang)
      val isWeekend = date.dayOfWeek.value >= 6
      val pay =
        if (entry != null) PayrollCalculator.dayPay(entry, effectiveEmployee.hourlyRate, config.overtimeMultiplier, config.nightShiftBonusPct)
        else 0.0

      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(enabled = canEdit || currentUser.roleEnum == UserRole.ADMIN) { editDateIso = dateIso }
            .testTag("ts_day_$day"),
        shape = RoundedCornerShape(12.dp),
        color =
          if (entry != null) MaterialTheme.colorScheme.surfaceContainer
          else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, LocalCncColors.current.cardBorder),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            MonoValue(
              text = "%02d".format(day),
              color = if (isWeekend) StatusPaused else MaterialTheme.colorScheme.onSurface,
              fontSizeSp = 15,
              modifier = Modifier.width(28.dp),
            )
            Text(
              text = dowShort,
              style = MaterialTheme.typography.labelMedium,
              color = if (isWeekend) StatusPaused else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.width(28.dp),
            )
            if (entry != null) {
              Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
              ) {
                Text(
                  text = entry.shiftLabel,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
              Spacer(Modifier.width(8.dp))
              Column {
                Text(
                  text = "${"%.1f".format(entry.actualHours)} ${s.hoursShort}${if (entry.overtimeHours > 0) " (+${entry.overtimeHours})" else ""}",
                  style = MaterialTheme.typography.bodySmall,
                )
                if (entry.note.isNotBlank()) {
                  Text(
                    text = entry.note,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            } else {
              Text(s.dayOff, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          if (entry != null) {
            MonoValue(
              text = FormatUtils.formatCurrency(pay),
              color = StatusRunning,
              fontSizeSp = 14,
            )
          }
        }
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }

  if (showRangeDialog) {
    BackHandler { showRangeDialog = false }
    FillRangeDialog(
      month = selectedMonth,
      templates = shiftTemplates,
      onDismiss = { showRangeDialog = false },
      onApply = { sDay, eDay, tpl, skipWeekends, twoByTwo ->
        showRangeDialog = false
        onFillRange(effectiveEmployee.id, selectedMonth, sDay, eDay, tpl, skipWeekends, twoByTwo)
      },
    )
  }

  if (showAddShiftDialog) {
    BackHandler { showAddShiftDialog = false }
    AddShiftTemplateDialog(
      onDismiss = { showAddShiftDialog = false },
      onAdd = { name, code, hrs, night, sH, eH, mult ->
        showAddShiftDialog = false
        onAddShiftTemplate(name, code, hrs, night, sH, eH, mult)
      },
    )
  }

  editDateIso?.let { dateIso ->
    BackHandler { editDateIso = null }
    val existing = monthEntries[dateIso]
    EditTimesheetDayDialog(
      dateIso = dateIso,
      existing = existing,
      templates = shiftTemplates,
      onDismiss = { editDateIso = null },
      onDelete = {
        if (existing != null) onDeleteEntry(existing.id)
        editDateIso = null
      },
      onSave = { tpl, hrs, ot, night, bonus, penalty, note ->
        onSaveEntry(effectiveEmployee.id, dateIso, tpl, hrs, ot, night, bonus, penalty, note)
        editDateIso = null
      },
    )
  }
}

@Composable
private fun PayrollMiniMetric(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    MonoValue(text = value, fontSizeSp = 15, fontWeight = FontWeight.Bold)
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
private fun FillRangeDialog(
  month: YearMonth,
  templates: List<ShiftTemplateEntity>,
  onDismiss: () -> Unit,
  onApply: (Int, Int, ShiftTemplateEntity, Boolean, Boolean) -> Unit,
) {
  val s = LocalStrings.current
  var startDay by remember { mutableStateOf("1") }
  var endDay by remember { mutableStateOf(month.lengthOfMonth().toString()) }
  var selectedTpl by remember { mutableStateOf(templates.firstOrNull()) }
  var skipWeekends by remember { mutableStateOf(false) }
  var twoByTwo by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.fillRangeTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = startDay,
            onValueChange = { startDay = it.filter { c -> c.isDigit() }.take(2) },
            label = { Text(s.fromDay) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = endDay,
            onValueChange = { endDay = it.filter { c -> c.isDigit() }.take(2) },
            label = { Text(s.toDay) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Text(s.shiftTemplateLabel, style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(templates, key = { it.id }) { tpl ->
            FilterChip(selected = selectedTpl?.id == tpl.id, onClick = { selectedTpl = tpl }, label = { Text(tpl.name) })
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { skipWeekends = !skipWeekends }) {
          Checkbox(checked = skipWeekends, onCheckedChange = { skipWeekends = it })
          Text(s.skipWeekends, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { twoByTwo = !twoByTwo }) {
          Checkbox(checked = twoByTwo, onCheckedChange = { twoByTwo = it })
          Text(s.twoByTwo, style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val tpl = selectedTpl ?: return@Button
          onApply(startDay.toIntOrNull() ?: 1, endDay.toIntOrNull() ?: month.lengthOfMonth(), tpl, skipWeekends, twoByTwo)
        },
        enabled = selectedTpl != null,
      ) {
        Text(s.fillBtn)
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun AddShiftTemplateDialog(
  onDismiss: () -> Unit,
  onAdd: (String, String, Double, Double, Int, Int, Double) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var name by remember { mutableStateOf("") }
  var shortCode by remember { mutableStateOf("") }
  var hours by remember { mutableStateOf("10") }
  var nightHours by remember { mutableStateOf("0") }
  var startHour by remember { mutableStateOf("8") }
  var endHour by remember { mutableStateOf("18") }
  var mult by remember { mutableStateOf("1.0") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.newShiftTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(if (uk) "Назва (напр. Ранкова 10 год)" else "Название (напр. Утренняя 10 ч)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = shortCode, onValueChange = { shortCode = it.take(5) }, label = { Text(if (uk) "Код у табелі (напр. Р10)" else "Код в табеле (напр. У10)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text(if (uk) "Годин" else "Часов") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = nightHours, onValueChange = { nightHours = it }, label = { Text(if (uk) "Нічних" else "Ночных") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = startHour, onValueChange = { startHour = it.filter { c -> c.isDigit() } }, label = { Text(if (uk) "Початок" else "Начало") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = endHour, onValueChange = { endHour = it.filter { c -> c.isDigit() } }, label = { Text(if (uk) "Кінець" else "Конец") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = mult, onValueChange = { mult = it }, label = { Text(if (uk) "Коеф." else "Коэф.") }, singleLine = true, modifier = Modifier.weight(1f))
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onAdd(name, shortCode, hours.toDoubleOrNull() ?: 8.0, nightHours.toDoubleOrNull() ?: 0.0, startHour.toIntOrNull() ?: 8, endHour.toIntOrNull() ?: 17, mult.toDoubleOrNull() ?: 1.0)
        },
        enabled = name.isNotBlank(),
      ) { Text(s.save) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun EditTimesheetDayDialog(
  dateIso: String,
  existing: TimesheetEntryEntity?,
  templates: List<ShiftTemplateEntity>,
  onDismiss: () -> Unit,
  onDelete: () -> Unit,
  onSave: (ShiftTemplateEntity?, Double, Double, Double, Double, Double, String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var tpl by remember { mutableStateOf(templates.firstOrNull { it.id == existing?.shiftTemplateId } ?: templates.firstOrNull()) }
  var actual by remember { mutableStateOf(existing?.actualHours?.toString() ?: tpl?.hours?.toString() ?: "8") }
  var ot by remember { mutableStateOf(existing?.overtimeHours?.toString() ?: "0") }
  var night by remember { mutableStateOf(existing?.nightHours?.toString() ?: tpl?.nightHours?.toString() ?: "0") }
  var bonus by remember { mutableStateOf(existing?.bonusAmount?.toInt()?.toString() ?: "0") }
  var penalty by remember { mutableStateOf(existing?.penaltyAmount?.toInt()?.toString() ?: "0") }
  var note by remember { mutableStateOf(existing?.note.orEmpty()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${s.tabTimesheet} · $dateIso") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(templates, key = { it.id }) { item ->
            FilterChip(
              selected = tpl?.id == item.id,
              onClick = {
                tpl = item
                actual = item.hours.toString()
                night = item.nightHours.toString()
              },
              label = { Text(item.shortCode) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = actual, onValueChange = { actual = it }, label = { Text(if (uk) "Години" else "Часы") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = ot, onValueChange = { ot = it }, label = { Text(s.overtimeLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = night, onValueChange = { night = it }, label = { Text(s.nightLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = bonus, onValueChange = { bonus = it.filter { c -> c.isDigit() } }, label = { Text(s.bonusMoneyLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = penalty, onValueChange = { penalty = it.filter { c -> c.isDigit() } }, label = { Text(s.penaltyMoneyLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(s.noteLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            tpl,
            actual.toDoubleOrNull() ?: 0.0,
            ot.toDoubleOrNull() ?: 0.0,
            night.toDoubleOrNull() ?: 0.0,
            bonus.toDoubleOrNull() ?: 0.0,
            penalty.toDoubleOrNull() ?: 0.0,
            note,
          )
        }
      ) { Text(s.save) }
    },
    dismissButton = {
      Row {
        if (existing != null) {
          IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = StatusAlarm)
          }
        }
        TextButton(onClick = onDismiss) { Text(s.cancel) }
      }
    },
  )
}
