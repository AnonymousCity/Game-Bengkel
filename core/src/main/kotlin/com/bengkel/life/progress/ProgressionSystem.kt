package com.bengkel.life.progress

enum class WorkshopUpgradeType(
    val displayName: String,
    val cost: Int,
    val speedBonusRatio: Float,
    val minWorkshopLevel: Int
) {
    KOMPRESOR_PRO("Kompresor Angin Pro", 2_500, 0.20f, 1),
    DONGKRAK_HIDROLIK("Dongkrak Hidrolik", 4_000, 0.25f, 1),
    ALAT_CAT_POLES("Spray Gun & Poles", 6_000, 0.30f, 2),
    SCANNER_INJEKSI("Scanner Diagnostik Mesin", 9_000, 0.35f, 3)
}

/**
 * Upgrade fasilitas bengkel (v11), dibangun berurutan sesuai urutan enum:
 * fasilitas berikutnya baru bisa dibeli setelah yang sebelumnya dimiliki
 * (prasyarat ditegakkan di WorkshopServiceSystem.buyFacilityUpgrade).
 * Level bengkel naik dari EXP servis, bukan dibeli dengan uang.
 */
enum class WorkshopFacilityUpgrade(
    val displayName: String,
    val cost: Int,
    val minWorkshopLevel: Int,
    val description: String,
    val benefitLabel: String
) {
    WORKSHOP_LUAS(
        "Workshop Lebih Luas", 5_000, 2,
        "Area kerja diperlebar dan bay servis ditata ulang, jadi kendaraan yang antre tidak lagi berdesakan di halaman bengkel.",
        "Bay servis kedua + petak parkir tambahan (maks 6 kendaraan, dari 4)"
    ),
    KANTIN(
        "Kantin Bengkel", 7_500, 3,
        "Warung kecil di sudut bengkel yang jual kopi, teh, dan gorengan, jadi pelanggan yang menunggu bisa ngemil dulu sambil santai.",
        "Kesabaran pelanggan duduk turun lebih lambat, +1 reputasi tiap pembayaran"
    ),
    RUANG_TUNGGU_AC(
        "Ruang Tunggu AC", 10_000, 4,
        "Ruang tunggu dipasang AC dan kursi yang lebih empuk, pelanggan betah menunggu walau servisnya agak lama.",
        "Kesabaran pelanggan duduk turun jauh lebih lambat"
    ),
    AREA_CUCI_DETAILING(
        "Area Cuci & Detailing", 12_500, 5,
        "Area khusus cuci, poles, dan detailing dengan peralatan yang tertata rapi, pekerjaan jadi lebih cepat beres.",
        "Kecepatan semua servis +10%"
    ),
    GUDANG_BESAR(
        "Gudang Suku Cadang Besar", 15_000, 6,
        "Gudang suku cadang diperbesar dengan rak-rak baru, jadi sekali pesan bisa sekalian banyak dan tidak bolak-balik ke supplier.",
        "Restok suku cadang +60% jumlahnya dengan harga yang sama (rak & pesanan telepon)"
    ),
    SHOWROOM_MODIF(
        "Showroom & Area Modifikasi", 20_000, 7,
        "Showroom kecil untuk memajang hasil modifikasi dan aksesori, pelanggan jadi lebih percaya dan rela membayar lebih.",
        "Pembayaran servis +10%"
    )
}

class ProgressionSystem {
    var mechanicLevel: Int = 1
        private set

    var mechanicXp: Int = 0
        private set

    var workshopLevel: Int = 1
        private set

    /** EXP bengkel menuju level berikutnya (v11); +10 per servis selesai. */
    var workshopExp: Int = 0
        private set

    var reputation: Int = 12
        private set

    private val unlockedUpgrades = mutableSetOf<WorkshopUpgradeType>()
    private val ownedFacilities = mutableSetOf<WorkshopFacilityUpgrade>()

    val xpForNextLevel: Int
        get() = mechanicLevel * 120

    /** EXP yang dibutuhkan dari level bengkel saat ini ke level berikutnya. */
    val expForNextWorkshopLevel: Int
        get() = workshopLevel * 100

    /**
     * Sisa dari jalur lama "beli level bengkel pakai uang" (sebelum v11).
     * Dipertahankan hanya supaya pemanggil lama tidak rusak; level bengkel
     * sekarang naik dari EXP servis, nilai ini tidak lagi dipakai membeli apa pun.
     */
    val workshopUpgradeCost: Int
        get() = workshopLevel * 6_000

    fun addXp(amount: Int): Boolean {
        if (amount <= 0) return false
        mechanicXp += amount
        var leveledUp = false
        while (mechanicXp >= xpForNextLevel) {
            mechanicXp -= xpForNextLevel
            mechanicLevel += 1
            leveledUp = true
        }
        return leveledUp
    }

    /**
     * Tambah EXP bengkel. Mengembalikan true bila naik level (bisa lebih
     * dari satu level sekaligus); sisa EXP terbawa ke level berikutnya.
     */
    fun addWorkshopExp(amount: Int): Boolean {
        if (amount <= 0) return false
        workshopExp += amount
        var leveledUp = false
        while (workshopExp >= expForNextWorkshopLevel) {
            workshopExp -= expForNextWorkshopLevel
            workshopLevel += 1
            leveledUp = true
        }
        return leveledUp
    }

    fun adjustReputation(delta: Int) {
        reputation = (reputation + delta).coerceIn(0, 1000)
    }

    fun hasUpgrade(upgrade: WorkshopUpgradeType): Boolean = unlockedUpgrades.contains(upgrade)

    fun getOwnedUpgrades(): Set<WorkshopUpgradeType> = unlockedUpgrades.toSet()

    fun unlockUpgrade(upgrade: WorkshopUpgradeType): Boolean {
        if (unlockedUpgrades.contains(upgrade)) return false
        if (workshopLevel < upgrade.minWorkshopLevel) return false
        unlockedUpgrades.add(upgrade)
        return true
    }

    fun hasFacility(facility: WorkshopFacilityUpgrade): Boolean =
        ownedFacilities.contains(facility)

    fun getOwnedFacilities(): Set<WorkshopFacilityUpgrade> = ownedFacilities.toSet()

    /**
     * Tandai fasilitas sebagai dimiliki. Gagal (false) bila sudah dimiliki
     * atau level bengkel belum cukup. Prasyarat berurutan dan pembayaran
     * ditegakkan pemanggil (WorkshopServiceSystem.buyFacilityUpgrade).
     */
    fun unlockFacility(facility: WorkshopFacilityUpgrade): Boolean {
        if (ownedFacilities.contains(facility)) return false
        if (workshopLevel < facility.minWorkshopLevel) return false
        ownedFacilities.add(facility)
        return true
    }

    /**
     * Jalur lama menaikkan level bengkel pakai uang/reputasi: sejak v11
     * tidak berlaku lagi. Level bengkel naik dari EXP servis
     * ([addWorkshopExp]); fungsi ini selalu menolak tanpa mengubah apa pun.
     */
    fun upgradeWorkshopBuilding(): Boolean = false

    fun getTotalSpeedMultiplier(): Float {
        val levelBonus = (mechanicLevel - 1) * 0.08f
        val equipmentBonus = unlockedUpgrades.sumOf { it.speedBonusRatio.toDouble() }.toFloat()
        // Manfaat AREA_CUCI_DETAILING: semua servis 10% lebih cepat.
        val facilityBonus = if (hasFacility(WorkshopFacilityUpgrade.AREA_CUCI_DETAILING)) 0.10f else 0f
        return 1.0f + levelBonus + equipmentBonus + facilityBonus
    }

    fun restoreState(
        mechanicLevel: Int,
        mechanicXp: Int,
        workshopLevel: Int,
        reputation: Int,
        upgrades: Set<WorkshopUpgradeType>,
        workshopExp: Int = 0,
        facilities: Set<WorkshopFacilityUpgrade> = emptySet()
    ) {
        this.mechanicLevel = mechanicLevel.coerceAtLeast(1)
        this.mechanicXp = mechanicXp.coerceAtLeast(0)
        this.workshopLevel = workshopLevel.coerceAtLeast(1)
        this.reputation = reputation.coerceIn(0, 1000)
        unlockedUpgrades.clear()
        unlockedUpgrades.addAll(upgrades)
        ownedFacilities.clear()
        ownedFacilities.addAll(facilities)
        // Normalkan EXP yang melewati ambang (mis. data lama/korup ringan)
        // dengan aturan yang sama seperti addWorkshopExp, supaya invariant
        // workshopExp < expForNextWorkshopLevel selalu terjaga.
        this.workshopExp = workshopExp.coerceAtLeast(0)
        while (this.workshopExp >= expForNextWorkshopLevel) {
            this.workshopExp -= expForNextWorkshopLevel
            this.workshopLevel += 1
        }
    }
}
