# Huawei Manager (Android)

Aplikasi Android modern berbasis **Jetpack Compose + Material 3** untuk memantau dan mengelola modem Huawei HiLink (logika API & kalkulasi seluler diporting langsung dari `main.rs` Mutiara-Wrt).

## Fitur Utama
- **Dashboard Sinyal Real-time**: Operator, mode jaringan (4G/3G/2G), Band & Bandwidth, RSRP, RSRQ, SINR, RSSI (indikator warna), kecepatan DL/UL, kuota sesi/total, dan durasi koneksi.
- **Informasi Cell & Frekuensi**: Cell ID (Dec/Hex), eNB/RNC, Cell Index (CI), PCI, LAC (Dec/Hex), EARFCN, serta frekuensi DL/UL.
- **Manajemen SMS**: Lihat kotak masuk (`api/sms/sms-list`), tandai sudah dibaca (`api/sms/set-read`), dan hapus SMS (`api/sms/delete-sms`).
- **Info Perangkat**: Model, WAN IP, IMEI, IMSI, ICCID, MSISDN, Serial, versi Hardware/Software/WebUI, dan MAC address (ketuk baris untuk menyalin).
- **Setelan Koneksi**: Atur IP modem (default `192.168.8.1`), username, password, dan interval auto-refresh.

## Cara Build APK via GitHub Actions
1. Ekstrak file ZIP ini.
2. Buat repositori baru di GitHub, lalu *push* seluruh isi folder ke branch `main`.
3. Buka tab **Actions** di repositori GitHub kamu — workflow **Build Android APK** akan berjalan otomatis.
4. Setelah selesai (centang hijau), klik run terbaru lalu unduh **`huawei-manager-debug-apk`** di bagian **Artifacts**.
