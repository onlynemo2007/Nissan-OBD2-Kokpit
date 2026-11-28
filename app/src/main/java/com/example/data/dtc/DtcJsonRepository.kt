package com.example.data.dtc

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.InputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads and queries the local JSON DTC database (`assets/dtc_catalog.json`)
 * and provides an SAE J2012 structural decoder fallback for unknown codes.
 */
class DtcJsonRepository(
  private val streamProvider: () -> InputStream,
) {
  constructor(context: Context) : this({ context.assets.open("dtc_catalog.json") })

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
  private var catalogByCode: Map<String, DtcCatalogEntry> = emptyMap()
  private var orderedEntries: List<DtcCatalogEntry> = emptyList()

  suspend fun ensureLoaded() {
    if (catalogByCode.isNotEmpty()) return
    withContext(Dispatchers.IO) {
      loadSync()
    }
  }

  fun loadSync() {
    if (catalogByCode.isNotEmpty()) return
    val jsonText = streamProvider().bufferedReader(Charsets.UTF_8).use { it.readText() }
    val adapter = moshi.adapter(DtcCatalogFile::class.java)
    val parsed = adapter.fromJson(jsonText)
    if (parsed != null) {
      orderedEntries = parsed.entries
      catalogByCode = parsed.entries.associateBy { it.code.uppercase(Locale.ROOT) }
    }
  }

  fun allEntries(): List<DtcCatalogEntry> {
    if (orderedEntries.isEmpty()) loadSync()
    return orderedEntries
  }

  fun searchCatalog(query: String): List<TranslatedDtc> {
    if (orderedEntries.isEmpty()) loadSync()
    val q = query.trim().lowercase(Locale.ROOT)
    val matched =
      if (q.isEmpty()) {
        orderedEntries
      } else {
        orderedEntries.filter { entry ->
          entry.code.lowercase(Locale.ROOT).contains(q) ||
            entry.title.lowercase(Locale.ROOT).contains(q) ||
            entry.system.lowercase(Locale.ROOT).contains(q) ||
            entry.description.lowercase(Locale.ROOT).contains(q)
        }
      }
    return matched.map { entry -> entry.toTranslated(DtcStatus.MANUAL) }
  }

  fun translate(rawCode: String, status: DtcStatus): TranslatedDtc {
    if (catalogByCode.isEmpty()) loadSync()
    val code = rawCode.trim().uppercase(Locale.ROOT)
    val exact = catalogByCode[code]
    if (exact != null) {
      return exact.toTranslated(status)
    }
    return buildSaeFallback(code, status)
  }

  fun translateAll(
    storedCodes: List<String>,
    pendingCodes: List<String>,
  ): List<TranslatedDtc> {
    if (catalogByCode.isEmpty()) loadSync()
    val stored = storedCodes.distinct().map { translate(it, DtcStatus.STORED) }
    val pending = pendingCodes.distinct().map { translate(it, DtcStatus.PENDING) }
    return stored + pending
  }

  private fun DtcCatalogEntry.toTranslated(status: DtcStatus): TranslatedDtc {
    val parsedSeverity =
      when (severity.uppercase(Locale.ROOT)) {
        "TINGGI" -> DtcSeverity.TINGGI
        "RINGAN" -> DtcSeverity.RINGAN
        else -> DtcSeverity.SEDANG
      }
    return TranslatedDtc(
      code = code.uppercase(Locale.ROOT),
      status = status,
      system = system,
      severity = parsedSeverity,
      title = title,
      description = description,
      causes = causes,
      solutions = solutions,
      isFromLocalCatalog = true,
    )
  }

  private fun buildSaeFallback(code: String, status: DtcStatus): TranslatedDtc {
    val domain =
      when (code.firstOrNull()) {
        'P' -> "Powertrain (Mesin & Transmisi)"
        'C' -> "Chassis (Rem ABS, Kemudi & Suspensi)"
        'B' -> "Body (Kabin, AC & Keselamatan SRS)"
        'U' -> "Network (Jaringan Komunikasi CAN/Bus)"
        else -> "Sistem Kendaraan Umum"
      }

    val scope =
      when (code.getOrNull(1)) {
        '0' -> "Kode Standar Umum SAE/ISO"
        '1' -> "Kode Khusus Pabrikan Kendaraan"
        '2' -> "Kode Standar Tambahan SAE/ISO"
        '3' -> "Kode Khusus Pabrikan / Cadangan"
        else -> "Kode Diagnostik"
      }

    val subsystem =
      if (code.firstOrNull() == 'P') {
        when (code.getOrNull(2)) {
          '0' -> "Pengukuran Bahan Bakar, Udara & Kontrol Emisi Tambahan"
          '1', '2' -> "Pengukuran Bahan Bakar & Udara (Sirkuit Injeksi)"
          '3' -> "Sistem Pengapian atau Misfire"
          '4' -> "Kontrol Emisi Tambahan (Katalis, EGR, EVAP)"
          '5' -> "Kontrol Kecepatan Kendaraan & Putaran Idle"
          '6' -> "Sirkuit Komputer ECU & Keluaran Tambahan"
          '7', '8', '9' -> "Sistem Transmisi"
          else -> "Subsistem Powertrain"
        }
      } else {
        scope
      }

    val severity =
      when {
        code.startsWith("P03") || code.startsWith("P06") || code.startsWith("U01") -> DtcSeverity.TINGGI
        code.startsWith("P04") || code.startsWith("B") -> DtcSeverity.RINGAN
        else -> DtcSeverity.SEDANG
      }

    return TranslatedDtc(
      code = code,
      status = status,
      system = domain,
      severity = severity,
      title = "$code — $scope ($subsystem)",
      description =
        "Kode $code belum tercatat secara spesifik di kamus JSON lokal, namun berdasarkan struktur standar SAE J2012 kode ini termasuk $scope pada $domain — bagian $subsystem.",
      causes =
        listOf(
          "Sensor atau aktuator terkait pada $subsystem membaca nilai di luar batas ECU",
          "Soket kabel longgar, kotor, atau teroksidasi pada rangkaian terkait",
          "Variasi definisi khusus pabrikan untuk kode tipe ${code.take(2)}xxx",
        ),
      solutions =
        listOf(
          "Catat kode $code beserta respons mentah hex dan cek buku panduan servis sesuai merek mobil",
          "Periksa kondisi sekring, soket kabel, dan sensor di area $subsystem",
          "Simpan laporan PDF sebelum melakukan penghapusan kode agar riwayat tidak hilang",
        ),
      isFromLocalCatalog = false,
    )
  }
}
