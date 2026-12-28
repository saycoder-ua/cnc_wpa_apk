package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.SosAlertEntity
import com.example.data.SosCategory
import com.example.data.SosStatus
import com.example.data.UserRole
import com.example.data.localizedLabel
import com.example.domain.FormatUtils
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.sosStatusColor
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSetup

@Composable
fun SosScreen(
  machines: List<MachineEntity>,
  sosAlerts: List<SosAlertEntity>,
  nowMillis: Long,
  canUseSos: Boolean,
  canAcceptSos: Boolean,
  userRole: UserRole,
  onCreateSos: (machineId: String, category: SosCategory, message: String) -> Unit,
  onAcceptSos: (SosAlertEntity) -> Unit,
  onResolveSos: (SosAlertEntity) -> Unit,
) {
  val s = LocalStrings.current
  var selectedMachineId by remember(machines) { mutableStateOf(machines.firstOrNull()?.id.orEmpty()) }
  var selectedCategory by remember { mutableStateOf(SosCategory.SETTER) }
  var message by remember { mutableStateOf("") }

  val openCount = sosAlerts.count { it.statusEnum == SosStatus.OPEN }
  val avgReactionSec =
    remember(sosAlerts) {
      val measured = sosAlerts.mapNotNull { it.responseTimeSec }
      if (measured.isEmpty()) 0L else measured.average().toLong()
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Summary Metrics
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IndustrialCard(modifier = Modifier.weight(1f)) {
          Text(s.openCalls, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(4.dp))
          MonoValue(
            text = openCount.toString(),
            color = if (openCount > 0) StatusAlarm else StatusRunning,
            fontSizeSp = 24,
          )
        }
        IndustrialCard(modifier = Modifier.weight(1f)) {
          Text(s.avgReaction, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Spacer(Modifier.height(4.dp))
          MonoValue(
            text = if (avgReactionSec > 0) FormatUtils.formatDurationShortSec(avgReactionSec, s.lang) else "—",
            color = MaterialTheme.colorScheme.primary,
            fontSizeSp = 18,
          )
        }
      }
    }

    // Call Help Panel
    if (canUseSos || userRole == UserRole.ADMIN) {
      item {
        IndustrialCard {
          SectionHeader(title = s.sosPanelTitle, subtitle = s.sosPanelSubtitle)
          Spacer(Modifier.height(8.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(machines, key = { it.id }) { m ->
              FilterChip(
                selected = selectedMachineId == m.id,
                onClick = { selectedMachineId = m.id },
                label = { Text(m.code) },
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SosCategoryCard(
                category = SosCategory.SETTER,
                icon = Icons.Outlined.Engineering,
                accent = StatusAlarm,
                selected = selectedCategory == SosCategory.SETTER,
                onClick = { selectedCategory = SosCategory.SETTER },
                modifier = Modifier.weight(1f),
              )
              SosCategoryCard(
                category = SosCategory.TOOL,
                icon = Icons.Outlined.Build,
                accent = StatusPaused,
                selected = selectedCategory == SosCategory.TOOL,
                onClick = { selectedCategory = SosCategory.TOOL },
                modifier = Modifier.weight(1f),
              )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SosCategoryCard(
                category = SosCategory.MATERIAL,
                icon = Icons.Outlined.Inventory2,
                accent = MaterialTheme.colorScheme.primary,
                selected = selectedCategory == SosCategory.MATERIAL,
                onClick = { selectedCategory = SosCategory.MATERIAL },
                modifier = Modifier.weight(1f),
              )
              SosCategoryCard(
                category = SosCategory.QC,
                icon = Icons.Outlined.Verified,
                accent = StatusSetup,
                selected = selectedCategory == SosCategory.QC,
                onClick = { selectedCategory = SosCategory.QC },
                modifier = Modifier.weight(1f),
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            label = { Text(s.problemOptional) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("sos_message_input"),
          )
          Spacer(Modifier.height(10.dp))
          Button(
            onClick = {
              if (selectedMachineId.isNotEmpty()) {
                onCreateSos(selectedMachineId, selectedCategory, message)
                message = ""
              }
            },
            colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("send_sos_button"),
            shape = RoundedCornerShape(14.dp),
            enabled = selectedMachineId.isNotEmpty(),
          ) {
            Text("${s.sendSosPrefix} · ${selectedCategory.localizedLabel(s.lang).uppercase()}", fontWeight = FontWeight.Bold)
          }
        }
      }
    }

    // Active & History List
    item {
      SectionHeader(title = s.callsLogTitle, subtitle = s.callsLogSubtitle)
    }

    if (sosAlerts.isEmpty()) {
      item {
        IndustrialCard {
          Text(s.noCallsYet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    } else {
      items(sosAlerts, key = { it.id }) { alert ->
        SosAlertItemCard(
          alert = alert,
          nowMillis = nowMillis,
          canAccept = canAcceptSos || userRole == UserRole.ADMIN,
          onAccept = { onAcceptSos(alert) },
          onResolve = { onResolveSos(alert) },
        )
      }
    }

    item { Spacer(Modifier.height(16.dp)) }
  }
}

@Composable
private fun SosCategoryCard(
  category: SosCategory,
  icon: ImageVector,
  accent: Color,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val s = LocalStrings.current
  Surface(
    modifier = modifier.height(78.dp).clickable(onClick = onClick).testTag("sos_cat_${category.name.lowercase()}"),
    shape = RoundedCornerShape(14.dp),
    color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) accent else LocalCncColors.current.cardBorder),
  ) {
    Column(
      modifier = Modifier.fillMaxSize().padding(10.dp),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
      Text(
        text = category.localizedLabel(s.lang),
        style = MaterialTheme.typography.labelLarge,
        color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun SosAlertItemCard(
  alert: SosAlertEntity,
  nowMillis: Long,
  canAccept: Boolean,
  onAccept: () -> Unit,
  onResolve: () -> Unit,
) {
  val s = LocalStrings.current
  val statusColor = sosStatusColor(alert.statusEnum)
  val bg =
    when (alert.statusEnum) {
      SosStatus.OPEN -> LocalCncColors.current.alarmBg
      SosStatus.ACCEPTED -> LocalCncColors.current.pausedBg
      SosStatus.RESOLVED -> LocalCncColors.current.runningBg
    }
  val waitSec =
    if (alert.responseTimeSec != null) alert.responseTimeSec
    else ((nowMillis - alert.createdAt) / 1000L).coerceAtLeast(0L)

  IndustrialCard(borderColor = if (alert.statusEnum == SosStatus.OPEN) StatusAlarm else null) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      StatusPill(
        label = "${alert.categoryEnum.localizedLabel(s.lang)} · ${alert.statusEnum.localizedLabel(s.lang)}",
        color = statusColor,
        backgroundColor = bg,
        pulsing = alert.statusEnum == SosStatus.OPEN,
      )
      MonoValue(
        text = if (alert.responseTimeSec != null) "${s.reactionPrefix}: ${FormatUtils.formatDurationShortSec(waitSec, s.lang)}" else FormatUtils.formatDurationShortSec(waitSec, s.lang),
        color = statusColor,
        fontSizeSp = 12,
      )
    }
    Spacer(Modifier.height(8.dp))
    Text(text = alert.machineName, style = MaterialTheme.typography.titleSmall)
    if (alert.message.isNotBlank()) {
      Text(text = alert.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = "${s.calledBy}: ${alert.requestedByName} · ${FormatUtils.formatDateTime(alert.createdAt)}",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (alert.acceptedByName != null) {
      Text(
        text = "${s.adminDashAcceptedBy}: ${alert.acceptedByName} (${FormatUtils.formatTime(alert.acceptedAt ?: 0L)})",
        style = MaterialTheme.typography.labelSmall,
        color = StatusRunning,
      )
    }
    if (alert.statusEnum != SosStatus.RESOLVED) {
      Spacer(Modifier.height(10.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (alert.statusEnum == SosStatus.OPEN && canAccept) {
          Button(
            onClick = onAccept,
            colors = ButtonDefaults.buttonColors(containerColor = StatusPaused),
            modifier = Modifier.height(48.dp).testTag("accept_sos_${alert.id}"),
          ) {
            Text(s.acceptBtn, fontWeight = FontWeight.Bold)
          }
        }
        OutlinedButton(
          onClick = onResolve,
          modifier = Modifier.height(48.dp).testTag("resolve_sos_${alert.id}"),
        ) {
          Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(s.resolveBtn)
        }
      }
    }
  }
}
