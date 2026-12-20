# Aset Bengkel Life Simulator

Semua visual dunia sekarang memakai aset prosedural detail (low-poly) +
tekstur PNG, menggantikan kotak prototipe lama di `WorkshopWorld3D`.

## Isi

| Kategori | File | Isi |
|---|---|---|
| Warga | `core/.../world/assets/WargaAsset.kt` | 8 varian warga (pria, pemuda bertopi, bapak berpeci, wanita berhijab, ibu, mekanik bercelemek, anak sekolah) dengan wajah, rambut/penutup kepala, tas/ransel, dan animasi jalan (lengan & kaki berayun dari bahu/pinggul) |
| Motor | `core/.../world/assets/MotorAsset.kt` | Motor matic & bebek + pengendara berhelm (tangan di setang, kaki di pijakan, ada yang boncengan & beransel); lalu lintas motor dua arah dan motor parkir miring di standar samping |
| Mobil | `core/.../world/assets/MobilAsset.kt` | Sedan, MPV, hatchback, pickup bermuatan; kaca, grille, lampu, spion, gagang pintu, plat nomor, velg berjari-jari yang berputar saat jalan |
| Toko bangunan | `core/.../world/assets/BangunanAsset.kt` → `tokoBangunan()` | Etalase kaca + rak cat, awning, papan nama, palet bata, karung semen, kaleng cat, rak pipa PVC, papan kayu, besi beton, gerobak sorong, tumpukan pasir/kerikil, tangga |
| Alat bengkel | `core/.../world/assets/AlatBengkelAsset.kt` | Meja kerja + pegboard perkakas + ragum, rak suku cadang, kompresor + selang + impact wrench, lift dua tiang, kabinet perkakas, dongkrak buaya, tumpukan ban, mesin ganti ban, drum oli, stand mesin, cone, lampu kerja, kipas |
| Bangunan & lingkungan | `core/.../world/assets/BangunanAsset.kt` | Bengkel utama (rolling door, papan nama, banner promo, poster servis), toko suku cadang, SPBU + pompa, rumah, bengkel pesaing, pohon, lampu jalan, semak, awan, bukit |
| Builder bersama | `core/.../world/assets/AssetBuilder.kt` | Cache model, material (gloss/emissive/transparan), tekstur, grup aset bergerak |
| Tekstur | `assets/textures/*.png` | Papan nama, banner, poster harga servis, bata, plester, beton, seng, awning, kayu, pegboard, plat nomor, label karung semen |

## Cara kerja

- `WorkshopWorld3D` menempatkan semua aset, memberi collider Bullet,
  dan mempertahankan target interaksi lama (`workbench_main`, `parts_rack`,
  `compressor_main`, `service_bay`) serta `setVehicleColor()`.
- Warga berjalan bolak-balik di jalurnya (trotoar, zebra cross, teras toko,
  dalam bengkel); mobil lalu lintas melaju di dua lajur jalan raya.
- Semua aset hadap lokal **+Z**. `group.place(x, y, z, yawDeg)` untuk
  menempatkan; `group.update(time, swing, wheelSpinDeg)` untuk animasi.

## Menambah aset baru

```kotlin
// Warga baru
val warga = WargaAsset.create(assets, WargaLook(
    skin = col(0xC68863), shirt = col(0x2E6DA4), pants = col(0x333A45),
    hair = col(0x1E1A17), style = WargaStyle.PRIA
))
warga.place(3f, 0f, 8f, 90f)

// Mobil baru
val mobil = MobilAsset.create(assets, MobilType.PICKUP, col(0xB85C1E))
mobil.group.place(-6f, 0f, 6f, -90f)
mobil.setBodyColor(col(0xC0392B)) // ganti warna cat
```

Tekstur baru cukup taruh PNG di `assets/textures/`, lalu pakai
`tex = "nama.png"`. Untuk papan nama/poster/plat (tulisan harus pas satu
sisi) tambahkan `texFit = true`; untuk bata/lantai biarkan tanpa `texFit`
supaya teksturnya berulang mengikuti ukuran.

## Catatan

- Folder `assets/` sudah terdaftar di `android/build.gradle.kts`
  (`assets.srcDirs("../assets")`) dan jadi working dir `lwjgl3:run`,
  jadi tekstur langsung terbaca di Android & desktop.
- `BulletPhysicsWorld`: `Bullet.init()` dipindah ke `companion object`
  karena sebelumnya native Bullet dimuat setelah objek `bt*` pertama
  dibuat, yang membuat game crash `UnsatisfiedLinkError` saat start.
- Preview hasil render ada di `docs/preview/`.
- Perbaikan: `AssetPart.pivotOffset` tidak lagi memakai `Vector3.Zero`
  bersama (objek itu termutasi animasi warga sehingga mobil lalu lintas
  ikut turun ±0,7 m dan terlihat tenggelam ke tanah).

## Menu utama & pembatas map

- `MainMenuScreen` menampilkan kota 3D yang hidup sebagai latar
  (kamera sinematik mengelilingi bengkel, warga & kendaraan bergerak)
  dengan panel menu di kiri: Lanjutkan (jika ada save), Game Baru,
  Pengaturan sensitivitas.
- Ujung map dikelilingi tembok bata + pilar + semak (`MapBounds`:
  x -34..34, z -28..36), gapura "Kota Bengkel" di kedua ujung jalan
  raya, dan gedung latar di luar tembok. Pemain tidak bisa keluar
  (collider tembok + clamp posisi di `FirstPersonController`), tetapi
  mobil/motor lalu lintas tetap lewat di bawah gapura.

## Perbaikan quest & story

- Side quest sekarang tampil di UI (sebelumnya terpotong `take(4)`).
- Progres quest dihitung absolut (total servis/karyawan/pilihan cerita),
  jadi syarat yang diselesaikan sebelum quest terbuka tetap terhitung
  dan tidak ada quest yang terkunci permanen.
- Ending cerita tidak bisa diklik berulang untuk farming uang/reputasi.
- Game Baru mereset total: story, quest, ekonomi, karyawan, antrian,
  stok, dan langsung menyimpan save baru.

## Audit penempatan & lalu lintas

- Pohon, lampu jalan, dan semak semuanya di trotoar/rumput — tidak ada
  yang di aspal (sebelumnya dua pohon tertanam di tengah lajur).
- Lajur Indonesia (kiri): mobil ke timur di lajur utara, ke barat di
  lajur selatan, motor di sisi kiri lajur. Kendaraan sejalur menjaga
  jarak (tidak saling menembus saat menyusul) dan berhenti sebelum
  zebra cross saat warga menyeberang.
- Jalur warga menghindari mobil/motor parkir, pohon, tumpukan material
  toko bangunan, dan mobil servis di lift.
- Mobil parkir searah dan di area parkir yang benar (pickup toko
  bangunan di paving samping, sedan SPBU di samping pompa).
- Spawn teleport lokasi kota di trotoar, bukan di tengah jalan raya.
