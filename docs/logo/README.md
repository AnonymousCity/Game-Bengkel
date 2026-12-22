# Logo Bengkel Life

Logo original, digambar programatik dengan Python + PIL (`make_logo.py`,
supersampling 4x): atap bengkel putih/teal di atas gear oranye, disilang
kunci inggris putih/teal, latar gradasi navy→teal membulat. Tanpa teks,
bentuk tebal agar terbaca di ukuran ikon kecil (48px).

## File

- `bengkel-life-logo.png` — logo 1024x1024 (salinan untuk docs/preview).
- `../../assets/logo/bengkel_life_logo.png` — 1024x1024, dimuat game via
  `Texture(Gdx.files.internal("logo/bengkel_life_logo.png"))`.
- `../../assets/logo/bengkel_life_logo_small.png` — 256x256.
- Ikon Android: `android/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/`
  `ic_launcher.png` + `ic_launcher_round.png` (48/72/96/144/192px), plus
  adaptive icon `mipmap-anydpi-v26/` dengan foreground
  `drawable/ic_launcher_foreground.png` (432x432, mark di safe zone) dan
  background `@color/ic_launcher_background` (`values/ic_launcher_background.xml`,
  `#0B2E3E`). Manifest memakai `android:icon` + `android:roundIcon`.

## Regenerasi

```bash
python3 docs/logo/make_logo.py
```

Script menulis ulang semua PNG logo/ikon dan XML adaptive icon di atas.
