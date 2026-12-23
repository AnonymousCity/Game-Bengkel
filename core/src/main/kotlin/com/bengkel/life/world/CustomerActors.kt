package com.bengkel.life.world

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Vector3
import com.bengkel.life.workshop.CustomerFlow
import com.bengkel.life.workshop.CustomerOrder
import com.bengkel.life.workshop.CustomerPhase
import com.bengkel.life.workshop.ServiceTaskStatus
import com.bengkel.life.workshop.VehicleType
import com.bengkel.life.world.assets.AssetBuilder
import com.bengkel.life.world.assets.AssetGroup
import com.bengkel.life.world.assets.AssetPart
import com.bengkel.life.world.assets.MobilAsset
import com.bengkel.life.world.assets.MobilType
import com.bengkel.life.world.assets.MotorAsset
import com.bengkel.life.world.assets.MotorType
import com.bengkel.life.world.assets.Palette
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.world.assets.RideGeometry
import com.bengkel.life.world.assets.WargaAsset
import com.badlogic.gdx.physics.bullet.dynamics.btRigidBody
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tata letak area pelanggan v10 (satu sumber kebenaran untuk dunia,
 * aktor, dan audit tes): meja kasir bengkel di kanan depan, ruang
 * tunggu berkursi di sepanjang dinding depan kanan, slot kendaraan
 * bay + antrean. Garasi awal kosong: tidak ada kendaraan pelanggan
 * sebelum order pertama datang.
 */
object CustomerLayout {
    /** Meja kasir bengkel (pusat), pelanggan berdiri di sisi baratnya. */
    val CASHIER_DESK = Vector3(9.9f, 0.10f, 6.2f)
    val CASHIER_STAND = Vector3(8.55f, 0.10f, 6.2f)
    val CASHIER_QUEUE = listOf(
        Vector3(7.35f, 0.10f, 6.2f),
        Vector3(6.25f, 0.10f, 6.2f),
        Vector3(5.15f, 0.10f, 6.2f)
    )

    /** Kursi tunggu menghadap ke dalam bengkel (-Z), dudukan 0,46 m. */
    val CHAIR_SEAT_Y = 0.46f
    // v14: 6 kursi untuk kapasitas maks 6 (dulu 5 kursi, pelanggan
    // ke-6 duduk berbagi kursi bertumpuk badan).
    val CHAIRS: List<Vector3> = (0 until 6).map { i ->
        Vector3(3.55f + i * 0.98f, 0.10f, 9.02f)
    }
    const val CHAIR_YAW = 180f

    /**
     * Slot kendaraan v13 revisi (semua DI DALAM bengkel):
     * 0 = bay servis utama, 6 = bay 2 WORKSHOP_LUAS, sisanya petak
     * parkir menunggu: 5 = kanan/timur tengah (x 7,8; bebas kasir,
     * kantin, balancer), 1-2 = barat, 7 = kanan/timur belakang
     * (petak tambahan WORKSHOP_LUAS; kompresor digeser ke pojok).
     * Slot 3-4 halaman lama tidak dipakai lagi: tidak ada kendaraan
     * pelanggan yang antre/parkir di luar bengkel.
     */
    data class Slot(val x: Float, val z: Float, val yaw: Float)
    // v14: petak barat 1-2 hidung ke BARAT (yaw -90), masuk maju
    // lurus dan keluar mundur. Dulu yaw 90 (hidung timur) padahal
    // rute masuk mendekat ke barat, sehingga kendaraan berputar
    // 168 derajat di tempat menyapu sekitarnya dan orang lama
    // tidak turun selama putaran.
    val SLOTS = listOf(
        Slot(0f, -2.5f, 180f),
        Slot(-7.4f, 6.6f, -90f),
        Slot(-7.4f, 1.6f, -90f),
        Slot(13.8f, 8.9f, 90f),
        Slot(-13.8f, 8.9f, 90f),
        Slot(7.8f, -0.6f, 180f),
        Slot(-6.75f, -3.7f, 180f),
        Slot(7.8f, -5.4f, 180f)
    )

    /** Petak parkir menunggu berurutan pengisian (kanan dulu). */
    fun parkingSlots(bay2Available: Boolean): List<Int> =
        if (bay2Available) listOf(5, 1, 2, 7) else listOf(5, 1, 2)

    /** Rute kendaraan masuk dari jalan utama (timur, lajur barat) ke slot. */
    fun entryPath(slot: Int): List<Vector3> = when (slot) {
        0 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(7f, 0f, 15.85f),
            // Masuk lewat celah pilar fasad kanan (pilar x -5,8/0/5,8)
            Vector3(2.5f, 0f, 12.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(0.8f, 0f, 5.2f), Vector3(0f, 0f, 3.5f), Vector3(0f, 0f, -2.5f)
        )
        1 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(4f, 0f, 15.85f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-4.4f, 0f, 7.4f), Vector3(-4.4f, 0f, 6.6f),
            Vector3(-7.4f, 0f, 6.6f)
        )
        2 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(4f, 0f, 15.85f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-3.6f, 0f, 4.8f), Vector3(-4.4f, 0f, 2.6f),
            Vector3(-4.4f, 0f, 1.6f), Vector3(-7.4f, 0f, 1.6f)
        )
        3 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(19f, 0f, 15.85f),
            Vector3(15.5f, 0f, 12.2f), Vector3(13.8f, 0f, 8.9f)
        )
        // Slot 5 timur-dalam: celah fasad kanan, koridor tengah-timur
        // (bebas antrean kasir z 6,2 dan scanner/lemari), parkir nose-utara.
        5 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(7f, 0f, 15.85f),
            Vector3(2.5f, 0f, 12.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(4.0f, 0f, 5.2f), Vector3(5.4f, 0f, 3.2f),
            Vector3(7.8f, 0f, 1.0f), Vector3(7.8f, 0f, -0.6f)
        )
        // Slot 6 bay 2: celah fasad kiri, koridor x -3,3 di timur slot
        // antrean barat, lalu belok masuk bay (bebas tiang lift bay 2).
        6 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(4f, 0f, 15.85f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-3.3f, 0f, 4.5f), Vector3(-3.3f, 0f, -0.8f),
            Vector3(-6.75f, 0f, -3.7f)
        )
        // Slot 7 timur-belakang: koridor x 5,5 di barat petak 5
        // (bebas kendaraan parkir di petak 5), lalu masuk petak.
        7 -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(7f, 0f, 15.85f),
            Vector3(2.5f, 0f, 12.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(4.0f, 0f, 5.2f), Vector3(5.5f, 0f, 1.0f),
            Vector3(5.5f, 0f, -3.6f), Vector3(7.8f, 0f, -5.4f)
        )
        else -> listOf(
            Vector3(46f, 0f, 15.85f), Vector3(-6f, 0f, 15.85f),
            Vector3(-11.5f, 0f, 12.2f), Vector3(-13.8f, 0f, 8.9f)
        )
    }

    /** Rute kendaraan keluar slot menuju jalan utama ke timur. */
    fun exitPath(slot: Int): List<Vector3> = when (slot) {
        0 -> listOf(
            Vector3(0f, 0f, 3.5f), Vector3(0.8f, 0f, 5.2f),
            Vector3(2.5f, 0f, 8.6f), Vector3(2.5f, 0f, 11.8f),
            Vector3(5f, 0f, 12.15f), Vector3(40f, 0f, 12.15f)
        )
        // Petak barat: mundur dulu ke koridor (segmen pertama
        // reverse, lihat exitReverseCount), baru maju keluar.
        1 -> listOf(
            Vector3(-3.6f, 0f, 6.6f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(2f, 0f, 12.15f),
            Vector3(40f, 0f, 12.15f)
        )
        2 -> listOf(
            Vector3(-3.8f, 0f, 1.6f), Vector3(-3.4f, 0f, 5.2f),
            Vector3(-2.9f, 0f, 8.6f), Vector3(-2.9f, 0f, 11.5f),
            Vector3(2f, 0f, 12.15f), Vector3(40f, 0f, 12.15f)
        )
        3 -> listOf(
            Vector3(15.5f, 0f, 12.15f), Vector3(40f, 0f, 12.15f)
        )
        5 -> listOf(
            Vector3(7.8f, 0f, 1.0f), Vector3(5.8f, 0f, 4.2f),
            Vector3(1.5f, 0f, 5.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(2.5f, 0f, 11.8f), Vector3(5f, 0f, 12.15f),
            Vector3(40f, 0f, 12.15f)
        )
        6 -> listOf(
            Vector3(-3.3f, 0f, -0.8f), Vector3(-3.3f, 0f, 4.5f),
            Vector3(-2.9f, 0f, 8.6f), Vector3(-2.9f, 0f, 11.5f),
            Vector3(2f, 0f, 12.15f), Vector3(40f, 0f, 12.15f)
        )
        7 -> listOf(
            Vector3(5.5f, 0f, -3.6f), Vector3(5.5f, 0f, 1.0f),
            Vector3(4.0f, 0f, 5.2f), Vector3(2.5f, 0f, 8.6f),
            Vector3(2.5f, 0f, 11.8f), Vector3(5f, 0f, 12.15f),
            Vector3(40f, 0f, 12.15f)
        )
        else -> listOf(
            Vector3(-11.5f, 0f, 12.15f), Vector3(40f, 0f, 12.15f)
        )
    }

    /** Jumlah waypoint pertama exitPath yang ditempuh mundur. */
    fun exitReverseCount(slot: Int): Int = if (slot == 1 || slot == 2) 1 else 0

    /** Jumlah waypoint pertama slotMovePath yang ditempuh mundur. */
    fun slotMoveReverseCount(from: Int, to: Int): Int =
        if (to == 0 && (from == 1 || from == 2)) 1 else 0

    /** Pindah antar slot antrean (kendaraan maju saat bay kosong). */
    fun slotMovePath(from: Int, to: Int): List<Vector3> {
        if (from == to) return emptyList()
        val target = SLOTS[to]
        return when {
            // Bay 2 (6) -> bay utama: keluar ke koridor x -3,3 dulu,
            // tidak memotong slot antrean barat / tiang lift.
            to == 0 && from == 6 -> listOf(
                Vector3(-3.3f, 0f, -0.8f), Vector3(-3.3f, 0f, 4.5f),
                Vector3(-3.2f, 0f, 6.8f), Vector3(0f, 0f, 6.2f),
                Vector3(0f, 0f, 3.5f), Vector3(target.x, 0f, target.z)
            )
            // Timur-dalam (5) -> bay utama lewat koridor tengah.
            to == 0 && from == 5 -> listOf(
                Vector3(7.8f, 0f, 1.0f), Vector3(5.8f, 0f, 4.2f),
                Vector3(1.5f, 0f, 5.6f), Vector3(0f, 0f, 3.5f),
                Vector3(target.x, 0f, target.z)
            )
            // Timur-belakang (7) -> bay utama lewat koridor x 5,5.
            to == 0 && from == 7 -> listOf(
                Vector3(5.5f, 0f, -3.6f), Vector3(5.5f, 0f, 1.0f),
                Vector3(4.0f, 0f, 5.2f), Vector3(1.5f, 0f, 5.6f),
                Vector3(0f, 0f, 3.5f), Vector3(target.x, 0f, target.z)
            )
            to == 0 && from == 1 -> listOf(
                Vector3(-3.6f, 0f, 6.6f), Vector3(-3.2f, 0f, 6.8f),
                Vector3(0f, 0f, 6.2f), Vector3(0f, 0f, 3.5f),
                Vector3(target.x, 0f, target.z)
            )
            to == 0 && from == 2 -> listOf(
                Vector3(-3.8f, 0f, 1.6f), Vector3(-3.4f, 0f, 5.2f),
                Vector3(-3.2f, 0f, 6.8f), Vector3(0f, 0f, 6.2f),
                Vector3(0f, 0f, 3.5f), Vector3(target.x, 0f, target.z)
            )
            to == 0 -> listOf(
                Vector3(-3.2f, 0f, 6.8f), Vector3(0f, 0f, 6.2f),
                Vector3(0f, 0f, 3.5f), Vector3(target.x, 0f, target.z)
            )
            // Bay 2 -> slot timur-dalam / halaman / antrean barat.
            from == 6 && to == 5 -> listOf(
                Vector3(-3.3f, 0f, -0.8f), Vector3(-3.3f, 0f, 3.6f),
                Vector3(0.5f, 0f, 5.6f), Vector3(5.8f, 0f, 4.2f),
                Vector3(7.8f, 0f, 1.0f), Vector3(target.x, 0f, target.z)
            )
            from == 6 && (to == 3 || to == 4) -> listOf(
                Vector3(-3.3f, 0f, -0.8f), Vector3(-3.3f, 0f, 4.5f),
                Vector3(-2.9f, 0f, 8.6f), Vector3(-2.9f, 0f, 11.5f),
                Vector3(if (to == 3) 11.5f else -11.5f, 0f, 12.2f),
                Vector3(target.x, 0f, target.z)
            )
            from == 6 -> listOf(
                Vector3(-3.3f, 0f, -0.8f), Vector3(-3.4f, 0f, 5.2f),
                Vector3(target.x, 0f, target.z)
            )
            // Timur-dalam -> halaman / antrean barat, lewat celah fasad
            // kanan atau koridor tengah (bebas antrean kasir).
            from == 5 && (to == 3 || to == 4) -> listOf(
                Vector3(7.8f, 0f, 1.0f), Vector3(5.8f, 0f, 4.2f),
                Vector3(1.5f, 0f, 5.6f), Vector3(2.5f, 0f, 8.6f),
                Vector3(2.9f, 0f, 11.0f),
                Vector3(if (to == 3) 11.5f else -11.5f, 0f, 12.2f),
                Vector3(target.x, 0f, target.z)
            )
            from == 5 -> listOf(
                Vector3(7.8f, 0f, 1.0f), Vector3(5.8f, 0f, 4.2f),
                Vector3(1.5f, 0f, 5.6f), Vector3(-3.4f, 0f, 5.2f),
                Vector3(target.x, 0f, target.z)
            )
            from == 3 || from == 4 -> entryPath(to).drop(1)
            else -> listOf(
                Vector3(-3.4f, 0f, 5.2f), Vector3(target.x, 0f, target.z)
            )
        }
    }

    /** Titik turun di samping pintu pengemudi (kanan, setir kanan). */
    fun doorPoint(
        slot: Int, vehicleType: VehicleType, mobilType: MobilType? = null
    ): Vector3 {
        val s = SLOTS[slot]
        val side = if (vehicleType == VehicleType.MOBIL) 1.55f else 0.85f
        val rad = Math.toRadians(s.yaw.toDouble())
        // lokal +X (sisi pengemudi) -> dunia; sejajar kursi sopir
        val lx = side
        val lz = if (vehicleType == VehicleType.MOBIL) {
            MobilAsset.driverHip(mobilType ?: MobilType.SEDAN).z + 0.10f
        } else -0.05f
        return Vector3(
            s.x + (lx * cos(rad) + lz * sin(rad)).toFloat(),
            0.10f,
            s.z + (-lx * sin(rad) + lz * cos(rad)).toFloat()
        )
    }

    /** Jalur jalan kaki pelanggan dari pintu kendaraan ke titik tujuan. */
    fun walkPath(fromSlot: Int, to: Vector3): List<Vector3> {
        val startHub = when (fromSlot) {
            // Pintu pengemudi bay di sisi barat (setir kanan, hidung ke
            // dinding belakang): keluar, memutari buritan, ke kasir.
            0 -> listOf(
                Vector3(-2.9f, 0f, -0.2f), Vector3(-2.9f, 0f, 2.6f),
                Vector3(0f, 0f, 6.3f), Vector3(5.2f, 0f, 6.2f)
            )
            // Pintu petak barat di sisi utara kendaraan (hidung barat,
            // setir kanan): jalan ke timur di utara mobilnya sendiri,
            // tidak menembus bodi (dulu jalur petak 2 memotong AABB
            // mobilnya sendiri sepanjang 2 m).
            1 -> listOf(
                Vector3(-5.0f, 0f, 8.15f), Vector3(0f, 0f, 7.6f),
                Vector3(5.2f, 0f, 6.2f)
            )
            2 -> listOf(
                Vector3(-4.2f, 0f, 3.15f), Vector3(-3.4f, 0f, 5.6f),
                Vector3(0f, 0f, 6.1f), Vector3(5.2f, 0f, 6.2f)
            )
            // Slot jalan: lewat trotoar lalu celah pintu masuk, tidak
            // menembus dinding samping / rolling door.
            3 -> listOf(
                Vector3(13.4f, 0f, 11.2f), Vector3(2.9f, 0f, 11.0f),
                Vector3(2.9f, 0f, 8.6f), Vector3(5.5f, 0f, 7.4f)
            )
            // Slot 5: pintu di sisi barat kendaraan, jalan ke koridor kasir.
            5 -> listOf(
                Vector3(5.6f, 0f, 2.8f), Vector3(5.2f, 0f, 6.2f)
            )
            // Slot 7: pintu barat, koridor x 5,2 ke kasir.
            7 -> listOf(
                Vector3(5.6f, 0f, -3.8f), Vector3(5.2f, 0f, 1.0f),
                Vector3(5.2f, 0f, 6.2f)
            )
            // Slot 6 bay 2: pintu barat, memutari buritan ke timur slot
            // antrean barat, lalu koridor tengah ke kasir.
            6 -> listOf(
                Vector3(-8.3f, 0f, -0.9f), Vector3(-4.2f, 0f, -0.9f),
                Vector3(-4.2f, 0f, 2.6f), Vector3(0f, 0f, 5.6f),
                Vector3(5.2f, 0f, 6.2f)
            )
            else -> listOf(
                Vector3(-13.4f, 0f, 11.2f), Vector3(-2.9f, 0f, 11.0f),
                Vector3(-2.9f, 0f, 8.6f), Vector3(2f, 0f, 7.8f)
            )
        }
        return startHub + Vector3(to.x, 0f, to.z)
    }
}

/** Penggerak waypoint sederhana: maju, yaw halus, tanpa alokasi per frame. */
private class WaypointMover {
    val path = mutableListOf<Vector3>()
    var index = 0
    var speed = 1.4f
    var finalYaw: Float? = null
    /** Waypoint pertama sebanyak ini ditempuh mundur (parkir mundur v14). */
    var reverseUntil: Int = 0
    val active: Boolean get() = index < path.size
    val reversing: Boolean get() = active && index < reverseUntil

    fun setPath(
        points: List<Vector3>, speed: Float, finalYaw: Float? = null,
        reverseUntil: Int = 0
    ) {
        path.clear(); path.addAll(points); index = 0
        this.speed = speed; this.finalYaw = finalYaw
        this.reverseUntil = reverseUntil
    }

    fun clear() { path.clear(); index = 0 }

    /**
     * Majukan [group] sepanjang path. Mengembalikan kecepatan gerak
     * sesaat (untuk ayunan kaki/putaran roda), 0 bila sudah sampai.
     */
    fun update(group: AssetGroup, delta: Float, turnRate: Float = 160f): Float {
        if (!active) {
            finalYaw?.let { group.yawDeg = approachYaw(group.yawDeg, it, turnRate * delta) }
            return 0f
        }
        val target = path[index]
        val dx = target.x - group.position.x
        val dz = target.z - group.position.z
        val dist = sqrt(dx * dx + dz * dz)
        val step = speed * delta
        if (dist <= step.coerceAtLeast(0.02f)) {
            group.position.x = target.x
            group.position.z = target.z
            index++
            return if (active) signedSpeed() else 0f
        }
        var desiredYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
        if (reversing) desiredYaw += 180f
        group.yawDeg = approachYaw(group.yawDeg, desiredYaw, turnRate * delta)
        group.position.x += dx / dist * step
        group.position.z += dz / dist * step
        return signedSpeed()
    }

    /** Kecepatan bertanda: negatif saat mundur (roda berputar balik). */
    private fun signedSpeed(): Float = if (reversing) -speed else speed

    companion object {
        fun approachYaw(current: Float, target: Float, maxStep: Float): Float {
            var diff = (target - current) % 360f
            if (diff > 180f) diff -= 360f
            if (diff < -180f) diff += 360f
            return current + diff.coerceIn(-maxStep, maxStep)
        }
    }
}

private class CustomerActor(
    val order: CustomerOrder,
    val vehicle: AssetGroup,
    val person: AssetGroup,
    val door: AssetGroup?
) {
    /** Slot di dalam bengkel (0 bay / 6 bay 2 / petak parkir); -1 = belum dapat petak. */
    var slot: Int = -1
    /** Sedang pindah petak parkir/bay 2 -> bay utama (mengemudi sendiri). */
    var repositioning: Boolean = false
    var repositionFrom: Int = -1
    /** Restore duduk: kendaraan ditempatkan langsung di petaknya. */
    var restoredSeated: Boolean = false
    /** Tidak ada kendaraan lain yang sedang bergerak di dalam. */
    var movementClear: Boolean = true
    var idleAccum: Float = 0f
    var chairIndex: Int = -1
    /** Geser duduk bila kursi berbagi (pelanggan ke-6). */
    var seatOffsetX: Float = 0f
    var timer: Float = 0f
    var doorOpen: Float = 0f
    var wheelSpin: Float = 0f
    var liftY: Float = 0f
    var unpaidLeave: Boolean = false
    var restored: Boolean = false
    val vehicleMover = WaypointMover()
    val personMover = WaypointMover()
    var personVisible: Boolean = false
    var mobilType: MobilType? = null
    /** Collider Bullet kendaraan (pemain tidak menembus kendaraan). */
    var collider: btRigidBody? = null
    var colliderX: Float = Float.NaN
    var colliderZ: Float = Float.NaN
    var colliderYaw: Float = Float.NaN
    /** Indeks antre kasir yang diklaim (tidak bertumpuk). */
    var cashierQueueIndex: Int = -1
    // Watchdog anti-macet v14: fase + waktu tanpa kemajuan posisi.
    var watchdogPhase: CustomerPhase? = null
    var phaseTime: Float = 0f
    var progressTime: Float = 0f
    val lastProgressPos = Vector3(Float.NaN, 0f, Float.NaN)
    var obstacleBlocked: Boolean = false
}

/**
 * Aktor fisik pelanggan v10: satu kendaraan + satu orang per order.
 * Menggerakkan fase [CustomerPhase] order mengikuti waypoint aman:
 * masuk dari jalan, turun, kasir (jelaskan), duduk menunggu, servis
 * (lift naik + percikan alat), kasir (bayar), kembali, pergi.
 *
 * Biaya: maks 6 aktor (WORKSHOP_LUAS; 4 tanpa upgrade),
 * grup dinamis biasa dengan LOD
 * v8; tidak ada aktor sama sekali sebelum pelanggan pertama datang
 * (garasi awal kosong).
 */
private val SERVICE_BAY_TARGET =
    InteractableTarget("service_bay", "Kendaraan Servis", InteractableKind.SERVICE_VEHICLE)

class CustomerActorManager(
    private val assets: AssetBuilder,
    private val dynamicGroups: MutableList<AssetGroup>,
    private val dynamicLightParts: MutableList<AssetPart>,
    private val physics: BulletPhysicsWorld? = null
) {
    /**
     * Posisi orang di luar aktor (pemain) dan kendaraan lalu lintas
     * kota, diisi WorkshopWorld3D tiap frame: kendaraan pelanggan
     * berhenti bila ada yang tepat di depannya, tidak menembus orang.
     */
    var obstaclePerson: Vector3? = null
    val obstacleVehicles = mutableListOf<Pair<Vector3, Float>>()
    private val actors = LinkedHashMap<Int, CustomerActor>()
    private val chairOwners = IntArray(CustomerLayout.CHAIRS.size) { -1 }
    private var cashierOwnerId: Int = -1
    private var elapsed: Float = 0f

    /** Bay 2 (WORKSHOP_LUAS) terbeli: dua kendaraan boleh di dalam. */
    var bay2Available: Boolean = false

    /** Id pelanggan yang kendaraannya selesai keluar (gerbang v13). */
    private val exitedIds = mutableListOf<Int>()
    fun consumeExitedIds(): List<Int> {
        val out = exitedIds.toList(); exitedIds.clear(); return out
    }

    // Efek servis: percikan + kunci inggris berputar di sisi kendaraan.
    private val sparkGroup: AssetGroup
    private val wrenchGroup: AssetGroup

    init {
        sparkGroup = AssetGroup()
        val sparkColors = listOf(
            Color(1f, 0.80f, 0.25f, 1f), Color(1f, 0.55f, 0.15f, 1f),
            Color(1f, 0.95f, 0.60f, 1f)
        )
        for (i in 0 until 10) {
            val a = i * 36f
            assets.box(
                sparkGroup, 0.035f, 0.035f, 0.16f,
                cos(Math.toRadians(a.toDouble())).toFloat() * 0.22f,
                sin(Math.toRadians((a * 2).toDouble())).toFloat() * 0.12f,
                sin(Math.toRadians(a.toDouble())).toFloat() * 0.22f,
                sparkColors[i % sparkColors.size], ry = a, emissive = true, unique = true
            )
        }
        sparkGroup.scaleFactor = 0.001f
        sparkGroup.place(0f, -5f, 0f)
        dynamicGroups.add(sparkGroup)

        wrenchGroup = AssetGroup()
        assets.cylinder(wrenchGroup, 0.035f, 0.42f, 0f, 0f, 0f, Palette.CHROME, rz = 90f)
        assets.sphere(wrenchGroup, 0.085f, 0.24f, 0f, 0f, Palette.STEEL_DARK, sx = 1f, sy = 1f, sz = 0.45f)
        assets.box(wrenchGroup, 0.10f, 0.05f, 0.05f, -0.24f, 0f, 0f, Palette.ORANGE)
        wrenchGroup.scaleFactor = 0.001f
        wrenchGroup.place(0f, -5f, 0f)
        dynamicGroups.add(wrenchGroup)
    }

    val actorCount: Int get() = actors.size

    fun actorPosition(orderId: Int): Vector3? =
        actors[orderId]?.person?.position?.let { Vector3(it) }

    fun vehiclePosition(orderId: Int): Vector3? =
        actors[orderId]?.vehicle?.position?.let { Vector3(it) }

    fun vehicleYaw(orderId: Int): Float? = actors[orderId]?.vehicle?.yawDeg
    fun personPoseRide(orderId: Int): Float = actors[orderId]?.person?.poseRide ?: 0f

    /** Bubble teks yang sedang diucapkan pelanggan ini, bila ada. */
    fun bubbleText(order: CustomerOrder): String? = when (order.phase) {
        CustomerPhase.AT_CASHIER_EXPLAIN -> CustomerFlow.explainBubble(order)
        CustomerPhase.AT_CASHIER_PAY -> CustomerFlow.payBubble(order)
        CustomerPhase.WAITING_SEATED, CustomerPhase.IN_SERVICE ->
            CustomerFlow.waitingBubble(order)
        else -> null
    }

    private fun adultLook(order: CustomerOrder): com.bengkel.life.world.assets.WargaLook {
        val presets = WargaAsset.presets()
        val femaleNames = setOf("Sari", "Rina", "Dewi", "Maya", "Putri", "Ayu", "Fitri", "Nina")
        val adultIndices = if (order.customerName in femaleNames) {
            listOf(3, 4, 7, 10, 13, 15)
        } else {
            listOf(0, 1, 2, 5, 8, 9, 11, 12, 14, 16)
        }
        val idx = adultIndices[abs(order.customerName.hashCode() + order.id * 7) % adultIndices.size]
        return presets[idx]
    }

    private fun createActor(order: CustomerOrder): CustomerActor {
        val vehicle: AssetGroup
        var door: AssetGroup? = null
        if (order.vehicleType == VehicleType.MOBIL) {
            val type = when {
                order.vehicleModel.contains("Hatchback", true) -> MobilType.HATCHBACK
                order.vehicleModel.contains("MPV", true) -> MobilType.MPV
                order.vehicleModel.contains("Pickup", true) -> MobilType.PICKUP
                else -> MobilType.SEDAN
            }
            vehicle = MobilAsset.create(
                assets, type, order.paintColor, uniqueBody = true, doorOpening = true
            ).group
            // Pintu pengemudi terpisah (engsel di depan) yang membuka
            // KE LUAR saat pelanggan turun/masuk (v14: dulu membuka ke
            // dalam menembus bodi). Engsel sejajar depan kursi sopir.
            val d = AssetGroup()
            assets.box(d, 0.06f, 0.62f, 0.98f, 0f, 0.62f, -0.49f, order.paintColor, gloss = true)
            assets.box(d, 0.05f, 0.42f, 0.88f, 0f, 1.12f, -0.49f, Palette.GLASS,
                gloss = true, alpha = 0.55f)
            assets.box(d, 0.05f, 0.05f, 0.22f, 0.03f, 0.82f, -0.82f, Palette.CHROME)
            door = d
            dynamicGroups.add(d)
        } else {
            val type = if (order.vehicleModel.contains("Bebek", true) ||
                order.vehicleModel.contains("Sport", true)
            ) MotorType.BEBEK else MotorType.MATIC
            vehicle = MotorAsset.create(assets, type, order.paintColor, rider = null)
        }
        dynamicGroups.add(vehicle)
        dynamicLightParts.addAll(vehicle.parts.filter { it.lightKind == 1 || it.lightKind == 2 })

        val person = WargaAsset.create(assets, adultLook(order))
        person.scaleFactor = 0.001f
        dynamicGroups.add(person)

        val actor = CustomerActor(order, vehicle, person, door)
        if (order.vehicleType == VehicleType.MOBIL) {
            actor.mobilType = when {
                order.vehicleModel.contains("Hatchback", true) -> MobilType.HATCHBACK
                order.vehicleModel.contains("MPV", true) -> MobilType.MPV
                order.vehicleModel.contains("Pickup", true) -> MobilType.PICKUP
                else -> MobilType.SEDAN
            }
        }
        // Collider kendaraan: pemain tidak berjalan menembus mobil/
        // motor pelanggan (parkir, di bay, maupun bergerak).
        physics?.let { phys ->
            val half = if (order.vehicleType == VehicleType.MOBIL) {
                Vector3(0.92f, 0.85f, 2.16f)
            } else {
                Vector3(0.34f, 0.65f, 0.95f)
            }
            actor.collider = phys.addMovableBox(half, Vector3(54f, -10f, 15.85f))
        }
        actors[order.id] = actor
        placeRestored(actor)
        return actor
    }

    /** Posisikan aktor baru sesuai fase order (spawn baru / restore save). */
    private fun placeRestored(actor: CustomerActor) {
        val order = actor.order
        when (order.phase) {
            CustomerPhase.WAITING_SEATED, CustomerPhase.IN_SERVICE,
            CustomerPhase.TO_CASHIER_PAY -> {
                // Sudah menjelaskan servis: orang duduk menunggu,
                // kendaraan ditempatkan update() di bay/petak sesuai
                // urutan FIFO (tidak menumpuk di satu titik).
                actor.restoredSeated = true
                actor.vehicle.scaleFactor = 0.001f
                actor.vehicle.place(54f, 0.10f, 15.85f, -90f)
                seatPerson(actor, instant = true)
                if (order.phase == CustomerPhase.TO_CASHIER_PAY) actor.timer = 0f
            }
            else -> {
                // Baru datang / belum menjelaskan: ditahan tak terlihat
                // sampai petak bebas dan jalur masuk kosong, lalu masuk
                // satu per satu. Tidak ada deretan antre di luar.
                order.phase = CustomerPhase.ARRIVING
                actor.vehicle.scaleFactor = 0.001f
                actor.vehicle.place(54f, 0.10f, 15.85f, -90f)
                actor.personVisible = false
                actor.person.scaleFactor = 0.001f
            }
        }
        actor.restored = true
        updateDoor(actor)
    }

    /**
     * Orang duduk TERLIHAT di kendaraannya selama kendaraan bergerak/
     * parkir antre, dengan pose berkendara v14: badan condong, tangan
     * tepat di grip stang / lingkar setir (IK WargaAsset), kaki di
     * footstep/pedal, pinggul di permukaan jok/kursi sopir. Dulu
     * pose duduk kursi: tangan di pangkuan (kadang pegang HP/gelas),
     * badan tegak, pinggul tenggelam ke jok, kaki menembus bodi.
     * [blend] 0..1 untuk transisi naik/turun kendaraan.
     */
    private fun ridePerson(actor: CustomerActor, blend: Float = 1f) {
        val v = actor.vehicle
        val isCar = actor.order.vehicleType == VehicleType.MOBIL
        val hip = if (isCar) {
            MobilAsset.driverHip(actor.mobilType ?: MobilType.SEDAN)
        } else {
            RideGeometry.MOTOR_HIP
        }
        val pitch = (if (isCar) RideGeometry.CAR_PITCH else RideGeometry.MOTOR_PITCH) * blend
        // Asal grup orang relatif kendaraan: pinggul tepat di [hip]
        // walau badan condong sebesar pitch (rotasi X grup).
        val pitchRad = Math.toRadians(pitch.toDouble())
        val originLocal = Vector3(
            hip.x,
            hip.y - actor.person.hipHeight * cos(pitchRad).toFloat(),
            hip.z - actor.person.hipHeight * sin(pitchRad).toFloat()
        )
        val rad = Math.toRadians(v.yawDeg.toDouble())
        actor.personVisible = true
        actor.person.scaleFactor = 1f
        actor.person.poseSit = 1f
        actor.person.rideType = if (isCar) 2 else 1
        actor.person.poseRide = blend
        actor.person.pitchDeg = pitch
        actor.person.position.set(
            v.position.x + (originLocal.x * cos(rad) + originLocal.z * sin(rad)).toFloat(),
            v.position.y + originLocal.y,
            v.position.z + (-originLocal.x * sin(rad) + originLocal.z * cos(rad)).toFloat()
        )
        actor.person.yawDeg = v.yawDeg
        actor.person.update(elapsed, 0f, 0f)
    }

    /**
     * Transisi turun/naik kendaraan tanpa teleport menembus pintu:
     * [blend] 1 = duduk berkendara penuh, 0 = berdiri di titik pintu.
     * Posisi digeser antara kursi dan titik pintu mengikuti blend.
     */
    private fun rideTransition(actor: CustomerActor, blend: Float) {
        val door = CustomerLayout.doorPoint(
            actor.slot.coerceAtLeast(0), actor.order.vehicleType, actor.mobilType
        )
        // Posisi duduk dihitung ridePerson; simpan lalu campur ke pintu.
        ridePerson(actor, blend)
        val t = 1f - blend
        if (t > 0f) {
            actor.person.position.x += (door.x - actor.person.position.x) * t
            actor.person.position.z += (door.z - actor.person.position.z) * t
            actor.person.position.y += (0.10f - actor.person.position.y) * t
            // Menghadap keluar kendaraan saat berdiri di pintu.
            val doorYaw = CustomerLayout.SLOTS[actor.slot.coerceAtLeast(0)].yaw + 90f
            actor.person.yawDeg = WaypointMover.approachYaw(
                actor.person.yawDeg, doorYaw, 360f * t
            )
            actor.person.update(elapsed, 0f, 0f)
        }
    }

    /** Keadaan kendaraan pelanggan untuk lalu lintas kota menghindar. */
    fun vehicleStates(): List<Pair<Vector3, Float>> =
        actors.values.filter { it.vehicle.scaleFactor > 0.5f }
            .map { Vector3(it.vehicle.position) to it.vehicle.yawDeg }

    private fun showPersonAt(actor: CustomerActor, pos: Vector3, yaw: Float) {
        actor.personVisible = true
        actor.person.scaleFactor = 1f
        actor.person.poseSit = 0f
        actor.person.poseRide = 0f
        actor.person.pitchDeg = 0f
        actor.person.place(pos.x, 0.10f, pos.z, yaw)
    }

    private fun claimChair(actor: CustomerActor): Int {
        if (actor.chairIndex >= 0) return actor.chairIndex
        val free = chairOwners.indexOfFirst { it == -1 }
        // Kursi 6 = kapasitas maks; berbagi hanya untuk overflow
        // restore save lama, dengan geser duduk 0,30 m.
        val idx = if (free >= 0) free else actor.slot % chairOwners.size
        actor.seatOffsetX = if (free >= 0) 0f else 0.30f
        if (free >= 0) chairOwners[idx] = actor.order.id
        actor.chairIndex = idx
        return idx
    }

    private fun releaseChair(actor: CustomerActor) {
        if (actor.chairIndex >= 0 && chairOwners[actor.chairIndex] == actor.order.id) {
            chairOwners[actor.chairIndex] = -1
        }
        actor.chairIndex = -1
    }

    private fun seatPerson(actor: CustomerActor, instant: Boolean) {
        val chair = CustomerLayout.CHAIRS[claimChair(actor)]
        actor.personVisible = true
        actor.person.scaleFactor = 1f
        actor.person.poseRide = 0f
        actor.person.pitchDeg = 0f
        actor.person.poseSit = if (instant) 1f else actor.person.poseSit
        // Pinggul turun ke dudukan: asal grup di bawah lantai sebesar
        // selisih tinggi pinggul berdiri (0,92) dan dudukan (0,46).
        val sitY = 0.10f + CustomerLayout.CHAIR_SEAT_Y - actor.person.hipHeight
        actor.person.position.set(chair.x + actor.seatOffsetX, if (instant) sitY else actor.person.position.y, chair.z)
        actor.person.yawDeg = CustomerLayout.CHAIR_YAW
        actor.person.update(elapsed, 0f, 0f)
    }

    private fun vehicleSpeed(actor: CustomerActor, inside: Boolean): Float =
        if (inside) 2.8f else 7.5f

    private fun updateDoor(actor: CustomerActor) {
        val door = actor.door ?: return
        val v = actor.vehicle
        val rad = Math.toRadians(v.yawDeg.toDouble())
        // Engsel pintu pengemudi: lokal x +0,92, z di depan kursi sopir
        val lx = 0.92f
        val lz = MobilAsset.driverHip(actor.mobilType ?: MobilType.SEDAN).z + 0.77f
        door.position.set(
            v.position.x + (lx * cos(rad) + lz * sin(rad)).toFloat(),
            v.position.y,
            v.position.z + (-lx * sin(rad) + lz * cos(rad)).toFloat()
        )
        // Membuka KE LUAR (v14: tanda lama mengayun pintu ke dalam
        // menembus bodi/kabin).
        door.yawDeg = v.yawDeg - actor.doorOpen * 58f
        door.scaleFactor = v.scaleFactor
        door.update(elapsed, 0f, 0f)
    }

    private fun removeActor(actor: CustomerActor) {
        actor.collider?.let { physics?.removeBody(it) }
        actor.collider = null
        releaseChair(actor)
        if (cashierOwnerId == actor.order.id) cashierOwnerId = -1
        dynamicGroups.remove(actor.vehicle)
        dynamicGroups.remove(actor.person)
        actor.door?.let { dynamicGroups.remove(it) }
        dynamicLightParts.removeAll(actor.vehicle.parts.toSet())
        actors.remove(actor.order.id)
    }

    /**
     * Sinkronkan aktor dengan daftar order (terdepan dulu: aktif lalu
     * antrean) dan majukan semua fase. Dipanggil tiap frame gameplay.
     *
     * v13 revisi FIFO + parkir dalam: pelanggan masuk satu per satu
     * ke bay (terdepan), bay 2 (kedua, bila terbeli), atau petak
     * parkir kosong berikutnya; turun, ke kasir, duduk menunggu.
     * Saat bay bebas dan kendaraan sebelumnya sudah keluar, giliran
     * terdepan bangkit dan mengemudi dari petaknya ke bay. Hanya satu
     * kendaraan bergerak di dalam bengkel pada satu waktu. Petak
     * penuh = aktor ditahan tak terlihat (spawn logika juga ditahan
     * kapasitas), tidak ada antrean kendaraan di luar.
     */
    fun update(
        delta: Float,
        orderedOrders: List<CustomerOrder>,
        activeOrder: CustomerOrder?
    ) {
        val dt = delta.coerceIn(0f, 0.05f)
        elapsed += dt
        val knownIds = orderedOrders.map { it.id }.toSet()

        // Penghalang keluar: aktor yang sudah tidak di daftar order
        // (sudah bayar / kesabaran habis) tetapi kendaraannya belum
        // selesai keluar. Selama ada, bay belum boleh diisi lagi.
        val exitBlocker = actors.values.any {
            it.order.id !in knownIds && it.order.phase != CustomerPhase.DONE &&
                it.slot >= 0
        }
        fun occupiedSlots(): Set<Int> = actors.values
            .filter { it.slot >= 0 && it.order.phase != CustomerPhase.DONE }
            .map { it.slot }.toSet()
        fun anyVehicleMoving(except: CustomerActor? = null): Boolean =
            actors.values.any { it !== except && it.vehicleMover.active }

        // Pemilik kasir/kursi basi dibersihkan proaktif (v14): pemilik
        // yang aktornya hilang atau fasenya sudah bukan fase kasir
        // tidak boleh mengunci antrean kasir selamanya.
        val cashierOwner = actors[cashierOwnerId]
        if (cashierOwnerId != -1 && (cashierOwner == null || cashierOwner.order.phase !in
                setOf(
                    CustomerPhase.TO_CASHIER_EXPLAIN, CustomerPhase.AT_CASHIER_EXPLAIN,
                    CustomerPhase.TO_CASHIER_PAY, CustomerPhase.AT_CASHIER_PAY
                ))
        ) {
            cashierOwnerId = -1
        }
        for (i in chairOwners.indices) {
            val owner = actors[chairOwners[i]]
            if (chairOwners[i] != -1 && (owner == null || owner.order.phase in
                    setOf(
                        CustomerPhase.LEAVING, CustomerPhase.DONE,
                        CustomerPhase.ARRIVING, CustomerPhase.EXITING_VEHICLE
                    ))
            ) {
                chairOwners[i] = -1
                owner?.chairIndex = -1
            }
        }

        orderedOrders.forEachIndexed { index, order ->
            val actor = actors[order.id] ?: createActor(order)
            actor.movementClear = !anyVehicleMoving(actor)

            if (actor.slot < 0) {
                val occupied = occupiedSlots()
                val parking = CustomerLayout.parkingSlots(bay2Available)
                val desired = when {
                    // Order aktif hasil restore selalu ke bay utama
                    // (v14: dulu ditempatkan di petak parkir, servis
                    // berjalan di tempat salah).
                    order === activeOrder && 0 !in occupied -> 0
                    activeOrder == null && index == 0 && !exitBlocker && 0 !in occupied -> 0
                    // Bay 2 untuk pelanggan kedua, atau siapa pun bila
                    // petak parkir penuh (v14: upgrade WORKSHOP_LUAS di
                    // tengah antrean tidak lagi menyisakan bay 2 kosong
                    // permanen sementara pelanggan ke-6 tak terlihat).
                    bay2Available && 6 !in occupied &&
                        (index == 1 || parking.all { it in occupied }) -> 6
                    else -> parking.firstOrNull { it !in occupied }
                }
                if (desired != null) {
                    if (actor.restoredSeated) {
                        actor.slot = desired
                        val slot = CustomerLayout.SLOTS[desired]
                        actor.vehicle.scaleFactor = 1f
                        actor.vehicle.place(slot.x, 0.10f, slot.z, slot.yaw)
                        order.vehicleInBay = desired == 0
                        updateDoor(actor)
                    } else if (order.phase == CustomerPhase.ARRIVING &&
                        !anyVehicleMoving(actor)
                    ) {
                        // Masuk satu per satu dari jalan ke petaknya.
                        actor.slot = desired
                        val path = CustomerLayout.entryPath(desired)
                        val start = path.first()
                        actor.vehicle.scaleFactor = 1f
                        actor.vehicle.place(start.x, 0.10f, start.z, -90f)
                        actor.vehicleMover.setPath(
                            path.drop(1), vehicleSpeed(actor, inside = false),
                            CustomerLayout.SLOTS[desired].yaw
                        )
                        ridePerson(actor)
                    }
                }
            }

            // Giliran terdepan pindah parkir/bay2 -> bay utama setelah
            // kendaraan sebelumnya benar-benar keluar (gerbang keluar).
            if (activeOrder == null && index == 0 && actor.slot > 0 &&
                !exitBlocker && !anyVehicleMoving(actor) &&
                order.phase == CustomerPhase.WAITING_SEATED && !actor.repositioning
            ) {
                actor.repositioning = true
                actor.repositionFrom = actor.slot
                order.vehicleInBay = false
                CustomerFlow.advanceTo(order, CustomerPhase.TO_VEHICLE)
                actor.timer = 0f
            }
        }

        // Order yang hilang dari daftar (sudah bayar / kesabaran habis):
        // aktornya menyelesaikan jalan pulang tertib dari petaknya.
        for (actor in actors.values.toList()) {
            if (actor.order.id !in knownIds) {
                actor.movementClear = !anyVehicleMoving(actor)
                when (actor.order.phase) {
                    CustomerPhase.DONE -> {
                        exitedIds += actor.order.id
                        removeActor(actor)
                    }
                    CustomerPhase.ARRIVING -> {
                        if (actor.slot < 0) {
                            // Belum sempat masuk: hilang tanpa jejak.
                            exitedIds += actor.order.id
                            removeActor(actor)
                        } else {
                            // Selesaikan parkir dulu, lalu pulang.
                            actor.unpaidLeave = true
                            updateActor(actor, dt, activeOrder)
                        }
                    }
                    CustomerPhase.TO_VEHICLE, CustomerPhase.ENTERING_VEHICLE,
                    CustomerPhase.LEAVING, CustomerPhase.EXITING_VEHICLE ->
                        updateActor(actor, dt, activeOrder)
                    else -> {
                        // Pergi tanpa servis dari dalam (kesabaran habis
                        // saat duduk parkir menunggu / di kasir).
                        actor.unpaidLeave = true
                        if (cashierOwnerId == actor.order.id) cashierOwnerId = -1
                        actor.order.phase = CustomerPhase.TO_VEHICLE
                        actor.timer = 0f
                        updateActor(actor, dt, activeOrder)
                    }
                }
            }
        }

        for (actor in actors.values.toList()) {
            if (actor.order.id in knownIds) {
                actor.movementClear = !anyVehicleMoving(actor)
                updateActor(actor, dt, activeOrder)
            }
        }

        updateServiceFx(activeOrder)
    }

    private fun walkTo(actor: CustomerActor, target: Vector3, fromSlot: Int = actor.slot) {
        actor.personMover.setPath(
            CustomerLayout.walkPath(fromSlot, target), 1.8f, null
        )
    }

    private fun walkDirect(actor: CustomerActor, points: List<Vector3>, finalYaw: Float? = null) {
        actor.personMover.setPath(points, 1.8f, finalYaw)
    }

    private fun updateActor(actor: CustomerActor, dt: Float, activeOrder: CustomerOrder?) {
        val order = actor.order
        actor.timer -= dt

        // Kendaraan yang sedang bergerak (masuk / pindah slot / keluar).
        // Berhenti bila ada orang/kendaraan kota tepat di depannya
        // (v14: dulu kendaraan berjalan menembus pelanggan lain yang
        // menyeberang koridor, pemain, dan lalu lintas kota).
        actor.obstacleBlocked = actor.vehicleMover.active && obstacleAhead(actor)
        if (actor.vehicleMover.active && !actor.obstacleBlocked) {
            val inside = actor.vehicle.position.z < 11f
            actor.vehicleMover.speed = vehicleSpeed(actor, inside) *
                if (actor.vehicleMover.reversing) 0.55f else 1f
            val moved = actor.vehicleMover.update(actor.vehicle, dt, turnRate = 95f)
            actor.wheelSpin = (actor.wheelSpin + moved * dt / 0.34f * 57.2958f) % 360f
        }
        // Motor miring ke standar secara bertahap saat parkir tanpa
        // pengendara, tegak bertahap saat dinaiki (dulu snap 7 derajat).
        if (order.vehicleType == VehicleType.MOTOR) {
            val riding = actor.person.poseRide > 0.5f ||
                order.phase == CustomerPhase.ARRIVING ||
                order.phase == CustomerPhase.LEAVING
            val targetRoll = if (riding || actor.slot < 0) 0f else 7f
            val diff = targetRoll - actor.vehicle.rollDeg
            actor.vehicle.rollDeg += diff.coerceIn(-28f * dt, 28f * dt)
        }

        when (order.phase) {
            CustomerPhase.ARRIVING -> {
                if (actor.slot < 0) {
                    // Ditahan menunggu petak/jalur kosong: tak terlihat,
                    // tidak antre di jalan/halaman.
                    actor.vehicle.scaleFactor = 0.001f
                    actor.personVisible = false
                    actor.person.scaleFactor = 0.001f
                } else {
                    ridePerson(actor)
                }
                if (actor.slot >= 0 && !actor.vehicleMover.active) {
                    actor.vehicle.yawDeg = WaypointMover.approachYaw(
                        actor.vehicle.yawDeg, CustomerLayout.SLOTS[actor.slot].yaw, 120f * dt
                    )
                    if (abs(((actor.vehicle.yawDeg - CustomerLayout.SLOTS[actor.slot].yaw + 540f) % 360f) - 180f) < 4f) {
                        order.vehicleInBay = actor.slot == 0
                        CustomerFlow.advanceTo(order, CustomerPhase.EXITING_VEHICLE)
                        actor.timer = 0.85f
                    }
                }
            }
            CustomerPhase.EXITING_VEHICLE -> {
                // Pintu membuka keluar dulu, lalu orang bergeser keluar
                // dari kursi ke titik pintu (v14: dulu teleport muncul
                // di pintu menembus pintu/bodi).
                val progress = (1f - actor.timer / 0.85f).coerceIn(0f, 1f)
                actor.doorOpen = (progress * 2.4f).coerceAtMost(1f)
                val blend = 1f - ((progress - 0.22f) / 0.78f).coerceIn(0f, 1f)
                rideTransition(actor, blend)
                if (actor.timer <= 0f) {
                    val door = CustomerLayout.doorPoint(
                        actor.slot, order.vehicleType, actor.mobilType
                    )
                    showPersonAt(actor, door, CustomerLayout.SLOTS[actor.slot].yaw + 90f)
                    actor.doorOpen = 0f
                    if (actor.unpaidLeave) {
                        CustomerFlow.advanceTo(order, CustomerPhase.TO_VEHICLE)
                        actor.timer = 0f
                    } else if (actor.repositioning) {
                        // Selesai pindah ke bay: sudah menjelaskan servis
                        // sebelumnya, langsung duduk menunggu lagi.
                        actor.repositioning = false
                        actor.repositionFrom = -1
                        CustomerFlow.advanceTo(order, CustomerPhase.TO_SEAT)
                        val chair = CustomerLayout.CHAIRS[claimChair(actor)]
                        walkDirect(actor, listOf(
                            Vector3(-2.9f, 0f, 2.6f), Vector3(0f, 0f, 6.3f),
                            Vector3(chair.x + actor.seatOffsetX, 0f, 8.25f),
                            Vector3(chair.x + actor.seatOffsetX, 0f, chair.z)
                        ), CustomerLayout.CHAIR_YAW)
                    } else {
                        CustomerFlow.advanceTo(order, CustomerPhase.TO_CASHIER_EXPLAIN)
                        walkTo(actor, cashierTargetFor(actor))
                    }
                }
            }
            CustomerPhase.TO_CASHIER_EXPLAIN -> {
                if (cashierOwnerId == -1 || cashierOwnerId == order.id) {
                    cashierOwnerId = order.id
                    if (!actor.personMover.active &&
                        actor.person.position.dst(CustomerLayout.CASHIER_STAND) > 0.35f
                    ) {
                        walkDirect(actor, listOf(
                            Vector3(CustomerLayout.CASHIER_STAND.x, 0f, CustomerLayout.CASHIER_STAND.z)
                        ), 90f)
                    }
                } else if (!actor.personMover.active) {
                    // Klaim titik antre terkecil yang bebas (v14: hitung
                    // id lama bisa menaruh dua orang di titik sama).
                    if (actor.cashierQueueIndex < 0) {
                        val taken = actors.values
                            .filter { it !== actor && it.cashierQueueIndex >= 0 }
                            .map { it.cashierQueueIndex }.toSet()
                        actor.cashierQueueIndex = (0..CustomerLayout.CASHIER_QUEUE.lastIndex)
                            .firstOrNull { it !in taken }
                            ?: CustomerLayout.CASHIER_QUEUE.lastIndex
                    }
                    val q = CustomerLayout.CASHIER_QUEUE[actor.cashierQueueIndex]
                    if (actor.person.position.dst(q) > 0.3f) {
                        walkDirect(actor, listOf(Vector3(q.x, 0f, q.z)), 90f)
                    }
                }
                if (cashierOwnerId == order.id && !actor.personMover.active &&
                    actor.person.position.dst(CustomerLayout.CASHIER_STAND) <= 0.35f
                ) {
                    actor.cashierQueueIndex = -1
                    actor.person.yawDeg = WaypointMover.approachYaw(actor.person.yawDeg, 90f, 180f * dt)
                    CustomerFlow.advanceTo(order, CustomerPhase.AT_CASHIER_EXPLAIN)
                    actor.timer = 2.6f
                }
            }
            CustomerPhase.AT_CASHIER_EXPLAIN -> {
                actor.person.yawDeg = WaypointMover.approachYaw(actor.person.yawDeg, 90f, 180f * dt)
                if (actor.timer <= 0f) {
                    if (cashierOwnerId == order.id) cashierOwnerId = -1
                    CustomerFlow.advanceTo(order, CustomerPhase.TO_SEAT)
                    val chair = CustomerLayout.CHAIRS[claimChair(actor)]
                    walkDirect(actor, listOf(
                        Vector3(8.0f, 0f, 7.6f),
                        Vector3(chair.x + actor.seatOffsetX, 0f, 8.25f),
                        Vector3(chair.x + actor.seatOffsetX, 0f, chair.z)
                    ), CustomerLayout.CHAIR_YAW)
                }
            }
            CustomerPhase.TO_SEAT -> {
                if (!actor.personMover.active) {
                    // Duduk: pose + pinggul turun ke dudukan kursi.
                    actor.person.poseSit = (actor.person.poseSit + dt * 2.4f).coerceAtMost(1f)
                    val sitY = 0.10f + CustomerLayout.CHAIR_SEAT_Y - actor.person.hipHeight
                    actor.person.position.y += (sitY - actor.person.position.y) *
                        (dt * 5f).coerceAtMost(1f)
                    actor.person.yawDeg = WaypointMover.approachYaw(
                        actor.person.yawDeg, CustomerLayout.CHAIR_YAW, 180f * dt
                    )
                    if (actor.person.poseSit >= 1f) {
                        seatPerson(actor, instant = true)
                        CustomerFlow.advanceTo(order, CustomerPhase.WAITING_SEATED)
                    }
                }
            }
            CustomerPhase.WAITING_SEATED -> {
                if (actor.person.poseSit < 1f || actor.idleAccum >= 0.12f) {
                    seatPerson(actor, instant = true)
                }
                // Idle duduk: badan/kepala menoleh pelan bergantian arah
                // (fase per pelanggan), tidak kaku menghadap lurus.
                actor.person.yawDeg = CustomerLayout.CHAIR_YAW +
                    sin(elapsed * 0.42f + order.id * 1.7f) * 8f
            }
            CustomerPhase.IN_SERVICE -> {
                if (actor.person.poseSit < 1f || actor.idleAccum >= 0.12f) {
                    seatPerson(actor, instant = true)
                }
                actor.person.yawDeg = CustomerLayout.CHAIR_YAW +
                    sin(elapsed * 0.35f + order.id * 2.3f) * 6f
                // Lift: kendaraan naik di awal, turun menjelang selesai.
                val ratio = order.progressRatio
                val targetLift = when {
                    order.vehicleType == VehicleType.MOTOR -> 0.16f
                    ratio < 0.14f -> 0.55f * (ratio / 0.14f)
                    ratio > 0.86f -> 0.55f * ((1f - ratio) / 0.14f)
                    else -> 0.55f
                }
                actor.liftY += (targetLift - actor.liftY) * (dt * 4f).coerceAtMost(1f)
                actor.vehicle.position.y = 0.10f + actor.liftY
                actor.wheelSpin = (actor.wheelSpin + dt * 130f) % 360f
            }
            CustomerPhase.TO_CASHIER_PAY -> {
                if (actor.person.poseSit > 0f) {
                    // Bangkit dari kursi dulu.
                    actor.person.poseSit = (actor.person.poseSit - dt * 2.6f).coerceAtLeast(0f)
                    actor.person.position.y += (0.10f - actor.person.position.y) *
                        (dt * 5f).coerceAtMost(1f)
                    if (actor.person.poseSit <= 0f) {
                        actor.person.position.y = 0.10f
                        releaseChair(actor)
                        actor.vehicle.position.y = 0.10f
                        actor.liftY = 0f
                    }
                } else if (!actor.personMover.active &&
                    actor.person.position.dst(CustomerLayout.CASHIER_STAND) > 0.35f
                ) {
                    if (cashierOwnerId == -1 || cashierOwnerId == order.id) {
                        cashierOwnerId = order.id
                        val chairX = actor.person.position.x
                        walkDirect(actor, listOf(
                            Vector3(chairX, 0f, 8.25f),
                            Vector3(8.0f, 0f, 7.6f),
                            Vector3(CustomerLayout.CASHIER_STAND.x, 0f, CustomerLayout.CASHIER_STAND.z)
                        ), 90f)
                    }
                } else if (cashierOwnerId == order.id && !actor.personMover.active) {
                    CustomerFlow.advanceTo(order, CustomerPhase.AT_CASHIER_PAY)
                }
            }
            CustomerPhase.AT_CASHIER_PAY -> {
                actor.person.yawDeg = WaypointMover.approachYaw(actor.person.yawDeg, 90f, 180f * dt)
            }
            CustomerPhase.TO_VEHICLE -> {
                if (cashierOwnerId == order.id) cashierOwnerId = -1
                if (actor.person.poseSit > 0f) {
                    actor.person.poseSit = (actor.person.poseSit - dt * 2.6f).coerceAtLeast(0f)
                    actor.person.position.y += (0.10f - actor.person.position.y) *
                        (dt * 5f).coerceAtMost(1f)
                    if (actor.person.poseSit <= 0f) {
                        actor.person.position.y = 0.10f
                        releaseChair(actor)
                    }
                } else if (!actor.personMover.active) {
                    val door = CustomerLayout.doorPoint(actor.slot, order.vehicleType, actor.mobilType)
                    if (actor.person.position.dst(door) <= 0.35f) {
                        CustomerFlow.advanceTo(order, CustomerPhase.ENTERING_VEHICLE)
                        actor.timer = 1.0f
                    } else if (actor.timer <= -0.01f || actor.personMover.path.isEmpty()) {
                        // Jalan balik: dari kasir/kursi ke pintu kendaraan.
                        val via = mutableListOf<Vector3>()
                        if (actor.person.position.z > 7.5f) {
                            via += Vector3(actor.person.position.x, 0f, 8.25f)
                        }
                        via += CustomerLayout.walkPath(actor.slot, door).reversed()
                            .drop(1).dropLast(0)
                        via += Vector3(door.x, 0f, door.z)
                        walkDirect(actor, via.distinctBy { "${it.x},${it.z}" })
                        actor.timer = 0f
                    }
                }
            }
            CustomerPhase.ENTERING_VEHICLE -> {
                // Pintu membuka, orang bergeser masuk ke kursi dan
                // memegang stang/setir sebelum kendaraan bergerak
                // (v14: dulu teleport duduk menembus pintu).
                val progress = (1f - actor.timer / 1.0f).coerceIn(0f, 1f)
                actor.doorOpen = (progress * 2.4f).coerceAtMost(1f)
                val blend = ((progress - 0.18f) / 0.82f).coerceIn(0f, 1f)
                rideTransition(actor, blend)
                if (actor.timer <= 0f && !actor.movementClear) {
                    // Satu kendaraan bergerak di dalam: tunggu jalur kosong.
                    actor.timer = 0.15f
                } else if (actor.timer <= 0f) {
                    actor.doorOpen = 0f
                    if (actor.repositioning && actor.slot > 0) {
                        // Pindah petak parkir/bay 2 -> bay utama.
                        val from = actor.slot
                        actor.slot = 0
                        order.phase = CustomerPhase.ARRIVING
                        actor.vehicleMover.setPath(
                            CustomerLayout.slotMovePath(from, 0),
                            vehicleSpeed(actor, inside = true),
                            CustomerLayout.SLOTS[0].yaw,
                            reverseUntil = CustomerLayout.slotMoveReverseCount(from, 0)
                        )
                    } else {
                        CustomerFlow.advanceTo(order, CustomerPhase.LEAVING)
                        val exitSlot = actor.slot.coerceAtLeast(0)
                        actor.vehicleMover.setPath(
                            CustomerLayout.exitPath(exitSlot),
                            vehicleSpeed(actor, inside = true), 90f,
                            reverseUntil = CustomerLayout.exitReverseCount(exitSlot)
                        )
                    }
                }
            }
            CustomerPhase.LEAVING -> {
                ridePerson(actor)
                if (!actor.vehicleMover.active) {
                    CustomerFlow.advanceTo(order, CustomerPhase.DONE)
                }
            }
            CustomerPhase.DONE -> Unit
        }

        // Gerak orang + ayunan kaki/tangan.
        var personSpeed = 0f
        if (actor.personVisible && actor.personMover.active) {
            personSpeed = actor.personMover.update(actor.person, dt, turnRate = 220f)
            if (actor.person.position.y != 0.10f && actor.person.poseSit <= 0f) {
                actor.person.position.y = 0.10f
            }
        }
        // v13 hemat FPS: aktor yang diam (parkir menunggu / duduk
        // menunggu) tidak dihitung ulang transformasinya tiap frame;
        // cukup ~8x/detik untuk goyangan idle. Dulu semua aktor
        // (5 kendaraan + 5 orang) diupdate penuh tiap frame dan FPS
        // jatuh ke 15 saat antrean penuh di HP pengguna.
        actor.idleAccum += dt
        val personBusy = personSpeed > 0f ||
            order.phase == CustomerPhase.TO_SEAT ||
            order.phase == CustomerPhase.TO_CASHIER_PAY ||
            order.phase == CustomerPhase.TO_VEHICLE ||
            order.phase == CustomerPhase.EXITING_VEHICLE ||
            order.phase == CustomerPhase.ENTERING_VEHICLE ||
            order.phase == CustomerPhase.ARRIVING ||
            order.phase == CustomerPhase.LEAVING
        if (actor.personVisible && (personBusy || actor.idleAccum >= 0.12f)) {
            // Ayunan jalan hanya saat berjalan; berkendara/duduk diam
            // (tangan tetap di grip/setir, tidak berayun lepas).
            val swing = when {
                personSpeed > 0f -> 0.85f
                actor.person.poseRide > 0.5f || actor.person.poseSit > 0.5f -> 0f
                else -> 0.06f
            }
            actor.person.update(elapsed * 1.15f, swing, 0f)
        }
        syncCollider(actor)
        watchdog(actor, dt)
        val vehicleBusy = actor.vehicleMover.active ||
            order.phase == CustomerPhase.IN_SERVICE || actor.liftY > 0.001f
        if (vehicleBusy || actor.idleAccum >= 0.12f) {
            actor.vehicle.update(elapsed, 0f, actor.wheelSpin)
            updateDoor(actor)
        }
        if (actor.idleAccum >= 0.12f) actor.idleAccum = 0f
    }

    /**
     * Ada orang/kendaraan kota tepat di depan kendaraan yang bergerak?
     * Depan = arah gerak (mundur saat parkir mundur), koridor lebar
     * 1,3 m, jarak 0,4..3,4 m dari pusat kendaraan.
     */
    private fun obstacleAhead(actor: CustomerActor): Boolean {
        val v = actor.vehicle
        val yawRad = Math.toRadians(v.yawDeg.toDouble())
        var fx = sin(yawRad).toFloat()
        var fz = cos(yawRad).toFloat()
        if (actor.vehicleMover.reversing) { fx = -fx; fz = -fz }
        fun blocks(px: Float, pz: Float, range: Float, halfWidth: Float): Boolean {
            val dx = px - v.position.x
            val dz = pz - v.position.z
            val forward = dx * fx + dz * fz
            val lateral = abs(dx * fz - dz * fx)
            return forward in 0.4f..range && lateral < halfWidth
        }
        // Pelanggan lain yang sedang jalan kaki menyeberang koridor.
        // Yang duduk di kursi tunggu / berdiri di kasir tidak dihitung:
        // kursi pertama hanya 1,05 m dari koridor masuk, menghitungnya
        // membuat kendaraan masuk terkunci selamanya (deadlock).
        for (other in actors.values) {
            if (other === actor || !other.personVisible) continue
            if (other.person.poseRide > 0.5f) continue
            if (other.order.phase in setOf(
                    CustomerPhase.WAITING_SEATED, CustomerPhase.IN_SERVICE,
                    CustomerPhase.AT_CASHIER_EXPLAIN, CustomerPhase.AT_CASHIER_PAY
                )
            ) continue
            if (blocks(other.person.position.x, other.person.position.z, 2.6f, 0.95f)) {
                return true
            }
        }
        obstaclePerson?.let { player ->
            if (blocks(player.x, player.z, 3.0f, 1.05f)) return true
        }
        // Lalu lintas kota hanya relevan di jalan luar bengkel, dan
        // hanya yang SEARAH di depan (mengikuti). Yang menyeberang
        // lajur ditangani yield lalu lintas; berhenti untuk keduanya
        // membuat deadlock saling menunggu di persimpangan masuk.
        if (v.position.z > 10.5f) {
            for ((pos, trafficYaw) in obstacleVehicles) {
                if (pos.z <= 10.5f) continue
                val tRad = Math.toRadians(trafficYaw.toDouble())
                val sameDirection = sin(tRad).toFloat() * fx + cos(tRad).toFloat() * fz > 0.5f
                if (sameDirection && blocks(pos.x, pos.z, 4.6f, 1.5f)) return true
            }
        }
        return false
    }

    /** Collider kendaraan mengikuti posisi/yaw; parkir di bawah tanah bila tersembunyi. */
    private fun syncCollider(actor: CustomerActor) {
        val body = actor.collider ?: return
        val phys = physics ?: return
        val v = actor.vehicle
        val hidden = v.scaleFactor < 0.5f
        val cx = if (hidden) 54f else v.position.x
        val cz = if (hidden) 15.85f else v.position.z
        val cy = if (hidden) -10f else v.position.y + 0.85f
        if (abs(cx - actor.colliderX) > 0.02f || abs(cz - actor.colliderZ) > 0.02f ||
            abs(v.yawDeg - actor.colliderYaw) > 1f
        ) {
            actor.colliderX = cx; actor.colliderZ = cz; actor.colliderYaw = v.yawDeg
            phys.moveBody(body, cx, cy, cz, v.yawDeg)
        }
        // Aiming ke kendaraan di bay = interaksi servis; kendaraan
        // parkir lain bukan target interaksi.
        body.userData = if (actor.slot == 0 && !hidden) SERVICE_BAY_TARGET else null
    }

    /**
     * Watchdog anti-macet v14: fase yang seharusnya bergerak tetapi
     * posisinya tidak berubah terlalu lama dipulihkan ke keadaan aman
     * berikutnya, supaya NPC selalu turun/bergerak dan tidak ada
     * soft-lock permanen (penyebab laporan "tidak turun dari mobil").
     * Menunggu orang di depan kendaraan bukan macet (obstacleBlocked).
     */
    private fun watchdog(actor: CustomerActor, dt: Float) {
        val order = actor.order
        if (actor.watchdogPhase != order.phase) {
            actor.watchdogPhase = order.phase
            actor.phaseTime = 0f
            actor.progressTime = 0f
            actor.lastProgressPos.set(Float.NaN, 0f, Float.NaN)
            return
        }
        actor.phaseTime += dt
        val tracked = when (order.phase) {
            CustomerPhase.ARRIVING, CustomerPhase.LEAVING -> actor.vehicle.position
            CustomerPhase.TO_CASHIER_EXPLAIN, CustomerPhase.TO_SEAT,
            CustomerPhase.TO_CASHIER_PAY, CustomerPhase.TO_VEHICLE ->
                actor.person.position
            else -> null
        }
        if (tracked != null && !actor.obstacleBlocked) {
            val moved = if (actor.lastProgressPos.x.isNaN()) {
                Float.MAX_VALUE
            } else {
                val dx = tracked.x - actor.lastProgressPos.x
                val dz = tracked.z - actor.lastProgressPos.z
                sqrt(dx * dx + dz * dz)
            }
            if (moved > 0.15f) {
                actor.lastProgressPos.set(tracked.x, 0f, tracked.z)
                actor.progressTime = 0f
            } else {
                actor.progressTime += dt
            }
        }
        val limit = when (order.phase) {
            CustomerPhase.ARRIVING -> if (actor.slot >= 0) 25f else Float.MAX_VALUE
            CustomerPhase.LEAVING -> 30f
            CustomerPhase.TO_CASHIER_EXPLAIN, CustomerPhase.TO_SEAT,
            CustomerPhase.TO_CASHIER_PAY, CustomerPhase.TO_VEHICLE -> 18f
            CustomerPhase.EXITING_VEHICLE, CustomerPhase.AT_CASHIER_EXPLAIN -> 6f
            CustomerPhase.ENTERING_VEHICLE -> 25f
            else -> Float.MAX_VALUE
        }
        val stuck = when (order.phase) {
            CustomerPhase.EXITING_VEHICLE, CustomerPhase.AT_CASHIER_EXPLAIN,
            CustomerPhase.ENTERING_VEHICLE -> actor.phaseTime > limit
            else -> actor.progressTime > limit
        }
        if (!stuck) return
        actor.phaseTime = 0f
        actor.progressTime = 0f
        when (order.phase) {
            CustomerPhase.ARRIVING -> {
                // Kendaraan diparkirkan langsung di petaknya, orang turun.
                val slot = CustomerLayout.SLOTS[actor.slot.coerceAtLeast(0)]
                actor.vehicleMover.clear()
                actor.vehicle.scaleFactor = 1f
                actor.vehicle.place(slot.x, 0.10f, slot.z, slot.yaw)
                order.vehicleInBay = actor.slot == 0
                ridePerson(actor)
                CustomerFlow.advanceTo(order, CustomerPhase.EXITING_VEHICLE)
                actor.timer = 0.85f
            }
            CustomerPhase.EXITING_VEHICLE, CustomerPhase.AT_CASHIER_EXPLAIN ->
                actor.timer = 0f
            CustomerPhase.ENTERING_VEHICLE -> {
                // Jalur dianggap kosong: lanjut masuk/keluar kendaraan.
                actor.movementClear = true
                actor.timer = 0f
            }
            CustomerPhase.LEAVING -> {
                actor.vehicleMover.clear()
                CustomerFlow.advanceTo(order, CustomerPhase.DONE)
            }
            CustomerPhase.TO_CASHIER_EXPLAIN -> {
                if (cashierOwnerId == -1 || cashierOwnerId == order.id) {
                    cashierOwnerId = order.id
                    actor.cashierQueueIndex = -1
                    showPersonAt(actor, CustomerLayout.CASHIER_STAND, 90f)
                } else {
                    actor.cashierQueueIndex = -1
                }
                actor.personMover.clear()
            }
            CustomerPhase.TO_SEAT -> {
                actor.personMover.clear()
                seatPerson(actor, instant = true)
                CustomerFlow.advanceTo(order, CustomerPhase.WAITING_SEATED)
            }
            CustomerPhase.TO_CASHIER_PAY -> {
                actor.personMover.clear()
                if (cashierOwnerId == -1 || cashierOwnerId == order.id) {
                    cashierOwnerId = order.id
                    showPersonAt(actor, CustomerLayout.CASHIER_STAND, 90f)
                    CustomerFlow.advanceTo(order, CustomerPhase.AT_CASHIER_PAY)
                }
            }
            CustomerPhase.TO_VEHICLE -> {
                actor.personMover.clear()
                val door = CustomerLayout.doorPoint(
                    actor.slot.coerceAtLeast(0), order.vehicleType, actor.mobilType
                )
                showPersonAt(
                    actor, door,
                    CustomerLayout.SLOTS[actor.slot.coerceAtLeast(0)].yaw + 90f
                )
                CustomerFlow.advanceTo(order, CustomerPhase.ENTERING_VEHICLE)
                actor.timer = 1.0f
            }
            else -> Unit
        }
    }

    private fun cashierTargetFor(actor: CustomerActor): Vector3 =
        if (cashierOwnerId == -1 || cashierOwnerId == actor.order.id) {
            cashierOwnerId = actor.order.id
            CustomerLayout.CASHIER_STAND
        } else {
            CustomerLayout.CASHIER_QUEUE[0]
        }

    /** Percikan + kunci inggris berputar selama servis berjalan. */
    private fun updateServiceFx(activeOrder: CustomerOrder?) {
        val actor = activeOrder?.let { actors[it.id] }
        val active = actor != null &&
            activeOrder.status == ServiceTaskStatus.IN_SERVICE
        if (!active) {
            if (sparkGroup.scaleFactor > 0.01f) {
                sparkGroup.scaleFactor = 0.001f
                wrenchGroup.scaleFactor = 0.001f
                sparkGroup.update(elapsed, 0f, 0f)
                wrenchGroup.update(elapsed, 0f, 0f)
            }
            return
        }
        val v = actor.vehicle.position
        val front = if (activeOrder.vehicleType == VehicleType.MOBIL) -1.55f else -0.55f
        // Mesin di depan kendaraan (bay menghadap -Z, depan di z lebih kecil).
        sparkGroup.scaleFactor = 1f
        sparkGroup.position.set(v.x + 1.05f, 0.95f + actor.liftY, v.z + front)
        sparkGroup.yawDeg = (elapsed * 260f) % 360f
        sparkGroup.update(elapsed, 0f, 0f)
        wrenchGroup.scaleFactor = 1f
        wrenchGroup.position.set(
            v.x + 1.5f,
            0.95f + actor.liftY + sin(elapsed * 6f) * 0.07f,
            v.z + front + 0.35f
        )
        wrenchGroup.yawDeg = sin(elapsed * 5.2f) * 38f
        wrenchGroup.rollDeg = sin(elapsed * 7.1f) * 24f
        wrenchGroup.update(elapsed, 0f, 0f)
    }
}
