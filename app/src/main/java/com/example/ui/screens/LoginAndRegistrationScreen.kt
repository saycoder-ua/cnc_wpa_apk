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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.WarningAmber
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.UserRole
import com.example.data.localizedLabel
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.IndustrialCard
import com.example.ui.components.shareTextContent
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused

@Composable
fun LoginScreen(
  workshopName: String,
  language: AppLanguage,
  onSetLanguage: (AppLanguage) -> Unit,
  employees: List<EmployeeEntity>,
  lastEmployeeId: String?,
  loginError: String?,
  onClearError: () -> Unit,
  onLogin: (employeeId: String, pin: String) -> Unit,
  onApplyQrPairing: (String) -> Boolean,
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
  var selectedEmployeeId by remember(employees, lastEmployeeId) {
    mutableStateOf(
      employees.firstOrNull { it.id == lastEmployeeId }?.id
        ?: employees.firstOrNull()?.id
        ?: ""
    )
  }
  var pin by remember { mutableStateOf("") }
  var showRegisterDialog by remember { mutableStateOf(false) }
  var showQrPairingDialog by remember { mutableStateOf(false) }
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

  Box(
    modifier =
      Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .widthIn(max = 560.dp)
          .verticalScroll(rememberScrollState())
          .statusBarsPadding()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Hero Banner
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(20.dp)),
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
                  listOf(Color.Black.copy(alpha = 0.2f), Color(0xFF0B1017).copy(alpha = 0.88f))
                )
              )
        )
        // Language toggle badge in hero corner
        Row(
          modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AppLanguage.entries.forEach { langOpt ->
            val active = langOpt == language
            Surface(
              shape = RoundedCornerShape(99.dp),
              color = if (active) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
              modifier = Modifier.clickable { onSetLanguage(langOpt) }.testTag("login_lang_${langOpt.code}"),
            ) {
              Text(
                text = langOpt.code.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
        Column(
          modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
        ) {
          Text(
            text = "CNC Plus WPA",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
          )
          Text(
            text = "$workshopName · ${s.loginSubtitle}",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1),
          )
        }
      }

      Spacer(Modifier.height(16.dp))

      // Employee selector
      Text(
        text = s.pickEmployee,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
      )

      LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 2.dp),
      ) {
        items(employees.filter { it.isActive }, key = { it.id }) { emp ->
          val selected = emp.id == selectedEmployeeId
          Surface(
            modifier =
              Modifier.testTag("employee_pick_${emp.id}")
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                  selectedEmployeeId = emp.id
                  pin = ""
                  onClearError()
                },
            shape = RoundedCornerShape(14.dp),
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
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier.size(34.dp)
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
                  modifier = Modifier.size(18.dp),
                )
              }
              Spacer(Modifier.width(10.dp))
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
                  text = emp.roleEnum.localizedLabel(s.lang),
                  style = MaterialTheme.typography.labelSmall,
                  color =
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))

      // PIN indicator dots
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
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = s.enterPin,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(4) { idx ->
              val filled = idx < pin.length
              Box(
                modifier =
                  Modifier.size(18.dp)
                    .clip(CircleShape)
                    .background(
                      if (filled) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.surfaceVariant
                    )
              )
            }
          }
          if (loginError != null) {
            Spacer(Modifier.height(10.dp))
            Text(
              text = loginError,
              style = MaterialTheme.typography.bodySmall,
              color = StatusAlarm,
            )
          }
          Spacer(Modifier.height(16.dp))

          // Tactile numeric keypad (min 56dp height per key for gloved taps)
          val rows =
            listOf(
              listOf("1", "2", "3"),
              listOf("4", "5", "6"),
              listOf("7", "8", "9"),
              listOf("C", "0", "BACK"),
            )
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                row.forEach { key ->
                  Surface(
                    modifier =
                      Modifier.weight(1f)
                        .height(58.dp)
                        .testTag("pin_key_$key")
                        .clip(RoundedCornerShape(14.dp))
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
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      if (key == "BACK") {
                        Icon(
                          imageVector = Icons.AutoMirrored.Filled.Backspace,
                          contentDescription = "Удалить",
                          tint = MaterialTheme.colorScheme.onSurface,
                        )
                      } else {
                        Text(
                          text = key,
                          fontFamily = MonoFontFamily,
                          fontSize = 22.sp,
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

      Spacer(Modifier.height(14.dp))

      OutlinedButton(
        onClick = { showRegisterDialog = true },
        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("new_employee_button"),
        shape = RoundedCornerShape(14.dp),
      ) {
        Icon(Icons.Outlined.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(s.newEmployeeBtn)
      }

      Spacer(Modifier.height(8.dp))

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = { showQrScannerDialog = true },
          modifier = Modifier.weight(1.2f).height(50.dp).testTag("login_qr_scan_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Icon(Icons.Outlined.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(if (uk) "Скан QR сервера" else "Скан QR сервера", maxLines = 1)
        }
        OutlinedButton(
          onClick = { showQrPairingDialog = true },
          modifier = Modifier.weight(0.8f).height(50.dp).testTag("login_qr_pair_button"),
          shape = RoundedCornerShape(14.dp),
        ) {
          Text(if (uk) "Вставити лінк" else "Вставить линк", maxLines = 1)
        }
      }
    }
  }

  if (showQrScannerDialog) {
    BackHandler { showQrScannerDialog = false }
    BarcodeScannerDialog(
      title = if (uk) "Сканування QR сервера" else "Сканирование QR сервера",
      hint =
        if (uk) "Наведіть камеру на QR-код у налаштуваннях адміністратора"
        else "Наведите камеру на QR-код в настройках администратора",
      onDismiss = { showQrScannerDialog = false },
      onCodeScanned = { code ->
        showQrScannerDialog = false
        onApplyQrPairing(code)
      },
    )
  }

  if (showQrPairingDialog) {
    BackHandler { showQrPairingDialog = false }
    var rawLink by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showQrPairingDialog = false },
      title = { Text(if (uk) "Швидка прив'язка сервера" else "Быстрая привязка сервера") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text =
              if (uk) "Вставте посилання cncwpa://pair?... або HTTPS/LAN адресу сервера. PIN-коди ніколи не передаються в QR."
              else "Вставьте ссылку cncwpa://pair?... или HTTPS/LAN адрес сервера. PIN-коды никогда не передаются в QR.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = rawLink,
            onValueChange = { rawLink = it },
            label = { Text("cncwpa://pair?server=...") },
            modifier = Modifier.fillMaxWidth().testTag("qr_pair_input"),
            maxLines = 3,
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (onApplyQrPairing(rawLink)) {
              showQrPairingDialog = false
            }
          },
          enabled = rawLink.isNotBlank(),
          modifier = Modifier.testTag("qr_pair_apply_btn"),
        ) {
          Text(if (uk) "Підключити" else "Подключить")
        }
      },
      dismissButton = { TextButton(onClick = { showQrPairingDialog = false }) { Text(s.cancel) } },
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
