# RHF-OS (Android)

APK yang membuka lingkungan Linux (Kali, arm64) lewat proot. Dikembangkan di Termux, dibangun di GitHub Actions.

## Status jujur (tahap 1 + 2)

Belum pernah dikompilasi atau dijalankan oleh penulisnya. Anggap semua "belum terbukti" sampai build hijau dan APK dites di HP.

| Fitur | Status |
|---|---|
| Gradle, manifest, workflow build debug + release + unit test + artifact | ditulis, belum dijalankan |
| Bootstrap rootfs: unduh https, cek SHA-256, ekstrak tar.xz, ekstraksi aman (path traversal, symlink) | ditulis, belum dijalankan |
| Terminal: shell Kali lewat proot, banyak sesi, foreground service, notifikasi + tombol Hentikan | ditulis, belum dijalankan |
| Skrip Termux: persiapan, salin proot, isi rootfs, publish + unduh APK | ditulis, sintaks dicek saja |
| Skrip pemasangan paket dasar dan desktop XFCE di dalam Kali | ditulis, belum dijalankan |
| Tampilan desktop XFCE di dalam aplikasi | BELUM ADA (butuh X11/VNC viewer tertanam) |
| Emulator terminal penuh (nano, vim, warna) | BELUM ADA (saat ini TERM=dumb, ANSI dibuang) |
| Simpan dan pulihkan sesi setelah app mati | BELUM ADA |
| Impor/ekspor file (SAF), izin penyimpanan, USB Host | BELUM ADA |
| Panel sistem (CPU, RAM, storage, proses, jaringan, log), backup/restore | BELUM ADA |

## Nilai yang belum diketahui (terkunci sampai diisi)

- `rootfs_url`, `rootfs_sha256` di `linux/assets/rootfs-config.json`: isi dengan `scripts/set-rootfs.sh`.
- Biner proot: tidak disertakan. `scripts/fetch-proot-from-termux.sh` menyalinnya dari Termux. Belum terbukti jalan di luar prefix Termux.
- `proot_no_seccomp=true` dan flag proot di `ProotCommand.kt`: asumsi dari praktik umum Termux.

targetSdk sengaja 28: app dengan targetSdk 29 ke atas tidak boleh menjalankan biner dari direktori data sendiri di Android 10+.

## Alur di Termux

```
bash scripts/00-termux-prep.sh
bash scripts/fetch-proot-from-termux.sh
bash scripts/set-rootfs.sh <URL_https_rootfs_tar.xz> <SHA256>
bash scripts/publish.sh
```

`publish.sh` memakai `gh auth login` (token tidak masuk repository), membuat repo `RHF101/RHF-OS-` (private secara bawaan), menunggu build, lalu mengunduh APK ke `Download/RHF-OS`.

## Di dalam aplikasi

1. Buka app, tekan "Pasang Kali Linux".
2. Di terminal: `bash /root/rhf-install-base.sh`, lalu `bash /root/rhf-install-desktop.sh`.

## Struktur

- `app/` kode Android (`linux/` bootstrap dan proot, `terminal/` sesi, `services/` foreground service)
- `linux/assets/` konfigurasi, proot, skrip tamu (dibundel sebagai assets)
- `scripts/` skrip Termux
- `.github/workflows/build.yml` CI

Folder modul lain (desktop, filesystem, networking, hardware, permissions, system) dibuat saat tahapnya dikerjakan, bukan sebagai folder kosong.
