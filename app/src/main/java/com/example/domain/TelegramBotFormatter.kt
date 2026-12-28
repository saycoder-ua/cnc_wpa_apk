package com.example.domain

import com.example.data.AppLanguage
import com.example.data.DowntimeCatalog
import com.example.data.InventoryItemEntity
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.SosAlertEntity
import com.example.data.SosStatus
import com.example.data.labelFor
import com.example.data.localizedLabel
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

sealed interface TelegramBotCommand {
  data object Help : TelegramBotCommand
  data object Status : TelegramBotCommand
  data object Machines : TelegramBotCommand
  data object Sos : TelegramBotCommand
  data object Stock : TelegramBotCommand
  data object ToolWear : TelegramBotCommand
  data object Report : TelegramBotCommand
  data class StartMachine(val code: String) : TelegramBotCommand
  data class PauseMachine(val code: String, val reasonNote: String) : TelegramBotCommand
  data object PauseAll : TelegramBotCommand
  data class AcceptSos(val idPrefix: String) : TelegramBotCommand
  data class Unknown(val raw: String) : TelegramBotCommand
}

/**
 * Rich HTML Telegram message formatter and bot command parser.
 * Escapes all dynamic text for Telegram HTML mode so user inputs cannot break formatting.
 */
object TelegramBotFormatter {
  fun escapeHtml(raw: String): String =
    raw
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")

  fun progressBar(fraction: Float, width: Int = 8): String {
    val clamped = fraction.coerceIn(0f, 1f)
    val filled = (clamped * width).roundToInt().coerceIn(0, width)
    return "▓".repeat(filled) + "░".repeat(width - filled)
  }

  fun parseCommand(rawText: String): TelegramBotCommand {
    val trimmed = rawText.trim()
    val lowered = trimmed.lowercase()
    return when {
      lowered.startsWith("/start_machine") || lowered.startsWith("/run") -> {
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        TelegramBotCommand.StartMachine(parts.getOrNull(1)?.trim().orEmpty())
      }
      lowered.startsWith("/pause_all") || lowered.contains("стоп усе") || lowered.contains("стоп все") -> {
        TelegramBotCommand.PauseAll
      }
      lowered.startsWith("/pause") || lowered.startsWith("/stop") -> {
        val parts = trimmed.split(Regex("\\s+"), limit = 3)
        TelegramBotCommand.PauseMachine(
          code = parts.getOrNull(1)?.trim().orEmpty(),
          reasonNote = parts.getOrNull(2)?.trim().orEmpty(),
        )
      }
      lowered.startsWith("/accept_sos") || lowered.startsWith("/accept") -> {
        val parts = trimmed.split(Regex("\\s+"), limit = 2)
        TelegramBotCommand.AcceptSos(parts.getOrNull(1)?.trim().orEmpty())
      }
      lowered.startsWith("/status") || lowered.contains("статус") -> TelegramBotCommand.Status
      lowered.startsWith("/machines") || lowered.contains("верстати") || lowered.contains("станки") -> TelegramBotCommand.Machines
      lowered.startsWith("/sos") -> TelegramBotCommand.Sos
      lowered.startsWith("/stock") || lowered.startsWith("/sklad") || lowered.contains("склад") -> TelegramBotCommand.Stock
      lowered.startsWith("/tool") || lowered.contains("інструмент") || lowered.contains("инструмент") -> TelegramBotCommand.ToolWear
      lowered.startsWith("/report") || lowered.contains("звіт") || lowered.contains("отчёт") || lowered.contains("отчет") -> TelegramBotCommand.Report
      lowered.startsWith("/start") || lowered.startsWith("/help") || lowered.startsWith("/menu") || lowered.contains("меню") -> TelegramBotCommand.Help
      else -> TelegramBotCommand.Unknown(trimmed)
    }
  }

  fun botCommandsList(lang: AppLanguage): List<Pair<String, String>> =
    if (lang == AppLanguage.UK) {
      listOf(
        "status" to "Живий статус цеху",
        "machines" to "Деталі по всіх верстатах",
        "sos" to "Активні виклики SOS",
        "stock" to "Критичні залишки складу",
        "tool" to "Прогноз зносу інструменту",
        "report" to "Детальний звіт зміни",
        "start_machine" to "Запуск верстата: /start_machine ЧПУ-01",
        "pause" to "Пауза верстата: /pause ЧПУ-01",
        "pause_all" to "Пауза всіх працюючих верстатів",
        "accept_sos" to "Прийняти SOS: /accept_sos <id>",
        "help" to "Меню команд",
      )
    } else {
      listOf(
        "status" to "Живой статус цеха",
        "machines" to "Детали по всем станкам",
        "sos" to "Активные вызовы SOS",
        "stock" to "Критические остатки склада",
        "tool" to "Прогноз износа инструмента",
        "report" to "Подробный отчёт смены",
        "start_machine" to "Запуск станка: /start_machine ЧПУ-01",
        "pause" to "Пауза станка: /pause ЧПУ-01",
        "pause_all" to "Пауза всех работающих станков",
        "accept_sos" to "Принять SOS: /accept_sos <id>",
        "help" to "Меню команд",
      )
    }

  fun replyKeyboard(lang: AppLanguage): JSONObject {
    val rows =
      if (lang == AppLanguage.UK) {
        listOf(
          listOf("📊 Статус", "🏭 Верстати"),
          listOf("🆘 SOS", "📦 Склад"),
          listOf("🛠 Інструмент", "📋 Звіт"),
          listOf("⏸ Стоп усе", "❓ Меню"),
        )
      } else {
        listOf(
          listOf("📊 Статус", "🏭 Станки"),
          listOf("🆘 SOS", "📦 Склад"),
          listOf("🛠 Инструмент", "📋 Отчёт"),
          listOf("⏸ Стоп все", "❓ Меню"),
        )
      }
    val kb = JSONArray()
    rows.forEach { row ->
      val r = JSONArray()
      row.forEach { label -> r.put(JSONObject().put("text", label)) }
      kb.put(r)
    }
    return JSONObject()
      .put("keyboard", kb)
      .put("resize_keyboard", true)
      .put("is_persistent", true)
  }

  fun formatHelpMenu(workshopName: String, lang: AppLanguage): String {
    val name = escapeHtml(workshopName)
    return if (lang == AppLanguage.UK) {
      buildString {
        appendLine("🤖 <b>CNC Plus WPA · $name</b>")
        appendLine("──────────────────")
        appendLine("<b>Моніторинг:</b>")
        appendLine("• /status — зведена панель цеху")
        appendLine("• /machines — картки всіх верстатів")
        appendLine("• /sos — відкриті виклики SOS")
        appendLine("• /stock — критичні позиції складу")
        appendLine("• /tool — прогноз зносу інструменту")
        appendLine("• /report — повний звіт зміни")
        appendLine()
        appendLine("<b>Керування (лише адмін ID):</b>")
        appendLine("• /start_machine <code>ЧПУ-01</code> — запуск")
        appendLine("• /pause <code>ЧПУ-01 причина</code> — пауза")
        appendLine("• /pause_all — зупинити всі працюючі")
        appendLine("• /accept_sos <code>id</code> — прийняти SOS")
      }
    } else {
      buildString {
        appendLine("🤖 <b>CNC Plus WPA · $name</b>")
        appendLine("──────────────────")
        appendLine("<b>Мониторинг:</b>")
        appendLine("• /status — сводная панель цеха")
        appendLine("• /machines — карточки всех станков")
        appendLine("• /sos — открытые вызовы SOS")
        appendLine("• /stock — критические позиции склада")
        appendLine("• /tool — прогноз износа инструмента")
        appendLine("• /report — полный отчёт смены")
        appendLine()
        appendLine("<b>Управление (только админ ID):</b>")
        appendLine("• /start_machine <code>ЧПУ-01</code> — запуск")
        appendLine("• /pause <code>ЧПУ-01 причина</code> — пауза")
        appendLine("• /pause_all — остановить все работающие")
        appendLine("• /accept_sos <code>id</code> — принять SOS")
      }
    }
  }

  fun formatStatusDashboard(
    workshopName: String,
    machines: List<MachineEntity>,
    sosAlerts: List<SosAlertEntity>,
    inventoryItems: List<InventoryItemEntity>,
    nowMillis: Long,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    val running = machines.count { it.statusEnum == MachineStatus.RUNNING }
    val setup = machines.count { it.statusEnum == MachineStatus.SETUP }
    val paused = machines.count { it.statusEnum == MachineStatus.PAUSED }
    val alarm = machines.count { it.statusEnum == MachineStatus.ALARM }
    val idle = machines.count { it.statusEnum == MachineStatus.IDLE }
    val targetTotal = machines.sumOf { it.targetQty }.coerceAtLeast(1)
    val doneTotal = machines.sumOf { it.completedQty }
    val scrapTotal = machines.sumOf { it.scrapQty }
    val planPct = (doneTotal.toFloat() / targetTotal.toFloat()).coerceIn(0f, 1f)
    val openSos = sosAlerts.count { it.statusEnum == SosStatus.OPEN }
    val lowStock = inventoryItems.count { it.isLowStock }

    return buildString {
      appendLine("📡 <b>${escapeHtml(workshopName)}</b>")
      appendLine("🕒 <i>${FormatUtils.formatDateTime(nowMillis)}</i>")
      appendLine("──────────────────")
      appendLine("🟢 ${if (uk) "У роботі" else "В работе"}: <b>$running</b>  🔵 ${if (uk) "Наладка" else "Наладка"}: <b>$setup</b>")
      appendLine("🟡 ${if (uk) "Пауза" else "Пауза"}: <b>$paused</b>  🔴 ${if (uk) "Аварія" else "Авария"}: <b>$alarm</b>  ⚪ ${if (uk) "Вільні" else "Ожидание"}: <b>$idle</b>")
      appendLine()
      appendLine("${if (uk) "План зміни" else "План смены"}: <code>${progressBar(planPct)}</code> <b>${(planPct * 100).roundToInt()}%</b>")
      appendLine("📦 ${if (uk) "Готово" else "Готово"}: <b>$doneTotal</b> / $targetTotal ${if (uk) "шт" else "шт"}  ⚠️ ${if (uk) "Брак" else "Брак"}: <b>$scrapTotal</b>")
      appendLine("🆘 ${if (uk) "Відкриті SOS" else "Открытые SOS"}: <b>$openSos</b>  📉 ${if (uk) "Низький склад" else "Низкий склад"}: <b>$lowStock</b>")
    }
  }

  fun formatMachinesList(
    machines: List<MachineEntity>,
    nowMillis: Long,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    if (machines.isEmpty()) return if (uk) "Верстати відсутні." else "Станки отсутствуют."
    return buildString {
      appendLine("🏭 <b>${if (uk) "Статус верстатів" else "Статус станков"} (${machines.size})</b>")
      appendLine("──────────────────")
      machines.forEach { m ->
        val dot =
          when (m.statusEnum) {
            MachineStatus.RUNNING -> "🟢"
            MachineStatus.SETUP -> "🔵"
            MachineStatus.PAUSED -> "🟡"
            MachineStatus.ALARM -> "🔴"
            MachineStatus.IDLE -> "⚪"
          }
        val pct = (m.orderProgressFraction * 100).roundToInt()
        val runStr = FormatUtils.formatDurationHms(m.currentElapsedRunMillis(nowMillis))
        appendLine("$dot <b>${escapeHtml(m.code)}</b> · ${escapeHtml(m.workshop)}")
        appendLine("   ${m.statusEnum.localizedLabel(lang)} | <code>${progressBar(m.orderProgressFraction, 6)}</code> $pct% (${m.completedQty}/${m.targetQty})")
        val extras = mutableListOf<String>()
        extras += "⏱ $runStr"
        if (m.scrapQty > 0) extras += "⚠️ ${if (uk) "брак" else "брак"} ${m.scrapQty}"
        if (m.barStockEnabled) extras += "📏 ${m.barPartsRemaining} ${if (uk) "дет." else "дет."}"
        if (m.currentDowntimeReasonCode != null && m.statusEnum != MachineStatus.RUNNING) {
          extras += escapeHtml(DowntimeCatalog.labelFor(m.currentDowntimeReasonCode, lang))
        }
        appendLine("   <i>${extras.joinToString(" · ")}</i>")
      }
    }
  }

  fun formatSosList(sosAlerts: List<SosAlertEntity>, nowMillis: Long, lang: AppLanguage): String {
    val uk = lang == AppLanguage.UK
    val active = sosAlerts.filter { it.statusEnum != SosStatus.RESOLVED }
    if (active.isEmpty()) {
      return "✅ <b>${if (uk) "Активних викликів SOS немає!" else "Активных вызовов SOS нет!"}</b>"
    }
    return buildString {
      appendLine("🆘 <b>${if (uk) "Активні SOS" else "Активные SOS"} (${active.size})</b>")
      appendLine("──────────────────")
      active.take(10).forEach { a ->
        val waitSec = ((a.acceptedAt ?: nowMillis) - a.createdAt).coerceAtLeast(0L) / 1000L
        val shortId = a.id.takeLast(6)
        val badge = if (a.statusEnum == SosStatus.OPEN) "🔴 OPEN" else "🟡 ACCEPTED"
        appendLine("$badge · <b>${escapeHtml(a.machineName)}</b> [<code>$shortId</code>]")
        appendLine("   ${a.categoryEnum.localizedLabel(lang)} · ${escapeHtml(a.requestedByName)} · ⏱ ${FormatUtils.formatDurationShortSec(waitSec, lang)}")
        if (a.message.isNotBlank()) appendLine("   <i>${escapeHtml(a.message)}</i>")
        if (a.statusEnum == SosStatus.OPEN) {
          appendLine("   → /accept_sos $shortId")
        }
      }
    }
  }

  fun formatLowStockReport(items: List<InventoryItemEntity>, lang: AppLanguage): String {
    val uk = lang == AppLanguage.UK
    val low = items.filter { it.isLowStock }
    if (low.isEmpty()) {
      return "✅ <b>${if (uk) "Усі позиції складу вище мінімуму." else "Все позиции склада выше минимума."}</b>"
    }
    return buildString {
      appendLine("📦 <b>${if (uk) "Критичні залишки складу" else "Критические остатки склада"} (${low.size})</b>")
      appendLine("──────────────────")
      low.take(15).forEach { item ->
        val tag = if (item.isEmpty) "🔴" else "🟡"
        appendLine(
          "$tag <b>${escapeHtml(item.name)}</b> [<code>${escapeHtml(item.sku.ifBlank { item.id.takeLast(6) })}</code>]"
        )
        appendLine(
          "   ${InventoryCalculator.formatQty(item.quantity)} / ${InventoryCalculator.formatQty(item.minQuantity)} ${escapeHtml(item.unit)}" +
            (if (item.location.isNotBlank()) " · 📍 ${escapeHtml(item.location)}" else "")
        )
      }
    }
  }

  fun formatToolWearReport(
    forecasts: List<ToolWearForecastItem>,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    if (forecasts.isEmpty()) {
      return if (uk) "Немає даних для прогнозу зносу інструменту."
      else "Нет данных для прогноза износа инструмента."
    }
    return buildString {
      appendLine("🛠 <b>${if (uk) "Прогноз зносу інструменту" else "Прогноз износа инструмента"}</b>")
      appendLine("──────────────────")
      forecasts.take(10).forEach { f ->
        val icon =
          when (f.level) {
            ToolWearLevel.CRITICAL -> "🔴"
            ToolWearLevel.SOON -> "🟡"
            ToolWearLevel.OK -> "🟢"
          }
        val pctInt = f.wearPct.roundToInt()
        val eta =
          if (f.estimatedReplaceInHours <= 0.05) {
            if (uk) "ЗАМІНИТИ ЗАРАЗ" else "ЗАМЕНИТЬ СЕЙЧАС"
          } else {
            val formatted = "%.1f".format(f.estimatedReplaceInHours)
            if (uk) "~$formatted год" else "~$formatted ч"
          }
        appendLine("$icon <b>${escapeHtml(f.machineCode)}</b> · ${escapeHtml(f.itemName)}")
        appendLine("   <code>${progressBar((f.wearPct / 100.0).toFloat(), 7)}</code> <b>$pctInt%</b> | $eta")
        appendLine("   <i>${f.partsUsed}/${f.partsLimit} ${if (uk) "дет." else "дет."} · ${"%.1f".format(f.hoursUsed)}/${"%.1f".format(f.hoursLimit)} ${if (uk) "год" else "ч"}</i>")
      }
    }
  }

  fun formatShiftReport(
    workshopName: String,
    machines: List<MachineEntity>,
    sosAlerts: List<SosAlertEntity>,
    inventoryItems: List<InventoryItemEntity>,
    forecasts: List<ToolWearForecastItem>,
    nowMillis: Long,
    lang: AppLanguage,
  ): String {
    return buildString {
      appendLine(formatStatusDashboard(workshopName, machines, sosAlerts, inventoryItems, nowMillis, lang))
      appendLine()
      appendLine(formatMachinesList(machines, nowMillis, lang))
      val criticalTools = forecasts.filter { it.level != ToolWearLevel.OK }
      if (criticalTools.isNotEmpty()) {
        appendLine()
        appendLine(formatToolWearReport(criticalTools.take(5), lang))
      }
      val low = inventoryItems.filter { it.isLowStock }
      if (low.isNotEmpty()) {
        appendLine()
        appendLine(formatLowStockReport(low.take(5), lang))
      }
    }
  }
}
