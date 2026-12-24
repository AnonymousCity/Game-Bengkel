package com.bengkel.life.survival

import com.bengkel.life.economy.EconomySystem
import com.bengkel.life.workshop.CustomerOrder
import com.bengkel.life.workshop.DamageSeverity
import com.bengkel.life.workshop.ServiceType
import kotlin.math.roundToInt

/**
 * Hasil pengurangan makan/minum setelah satu servis selesai dikerjakan
 * pemain. [pengurangan] adalah jumlah nominal untuk ditampilkan di HUD
 * (mis. "-10"); [makanBerkurang]/[minumBerkurang] adalah jumlah yang
 * benar-benar terpotong setelah di-clamp ke 0 (bisa lebih kecil bila
 * stat sudah hampir kosong).
 */
data class ServiceDrainResult(
    val pengurangan: Float,
    val makanBerkurang: Float,
    val minumBerkurang: Float
)

/**
 * Hasil satu langkah [SurvivalSystem.update]. [perubahanDarah] negatif
 * bila darah terkuras (lapar/haus), positif bila pulih. [baruPingsan]
 * hanya true pada langkah saat darah pertama kali mencapai 0, supaya
 * pemanggil menampilkan dialog pingsan tepat sekali.
 */
data class SurvivalUpdateResult(
    val perubahanDarah: Float,
    val baruPingsan: Boolean
)

/** Menu warteg: harga rupiah kecil, efek langsung saat dibeli & dimakan. */
enum class WartegItem(
    val displayName: String,
    val harga: Int,
    val tambahMakan: Float,
    val tambahMinum: Float,
    val tambahDarah: Float,
    val description: String
) {
    AIR_MINERAL("Air Mineral", 10, 0f, 35f, 0f, "Botol kecil, cukup buat melepas haus."),
    ES_TEH("Es Teh Manis", 15, 0f, 45f, 0f, "Manis dan dingin, favorit anak bengkel."),
    NASI_TELUR("Nasi Telur Dadar", 60, 55f, 5f, 5f, "Nasi hangat, telur dadar, sambal terasi."),
    MIE_GORENG("Mie Goreng Telur", 70, 60f, 0f, 5f, "Mie goreng warteg, pedasnya nendang."),
    NASI_AYAM("Nasi Ayam Goreng", 90, 75f, 5f, 10f, "Ayam goreng lengkuas + lalapan."),
    PAKET_KENYANG(
        "Paket Kenyang", 110, 80f, 50f, 15f,
        "Nasi ayam goreng plus es teh manis."
    )
}

enum class WartegPurchaseStatus {
    BERHASIL,
    UANG_TIDAK_CUKUP,
    /** Semua stat yang akan ditambah item ini sudah 100. */
    SUDAH_PENUH
}

/**
 * Hasil beli + konsumsi item warteg. [hargaDibayar] 0 bila gagal.
 * tambah*Aktual adalah kenaikan nyata setelah clamp 100, untuk
 * ditampilkan di HUD (mis. "+55").
 */
data class WartegPurchaseResult(
    val status: WartegPurchaseStatus,
    val item: WartegItem,
    val hargaDibayar: Int,
    val tambahMakanAktual: Float,
    val tambahMinumAktual: Float,
    val tambahDarahAktual: Float
) {
    val berhasil: Boolean get() = status == WartegPurchaseStatus.BERHASIL
}

/**
 * Survival pemain (14.1.0): makan, minum, dan darah, masing-masing
 * 0..100 dan mulai penuh 100.
 *
 * - Selesai mengerjakan satu servis, makan & minum berkurang dasar
 *   [BASE_SERVICE_DRAIN] (10); servis yang lebih sulit (severity lebih
 *   berat dan/atau durasi kerja lebih lama) mengurangi lebih banyak,
 *   maksimal 20 untuk Cat Ulang kerusakan berat. Lihat
 *   [hitungPenguranganServis]. Tidak ada pengurangan pasif per waktu:
 *   makan/minum hanya turun karena kerja servis.
 * - [update] per frame/detik: makan atau minum rendah (< [LOW_THRESHOLD])
 *   menguras darah bertahap (kosong menguras dua kali lebih cepat per
 *   stat); bila keduanya cukup (>= [REGEN_THRESHOLD]) darah pulih
 *   bertahap. Di zona tengah (25..49) darah diam.
 * - Darah mencapai 0 -> [pingsan] true. Pemanggil menampilkan dialog /
 *   memindahkan pemain, lalu memanggil [tanganiPingsan]: darah pulih ke
 *   [FAINT_RECOVERY_DARAH], makan/minum minimal 30, sehingga pemain
 *   selalu bisa lanjut bermain (tidak soft-lock). Selama pingsan,
 *   [update] tidak menguras apa pun lagi.
 * - Beli makan/minum di warteg lewat [beliDanKonsumsi] (menu
 *   [WartegItem]); gagal tanpa memotong uang bila uang kurang atau
 *   stat yang ditambah sudah penuh semua.
 *
 * Murni logika (tanpa LibGDX) supaya teruji unit. State tersimpan lewat
 * SaveLoadSystem (kunci survival_makan/minum/darah); instance yang
 * dipakai game adalah `serviceSystem.saveLoad.survival`.
 */
class SurvivalSystem(
    makanAwal: Float = MAX_VALUE,
    minumAwal: Float = MAX_VALUE,
    darahAwal: Float = MAX_VALUE
) {
    companion object {
        const val MAX_VALUE = 100f
        /** Pengurangan makan & minum dasar per servis selesai. */
        const val BASE_SERVICE_DRAIN = 10f
        /** Di bawah ini makan/minum dianggap rendah dan menguras darah. */
        const val LOW_THRESHOLD = 25f
        /** Keduanya >= ini: darah pulih bertahap. */
        const val REGEN_THRESHOLD = 50f
        /** Kuras darah per detik untuk tiap stat rendah (tapi belum kosong). */
        const val DRAIN_PER_LOW_STAT_PER_SEC = 0.35f
        /** Kuras darah per detik untuk tiap stat yang sudah kosong (0). */
        const val DRAIN_PER_EMPTY_STAT_PER_SEC = 0.7f
        /** Pemulihan darah per detik saat makan & minum cukup. */
        const val REGEN_PER_SEC = 0.5f
        /** Darah setelah pingsan ditangani. */
        const val FAINT_RECOVERY_DARAH = 40f
        /** Makan/minum minimal setelah pingsan ditangani. */
        const val FAINT_MIN_MAKAN = 30f
        const val FAINT_MIN_MINUM = 30f

        /**
         * Jumlah pengurangan makan & minum untuk satu servis:
         * dasar 10 + bonus severity (Ringan +0, Sedang +3, Berat +6)
         * + bonus durasi kerja (0..4 dari workDurationSec di atas
         * servis tercepat 2,5 dtk). Servis termudah (Cuci Kendaraan,
         * Ringan) tepat 10; tersulit (Cat Ulang, Berat) 20.
         */
        fun hitungPenguranganServis(
            severity: DamageSeverity,
            service: ServiceType
        ): Float {
            val severityBonus = when (severity) {
                DamageSeverity.RINGAN -> 0f
                DamageSeverity.SEDANG -> 3f
                DamageSeverity.BERAT -> 6f
            }
            val durationBonus = ((service.workDurationSec - 2.5f) * 1.0f)
                .roundToInt().coerceIn(0, 4).toFloat()
            return BASE_SERVICE_DRAIN + severityBonus + durationBonus
        }
    }

    var makan: Float = sanitize(makanAwal)
        private set
    var minum: Float = sanitize(minumAwal)
        private set
    var darah: Float = sanitize(darahAwal)
        private set

    /** true sejak darah mencapai 0 sampai [tanganiPingsan] dipanggil. */
    var pingsan: Boolean = darah <= 0f
        private set

    /** Untuk peringatan HUD: makan rendah (< 25). */
    val makanRendah: Boolean get() = makan < LOW_THRESHOLD
    /** Untuk peringatan HUD: minum rendah (< 25). */
    val minumRendah: Boolean get() = minum < LOW_THRESHOLD

    /**
     * Pemain selesai mengerjakan satu servis: makan & minum berkurang
     * sesuai kesulitan servis. Panggil hanya untuk servis yang
     * dikerjakan pemain sendiri (bukan karyawan). Mengembalikan jumlah
     * pengurangan untuk ditampilkan.
     */
    fun onServiceCompleted(
        severity: DamageSeverity,
        service: ServiceType
    ): ServiceDrainResult {
        val nominal = hitungPenguranganServis(severity, service)
        val makanBefore = makan
        val minumBefore = minum
        makan = (makan - nominal).coerceAtLeast(0f)
        minum = (minum - nominal).coerceAtLeast(0f)
        return ServiceDrainResult(
            pengurangan = nominal,
            makanBerkurang = makanBefore - makan,
            minumBerkurang = minumBefore - minum
        )
    }

    /** Sama seperti di atas, mengambil severity & jenis servis dari order. */
    fun onServiceCompleted(order: CustomerOrder): ServiceDrainResult =
        onServiceCompleted(order.severity, order.requestedService)

    /**
     * Langkah waktu survival. [deltaSeconds] detik nyata sejak frame
     * sebelumnya; nilai negatif/NaN/infinite diabaikan. Darah terkuras
     * bila makan/minum rendah/kosong, pulih bila keduanya cukup, dan
     * diam di zona tengah. Saat pingsan tidak terjadi apa-apa sampai
     * [tanganiPingsan] dipanggil.
     */
    fun update(deltaSeconds: Float): SurvivalUpdateResult {
        if (pingsan || deltaSeconds.isNaN() || deltaSeconds.isInfinite() ||
            deltaSeconds <= 0f
        ) {
            return SurvivalUpdateResult(perubahanDarah = 0f, baruPingsan = false)
        }
        val darahBefore = darah
        val drainPerSec = drainRate(makan) + drainRate(minum)
        darah = when {
            drainPerSec > 0f -> (darah - drainPerSec * deltaSeconds).coerceAtLeast(0f)
            makan >= REGEN_THRESHOLD && minum >= REGEN_THRESHOLD ->
                (darah + REGEN_PER_SEC * deltaSeconds).coerceAtMost(MAX_VALUE)
            else -> darah
        }
        val baruPingsan = darah <= 0f && darahBefore > 0f
        if (baruPingsan) pingsan = true
        return SurvivalUpdateResult(
            perubahanDarah = darah - darahBefore,
            baruPingsan = baruPingsan
        )
    }

    /**
     * Tangani pingsan (dipanggil pemanggil setelah dialog/teleport):
     * darah pulih ke [FAINT_RECOVERY_DARAH] dan makan/minum dinaikkan
     * minimal 30 bila di bawah itu, jadi pemain tidak langsung pingsan
     * lagi. Mengembalikan true bila memang sedang pingsan; false (tanpa
     * mengubah apa pun) bila tidak.
     */
    fun tanganiPingsan(): Boolean {
        if (!pingsan && darah > 0f) return false
        darah = FAINT_RECOVERY_DARAH
        makan = maxOf(makan, FAINT_MIN_MAKAN)
        minum = maxOf(minum, FAINT_MIN_MINUM)
        pingsan = false
        return true
    }

    /**
     * Beli item warteg dengan uang [economy] dan langsung konsumsi.
     * Validasi berurutan: stat yang ditambah sudah penuh semua ->
     * [WartegPurchaseStatus.SUDAH_PENUH]; uang kurang ->
     * [WartegPurchaseStatus.UANG_TIDAK_CUKUP]. Pada kegagalan uang
     * tidak terpotong dan stat tidak berubah. Sebagian penuh tetap
     * boleh dibeli (kelebihannya hangus karena clamp 100).
     */
    fun beliDanKonsumsi(
        item: WartegItem,
        economy: EconomySystem
    ): WartegPurchaseResult {
        if (sudahPenuhUntuk(item)) {
            return WartegPurchaseResult(
                WartegPurchaseStatus.SUDAH_PENUH, item, 0, 0f, 0f, 0f
            )
        }
        if (!economy.spendMoney(item.harga)) {
            return WartegPurchaseResult(
                WartegPurchaseStatus.UANG_TIDAK_CUKUP, item, 0, 0f, 0f, 0f
            )
        }
        val (tambahMakan, tambahMinum, tambahDarah) = konsumsi(item)
        return WartegPurchaseResult(
            WartegPurchaseStatus.BERHASIL, item, item.harga,
            tambahMakan, tambahMinum, tambahDarah
        )
    }

    /** true bila semua stat yang ditambah [item] sudah 100. */
    fun sudahPenuhUntuk(item: WartegItem): Boolean =
        (item.tambahMakan <= 0f || makan >= MAX_VALUE) &&
            (item.tambahMinum <= 0f || minum >= MAX_VALUE) &&
            (item.tambahDarah <= 0f || darah >= MAX_VALUE)

    /** Kembalikan ke kondisi awal penuh (game baru). */
    fun reset() {
        makan = MAX_VALUE
        minum = MAX_VALUE
        darah = MAX_VALUE
        pingsan = false
    }

    /**
     * Pulihkan dari save. Nilai di-clamp 0..100; NaN/infinite dianggap
     * penuh (save korup tidak boleh membuat pemain langsung pingsan).
     * Darah tersimpan 0 berarti sedang pingsan saat save ditulis:
     * [pingsan] true lagi supaya pemanggil menanganinya setelah load.
     */
    fun restoreState(makan: Float, minum: Float, darah: Float) {
        this.makan = sanitize(makan)
        this.minum = sanitize(minum)
        this.darah = sanitize(darah)
        pingsan = this.darah <= 0f
    }

    private fun konsumsi(item: WartegItem): Triple<Float, Float, Float> {
        val makanBefore = makan
        val minumBefore = minum
        val darahBefore = darah
        makan = (makan + item.tambahMakan).coerceAtMost(MAX_VALUE)
        minum = (minum + item.tambahMinum).coerceAtMost(MAX_VALUE)
        darah = (darah + item.tambahDarah).coerceAtMost(MAX_VALUE)
        // Makan/minum sampai darah naik lagi membatalkan pingsan, supaya
        // tidak ada keadaan macet bila pemanggil lupa tanganiPingsan().
        if (darah > 0f) pingsan = false
        return Triple(makan - makanBefore, minum - minumBefore, darah - darahBefore)
    }

    private fun drainRate(stat: Float): Float = when {
        stat <= 0f -> DRAIN_PER_EMPTY_STAT_PER_SEC
        stat < LOW_THRESHOLD -> DRAIN_PER_LOW_STAT_PER_SEC
        else -> 0f
    }

    private fun sanitize(value: Float): Float =
        if (value.isNaN() || value.isInfinite()) MAX_VALUE
        else value.coerceIn(0f, MAX_VALUE)
}
