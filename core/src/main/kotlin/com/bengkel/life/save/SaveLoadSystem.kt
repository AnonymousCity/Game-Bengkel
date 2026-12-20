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
    private fun prefs(): Preferences = Gdx.app.getPreferences(prefsName)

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

        serviceSystem.restoreEconomyAndStock(
            cash = p.getInteger("cash", 650_000),
            savings = p.getInteger("savings", 100_000),
            debt = p.getInteger("debt", 2_500_000),
            unpaidBills = p.getInteger("unpaid_bills", 0),
            partsStock = p.getInteger("parts_stock", 10),
            completedJobs = p.getInteger("completed_jobs", 0)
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

        return true
    }
}
