package com.example.data.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.dtc.TranslatedDtc
import com.example.data.local.BackupSnapshot
import com.example.data.local.BlackboxCaptureEntity
import com.example.data.local.ScanHistoryEntity
import com.example.data.local.ServiceRecordEntity
import com.example.data.local.TripRecordEntity
import com.example.data.local.VehicleEntity
import com.example.obd.MultiSensorSeriesPoint
import com.example.obd.ObdPid
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
data class KokpitBackupJson(
  val version: Int = 1,
  val exportedAtMs: Long,
  val vehicles: List<VehicleBackupDto>,
  val serviceRecords: List<ServiceBackupDto>,
  val trips: List<TripBackupDto>,
  val scans: List<ScanBackupDto>,
  val blackbox: List<BlackboxBackupDto>,
)

@JsonClass(generateAdapter = true)
data class VehicleBackupDto(
  val id: Long,
  val name: String,
  val makeModel: String,
  val year: Int,
  val engineCode: String,
  val manualOdometerKm: Int,
  val createdAtMs: Long,
)

@JsonClass(generateAdapter = true)
data class ServiceBackupDto(
  val vehicleId: Long,
  val title: String,
  val odometerKm: Int,
  val notes: String,
  val dateMs: Long,
)

@JsonClass(generateAdapter = true)
data class TripBackupDto(
  val vehicleId: Long,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val distanceKm: Double,
  val avgSpeedKmh: Double,
  val fuelUsedLiters: Double?,
  val isDemo: Boolean,
)

@JsonClass(generateAdapter = true)
data class ScanBackupDto(
  val vehicleName: String,
  val timestampMs: Long,
  val milOn: Boolean,
  val storedCodesCsv: String,
  val pendingCodesCsv: String,
  val summaryText: String,
  val rawHex: String,
  val isDemo: Boolean,
)

@JsonClass(generateAdapter = true)
data class BlackboxBackupDto(
  val timestampMs: Long,
  val triggerReason: String,
  val sampleCount: Int,
  val maxRpm: Double,
  val maxSpeedKmh: Double,
  val maxCoolantC: Double,
  val minVoltageV: Double,
  val framesJson: String,
  val isDemo: Boolean,
)

class ExportManager(private val context: Context) {
  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val backupAdapter = moshi.adapter(KokpitBackupJson::class.java).indent("  ")
  private val dateFormat = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID"))

  suspend fun writeInspectionPdfToUri(
    uri: Uri,
    vehicle: VehicleEntity?,
    milOn: Boolean?,
    readinessSummary: String,
    distanceSinceClearKm: Double?,
    translatedDtcs: List<TranslatedDtc>,
    rawHex: String,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { out ->
          renderDiagnosticPdf(
            outputStream = out,
            vehicle = vehicle,
            milOn = milOn,
            readinessSummary = readinessSummary,
            distanceSinceClearKm = distanceSinceClearKm,
            translatedDtcs = translatedDtcs,
            rawHex = rawHex,
          )
        } ?: error("Tidak dapat membuka file tujuan.")
      }
    }

  suspend fun createShareablePdfUri(
    vehicle: VehicleEntity?,
    milOn: Boolean?,
    readinessSummary: String,
    distanceSinceClearKm: Double?,
    translatedDtcs: List<TranslatedDtc>,
    rawHex: String,
  ): Result<Uri> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "laporan_kokpit_obd_${System.currentTimeMillis()}.pdf")
        file.outputStream().use { out ->
          renderDiagnosticPdf(
            outputStream = out,
            vehicle = vehicle,
            milOn = milOn,
            readinessSummary = readinessSummary,
            distanceSinceClearKm = distanceSinceClearKm,
            translatedDtcs = translatedDtcs,
            rawHex = rawHex,
          )
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
      }
    }

  private fun renderDiagnosticPdf(
    outputStream: OutputStream,
    vehicle: VehicleEntity?,
    milOn: Boolean?,
    readinessSummary: String,
    distanceSinceClearKm: Double?,
    translatedDtcs: List<TranslatedDtc>,
    rawHex: String,
  ) {
    val doc = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    var pageNumber = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
    var canvas = page.canvas
    var y = 48f

    val titlePaint =
      Paint().apply {
        color = Color.rgb(15, 23, 42)
        textSize = 18f
        isFakeBoldText = true
      }
    val headingPaint =
      Paint().apply {
        color = Color.rgb(14, 116, 144)
        textSize = 12f
        isFakeBoldText = true
      }
    val bodyPaint =
      Paint().apply {
        color = Color.rgb(30, 41, 59)
        textSize = 10f
      }
    val mutedPaint =
      Paint().apply {
        color = Color.rgb(100, 116, 139)
        textSize = 9f
      }

    fun newPageIfNeeded(neededHeight: Float) {
      if (y + neededHeight > pageHeight - 48f) {
        doc.finishPage(page)
        pageNumber++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        canvas = page.canvas
        y = 48f
      }
    }

    fun drawWrapped(text: String, paint: Paint, indent: Float = 40f, lineHeight: Float = 14f) {
      val maxWidth = pageWidth - indent - 40f
      val words = text.split(" ")
      val line = StringBuilder()
      for (word in words) {
        val candidate = if (line.isEmpty()) word else "${line} $word"
        if (paint.measureText(candidate) <= maxWidth) {
          line.clear()
          line.append(candidate)
        } else {
          newPageIfNeeded(lineHeight)
          canvas.drawText(line.toString(), indent, y, paint)
          y += lineHeight
          line.clear()
          line.append(word)
        }
      }
      if (line.isNotEmpty()) {
        newPageIfNeeded(lineHeight)
        canvas.drawText(line.toString(), indent, y, paint)
        y += lineHeight
      }
    }

    canvas.drawText("LAPORAN DIAGNOSTIK KOKPIT OBD", 40f, y, titlePaint)
    y += 18f
    canvas.drawText(
      "Tanggal: ${dateFormat.format(Date())} | Sumber: Adaptor OBD-II ELM327",
      40f,
      y,
      mutedPaint,
    )
    y += 22f

    canvas.drawText("1. Ringkasan Kendaraan & Status ECU", 40f, y, headingPaint)
    y += 16f
    val vehicleLine =
      if (vehicle != null) {
        "${vehicle.name} (${vehicle.makeModel} ${vehicle.year}, Mesin: ${vehicle.engineCode}, Odometer Manual: ${vehicle.manualOdometerKm} km)"
      } else {
        "Kendaraan belum dipilih"
      }
    drawWrapped(vehicleLine, bodyPaint)
    drawWrapped("Status MIL: ${when (milOn) { true -> "MENYALA"; false -> "MATI"; null -> "—" }}", bodyPaint)
    drawWrapped("Ringkasan Kesiapan: $readinessSummary", bodyPaint)
    drawWrapped(
      "Jarak Sejak Penghapusan Kode (PID 0131): ${distanceSinceClearKm?.toInt()?.let { "$it km" } ?: "—"}",
      bodyPaint,
    )
    y += 10f

    newPageIfNeeded(30f)
    canvas.drawText("2. Kode Kesalahan (DTC) & Terjemahan Kamus Lokal", 40f, y, headingPaint)
    y += 16f
    if (translatedDtcs.isEmpty()) {
      drawWrapped("Tidak ada kode kesalahan tersimpan (Mode 03) maupun pending (Mode 07).", bodyPaint)
    } else {
      for (dtc in translatedDtcs) {
        newPageIfNeeded(60f)
        drawWrapped("${dtc.code} [${dtc.status.label}] — ${dtc.title}", headingPaint)
        drawWrapped("Sistem: ${dtc.system} | Tingkat: ${dtc.severity.label}", mutedPaint, indent = 48f)
        drawWrapped("Deskripsi: ${dtc.description}", bodyPaint, indent = 48f)
        drawWrapped("Potensi Solusi: ${dtc.solutions.joinToString("; ")}", bodyPaint, indent = 48f)
        y += 6f
      }
    }
    y += 8f

    newPageIfNeeded(40f)
    canvas.drawText("3. Respons Mentah ECU", 40f, y, headingPaint)
    y += 14f
    rawHex.lines().forEach { line ->
      drawWrapped(line, mutedPaint, indent = 40f, lineHeight = 12f)
    }
    y += 12f

    newPageIfNeeded(36f)
    drawWrapped(
      "Catatan: Laporan ini merupakan ringkasan pemindaian OBD-II dan bukan sertifikasi uji emisi resmi atau bukti kendaraan bebas masalah mekanis.",
      mutedPaint,
    )

    doc.finishPage(page)
    doc.writeTo(outputStream)
    doc.close()
  }

  suspend fun writeCsvTelemetryToUri(
    uri: Uri,
    pids: List<ObdPid>,
    series: List<MultiSensorSeriesPoint>,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { w ->
          val header = listOf("timestamp_ms") + pids.map { "${it.pidHex}_${it.baseUnit}" }
          w.write(header.joinToString(","))
          w.newLine()
          for (pt in series) {
            val row =
              listOf(pt.timestampMs.toString()) +
                pids.map { pid ->
                  pt.values[pid]?.let { String.format(Locale.US, "%.3f", it) } ?: ""
                }
            w.write(row.joinToString(","))
            w.newLine()
          }
        } ?: error("Gagal membuka file CSV.")
      }
    }

  suspend fun writeBackupJsonToUri(uri: Uri, snapshot: BackupSnapshot): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dto =
          KokpitBackupJson(
            exportedAtMs = System.currentTimeMillis(),
            vehicles =
              snapshot.vehicles.map {
                VehicleBackupDto(it.id, it.name, it.makeModel, it.year, it.engineCode, it.manualOdometerKm, it.createdAtMs)
              },
            serviceRecords =
              snapshot.serviceRecords.map {
                ServiceBackupDto(it.vehicleId, it.title, it.odometerKm, it.notes, it.dateMs)
              },
            trips =
              snapshot.trips.map {
                TripBackupDto(it.vehicleId, it.startedAtMs, it.endedAtMs, it.distanceKm, it.avgSpeedKmh, it.fuelUsedLiters, it.isDemo)
              },
            scans =
              snapshot.scans.map {
                ScanBackupDto(it.vehicleName, it.timestampMs, it.milOn, it.storedCodesCsv, it.pendingCodesCsv, it.summaryText, it.rawHex, it.isDemo)
              },
            blackbox =
              snapshot.blackbox.map {
                BlackboxBackupDto(it.timestampMs, it.triggerReason, it.sampleCount, it.maxRpm, it.maxSpeedKmh, it.maxCoolantC, it.minVoltageV, it.framesJson, it.isDemo)
              },
          )
        context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { w ->
          w.write(backupAdapter.toJson(dto))
        } ?: error("Gagal menulis file backup JSON.")
      }
    }

  suspend fun readBackupJsonFromUri(uri: Uri): Result<BackupSnapshot> =
    withContext(Dispatchers.IO) {
      runCatching {
        val text =
          context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
            it.readText()
          } ?: error("Gagal membaca file JSON.")
        val dto = backupAdapter.fromJson(text) ?: error("Format JSON backup tidak valid.")
        BackupSnapshot(
          vehicles =
            dto.vehicles.map {
              VehicleEntity(it.id, it.name, it.makeModel, it.year, it.engineCode, it.manualOdometerKm, it.createdAtMs)
            },
          serviceRecords =
            dto.serviceRecords.map {
              ServiceRecordEntity(0, it.vehicleId, it.title, it.odometerKm, it.notes, it.dateMs)
            },
          trips =
            dto.trips.map {
              TripRecordEntity(0, it.vehicleId, it.startedAtMs, it.endedAtMs, it.distanceKm, it.avgSpeedKmh, it.fuelUsedLiters, it.isDemo)
            },
          scans =
            dto.scans.map {
              ScanHistoryEntity(0, it.vehicleName, it.timestampMs, it.milOn, it.storedCodesCsv, it.pendingCodesCsv, it.summaryText, it.rawHex, it.isDemo)
            },
          blackbox =
            dto.blackbox.map {
              BlackboxCaptureEntity(0, it.timestampMs, it.triggerReason, it.sampleCount, it.maxRpm, it.maxSpeedKmh, it.maxCoolantC, it.minVoltageV, it.framesJson, it.isDemo)
            },
        )
      }
    }
}
