package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.obd.MultiSensorSeriesPoint
import com.example.obd.ObdPid
import com.example.obd.TelemetrySnapshot
import com.example.obd.formatSpeed
import com.example.obd.formatTemp
import com.example.ui.BatteryTestState
import com.example.ui.SingleChartSensor
import com.example.ui.components.SingleLineChartCanvas
import com.example.ui.components.VitalSensorCategoriesSection
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.util.Locale

@Composable
fun BatteryTestScreen(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
  batteryState: BatteryTestState,
  onStartTest: () -> Unit,
  onStopTest: () -> Unit,
  onMarkCondition: (String) -> Unit,
) {
  val semantic = LocalKokpitColors.current
  val currentAtrv = telemetry.freshAdapterVoltage(nowMs)
  val ecuVolt = telemetry.freshValue(ObdPid.ECU_VOLTAGE, nowMs)

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("battery_test_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Uji Aki & Tegangan Adaptor", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Grafik voltase ATRV (adaptor), rekam nilai min/maks, serta penandaan manual kondisi kontak ON dan idle.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text("VOLTASE ADAPTOR (ATRV)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = currentAtrv?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Icon(
              Icons.Default.BatteryChargingFull,
              contentDescription = "Voltase aki",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(36.dp),
            )
          }

          Text(
            text = "Tegangan Modul ECU (PID 0142): ${ecuVolt?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}",
            style = MaterialTheme.typography.bodyMedium,
          )

          Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Minimum Tercatat", style = MaterialTheme.typography.labelSmall)
                Text(
                  text = batteryState.minVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                  style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                )
              }
            }
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.weight(1f)) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text("Maksimum Tercatat", style = MaterialTheme.typography.labelSmall)
                Text(
                  text = batteryState.maxVoltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—",
                  style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                )
              }
            }
          }

          SingleLineChartCanvas(
            values = batteryState.samples.map { it.voltage },
            minY = 9.5,
            maxY = 16.0,
            lineColor = MaterialTheme.colorScheme.primary,
          )

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = if (batteryState.isRecording) onStopTest else onStartTest,
              modifier = Modifier.weight(1f).testTag("battery_record_toggle_button"),
            ) {
              Text(if (batteryState.isRecording) "Hentikan Rekam" else "Mulai Rekam")
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { onMarkCondition("Kontak ON") },
              modifier = Modifier.weight(1f).testTag("battery_mark_on_button"),
            ) {
              Text("Tandai Kontak ON")
            }
            FilledTonalButton(
              onClick = { onMarkCondition("Mesin Idle") },
              modifier = Modifier.weight(1f).testTag("battery_mark_idle_button"),
            ) {
              Text("Tandai Mesin Idle")
            }
          }

          batteryState.lastMarker?.let { marker ->
            Text("Penanda Terakhir: $marker", style = MaterialTheme.typography.bodyMedium, color = semantic.normal)
          }

          Text(
            text = "Ambang peringatan voltase: ${prefs.voltageLowWarning}V – ${prefs.voltageHighWarning}V. Catatan: Nilai ATRV bukan uji beban starter otomatis atau diagnosis kesehatan aki.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SensorsScreen(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
  selectedSingleSensor: SingleChartSensor,
  singleHistory: List<Double>,
  selectedMultiPids: List<ObdPid>,
  multiSeries: List<MultiSensorSeriesPoint>,
  isRescanning: Boolean = false,
  onSelectSingleSensor: (SingleChartSensor) -> Unit,
  onToggleFavorite: (ObdPid) -> Unit,
  onToggleMultiPid: (ObdPid) -> Unit,
  onExportCsvUri: (android.net.Uri) -> Unit,
  onRescanNissanSensors: () -> Unit = {},
  onApplyVitalDashboardPreset: () -> Unit = {},
) {
  val semantic = LocalKokpitColors.current
  var showMultiGraph by remember { mutableStateOf(false) }
  var showVitalOnly by remember { mutableStateOf(true) }

  val csvCreateLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("text/csv"),
      onResult = { uri -> uri?.let(onExportCsvUri) },
    )

  val allPids = ObdPid.entries.sortedByDescending { prefs.favoritePids.contains(it) }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("sensors_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Sensor Live & Grafik", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Data kedaluwarsa >30 detik otomatis dibuang dan ditampilkan sebagai —.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        OutlinedButton(
          onClick = { csvCreateLauncher.launch("telemetri_kokpit_${System.currentTimeMillis()}.csv") },
          modifier = Modifier.testTag("export_csv_button"),
        ) {
          Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("CSV")
        }
      }
    }

    if (telemetry.connectionStatus != com.example.obd.ConnectionStatus.DISCONNECTED) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          border = BorderStroke(1.dp, semantic.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Protokol: ${telemetry.protocolDesc}",
                  style = MaterialTheme.typography.labelLarge,
                )
                val sub =
                  buildList {
                    telemetry.ecuPartNumber?.let { add("Part ECU: $it") }
                    telemetry.pollRateHz?.let { add(String.format(Locale.US, "Refresh: %.1f Hz", it)) }
                    add("PID Aktif: ${telemetry.supportedPids.size}")
                  }.joinToString(" • ")
                Text(
                  text = sub,
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              FilledTonalButton(
                onClick = onRescanNissanSensors,
                enabled = !isRescanning,
                modifier = Modifier.testTag("sensors_rescan_nissan_button"),
              ) {
                Text(if (isRescanning) "Memindai..." else "Pindai CID 22")
              }
            }
          }
        }
      }
    }

    // Graph Mode Toggle Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = !showMultiGraph,
              onClick = { showMultiGraph = false },
              label = { Text("Grafik Tunggal (60 Sampel)") },
              modifier = Modifier.testTag("single_chart_tab"),
            )
            FilterChip(
              selected = showMultiGraph,
              onClick = { showMultiGraph = true },
              label = { Text("Multi-Sensor (Maks 3)") },
              modifier = Modifier.testTag("multi_chart_tab"),
            )
          }

          if (!showMultiGraph) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              SingleChartSensor.entries.forEach { s ->
                FilterChip(
                  selected = selectedSingleSensor == s,
                  onClick = { onSelectSingleSensor(s) },
                  label = { Text(s.label) },
                )
              }
            }
            SingleLineChartCanvas(
              values = singleHistory,
              minY = selectedSingleSensor.min,
              maxY = selectedSingleSensor.max,
              lineColor = MaterialTheme.colorScheme.primary,
            )
          } else {
            Text(
              text = "Pilih hingga 3 sensor (tiap garis dinormalisasi ke rentang skalanya):",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(
                ObdPid.RPM,
                ObdPid.SPEED,
                ObdPid.COOLANT,
                ObdPid.ENGINE_LOAD,
                ObdPid.THROTTLE,
                ObdPid.MAF,
                ObdPid.STFT,
                ObdPid.LTFT,
                ObdPid.IGNITION_TIMING,
              ).forEach { pid ->
                val idx = selectedMultiPids.indexOf(pid)
                FilterChip(
                  selected = idx >= 0,
                  onClick = { onToggleMultiPid(pid) },
                  label = { Text(pid.shortLabel) },
                )
              }
            }
            MultiSensorChartCanvas(
              pids = selectedMultiPids,
              series = multiSeries,
            )
          }
        }
      }
    }

    // Nissan CONSULT-II Service 22 Extra Sensors (if discovered)
    if (telemetry.extraMetrics.isNotEmpty()) {
      item {
        Text(
          text = "Sensor Tambahan Nissan Service 22 (${telemetry.extraMetrics.size})",
          style = MaterialTheme.typography.titleMedium,
        )
      }
      items(telemetry.extraMetrics.values.toList(), key = { "extra_${it.key}" }) { extra ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, semantic.cardBorder),
          modifier = Modifier.fillMaxWidth().testTag("extra_sensor_row_${extra.cidHex}"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(extra.label, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "CID ${extra.cidHex} • Raw: ${extra.rawHex}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
              text = extra.formattedValue,
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // Live Sensor List view selector: 4 Vital Categories vs All PIDs
    item {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        FilterChip(
          selected = showVitalOnly,
          onClick = { showVitalOnly = true },
          label = { Text("10 Sensor Vital (4 Kategori)") },
          modifier = Modifier.testTag("sensors_filter_vital_chip"),
        )
        FilterChip(
          selected = !showVitalOnly,
          onClick = { showVitalOnly = false },
          label = { Text("Semua PID ECU") },
          modifier = Modifier.testTag("sensors_filter_all_chip"),
        )
      }
    }

    if (showVitalOnly) {
      item {
        VitalSensorCategoriesSection(
          telemetry = telemetry,
          useFahrenheit = prefs.useFahrenheit,
          nowMs = nowMs,
          showApplyPresetButton = true,
          onApplyPreset = onApplyVitalDashboardPreset,
        )
      }
    } else {
      item {
        Text("Daftar PID ECU & Favorit", style = MaterialTheme.typography.titleMedium)
      }

      items(allPids, key = { it.name }) { pid ->
      val rawVal = telemetry.freshValue(pid, nowMs)
      val formatted = formatPidForDisplay(pid, rawVal, prefs)
      val isFav = prefs.favoritePids.contains(pid)
      val isSupported = telemetry.supportedPids.isEmpty() || telemetry.supportedPids.contains(pid.pidNumber)
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth().testTag("sensor_row_${pid.pidHex}"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(pid.label, style = MaterialTheme.typography.titleMedium)
            Text(
              text = "PID ${pid.pidHex} • ${if (isSupported) "Didukung ECU" else "Tidak merespons di ECU"}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = formatted,
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
              color = if (rawVal != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(
              onClick = { onToggleFavorite(pid) },
              modifier = Modifier.testTag("fav_toggle_${pid.pidHex}"),
            ) {
              Icon(
                imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = if (isFav) "Hapus favorit" else "Tambah favorit",
                tint = if (isFav) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
    }
  }
}

@Composable
private fun MultiSensorChartCanvas(
  pids: List<ObdPid>,
  series: List<MultiSensorSeriesPoint>,
) {
  val semantic = LocalKokpitColors.current
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Canvas(
      modifier =
        Modifier.fillMaxWidth()
          .height(175.dp)
          .border(1.dp, semantic.cardBorder, RoundedCornerShape(12.dp))
          .padding(12.dp),
    ) {
      for (i in 0..3) {
        val y = size.height * (i / 3f)
        drawLine(
          color = semantic.cardBorder.copy(alpha = 0.45f),
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1.5f,
        )
      }
      if (series.size < 2) return@Canvas
      pids.forEachIndexed { lineIdx, pid ->
        val color = semantic.chartSeries[lineIdx % semantic.chartSeries.size]
        val span = (pid.maxGraph - pid.minGraph).coerceAtLeast(1.0)
        val path = Path()
        var started = false
        series.forEachIndexed { xIdx, pt ->
          val v = pt.values[pid]
          if (v != null) {
            val x = size.width * (xIdx.toFloat() / (series.size - 1).coerceAtLeast(1))
            val norm = ((v - pid.minGraph) / span).toFloat().coerceIn(0f, 1f)
            val y = size.height * (1f - norm)
            if (!started) {
              path.moveTo(x, y)
              started = true
            } else {
              path.lineTo(x, y)
            }
          }
        }
        if (started) {
          drawPath(path = path, color = color, style = Stroke(width = 4f, cap = StrokeCap.Round))
        }
      }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      pids.forEachIndexed { idx, pid ->
        val color = semantic.chartSeries[idx % semantic.chartSeries.size]
        Text(
          text = "■ ${pid.shortLabel} (${pid.baseUnit})",
          color = color,
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }
  }
}

private fun formatPidForDisplay(pid: ObdPid, value: Double?, prefs: AppPreferences): String {
  if (value == null) return "—"
  return when (pid) {
    ObdPid.SPEED -> "${formatSpeed(value, prefs.useMph)} ${if (prefs.useMph) "mph" else "km/jam"}"
    ObdPid.COOLANT, ObdPid.IAT -> formatTemp(value, prefs.useFahrenheit)
    ObdPid.RPM -> "${value.toInt()} rpm"
    ObdPid.ENGINE_LOAD, ObdPid.THROTTLE -> "${value.toInt()} %"
    ObdPid.STFT, ObdPid.LTFT -> String.format(Locale.US, "%+.1f %%", value)
    ObdPid.MAF -> String.format(Locale.US, "%.1f g/s", value)
    ObdPid.O2_B1S1 -> String.format(Locale.US, "%.2f V", value)
    ObdPid.IGNITION_TIMING -> String.format(Locale.US, "%.1f° BTDC", value)
    ObdPid.ECU_VOLTAGE -> String.format(Locale.US, "%.2f V", value)
    ObdPid.MAP, ObdPid.FUEL_PRESSURE -> "${value.toInt()} kPa"
    ObdPid.DIST_SINCE_CLEAR -> "${value.toInt()} km"
  }
}
