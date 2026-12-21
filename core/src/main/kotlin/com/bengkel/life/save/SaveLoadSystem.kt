package com.bengkel.life.save

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestSystem
import com.bengkel.life.story.StorySystem
import com.bengkel.life.workshop.WorkshopServiceSystem

class SaveLoadSystem(
    private val prefsName: String = "bengkel_life_simulator_save_v1"
) {
    private fun prefs(): Preferences =
        // Di luar aplikasi LibGDX (mis. tes logika) pakai penyimpanan memori
        if (Gdx.app != null) Gdx.app.getPreferences(prefsName) else MemoryPreferences

    fun hasSavedGame(): Boolean = prefs().getBoolean("has_save", false)

    fun saveGame(
        serviceSystem: WorkshopServiceSystem,
        storySystem: StorySystem,
        questSystem: QuestSystem
    ): Boolean {
        val p = prefs()
        p.putBoolean("has_save", true)

        // Waktu & Ekonomi
        p.putInteger("day", serviceSystem.dayCycle.currentDay)
        p.putFloat("hour", serviceSystem.dayCycle.hourOfDay)
        p.putInteger("cash", serviceSystem.economy.cash)
        p.putInteger("savings", serviceSystem.economy.savings)
        p.putInteger("debt", serviceSystem.economy.debt)
        p.putInteger("unpaid_bills", serviceSystem.economy.unpaidBills)
        p.putInteger("parts_stock", serviceSystem.partsStock)
        p.putInteger("completed_jobs", serviceSystem.completedJobsCount)

        // Progres & Upgrade
        p.putInteger("mechanic_level", serviceSystem.progression.mechanicLevel)
        p.putInteger("mechanic_xp", serviceSystem.progression.mechanicXp)
        p.putInteger("workshop_level", serviceSystem.progression.workshopLevel)
        p.putInteger("reputation", serviceSystem.progression.reputation)
        val upgradesCsv = serviceSystem.progression.getOwnedUpgrades().joinToString(",") { it.name }
        p.putString("upgrades_csv", upgradesCsv)

        // Karyawan
        val hiredCsv = serviceSystem.employees.getHiredEmployees().joinToString(";") {
            "${it.id}:${it.skillLevel}:${it.assignedToServiceBay}"
        }
        p.putString("hired_employees_csv", hiredCsv)

        // Story & Hubungan NPC
        p.putString("story_chapter", storySystem.currentChapter.name)
        p.putString("story_node_id", storySystem.activeNodeId)
        p.putString("story_ending", storySystem.endingTitle ?: "")
        p.putInteger("story_choices_made", storySystem.choicesMade)
        val relationsCsv = storySystem.getAllRelationsSnapshot().entries.joinToString(",") {
            "${it.key}=${it.value}"
        }
        p.putString("npc_relations_csv", relationsCsv)

        // Buka/tutup bengkel, tas, promosi medsos
        p.putString("player_name", serviceSystem.playerName)
        p.putBoolean("name_chosen", serviceSystem.nameChosen)
        p.putBoolean("workshop_open", serviceSystem.isWorkshopOpen)
        p.putBoolean("intro_done", serviceSystem.introDone)
        p.putInteger("intro_index", serviceSystem.introIndex)
        p.putInteger("last_weekly_rent_day", serviceSystem.economy.lastWeeklyRentDay)
        p.putInteger("last_monthly_rent_day", serviceSystem.economy.lastMonthlyRentDay)
        p.putBoolean("economy_small_rupiah", true)
        p.putString("inventory_data", serviceSystem.inventory.serialize())
        p.putInteger("last_promo_day", serviceSystem.lastPromoDay)
        p.putInteger("promo_until_day", serviceSystem.promoBoostUntilDay)

        // Quest
        val questsCsv = questSystem.exportStatuses().entries.joinToString(";") {
            "${it.key}=${it.value}"
        }
        p.putString("quests_csv", questsCsv)

        p.flush()
        return true
    }

    fun loadGame(
        serviceSystem: WorkshopServiceSystem,
        storySystem: StorySystem,
        questSystem: QuestSystem
    ): Boolean {
        val p = prefs()
        if (!p.getBoolean("has_save", false)) return false

        val savedDay = p.getInteger("day", 1)
        val savedHour = p.getFloat("hour", 8f)
        serviceSystem.dayCycle.advanceHours(0f) { _, _ -> }
        serviceSystem.restoreDayAndTime(savedDay, savedHour)

        // Migrasi save lama berskala ratusan ribu/jutaan ke rupiah kecil:
        // nilai uang lama dibagi 100 sekali saja (ditandai economy_small_rupiah).
        val smallRupiah = p.getBoolean("economy_small_rupiah", false)
        fun money(key: String, def: Int): Int {
            val v = p.getInteger(key, def)
            return if (smallRupiah) v else v / 100
        }
        serviceSystem.restoreEconomyAndStock(
            cash = money("cash", 2_500),
            savings = money("savings", 500),
            debt = money("debt", 15_000),
            unpaidBills = money("unpaid_bills", 0),
            partsStock = p.getInteger("parts_stock", 10),
            completedJobs = p.getInteger("completed_jobs", 0)
        )
        serviceSystem.economy.restoreState(
            serviceSystem.economy.cash, serviceSystem.economy.savings,
            serviceSystem.economy.debt, serviceSystem.economy.unpaidBills,
            lastWeeklyRentDayVal = p.getInteger("last_weekly_rent_day", 0),
            lastMonthlyRentDayVal = p.getInteger("last_monthly_rent_day", 0)
        )

        val ownedUpgrades = p.getString("upgrades_csv", "")
            .split(",")
            .mapNotNull { token -> WorkshopUpgradeType.entries.find { it.name == token.trim() } }
            .toSet()

        serviceSystem.progression.restoreState(
            mechanicLevel = p.getInteger("mechanic_level", 1),
            mechanicXp = p.getInteger("mechanic_xp", 0),
            workshopLevel = p.getInteger("workshop_level", 1),
            reputation = p.getInteger("reputation", 12),
            upgrades = ownedUpgrades
        )

        val hiredEntries = p.getString("hired_employees_csv", "")
            .split(";")
            .filter { it.isNotBlank() }
            .mapNotNull { entry ->
                val parts = entry.split(":")
                val id = parts.getOrNull(0) ?: return@mapNotNull null
                val skill = parts.getOrNull(1)?.toIntOrNull() ?: 1
                val assigned = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: true
                Triple(id, skill, assigned)
            }
        serviceSystem.employees.restoreHiredState(hiredEntries)

        val relationsMap = p.getString("npc_relations_csv", "")
            .split(",")
            .filter { it.contains("=") }
            .associate { pair ->
                val idx = pair.indexOf("=")
                pair.substring(0, idx) to (pair.substring(idx + 1).toIntOrNull() ?: 0)
            }
        val endingStr = p.getString("story_ending", "").ifBlank { null }
        storySystem.restoreState(
            chapterName = p.getString("story_chapter", "CHAPTER_1_WARISAN"),
            nodeId = p.getString("story_node_id", "ch1_wijaya_1"),
            ending = endingStr,
            relations = relationsMap,
            choicesMade = p.getInteger("story_choices_made", 0)
        )

        val questMap = p.getString("quests_csv", "")
            .split(";")
            .filter { it.contains("=") }
            .associate { pair ->
                val idx = pair.indexOf("=")
                pair.substring(0, idx) to pair.substring(idx + 1)
            }
        questSystem.importStatuses(questMap)

        // Save lama (sebelum fitur buka/tutup) dianggap bengkel sedang buka
        // supaya permainan lama tidak tiba-tiba berhenti dapat pelanggan.
        // Save lama sebelum dialog pembuka: anggap dialog sudah selesai
        // bila permainan sudah berjalan (hari > 1 atau sudah ada servis),
        // supaya pemain lama tidak dipaksa mengulang intro.
        val introDoneDefault = savedDay > 1 || p.getInteger("completed_jobs", 0) > 0
        serviceSystem.restoreExtras(
            open = p.getBoolean("workshop_open", true),
            inventoryData = p.getString("inventory_data", ""),
            lastPromo = p.getInteger("last_promo_day", 0),
            promoUntil = p.getInteger("promo_until_day", 0),
            introDoneSaved = p.getBoolean("intro_done", introDoneDefault),
            introIndexSaved = p.getInteger("intro_index", 0),
            playerNameSaved = p.getString("player_name", "Raka"),
            // Save lama tanpa kunci nama: pemain lama tidak dipaksa isi nama.
            nameChosenSaved = if (p.contains("name_chosen")) p.getBoolean("name_chosen", false)
                              else introDoneDefault
        )

        return true
    }
}


/** Preferences sederhana di memori untuk tes logika tanpa aplikasi LibGDX. */
private object MemoryPreferences : Preferences {
    private val map = mutableMapOf<String, Any>()
    override fun putBoolean(key: String, value: Boolean): Preferences { map[key] = value; return this }
    override fun putInteger(key: String, value: Int): Preferences { map[key] = value; return this }
    override fun putLong(key: String, value: Long): Preferences { map[key] = value; return this }
    override fun putFloat(key: String, value: Float): Preferences { map[key] = value; return this }
    override fun putString(key: String, value: String): Preferences { map[key] = value; return this }
    override fun put(map: MutableMap<String, *>): Preferences { this.map.putAll(map.filterValues { it != null } as Map<String, Any>); return this }
    override fun getBoolean(key: String): Boolean = getBoolean(key, false)
    override fun getBoolean(key: String, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
    override fun getInteger(key: String): Int = getInteger(key, 0)
    override fun getInteger(key: String, defValue: Int): Int = map[key] as? Int ?: defValue
    override fun getLong(key: String): Long = getLong(key, 0L)
    override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue
    override fun getFloat(key: String): Float = getFloat(key, 0f)
    override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue
    override fun getString(key: String): String = getString(key, "")
    override fun getString(key: String, defValue: String): String = map[key] as? String ?: defValue
    override fun get(): MutableMap<String, *> = map.toMutableMap()
    override fun contains(key: String): Boolean = map.containsKey(key)
    override fun clear() { map.clear() }
    override fun remove(key: String) { map.remove(key) }
    override fun flush() {}
}
