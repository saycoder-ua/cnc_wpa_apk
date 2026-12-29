package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PrecisionManufacturing
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.ZoomIn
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppLanguage
import com.example.data.LocalStrings
import com.example.data.MachineEntity
import com.example.data.ProductionOrderEntity
import com.example.data.TechCardEntity
import com.example.domain.FormatUtils
import com.example.ui.components.IndustrialCard
import com.example.ui.components.PhotoAttachmentControl
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.util.DefectPhotoStorage
import java.util.UUID

private enum class TechCardVersionFilter {
  ACTIVE,
  ALL,
  ARCHIVE,
}

@Composable
fun TechCardsScreen(
  techCards: List<TechCardEntity>,
  machines: List<MachineEntity>,
  orders: List<ProductionOrderEntity>,
  canEdit: Boolean,
  canApplyToMachine: (MachineEntity) -> Boolean,
  onSaveTechCard: (TechCardEntity, Boolean) -> Unit,
  onDeleteTechCard: (TechCardEntity) -> Unit,
  onApplyToMachine: (TechCardEntity, MachineEntity) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var searchQuery by remember { mutableStateOf("") }
  var versionFilter by remember { mutableStateOf(TechCardVersionFilter.ACTIVE) }
  var selectedMachineFilterId by remember { mutableStateOf<String?>(null) }

  var editorState by remember { mutableStateOf<Pair<TechCardEntity, Boolean>?>(null) } // (card, archivePrevious)
  var deleteTarget by remember { mutableStateOf<TechCardEntity?>(null) }
  var applyTarget by remember { mutableStateOf<TechCardEntity?>(null) }
  var previewPhotoPath by remember { mutableStateOf<Pair<String, String>?>(null) } // (path, title)

  val machineMap = remember(machines) { machines.associateBy { it.id } }

  val filteredCards =
    remember(techCards, searchQuery, versionFilter, selectedMachineFilterId) {
      val q = searchQuery.trim().lowercase()
      techCards.filter { tc ->
        val versionOk =
          when (versionFilter) {
            TechCardVersionFilter.ACTIVE -> tc.isActiveVersion
            TechCardVersionFilter.ALL -> true
            TechCardVersionFilter.ARCHIVE -> !tc.isActiveVersion
          }
        val machineOk = selectedMachineFilterId == null || tc.machineId == selectedMachineFilterId
        val searchOk =
          q.isEmpty() ||
            tc.partCode.lowercase().contains(q) ||
            tc.partName.lowercase().contains(q) ||
            tc.programNumber.lowercase().contains(q) ||
            tc.machineCode.lowercase().contains(q) ||
            tc.material.lowercase().contains(q) ||
            tc.setupNotes.lowercase().contains(q)
        versionOk && machineOk && searchOk
      }
    }

  val activeCount = remember(techCards) { techCards.count { it.isActiveVersion } }
  val archiveCount = remember(techCards) { techCards.count { !it.isActiveVersion } }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    floatingActionButton = {
      if (canEdit) {
        FloatingActionButton(
          onClick = {
            val defaultMachine = machines.firstOrNull()
            editorState =
              TechCardEntity(
                id = "tc-${UUID.randomUUID().toString().take(8)}",
                partCode = "",
                partName = "",
                machineId = defaultMachine?.id.orEmpty(),
                machineCode = defaultMachine?.code.orEmpty(),
                programNumber = "",
                programVersion = "1.0",
                cycleTimeSec = 60,
                setupTargetMin = 30,
                isActiveVersion = true,
              ) to false
          },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.testTag("add_tech_card_fab"),
        ) {
          Icon(
            Icons.Outlined.Add,
            contentDescription = if (uk) "Нова техкарта" else "Новая техкарта",
          )
        }
      }
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPad ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPad)) {
      // Search field
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
          if (searchQuery.isNotEmpty()) {
            IconButton(
              onClick = { searchQuery = "" },
              modifier = Modifier.testTag("tech_card_search_clear_btn"),
            ) {
              Icon(Icons.Outlined.Close, contentDescription = if (uk) "Очистити" else "Очистить")
            }
          }
        },
        placeholder = {
          Text(
            if (uk) "Пошук за деталлю, УП, матеріалом..."
            else "Поиск по детали, УП, материалу...",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("tech_card_search_input"),
      )

      // Version filter chips
      LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        item {
          FilterChip(
            selected = versionFilter == TechCardVersionFilter.ACTIVE,
            onClick = { versionFilter = TechCardVersionFilter.ACTIVE },
            label = { Text("${if (uk) "Актуальні" else "Актуальные"} ($activeCount)") },
            modifier = Modifier.testTag("tech_card_filter_active"),
          )
        }
        item {
          FilterChip(
            selected = versionFilter == TechCardVersionFilter.ALL,
            onClick = { versionFilter = TechCardVersionFilter.ALL },
            label = { Text("${s.all} (${techCards.size})") },
            modifier = Modifier.testTag("tech_card_filter_all"),
          )
        }
        item {
          FilterChip(
            selected = versionFilter == TechCardVersionFilter.ARCHIVE,
            onClick = { versionFilter = TechCardVersionFilter.ARCHIVE },
            label = { Text("${if (uk) "Архів" else "Архив"} ($archiveCount)") },
            modifier = Modifier.testTag("tech_card_filter_archive"),
          )
        }
      }

      // Machine filter chips
      if (machines.isNotEmpty()) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          item {
            FilterChip(
              selected = selectedMachineFilterId == null,
              onClick = { selectedMachineFilterId = null },
              label = { Text(if (uk) "Усі верстати" else "Все станки") },
              modifier = Modifier.testTag("tech_card_machine_all"),
            )
          }
          items(machines, key = { it.id }) { m ->
            FilterChip(
              selected = selectedMachineFilterId == m.id,
              onClick = { selectedMachineFilterId = if (selectedMachineFilterId == m.id) null else m.id },
              label = { Text(m.code) },
              modifier = Modifier.testTag("tech_card_machine_${m.id}"),
            )
          }
        }
      }

      if (filteredCards.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
              Icons.Outlined.Description,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.size(48.dp),
            )
            Text(
              text =
                if (uk) "Техкарти не знайдено"
                else "Техкарты не найдены",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                if (uk) "Додайте техкарту з номером УП, версією та кресленням"
                else "Добавьте техкарту с номером УП, версией и чертежом",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
          }
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 72.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          items(filteredCards, key = { it.id }) { card ->
            val linkedOrders =
              remember(orders, card.partCode, card.programNumber) {
                orders.filter { o ->
                  (card.partCode.isNotBlank() && o.partCode.equals(card.partCode, ignoreCase = true)) ||
                    (card.programNumber.isNotBlank() && o.programNumber.equals(card.programNumber, ignoreCase = true))
                }
              }
            val matchedMachine = machineMap[card.machineId]
            val canApply =
              if (matchedMachine != null) canApplyToMachine(matchedMachine)
              else machines.any { canApplyToMachine(it) }
            val cleanVersion = card.programVersion.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" }
            TechCardItem(
              card = card,
              cleanVersion = cleanVersion,
              linkedOrdersCount = linkedOrders.size,
              canEdit = canEdit,
              canApply = canApply,
              onPreviewDrawing = { path -> previewPhotoPath = path to "${card.partCode} · ${card.programNumber}" },
              onApplyClick = { applyTarget = card },
              onNewRevisionClick = {
                val bumped = bumpProgramVersion(cleanVersion)
                editorState =
                  card.copy(
                    id = "tc-${UUID.randomUUID().toString().take(8)}",
                    programVersion = bumped,
                    isActiveVersion = true,
                    version = 1L,
                    synced = false,
                  ) to true
              },
              onEditClick = { editorState = card to false },
              onDeleteClick = { deleteTarget = card },
            )
          }
        }
      }
    }
  }

  editorState?.let { (initial, defaultArchivePrev) ->
    BackHandler { editorState = null }
    TechCardEditorDialog(
      initial = initial,
      machines = machines,
      defaultArchivePrevious = defaultArchivePrev,
      onDismiss = { editorState = null },
      onSave = { updated, archivePrev ->
        editorState = null
        onSaveTechCard(updated, archivePrev)
      },
    )
  }

  applyTarget?.let { card ->
    BackHandler { applyTarget = null }
    ApplyTechCardDialog(
      card = card,
      machines = machines.filter { canApplyToMachine(it) },
      orders = orders,
      onDismiss = { applyTarget = null },
      onApply = { machine ->
        applyTarget = null
        onApplyToMachine(card, machine)
      },
    )
  }

  deleteTarget?.let { card ->
    BackHandler { deleteTarget = null }
    AlertDialog(
      onDismissRequest = { deleteTarget = null },
      icon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = StatusAlarm) },
      title = { Text(if (uk) "Видалити техкарту?" else "Удалить техкарту?") },
      text = {
        val ver = card.programVersion.trim().removePrefix("v").removePrefix("V")
        Text(
          if (uk) "Техкарта «${card.partCode}» (${card.programNumber} v$ver) буде видалена."
          else "Техкарта «${card.partCode}» (${card.programNumber} v$ver) будет удалена."
        )
      },
      confirmButton = {
        Button(
          onClick = {
            deleteTarget = null
            onDeleteTechCard(card)
          },
          colors = ButtonDefaults.buttonColors(containerColor = StatusAlarm),
          modifier = Modifier.testTag("confirm_delete_tech_card_btn"),
        ) { Text(s.delete) }
      },
      dismissButton = {
        TextButton(onClick = { deleteTarget = null }) { Text(s.cancel) }
      },
    )
  }

  previewPhotoPath?.let { (path, title) ->
    BackHandler { previewPhotoPath = null }
    ZoomableDrawingDialog(
      photoPath = path,
      title = title,
      onDismiss = { previewPhotoPath = null },
    )
  }
}

@Composable
private fun TechCardItem(
  card: TechCardEntity,
  cleanVersion: String,
  linkedOrdersCount: Int,
  canEdit: Boolean,
  canApply: Boolean,
  onPreviewDrawing: (String) -> Unit,
  onApplyClick: () -> Unit,
  onNewRevisionClick: () -> Unit,
  onEditClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val minUnit = if (uk) "хв" else "мин"
  val previewBmp =
    remember(card.drawingPhotoPath) {
      if (card.drawingPhotoPath.isNotBlank()) DefectPhotoStorage.loadPreviewBitmap(card.drawingPhotoPath, 600)
      else null
    }

  IndustrialCard(
    borderColor =
      if (card.isActiveVersion) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
      else MaterialTheme.colorScheme.outlineVariant,
  ) {
    // Header row
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.Top,
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = card.partCode,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          StatusPill(
            label = if (card.isActiveVersion) "v$cleanVersion" else "${if (uk) "АРХ" else "АРХ"} v$cleanVersion",
            color = if (card.isActiveVersion) StatusRunning else StatusPaused,
            backgroundColor = (if (card.isActiveVersion) StatusRunning else StatusPaused).copy(alpha = 0.14f),
          )
        }
        if (card.partName.isNotBlank()) {
          Text(
            text = card.partName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (canEdit) {
        Row {
          IconButton(
            onClick = onNewRevisionClick,
            modifier = Modifier.testTag("revision_tech_card_btn_${card.id}"),
          ) {
            Icon(
              Icons.Outlined.ContentCopy,
              contentDescription = if (uk) "Нова версія УП" else "Новая версия УП",
            )
          }
          IconButton(
            onClick = onEditClick,
            modifier = Modifier.testTag("edit_tech_card_btn_${card.id}"),
          ) {
            Icon(Icons.Outlined.Edit, contentDescription = s.edit)
          }
          IconButton(
            onClick = onDeleteClick,
            modifier = Modifier.testTag("delete_tech_card_btn_${card.id}"),
          ) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = s.delete, tint = StatusAlarm)
          }
        }
      }
    }

    Spacer(Modifier.height(8.dp))

    // Program & parameters strip
    Surface(
      shape = RoundedCornerShape(10.dp),
      color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "УП: ${card.programNumber}",
            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
          )
          val meta =
            buildList {
              if (card.machineCode.isNotBlank()) add(card.machineCode)
              if (card.material.isNotBlank()) add(card.material)
              if (linkedOrdersCount > 0) add("${if (uk) "Замовлень" else "Заказов"}: $linkedOrdersCount")
            }.joinToString(" · ")
          if (meta.isNotBlank()) {
            Text(
              text = meta,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Column(horizontalAlignment = Alignment.End) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(
              text = FormatUtils.formatCycleTime(card.cycleTimeSec, s.lang),
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
            )
          }
          Text(
            text = "SMED: ${card.setupTargetMin} $minUnit",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (card.setupNotes.isNotBlank()) {
      Spacer(Modifier.height(8.dp))
      Text(
        text = card.setupNotes,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }

    if (card.cuttingToolsNote.isNotBlank()) {
      Spacer(Modifier.height(6.dp))
      Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          Icons.Outlined.Build,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(15.dp).padding(top = 1.dp),
        )
        Text(
          text = card.cuttingToolsNote,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (previewBmp != null) {
      Spacer(Modifier.height(8.dp))
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onPreviewDrawing(card.drawingPhotoPath) }
            .testTag("tech_card_drawing_preview_${card.id}"),
      ) {
        Image(
          bitmap = previewBmp.asImageBitmap(),
          contentDescription = if (uk) "Креслення деталі ${card.partCode}" else "Чертёж детали ${card.partCode}",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = Color.Black.copy(alpha = 0.6f),
          modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.Outlined.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Text(
              text = if (uk) "Креслення" else "Чертёж",
              style = MaterialTheme.typography.labelSmall,
              color = Color.White,
            )
          }
        }
      }
    } else if (card.drawingPhotoPath.isNotBlank()) {
      Spacer(Modifier.height(6.dp))
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = StatusPaused, modifier = Modifier.size(15.dp))
        Text(
          text = if (uk) "Файл креслення недоступний на цьому пристрої" else "Файл чертежа недоступен на этом устройстве",
          style = MaterialTheme.typography.labelSmall,
          color = StatusPaused,
        )
      }
    }

    Spacer(Modifier.height(8.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    Spacer(Modifier.height(6.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val updatedStr = if (card.updatedAt > 0L) FormatUtils.formatDateTime(card.updatedAt) else "—"
      Text(
        text = "${card.authorName.ifBlank { "—" }} · $updatedStr",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (canApply) {
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
          onClick = onApplyClick,
          modifier = Modifier.heightIn(min = 48.dp).testTag("apply_tech_card_btn_${card.id}"),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(4.dp))
          Text(if (uk) "На верстат" else "На станок", maxLines = 1)
        }
      }
    }
  }
}

@Composable
private fun ApplyTechCardDialog(
  card: TechCardEntity,
  machines: List<MachineEntity>,
  orders: List<ProductionOrderEntity>,
  onDismiss: () -> Unit,
  onApply: (MachineEntity) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var selectedId by remember(card.id, machines) {
    mutableStateOf(
      machines.firstOrNull { it.id == card.machineId }?.id ?: machines.firstOrNull()?.id.orEmpty()
    )
  }
  val selectedMachine = machines.firstOrNull { it.id == selectedId }
  val ver = card.programVersion.trim().removePrefix("v").removePrefix("V")

  AlertDialog(
    onDismissRequest = onDismiss,
    icon = { Icon(Icons.Outlined.PrecisionManufacturing, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
    title = { Text(if (uk) "Застосувати техкарту" else "Применить техкарту") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = "${card.partCode} · УП ${card.programNumber} v$ver",
          style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
        )
        Text(
          text =
            if (uk) "У верстат і активне замовлення скопіюються: номер УП, час циклу, SMED, примітки наладки та креслення."
            else "В станок и активный заказ скопируются: номер УП, время цикла, SMED, примечания наладки и чертёж.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        machines.forEach { m ->
          val activeOrder = orders.firstOrNull { it.machineId == m.id && it.status == "ACTIVE" }
          val isSelected = m.id == selectedId
          Surface(
            onClick = { selectedId = m.id },
            shape = RoundedCornerShape(10.dp),
            color =
              if (isSelected) MaterialTheme.colorScheme.primaryContainer
              else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border =
              BorderStroke(
                1.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
              ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("apply_tc_machine_${m.id}"),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
              Text(
                text = "${m.code} · ${m.name}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
              )
              if (activeOrder != null) {
                Text(
                  text = "${if (uk) "Активне" else "Активный"}: ${activeOrder.partCode}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { selectedMachine?.let(onApply) },
        enabled = selectedMachine != null,
        modifier = Modifier.testTag("confirm_apply_tech_card_btn"),
      ) {
        Text(if (uk) "Застосувати" else "Применить")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(s.cancel) }
    },
  )
}

@Composable
private fun TechCardEditorDialog(
  initial: TechCardEntity,
  machines: List<MachineEntity>,
  defaultArchivePrevious: Boolean,
  onDismiss: () -> Unit,
  onSave: (TechCardEntity, Boolean) -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  var partCode by remember { mutableStateOf(initial.partCode) }
  var partName by remember { mutableStateOf(initial.partName) }
  var programNumber by remember { mutableStateOf(initial.programNumber) }
  var programVersion by remember { mutableStateOf(initial.programVersion.removePrefix("v").removePrefix("V").ifBlank { "1.0" }) }
  var material by remember { mutableStateOf(initial.material) }
  var cycleTimeStr by remember { mutableStateOf(initial.cycleTimeSec.toString()) }
  var setupTargetStr by remember { mutableStateOf(initial.setupTargetMin.toString()) }
  var setupNotes by remember { mutableStateOf(initial.setupNotes) }
  var cuttingToolsNote by remember { mutableStateOf(initial.cuttingToolsNote) }
  var drawingPath by remember { mutableStateOf(initial.drawingPhotoPath) }
  var selectedMachineId by remember { mutableStateOf(initial.machineId) }
  var isActiveVersion by remember { mutableStateOf(initial.isActiveVersion) }
  var archivePrevious by remember { mutableStateOf(defaultArchivePrevious) }

  val canSave = partCode.isNotBlank() && programNumber.isNotBlank()

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        if (initial.partCode.isBlank()) {
          if (uk) "Нова техкарта" else "Новая техкарта"
        } else if (defaultArchivePrevious) {
          if (uk) "Нова версія УП" else "Новая версия УП"
        } else {
          if (uk) "Редагувати техкарту" else "Редактировать техкарту"
        }
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = partCode,
          onValueChange = { partCode = it },
          label = { Text(if (uk) "Код деталі *" else "Код детали *") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("tc_part_code_input"),
        )
        OutlinedTextField(
          value = partName,
          onValueChange = { partName = it },
          label = { Text(if (uk) "Найменування деталі" else "Наименование детали") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("tc_part_name_input"),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = programNumber,
            onValueChange = { programNumber = it },
            label = { Text(if (uk) "Номер УП *" else "Номер УП *") },
            singleLine = true,
            modifier = Modifier.weight(1.2f).testTag("tc_program_num_input"),
          )
          OutlinedTextField(
            value = programVersion,
            onValueChange = { programVersion = it },
            label = { Text(if (uk) "Версія" else "Версия") },
            singleLine = true,
            modifier = Modifier.weight(0.8f).testTag("tc_program_ver_input"),
          )
        }
        OutlinedTextField(
          value = material,
          onValueChange = { material = it },
          label = { Text(if (uk) "Матеріал / заготовка" else "Материал / заготовка") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("tc_material_input"),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = cycleTimeStr,
            onValueChange = { cycleTimeStr = it.filter(Char::isDigit).take(5) },
            label = { Text(if (uk) "Цикл, сек" else "Цикл, сек") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tc_cycle_input"),
          )
          OutlinedTextField(
            value = setupTargetStr,
            onValueChange = { setupTargetStr = it.filter(Char::isDigit).take(3) },
            label = { Text(if (uk) "SMED, хв" else "SMED, мин") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f).testTag("tc_smed_input"),
          )
        }

        if (machines.isNotEmpty()) {
          Text(
            text = if (uk) "Прив'язка до верстата:" else "Привязка к станку:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
              FilterChip(
                selected = selectedMachineId.isBlank(),
                onClick = { selectedMachineId = "" },
                label = { Text(if (uk) "Будь-який" else "Любой") },
              )
            }
            items(machines, key = { it.id }) { m ->
              FilterChip(
                selected = selectedMachineId == m.id,
                onClick = { selectedMachineId = m.id },
                label = { Text(m.code) },
              )
            }
          }
        }

        OutlinedTextField(
          value = setupNotes,
          onValueChange = { setupNotes = it },
          label = { Text(if (uk) "Примітки наладки / бази" else "Примечания наладки / базы") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier.fillMaxWidth().testTag("tc_setup_notes_input"),
        )
        OutlinedTextField(
          value = cuttingToolsNote,
          onValueChange = { cuttingToolsNote = it },
          label = { Text(if (uk) "Ріжучий інструмент (T1, T2...)" else "Режущий инструмент (T1, T2...)") },
          minLines = 2,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth().testTag("tc_tools_input"),
        )

        Text(
          text = if (uk) "Креслення деталі:" else "Чертёж детали:",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PhotoAttachmentControl(
          photoPath = drawingPath,
          onPhotoPathChange = { drawingPath = it },
          testTagPrefix = "tech_card_drawing",
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (uk) "Актуальна версія" else "Актуальная версия",
            style = MaterialTheme.typography.bodySmall,
          )
          Switch(checked = isActiveVersion, onCheckedChange = { isActiveVersion = it })
        }
        if (isActiveVersion) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (uk) "Архівувати попередні версії" else "Архивировать предыдущие версии",
              style = MaterialTheme.typography.bodySmall,
              modifier = Modifier.weight(1f),
            )
            Switch(checked = archivePrevious, onCheckedChange = { archivePrevious = it })
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val machine = machines.firstOrNull { it.id == selectedMachineId }
          onSave(
            initial.copy(
              partCode = partCode.trim(),
              partName = partName.trim(),
              machineId = machine?.id.orEmpty(),
              machineCode = machine?.code.orEmpty(),
              programNumber = programNumber.trim(),
              programVersion = programVersion.trim().removePrefix("v").removePrefix("V").ifBlank { "1.0" },
              material = material.trim(),
              cycleTimeSec = cycleTimeStr.toIntOrNull()?.coerceIn(1, 86_400) ?: 60,
              setupTargetMin = setupTargetStr.toIntOrNull()?.coerceIn(1, 600) ?: 30,
              setupNotes = setupNotes.trim(),
              cuttingToolsNote = cuttingToolsNote.trim(),
              drawingPhotoPath = drawingPath,
              isActiveVersion = isActiveVersion,
            ),
            archivePrevious && isActiveVersion,
          )
        },
        enabled = canSave,
        modifier = Modifier.testTag("save_tech_card_btn"),
      ) { Text(s.save) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(s.cancel) }
    },
  )
}

@Composable
private fun ZoomableDrawingDialog(
  photoPath: String,
  title: String,
  onDismiss: () -> Unit,
) {
  val s = LocalStrings.current
  val uk = s.lang == AppLanguage.UK
  val bmp = remember(photoPath) { DefectPhotoStorage.loadPreviewBitmap(photoPath, 1600) }
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black.copy(alpha = 0.94f)),
    ) {
      if (bmp != null) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = title,
          contentScale = ContentScale.Fit,
          modifier =
            Modifier.fillMaxSize()
              .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                  val newScale = (scale * zoom).coerceIn(1f, 5f)
                  scale = newScale
                  offset = if (newScale > 1f) offset + pan else Offset.Zero
                }
              }
              .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
              },
        )
      } else {
        Text(
          text = if (uk) "Не вдалося завантажити креслення" else "Не удалось загрузить чертёж",
          color = Color.White,
          modifier = Modifier.align(Alignment.Center),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp).align(Alignment.TopCenter),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall,
          color = Color.White,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Surface(
          shape = CircleShape,
          color = Color.Black.copy(alpha = 0.6f),
        ) {
          IconButton(
            onClick = onDismiss,
            modifier = Modifier.testTag("close_drawing_preview_btn"),
          ) {
            Icon(Icons.Outlined.Close, contentDescription = s.close, tint = Color.White)
          }
        }
      }
    }
  }
}

internal fun bumpProgramVersion(version: String): String {
  val clean = version.trim().removePrefix("v").removePrefix("V")
  val parts = clean.split('.')
  if (parts.size == 2) {
    val major = parts[0].toIntOrNull()
    val minor = parts[1].toIntOrNull()
    if (major != null && minor != null) {
      return "$major.${minor + 1}"
    }
  }
  val asInt = clean.toIntOrNull()
  return if (asInt != null) "${asInt + 1}.0" else "$clean.1"
}
