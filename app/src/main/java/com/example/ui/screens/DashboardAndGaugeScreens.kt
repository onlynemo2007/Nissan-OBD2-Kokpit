package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.AppPreferences
import com.example.data.local.DashboardGaugeId
import com.example.data.local.DashboardWidgetId
import com.example.data.local.VehicleEntity
import com.example.obd.ConnectionStatus
import com.example.obd.ObdPid
import com.example.obd.TelemetrySnapshot
import com.example.obd.formatFuelEconomy
import com.example.obd.formatSpeed
import com.example.obd.formatTemp
import com.example.ui.ActiveTripState
import com.example.ui.components.CockpitArcGauge
import com.example.ui.components.HudMirrorDialog
import com.example.ui.components.SimulationAndStatusBanner
import com.example.ui.components.VitalSensorCategoriesSection
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
  activeVehicle: VehicleEntity?,
  activeTrip: ActiveTripState,
  onOpenGauges: () -> Unit,
  onOpenUnits: () -> Unit,
  onOpenDiagnostics: () -> Unit,
  onOpenConnection: () -> Unit,
  onOpenConnectionStatus: () -> Unit = onOpenConnection,
  onOpenNissanConsult: () -> Unit = onOpenConnection,
  onUseConsultProfile: () -> Unit = {},
  onReconnect: () -> Unit = {},
  onRescanNissanSensors: () -> Unit = {},
  isRescanning: Boolean = false,
  onToggleDashboardGauge: (DashboardGaugeId) -> Unit = {},
  onMoveDashboardGauge: (DashboardGaugeId, Int) -> Unit = { _, _ -> },
  onSetDashboardGaugeColumns: (Int) -> Unit = {},
  onResetDashboardGauges: () -> Unit = {},
  onApplyVitalDashboardPreset: () -> Unit = {},
  onUpdateGaugeAlerts: (Int?, Int?, Int?, Double?, Double?) -> Unit = { _, _, _, _, _ -> },
) {
  var showHud by remember { mutableStateOf(false) }
  var showGaugeCustomizer by remember { mutableStateOf(false) }
  val semantic = LocalKokpitColors.current

  val speedKmh = telemetry.freshValue(ObdPid.SPEED, nowMs)
  val rpm = telemetry.freshValue(ObdPid.RPM, nowMs)
  val coolantC = telemetry.freshValue(ObdPid.COOLANT, nowMs)
  val voltage = telemetry.freshAdapterVoltage(nowMs)
  val ecuVolt = telemetry.freshValue(ObdPid.ECU_VOLTAGE, nowMs)
  val load = telemetry.freshValue(ObdPid.ENGINE_LOAD, nowMs)
  val throttle = telemetry.freshValue(ObdPid.THROTTLE, nowMs)
  val maf = telemetry.freshValue(ObdPid.MAF, nowMs)
  val stft = telemetry.freshValue(ObdPid.STFT, nowMs)
  val ltft = telemetry.freshValue(ObdPid.LTFT, nowMs)
  val iat = telemetry.freshValue(ObdPid.IAT, nowMs)
  val mapKpa = telemetry.freshValue(ObdPid.MAP, nowMs)
  val o2b1s1 = telemetry.freshValue(ObdPid.O2_B1S1, nowMs)
  val fuelPress = telemetry.freshValue(ObdPid.FUEL_PRESSURE, nowMs)

  val speedUnitLabel = if (prefs.useMph) "mph" else "km/jam"
  val speedDisplay = formatSpeed(speedKmh, prefs.useMph)
  val rpmDisplay = rpm?.let { "${it.toInt()}" } ?: "—"
  val coolantDisplay = formatTemp(coolantC, prefs.useFahrenheit)

  if (showHud) {
    HudMirrorDialog(
      speedText = speedDisplay,
      speedUnit = speedUnitLabel,
      rpmText = rpmDisplay,
      coolantText = coolantDisplay,
      onDismiss = { showHud = false },
    )
  }

  if (showGaugeCustomizer) {
    DashboardGaugeCustomizerDialog(
      prefs = prefs,
      telemetry = telemetry,
      nowMs = nowMs,
      onToggleGauge = onToggleDashboardGauge,
      onMoveGauge = onMoveDashboardGauge,
      onSetColumns = onSetDashboardGaugeColumns,
      onResetDefaults = onResetDashboardGauges,
      onApplyVitalPreset = onApplyVitalDashboardPreset,
      onUpdateAlerts = onUpdateGaugeAlerts,
      onDismiss = { showGaugeCustomizer = false },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("dashboard_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      SimulationAndStatusBanner(
        connectionStatus = telemetry.connectionStatus,
        coolantC = coolantC,
        coolantWarnC = prefs.coolantWarningC,
        voltageV = voltage,
        voltLow = prefs.voltageLowWarning,
        voltHigh = prefs.voltageHighWarning,
      )
    }

    if (
      (telemetry.connectionStatus == ConnectionStatus.ECU_CONNECTED ||
        telemetry.connectionStatus == ConnectionStatus.ADAPTER_READY) &&
        speedKmh == null &&
        rpm == null &&
        coolantC == null
    ) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          border = BorderStroke(1.dp, semantic.warning.copy(alpha = 0.6f)),
          modifier = Modifier.fillMaxWidth().testTag("dashboard_no_sensor_hint_card"),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Menunggu Data Sensor ECU",
              style = MaterialTheme.typography.titleMedium,
              color = semantic.warning,
            )
            Text(
              text =
                telemetry.lastError
                  ?: "Protokol aktif: ${telemetry.protocolDesc} (${telemetry.supportedPids.size} PID terdeteksi). Jika nilai masih '—', aktifkan Profil Nissan CONSULT-II atau periksa log di Status Koneksi.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = onUseConsultProfile,
              modifier = Modifier.fillMaxWidth().testTag("dashboard_use_consult_profile_button"),
            ) {
              Text("Aktifkan Profil Nissan CONSULT-II")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              FilledTonalButton(
                onClick = onOpenConnectionStatus,
                modifier = Modifier.weight(1f).testTag("dashboard_check_logs_button"),
              ) {
                Text("Cek Log")
              }
              FilledTonalButton(
                onClick = onOpenNissanConsult,
                modifier = Modifier.weight(1f).testTag("dashboard_open_consult_button"),
              ) {
                Text("K-Line L10")
              }
              OutlinedButton(
                onClick = onReconnect,
                modifier = Modifier.weight(1f).testTag("dashboard_reconnect_button"),
              ) {
                Text("Ulangi")
              }
            }
          }
        }
      }
    }

    // Speedometer Hero + Compact RPM Gauge
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = "KECEPATAN KENDARAAN",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(verticalAlignment = Alignment.Bottom) {
                Text(
                  text = speedDisplay,
                  style = MaterialTheme.typography.displayLarge,
                  color = MaterialTheme.colorScheme.primary,
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag("dashboard_speed_value"),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = speedUnitLabel,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.padding(bottom = 8.dp),
                )
              }
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "KONSUMSI SESAAT",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = formatFuelEconomy(activeTrip.instantaneousKmPerL, prefs.useLPer100Km),
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                color = semantic.normal,
              )
              Spacer(modifier = Modifier.height(6.dp))
              Surface(
                shape = RoundedCornerShape(8.dp),
                color =
                  when (telemetry.milOn) {
                    true -> semantic.danger.copy(alpha = 0.16f)
                    false -> semantic.normal.copy(alpha = 0.14f)
                    null -> MaterialTheme.colorScheme.surfaceVariant
                  },
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    Icons.Default.Warning,
                    contentDescription = "Status MIL",
                    tint = if (telemetry.milOn == true) semantic.danger else semantic.normal,
                    modifier = Modifier.size(14.dp),
                  )
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(
                    text =
                      when (telemetry.milOn) {
                        true -> "MIL ON (${telemetry.ecuDtcCount ?: 0})"
                        false -> "MIL OFF"
                        null -> "MIL —"
                      },
                    style = MaterialTheme.typography.labelSmall,
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "INSTRUMEN GAUGE (${prefs.dashboardGauges.size} • ${prefs.dashboardGaugeColumns} KOLOM)",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
              onClick = { showGaugeCustomizer = true },
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              modifier = Modifier.testTag("dashboard_customize_gauges_button"),
            ) {
              Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Pilih & Atur")
            }
          }
          Spacer(modifier = Modifier.height(6.dp))

          val cols = prefs.dashboardGaugeColumns.coerceIn(1, 3)
          val gaugeRows = prefs.dashboardGauges.chunked(cols)
          Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            gaugeRows.forEach { rowItems ->
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                rowItems.forEach { gaugeId ->
                  val spec = resolveDashboardGaugeSpec(gaugeId, telemetry, prefs, nowMs)
                  CockpitArcGauge(
                    title = spec.title,
                    value = spec.value,
                    unit = spec.unit,
                    minValue = spec.minValue,
                    maxValue = spec.maxValue,
                    warningThreshold = spec.warningThreshold,
                    formattedValue = spec.formattedValue,
                    compact = cols == 3,
                    modifier =
                      Modifier.weight(1f)
                        .clickable { showGaugeCustomizer = true }
                        .testTag("dashboard_gauge_${gaugeId.name.lowercase(Locale.ROOT)}"),
                  )
                }
                repeat(cols - rowItems.size) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { showHud = true },
              modifier = Modifier.weight(1f).testTag("dashboard_hud_button"),
            ) {
              Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("HUD")
            }
            FilledTonalButton(
              onClick = onOpenGauges,
              modifier = Modifier.weight(1f).testTag("dashboard_gauge_button"),
            ) {
              Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("6 Gauge")
            }
            OutlinedButton(
              onClick = onOpenUnits,
              modifier = Modifier.weight(1f).testTag("dashboard_units_button"),
            ) {
              Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Widget")
            }
          }
        }
      }
    }

    // 10 Vital Sensors across 4 Categories (MR18DE / OBD-II Health Guide)
    item {
      VitalSensorCategoriesSection(
        telemetry = telemetry,
        useFahrenheit = prefs.useFahrenheit,
        nowMs = nowMs,
        showApplyPresetButton = true,
        onApplyPreset = onApplyVitalDashboardPreset,
      )
    }

    // Selected Dashboard Sensor Widgets
    item {
      Text(
        text = "Widget Sensor Aktif",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(8.dp))
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        maxItemsInEachRow = 2,
      ) {
        prefs.enabledWidgets.forEach { widget ->
          val (label, valueText) =
            when (widget) {
              DashboardWidgetId.RPM -> "RPM Mesin" to (rpm?.let { "${it.toInt()} rpm" } ?: "—")
              DashboardWidgetId.COOLANT -> "Suhu Coolant" to coolantDisplay
              DashboardWidgetId.VOLTAGE ->
                "Voltase Adaptor" to (voltage?.let { String.format(Locale.US, "%.2f V", it) } ?: "—")
              DashboardWidgetId.LOAD ->
                "Beban Mesin" to (load?.let { "${it.toInt()} %" } ?: "—")
              DashboardWidgetId.THROTTLE ->
                "Posisi Throttle" to (throttle?.let { "${it.toInt()} %" } ?: "—")
              DashboardWidgetId.MAF ->
                "Aliran Udara (MAF)" to (maf?.let { String.format(Locale.US, "%.1f g/s", it) } ?: "—")
              DashboardWidgetId.STFT ->
                "Koreksi BBM (STFT)" to (stft?.let { String.format(Locale.US, "%+.1f %%", it) } ?: "—")
              DashboardWidgetId.IAT ->
                "Suhu Intake (IAT)" to formatTemp(iat, prefs.useFahrenheit)
            }
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, semantic.cardBorder),
            modifier = Modifier.fillMaxWidth(0.48f),
          ) {
            Column(modifier = Modifier.padding(12.dp)) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = valueText,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    // Extended Nissan CONSULT-II / EconTool Live Sensor Panel (shows all remaining active sensors + ECU Info)
    val extraLiveCards = buildList {
      if (!prefs.enabledWidgets.contains(DashboardWidgetId.LOAD) && load != null) {
        add("Beban Mesin" to "${load.toInt()} %")
      }
      if (!prefs.enabledWidgets.contains(DashboardWidgetId.THROTTLE) && throttle != null) {
        add("Posisi Throttle" to "${throttle.toInt()} %")
      }
      if (!prefs.enabledWidgets.contains(DashboardWidgetId.MAF) && maf != null) {
        add("Aliran Udara (MAF)" to String.format(Locale.US, "%.1f g/s", maf))
      }
      if (!prefs.enabledWidgets.contains(DashboardWidgetId.STFT) && stft != null) {
        add("STFT (A/F Alpha)" to String.format(Locale.US, "%+.1f %%", stft))
      }
      if (ltft != null) {
        add("LTFT (Self-Learn)" to String.format(Locale.US, "%+.1f %%", ltft))
      }
      if (!prefs.enabledWidgets.contains(DashboardWidgetId.IAT) && iat != null) {
        add("Suhu Intake (IAT)" to formatTemp(iat, prefs.useFahrenheit))
      }
      if (mapKpa != null) {
        add("Tekanan Intake (MAP)" to "${mapKpa.toInt()} kPa")
      }
      if (o2b1s1 != null) {
        add("Sensor O2 B1S1" to String.format(Locale.US, "%.2f V", o2b1s1))
      }
      if (fuelPress != null) {
        add("Tekanan BBM" to "${fuelPress.toInt()} kPa")
      }
      if (ecuVolt != null && !prefs.enabledWidgets.contains(DashboardWidgetId.VOLTAGE)) {
        add("Voltase ECU" to String.format(Locale.US, "%.2f V", ecuVolt))
      }
      telemetry.extraMetrics.values.forEach { extra ->
        add(extra.label to extra.formattedValue)
      }
    }

    if (telemetry.connectionStatus == ConnectionStatus.ECU_CONNECTED || extraLiveCards.isNotEmpty()) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Sensor Lengkap ECU (${extraLiveCards.size})",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            val infoLine =
              buildList {
                telemetry.ecuPartNumber?.let { add("ECU $it") }
                telemetry.pollRateHz?.let { add(String.format(Locale.US, "%.1f Hz", it)) }
              }.joinToString(" • ")
            if (infoLine.isNotEmpty()) {
              Text(
                text = infoLine,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
              )
            }
          }
          if (telemetry.connectionStatus == ConnectionStatus.ECU_CONNECTED) {
            OutlinedButton(
              onClick = onRescanNissanSensors,
              enabled = !isRescanning,
              modifier = Modifier.testTag("dashboard_rescan_cid_button"),
            ) {
              Text(if (isRescanning) "Memindai..." else "Pindai CID 22")
            }
          }
        }
        if (extraLiveCards.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            maxItemsInEachRow = 2,
          ) {
            extraLiveCards.forEach { (label, valueText) ->
              Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, semantic.cardBorder),
                modifier = Modifier.fillMaxWidth(0.48f),
              ) {
                Column(modifier = Modifier.padding(12.dp)) {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = valueText,
                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }
    }

    // Manual Odometer Card (Uses first garage vehicle, explicitly manual)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth().testTag("dashboard_odometer_card"),
      ) {
        Row(
          modifier = Modifier.padding(16.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              Icons.Default.DirectionsCar,
              contentDescription = "Kendaraan aktif",
              tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text(
                text = activeVehicle?.name ?: "Kendaraan Utama",
                style = MaterialTheme.typography.titleMedium,
              )
              Text(
                text =
                  "Odometer Manual: ${activeVehicle?.manualOdometerKm ?: 0} km (tidak dibaca dari ECU)",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    // Quick Action Row
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = onOpenDiagnostics,
          modifier = Modifier.weight(1f).testTag("dashboard_quick_scan_button"),
        ) {
          Text("Scan DTC")
        }
        OutlinedButton(
          onClick = onOpenConnection,
          modifier = Modifier.weight(1f).testTag("dashboard_quick_conn_button"),
        ) {
          Text("Atur Koneksi")
        }
      }
    }
  }
}

@Composable
fun GaugeSixScreen(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
) {
  val rpm = telemetry.freshValue(ObdPid.RPM, nowMs)
  val speed = telemetry.freshValue(ObdPid.SPEED, nowMs)
  val coolant = telemetry.freshValue(ObdPid.COOLANT, nowMs)
  val voltage = telemetry.freshAdapterVoltage(nowMs)
  val load = telemetry.freshValue(ObdPid.ENGINE_LOAD, nowMs)
  val throttle = telemetry.freshValue(ObdPid.THROTTLE, nowMs)

  val speedUnit = if (prefs.useMph) "mph" else "km/jam"

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("gauge_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
        text = "6 Gauge Instrumen Mesin",
        style = MaterialTheme.typography.headlineMedium,
      )
      Text(
        text = "Pembacaan gauge langsung dari ECU & adaptor.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        CockpitArcGauge(
          title = "Putaran RPM",
          value = rpm,
          unit = "rpm",
          minValue = 0.0,
          maxValue = prefs.rpmMaxScale.toDouble(),
          warningThreshold = prefs.rpmMaxScale * 0.85,
          formattedValue = rpm?.let { "${it.toInt()}" } ?: "—",
          modifier = Modifier.weight(1f),
        )
        CockpitArcGauge(
          title = "Kecepatan",
          value = speed?.let { if (prefs.useMph) it * 0.621371 else it },
          unit = speedUnit,
          minValue = 0.0,
          maxValue = prefs.speedMaxScale.toDouble(),
          formattedValue = formatSpeed(speed, prefs.useMph),
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        CockpitArcGauge(
          title = "Suhu Coolant",
          value = coolant?.let { if (prefs.useFahrenheit) it * 9.0 / 5.0 + 32.0 else it },
          unit = if (prefs.useFahrenheit) "°F" else "°C",
          minValue = 0.0,
          maxValue = if (prefs.useFahrenheit) 260.0 else 130.0,
          warningThreshold =
            if (prefs.useFahrenheit) prefs.coolantWarningC * 9.0 / 5.0 + 32.0
            else prefs.coolantWarningC.toDouble(),
          formattedValue = coolant?.let {
            if (prefs.useFahrenheit) "${(it * 9.0 / 5.0 + 32.0).toInt()}" else "${it.toInt()}"
          } ?: "—",
          modifier = Modifier.weight(1f),
        )
        CockpitArcGauge(
          title = "Voltase Adaptor",
          value = voltage,
          unit = "Volt",
          minValue = 9.0,
          maxValue = 16.0,
          warningThreshold = prefs.voltageHighWarning,
          formattedValue = voltage?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        CockpitArcGauge(
          title = "Beban Mesin",
          value = load,
          unit = "%",
          minValue = 0.0,
          maxValue = 100.0,
          warningThreshold = 90.0,
          formattedValue = load?.let { "${it.toInt()}" } ?: "—",
          modifier = Modifier.weight(1f),
        )
        CockpitArcGauge(
          title = "Throttle",
          value = throttle,
          unit = "%",
          minValue = 0.0,
          maxValue = 100.0,
          formattedValue = throttle?.let { "${it.toInt()}" } ?: "—",
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

private data class ResolvedGaugeSpec(
  val title: String,
  val value: Double?,
  val unit: String,
  val minValue: Double,
  val maxValue: Double,
  val warningThreshold: Double?,
  val formattedValue: String,
)

private fun resolveDashboardGaugeSpec(
  gaugeId: DashboardGaugeId,
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
): ResolvedGaugeSpec {
  return when (gaugeId) {
    DashboardGaugeId.RPM -> {
      val v = telemetry.freshValue(ObdPid.RPM, nowMs)
      ResolvedGaugeSpec(
        title = gaugeId.label,
        value = v,
        unit = "rpm",
        minValue = 0.0,
        maxValue = prefs.rpmMaxScale.toDouble(),
        warningThreshold = prefs.rpmMaxScale * 0.82,
        formattedValue = v?.let { "${it.toInt()}" } ?: "—",
      )
    }
    DashboardGaugeId.SPEED -> {
      val kmh = telemetry.freshValue(ObdPid.SPEED, nowMs)
      val conv = kmh?.let { if (prefs.useMph) it * 0.621371 else it }
      ResolvedGaugeSpec(
        title = gaugeId.label,
        value = conv,
        unit = if (prefs.useMph) "mph" else "km/jam",
        minValue = 0.0,
        maxValue = prefs.speedMaxScale.toDouble(),
        warningThreshold = null,
        formattedValue = formatSpeed(kmh, prefs.useMph),
      )
    }
    DashboardGaugeId.COOLANT -> {
      val c = telemetry.freshValue(ObdPid.COOLANT, nowMs)
      val disp = c?.let { if (prefs.useFahrenheit) it * 9.0 / 5.0 + 32.0 else it }
      ResolvedGaugeSpec(
        title = gaugeId.label,
        value = disp,
        unit = if (prefs.useFahrenheit) "°F" else "°C",
        minValue = if (prefs.useFahrenheit) 32.0 else 0.0,
        maxValue = if (prefs.useFahrenheit) 260.0 else 130.0,
        warningThreshold =
          if (prefs.useFahrenheit) prefs.coolantWarningC * 9.0 / 5.0 + 32.0
          else prefs.coolantWarningC.toDouble(),
        formattedValue = disp?.let { "${it.roundToInt()}" } ?: "—",
      )
    }
    DashboardGaugeId.IAT -> {
      val c = telemetry.freshValue(ObdPid.IAT, nowMs)
      val disp = c?.let { if (prefs.useFahrenheit) it * 9.0 / 5.0 + 32.0 else it }
      ResolvedGaugeSpec(
        title = gaugeId.label,
        value = disp,
        unit = if (prefs.useFahrenheit) "°F" else "°C",
        minValue = if (prefs.useFahrenheit) 14.0 else -10.0,
        maxValue = if (prefs.useFahrenheit) 195.0 else 90.0,
        warningThreshold = if (prefs.useFahrenheit) 149.0 else 65.0,
        formattedValue = disp?.let { "${it.roundToInt()}" } ?: "—",
      )
    }
    DashboardGaugeId.VOLTAGE -> {
      val v = telemetry.freshValue(ObdPid.ECU_VOLTAGE, nowMs) ?: telemetry.freshAdapterVoltage(nowMs)
      ResolvedGaugeSpec(
        title = gaugeId.label,
        value = v,
        unit = "V",
        minValue = 9.0,
        maxValue = 16.0,
        warningThreshold = prefs.voltageHighWarning,
        formattedValue = v?.let { String.format(Locale.US, "%.2f", it) } ?: "—",
      )
    }
    DashboardGaugeId.RPM,
    DashboardGaugeId.SPEED,
    DashboardGaugeId.COOLANT,
    DashboardGaugeId.IAT,
    DashboardGaugeId.THROTTLE,
    DashboardGaugeId.ENGINE_LOAD,
    DashboardGaugeId.MAF,
    DashboardGaugeId.MAP,
    DashboardGaugeId.STFT,
    DashboardGaugeId.LTFT,
    DashboardGaugeId.O2_B1S1,
    DashboardGaugeId.FUEL_PRESSURE,
    DashboardGaugeId.IGN_TIMING,
    DashboardGaugeId.IACV,
    DashboardGaugeId.INJ_PULSE,
    DashboardGaugeId.BASE_FUEL,
    DashboardGaugeId.TPS1_VOLT,
    DashboardGaugeId.MAF_VOLT,
    DashboardGaugeId.APP1_VOLT,
    DashboardGaugeId.ALT_DUTY,
    DashboardGaugeId.PURGE_CV -> {
      val rawValue =
        gaugeId.linkedPid?.let { telemetry.freshValue(it, nowMs) }
          ?: gaugeId.extraMetricKey?.let { key ->
            val m = telemetry.extraMetrics[key]
            m?.numericValue ?: m?.formattedValue?.let { Regex("[-+]?\\d+(?:\\.\\d+)?").find(it)?.value?.toDoubleOrNull() }
          }
      val formatted =
        when (gaugeId) {
          DashboardGaugeId.THROTTLE -> rawValue?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
          DashboardGaugeId.ENGINE_LOAD,
          DashboardGaugeId.IACV,
          DashboardGaugeId.ALT_DUTY,
          DashboardGaugeId.PURGE_CV -> rawValue?.let { "${it.roundToInt()}" } ?: "—"
          DashboardGaugeId.MAF -> rawValue?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
          DashboardGaugeId.STFT, DashboardGaugeId.LTFT ->
            rawValue?.let { String.format(Locale.US, "%+.1f", it) } ?: "—"
          DashboardGaugeId.O2_B1S1,
          DashboardGaugeId.TPS1_VOLT,
          DashboardGaugeId.MAF_VOLT,
          DashboardGaugeId.APP1_VOLT,
          DashboardGaugeId.INJ_PULSE,
          DashboardGaugeId.BASE_FUEL ->
            rawValue?.let { String.format(Locale.US, "%.2f", it) } ?: "—"
          DashboardGaugeId.MAP,
          DashboardGaugeId.FUEL_PRESSURE,
          DashboardGaugeId.IGN_TIMING ->
            rawValue?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
          DashboardGaugeId.RPM,
          DashboardGaugeId.SPEED,
          DashboardGaugeId.COOLANT,
          DashboardGaugeId.IAT,
          DashboardGaugeId.VOLTAGE -> rawValue?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        }
      ResolvedGaugeSpec(
        title = gaugeId.label,
        value = rawValue,
        unit = gaugeId.defaultUnit,
        minValue = gaugeId.minValue,
        maxValue = gaugeId.maxValue,
        warningThreshold = gaugeId.warningThreshold,
        formattedValue = formatted,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardGaugeCustomizerDialog(
  prefs: AppPreferences,
  telemetry: TelemetrySnapshot,
  nowMs: Long,
  onToggleGauge: (DashboardGaugeId) -> Unit,
  onMoveGauge: (DashboardGaugeId, Int) -> Unit,
  onSetColumns: (Int) -> Unit,
  onResetDefaults: () -> Unit,
  onApplyVitalPreset: () -> Unit,
  onUpdateAlerts: (Int?, Int?, Int?, Double?, Double?) -> Unit,
  onDismiss: () -> Unit,
) {
  val semantic = LocalKokpitColors.current
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = MaterialTheme.colorScheme.surface,
      border = BorderStroke(1.dp, semantic.cardBorder),
      modifier =
        Modifier.fillMaxWidth(0.94f)
          .fillMaxHeight(0.86f)
          .padding(vertical = 12.dp)
          .testTag("dashboard_gauge_customizer_dialog"),
    ) {
      Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Pilih & Sesuaikan Gauge", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Pilih hingga 10 instrumen, atur urutan & jumlah kolom dashboard.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          IconButton(onClick = onDismiss, modifier = Modifier.testTag("gauge_customizer_close")) {
            Icon(Icons.Default.Close, contentDescription = "Tutup")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Column(
          modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Column layout selector
          Text("Tata Letak Kolom", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(1 to "1 Kolom", 2 to "2 Kolom", 3 to "3 Kolom").forEach { (colCount, label) ->
              FilterChip(
                selected = prefs.dashboardGaugeColumns == colCount,
                onClick = { onSetColumns(colCount) },
                label = { Text(label) },
                leadingIcon =
                  if (prefs.dashboardGaugeColumns == colCount) {
                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                  } else null,
                modifier = Modifier.weight(1f).testTag("gauge_col_$colCount"),
              )
            }
          }

          HorizontalDivider()

          // Quick Preset button for 10 Vital Sensors across 4 Categories
          FilledTonalButton(
            onClick = onApplyVitalPreset,
            modifier = Modifier.fillMaxWidth().testTag("gauge_customizer_vital_preset"),
          ) {
            Text("Preset 10 Sensor Vital (4 Kategori MR18DE)")
          }

          // Active ordered list with reorder controls
          Text(
            text = "Urutan Gauge Aktif (${prefs.dashboardGauges.size}/10)",
            style = MaterialTheme.typography.titleMedium,
          )
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            prefs.dashboardGauges.forEachIndexed { idx, gaugeId ->
              val spec = resolveDashboardGaugeSpec(gaugeId, telemetry, prefs, nowMs)
              Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "${idx + 1}. ${gaugeId.label}",
                      style = MaterialTheme.typography.labelLarge,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = "Nilai: ${spec.formattedValue} ${spec.unit}",
                      style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = { onMoveGauge(gaugeId, -1) },
                      enabled = idx > 0,
                      modifier = Modifier.testTag("gauge_move_up_${gaugeId.name.lowercase(Locale.ROOT)}"),
                    ) {
                      Icon(Icons.Default.ArrowUpward, contentDescription = "Naikkan urutan", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                      onClick = { onMoveGauge(gaugeId, 1) },
                      enabled = idx < prefs.dashboardGauges.lastIndex,
                      modifier = Modifier.testTag("gauge_move_down_${gaugeId.name.lowercase(Locale.ROOT)}"),
                    ) {
                      Icon(Icons.Default.ArrowDownward, contentDescription = "Turunkan urutan", modifier = Modifier.size(18.dp))
                    }
                    if (prefs.dashboardGauges.size > 1) {
                      IconButton(
                        onClick = { onToggleGauge(gaugeId) },
                        modifier = Modifier.testTag("gauge_remove_${gaugeId.name.lowercase(Locale.ROOT)}"),
                      ) {
                        Icon(Icons.Default.Close, contentDescription = "Hapus gauge", modifier = Modifier.size(18.dp))
                      }
                    }
                  }
                }
              }
            }
          }

          HorizontalDivider()

          // Full catalog picker
          Text("Pilih Instrumen Gauge", style = MaterialTheme.typography.titleMedium)
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DashboardGaugeId.entries.forEach { gaugeId ->
              val checked = prefs.dashboardGauges.contains(gaugeId)
              val spec = resolveDashboardGaugeSpec(gaugeId, telemetry, prefs, nowMs)
              val isLive = spec.value != null
              Surface(
                shape = RoundedCornerShape(10.dp),
                color =
                  if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                  else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.primary else semantic.cardBorder),
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable { onToggleGauge(gaugeId) }
                    .testTag("gauge_pick_${gaugeId.name.lowercase(Locale.ROOT)}"),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Checkbox(
                      checked = checked,
                      onCheckedChange = { onToggleGauge(gaugeId) },
                    )
                    Column {
                      Text(gaugeId.label, style = MaterialTheme.typography.bodyLarge)
                      Text(
                        text =
                          if (isLive) "Live: ${spec.formattedValue} ${spec.unit}"
                          else "Skala ${spec.minValue.toInt()}–${spec.maxValue.toInt()} ${spec.unit}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = if (isLive) semantic.normal else MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                  if (gaugeId.extraMetricKey != null) {
                    Surface(
                      shape = RoundedCornerShape(6.dp),
                      color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                      Text(
                        text = "Nissan 22",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
              }
            }
          }

          HorizontalDivider()

          // Quick scale & warning adjustments
          Text("Skala & Ambang Peringatan Gauge", style = MaterialTheme.typography.titleMedium)
          Text("Skala Maks RPM: ${prefs.rpmMaxScale} rpm", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.rpmMaxScale.toFloat(),
            onValueChange = { onUpdateAlerts((it / 500f).roundToInt() * 500, null, null, null, null) },
            valueRange = 5000f..10000f,
          )
          Text(
            text = "Skala Maks Kecepatan: ${prefs.speedMaxScale} ${if (prefs.useMph) "mph" else "km/jam"}",
            style = MaterialTheme.typography.labelLarge,
          )
          Slider(
            value = prefs.speedMaxScale.toFloat(),
            onValueChange = { onUpdateAlerts(null, (it / 20f).roundToInt() * 20, null, null, null) },
            valueRange = 140f..300f,
          )
          Text("Batas Peringatan Coolant: ${prefs.coolantWarningC} °C", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.coolantWarningC.toFloat(),
            onValueChange = { onUpdateAlerts(null, null, it.roundToInt(), null, null) },
            valueRange = 90f..120f,
          )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
          OutlinedButton(
            onClick = onResetDefaults,
            modifier = Modifier.weight(1f).testTag("gauge_customizer_reset"),
          ) {
            Text("Reset Default")
          }
          Button(
            onClick = onDismiss,
            modifier = Modifier.weight(1f).testTag("gauge_customizer_done"),
          ) {
            Text("Selesai")
          }
        }
      }
    }
  }
}
