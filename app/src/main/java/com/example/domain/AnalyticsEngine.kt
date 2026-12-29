package com.example.domain

import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeCatalog
import com.example.data.DowntimeEventEntity
import com.example.data.EmployeeEntity
import com.example.data.MachineEntity
import com.example.data.TimesheetEntryEntity
import com.example.data.WorkshopConfig
import com.example.data.labelFor
import com.example.data.localizedLabel
import java.time.YearMonth

data class MachineOee(
  val machineId: String,
  val machineCode: String,
  val machineName: String,
  val availability: Double, // 0..1
  val performance: Double,  // 0..1
  val quality: Double,      // 0..1
  val oee: Double,          // 0..1
  val workshop: String = "",
)

data class ParetoReasonItem(
  val reasonCode: Int,
  val reasonLabel: String,
  val eventsCount: Int,
  val totalMinutes: Double,
  val sharePct: Double,
  val cumulativePct: Double,
)

data class ScrapBreakdownItem(
  val label: String,
  val qty: Int,
  val sharePct: Double,
)

data class EmployeePayrollRow(
  val employeeId: String,
  val employeeName: String,
  val roleLabel: String,
  val totalHours: Double,
  val totalPay: Double,
  val shareOfPayrollPct: Double,
)

object AnalyticsEngine {
  /**
   * Computes OEE = Availability * Performance * Quality for every machine.
   */
  fun computeOee(
    machines: List<MachineEntity>,
    downtimes: List<DowntimeEventEntity>,
    nowMillis: Long,
  ): List<MachineOee> {
    return machines.map { m ->
      val runSec = (m.currentElapsedRunMillis(nowMillis) / 1000.0).coerceAtLeast(0.0)
      val downSec =
        downtimes
          .filter { it.machineId == m.id }
          .sumOf { dt ->
            if (dt.endedAt != null) dt.durationSec.coerceAtLeast(0L)
            else ((nowMillis - dt.startedAt) / 1000L).coerceAtLeast(0L)
          }
          .toDouble()
      val plannedSec = (runSec + downSec).coerceAtLeast(1.0)
      val availability = if (runSec == 0.0 && downSec == 0.0) 1.0 else (runSec / plannedSec).coerceIn(0.0, 1.0)

      val totalParts = (m.completedQty + m.scrapQty).coerceAtLeast(0)
      val idealRunSec = totalParts * m.cycleTimeSec.coerceAtLeast(1).toDouble()
      val performance = if (runSec <= 1.0) 0.0 else (idealRunSec / runSec).coerceIn(0.0, 1.0)

      val quality = if (totalParts == 0) 1.0 else (m.completedQty.toDouble() / totalParts.toDouble()).coerceIn(0.0, 1.0)
      val oee = (availability * performance * quality).coerceIn(0.0, 1.0)

      MachineOee(
        machineId = m.id,
        machineCode = m.code,
        machineName = m.name,
        availability = availability,
        performance = performance,
        quality = quality,
        oee = oee,
        workshop = m.workshop,
      )
    }
  }

  /**
   * Computes Pareto downtime distribution across CNC downtime reasons.
   * Supports filtering by date range and workshop, and optionally returns all 11 reasons.
   */
  fun computeDowntimePareto(
    downtimes: List<DowntimeEventEntity>,
    nowMillis: Long,
    lang: AppLanguage,
    machines: List<MachineEntity> = emptyList(),
    workshop: String? = null,
    fromMillis: Long? = null,
    toMillis: Long? = null,
    includeAllReasons: Boolean = false,
  ): List<ParetoReasonItem> {
    val machineWorkshopMap = machines.associate { it.id to it.workshop }
    val filtered =
      downtimes.filter { dt ->
        val matchesFrom = fromMillis == null || dt.startedAt >= fromMillis
        val matchesTo = toMillis == null || dt.startedAt <= toMillis
        val matchesWorkshop =
          workshop.isNullOrBlank() ||
            machineWorkshopMap[dt.machineId] == workshop
        matchesFrom && matchesTo && matchesWorkshop
      }

    val byCode = filtered.groupBy { it.reasonCode }
    val codes =
      if (includeAllReasons) {
        (DowntimeCatalog.all.map { it.code } + byCode.keys).distinct()
      } else {
        byCode.keys.toList()
      }

    val grouped =
      codes
        .map { code ->
          val events = byCode[code].orEmpty()
          val totalSec =
            events.sumOf { dt ->
              if (dt.endedAt != null) dt.durationSec.coerceAtLeast(0L)
              else ((nowMillis - dt.startedAt) / 1000L).coerceAtLeast(0L)
            }
          Triple(code, events.size, totalSec / 60.0)
        }
        .sortedWith(compareByDescending<Triple<Int, Int, Double>> { it.third }.thenBy { it.first })

    val rawTotalMin = grouped.sumOf { it.third }
    val grandTotalMin = rawTotalMin.coerceAtLeast(0.01)
    var runningPct = 0.0
    return grouped.map { (code, count, min) ->
      val share = if (rawTotalMin <= 0.0) 0.0 else (min / grandTotalMin) * 100.0
      runningPct = if (rawTotalMin <= 0.0) 0.0 else (runningPct + share).coerceAtMost(100.0)
      ParetoReasonItem(
        reasonCode = code,
        reasonLabel = DowntimeCatalog.labelFor(code, lang),
        eventsCount = count,
        totalMinutes = min,
        sharePct = share,
        cumulativePct = runningPct,
      )
    }
  }

  fun computeScrapByMachine(defects: List<DefectRecordEntity>): List<ScrapBreakdownItem> {
    val total = defects.sumOf { it.qty }.coerceAtLeast(1)
    return defects
      .groupBy { it.machineCode }
      .map { (code, list) ->
        val q = list.sumOf { it.qty }
        ScrapBreakdownItem(code, q, (q.toDouble() / total.toDouble()) * 100.0)
      }
      .sortedByDescending { it.qty }
  }

  fun computeScrapByOperator(defects: List<DefectRecordEntity>): List<ScrapBreakdownItem> {
    val total = defects.sumOf { it.qty }.coerceAtLeast(1)
    return defects
      .groupBy { it.operatorName.ifBlank { "—" } }
      .map { (op, list) ->
        val q = list.sumOf { it.qty }
        ScrapBreakdownItem(op, q, (q.toDouble() / total.toDouble()) * 100.0)
      }
      .sortedByDescending { it.qty }
  }

  fun computeScrapByReason(defects: List<DefectRecordEntity>): List<ScrapBreakdownItem> {
    val total = defects.sumOf { it.qty }.coerceAtLeast(1)
    return defects
      .groupBy { it.reason.ifBlank { "—" } }
      .map { (r, list) ->
        val q = list.sumOf { it.qty }
        ScrapBreakdownItem(r, q, (q.toDouble() / total.toDouble()) * 100.0)
      }
      .sortedByDescending { it.qty }
  }

  fun computeScrapByOperation(defects: List<DefectRecordEntity>): List<ScrapBreakdownItem> {
    val total = defects.sumOf { it.qty }.coerceAtLeast(1)
    return defects
      .groupBy { it.operationName.ifBlank { "—" } }
      .map { (op, list) ->
        val q = list.sumOf { it.qty }
        ScrapBreakdownItem(op, q, (q.toDouble() / total.toDouble()) * 100.0)
      }
      .sortedByDescending { it.qty }
  }

  fun computeScrapByTool(defects: List<DefectRecordEntity>): List<ScrapBreakdownItem> {
    val total = defects.sumOf { it.qty }.coerceAtLeast(1)
    return defects
      .groupBy { it.toolRef.ifBlank { "—" } }
      .map { (tool, list) ->
        val q = list.sumOf { it.qty }
        ScrapBreakdownItem(tool, q, (q.toDouble() / total.toDouble()) * 100.0)
      }
      .sortedByDescending { it.qty }
  }

  fun computePayrollComparison(
    employees: List<EmployeeEntity>,
    timesheets: List<TimesheetEntryEntity>,
    month: YearMonth,
    config: WorkshopConfig,
  ): List<EmployeePayrollRow> {
    val prefix = month.toString()
    val raw =
      employees.map { emp ->
        val entries = timesheets.filter { it.employeeId == emp.id && it.dateIso.startsWith(prefix) }
        val summary = PayrollCalculator.calculateMonthly(emp, entries, config)
        Triple(emp, summary.totalHours, summary.totalPay)
      }
    val grandPayroll = raw.sumOf { it.third }.coerceAtLeast(1.0)
    return raw
      .map { (emp, hours, pay) ->
        EmployeePayrollRow(
          employeeId = emp.id,
          employeeName = emp.fullName,
          roleLabel = emp.roleEnum.localizedLabel(config.language),
          totalHours = hours,
          totalPay = pay,
          shareOfPayrollPct = (pay / grandPayroll) * 100.0,
        )
      }
      .sortedByDescending { it.totalPay }
  }
}
