package com.bengkel.life.progress

enum class WorkshopUpgradeType(
    val displayName: String,
    val cost: Int,
    val speedBonusRatio: Float,
    val minWorkshopLevel: Int
) {
    KOMPRESOR_PRO("Kompresor Angin Pro", 350_000, 0.20f, 1),
    DONGKRAK_HIDROLIK("Dongkrak Hidrolik", 550_000, 0.25f, 1),
    ALAT_CAT_POLES("Spray Gun & Poles", 800_000, 0.30f, 2),
    SCANNER_INJEKSI("Scanner Diagnostik Mesin", 1_200_000, 0.35f, 3)
}

class ProgressionSystem {
    var mechanicLevel: Int = 1
        private set

    var mechanicXp: Int = 0
        private set

    var workshopLevel: Int = 1
        private set

    var reputation: Int = 12
        private set

    private val unlockedUpgrades = mutableSetOf<WorkshopUpgradeType>()

    val xpForNextLevel: Int
        get() = mechanicLevel * 120

    val workshopUpgradeCost: Int
        get() = workshopLevel * 900_000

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

    fun upgradeWorkshopBuilding(): Boolean {
        if (reputation < workshopLevel * 15) return false
        workshopLevel += 1
        return true
    }

    fun getTotalSpeedMultiplier(): Float {
        val levelBonus = (mechanicLevel - 1) * 0.08f
        val equipmentBonus = unlockedUpgrades.sumOf { it.speedBonusRatio.toDouble() }.toFloat()
        return 1.0f + levelBonus + equipmentBonus
    }

        fun restoreState(
        mechanicLevel: Int,
        mechanicXp: Int,
        workshopLevel: Int,
        reputation: Int,
        upgrades: Set<WorkshopUpgradeType>
    ) {
        this.mechanicLevel = mechanicLevel.coerceAtLeast(1)
        this.mechanicXp = mechanicXp.coerceAtLeast(0)
        this.workshopLevel = workshopLevel.coerceAtLeast(1)
        this.reputation = reputation.coerceIn(0, 1000)
        unlockedUpgrades.clear()
        unlockedUpgrades.addAll(upgrades)
    }
        
}
