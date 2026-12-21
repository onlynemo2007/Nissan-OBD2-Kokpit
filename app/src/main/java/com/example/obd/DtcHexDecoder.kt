package com.example.obd

import kotlin.math.roundToInt

/**
 * Parses ELM327 ASCII-hex responses for Mode 01 PIDs, Mode 03/07 DTCs, Mode 04 confirmation,
 * and ATRV adapter voltage, tolerating spaces, CAN frame prefixes (e.g. `0:`, `1:`), and headers.
 */
object DtcHexDecoder {

  private val HEX_BYTE_REGEX = Regex("^[0-9A-F]{2}$")

  fun cleanErrorOrNull(raw: String): String? {
    val upper = raw.uppercase()
    return when {
      upper.contains("NO DATA") -> "NO DATA"
      upper.contains("UNABLE TO CONNECT") -> "UNABLE TO CONNECT"
      upper.contains("BUS INIT") && upper.contains("ERROR") -> "BUS INIT ERROR"
      upper.contains("CAN ERROR") -> "CAN ERROR"
      upper.contains("STOPPED") -> "STOPPED"
      upper.contains("ERROR") -> "ERROR"
      upper.contains("?") -> "?"
      else -> null
    }
  }

  /**
   * Extracts clean hex bytes from ELM327 multiline or space-stripped responses.
   */
  fun extractHexBytes(rawResponse: String): List<Int> {
    val bytes = mutableListOf<Int>()
    val lines = rawResponse.replace("\u0000", "").replace("\r", "\n").split('\n')
    for (line in lines) {
      var trimmed = line.trim().uppercase()
      if (trimmed.isEmpty() || trimmed == ">") continue
      if (cleanErrorOrNull(trimmed) != null) continue

      // Strip SEARCHING... / BUS INIT: ... OK / standalone OK prefixes that may share a line with hex
      trimmed =
        trimmed
          .replace(Regex("^SEARCHING\\.{0,3}\\s*"), "")
          .replace(Regex("^BUS INIT:.*?OK\\s*"), "")
          .replace(Regex("^OK\\s+"), "")
          .trim()
      if (trimmed.isEmpty() || trimmed == "OK") continue

      // Strip ISO-TP multi-frame prefix like "0:" or "1:"
      val colonIdx = trimmed.indexOf(':')
      if (colonIdx in 1..2) {
        trimmed = trimmed.substring(colonIdx + 1).trim()
      }

      // Parse space-separated tokens or continuous hex (tolerating 3-char unspaced CAN headers like 7E804410C1AF8)
      val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
      for (rawToken in tokens) {
        val token =
          if (rawToken.length >= 7 && rawToken.length % 2 == 1 && rawToken.startsWith("7E") && rawToken.all { it.isHexDigit() }) {
            rawToken.substring(3)
          } else {
            rawToken
          }
        if (HEX_BYTE_REGEX.matches(token)) {
          bytes.add(token.toInt(16))
        } else if (token.length >= 4 && token.length % 2 == 0 && token.all { it.isHexDigit() }) {
          var i = 0
          while (i + 1 < token.length) {
            bytes.add(token.substring(i, i + 2).toInt(16))
            i += 2
          }
        }
      }
    }
    return bytes
  }

  fun parseAdapterVoltage(raw: String): Double? {
    val match = Regex("(\\d{1,2}(?:\\.\\d{1,2})?)\\s*V?", RegexOption.IGNORE_CASE).find(raw)
    return match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.takeIf { it in 4.0..32.0 }
  }

  fun parseSupportedPids(raw: String, basePidOffset: Int): Set<Int> {
    val bytes = extractHexBytes(raw)
    val idx = findMode01Header(bytes, basePidOffset) ?: return emptySet()
    if (idx + 5 >= bytes.size) return emptySet()
    val supported = mutableSetOf<Int>()
    for (byteOffset in 0 until 4) {
      val b = bytes[idx + 2 + byteOffset]
      for (bit in 7 downTo 0) {
        if ((b ushr bit) and 1 == 1) {
          val pid = basePidOffset + (byteOffset * 8) + (7 - bit) + 1
          supported.add(pid)
        }
      }
    }
    return supported
  }

  fun parseReadiness(raw: String): ReadinessInfo? {
    val bytes = extractHexBytes(raw)
    val idx = findMode01Header(bytes, 0x01) ?: return null
    if (idx + 5 >= bytes.size) return null
    val a = bytes[idx + 2]
    val b = bytes[idx + 3]
    val c = bytes[idx + 4]
    val d = bytes[idx + 5]
    val milOn = (a and 0x80) != 0
    val dtcCount = a and 0x7F
    val compressionIgnition = (b and 0x08) != 0
    val misfireSupported = (b and 0x01) != 0
    val misfireIncomplete = (b and 0x10) != 0
    val fuelSupported = (b and 0x02) != 0
    val fuelIncomplete = (b and 0x20) != 0
    val compSupported = (b and 0x04) != 0
    val compIncomplete = (b and 0x40) != 0

    val readyCount =
      listOf(
          !misfireSupported || !misfireIncomplete,
          !fuelSupported || !fuelIncomplete,
          !compSupported || !compIncomplete,
          (c and 0xFF) and (d and 0xFF).inv() == 0,
        )
        .count { it }

    val summary =
      buildString {
        append(if (milOn) "MIL AKTIF" else "MIL MATI")
        append(" • ")
        append("$dtcCount DTC ECU")
        append(" • ")
        append(if (compressionIgnition) "Mesin Diesel" else "Mesin Bensin")
        append(" • ")
        val incomplete =
          listOfNotNull(
            if (misfireSupported && misfireIncomplete) "Misfire" else null,
            if (fuelSupported && fuelIncomplete) "BBM" else null,
            if (compSupported && compIncomplete) "Komponen" else null,
          )
        if (incomplete.isEmpty() && readyCount >= 3) {
          append("Monitor Dasar Siap")
        } else {
          append("Belum Siap: ${incomplete.joinToString(", ").ifEmpty { "Sebagian" }}")
        }
      }
    return ReadinessInfo(milOn = milOn, dtcCount = dtcCount, summary = summary)
  }

  fun parsePidValue(pid: ObdPid, raw: String): Double? {
    val bytes = extractHexBytes(raw)
    val idx = findMode01Header(bytes, pid.pidNumber) ?: return null
    val dataStart = idx + 2
    if (dataStart >= bytes.size) return null
    val a = bytes[dataStart]
    val b = bytes.getOrNull(dataStart + 1)

    return when (pid) {
      ObdPid.ENGINE_LOAD -> a * 100.0 / 255.0
      ObdPid.COOLANT -> (a - 40).toDouble()
      ObdPid.STFT, ObdPid.LTFT -> (a - 128) * 100.0 / 128.0
      ObdPid.FUEL_PRESSURE -> a * 3.0
      ObdPid.MAP -> a.toDouble()
      ObdPid.RPM -> if (b != null) ((a * 256) + b) / 4.0 else null
      ObdPid.SPEED -> a.toDouble()
      ObdPid.IAT -> (a - 40).toDouble()
      ObdPid.MAF -> if (b != null) ((a * 256) + b) / 100.0 else null
      ObdPid.THROTTLE -> a * 100.0 / 255.0
      ObdPid.O2_B1S1 -> a / 200.0
      ObdPid.IGNITION_TIMING -> (a / 2.0) - 64.0
      ObdPid.DIST_SINCE_CLEAR -> if (b != null) ((a * 256) + b).toDouble() else null
      ObdPid.ECU_VOLTAGE -> if (b != null) ((a * 256) + b) / 1000.0 else null
    }
  }

  /**
   * Decodes Mode 01 PID `0124` (Wideband O2 Bank 1 Sensor 1).
   * Returns (lambda, voltageV) or null if the response is missing or invalid.
   */
  fun parseO2Wideband24(raw: String): Pair<Double, Double>? {
    val bytes = extractHexBytes(raw)
    val idx = findMode01Header(bytes, 0x24) ?: return null
    val dataStart = idx + 2
    if (dataStart + 3 >= bytes.size) return null
    val a = bytes[dataStart]
    val b = bytes[dataStart + 1]
    val c = bytes[dataStart + 2]
    val d = bytes[dataStart + 3]
    val lambda = ((a * 256) + b) * 2.0 / 65536.0
    val voltageV = ((c * 256) + d) * 8.0 / 65536.0
    return if (lambda in 0.0..2.0 && voltageV in 0.0..8.0) lambda to voltageV else null
  }

  /**
   * Decodes Mode 03 (`43 ...`) or Mode 07 (`47 ...`) responses into standard 5-char DTC codes.
   * Supports both classic 6-byte ISO-9141 frames (`43 01 33 00 00 00 00`) and CAN responses
   * with count byte (`43 02 03 00 01 71`).
   */
  fun parseDtcs(raw: String, modeResponseByte: Int): List<String> {
    val bytes = extractHexBytes(raw)
    if (bytes.isEmpty()) return emptyList()

    val codes = linkedSetOf<String>()
    var i = 0
    while (i < bytes.size) {
      if (bytes[i] == modeResponseByte) {
        var cursor = i + 1
        // Heuristic: In CAN ISO-15765, byte after 0x43/0x47 is DTC count when remaining byte count is odd
        val remaining = bytes.size - cursor
        if (remaining >= 1 && remaining % 2 == 1) {
          val declaredCount = bytes[cursor]
          if (declaredCount * 2 <= remaining - 1) {
            cursor += 1
          }
        }
        while (cursor + 1 < bytes.size) {
          val hi = bytes[cursor]
          val lo = bytes[cursor + 1]
          cursor += 2
          if (hi == 0 && lo == 0) continue
          val decoded = decodeTwoByteDtc(hi, lo)
          if (decoded != null) codes.add(decoded)
        }
        break
      }
      i++
    }
    return codes.toList()
  }

  fun decodeTwoByteDtc(hi: Int, lo: Int): String? {
    if (hi == 0 && lo == 0) return null
    val prefixChar =
      when ((hi ushr 6) and 0x03) {
        0 -> 'P'
        1 -> 'C'
        2 -> 'B'
        else -> 'U'
      }
    val d1 = (hi ushr 4) and 0x03
    val d2 = hi and 0x0F
    val d3 = (lo ushr 4) and 0x0F
    val d4 = lo and 0x0F
    return String.format("%c%d%X%X%X", prefixChar, d1, d2, d3, d4)
  }

  fun isMode04Confirmed(raw: String): Boolean {
    val bytes = extractHexBytes(raw)
    return bytes.contains(0x44)
  }

  private fun findMode01Header(bytes: List<Int>, pidNumber: Int): Int? {
    for (i in 0 until bytes.size - 1) {
      if (bytes[i] == 0x41 && bytes[i + 1] == pidNumber) {
        return i
      }
    }
    return null
  }

  private fun Char.isHexDigit(): Boolean =
    this in '0'..'9' || this in 'A'..'F' || this in 'a'..'f'
}
