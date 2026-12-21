package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AccentSchemePref
import com.example.data.local.AppPreferences
import com.example.data.local.DashboardGaugeId
import com.example.data.local.DashboardWidgetId
import com.example.data.local.FontFamilyPref
import com.example.data.local.FontSizePref
import com.example.data.local.FontWeightPref
import com.example.data.local.ThemeModePref
import com.example.ui.navigation.KokpitRoutes
import com.example.ui.theme.LocalKokpitColors
import kotlin.math.roundToInt

private data class MenuShortcutItem(
  val number: Int,
  val title: String,
  val subtitle: String,
  val route: String,
  val icon: ImageVector,
)

private data class FeatureGroupItem(
  val number: Int,
  val title: String,
  val description: String,
  val actionLabel: String,
  val route: String,
)

@Composable
fun MoreMenuScreen(
  onNavigate: (String) -> Unit,
) {
  val semantic = LocalKokpitColors.current
  val elevenMenus =
    listOf(
      MenuShortcutItem(1, "Dashboard", "Kecepatan, widget sensor, gauge & odometer manual", KokpitRoutes.DASHBOARD, Icons.Default.Dashboard),
      MenuShortcutItem(2, "Gauge", "Enam gauge RPM, kecepatan, coolant, voltase, beban, throttle", KokpitRoutes.GAUGE, Icons.Default.Speed),
      MenuShortcutItem(3, "Diagnostik", "Scan DTC, terjemahan JSON lokal, MIL, PDF & Mode 04", KokpitRoutes.DIAGNOSTICS, Icons.Default.Build),
      MenuShortcutItem(4, "Uji Aki", "Grafik voltase adaptor, min/maks & penanda manual", KokpitRoutes.BATTERY_TEST, Icons.Default.BatteryChargingFull),
      MenuShortcutItem(5, "Sensor", "Sensor live, favorit, grafik tunggal/multi & CSV", KokpitRoutes.SENSORS, Icons.Default.MonitorHeart),
      MenuShortcutItem(6, "Status Koneksi", "Kondisi ECU, terminal, uji kompatibilitas & profil Livina", KokpitRoutes.CONNECTION_STATUS, Icons.Default.Router),
      MenuShortcutItem(7, "Pengaturan Koneksi", "Bluetooth SPP, Wi-Fi TCP, protokol & auto-reconnect", KokpitRoutes.CONNECTION_SETTINGS, Icons.Default.Settings),
      MenuShortcutItem(8, "Perjalanan & Perawatan", "Trip, estimasi BBM, garasi, catatan servis & media", KokpitRoutes.TRIP_GARAGE, Icons.Default.DirectionsCar),
      MenuShortcutItem(9, "Menu Lainnya", "Direktori 11 menu & 9 kelompok fitur", KokpitRoutes.MORE, Icons.AutoMirrored.Filled.MenuBook),
      MenuShortcutItem(10, "Satuan & Widget", "km/jam vs mph, °C vs °F, km/L vs L/100km & widget", KokpitRoutes.UNITS_WIDGETS, Icons.Default.Tune),
      MenuShortcutItem(11, "Peringatan Mesin & Tema", "Skala gauge, ambang suhu/voltase & personalisasi", KokpitRoutes.ENGINE_ALERTS, Icons.Default.Warning),
    )

  val nineGroups =
    listOf(
      FeatureGroupItem(1, "1. Dashboard & Speedometer", "Dashboard, 6 gauge, HUD cermin dan satuan/widget.", "Buka Gauge", KokpitRoutes.GAUGE),
      FeatureGroupItem(2, "2. Koneksi Bluetooth & Wi-Fi", "Bluetooth Classic SPP, Wi-Fi TCP, terminal baca-saja & uji profil v0.4.", "Status Koneksi", KokpitRoutes.CONNECTION_STATUS),
      FeatureGroupItem(3, "3. Telemetri & Grafik Real-Time", "PID ECU, favorit, grafik hingga 3 sensor & ekspor CSV.", "Buka Sensor", KokpitRoutes.SENSORS),
      FeatureGroupItem(4, "4. Diagnostik ECU & Inspeksi", "Mode 03/07, terjemahan JSON lokal, PDF, riwayat & Mode 04 aman.", "Buka Diagnostik", KokpitRoutes.DIAGNOSTICS),
      FeatureGroupItem(5, "5. Perkakas Otomotif", "Timer 0–60/0–100/402m, Kamus DTC JSON, dan Panduan Port OBD.", "Timer Akselerasi", KokpitRoutes.ACCEL_TIMER),
      FeatureGroupItem(6, "6. Trip, BBM & Garasi", "Jarak ECU, grafik 7 hari, MAF fuel, garasi & backup JSON.", "Buka Garasi", KokpitRoutes.TRIP_GARAGE),
      FeatureGroupItem(7, "7. Pro Head Unit Cockpit", "5 area kerja terpadu & kontrol media Android.", "Buka Head Unit", KokpitRoutes.HEAD_UNIT_COCKPIT),
      FeatureGroupItem(8, "8. Analisa BBM & Blackbox", "Ringkasan BBM & buffer 60 sampel (simpan manual/suhu).", "Buka Blackbox", KokpitRoutes.FUEL_BLACKBOX),
      FeatureGroupItem(9, "9. Personalisasi Tampilan", "6 skema warna, tema gelap/terang/sistem, jenis & ukuran huruf.", "Atur Tema", KokpitRoutes.ENGINE_ALERTS),
    )

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("more_menu_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item {
      Text("Direktori Kokpit OBD (v0.4)", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Akses seluruh 11 menu potret, 9 kelompok fitur, kamus DTC JSON, dan panduan port OBD-II.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(onClick = { onNavigate(KokpitRoutes.DTC_CATALOG) }, modifier = Modifier.weight(1f).testTag("more_dtc_catalog_btn")) {
          Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Kamus DTC")
        }
        FilledTonalButton(onClick = { onNavigate(KokpitRoutes.OBD_PORT_GUIDE) }, modifier = Modifier.weight(1f).testTag("more_port_guide_btn")) {
          Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Port OBD")
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        FilledTonalButton(onClick = { onNavigate(KokpitRoutes.HEAD_UNIT_COCKPIT) }, modifier = Modifier.weight(1f).testTag("more_head_unit_btn")) {
          Icon(Icons.Default.Tv, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Head Unit")
        }
        FilledTonalButton(onClick = { onNavigate(KokpitRoutes.FUEL_BLACKBOX) }, modifier = Modifier.weight(1f).testTag("more_blackbox_btn")) {
          Icon(Icons.Default.LocalGasStation, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Blackbox 60d")
        }
      }
      Spacer(modifier = Modifier.height(6.dp))
      FilledTonalButton(
        onClick = { onNavigate(KokpitRoutes.NISSAN_CONSULT) },
        modifier = Modifier.fillMaxWidth().testTag("more_nissan_consult_btn"),
      ) {
        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Nissan Livina L10 K-Line (ATSP5 / ATFI / IAVL)")
      }
    }

    item {
      Spacer(modifier = Modifier.height(4.dp))
      Text("11 Menu Potret", style = MaterialTheme.typography.titleMedium)
    }

    items(elevenMenus, key = { it.number }) { item ->
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier =
          Modifier.fillMaxWidth()
            .clickable { onNavigate(item.route) }
            .testTag("menu_item_${item.route}"),
      ) {
        Row(
          modifier = Modifier.padding(12.dp).fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
              Text("${item.number}. ${item.title}", style = MaterialTheme.typography.titleMedium)
              Text(item.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
      }
    }

    item {
      Spacer(modifier = Modifier.height(8.dp))
      Text("9 Kelompok Fitur", style = MaterialTheme.typography.titleMedium)
    }

    items(nineGroups, key = { it.number }) { grp ->
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth().testTag("feature_group_${grp.number}"),
      ) {
        Row(
          modifier = Modifier.padding(12.dp).fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(grp.title, style = MaterialTheme.typography.titleMedium)
            Text(grp.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          FilledTonalButton(onClick = { onNavigate(grp.route) }) {
            Text(grp.actionLabel)
          }
        }
      }
    }
  }
}

@Composable
fun UnitsAndWidgetsScreen(
  prefs: AppPreferences,
  onUpdateUnits: (Boolean?, Boolean?, Boolean?) -> Unit,
  onToggleWidget: (DashboardWidgetId) -> Unit,
  onToggleDashboardGauge: (DashboardGaugeId) -> Unit = {},
  onSetDashboardGaugeColumns: (Int) -> Unit = {},
  onApplyVitalDashboardPreset: () -> Unit = {},
) {
  val semantic = LocalKokpitColors.current
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("units_widgets_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Satuan & Widget Dashboard", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Pilih satuan tampilan dan kartu widget yang muncul di layar Dashboard.",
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
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Satuan Pengukuran", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = !prefs.useMph,
              onClick = { onUpdateUnits(false, null, null) },
              label = { Text("km/jam") },
              modifier = Modifier.testTag("unit_kmh_chip"),
            )
            FilterChip(
              selected = prefs.useMph,
              onClick = { onUpdateUnits(true, null, null) },
              label = { Text("mph") },
              modifier = Modifier.testTag("unit_mph_chip"),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = !prefs.useFahrenheit,
              onClick = { onUpdateUnits(null, false, null) },
              label = { Text("°C (Celsius)") },
              modifier = Modifier.testTag("unit_c_chip"),
            )
            FilterChip(
              selected = prefs.useFahrenheit,
              onClick = { onUpdateUnits(null, true, null) },
              label = { Text("°F (Fahrenheit)") },
              modifier = Modifier.testTag("unit_f_chip"),
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = !prefs.useLPer100Km,
              onClick = { onUpdateUnits(null, null, false) },
              label = { Text("km/L") },
              modifier = Modifier.testTag("unit_kml_chip"),
            )
            FilterChip(
              selected = prefs.useLPer100Km,
              onClick = { onUpdateUnits(null, null, true) },
              label = { Text("L/100 km") },
              modifier = Modifier.testTag("unit_l100_chip"),
            )
          }
        }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp)) {
          Text("Widget Dashboard", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          DashboardWidgetId.entries.forEach { w ->
            Row(
              modifier = Modifier.fillMaxWidth().clickable { onToggleWidget(w) }.padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(w.label, style = MaterialTheme.typography.bodyLarge)
              Checkbox(checked = prefs.enabledWidgets.contains(w), onCheckedChange = { onToggleWidget(w) })
            }
          }
        }
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Instrumen Gauge Dashboard (${prefs.dashboardGauges.size}/10)", style = MaterialTheme.typography.titleMedium)
          FilledTonalButton(
            onClick = onApplyVitalDashboardPreset,
            modifier = Modifier.fillMaxWidth().testTag("units_apply_vital_preset_button"),
          ) {
            Text("Preset 10 Sensor Vital (4 Kategori)")
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(1 to "1 Kolom", 2 to "2 Kolom", 3 to "3 Kolom").forEach { (col, lbl) ->
              FilterChip(
                selected = prefs.dashboardGaugeColumns == col,
                onClick = { onSetDashboardGaugeColumns(col) },
                label = { Text(lbl) },
              )
            }
          }
          DashboardGaugeId.entries.forEach { g ->
            Row(
              modifier = Modifier.fillMaxWidth().clickable { onToggleDashboardGauge(g) }.padding(vertical = 3.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(g.label, style = MaterialTheme.typography.bodyLarge)
              Checkbox(checked = prefs.dashboardGauges.contains(g), onCheckedChange = { onToggleDashboardGauge(g) })
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EngineAlertsAndThemeScreen(
  prefs: AppPreferences,
  onUpdateAlerts: (Int?, Int?, Int?, Double?, Double?) -> Unit,
  onUpdateAppearance: (ThemeModePref?, AccentSchemePref?, FontFamilyPref?, FontWeightPref?, FontSizePref?) -> Unit,
) {
  val semantic = LocalKokpitColors.current
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("engine_alerts_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Peringatan Mesin & Personalisasi", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Atur skala gauge, ambang batas suhu/voltase, tema, 6 warna aksen, dan tipografi kokpit.",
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
          Text("Skala Gauge & Ambang Peringatan", style = MaterialTheme.typography.titleMedium)
          Text("Skala Maks RPM: ${prefs.rpmMaxScale} rpm", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.rpmMaxScale.toFloat(),
            onValueChange = { onUpdateAlerts((it / 500f).roundToInt() * 500, null, null, null, null) },
            valueRange = 5000f..10000f,
          )
          Text("Skala Maks Kecepatan: ${prefs.speedMaxScale} km/jam", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.speedMaxScale.toFloat(),
            onValueChange = { onUpdateAlerts(null, (it / 20f).roundToInt() * 20, null, null, null) },
            valueRange = 140f..300f,
          )
          Text("Ambang Overheat Coolant: ${prefs.coolantWarningC} °C", style = MaterialTheme.typography.labelLarge)
          Slider(
            value = prefs.coolantWarningC.toFloat(),
            onValueChange = { onUpdateAlerts(null, null, it.roundToInt(), null, null) },
            valueRange = 90f..120f,
          )
          Text(
            text = "Ambang Voltase Rendah: ${String.format("%.1f", prefs.voltageLowWarning)} V | Tinggi: ${String.format("%.1f", prefs.voltageHighWarning)} V",
            style = MaterialTheme.typography.labelLarge,
          )
          Slider(
            value = prefs.voltageLowWarning.toFloat(),
            onValueChange = { onUpdateAlerts(null, null, null, (it * 10).roundToInt() / 10.0, null) },
            valueRange = 10.5f..12.6f,
          )
        }
      }
    }

    // Appearance & Personalization (Group 9)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Tema, Warna & Tipografi", style = MaterialTheme.typography.titleMedium)
          }

          Text("Mode Tema", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeModePref.entries.forEach { mode ->
              FilterChip(
                selected = prefs.themeMode == mode,
                onClick = { onUpdateAppearance(mode, null, null, null, null) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("theme_chip_${mode.name}"),
              )
            }
          }

          Text("6 Skema Warna Aksen", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AccentSchemePref.entries.forEach { scheme ->
              FilterChip(
                selected = prefs.accentScheme == scheme,
                onClick = { onUpdateAppearance(null, scheme, null, null, null) },
                label = { Text(scheme.label) },
                modifier = Modifier.testTag("accent_chip_${scheme.name}"),
              )
            }
          }

          Text("Jenis Huruf", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontFamilyPref.entries.forEach { f ->
              FilterChip(
                selected = prefs.fontFamily == f,
                onClick = { onUpdateAppearance(null, null, f, null, null) },
                label = { Text(f.label) },
              )
            }
          }

          Text("Ketebalan Huruf", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontWeightPref.entries.forEach { w ->
              FilterChip(
                selected = prefs.fontWeight == w,
                onClick = { onUpdateAppearance(null, null, null, w, null) },
                label = { Text(w.label) },
              )
            }
          }

          Text("Ukuran Huruf (4 Level)", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FontSizePref.entries.forEach { s ->
              FilterChip(
                selected = prefs.fontSize == s,
                onClick = { onUpdateAppearance(null, null, null, null, s) },
                label = { Text(s.label) },
              )
            }
          }

          Text(
            text = "Kokpit OBD adalah aplikasi mandiri luring tanpa server pembaruan, uji coba, lisensi, atau pembayaran.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
