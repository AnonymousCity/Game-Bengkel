package com.bengkel.life.workshop

import com.bengkel.life.ui.fmtRp

/**
 * State machine alur pelanggan v10 (murni logika, bisa dites tanpa 3D):
 * datang -> turun -> kasir (jelaskan) -> duduk menunggu -> servis ->
 * kasir (bayar) -> kendaraan -> pergi.
 *
 * Aktor fisik di WorkshopWorld3D hanya boleh memajukan fase lewat
 * [advanceTo]; lompatan tidak sah ditolak supaya save/aktor tidak
 * pernah masuk keadaan mustahil (mis. membayar sebelum servis).
 */
object CustomerFlow {

    private val allowed: Map<CustomerPhase, Set<CustomerPhase>> = mapOf(
        // v13 revisi: pelanggan masuk dan parkir di dalam bengkel;
        // yang menunggu duduk di ruang tunggu (WAITING_SEATED) lalu
        // kembali ke kendaraannya untuk pindah ke bay saat gilirannya.
        CustomerPhase.ARRIVING to setOf(CustomerPhase.EXITING_VEHICLE, CustomerPhase.LEAVING),
        // v14: EXITING -> TO_VEHICLE untuk kesabaran habis saat tiba.
        // Dulu transisi ini ditolak sehingga pelanggan yang kesabarannya
        // habis saat masuk macet selamanya di pintu kendaraan dan
        // mengunci antrean berikutnya (laporan "NPC tidak turun").
        CustomerPhase.EXITING_VEHICLE to setOf(
            CustomerPhase.TO_CASHIER_EXPLAIN, CustomerPhase.TO_SEAT,
            CustomerPhase.TO_VEHICLE
        ),
        CustomerPhase.TO_CASHIER_EXPLAIN to setOf(
            CustomerPhase.AT_CASHIER_EXPLAIN, CustomerPhase.TO_VEHICLE
        ),
        CustomerPhase.AT_CASHIER_EXPLAIN to setOf(
            CustomerPhase.TO_SEAT, CustomerPhase.TO_VEHICLE
        ),
        CustomerPhase.TO_SEAT to setOf(
            CustomerPhase.WAITING_SEATED, CustomerPhase.TO_VEHICLE
        ),
        CustomerPhase.WAITING_SEATED to setOf(
            CustomerPhase.IN_SERVICE, CustomerPhase.TO_VEHICLE
        ),
        CustomerPhase.IN_SERVICE to setOf(CustomerPhase.TO_CASHIER_PAY),
        CustomerPhase.TO_CASHIER_PAY to setOf(CustomerPhase.AT_CASHIER_PAY),
        CustomerPhase.AT_CASHIER_PAY to setOf(CustomerPhase.TO_VEHICLE),
        CustomerPhase.TO_VEHICLE to setOf(CustomerPhase.ENTERING_VEHICLE),
        CustomerPhase.ENTERING_VEHICLE to setOf(
            CustomerPhase.LEAVING, CustomerPhase.ARRIVING,
            CustomerPhase.TO_VEHICLE
        ),
        CustomerPhase.LEAVING to setOf(CustomerPhase.DONE),
        CustomerPhase.DONE to emptySet()
    )

    fun canAdvance(from: CustomerPhase, to: CustomerPhase): Boolean =
        from == to || allowed[from]?.contains(to) == true

    /** Majukan fase order bila sah; mengembalikan fase akhir. */
    fun advanceTo(order: CustomerOrder, to: CustomerPhase): CustomerPhase {
        if (canAdvance(order.phase, to)) order.phase = to
        return order.phase
    }

    /** Bubble penjelasan di kasir: keluhan + servis + estimasi biaya. */
    fun explainBubble(order: CustomerOrder): String =
        "${order.customerName}: \"${serviceComplaint(order.requestedService)} " +
            "(${order.vehicleModel}, ${order.requestedService.displayName}, " +
            "${order.severity.label}, estimasi ${fmtRp(order.totalPrice)})\""

    /** Bubble pembayaran di kasir setelah servis selesai. */
    fun payBubble(order: CustomerOrder): String =
        "${order.customerName}: \"Sudah selesai ya? Ini pembayarannya " +
            "${fmtRp(order.totalPrice)}. Terima kasih!\""

    /** Bubble saat duduk menunggu servis. */
    fun waitingBubble(order: CustomerOrder): String =
        "${order.customerName} duduk menunggu ${order.requestedService.displayName} selesai..."

    /**
     * Fase aman untuk memulihkan order dari save di tengah alur:
     * aktor dibangun ulang di titik yang masuk akal, tidak soft-lock.
     * Order aktif yang sedang diservis tetap IN_SERVICE (progress
     * dipertahankan); yang siap bayar berjalan lagi ke kasir.
     */
    fun restoredPhase(
        order: CustomerOrder,
        isActive: Boolean,
        queueIndex: Int = 0
    ): CustomerPhase = when {
        isActive && order.status == ServiceTaskStatus.IN_SERVICE -> CustomerPhase.IN_SERVICE
        isActive && order.status == ServiceTaskStatus.READY_FOR_PICKUP ->
            CustomerPhase.TO_CASHIER_PAY
        // v13 revisi: semua pelanggan antrean yang sudah menjelaskan
        // servis dipulihkan duduk menunggu; kendaraannya ditempatkan
        // manajer aktor di bay / petak parkir dalam sesuai urutan.
        // Yang belum menjelaskan masuk lagi dari jalan ke petaknya.
        order.phase.ordinal >= CustomerPhase.TO_SEAT.ordinal &&
            order.phase.ordinal <= CustomerPhase.IN_SERVICE.ordinal ->
            CustomerPhase.WAITING_SEATED
        else -> CustomerPhase.ARRIVING
    }
}
