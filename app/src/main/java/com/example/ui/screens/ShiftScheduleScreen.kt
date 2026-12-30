package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CalendarViewWeek
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Weekend
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.data.localizedLabel
import com.example.domain.BrigadeDayPhase
import com.example.domain.FormatUtils
import com.example.domain.ShiftBrigade
import com.example.domain.ShiftScheduleHelper
import com.example.ui.components.EmployeeAvatar
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.StatusPill
import com.example.ui.components.brigadePhaseColor
import com.example.ui.components.roleAccentColor
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusRunning
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private enum class ScheduleViewMode { MATRIX, BRIGADES }

private enum class ScheduleRoleFilter { ALL, OPERATORS, SETTERS, QC, OFFICE }

private sealed interface ScheduleQuickBrush {
  data class DayTemplate(val template: ShiftTemplateEntity) : ScheduleQuickBrush
  data object ClearDay : ScheduleQuickBrush
  data class MoveBrigade(val brigade: ShiftBrigade) : ScheduleQuickBrush
}

@Composable
fun ShiftScheduleContent(
  currentUser: EmployeeEntity,
  employees: List<EmployeeEntity>,
  machines: List<MachineEntity>,
  shiftTemplates: List<ShiftTemplateEntity>,
  timesheets: List<TimesheetEntryEntity>,
  rosterDate: LocalDate,
  canSeeRoster: Boolean,
  allowEdit: Boolean,
  isAdmin: Boolean,
  onChangeDate: (LocalDate) -> Unit,
  onOpenEmployeeProfile: (String) -> Unit,
  onEditEmployee: (EmployeeEntity?) -> Unit,
  onEditDayCell: (String, EmployeeEntity) -> Unit,
  onQuickAssignDay: (EmployeeEntity, String, ShiftTemplateEntity) -> Unit,
  onClearDayOverride: (EmployeeEntity, String) -> Unit,
  onAssignEmployeeBrigade: (EmployeeEntity, String) -> Unit,
  onOpenBatchAssign: () -> Unit,
  onAutoDistributeBrigades: () -> Unit,
  onFillCycleWindow: (String, Int) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val fmt = remember { DateTimeFormatter.ISO_LOCAL_DATE }
  val dayMonthFmt = remember { DateTimeFormatter.ofPattern("dd.MM") }

  var viewMode by remember { mutableStateOf(ScheduleViewMode.MATRIX) }
  var brigadeFilter by remember { mutableStateOf<ShiftBrigade?>(null) }
  var roleFilter by remember { mutableStateOf(ScheduleRoleFilter.ALL) }
  var searchQuery by remember { mutableStateOf("") }
  var activeBrush by remember { mutableStateOf<ScheduleQuickBrush?>(null) }
  val collapsedBrigades = remember { mutableStateMapOf<ShiftBrigade, Boolean>() }
  val matrixHScroll = rememberScrollState()

  val visibleRosterEmployees = remember(employees, currentUser, canSeeRoster) {
    if (canSeeRoster) employees else listOf(currentUser)
  }

  val filteredEmployees =
    remember(visibleRosterEmployees, brigadeFilter, roleFilter, searchQuery) {
      visibleRosterEmployees.filter { emp ->
        val brOk = brigadeFilter == null || ShiftBrigade.fromCode(emp.shiftType) == brigadeFilter
        val roleOk =
          when (roleFilter) {
            ScheduleRoleFilter.ALL -> true
            ScheduleRoleFilter.OPERATORS -> emp.roleEnum == UserRole.OPERATOR
            ScheduleRoleFilter.SETTERS -> emp.roleEnum == UserRole.SETTER
            ScheduleRoleFilter.QC -> emp.roleEnum == UserRole.QC_INSPECTOR
            ScheduleRoleFilter.OFFICE ->
              emp.roleEnum == UserRole.ADMIN || emp.roleEnum == UserRole.STOREKEEPER || emp.roleEnum == UserRole.ACCOUNTANT
          }
        val queryOk = searchQuery.isBlank() || emp.fullName.contains(searchQuery.trim(), ignoreCase = true)
        brOk && roleOk && queryOk
      }
    }

  val employeesByBrigade =
    remember(filteredEmployees) {
      filteredEmployees
        .sortedWith(compareBy<EmployeeEntity>({ !it.isActive }, { it.roleEnum.ordinal }, { it.fullName }))
        .groupBy { ShiftBrigade.fromCode(it.shiftType) }
    }

  val displayedBrigades =
    remember(brigadeFilter) {
      brigadeFilter?.let { listOf(it) } ?: ShiftBrigade.entries
    }

  val weekDates = remember(rosterDate) { (0L..6L).map { rosterDate.plusDays(it) } }
  val rosterDateIso = rosterDate.format(fmt)
  val todayIso = LocalDate.now().format(fmt)
  val daySchedule = remember(rosterDate) { ShiftScheduleHelper.resolveDayScheduleSummary(rosterDate) }
  val dayRosterCounts =
    remember(visibleRosterEmployees) {
      ShiftBrigade.entries.associateWith { br ->
        visibleRosterEmployees.count { ShiftBrigade.fromCode(it.shiftType) == br }
      }
    }
  val machinesByEmp = remember(machines) { machines.groupBy { it.assignedOperatorId } }
  val machinesById = remember(machines) { machines.associateBy { it.id } }

  fun phaseIcon(phase: BrigadeDayPhase) =
    when (phase) {
      BrigadeDayPhase.DAY -> Icons.Outlined.WbSunny
      BrigadeDayPhase.NIGHT -> Icons.Outlined.NightsStay
      BrigadeDayPhase.RECOVERY -> Icons.Outlined.Bedtime
      BrigadeDayPhase.OFF -> Icons.Outlined.Weekend
      BrigadeDayPhase.OFFICE_5_2 -> Icons.Outlined.WorkOutline
    }

  fun handleEmployeeRowTap(emp: EmployeeEntity) {
    val brush = activeBrush
    if (allowEdit && canSeeRoster && brush is ScheduleQuickBrush.MoveBrigade) {
      onAssignEmployeeBrigade(emp, brush.brigade.code)
    } else {
      onOpenEmployeeProfile(emp.id)
    }
  }

  fun handleDayCellTap(emp: EmployeeEntity, dateIso: String) {
    val brush = activeBrush
    if (!allowEdit) {
      onOpenEmployeeProfile(emp.id)
      return
    }
    when (brush) {
      is ScheduleQuickBrush.DayTemplate -> onQuickAssignDay(emp, dateIso, brush.template)
      is ScheduleQuickBrush.ClearDay -> onClearDayOverride(emp, dateIso)
      is ScheduleQuickBrush.MoveBrigade -> onAssignEmployeeBrigade(emp, brush.brigade.code)
      null -> onEditDayCell(dateIso, emp)
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Planner Mode & Date Navigation Header Card
    item {
      IndustrialCard(borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)) {
        // View mode switcher: 7-day matrix vs Brigade cards
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          FilterChip(
            selected = viewMode == ScheduleViewMode.MATRIX,
            onClick = { viewMode = ScheduleViewMode.MATRIX },
            leadingIcon = { Icon(Icons.Outlined.CalendarViewWeek, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (uk) "Сітка 7 днів" else "Сетка 7 дней", maxLines = 1) },
            modifier = Modifier.weight(1f).testTag("schedule_mode_matrix"),
          )
          FilterChip(
            selected = viewMode == ScheduleViewMode.BRIGADES,
            onClick = { viewMode = ScheduleViewMode.BRIGADES },
            leadingIcon = { Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (uk) "По бригадах" else "По бригадам", maxLines = 1) },
            modifier = Modifier.weight(1f).testTag("schedule_mode_brigades"),
          )
        }

        Spacer(Modifier.height(6.dp))

        // Date window navigation
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            if (viewMode == ScheduleViewMode.MATRIX) {
              OutlinedButton(
                onClick = { onChangeDate(rosterDate.minusDays(7)) },
                modifier = Modifier.height(48.dp).testTag("roster_prev_week_btn"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
              ) { Text("−7", fontFamily = MonoFontFamily, fontSize = 12.sp) }
            }
            IconButton(
              onClick = { onChangeDate(rosterDate.minusDays(1)) },
              modifier = Modifier.testTag("roster_prev_day_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = if (uk) "Попередній день" else "Предыдущий день",
              )
            }
          }

          Column(
            modifier =
              Modifier.weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable { onChangeDate(LocalDate.now()) }
                .padding(vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            val endWeek = weekDates.last()
            Text(
              text =
                if (viewMode == ScheduleViewMode.MATRIX) {
                  "${rosterDate.format(dayMonthFmt)} — ${endWeek.format(dayMonthFmt)}"
                } else {
                  "$rosterDateIso · ${FormatUtils.formatDayOfWeekShort(rosterDateIso, s.lang)}"
                },
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
            Text(
              text =
                if (rosterDateIso == todayIso) {
                  if (uk) "Сьогодні · 4 зміни (Д12/Н12/ОТС/ВИХ) + 5/2" else "Сегодня · 4 смены (Д12/Н12/ОТС/ВЫХ) + 5/2"
                } else {
                  if (uk) "Натисніть, щоб повернутися на сьогодні" else "Нажмите, чтобы вернуться на сегодня"
                },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
              onClick = { onChangeDate(rosterDate.plusDays(1)) },
              modifier = Modifier.testTag("roster_next_day_btn"),
            ) {
              Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (uk) "Наступний день" else "Следующий день",
              )
            }
            if (viewMode == ScheduleViewMode.MATRIX) {
              OutlinedButton(
                onClick = { onChangeDate(rosterDate.plusDays(7)) },
                modifier = Modifier.height(48.dp).testTag("roster_next_week_btn"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
              ) { Text("+7", fontFamily = MonoFontFamily, fontSize = 12.sp) }
            }
          }
        }

        Spacer(Modifier.height(8.dp))

        // 5 Brigade Phase Selector Tiles
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          ShiftBrigade.entries.forEach { br ->
            val phase = daySchedule[br] ?: BrigadeDayPhase.OFF
            val pColor = brigadePhaseColor(phase)
            val isSelected = brigadeFilter == br
            Surface(
              modifier =
                Modifier.weight(1f)
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(10.dp))
                  .clickable { brigadeFilter = if (isSelected) null else br }
                  .testTag("roster_tile_${br.code.lowercase()}"),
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

        // Bulk actions bar
        if ((allowEdit && canSeeRoster) || isAdmin) {
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (allowEdit && canSeeRoster) {
              Button(
                onClick = onOpenBatchAssign,
                modifier = Modifier.weight(1f).height(48.dp).testTag("batch_assign_shifts_btn"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
              ) {
                Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (uk) "Групі" else "Группе", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = { onFillCycleWindow(rosterDateIso, 7) },
                modifier = Modifier.weight(1.25f).height(48.dp).testTag("fill_cycle_7d_btn"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
              ) {
                Icon(Icons.Outlined.EventRepeat, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (uk) "Цикл 7 дн." else "Цикл 7 дн.", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(
                onClick = onAutoDistributeBrigades,
                modifier = Modifier.height(48.dp).testTag("auto_distribute_shifts_btn"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
              ) {
                Icon(
                  Icons.Outlined.AutoFixHigh,
                  contentDescription = if (uk) "Авторозподіл змін" else "Автораспределение смен",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            if (isAdmin) {
              OutlinedButton(
                onClick = { onEditEmployee(null) },
                modifier = Modifier.height(48.dp).testTag("ts_add_employee_btn"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
              ) {
                Icon(
                  Icons.Outlined.PersonAdd,
                  contentDescription = if (uk) "Додати співробітника" else "Добавить сотрудника",
                  modifier = Modifier.size(18.dp),
                )
              }
            }
          }
        }
      }
    }

    // 2. Quick-Assignment Brush Palette Card (1-tap shift or brigade assignment)
    if (allowEdit) {
      item {
        IndustrialCard(
          borderColor =
            if (activeBrush != null) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            else LocalCncColors.current.cardBorder,
          modifier = Modifier.testTag("schedule_quick_assign_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(
                Icons.Outlined.Brush,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = if (uk) "Швидке призначення в 1 дотик" else "Быстрое назначение в 1 тап",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              )
            }
            if (activeBrush != null) {
              TextButton(
                onClick = { activeBrush = null },
                modifier = Modifier.testTag("quick_brush_reset_btn"),
              ) {
                Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(2.dp))
                Text(if (uk) "Скинути" else "Сбросить")
              }
            }
          }

          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = activeBrush == null,
                onClick = { activeBrush = null },
                label = { Text(if (uk) "Деталі (діалог)" else "Детали (диалог)") },
                modifier = Modifier.testTag("quick_brush_none"),
              )
            }
            items(shiftTemplates, key = { it.id }) { tpl ->
              val selected = (activeBrush as? ScheduleQuickBrush.DayTemplate)?.template?.id == tpl.id
              FilterChip(
                selected = selected,
                onClick = {
                  activeBrush = if (selected) null else ScheduleQuickBrush.DayTemplate(tpl)
                },
                label = { Text("${tpl.shortCode} · ${"%.0f".format(tpl.hours)}${s.hoursShort}") },
                modifier = Modifier.testTag("quick_brush_tpl_${tpl.id}"),
              )
            }
            item {
              val clearSelected = activeBrush == ScheduleQuickBrush.ClearDay
              FilterChip(
                selected = clearSelected,
                onClick = { activeBrush = if (clearSelected) null else ScheduleQuickBrush.ClearDay },
                label = { Text(if (uk) "Скинути день" else "Сбросить день") },
                modifier = Modifier.testTag("quick_brush_clear_day"),
              )
            }
            if (canSeeRoster) {
              items(ShiftBrigade.entries, key = { it.code }) { br ->
                val brSelected = (activeBrush as? ScheduleQuickBrush.MoveBrigade)?.brigade == br
                FilterChip(
                  selected = brSelected,
                  onClick = {
                    activeBrush = if (brSelected) null else ScheduleQuickBrush.MoveBrigade(br)
                  },
                  label = { Text("→ ${br.chipLabel(s.lang)}") },
                  modifier = Modifier.testTag("quick_brush_brigade_${br.code.lowercase()}"),
                )
              }
            }
          }

          AnimatedVisibility(visible = activeBrush != null) {
            val hintText =
              when (val b = activeBrush) {
                is ScheduleQuickBrush.DayTemplate ->
                  if (uk) "Кисть «${b.template.shortCode}»: натискайте на клітинки днів для миттєвого запису"
                  else "Кисть «${b.template.shortCode}»: нажимайте на ячейки дней для мгновенного назначения"
                is ScheduleQuickBrush.ClearDay ->
                  if (uk) "Кисть «Скинути»: очищає ручну зміну дня і повертає цикл бригади"
                  else "Кисть «Сбросить»: очищает ручную правку дня и возвращает цикл бригады"
                is ScheduleQuickBrush.MoveBrigade ->
                  if (uk) "Кисть «→ ${b.brigade.chipLabel(s.lang)}»: натисніть на співробітника для переведення у зміну"
                  else "Кисть «→ ${b.brigade.chipLabel(s.lang)}»: нажмите на сотрудника для перевода в смену"
                null -> ""
              }
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            ) {
              Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }

    // 3. Search & Role Filter Bar (when roster is visible)
    if (canSeeRoster) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(if (uk) "Пошук співробітника..." else "Поиск сотрудника...") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(Icons.Outlined.Close, contentDescription = if (uk) "Очистити" else "Очистить", modifier = Modifier.size(18.dp))
                }
              }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("schedule_search_input"),
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = roleFilter == ScheduleRoleFilter.ALL,
                onClick = { roleFilter = ScheduleRoleFilter.ALL },
                label = { Text("${s.all} (${visibleRosterEmployees.size})") },
              )
            }
            item {
              FilterChip(
                selected = roleFilter == ScheduleRoleFilter.OPERATORS,
                onClick = { roleFilter = ScheduleRoleFilter.OPERATORS },
                label = { Text(if (uk) "Оператори" else "Операторы") },
              )
            }
            item {
              FilterChip(
                selected = roleFilter == ScheduleRoleFilter.SETTERS,
                onClick = { roleFilter = ScheduleRoleFilter.SETTERS },
                label = { Text(if (uk) "Наладчики" else "Наладчики") },
              )
            }
            item {
              FilterChip(
                selected = roleFilter == ScheduleRoleFilter.QC,
                onClick = { roleFilter = ScheduleRoleFilter.QC },
                label = { Text(if (uk) "ВТК" else "ОТК") },
              )
            }
            item {
              FilterChip(
                selected = roleFilter == ScheduleRoleFilter.OFFICE,
                onClick = { roleFilter = ScheduleRoleFilter.OFFICE },
                label = { Text("5/2") },
              )
            }
          }
        }
      }
    }

    // 4. Content: either 7-Day Interactive Matrix OR Grouped Brigades View
    if (viewMode == ScheduleViewMode.MATRIX) {
      // Sticky Matrix Header
      item(key = "matrix_header") {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, LocalCncColors.current.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (uk) "Співробітник / Зміна" else "Сотрудник / Смена",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.width(124.dp).padding(end = 6.dp),
            )
            Row(
              modifier = Modifier.weight(1f).horizontalScroll(matrixHScroll),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              weekDates.forEach { d ->
                val dIso = d.format(fmt)
                val isToday = dIso == todayIso
                val isWknd = d.dayOfWeek.value >= 6
                Surface(
                  shape = RoundedCornerShape(8.dp),
                  color =
                    if (isToday) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    else Color.Transparent,
                  border = if (isToday) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                  modifier = Modifier.width(52.dp),
                ) {
                  Column(
                    modifier = Modifier.padding(vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                  ) {
                    Text(
                      text = FormatUtils.formatDayOfWeekShort(dIso, s.lang),
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                      color =
                        when {
                          isToday -> MaterialTheme.colorScheme.primary
                          isWknd -> MaterialTheme.colorScheme.tertiary
                          else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                      text = d.format(dayMonthFmt),
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
                      color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (filteredEmployees.isEmpty()) {
        item {
          IndustrialCard {
            Text(
              text = if (uk) "За обраним фільтром співробітників не знайдено" else "По выбранному фильтру сотрудники не найдены",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(8.dp),
            )
          }
        }
      } else {
        displayedBrigades.forEach { brigade ->
          val brStaff = employeesByBrigade[brigade].orEmpty()
          if (brStaff.isEmpty()) return@forEach
          val brPhase = daySchedule[brigade] ?: BrigadeDayPhase.OFF
          val brColor = brigadePhaseColor(brPhase)

          item(key = "matrix_br_${brigade.code}") {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = brColor.copy(alpha = 0.14f),
              border = BorderStroke(1.dp, brColor.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "${brigade.title(s.lang)} · ${brStaff.size}",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = brColor,
                )
                Text(
                  text = brPhase.label(s.lang),
                  style = MaterialTheme.typography.labelSmall,
                  color = brColor,
                )
              }
            }
          }

          items(brStaff, key = { "mtx_${it.id}" }) { emp ->
            val empAccent = roleAccentColor(emp.roleEnum)
            val empBrigade = ShiftBrigade.fromCode(emp.shiftType)

            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              border = BorderStroke(1.dp, LocalCncColors.current.cardBorder),
              modifier = Modifier.fillMaxWidth().testTag("schedule_matrix_row_${emp.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                // Sticky Employee Header Column (tap to inspect profile or move brigade)
                Row(
                  modifier =
                    Modifier.width(124.dp)
                      .heightIn(min = 48.dp)
                      .clip(RoundedCornerShape(8.dp))
                      .clickable { handleEmployeeRowTap(emp) }
                      .padding(end = 6.dp, top = 2.dp, bottom = 2.dp)
                      .testTag("schedule_matrix_emp_${emp.id}"),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  EmployeeAvatar(
                    fullName = emp.fullName,
                    role = emp.roleEnum,
                    isActive = emp.isActive,
                    sizeDp = 32,
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = emp.fullName.substringBefore(" "),
                      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "${emp.roleEnum.localizedLabel(s.lang).take(5)} · ${empBrigade.chipLabel(s.lang)}",
                      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                      color = empAccent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }

                // Scrollable 7-Day Shift Cells
                Row(
                  modifier = Modifier.weight(1f).horizontalScroll(matrixHScroll),
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  weekDates.forEach { d ->
                    val dIso = d.format(fmt)
                    val resolved = ShiftScheduleHelper.resolveEmployeeShift(emp, timesheets, dIso)
                    val cellColor = brigadePhaseColor(resolved.phase)
                    val isOverride = resolved.fromTimesheet

                    Surface(
                      modifier =
                        Modifier.width(52.dp)
                          .heightIn(min = 48.dp)
                          .clip(RoundedCornerShape(8.dp))
                          .clickable { handleDayCellTap(emp, dIso) }
                          .testTag("schedule_cell_${emp.id}_$dIso"),
                      shape = RoundedCornerShape(8.dp),
                      color =
                        if (isOverride) cellColor.copy(alpha = 0.24f)
                        else cellColor.copy(alpha = 0.08f),
                      border =
                        BorderStroke(
                          width = if (isOverride) 1.4.dp else 1.dp,
                          color =
                            if (isOverride) cellColor.copy(alpha = 0.85f)
                            else cellColor.copy(alpha = 0.26f),
                        ),
                    ) {
                      Column(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                      ) {
                        Text(
                          text = resolved.shiftLabel,
                          style =
                            MaterialTheme.typography.labelSmall.copy(
                              fontFamily = MonoFontFamily,
                              fontWeight = if (isOverride) FontWeight.Bold else FontWeight.Medium,
                              fontSize = 11.sp,
                            ),
                          color = if (isOverride) cellColor else cellColor.copy(alpha = 0.85f),
                          textAlign = TextAlign.Center,
                          maxLines = 1,
                        )
                        Text(
                          text =
                            if (isOverride) "${"%.0f".format(resolved.plannedOrActualHours)}${s.hoursShort}★"
                            else if (resolved.phase.isWorking) "цикл"
                            else "—",
                          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 9.sp),
                          color =
                            if (isOverride) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                          maxLines = 1,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    } else {
      // Grouped Brigades Roster View
      displayedBrigades.forEach { brigade ->
        val brPhase = daySchedule[brigade] ?: BrigadeDayPhase.OFF
        val brColor = brigadePhaseColor(brPhase)
        val brStaff = employeesByBrigade[brigade].orEmpty()
        val isExpanded = brigadeFilter != null || collapsedBrigades[brigade] != true
        val roleSummary =
          if (brigade.isRotating) {
            val opCount = brStaff.count { it.roleEnum == UserRole.OPERATOR }
            val qcCount = brStaff.count { it.roleEnum == UserRole.QC_INSPECTOR }
            val setCount = brStaff.count { it.roleEnum == UserRole.SETTER }
            if (uk) "$opCount опер · $qcCount ВТК · $setCount нал"
            else "$opCount опер · $qcCount ОТК · $setCount нал"
          } else {
            if (uk) "Адмін · Склад · Бух (${brStaff.size})"
            else "Админ · Склад · Бух (${brStaff.size})"
          }

        item(key = "brigade_hdr_${brigade.code}") {
          Surface(
            modifier =
              Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable { collapsedBrigades[brigade] = isExpanded }
                .testTag("brigade_section_hdr_${brigade.code.lowercase()}"),
            shape = RoundedCornerShape(14.dp),
            color = brColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, brColor.copy(alpha = 0.45f)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = CircleShape,
                  color = brColor.copy(alpha = 0.22f),
                  modifier = Modifier.size(34.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      imageVector = phaseIcon(brPhase),
                      contentDescription = null,
                      tint = brColor,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "${brigade.title(s.lang)} · ${brPhase.label(s.lang)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = roleSummary,
                    style = MaterialTheme.typography.labelSmall,
                    color = brColor,
                    fontWeight = FontWeight.SemiBold,
                  )
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                  label = "${brStaff.size}",
                  color = brColor,
                  backgroundColor = brColor.copy(alpha = 0.16f),
                )
                Icon(
                  imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                  contentDescription = null,
                  tint = brColor,
                )
              }
            }
          }
        }

        if (isExpanded) {
          if (brStaff.isEmpty()) {
            item(key = "brigade_empty_${brigade.code}") {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, LocalCncColors.current.cardBorder),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = if (uk) "У цій зміні немає призначених співробітників" else "В этой смене нет назначенных сотрудников",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
              }
            }
          } else {
            items(brStaff, key = { it.id }) { emp ->
              val resolved = ShiftScheduleHelper.resolveEmployeeShift(emp, timesheets, rosterDateIso)
              val pColor = brigadePhaseColor(resolved.phase)
              val assignedMachines =
                emp.assignedMachineSet.mapNotNull { id -> machinesById[id] }.ifEmpty { machinesByEmp[emp.id].orEmpty() }
              val empAccent = roleAccentColor(emp.roleEnum)

              IndustrialCard(
                modifier =
                  Modifier.clickable { handleEmployeeRowTap(emp) }
                    .testTag("roster_emp_card_${emp.id}"),
                borderColor = if (resolved.fromTimesheet) StatusRunning.copy(alpha = 0.45f) else empAccent.copy(alpha = 0.30f),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  EmployeeAvatar(
                    fullName = emp.fullName,
                    role = emp.roleEnum,
                    isActive = emp.isActive,
                    sizeDp = 42,
                  )
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      Text(
                        text = emp.fullName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                      )
                      if (!emp.isActive) {
                        StatusPill(
                          label = if (uk) "Архів" else "Архив",
                          color = StatusAlarm,
                          backgroundColor = StatusAlarm.copy(alpha = 0.14f),
                        )
                      }
                    }
                    Text(
                      text = buildString {
                        append(emp.roleEnum.localizedLabel(s.lang))
                        if (canSeeRoster || emp.id == currentUser.id) {
                          append(" · ${FormatUtils.formatCurrency(emp.hourlyRate)}/${s.hoursShort}")
                        }
                      },
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    if (assignedMachines.isNotEmpty() || resolved.fromTimesheet) {
                      Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        if (assignedMachines.isNotEmpty()) {
                          Text(
                            text = assignedMachines.joinToString(" · ") { it.code },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        if (resolved.fromTimesheet) {
                          Text(
                            text =
                              if (assignedMachines.isNotEmpty()) "· Табель"
                              else (if (uk) "За табелем на $rosterDateIso" else "По табелю на $rosterDateIso"),
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusRunning,
                            maxLines = 1,
                          )
                        }
                      }
                    }
                  }
                  StatusPill(
                    label =
                      if (resolved.fromTimesheet) "${resolved.shiftLabel} · ${"%.0f".format(resolved.plannedOrActualHours)}${s.hoursShort}"
                      else resolved.phase.shortCode,
                    color = pColor,
                    backgroundColor = pColor.copy(alpha = 0.14f),
                  )
                  IconButton(
                    onClick = {
                      if (isAdmin) onEditEmployee(emp)
                      else onOpenEmployeeProfile(emp.id)
                    },
                    modifier = Modifier.testTag("roster_emp_edit_${emp.id}"),
                  ) {
                    Icon(
                      imageVector = if (isAdmin) Icons.Outlined.Edit else Icons.Outlined.ManageAccounts,
                      contentDescription = if (uk) "Профіль / редагувати" else "Профиль / редактировать",
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
                if (allowEdit && canSeeRoster) {
                  Spacer(Modifier.height(6.dp))
                  HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                  Spacer(Modifier.height(4.dp))
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ShiftBrigade.entries, key = { it.code }) { targetBr ->
                      val isCurrent = ShiftBrigade.fromCode(emp.shiftType) == targetBr
                      FilterChip(
                        selected = isCurrent,
                        onClick = { if (!isCurrent) onAssignEmployeeBrigade(emp, targetBr.code) },
                        label = { Text(targetBr.chipLabel(s.lang)) },
                        modifier = Modifier.testTag("roster_card_${emp.id}_move_${targetBr.code.lowercase()}"),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }
}
