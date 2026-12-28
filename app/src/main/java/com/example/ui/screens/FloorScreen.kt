package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DowntimeCatalog
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.MachineStatus
import com.example.data.SosAlertEntity
import com.example.data.SosStatus
import com.example.data.UserRole
import com.example.data.labelFor
import com.example.data.localizedLabel
import com.example.data.localizedShort
import com.example.domain.FormatUtils
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.machineStatusBg
import com.example.ui.components.machineStatusColor
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning

@Composable
fun FloorScreen(
  workshopName: String,
  machines: List<MachineEntity>,
  sosAlerts: List<SosAlertEntity>,
  nowMillis: Long,
  userRole: UserRole,
  canAcceptSos: Boolean,
  onAcceptSos: (SosAlertEntity) -> Unit,
  onOpenSosTab: () -> Unit,
  onOpenMachinesTab: () -> Unit,
  onPauseAllConfirm: () -> Unit,
  onSyncClick: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == com.example.data.AppLanguage.UK
  var showPauseAllDialog by remember { mutableStateOf(false) }
  var selectedWorkshop by remember { mutableStateOf<String?>(null) }

  val workshops = remember(machines) {
    machines.map { it.workshop.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val visibleMachines = remember(machines, selectedWorkshop) {
    if (selectedWorkshop == null) machines else machines.filter { it.workshop == selectedWorkshop }
  }
  val visibleMachineIds = remember(visibleMachines) { visibleMachines.map { it.id }.toSet() }

  val runningCount = visibleMachines.count { it.statusEnum == MachineStatus.RUNNING }
  val stoppedCount = visibleMachines.count { it.statusEnum == MachineStatus.PAUSED || it.statusEnum == MachineStatus.ALARM }
  val totalScrap = visibleMachines.sumOf { it.scrapQty }
  val totalDone = visibleMachines.sumOf { it.completedQty }
  val openSos = sosAlerts.filter { it.statusEnum == SosStatus.OPEN && (selectedWorkshop == null || visibleMachineIds.contains(it.machineId)) }
  val utilization = if (visibleMachines.isEmpty()) 0f else runningCount.toFloat() / visibleMachines.size.toFloat()

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Workshop filter strip
    if (workshops.size > 1) {
      item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          item {
            FilterChip(
              selected = selectedWorkshop == null,
              onClick = { selectedWorkshop = null },
              label = { Text(if (uk) "Усі цехи" else "Все цеха") },
              modifier = Modifier.testTag("floor_workshop_all"),
            )
          }
          items(workshops) { ws ->
            FilterChip(
              selected = selectedWorkshop == ws,
              onClick = { selectedWorkshop = ws },
              label = { Text(ws) },
              modifier = Modifier.testTag("floor_workshop_${ws.replace(" ", "_")}"),
            )
          }
        }
      }
    }
    // Active SOS urgent banner
    if (openSos.isNotEmpty()) {
      item {
        val alert = openSos.first()
        val waitSec = ((nowMillis - alert.createdAt) / 1000L).coerceAtLeast(0L)
        Surface(
          modifier = Modifier.fillMaxWidth().testTag("floor_sos_banner"),
          shape = RoundedCornerShape(16.dp),
          color = LocalCncColors.current.alarmBg,
          border = BorderStroke(1.5.dp, StatusAlarm),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              StatusPill(
                label = "SOS · ${alert.categoryEnum.localizedLabel(s.lang).uppercase()}",
                color = StatusAlarm,
                backgroundColor = StatusAlarm.copy(alpha = 0.16f),
                pulsing = true,
              )
              MonoValue(
                text = FormatUtils.formatDurationShortSec(waitSec, s.lang),
                color = StatusAlarm,
                fontSizeSp = 14,
              )
            }
            Spacer(Modifier.height(8.dp))
            Text(
              text = alert.machineName,
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (alert.message.isNotBlank()) {
              Text(
                text = alert.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (canAcceptSos || userRole == UserRole.ADMIN) {
                Button(
                  onClick = { onAcceptSos(alert) },
                  colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
                  modifier = Modifier.height(48.dp).testTag("floor_sos_accept_button"),
                ) {
                  Text(s.acceptBtn, fontWeight = FontWeight.Bold)
                }
              }
              OutlinedButton(
                onClick = onOpenSosTab,
                modifier = Modifier.height(48.dp),
              ) {
                Text("${s.all} SOS (${openSos.size})")
              }
            }
          }
        }
      }
    }

    // Workshop Utilization Hero Banner
    item {
      Box(
        modifier = Modifier.fillMaxWidth().height(126.dp).clip(RoundedCornerShape(18.dp)),
      ) {
        Image(
          painter = painterResource(id = R.drawable.cnc_workshop_hero_1798409173383),
          contentDescription = "Панорама цеха",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.horizontalGradient(
                  listOf(Color(0xFF090E16).copy(alpha = 0.92f), Color(0xFF090E16).copy(alpha = 0.55f))
                )
              )
        )
        Row(
          modifier = Modifier.fillMaxSize().padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = workshopName,
              style = MaterialTheme.typography.titleLarge,
              color = Color.White,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = "${s.ofMachinesPrefix} $runningCount / ${visibleMachines.size} ${s.inWorkMachines}",
              style = MaterialTheme.typography.bodySmall,
              color = Color(0xFFCBD5E1),
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = "${s.doneParts}: $totalDone ${s.pcs} · ${s.scrapKpi}: $totalScrap ${s.pcs}",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = Color(0xFF38BDF8),
            )
          }
          // Custom utilization gauge arc
          Box(modifier = Modifier.size(76.dp), contentAlignment = Alignment.Center) {
            val trackColor = Color.White.copy(alpha = 0.18f)
            val arcColor = when {
              utilization >= 0.65f -> StatusRunning
              utilization >= 0.35f -> StatusPaused
              else -> StatusAlarm
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
              drawArc(
                color = trackColor,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
              )
              drawArc(
                color = arcColor,
                startAngle = 140f,
                sweepAngle = 260f * utilization,
                useCenter = false,
                style = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round),
              )
            }
            Text(
              text = "${(utilization * 100).toInt()}%",
              fontFamily = MonoFontFamily,
              fontWeight = FontWeight.Bold,
              fontSize = 15.sp,
              color = Color.White,
            )
          }
        }
      }
    }

    // KPI Summary Strip
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        KpiTile(s.runningKpi, runningCount.toString(), StatusRunning, Modifier.weight(1f))
        KpiTile(s.stoppedKpi, stoppedCount.toString(), StatusPaused, Modifier.weight(1f))
        KpiTile(s.scrapKpi, totalScrap.toString(), StatusAlarm, Modifier.weight(1f))
        KpiTile("SOS", openSos.size.toString(), if (openSos.isNotEmpty()) StatusAlarm else MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
      }
    }

    // Quick Action Row
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onOpenSosTab,
          colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
          modifier = Modifier.weight(1f).height(48.dp).testTag("quick_sos_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Outlined.ReportProblem, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text("SOS", maxLines = 1)
        }
        if (userRole == UserRole.ADMIN) {
          OutlinedButton(
            onClick = { showPauseAllDialog = true },
            modifier = Modifier.weight(1.25f).height(48.dp).testTag("pause_all_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp),
          ) {
            Icon(Icons.Outlined.PauseCircle, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.pauseAll, maxLines = 1)
          }
        }
        OutlinedButton(
          onClick = onSyncClick,
          modifier = Modifier.weight(1f).height(48.dp).testTag("floor_sync_button"),
          shape = RoundedCornerShape(12.dp),
          contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
          Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(6.dp))
          Text(s.syncShort, maxLines = 1)
        }
      }
    }

    // Compact live Andon grid
    item {
      SectionHeader(
        title = s.equipmentStatus,
        subtitle = s.tapTileHint,
        trailing = {
          TextButton(onClick = onOpenMachinesTab) { Text(s.allArrow) }
        },
      )
    }

    val rows = visibleMachines.chunked(2)
    items(rows.size) { rowIndex ->
      val pair = rows[rowIndex]
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        pair.forEach { m ->
          FloorMachineTile(
            machine = m,
            nowMillis = nowMillis,
            onClick = onOpenMachinesTab,
            modifier = Modifier.weight(1f),
          )
        }
        if (pair.size == 1) {
          Spacer(Modifier.weight(1f))
        }
      }
    }

    item { Spacer(Modifier.height(12.dp)) }
  }

  if (showPauseAllDialog) {
    AlertDialog(
      onDismissRequest = { showPauseAllDialog = false },
      icon = { Icon(Icons.Outlined.PauseCircle, contentDescription = null, tint = StatusPaused) },
      title = { Text(s.pauseAllConfirmTitle) },
      text = { Text(s.pauseAllConfirmBody.format(runningCount)) },
      confirmButton = {
        Button(
          onClick = {
            showPauseAllDialog = false
            onPauseAllConfirm()
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusPaused),
          modifier = Modifier.testTag("confirm_pause_all_button"),
        ) {
          Text(s.stopAllBtn)
        }
      },
      dismissButton = { TextButton(onClick = { showPauseAllDialog = false }) { Text(s.cancel) } },
    )
  }
}

@Composable
private fun KpiTile(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, LocalCncColors.current.cardBorder),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MonoValue(text = value, color = accent, fontSizeSp = 20, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(2.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun FloorMachineTile(
  machine: MachineEntity,
  nowMillis: Long,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statusColor = machineStatusColor(machine.statusEnum)
  val statusBg = machineStatusBg(machine.statusEnum)
  val elapsed = machine.currentElapsedRunMillis(nowMillis)

  IndustrialCard(
    modifier = modifier.clickable(onClick = onClick).testTag("floor_tile_${machine.id}"),
    borderColor = if (machine.statusEnum == MachineStatus.ALARM) StatusAlarm else statusColor.copy(alpha = 0.4f),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = machine.code,
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onSurface,
      )
      StatusPill(
        label = machine.statusEnum.localizedShort(LocalStrings.current.lang),
        color = statusColor,
        backgroundColor = statusBg,
        pulsing = machine.statusEnum == MachineStatus.ALARM || machine.statusEnum == MachineStatus.RUNNING,
      )
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = machine.name,
      style = MaterialTheme.typography.titleSmall,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = machine.currentOrder.ifBlank { LocalStrings.current.noOrder },
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    MonoValue(
      text = FormatUtils.formatDurationHms(elapsed),
      color = statusColor,
      fontSizeSp = 15,
    )
    Spacer(Modifier.height(6.dp))
    LinearProgressIndicator(
      progress = { machine.orderProgressFraction },
      modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)),
      color = statusColor,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
      strokeCap = StrokeCap.Round,
    )
    Spacer(Modifier.height(4.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        text = "${machine.completedQty}/${machine.targetQty} ${LocalStrings.current.pcs}",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (machine.barStockEnabled && machine.barPartsRemaining <= 8) {
        Text(
          text = "${LocalStrings.current.barLabel}: ${machine.barPartsRemaining}",
          style = MaterialTheme.typography.labelSmall,
          color = if (machine.barPartsRemaining <= 2) StatusAlarm else StatusPaused,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
    if (machine.currentDowntimeReasonCode != null && machine.statusEnum != MachineStatus.RUNNING) {
      Spacer(Modifier.height(4.dp))
      Text(
        text = DowntimeCatalog.labelFor(machine.currentDowntimeReasonCode, LocalStrings.current.lang),
        style = MaterialTheme.typography.labelSmall,
        color = statusColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
