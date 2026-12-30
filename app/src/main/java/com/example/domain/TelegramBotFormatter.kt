package com.example.domain

import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.DowntimeCatalog
import com.example.data.InventoryItemEntity
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.QualityInspectionEntity
import com.example.data.ShiftHandoverEntity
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
  data object Control : TelegramBotCommand
  data object Sos : TelegramBotCommand
  data object Stock : TelegramBotCommand
  data object Otk : TelegramBotCommand
  data object ToolWear : TelegramBotCommand
  data object Report : TelegramBotCommand
  data object Digest : TelegramBotCommand
  data object Kpi : TelegramBotCommand
  data class MachineInfo(val id: String) : TelegramBotCommand
  data class StartMachine(val code: String) : TelegramBotCommand
  data class PauseMachine(val code: String, val reasonNote: String) : TelegramBotCommand
  data class StartMachineById(val id: String) : TelegramBotCommand
  data class PauseMachineById(val id: String) : TelegramBotCommand
  data object PauseAll : TelegramBotCommand
  data object PauseAllAsk : TelegramBotCommand
  data object PauseAllConfirm : TelegramBotCommand
  data class AcceptSos(val idPrefix: String) : TelegramBotCommand
  data class AcceptSosById(val idPrefix: String) : TelegramBotCommand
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
      lowered.startsWith("/kpi") || lowered.contains("кпи") || lowered.contains("kpi") -> TelegramBotCommand.Kpi
      lowered.startsWith("/otk") || lowered.startsWith("/qc") || lowered.contains("отк") -> TelegramBotCommand.Otk
      lowered.startsWith("/control") || lowered.contains("керування") || lowered.contains("управление") -> TelegramBotCommand.Control
      lowered.startsWith("/status") || lowered.contains("статус") -> TelegramBotCommand.Status
      lowered.startsWith("/machines") || lowered.contains("верстати") || lowered.contains("станки") -> TelegramBotCommand.Machines
      lowered.startsWith("/sos") -> TelegramBotCommand.Sos
      lowered.startsWith("/stock") || lowered.startsWith("/sklad") || lowered.contains("склад") -> TelegramBotCommand.Stock
      lowered.startsWith("/tool") || lowered.contains("інструмент") || lowered.contains("инструмент") -> TelegramBotCommand.ToolWear
      lowered.startsWith("/digest") || lowered.contains("сводка") || lowered.contains("зведення") -> TelegramBotCommand.Digest
      lowered.startsWith("/report") || lowered.contains("звіт") || lowered.contains("отчёт") || lowered.contains("отчет") -> TelegramBotCommand.Report
      lowered.startsWith("/start") || lowered.startsWith("/help") || lowered.startsWith("/menu") || lowered.contains("меню") -> TelegramBotCommand.Help
      else -> TelegramBotCommand.Unknown(trimmed)
    }
  }

  fun parseCallbackData(rawData: String): TelegramBotCommand {
    val data = rawData.trim()
    return when {
      data == "nav:help" -> TelegramBotCommand.Help
      data == "nav:status" -> TelegramBotCommand.Status
      data == "nav:machines" -> TelegramBotCommand.Machines
      data == "nav:control" -> TelegramBotCommand.Control
      data == "nav:sos" -> TelegramBotCommand.Sos
      data == "nav:stock" -> TelegramBotCommand.Stock
      data == "nav:otk" -> TelegramBotCommand.Otk
      data == "nav:tool" -> TelegramBotCommand.ToolWear
      data == "nav:report" -> TelegramBotCommand.Report
      data == "nav:kpi" -> TelegramBotCommand.Kpi
      data == "ctrl:pause_all_ask" -> TelegramBotCommand.PauseAllAsk
      data == "ctrl:pause_all_confirm" -> TelegramBotCommand.PauseAllConfirm
      data.startsWith("ctrl:start:") -> TelegramBotCommand.StartMachineById(data.removePrefix("ctrl:start:"))
      data.startsWith("ctrl:pause:") -> TelegramBotCommand.PauseMachineById(data.removePrefix("ctrl:pause:"))
      data.startsWith("ctrl:info:") -> TelegramBotCommand.MachineInfo(data.removePrefix("ctrl:info:"))
      data.startsWith("ctrl:accept_sos:") -> TelegramBotCommand.AcceptSosById(data.removePrefix("ctrl:accept_sos:"))
      else -> TelegramBotCommand.Unknown(data)
    }
  }

  fun botCommandsList(lang: AppLanguage): List<Pair<String, String>> =
    if (lang == AppLanguage.UK) {
      listOf(
        "status" to "Живий статус цеху",
        "control" to "Кнопки керування верстатами",
        "machines" to "Деталі по всіх верстатах",
        "otk" to "Звіт ОТК, замірів та браку",
        "sos" to "Активні виклики SOS",
        "stock" to "Критичні залишки складу",
        "tool" to "Прогноз зносу інструменту",
        "kpi" to "Зведені KPI та звіт здачі змін",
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
        "control" to "Кнопки управления станками",
        "machines" to "Детали по всем станкам",
        "otk" to "Отчёт ОТК, замеров и брака",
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
          listOf("🎛 Керування", "📋 Звіт"),
          listOf("🆘 SOS", "🔬 ОТК"),
          listOf("📦 Склад", "🛠 Інструмент"),
        )
      } else {
        listOf(
          listOf("📊 Статус", "🏭 Станки"),
          listOf("🎛 Управление", "📋 Отчёт"),
          listOf("🆘 SOS", "🔬 ОТК"),
          listOf("📦 Склад", "🛠 Инструмент"),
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

  private fun inlineBtn(text: String, callbackData: String): JSONObject =
    JSONObject().put("text", text).put("callback_data", callbackData)

  fun quickNavInlineKeyboard(lang: AppLanguage): JSONObject {
    val uk = lang == AppLanguage.UK
    val rows =
      listOf(
        listOf(
          inlineBtn("📊 ${if (uk) "Статус" else "Статус"}", "nav:status"),
          inlineBtn("🏭 ${if (uk) "Верстати" else "Станки"}", "nav:machines"),
          inlineBtn("📋 ${if (uk) "Звіт" else "Отчёт"}", "nav:report"),
        ),
        listOf(
          inlineBtn("🆘 SOS", "nav:sos"),
          inlineBtn("🔬 ОТК", "nav:otk"),
          inlineBtn("📦 ${if (uk) "Склад" else "Склад"}", "nav:stock"),
        ),
        listOf(
          inlineBtn("🛠 ${if (uk) "Інструмент" else "Инструмент"}", "nav:tool"),
          inlineBtn("🎛 ${if (uk) "Керування" else "Управление"}", "nav:control"),
          inlineBtn("📈 KPI", "nav:kpi"),
        ),
      )
    val kb = JSONArray()
    rows.forEach { row ->
      val r = JSONArray()
      row.forEach { r.put(it) }
      kb.put(r)
    }
    return JSONObject().put("inline_keyboard", kb)
  }

  fun controlPanelInlineKeyboard(
    machines: List<MachineEntity>,
    sosAlerts: List<SosAlertEntity>,
    confirmPauseAll: Boolean,
    lang: AppLanguage,
  ): JSONObject {
    val uk = lang == AppLanguage.UK
    val kb = JSONArray()
    machines.take(10).forEach { m ->
      val isRunning = m.statusEnum == MachineStatus.RUNNING
      val actionBtn =
        if (isRunning) {
          inlineBtn("⏸ ${if (uk) "Пауза" else "Пауза"} ${m.code}", "ctrl:pause:${m.id}")
        } else {
          inlineBtn("▶ ${if (uk) "Старт" else "Старт"} ${m.code}", "ctrl:start:${m.id}")
        }
      val infoBtn = inlineBtn("📊 ${m.completedQty}/${m.targetQty}", "ctrl:info:${m.id}")
      kb.put(JSONArray().put(actionBtn).put(infoBtn))
    }

    val openSos = sosAlerts.filter { it.statusEnum == SosStatus.OPEN }
    openSos.take(3).forEach { sos ->
      val shortId = sos.id.takeLast(6)
      kb.put(
        JSONArray().put(
          inlineBtn(
            "✅ ${if (uk) "Прийняти SOS" else "Принять SOS"} · ${sos.machineName}",
            "ctrl:accept_sos:$shortId",
          )
        )
      )
    }

    if (confirmPauseAll) {
      kb.put(
        JSONArray()
          .put(inlineBtn("✅ ${if (uk) "Підтвердити Стоп усе" else "Подтвердить Стоп все"}", "ctrl:pause_all_confirm"))
          .put(inlineBtn("❌ ${if (uk) "Скасувати" else "Отмена"}", "nav:control"))
      )
    } else if (machines.any { it.statusEnum == MachineStatus.RUNNING }) {
      kb.put(
        JSONArray()
          .put(inlineBtn("⏸ ${if (uk) "Стоп усе" else "Стоп все"}", "ctrl:pause_all_ask"))
          .put(inlineBtn("🔄 ${if (uk) "Оновити" else "Обновить"}", "nav:control"))
      )
    } else {
      kb.put(JSONArray().put(inlineBtn("🔄 ${if (uk) "Оновити" else "Обновить"}", "nav:control")))
    }

    kb.put(
      JSONArray()
        .put(inlineBtn("📊 ${if (uk) "Статус" else "Статус"}", "nav:status"))
        .put(inlineBtn("📋 ${if (uk) "Звіт" else "Отчёт"}", "nav:report"))
        .put(inlineBtn("🔬 ОТК", "nav:otk"))
    )
    return JSONObject().put("inline_keyboard", kb)
  }

  fun sosInlineKeyboard(sosAlerts: List<SosAlertEntity>, lang: AppLanguage): JSONObject {
    val uk = lang == AppLanguage.UK
    val kb = JSONArray()
    sosAlerts
      .filter { it.statusEnum == SosStatus.OPEN }
      .take(5)
      .forEach { sos ->
        val shortId = sos.id.takeLast(6)
        kb.put(
          JSONArray().put(
            inlineBtn(
              "✅ ${if (uk) "Прийняти SOS" else "Принять SOS"} · ${sos.machineName}",
              "ctrl:accept_sos:$shortId",
            )
          )
        )
      }
    kb.put(
      JSONArray()
        .put(inlineBtn("🔄 ${if (uk) "Оновити SOS" else "Обновить SOS"}", "nav:sos"))
        .put(inlineBtn("🎛 ${if (uk) "Керування" else "Управление"}", "nav:control"))
        .put(inlineBtn("📊 ${if (uk) "Статус" else "Статус"}", "nav:status"))
    )
    return JSONObject().put("inline_keyboard", kb)
  }

  fun formatHelpMenu(workshopName: String, lang: AppLanguage): String {
    val name = escapeHtml(workshopName)
    return if (lang == AppLanguage.UK) {
      buildString {
        appendLine("🤖 <b>CNC Plus WPA · $name</b>")
        appendLine("──────────────────")
        appendLine("<b>Моніторинг та звіти:</b>")
        appendLine("• /status — зведена панель цеху")
        appendLine("• /machines — картки всіх верстатів")
        appendLine("• /otk — замери ОТК та брак")
        appendLine("• /sos — відкриті виклики SOS")
        appendLine("• /stock — критичні позиції складу")
        appendLine("• /tool — прогноз зносу інструменту")
        appendLine("• /report — повний звіт зміни")
        appendLine()
        appendLine("<b>Двостороннє керування (лише адмін ID):</b>")
        appendLine("• /control — інтерактивні кнопки ▶/⏸ верстатів")
        appendLine("• /start_machine <code>ЧПУ-01</code> — запуск")
        appendLine("• /pause <code>ЧПУ-01 причина</code> — пауза")
        appendLine("• /pause_all — зупинити всі працюючі")
        appendLine("• /accept_sos <code>id</code> — прийняти SOS")
      }
    } else {
      buildString {
        appendLine("🤖 <b>CNC Plus WPA · $name</b>")
        appendLine("──────────────────")
        appendLine("<b>Мониторинг и отчёты:</b>")
        appendLine("• /status — сводная панель цеха")
        appendLine("• /machines — карточки всех станков")
        appendLine("• /otk — замеры ОТК и брак")
        appendLine("• /sos — открытые вызовы SOS")
        appendLine("• /stock — критические позиции склада")
        appendLine("• /tool — прогноз износа инструмента")
        appendLine("• /report — полный отчёт смены")
        appendLine()
        appendLine("<b>Двустороннее управление (только админ ID):</b>")
        appendLine("• /control — интерактивные кнопки ▶/⏸ станков")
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

  fun formatControlPanel(
    workshopName: String,
    machines: List<MachineEntity>,
    sosAlerts: List<SosAlertEntity>,
    nowMillis: Long,
    lang: AppLanguage,
    confirmPauseAll: Boolean = false,
  ): String {
    val uk = lang == AppLanguage.UK
    val running = machines.count { it.statusEnum == MachineStatus.RUNNING }
    val openSos = sosAlerts.count { it.statusEnum == SosStatus.OPEN }
    return buildString {
      appendLine("🎛 <b>${if (uk) "Пульт керування" else "Пульт управления"} · ${escapeHtml(workshopName)}</b>")
      appendLine("🕒 <i>${FormatUtils.formatDateTime(nowMillis)}</i>")
      appendLine("──────────────────")
      appendLine(
        "🟢 ${if (uk) "Працює" else "Работает"}: <b>$running/${machines.size}</b>  🆘 SOS: <b>$openSos</b>"
      )
      if (confirmPauseAll) {
        appendLine()
        appendLine("⚠️ <b>${if (uk) "Підтвердіть зупинку ВСІХ працюючих верстатів!" else "Подтвердите остановку ВСЕХ работающих станков!"}</b>")
      } else {
        appendLine(
          if (uk) "Натисніть кнопку верстата нижче для ▶ запуску або ⏸ паузи:"
          else "Нажмите кнопку станка ниже для ▶ запуска или ⏸ паузы:"
        )
      }
    }
  }

  fun formatOtkReport(
    inspections: List<QualityInspectionEntity>,
    defects: List<DefectRecordEntity>,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    val pass = inspections.count { it.verdict == "PASS" }
    val warn = inspections.count { it.verdict == "WARN" }
    val fail = inspections.count { it.verdict == "FAIL" }
    val passPct = if (inspections.isEmpty()) 100 else ((pass.toFloat() / inspections.size) * 100f).roundToInt()
    val totalDefectPcs = defects.sumOf { it.qty }
    return buildString {
      appendLine("🔬 <b>${if (uk) "Звіт ОТК та браку" else "Отчёт ОТК и брака"}</b>")
      appendLine("──────────────────")
      appendLine(
        "✅ ${if (uk) "Придатні" else "Годные"}: <b>$pass</b> ($passPct%)  ⚠️ ${if (uk) "На межі" else "На границе"}: <b>$warn</b>  🛑 ${if (uk) "Брак" else "Брак"}: <b>$fail</b>"
      )
      appendLine("📉 ${if (uk) "Зафіксовано браку" else "Зафиксировано брака"}: <b>$totalDefectPcs шт</b> (${defects.size})")
      if (inspections.isNotEmpty()) {
        appendLine()
        appendLine("<b>${if (uk) "Останні перевірки:" else "Последние проверки:"}</b>")
        inspections.take(5).forEach { q ->
          val icon = when (q.verdict) {
            "PASS" -> "✅"
            "WARN" -> "⚠️"
            else -> "🛑"
          }
          appendLine("$icon <b>${escapeHtml(q.machineCode)}</b> · ${escapeHtml(q.partCode)}${if (q.batchCode.isNotBlank()) " (${escapeHtml(q.batchCode)})" else ""}")
        }
      }
      if (defects.isNotEmpty()) {
        appendLine()
        appendLine("<b>${if (uk) "Останній брак:" else "Последний брак:"}</b>")
        defects.take(4).forEach { d ->
          val meta = listOfNotNull(d.operationName.takeIf { it.isNotBlank() }, d.toolRef.takeIf { it.isNotBlank() }).joinToString(" · ")
          appendLine("• <b>${escapeHtml(d.machineCode)}</b> (${d.qty} шт) — ${escapeHtml(d.reason)}${if (meta.isNotBlank()) " [<i>${escapeHtml(meta)}</i>]" else ""}")
        }
      }
    }
  }

  fun formatKpiSummary(
    workshopName: String,
    machines: List<MachineEntity>,
    sosAlerts: List<SosAlertEntity>,
    handovers: List<ShiftHandoverEntity>,
    nowMillis: Long,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    val targetTotal = machines.sumOf { it.targetQty }.coerceAtLeast(1)
    val doneTotal = machines.sumOf { it.completedQty }
    val scrapTotal = machines.sumOf { it.scrapQty }
    val planPct = (doneTotal.toFloat() / targetTotal.toFloat()).coerceIn(0f, 1f)
    val running = machines.count { it.statusEnum == MachineStatus.RUNNING }
    val openSos = sosAlerts.count { it.statusEnum == SosStatus.OPEN }
    val lastHandover = handovers.maxByOrNull { it.createdAt }

    return buildString {
      appendLine("📈 <b>${if (uk) "Зведені KPI цеху" else "Сводные KPI цеха"} · ${escapeHtml(workshopName)}</b>")
      appendLine("🕒 <i>${FormatUtils.formatDateTime(nowMillis)}</i>")
      appendLine("──────────────────")
      appendLine("🎯 ${if (uk) "Виконання плану" else "Выполнение плана"}: <code>${progressBar(planPct)}</code> <b>${(planPct * 100).roundToInt()}%</b>")
      appendLine("📦 ${if (uk) "Виготовлено" else "Произведено"}: <b>$doneTotal</b> / $targetTotal ${if (uk) "шт" else "шт"}  ⚠️ ${if (uk) "Брак" else "Брак"}: <b>$scrapTotal</b>")
      appendLine("🟢 ${if (uk) "Працюючих верстатів" else "Работающих станков"}: <b>$running / ${machines.size}</b>  🆘 SOS: <b>$openSos</b>")
      if (lastHandover != null) {
        appendLine()
        appendLine("📋 <b>${if (uk) "Остання здача зміни" else "Последняя сдача смены"} (${escapeHtml(lastHandover.shiftLabel)})</b>:")
        appendLine("• ${escapeHtml(lastHandover.handoverFromName)} → ${escapeHtml(lastHandover.handoverToName.ifBlank { "-" })}")
        appendLine("• ${if (uk) "Випуск" else "Выпуск"}: ${lastHandover.producedQty} шт · Брак: ${lastHandover.scrapQty} шт")
        if (lastHandover.note.isNotBlank()) appendLine("• <i>${escapeHtml(lastHandover.note)}</i>")
      }
    }
  }

  fun formatToolLifeAlert(
    item: ToolWearForecastItem,
    remainingLifePct: Double,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    val remPctText = "%.1f%%".format(remainingLifePct.coerceIn(0.0, 100.0))
    val lifeFraction = (remainingLifePct / 100.0).toFloat().coerceIn(0f, 1f)
    val eta =
      if (item.estimatedReplaceInHours <= 0.05) {
        if (uk) "ЗАМІНИТИ ЗАРАЗ" else "ЗАМЕНИТЬ СЕЙЧАС"
      } else {
        val formatted = "%.1f".format(item.estimatedReplaceInHours)
        if (uk) "~$formatted год" else "~$formatted ч"
      }
    return buildString {
      appendLine(
        "🔴 <b>${if (uk) "КРИТИЧНИЙ РЕСУРС ІНСТРУМЕНТУ (<10%)" else "КРИТИЧЕСКИЙ РЕСУРС ИНСТРУМЕНТА (<10%)"}</b>"
      )
      appendLine("──────────────────")
      appendLine("🏭 ${if (uk) "Верстат" else "Станок"}: <b>${escapeHtml(item.machineCode)}</b> (${escapeHtml(item.workshop)})")
      appendLine(
        "🛠 ${if (uk) "Інструмент" else "Инструмент"}: <b>${escapeHtml(item.itemName)}</b>" +
          (if (item.sku.isNotBlank()) " [<code>${escapeHtml(item.sku)}</code>]" else "")
      )
      appendLine(
        "📉 ${if (uk) "Залишок ресурсу" else "Остаток ресурса"}: <code>${progressBar(lifeFraction, 8)}</code> <b>$remPctText</b>"
      )
      appendLine(
        "📊 ${if (uk) "Наробіток" else "Наработка"}: ${item.partsUsed}/${item.partsLimit} дет. · ${"%.1f".format(item.hoursUsed)}/${"%.1f".format(item.hoursLimit)} ${if (uk) "год" else "ч"}"
      )
      appendLine("⏱ ${if (uk) "Прогноз заміни" else "Прогноз замены"}: <b>$eta</b> (${if (uk) "залишилось" else "осталось"} ${item.remainingParts} дет.)")
    }
  }

  fun formatMaintenanceAlert(
    ev: EvaluatedMaintenanceTask,
    lang: AppLanguage,
  ): String {
    val uk = lang == AppLanguage.UK
    val isOverdue = ev.status == MaintenanceStatus.OVERDUE
    val header =
      when {
        isOverdue && uk -> "🔴 <b>ПРОСТРОЧЕНО РЕГЛАМЕНТ ТО</b>"
        isOverdue -> "🔴 <b>ПРОСРОЧЕН РЕГЛАМЕНТ ТО</b>"
        uk -> "🟡 <b>НАБЛИЖАЄТЬСЯ ПЛАНОВЕ ТО</b>"
        else -> "🟡 <b>ПРИБЛИЖАЕТСЯ ПЛАНОВОЕ ТО</b>"
      }
    val deltaLabel =
      if (isOverdue) {
        val over = "%.1f".format(-ev.remainingHours)
        if (uk) "Прострочення: <b>+$over м/г</b>" else "Просрочка: <b>+$over м/ч</b>"
      } else {
        val rem = "%.1f".format(ev.remainingHours.coerceAtLeast(0.0))
        if (uk) "Залишилось: <b>$rem м/г</b>" else "Осталось: <b>$rem м/ч</b>"
      }
    return buildString {
      appendLine(header)
      appendLine("──────────────────")
      appendLine("🏭 ${if (uk) "Верстат" else "Станок"}: <b>${escapeHtml(ev.task.machineCode)}</b>")
      appendLine("🔧 ${if (uk) "Регламент" else "Регламент"}: <b>${escapeHtml(ev.task.title)}</b> (${escapeHtml(ev.task.category)})")
      appendLine(
        "⏱ ${if (uk) "Мотогодини" else "Моточасы"}: <b>${"%.1f".format(ev.currentMotoHours)}</b> / ${"%.1f".format(ev.nextDueMotoHours)} ${if (uk) "м/г" else "м/ч"}"
      )
      appendLine("📌 $deltaLabel")
      if (ev.task.notes.isNotBlank()) {
        appendLine("📝 <i>${escapeHtml(ev.task.notes)}</i>")
      }
    }
  }

  fun formatMachineDetail(
    machine: MachineEntity,
    operatorName: String,
    queuedOrdersCount: Int,
    openSosCount: Int,
    evaluatedMaint: List<EvaluatedMaintenanceTask>,
    nowMillis: Long,
    lang: AppLanguage,
    senderName: String = "",
  ): String {
    val uk = lang == AppLanguage.UK
    val statusDot =
      when (machine.statusEnum) {
        MachineStatus.RUNNING -> "🟢"
        MachineStatus.SETUP -> "🔵"
        MachineStatus.PAUSED -> "🟡"
        MachineStatus.ALARM -> "🔴"
        MachineStatus.IDLE -> "⚪"
      }
    val nextStop = PlanningAndMaintenanceEngine.computeNextStop(machine, nowMillis)
    val pct = (machine.orderProgressFraction * 100).roundToInt()
    val runStr = FormatUtils.formatDurationHms(machine.currentElapsedRunMillis(nowMillis))
    val cycleStr = FormatUtils.formatCycleTime(machine.cycleTimeSec, lang)
    val motoStr = "%.1f".format(machine.totalMotoHours(nowMillis))
    val motoUnit = if (uk) "м/г" else "м/ч"
    val pcsUnit = if (uk) "шт" else "шт"
    val minUnit = if (uk) "хв" else "мин"
    val mmUnit = if (uk) "мм" else "мм"

    return buildString {
      appendLine("$statusDot <b>${escapeHtml(machine.code)} · ${escapeHtml(machine.name)}</b>")
      appendLine("──────────────────")
      appendLine(
        "🏭 ${escapeHtml(machine.workshop)} · ${escapeHtml(machine.machineType)}"
      )
      appendLine(
        "📌 ${if (uk) "Статус" else "Статус"}: <b>${escapeHtml(machine.statusEnum.localizedLabel(lang))}</b>"
      )
      if (machine.currentDowntimeReasonCode != null && machine.statusEnum != MachineStatus.RUNNING) {
        appendLine(
          "⏸ ${if (uk) "Причина" else "Причина"}: #${machine.currentDowntimeReasonCode} ${escapeHtml(DowntimeCatalog.labelFor(machine.currentDowntimeReasonCode, lang))}"
        )
      }
      if (operatorName.isNotBlank()) {
        appendLine("👷 ${if (uk) "Оператор" else "Оператор"}: ${escapeHtml(operatorName)}")
      }
      appendLine("")
      appendLine(
        "📦 ${if (uk) "Серія" else "Серия"}: <b>${escapeHtml(machine.currentOrder.ifBlank { if (uk) "Без замовлення" else "Без заказа" })}</b>"
      )
      appendLine(
        "📊 ${if (uk) "Випуск" else "Выпуск"}: <code>${progressBar(machine.orderProgressFraction, 8)}</code> <b>$pct%</b> (${machine.completedQty}/${machine.targetQty} $pcsUnit)"
      )
      appendLine(
        "⚠️ ${if (uk) "Брак" else "Брак"}: <b>${machine.scrapQty} $pcsUnit</b> · ${if (uk) "Цикл" else "Цикл"}: $cycleStr · ${if (uk) "В роботі" else "В работе"}: <code>$runStr</code>"
      )
      if (nextStop.reason != NextStopReason.NONE) {
        val stopIcon = if (nextStop.isCritical) "🔴" else if (nextStop.isUrgent) "🟡" else "⏱"
        appendLine(
          "$stopIcon <b>${escapeHtml(nextStop.reason.label(lang))}</b>: <code>${FormatUtils.formatDurationHms(nextStop.remainingSec * 1000L)}</code> (${if (uk) "зал." else "ост."} ${nextStop.remainingParts} $pcsUnit)"
        )
      }
      if (machine.barStockEnabled) {
        val barPct = (machine.barFillFraction * 100).roundToInt()
        appendLine(
          "📏 ${if (uk) "Пруток" else "Пруток"} #${machine.barTotalCount}: ${"%.0f".format(machine.barRemainingMm)}/${"%.0f".format(machine.barLengthMm)} $mmUnit ($barPct%, ${machine.barPartsRemaining} $pcsUnit)" +
            (if (machine.autoPauseOnLowBar) " · автопауза" else "")
        )
      }
      if (machine.programNumber.isNotBlank() || machine.statusEnum == MachineStatus.SETUP) {
        val smed = PlanningAndMaintenanceEngine.evaluateSmed(machine, nowMillis)
        val smedStr = FormatUtils.formatDurationHms(smed.setupMillis)
        appendLine(
          "🧩 УП: <code>${escapeHtml(machine.programNumber.ifBlank { "—" })}</code> · SMED: $smedStr / ${smed.targetMin} $minUnit"
        )
      }
      if (machine.setupNotes.isNotBlank()) {
        appendLine("📝 <i>${escapeHtml(machine.setupNotes)}</i>")
      }
      appendLine("🔧 ${if (uk) "Мотогодини" else "Моточасы"}: <b>$motoStr $motoUnit</b>")
      val urgentMaint = evaluatedMaint.filter { it.status != MaintenanceStatus.OK }
      if (urgentMaint.isNotEmpty()) {
        urgentMaint.take(3).forEach { ev ->
          val badge = if (ev.status == MaintenanceStatus.OVERDUE) "🔴" else "🟡"
          appendLine("   $badge ${escapeHtml(ev.task.title)} (${ev.status.label(lang)})")
        }
      }
      if (queuedOrdersCount > 0 || openSosCount > 0) {
        appendLine(
          "📋 ${if (uk) "Черга замовлень" else "Очередь заказов"}: <b>$queuedOrdersCount</b> · 🆘 ${if (uk) "Відкриті SOS" else "Открытые SOS"}: <b>$openSosCount</b>"
        )
      }
      if (senderName.isNotBlank()) {
        appendLine("──────────────────")
        appendLine("<i>${if (uk) "Надіслав" else "Отправил"}: ${escapeHtml(senderName)} · ${FormatUtils.formatDateTime(nowMillis)}</i>")
      }
    }
  }

  /**
   * Builds an end-of-day executive Telegram digest grouped by workshop shift brigades
   * covering output, scrap, downtimes, open SOS, overdue OTK timers, payroll (₴),
   * and resolved offline sync conflicts.
   */
  fun formatDailyShiftDigest(
    workshopName: String,
    dateIso: String,
    machines: List<MachineEntity>,
    downtimes: List<com.example.data.DowntimeEventEntity>,
    defects: List<DefectRecordEntity>,
    sosAlerts: List<SosAlertEntity>,
    employees: List<com.example.data.EmployeeEntity>,
    timesheets: List<com.example.data.TimesheetEntryEntity>,
    inspections: List<QualityInspectionEntity>,
    config: com.example.data.WorkshopConfig,
    nowMillis: Long,
    conflictsResolvedToday: Int,
  ): String {
    val lang = config.language
    val uk = lang == AppLanguage.UK
    val runningCount = machines.count { it.statusEnum == MachineStatus.RUNNING }
    val alarmCount = machines.count { it.statusEnum == MachineStatus.ALARM }
    val totalTarget = machines.sumOf { it.targetQty }
    val totalDone = machines.sumOf { it.completedQty }
    val totalScrap = defects.sumOf { it.qty }
    val totalPlanPct = if (totalTarget > 0) ((totalDone.toDouble() / totalTarget) * 100.0).roundToInt() else 0
    val openSos = sosAlerts.count { it.statusEnum == SosStatus.OPEN }
    val overdueOtk =
      QualityToleranceEngine.evaluateRunningMachinesOtk(machines, inspections, nowMillis)
        .count { it.level == OtkTimerLevel.OVERDUE }

    val dayStartMillis =
      runCatching {
        java.time.LocalDate.parse(dateIso)
          .atStartOfDay(java.time.ZoneId.systemDefault())
          .toInstant()
          .toEpochMilli()
      }.getOrDefault(nowMillis - 86_400_000L)
    val dayDowntimes = downtimes.filter { it.startedAt >= dayStartMillis }
    val downtimeMin = (dayDowntimes.sumOf { dt ->
      if (dt.endedAt != null) dt.durationSec else ((nowMillis - dt.startedAt) / 1000L).coerceAtLeast(0L)
    } / 60L)
    val topReasons =
      dayDowntimes
        .groupingBy { it.reasonCode }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(3)

    val dayEntries = timesheets.filter { it.dateIso == dateIso }
    val empById = employees.associateBy { it.id }
    val brigadePay =
      PayrollCalculator.calculateByBrigade(employees, dayEntries, dateIso, config)
    val totalDayPay = brigadePay.sumOf { it.totalPay }

    return buildString {
      appendLine("📊 <b>${if (uk) "Підсумкове зведення змін" else "Итоговая сводка смен"} · $dateIso</b>")
      appendLine("🏭 ${escapeHtml(workshopName)}")
      appendLine("──────────────────")
      appendLine("⚙️ ${if (uk) "Верстати" else "Станки"}: 🟢 $runningCount / ${machines.size}${if (alarmCount > 0) " · 🔴 $alarmCount" else ""}")
      appendLine("📦 ${if (uk) "Випуск" else "Выпуск"}: <b>$totalDone / $totalTarget</b> ($totalPlanPct%) · ${if (uk) "Брак" else "Брак"}: <b>$totalScrap шт</b>")
      appendLine("⏱ ${if (uk) "Простої за добу" else "Простои за сутки"}: <b>$downtimeMin ${if (uk) "хв" else "мин"}</b> (${dayDowntimes.size} ${if (uk) "под." else "соб."})")
      if (topReasons.isNotEmpty()) {
        val reasonLine =
          topReasons.joinToString(", ") { (code, cnt) ->
            "${escapeHtml(DowntimeCatalog.labelFor(code, lang))} ×$cnt"
          }
        appendLine("   ↳ $reasonLine")
      }
      appendLine("🚨 SOS: <b>$openSos</b> · 🧪 ${if (uk) "ОТК > 2 год" else "ОТК > 2 ч"}: <b>$overdueOtk</b>")
      appendLine("")
      appendLine("<b>${if (uk) "Нарахування по змінах за день" else "Начисления по сменам за день"}:</b>")
      var anyBrigade = false
      for (b in brigadePay) {
        if (b.totalPay > 0.0 || b.shiftCount > 0) {
          anyBrigade = true
          appendLine(
            "• <b>${escapeHtml(b.brigade.shortCode)}</b>: ${FormatUtils.formatCurrency(b.totalPay)} " +
              "(${if (uk) "оп." else "оп."} ${FormatUtils.formatCurrency(b.operatorPay)}, " +
              "${if (uk) "нал." else "нал."} ${FormatUtils.formatCurrency(b.setterPay)})"
          )
        }
      }
      if (!anyBrigade) {
        appendLine("• <i>${if (uk) "Записів табеля за $dateIso немає" else "Записей табеля за $dateIso нет"}</i>")
      }
      appendLine("💰 ${if (uk) "Разом за день" else "Итого за день"}: <b>${FormatUtils.formatCurrency(totalDayPay)}</b>")
      appendLine("🔄 ${if (uk) "Вирішено конфліктів синхр." else "Решено конфликтов синхр."}: <b>$conflictsResolvedToday</b>")
      if (empById.isNotEmpty()) {
        val onShiftCount = dayEntries.count { it.actualHours > 0.0 && empById.containsKey(it.employeeId) }
        if (onShiftCount > 0) {
          appendLine("👷 ${if (uk) "Співробітників у табелі" else "Сотрудников в табеле"}: <b>$onShiftCount</b>")
        }
      }
    }
  }

  /**
   * Instant server report dispatched to Telegram when a machine transitions to ALARM status
   * either locally on the host or via LAN/PWA sync.
   */
  fun formatServerAlarmReport(
    workshopName: String,
    machine: MachineEntity,
    downtime: com.example.data.DowntimeEventEntity?,
    operatorName: String,
    nowMillis: Long,
    lang: AppLanguage,
    sourceLabel: String = "Сервер",
  ): String {
    val uk = lang == AppLanguage.UK
    val reasonText =
      downtime?.reasonLabel?.takeIf { it.isNotBlank() }
        ?: DowntimeCatalog.labelFor(machine.currentDowntimeReasonCode ?: 5, lang)
    val noteText = downtime?.note?.trim().orEmpty()
    val pct = (machine.orderProgressFraction * 100).roundToInt()

    return buildString {
      appendLine("🚨🔴 <b>${if (uk) "ТРИВОГА / ALARM НА ВЕРСТАТІ" else "ТРЕВОГА / ALARM НА СТАНКЕ"}: ${escapeHtml(machine.code)}</b>")
      appendLine("🏭 ${escapeHtml(workshopName)} · ${escapeHtml(machine.name)}")
      appendLine("──────────────────")
      appendLine("⚠️ ${if (uk) "Причина" else "Причина"}: <b>${escapeHtml(reasonText)}</b>")
      if (noteText.isNotBlank()) {
        appendLine("📝 ${if (uk) "Коментар" else "Комментарий"}: <i>${escapeHtml(noteText)}</i>")
      }
      if (operatorName.isNotBlank()) {
        appendLine("👷 ${if (uk) "Оператор" else "Оператор"}: ${escapeHtml(operatorName)}")
      }
      appendLine(
        "📦 ${if (uk) "Серія" else "Серия"}: <b>${escapeHtml(machine.currentOrder.ifBlank { if (uk) "Без замовлення" else "Без заказа" })}</b> " +
          "(${machine.completedQty}/${machine.targetQty} шт, $pct%)"
      )
      if (machine.barStockEnabled) {
        val barPct = (machine.barFillFraction * 100).roundToInt()
        appendLine(
          "📏 ${if (uk) "Пруток" else "Пруток"} #${machine.barTotalCount}: " +
            "${"%.0f".format(machine.barRemainingMm)}/${"%.0f".format(machine.barLengthMm)} мм ($barPct%)"
        )
      }
      appendLine("📡 ${if (uk) "Джерело" else "Источник"}: ${escapeHtml(sourceLabel)} · 🕒 ${FormatUtils.formatDateTime(nowMillis)}")
    }
  }

  /**
   * Instant server report dispatched to Telegram when a new OPEN SOS alert arrives on the server
   * either locally or via LAN/PWA sync.
   */
  fun formatServerSosReport(
    workshopName: String,
    alert: SosAlertEntity,
    machine: MachineEntity?,
    nowMillis: Long,
    lang: AppLanguage,
    sourceLabel: String = "Сервер",
  ): String {
    val uk = lang == AppLanguage.UK
    return buildString {
      appendLine("🚨🆘 <b>${if (uk) "МИТТЄВИЙ ВИКЛИК SOS" else "МГНОВЕННЫЙ ВЫЗОВ SOS"}: ${escapeHtml(alert.categoryEnum.localizedLabel(lang))}</b>")
      appendLine("🏭 ${escapeHtml(workshopName)} · <b>${escapeHtml(alert.machineName)}</b>")
      appendLine("──────────────────")
      appendLine("👷 ${if (uk) "Викликав" else "Вызвал"}: ${escapeHtml(alert.requestedByName.ifBlank { "Оператор" })}")
      if (alert.message.isNotBlank()) {
        appendLine("💬 ${if (uk) "Повідомлення" else "Сообщение"}: <i>${escapeHtml(alert.message)}</i>")
      }
      if (machine != null) {
        val pct = (machine.orderProgressFraction * 100).roundToInt()
        appendLine(
          "⚙️ ${if (uk) "Статус верстата" else "Статус станка"}: <b>${escapeHtml(machine.statusEnum.localizedLabel(lang))}</b> · " +
            "${machine.completedQty}/${machine.targetQty} шт ($pct%)"
        )
        if (machine.barStockEnabled) {
          appendLine("📏 ${if (uk) "Пруток" else "Пруток"}: ${"%.0f".format(machine.barRemainingMm)} мм (${machine.barPartsRemaining} шт)")
        }
      }
      appendLine("📡 ${if (uk) "Джерело" else "Источник"}: ${escapeHtml(sourceLabel)} · 🕒 ${FormatUtils.formatDateTime(nowMillis)}")
    }
  }
}

