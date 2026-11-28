package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [
    VehicleEntity::class,
    ServiceRecordEntity::class,
    TripRecordEntity::class,
    ScanHistoryEntity::class,
    BlackboxCaptureEntity::class,
  ],
  version = 1,
  exportSchema = false,
)
abstract class KokpitDatabase : RoomDatabase() {
  abstract fun vehicleDao(): VehicleDao
  abstract fun serviceRecordDao(): ServiceRecordDao
  abstract fun tripRecordDao(): TripRecordDao
  abstract fun scanHistoryDao(): ScanHistoryDao
  abstract fun blackboxDao(): BlackboxDao

  companion object {
    @Volatile
    private var INSTANCE: KokpitDatabase? = null

    fun getInstance(context: Context): KokpitDatabase =
      INSTANCE
        ?: synchronized(this) {
          INSTANCE
            ?: Room.databaseBuilder(
                context.applicationContext,
                KokpitDatabase::class.java,
                "kokpit_obd.db",
              )
              .build()
              .also { INSTANCE = it }
        }
  }
}
