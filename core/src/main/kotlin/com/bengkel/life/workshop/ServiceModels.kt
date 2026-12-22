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
    GANTI_OLI("Ganti Oli", 300, 150, 3.0f, Color(0.92f, 0.72f, 0.14f, 1f)),
    GANTI_BAN("Ganti Ban", 400, 250, 4.0f, Color(0.30f, 0.32f, 0.36f, 1f)),
    PERBAIKI_MESIN("Perbaiki Mesin", 950, 550, 6.0f, Color(0.85f, 0.25f, 0.18f, 1f)),
    PERBAIKI_REM("Perbaiki Rem", 500, 350, 4.5f, Color(0.88f, 0.42f, 0.14f, 1f)),
    GANTI_AKI("Ganti Aki", 450, 300, 3.0f, Color(0.18f, 0.72f, 0.45f, 1f)),
    CUCI_KENDARAAN("Cuci Kendaraan", 200, 50, 2.5f, Color(0.24f, 0.66f, 0.92f, 1f)),
    CAT_ULANG("Cat Ulang", 1_100, 700, 6.5f, Color(0.76f, 0.28f, 0.78f, 1f))
}

enum class ServiceTaskStatus {
    WAITING_IN_QUEUE,
    IN_SERVICE,
    READY_FOR_PICKUP
}

/**
 * Fase fisik pelanggan di dunia (v10): datang membawa kendaraan, keluar,
 * ke kasir menjelaskan servis, duduk menunggu, servis berjalan, kembali
 * ke kasir membayar, lalu pergi. Urutan ini yang menggerakkan aktor NPC
 * di WorkshopWorld3D; transisi sahnya divalidasi [CustomerFlow].
 */
enum class CustomerPhase(val label: String) {
    /** Masuk bengkel menuju bay servis / petak parkir dalam. */
    ARRIVING("masuk bengkel"),
    EXITING_VEHICLE("turun dari kendaraan"),
    TO_CASHIER_EXPLAIN("ke kasir"),
    AT_CASHIER_EXPLAIN("menjelaskan servis"),
    TO_SEAT("ke ruang tunggu"),
    WAITING_SEATED("duduk menunggu"),
    IN_SERVICE("servis berjalan"),
    TO_CASHIER_PAY("ke kasir membayar"),
    AT_CASHIER_PAY("membayar di kasir"),
    TO_VEHICLE("kembali ke kendaraan"),
    ENTERING_VEHICLE("masuk kendaraan"),
    LEAVING("pergi"),
    DONE("selesai")
}

/**
 * Varian keluhan pelanggan per jenis servis (v11), bahasa sehari-hari
 * seperti orang ngobrol di bengkel. Varian pertama adalah kalimat lama.
 */
private val serviceComplaintVariants: Map<ServiceType, List<String>> = mapOf(
    ServiceType.GANTI_OLI to listOf(
        "Olinya sudah hitam dan mesin terasa berat, tolong ganti oli ya.",
        "Sudah lewat jadwal ganti oli nih, tarikannya mulai berat. Sekalian cek ya, Mas.",
        "Olinya sudah encer banget, suara mesin jadi kasar. Tolong diganti ya.",
        "Terakhir ganti oli sudah lama, saya sampai lupa. Ganti sekarang saja deh."
    ),
    ServiceType.GANTI_BAN to listOf(
        "Bannya sudah botak dan sering kempes, tolong ganti ban ya.",
        "Ban belakang sudah halus, kalau hujan suka selip. Ganti saja ya biar aman.",
        "Kemarin kena paku di jalan, bannya sudah tidak bisa ditambal lagi katanya.",
        "Bannya benjol sebelah, jalannya jadi goyang. Tolong diganti ya."
    ),
    ServiceType.PERBAIKI_MESIN to listOf(
        "Mesinnya bunyi kasar dan tenaganya hilang, tolong diperiksa ya.",
        "Kalau digas suka brebet, apalagi pas nanjak. Kira-kira apanya ya?",
        "Mesinnya cepat panas, baru jalan sebentar sudah terasa tidak enak.",
        "Pagi-pagi susah hidup, harus distarter berkali-kali. Tolong dicek mesinnya."
    ),
    ServiceType.PERBAIKI_REM to listOf(
        "Remnya blong dan bunyi berdecit, tolong perbaiki remnya ya.",
        "Remnya dalam banget, harus ditekan jauh baru pakem. Ngeri kalau di turunan.",
        "Ada bunyi gesekan tiap ngerem, kampasnya mungkin sudah habis ya?",
        "Rem belakang kurang pakem, kemarin hampir nyeruduk di lampu merah."
    ),
    ServiceType.GANTI_AKI to listOf(
        "Starter-nya lemah, akinya sudah soak. Tolong ganti aki ya.",
        "Klaksonnya sudah pelan, lampu juga redup. Akinya minta ganti kayaknya.",
        "Kemarin mogok di parkiran, harus didorong dulu baru hidup. Ganti aki ya.",
        "Akinya sudah dua tahun lebih, starter-nya berat banget sekarang."
    ),
    ServiceType.CUCI_KENDARAAN to listOf(
        "Kendaraannya kotor sekali habis perjalanan jauh, tolong dicuci ya.",
        "Habis kehujanan di jalan, bodinya penuh lumpur. Cuci bersih ya.",
        "Besok mau dipakai kondangan, tolong dicuci sampai kinclong ya.",
        "Debunya sudah tebal banget, sekalian semir bannya kalau bisa."
    ),
    ServiceType.CAT_ULANG to listOf(
        "Catnya kusam dan banyak goresan, saya mau cat ulang ya.",
        "Catnya sudah pudar kena panas terus, pengin kelihatan segar lagi.",
        "Ada baret di beberapa tempat habis kesenggol di parkiran. Cat ulang saja ya.",
        "Warnanya sudah belang-belang, tolong dicat ulang biar rapi lagi."
    )
)

/** Keluhan pelanggan per jenis servis, diucapkan di kasir (bubble). */
fun serviceComplaint(service: ServiceType): String =
    serviceComplaintVariants.getValue(service).first()

/**
 * Keluhan dengan varian yang dipilih deterministik dari id order + nama
 * pelanggan: pelanggan yang sama selalu mengucapkan kalimat yang sama
 * (tidak berubah-ubah tiap bubble digambar ulang / setelah load), tapi
 * pelanggan berbeda terdengar bervariasi.
 */
fun serviceComplaint(service: ServiceType, orderId: Int, customerName: String = ""): String {
    val variants = serviceComplaintVariants.getValue(service)
    // Pencampuran bit sederhana supaya varian tersebar merata (hashCode
    // mentah mod jumlah varian polanya terlalu teratur).
    val seed = (orderId.toLong() * 2_654_435_761L) xor
        (customerName.hashCode().toLong() * 97L) xor
        (service.ordinal.toLong() * 40_503L)
    return variants[Math.floorMod(seed ushr 16, variants.size.toLong()).toInt()]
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
    var patience: Float = 100f,
    /** Fase fisik pelanggan; order baru masuk bengkel (v13 revisi). */
    var phase: CustomerPhase = CustomerPhase.ARRIVING,
    /**
     * Kendaraan sudah berhenti di bay servis utama (diatur manajer
     * aktor). Servis hanya boleh dimulai bila true, supaya kendaraan
     * yang masih parkir menunggu / sedang pindah ke bay tidak bisa
     * diservis dari petak parkir.
     */
    var vehicleInBay: Boolean = false,
    /** true bila servis dikerjakan karyawan (pemain tidak terkunci). */
    var servicedByEmployee: Boolean = false
) {
    /**
     * Durasi kerja efektif. v10 dikali 1,8 dari v9 supaya progress bar,
     * animasi lift/alat, dan pelanggan duduk menunggu terbaca jelas
     * (sekitar 5-12 detik), bukan selesai sekejap.
     */
    val effectiveDurationSec: Float
        get() = (requestedService.workDurationSec * severity.timeMultiplier * 1.8f)
            .coerceAtLeast(2.0f)

    /** Sudah menjelaskan servis di kasir (siap diservis setelah duduk). */
    val hasExplained: Boolean
        get() = phase.ordinal >= CustomerPhase.TO_SEAT.ordinal

    val totalPrice: Int
        get() = ((requestedService.baseFee * severity.feeMultiplier).toInt()) + requestedService.partCost

    val progressRatio: Float
        get() = (progressSeconds / effectiveDurationSec).coerceIn(0f, 1f)

    /** Sisa waktu servis (detik) untuk progress bar v10. */
    val remainingServiceSec: Float
        get() = (effectiveDurationSec - progressSeconds).coerceAtLeast(0f)

    /** Keluhan pelanggan ini (varian deterministik dari id + nama). */
    val complaint: String
        get() = serviceComplaint(requestedService, id, customerName)
}
