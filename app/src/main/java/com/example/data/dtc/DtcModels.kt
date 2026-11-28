package com.example.data.dtc

import com.squareup.moshi.JsonClass

enum class DtcStatus(val label: String) {
  STORED("Tersimpan (Mode 03)"),
  PENDING("Pending (Mode 07)"),
  MANUAL("Pencarian Kamus"),
}

enum class DtcSeverity(val label: String) {
  RINGAN("Ringan"),
  SEDANG("Sedang"),
  TINGGI("Tinggi"),
}

@JsonClass(generateAdapter = true)
data class DtcCatalogFile(
  val version: String,
  val language: String,
  val entries: List<DtcCatalogEntry>,
)

@JsonClass(generateAdapter = true)
data class DtcCatalogEntry(
  val code: String,
  val system: String,
  val severity: String,
  val title: String,
  val description: String,
  val causes: List<String>,
  val solutions: List<String>,
)

data class TranslatedDtc(
  val code: String,
  val status: DtcStatus,
  val system: String,
  val severity: DtcSeverity,
  val title: String,
  val description: String,
  val causes: List<String>,
  val solutions: List<String>,
  val isFromLocalCatalog: Boolean,
)
