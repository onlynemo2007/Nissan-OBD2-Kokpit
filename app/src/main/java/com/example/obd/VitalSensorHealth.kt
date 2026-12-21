package com.example.obd

import com.example.data.local.DashboardGaugeId
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class VitalSensorCategory(
  val title: String,
  val subtitle: String,
  val shortTitle: String,
) {
  FUEL_AIR(
    title = "1. Campuran Bahan Bakar & Udara",
    subtitle = "Paling penting untuk efisiensi bensin, tenaga, dan deteksi kebocoran udara.",
    shortTitle = "BBM & Udara",
  ),
  IGNITION_LOAD(
    title = "2. Pengapian & Beban Mesin",
    subtitle = "Deteksi gejala brebet, kesehatan pembakaran, dan kerak throttle body.",
    shortTitle = "Pengapian & Beban",
  ),
  COOLING_TEMP(
    title = "3. Suhu & Pendinginan (MR18DE)",
    subtitle = "Blok aluminium sangat sensitif panas berlebih; pantau kerja kipas radiator.",
    shortTitle = "Suhu & Pendinginan",
  ),
  ELECTRICAL(
    title = "4. Kelistrikan",
    subtitle = "Sistem injeksi dan throttle elektrik sangat bergantung pada kestabilan tegangan.",
    shortTitle = "Kelistrikan",
  ),
}

enum class VitalHealthStatus(val badgeText: String) {
  NORMAL("Normal"),
  INFO_LOAD("Saat Digas"),
  WARNING("Waspada"),
  CRITICAL("Perlu Cek"),
  NO_DATA("Menunggu"),
}

enum class VitalSensorId(
  val category: VitalSensorCategory,
  val pidLabel: String,
  val title: String,
  val shortTitle: String,
  val normalRangeText: String,
  val guideNote: String,
  val gaugeId: DashboardGaugeId,
  val linkedPid: ObdPid,
) {
  MAF(
    category = VitalSensorCategory.FUEL_AIR,
    pidLabel = "PID 0110",
    title = "MAF (Mass Air Flow)",
    shortTitle = "MAF",
    normalRangeText = "Idle hangat tanpa AC: 1,8 – 2,8 g/s",
    guideNote = "Jika terlalu rendah saat digas, sensor MAF kotor sehingga tenaga berat dan boros.",
    gaugeId = DashboardGaugeId.MAF,
    linkedPid = ObdPid.MAF,
  ),
  STFT(
    category = VitalSensorCategory.FUEL_AIR,
    pidLabel = "PID 0106",
    title = "STFT (Short Term Fuel Trim)",
    shortTitle = "STFT",
    normalRangeText = "-5% s/d +5% (toleransi ±10%)",
    guideNote = "Positif tinggi = campuran kurus (lean/bocor vakum). Negatif tinggi = terlalu kaya (rich).",
    gaugeId = DashboardGaugeId.STFT,
    linkedPid = ObdPid.STFT,
  ),
  LTFT(
    category = VitalSensorCategory.FUEL_AIR,
    pidLabel = "PID 0107",
    title = "LTFT (Long Term Fuel Trim)",
    shortTitle = "LTFT",
    normalRangeText = "-5% s/d +5% (toleransi ±10%)",
    guideNote = "Koreksi jangka panjang ECU. >+10% indikasi bocor vakum/MAF; <-10% indikasi injektor boros.",
    gaugeId = DashboardGaugeId.LTFT,
    linkedPid = ObdPid.LTFT,
  ),
  O2_B1S1(
    category = VitalSensorCategory.FUEL_AIR,
    pidLabel = "PID 0114 / 0124",
    title = "O2 Sensor Bank 1 Sensor 1",
    shortTitle = "O2 B1S1",
    normalRangeText = "Narrowband 0,10–0,90 V • Wideband ~1,00 λ",
    guideNote = "Mengukur kadar oksigen sebelum katalis untuk mengoreksi campuran udara-bensin.",
    gaugeId = DashboardGaugeId.O2_B1S1,
    linkedPid = ObdPid.O2_B1S1,
  ),
  IGNITION_TIMING(
    category = VitalSensorCategory.IGNITION_LOAD,
    pidLabel = "PID 010E",
    title = "Ignition Timing Advance",
    shortTitle = "Timing",
    normalRangeText = "Idle hangat: 8° – 15° BTDC (25°–40° saat digas)",
    guideNote = "Harus naik halus saat pedal gas diinjak. Jika liar saat idle, cek koil, busi, atau knock sensor.",
    gaugeId = DashboardGaugeId.IGN_TIMING,
    linkedPid = ObdPid.IGNITION_TIMING,
  ),
  THROTTLE(
    category = VitalSensorCategory.IGNITION_LOAD,
    pidLabel = "PID 0111",
    title = "Throttle Position (TPS)",
    shortTitle = "TPS",
    normalRangeText = "Idle hangat tanpa AC: 1,5% – 4,0%",
    guideNote = "Jika >5–7% saat idle, throttle body berkerak karbon — bersihkan & lakukan IAVL.",
    gaugeId = DashboardGaugeId.THROTTLE,
    linkedPid = ObdPid.THROTTLE,
  ),
  ENGINE_LOAD(
    category = VitalSensorCategory.IGNITION_LOAD,
    pidLabel = "PID 0104",
    title = "Calculated Engine Load",
    shortTitle = "Beban Mesin",
    normalRangeText = "Idle hangat tanpa AC: 15% – 25%",
    guideNote = "Jika >30% saat idle tanpa AC, cek hambatan mekanis atau akurasi sensor udara/MAF.",
    gaugeId = DashboardGaugeId.ENGINE_LOAD,
    linkedPid = ObdPid.ENGINE_LOAD,
  ),
  ECT(
    category = VitalSensorCategory.COOLING_TEMP,
    pidLabel = "PID 0105",
    title = "ECT (Engine Coolant Temp)",
    shortTitle = "ECT",
    normalRangeText = "Suhu kerja: 82 °C – 95 °C (kipas low ~95–98 °C)",
    guideNote = "Kipas menyala di ~95–98 °C lalu turun ke ~88–90 °C. Waspada overheat di atas 98 °C.",
    gaugeId = DashboardGaugeId.COOLANT,
    linkedPid = ObdPid.COOLANT,
  ),
  IAT(
    category = VitalSensorCategory.COOLING_TEMP,
    pidLabel = "PID 010F",
    title = "IAT (Intake Air Temp)",
    shortTitle = "IAT",
    normalRangeText = "Normal: 35 °C – 55 °C",
    guideNote = "Pembacaan ekstrem (-40 °C atau >90 °C) menandakan sensor IAT (menyatu di MAF) rusak.",
    gaugeId = DashboardGaugeId.IAT,
    linkedPid = ObdPid.IAT,
  ),
  CONTROL_VOLTAGE(
    category = VitalSensorCategory.ELECTRICAL,
    pidLabel = "PID 0142",
    title = "Control Module Voltage",
    shortTitle = "Voltase ECU",
    normalRangeText = "Mesin hidup: 13,8 V – 14,4 V",
    guideNote = "Jika <13,2 V saat idle dengan lampu & AC menyala, alternator (dinamo ampere) mulai lemah.",
    gaugeId = DashboardGaugeId.VOLTAGE,
    linkedPid = ObdPid.ECU_VOLTAGE,
  ),
}

val VITAL_DASHBOARD_PRESET_GAUGES: List<DashboardGaugeId> =
  VitalSensorId.entries.map { it.gaugeId }

data class VitalSensorEvaluation(
  val id: VitalSensorId,
  val value: Double?,
  val formattedValue: String,
  val sourceTag: String?,
  val status: VitalHealthStatus,
  val diagnosticHint: String,
)

object VitalSensorEvaluator {

  fun evaluateAll(
    telemetry: TelemetrySnapshot,
    useFahrenheit: Boolean,
    nowMs: Long = System.currentTimeMillis(),
  ): List<VitalSensorEvaluation> {
    val rpm = telemetry.freshValue(ObdPid.RPM, nowMs)
    val speed = telemetry.freshValue(ObdPid.SPEED, nowMs)
    val isDrivingOrRevving = (rpm != null && rpm >= 1300.0) || (speed != null && speed >= 5.0)
    val isEngineRunning = rpm == null || rpm >= 300.0

    return VitalSensorId.entries.map { id ->
      evaluateOne(id, telemetry, useFahrenheit, isDrivingOrRevving, isEngineRunning, nowMs)
    }
  }

  private fun evaluateOne(
    id: VitalSensorId,
    telemetry: TelemetrySnapshot,
    useFahrenheit: Boolean,
    isDrivingOrRevving: Boolean,
    isEngineRunning: Boolean,
    nowMs: Long,
  ): VitalSensorEvaluation {
    val (value, sourceTag) =
      when (id) {
        VitalSensorId.IGNITION_TIMING -> {
          val mode01 = telemetry.freshValue(ObdPid.IGNITION_TIMING, nowMs)
          if (mode01 != null) {
            mode01 to null
          } else {
            val extra = telemetry.extraMetrics["IGN_TIMING"]
            val parsed =
              extra?.numericValue
                ?: extra?.formattedValue?.let { Regex("[-+]?\\d+(?:\\.\\d+)?").find(it)?.value?.toDoubleOrNull() }
            parsed to (if (parsed != null) "Consult 22" else null)
          }
        }
        VitalSensorId.CONTROL_VOLTAGE -> {
          val ecuVolt = telemetry.freshValue(ObdPid.ECU_VOLTAGE, nowMs)
          if (ecuVolt != null) ecuVolt to null
          else telemetry.freshAdapterVoltage(nowMs)?.let { it to "ATRV" } ?: (null to null)
        }
        VitalSensorId.O2_B1S1 -> {
          val v = telemetry.freshValue(ObdPid.O2_B1S1, nowMs)
          val hasLambda = telemetry.extraMetrics.containsKey("O2_B1S1_LAMBDA")
          v to (if (v != null && hasLambda) "0124 WR" else null)
        }
        else -> telemetry.freshValue(id.linkedPid, nowMs) to null
      }

    if (value == null) {
      return VitalSensorEvaluation(
        id = id,
        value = null,
        formattedValue = "—",
        sourceTag = null,
        status = VitalHealthStatus.NO_DATA,
        diagnosticHint = id.guideNote,
      )
    }

    val formatted = formatValue(id, value, telemetry, useFahrenheit)
    val (status, hint) = assess(id, value, telemetry, isDrivingOrRevving, isEngineRunning)
    return VitalSensorEvaluation(
      id = id,
      value = value,
      formattedValue = formatted,
      sourceTag = sourceTag,
      status = status,
      diagnosticHint = hint,
    )
  }

  private fun formatValue(
    id: VitalSensorId,
    value: Double,
    telemetry: TelemetrySnapshot,
    useFahrenheit: Boolean,
  ): String {
    return when (id) {
      VitalSensorId.MAF -> String.format(Locale.US, "%.2f g/s", value)
      VitalSensorId.STFT, VitalSensorId.LTFT -> String.format(Locale.US, "%+.1f %%", value)
      VitalSensorId.O2_B1S1 -> {
        val lambda = telemetry.extraMetrics["O2_B1S1_LAMBDA"]?.numericValue
        if (lambda != null) {
          String.format(Locale.US, "%.2f V (%.2f λ)", value, lambda)
        } else {
          String.format(Locale.US, "%.2f V", value)
        }
      }
      VitalSensorId.IGNITION_TIMING -> String.format(Locale.US, "%.1f° BTDC", value)
      VitalSensorId.THROTTLE -> String.format(Locale.US, "%.1f %%", value)
      VitalSensorId.ENGINE_LOAD -> "${value.roundToInt()} %"
      VitalSensorId.ECT, VitalSensorId.IAT -> formatTemp(value, useFahrenheit)
      VitalSensorId.CONTROL_VOLTAGE -> String.format(Locale.US, "%.2f V", value)
    }
  }

  private fun assess(
    id: VitalSensorId,
    value: Double,
    telemetry: TelemetrySnapshot,
    isDrivingOrRevving: Boolean,
    isEngineRunning: Boolean,
  ): Pair<VitalHealthStatus, String> {
    return when (id) {
      VitalSensorId.MAF -> {
        if (isDrivingOrRevving) {
          VitalHealthStatus.INFO_LOAD to "Mesin sedang digas/melaju; pastikan angka naik halus sesuai bukaan gas."
        } else {
          when {
            value in 1.8..2.8 -> VitalHealthStatus.NORMAL to "Aliran udara idle ideal (1,8–2,8 g/s)."
            value < 1.2 -> VitalHealthStatus.CRITICAL to "Terlalu rendah saat idle — cek sensor MAF kotor atau kebocoran selang intake."
            value < 1.8 -> VitalHealthStatus.WARNING to "Sedikit rendah dari 1,8 g/s; bersihkan elemen sensor MAF bila tarikan berat."
            value <= 3.6 -> VitalHealthStatus.WARNING to "Sedikit tinggi (wajar jika AC/beban listrik aktif atau mesin masih dingin)."
            else -> VitalHealthStatus.CRITICAL to "Jauh di atas normal idle; periksa kebocoran/pembacaan MAF."
          }
        }
      }
      VitalSensorId.STFT, VitalSensorId.LTFT -> {
        val absVal = abs(value)
        when {
          absVal <= 5.0 -> VitalHealthStatus.NORMAL to "Campuran udara-bensin seimbang (-5% s/d +5%)."
          absVal <= 10.0 -> {
            if (value > 0) VitalHealthStatus.WARNING to "Mulai cenderung kurus (lean); pantau kebocoran vakum atau filter BBM."
            else VitalHealthStatus.WARNING to "Mulai cenderung kaya (rich); pantau filter udara atau injektor."
          }
          value > 10.0 -> VitalHealthStatus.CRITICAL to "Campuran terlalu kurus (lean >+10%) — cek kebocoran vakum / MAF kotor."
          else -> VitalHealthStatus.CRITICAL to "Campuran terlalu kaya (rich <-10%) — cek injektor bocor / sensor O2 / tekanan BBM."
        }
      }
      VitalSensorId.O2_B1S1 -> {
        val lambda = telemetry.extraMetrics["O2_B1S1_LAMBDA"]?.numericValue
        if (lambda != null) {
          when {
            lambda in 0.95..1.05 -> VitalHealthStatus.NORMAL to "Sensor wideband di sekitar stoikiometri (~1,00 λ)."
            lambda in 0.85..1.15 -> VitalHealthStatus.WARNING to "Rasio sedikit keluar dari 1,00 λ; normal saat akselerasi/deselerasi."
            else -> VitalHealthStatus.CRITICAL to "Rasio A/F menyimpang jauh dari ideal — periksa campuran BBM & sensor O2."
          }
        } else {
          when {
            value in 0.10..0.90 -> VitalHealthStatus.NORMAL to "Tegangan normal; idealnya berosilasi naik-turun di 0,1–0,9 V saat closed loop."
            value < 0.10 -> VitalHealthStatus.WARNING to "Sangat kurus (lean <0,10 V) atau sensor belum panas."
            else -> VitalHealthStatus.WARNING to "Sangat kaya (rich >0,90 V) atau cek konektor sensor O2."
          }
        }
      }
      VitalSensorId.IGNITION_TIMING -> {
        if (isDrivingOrRevving) {
          when {
            value in 15.0..42.0 -> VitalHealthStatus.INFO_LOAD to "Pemajuan pengapian normal saat digas (rentang umum 25°–40° BTDC)."
            value < 5.0 -> VitalHealthStatus.WARNING to "Pengapian sangat mundur saat beban; waspada knocking / BBM oktan rendah."
            else -> VitalHealthStatus.INFO_LOAD to "Sedang di luar idle; pastikan perubahan sudut halus."
          }
        } else {
          when {
            value in 8.0..15.0 -> VitalHealthStatus.NORMAL to "Timing pengapian idle ideal (8°–15° BTDC)."
            value in 5.0..18.0 -> VitalHealthStatus.WARNING to "Sedikit di luar 8°–15° BTDC; pantau kestabilannya saat idle."
            else -> VitalHealthStatus.CRITICAL to "Timing idle menyimpang jauh — cek koil, busi, atau knock sensor."
          }
        }
      }
      VitalSensorId.THROTTLE -> {
        if (isDrivingOrRevving) {
          VitalHealthStatus.INFO_LOAD to "Katup gas sedang dibuka mengikuti pedal gas."
        } else {
          when {
            value in 1.5..4.0 -> VitalHealthStatus.NORMAL to "Bukaan throttle idle bersih & ideal (1,5%–4,0%)."
            value < 1.5 -> VitalHealthStatus.WARNING to "Di bawah 1,5% — pastikan kalibrasi TPS/IAVL dan tidak ada kebocoran vakum."
            value <= 5.0 -> VitalHealthStatus.WARNING to "Sedikit tinggi (wajar bila AC ON atau masih pemanasan)."
            value <= 7.0 -> VitalHealthStatus.WARNING to "Mulai tinggi saat idle — indikasi kerak karbon di throttle body."
            else -> VitalHealthStatus.CRITICAL to "Di atas 7% saat idle — bersihkan throttle body & lakukan IAVL."
          }
        }
      }
      VitalSensorId.ENGINE_LOAD -> {
        if (isDrivingOrRevving) {
          VitalHealthStatus.INFO_LOAD to "Beban mesin meningkat sesuai akselerasi/tanjakan."
        } else {
          when {
            value in 15.0..25.0 -> VitalHealthStatus.NORMAL to "Beban mesin idle hangat ideal (15%–25%)."
            value < 15.0 -> VitalHealthStatus.WARNING to "Beban sangat rendah; cek akurasi sensor MAF/TPS."
            value <= 30.0 -> VitalHealthStatus.WARNING to "Sedikit tinggi (wajar jika AC/lampu besar menyala atau mesin dingin)."
            else -> VitalHealthStatus.CRITICAL to "Beban idle >30% — periksa hambatan mekanis, koil pincang, atau sensor MAF."
          }
        }
      }
      VitalSensorId.ECT -> {
        when {
          value in 82.0..95.0 -> VitalHealthStatus.NORMAL to "Suhu kerja optimal mesin MR18DE (82–95 °C)."
          value < 75.0 -> VitalHealthStatus.INFO_LOAD to "Mesin masih pemanasan (di bawah suhu kerja 82 °C)."
          value < 82.0 -> VitalHealthStatus.WARNING to "Mendekati suhu kerja; bila tak kunjung naik, cek thermostat."
          value <= 98.0 -> VitalHealthStatus.WARNING to "Rentang kipas radiator low ON (95–98 °C); pastikan suhu turun ke ~88–90 °C."
          else -> VitalHealthStatus.CRITICAL to "Waspada overheat (>98 °C) — segera cek kipas radiator & level coolant!"
        }
      }
      VitalSensorId.IAT -> {
        when {
          value <= -35.0 || value >= 90.0 ->
            VitalHealthStatus.CRITICAL to "Nilai ekstrem! Sensor suhu udara (menyatu di MAF) kemungkinan rusak."
          value in 35.0..55.0 -> VitalHealthStatus.NORMAL to "Suhu udara masuk normal untuk ruang mesin hangat (35–55 °C)."
          value in 15.0..65.0 -> VitalHealthStatus.WARNING to "Sedikit di luar 35–55 °C (bisa dipengaruhi cuaca luar atau panas kap mesin)."
          else -> VitalHealthStatus.WARNING to "Suhu udara masuk cukup ekstrem — pantau respons sensor IAT."
        }
      }
      VitalSensorId.CONTROL_VOLTAGE -> {
        if (!isEngineRunning) {
          when {
            value >= 12.2 -> VitalHealthStatus.INFO_LOAD to "Mesin mati (kontak ON); tegangan aki sehat >=12,2 V."
            else -> VitalHealthStatus.WARNING to "Mesin mati & tegangan aki rendah (<12,2 V)."
          }
        } else {
          when {
            value in 13.8..14.4 -> VitalHealthStatus.NORMAL to "Pengisian alternator ideal (13,8–14,4 V)."
            value < 13.2 -> VitalHealthStatus.CRITICAL to "Di bawah 13,2 V saat mesin hidup — alternator mulai lemah."
            value < 13.8 -> VitalHealthStatus.WARNING to "Pengisian agak rendah; cek kondisi aki/alternator saat AC & lampu ON."
            value <= 14.9 -> VitalHealthStatus.WARNING to "Pengisian sedikit tinggi (>14,4 V); pantau regulator alternator."
            else -> VitalHealthStatus.CRITICAL to "Overcharge (>14,9 V) — segera periksa regulator alternator!"
          }
        }
      }
    }
  }
}
