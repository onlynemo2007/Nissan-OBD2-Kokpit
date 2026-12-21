package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.obd.TelemetrySnapshot
import com.example.obd.VitalHealthStatus
import com.example.obd.VitalSensorCategory
import com.example.obd.VitalSensorEvaluation
import com.example.obd.VitalSensorEvaluator
import com.example.obd.VitalSensorId
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VitalSensorCategoriesSection(
  telemetry: TelemetrySnapshot,
  useFahrenheit: Boolean,
  nowMs: Long,
  showApplyPresetButton: Boolean = true,
  onApplyPreset: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val semantic = LocalKokpitColors.current
  val evaluations =
    remember(telemetry.samples, telemetry.adapterVoltage, telemetry.extraMetrics, useFahrenheit, nowMs / 500L) {
      VitalSensorEvaluator.evaluateAll(telemetry, useFahrenheit, nowMs)
    }
  val grouped = remember(evaluations) { evaluations.groupBy { it.id.category } }

  val normalCount = evaluations.count { it.status == VitalHealthStatus.NORMAL || it.status == VitalHealthStatus.INFO_LOAD }
  val warnCount = evaluations.count { it.status == VitalHealthStatus.WARNING }
  val critCount = evaluations.count { it.status == VitalHealthStatus.CRITICAL }
  val missingCount = evaluations.count { it.status == VitalHealthStatus.NO_DATA }

  var expandedSensor by remember { mutableStateOf<VitalSensorId?>(null) }

  Column(
    modifier = modifier.fillMaxWidth().testTag("vital_sensor_categories_section"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "10 Sensor Vital (4 Kategori)",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
          text = "Panduan rentang normal mesin MR18DE & OBD-II.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      if (showApplyPresetButton) {
        FilledTonalButton(
          onClick = onApplyPreset,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("apply_vital_preset_button"),
        ) {
          Icon(
            Icons.Default.DashboardCustomize,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Pasang 10 Gauge", style = MaterialTheme.typography.labelMedium)
        }
      }
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      SummaryPill("Normal/Aktif: $normalCount", semantic.normal)
      if (warnCount > 0) SummaryPill("Waspada: $warnCount", semantic.warning)
      if (critCount > 0) SummaryPill("Perlu Cek: $critCount", semantic.danger)
      if (missingCount > 0) SummaryPill("Menunggu: $missingCount", MaterialTheme.colorScheme.onSurfaceVariant)
    }

    VitalSensorCategory.entries.forEach { category ->
      val items = grouped[category].orEmpty()
      val catIcon = categoryIcon(category)
      val catAccent =
        when (category) {
          VitalSensorCategory.FUEL_AIR -> MaterialTheme.colorScheme.primary
          VitalSensorCategory.IGNITION_LOAD -> semantic.warning
          VitalSensorCategory.COOLING_TEMP -> semantic.danger
          VitalSensorCategory.ELECTRICAL -> semantic.normal
        }

      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier =
          Modifier.fillMaxWidth()
            .testTag("vital_category_card_${category.name.lowercase(Locale.ROOT)}"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier.size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .background(catAccent.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = catIcon,
                contentDescription = category.shortTitle,
                tint = catAccent,
                modifier = Modifier.size(20.dp),
              )
            }
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = category.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = category.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.6f))

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.forEachIndexed { idx, eval ->
              val isExpanded = expandedSensor == eval.id
              VitalSensorRow(
                eval = eval,
                expanded = isExpanded,
                onClick = { expandedSensor = if (isExpanded) null else eval.id },
              )
              if (idx < items.lastIndex) {
                HorizontalDivider(color = semantic.cardBorder.copy(alpha = 0.35f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VitalSensorRow(
  eval: VitalSensorEvaluation,
  expanded: Boolean,
  onClick: () -> Unit,
) {
  val semantic = LocalKokpitColors.current
  val statusColor =
    when (eval.status) {
      VitalHealthStatus.NORMAL -> semantic.normal
      VitalHealthStatus.INFO_LOAD -> MaterialTheme.colorScheme.primary
      VitalHealthStatus.WARNING -> semantic.warning
      VitalHealthStatus.CRITICAL -> semantic.danger
      VitalHealthStatus.NO_DATA -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 6.dp, horizontal = 4.dp)
        .testTag("vital_sensor_row_${eval.id.name.lowercase(Locale.ROOT)}"),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = eval.id.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
          ) {
            Text(
              text = eval.id.pidLabel,
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
          eval.sourceTag?.let { src ->
            Surface(
              shape = RoundedCornerShape(4.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
            ) {
              Text(
                text = src,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = "Normal: ${eval.id.normalRangeText}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = eval.formattedValue,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            fontWeight = FontWeight.Bold,
            color =
              if (eval.value != null) statusColor
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(
              modifier =
                Modifier.size(7.dp)
                  .clip(CircleShape)
                  .background(statusColor),
            )
            Text(
              text = eval.status.badgeText,
              style = MaterialTheme.typography.labelSmall,
              color = statusColor,
            )
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = if (expanded) "Tutup panduan" else "Lihat panduan",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }

    AnimatedVisibility(visible = expanded) {
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = statusColor.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.30f)),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
      ) {
        Row(
          modifier = Modifier.padding(10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = statusColor,
            modifier = Modifier.size(16.dp).padding(top = 2.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = eval.diagnosticHint,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (eval.diagnosticHint != eval.id.guideNote) {
              Text(
                text = "Catatan: ${eval.id.guideNote}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SummaryPill(text: String, color: Color) {
  Surface(
    shape = RoundedCornerShape(50),
    color = color.copy(alpha = 0.14f),
    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

private fun categoryIcon(category: VitalSensorCategory): ImageVector =
  when (category) {
    VitalSensorCategory.FUEL_AIR -> Icons.Default.LocalGasStation
    VitalSensorCategory.IGNITION_LOAD -> Icons.Default.Speed
    VitalSensorCategory.COOLING_TEMP -> Icons.Default.Thermostat
    VitalSensorCategory.ELECTRICAL -> Icons.Default.Bolt
  }
