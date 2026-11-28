package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.util.Locale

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
) {
  var showHud by remember { mutableStateOf(false) }
  val semantic = LocalKokpitColors.current

  val speedKmh = telemetry.freshValue(ObdPid.SPEED, nowMs)
  val rpm = telemetry.freshValue(ObdPid.RPM, nowMs)
  val coolantC = telemetry.freshValue(ObdPid.COOLANT, nowMs)
  val voltage = telemetry.freshAdapterVoltage(nowMs)
  val load = telemetry.freshValue(ObdPid.ENGINE_LOAD, nowMs)
  val throttle = telemetry.freshValue(ObdPid.THROTTLE, nowMs)
  val maf = telemetry.freshValue(ObdPid.MAF, nowMs)
  val stft = telemetry.freshValue(ObdPid.STFT, nowMs)
  val iat = telemetry.freshValue(ObdPid.IAT, nowMs)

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
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            CockpitArcGauge(
              title = "RPM Mesin",
              value = rpm,
              unit = "rpm",
              minValue = 0.0,
              maxValue = prefs.rpmMaxScale.toDouble(),
              warningThreshold = prefs.rpmMaxScale * 0.82,
              formattedValue = rpmDisplay,
              modifier = Modifier.weight(1f),
            )
            CockpitArcGauge(
              title = "Kecepatan",
              value = speedKmh?.let { if (prefs.useMph) it * 0.621371 else it },
              unit = speedUnitLabel,
              minValue = 0.0,
              maxValue = prefs.speedMaxScale.toDouble(),
              formattedValue = speedDisplay,
              modifier = Modifier.weight(1f),
            )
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
