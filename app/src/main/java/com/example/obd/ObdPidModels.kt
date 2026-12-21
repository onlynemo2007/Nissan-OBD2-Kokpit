package com.example.obd

import kotlin.math.roundToInt

enum class ConnectionMode(val label: String) {
  BLUETOOTH("Bluetooth Classic SPP"),
  WIFI("Wi-Fi TCP"),
}

enum class ConnectionStatus(val label: String) {
  DISCONNECTED("Terputus"),
  CONNECTING("Menghubungkan..."),
  ADAPTER_READY("Adaptor Siap (Menunggu ECU)"),
  ECU_CONNECTED("ECU Terhubung"),
  ERROR("Gagal Terhubung"),
}

enum class ElmProtocol(val atspCode: String, val label: String) {
  AUTO("0", "Otomatis (ATSP 0)"),
  NISSAN_CONSULT_II("5", "Nissan CONSULT-II (ATSP 5 • 81 10 FC)"),
  ISO_9141_2("3", "ISO 9141-2 (ATSP 3)"),
  KWP_SLOW("4", "KWP2000 5-baud (ATSP 4)"),
  KWP_FAST("5", "KWP2000 Fast (ATSP 5)"),
  CAN_11_500("6", "CAN 11-bit / 500 kbps (ATSP 6)"),
  CAN_29_500("7", "CAN 29-bit / 500 kbps (ATSP 7)"),
}

enum class ObdPid(
  val pidHex: String,
  val pidNumber: Int,
  val label: String,
  val shortLabel: String,
  val baseUnit: String,
  val minGraph: Double,
  val maxGraph: Double,
) {
  RPM("010C", 0x0C, "Putaran Mesin (RPM)", "RPM", "rpm", 0.0, 8000.0),
  SPEED("010D", 0x0D, "Kecepatan Kendaraan", "Kecepatan", "km/jam", 0.0, 220.0),
  COOLANT("0105", 0x05, "Suhu Coolant", "Coolant", "°C", -10.0, 130.0),
  IAT("010F", 0x0F, "Suhu Udara Masuk (IAT)", "IAT", "°C", -10.0, 90.0),
  ENGINE_LOAD("0104", 0x04, "Beban Mesin", "Beban", "%", 0.0, 100.0),
  THROTTLE("0111", 0x11, "Posisi Throttle", "Throttle", "%", 0.0, 100.0),
  MAP("010B", 0x0B, "Tekanan Intake (MAP)", "MAP", "kPa", 0.0, 255.0),
  STFT("0106", 0x06, "Short Term Fuel Trim (STFT)", "STFT", "%", -25.0, 25.0),
  LTFT("0107", 0x07, "Long Term Fuel Trim (LTFT)", "LTFT", "%", -25.0, 25.0),
  MAF("0110", 0x10, "Mass Air Flow (MAF)", "MAF", "g/s", 0.0, 150.0),
  O2_B1S1("0114", 0x14, "Sensor O2 B1S1", "O2 B1S1", "V", 0.0, 1.275),
  IGNITION_TIMING("010E", 0x0E, "Ignition Timing Advance", "Timing", "°BTDC", -64.0, 63.5),
  FUEL_PRESSURE("010A", 0x0A, "Tekanan Bahan Bakar", "Tek. BBM", "kPa", 0.0, 765.0),
  ECU_VOLTAGE("0142", 0x42, "Tegangan Modul ECU", "Volt ECU", "V", 8.0, 16.5),
  DIST_SINCE_CLEAR("0131", 0x31, "Jarak Sejak Reset DTC", "Jarak Reset", "km", 0.0, 65535.0),
}

data class PidSample(
  val value: Double,
  val timestampMs: Long,
)

data class ConsultExtraSensor(
  val key: String,
  val cidHex: String,
  val label: String,
  val formattedValue: String,
  val rawHex: String,
  val numericValue: Double? = null,
)

data class TelemetrySnapshot(
  val samples: Map<ObdPid, PidSample> = emptyMap(),
  val adapterVoltage: PidSample? = null,
  val supportedPids: Set<Int> = emptySet(),
  val milOn: Boolean? = null,
  val ecuDtcCount: Int? = null,
  val readinessSummary: String = "—",
  val adapterInfo: String = "—",
  val protocolDesc: String = "—",
  val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
  val lastError: String? = null,
  val extraMetrics: Map<String, ConsultExtraSensor> = emptyMap(),
  val service22Summary: String? = null,
  val ecuPartNumber: String? = null,
  val pollRateHz: Double? = null,
) {
  companion object {
    const val STALE_MS = 30_000L
  }

  fun freshValue(pid: ObdPid, nowMs: Long = System.currentTimeMillis()): Double? {
    val sample = samples[pid] ?: return null
    return if (nowMs - sample.timestampMs <= STALE_MS) sample.value else null
  }

  fun freshAdapterVoltage(nowMs: Long = System.currentTimeMillis()): Double? {
    val sample = adapterVoltage ?: return null
    return if (nowMs - sample.timestampMs <= STALE_MS) sample.value else null
  }

  fun isFresh(pid: ObdPid, nowMs: Long = System.currentTimeMillis()): Boolean =
    freshValue(pid, nowMs) != null
}

data class MultiSensorSeriesPoint(
  val timestampMs: Long,
  val values: Map<ObdPid, Double>,
)

data class BatterySample(
  val timestampMs: Long,
  val voltage: Double,
  val marker: String? = null,
)

data class BlackboxFrame(
  val timestampMs: Long,
  val rpm: Double?,
  val speedKmh: Double?,
  val coolantC: Double?,
  val throttlePct: Double?,
  val loadPct: Double?,
  val voltageV: Double?,
  val stftPct: Double?,
  val mafGs: Double?,
)

data class ReadinessInfo(
  val milOn: Boolean,
  val dtcCount: Int,
  val summary: String,
)

fun formatSpeed(kmh: Double?, useMph: Boolean): String {
  if (kmh == null) return "—"
  return if (useMph) "${(kmh * 0.621371).roundToInt()}" else "${kmh.roundToInt()}"
}

fun formatTemp(celsius: Double?, useFahrenheit: Boolean): String {
  if (celsius == null) return "—"
  return if (useFahrenheit) {
    "${(celsius * 9.0 / 5.0 + 32.0).roundToInt()} °F"
  } else {
    "${celsius.roundToInt()} °C"
  }
}

fun formatFuelEconomy(kmPerLiter: Double?, useLPer100Km: Boolean): String {
  if (kmPerLiter == null || kmPerLiter <= 0.05) return "—"
  return if (useLPer100Km) {
    val l100 = (100.0 / kmPerLiter).coerceIn(0.1, 99.9)
    String.format(java.util.Locale.US, "%.1f L/100km", l100)
  } else {
    String.format(java.util.Locale.US, "%.1f km/L", kmPerLiter)
  }
}
