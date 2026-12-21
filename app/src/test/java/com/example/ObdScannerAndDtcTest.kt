package com.example

import com.example.data.dtc.DtcJsonRepository
import com.example.data.dtc.DtcStatus
import com.example.obd.ConnectionMode
import com.example.obd.DtcHexDecoder
import com.example.obd.ElmProtocol
import com.example.obd.NissanConsultKLineParser
import com.example.obd.NissanConsultModule
import com.example.obd.ObdPid
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdScannerAndDtcTest {

  @Test
  fun `local json dtc catalog loads and translates codes with solutions`() {
    val jsonFile =
      listOf(
          File("app/src/main/assets/dtc_catalog.json"),
          File("src/main/assets/dtc_catalog.json"),
        )
        .first { it.exists() }
    val repo = DtcJsonRepository { jsonFile.inputStream() }
    repo.loadSync()

    val entries = repo.allEntries()
    assertTrue("Catalog should contain entries", entries.size >= 40)

    val p0300 = repo.translate("p0300", DtcStatus.STORED)
    assertEquals("P0300", p0300.code)
    assertTrue(p0300.isFromLocalCatalog)
    assertTrue(p0300.description.isNotBlank())
    assertTrue(p0300.causes.isNotEmpty())
    assertTrue(p0300.solutions.isNotEmpty())

    val u1000 = repo.translate("U1000", DtcStatus.STORED)
    assertTrue(u1000.isFromLocalCatalog)
    assertTrue(u1000.description.contains("CAN Bus"))
    assertTrue(u1000.solutions.isNotEmpty())

    val fallback = repo.translate("P1999", DtcStatus.PENDING)
    assertEquals("P1999", fallback.code)
    assertFalse(fallback.isFromLocalCatalog)
    assertTrue(fallback.description.contains("SAE J2012"))
    assertTrue(fallback.solutions.isNotEmpty())
  }

  @Test
  fun `hex decoder parses pids, mode 03 and mode 07 dtcs, and atrv`() {
    assertEquals(2000.0, DtcHexDecoder.parsePidValue(ObdPid.RPM, "41 0C 1F 40") ?: -1.0, 0.1)
    assertEquals(1000.0, DtcHexDecoder.parsePidValue(ObdPid.RPM, "SEARCHING... 41 0C 0F A0") ?: -1.0, 0.1)
    assertEquals(1726.0, DtcHexDecoder.parsePidValue(ObdPid.RPM, "7E804410C1AF8") ?: -1.0, 0.1)
    assertEquals(80.0, DtcHexDecoder.parsePidValue(ObdPid.COOLANT, "BUS INIT: ...OK 41 05 78") ?: -1.0, 0.1)
    assertEquals(65.0, DtcHexDecoder.parsePidValue(ObdPid.SPEED, "410D41") ?: -1.0, 0.1)
    assertEquals(90.0, DtcHexDecoder.parsePidValue(ObdPid.COOLANT, "41 05 82") ?: -1.0, 0.1)
    assertEquals(14.1, DtcHexDecoder.parseAdapterVoltage("14.1V") ?: -1.0, 0.05)

    val canStored = DtcHexDecoder.parseDtcs("43 02 03 00 01 71", 0x43)
    assertEquals(listOf("P0300", "P0171"), canStored)

    val klinePending = DtcHexDecoder.parseDtcs("47 04 20 00 00 00 00", 0x47)
    assertEquals(listOf("P0420"), klinePending)

    assertTrue(DtcHexDecoder.isMode04Confirmed("44"))
    assertNotNull(DtcHexDecoder.parseReadiness("41 01 82 07 65 00"))
  }

  @Test
  fun `nissan consult kline kwp2000 parser handles session, 21 01, 58 dtc, 54 clear, and iavl temp gate`() {
    assertEquals("5", ElmProtocol.NISSAN_CONSULT_II.atspCode)
    assertTrue(ElmProtocol.NISSAN_CONSULT_II.label.contains("CONSULT-II"))
    assertEquals("81 10 FC", NissanConsultModule.ECM.headerHex)
    assertEquals("81 18 FC", NissanConsultModule.TCM.headerHex)
    assertEquals("81 28 FC", NissanConsultModule.ABS.headerHex)

    assertTrue(NissanConsultKLineParser.isSessionStarted("50 C0"))
    assertTrue(NissanConsultKLineParser.isSessionStarted("BUS INIT: ...OK\n50 C0"))
    assertFalse(NissanConsultKLineParser.isSessionStarted("7F 10 12"))

    // 61 01: RPM = ((0x00 << 8) | 0x40) * 12.5 = 64 * 12.5 = 800 RPM; ECT = 0x87 (135) - 50 = 85°C
    val live = NissanConsultKLineParser.parseLiveData2101("61 01 00 40 87 AF 14")
    assertNotNull(live)
    assertEquals(800.0, live!!.rpm!!, 0.1)
    assertEquals(85.0, live.coolantTempC!!, 0.1)
    assertEquals(14.0, live.batteryVoltageV!!, 0.1)
    assertEquals(40.0, live.speedKmh!!, 0.1)

    // KWP2000 58 DTC parsing for ECM, TCM, ABS
    val ecmDtcs = NissanConsultKLineParser.parseDtc58Response("58 02 05 07 60 03 40 20")
    assertEquals(listOf("P0507" to "0x60", "P0340" to "0x20"), ecmDtcs)

    val tcmDtcs = NissanConsultKLineParser.parseDtc58Response("58 01 07 25 60")
    assertEquals(listOf("P0725" to "0x60"), tcmDtcs)

    val absDtcs = NissanConsultKLineParser.parseDtc58Response("58 01 40 35 60")
    assertEquals(listOf("C0035" to "0x60"), absDtcs)

    assertTrue(NissanConsultKLineParser.isClearDtc54Confirmed("54 FF 00"))
    assertFalse(NissanConsultKLineParser.isClearDtc54Confirmed("7F 14 22"))

    // IAVL temperature gate: strictly 70.0..95.0 C
    assertFalse(NissanConsultKLineParser.isIdleLearningTempValid(null))
    assertFalse(NissanConsultKLineParser.isIdleLearningTempValid(69.9))
    assertTrue(NissanConsultKLineParser.isIdleLearningTempValid(70.0))
    assertTrue(NissanConsultKLineParser.isIdleLearningTempValid(85.0))
    assertTrue(NissanConsultKLineParser.isIdleLearningTempValid(95.0))
    assertFalse(NissanConsultKLineParser.isIdleLearningTempValid(95.1))

    val okIavl = NissanConsultKLineParser.parseRoutine318101Response("71 81 01 02")
    assertTrue(okIavl.first)
    val failIavl = NissanConsultKLineParser.parseRoutine318101Response("7F 31 22")
    assertFalse(failIavl.first)
    assertTrue(failIavl.second.contains("0x22"))
  }

  @Test
  fun `kwp2000 81 10 fc bus init ok and negative 7F responses are classified cleanly`() {
    assertFalse(NissanConsultKLineParser.isSessionStarted("7F 10 11"))
    assertEquals(null, NissanConsultKLineParser.parseLiveData2101("7F 21 12"))
    val pids = DtcHexDecoder.parseSupportedPids("BUS INIT: OK\n41 00 BE 3F A8 13", 0x00)
    assertTrue(pids.contains(0x05))
    assertTrue(pids.contains(0x0C))
    assertTrue(pids.contains(0x0D))
  }

  @Test
  fun `nissan service 22 parsers and kwp dtc fallback handle real livina ecu responses`() {
    // Mode DEMO has been completely removed
    assertEquals(listOf(ConnectionMode.BLUETOOTH, ConnectionMode.WIFI), ConnectionMode.entries)

    // Real user log: > 22 11 01 04 01 -> 62 11 01 8D (0x8D = 141 => 141 - 50 = 91 C)
    assertEquals(91.0, NissanConsultKLineParser.parseMode22Coolant("62 11 01 8D") ?: -1.0, 0.01)
    assertEquals(null, NissanConsultKLineParser.parseMode22Coolant("7F 22 12"))

    // Speed (0x1E = 30 => 60 km/h), Battery (0xAF = 175 => 14.0 V), IAT (0x55 = 85 => 35 C)
    assertEquals(60.0, NissanConsultKLineParser.parseMode22Speed("62 11 02 1E") ?: -1.0, 0.01)
    assertEquals(14.0, NissanConsultKLineParser.parseMode22Battery("62 11 03 AF") ?: -1.0, 0.01)
    assertEquals(35.0, NissanConsultKLineParser.parseMode22Iat("62 11 04 55") ?: -1.0, 0.01)

    // RPM 16-bit CONSULT scaling (<= 650 => *12.5) and high-res scaling (> 650 => /4)
    assertEquals(800.0, NissanConsultKLineParser.parseMode22Rpm("62 12 01 00 40") ?: -1.0, 0.1)
    assertEquals(800.0, NissanConsultKLineParser.parseMode22Rpm("62 12 01 0C 80") ?: -1.0, 0.1)

    // Extended Nissan CONSULT-II Service 0x22 sensors
    assertEquals(33.0, NissanConsultKLineParser.parseMode22Iat("62 11 06 53", 0x11, 0x06) ?: -1.0, 0.1)
    assertEquals(15.0, NissanConsultKLineParser.parseMode22IgnitionTiming("62 11 04 5F", 0x11, 0x04) ?: -1.0, 0.1)
    // Throttle 1-byte (0x33 = 51 => 20%) and 2-byte TPS voltage (0x0064 = 100 * 5mV = 0.50V => ~1.3%, 0x00FA = 250 * 5mV = 1.25V => ~20.5%)
    assertEquals(20.0, NissanConsultKLineParser.parseMode22Throttle("62 11 0B 33", 0x11, 0x0B) ?: -1.0, 0.5)
    assertEquals(1.3, NissanConsultKLineParser.parseMode22Throttle("62 12 05 00 64", 0x12, 0x05) ?: -1.0, 0.5)
    assertEquals(20.5, NissanConsultKLineParser.parseMode22Throttle("62 12 05 00 FA", 0x12, 0x05) ?: -1.0, 0.5)
    // MAF 16-bit Hitachi 5mV/bit (0x00FA = 250 => 1.25V => 2.9 g/s)
    assertEquals(2.9, NissanConsultKLineParser.parseMode22Maf("62 12 02 00 FA", 0x12, 0x02) ?: -1.0, 0.2)
    // Engine Load 1-byte (0x40 = 64 => 25.1%)
    assertEquals(25.1, NissanConsultKLineParser.parseMode22EngineLoad("62 11 0C 40", 0x11, 0x0C) ?: -1.0, 0.2)
    // STFT & LTFT (A/F Alpha centered at 100%)
    assertEquals(-4.0, NissanConsultKLineParser.parseMode22FuelTrim("62 11 09 60", 0x11, 0x09) ?: -99.0, 0.1)
    assertEquals(3.0, NissanConsultKLineParser.parseMode22FuelTrim("62 11 0A 67", 0x11, 0x0A) ?: -99.0, 0.1)
    // O2 B1S1 (10mV/bit: 0x4B = 75 => 0.75 V) & MAP (0x24 = 36 kPa)
    assertEquals(0.75, NissanConsultKLineParser.parseMode22O2("62 11 08 4B", 0x11, 0x08) ?: -1.0, 0.01)
    assertEquals(36.0, NissanConsultKLineParser.parseMode22Map("62 11 0F 24", 0x11, 0x0F) ?: -1.0, 0.1)
    // SAE PID wrapped inside Service 0x22 F4xx
    assertEquals(25.1, NissanConsultKLineParser.parseMode22WrappedObdPid(ObdPid.ENGINE_LOAD, "62 F4 04 40", 0xF4) ?: -1.0, 0.2)
    assertEquals(null, NissanConsultKLineParser.parseMode22Maf("7F 22 12", 0x12, 0x02))

    // IACV, Fuel/Injector Pulse, and Raw Generic CID
    assertEquals(20.0, NissanConsultKLineParser.parseMode22Iacv("62 11 05 28", 0x11, 0x05) ?: -1.0, 0.1)
    assertEquals(2.45, NissanConsultKLineParser.parseMode22PulseMs("62 12 04 00 F5", 0x12, 0x04) ?: -1.0, 0.01)
    assertEquals("00 F5" to "245 (0x00 F5)", NissanConsultKLineParser.parseMode22RawGeneric("62 12 04 00 F5", 0x12, 0x04))

    // KWP2000 DTC responses across 0x58, 0x57, 0x53, 0x59, and 0x43
    assertEquals(0x58 to emptyList<Pair<String, String>>(), NissanConsultKLineParser.parseKwpDtcAnyResponse("58 00"))
    assertEquals(0x58 to listOf("P0507" to "0x60"), NissanConsultKLineParser.parseKwpDtcAnyResponse("58 01 05 07 60"))
    assertEquals(0x57 to listOf("P0725" to "0x60"), NissanConsultKLineParser.parseKwpDtcAnyResponse("57 01 07 25 60"))
    assertEquals(0x53 to listOf("P0340" to "—"), NissanConsultKLineParser.parseKwpDtcAnyResponse("53 03 40 00 00"))
    assertEquals(0x59 to emptyList<Pair<String, String>>(), NissanConsultKLineParser.parseKwpDtcAnyResponse("59 02 FF"))
    assertEquals(0x59 to listOf("P0300" to "0x2F"), NissanConsultKLineParser.parseKwpDtcAnyResponse("59 02 FF 03 00 2F"))
    assertEquals(0x43 to listOf("P0171" to "—"), NissanConsultKLineParser.parseKwpDtcAnyResponse("43 01 71 00 00"))
    assertEquals(0x47 to listOf("P0103" to "Pending"), NissanConsultKLineParser.parseKwpDtcAnyResponse("47 01 03 00 00"))
    assertEquals(null, NissanConsultKLineParser.parseKwpDtcAnyResponse("7F 18 11"))
    assertEquals(null, NissanConsultKLineParser.parseKwpDtcAnyResponse("7F 03 11"))
    assertEquals(null, NissanConsultKLineParser.parseKwpDtcAnyResponse("7F 19 11"))

    // Dashboard gauge customization defaults and catalog
    assertTrue(com.example.data.local.DashboardGaugeId.entries.size >= 20)
    assertEquals(
      listOf(com.example.data.local.DashboardGaugeId.RPM, com.example.data.local.DashboardGaugeId.SPEED),
      com.example.data.local.AppPreferences().dashboardGauges,
    )

    // EconTool Nissan extended parsers: 5mV voltages, half-percent duties, 13xx bitmask switches, 1A ECU ID
    assertEquals(1.25, NissanConsultKLineParser.parseMode22Voltage5mV("62 12 05 00 FA", 0x12, 0x05) ?: -1.0, 0.01)
    assertEquals(0.48, NissanConsultKLineParser.parseMode22Voltage5mV("62 12 07 18", 0x12, 0x07) ?: -1.0, 0.01)
    assertEquals(32.5, NissanConsultKLineParser.parseMode22PercentHalf("62 11 0D 41", 0x11, 0x0D) ?: -1.0, 0.1)
    assertEquals(
      "2A" to "ON[b1,b3,b5] (00101010)",
      NissanConsultKLineParser.parseMode22SwitchBitmask("62 13 01 2A", 0x13, 0x01),
    )
    assertEquals(
      "00" to "OFF (00000000)",
      NissanConsultKLineParser.parseMode22SwitchBitmask("62 13 02 00", 0x13, 0x02),
    )
    assertEquals(null, NissanConsultKLineParser.parseEcuId1A("5A 80 00 00", 0x80))
    assertEquals(
      "23710-ED000",
      NissanConsultKLineParser.parseEcuId1A("5A 81 32 33 37 31 30 2D 45 44 30 30 30", 0x81),
    )
  }

  @Test
  fun `vital 10 sensors across 4 categories decode 010E, 0124 and evaluate MR18DE thresholds`() {
    // Mode 01 PID 010E Ignition Timing Advance: 0x96 = 150 -> (150 / 2) - 64 = 11.0 deg BTDC
    assertEquals(11.0, DtcHexDecoder.parsePidValue(ObdPid.IGNITION_TIMING, "41 0E 96") ?: -99.0, 0.05)

    // Mode 01 PID 0124 Wideband O2 B1S1: lambda=1.0 (0x8000), voltage=2.5V (0x5000)
    val wb = DtcHexDecoder.parseO2Wideband24("41 24 80 00 50 00")
    assertNotNull(wb)
    assertEquals(1.0, wb!!.first, 0.01)
    assertEquals(2.5, wb.second, 0.01)

    // Exactly 10 vital sensors grouped into 4 categories
    assertEquals(4, com.example.obd.VitalSensorCategory.entries.size)
    assertEquals(10, com.example.obd.VitalSensorId.entries.size)
    assertEquals(10, com.example.obd.VITAL_DASHBOARD_PRESET_GAUGES.size)

    val now = 100_000L
    val idleHealthy =
      com.example.obd.TelemetrySnapshot(
        samples =
          mapOf(
            ObdPid.RPM to com.example.obd.PidSample(750.0, now),
            ObdPid.SPEED to com.example.obd.PidSample(0.0, now),
            ObdPid.MAF to com.example.obd.PidSample(2.2, now),
            ObdPid.STFT to com.example.obd.PidSample(1.5, now),
            ObdPid.LTFT to com.example.obd.PidSample(-2.0, now),
            ObdPid.O2_B1S1 to com.example.obd.PidSample(0.45, now),
            ObdPid.IGNITION_TIMING to com.example.obd.PidSample(11.0, now),
            ObdPid.THROTTLE to com.example.obd.PidSample(2.5, now),
            ObdPid.ENGINE_LOAD to com.example.obd.PidSample(20.0, now),
            ObdPid.COOLANT to com.example.obd.PidSample(88.0, now),
            ObdPid.IAT to com.example.obd.PidSample(42.0, now),
            ObdPid.ECU_VOLTAGE to com.example.obd.PidSample(14.1, now),
          ),
      )
    val evalHealthy = com.example.obd.VitalSensorEvaluator.evaluateAll(idleHealthy, false, now)
    assertTrue(evalHealthy.all { it.status == com.example.obd.VitalHealthStatus.NORMAL })

    val faultSnap =
      com.example.obd.TelemetrySnapshot(
        samples =
          mapOf(
            ObdPid.RPM to com.example.obd.PidSample(750.0, now),
            ObdPid.STFT to com.example.obd.PidSample(14.5, now),
            ObdPid.THROTTLE to com.example.obd.PidSample(8.2, now),
            ObdPid.COOLANT to com.example.obd.PidSample(101.0, now),
            ObdPid.IAT to com.example.obd.PidSample(-40.0, now),
            ObdPid.ECU_VOLTAGE to com.example.obd.PidSample(12.7, now),
          ),
      )
    val faultById = com.example.obd.VitalSensorEvaluator.evaluateAll(faultSnap, false, now).associateBy { it.id }
    assertEquals(com.example.obd.VitalHealthStatus.CRITICAL, faultById[com.example.obd.VitalSensorId.STFT]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.CRITICAL, faultById[com.example.obd.VitalSensorId.THROTTLE]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.CRITICAL, faultById[com.example.obd.VitalSensorId.ECT]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.CRITICAL, faultById[com.example.obd.VitalSensorId.IAT]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.CRITICAL, faultById[com.example.obd.VitalSensorId.CONTROL_VOLTAGE]?.status)

    // Revving/driving switches MAF/TPS/Load/Timing to INFO_LOAD rather than false CRITICAL
    val drivingSnap =
      com.example.obd.TelemetrySnapshot(
        samples =
          mapOf(
            ObdPid.RPM to com.example.obd.PidSample(2800.0, now),
            ObdPid.SPEED to com.example.obd.PidSample(60.0, now),
            ObdPid.MAF to com.example.obd.PidSample(14.0, now),
            ObdPid.IGNITION_TIMING to com.example.obd.PidSample(32.0, now),
            ObdPid.THROTTLE to com.example.obd.PidSample(22.0, now),
            ObdPid.ENGINE_LOAD to com.example.obd.PidSample(55.0, now),
          ),
      )
    val drivingById = com.example.obd.VitalSensorEvaluator.evaluateAll(drivingSnap, false, now).associateBy { it.id }
    assertEquals(com.example.obd.VitalHealthStatus.INFO_LOAD, drivingById[com.example.obd.VitalSensorId.MAF]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.INFO_LOAD, drivingById[com.example.obd.VitalSensorId.IGNITION_TIMING]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.INFO_LOAD, drivingById[com.example.obd.VitalSensorId.THROTTLE]?.status)
    assertEquals(com.example.obd.VitalHealthStatus.INFO_LOAD, drivingById[com.example.obd.VitalSensorId.ENGINE_LOAD]?.status)
  }
}
