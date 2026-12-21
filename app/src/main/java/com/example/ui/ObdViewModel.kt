package com.example.ui

import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.KokpitObdApp
import com.example.data.dtc.DtcStatus
import com.example.data.dtc.TranslatedDtc
import com.example.data.local.AccentSchemePref
import com.example.data.local.AppPreferences
import com.example.data.local.BlackboxCaptureEntity
import com.example.data.local.DashboardGaugeId
import com.example.data.local.DashboardWidgetId
import com.example.data.local.FontFamilyPref
import com.example.data.local.FontSizePref
import com.example.data.local.FontWeightPref
import com.example.data.local.ScanHistoryEntity
import com.example.data.local.ServiceRecordEntity
import com.example.data.local.ThemeModePref
import com.example.data.local.TripRecordEntity
import com.example.data.local.VehicleEntity
import com.example.obd.BatterySample
import com.example.obd.BlackboxFrame
import com.example.obd.ConnectionMode
import com.example.obd.ConsultDtcItem
import com.example.obd.ConsultSessionState
import com.example.obd.ElmProtocol
import com.example.obd.ElmSessionManager
import com.example.obd.LivinaTestResult
import com.example.obd.MultiSensorSeriesPoint
import com.example.obd.NissanConsultModule
import com.example.obd.ObdPid
import com.example.obd.PairedBluetoothDevice
import com.example.obd.ReadinessInfo
import com.example.obd.TelemetrySnapshot
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DiagnosticsUiState(
  val isScanning: Boolean = false,
  val isClearing: Boolean = false,
  val lastScanTimeMs: Long? = null,
  val readiness: ReadinessInfo? = null,
  val distanceSinceClearKm: Double? = null,
  val translatedDtcs: List<TranslatedDtc> = emptyList(),
  val rawResponse: String = "",
  val statusMessage: String? = null,
)

enum class AccelTimerPhase {
  IDLE,
  ARMED,
  RUNNING,
  FINISHED,
}

data class AccelTimerState(
  val phase: AccelTimerPhase = AccelTimerPhase.IDLE,
  val elapsedSec: Double = 0.0,
  val distanceMeters: Double = 0.0,
  val time0to60Sec: Double? = null,
  val time0to100Sec: Double? = null,
  val time402mSec: Double? = null,
)

data class ActiveTripState(
  val startedAtMs: Long = System.currentTimeMillis(),
  val distanceKm: Double = 0.0,
  val avgSpeedKmh: Double = 0.0,
  val fuelUsedLiters: Double = 0.0,
  val mafSampleSeconds: Double = 0.0,
  val instantaneousKmPerL: Double? = null,
)

data class BatteryTestState(
  val isRecording: Boolean = false,
  val samples: List<BatterySample> = emptyList(),
  val minVoltage: Double? = null,
  val maxVoltage: Double? = null,
  val lastMarker: String? = null,
)

enum class SingleChartSensor(val label: String, val unit: String, val min: Double, val max: Double) {
  RPM("RPM Mesin", "rpm", 0.0, 8000.0),
  SPEED("Kecepatan", "km/jam", 0.0, 220.0),
  COOLANT("Suhu Coolant", "°C", 0.0, 130.0),
  THROTTLE("Throttle", "%", 0.0, 100.0),
  MAF("Aliran Udara (MAF)", "g/s", 0.0, 150.0),
  LOAD("Beban Mesin", "%", 0.0, 100.0),
  IGNITION_TIMING("Timing Pengapian", "°BTDC", -15.0, 50.0),
  VOLTAGE("Voltase Adaptor", "V", 9.0, 16.0),
}

class ObdViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as KokpitObdApp
  private val dtcRepo = app.dtcRepository
  private val repo = app.kokpitRepository
  private val exportManager = app.exportManager
  private val session = ElmSessionManager(application, viewModelScope)

  val preferences: StateFlow<AppPreferences> =
    repo.preferencesStore.preferences.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      AppPreferences(),
    )

  val telemetry: StateFlow<TelemetrySnapshot> = session.telemetry
  val terminalLogs: StateFlow<List<String>> = session.terminalLogs
  val compatibilityReport: StateFlow<String?> = session.compatibilityReport

  val vehicles: StateFlow<List<VehicleEntity>> =
    repo.vehicles.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val serviceRecords: StateFlow<List<ServiceRecordEntity>> =
    repo.serviceRecords.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val tripRecords: StateFlow<List<TripRecordEntity>> =
    repo.tripRecords.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val scanHistory: StateFlow<List<ScanHistoryEntity>> =
    repo.scanHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val blackboxCaptures: StateFlow<List<BlackboxCaptureEntity>> =
    repo.blackboxCaptures.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _nowMs = MutableStateFlow(System.currentTimeMillis())
  val nowMs: StateFlow<Long> = _nowMs.asStateFlow()

  private val _diagnosticsState = MutableStateFlow(DiagnosticsUiState())
  val diagnosticsState: StateFlow<DiagnosticsUiState> = _diagnosticsState.asStateFlow()

  private val _catalogSearchQuery = MutableStateFlow("")
  val catalogSearchQuery: StateFlow<String> = _catalogSearchQuery.asStateFlow()

  private val _catalogResults = MutableStateFlow<List<TranslatedDtc>>(emptyList())
  val catalogResults: StateFlow<List<TranslatedDtc>> = _catalogResults.asStateFlow()

  private val _pairedDevices = MutableStateFlow<List<PairedBluetoothDevice>>(emptyList())
  val pairedDevices: StateFlow<List<PairedBluetoothDevice>> = _pairedDevices.asStateFlow()

  private val _selectedSingleSensor = MutableStateFlow(SingleChartSensor.RPM)
  val selectedSingleSensor: StateFlow<SingleChartSensor> = _selectedSingleSensor.asStateFlow()

  private val _singleSensorHistory = MutableStateFlow<List<Double>>(emptyList())
  val singleSensorHistory: StateFlow<List<Double>> = _singleSensorHistory.asStateFlow()

  private val _selectedMultiPids =
    MutableStateFlow(listOf(ObdPid.RPM, ObdPid.SPEED, ObdPid.COOLANT))
  val selectedMultiPids: StateFlow<List<ObdPid>> = _selectedMultiPids.asStateFlow()

  private val _multiSensorSeries = MutableStateFlow<List<MultiSensorSeriesPoint>>(emptyList())
  val multiSensorSeries: StateFlow<List<MultiSensorSeriesPoint>> = _multiSensorSeries.asStateFlow()

  private val _batteryTest = MutableStateFlow(BatteryTestState())
  val batteryTest: StateFlow<BatteryTestState> = _batteryTest.asStateFlow()

  private val _blackboxBuffer = MutableStateFlow<List<BlackboxFrame>>(emptyList())
  val blackboxBuffer: StateFlow<List<BlackboxFrame>> = _blackboxBuffer.asStateFlow()

  private val _activeTrip = MutableStateFlow(ActiveTripState())
  val activeTrip: StateFlow<ActiveTripState> = _activeTrip.asStateFlow()

  private val _accelTimer = MutableStateFlow(AccelTimerState())
  val accelTimer: StateFlow<AccelTimerState> = _accelTimer.asStateFlow()

  private val _livinaTestResult = MutableStateFlow<LivinaTestResult?>(null)
  val livinaTestResult: StateFlow<LivinaTestResult?> = _livinaTestResult.asStateFlow()

  private val _consultProbeReport = MutableStateFlow<String?>(null)
  val consultProbeReport: StateFlow<String?> = _consultProbeReport.asStateFlow()

  private val _isTestingProfile = MutableStateFlow(false)
  val isTestingProfile: StateFlow<Boolean> = _isTestingProfile.asStateFlow()

  private val _consultState = MutableStateFlow(ConsultSessionState())
  val consultState: StateFlow<ConsultSessionState> = _consultState.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  private var consultPollingJob: Job? = null
  private var lastAutoBlackboxTriggerMs = 0L
  private var lastTelemetrySampleMs = System.currentTimeMillis()
  private var isForeground = true

  init {
    viewModelScope.launch {
      dtcRepo.ensureLoaded()
      _catalogResults.value = dtcRepo.searchCatalog("")
      repo.ensureDefaultVehicle()
      var initialized = false
      repo.preferencesStore.preferences.collect { prefs ->
        session.updatePriorityDashboardGauges(prefs.dashboardGauges)
        if (!initialized) {
          initialized = true
          session.setInitialConfig(prefs.connection)
          session.connectWithConfig(prefs.connection)
        } else {
          session.updateConfig(prefs.connection)
        }
      }
    }

    // 250ms live ticker (NowMs, Accel timer, Trip, Blackbox 60s, Single/Multi charts, Battery)
    viewModelScope.launch {
      var tickCount = 0
      while (isActive) {
        delay(250L)
        tickCount++
        val now = System.currentTimeMillis()
        _nowMs.value = now
        if (!isForeground) continue

        val snap = telemetry.value
        val prefs = preferences.value
        val dtSec = ((now - lastTelemetrySampleMs).coerceIn(80L, 3000L)) / 1000.0
        lastTelemetrySampleMs = now

        val speed = snap.freshValue(ObdPid.SPEED, now)
        val rpm = snap.freshValue(ObdPid.RPM, now)
        val coolant = snap.freshValue(ObdPid.COOLANT, now)
        val voltage = snap.freshAdapterVoltage(now)
        val throttle = snap.freshValue(ObdPid.THROTTLE, now)
        val load = snap.freshValue(ObdPid.ENGINE_LOAD, now)
        val stft = snap.freshValue(ObdPid.STFT, now)
        val maf = snap.freshValue(ObdPid.MAF, now)

        // Single-sensor & Multi-sensor 60-sample buffers sampled every ~500ms
        if (tickCount % 2 == 0) {
          val singleVal =
            when (_selectedSingleSensor.value) {
              SingleChartSensor.RPM -> rpm
              SingleChartSensor.SPEED -> speed
              SingleChartSensor.COOLANT -> coolant
              SingleChartSensor.THROTTLE -> throttle
              SingleChartSensor.MAF -> maf
              SingleChartSensor.LOAD -> load
              SingleChartSensor.IGNITION_TIMING ->
                snap.freshValue(ObdPid.IGNITION_TIMING, now)
                  ?: snap.extraMetrics["IGN_TIMING"]?.numericValue
              SingleChartSensor.VOLTAGE -> snap.freshValue(ObdPid.ECU_VOLTAGE, now) ?: voltage
            }
          if (singleVal != null) {
            _singleSensorHistory.update { (it + singleVal).takeLast(60) }
          }

          val multiValues =
            _selectedMultiPids.value.mapNotNull { pid ->
              snap.freshValue(pid, now)?.let { pid to it }
            }.toMap()
          if (multiValues.isNotEmpty()) {
            _multiSensorSeries.update { (it + MultiSensorSeriesPoint(now, multiValues)).takeLast(60) }
          }
        }

        // Blackbox 60-sample ring buffer + auto overheat trigger (cooldown >= 45s)
        if (rpm != null || speed != null || coolant != null || voltage != null) {
          val frame = BlackboxFrame(now, rpm, speed, coolant, throttle, load, voltage, stft, maf)
          _blackboxBuffer.update { (it + frame).takeLast(60) }
          if (coolant != null && coolant >= prefs.coolantWarningC && now - lastAutoBlackboxTriggerMs >= 45_000L) {
            lastAutoBlackboxTriggerMs = now
            val snapshotFrames = _blackboxBuffer.value
            viewModelScope.launch {
              repo.saveBlackboxCapture(
                triggerReason = "Otomatis: Suhu Coolant ${coolant.toInt()}°C >= ${prefs.coolantWarningC}°C",
                frames = snapshotFrames,
                isDemo = false,
              )
            }
          }
        }

        // Battery test recording
        if (_batteryTest.value.isRecording && voltage != null) {
          _batteryTest.update { b ->
            val updatedSamples = (b.samples + BatterySample(now, voltage)).takeLast(90)
            b.copy(
              samples = updatedSamples,
              minVoltage = b.minVoltage?.let { min(it, voltage) } ?: voltage,
              maxVoltage = b.maxVoltage?.let { max(it, voltage) } ?: voltage,
            )
          }
        }

        // Active Trip distance & stoichiometric gasoline MAF consumption (14.7:1, 745 g/L)
        if (speed != null) {
          _activeTrip.update { trip ->
            val deltaKm = (speed * dtSec) / 3600.0
            val newDist = trip.distanceKm + deltaKm
            val elapsedHours = ((now - trip.startedAtMs).coerceAtLeast(1000L)) / 3_600_000.0
            val avgSpd = if (elapsedHours > 0.0) newDist / elapsedHours else speed
            var addedLiters = 0.0
            var instKmPerL: Double? = null
            if (maf != null && maf > 0.0) {
              // gasoline fuel rate L/s = (MAF g/s / 14.7) / 745.0
              val fuelRateLps = (maf / 14.7) / 745.0
              addedLiters = fuelRateLps * dtSec
              val litersPerHour = fuelRateLps * 3600.0
              if (litersPerHour > 0.05 && speed > 1.0) {
                instKmPerL = speed / litersPerHour
              }
            }
            trip.copy(
              distanceKm = newDist,
              avgSpeedKmh = avgSpd,
              fuelUsedLiters = trip.fuelUsedLiters + addedLiters,
              mafSampleSeconds = if (maf != null) trip.mafSampleSeconds + dtSec else trip.mafSampleSeconds,
              instantaneousKmPerL = instKmPerL ?: trip.instantaneousKmPerL,
            )
          }
        }

        // Acceleration timer
        updateAccelTimer(speed, dtSec)
      }
    }
  }

  private fun updateAccelTimer(speedKmh: Double?, dtSec: Double) {
    val cur = _accelTimer.value
    if (speedKmh == null) return
    when (cur.phase) {
      AccelTimerPhase.ARMED -> {
        if (speedKmh >= 2.0) {
          _accelTimer.value =
            cur.copy(
              phase = AccelTimerPhase.RUNNING,
              elapsedSec = dtSec,
              distanceMeters = (speedKmh / 3.6) * dtSec,
            )
        }
      }
      AccelTimerPhase.RUNNING -> {
        val nextElapsed = cur.elapsedSec + dtSec
        val nextDist = cur.distanceMeters + (speedKmh / 3.6) * dtSec
        val t60 = cur.time0to60Sec ?: if (speedKmh >= 60.0) nextElapsed else null
        val t100 = cur.time0to100Sec ?: if (speedKmh >= 100.0) nextElapsed else null
        val t402 = cur.time402mSec ?: if (nextDist >= 402.0) nextElapsed else null
        val done = t100 != null && t402 != null
        _accelTimer.value =
          cur.copy(
            phase = if (done) AccelTimerPhase.FINISHED else AccelTimerPhase.RUNNING,
            elapsedSec = nextElapsed,
            distanceMeters = nextDist,
            time0to60Sec = t60,
            time0to100Sec = t100,
            time402mSec = t402,
          )
      }
      else -> Unit
    }
  }

  fun onAppForeground() {
    isForeground = true
    lastTelemetrySampleMs = System.currentTimeMillis()
    session.onForegroundChanged(true)
  }

  fun onAppBackground() {
    isForeground = false
    consultPollingJob?.cancel()
    _consultState.update { it.copy(isLivePolling = false) }
    val trip = _activeTrip.value
    if (trip.distanceKm >= 0.01) {
      val vehicleId = vehicles.value.firstOrNull()?.id ?: 1L
      viewModelScope.launch {
        repo.saveTrip(
          TripRecordEntity(
            vehicleId = vehicleId,
            startedAtMs = trip.startedAtMs,
            endedAtMs = System.currentTimeMillis(),
            distanceKm = trip.distanceKm,
            avgSpeedKmh = trip.avgSpeedKmh,
            fuelUsedLiters = if (trip.mafSampleSeconds > 2.0) trip.fuelUsedLiters else null,
            isDemo = false,
          ),
        )
        _activeTrip.value = ActiveTripState()
      }
    }
    session.onForegroundChanged(false)
  }

  fun consumeSnackbar() {
    _snackbarMessage.value = null
  }

  fun showMessage(msg: String) {
    _snackbarMessage.value = msg
  }

  // --- Connection & Settings ---
  fun selectConnectionTransport(mode: ConnectionMode) {
    viewModelScope.launch {
      repo.preferencesStore.updateConnection(transportMode = mode)
    }
  }

  fun selectBluetoothDevice(device: PairedBluetoothDevice) {
    viewModelScope.launch {
      val currentConn = repo.preferencesStore.preferences.first().connection
      val nextConn =
        currentConn.copy(
          mode = ConnectionMode.BLUETOOTH,
          btDeviceName = device.name,
          btDeviceAddress = device.address,
        )
      session.setInitialConfig(nextConn)
      repo.preferencesStore.updateConnection(
        transportMode = ConnectionMode.BLUETOOTH,
        btName = device.name,
        btAddress = device.address,
      )
      session.connectWithConfig(nextConn)
    }
  }

  fun saveWifiConfig(host: String, port: Int) {
    viewModelScope.launch {
      repo.preferencesStore.updateConnection(
        transportMode = ConnectionMode.WIFI,
        wifiHost = host.trim(),
        wifiPort = port,
      )
    }
  }

  fun saveProtocolSettings(protocol: ElmProtocol, timeoutMs: Long, autoReconnect: Boolean) {
    viewModelScope.launch {
      repo.preferencesStore.updateConnection(
        protocol = protocol,
        timeoutMs = timeoutMs,
        autoReconnect = autoReconnect,
      )
    }
  }

  fun connectNow() {
    viewModelScope.launch {
      val cfg = repo.preferencesStore.preferences.first().connection
      session.setInitialConfig(cfg)
      session.connectWithConfig(cfg)
    }
  }

  fun disconnectNow() {
    consultPollingJob?.cancel()
    _consultState.update { it.copy(sessionActive = false, isLivePolling = false) }
    viewModelScope.launch {
      session.disconnect("Diputuskan oleh pengguna.")
    }
  }

  @SuppressLint("MissingPermission")
  fun refreshPairedBluetoothDevices() {
    val manager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = manager?.adapter
    if (adapter == null) {
      _pairedDevices.value = emptyList()
      showMessage("Perangkat tidak mendukung Bluetooth.")
      return
    }
    try {
      val list =
        adapter.bondedDevices
          ?.map { PairedBluetoothDevice(it.name ?: "Perangkat OBD", it.address) }
          ?.sortedBy { it.name }
          ?: emptyList()
      _pairedDevices.value = list
    } catch (_: SecurityException) {
      _pairedDevices.value = emptyList()
      showMessage("Izin Perangkat di sekitar / Bluetooth belum diberikan.")
    }
  }

  // --- Diagnostics & Local JSON DTC Translation ---
  fun scanDtc() {
    viewModelScope.launch {
      _diagnosticsState.update { it.copy(isScanning = true, statusMessage = null) }
      val result = session.scanDtc()
      result
        .onSuccess { scan ->
          val translated = dtcRepo.translateAll(scan.storedCodes, scan.pendingCodes)
          _diagnosticsState.update {
            it.copy(
              isScanning = false,
              lastScanTimeMs = scan.timestampMs,
              readiness = scan.readiness,
              distanceSinceClearKm = scan.distanceSinceClearKm,
              translatedDtcs = translated,
              rawResponse = scan.rawResponse,
              statusMessage =
                if (translated.isEmpty()) {
                  "Tidak ada kode kesalahan DTC yang ditemukan."
                } else {
                  "Ditemukan ${translated.size} kode DTC dan langsung diterjemahkan dari kamus JSON lokal."
                },
            )
          }
          val vehicleName = vehicles.value.firstOrNull()?.name ?: "Kendaraan Utama"
          repo.saveScanHistory(
            ScanHistoryEntity(
              vehicleName = vehicleName,
              timestampMs = scan.timestampMs,
              milOn = scan.readiness?.milOn ?: false,
              storedCodesCsv = scan.storedCodes.joinToString(","),
              pendingCodesCsv = scan.pendingCodes.joinToString(","),
              summaryText =
                if (translated.isEmpty()) "0 DTC" else translated.joinToString(" | ") { "${it.code}: ${it.title}" },
              rawHex = scan.rawResponse,
              isDemo = false,
            ),
          )
        }
        .onFailure { err ->
          _diagnosticsState.update {
            it.copy(
              isScanning = false,
              statusMessage = "Gagal memindai DTC: ${err.message ?: "kesalahan koneksi"}",
            )
          }
        }
    }
  }

  fun clearDtcMode04() {
    viewModelScope.launch {
      _diagnosticsState.update { it.copy(isClearing = true) }
      val result = session.executeMode04Clear()
      result
        .onSuccess { msg ->
          _diagnosticsState.update {
            it.copy(
              isClearing = false,
              statusMessage = msg,
            )
          }
          scanDtc()
        }
        .onFailure { err ->
          _diagnosticsState.update {
            it.copy(
              isClearing = false,
              statusMessage = err.message ?: "Mode 04 dibatalkan.",
            )
          }
        }
    }
  }

  fun searchDtcCatalog(query: String) {
    _catalogSearchQuery.value = query
    val base = dtcRepo.searchCatalog(query)
    val trimmed = query.trim().uppercase()
    if (base.isEmpty() && Regex("^[PCBU][0-3][0-9A-F]{3}$").matches(trimmed)) {
      _catalogResults.value = listOf(dtcRepo.translate(trimmed, DtcStatus.MANUAL))
    } else {
      _catalogResults.value = base
    }
  }

  // --- Connection Status Tests & v0.4 Livina Diagnostics ---
  fun runCompatibilityTest() {
    viewModelScope.launch {
      session.runCompatibilityCheck()
    }
  }

  fun sendTerminalCommand(cmd: String) {
    viewModelScope.launch {
      session.sendReadOnlyTerminalCommand(cmd)
    }
  }

  fun runLivinaOdbTest() {
    viewModelScope.launch {
      _isTestingProfile.value = true
      _livinaTestResult.value = session.runLivinaOdbProfileTest()
      _isTestingProfile.value = false
    }
  }

  fun applyLivinaRecommendedProtocol() {
    val rec = _livinaTestResult.value?.recommendedProtocol ?: return
    viewModelScope.launch {
      val currentConn = repo.preferencesStore.preferences.first().connection
      val nextConn = currentConn.copy(protocol = rec)
      session.setInitialConfig(nextConn)
      repo.preferencesStore.updateConnection(protocol = rec)
      session.connectWithConfig(nextConn)
      showMessage("Profil protokol diubah ke ${rec.label} dan disambungkan ulang.")
    }
  }

  fun switchToNissanConsultProfile() {
    viewModelScope.launch {
      val currentConn = repo.preferencesStore.preferences.first().connection
      val nextConn = currentConn.copy(protocol = ElmProtocol.NISSAN_CONSULT_II)
      session.setInitialConfig(nextConn)
      repo.preferencesStore.updateConnection(protocol = ElmProtocol.NISSAN_CONSULT_II)
      session.connectWithConfig(nextConn)
      showMessage("Profil Nissan CONSULT-II (ATSP 5 • 81 10 FC) diaktifkan.")
    }
  }

  fun runExperimentalConsultProbe() {
    viewModelScope.launch {
      _isTestingProfile.value = true
      _consultProbeReport.value = session.runExperimentalConsultProbe()
      _isTestingProfile.value = false
    }
  }

  fun rescanNissanSensors() {
    viewModelScope.launch {
      _isTestingProfile.value = true
      _consultState.update { it.copy(isBusy = true, isLivePolling = false) }
      session.rescanNissanSensors()
        .onSuccess { count ->
          _isTestingProfile.value = false
          _consultState.update {
            it.copy(
              isBusy = false,
              sessionActive = true,
              statusMessage = "Berhasil memindai $count register sensor Nissan Service 22.",
            )
          }
          showMessage("Pemindaian selesai: $count register sensor Service 22 aktif.")
        }
        .onFailure { err ->
          _isTestingProfile.value = false
          val msg = err.message ?: "Gagal memindai ulang sensor Nissan."
          _consultState.update { it.copy(isBusy = false, statusMessage = msg) }
          showMessage(msg)
        }
    }
  }

  fun onExitNissanConsultScreen() {
    consultPollingJob?.cancel()
    _consultState.update { it.copy(sessionActive = false, isLivePolling = false) }
    viewModelScope.launch {
      session.resumeStandardPollingIfNeeded()
    }
  }

  // --- Nissan Grand Livina L10 K-Line KWP2000 Fast Init (ATSP5 / ATFI / 10 C0) ---
  fun selectConsultModule(module: NissanConsultModule) {
    consultPollingJob?.cancel()
    _consultState.update {
      it.copy(
        activeModule = module,
        isLivePolling = false,
        dtcList = emptyList(),
        statusMessage = "Target modul dipilih: ${module.label}. Tekan Buka Sesi atau langsung Baca DTC.",
      )
    }
  }

  fun connectConsultSession() {
    val module = _consultState.value.activeModule
    consultPollingJob?.cancel()
    viewModelScope.launch {
      _consultState.update { it.copy(isBusy = true, isLivePolling = false, statusMessage = null) }
      session.startNissanConsultSession(module)
        .onSuccess { res ->
          _consultState.update { prev ->
            prev.copy(
              isBusy = false,
              sessionActive = true,
              statusMessage = res.summary,
              commandLog = (prev.commandLog + res.rawLog).takeLast(30),
            )
          }
          if (module == NissanConsultModule.ECM) {
            readConsultLive2101()
          }
        }
        .onFailure { err ->
          _consultState.update {
            it.copy(
              isBusy = false,
              sessionActive = false,
              statusMessage = err.message ?: "Gagal membuka sesi KWP2000 Fast Init.",
            )
          }
        }
    }
  }

  fun disconnectConsultSession() {
    consultPollingJob?.cancel()
    viewModelScope.launch {
      _consultState.update { it.copy(isBusy = true, isLivePolling = false) }
      session.closeNissanConsultSession()
      _consultState.update { prev ->
        prev.copy(
          isBusy = false,
          sessionActive = false,
          statusMessage = "Sesi K-Line ditutup (ATD) dan mode OBD-II standar dipulihkan.",
          commandLog = (prev.commandLog + "> ATD\nSesi KWP2000 ditutup.").takeLast(30),
        )
      }
    }
  }

  fun readConsultLive2101() {
    viewModelScope.launch {
      _consultState.update { it.copy(isBusy = true) }
      session.readNissanConsultLiveData2101()
        .onSuccess { live ->
          _consultState.update { prev ->
            prev.copy(
              activeModule = NissanConsultModule.ECM,
              sessionActive = true,
              isBusy = false,
              liveData = live,
              lastRawHex = live.rawHex,
              commandLog = (prev.commandLog + "> Baca Live ECM\n${live.rawHex}").takeLast(30),
            )
          }
        }
        .onFailure { err ->
          _consultState.update {
            it.copy(
              isBusy = false,
              isLivePolling = false,
              statusMessage = err.message ?: "Gagal membaca 21 01.",
            )
          }
        }
    }
  }

  fun toggleConsultLivePolling() {
    val nextPolling = !_consultState.value.isLivePolling
    consultPollingJob?.cancel()
    if (!nextPolling) {
      _consultState.update { it.copy(isLivePolling = false) }
      return
    }
    _consultState.update { it.copy(activeModule = NissanConsultModule.ECM, isLivePolling = true) }
    consultPollingJob =
      viewModelScope.launch {
        while (isActive && isForeground && _consultState.value.isLivePolling) {
          session.readNissanConsultLiveData2101()
            .onSuccess { live ->
              _consultState.update { prev ->
                prev.copy(
                  activeModule = NissanConsultModule.ECM,
                  sessionActive = true,
                  liveData = live,
                  lastRawHex = live.rawHex,
                )
              }
            }
            .onFailure { err ->
              _consultState.update {
                it.copy(
                  isLivePolling = false,
                  statusMessage = "Polling 21 01 berhenti: ${err.message ?: "timeout"}",
                )
              }
              return@launch
            }
          delay(700L)
        }
      }
  }

  fun readConsultDtcs(module: NissanConsultModule = _consultState.value.activeModule) {
    consultPollingJob?.cancel()
    viewModelScope.launch {
      dtcRepo.ensureLoaded()
      _consultState.update { it.copy(activeModule = module, isBusy = true, isLivePolling = false, statusMessage = null) }
      session.readNissanConsultDtcs(module)
        .onSuccess { res ->
          val items =
            res.decodedCodes.map { (code, statusHex) ->
              ConsultDtcItem(
                code = code,
                statusByteHex = statusHex,
                translated = dtcRepo.translate(code, DtcStatus.STORED),
              )
            }
          _consultState.update { prev ->
            prev.copy(
              activeModule = module,
              sessionActive = true,
              isBusy = false,
              dtcList = items,
              lastRawHex = res.rawHex,
              statusMessage =
                if (items.isEmpty()) "Tidak ada DTC pada ${module.shortLabel} (${module.headerHex})."
                else "Ditemukan ${items.size} DTC pada ${module.shortLabel} dan diterjemahkan dari JSON lokal.",
              commandLog = (prev.commandLog + res.rawLog).takeLast(30),
            )
          }
        }
        .onFailure { err ->
          _consultState.update {
            it.copy(
              isBusy = false,
              statusMessage = "Gagal membaca DTC ${module.shortLabel}: ${err.message ?: "kesalahan koneksi"}",
            )
          }
        }
    }
  }

  fun clearConsultDtcs(module: NissanConsultModule = _consultState.value.activeModule) {
    consultPollingJob?.cancel()
    viewModelScope.launch {
      _consultState.update { it.copy(activeModule = module, isBusy = true, isLivePolling = false) }
      session.clearNissanConsultDtcs(module)
        .onSuccess { (msg, logs) ->
          _consultState.update { prev ->
            prev.copy(
              isBusy = false,
              dtcList = emptyList(),
              statusMessage = msg,
              commandLog = (prev.commandLog + logs).takeLast(30),
            )
          }
        }
        .onFailure { err ->
          _consultState.update {
            it.copy(
              isBusy = false,
              statusMessage = err.message ?: "Gagal menghapus DTC ${module.shortLabel}.",
            )
          }
        }
    }
  }

  fun runIdleAirVolumeLearning() {
    consultPollingJob?.cancel()
    viewModelScope.launch {
      _consultState.update {
        it.copy(
          activeModule = NissanConsultModule.ECM,
          isBusy = true,
          isLivePolling = false,
          iavlResultMessage = null,
        )
      }
      session.runNissanIdleAirVolumeLearning()
        .onSuccess { res ->
          _consultState.update { prev ->
            prev.copy(
              sessionActive = true,
              isBusy = false,
              lastRawHex = res.rawHex,
              iavlResultMessage = "${res.message} (ECT terverifikasi: ${res.coolantTempC.toInt()}°C)",
              commandLog = (prev.commandLog + res.rawLog).takeLast(30),
            )
          }
        }
        .onFailure { err ->
          _consultState.update {
            it.copy(
              isBusy = false,
              iavlResultMessage = err.message ?: "Gagal menjalankan Idle Air Volume Learning.",
            )
          }
        }
    }
  }

  // --- Sensors & Charts ---
  fun selectSingleSensor(sensor: SingleChartSensor) {
    if (_selectedSingleSensor.value != sensor) {
      _selectedSingleSensor.value = sensor
      _singleSensorHistory.value = emptyList()
    }
  }

  fun toggleFavoritePid(pid: ObdPid) {
    viewModelScope.launch { repo.preferencesStore.toggleFavoritePid(pid) }
  }

  fun toggleMultiSensorPid(pid: ObdPid) {
    _selectedMultiPids.update { list ->
      if (list.contains(pid)) {
        if (list.size > 1) list - pid else list
      } else {
        if (list.size >= 3) list.drop(1) + pid else list + pid
      }
    }
  }

  // --- Battery Test ---
  fun startBatteryTest() {
    _batteryTest.value = BatteryTestState(isRecording = true)
  }

  fun stopBatteryTest() {
    _batteryTest.update { it.copy(isRecording = false) }
  }

  fun markBatteryCondition(label: String) {
    val v = telemetry.value.freshAdapterVoltage()
    if (v == null) {
      showMessage("Voltase adaptor belum tersedia.")
      return
    }
    _batteryTest.update { b ->
      val sample = BatterySample(System.currentTimeMillis(), v, label)
      b.copy(
        samples = (b.samples + sample).takeLast(90),
        minVoltage = b.minVoltage?.let { min(it, v) } ?: v,
        maxVoltage = b.maxVoltage?.let { max(it, v) } ?: v,
        lastMarker = "$label (${String.format(java.util.Locale.US, "%.2f", v)} V)",
      )
    }
  }

  // --- Blackbox 60s ---
  fun saveManualBlackbox() {
    val frames = _blackboxBuffer.value
    if (frames.isEmpty()) {
      showMessage("Belum ada sampel telemetri untuk disimpan.")
      return
    }
    viewModelScope.launch {
      repo.saveBlackboxCapture("Simpan Manual", frames, isDemo = false)
      showMessage("Rekaman Blackbox (${frames.size} sampel) disimpan lokal.")
    }
  }

  // --- Acceleration Timer ---
  fun armAccelTimer() {
    _accelTimer.value = AccelTimerState(phase = AccelTimerPhase.ARMED)
  }

  fun resetAccelTimer() {
    _accelTimer.value = AccelTimerState(phase = AccelTimerPhase.IDLE)
  }

  // --- Trip, Garage & Media ---
  fun finishAndSaveActiveTrip() {
    val trip = _activeTrip.value
    val vehicleId = vehicles.value.firstOrNull()?.id ?: 1L
    viewModelScope.launch {
      repo.saveTrip(
        TripRecordEntity(
          vehicleId = vehicleId,
          startedAtMs = trip.startedAtMs,
          endedAtMs = System.currentTimeMillis(),
          distanceKm = trip.distanceKm,
          avgSpeedKmh = trip.avgSpeedKmh,
          fuelUsedLiters = if (trip.mafSampleSeconds > 2.0) trip.fuelUsedLiters else null,
          isDemo = false,
        ),
      )
      _activeTrip.value = ActiveTripState()
      showMessage("Perjalanan disimpan ke riwayat lokal.")
    }
  }

  fun addVehicle(name: String, makeModel: String, year: Int, engineCode: String, odoKm: Int) {
    if (name.isBlank()) return
    viewModelScope.launch {
      repo.addVehicle(name, makeModel, year, engineCode, odoKm)
      showMessage("Kendaraan ditambahkan ke garasi.")
    }
  }

  fun updateOdometer(vehicle: VehicleEntity, newOdometerKm: Int) {
    viewModelScope.launch {
      repo.updateVehicleOdometer(vehicle, newOdometerKm)
      showMessage("Odometer manual diperbarui.")
    }
  }

  fun deleteVehicle(id: Long) {
    viewModelScope.launch { repo.deleteVehicle(id) }
  }

  fun addServiceRecord(vehicleId: Long, title: String, odoKm: Int, notes: String) {
    if (title.isBlank()) return
    viewModelScope.launch {
      repo.addServiceRecord(vehicleId, title, odoKm, notes)
      showMessage("Catatan perawatan disimpan.")
    }
  }

  fun deleteServiceRecord(id: Long) {
    viewModelScope.launch { repo.deleteServiceRecord(id) }
  }

  fun sendMediaKey(keyCode: Int) {
    val audioManager = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    val now = android.os.SystemClock.uptimeMillis()
    audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
    audioManager.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
  }

  // --- Units, Widgets, Alerts, Personalization ---
  fun updateUnits(useMph: Boolean? = null, useFahrenheit: Boolean? = null, useL100Km: Boolean? = null) {
    viewModelScope.launch { repo.preferencesStore.updateUnits(useMph, useFahrenheit, useL100Km) }
  }

  fun toggleWidget(widget: DashboardWidgetId) {
    viewModelScope.launch { repo.preferencesStore.toggleWidget(widget) }
  }

  fun toggleDashboardGauge(gauge: DashboardGaugeId) {
    viewModelScope.launch { repo.preferencesStore.toggleDashboardGauge(gauge) }
  }

  fun moveDashboardGauge(gauge: DashboardGaugeId, delta: Int) {
    viewModelScope.launch { repo.preferencesStore.moveDashboardGauge(gauge, delta) }
  }

  fun setDashboardGaugeColumns(columns: Int) {
    viewModelScope.launch { repo.preferencesStore.setDashboardGaugeColumns(columns) }
  }

  fun resetDashboardGauges() {
    viewModelScope.launch {
      repo.preferencesStore.resetDashboardGauges()
      showMessage("Instrumen gauge dashboard dikembalikan ke default (RPM & Kecepatan).")
    }
  }

  fun applyVitalDashboardPreset() {
    viewModelScope.launch {
      repo.preferencesStore.setDashboardGauges(
        gauges = com.example.obd.VITAL_DASHBOARD_PRESET_GAUGES,
        columns = 2,
      )
      showMessage("Preset 10 Sensor Vital (4 kategori) dipasang ke Dashboard.")
    }
  }

  fun updateAlerts(rpmMax: Int? = null, speedMax: Int? = null, coolantC: Int? = null, vLow: Double? = null, vHigh: Double? = null) {
    viewModelScope.launch { repo.preferencesStore.updateAlerts(rpmMax, speedMax, coolantC, vLow, vHigh) }
  }

  fun updateAppearance(
    themeMode: ThemeModePref? = null,
    accentScheme: AccentSchemePref? = null,
    fontFamily: FontFamilyPref? = null,
    fontWeight: FontWeightPref? = null,
    fontSize: FontSizePref? = null,
  ) {
    viewModelScope.launch {
      repo.preferencesStore.updateAppearance(themeMode, accentScheme, fontFamily, fontWeight, fontSize)
    }
  }

  // --- Exports & Backups ---
  fun exportPdfToUri(uri: Uri) {
    viewModelScope.launch {
      val st = _diagnosticsState.value
      val res =
        exportManager.writeInspectionPdfToUri(
          uri = uri,
          vehicle = vehicles.value.firstOrNull(),
          milOn = st.readiness?.milOn ?: telemetry.value.milOn,
          readinessSummary = st.readiness?.summary ?: telemetry.value.readinessSummary,
          distanceSinceClearKm = st.distanceSinceClearKm,
          translatedDtcs = st.translatedDtcs,
          rawHex = st.rawResponse.ifBlank { "Belum ada scan pada sesi ini." },
        )
      showMessage(if (res.isSuccess) "Laporan PDF berhasil disimpan." else "Gagal menyimpan PDF: ${res.exceptionOrNull()?.message}")
    }
  }

  fun shareLatestPdf(context: Context) {
    viewModelScope.launch {
      val st = _diagnosticsState.value
      val res =
        exportManager.createShareablePdfUri(
          vehicle = vehicles.value.firstOrNull(),
          milOn = st.readiness?.milOn ?: telemetry.value.milOn,
          readinessSummary = st.readiness?.summary ?: telemetry.value.readinessSummary,
          distanceSinceClearKm = st.distanceSinceClearKm,
          translatedDtcs = st.translatedDtcs,
          rawHex = st.rawResponse.ifBlank { "Belum ada scan pada sesi ini." },
        )
      res
        .onSuccess { shareUri ->
          val intent =
            Intent(Intent.ACTION_SEND).apply {
              type = "application/pdf"
              putExtra(Intent.EXTRA_STREAM, shareUri)
              putExtra(Intent.EXTRA_SUBJECT, "Laporan Diagnostik Kokpit OBD")
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
          context.startActivity(Intent.createChooser(intent, "Bagikan Laporan PDF"))
        }
        .onFailure { err -> showMessage("Gagal membagikan PDF: ${err.message}") }
    }
  }

  fun exportCsvToUri(uri: Uri) {
    viewModelScope.launch {
      val res =
        exportManager.writeCsvTelemetryToUri(
          uri = uri,
          pids = _selectedMultiPids.value,
          series = _multiSensorSeries.value,
        )
      showMessage(if (res.isSuccess) "Data sensor CSV diekspor." else "Gagal ekspor CSV: ${res.exceptionOrNull()?.message}")
    }
  }

  fun exportBackupJsonToUri(uri: Uri) {
    viewModelScope.launch {
      val snap = repo.getAllSnapshotForBackup()
      val res = exportManager.writeBackupJsonToUri(uri, snap)
      showMessage(if (res.isSuccess) "Backup JSON garasi & riwayat disimpan." else "Gagal backup JSON: ${res.exceptionOrNull()?.message}")
    }
  }

  fun restoreBackupJsonFromUri(uri: Uri) {
    viewModelScope.launch {
      val res = exportManager.readBackupJsonFromUri(uri)
      res
        .onSuccess { snap ->
          repo.restoreBackup(snap)
          showMessage("Data garasi & riwayat berhasil dipulihkan dari JSON.")
        }
        .onFailure { err -> showMessage("Gagal memulihkan JSON: ${err.message}") }
    }
  }
}
