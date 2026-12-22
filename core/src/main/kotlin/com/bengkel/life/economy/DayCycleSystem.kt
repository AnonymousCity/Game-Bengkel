package com.bengkel.life.economy

/**
 * Preset panjang hari (v10): berapa detik nyata untuk 1 jam game.
 * Pengguna menilai jam v9 (Normal 20 detik/jam) masih berlari, jadi
 * semua preset diperlambat berarti: Normal kini 60 detik/jam
 * (1 detik nyata = 1 menit game, 24 menit per hari). Ekonomi per hari
 * tidak berubah oleh preset ini.
 */
enum class DayLengthPreset(
    val label: String,
    val secondsPerGameHour: Float
) {
    CEPAT("Cepat", 30f),
    NORMAL("Normal", 60f),
    LAMBAT("Lambat", 100f),
    SANGAT_LAMBAT("Sangat Lambat", 160f);

    /** Durasi satu hari penuh (24 jam game) dalam menit nyata. */
    val minutesPerDay: Float
        get() = secondsPerGameHour * 24f / 60f

    /** Mis. "24 menit/hari" atau "64 menit/hari". */
    val durationLabel: String
        get() {
            val m = minutesPerDay
            val text = if (m == m.toInt().toFloat()) m.toInt().toString()
                       else String.format("%.1f", m).replace('.', ',')
            return "$text menit/hari"
        }

    /** Mis. "Normal (60 dtk/jam, 24 menit/hari)". */
    val fullLabel: String
        get() = "$label (${secondsPerGameHour.toInt()} dtk/jam, $durationLabel)"

    companion object {
        fun fromIndex(index: Int): DayLengthPreset =
            entries[index.coerceIn(0, entries.lastIndex)]
    }
}

class DayCycleSystem(
    initialDay: Int = 1,
    realSecondsPerGameHour: Float = DayLengthPreset.NORMAL.secondsPerGameHour
) {
    var currentDay: Int = initialDay.coerceAtLeast(1)
        private set

    // Jam dalam format 0.0 .. 24.0 (mulai pukul 08:00 pagi)
    var hourOfDay: Float = 8.0f
        private set

    /**
     * Detik nyata per 1 jam game; bisa diubah kapan saja (preset panjang
     * hari). Nilai tidak valid (NaN/<=0) diganti default Normal, nilai
     * ekstrem di-clamp 1..600 detik/jam.
     */
    var realSecondsPerGameHour: Float = sanitizeSecondsPerHour(realSecondsPerGameHour)
        set(value) {
            field = sanitizeSecondsPerHour(value)
        }

    /**
     * Majukan waktu secara kontinu: jam bergerak halus mengikuti delta,
     * menit pada HUD berubah bertahap (bukan lompat per jam).
     * [onNewDay] dipanggil sekali untuk setiap hari yang terlewati.
     */
    fun update(delta: Float, onNewDay: (completedDay: Int, newDay: Int) -> Unit) {
        if (delta.isNaN() || delta <= 0f) return
        val safeDelta = delta.coerceAtMost(86_400f)
        advanceHours(safeDelta / realSecondsPerGameHour, onNewDay)
    }

    fun advanceHours(hours: Float, onNewDay: (completedDay: Int, newDay: Int) -> Unit) {
        if (hours.isNaN() || hours <= 0f) return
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
        currentDay = day.coerceIn(1, 100_000)
        hourOfDay = if (hour.isNaN() || hour.isInfinite()) 8f else hour.coerceIn(0f, 23.99f)
    }

    private companion object {
        fun sanitizeSecondsPerHour(value: Float): Float =
            if (value.isNaN() || value.isInfinite() || value <= 0f) {
                DayLengthPreset.NORMAL.secondsPerGameHour
            } else {
                value.coerceIn(1f, 600f)
            }
    }
}
