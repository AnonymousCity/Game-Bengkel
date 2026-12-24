package com.bengkel.life.workshop

import com.badlogic.gdx.graphics.Color
import com.bengkel.life.economy.DayCycleSystem
import com.bengkel.life.economy.EconomySystem
import com.bengkel.life.employee.EmployeeSystem
import com.bengkel.life.employee.MechanicEmployee
import com.bengkel.life.inventory.InventorySystem
import com.bengkel.life.inventory.ShopItem
import com.bengkel.life.ui.fmtRp
import com.bengkel.life.progress.ProgressionSystem
import com.bengkel.life.progress.WorkshopFacilityUpgrade
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestObjectiveType
import com.bengkel.life.quest.QuestSystem
import com.bengkel.life.quest.QuestTalkPhase
import com.bengkel.life.quest.QuestTalkResult
import com.bengkel.life.save.LoadedPlayerState
import com.bengkel.life.save.SaveLoadSystem
import com.bengkel.life.story.StorySystem
import com.bengkel.life.ui.GameSettings
import kotlin.math.roundToInt
import kotlin.random.Random

/** Biaya promosi medsos (rupiah kecil). */
const val PROMO_COST = 250
/** Harga dasar pesan suku cadang via telepon: kecil (5) & besar (12). */
const val SUPPLIER_SMALL_COST = 550
const val SUPPLIER_BIG_COST = 1_300
/** Nominal tombol Bank di HP/panel kelola. */
const val DEBT_STEP = 1_000
/** Nama bengkel bawaan sebelum diganti pemain (v11). */
const val DEFAULT_WORKSHOP_NAME = "Bengkel Life"

class WorkshopServiceSystem(
    val dayCycle: DayCycleSystem = DayCycleSystem(),
    val economy: EconomySystem = EconomySystem(),
    val progression: ProgressionSystem = ProgressionSystem(),
    val employees: EmployeeSystem = EmployeeSystem(),
    val story: StorySystem = StorySystem(),
    val quests: QuestSystem = QuestSystem(),
    val saveLoad: SaveLoadSystem = SaveLoadSystem(),
    initialPartsStock: Int = 10
) {
    var partsStock: Int = initialPartsStock
        private set

    var completedJobsCount: Int = 0
        private set

    /** Id order pelanggan berikutnya; tersimpan di save (v9). */
    var nextOrderId: Int = 1
        private set
    private var spawnTimer: Float = 0f

    /** Total cicilan utang yang pernah dibayar (progres absolut sq_2). */
    var totalDebtPaid: Int = 0
        private set

    /**
     * Posisi pemain terakhir yang diketahui; GameScreen memperbaruinya
     * berkala (mis. tiap detik / saat pause) dan setiap save memakai ini.
     */
    var lastKnownPlayerPosition: LoadedPlayerState = LoadedPlayerState.SPAWN
        private set

    /** Perbarui posisi pemain terakhir (tervalidasi terhadap batas map). */
    fun updateLastKnownPlayerPosition(x: Float, z: Float, yaw: Float) {
        lastKnownPlayerPosition = LoadedPlayerState.sanitized(x, z, yaw)
    }

    /** Pulihkan posisi pemain dari save (dipanggil SaveLoadSystem). */
    fun restorePlayerPosition(state: LoadedPlayerState) {
        lastKnownPlayerPosition = LoadedPlayerState.sanitized(state.x, state.z, state.yaw)
    }

    /** Pulihkan antrean + order aktif + nextOrderId dari save. */
    fun restoreOrders(
        queuedOrders: List<CustomerOrder>,
        restoredActiveOrder: CustomerOrder?,
        restoredNextOrderId: Int
    ) {
        queue.clear()
        queue.addAll(queuedOrders.take(7)) // save lama bisa 5/7: overflow ditahan aktor sampai petak bebas
        // Order aktif tidak boleh berstatus WAITING_IN_QUEUE (save korup/
        // parsial): advanceWorkStep/completeAndCollectPayment/startNext
        // semuanya menolaknya sehingga area servis soft-lock permanen.
        // Anggap sedang dikerjakan; progresnya dipertahankan.
        if (restoredActiveOrder?.status == ServiceTaskStatus.WAITING_IN_QUEUE) {
            restoredActiveOrder.status = ServiceTaskStatus.IN_SERVICE
        }
        activeOrder = restoredActiveOrder
        exitGateOrderId = null
        val maxId = (queue.map { it.id } + listOfNotNull(activeOrder?.id)).maxOrNull() ?: 0
        nextOrderId = maxOf(restoredNextOrderId, maxId + 1, 1)
    }
    /**
     * Kapasitas total kendaraan di dalam bengkel (bay + petak parkir):
     * dasar bay + 3 petak parkir = 4; WORKSHOP_LUAS menambah bay 2 +
     * petak ke-4 = 6. Penuh = pelanggan baru tidak spawn (ditahan),
     * tidak ada antrean kendaraan di luar bengkel (v13 revisi).
     */
    val maxQueueCapacity: Int
        get() = if (progression.hasFacility(WorkshopFacilityUpgrade.WORKSHOP_LUAS)) 6 else 4

    private val maxQueueSize: Int get() = maxQueueCapacity

    val queue = mutableListOf<CustomerOrder>()
    var activeOrder: CustomerOrder? = null
        private set

    /**
     * v13 gerbang keluar: id pelanggan yang sudah bayar tetapi
     * kendaraannya belum benar-benar keluar bengkel. Selama gerbang
     * ini terisi, servis berikutnya tidak boleh dimulai dan pelanggan
     * berikutnya tidak dipanggil masuk (diberitahu dunia 3D lewat
     * [onCustomerVehicleExited] saat aktornya selesai keluar).
     */
    var exitGateOrderId: Int? = null
        private set

    fun onCustomerVehicleExited(orderId: Int) {
        if (exitGateOrderId == orderId) exitGateOrderId = null
    }

    var lastStatusMessage: String = "Bengkel masih TUTUP. Tekan tombol BUKA hijau di kanan untuk mulai menerima pelanggan."
        private set

    /** Bengkel buka/tutup: pelanggan hanya datang saat buka. Awal game tutup. */
    var isWorkshopOpen: Boolean = false
        private set

    /** Nama karakter pemain (diisi saat game baru; default lama "Raka"). */
    var playerName: String = "Raka"
        private set

    /** true bila pemain sudah mengisi nama karakter (atau pemain lama). */
    var nameChosen: Boolean = false
        private set

    /** Nama bengkel pemain (v11, bisa diganti lewat [renameWorkshop]). */
    var workshopName: String = DEFAULT_WORKSHOP_NAME
        private set

    /**
     * Tetapkan nama karakter: 1-16 karakter, huruf/angka/spasi saja.
     * Mengembalikan true bila diterima.
     */
    fun setPlayerName(raw: String): Boolean {
        val clean = raw.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty() || clean.length > 16) return false
        // Hanya huruf ASCII: font game tidak punya glyph huruf beraksen
        // (mis. é) sehingga nama seperti itu akan tampil kosong di HUD.
        if (!clean.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == ' ' }) return false
        playerName = clean
        nameChosen = true
        lastStatusMessage = "Selamat datang, $clean! Paman Darma menunggumu di trotoar barat bengkel."
        saveCurrentProgress()
        return true
    }

    /**
     * Ganti nama bengkel: 1-24 karakter, huruf/angka/spasi/&'-. saja dan
     * harus mengandung huruf/angka. Mengembalikan true bila diterima;
     * alasan penolakan/sukses ada di [lastStatusMessage], progres disimpan.
     */
    fun renameWorkshop(newName: String): Boolean {
        val clean = newName.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) {
            lastStatusMessage = "Nama bengkel tidak boleh kosong."
            return false
        }
        if (clean.length > 24) {
            lastStatusMessage = "Nama bengkel maksimal 24 karakter (punyamu ${clean.length} karakter)."
            return false
        }
        if (!clean.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' ||
                it == ' ' || it == '&' || it == '\'' || it == '-' || it == '.' } ||
            clean.none { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }) {
            lastStatusMessage = "Nama bengkel hanya boleh huruf, angka, spasi, dan tanda &'-. ya."
            return false
        }
        if (clean == workshopName) {
            lastStatusMessage = "Nama bengkelmu sudah \"$clean\"."
            return false
        }
        workshopName = clean
        lastStatusMessage = "Nama bengkel diganti jadi \"$clean\". Papan nama barunya langsung dipasang!"
        saveCurrentProgress()
        return true
    }

    /** Sanitasi nama bengkel dari save; rusak/kosong -> nama default. */
    private fun sanitizedWorkshopName(raw: String): String {
        val clean = raw
            .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' ||
                it == ' ' || it == '&' || it == '\'' || it == '-' || it == '.' }
            .trim().replace(Regex("\\s+"), " ").take(24).trim()
        return if (clean.any { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }) {
            clean
        } else {
            DEFAULT_WORKSHOP_NAME
        }
    }

    /** Tas pemain (5 slot awal, upgrade di toko). */
    val inventory = InventorySystem()

    /** Hari terakhir promosi medsos dipakai (cooldown 1x per hari). */
    var lastPromoDay: Int = 0
        private set

    /** Promosi medsos aktif sampai hari ini (pelanggan datang lebih cepat). */
    var promoBoostUntilDay: Int = 0
        private set

    private var phoneInviteCooldown: Float = 0f

    val isPromoActive: Boolean get() = dayCycle.currentDay <= promoBoostUntilDay

    // ------------------------------------------------------------------
    // Dialog pembuka dengan Paman Darma (awal permainan)
    // ------------------------------------------------------------------

    /** Baris dialog pembuka: (pembicara, teks), memakai nama karakter pemain. */
    val introLines: List<Pair<String, String>> get() = listOf(
        "Paman Darma" to "$playerName! Akhirnya kamu pulang juga. Sini, duduk dulu. Bengkel ini... bengkel ayahmu, Hendra.",
        playerName to "Iya, Paman. Aku dengar bengkelnya sudah lama tutup sejak Ayah meninggal.",
        "Paman Darma" to "Betul. Ayahmu membangun bisnis bengkel ini dari nol, dan wasiatnya jelas: kamulah yang harus melanjutkannya. Bukan dijual, bukan dibiarkan kosong.",
        "Paman Darma" to "Tapi dengar baik-baik: tanah dan bangunannya masih sewa. Setiap minggu kamu bayar sewa mingguan ${fmtRp(economy.weeklyRentCost)}, jatuh tempo di akhir Hari 7, 14, 21, dan seterusnya.",
        "Paman Darma" to "Lalu ada sewa bulanan ${fmtRp(economy.monthlyRentCost)} di akhir Hari 30, 60, 90, dan seterusnya. Listrik dan gaji karyawan dibayar harian, jadi jangan sampai uang kosong.",
        playerName to "Kalau uangku belum cukup pas jatuh tempo, bagaimana, Paman?",
        "Paman Darma" to "Kekurangannya dicatat sebagai tunggakan, bukan langsung bangkrut. Tapi jangan dibiarkan menumpuk — lunasi lewat aplikasi Bank di HP-mu begitu ada rezeki. Utang lama ayahmu juga masih ${fmtRp(economy.debt)}, cicil pelan-pelan.",
        "Paman Darma" to "Untuk sekarang bengkelnya masih TUTUP, papan TUTUP masih tergantung di depan. Kalau sudah siap, tekan tombol BUKA hijau di kanan, lalu layani pelanggan pertamamu. Paman ada di sekitar sini kalau kamu mau bertanya lagi.",
        playerName to "Siap, Paman. Aku lanjutkan bengkel Ayah. Doakan lancar ya!"
    )

    /** Indeks baris dialog pembuka yang sedang tampil. */
    var introIndex: Int = 0
        private set

    /** true setelah dialog pembuka selesai dibaca sampai akhir. */
    var introDone: Boolean = false
        private set

    /** Berapa kali ngobrol santai dengan Paman; tersimpan di save (v9). */
    var uncleChatCount: Int = 0
        private set

    /** Maju satu baris dialog pembuka; true bila dialog baru saja selesai. */
    fun advanceIntro(): Boolean {
        if (introDone) return false
        if (introIndex < introLines.lastIndex) {
            introIndex += 1
            return false
        }
        introDone = true
        lastStatusMessage = "Paman Darma: \"Nah, sekarang buka bengkelnya. Tekan tombol BUKA hijau di kanan!\""
        saveCurrentProgress()
        return true
    }

    /** Ngobrol lagi dengan Paman setelah dialog pembuka selesai. */
    fun talkToUncle(): String {
        if (!introDone) return "Selesaikan dulu obrolan dengan Paman Darma."
        uncleChatCount += 1
        val nextWeekly = economy.nextWeeklyRentDay(dayCycle.currentDay)
        val nextMonthly = economy.nextMonthlyRentDay(dayCycle.currentDay)
        lastStatusMessage = when (uncleChatCount % 3) {
            1 -> "Paman Darma: \"Ingat, sewa mingguan ${fmtRp(economy.weeklyRentCost)} jatuh tempo akhir Hari $nextWeekly, sewa bulanan ${fmtRp(economy.monthlyRentCost)} akhir Hari $nextMonthly. Siapkan uangnya ya.\""
            2 -> "Paman Darma: \"Pelanggan senang bengkel yang jujur dan cepat. Jangan biarkan antrean menunggu terlalu lama.\""
            else -> "Paman Darma: \"Ayahmu dulu selalu menyapa warga yang lewat. Reputasi itu modal utama bengkel kecil seperti kita.\""
        }
        saveCurrentProgress()
        return lastStatusMessage
    }

    /**
     * Daftar objective untuk panel vertikal satu kolom di HUD:
     * judul diikuti langkah-langkah tersusun ke bawah dengan status centang.
     */
    fun objectiveLines(): List<String> {
        val lines = mutableListOf<String>()
        lines += if (introDone) "[x] Bicara dengan Paman" else "[ ] Bicara dengan Paman"
        lines += if (isWorkshopOpen) "[x] Buka bengkel" else "[ ] Buka bengkel"
        lines += if (completedJobsCount >= 1) "[x] Servis pertama selesai"
                 else "[ ] Servis pertama ($completedJobsCount/1)"
        val nextWeekly = economy.nextWeeklyRentDay(dayCycle.currentDay)
        val nextMonthly = economy.nextMonthlyRentDay(dayCycle.currentDay)
        lines += "[ ] Sewa minggu ${fmtRp(economy.weeklyRentCost)} H$nextWeekly"
        lines += "[ ] Sewa bulan ${fmtRp(economy.monthlyRentCost)} H$nextMonthly"
        if (economy.unpaidBills > 0) {
            lines += "[!] Tunggakan ${fmtRp(economy.unpaidBills)}"
        } else {
            // Quest paling mendesak: siap diserahkan > belum intro > berjalan.
            val active = quests.getActiveQuests().minByOrNull { state ->
                when {
                    state.readyToTurnIn -> 0
                    !state.introTalkDone -> 1
                    else -> 2
                }
            }
            lines += when {
                active == null -> "[x] Semua quest selesai"
                active.readyToTurnIn -> "[!] ${quests.objectiveHint(active, short = true)}"
                else -> "[ ] ${quests.objectiveHint(active, short = true)}"
            }
        }
        return lines
    }

    /** Pesan rekap akhir hari, termasuk pemberitahuan sewa jatuh tempo. */
    fun endOfDayMessage(completedDay: Int, newDay: Int, report: com.bengkel.life.economy.DailyFinancialReport): String {
        val sb = StringBuilder()
        sb.append("Hari $newDay dimulai! Rekap Hari $completedDay: Laba Bersih ${fmtRp(report.netProfit)} | Utang: ${fmtRp(economy.debt)}")
        if (report.weeklyRentCharged > 0) {
            sb.append(" | Sewa mingguan ${fmtRp(report.weeklyRentCharged)} jatuh tempo & dipotong")
        }
        if (report.monthlyRentCharged > 0) {
            sb.append(" | Sewa bulanan ${fmtRp(report.monthlyRentCharged)} jatuh tempo & dipotong")
        }
        if (report.shortfallToBills > 0) {
            sb.append(" | Uang kurang ${fmtRp(report.shortfallToBills)} masuk tunggakan (lunasi di HP > Bank)")
        }
        // Pengingat H-1 jatuh tempo sewa
        val tomorrow = completedDay + 1
        if (tomorrow % 7 == 0) sb.append(" | Besok sewa mingguan ${fmtRp(economy.weeklyRentCost)} jatuh tempo!")
        if (tomorrow % 30 == 0) sb.append(" | Besok sewa bulanan ${fmtRp(economy.monthlyRentCost)} jatuh tempo!")
        return sb.toString()
    }

    /**
     * Pengali harga suku cadang hari ini (ditentukan berita kota):
     * bergeser deterministik per hari antara 0,90 / 1,00 / 1,15.
     */
    val partsPriceMultiplier: Float
        get() = when ((dayCycle.currentDay * 7 + 3) % 5) {
            0 -> 0.90f
            3 -> 1.15f
            else -> 1.0f
        }

    fun priceWithMarket(basePrice: Int): Int = (basePrice * partsPriceMultiplier).toInt()

    private val customerTemplates = listOf(
        Pair("Budi", VehicleType.MOTOR to "Matic 125cc"),
        Pair("Sari", VehicleType.MOBIL to "City Hatchback"),
        Pair("Anton", VehicleType.MOTOR to "Sport 150cc"),
        Pair("Rina", VehicleType.MOBIL to "MPV Keluarga"),
        Pair("Hendra", VehicleType.MOTOR to "Bebek Komuter"),
        Pair("Dewi", VehicleType.MOBIL to "Sedan Compact"),
        Pair("Agus", VehicleType.MOTOR to "Skutik 110cc"),
        Pair("Maya", VehicleType.MOBIL to "SUV Kompak"),
        Pair("Joko", VehicleType.MOTOR to "Trail 150cc"),
        Pair("Fitri", VehicleType.MOTOR to "Matic 150cc"),
        Pair("Bambang", VehicleType.MOBIL to "Pickup Bak Terbuka"),
        Pair("Ratih", VehicleType.MOBIL to "Minivan Keluarga"),
        Pair("Eko", VehicleType.MOTOR to "Bebek 125cc"),
        Pair("Wulan", VehicleType.MOBIL to "Hatchback 1200cc"),
        Pair("Slamet", VehicleType.MOTOR to "Skutik Retro"),
        Pair("Putri", VehicleType.MOBIL to "MPV 7-Seater"),
        Pair("Andi", VehicleType.MOTOR to "Sport 250cc"),
        Pair("Nur", VehicleType.MOTOR to "Matic 110cc"),
        Pair("Wahyu", VehicleType.MOBIL to "Sedan Keluarga"),
        Pair("Tania", VehicleType.MOTOR to "Skutik 125cc")
    )

    private val paintChoices = listOf(
        Color(0.82f, 0.24f, 0.20f, 1f),
        Color(0.18f, 0.58f, 0.34f, 1f),
        Color(0.88f, 0.68f, 0.16f, 1f),
        Color(0.20f, 0.48f, 0.78f, 1f)
    )

    init {
        applyDayLengthSetting()
        // Awal game: TIDAK ada pelanggan & bengkel tutup. Pemain membuka
        // bengkel sendiri lewat tombol BUKA BENGKEL.
        if (saveLoad.hasSavedGame()) {
            val loaded = saveLoad.loadGame(this, story, quests)
            if (loaded) {
                // Save lama (sebelum v9): capaian lama dianggap intro quest
                // sudah terjadi; reward tetap menunggu outro ke NPC.
                syncAbsoluteQuests(
                    legacySaveSync = saveLoad.lastLoadedSaveVersion < SaveLoadSystem.CURRENT_SAVE_VERSION
                )
                lastStatusMessage = "Data simpanan dimuat (${dayCycle.getFormattedClock()} | ${story.currentChapter.title})."
            }
        }
    }

    /** Terapkan preset panjang hari dari GameSettings ke siklus hari. */
    fun applyDayLengthSetting() {
        dayCycle.realSecondsPerGameHour = GameSettings.secondsPerGameHour
    }

    /**
     * Bicara ke NPC quest ("wijaya"/"ratna"/"bara"/"dito"/"paman").
     * Intro membuka objektif; outro menyelesaikan quest + memberi reward
     * sekali + membuka quest berikutnya. Null bila NPC tidak punya quest.
     * Autosave setelah intro/outro.
     */
    fun talkQuestNpc(npcId: String): QuestTalkResult? {
        val result = quests.talkToNpc(
            npcId,
            onCompleted = { completed ->
                grantQuestReward(
                    completed.definition.title,
                    completed.definition.reward.money,
                    completed.definition.reward.xp,
                    completed.definition.reward.reputation
                )
            },
            playerName = playerName
        ) ?: return null
        if (result.phase == QuestTalkPhase.INTRO) {
            // Capaian lama yang tidak bisa diulang (kompresor sudah terbeli,
            // mekanik sudah direkrut, pilihan cerita sudah dibuat, cicilan
            // sudah dibayar, total servis) baru dihitung SETELAH intro,
            // supaya quest tidak macet; penyerahan tetap lewat outro.
            syncAbsoluteQuests()
            val state = quests.getAllQuests().firstOrNull { it.definition.id == result.questId }
            if (state != null) {
                lastStatusMessage = if (state.readyToTurnIn) {
                    "Quest \"${result.title}\" sudah tercapai. Kembali ke ${result.npcName} untuk menyelesaikannya."
                } else {
                    "Quest baru: ${result.title}. ${quests.objectiveHint(state)}"
                }
            }
        } else if (result.phase == QuestTalkPhase.INFO) {
            lastStatusMessage = "${result.npcName}: ${result.lines.firstOrNull().orEmpty()}"
        }
        // OUTRO: lastStatusMessage sudah diisi grantQuestReward.
        if (result.phase != QuestTalkPhase.INFO) saveCurrentProgress()
        return result
    }

    private fun readyQuestIds(): Set<String> =
        quests.getActiveQuests().filter { it.readyToTurnIn }.map { it.definition.id }.toSet()

    /** Tambahkan pengingat kembali ke NPC bila ada quest yang BARU siap diserahkan. */
    private fun appendNewlyReadyHint(before: Set<String>) {
        val newly = quests.getActiveQuests()
            .firstOrNull { it.readyToTurnIn && it.definition.id !in before } ?: return
        lastStatusMessage += " Quest \"${newly.definition.title}\" tercapai — kembali ke ${newly.definition.npcName} di ${newly.definition.npcLocationLabel}."
    }

    fun update(delta: Float) {
        val clamped = delta.coerceAtMost(0.05f)

        dayCycle.update(clamped) { completedDay, newDay ->
            val report = economy.processEndOfDay(
                completedDay = completedDay,
                activeEquipmentCount = progression.getOwnedUpgrades().size,
                totalDailySalaries = employees.getTotalDailySalaries()
            )
            lastStatusMessage = endOfDayMessage(completedDay, newDay, report)
            saveCurrentProgress()
        }

        val iterator = queue.iterator()
        while (iterator.hasNext()) {
            val order = iterator.next()
            if (order.status == ServiceTaskStatus.WAITING_IN_QUEUE) {
                // Duduk di ruang tunggu terasa lebih sabar daripada
                // berdiri mengantre di luar.
                // Manfaat KANTIN / RUANG_TUNGGU_AC: pelanggan yang duduk
                // menunggu jauh lebih sabar (drain kesabaran lebih lambat).
                val drain = when (order.phase) {
                    CustomerPhase.WAITING_SEATED -> when {
                        progression.hasFacility(WorkshopFacilityUpgrade.RUANG_TUNGGU_AC) -> 0.18f
                        progression.hasFacility(WorkshopFacilityUpgrade.KANTIN) -> 0.30f
                        else -> 0.45f
                    }
                    else -> 0.80f
                }
                order.patience = (order.patience - clamped * drain).coerceAtLeast(0f)
                if (order.patience <= 0f) {
                    progression.adjustReputation(-2)
                    lastStatusMessage = "${order.customerName} pergi karena terlalu lama menunggu (-2 Rep)."
                    iterator.remove()
                }
            }
        }

        if (phoneInviteCooldown > 0f) phoneInviteCooldown -= clamped

        if (isWorkshopOpen) {
            spawnTimer += clamped
            var spawnInterval = (16f - (progression.reputation * 0.04f)).coerceIn(9f, 16f)
            if (isPromoActive) spawnInterval *= 0.55f
            // v13: antrean sudah panjang -> pelanggan baru datang jauh
            // lebih jarang. Dulu spawn 6-13 dtk menumpuk 5 kendaraan di
            // dalam bengkel dan FPS jatuh ke 15 di HP pengguna.
            spawnInterval *= when (totalActiveOrders()) {
                0, 1 -> 1f
                2 -> 1.8f
                3 -> 2.6f
                else -> 3.5f
            }
            if (spawnTimer >= spawnInterval) {
                spawnTimer = 0f
                if (totalActiveOrders() < maxQueueSize) {
                    spawnCustomerOrder()
                }
            }
        }

        val current = activeOrder
        if (current != null && current.status == ServiceTaskStatus.IN_SERVICE) {
            // v10: pemain mengerjakan sendiri = progress jalan penuh
            // sambil kontrolnya terkunci (lihat isPlayerLockedByService).
            // Karyawan mengerjakan = progress jalan sendiri, pemain bebas.
            val rate = if (current.servicedByEmployee) {
                (0.55f + employees.getTotalEmployeeWorkSpeed()) *
                    progression.getTotalSpeedMultiplier()
            } else {
                1.0f * progression.getTotalSpeedMultiplier()
            }
            current.progressSeconds += clamped * rate
            if (current.progressSeconds >= current.effectiveDurationSec) {
                current.progressSeconds = current.effectiveDurationSec
                current.status = ServiceTaskStatus.READY_FOR_PICKUP
                CustomerFlow.advanceTo(current, CustomerPhase.TO_CASHIER_PAY)
                lastStatusMessage = "Servis ${current.vehicleModel} (${current.customerName}) selesai! " +
                    "${current.customerName} menuju kasir untuk membayar."
                saveCurrentProgress()
            }
        }
    }

    fun spawnCustomerOrder(): CustomerOrder? {
        if (totalActiveOrders() >= maxQueueSize) return null
        val template = customerTemplates[Random.nextInt(customerTemplates.size)]
        val service = ServiceType.entries[Random.nextInt(ServiceType.entries.size)]
        val severity = DamageSeverity.entries[Random.nextInt(DamageSeverity.entries.size)]
        val paint = paintChoices[Random.nextInt(paintChoices.size)]
        val order = CustomerOrder(
            id = nextOrderId++,
            customerName = template.first,
            vehicleType = template.second.first,
            vehicleModel = template.second.second,
            requestedService = service,
            severity = severity,
            paintColor = paint
        )
        queue.add(order)
        lastStatusMessage = "${order.customerName} datang membawa ${order.vehicleModel} " +
            "(${order.requestedService.displayName}, ${order.severity.label})."
        saveCurrentProgress()
        return order
    }

    fun startServiceForNextCustomer(): Boolean {
        if (activeOrder != null) {
            lastStatusMessage = "Masih ada kendaraan yang sedang diproses di area servis."
            return false
        }
        if (exitGateOrderId != null) {
            lastStatusMessage =
                "Tunggu kendaraan pelanggan sebelumnya keluar bengkel dulu, baru giliran berikutnya masuk."
            return false
        }
        val nextOrder = queue.firstOrNull()
        if (nextOrder == null) {
            lastStatusMessage = "Garasi masih kosong. Tunggu pelanggan datang membawa kendaraannya."
            return false
        }
        if (nextOrder.phase != CustomerPhase.WAITING_SEATED || !nextOrder.vehicleInBay) {
            lastStatusMessage = when (nextOrder.phase) {
                CustomerPhase.WAITING_SEATED ->
                    "${nextOrder.customerName} kendaraannya sedang pindah dari parkir ke bay servis."
                CustomerPhase.ARRIVING, CustomerPhase.EXITING_VEHICLE ->
                    "${nextOrder.customerName} baru tiba, biar turun dari kendaraan dulu."
                CustomerPhase.TO_CASHIER_EXPLAIN, CustomerPhase.AT_CASHIER_EXPLAIN ->
                    "${nextOrder.customerName} sedang menjelaskan servisnya di kasir."
                CustomerPhase.TO_SEAT ->
                    "${nextOrder.customerName} menuju ruang tunggu, tunggu sampai duduk."
                else -> "${nextOrder.customerName} belum siap diservis (${nextOrder.phase.label})."
            }
            return false
        }
        queue.removeAt(0)
        if (partsStock <= 0) {
            queue.add(0, nextOrder)
            lastStatusMessage = "Stok suku cadang habis! Interaksi dengan Rak Suku Cadang untuk restok."
            return false
        }

        partsStock -= 1
        nextOrder.status = ServiceTaskStatus.IN_SERVICE
        nextOrder.progressSeconds = 0f
        nextOrder.servicedByEmployee = employees.getHiredEmployees().isNotEmpty()
        CustomerFlow.advanceTo(nextOrder, CustomerPhase.IN_SERVICE)
        activeOrder = nextOrder
        lastStatusMessage = if (nextOrder.servicedByEmployee) {
            "Karyawan mulai ${nextOrder.requestedService.displayName} pada ${nextOrder.vehicleModel} " +
                "milik ${nextOrder.customerName}. Kamu bebas bergerak."
        } else {
            "Mulai ${nextOrder.requestedService.displayName} [${nextOrder.severity.label}] pada " +
                "${nextOrder.vehicleModel} milik ${nextOrder.customerName}. Fokus bekerja dulu ya."
        }
        saveCurrentProgress()
        return true
    }

    fun advanceWorkStep(stepSeconds: Float = 1.5f): Boolean {
        val current = activeOrder ?: run {
            lastStatusMessage = "Tidak ada kendaraan yang sedang dikerjakan."
            return false
        }
        if (current.status != ServiceTaskStatus.IN_SERVICE) {
            lastStatusMessage = "Kendaraan siap diserahkan ke pelanggan."
            return false
        }
        val boostedStep = stepSeconds * progression.getTotalSpeedMultiplier()
        current.progressSeconds = (current.progressSeconds + boostedStep).coerceAtMost(current.effectiveDurationSec)
        if (current.progressSeconds >= current.effectiveDurationSec) {
            current.status = ServiceTaskStatus.READY_FOR_PICKUP
            CustomerFlow.advanceTo(current, CustomerPhase.TO_CASHIER_PAY)
            lastStatusMessage = "Servis ${current.vehicleModel} selesai! ${current.customerName} menuju kasir untuk membayar."
            saveCurrentProgress()
        } else {
            val pct = (current.progressRatio * 100f).toInt()
            lastStatusMessage = "Mengerjakan ${current.requestedService.displayName} [${current.severity.label}]... ($pct%)"
        }
        return true
    }

    fun completeAndCollectPayment(): Boolean {
        val current = activeOrder ?: return false
        if (current.status != ServiceTaskStatus.READY_FOR_PICKUP) {
            lastStatusMessage = "Servis belum selesai (${(current.progressRatio * 100f).toInt()}%)."
            return false
        }
        if (current.phase != CustomerPhase.AT_CASHIER_PAY) {
            lastStatusMessage = "${current.customerName} belum sampai kasir untuk membayar."
            return false
        }

        val levelBonus = (progression.workshopLevel - 1) * 75
        val basePayout = current.totalPrice + levelBonus
        // Manfaat SHOWROOM_MODIF: pembayaran servis +10%.
        val payout = if (progression.hasFacility(WorkshopFacilityUpgrade.SHOWROOM_MODIF)) {
            (basePayout * 1.10f).roundToInt()
        } else basePayout
        economy.recordServiceIncome(payout)
        completedJobsCount += 1

        // Manfaat KANTIN: bonus +1 reputasi tiap pembayaran.
        val repGain = (if (current.patience >= 50f) 4 else 2) +
            if (progression.hasFacility(WorkshopFacilityUpgrade.KANTIN)) 1 else 0
        progression.adjustReputation(repGain)
        val leveledUp = progression.addXp(35)
        // EXP bengkel (v11): +10 sekali per servis selesai, pemain maupun
        // karyawan. Diberikan di sini saja dan activeOrder langsung
        // dinullkan di bawah, jadi bayar ulang / load tidak bisa dobel.
        val workshopLeveledUp = progression.addWorkshopExp(10)

        CustomerFlow.advanceTo(current, CustomerPhase.TO_VEHICLE)
        // v13: bay belum bebas sampai kendaraannya keluar bengkel.
        exitGateOrderId = current.id
        activeOrder = null
        lastStatusMessage = buildString {
            append("Pembayaran diterima: +${fmtRp(payout)} dari ${current.customerName} ")
            append("(+$repGain Rep, +10 EXP Bengkel). Uang sekarang ${fmtRp(economy.money)}.")
            if (leveledUp) {
                append(" Level Mekanik $playerName naik ke Lv.${progression.mechanicLevel}!")
            }
            if (workshopLeveledUp) {
                append(" Bengkel naik ke Level ${progression.workshopLevel}! ")
                append("Upgrade baru terbuka di aplikasi HP.")
            }
        }

        val readyBefore = readyQuestIds()
        syncAbsoluteQuests()
        appendNewlyReadyHint(readyBefore)
        saveCurrentProgress()
        return true
    }

    /** Jumlah suku cadang yang didapat; manfaat GUDANG_BESAR: +60%, harga sama. */
    private fun restockQuantity(qty: Int): Int =
        if (progression.hasFacility(WorkshopFacilityUpgrade.GUDANG_BESAR)) {
            maxOf(qty + 1, (qty * 1.6f).roundToInt())
        } else qty

    fun restockParts(batchSize: Int = 5, costPerBatch: Int = 600): Boolean {
        val cost = priceWithMarket(costPerBatch)
        if (!economy.spendMoney(cost, isPartsPurchase = true)) {
            lastStatusMessage = "Uang tidak cukup untuk restok suku cadang (butuh ${fmtRp(cost)})."
            return false
        }
        val received = restockQuantity(batchSize)
        partsStock += received
        lastStatusMessage = if (received > batchSize) {
            "Restok +$received suku cadang dari gudang besar (-${fmtRp(cost)})."
        } else {
            "Restok +$received suku cadang (-${fmtRp(cost)})."
        }
        saveCurrentProgress()
        return true
    }

    fun buyEquipmentUpgrade(upgrade: WorkshopUpgradeType): Boolean {
        if (progression.hasUpgrade(upgrade)) {
            lastStatusMessage = "${upgrade.displayName} sudah dimiliki."
            return false
        }
        if (progression.workshopLevel < upgrade.minWorkshopLevel) {
            lastStatusMessage = "Butuh Bengkel Lv.${upgrade.minWorkshopLevel} untuk membeli ${upgrade.displayName}."
            return false
        }
        if (!economy.spendMoney(upgrade.cost)) {
            lastStatusMessage = "Uang tidak cukup untuk membeli ${upgrade.displayName} (${fmtRp(upgrade.cost)})."
            return false
        }
        progression.unlockUpgrade(upgrade)
        lastStatusMessage = "Berhasil membeli ${upgrade.displayName}! Kecepatan servis meningkat."

        if (upgrade == WorkshopUpgradeType.KOMPRESOR_PRO) {
            // Tanpa reward langsung: quest siap diserahkan ke Bu Ratna.
            val readyBefore = readyQuestIds()
            quests.recordProgress(QuestObjectiveType.BUY_COMPRESSOR_UPGRADE, 1)
            syncAbsoluteQuests()
            appendNewlyReadyHint(readyBefore)
        }
        saveCurrentProgress()
        return true
    }

    /**
     * Level bengkel tidak lagi bisa dibeli pakai uang/reputasi (v11):
     * level naik dari EXP servis (+10 EXP per servis selesai). Fungsi
     * lama ini dipertahankan sebagai penolakan informatif untuk UI lama.
     */
    fun upgradeWorkshopLevel(): Boolean {
        lastStatusMessage = "Level bengkel tidak bisa dibeli. Selesaikan servis untuk " +
            "dapat +10 EXP Bengkel (sekarang Lv.${progression.workshopLevel}, " +
            "EXP ${progression.workshopExp}/${progression.expForNextWorkshopLevel}); " +
            "naik level membuka upgrade fasilitas di aplikasi HP."
        return false
    }

    /**
     * Beli upgrade fasilitas bengkel (v11). Syarat: belum dimiliki, level
     * bengkel cukup, fasilitas sebelumnya dalam urutan enum sudah dimiliki
     * (dibangun berurutan), dan uang cukup. Pesan kegagalan/sukses jelas
     * di [lastStatusMessage]; progres langsung disimpan saat berhasil.
     */
    fun buyFacilityUpgrade(facility: WorkshopFacilityUpgrade): Boolean {
        if (progression.hasFacility(facility)) {
            lastStatusMessage = "${facility.displayName} sudah dimiliki bengkelmu."
            return false
        }
        if (progression.workshopLevel < facility.minWorkshopLevel) {
            lastStatusMessage = "Butuh Bengkel Lv.${facility.minWorkshopLevel} untuk membangun " +
                "${facility.displayName}. Level bengkel naik dari EXP servis " +
                "(+10 EXP per servis selesai); sekarang Lv.${progression.workshopLevel}, " +
                "EXP ${progression.workshopExp}/${progression.expForNextWorkshopLevel}."
            return false
        }
        val previous = WorkshopFacilityUpgrade.entries.getOrNull(facility.ordinal - 1)
        if (previous != null && !progression.hasFacility(previous)) {
            lastStatusMessage = "Bangun dulu ${previous.displayName} sebelum " +
                "${facility.displayName}, fasilitas dibangun berurutan."
            return false
        }
        if (!economy.spendMoney(facility.cost)) {
            lastStatusMessage = "Uang tidak cukup untuk membangun ${facility.displayName} " +
                "(butuh ${fmtRp(facility.cost)}, uang sekarang ${fmtRp(economy.money)})."
            return false
        }
        progression.unlockFacility(facility)
        lastStatusMessage = "Berhasil membangun ${facility.displayName} " +
            "(-${fmtRp(facility.cost)})! ${facility.benefitLabel}."
        saveCurrentProgress()
        return true
    }

    fun hireMechanic(employeeId: String): Boolean {
        val maxEmployees = progression.workshopLevel
        val candidate = employees.getAllCandidates().find { it.id == employeeId } ?: return false
        if (candidate.hired) {
            lastStatusMessage = "${candidate.name} sudah bekerja di bengkel."
            return false
        }
        if (employees.getHiredEmployees().size >= maxEmployees) {
            lastStatusMessage = "Slot karyawan penuh ($maxEmployees). Upgrade Level Bengkel untuk menambah slot."
            return false
        }
        val hireFee = candidate.dailySalary
        if (!economy.spendMoney(hireFee)) {
            lastStatusMessage = "Uang tidak cukup untuk uang muka rekrut ${candidate.name} (${fmtRp(hireFee)})."
            return false
        }
        val hired: MechanicEmployee? = employees.hireEmployee(employeeId, maxEmployees)
        if (hired != null) {
            lastStatusMessage = "Berhasil merekrut ${hired.name} (${hired.specialty.displayName})!"
            val readyBefore = readyQuestIds()
            syncAbsoluteQuests()
            appendNewlyReadyHint(readyBefore)
            saveCurrentProgress()
            return true
        }
        return false
    }

    fun trainMechanic(employeeId: String): Boolean {
        val emp = employees.getHiredEmployees().find { it.id == employeeId } ?: return false
        if (emp.skillLevel >= 5) {
            lastStatusMessage = "${emp.name} sudah Skill Lv.5 (maksimum), tidak perlu dilatih lagi."
            return false
        }
        val cost = emp.trainingCost
        if (!economy.spendMoney(cost)) {
            lastStatusMessage = "Uang tidak cukup untuk melatih ${emp.name} (butuh ${fmtRp(cost)})."
            return false
        }
        val trained = employees.trainEmployee(employeeId)
        if (trained != null) {
            lastStatusMessage = "${trained.name} naik ke Skill Lv.${trained.skillLevel}!"
            saveCurrentProgress()
            return true
        }
        return false
    }

    fun chooseStoryDialogue(choiceId: String): String {
        if (story.isFinished) {
            lastStatusMessage = "Cerita utama sudah selesai."
            return lastStatusMessage
        }
        val choicesBefore = story.choicesMade
        val reply = story.applyChoice(choiceId) { _, repDelta, moneyDelta ->
            if (repDelta != 0) progression.adjustReputation(repDelta)
            if (moneyDelta > 0) economy.recordServiceIncome(moneyDelta)
            else if (moneyDelta < 0) economy.spendMoney(-moneyDelta)
        }
        lastStatusMessage = reply.replace("Raka", playerName)
        if (story.choicesMade > choicesBefore) {
            // Progres quest cerita dihitung absolut dari total pilihan;
            // quest mq_3 baru menghitungnya setelah intro ke Bara dan
            // reward-nya menunggu outro (tidak auto-complete).
            val readyBefore = readyQuestIds()
            syncAbsoluteQuests()
            appendNewlyReadyHint(readyBefore)
            saveCurrentProgress()
        }
        return reply
    }

    /**
     * Pilihan cerita hanya lewat NPC pemilik node saat ini (v9):
     * ch1 wijaya, ch2 ratna, ch3 bara, ch4 paman (catatan meja kerja).
     * Ditolak (tanpa mengubah cerita) bila [npcId] tidak cocok.
     */
    fun chooseStoryDialogueFromNpc(npcId: String, choiceId: String): String {
        val expected = story.currentNodeNpcId()
        if (expected == null) {
            lastStatusMessage = "Cerita utama sudah selesai."
            return lastStatusMessage
        }
        if (npcId != expected) {
            val npcLabel = when (expected) {
                "wijaya" -> "Pak Wijaya"
                "ratna" -> "Bu Ratna"
                "bara" -> "Bara"
                "paman" -> "Paman Darma (catatan di meja kerja)"
                else -> expected
            }
            lastStatusMessage = "Pilihan cerita ini hanya bisa dibahas dengan $npcLabel."
            return lastStatusMessage
        }
        return chooseStoryDialogue(choiceId)
    }

    /**
     * Simpan progress. Pesan "berhasil disimpan" HANYA diset bila
     * [notify] true, yaitu saat pemain sendiri mengklik Simpan.
     * Autosave internal (masuk game, menu utama, background, dll)
     * tidak boleh memunculkan pesan itu.
     */
    fun saveCurrentProgress(
        notify: Boolean = false,
        playerX: Float? = null,
        playerZ: Float? = null,
        playerYaw: Float? = null
    ): Boolean {
        if (playerX != null && playerZ != null) {
            updateLastKnownPlayerPosition(
                playerX, playerZ, playerYaw ?: lastKnownPlayerPosition.yaw
            )
        }
        val pos = lastKnownPlayerPosition
        val ok = saveLoad.saveGame(this, story, quests, pos.x, pos.z, pos.yaw)
        if (notify) {
            lastStatusMessage = if (ok) "Progress game berhasil disimpan!" else "Gagal menyimpan progress."
        }
        return ok
    }

    fun restoreDayAndTime(day: Int, hour: Float) {
        dayCycle.restoreState(day, hour)
    }

    fun restoreEconomyAndStock(
        money: Int,
        debt: Int,
        unpaidBills: Int,
        partsStock: Int,
        completedJobs: Int
    ) {
        economy.restoreState(money, debt, unpaidBills)
        this.partsStock = partsStock.coerceAtLeast(0)
        this.completedJobsCount = completedJobs.coerceAtLeast(0)
    }


    /**
     * Sinkronkan quest yang progresnya absolut (total servis, karyawan,
     * pilihan cerita, kompresor, total cicilan). Hanya quest yang intro
     * NPC-nya sudah selesai yang dihitung (kecuali [legacySaveSync] untuk
     * save lama); target tercapai = siap diserahkan ke NPC, bukan reward
     * langsung. Dipanggil setelah aksi terkait dan setelah intro quest.
     */
    private fun syncAbsoluteQuests(legacySaveSync: Boolean = false) {
        // Tidak ada reward langsung dari sinkronisasi: target tercapai
        // hanya membuat quest siap diserahkan ke NPC-nya (outro).
        quests.syncAbsoluteProgress(
            QuestObjectiveType.COMPLETE_SERVICES, completedJobsCount, legacySaveSync
        )
        quests.syncAbsoluteProgress(
            QuestObjectiveType.HIRE_MECHANIC, employees.getHiredEmployees().size, legacySaveSync
        )
        quests.syncAbsoluteProgress(
            QuestObjectiveType.TALK_STORY_CHOICE, story.choicesMade, legacySaveSync
        )
        quests.syncAbsoluteProgress(
            QuestObjectiveType.BUY_COMPRESSOR_UPGRADE,
            if (progression.hasUpgrade(WorkshopUpgradeType.KOMPRESOR_PRO)) 1 else 0,
            legacySaveSync
        )
        quests.syncAbsoluteProgress(
            QuestObjectiveType.PAY_DEBT_AMOUNT, totalDebtPaid, legacySaveSync
        )
    }

    /** Reset total untuk Game Baru (termasuk story, quest, antrian). */
    fun resetNewGame() {
        quests.resetQuests()
        story.reset()
        economy.restoreState(3_000, 15_000, 0)
        progression.restoreState(1, 0, 1, 12, emptySet(), workshopExp = 0, facilities = emptySet())
        employees.restoreHiredState(emptyList())
        dayCycle.restoreState(1, 8f)
        partsStock = 10
        completedJobsCount = 0
        nextOrderId = 1
        spawnTimer = 0f
        queue.clear()
        activeOrder = null
        exitGateOrderId = null
        isWorkshopOpen = false
        inventory.reset()
        lastPromoDay = 0
        promoBoostUntilDay = 0
        phoneInviteCooldown = 0f
        introIndex = 0
        introDone = false
        playerName = "Raka"
        nameChosen = false
        workshopName = DEFAULT_WORKSHOP_NAME
        uncleChatCount = 0
        totalDebtPaid = 0
        lastKnownPlayerPosition = LoadedPlayerState.SPAWN
        applyDayLengthSetting()
        lastStatusMessage = "Paman Darma menunggumu di trotoar barat bengkel. Bengkel masih TUTUP."
        val spawn = LoadedPlayerState.SPAWN
        saveLoad.saveGame(this, story, quests, spawn.x, spawn.z, spawn.yaw)
    }

    private fun grantQuestReward(title: String, money: Int, xp: Int, rep: Int) {
        economy.recordServiceIncome(money)
        progression.addXp(xp)
        progression.adjustReputation(rep)
        lastStatusMessage = "Quest Selesai: $title (+${fmtRp(money)}, +$xp XP, +$rep Rep)!"
    }


    // ------------------------------------------------------------------
    // Buka / tutup bengkel
    // ------------------------------------------------------------------

    fun setWorkshopOpen(open: Boolean) {
        if (isWorkshopOpen == open) return
        isWorkshopOpen = open
        if (open) {
            // pelanggan pertama datang tidak lama setelah buka
            spawnTimer = 9f
            lastStatusMessage = "Bengkel DIBUKA! Pelanggan akan mulai berdatangan."
        } else {
            // v13 revisi: semua pelanggan sudah di dalam (bay/parkir),
            // jadi tutup bengkel hanya menghentikan pelanggan baru;
            // yang sudah masuk tetap dilayani sampai selesai.
            lastStatusMessage =
                "Bengkel DITUTUP. Tidak ada pelanggan baru; yang sudah di dalam tetap dilayani sampai selesai."
        }
        saveCurrentProgress()
    }

    // ------------------------------------------------------------------
    // Toko & inventory
    // ------------------------------------------------------------------

    /** Harga barang di toko hari ini (mengikuti harga pasar dari berita). */
    fun shopPrice(item: ShopItem): Int = priceWithMarket(item.buyPrice)

    fun buyShopItem(item: ShopItem): Boolean {
        if (inventory.isFull) {
            lastStatusMessage = "Tas penuh (${inventory.capacity} slot)! Upgrade tas di toko atau pakai/jual barang dulu."
            return false
        }
        val price = shopPrice(item)
        if (!economy.spendMoney(price, isPartsPurchase = true)) {
            lastStatusMessage = "Uang tidak cukup untuk membeli ${item.displayName} (${fmtRp(price)})."
            return false
        }
        inventory.add(item)
        lastStatusMessage = "Membeli ${item.displayName} (-${fmtRp(price)}). Tas: ${inventory.usedSlots}/${inventory.capacity} slot."
        saveCurrentProgress()
        return true
    }

    fun upgradeInventory(): Boolean {
        val cost = inventory.nextUpgradeCost
        val nextCap = inventory.nextCapacity
        if (cost == null || nextCap == null) {
            lastStatusMessage = "Tas sudah kapasitas maksimum (${inventory.capacity} slot)."
            return false
        }
        if (!economy.spendMoney(cost)) {
            lastStatusMessage = "Uang tidak cukup untuk upgrade tas ke $nextCap slot (butuh ${fmtRp(cost)})."
            return false
        }
        inventory.upgrade()
        lastStatusMessage = "Tas di-upgrade! Sekarang ${inventory.capacity} slot (-${fmtRp(cost)})."
        saveCurrentProgress()
        return true
    }

    /** Pakai barang dari tas: berubah jadi stok suku cadang bengkel. */
    fun useInventoryItem(index: Int): Boolean {
        val item = inventory.itemAt(index) ?: run {
            lastStatusMessage = "Slot tas kosong."
            return false
        }
        inventory.takeAt(index)
        partsStock += item.partsValue
        lastStatusMessage = "${item.displayName} dipakai di bengkel: stok suku cadang +${item.partsValue} (total $partsStock)."
        saveCurrentProgress()
        return true
    }

    /** Jual barang dari tas kembali ke toko (60% harga beli). */
    fun sellInventoryItem(index: Int): Boolean {
        val item = inventory.itemAt(index) ?: run {
            lastStatusMessage = "Slot tas kosong."
            return false
        }
        inventory.takeAt(index)
        economy.recordServiceIncome(item.sellPrice)
        lastStatusMessage = "${item.displayName} dijual (+${fmtRp(item.sellPrice)})."
        saveCurrentProgress()
        return true
    }

    // ------------------------------------------------------------------
    // HP: berita, medsos, telepon
    // ------------------------------------------------------------------

    /** Berita kota hari ini: info harga & kejadian yang berguna buat pemain. */
    fun newsItems(): List<Pair<String, String>> {
        val day = dayCycle.currentDay
        val priceNews = when {
            partsPriceMultiplier < 1f -> "Harga Suku Cadang Turun!" to
                "Distributor lagi promo: harga suku cadang & barang toko turun 10% hari ini. Waktu yang pas buat restok dan belanja di Toko Bangunan Maju Jaya."
            partsPriceMultiplier > 1f -> "Harga Suku Cadang Naik" to
                "Pasokan dari kota sebelah tersendat, harga suku cadang naik 15% hari ini. Tahan belanja besar kalau stok masih aman."
            else -> "Harga Suku Cadang Stabil" to
                "Harga suku cadang di toko-toko kota terpantau normal hari ini."
        }
        val cityNews = listOf(
            "Jalan Raya Makin Ramai" to "Arus kendaraan di depan bengkel meningkat. Bengkel yang buka dan promosi di medsos bakal kebanjiran pelanggan.",
            "Bara Motor Pasang Promo" to "Bengkel pesaing di ujung jalan memasang banner promo. Jaga reputasi dan jangan biarkan antrean terlalu lama menunggu.",
            "Warga Minta Bengkel Buka Pagi" to "Banyak warga berangkat kerja pagi-pagi. Bengkel yang sudah buka sejak pagi lebih cepat dapat pelanggan.",
            "Komunitas Motor Kopdar" to "Komunitas motor kota akan kopdar akhir pekan ini. Siapkan stok oli, busi, dan rantai!",
            "Toko Bangunan Maju Jaya Buka Interior Baru" to "Sekarang pembeli bisa masuk dan belanja langsung di dalam toko, dilayani kasir. Ada juga upgrade tas buat mekanik."
        )[(day - 1) % 5]
        val bengkelNews = when {
            progression.reputation >= 60 -> "Bengkel $playerName Jadi Omongan Warga" to
                "Reputasi bengkelmu (${progression.reputation}) bikin warga merekomendasikannya ke tetangga. Pertahankan!"
            economy.debt > 0 -> "Utang Warisan Masih Menanti" to
                "Sisa utang warisan ayah ${fmtRp(economy.debt)}. Cicil lewat aplikasi Bank di HP supaya bunga hariannya tidak membengkak."
            else -> "Bengkel Warisan Bebas Utang" to "Kabar baik: bengkel warisan ayah sudah lunas. Fokus kembangkan bengkelnya!"
        }
        return listOf(priceNews, cityNews, bengkelNews)
    }

    /** Feed medsos warga; isinya berubah mengikuti hari & reputasi. */
    fun socialFeed(): List<Pair<String, String>> {
        val day = dayCycle.currentDay
        val pool = listOf(
            "@sari_warga" to "Motor mogok di jalan raya, untung ada bengkel dekat sini. Mekaniknya ramah!",
            "@budi_otomotif" to "Tips: ganti oli tiap 2.000 km biar mesin awet. Jangan nunggu bunyi kasar.",
            "@dewi_mama" to "Antre di bengkel sambil lihat motor lalu lalang, anakku senang banget.",
            "@hendra_rider" to "Bara Motor atau bengkel $playerName? Yang penting jujur dan cepat sih.",
            "@rina_kota" to "Toko Bangunan Maju Jaya sekarang bisa dimasuki, kasirnya ramah. Belanja jadi enak.",
            "@anton_gas" to "Baru ganti kampas rem, pengereman langsung pakem lagi. Mantap!",
            "@warga_kota" to "Gapura Kota Aether City makin bagus. Kota kita makin hidup ya."
        )
        val feed = (0 until 3).map { pool[(day + it * 2) % pool.size] }.toMutableList()
        if (isPromoActive) {
            feed.add(0, "@bengkel_${playerName.lowercase().replace(" ", "_")} (kamu)" to "PROMO HARI INI! Servis cepat & jujur di Bengkel $playerName. Mampir ya, lagi buka!")
        }
        return feed
    }

    /** Promosi bengkel di medsos: biaya, cooldown harian, efek nyata. */
    fun promoteOnSocialMedia(): Boolean {
        val cost = PROMO_COST
        if (lastPromoDay == dayCycle.currentDay) {
            lastStatusMessage = "Sudah promosi hari ini. Coba lagi besok supaya tidak dianggap spam."
            return false
        }
        if (!economy.spendMoney(cost)) {
            lastStatusMessage = "Uang tidak cukup untuk promosi medsos (butuh ${fmtRp(cost)})."
            return false
        }
        lastPromoDay = dayCycle.currentDay
        promoBoostUntilDay = dayCycle.currentDay + 1
        progression.adjustReputation(2)
        lastStatusMessage = "Promosi medsos tayang (-${fmtRp(cost)}, +2 Rep)! Pelanggan datang lebih cepat sampai besok."
        saveCurrentProgress()
        return true
    }

    /** Telepon supplier: pesan suku cadang diantar ke bengkel. */
    fun orderPartsByPhone(bigOrder: Boolean): Boolean {
        val baseQty = if (bigOrder) 12 else 5
        // Manfaat GUDANG_BESAR berlaku juga untuk pesanan telepon.
        val qty = restockQuantity(baseQty)
        val baseCost = if (bigOrder) SUPPLIER_BIG_COST else SUPPLIER_SMALL_COST
        val cost = priceWithMarket(baseCost)
        if (!economy.spendMoney(cost, isPartsPurchase = true)) {
            lastStatusMessage = "Uang tidak cukup untuk pesan $qty suku cadang via telepon (${fmtRp(cost)})."
            return false
        }
        partsStock += qty
        lastStatusMessage = "Supplier mengantar $qty suku cadang ke bengkel (-${fmtRp(cost)}). Stok sekarang $partsStock."
        saveCurrentProgress()
        return true
    }

    /** Telepon pelanggan langganan: undang datang (bengkel harus buka). */
    fun inviteCustomerByPhone(): Boolean {
        if (!isWorkshopOpen) {
            lastStatusMessage = "Bengkel masih tutup. Buka dulu sebelum mengundang pelanggan."
            return false
        }
        if (phoneInviteCooldown > 0f) {
            lastStatusMessage = "Baru saja menelepon pelanggan. Tunggu sebentar lagi."
            return false
        }
        if (totalActiveOrders() >= maxQueueSize) {
            lastStatusMessage = "Area parkir bengkel penuh, jangan undang pelanggan dulu."
            return false
        }
        phoneInviteCooldown = 45f
        val order = spawnCustomerOrder()
        if (order != null) {
            lastStatusMessage = "${order.customerName} meluncur ke bengkel setelah ditelepon (${order.requestedService.displayName})."
        }
        return order != null
    }

    /** Pulihkan state tambahan (buka/tutup, tas, promosi) dari save. */
    fun restoreExtras(
        open: Boolean, inventoryData: String?, lastPromo: Int, promoUntil: Int,
        introDoneSaved: Boolean = true, introIndexSaved: Int = 0,
        playerNameSaved: String = "Raka", nameChosenSaved: Boolean = true,
        uncleChatCountSaved: Int = 0, totalDebtPaidSaved: Int? = null,
        workshopNameSaved: String = DEFAULT_WORKSHOP_NAME
    ) {
        isWorkshopOpen = open
        inventory.restore(inventoryData)
        lastPromoDay = lastPromo
        promoBoostUntilDay = promoUntil
        introDone = introDoneSaved
        introIndex = introIndexSaved.coerceIn(0, introLines.lastIndex)
        playerName = playerNameSaved
            .filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == ' ' }
            .trim().replace(Regex("\\s+"), " ").take(16).trim()
            .ifBlank { "Raka" }
        nameChosen = nameChosenSaved
        workshopName = sanitizedWorkshopName(workshopNameSaved)
        uncleChatCount = uncleChatCountSaved.coerceAtLeast(0)
        // Save lama tanpa total_debt_paid: estimasi dari utang awal
        // Rp15.000 dikurangi sisa utang (bunga bisa membuat estimasi
        // sedikit lebih kecil dari cicilan sebenarnya, tidak pernah
        // mengarang progres berlebih secara berarti).
        totalDebtPaid = (totalDebtPaidSaved ?: (15_000 - economy.debt).coerceAtLeast(0))
            .coerceAtLeast(0)
    }



    fun payDebtInstallment(amount: Int = 1_000): Boolean {
        val paid = economy.payDebt(amount)
        return if (paid > 0) {
            totalDebtPaid += paid
            lastStatusMessage = "Cicilan utang dibayar ${fmtRp(paid)} (Sisa utang: ${fmtRp(economy.debt)})."
            // Tanpa reward langsung: quest siap diserahkan ke Pak Wijaya.
            val readyBefore = readyQuestIds()
            quests.recordProgress(QuestObjectiveType.PAY_DEBT_AMOUNT, paid)
            appendNewlyReadyHint(readyBefore)
            saveCurrentProgress()
            true
        } else {
            lastStatusMessage = if (economy.debt <= 0) "Seluruh utang warisan sudah lunas!" else "Uang tidak cukup untuk membayar utang."
            false
        }
    }

    fun payOverdueBills(): Boolean {
        val paid = economy.payUnpaidBills()
        return if (paid > 0) {
            lastStatusMessage = "Tunggakan listrik/sewa dibayar ${fmtRp(paid)} (Sisa tunggakan: ${fmtRp(economy.unpaidBills)})."
            saveCurrentProgress()
            true
        } else {
            lastStatusMessage = "Tidak ada tunggakan atau uang belum mencukupi."
            false
        }
    }

    fun restUntilNextMorning() {
        val hoursToMorning = if (dayCycle.hourOfDay < 8f) {
            8f - dayCycle.hourOfDay
        } else {
            (24f - dayCycle.hourOfDay) + 8f
        }
        dayCycle.advanceHours(hoursToMorning) { completedDay, newDay ->
            val report = economy.processEndOfDay(
                completedDay = completedDay,
                activeEquipmentCount = progression.getOwnedUpgrades().size,
                totalDailySalaries = employees.getTotalDailySalaries()
            )
            lastStatusMessage = "Istirahat selesai. " + endOfDayMessage(completedDay, newDay, report)
        }
        saveCurrentProgress()
    }

    /**
     * true selama pemain sendiri mengerjakan servis: joystick, kamera,
     * dan tombol lain dikunci sampai servis selesai (v10). Servis oleh
     * karyawan tidak mengunci pemain.
     */
    val isPlayerLockedByService: Boolean
        get() = activeOrder?.let {
            it.status == ServiceTaskStatus.IN_SERVICE && !it.servicedByEmployee
        } ?: false

    /** Order terdepan yang kendaraannya di area servis (aktif atau antrean pertama). */
    val frontOrder: CustomerOrder?
        get() = activeOrder ?: queue.firstOrNull()

    fun totalActiveOrders(): Int = queue.size + if (activeOrder != null) 1 else 0
}
