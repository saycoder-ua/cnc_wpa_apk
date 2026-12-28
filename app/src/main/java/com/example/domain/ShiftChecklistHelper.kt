package com.example.domain

import com.example.data.AppLanguage

enum class CheckItemResult(val code: String) {
  OK("OK"),
  WARN("WARN"),
  FAIL("FAIL");

  fun label(lang: AppLanguage): String =
    when (this) {
      OK -> if (lang == AppLanguage.UK) "Норма" else "Норма"
      WARN -> if (lang == AppLanguage.UK) "Увага" else "Внимание"
      FAIL -> if (lang == AppLanguage.UK) "Брак/збій" else "Сбой"
    }
}

data class ShiftCheckTemplateItem(
  val key: String,
  val titleUk: String,
  val titleRu: String,
) {
  fun title(lang: AppLanguage): String = if (lang == AppLanguage.UK) titleUk else titleRu
}

/**
 * Pure-Kotlin helper for pre-shift CNC machine acceptance checklists.
 */
object ShiftChecklistHelper {
  val items: List<ShiftCheckTemplateItem> =
    listOf(
      ShiftCheckTemplateItem(
        key = "coolant",
        titleUk = "Рівень і стан СОЖ",
        titleRu = "Уровень и состояние СОЖ",
      ),
      ShiftCheckTemplateItem(
        key = "lubrication",
        titleUk = "Мастило напрямних і ШВП",
        titleRu = "Смазка направляющих и ШВП",
      ),
      ShiftCheckTemplateItem(
        key = "pressure",
        titleUk = "Тиск повітря та гідравліки",
        titleRu = "Давление воздуха и гидравлики",
      ),
      ShiftCheckTemplateItem(
        key = "chuck",
        titleUk = "Затиск патрона / оснастки",
        titleRu = "Зажим патрона / оснастки",
      ),
      ShiftCheckTemplateItem(
        key = "safety_guards",
        titleUk = "Огородження і чистота робочої зони",
        titleRu = "Ограждения и чистота рабочей зоны",
      ),
      ShiftCheckTemplateItem(
        key = "estop",
        titleUk = "Справність аварійної кнопки E-Stop",
        titleRu = "Исправность аварийной кнопки E-Stop",
      ),
    )

  fun defaultResults(): Map<String, CheckItemResult> = items.associate { it.key to CheckItemResult.OK }

  fun computeOverallStatus(results: Map<String, CheckItemResult>): String =
    when {
      results.values.any { it == CheckItemResult.FAIL } -> "FAILED"
      results.values.any { it == CheckItemResult.WARN } -> "WARNING"
      else -> "PASSED"
    }

  fun overallLabel(status: String, lang: AppLanguage): String =
    when (status) {
      "FAILED" -> if (lang == AppLanguage.UK) "Не пройдено" else "Не пройден"
      "WARNING" -> if (lang == AppLanguage.UK) "Із зауваженнями" else "С замечаниями"
      else -> if (lang == AppLanguage.UK) "Прийнято" else "Принят"
    }

  fun encodeChecks(results: Map<String, CheckItemResult>): String {
    return items.joinToString(prefix = "{", postfix = "}", separator = ",") { item ->
      val value = results[item.key]?.code ?: CheckItemResult.OK.code
      "\"${item.key}\":\"$value\""
    }
  }

  fun decodeChecks(raw: String): Map<String, CheckItemResult> {
    val result = defaultResults().toMutableMap()
    val cleaned = raw.trim().removePrefix("{").removeSuffix("}")
    if (cleaned.isBlank()) return result
    cleaned.split(",").forEach { pair ->
      val parts = pair.split(":")
      if (parts.size == 2) {
        val k = parts[0].trim().trim('"')
        val v = parts[1].trim().trim('"')
        if (result.containsKey(k)) {
          result[k] = CheckItemResult.entries.firstOrNull { it.code == v } ?: CheckItemResult.OK
        }
      }
    }
    return result
  }
}
