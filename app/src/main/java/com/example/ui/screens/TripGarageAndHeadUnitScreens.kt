package com.example.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.AppPreferences
import com.example.data.local.BlackboxCaptureEntity
import com.example.data.local.ServiceRecordEntity
import com.example.data.local.TripRecordEntity
import com.example.data.local.VehicleEntity
import com.example.obd.BlackboxFrame
import com.example.obd.ObdPid
import com.example.obd.TelemetrySnapshot
import com.example.obd.formatFuelEconomy
import com.example.obd.formatSpeed
import com.example.obd.formatTemp
import com.example.ui.AccelTimerPhase
import com.example.ui.AccelTimerState
import com.example.ui.ActiveTripState
import com.example.ui.BatteryTestState
import com.example.ui.DiagnosticsUiState
import com.example.ui.components.WeeklyTripBarChart
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun TripAndGarageScreen(
  prefs: AppPreferences,
  telemetry: TelemetrySnapshot,
  activeTrip: ActiveTripState,
  trips: List<TripRecordEntity>,
  vehicles: List<VehicleEntity>,
  serviceRecords: List<ServiceRecordEntity>,
  onFinishTrip: () -> Unit,
  onAddVehicle: (String, String, Int, String, Int) -> Unit,
  onUpdateOdometer: (VehicleEntity, Int) -> Unit,
  onDeleteVehicle: (Long) -> Unit,
  onAddService: (Long, String, Int, String) -> Unit,
  onDeleteService: (Long) -> Unit,
  onBackupJsonUri: (android.net.Uri) -> Unit,
  onRestoreJsonUri: (android.net.Uri) -> Unit,
  onMediaKey: (Int) -> Unit,
) {
  val semantic = LocalKokpitColors.current
  val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")) }
  val activeVehicle = vehicles.firstOrNull()

  var showAddVehicleDialog by remember { mutableStateOf(false) }
  var showEditOdoDialog by remember { mutableStateOf<VehicleEntity?>(null) }
  var showAddServiceDialog by remember { mutableStateOf(false) }

  val backupCreateLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/json"),
      onResult = { uri -> uri?.let(onBackupJsonUri) },
    )
  val restoreOpenLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument(),
      onResult = { uri -> uri?.let(onRestoreJsonUri) },
    )

  if (showAddVehicleDialog) {
    AddVehicleDialog(
      onDismiss = { showAddVehicleDialog = false },
      onSave = { name, model, year, eng, odo ->
        onAddVehicle(name, model, year, eng, odo)
        showAddVehicleDialog = false
      },
    )
  }

  showEditOdoDialog?.let { veh ->
    EditOdometerDialog(
      vehicle = veh,
      onDismiss = { showEditOdoDialog = null },
      onSave = { newOdo ->
        onUpdateOdometer(veh, newOdo)
        showEditOdoDialog = null
      },
    )
  }

  if (showAddServiceDialog && activeVehicle != null) {
    AddServiceDialog(
      defaultOdo = activeVehicle.manualOdometerKm,
      onDismiss = { showAddServiceDialog = false },
      onSave = { title, odo, notes ->
        onAddService(activeVehicle.id, title, odo, notes)
        showAddServiceDialog = false
      },
    )
  }

  val (dayLabels, dayDistances) = remember(trips) { computeSevenDayTripChart(trips) }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("trip_garage_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Perjalanan, Garasi & Perawatan", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Pencatatan trip otomatis saat layar terbuka, garasi multi-kendaraan, odometer manual, dan kontrol media Android.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Active Trip & 7-Day Chart
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Perjalanan Aktif", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            MetricMiniTile("Jarak", String.format(Locale.US, "%.2f km", activeTrip.distanceKm), Modifier.weight(1f))
            MetricMiniTile("Rata-rata", "${activeTrip.avgSpeedKmh.toInt()} km/j", Modifier.weight(1f))
            MetricMiniTile(
              "Est. BBM",
              if (activeTrip.mafSampleSeconds > 1.0) String.format(Locale.US, "%.2f L", activeTrip.fuelUsedLiters) else "—",
              Modifier.weight(1f),
            )
          }
          Text(
            text = "Konsumsi BBM diperkirakan dari MAF dengan asumsi bensin stoikiometris 14,7:1 dan 745 g/L (tidak cocok untuk diesel/EV). Berpindah aplikasi mengakhiri dan menyimpan trip.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(onClick = onFinishTrip, modifier = Modifier.fillMaxWidth().testTag("save_trip_button")) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Akhiri & Simpan Trip")
          }

          Spacer(modifier = Modifier.height(6.dp))
          Text("Grafik Jarak 7 Hari Terakhir (km)", style = MaterialTheme.typography.labelLarge)
          WeeklyTripBarChart(dayLabels = dayLabels, distancesKm = dayDistances)
        }
      }
    }

    // Android Media Control Bar
    item {
      MediaControlCard(onMediaKey = onMediaKey)
    }

    // Garage Vehicles + Manual Odometer
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Garasi Kendaraan (${vehicles.size})", style = MaterialTheme.typography.titleMedium)
        FilledTonalButton(onClick = { showAddVehicleDialog = true }, modifier = Modifier.testTag("add_vehicle_button")) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Tambah")
        }
      }
    }

    items(vehicles, key = { it.id }) { veh ->
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(veh.name, style = MaterialTheme.typography.titleMedium)
            Text("${veh.makeModel} (${veh.year}) • Mesin ${veh.engineCode}", style = MaterialTheme.typography.bodyMedium)
            Text(
              "Odometer Manual: ${veh.manualOdometerKm} km",
              style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Row {
            IconButton(onClick = { showEditOdoDialog = veh }, modifier = Modifier.testTag("edit_odo_${veh.id}")) {
              Icon(Icons.Default.Edit, contentDescription = "Ubah odometer manual")
            }
            if (vehicles.size > 1) {
              IconButton(onClick = { onDeleteVehicle(veh.id) }) {
                Icon(Icons.Default.Delete, contentDescription = "Hapus kendaraan", tint = semantic.danger)
              }
            }
          }
        }
      }
    }

    // Service Notes
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Catatan Perawatan", style = MaterialTheme.typography.titleMedium)
          Text("Catatan teks lokal (bukan pengingat otomatis)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FilledTonalButton(onClick = { showAddServiceDialog = true }, modifier = Modifier.testTag("add_service_button")) {
          Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Catat")
        }
      }
    }

    items(serviceRecords, key = { it.id }) { rec ->
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(12.dp).fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(rec.title, style = MaterialTheme.typography.titleMedium)
            Text("${rec.odometerKm} km • ${dateFmt.format(Date(rec.dateMs))}", style = MaterialTheme.typography.labelSmall)
            if (rec.notes.isNotBlank()) Text(rec.notes, style = MaterialTheme.typography.bodyMedium)
          }
          IconButton(onClick = { onDeleteService(rec.id) }) {
            Icon(Icons.Default.Delete, contentDescription = "Hapus catatan", tint = semantic.danger)
          }
        }
      }
    }

    // Backup & Restore JSON
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Backup & Restore JSON Lokal", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Ekspor dan pulihkan garasi, catatan perawatan, trip, riwayat scan, dan blackbox melalui pemilih dokumen Android.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = { backupCreateLauncher.launch("kokpit_obd_backup_${System.currentTimeMillis()}.json") },
              modifier = Modifier.weight(1f).testTag("backup_json_button"),
            ) {
              Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Backup JSON")
            }
            OutlinedButton(
              onClick = { restoreOpenLauncher.launch(arrayOf("application/json", "*/*")) },
              modifier = Modifier.weight(1f).testTag("restore_json_button"),
            ) {
              Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Restore JSON")
            }
          }
        }
      }
    }
  }
}

@Composable
fun MediaControlCard(onMediaKey: (Int) -> Unit) {
  val semantic = LocalKokpitColors.current
  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, semantic.cardBorder),
    modifier = Modifier.fillMaxWidth().testTag("media_control_card"),
  ) {
    Row(
      modifier = Modifier.padding(12.dp).fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text("Kontrol Media Android", style = MaterialTheme.typography.labelLarge)
          Text("Diteruskan ke pemutar aktif", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Row {
        IconButton(onClick = { onMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }, modifier = Modifier.testTag("media_prev_btn")) {
          Icon(Icons.Default.SkipPrevious, contentDescription = "Lagu sebelumnya")
        }
        IconButton(onClick = { onMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }, modifier = Modifier.testTag("media_play_pause_btn")) {
          Icon(Icons.Default.PlayArrow, contentDescription = "Putar atau jeda media")
        }
        IconButton(onClick = { onMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }, modifier = Modifier.testTag("media_next_btn")) {
          Icon(Icons.Default.SkipNext, contentDescription = "Lagu berikutnya")
        }
      }
    }
  }
}

@Composable
fun ProHeadUnitCockpitScreen(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
  batteryState: BatteryTestState,
  blackboxBuffer: List<BlackboxFrame>,
  blackboxCaptures: List<BlackboxCaptureEntity>,
  diagnosticsState: DiagnosticsUiState,
  activeTrip: ActiveTripState,
  initialWorkspace: Int = 0,
  onSaveBlackbox: () -> Unit,
  onMarkBattery: (String) -> Unit,
  onScanDtc: () -> Unit,
  onSharePdf: (android.content.Context) -> Unit,
  onMediaKey: (Int) -> Unit,
) {
  val context = LocalContext.current
  val semantic = LocalKokpitColors.current
  var selectedTab by remember(initialWorkspace) { mutableIntStateOf(initialWorkspace.coerceIn(0, 4)) }
  val tabs = listOf("Ringkasan ECU", "Aki & Starter", "Mobil Boros", "Blackbox 60d", "Inspeksi PDF")

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("head_unit_cockpit_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Pro Head Unit Cockpit", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "5 area kerja terpadu (auto-launch head unit belum tersedia).",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(6.dp))
      ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 0.dp) {
        tabs.forEachIndexed { idx, title ->
          Tab(
            selected = selectedTab == idx,
            onClick = { selectedTab = idx },
            text = { Text(title) },
            modifier = Modifier.testTag("headunit_tab_$idx"),
          )
        }
      }
    }

    item {
      when (selectedTab) {
        0 -> {
          val rpm = telemetry.freshValue(ObdPid.RPM, nowMs)
          val speed = telemetry.freshValue(ObdPid.SPEED, nowMs)
          val coolant = telemetry.freshValue(ObdPid.COOLANT, nowMs)
          val load = telemetry.freshValue(ObdPid.ENGINE_LOAD, nowMs)
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, semantic.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("Ringkasan ECU Langsung", style = MaterialTheme.typography.titleMedium)
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricMiniTile("Kecepatan", "${formatSpeed(speed, prefs.useMph)} ${if (prefs.useMph) "mph" else "km/j"}", Modifier.weight(1f))
                MetricMiniTile("RPM", rpm?.let { "${it.toInt()}" } ?: "—", Modifier.weight(1f))
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricMiniTile("Coolant", formatTemp(coolant, prefs.useFahrenheit), Modifier.weight(1f))
                MetricMiniTile("Beban", load?.let { "${it.toInt()} %" } ?: "—", Modifier.weight(1f))
              }
              Text("Readiness: ${telemetry.readinessSummary}", style = MaterialTheme.typography.bodyMedium)
            }
          }
        }
        1 -> {
          val atrv = telemetry.freshAdapterVoltage(nowMs)
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, semantic.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Area Aki & Starter (Penandaan Manual)", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Voltase ATRV: ${atrv?.let { String.format(Locale.US, "%.2f V", it) } ?: "—"}",
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = { onMarkBattery("Kontak ON") }, modifier = Modifier.weight(1f)) {
                  Text("Tandai Kontak ON")
                }
                FilledTonalButton(onClick = { onMarkBattery("Mesin Idle") }, modifier = Modifier.weight(1f)) {
                  Text("Tandai Idle")
                }
              }
              batteryState.lastMarker?.let { Text("Penanda terakhir: $it") }
            }
          }
        }
        2 -> {
          FuelAnalysisCard(telemetry = telemetry, prefs = prefs, nowMs = nowMs, activeTrip = activeTrip)
        }
        3 -> {
          BlackboxCard(buffer = blackboxBuffer, captures = blackboxCaptures, onSaveBlackbox = onSaveBlackbox)
        }
        4 -> {
          Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, semantic.cardBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("Inspeksi & Laporan PDF", style = MaterialTheme.typography.titleMedium)
              Text("DTC Terdeteksi: ${diagnosticsState.translatedDtcs.size} • MIL: ${if (telemetry.milOn == true) "ON" else "OFF/—"}")
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onScanDtc, modifier = Modifier.weight(1f)) { Text("Scan DTC") }
                OutlinedButton(onClick = { onSharePdf(context) }, modifier = Modifier.weight(1f)) { Text("Bagikan PDF") }
              }
            }
          }
        }
      }
    }

    item {
      MediaControlCard(onMediaKey = onMediaKey)
    }
  }
}

@Composable
fun FuelAndBlackboxScreen(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
  activeTrip: ActiveTripState,
  blackboxBuffer: List<BlackboxFrame>,
  blackboxCaptures: List<BlackboxCaptureEntity>,
  onSaveBlackbox: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("fuel_blackbox_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Analisa BBM & Blackbox 60d", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Ringkasan sensor terkait BBM dan perekam buffer 60 sampel terbaru saat aplikasi terlihat (bukan alat diagnosis atau skor efisiensi otomatis).",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    item {
      FuelAnalysisCard(telemetry = telemetry, prefs = prefs, nowMs = nowMs, activeTrip = activeTrip)
    }
    item {
      BlackboxCard(buffer = blackboxBuffer, captures = blackboxCaptures, onSaveBlackbox = onSaveBlackbox)
    }
  }
}

@Composable
private fun FuelAnalysisCard(
  telemetry: TelemetrySnapshot,
  prefs: AppPreferences,
  nowMs: Long,
  activeTrip: ActiveTripState,
) {
  val semantic = LocalKokpitColors.current
  val stft = telemetry.freshValue(ObdPid.STFT, nowMs)
  val ltft = telemetry.freshValue(ObdPid.LTFT, nowMs)
  val maf = telemetry.freshValue(ObdPid.MAF, nowMs)
  val o2 = telemetry.freshValue(ObdPid.O2_B1S1, nowMs)

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, semantic.cardBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(8.dp))
        Text("Analisa BBM & Fuel Trim (Mobil Boros)", style = MaterialTheme.typography.titleMedium)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        MetricMiniTile("STFT", stft?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "—", Modifier.weight(1f))
        MetricMiniTile("LTFT", ltft?.let { String.format(Locale.US, "%+.1f%%", it) } ?: "—", Modifier.weight(1f))
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        MetricMiniTile("MAF", maf?.let { String.format(Locale.US, "%.1f g/s", it) } ?: "—", Modifier.weight(1f))
        MetricMiniTile("O2 B1S1", o2?.let { String.format(Locale.US, "%.2f V", it) } ?: "—", Modifier.weight(1f))
      }
      Text(
        text = "Estimasi sesaat: ${formatFuelEconomy(activeTrip.instantaneousKmPerL, prefs.useLPer100Km)}",
        style = MaterialTheme.typography.labelLarge,
        color = semantic.normal,
      )
    }
  }
}

@Composable
private fun BlackboxCard(
  buffer: List<BlackboxFrame>,
  captures: List<BlackboxCaptureEntity>,
  onSaveBlackbox: () -> Unit,
) {
  val semantic = LocalKokpitColors.current
  val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm:ss", Locale("id", "ID")) }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, semantic.cardBorder),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("Blackbox Buffer (${buffer.size}/60 sampel)", style = MaterialTheme.typography.titleMedium)
      Text(
        text = "Simpan manual atau otomatis saat ambang suhu terlampaui (jeda minimal 45 detik). Hanya 10 rekaman terakhir disimpan lokal.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Button(onClick = onSaveBlackbox, modifier = Modifier.fillMaxWidth().testTag("save_blackbox_button")) {
        Text("Simpan Rekaman Blackbox Sekarang")
      }
      if (captures.isNotEmpty()) {
        captures.forEach { cap ->
          Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
              Text(
                text = cap.triggerReason,
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text = "${dateFmt.format(Date(cap.timestampMs))} • ${cap.sampleCount} sampel • Maks ${cap.maxSpeedKmh.toInt()} km/j, ${cap.maxRpm.toInt()} rpm, ${cap.maxCoolantC.toInt()}°C",
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
fun AccelTimerScreen(
  telemetry: TelemetrySnapshot,
  nowMs: Long,
  timerState: AccelTimerState,
  onArm: () -> Unit,
  onReset: () -> Unit,
) {
  val semantic = LocalKokpitColors.current
  val speed = telemetry.freshValue(ObdPid.SPEED, nowMs)
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("accel_timer_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Timer Akselerasi (0–60, 0–100, 402 m)", style = MaterialTheme.typography.headlineMedium)
      Surface(
        shape = RoundedCornerShape(10.dp),
        color = semantic.warning.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, semantic.warning),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
      ) {
        Text(
          text = "PERINGATAN KESELAMATAN: Timer tidak presisi dan HANYA untuk lintasan tertutup yang aman. Orang lain (bukan pengemudi) harus mengoperasikan aplikasi.",
          style = MaterialTheme.typography.bodyMedium,
          color = semantic.warning,
          modifier = Modifier.padding(12.dp),
        )
      }
    }
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Status: ${timerState.phase.name} • Kecepatan: ${speed?.toInt() ?: "—"} km/jam", style = MaterialTheme.typography.titleMedium)
          }
          Text(
            text = String.format(Locale.US, "%.2f dtk • %.0f m", timerState.elapsedSec, timerState.distanceMeters),
            style = MaterialTheme.typography.displayMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            color = MaterialTheme.colorScheme.primary,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            MetricMiniTile("0–60 km/j", timerState.time0to60Sec?.let { String.format(Locale.US, "%.2f dtk", it) } ?: "—", Modifier.weight(1f))
            MetricMiniTile("0–100 km/j", timerState.time0to100Sec?.let { String.format(Locale.US, "%.2f dtk", it) } ?: "—", Modifier.weight(1f))
            MetricMiniTile("402 m", timerState.time402mSec?.let { String.format(Locale.US, "%.2f dtk", it) } ?: "—", Modifier.weight(1f))
          }
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = onArm,
              enabled = timerState.phase == AccelTimerPhase.IDLE || timerState.phase == AccelTimerPhase.FINISHED,
              modifier = Modifier.weight(1f).testTag("arm_timer_button"),
            ) {
              Text("Siapkan Start")
            }
            OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f).testTag("reset_timer_button")) {
              Text("Reset")
            }
          }
        }
      }
    }
  }
}

@Composable
fun ObdPortGuideScreen() {
  val semantic = LocalKokpitColors.current
  val zones =
    listOf(
      "Zona A — Di bawah setir / dekat tuas pembuka kap mesin (lokasi umum pada Nissan Grand Livina / Livina L10, Toyota, Honda, Suzuki, Daihatsu).",
      "Zona B — Di balik penutup sekring kabin kanan bawah atau kiri bawah dashboard pengemudi.",
      "Zona C — Di area konsol tengah bawah, di belakang asbak atau dekat tuas transmisi.",
      "Pinout DLC 16-Pin (Livina L10): Pin 6 (CAN-High) & Pin 14 (CAN-Low) untuk CAN Bus ISO 15765-4 / CONSULT-III; Pin 7 (K-Line) untuk ISO 14230-4 KWP2000 / ISO 9141-2 / CONSULT-II; Pin 16 (+12V) & Pin 4/5 (Ground).",
      "Tips Keselamatan — Pastikan kontak OFF saat memasang atau mencabut adaptor OBD-II agar tidak terjadi lonjakan arus pada pin DLC 16-pin.",
    )
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("obd_port_guide_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Panduan Lokasi Port OBD-II (DLC 16-Pin)", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Soket OBD-II berbentuk trapesium 16-pin umumnya berada dalam jangkauan tangan pengemudi di bawah dashboard.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    items(zones) { z ->
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(12.dp))
          Text(z, style = MaterialTheme.typography.bodyMedium)
        }
      }
    }
  }
}

@Composable
fun MetricMiniTile(label: String, value: String, modifier: Modifier = Modifier) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily))
    }
  }
}

@Composable
private fun AddVehicleDialog(onDismiss: () -> Unit, onSave: (String, String, Int, String, Int) -> Unit) {
  var name by remember { mutableStateOf("") }
  var model by remember { mutableStateOf("") }
  var year by remember { mutableStateOf("2018") }
  var eng by remember { mutableStateOf("") }
  var odo by remember { mutableStateOf("0") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tambah Kendaraan") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Panggilan") }, singleLine = true)
        OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Merek & Model") }, singleLine = true)
        OutlinedTextField(value = year, onValueChange = { year = it.filter { c -> c.isDigit() } }, label = { Text("Tahun") }, singleLine = true)
        OutlinedTextField(value = eng, onValueChange = { eng = it }, label = { Text("Kode Mesin") }, singleLine = true)
        OutlinedTextField(value = odo, onValueChange = { odo = it.filter { c -> c.isDigit() } }, label = { Text("Odometer Manual (km)") }, singleLine = true)
      }
    },
    confirmButton = {
      Button(onClick = { onSave(name.ifBlank { "Mobil Saya" }, model.ifBlank { "-" }, year.toIntOrNull() ?: 2020, eng.ifBlank { "-" }, odo.toIntOrNull() ?: 0) }) {
        Text("Simpan")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@Composable
private fun EditOdometerDialog(vehicle: VehicleEntity, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
  var odo by remember { mutableStateOf(vehicle.manualOdometerKm.toString()) }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Ubah Odometer Manual") },
    text = {
      OutlinedTextField(
        value = odo,
        onValueChange = { odo = it.filter { c -> c.isDigit() } },
        label = { Text("Odometer (km)") },
        singleLine = true,
      )
    },
    confirmButton = {
      Button(onClick = { onSave(odo.toIntOrNull() ?: vehicle.manualOdometerKm) }) { Text("Perbarui") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

@Composable
private fun AddServiceDialog(defaultOdo: Int, onDismiss: () -> Unit, onSave: (String, Int, String) -> Unit) {
  var title by remember { mutableStateOf("") }
  var odo by remember { mutableStateOf(defaultOdo.toString()) }
  var notes by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Tambah Catatan Perawatan") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Jenis Servis (mis. Ganti Oli)") }, singleLine = true)
        OutlinedTextField(value = odo, onValueChange = { odo = it.filter { c -> c.isDigit() } }, label = { Text("Odometer (km)") }, singleLine = true)
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan") })
      }
    },
    confirmButton = {
      Button(onClick = { onSave(title.ifBlank { "Servis Berkala" }, odo.toIntOrNull() ?: defaultOdo, notes) }) { Text("Simpan") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
  )
}

private fun computeSevenDayTripChart(trips: List<TripRecordEntity>): Pair<List<String>, List<Double>> {
  val dayFmt = SimpleDateFormat("dd/MM", Locale.US)
  val cal = Calendar.getInstance()
  cal.set(Calendar.HOUR_OF_DAY, 0)
  cal.set(Calendar.MINUTE, 0)
  cal.set(Calendar.SECOND, 0)
  cal.set(Calendar.MILLISECOND, 0)

  val labels = mutableListOf<String>()
  val totals = mutableListOf<Double>()
  for (daysAgo in 6 downTo 0) {
    val startCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -daysAgo) }
    val endCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 1) }
    val startMs = startCal.timeInMillis
    val endMs = endCal.timeInMillis
    val sum = trips.filter { it.endedAtMs in startMs until endMs }.sumOf { it.distanceKm }
    labels.add(dayFmt.format(Date(startMs)))
    totals.add(sum)
  }
  return labels to totals
}
