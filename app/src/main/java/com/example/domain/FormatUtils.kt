package com.example.domain

import com.example.data.AppLanguage
import com.example.data.stringsFor
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.util.Date
import java.util.Locale

object FormatUtils {
  private val uaLocale = Locale("uk", "UA")
  private val currencyFormat: NumberFormat =
    NumberFormat.getNumberInstance(uaLocale).apply {
      maximumFractionDigits = 0
      minimumFractionDigits = 0
    }
  private val timeFormat = SimpleDateFormat("HH:mm", uaLocale)
  private val timeSecFormat = SimpleDateFormat("HH:mm:ss", uaLocale)
  private val dateTimeFormat = SimpleDateFormat("dd.MM HH:mm", uaLocale)

  fun formatCurrency(amount: Double): String = "${currencyFormat.format(amount)} ₴"

  fun formatDurationHms(millis: Long): String {
    val totalSec = (millis / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return "%02d:%02d:%02d".format(h, m, s)
  }

  fun formatDurationShortSec(seconds: Long, lang: AppLanguage = AppLanguage.UK): String {
    val s = seconds.coerceAtLeast(0L)
    val m = s / 60L
    val rem = s % 60L
    val minUnit = if (lang == AppLanguage.UK) "хв" else "мин"
    return if (m > 0) "$m $minUnit $rem сек" else "$rem сек"
  }

  fun splitCycleTime(totalSeconds: Int): Pair<Int, Int> {
    val safe = totalSeconds.coerceAtLeast(0)
    return (safe / 60) to (safe % 60)
  }

  fun combineCycleTime(minutes: Int, seconds: Int): Int {
    val m = minutes.coerceAtLeast(0)
    val s = seconds.coerceIn(0, 59)
    return (m * 60 + s).coerceAtLeast(1)
  }

  fun formatCycleTime(totalSeconds: Int, lang: AppLanguage = AppLanguage.UK): String {
    val (m, sec) = splitCycleTime(totalSeconds)
    val minUnit = if (lang == AppLanguage.UK) "хв" else "мин"
    return if (m > 0) "$m $minUnit ${sec.toString().padStart(2, '0')} с" else "$sec с"
  }

  fun formatTime(millis: Long): String = if (millis <= 0L) "—" else timeFormat.format(Date(millis))

  fun formatTimeShort(millis: Long): String = formatTime(millis)

  fun formatTimeSec(millis: Long): String = if (millis <= 0L) "—" else timeSecFormat.format(Date(millis))

  fun formatDateTime(millis: Long): String = if (millis <= 0L) "—" else dateTimeFormat.format(Date(millis))

  fun formatMonth(ym: YearMonth, lang: AppLanguage = AppLanguage.UK): String {
    val months = stringsFor(lang).months
    return "${months[ym.monthValue - 1]} ${ym.year}"
  }

  fun formatMonthRu(ym: YearMonth): String = formatMonth(ym, AppLanguage.RU)

  fun formatDayOfWeekShort(dateIso: String, lang: AppLanguage = AppLanguage.UK): String {
    val arr = stringsFor(lang).daysOfWeekShort
    return runCatching {
        val dow = java.time.LocalDate.parse(dateIso).dayOfWeek.value
        arr[(dow - 1).coerceIn(0, 6)]
      }
      .getOrDefault("")
  }
}
