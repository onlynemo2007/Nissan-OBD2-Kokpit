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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.obd.ConnectionStatus
import com.example.obd.ConsultSessionState
import com.example.obd.NissanConsultKLineParser
import com.example.obd.NissanConsultModule
import com.example.obd.TelemetrySnapshot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NissanConsultScreen(
  state: ConsultSessionState,
  telemetry: TelemetrySnapshot,
  onSelectModule: (NissanConsultModule) -> Unit,
  onConnectSession: () -> Unit,
  onDisconnectSession: () -> Unit,
  onReadLive2101: () -> Unit,
  onToggleLivePolling: () -> Unit,
  onReadDtcs: (NissanConsultModule) -> Unit,
  onClearDtcs: (NissanConsultModule) -> Unit,
  onRunIavl: () -> Unit,
  onRescanSensors: () -> Unit = {},
  onExitScreen: () -> Unit = {},
) {
  DisposableEffect(Unit) {
    onDispose { onExitScreen() }
  }
  val semantic = LocalKokpitColors.current
  val isAdapterReady = telemetry.connectionStatus != ConnectionStatus.DISCONNECTED
  val ect = state.liveData?.coolantTempC
  val isTempValidForIavl = NissanConsultKLineParser.isIdleLearningTempValid(ect)

  var showClearConfirm by remember { mutableStateOf(false) }
  var showIavlConfirm by remember { mutableStateOf(false) }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text("Hapus DTC Modul ${state.activeModule.shortLabel} (14 FF 00)?") },
      text = {
        Text(
          "Perintah KWP2000 14 FF 00 akan dikirim ke header ${state.activeModule.headerHex} (${state.activeModule.shortLabel}). Pastikan kontak ON dan kendaraan berhenti aman.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showClearConfirm = false
            onClearDtcs(state.activeModule)
          },
          colors = ButtonDefaults.buttonColors(containerColor = semantic.danger),
          modifier = Modifier.testTag("confirm_consult_clear_dtc_button"),
        ) {
          Text("Ya, Kirim 14 FF 00")
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text("Batal") }
      },
    )
  }

  if (showIavlConfirm) {
    AlertDialog(
      onDismissRequest = { showIavlConfirm = false },
      title = { Text("Jalankan Idle Air Volume Learning (31 81 01)?") },
      text = {
        Text(
          "Suhu coolant terbaca ${ect?.toInt() ?: "—"}°C (memenuhi 70°C–95°C). Pastikan sebelum melanjutkan:\n" +
            "• Transmisi P atau N, rem parkir aktif\n" +
            "• A/C, lampu besar, kipas & beban listrik OFF\n" +
            "• Posisi kemudi lurus, mesin hidup idle normal\n\n" +
            "Aplikasi akan memverifikasi ulang suhu ECT 21 01 sesaat sebelum mengirim 31 81 01.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            showIavlConfirm = false
            onRunIavl()
          },
          modifier = Modifier.testTag("confirm_consult_iavl_button"),
        ) {
          Text("Jalankan 31 81 01")
        }
      },
      dismissButton = {
        TextButton(onClick = { showIavlConfirm = false }) { Text("Batal") }
      },
    )
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("nissan_consult_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Header & Protocol Summary
    item {
      Text("Nissan Livina L10 — K-Line KWP2000", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Protokol ELM327 v1.5 (ATSP5 • ATFI • 10 C0 / Service 22) via Bluetooth SPP / Wi-Fi TCP",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    // Module Selector & KWP2000 Session Control
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Sesi Diagnostik & Target Modul", style = MaterialTheme.typography.titleMedium)
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (state.sessionActive) semantic.normal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
            ) {
              Text(
                text = if (state.sessionActive) "SESI AKTIF" else "SIAP",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (state.sessionActive) semantic.normal else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              )
            }
          }

          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NissanConsultModule.entries.forEach { mod ->
              FilterChip(
                selected = state.activeModule == mod,
                onClick = { onSelectModule(mod) },
                enabled = !state.isBusy,
                label = { Text("${mod.shortLabel} (${mod.headerHex})") },
                modifier = Modifier.testTag("consult_module_${mod.shortLabel.lowercase(Locale.ROOT)}"),
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = onConnectSession,
              enabled = isAdapterReady && !state.isBusy,
              modifier = Modifier.weight(1f).testTag("consult_open_session_button"),
            ) {
              if (state.isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(6.dp))
              } else {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
              }
              Text("Buka Sesi (ATFI)")
            }
            OutlinedButton(
              onClick = onDisconnectSession,
              enabled = isAdapterReady && !state.isBusy && state.sessionActive,
              modifier = Modifier.weight(1f).testTag("consult_close_session_button"),
            ) {
              Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Tutup (ATD)")
            }
          }

          state.statusMessage?.let { msg ->
            Text(
              text = msg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // 1. Live Data 21 01 Card (ECM 81 10 FC)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth().testTag("consult_live_2101_card"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("1. Live Data ECM (21 01 / Service 22)", style = MaterialTheme.typography.titleMedium)
              Text(
                text = "Parsing RPM & Suhu Coolant (ECT) dari header 81 10 FC",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.weight(1f),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text("Putaran Mesin (RPM)", style = MaterialTheme.typography.labelSmall)
                Text(
                  text = state.liveData?.rpm?.let { "${it.toInt()} rpm" } ?: "—",
                  style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                  fontWeight = FontWeight.Bold,
                  modifier = Modifier.testTag("consult_rpm_value"),
                )
              }
            }
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.surfaceVariant,
              modifier = Modifier.weight(1f),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text("Suhu Coolant (ECT)", style = MaterialTheme.typography.labelSmall)
                Text(
                  text = ect?.let { "${it.toInt()} °C" } ?: "—",
                  style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                  fontWeight = FontWeight.Bold,
                  color =
                    when {
                      ect == null -> MaterialTheme.colorScheme.onSurface
                      isTempValidForIavl -> semantic.normal
                      ect > 95.0 -> semantic.danger
                      else -> semantic.warning
                    },
                  modifier = Modifier.testTag("consult_ect_value"),
                )
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = onReadLive2101,
              enabled = isAdapterReady && !state.isBusy,
              modifier = Modifier.weight(1f).testTag("consult_read_2101_button"),
            ) {
              Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Baca Live")
            }
            Button(
              onClick = onToggleLivePolling,
              enabled = isAdapterReady && !state.isBusy,
              modifier = Modifier.weight(1f).testTag("consult_toggle_polling_button"),
            ) {
              Text(if (state.isLivePolling) "Hentikan Polling" else "Polling Live")
            }
          }
          OutlinedButton(
            onClick = onRescanSensors,
            enabled = isAdapterReady && !state.isBusy,
            modifier = Modifier.fillMaxWidth().testTag("consult_rescan_cid_button"),
          ) {
            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Pindai Ulang Semua Sensor Service 22 & ECU ID (1A)")
          }

          (state.liveData?.ecuPartNumber ?: telemetry.ecuPartNumber)?.let { ecuId ->
            Text(
              text = "Identifikasi ECU (1A): $ecuId",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.primary,
            )
          }

          state.liveData?.let { live ->
            val extraMetrics =
              (listOfNotNull(
                live.speedKmh?.let { "Kecepatan" to "${it.toInt()} km/jam" },
                live.batteryVoltageV?.let { "Voltase ECU" to String.format(Locale.US, "%.2f V", it) },
                live.iatTempC?.let { "Suhu Intake" to "${it.toInt()} °C" },
                live.throttlePct?.let { "Throttle" to "${it.toInt()} %" },
                live.mafGs?.let { "MAF" to String.format(Locale.US, "%.1f g/s", it) },
                live.engineLoadPct?.let { "Beban Mesin" to "${it.toInt()} %" },
                live.stftPct?.let { "STFT" to String.format(Locale.US, "%+.1f %%", it) },
                live.ltftPct?.let { "LTFT" to String.format(Locale.US, "%+.1f %%", it) },
                live.o2B1S1V?.let { "O2 B1S1" to String.format(Locale.US, "%.2f V", it) },
                live.o2B1S2V?.let { "O2 B1S2" to String.format(Locale.US, "%.2f V", it) },
                live.mapKpa?.let { "MAP" to "${it.toInt()} kPa" },
                live.ignitionTimingDeg?.let { "Pengapian" to String.format(Locale.US, "%.0f° BTDC", it) },
                live.iacvPct?.let { "IACV/AAC" to String.format(Locale.US, "%.1f %%", it) },
                live.baseFuelMs?.let { "Base Fuel" to String.format(Locale.US, "%.2f ms", it) },
                live.injPulseMs?.let { "Injektor B1" to String.format(Locale.US, "%.2f ms", it) },
              ) + telemetry.extraMetrics.values
                .filter { it.key !in setOf("IGN_TIMING", "IACV_AAC", "BASE_FUEL", "INJ_PULSE", "O2_B1S2") }
                .map { it.label to it.formattedValue } +
                live.rawCidValues.entries
                  .filter { (cid, _) -> telemetry.extraMetrics.values.none { it.cidHex == cid } }
                  .map { (cid, v) -> "CID $cid" to v }).distinctBy { it.first }
            if (extraMetrics.isNotEmpty()) {
              FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 3,
              ) {
                extraMetrics.forEach { (label, valText) ->
                  Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(0.31f),
                  ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                      Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = valText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.SemiBold,
                      )
                    }
                  }
                }
              }
            }
            live.discoveredCidSummary?.takeIf { it.isNotBlank() }?.let { cidSummary ->
              Text(
                text = "CID Service 22: $cidSummary",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
              )
            }
            Text(
              text = "Raw: ${live.rawHex}",
              style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // 2. Module DTC Read (18 00 FF 00) & Clear (14 FF 00)
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth().testTag("consult_dtc_card"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "2. DTC Modul ${state.activeModule.shortLabel} (${state.activeModule.headerHex})",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = "Baca kode (18 00 FF 00) & hapus kode (14 FF 00) untuk ECM (81 10 FC), TCM (81 18 FC), dan ABS (81 28 FC).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = { onReadDtcs(state.activeModule) },
              enabled = isAdapterReady && !state.isBusy,
              modifier = Modifier.weight(1f).testTag("consult_read_dtc_button"),
            ) {
              Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Baca DTC")
            }
            OutlinedButton(
              onClick = { showClearConfirm = true },
              enabled = isAdapterReady && !state.isBusy,
              modifier = Modifier.weight(1f).testTag("consult_clear_dtc_button"),
            ) {
              Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Hapus DTC")
            }
          }
        }
      }
    }

    if (state.dtcList.isNotEmpty()) {
      items(state.dtcList, key = { "${state.activeModule.ecuAddress}_${it.code}" }) { item ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Modul: ${state.activeModule.shortLabel} (${state.activeModule.headerHex})",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Status Byte: ${item.statusByteHex}",
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          TranslatedDtcCard(dtc = item.translated, initiallyExpanded = true)
        }
      }
    }

    // 3. Idle Air Volume Learning (31 81 01) — Strict 70°C - 95°C Coolant Gate
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
          width = 1.dp,
          color = if (isTempValidForIavl) semantic.normal.copy(alpha = 0.6f) else semantic.warning.copy(alpha = 0.6f),
        ),
        modifier = Modifier.fillMaxWidth().testTag("consult_iavl_card"),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("3. Idle Air Volume Learning (31 81 01)", style = MaterialTheme.typography.titleMedium)
          }
          Text(
            text = "Hanya dijalankan jika suhu coolant (ECT) dari ECM (21 01) berada di rentang 70°C – 95°C.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Surface(
            shape = RoundedCornerShape(10.dp),
            color = if (isTempValidForIavl) semantic.normal.copy(alpha = 0.12f) else semantic.warning.copy(alpha = 0.12f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = if (isTempValidForIavl) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (isTempValidForIavl) semantic.normal else semantic.warning,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text =
                  when {
                    ect == null -> "Baca Live Data ECM terlebih dahulu untuk memverifikasi suhu coolant (70°C–95°C)."
                    isTempValidForIavl -> "Suhu ECT ${ect.toInt()}°C memenuhi syarat (70°C–95°C). Siap menjalankan IAVL."
                    else -> "Terkunci: Suhu ECT ${ect.toInt()}°C di luar rentang wajib 70°C–95°C."
                  },
                style = MaterialTheme.typography.bodyMedium,
                color = if (isTempValidForIavl) semantic.normal else semantic.warning,
              )
            }
          }

          Button(
            onClick = { showIavlConfirm = true },
            enabled = isAdapterReady && !state.isBusy && isTempValidForIavl,
            modifier = Modifier.fillMaxWidth().testTag("consult_run_iavl_button"),
          ) {
            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Jalankan Idle Air Volume Learning (31 81 01)")
          }

          state.iavlResultMessage?.let { resMsg ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
            Text(
              text = resMsg,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.testTag("consult_iavl_result_text"),
            )
          }
        }
      }
    }

    // Raw AT & KWP2000 Command Log
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Log Protokol K-Line (ATSP5 / ATFI / KWP2000)", style = MaterialTheme.typography.labelLarge)
          }
          Text(
            text =
              if (state.commandLog.isEmpty()) "Belum ada pertukaran perintah K-Line pada sesi ini."
              else state.commandLog.takeLast(14).joinToString("\n\n"),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
          )
        }
      }
    }
  }
}
