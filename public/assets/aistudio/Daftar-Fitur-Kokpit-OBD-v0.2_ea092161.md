# Kokpit OBD — versi 0.2.0

Aplikasi Android mandiri yang terinspirasi fitur dan tampilan situs monitormobil.biz.id. **Bukan aplikasi resmi, tidak memakai kode sumber atau sistem lisensi situs, dan belum identik dengan seluruh fiturnya.** Dirancang untuk Android 6/API 23 atau lebih baru. Tampilan potret tersedia; pada lanskap dengan lebar minimal 600 dp ada panel kokpit tetap di kiri dan halaman fitur di kanan. Pada layar lanskap yang lebih sempit, halaman tetap dapat digulir.

## Fitur yang tersedia di versi ini

- **Dashboard & sensor:** kecepatan, RPM, suhu coolant dan IAT, voltase adaptor, beban, throttle, MAP, STFT, LTFT, MAF, O2 dan tekanan bahan bakar (jika PID didukung ECU); gauge, peringatan ambang, favorit, serta grafik satu sensor (RPM/kecepatan/coolant/voltase) sekitar 60 sampel. Bukan semua PID pada situs tersedia. `—` berarti nilai tidak tersedia, bukan nilai nol.
- **Koneksi:** ELM327 Bluetooth Classic SPP dan Wi-Fi TCP, pilihan protokol otomatis / ISO 9141-2 / KWP / CAN sesuai perintah ELM, dan auto-reconnect opsional saat aplikasi terlihat. Bluetooth Low Energy tidak didukung. Adaptor dan ECU bisa berbeda perilaku. Status ECU hanya menunjukkan respons PID, bukan jaminan data akurat.
- **Mode demo:** aktif saat peluncuran awal, ditandai sebagai simulasi dan bukan data mobil. Ketika diaktifkan, koneksi fisik diputus. Demo dan data riil diberi label berbeda pada riwayat.
- **Diagnostik:** permintaan DTC tersimpan Mode 03, pending Mode 07, PID status MIL/monitor kesiapan dan jarak sejak DTC dihapus; respons mentah selalu dicantumkan. Dekoder DTC mendukung format respons sederhana, tidak semua format multi-frame atau ECU. Kamus hanya berisi beberapa contoh. Riwayat scan, PDF dasar dan berbagi PDF terakhir tersedia. Interpretasi monitor kesiapan adalah ringkasan dan bukan sertifikasi emisi atau bukti kendaraan sehat.
- **Mode 04:** hanya pada menu khusus, dua konfirmasi, membutuhkan kecepatan ECU terbaca 0 km/jam, diperiksa ulang sebelum perintah dikirim. Pembacaan speed dapat keliru: **Anda tetap bertanggung jawab memastikan kendaraan diam dan aman**. Mode 04 dapat menghapus kode, freeze-frame dan mereset readiness. Konfirmasi positif `44` pun harus diverifikasi dengan scan ulang. Terminal lain dibatasi ke PID Mode 01, ATI, ATDP, ATRV.
- **Alat:** HUD kecepatan/RPM dengan opsi cermin; rekam manual nilai minimum/maksimum voltase adaptor; timer perkiraan 0–60, 0–100 dan 402 m dari sampel ECU; panduan lokasi port OBD; tampilan ringkas sensor terkait BBM. Timer tidak presisi, dan nilai voltase adaptor bukan diagnosis aki atau uji beban. Timer hanya untuk lintasan tertutup yang aman, dengan orang lain yang mengoperasikan layar.
- **Perjalanan:** hitung jarak dari data kecepatan yang tersedia, rata-rata, grafik riwayat tujuh hari, dan perkiraan konsumsi bensin dari MAF. Hitungan memakai asumsi 14,7:1 dan 745 g/L; tidak cocok untuk diesel, EV, atau semua kondisi kerja mesin. Konsumsi dilaporkan hanya pada interval dengan MAF dan kecepatan tersedia. Perjalanan tidak dijalankan di latar belakang; berpindah ke aplikasi lain mengakhiri dan menyimpan sesi.
- **Blackbox:** menyimpan maksimal 60 sampel terbaru saat aplikasi terbuka. Bisa disimpan manual atau dipicu ketika ambang suhu terlampaui (minimal 45 detik antara rekaman otomatis), dengan label demo jika perlu. Ini bukan perekam kejadian yang tersertifikasi atau beroperasi terus-menerus. Hanya sepuluh rekaman terakhir disimpan dalam riwayat lokal.
- **Garasi:** banyak kendaraan, odometer manual, catatan perawatan teks, dan backup/restore JSON lokal melalui pemilih dokumen Android. Catatan servis bukan penjadwal notifikasi otomatis. Data lokal tidak dikirim ke server aplikasi.
- **Personalisasi:** tema gelap/terang/sistem, enam skema warna, tiga jenis huruf, ketebalan, empat ukuran, dan ambang suhu/voltase.

## Belum tersedia dibanding situs referensi

Analisis chip/adaptor dengan pengujian step-by-step, pembacaan seluruh PID, terjemahan kamus DTC lengkap, freeze-frame, tes aki/starter otomatis dengan analisis kesehatan, skor efisiensi BBM, preset kendaraan, peringatan suara, kontrol media Bluetooth, peluncuran otomatis head unit, widget yang dapat dipindah-pindahkan, layout Split Cockpit lima workspace yang identik, laporan inspeksi mobil bekas penuh, dan layanan latar belakang **belum diimplementasikan**. Pengaturan satuan, HUD terpisah layar penuh, serta grafik multi-sensor simultan juga belum ada. Tidak ada server trial, lisensi, pembayaran, cek update atau fitur mitra, sesuai pilihan aplikasi mandiri tanpa lisensi.

## Instalasi dan penggunaan

1. Instal APK debug pada perangkat Android 6.0 ke atas. Jika Android meminta izin instalasi dari sumber tersebut, aktifkan hanya bila Anda mempercayai file; setelah instalasi kembalikan pengaturan. Biarkan Play Protect aktif. APK ini **debug**, bukan rilis produksi atau Play Store; buat kunci rilis sendiri untuk distribusi.
2. Uji di kendaraan terparkir dan tempat berventilasi. Pasang adaptor ke port OBD-II. Jangan menjalankan mesin dalam ruang tertutup.
3. Buka **Koneksi**, matikan demo. Untuk Bluetooth, pasangkan perangkat melalui pengaturan Android, berikan izin Perangkat di sekitar jika diminta, lalu pilih adaptor dalam aplikasi. Untuk Wi-Fi, sambungkan Android ke jaringan adaptor lalu isi IP dan port dari manual adaptor; `192.168.0.10:35000` hanya contoh.
4. Tunggu status **ECU terhubung** sebelum membaca sensor. Bila tidak merespons, periksa koneksi, kontak, adaptor, protokol, IP/port dan kompatibilitas mobil. Bila berpindah aplikasi, koneksi terputus; sambungkan kembali ketika kembali ke Kokpit OBD. Auto-reconnect hanya mencoba kembali setelah kegagalan koneksi ketika aplikasi terlihat; tidak berjalan saat aplikasi berada di latar belakang.
5. Simpan laporan sebelum mempertimbangkan penghapusan DTC. Mode 04 bersifat berdampak dan tidak dapat dibatalkan.

**Jangan mengoperasikan aplikasi saat mengemudi.** Data dapat terlambat, tidak lengkap, salah, atau tidak didukung. Peringatan hanya bekerja ketika aplikasi terlihat. Jangan gunakan aplikasi ini sebagai satu-satunya dasar keselamatan atau pengganti mekanik.

## Build proyek

Ekstrak dan buka folder `MonitorMobil` di Android Studio. Gunakan JDK 11, Android SDK Platform 33, Build Tools 33.0.2, Gradle wrapper 7.6, Android Gradle Plugin 7.4.2. Jalankan `./gradlew assembleDebug` atau menu Build APK. Hasilnya `app/build/outputs/apk/debug/app-debug.apk`. `local.properties` tidak disertakan. Lakukan `sh tests/mock-elm/run.sh` untuk pengujian transport TCP dan parser menggunakan JDK tanpa perangkat Android.

## Status pengujian

APK dikompilasi; Android Lint lolos tanpa error (ada peringatan performa gambar dan teks belum dilokalkan). Tes adaptor tiruan memeriksa pembacaan PID, scan, blok Mode 04 di terminal dan validasi kecepatan saat Mode 04. **Tidak ada pengujian pada HP/head unit, perubahan orientasi secara visual, Bluetooth/Wi-Fi fisik, ECU, kendaraan, atau Mode 04 nyata.** Uji langsung secara aman sebelum penggunaan. Perbedaan implementasi adapter klon, protokol atau format respons dapat menyebabkan kegagalan.
