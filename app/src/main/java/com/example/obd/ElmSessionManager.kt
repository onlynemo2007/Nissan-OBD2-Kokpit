package com.example.obd

import android.content.Context
import com.example.data.local.DashboardGaugeId
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ConnectionConfig(
  val mode: ConnectionMode = ConnectionMode.BLUETOOTH,
  val btDeviceName: String = "",
  val btDeviceAddress: String = "",
  val wifiHost: String = "192.168.0.10",
  val wifiPort: Int = 35000,
  val protocol: ElmProtocol = ElmProtocol.AUTO,
  val timeoutMs: Long = 1500L,
  val autoReconnect: Boolean = true,
)

data class DtcScanResult(
  val storedCodes: List<String>,
  val pendingCodes: List<String>,
  val readiness: ReadinessInfo?,
  val distanceSinceClearKm: Double?,
  val rawResponse: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class LivinaTestResult(
  val success: Boolean,
  val recommendedProtocol: ElmProtocol?,
  val reportText: String,
)

class ElmSessionManager(
  private val context: Context,
  private val scope: CoroutineScope,
) {
  private val commandMutex = Mutex()
  private val lifecycleMutex = Mutex()
  private var activeTransport: ElmTransport? = null

  private var pollingJob: Job? = null
  private var reconnectJob: Job? = null
  private var isForegrounded: Boolean = true
  private var currentConfig: ConnectionConfig = ConnectionConfig()
  private enum class ConsultPollFlavor {
    NONE,
    CONSULT_2101,
    CONSULT_MODE22,
    KWP_8110FC_MODE01,
  }

  private data class Mode22Register(
    val cmd: String,
    val idHi: Int,
    val idLo: Int,
    val kind: String,
    val obdPid: ObdPid? = null,
    val isPrimary: Boolean = true,
  )

  private var isConsultSessionActive: Boolean = false
  private var currentConsultModule: NissanConsultModule = NissanConsultModule.ECM
  private var consultPollFlavor: ConsultPollFlavor = ConsultPollFlavor.NONE
  private val isUsingConsultPolling: Boolean
    get() =
      consultPollFlavor == ConsultPollFlavor.CONSULT_2101 ||
        consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22
  private var activeMode22Regs: List<Mode22Register> = emptyList()
  private var activeMode22DiscoveredSummary: String? = null
  private var activeEcuPartNumber: String? = null
  private val activeExtraMetrics: MutableMap<String, ConsultExtraSensor> = linkedMapOf()
  private var autoConsultFallbackAttempted: Boolean = false
  private var activeConsultStrategyLabel: String = "Nissan CONSULT-II (ATSP5 • 81 10 FC)"
  private var secondaryRegCursor: Int = 0
  private var secondaryPidCursor: Int = 0
  private var smoothedPollRateHz: Double? = null
  @Volatile
  private var priorityDashboardGauges: List<DashboardGaugeId> =
    listOf(DashboardGaugeId.RPM, DashboardGaugeId.SPEED)

  fun updatePriorityDashboardGauges(gauges: List<DashboardGaugeId>) {
    priorityDashboardGauges = gauges.ifEmpty { listOf(DashboardGaugeId.RPM, DashboardGaugeId.SPEED) }
  }

  private fun activeMode22SupportedPids(): Set<Int> =
    activeMode22Regs.mapNotNull { it.obdPid?.pidNumber }.toSet()

  private val _telemetry = MutableStateFlow(TelemetrySnapshot())
  val telemetry: StateFlow<TelemetrySnapshot> = _telemetry.asStateFlow()

  private val _terminalLogs = MutableStateFlow<List<String>>(emptyList())
  val terminalLogs: StateFlow<List<String>> = _terminalLogs.asStateFlow()

  private val _compatibilityReport = MutableStateFlow<String?>(null)
  val compatibilityReport: StateFlow<String?> = _compatibilityReport.asStateFlow()

  fun setInitialConfig(config: ConnectionConfig) {
    currentConfig = config
  }

  private fun hasConfiguredEndpoint(config: ConnectionConfig): Boolean =
    when (config.mode) {
      ConnectionMode.BLUETOOTH -> config.btDeviceAddress.isNotBlank()
      ConnectionMode.WIFI -> config.wifiHost.isNotBlank()
    }

  fun updateConfig(config: ConnectionConfig) {
    if (config == currentConfig) return
    val modeChanged = config.mode != currentConfig.mode
    val endpointChanged =
      config.btDeviceAddress != currentConfig.btDeviceAddress ||
        config.wifiHost != currentConfig.wifiHost ||
        config.wifiPort != currentConfig.wifiPort
    val protocolChanged = config.protocol != currentConfig.protocol
    currentConfig = config
    if ((modeChanged || endpointChanged) && activeTransport?.isConnected() == true) {
      scope.launch { disconnect(reason = "Target koneksi diperbarui. Tekan Hubungkan Adaptor.") }
    } else if (protocolChanged && activeTransport?.isConnected() == true) {
      scope.launch { connectWithConfig(config) }
    }
  }

  fun onForegroundChanged(foreground: Boolean) {
    isForegrounded = foreground
    if (!foreground) {
      reconnectJob?.cancel()
      pollingJob?.cancel()
      if (activeTransport != null) {
        scope.launch {
          disconnect(reason = "Aplikasi di latar belakang; koneksi fisik diputus untuk keselamatan.")
        }
      }
    } else if (
      currentConfig.autoReconnect &&
        hasConfiguredEndpoint(currentConfig) &&
        activeTransport?.isConnected() != true &&
        _telemetry.value.connectionStatus != ConnectionStatus.CONNECTING
    ) {
      scheduleAutoReconnect()
    }
  }

  private fun sameEndpoint(a: ConnectionConfig, b: ConnectionConfig): Boolean {
    if (a.mode != b.mode) return false
    return when (a.mode) {
      ConnectionMode.BLUETOOTH -> a.btDeviceAddress.equals(b.btDeviceAddress, ignoreCase = true)
      ConnectionMode.WIFI -> a.wifiHost.trim() == b.wifiHost.trim() && a.wifiPort == b.wifiPort
    }
  }

  suspend fun connectWithConfig(config: ConnectionConfig = currentConfig) {
    lifecycleMutex.withLock {
      val previousConfig = currentConfig
      currentConfig = config
      reconnectJob?.cancel()
      pollingJob?.cancel()
      isConsultSessionActive = false
      autoConsultFallbackAttempted = false
      activeMode22Regs = emptyList()
      activeMode22DiscoveredSummary = null
      activeEcuPartNumber = null
      activeExtraMetrics.clear()
      secondaryRegCursor = 0
      secondaryPidCursor = 0
      smoothedPollRateHz = null
      consultPollFlavor =
        if (config.protocol == ElmProtocol.NISSAN_CONSULT_II) ConsultPollFlavor.CONSULT_2101
        else ConsultPollFlavor.NONE

      val existingTransport = activeTransport
      val canReuseTransport =
        existingTransport != null && existingTransport.isConnected() && sameEndpoint(previousConfig, config)

      val transport: ElmTransport =
        if (canReuseTransport) {
          existingTransport
        } else {
          when (config.mode) {
            ConnectionMode.BLUETOOTH -> {
              if (config.btDeviceAddress.isBlank()) {
                _telemetry.update {
                  it.copy(
                    connectionStatus = ConnectionStatus.DISCONNECTED,
                    lastError = "Pilih perangkat Bluetooth ELM327 atau Wi-Fi di Pengaturan Koneksi.",
                  )
                }
                return
              }
              BluetoothSppTransport(context, config.btDeviceAddress, config.timeoutMs.coerceAtLeast(3500L))
            }
            ConnectionMode.WIFI -> WifiTcpTransport(config.wifiHost, config.wifiPort, config.timeoutMs.toInt().coerceAtLeast(3000))
          }
        }

      _telemetry.update {
        it.copy(
          connectionStatus = ConnectionStatus.CONNECTING,
          lastError = null,
        )
      }

      try {
        commandMutex.withLock {
          if (!canReuseTransport) {
            if (existingTransport != null) {
              try {
                existingTransport.disconnect()
              } catch (e: Exception) {
                if (e is CancellationException) throw e
              }
              activeTransport = null
              delay(400L)
            }
            transport.connect()
            activeTransport = transport
          }
          initializeAdapter(transport, config)
        }
        startPollingLoop()
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        activeTransport = null
        _telemetry.update {
          it.copy(
            connectionStatus = ConnectionStatus.ERROR,
            lastError = e.message ?: "Gagal menyambung ke adaptor OBD-II.",
          )
        }
        if (isForegrounded && config.autoReconnect && hasConfiguredEndpoint(config)) {
          scheduleAutoReconnect()
        }
      }
    }
  }

  suspend fun disconnect(reason: String? = null) {
    lifecycleMutex.withLock {
      reconnectJob?.cancel()
      pollingJob?.cancel()
      isConsultSessionActive = false
      consultPollFlavor = ConsultPollFlavor.NONE
      activeMode22Regs = emptyList()
      activeMode22DiscoveredSummary = null
      activeEcuPartNumber = null
      activeExtraMetrics.clear()
      secondaryRegCursor = 0
      secondaryPidCursor = 0
      smoothedPollRateHz = null
      autoConsultFallbackAttempted = false
      commandMutex.withLock {
        try {
          activeTransport?.disconnect()
        } catch (e: Exception) {
          if (e is CancellationException) throw e
        }
        activeTransport = null
      }
      _telemetry.update {
        it.copy(
          connectionStatus = ConnectionStatus.DISCONNECTED,
          lastError = reason,
        )
      }
    }
  }

  private suspend fun initializeAdapter(transport: ElmTransport, config: ConnectionConfig) {
    val resetTimeout = config.timeoutMs.coerceAtLeast(3500L)
    val cmdTimeout = config.timeoutMs.coerceAtLeast(2200L)
    val atz = runRawLocked(transport, "ATZ", resetTimeout)
    delay(550L)
    runRawLocked(transport, "ATE0", cmdTimeout)
    delay(60L)
    runRawLocked(transport, "ATE0", cmdTimeout)
    runRawLocked(transport, "ATL0", cmdTimeout)
    runRawLocked(transport, "ATH0", cmdTimeout)
    runRawLocked(transport, "ATS1", cmdTimeout)
    runRawLocked(transport, "ATAL", cmdTimeout)
    runRawLocked(transport, "ATAT2", cmdTimeout)
    runRawLocked(transport, "ATSP${config.protocol.atspCode}", cmdTimeout)
    if (
      config.protocol == ElmProtocol.KWP_FAST ||
        config.protocol == ElmProtocol.KWP_SLOW ||
        config.protocol == ElmProtocol.NISSAN_CONSULT_II
    ) {
      runRawLocked(transport, "ATST 40", cmdTimeout)
    }

    val ati = runRawLocked(transport, "ATI", cmdTimeout)
    val atdp = runRawLocked(transport, "ATDP", cmdTimeout)
    val atrv = runRawLocked(transport, "ATRV", cmdTimeout)
    val volt = DtcHexDecoder.parseAdapterVoltage(atrv)

    if (config.protocol == ElmProtocol.NISSAN_CONSULT_II) {
      consultPollFlavor = ConsultPollFlavor.CONSULT_2101
      var consultParsed: ConsultLiveData2101? = null
      var consultRaw21 = ""
      var consultErrMsg: String? = null
      val kwpSupported = mutableSetOf<Int>()
      val kwpInitialSamples = mutableMapOf<ObdPid, PidSample>()
      try {
        initConsultModuleLocked(transport, NissanConsultModule.ECM)
        isConsultSessionActive = true
        currentConsultModule = NissanConsultModule.ECM
        when (consultPollFlavor) {
          ConsultPollFlavor.KWP_8110FC_MODE01 -> {
            val p00RawKwp = runRawLocked(transport, "0100", cmdTimeout)
            kwpSupported.addAll(DtcHexDecoder.parseSupportedPids(p00RawKwp, 0x00))
            if (kwpSupported.contains(0x20)) {
              kwpSupported.addAll(DtcHexDecoder.parseSupportedPids(runRawLocked(transport, "0120", cmdTimeout), 0x20))
            }
            if (kwpSupported.contains(0x40)) {
              kwpSupported.addAll(DtcHexDecoder.parseSupportedPids(runRawLocked(transport, "0140", cmdTimeout), 0x40))
            }
            for (pid in listOf(ObdPid.RPM, ObdPid.COOLANT, ObdPid.SPEED)) {
              val raw = runRawLocked(transport, pid.pidHex, cmdTimeout)
              val parsed = DtcHexDecoder.parsePidValue(pid, raw)
              if (parsed != null) {
                kwpInitialSamples[pid] = PidSample(parsed, System.currentTimeMillis())
              }
            }
          }
          ConsultPollFlavor.CONSULT_MODE22 -> {
            consultParsed = pollMode22SamplesLocked(transport, config.timeoutMs.coerceAtLeast(3500L), kwpInitialSamples, cycleCounter = 0)
            kwpSupported.addAll(activeMode22SupportedPids())
          }
          else -> {
            consultRaw21 = runRawLocked(transport, "21 01", config.timeoutMs.coerceAtLeast(3500L))
            consultParsed = NissanConsultKLineParser.parseLiveData2101(consultRaw21)
          }
        }
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        isConsultSessionActive = false
        consultErrMsg = e.message ?: "Sesi Nissan CONSULT-II belum merespons."
        appendLog("CONSULT INIT INFO: $consultErrMsg")
      }
      val now = System.currentTimeMillis()
      val initialSamples = mutableMapOf<ObdPid, PidSample>()
      if (consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01 || consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
        initialSamples.putAll(kwpInitialSamples)
      } else if (consultParsed != null) {
        consultParsed.rpm?.let { initialSamples[ObdPid.RPM] = PidSample(it, now) }
        consultParsed.coolantTempC?.let { initialSamples[ObdPid.COOLANT] = PidSample(it, now) }
        consultParsed.speedKmh?.let { initialSamples[ObdPid.SPEED] = PidSample(it, now) }
      }
      val resolvedVolt = volt ?: consultParsed?.batteryVoltageV
      val status =
        if (isConsultSessionActive || consultParsed != null || kwpInitialSamples.isNotEmpty()) ConnectionStatus.ECU_CONNECTED
        else ConnectionStatus.ADAPTER_READY
      _telemetry.update { prev ->
        prev.copy(
          samples = initialSamples,
          adapterInfo = ati.ifBlank { atz }.ifBlank { "ELM327" },
          protocolDesc = activeConsultStrategyLabel,
          adapterVoltage = resolvedVolt?.let { PidSample(it, now) } ?: prev.adapterVoltage,
          supportedPids = kwpSupported,
          extraMetrics = activeExtraMetrics.toMap(),
          service22Summary = activeMode22DiscoveredSummary,
          ecuPartNumber = activeEcuPartNumber ?: prev.ecuPartNumber,
          connectionStatus = status,
          lastError =
            when {
              consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01 && initialSamples.isNotEmpty() -> null
              consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01 ->
                "K-Line 81 10 FC aktif, menunggu respons PID Mode 01."
              consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22 && initialSamples.isNotEmpty() -> null
              consultParsed != null -> null
              consultErrMsg != null -> consultErrMsg
              else -> "Sesi CONSULT-II terbuka, menunggu respons 21 01 ($consultRaw21)."
            },
        )
      }
      return
    }

    consultPollFlavor = ConsultPollFlavor.NONE
    val p00Timeout = config.timeoutMs.coerceAtLeast(if (config.protocol == ElmProtocol.AUTO) 8000L else 4500L)
    var p00Raw = runRawLocked(transport, "0100", p00Timeout)
    var supported = DtcHexDecoder.parseSupportedPids(p00Raw, 0x00).toMutableSet()
    var ecuResponding = supported.isNotEmpty() || (DtcHexDecoder.cleanErrorOrNull(p00Raw) == null && p00Raw.contains("41"))

    // If ATSP0 failed 0100, probe CAN 11-bit 500k (ATSP6) directly before K-Line
    if (!ecuResponding && config.protocol == ElmProtocol.AUTO) {
      appendLog("AUTO INIT: 0100 pada ATSP0 gagal ($p00Raw); mencoba CAN 11/500 (ATSP6)...")
      runRawLocked(transport, "ATSP6", cmdTimeout)
      val p00Can = runRawLocked(transport, "0100", config.timeoutMs.coerceAtLeast(3500L))
      val supCan = DtcHexDecoder.parseSupportedPids(p00Can, 0x00)
      if (supCan.isNotEmpty() || (DtcHexDecoder.cleanErrorOrNull(p00Can) == null && p00Can.contains("41"))) {
        p00Raw = p00Can
        supported = supCan.toMutableSet()
        ecuResponding = true
      } else {
        runRawLocked(transport, "ATSP0", cmdTimeout)
      }
    }

    if (supported.contains(0x20)) {
      supported.addAll(DtcHexDecoder.parseSupportedPids(runRawLocked(transport, "0120", cmdTimeout), 0x20))
    }
    if (supported.contains(0x40)) {
      supported.addAll(DtcHexDecoder.parseSupportedPids(runRawLocked(transport, "0140", cmdTimeout), 0x40))
    }

    val initialSamples = mutableMapOf<ObdPid, PidSample>()
    if (ecuResponding) {
      for (pid in listOf(ObdPid.RPM, ObdPid.COOLANT, ObdPid.SPEED)) {
        val raw = runRawLocked(transport, pid.pidHex, cmdTimeout)
        val parsed = DtcHexDecoder.parsePidValue(pid, raw)
        if (parsed != null) {
          initialSamples[pid] = PidSample(parsed, System.currentTimeMillis())
        }
      }
    }

    // If Mode 01 0100 failed OR ECU replied to 0100 yet all core live PIDs returned NO DATA, try Nissan CONSULT-II matrix
    var consultFallbackNote: String? = null
    if (
      (config.protocol == ElmProtocol.AUTO || config.protocol == ElmProtocol.KWP_FAST) &&
        (!ecuResponding || initialSamples.isEmpty())
    ) {
      autoConsultFallbackAttempted = true
      appendLog("AUTO INIT: Mode 01 tidak memberi data live (0100=$p00Raw); mencoba matriks Nissan CONSULT-II...")
      try {
        initConsultModuleLocked(transport, NissanConsultModule.ECM)
        if (consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01) {
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
          val p00Kwp = runRawLocked(transport, "0100", cmdTimeout)
          supported.addAll(DtcHexDecoder.parseSupportedPids(p00Kwp, 0x00))
          if (supported.contains(0x20)) {
            supported.addAll(DtcHexDecoder.parseSupportedPids(runRawLocked(transport, "0120", cmdTimeout), 0x20))
          }
          if (supported.contains(0x40)) {
            supported.addAll(DtcHexDecoder.parseSupportedPids(runRawLocked(transport, "0140", cmdTimeout), 0x40))
          }
          for (pid in listOf(ObdPid.RPM, ObdPid.COOLANT, ObdPid.SPEED)) {
            val raw = runRawLocked(transport, pid.pidHex, cmdTimeout)
            val parsed = DtcHexDecoder.parsePidValue(pid, raw)
            if (parsed != null) {
              initialSamples[pid] = PidSample(parsed, System.currentTimeMillis())
            }
          }
          val now = System.currentTimeMillis()
          _telemetry.update { prev ->
            prev.copy(
              samples = initialSamples,
              adapterInfo = ati.ifBlank { atz }.ifBlank { "ELM327" },
              protocolDesc = "$activeConsultStrategyLabel [Auto]",
              adapterVoltage = volt?.let { PidSample(it, now) } ?: prev.adapterVoltage,
              supportedPids = supported,
              connectionStatus = ConnectionStatus.ECU_CONNECTED,
              lastError = null,
            )
          }
          appendLog("AUTO INIT BERHASIL: Terhubung via $activeConsultStrategyLabel.")
          return
        }

        if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
          val m22Live = pollMode22SamplesLocked(transport, config.timeoutMs.coerceAtLeast(3500L), initialSamples, cycleCounter = 0)
          supported.addAll(activeMode22SupportedPids())
          val now = System.currentTimeMillis()
          val resolvedVolt = volt ?: m22Live?.batteryVoltageV
          _telemetry.update { prev ->
            prev.copy(
              samples = initialSamples,
              adapterInfo = ati.ifBlank { atz }.ifBlank { "ELM327" },
              protocolDesc = "$activeConsultStrategyLabel [Auto]",
              adapterVoltage = resolvedVolt?.let { PidSample(it, now) } ?: prev.adapterVoltage,
              supportedPids = supported,
              extraMetrics = activeExtraMetrics.toMap(),
              service22Summary = activeMode22DiscoveredSummary,
              ecuPartNumber = activeEcuPartNumber ?: prev.ecuPartNumber,
              connectionStatus = ConnectionStatus.ECU_CONNECTED,
              lastError = null,
            )
          }
          appendLog("AUTO INIT BERHASIL: Terhubung via $activeConsultStrategyLabel.")
          return
        }

        val raw21 = runRawLocked(transport, "21 01", config.timeoutMs.coerceAtLeast(3500L))
        val consultLive = NissanConsultKLineParser.parseLiveData2101(raw21)
        if (consultLive != null) {
          consultPollFlavor = ConsultPollFlavor.CONSULT_2101
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
          val now = System.currentTimeMillis()
          consultLive.rpm?.let { initialSamples[ObdPid.RPM] = PidSample(it, now) }
          consultLive.coolantTempC?.let { initialSamples[ObdPid.COOLANT] = PidSample(it, now) }
          consultLive.speedKmh?.let { initialSamples[ObdPid.SPEED] = PidSample(it, now) }
          val resolvedVolt = volt ?: consultLive.batteryVoltageV
          _telemetry.update { prev ->
            prev.copy(
              samples = initialSamples,
              adapterInfo = ati.ifBlank { atz }.ifBlank { "ELM327" },
              protocolDesc = "$activeConsultStrategyLabel [Auto]",
              adapterVoltage = resolvedVolt?.let { PidSample(it, now) } ?: prev.adapterVoltage,
              supportedPids = supported,
              connectionStatus = ConnectionStatus.ECU_CONNECTED,
              lastError = null,
            )
          }
          appendLog("AUTO INIT BERHASIL: Terhubung via $activeConsultStrategyLabel (21 01).")
          return
        }
        consultFallbackNote = "21 01 tidak mengembalikan data ($raw21)"
        consultPollFlavor = ConsultPollFlavor.NONE
        runRawLocked(transport, "ATD", cmdTimeout)
        runRawLocked(transport, "ATSP${config.protocol.atspCode}", cmdTimeout)
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        consultFallbackNote = e.message
        consultPollFlavor = ConsultPollFlavor.NONE
        appendLog("AUTO INIT CONSULT-II gagal: ${e.message}")
        try {
          runRawLocked(transport, "ATD", cmdTimeout)
          runRawLocked(transport, "ATSP${config.protocol.atspCode}", cmdTimeout)
        } catch (ce: Exception) {
          if (ce is CancellationException) throw ce
        }
      }
    }

    val refreshedAtdp = if (ecuResponding) runRawLocked(transport, "ATDP", cmdTimeout) else atdp
    val now = System.currentTimeMillis()
    _telemetry.update { prev ->
      prev.copy(
        samples = initialSamples,
        adapterInfo = ati.ifBlank { atz }.ifBlank { "ELM327" },
        protocolDesc = refreshedAtdp.ifBlank { config.protocol.label },
        adapterVoltage = volt?.let { PidSample(it, now) } ?: prev.adapterVoltage,
        supportedPids = supported,
        connectionStatus = if (ecuResponding) ConnectionStatus.ECU_CONNECTED else ConnectionStatus.ADAPTER_READY,
        lastError =
          when {
            ecuResponding && initialSamples.isNotEmpty() -> null
            ecuResponding ->
              "ECU merespons 0100, namun sensor Mode 01 tidak merespons (${consultFallbackNote ?: "NO DATA"}). Cek Log di Status Koneksi."
            consultFallbackNote != null ->
              "Adaptor siap; ECU belum merespons 0100 ($p00Raw) maupun CONSULT-II ($consultFallbackNote). Cek kunci kontak ON & Log Koneksi."
            else -> "Adaptor siap, tetapi ECU belum merespons PID 0100 ($p00Raw)."
          },
      )
    }
  }

  private fun startPollingLoop() {
    pollingJob?.cancel()
    pollingJob =
      scope.launch(Dispatchers.IO) {
        val fastMode01Pids = listOf(ObdPid.SPEED, ObdPid.RPM, ObdPid.THROTTLE, ObdPid.MAF)
        val secondaryMode01Pids =
          listOf(
            ObdPid.COOLANT,
            ObdPid.ENGINE_LOAD,
            ObdPid.IAT,
            ObdPid.MAP,
            ObdPid.STFT,
            ObdPid.LTFT,
            ObdPid.O2_B1S1,
            ObdPid.IGNITION_TIMING,
            ObdPid.FUEL_PRESSURE,
            ObdPid.ECU_VOLTAGE,
          )
        val fallbackCore = listOf(ObdPid.RPM, ObdPid.SPEED, ObdPid.COOLANT, ObdPid.THROTTLE)
        var cycleCounter = 0
        var consecutiveEmptyCycles = 0

        // Tune ELM327 for fast live K-Line / CAN turnaround during active polling
        try {
          commandMutex.withLock {
            val t = activeTransport
            if (t != null && t.isConnected()) {
              t.sendCommand("ATAT2", 1000L)
              if (isUsingConsultPolling || consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01) {
                t.sendCommand("ATST 28", 1000L)
              }
            }
          }
        } catch (_: Exception) {}

        while (isActive && isForegrounded) {
          val transport = activeTransport ?: break
          if (!transport.isConnected()) break
          val cycleStartMs = System.currentTimeMillis()

          val supported = _telemetry.value.supportedPids
          val customFastPids = priorityDashboardGauges.mapNotNull { it.linkedPid }
          val combinedFastPids = (fastMode01Pids + customFastPids).distinct().take(10)
          val pidsToPoll =
            if (supported.isEmpty()) {
              (combinedFastPids + fallbackCore).distinct().take(10)
            } else {
              val fastMatched = combinedFastPids.filter { pid ->
                pid.pidNumber in supported || (pid == ObdPid.O2_B1S1 && 0x24 in supported)
              }.toMutableList()
              val secMatched = secondaryMode01Pids.filter { pid ->
                (pid.pidNumber in supported || (pid == ObdPid.O2_B1S1 && 0x24 in supported)) && pid !in fastMatched
              }
              if (fastMatched.isEmpty() && secMatched.isEmpty()) {
                fallbackCore
              } else {
                val secTake =
                  if (cycleCounter == 0) {
                    secMatched
                  } else if (secMatched.isNotEmpty()) {
                    val rot = mutableListOf<ObdPid>()
                    val takeCount = minOf(2, secMatched.size)
                    for (k in 0 until takeCount) {
                      rot.add(secMatched[(secondaryPidCursor + k) % secMatched.size])
                    }
                    secondaryPidCursor = (secondaryPidCursor + takeCount) % secMatched.size
                    rot
                  } else {
                    emptyList()
                  }
                (fastMatched + secTake).distinct()
              }
            }

          val pollTimeoutMs = currentConfig.timeoutMs.coerceIn(1200L, 2200L)

          try {
            commandMutex.withLock {
              val now = System.currentTimeMillis()
              val updatedSamples = _telemetry.value.samples.toMutableMap()

              if (isUsingConsultPolling) {
                if (!isConsultSessionActive || currentConsultModule != NissanConsultModule.ECM) {
                  if (cycleCounter > 0 && cycleCounter % 25 == 0) {
                    try {
                      initConsultModuleLocked(transport, NissanConsultModule.ECM)
                      isConsultSessionActive = true
                      currentConsultModule = NissanConsultModule.ECM
                      consecutiveEmptyCycles = 0
                    } catch (e: Exception) {
                      if (e is CancellationException) throw e
                      isConsultSessionActive = false
                    }
                  }
                }

                if (isConsultSessionActive && currentConsultModule == NissanConsultModule.ECM) {
                  val sampleNow = System.currentTimeMillis()
                  var parsed: ConsultLiveData2101? = null
                  var rawPoll = ""
                  if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
                    parsed = pollMode22SamplesLocked(transport, pollTimeoutMs.coerceAtLeast(1800L), updatedSamples, cycleCounter)
                    rawPoll = parsed?.rawHex ?: ""
                  } else {
                    rawPoll = transport.sendCommand("21 01", pollTimeoutMs.coerceAtLeast(2200L))
                    parsed = NissanConsultKLineParser.parseLiveData2101(rawPoll)
                    if (parsed != null) {
                      parsed.rpm?.let { updatedSamples[ObdPid.RPM] = PidSample(it, sampleNow) }
                      parsed.coolantTempC?.let { updatedSamples[ObdPid.COOLANT] = PidSample(it, sampleNow) }
                      parsed.speedKmh?.let { updatedSamples[ObdPid.SPEED] = PidSample(it, sampleNow) }
                    }
                  }
                  val hasMode22VoltReg =
                    consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22 &&
                      activeMode22Regs.any { it.kind == "BATTERY" }
                  val atrvVolt =
                    if ((!hasMode22VoltReg && cycleCounter % 4 == 0) || cycleCounter % 15 == 0) {
                      DtcHexDecoder.parseAdapterVoltage(transport.sendCommand("ATRV", pollTimeoutMs))
                    } else {
                      null
                    }
                  if (parsed != null) {
                    consecutiveEmptyCycles = 0
                  } else {
                    consecutiveEmptyCycles++
                    if (consecutiveEmptyCycles == 1 || cycleCounter % 5 == 0) {
                      val cmdTag = if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) "22 11 01" else "21 01"
                      appendLog("CONSULT POLL GAGAL: $cmdTag->${rawPoll.ifBlank { "(kosong)" }}")
                    }
                    if (consecutiveEmptyCycles == 3) {
                      try {
                        initConsultModuleLocked(transport, NissanConsultModule.ECM)
                        isConsultSessionActive = true
                        currentConsultModule = NissanConsultModule.ECM
                      } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        isConsultSessionActive = false
                      }
                    }
                  }
                  val elapsedMs = (System.currentTimeMillis() - cycleStartMs).coerceAtLeast(40L)
                  val instHz = 1000.0 / elapsedMs
                  smoothedPollRateHz = smoothedPollRateHz?.let { it * 0.65 + instHz * 0.35 } ?: instHz

                  val effectiveVolt = atrvVolt ?: parsed?.batteryVoltageV
                  val m22Pids =
                    if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) activeMode22SupportedPids()
                    else emptySet()
                  _telemetry.update { prev ->
                    prev.copy(
                      samples = pruneStale(updatedSamples, now),
                      adapterVoltage = effectiveVolt?.let { PidSample(it, sampleNow) } ?: prev.adapterVoltage,
                      supportedPids = if (m22Pids.isNotEmpty()) prev.supportedPids + m22Pids else prev.supportedPids,
                      extraMetrics = if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) activeExtraMetrics.toMap() else prev.extraMetrics,
                      service22Summary = activeMode22DiscoveredSummary ?: prev.service22Summary,
                      ecuPartNumber = activeEcuPartNumber ?: prev.ecuPartNumber,
                      pollRateHz = if (parsed != null) smoothedPollRateHz else prev.pollRateHz,
                      connectionStatus = if (parsed != null) ConnectionStatus.ECU_CONNECTED else prev.connectionStatus,
                      lastError =
                        when {
                          parsed != null -> null
                          consecutiveEmptyCycles >= 2 ->
                            "Sesi Nissan CONSULT-II aktif, namun sensor belum merespons (${rawPoll.ifBlank { "NO DATA" }})."
                          else -> prev.lastError
                        },
                    )
                  }
                } else {
                  val atrvVolt =
                    if (cycleCounter % 5 == 0) {
                      DtcHexDecoder.parseAdapterVoltage(transport.sendCommand("ATRV", pollTimeoutMs))
                    } else {
                      null
                    }
                  if (atrvVolt != null) {
                    val sampleNow = System.currentTimeMillis()
                    _telemetry.update { prev ->
                      prev.copy(adapterVoltage = PidSample(atrvVolt, sampleNow))
                    }
                  }
                }
              } else {
                var anyEcuResponse = false
                val debugFirstFailure = mutableListOf<String>()

                for (pid in pidsToPoll) {
                  if (!isActive || !transport.isConnected()) break
                  if (pid == ObdPid.O2_B1S1 && supported.isNotEmpty() && 0x14 !in supported && 0x24 in supported) {
                    val raw24 = transport.sendCommand("0124", pollTimeoutMs)
                    val wb = DtcHexDecoder.parseO2Wideband24(raw24)
                    if (wb != null) {
                      val (lambda, voltV) = wb
                      updatedSamples[ObdPid.O2_B1S1] = PidSample(voltV, System.currentTimeMillis())
                      activeExtraMetrics["O2_B1S1_LAMBDA"] =
                        ConsultExtraSensor(
                          key = "O2_B1S1_LAMBDA",
                          cidHex = "0124",
                          label = "O2 B1S1 Lambda (Wideband)",
                          formattedValue = String.format(Locale.US, "%.2f λ (%.2f V)", lambda, voltV),
                          rawHex = raw24,
                          numericValue = lambda,
                        )
                      anyEcuResponse = true
                    } else if (cycleCounter == 0 && debugFirstFailure.size < 3) {
                      debugFirstFailure.add("0124->${raw24.ifBlank { "(kosong)" }}")
                    }
                    continue
                  }
                  val raw = transport.sendCommand(pid.pidHex, pollTimeoutMs)
                  val value = DtcHexDecoder.parsePidValue(pid, raw)
                  if (value != null) {
                    updatedSamples[pid] = PidSample(value, System.currentTimeMillis())
                    anyEcuResponse = true
                  } else if (cycleCounter == 0 && debugFirstFailure.size < 3) {
                    debugFirstFailure.add("${pid.pidHex}->${raw.ifBlank { "(kosong)" }}")
                  }
                }

                if (!anyEcuResponse && debugFirstFailure.isNotEmpty()) {
                  appendLog("POLL GAGAL: ${debugFirstFailure.joinToString(" | ")}")
                }

                consecutiveEmptyCycles = if (anyEcuResponse) 0 else consecutiveEmptyCycles + 1

                val atrvVolt =
                  if (cycleCounter % 6 == 0 || !anyEcuResponse) {
                    DtcHexDecoder.parseAdapterVoltage(transport.sendCommand("ATRV", pollTimeoutMs))
                  } else {
                    null
                  }

                val shouldTryAutoConsultFallback =
                  !anyEcuResponse &&
                    consecutiveEmptyCycles >= 1 &&
                    consultPollFlavor == ConsultPollFlavor.NONE &&
                    !autoConsultFallbackAttempted &&
                    (currentConfig.protocol == ElmProtocol.AUTO || currentConfig.protocol == ElmProtocol.KWP_FAST)

                if (!anyEcuResponse && consecutiveEmptyCycles == 3 && consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01) {
                  try {
                    initConsultModuleLocked(transport, NissanConsultModule.ECM)
                    isConsultSessionActive = true
                    currentConsultModule = NissanConsultModule.ECM
                  } catch (e: Exception) {
                    if (e is CancellationException) throw e
                  }
                }

                var switchedToConsultThisCycle = false
                if (shouldTryAutoConsultFallback) {
                  autoConsultFallbackAttempted = true
                  appendLog("AUTO FALLBACK: Mode 01 NO DATA; mencoba Nissan CONSULT-II (ATSP5 • 81 10 FC • ATFI)...")
                  try {
                    initConsultModuleLocked(transport, NissanConsultModule.ECM)
                    if (consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01) {
                      isConsultSessionActive = true
                      currentConsultModule = NissanConsultModule.ECM
                      consecutiveEmptyCycles = 0
                      switchedToConsultThisCycle = true
                      _telemetry.update { prev ->
                        prev.copy(
                          adapterVoltage = atrvVolt?.let { PidSample(it, System.currentTimeMillis()) } ?: prev.adapterVoltage,
                          protocolDesc = "$activeConsultStrategyLabel [Auto]",
                          connectionStatus = ConnectionStatus.ECU_CONNECTED,
                          lastError = null,
                        )
                      }
                      appendLog("AUTO FALLBACK BERHASIL: Mode 01 aktif via $activeConsultStrategyLabel.")
                    } else if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
                      isConsultSessionActive = true
                      currentConsultModule = NissanConsultModule.ECM
                      consecutiveEmptyCycles = 0
                      switchedToConsultThisCycle = true
                      val sampleNow = System.currentTimeMillis()
                      val m22Live = pollMode22SamplesLocked(transport, pollTimeoutMs.coerceAtLeast(2200L), updatedSamples, cycleCounter = 0)
                      val fallbackVolt = atrvVolt ?: m22Live?.batteryVoltageV
                      val m22Pids = activeMode22SupportedPids()
                      _telemetry.update { prev ->
                        prev.copy(
                          samples = pruneStale(updatedSamples, now),
                          adapterVoltage = fallbackVolt?.let { PidSample(it, sampleNow) } ?: prev.adapterVoltage,
                          supportedPids = if (m22Pids.isNotEmpty()) prev.supportedPids + m22Pids else prev.supportedPids,
                          extraMetrics = activeExtraMetrics.toMap(),
                          service22Summary = activeMode22DiscoveredSummary,
                          ecuPartNumber = activeEcuPartNumber ?: prev.ecuPartNumber,
                          protocolDesc = "$activeConsultStrategyLabel [Auto]",
                          connectionStatus = ConnectionStatus.ECU_CONNECTED,
                          lastError = null,
                        )
                      }
                      appendLog("AUTO FALLBACK BERHASIL: Sensor live aktif melalui Nissan CONSULT-II (Service 22).")
                    } else {
                      val raw21 = runRawLocked(transport, "21 01", pollTimeoutMs.coerceAtLeast(2500L))
                      val consultLive = NissanConsultKLineParser.parseLiveData2101(raw21)
                      if (consultLive != null) {
                        consultPollFlavor = ConsultPollFlavor.CONSULT_2101
                        isConsultSessionActive = true
                        currentConsultModule = NissanConsultModule.ECM
                        consecutiveEmptyCycles = 0
                        switchedToConsultThisCycle = true
                        val sampleNow = System.currentTimeMillis()
                        consultLive.rpm?.let { updatedSamples[ObdPid.RPM] = PidSample(it, sampleNow) }
                        consultLive.coolantTempC?.let { updatedSamples[ObdPid.COOLANT] = PidSample(it, sampleNow) }
                        consultLive.speedKmh?.let { updatedSamples[ObdPid.SPEED] = PidSample(it, sampleNow) }
                        val fallbackVolt = atrvVolt ?: consultLive.batteryVoltageV
                        _telemetry.update { prev ->
                          prev.copy(
                            samples = pruneStale(updatedSamples, now),
                            adapterVoltage = fallbackVolt?.let { PidSample(it, sampleNow) } ?: prev.adapterVoltage,
                            protocolDesc = "$activeConsultStrategyLabel [Auto]",
                            connectionStatus = ConnectionStatus.ECU_CONNECTED,
                            lastError = null,
                          )
                        }
                        appendLog("AUTO FALLBACK BERHASIL: Sensor live aktif melalui Nissan CONSULT-II (21 01).")
                      } else {
                        appendLog("AUTO FALLBACK: 21 01 tidak dapat diparsing ($raw21). Kembali ke Mode 01.")
                        consultPollFlavor = ConsultPollFlavor.NONE
                        runRawLocked(transport, "ATD", pollTimeoutMs)
                        runRawLocked(transport, "ATSP${currentConfig.protocol.atspCode}", pollTimeoutMs)
                      }
                    }
                  } catch (consultErr: Exception) {
                    if (consultErr is CancellationException) throw consultErr
                    consultPollFlavor = ConsultPollFlavor.NONE
                    appendLog("AUTO FALLBACK GAGAL: ${consultErr.message}. Kembali ke Mode 01.")
                    try {
                      runRawLocked(transport, "ATD", pollTimeoutMs)
                      runRawLocked(transport, "ATSP${currentConfig.protocol.atspCode}", pollTimeoutMs)
                    } catch (ce: Exception) {
                      if (ce is CancellationException) throw ce
                    }
                  }
                }

                if (!switchedToConsultThisCycle) {
                  val readiness =
                    if (cycleCounter % 10 == 0) {
                      val rRaw = transport.sendCommand("0101", pollTimeoutMs)
                      DtcHexDecoder.parseReadiness(rRaw)
                    } else {
                      null
                    }
                  val elapsedMs = (System.currentTimeMillis() - cycleStartMs).coerceAtLeast(40L)
                  val instHz = 1000.0 / elapsedMs
                  if (anyEcuResponse) {
                    smoothedPollRateHz = smoothedPollRateHz?.let { it * 0.65 + instHz * 0.35 } ?: instHz
                  }

                  _telemetry.update { prev ->
                    prev.copy(
                      samples = pruneStale(updatedSamples, now),
                      adapterVoltage = atrvVolt?.let { PidSample(it, System.currentTimeMillis()) } ?: prev.adapterVoltage,
                      milOn = readiness?.milOn ?: prev.milOn,
                      ecuDtcCount = readiness?.dtcCount ?: prev.ecuDtcCount,
                      readinessSummary = readiness?.summary ?: prev.readinessSummary,
                      extraMetrics = if (activeExtraMetrics.isNotEmpty()) activeExtraMetrics.toMap() else prev.extraMetrics,
                      pollRateHz = if (anyEcuResponse) smoothedPollRateHz else prev.pollRateHz,
                      connectionStatus = if (anyEcuResponse) ConnectionStatus.ECU_CONNECTED else prev.connectionStatus,
                      lastError =
                        when {
                          anyEcuResponse -> null
                          consecutiveEmptyCycles >= 2 && prev.connectionStatus == ConnectionStatus.ECU_CONNECTED ->
                            "ECU terhubung, namun PID sensor Mode 01 tidak merespons (${debugFirstFailure.firstOrNull() ?: "NO DATA"}). Coba aktifkan Profil Nissan CONSULT-II atau cek log."
                          else -> prev.lastError
                        },
                    )
                  }
                }
              }
            }
          } catch (e: Exception) {
            if (e is CancellationException) throw e
            _telemetry.update {
              it.copy(
                connectionStatus = ConnectionStatus.ERROR,
                lastError = "Koneksi terputus saat membaca sensor: ${e.message ?: "timeout"}",
              )
            }
            if (isForegrounded && currentConfig.autoReconnect && hasConfiguredEndpoint(currentConfig)) {
              scheduleAutoReconnect()
            }
            break
          }
          cycleCounter++
          delay(20L)
        }
      }
  }

  private fun pruneStale(samples: Map<ObdPid, PidSample>, nowMs: Long): Map<ObdPid, PidSample> =
    samples.filterValues { nowMs - it.timestampMs <= TelemetrySnapshot.STALE_MS }

  private fun scheduleAutoReconnect() {
    if (
      reconnectJob?.isActive == true ||
        !isForegrounded ||
        !hasConfiguredEndpoint(currentConfig) ||
        _telemetry.value.connectionStatus == ConnectionStatus.CONNECTING
    ) {
      return
    }
    reconnectJob =
      scope.launch {
        delay(3500L)
        if (
          isForegrounded &&
            activeTransport?.isConnected() != true &&
            hasConfiguredEndpoint(currentConfig) &&
            _telemetry.value.connectionStatus != ConnectionStatus.CONNECTING
        ) {
          connectWithConfig(currentConfig)
        }
      }
  }

  /**
   * Read-only terminal allowed commands: Mode 01 (`01xx`), Nissan read (`22xxxx0401`, `1Axx`), `ATI`, `ATDP`, `ATRV`.
   * Mode 04 and arbitrary write/config AT commands are blocked for vehicle safety.
   */
  suspend fun sendReadOnlyTerminalCommand(rawInput: String): String {
    val cmd = rawInput.trim().uppercase(Locale.ROOT).replace(" ", "")
    if (cmd.isEmpty()) return "Masukkan perintah baca-saja (contoh: 010C, 2211010401, ATI, ATDP, ATRV)."
    if (cmd == "04" || cmd.startsWith("04")) {
      val msg = "DIBLOKIR: Mode 04 dilarang di terminal. Gunakan menu Diagnostik dengan konfirmasi ganda."
      appendLog("> $cmd\n$msg")
      return msg
    }
    val allowed =
      cmd == "ATI" ||
        cmd == "ATDP" ||
        cmd == "ATRV" ||
        Regex("^(01[0-9A-F]{2}|1A[0-9A-F]{2}|22[0-9A-F]{4,8})$").matches(cmd)
    if (!allowed) {
      val msg = "DIBLOKIR: Terminal baca-saja hanya mengizinkan Mode 01 (01xx), Service 22/1A, ATI, ATDP, dan ATRV."
      appendLog("> $cmd\n$msg")
      return msg
    }
    val transport = activeTransport ?: return "Adaptor belum terhubung."
    return try {
      val resp = commandMutex.withLock { transport.sendCommand(cmd, currentConfig.timeoutMs) }
      appendLog("> $cmd\n$resp")
      resp
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      val err = "Gagal mengirim $cmd: ${e.message}"
      appendLog("> $cmd\n$err")
      err
    }
  }

  suspend fun runCompatibilityCheck(): String {
    val transport = activeTransport ?: return "Adaptor belum terhubung."
    val cmds = listOf("ATI", "ATDP", "0100", "010C", "0105", "ATRV")
    val report = StringBuilder()
    report.appendLine("=== UJI KOMPATIBILITAS BACA-SAJA ===")
    report.appendLine("Mode: ${currentConfig.mode.label}")
    try {
      commandMutex.withLock {
        for (c in cmds) {
          val r = transport.sendCommand(c, currentConfig.timeoutMs.coerceAtLeast(2500L))
          report.appendLine("$c -> ${r.ifBlank { "(kosong)" }}")
        }
      }
      report.appendLine("Catatan: Pengujian menampilkan respons mentah; tidak mengidentifikasi chip ELM fisik.")
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      report.appendLine("Error: ${e.message}")
    }
    val text = report.toString().trim()
    _compatibilityReport.value = text
    return text
  }

  suspend fun scanDtc(): Result<DtcScanResult> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor belum terhubung."))
    pollingJob?.cancel()
    return try {
      commandMutex.withLock {
        if (isUsingConsultPolling || consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01) {
          if (!isConsultSessionActive || currentConsultModule != NissanConsultModule.ECM) {
            initConsultModuleLocked(transport, NissanConsultModule.ECM)
            isConsultSessionActive = true
            currentConsultModule = NissanConsultModule.ECM
          }
          val dtcAttemptLogs = mutableListOf<String>()
          val fallback = readKwpDtcFallbackLocked(transport, NissanConsultModule.ECM, dtcAttemptLogs)
          if (fallback.parsed == null) {
            val summary =
              dtcAttemptLogs
                .takeLast(6)
                .joinToString(" | ") { entry ->
                  entry.replace("\n", " -> ").replace(" [ECM]", "").trim()
                }
            val errMsg =
              if (summary.isNotBlank()) "ECM tidak mengembalikan DTC ($summary)"
              else DtcHexDecoder.cleanErrorOrNull(fallback.raw) ?: "ECM tidak mengembalikan respons DTC (${fallback.raw})"
            return Result.failure(IllegalStateException(errMsg))
          }
          val stored = fallback.parsed.second.map { it.first }
          val readiness =
            fallback.readiness ?: ReadinessInfo(
              milOn = stored.isNotEmpty(),
              dtcCount = stored.size,
              summary = "Nissan CONSULT-II ECM (${fallback.cmd})",
            )
          _telemetry.update {
            it.copy(
              milOn = readiness.milOn,
              ecuDtcCount = readiness.dtcCount,
              readinessSummary = readiness.summary,
            )
          }
          return Result.success(
            DtcScanResult(
              storedCodes = stored,
              pendingCodes = fallback.pendingCodes,
              readiness = readiness,
              distanceSinceClearKm = null,
              rawResponse = "${fallback.cmd}:\n${fallback.raw}",
            ),
          )
        }

        val raw0101 = transport.sendCommand("0101", currentConfig.timeoutMs.coerceAtLeast(2500L))
        val raw0131 = transport.sendCommand("0131", currentConfig.timeoutMs.coerceAtLeast(2500L))
        val raw03 = transport.sendCommand("03", currentConfig.timeoutMs.coerceAtLeast(3500L))
        val raw07 = transport.sendCommand("07", currentConfig.timeoutMs.coerceAtLeast(3500L))

        val bytes03 = DtcHexDecoder.extractHexBytes(raw03)
        val bytes07 = DtcHexDecoder.extractHexBytes(raw07)
        val hasValidObdDtcReply = bytes03.contains(0x43) || bytes07.contains(0x47)

        if (!hasValidObdDtcReply) {
          val dtcAttemptLogs = mutableListOf("> 03 [Mode 01]\n$raw03", "> 07 [Mode 01]\n$raw07")
          val fallback = readKwpDtcFallbackLocked(transport, NissanConsultModule.ECM, dtcAttemptLogs)
          if (fallback.parsed == null) {
            val summary =
              dtcAttemptLogs.takeLast(6).joinToString(" | ") { it.replace("\n", " -> ").trim() }
            return Result.failure(IllegalStateException("ECM tidak mengembalikan respons DTC ($summary)"))
          }
          val stored = fallback.parsed.second.map { it.first }
          val readiness =
            fallback.readiness ?: DtcHexDecoder.parseReadiness(raw0101) ?: ReadinessInfo(
              milOn = stored.isNotEmpty(),
              dtcCount = stored.size,
              summary = "Fallback ${fallback.cmd}",
            )
          _telemetry.update {
            it.copy(
              milOn = readiness.milOn,
              ecuDtcCount = readiness.dtcCount,
              readinessSummary = readiness.summary,
            )
          }
          return Result.success(
            DtcScanResult(
              storedCodes = stored,
              pendingCodes = fallback.pendingCodes,
              readiness = readiness,
              distanceSinceClearKm = DtcHexDecoder.parsePidValue(ObdPid.DIST_SINCE_CLEAR, raw0131),
              rawResponse = "03 (Mode01): $raw03\n${fallback.cmd}: ${fallback.raw}",
            ),
          )
        }

        val readiness = DtcHexDecoder.parseReadiness(raw0101)
        val dist = DtcHexDecoder.parsePidValue(ObdPid.DIST_SINCE_CLEAR, raw0131)
        val stored = DtcHexDecoder.parseDtcs(raw03, 0x43)
        val pending = DtcHexDecoder.parseDtcs(raw07, 0x47)
        val combinedRaw = "0101: $raw0101\n0131: $raw0131\n03: $raw03\n07: $raw07"

        _telemetry.update {
          it.copy(
            milOn = readiness?.milOn ?: it.milOn,
            ecuDtcCount = readiness?.dtcCount ?: stored.size,
            readinessSummary = readiness?.summary ?: it.readinessSummary,
          )
        }

        Result.success(
          DtcScanResult(
            storedCodes = stored,
            pendingCodes = pending,
            readiness = readiness,
            distanceSinceClearKm = dist,
            rawResponse = combinedRaw,
          ),
        )
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Result.failure(e)
    } finally {
      if (isForegrounded && transport.isConnected() && pollingJob?.isActive != true) {
        startPollingLoop()
      }
    }
  }

  /**
   * Safety-critical Mode 04 clear: verifies ECU speed is `0 km/h` immediately before sending clear command.
   */
  suspend fun executeMode04Clear(): Result<String> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor belum terhubung."))
    return try {
      commandMutex.withLock {
        if (isUsingConsultPolling) {
          if (!isConsultSessionActive || currentConsultModule != NissanConsultModule.ECM) {
            initConsultModuleLocked(transport, NissanConsultModule.ECM)
            isConsultSessionActive = true
            currentConsultModule = NissanConsultModule.ECM
          }
          val speed1 = readConsultSpeedCheckLocked(transport)
          if (speed1 == null || speed1 > 0.0) {
            return Result.failure(
              IllegalStateException(
                "Penghapusan dibatalkan: kecepatan ECU terbaca ${speed1?.toInt() ?: "tidak tersedia"} km/jam (wajib 0 km/jam).",
              ),
            )
          }
          delay(100)
          val speed2 = readConsultSpeedCheckLocked(transport)
          if (speed2 == null || speed2 > 0.0) {
            return Result.failure(
              IllegalStateException(
                "Penghapusan dibatalkan saat pemeriksaan ulang sesaat sebelum kirim: kecepatan ${speed2?.toInt() ?: "—"} km/jam.",
              ),
            )
          }
          val (clearCmd, rawClear, ok) = clearKwpDtcFallbackLocked(transport, NissanConsultModule.ECM)
          return if (ok) {
            Result.success("Konfirmasi positif ECM CONSULT-II ($clearCmd): $rawClear. Lakukan scan ulang untuk verifikasi.")
          } else {
            Result.success("Respons hapus DTC ECM ($clearCmd): $rawClear. Periksa ulang dengan Scan DTC.")
          }
        }

        val speedRaw1 = transport.sendCommand("010D", currentConfig.timeoutMs.coerceAtLeast(2000L))
        val speed1 = DtcHexDecoder.parsePidValue(ObdPid.SPEED, speedRaw1)
        if (speed1 == null || speed1 > 0.0) {
          return Result.failure(
            IllegalStateException(
              "Penghapusan dibatalkan: kecepatan ECU terbaca ${speed1?.toInt() ?: "tidak tersedia"} km/jam (wajib 0 km/jam).",
            ),
          )
        }
        delay(100)
        val speedRaw2 = transport.sendCommand("010D", currentConfig.timeoutMs.coerceAtLeast(2000L))
        val speed2 = DtcHexDecoder.parsePidValue(ObdPid.SPEED, speedRaw2)
        if (speed2 == null || speed2 > 0.0) {
          return Result.failure(
            IllegalStateException(
              "Penghapusan dibatalkan saat pemeriksaan ulang sesaat sebelum kirim: kecepatan ${speed2?.toInt() ?: "—"} km/jam.",
            ),
          )
        }
        val raw04 = transport.sendCommand("04", currentConfig.timeoutMs.coerceAtLeast(3500L))
        val confirmed = DtcHexDecoder.isMode04Confirmed(raw04)
        appendLog("> 04 (Mode 04 Diagnostik)\n$raw04")
        if (confirmed) {
          Result.success("Konfirmasi positif ECU (44): $raw04. Lakukan scan ulang untuk verifikasi.")
        } else {
          Result.success("Respons Mode 04: $raw04. Periksa ulang dengan Scan DTC.")
        }
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Result.failure(e)
    }
  }

  /**
   * v0.4 Nissan Grand Livina / Livina L10 (HR15DE / HR16DE / MR18DE) OBD-II profile diagnostics:
   * sequentially tests CAN Bus ISO 15765-4 (ATSP 6/7), ISO 14230-4 KWP2000 (ATSP 5/4), and
   * ISO 9141-2 (ATSP 3) using generic 0100 and 010C commands.
   */
  suspend fun runLivinaOdbProfileTest(): LivinaTestResult {
    val transport = activeTransport
      ?: return LivinaTestResult(false, null, "Adaptor belum terhubung. Hubungkan ELM327 terlebih dahulu.")
    val candidates =
      listOf(
        ElmProtocol.CAN_11_500,
        ElmProtocol.KWP_FAST,
        ElmProtocol.KWP_SLOW,
        ElmProtocol.ISO_9141_2,
        ElmProtocol.CAN_29_500,
      )
    val sb = StringBuilder()
    sb.appendLine("=== LAPORAN UJI PROFIL NISSAN LIVINA L10 (HR15DE/HR16DE/MR18DE) ===")
    sb.appendLine("Arsitektur: Jalur utama CAN Bus (ISO 15765-4); dukungan varian/modul KWP2000 & ISO 9141-2.")
    sb.appendLine("Mode: ${currentConfig.mode.label}")
    var winningProtocol: ElmProtocol? = null

    try {
      commandMutex.withLock {
        val ati = transport.sendCommand("ATI", currentConfig.timeoutMs.coerceAtLeast(2500L))
        val atrv = transport.sendCommand("ATRV", currentConfig.timeoutMs.coerceAtLeast(2500L))
        sb.appendLine("Adaptor ATI: $ati | Tegangan ATRV: $atrv")
        sb.appendLine("---")

        for (proto in candidates) {
          val started = System.currentTimeMillis()
          val setResp = transport.sendCommand("ATSP${proto.atspCode}", currentConfig.timeoutMs.coerceAtLeast(2500L))
          val r0100 = transport.sendCommand("0100", currentConfig.timeoutMs.coerceAtLeast(4500L))
          val r010c = transport.sendCommand("010C", currentConfig.timeoutMs.coerceAtLeast(3500L))
          val elapsed = System.currentTimeMillis() - started
          val ok0100 = DtcHexDecoder.parseSupportedPids(r0100, 0x00).isNotEmpty()
          val ok010c = DtcHexDecoder.parsePidValue(ObdPid.RPM, r010c) != null

          sb.appendLine("Protokol ${proto.label} (${elapsed} ms):")
          sb.appendLine("  ATSP${proto.atspCode} -> $setResp")
          sb.appendLine("  0100 -> $r0100")
          sb.appendLine("  010C -> $r010c")
          if ((ok0100 || ok010c) && winningProtocol == null) {
            winningProtocol = proto
            sb.appendLine("  ==> PILIHAN=${proto.atspCode} | RESPONS OBD-II POSITIF")
          }
        }
        transport.sendCommand("ATSP${currentConfig.protocol.atspCode}", currentConfig.timeoutMs)
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      sb.appendLine("Terputus saat uji protokol: ${e.message}")
    }

    if (winningProtocol == null) {
      sb.appendLine("---")
      sb.appendLine("Hasil: Belum ada respons OBD-II generik (0100/010C) pada CAN ISO 15765-4, KWP2000, maupun ISO 9141-2.")
      sb.appendLine("Catatan: Cek kontak ON, pin 6/14 (CAN) & pin 7 (K-Line) adaptor, atau coba probe CONSULT-II/III baca-saja.")
    } else {
      sb.appendLine("---")
      sb.appendLine("Ringkasan: PILIHAN=${winningProtocol.atspCode} (${winningProtocol.label}) — RESPONS OBD-II POSITIF.")
      sb.appendLine("Catatan: Respons positif OBD-II standar terverifikasi; data live mengikuti PID yang didukung ECU.")
    }
    return LivinaTestResult(
      success = winningProtocol != null,
      recommendedProtocol = winningProtocol,
      reportText = sb.toString().trim(),
    )
  }

  /**
   * Opens a dedicated Nissan K-Line KWP2000 Fast Init session:
   * pauses Mode 01 polling -> ATSP5 -> ATSH 81 <target> FC -> ATFI -> 10 C0 (expects 50 C0).
   */
  suspend fun startNissanConsultSession(module: NissanConsultModule): Result<ConsultSessionInitResult> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor ELM327 belum terhubung."))
    pollingJob?.cancel()
    return try {
      commandMutex.withLock {
        val log = initConsultModuleLocked(transport, module)
        isConsultSessionActive = true
        currentConsultModule = module
        val modeDesc =
          if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) "Service 22"
          else "50 C0"
        Result.success(
          ConsultSessionInitResult(
            module = module,
            rawLog = log,
            summary = "Sesi KWP2000 ${module.shortLabel} (${module.headerHex}) terbuka ($modeDesc).",
          ),
        )
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      isConsultSessionActive = false
      Result.failure(e)
    }
  }

  /**
   * Reads Live Data (`21 01` or Service `22` on Mode 22 ECUs) on Nissan ECM (`81 10 FC`)
   * and updates RPM + Coolant Temp (ECT) + Speed + Battery Voltage.
   */
  suspend fun readNissanConsultLiveData2101(): Result<ConsultLiveData2101> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor ELM327 belum terhubung."))
    pollingJob?.cancel()
    return try {
      commandMutex.withLock {
        if (!isConsultSessionActive || currentConsultModule != NissanConsultModule.ECM) {
          initConsultModuleLocked(transport, NissanConsultModule.ECM)
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
        }
        val tMs = currentConfig.timeoutMs.coerceAtLeast(3500L)
        val parsed: ConsultLiveData2101?
        val rawDisplay: String
        val polledMap = _telemetry.value.samples.toMutableMap()
        if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
          parsed = pollMode22SamplesLocked(transport, tMs, polledMap, cycleCounter = 0)
          rawDisplay = parsed?.rawHex ?: "NO DATA"
        } else {
          val raw = runRawLocked(transport, "21 01", tMs)
          rawDisplay = raw
          parsed = NissanConsultKLineParser.parseLiveData2101(raw)
        }
        if (parsed != null) {
          val sampleNow = System.currentTimeMillis()
          val m22Pids =
            if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) activeMode22SupportedPids()
            else emptySet()
          _telemetry.update { prev ->
            val updated = prev.samples.toMutableMap()
            updated.putAll(polledMap)
            parsed.rpm?.let { updated[ObdPid.RPM] = PidSample(it, sampleNow) }
            parsed.coolantTempC?.let { updated[ObdPid.COOLANT] = PidSample(it, sampleNow) }
            parsed.speedKmh?.let { updated[ObdPid.SPEED] = PidSample(it, sampleNow) }
            parsed.batteryVoltageV?.let { updated[ObdPid.ECU_VOLTAGE] = PidSample(it, sampleNow) }
            parsed.iatTempC?.let { updated[ObdPid.IAT] = PidSample(it, sampleNow) }
            parsed.throttlePct?.let { updated[ObdPid.THROTTLE] = PidSample(it, sampleNow) }
            parsed.engineLoadPct?.let { updated[ObdPid.ENGINE_LOAD] = PidSample(it, sampleNow) }
            parsed.mafGs?.let { updated[ObdPid.MAF] = PidSample(it, sampleNow) }
            parsed.stftPct?.let { updated[ObdPid.STFT] = PidSample(it, sampleNow) }
            parsed.ltftPct?.let { updated[ObdPid.LTFT] = PidSample(it, sampleNow) }
            parsed.o2B1S1V?.let { updated[ObdPid.O2_B1S1] = PidSample(it, sampleNow) }
            parsed.ignitionTimingDeg?.let { updated[ObdPid.IGNITION_TIMING] = PidSample(it, sampleNow) }
            parsed.mapKpa?.let { updated[ObdPid.MAP] = PidSample(it, sampleNow) }
            prev.copy(
              samples = pruneStale(updated, sampleNow),
              adapterVoltage = parsed.batteryVoltageV?.let { PidSample(it, sampleNow) } ?: prev.adapterVoltage,
              supportedPids = if (m22Pids.isNotEmpty()) prev.supportedPids + m22Pids else prev.supportedPids,
              extraMetrics = if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) activeExtraMetrics.toMap() else prev.extraMetrics,
              service22Summary = activeMode22DiscoveredSummary ?: prev.service22Summary,
              connectionStatus = ConnectionStatus.ECU_CONNECTED,
              lastError = null,
            )
          }
          Result.success(parsed)
        } else {
          Result.failure(IllegalStateException("Respons data live tidak dapat diparsing: $rawDisplay"))
        }
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Result.failure(e)
    }
  }

  suspend fun resumeStandardPollingIfNeeded() {
    val transport = activeTransport ?: return
    if (!transport.isConnected()) return
    if (isUsingConsultPolling || currentConfig.protocol == ElmProtocol.NISSAN_CONSULT_II) {
      if (currentConsultModule != NissanConsultModule.ECM || !isConsultSessionActive) {
        try {
          commandMutex.withLock {
            initConsultModuleLocked(transport, NissanConsultModule.ECM)
            isConsultSessionActive = true
            currentConsultModule = NissanConsultModule.ECM
          }
        } catch (_: Exception) {}
      }
      if (pollingJob?.isActive != true && isForegrounded) {
        startPollingLoop()
      }
    } else if (isConsultSessionActive) {
      closeNissanConsultSession()
    } else if (pollingJob?.isActive != true && isForegrounded) {
      startPollingLoop()
    }
  }

  /**
   * Reads stored/pending KWP2000 DTCs (`18 00 FF 00` / `17 FF 00` / `13`) on ECM (81 10 FC),
   * TCM (81 18 FC), or ABS (81 28 FC).
   */
  suspend fun readNissanConsultDtcs(module: NissanConsultModule): Result<ConsultDtcReadResult> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor ELM327 belum terhubung."))
    pollingJob?.cancel()
    return try {
      commandMutex.withLock {
        val log = mutableListOf<String>()
        if (!isConsultSessionActive || currentConsultModule != module) {
          log.addAll(initConsultModuleLocked(transport, module))
          isConsultSessionActive = true
          currentConsultModule = module
        }
        val fallback = readKwpDtcFallbackLocked(transport, module, log)
        if (fallback.parsed == null) {
          val summary =
            log.takeLast(5).joinToString(" | ") { it.replace("\n", " -> ").trim() }
          val errMsg =
            if (summary.isNotBlank()) "ECU ${module.shortLabel} tidak merespons DTC ($summary)"
            else DtcHexDecoder.cleanErrorOrNull(fallback.raw) ?: "ECU ${module.shortLabel} tidak mengembalikan respons DTC (${fallback.raw})"
          return Result.failure(IllegalStateException(errMsg))
        }
        Result.success(
          ConsultDtcReadResult(
            module = module,
            rawHex = "${fallback.cmd}: ${fallback.raw}",
            decodedCodes = fallback.parsed.second,
            rawLog = log,
          ),
        )
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Result.failure(e)
    }
  }

  /**
   * Clears KWP2000 DTCs (`14 FF 00` -> `54`, fallback `14`) on ECM, TCM, or ABS.
   */
  suspend fun clearNissanConsultDtcs(module: NissanConsultModule): Result<Pair<String, List<String>>> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor ELM327 belum terhubung."))
    pollingJob?.cancel()
    return try {
      commandMutex.withLock {
        val log = mutableListOf<String>()
        if (!isConsultSessionActive || currentConsultModule != module) {
          log.addAll(initConsultModuleLocked(transport, module))
          isConsultSessionActive = true
          currentConsultModule = module
        }
        val (cmdUsed, raw, ok) = clearKwpDtcFallbackLocked(transport, module, log)
        if (ok) {
          Result.success("DTC ${module.shortLabel} berhasil dihapus ($cmdUsed -> $raw)." to log)
        } else {
          Result.failure(IllegalStateException("Hapus DTC ${module.shortLabel} tidak mendapat konfirmasi 54: $raw"))
        }
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Result.failure(e)
    }
  }

  /**
   * Executes Nissan Idle Air Volume Learning (`31 81 01`) on ECM (`81 10 FC`) ONLY if fresh ECT
   * from `21 01` or `22 11 01 04 01` is strictly between 70°C and 95°C.
   */
  suspend fun runNissanIdleAirVolumeLearning(): Result<ConsultIavlResult> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor ELM327 belum terhubung."))
    pollingJob?.cancel()
    return try {
      commandMutex.withLock {
        val log = mutableListOf<String>()
        if (!isConsultSessionActive || currentConsultModule != NissanConsultModule.ECM) {
          log.addAll(initConsultModuleLocked(transport, NissanConsultModule.ECM))
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
        }
        val tMs = currentConfig.timeoutMs.coerceAtLeast(3500L)
        val ect: Double? =
          if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
            val raw22 = runRawLocked(transport, "22 11 01 04 01", tMs)
            log.add("> 22 11 01 04 01 [Verifikasi ECT]\n$raw22")
            NissanConsultKLineParser.parseMode22Coolant(raw22)
          } else {
            val raw21 = runRawLocked(transport, "21 01", tMs)
            log.add("> 21 01 [Verifikasi ECT]\n$raw21")
            NissanConsultKLineParser.parseLiveData2101(raw21)?.coolantTempC
              ?: run {
                val raw22 = runRawLocked(transport, "22 11 01 04 01", tMs)
                log.add("> 22 11 01 04 01 [Verifikasi ECT]\n$raw22")
                NissanConsultKLineParser.parseMode22Coolant(raw22)
              }
          }
        if (!NissanConsultKLineParser.isIdleLearningTempValid(ect)) {
          val ectDesc = ect?.let { "${it.toInt()}°C" } ?: "tidak terbaca"
          return Result.failure(
            IllegalStateException(
              "DIBATALKAN: Suhu coolant (ECT) terbaca $ectDesc. Idle Air Volume Learning (31 81 01) hanya diizinkan pada suhu 70°C – 95°C.",
            ),
          )
        }

        val raw31 = runRawLocked(transport, "31 81 01", currentConfig.timeoutMs.coerceAtLeast(4500L))
        log.add("> 31 81 01 [IAVL]\n$raw31")
        val (accepted, msg) = NissanConsultKLineParser.parseRoutine318101Response(raw31)
        Result.success(
          ConsultIavlResult(
            accepted = accepted,
            message = msg,
            coolantTempC = ect!!,
            rawHex = raw31,
            rawLog = log,
          ),
        )
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      Result.failure(e)
    }
  }

  suspend fun closeNissanConsultSession() {
    val transport = activeTransport
    try {
      commandMutex.withLock {
        if (currentConfig.protocol == ElmProtocol.NISSAN_CONSULT_II && transport != null && transport.isConnected()) {
          initConsultModuleLocked(transport, NissanConsultModule.ECM)
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
          if (consultPollFlavor == ConsultPollFlavor.NONE) {
            consultPollFlavor = ConsultPollFlavor.CONSULT_2101
          }
        } else {
          if (transport != null && transport.isConnected()) {
            runRawLocked(transport, "ATD", currentConfig.timeoutMs)
            runRawLocked(transport, "ATSP${currentConfig.protocol.atspCode}", currentConfig.timeoutMs)
          }
          isConsultSessionActive = false
          consultPollFlavor = ConsultPollFlavor.NONE
        }
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      isConsultSessionActive = false
      if (currentConfig.protocol != ElmProtocol.NISSAN_CONSULT_II) {
        consultPollFlavor = ConsultPollFlavor.NONE
      }
    }
    if (transport?.isConnected() == true && isForegrounded) {
      startPollingLoop()
    }
  }

  private data class ConsultHandshakeCandidate(
    val label: String,
    val protocolCode: String,
    val headerHex: String,
    val initKind: String,
    val initAddr: String? = null,
  )

  private suspend fun initConsultModuleLocked(
    transport: ElmTransport,
    module: NissanConsultModule,
  ): List<String> {
    val log = mutableListOf<String>()
    val tMs = currentConfig.timeoutMs.coerceAtLeast(3500L)
    val candidates =
      if (module == NissanConsultModule.ECM) {
        listOf(
          ConsultHandshakeCandidate("Nissan CONSULT-II (ATSP5 • 81 10 FC)", "5", "81 10 FC", "FAST"),
          ConsultHandshakeCandidate("Nissan CONSULT-II (ATSP5 • 81 10 FC AutoInit)", "5", "81 10 FC", "DIRECT"),
          ConsultHandshakeCandidate("Nissan CONSULT-II (ATSP5 • 80 10 FC)", "5", "80 10 FC", "FAST"),
          ConsultHandshakeCandidate("Nissan CONSULT-II (ATSP5 • 82 10 FC)", "5", "82 10 FC", "FAST"),
          ConsultHandshakeCandidate("Nissan CONSULT-II (ATSP4 • 5-Baud ATIIA 10)", "4", "81 10 FC", "SLOW", "10"),
          ConsultHandshakeCandidate("Nissan CONSULT-II (ATSP3 • ISO9141 ATIIA 10)", "3", "81 10 FC", "SLOW", "10"),
          ConsultHandshakeCandidate("Nissan CONSULT CAN (ATSP6 • 7E0)", "6", "7E0", "CAN"),
        )
      } else {
        listOf(
          ConsultHandshakeCandidate("Nissan ${module.shortLabel} (ATSP5 • ${module.headerHex})", "5", module.headerHex, "FAST"),
          ConsultHandshakeCandidate("Nissan ${module.shortLabel} (ATSP5 • ${module.headerHex} AutoInit)", "5", module.headerHex, "DIRECT"),
          ConsultHandshakeCandidate("Nissan ${module.shortLabel} (ATSP5 • 80 ${module.ecuAddress} FC)", "5", "80 ${module.ecuAddress} FC", "FAST"),
          ConsultHandshakeCandidate("Nissan ${module.shortLabel} (ATSP4 • ATIIA ${module.ecuAddress})", "4", module.headerHex, "SLOW", module.ecuAddress),
        )
      }

    var lastFailure = ""
    for ((idx, candidate) in candidates.withIndex()) {
      if (idx > 0) {
        val rPc = runRawLocked(transport, "ATPC", tMs)
        log.add("> ATPC\n$rPc")
        delay(120)
      }

      val rSp = runRawLocked(transport, "ATSP${candidate.protocolCode}", tMs)
      log.add("> ATSP${candidate.protocolCode} [${candidate.label}]\n$rSp")
      delay(80)

      if (candidate.protocolCode == "5" || candidate.protocolCode == "4") {
        val rIb = runRawLocked(transport, "ATIB10", tMs)
        log.add("> ATIB10\n$rIb")
      }
      runRawLocked(transport, "ATAL", tMs)
      if (candidate.initKind != "CAN") {
        runRawLocked(transport, "ATSW 00", tMs)
      }
      runRawLocked(transport, "ATST 64", tMs)

      if (candidate.initAddr != null) {
        val rIia = runRawLocked(transport, "ATIIA ${candidate.initAddr}", tMs)
        log.add("> ATIIA ${candidate.initAddr}\n$rIia")
      }

      val rSh = runRawLocked(transport, "ATSH ${candidate.headerHex}", tMs)
      log.add("> ATSH ${candidate.headerHex}\n$rSh")

      var initDetail = ""
      var busInitOk = false
      if (candidate.initKind == "FAST") {
        val rAtfi = runRawLocked(transport, "ATFI", currentConfig.timeoutMs.coerceAtLeast(4500L))
        log.add("> ATFI\n$rAtfi")
        initDetail = "ATFI=$rAtfi, "
        busInitOk = rAtfi.contains("OK", ignoreCase = true) && !rAtfi.contains("ERROR", ignoreCase = true)
      } else if (candidate.initKind == "SLOW") {
        val rAtsi = runRawLocked(transport, "ATSI", currentConfig.timeoutMs.coerceAtLeast(5000L))
        log.add("> ATSI\n$rAtsi")
        initDetail = "ATSI=$rAtsi, "
        busInitOk = rAtsi.contains("OK", ignoreCase = true) && !rAtsi.contains("ERROR", ignoreCase = true)
      }

      val cmdTimeout = if (candidate.initKind == "SLOW") currentConfig.timeoutMs.coerceAtLeast(5000L) else tMs
      val r10C0 = runRawLocked(transport, "10 C0", cmdTimeout)
      log.add("> 10 C0\n$r10C0")
      if (r10C0.contains("BUS INIT: OK", ignoreCase = true)) {
        busInitOk = true
      }
      val sessionBytes = DtcHexDecoder.extractHexBytes(r10C0)
      val hasPositive50 = NissanConsultKLineParser.isSessionStarted(r10C0) || sessionBytes.contains(0x50)
      if (hasPositive50) {
        consultPollFlavor = ConsultPollFlavor.CONSULT_2101
        activeConsultStrategyLabel = candidate.label
        return log
      }

      val ecuRepliedOnWire =
        busInitOk || sessionBytes.contains(0x7F) || r10C0.contains("7F", ignoreCase = true)

      if (module == NissanConsultModule.ECM) {
        val probe2101 = runRawLocked(transport, "21 01", cmdTimeout)
        log.add("> 21 01 (probe)\n$probe2101")
        if (NissanConsultKLineParser.parseLiveData2101(probe2101) != null) {
          consultPollFlavor = ConsultPollFlavor.CONSULT_2101
          activeConsultStrategyLabel = candidate.label
          return log
        }

        if (ecuRepliedOnWire) {
          val r0100 = runRawLocked(transport, "0100", cmdTimeout)
          log.add("> 0100 [KWP Header ${candidate.headerHex}]\n$r0100")
          val sup00 = DtcHexDecoder.parseSupportedPids(r0100, 0x00)
          val ok0100 = sup00.isNotEmpty() || (DtcHexDecoder.cleanErrorOrNull(r0100) == null && r0100.contains("41"))
          val r010C = if (!ok0100) runRawLocked(transport, "010C", cmdTimeout) else ""
          if (r010C.isNotEmpty()) log.add("> 010C [KWP Header ${candidate.headerHex}]\n$r010C")
          val ok010c = r010C.isNotEmpty() && DtcHexDecoder.parsePidValue(ObdPid.RPM, r010C) != null

          if (ok0100 || ok010c) {
            consultPollFlavor = ConsultPollFlavor.KWP_8110FC_MODE01
            activeConsultStrategyLabel = "${candidate.label} • Mode 01"
            return log
          }

          if (candidate.initKind != "CAN" && candidate.headerHex != "81 10 F1") {
            val rShF1 = runRawLocked(transport, "ATSH 81 10 F1", cmdTimeout)
            log.add("> ATSH 81 10 F1\n$rShF1")
            val r0100F1 = runRawLocked(transport, "0100", cmdTimeout)
            log.add("> 0100 [KWP Header 81 10 F1]\n$r0100F1")
            val supF1 = DtcHexDecoder.parseSupportedPids(r0100F1, 0x00)
            val okF1 = supF1.isNotEmpty() || (DtcHexDecoder.cleanErrorOrNull(r0100F1) == null && r0100F1.contains("41"))
            val r010CF1 = if (!okF1) runRawLocked(transport, "010C", cmdTimeout) else ""
            if (r010CF1.isNotEmpty()) log.add("> 010C [KWP Header 81 10 F1]\n$r010CF1")
            val ok010cF1 = r010CF1.isNotEmpty() && DtcHexDecoder.parsePidValue(ObdPid.RPM, r010CF1) != null
            if (okF1 || ok010cF1) {
              consultPollFlavor = ConsultPollFlavor.KWP_8110FC_MODE01
              activeConsultStrategyLabel = "Nissan K-Line (ATSP5 • 81 10 F1 • Mode 01)"
              return log
            }
            runRawLocked(transport, "ATSH ${candidate.headerHex}", cmdTimeout)
          }

          val r1081 = runRawLocked(transport, "10 81", cmdTimeout)
          log.add("> 10 81\n$r1081")
          if (NissanConsultKLineParser.isSessionStarted(r1081) || DtcHexDecoder.extractHexBytes(r1081).contains(0x50)) {
            val probeAfter81 = runRawLocked(transport, "21 01", cmdTimeout)
            log.add("> 21 01 (post 10 81)\n$probeAfter81")
            if (NissanConsultKLineParser.parseLiveData2101(probeAfter81) != null) {
              consultPollFlavor = ConsultPollFlavor.CONSULT_2101
              activeConsultStrategyLabel = "${candidate.label} (10 81)"
              return log
            }
          }

          // Probe Nissan KWP2000 Service 0x22 (`22 11 01 04 01` -> `62 11 01 <ect>`)
          val r221101 = runRawLocked(transport, "22 11 01 04 01", cmdTimeout)
          log.add("> 22 11 01 04 01\n$r221101")
          val r221101Bytes = NissanConsultKLineParser.parseMode22Bytes(r221101, 0x11, 0x01)
          if (r221101Bytes != null) {
            discoverMode22RegistersLocked(transport, cmdTimeout, log, r221101Bytes)
            consultPollFlavor = ConsultPollFlavor.CONSULT_MODE22
            activeConsultStrategyLabel = "${candidate.label} • Service 22"
            return log
          }

          val r1A80 = runRawLocked(transport, "1A 80", cmdTimeout)
          log.add("> 1A 80\n$r1A80")

          if (busInitOk && r10C0.contains("7F", ignoreCase = true)) {
            throw IllegalStateException(
              "K-Line terhubung (BUS INIT: OK pada ${candidate.label}), namun ECU menolak 10 C0 ($r10C0) & 0100 ($r0100). Cek Log Koneksi.",
            )
          }
        }
      } else if (busInitOk && (r10C0.contains("7F", ignoreCase = true) || sessionBytes.contains(0x7F))) {
        // Non-ECM modules (TCM/ABS) may already accept KWP2000 DTC/diagnostic requests after ATFI without 10 C0
        activeConsultStrategyLabel = candidate.label
        return log
      }
      lastFailure = "${candidate.label}: ${initDetail}10 C0=$r10C0"
    }
    throw IllegalStateException("ECU ${module.shortLabel} belum merespons CONSULT-II ($lastFailure)")
  }

  private suspend fun discoverMode22RegistersLocked(
    transport: ElmTransport,
    timeoutMs: Long,
    log: MutableList<String>,
    initial1101Bytes: List<Int>,
  ) {
    val probeTimeout = timeoutMs.coerceIn(1400L, 2200L)
    val rawPositive = linkedMapOf<Int, Pair<String, List<Int>>>()
    // 11 01 was already confirmed by the caller
    rawPositive[0x1101] = "22 11 01 04 01" to initial1101Bytes

    // Use ultra-fast ELM327 timeout during CID discovery, then restore ATST 28 for live polling
    runRawLocked(transport, "ATST 18", probeTimeout)
    try {
      suspend fun probeCid(idHi: Int, idLo: Int, suffix: String = "04 01"): Int {
        val cmd =
          if (suffix.isBlank()) String.format(Locale.US, "22 %02X %02X", idHi, idLo)
          else String.format(Locale.US, "22 %02X %02X %s", idHi, idLo, suffix)
        val resp = runRawLocked(transport, cmd, probeTimeout)
        log.add("> $cmd\n$resp")
        val bytes = NissanConsultKLineParser.parseMode22Bytes(resp, idHi, idLo)
        if (bytes != null) {
          rawPositive[(idHi shl 8) or idLo] = cmd to bytes
          return 1 // positive
        }
        return if (resp.contains("7F", ignoreCase = true)) 0 else -1 // 0 = fast NRC, -1 = timeout/NO DATA
      }

      // 1. Check if ECU exposes standard SAE PIDs wrapped under Mode 22 F4xx or 01xx
      var wrappedPrefixHi: Int? = null
      for (prefix in listOf(0xF4, 0x01)) {
        if (probeCid(prefix, 0x04) > 0) {
          wrappedPrefixHi = prefix
          break
        }
      }
      if (wrappedPrefixHi != null) {
        val saePids =
          listOf(
            0x0C, 0x0D, 0x05, 0x11, 0x10, 0x0F, 0x0B, 0x06, 0x07, 0x14, 0x0A, 0x42,
          )
        var saeTimeouts = 0
        for (pidNum in saePids) {
          if (saeTimeouts >= 5) break
          val res = probeCid(wrappedPrefixHi, pidNum)
          saeTimeouts = if (res < 0) saeTimeouts + 1 else 0
        }
      }

      // 2. Auto-detect suffix format for 11xx (after 11 01) and 12xx (`04 01` vs `04 02` vs `01 01` vs no suffix)
      var suffix11 = "04 01"
      if (probeCid(0x11, 0x02, "04 01") <= 0) {
        for (alt in listOf("04 02", "01 01", "")) {
          if (probeCid(0x11, 0x02, alt) > 0) {
            suffix11 = alt
            break
          }
        }
      }

      var suffix12 = "04 01"
      if (probeCid(0x12, 0x01, "04 01") <= 0) {
        for (alt in listOf("04 02", "01 01", "")) {
          if (probeCid(0x12, 0x01, alt) > 0) {
            suffix12 = alt
            break
          }
        }
      }

      // 3. Sweep 0x1103..0x115F (EconTool primary 1-byte sensor bank)
      var timeouts11 = 0
      for (lo in 0x03..0x5F) {
        if (timeouts11 >= 10) break
        val res = probeCid(0x11, lo, suffix11)
        timeouts11 = if (res < 0) timeouts11 + 1 else 0
      }

      // 4. Sweep 0x1202..0x123F (EconTool 2-byte / high-res bank: MAF, Fuel, TPS, APP, A/F Alpha)
      var timeouts12 = 0
      for (lo in 0x02..0x3F) {
        if (timeouts12 >= 10) break
        val res = probeCid(0x12, lo, suffix12)
        timeouts12 = if (res < 0) timeouts12 + 1 else 0
      }

      // 5. Sweep 0x1301..0x1318 (EconTool digital switches / bitflags bank)
      var timeouts13 = 0
      for (lo in 0x01..0x18) {
        if (timeouts13 >= 5) break
        val res = probeCid(0x13, lo, suffix11)
        timeouts13 = if (res < 0) timeouts13 + 1 else 0
      }

      // 6. Sweep 0x1401..0x1420 (extended Nissan sensors)
      var timeouts14 = 0
      for (lo in 0x01..0x20) {
        if (timeouts14 >= 5) break
        val res = probeCid(0x14, lo, suffix11)
        timeouts14 = if (res < 0) timeouts14 + 1 else 0
      }

      // 7. Sweep 0x1501..0x1510 (auxiliary VTC / evap / target idle registers)
      var timeouts15 = 0
      for (lo in 0x01..0x10) {
        if (timeouts15 >= 3) break
        val res = probeCid(0x15, lo, suffix11)
        timeouts15 = if (res < 0) timeouts15 + 1 else 0
      }
    } finally {
      runRawLocked(transport, "ATST 28", probeTimeout)
    }

    val regs = mutableListOf<Mode22Register>()
    val assignedPids = mutableSetOf<ObdPid>()
    val assignedKeys = mutableSetOf<Int>()

    fun addReg(idHi: Int, idLo: Int, kind: String, pid: ObdPid?, isPrimary: Boolean) {
      val key = (idHi shl 8) or idLo
      val entry = rawPositive[key] ?: return
      if (pid != null && !assignedPids.add(pid)) return
      assignedKeys.add(key)
      regs.add(Mode22Register(entry.first, idHi, idLo, kind, pid, isPrimary))
    }

    // Tier 0 Fast Live Gauges (max 4): RPM, SPEED, MAF, THROTTLE
    addReg(0x12, 0x01, "RPM", ObdPid.RPM, isPrimary = true)
    addReg(0x11, 0x02, "SPEED", ObdPid.SPEED, isPrimary = true)
    addReg(0x12, 0x02, "MAF", ObdPid.MAF, isPrimary = true)

    val tpsCand = listOf(0x1205, 0x110B, 0x110E, 0x110D, 0x1206).firstOrNull { rawPositive.containsKey(it) }
    if (tpsCand != null) {
      addReg(tpsCand ushr 8, tpsCand and 0xFF, "THROTTLE", ObdPid.THROTTLE, isPrimary = true)
    }

    // Core slow-changing gauges (promote ECT if fewer than 3 primary gauges)
    val promoteEct = regs.count { it.isPrimary } < 3
    addReg(0x11, 0x01, "ECT", ObdPid.COOLANT, isPrimary = promoteEct)
    addReg(0x11, 0x03, "BATTERY", ObdPid.ECU_VOLTAGE, isPrimary = false)

    // Wrapped SAE PIDs if ECU answered 22 F4 xx / 22 01 xx
    val f4Key = rawPositive.keys.firstOrNull { (it ushr 8) == 0xF4 || (it ushr 8) == 0x01 }
    val wrappedPrefixHi = f4Key?.let { it ushr 8 }
    if (wrappedPrefixHi != null) {
      val sKind = if (wrappedPrefixHi == 0xF4) "SAE_F4" else "SAE_01"
      addReg(wrappedPrefixHi, 0x0C, sKind, ObdPid.RPM, isPrimary = true)
      addReg(wrappedPrefixHi, 0x0D, sKind, ObdPid.SPEED, isPrimary = true)
      addReg(wrappedPrefixHi, 0x11, sKind, ObdPid.THROTTLE, isPrimary = true)
      addReg(wrappedPrefixHi, 0x10, sKind, ObdPid.MAF, isPrimary = true)
      addReg(wrappedPrefixHi, 0x05, sKind, ObdPid.COOLANT, isPrimary = false)
      addReg(wrappedPrefixHi, 0x04, sKind, ObdPid.ENGINE_LOAD, isPrimary = false)
      addReg(wrappedPrefixHi, 0x0F, sKind, ObdPid.IAT, isPrimary = false)
      addReg(wrappedPrefixHi, 0x0B, sKind, ObdPid.MAP, isPrimary = false)
      addReg(wrappedPrefixHi, 0x06, sKind, ObdPid.STFT, isPrimary = false)
      addReg(wrappedPrefixHi, 0x07, sKind, ObdPid.LTFT, isPrimary = false)
      addReg(wrappedPrefixHi, 0x14, sKind, ObdPid.O2_B1S1, isPrimary = false)
      addReg(wrappedPrefixHi, 0x0E, sKind, ObdPid.IGNITION_TIMING, isPrimary = false)
      addReg(wrappedPrefixHi, 0x0A, sKind, ObdPid.FUEL_PRESSURE, isPrimary = false)
      addReg(wrappedPrefixHi, 0x42, sKind, ObdPid.ECU_VOLTAGE, isPrimary = false)
    }

    // Ignition Timing (11 04) & IACV-AAC Valve (11 05) — do NOT steal 11 04 for IAT
    addReg(0x11, 0x04, "TIMING", ObdPid.IGNITION_TIMING, isPrimary = false)
    addReg(0x11, 0x05, "IACV", null, isPrimary = false)

    // IAT: prefer 11 06 (INT/A TEMP SE) -> 11 07 -> 11 11 -> 11 12 -> 11 21
    val iatCand =
      listOf(0x1106, 0x1107, 0x1111, 0x1112, 0x1121).firstOrNull { key ->
        val bytes = rawPositive[key]?.second
        bytes != null && (bytes[0] - 50) in -25..95
      }
    if (iatCand != null) {
      addReg(iatCand ushr 8, iatCand and 0xFF, "IAT", ObdPid.IAT, isPrimary = false)
    }

    // Base Fuel Schedule (12 03) & Injector Pulse Width (12 04)
    val hasPrimaryLoadCid = rawPositive.containsKey(0x110C) || rawPositive.containsKey(0x111A)
    if (hasPrimaryLoadCid) {
      addReg(0x12, 0x03, "BASE_FUEL", null, isPrimary = false)
      addReg(0x12, 0x04, "INJ_PULSE", null, isPrimary = false)
    }

    // Engine Load: 11 0C (CAL/LD VALUE) -> 11 1A -> 12 03 -> 12 04
    val loadCand = listOf(0x110C, 0x111A, 0x1203, 0x1204).firstOrNull { rawPositive.containsKey(it) && !assignedKeys.contains(it) }
    if (loadCand != null) {
      addReg(loadCand ushr 8, loadCand and 0xFF, "LOAD", ObdPid.ENGINE_LOAD, isPrimary = false)
    }
    if (!hasPrimaryLoadCid) {
      if (!assignedKeys.contains(0x1203)) addReg(0x12, 0x03, "BASE_FUEL", null, isPrimary = false)
      if (!assignedKeys.contains(0x1204)) addReg(0x12, 0x04, "INJ_PULSE", null, isPrimary = false)
    }

    // O2 B1S1: 11 08 -> 12 07
    val o2Cand = listOf(0x1108, 0x1207).firstOrNull { rawPositive.containsKey(it) && !assignedKeys.contains(it) }
    if (o2Cand != null) {
      addReg(o2Cand ushr 8, o2Cand and 0xFF, "O2", ObdPid.O2_B1S1, isPrimary = false)
    }

    // STFT / LTFT / O2_B1S2
    val has110A = rawPositive.containsKey(0x110A)
    val has110B = rawPositive.containsKey(0x110B) && !assignedKeys.contains(0x110B)
    if (has110A && has110B) {
      addReg(0x11, 0x09, "O2_B1S2", null, isPrimary = false)
      addReg(0x11, 0x0A, "STFT", ObdPid.STFT, isPrimary = false)
      addReg(0x11, 0x0B, "LTFT", ObdPid.LTFT, isPrimary = false)
    } else {
      val stftCand = listOf(0x1109, 0x110A, 0x1208).firstOrNull { rawPositive.containsKey(it) && !assignedKeys.contains(it) }
      if (stftCand != null) {
        addReg(stftCand ushr 8, stftCand and 0xFF, "STFT", ObdPid.STFT, isPrimary = false)
      }
      val ltftCand = listOf(0x110A, 0x110B, 0x1209).firstOrNull { rawPositive.containsKey(it) && !assignedKeys.contains(it) }
      if (ltftCand != null) {
        addReg(ltftCand ushr 8, ltftCand and 0xFF, "LTFT", ObdPid.LTFT, isPrimary = false)
      }
    }

    // EconTool Nissan duty & voltage channels if unassigned
    if (!assignedKeys.contains(0x110D)) addReg(0x11, 0x0D, "PURGE_CV", null, isPrimary = false)
    val mapCand = listOf(0x110F, 0x1110, 0x120B).firstOrNull { rawPositive.containsKey(it) && !assignedKeys.contains(it) }
    if (mapCand != null) {
      addReg(mapCand ushr 8, mapCand and 0xFF, "MAP", ObdPid.MAP, isPrimary = false)
    }
    if (!assignedKeys.contains(0x1110)) addReg(0x11, 0x10, "ALT_DUTY", null, isPrimary = false)
    if (!assignedKeys.contains(0x1206)) addReg(0x12, 0x06, "TPS2_VOLT", null, isPrimary = false)
    if (!assignedKeys.contains(0x1207)) addReg(0x12, 0x07, "APP1_VOLT", null, isPrimary = false)
    if (!assignedKeys.contains(0x1208)) addReg(0x12, 0x08, "APP2_VOLT", null, isPrimary = false)

    // Digital switches / status bitmasks (0x1301..0x1318)
    for (key in rawPositive.keys) {
      if ((key ushr 8) == 0x13 && !assignedKeys.contains(key)) {
        addReg(key ushr 8, key and 0xFF, "SWITCH_13", null, isPrimary = false)
      }
    }

    // Register ALL remaining positive 62 xx yy CIDs so ZERO responding ECU sensors are ever dropped
    for ((key, _) in rawPositive) {
      if (!assignedKeys.contains(key)) {
        addReg(key ushr 8, key and 0xFF, "RAW_CID", null, isPrimary = false)
      }
    }

    // Query EconTool ECU Identification (1A 81 / 1A 90 / 1A 91 / 1A 80 / 1A 87)
    var foundEcuId: String? = null
    for (localId in listOf(0x81, 0x90, 0x91, 0x80, 0x87)) {
      val cmd1A = String.format(Locale.US, "1A %02X", localId)
      val r1A = runRawLocked(transport, cmd1A, probeTimeout)
      log.add("> $cmd1A\n$r1A")
      val parsedId = NissanConsultKLineParser.parseEcuId1A(r1A, localId)
      if (!parsedId.isNullOrBlank()) {
        foundEcuId = parsedId
        break
      }
    }
    activeEcuPartNumber = foundEcuId

    val cidSummary =
      rawPositive.entries.joinToString(", ") { (key, pair) ->
        val hexBytes = pair.second.joinToString("") { b -> String.format(Locale.US, "%02X", b) }
        String.format(Locale.US, "%04X=%s", key, hexBytes)
      }
    activeMode22DiscoveredSummary = cidSummary
    activeMode22Regs = regs
    secondaryRegCursor = 0
    appendLog("ECU PART (1A): ${foundEcuId ?: "Tidak tersedia"} | SERVICE 22 CID (${rawPositive.size}): $cidSummary")
    appendLog("SERVICE 22 AKTIF (${regs.size}): ${regs.joinToString { "${it.kind}[${String.format(Locale.US, "%02X%02X", it.idHi, it.idLo)}]" }}")
  }

  /**
   * Public user-triggered sweep of all Nissan Service 22 sensors & 1A ECU IDs.
   */
  suspend fun rescanNissanSensors(): Result<Int> {
    val transport = activeTransport ?: return Result.failure(IllegalStateException("Adaptor ELM327 belum terhubung."))
    pollingJob?.cancel()
    return try {
      var discoveredCount = 0
      commandMutex.withLock {
        val log = mutableListOf<String>()
        if (!isConsultSessionActive || currentConsultModule != NissanConsultModule.ECM) {
          log.addAll(initConsultModuleLocked(transport, NissanConsultModule.ECM))
          isConsultSessionActive = true
          currentConsultModule = NissanConsultModule.ECM
        }
        val tMs = currentConfig.timeoutMs.coerceAtLeast(2500L)
        if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22 || currentConfig.protocol == ElmProtocol.NISSAN_CONSULT_II) {
          val r221101 = runRawLocked(transport, "22 11 01 04 01", tMs)
          val bytes1101 = NissanConsultKLineParser.parseMode22Bytes(r221101, 0x11, 0x01)
          if (bytes1101 != null) {
            activeExtraMetrics.clear()
            discoverMode22RegistersLocked(transport, tMs, log, bytes1101)
            consultPollFlavor = ConsultPollFlavor.CONSULT_MODE22
            val polled = _telemetry.value.samples.toMutableMap()
            pollMode22SamplesLocked(transport, tMs, polled, cycleCounter = 0)
            val now = System.currentTimeMillis()
            val m22Pids = activeMode22SupportedPids()
            discoveredCount = activeMode22Regs.size
            _telemetry.update { prev ->
              prev.copy(
                samples = pruneStale(polled, now),
                supportedPids = prev.supportedPids + m22Pids,
                extraMetrics = activeExtraMetrics.toMap(),
                service22Summary = activeMode22DiscoveredSummary ?: prev.service22Summary,
                ecuPartNumber = activeEcuPartNumber ?: prev.ecuPartNumber,
                connectionStatus = ConnectionStatus.ECU_CONNECTED,
                lastError = null,
              )
            }
          } else {
            return Result.failure(IllegalStateException("ECU tidak merespons Service 22 11 01 ($r221101)."))
          }
        } else {
          return Result.failure(IllegalStateException("Pemindaian Service 22 membutuhkan sesi Nissan CONSULT-II aktif."))
        }
      }
      if (isForegrounded && transport.isConnected()) {
        startPollingLoop()
      }
      Result.success(discoveredCount)
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      if (isForegrounded && transport.isConnected()) {
        startPollingLoop()
      }
      Result.failure(e)
    }
  }

  private suspend fun pollMode22SamplesLocked(
    transport: ElmTransport,
    timeoutMs: Long,
    updatedSamples: MutableMap<ObdPid, PidSample>,
    cycleCounter: Int = 0,
  ): ConsultLiveData2101? {
    val allRegs =
      activeMode22Regs.ifEmpty {
        listOf(Mode22Register("22 11 01 04 01", 0x11, 0x01, "ECT", ObdPid.COOLANT, isPrimary = true))
      }
    val priorityPids = priorityDashboardGauges.mapNotNull { it.linkedPid }.toSet()
    val priorityExtraKinds =
      priorityDashboardGauges
        .mapNotNull { g ->
          when (g) {
            DashboardGaugeId.IGN_TIMING -> "TIMING"
            DashboardGaugeId.IACV -> "IACV"
            DashboardGaugeId.INJ_PULSE -> "INJ_PULSE"
            DashboardGaugeId.BASE_FUEL -> "BASE_FUEL"
            DashboardGaugeId.TPS1_VOLT -> "THROTTLE"
            DashboardGaugeId.MAF_VOLT -> "MAF"
            DashboardGaugeId.APP1_VOLT -> "APP1_VOLT"
            DashboardGaugeId.ALT_DUTY -> "ALT_DUTY"
            DashboardGaugeId.PURGE_CV -> "PURGE_CV"
            else -> null
          }
        }.toSet()
    val primaryRegs =
      allRegs.filter {
        it.isPrimary ||
          (it.obdPid != null && it.obdPid in priorityPids) ||
          it.kind in priorityExtraKinds
      }
    val secondaryRegs = allRegs.filter { it !in primaryRegs }
    val regsToPoll =
      if (cycleCounter == 0 || secondaryRegs.isEmpty()) {
        allRegs
      } else {
        val rot = mutableListOf<Mode22Register>()
        val takeCount = minOf(2, secondaryRegs.size)
        for (k in 0 until takeCount) {
          rot.add(secondaryRegs[(secondaryRegCursor + k) % secondaryRegs.size])
        }
        secondaryRegCursor = (secondaryRegCursor + takeCount) % secondaryRegs.size
        primaryRegs + rot
      }

    var ect: Double? = updatedSamples[ObdPid.COOLANT]?.value
    var rpm: Double? = updatedSamples[ObdPid.RPM]?.value
    var speed: Double? = updatedSamples[ObdPid.SPEED]?.value
    var batt: Double? = updatedSamples[ObdPid.ECU_VOLTAGE]?.value
    var iat: Double? = updatedSamples[ObdPid.IAT]?.value
    var throttle: Double? = updatedSamples[ObdPid.THROTTLE]?.value
    var load: Double? = updatedSamples[ObdPid.ENGINE_LOAD]?.value
    var maf: Double? = updatedSamples[ObdPid.MAF]?.value
    var stft: Double? = updatedSamples[ObdPid.STFT]?.value
    var ltft: Double? = updatedSamples[ObdPid.LTFT]?.value
    var o2: Double? = updatedSamples[ObdPid.O2_B1S1]?.value
    var mapKpa: Double? = updatedSamples[ObdPid.MAP]?.value
    var timingDeg: Double? = activeExtraMetrics["IGN_TIMING"]?.formattedValue?.substringBefore("°")?.toDoubleOrNull()
    var iacvPct: Double? = activeExtraMetrics["IACV_AAC"]?.formattedValue?.substringBefore(" ")?.toDoubleOrNull()
    var injPulseMs: Double? = activeExtraMetrics["INJ_PULSE"]?.formattedValue?.substringBefore(" ")?.toDoubleOrNull()
    var baseFuelMs: Double? = activeExtraMetrics["BASE_FUEL"]?.formattedValue?.substringBefore(" ")?.toDoubleOrNull()
    var o2B1S2V: Double? = activeExtraMetrics["O2_B1S2"]?.formattedValue?.substringBefore(" ")?.toDoubleOrNull()
    var anyParsedThisCycle = false
    val rawList = mutableListOf<String>()

    for (reg in regsToPoll) {
      val raw = transport.sendCommand(reg.cmd, timeoutMs)
      val now = System.currentTimeMillis()
      val cidHex = String.format(Locale.US, "%02X%02X", reg.idHi, reg.idLo)
      when (reg.kind) {
        "ECT" -> {
          NissanConsultKLineParser.parseMode22Coolant(raw, reg.idHi, reg.idLo)?.let {
            ect = it
            updatedSamples[ObdPid.COOLANT] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "RPM" -> {
          NissanConsultKLineParser.parseMode22Rpm(raw, reg.idHi, reg.idLo)?.let {
            rpm = it
            updatedSamples[ObdPid.RPM] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "SPEED" -> {
          NissanConsultKLineParser.parseMode22Speed(raw, reg.idHi, reg.idLo)?.let {
            speed = it
            updatedSamples[ObdPid.SPEED] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "BATTERY" -> {
          NissanConsultKLineParser.parseMode22Battery(raw, reg.idHi, reg.idLo)?.let {
            batt = it
            updatedSamples[ObdPid.ECU_VOLTAGE] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "IAT" -> {
          NissanConsultKLineParser.parseMode22Iat(raw, reg.idHi, reg.idLo)?.let {
            iat = it
            updatedSamples[ObdPid.IAT] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "TIMING" -> {
          NissanConsultKLineParser.parseMode22IgnitionTiming(raw, reg.idHi, reg.idLo)?.let {
            timingDeg = it
            updatedSamples[ObdPid.IGNITION_TIMING] = PidSample(it, now)
            activeExtraMetrics["IGN_TIMING"] =
              ConsultExtraSensor("IGN_TIMING", cidHex, "Timing Pengapian", String.format(Locale.US, "%.0f° BTDC", it), raw, it)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "IACV" -> {
          NissanConsultKLineParser.parseMode22Iacv(raw, reg.idHi, reg.idLo)?.let {
            iacvPct = it
            activeExtraMetrics["IACV_AAC"] =
              ConsultExtraSensor("IACV_AAC", cidHex, "Katup Idle (IACV/AAC)", String.format(Locale.US, "%.1f %%", it), raw, it)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "BASE_FUEL" -> {
          NissanConsultKLineParser.parseMode22PulseMs(raw, reg.idHi, reg.idLo)?.let {
            baseFuelMs = it
            activeExtraMetrics["BASE_FUEL"] =
              ConsultExtraSensor("BASE_FUEL", cidHex, "Base Fuel Schedule", String.format(Locale.US, "%.2f ms", it), raw, it)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "INJ_PULSE" -> {
          NissanConsultKLineParser.parseMode22PulseMs(raw, reg.idHi, reg.idLo)?.let {
            injPulseMs = it
            activeExtraMetrics["INJ_PULSE"] =
              ConsultExtraSensor("INJ_PULSE", cidHex, "Injector Pulse B1", String.format(Locale.US, "%.2f ms", it), raw, it)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "O2_B1S2" -> {
          NissanConsultKLineParser.parseMode22O2(raw, reg.idHi, reg.idLo)?.let {
            o2B1S2V = it
            activeExtraMetrics["O2_B1S2"] =
              ConsultExtraSensor("O2_B1S2", cidHex, "Sensor O2 B1S2", String.format(Locale.US, "%.2f V", it), raw, it)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "THROTTLE" -> {
          NissanConsultKLineParser.parseMode22Throttle(raw, reg.idHi, reg.idLo)?.let {
            throttle = it
            updatedSamples[ObdPid.THROTTLE] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
          NissanConsultKLineParser.parseMode22Voltage5mV(raw, reg.idHi, reg.idLo)?.let { v ->
            activeExtraMetrics["TPS1_VOLT"] =
              ConsultExtraSensor("TPS1_VOLT", cidHex, "Tegangan TPS 1", String.format(Locale.US, "%.2f V", v), raw, v)
          }
        }
        "MAF" -> {
          NissanConsultKLineParser.parseMode22Maf(raw, reg.idHi, reg.idLo)?.let {
            maf = it
            updatedSamples[ObdPid.MAF] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
          NissanConsultKLineParser.parseMode22Voltage5mV(raw, reg.idHi, reg.idLo)?.let { v ->
            activeExtraMetrics["MAF_VOLT"] =
              ConsultExtraSensor("MAF_VOLT", cidHex, "Tegangan MAF", String.format(Locale.US, "%.2f V", v), raw, v)
          }
        }
        "PURGE_CV" -> {
          NissanConsultKLineParser.parseMode22PercentHalf(raw, reg.idHi, reg.idLo)?.let { pct ->
            activeExtraMetrics["PURGE_CV"] =
              ConsultExtraSensor("PURGE_CV", cidHex, "Purge EVAP Valve", String.format(Locale.US, "%.1f %%", pct), raw, pct)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "ALT_DUTY" -> {
          NissanConsultKLineParser.parseMode22PercentHalf(raw, reg.idHi, reg.idLo)?.let { pct ->
            activeExtraMetrics["ALT_DUTY"] =
              ConsultExtraSensor("ALT_DUTY", cidHex, "Duty Alternator", String.format(Locale.US, "%.1f %%", pct), raw, pct)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "TPS2_VOLT" -> {
          NissanConsultKLineParser.parseMode22Voltage5mV(raw, reg.idHi, reg.idLo)?.let { v ->
            activeExtraMetrics["TPS2_VOLT"] =
              ConsultExtraSensor("TPS2_VOLT", cidHex, "Tegangan TPS 2", String.format(Locale.US, "%.2f V", v), raw, v)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "APP1_VOLT" -> {
          NissanConsultKLineParser.parseMode22Voltage5mV(raw, reg.idHi, reg.idLo)?.let { v ->
            activeExtraMetrics["APP1_VOLT"] =
              ConsultExtraSensor("APP1_VOLT", cidHex, "Pedal Gas (APP 1)", String.format(Locale.US, "%.2f V", v), raw, v)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "APP2_VOLT" -> {
          NissanConsultKLineParser.parseMode22Voltage5mV(raw, reg.idHi, reg.idLo)?.let { v ->
            activeExtraMetrics["APP2_VOLT"] =
              ConsultExtraSensor("APP2_VOLT", cidHex, "Pedal Gas (APP 2)", String.format(Locale.US, "%.2f V", v), raw, v)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "SWITCH_13" -> {
          NissanConsultKLineParser.parseMode22SwitchBitmask(raw, reg.idHi, reg.idLo)?.let { (hexStr, bitSummary) ->
            val key = "SW_$cidHex"
            activeExtraMetrics[key] =
              ConsultExtraSensor(key, cidHex, "Switch Bitmask $cidHex", bitSummary, hexStr)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "LOAD" -> {
          NissanConsultKLineParser.parseMode22EngineLoad(raw, reg.idHi, reg.idLo)?.let {
            load = it
            updatedSamples[ObdPid.ENGINE_LOAD] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "STFT" -> {
          NissanConsultKLineParser.parseMode22FuelTrim(raw, reg.idHi, reg.idLo)?.let {
            stft = it
            updatedSamples[ObdPid.STFT] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "LTFT" -> {
          NissanConsultKLineParser.parseMode22FuelTrim(raw, reg.idHi, reg.idLo)?.let {
            ltft = it
            updatedSamples[ObdPid.LTFT] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "O2" -> {
          NissanConsultKLineParser.parseMode22O2(raw, reg.idHi, reg.idLo)?.let {
            o2 = it
            updatedSamples[ObdPid.O2_B1S1] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "MAP" -> {
          NissanConsultKLineParser.parseMode22Map(raw, reg.idHi, reg.idLo)?.let {
            mapKpa = it
            updatedSamples[ObdPid.MAP] = PidSample(it, now)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "RAW_CID" -> {
          NissanConsultKLineParser.parseMode22RawGeneric(raw, reg.idHi, reg.idLo)?.let { (hexStr, summary) ->
            val key = "CID_$cidHex"
            activeExtraMetrics[key] =
              ConsultExtraSensor(key, cidHex, "Sensor CID $cidHex", summary, hexStr)
            anyParsedThisCycle = true
            rawList.add("${reg.cmd}->$raw")
          }
        }
        "SAE_F4", "SAE_01" -> {
          val targetPid = reg.obdPid
          if (targetPid != null) {
            NissanConsultKLineParser.parseMode22WrappedObdPid(targetPid, raw, reg.idHi)?.let { valParsed ->
              updatedSamples[targetPid] = PidSample(valParsed, now)
              anyParsedThisCycle = true
              when (targetPid) {
                ObdPid.COOLANT -> ect = valParsed
                ObdPid.RPM -> rpm = valParsed
                ObdPid.SPEED -> speed = valParsed
                ObdPid.ECU_VOLTAGE -> batt = valParsed
                ObdPid.IAT -> iat = valParsed
                ObdPid.THROTTLE -> throttle = valParsed
                ObdPid.ENGINE_LOAD -> load = valParsed
                ObdPid.MAF -> maf = valParsed
                ObdPid.STFT -> stft = valParsed
                ObdPid.LTFT -> ltft = valParsed
                ObdPid.O2_B1S1 -> o2 = valParsed
                ObdPid.IGNITION_TIMING -> timingDeg = valParsed
                ObdPid.MAP -> mapKpa = valParsed
                else -> Unit
              }
              rawList.add("${reg.cmd}->$raw")
            }
          }
        }
      }
    }
    if (!anyParsedThisCycle) {
      return null
    }
    val rawCidMap =
      activeExtraMetrics.entries
        .filter { it.key.startsWith("CID_") || it.key.startsWith("SW_") }
        .associate { it.value.cidHex to it.value.formattedValue }
    return ConsultLiveData2101(
      rpm = rpm,
      coolantTempC = ect,
      batteryVoltageV = batt,
      speedKmh = speed,
      rawHex = rawList.joinToString(" | "),
      iatTempC = iat,
      throttlePct = throttle,
      engineLoadPct = load,
      mafGs = maf,
      stftPct = stft,
      ltftPct = ltft,
      o2B1S1V = o2,
      mapKpa = mapKpa,
      ignitionTimingDeg = timingDeg,
      iacvPct = iacvPct,
      injPulseMs = injPulseMs,
      baseFuelMs = baseFuelMs,
      o2B1S2V = o2B1S2V,
      rawCidValues = rawCidMap,
      discoveredCidSummary = activeMode22DiscoveredSummary,
      ecuPartNumber = activeEcuPartNumber,
    )
  }

  private suspend fun readConsultSpeedCheckLocked(transport: ElmTransport): Double? {
    val tMs = currentConfig.timeoutMs.coerceAtLeast(3000L)
    if (consultPollFlavor == ConsultPollFlavor.CONSULT_MODE22) {
      val hasMode22Speed = activeMode22Regs.any { it.kind == "SPEED" }
      if (hasMode22Speed) {
        val raw = runRawLocked(transport, "22 11 02 04 01", tMs)
        NissanConsultKLineParser.parseMode22Speed(raw)?.let { return it }
      }
      val raw0d = runRawLocked(transport, "010D", tMs)
      return DtcHexDecoder.parsePidValue(ObdPid.SPEED, raw0d)
    }
    val raw21 = runRawLocked(transport, "21 01", tMs)
    return NissanConsultKLineParser.parseLiveData2101(raw21)?.speedKmh
  }

  private data class KwpDtcFallbackResult(
    val cmd: String,
    val raw: String,
    val parsed: Pair<Int, List<Pair<String, String>>>?,
    val pendingCodes: List<String> = emptyList(),
    val readiness: ReadinessInfo? = null,
  )

  private suspend fun readKwpDtcFallbackLocked(
    transport: ElmTransport,
    module: NissanConsultModule,
    extraLog: MutableList<String>? = null,
  ): KwpDtcFallbackResult {
    val tMs = currentConfig.timeoutMs.coerceAtLeast(3500L)
    var lastCmd = "18 00 FF 00"
    var lastRaw = ""
    var needsConsultReinit = false

    // Restore generous ELM327 P2 timeout (400 ms) so multi-frame DTC responses aren't truncated by ATST 28
    runRawLocked(transport, "ATST 64", tMs)

    suspend fun sendDtcCmd(cmd: String, tag: String): Pair<String, Pair<Int, List<Pair<String, String>>>?> {
      delay(30L)
      var raw = runRawLocked(transport, cmd, tMs)
      extraLog?.add("> $cmd [$tag]\n$raw")
      val bytes = DtcHexDecoder.extractHexBytes(raw)
      if (bytes.size >= 3 && bytes[0] == 0x7F && (bytes[2] == 0x21 || bytes[2] == 0x78)) {
        delay(260L)
        raw = runRawLocked(transport, cmd, tMs)
        extraLog?.add("> $cmd [$tag retry]\n$raw")
      }
      lastCmd = "$cmd [$tag]"
      lastRaw = raw
      return raw to NissanConsultKLineParser.parseKwpDtcAnyResponse(raw)
    }

    try {
      // Phase 1: Physical KWP2000 DTC services on active module header (e.g. 81 10 FC)
      val cmds =
        if (module == NissanConsultModule.ECM) {
          listOf(
            "18 00 FF 00",
            "18 02 FF 00",
            "18 01 FF 00",
            "18 03 FF 00",
            "18 00 FF FF",
            "18 02 FF FF",
            "18 00 01 00",
            "18 02 01 00",
            "18 00 FF",
            "18 02 FF",
            "18 00",
            "18 02",
            "13 FF 00",
            "13 01 00",
            "13 FF FF",
            "13 00 00",
            "13",
            "17 FF 00",
            "17 02 FF 00",
            "17 00 00",
            "19 02 FF",
            "03",
          )
        } else {
          listOf("18 00 FF 00", "18 02 FF 00", "18 02 FF FF", "18 00 00 00", "13 FF 00", "13", "17 FF 00", "17 FF FF")
        }

      for (cmd in cmds) {
        val (raw, parsed) = sendDtcCmd(cmd, module.shortLabel)
        if (parsed != null) {
          return KwpDtcFallbackResult(lastCmd, raw, parsed)
        }
      }

      if (module == NissanConsultModule.ECM) {
        // Phase 1b: Nissan ECUs may only allow 18/13 after switching session (10 81 default / 10 FA / 10 C0)
        for (sess in listOf("10 FA", "10 81", "10 C0")) {
          val rSess = runRawLocked(transport, sess, tMs)
          extraLog?.add("> $sess [${module.shortLabel}]\n$rSess")
          val sessBytes = DtcHexDecoder.extractHexBytes(rSess)
          if (sessBytes.contains(0x50)) {
            for (cmd in listOf("18 00 FF 00", "18 02 FF 00", "13 FF 00", "17 FF 00")) {
              val (raw, parsed) = sendDtcCmd(cmd, "${module.shortLabel} $sess")
              if (parsed != null) {
                return KwpDtcFallbackResult(lastCmd, raw, parsed)
              }
            }
          }
        }

        // Phase 2: Clean protocol/bus re-initialization for OBD-II Functional K-Line, ISO 9141, & CAN
        // (Simply changing ATSH without ATPC + ATFI/ATSI causes KWP2000 ECUs to ignore C1 33 F1 / 81 10 F1 with NO DATA!)
        data class FunctionalDtcAttempt(
          val name: String,
          val setupCmds: List<String>,
          val dtcCmds: List<String>,
          val readPendingAndReadiness: Boolean,
        )

        val funcAttempts =
          listOf(
            FunctionalDtcAttempt(
              name = "KWP Fast C1 33 F1",
              setupCmds = listOf("ATPC", "ATSP5", "ATIB10", "ATST 64", "ATSH C1 33 F1", "ATFI"),
              dtcCmds = listOf("03"),
              readPendingAndReadiness = true,
            ),
            FunctionalDtcAttempt(
              name = "KWP Fast C2 33 F1",
              setupCmds = listOf("ATPC", "ATSP5", "ATIB10", "ATST 64", "ATSH C2 33 F1", "ATFI"),
              dtcCmds = listOf("03"),
              readPendingAndReadiness = true,
            ),
            FunctionalDtcAttempt(
              name = "KWP Fast 81 10 F1",
              setupCmds = listOf("ATPC", "ATSP5", "ATIB10", "ATST 64", "ATSH 81 10 F1", "ATFI"),
              dtcCmds = listOf("18 00 FF 00", "18 02 FF 00", "13 FF 00", "03"),
              readPendingAndReadiness = false,
            ),
            FunctionalDtcAttempt(
              name = "KWP 5-Baud C1 33 F1",
              setupCmds = listOf("ATPC", "ATSP4", "ATIB10", "ATST 64", "ATIIA 33", "ATSH C1 33 F1", "ATSI"),
              dtcCmds = listOf("03"),
              readPendingAndReadiness = true,
            ),
            FunctionalDtcAttempt(
              name = "ISO 9141 68 6A F1",
              setupCmds = listOf("ATPC", "ATSP3", "ATST 64", "ATSH 68 6A F1", "ATSI"),
              dtcCmds = listOf("03"),
              readPendingAndReadiness = true,
            ),
            FunctionalDtcAttempt(
              name = "CAN 11-bit 7DF/7E0",
              setupCmds = listOf("ATPC", "ATSP6", "ATST 64", "ATSH 7DF"),
              dtcCmds = listOf("03"),
              readPendingAndReadiness = true,
            ),
            FunctionalDtcAttempt(
              name = "CAN 7E0 UDS/KWP",
              setupCmds = listOf("ATPC", "ATSP6", "ATST 64", "ATSH 7E0"),
              dtcCmds = listOf("03", "19 02 FF", "18 00 FF 00"),
              readPendingAndReadiness = false,
            ),
          )

        needsConsultReinit = true
        runRawLocked(transport, "82", 1200L) // Gracefully close physical 81 10 FC link before functional probe
        for (attempt in funcAttempts) {
          var initFailed = false
          for (sCmd in attempt.setupCmds) {
            val sResp = runRawLocked(transport, sCmd, tMs)
            extraLog?.add("> $sCmd [${attempt.name}]\n$sResp")
            if ((sCmd == "ATFI" || sCmd == "ATSI") && sResp.contains("ERROR", ignoreCase = true)) {
              initFailed = true
              break
            }
          }
          if (initFailed) continue

          for (dCmd in attempt.dtcCmds) {
            val (raw, parsed) = sendDtcCmd(dCmd, attempt.name)
            if (parsed != null) {
              var pendingList = emptyList<String>()
              var readinessInfo: ReadinessInfo? = null
              var combinedRaw = raw
              if (attempt.readPendingAndReadiness && dCmd == "03") {
                val r07 = runRawLocked(transport, "07", tMs)
                pendingList = DtcHexDecoder.parseDtcs(r07, 0x47)
                val r0101 = runRawLocked(transport, "0101", tMs)
                readinessInfo = DtcHexDecoder.parseReadiness(r0101)
                combinedRaw = "03: $raw\n07: $r07\n0101: $r0101"
              }
              return KwpDtcFallbackResult(lastCmd, combinedRaw, parsed, pendingList, readinessInfo)
            }
          }
        }
      }
    } finally {
      if (needsConsultReinit) {
        try {
          runRawLocked(transport, "ATPC", tMs)
          if (isUsingConsultPolling || consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01 || currentConfig.protocol == ElmProtocol.NISSAN_CONSULT_II) {
            initConsultModuleLocked(transport, module)
            isConsultSessionActive = true
            currentConsultModule = module
          } else {
            runRawLocked(transport, "ATD", tMs)
            runRawLocked(transport, "ATSP${currentConfig.protocol.atspCode}", tMs)
          }
        } catch (e: Exception) {
          if (e is CancellationException) throw e
        }
      }
      if (isUsingConsultPolling || consultPollFlavor == ConsultPollFlavor.KWP_8110FC_MODE01) {
        runRawLocked(transport, "ATST 28", tMs)
      }
    }
    return KwpDtcFallbackResult(lastCmd, lastRaw, null)
  }

  private suspend fun clearKwpDtcFallbackLocked(
    transport: ElmTransport,
    module: NissanConsultModule,
    extraLog: MutableList<String>? = null,
  ): Triple<String, String, Boolean> {
    val tMs = currentConfig.timeoutMs.coerceAtLeast(4000L)
    val cmds =
      if (module == NissanConsultModule.ECM) listOf("14 FF 00", "14 FF FF", "14 00 00", "14", "04")
      else listOf("14 FF 00", "14 FF FF", "14")
    var lastCmd = "14 FF 00"
    var lastRaw = ""
    for (cmd in cmds) {
      val raw = runRawLocked(transport, cmd, tMs)
      extraLog?.add("> $cmd [${module.shortLabel}]\n$raw")
      lastCmd = cmd
      lastRaw = raw
      if (NissanConsultKLineParser.isClearDtc54Confirmed(raw) || DtcHexDecoder.isMode04Confirmed(raw)) {
        return Triple(cmd, raw, true)
      }
    }
    return Triple(lastCmd, lastRaw, false)
  }

  /**
   * v0.4 Experimental read-only Nissan CONSULT-III (CAN 7E0) & CONSULT-II (K-Line 81 10 FC) probe.
   */
  suspend fun runExperimentalConsultProbe(): String {
    val transport = activeTransport ?: return "Adaptor belum terhubung."
    val sb = StringBuilder()
    sb.appendLine("=== UJI PROBE NISSAN CONSULT-III (CAN) & CONSULT-II (K-LINE) ===")
    sb.appendLine("Mode baca-saja: Tidak menghapus DTC, tidak mengubah coding, tidak menjalankan aktuator.")
    try {
      commandMutex.withLock {
        // 1. CAN Bus (ISO 15765-4) CONSULT-III ECM header 7E0 read-only probe
        val sp6 = transport.sendCommand("ATSP6", currentConfig.timeoutMs.coerceAtLeast(3000L))
        val shCan = transport.sendCommand("ATSH 7E0", currentConfig.timeoutMs.coerceAtLeast(2500L))
        val canVin = transport.sendCommand("0902", currentConfig.timeoutMs.coerceAtLeast(3500L))
        val canUdsDid = transport.sendCommand("22F190", currentConfig.timeoutMs.coerceAtLeast(3500L))
        sb.appendLine("[CAN Bus ISO 15765-4 / CONSULT-III]")
        sb.appendLine("ATSP6 -> $sp6 | ATSH 7E0 -> $shCan")
        sb.appendLine("Mode 09 PID 02 (VIN) -> $canVin")
        sb.appendLine("UDS ReadDID 22F190 -> $canUdsDid")

        // 2. K-Line (ISO 14230-4 KWP Fast) CONSULT-II header 81 10 FC read-only probe
        val sp5 = transport.sendCommand("ATSP5", currentConfig.timeoutMs.coerceAtLeast(3000L))
        val shKline = transport.sendCommand("ATSH 81 10 FC", currentConfig.timeoutMs.coerceAtLeast(3000L))
        val req1 = transport.sendCommand("1A80", currentConfig.timeoutMs.coerceAtLeast(4000L))
        val req2 = transport.sendCommand("2101", currentConfig.timeoutMs.coerceAtLeast(4000L))
        sb.appendLine("---")
        sb.appendLine("[K-Line ISO 14230-4 / CONSULT-II]")
        sb.appendLine("ATSP5 -> $sp5 | ATSH 81 10 FC -> $shKline")
        sb.appendLine("Permintaan baca 1 (1A80) -> $req1")
        sb.appendLine("Permintaan baca 2 (2101) -> $req2")

        // Restore default header and configured protocol
        transport.sendCommand("ATD", currentConfig.timeoutMs)
        transport.sendCommand("ATSP${currentConfig.protocol.atspCode}", currentConfig.timeoutMs)
      }
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      sb.appendLine("Terputus saat probe CONSULT: ${e.message}")
    }
    return sb.toString().trim()
  }

  private suspend fun runRawLocked(transport: ElmTransport, cmd: String, timeoutMs: Long): String {
    val resp = transport.sendCommand(cmd, timeoutMs)
    appendLog("> $cmd\n$resp")
    return resp
  }

  private fun appendLog(entry: String) {
    _terminalLogs.update { list -> (list + entry).takeLast(200) }
  }
}
