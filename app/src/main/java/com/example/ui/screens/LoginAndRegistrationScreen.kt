package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppLanguage
import com.example.data.EmployeeEntity
import com.example.data.LocalStrings
import com.example.data.SyncStateKind
import com.example.data.TimesheetEntryEntity
import com.example.data.UserRole
import com.example.data.localizedLabel
import com.example.domain.ShiftBrigade
import com.example.domain.ShiftScheduleHelper
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.IndustrialCard
import com.example.ui.components.shareTextContent
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning

@Composable
fun LoginScreen(
  workshopName: String,
  language: AppLanguage,
  onSetLanguage: (AppLanguage) -> Unit,
  employees: List<EmployeeEntity>,
  timesheets: List<TimesheetEntryEntity> = emptyList(),
  nowMillis: Long = System.currentTimeMillis(),
  serverUrl: String = "",
  syncState: SyncStateKind = SyncStateKind.LOCAL,
  lastEmployeeId: String?,
  loginError: String?,
  onClearError: () -> Unit,
  onLogin: (employeeId: String, pin: String) -> Unit,
  onApplyQrPairing: (String) -> Boolean,
  onSyncNow: () -> Unit = {},
  onRegisterNewEmployee: (
    fullName: String,
    desiredRole: UserRole,
    telegramId: String,
    comment: String,
    onJsonReady: (String) -> Unit,
  ) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var showAllEmployees by rememberSaveable { mutableStateOf(false) }

  val currentShift = remember(nowMillis / 60_000L, language) {
    ShiftScheduleHelper.resolveCurrentWorkshopShift(nowMillis, language)
  }
  val onShiftList = remember(employees, timesheets, currentShift) {
    ShiftScheduleHelper.employeesOnShift(employees, timesheets, currentShift)
  }
  val allActiveEmployees = remember(employees) { employees.filter { it.isActive } }
  val displayedEmployees = if (showAllEmployees) allActiveEmployees else onShiftList

  var selectedEmployeeId by remember(displayedEmployees, lastEmployeeId) {
    mutableStateOf(
      displayedEmployees.firstOrNull { it.id == lastEmployeeId }?.id
        ?: displayedEmployees.firstOrNull()?.id
        ?: ""
    )
  }
  LaunchedEffect(displayedEmployees) {
    if (displayedEmployees.none { it.id == selectedEmployeeId }) {
      selectedEmployeeId =
        displayedEmployees.firstOrNull { it.id == lastEmployeeId }?.id
          ?: displayedEmployees.firstOrNull()?.id
          ?: ""
    }
  }

  var pin by remember { mutableStateOf("") }
  var showRegisterDialog by remember { mutableStateOf(false) }
  var showQrScannerDialog by remember { mutableStateOf(false) }

  LaunchedEffect(loginError) {
    if (loginError != null) {
      pin = ""
    }
  }

  val context = LocalContext.current
  var pendingExportJson by remember { mutableStateOf<String?>(null) }
  val createRegFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      val content = pendingExportJson
      if (uri != null && content != null) {
        context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
      }
      pendingExportJson = null
    }

  val serverHost = remember(serverUrl) {
    serverUrl.removePrefix("https://").removePrefix("http://").substringBefore("/").trim()
  }

  Box(
    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 560.dp)
          .verticalScroll(rememberScrollState())
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Compact Hero Banner with active workshop shift badge
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(108.dp)
            .clip(RoundedCornerShape(16.dp)),
      ) {
        Image(
          painter = painterResource(id = R.drawable.cnc_workshop_hero_1798409173383),
          contentDescription = "Цех ЧПУ",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Black.copy(alpha = 0.25f), Color(0xFF0B1017).copy(alpha = 0.90f))
                )
              )
        )
        // Language toggle badge in hero top-right corner
        Row(
          modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          AppLanguage.entries.forEach { langOpt ->
            val active = langOpt == language
            Box(
              modifier =
                Modifier.minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(99.dp))
                  .background(if (active) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.50f))
                  .clickable { onSetLanguage(langOpt) }
                  .padding(horizontal = 10.dp, vertical = 5.dp)
                  .testTag("login_lang_${langOpt.code}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = langOpt.code.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
              )
            }
          }
        }
        // Active shift pill in hero top-left
        Surface(
          shape = RoundedCornerShape(99.dp),
          color =
            if (currentShift.isNight) Color(0xFF1E293B).copy(alpha = 0.88f)
            else Color(0xFFF59E0B).copy(alpha = 0.90f),
          modifier = Modifier.align(Alignment.TopStart).padding(8.dp).testTag("login_shift_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = if (currentShift.isNight) Icons.Outlined.NightsStay else Icons.Outlined.WbSunny,
              contentDescription = null,
              tint = if (currentShift.isNight) Color(0xFF93C5FD) else Color(0xFF111827),
              modifier = Modifier.size(13.dp),
            )
            Text(
              text = currentShift.bannerLabel(),
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = if (currentShift.isNight) Color.White else Color(0xFF111827),
              maxLines = 1,
            )
          }
        }
        Column(
          modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
          Text(
            text = "CNC Plus WPA",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
          )
          Text(
            text = workshopName,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Spacer(Modifier.height(8.dp))

      // On-shift header row + subtle "Все" toggle so off-shift Admin is never locked out
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (showAllEmployees) {
              if (uk) "Усі співробітники (${allActiveEmployees.size})"
              else "Все сотрудники (${allActiveEmployees.size})"
            } else {
              if (uk) "На зміні ${currentShift.shortCode} (${onShiftList.size})"
              else "На смене ${currentShift.shortCode} (${onShiftList.size})"
            },
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (allActiveEmployees.size > onShiftList.size || showAllEmployees) {
          TextButton(
            onClick = { showAllEmployees = !showAllEmployees },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            modifier = Modifier.heightIn(min = 48.dp).testTag("login_shift_filter_toggle"),
          ) {
            Text(
              text =
                if (showAllEmployees) {
                  if (uk) "Тільки зміна" else "Только смена"
                } else {
                  if (uk) "Показати всіх (${allActiveEmployees.size})" else "Показать всех (${allActiveEmployees.size})"
                },
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
            )
          }
        }
      }

      if (displayedEmployees.isEmpty()) {
        IndustrialCard(modifier = Modifier.fillMaxWidth()) {
          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text =
                if (uk) "На зміні ${currentShift.shortCode} немає призначених працівників"
                else "На смене ${currentShift.shortCode} нет назначенных сотрудников",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = { showAllEmployees = true },
              modifier = Modifier.heightIn(min = 48.dp).testTag("login_show_all_empty_btn"),
            ) {
              Text(if (uk) "Показати всіх" else "Показать всех")
            }
          }
        }
      } else {
        LazyRow(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          contentPadding = PaddingValues(vertical = 2.dp),
        ) {
          items(displayedEmployees, key = { it.id }) { emp ->
            val selected = emp.id == selectedEmployeeId
            val resolvedShift = remember(emp, timesheets, currentShift.shiftDateIso) {
              val dateKey = if (currentShift.isNight) currentShift.shiftDateIso else currentShift.todayIso
              ShiftScheduleHelper.resolveEmployeeShift(emp, timesheets, dateKey).shiftLabel
                .ifBlank { ShiftBrigade.fromCode(emp.shiftType).shortCode }
            }
            Surface(
              modifier =
                Modifier.testTag("employee_pick_${emp.id}")
                  .clip(RoundedCornerShape(12.dp))
                  .clickable {
                    selectedEmployeeId = emp.id
                    pin = ""
                    onClearError()
                  },
              shape = RoundedCornerShape(12.dp),
              color =
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
              border =
                BorderStroke(
                  width = if (selected) 1.5.dp else 1.dp,
                  color = if (selected) MaterialTheme.colorScheme.primary else LocalCncColors.current.cardBorder,
                ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier.size(30.dp)
                      .clip(CircleShape)
                      .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                      ),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.Badge,
                    contentDescription = null,
                    tint =
                      if (selected) MaterialTheme.colorScheme.onPrimary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Spacer(Modifier.width(8.dp))
                Column {
                  Text(
                    text = emp.fullName,
                    style = MaterialTheme.typography.titleSmall,
                    color =
                      if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                      else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = "${emp.roleEnum.localizedLabel(s.lang)} · $resolvedShift",
                    style = MaterialTheme.typography.labelSmall,
                    color =
                      if (selected) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(8.dp))

      // PIN keypad card (tighter vertical rhythm so everything fits cleanly above bottom edge)
      IndustrialCard {
        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
              imageVector = Icons.Outlined.Lock,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(15.dp),
            )
            Text(
              text = s.enterPin,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(4) { idx ->
              val filled = idx < pin.length
              Box(
                modifier =
                  Modifier.size(16.dp)
                    .clip(CircleShape)
                    .background(
                      if (filled) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.surfaceVariant
                    )
              )
            }
          }
          if (loginError != null) {
            Spacer(Modifier.height(6.dp))
            Text(
              text = loginError,
              style = MaterialTheme.typography.bodySmall,
              color = StatusAlarm,
            )
          }
          Spacer(Modifier.height(10.dp))

          // Tactile numeric keypad (52dp height per key — comfortably above 48dp min for gloved taps)
          val rows =
            listOf(
              listOf("1", "2", "3"),
              listOf("4", "5", "6"),
              listOf("7", "8", "9"),
              listOf("C", "0", "BACK"),
            )
          Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            rows.forEach { row ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                row.forEach { key ->
                  Surface(
                    modifier =
                      Modifier.weight(1f)
                        .height(52.dp)
                        .testTag("pin_key_$key")
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                          onClearError()
                          when (key) {
                            "C" -> pin = ""
                            "BACK" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                            else -> {
                              if (pin.length < 4) {
                                pin += key
                                if (pin.length == 4 && selectedEmployeeId.isNotEmpty()) {
                                  onLogin(selectedEmployeeId, pin)
                                }
                              }
                            }
                          }
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      if (key == "BACK") {
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.Backspace,
                          contentDescription = if (uk) "Видалити" else "Удалить",
                          tint = MaterialTheme.colorScheme.onSurface,
                        )
                      } else {
                        Text(
                          text = key,
                          fontFamily = MonoFontFamily,
                          fontSize = 21.sp,
                          fontWeight = FontWeight.SemiBold,
                          color = if (key == "C") StatusPaused else MaterialTheme.colorScheme.onSurface,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }

      Spacer(Modifier.height(8.dp))

      // Live QR sync status strip
      val statusTint =
        when (syncState) {
          SyncStateKind.SYNCED -> StatusRunning
          SyncStateKind.SYNCING -> MaterialTheme.colorScheme.primary
          SyncStateKind.OFFLINE_ERROR -> StatusAlarm
          SyncStateKind.LOCAL -> MaterialTheme.colorScheme.onSurfaceVariant
        }
      val statusIcon =
        when (syncState) {
          SyncStateKind.SYNCED -> Icons.Outlined.CloudDone
          SyncStateKind.SYNCING -> Icons.Outlined.Sync
          SyncStateKind.OFFLINE_ERROR -> Icons.Outlined.CloudOff
          SyncStateKind.LOCAL -> Icons.Outlined.QrCodeScanner
        }
      val statusText =
        when {
          serverHost.isBlank() ->
            if (uk) "Локальний режим · відскануйте QR сервера"
            else "Локальный режим · отсканируйте QR сервера"
          syncState == SyncStateKind.SYNCING ->
            if (uk) "Синхронізація з $serverHost…" else "Синхронизация с $serverHost…"
          syncState == SyncStateKind.SYNCED ->
            if (uk) "Підключено до $serverHost" else "Подключено к $serverHost"
          syncState == SyncStateKind.OFFLINE_ERROR ->
            if (uk) "Немає зв'язку з $serverHost" else "Нет связи с $serverHost"
          else -> serverHost
        }
      Surface(
        color = statusTint.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        modifier =
          Modifier.fillMaxWidth()
            .then(
              if (serverHost.isNotBlank()) Modifier.clickable { onSyncNow() }
              else Modifier
            )
            .testTag("login_server_status"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(statusIcon, contentDescription = null, tint = statusTint, modifier = Modifier.size(16.dp))
          Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = statusTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (serverHost.isNotBlank()) {
            Text(
              text = if (uk) "Оновити" else "Обновить",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
              color = statusTint,
            )
          }
        }
      }

      Spacer(Modifier.height(6.dp))

      // Primary actions: QR server scan (full flow) & New employee request (no paste-link button)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = { showQrScannerDialog = true },
          modifier = Modifier.weight(1.25f).height(48.dp).testTag("login_qr_scan_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
          Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (uk) "Скан QR сервера" else "Скан QR сервера", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(
          onClick = { showRegisterDialog = true },
          modifier = Modifier.weight(0.75f).height(48.dp).testTag("new_employee_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (uk) "Новий" else "Новый", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }

  if (showQrScannerDialog) {
    BackHandler { showQrScannerDialog = false }
    BarcodeScannerDialog(
      title = if (uk) "Синхронізація по QR" else "Синхронизация по QR",
      hint =
        if (uk) "Наведіть камеру на QR-код сервера у налаштуваннях адміністратора — підключення і синхронізація запускаються автоматично"
        else "Наведите камеру на QR-код сервера в настройках администратора — подключение и синхронизация запустятся автоматически",
      onDismiss = { showQrScannerDialog = false },
      onCodeScanned = { code ->
        showQrScannerDialog = false
        onApplyQrPairing(code)
      },
    )
  }

  if (showRegisterDialog) {
    BackHandler { showRegisterDialog = false }
    RegistrationDialog(
      onDismiss = { showRegisterDialog = false },
      onSubmit = { name, role, tgId, comment, useFileSave ->
        onRegisterNewEmployee(name, role, tgId, comment) { json ->
          showRegisterDialog = false
          if (useFileSave) {
            pendingExportJson = json
            val safeName = name.lowercase().replace(Regex("[^a-zа-я0-9]+"), "_").take(24)
            createRegFileLauncher.launch("cnc_employee_${safeName}.json")
          } else {
            shareTextContent(context, "Заявка сотрудника CNC Plus WPA", json)
          }
        }
      },
    )
  }
}

@Composable
private fun RegistrationDialog(
  onDismiss: () -> Unit,
  onSubmit: (String, UserRole, String, String, Boolean) -> Unit,
) {
  val s = LocalStrings.current
  var fullName by remember { mutableStateOf("") }
  var role by remember { mutableStateOf(UserRole.OPERATOR) }
  var telegramId by remember { mutableStateOf("") }
  var comment by remember { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(s.regTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text(
          text = s.regHint,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
          value = fullName,
          onValueChange = { fullName = it },
          label = { Text(s.fullNameLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("reg_name_input"),
        )
        Text(s.desiredRoleLabel, style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(UserRole.entries.filter { it != UserRole.ADMIN }) { r ->
            FilterChip(
              selected = role == r,
              onClick = { role = r },
              label = { Text(r.localizedLabel(s.lang), maxLines = 1, overflow = TextOverflow.Ellipsis) },
              modifier = Modifier.testTag("reg_role_${r.name.lowercase()}"),
            )
          }
        }
        OutlinedTextField(
          value = telegramId,
          onValueChange = { telegramId = it.filter { ch -> ch.isDigit() || ch == '-' } },
          label = { Text(s.tgIdCmdLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = comment,
          onValueChange = { comment = it },
          label = { Text(s.commentMachinesLabel) },
          modifier = Modifier.fillMaxWidth(),
          maxLines = 2,
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSubmit(fullName, role, telegramId, comment, true) },
        enabled = fullName.isNotBlank(),
        modifier = Modifier.testTag("reg_save_file_button"),
      ) {
        Text(s.saveFileBtn)
      }
    },
    dismissButton = {
      Row {
        TextButton(
          onClick = { onSubmit(fullName, role, telegramId, comment, false) },
          enabled = fullName.isNotBlank(),
        ) {
          Text(s.share)
        }
        TextButton(onClick = onDismiss) { Text(s.cancel) }
      }
    },
  )
}

@Composable
fun MandatoryPinChangeDialog(
  employeeName: String,
  onConfirmChange: (String) -> Unit,
) {
  val s = LocalStrings.current
  var pin1 by remember { mutableStateOf("") }
  var pin2 by remember { mutableStateOf("") }
  val valid =
    pin1.length in 4..8 &&
      pin1.all { it.isDigit() } &&
      pin1 != "0000" &&
      pin1 == pin2

  AlertDialog(
    onDismissRequest = { /* Mandatory factory PIN change cannot be dismissed */ },
    icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StatusPaused) },
    title = { Text(s.mandatoryPinTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "$employeeName, ${s.mandatoryPinBodyPrefix}",
          style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedTextField(
          value = pin1,
          onValueChange = { pin1 = it.filter { c -> c.isDigit() }.take(8) },
          label = { Text(s.newPinLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("new_pin_input"),
        )
        OutlinedTextField(
          value = pin2,
          onValueChange = { pin2 = it.filter { c -> c.isDigit() }.take(8) },
          label = { Text(s.repeatPinLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("confirm_pin_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirmChange(pin1) },
        enabled = valid,
        modifier = Modifier.testTag("save_new_pin_button"),
      ) {
        Text(s.savePinBtn)
      }
    },
  )
}
