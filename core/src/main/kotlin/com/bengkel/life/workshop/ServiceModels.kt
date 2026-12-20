package com.bengkel.life.workshop

import com.badlogic.gdx.graphics.Color

enum class VehicleType(val displayName: String) {
    MOTOR("Motor"),
    MOBIL("Mobil")
}

enum class DamageSeverity(val label: String, val feeMultiplier: Float, val timeMultiplier: Float) {
    RINGAN("Kerusakan Ringan", 1.0f, 0.90f),
    SEDANG("Kerusakan Sedang", 1.25f, 1.10f),
    BERAT("Kerusakan Berat", 1.55f, 1.35f)
}

enum class ServiceType(
    val displayName: String,
    val baseFee: Int,
    val partCost: Int,
    val workDurationSec: Float,
    val indicatorColor: Color
) {
    GANTI_OLI("Ganti Oli", 65_000, 35_000, 3.0f, Color(0.92f, 0.72f, 0.14f, 1f)),
    GANTI_BAN("Ganti Ban", 90_000, 55_000, 4.0f, Color(0.30f, 0.32f, 0.36f, 1f)),
    PERBAIKI_MESIN("Perbaiki Mesin", 220_000, 110_000, 6.0f, Color(0.85f, 0.25f, 0.18f, 1f)),
    PERBAIKI_REM("Perbaiki Rem", 120_000, 65_000, 4.5f, Color(0.88f, 0.42f, 0.14f, 1f)),
    GANTI_AKI("Ganti Aki", 110_000, 75_000, 3.0f, Color(0.18f, 0.72f, 0.45f, 1f)),
    CUCI_KENDARAAN("Cuci Kendaraan", 45_000, 10_000, 2.5f, Color(0.24f, 0.66f, 0.92f, 1f)),
    CAT_ULANG("Cat Ulang", 260_000, 130_000, 6.5f, Color(0.76f, 0.28f, 0.78f, 1f))
}

enum class ServiceTaskStatus {
    WAITING_IN_QUEUE,
    IN_SERVICE,
    READY_FOR_PICKUP
}

data class CustomerOrder(
    val id: Int,
    val customerName: String,
    val vehicleType: VehicleType,
    val vehicleModel: String,
    val requestedService: ServiceType,
    val severity: DamageSeverity,
    val paintColor: Color,
    var status: ServiceTaskStatus = ServiceTaskStatus.WAITING_IN_QUEUE,
    var progressSeconds: Float = 0f,
    var patience: Float = 100f
) {
    val effectiveDurationSec: Float
        get() = (requestedService.workDurationSec * severity.timeMultiplier).coerceAtLeast(1.0f)

    val totalPrice: Int
        get() = ((requestedService.baseFee * severity.feeMultiplier).toInt()) + requestedService.partCost

    val progressRatio: Float
        get() = (progressSeconds / effectiveDurationSec).coerceIn(0f, 1f)
}
