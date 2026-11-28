package com.example

import android.app.Application
import com.example.data.dtc.DtcJsonRepository
import com.example.data.export.ExportManager
import com.example.data.local.KokpitDatabase
import com.example.data.local.KokpitRepository
import com.example.data.local.PreferencesStore

class KokpitObdApp : Application() {
  lateinit var dtcRepository: DtcJsonRepository
    private set
  lateinit var kokpitRepository: KokpitRepository
    private set
  lateinit var exportManager: ExportManager
    private set

  override fun onCreate() {
    super.onCreate()
    dtcRepository = DtcJsonRepository(this)
    val db = KokpitDatabase.getInstance(this)
    val prefs = PreferencesStore(this)
    kokpitRepository = KokpitRepository(db, prefs)
    exportManager = ExportManager(this)
  }
}
