package com.bengkel.life.world

enum class InteractableKind {
    SERVICE_VEHICLE,
    WORKBENCH,
    PARTS_RACK,
    COMPRESSOR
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
    RUMAH_PEMAIN("Rumah Raka", -18.0f, -14.0f, 0f)
}
