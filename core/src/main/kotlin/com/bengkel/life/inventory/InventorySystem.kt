package com.bengkel.life.inventory

/**
 * Barang yang bisa dibeli di toko dan disimpan di tas (inventory).
 * [partsValue] = jumlah stok suku cadang yang didapat kalau barang dipakai
 * di bengkel, jadi inventory terhubung langsung ke sistem servis.
 */
enum class ShopItem(
    val displayName: String,
    val shortName: String,
    val buyPrice: Int,
    val partsValue: Int,
    val description: String
) {
    OLI_MESIN("Oli Mesin 1L", "Oli", 250, 1, "Untuk servis ganti oli."),
    BUSI("Busi Iridium", "Busi", 180, 1, "Pengapian lebih stabil."),
    FILTER_OLI("Filter Oli", "Filter", 150, 1, "Pasangan wajib ganti oli."),
    KAMPAS_REM("Kampas Rem", "Rem", 350, 2, "Untuk perbaikan rem."),
    AKI("Aki 12V", "Aki", 950, 3, "Aki kering siap pasang."),
    BAN("Ban Tubeless", "Ban", 1_100, 3, "Ban motor/mobil tubeless."),
    RANTAI("Rantai + Gir Set", "Rantai", 700, 2, "Set rantai dan gir."),
    LAMPU_LED("Lampu LED", "Lampu", 300, 1, "Lampu utama LED terang.");

    /** Harga jual kembali ke toko (60% harga beli). */
    val sellPrice: Int get() = (buyPrice * 0.6f).toInt()
}

/**
 * Tas pemain: mulai 5 slot, bisa di-upgrade di toko menjadi 10/15/20 slot.
 * Satu slot menampung satu barang.
 */
class InventorySystem {
    companion object {
        val CAPACITY_TIERS = listOf(5, 10, 15, 20)
        /** Biaya naik ke tier berikutnya (indeks = tier saat ini). */
        val UPGRADE_COSTS = listOf(1_000, 2_500, 5_000)
    }

    var tier: Int = 0
        private set

    private val slots = MutableList<ShopItem?>(CAPACITY_TIERS[0]) { null }

    val capacity: Int get() = CAPACITY_TIERS[tier]
    val usedSlots: Int get() = slots.count { it != null }
    val isFull: Boolean get() = usedSlots >= capacity
    val isMaxTier: Boolean get() = tier >= CAPACITY_TIERS.lastIndex
    val nextUpgradeCost: Int? get() = if (isMaxTier) null else UPGRADE_COSTS[tier]
    val nextCapacity: Int? get() = if (isMaxTier) null else CAPACITY_TIERS[tier + 1]

    fun itemAt(index: Int): ShopItem? = slots.getOrNull(index)

    /** Tambah barang ke slot kosong pertama. false kalau tas penuh. */
    fun add(item: ShopItem): Boolean {
        val idx = slots.indexOfFirst { it == null }
        if (idx < 0) return false
        slots[idx] = item
        return true
    }

    /** Ambil (dan kosongkan) barang di slot tertentu. */
    fun takeAt(index: Int): ShopItem? {
        val item = slots.getOrNull(index) ?: return null
        slots[index] = null
        return item
    }

    fun countOf(item: ShopItem): Int = slots.count { it == item }

    /** Naikkan tier kapasitas. Pembayaran diurus pemanggil. */
    fun upgrade(): Boolean {
        if (isMaxTier) return false
        tier += 1
        while (slots.size < capacity) slots.add(null)
        return true
    }

    fun reset() {
        tier = 0
        slots.clear()
        repeat(CAPACITY_TIERS[0]) { slots.add(null) }
    }

    /** Serialisasi untuk save: "tier;OLI_MESIN,-,AKI,..." */
    fun serialize(): String =
        tier.toString() + ";" + slots.joinToString(",") { it?.name ?: "-" }

    fun restore(data: String?) {
        reset()
        if (data.isNullOrBlank()) return
        val parts = data.split(";", limit = 2)
        val savedTier = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, CAPACITY_TIERS.lastIndex) ?: 0
        tier = savedTier
        while (slots.size < capacity) slots.add(null)
        val items = parts.getOrNull(1)?.split(",") ?: emptyList()
        items.forEachIndexed { i, token ->
            if (i < slots.size) {
                slots[i] = ShopItem.entries.find { it.name == token.trim() }
            }
        }
    }
}
