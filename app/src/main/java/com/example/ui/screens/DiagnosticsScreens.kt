package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.dtc.DtcSeverity
import com.example.data.dtc.TranslatedDtc
import com.example.data.local.ScanHistoryEntity
import com.example.obd.ObdPid
import com.example.obd.TelemetrySnapshot
import com.example.ui.DiagnosticsUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalKokpitColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
  state: DiagnosticsUiState,
  telemetry: TelemetrySnapshot,
  nowMs: Long,
  history: List<ScanHistoryEntity>,
  onScanDtc: () -> Unit,
  onClearMode04: () -> Unit,
  onExportPdfUri: (android.net.Uri) -> Unit,
  onSharePdf: (android.content.Context) -> Unit,
  onOpenDtcCatalog: () -> Unit,
) {
  val context = LocalContext.current
  val semantic = LocalKokpitColors.current
  val currentSpeed = telemetry.freshValue(ObdPid.SPEED, nowMs)
  var clearStep by remember { mutableStateOf(0) } // 0 = closed, 1 = confirm 1, 2 = confirm 2

  val pdfCreateLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.CreateDocument("application/pdf"),
      onResult = { uri -> uri?.let(onExportPdfUri) },
    )

  // Two-step Mode 04 confirmation dialogs
  if (clearStep == 1) {
    AlertDialog(
      onDismissRequest = { clearStep = 0 },
      title = { Text("Konfirmasi 1/2: Hapus Kode DTC (Mode 04)") },
      text = {
        Text(
          "Mode 04 akan menghapus kode DTC tersimpan, freeze-frame, dan mereset status monitor kesiapan (readiness). Simpan laporan PDF terlebih dahulu jika diperlukan. Pastikan kendaraan parkir aman dengan kecepatan 0 km/jam.",
        )
      },
      confirmButton = {
        Button(
          onClick = { clearStep = 2 },
          colors = ButtonDefaults.buttonColors(containerColor = semantic.danger),
          modifier = Modifier.testTag("mode04_confirm_step1"),
        ) {
          Text("Lanjut Konfirmasi Akhir")
        }
      },
      dismissButton = {
        TextButton(onClick = { clearStep = 0 }) { Text("Batal") }
      },
    )
  } else if (clearStep == 2) {
    AlertDialog(
      onDismissRequest = { clearStep = 0 },
      title = { Text("Konfirmasi 2/2: Kirim Perintah Mode 04?") },
      text = {
        Text(
          "Kecepatan ECU saat ini terbaca ${currentSpeed?.toInt() ?: "—"} km/jam. Aplikasi akan memeriksa ulang kecepatan 0 km/jam sesaat sebelum mengirim 04 ke ECU. Anda bertanggung jawab memastikan kendaraan diam dan aman.",
        )
      },
      confirmButton = {
        Button(
          onClick = {
            clearStep = 0
            onClearMode04()
          },
          colors = ButtonDefaults.buttonColors(containerColor = semantic.danger),
          modifier = Modifier.testTag("mode04_confirm_step2"),
        ) {
          Text("Ya, Hapus DTC (Mode 04)")
        }
      },
      dismissButton = {
        TextButton(onClick = { clearStep = 0 }) { Text("Batal") }
      },
    )
  }

  val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale("id", "ID")) }

  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("diagnostics_screen"),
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
          Text("Diagnostik ECU & DTC", style = MaterialTheme.typography.headlineMedium)
          Text(
            text = "Mode 03/07 + terjemahan otomatis database JSON lokal",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        FilledTonalButton(
          onClick = onOpenDtcCatalog,
          modifier = Modifier.testTag("open_dtc_catalog_button"),
        ) {
          Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Kamus")
        }
      }
    }

    // Primary Scan & PDF Export Controls
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
              onClick = onScanDtc,
              enabled = !state.isScanning && !state.isClearing,
              modifier = Modifier.weight(1f).testTag("scan_dtc_button"),
            ) {
              if (state.isScanning) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(8.dp))
              } else {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
              }
              Text("Scan DTC")
            }

            OutlinedButton(
              onClick = { clearStep = 1 },
              enabled = !state.isScanning && !state.isClearing && (currentSpeed == 0.0),
              modifier = Modifier.weight(1f).testTag("clear_dtc_mode04_button"),
            ) {
              Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Hapus (04)")
            }
          }

          if (currentSpeed == null || currentSpeed > 0.0) {
            Text(
              text = "Mode 04 terkunci sampai kecepatan ECU terbaca tepat 0 km/jam (saat ini: ${currentSpeed?.toInt() ?: "—"} km/jam).",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.warning,
            )
          }

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
              onClick = { pdfCreateLauncher.launch("laporan_obd_${System.currentTimeMillis()}.pdf") },
              modifier = Modifier.weight(1f).testTag("save_pdf_button"),
            ) {
              Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Simpan PDF")
            }
            OutlinedButton(
              onClick = { onSharePdf(context) },
              modifier = Modifier.weight(1f).testTag("share_pdf_button"),
            ) {
              Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Bagikan PDF")
            }
          }
        }
      }
    }

    // Readiness & PID 0131 Summary
    item {
      Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Status MIL & Kesiapan ECU", style = MaterialTheme.typography.titleMedium)
          Text(
            text = state.readiness?.summary ?: telemetry.readinessSummary,
            style = MaterialTheme.typography.bodyLarge,
          )
          Text(
            text =
              "Jarak Sejak Penghapusan Kode (PID 0131): ${state.distanceSinceClearKm?.toInt()?.let { "$it km" } ?: "—"}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "Catatan: Ringkasan readiness bukan sertifikasi emisi atau bukti kendaraan sehat.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          state.statusMessage?.let { msg ->
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(text = msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
          }
        }
      }
    }

    // Translated DTC Cards from local JSON database
    item {
      Text(
        text = "Hasil Terjemahan DTC (${state.translatedDtcs.size})",
        style = MaterialTheme.typography.titleMedium,
      )
    }

    if (state.translatedDtcs.isEmpty()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, semantic.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              Icons.Default.CheckCircle,
              contentDescription = null,
              tint = semantic.normal,
              modifier = Modifier.size(28.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
              text =
                if (state.lastScanTimeMs == null) "Tekan \"Scan DTC\" untuk membaca dan menerjemahkan kode kesalahan dari ECU."
                else "Tidak ada kode kesalahan tersimpan (Mode 03) atau pending (Mode 07).",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
        }
      }
    } else {
      items(state.translatedDtcs, key = { "${it.code}_${it.status.name}" }) { dtc ->
        TranslatedDtcCard(dtc = dtc, initiallyExpanded = true)
      }
    }

    // Raw ECU Hex Response
    if (state.rawResponse.isNotBlank()) {
      item {
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Text("Respons Mentah ECU", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
              text = state.rawResponse,
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            )
          }
        }
      }
    }

    // Scan History
    if (history.isNotEmpty()) {
      item {
        Text("Riwayat Scan Lokal", style = MaterialTheme.typography.titleMedium)
      }
      items(history.take(8), key = { it.id }) { item ->
        Card(
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, semantic.cardBorder),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
              Text(
                text = item.vehicleName,
                style = MaterialTheme.typography.labelLarge,
              )
              Text(
                text = dateFmt.format(Date(item.timestampMs)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = item.summaryText, style = MaterialTheme.typography.bodyMedium)
          }
        }
      }
    }
  }
}

@Composable
fun TranslatedDtcCard(
  dtc: TranslatedDtc,
  initiallyExpanded: Boolean = false,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(initiallyExpanded) }
  val semantic = LocalKokpitColors.current
  val sevColor =
    when (dtc.severity) {
      DtcSeverity.TINGGI -> semantic.danger
      DtcSeverity.SEDANG -> semantic.warning
      DtcSeverity.RINGAN -> semantic.info
    }

  Card(
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.55f)),
    modifier = modifier.fillMaxWidth().clickable { expanded = !expanded }.testTag("dtc_card_${dtc.code}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = sevColor.copy(alpha = 0.16f),
          ) {
            Text(
              text = dtc.code,
              style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
              color = sevColor,
              fontWeight = FontWeight.Bold,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(text = dtc.status.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = "${dtc.system} • ${dtc.severity.label}", style = MaterialTheme.typography.labelMedium)
          }
        }
        Icon(
          imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
          contentDescription = "Detail DTC",
        )
      }

      Text(text = dtc.title, style = MaterialTheme.typography.titleMedium)

      AnimatedVisibility(visible = expanded) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
          Text(
            text = dtc.description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = semantic.warning, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Kemungkinan Penyebab", style = MaterialTheme.typography.labelLarge)
              }
              dtc.causes.forEach { cause ->
                Text("• $cause", style = MaterialTheme.typography.bodyMedium)
              }
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            color = semantic.normal.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, semantic.normal.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Build, contentDescription = null, tint = semantic.normal, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Potensi Solusi & Pemeriksaan", style = MaterialTheme.typography.labelLarge, color = semantic.normal)
              }
              dtc.solutions.forEachIndexed { idx, sol ->
                Text("${idx + 1}. $sol", style = MaterialTheme.typography.bodyMedium)
              }
            }
          }
          Text(
            text =
              if (dtc.isFromLocalCatalog) "Sumber: Kamus Database JSON Lokal (dtc_catalog.json)"
              else "Sumber: Dekoder Struktural SAE J2012 (kode belum tercantum di kamus lokal)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
fun DtcCatalogScreen(
  query: String,
  results: List<TranslatedDtc>,
  onQueryChange: (String) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize().testTag("dtc_catalog_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text("Kamus Kode DTC (JSON Lokal)", style = MaterialTheme.typography.headlineMedium)
      Text(
        text = "Cari kode OBD-II (mis. P0300, P0171, U0100) atau kata kunci gejala untuk melihat deskripsi masalah dan potensi solusinya.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(modifier = Modifier.height(8.dp))
      OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text("Cari kode atau gejala (mis. misfire, P0171)") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("dtc_catalog_search_input"),
      )
    }

    items(results, key = { it.code }) { dtc ->
      TranslatedDtcCard(dtc = dtc, initiallyExpanded = results.size == 1)
    }
  }
}
