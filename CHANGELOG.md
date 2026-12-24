# Changelog

### v1.0.0-beta.3 (Build 548) — 24 Desember 2026

- Memperbaiki kegagalan build akibat argumen `onFftVisibilityChange` yang tertulis ganda pada pemanggilan layar Equalizer.
- Visualizer pada pemutar penuh kini melaporkan visibilitasnya agar spektrum berjalan saat pemutar penuh terbuka.
- Seluruh perubahan tampilan Senja Cyan Liquid Glass, peningkatan responsivitas, dan perbaikan dependensi animasi dari beta sebelumnya tetap disertakan.

### v1.0.0-beta.2 (Build 547) — 24 Desember 2026

- Memperbaiki kegagalan build: dependensi animasi Compose kini dinyatakan langsung melalui BOM agar AnimatedContent dan transisi antarmuka terkompilasi dengan benar.
- Membersihkan impor animasi yang tidak terpakai pada pemutar penuh.
- Seluruh perubahan tampilan Senja Cyan Liquid Glass dan peningkatan responsivitas dari beta.1 tetap disertakan.

### v1.0.0-beta.1 (Build 546) — 24 Desember 2026

- Penomoran versi AuraAudio dimulai ulang dari 1.0.0; build tetap naik agar dapat dipasang di atas versi sebelumnya.
- Tampilan baru Senja Cyan Liquid Glass di semua layar: latar gradien cyan ke oranye senja, kartu kaca buram dengan tepi duotone, dan navigasi bawah melayang berbahan kaca.
- Pemutar penuh diperbarui: sampul persegi 1:1 dengan pendaran warna sampul, bilah progres gradien cyan-oranye, visualizer spektrum ramping, serta tombol Lirik dan Antrian dengan daftar antrian yang dapat diketuk untuk memutar.
- Daftar lagu, Playlist, Equalizer, Lirik, dan Pengaturan memakai material kaca yang sama; visualizer spektrum kini tampil di Equalizer.
- Responsivitas ditingkatkan: data visualizer dan posisi putar hanya dikumpulkan oleh komponen yang membutuhkannya, visualizer berjalan sekitar 30 fps dan hanya saat terlihat serta lagu diputar, dan halaman pager di luar layar tidak lagi ikut dikomposisi.

### v4.2.6-beta.1 (Build 545) — 24 Desember 2026

- Fondasi rilis AuraAudio: membuang Firebase, Gemini, plugin secrets, dan google-services yang tidak terpakai dari template.
- Menghapus izin WRITE_EXTERNAL_STORAGE lama.
- Menambah workflow GitHub Actions untuk build APK rilis bertanda tangan.
- Nama AuraAudio dikunci di seluruh aplikasi.
