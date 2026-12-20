package com.bengkel.life.world

import com.badlogic.gdx.graphics.Camera
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.world.assets.AlatBengkelAsset
import com.bengkel.life.world.assets.AssetBuilder
import com.bengkel.life.world.assets.AssetGroup
import com.bengkel.life.world.assets.BangunanAsset
import com.bengkel.life.world.assets.MobilAsset
import com.bengkel.life.world.assets.MobilResult
import com.bengkel.life.world.assets.MobilType
import com.bengkel.life.world.assets.MotorAsset
import com.bengkel.life.world.assets.MotorType
import com.bengkel.life.world.assets.Palette
import com.bengkel.life.world.assets.WargaAsset
import com.bengkel.life.world.assets.col
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.math.sqrt

private data class CullableInstance(
    val instance: ModelInstance,
    val center: Vector3,
    val boundingRadiusSq: Float
)

private class WargaWalker(
    val group: AssetGroup,
    val from: Vector3,
    val to: Vector3,
    val speed: Float,
    var progress: Float
)

private class TrafficVehicle(
    val group: AssetGroup,
    var x: Float,
    val z: Float,
    val direction: Float, // +1 ke timur, -1 ke barat
    val baseSpeed: Float,
    val wheelRadius: Float,
    var speed: Float = baseSpeed,
    var wheelSpinDeg: Float = 0f
)

/**
 * Dunia 3D Bengkel Life Simulator.
 *
 * Semua visual memakai aset prosedural detail di paket
 * [com.bengkel.life.world.assets]: warga berjalan, mobil, toko bangunan,
 * dan alat bengkel — bukan lagi kotak prototipe. Tekstur papan nama dll.
 * ada di folder `assets/textures`.
 */
class WorkshopWorld3D(
    private val physicsWorld: BulletPhysicsWorld
) : Disposable {

    private val sunLight = DirectionalLight().set(0.85f, 0.82f, 0.75f, -0.5f, -0.8f, -0.4f)
    private val ambientAttr = ColorAttribute(ColorAttribute.AmbientLight, 0.44f, 0.44f, 0.48f, 1f)

    val environment: Environment = Environment().apply {
        set(ambientAttr)
        add(sunLight)
    }

    private val assets = AssetBuilder()
    private val cullables = mutableListOf<CullableInstance>()
    private val wargaWalkers = mutableListOf<WargaWalker>()
    private val trafficVehicles = mutableListOf<TrafficVehicle>()
    private val dynamicGroups = mutableListOf<AssetGroup>()

    private lateinit var serviceCar: MobilResult
    private var statusBeacon: AssetGroup? = null
    private var beaconPulseTimer: Float = 0f
    private var elapsed: Float = 0f

    var maxRenderDistanceSq: Float = 64f * 64f

    init {
        buildEnvironment()
        buildBoundary()
        buildWorkshopInterior()
        buildVehicles()
        buildMotors()
        buildWarga()
    }

    // ------------------------------------------------------------------
    // Registrasi aset statis (dengan culling) & collider
    // ------------------------------------------------------------------

    private fun addStatic(group: AssetGroup, x: Float, y: Float, z: Float, yawDeg: Float = 0f): AssetGroup {
        group.place(x, y, z, yawDeg)
        for (part in group.parts) {
            val center = group.worldCenter(part)
            val radius = (part.radius * group.scaleFactor).coerceAtLeast(0.35f)
            cullables.add(CullableInstance(part.instance, center, radius * radius))
        }
        return group
    }

    private fun addCollider(
        sizeX: Float, sizeY: Float, sizeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        target: InteractableTarget? = null
    ) {
        physicsWorld.addStaticBox(
            halfExtents = Vector3(sizeX * 0.5f, sizeY * 0.5f, sizeZ * 0.5f),
            centerPosition = Vector3(centerX, centerY, centerZ),
            userData = target
        )
    }

    // ------------------------------------------------------------------
    // Lingkungan: tanah, jalan, bangunan
    // ------------------------------------------------------------------

    private fun buildEnvironment() {
        val ground = AssetGroup()
        // tanah rumput
        assets.box(ground, 96f, 0.5f, 96f, 0f, -0.26f, 4f, Palette.GRASS)
        // halaman depan bengkel (paving)
        assets.box(ground, 30f, 0.08f, 5.5f, 0f, 0.02f, 7.25f, Palette.CONCRETE, tex = "floor_concrete.png")
        // jalan raya
        assets.box(ground, 96f, 0.08f, 8f, 0f, 0.02f, 14f, Palette.ASPHALT)
        // trotoar seberang (depan toko bangunan)
        assets.box(ground, 96f, 0.16f, 1.9f, 0f, 0.08f, 18.95f, Palette.CURB)
        assets.box(ground, 96f, 0.16f, 0.35f, 0f, 0.08f, 10.15f, Palette.CURB)
        // marka tengah putus-putus
        var mx = -46f
        while (mx <= 46f) {
            if (abs(mx - 8f) > 3.2f) { // kosongkan area zebra cross
                assets.box(ground, 2.2f, 0.02f, 0.18f, mx, 0.075f, 14f, Palette.YELLOW_LINE)
            }
            mx += 4.4f
        }
        // area parkir paving: samping toko bangunan & depan toko suku cadang
        assets.box(ground, 6f, 0.08f, 8f, 11.5f, 0.02f, 22.5f, Palette.CONCRETE, tex = "floor_concrete.png")
        assets.box(ground, 12f, 0.08f, 2.6f, -19f, 0.02f, 8.9f, Palette.CONCRETE, tex = "floor_concrete.png")
        // garis tepi jalan
        assets.box(ground, 96f, 0.02f, 0.16f, 0f, 0.075f, 10.55f, Palette.WHITE)
        assets.box(ground, 96f, 0.02f, 0.16f, 0f, 0.075f, 17.45f, Palette.WHITE)
        // zebra cross
        for (i in 0 until 6) {
            assets.box(ground, 2.6f, 0.02f, 0.62f, 8f, 0.075f, 10.9f + i * 1.28f, Palette.WHITE)
        }
        addStatic(ground, 0f, 0f, 0f)
        addCollider(96f, 0.5f, 96f, 0f, -0.26f, 4f)

        // Bengkel utama
        addStatic(BangunanAsset.bengkelUtama(assets), 0f, 0f, 0f)
        addCollider(24f, 4.6f, 0.6f, 0f, 2.3f, -10f)
        addCollider(0.6f, 4.6f, 20f, -12f, 2.3f, 0f)
        addCollider(0.6f, 4.6f, 20f, 12f, 2.3f, 0f)
        addCollider(5.2f, 3.2f, 0.5f, -8.7f, 1.6f, 10f) // rolling door kiri
        addCollider(5.2f, 3.2f, 0.5f, 8.7f, 1.6f, 10f)  // rolling door kanan

        // Toko bangunan di seberang jalan (menghadap bengkel)
        addStatic(BangunanAsset.tokoBangunan(assets), 0f, 0f, 27f, 180f)
        addCollider(15f, 4.8f, 7.5f, 0f, 2.4f, 27f)
        addCollider(3.4f, 1.1f, 1.4f, -5.2f, 0.55f, 21.4f) // palet bata
        addCollider(2.8f, 0.9f, 1.2f, -1.4f, 0.45f, 21.25f) // karung semen
        addCollider(2.4f, 1.3f, 1.2f, 4.35f, 0.65f, 21.25f) // rak pipa

        // Bangunan tetangga sesuai lokasi kota
        addStatic(BangunanAsset.tokoSukuCadang(assets), -19f, 0f, 4f, 0f)
        addCollider(10f, 4.2f, 7f, -19f, 2.1f, 4f)
        addStatic(BangunanAsset.spbu(assets), 19f, 0f, 2f, 0f)
        addCollider(8f, 3.6f, 6f, 19f, 1.8f, -0.5f)
        addCollider(5.6f, 1.6f, 1.5f, 19f, 0.8f, 6.6f) // pulau pompa
        addStatic(BangunanAsset.rumah(assets), -21f, 0f, -17f, 38f)
        addCollider(9.5f, 3.6f, 8f, -21f, 1.8f, -17f)
        addStatic(BangunanAsset.bengkelPesaing(assets), 21f, 0f, -17f, -38f)
        addCollider(11f, 4.4f, 8.5f, 21f, 2.2f, -17f)

        // Pohon, lampu jalan, semak
        // Semua pohon di trotoar/rumput, TIDAK ada yang di aspal (jalan z 10..18)
        val treeSpots = listOf(
            Triple(-15f, 8.9f, 1.05f), Triple(15f, 8.9f, 0.95f),
            Triple(-11f, 19.55f, 1.1f), Triple(11.5f, 19.55f, 1.0f),
            Triple(-26f, 8.6f, 1.2f), Triple(27f, 8.6f, 1.15f),
            Triple(-14f, -13f, 1.0f), Triple(14.5f, -12.5f, 1.05f),
            Triple(-30f, -2f, 1.1f), Triple(30f, -4f, 1.05f),
            Triple(-29f, 25f, 1.15f), Triple(29f, 25f, 1.0f)
        )
        for ((tx, tz, ts) in treeSpots) {
            addStatic(BangunanAsset.pohon(assets, ts), tx, 0f, tz, tx * 7f)
            addCollider(0.45f, 2.2f, 0.45f, tx, 1.1f, tz)
        }
        for ((lx, lz, lyaw) in listOf(
            Triple(-9f, 9.55f, 0f), Triple(13f, 9.55f, 0f),
            Triple(-13f, 18.45f, 180f), Triple(12.5f, 18.45f, 180f)
        )) {
            addStatic(BangunanAsset.lampuJalan(assets), lx, 0f, lz, lyaw)
            addCollider(0.35f, 3f, 0.35f, lx, 1.5f, lz)
        }
        for ((sx, sz) in listOf(-13.2f to 9.5f, 13.2f to 9.5f, -8.6f to 20.3f, 8.6f to 20.3f, -15f to -8f, 15.5f to -7f)) {
            addStatic(BangunanAsset.semak(assets), sx, 0f, sz, sx * 11f)
        }

        // Awan & bukit latar
        val sky = AssetGroup()
        for ((cx, cy, cz, cs) in listOf(
            listOf(-26f, 24f, -34f, 1.3f), listOf(8f, 27f, -40f, 1.6f),
            listOf(30f, 23f, 26f, 1.2f), listOf(-32f, 26f, 30f, 1.45f)
        )) {
            assets.sphere(sky, 3.2f * cs, cx, cy, cz, Palette.WHITE, sx = 1.7f, sy = 0.42f, sz = 0.9f, emissive = true)
            assets.sphere(sky, 2.2f * cs, cx + 3.4f * cs, cy + 0.5f, cz, Palette.WHITE, sx = 1.5f, sy = 0.45f, emissive = true)
            assets.sphere(sky, 1.9f * cs, cx - 3.2f * cs, cy + 0.3f, cz + 0.6f, Palette.WHITE, sx = 1.4f, sy = 0.42f, emissive = true)
        }
        assets.sphere(sky, 26f, -38f, -6f, -52f, Palette.GRASS_DARK, sy = 0.34f)
        assets.sphere(sky, 30f, 34f, -7f, -56f, col(0x46683C), sy = 0.32f)
        addStatic(sky, 0f, 0f, 0f)
    }


    // ------------------------------------------------------------------
    // Pembatas ujung map: tembok keliling kota + gapura jalan
    // ------------------------------------------------------------------

    private fun buildBoundary() {
        val minX = MapBounds.MIN_X; val maxX = MapBounds.MAX_X
        val minZ = MapBounds.MIN_Z; val maxZ = MapBounds.MAX_Z
        val wallH = 2.3f

        // Satu segmen tembok lurus dari (x1,z1) ke (x2,z2), sumbu sejajar X atau Z
        fun wallSegment(x1: Float, z1: Float, x2: Float, z2: Float) {
            val g = AssetGroup()
            val lengthX = abs(x2 - x1)
            val lengthZ = abs(z2 - z1)
            val length = maxOf(lengthX, lengthZ)
            val cx = (x1 + x2) / 2f
            val cz = (z1 + z2) / 2f
            val alongX = lengthX >= lengthZ
            // badan tembok bata + lis beton atas + fondasi
            assets.box(g, if (alongX) length else 0.6f, wallH, if (alongX) 0.6f else length,
                cx, wallH / 2f, cz, Palette.WHITE, tex = "wall_brick.png")
            assets.box(g, if (alongX) length else 0.85f, 0.22f, if (alongX) 0.85f else length,
                cx, wallH + 0.11f, cz, Palette.CONCRETE)
            assets.box(g, if (alongX) length else 0.9f, 0.35f, if (alongX) 0.9f else length,
                cx, 0.17f, cz, Palette.STEEL_DARK)
            // pilar berkala + lampu kecil di atasnya
            val pillarCount = (length / 8.5f).toInt().coerceAtLeast(1)
            for (i in 0..pillarCount) {
                val t = i.toFloat() / pillarCount
                val px = x1 + (x2 - x1) * t
                val pz = z1 + (z2 - z1) * t
                assets.box(g, 0.95f, wallH + 0.75f, 0.95f, px, (wallH + 0.75f) / 2f, pz, col(0x8A6A52))
                assets.box(g, 1.15f, 0.18f, 1.15f, px, wallH + 0.84f, pz, Palette.CONCRETE)
                assets.sphere(g, 0.17f, px, wallH + 1.12f, pz, Palette.HEADLIGHT, emissive = true)
            }
            // semak di sisi dalam tembok
            val bushCount = (length / 4.2f).toInt()
            for (i in 0 until bushCount) {
                val t = (i + 0.5f) / bushCount
                var bx = x1 + (x2 - x1) * t
                var bz = z1 + (z2 - z1) * t
                // geser ke arah dalam kota
                if (alongX) bz += if (cz < 4f) 0.95f else -0.95f
                else bx += if (cx < 0f) 0.95f else -0.95f
                assets.sphere(g, 0.55f, bx, 0.48f, bz, if (i % 2 == 0) Palette.LEAF else Palette.LEAF_LIGHT, sy = 0.82f)
                assets.sphere(g, 0.38f, bx + 0.35f, 0.40f, bz + 0.15f, Palette.LEAF, sy = 0.8f)
            }
            addStatic(g, 0f, 0f, 0f)
            addCollider(
                if (alongX) length else 0.9f, wallH + 0.6f, if (alongX) 0.9f else length,
                cx, (wallH + 0.6f) / 2f, cz
            )
        }

        // Utara & selatan penuh; timur & barat berlubang di jalan raya (gapura)
        wallSegment(minX, minZ, maxX, minZ)
        wallSegment(minX, maxZ, maxX, maxZ)
        wallSegment(minX, minZ, minX, MapBounds.ROAD_MIN_Z)
        wallSegment(minX, MapBounds.ROAD_MAX_Z, minX, maxZ)
        wallSegment(maxX, minZ, maxX, MapBounds.ROAD_MIN_Z)
        wallSegment(maxX, MapBounds.ROAD_MAX_Z, maxX, maxZ)

        // Gapura di kedua ujung jalan + collider tak terlihat untuk pemain
        // (mobil & motor lalu lintas tetap bisa lewat di bawahnya)
        for (side in listOf(-1f, 1f)) {
            val gx = side * maxX
            val g = AssetGroup()
            for (pz in listOf(MapBounds.ROAD_MIN_Z - 0.6f, MapBounds.ROAD_MAX_Z + 0.6f)) {
                assets.box(g, 1.15f, 5.6f, 1.15f, gx, 2.8f, pz, col(0x8A6A52))
                assets.box(g, 1.45f, 0.35f, 1.45f, gx, 5.75f, pz, Palette.CONCRETE)
                assets.box(g, 1.35f, 0.5f, 1.35f, gx, 0.25f, pz, Palette.STEEL_DARK)
                assets.sphere(g, 0.22f, gx, 6.15f, pz, Palette.HEADLIGHT, emissive = true)
            }
            assets.box(g, 0.7f, 1.5f, 11.4f, gx, 5.15f, 14f, col(0x14532D), gloss = true)
            assets.box(g, 9.6f, 1.28f, 0.18f, gx - side * 0.42f, 5.15f, 14f,
                Palette.WHITE, tex = "sign_gapura.png", ry = if (side > 0) -90f else 90f,
                emissive = true, texFit = true)
            assets.box(g, 0.9f, 0.3f, 11.8f, gx, 6.05f, 14f, Palette.CONCRETE)
            addStatic(g, 0f, 0f, 0f)
            // penghalang pemain di celah jalan (kendaraan NPC tidak terpengaruh)
            addCollider(0.9f, 3.2f, MapBounds.ROAD_MAX_Z - MapBounds.ROAD_MIN_Z,
                gx, 1.6f, (MapBounds.ROAD_MIN_Z + MapBounds.ROAD_MAX_Z) / 2f)
        }

        // Gedung & pohon latar di luar tembok supaya ujung map tidak kosong
        val bgColors = listOf(col(0xB8A88F), col(0x9AA7B4), col(0xC4B49A), col(0xA89BB0), col(0xB0B8A8))
        val bgSpots = listOf(
            // x, z, yaw, lebar, tinggi
            listOf(-24f, -36f, 0f, 11f, 13f), listOf(-6f, -38f, 0f, 13f, 17f),
            listOf(14f, -36f, 0f, 10f, 11f), listOf(28f, -34f, 0f, 9f, 15f),
            listOf(-20f, 44f, 180f, 12f, 14f), listOf(2f, 46f, 180f, 14f, 18f),
            listOf(24f, 44f, 180f, 10f, 12f),
            listOf(-43f, -12f, 90f, 11f, 14f), listOf(-44f, 26f, 90f, 10f, 11f),
            listOf(43f, -14f, -90f, 12f, 16f), listOf(44f, 28f, -90f, 10f, 12f)
        )
        bgSpots.forEachIndexed { i, spot ->
            addStatic(
                BangunanAsset.gedungLatar(assets, spot[3], spot[4], 8f, bgColors[i % bgColors.size]),
                spot[0], 0f, spot[1], spot[2]
            )
        }
        for ((tx, tz) in listOf(
            -38f to -24f, -38f to 2f, 38f to -22f, 38f to 4f,
            -28f to 40f, 16f to 41f, -14f to -33f, 22f to -32f
        )) {
            addStatic(BangunanAsset.pohon(assets, 1.35f), tx, 0f, tz, tx * 5f)
        }
    }

    // ------------------------------------------------------------------
    // Interior bengkel: alat-alat + target interaksi lama
    // ------------------------------------------------------------------

    private fun buildWorkshopInterior() {
        addStatic(AlatBengkelAsset.mejaKerja(assets), -6.5f, 0.10f, -8.85f, 0f)
        addCollider(3.6f, 1.7f, 1.3f, -6.5f, 0.95f, -8.85f,
            InteractableTarget("workbench_main", "Meja Kerja Mekanik", InteractableKind.WORKBENCH))

        addStatic(AlatBengkelAsset.rakSukuCadang(assets), -11.05f, 0.10f, -2f, 90f)
        addCollider(1.2f, 2.5f, 3.2f, -11.05f, 1.35f, -2f,
            InteractableTarget("parts_rack", "Rak Suku Cadang", InteractableKind.PARTS_RACK))

        addStatic(AlatBengkelAsset.kompresor(assets), 8.6f, 0.10f, -7.6f, -18f)
        addCollider(2.2f, 1.8f, 1.5f, 8.6f, 0.95f, -7.6f,
            InteractableTarget("compressor_main", "Kompresor Bengkel", InteractableKind.COMPRESSOR))

        // Lift dua tiang mengelilingi mobil servis
        addStatic(AlatBengkelAsset.liftDuaTiang(assets), 0f, 0.10f, -2.5f, 0f)
        addCollider(0.55f, 3.3f, 0.7f, -1.85f, 1.75f, -2.5f)
        addCollider(0.55f, 3.3f, 0.7f, 1.85f, 1.75f, -2.5f)

        addStatic(AlatBengkelAsset.kabinetPerkakas(assets), 3.4f, 0.10f, -6.6f, 16f)
        addCollider(1.05f, 1.35f, 0.7f, 3.4f, 0.75f, -6.6f)
        addStatic(AlatBengkelAsset.kabinetPerkakas(assets, Palette.BLUE_LIFT), -3.6f, 0.10f, -6.9f, -12f)
        addStatic(AlatBengkelAsset.dongkrakBuaya(assets), -2.6f, 0.10f, 0.8f, 145f)
        addStatic(AlatBengkelAsset.tumpukanBan(assets, 4), 10.7f, 0.10f, -4.2f, 10f)
        addCollider(1.5f, 1.3f, 1.0f, 10.7f, 0.7f, -4.2f)
        addStatic(AlatBengkelAsset.tumpukanBan(assets, 3), -10.8f, 0.10f, 3.2f, -14f)
        addStatic(AlatBengkelAsset.mesinBan(assets), 10.8f, 0.10f, 1.8f, -90f)
        addCollider(1.1f, 2.1f, 1.1f, 10.8f, 1.1f, 1.8f)
        addStatic(AlatBengkelAsset.standMesin(assets), -4.6f, 0.10f, -5.9f, 32f)
        addCollider(1.0f, 1.5f, 1.1f, -4.6f, 0.8f, -5.9f)
        addStatic(AlatBengkelAsset.lampuKerja(assets), -3.1f, 0.10f, -4.6f, 55f)
        addStatic(AlatBengkelAsset.kipasAngin(assets), 6.9f, 0.10f, -9.1f, 0f)

        val drumColors = listOf(Palette.BLUE_LIFT, Palette.BLACK, col(0x3E7C4F))
        drumColors.forEachIndexed { i, c ->
            addStatic(AlatBengkelAsset.drumOli(assets, c), -10.9f, 0.10f, 6.2f + i * 0.78f, i * 40f)
        }
        addCollider(0.8f, 1.0f, 2.4f, -10.9f, 0.55f, 7.0f)

        // Kerucut pengaman di halaman depan
        for ((cx, cz) in listOf(-4.2f to 8.6f, 4.2f to 8.6f, -4.2f to 5.4f, 4.2f to 5.4f)) {
            addStatic(AlatBengkelAsset.coneLaluLintas(assets), cx, 0.06f, cz, cx * 9f)
        }
    }

    // ------------------------------------------------------------------
    // Kendaraan: mobil servis, parkir, lalu lintas
    // ------------------------------------------------------------------

    private fun buildVehicles() {
        // Mobil servis di lift (warna bisa diganti sistem servis)
        serviceCar = MobilAsset.create(assets, MobilType.SEDAN, col(0x2E7FB8), uniqueBody = true)
        addStatic(serviceCar.group, 0f, 0.10f, -2.5f, 0f)
        addCollider(2.0f, 1.7f, 4.5f, 0f, 0.95f, -2.5f,
            InteractableTarget("service_bay", "Kendaraan Servis", InteractableKind.SERVICE_VEHICLE))

        // Beacon indikator status di atas mobil servis
        val beacon = AssetGroup()
        assets.box(beacon, 0.46f, 0.26f, 0.46f, 0f, 0f, 0f, col(0x40BFE8), emissive = true, unique = true)
        assets.box(beacon, 0.56f, 0.07f, 0.56f, 0f, -0.17f, 0f, Palette.STEEL_DARK)
        beacon.place(0f, 2.15f, -2.5f)
        statusBeacon = beacon
        dynamicGroups.add(beacon)

        // Mobil parkir
        val parked = listOf(
            Triple(MobilType.MPV, col(0xC0C6CC), Triple(-7.6f, 6.9f, 90f)),
            Triple(MobilType.HATCHBACK, col(0xC0392B), Triple(7.8f, 6.9f, 90f)),
            Triple(MobilType.PICKUP, col(0x2E7D4F), Triple(11.5f, 22.5f, 180f)),
            Triple(MobilType.SEDAN, col(0x22262B), Triple(19f, 4.7f, 90f)),
            Triple(MobilType.MPV, col(0x7A4A21), Triple(-19f, 8.9f, 90f))
        )
        for ((type, color, pos) in parked) {
            val car = MobilAsset.create(assets, type, color)
            addStatic(car.group, pos.first, 0.06f, pos.second, pos.third)
            val alongX = abs(sin(Math.toRadians(pos.third.toDouble()))) > 0.5
            addCollider(
                if (alongX) 4.5f else 2.0f, 1.7f, if (alongX) 2.0f else 4.5f,
                pos.first, 0.9f, pos.second
            )
        }

        // Lalu lintas di jalan raya
        val trafficSpecs = listOf(
            Triple(MobilType.MPV, col(0xE8E8E8), Triple(-26f, 12.15f, 1f)),
            Triple(MobilType.HATCHBACK, col(0xF2C230), Triple(14f, 12.15f, 1f)),
            Triple(MobilType.SEDAN, col(0x5B2C6F), Triple(30f, 15.85f, -1f)),
            Triple(MobilType.PICKUP, col(0xB85C1E), Triple(-8f, 15.85f, -1f))
        )
        for ((index, spec) in trafficSpecs.withIndex()) {
            val (type, color, lane) = spec
            val car = MobilAsset.create(assets, type, color)
            val direction = lane.third
            car.group.place(lane.first, 0.06f, lane.second, if (direction > 0) 90f else -90f)
            dynamicGroups.add(car.group)
            trafficVehicles.add(
                TrafficVehicle(car.group, lane.first, lane.second, direction,
                    baseSpeed = 6.5f + index * 0.9f, wheelRadius = 0.345f)
            )
        }
    }


    // ------------------------------------------------------------------
    // Motor + pengendara: lalu lintas & parkir
    // ------------------------------------------------------------------

    private fun buildMotors() {
        val riders = MotorAsset.riderPresets()

        // Motor lalu lintas menyalip di sisi lajur mobil
        val trafficSpecs = listOf(
            // type, warna bodi, x awal, z lajur, arah, indeks pengendara, boncengan?
            listOf(MotorType.MATIC, col(0xC0392B), -18f, 10.85f, 1f, 0, false),
            listOf(MotorType.BEBEK, col(0x1F5FA8), 22f, 10.85f, 1f, 1, false),
            listOf(MotorType.MATIC, col(0x22262B), 6f, 17.15f, -1f, 2, true),
            listOf(MotorType.MATIC, col(0xE8E8E8), -34f, 17.15f, -1f, 3, false)
        )
        for ((index, spec) in trafficSpecs.withIndex()) {
            val type = spec[0] as MotorType
            val color = spec[1] as Color
            val startX = spec[2] as Float
            val laneZ = spec[3] as Float
            val direction = spec[4] as Float
            val rider = riders[spec[5] as Int]
            val passenger = if (spec[6] as Boolean) riders[(spec[5] as Int) + 1] else null
            val motor = MotorAsset.create(assets, type, color, rider, passenger)
            motor.place(startX, 0.06f, laneZ, if (direction > 0) 90f else -90f)
            dynamicGroups.add(motor)
            trafficVehicles.add(
                TrafficVehicle(motor, startX, laneZ, direction,
                    baseSpeed = 8.0f + index * 0.8f, wheelRadius = 0.30f)
            )
        }

        // Motor parkir miring di standar samping (tanpa pengendara)
        val parked = listOf(
            Triple(MotorType.MATIC, col(0x2E7D4F), Triple(-5.25f, 8.85f, 96f)),
            Triple(MotorType.BEBEK, col(0xB85C1E), Triple(-4.4f, 8.85f, 84f)),
            Triple(MotorType.MATIC, col(0x5B2C6F), Triple(7.4f, 20.6f, -88f)),
            Triple(MotorType.MATIC, col(0xC0C6CC), Triple(14.2f, 8.8f, 90f))
        )
        for ((type, color, pos) in parked) {
            val motor = MotorAsset.create(assets, type, color, rider = null)
            motor.rollDeg = 9f // miring ke standar samping
            addStatic(motor, pos.first, 0.10f, pos.second, pos.third)
            addCollider(1.9f, 1.25f, 0.8f, pos.first, 0.65f, pos.second)
        }
    }

    // ------------------------------------------------------------------
    // Warga berjalan
    // ------------------------------------------------------------------

    private fun buildWarga() {
        val looks = WargaAsset.presets()
        fun walker(
            lookIndex: Int, from: Vector3, to: Vector3,
            speed: Float, startProgress: Float, scale: Float = 1f
        ) {
            val group = WargaAsset.create(assets, looks[lookIndex % looks.size])
            group.scaleFactor = scale
            group.place(from.x, from.y, from.z)
            dynamicGroups.add(group)
            wargaWalkers.add(WargaWalker(group, from, to, speed, startProgress))
        }

        // Trotoar depan bengkel & seberang toko bangunan
        walker(0, Vector3(-14f, 0.06f, 9.35f), Vector3(14f, 0.06f, 9.35f), 1.25f, 0.25f)
        walker(3, Vector3(15f, 0.16f, 18.9f), Vector3(-15f, 0.16f, 18.9f), 1.1f, 0.55f)
        // Ibu belanja di teras toko bangunan
        walker(4, Vector3(-6f, 0.12f, 20.35f), Vector3(6f, 0.12f, 20.35f), 0.7f, 0.4f)
        // Mekanik mondar-mandir di dalam bengkel
        walker(5, Vector3(2.9f, 0.10f, 2.8f), Vector3(2.9f, 0.10f, -5.6f), 1.0f, 0.15f)
        // Anak sekolah di trotoar seberang
        walker(6, Vector3(-17f, 0.16f, 18.9f), Vector3(-3f, 0.16f, 18.9f), 1.55f, 0.7f, scale = 0.74f)
        // Bapak peci jalan ke arah SPBU
        walker(2, Vector3(13f, 0.06f, 9.35f), Vector3(23.5f, 0.06f, 9.35f), 0.95f, 0.3f)
        // Pemuda menyeberang zebra cross
        walker(1, Vector3(8f, 0.10f, 18.6f), Vector3(8f, 0.06f, 9.6f), 1.35f, 0.1f)
        // Pelanggan menunggu di samping mobil servis (hampir diam)
        walker(7, Vector3(3.1f, 0.10f, 0.9f), Vector3(3.1f, 0.10f, 1.15f), 0.12f, 0f)
    }

    // ------------------------------------------------------------------
    // Update & render
    // ------------------------------------------------------------------

    fun updateVisualState(delta: Float, hourOfDay: Float, beaconColor: Color, readyForPickup: Boolean) {
        val clamped = delta.coerceAtMost(0.05f)
        elapsed += clamped

        // Pencahayaan siang/malam
        val daylightFactor = when {
            hourOfDay in 7f..17f -> 1.0f
            hourOfDay in 5f..7f -> (hourOfDay - 5f) / 2f
            hourOfDay in 17f..19.5f -> 1.0f - ((hourOfDay - 17f) / 2.5f)
            else -> 0.18f
        }.coerceIn(0.18f, 1.0f)
        ambientAttr.color.set(
            0.16f + 0.28f * daylightFactor,
            0.17f + 0.27f * daylightFactor,
            0.22f + 0.26f * daylightFactor,
            1f
        )
        sunLight.color.set(0.92f * daylightFactor, 0.84f * daylightFactor, 0.72f * daylightFactor, 1f)

        // Beacon status servis
        beaconPulseTimer += clamped * (if (readyForPickup) 7.0f else 2.5f)
        val pulseOffset = if (readyForPickup) abs(sin(beaconPulseTimer)) * 0.25f else 0f
        statusBeacon?.let { beacon ->
            beacon.place(0f, 2.15f + pulseOffset, -2.5f)
            beacon.parts.firstOrNull()?.instance?.materials?.firstOrNull()
                ?.set(ColorAttribute.createDiffuse(beaconColor))
        }

        // Warga berjalan bolak-balik di jalurnya
        for (walker in wargaWalkers) {
            val length = walker.from.dst(walker.to).coerceAtLeast(0.01f)
            walker.progress += clamped * walker.speed / length
            val cycle = walker.progress % 2f
            val t = if (cycle <= 1f) cycle else 2f - cycle
            val forward = cycle <= 1f
            val pos = Vector3(walker.from).lerp(walker.to, t)
            val dirX = (walker.to.x - walker.from.x) * if (forward) 1f else -1f
            val dirZ = (walker.to.z - walker.from.z) * if (forward) 1f else -1f
            walker.group.position.set(pos)
            walker.group.yawDeg = Math.toDegrees(atan2(dirX.toDouble(), dirZ.toDouble())).toFloat()
            val swing = (walker.speed / 1.25f).coerceIn(0.06f, 1f)
            walker.group.update(elapsed * (0.75f + walker.speed * 0.35f), swing, 0f)
        }

        // Kendaraan lalu lintas (mobil & motor) + putaran roda.
        // Disiplin lajur: jaga jarak dengan kendaraan sejalur di depan
        // (tidak saling menembus saat menyusul) dan berhenti sebelum
        // zebra cross kalau ada warga yang sedang menyeberang.
        val crossingWarga = wargaWalkers.getOrNull(6)?.group?.position
        for (vehicle in trafficVehicles) {
            var targetSpeed = vehicle.baseSpeed
            for (other in trafficVehicles) {
                if (other === vehicle) continue
                if (other.direction != vehicle.direction) continue
                if (abs(other.z - vehicle.z) > 0.6f) continue
                var gap = (other.x - vehicle.x) * vehicle.direction
                if (gap < -46f) gap += 92f
                if (gap in 0.1f..9f) {
                    targetSpeed = minOf(targetSpeed, other.speed * (gap / 9f).coerceIn(0.15f, 1f))
                }
            }
            if (crossingWarga != null &&
                crossingWarga.z in 10.4f..17.6f &&
                abs(crossingWarga.z - vehicle.z) < 1.6f
            ) {
                val distToZebra = (8f - vehicle.x) * vehicle.direction
                if (distToZebra in 3.2f..11f) {
                    targetSpeed = minOf(targetSpeed, vehicle.baseSpeed * ((distToZebra - 3.2f) / 7.8f).coerceIn(0f, 1f))
                } else if (distToZebra in 0f..3.2f) {
                    targetSpeed = 0f
                }
            }
            // akselerasi/rem halus
            vehicle.speed += (targetSpeed - vehicle.speed).coerceIn(-9f * clamped, 3.5f * clamped)
            vehicle.x += vehicle.direction * vehicle.speed * clamped
            if (vehicle.x > 46f) vehicle.x = -46f
            if (vehicle.x < -46f) vehicle.x = 46f
            vehicle.wheelSpinDeg = (vehicle.wheelSpinDeg +
                vehicle.direction * vehicle.speed * clamped / vehicle.wheelRadius * 57.2958f) % 360f
            vehicle.group.position.set(vehicle.x, 0.06f, vehicle.z)
            vehicle.group.yawDeg = if (vehicle.direction > 0) 90f else -90f
            vehicle.group.update(elapsed, 0f, vehicle.wheelSpinDeg)
        }
    }

    fun setVehicleColor(color: Color) {
        serviceCar.setBodyColor(color)
    }

    fun render(modelBatch: ModelBatch, camera: Camera) {
        val camPos = camera.position
        for (item in cullables) {
            val distSq = camPos.dst2(item.center)
            if (distSq <= maxRenderDistanceSq &&
                camera.frustum.sphereInFrustum(item.center, sqrt(item.boundingRadiusSq))
            ) {
                modelBatch.render(item.instance, environment)
            }
        }
        // Aset bergerak (warga, lalu lintas, beacon) selalu digambar
        for (group in dynamicGroups) {
            if (camPos.dst2(group.position) <= maxRenderDistanceSq) {
                group.render(modelBatch, environment)
            }
        }
    }

    override fun dispose() {
        assets.dispose()
        cullables.clear()
        dynamicGroups.clear()
        wargaWalkers.clear()
        trafficVehicles.clear()
    }
}
