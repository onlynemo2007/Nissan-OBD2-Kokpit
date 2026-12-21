package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.obd.ConnectionStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun SimulationAndStatusBanner(
  connectionStatus: ConnectionStatus,
  coolantC: Double?,
  coolantWarnC: Int,
  voltageV: Double?,
  voltLow: Double,
  voltHigh: Double,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalKokpitColors.current
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Surface(
      shape = RoundedCornerShape(14.dp),
      color =
        when (connectionStatus) {
          ConnectionStatus.ECU_CONNECTED -> semantic.normal.copy(alpha = 0.14f)
          ConnectionStatus.ERROR -> semantic.danger.copy(alpha = 0.14f)
          else -> MaterialTheme.colorScheme.surfaceVariant
        },
      border =
        BorderStroke(
          1.dp,
          when (connectionStatus) {
            ConnectionStatus.ECU_CONNECTED -> semantic.normal.copy(alpha = 0.5f)
            ConnectionStatus.ERROR -> semantic.danger.copy(alpha = 0.5f)
            else -> semantic.cardBorder
          },
        ),
      modifier = Modifier.fillMaxWidth().testTag("status_banner"),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
          Box(
            modifier =
              Modifier.size(10.dp)
                .background(
                  color =
                    when (connectionStatus) {
                      ConnectionStatus.ECU_CONNECTED -> semantic.normal
                      ConnectionStatus.ERROR -> semantic.danger
                      else -> MaterialTheme.colorScheme.primary
                    },
                  shape = CircleShape,
                ),
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = connectionStatus.label,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                when (connectionStatus) {
                  ConnectionStatus.ECU_CONNECTED -> "Komunikasi langsung dengan adaptor OBD-II & ECU aktif."
                  ConnectionStatus.DISCONNECTED -> "Pilih adaptor Bluetooth ELM327 atau Wi-Fi di Pengaturan Koneksi."
                  else -> "Adaptor ELM327 siap; menunggu respons ECU kendaraan."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    val tempAlert = coolantC != null && coolantC >= coolantWarnC
    val voltAlert = voltageV != null && (voltageV < voltLow || voltageV > voltHigh)
    if (tempAlert || voltAlert) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = semantic.danger.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, semantic.danger),
        modifier = Modifier.fillMaxWidth().testTag("engine_warning_banner"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.Default.Warning, contentDescription = "Peringatan mesin", tint = semantic.danger)
          Spacer(modifier = Modifier.width(10.dp))
          val msgs = buildList {
            if (tempAlert) add("Suhu coolant tinggi (${coolantC?.toInt()} °C >= $coolantWarnC °C)")
            if (voltAlert) add("Voltase aki di luar ambang (${String.format("%.1f", voltageV)} V)")
          }
          Text(
            text = "PERINGATAN: ${msgs.joinToString(" • ")}",
            style = MaterialTheme.typography.labelLarge,
            color = semantic.danger,
          )
        }
      }
    }
  }
}

@Composable
fun CockpitArcGauge(
  title: String,
  value: Double?,
  unit: String,
  minValue: Double,
  maxValue: Double,
  warningThreshold: Double? = null,
  formattedValue: String,
  compact: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalKokpitColors.current
  val primary = MaterialTheme.colorScheme.primary
  val targetFraction =
    if (value == null || maxValue <= minValue) {
      0f
    } else {
      ((value - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f)
    }
  val animatedFraction by
    animateFloatAsState(
      targetValue = targetFraction,
      animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
      label = "gauge_sweep",
    )

  val isAlert = value != null && warningThreshold != null && value >= warningThreshold
  val activeColor = if (isAlert) semantic.danger else primary
  val trackColor = semantic.gaugeTrack

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, if (isAlert) semantic.danger else semantic.cardBorder),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(if (compact) 8.dp else 12.dp).fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxWidth().aspectRatio(1.18f),
      ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
          val diameter = minOf(size.width, size.height)
          val strokeWidth = (diameter * 0.11f).coerceAtLeast(10f)
          val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
          val arcSize = Size(diameter, diameter)
          val startAngle = 135f
          val totalSweep = 270f

          // Background track
          drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = totalSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
          )

          // Redline / warning zone arc if configured
          if (warningThreshold != null && maxValue > minValue) {
            val warnFrac = ((warningThreshold - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f)
            drawArc(
              color = semantic.danger.copy(alpha = 0.28f),
              startAngle = startAngle + totalSweep * warnFrac,
              sweepAngle = totalSweep * (1f - warnFrac),
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
            )
          }

          // Active value arc
          if (value != null && animatedFraction > 0.005f) {
            drawArc(
              brush =
                Brush.sweepGradient(
                  listOf(activeColor.copy(alpha = 0.65f), activeColor),
                ),
              startAngle = startAngle,
              sweepAngle = totalSweep * animatedFraction,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
          }

          // Tick marks & needle tip indicator
          val center = Offset(size.width / 2f, size.height / 2f)
          val radius = diameter / 2f
          for (i in 0..8) {
            val angleDeg = startAngle + (totalSweep / 8f) * i
            val rad = angleDeg * (PI / 180.0)
            val outer =
              Offset(
                center.x + ((radius - strokeWidth * 0.72f) * cos(rad)).toFloat(),
                center.y + ((radius - strokeWidth * 0.72f) * sin(rad)).toFloat(),
              )
            val inner =
              Offset(
                center.x + ((radius - strokeWidth * 1.18f) * cos(rad)).toFloat(),
                center.y + ((radius - strokeWidth * 1.18f) * sin(rad)).toFloat(),
              )
            drawLine(
              color = trackColor.copy(alpha = 0.9f),
              start = inner,
              end = outer,
              strokeWidth = 2.5f,
            )
          }

          if (value != null) {
            val needleAngleDeg = startAngle + totalSweep * animatedFraction
            val rad = needleAngleDeg * (PI / 180.0)
            val tip =
              Offset(
                center.x + ((radius - strokeWidth * 0.6f) * cos(rad)).toFloat(),
                center.y + ((radius - strokeWidth * 0.6f) * sin(rad)).toFloat(),
              )
            val base =
              Offset(
                center.x + ((radius * 0.34f) * cos(rad)).toFloat(),
                center.y + ((radius * 0.34f) * sin(rad)).toFloat(),
              )
            drawLine(
              color = activeColor,
              start = base,
              end = tip,
              strokeWidth = 4.5f,
              cap = StrokeCap.Round,
            )
          }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = formattedValue,
            style =
              (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineMedium)
                .copy(fontFamily = JetBrainsMonoFontFamily),
            color = if (isAlert) semantic.danger else MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
          Text(
            text = unit,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun SingleLineChartCanvas(
  values: List<Double>,
  minY: Double,
  maxY: Double,
  lineColor: Color,
  modifier: Modifier = Modifier,
) {
  val gridColor = LocalKokpitColors.current.cardBorder
  Canvas(
    modifier =
      modifier
        .fillMaxWidth()
        .height(170.dp)
        .border(1.dp, gridColor, RoundedCornerShape(12.dp))
        .padding(12.dp),
  ) {
    // Horizontal reference lines
    for (i in 0..3) {
      val y = size.height * (i / 3f)
      drawLine(
        color = gridColor.copy(alpha = 0.45f),
        start = Offset(0f, y),
        end = Offset(size.width, y),
        strokeWidth = 1.5f,
      )
    }
    if (values.size < 2) return@Canvas
    val span = (maxY - minY).coerceAtLeast(1.0)
    val path = Path()
    values.forEachIndexed { idx, v ->
      val x = size.width * (idx.toFloat() / (values.size - 1).coerceAtLeast(1))
      val norm = ((v - minY) / span).toFloat().coerceIn(0f, 1f)
      val y = size.height * (1f - norm)
      if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
      path = path,
      color = lineColor,
      style = Stroke(width = 4.5f, cap = StrokeCap.Round),
    )
  }
}

@Composable
fun WeeklyTripBarChart(
  dayLabels: List<String>,
  distancesKm: List<Double>,
  modifier: Modifier = Modifier,
) {
  val primary = MaterialTheme.colorScheme.primary
  val border = LocalKokpitColors.current.cardBorder
  val maxDist = (distancesKm.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
  Column(modifier = modifier.fillMaxWidth()) {
    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(130.dp)
          .border(1.dp, border, RoundedCornerShape(12.dp))
          .padding(horizontal = 14.dp, vertical = 14.dp),
    ) {
      val count = distancesKm.size.coerceAtLeast(1)
      val slotWidth = size.width / count
      val barWidth = slotWidth * 0.52f
      distancesKm.forEachIndexed { idx, dist ->
        val barHeight = (size.height * (dist / maxDist).toFloat()).coerceAtLeast(if (dist > 0) 6f else 2f)
        val x = idx * slotWidth + (slotWidth - barWidth) / 2f
        val y = size.height - barHeight
        drawRect(
          color = if (dist > 0) primary else border.copy(alpha = 0.5f),
          topLeft = Offset(x, y),
          size = Size(barWidth, barHeight),
        )
      }
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
      dayLabels.forEach { label ->
        Text(
          text = label,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
fun HudMirrorDialog(
  speedText: String,
  speedUnit: String,
  rpmText: String,
  coolantText: String,
  onDismiss: () -> Unit,
) {
  var mirrored by remember { mutableStateOf(false) }
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      color = Color.Black,
      shape = RoundedCornerShape(20.dp),
      border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
      modifier = Modifier.fillMaxWidth(0.92f).padding(16.dp).testTag("hud_mirror_dialog"),
    ) {
      Column(
        modifier = Modifier.padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Mode HUD Kaca Depan", color = Color.White, style = MaterialTheme.typography.titleMedium)
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Flip, contentDescription = "Cermin HUD", tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Cermin", color = Color.White, style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.width(6.dp))
            Switch(
              checked = mirrored,
              onCheckedChange = { mirrored = it },
              modifier = Modifier.testTag("hud_mirror_switch"),
            )
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier =
            Modifier.fillMaxWidth()
              .graphicsLayer {
                scaleX = if (mirrored) -1f else 1f
              },
        ) {
          Text(
            text = speedText,
            style = MaterialTheme.typography.displayLarge.copy(fontSize = MaterialTheme.typography.displayLarge.fontSize * 1.6f),
            color = MaterialTheme.colorScheme.primary,
          )
          Text(text = speedUnit, color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(16.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("RPM", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
              Text(rpmText, color = Color.White, style = MaterialTheme.typography.headlineMedium)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text("COOLANT", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.labelMedium)
              Text(coolantText, color = Color.White, style = MaterialTheme.typography.headlineMedium)
            }
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().testTag("hud_close_button")) {
          Text("Tutup HUD")
        }
      }
    }
  }
}
