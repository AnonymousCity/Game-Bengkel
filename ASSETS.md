# Aset Bengkel Life Simulator

Semua visual dunia sekarang memakai aset prosedural detail (low-poly) +
tekstur PNG, menggantikan kotak prototipe lama di `WorkshopWorld3D`.

## Isi

| Kategori | File | Isi |
|---|---|---|
| Warga | `core/.../world/assets/WargaAsset.kt` | 18 varian warga + kasir + Paman Darma, proporsi manusia realistis dewasa ~7 kepala (bukan chibi/Zepeto): pria, pemuda hoodie bertopi, bapak berpeci, wanita berhijab, ibu berrok, mekanik bercelemek, anak sekolah, kasir berompi, paman berkemeja batik + kacamata + sarung. Kepala/wajah natural (rahang, mata/alis/hidung/bibir halus), rambut bervolume, lengan berjari, kaki berlutut/betis, pakaian warna muted + tekstur kain/batik programatik, animasi jalan alami. Desain original, realisme stylized prosedural |
| Motor | `core/.../world/assets/MotorAsset.kt` | Motor matic & bebek + pengendara berhelm (tangan di setang, kaki di pijakan, ada yang boncengan & beransel); lalu lintas motor dua arah dan motor parkir miring di standar samping |
| Mobil | `core/.../world/assets/MobilAsset.kt` | Sedan, MPV, hatchback, pickup bermuatan; kaca, grille, lampu, spion, gagang pintu, plat nomor, velg berjari-jari yang berputar saat jalan |
| Toko bangunan | `core/.../world/assets/BangunanAsset.kt` → `tokoBangunan()` | Etalase kaca + rak cat, awning, papan nama, palet bata, karung semen, kaleng cat, rak pipa PVC, papan kayu, besi beton, gerobak sorong, tumpukan pasir/kerikil, tangga |
| Alat bengkel | `core/.../world/assets/AlatBengkelAsset.kt` | Meja kerja + pegboard perkakas + ragum, rak suku cadang, kompresor + selang + impact wrench, lift dua tiang, kabinet perkakas, dongkrak buaya, tumpukan ban, mesin ganti ban, drum oli, stand mesin, cone, lampu kerja, kipas |
| Bangunan & lingkungan | `core/.../world/assets/BangunanAsset.kt` | Bengkel utama (rolling door, papan nama, banner promo, poster servis), toko suku cadang, SPBU + pompa, rumah, bengkel pesaing, pohon, lampu jalan, semak, awan, bukit |
| Builder bersama | `core/.../world/assets/AssetBuilder.kt` | Cache model, material (gloss/emissive/transparan), tekstur, grup aset bergerak |
| Tekstur | `assets/textures/*.png` | Papan nama, banner, poster harga servis, bata, plester, beton, seng, awning, kayu, pegboard, plat nomor, label karung semen, tenun kain (fabric_weave), batik (batik_cloth) |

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
  x -34..34, z -28..36), gapura "Kota Aether City" di kedua ujung jalan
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

## Update 20 Des 2026: HUD, HP, tas, toko, NPC chibi

- **Font baru**: bitmap font tajam dari DejaVu Sans Bold di
  `assets/fonts/bengkel.fnt` + `bengkel.png` (atlas 48px, 111 glyph
  termasuk `•`, `—`, `→`), dimuat lewat `ui/GameFont.kt` dan dipakai di
  HUD, menu utama, HP, tas, dan toko. Tidak ada dependensi baru.
  Uang diformat `fmtRp()` → `Rp1.505.000`.
- **HUD rapi**: panel kiri atas terstruktur (jam/lokasi, kas/rep,
  level/karyawan/stok/tas, status BUKA/TUTUP + antrean ringkas, servis
  aktif), tombol kanan atas (HP, TAS, KELOLA, BUKA/TUTUP BENGKEL,
  SIMPAN, PAUSE), analog dinaikkan dari tepi (margin bawah 48, kiri 34),
  tombol **LARI** (tahan) di atas AKSI; Shift juga lari (1,8x).
- **Kamera natural**: geser kanan menoleh kanan, geser atas melihat ke
  atas (sebelumnya sumbu yaw terbalik).
- **Buka/tutup bengkel**: awal game bengkel TUTUP, tanpa pelanggan dan
  tanpa karyawan. Pelanggan hanya datang saat buka; papan BUKA/TUTUP
  (`sign_buka.png`/`sign_tutup.png`) di fasad mengikuti status.
  Save lama tanpa kunci `workshop_open` dianggap sedang buka.
- **HP dalam game** (tombol HP / tombol H): Berita (harga suku cadang
  harian -10%/normal/+15% benar-benar mengubah harga toko, restok, dan
  pesanan telepon), Medsos (feed warga + promosi Rp50rb, cooldown
  harian, +2 rep, pelanggan lebih cepat sampai besok), Rekrut (5
  kandidat, cek kas & slot, latih skill), Telepon (supplier antar suku
  cadang, undang pelanggan, tanya harga ke kasir), Bank, Peta
  (teleport lokasi), Atur (sensitivitas kamera, simpan). Dunia/servis
  berhenti saat HP/tas/toko/panel terbuka.
- **Tas (inventory)**: `inventory/InventorySystem.kt`, mulai 5 slot,
  upgrade di toko 5→10→15→20 (Rp150rb/350rb/700rb). Barang (oli, busi,
  filter, kampas rem, aki, ban, rantai, lampu) bisa dipakai jadi stok
  suku cadang atau dijual lagi 60%. Tersimpan di save
  (`inventory_data`).
- **Interior toko**: Toko Bangunan Maju Jaya sekarang berongga dan bisa
  dimasuki lewat pintu kaca terbuka (dunia x -1,9..0, z 23,45): rak
  barang di dinding belakang/samping + gondola, meja kasir + papan
  KASIR, NPC kasir berompi hijau di belakang meja. Dekati kasir +
  AKSI membuka menu toko (beli barang, upgrade tas). Collider dinding
  mengikuti lubang pintu; collider teras (bata/semen/pipa) diperbaiki
  posisinya yang sebelumnya terbalik cermin, kaleng cat dipindah ke
  dalam supaya jalur pintu bebas.
- **NPC chibi**: warga & pengendara motor diganti gaya chibi
  berkarakter orisinal — kepala besar, mata besar berbinar, alis, pipi
  merona, mulut senyum, rambut/hijab/topi/peci/sanggul bervariasi,
  pakaian berwarna (kerah, kancing, saku, strip, celemek, rompi
  kasir + name tag), sepatu dua warna. Helm pengendara lebih besar
  dengan visor bening dan mata terlihat.
- Preview baru: `preview-hud.png`, `preview-hp.png`,
  `preview-toko-menu.png`, `preview-tas.png`,
  `preview-toko-interior.png`, `preview-kasir.png`, `preview-warga.png`.

## Update v3 (21 Des 2026)

- Kota diperbesar: batas jelajah 104x88 (sebelumnya 68x64), blok perumahan
  utara, ruko selatan/barat/timur, jalan lingkungan + penghubung, gapura dan
  tembok dipindah ke batas baru, 3 lokasi teleport baru di HP > Peta.
- Awal game: bengkel TUTUP (papan TUTUP, tanpa pelanggan) dan dialog pembuka
  dengan Paman Darma soal melanjutkan bisnis bengkel ayah + sewa.
- Sewa mingguan Rp500 (akhir Hari 7, 14, 21, ...) dan sewa bulanan Rp1.500
  (akhir Hari 30, 60, 90, ...); kekurangan masuk tunggakan, tidak soft-lock.
- Ekonomi rupiah kecil: kas awal Rp2.500, tarif servis Rp250-Rp1.800,
  suku cadang Rp150-Rp1.100, utang awal Rp15.000.
- Objective satu panel vertikal di kiri atas (daftar TUJUAN menurun).
- Preview terbaru di `docs/preview/` (npc-baru, dialog-paman, hud, hp-bank,
  kota-besar, peta, paman, blok-baru, ruko-selatan, ...).


## Update v5: NPC realistis

- NPC diganti total dari gaya v4 (dinilai seperti Zepeto) menjadi basis tubuh original pria/wanita/anak/lansia berproporsi manusia nyata, pakaian muted, wajah natural, rambut/hijab/peci/topi, aksesori tas/jam/kacamata.
- Pengendara motor juga dirampingkan realistis dengan helm/visor mengikuti kepala.
- Preview: `docs/preview/preview-npc-realistis-trio.png`, `preview-npc-realistis.png`, `preview-npc-realistis-34.png`, `preview-npc-realistis-dekat.png`, `preview-paman-kasir.png`.

## Update v12: satu saldo Uang

- Saldo Kas dan Tabungan digabung jadi satu saldo **Uang**: hasil servis
  masuk ke saldo ini, semua pengeluaran (suku cadang, upgrade, gaji,
  listrik, sewa, cicilan) keluar dari saldo yang sama. Aplikasi Bank
  tidak lagi punya setor/tarik tabungan; isinya saldo Uang, utang,
  tunggakan, sewa berikutnya, cicil utang, dan bayar tunggakan.
- Game baru mulai dengan Uang Rp3.000 (gabungan awal lama
  Rp2.500 + Rp500). Save lama bermigrasi Uang = kas + tabungan lama,
  kunci save baru `money` (save_version 12), kunci lama dibersihkan.
- Meja kasir dan alur bayar di kasir tetap ada; yang dihapus hanya
  pemisahan saldonya.

## Update v13 (revisi): parkir dalam + tangan NPC

- Antrean pelanggan tidak lagi di luar bengkel: kendaraan masuk satu
  per satu ke bay servis (giliran terdepan), bay 2 (WORKSHOP_LUAS),
  atau petak parkir dalam bergaris (kanan 2 petak, barat 2 petak,
  papan "AREA PARKIR PELANGGAN"); pengemudi turun, ke kasir, duduk
  menunggu. Giliran berikutnya mengemudi dari petaknya ke bay setelah
  kendaraan sebelumnya keluar. Kapasitas dasar 4 kendaraan
  (bay + 3 parkir), WORKSHOP_LUAS 6 (bay + bay 2 + 4 parkir); penuh =
  pelanggan baru ditahan spawn, tidak ada deretan di luar.
- Tangan NPC diperbaiki menyeluruh: lengan bawah kini berputar dari
  sendi siku sejati (`AssetPart.jointOffset/jointEuler`, poseKind 4),
  bukan dari bahu (penyebab lengan terlihat seperti papan panjang).
  Telapak proporsional dengan bantalan jempol, empat jari berbeda
  panjang dengan buku jari + kuku, jempol miring natural; sarung
  tangan pengendara motor menggenggam grip dengan jari melengkung.
- Riset aset eksternal (22 Des 2026): Quaternius (banyak pack CC0,
  mis. Ultimate Animated Character Pack, Universal Base Characters,
  Modular Men/Women) dan Kenney (CC0, Mini/Blocky Characters) memang
  gratis untuk komersial, tetapi tidak dipakai: Kenney bergaya
  blocky/chibi (bertentangan dengan proporsi realistis yang diminta),
  model Quaternius ber-rig glTF/FBX sedangkan LibGDX inti tidak punya
  loader glTF/skinning (perlu dependensi + pipeline animasi baru),
  dan tidak ada varian hijab/peci/batik Paman/kasir serta pose
  duduk/naik-motor khas game ini. Model prosedural original
  dipertahankan dan diperbaiki; tidak ada aset eksternal di APK.

## Update 14.1.0

- Asset NPC dari Drive pengguna (NPC_Realistic_14_GLB.zip / Blender): 14 model GLB
  basis MakeHuman/MPFB CC0, ±32 ribu segitiga + 53 tulang per karakter, tanpa
  animasi. Tidak diintegrasikan: LibGDX inti tidak punya loader glTF/skinning,
  dan 14×32 ribu segitiga ber-skinning terlalu berat untuk Tecno Spark Go3
  (APK juga membengkak ±36 MB). Sebagai gantinya variasi NPC prosedural
  ditambah mendekati gaya set itu (blazer, peci krem/cokelat, hijab sage,
  vendor bercelemek, kurir, pekerja konstruksi, anak sekolah, lansia),
  pose tangan/siku/berkendara v14 dipertahankan.
- Warteg Sari Rasa (Mbak Sari) + distrik Kampung Aether Selatan prosedural.
