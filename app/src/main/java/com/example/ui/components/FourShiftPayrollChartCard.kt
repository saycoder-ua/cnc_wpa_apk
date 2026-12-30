package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.LocalStrings
import com.example.data.TimesheetEntryEntity
import com.example.data.WorkshopConfig
import com.example.data.localizedLabel
import com.example.domain.FormatUtils
import com.example.domain.FourShiftPayrollRow
import com.example.domain.PayrollCalculator
import com.example.domain.ShiftBrigade
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private enum class PayrollDatePreset {
  FULL_MONTH,
  FIRST_HALF,
  SECOND_HALF,
  LAST_7_DAYS,
  TODAY,
  CUSTOM,
}

private enum class PayrollRoleScope { BOTH, OPERATORS_ONLY, SETTERS_ONLY }

@Composable
fun FourShiftPayrollChartCard(
  employees: List<EmployeeEntity>,
  timesheets: List<TimesheetEntryEntity>,
  selectedMonth: YearMonth,
  config: WorkshopConfig,
  lang: AppLanguage,
  onSelectEmployee: (String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = lang == AppLanguage.UK
  val isoFmt = remember { DateTimeFormatter.ISO_LOCAL_DATE }
  val shortFmt = remember { DateTimeFormatter.ofPattern("dd.MM") }

  var expanded by remember { mutableStateOf(true) }
  var datePreset by remember { mutableStateOf(PayrollDatePreset.FULL_MONTH) }
  var customStart by remember { mutableStateOf(selectedMonth.atDay(1)) }
  var customEnd by remember { mutableStateOf(selectedMonth.atEndOfMonth()) }
  var showCustomDialog by remember { mutableStateOf(false) }
  var roleScope by remember { mutableStateOf(PayrollRoleScope.BOTH) }
  var selectedBrigade by remember { mutableStateOf<ShiftBrigade?>(null) }

  val today = remember { LocalDate.now() }
  val (rangeStart, rangeEnd) =
    remember(datePreset, selectedMonth, customStart, customEnd, today) {
      val monthStart = selectedMonth.atDay(1)
      val monthEnd = selectedMonth.atEndOfMonth()
      when (datePreset) {
        PayrollDatePreset.FULL_MONTH -> monthStart to monthEnd
        PayrollDatePreset.FIRST_HALF -> monthStart to selectedMonth.atDay(15.coerceAtMost(monthEnd.dayOfMonth))
        PayrollDatePreset.SECOND_HALF -> selectedMonth.atDay(16.coerceAtMost(monthEnd.dayOfMonth)) to monthEnd
        PayrollDatePreset.LAST_7_DAYS -> {
          val anchor = if (YearMonth.from(today) == selectedMonth) today else monthEnd
          anchor.minusDays(6).coerceAtLeast(monthStart) to anchor
        }
        PayrollDatePreset.TODAY -> {
          val anchor = if (YearMonth.from(today) == selectedMonth) today else monthEnd
          anchor to anchor
        }
        PayrollDatePreset.CUSTOM -> minOf(customStart, customEnd) to maxOf(customStart, customEnd)
      }
    }

  val startIso = rangeStart.format(isoFmt)
  val endIso = rangeEnd.format(isoFmt)
  val daysCount = (ChronoUnit.DAYS.between(rangeStart, rangeEnd) + 1L).coerceAtLeast(1L)

  val report =
    remember(employees, timesheets, startIso, endIso, config) {
      PayrollCalculator.calculateFourShiftPayrollByDateRange(
        employees = employees,
        entries = timesheets,
        startDateIso = startIso,
        endDateIso = endIso,
        config = config,
      )
    }

  val visibleOpPay = if (roleScope == PayrollRoleScope.SETTERS_ONLY) 0.0 else report.totalOperatorPay
  val visibleSetPay = if (roleScope == PayrollRoleScope.OPERATORS_ONLY) 0.0 else report.totalSetterPay
  val visibleTotalPay = visibleOpPay + visibleSetPay
  val visibleHours =
    when (roleScope) {
      PayrollRoleScope.BOTH -> report.totalHours
      PayrollRoleScope.OPERATORS_ONLY -> report.totalOperatorHours
      PayrollRoleScope.SETTERS_ONLY -> report.totalSetterHours
    }
  val avgRatePerHour = if (visibleHours > 0.0) visibleTotalPay / visibleHours else 0.0

  val maxBarValue =
    remember(report, roleScope) {
      report.rows.maxOfOrNull { row ->
        when (roleScope) {
          PayrollRoleScope.BOTH -> maxOf(row.operatorTotalPay, row.setterTotalPay)
          PayrollRoleScope.OPERATORS_ONLY -> row.operatorTotalPay
          PayrollRoleScope.SETTERS_ONLY -> row.setterTotalPay
        }
      } ?: 0.0
    }

  val selectedRow: FourShiftPayrollRow? =
    remember(report, selectedBrigade) {
      selectedBrigade?.let { br -> report.rows.firstOrNull { it.brigade == br } }
        ?: report.rows.maxByOrNull { it.totalPay }
    }

  val operatorColor = StatusRunning
  val setterColor = Color(0xFF0284C7)
  val nightColor = Color(0xFF06B6D4)
  val otColor = StatusPaused
  val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
  val highlightBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)

  val animProgress by animateFloatAsState(
    targetValue = 1f,
    animationSpec = tween(durationMillis = 320),
    label = "four_shift_chart_anim",
  )

  IndustrialCard(
    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
    modifier = Modifier.testTag("ts_payroll_chart_card"),
  ) {
    // Collapsible Header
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
            text = if (uk) "Нарахування: оператори і наладчики (4 зміни)" else "Зарплаты: операторы и наладчики (4 смены)",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "${rangeStart.format(shortFmt)} — ${rangeEnd.format(shortFmt)} ($daysCount ${if (uk) "дн." else "дн."})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MonoValue(
          text = FormatUtils.formatCurrency(visibleTotalPay),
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

    Spacer(Modifier.height(6.dp))

    // Date Range Presets + Custom Period Dialog Trigger
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      item {
        FilterChip(
          selected = datePreset == PayrollDatePreset.FULL_MONTH,
          onClick = { datePreset = PayrollDatePreset.FULL_MONTH },
          label = { Text(if (uk) "Весь місяць" else "Весь месяц") },
          modifier = Modifier.testTag("payroll_date_full_month"),
        )
      }
      item {
        FilterChip(
          selected = datePreset == PayrollDatePreset.FIRST_HALF,
          onClick = { datePreset = PayrollDatePreset.FIRST_HALF },
          label = { Text("1–15") },
          modifier = Modifier.testTag("payroll_date_first_half"),
        )
      }
      item {
        FilterChip(
          selected = datePreset == PayrollDatePreset.SECOND_HALF,
          onClick = { datePreset = PayrollDatePreset.SECOND_HALF },
          label = { Text(if (uk) "16–кін." else "16–кон.") },
          modifier = Modifier.testTag("payroll_date_second_half"),
        )
      }
      item {
        FilterChip(
          selected = datePreset == PayrollDatePreset.LAST_7_DAYS,
          onClick = { datePreset = PayrollDatePreset.LAST_7_DAYS },
          label = { Text(if (uk) "7 днів" else "7 дней") },
          modifier = Modifier.testTag("payroll_date_7d"),
        )
      }
      item {
        FilterChip(
          selected = datePreset == PayrollDatePreset.TODAY,
          onClick = { datePreset = PayrollDatePreset.TODAY },
          label = { Text(if (uk) "Сьогодні" else "Сегодня") },
          modifier = Modifier.testTag("payroll_date_today"),
        )
      }
      item {
        FilterChip(
          selected = datePreset == PayrollDatePreset.CUSTOM,
          onClick = {
            customStart = rangeStart
            customEnd = rangeEnd
            showCustomDialog = true
          },
          leadingIcon = { Icon(Icons.Outlined.DateRange, contentDescription = null, modifier = Modifier.size(15.dp)) },
          label = {
            Text(
              if (datePreset == PayrollDatePreset.CUSTOM) "${rangeStart.format(shortFmt)}–${rangeEnd.format(shortFmt)}"
              else (if (uk) "Період…" else "Период…")
            )
          },
          modifier = Modifier.testTag("payroll_date_custom"),
        )
      }
    }

    // Role scope chips
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      item {
        FilterChip(
          selected = roleScope == PayrollRoleScope.BOTH,
          onClick = { roleScope = PayrollRoleScope.BOTH },
          label = { Text(if (uk) "Оператори + Наладчики" else "Операторы + Наладчики") },
          modifier = Modifier.testTag("payroll_scope_both"),
        )
      }
      item {
        FilterChip(
          selected = roleScope == PayrollRoleScope.OPERATORS_ONLY,
          onClick = { roleScope = PayrollRoleScope.OPERATORS_ONLY },
          label = { Text(if (uk) "Лише оператори" else "Только операторы") },
          modifier = Modifier.testTag("payroll_scope_operators"),
        )
      }
      item {
        FilterChip(
          selected = roleScope == PayrollRoleScope.SETTERS_ONLY,
          onClick = { roleScope = PayrollRoleScope.SETTERS_ONLY },
          label = { Text(if (uk) "Лише наладчики" else "Только наладчики") },
          modifier = Modifier.testTag("payroll_scope_setters"),
        )
      }
    }

    Spacer(Modifier.height(6.dp))

    // KPI Summary Strip
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      PayrollKpiBox(
        title = if (uk) "Оператори" else "Операторы",
        value = formatCompactHryvnia(visibleOpPay),
        sub = "${"%.0f".format(if (roleScope == PayrollRoleScope.SETTERS_ONLY) 0.0 else report.totalOperatorHours)} ${s.hoursShort}",
        accent = operatorColor,
        modifier = Modifier.weight(1f),
      )
      PayrollKpiBox(
        title = if (uk) "Наладчики" else "Наладчики",
        value = formatCompactHryvnia(visibleSetPay),
        sub = "${"%.0f".format(if (roleScope == PayrollRoleScope.OPERATORS_ONLY) 0.0 else report.totalSetterHours)} ${s.hoursShort}",
        accent = setterColor,
        modifier = Modifier.weight(1f),
      )
      PayrollKpiBox(
        title = if (uk) "Сер. ставка" else "Ср. ставка",
        value = "${"%.0f".format(avgRatePerHour)} ₴/${s.hoursShort}",
        sub = "${if (uk) "Надбавки" else "Доп."}: ${formatCompactHryvnia(report.totalOvertimeAndNightPay)}",
        accent = otColor,
        modifier = Modifier.weight(1f),
      )
    }

    Spacer(Modifier.height(8.dp))

    // Stacked Segment Color Legend
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      if (roleScope != PayrollRoleScope.SETTERS_ONLY) {
        item { PayrollLegendDot(operatorColor, if (uk) "Оператори (база)" else "Операторы (база)") }
      }
      if (roleScope != PayrollRoleScope.OPERATORS_ONLY) {
        item { PayrollLegendDot(setterColor, if (uk) "Наладчики (база)" else "Наладчики (база)") }
      }
      item { PayrollLegendDot(nightColor, s.nightLabel) }
      item { PayrollLegendDot(otColor, if (uk) "Понаднорм./премія" else "Сверхур./премия") }
    }

    Spacer(Modifier.height(10.dp))

    if (maxBarValue <= 0.0) {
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
              if (uk) "За обраний період (${rangeStart.format(shortFmt)}–${rangeEnd.format(shortFmt)}) немає нарахувань по змінах 1–4"
              else "За период (${rangeStart.format(shortFmt)}–${rangeEnd.format(shortFmt)}) нет начислений по сменам 1–4",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      return@IndustrialCard
    }

    val safeMax = maxBarValue.coerceAtLeast(1.0)
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f) }

    // 4-Shift Stacked Dual-Column Bar Chart
    Row(modifier = Modifier.fillMaxWidth().height(168.dp)) {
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
          val topPad = 8.dp.toPx()
          val chartH = (h - topPad).coerceAtLeast(1f)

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

          val count = report.rows.size.coerceAtLeast(1)
          val slotW = w / count
          val barGap = 5.dp.toPx()
          val showDual = roleScope == PayrollRoleScope.BOTH
          val barW =
            if (showDual) ((slotW * 0.64f - barGap) / 2f).coerceIn(10.dp.toPx(), 26.dp.toPx())
            else (slotW * 0.44f).coerceIn(14.dp.toPx(), 34.dp.toPx())
          val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())

          fun drawStackedColumn(
            xLeft: Float,
            basePay: Double,
            nightPay: Double,
            extraPay: Double,
            baseColor: Color,
          ) {
            val total = basePay + nightPay + extraPay
            if (total <= 0.0) return
            val totalH = ((total / safeMax).toFloat() * chartH * animProgress).coerceAtLeast(3.dp.toPx())
            val bH = (basePay / total).toFloat() * totalH
            val nH = (nightPay / total).toFloat() * totalH
            val eH = (extraPay / total).toFloat() * totalH
            var cursorY = h
            if (bH > 0f) {
              drawRoundRect(
                color = baseColor,
                topLeft = Offset(xLeft, cursorY - bH),
                size = Size(barW, bH),
                cornerRadius = corner,
              )
              cursorY -= bH
            }
            if (nH > 0f) {
              drawRect(
                color = nightColor,
                topLeft = Offset(xLeft, cursorY - nH),
                size = Size(barW, nH),
              )
              cursorY -= nH
            }
            if (eH > 0f) {
              drawRoundRect(
                color = otColor,
                topLeft = Offset(xLeft, cursorY - eH),
                size = Size(barW, eH),
                cornerRadius = corner,
              )
            }
          }

          report.rows.forEachIndexed { idx, row ->
            val centerX = slotW * idx + slotW / 2f
            if (selectedRow?.brigade == row.brigade) {
              drawRoundRect(
                color = highlightBg,
                topLeft = Offset(slotW * idx + 2.dp.toPx(), 0f),
                size = Size((slotW - 4.dp.toPx()).coerceAtLeast(1f), h),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
              )
            }

            when (roleScope) {
              PayrollRoleScope.BOTH -> {
                drawStackedColumn(
                  xLeft = centerX - barGap / 2f - barW,
                  basePay = row.operatorBasePay,
                  nightPay = row.operatorNightPay,
                  extraPay = row.operatorOvertimeAndBonusPay,
                  baseColor = operatorColor,
                )
                drawStackedColumn(
                  xLeft = centerX + barGap / 2f,
                  basePay = row.setterBasePay,
                  nightPay = row.setterNightPay,
                  extraPay = row.setterOvertimeAndBonusPay,
                  baseColor = setterColor,
                )
              }
              PayrollRoleScope.OPERATORS_ONLY -> {
                drawStackedColumn(
                  xLeft = centerX - barW / 2f,
                  basePay = row.operatorBasePay,
                  nightPay = row.operatorNightPay,
                  extraPay = row.operatorOvertimeAndBonusPay,
                  baseColor = operatorColor,
                )
              }
              PayrollRoleScope.SETTERS_ONLY -> {
                drawStackedColumn(
                  xLeft = centerX - barW / 2f,
                  basePay = row.setterBasePay,
                  nightPay = row.setterNightPay,
                  extraPay = row.setterOvertimeAndBonusPay,
                  baseColor = setterColor,
                )
              }
            }
          }
        }

        // Interactive 48dp+ column click overlay
        Row(modifier = Modifier.fillMaxSize()) {
          report.rows.forEach { row ->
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

    // X-Axis Shift Columns (См.1 .. См.4)
    Row(modifier = Modifier.fillMaxWidth().padding(start = 44.dp)) {
      report.rows.forEach { row ->
        val isSelected = selectedRow?.brigade == row.brigade
        val colTotal =
          when (roleScope) {
            PayrollRoleScope.BOTH -> row.totalPay
            PayrollRoleScope.OPERATORS_ONLY -> row.operatorTotalPay
            PayrollRoleScope.SETTERS_ONLY -> row.setterTotalPay
          }
        Column(
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(8.dp))
              .clickable { selectedBrigade = row.brigade }
              .padding(vertical = 4.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = row.brigade.chipLabel(lang),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = formatCompactHryvnia(colTotal, withCurrency = false),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold),
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Selected Shift Drill-Down Panel (Breakdown + Individual Staff)
    if (selectedRow != null) {
      Spacer(Modifier.height(8.dp))
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth().testTag("ts_payroll_chart_detail"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = selectedRow.brigade.title(lang),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "${selectedRow.totalShifts} ${s.shiftsLabel.lowercase()} · ${"%.1f".format(selectedRow.totalHours)} ${s.hoursShort}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            MonoValue(
              text = FormatUtils.formatCurrency(selectedRow.totalPay),
              fontSizeSp = 15,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          if (roleScope != PayrollRoleScope.SETTERS_ONLY) {
            RoleBreakdownRow(
              roleTitle = "${if (uk) "Оператори" else "Операторы"} (${selectedRow.operatorCount})",
              hours = selectedRow.operatorHours,
              base = selectedRow.operatorBasePay,
              night = selectedRow.operatorNightPay,
              extra = selectedRow.operatorOvertimeAndBonusPay,
              total = selectedRow.operatorTotalPay,
              color = operatorColor,
              hoursShort = s.hoursShort,
            )
          }
          if (roleScope != PayrollRoleScope.OPERATORS_ONLY) {
            RoleBreakdownRow(
              roleTitle = "${if (uk) "Наладчики" else "Наладчики"} (${selectedRow.setterCount})",
              hours = selectedRow.setterHours,
              base = selectedRow.setterBasePay,
              night = selectedRow.setterNightPay,
              extra = selectedRow.setterOvertimeAndBonusPay,
              total = selectedRow.setterTotalPay,
              color = setterColor,
              hoursShort = s.hoursShort,
            )
          }

          if (selectedRow.employeeItems.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            selectedRow.employeeItems.forEach { item ->
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onSelectEmployee(item.employee.id) }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .testTag("payroll_detail_emp_${item.employee.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                EmployeeAvatar(
                  fullName = item.employee.fullName,
                  role = item.employee.roleEnum,
                  isActive = item.employee.isActive,
                  sizeDp = 30,
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = item.employee.fullName,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text =
                      "${item.employee.roleEnum.localizedLabel(lang)} · ${item.summary.shiftsCount} см · ${"%.1f".format(item.summary.totalHours)} ${s.hoursShort}" +
                        (if (item.summary.nightHours > 0.0) " · 🌙${"%.0f".format(item.summary.nightHours)}" else "") +
                        (if (item.summary.overtimeHours > 0.0) " · +${"%.1f".format(item.summary.overtimeHours)}" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                MonoValue(
                  text = FormatUtils.formatCurrency(item.summary.totalPay),
                  fontSizeSp = 13,
                  fontWeight = FontWeight.Bold,
                  color = roleAccentColor(item.employee.roleEnum),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showCustomDialog) {
    BackHandler { showCustomDialog = false }
    CustomDateRangeDialog(
      initialStart = rangeStart,
      initialEnd = rangeEnd,
      uk = uk,
      onDismiss = { showCustomDialog = false },
      onApply = { newStart, newEnd ->
        customStart = newStart
        customEnd = newEnd
        datePreset = PayrollDatePreset.CUSTOM
        showCustomDialog = false
      },
    )
  }
}

@Composable
private fun PayrollKpiBox(
  title: String,
  value: String,
  sub: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = accent.copy(alpha = 0.1f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
      Text(title, style = MaterialTheme.typography.labelSmall, color = accent, maxLines = 1)
      MonoValue(text = value, fontSizeSp = 13, fontWeight = FontWeight.Bold)
      Text(
        text = sub,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontSize = 10.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun RoleBreakdownRow(
  roleTitle: String,
  hours: Double,
  base: Double,
  night: Double,
  extra: Double,
  total: Double,
  color: Color,
  hoursShort: String,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = "$roleTitle · ${"%.1f".format(hours)} $hoursShort",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = color,
      )
      MonoValue(
        text = FormatUtils.formatCurrency(total),
        fontSizeSp = 12,
        fontWeight = FontWeight.Bold,
        color = color,
      )
    }
    Text(
      text = "База ${formatCompactHryvnia(base)} · Ночн. ${formatCompactHryvnia(night)} · Сверх./прем. ${formatCompactHryvnia(extra)}",
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun PayrollLegendDot(color: Color, label: String) {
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

@Composable
private fun CustomDateRangeDialog(
  initialStart: LocalDate,
  initialEnd: LocalDate,
  uk: Boolean,
  onDismiss: () -> Unit,
  onApply: (LocalDate, LocalDate) -> Unit,
) {
  val s = LocalStrings.current
  val fmt = remember { DateTimeFormatter.ISO_LOCAL_DATE }
  var startDate by remember { mutableStateOf(initialStart) }
  var endDate by remember { mutableStateOf(initialEnd) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (uk) "Період для графіка зарплат" else "Период для графика зарплат") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        DateStepperRow(
          label = if (uk) "Початок періоду (З)" else "Начало периода (С)",
          date = startDate,
          formatted = startDate.format(fmt),
          onMinusDay = { startDate = startDate.minusDays(1) },
          onPlusDay = { startDate = startDate.plusDays(1) },
          onMinusWeek = { startDate = startDate.minusDays(7) },
          onPlusWeek = { startDate = startDate.plusDays(7) },
        )
        DateStepperRow(
          label = if (uk) "Кінець періоду (По)" else "Конец периода (По)",
          date = endDate,
          formatted = endDate.format(fmt),
          onMinusDay = { endDate = endDate.minusDays(1) },
          onPlusDay = { endDate = endDate.plusDays(1) },
          onMinusWeek = { endDate = endDate.minusDays(7) },
          onPlusWeek = { endDate = endDate.plusDays(7) },
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = false,
              onClick = {
                val now = LocalDate.now()
                startDate = now.withDayOfMonth(1)
                endDate = now
              },
              label = { Text(if (uk) "З 1-го до сьогодні" else "С 1-го по сегодня") },
            )
          }
          item {
            FilterChip(
              selected = false,
              onClick = {
                val now = LocalDate.now()
                startDate = now.minusDays(13)
                endDate = now
              },
              label = { Text(if (uk) "Останні 14 днів" else "Последние 14 дней") },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onApply(minOf(startDate, endDate), maxOf(startDate, endDate)) },
        modifier = Modifier.testTag("payroll_custom_date_apply"),
      ) { Text(if (uk) "Застосувати" else "Применить") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun DateStepperRow(
  label: String,
  date: LocalDate,
  formatted: String,
  onMinusDay: () -> Unit,
  onPlusDay: () -> Unit,
  onMinusWeek: () -> Unit,
  onPlusWeek: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(onClick = onMinusWeek, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("−7") }
        IconButton(onClick = onMinusDay) {
          Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "−1 день")
        }
        MonoValue(
          text = formatted,
          fontSizeSp = 14,
          fontWeight = FontWeight.Bold,
        )
        IconButton(onClick = onPlusDay) {
          Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "+1 день")
        }
        TextButton(onClick = onPlusWeek, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("+7") }
      }
    }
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
