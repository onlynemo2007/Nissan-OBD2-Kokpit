package com.example.obd

import com.example.data.dtc.TranslatedDtc
import java.util.Locale

enum class NissanConsultModule(
  val headerHex: String,
  val ecuAddress: String,
  val label: String,
  val shortLabel: String,
) {
  ECM("81 10 FC", "10", "ECM — Engine Control Module (81 10 FC)", "ECM"),
  TCM("81 18 FC", "18", "TCM — Transmission Control Module (81 18 FC)", "TCM"),
  ABS("81 28 FC", "28", "ABS — Anti-lock Braking System (81 28 FC)", "ABS"),
}

data class ConsultLiveData2101(
  val rpm: Double?,
  val coolantTempC: Double?,
  val batteryVoltageV: Double?,
  val speedKmh: Double?,
  val rawHex: String,
  val timestampMs: Long = System.currentTimeMillis(),
  val iatTempC: Double? = null,
  val throttlePct: Double? = null,
  val engineLoadPct: Double? = null,
  val mafGs: Double? = null,
  val stftPct: Double? = null,
  val ltftPct: Double? = null,
  val o2B1S1V: Double? = null,
  val mapKpa: Double? = null,
  val ignitionTimingDeg: Double? = null,
  val iacvPct: Double? = null,
  val injPulseMs: Double? = null,
  val baseFuelMs: Double? = null,
  val o2B1S2V: Double? = null,
  val rawCidValues: Map<String, String> = emptyMap(),
  val discoveredCidSummary: String? = null,
  val ecuPartNumber: String? = null,
)

data class ConsultDtcItem(
  val code: String,
  val statusByteHex: String,
  val translated: TranslatedDtc,
)

data class ConsultSessionState(
  val activeModule: NissanConsultModule = NissanConsultModule.ECM,
  val sessionActive: Boolean = false,
  val isBusy: Boolean = false,
  val isLivePolling: Boolean = false,
  val liveData: ConsultLiveData2101? = null,
  val dtcList: List<ConsultDtcItem> = emptyList(),
  val lastRawHex: String = "",
  val statusMessage: String? = null,
  val iavlResultMessage: String? = null,
  val commandLog: List<String> = emptyList(),
)

data class ConsultSessionInitResult(
  val module: NissanConsultModule,
  val rawLog: List<String>,
  val summary: String,
)

data class ConsultDtcReadResult(
  val module: NissanConsultModule,
  val rawHex: String,
  val decodedCodes: List<Pair<String, String>>,
  val rawLog: List<String>,
)

data class ConsultIavlResult(
  val accepted: Boolean,
  val message: String,
  val coolantTempC: Double,
  val rawHex: String,
  val rawLog: List<String>,
)

/**
 * Parser & protocol rules for Nissan Consult-II / K-Line KWP2000 Fast Init (`ATSP5`, `ATFI`, `10 C0`).
 */
object NissanConsultKLineParser {

  const val IAVL_MIN_COOLANT_C = 70.0
  const val IAVL_MAX_COOLANT_C = 95.0

  fun isIdleLearningTempValid(coolantTempC: Double?): Boolean =
    coolantTempC != null && coolantTempC >= IAVL_MIN_COOLANT_C && coolantTempC <= IAVL_MAX_COOLANT_C

  fun isSessionStarted(raw: String): Boolean {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    for (i in 0 until bytes.size - 1) {
      if (bytes[i] == 0x50 && bytes[i + 1] == 0xC0) return true
    }
    return false
  }

  /**
   * Parses KWP2000 `21 01` (`61 01 <data...>`) response for Nissan L10 ECM:
   * - data[0..1]: Engine Speed RPM = ((D0 shl 8) or D1) * 12.5
   * - data[2]: Coolant Temperature (ECT) = D2 - 50 (°C)
   * - data[3]: Battery Voltage = D3 * 0.08 (V) [optional]
   * - data[4]: Vehicle Speed = D4 * 2 (km/h) [optional]
   */
  fun parseLiveData2101(raw: String): ConsultLiveData2101? {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    var headerIdx = -1
    for (i in 0 until bytes.size - 1) {
      if (bytes[i] == 0x61 && bytes[i + 1] == 0x01) {
        headerIdx = i
        break
      }
    }
    if (headerIdx < 0) return null
    val data = bytes.drop(headerIdx + 2)
    if (data.size < 3) return null

    val rpm = ((data[0] shl 8) or data[1]) * 12.5
    val ectC = (data[2] - 50).toDouble()
    val battV = data.getOrNull(3)?.let { it * 0.08 }
    val speedKmh = data.getOrNull(4)?.let { it * 2.0 }

    return ConsultLiveData2101(
      rpm = rpm,
      coolantTempC = ectC,
      batteryVoltageV = battV,
      speedKmh = speedKmh,
      rawHex = raw,
    )
  }

  /**
   * Extracts data bytes after positive KWP2000 Service 0x22 reply (`62 <idHi> <idLo> <data...>`).
   */
  fun parseMode22Bytes(raw: String, idHi: Int, idLo: Int): List<Int>? {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    for (i in 0 until bytes.size - 2) {
      if (bytes[i] == 0x62 && bytes[i + 1] == idHi && bytes[i + 2] == idLo) {
        val data = bytes.drop(i + 3)
        return if (data.isNotEmpty()) data else null
      }
    }
    return null
  }

  /** `22 11 01 04 01` -> `62 11 01 <A>`: Coolant Temp = A - 50 (°C). */
  fun parseMode22Coolant(raw: String, idHi: Int = 0x11, idLo: Int = 0x01): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val ect = data[0] - 50
    return if (ect in -40..160) ect.toDouble() else null
  }

  /** `22 11 02 04 01` -> `62 11 02 <A>`: Vehicle Speed = A * 2 (km/h). */
  fun parseMode22Speed(raw: String, idHi: Int = 0x11, idLo: Int = 0x02): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val speed = (data[0] * 2).toDouble()
    return if (speed in 0.0..280.0) speed else null
  }

  /** `22 11 03 04 01` -> `62 11 03 <A>`: Battery Voltage = A * 0.08 (V). */
  fun parseMode22Battery(raw: String, idHi: Int = 0x11, idLo: Int = 0x03): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val volt = data[0] * 0.08
    return if (volt in 5.0..20.0) volt else null
  }

  /** `22 11 06/07/04 04 01` -> `62 11 <lo> <A>`: Intake Air Temp = A - 50 (°C). */
  fun parseMode22Iat(raw: String, idHi: Int = 0x11, idLo: Int = 0x04): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val temp = data[0] - 50
    return if (temp in -35..120) temp.toDouble() else null
  }

  /**
   * `22 12 01 04 01` -> `62 12 01 <A> [<B>]`: Engine RPM.
   * Handles both Nissan CONSULT-II 12.5 RPM/bit (`raw * 12.5` for raw <= 650) and
   * 0.25 RPM/bit (`raw / 4.0` for raw > 650) 16-bit scaling, or single-byte 25 RPM/bit.
   */
  fun parseMode22Rpm(raw: String, idHi: Int = 0x12, idLo: Int = 0x01): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    return if (data.size >= 2) {
      val raw16 = (data[0] shl 8) or data[1]
      val rpm =
        when {
          raw16 == 0 -> 0.0
          raw16 <= 650 -> raw16 * 12.5
          else -> raw16 / 4.0
        }
      if (rpm in 0.0..9000.0) rpm else null
    } else {
      val rpm = data[0] * 25.0
      if (rpm in 0.0..6500.0) rpm else null
    }
  }

  /**
   * Ignition Timing (°BTDC) from 1-byte Nissan Consult register (`110 - A`).
   */
  fun parseMode22IgnitionTiming(raw: String, idHi: Int = 0x11, idLo: Int = 0x04): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val deg = (110 - data[0]).toDouble()
    return if (deg in -15.0..60.0) deg else null
  }

  /**
   * Throttle Position (%) from 1-byte (`A * 100 / 255`) or 2-byte Nissan TPS voltage
   * (`raw16 * 0.005` V in 5 mV/bit or `raw16 / 1000.0` V in mV, mapped from 0.45V..4.35V).
   */
  fun parseMode22Throttle(raw: String, idHi: Int = 0x11, idLo: Int = 0x0B): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    return if (data.size >= 2) {
      val raw16 = (data[0] shl 8) or data[1]
      if (raw16 == 0) {
        0.0
      } else {
        val volts = if (raw16 <= 1050) raw16 * 0.005 else raw16 / 1000.0
        if (volts in 0.1..5.2) {
          ((volts - 0.45) / 3.90 * 100.0).coerceIn(0.0, 100.0)
        } else {
          null
        }
      }
    } else {
      (data[0] * 100.0 / 255.0).coerceIn(0.0, 100.0)
    }
  }

  /**
   * Mass Air Flow (g/s) from Nissan Service 22 `MAS A/F SE` (`12 02` / `12 03`).
   * Supports 16-bit Hitachi MAF voltage (`5 mV/bit` when <= 1000, `1 mV/bit` when 1001..5000)
   * converted via Hitachi hot-wire curve, or direct `0.01 g/s` scaling when > 5000.
   */
  fun parseMode22Maf(raw: String, idHi: Int = 0x12, idLo: Int = 0x02): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    return if (data.size >= 2) {
      val raw16 = (data[0] shl 8) or data[1]
      when {
        raw16 == 0 -> 0.0
        raw16 <= 1000 -> hitachiMafVoltageToGs(raw16 * 0.005)
        raw16 <= 5000 -> hitachiMafVoltageToGs(raw16 / 1000.0)
        else -> (raw16 / 100.0).takeIf { it in 0.0..250.0 }
      }
    } else {
      hitachiMafVoltageToGs(data[0] * 0.02)
    }
  }

  private fun hitachiMafVoltageToGs(volts: Double): Double? {
    if (volts < 0.0 || volts > 5.2) return null
    if (volts <= 0.85) return 0.0
    val curve =
      listOf(
        0.85 to 0.0,
        1.05 to 1.6,
        1.25 to 2.9,
        1.50 to 4.9,
        1.80 to 8.2,
        2.10 to 12.6,
        2.50 to 20.5,
        3.00 to 33.0,
        3.50 to 49.0,
        4.00 to 69.0,
        4.50 to 94.0,
        5.00 to 125.0,
      )
    for (i in 0 until curve.size - 1) {
      val (v0, g0) = curve[i]
      val (v1, g1) = curve[i + 1]
      if (volts <= v1) {
        val t = (volts - v0) / (v1 - v0)
        return g0 + t * (g1 - g0)
      }
    }
    return 125.0
  }

  /**
   * Engine Load (%) from 1-byte Calculated Load (`A * 100 / 255`) or 2-byte Base Fuel Schedule
   * (`raw16 * 0.01` ms normalized against 12 ms full-load pulse width).
   */
  fun parseMode22EngineLoad(raw: String, idHi: Int = 0x11, idLo: Int = 0x0C): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    return if (data.size >= 2) {
      val raw16 = (data[0] shl 8) or data[1]
      if (raw16 <= 255) {
        (raw16 * 100.0 / 255.0).coerceIn(0.0, 100.0)
      } else {
        val pulseMs = raw16 * 0.01
        if (pulseMs in 0.0..25.0) (pulseMs / 12.0 * 100.0).coerceIn(0.0, 100.0) else null
      }
    } else {
      (data[0] * 100.0 / 255.0).coerceIn(0.0, 100.0)
    }
  }

  /**
   * Nissan A/F Alpha (STFT / LTFT %) centered around 100% (1 byte: `A - 100`, 2 bytes: `raw16/10 - 100`).
   */
  fun parseMode22FuelTrim(raw: String, idHi: Int = 0x11, idLo: Int = 0x09): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    return if (data.size >= 2) {
      val raw16 = (data[0] shl 8) or data[1]
      val trim = (raw16 / 10.0) - 100.0
      if (trim in -40.0..40.0) trim else null
    } else {
      val a = data[0]
      val trim =
        if (a in 50..150) (a - 100).toDouble()
        else (a - 128) * 100.0 / 128.0
      if (trim in -45.0..45.0) trim else null
    }
  }

  /**
   * Nissan Heated Oxygen Sensor B1S1 (`HO2S1`) voltage (`0.00..1.30 V`).
   */
  fun parseMode22O2(raw: String, idHi: Int = 0x11, idLo: Int = 0x08): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    return if (data.size >= 2) {
      val raw16 = (data[0] shl 8) or data[1]
      val v = if (raw16 <= 260) raw16 * 0.005 else raw16 / 1000.0
      if (v in 0.0..1.35) v else null
    } else {
      val a = data[0]
      val v = if (a <= 130) a * 0.01 else a / 200.0
      if (v in 0.0..1.35) v else null
    }
  }

  /**
   * Intake Manifold Pressure (`MAP`) in kPa (`10..255 kPa`).
   */
  fun parseMode22Map(raw: String, idHi: Int = 0x11, idLo: Int = 0x0F): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val kpa =
      if (data.size >= 2) {
        ((data[0] shl 8) or data[1]) / 10.0
      } else {
        data[0].toDouble()
      }
    return if (kpa in 10.0..255.0) kpa else null
  }

  /**
   * Nissan Idle Air Control Valve (`IACV-AAC/V`) duty/steps (`A * 0.5 %`).
   */
  fun parseMode22Iacv(raw: String, idHi: Int = 0x11, idLo: Int = 0x05): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val pct =
      if (data.size >= 2) {
        (((data[0] shl 8) or data[1]) * 0.5).takeIf { it in 0.0..100.0 } ?: (data[0] * 0.5)
      } else {
        data[0] * 0.5
      }
    return if (pct in 0.0..127.5) pct else null
  }

  /**
   * Nissan Fuel / Injector Pulse Width (`B/FUEL SCHDL` or `INJ PULSE-B1`) in ms (`raw16 * 0.01 ms`).
   */
  fun parseMode22PulseMs(raw: String, idHi: Int = 0x12, idLo: Int = 0x04): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val ms =
      if (data.size >= 2) {
        ((data[0] shl 8) or data[1]) * 0.01
      } else {
        data[0] * 0.1
      }
    return if (ms in 0.0..60.0) ms else null
  }

  /**
   * Formats raw positive `62 <hi> <lo> <data...>` payload as (hexBytes, compactValueString)
   * so undocumented Nissan CIDs can still be inspected live.
   */
  fun parseMode22RawGeneric(raw: String, idHi: Int, idLo: Int): Pair<String, String>? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val hexStr = data.joinToString(" ") { String.format(Locale.US, "%02X", it) }
    val summary =
      when (data.size) {
        1 -> "${data[0]} (0x${String.format(Locale.US, "%02X", data[0])})"
        2 -> {
          val u16 = (data[0] shl 8) or data[1]
          "$u16 (0x$hexStr)"
        }
        else -> "0x$hexStr"
      }
    return hexStr to summary
  }

  /**
   * Decodes EconTool-style Nissan 5 mV/bit (16-bit <= 1050), 1 mV/bit (16-bit 1051..5200),
   * or 20 mV/bit (8-bit) sensor voltages (TPS1, TPS2, MAF V, APP1, APP2).
   */
  fun parseMode22Voltage5mV(raw: String, idHi: Int, idLo: Int): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val v =
      if (data.size >= 2) {
        val raw16 = (data[0] shl 8) or data[1]
        if (raw16 <= 1050) raw16 * 0.005 else raw16 / 1000.0
      } else {
        data[0] * 0.02
      }
    return if (v in 0.0..5.25) v else null
  }

  /**
   * Decodes Nissan duty-cycle registers (`PURG VOL C/V`, `ALT DUTY`, `IACV` etc., `A * 0.5 %`).
   */
  fun parseMode22PercentHalf(raw: String, idHi: Int, idLo: Int): Double? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val pct =
      if (data.size >= 2) {
        val raw16 = (data[0] shl 8) or data[1]
        when {
          raw16 * 0.5 in 0.0..100.0 -> raw16 * 0.5
          raw16 * 0.1 in 0.0..100.0 -> raw16 * 0.1
          else -> (data[0] * 0.5).coerceIn(0.0, 100.0)
        }
      } else {
        (data[0] * 0.5).coerceIn(0.0, 100.0)
      }
    return if (pct in 0.0..100.0) pct else null
  }

  /**
   * Decodes Nissan `13 xx` digital switch bitmask register (`62 13 xx <b0> [<b1>]`)
   * into human-readable active bit positions + binary view (similar to EconTool switch panel).
   */
  fun parseMode22SwitchBitmask(raw: String, idHi: Int, idLo: Int): Pair<String, String>? {
    val data = parseMode22Bytes(raw, idHi, idLo) ?: return null
    val firstByte = data[0]
    val activeBits =
      (0..7).mapNotNull { bit -> if ((firstByte and (1 shl bit)) != 0) "b$bit" else null }
    val binStr = Integer.toBinaryString(firstByte).padStart(8, '0')
    val hexStr = data.joinToString(" ") { String.format(Locale.US, "%02X", it) }
    val statusText =
      if (activeBits.isEmpty()) "OFF ($binStr)"
      else "ON[${activeBits.joinToString(",")}] ($binStr)"
    return hexStr to statusText
  }

  /**
   * Decodes Nissan KWP2000 Service `0x1A <localId>` ECU Identification (`5A <localId> <ascii/hex>`),
   * filtering empty all-zero replies such as `5A 00 00`.
   */
  fun parseEcuId1A(raw: String, localId: Int? = null): String? {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    val idx = bytes.indexOf(0x5A)
    if (idx < 0 || idx + 1 >= bytes.size) return null
    val data =
      if (localId != null && bytes.getOrNull(idx + 1) == localId) bytes.drop(idx + 2)
      else bytes.drop(idx + 2)
    val trimmed = data.dropWhile { it == 0x00 || it == 0xFF }.dropLastWhile { it == 0x00 || it == 0xFF }
    if (trimmed.isEmpty()) return null
    val ascii = trimmed.map { b -> if (b in 0x20..0x7E) b.toChar() else '.' }.joinToString("")
    val alphaNumCount = ascii.count { it.isLetterOrDigit() }
    return if (alphaNumCount >= 4) {
      ascii.trim()
    } else {
      trimmed.joinToString("") { String.format(Locale.US, "%02X", it) }
    }
  }

  /**
   * Decodes SAE PID wrapped inside Service 0x22 (`62 F4 <pid> <data...>` or `62 01 <pid> <data...>`).
   */
  fun parseMode22WrappedObdPid(pid: ObdPid, raw: String, prefixHi: Int): Double? {
    val data = parseMode22Bytes(raw, prefixHi, pid.pidNumber) ?: return null
    val synthetic41 =
      buildString {
        append(String.format(Locale.US, "41 %02X", pid.pidNumber))
        for (b in data) {
          append(String.format(Locale.US, " %02X", b))
        }
      }
    return DtcHexDecoder.parsePidValue(pid, synthetic41)
  }

  /**
   * Parses KWP2000 Service 18 (`58 <count> [<hi> <lo> <status>]...`) DTC responses
   * used on Nissan ECM (81 10 FC), TCM (81 18 FC), and ABS (81 28 FC).
   */
  fun parseDtc58Response(raw: String): List<Pair<String, String>> =
    parseKwpDtcByPositiveSid(raw, positiveSid = 0x58)

  /**
   * Parses KWP2000 Service 17 (`57 <count> [<hi> <lo> [<status>]]...`) and
   * Service 13 (`53 [<count>] [<hi> <lo>]...`) DTC responses.
   */
  fun parseKwpDtcAnyResponse(raw: String): Pair<Int, List<Pair<String, String>>>? {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    if (bytes.isEmpty()) return null
    if (bytes[0] == 0x7F && bytes.size <= 4) return null
    return when {
      bytes.contains(0x58) -> 0x58 to parseKwpDtcByPositiveSid(raw, 0x58)
      bytes.contains(0x57) -> 0x57 to parseKwpDtcByPositiveSid(raw, 0x57)
      bytes.contains(0x53) -> 0x53 to parseDtc53Response(bytes)
      bytes.contains(0x59) -> 0x59 to parseDtc59Response(bytes)
      bytes.contains(0x43) -> 0x43 to DtcHexDecoder.parseDtcs(raw, 0x43).map { it to "—" }
      bytes.contains(0x47) -> 0x47 to DtcHexDecoder.parseDtcs(raw, 0x47).map { it to "Pending" }
      else -> null
    }
  }

  private fun parseDtc59Response(bytes: List<Int>): List<Pair<String, String>> {
    val idx = bytes.indexOf(0x59)
    if (idx < 0 || idx + 2 >= bytes.size) return emptyList()
    // 59 02 <statusAvailMask> [<hi> <mid> <lo> <status>] or [<hi> <lo> <status>]
    val sub = bytes[idx + 1]
    if (sub == 0x01) return emptyList()
    val payload = bytes.drop(idx + 3)
    if (payload.isEmpty()) return emptyList()
    val results = mutableListOf<Pair<String, String>>()
    if (payload.size % 4 == 0) {
      var c = 0
      while (c + 3 < payload.size) {
        val hi = payload[c]
        val mid = payload[c + 1]
        val ftb = payload[c + 2]
        val st = payload[c + 3]
        c += 4
        if (hi == 0 && mid == 0) continue
        val code = DtcHexDecoder.decodeTwoByteDtc(hi, mid) ?: continue
        results.add(code to String.format(Locale.US, "0x%02X (FTB:%02X)", st, ftb))
      }
    } else {
      var c = 0
      while (c + 2 < payload.size) {
        val hi = payload[c]
        val lo = payload[c + 1]
        val st = payload[c + 2]
        c += 3
        if (hi == 0 && lo == 0) continue
        val code = DtcHexDecoder.decodeTwoByteDtc(hi, lo) ?: continue
        results.add(code to String.format(Locale.US, "0x%02X", st))
      }
    }
    return results.distinctBy { it.first }
  }

  private fun parseKwpDtcByPositiveSid(raw: String, positiveSid: Int): List<Pair<String, String>> {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    val idx = bytes.indexOf(positiveSid)
    if (idx < 0 || idx + 1 >= bytes.size) return emptyList()

    val count = bytes[idx + 1]
    if (count == 0) return emptyList()

    val payload = bytes.drop(idx + 2)
    val results = mutableListOf<Pair<String, String>>()

    val isThreeByteFormat = payload.size >= count * 3 || (payload.size % 3 == 0 && payload.size % 2 != 0)
    if (isThreeByteFormat) {
      var cursor = 0
      while (cursor + 2 < payload.size) {
        val hi = payload[cursor]
        val lo = payload[cursor + 1]
        val status = payload[cursor + 2]
        cursor += 3
        if (hi == 0 && lo == 0) continue
        val code = DtcHexDecoder.decodeTwoByteDtc(hi, lo) ?: continue
        results.add(code to String.format(Locale.US, "0x%02X", status))
      }
    } else {
      var cursor = 0
      while (cursor + 1 < payload.size) {
        val hi = payload[cursor]
        val lo = payload[cursor + 1]
        cursor += 2
        if (hi == 0 && lo == 0) continue
        val code = DtcHexDecoder.decodeTwoByteDtc(hi, lo) ?: continue
        results.add(code to "—")
      }
    }
    return results.distinctBy { it.first }
  }

  private fun parseDtc53Response(bytes: List<Int>): List<Pair<String, String>> {
    val idx = bytes.indexOf(0x53)
    if (idx < 0 || idx + 1 >= bytes.size) return emptyList()
    var cursor = idx + 1
    val remaining = bytes.size - cursor
    if (remaining % 2 == 1 && bytes[cursor] * 2 <= remaining - 1) {
      cursor += 1
    }
    val results = mutableListOf<Pair<String, String>>()
    while (cursor + 1 < bytes.size) {
      val hi = bytes[cursor]
      val lo = bytes[cursor + 1]
      cursor += 2
      if (hi == 0 && lo == 0) continue
      val code = DtcHexDecoder.decodeTwoByteDtc(hi, lo) ?: continue
      results.add(code to "—")
    }
    return results.distinctBy { it.first }
  }

  fun isClearDtc54Confirmed(raw: String): Boolean {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    return bytes.contains(0x54)
  }

  fun parseRoutine318101Response(raw: String): Pair<Boolean, String> {
    val bytes = DtcHexDecoder.extractHexBytes(raw)
    for (i in 0 until bytes.size - 1) {
      if (bytes[i] == 0x71 && bytes[i + 1] == 0x81) {
        return true to "Idle Air Volume Learning (31 81 01) diterima ECU (Respons: $raw)."
      }
      if (bytes[i] == 0x7F && bytes[i + 1] == 0x31) {
        val nrc = bytes.getOrNull(i + 2) ?: 0
        val reason =
          when (nrc) {
            0x22 -> "Conditions Not Correct (0x22): pastikan mesin idle, beban listrik OFF, transmisi P/N, dan ECT 70–95°C."
            0x12 -> "Sub-function Not Supported (0x12)."
            0x33 -> "Security Access Denied (0x33)."
            0x78 -> "Response Pending (0x78) — tunggu ECU menyelesaikan kalibrasi."
            else -> String.format(Locale.US, "Negative Response Code 0x%02X", nrc)
          }
        return false to "ECU menolak IAVL (31 81 01): $reason [$raw]"
      }
    }
    return false to "Respons IAVL belum terkonfirmasi positif: $raw"
  }
}
