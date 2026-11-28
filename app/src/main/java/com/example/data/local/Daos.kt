package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {
  @Query("SELECT * FROM vehicles ORDER BY id ASC")
  fun observeVehicles(): Flow<List<VehicleEntity>>

  @Query("SELECT * FROM vehicles ORDER BY id ASC")
  suspend fun getVehiclesOnce(): List<VehicleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(vehicle: VehicleEntity): Long

  @Update
  suspend fun update(vehicle: VehicleEntity)

  @Query("DELETE FROM vehicles WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM vehicles")
  suspend fun deleteAll()
}

@Dao
interface ServiceRecordDao {
  @Query("SELECT * FROM service_records ORDER BY dateMs DESC")
  fun observeAll(): Flow<List<ServiceRecordEntity>>

  @Query("SELECT * FROM service_records ORDER BY dateMs DESC")
  suspend fun getAllOnce(): List<ServiceRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(record: ServiceRecordEntity): Long

  @Query("DELETE FROM service_records WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM service_records")
  suspend fun deleteAll()
}

@Dao
interface TripRecordDao {
  @Query("SELECT * FROM trip_records ORDER BY endedAtMs DESC LIMIT 50")
  fun observeRecent(): Flow<List<TripRecordEntity>>

  @Query("SELECT * FROM trip_records ORDER BY endedAtMs DESC")
  suspend fun getAllOnce(): List<TripRecordEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(trip: TripRecordEntity): Long

  @Query("DELETE FROM trip_records WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM trip_records")
  suspend fun deleteAll()
}

@Dao
interface ScanHistoryDao {
  @Query("SELECT * FROM scan_history ORDER BY timestampMs DESC LIMIT 40")
  fun observeAll(): Flow<List<ScanHistoryEntity>>

  @Query("SELECT * FROM scan_history ORDER BY timestampMs DESC")
  suspend fun getAllOnce(): List<ScanHistoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(scan: ScanHistoryEntity): Long

  @Query("DELETE FROM scan_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM scan_history")
  suspend fun deleteAll()
}

@Dao
interface BlackboxDao {
  @Query("SELECT * FROM blackbox_captures ORDER BY timestampMs DESC LIMIT 10")
  fun observeLatestTen(): Flow<List<BlackboxCaptureEntity>>

  @Query("SELECT * FROM blackbox_captures ORDER BY timestampMs DESC LIMIT 10")
  suspend fun getAllOnce(): List<BlackboxCaptureEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(capture: BlackboxCaptureEntity): Long

  @Query("DELETE FROM blackbox_captures WHERE id NOT IN (SELECT id FROM blackbox_captures ORDER BY timestampMs DESC LIMIT 10)")
  suspend fun trimToTen()

  @Query("DELETE FROM blackbox_captures WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM blackbox_captures")
  suspend fun deleteAll()
}
