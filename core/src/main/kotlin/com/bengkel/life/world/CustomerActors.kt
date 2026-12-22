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
import com.bengkel.life.world.assets.WargaAsset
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
    val CHAIRS: List<Vector3> = (0 until 5).map { i ->
        Vector3(3.9f + i * 1.1f, 0.10f, 9.02f)
    }
    const val CHAIR_YAW = 180f

    /**
     * Slot kendaraan: 0 = bay lift, 1-2 = antrean dalam barat,
     * 3-4 = parkir halaman timur/barat, 5 = antrean dalam timur
     * (x 7,8; bebas kasir/kantin di z>=2,7 dan balancer di baratnya),
     * 6 = bay servis kedua WORKSHOP_LUAS (x -6,75; di belakang slot 2,
     * bebas rak barat & stand mesin). Slot 5-6 hanya terpakai saat
     * antrean naik ke 7 (WORKSHOP_LUAS); untuk 5 slot pertama perilakunya
     * persis v10.
     */
    data class Slot(val x: Float, val z: Float, val yaw: Float)
    val SLOTS = listOf(
        Slot(0f, -2.5f, 180f),
        Slot(-7.4f, 6.6f, 90f),
        Slot(-7.4f, 1.6f, 90f),
        Slot(13.8f, 8.9f, 90f),
        Slot(-13.8f, 8.9f, 90f),
        Slot(7.8f, -0.6f, 180f),
        Slot(-6.75f, -3.7f, 180f)
    )

    /** Rute kendaraan masuk dari jalan utama (timur, lajur barat) ke slot. */
    fun entryPath(slot: Int): List<Vector3> = when (slot) {
        0 -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(7f, 0f, 15.85f),
            // Masuk lewat celah pilar fasad kanan (pilar x -5,8/0/5,8)
            Vector3(2.5f, 0f, 12.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(0.8f, 0f, 5.2f), Vector3(0f, 0f, 3.5f), Vector3(0f, 0f, -2.5f)
        )
        1 -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(4f, 0f, 15.85f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-4.6f, 0f, 7.2f), Vector3(-7.4f, 0f, 6.6f)
        )
        2 -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(4f, 0f, 15.85f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-3.4f, 0f, 5.2f), Vector3(-7.4f, 0f, 1.6f)
        )
        3 -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(19f, 0f, 15.85f),
            Vector3(15.5f, 0f, 12.2f), Vector3(13.8f, 0f, 8.9f)
        )
        // Slot 5 timur-dalam: celah fasad kanan, koridor tengah-timur
        // (bebas antrean kasir z 6,2 dan scanner/lemari), parkir nose-utara.
        5 -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(7f, 0f, 15.85f),
            Vector3(2.5f, 0f, 12.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(4.0f, 0f, 5.2f), Vector3(5.4f, 0f, 3.2f),
            Vector3(7.8f, 0f, 1.0f), Vector3(7.8f, 0f, -0.6f)
        )
        // Slot 6 bay 2: celah fasad kiri, koridor x -3,3 di timur slot
        // antrean barat, lalu belok masuk bay (bebas tiang lift bay 2).
        6 -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(4f, 0f, 15.85f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-3.3f, 0f, 4.5f), Vector3(-3.3f, 0f, -0.8f),
            Vector3(-6.75f, 0f, -3.7f)
        )
        else -> listOf(
            Vector3(34f, 0f, 15.85f), Vector3(-6f, 0f, 15.85f),
            Vector3(-11.5f, 0f, 12.2f), Vector3(-13.8f, 0f, 8.9f)
        )
    }

    /** Rute kendaraan keluar slot menuju jalan utama ke timur. */
    fun exitPath(slot: Int): List<Vector3> = when (slot) {
        0 -> listOf(
            Vector3(0f, 0f, 3.5f), Vector3(0.8f, 0f, 5.2f),
            Vector3(2.5f, 0f, 8.6f), Vector3(2.5f, 0f, 11.8f),
            Vector3(5f, 0f, 12.15f), Vector3(36f, 0f, 12.15f)
        )
        1 -> listOf(
            Vector3(-4.6f, 0f, 7.2f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(2f, 0f, 12.15f),
            Vector3(36f, 0f, 12.15f)
        )
        2 -> listOf(
            Vector3(-3.4f, 0f, 5.2f), Vector3(-2.9f, 0f, 8.6f),
            Vector3(-2.9f, 0f, 11.5f), Vector3(2f, 0f, 12.15f),
            Vector3(36f, 0f, 12.15f)
        )
        3 -> listOf(
            Vector3(15.5f, 0f, 12.15f), Vector3(36f, 0f, 12.15f)
        )
        5 -> listOf(
            Vector3(7.8f, 0f, 1.0f), Vector3(5.8f, 0f, 4.2f),
            Vector3(1.5f, 0f, 5.6f), Vector3(2.5f, 0f, 8.6f),
            Vector3(2.5f, 0f, 11.8f), Vector3(5f, 0f, 12.15f),
            Vector3(36f, 0f, 12.15f)
        )
        6 -> listOf(
            Vector3(-3.3f, 0f, -0.8f), Vector3(-3.3f, 0f, 4.5f),
            Vector3(-2.9f, 0f, 8.6f), Vector3(-2.9f, 0f, 11.5f),
            Vector3(2f, 0f, 12.15f), Vector3(36f, 0f, 12.15f)
        )
        else -> listOf(
            Vector3(-11.5f, 0f, 12.15f), Vector3(36f, 0f, 12.15f)
        )
    }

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
    fun doorPoint(slot: Int, vehicleType: VehicleType): Vector3 {
        val s = SLOTS[slot]
        val side = if (vehicleType == VehicleType.MOBIL) 1.55f else 0.85f
        val rad = Math.toRadians(s.yaw.toDouble())
        // lokal +X (sisi pengemudi) -> dunia
        val lx = side; val lz = -0.2f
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
            1 -> listOf(Vector3(-4.2f, 0f, 5.8f), Vector3(0f, 0f, 6.1f), Vector3(5.2f, 0f, 6.2f))
            2 -> listOf(Vector3(-4.2f, 0f, 2.6f), Vector3(0f, 0f, 5.6f), Vector3(5.2f, 0f, 6.2f))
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
    val active: Boolean get() = index < path.size

    fun setPath(points: List<Vector3>, speed: Float, finalYaw: Float? = null) {
        path.clear(); path.addAll(points); index = 0
        this.speed = speed; this.finalYaw = finalYaw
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
            return if (active) speed else 0f
        }
        val desiredYaw = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
        group.yawDeg = approachYaw(group.yawDeg, desiredYaw, turnRate * delta)
        group.position.x += dx / dist * step
        group.position.z += dz / dist * step
        return speed
    }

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
    var slot: Int = 0
    var chairIndex: Int = -1
    /** Geser duduk bila kursi berbagi (pelanggan ke-6/7, antrean 7). */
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
}

/**
 * Aktor fisik pelanggan v10: satu kendaraan + satu orang per order.
 * Menggerakkan fase [CustomerPhase] order mengikuti waypoint aman:
 * masuk dari jalan, turun, kasir (jelaskan), duduk menunggu, servis
 * (lift naik + percikan alat), kasir (bayar), kembali, pergi.
 *
 * Biaya: maks 7 aktor (batas antrean WORKSHOP_LUAS; 5 tanpa upgrade),
 * grup dinamis biasa dengan LOD
 * v8; tidak ada aktor sama sekali sebelum pelanggan pertama datang
 * (garasi awal kosong).
 */
class CustomerActorManager(
    private val assets: AssetBuilder,
    private val dynamicGroups: MutableList<AssetGroup>,
    private val dynamicLightParts: MutableList<AssetPart>
) {
    private val actors = LinkedHashMap<Int, CustomerActor>()
    private val chairOwners = IntArray(CustomerLayout.CHAIRS.size) { -1 }
    private var cashierOwnerId: Int = -1
    private var elapsed: Float = 0f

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

    private fun createActor(order: CustomerOrder, slot: Int): CustomerActor {
        val vehicle: AssetGroup
        var door: AssetGroup? = null
        if (order.vehicleType == VehicleType.MOBIL) {
            val type = when {
                order.vehicleModel.contains("Hatchback", true) -> MobilType.HATCHBACK
                order.vehicleModel.contains("MPV", true) -> MobilType.MPV
                order.vehicleModel.contains("Pickup", true) -> MobilType.PICKUP
                else -> MobilType.SEDAN
            }
            vehicle = MobilAsset.create(assets, type, order.paintColor, uniqueBody = true).group
            // Pintu pengemudi terpisah (engsel di depan) yang membuka
            // saat pelanggan turun/masuk.
            val d = AssetGroup()
            assets.box(d, 0.06f, 0.62f, 0.98f, 0f, 0.62f, -0.49f, order.paintColor, gloss = true)
            assets.box(d, 0.05f, 0.42f, 0.88f, 0f, 1.12f, -0.49f, Palette.GLASS, gloss = true)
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
        actor.slot = slot
        actors[order.id] = actor
        placeRestored(actor)
        return actor
    }

    /** Posisikan aktor baru sesuai fase order (spawn baru / restore save). */
    private fun placeRestored(actor: CustomerActor) {
        val order = actor.order
        val slot = CustomerLayout.SLOTS[actor.slot]
        when (order.phase) {
            CustomerPhase.ARRIVING -> {
                val path = CustomerLayout.entryPath(actor.slot)
                val start = path.first()
                actor.vehicle.place(start.x, 0.10f, start.z, -90f)
                actor.vehicleMover.setPath(path.drop(1), vehicleSpeed(actor, inside = false), slot.yaw)
                hidePerson(actor)
            }
            CustomerPhase.WAITING_SEATED, CustomerPhase.IN_SERVICE,
            CustomerPhase.TO_CASHIER_PAY -> {
                actor.vehicle.place(slot.x, 0.10f, slot.z, slot.yaw)
                seatPerson(actor, instant = true)
                if (order.phase == CustomerPhase.TO_CASHIER_PAY) {
                    // Bangkit lalu jalan ke kasir membayar.
                    actor.timer = 0f
                }
            }
            CustomerPhase.AT_CASHIER_PAY, CustomerPhase.AT_CASHIER_EXPLAIN -> {
                actor.vehicle.place(slot.x, 0.10f, slot.z, slot.yaw)
                showPersonAt(actor, CustomerLayout.CASHIER_STAND, 90f)
                cashierOwnerId = order.id
                actor.timer = 3.6f
            }
            else -> {
                // Fase jalan kaki lain: mulai lagi dari pintu kendaraan.
                actor.vehicle.place(slot.x, 0.10f, slot.z, slot.yaw)
                val door = CustomerLayout.doorPoint(actor.slot, order.vehicleType)
                showPersonAt(actor, door, slot.yaw)
                order.phase = CustomerPhase.EXITING_VEHICLE
                actor.timer = 0.4f
            }
        }
        actor.restored = true
        updateDoor(actor)
    }

    private fun hidePerson(actor: CustomerActor) {
        actor.personVisible = false
        actor.person.scaleFactor = 0.001f
        actor.person.poseSit = 0f
        actor.person.update(elapsed, 0f, 0f)
    }

    private fun showPersonAt(actor: CustomerActor, pos: Vector3, yaw: Float) {
        actor.personVisible = true
        actor.person.scaleFactor = 1f
        actor.person.poseSit = 0f
        actor.person.place(pos.x, 0.10f, pos.z, yaw)
    }

    private fun claimChair(actor: CustomerActor): Int {
        if (actor.chairIndex >= 0) return actor.chairIndex
        val free = chairOwners.indexOfFirst { it == -1 }
        // Antrean 7 > 5 kursi: pelanggan ke-6/7 berbagi kursi dengan
        // geser duduk 0,30 m (setengah di sandaran tangan) supaya dua
        // orang tidak menyatu di titik yang sama persis.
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
        actor.person.poseSit = if (instant) 1f else actor.person.poseSit
        // Pinggul turun ke dudukan: asal grup di bawah lantai sebesar
        // selisih tinggi pinggul berdiri (0,92) dan dudukan (0,46).
        val sitY = 0.10f + CustomerLayout.CHAIR_SEAT_Y - 0.92f
        actor.person.position.set(chair.x + actor.seatOffsetX, if (instant) sitY else actor.person.position.y, chair.z)
        actor.person.yawDeg = CustomerLayout.CHAIR_YAW
        actor.person.update(elapsed, 0f, 0f)
    }

    private fun vehicleSpeed(actor: CustomerActor, inside: Boolean): Float =
        if (inside) 2.1f else 5.2f

    private fun updateDoor(actor: CustomerActor) {
        val door = actor.door ?: return
        val v = actor.vehicle
        val rad = Math.toRadians(v.yawDeg.toDouble())
        // Engsel pintu pengemudi: lokal (+0,92, 0, +0,72)
        val lx = 0.92f; val lz = 0.72f
        door.position.set(
            v.position.x + (lx * cos(rad) + lz * sin(rad)).toFloat(),
            v.position.y,
            v.position.z + (-lx * sin(rad) + lz * cos(rad)).toFloat()
        )
        door.yawDeg = v.yawDeg + actor.doorOpen * 58f
        door.scaleFactor = v.scaleFactor
        door.update(elapsed, 0f, 0f)
    }

    private fun removeActor(actor: CustomerActor) {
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
     */
    fun update(
        delta: Float,
        orderedOrders: List<CustomerOrder>,
        activeOrder: CustomerOrder?
    ) {
        val dt = delta.coerceIn(0f, 0.05f)
        elapsed += dt
        val knownIds = orderedOrders.map { it.id }.toSet()

        // Buat aktor untuk order baru / restore.
        orderedOrders.forEachIndexed { index, order ->
            val slot = index.coerceAtMost(CustomerLayout.SLOTS.lastIndex)
            val existing = actors[order.id]
            if (existing == null) {
                createActor(order, slot)
            } else if (existing.slot != slot &&
                (order.phase == CustomerPhase.WAITING_SEATED ||
                    order.phase == CustomerPhase.TO_SEAT ||
                    order.phase == CustomerPhase.AT_CASHIER_EXPLAIN)
            ) {
                // Antrean maju: kendaraan pindah ke slot yang lebih depan
                // setelah kendaraan sebelumnya benar-benar pergi.
                val aisleBusy = actors.values.any {
                    it !== existing && it.vehicleMover.active &&
                        it.order.phase == CustomerPhase.LEAVING
                }
                if (!aisleBusy) {
                    val from = existing.slot
                    existing.slot = slot
                    existing.vehicleMover.setPath(
                        CustomerLayout.slotMovePath(from, slot),
                        vehicleSpeed(existing, inside = true),
                        CustomerLayout.SLOTS[slot].yaw
                    )
                }
            }
        }

        // Order yang hilang dari daftar (sudah bayar / pergi karena
        // kesabaran habis): aktornya menyelesaikan jalan pulang.
        for (actor in actors.values.toList()) {
            if (actor.order.id !in knownIds) {
                when (actor.order.phase) {
                    CustomerPhase.DONE -> removeActor(actor)
                    CustomerPhase.TO_VEHICLE, CustomerPhase.ENTERING_VEHICLE,
                    CustomerPhase.LEAVING -> updateActor(actor, dt, activeOrder)
                    else -> {
                        // Pergi tanpa servis (kesabaran habis / tutup).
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
            if (actor.order.id in knownIds) updateActor(actor, dt, activeOrder)
        }

        updateServiceFx(activeOrder)
    }

    private fun walkTo(actor: CustomerActor, target: Vector3, fromSlot: Int = actor.slot) {
        actor.personMover.setPath(
            CustomerLayout.walkPath(fromSlot, target), 1.35f, null
        )
    }

    private fun walkDirect(actor: CustomerActor, points: List<Vector3>, finalYaw: Float? = null) {
        actor.personMover.setPath(points, 1.35f, finalYaw)
    }

    private fun updateActor(actor: CustomerActor, dt: Float, activeOrder: CustomerOrder?) {
        val order = actor.order
        actor.timer -= dt

        // Kendaraan yang sedang bergerak (masuk / pindah slot / keluar).
        val vehicleMoving = actor.vehicleMover.active
        if (vehicleMoving) {
            val inside = actor.vehicle.position.z < 11f
            actor.vehicleMover.speed = vehicleSpeed(actor, inside)
            val moved = actor.vehicleMover.update(actor.vehicle, dt, turnRate = 95f)
            actor.wheelSpin = (actor.wheelSpin + moved * dt / 0.34f * 57.2958f) % 360f
            actor.vehicle.rollDeg =
                if (order.vehicleType == VehicleType.MOTOR && !actor.vehicleMover.active) 7f else 0f
        }

        when (order.phase) {
            CustomerPhase.ARRIVING -> {
                if (!actor.vehicleMover.active) {
                    actor.vehicle.yawDeg = WaypointMover.approachYaw(
                        actor.vehicle.yawDeg, CustomerLayout.SLOTS[actor.slot].yaw, 120f * dt
                    )
                    if (abs(((actor.vehicle.yawDeg - CustomerLayout.SLOTS[actor.slot].yaw + 540f) % 360f) - 180f) < 4f) {
                        CustomerFlow.advanceTo(order, CustomerPhase.EXITING_VEHICLE)
                        actor.timer = 1.15f
                    }
                }
            }
            CustomerPhase.EXITING_VEHICLE -> {
                actor.doorOpen = (actor.doorOpen + dt * 2.2f).coerceAtMost(1f)
                if (actor.timer < 0.75f && !actor.personVisible) {
                    val door = CustomerLayout.doorPoint(actor.slot, order.vehicleType)
                    showPersonAt(actor, door, CustomerLayout.SLOTS[actor.slot].yaw + 90f)
                }
                if (actor.timer <= 0f) {
                    actor.doorOpen = 0f
                    CustomerFlow.advanceTo(order, CustomerPhase.TO_CASHIER_EXPLAIN)
                    walkTo(actor, cashierTargetFor(actor))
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
                    val q = CustomerLayout.CASHIER_QUEUE[
                        (actors.values.count {
                            it.order.phase == CustomerPhase.TO_CASHIER_EXPLAIN &&
                                it.order.id < order.id
                        }).coerceIn(0, CustomerLayout.CASHIER_QUEUE.lastIndex)
                    ]
                    if (actor.person.position.dst(q) > 0.3f) {
                        walkDirect(actor, listOf(Vector3(q.x, 0f, q.z)), 90f)
                    }
                }
                if (cashierOwnerId == order.id && !actor.personMover.active &&
                    actor.person.position.dst(CustomerLayout.CASHIER_STAND) <= 0.35f
                ) {
                    actor.person.yawDeg = WaypointMover.approachYaw(actor.person.yawDeg, 90f, 180f * dt)
                    CustomerFlow.advanceTo(order, CustomerPhase.AT_CASHIER_EXPLAIN)
                    actor.timer = 3.6f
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
                    val sitY = 0.10f + CustomerLayout.CHAIR_SEAT_Y - 0.92f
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
                seatPerson(actor, instant = true)
                // Idle duduk: badan/kepala menoleh pelan bergantian arah
                // (fase per pelanggan), tidak kaku menghadap lurus.
                actor.person.yawDeg = CustomerLayout.CHAIR_YAW +
                    sin(elapsed * 0.42f + order.id * 1.7f) * 8f
            }
            CustomerPhase.IN_SERVICE -> {
                seatPerson(actor, instant = true)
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
                    val door = CustomerLayout.doorPoint(actor.slot, order.vehicleType)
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
                actor.doorOpen = (actor.doorOpen + dt * 2.2f).coerceAtMost(1f)
                if (actor.timer < 0.55f && actor.personVisible) hidePerson(actor)
                if (actor.timer <= 0f) {
                    actor.doorOpen = 0f
                    CustomerFlow.advanceTo(order, CustomerPhase.LEAVING)
                    actor.vehicleMover.setPath(
                        CustomerLayout.exitPath(actor.slot),
                        vehicleSpeed(actor, inside = true), -90f
                    )
                }
            }
            CustomerPhase.LEAVING -> {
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
        if (actor.personVisible) {
            val swing = if (personSpeed > 0f) 0.85f else 0.06f
            actor.person.update(elapsed * 1.15f, swing, 0f)
        }
        actor.vehicle.update(elapsed, 0f, actor.wheelSpin)
        updateDoor(actor)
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
