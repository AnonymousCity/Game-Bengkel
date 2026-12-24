package com.bengkel.life.save

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import com.badlogic.gdx.graphics.Color
import com.bengkel.life.progress.WorkshopFacilityUpgrade
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestSystem
import com.bengkel.life.story.StorySystem
import com.bengkel.life.survival.SurvivalSystem
import com.bengkel.life.workshop.CustomerFlow
import com.bengkel.life.workshop.CustomerOrder
import com.bengkel.life.workshop.CustomerPhase
import com.bengkel.life.workshop.DamageSeverity
import com.bengkel.life.workshop.ServiceTaskStatus
import com.bengkel.life.workshop.ServiceType
import com.bengkel.life.workshop.VehicleType
import com.bengkel.life.workshop.WorkshopServiceSystem
import com.bengkel.life.world.MapBounds

/**
 * Posisi pemain tersimpan (x, z, yaw derajat). [sanitized] memvalidasi
 * terhadap [MapBounds]: NaN/infinite atau jauh di luar map -> [SPAWN],
 * sedikit di luar batas -> di-clamp ke dalam map.
 */
data class LoadedPlayerState(
    val x: Float,
    val z: Float,
    val yaw: Float
) {
    companion object {
        /** Spawn awal di halaman bengkel (sama dengan FirstPersonController). */
        val SPAWN = LoadedPlayerState(0f, 6.5f, -90f)

        fun sanitized(x: Float, z: Float, yaw: Float): LoadedPlayerState {
            if (x.isNaN() || x.isInfinite() || z.isNaN() || z.isInfinite()) return SPAWN
            val margin = 5f
            if (x < MapBounds.MIN_X - margin || x > MapBounds.MAX_X + margin ||
                z < MapBounds.MIN_Z - margin || z > MapBounds.MAX_Z + margin
            ) return SPAWN
            val safeYaw = if (yaw.isNaN() || yaw.isInfinite()) SPAWN.yaw
                          else ((yaw + 180f) % 360f + 360f) % 360f - 180f
            return LoadedPlayerState(
                x = x.coerceIn(MapBounds.MIN_X + 0.5f, MapBounds.MAX_X - 0.5f),
                z = z.coerceIn(MapBounds.MIN_Z + 0.5f, MapBounds.MAX_Z - 0.5f),
                yaw = safeYaw
            )
        }
    }
}

/**
 * Simpan/muat permainan (14.1.0, save_version=15).
 *
 * - v15 (14.1.0) menambah survival_makan/minum/darah (0..100). Save
 *   lama tanpa kunci ini mulai penuh 100/100/100; darah tersimpan 0
 *   memulihkan status pingsan agar ditangani pemanggil setelah load.
 * - save_version=12; save lama tanpa versi tetap dimuat (migrasi rupiah
 *   kecil + tahap quest NPC ditangani QuestSystem.importStatuses).
 * - v12 menyatukan saldo: kunci "money" adalah satu-satunya saldo Uang.
 *   Save lama (<= v11) bermigrasi money = cash + savings, tidak ada uang
 *   hilang; kunci lama dihapus saat save v12 ditulis.
 * - v11 menambah workshop_exp + facilities_csv. Save lama tanpa
 *   workshop_exp: level bengkel dipertahankan apa adanya dan EXP awal
 *   dihitung dari completed_jobs (sisa (jobs x 10) terhadap ambang level
 *   saat ini, selalu di bawah ambang) sehingga tidak langsung naik level.
 * - Posisi pemain, antrean pelanggan + order aktif, nextOrderId, dan
 *   uncle_chat_count ikut tersimpan.
 * - Tahan korup: setiap field dibaca defensif (try/catch + clamp);
 *   field korup diabaikan/diganti default, sisanya tetap dimuat.
 *   loadGame hanya false bila tidak ada save sama sekali.
 * - Sebelum overwrite, snapshot inti save sebelumnya ditulis ke
 *   "backup_snapshot"; bila field utama korup parah (day tidak valid),
 *   load memakai snapshot itu untuk field inti.
 */
class SaveLoadSystem(
    private val prefsName: String = "bengkel_life_simulator_save_v1"
) {
    companion object {
        const val CURRENT_SAVE_VERSION = 15
    }

    /**
     * State survival pemain (makan/minum/darah, 14.1.0). Dimiliki di
     * sini supaya setiap jalur save/load yang ada ikut menyimpan dan
     * memulihkannya tanpa mengubah tanda tangan saveGame/loadGame;
     * HUD/gameplay mengaksesnya lewat `serviceSystem.saveLoad.survival`.
     * Game baru: panggil [SurvivalSystem.reset] sebelum save pertama.
     */
    val survival: SurvivalSystem = SurvivalSystem()

    /** Posisi pemain dari load terakhir (SPAWN untuk save lama tanpa posisi). */
    var lastLoadedPlayerPosition: LoadedPlayerState = LoadedPlayerState.SPAWN
        private set

    /** save_version dari load terakhir; 0 untuk save lama sebelum v9. */
    var lastLoadedSaveVersion: Int = 0
        private set

    private fun prefs(): Preferences =
        // Di luar aplikasi LibGDX (mis. tes logika) pakai penyimpanan memori
        if (Gdx.app != null) Gdx.app.getPreferences(prefsName) else MemoryPreferences

    fun hasSavedGame(): Boolean =
        try { prefs().getBoolean("has_save", false) } catch (t: Throwable) { false }

    /** Label save tersimpan untuk konfirmasi GAME BARU, mis. "Asep - Hari 2". */
    fun savedGameLabel(): String? {
        if (!hasSavedGame()) return null
        val p = try { prefs() } catch (t: Throwable) { return null }
        val name = safeString(p, "player_name", "Raka").ifBlank { "Raka" }
        val day = safeInt(p, "day", 1).coerceAtLeast(1)
        return "$name - Hari $day"
    }

    fun saveGame(
        serviceSystem: WorkshopServiceSystem,
        storySystem: StorySystem,
        questSystem: QuestSystem,
        playerX: Float = LoadedPlayerState.SPAWN.x,
        playerZ: Float = LoadedPlayerState.SPAWN.z,
        playerYaw: Float = LoadedPlayerState.SPAWN.yaw
    ): Boolean {
        return try {
            val p = prefs()
            writeBackupSnapshot(p)
            p.putBoolean("has_save", true)
            p.putInteger("save_version", CURRENT_SAVE_VERSION)

            // Waktu & Ekonomi
            p.putInteger("day", serviceSystem.dayCycle.currentDay)
            p.putFloat("hour", serviceSystem.dayCycle.hourOfDay)
            p.putInteger("saved_at_day", serviceSystem.dayCycle.currentDay)
            p.putFloat("saved_at_hour", serviceSystem.dayCycle.hourOfDay)
            p.putInteger("money", serviceSystem.economy.money)
            // Kunci saldo lama dibersihkan agar tidak ada sisa saldo kedua.
            p.remove("cash")
            p.remove("savings")
            p.putInteger("debt", serviceSystem.economy.debt)
            p.putInteger("unpaid_bills", serviceSystem.economy.unpaidBills)
            p.putInteger("parts_stock", serviceSystem.partsStock)
            p.putInteger("completed_jobs", serviceSystem.completedJobsCount)
            p.putInteger("today_revenue", serviceSystem.economy.todayRevenue)
            p.putInteger("today_parts_expense", serviceSystem.economy.todayPartsExpense)
            p.putInteger("total_debt_paid", serviceSystem.totalDebtPaid)

            // Survival pemain (v15): makan/minum/darah 0..100
            p.putFloat("survival_makan", survival.makan)
            p.putFloat("survival_minum", survival.minum)
            p.putFloat("survival_darah", survival.darah)

            // Posisi pemain (tervalidasi terhadap batas map)
            val pos = LoadedPlayerState.sanitized(playerX, playerZ, playerYaw)
            p.putFloat("player_x", pos.x)
            p.putFloat("player_z", pos.z)
            p.putFloat("player_yaw", pos.yaw)

            // Antrean pelanggan + order aktif + id berikutnya
            p.putString("queue_orders_csv",
                serviceSystem.queue.joinToString(";") { encodeOrder(it) })
            p.putString("active_order_csv",
                serviceSystem.activeOrder?.let { encodeOrder(it) } ?: "")
            p.putInteger("next_order_id", serviceSystem.nextOrderId)

            // Progres & Upgrade
            p.putInteger("mechanic_level", serviceSystem.progression.mechanicLevel)
            p.putInteger("mechanic_xp", serviceSystem.progression.mechanicXp)
            p.putInteger("workshop_level", serviceSystem.progression.workshopLevel)
            p.putInteger("workshop_exp", serviceSystem.progression.workshopExp)
            p.putInteger("reputation", serviceSystem.progression.reputation)
            val upgradesCsv = serviceSystem.progression.getOwnedUpgrades().joinToString(",") { it.name }
            p.putString("upgrades_csv", upgradesCsv)
            val facilitiesCsv = serviceSystem.progression.getOwnedFacilities()
                .sortedBy { it.ordinal }.joinToString(",") { it.name }
            p.putString("facilities_csv", facilitiesCsv)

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
            p.putString("workshop_name", serviceSystem.workshopName)
            p.putBoolean("name_chosen", serviceSystem.nameChosen)
            p.putBoolean("workshop_open", serviceSystem.isWorkshopOpen)
            p.putBoolean("intro_done", serviceSystem.introDone)
            p.putInteger("intro_index", serviceSystem.introIndex)
            p.putInteger("uncle_chat_count", serviceSystem.uncleChatCount)
            p.putInteger("last_weekly_rent_day", serviceSystem.economy.lastWeeklyRentDay)
            p.putInteger("last_monthly_rent_day", serviceSystem.economy.lastMonthlyRentDay)
            p.putBoolean("economy_small_rupiah", true)
            p.putString("inventory_data", serviceSystem.inventory.serialize())
            p.putInteger("last_promo_day", serviceSystem.lastPromoDay)
            p.putInteger("promo_until_day", serviceSystem.promoBoostUntilDay)

            // Quest (format v9 termasuk tahap intro/ready)
            val questsCsv = questSystem.exportStatuses().entries.joinToString(";") {
                "${it.key}=${it.value}"
            }
            p.putString("quests_csv", questsCsv)

            p.flush()
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun loadGame(
        serviceSystem: WorkshopServiceSystem,
        storySystem: StorySystem,
        questSystem: QuestSystem
    ): Boolean {
        val p = try { prefs() } catch (t: Throwable) { return false }
        if (!safeBoolean(p, "has_save", false)) return false

        lastLoadedSaveVersion = safeInt(p, "save_version", 0).coerceIn(0, 1000)

        // --- Field inti, dengan fallback backup_snapshot bila korup parah ---
        val backup = parseBackupSnapshot(safeString(p, "backup_snapshot", ""))
        val rawDay = safeInt(p, "day", Int.MIN_VALUE)
        val backupDay = backup["day"]?.toIntOrNull()
        val useBackup = (rawDay !in 1..100_000) && backupDay != null && backupDay in 1..100_000

        fun coreInt(key: String, def: Int): Int =
            if (useBackup) backup[key]?.toIntOrNull() ?: def else safeInt(p, key, def)
        fun coreFloat(key: String, def: Float): Float =
            if (useBackup) backup[key]?.toFloatOrNull() ?: def else safeFloat(p, key, def)
        fun coreString(key: String, def: String): String =
            if (useBackup) backup[key] ?: def else safeString(p, key, def)

        val savedDay = coreInt("day", 1).coerceIn(1, 100_000)
        val rawHour = coreFloat("hour", 8f)
        val savedHour = if (rawHour.isNaN() || rawHour.isInfinite()) 8f
                        else rawHour.coerceIn(0f, 23.99f)
        runCatching { serviceSystem.restoreDayAndTime(savedDay, savedHour) }

        // Migrasi save lama berskala ratusan ribu/jutaan ke rupiah kecil:
        // nilai uang lama dibagi 100 sekali saja (ditandai economy_small_rupiah).
        val smallRupiah = if (useBackup) backup["economy_small_rupiah"] == "true"
                          else safeBoolean(p, "economy_small_rupiah", false)
        fun money(key: String, def: Int): Int {
            val v = coreInt(key, def)
            val converted = if (smallRupiah) v else v / 100
            return converted.coerceIn(0, 10_000_000)
        }
        // Migrasi saldo v12: save baru memakai "money"; save lama
        // menjumlahkan cash + savings (masing-masing sudah dikonversi
        // rupiah kecil oleh money()) sehingga tidak ada uang hilang.
        val hasMoneyKey = if (useBackup) backup.containsKey("money") else safeContains(p, "money")
        val hasLegacyCash = if (useBackup) backup.containsKey("cash") else safeContains(p, "cash")
        val hasLegacySavings = if (useBackup) backup.containsKey("savings") else safeContains(p, "savings")
        val loadedMoney = when {
            hasMoneyKey -> money("money", 3_000)
            hasLegacyCash || hasLegacySavings ->
                (money("cash", 0) + money("savings", 0)).coerceIn(0, 10_000_000)
            else -> 3_000
        }
        runCatching {
            serviceSystem.restoreEconomyAndStock(
                money = loadedMoney,
                debt = money("debt", 15_000),
                unpaidBills = money("unpaid_bills", 0),
                partsStock = safeInt(p, "parts_stock", 10).coerceIn(0, 100_000),
                completedJobs = safeInt(p, "completed_jobs", 0).coerceIn(0, 1_000_000)
            )
            serviceSystem.economy.restoreState(
                serviceSystem.economy.money,
                serviceSystem.economy.debt, serviceSystem.economy.unpaidBills,
                lastWeeklyRentDayVal = safeInt(p, "last_weekly_rent_day", 0).coerceIn(0, 100_000),
                lastMonthlyRentDayVal = safeInt(p, "last_monthly_rent_day", 0).coerceIn(0, 100_000)
            )
            // Counter rekap harian ikut dipulihkan supaya rekap tengah
            // malam tetap benar setelah save/load di hari yang sama
            // (save lama tanpa kunci ini mulai dari 0 seperti sebelumnya).
            serviceSystem.economy.restoreDailyCounters(
                safeInt(p, "today_revenue", 0).coerceIn(0, 100_000_000),
                safeInt(p, "today_parts_expense", 0).coerceIn(0, 100_000_000)
            )
        }

        runCatching {
            val ownedUpgrades = safeString(p, "upgrades_csv", "")
                .split(",")
                .mapNotNull { token -> WorkshopUpgradeType.entries.find { it.name == token.trim() } }
                .toSet()
            val ownedFacilities = safeString(p, "facilities_csv", "")
                .split(",")
                .mapNotNull { token -> WorkshopFacilityUpgrade.entries.find { it.name == token.trim() } }
                .toSet()
            val savedWorkshopLevel = safeInt(p, "workshop_level", 1).coerceIn(1, 20)
            val expThreshold = savedWorkshopLevel * 100
            // Save lama (sebelum v11) belum punya workshop_exp: level
            // dipertahankan, EXP awal = sisa (completed_jobs x 10 EXP)
            // terhadap ambang level saat ini, selalu di bawah ambang
            // sehingga memuat save lama tidak langsung menaikkan level.
            val completedJobsSaved = safeInt(p, "completed_jobs", 0).coerceIn(0, 1_000_000)
            val legacyExp = ((completedJobsSaved.toLong() * 10L) % expThreshold).toInt()
            val savedWorkshopExp = if (safeContains(p, "workshop_exp")) {
                safeInt(p, "workshop_exp", legacyExp).coerceIn(0, expThreshold - 1)
            } else {
                legacyExp
            }
            serviceSystem.progression.restoreState(
                mechanicLevel = safeInt(p, "mechanic_level", 1).coerceIn(1, 20),
                mechanicXp = safeInt(p, "mechanic_xp", 0).coerceIn(0, 1_000_000),
                workshopLevel = savedWorkshopLevel,
                reputation = safeInt(p, "reputation", 12).coerceIn(0, 1000),
                upgrades = ownedUpgrades,
                workshopExp = savedWorkshopExp,
                facilities = ownedFacilities
            )
        }

        runCatching {
            val hiredEntries = safeString(p, "hired_employees_csv", "")
                .split(";")
                .filter { it.isNotBlank() }
                .mapNotNull { entry ->
                    val parts = entry.split(":")
                    val id = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: return@mapNotNull null
                    val skill = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 5)
                    val assigned = parts.getOrNull(2)?.toBooleanStrictOrNull() ?: true
                    Triple(id, skill, assigned)
                }
            serviceSystem.employees.restoreHiredState(hiredEntries)
        }

        runCatching {
            val relationsMap = safeString(p, "npc_relations_csv", "")
                .split(",")
                .filter { it.contains("=") }
                .mapNotNull { pair ->
                    val idx = pair.indexOf("=")
                    val value = pair.substring(idx + 1).toIntOrNull() ?: return@mapNotNull null
                    pair.substring(0, idx).trim() to value.coerceIn(-100, 100)
                }.toMap()
            val endingStr = coreString("story_ending", "").ifBlank { null }
            storySystem.restoreState(
                chapterName = coreString("story_chapter", "CHAPTER_1_WARISAN"),
                nodeId = coreString("story_node_id", "ch1_wijaya_1"),
                ending = endingStr,
                relations = relationsMap,
                choicesMade = safeInt(p, "story_choices_made", 0).coerceIn(0, 1000)
            )
        }

        runCatching {
            val questMap = coreString("quests_csv", "")
                .split(";")
                .filter { it.contains("=") }
                .associate { pair ->
                    val idx = pair.indexOf("=")
                    pair.substring(0, idx).trim() to pair.substring(idx + 1)
                }
            questSystem.importStatuses(questMap)
        }

        // Survival (v15): save lama tanpa kunci mulai penuh 100;
        // nilai korup di-clamp/diganti penuh di restoreState.
        runCatching {
            survival.restoreState(
                makan = if (safeContains(p, "survival_makan")) {
                    safeFloat(p, "survival_makan", SurvivalSystem.MAX_VALUE)
                } else {
                    SurvivalSystem.MAX_VALUE
                },
                minum = if (safeContains(p, "survival_minum")) {
                    safeFloat(p, "survival_minum", SurvivalSystem.MAX_VALUE)
                } else {
                    SurvivalSystem.MAX_VALUE
                },
                darah = if (safeContains(p, "survival_darah")) {
                    safeFloat(p, "survival_darah", SurvivalSystem.MAX_VALUE)
                } else {
                    SurvivalSystem.MAX_VALUE
                }
            )
        }

        // Posisi pemain: save lama tanpa posisi -> spawn.
        lastLoadedPlayerPosition = if (safeContains(p, "player_x") && safeContains(p, "player_z")) {
            LoadedPlayerState.sanitized(
                safeFloat(p, "player_x", LoadedPlayerState.SPAWN.x),
                safeFloat(p, "player_z", LoadedPlayerState.SPAWN.z),
                safeFloat(p, "player_yaw", LoadedPlayerState.SPAWN.yaw)
            )
        } else {
            LoadedPlayerState.SPAWN
        }
        runCatching { serviceSystem.restorePlayerPosition(lastLoadedPlayerPosition) }

        // Antrean + order aktif (save lama: kosong).
        runCatching {
            val active = decodeOrder(safeString(p, "active_order_csv", ""))
            val queued = safeString(p, "queue_orders_csv", "")
                .split(";")
                .mapNotNull { decodeOrder(it) }
                .map { order ->
                    if (order.status != ServiceTaskStatus.WAITING_IN_QUEUE) {
                        order.status = ServiceTaskStatus.WAITING_IN_QUEUE
                        order.progressSeconds = 0f
                    }
                    order
                }
                // Save lama bisa berisi 5/7 kendaraan; overflow
                // dipertahankan dan ditahan aktor sampai petak bebas.
                .take(7 - if (active != null) 1 else 0)
            val maxId = (queued.map { it.id } + listOfNotNull(active?.id)).maxOrNull() ?: 0
            val nextId = maxOf(safeInt(p, "next_order_id", maxId + 1), maxId + 1, 1)
                .coerceAtMost(1_000_000)
            // Fase fisik pelanggan dipulihkan ke titik aman (v10):
            // aktor dibangun ulang dari fase ini, tidak soft-lock.
            active?.let { it.phase = CustomerFlow.restoredPhase(it, isActive = true) }
            queued.forEachIndexed { index, order ->
                // Antrean dipulihkan duduk/parkir di dalam bengkel.
                order.phase = CustomerFlow.restoredPhase(
                    order, isActive = false,
                    queueIndex = if (active != null) index + 1 else index
                )
            }
            serviceSystem.restoreOrders(queued, active, nextId)
        }

        // Save lama (sebelum fitur buka/tutup) dianggap bengkel sedang buka
        // supaya permainan lama tidak tiba-tiba berhenti dapat pelanggan.
        // Save lama sebelum dialog pembuka: anggap dialog sudah selesai
        // bila permainan sudah berjalan (hari > 1 atau sudah ada servis),
        // supaya pemain lama tidak dipaksa mengulang intro.
        runCatching {
            val introDoneDefault = savedDay > 1 || safeInt(p, "completed_jobs", 0) > 0
            serviceSystem.restoreExtras(
                open = safeBoolean(p, "workshop_open", true),
                inventoryData = safeString(p, "inventory_data", ""),
                lastPromo = safeInt(p, "last_promo_day", 0).coerceIn(0, 100_000),
                promoUntil = safeInt(p, "promo_until_day", 0).coerceIn(0, 100_000),
                introDoneSaved = safeBoolean(p, "intro_done", introDoneDefault),
                introIndexSaved = safeInt(p, "intro_index", 0).coerceIn(0, 100),
                playerNameSaved = safeString(p, "player_name", "Raka"),
                // Save lama tanpa kunci nama: pemain lama tidak dipaksa isi nama.
                nameChosenSaved = if (safeContains(p, "name_chosen")) {
                    safeBoolean(p, "name_chosen", false)
                } else {
                    introDoneDefault
                },
                uncleChatCountSaved = safeInt(p, "uncle_chat_count", 0).coerceIn(0, 1_000_000),
                totalDebtPaidSaved = if (safeContains(p, "total_debt_paid")) {
                    safeInt(p, "total_debt_paid", 0).coerceIn(0, 10_000_000)
                } else {
                    null // save lama: diestimasi di restoreExtras dari sisa utang
                },
                // Save lama tanpa nama bengkel: default "Bengkel Life",
                // disanitasi di restoreExtras.
                workshopNameSaved = safeString(p, "workshop_name", "Bengkel Life")
            )
        }

        return true
    }

    // ------------------------------------------------------------------
    // Backup snapshot inti
    // ------------------------------------------------------------------

    /**
     * Salin field inti save yang ada sekarang ke "backup_snapshot" sebelum
     * ditimpa, supaya load punya cadangan bila penulisan baru korup.
     * Format: key=value|key=value (nilai inti tidak mengandung '|').
     * Snapshot lama yang bagus tidak ditimpa data korup (day tidak valid).
     */
    private fun writeBackupSnapshot(p: Preferences) {
        try {
            if (!safeBoolean(p, "has_save", false)) return
            val day = safeInt(p, "day", Int.MIN_VALUE)
            if (day !in 1..100_000) return
            val snapshotMoney = if (safeContains(p, "money")) {
                safeInt(p, "money", 0)
            } else {
                safeInt(p, "cash", 0) + safeInt(p, "savings", 0)
            }
            val snapshot = listOf(
                "day" to day.toString(),
                "hour" to safeFloat(p, "hour", 8f).toString(),
                "money" to snapshotMoney.toString(),
                "debt" to safeInt(p, "debt", 0).toString(),
                "unpaid_bills" to safeInt(p, "unpaid_bills", 0).toString(),
                "economy_small_rupiah" to safeBoolean(p, "economy_small_rupiah", false).toString(),
                "story_chapter" to safeString(p, "story_chapter", ""),
                "story_node_id" to safeString(p, "story_node_id", ""),
                "story_ending" to safeString(p, "story_ending", ""),
                "quests_csv" to safeString(p, "quests_csv", "")
            ).joinToString("|") { "${it.first}=${it.second.replace("|", " ")}" }
            p.putString("backup_snapshot", snapshot)
        } catch (t: Throwable) {
            // Backup gagal tidak boleh menggagalkan save utama.
        }
    }

    private fun parseBackupSnapshot(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split("|").mapNotNull { pair ->
            val idx = pair.indexOf("=")
            if (idx <= 0) null else pair.substring(0, idx).trim() to pair.substring(idx + 1)
        }.toMap()
    }

    // ------------------------------------------------------------------
    // Serialisasi order pelanggan (CSV aman, parse defensif)
    // id,nama,tipe,model,servis,severity,status,progress,patience,r,g,b,a,
    // fase,karyawan (v10; save lama tanpa dua field terakhir tetap terbaca)
    // ------------------------------------------------------------------

    private fun encodeOrder(order: CustomerOrder): String {
        fun clean(s: String): String = s.replace(Regex("[,;=|]"), " ").trim()
        val c = order.paintColor
        return listOf(
            order.id.toString(),
            clean(order.customerName),
            order.vehicleType.name,
            clean(order.vehicleModel),
            order.requestedService.name,
            order.severity.name,
            order.status.name,
            order.progressSeconds.toString(),
            order.patience.toString(),
            c.r.toString(), c.g.toString(), c.b.toString(), c.a.toString(),
            order.phase.name,
            if (order.servicedByEmployee) "1" else "0"
        ).joinToString(",")
    }

    private fun decodeOrder(raw: String): CustomerOrder? {
        if (raw.isBlank()) return null
        return try {
            val f = raw.split(",")
            if (f.size < 9) return null
            val id = f[0].trim().toIntOrNull()?.takeIf { it > 0 } ?: return null
            val vehicleType = VehicleType.entries.find { it.name == f[2].trim() } ?: return null
            val service = ServiceType.entries.find { it.name == f[4].trim() } ?: return null
            val severity = DamageSeverity.entries.find { it.name == f[5].trim() }
                ?: DamageSeverity.SEDANG
            val status = ServiceTaskStatus.entries.find { it.name == f[6].trim() }
                ?: ServiceTaskStatus.WAITING_IN_QUEUE
            fun channel(idx: Int, def: Float): Float {
                val v = f.getOrNull(idx)?.trim()?.toFloatOrNull() ?: return def
                return if (v.isNaN() || v.isInfinite()) def else v.coerceIn(0f, 1f)
            }
            val progress = f[7].trim().toFloatOrNull()
                ?.takeIf { !it.isNaN() && !it.isInfinite() } ?: 0f
            val patience = f[8].trim().toFloatOrNull()
                ?.takeIf { !it.isNaN() && !it.isInfinite() } ?: 100f
            CustomerOrder(
                id = id,
                customerName = f[1].trim().take(32).ifBlank { "Pelanggan" },
                vehicleType = vehicleType,
                vehicleModel = f[3].trim().take(48).ifBlank { vehicleType.displayName },
                requestedService = service,
                severity = severity,
                paintColor = Color(channel(9, 0.82f), channel(10, 0.24f), channel(11, 0.20f), channel(12, 1f)),
                status = status,
                progressSeconds = progress.coerceIn(0f, service.workDurationSec * 3f),
                patience = patience.coerceIn(0f, 100f),
                // Save v13 awal memakai QUEUED_OUTSIDE (antre di luar);
                // kini pelanggan masuk parkir di dalam.
                phase = CustomerPhase.entries.find { it.name == f.getOrNull(13)?.trim() }
                    ?: CustomerPhase.ARRIVING,
                servicedByEmployee = f.getOrNull(14)?.trim() == "1"
            )
        } catch (t: Throwable) {
            null
        }
    }

    // ------------------------------------------------------------------
    // Pembaca field defensif: tipe salah / korup -> nilai default.
    // ------------------------------------------------------------------

    private fun safeInt(p: Preferences, key: String, def: Int): Int =
        try { p.getInteger(key, def) } catch (t: Throwable) { def }

    private fun safeFloat(p: Preferences, key: String, def: Float): Float =
        try { p.getFloat(key, def) } catch (t: Throwable) { def }

    private fun safeString(p: Preferences, key: String, def: String): String =
        try { p.getString(key, def) ?: def } catch (t: Throwable) { def }

    private fun safeBoolean(p: Preferences, key: String, def: Boolean): Boolean =
        try { p.getBoolean(key, def) } catch (t: Throwable) { def }

    private fun safeContains(p: Preferences, key: String): Boolean =
        try { p.contains(key) } catch (t: Throwable) { false }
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
