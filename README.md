# PhonePad

App Android yang mengubah HP jadi gamepad Bluetooth untuk tablet (atau perangkat Android/PC lain).
Cukup diinstall di **HP saja**. Tablet melihat HP sebagai gamepad asli, jadi Stardew Valley bisa langsung membacanya.

> Project ini ditulis tanpa bisa dijalankan di perangkat sungguhan. Kodenya sudah diperiksa
> strukturnya, tapi belum dites di HP/tablet. Kalau ada yang tidak jalan, lihat bagian
> **Kalau ada masalah** di bawah.

## Syarat

- HP: Android 9 ke atas (API 28+), Bluetooth aktif.
- Komputer dengan [Android Studio](https://developer.android.com/studio) terpasang.
- Kabel USB untuk memasang app ke HP.

## Cara menjalankan

1. Ekstrak zip ini, lalu di Android Studio pilih **File > Open** dan buka folder `PhonePad`.
2. Tunggu Gradle sync selesai (pertama kali butuh internet dan agak lama). Kalau Android Studio
   menawarkan upgrade versi Gradle/AGP, boleh setujui.
3. Di HP: aktifkan **Opsi Pengembang** (Pengaturan > Tentang ponsel > ketuk "Nomor build" 7 kali),
   lalu nyalakan **Debugging USB**.
4. Colok HP ke komputer, pilih HP di bagian atas Android Studio, lalu klik tombol **Run** (segitiga hijau).

## Cara memakai

1. Buka PhonePad di HP dan izinkan akses Bluetooth.
2. Pairing HP dengan tablet lewat pengaturan Bluetooth:
   - di HP, tekan **Pairing** (membuat HP terlihat oleh perangkat lain selama 2 menit),
   - di tablet, buka Pengaturan > Bluetooth, cari nama HP kamu, lalu pasangkan.
3. Di PhonePad, tekan **Hubungkan** dan pilih tablet dari daftar.
4. Titik di kolom status berubah hijau dan tulisannya "Terhubung". Buka Stardew Valley di tablet
   dan coba gerakkan stik.

Arti warna titik status: **hijau** = terhubung, **kuning** = siap atau sedang menghubungkan,
**abu-abu** = terputus, **merah** = ada masalah (baca tulisannya).

## Isi layar

| Kontrol | Fungsi |
|---|---|
| Stik kiri | Gerak karakter |
| D-pad | Arah (8 arah) |
| A / B / X / Y | Tombol aksi (tata letak Xbox) |
| L1 / R1 / L2 / R2 | Tombol bahu dan pemicu |
| Select / Start | Menu |
| Kursor | Saklar mode kursor (lihat di bawah) |

## Mode kursor

Untuk situasi yang harus diklik manual. Ketuk tombol **Kursor** di bagian atas tengah (menyala biru = aktif).
D-pad diganti trackpad dan dua tombol klik:

- **Geser jari** di trackpad untuk menggerakkan kursor di tablet.
- **Ketuk singkat** di trackpad = klik kiri.
- **Klik kiri / Klik kanan**: tahan tombol untuk menyeret (drag) sambil menggeser jari lain di trackpad.
- Ketuk **Kursor** lagi untuk kembali ke D-pad.

Teknisnya, HP mendaftar sebagai dua perangkat sekaligus: gamepad dan mouse. Kecepatan kursor
diatur lewat `MOUSE_SENSITIVITY` di `HidGamepad.kt`.

> **Penting setelah update ke versi ini:** karena app sekarang juga mendaftar sebagai mouse,
> tablet perlu mengenali ulang perangkatnya. Di tablet dan HP, **lupakan (forget)** pairing lama,
> buka PhonePad sampai status "Siap", lalu pairing ulang seperti biasa.

## Struktur kode

Semuanya di `app/src/main/java/com/example/phonepad/`:

- `HidGamepad.kt`: bagian terpenting. Mendaftarkan HP sebagai perangkat HID gamepad, menyimpan
  state tombol/stik, dan mengirim laporan ke tablet. Di sini ada *report descriptor*
  (definisi bentuk data gamepad) dengan komentar per baris.
- `MainActivity.kt`: menyambungkan tampilan ke `HidGamepad`, meminta izin, dan dialog pilih tablet.
- `PadButtonView.kt`, `JoystickView.kt`, `DpadView.kt`, `TrackpadView.kt`: tampilan kontrol buatan sendiri.
- `Palette.kt`: semua warna di satu tempat. Ubah di sini kalau mau ganti tema.
- `res/layout/activity_main.xml`: tata letak layar.

## Kalau ada masalah

- **Gamepad tidak terdaftar / "app lain sedang memakai profil HID":** tutup app lain yang memakai
  Bluetooth HID (misalnya app gamepad/keyboard virtual), lalu buka ulang PhonePad.
- **HP tidak muncul di daftar "Pilih tablet":** pairing belum selesai. Ulangi langkah 2.
- **Kursor tidak muncul di tablet:** lupakan pairing di tablet dan HP, buka PhonePad sampai status
  "Siap", lalu pairing ulang.
- **Stardew tidak merespons:** cek di tablet apakah muncul perangkat input baru. Coba putus lalu
  hubungkan lagi, atau restart Stardew setelah terhubung.
- **Tombol tertukar** (misalnya A jadi B): ubah angka di `object Btn` pada `HidGamepad.kt`.
- **Tidak bisa terhubung sama sekali:** sebagian merek HP membatasi profil HID Device. Itu
  keterbatasan perangkat, bukan salah kode.
- **Delay terasa:** Bluetooth memang punya jeda kecil. Dekatkan HP dan tablet, dan jauhkan dari
  sumber gangguan seperti Wi-Fi router.
