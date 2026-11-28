package com.example.data.local

import com.example.obd.BlackboxFrame
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow

@JsonClass(generateAdapter = true)
data class BlackboxFrameJson(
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

class KokpitRepository(
  private val db: KokpitDatabase,
  val preferencesStore: PreferencesStore,
) {
  private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private val frameListType = Types.newParameterizedType(List::class.java, BlackboxFrameJson::class.java)
  private val frameListAdapter = moshi.adapter<List<BlackboxFrameJson>>(frameListType)

  val vehicles: Flow<List<VehicleEntity>> = db.vehicleDao().observeVehicles()
  val serviceRecords: Flow<List<ServiceRecordEntity>> = db.serviceRecordDao().observeAll()
  val tripRecords: Flow<List<TripRecordEntity>> = db.tripRecordDao().observeRecent()
  val scanHistory: Flow<List<ScanHistoryEntity>> = db.scanHistoryDao().observeAll()
  val blackboxCaptures: Flow<List<BlackboxCaptureEntity>> = db.blackboxDao().observeLatestTen()

  suspend fun ensureDefaultVehicle() {
    if (db.vehicleDao().getVehiclesOnce().isEmpty()) {
      db.vehicleDao().insert(
        VehicleEntity(
          name = "Kendaraan Utama",
          makeModel = "Nissan Grand Livina 1.5",
          year = 2007,
          engineCode = "HR15DE",
          manualOdometerKm = 142500,
        ),
      )
    }
  }

  suspend fun addVehicle(
    name: String,
    makeModel: String,
    year: Int,
    engineCode: String,
    odometerKm: Int,
  ) {
    db.vehicleDao().insert(
      VehicleEntity(
        name = name.trim(),
        makeModel = makeModel.trim(),
        year = year,
        engineCode = engineCode.trim(),
        manualOdometerKm = odometerKm,
      ),
    )
  }

  suspend fun updateVehicleOdometer(vehicle: VehicleEntity, newOdometerKm: Int) {
    db.vehicleDao().update(vehicle.copy(manualOdometerKm = newOdometerKm.coerceAtLeast(0)))
  }

  suspend fun deleteVehicle(id: Long) {
    db.vehicleDao().deleteById(id)
    ensureDefaultVehicle()
  }

  suspend fun addServiceRecord(vehicleId: Long, title: String, odometerKm: Int, notes: String) {
    db.serviceRecordDao().insert(
      ServiceRecordEntity(
        vehicleId = vehicleId,
        title = title.trim(),
        odometerKm = odometerKm,
        notes = notes.trim(),
      ),
    )
  }

  suspend fun deleteServiceRecord(id: Long) = db.serviceRecordDao().deleteById(id)

  suspend fun saveTrip(trip: TripRecordEntity) {
    if (trip.distanceKm >= 0.01 || trip.endedAtMs - trip.startedAtMs >= 5000L) {
      db.tripRecordDao().insert(trip)
    }
  }

  suspend fun saveScanHistory(scan: ScanHistoryEntity) {
    db.scanHistoryDao().insert(scan)
  }

  suspend fun saveBlackboxCapture(
    triggerReason: String,
    frames: List<BlackboxFrame>,
    isDemo: Boolean,
  ) {
    if (frames.isEmpty()) return
    val jsonFrames =
      frames.takeLast(60).map {
        BlackboxFrameJson(
          timestampMs = it.timestampMs,
          rpm = it.rpm,
          speedKmh = it.speedKmh,
          coolantC = it.coolantC,
          throttlePct = it.throttlePct,
          loadPct = it.loadPct,
          voltageV = it.voltageV,
          stftPct = it.stftPct,
          mafGs = it.mafGs,
        )
      }
    val entity =
      BlackboxCaptureEntity(
        timestampMs = System.currentTimeMillis(),
        triggerReason = triggerReason,
        sampleCount = jsonFrames.size,
        maxRpm = jsonFrames.mapNotNull { it.rpm }.maxOrNull() ?: 0.0,
        maxSpeedKmh = jsonFrames.mapNotNull { it.speedKmh }.maxOrNull() ?: 0.0,
        maxCoolantC = jsonFrames.mapNotNull { it.coolantC }.maxOrNull() ?: 0.0,
        minVoltageV = jsonFrames.mapNotNull { it.voltageV }.minOrNull() ?: 0.0,
        framesJson = frameListAdapter.toJson(jsonFrames),
        isDemo = isDemo,
      )
    db.blackboxDao().insert(entity)
    db.blackboxDao().trimToTen()
  }

  suspend fun getAllSnapshotForBackup(): BackupSnapshot {
    return BackupSnapshot(
      vehicles = db.vehicleDao().getVehiclesOnce(),
      serviceRecords = db.serviceRecordDao().getAllOnce(),
      trips = db.tripRecordDao().getAllOnce(),
      scans = db.scanHistoryDao().getAllOnce(),
      blackbox = db.blackboxDao().getAllOnce(),
    )
  }

  suspend fun restoreBackup(snapshot: BackupSnapshot) {
    db.vehicleDao().deleteAll()
    db.serviceRecordDao().deleteAll()
    db.tripRecordDao().deleteAll()
    db.scanHistoryDao().deleteAll()
    db.blackboxDao().deleteAll()
    snapshot.vehicles.forEach { db.vehicleDao().insert(it) }
    snapshot.serviceRecords.forEach { db.serviceRecordDao().insert(it) }
    snapshot.trips.forEach { db.tripRecordDao().insert(it) }
    snapshot.scans.forEach { db.scanHistoryDao().insert(it) }
    snapshot.blackbox.take(10).forEach { db.blackboxDao().insert(it) }
    ensureDefaultVehicle()
  }
}

data class BackupSnapshot(
  val vehicles: List<VehicleEntity>,
  val serviceRecords: List<ServiceRecordEntity>,
  val trips: List<TripRecordEntity>,
  val scans: List<ScanHistoryEntity>,
  val blackbox: List<BlackboxCaptureEntity>,
)
