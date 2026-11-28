package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "vehicles")
data class VehicleEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val name: String,
  val makeModel: String,
  val year: Int,
  val engineCode: String,
  val manualOdometerKm: Int,
  val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "service_records")
data class ServiceRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val vehicleId: Long,
  val title: String,
  val odometerKm: Int,
  val notes: String,
  val dateMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "trip_records")
data class TripRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val vehicleId: Long,
  val startedAtMs: Long,
  val endedAtMs: Long,
  val distanceKm: Double,
  val avgSpeedKmh: Double,
  val fuelUsedLiters: Double?,
  val isDemo: Boolean,
)

@Entity(tableName = "scan_history")
data class ScanHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val vehicleName: String,
  val timestampMs: Long,
  val milOn: Boolean,
  val storedCodesCsv: String,
  val pendingCodesCsv: String,
  val summaryText: String,
  val rawHex: String,
  val isDemo: Boolean,
)

@Entity(tableName = "blackbox_captures")
data class BlackboxCaptureEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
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
