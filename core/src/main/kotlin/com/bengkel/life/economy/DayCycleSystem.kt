package com.bengkel.life.economy

class DayCycleSystem(
    initialDay: Int = 1,
    private val realSecondsPerGameHour: Float = 8.0f
) {
    var currentDay: Int = initialDay
        private set

    // Jam dalam format 0.0 .. 24.0 (mulai pukul 08:00 pagi)
    var hourOfDay: Float = 8.0f
        private set

    private var elapsedAccumulator: Float = 0f

    fun update(delta: Float, onNewDay: (completedDay: Int, newDay: Int) -> Unit) {
        val clamped = delta.coerceAtMost(0.05f)
        elapsedAccumulator += clamped
        if (elapsedAccumulator >= realSecondsPerGameHour) {
            val hoursPassed = (elapsedAccumulator / realSecondsPerGameHour).toInt()
            elapsedAccumulator -= hoursPassed * realSecondsPerGameHour
            advanceHours(hoursPassed.toFloat(), onNewDay)
        }
    }

    fun advanceHours(hours: Float, onNewDay: (completedDay: Int, newDay: Int) -> Unit) {
        hourOfDay += hours
        while (hourOfDay >= 24.0f) {
            hourOfDay -= 24.0f
            val finishedDay = currentDay
            currentDay += 1
            onNewDay(finishedDay, currentDay)
        }
    }

    fun getTimePeriodLabel(): String = when {
        hourOfDay < 6f -> "Dini Hari"
        hourOfDay < 11f -> "Pagi"
        hourOfDay < 15f -> "Siang"
        hourOfDay < 18f -> "Sore"
        else -> "Malam"
    }

    fun getFormattedClock(): String {
        val hourInt = hourOfDay.toInt().coerceIn(0, 23)
        val minuteInt = ((hourOfDay - hourInt) * 60f).toInt().coerceIn(0, 59)
        return String.format("Hari %d | %02d:%02d (%s)", currentDay, hourInt, minuteInt, getTimePeriodLabel())
    }

        fun restoreState(day: Int, hour: Float) {
        currentDay = day.coerceAtLeast(1)
        hourOfDay = hour.coerceIn(0f, 23.99f)
        elapsedAccumulator = 0f
    }

}
