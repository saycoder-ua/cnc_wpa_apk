package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.DefectRecordEntity
import com.example.data.InventoryCategory
import com.example.data.InventoryItemEntity
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.QualityInspectionEntity
import com.example.domain.FormatUtils
import com.example.domain.MeasurementItem
import com.example.domain.MeasurementVerdict
import com.example.domain.QualityToleranceEngine
import com.example.ui.components.IndustrialCard
import com.example.ui.components.MonoValue
import com.example.ui.components.PhotoAttachmentControl
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.util.DefectPhotoStorage
import kotlinx.coroutines.launch

private enum class QualityTabMode { INSPECTIONS, DEFECTS }
private enum class VerdictFilter { ALL, PASS, WARN, FAIL }

@Composable
fun QualityScreen(
  machines: List<MachineEntity>,
  inspections: List<QualityInspectionEntity>,
  defects: List<DefectRecordEntity>,
  inventoryItems: List<InventoryItemEntity>,
  canInspectQuality: Boolean,
  canReportScrap: Boolean,
  onSaveInspection: (
    machine: MachineEntity,
    partCode: String,
    batchCode: String,
    operationName: String,
    toolRef: String,
    measurements: List<MeasurementItem>,
    note: String,
    photoPath: String,
    sendToTelegram: Boolean,
  ) -> Unit,
  onReportDefect: (
    machine: MachineEntity,
    qty: Int,
    reason: String,
    note: String,
    operationName: String,
    toolRef: String,
    photoPath: String,
    sendToTelegram: Boolean,
  ) -> Unit,
  onSendDefectPhotoTelegram: (DefectRecordEntity) -> Unit,
  onSendInspectionTelegram: (QualityInspectionEntity) -> Unit,
  onBuildQualityCsv: suspend () -> String,
  nowMillis: Long = System.currentTimeMillis(),
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var mode by remember { mutableStateOf(QualityTabMode.INSPECTIONS) }
  var verdictFilter by remember { mutableStateOf(VerdictFilter.ALL) }
  var selectedWorkshop by remember { mutableStateOf<String?>(null) }
  var showAddInspection by remember { mutableStateOf(false) }
  var preselectedMachineId by remember { mutableStateOf<String?>(null) }
  var showAddDefect by remember { mutableStateOf(false) }
  var previewPhotoPath by remember { mutableStateOf<String?>(null) }

  val runningOtkStatuses =
    remember(machines, inspections, nowMillis / 1000L, selectedWorkshop) {
      val all = QualityToleranceEngine.evaluateRunningMachinesOtk(machines, inspections, nowMillis)
      if (selectedWorkshop == null) all else all.filter { it.machine.workshop == selectedWorkshop }
    }

  val workshops = remember(machines) {
    machines.map { it.workshop.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
  }
  val toolSuggestions = remember(inventoryItems) {
    inventoryItems
      .filter {
        it.categoryEnum == InventoryCategory.INSERT ||
          it.categoryEnum == InventoryCategory.END_MILL ||
          it.categoryEnum == InventoryCategory.DRILL
      }
      .map { it.sku.ifBlank { it.name } }
      .distinct()
  }

  val filteredInspections = remember(inspections, verdictFilter, selectedWorkshop) {
    inspections.filter { q ->
      val wsOk = selectedWorkshop == null || q.workshop == selectedWorkshop
      val vOk =
        when (verdictFilter) {
          VerdictFilter.ALL -> true
          VerdictFilter.PASS -> q.verdict == "PASS"
          VerdictFilter.WARN -> q.verdict == "WARN"
          VerdictFilter.FAIL -> q.verdict == "FAIL"
        }
      wsOk && vOk
    }
  }
  val passCount = inspections.count { it.verdict == "PASS" }
  val failCount = inspections.count { it.verdict == "FAIL" }
  val passRatePct = if (inspections.isEmpty()) 100 else ((passCount.toFloat() / inspections.size) * 100).toInt()

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      val canCreateCurrent =
        if (mode == QualityTabMode.INSPECTIONS) canInspectQuality else canReportScrap
      if (machines.isNotEmpty() && canCreateCurrent) {
        FloatingActionButton(
          onClick = {
            if (mode == QualityTabMode.INSPECTIONS) {
              preselectedMachineId = null
              showAddInspection = true
            } else {
              showAddDefect = true
            }
          },
          containerColor = if (mode == QualityTabMode.INSPECTIONS) MaterialTheme.colorScheme.primary else StatusAlarm,
          contentColor = Color.White,
          modifier = Modifier.testTag("quality_add_fab"),
        ) {
          Icon(
            imageVector = Icons.Outlined.Add,
            contentDescription = if (uk) "Додати запис ОТК" else "Добавить запись ОТК",
          )
        }
      }
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPad ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPad)) {
      // Mode toggle + CSV export
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = mode == QualityTabMode.INSPECTIONS,
            onClick = { mode = QualityTabMode.INSPECTIONS },
            leadingIcon = { Icon(Icons.Outlined.FactCheck, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (uk) "Заміри (${inspections.size})" else "Замеры (${inspections.size})") },
            modifier = Modifier.testTag("quality_mode_inspections"),
          )
          FilterChip(
            selected = mode == QualityTabMode.DEFECTS,
            onClick = { mode = QualityTabMode.DEFECTS },
            leadingIcon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, modifier = Modifier.size(16.dp)) },
            label = { Text(if (uk) "Брак (${defects.size})" else "Брак (${defects.size})") },
            modifier = Modifier.testTag("quality_mode_defects"),
          )
        }
        IconButton(
          onClick = {
            scope.launch {
              val csv = onBuildQualityCsv()
              if (csv.isNotBlank()) {
                val title = if (uk) "Журнал ОТК CSV" else "Журнал ОТК CSV"
                val intent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "$title · CNC Plus WPA")
                    putExtra(Intent.EXTRA_TEXT, csv)
                  }
                context.startActivity(Intent.createChooser(intent, title))
              }
            }
          },
          modifier = Modifier.testTag("quality_export_csv_btn"),
        ) {
          Icon(
            Icons.Outlined.FileDownload,
            contentDescription = if (uk) "Експорт CSV" else "Экспорт CSV",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }

      // KPI Strip
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        QualityKpiBox(
          label = if (uk) "Перевірок" else "Проверок",
          value = inspections.size.toString(),
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f),
        )
        QualityKpiBox(
          label = if (uk) "Придатних" else "Годных",
          value = "$passRatePct%",
          color = if (passRatePct >= 85) StatusRunning else StatusPaused,
          modifier = Modifier.weight(1f),
        )
        QualityKpiBox(
          label = if (uk) "Брак / Відх." else "Брак / Откл.",
          value = failCount.toString(),
          color = if (failCount > 0) StatusAlarm else StatusRunning,
          modifier = Modifier.weight(1f),
        )
      }

      if (mode == QualityTabMode.INSPECTIONS) {
        // Verdict + Workshop Filters
        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          item {
            FilterChip(
              selected = verdictFilter == VerdictFilter.ALL,
              onClick = { verdictFilter = VerdictFilter.ALL },
              label = { Text(if (uk) "Усі" else "Все") },
            )
          }
          item {
            FilterChip(
              selected = verdictFilter == VerdictFilter.PASS,
              onClick = { verdictFilter = VerdictFilter.PASS },
              label = { Text(MeasurementVerdict.PASS.label(s.lang)) },
            )
          }
          item {
            FilterChip(
              selected = verdictFilter == VerdictFilter.WARN,
              onClick = { verdictFilter = VerdictFilter.WARN },
              label = { Text(MeasurementVerdict.WARN.label(s.lang)) },
            )
          }
          item {
            FilterChip(
              selected = verdictFilter == VerdictFilter.FAIL,
              onClick = { verdictFilter = VerdictFilter.FAIL },
              label = { Text(MeasurementVerdict.FAIL.label(s.lang)) },
            )
          }
          if (workshops.size > 1) {
            items(workshops) { ws ->
              FilterChip(
                selected = selectedWorkshop == ws,
                onClick = { selectedWorkshop = if (selectedWorkshop == ws) null else ws },
                label = { Text(ws) },
              )
            }
          }
        }

        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 72.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Running machines live OTK check timers (<1h green, 1–2h amber, >2h or never red)
          item(key = "otk_running_timers") {
            IndustrialCard(
              borderColor =
                when {
                  runningOtkStatuses.any { it.level == com.example.domain.OtkTimerLevel.OVERDUE } ->
                    StatusAlarm.copy(alpha = 0.5f)
                  runningOtkStatuses.any { it.level == com.example.domain.OtkTimerLevel.WARNING } ->
                    StatusPaused.copy(alpha = 0.45f)
                  else -> StatusRunning.copy(alpha = 0.4f)
                }
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text =
                    if (uk) "Верстати в роботі · таймер ОТК (${runningOtkStatuses.size})"
                    else "Станки в работе · таймер ОТК (${runningOtkStatuses.size})",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.weight(1f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = if (uk) "<1г зел · >2г черв" else "<1ч зел · >2ч крас",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.height(6.dp))
              if (runningOtkStatuses.isEmpty()) {
                Text(
                  text = if (uk) "Немає запущених верстатів" else "Нет запущенных станков",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  runningOtkStatuses.forEach { st ->
                    val timerColor =
                      when (st.level) {
                        com.example.domain.OtkTimerLevel.OK -> StatusRunning
                        com.example.domain.OtkTimerLevel.WARNING -> StatusPaused
                        com.example.domain.OtkTimerLevel.OVERDUE -> StatusAlarm
                      }
                    val timerText =
                      if (st.elapsedSinceCheckSec == null) {
                        if (uk) "Не перевірявся" else "Не проверялся"
                      } else {
                        FormatUtils.formatDurationHms(st.elapsedSinceCheckSec * 1000L)
                      }
                    Surface(
                      onClick = {
                        if (canInspectQuality) {
                          preselectedMachineId = st.machine.id
                          showAddInspection = true
                        }
                      },
                      enabled = canInspectQuality,
                      shape = RoundedCornerShape(10.dp),
                      color = timerColor.copy(alpha = 0.12f),
                      border = androidx.compose.foundation.BorderStroke(1.dp, timerColor.copy(alpha = 0.45f)),
                      modifier = Modifier.fillMaxWidth().testTag("otk_running_machine_${st.machine.id}"),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Column(modifier = Modifier.weight(1f)) {
                          Text(
                            text = "${st.machine.code} · ${st.machine.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                          Text(
                            text =
                              st.machine.currentOrder.ifBlank { st.machine.workshop } +
                                (st.lastInspectionAtMillis?.let {
                                  " · ${if (uk) "ост." else "посл."} ${FormatUtils.formatDateTime(it)}"
                                } ?: ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                          MonoValue(
                            text = timerText,
                            color = timerColor,
                            fontSizeSp = if (st.elapsedSinceCheckSec == null) 12 else 16,
                            fontWeight = FontWeight.Bold,
                          )
                          Text(
                            text =
                              when (st.level) {
                                com.example.domain.OtkTimerLevel.OK ->
                                  if (uk) "Норма (<1г)" else "Норма (<1ч)"
                                com.example.domain.OtkTimerLevel.WARNING ->
                                  if (uk) "Пора (1–2г)" else "Скоро (1–2ч)"
                                com.example.domain.OtkTimerLevel.OVERDUE ->
                                  if (uk) "Прострочено!" else "Просрочено!"
                              },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = timerColor,
                          )
                        }
                      }
                    }
                  }
                }
              }
            }
          }

          if (filteredInspections.isEmpty()) {
            item {
              Text(
                text = if (uk) "Замірів за цим фільтром немає" else "Замеров по этому фильтру нет",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          } else {
            items(filteredInspections, key = { it.id }) { q ->
              val v = runCatching { MeasurementVerdict.valueOf(q.verdict) }.getOrDefault(MeasurementVerdict.PASS)
              val accent =
                when (v) {
                  MeasurementVerdict.PASS -> StatusRunning
                  MeasurementVerdict.WARN -> StatusPaused
                  MeasurementVerdict.FAIL -> StatusAlarm
                }
              val measurements = remember(q.measurementsJson) { QualityToleranceEngine.decodeMeasurements(q.measurementsJson) }
              val previewBmp = remember(q.photoPath) { DefectPhotoStorage.loadPreviewBitmap(q.photoPath, 240) }
              IndustrialCard(borderColor = accent.copy(alpha = 0.42f)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${q.machineCode} · ${q.partCode}${if (q.batchCode.isNotBlank()) " (${q.batchCode})" else ""}",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text =
                        listOfNotNull(
                          FormatUtils.formatDateTime(q.createdAt),
                          q.operationName.takeIf { it.isNotBlank() },
                          q.toolRef.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                  StatusPill(
                    label = v.label(s.lang),
                    color = accent,
                    backgroundColor = accent.copy(alpha = 0.14f),
                  )
                }

                if (measurements.isNotEmpty()) {
                  Spacer(Modifier.height(8.dp))
                  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    measurements.forEach { m ->
                      val mColor =
                        when (m.verdict) {
                          MeasurementVerdict.PASS -> StatusRunning
                          MeasurementVerdict.WARN -> StatusPaused
                          MeasurementVerdict.FAIL -> StatusAlarm
                        }
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                      ) {
                        Text(
                          text = "${m.paramName} (${"%.3f".format(m.nominal)} [${"%.3f".format(m.minTol)}/${if (m.maxTol >= 0) "+" else ""}${"%.3f".format(m.maxTol)}])",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          modifier = Modifier.weight(1f),
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        MonoValue(
                          text = "%.3f".format(m.actual),
                          color = mColor,
                          fontSizeSp = 13,
                          fontWeight = FontWeight.Bold,
                        )
                      }
                    }
                  }
                }

                if (q.note.isNotBlank()) {
                  Spacer(Modifier.height(6.dp))
                  Text(q.note, style = MaterialTheme.typography.bodySmall)
                }

                if (previewBmp != null) {
                  Spacer(Modifier.height(8.dp))
                  Surface(
                    onClick = { previewPhotoPath = q.photoPath },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(72.dp).width(108.dp),
                  ) {
                    Image(
                      bitmap = previewBmp.asImageBitmap(),
                      contentDescription = if (uk) "Фото заміру" else "Фото замера",
                      contentScale = ContentScale.Crop,
                    )
                  }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "${if (uk) "Контролер" else "Контролёр"}: ${q.inspectorName.ifBlank { "—" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  TextButton(
                    onClick = { onSendInspectionTelegram(q) },
                    modifier = Modifier.height(48.dp),
                  ) {
                    Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Telegram")
                  }
                }
              }
            }
          }
        }
      } else {
        // Defects Log with operation, tool, photo & Telegram send
        LazyColumn(
          modifier = Modifier.weight(1f).fillMaxWidth(),
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 72.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (defects.isEmpty()) {
            item {
              Text(
                text = s.noDefects,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 24.dp),
              )
            }
          } else {
            items(defects, key = { it.id }) { d ->
              val previewBmp = remember(d.photoPath) { DefectPhotoStorage.loadPreviewBitmap(d.photoPath, 240) }
              IndustrialCard(borderColor = StatusAlarm.copy(alpha = 0.35f)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${d.machineCode} · ${d.reason}",
                      style = MaterialTheme.typography.titleSmall,
                      color = StatusAlarm,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text =
                        listOfNotNull(
                          FormatUtils.formatDateTime(d.createdAt),
                          d.partCode.takeIf { it.isNotBlank() },
                          d.operationName.takeIf { it.isNotBlank() },
                          d.toolRef.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  MonoValue(
                    text = "${d.qty} ${s.pcs}",
                    color = StatusAlarm,
                    fontSizeSp = 15,
                    fontWeight = FontWeight.Bold,
                  )
                }
                if (d.note.isNotBlank()) {
                  Spacer(Modifier.height(4.dp))
                  Text(d.note, style = MaterialTheme.typography.bodySmall)
                }
                if (previewBmp != null) {
                  Spacer(Modifier.height(8.dp))
                  Surface(
                    onClick = { previewPhotoPath = d.photoPath },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(88.dp).width(132.dp),
                  ) {
                    Image(
                      bitmap = previewBmp.asImageBitmap(),
                      contentDescription = if (uk) "Фото дефекту" else "Фото дефекта",
                      contentScale = ContentScale.Crop,
                    )
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = d.operatorName.ifBlank { "—" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  TextButton(
                    onClick = { onSendDefectPhotoTelegram(d) },
                    modifier = Modifier.height(48.dp),
                  ) {
                    Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (previewBmp != null) (if (uk) "Фото в TG" else "Фото в TG") else "Telegram")
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  previewPhotoPath?.let { path ->
    BackHandler { previewPhotoPath = null }
    val bmp = remember(path) { DefectPhotoStorage.loadPreviewBitmap(path, 1024) }
    AlertDialog(
      onDismissRequest = { previewPhotoPath = null },
      title = { Text(if (uk) "Фото дефекту / контролю" else "Фото дефекта / контроля") },
      text = {
        if (bmp != null) {
          Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = if (uk) "Повноекранне фото" else "Полноэкранное фото",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(12.dp)),
          )
        } else {
          Text(if (uk) "Файл фото не знайдено" else "Файл фото не найден")
        }
      },
      confirmButton = { TextButton(onClick = { previewPhotoPath = null }) { Text(s.close) } },
    )
  }

  if (showAddInspection && machines.isNotEmpty()) {
    BackHandler { showAddInspection = false }
    NewInspectionDialog(
      machines = machines,
      toolSuggestions = toolSuggestions,
      initialMachineId = preselectedMachineId,
      onDismiss = { showAddInspection = false },
      onSave = { machine, partCode, batchCode, op, tool, measurements, note, photoPath, sendTg ->
        showAddInspection = false
        preselectedMachineId = null
        onSaveInspection(machine, partCode, batchCode, op, tool, measurements, note, photoPath, sendTg)
      },
    )
  }

  if (showAddDefect && machines.isNotEmpty()) {
    BackHandler { showAddDefect = false }
    NewQualityDefectDialog(
      machines = machines,
      toolSuggestions = toolSuggestions,
      onDismiss = { showAddDefect = false },
      onConfirm = { machine, qty, reason, note, op, tool, photoPath, sendTg ->
        showAddDefect = false
        onReportDefect(machine, qty, reason, note, op, tool, photoPath, sendTg)
      },
    )
  }
}

@Composable
private fun QualityKpiBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = color.copy(alpha = 0.12f),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 8.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      MonoValue(text = value, color = color, fontSizeSp = 17, fontWeight = FontWeight.Bold)
      Text(label, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun NewInspectionDialog(
  machines: List<MachineEntity>,
  toolSuggestions: List<String>,
  initialMachineId: String? = null,
  onDismiss: () -> Unit,
  onSave: (
    MachineEntity,
    String,
    String,
    String,
    String,
    List<MeasurementItem>,
    String,
    String,
    Boolean,
  ) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  var selectedMachine by remember(initialMachineId) {
    mutableStateOf(machines.firstOrNull { it.id == initialMachineId } ?: machines.first())
  }
  var partCode by remember(selectedMachine.id) { mutableStateOf(selectedMachine.currentOrder.ifBlank { "Деталь-01" }) }
  var batchCode by remember { mutableStateOf("П-01") }
  var opName by remember { mutableStateOf(QualityToleranceEngine.operationPresets(s.lang).first()) }
  var toolRef by remember { mutableStateOf(toolSuggestions.firstOrNull().orEmpty()) }
  var note by remember { mutableStateOf("") }
  var photoPath by remember { mutableStateOf("") }
  var sendTg by remember { mutableStateOf(true) }

  val rows = remember {
    mutableStateListOf<MeasurementItem>().apply {
      addAll(QualityToleranceEngine.defaultTemplateMeasurements(s.lang))
    }
  }
  val verdict = QualityToleranceEngine.computeBatchVerdict(rows)
  val verdictColor =
    when (verdict) {
      MeasurementVerdict.PASS -> StatusRunning
      MeasurementVerdict.WARN -> StatusPaused
      MeasurementVerdict.FAIL -> StatusAlarm
    }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.FactCheck, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(if (uk) "Нова перевірка ОТК" else "Новая проверка ОТК")
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(if (uk) "Верстат:" else "Станок:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(machines, key = { it.id }) { m ->
            FilterChip(
              selected = selectedMachine.id == m.id,
              onClick = { selectedMachine = m },
              label = { Text(m.code) },
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedTextField(
            value = partCode,
            onValueChange = { partCode = it },
            label = { Text(if (uk) "Деталь" else "Деталь") },
            singleLine = true,
            modifier = Modifier.weight(1.2f),
          )
          OutlinedTextField(
            value = batchCode,
            onValueChange = { batchCode = it },
            label = { Text(if (uk) "Партія" else "Партия") },
            singleLine = true,
            modifier = Modifier.weight(0.8f),
          )
        }
        Text(if (uk) "Операція:" else "Операция:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(QualityToleranceEngine.operationPresets(s.lang)) { preset ->
            FilterChip(selected = opName == preset, onClick = { opName = preset }, label = { Text(preset) })
          }
        }
        OutlinedTextField(
          value = toolRef,
          onValueChange = { toolRef = it },
          label = { Text(if (uk) "Інструмент / пластина" else "Инструмент / пластина") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        if (toolSuggestions.isNotEmpty()) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(toolSuggestions.take(6)) { t ->
              FilterChip(selected = toolRef == t, onClick = { toolRef = t }, label = { Text(t) })
            }
          }
        }

        HorizontalDivider()
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(if (uk) "Заміри та допуски" else "Замеры и допуски", style = MaterialTheme.typography.titleSmall)
          StatusPill(label = verdict.label(s.lang), color = verdictColor, backgroundColor = verdictColor.copy(alpha = 0.14f))
        }

        rows.forEachIndexed { idx, item ->
          val mColor =
            when (item.verdict) {
              MeasurementVerdict.PASS -> StatusRunning
              MeasurementVerdict.WARN -> StatusPaused
              MeasurementVerdict.FAIL -> StatusAlarm
            }
          var paramText by remember(idx) { mutableStateOf(item.paramName) }
          var nomText by remember(idx) { mutableStateOf(item.nominal.toString()) }
          var tolMinText by remember(idx) { mutableStateOf(item.minTol.toString()) }
          var tolMaxText by remember(idx) { mutableStateOf(item.maxTol.toString()) }
          var actText by remember(idx) { mutableStateOf(item.actual.toString()) }

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = mColor.copy(alpha = 0.08f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                  value = paramText,
                  onValueChange = {
                    paramText = it
                    rows[idx] = rows[idx].copy(paramName = it)
                  },
                  label = { Text(if (uk) "Параметр" else "Параметр") },
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
                if (rows.size > 1) {
                  IconButton(onClick = { rows.removeAt(idx) }) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = StatusAlarm)
                  }
                }
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                  value = nomText,
                  onValueChange = {
                    nomText = it
                    it.replace(',', '.').toDoubleOrNull()?.let { v -> rows[idx] = rows[idx].copy(nominal = v) }
                  },
                  label = { Text(if (uk) "Ном." else "Ном.") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                  value = tolMinText,
                  onValueChange = {
                    tolMinText = it
                    it.replace(',', '.').toDoubleOrNull()?.let { v -> rows[idx] = rows[idx].copy(minTol = v) }
                  },
                  label = { Text("Min") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                  value = tolMaxText,
                  onValueChange = {
                    tolMaxText = it
                    it.replace(',', '.').toDoubleOrNull()?.let { v -> rows[idx] = rows[idx].copy(maxTol = v) }
                  },
                  label = { Text("Max") },
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  singleLine = true,
                  modifier = Modifier.weight(0.9f),
                )
              }
              OutlinedTextField(
                value = actText,
                onValueChange = {
                  actText = it
                  it.replace(',', '.').toDoubleOrNull()?.let { v -> rows[idx] = rows[idx].copy(actual = v) }
                },
                label = { Text("${if (uk) "Факт" else "Факт"} (${rows[idx].verdict.label(s.lang)})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
        OutlinedButton(
          onClick = { rows.add(MeasurementItem(if (uk) "Розмір ${rows.size + 1}" else "Размер ${rows.size + 1}", 10.0, -0.05, 0.05, 10.0)) },
          modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
          Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (uk) "Додати замір" else "Добавить замер")
        }

        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(s.noteLabel) },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        PhotoAttachmentControl(
          photoPath = photoPath,
          onPhotoPathChange = { photoPath = it },
          testTagPrefix = "otk_inspection_photo",
        )
        FilterChip(
          selected = sendTg,
          onClick = { sendTg = !sendTg },
          leadingIcon = { Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Надіслати результат в Telegram" else "Отправить результат в Telegram") },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onSave(selectedMachine, partCode, batchCode, opName, toolRef, rows.toList(), note, photoPath, sendTg) },
        enabled = partCode.isNotBlank(),
        modifier = Modifier.testTag("save_quality_inspection_btn"),
      ) { Text(s.save) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}

@Composable
private fun NewQualityDefectDialog(
  machines: List<MachineEntity>,
  toolSuggestions: List<String>,
  onDismiss: () -> Unit,
  onConfirm: (MachineEntity, Int, String, String, String, String, String, Boolean) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val context = LocalContext.current
  var selectedMachine by remember { mutableStateOf(machines.first()) }
  var qtyStr by remember { mutableStateOf("1") }
  var reason by remember(s.lang) { mutableStateOf(s.defectPresets.first()) }
  var opName by remember { mutableStateOf(QualityToleranceEngine.operationPresets(s.lang).first()) }
  var toolRef by remember { mutableStateOf(toolSuggestions.firstOrNull().orEmpty()) }
  var note by remember { mutableStateOf("") }
  var photoPath by remember { mutableStateOf("") }
  var sendTg by remember { mutableStateOf(true) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.ReportProblem, contentDescription = null, tint = StatusAlarm)
        Text(if (uk) "Зафіксувати брак з фото" else "Зафиксировать брак с фото")
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(machines, key = { it.id }) { m ->
            FilterChip(selected = selectedMachine.id == m.id, onClick = { selectedMachine = m }, label = { Text(m.code) })
          }
        }
        OutlinedTextField(
          value = qtyStr,
          onValueChange = { qtyStr = it.filter { c -> c.isDigit() }.take(4) },
          label = { Text(s.qtyPcsLabel) },
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(s.defectPresets) { p ->
            FilterChip(selected = reason == p, onClick = { reason = p }, label = { Text(p) })
          }
        }
        OutlinedTextField(
          value = reason,
          onValueChange = { reason = it },
          label = { Text(s.defectReasonLabel) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        Text(if (uk) "Операція:" else "Операция:", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          items(QualityToleranceEngine.operationPresets(s.lang)) { preset ->
            FilterChip(selected = opName == preset, onClick = { opName = preset }, label = { Text(preset) })
          }
        }
        OutlinedTextField(
          value = toolRef,
          onValueChange = { toolRef = it },
          label = { Text(if (uk) "Інструмент / пластина" else "Инструмент / пластина") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text(s.noteLabel) },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth(),
        )
        PhotoAttachmentControl(
          photoPath = photoPath,
          onPhotoPathChange = { photoPath = it },
          testTagPrefix = "otk_defect_photo",
        )
        FilterChip(
          selected = sendTg,
          onClick = { sendTg = !sendTg },
          leadingIcon = { Icon(Icons.Outlined.Send, contentDescription = null, modifier = Modifier.size(16.dp)) },
          label = { Text(if (uk) "Надіслати в Telegram" else "Отправить в Telegram") },
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(selectedMachine, qtyStr.toIntOrNull() ?: 1, reason, note, opName, toolRef, photoPath, sendTg) },
        enabled = (qtyStr.toIntOrNull() ?: 0) > 0 && reason.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
      ) { Text(s.recordDefectBtn) }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
  )
}
