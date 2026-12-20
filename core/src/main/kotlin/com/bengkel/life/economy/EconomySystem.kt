package com.bengkel.life.economy

data class DailyFinancialReport(
    val dayNumber: Int,
    val revenue: Int,
    val partsExpense: Int,
    val rentExpense: Int,
    val electricityExpense: Int,
    val salaryExpense: Int,
    val debtInterestAdded: Int,
    val savingsInterestEarned: Int
) {
    val totalExpense: Int
        get() = partsExpense + rentExpense + electricityExpense + salaryExpense

    val netProfit: Int
        get() = revenue - totalExpense
}

class EconomySystem(
    initialCash: Int = 650_000,
    initialSavings: Int = 100_000,
    initialDebt: Int = 2_500_000,
    var dailyRentCost: Int = 75_000,
    var baseElectricityCost: Int = 35_000
) {
    var cash: Int = initialCash
        private set

    var savings: Int = initialSavings
        private set

    var debt: Int = initialDebt
        private set

    var unpaidBills: Int = 0
        private set

    private var todayRevenue: Int = 0
    private var todayPartsExpense: Int = 0

    var lastReport: DailyFinancialReport? = null
        private set

    fun recordServiceIncome(amount: Int) {
        if (amount <= 0) return
        cash += amount
        todayRevenue += amount
    }

    fun spendCash(amount: Int, isPartsPurchase: Boolean = false): Boolean {
        if (amount <= 0) return true
        if (cash < amount) return false
        cash -= amount
        if (isPartsPurchase) {
            todayPartsExpense += amount
        }
        return true
    }

    fun depositToSavings(amount: Int): Boolean {
        if (amount <= 0 || cash < amount) return false
        cash -= amount
        savings += amount
        return true
    }

    fun withdrawFromSavings(amount: Int): Boolean {
        if (amount <= 0 || savings < amount) return false
        savings -= amount
        cash += amount
        return true
    }

    fun payDebt(amount: Int): Int {
        if (amount <= 0 || debt <= 0 || cash <= 0) return 0
        val actualPayment = minOf(amount, debt, cash)
        cash -= actualPayment
        debt -= actualPayment
        return actualPayment
    }

    fun payUnpaidBills(): Int {
        if (unpaidBills <= 0 || cash <= 0) return 0
        val paid = minOf(unpaidBills, cash)
        cash -= paid
        unpaidBills -= paid
        return paid
    }

    fun processEndOfDay(
        completedDay: Int,
        activeEquipmentCount: Int,
        totalDailySalaries: Int
    ): DailyFinancialReport {
        val electricity = baseElectricityCost + (activeEquipmentCount * 12_000)
        val rent = dailyRentCost
        val totalOperational = rent + electricity + totalDailySalaries

        if (cash >= totalOperational) {
            cash -= totalOperational
        } else {
            val shortfall = totalOperational - cash
            cash = 0
            unpaidBills += shortfall
        }

        val savingsInterest = (savings * 0.01f).toInt()
        savings += savingsInterest

        val debtInterest = if (debt > 0) (debt * 0.015f).toInt() else 0
        debt += debtInterest

        val report = DailyFinancialReport(
            dayNumber = completedDay,
            revenue = todayRevenue,
            partsExpense = todayPartsExpense,
            rentExpense = rent,
            electricityExpense = electricity,
            salaryExpense = totalDailySalaries,
            debtInterestAdded = debtInterest,
            savingsInterestEarned = savingsInterest
        )
        lastReport = report
        todayRevenue = 0
        todayPartsExpense = 0
        return report
    }

        fun restoreState(cashVal: Int, savingsVal: Int, debtVal: Int, unpaidVal: Int) {
        cash = cashVal.coerceAtLeast(0)
        savings = savingsVal.coerceAtLeast(0)
        debt = debtVal.coerceAtLeast(0)
        unpaidBills = unpaidVal.coerceAtLeast(0)
        todayRevenue = 0
        todayPartsExpense = 0
     }
        
}
