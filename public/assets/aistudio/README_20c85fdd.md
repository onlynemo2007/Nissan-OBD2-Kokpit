# Kokpit OBD — versi 0.4.0

Aplikasi Android mandiri yang terinspirasi dari fitur dan tampilan situs monitormobil.biz.id, **bukan aplikasi resmi atau salinan kode sumbernya**. Versi ini mendukung Android 6/API 23 ke atas, potret, dan lanskap. Pada lanskap dengan lebar minimal 600 dp, panel kokpit tetap ada di kiri dan konten ada di kanan. Pada layar lanskap lebih sempit, konten tetap dapat digulir.

## Uji koneksi Grand Livina 2007 (baru di v0.4)

Versi ini menambahkan diagnostik untuk mencari penyebab adaptor tersambung tetapi ECU tidak merespons. Ini **bukan implementasi lengkap Nissan CONSULT-II** dan tidak menjamin kompatibilitas mobil atau adaptor. Nomor mesin HR15DE, HR16DE atau MR18DE dan jenis protokol ECU harus dikonfirmasi pada kendaraan; bodi/tahun saja tidak membuktikan jenis protokol.

1. Parkir dengan rem parkir terpasang, posisi P/netral, kontak ON; bila mesin perlu hidup, lakukan di luar ruangan atau tempat berventilasi. Jangan operasikan sambil mengemudi.
2. Pasangkan ELM327 Bluetooth Classic di Android, matikan mode demo, lalu hubungkan dari **Pengaturan Koneksi**. Tunggu adaptor selesai disiapkan. Koneksi Bluetooth hanya menunjukkan hubungan ponsel ke adaptor, bukan keberhasilan ECU.
3. Buka **Status Koneksi → Uji profil Livina 2007 — OBD-II** dan setujui konfirmasi. Uji mencoba CAN 11-bit/500 kbps (6), KWP fast (5), KWP slow (4), dan ISO 9141-2 (3), berdasarkan respons 0100 atau 010C generik. Uji memerlukan waktu beberapa menit; jangan cabut adaptor selama proses. Respons positif bukan bukti CONSULT-II.
4. Bila laporan menyebut **PILIHAN=...** dan **RESPONS OBD-II POSITIF**, pilih **Pakai profil OBD-II hasil uji**, kemudian sambungkan ulang. Data live tetap terbatas ke PID OBD-II yang didukung mobil.
5. Bila generik gagal, **Uji CONSULT-II K-Line eksperimental** hanya mengirim dua permintaan baca khusus menggunakan contoh komunitas KWP fast, header 10/FC dan menampilkan respons mentah. Contoh, urutan inisialisasi, sesi, framing, dan hasil belum divalidasi untuk ECU Livina pengguna; percobaan bisa gagal meskipun mobil mendukung CONSULT-II. Tidak ada parser maupun data live CONSULT-II. Uji ini tidak menghapus DTC, mengubah coding, menjalankan actuator test, atau menyetel parameter ECU, tetapi menginisialisasi komunikasi, sehingga gunakan hanya ketika aman dan bila setuju.
6. Tekan **Salin laporan uji Livina** dan kirimkan teksnya untuk analisis. Bagikan hanya informasi kendaraan yang Anda nyaman berikan. Laporan disimpan hanya selama aplikasi berjalan; menutup aplikasi menghapusnya. Jika timeout memutus adaptor, sambungkan ulang dan kirim laporan yang tersisa.

Uji K-Line dan CAN butuh dukungan pin serta firmware adaptor yang benar; beberapa adaptor ELM tiruan tidak mendukungnya meski Bluetooth terhubung. Periksa kontak ON, suplai/soket dan adaptor K-Line berkualitas; jangan menjumper pin atau memodifikasi instalasi. Bila uji belum berhasil, teknisi dengan scanner Nissan yang sesuai dapat mengonfirmasi protokol, ECU dan kondisi K-Line/CAN. Timeout pengaturan merupakan batas minimum untuk perintah tertentu; reset dan tes protokol bisa menggunakan waktu tunggu lebih panjang. Pekerjaan dilakukan tanpa kendaraan, ECU atau adaptor fisik: tes mock hanya memverifikasi alur simulasi.

## 11 menu potret

Buka **Lainnya** di navigasi bawah untuk melihat semua menu:

1. **Dashboard** — kecepatan, widget sensor, gauge dan odometer manual.
2. **Gauge** — enam gauge RPM, kecepatan, suhu coolant, voltase adaptor, beban dan throttle.
3. **Diagnostik** — scan DTC, status MIL, readiness, jarak sejak penghapusan kode, riwayat dan laporan PDF.
4. **Uji Aki** — grafik voltase adaptor, rekam nilai minimum/maksimum dan penandaan manual kondisi kontak ON maupun idle.
5. **Sensor** — sensor live, favorit dan grafik tunggal.
6. **Status Koneksi** — kondisi ECU/adaptor dan uji kompatibilitas baca-saja.
7. **Pengaturan Koneksi** — Bluetooth Classic SPP, Wi-Fi TCP, protokol, auto-reconnect dan timeout respons.
8. **Perjalanan & Perawatan** — pencatatan trip, perkiraan konsumsi, riwayat, akses garasi/perawatan dan tombol kontrol media Android.
9. **Menu Lainnya** — direktori 11 menu dan pintasan ke sembilan kelompok fitur.
10. **Satuan & Widget** — km/jam atau mph, °C atau °F, km/L atau L/100 km dan pemilihan widget dashboard.
11. **Peringatan Mesin** — skala gauge RPM/kecepatan dan ambang suhu/voltase.

Navigasi bawah menyediakan pintasan Dashboard, Koneksi, Sensor, Diagnostik, dan Lainnya. Widget odometer menggunakan kendaraan pertama dalam garasi dan **diisi manual**, bukan dibaca dari ECU.

## Sembilan kelompok fitur

Tersedia melalui **Lainnya → 9 kelompok fitur**. Tiap kelompok memiliki tombol menuju fungsi terkait.

1. **Dashboard & Speedometer** — dashboard, gauge dan pengaturan satuan/widget. Bukan replika tepat desain 7-segmen situs; odometer manual.
2. **Koneksi Bluetooth & Wi-Fi** — Bluetooth Classic SPP dan Wi-Fi TCP, protokol, timeout, auto-reconnect saat aplikasi terlihat, terminal read-only dan tes ATI/ATDP/0100/RPM/coolant/ATRV. Pengujian menampilkan respons mentah; **tidak mengidentifikasi chip fisik** dan tidak menjamin seluruh fitur kompatibel.
3. **Telemetri & Grafik Real-Time** — PID yang didukung ECU, favorit, grafik hingga tiga sensor serta ekspor CSV. Tiap garis grafik multi-sensor dinormalisasi dengan skala masing-masing; CSV berisi nilai mentah dalam satuan dasar. Data lama dibuang setelah 30 detik tanpa pembaruan. Interval tidak dijamin real-time presisi.
4. **Diagnostik ECU & Inspeksi** — Mode 03/07, ringkasan MIL/readiness, jarak reset PID 0131, PDF dan riwayat. Dekoder hanya mendukung format respons sederhana dan kamus hanya contoh kode; respons mentah disediakan. Laporan tidak membuktikan kendaraan sehat atau memenuhi emisi.
5. **Perkakas Otomotif** — HUD/cermin dalam dialog, voltase aki dengan penandaan manual, timer perkiraan 0–60/0–100/402 m, terminal, panduan port dan kamus terbatas. Timer tidak presisi dan hanya untuk lintasan tertutup; orang lain harus mengoperasikan aplikasi.
6. **Trip, BBM & Garasi** — jarak dari kecepatan ECU, grafik tujuh hari, estimasi konsumsi berbasis MAF, garasi multi-kendaraan, catatan perawatan, backup/restore JSON. Bahan bakar diperkirakan dengan asumsi bensin stoikiometris 14,7:1 dan 745 g/L, bukan pengukuran aktual; tidak cocok untuk diesel/EV. Catatan servis bukan pengingat otomatis.
7. **Pro Head Unit Cockpit** — lima area Ringkasan ECU, Aki & Starter, Mobil Boros, Blackbox 60d dan Inspeksi PDF. Pada layar lanskap besar, panel kiri tetap terlihat. Area aki berbasis pengukuran/penandaan manual; **auto-launch head unit belum tersedia**. Kontrol media meneruskan tombol ke sesi media Android yang aktif; dukungan bergantung aplikasi media/perangkat.
8. **Analisa BBM & Blackbox** — ringkasan sensor terkait BBM dan buffer sampai 60 sampel; simpan manual atau otomatis saat ambang suhu terlampaui dengan jeda minimal 45 detik, hanya saat aplikasi terlihat. Ini **bukan** alat diagnosis, perekam tersertifikasi atau skor efisiensi otomatis. Hanya sepuluh capture terakhir disimpan lokal.
9. **Update & Personalisasi** — enam warna, tema gelap/terang/sistem, jenis, ketebalan dan ukuran huruf. Aplikasi mandiri tidak memiliki server update, trial, lisensi atau pembayaran.

Mode demo diaktifkan saat pertama kali aplikasi dibuka dan ditandai sebagai **SIMULASI**, bukan data mobil. Koneksi nyata mematikannya. Tidak semua ECU mendukung semua PID; `—` berarti data tidak tersedia atau sudah terlalu lama, bukan nilai nol. Voltase `ATRV` adalah pembacaan adaptor, sedangkan tegangan ECU PID 0142 adalah sensor terpisah bila didukung.

## Batasan penting dibanding situs

Versi ini belum mencakup deteksi chip ELM fisik, uji starter otomatis atau penilaian kesehatan aki/alternator, skor efisiensi BBM, terjemahan DTC lengkap atau multi-frame untuk semua ECU, freeze-frame, preset kendaraan lengkap, laporan inspeksi penuh, pengingat servis otomatis, peringatan suara, layanan latar belakang, launch otomatis head unit, widget drag-and-drop atau cek update server. HUD masih berupa dialog, bukan layar penuh. Tidak ada sistem trial, lisensi, pembayaran atau kemitraan sesuai pilihan aplikasi tanpa lisensi. Sebagian dari sembilan kelompok fitur adalah implementasi **terbatas**, bukan salinan sempurna semua kemampuan di situs.

## Penggunaan dan keselamatan

1. Instal APK debug di HP/head unit Android 6 ke atas. Jika Android meminta izin instalasi, berikan hanya jika Anda mempercayai file dan cabut setelah instalasi. Biarkan Play Protect aktif. APK ditandatangani **kunci debug**, bukan rilis produksi atau Play Store; buat kunci rilis sendiri untuk distribusi.
2. Parkir kendaraan di lokasi aman dan berventilasi. Jangan jalankan mesin di ruang tertutup. Pasang adaptor OBD-II, buka **Koneksi**, lalu matikan demo.
3. Bluetooth: pasangkan adaptor pada pengaturan Android, beri izin Perangkat di sekitar jika diminta, pilih perangkat di aplikasi. Wi-Fi: hubungkan Android ke jaringan adaptor dan isi IP/port sesuai adaptor; `192.168.0.10:35000` hanya contoh. Periksa protokol jika tidak tersambung.
4. Tunggu status ECU terhubung dan periksa sensor. Kemampuan bergantung mobil, adaptor, dan protokol. Ketika aplikasi masuk latar belakang, koneksi diputus dan trip aktif disimpan; auto-reconnect hanya ketika aplikasi terlihat.
5. **Mode 04** hanya di halaman diagnostik, dengan dua konfirmasi serta pemeriksaan kecepatan ECU 0 km/jam dua kali, termasuk sesaat sebelum pengiriman. Ini tetap tidak menjamin kendaraan diam. Mode 04 dapat menghapus DTC/freeze-frame dan mereset readiness; simpan laporan dahulu. Verifikasi lagi dengan scan. Jangan menghapus bila tidak memahami konsekuensinya.

**Jangan mengoperasikan aplikasi saat mengemudi.** Hasil, peringatan dan estimasi dapat salah, terlambat atau tidak tersedia; bukan pengganti pemeriksaan mekanik maupun satu-satunya dasar keselamatan.

## Build dan pengujian

Buka folder `MonitorMobil` di Android Studio. Proyek menggunakan Gradle 7.6, Android Gradle Plugin 7.4.2, SDK Platform 33 dan Build Tools 33.0.2. Gunakan JDK 17 untuk pengujian Robolectric; Android Studio dapat mengunduh dependensi yang diperlukan. Jalankan:

- `./gradlew assembleDebug` — APK pada `app/build/outputs/apk/debug/app-debug.apk`.
- `./gradlew testDebugUnitTest` — tes navigasi 11 menu, sembilan kategori, potret/lanskap, satuan, dan interaksi tertentu menggunakan Robolectric. Memerlukan akses Maven untuk mengunduh dependensi.
- `sh tests/mock-elm/run.sh` — tes parser dan koneksi TCP ke ELM tiruan, termasuk scan, tes kompatibilitas, blok Mode 04 di terminal serta pemeriksaan kecepatan sebelum Mode 04.

APK berhasil dibangun, Android Lint selesai tanpa error (beberapa peringatan performa/lokalisasi), lima tes Robolectric dan tes ELM tiruan lolos. **Belum diuji pada HP, head unit, orientasi secara visual, adaptor Bluetooth/Wi-Fi fisik, kendaraan, atau Mode 04 nyata.** Uji perangkat dan kombinasi kendaraan terlebih dahulu di tempat aman.
