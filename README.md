# Kokpit OBD — Pemindai OBD-II Bluetooth & Wi-Fi

Aplikasi Android mandiri berbahasa Indonesia untuk membaca data sensor real-time, kode kesalahan kendaraan (DTC), status kesiapan ECU, perjalanan, serta diagnostik konektivitas ELM327 melalui Bluetooth Classic SPP dan Wi-Fi TCP. Dilengkapi database kamus DTC berbasis file JSON lokal untuk langsung menampilkan deskripsi masalah dan potensi solusi saat scanner menerima kode kesalahan, serta Mode Demo simulasi dan tampilan adaptif ponsel hingga head unit.
<br><img width="240" height="480" alt="screenshot_1" src="https://github.com/user-attachments/assets/84394081-3d61-468a-a09a-92a505cc5eca" /></br>
<br><img width="240" height="480" alt="screenshot_2" src="https://github.com/user-attachments/assets/ccd96952-3782-4405-ac26-911d0a3d28c6" /></br>
<br><img width="240" height="480" alt="screenshot_3" src="https://github.com/user-attachments/assets/fa2ae5e5-6b31-4a59-84af-4a6bc51a09fc" /></br>
<br><img width="240" height="480" alt="screenshot_4" src="https://github.com/user-attachments/assets/f1c667b9-9a55-47c2-ae73-dc41ee74e48b" /></br>
<br><img width="240" height="480" alt="screenshot_5" src="https://github.com/user-attachments/assets/bea2966f-053f-456c-b572-09cc6f597384" /></br>

### User Review & Critical Decisions

> [!IMPORTANT]
> Pilihan produk berikut telah dikonfirmasi pada tahap klarifikasi dan revisi:
> - **Cakupan Fitur (v0.4 Lengkap)**: Mencakup 11 menu potret, 9 kelompok fitur, Mode Demo/Simulasi, transportasi ELM327 Bluetooth Classic SPP & Wi-Fi TCP, Diagnostik DTC (Mode 03/07 & Mode 04 aman), Uji Aki, Blackbox 60 detik, Perjalanan/BBM/Garasi, Pro Head Unit Cockpit adaptif, serta Uji Profil Koneksi (termasuk uji profil OBD-II & probe K-Line baca-saja eksperimental).
> - **Terjemahan DTC via Database JSON Lokal**: Aplikasi menyertakan file JSON kamus DTC lokal terstruktur (kode DTC, sistem terkait, tingkat keparahan, deskripsi masalah berbahasa Indonesia, kemungkinan penyebab, dan potensi solusi/langkah pemeriksaan) yang langsung dimuat untuk menerjemahkan kode dari scanner secara instan.
> - **Penyimpanan Offline Lokal**: Seluruh garasi kendaraan, catatan servis, riwayat trip, hasil scan DTC, dan rekaman blackbox disimpan lokal di perangkat tanpa akun atau server cloud, dilengkapi ekspor laporan PDF, telemetri CSV, dan backup/restore JSON melalui pemilih dokumen sistem Android.
> - **Gaya Visual Kokpit Otomotif**: Tema gelap kontras tinggi bergaya instrumen kokpit malam sebagai bawaan utama, lengkap dengan opsi tema Terang dan Ikuti Sistem serta 6 skema warna aksen dan kustomisasi tipografi.
> - **Bahasa Antarmuka**: Sepenuhnya berbahasa Indonesia sesuai dokumen referensi Kokpit OBD.

- **Batasan Keamanan & Perangkat Keras**: Mode 04 (hapus DTC) hanya tersedia di halaman Diagnostik dengan konfirmasi dua tahap dan validasi kecepatan ECU `0 km/jam` dua kali sesaat sebelum pengiriman. Pengujian di perangkat keras nyata (adaptor Bluetooth/Wi-Fi dan kendaraan) tetap memerlukan verifikasi aman di lokasi parkir berventilasi.

---

### 1. Overview & Core Concept

- **What It Does**: Menghubungkan ponsel atau head unit Android ke adaptor ELM327 (Bluetooth Classic SPP atau Wi-Fi TCP) untuk memantau PID OBD-II secara langsung, memindai DTC (Mode 03/07) dan langsung menerjemahkannya melalui database JSON lokal menjadi deskripsi masalah serta potensi solusi, melakukan uji kompatibilitas protokol & profil koneksi (v0.4), mencatat perjalanan dan estimasi BBM berbasis MAF, merekam blackbox 60 sampel, serta menghasilkan laporan inspeksi PDF dan ekspor data CSV/JSON.
- **Target Audience / Persona**: Pemilik kendaraan, penggemar otomotif DIY, dan teknisi lapangan di Indonesia yang menggunakan ponsel harian atau head unit Android di mobil untuk memantau kesehatan mesin dan mendiagnosis kode kerusakan secara mandiri tanpa langganan atau ketergantungan internet.
- **Key Value**: Mengubah kode heksadesimal mentah ECU (`P0300`, `P0171`, `P0420`, dll.) menjadi informasi diagnostik berbahasa Indonesia yang mudah dipahami (deskripsi, penyebab umum, potensi solusi) secara luring seketika, sekaligus menjaga kedalaman teknis (respons mentah ECU, terminal baca-saja, uji protokol CAN/KWP/ISO 9141-2).

---

### 2. User Experience & Visual Design

- **Key User Flows**:
  1. **Peluncuran Pertama & Mode Demo**: Aplikasi terbuka langsung pada **Dashboard** dengan lencana status **SIMULASI** yang jelas (RPM, kecepatan, suhu coolant, voltase aki, dan widget bergerak realistis) sehingga pengguna langsung memahami instrumen tanpa adaptor terpasang.
  2. **Koneksi Adaptor Nyata**: Pengguna membuka tab **Koneksi** → mematikan Mode Demo → memilih perangkat **Bluetooth Classic SPP** yang sudah dipasangkan (meminta izin `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN` di runtime bila Android 12+) atau memasukkan alamat IP & port **Wi-Fi TCP** (mis. `192.168.0.10:35000`) → memilih protokol (`Otomatis`, `CAN 11-bit/500`, `KWP Fast`, `KWP Slow`, `ISO 9141-2`) dan timeout → memantau inisialisasi `ATZ/ATE0/ATL0/ATS0/ATSP` pada **Status Koneksi**.
  3. **Diagnostik DTC Instan via JSON Lokal, PDF & Mode 04**: Di tab **Diagnostik**, pengguna menjalankan scan Mode 03 (tersimpan) & Mode 07 (pending). Begitu respons mentah diterima dari scanner, parser mengekstrak kode DTC dan langsung mencocokkannya dengan database JSON lokal untuk menampilkan kartu hasil berisi: **Kode DTC & Status (Tersimpan/Pending)**, **Kategori Sistem** (mis. Pengapian, Bahan Bakar, Emisi, Transmisi), **Deskripsi Masalah**, **Kemungkinan Penyebab**, dan **Potensi Solusi / Langkah Cek Awal** (beserta fallback penjelasan struktur kode SAE J2012 bila kode pabrikan khusus belum ada di kamus). Pengguna juga dapat mencari kode secara manual di kamus DTC, menyimpan/membagikan **Laporan PDF**, atau menghapus kode via **Mode 04** (hanya aktif saat kecepatan `0 km/jam` dan melewati 2 dialog konfirmasi).
  4. **Uji Profil Koneksi v0.4**: Jika adaptor tersambung tetapi ECU diam, pengguna membuka **Status Koneksi → Uji Profil Livina 2007** (uji berurutan protokol OBD-II + opsi probe K-Line CONSULT-II baca-saja eksperimental dengan tombol salin laporan).
  5. **Pemantauan Kokpit & Perkakas**: Pengguna berpindah ke **Gauge** (6 dial analog/busur presisi), **Sensor** (daftar PID live, favorit, dan grafik hingga 3 sensor sekaligus + ekspor CSV), **Uji Aki** (grafik voltase ATRV, min/max, penandaan manual kontak ON & idle), **Perjalanan & Perawatan** (trip aktif berbasis kecepatan & estimasi BBM MAF, garasi multi-kendaraan, odometer manual, catatan servis, backup/restore JSON, serta kontrol sesi media Android), atau **Pro Head Unit Cockpit** (5 workspace terintegrasi).
  6. **Navigasi 11 Menu & 9 Kelompok Fitur**: Navigasi bawah menampilkan 5 pintasan utama (*Dashboard*, *Koneksi*, *Sensor*, *Diagnostik*, *Lainnya*). Menu **Lainnya** menjadi direktori lengkap ke seluruh **11 menu potret** dan **9 kelompok fitur** beserta kamus DTC, panduan port OBD, personalisasi tema/warna/huruf, satuan, dan ambang peringatan mesin.

- **Visual Identity & Theme**:
  - *Aesthetic Direction*: **Precision Automotive Cockpit** — terinspirasi panel kluster instrumen mobil modern dengan kontras tajam, garis skala presisi, keterbacaan angka seketika (*at-a-glance legibility*), dan tanpa dekorasi berlebih.
  - *Color Palette & Mood*:
    - Mode Gelap (bawaan): Latar dasar obsidian pekat (`#0B0F14`), permukaan panel bertingkat (`#131A22` dan `#1B2430`), teks utama putih dingin (`#F1F5F9`), teks sekunder abu teknis (`#94A3B8`).
    - 6 Skema Warna Aksen yang dapat dipilih pengguna di menu Personalisasi: *Cyan Telekom*, *Amber Takometer*, *Emerald Eco*, *Crimson Sport*, *Cobalt Malam*, dan *Titanium Monokrom*.
    - Warna Semantik Peringatan: Hijau normal (`#10B981`), Kuning perhatian/simulasi (`#F59E0B`), Merah bahaya/MIL/overheat (`#EF4444`).
    - Dukungan penuh tema **Terang** (permukaan terang kontras tinggi `#F8FAFC` / `#FFFFFF`) dan **Ikuti Sistem** melalui `Theme.kt`.
  - *Typography & Hierarchy*:
    - Angka kecepatan, RPM, voltase, dan kode DTC/heksadesimal menggunakan jenis huruf monospace presisi (`JetBrains Mono` / `Roboto Mono`) dengan *tabular numerals*.
    - Judul dan label UI menggunakan `Space Grotesk` dan `Plus Jakarta Sans` yang bersih, diunduh lokal ke sumber daya font. Tersedia pilihan 3 jenis huruf, ketebalan, dan 4 ukuran skala di menu Personalisasi.
  - *Component Styling & Layout*:
    - **Adaptif (`Compact` vs `Medium/Expanded >= 600dp`)**: Pada potret/layar sempit digunakan `NavigationBar` bawah dengan `WindowInsets.navigationBars` dan tata letak vertikal dapat digulir. Pada layar lanskap dengan lebar minimal `600.dp`, panel kiri **Kokpit Tetap** (ringkasan kecepatan, RPM, suhu, voltase, status koneksi/SIMULASI, dan navigasi workspace) tetap berada di sisi kiri sementara konten fitur aktif dirender di panel kanan (*Split Cockpit* 5 area: Ringkasan ECU, Aki & Starter, Mobil Boros, Blackbox 60d, Inspeksi PDF).
    - **Kanvas Kustom**: Dial gauge speedometer/RPM/coolant/voltase, grafik live multi-sensor (normalisasi per kanal), grafik aki, dan grafik trip 7 hari digambar langsung menggunakan `Canvas` Compose berbasis `DrawScope.size` agar responsif di segala orientasi.
    - **Dialog HUD Cermin**: Alat HUD menampilkan kecepatan dan RPM ukuran raksasa dalam dialog kontras tinggi dengan toggle pencerminan horizontal untuk pantulan kaca depan.

- **Interactive Feedback & Motion**:
  - Animasi jarum gauge dan transisi nilai menggunakan `animateFloatAsState` dengan kurva `spring()` yang responsif namun halus.
  - Kartu hasil DTC dapat diperluas (*expandable*) untuk melihat detail penyebab, daftar potensi solusi langkah demi langkah, serta respons hex mentah ECU.
  - Status `—` ditampilkan eksplisit bila PID tidak didukung atau data berumur lebih dari 30 detik (bukan angka `0`), disertai banner peringatan kuning bila suhu coolant melebihi ambang atau voltase aki keluar rentang aman.

---

### 3. Key Product Decisions & Trade-Offs

- **Decision 1: Database Kamus DTC Berbasis File JSON Lokal (`assets`)**
  - *Chosen Approach*: Menyimpan katalog kode kesalahan OBD-II dalam file JSON lokal di dalam aset aplikasi yang diparsing satu kali secara asinkron (`Dispatchers.IO`) menjadi peta `Map<String, DtcCatalogEntry>` di memori (`DtcRepository`). Setiap entri memuat `code`, `system`, `severity`, `description`, `causes` (daftar penyebab umum), dan `solutions` (daftar potensi solusi/pemeriksaan). Untuk kode pabrikan khusus (`P1xxx`/`B1xxx`/`C1xxx`/`U1xxx`) yang tidak ada di JSON, disediakan *fallback decoder* berbasis standar SAE J2012 (huruf sistem `P/B/C/U`, tipe `0/1/2/3`, dan subsistem digit ke-3).
  - *Why*: Pencarian langsung `O(1)` tanpa jeda jaringan saat pemindaian berlangsung di garasi atau jalan, sangat mudah diperbarui/diperluas cukup dengan mengedit file JSON, dan tetap informatif meskipun ECU mengembalikan kode spesifik pabrikan.
  - *Alternatives Considered*: Menyimpan kamus statis di dalam kode Kotlin (`when`/`mapOf`) — ditolak karena sulit dirawat, menyulitkan penambahan ratusan kode, dan tidak sesuai permintaan database JSON lokal; atau API daring — ditolak karena aplikasi harus 100% andal secara luring.

- **Decision 2: Mesin Protokol ELM327 Ganda (Transport Nyata + Simulator Demo)**
  - *Chosen Approach*: Abstraksi antarmuka `ElmTransport` dengan tiga implementasi: `BluetoothSppTransport` (RFCOMM SPP UUID standar `00001101-0000-1000-8000-00805F9B34FB`), `WifiTcpTransport` (Socket TCP dengan timeout terkonfigurasi), dan `DemoElmTransport` (simulator ECU/PID/DTC interaktif).
  - *Why*: Memisahkan protokol AT/OBD-II dari jalur fisik memungkinkan parser respons mentah, penerjemah DTC JSON, uji kompatibilitas, uji profil v0.4, dan pengaman Mode 04 bekerja identik baik pada mode simulasi maupun adaptor ELM327 sungguhan.
  - *Alternatives Considered*: Menghardcode nilai dummy langsung di UI — ditolak karena tidak menguji parser heksadesimal dan alur dekode DTC nyata.

- **Decision 3: Penyimpanan Luring Lokal (Room + DataStore + SAF)**
  - *Chosen Approach*: Menggunakan **Room** untuk data terstruktur (kendaraan di garasi, odometer manual, catatan perawatan, riwayat scan DTC lengkap dengan hasil terjemahan, riwayat trip 7 hari, hingga 10 capture terakhir Blackbox 60 detik), **Preferences DataStore** untuk pengaturan koneksi, satuan, ambang peringatan, skema warna, tema, dan font; serta **Storage Access Framework (`CreateDocument` / `OpenDocument`)** dan Android `PdfDocument` untuk ekspor PDF, CSV, dan backup/restore JSON.
  - *Why*: Sesuai pilihan pengguna dan prinsip aplikasi mandiri tanpa server; tidak memerlukan izin penyimpanan luas yang dilarang Play Policy (`READ_EXTERNAL_STORAGE`), aman saat aplikasi ditutup, dan portabel lewat ekspor JSON.
  - *Alternatives Considered*: Firebase Firestore / akun login — ditolak sesuai keputusan pengguna untuk menjaga privasi penuh dan operasional 100% offline.

- **Decision 4: Proteksi Keselamatan Ketat untuk Mode 04, Terminal, dan Lifecycle Latar Belakang**
  - *Chosen Approach*: Perintah `04` diblokir di terminal baca-saja (hanya mengizinkan Mode `01`, `ATI`, `ATDP`, `ATRV`) dan hanya dapat dijalankan dari menu Diagnostik setelah verifikasi dua dialog konfirmasi + pembacaan ulang kecepatan ECU (`PID 010D`) tepat `0 km/jam` dua kali termasuk sesaat sebelum pengiriman. Saat aplikasi masuk latar belakang (`ON_STOP`), koneksi diputus aman, trip aktif disimpan ke Room, dan *auto-reconnect* hanya berjalan selama aplikasi terlihat.
  - *Why*: Menghindari perubahan status ECU yang tidak disengaja dan mematuhi aturan keamanan berkendara.

---

### 4. Technical Architecture & Data Strategy *(Technical Reference)*

- **Architecture & Component Diagram**:

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        UI Layer (Jetpack Compose)                       │
│  ┌──────────────────────────┐    ┌───────────────────────────────────┐  │
│  │   Potret (< 600dp)       │    │   Lanskap / Head Unit (>= 600dp)  │  │
│  │  NavigationBar (5 Tab)   │    │  Panel Kokpit Kiri + 5 Workspace  │  │
│  └────────────┬─────────────┘    └─────────────────┬─────────────────┘  │
│               └──────────────────┬─────────────────┘                    │
│                                  ▼                                      │
│        11 Layar Menu & 9 Kelompok Fitur (Theme / Font / Satuan)         │
└──────────────────────────────────┬──────────────────────────────────────┘
                                   │ collectAsStateWithLifecycle()
                                   ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                   Presentation & Domain Coordinators                    │
│  ┌─────────────────┐  ┌──────────────────┐  ┌────────────────────────┐  │
│  │  ObdViewModel   │  │ DiagnosticsEngine│  │ Trip & Blackbox Tracker│  │
│  │ (StateFlows UI) │  │ - Hex DTC Parser │  │ (MAF Fuel, 60s Ring    │  │
│  │                 │  │ - Mode 04 Guard  │  │  Buffer, Auto-Trigger) │  │
│  │                 │  │ - Livina Tester  │  └───────────┬────────────┘  │
│  └────────┬────────┘  └────────┬─────────┘              │               │
└───────────┼────────────────────┼────────────────────────┼───────────────┘
            │                    │                        │
            ▼                    ▼                        ▼
┌─────────────────────────────────────────────────────────────────────────┐
│                     OBD-II & Persistence Data Layer                     │
│  ┌──────────────────────────┐  ┌─────────────────────────────────────┐  │
│  │    ElmSessionManager     │  │   DtcJsonRepository (Aset Lokal)    │  │
│  │ - Command Queue/Timeout  │  │ - Muat database dtc_catalog.json    │  │
│  │ - Hex & PID 01xx Parser  │  │ - Terjemahkan kode -> Deskripsi,    │  │
│  │ - Staleness Guard (30s)  │  │   Penyebab & Potensi Solusi (+SAE)  │  │
│  ├────────────┬─────────────┤  └─────────────────────────────────────┘  │
│  │BluetoothSPP│ WifiTcp /   │  ┌─────────────────────────────────────┐  │
│  │Transport   │DemoTransport│  │           LocalRepository           │  │
│  └────────────┴─────────────┘  │ - Room DB (Garasi, Servis, Trip,    │  │
│                                │   DTC History, Blackbox)            │  │
│                                │ - DataStore (Tema, Satuan, Koneksi) │  │
│                                │ - Export (PDF, CSV, JSON Backup)    │  │
│                                └─────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────────────┘
```

- **Data Model & State**:
  - **Database Kamus DTC JSON Lokal (`DtcCatalogEntry` & `TranslatedDtc`)**:
    - Skema objek pada file aset JSON lokal: `code` (mis. `"P0300"`), `system` (mis. `"Sistem Pengapian"`), `severity` (`"RINGAN"` | `"SEDANG"` | `"TINGGI"`), `title` (judul singkat masalah), `description` (penjelasan teknis dan gejala yang dirasakan pengemudi), `causes` (array daftar kemungkinan penyebab), dan `solutions` (array langkah perbaikan/pengecekan awal).
    - Saat scanner mem-parsing respons Mode `03`/`07` (mis. `43 03 00 01 71 ...`), setiap kode langsung dipetakan menjadi `TranslatedDtc` berisi status (`Tersimpan` / `Pending`), metadata kamus JSON (atau deskripsi struktural SAE J2012 jika kode tidak tercatat), serta penanda apakah berasal dari kamus lokal atau fallback standar.
  - **Telemetri Live (`TelemetrySnapshot`)**: Menampung nilai terukur dan timestamp untuk Kecepatan (`010D`), RPM (`010C`), Suhu Coolant (`0105`), Intake Air Temp (`010F`), Beban Mesin (`0104`), Throttle (`0111`), MAP (`010B`), STFT (`0106`), LTFT (`0107`), MAF (`0110`), Sensor O2 (`0114`), Tekanan Bahan Bakar (`010A`), Tegangan Modul ECU (`0142`), Jarak sejak DTC dihapus (`0131`), Status MIL & Readiness (`0101`), dan Voltase Adaptor (`ATRV`). Nilai berumur `> 30 detik` otomatis ditandai `null` (`—`).
  - **Entitas Room Lokal**:
    - `VehicleEntity`: Profil kendaraan (nama, merek/model, tahun, mesin, odometer manual, status aktif).
    - `ServiceRecordEntity`: Catatan perawatan berkala terhubung ke kendaraan.
    - `TripRecordEntity`: Riwayat perjalanan (jarak kecepatan ECU, rata-rata, estimasi BBM MAF 14,7:1 & 745 g/L, penanda `isDemo`).
    - `ScanHistoryEntity`: Riwayat scan DTC (timestamp, jumlah DTC, status MIL, daftar kode + ringkasan terjemahan, respons mentah, penanda `isDemo`).
    - `BlackboxCaptureEntity`: Maksimal 10 capture terakhir (hingga 60 sampel telemetri, pemicu manual atau suhu dengan cooldown 45 detik, penanda `isDemo`).
  - **Preferensi DataStore (`AppPreferences`)**: Mode demo, tipe koneksi (`BLUETOOTH`/`WIFI`), MAC/IP & Port, protokol ELM (`ATSP 0..6`), timeout respons, auto-reconnect, tema (`DARK`/`LIGHT`/`SYSTEM`), 6 skema aksen, font/ketebalan/ukuran, satuan (`km/h`/`mph`, `°C`/`°F`, `km/L`/`L/100km`), widget aktif, skala gauge, dan ambang peringatan.

- **Interactive Component & State Mapping**:
  - **Scanner & Penerjemah DTC Instan**: Saat tombol *Scan DTC* ditekan (atau saat pengujian kode di kamus), `DiagnosticsEngine` mengirim `0101`, `0131`, `03`, dan `07`, mendekode byte DTC 2-byte sesuai standar OBD-II (`P/C/B/U` + 4 digit hex), lalu memanggil `DtcJsonRepository.translate(code)` secara langsung. Hasilnya langsung memperbarui `StateFlow` UI dengan daftar kartu DTC lengkap (deskripsi masalah + potensi solusi) dan menyimpannya ke `ScanHistoryEntity`. Fitur pencarian kamus DTC juga memakai `DtcJsonRepository` yang sama sehingga pengguna dapat mencari kode atau kata kunci gejala (mis. `"misfire"`, `"oksigen"`, `"p0171"`).
  - **Kontrol Koneksi & Demo**: Toggle Mode Demo memutus transportasi fisik saat diaktifkan, atau membuka pemilih perangkat Bluetooth yang sudah *paired* / formulir IP & port Wi-Fi saat dimatikan dengan permintaan izin runtime `BLUETOOTH_CONNECT`/`BLUETOOTH_SCAN`.
  - **Polling & Grafik Multi-Sensor**: `ElmSessionManager` melakukan polling PID yang didukung (`0100`/`0120`/`0140`) secara berurutan; layar Sensor mendukung favorit, grafik 3 sensor ternormalisasi, dan ekspor CSV via SAF.
  - **PDF, Mode 04, Uji Aki, Timer & Media**: Ekspor PDF merender hasil scan beserta deskripsi & solusi DTC menggunakan `PdfDocument`; Mode 04 mensyaratkan 2 konfirmasi + 2x cek `010D == 0`; Uji Aki merekam min/max `ATRV` dengan penandaan manual ON/Idle; Timer 0–60/0–100/402m menghitung dari sampel kecepatan; Kontrol Media meneruskan tombol play/pause/next/prev ke sesi audio aktif Android.

- **Key Sequences & Integrations**:
  - **Urutan Inisialisasi Adaptor ELM327**: `ATZ` → `ATE0` → `ATL0` → `ATS0` → `ATSP<n>` → `ATI` / `ATDP` / `ATRV` → `0100`.
  - **Alur Penerjemahan DTC**: `Mode 03 / 07 Raw Hex` → `DtcHexDecoder` (ekstrak kode 5 karakter seperti `P0301`, abaikan `0000` padding, dukung format CAN ISO-TP maupun K-Line sederhana) → `DtcJsonRepository.lookup(code)` (cocokkan dari JSON lokal) → `TranslatedDtc` (tampilkan langsung di UI beserta deskripsi & potensi solusi + simpan ke riwayat).
  - **Urutan Uji Profil Livina 2007 (v0.4)**: Konfirmasi aman → uji berurutan `ATSP6`, `ATSP5`, `ATSP4`, `ATSP3` dengan `0100`/`010C` → tampilkan `PILIHAN=<kode>` & `RESPONS OBD-II POSITIF` bila berhasil → opsi terapkan profil → opsi probe K-Line CONSULT-II baca-saja eksperimental (`header 10/FC`) + salin laporan.
