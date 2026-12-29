package com.example.domain

import com.example.data.AppLanguage
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

enum class MeasurementVerdict {
  PASS,
  WARN,
  FAIL;

  fun label(lang: AppLanguage): String =
    when (this) {
      PASS -> if (lang == AppLanguage.UK) "Придатний" else "Годен"
      WARN -> if (lang == AppLanguage.UK) "На межі" else "На границе"
      FAIL -> if (lang == AppLanguage.UK) "Брак" else "Брак"
    }
}

data class MeasurementItem(
  val paramName: String,
  val nominal: Double,
  val minTol: Double,
  val maxTol: Double,
  val actual: Double,
) {
  val lowerLimit: Double get() = nominal + minTol
  val upperLimit: Double get() = nominal + maxTol
  val deviation: Double get() = actual - nominal
  val verdict: MeasurementVerdict get() = QualityToleranceEngine.evaluateMeasurement(nominal, minTol, maxTol, actual)
}

/**
 * Pure-Kotlin quality control tolerance checker and JSON codec for OTK measurement checklists.
 */
object QualityToleranceEngine {
  fun operationPresets(lang: AppLanguage): List<String> =
    if (lang == AppLanguage.UK) {
      listOf("Токарна чорнова", "Токарна чистова", "Фрезерування", "Свердління", "Різьба", "Відрізка")
    } else {
      listOf("Токарная черновая", "Токарная чистовая", "Фрезеровка", "Сверление", "Резьба", "Отрезка")
    }

  fun defaultTemplateMeasurements(lang: AppLanguage): List<MeasurementItem> =
    if (lang == AppLanguage.UK) {
      listOf(
        MeasurementItem("Діаметр Ø", 24.0, -0.02, 0.0, 23.99),
        MeasurementItem("Довжина L", 68.0, -0.1, 0.1, 68.02),
        MeasurementItem("Биття торця", 0.0, 0.0, 0.03, 0.015),
      )
    } else {
      listOf(
        MeasurementItem("Диаметр Ø", 24.0, -0.02, 0.0, 23.99),
        MeasurementItem("Длина L", 68.0, -0.1, 0.1, 68.02),
        MeasurementItem("Биение торца", 0.0, 0.0, 0.03, 0.015),
      )
    }

  /**
   * Evaluates a single measured value against `[nominal + minTol, nominal + maxTol]`.
   * Values within the outer 15% of either boundary are flagged as WARN.
   */
  fun evaluateMeasurement(
    nominal: Double,
    minTol: Double,
    maxTol: Double,
    actual: Double,
  ): MeasurementVerdict {
    val low = nominal + minOf(minTol, maxTol)
    val high = nominal + maxOf(minTol, maxTol)
    val eps = 1e-9
    if (actual < low - eps || actual > high + eps) {
      return MeasurementVerdict.FAIL
    }
    val span = (high - low).coerceAtLeast(0.0)
    if (span <= eps) return MeasurementVerdict.PASS
    val margin = span * 0.15
    val distLow = abs(actual - low)
    val distHigh = abs(high - actual)
    return if (distLow <= margin || distHigh <= margin) MeasurementVerdict.WARN
    else MeasurementVerdict.PASS
  }

  fun computeBatchVerdict(items: List<MeasurementItem>): MeasurementVerdict {
    if (items.isEmpty()) return MeasurementVerdict.PASS
    return when {
      items.any { it.verdict == MeasurementVerdict.FAIL } -> MeasurementVerdict.FAIL
      items.any { it.verdict == MeasurementVerdict.WARN } -> MeasurementVerdict.WARN
      else -> MeasurementVerdict.PASS
    }
  }

  fun verdictLabel(verdict: String, lang: AppLanguage): String {
    val v = runCatching { MeasurementVerdict.valueOf(verdict) }.getOrDefault(MeasurementVerdict.PASS)
    return v.label(lang)
  }

  fun encodeMeasurements(items: List<MeasurementItem>): String {
    val arr = JSONArray()
    items.forEach { m ->
      arr.put(
        JSONObject()
          .put("param", m.paramName)
          .put("nominal", m.nominal)
          .put("minTol", m.minTol)
          .put("maxTol", m.maxTol)
          .put("actual", m.actual)
      )
    }
    return arr.toString()
  }

  fun decodeMeasurements(json: String): List<MeasurementItem> {
    if (json.isBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(json)
        buildList {
          for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            add(
              MeasurementItem(
                paramName = o.optString("param", "Параметр"),
                nominal = o.optDouble("nominal", 0.0),
                minTol = o.optDouble("minTol", -0.05),
                maxTol = o.optDouble("maxTol", 0.05),
                actual = o.optDouble("actual", 0.0),
              )
            )
          }
        }
      }
      .getOrDefault(emptyList())
  }

  /**
   * Evaluates elapsed time since the last OTK inspection for every currently RUNNING machine:
   * - < 1 hour (0..3599 s): OK (green)
   * - 1–2 hours (3600..7200 s): WARNING (amber)
   * - > 2 hours (> 7200 s) or never checked: OVERDUE (red)
   * Results are sorted most urgent first (never checked → longest overdue → warning → ok).
   */
  fun evaluateRunningMachinesOtk(
    machines: List<com.example.data.MachineEntity>,
    inspections: List<com.example.data.QualityInspectionEntity>,
    nowMillis: Long,
  ): List<RunningMachineOtkStatus> {
    val latestByMachine =
      inspections
        .groupBy { it.machineId }
        .mapValues { (_, list) -> list.maxOfOrNull { it.createdAt } }
    return machines
      .filter { it.statusEnum == com.example.data.MachineStatus.RUNNING }
      .map { m ->
        val lastAt = latestByMachine[m.id]
        val elapsedSec =
          if (lastAt == null) null
          else ((nowMillis - lastAt) / 1000L).coerceAtLeast(0L)
        val level =
          when {
            elapsedSec == null -> OtkTimerLevel.OVERDUE
            elapsedSec < 3_600L -> OtkTimerLevel.OK
            elapsedSec <= 7_200L -> OtkTimerLevel.WARNING
            else -> OtkTimerLevel.OVERDUE
          }
        RunningMachineOtkStatus(
          machine = m,
          lastInspectionAtMillis = lastAt,
          elapsedSinceCheckSec = elapsedSec,
          level = level,
        )
      }
      .sortedWith(
        compareBy<RunningMachineOtkStatus>(
          {
            when (it.level) {
              OtkTimerLevel.OVERDUE -> 0
              OtkTimerLevel.WARNING -> 1
              OtkTimerLevel.OK -> 2
            }
          },
          { if (it.elapsedSinceCheckSec == null) 0 else 1 },
          { -(it.elapsedSinceCheckSec ?: Long.MAX_VALUE) },
          { it.machine.code },
        )
      )
  }
}

enum class OtkTimerLevel {
  OK,
  WARNING,
  OVERDUE,
}

data class RunningMachineOtkStatus(
  val machine: com.example.data.MachineEntity,
  val lastInspectionAtMillis: Long?,
  val elapsedSinceCheckSec: Long?,
  val level: OtkTimerLevel,
)
