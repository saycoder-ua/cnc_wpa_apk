package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.MachineStatus
import com.example.data.SosStatus
import com.example.ui.theme.LocalCncColors
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusAlarm
import com.example.ui.theme.StatusIdle
import com.example.ui.theme.StatusPaused
import com.example.ui.theme.StatusRunning
import com.example.ui.theme.StatusSetup

@Composable
fun machineStatusColor(status: MachineStatus): Color =
  when (status) {
    MachineStatus.RUNNING -> StatusRunning
    MachineStatus.PAUSED -> StatusPaused
    MachineStatus.ALARM -> StatusAlarm
    MachineStatus.SETUP -> StatusSetup
    MachineStatus.IDLE -> StatusIdle
  }

@Composable
fun machineStatusBg(status: MachineStatus): Color {
  val extra = LocalCncColors.current
  return when (status) {
    MachineStatus.RUNNING -> extra.runningBg
    MachineStatus.PAUSED -> extra.pausedBg
    MachineStatus.ALARM -> extra.alarmBg
    MachineStatus.SETUP -> extra.setupBg
    MachineStatus.IDLE -> extra.idleBg
  }
}

@Composable
fun sosStatusColor(status: SosStatus): Color =
  when (status) {
    SosStatus.OPEN -> StatusAlarm
    SosStatus.ACCEPTED -> StatusPaused
    SosStatus.RESOLVED -> StatusRunning
  }

@Composable
fun IndustrialCard(
  modifier: Modifier = Modifier,
  borderColor: Color? = null,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
  content: @Composable ColumnScope.() -> Unit,
) {
  val extra = LocalCncColors.current
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor ?: extra.cardBorder),
    tonalElevation = 1.dp,
  ) {
    Column(modifier = Modifier.padding(14.dp), content = content)
  }
}

@Composable
fun StatusPill(
  label: String,
  color: Color,
  backgroundColor: Color,
  pulsing: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val dotAlpha =
    if (pulsing) {
      val transition = rememberInfiniteTransition(label = "pulse")
      val anim by
        transition.animateFloat(
          initialValue = 0.35f,
          targetValue = 1f,
          animationSpec =
            infiniteRepeatable(animation = tween(750, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
          label = "pulseAlpha",
        )
      anim
    } else {
      1f
    }

  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(999.dp),
    color = backgroundColor,
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Box(
        modifier =
          Modifier.size(7.dp).alpha(dotAlpha).clip(CircleShape).background(color)
      )
      Text(
        text = label,
        color = color,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun MonoValue(
  text: String,
  color: Color = MaterialTheme.colorScheme.onSurface,
  fontSizeSp: Int = 18,
  fontWeight: FontWeight = FontWeight.SemiBold,
  modifier: Modifier = Modifier,
) {
  Text(
    text = text,
    modifier = modifier,
    color = color,
    fontFamily = MonoFontFamily,
    fontSize = fontSizeSp.sp,
    fontWeight = fontWeight,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
fun BarStockGauge(
  remainingMm: Double,
  totalMm: Double,
  partsLeft: Int,
  modifier: Modifier = Modifier,
  partLengthMm: Double = 0.0,
  cutoffMm: Double = 0.0,
  remainingSec: Long = 0L,
  isRunning: Boolean = false,
  barNumber: Int = 1,
  lang: com.example.data.AppLanguage = com.example.data.AppLanguage.RU,
) {
  val uk = lang == com.example.data.AppLanguage.UK
  val fraction = if (totalMm <= 0.0) 0f else (remainingMm / totalMm).toFloat().coerceIn(0f, 1f)
  val animatedFraction by androidx.compose.animation.core.animateFloatAsState(
    targetValue = fraction,
    animationSpec = tween(durationMillis = 450),
    label = "barFillFraction",
  )
  val tint =
    when {
      partsLeft <= 2 -> StatusAlarm
      fraction < 0.25f -> StatusPaused
      isRunning -> StatusRunning
      else -> MaterialTheme.colorScheme.primary
    }
  val stepMm = (partLengthMm + cutoffMm).coerceAtLeast(0.0)

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Пруток #$barNumber: ${"%.0f".format(remainingMm)} / ${"%.0f".format(totalMm)} мм",
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Spacer(Modifier.width(6.dp))
      val timerPrefix =
        if (remainingSec > 0L || isRunning) {
          "${com.example.domain.FormatUtils.formatDurationHms(remainingSec * 1000L)} · "
        } else {
          ""
        }
      Text(
        text = "$timerPrefix≈ $partsLeft ${if (uk) "шт" else "шт"}",
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
        color = tint,
        maxLines = 1,
      )
    }
    Spacer(Modifier.height(5.dp))
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(8.dp)
          .clip(RoundedCornerShape(99.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
      androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        val fillW = (w * animatedFraction).coerceIn(0f, w)
        if (fillW > 0f) {
          drawRoundRect(
            color = tint,
            size = androidx.compose.ui.geometry.Size(fillW, h),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f),
          )
        }
        // Subtle 25% reserve warning marker
        val markerX = w * 0.25f
        drawLine(
          color = Color.White.copy(alpha = 0.45f),
          start = androidx.compose.ui.geometry.Offset(markerX, 0f),
          end = androidx.compose.ui.geometry.Offset(markerX, h),
          strokeWidth = 2f,
        )
      }
    }
    if (stepMm > 0.0) {
      Spacer(Modifier.height(4.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text =
            if (uk) "Дет. ${"%.0f".format(partLengthMm)} + відріз ${"%.0f".format(cutoffMm)} = ${"%.0f".format(stepMm)} мм/шт"
            else "Дет. ${"%.0f".format(partLengthMm)} + отрез ${"%.0f".format(cutoffMm)} = ${"%.0f".format(stepMm)} мм/шт",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = "${(fraction * 100).toInt()}%",
          style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.SemiBold),
          color = tint,
        )
      }
    }
  }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
      if (!subtitle.isNullOrBlank()) {
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
    if (trailing != null) {
      Spacer(Modifier.width(8.dp))
      trailing()
    }
  }
}

fun shareTextContent(context: Context, title: String, content: String) {
  val sendIntent =
    Intent(Intent.ACTION_SEND).apply {
      putExtra(Intent.EXTRA_SUBJECT, title)
      putExtra(Intent.EXTRA_TEXT, content)
      type = "text/plain"
    }
  val chooser = Intent.createChooser(sendIntent, title)
  context.startActivity(chooser)
}
