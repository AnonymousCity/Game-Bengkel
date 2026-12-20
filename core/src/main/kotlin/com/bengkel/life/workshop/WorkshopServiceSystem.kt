package com.bengkel.life.workshop

import com.badlogic.gdx.graphics.Color
import com.bengkel.life.economy.DayCycleSystem
import com.bengkel.life.economy.EconomySystem
import com.bengkel.life.employee.EmployeeSystem
import com.bengkel.life.employee.MechanicEmployee
import com.bengkel.life.progress.ProgressionSystem
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestObjectiveType
import com.bengkel.life.quest.QuestSystem
import com.bengkel.life.save.SaveLoadSystem
import com.bengkel.life.story.StorySystem
import kotlin.random.Random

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

    private var nextOrderId: Int = 1
    private var spawnTimer: Float = 0f
    private val maxQueueSize: Int = 5

    val queue = mutableListOf<CustomerOrder>()
    var activeOrder: CustomerOrder? = null
        private set

    var lastStatusMessage: String = "Bengkel siap. Arahkan pandangan ke kendaraan servis atau buka panel Kelola."
        private set

    private val customerTemplates = listOf(
        Pair("Budi", VehicleType.MOTOR to "Matic 125cc"),
        Pair("Sari", VehicleType.MOBIL to "City Hatchback"),
        Pair("Anton", VehicleType.MOTOR to "Sport 150cc"),
        Pair("Rina", VehicleType.MOBIL to "MPV Keluarga"),
        Pair("Hendra", VehicleType.MOTOR to "Bebek Komuter"),
        Pair("Dewi", VehicleType.MOBIL to "Sedan Compact")
    )

    private val paintChoices = listOf(
        Color(0.82f, 0.24f, 0.20f, 1f),
        Color(0.18f, 0.58f, 0.34f, 1f),
        Color(0.88f, 0.68f, 0.16f, 1f),
        Color(0.20f, 0.48f, 0.78f, 1f)
    )

    init {
        spawnCustomerOrder()
        spawnCustomerOrder()
        if (saveLoad.hasSavedGame()) {
            saveLoad.loadGame(this, story, quests)
            syncAbsoluteQuests()
            lastStatusMessage = "Data simpanan dimuat (${dayCycle.getFormattedClock()} | ${story.currentChapter.title})."
        }
    }

    fun update(delta: Float) {
        val clamped = delta.coerceAtMost(0.05f)

        dayCycle.update(clamped) { completedDay, newDay ->
            val report = economy.processEndOfDay(
                completedDay = completedDay,
                activeEquipmentCount = progression.getOwnedUpgrades().size,
                totalDailySalaries = employees.getTotalDailySalaries()
            )
            lastStatusMessage =
                "Hari $newDay dimulai! Rekap Hari $completedDay: Laba Bersih Rp${report.netProfit} | Utang: Rp${economy.debt}"
        }

        val iterator = queue.iterator()
        while (iterator.hasNext()) {
            val order = iterator.next()
            if (order.status == ServiceTaskStatus.WAITING_IN_QUEUE) {
                order.patience = (order.patience - clamped * 1.2f).coerceAtLeast(0f)
                if (order.patience <= 0f) {
                    progression.adjustReputation(-2)
                    lastStatusMessage = "${order.customerName} pergi karena terlalu lama menunggu (-2 Rep)."
                    iterator.remove()
                }
            }
        }

        spawnTimer += clamped
        val spawnInterval = (13f - (progression.reputation * 0.04f)).coerceIn(6f, 13f)
        if (spawnTimer >= spawnInterval) {
            spawnTimer = 0f
            if (totalActiveOrders() < maxQueueSize) {
                spawnCustomerOrder()
            }
        }

        val current = activeOrder
        if (current != null && current.status == ServiceTaskStatus.IN_SERVICE) {
            val employeeBoost = employees.getTotalEmployeeWorkSpeed()
            val passiveRate = (0.35f + employeeBoost) * progression.getTotalSpeedMultiplier()
            current.progressSeconds += clamped * passiveRate
            if (current.progressSeconds >= current.effectiveDurationSec) {
                current.progressSeconds = current.effectiveDurationSec
                current.status = ServiceTaskStatus.READY_FOR_PICKUP
                lastStatusMessage = "${current.vehicleModel} (${current.customerName}) selesai diservis! Serahkan & terima pembayaran."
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
        lastStatusMessage = "Pelanggan baru: ${order.customerName} (${order.vehicleModel} - ${order.requestedService.displayName}, ${order.severity.label})."
        return order
    }

    fun startServiceForNextCustomer(): Boolean {
        if (activeOrder != null) {
            lastStatusMessage = "Masih ada kendaraan yang sedang diproses di area servis."
            return false
        }
        val nextOrder = queue.removeFirstOrNull()
        if (nextOrder == null) {
            lastStatusMessage = "Tidak ada pelanggan dalam antrean saat ini."
            return false
        }
        if (partsStock <= 0) {
            queue.add(0, nextOrder)
            lastStatusMessage = "Stok suku cadang habis! Interaksi dengan Rak Suku Cadang untuk restok."
            return false
        }

        partsStock -= 1
        nextOrder.status = ServiceTaskStatus.IN_SERVICE
        nextOrder.progressSeconds = 0f
        activeOrder = nextOrder
        lastStatusMessage = "Mulai ${nextOrder.requestedService.displayName} [${nextOrder.severity.label}] pada ${nextOrder.vehicleModel} milik ${nextOrder.customerName}."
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
            lastStatusMessage = "Servis ${current.vehicleModel} selesai! Tekan interaksi lagi untuk menyelesaikan pembayaran."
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

        val levelBonus = (progression.workshopLevel - 1) * 15_000
        val payout = current.totalPrice + levelBonus
        economy.recordServiceIncome(payout)
        completedJobsCount += 1

        val repGain = if (current.patience >= 50f) 4 else 2
        progression.adjustReputation(repGain)
        val leveledUp = progression.addXp(35)

        activeOrder = null
        lastStatusMessage = if (leveledUp) {
            "Pembayaran +Rp$payout! Level Mekanik Raka naik ke Lv.${progression.mechanicLevel}!"
        } else {
            "Pembayaran diterima: +Rp$payout dari ${current.customerName} (+$repGain Rep)."
        }

        syncAbsoluteQuests()
        return true
    }

    fun restockParts(batchSize: Int = 5, costPerBatch: Int = 120_000): Boolean {
        if (!economy.spendCash(costPerBatch, isPartsPurchase = true)) {
            lastStatusMessage = "Kas tidak cukup untuk restok suku cadang (butuh Rp$costPerBatch)."
            return false
        }
        partsStock += batchSize
        lastStatusMessage = "Restok +$batchSize suku cadang (-Rp$costPerBatch)."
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
        if (!economy.spendCash(upgrade.cost)) {
            lastStatusMessage = "Kas tidak cukup untuk membeli ${upgrade.displayName} (Rp${upgrade.cost})."
            return false
        }
        progression.unlockUpgrade(upgrade)
        lastStatusMessage = "Berhasil membeli ${upgrade.displayName}! Kecepatan servis meningkat."

        if (upgrade == WorkshopUpgradeType.KOMPRESOR_PRO) {
            quests.recordProgress(QuestObjectiveType.BUY_COMPRESSOR_UPGRADE, 1) { completed ->
                grantQuestReward(completed.definition.title, completed.definition.reward.money, completed.definition.reward.xp, completed.definition.reward.reputation)
            }
            syncAbsoluteQuests()
        }
        return true
    }

    fun upgradeWorkshopLevel(): Boolean {
        val cost = progression.workshopUpgradeCost
        val minRep = progression.workshopLevel * 15
        if (progression.reputation < minRep) {
            lastStatusMessage = "Reputasi minimal $minRep diperlukan untuk upgrade bengkel."
            return false
        }
        if (!economy.spendCash(cost)) {
            lastStatusMessage = "Kas tidak cukup untuk upgrade bengkel (butuh Rp$cost)."
            return false
        }
        progression.upgradeWorkshopBuilding()
        lastStatusMessage = "Bengkel naik ke Level ${progression.workshopLevel}! Kapasitas karyawan & tarif servis meningkat."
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
        if (!economy.spendCash(hireFee)) {
            lastStatusMessage = "Kas tidak cukup untuk uang muka rekrut ${candidate.name} (Rp$hireFee)."
            return false
        }
        val hired: MechanicEmployee? = employees.hireEmployee(employeeId, maxEmployees)
        if (hired != null) {
            lastStatusMessage = "Berhasil merekrut ${hired.name} (${hired.specialty.displayName})!"
            syncAbsoluteQuests()
            return true
        }
        return false
    }

    fun trainMechanic(employeeId: String): Boolean {
        val emp = employees.getHiredEmployees().find { it.id == employeeId } ?: return false
        val cost = emp.trainingCost
        if (!economy.spendCash(cost)) {
            lastStatusMessage = "Kas tidak cukup untuk melatih ${emp.name} (butuh Rp$cost)."
            return false
        }
        val trained = employees.trainEmployee(employeeId)
        if (trained != null) {
            lastStatusMessage = "${trained.name} naik ke Skill Lv.${trained.skillLevel}!"
            return true
        }
        return false
    }

    fun chooseStoryDialogue(choiceId: String): String {
        if (story.isFinished) {
            lastStatusMessage = "Cerita utama sudah selesai."
            return lastStatusMessage
        }
        val reply = story.applyChoice(choiceId) { _, repDelta, cashDelta ->
            if (repDelta != 0) progression.adjustReputation(repDelta)
            if (cashDelta > 0) economy.recordServiceIncome(cashDelta)
            else if (cashDelta < 0) economy.spendCash(-cashDelta)
        }
        lastStatusMessage = reply
        // Progres quest cerita dihitung absolut dari total pilihan,
        // jadi pilihan yang dibuat sebelum quest terbuka tetap terhitung.
        syncAbsoluteQuests()
        return reply
    }

    fun saveCurrentProgress(): Boolean {
        val ok = saveLoad.saveGame(this, story, quests)
        lastStatusMessage = if (ok) "Progress game berhasil disimpan!" else "Gagal menyimpan progress."
        return ok
    }

    fun restoreDayAndTime(day: Int, hour: Float) {
        dayCycle.restoreState(day, hour)
    }

    fun restoreEconomyAndStock(
        cash: Int,
        savings: Int,
        debt: Int,
        unpaidBills: Int,
        partsStock: Int,
        completedJobs: Int
    ) {
        economy.restoreState(cash, savings, debt, unpaidBills)
        this.partsStock = partsStock.coerceAtLeast(0)
        this.completedJobsCount = completedJobs.coerceAtLeast(0)
    }


    /**
     * Sinkronkan quest yang progresnya absolut (total servis, karyawan,
     * pilihan cerita). Dipanggil setelah aksi terkait supaya quest yang
     * baru terbuka langsung terhitung dari capaian sebelumnya — pemain
     * tidak terkunci hanya karena menyelesaikan syaratnya terlalu awal.
     */
    private fun syncAbsoluteQuests() {
        quests.syncAbsoluteProgress(QuestObjectiveType.COMPLETE_SERVICES, completedJobsCount) { completed ->
            grantQuestReward(completed.definition.title, completed.definition.reward.money, completed.definition.reward.xp, completed.definition.reward.reputation)
        }
        quests.syncAbsoluteProgress(QuestObjectiveType.HIRE_MECHANIC, employees.getHiredEmployees().size) { completed ->
            grantQuestReward(completed.definition.title, completed.definition.reward.money, completed.definition.reward.xp, completed.definition.reward.reputation)
        }
        quests.syncAbsoluteProgress(QuestObjectiveType.TALK_STORY_CHOICE, story.choicesMade) { completed ->
            grantQuestReward(completed.definition.title, completed.definition.reward.money, completed.definition.reward.xp, completed.definition.reward.reputation)
        }
    }

    /** Reset total untuk Game Baru (termasuk story, quest, antrian). */
    fun resetNewGame() {
        quests.resetQuests()
        story.reset()
        economy.restoreState(650_000, 100_000, 2_500_000, 0)
        progression.restoreState(1, 0, 1, 12, emptySet())
        employees.restoreHiredState(emptyList())
        dayCycle.restoreState(1, 8f)
        partsStock = 10
        completedJobsCount = 0
        nextOrderId = 1
        spawnTimer = 0f
        queue.clear()
        activeOrder = null
        spawnCustomerOrder()
        spawnCustomerOrder()
        lastStatusMessage = "Hari pertama Raka mengelola bengkel warisan ayah. Selesaikan servis pertama!"
        saveLoad.saveGame(this, story, quests)
    }

    private fun grantQuestReward(title: String, money: Int, xp: Int, rep: Int) {
        economy.recordServiceIncome(money)
        progression.addXp(xp)
        progression.adjustReputation(rep)
        lastStatusMessage = "Quest Selesai: $title (+Rp$money, +$xp XP, +$rep Rep)!"
    }

    fun depositSavings(amount: Int = 100_000): Boolean {
        return if (economy.depositToSavings(amount)) {
            lastStatusMessage = "Setor tabungan +Rp$amount (Saldo Tabungan: Rp${economy.savings})."
            true
        } else {
            lastStatusMessage = "Kas tidak cukup untuk setor tabungan Rp$amount."
            false
        }
    }

    fun withdrawSavings(amount: Int = 100_000): Boolean {
        return if (economy.withdrawFromSavings(amount)) {
            lastStatusMessage = "Tarik tabungan Rp$amount ke kas."
            true
        } else {
            lastStatusMessage = "Saldo tabungan tidak mencukupi."
            false
        }
    }

    fun payDebtInstallment(amount: Int = 250_000): Boolean {
        val paid = economy.payDebt(amount)
        return if (paid > 0) {
            lastStatusMessage = "Cicilan utang dibayar Rp$paid (Sisa utang: Rp${economy.debt})."
            quests.recordProgress(QuestObjectiveType.PAY_DEBT_AMOUNT, paid) { completed ->
                grantQuestReward(completed.definition.title, completed.definition.reward.money, completed.definition.reward.xp, completed.definition.reward.reputation)
            }
            true
        } else {
            lastStatusMessage = if (economy.debt <= 0) "Seluruh utang warisan sudah lunas!" else "Kas tidak cukup untuk membayar utang."
            false
        }
    }

    fun payOverdueBills(): Boolean {
        val paid = economy.payUnpaidBills()
        return if (paid > 0) {
            lastStatusMessage = "Tunggakan listrik/sewa dibayar Rp$paid (Sisa tunggakan: Rp${economy.unpaidBills})."
            true
        } else {
            lastStatusMessage = "Tidak ada tunggakan atau kas belum mencukupi."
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
            lastStatusMessage =
                "Istirahat selesai -> Hari $newDay. Rekap Hari $completedDay: Laba Rp${report.netProfit} | Utang Rp${economy.debt}"
        }
    }

    fun totalActiveOrders(): Int = queue.size + if (activeOrder != null) 1 else 0
}
