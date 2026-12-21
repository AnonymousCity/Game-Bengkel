package com.bengkel.life.world

enum class InteractableKind {
    SERVICE_VEHICLE,
    WORKBENCH,
    PARTS_RACK,
    COMPRESSOR,
    SHOP_CASHIER,
    PAMAN
}

data class InteractableTarget(
    val id: String,
    val label: String,
    val kind: InteractableKind
)

enum class CityLocation(
    val displayName: String,
    val spawnX: Float,
    val spawnZ: Float,
    val spawnYaw: Float
) {
    BENGKEL_UTAMA("Bengkel Utama", 0f, 7.5f, -90f),
    JALAN_RAYA("Jalan Raya & Parkir", 0f, 19.3f, -90f),
    TOKO_SUKU_CADANG("Toko Suku Cadang (Bu Ratna)", -16.0f, 9.2f, -90f),
    SPBU("SPBU Kota", 16.0f, 9.2f, -90f),
    BENGKEL_PESAING("Bengkel Pesaing (Bara)", 15.5f, -10.5f, -54f),
    // Spawn rumah di halaman depan teras (di luar collider rumah -21,-17);
    // spawn lama (-18,-14) di dalam collider sehingga pemain terjebak.
    RUMAH_PEMAIN("Rumah Raka", -16.4f, -11.1f, -128f),
    // Blok baru hasil perluasan kota (spawn di trotoar/jalan lingkungan,
    // di luar collider bangunan)
    PERUMAHAN_UTARA("Perumahan Utara", -38f, -21.5f, -90f),
    RUKO_SELATAN("Ruko Selatan", 24f, 31.5f, 90f),
    GAPURA_TIMUR("Gapura Timur", 47f, 9.35f, 90f)
}
