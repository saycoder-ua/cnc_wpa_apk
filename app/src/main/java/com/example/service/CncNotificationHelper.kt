package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Notification channels and local alert builders with urgent vibration and sound
 * for SOS calls, machine alarms/downtimes, low-bar auto-pause, and foreground monitoring.
 */
object CncNotificationHelper {
  const val CHANNEL_SOS = "cnc_sos_urgent"
  const val CHANNEL_DOWNTIME = "cnc_downtime_alerts"
  const val CHANNEL_INVENTORY = "cnc_inventory_alerts"
  const val CHANNEL_MAINTENANCE = "cnc_tool_maintenance_alerts"
  const val CHANNEL_SERVICE = "cnc_monitor_service"
  const val SERVICE_NOTIFICATION_ID = 4100

  private val sosVibrationPattern = longArrayOf(0L, 400L, 150L, 400L, 150L, 550L)
  private val downtimeVibrationPattern = longArrayOf(0L, 250L, 120L, 250L)

  fun ensureChannels(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val nm = context.getSystemService(NotificationManager::class.java) ?: return
    val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    val audioAttrs =
      AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    val sosChannel =
      NotificationChannel(CHANNEL_SOS, "SOS виклики цеху", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Термінові сповіщення SOS зі звуком та вібрацією"
        enableVibration(true)
        vibrationPattern = sosVibrationPattern
        setSound(alarmSound, audioAttrs)
        enableLights(true)
      }

    val downtimeChannel =
      NotificationChannel(CHANNEL_DOWNTIME, "Простої та аварії верстатів", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Сповіщення про зупинку, аварію або автопаузу по прутку"
        enableVibration(true)
        vibrationPattern = downtimeVibrationPattern
        setSound(alarmSound, audioAttrs)
      }

    val inventoryChannel =
      NotificationChannel(CHANNEL_INVENTORY, "Низький залишок на складі", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Попередження про критичний залишок прутків та інструменту"
        enableVibration(true)
        vibrationPattern = downtimeVibrationPattern
        setSound(alarmSound, audioAttrs)
      }

    val maintenanceChannel =
      NotificationChannel(CHANNEL_MAINTENANCE, "Ресурс інструменту та ТО", NotificationManager.IMPORTANCE_HIGH).apply {
        description = "Автосповіщення при залишку ресурсу інструменту < 10% та наближенні ТО"
        enableVibration(true)
        vibrationPattern = downtimeVibrationPattern
        setSound(alarmSound, audioAttrs)
        enableLights(true)
      }

    val serviceChannel =
      NotificationChannel(CHANNEL_SERVICE, "Фоновий моніторинг", NotificationManager.IMPORTANCE_LOW).apply {
        description = "Постійний статус фонової синхронізації CNC Plus WPA"
        setShowBadge(false)
      }

    nm.createNotificationChannel(sosChannel)
    nm.createNotificationChannel(downtimeChannel)
    nm.createNotificationChannel(inventoryChannel)
    nm.createNotificationChannel(maintenanceChannel)
    nm.createNotificationChannel(serviceChannel)
  }

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun buildServiceNotification(context: Context, statusText: String, stopActionText: String): Notification {
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        10,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val stopIntent =
      PendingIntent.getService(
        context,
        11,
        Intent(context, MonitoringForegroundService::class.java).setAction(MonitoringForegroundService.ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    return NotificationCompat.Builder(context, CHANNEL_SERVICE)
      .setSmallIcon(R.drawable.ic_stat_cnc)
      .setContentTitle("CNC Plus WPA")
      .setContentText(statusText)
      .setOngoing(true)
      .setSilent(true)
      .setContentIntent(openIntent)
      .addAction(0, stopActionText, stopIntent)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .build()
  }

  fun updateServiceNotification(context: Context, statusText: String, stopActionText: String) {
    if (!hasNotificationPermission(context)) return
    val notification = buildServiceNotification(context, statusText, stopActionText)
    NotificationManagerCompat.from(context).notify(SERVICE_NOTIFICATION_ID, notification)
  }

  fun showSosAlert(context: Context, notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_SOS)
        .setSmallIcon(R.drawable.ic_stat_cnc)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setVibrate(sosVibrationPattern)
        .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
        .setContentIntent(openIntent)
        .build()

    NotificationManagerCompat.from(context).notify(notificationId, notification)
  }

  fun showDowntimeAlert(context: Context, notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_DOWNTIME)
        .setSmallIcon(R.drawable.ic_stat_cnc)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setVibrate(downtimeVibrationPattern)
        .setDefaults(NotificationCompat.DEFAULT_SOUND)
        .setContentIntent(openIntent)
        .build()

    NotificationManagerCompat.from(context).notify(notificationId, notification)
  }

  fun showLowStockAlert(context: Context, notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_INVENTORY)
        .setSmallIcon(R.drawable.ic_stat_cnc)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setCategory(NotificationCompat.CATEGORY_STATUS)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setVibrate(downtimeVibrationPattern)
        .setDefaults(NotificationCompat.DEFAULT_SOUND)
        .setContentIntent(openIntent)
        .build()

    NotificationManagerCompat.from(context).notify(notificationId, notification)
  }

  fun showToolLifeAlert(context: Context, notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_MAINTENANCE)
        .setSmallIcon(R.drawable.ic_stat_cnc)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setVibrate(downtimeVibrationPattern)
        .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
        .setContentIntent(openIntent)
        .build()

    NotificationManagerCompat.from(context).notify(notificationId, notification)
  }

  fun showMaintenanceAlert(context: Context, notificationId: Int, title: String, body: String) {
    if (!hasNotificationPermission(context)) return
    ensureChannels(context)
    val openIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_MAINTENANCE)
        .setSmallIcon(R.drawable.ic_stat_cnc)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setVibrate(downtimeVibrationPattern)
        .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_LIGHTS)
        .setContentIntent(openIntent)
        .build()

    NotificationManagerCompat.from(context).notify(notificationId, notification)
  }
}
