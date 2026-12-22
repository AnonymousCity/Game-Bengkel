package com.bengkel.life.economy

data class DailyFinancialReport(
    val dayNumber: Int,
    val revenue: Int,
    val partsExpense: Int,
    val rentExpense: Int,
    val electricityExpense: Int,
    val salaryExpense: Int,
    val debtInterestAdded: Int,
    /** Sewa mingguan yang jatuh tempo hari itu (0 bila tidak jatuh tempo). */
    val weeklyRentCharged: Int = 0,
    /** Sewa bulanan yang jatuh tempo hari itu (0 bila tidak jatuh tempo). */
    val monthlyRentCharged: Int = 0,
    /** Bagian biaya hari itu yang tidak terbayar dan masuk tunggakan. */
    val shortfallToBills: Int = 0
) {
    val totalExpense: Int
        get() = partsExpense + rentExpense + electricityExpense + salaryExpense

    val netProfit: Int
        get() = revenue - totalExpense
}

/**
 * Ekonomi rupiah kecil: semua angka awal game berada di kisaran ratusan
 * sampai belasan ribu rupiah, bukan ratusan ribu/jutaan.
 *
 * v12: hanya ada SATU saldo pemain, [money] ("Uang"). Tidak ada lagi
 * pemisahan uang bengkel vs tabungan: pendapatan servis masuk ke saldo
 * ini dan semua pengeluaran keluar dari saldo yang sama.
 *
 * Sewa tempat dibayar berkala, bukan harian:
 * - sewa mingguan [weeklyRentCost] jatuh tempo di akhir Hari 7, 14, 21, ...
 * - sewa bulanan [monthlyRentCost] jatuh tempo di akhir Hari 30, 60, 90, ...
 * Listrik dan gaji karyawan tetap dibayar harian. Bila uang tidak cukup,
 * sisanya masuk [unpaidBills] (tunggakan) — game tidak soft-lock dan
 * tunggakan bisa dilunasi kapan pun lewat aplikasi Bank.
 */
class EconomySystem(
    initialMoney: Int = 3_000,
    initialDebt: Int = 15_000,
    var weeklyRentCost: Int = 500,
    var monthlyRentCost: Int = 1_500,
    var baseElectricityCost: Int = 50
) {
    companion object {
        const val WEEK_DAYS = 7
        const val MONTH_DAYS = 30
        const val ELECTRICITY_PER_EQUIPMENT = 15
    }

    /** Satu-satunya saldo uang pemain. */
    var money: Int = initialMoney
        private set

    var debt: Int = initialDebt
        private set

    var unpaidBills: Int = 0
        private set

    /** Hari terakhir sewa mingguan/bulanan sudah diproses (anti dobel). */
    var lastWeeklyRentDay: Int = 0
        private set
    var lastMonthlyRentDay: Int = 0
        private set

    var todayRevenue: Int = 0
        private set
    var todayPartsExpense: Int = 0
        private set

    var lastReport: DailyFinancialReport? = null
        private set

    /** Hari jatuh tempo sewa mingguan berikutnya setelah [fromDay]. */
    fun nextWeeklyRentDay(fromDay: Int): Int =
        ((fromDay / WEEK_DAYS) + 1) * WEEK_DAYS

    /** Hari jatuh tempo sewa bulanan berikutnya setelah [fromDay]. */
    fun nextMonthlyRentDay(fromDay: Int): Int =
        ((fromDay / MONTH_DAYS) + 1) * MONTH_DAYS

    fun recordServiceIncome(amount: Int) {
        if (amount <= 0) return
        money += amount
        todayRevenue += amount
    }

    fun spendMoney(amount: Int, isPartsPurchase: Boolean = false): Boolean {
        if (amount <= 0) return true
        if (money < amount) return false
        money -= amount
        if (isPartsPurchase) {
            todayPartsExpense += amount
        }
        return true
    }



    fun payDebt(amount: Int): Int {
        if (amount <= 0 || debt <= 0 || money <= 0) return 0
        val actualPayment = minOf(amount, debt, money)
        money -= actualPayment
        debt -= actualPayment
        return actualPayment
    }

    fun payUnpaidBills(): Int {
        if (unpaidBills <= 0 || money <= 0) return 0
        val paid = minOf(unpaidBills, money)
        money -= paid
        unpaidBills -= paid
        return paid
    }

    fun processEndOfDay(
        completedDay: Int,
        activeEquipmentCount: Int,
        totalDailySalaries: Int
    ): DailyFinancialReport {
        val electricity = baseElectricityCost + (activeEquipmentCount * ELECTRICITY_PER_EQUIPMENT)

        // Sewa berkala: hanya diproses sekali per hari jatuh tempo,
        // walau processEndOfDay terpanggil ulang untuk hari yang sama.
        var weeklyRent = 0
        if (completedDay > 0 && completedDay % WEEK_DAYS == 0 && completedDay > lastWeeklyRentDay) {
            weeklyRent = weeklyRentCost
            lastWeeklyRentDay = completedDay
        }
        var monthlyRent = 0
        if (completedDay > 0 && completedDay % MONTH_DAYS == 0 && completedDay > lastMonthlyRentDay) {
            monthlyRent = monthlyRentCost
            lastMonthlyRentDay = completedDay
        }
        val rent = weeklyRent + monthlyRent
        val totalOperational = rent + electricity + totalDailySalaries

        var shortfall = 0
        if (money >= totalOperational) {
            money -= totalOperational
        } else {
            shortfall = totalOperational - money
            money = 0
            unpaidBills += shortfall
        }

        val debtInterest = if (debt > 0) (debt * 0.005f).toInt() else 0
        debt += debtInterest

        val report = DailyFinancialReport(
            dayNumber = completedDay,
            revenue = todayRevenue,
            partsExpense = todayPartsExpense,
            rentExpense = rent,
            electricityExpense = electricity,
            salaryExpense = totalDailySalaries,
            debtInterestAdded = debtInterest,
            weeklyRentCharged = weeklyRent,
            monthlyRentCharged = monthlyRent,
            shortfallToBills = shortfall
        )
        lastReport = report
        todayRevenue = 0
        todayPartsExpense = 0
        return report
    }

    fun restoreState(
        moneyVal: Int, debtVal: Int, unpaidVal: Int,
        lastWeeklyRentDayVal: Int = 0, lastMonthlyRentDayVal: Int = 0
    ) {
        money = moneyVal.coerceAtLeast(0)
        debt = debtVal.coerceAtLeast(0)
        unpaidBills = unpaidVal.coerceAtLeast(0)
        lastWeeklyRentDay = lastWeeklyRentDayVal.coerceAtLeast(0)
        lastMonthlyRentDay = lastMonthlyRentDayVal.coerceAtLeast(0)
        todayRevenue = 0
        todayPartsExpense = 0
    }

    /** Pulihkan counter rekap hari berjalan dari save (tanpa mengubah uang). */
    fun restoreDailyCounters(revenue: Int, partsExpense: Int) {
        todayRevenue = revenue.coerceAtLeast(0)
        todayPartsExpense = partsExpense.coerceAtLeast(0)
    }
}
