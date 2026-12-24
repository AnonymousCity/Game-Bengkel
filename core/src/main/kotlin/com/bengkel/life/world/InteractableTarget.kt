package com.bengkel.life.world

enum class InteractableKind {
    SERVICE_VEHICLE,
    WORKBENCH,
    PARTS_RACK,
    COMPRESSOR,
    SHOP_CASHIER,
    /** Meja kasir bengkel v10: pelanggan menjelaskan & membayar di sini. */
    WORKSHOP_CASHIER,
    PAMAN,
    /** NPC quest fisik v9 (Pak Wijaya, Bu Ratna, Bara, Dito). */
    QUEST_NPC
}

data class InteractableTarget(
    val id: String,
    val label: String,
    val kind: InteractableKind
)

/**
 * Lokasi teleport kota. Spawn selalu di trotoar/halaman aman di luar
 * collider bangunan dan di luar aspal. Konvensi spawnYaw pemain:
 * -90 = menghadap utara (-Z), 90 = selatan (+Z), 0 = timur, 180 = barat.
 */
enum class CityLocation(
    val displayName: String,
    val spawnX: Float,
    val spawnZ: Float,
    val spawnYaw: Float
) {
    BENGKEL_UTAMA("Bengkel Utama", 0f, 7.5f, -90f),
    JALAN_RAYA("Jalan Raya & Parkir", 0f, 19.3f, -90f),
    TOKO_SUKU_CADANG("Toko Suku Cadang (Bu Ratna)", -14.8f, 7.8f, -135f),
    SPBU("SPBU Kota", 19.0f, 9.1f, -90f),
    // Bengkel pesaing kini sejajar jalan lingkungan utara (front ke utara)
    BENGKEL_PESAING("Bengkel Pesaing (Bara)", 21.0f, -20.6f, 90f),
    // Rumah Raka sejajar jalan lingkungan utara, spawn di halaman depan
    RUMAH_PEMAIN("Rumah Raka", -21.0f, -20.2f, 90f),
    PERUMAHAN_UTARA("Perumahan Utara", -20.0f, -21.85f, 90f),
    RUKO_SELATAN("Taman & Ruko Selatan", 0f, 38.15f, 90f),
    GAPURA_TIMUR("Gapura Timur", 63.0f, 9.1f, 0f),
    // ---- Distrik baru v9 ----
    PERUMAHAN_BARU("Perumahan Baru", -7.0f, -45.15f, -90f),
    PERTOKOAN_SELATAN("Pertokoan Selatan", 8.0f, 51.15f, 90f),
    // Di tepi aspal depan loading dock gudang barat (dock x -60,5..-59,4);
    // spawn lama -59,65 berada di dalam collider dock setinggi 0,6 m.
    KAWASAN_GUDANG("Kawasan Gudang", -58.8f, -6.0f, 180f),
    TAMAN_KOTA("Taman Kota", 0f, 44.85f, -90f),
    WARTEG_SARI_RASA("Warteg Sari Rasa (Mbak Sari)", -30f, 8.6f, -90f),
    KAMPUNG_AETHER_SELATAN("Kampung Aether Selatan", 0f, 69.8f, 90f)
}
