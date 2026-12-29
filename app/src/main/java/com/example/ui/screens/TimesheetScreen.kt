package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ListAlt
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.ShiftTemplateEntity
import com.example.data.TimesheetEntryEntity
import com.example.data.UserRole
import com.example.data.WorkshopConfig
import com.example.data.localizedLabel
import com.example.domain.BrigadePayrollBreakdown
import com.example.domain.FormatUtils
import com.example.domain.PayrollCalculator
import com.example.domain.ShiftBrigade
import com.example.domain.ShiftScheduleHelper
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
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

private enum class TimesheetSubTab { DETAILS, CALENDAR, SHIFTS }

private enum class TimesheetDayFilter { ALL, WORKED, OVERTIME }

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
  machines: List<MachineEntity> = emptyList(),
  onAssignEmployeeBrigade: (EmployeeEntity, String) -> Unit = { _, _ -> },
  onAssignEmployeesToDate: (List<String>, String, ShiftTemplateEntity) -> Unit = { _, _, _ -> },
  onCopyPreviousDay: (String, String) -> Unit = { _, _ -> },
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val canSeeRoster = canViewAll || currentUser.roleEnum == UserRole.ADMIN
  val allowEdit = canEdit || currentUser.roleEnum == UserRole.ADMIN

  val effectiveEmployee =
    remember(currentUser, employees, selectedEmployeeId, canSeeRoster) {
      if (canSeeRoster) {
        employees.firstOrNull { it.id == selectedEmployeeId } ?: currentUser
      } else {
        currentUser
      }
    }

  var subTab by remember { mutableStateOf(TimesheetSubTab.DETAILS) }
  var dayFilter by remember { mutableStateOf(TimesheetDayFilter.ALL) }
  var rosterDate by remember { mutableStateOf(LocalDate.now()) }
  var rosterBrigadeFilter by remember { mutableStateOf<ShiftBrigade?>(null) }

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

  val brigadePayroll =
    remember(employees, timesheets, monthPrefix, config) {
      PayrollCalculator.calculateByBrigade(employees, timesheets, monthPrefix, config)
    }

  val shiftLabelCounts =
    remember(monthEntries) {
      monthEntries.values
        .filter { it.actualHours > 0.0 && it.shiftLabel.isNotBlank() }
        .groupingBy { it.shiftLabel }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
    }

  var showRangeDialog by remember { mutableStateOf(false) }
  var showAddShiftDialog by remember { mutableStateOf(false) }
  var showBatchAssignDialog by remember { mutableStateOf(false) }
  var editTarget by remember { mutableStateOf<Pair<String, EmployeeEntity>?>(null) }

  val daysInMonth = (1..selectedMonth.lengthOfMonth()).toList()
  val fmt = DateTimeFormatter.ISO_LOCAL_DATE

  val filteredDays =
    remember(daysInMonth, monthEntries, dayFilter, selectedMonth) {
      daysInMonth.filter { day ->
        val dateIso = LocalDate.of(selectedMonth.year, selectedMonth.monthValue, day).format(fmt)
        val entry = monthEntries[dateIso]
        when (dayFilter) {
          TimesheetDayFilter.ALL -> true
          TimesheetDayFilter.WORKED -> entry != null && entry.actualHours > 0.0
          TimesheetDayFilter.OVERTIME -> entry != null && entry.overtimeHours > 0.0
        }
      }
    }

  Column(modifier = Modifier.fillMaxSize()) {
    // Sub-tab selector: Details / Calendar Grid / Shift Distribution
    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      item {
        FilterChip(
          selected = subTab == TimesheetSubTab.DETAILS,
          onClick = { subTab = TimesheetSubTab.DETAILS },
          leadingIcon = { Icon(Icons.Outlined.ListAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Деталі" else "Детали") },
          modifier = Modifier.testTag("ts_subtab_details"),
        )
      }
      item {
        FilterChip(
          selected = subTab == TimesheetSubTab.CALENDAR,
          onClick = { subTab = TimesheetSubTab.CALENDAR },
          leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Сітка" else "Сетка") },
          modifier = Modifier.testTag("ts_subtab_calendar"),
        )
      }
      item {
        FilterChip(
          selected = subTab == TimesheetSubTab.SHIFTS,
          onClick = { subTab = TimesheetSubTab.SHIFTS },
          leadingIcon = { Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = {
            Text(
              if (canSeeRoster) {
                if (uk) "Розподіл змін" else "Распределение смен"
              } else {
                if (uk) "Графік змін" else "График смен"
              }
            )
          },
          modifier = Modifier.testTag("ts_subtab_shifts"),
        )
      }
    }

    if (subTab == TimesheetSubTab.SHIFTS) {
      val visibleRosterEmployees = if (canSeeRoster) employees else listOf(currentUser)
      val rosterDateIso = rosterDate.format(fmt)
      val filteredRoster =
        remember(visibleRosterEmployees, rosterBrigadeFilter) {
          if (rosterBrigadeFilter == null) visibleRosterEmployees
          else visibleRosterEmployees.filter { ShiftBrigade.fromCode(it.shiftType) == rosterBrigadeFilter }
        }
      val machinesByEmp = remember(machines) { machines.groupBy { it.assignedOperatorId } }
      val daySchedule =
        remember(rosterDate) {
          ShiftScheduleHelper.resolveDayScheduleSummary(rosterDate)
        }
      val dayRosterCounts =
        remember(visibleRosterEmployees, timesheets, rosterDateIso) {
          ShiftBrigade.entries.associateWith { br ->
            visibleRosterEmployees.count { ShiftBrigade.fromCode(it.shiftType) == br }
          }
        }
      fun phaseColor(phase: com.example.domain.BrigadeDayPhase): Color =
        when (phase) {
          com.example.domain.BrigadeDayPhase.DAY -> StatusRunning
          com.example.domain.BrigadeDayPhase.NIGHT -> Color(0xFF3B82F6)
          com.example.domain.BrigadeDayPhase.RECOVERY -> StatusPaused
          com.example.domain.BrigadeDayPhase.OFF -> Color(0xFF64748B)
          com.example.domain.BrigadeDayPhase.OFFICE_5_2 -> Color(0xFF06B6D4)
        }

      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Date navigator & 4-brigade cycle phase summary
        item {
          IndustrialCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              IconButton(
                onClick = { rosterDate = rosterDate.minusDays(1) },
                modifier = Modifier.testTag("roster_prev_day_btn"),
              ) {
                Icon(
                  Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                  contentDescription = if (uk) "Попередній день" else "Предыдущий день",
                )
              }
              Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                  text = "$rosterDateIso · ${FormatUtils.formatDayOfWeekShort(rosterDateIso, s.lang)}",
                  style = MaterialTheme.typography.titleMedium,
                )
                val todayIso = LocalDate.now().format(fmt)
                Text(
                  text =
                    if (rosterDateIso == todayIso) {
                      if (uk) "Графік на сьогодні: Д12 → Н12 → ОТС → ВИХ" else "График на сегодня: Д12 → Н12 → ОТС → ВЫХ"
                    } else {
                      if (uk) "Планування на дату: 4 зміни + 5/2" else "Планирование на дату: 4 смены + 5/2"
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              IconButton(
                onClick = { rosterDate = rosterDate.plusDays(1) },
                modifier = Modifier.testTag("roster_next_day_btn"),
              ) {
                Icon(
                  Icons.AutoMirrored.Filled.KeyboardArrowRight,
                  contentDescription = if (uk) "Наступний день" else "Следующий день",
                )
              }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
              ShiftBrigade.entries.forEach { br ->
                val phase = daySchedule[br] ?: com.example.domain.BrigadeDayPhase.OFF
                val pColor = phaseColor(phase)
                val isSelected = rosterBrigadeFilter == br
                Surface(
                  modifier =
                    Modifier.weight(1f)
                      .clip(RoundedCornerShape(10.dp))
                      .clickable { rosterBrigadeFilter = if (isSelected) null else br },
                  shape = RoundedCornerShape(10.dp),
                  color = pColor.copy(alpha = if (isSelected) 0.24f else 0.12f),
                  border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, pColor.copy(alpha = if (isSelected) 0.85f else 0.35f)),
                ) {
                  Column(
                    modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = br.chipLabel(s.lang),
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      maxLines = 1,
                    )
                    MonoValue(
                      text = phase.shortCode,
                      fontSizeSp = 12,
                      fontWeight = FontWeight.Bold,
                      color = pColor,
                    )
                    Text(
                      text = "${dayRosterCounts[br] ?: 0}",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
            if (allowEdit && canSeeRoster) {
              Spacer(Modifier.height(10.dp))
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { showBatchAssignDialog = true },
                  modifier = Modifier.weight(1f).height(48.dp).testTag("batch_assign_shifts_btn"),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(if (uk) "Призначити зміну групі" else "Назначить смену группе", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { rosterDate = LocalDate.now() },
                  modifier = Modifier.height(48.dp).testTag("roster_today_btn"),
                  shape = RoundedCornerShape(12.dp),
                ) {
                  Text(if (uk) "Сьогодні" else "Сегодня")
                }
              }
            }
          }
        }

        // Brigade filter chips
        item {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = rosterBrigadeFilter == null,
                onClick = { rosterBrigadeFilter = null },
                label = { Text("${s.all} (${visibleRosterEmployees.size})") },
                modifier = Modifier.testTag("roster_brigade_all"),
              )
            }
            items(ShiftBrigade.entries) { br ->
              val phase = daySchedule[br] ?: com.example.domain.BrigadeDayPhase.OFF
              FilterChip(
                selected = rosterBrigadeFilter == br,
                onClick = { rosterBrigadeFilter = br },
                label = {
                  Text("${br.chipLabel(s.lang)} · ${phase.shortCode} (${dayRosterCounts[br] ?: 0})")
                },
                modifier = Modifier.testTag("roster_brigade_${br.code.lowercase()}"),
              )
            }
          }
        }

        items(filteredRoster, key = { it.id }) { emp ->
          val resolved = ShiftScheduleHelper.resolveEmployeeShift(emp, timesheets, rosterDateIso)
          val empBrigade = ShiftBrigade.fromCode(emp.shiftType)
          val pColor = phaseColor(resolved.phase)
          val assignedMachines = machinesByEmp[emp.id].orEmpty()
          IndustrialCard(
            modifier =
              Modifier.clickable {
                if (allowEdit) {
                  editTarget = rosterDateIso to emp
                } else {
                  onSelectEmployee(emp.id)
                  subTab = TimesheetSubTab.DETAILS
                }
              }.testTag("roster_emp_card_${emp.id}"),
            borderColor = if (resolved.fromTimesheet) StatusRunning.copy(alpha = 0.45f) else pColor.copy(alpha = 0.30f),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(emp.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                  text = emp.roleEnum.localizedLabel(s.lang) +
                    if (assignedMachines.isNotEmpty()) " · ${assignedMachines.joinToString(", ") { it.code }}" else "",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              StatusPill(
                label =
                  if (resolved.fromTimesheet) "${resolved.shiftLabel} · ${"%.0f".format(resolved.plannedOrActualHours)}${s.hoursShort}"
                  else resolved.phase.shortCode,
                color = pColor,
                backgroundColor = pColor.copy(alpha = 0.14f),
              )
            }
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                if (resolved.fromTimesheet) {
                  if (uk) "В табелі на $rosterDateIso · ${empBrigade.chipLabel(s.lang)} · ${resolved.phase.label(s.lang)}"
                  else "В табеле на $rosterDateIso · ${empBrigade.chipLabel(s.lang)} · ${resolved.phase.label(s.lang)}"
                } else {
                  "${empBrigade.chipLabel(s.lang)} · ${resolved.phase.label(s.lang)}"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (allowEdit) {
              Spacer(Modifier.height(6.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ShiftBrigade.entries) { br ->
                  val brPhase = daySchedule[br] ?: com.example.domain.BrigadeDayPhase.OFF
                  FilterChip(
                    selected = empBrigade == br,
                    onClick = { onAssignEmployeeBrigade(emp, br.code) },
                    label = { Text("${br.chipLabel(s.lang)} (${brPhase.shortCode})") },
                    modifier = Modifier.testTag("assign_brigade_${emp.id}_${br.code.lowercase()}"),
                  )
                }
              }
            }
          }
        }
        item { Spacer(Modifier.height(16.dp)) }
      }
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = if (uk) "Попередній місяць" else "Предыдущий месяц")
              }
              Text(
                text = FormatUtils.formatMonth(selectedMonth, s.lang),
                style = MaterialTheme.typography.titleMedium,
              )
              IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.testTag("next_month_btn")) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = if (uk) "Наступний місяць" else "Следующий месяц")
              }
            }
          }
        }

        // Shift Payroll Comparison Chart (Operators vs Setters by Brigade)
        if (canSeeRoster && subTab == TimesheetSubTab.DETAILS) {
          item {
            ShiftPayrollChartCard(
              data = brigadePayroll,
              monthLabel = FormatUtils.formatMonth(selectedMonth, s.lang),
              lang = s.lang,
            )
          }
        }

        // Employee selector (Admin / Accountant only)
        if (canSeeRoster) {
          item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(employees, key = { it.id }) { emp ->
                val br = ShiftBrigade.fromCode(emp.shiftType)
                FilterChip(
                  selected = effectiveEmployee.id == emp.id,
                  onClick = { onSelectEmployee(emp.id) },
                  label = { Text("${emp.fullName.substringBefore(" ")} · ${br.shortCode}") },
                  modifier = Modifier.testTag("ts_emp_${emp.id}"),
                )
              }
            }
          }
        }

        // Detailed Payroll Summary Card with Breakdown Bar
        item {
          val brigade = ShiftBrigade.fromCode(effectiveEmployee.shiftType)
          IndustrialCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(text = effectiveEmployee.fullName, style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "${effectiveEmployee.roleEnum.localizedLabel(s.lang)} · ${brigade.shortCode} · ${FormatUtils.formatCurrency(effectiveEmployee.hourlyRate)}/${s.hoursShort}",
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
              PayrollMiniMetric(if (uk) "Норма" else "Норма", "%.1f".format(summary.regularHours))
              PayrollMiniMetric(s.overtimeLabel, "%.1f".format(summary.overtimeHours))
              PayrollMiniMetric(s.nightLabel, "%.1f".format(summary.nightHours))
            }

            // Visual payroll breakdown bar
            val positiveSum = (summary.basePay + summary.overtimePay + summary.nightBonusPay + summary.manualBonuses)
            if (positiveSum > 0.0) {
              Spacer(Modifier.height(10.dp))
              val primaryCol = MaterialTheme.colorScheme.primary
              val nightCol = Color(0xFF06B6D4)
              Canvas(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp))) {
                val segs =
                  listOf(
                    summary.basePay to primaryCol,
                    summary.overtimePay to StatusPaused,
                    summary.nightBonusPay to nightCol,
                    summary.manualBonuses to StatusRunning,
                  )
                var x = 0f
                segs.forEach { (amount, color) ->
                  if (amount > 0.0) {
                    val w = ((amount / positiveSum).toFloat() * size.width).coerceAtLeast(2f)
                    drawRect(color = color, topLeft = Offset(x, 0f), size = Size(w, size.height))
                    x += w
                  }
                }
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text =
                  buildString {
                    append("${if (uk) "База" else "База"}: ${FormatUtils.formatCurrency(summary.basePay)}")
                    if (summary.overtimePay > 0.0) append(" · ${s.overtimeLabel}: +${FormatUtils.formatCurrency(summary.overtimePay)}")
                    if (summary.nightBonusPay > 0.0) append(" · ${s.nightLabel}: +${FormatUtils.formatCurrency(summary.nightBonusPay)}")
                    if (summary.manualBonuses > 0.0) append(" · +${FormatUtils.formatCurrency(summary.manualBonuses)}")
                    if (summary.manualPenalties > 0.0) append(" · −${FormatUtils.formatCurrency(summary.manualPenalties)}")
                  },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }

            if (shiftLabelCounts.isNotEmpty()) {
              Spacer(Modifier.height(8.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(shiftLabelCounts) { (label, cnt) ->
                  Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                  ) {
                    Text(
                      text = "$label × $cnt",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                  }
                }
              }
            }
          }
        }

        // Action Bar
        if (allowEdit || canExport) {
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (allowEdit) {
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

        if (subTab == TimesheetSubTab.CALENDAR) {
          item {
            TimesheetCalendarGrid(
              month = selectedMonth,
              monthEntries = monthEntries,
              canEdit = allowEdit,
              hoursShort = s.hoursShort,
              uk = uk,
              onDayClick = { dateIso -> editTarget = dateIso to effectiveEmployee },
            )
          }
        } else {
          // Day Filter Chips
          item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              FilterChip(
                selected = dayFilter == TimesheetDayFilter.ALL,
                onClick = { dayFilter = TimesheetDayFilter.ALL },
                label = { Text(s.all) },
                modifier = Modifier.testTag("ts_filter_all"),
              )
              FilterChip(
                selected = dayFilter == TimesheetDayFilter.WORKED,
                onClick = { dayFilter = TimesheetDayFilter.WORKED },
                label = { Text(if (uk) "Робочі (${summary.shiftsCount})" else "Рабочие (${summary.shiftsCount})") },
                modifier = Modifier.testTag("ts_filter_worked"),
              )
              FilterChip(
                selected = dayFilter == TimesheetDayFilter.OVERTIME,
                onClick = { dayFilter = TimesheetDayFilter.OVERTIME },
                label = { Text(s.overtimeLabel) },
                modifier = Modifier.testTag("ts_filter_ot"),
              )
            }
          }

          item {
            SectionHeader(
              title = s.daysOfMonth,
              subtitle = if (allowEdit) s.tapDayEdit else s.viewOnlyOwn,
            )
          }

          items(filteredDays, key = { it }) { day ->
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
                  .clickable(enabled = allowEdit) { editTarget = dateIso to effectiveEmployee }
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
                        text =
                          buildString {
                            append("${"%.1f".format(entry.actualHours)}")
                            if (entry.plannedHours > 0.0 && entry.plannedHours != entry.actualHours) {
                              append("/${"%.0f".format(entry.plannedHours)}")
                            }
                            append(" ${s.hoursShort}")
                            if (entry.overtimeHours > 0) append(" (+${entry.overtimeHours})")
                            if (entry.nightHours > 0) append(" · 🌙${entry.nightHours}")
                          },
                        style = MaterialTheme.typography.bodySmall,
                      )
                      if (entry.bonusAmount > 0.0 || entry.penaltyAmount > 0.0) {
                        Text(
                          text =
                            listOfNotNull(
                              entry.bonusAmount.takeIf { it > 0.0 }?.let { "+${FormatUtils.formatCurrency(it)}" },
                              entry.penaltyAmount.takeIf { it > 0.0 }?.let { "−${FormatUtils.formatCurrency(it)}" },
                            ).joinToString(" · "),
                          style = MaterialTheme.typography.labelSmall,
                          color = if (entry.penaltyAmount > entry.bonusAmount) StatusAlarm else StatusRunning,
                        )
                      }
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
                } else if (allowEdit) {
                  IconButton(
                    onClick = { onCopyPreviousDay(effectiveEmployee.id, dateIso) },
                    modifier = Modifier.testTag("ts_copy_prev_$day"),
                  ) {
                    Icon(
                      imageVector = Icons.Outlined.ContentCopy,
                      contentDescription = if (uk) "Копіювати попередню зміну" else "Копировать предыдущую смену",
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }

        item { Spacer(Modifier.height(16.dp)) }
      }
    }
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

  if (showBatchAssignDialog) {
    BackHandler { showBatchAssignDialog = false }
    BatchAssignShiftDialog(
      dateIso = rosterDate.format(fmt),
      employees = employees,
      templates = shiftTemplates,
      onDismiss = { showBatchAssignDialog = false },
      onConfirm = { empIds, tpl ->
        showBatchAssignDialog = false
        onAssignEmployeesToDate(empIds, rosterDate.format(fmt), tpl)
      },
    )
  }

  editTarget?.let { (dateIso, targetEmp) ->
    BackHandler { editTarget = null }
    val existing = timesheets.firstOrNull { it.employeeId == targetEmp.id && it.dateIso == dateIso }
    EditTimesheetDayDialog(
      employeeName = targetEmp.fullName,
      dateIso = dateIso,
      existing = existing,
      templates = shiftTemplates,
      onDismiss = { editTarget = null },
      onDelete = {
        if (existing != null) onDeleteEntry(existing.id)
        editTarget = null
      },
      onSave = { tpl, hrs, ot, night, bonus, penalty, note ->
        onSaveEntry(targetEmp.id, dateIso, tpl, hrs, ot, night, bonus, penalty, note)
        editTarget = null
      },
    )
  }
}

@Composable
private fun TimesheetCalendarGrid(
  month: YearMonth,
  monthEntries: Map<String, TimesheetEntryEntity>,
  canEdit: Boolean,
  hoursShort: String,
  uk: Boolean,
  onDayClick: (String) -> Unit,
) {
  val headers =
    if (uk) listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Нд")
    else listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
  val firstDayOffset = month.atDay(1).dayOfWeek.value - 1
  val totalDays = month.lengthOfMonth()
  val cells = List(firstDayOffset) { null } + (1..totalDays).toList()
  val weeks = cells.chunked(7)
  val fmt = DateTimeFormatter.ISO_LOCAL_DATE

  IndustrialCard {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
      headers.forEachIndexed { idx, label ->
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = if (idx >= 5) StatusPaused else MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
        )
      }
    }
    Spacer(Modifier.height(8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      weeks.forEach { week ->
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          for (i in 0 until 7) {
            val day = week.getOrNull(i)
            if (day == null) {
              Spacer(modifier = Modifier.weight(1f).height(52.dp))
            } else {
              val date = LocalDate.of(month.year, month.monthValue, day)
              val dateIso = date.format(fmt)
              val entry = monthEntries[dateIso]
              val isWeekend = date.dayOfWeek.value >= 6
              val bgColor =
                when {
                  entry != null && entry.overtimeHours > 0.0 -> LocalCncColors.current.pausedBg
                  entry != null && entry.actualHours > 0.0 -> LocalCncColors.current.runningBg
                  isWeekend -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                  else -> MaterialTheme.colorScheme.surfaceContainerLow
                }
              val borderCol =
                when {
                  entry != null && entry.overtimeHours > 0.0 -> StatusPaused.copy(alpha = 0.6f)
                  entry != null && entry.actualHours > 0.0 -> StatusRunning.copy(alpha = 0.5f)
                  else -> LocalCncColors.current.cardBorder
                }
              Surface(
                modifier =
                  Modifier.weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 52.dp)
                    .clickable(enabled = canEdit) { onDayClick(dateIso) }
                    .testTag("ts_cal_day_$day"),
                shape = RoundedCornerShape(8.dp),
                color = bgColor,
                border = BorderStroke(1.dp, borderCol),
              ) {
                Column(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 2.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = "$day",
                    fontSize = 11.sp,
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = if (isWeekend) StatusPaused else MaterialTheme.colorScheme.onSurface,
                  )
                  if (entry != null && entry.actualHours > 0.0) {
                    Text(
                      text = entry.shiftLabel,
                      fontSize = 9.sp,
                      fontFamily = MonoFontFamily,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                    )
                    Text(
                      text = "${"%.0f".format(entry.actualHours)}$hoursShort",
                      fontSize = 9.sp,
                      fontFamily = MonoFontFamily,
                      color = StatusRunning,
                      maxLines = 1,
                    )
                  } else {
                    Text("—", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun BatchAssignShiftDialog(
  dateIso: String,
  employees: List<EmployeeEntity>,
  templates: List<ShiftTemplateEntity>,
  onDismiss: () -> Unit,
  onConfirm: (List<String>, ShiftTemplateEntity) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var selectedTpl by remember { mutableStateOf(templates.firstOrNull()) }
  val selectedIds = remember { mutableStateListOf<String>() }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${if (uk) "Розподіл змін" else "Распределение смен"} · $dateIso") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(s.shiftTemplateLabel, style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(templates, key = { it.id }) { tpl ->
            FilterChip(
              selected = selectedTpl?.id == tpl.id,
              onClick = { selectedTpl = tpl },
              label = { Text("${tpl.shortCode} · ${tpl.hours}${s.hoursShort}") },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TextButton(
            onClick = {
              selectedIds.clear()
              selectedIds.addAll(employees.filter { it.roleEnum == UserRole.OPERATOR }.map { it.id })
            }
          ) { Text(if (uk) "Оператори" else "Операторы") }
          TextButton(
            onClick = {
              selectedIds.clear()
              selectedIds.addAll(employees.map { it.id })
            }
          ) { Text(s.all) }
        }
        employees.forEach { emp ->
          val checked = selectedIds.contains(emp.id)
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable {
                  if (checked) selectedIds.remove(emp.id) else selectedIds.add(emp.id)
                },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(
              checked = checked,
              onCheckedChange = { isChecked ->
                if (isChecked) {
                  if (!selectedIds.contains(emp.id)) selectedIds.add(emp.id)
                } else {
                  selectedIds.remove(emp.id)
                }
              },
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(emp.fullName, style = MaterialTheme.typography.bodyMedium)
              Text(
                text = "${emp.roleEnum.localizedLabel(s.lang)} · ${ShiftBrigade.fromCode(emp.shiftType).shortCode}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val tpl = selectedTpl ?: return@Button
          onConfirm(selectedIds.toList(), tpl)
        },
        enabled = selectedTpl != null && selectedIds.isNotEmpty(),
        modifier = Modifier.testTag("confirm_batch_assign_btn"),
      ) { Text(if (uk) "Призначити (${selectedIds.size})" else "Назначить (${selectedIds.size})") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp).clickable { skipWeekends = !skipWeekends }) {
          Checkbox(checked = skipWeekends, onCheckedChange = { skipWeekends = it })
          Text(s.skipWeekends, style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp).clickable { twoByTwo = !twoByTwo }) {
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
  employeeName: String,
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
    title = {
      Column {
        Text("${s.tabTimesheet} · $dateIso")
        Text(employeeName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    },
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

@Composable
private fun ShiftPayrollChartCard(
  data: List<BrigadePayrollBreakdown>,
  monthLabel: String,
  lang: AppLanguage,
) {
  val uk = lang == AppLanguage.UK
  var expanded by remember { mutableStateOf(true) }
  var selectedBrigade by remember { mutableStateOf<ShiftBrigade?>(null) }

  val totalOp = remember(data) { data.sumOf { it.operatorPay } }
  val totalSetter = remember(data) { data.sumOf { it.setterPay } }
  val totalOther = remember(data) { data.sumOf { it.otherPay } }
  val totalAll = totalOp + totalSetter + totalOther
  val maxValue =
    remember(data) {
      data.maxOfOrNull { maxOf(it.operatorPay, it.setterPay) } ?: 0.0
    }
  val hasAnyData = maxValue > 0.0 || totalOther > 0.0

  val operatorColor = StatusRunning
  val setterColor = Color(0xFF38BDF8)
  val otherColor = StatusPaused
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
  val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)

  val selectedRow =
    remember(data, selectedBrigade) {
      selectedBrigade?.let { br -> data.firstOrNull { it.brigade == br } }
        ?: data.maxByOrNull { it.operatorAndSetterPay }
    }

  IndustrialCard(
    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
    modifier = Modifier.testTag("ts_payroll_chart_card"),
  ) {
    // Collapsible header (48.dp min touch target)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .clip(RoundedCornerShape(10.dp))
          .clickable { expanded = !expanded }
          .testTag("ts_payroll_chart_toggle"),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          Icons.Outlined.BarChart,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = if (uk) "Нарахування по змінах (₴)" else "Начисления по сменам (₴)",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "$monthLabel · ${if (uk) "Оператори + наладчики" else "Операторы + наладчики"}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MonoValue(
          text = FormatUtils.formatCurrency(totalOp + totalSetter),
          fontSizeSp = 14,
          fontWeight = FontWeight.Bold,
          color = operatorColor,
        )
        Icon(
          if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
          contentDescription = if (expanded) (if (uk) "Згорнути" else "Свернуть") else (if (uk) "Розгорнути" else "Развернуть"),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (!expanded) return@IndustrialCard

    Spacer(Modifier.height(8.dp))

    // Legend row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      ShiftPayrollLegendDot(
        color = operatorColor,
        label = "${if (uk) "Оператори" else "Операторы"}: ${formatCompactHryvnia(totalOp)}",
      )
      ShiftPayrollLegendDot(
        color = setterColor,
        label = "${if (uk) "Наладчики" else "Наладчики"}: ${formatCompactHryvnia(totalSetter)}",
      )
      if (totalOther > 0.0) {
        ShiftPayrollLegendDot(
          color = otherColor,
          label = "${if (uk) "Інші" else "Прочие"}: ${formatCompactHryvnia(totalOther)}",
        )
      }
    }

    Spacer(Modifier.height(10.dp))

    if (!hasAnyData) {
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(14.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.Outlined.BarChart,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
          )
          Text(
            text =
              if (uk) "За $monthLabel немає заповнених змін для графіка нарахувань"
              else "За $monthLabel нет заполненных смен для графика начислений",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      return@IndustrialCard
    }

    val safeMax = maxValue.coerceAtLeast(1.0)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

    // Chart area with Y-axis labels + grouped vertical bars
    Row(modifier = Modifier.fillMaxWidth().height(152.dp)) {
      Column(
        modifier = Modifier.width(44.dp).padding(end = 4.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End,
      ) {
        Text(
          text = formatCompactHryvnia(safeMax, withCurrency = false),
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        Text(
          text = formatCompactHryvnia(safeMax / 2.0, withCurrency = false),
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
        Text(
          text = "0",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Box(modifier = Modifier.weight(1f).fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val w = size.width
          val h = size.height
          val topPad = 6.dp.toPx()
          val chartH = (h - topPad).coerceAtLeast(1f)

          // Horizontal reference gridlines (max, 50%, 0)
          listOf(0f, 0.5f, 1f).forEach { frac ->
            val y = topPad + chartH * frac
            drawLine(
              color = gridColor,
              start = Offset(0f, y),
              end = Offset(w, y),
              strokeWidth = if (frac == 1f) 1.5f else 1f,
              pathEffect = if (frac == 1f) null else dashEffect,
            )
          }

          val count = data.size.coerceAtLeast(1)
          val slotW = w / count
          val barGap = 4.dp.toPx()
          val barW = ((slotW * 0.62f - barGap) / 2f).coerceIn(6.dp.toPx(), 22.dp.toPx())
          val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

          data.forEachIndexed { idx, row ->
            val centerX = slotW * idx + slotW / 2f
            if (selectedRow?.brigade == row.brigade) {
              drawRoundRect(
                color = highlightBg,
                topLeft = Offset(slotW * idx + 2.dp.toPx(), 0f),
                size = Size((slotW - 4.dp.toPx()).coerceAtLeast(1f), h),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
              )
            }

            val opH = ((row.operatorPay / safeMax).toFloat() * chartH).coerceAtLeast(if (row.operatorPay > 0.0) 3.dp.toPx() else 0f)
            val setH = ((row.setterPay / safeMax).toFloat() * chartH).coerceAtLeast(if (row.setterPay > 0.0) 3.dp.toPx() else 0f)

            val opLeft = centerX - barGap / 2f - barW
            val setLeft = centerX + barGap / 2f

            if (opH > 0f) {
              drawRoundRect(
                color = operatorColor,
                topLeft = Offset(opLeft, h - opH),
                size = Size(barW, opH),
                cornerRadius = corner,
              )
            }
            if (setH > 0f) {
              drawRoundRect(
                color = setterColor,
                topLeft = Offset(setLeft, h - setH),
                size = Size(barW, setH),
                cornerRadius = corner,
              )
            }
          }
        }

        // Invisible clickable overlay columns (48.dp+ touch target height)
        Row(modifier = Modifier.fillMaxSize()) {
          data.forEach { row ->
            Box(
              modifier =
                Modifier.weight(1f)
                  .fillMaxSize()
                  .clickable { selectedBrigade = row.brigade }
                  .testTag("ts_payroll_bar_${row.brigade.code.lowercase()}"),
            )
          }
        }
      }
    }

    Spacer(Modifier.height(4.dp))

    // Shift X-axis labels aligned with bars
    Row(modifier = Modifier.fillMaxWidth().padding(start = 44.dp)) {
      data.forEach { row ->
        val isSelected = selectedRow?.brigade == row.brigade
        Column(
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(6.dp))
              .clickable { selectedBrigade = row.brigade }
              .padding(vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = row.brigade.chipLabel(lang),
            style =
              MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              ),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
          Text(
            text = formatCompactHryvnia(row.operatorAndSetterPay, withCurrency = false),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            maxLines = 1,
          )
        }
      }
    }

    // Selected shift detailed breakdown
    if (selectedRow != null) {
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("ts_payroll_chart_detail"),
      ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = selectedRow.brigade.title(lang),
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            MonoValue(
              text = FormatUtils.formatCurrency(selectedRow.totalPay),
              fontSizeSp = 13,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
              text = "${if (uk) "Оператори" else "Операторы"} (${selectedRow.operatorCount}) · ${"%.1f".format(selectedRow.operatorHours)} ${if (uk) "год" else "ч"}",
              style = MaterialTheme.typography.labelSmall,
              color = operatorColor,
            )
            MonoValue(
              text = FormatUtils.formatCurrency(selectedRow.operatorPay),
              fontSizeSp = 12,
              fontWeight = FontWeight.SemiBold,
              color = operatorColor,
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
              text = "${if (uk) "Наладчики" else "Наладчики"} (${selectedRow.setterCount}) · ${"%.1f".format(selectedRow.setterHours)} ${if (uk) "год" else "ч"}",
              style = MaterialTheme.typography.labelSmall,
              color = setterColor,
            )
            MonoValue(
              text = FormatUtils.formatCurrency(selectedRow.setterPay),
              fontSizeSp = 12,
              fontWeight = FontWeight.SemiBold,
              color = setterColor,
            )
          }
          if (selectedRow.otherPay > 0.0) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                text = if (uk) "Інші ролі (всього змін: ${selectedRow.shiftCount})" else "Прочие роли (всего смен: ${selectedRow.shiftCount})",
                style = MaterialTheme.typography.labelSmall,
                color = otherColor,
              )
              MonoValue(
                text = FormatUtils.formatCurrency(selectedRow.otherPay),
                fontSizeSp = 12,
                fontWeight = FontWeight.SemiBold,
                color = otherColor,
              )
            }
          }
        }
      }
    }

    if (totalAll > 0.0) {
      Spacer(Modifier.height(6.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
          text = if (uk) "Всього ФОП цеху за місяць" else "Всего ФОТ цеха за месяц",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MonoValue(
          text = FormatUtils.formatCurrency(totalAll),
          fontSizeSp = 12,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}

@Composable
private fun ShiftPayrollLegendDot(color: Color, label: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

private fun formatCompactHryvnia(amount: Double, withCurrency: Boolean = true): String {
  val suffix = if (withCurrency) " ₴" else ""
  return when {
    amount >= 1_000_000.0 -> "${"%.1f".format(amount / 1_000_000.0)}M$suffix"
    amount >= 1_000.0 -> "${"%.1f".format(amount / 1_000.0)}k$suffix"
    else -> "${"%.0f".format(amount)}$suffix"
  }
}

