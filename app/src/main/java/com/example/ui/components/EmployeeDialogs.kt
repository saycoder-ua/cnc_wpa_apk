package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.UserRole
import com.example.data.localizedLabel
import com.example.domain.BrigadeDayPhase
import com.example.domain.FormatUtils
import com.example.domain.PayrollSummary
import com.example.domain.ShiftBrigade
import com.example.domain.ShiftScheduleHelper
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import java.time.LocalDate
import java.time.format.DateTimeFormatter

fun employeeInitials(fullName: String): String {
  val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
  return when {
    parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
    parts.size == 1 -> parts[0].take(2).uppercase()
    else -> "??"
  }
}

fun roleAccentColor(role: UserRole): Color =
  when (role) {
    UserRole.OPERATOR -> StatusRunning
    UserRole.SETTER -> Color(0xFF0284C7)
    UserRole.QC_INSPECTOR -> StatusPaused
    UserRole.ADMIN -> Color(0xFF7C3AED)
    UserRole.STOREKEEPER -> Color(0xFF0D9488)
    UserRole.ACCOUNTANT -> Color(0xFFDB2777)
    UserRole.VIEWER -> Color(0xFF64748B)
  }

fun brigadePhaseColor(phase: BrigadeDayPhase): Color =
  when (phase) {
    BrigadeDayPhase.DAY -> StatusRunning
    BrigadeDayPhase.NIGHT -> Color(0xFF3B82F6)
    BrigadeDayPhase.RECOVERY -> StatusPaused
    BrigadeDayPhase.OFF -> Color(0xFF64748B)
    BrigadeDayPhase.OFFICE_5_2 -> Color(0xFF06B6D4)
  }

@Composable
fun EmployeeAvatar(
  fullName: String,
  role: UserRole,
  isActive: Boolean = true,
  sizeDp: Int = 42,
  modifier: Modifier = Modifier,
) {
  val accent = if (isActive) roleAccentColor(role) else MaterialTheme.colorScheme.outline
  Box(
    modifier = modifier.size(sizeDp.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      modifier = Modifier.size(sizeDp.dp),
      shape = CircleShape,
      color = accent.copy(alpha = 0.16f),
      border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = employeeInitials(fullName),
          style = MaterialTheme.typography.labelLarge.copy(
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (sizeDp * 0.34f).sp,
          ),
          color = accent,
        )
      }
    }
    if (!isActive) {
      Box(
        modifier =
          Modifier.align(Alignment.BottomEnd)
            .size(11.dp)
            .clip(CircleShape)
            .background(StatusAlarm),
      )
    }
  }
}

@Composable
fun EmployeeProfileDialog(
  employee: EmployeeEntity,
  machines: List<MachineEntity>,
  monthlySummary: PayrollSummary?,
  monthLabel: String,
  referenceDate: LocalDate,
  canViewPay: Boolean,
  canEditSchedule: Boolean,
  canEditProfile: Boolean,
  onDismiss: () -> Unit,
  onAssignBrigade: (String) -> Unit,
  onOpenTimesheet: () -> Unit,
  onEditDayShift: () -> Unit,
  onEditProfile: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val brigade = ShiftBrigade.fromCode(employee.shiftType)
  val roleColor = roleAccentColor(employee.roleEnum)
  val assignedCodes =
    remember(employee.assignedMachineIds, machines) {
      val set = employee.assignedMachineSet
      machines.filter { it.id in set }.map { it.code }
    }
  val upcomingDays =
    remember(brigade, referenceDate) {
      (0L..3L).map { offset ->
        val d = referenceDate.plusDays(offset)
        val phase = ShiftScheduleHelper.resolveBrigadePhase(brigade, d)
        d to phase
      }
    }
  val dayFmt = remember { DateTimeFormatter.ofPattern("dd.MM") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        EmployeeAvatar(
          fullName = employee.fullName,
          role = employee.roleEnum,
          isActive = employee.isActive,
          sizeDp = 48,
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = employee.fullName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(2.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
              label = employee.roleEnum.localizedLabel(s.lang),
              color = roleColor,
              backgroundColor = roleColor.copy(alpha = 0.14f),
            )
            if (!employee.isActive) {
              StatusPill(
                label = if (uk) "Неактивний" else "Неактивен",
                color = StatusAlarm,
                backgroundColor = StatusAlarm.copy(alpha = 0.14f),
              )
            }
          }
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Key details card
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ProfileMetaRow(
              icon = Icons.Outlined.Schedule,
              label = if (uk) "Зміна" else "Смена",
              value = brigade.title(s.lang),
            )
            if (canViewPay) {
              ProfileMetaRow(
                icon = Icons.Outlined.Badge,
                label = if (uk) "Ставка" else "Ставка",
                value = "${FormatUtils.formatCurrency(employee.hourlyRate)}/${s.hoursShort}",
              )
            }
            ProfileMetaRow(
              icon = Icons.Outlined.PrecisionManufacturing,
              label = if (uk) "Верстати" else "Станки",
              value =
                if (assignedCodes.isNotEmpty()) assignedCodes.joinToString(", ")
                else if (employee.roleEnum == UserRole.SETTER || employee.roleEnum == UserRole.QC_INSPECTOR) {
                  if (uk) "Весь цех" else "Весь цех"
                } else {
                  if (uk) "Не закріплені" else "Не закреплены"
                },
            )
            if (employee.telegramId.isNotBlank()) {
              ProfileMetaRow(
                icon = Icons.Outlined.Badge,
                label = "Telegram ID",
                value = employee.telegramId,
              )
            }
          }
        }

        // Upcoming 4-day cycle preview
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = if (uk) "Графік на 4 дні:" else "График на 4 дня:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            upcomingDays.forEach { (date, phase) ->
              val pColor = brigadePhaseColor(phase)
              Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                color = pColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, pColor.copy(alpha = 0.35f)),
              ) {
                Column(
                  modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Text(
                    text = date.format(dayFmt),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    text = phase.shortCode,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = pColor,
                  )
                }
              }
            }
          }
        }

        // Monthly Payroll / Hours Snapshot
        if (monthlySummary != null) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = monthLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "${monthlySummary.shiftsCount} ${s.shiftsLabel.lowercase()} · ${"%.1f".format(monthlySummary.totalHours)} ${s.hoursShort}",
                  style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
                )
              }
              if (canViewPay) {
                MonoValue(
                  text = FormatUtils.formatCurrency(monthlySummary.totalPay),
                  color = StatusRunning,
                  fontSizeSp = 15,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }

        // Quick 1-tap brigade transfer for Admin/Timesheet editor
        if (canEditSchedule) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              text = if (uk) "Перевести в іншу зміну:" else "Перевести в другую смену:",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              items(ShiftBrigade.entries) { br ->
                FilterChip(
                  selected = brigade == br,
                  onClick = { onAssignBrigade(br.code) },
                  label = { Text(br.chipLabel(s.lang)) },
                  modifier = Modifier.testTag("profile_brigade_${br.code.lowercase()}"),
                )
              }
            }
          }
        }

        // Quick actions row
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = onOpenTimesheet,
            modifier = Modifier.weight(1f).height(48.dp).testTag("profile_open_timesheet_btn"),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (uk) "Табель" else "Табель", maxLines = 1)
          }
          if (canEditSchedule) {
            OutlinedButton(
              onClick = onEditDayShift,
              modifier = Modifier.weight(1f).height(48.dp).testTag("profile_edit_day_btn"),
              shape = RoundedCornerShape(10.dp),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (uk) "Зміна дня" else "Смена дня", maxLines = 1)
            }
          }
        }
      }
    },
    confirmButton = {
      if (canEditProfile) {
        Button(
          onClick = onEditProfile,
          modifier = Modifier.testTag("profile_edit_emp_btn"),
        ) {
          Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(s.edit)
        }
      } else {
        TextButton(onClick = onDismiss) { Text(s.close) }
      }
    },
    dismissButton = {
      if (canEditProfile) {
        TextButton(onClick = onDismiss) { Text(s.close) }
      }
    },
  )
}

@Composable
private fun ProfileMetaRow(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
      Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.width(8.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun EmployeeEditDialog(
  existing: EmployeeEntity?,
  machines: List<MachineEntity>,
  allowActiveToggle: Boolean = true,
  onDismiss: () -> Unit,
  onSave: (String, UserRole, Double, String, String, String, String, Boolean) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var name by remember(existing?.id) { mutableStateOf(existing?.fullName.orEmpty()) }
  var role by remember(existing?.id) { mutableStateOf(existing?.roleEnum ?: UserRole.OPERATOR) }
  var rate by remember(existing?.id) { mutableStateOf(existing?.hourlyRate?.toInt()?.toString() ?: "650") }
  var tgId by remember(existing?.id) { mutableStateOf(existing?.telegramId.orEmpty()) }
  var newPin by remember(existing?.id) { mutableStateOf("") }
  var selectedMachines by remember(existing?.id) { mutableStateOf(existing?.assignedMachineSet ?: emptySet()) }
  var selectedBrigade by remember(existing?.id) {
    mutableStateOf(
      if (existing != null) ShiftBrigade.fromCode(existing.shiftType)
      else ShiftBrigade.BRIGADE_1
    )
  }
  var isActive by remember(existing?.id) { mutableStateOf(existing?.isActive ?: true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        if (existing == null) (if (uk) "Новий співробітник" else "Новый сотрудник")
        else "${s.edit}: ${existing.fullName.substringBefore(" ")}"
      )
    },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(s.fullNameLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("emp_edit_name_input"),
        )
        Text(if (uk) "Роль у цеху:" else "Роль в цехе:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(UserRole.entries) { r ->
            FilterChip(
              selected = role == r,
              onClick = {
                role = r
                if (existing == null && (r == UserRole.ADMIN || r == UserRole.STOREKEEPER || r == UserRole.ACCOUNTANT)) {
                  selectedBrigade = ShiftBrigade.SHIFT_5_2
                }
              },
              label = { Text(r.localizedLabel(s.lang)) },
              modifier = Modifier.testTag("emp_edit_role_${r.name.lowercase()}"),
            )
          }
        }
        Text(if (uk) "Бригада / графік зміни:" else "Бригада / график смены:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(ShiftBrigade.entries) { b ->
            FilterChip(
              selected = selectedBrigade == b,
              onClick = { selectedBrigade = b },
              label = { Text(b.chipLabel(s.lang)) },
              modifier = Modifier.testTag("emp_edit_brigade_${b.code.lowercase()}"),
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = rate,
            onValueChange = { rate = it.filter { c -> c.isDigit() } },
            label = { Text(s.ratePerHourLabel) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("emp_edit_rate_input"),
          )
          OutlinedTextField(
            value = tgId,
            onValueChange = { tgId = it.filter { c -> c.isDigit() || c == '-' } },
            label = { Text("Telegram ID") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("emp_edit_tg_input"),
          )
        }
        OutlinedTextField(
          value = newPin,
          onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
          label = {
            Text(
              if (existing == null) s.newPinLabel
              else (if (uk) "Новий PIN (порожнє = без змін)" else "Новый PIN (пусто = без изменений)")
            )
          },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("emp_edit_pin_input"),
        )
        Text(if (uk) "Закріплені верстати:" else "Закреплённые станки:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(machines, key = { it.id }) { m ->
            val checked = selectedMachines.contains(m.id)
            FilterChip(
              selected = checked,
              onClick = { selectedMachines = if (checked) selectedMachines - m.id else selectedMachines + m.id },
              label = { Text(m.code) },
              modifier = Modifier.testTag("emp_edit_machine_${m.id}"),
            )
          }
        }
        if (existing != null && allowActiveToggle) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (uk) "Співробітник активний у табелі" else "Сотрудник активен в табеле",
              style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
              checked = isActive,
              onCheckedChange = { isActive = it },
              modifier = Modifier.testTag("emp_edit_active_switch"),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            name,
            role,
            rate.toDoubleOrNull() ?: 600.0,
            tgId,
            selectedMachines.joinToString(","),
            newPin,
            selectedBrigade.code,
            isActive,
          )
        },
        enabled = name.isNotBlank() && (existing != null || (newPin.length >= 4 && newPin != "0000")),
        modifier = Modifier.testTag("emp_edit_save_btn"),
      ) { Text(s.save) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}
