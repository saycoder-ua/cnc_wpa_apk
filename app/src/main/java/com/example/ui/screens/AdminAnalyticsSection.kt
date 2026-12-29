package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AssignmentTurnedIn
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.InventoryItemEntity
import com.example.data.InventoryMovementEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MaintenanceTaskEntity
import com.example.data.ShiftHandoverEntity
import com.example.data.TimesheetEntryEntity
import com.example.data.WorkshopConfig
import com.example.domain.AnalyticsEngine
import com.example.domain.FormatUtils
import com.example.domain.MaintenanceStatus
import com.example.domain.ParetoReasonItem
import com.example.domain.PlanningAndMaintenanceEngine
import com.example.domain.ToolWearEngine
import com.example.domain.ToolWearLevel
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSetup
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.ceil

private enum class ScrapGroupMode { MACHINE, OPERATOR, REASON, OPERATION, TOOL }

private enum class ParetoDateRange {
  TODAY,
  DAYS_7,
  DAYS_30,
  ALL;

  fun label(lang: AppLanguage): String =
    when (this) {
      TODAY -> if (lang == AppLanguage.UK) "Сьогодні" else "Сегодня"
      DAYS_7 -> if (lang == AppLanguage.UK) "7 днів" else "7 дней"
      DAYS_30 -> if (lang == AppLanguage.UK) "30 днів" else "30 дней"
      ALL -> if (lang == AppLanguage.UK) "Усе" else "Всё"
    }

  fun startMillis(nowMillis: Long): Long? {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    return when (this) {
      TODAY -> today.atStartOfDay(zone).toInstant().toEpochMilli()
      DAYS_7 -> today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
      DAYS_30 -> today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli()
      ALL -> null
    }
  }
}

@Composable
fun AdminAnalyticsList(
  machines: List<MachineEntity>,
  downtimes: List<DowntimeEventEntity>,
  defects: List<DefectRecordEntity>,
  employees: List<EmployeeEntity>,
  timesheets: List<TimesheetEntryEntity>,
  selectedMonth: YearMonth,
  config: WorkshopConfig,
  nowMillis: Long,
  inventoryItems: List<InventoryItemEntity> = emptyList(),
  inventoryMovements: List<InventoryMovementEntity> = emptyList(),
  maintenanceTasks: List<MaintenanceTaskEntity> = emptyList(),
  onSendToolWearTelegram: (() -> Unit)? = null,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var scrapMode by remember { mutableStateOf(ScrapGroupMode.MACHINE) }
  var paretoRange by remember { mutableStateOf(ParetoDateRange.DAYS_30) }
  var selectedWorkshop by remember { mutableStateOf<String?>(null) }
  var selectedOeeMachineId by remember { mutableStateOf<String?>(null) }

  val workshops = remember(machines) {
    machines.map { it.workshop.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }

  val allOeeList = remember(machines, downtimes, nowMillis / 10_000L) {
    AnalyticsEngine.computeOee(machines, downtimes, nowMillis)
  }
  val oeeList = remember(allOeeList, selectedWorkshop) {
    if (selectedWorkshop == null) allOeeList else allOeeList.filter { it.workshop == selectedWorkshop }
  }
  val avgOee = if (oeeList.isEmpty()) 0.0 else oeeList.map { it.oee }.average()
  val avgAvail = if (oeeList.isEmpty()) 0.0 else oeeList.map { it.availability }.average()
  val avgPerf = if (oeeList.isEmpty()) 0.0 else oeeList.map { it.performance }.average()
  val avgQual = if (oeeList.isEmpty()) 0.0 else oeeList.map { it.quality }.average()
  val focusedOee =
    remember(oeeList, selectedOeeMachineId) {
      oeeList.firstOrNull { it.machineId == selectedOeeMachineId } ?: oeeList.firstOrNull()
    }

  val pareto = remember(downtimes, machines, nowMillis / 10_000L, s.lang, paretoRange, selectedWorkshop) {
    AnalyticsEngine.computeDowntimePareto(
      downtimes = downtimes,
      nowMillis = nowMillis,
      lang = s.lang,
      machines = machines,
      workshop = selectedWorkshop,
      fromMillis = paretoRange.startMillis(nowMillis),
      toMillis = nowMillis,
      includeAllReasons = true,
    )
  }
  val paretoTotalMin = pareto.sumOf { it.totalMinutes }
  val paretoEventsCount = pareto.sumOf { it.eventsCount }
  val paretoVitalCount = pareto.count { it.totalMinutes > 0.0 && (it.cumulativePct - it.sharePct) < 80.0 }

  val scrapItems = remember(defects, scrapMode) {
    when (scrapMode) {
      ScrapGroupMode.MACHINE -> AnalyticsEngine.computeScrapByMachine(defects)
      ScrapGroupMode.OPERATOR -> AnalyticsEngine.computeScrapByOperator(defects)
      ScrapGroupMode.REASON -> AnalyticsEngine.computeScrapByReason(defects)
      ScrapGroupMode.OPERATION -> AnalyticsEngine.computeScrapByOperation(defects)
      ScrapGroupMode.TOOL -> AnalyticsEngine.computeScrapByTool(defects)
    }
  }

  val payrollRows = remember(employees, timesheets, selectedMonth, config) {
    AnalyticsEngine.computePayrollComparison(employees, timesheets, selectedMonth, config)
  }
  val totalPayroll = payrollRows.sumOf { it.totalPay }
  val totalHours = payrollRows.sumOf { it.totalHours }

  val toolWearForecasts = remember(machines, inventoryItems, inventoryMovements, nowMillis / 30_000L, selectedWorkshop) {
    ToolWearEngine.computeForecast(
      machines = machines,
      inventoryItems = inventoryItems,
      movements = inventoryMovements,
      nowMillis = nowMillis,
      workshopFilter = selectedWorkshop,
    )
  }
  val toolCriticalCount = toolWearForecasts.count { it.level == ToolWearLevel.CRITICAL }
  val toolSoonCount = toolWearForecasts.count { it.level == ToolWearLevel.SOON }
  val toolOkCount = toolWearForecasts.count { it.level == ToolWearLevel.OK }

  val filteredMachinesWs = remember(machines, selectedWorkshop) {
    if (selectedWorkshop == null) machines else machines.filter { it.workshop == selectedWorkshop }
  }
  val filteredMachineIdsWs = remember(filteredMachinesWs) { filteredMachinesWs.map { it.id }.toSet() }
  val smedSummary = remember(filteredMachinesWs, nowMillis / 10_000L) {
    PlanningAndMaintenanceEngine.evaluateWorkshopSmed(filteredMachinesWs, nowMillis)
  }
  val maintEvaluated = remember(maintenanceTasks, filteredMachinesWs, nowMillis / 30_000L) {
    PlanningAndMaintenanceEngine.evaluateAllMaintenanceTasks(
      tasks = maintenanceTasks.filter { filteredMachineIdsWs.contains(it.machineId) },
      machines = filteredMachinesWs,
      nowMillis = nowMillis,
    )
  }
  val maintSummary = remember(maintEvaluated) {
    PlanningAndMaintenanceEngine.summarizeWorkshopMaintenance(maintEvaluated)
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 0. Global Workshop Filter for Analytics
    if (workshops.size > 1) {
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedWorkshop == null,
              onClick = { selectedWorkshop = null },
              label = { Text(if (uk) "Усі цехи" else "Все цеха") },
              modifier = Modifier.testTag("analytics_workshop_all"),
            )
          }
          items(workshops) { ws ->
            FilterChip(
              selected = selectedWorkshop == ws,
              onClick = { selectedWorkshop = ws },
              label = { Text(ws) },
              modifier = Modifier.testTag("analytics_workshop_${ws.replace(" ", "_")}"),
            )
          }
        }
      }
    }

    // 1. OEE Report & Visual Charts (Workshop Gauge + Per-Machine Column Chart + A/P/Q Detail)
    item {
      IndustrialCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SectionHeader(
            title = if (uk) "OEE верстатів і цеху" else "OEE станков и цеха",
            subtitle = if (uk) "Доступність × Продуктивність × Якість" else "Доступность × Производительность × Качество",
          )
          StatusPill(
            label = "${if (uk) "Ціль" else "Цель"} 85%",
            color = MaterialTheme.colorScheme.primary,
            backgroundColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
          )
        }
        Spacer(Modifier.height(12.dp))

        // Workshop OEE Radial Gauge + Average A/P/Q Bars
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          val avgColor = oeeAccentColor(avgOee)
          Box(modifier = Modifier.size(104.dp).testTag("oee_workshop_gauge"), contentAlignment = Alignment.Center) {
            val track = MaterialTheme.colorScheme.surfaceVariant
            Canvas(modifier = Modifier.fillMaxSize()) {
              drawArc(
                color = track,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round),
              )
              drawArc(
                color = avgColor,
                startAngle = 135f,
                sweepAngle = 270f * avgOee.toFloat().coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round),
              )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              MonoValue(
                text = "${(avgOee * 100).toInt()}%",
                color = avgColor,
                fontSizeSp = 22,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "OEE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OeeFactorBarRow(
              label = if (uk) "Доступність (A)" else "Доступность (A)",
              fraction = avgAvail,
              color = MaterialTheme.colorScheme.primary,
            )
            OeeFactorBarRow(
              label = if (uk) "Продуктив. (P)" else "Производит. (P)",
              fraction = avgPerf,
              color = Color(0xFF06B6D4),
            )
            OeeFactorBarRow(
              label = if (uk) "Якість (Q)" else "Качество (Q)",
              fraction = avgQual,
              color = StatusRunning,
            )
          }
        }

        if (oeeList.isNotEmpty()) {
          Spacer(Modifier.height(14.dp))
          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
          Spacer(Modifier.height(12.dp))

          // Vertical Per-Machine OEE Column Chart
          Text(
            text = if (uk) "Графік OEE по кожному верстату" else "График OEE по каждому станку",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
          Spacer(Modifier.height(8.dp))
          OeeMachinesBarChart(
            items = oeeList,
            selectedMachineId = focusedOee?.machineId,
          )
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ChartLegendSwatch(color = StatusRunning, label = "≥75%")
            ChartLegendSwatch(color = StatusPaused, label = "50–74%")
            ChartLegendSwatch(color = StatusAlarm, label = "<50%")
            ChartLegendSwatch(color = MaterialTheme.colorScheme.primary, label = "85%", isDashed = true)
          }

          Spacer(Modifier.height(12.dp))

          // Interactive Machine Selector Chips
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(oeeList, key = { it.machineId }) { item ->
              FilterChip(
                selected = focusedOee?.machineId == item.machineId,
                onClick = { selectedOeeMachineId = item.machineId },
                label = { Text("${item.machineCode} · ${(item.oee * 100).toInt()}%") },
                modifier = Modifier.testTag("oee_select_${item.machineId}"),
              )
            }
          }

          focusedOee?.let { sel ->
            Spacer(Modifier.height(8.dp))
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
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
                  Text(
                    text = "${sel.machineCode} · ${sel.machineName}${if (sel.workshop.isNotBlank()) " (${sel.workshop})" else ""}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  MonoValue(
                    text = "${(sel.oee * 100).toInt()}%",
                    color = oeeAccentColor(sel.oee),
                    fontSizeSp = 16,
                    fontWeight = FontWeight.Bold,
                  )
                }
                OeeFactorBarRow(
                  label = "A · ${if (uk) "Доступність" else "Доступность"}",
                  fraction = sel.availability,
                  color = MaterialTheme.colorScheme.primary,
                )
                OeeFactorBarRow(
                  label = "P · ${if (uk) "Продуктивність" else "Производительность"}",
                  fraction = sel.performance,
                  color = Color(0xFF06B6D4),
                )
                OeeFactorBarRow(
                  label = "Q · ${if (uk) "Якість" else "Качество"}",
                  fraction = sel.quality,
                  color = StatusRunning,
                )
              }
            }
          }
        }
      }
    }

    // 2. Downtime Pareto Chart across all 11 reasons with Date & Workshop filters
    item {
      IndustrialCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.Assessment, contentDescription = null, tint = StatusPaused)
          SectionHeader(
            title = if (uk) "Діаграма Парето (11 причин)" else "Диаграмма Парето (11 причин)",
            subtitle =
              if (uk) "Простої за періодом і цехом · лінія 80%"
              else "Простои по периоду и цеху · линия 80%",
          )
        }
        Spacer(Modifier.height(10.dp))

        // Date Range Filter Chips
        Text(
          text = if (uk) "Період:" else "Период:",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(ParetoDateRange.entries) { range ->
            FilterChip(
              selected = paretoRange == range,
              onClick = { paretoRange = range },
              label = { Text(range.label(s.lang)) },
              modifier = Modifier.testTag("pareto_date_${range.name.lowercase()}"),
            )
          }
        }

        Spacer(Modifier.height(10.dp))

        // Summary KPI Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column {
            Text(
              text = if (uk) "Усього простою" else "Всего простоя",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MonoValue(
              text = "${"%.0f".format(paretoTotalMin)} ${if (uk) "хв" else "мин"}",
              color = StatusPaused,
              fontSizeSp = 16,
              fontWeight = FontWeight.Bold,
            )
          }
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = if (uk) "Подій" else "Событий",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MonoValue(
              text = paretoEventsCount.toString(),
              color = MaterialTheme.colorScheme.onSurface,
              fontSizeSp = 16,
              fontWeight = FontWeight.Bold,
            )
          }
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = if (uk) "Топ-80% причин" else "Топ-80% причин",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MonoValue(
              text = "$paretoVitalCount / ${pareto.size}",
              color = StatusAlarm,
              fontSizeSp = 16,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Spacer(Modifier.height(12.dp))
        ParetoCanvasChart(items = pareto, uk = uk)

        Spacer(Modifier.height(10.dp))
        // Legend
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          ChartLegendSwatch(color = StatusPaused, label = if (uk) "Хвилини" else "Минуты")
          ChartLegendSwatch(color = StatusAlarm, label = if (uk) "Аварія #5" else "Авария #5")
          ChartLegendSwatch(color = MaterialTheme.colorScheme.primary, label = "Σ %", isLine = true)
          ChartLegendSwatch(color = StatusAlarm.copy(alpha = 0.7f), label = "80%", isDashed = true)
        }

        Spacer(Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))

        // Itemized list of all 11 reasons
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          pareto.forEach { p ->
            val active = p.totalMinutes > 0.0
            val barColor =
              when {
                !active -> MaterialTheme.colorScheme.surfaceVariant
                p.reasonCode == 5 -> StatusAlarm
                (p.cumulativePct - p.sharePct) < 80.0 -> StatusPaused
                else -> MaterialTheme.colorScheme.primary
              }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "#${p.reasonCode} ${p.reasonLabel}",
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                  color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Text(
                  text =
                    if (active) {
                      "${"%.0f".format(p.totalMinutes)} ${if (uk) "хв" else "мин"} (${p.eventsCount}) · ${"%.0f".format(p.sharePct)}% · Σ${"%.0f".format(p.cumulativePct)}%"
                    } else {
                      "0 ${if (uk) "хв" else "мин"}"
                    },
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                  color = if (active) barColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
              }
              HorizontalPercentBar(
                fraction = if (active) (p.sharePct / 100.0).toFloat() else 0f,
                color = barColor,
              )
            }
          }
        }
      }
    }

    // 3. Scrap Breakdown (Machine / Operator / Reason)
    item {
      IndustrialCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusAlarm)
          SectionHeader(
            title = if (uk) "Аналіз браку" else "Анализ брака",
            subtitle = "${if (uk) "Усього" else "Всего"}: ${defects.sumOf { it.qty }} ${s.pcs}",
          )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = scrapMode == ScrapGroupMode.MACHINE,
              onClick = { scrapMode = ScrapGroupMode.MACHINE },
              label = { Text(if (uk) "Верстати" else "Станки") },
              modifier = Modifier.testTag("scrap_group_machine"),
            )
          }
          item {
            FilterChip(
              selected = scrapMode == ScrapGroupMode.OPERATOR,
              onClick = { scrapMode = ScrapGroupMode.OPERATOR },
              label = { Text(if (uk) "Оператори" else "Операторы") },
              modifier = Modifier.testTag("scrap_group_operator"),
            )
          }
          item {
            FilterChip(
              selected = scrapMode == ScrapGroupMode.REASON,
              onClick = { scrapMode = ScrapGroupMode.REASON },
              label = { Text(if (uk) "Причини" else "Причины") },
              modifier = Modifier.testTag("scrap_group_reason"),
            )
          }
          item {
            FilterChip(
              selected = scrapMode == ScrapGroupMode.OPERATION,
              onClick = { scrapMode = ScrapGroupMode.OPERATION },
              label = { Text(if (uk) "Операції" else "Операции") },
              modifier = Modifier.testTag("scrap_group_operation"),
            )
          }
          item {
            FilterChip(
              selected = scrapMode == ScrapGroupMode.TOOL,
              onClick = { scrapMode = ScrapGroupMode.TOOL },
              label = { Text(if (uk) "Інструмент" else "Инструмент") },
              modifier = Modifier.testTag("scrap_group_tool"),
            )
          }
        }
        Spacer(Modifier.height(10.dp))
        if (scrapItems.isEmpty()) {
          Text(
            text = s.noDefects,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            scrapItems.forEach { item ->
              Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Text(
                    text = "${item.qty} ${s.pcs} (${"%.0f".format(item.sharePct)}%)",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = StatusAlarm,
                  )
                }
                HorizontalPercentBar(fraction = (item.sharePct / 100.0).toFloat(), color = StatusAlarm)
              }
            }
          }
        }
      }
    }

    // 4. Monthly Payroll (ФОТ) Comparison in UAH (₴)
    item {
      IndustrialCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Outlined.Payments, contentDescription = null, tint = StatusRunning)
          SectionHeader(
            title = if (uk) "Порівняння ФОП і годин (₴)" else "Сравнение ФОТ и часов (₴)",
            subtitle = "${s.months[selectedMonth.monthValue - 1]} ${selectedMonth.year} · ${"%.1f".format(totalHours)} ${s.hoursShort}",
          )
        }
        Spacer(Modifier.height(6.dp))
        MonoValue(
          text = FormatUtils.formatCurrency(totalPayroll),
          color = StatusRunning,
          fontSizeSp = 22,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          payrollRows.forEach { row ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(row.employeeName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                  Text(
                    text = "${row.roleLabel} · ${"%.1f".format(row.totalHours)} ${s.hoursShort}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Column(horizontalAlignment = Alignment.End) {
                  MonoValue(
                    text = FormatUtils.formatCurrency(row.totalPay),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSizeSp = 14,
                    fontWeight = FontWeight.Bold,
                  )
                  Text(
                    text = "${"%.0f".format(row.shareOfPayrollPct)}%",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              HorizontalPercentBar(
                fraction = (row.shareOfPayrollPct / 100.0).toFloat(),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }

    // 5. Cutting Tool Wear & Replacement Forecast
    item {
      IndustrialCard(
        borderColor =
          when {
            toolCriticalCount > 0 -> StatusAlarm.copy(alpha = 0.5f)
            toolSoonCount > 0 -> StatusPaused.copy(alpha = 0.45f)
            else -> null
          }
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(Icons.Outlined.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            SectionHeader(
              title = if (uk) "Прогноз зносу інструменту" else "Прогноз износа инструмента",
              subtitle =
                if (uk) "Оцінка ресурсу пластин, фрез і свердел · ${selectedWorkshop ?: "усі цехи"}"
                else "Оценка ресурса пластин, фрез и свёрл · ${selectedWorkshop ?: "все цеха"}",
            )
          }
          if (onSendToolWearTelegram != null && toolWearForecasts.isNotEmpty()) {
            IconButton(
              onClick = onSendToolWearTelegram,
              modifier = Modifier.testTag("tool_wear_send_tg_btn"),
            ) {
              Icon(
                imageVector = Icons.Outlined.Send,
                contentDescription = if (uk) "Надіслати прогноз в Telegram" else "Отправить прогноз в Telegram",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
        }
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ToolWearKpiBadge(
            label = if (uk) "Замінити" else "Заменить",
            count = toolCriticalCount,
            color = StatusAlarm,
            modifier = Modifier.weight(1f),
          )
          ToolWearKpiBadge(
            label = if (uk) "Скоро" else "Скоро",
            count = toolSoonCount,
            color = StatusPaused,
            modifier = Modifier.weight(1f),
          )
          ToolWearKpiBadge(
            label = if (uk) "Норма" else "Норма",
            count = toolOkCount,
            color = StatusRunning,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(Modifier.height(10.dp))
        if (toolWearForecasts.isEmpty()) {
          Text(
            text =
              if (uk) "Додайте ріжучий інструмент (пластини, фрези, свердла) на вкладці «Склад» для прогнозу."
              else "Добавьте режущий инструмент (пластины, фрезы, свёрла) на вкладке «Склад» для прогноза.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            toolWearForecasts.forEach { f ->
              val accent =
                when (f.level) {
                  ToolWearLevel.CRITICAL -> StatusAlarm
                  ToolWearLevel.SOON -> StatusPaused
                  ToolWearLevel.OK -> StatusRunning
                }
              val etaText =
                if (f.estimatedReplaceInHours <= 0.05) {
                  if (uk) "Замінити зараз" else "Заменить сейчас"
                } else {
                  val h = "%.1f".format(f.estimatedReplaceInHours)
                  if (uk) "Заміна через ~$h год" else "Замена через ~$h ч"
                }
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${f.machineCode} · ${f.itemName}",
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        "${f.partsUsed}/${f.partsLimit} ${s.pcs} · ${"%.1f".format(f.hoursUsed)}/${"%.1f".format(f.hoursLimit)} ${s.hoursShort} · $etaText",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  Column(horizontalAlignment = Alignment.End) {
                    MonoValue(
                      text = "${f.wearPct.toInt()}%",
                      color = accent,
                      fontSizeSp = 14,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = f.level.label(s.lang),
                      style = MaterialTheme.typography.labelSmall,
                      color = accent,
                    )
                  }
                }
                LinearProgressIndicator(
                  progress = { (f.wearPct / 100.0).toFloat().coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                  color = accent,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  strokeCap = StrokeCap.Round,
                )
              }
            }
          }
        }
      }
    }

    // 6. Preventive Maintenance (Moto-Hours) & SMED Setup Report
    item {
      IndustrialCard(modifier = Modifier.testTag("analytics_maint_smed_card")) {
        SectionHeader(
          title = if (uk) "Регламентне ТО та наладки SMED" else "Регламентное ТО и наладки SMED",
          subtitle =
            if (uk) "Середній час наладки: ${"%.1f".format(smedSummary.avgSetupMin)} хв · Прострочено ТО: ${maintSummary.overdueCount}"
            else "Среднее время наладки: ${"%.1f".format(smedSummary.avgSetupMin)} мин · Просрочено ТО: ${maintSummary.overdueCount}",
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ToolWearKpiBadge(
            label = if (uk) "Простр. ТО" else "Проср. ТО",
            count = maintSummary.overdueCount,
            color = if (maintSummary.overdueCount > 0) StatusAlarm else StatusRunning,
            modifier = Modifier.weight(1f),
          )
          ToolWearKpiBadge(
            label = if (uk) "Скоро ТО" else "Скоро ТО",
            count = maintSummary.dueSoonCount,
            color = if (maintSummary.dueSoonCount > 0) StatusPaused else StatusRunning,
            modifier = Modifier.weight(1f),
          )
          ToolWearKpiBadge(
            label = if (uk) "SMED перевищ." else "SMED превыш.",
            count = smedSummary.exceededCount,
            color = if (smedSummary.exceededCount > 0) StatusAlarm else StatusSetup,
            modifier = Modifier.weight(1f),
          )
        }
        if (maintEvaluated.isNotEmpty()) {
          Spacer(Modifier.height(10.dp))
          val hourUnit = if (uk) "год" else "ч"
          val motoUnit = if (uk) "м/г" else "м/ч"
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            maintEvaluated.take(6).forEach { ev ->
              val col =
                when (ev.status) {
                  MaintenanceStatus.OVERDUE -> StatusAlarm
                  MaintenanceStatus.DUE_SOON -> StatusPaused
                  MaintenanceStatus.OK -> StatusRunning
                }
              Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${ev.task.machineCode} · ${ev.task.title}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "${"%.0f".format(ev.currentMotoHours)}/${"%.0f".format(ev.nextDueMotoHours)} $motoUnit",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                    color = col,
                  )
                }
                LinearProgressIndicator(
                  progress = { ev.progressFraction },
                  modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                  color = col,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
                  strokeCap = StrokeCap.Round,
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

@Composable
private fun ToolWearKpiBadge(
  label: String,
  count: Int,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(10.dp),
    color = color.copy(alpha = 0.12f),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MonoValue(
        text = count.toString(),
        color = color,
        fontSizeSp = 16,
        fontWeight = FontWeight.Bold,
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun AdminShiftHandoverList(
  handovers: List<ShiftHandoverEntity>,
  machines: List<MachineEntity>,
  employees: List<EmployeeEntity>,
  onRecordHandover: (shiftLabel: String, handoverToName: String, note: String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var showDialog by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      IndustrialCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Outlined.AssignmentTurnedIn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Text(
                text = if (uk) "Здача / приймання зміни" else "Сдача / приёмка смены",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Spacer(Modifier.height(4.dp))
            Text(
              text =
                if (uk) "Фіксація поточного зрізу плану, браку та коментарів операторів"
                else "Фиксация текущего среза плана, брака и комментариев операторов",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Button(
            onClick = { showDialog = true },
            modifier = Modifier.height(48.dp).testTag("record_handover_btn"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (uk) "Здати" else "Сдать")
          }
        }
        Spacer(Modifier.height(8.dp))
        val doneTotal = machines.sumOf { it.completedQty }
        val scrapTotal = machines.sumOf { it.scrapQty }
        Text(
          text = "${s.doneParts}: $doneTotal ${s.pcs} · ${s.scrapKpi}: $scrapTotal ${s.pcs}",
          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    if (handovers.isEmpty()) {
      item {
        IndustrialCard {
          Text(
            text = if (uk) "Записів передачі змін поки немає" else "Записей передачи смен пока нет",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(handovers, key = { it.id }) { ho ->
        IndustrialCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(ho.shiftLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
              text = FormatUtils.formatDateTime(ho.createdAt),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = "${ho.handoverFromName} → ${ho.handoverToName.ifBlank { "—" }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = "${s.doneParts}: ${ho.producedQty} ${s.pcs} · ${s.scrapKpi}: ${ho.scrapQty} · ${s.downtimesSection}: ${ho.downtimeCount} · SOS: ${ho.openSosCount}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (ho.note.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(ho.note, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }

  if (showDialog) {
    var shiftLabel by remember { mutableStateOf(if (uk) "Денна 12 год" else "Дневная 12 ч") }
    var handoverTo by remember { mutableStateOf(employees.firstOrNull()?.fullName.orEmpty()) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showDialog = false },
      title = { Text(if (uk) "Нова здача зміни" else "Новая сдача смены") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = shiftLabel,
            onValueChange = { shiftLabel = it },
            label = { Text(if (uk) "Назва зміни" else "Название смены") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("handover_shift_input"),
          )
          OutlinedTextField(
            value = handoverTo,
            onValueChange = { handoverTo = it },
            label = { Text(if (uk) "Кому передано (ПІБ)" else "Кому передано (ФИО)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(if (uk) "Коментар та зауваження по верстатах" else "Комментарий и замечания по станкам") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 4,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            onRecordHandover(shiftLabel, handoverTo, note)
            showDialog = false
          },
          modifier = Modifier.testTag("confirm_handover_btn"),
        ) {
          Text(s.save)
        }
      },
      dismissButton = { TextButton(onClick = { showDialog = false }) { Text(s.cancel) } },
    )
  }
}

@Composable
private fun ParetoCanvasChart(items: List<ParetoReasonItem>, uk: Boolean) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val gridColor = MaterialTheme.colorScheme.outlineVariant
  val mutedBarColor = MaterialTheme.colorScheme.surfaceVariant
  val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
  val maxMinRaw = items.maxOfOrNull { it.totalMinutes } ?: 0.0
  val maxMin = if (maxMinRaw <= 0.0) 10.0 else ceil(maxMinRaw / 10.0) * 10.0
  val minUnit = if (uk) "хв" else "мин"

  Column(modifier = Modifier.fillMaxWidth().testTag("pareto_canvas_chart")) {
    Row(
      modifier = Modifier.fillMaxWidth().height(180.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Left Y-axis: downtime minutes
      Column(
        modifier = Modifier.width(36.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End,
      ) {
        Text("${"%.0f".format(maxMin)}", fontSize = 9.sp, fontFamily = MonoFontFamily, color = labelColor)
        Text("${"%.0f".format(maxMin / 2.0)}", fontSize = 9.sp, fontFamily = MonoFontFamily, color = labelColor)
        Text("0 $minUnit", fontSize = 8.sp, fontFamily = MonoFontFamily, color = labelColor, maxLines = 1)
      }

      Spacer(Modifier.width(4.dp))

      Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
        val w = size.width
        val h = size.height
        val topPad = 8.dp.toPx()
        val bottomPad = 4.dp.toPx()
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

        // Subtle horizontal gridlines (0%, 25%, 50%, 75%, 100%)
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
          val y = topPad + plotH * (1f - frac)
          drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1.dp.toPx(),
          )
        }

        // Dashed 80% Pareto threshold line
        val y80 = topPad + plotH * 0.20f
        drawLine(
          color = StatusAlarm.copy(alpha = 0.7f),
          start = Offset(0f, y80),
          end = Offset(w, y80),
          strokeWidth = 1.5.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
        )

        if (items.isEmpty()) return@Canvas
        val slotW = w / items.size.toFloat()
        val barW = (slotW * 0.62f).coerceAtLeast(4.dp.toPx())
        val cornerR = CornerRadius(3.dp.toPx(), 3.dp.toPx())

        val linePath = Path()
        val dotCenters = mutableListOf<Offset>()

        items.forEachIndexed { idx, item ->
          val cx = slotW * idx + slotW / 2f
          val barFrac = (item.totalMinutes / maxMin).toFloat().coerceIn(0f, 1f)
          val barH = if (item.totalMinutes > 0.0) (plotH * barFrac).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
          val barTop = topPad + plotH - barH
          val barColor =
            when {
              item.totalMinutes <= 0.0 -> mutedBarColor
              item.reasonCode == 5 -> StatusAlarm
              (item.cumulativePct - item.sharePct) < 80.0 -> StatusPaused
              else -> primaryColor.copy(alpha = 0.65f)
            }

          drawRoundRect(
            color = barColor,
            topLeft = Offset(cx - barW / 2f, barTop),
            size = Size(barW, barH),
            cornerRadius = cornerR,
          )

          if (maxMinRaw > 0.0) {
            val cumFrac = (item.cumulativePct / 100.0).toFloat().coerceIn(0f, 1f)
            val dotY = topPad + plotH * (1f - cumFrac)
            val pt = Offset(cx, dotY)
            dotCenters += pt
            if (idx == 0) linePath.moveTo(pt.x, pt.y) else linePath.lineTo(pt.x, pt.y)
          }
        }

        if (dotCenters.isNotEmpty()) {
          drawPath(
            path = linePath,
            color = primaryColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
          dotCenters.forEach { pt ->
            drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = pt)
            drawCircle(color = primaryColor, radius = 2.2.dp.toPx(), center = pt)
          }
        }
      }

      Spacer(Modifier.width(4.dp))

      // Right Y-axis: cumulative %
      Column(
        modifier = Modifier.width(34.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.Start,
      ) {
        Text("100%", fontSize = 9.sp, fontFamily = MonoFontFamily, color = primaryColor)
        Text("80%", fontSize = 9.sp, fontFamily = MonoFontFamily, color = StatusAlarm)
        Text("0%", fontSize = 9.sp, fontFamily = MonoFontFamily, color = labelColor)
      }
    }

    Spacer(Modifier.height(4.dp))

    // X-axis reason codes aligned directly under the 11 bars
    Row(modifier = Modifier.fillMaxWidth().padding(start = 40.dp, end = 38.dp)) {
      items.forEach { item ->
        Text(
          text = "#${item.reasonCode}",
          fontSize = 9.sp,
          fontFamily = MonoFontFamily,
          fontWeight = if (item.totalMinutes > 0.0) FontWeight.Bold else FontWeight.Normal,
          color = if (item.reasonCode == 5 && item.totalMinutes > 0.0) StatusAlarm else labelColor,
          textAlign = TextAlign.Center,
          modifier = Modifier.weight(1f),
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun ChartLegendSwatch(
  color: Color,
  label: String,
  isLine: Boolean = false,
  isDashed: Boolean = false,
) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    when {
      isLine -> {
        Box(modifier = Modifier.width(12.dp).height(2.5.dp).background(color, RoundedCornerShape(2.dp)))
      }
      isDashed -> {
        Canvas(modifier = Modifier.width(14.dp).height(2.dp)) {
          drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f),
          )
        }
      }
      else -> {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
      }
    }
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
private fun HorizontalPercentBar(fraction: Float, color: Color) {
  val track = MaterialTheme.colorScheme.surfaceVariant
  Box(modifier = Modifier.fillMaxWidth().height(8.dp)) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val r = CornerRadius(5.dp.toPx(), 5.dp.toPx())
      drawRoundRect(color = track, cornerRadius = r)
      val w = size.width * fraction.coerceIn(0f, 1f)
      if (w > 2f) {
        drawRoundRect(color = color, topLeft = Offset.Zero, size = Size(w, size.height), cornerRadius = r)
      }
    }
  }
}

@Composable
private fun OeeFactorBarRow(
  label: String,
  fraction: Double,
  color: Color,
) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(
        text = "${(fraction * 100).toInt()}%",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
        color = color,
      )
    }
    HorizontalPercentBar(fraction = fraction.toFloat().coerceIn(0f, 1f), color = color)
  }
}

@Composable
private fun OeeMachinesBarChart(
  items: List<com.example.domain.MachineOee>,
  selectedMachineId: String?,
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val gridColor = MaterialTheme.colorScheme.outlineVariant
  val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
  val trackColor = MaterialTheme.colorScheme.surfaceVariant

  Column(modifier = Modifier.fillMaxWidth().testTag("oee_machines_bar_chart")) {
    Row(
      modifier = Modifier.fillMaxWidth().height(150.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.width(34.dp).fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End,
      ) {
        Text("100%", fontSize = 9.sp, fontFamily = MonoFontFamily, color = labelColor)
        Text("50%", fontSize = 9.sp, fontFamily = MonoFontFamily, color = labelColor)
        Text("0%", fontSize = 9.sp, fontFamily = MonoFontFamily, color = labelColor)
      }
      Spacer(Modifier.width(6.dp))
      Canvas(modifier = Modifier.weight(1f).fillMaxHeight()) {
        val w = size.width
        val h = size.height
        val topPad = 6.dp.toPx()
        val bottomPad = 4.dp.toPx()
        val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)

        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
          val y = topPad + plotH * (1f - frac)
          drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1.dp.toPx(),
          )
        }

        // 85% World-Class OEE benchmark line
        val y85 = topPad + plotH * 0.15f
        drawLine(
          color = primaryColor.copy(alpha = 0.8f),
          start = Offset(0f, y85),
          end = Offset(w, y85),
          strokeWidth = 1.5.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f),
        )

        if (items.isEmpty()) return@Canvas
        val slotW = w / items.size.toFloat()
        val barW = (slotW * 0.56f).coerceIn(8.dp.toPx(), 34.dp.toPx())
        val cornerR = CornerRadius(4.dp.toPx(), 4.dp.toPx())

        items.forEachIndexed { idx, item ->
          val cx = slotW * idx + slotW / 2f
          val barLeft = cx - barW / 2f
          // Background column track
          drawRoundRect(
            color = trackColor.copy(alpha = 0.4f),
            topLeft = Offset(barLeft, topPad),
            size = Size(barW, plotH),
            cornerRadius = cornerR,
          )
          val frac = item.oee.toFloat().coerceIn(0f, 1f)
          val barH = if (frac > 0f) (plotH * frac).coerceAtLeast(4.dp.toPx()) else 2.dp.toPx()
          val barTop = topPad + plotH - barH
          val barCol = oeeAccentColor(item.oee)
          drawRoundRect(
            color = barCol,
            topLeft = Offset(barLeft, barTop),
            size = Size(barW, barH),
            cornerRadius = cornerR,
          )
          if (item.machineId == selectedMachineId) {
            drawRoundRect(
              color = primaryColor,
              topLeft = Offset(barLeft - 1.5.dp.toPx(), barTop - 1.5.dp.toPx()),
              size = Size(barW + 3.dp.toPx(), barH + 3.dp.toPx()),
              cornerRadius = cornerR,
              style = Stroke(width = 1.8.dp.toPx()),
            )
          }
        }
      }
    }
    Spacer(Modifier.height(4.dp))
    Row(modifier = Modifier.fillMaxWidth().padding(start = 40.dp)) {
      items.forEach { item ->
        val isSel = item.machineId == selectedMachineId
        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = "${(item.oee * 100).toInt()}%",
            fontSize = 9.sp,
            fontFamily = MonoFontFamily,
            fontWeight = FontWeight.Bold,
            color = oeeAccentColor(item.oee),
            maxLines = 1,
          )
          Text(
            text = item.machineCode,
            fontSize = 9.sp,
            fontFamily = MonoFontFamily,
            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
            color = if (isSel) primaryColor else labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

private fun oeeAccentColor(oee: Double): Color =
  when {
    oee >= 0.75 -> StatusRunning
    oee >= 0.50 -> StatusPaused
    else -> StatusAlarm
  }
