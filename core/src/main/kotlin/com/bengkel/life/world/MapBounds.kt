package com.bengkel.life.world

/**
 * Batas area bermain kota 14.1.0 (diperluas ke selatan dari v9/v14
 * z maks 62): jalan vertikal x=+-38/+-56 disambung melewati
 * pertokoan selatan (z=48) ke distrik baru Kampung Aether Selatan
 * (jalan horizontal z=74, bangunan z 61..87). Di sekelilingnya
 * dibangun tembok pembatas (lihat WorkshopWorld3D.buildBoundary)
 * dan posisi pemain juga di-clamp ke area ini supaya tidak bisa
 * keluar map / terjun ke kehampaan.
 */
object MapBounds {
    const val MIN_X: Float = -68f
    const val MAX_X: Float = 68f
    const val MIN_Z: Float = -58f
    const val MAX_Z: Float = 88.5f

    /** Celah jalan raya di tembok timur & barat (gapura kota). */
    const val ROAD_MIN_Z: Float = 10f
    const val ROAD_MAX_Z: Float = 18f
}

/** Persegi sumbu-sejajar di bidang XZ untuk audit layout (tes overlap). */
data class CityRect(
    val name: String,
    val minX: Float,
    val maxX: Float,
    val minZ: Float,
    val maxZ: Float
) {
    fun overlaps(other: CityRect): Boolean =
        minX < other.maxX && maxX > other.minX && minZ < other.maxZ && maxZ > other.minZ
}

/**
 * Aspal jalan kota 14.1.0, akurat terhadap visual di WorkshopWorld3D.
 * Horizontal: jalan utama z=14, lingkungan lama z=-25 & z=35,
 * baru z=-42 (perumahan utara), z=48 (pertokoan selatan), dan
 * z=74 (distrik baru Kampung Aether Selatan).
 * Vertikal: penghubung lama x=+-38, baru x=+-56 (kawasan gudang);
 * keduanya disambung ke selatan sampai jalan distrik z=74
 * (ujung aspal z=76,5), melewati celah di antara ruko pertokoan
 * selatan sehingga tidak ada jalan yang putus di tembok lama.
 * Trotoar berada tepat di luar rect ini (lebar 1,3 m; jalan utama
 * trotoar utara z 8,3..9,9 dan selatan z 18..19,9).
 */
val CityRoads: List<CityRect> = listOf(
    CityRect("Jalan Utama", -80f, 80f, 10f, 18f),
    CityRect("Jalan Perumahan Baru", -59f, 59f, -44.5f, -39.5f),
    CityRect("Jalan Lingkungan Utara", -59f, 59f, -27.5f, -22.5f),
    CityRect("Jalan Lingkungan Selatan", -59f, 59f, 32.5f, 37.5f),
    CityRect("Jalan Pertokoan Selatan", -59f, 59f, 45.5f, 50.5f),
    CityRect("Jalan Distrik Selatan", -59f, 59f, 71.5f, 76.5f),
    CityRect("Jalan Vertikal Barat", -41f, -35f, -44.5f, 76.5f),
    CityRect("Jalan Vertikal Timur", 35f, 41f, -44.5f, 76.5f),
    CityRect("Jalan Gudang Barat", -59f, -53f, -44.5f, 76.5f),
    CityRect("Jalan Gudang Timur", 53f, 59f, -44.5f, 76.5f)
)

/**
 * Footprint tanah bangunan utama v9 (badan + teras/awning depan;
 * pagar, taman, jalur masuk, dan apron gudang tidak termasuk).
 * Semua rect sejajar sumbu karena semua bangunan kini sejajar
 * jalan/trotoar (tidak ada lagi yang miring 38 derajat).
 * Tes audit: tidak ada footprint yang overlap [CityRoads] maupun
 * footprint lain, dan semuanya di dalam [MapBounds].
 */
val CityLayoutFootprints: List<CityRect> = listOf(
    CityRect("Bengkel Utama", -12f, 12f, -10f, 10f),
    CityRect("Toko Bangunan", -7.7f, 7.7f, 20f, 30.55f),
    CityRect("Toko Suku Cadang", -24f, -14f, -1f, 7.9f),
    // Warteg Sari Rasa di barat bengkel (menghadap selatan ke jalan
    // utama; badan + teras bangku, area berdiri pemain z 8,2..9,9 bebas)
    CityRect("Warteg Sari Rasa", -34.2f, -25.8f, -0.2f, 8.2f),
    CityRect("SPBU", 13.75f, 24.25f, -5f, 8.35f),
    CityRect("Rumah Raka", -25.5f, -16.5f, -20.9f, -12.1f),
    CityRect("Bengkel Pesaing", 15.5f, 26.5f, -19.8f, -11f),
    // Perumahan baru baris utara (menghadap selatan ke jalan z=-42)
    CityRect("Rumah Utara Baru -47", -51.5f, -42.5f, -55f, -46.2f),
    CityRect("Rumah Utara Baru -22", -26.5f, -17.5f, -55f, -46.2f),
    CityRect("Rumah Utara Baru -7", -11.5f, -2.5f, -55f, -46.2f),
    CityRect("Rumah Utara Baru 8", 3.5f, 12.5f, -55f, -46.2f),
    CityRect("Rumah Utara Baru 23", 18.5f, 27.5f, -55f, -46.2f),
    CityRect("Rumah Utara Baru 47", 42.5f, 51.5f, -55f, -46.2f),
    // Perumahan baru baris tengah (menghadap utara ke jalan z=-42)
    CityRect("Rumah Tengah Baru -47", -51.5f, -42.5f, -37.75f, -28.95f),
    CityRect("Rumah Tengah Baru -22", -26.5f, -17.5f, -37.75f, -28.95f),
    CityRect("Rumah Tengah Baru -7", -11.5f, -2.5f, -37.75f, -28.95f),
    CityRect("Rumah Tengah Baru 8", 3.5f, 12.5f, -37.75f, -28.95f),
    CityRect("Rumah Tengah Baru 23", 18.5f, 27.5f, -37.75f, -28.95f),
    CityRect("Rumah Tengah Baru 47", 42.5f, 51.5f, -37.75f, -28.95f),
    // Sisi jalan vertikal lama (menghadap x=+-38) & warung jalan utama
    CityRect("Ruko Barat", -51.5f, -42.65f, -16.5f, -7.5f),
    CityRect("Ruko Timur", 42.65f, 51.5f, -16.5f, -7.5f),
    CityRect("Warung Barat", -51.5f, -42.5f, -1f, 7.85f),
    CityRect("Warung Timur", 42.5f, 51.5f, -1f, 7.85f),
    // Selatan jalan utama (menghadap utara ke jalan utama / vertikal)
    CityRect("Ruko Selatan Jalan Utama Barat", -28.5f, -19.5f, 21.15f, 30f),
    CityRect("Ruko Selatan Jalan Utama Timur", 19.5f, 28.5f, 21.15f, 30f),
    CityRect("Rumah Barat Selatan", -51.5f, -42.7f, 21f, 30f),
    CityRect("Rumah Timur Selatan", 42.7f, 51.5f, 21f, 30f),
    // Taman/alun-alun di antara jalan z=35 dan z=48
    CityRect("Taman Kota", -33f, 33f, 39.2f, 44f),
    // Pertokoan selatan baru (menghadap utara ke jalan z=48)
    CityRect("Ruko Pertokoan Selatan -47", -51.5f, -42.5f, 51.85f, 60.7f),
    CityRect("Ruko Pertokoan Selatan -22", -26.5f, -17.5f, 51.85f, 60.7f),
    CityRect("Ruko Pertokoan Selatan -7", -11.5f, -2.5f, 51.85f, 60.7f),
    CityRect("Ruko Pertokoan Selatan 8", 3.5f, 12.5f, 51.85f, 60.7f),
    CityRect("Ruko Pertokoan Selatan 23", 18.5f, 27.5f, 51.85f, 60.7f),
    CityRect("Ruko Pertokoan Selatan 47", 42.5f, 51.5f, 51.85f, 60.7f),
    // Kawasan gudang/industri di luar jalan vertikal baru x=+-56
    CityRect("Gudang Barat Utara", -67.5f, -60.5f, -57.5f, -46.5f),
    CityRect("Gudang Barat Tengah", -67.5f, -60.5f, -11.5f, -0.5f),
    CityRect("Gudang Barat Selatan", -67.5f, -60.5f, 20.1f, 31.1f),
    CityRect("Gudang Timur Utara", 60.5f, 67.5f, -57.5f, -46.5f),
    CityRect("Gudang Timur Tengah", 60.5f, 67.5f, -11.5f, -0.5f),
    CityRect("Gudang Timur Selatan", 60.5f, 67.5f, 20.1f, 31.1f),
    // ---- Distrik baru Kampung Aether Selatan 14.1.0 (jalan z=74) ----
    // Baris utara jalan distrik (menghadap selatan, yaw 0)
    CityRect("Ruko Distrik Selatan -47", -51.5f, -42.5f, 61.5f, 70.35f),
    CityRect("Rumah Distrik Selatan -22", -26.5f, -17.5f, 61.2f, 70f),
    CityRect("Warung Distrik Selatan -7", -11.2f, -2.8f, 61.6f, 69.9f),
    CityRect("Rumah Distrik Selatan 8", 3.5f, 12.5f, 61.2f, 70f),
    CityRect("Ruko Distrik Selatan 23", 18.5f, 27.5f, 61.5f, 70.35f),
    CityRect("Rumah Distrik Selatan 47", 42.5f, 51.5f, 61.2f, 70f),
    // Baris selatan jalan distrik (menghadap utara, yaw 180)
    CityRect("Rumah Distrik Selatan Bawah -47", -51.5f, -42.5f, 78f, 86.8f),
    CityRect("Ruko Distrik Selatan Bawah -22", -26.5f, -17.5f, 77.5f, 86.35f),
    CityRect("Taman Kampung Selatan", -13f, 13f, 77.9f, 86.6f),
    CityRect("Rumah Distrik Selatan Bawah 23", 18.5f, 27.5f, 78f, 86.8f),
    CityRect("Warung Distrik Selatan Bawah 47", 42.8f, 51.2f, 78.1f, 86.4f)
)
