package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.local.AppPreferences
import com.example.obd.ConnectionMode
import com.example.obd.ConnectionStatus
import com.example.obd.ElmProtocol
import com.example.obd.LivinaTestResult
import com.example.obd.PairedBluetoothDevice
import com.example.obd.TelemetrySnapshot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors

@Composable
fun ConnectionStatusScreen(
  telemetry: TelemetrySnapshot,
  compatibilityReport: String?,
  terminalLogs: List<String>,
  livinaTestResult: LivinaTestResult?,
  consultProbeReport: String?,
  isTestingProfile: Boolean,
  onRunCompatibility: () -> Unit,
  onSendTerminal: (String) -> Unit,
  onRunLivinaTest: () -> Unit,
  onApplyLivinaProtocol: () -> Unit,
  onRunConsultProbe: () -> Unit,
  onOpenNissanConsult: () -> Unit,
  onOpenSettings: () -> Unit,
  onCopiedMessage: (String) -> Unit,
) {
  val context = LocalContext.current
  val semantic = LocalKokpitColors.current
  var terminalInput by remember { mutableStateOf("") }
  var showLivinaConfirm by remember { mutableStateOf(false) }
  var showConsultConfirm by remember { mutableStateOf(false) }

  if (showLivinaConfirm) {
    AlertDialog(
      onDismissRequest = { showLivinaConfirm = false },
      title = { Text("Uji Profil Nissan Livina L10 (HR15DE/HR16DE/MR18DE)") },
      text = {
        Text(
          "Pastikan kendaraan terparkir aman dengan rem parkir terpasang, transmisi P/Netral, dan kontak ON. Uji akan memindai CAN Bus (ISO 15765-4) sebagai jalur utama, lalu ISO 14230-4 (KWP2000) dan ISO 9141-2. Jangan cabut adaptor selama uji.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showLivinaConfirm = false
            onRunLivinaTest()
          },
          modifier = Modifier.testTag("confirm_livina_test_button"),
        ) {
          Text("Mulai Uji")
        }
      },
      dismissButton = {
        TextButton(onClick = { showLivinaConfirm = false }) { Text("Batal") }
      },
    )
  }

  if (showConsultConfirm) {
    AlertDialog(
      onDismissRequest = { showConsultConfirm = false },
      title = { Text("Uji Probe Nissan CONSULT-II / CONSULT-III") },
      text = {
        Text(
          "Uji baca-saja ini mengirim permintaan pasif pada CAN Bus ISO 15765-4 (header 7E0) dan K-Line KWP2000 (header 81 10 FC) untuk menampilkan respons mentah. Tidak menghapus DTC, tidak mengubah coding, dan tidak menjalankan aktuator. Lanjutkan hanya jika kendaraan diam & aman.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showConsultConfirm = false
            onRunConsultProbe()
          },
          modifier = Modifier.testTag("confirm_consult_probe_button"),
        ) {
          Text("Jalankan Probe")
        }
      },
      dismissButton = {
        TextButton(onClick = { showConsultConfirm = false }) { Text("Batal") }
      },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("connection_status_screen"),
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
          Text("Status Koneksi & Terminal", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Kondisi adaptor, uji kompatibilitas baca-saja, dan diagnostik protokol v0.4",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.testTag("goto_conn_settings_button")) {
          Text("Atur")
        }
      }
    }

    // Adapter & ECU State Card
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Status Saat Ini", style = MaterialTheme.typography.titleMedium)
          Text("Status: ${telemetry.connectionStatus.label}")
          Text("Adaptor (ATI): ${telemetry.adapterInfo}", style = MaterialTheme.typography.bodyMedium)
          Text("Protokol (ATDP): ${telemetry.protocolDesc}", style = MaterialTheme.typography.bodyMedium)
          Text("PID Terdeteksi: ${telemetry.supportedPids.size} PID Mode 01", style = MaterialTheme.typography.bodyMedium)
          telemetry.lastError?.let { err ->
            Text("Info/Error: $err", color = semantic.warning, style = MaterialTheme.typography.bodyMedium)
          }
          Spacer(modifier = Modifier.height(6.dp))
          Button(
            onClick = onRunCompatibility,
            modifier = Modifier.fillMaxWidth().testTag("run_compatibility_button"),
          ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Uji Kompatibilitas Baca-Saja (ATI/ATDP/0100/RPM/Coolant/ATRV)")
          }
          compatibilityReport?.let { rep ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = rep,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }
    }

    // v0.4 Grand Livina 2007 OBD-II Profile Diagnostics
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().testTag("livina_profile_card"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Uji Profil Nissan Livina L10 — OBD-II (v0.4)", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "ECU Livina L10 (HR15DE/HR16DE/MR18DE) memakai CAN Bus (ISO 15765-4) sebagai jalur utama serta mendukung KWP2000 (ISO 14230-4), ISO 9141-2, dan Nissan CONSULT-II/III pada varian atau modul tertentu.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = { showLivinaConfirm = true },
              enabled = !isTestingProfile,
              modifier = Modifier.weight(1f).testTag("run_livina_test_button"),
            ) {
              if (isTestingProfile) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(6.dp))
              }
              Text("Uji Profil L10")
            }
            OutlinedButton(
              onClick = { showConsultConfirm = true },
              enabled = !isTestingProfile,
              modifier = Modifier.weight(1f).testTag("run_consult_probe_button"),
            ) {
              Text("Probe CONSULT")
            }
          }

          FilledTonalButton(
            onClick = onOpenNissanConsult,
            modifier = Modifier.fillMaxWidth().testTag("open_nissan_consult_button"),
          ) {
            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Konsol K-Line L10 (ATSP5 / ATFI / 10 C0 / IAVL)")
          }

          livinaTestResult?.let { res ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = res.reportText,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier.padding(10.dp),
              )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              if (res.success && res.recommendedProtocol != null) {
                FilledTonalButton(
                  onClick = onApplyLivinaProtocol,
                  modifier = Modifier.weight(1f).testTag("apply_livina_profile_button"),
                ) {
                  Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Pakai Profil Hasil Uji")
                }
              }
              OutlinedButton(
                onClick = {
                  val fullReport =
                    buildString {
                      appendLine(res.reportText)
                      consultProbeReport?.let {
                        appendLine()
                        appendLine(it)
                      }
                    }
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  cm.setPrimaryClip(ClipData.newPlainText("Laporan Uji Livina", fullReport))
                  onCopiedMessage("Laporan uji Livina disalin ke clipboard.")
                },
                modifier = Modifier.weight(1f).testTag("copy_livina_report_button"),
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Salin Laporan")
              }
            }
          }

          consultProbeReport?.let { probe ->
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = probe,
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                modifier = Modifier.padding(10.dp),
              )
            }
          }
        }
      }
    }

    // Read-only Terminal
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
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Log Koneksi & Terminal ELM327", style = MaterialTheme.typography.titleMedium)
            }
            if (terminalLogs.isNotEmpty()) {
              OutlinedButton(
                onClick = {
                  val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  cm.setPrimaryClip(ClipData.newPlainText("Log Koneksi ELM327", terminalLogs.joinToString("\n\n")))
                  onCopiedMessage("Log koneksi ELM327 disalin ke clipboard.")
                },
                modifier = Modifier.testTag("copy_terminal_log_button"),
              ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Salin Log")
              }
            }
          }
          Text(
            text = "Hanya mengizinkan Mode 01 (01xx), Service 22/1A, ATI, ATDP, dan ATRV. Mode 04 diblokir di terminal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
              value = terminalInput,
              onValueChange = { terminalInput = it },
              label = { Text("Perintah (mis. 010C, ATI, ATRV)") },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("terminal_command_input"),
            )
            Button(
              onClick = {
                val cmd = terminalInput
                terminalInput = ""
                onSendTerminal(cmd)
              },
              modifier = Modifier.testTag("terminal_send_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Kirim perintah")
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = if (terminalLogs.isEmpty()) "Belum ada log perintah." else terminalLogs.takeLast(30).joinToString("\n\n"),
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              modifier = Modifier.padding(10.dp),
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectionSettingsScreen(
  prefs: AppPreferences,
  telemetry: TelemetrySnapshot,
  pairedDevices: List<PairedBluetoothDevice>,
  onSelectTransport: (ConnectionMode) -> Unit,
  onRefreshBluetooth: () -> Unit,
  onSelectBluetoothDevice: (PairedBluetoothDevice) -> Unit,
  onSaveWifi: (String, Int) -> Unit,
  onSaveProtocol: (ElmProtocol, Long, Boolean) -> Unit,
  onConnect: () -> Unit,
  onDisconnect: () -> Unit,
) {
  val context = LocalContext.current
  val semantic = LocalKokpitColors.current
  val cfg = prefs.connection
  var wifiHost by remember(cfg.wifiHost) { mutableStateOf(cfg.wifiHost) }
  var wifiPort by remember(cfg.wifiPort) { mutableStateOf(cfg.wifiPort.toString()) }
  var selectedProtocol by remember(cfg.protocol) { mutableStateOf(cfg.protocol) }
  var timeoutMs by remember(cfg.timeoutMs) { mutableStateOf(cfg.timeoutMs) }
  var autoReconnect by remember(cfg.autoReconnect) { mutableStateOf(cfg.autoReconnect) }

  var btPermissionGranted by remember {
    mutableStateOf(hasBluetoothPermissions(context))
  }
  val btPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestMultiplePermissions(),
      onResult = { results ->
        btPermissionGranted = results.values.all { it } || hasBluetoothPermissions(context)
        if (btPermissionGranted) {
          onRefreshBluetooth()
        }
      },
    )

  LaunchedEffect(btPermissionGranted) {
    if (btPermissionGranted) onRefreshBluetooth()
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("connection_settings_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Pengaturan Koneksi Adaptor", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Bluetooth Classic SPP, Wi-Fi TCP, dan pemilihan protokol ELM327",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Transport Mode Selector
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Jalur Koneksi Fisik", style = MaterialTheme.typography.titleMedium)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilterChip(
              selected = cfg.mode == ConnectionMode.BLUETOOTH,
              onClick = { onSelectTransport(ConnectionMode.BLUETOOTH) },
              label = { Text("Bluetooth SPP") },
              leadingIcon = { Icon(Icons.Default.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.weight(1f).testTag("select_bt_chip"),
            )
            FilterChip(
              selected = cfg.mode == ConnectionMode.WIFI,
              onClick = { onSelectTransport(ConnectionMode.WIFI) },
              label = { Text("Wi-Fi TCP") },
              leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(18.dp)) },
              modifier = Modifier.weight(1f).testTag("select_wifi_chip"),
            )
          }

          if (cfg.mode != ConnectionMode.WIFI) {
            // Bluetooth paired devices
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Perangkat Bluetooth Terpasang", style = MaterialTheme.typography.labelLarge)
              TextButton(
                onClick = {
                  if (hasBluetoothPermissions(context)) {
                    onRefreshBluetooth()
                  } else {
                    val perms =
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                      } else {
                        arrayOf(Manifest.permission.BLUETOOTH)
                      }
                    btPermissionLauncher.launch(perms)
                  }
                },
                modifier = Modifier.testTag("refresh_bt_button"),
              ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (btPermissionGranted) "Muat Ulang" else "Beri Izin BT")
              }
            }

            if (!btPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              Text(
                text = "Android 12+ memerlukan izin Perangkat di sekitar untuk melihat perangkat Bluetooth yang sudah dipasangkan.",
                style = MaterialTheme.typography.bodyMedium,
                color = semantic.warning,
              )
            } else if (pairedDevices.isEmpty()) {
              Text(
                text = "Belum ada perangkat Bluetooth terpasang. Pasangkan adaptor ELM327 melalui Pengaturan Bluetooth Android terlebih dahulu (BLE tidak didukung).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pairedDevices.forEach { dev ->
                  val selected = dev.address == cfg.btDeviceAddress
                  Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier =
                      Modifier.fillMaxWidth()
                        .clickable { onSelectBluetoothDevice(dev) }
                        .testTag("bt_device_${dev.address}"),
                  ) {
                    Row(
                      modifier = Modifier.padding(12.dp),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column {
                        Text(dev.name, style = MaterialTheme.typography.labelLarge)
                        Text(dev.address, style = MaterialTheme.typography.labelSmall)
                      }
                      if (selected) Text("Dipilih", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
              }
            }
          } else {
            // Wi-Fi TCP form
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedTextField(
                value = wifiHost,
                onValueChange = { wifiHost = it },
                label = { Text("IP Adaptor (contoh 192.168.0.10)") },
                singleLine = true,
                modifier = Modifier.weight(2f).testTag("wifi_host_input"),
              )
              OutlinedTextField(
                value = wifiPort,
                onValueChange = { wifiPort = it.filter { c -> c.isDigit() } },
                label = { Text("Port") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("wifi_port_input"),
              )
            }
            OutlinedButton(
              onClick = { onSaveWifi(wifiHost, wifiPort.toIntOrNull() ?: 35000) },
              modifier = Modifier.fillMaxWidth().testTag("save_wifi_button"),
            ) {
              Text("Simpan IP & Port Wi-Fi")
            }
          }
        }
      }
    }

    // Protocol, Timeout, Auto-Reconnect
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SettingsEthernet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Protokol OBD-II & Timeout", style = MaterialTheme.typography.titleMedium)
          }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ElmProtocol.entries.forEach { proto ->
              FilterChip(
                selected = selectedProtocol == proto,
                onClick = {
                  selectedProtocol = proto
                  onSaveProtocol(proto, timeoutMs, autoReconnect)
                },
                label = { Text(proto.label) },
              )
            }
          }

          Text("Timeout Respons Minimum: ${timeoutMs} ms", style = MaterialTheme.typography.labelLarge)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1000L, 1500L, 2500L, 4000L).forEach { ms ->
              FilterChip(
                selected = timeoutMs == ms,
                onClick = {
                  timeoutMs = ms
                  onSaveProtocol(selectedProtocol, ms, autoReconnect)
                },
                label = { Text("${ms}ms") },
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Auto-Reconnect Saat Aplikasi Terlihat", style = MaterialTheme.typography.labelLarge)
              Text(
                text = "Hanya mencoba menyambung ulang ketika Kokpit OBD terbuka di layar.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = autoReconnect,
              onCheckedChange = {
                autoReconnect = it
                onSaveProtocol(selectedProtocol, timeoutMs, it)
              },
              modifier = Modifier.testTag("auto_reconnect_switch"),
            )
          }
        }
      }
    }

    // Connect / Disconnect Actions
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
          onClick = onConnect,
          modifier = Modifier.weight(1f).testTag("connect_adapter_button"),
        ) {
          Text("Hubungkan Adaptor")
        }
        OutlinedButton(
          onClick = onDisconnect,
          enabled = telemetry.connectionStatus != ConnectionStatus.DISCONNECTED,
          modifier = Modifier.weight(1f).testTag("disconnect_adapter_button"),
        ) {
          Text("Putuskan")
        }
      }
    }
  }
}

private fun hasBluetoothPermissions(context: Context): Boolean {
  return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
    ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
  } else {
    true
  }
}
