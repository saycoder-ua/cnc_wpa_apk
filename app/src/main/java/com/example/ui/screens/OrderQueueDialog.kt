package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.ProductionOrderEntity
import com.example.domain.FormatUtils
import com.example.domain.PlanningAndMaintenanceEngine
import com.example.ui.components.IndustrialCard
import com.example.ui.components.PhotoAttachmentControl
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning

@Composable
fun OrderQueueDialog(
  machine: MachineEntity,
  orders: List<ProductionOrderEntity>,
  nowMillis: Long,
  controllable: Boolean,
  onDismiss: () -> Unit,
  onAddOrder: (
    partCode: String,
    material: String,
    targetQty: Int,
    cycleTimeSec: Int,
    programNumber: String,
    setupNotes: String,
    drawingPhotoPath: String,
    setupTargetMin: Int,
  ) -> Unit,
  onActivateOrder: (ProductionOrderEntity) -> Unit,
  onPromoteNext: () -> Unit,
  onDeleteOrder: (String) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var partCode by remember { mutableStateOf("") }
  var material by remember { mutableStateOf("") }
  var targetQtyStr by remember { mutableStateOf("100") }
  val (initMin, initSec) = FormatUtils.splitCycleTime(machine.cycleTimeSec)
  var cycleMinStr by remember { mutableStateOf(initMin.toString()) }
  var cycleSecStr by remember { mutableStateOf(initSec.toString()) }
  var showSetupSection by remember { mutableStateOf(false) }
  var programNumber by remember { mutableStateOf("") }
  var setupNotes by remember { mutableStateOf("") }
  var drawingPhotoPath by remember { mutableStateOf("") }
  var setupTargetStr by remember { mutableStateOf(machine.setupTargetMin.toString()) }

  val activeOrders = orders.filter { it.status == "ACTIVE" }
  val queuedOrders = orders.filter { it.status == "QUEUED" }.sortedBy { it.priority }
  val doneOrders = orders.filter { it.status == "DONE" }

  val etaSummary = remember(machine, orders, nowMillis / 15_000L) {
    PlanningAndMaintenanceEngine.computeOrderEta(machine, orders, nowMillis)
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("${if (uk) "Черга замовлень" else "Очередь заказов"} · ${machine.code}") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (etaSummary.totalQueueEtaMillis != null) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Icon(
              Icons.Outlined.Schedule,
              contentDescription = null,
              tint = if (etaSummary.isBlocked) StatusPaused else MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(16.dp),
            )
            val totalRemSec = ((etaSummary.totalQueueEtaMillis - nowMillis) / 1000L).coerceAtLeast(0L)
            Text(
              text =
                (if (uk) "Вся черга ≈ ${FormatUtils.formatTimeShort(etaSummary.totalQueueEtaMillis)}"
                else "Вся очередь ≈ ${FormatUtils.formatTimeShort(etaSummary.totalQueueEtaMillis)}") +
                  " (${PlanningAndMaintenanceEngine.formatDurationCompactSec(totalRemSec, s.lang)})" +
                  (if (etaSummary.isBlocked) {
                    if (uk) " · пауза" else " · пауза"
                  } else ""),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
              color = if (etaSummary.isBlocked) StatusPaused else MaterialTheme.colorScheme.primary,
            )
          }
        }

        if (controllable && activeOrders.isNotEmpty()) {
          OutlinedButton(
            onClick = onPromoteNext,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("promote_next_order_btn"),
          ) {
            Icon(Icons.Outlined.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uk) "Завершити серію і почати наступну" else "Завершить серию и начать следующую")
          }
        }

        if (activeOrders.isEmpty() && queuedOrders.isEmpty() && doneOrders.isEmpty()) {
          Text(
            text = if (uk) "Черга замовлень порожня" else "Очередь заказов пуста",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        activeOrders.forEach { order ->
          val activeEtaLabel =
            etaSummary.activeEtaMillis?.let { etaMs ->
              val dur = PlanningAndMaintenanceEngine.formatDurationCompactSec(etaSummary.activeRemainingSec, s.lang)
              (if (uk) "Готово ≈ ${FormatUtils.formatTimeShort(etaMs)}" else "Готово ≈ ${FormatUtils.formatTimeShort(etaMs)}") +
                " ($dur)"
            }
          OrderItemCard(
            order = order,
            statusLabel = if (uk) "Активне" else "Активный",
            etaText = activeEtaLabel,
            accent = StatusRunning,
            bg = LocalCncColors.current.runningBg,
            controllable = false,
            onActivate = {},
            onDelete = {},
          )
        }

        if (queuedOrders.isNotEmpty()) {
          Text(
            text = if (uk) "У черзі (${queuedOrders.size})" else "В очереди (${queuedOrders.size})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          var cumulativeSec =
            ((etaSummary.activeEtaMillis ?: nowMillis) - nowMillis).coerceAtLeast(0L) / 1000L
          queuedOrders.forEach { order ->
            val remParts = (order.targetQty - order.completedQty).coerceAtLeast(0).toLong()
            val orderSec = remParts * order.cycleTimeSec.coerceAtLeast(1).toLong()
            cumulativeSec += orderSec
            val etaMillis = nowMillis + cumulativeSec * 1000L
            val etaLabel =
              (if (uk) "Прогноз ≈ ${FormatUtils.formatTimeShort(etaMillis)}" else "Прогноз ≈ ${FormatUtils.formatTimeShort(etaMillis)}") +
                " (${PlanningAndMaintenanceEngine.formatDurationCompactSec(orderSec, s.lang)})"
            OrderItemCard(
              order = order,
              statusLabel = if (uk) "Черга" else "Очередь",
              etaText = etaLabel,
              accent = StatusPaused,
              bg = LocalCncColors.current.pausedBg,
              controllable = controllable,
              onActivate = { onActivateOrder(order) },
              onDelete = { onDeleteOrder(order.id) },
            )
          }
        }

        if (doneOrders.isNotEmpty()) {
          Text(
            text = if (uk) "Виконано (${doneOrders.size})" else "Выполнено (${doneOrders.size})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          doneOrders.take(5).forEach { order ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = StatusRunning, modifier = Modifier.size(15.dp))
              Text(
                text = "${order.partCode} · ${order.completedQty}/${order.targetQty} ${s.pcs}",
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        if (controllable) {
          HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
          Text(
            text = if (uk) "Додати нове замовлення в чергу" else "Добавить новый заказ в очередь",
            style = MaterialTheme.typography.titleSmall,
          )
          OutlinedTextField(
            value = partCode,
            onValueChange = { partCode = it },
            label = { Text(if (uk) "Код деталі / замовлення" else "Код детали / заказа") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("order_part_code_input"),
          )
          OutlinedTextField(
            value = material,
            onValueChange = { material = it },
            label = { Text(if (uk) "Матеріал (напр. Ст45 Ø40)" else "Материал (напр. Ст45 Ø40)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = targetQtyStr,
            onValueChange = { targetQtyStr = it.filter { c -> c.isDigit() } },
            label = { Text(if (uk) "План, шт" else "План, шт") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Text(
            text = if (uk) "Час циклу деталі:" else "Время цикла детали:",
            style = MaterialTheme.typography.labelMedium,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = cycleMinStr,
              onValueChange = { cycleMinStr = it.filter { c -> c.isDigit() }.take(3) },
              label = { Text(if (uk) "Цикл, хв" else "Цикл, мин") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("order_cycle_min_input"),
            )
            OutlinedTextField(
              value = cycleSecStr,
              onValueChange = {
                val digits = it.filter { c -> c.isDigit() }.take(2)
                val v = digits.toIntOrNull()
                cycleSecStr = if (v != null && v > 59) "59" else digits
              },
              label = { Text(if (uk) "Цикл, сек" else "Цикл, сек") },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("order_cycle_sec_input"),
            )
          }

          OutlinedButton(
            onClick = { showSetupSection = !showSetupSection },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("order_toggle_setup_btn"),
          ) {
            Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              if (showSetupSection) {
                if (uk) "Сховати карту наладки й УП" else "Скрыть карту наладки и УП"
              } else {
                if (uk) "Карта наладки, УП і креслення (опц.)" else "Карта наладки, УП и чертёж (опц.)"
              }
            )
          }

          if (showSetupSection) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedTextField(
                value = programNumber,
                onValueChange = { programNumber = it },
                label = { Text(if (uk) "Номер УП" else "Номер УП") },
                placeholder = { Text("O0420") },
                singleLine = true,
                modifier = Modifier.weight(1.3f).testTag("order_program_input"),
              )
              OutlinedTextField(
                value = setupTargetStr,
                onValueChange = { setupTargetStr = it.filter { c -> c.isDigit() }.take(3) },
                label = { Text("SMED, ${if (uk) "хв" else "мин"}") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.weight(0.9f),
              )
            }
            OutlinedTextField(
              value = setupNotes,
              onValueChange = { setupNotes = it },
              label = { Text(if (uk) "Нотатки наладки (оснастка, G54)" else "Заметки наладки (оснастка, G54)") },
              maxLines = 3,
              modifier = Modifier.fillMaxWidth(),
            )
            PhotoAttachmentControl(
              photoPath = drawingPhotoPath,
              onPhotoPathChange = { drawingPhotoPath = it },
              testTagPrefix = "order_drawing",
            )
          }

          Button(
            onClick = {
              onAddOrder(
                partCode,
                material,
                targetQtyStr.toIntOrNull() ?: 100,
                FormatUtils.combineCycleTime(
                  minutes = cycleMinStr.toIntOrNull() ?: 0,
                  seconds = cycleSecStr.toIntOrNull() ?: 0,
                ),
                programNumber,
                setupNotes,
                drawingPhotoPath,
                (setupTargetStr.toIntOrNull() ?: machine.setupTargetMin).coerceIn(5, 480),
              )
              partCode = ""
              material = ""
              programNumber = ""
              setupNotes = ""
              drawingPhotoPath = ""
            },
            enabled = partCode.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_order_queue_btn"),
          ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (uk) "Додати в чергу" else "Добавить в очередь")
          }
        }
      }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text(s.close) } },
  )
}

@Composable
private fun OrderItemCard(
  order: ProductionOrderEntity,
  statusLabel: String,
  etaText: String?,
  accent: Color,
  bg: Color,
  controllable: Boolean,
  onActivate: () -> Unit,
  onDelete: () -> Unit,
) {
  val s = LocalStrings.current
  IndustrialCard(borderColor = accent.copy(alpha = 0.5f), containerColor = bg) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusPill(label = statusLabel, color = accent, backgroundColor = accent.copy(alpha = 0.14f))
          Text(
            text = order.partCode,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Spacer(Modifier.height(3.dp))
        Text(
          text =
            "${order.completedQty}/${order.targetQty} ${s.pcs} · ${FormatUtils.formatCycleTime(order.cycleTimeSec, s.lang)}" +
              (if (order.material.isNotBlank()) " · ${order.material}" else ""),
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (order.programNumber.isNotBlank() || order.drawingPhotoPath.isNotBlank()) {
          Text(
            text =
              listOfNotNull(
                order.programNumber.takeIf { it.isNotBlank() }?.let { "УП: $it" },
                if (order.drawingPhotoPath.isNotBlank()) "📷" else null,
              ).joinToString(" · "),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.primary,
          )
        }
        if (!etaText.isNullOrBlank()) {
          Text(
            text = etaText,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = accent,
          )
        }
      }
      if (controllable) {
        Row {
          IconButton(onClick = onActivate, modifier = Modifier.testTag("activate_order_${order.id}")) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = s.startBtn, tint = StatusRunning)
          }
          IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}
