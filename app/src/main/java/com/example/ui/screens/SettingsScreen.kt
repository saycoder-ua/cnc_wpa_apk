package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppLanguage
import com.example.data.AuditLogEntity
import com.example.data.DefaultPermissions
import com.example.data.EmployeeEntity
import com.example.data.GoogleSheetsTemplate
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.RegistrationRequestEntity
import com.example.data.RequestStatus
import com.example.data.RolePermission
import com.example.data.UserRole
import com.example.data.WorkshopConfig
import com.example.data.localizedLabel
import com.example.domain.FormatUtils
import com.example.domain.QrBitmapGenerator
import com.example.domain.QrPairingCodec
import com.example.domain.ShiftBrigade
import com.example.security.PinSecurity
import com.example.service.CncNotificationHelper
import com.example.sync.LocalServerStatus
import com.example.ui.components.IndustrialCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.shareTextContent
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
  currentUser: EmployeeEntity,
  employees: List<EmployeeEntity>,
  machines: List<MachineEntity>,
  registrations: List<RegistrationRequestEntity>,
  auditLogs: List<AuditLogEntity>,
  permissions: Map<UserRole, RolePermission>,
  config: WorkshopConfig,
  onSaveConfig: (WorkshopConfig) -> Unit,
  onSetLanguage: (AppLanguage) -> Unit,
  onSetAutoSync: (Int) -> Unit,
  onSetBackgroundMonitor: (Boolean) -> Unit,
  onTestLocalNotification: () -> Unit,
  onApplyQrPairing: (String) -> Boolean,
  onToggleTheme: () -> Unit,
  onChangeOwnPin: (String) -> Unit,
  onPingServer: () -> Unit,
  onSyncNow: () -> Unit,
  onTestTelegram: () -> Unit,
  onSendShiftReportTelegram: () -> Unit,
  onPushGoogleSheets: (String) -> Unit,
  onImportRegistrationJson: (String) -> Unit,
  onApproveRegistration: (RegistrationRequestEntity, String, Double, String) -> Unit,
  onRejectRegistration: (RegistrationRequestEntity) -> Unit,
  onSaveEmployee: (EmployeeEntity?, String, UserRole, Double, String, String, String, String) -> Unit,
  onDeleteEmployee: (EmployeeEntity) -> Unit,
  onUpdateRolePermission: (RolePermission) -> Unit,
  onBuildBackupJson: suspend () -> String,
  onRestoreBackupJson: (String) -> Unit,
  onBuildTimesheetCsv: suspend () -> String,
  onBuildMachinesCsv: suspend () -> String,
  onBuildInventoryCsv: suspend () -> String = { "" },
  onBuildInventoryMovementsCsv: suspend () -> String = { "" },
  localServerStatus: LocalServerStatus = LocalServerStatus(),
  onSetLocalServerEnabled: (Boolean) -> Unit = {},
  onRegenerateLocalServerKey: () -> Unit = {},
  onSendLocalServerQrTelegram: () -> Unit = {},
  onSetupTelegramMenu: () -> Unit = {},
  onLogout: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val clipboard = LocalClipboardManager.current
  val isAdmin = currentUser.roleEnum == UserRole.ADMIN

  val notifPermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) onSetBackgroundMonitor(true)
    }

  var showPinDialog by remember { mutableStateOf(false) }
  var showCodeGsDialog by remember { mutableStateOf(false) }
  var showAuditDialog by remember { mutableStateOf(false) }
  var showAccessMatrixDialog by remember { mutableStateOf(false) }
  var showQrPasteDialog by remember { mutableStateOf(false) }
  var showLocalQrDialog by remember { mutableStateOf(false) }
  var editEmployeeTarget by remember { mutableStateOf<Pair<EmployeeEntity?, Boolean>?>(null) }
  var approveRequestTarget by remember { mutableStateOf<RegistrationRequestEntity?>(null) }

  // Local editable config fields
  var serverUrl by remember(config.serverUrl) { mutableStateOf(config.serverUrl) }
  var serverKey by remember(config.serverKey) { mutableStateOf(config.serverKey) }
  var localPortText by remember(config.localServerPort) { mutableStateOf(config.localServerPort.toString()) }
  var tgToken by remember(config.telegramBotToken) { mutableStateOf(config.telegramBotToken) }
  var tgChatId by remember(config.telegramChatId) { mutableStateOf(config.telegramChatId) }
  var tgAdminId by remember(config.telegramAdminId) { mutableStateOf(config.telegramAdminId) }
  var gsUrl by remember(config.googleSheetsWebhookUrl) { mutableStateOf(config.googleSheetsWebhookUrl) }
  var gsToken by remember { mutableStateOf("") }

  // Zero-permission SAF launchers
  val importEmployeeLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        if (!text.isNullOrBlank()) onImportRegistrationJson(text)
      }
    }

  val restoreBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        if (!text.isNullOrBlank()) onRestoreBackupJson(text)
      }
    }

  var pendingBackupJson by remember { mutableStateOf<String?>(null) }
  val saveBackupLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      val content = pendingBackupJson
      if (uri != null && content != null) {
        context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
      }
      pendingBackupJson = null
    }

  val pendingRequests = registrations.filter { it.statusEnum == RequestStatus.PENDING }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Profile & Theme
    item {
      IndustrialCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(currentUser.fullName, style = MaterialTheme.typography.titleMedium)
            Text(
              text = "${currentUser.roleEnum.localizedLabel(s.lang)} · ${if (uk) "Пристрій" else "Устройство"} ${config.deviceId}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = onLogout, modifier = Modifier.testTag("logout_button")) {
            Icon(Icons.Outlined.Logout, contentDescription = s.switchUser)
          }
        }
        Spacer(Modifier.height(10.dp))
        // Language Selector (UK / RU)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(s.languageLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
          AppLanguage.entries.forEach { langOpt ->
            FilterChip(
              selected = config.language == langOpt,
              onClick = { onSetLanguage(langOpt) },
              label = { Text(langOpt.labelNative) },
              modifier = Modifier.testTag("settings_lang_${langOpt.code}"),
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { showPinDialog = true },
            modifier = Modifier.weight(1f).height(48.dp).testTag("change_pin_button"),
          ) {
            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.changePinBtn)
          }
          OutlinedButton(
            onClick = onToggleTheme,
            modifier = Modifier.weight(1f).height(48.dp).testTag("toggle_theme_button"),
          ) {
            Icon(Icons.Outlined.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (config.darkTheme) s.lightThemeBtn else s.darkThemeBtn)
          }
        }
      }
    }

    // 1b. Background SOS & Downtime Notifications (Sound + Vibration)
    item {
      IndustrialCard(
        borderColor = if (config.backgroundMonitorEnabled) StatusRunning.copy(alpha = 0.5f) else null,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Outlined.NotificationsActive,
              contentDescription = null,
              tint = if (config.backgroundMonitorEnabled) StatusRunning else MaterialTheme.colorScheme.primary,
            )
            Column {
              Text(
                text = if (uk) "Фонові сповіщення SOS і простоїв" else "Фоновые уведомления SOS и простоев",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text =
                  if (uk) "Звук + вібрація при вимкненому екрані (dataSync)"
                  else "Звук + вибрация при выключенном экране (dataSync)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = config.backgroundMonitorEnabled,
            onCheckedChange = { enable ->
              if (!enable) {
                onSetBackgroundMonitor(false)
              } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CncNotificationHelper.hasNotificationPermission(context)) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              } else {
                onSetBackgroundMonitor(true)
              }
            },
            modifier = Modifier.testTag("settings_bg_monitor_switch"),
          )
        }
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = s.pushNotifyToolMaintLabel,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
          )
          Switch(
            checked = config.pushNotifyToolMaint,
            onCheckedChange = { enable ->
              if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CncNotificationHelper.hasNotificationPermission(context)) {
                notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              }
              onSaveConfig(config.copy(pushNotifyToolMaint = enable))
            },
            modifier = Modifier.testTag("push_tool_maint_switch"),
          )
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
          onClick = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !CncNotificationHelper.hasNotificationPermission(context)) {
              notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              onTestLocalNotification()
            }
          },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_local_sos_notif_btn"),
        ) {
          Text(if (uk) "Перевірити локальний SOS-сигнал" else "Проверить локальный SOS-сигнал")
        }
      }
    }

    // 1.5 Embedded Local Server (Admin Device Host + QR Pairing)
    if (isAdmin) {
      item {
        IndustrialCard(
          borderColor =
            if (localServerStatus.isRunning) StatusRunning.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant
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
              Icon(
                imageVector = Icons.Outlined.WifiTethering,
                contentDescription = null,
                tint = if (localServerStatus.isRunning) StatusRunning else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              SectionHeader(
                title = if (uk) "Локальний сервер (цей телефон)" else "Локальный сервер (этот телефон)",
                subtitle =
                  if (uk) "Автостарт для адміна · вимкніть, щоб підключити віддалений"
                  else "Автостарт для админа · выключите, чтобы подключить удалённый",
              )
            }
            Switch(
              checked = config.localServerEnabled,
              onCheckedChange = onSetLocalServerEnabled,
              modifier = Modifier.testTag("local_server_toggle"),
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            StatusPill(
              label =
                when {
                  localServerStatus.isRunning -> if (uk) "Працює" else "Работает"
                  localServerStatus.errorMessage != null -> if (uk) "Помилка" else "Ошибка"
                  else -> if (uk) "Вимкнено" else "Выключен"
                },
              color =
                when {
                  localServerStatus.isRunning -> StatusRunning
                  localServerStatus.errorMessage != null -> StatusAlarm
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
              backgroundColor =
                when {
                  localServerStatus.isRunning -> StatusRunning.copy(alpha = 0.14f)
                  localServerStatus.errorMessage != null -> StatusAlarm.copy(alpha = 0.14f)
                  else -> MaterialTheme.colorScheme.surfaceVariant
                },
            )
            Text(
              text =
                if (uk) "Синхр. клієнтів: ${localServerStatus.syncCount}"
                else "Синхр. клиентов: ${localServerStatus.syncCount}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (localServerStatus.lanUrl.isNotBlank() && localServerStatus.isRunning) {
            Spacer(Modifier.height(6.dp))
            Text(
              text = localServerStatus.lanUrl,
              style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text =
                if (uk) "PWA (оффлайн localStorage) доступний у браузері за цією адресою"
                else "PWA (оффлайн localStorage) доступен в браузере по этому адресу",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          localServerStatus.errorMessage?.let { err ->
            Spacer(Modifier.height(4.dp))
            Text(err, style = MaterialTheme.typography.bodySmall, color = StatusAlarm)
          }
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = localPortText,
              onValueChange = { localPortText = it.filter { c -> c.isDigit() }.take(5) },
              label = { Text(if (uk) "Порт" else "Порт") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(0.45f).testTag("local_server_port_input"),
            )
            Button(
              onClick = {
                val p = localPortText.toIntOrNull()?.coerceIn(1024, 65535) ?: 8080
                localPortText = p.toString()
                onSaveConfig(config.copy(localServerPort = p))
              },
              modifier = Modifier.weight(0.55f).height(48.dp),
            ) {
              Text(if (uk) "Застосувати порт" else "Применить порт", maxLines = 1)
            }
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { showLocalQrDialog = true },
              enabled = localServerStatus.isRunning && localServerStatus.lanUrl.isNotBlank(),
              modifier = Modifier.weight(1.2f).height(48.dp).testTag("show_local_server_qr_btn"),
            ) {
              Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(6.dp))
              Text(if (uk) "QR підключення" else "QR подключения", maxLines = 1)
            }
            OutlinedButton(
              onClick = onRegenerateLocalServerKey,
              modifier = Modifier.weight(0.8f).height(48.dp).testTag("regen_local_key_btn"),
            ) {
              Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (uk) "Новий ключ" else "Новый ключ", maxLines = 1)
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = onSendLocalServerQrTelegram,
            enabled = localServerStatus.isRunning && localServerStatus.lanUrl.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("send_local_qr_telegram_btn"),
          ) {
            Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              if (uk) "Відправити QR у Telegram" else "Отправить QR в Telegram",
              maxLines = 1,
            )
          }
        }
      }
    }

    // 2. Remote Server & Auto-Sync
    item {
      IndustrialCard {
        SectionHeader(
          title = if (uk) "Віддалений сервер" else s.serverSectionTitle,
          subtitle = s.serverSectionSubtitle,
        )
        Spacer(Modifier.height(8.dp))
        Text(s.remotePresetsLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = serverUrl == "http://192.168.1.50:3000",
              onClick = { serverUrl = "http://192.168.1.50:3000" },
              label = { Text("LAN Termux") },
            )
          }
          item {
            FilterChip(
              selected = serverUrl.startsWith("https://"),
              onClick = { if (!serverUrl.startsWith("https://")) serverUrl = "https://cnc.example.com" },
              label = { Text("Remote HTTPS") },
            )
          }
          item {
            FilterChip(
              selected = serverUrl == "http://10.0.2.2:3000",
              onClick = { serverUrl = "http://10.0.2.2:3000" },
              label = { Text("Local Emulator") },
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = serverUrl,
          onValueChange = { serverUrl = it },
          label = { Text(s.serverUrlLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("server_url_input"),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
          value = serverKey,
          onValueChange = { serverKey = it },
          label = { Text(s.serverKeyLabel) },
          visualTransformation = PasswordVisualTransformation(),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("${s.autoSyncLabel}:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf(0, 30, 60, 300)) { sec ->
              FilterChip(
                selected = config.autoSyncIntervalSec == sec,
                onClick = { onSetAutoSync(sec) },
                label = { Text(if (sec == 0) s.autoSyncOff else if (sec < 60) "${sec}с" else "${sec / 60}м") },
              )
            }
          }
        }
        Spacer(Modifier.height(6.dp))
        Text(
          text = "${s.serverKeyHint} ${s.serverLastSync}: ${FormatUtils.formatDateTime(config.lastSyncAt)}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = {
              onSaveConfig(config.copy(serverUrl = serverUrl, serverKey = serverKey))
              onSyncNow()
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("settings_sync_now_button"),
          ) {
            Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.syncShort)
          }
          OutlinedButton(
            onClick = {
              onSaveConfig(config.copy(serverUrl = serverUrl, serverKey = serverKey))
              onPingServer()
            },
            modifier = Modifier.weight(1f).height(48.dp),
          ) { Text(s.testPingBtn) }
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              val uri = QrPairingCodec.buildPairingUri(serverUrl, serverKey, config.language)
              shareTextContent(
                context,
                if (uk) "Посилання прив'язки CNC Plus WPA" else "Ссылка привязки CNC Plus WPA",
                uri,
              )
            },
            enabled = serverUrl.isNotBlank(),
            modifier = Modifier.weight(1f).height(48.dp).testTag("share_qr_pairing_btn"),
          ) {
            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(if (uk) "QR-лінк" else "QR-линк", maxLines = 1)
          }
          OutlinedButton(
            onClick = { showQrPasteDialog = true },
            modifier = Modifier.weight(1f).height(48.dp).testTag("paste_qr_pairing_btn"),
          ) {
            Text(if (uk) "Вставити лінк" else "Вставить линк", maxLines = 1)
          }
        }
      }
    }

    // 3. Employees, File Registration & Access Matrix (Admin)
    if (isAdmin) {
      item {
        IndustrialCard {
          SectionHeader(
            title = "${s.employeesSectionTitle} (${employees.size})",
            subtitle = s.employeesSectionSubtitle,
          )
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = { importEmployeeLauncher.launch(arrayOf("application/json", "text/*")) },
              modifier = Modifier.weight(1.3f).height(48.dp).testTag("import_employee_file_button"),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text(s.connectFileBtn, maxLines = 1)
            }
            OutlinedButton(
              onClick = { editEmployeeTarget = null to true },
              modifier = Modifier.weight(0.9f).height(48.dp).testTag("add_employee_button"),
              contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
              Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.manualAddBtn, maxLines = 1)
            }
          }

          if (pendingRequests.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("${s.pendingRequests} (${pendingRequests.size}):", style = MaterialTheme.typography.titleSmall, color = StatusPaused)
            pendingRequests.forEach { req ->
              Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                shape = RoundedCornerShape(10.dp),
                color = LocalCncColors.current.pausedBg,
              ) {
                Row(
                  modifier = Modifier.padding(10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(req.fullName, style = MaterialTheme.typography.titleSmall)
                    Text("${req.desiredRole} · TG: ${req.telegramId.ifBlank { "—" }}", style = MaterialTheme.typography.bodySmall)
                  }
                  Row {
                    TextButton(onClick = { approveRequestTarget = req }) { Text(s.acceptBtn) }
                    TextButton(onClick = { onRejectRegistration(req) }) { Text(s.rejectShort, color = StatusAlarm) }
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(10.dp))
          employees.forEach { emp ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(emp.fullName, style = MaterialTheme.typography.titleSmall)
                Text(
                  text = "${emp.roleEnum.localizedLabel(s.lang)} · ${FormatUtils.formatCurrency(emp.hourlyRate)}/${s.hoursShort} · TG: ${emp.telegramId.ifBlank { "—" }}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row {
                IconButton(onClick = { editEmployeeTarget = emp to false }) {
                  Icon(Icons.Outlined.Edit, contentDescription = s.edit, modifier = Modifier.size(18.dp))
                }
                if (emp.id != currentUser.id) {
                  IconButton(onClick = { onDeleteEmployee(emp) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = StatusAlarm, modifier = Modifier.size(18.dp))
                  }
                }
              }
            }
          }

          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = { showAccessMatrixDialog = true },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("access_matrix_button"),
          ) {
            Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(s.accessMatrixBtn)
          }
        }
      }

      // 4. Telegram Bot Configuration
      item {
        IndustrialCard {
          SectionHeader(title = s.tgSectionTitle, subtitle = s.tgSectionSubtitle)
          Spacer(Modifier.height(8.dp))
          if (tgAdminId.isBlank()) {
            Surface(
              modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
              shape = RoundedCornerShape(10.dp),
              color = LocalCncColors.current.pausedBg,
            ) {
              Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusPaused, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.tgAdminWarning, style = MaterialTheme.typography.bodySmall)
              }
            }
          }
          OutlinedTextField(
            value = tgToken,
            onValueChange = { tgToken = it },
            label = { Text(s.tgTokenLabel) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = s.tgTokenEnvNote,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = tgChatId,
              onValueChange = { tgChatId = it },
              label = { Text(s.tgChatIdLabel) },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = tgAdminId,
              onValueChange = { tgAdminId = it.filter { c -> c.isDigit() || c == '-' } },
              label = { Text(s.tgAdminIdLabel) },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.tgNotifySosLabel, style = MaterialTheme.typography.bodySmall)
            Switch(checked = config.tgNotifySos, onCheckedChange = { onSaveConfig(config.copy(tgNotifySos = it)) })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.tgNotifyPauseLabel, style = MaterialTheme.typography.bodySmall)
            Switch(checked = config.tgNotifyPause, onCheckedChange = { onSaveConfig(config.copy(tgNotifyPause = it)) })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.tgNotifyLowBarLabel, style = MaterialTheme.typography.bodySmall)
            Switch(checked = config.tgNotifyLowBar, onCheckedChange = { onSaveConfig(config.copy(tgNotifyLowBar = it)) })
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.tgNotifyToolMaintLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Switch(
              checked = config.tgNotifyToolMaint,
              onCheckedChange = { onSaveConfig(config.copy(tgNotifyToolMaint = it)) },
              modifier = Modifier.testTag("tg_tool_maint_switch"),
            )
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = if (uk) "Команди керування з бота (Admin ID)" else "Команды управления из бота (Admin ID)",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            Switch(
              checked = config.tgBotPollingEnabled,
              onCheckedChange = { onSaveConfig(config.copy(tgBotPollingEnabled = it)) },
              modifier = Modifier.testTag("tg_polling_switch"),
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                onSaveConfig(config.copy(telegramBotToken = tgToken, telegramChatId = tgChatId, telegramAdminId = tgAdminId))
                onTestTelegram()
              },
              modifier = Modifier.weight(1f).height(48.dp).testTag("test_telegram_button"),
            ) { Text(s.tgTestBtn) }
            OutlinedButton(
              onClick = {
                onSaveConfig(config.copy(telegramBotToken = tgToken, telegramChatId = tgChatId, telegramAdminId = tgAdminId))
                onSendShiftReportTelegram()
              },
              modifier = Modifier.weight(1f).height(48.dp),
            ) {
              Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.tgSummaryBtn)
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedButton(
            onClick = {
              onSaveConfig(config.copy(telegramBotToken = tgToken, telegramChatId = tgChatId, telegramAdminId = tgAdminId))
              onSetupTelegramMenu()
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("tg_setup_menu_btn"),
          ) {
            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uk) "Оновити меню команд та клавіатуру бота" else "Обновить меню команд и клавиатуру бота")
          }
        }
      }

      // 5. Reports, Backup & Google Sheets
      item {
        IndustrialCard {
          SectionHeader(title = s.reportsSectionTitle, subtitle = s.reportsSectionSubtitle)
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                scope.launch { shareTextContent(context, "${s.csvTimesheet} CNC Plus WPA", onBuildTimesheetCsv()) }
              },
              modifier = Modifier.weight(1f).height(48.dp),
            ) {
              Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.csvTimesheet, maxLines = 1)
            }
            OutlinedButton(
              onClick = {
                scope.launch { shareTextContent(context, "${s.csvMachines} CNC Plus WPA", onBuildMachinesCsv()) }
              },
              modifier = Modifier.weight(1f).height(48.dp),
            ) {
              Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.csvMachines, maxLines = 1)
            }
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                scope.launch {
                  shareTextContent(
                    context,
                    if (uk) "Склад CSV · CNC Plus WPA" else "Склад CSV · CNC Plus WPA",
                    onBuildInventoryCsv(),
                  )
                }
              },
              modifier = Modifier.weight(1f).height(48.dp).testTag("settings_export_inventory_csv"),
            ) {
              Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (uk) "Склад CSV" else "Склад CSV", maxLines = 1)
            }
            OutlinedButton(
              onClick = {
                scope.launch {
                  shareTextContent(
                    context,
                    if (uk) "Рух складу CSV · CNC Plus WPA" else "Движения склада CSV · CNC Plus WPA",
                    onBuildInventoryMovementsCsv(),
                  )
                }
              },
              modifier = Modifier.weight(1f).height(48.dp).testTag("settings_export_movements_csv"),
            ) {
              Icon(Icons.Outlined.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(if (uk) "Рух CSV" else "Движения CSV", maxLines = 1)
            }
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                scope.launch {
                  pendingBackupJson = onBuildBackupJson()
                  saveBackupLauncher.launch("cnc_plus_wpa_backup.json")
                }
              },
              modifier = Modifier.weight(1f).height(48.dp),
            ) { Text(s.saveJsonBtn) }
            OutlinedButton(
              onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "text/*")) },
              modifier = Modifier.weight(1f).height(48.dp),
            ) { Text(s.restoreBtn) }
          }
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = gsUrl,
            onValueChange = { gsUrl = it },
            label = { Text(s.gsUrlLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = gsToken,
            onValueChange = { gsToken = it },
            label = { Text(s.gsTokenLabel) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                onSaveConfig(config.copy(googleSheetsWebhookUrl = gsUrl))
                onPushGoogleSheets(gsToken)
              },
              modifier = Modifier.weight(1f).height(48.dp),
            ) {
              Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(s.pushSheetBtn, maxLines = 1)
            }
            OutlinedButton(
              onClick = { showCodeGsDialog = true },
              modifier = Modifier.weight(1f).height(48.dp).testTag("view_code_gs_button"),
            ) {
              Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Code.gs", maxLines = 1)
            }
          }
          Spacer(Modifier.height(10.dp))
          OutlinedButton(
            onClick = { showAuditDialog = true },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_audit_log_button"),
          ) {
            Text("${s.auditLogBtn} (${auditLogs.size})")
          }
        }
      }
    }

    item {
      Text(
        text = s.footerVersion,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 8.dp),
      )
    }
  }

  // Dialogs
  if (showQrPasteDialog) {
    BackHandler { showQrPasteDialog = false }
    var rawLink by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showQrPasteDialog = false },
      title = { Text(if (uk) "Прив'язати сервер за лінком / QR" else "Привязать сервер по ссылке / QR") },
      text = {
        OutlinedTextField(
          value = rawLink,
          onValueChange = { rawLink = it },
          label = { Text("cncwpa://pair?server=...") },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 3,
        )
      },
      confirmButton = {
        Button(
          onClick = {
            if (onApplyQrPairing(rawLink)) showQrPasteDialog = false
          },
          enabled = rawLink.isNotBlank(),
        ) { Text(if (uk) "Підключити" else "Подключить") }
      },
      dismissButton = { TextButton(onClick = { showQrPasteDialog = false }) { Text(s.cancel) } },
    )
  }

  if (showLocalQrDialog) {
    BackHandler { showLocalQrDialog = false }
    val pairingUri =
      remember(localServerStatus.lanUrl, config.localServerKey, config.language) {
        QrPairingCodec.buildPairingUri(
          serverUrl = localServerStatus.lanUrl.ifBlank { "http://127.0.0.1:${config.localServerPort}" },
          accessKey = config.localServerKey,
          language = config.language,
        )
      }
    val qrBitmap =
      remember(pairingUri) {
        QrBitmapGenerator.generate(pairingUri, sizePx = 560)
      }
    AlertDialog(
      onDismissRequest = { showLocalQrDialog = false },
      title = {
        Text(if (uk) "QR для підключення до сервера" else "QR для подключения к серверу")
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (qrBitmap != null) {
            Box(
              modifier =
                Modifier.size(220.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Color.White)
                  .padding(10.dp),
              contentAlignment = Alignment.Center,
            ) {
              Image(
                bitmap = qrBitmap.asImageBitmap(),
                contentDescription = if (uk) "QR-код локального сервера" else "QR-код локального сервера",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
              )
            }
          }
          Text(
            text = localServerStatus.lanUrl,
            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text =
              if (uk) "Відскануйте на іншому телефоні в одній Wi-Fi мережі. Ключ передається в параметрі QR."
              else "Отсканируйте на другом телефоне в одной Wi-Fi сети. Ключ передаётся в параметре QR.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = { clipboard.setText(AnnotatedString(pairingUri)) },
              modifier = Modifier.weight(1f).height(48.dp),
            ) {
              Text(if (uk) "Копіювати" else "Копировать", maxLines = 1)
            }
            Button(
              onClick = {
                shareTextContent(
                  context,
                  if (uk) "Підключення до CNC Plus WPA" else "Подключение к CNC Plus WPA",
                  pairingUri,
                )
              },
              modifier = Modifier.weight(1f).height(48.dp),
            ) {
              Text(if (uk) "Поділитися" else "Поделиться", maxLines = 1)
            }
          }
          OutlinedButton(
            onClick = onSendLocalServerQrTelegram,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("dialog_send_qr_telegram_btn"),
          ) {
            Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uk) "Відправити QR у Telegram" else "Отправить QR в Telegram", maxLines = 1)
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showLocalQrDialog = false }) { Text(s.close) }
      },
    )
  }

  if (showPinDialog) {
    BackHandler { showPinDialog = false }
    var newPin by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showPinDialog = false },
      title = { Text(s.changePinBtn) },
      text = {
        OutlinedTextField(
          value = newPin,
          onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
          label = { Text(s.newPinLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onChangeOwnPin(newPin)
            showPinDialog = false
          },
          enabled = newPin.length in 4..8 && newPin != "0000",
        ) { Text(s.save) }
      },
      dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text(s.cancel) } },
    )
  }

  if (showCodeGsDialog) {
    BackHandler { showCodeGsDialog = false }
    AlertDialog(
      onDismissRequest = { showCodeGsDialog = false },
      title = { Text("google/Code.gs") },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          Text(
            text =
              if (uk) "Скопіюйте в Google Таблицю → Розширення → Apps Script. Задайте CNC_TOKEN у Властивостях скрипту."
              else "Скопируйте в Google Таблицу → Расширения → Apps Script. Задайте CNC_TOKEN в Свойствах скрипта.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            Text(
              text = GoogleSheetsTemplate.codeGs,
              fontFamily = MonoFontFamily,
              fontSize = 11.sp,
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            clipboard.setText(AnnotatedString(GoogleSheetsTemplate.codeGs))
            showCodeGsDialog = false
          }
        ) { Text(s.copy) }
      },
      dismissButton = { TextButton(onClick = { showCodeGsDialog = false }) { Text(s.close) } },
    )
  }

  if (showAuditDialog) {
    BackHandler { showAuditDialog = false }
    AlertDialog(
      onDismissRequest = { showAuditDialog = false },
      title = { Text(s.auditLogBtn) },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          auditLogs.take(50).forEach { log ->
            Text(
              text = "• ${FormatUtils.formatDateTime(log.timestamp)} [${log.action}] ${log.target} — ${log.details} (${log.actorName})",
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }
      },
      confirmButton = { TextButton(onClick = { showAuditDialog = false }) { Text(s.close) } },
    )
  }

  if (showAccessMatrixDialog) {
    BackHandler { showAccessMatrixDialog = false }
    AccessMatrixDialog(
      permissions = permissions,
      onUpdate = onUpdateRolePermission,
      onDismiss = { showAccessMatrixDialog = false },
    )
  }

  editEmployeeTarget?.let { (emp, _) ->
    BackHandler { editEmployeeTarget = null }
    EditEmployeeDialog(
      existing = emp,
      machines = machines,
      onDismiss = { editEmployeeTarget = null },
      onSave = { name, role, rate, tgId, machineIds, pin, shiftType ->
        editEmployeeTarget = null
        onSaveEmployee(emp, name, role, rate, tgId, machineIds, pin, shiftType)
      },
    )
  }

  approveRequestTarget?.let { req ->
    BackHandler { approveRequestTarget = null }
    ApproveRegistrationDialog(
      request = req,
      machines = machines,
      onDismiss = { approveRequestTarget = null },
      onApprove = { pin, rate, machineIds ->
        approveRequestTarget = null
        onApproveRegistration(req, pin, rate, machineIds)
      },
    )
  }
}

@Composable
private fun AccessMatrixDialog(
  permissions: Map<UserRole, RolePermission>,
  onUpdate: (RolePermission) -> Unit,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val editableRoles = remember { UserRole.entries.filter { it != UserRole.ADMIN } }
  var role by remember { mutableStateOf(UserRole.OPERATOR) }
  val p = permissions[role] ?: DefaultPermissions.forRole(role)

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (uk) "🔑 Матриця доступу" else "🔑 Матрица доступа") },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(editableRoles) { r ->
            FilterChip(
              selected = role == r,
              onClick = { role = r },
              label = { Text(r.localizedLabel(s.lang)) },
              modifier = Modifier.testTag("matrix_role_${r.name.lowercase()}"),
            )
          }
        }
        Spacer(Modifier.height(6.dp))
        Text(
          text = if (uk) "Вкладки та модулі" else "Вкладки и модули",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        PermRow(if (uk) "Вкладка «Цех»" else "Вкладка «Цех»", p.canViewFloor) { onUpdate(p.copy(canViewFloor = it)) }
        PermRow(if (uk) "Вкладка «Верстати»" else "Вкладка «Станки»", p.canViewMachines) { onUpdate(p.copy(canViewMachines = it)) }
        PermRow(if (uk) "Вкладка «Склад»" else "Вкладка «Склад»", p.canViewInventory) { onUpdate(p.copy(canViewInventory = it)) }
        PermRow(if (uk) "Вкладка «ОТК»" else "Вкладка «ОТК»", p.canViewQuality) { onUpdate(p.copy(canViewQuality = it)) }
        PermRow(if (uk) "Вкладка «Табель»" else "Вкладка «Табель»", p.canViewTimesheet) { onUpdate(p.copy(canViewTimesheet = it)) }
        PermRow(if (uk) "Дашборд і OEE аналітика" else "Дашборд и OEE аналитика", p.canViewAnalytics) { onUpdate(p.copy(canViewAnalytics = it)) }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
          text = if (uk) "Дії з верстатами, складом і ОТК" else "Действия со станками, складом и ОТК",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        PermRow(if (uk) "Керувати своїми верстатами" else "Управлять своими станками", p.canControlMachines) { onUpdate(p.copy(canControlMachines = it)) }
        PermRow(if (uk) "Керувати всіма верстатами" else "Управлять всеми станками", p.canControlAllMachines) { onUpdate(p.copy(canControlAllMachines = it)) }
        PermRow(if (uk) "Керувати складом (прихід / CSV / редаг.)" else "Управлять складом (приход / CSV / ред.)", p.canManageInventory) { onUpdate(p.copy(canManageInventory = it)) }
        PermRow(if (uk) "Проводити заміри ОТК" else "Проводить замеры ОТК", p.canInspectQuality) { onUpdate(p.copy(canInspectQuality = it)) }
        PermRow(if (uk) "Реєструвати брак" else "Регистрировать брак", p.canReportScrap) { onUpdate(p.copy(canReportScrap = it)) }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
        Text(
          text = if (uk) "SOS, Табель та звіти" else "SOS, Табель и отчёты",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        PermRow(if (uk) "Викликати SOS" else "Вызывать SOS", p.canUseSos) { onUpdate(p.copy(canUseSos = it)) }
        PermRow(if (uk) "Натискати «Прийняв» на SOS" else "Нажимать «Принял» на SOS", p.canAcceptSos) { onUpdate(p.copy(canAcceptSos = it)) }
        PermRow(if (uk) "Бачити чужі табелі та зміни" else "Видеть чужие табели и смены", p.canViewAllTimesheets) { onUpdate(p.copy(canViewAllTimesheets = it)) }
        PermRow(if (uk) "Редагувати табель і розподіл змін" else "Редактировать табель и смены", p.canEditTimesheet) { onUpdate(p.copy(canEditTimesheet = it)) }
        PermRow(if (uk) "Експорт CSV і звітів" else "Экспорт CSV и отчётов", p.canExportReports) { onUpdate(p.copy(canExportReports = it)) }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(s.done) } },
    dismissButton = {
      TextButton(onClick = { onUpdate(DefaultPermissions.forRole(role)) }) {
        Text(if (uk) "Скинути роль" else "Сбросить роль")
      }
    },
  )
}

@Composable
private fun PermRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    Switch(checked = checked, onCheckedChange = onChange)
  }
}

@Composable
private fun EditEmployeeDialog(
  existing: EmployeeEntity?,
  machines: List<MachineEntity>,
  onDismiss: () -> Unit,
  onSave: (String, UserRole, Double, String, String, String, String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var name by remember { mutableStateOf(existing?.fullName.orEmpty()) }
  var role by remember { mutableStateOf(existing?.roleEnum ?: UserRole.OPERATOR) }
  var rate by remember { mutableStateOf(existing?.hourlyRate?.toInt()?.toString() ?: "650") }
  var tgId by remember { mutableStateOf(existing?.telegramId.orEmpty()) }
  var newPin by remember { mutableStateOf("") }
  var selectedMachines by remember { mutableStateOf(existing?.assignedMachineSet ?: emptySet()) }
  var selectedBrigade by remember { mutableStateOf(ShiftBrigade.fromCode(existing?.shiftType)) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (existing == null) (if (uk) "Новий співробітник" else "Новый сотрудник") else s.edit) },
    text = {
      Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(s.fullNameLabel) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(UserRole.entries) { r ->
            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.localizedLabel(s.lang)) })
          }
        }
        Text(if (uk) "Бригада / графік зміни:" else "Бригада / график смены:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(ShiftBrigade.entries) { b ->
            FilterChip(
              selected = selectedBrigade == b,
              onClick = { selectedBrigade = b },
              label = { Text(b.chipLabel(s.lang)) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = rate, onValueChange = { rate = it.filter { c -> c.isDigit() } }, label = { Text(s.ratePerHourLabel) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = tgId, onValueChange = { tgId = it.filter { c -> c.isDigit() || c == '-' } }, label = { Text("Telegram ID") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(
          value = newPin,
          onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
          label = { Text(if (existing == null) s.newPinLabel else (if (uk) "Новий PIN (порожнє = без змін)" else "Новый PIN (пусто = без изменений)")) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(if (uk) "Закріплені верстати:" else "Закреплённые станки:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(machines, key = { it.id }) { m ->
            val checked = selectedMachines.contains(m.id)
            FilterChip(
              selected = checked,
              onClick = { selectedMachines = if (checked) selectedMachines - m.id else selectedMachines + m.id },
              label = { Text(m.code) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(name, role, rate.toDoubleOrNull() ?: 600.0, tgId, selectedMachines.joinToString(","), newPin, selectedBrigade.code) },
        enabled = name.isNotBlank() && (existing != null || (newPin.length >= 4 && newPin != "0000")),
      ) { Text(s.save) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun ApproveRegistrationDialog(
  request: RegistrationRequestEntity,
  machines: List<MachineEntity>,
  onDismiss: () -> Unit,
  onApprove: (String, Double, String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var pin by remember { mutableStateOf("") }
  var rate by remember { mutableStateOf("650") }
  var selectedMachines by remember { mutableStateOf(emptySet<String>()) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${if (uk) "Підключити" else "Подключить"}: ${request.fullName}") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = pin,
          onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
          label = { Text(s.newPinLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = rate,
          onValueChange = { rate = it.filter { c -> c.isDigit() } },
          label = { Text(s.ratePerHourLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(machines, key = { it.id }) { m ->
            val checked = selectedMachines.contains(m.id)
            FilterChip(
              selected = checked,
              onClick = { selectedMachines = if (checked) selectedMachines - m.id else selectedMachines + m.id },
              label = { Text(m.code) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onApprove(pin, rate.toDoubleOrNull() ?: 600.0, selectedMachines.joinToString(",")) },
        enabled = pin.length >= 4 && pin != "0000",
      ) { Text(if (uk) "Підключити" else "Подключить") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}
