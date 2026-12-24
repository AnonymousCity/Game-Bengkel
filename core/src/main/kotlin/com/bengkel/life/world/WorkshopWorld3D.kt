package com.bengkel.life.world

import com.badlogic.gdx.graphics.Camera
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.model.MeshPart
import com.badlogic.gdx.graphics.g3d.model.Node
import com.badlogic.gdx.graphics.g3d.model.NodePart
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.physics.bullet.dynamics.btRigidBody
import com.bengkel.life.progress.WorkshopFacilityUpgrade
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.workshop.CustomerOrder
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
import com.bengkel.life.world.assets.AssetPart
import com.bengkel.life.world.assets.WargaAsset
import com.bengkel.life.world.assets.WargaLook
import com.bengkel.life.world.assets.WargaStyle
import com.bengkel.life.world.assets.col
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

private data class CullableInstance(
    val instance: ModelInstance,
    val center: Vector3,
    val radius: Float,
    /** 0 inti, 1 detail, 2 mikro (lihat AssetPart.detailLevel). */
    val detailLevel: Int = 0
)

/** Part statis menunggu penggabungan geometri di akhir pembangunan dunia. */
private class PendingStaticPart(
    val part: AssetPart,
    val center: Vector3,
    val radius: Float,
    val mergeable: Boolean
)

private class WargaWalker(
    val group: AssetGroup,
    val from: Vector3,
    val to: Vector3,
    val speed: Float,
    var progress: Float
) {
    // v8: dihitung sekali (dulu dst() + alokasi Vector3 tiap frame/warga).
    val length: Float = from.dst(to).coerceAtLeast(0.01f)
    val yawForward: Float = Math.toDegrees(atan2((to.x - from.x).toDouble(), (to.z - from.z).toDouble())).toFloat()
    val yawBackward: Float = yawForward + 180f
    /** Yaw tampil saat ini; berputar halus di titik balik (v14). */
    var currentYaw: Float = yawForward
    /** Delta terakumulasi saat update di-throttle karena jauh dari kamera. */
    var pendingDelta: Float = 0f
}

/**
 * Rute lalu lintas loop persegi panjang v9 dari titik sudut lajur,
 * dengan sudut dibulatkan (busur sampel) supaya kendaraan berbelok
 * halus di persimpangan, bukan pivot di satu titik. Posisi/yaw
 * diambil dari jarak tempuh sepanjang rute (wrap = loop mulus,
 * tidak ada teleport).
 */
private class TrafficRoute(corners: List<Vector3>, cornerRadius: Float = 4f) {
    private val points = mutableListOf<Vector3>()
    private val cumulative = mutableListOf<Float>()
    private val cornerDistances = mutableListOf<Float>()
    val totalLength: Float

    init {
        val n = corners.size
        for (i in 0 until n) {
            val prev = corners[(i - 1 + n) % n]
            val corner = corners[i]
            val next = corners[(i + 1) % n]
            val inDir = Vector3(corner).sub(prev).nor()
            val outDir = Vector3(next).sub(corner).nor()
            val arcStart = Vector3(corner).mulAdd(inDir, -cornerRadius)
            val arcEnd = Vector3(corner).mulAdd(outDir, cornerRadius)
            points.add(arcStart)
            // sampel busur kuadratik arcStart -> corner -> arcEnd
            for (step in 1..3) {
                val t = step / 4f
                val a = Vector3(arcStart).lerp(corner, t)
                val b = Vector3(corner).lerp(arcEnd, t)
                points.add(a.lerp(b, t))
            }
            points.add(arcEnd)
        }
        var acc = 0f
        for (i in points.indices) {
            cumulative.add(acc)
            val next = points[(i + 1) % points.size]
            acc += points[i].dst(next)
        }
        totalLength = acc
        // jarak titik tengah busur tiap sudut (untuk melambat saat belok)
        for (i in 0 until n) {
            cornerDistances.add(cumulative[i * 5 + 2])
        }
    }

    private fun segmentAt(dist: Float): Int {
        var d = dist % totalLength
        if (d < 0f) d += totalLength
        var lo = 0
        var hi = cumulative.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (cumulative[mid] <= d) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** Posisi + arah hadap (yaw derajat aset, +Z lokal) pada jarak [dist]. */
    fun posAt(dist: Float, outPos: Vector3): Float {
        var d = dist % totalLength
        if (d < 0f) d += totalLength
        val i = segmentAt(d)
        val a = points[i]
        val b = points[(i + 1) % points.size]
        val segLen = a.dst(b).coerceAtLeast(0.001f)
        val t = ((d - cumulative[i]) / segLen).coerceIn(0f, 1f)
        outPos.set(a).lerp(b, t)
        return Math.toDegrees(atan2((b.x - a.x).toDouble(), (b.z - a.z).toDouble())).toFloat()
    }

    /** Jarak terdekat ke titik belok berikutnya (melingkar). */
    fun distToCorner(dist: Float): Float {
        var best = Float.MAX_VALUE
        for (cd in cornerDistances) {
            var diff = (cd - dist) % totalLength
            if (diff < 0f) diff += totalLength
            if (diff < best) best = diff
        }
        return best
    }
}

private class TrafficVehicle(
    val group: AssetGroup,
    val route: TrafficRoute,
    var dist: Float,
    val baseSpeed: Float,
    val wheelRadius: Float,
    /** Panjang kendaraan untuk jaga jarak se-rute. */
    val length: Float,
    /** Offset lateral dari garis lajur (motor di tepi kiri lajur). */
    val lateralOffset: Float = 0f,
    var speed: Float = baseSpeed,
    var wheelSpinDeg: Float = 0f,
    var yawDeg: Float = 0f
) {
    /** Delta terakumulasi saat update di-throttle karena jauh dari kamera. */
    var pendingDelta: Float = 0f
    val tmpPos = Vector3()
    /** Collider Bullet (pemain tidak menembus kendaraan kota). */
    var collider: btRigidBody? = null
}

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

    /**
     * Lingkungan cahaya. Default v8 = hemat (ambient saja, tanpa
     * directional): shader DefaultShader tanpa directional light tidak
     * menghitung diffuse/specular per-vertex cahaya matahari, jauh lebih
     * ringan di GPU kelas bawah. Naikkan [lightingQuality] ke 1 untuk
     * pencahayaan penuh lama.
     */
    val environment: Environment = Environment().apply {
        set(ambientAttr)
    }
    private var sunInEnvironment = false

    private val assets = AssetBuilder()
    private val cullables = mutableListOf<CullableInstance>()
    private val pendingStatic = mutableListOf<PendingStaticPart>()
    private val mergedModels = mutableListOf<Model>()
    private val wargaWalkers = mutableListOf<WargaWalker>()
    private val trafficVehicles = mutableListOf<TrafficVehicle>()
    private val dynamicGroups = mutableListOf<AssetGroup>()

    // Rute lalu lintas loop v9 (titik sudut garis lajur; lajur kanan:
    // timur = pusat-1,85, barat = pusat+1,85, utara = pusat+1,5,
    // selatan = pusat-1,5). Rute berbagi jalan selalu berlawanan lajur.
    private val routeUtamaUtara = TrafficRoute(listOf(
        Vector3(39.5f, 0f, 12.15f), Vector3(39.5f, 0f, -23.15f),
        Vector3(-39.5f, 0f, -23.15f), Vector3(-39.5f, 0f, 12.15f)
    ))
    private val routeUtamaSelatan = TrafficRoute(listOf(
        Vector3(-57.5f, 0f, 15.85f), Vector3(-57.5f, 0f, 33.15f),
        Vector3(57.5f, 0f, 33.15f), Vector3(57.5f, 0f, 15.85f)
    ))
    private val routePerumahanBaru = TrafficRoute(listOf(
        Vector3(-54.5f, 0f, -26.85f), Vector3(54.5f, 0f, -26.85f),
        Vector3(54.5f, 0f, -40.15f), Vector3(-54.5f, 0f, -40.15f)
    ))
    private val routePertokoanSelatan = TrafficRoute(listOf(
        Vector3(-57.5f, 0f, 46.15f), Vector3(57.5f, 0f, 46.15f),
        Vector3(57.5f, 0f, 36.85f), Vector3(-57.5f, 0f, 36.85f)
    ))
    // 14.1.0: loop distrik baru memakai sambungan vertikal x=+-38
    // (lajur selatan x=+-39,5), jalan pertokoan z=48 lajur selatan
    // (z=49,85 arah barat, berlawanan lajur rute pertokoan lama) dan
    // jalan distrik baru z=74 lajur utara (z=72,15 arah timur).
    private val routeDistrikSelatan = TrafficRoute(listOf(
        Vector3(-39.5f, 0f, 72.15f), Vector3(39.5f, 0f, 72.15f),
        Vector3(39.5f, 0f, 49.85f), Vector3(-39.5f, 0f, 49.85f)
    ))

    /** Daftarkan kendaraan lalu lintas pada rute loop + part lampunya. */
    private fun addTraffic(
        group: AssetGroup, route: TrafficRoute, startDist: Float,
        baseSpeed: Float, wheelRadius: Float, length: Float,
        crowdPriority: Int, lateralOffset: Float = 0f
    ) {
        group.crowdPriority = crowdPriority
        val vehicle = TrafficVehicle(
            group, route, startDist, baseSpeed, wheelRadius, length, lateralOffset
        )
        vehicle.yawDeg = route.posAt(startDist, vehicle.tmpPos)
        // Posisi awal ikut offset lateral (sama seperti update), supaya
        // motor tidak tampil di garis tengah lajur pada frame pertama.
        val yawRad = Math.toRadians(vehicle.yawDeg.toDouble())
        group.place(
            vehicle.tmpPos.x + cos(yawRad).toFloat() * lateralOffset, 0.10f,
            vehicle.tmpPos.z - sin(yawRad).toFloat() * lateralOffset,
            vehicle.yawDeg
        )
        dynamicGroups.add(group)
        trafficVehicles.add(vehicle)
        dynamicLightParts.addAll(group.parts.filter { it.lightKind == 1 || it.lightKind == 2 })
        // Collider kendaraan kota mengikuti posisinya (v14).
        val half = if (length > 3f) Vector3(0.92f, 0.85f, 2.16f)
            else Vector3(0.34f, 0.65f, 0.95f)
        vehicle.collider = physicsWorld.addMovableBox(
            half, Vector3(group.position.x, 0.95f, group.position.z)
        )
        physicsWorld.moveBody(
            vehicle.collider!!, group.position.x, 0.95f, group.position.z, vehicle.yawDeg
        )
    }

    // Aktor pelanggan v10 (kendaraan + orang per order). Dibuat setelah
    // dynamicGroups siap; garasi awal kosong tanpa kendaraan pelanggan.
    private lateinit var customerActors: CustomerActorManager
    private var statusBeacon: AssetGroup? = null
    private var kasirGroup: AssetGroup? = null
    private var wartegVendorGroup: AssetGroup? = null
    private var pamanGroup: AssetGroup? = null
    private var signGroup: AssetGroup? = null
    // Peralatan upgrade: grup dinamis yang disembunyikan (skala ~0)
    // sampai upgrade-nya terbeli, lalu muncul di bengkel.
    private val upgradeGroups = mutableMapOf<String, AssetGroup>()
    private var upgradeVisualState: List<Boolean>? = null
    // Fasilitas upgrade v11: grup dinamis per fasilitas (skala ~0 sebelum
    // terbeli) + collider-nya yang diparkir di bawah tanah sampai aktif,
    // supaya tidak ada dinding tak terlihat sebelum fasilitas dibeli.
    private val facilityGroups = mutableMapOf<WorkshopFacilityUpgrade, AssetGroup>()
    private val facilityColliders =
        mutableMapOf<WorkshopFacilityUpgrade, MutableList<Pair<btRigidBody, Vector3>>>()
    private var facilityVisualState: Set<WorkshopFacilityUpgrade>? = null
    /** Tekstur panel tulisan prosedural (papan/spanduk/nama), dibuang di dispose. */
    private val signTextures = mutableListOf<Texture>()
    // Papan nama fasad dinamis v11 (nama bengkel pemain).
    private var nameSignGroup: AssetGroup? = null
    private var nameSignTexture: Texture? = null
    private var workshopNameShown: String? = null
    /** Part lampu dinamis (kendaraan lalu lintas, kepala lampu jalan, fasad). */
    private val dynamicLightParts = mutableListOf<AssetPart>()
    private var nightLightsOn: Boolean? = null

    // NPC quest fisik v9 + marker "!" di atas kepala (satu aktif)
    private val questNpcGroups = LinkedHashMap<String, AssetGroup>()
    private var questMarkerGroup: AssetGroup? = null
    private var activeQuestMarkerId: String? = null
    private var questIdlePendingDelta = 0f

    // ------------------------------------------------------------------
    // API publik 14.1.0: Warteg Sari Rasa & distrik selatan.
    // Parent (GameScreen) memakai ini untuk interaksi/menu warteg dan
    // penunjuk arah distrik; semua Vector3 adalah salinan baru.
    // ------------------------------------------------------------------

    /** Nama pedagang warteg (konstanta; sama dengan [WARTEG_VENDOR_NAME]). */
    val wartegVendorName: String get() = WARTEG_VENDOR_NAME

    /** Pusat bangunan Warteg Sari Rasa (x=-30, z=3, menghadap selatan). */
    val wartegPosition: Vector3 get() = Vector3(WARTEG_X, 0f, WARTEG_Z)

    /** Posisi Mbak Sari di belakang etalase, menghadap pelanggan (+Z). */
    val wartegVendorPosition: Vector3
        get() = wartegVendorGroup?.let { Vector3(it.position) }
            ?: Vector3(WARTEG_X, 0.14f, WARTEG_VENDOR_Z)

    /** Titik berdiri pemain di depan etalase (area bebas collider). */
    val wartegServePosition: Vector3 get() = Vector3(WARTEG_X, 0f, 6.9f)

    /** Pusat distrik baru Kampung Aether Selatan (jalan z=74). */
    val distrikSelatanPosition: Vector3 get() = Vector3(0f, 0f, 74f)

    /** Nama distrik baru di ujung selatan kota. */
    val distrikSelatanName: String get() = DISTRIK_SELATAN_NAME

    /** Posisi NPC quest per id (salinan; aman diubah pemanggil). */
    val questNpcPositions: Map<String, Vector3>
        get() = questNpcGroups.mapValues { Vector3(it.value.position) }

    /** Posisi NPC quest; menerima id penuh ("quest_npc_wijaya") atau pendek ("wijaya"). */
    fun questNpcPosition(id: String): Vector3? {
        val normalized = normalizeQuestNpcId(id)
        val group = questNpcGroups[normalized]
            ?: if (normalized == "quest_npc_paman") pamanGroup else null
        return group?.let { Vector3(it.position) }
    }

    /**
     * Nyalakan marker "!" di atas NPC quest [npcId] (id penuh/pendek),
     * atau matikan dengan null. Hanya satu marker aktif pada satu waktu.
     */
    fun setQuestMarker(npcId: String?) {
        val normalized = npcId?.let { normalizeQuestNpcId(it) }
        activeQuestMarkerId = if (normalized != null &&
            (questNpcGroups.containsKey(normalized) || normalized == "quest_npc_paman")
        ) normalized else null
        val marker = questMarkerGroup ?: return
        val target = activeQuestMarkerId?.let {
            questNpcGroups[it] ?: if (it == "quest_npc_paman") pamanGroup else null
        }
        if (target == null) {
            marker.scaleFactor = 0.001f
            marker.update(0f, 0f, 0f)
        } else {
            marker.scaleFactor = 0.72f
            marker.place(target.position.x, target.position.y + 2.35f, target.position.z)
        }
    }

    private fun normalizeQuestNpcId(id: String): String =
        if (id.startsWith("quest_npc_")) id else "quest_npc_$id"

    /** Jumlah cullable statis hasil merge + part individual (audit draw call). */
    val staticCullableCount: Int get() = cullables.size

    /** Jumlah grup dinamis (warga, lalu lintas, NPC, kepala lampu, marker). */
    val dynamicGroupCount: Int get() = dynamicGroups.size

    /** Draw call statis/dinamis frame render terakhir (audit performa). */
    var lastRenderStaticCalls: Int = 0
        private set
    var lastRenderDynamicCalls: Int = 0
        private set

    val trafficVehicleCount: Int get() = trafficVehicles.size
    val wargaWalkerCount: Int get() = wargaWalkers.size

    private var signBukaPart: AssetPart? = null
    private var signTutupPart: AssetPart? = null
    private var workshopOpenVisual: Boolean = false
    private var beaconPulseTimer: Float = 0f
    private var elapsed: Float = 0f

    // ------------------------------------------------------------------
    // Pengaturan grafis v8 — diisi GameScreen/MainMenuScreen dari
    // GameSettings (renderDistance, crowdDensity, npcDetail,
    // lightingQuality, detailDistance). Default = preset Rendah supaya
    // dunia tetap ringan walau pemanggil belum mengaturnya.
    // ------------------------------------------------------------------

    /** Kuadrat jarak render maksimum (meter^2). Default 48 m. */
    var maxRenderDistanceSq: Float = 48f * 48f

    /** Kuadrat jarak tampil part detail kecil. Default ~19 m. */
    var detailDistanceSq: Float = 19f * 19f

    /** Kepadatan warga/lalu lintas 0 sepi / 1 sedang / 2 ramai. */
    var crowdDensity: Int = 0
        set(value) { field = value.coerceIn(0, 2) }

    /** Detail NPC/kendaraan 0 hemat / 1 sedang / 2 penuh. */
    var npcDetailLevel: Int = 0
        set(value) { field = value.coerceIn(0, 2) }

    /**
     * Pencahayaan 0 hemat (ambient saja, tanpa directional/specular) /
     * 1 penuh. Mengubahnya langsung menambah/menghapus directional light
     * dari [environment], sehingga shader yang dipilih ModelBatch ikut
     * berubah (bukan sekadar menggelapkan warna matahari).
     */
    var lightingQuality: Int = 0
        set(value) {
            field = value.coerceIn(0, 1)
            if (field == 1 && !sunInEnvironment) {
                environment.add(sunLight)
                sunInEnvironment = true
            } else if (field == 0 && sunInEnvironment) {
                environment.remove(sunLight)
                sunInEnvironment = false
            }
        }

    /** Posisi kamera frame terakhir (untuk throttle update jauh). */
    private val lastCameraPos = Vector3()
    private var hasCameraPos = false
    private var idlePendingDelta = 0f
    private var beaconPendingDelta = 0f
    private var beaconColorR = -1f
    private var beaconColorG = -1f
    private var beaconColorB = -1f
    private val tmpWalkerPos = Vector3()

    init {
        customerActors = CustomerActorManager(assets, dynamicGroups, dynamicLightParts, physicsWorld)
        buildEnvironment()
        buildDistrikSelatan()
        buildWarteg()
        buildBoundary()
        buildWorkshopInterior()
        buildVehicles()
        buildMotors()
        buildWarga()
        buildKasirDanPapan()
        buildQuestNpcs()
        buildFacilities()
        buildHumanisasi()
        setWorkshopName("Bengkel Life")
        // Terakhir: gabungkan ribuan part statis menjadi ratusan mesh
        // per material+sel spasial (draw call turun drastis, lihat
        // finalizeStaticMerge).
        finalizeStaticMerge()
        applyLightState(night = false)
    }

    /** Kasir di dalam toko, Paman Darma di halaman bengkel, papan BUKA/TUTUP. */
    private fun buildKasirDanPapan() {
        // v13: Paman Darma menunggu di trotoar BARAT di luar bengkel
        // (dulu di dalam area servis 1,7/4,9 dan sangat mengganggu
        // jalur kendaraan/kasir). Dekat untuk dialog pembuka, marker
        // "!" menuntun pemain, tapi tidak menghalangi apa pun.
        val paman = WargaAsset.create(assets, WargaAsset.pamanLook())
        paman.place(-12.9f, 0.06f, 10.7f, 75f)
        pamanGroup = paman
        dynamicGroups.add(paman)
        addCollider(0.75f, 1.85f, 0.75f, -12.9f, 0.95f, 10.7f,
            InteractableTarget("paman_darma", "Paman Darma", InteractableKind.PAMAN))

        val kasir = WargaAsset.create(assets, WargaAsset.kasirLook())
        kasir.place(3.4f, 0.12f, 26.25f, 180f)
        kasirGroup = kasir
        dynamicGroups.add(kasir)

        val sign = AssetGroup()
        assets.box(sign, 1.7f, 0.95f, 0.08f, 0f, 0f, -0.05f, Palette.STEEL_DARK)
        signBukaPart = assets.box(sign, 1.55f, 0.80f, 0.05f, 0f, 0f, 0f,
            Palette.WHITE, tex = "sign_buka.png", emissive = true, texFit = true)
        signTutupPart = assets.box(sign, 1.55f, 0.80f, 0.05f, 0f, 0f, 0f,
            Palette.WHITE, tex = "sign_tutup.png", emissive = true, texFit = true)
        // rantai gantung ke balok fasad
        for (sx in listOf(-0.65f, 0.65f)) {
            assets.cylinder(sign, 0.02f, 0.55f, sx, 0.72f, -0.02f, Palette.STEEL_DARK, divisions = 8)
        }
        sign.place(2.9f, 2.35f, 10.42f)
        signGroup = sign
        dynamicGroups.add(sign)
        setWorkshopOpenVisual(false)
    }

    /**
     * NPC quest fisik: Pak Wijaya (trotoar barat luar bengkel, v13 —
     * dulu di dalam area servis), Bu Ratna (depan Toko Suku Cadang),
     * Bara (depan Bengkel Pesaing), Dito (taman kota). Semua di luar
     * area servis/antrean/kasir. Collider InteractableTarget QUEST_NPC.
     */
    private fun buildQuestNpcs() {
        data class QuestNpcSpec(
            val id: String, val label: String, val look: WargaLook,
            val x: Float, val y: Float, val z: Float, val yaw: Float
        )
        val specs = listOf(
            QuestNpcSpec(
                "quest_npc_wijaya", "Pak Wijaya — Penagih & Kreditur Lama",
                WargaLook(col(0xA97652), col(0x12808A), col(0x3E3A34), col(0x4A423C), WargaStyle.BAPAK_PECI, col(0xE86A17)),
                -15.8f, 0.06f, 10.7f, 65f
            ),
            QuestNpcSpec(
                "quest_npc_ratna", "Bu Ratna — Toko Suku Cadang",
                WargaLook(col(0xC08A64), col(0xB85C7A), col(0x5E4A56), col(0x2A201A), WargaStyle.WANITA_HIJAB, col(0xE8B81C)),
                -16.2f, 0.06f, 7.6f, -15f
            ),
            QuestNpcSpec(
                "quest_npc_bara", "Bara — Bengkel Pesaing",
                WargaLook(col(0x8F5F3E), col(0x33373B), col(0x22262B), col(0x14100D), WargaStyle.MEKANIK, col(0xC01616)),
                18.2f, 0.13f, -20.3f, 185f
            ),
            QuestNpcSpec(
                "quest_npc_dito", "Dito — Kandidat Mekanik",
                WargaLook(col(0x9A6A48), col(0x2E7D4F), col(0x39434E), col(0x171310), WargaStyle.PEMUDA_TOPI, col(0xF2C230)),
                2.6f, 0.13f, 42.9f, -70f
            )
        )
        for (spec in specs) {
            val group = WargaAsset.create(assets, spec.look)
            group.place(spec.x, spec.y, spec.z, spec.yaw)
            questNpcGroups[spec.id] = group
            dynamicGroups.add(group)
            addCollider(0.75f, 1.85f, 0.75f, spec.x, spec.y + 0.92f, spec.z,
                InteractableTarget(spec.id, spec.label, InteractableKind.QUEST_NPC))
        }
        // Marker "!" emissive sederhana (batang + titik + cincin)
        val markerGroup = AssetGroup()
        assets.box(markerGroup, 0.15f, 0.52f, 0.15f, 0f, 0.18f, 0f,
            col(0xFFC21C), emissive = true, unique = true)
        assets.sphere(markerGroup, 0.11f, 0f, -0.22f, 0f,
            col(0xFFC21C), emissive = true)
        assets.cylinder(markerGroup, 0.34f, 0.05f, 0f, -0.48f, 0f,
            Palette.ORANGE, divisions = 18, emissive = true, alpha = 0.85f)
        markerGroup.place(0f, -10f, 0f)
        markerGroup.scaleFactor = 0.001f
        markerGroup.update(0f, 0f, 0f)
        questMarkerGroup = markerGroup
        dynamicGroups.add(markerGroup)
    }

    /**
     * Atur emissive/diffuse semua part lampu dinamis. Hanya dipanggil
     * saat status malam berubah (cache [nightLightsOn] di pemanggil),
     * jadi tidak ada alokasi material per frame.
     */
    private fun applyLightState(night: Boolean) {
        nightLightsOn = night
        for (part in dynamicLightParts) {
            val material = part.instance.materials.firstOrNull() ?: continue
            when (part.lightKind) {
                1 -> { // lampu depan kendaraan
                    if (night) {
                        material.set(ColorAttribute.createDiffuse(1f, 0.95f, 0.78f, 1f))
                        material.set(ColorAttribute.createEmissive(1f, 0.88f, 0.52f, 1f))
                    } else {
                        material.set(ColorAttribute.createDiffuse(0.92f, 0.90f, 0.80f, 1f))
                        material.set(ColorAttribute.createEmissive(0.10f, 0.09f, 0.06f, 1f))
                    }
                }
                2 -> { // lampu belakang kendaraan
                    if (night) {
                        material.set(ColorAttribute.createDiffuse(0.85f, 0.10f, 0.10f, 1f))
                        material.set(ColorAttribute.createEmissive(0.95f, 0.08f, 0.08f, 1f))
                    } else {
                        material.set(ColorAttribute.createDiffuse(0.55f, 0.12f, 0.12f, 1f))
                        material.set(ColorAttribute.createEmissive(0.12f, 0.02f, 0.02f, 1f))
                    }
                }
                3 -> { // lampu jalan & fasad bengkel
                    if (night) {
                        material.set(ColorAttribute.createDiffuse(1f, 0.90f, 0.66f, 1f))
                        material.set(ColorAttribute.createEmissive(1f, 0.82f, 0.45f, 1f))
                    } else {
                        material.set(ColorAttribute.createDiffuse(0.80f, 0.80f, 0.76f, 1f))
                        material.set(ColorAttribute.createEmissive(0.05f, 0.05f, 0.04f, 1f))
                    }
                }
            }
        }
    }

    /** Tampilkan papan BUKA atau TUTUP mengikuti status bengkel. */
    fun setWorkshopOpenVisual(open: Boolean) {
        workshopOpenVisual = open
        signBukaPart?.scale?.set(if (open) 1f else 0.001f, if (open) 1f else 0.001f, 1f)
        signTutupPart?.scale?.set(if (open) 0.001f else 1f, if (open) 0.001f else 1f, 1f)
        signGroup?.update(0f, 0f, 0f)
    }

    /**
     * Tampilkan peralatan upgrade yang sudah terbeli (kompresor pro,
     * dongkrak hidrolik besar, spray gun & poles, scanner diagnosa).
     * Dipanggil dari GameScreen mengikuti progres pemain.
     */
    fun setUpgradeVisuals(kompresorPro: Boolean, dongkrakHidrolik: Boolean, sprayPoles: Boolean, scanner: Boolean) {
        val state = listOf(kompresorPro, dongkrakHidrolik, sprayPoles, scanner)
        if (state == upgradeVisualState) return
        upgradeVisualState = state
        val keys = listOf("kompresor_pro", "dongkrak_hidrolik", "spray_poles", "scanner")
        keys.forEachIndexed { i, key ->
            upgradeGroups[key]?.let { group ->
                group.scaleFactor = if (state[i]) 1f else 0.001f
                group.update(0f, 0f, 0f)
            }
        }
    }


    // ------------------------------------------------------------------
    // Panel tulisan prosedural v11 (papan/spanduk/nama bengkel)
    // ------------------------------------------------------------------
    // Teks digambar ke Pixmap dengan font piksel 4x6 buatan sendiri lalu
    // jadi tekstur satu quad. Dipilih daripada FrameBuffer+SpriteBatch+
    // font: tidak ada FBO/render-target di HP kelas bawah, tidak ada
    // risiko orientasi UV font atlas, dan hasilnya satu part per papan
    // (statis ikut merge, dinamis satu draw call). Huruf kapital saja.

    private fun glyphRows(ch: Char): List<String> = when (ch) {
        'A' -> listOf(".##.", "#..#", "#..#", "####", "#..#", "#..#")
        'B' -> listOf("###.", "#..#", "###.", "#..#", "#..#", "###.")
        'C' -> listOf(".###", "#...", "#...", "#...", "#...", ".###")
        'D' -> listOf("###.", "#..#", "#..#", "#..#", "#..#", "###.")
        'E' -> listOf("####", "#...", "###.", "#...", "#...", "####")
        'F' -> listOf("####", "#...", "###.", "#...", "#...", "#...")
        'G' -> listOf(".###", "#...", "#...", "#.##", "#..#", ".##.")
        'H' -> listOf("#..#", "#..#", "####", "#..#", "#..#", "#..#")
        'I' -> listOf(".##.", "..#.", "..#.", "..#.", "..#.", ".##.")
        'J' -> listOf("..##", "...#", "...#", "...#", "#..#", ".##.")
        'K' -> listOf("#..#", "#.#.", "##..", "#.#.", "#..#", "#..#")
        'L' -> listOf("#...", "#...", "#...", "#...", "#...", "####")
        'M' -> listOf("#..#", "####", "####", "#..#", "#..#", "#..#")
        'N' -> listOf("#..#", "##.#", "#.##", "#..#", "#..#", "#..#")
        'O' -> listOf(".##.", "#..#", "#..#", "#..#", "#..#", ".##.")
        'P' -> listOf("###.", "#..#", "#..#", "###.", "#...", "#...")
        'Q' -> listOf(".##.", "#..#", "#..#", "#.##", "#..#", ".###")
        'R' -> listOf("###.", "#..#", "#..#", "###.", "#.#.", "#..#")
        'S' -> listOf(".###", "#...", ".##.", "...#", "...#", "###.")
        'T' -> listOf("####", ".##.", ".##.", ".##.", ".##.", ".##.")
        'U' -> listOf("#..#", "#..#", "#..#", "#..#", "#..#", ".##.")
        'V' -> listOf("#..#", "#..#", "#..#", "#..#", ".##.", ".##.")
        'W' -> listOf("#..#", "#..#", "#..#", "####", "####", "#..#")
        'X' -> listOf("#..#", "#..#", ".##.", ".##.", "#..#", "#..#")
        'Y' -> listOf("#..#", "#..#", ".##.", ".##.", ".##.", ".##.")
        'Z' -> listOf("####", "...#", "..#.", ".#..", "#...", "####")
        '0' -> listOf(".##.", "#..#", "#.##", "##.#", "#..#", ".##.")
        '1' -> listOf("..#.", ".##.", "..#.", "..#.", "..#.", ".###")
        '2' -> listOf(".##.", "#..#", "...#", "..#.", ".#..", "####")
        '3' -> listOf("###.", "...#", ".##.", "...#", "...#", "###.")
        '4' -> listOf("..#.", ".##.", "#.#.", "####", "..#.", "..#.")
        '5' -> listOf("####", "#...", "###.", "...#", "...#", "###.")
        '6' -> listOf(".###", "#...", "###.", "#..#", "#..#", ".##.")
        '7' -> listOf("####", "...#", "..#.", ".#..", ".#..", ".#..")
        '8' -> listOf(".##.", "#..#", ".##.", "#..#", "#..#", ".##.")
        '9' -> listOf(".##.", "#..#", "#..#", ".###", "...#", "###.")
        '&' -> listOf(".##.", "#..#", ".#..", "#.#.", "#..#", ".##.")
        '-' -> listOf("....", "....", "####", "....", "....", "....")
        '.' -> listOf("....", "....", "....", "....", "....", ".##.")
        ',' -> listOf("....", "....", "....", "....", ".##.", ".#..")
        '/' -> listOf("...#", "...#", "..#.", ".#..", "#...", "#...")
        ':' -> listOf("....", ".##.", ".##.", "....", ".##.", ".##.")
        '+' -> listOf("....", ".##.", "####", ".##.", "....", "....")
        '!' -> listOf(".##.", ".##.", ".##.", ".##.", "....", ".##.")
        '?' -> listOf(".##.", "#..#", "...#", "..#.", "....", "..#.")
        '\'' -> listOf(".##.", ".##.", "....", "....", "....", "....")
        else -> listOf("....", "....", "....", "....", "....", "....")
    }

    private fun lerpColor(a: Color, b: Color, t: Float): Color = Color(
        a.r + (b.r - a.r) * t, a.g + (b.g - a.g) * t,
        a.b + (b.b - a.b) * t, 1f
    )

    /**
     * Tekstur papan tulisan. [faded] 0..1 memudarkan warna ke abu-abu
     * (spanduk lama), [jitter] menggeser huruf naik-turun ala tulisan
     * tangan/kapur, [subtitle] baris kecil di bawah garis aksen.
     */
    private fun signTexture(
        lines: List<String>, wMeters: Float, hMeters: Float,
        bg: Color, fg: Color, accent: Color? = null,
        jitter: Boolean = false, faded: Float = 0f, subtitle: String? = null
    ): Texture {
        val pw = if (wMeters >= 2.4f) 640 else 448
        val ph = (pw * hMeters / wMeters).toInt().coerceIn(72, 640)
        val pixmap = Pixmap(pw, ph, Pixmap.Format.RGBA8888)
        val gray = Color(0.62f, 0.60f, 0.56f, 1f)
        val bgC = lerpColor(bg, gray, faded * 0.55f)
        val fgC = lerpColor(fg, bgC, faded * 0.38f)
        pixmap.setColor(bgC)
        pixmap.fill()
        // bercak pudar/kotor deterministik (spanduk & papan lama)
        var seed = (lines.joinToString().hashCode() and 0x7fffffff) + 17
        fun rnd(): Int { seed = (seed * 1103515245 + 12345) and 0x7fffffff; return seed }
        val speckles = if (faded > 0f) 260 else 70
        for (i in 0 until speckles) {
            val sx = rnd() % pw; val sy = rnd() % ph
            val ss = 2 + rnd() % 9
            pixmap.setColor(lerpColor(bgC, gray, 0.35f + (rnd() % 40) / 100f))
            pixmap.fillRectangle(sx, sy, ss, ss / 2 + 1)
        }
        // bingkai + garis aksen atas/bawah
        val border = (ph * 0.045f).toInt().coerceAtLeast(3)
        pixmap.setColor(accent?.let { lerpColor(it, gray, faded * 0.5f) } ?: fgC)
        pixmap.fillRectangle(0, 0, pw, border)
        pixmap.fillRectangle(0, ph - border, pw, border)
        pixmap.fillRectangle(0, 0, border, ph)
        pixmap.fillRectangle(pw - border, 0, border, ph)

        fun drawLine(text: String, centerY: Float, maxW: Float, maxH: Float, color: Color, jit: Boolean) {
            if (text.isEmpty()) return
            val unitsW = text.length * 5f - 1f
            val px = minOf(maxW / unitsW, maxH / 6f)
            val totalW = unitsW * px
            var cx = (pw - totalW) / 2f
            val topY = centerY - 3f * px
            pixmap.setColor(color)
            text.forEachIndexed { idx, ch ->
                val rows = glyphRows(ch.uppercaseChar())
                val dy = if (jit) ((idx * 37 + text.length * 11) % 3 - 1) * px * 0.38f else 0f
                for (r in 0 until 6) {
                    for (c in 0 until 4) {
                        if (rows[r][c] == '#') {
                            pixmap.fillRectangle(
                                (cx + c * px).toInt(), (topY + dy + r * px).toInt(),
                                px.toInt().coerceAtLeast(1) + 1, px.toInt().coerceAtLeast(1) + 1
                            )
                        }
                    }
                }
                cx += 5f * px
            }
        }

        val subH = if (subtitle != null) ph * 0.30f else 0f
        val mainH = ph - subH - border * 2f
        val lineH = mainH / lines.size.coerceAtLeast(1)
        lines.forEachIndexed { i, line ->
            drawLine(line, border + lineH * (i + 0.5f), pw * 0.90f, lineH * 0.82f, fgC, jitter)
        }
        if (subtitle != null) {
            val accentC = accent?.let { lerpColor(it, gray, faded * 0.5f) } ?: fgC
            pixmap.setColor(accentC)
            pixmap.fillRectangle((pw * 0.08f).toInt(), (ph - subH).toInt(), (pw * 0.84f).toInt(), border)
            drawLine(subtitle, ph - subH / 2f + border * 0.4f, pw * 0.88f, subH * 0.62f, fgC, false)
        }
        val texture = Texture(pixmap)
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        texture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
        pixmap.dispose()
        signTextures.add(texture)
        return texture
    }

    /**
     * Grup panel tulisan satu quad (hadap +Z) + backing opsional.
     * [doubleSided] untuk spanduk kain yang terbaca dari dua sisi.
     */
    private fun textPanel(
        lines: List<String>, w: Float, h: Float, bg: Color, fg: Color,
        accent: Color? = null, jitter: Boolean = false, faded: Float = 0f,
        subtitle: String? = null, backing: Color? = Palette.STEEL_DARK,
        doubleSided: Boolean = false
    ): AssetGroup {
        val group = AssetGroup()
        if (backing != null) {
            val back = assets.box(group, w + 0.09f, h + 0.09f, 0.05f, 0f, 0f, -0.025f, backing)
            back.detailLevel = 1
        }
        val texture = signTexture(lines, w, h, bg, fg, accent, jitter, faded, subtitle)
        val material = Material()
        material.set(TextureAttribute.createDiffuse(texture))
        material.set(ColorAttribute.createDiffuse(Color.WHITE))
        material.set(ColorAttribute.createEmissive(0.30f, 0.30f, 0.30f, 1f))
        val builder = ModelBuilder()
        builder.begin()
        val part = builder.part(
            "signPanel", GL20.GL_TRIANGLES,
            (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal or
                VertexAttributes.Usage.TextureCoordinates).toLong(),
            material
        )
        part.setUVRange(0f, 0f, 1f, 1f)
        val hw = w / 2f; val hh = h / 2f
        part.rect(-hw, -hh, 0f, hw, -hh, 0f, hw, hh, 0f, -hw, hh, 0f, 0f, 0f, 1f)
        if (doubleSided) {
            part.rect(hw, -hh, -0.014f, -hw, -hh, -0.014f, -hw, hh, -0.014f, hw, hh, -0.014f, 0f, 0f, -1f)
        }
        val model = builder.end()
        mergedModels.add(model) // ikut dibuang di dispose (tekstur terpisah)
        group.parts.add(
            AssetPart(ModelInstance(model), Vector3(0f, 0f, 0.012f), Vector3(), Vector3(1f, 1f, 1f),
                radius = maxOf(w, h) * 0.55f)
        )
        return group
    }

    /**
     * Serap part grup anak ke grup induk pada posisi/yaw dunia (koordinat
     * fasilitas & dekor dibangun langsung dalam ruang dunia, grup induk
     * di origin). Skala anak ikut diterapkan ke posisi & skala part.
     */
    private fun absorb(
        parent: AssetGroup, child: AssetGroup,
        x: Float, y: Float, z: Float, yawDeg: Float = 0f, tiltZ: Float = 0f
    ) {
        val rad = Math.toRadians(yawDeg.toDouble())
        val c = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        val cs = child.scaleFactor
        for (part in child.parts) {
            val lx = part.pos.x * cs; val lz = part.pos.z * cs
            part.pos.set(
                x + lx * c + lz * sn,
                y + part.pos.y * cs,
                z - lx * sn + lz * c
            )
            part.euler.y += yawDeg
            if (tiltZ != 0f) part.euler.z += tiltZ
            if (cs != 1f) part.scale.set(part.scale.x * cs, part.scale.y * cs, part.scale.z * cs)
            parent.parts.add(part)
        }
    }


    // ------------------------------------------------------------------
    // Fasilitas upgrade v11 + nama bengkel dinamis
    // ------------------------------------------------------------------

    /**
     * Tampilkan fasilitas yang sudah terbeli (WORKSHOP_LUAS, KANTIN,
     * RUANG_TUNGGU_AC, AREA_CUCI_DETAILING, GUDANG_BESAR, SHOWROOM_MODIF).
     * Idempoten & murah dipanggil tiap refresh HUD: state di-cache,
     * tidak ada alokasi/regenerasi bila set-nya sama. Collider fasilitas
     * ikut aktif/nonaktif (diparkir 60 m di bawah tanah saat belum beli).
     */
    fun setFacilityVisuals(owned: Set<WorkshopFacilityUpgrade>) {
        customerActors.bay2Available =
            WorkshopFacilityUpgrade.WORKSHOP_LUAS in owned
        if (owned == facilityVisualState) return
        facilityVisualState = owned.toSet()
        for ((facility, group) in facilityGroups) {
            val on = facility in owned
            group.scaleFactor = if (on) 1f else 0.001f
            group.update(0f, 0f, 0f)
            for ((body, center) in facilityColliders[facility].orEmpty()) {
                body.setWorldTransform(Matrix4().setToTranslation(
                    center.x, if (on) center.y else center.y - 60f, center.z
                ))
            }
        }
        physicsWorld.dynamicsWorld.updateAabbs()
    }

    /**
     * Nama bengkel pemain di papan fasad (default "Bengkel Life").
     * Tekstur papan digambar ulang hanya bila nama berubah (cache),
     * tekstur lama dibuang. Huruf kapital, nama panjang dipotong
     * ellipsis, karakter di luar font piksel jadi spasi.
     */
    fun setWorkshopName(name: String) {
        val supported = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789&-.',/+:!? "
        var clean = name.uppercase()
            .map { if (it in supported) it else ' ' }
            .joinToString("")
            .replace(Regex(" +"), " ").trim()
        if (clean.isEmpty()) clean = "BENGKEL LIFE"
        if (clean.length > 20) clean = clean.take(17).trimEnd() + "..."
        if (clean == workshopNameShown && nameSignGroup != null) return
        workshopNameShown = clean
        val texture = signTexture(
            listOf(clean), 9.5f, 1.9f,
            bg = Palette.NAVY, fg = Palette.WHITE, accent = Palette.ORANGE,
            subtitle = "SERVIS MOTOR - MOBIL - MODIF"
        )
        val existing = nameSignGroup
        if (existing == null) {
            // Wajah papan di atas backing statis BangunanAsset.bengkelUtama
            // (9,5x1,9 m di y 5,55, z 10,55); quad sedikit di depannya.
            val group = AssetGroup()
            val material = Material()
            material.set(TextureAttribute.createDiffuse(texture))
            material.set(ColorAttribute.createDiffuse(Color.WHITE))
            material.set(ColorAttribute.createEmissive(0.30f, 0.30f, 0.30f, 1f))
            val builder = ModelBuilder()
            builder.begin()
            val part = builder.part(
                "nameSign", GL20.GL_TRIANGLES,
                (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal or
                    VertexAttributes.Usage.TextureCoordinates).toLong(),
                material
            )
            part.setUVRange(0f, 0f, 1f, 1f)
            part.rect(-4.75f, -0.85f, 0f, 4.75f, -0.85f, 0f, 4.75f, 0.85f, 0f, -4.75f, 0.85f, 0f, 0f, 0f, 1f)
            val model = builder.end()
            mergedModels.add(model)
            group.parts.add(
                AssetPart(ModelInstance(model), Vector3(), Vector3(), Vector3(1f, 1f, 1f), radius = 4.9f)
            )
            group.place(0f, 5.72f, 10.64f)
            nameSignGroup = group
            dynamicGroups.add(group)
        } else {
            val material = existing.parts.first().instance.materials.first()
            material.set(TextureAttribute.createDiffuse(texture))
            nameSignTexture?.let { old ->
                signTextures.remove(old)
                old.dispose()
            }
        }
        nameSignTexture = texture
    }

    private fun facilityGroup(facility: WorkshopFacilityUpgrade, build: (AssetGroup) -> Unit) {
        val group = AssetGroup()
        build(group)
        group.place(0f, 0f, 0f)
        group.scaleFactor = 0.001f // tersembunyi sampai terbeli
        group.update(0f, 0f, 0f)
        facilityGroups[facility] = group
        dynamicGroups.add(group)
    }

    /** Collider fasilitas: dibuat terparkir di bawah tanah, diaktifkan
     *  [setFacilityVisuals] saat fasilitas terbeli. */
    private fun facilityCollider(
        facility: WorkshopFacilityUpgrade,
        sizeX: Float, sizeY: Float, sizeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float
    ) {
        val body = physicsWorld.addStaticBox(
            halfExtents = Vector3(sizeX * 0.5f, sizeY * 0.5f, sizeZ * 0.5f),
            centerPosition = Vector3(centerX, centerY - 60f, centerZ)
        )
        facilityColliders.getOrPut(facility) { mutableListOf() }
            .add(body to Vector3(centerX, centerY, centerZ))
    }

    /**
     * Bangun enam fasilitas v11 dalam koordinat dunia. Penempatan dicek
     * terhadap jalur kendaraan pelanggan (CustomerLayout), kasir, kursi
     * tunggu, spawn Paman, dan celah fasad: tidak ada yang menutupnya.
     */
    private fun buildFacilities() {
        // ---- WORKSHOP_LUAS: bay 2 di barat dalam (-6,75,-3,7), di
        // belakang slot antrean 2; koridor kendaraan x -3,3 tetap bebas.
        facilityGroup(WorkshopFacilityUpgrade.WORKSHOP_LUAS) { g ->
            absorb(g, AlatBengkelAsset.bayServisKedua(assets), -6.75f, 0.10f, -3.7f)
            absorb(
                g, textPanel(listOf("BAY 2"), 1.5f, 0.55f, col(0x24473A), Palette.WHITE,
                    accent = Palette.YELLOW_LINE, jitter = true),
                -6.75f, 2.72f, -0.72f
            )
            for (sx in listOf(-7.35f, -6.15f)) {
                assets.cylinder(g, 0.018f, 0.75f, sx, 3.35f, -0.72f, Palette.STEEL_DARK, divisions = 6)
            }
            // area antrean lebih lega: garis lajur antrean barat + panah
            assets.box(g, 0.12f, 0.02f, 7.6f, -10.05f, 0.12f, 4.1f, Palette.WHITE)
            assets.box(g, 0.12f, 0.02f, 7.6f, -4.85f, 0.12f, 4.1f, Palette.YELLOW_LINE)
            for (az in listOf(7.4f, 4.4f)) {
                assets.box(g, 0.55f, 0.02f, 0.14f, -7.62f, 0.12f, az, Palette.WHITE, ry = 38f)
                assets.box(g, 0.55f, 0.02f, 0.14f, -7.28f, 0.12f, az, Palette.WHITE, ry = -38f)
            }
        }
        facilityCollider(WorkshopFacilityUpgrade.WORKSHOP_LUAS, 0.55f, 3.2f, 0.7f, -8.6f, 1.7f, -3.7f)
        facilityCollider(WorkshopFacilityUpgrade.WORKSHOP_LUAS, 0.55f, 3.2f, 0.7f, -4.9f, 1.7f, -3.7f)

        // ---- KANTIN: pojok timur dalam menghadap ruang tunggu (etalase
        // di dinding timur z 2,75..5,05, meja di x 9,5..9,7); jalur
        // kasir (x<=8,55, z 6,2) dan kursi (z 9,02) bebas.
        facilityGroup(WorkshopFacilityUpgrade.KANTIN) { g ->
            assets.box(g, 2.7f, 0.025f, 3.6f, 10.25f, 0.115f, 3.9f, col(0x3E6E6A))
            assets.box(g, 2.7f, 0.03f, 0.14f, 10.25f, 0.12f, 2.16f, Palette.ORANGE)
            absorb(g, AlatBengkelAsset.etalaseKantin(assets), 11.0f, 0.10f, 3.9f, -90f)
            absorb(g, AlatBengkelAsset.mejaKursiKantin(assets, col(0x1F5FA8)), 9.65f, 0.10f, 2.95f, 12f)
            absorb(g, AlatBengkelAsset.mejaKursiKantin(assets, col(0xC0392B)), 9.55f, 0.10f, 4.75f, -8f)
            absorb(
                g, textPanel(listOf("KANTIN BU YATI"), 3.4f, 0.95f, col(0xF2E3C9), col(0x9A3412),
                    accent = col(0x2E7D4F), jitter = true, subtitle = "KOPI - TEH - GORENGAN"),
                11.62f, 2.88f, 3.9f, -90f
            )
            absorb(
                g, textPanel(listOf("MENU", "KOPI 5RB", "TEH 3RB", "GORENGAN 1RB"),
                    0.85f, 1.05f, col(0x2A2E35), Palette.WHITE, jitter = true),
                11.62f, 1.70f, 5.72f, -90f, tiltZ = 2f
            )
            absorb(g, AlatBengkelAsset.potTanaman(assets, 0.8f, Palette.BRICK, Palette.LEAF), 10.9f, 0.10f, 5.85f)
        }
        facilityCollider(WorkshopFacilityUpgrade.KANTIN, 0.85f, 1.85f, 2.45f, 11.0f, 1.0f, 3.9f)
        facilityCollider(WorkshopFacilityUpgrade.KANTIN, 1.05f, 0.78f, 1.05f, 9.65f, 0.48f, 2.95f)
        facilityCollider(WorkshopFacilityUpgrade.KANTIN, 1.05f, 0.78f, 1.05f, 9.55f, 0.48f, 4.75f)

        // ---- RUANG_TUNGGU_AC: sofa dinding timur, TV di atas jalur
        // kasir, AC dinding depan, karpet baru, tanaman. Kursi existing
        // dan jalur duduk (z 8,25) tidak terhalang.
        facilityGroup(WorkshopFacilityUpgrade.RUANG_TUNGGU_AC) { g ->
            assets.box(g, 6.9f, 0.025f, 2.05f, 6.1f, 0.132f, 8.72f, col(0x274B5E))
            assets.box(g, 6.9f, 0.03f, 0.16f, 6.1f, 0.135f, 7.78f, Palette.ORANGE)
            assets.box(g, 6.9f, 0.03f, 0.16f, 6.1f, 0.135f, 9.66f, Palette.ORANGE)
            for (dx in listOf(4.2f, 6.1f, 8.0f)) {
                assets.box(g, 0.42f, 0.03f, 0.42f, dx, 0.135f, 8.72f, col(0x35707F), ry = 45f)
            }
            absorb(g, AlatBengkelAsset.sofaTunggu(assets), 11.0f, 0.10f, 8.62f, -90f)
            absorb(g, AlatBengkelAsset.tvDinding(assets), 11.60f, 2.18f, 6.85f, -90f)
            absorb(g, AlatBengkelAsset.unitAc(assets), 4.7f, 3.28f, 9.56f, 180f)
            absorb(g, AlatBengkelAsset.potTanaman(assets, 1.15f, col(0xB85C3E), Palette.LEAF), 3.15f, 0.10f, 9.3f)
            absorb(g, AlatBengkelAsset.potTanaman(assets, 0.85f, col(0x2E5E8A), Palette.LEAF_LIGHT), 10.12f, 0.10f, 9.35f)
            absorb(
                g, textPanel(listOf("RUANG TUNGGU AC"), 1.9f, 0.45f, Palette.NAVY, Palette.WHITE,
                    accent = col(0x4E9BB8)),
                8.55f, 2.92f, 9.62f, 180f
            )
            // rak majalah kecil di samping sofa
            assets.box(g, 0.55f, 0.62f, 0.34f, 10.18f, 0.41f, 7.95f, Palette.WOOD_DARK)
            assets.box(g, 0.40f, 0.30f, 0.03f, 10.18f, 0.72f, 7.88f, Palette.ORANGE, rx = -14f)
            assets.box(g, 0.40f, 0.30f, 0.03f, 10.18f, 0.72f, 8.02f, col(0x2E7FB8), rx = 10f)
        }
        facilityCollider(WorkshopFacilityUpgrade.RUANG_TUNGGU_AC, 0.92f, 0.98f, 2.12f, 11.0f, 0.58f, 8.62f)

        // ---- AREA_CUCI_DETAILING: halaman samping timur (x 12,3..14,1,
        // z 0,2..5,4), di bawah kanopi SPBU tapi bebas tiang pompanya
        // (14,4,2,7); slot halaman 3 (z>=7,9) dan jalur peci bebas.
        facilityGroup(WorkshopFacilityUpgrade.AREA_CUCI_DETAILING) { g ->
            assets.box(g, 2.05f, 0.035f, 5.3f, 13.2f, 0.045f, 2.8f, col(0x2E3438), gloss = true)
            assets.cylinder(g, 0.62f, 0.014f, 13.35f, 0.07f, 3.6f, col(0x5E8FA8), divisions = 16, alpha = 0.55f, gloss = true)
            assets.cylinder(g, 0.42f, 0.014f, 12.95f, 0.07f, 1.9f, col(0x5E8FA8), divisions = 14, alpha = 0.5f, gloss = true)
            for (px in listOf(12.45f, 13.95f)) for (pz in listOf(0.55f, 5.05f)) {
                assets.cylinder(g, 0.055f, 2.55f, px, 1.28f, pz, Palette.STEEL_DARK, divisions = 10)
            }
            assets.box(g, 2.35f, 0.07f, 5.35f, 13.2f, 2.66f, 2.8f, Palette.WHITE,
                tex = "awning_stripes.png", rz = -7f) // miring turun ke timur
            assets.box(g, 2.35f, 0.16f, 0.06f, 13.2f, 2.52f, 5.48f, col(0x12808A))
            absorb(g, AlatBengkelAsset.mesinSteam(assets), 12.78f, 0.06f, 1.2f, 90f)
            // keran + selang gantung di dinding bengkel
            assets.cylinder(g, 0.035f, 0.30f, 12.32f, 1.05f, 3.7f, Palette.CHROME, rz = 90f, divisions = 8)
            assets.sphere(g, 0.055f, 12.32f, 1.22f, 3.7f, Palette.RED_TOOL, segW = 10, segH = 8)
            assets.tube(g, Vector3(12.38f, 1.0f, 3.7f), Vector3(12.55f, 0.35f, 3.95f), 0.026f, col(0x2E7D4F))
            assets.tube(g, Vector3(12.55f, 0.35f, 3.95f), Vector3(13.1f, 0.08f, 4.35f), 0.026f, col(0x2E7D4F))
            assets.tube(g, Vector3(13.1f, 0.08f, 4.35f), Vector3(13.65f, 0.08f, 3.95f), 0.026f, col(0x2E7D4F))
            // rak sampo/wax + jeriken + cone
            assets.box(g, 0.30f, 0.06f, 1.1f, 12.42f, 1.35f, 4.55f, Palette.WOOD)
            for (i in 0 until 3) {
                assets.cylinder(g, 0.055f, 0.24f, 12.42f, 1.50f, 4.22f + i * 0.32f,
                    listOf(col(0xE86A9A), col(0xF2C230), col(0x2E7FB8))[i], divisions = 10, gloss = true)
            }
            assets.box(g, 0.34f, 0.48f, 0.26f, 13.75f, 0.30f, 4.65f, col(0x1F5FA8), ry = 9f, gloss = true)
            absorb(g, AlatBengkelAsset.coneLaluLintas(assets), 13.85f, 0.06f, 5.75f, 20f)
            absorb(
                g, textPanel(listOf("CUCI & POLES"), 2.6f, 0.78f, col(0x12808A), Palette.WHITE,
                    accent = Palette.YELLOW_LINE, jitter = true, subtitle = "STEAM - WAX - SALON"),
                13.2f, 2.18f, 5.52f
            )
        }
        for (px in listOf(12.45f, 13.95f)) for (pz in listOf(0.55f, 5.05f)) {
            facilityCollider(WorkshopFacilityUpgrade.AREA_CUCI_DETAILING, 0.2f, 2.55f, 0.2f, px, 1.28f, pz)
        }
        facilityCollider(WorkshopFacilityUpgrade.AREA_CUCI_DETAILING, 0.8f, 1.05f, 0.9f, 12.78f, 0.58f, 1.2f)

        // ---- GUDANG_BESAR: lean-to sisi barat bengkel (x -14,3..-12,2,
        // z -7,6..-2,4), rak tinggi menghadap barat, pintu geser setengah
        // terbuka (selatan terbuka), atap seng miring.
        facilityGroup(WorkshopFacilityUpgrade.GUDANG_BESAR) { g ->
            assets.box(g, 2.45f, 0.07f, 5.35f, -13.25f, 0.035f, -5.0f, Palette.CONCRETE, tex = "floor_concrete.png")
            absorb(g, AlatBengkelAsset.rakGudangBesar(assets), -12.68f, 0.07f, -5.0f, -90f)
            for (pz in listOf(-7.45f, -5.0f, -2.55f)) {
                assets.cylinder(g, 0.06f, 2.9f, -14.25f, 1.45f, pz, Palette.STEEL_DARK, divisions = 10)
            }
            assets.box(g, 2.55f, 0.08f, 5.45f, -13.25f, 3.16f, -5.0f, Palette.WHITE,
                tex = "roof_metal.png", rz = 8f)
            assets.box(g, 2.3f, 2.9f, 0.07f, -13.25f, 1.45f, -7.58f, col(0x8B939C), gloss = true)
            // pintu geser bilah setengah terbuka (menutup separuh utara)
            for (i in 0 until 7) {
                assets.box(g, 0.06f, 0.34f, 2.25f, -14.28f, 0.32f + i * 0.35f, -6.38f,
                    if (i % 2 == 0) Palette.STEEL else col(0x8B939C), gloss = true)
            }
            assets.cylinder(g, 0.035f, 5.1f, -14.28f, 2.72f, -5.0f, Palette.STEEL_DARK, rx = 90f, divisions = 8)
            absorb(
                g, textPanel(listOf("GUDANG"), 1.7f, 0.52f, Palette.NAVY, Palette.WHITE,
                    accent = Palette.ORANGE),
                -14.36f, 2.92f, -5.0f, -90f
            )
            // palet + kardus + ban di lorong gudang (tidak seragam)
            for (i in 0 until 3) {
                assets.box(g, 0.95f, 0.05f, 0.18f, -13.72f, 0.10f, -3.45f + i * 0.30f, Palette.WOOD, ry = 6f)
            }
            assets.box(g, 0.72f, 0.55f, 0.60f, -13.72f, 0.42f, -3.15f, col(0xB98A56), ry = 11f)
            assets.box(g, 0.58f, 0.44f, 0.50f, -13.66f, 0.92f, -3.20f, col(0xA67C4E), ry = -7f)
            absorb(g, AlatBengkelAsset.tumpukanBan(assets, 3), -13.78f, 0.07f, -6.95f, 14f)
            assets.box(g, 0.34f, 0.50f, 0.25f, -13.85f, 0.32f, -4.35f, col(0x2E7D4F), ry = -12f, gloss = true)
        }
        facilityCollider(WorkshopFacilityUpgrade.GUDANG_BESAR, 0.95f, 3.15f, 4.75f, -12.68f, 1.62f, -5.0f)
        facilityCollider(WorkshopFacilityUpgrade.GUDANG_BESAR, 0.16f, 2.55f, 2.3f, -14.28f, 1.32f, -6.38f)
        for (pz in listOf(-7.45f, -5.0f, -2.55f)) {
            facilityCollider(WorkshopFacilityUpgrade.GUDANG_BESAR, 0.2f, 2.9f, 0.2f, -14.25f, 1.45f, pz)
        }

        // ---- SHOWROOM_MODIF: halaman depan barat di depan rolling door
        // kiri (podium x -9,6..-6,2, rak helm x -12,1..-9,9); celah masuk
        // kendaraan x -2,9 dan slot halaman barat x<=-11,55 bebas.
        facilityGroup(WorkshopFacilityUpgrade.SHOWROOM_MODIF) { g ->
            absorb(g, AlatBengkelAsset.podiumDisplay(assets), -7.9f, 0.06f, 8.65f)
            val motor = MotorAsset.create(assets, MotorType.MATIC, col(0x7A1FA2), rider = null)
            // velg emas + knalpot racing + strip bodi (modif display)
            for (wz in listOf(0.68f, -0.62f)) {
                assets.cylinder(motor, 0.175f, 0.135f, 0f, 0.29f, wz, col(0xE8B81C),
                    rz = 90f, divisions = 18, gloss = true)
                assets.cylinder(motor, 0.06f, 0.15f, 0f, 0.29f, wz, Palette.BLACK,
                    rz = 90f, divisions = 12)
            }
            assets.tube(motor, Vector3(0.17f, 0.32f, -0.25f), Vector3(0.20f, 0.52f, -0.92f), 0.052f, Palette.CHROME, gloss = true)
            assets.cone(motor, 0.075f, 0.22f, 0.20f, 0.55f, -1.0f, col(0x2A2E35), rx = -78f, divisions = 14)
            assets.box(motor, 0.30f, 0.07f, 0.85f, 0f, 0.78f, -0.28f, col(0xE8B81C), gloss = true)
            assets.box(motor, 0.34f, 0.05f, 0.30f, 0f, 0.30f, 0.05f, Palette.BLACK)
            absorb(g, motor, -7.9f, 0.28f, 8.65f, 24f)
            absorb(
                g, textPanel(listOf("MODIF & AKSESORIS"), 3.3f, 0.88f, Palette.NAVY, col(0xF2C230),
                    accent = Palette.ORANGE, subtitle = "VELG - KNALPOT - HELM"),
                -7.9f, 2.42f, 7.72f
            )
            absorb(g, AlatBengkelAsset.rakHelmAksesori(assets), -11.0f, 0.06f, 9.15f)
            for (px in listOf(-9.85f, -5.95f)) {
                assets.cylinder(g, 0.04f, 2.2f, px, 1.16f, 7.3f, Palette.STEEL_DARK, divisions = 10)
                assets.box(g, 0.30f, 0.20f, 0.24f, px, 2.32f, 7.3f, Palette.BLACK,
                    rx = -18f, ry = if (px < -7.9f) 24f else -24f)
                assets.box(g, 0.24f, 0.14f, 0.03f, px, 2.30f, 7.43f, Palette.HEADLIGHT,
                    rx = -18f, ry = if (px < -7.9f) 24f else -24f, emissive = true)
            }
            assets.box(g, 1.7f, 0.02f, 1.15f, -7.9f, 0.075f, 10.05f, col(0x8A1F2D))
        }
        facilityCollider(WorkshopFacilityUpgrade.SHOWROOM_MODIF, 3.55f, 0.4f, 2.3f, -7.9f, 0.24f, 8.65f)
        facilityCollider(WorkshopFacilityUpgrade.SHOWROOM_MODIF, 2.3f, 2.15f, 0.62f, -11.0f, 1.12f, 9.15f)
        for (px in listOf(-9.85f, -5.95f)) {
            facilityCollider(WorkshopFacilityUpgrade.SHOWROOM_MODIF, 0.18f, 2.2f, 0.18f, px, 1.16f, 7.3f)
        }
    }


    // ------------------------------------------------------------------
    // Humanisasi visual v11 (statis, ikut merge + LOD detail)
    // ------------------------------------------------------------------

    /**
     * Detail manusiawi bengkel & kota sekitar: coretan kapur, kalender,
     * sertifikat miring, stiker, noda oli, kabel semrawut, spanduk usaha
     * lokal pudar, tambal aspal, genangan, jemuran, gerobak kopi, antena/
     * parabola/tandon/AC outdoor, nomor rumah. Semua statis ter-merge
     * (register lewat addStatic), part kecil detailLevel 1-2, dan tidak
     * ada yang menutup jalur kendaraan/kasir/kursi/spawn.
     */
    private fun buildHumanisasi() {
        val g = AssetGroup()
        fun detail(part: AssetPart, level: Int = 1): AssetPart {
            part.detailLevel = level
            return part
        }

        // ---- Interior bengkel ----
        // Coretan kapur jadwal servis di atas papan tulis existing
        absorb(
            g, textPanel(
                listOf("JADWAL SERVIS", "SENIN-SABTU 08.00-17.00", "MINGGU TUTUP"),
                3.25f, 1.55f, col(0x24473A), Palette.WHITE, jitter = true, backing = null
            ), 6.5f, 2.7f, -9.62f
        )
        // Kalender dinding miring + sertifikat miring + foto bengkel
        absorb(
            g, textPanel(listOf("2026", "DESEMBER", "12 13 14 15", "16 17 18 19"),
                0.78f, 0.98f, Palette.WHITE, col(0x9A3412), accent = col(0xC01616), backing = Palette.WOOD_DARK),
            -11.68f, 2.48f, 5.6f, 90f, tiltZ = 3f
        )
        absorb(
            g, textPanel(listOf("SERTIFIKAT", "MEKANIK BERSERTIFIKAT", "AETHER CITY 2024"),
                1.08f, 0.76f, col(0xF2E3C9), Palette.NAVY, accent = col(0xB8860B), backing = Palette.WOOD_DARK),
            11.68f, 2.78f, -6.2f, -90f, tiltZ = -4f
        )
        detail(assets.box(g, 0.72f, 0.92f, 0.05f, 11.68f, 2.62f, -7.65f, Palette.WHITE,
            tex = "poster_servis.png", ry = -90f, rz = 5f, texFit = true))
        // Stiker/poster tempel miring di pilar & dinding
        absorb(g, textPanel(listOf("OLI ASLI 100%"), 0.92f, 0.42f, col(0xF2C230), Palette.BLACK, jitter = true),
            0f, 1.92f, 9.60f, 180f, tiltZ = 4f)
        absorb(g, textPanel(listOf("TAMBAL BAN"), 0.95f, 0.44f, col(0xC01616), Palette.WHITE, jitter = true),
            -11.68f, 1.85f, 1.95f, 90f, tiltZ = -5f)
        absorb(g, textPanel(listOf("PROMO SERVIS"), 1.05f, 0.46f, col(0x12808A), Palette.WHITE, jitter = true),
            11.68f, 2.05f, 7.85f, -90f, tiltZ = 3f)
        absorb(g, textPanel(listOf("DILARANG MEROKOK"), 1.35f, 0.46f, Palette.WHITE, col(0xC01616)),
            -3.6f, 2.95f, -9.68f, 0f, tiltZ = -3f)
        // Noda oli di lantai bay utama & antrean
        for ((ox, oz, orad) in listOf(
            Triple(0.7f, -3.4f, 0.62f), Triple(-0.9f, -1.2f, 0.45f),
            Triple(-7.2f, 4.1f, 0.52f), Triple(3.1f, 1.8f, 0.38f)
        )) {
            detail(assets.cylinder(g, orad, 0.012f, ox, 0.115f, oz, col(0x1E2023),
                divisions = 14, alpha = 0.5f))
        }
        // Tumpukan kardus/jeriken/ban tidak seragam di pojok timur laut
        detail(assets.box(g, 0.78f, 0.58f, 0.64f, 10.85f, 0.39f, -8.85f, col(0xB98A56), ry = 9f))
        detail(assets.box(g, 0.62f, 0.48f, 0.54f, 10.78f, 0.92f, -8.80f, col(0xA67C4E), ry = -13f))
        detail(assets.box(g, 0.52f, 0.40f, 0.46f, 10.05f, 0.30f, -9.15f, col(0xC49A66), ry = 24f))
        detail(assets.box(g, 0.34f, 0.50f, 0.25f, 11.25f, 0.35f, -7.95f, col(0x2E7D4F), ry = -8f, gloss = true))
        detail(assets.box(g, 0.34f, 0.44f, 0.25f, 10.82f, 0.32f, -7.88f, col(0xE8B81C), ry = 17f, gloss = true))
        detail(assets.cylinder(g, 0.36f, 0.24f, 10.15f, 0.46f, -8.15f, Palette.TIRE, rx = 82f, ry = 12f, divisions = 18))
        // Kabel semrawut wajar: dinding belakang melendut + lantai ke lift
        detail(assets.tube(g, Vector3(5.7f, 2.7f, -9.62f), Vector3(7.1f, 2.25f, -9.55f), 0.024f, Palette.BLACK))
        detail(assets.tube(g, Vector3(7.1f, 2.25f, -9.55f), Vector3(8.55f, 1.75f, -8.35f), 0.024f, Palette.BLACK))
        detail(assets.tube(g, Vector3(8.0f, 0.14f, -7.0f), Vector3(4.6f, 0.13f, -4.9f), 0.026f, col(0x2A2E35)))
        detail(assets.tube(g, Vector3(4.6f, 0.13f, -4.9f), Vector3(2.25f, 0.13f, -3.3f), 0.026f, col(0x2A2E35)))
        detail(assets.tube(g, Vector3(-11.6f, 3.1f, -6.2f), Vector3(-11.55f, 2.2f, -4.4f), 0.022f, Palette.BLACK))
        // Tanaman pot beragam di fasad (bebas celah kendaraan x +-2,9)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 1.0f, Palette.BRICK, Palette.LEAF), -6.5f, 0.06f, 10.62f)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.78f, col(0x2E5E8A), Palette.LEAF_LIGHT), 6.5f, 0.06f, 10.62f)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.66f, col(0x8A6A52), Palette.LEAF), -11.3f, 0.06f, 10.58f)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.9f, col(0x3E7C4F), Palette.LEAF), 11.3f, 0.06f, 10.58f)
        // Sapu + ember pojok barat daya
        detail(assets.tube(g, Vector3(-11.30f, 0.12f, 8.35f), Vector3(-11.68f, 1.38f, 8.12f), 0.026f, Palette.WOOD))
        detail(assets.box(g, 0.34f, 0.26f, 0.10f, -11.26f, 0.16f, 8.38f, col(0xD9A441), ry = 18f, rz = 8f))
        detail(assets.cylinder(g, 0.20f, 0.32f, -11.32f, 0.26f, 7.72f, col(0x2E7FB8), divisions = 14))
        detail(assets.cylinder(g, 0.18f, 0.03f, -11.32f, 0.43f, 7.72f, col(0x6FB6CC), divisions = 14))

        // ---- Kota sekitar bengkel & jalan utama ----
        fun spanduk(
            title: String, sub: String, x: Float, z: Float, yaw: Float,
            bg: Color, fg: Color, accent: Color
        ) {
            absorb(g, BangunanAsset.rangkaSpanduk(assets), x, 0f, z, yaw)
            absorb(
                g, textPanel(listOf(title), 3.3f, 0.98f, bg, fg, accent = accent,
                    jitter = true, faded = 0.55f, subtitle = sub,
                    backing = null, doubleSided = true),
                x, 1.96f, z, yaw
            )
        }
        spanduk("WARUNG KOPI JAYA", "KOPI - GORENGAN - MIE", -16f, 20.7f, 180f,
            col(0xF2E3C9), col(0x14532D), col(0xC0392B))
        spanduk("FOTOKOPI SINAR", "PRINT - JILID - LAMINATING", -24.9f, 7.7f, 0f,
            col(0xD6E4EC), Palette.NAVY, col(0xF28C1E))
        spanduk("LAUNDRY KILOAN", "6 JAM BERES - ANTAR JEMPUT", 18.6f, 20.9f, 180f,
            col(0xF2D6E4), col(0x5B2C6F), col(0x2E7FB8))
        spanduk("ES TEH JUMBO 3RB", "SEGAR - MANIS - DINGIN", -4.6f, 38.35f, 180f,
            col(0xF7E08A), col(0x7A3E14), col(0x2E7D4F))
        // Gerobak warung kopi pinggir jalan timur bengkel
        absorb(g, BangunanAsset.gerobakKopi(assets), 17.3f, 0.06f, 9.15f, -12f)
        absorb(g, textPanel(listOf("KOPI - ES TEH"), 1.05f, 0.38f, col(0x7A3E14), Palette.WHITE, jitter = true),
            17.18f, 1.02f, 9.66f, -12f)
        addCollider(1.95f, 1.35f, 1.05f, 17.3f, 0.72f, 9.15f)
        // Tambal aspal gelap + genangan kecil
        for ((px, pz, pry) in listOf(
            Triple(-20f, 12.3f, 6f), Triple(19f, 16.2f, -9f),
            Triple(-33f, 15.4f, 14f), Triple(30f, -25.8f, 4f), Triple(9f, 34.2f, -6f)
        )) {
            detail(assets.box(g, 3.1f, 0.018f, 1.35f, px, 0.108f, pz, col(0x23262B), ry = pry))
        }
        for ((px, pz, prad) in listOf(
            Triple(-8.5f, 10.75f, 0.72f), Triple(21.5f, 17.3f, 0.55f), Triple(5.5f, 40.2f, 0.62f)
        )) {
            detail(assets.cylinder(g, prad, 0.014f, px, 0.118f, pz, col(0x7FA8BC),
                divisions = 16, alpha = 0.5f, gloss = true))
        }
        // Jemuran rumah dekat bengkel & perumahan
        absorb(g, BangunanAsset.jemuran(assets), -15.9f, 0f, -13.8f, 24f)
        absorb(g, BangunanAsset.jemuran(assets), 13.6f, 0f, -34.2f, -18f)
        // Pot tanaman tidak seragam depan usaha dekat
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.92f, col(0xB85C3E), Palette.LEAF), -15.2f, 0f, 6.9f)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.72f, col(0xE8B81C), Palette.LEAF_LIGHT), 14.9f, 0f, 7.55f)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 1.12f, col(0x39434E), Palette.LEAF), -20.5f, 0f, 21.8f)
        // Nomor rumah/usaha
        absorb(g, textPanel(listOf("NO 12"), 0.64f, 0.42f, Palette.NAVY, Palette.WHITE),
            -19.2f, 1.38f, -21.20f, 180f)
        absorb(g, textPanel(listOf("NO 7"), 0.64f, 0.42f, col(0x14532D), Palette.WHITE),
            -8.2f, 1.38f, -38.02f, 180f)
        absorb(g, textPanel(listOf("NO 24"), 0.64f, 0.42f, col(0x9A3412), Palette.WHITE),
            -20.6f, 1.55f, 22.88f, 180f)
        // Variasi asimetris bangunan dekat: antena, parabola, tandon, AC
        absorb(g, BangunanAsset.antenaTv(assets), -23.2f, 5.30f, -15.9f, 30f)
        absorb(g, BangunanAsset.antenaTv(assets), 21.8f, 6.70f, 25.2f, 70f)
        absorb(g, BangunanAsset.parabola(assets), -21.5f, 4.52f, 0.5f, -24f)
        absorb(g, BangunanAsset.parabola(assets), 10.8f, 5.25f, -32.8f, 140f)
        absorb(g, BangunanAsset.tandonAir(assets), -24f, 0f, -10.55f, 12f)
        absorb(g, BangunanAsset.acOutdoor(assets), -18.4f, 3.38f, -19.30f, 180f)
        absorb(g, BangunanAsset.acOutdoor(assets), 27.9f, 4.45f, 22.90f, 180f)
        addCollider(1.25f, 3.7f, 1.25f, -24f, 1.85f, -10.55f)

        addStatic(g, 0f, 0f, 0f)
    }

    // ------------------------------------------------------------------
    // Registrasi aset statis (dengan culling) & collider
    // ------------------------------------------------------------------

    /**
     * Daftarkan grup statis. Part-partnya TIDAK langsung jadi draw call
     * sendiri-sendiri (v7: 3.866 cullable statis!): mereka dikumpulkan
     * lalu digabung di [finalizeStaticMerge] per material + sel spasial.
     * [mergeable]=false untuk aset yang materialnya berubah saat runtime.
     * [nonMergeableParts] lebih halus: hanya part itu yang tetap
     * individual (mobil servis: hanya part bodi yang warnanya diganti
     * sistem servis; 80+ part lain tetap digabung).
     */
    private fun addStatic(
        group: AssetGroup, x: Float, y: Float, z: Float, yawDeg: Float = 0f,
        mergeable: Boolean = true,
        nonMergeableParts: Set<AssetPart> = emptySet()
    ): AssetGroup {
        group.place(x, y, z, yawDeg)
        for (part in group.parts) {
            val center = group.worldCenter(part)
            val radius = (part.radius * group.scaleFactor).coerceAtLeast(0.35f)
            pendingStatic.add(
                PendingStaticPart(part, center, radius, mergeable && part !in nonMergeableParts)
            )
        }
        return group
    }

    /**
     * Penggabungan geometri statis (inti optimasi draw call v8).
     *
     * Setiap part statis kecil/sedang diekstrak vertex+indeksnya,
     * ditransformasikan ke ruang dunia, lalu digabung ke dalam satu Mesh
     * per (material, sel spasial 24x24 m, tingkat detail). Hasilnya satu
     * draw call per bucket yang terlihat, bukan satu per part: ribuan
     * part (bilah rolling door, buku/rak, pagar, marka, jendela...) jadi
     * ratusan bucket, dan culling jarak/frustum/detail tetap bekerja per
     * bucket. Part sangat besar (tanah, jalan, tembok keliling, atap:
     * radius > 11 m) dan part non-mergeable tetap individual supaya
     * culling-nya tidak membengkak dan materialnya bisa berubah.
     *
     * Keamanan: hanya model satu node/satu mesh part (semua model
     * AssetBuilder begitu) yang digabung; bentuk lain jatuh ke jalur
     * individual. Bucket dipecah sebelum melewati batas indeks short
     * (32.767 vertex). Normal ditransformasikan dengan matriks normal
     * (inverse-transpose) supaya skala non-uniform (bola gepeng dll.)
     * shading-nya tetap benar. UV dipertahankan apa adanya.
     */
    private fun finalizeStaticMerge() {
        val cellSize = 24f
        // Kunci bucket -> daftar part. Material diwakili string atributnya.
        val buckets = LinkedHashMap<String, MutableList<PendingStaticPart>>()
        val bucketMaterials = HashMap<String, Material>()
        var mergedPartCount = 0
        for (entry in pendingStatic) {
            val part = entry.part
            val model = part.instance.model
            val mergeableShape = entry.mergeable && entry.radius <= 11f &&
                model.nodes.size == 1 && model.nodes[0].parts.size == 1 &&
                model.nodes[0].parts[0].meshPart.offset == 0
            if (!mergeableShape) {
                cullables.add(CullableInstance(part.instance, entry.center, entry.radius, part.detailLevel))
                continue
            }
            val material = part.instance.materials[0]
            val cellX = floor(entry.center.x / cellSize).toInt()
            val cellZ = floor(entry.center.z / cellSize).toInt()
            val key = "$cellX,$cellZ,${part.detailLevel}|${materialKey(material)}"
            buckets.getOrPut(key) { mutableListOf() }.add(entry)
            if (!bucketMaterials.containsKey(key)) bucketMaterials[key] = material
            mergedPartCount++
        }
        pendingStatic.clear()

        val tmpPos = Vector3()
        val tmpNor = Vector3()
        val normalMatrix = Matrix4()
        for ((key, entries) in buckets) {
            val material = bucketMaterials[key]!!
            val detailLevel = entries[0].part.detailLevel
            // Pecah bucket jadi potongan <= 30.000 vertex (batas short).
            var chunkStart = 0
            while (chunkStart < entries.size) {
                var chunkVerts = 0
                var chunkEnd = chunkStart
                while (chunkEnd < entries.size) {
                    val v = entries[chunkEnd].part.instance.model.meshes[0].numVertices
                    if (chunkEnd > chunkStart && chunkVerts + v > 30000) break
                    chunkVerts += v
                    chunkEnd++
                }
                buildMergedChunk(entries.subList(chunkStart, chunkEnd), material, detailLevel, tmpPos, tmpNor, normalMatrix)
                chunkStart = chunkEnd
            }
        }
        // mergedPartCount hanya untuk dokumentasi/debug; cullables kini
        // berisi bucket hasil gabungan + part individual besar.
        check(mergedPartCount >= 0)
    }

    /** Bangun satu Mesh gabungan dari [entries] (material sama) + daftarkan cullable-nya. */
    private fun buildMergedChunk(
        entries: List<PendingStaticPart>, material: Material, detailLevel: Int,
        tmpPos: Vector3, tmpNor: Vector3, normalMatrix: Matrix4
    ) {
        var totalVerts = 0
        var totalIndices = 0
        for (entry in entries) {
            val mesh = entry.part.instance.model.meshes[0]
            totalVerts += mesh.numVertices
            totalIndices += mesh.numIndices
        }
        if (totalVerts == 0 || totalIndices == 0) return
        val vertices = FloatArray(totalVerts * 8) // pos3 + normal3 + uv2
        val indices = ShortArray(totalIndices)
        var vertOffset = 0
        var indexOffset = 0
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (entry in entries) {
            val instance = entry.part.instance
            val mesh = instance.model.meshes[0]
            val stride = mesh.vertexSize / 4
            val posOff = mesh.getVertexAttribute(VertexAttributes.Usage.Position).offset / 4
            val norOff = mesh.getVertexAttribute(VertexAttributes.Usage.Normal).offset / 4
            val uvAttr = mesh.getVertexAttribute(VertexAttributes.Usage.TextureCoordinates)
            val uvOff = if (uvAttr != null) uvAttr.offset / 4 else -1
            val src = FloatArray(mesh.numVertices * stride)
            mesh.getVertices(src)
            val srcIndices = ShortArray(mesh.numIndices)
            mesh.getIndices(srcIndices)
            // Matriks normal: inverse-transpose tanpa translasi.
            normalMatrix.set(instance.transform).inv().tra()
            normalMatrix.`val`[Matrix4.M03] = 0f
            normalMatrix.`val`[Matrix4.M13] = 0f
            normalMatrix.`val`[Matrix4.M23] = 0f
            val baseVertex = vertOffset / 8
            for (i in 0 until mesh.numVertices) {
                val si = i * stride
                tmpPos.set(src[si + posOff], src[si + posOff + 1], src[si + posOff + 2])
                    .mul(instance.transform)
                tmpNor.set(src[si + norOff], src[si + norOff + 1], src[si + norOff + 2])
                    .mul(normalMatrix).nor()
                val di = vertOffset + i * 8
                vertices[di] = tmpPos.x; vertices[di + 1] = tmpPos.y; vertices[di + 2] = tmpPos.z
                vertices[di + 3] = tmpNor.x; vertices[di + 4] = tmpNor.y; vertices[di + 5] = tmpNor.z
                vertices[di + 6] = if (uvOff >= 0) src[si + uvOff] else 0f
                vertices[di + 7] = if (uvOff >= 0) src[si + uvOff + 1] else 0f
                if (tmpPos.x < minX) minX = tmpPos.x
                if (tmpPos.y < minY) minY = tmpPos.y
                if (tmpPos.z < minZ) minZ = tmpPos.z
                if (tmpPos.x > maxX) maxX = tmpPos.x
                if (tmpPos.y > maxY) maxY = tmpPos.y
                if (tmpPos.z > maxZ) maxZ = tmpPos.z
            }
            for (j in srcIndices.indices) {
                indices[indexOffset + j] = (baseVertex + (srcIndices[j].toInt() and 0xFFFF)).toShort()
            }
            vertOffset += mesh.numVertices * 8
            indexOffset += mesh.numIndices
        }
        val mesh = Mesh(
            true, totalVerts, totalIndices,
            VertexAttribute.Position(), VertexAttribute.Normal(), VertexAttribute.TexCoords(0)
        )
        mesh.setVertices(vertices)
        mesh.setIndices(indices)
        val meshPart = MeshPart("merged", mesh, 0, totalIndices, GL20.GL_TRIANGLES)
        meshPart.update()
        val mergedMaterial = Material(material)
        val node = Node()
        node.id = "merged"
        node.parts.add(NodePart(meshPart, mergedMaterial))
        val model = Model()
        // Model.dispose hanya membuang managed disposables; daftarkan mesh
        // gabungan supaya VBO-nya benar-benar dilepas saat dunia dibuang.
        // (Tekstur material TIDAK ikut dibuang: milik AssetBuilder.)
        model.manageDisposable(mesh)
        model.meshes.add(mesh)
        model.meshParts.add(meshPart)
        model.materials.add(mergedMaterial)
        model.nodes.add(node)
        model.calculateTransforms()
        mergedModels.add(model)
        val center = Vector3((minX + maxX) * 0.5f, (minY + maxY) * 0.5f, (minZ + maxZ) * 0.5f)
        val dx = maxX - minX; val dy = maxY - minY; val dz = maxZ - minZ
        val radius = (sqrt(dx * dx + dy * dy + dz * dz) * 0.5f).coerceAtLeast(0.35f)
        cullables.add(CullableInstance(ModelInstance(model), center, radius, detailLevel))
    }

    /** Kunci identitas material untuk penggabungan (atribut yang memengaruhi tampilan). */
    private fun materialKey(material: Material): String {
        val sb = StringBuilder()
        for (attr in material) {
            sb.append(attr.type).append(':')
            when (attr) {
                is ColorAttribute -> sb.append(attr.color.r).append(',').append(attr.color.g)
                    .append(',').append(attr.color.b).append(',').append(attr.color.a)
                is TextureAttribute -> sb.append(System.identityHashCode(attr.textureDescription.texture))
                    .append(',').append(attr.offsetU).append(',').append(attr.offsetV)
                    .append(',').append(attr.scaleU).append(',').append(attr.scaleV)
                is FloatAttribute -> sb.append(attr.value)
                is BlendingAttribute -> sb.append(attr.opacity).append(',')
                    .append(attr.sourceFunction).append(',').append(attr.destFunction)
                else -> sb.append(attr.hashCode())
            }
            sb.append(';')
        }
        return sb.toString()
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
    // Lingkungan: tanah, jalan, bangunan (layout v9 sejajar jalan)
    // ------------------------------------------------------------------

    /** Collider rect lokal bangunan (cx,cz,w,d) ditransformasikan ke dunia. */
    private fun localCollider(
        bx: Float, bz: Float, yawDeg: Float,
        cx: Float, cz: Float, w: Float, d: Float, h: Float
    ) {
        val rad = Math.toRadians(yawDeg.toDouble())
        val c = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        val wx = bx + cx * c + cz * sn
        val wz = bz - cx * sn + cz * c
        val swapped = abs(sn) > 0.5f
        addCollider(if (swapped) d else w, h, if (swapped) w else d, wx, h / 2f, wz)
    }

    private fun addHouse(
        x: Float, z: Float, yawDeg: Float,
        wall: Color, roof: Color, accent: Color
    ) {
        addStatic(BangunanAsset.rumah(assets, wall, roof, accent), x, 0f, z, yawDeg)
        // collider badan saja: halaman, teras, dan gerbang bisa dimasuki
        localCollider(x, z, yawDeg, 0f, 0f, 9f, 7f, 3.6f)
        // pagar: depan dua sisi gerbang, samping, belakang
        localCollider(x, z, yawDeg, -2.82f, 5.5f, 4.05f, 0.18f, 0.95f)
        localCollider(x, z, yawDeg, 2.82f, 5.5f, 4.05f, 0.18f, 0.95f)
        localCollider(x, z, yawDeg, -4.85f, 0.92f, 0.18f, 9.15f, 0.95f)
        localCollider(x, z, yawDeg, 4.85f, 0.92f, 0.18f, 9.15f, 0.95f)
        localCollider(x, z, yawDeg, 0f, -3.65f, 9.7f, 0.18f, 0.95f)
    }

    private fun addRuko(x: Float, z: Float, yawDeg: Float, wall: Color, awning: Color) {
        addStatic(BangunanAsset.ruko(assets, wall, awning), x, 0f, z, yawDeg)
        localCollider(x, z, yawDeg, 0f, 0f, 9f, 7f, 6.4f)
    }

    private fun addGudang(x: Float, z: Float, yawDeg: Float, wall: Color, accent: Color) {
        addStatic(BangunanAsset.gudang(assets, wall, accent), x, 0f, z, yawDeg)
        localCollider(x, z, yawDeg, 0f, 0f, 11f, 7f, 4.6f)
        localCollider(x, z, yawDeg, -1.6f, 4.05f, 6.4f, 1.1f, 0.6f) // loading dock
    }

    private fun addTree(x: Float, z: Float, scale: Float) {
        addStatic(BangunanAsset.pohon(assets, scale), x, 0f, z, x * 7f + z * 3f)
        addCollider(0.45f, 2.2f, 0.45f, x, 1.1f, z)
    }

    /**
     * Lampu jalan: tiang statis ter-merge, kepala lampu (lightKind 3,
     * material unik) jadi grup dinamis kecil terpisah supaya bisa
     * menyala malam hari tanpa mengorbankan merge statis.
     */
    private fun addStreetLamp(x: Float, z: Float, yawDeg: Float) {
        val lamp = BangunanAsset.lampuJalan(assets)
        val headParts = lamp.parts.filter { it.lightKind == 3 }
        lamp.parts.removeAll(headParts)
        addStatic(lamp, x, 0f, z, yawDeg)
        val headGroup = AssetGroup()
        headGroup.parts.addAll(headParts)
        headGroup.place(x, 0f, z, yawDeg)
        dynamicGroups.add(headGroup)
        dynamicLightParts.addAll(headParts)
        addCollider(0.35f, 3f, 0.35f, x, 1.5f, z)
    }

    private fun buildEnvironment() {
        val ground = AssetGroup()
        // tanah rumput kota 14.1.0 (batas x -68..68, z -58..88,5) + latar luar
        assets.box(ground, 200f, 0.5f, 220f, 0f, -0.26f, 6f, Palette.GRASS)
        // halaman depan bengkel (paving)
        assets.box(ground, 30f, 0.08f, 5.5f, 0f, 0.02f, 7.25f, Palette.CONCRETE, tex = "floor_concrete.png")
        // area parkir paving
        assets.box(ground, 6f, 0.08f, 8f, 11.5f, 0.02f, 22.5f, Palette.CONCRETE, tex = "floor_concrete.png")
        assets.box(ground, 12f, 0.08f, 2.6f, -19f, 0.02f, 8.9f, Palette.CONCRETE, tex = "floor_concrete.png")
        assets.box(ground, 5.4f, 0.08f, 3.6f, 15.5f, 0.02f, 53.6f, Palette.CONCRETE, tex = "floor_concrete.png")

        // ---- Jalan: utama, lingkungan lama, distrik baru ----
        // horizontal: pusat z, lebar, panjang (x -59..59 kecuali utama)
        val hRoads = listOf(
            Triple(14f, 8f, 170f), Triple(-42f, 5f, 118f), Triple(-25f, 5f, 118f),
            Triple(35f, 5f, 118f), Triple(48f, 5f, 118f),
            Triple(74f, 5f, 118f) // 14.1.0: jalan distrik Kampung Aether Selatan
        )
        // pusat x, lebar 6; 14.1.0 disambung ke selatan z -44,5..76,5
        // melewati pertokoan selatan sampai jalan distrik z=74
        val vRoads = listOf(-56f, -38f, 38f, 56f)
        for ((cz, w, len) in hRoads) {
            assets.box(ground, len, 0.10f, w, 0f, 0.05f, cz, Palette.ASPHALT)
        }
        for (cx in vRoads) {
            assets.box(ground, 6f, 0.10f, 121f, cx, 0.045f, 16f, Palette.ASPHALT)
        }
        // trotoar tersegmentasi: tidak menembus aspal persimpangan,
        // dipotong <=20 m per potong supaya ikut merge + culling sel.
        fun sidewalkRun(horizontal: Boolean, fixed: Float, from: Float, to: Float, cuts: List<Pair<Float, Float>>) {
            var intervals = listOf(from to to)
            for ((c1, c2) in cuts) {
                intervals = intervals.flatMap { (a, b) ->
                    when {
                        c2 <= a || c1 >= b -> listOf(a to b)
                        c1 <= a && c2 >= b -> emptyList()
                        c1 <= a -> listOf(c2 to b)
                        c2 >= b -> listOf(a to c1)
                        else -> listOf(a to c1, c2 to b)
                    }
                }
            }
            for ((a, b) in intervals) {
                var start = a
                while (start < b - 0.05f) {
                    val end = minOf(start + 20f, b)
                    val len = end - start
                    val mid = (start + end) / 2f
                    if (horizontal) {
                        assets.box(ground, len, 0.14f, 1.3f, mid, 0.07f, fixed, Palette.CURB)
                    } else {
                        assets.box(ground, 1.3f, 0.14f, len, fixed, 0.07f, mid, Palette.CURB)
                    }
                    start = end
                }
            }
        }
        val vCuts = vRoads.map { (it - 3f) to (it + 3f) }
        val hCuts = hRoads.map { (cz, w, _) -> (cz - w / 2f) to (cz + w / 2f) }
        // trotoar jalan utama (utara lebih lebar di depan bengkel)
        assets.box(ground, 170f, 0.16f, 1.9f, 0f, 0.08f, 18.95f, Palette.CURB)
        assets.box(ground, 170f, 0.14f, 1.6f, 0f, 0.07f, 9.1f, Palette.CURB)
        for ((cz, w, _) in hRoads.drop(1)) {
            sidewalkRun(true, cz - w / 2f - 0.65f, -59f, 59f, vCuts)
            sidewalkRun(true, cz + w / 2f + 0.65f, -59f, 59f, vCuts)
        }
        for (cx in vRoads) {
            sidewalkRun(false, cx - 3.65f, -44.5f, 76.5f, hCuts)
            sidewalkRun(false, cx + 3.65f, -44.5f, 76.5f, hCuts)
        }
        // marka tengah putus-putus (kosong di persimpangan & zebra)
        for ((cz, _, _) in hRoads) {
            var mx = -57.2f
            while (mx <= 57.2f) {
                val nearCrossing = vRoads.any { abs(mx - it) < 4.6f }
                val nearZebra = if (cz == 14f) abs(mx - 8f) < 3.2f else abs(mx) < 2.6f
                if (!nearCrossing && !nearZebra) {
                    assets.box(ground, 2.0f, 0.02f, 0.16f, mx, 0.11f, cz,
                        if (cz == 14f) Palette.YELLOW_LINE else Palette.WHITE)
                }
                mx += 4.4f
            }
        }
        for (cx in vRoads) {
            var mz = -42.8f
            while (mz <= 74.8f) {
                val nearCrossing = hRoads.any { (cz, w, _) -> abs(mz - cz) < w / 2f + 1.8f }
                if (!nearCrossing) {
                    assets.box(ground, 0.16f, 0.02f, 2.0f, cx, 0.11f, mz, Palette.WHITE)
                }
                mz += 4.4f
            }
        }
        // garis tepi jalan utama
        assets.box(ground, 170f, 0.02f, 0.16f, 0f, 0.11f, 10.55f, Palette.WHITE)
        assets.box(ground, 170f, 0.02f, 0.16f, 0f, 0.11f, 17.45f, Palette.WHITE)
        // zebra cross: jalan utama x=8, distrik baru & taman x=0
        for (i in 0 until 6) {
            assets.box(ground, 2.6f, 0.02f, 0.62f, 8f, 0.11f, 10.9f + i * 1.28f, Palette.WHITE)
        }
        for (cz in listOf(-42f, 35f, 48f, 74f)) {
            for (i in 0 until 5) {
                assets.box(ground, 2.6f, 0.02f, 0.58f, 0f, 0.11f, cz - 1.9f + i * 0.95f, Palette.WHITE)
            }
        }
        addStatic(ground, 0f, 0f, 0f)
        addCollider(200f, 0.5f, 220f, 0f, -0.26f, 6f)

        // ---- Bengkel utama (fasad lampu dikeluarkan dari merge) ----
        val bengkel = BangunanAsset.bengkelUtama(assets)
        val fasadLamps = bengkel.parts.filter { it.lightKind == 3 }.toSet()
        dynamicLightParts.addAll(fasadLamps)
        addStatic(bengkel, 0f, 0f, 0f, nonMergeableParts = fasadLamps)
        addCollider(24f, 4.6f, 0.6f, 0f, 2.3f, -10f)
        addCollider(0.6f, 4.6f, 20f, -12f, 2.3f, 0f)
        addCollider(0.6f, 4.6f, 20f, 12f, 2.3f, 0f)
        addCollider(5.2f, 3.2f, 0.5f, -8.7f, 1.6f, 10f) // rolling door kiri
        addCollider(5.2f, 3.2f, 0.5f, 8.7f, 1.6f, 10f)  // rolling door kanan
        // Pilar fasad di celah pintu masuk tengah juga harus solid;
        // sebelumnya pemain bisa berjalan menembusnya.
        for (px in listOf(-5.8f, 0f, 5.8f)) {
            addCollider(0.65f, 4.6f, 0.65f, px, 2.3f, 10f)
        }

        // ---- Toko bangunan di seberang jalan (interior bisa dimasuki) ----
        addStatic(BangunanAsset.tokoBangunan(assets), 0f, 0f, 27f, 180f)
        addCollider(15f, 4.8f, 0.5f, 0f, 2.4f, 30.55f)
        addCollider(0.5f, 4.8f, 7.5f, -7.3f, 2.4f, 27f)
        addCollider(0.5f, 4.8f, 7.5f, 7.3f, 2.4f, 27f)
        addCollider(7.5f, 4.8f, 0.5f, 3.75f, 2.4f, 23.45f)
        addCollider(5.6f, 4.8f, 0.5f, -4.7f, 2.4f, 23.45f)
        for (rx in listOf(4.6f, 1.4f, -1.8f, -5.0f)) {
            addCollider(2.9f, 2.5f, 0.65f, rx, 1.25f, 30.05f)
        }
        addCollider(0.65f, 2.5f, 2.9f, 6.85f, 1.25f, 27.6f)
        addCollider(0.65f, 2.5f, 2.9f, -6.85f, 1.25f, 27.6f)
        addCollider(2.9f, 2.5f, 0.65f, -3.6f, 1.25f, 26.4f)
        addCollider(1.8f, 1.3f, 0.9f, 5.45f, 0.65f, 24.4f)
        addCollider(2.7f, 1.25f, 0.95f, 3.4f, 0.65f, 25.45f,
            InteractableTarget("toko_kasir", "Kasir Toko Bangunan", InteractableKind.SHOP_CASHIER))
        addCollider(3.4f, 1.1f, 1.4f, 5.2f, 0.55f, 21.4f)
        addCollider(2.8f, 0.9f, 1.2f, 1.35f, 0.45f, 21.25f)
        addCollider(2.4f, 1.3f, 1.2f, -4.35f, 0.65f, 21.25f)
        addCollider(2.4f, 0.6f, 0.55f, -3.85f, 0.3f, 24.1f)

        // ---- Bangunan inti sejajar jalan (v9: tidak ada yang miring) ----
        // Toko suku cadang digeser ke utara: awning/teras bebas trotoar
        addStatic(BangunanAsset.tokoSukuCadang(assets), -19f, 0f, 2.5f, 0f)
        addCollider(10f, 4.2f, 7f, -19f, 2.1f, 2.5f)
        // SPBU digeser ke utara: kanopi/tiang harga bebas trotoar
        addStatic(BangunanAsset.spbu(assets), 19f, 0f, 0.5f, 0f)
        addCollider(8f, 3.6f, 6f, 19f, 1.8f, -2f)
        addCollider(5.6f, 1.6f, 1.5f, 19f, 0.8f, 5.1f) // pulau pompa
        // Rumah Raka & bengkel pesaing: front menghadap jalan z=-25
        addHouse(-21f, -15.6f, 180f, col(0xE4D6BC), col(0x96503C), Palette.WOOD_DARK) // cat/atap pudar
        addStatic(BangunanAsset.bengkelPesaing(assets), 21f, 0f, -15f, 180f)
        addCollider(11f, 4.4f, 8f, 21f, 2.2f, -15f)

        // ---- Perumahan baru: dua baris menghadap jalan z=-42 ----
        val houseStyles = listOf(
            Triple(col(0xF0E4CC), col(0xA84A32), Palette.WOOD_DARK),
            Triple(col(0xDCE8D8), col(0x5A6E46), col(0x3E4A34)),
            Triple(col(0xD6E4EC), col(0x3A5A78), col(0x2A4055)),
            Triple(col(0xF2DCC8), col(0x8A4A2E), col(0x5E3420)),
            Triple(col(0xE8DCE8), col(0x6E4A6E), col(0x4A324A)),
            Triple(col(0xF4EBC8), col(0xB85C1E), col(0x7A3E14))
        )
        val houseXs = listOf(-47f, -22f, -7f, 8f, 23f, 47f)
        for ((i, hx) in houseXs.withIndex()) {
            val st = houseStyles[i % houseStyles.size]
            addHouse(hx, -51.5f, 0f, st.first, st.second, st.third)
            val st2 = houseStyles[(i + 3) % houseStyles.size]
            addHouse(hx, -32.45f, 180f, st2.first, st2.second, st2.third)
        }

        // ---- Ruko/warung sisi vertikal lama & jalan utama ----
        addRuko(-48f, -12f, 90f, col(0xE4EBD8), col(0xE86A17))
        addRuko(48f, -12f, -90f, col(0xDDE3EA), col(0x14532D))
        addRuko(-47f, 2.5f, 0f, col(0xF2E8CF), col(0xB85C1E))
        addRuko(47f, 2.5f, 0f, col(0xE8DCC8), col(0x2E6DA4))
        // ---- Selatan jalan utama: ruko menghadap jalan utama, rumah sisi vertikal ----
        addRuko(-24f, 26.5f, 180f, col(0xE2D4BE), col(0xB85A4A)) // awning pudar
        addRuko(24f, 26.5f, 180f, col(0xCBD8E2), col(0x3A6E9E)) // cat pudar
        addHouse(-48f, 25.5f, 90f, col(0xDCE8D8), col(0x5A6E46), col(0x3E4A34))
        addHouse(48f, 25.5f, -90f, col(0xF2DCC8), col(0x8A4A2E), col(0x5E3420))

        // ---- Pertokoan selatan baru: menghadap jalan z=48 ----
        val rukoStyles = listOf(
            col(0xE8DCC8) to col(0xC0392B), col(0xD6E4EC) to col(0x1F5FA8),
            col(0xF2E3C9) to col(0x1E7A46), col(0xEAD6E8) to col(0x7A3B8F),
            col(0xE4EBD8) to col(0xE86A17), col(0xF2E8CF) to col(0x2E6DA4)
        )
        for ((i, rx) in houseXs.withIndex()) {
            val st = rukoStyles[i % rukoStyles.size]
            addRuko(rx, 57.2f, 180f, st.first, st.second)
        }

        // ---- Kawasan gudang timur-barat di luar vertikal x=+-56 ----
        val gudangStyles = listOf(
            col(0xB8BFC4) to col(0x1F5FA8), col(0xC4B49A) to col(0xB85C1E),
            col(0xA8B8A8) to col(0x14532D)
        )
        for ((i, gz) in listOf(-52f, -6f, 25.6f).withIndex()) {
            val st = gudangStyles[i % gudangStyles.size]
            addGudang(-64f, gz, 90f, st.first, st.second)
            val st2 = gudangStyles[(i + 1) % gudangStyles.size]
            addGudang(64f, gz, -90f, st2.first, st2.second)
        }

        // ---- Taman kota / alun-alun (z 39,2..44) ----
        val taman = AssetGroup()
        assets.box(taman, 66f, 0.09f, 4.8f, 0f, 0.045f, 41.6f, Palette.GRASS_DARK)
        assets.box(taman, 66f, 0.11f, 1.7f, 0f, 0.055f, 41.6f, Palette.CURB) // jalur utama
        assets.box(taman, 1.7f, 0.11f, 4.8f, 0f, 0.055f, 41.6f, Palette.CURB) // jalur zebra
        for (px in listOf(-24f, -12f, 12f, 24f)) {
            assets.box(taman, 1.4f, 0.11f, 4.8f, px, 0.055f, 41.6f, Palette.SAND)
        }
        for (px in listOf(-30f, -18f, -6f, 6f, 18f, 30f)) {
            assets.sphere(taman, 0.55f, px, 0.42f, 39.9f, Palette.LEAF, sy = 0.8f)
            assets.sphere(taman, 0.55f, px, 0.42f, 43.3f, Palette.LEAF_LIGHT, sy = 0.8f)
        }
        addStatic(taman, 0f, 0f, 0f)
        addStatic(BangunanAsset.airMancur(assets), 0f, 0.09f, 41.6f, 0f)
        addCollider(4.4f, 1.2f, 4.4f, 0f, 0.6f, 41.6f)
        for ((bx, bz, byaw) in listOf(
            Triple(-6f, 43.35f, 180f), Triple(6f, 43.35f, 180f),
            Triple(-6f, 39.85f, 0f), Triple(6f, 39.85f, 0f),
            Triple(-18f, 41.6f, 90f), Triple(18f, 41.6f, -90f),
            Triple(-30f, 41.6f, 90f), Triple(30f, 41.6f, -90f)
        )) {
            addStatic(BangunanAsset.bangku(assets), bx, 0.09f, bz, byaw)
            localCollider(bx, bz, byaw, 0f, 0f, 1.9f, 0.7f, 0.9f)
        }

        // ---- Pohon (di rumput/trotoar lebar, tidak di aspal/footprint) ----
        val treeSpots = listOf(
            Triple(-15f, 8.9f, 1.05f), Triple(15f, 8.9f, 0.95f),
            Triple(-11f, 19.55f, 1.1f), Triple(11.5f, 19.55f, 1.0f),
            Triple(-26f, 8.6f, 1.2f), Triple(27f, 8.6f, 1.15f),
            Triple(-30f, -6f, 1.1f), Triple(30f, -6f, 1.05f),
            // pohon lama (-30,4) kini di dalam Warteg Sari Rasa: pindah
            // ke timur laut warteg, bebas footprint toko suku cadang
            Triple(-25f, -4f, 1.0f), Triple(30f, 4f, 1.1f),
            Triple(-14.5f, -51f, 1.1f), Triple(0.5f, -51f, 1.0f),
            Triple(15.5f, -51f, 1.15f), Triple(35f, -51f, 1.05f),
            Triple(-14.5f, -32.5f, 1.0f), Triple(0.5f, -32.5f, 1.1f),
            Triple(15.5f, -32.5f, 1.0f), Triple(-35f, -32.5f, 1.05f),
            Triple(-12f, 40.1f, 1.05f), Triple(12f, 43.1f, 1.1f),
            Triple(-24f, 43.1f, 1.0f), Triple(24f, 40.1f, 1.05f),
            Triple(-15f, 25f, 1.1f), Triple(15f, 25f, 1.0f),
            Triple(-63f, -38f, 1.2f), Triple(63f, -38f, 1.15f),
            Triple(-63f, 56f, 1.1f), Triple(63f, 56f, 1.2f),
            // pohon lama (+-35,56) kini di tepi aspal sambungan vertikal
            // x=+-38 (aspal mulai |x|=35): geser ke rumput celah ruko
            Triple(-32f, 56f, 1.0f), Triple(32f, 56f, 1.05f)
        )
        for ((tx, tz, ts) in treeSpots) addTree(tx, tz, ts)
        for ((sx, sz) in listOf(-13.2f to 9.5f, 13.2f to 9.5f, -8.6f to 20.3f, 8.6f to 20.3f,
            -30f to -19f, 30f to -19f, -15f to 52.6f, 30f to 52.6f)) {
            addStatic(BangunanAsset.semak(assets), sx, 0f, sz, sx * 11f)
        }

        // ---- Lampu jalan (kepala dinamis, menyala malam) ----
        for ((lx, lz, lyaw) in listOf(
            Triple(-30f, 9.55f, 0f), Triple(-9f, 9.55f, 0f), Triple(13f, 9.55f, 0f),
            Triple(30f, 9.55f, 0f), Triple(-44f, 18.45f, 180f), Triple(-13f, 18.45f, 180f),
            Triple(12.5f, 18.45f, 180f), Triple(44f, 18.45f, 180f),
            Triple(-30f, -38.85f, 180f), Triple(-15f, -45.15f, 0f),
            Triple(15f, -38.85f, 180f), Triple(30f, -45.15f, 0f),
            Triple(-24f, -21.85f, 180f), Triple(24f, -21.85f, 180f), Triple(0f, -28.15f, 0f),
            Triple(-24f, 38.15f, 0f), Triple(24f, 38.15f, 0f), Triple(0f, 31.85f, 180f),
            Triple(-30f, 51.15f, 180f), Triple(-15f, 44.85f, 0f),
            Triple(15f, 51.15f, 180f), Triple(30f, 44.85f, 0f),
            Triple(-59.65f, -32f, 90f), Triple(59.65f, -32f, -90f),
            Triple(-59.65f, 42f, 90f), Triple(59.65f, 42f, -90f)
        )) {
            addStreetLamp(lx, lz, lyaw)
        }

        // ---- Rambu lalu lintas & penunjuk arah distrik ----
        for ((sx, sz, syaw) in listOf(
            Triple(41.8f, 20.5f, 180f), Triple(-41.8f, -20.5f, 0f),
            Triple(52.8f, -38.6f, 180f), Triple(-52.8f, 44.6f, 0f)
        )) {
            addStatic(BangunanAsset.rambuStop(assets), sx, 0f, sz, syaw)
            addCollider(0.3f, 2.4f, 0.3f, sx, 1.2f, sz)
        }
        for ((sx, sz, syaw, board, right) in listOf(
            listOf(-34.2f, 20.4f, 90f, col(0x14532D), true),
            listOf(34.2f, -20.4f, -90f, col(0x1F5FA8), false),
            listOf(-34.2f, -38.6f, 90f, col(0x1E7A46), true),
            listOf(34.2f, 44.6f, -90f, col(0x7A3B8F), false),
            listOf(-52.8f, -6f, 90f, col(0xB85C1E), true),
            listOf(52.8f, 25f, -90f, col(0xB85C1E), false)
        )) {
            addStatic(
                BangunanAsset.rambuArah(assets, board as Color, right as Boolean),
                sx as Float, 0f, sz as Float, syaw as Float
            )
            addCollider(0.3f, 2.6f, 0.3f, sx, 1.3f, sz)
        }

        // ---- Awan & bukit latar (disesuaikan bounds baru) ----
        val sky = AssetGroup()
        for ((cx, cy, cz, cs) in listOf(
            listOf(-40f, 26f, -52f, 1.3f), listOf(10f, 29f, -58f, 1.6f),
            listOf(44f, 25f, 40f, 1.2f), listOf(-46f, 28f, 46f, 1.45f),
            listOf(0f, 30f, 66f, 1.35f)
        )) {
            assets.sphere(sky, 3.2f * cs, cx, cy, cz, Palette.WHITE, sx = 1.7f, sy = 0.42f, sz = 0.9f, emissive = true)
            assets.sphere(sky, 2.2f * cs, cx + 3.4f * cs, cy + 0.5f, cz, Palette.WHITE, sx = 1.5f, sy = 0.45f, emissive = true)
            assets.sphere(sky, 1.9f * cs, cx - 3.2f * cs, cy + 0.3f, cz + 0.6f, Palette.WHITE, sx = 1.4f, sy = 0.42f, emissive = true)
        }
        assets.sphere(sky, 42f, -66f, -10f, -96f, Palette.GRASS_DARK, sy = 0.34f)
        assets.sphere(sky, 46f, 62f, -11f, -100f, col(0x46683C), sy = 0.32f)
        assets.sphere(sky, 40f, -70f, -10f, 104f, col(0x46683C), sy = 0.30f)
        addStatic(sky, 0f, 0f, 0f)
    }


    // ------------------------------------------------------------------
    // Distrik baru 14.1.0: Kampung Aether Selatan (jalan z=74)
    // ------------------------------------------------------------------

    /**
     * Warung/kios kecil distrik: badan + etalase kaca + awning garis +
     * papan nama terbaca + teras bangku panjang. Hadap +Z lokal,
     * footprint lokal x +-4,2, z -4,0..4,0 (sesuai MapBounds).
     * Detail kecil diberi detailLevel 1 supaya LOD jarak bekerja.
     */
    private fun addWarungKecil(
        x: Float, z: Float, yawDeg: Float, sign: String, subtitle: String,
        wall: Color, accent: Color
    ) {
        val g = AssetGroup()
        fun detail(part: AssetPart): AssetPart { part.detailLevel = 1; return part }
        assets.box(g, 8.4f, 0.14f, 8.0f, 0f, 0.07f, 0f, Palette.CONCRETE, tex = "floor_concrete.png")
        assets.box(g, 7.6f, 3.1f, 5.0f, 0f, 1.69f, -1.1f, wall)
        assets.box(g, 7.7f, 0.75f, 5.1f, 0f, 0.51f, -1.1f, accent)
        assets.box(g, 8.2f, 0.16f, 5.8f, 0f, 3.38f, -1.0f, Palette.WHITE, tex = "roof_metal.png", rx = 6f)
        assets.box(g, 7.8f, 0.09f, 2.3f, 0f, 2.74f, 2.5f, Palette.WHITE, tex = "awning_stripes.png", rx = 14f)
        for (px in listOf(-3.7f, 3.7f)) {
            assets.cylinder(g, 0.07f, 2.62f, px, 1.31f, 3.4f, Palette.STEEL_DARK, divisions = 10)
        }
        // etalase kaca + pintu + jendela samping
        assets.box(g, 3.5f, 1.6f, 0.10f, -1.65f, 1.62f, 1.43f, Palette.GLASS_LIGHT, gloss = true, alpha = 0.55f)
        detail(assets.box(g, 3.6f, 0.10f, 0.14f, -1.65f, 2.46f, 1.44f, Palette.WOOD_DARK))
        detail(assets.box(g, 3.6f, 0.10f, 0.14f, -1.65f, 0.80f, 1.44f, Palette.WOOD_DARK))
        for (i in 0 until 3) {
            detail(assets.box(g, 0.72f, 0.42f, 0.30f, -2.75f + i * 1.05f, 1.05f, 1.30f,
                listOf(col(0xC0392B), col(0xF2C230), col(0x2E7D4F))[i], gloss = true))
        }
        assets.box(g, 1.1f, 2.4f, 0.12f, 2.55f, 1.34f, 1.43f, Palette.WOOD_DARK, tex = "wood_planks.png")
        detail(assets.sphere(g, 0.05f, 2.15f, 1.34f, 1.53f, Palette.CHROME, gloss = true))
        // papan nama utama + spanduk kecil di awning
        absorb(
            g, textPanel(listOf(sign), 5.8f, 0.98f, col(0xF2E3C9), col(0x14532D),
                accent = accent, jitter = true, subtitle = subtitle),
            0f, 3.95f, 1.30f
        )
        for (px in listOf(-2.5f, 2.5f)) {
            detail(assets.cylinder(g, 0.035f, 0.65f, px, 3.42f, 1.30f, Palette.STEEL_DARK, divisions = 8))
        }
        // bangku panjang + meja teras + krat minuman + galon
        assets.box(g, 3.1f, 0.08f, 0.42f, -1.55f, 0.48f, 3.05f, Palette.WOOD)
        for (lx in listOf(-2.85f, -0.25f)) {
            detail(assets.box(g, 0.09f, 0.48f, 0.36f, lx, 0.24f, 3.05f, Palette.WOOD_DARK))
        }
        assets.box(g, 1.15f, 0.07f, 0.75f, 1.65f, 0.74f, 2.95f, Palette.WOOD)
        for (lx in listOf(1.2f, 2.1f)) for (lz in listOf(2.68f, 3.22f)) {
            detail(assets.box(g, 0.07f, 0.74f, 0.07f, lx, 0.37f, lz, Palette.WOOD_DARK))
        }
        detail(assets.box(g, 0.62f, 0.34f, 0.46f, 3.35f, 0.31f, 2.2f, col(0x1F5FA8), ry = 8f, gloss = true))
        detail(assets.box(g, 0.62f, 0.34f, 0.46f, 3.30f, 0.66f, 2.22f, col(0xC0392B), ry = -6f, gloss = true))
        detail(assets.cylinder(g, 0.17f, 0.52f, -3.45f, 0.40f, 2.35f, col(0x7FA8BC),
            divisions = 12, alpha = 0.8f, gloss = true))
        addStatic(g, x, 0f, z, yawDeg)
        localCollider(x, z, yawDeg, 0f, -1.1f, 7.6f, 5.0f, 3.3f)
        localCollider(x, z, yawDeg, -3.7f, 3.4f, 0.25f, 0.25f, 2.7f)
        localCollider(x, z, yawDeg, 3.7f, 3.4f, 0.25f, 0.25f, 2.7f)
        localCollider(x, z, yawDeg, -1.55f, 3.05f, 3.2f, 0.55f, 0.75f)
        localCollider(x, z, yawDeg, 1.65f, 2.95f, 1.25f, 0.85f, 0.95f)
    }

    /**
     * Distrik baru di ujung selatan yang dulu putus di tembok z=62:
     * jalan vertikal x=+-38/+-56 kini menyambung ke jalan horizontal
     * z=74 (aspal/trotoar/marka di buildEnvironment), dengan baris
     * ruko/rumah/warung di kedua sisi, taman kampung, papan nama
     * distrik di kedua sambungan vertikal, lampu jalan, dan pohon.
     * Pola addHouse/addRuko yang ada dipakai ulang (merge + LOD sama),
     * jadi tambahan draw call hanya bucket sel spasial baru.
     */
    private fun buildDistrikSelatan() {
        val houseStyles = listOf(
            Triple(col(0xF2DCC8), col(0x8A4A2E), col(0x5E3420)),
            Triple(col(0xDCE8D8), col(0x5A6E46), col(0x3E4A34)),
            Triple(col(0xF0E4CC), col(0xA84A32), Palette.WOOD_DARK)
        )
        // Baris utara jalan z=74 (menghadap selatan ke jalan distrik)
        addRuko(-47f, 65f, 0f, col(0xE8DCC8), col(0x1E7A46))
        addHouse(-22f, 64.7f, 0f, houseStyles[0].first, houseStyles[0].second, houseStyles[0].third)
        addWarungKecil(-7f, 65.75f, 0f, "WARUNG KOPI BU NING", "KOPI - GORENGAN - MIE",
            col(0xF2E3C9), col(0xB85C1E))
        addHouse(8f, 64.7f, 0f, houseStyles[1].first, houseStyles[1].second, houseStyles[1].third)
        addRuko(23f, 65f, 0f, col(0xD6E4EC), col(0xC0392B))
        addHouse(47f, 64.7f, 0f, houseStyles[2].first, houseStyles[2].second, houseStyles[2].third)
        // Baris selatan jalan z=74 (menghadap utara), taman di tengah
        addHouse(-47f, 83.3f, 180f, houseStyles[1].first, houseStyles[1].second, houseStyles[1].third)
        addRuko(-22f, 82.85f, 180f, col(0xF2E8CF), col(0x2E6DA4))
        addHouse(23f, 83.3f, 180f, houseStyles[0].first, houseStyles[0].second, houseStyles[0].third)
        addWarungKecil(47f, 82.25f, 180f, "TOKO KELONTONG JAYA", "SEMBAKO - PULSA - GAS LPG",
            col(0xE4EBD8), col(0x14532D))

        // ---- Taman Kampung Selatan (x -13..13, z 77,9..86,6) ----
        val taman = AssetGroup()
        assets.box(taman, 26f, 0.09f, 8.7f, 0f, 0.045f, 82.25f, Palette.GRASS_DARK)
        assets.box(taman, 26f, 0.11f, 1.7f, 0f, 0.055f, 82.25f, Palette.CURB)
        assets.box(taman, 1.7f, 0.11f, 8.7f, 0f, 0.055f, 82.25f, Palette.CURB)
        for (px in listOf(-11f, -5.5f, 5.5f, 11f)) {
            assets.sphere(taman, 0.55f, px, 0.42f, 79.1f, Palette.LEAF, sy = 0.8f)
            assets.sphere(taman, 0.55f, px, 0.42f, 85.4f, Palette.LEAF_LIGHT, sy = 0.8f)
        }
        // ayunan sederhana barat + perosotan timur (detail taman anak)
        for (px in listOf(-8.6f, -5.4f)) {
            assets.cylinder(taman, 0.05f, 2.2f, px, 1.1f, 84.9f, Palette.STEEL_DARK, divisions = 8)
        }
        assets.cylinder(taman, 0.045f, 3.4f, -7f, 2.22f, 84.9f, Palette.STEEL_DARK, rz = 90f, divisions = 8)
        for (px in listOf(-7.85f, -6.15f)) {
            for (ox in listOf(-0.24f, 0.24f)) {
                val chain = assets.cylinder(taman, 0.016f, 1.15f, px + ox, 1.62f, 84.9f,
                    Palette.STEEL, divisions = 6)
                chain.detailLevel = 1
            }
            assets.box(taman, 0.62f, 0.06f, 0.34f, px, 1.02f, 84.9f, Palette.ORANGE, gloss = true)
        }
        assets.box(taman, 0.72f, 0.09f, 2.7f, 7f, 0.92f, 85.15f, col(0xC0392B), rx = 30f, gloss = true)
        assets.box(taman, 0.85f, 0.10f, 0.85f, 7f, 1.62f, 83.95f, Palette.STEEL_DARK)
        for (px in listOf(6.65f, 7.35f)) {
            assets.cylinder(taman, 0.045f, 1.62f, px, 0.81f, 83.95f, Palette.STEEL_DARK, divisions = 8)
        }
        for (i in 0 until 4) {
            val step = assets.box(taman, 0.72f, 0.06f, 0.24f, 7f, 0.34f + i * 0.4f, 83.35f - i * 0.02f, Palette.STEEL)
            step.detailLevel = 1
        }
        // papan nama taman menghadap jalan (utara)
        for (px in listOf(-1.7f, 1.7f)) {
            assets.cylinder(taman, 0.06f, 1.9f, px, 0.95f, 78.55f, Palette.WOOD_DARK, divisions = 8)
        }
        absorb(
            taman, textPanel(listOf("TAMAN KAMPUNG"), 4.4f, 0.95f, col(0x14532D), Palette.WHITE,
                accent = Palette.YELLOW_LINE, jitter = true, subtitle = "KAMPUNG AETHER SELATAN"),
            0f, 2.15f, 78.55f, 180f
        )
        addStatic(taman, 0f, 0f, 0f)
        addCollider(0.25f, 1.9f, 0.25f, -1.7f, 0.95f, 78.55f)
        addCollider(0.25f, 1.9f, 0.25f, 1.7f, 0.95f, 78.55f)
        addCollider(3.6f, 2.3f, 0.7f, -7f, 1.15f, 84.9f)
        addCollider(1.1f, 1.8f, 2.6f, 7f, 0.9f, 84.8f)
        for ((bx, bz, byaw) in listOf(
            Triple(-4.5f, 80.9f, 0f), Triple(4.5f, 80.9f, 0f),
            Triple(-4.5f, 83.6f, 180f), Triple(4.5f, 83.6f, 180f)
        )) {
            addStatic(BangunanAsset.bangku(assets), bx, 0.09f, bz, byaw)
            localCollider(bx, bz, byaw, 0f, 0f, 1.9f, 0.7f, 0.9f)
        }

        // ---- Papan nama distrik di kedua sambungan vertikal ----
        for (side in listOf(-1f, 1f)) {
            val sx = side * 32.6f
            val signGroup = AssetGroup()
            for (px in listOf(sx - 1.8f, sx + 1.8f)) {
                assets.cylinder(signGroup, 0.09f, 3.1f, px, 1.55f, 63.5f, Palette.WOOD_DARK, divisions = 10)
                addCollider(0.3f, 3.1f, 0.3f, px, 1.55f, 63.5f)
            }
            absorb(
                signGroup, textPanel(listOf("KAMPUNG AETHER"), 4.8f, 1.25f, col(0x14532D),
                    Palette.WHITE, accent = Palette.YELLOW_LINE, jitter = true,
                    subtitle = "SELATAN - RT 05 RW 03"),
                sx, 3.35f, 63.5f, 180f
            )
            addStatic(signGroup, 0f, 0f, 0f)
        }

        // ---- Lampu jalan, pohon, semak, rambu distrik ----
        for ((lx, lz, lyaw) in listOf(
            Triple(-30f, 70.85f, 0f), Triple(-15f, 70.85f, 0f),
            Triple(15f, 70.85f, 0f), Triple(30f, 70.85f, 0f),
            Triple(-30f, 77.15f, 180f), Triple(-15f, 77.15f, 180f),
            Triple(15f, 77.15f, 180f), Triple(30f, 77.15f, 180f),
            Triple(-41.65f, 63f, 90f), Triple(41.65f, 63f, -90f)
        )) {
            addStreetLamp(lx, lz, lyaw)
        }
        for ((tx, tz, ts) in listOf(
            Triple(-15f, 64f, 1.05f), Triple(15f, 64f, 1.1f),
            Triple(-32f, 68f, 1.0f), Triple(32f, 68f, 1.05f),
            Triple(-30f, 84f, 1.1f), Triple(15f, 84f, 1.0f),
            Triple(-9f, 80.5f, 1.0f), Triple(9f, 84.5f, 1.05f),
            Triple(-63f, 74f, 1.15f), Triple(63f, 74f, 1.1f)
        )) {
            addTree(tx, tz, ts)
        }
        for ((sx, sz) in listOf(-15f to 68.5f, 15f to 68.5f, -30f to 79f, 30f to 79f)) {
            addStatic(BangunanAsset.semak(assets), sx, 0f, sz, sx * 7f)
        }
        for ((sx, sz, syaw) in listOf(
            Triple(33.2f, 70.2f, 180f), Triple(-33.2f, 77.8f, 0f)
        )) {
            addStatic(BangunanAsset.rambuStop(assets), sx, 0f, sz, syaw)
            addCollider(0.3f, 2.4f, 0.3f, sx, 1.2f, sz)
        }
    }

    // ------------------------------------------------------------------
    // Warteg Sari Rasa 14.1.0 (barat bengkel, x=-30 z=3)
    // ------------------------------------------------------------------

    /**
     * Warteg khas Indonesia menghadap selatan ke jalan utama, di lahan
     * kosong antara Toko Suku Cadang (x -24..-14) dan jalan vertikal
     * barat (aspal x -41..-35): footprint x -34,2..-25,8, z -0,2..8,2.
     * Etalase kaca lauk di z=5,05, [WARTEG_VENDOR_NAME] berdiri di
     * belakangnya (z=4,05) menghadap pelanggan, teras bangku/meja di
     * kiri-kanan dan lorong tengah x -31,9..-28,1 bebas collider
     * untuk pemain berdiri di [wartegServePosition].
     */
    private fun buildWarteg() {
        val g = AssetGroup()
        fun detail(part: AssetPart, level: Int = 1): AssetPart {
            part.detailLevel = level
            return part
        }
        val cream = col(0xF2E3C9)
        val green = col(0x1E7A46)
        val greenDark = col(0x14532D)
        // lantai + teras
        assets.box(g, 8.8f, 0.14f, 6.4f, -30f, 0.07f, 3.0f, Palette.CONCRETE, tex = "floor_concrete.png")
        assets.box(g, 8.8f, 0.12f, 2.3f, -30f, 0.06f, 7.05f, Palette.CURB)
        // dinding belakang & samping (depan terbuka khas warteg)
        assets.box(g, 8.4f, 3.3f, 0.25f, -30f, 1.79f, 0.05f, cream)
        assets.box(g, 8.4f, 0.85f, 0.28f, -30f, 0.56f, 0.05f, green)
        for (sx in listOf(-34.05f, -25.95f)) {
            assets.box(g, 0.25f, 3.3f, 6.0f, sx, 1.79f, 3.0f, cream)
            assets.box(g, 0.28f, 0.85f, 6.0f, sx, 0.56f, 3.0f, green)
            // jendela kaca samping
            detail(assets.box(g, 0.08f, 1.1f, 1.7f, sx, 2.15f, 2.6f,
                Palette.GLASS_LIGHT, gloss = true, alpha = 0.6f))
            // pilar depan
            assets.cylinder(g, 0.11f, 3.3f, if (sx < -30f) -33.9f else -26.1f, 1.79f, 5.95f,
                greenDark, divisions = 12)
        }
        // atap seng miring + lis fasad hijau
        assets.box(g, 9.4f, 0.16f, 7.6f, -30f, 3.62f, 2.85f, Palette.WHITE, tex = "roof_metal.png", rx = 6f)
        assets.box(g, 9.4f, 0.42f, 0.12f, -30f, 3.30f, 6.08f, greenDark, gloss = true)
        // spanduk utama WARTEG (terbaca dari jalan utama & bengkel)
        absorb(
            g, textPanel(listOf("WARTEG SARI RASA"), 6.9f, 1.08f, cream, greenDark,
                accent = col(0xC0392B), jitter = true,
                subtitle = "NASI CAMPUR - SOTO - ES TEH", doubleSided = true),
            -30f, 4.05f, 6.18f
        )
        for (px in listOf(-33.2f, -26.8f)) {
            detail(assets.cylinder(g, 0.035f, 0.75f, px, 3.55f, 6.18f, Palette.STEEL_DARK, divisions = 8))
        }
        // papan menu harga besar di dinding belakang (terbaca dari teras)
        absorb(
            g, textPanel(
                listOf("MENU", "NASI AYAM RP90", "NASI TELUR RP60", "MIE GORENG RP70", "ES TEH RP15"),
                2.7f, 1.65f, col(0x2A2E35), Palette.WHITE, jitter = true
            ), -32.25f, 2.28f, 0.24f
        )
        // papan menu kecil di pilar timur, dekat titik berdiri pemain
        absorb(
            g, textPanel(listOf("MENU", "AYAM RP90", "TELUR RP60", "ES TEH RP15"),
                1.05f, 1.30f, cream, greenDark, accent = col(0xC0392B), jitter = true),
            -26.55f, 1.78f, 6.10f
        )
        absorb(
            g, textPanel(listOf("BUKA", "07.00-21.00"), 1.15f, 0.72f,
                greenDark, Palette.WHITE, jitter = true),
            -33.45f, 1.95f, 6.10f
        )
        // rak piring/gelas dinding belakang timur + jam dinding
        assets.box(g, 2.7f, 0.07f, 0.42f, -27.65f, 2.02f, 0.42f, Palette.WOOD)
        assets.box(g, 2.7f, 0.07f, 0.42f, -27.65f, 2.48f, 0.42f, Palette.WOOD)
        for (i in 0 until 5) {
            detail(assets.cylinder(g, 0.11f, 0.16f, -28.75f + i * 0.52f, 2.14f, 0.42f,
                Palette.WHITE, divisions = 12), 2)
            detail(assets.cylinder(g, 0.075f, 0.20f, -28.75f + i * 0.52f, 2.62f, 0.42f,
                col(0x7FA8BC), divisions = 10, alpha = 0.8f, gloss = true), 2)
        }
        detail(assets.cylinder(g, 0.30f, 0.06f, -30f, 2.92f, 0.24f, Palette.WHITE, rx = 90f, divisions = 18))
        detail(assets.box(g, 0.04f, 0.22f, 0.03f, -30f, 2.98f, 0.29f, Palette.BLACK), 2)
        detail(assets.box(g, 0.16f, 0.04f, 0.03f, -29.93f, 2.92f, 0.29f, Palette.BLACK), 2)

        // ---- Etalase kaca lauk (z=5,05) + meja counter ----
        assets.box(g, 5.8f, 0.92f, 0.88f, -30f, 0.60f, 5.05f, Palette.WOOD, tex = "wood_planks.png")
        assets.box(g, 5.9f, 0.09f, 0.98f, -30f, 1.10f, 5.05f, greenDark, gloss = true)
        // bingkai etalase + kaca depan/samping/atas (tipis, wajah
        // pedagang tetap terlihat di atas & menembus kaca)
        for (px in listOf(-32.85f, -27.15f)) {
            assets.box(g, 0.09f, 0.68f, 0.09f, px, 1.45f, 5.46f, Palette.STEEL_DARK)
            assets.box(g, 0.09f, 0.68f, 0.09f, px, 1.45f, 4.66f, Palette.STEEL_DARK)
        }
        assets.box(g, 5.85f, 0.09f, 0.95f, -30f, 1.82f, 5.05f, Palette.STEEL_DARK, gloss = true)
        assets.box(g, 5.65f, 0.60f, 0.04f, -30f, 1.46f, 5.46f,
            Palette.GLASS_LIGHT, gloss = true, alpha = 0.30f)
        for (px in listOf(-32.85f, -27.15f)) {
            detail(assets.box(g, 0.04f, 0.60f, 0.80f, px, 1.46f, 5.05f,
                Palette.GLASS_LIGHT, gloss = true, alpha = 0.30f))
        }
        detail(assets.box(g, 5.65f, 0.04f, 0.84f, -30f, 1.76f, 5.05f,
            Palette.GLASS_LIGHT, gloss = true, alpha = 0.28f))
        // nampan lauk di dalam etalase: ayam, telur, sambal, sayur,
        // tempe, ikan — gundukan makanan berwarna di atas nampan baja
        val lauk = listOf(
            col(0x9A5A2E), col(0xE8B81C), col(0xC0392B),
            col(0x3E7C4F), col(0xB98A56), col(0x8A6A52)
        )
        for ((i, food) in lauk.withIndex()) {
            val tx = -32.35f + i * 0.94f
            detail(assets.box(g, 0.82f, 0.07f, 0.60f, tx, 1.18f, 5.05f, Palette.STEEL, gloss = true))
            detail(assets.sphere(g, 0.30f, tx, 1.24f, 5.05f, food,
                sx = 1.25f, sy = 0.42f, sz = 0.85f, segW = 12, segH = 8))
            detail(assets.sphere(g, 0.16f, tx - 0.16f, 1.30f, 4.94f, food,
                sx = 1.1f, sy = 0.55f, sz = 0.9f, segW = 10, segH = 8), 2)
        }
        // panci besar + nasi + rice cooker di belakang counter
        assets.box(g, 1.7f, 0.85f, 0.80f, -33.05f, 0.56f, 4.15f, Palette.WOOD_DARK)
        assets.cylinder(g, 0.36f, 0.44f, -33.05f, 1.21f, 4.15f, Palette.STEEL, divisions = 16, gloss = true)
        detail(assets.sphere(g, 0.31f, -33.05f, 1.44f, 4.15f, Palette.WHITE, sy = 0.45f, segW = 14, segH = 10))
        detail(assets.cylinder(g, 0.38f, 0.05f, -33.05f, 1.52f, 4.15f, Palette.STEEL_DARK, divisions = 16))
        assets.box(g, 1.5f, 0.85f, 0.80f, -26.95f, 0.56f, 4.15f, Palette.WOOD_DARK)
        assets.cylinder(g, 0.28f, 0.40f, -26.95f, 1.19f, 4.15f, Palette.WHITE, divisions = 16, gloss = true)
        detail(assets.sphere(g, 0.27f, -26.95f, 1.40f, 4.15f, col(0xE8E0C8), sy = 0.55f, segW = 14, segH = 10))
        detail(assets.box(g, 0.16f, 0.08f, 0.05f, -26.95f, 1.16f, 4.44f, col(0xC0392B), emissive = true), 2)
        // galon + ember + sapu di pojok dalam
        detail(assets.cylinder(g, 0.19f, 0.58f, -33.55f, 0.43f, 1.15f, col(0x7FA8BC),
            divisions = 12, alpha = 0.85f, gloss = true))
        detail(assets.cylinder(g, 0.20f, 0.32f, -26.55f, 0.30f, 1.25f, col(0x2E7FB8), divisions = 12))
        detail(assets.tube(g, Vector3(-26.35f, 0.14f, 2.2f), Vector3(-26.08f, 1.42f, 2.05f), 0.026f, Palette.WOOD))
        detail(assets.box(g, 0.34f, 0.26f, 0.10f, -26.38f, 0.20f, 2.22f, col(0xD9A441), ry = 14f, rz = 8f))

        // ---- Teras: meja + bangku panjang kiri-kanan, lorong bebas ----
        for (tx in listOf(-32.9f, -27.1f)) {
            assets.box(g, 2.0f, 0.08f, 0.85f, tx, 0.76f, 7.05f, Palette.WOOD, tex = "wood_planks.png")
            for (lx in listOf(tx - 0.85f, tx + 0.85f)) for (lz in listOf(6.75f, 7.35f)) {
                detail(assets.box(g, 0.08f, 0.76f, 0.08f, lx, 0.38f, lz, Palette.WOOD_DARK))
            }
            for (bz in listOf(6.42f, 7.68f)) {
                assets.box(g, 2.0f, 0.07f, 0.34f, tx, 0.47f, bz, Palette.WOOD)
                for (lx in listOf(tx - 0.85f, tx + 0.85f)) {
                    detail(assets.box(g, 0.08f, 0.47f, 0.28f, lx, 0.24f, bz, Palette.WOOD_DARK))
                }
            }
            // piring nasi + gelas teh di meja
            detail(assets.cylinder(g, 0.15f, 0.035f, tx - 0.45f, 0.82f, 7.0f, Palette.WHITE, divisions = 14), 2)
            detail(assets.sphere(g, 0.10f, tx - 0.45f, 0.86f, 7.0f, Palette.WHITE, sy = 0.55f, segW = 10, segH = 8), 2)
            detail(assets.cylinder(g, 0.055f, 0.13f, tx + 0.42f, 0.87f, 7.18f, col(0xB85C1E),
                divisions = 10, alpha = 0.9f, gloss = true), 2)
            detail(assets.sphere(g, 0.11f, tx + 0.05f, 0.88f, 6.88f, Palette.STEEL, sy = 0.85f, segW = 12, segH = 10), 2)
        }
        // lampu gantung hangat di atas etalase & teras
        for (lx in listOf(-32.5f, -30f, -27.5f)) {
            detail(assets.cylinder(g, 0.016f, 0.62f, lx, 3.12f, 5.75f, Palette.BLACK, divisions = 6), 2)
            assets.sphere(g, 0.11f, lx, 2.76f, 5.75f, col(0xFFD9A0), emissive = true, segW = 12, segH = 10)
            detail(assets.cone(g, 0.20f, 0.16f, lx, 2.90f, 5.75f, greenDark, divisions = 14), 2)
        }
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.95f, Palette.BRICK, Palette.LEAF), -33.85f, 0.12f, 6.35f)
        absorb(g, AlatBengkelAsset.potTanaman(assets, 0.8f, col(0x2E5E8A), Palette.LEAF_LIGHT), -26.15f, 0.12f, 6.35f)
        addStatic(g, 0f, 0f, 0f)

        // collider bangunan: dinding, pilar, etalase, meja/bangku.
        // Lorong tengah teras (x -31,9..-28,1, z 5,9..8,2) sengaja
        // bebas supaya pemain bisa berdiri di depan etalase.
        addCollider(8.6f, 3.4f, 0.45f, -30f, 1.7f, 0.05f)
        addCollider(0.45f, 3.4f, 6.1f, -34.05f, 1.7f, 3.0f)
        addCollider(0.45f, 3.4f, 6.1f, -25.95f, 1.7f, 3.0f)
        addCollider(0.35f, 3.4f, 0.35f, -33.9f, 1.7f, 5.95f)
        addCollider(0.35f, 3.4f, 0.35f, -26.1f, 1.7f, 5.95f)
        addCollider(5.95f, 1.95f, 1.05f, -30f, 0.98f, 5.05f)
        addCollider(1.8f, 1.6f, 0.9f, -33.05f, 0.8f, 4.15f)
        addCollider(1.6f, 1.6f, 0.9f, -26.95f, 0.8f, 4.15f)
        addCollider(2.1f, 0.95f, 1.75f, -32.9f, 0.48f, 7.05f)
        addCollider(2.1f, 0.95f, 1.75f, -27.1f, 0.48f, 7.05f)

        // Mbak Sari di belakang etalase menghadap pelanggan (+Z)
        val vendor = WargaAsset.create(assets, WargaAsset.wartegLook())
        vendor.scaleFactor = 1.06f
        vendor.place(WARTEG_X, 0.42f, WARTEG_VENDOR_Z, 0f)
        wartegVendorGroup = vendor
        dynamicGroups.add(vendor)
        addCollider(0.7f, 1.75f, 0.7f, WARTEG_X, 0.95f, WARTEG_VENDOR_Z)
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
                // jangan tanam semak di dalam gudang sudut/sisi kota
                val inGudang = if (alongX) abs(bx) > 59f
                    else (bz in -58f..-45f) || (bz in -12f..0f) || (bz in 19f..32f)
                if (inGudang) continue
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
            // Papan kota "AETHER CITY": rasio 6,4x1,38 = 4,64:1 cocok
            // tekstur sign_gapura.png 1024x220 (diregenerasi koordinator),
            // tulisan tidak tertarik horizontal seperti papan lama 9,6 m.
            assets.box(g, 6.4f, 1.38f, 0.18f, gx - side * 0.42f, 5.15f, 14f,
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
            // x, z, yaw, lebar, tinggi (di luar bounds v9)
            listOf(-44f, -70f, 0f, 11f, 13f), listOf(-10f, -72f, 0f, 13f, 17f),
            listOf(24f, -70f, 0f, 10f, 11f), listOf(50f, -68f, 0f, 9f, 15f),
            listOf(-38f, 102f, 180f, 12f, 14f), listOf(4f, 104f, 180f, 14f, 18f),
            listOf(42f, 102f, 180f, 10f, 12f),
            listOf(-80f, -24f, 90f, 11f, 14f), listOf(-81f, 38f, 90f, 10f, 11f),
            listOf(80f, -26f, -90f, 12f, 16f), listOf(81f, 40f, -90f, 10f, 12f)
        )
        bgSpots.forEachIndexed { i, spot ->
            addStatic(
                BangunanAsset.gedungLatar(assets, spot[3], spot[4], 8f, bgColors[i % bgColors.size]),
                spot[0], 0f, spot[1], spot[2]
            )
        }
        for ((tx, tz) in listOf(
            -74f to -38f, -74f to 6f, 74f to -36f, 74f to 8f,
            -48f to 95f, 28f to 96f, -26f to -65f, 38f to -64f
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

        // Kompresor di pojok timur-belakang, bebas petak parkir 7.
        addStatic(AlatBengkelAsset.kompresor(assets), 10.55f, 0.10f, -8.15f, -18f)
        addCollider(2.2f, 1.8f, 1.5f, 10.55f, 0.95f, -8.15f,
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

        // ---- Peralatan bengkel baru v8 (statis, ikut ter-merge) ----
        // Area ban timur: tire changer pro + balancing + rak ban dinding
        addStatic(AlatBengkelAsset.tireChanger(assets), 10.8f, 0.10f, -1.4f, -90f)
        addCollider(1.1f, 2.0f, 1.1f, 10.8f, 1.05f, -1.4f)
        addStatic(AlatBengkelAsset.wheelBalancer(assets), 6.2f, 0.10f, -3.5f, -90f)
        addCollider(1.0f, 1.9f, 1.7f, 6.2f, 1.0f, -3.5f)
        addStatic(AlatBengkelAsset.rakBanDinding(assets), 0f, 0.10f, -9.15f, 0f)
        addCollider(2.4f, 2.1f, 0.7f, 0f, 1.1f, -9.15f)
        // Dinding barat: papan perkakas, gerinda, bor duduk, tangga
        addStatic(AlatBengkelAsset.papanPerkakasDinding(assets), -11.35f, 0.10f, -6.2f, 90f)
        addStatic(AlatBengkelAsset.gerindaDuduk(assets), -11.15f, 0.10f, -4.35f, 90f)
        addCollider(0.7f, 1.3f, 0.7f, -11.15f, 0.7f, -4.35f)
        addStatic(AlatBengkelAsset.borDuduk(assets), -11.15f, 0.10f, 0.9f, 90f)
        addCollider(0.7f, 1.9f, 0.7f, -11.15f, 1.0f, 0.9f)
        addStatic(AlatBengkelAsset.tanggaAluminium(assets), -10.9f, 0.10f, -8.7f, 25f)
        // Area fabrikasi & depan: mesin las, troli perkakas, charger aki
        addStatic(AlatBengkelAsset.mesinLas(assets), -7.5f, 0.10f, 4.0f, 15f)
        addCollider(1.3f, 1.2f, 1.2f, -7.5f, 0.65f, 4.0f)
        addStatic(AlatBengkelAsset.lemariPerkakasBeroda(assets), 7.0f, 0.10f, 4.5f, 180f)
        addCollider(0.95f, 1.05f, 0.6f, 7.0f, 0.55f, 4.5f)
        addStatic(AlatBengkelAsset.akiCharger(assets), 8.1f, 0.10f, 7.7f, 180f)
        addCollider(1.05f, 0.95f, 0.75f, 8.1f, 0.5f, 7.7f)
        // Dekat lift: jack stand, creeper, dongkrak transmisi, selang gantung
        addStatic(AlatBengkelAsset.jackStand(assets), -3.55f, 0.10f, 0.7f, 20f)
        addStatic(AlatBengkelAsset.creeper(assets), -3.35f, 0.10f, -3.6f, -12f)
        addStatic(AlatBengkelAsset.transmissionJack(assets), 4.35f, 0.10f, -5.9f, -25f)
        addCollider(0.85f, 1.9f, 0.95f, 4.35f, 1.0f, -5.9f)
        addStatic(AlatBengkelAsset.selangAnginGantung(assets), 5.7f, 0.10f, -8.55f, 0f)
        addCollider(0.5f, 2.3f, 0.5f, 5.7f, 1.2f, -8.55f)
        // Pompa oli drum di area drum barat
        addStatic(AlatBengkelAsset.pompaOliDrum(assets), -10.85f, 0.10f, 8.75f, 90f)
        addCollider(0.85f, 1.6f, 1.15f, -10.85f, 0.85f, 8.75f)

        // ---- Peralatan upgrade (muncul setelah terbeli) ----
        fun upgradeGroup(key: String, group: AssetGroup, x: Float, z: Float, yaw: Float) {
            group.place(x, 0.10f, z, yaw)
            group.scaleFactor = 0.001f
            group.update(0f, 0f, 0f)
            upgradeGroups[key] = group
            dynamicGroups.add(group)
        }
        upgradeGroup("kompresor_pro", AlatBengkelAsset.kompresorPro(assets), 8.55f, -9.05f, 0f)
        upgradeGroup("dongkrak_hidrolik", AlatBengkelAsset.dongkrakHidrolikBesar(assets), -4.55f, 2.1f, 155f)
        upgradeGroup("spray_poles", AlatBengkelAsset.sprayGunPoles(assets), -7.9f, 7.55f, 18f)
        upgradeGroup("scanner", AlatBengkelAsset.scannerObd(assets), 4.75f, 2.7f, -28f)

        // ---- Meja kasir + ruang tunggu pelanggan (v10) ----
        // Kasir di kanan depan menghadap ke barat (sisi pelanggan);
        // kursi tunggu sepanjang dinding depan kanan menghadap ke dalam.
        addStatic(
            AlatBengkelAsset.mejaKasir(assets),
            CustomerLayout.CASHIER_DESK.x, 0.10f, CustomerLayout.CASHIER_DESK.z, -90f
        )
        addCollider(
            0.95f, 1.25f, 2.2f,
            CustomerLayout.CASHIER_DESK.x, 0.65f, CustomerLayout.CASHIER_DESK.z,
            InteractableTarget("bengkel_kasir", "Kasir Bengkel", InteractableKind.WORKSHOP_CASHIER)
        )
        val cushionColors = listOf(
            col(0x1F6E74), col(0xE86A17), col(0x2E5E8A), col(0x7A4A21), col(0x3E7C4F)
        )
        CustomerLayout.CHAIRS.forEachIndexed { i, chair ->
            addStatic(
                AlatBengkelAsset.kursiTunggu(assets, cushionColors[i % cushionColors.size]),
                chair.x, 0.10f, chair.z, CustomerLayout.CHAIR_YAW
            )
            addCollider(0.62f, 0.95f, 0.62f, chair.x, 0.48f, chair.z)
        }
        // Meja tunggu di ujung barisan kursi (tidak memblokir jalan duduk)
        addStatic(AlatBengkelAsset.mejaTunggu(assets), 9.35f, 0.10f, 9.02f, 90f)
        addCollider(0.6f, 0.55f, 1.2f, 9.35f, 0.28f, 9.02f)
        // Karpet ruang tunggu + papan petunjuk di dinding depan
        val waitingDecor = AssetGroup()
        assets.box(waitingDecor, 6.4f, 0.03f, 1.9f, 6.1f, 0.115f, 8.75f, col(0x274B5E))
        assets.box(waitingDecor, 6.4f, 0.035f, 0.14f, 6.1f, 0.12f, 7.85f, Palette.ORANGE)
        assets.box(waitingDecor, 2.2f, 0.75f, 0.06f, 6.1f, 2.35f, 9.68f, Palette.WHITE,
            tex = "poster_servis.png", emissive = true, texFit = true)
        addStatic(waitingDecor, 0f, 0f, 0f)

        // Kerucut pengaman di halaman depan
        // (kerucut 4,2/8,6 dihapus: kini area ruang tunggu)
        for ((cx, cz) in listOf(-4.2f to 8.6f, -4.2f to 5.4f, 4.2f to 5.4f)) {
            addStatic(AlatBengkelAsset.coneLaluLintas(assets), cx, 0.06f, cz, cx * 9f)
        }

        // ---- Area parkir pelanggan di dalam bengkel (v13 revisi) ----
        // Garis petak kanan (5, 7) dan barat (1, 2) + papan petunjuk.
        // Kendaraan menunggu parkir di sini, bukan antre di luar.
        val parking = AssetGroup()
        fun petak(cx: Float, cz: Float, w: Float, d: Float) {
            val t = 0.11f
            assets.box(parking, w, 0.02f, t, cx, 0.125f, cz - d / 2f, Palette.WHITE)
            assets.box(parking, w, 0.02f, t, cx, 0.125f, cz + d / 2f, Palette.WHITE)
            assets.box(parking, t, 0.02f, d, cx - w / 2f, 0.125f, cz, Palette.YELLOW_LINE)
            assets.box(parking, t, 0.02f, d, cx + w / 2f, 0.125f, cz, Palette.YELLOW_LINE)
        }
        petak(7.8f, -0.6f, 2.5f, 5.0f)   // petak 5 kanan tengah
        petak(7.8f, -5.4f, 2.5f, 5.0f)   // petak 7 kanan belakang (luas)
        petak(-7.4f, 6.6f, 5.0f, 2.5f)   // petak 1 barat depan
        petak(-7.4f, 1.6f, 5.0f, 2.5f)   // petak 2 barat tengah
        addStatic(parking, 0f, 0f, 0f)
        val parkSign = textPanel(
            listOf("AREA PARKIR", "PELANGGAN"), 2.2f, 0.85f,
            col(0x1F5FA8), Palette.WHITE, accent = Palette.YELLOW_LINE, jitter = true
        )
        addStatic(parkSign, 11.62f, 2.55f, -3.0f, -90f)
    }

    // ------------------------------------------------------------------
    // Kendaraan: mobil servis, parkir, lalu lintas
    // ------------------------------------------------------------------

    private fun buildVehicles() {
        // v10: garasi awal KOSONG. Kendaraan pelanggan adalah aktor
        // dinamis (CustomerActorManager) yang datang dari jalan; di sini
        // hanya collider area servis untuk interaksi AKSI.
        addCollider(2.0f, 1.7f, 4.5f, 0f, 0.95f, -2.5f,
            InteractableTarget("service_bay", "Kendaraan Servis", InteractableKind.SERVICE_VEHICLE))

        // Beacon indikator status di atas mobil servis
        val beacon = AssetGroup()
        assets.box(beacon, 0.46f, 0.26f, 0.46f, 0f, 0f, 0f, col(0x40BFE8), emissive = true, unique = true)
        assets.box(beacon, 0.56f, 0.07f, 0.56f, 0f, -0.17f, 0f, Palette.STEEL_DARK)
        beacon.place(0f, 2.15f, -2.5f)
        beacon.scaleFactor = 0.001f // sembunyi sampai ada kendaraan di bay
        beacon.update(0f, 0f, 0f)
        statusBeacon = beacon
        dynamicGroups.add(beacon)

        // Mobil parkir
        // v10: tidak ada mobil parkir di dalam garasi (area antrean
        // pelanggan); yang tersisa parkir di luar bengkel.
        val parked = listOf(
            Triple(MobilType.PICKUP, col(0x2E7D4F), Triple(11.5f, 22.5f, 180f)),
            Triple(MobilType.SEDAN, col(0x22262B), Triple(15.5f, 53.6f, 90f)),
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

        // Lalu lintas mobil: rute loop waypoint (utama+utara,
        // utama+selatan, perumahan baru, pertokoan selatan)
        data class CarSpec(
            val type: MobilType, val color: Color, val route: TrafficRoute,
            val startDist: Float, val speed: Float, val crowd: Int
        )
        val carSpecs = listOf(
            CarSpec(MobilType.MPV, col(0xE8E8E8), routeUtamaUtara, 0f, 6.8f, 0),
            CarSpec(MobilType.HATCHBACK, col(0xF2C230), routeUtamaUtara, 115f, 7.6f, 0),
            CarSpec(MobilType.SEDAN, col(0x5B2C6F), routeUtamaUtara, 180f, 7.2f, 1),
            CarSpec(MobilType.PICKUP, col(0xB85C1E), routeUtamaSelatan, 30f, 6.6f, 0),
            CarSpec(MobilType.SEDAN, col(0x2E7FB8), routeUtamaSelatan, 165f, 7.8f, 1),
            CarSpec(MobilType.HATCHBACK, col(0xE86A9A), routePerumahanBaru, 60f, 7.0f, 2),
            CarSpec(MobilType.MPV, col(0x2E7D4F), routePertokoanSelatan, 125f, 6.9f, 1),
            CarSpec(MobilType.HATCHBACK, col(0x12808A), routeDistrikSelatan, 20f, 6.5f, 0)
        )
        val driverLooks = MotorAsset.riderPresets()
        for ((index, spec) in carSpecs.withIndex()) {
            // Sopir terlihat memegang setir (v14: dulu mobil kota
            // jalan sendiri tanpa sopir).
            val car = MobilAsset.create(
                assets, spec.type, spec.color,
                driver = driverLooks[index % driverLooks.size]
            )
            addTraffic(car.group, spec.route, spec.startDist, spec.speed,
                wheelRadius = 0.345f, length = 4.6f, crowdPriority = spec.crowd)
        }
    }


    // ------------------------------------------------------------------
    // Motor + pengendara: lalu lintas & parkir
    // ------------------------------------------------------------------

    private fun buildMotors() {
        val riders = MotorAsset.riderPresets()

        // Motor lalu lintas di tepi kiri lajur rute loop yang sama
        data class MotorSpec(
            val type: MotorType, val color: Color, val route: TrafficRoute,
            val startDist: Float, val speed: Float, val crowd: Int,
            val riderIndex: Int, val passenger: Boolean, val topBox: Boolean
        )
        val motorSpecs = listOf(
            MotorSpec(MotorType.MATIC, col(0xC0392B), routeUtamaUtara, 55f, 8.4f, 0, 0, false, true),
            MotorSpec(MotorType.BEBEK, col(0x1F5FA8), routeUtamaSelatan, 95f, 8.0f, 0, 1, false, false),
            MotorSpec(MotorType.MATIC, col(0x22262B), routeUtamaUtara, 205f, 8.8f, 1, 2, true, false),
            MotorSpec(MotorType.MATIC, col(0xE8E8E8), routePerumahanBaru, 155f, 8.2f, 2, 3, false, true),
            MotorSpec(MotorType.BEBEK, col(0x2E7D4F), routePertokoanSelatan, 40f, 8.6f, 1, 4, false, false),
            MotorSpec(MotorType.MATIC, col(0xE86A17), routeDistrikSelatan, 110f, 8.3f, 1, 5, false, true)
        )
        for (spec in motorSpecs) {
            val rider = riders[spec.riderIndex % riders.size]
            val passenger = if (spec.passenger) riders[(spec.riderIndex + 1) % riders.size] else null
            val motor = MotorAsset.create(assets, spec.type, spec.color, rider, passenger, spec.topBox)
            addTraffic(motor, spec.route, spec.startDist, spec.speed,
                wheelRadius = 0.30f, length = 2.0f, crowdPriority = spec.crowd,
                // Offset kiri kecil saja: garis lajur jalan sekunder
                // sudah 1,85 m dari pusat jalan selebar 5 m (tepi aspal
                // 2,5 m), jadi offset 1,25 m lama menaruh motor di atas
                // trotoar (pusat 3,10 m) menembus lampu/rambu/motor
                // parkir. 0,30 m menaruh tepi motor tepat di tepi aspal.
                lateralOffset = 0.30f)
        }

        // Motor parkir miring di standar samping (tanpa pengendara)
        val parked = listOf(
            Triple(MotorType.MATIC, col(0x5B2C6F), Triple(7.4f, 20.6f, -88f)),
            Triple(MotorType.MATIC, col(0xF2C230), Triple(-13.5f, 44.9f, 90f))
        )
        for ((index, spec) in parked.withIndex()) {
            val (type, color, pos) = spec
            val motor = MotorAsset.create(assets, type, color, rider = null, topBox = index % 2 == 0)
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
            speed: Float, startProgress: Float, scale: Float = 1f,
            crowdPriority: Int = 0
        ) {
            val group = WargaAsset.create(assets, looks[lookIndex % looks.size])
            group.crowdPriority = crowdPriority
            group.scaleFactor = scale
            group.place(from.x, from.y, from.z)
            dynamicGroups.add(group)
            wargaWalkers.add(WargaWalker(group, from, to, speed, startProgress))
        }

        // Trotoar depan bengkel & seberang toko bangunan. Jalur dibagi
        // dua segmen di luar badan bengkel (x +-12): jalur lurus lama
        // menembus dinding samping bengkel dan kendaraan parkir.
        // Berhenti di luar slot parkir halaman pelanggan (x +-13,8) supaya
        // tidak berjalan menembus kendaraan antrean yang sedang parkir.
        // v14: z 10,7 di utara MPV parkir (-19/8,9); jalur lama z 9,1
        // berjalan menembus mobil parkir itu.
        walker(0, Vector3(-30f, 0.14f, 10.7f), Vector3(-17.8f, 0.14f, 10.7f), 1.25f, 0.25f)
        // (segmen trotoar timur lama dihapus v13: kini jalur antrean
        // kendaraan pelanggan di luar bengkel)
        walker(3, Vector3(32f, 0.16f, 18.9f), Vector3(-32f, 0.16f, 18.9f), 1.1f, 0.55f, crowdPriority = 1)
        // Ibu belanja di teras toko bangunan
        walker(4, Vector3(-6f, 0.12f, 20.35f), Vector3(6f, 0.12f, 20.35f), 0.7f, 0.4f)
        // v13: tidak ada warga mondar-mandir di dalam bengkel lagi
        // (dulu mekanik walker di koridor servis sangat mengganggu);
        // ia kini jalan di trotoar seberang jalan.
        walker(5, Vector3(-20f, 0.16f, 18.9f), Vector3(20f, 0.16f, 18.9f), 1.0f, 0.15f, crowdPriority = 1)
        // Anak sekolah di trotoar seberang
        walker(6, Vector3(-17f, 0.16f, 18.9f), Vector3(-3f, 0.16f, 18.9f), 1.55f, 0.7f, crowdPriority = 1) // anak sudah berproporsi anak di WargaAsset v5
        // Bapak peci jalan ke arah SPBU
        walker(2, Vector3(13f, 0.16f, 18.9f), Vector3(26f, 0.16f, 18.9f), 0.95f, 0.3f, crowdPriority = 1) // trotoar seberang ke arah SPBU, bebas antrean kendaraan
        // Pemuda menyeberang zebra cross
        walker(1, Vector3(-8f, 0.10f, 18.6f), Vector3(-8f, 0.06f, 10.9f), 1.35f, 0.1f) // menyeberang di barat, bebas celah masuk kendaraan
        // Warga jalan di trotoar depan bengkel (bukan pelanggan: awal game
        // bengkel tutup dan belum ada pelanggan)
        // (walker trotoar dalam lama dihapus: kini area ruang tunggu v10)
        // Warga blok baru: trotoar jalan lingkungan utara & selatan,
        // jalan penghubung timur, dan depan ruko selatan
        walker(8, Vector3(-44f, 0.13f, -21.4f), Vector3(44f, 0.13f, -21.4f), 1.15f, 0.35f, crowdPriority = 2)
        walker(9, Vector3(40f, 0.13f, 37.7f), Vector3(-40f, 0.13f, 37.7f), 1.05f, 0.6f, crowdPriority = 2)
        walker(10, Vector3(41.25f, 0.13f, -20f), Vector3(41.25f, 0.13f, 30f), 1.2f, 0.45f, crowdPriority = 2)
        walker(11, Vector3(-41.65f, 0.13f, 28f), Vector3(-41.65f, 0.13f, -18f), 0.95f, 0.2f, crowdPriority = 2)
        // Warga distrik baru v9: perumahan baru, pertokoan selatan,
        // taman kota, kawasan gudang barat/timur
        walker(12, Vector3(-50f, 0.13f, -38.35f), Vector3(50f, 0.13f, -38.35f), 1.15f, 0.3f, crowdPriority = 1)
        walker(13, Vector3(50f, 0.13f, -44.7f), Vector3(-50f, 0.13f, -44.7f), 1.05f, 0.65f, crowdPriority = 2)
        walker(14, Vector3(-50f, 0.13f, 50.7f), Vector3(50f, 0.13f, 50.7f), 1.1f, 0.45f, crowdPriority = 1)
        walker(15, Vector3(-28f, 0.14f, 44.0f), Vector3(28f, 0.14f, 44.0f), 0.9f, 0.2f, crowdPriority = 1)
        walker(16, Vector3(-58.95f, 0.13f, -20f), Vector3(-58.95f, 0.13f, 30f), 1.2f, 0.5f, crowdPriority = 2)
        walker(17, Vector3(58.95f, 0.13f, 30f), Vector3(58.95f, 0.13f, -20f), 1.0f, 0.35f, crowdPriority = 2)
        // Warga distrik baru Kampung Aether Selatan 14.1.0: trotoar
        // jalan z=74, trotoar sambungan vertikal x=+-38, jalur taman.
        // Offset z/x menghindari tiang lampu distrik di trotoar yang sama.
        walker(18, Vector3(-48f, 0.13f, 70.55f), Vector3(48f, 0.13f, 70.55f), 1.15f, 0.3f, crowdPriority = 1)
        walker(25, Vector3(44f, 0.13f, 76.85f), Vector3(-44f, 0.13f, 76.85f), 1.4f, 0.55f, crowdPriority = 1)
        walker(22, Vector3(-14f, 0.13f, 71.15f), Vector3(2f, 0.13f, 71.15f), 0.85f, 0.4f, crowdPriority = 2)
        walker(23, Vector3(41.3f, 0.13f, 52f), Vector3(41.3f, 0.13f, 70f), 1.25f, 0.25f, crowdPriority = 2)
        walker(21, Vector3(-41.3f, 0.13f, 70f), Vector3(-41.3f, 0.13f, 52f), 1.0f, 0.6f, crowdPriority = 2)
        walker(24, Vector3(30f, 0.13f, 77.45f), Vector3(48f, 0.13f, 77.45f), 1.05f, 0.35f, crowdPriority = 2)
        walker(26, Vector3(-11f, 0.13f, 82.25f), Vector3(11f, 0.13f, 82.25f), 0.65f, 0.45f, crowdPriority = 1)
    }

    // ------------------------------------------------------------------
    // Update & render
    // ------------------------------------------------------------------

    /**
     * Interval update minimum (detik) untuk entitas sejauh [distSq] dari
     * kamera terakhir: dekat = tiap frame, menengah ~20 Hz, jauh ~5 Hz,
     * di luar jarak render ~4 Hz (cukup supaya dunia tetap hidup saat
     * pemain mendekat, tanpa membakar CPU untuk yang tak terlihat).
     * Delta diakumulasi, jadi kecepatan gerak tetap benar.
     */
    private fun updateIntervalFor(distSq: Float): Float = when {
        !hasCameraPos -> 0f
        distSq <= 26f * 26f -> 0f
        distSq <= maxRenderDistanceSq -> 0.05f
        else -> 0.25f
    }

    /**
     * @param orderedOrders order terdepan dulu (aktif + antrean) untuk
     * aktor pelanggan v10; kosong = garasi kosong (preview/menu).
     */
    fun updateVisualState(
        delta: Float, hourOfDay: Float, beaconColor: Color, readyForPickup: Boolean,
        orderedOrders: List<CustomerOrder> = emptyList(),
        activeOrder: CustomerOrder? = null,
        advanceCustomers: Boolean = true,
        playerPosition: Vector3? = null
    ) {
        val clamped = delta.coerceIn(0f, 0.05f)
        elapsed += clamped
        // Aktor pelanggan: datang, kasir, duduk, servis, bayar, pergi.
        // Kendaraan pelanggan berhenti untuk pemain & lalu lintas kota
        // di depannya (v14, tidak menembus orang/kendaraan).
        customerActors.obstaclePerson = playerPosition
        customerActors.obstacleVehicles.clear()
        for (vehicle in trafficVehicles) {
            if (vehicle.group.crowdPriority <= crowdDensity) {
                customerActors.obstacleVehicles.add(
                    vehicle.group.position to vehicle.yawDeg
                )
            }
        }
        customerActors.update(if (advanceCustomers) clamped else 0f, orderedOrders, activeOrder)

        // Pencahayaan siang/malam. Mode hemat (lightingQuality 0): ambient
        // dinaikkan menggantikan kontribusi directional yang dihapus dari
        // environment, supaya siang tetap terang walau tanpa matahari.
        val daylightFactor = when {
            hourOfDay in 7f..17f -> 1.0f
            hourOfDay in 5f..7f -> (hourOfDay - 5f) / 2f
            hourOfDay in 17f..19.5f -> 1.0f - ((hourOfDay - 17f) / 2.5f)
            else -> 0.18f
        }.coerceIn(0.18f, 1.0f)
        if (lightingQuality == 0) {
            ambientAttr.color.set(
                0.30f + 0.52f * daylightFactor,
                0.31f + 0.50f * daylightFactor,
                0.36f + 0.44f * daylightFactor,
                1f
            )
        } else {
            ambientAttr.color.set(
                0.16f + 0.28f * daylightFactor,
                0.17f + 0.27f * daylightFactor,
                0.22f + 0.26f * daylightFactor,
                1f
            )
            sunLight.color.set(0.92f * daylightFactor, 0.84f * daylightFactor, 0.72f * daylightFactor, 1f)
        }

        // Lampu kendaraan/jalan/fasad menyala malam hari; material
        // hanya diubah saat status malam berganti (cache boolean).
        val night = daylightFactor < 0.55f
        if (night != nightLightsOn) applyLightState(night)

        // Beacon status servis. Material hanya diubah bila warnanya
        // berubah (dulu ColorAttribute baru dialokasikan tiap frame) dan
        // posisi pulse di-throttle saat tidak menunggu diambil.
        beaconPulseTimer += clamped * (if (readyForPickup) 7.0f else 2.5f)
        beaconPendingDelta += clamped
        if (readyForPickup || beaconPendingDelta >= 0.1f) {
            beaconPendingDelta = 0f
            val pulseOffset = if (readyForPickup) abs(sin(beaconPulseTimer)) * 0.25f else 0f
            val frontAtBay = orderedOrders.firstOrNull()?.let {
                customerActors.vehiclePosition(it.id)?.let { pos ->
                    abs(pos.x) < 0.6f && abs(pos.z + 2.5f) < 0.6f
                } ?: false
            } ?: false
            statusBeacon?.let { beacon ->
                beacon.scaleFactor = if (frontAtBay) 1f else 0.001f
                beacon.place(0f, 2.15f + pulseOffset, -2.5f)
            }
        }
        if (beaconColor.r != beaconColorR || beaconColor.g != beaconColorG || beaconColor.b != beaconColorB) {
            beaconColorR = beaconColor.r; beaconColorG = beaconColor.g; beaconColorB = beaconColor.b
            statusBeacon?.parts?.firstOrNull()?.instance?.materials?.firstOrNull()
                ?.set(ColorAttribute.createDiffuse(beaconColor))
        }

        // Kasir & Paman bergoyang halus (idle). Di-throttle bila kamera
        // jauh (mereka di bengkel/toko; dari jauh tak terlihat detailnya).
        idlePendingDelta += clamped
        val idleDistSq = if (hasCameraPos) lastCameraPos.dst2(0f, 1f, 5f) else 0f
        if (idleDistSq <= 30f * 30f || idlePendingDelta >= 0.2f) {
            idlePendingDelta = 0f
            kasirGroup?.update(elapsed * 0.55f, 0.10f, 0f)
            pamanGroup?.update(elapsed * 0.45f, 0.08f, 0f)
            wartegVendorGroup?.update(elapsed * 0.5f, 0.07f, 0f)
        }

        // NPC quest idle sway + marker "!" bob/putar, ter-throttle
        // berdasarkan jarak NPC quest terdekat dari kamera.
        questIdlePendingDelta += clamped
        val questNear = !hasCameraPos || questNpcGroups.values.any {
            lastCameraPos.dst2(it.position) <= 30f * 30f
        }
        if (questNear || questIdlePendingDelta >= 0.2f) {
            questIdlePendingDelta = 0f
            for ((index, group) in questNpcGroups.values.withIndex()) {
                group.update(elapsed * (0.42f + index * 0.07f), 0.07f, 0f)
            }
            val markerTarget = activeQuestMarkerId?.let { questNpcGroups[it] ?: if (it == "quest_npc_paman") pamanGroup else null }
            if (markerTarget != null) {
                questMarkerGroup?.let { marker ->
                    marker.position.set(
                        markerTarget.position.x,
                        markerTarget.position.y + 2.35f + abs(sin(elapsed * 2.6f)) * 0.14f,
                        markerTarget.position.z
                    )
                    marker.yawDeg = (elapsed * 70f) % 360f
                    marker.update(0f, 0f, 0f)
                }
            }
        }

        // Warga berjalan bolak-balik di jalurnya. Warga di atas batas
        // kepadatan tidak diupdate sama sekali; warga jauh diupdate
        // lebih jarang dengan delta terakumulasi (tanpa alokasi Vector3).
        for (walker in wargaWalkers) {
            if (walker.group.crowdPriority > crowdDensity) continue
            walker.pendingDelta += clamped
            val interval = updateIntervalFor(
                if (hasCameraPos) lastCameraPos.dst2(walker.group.position) else 0f
            )
            if (walker.pendingDelta < interval) continue
            val dt = walker.pendingDelta.coerceAtMost(0.3f)
            walker.pendingDelta = 0f
            walker.progress += dt * walker.speed / walker.length
            val cycle = walker.progress % 2f
            val t = if (cycle <= 1f) cycle else 2f - cycle
            tmpWalkerPos.set(walker.from).lerp(walker.to, t)
            walker.group.position.set(tmpWalkerPos)
            // Berputar halus di titik balik (v14: dulu flip 180 instan).
            val targetYaw = if (cycle <= 1f) walker.yawForward else walker.yawBackward
            var yawDiff = (targetYaw - walker.currentYaw) % 360f
            if (yawDiff > 180f) yawDiff -= 360f
            if (yawDiff < -180f) yawDiff += 360f
            walker.currentYaw += yawDiff.coerceIn(-220f * dt, 220f * dt)
            walker.group.yawDeg = walker.currentYaw
            val swing = (walker.speed / 1.25f).coerceIn(0.06f, 1f)
            walker.group.update(elapsed * (0.75f + walker.speed * 0.35f), swing, 0f)
        }

        // Kendaraan lalu lintas rute loop waypoint + putaran roda.
        // Jaga jarak dengan kendaraan se-rute di depan, melambat di
        // belokan persimpangan, dan berhenti sebelum zebra cross
        // jalan utama kalau ada warga yang sedang menyeberang.
        // Kendaraan di atas batas kepadatan tidak diupdate dan tidak
        // dianggap penghalang; kendaraan jauh di-throttle seperti warga.
        val crossingWarga = wargaWalkers.getOrNull(6)?.group?.position
        val customerVehicleStates = customerActors.vehicleStates()
        for (vehicle in trafficVehicles) {
            if (vehicle.group.crowdPriority > crowdDensity) continue
            vehicle.pendingDelta += clamped
            val interval = updateIntervalFor(
                if (hasCameraPos) lastCameraPos.dst2(vehicle.group.position) else 0f
            )
            if (vehicle.pendingDelta < interval) continue
            val dt = vehicle.pendingDelta.coerceAtMost(0.3f)
            vehicle.pendingDelta = 0f
            var targetSpeed = vehicle.baseSpeed
            // jaga jarak se-rute (jarak melingkar sepanjang rute)
            for (other in trafficVehicles) {
                if (other === vehicle || other.route !== vehicle.route) continue
                if (other.group.crowdPriority > crowdDensity) continue
                var gap = (other.dist - vehicle.dist) % vehicle.route.totalLength
                if (gap < 0f) gap += vehicle.route.totalLength
                val safeGap = (vehicle.length + other.length) * 0.5f + 6.5f
                if (gap in 0.1f..safeGap) {
                    targetSpeed = minOf(
                        targetSpeed,
                        other.speed * (gap / safeGap).coerceIn(0.12f, 1f)
                    )
                }
            }
            // melambat menjelang belokan persimpangan
            val cornerDist = vehicle.route.distToCorner(vehicle.dist)
            if (cornerDist < 7f) {
                val turnSpeed = if (vehicle.length > 3f) 3.4f else 4.2f
                targetSpeed = minOf(targetSpeed, turnSpeed + cornerDist * 0.55f)
            }
            // berhenti zebra cross jalan utama (rute utama-utara timur
            // z 12,15 dan rute utama-selatan barat z 15,85)
            val pos = vehicle.group.position
            if (crossingWarga != null && crossingWarga.z in 10.4f..17.6f &&
                abs(crossingWarga.z - pos.z) < 1.6f
            ) {
                val headingEast = abs(pos.z - 12.15f) < 0.7f && vehicle.yawDeg in 45f..135f
                val headingWest = abs(pos.z - 15.85f) < 0.7f && vehicle.yawDeg in -135f..-45f
                // Zebra di x -8 (v14: rumus lama terbalik, kendaraan
                // melambat setelah menyeberang / jauh sebelum zebra
                // lalu menembus warga yang menyeberang).
                val distToZebra = when {
                    headingEast -> -9.6f - pos.x
                    headingWest -> pos.x + 6.4f
                    else -> -1f
                }
                if (distToZebra in 0f..8f) {
                    targetSpeed = minOf(
                        targetSpeed,
                        vehicle.baseSpeed * (distToZebra / 8f).coerceIn(0f, 1f)
                    )
                }
            }
            // Mengalah ke kendaraan pelanggan yang masuk/keluar bengkel
            // di lajur yang sama (v14: dulu lalu lintas menembusnya).
            if (pos.z > 10.5f) {
                val yawRadF = Math.toRadians(vehicle.yawDeg.toDouble())
                val fx = sin(yawRadF).toFloat()
                val fz = cos(yawRadF).toFloat()
                for ((custPos, _) in customerVehicleStates) {
                    if (custPos.z <= 10.5f) continue
                    val dx = custPos.x - pos.x
                    val dz = custPos.z - pos.z
                    val forward = dx * fx + dz * fz
                    val lateral = abs(dx * fz - dz * fx)
                    if (forward in 2.5f..10f && lateral < 1.7f) {
                        targetSpeed = minOf(
                            targetSpeed,
                            vehicle.baseSpeed *
                                ((forward - 2.5f) / 7.5f).coerceIn(0f, 1f)
                        )
                    }
                }
            }
            // akselerasi/rem halus, maju sepanjang rute (wrap = loop)
            vehicle.speed += (targetSpeed - vehicle.speed).coerceIn(-9f * dt, 3.5f * dt)
            vehicle.dist = (vehicle.dist + vehicle.speed * dt) % vehicle.route.totalLength
            vehicle.wheelSpinDeg = (vehicle.wheelSpinDeg +
                vehicle.speed * dt / vehicle.wheelRadius * 57.2958f) % 360f
            val targetYaw = vehicle.route.posAt(vehicle.dist, vehicle.tmpPos)
            // yaw interpolasi halus mengikuti belokan
            var yawDiff = (targetYaw - vehicle.yawDeg) % 360f
            if (yawDiff > 180f) yawDiff -= 360f
            if (yawDiff < -180f) yawDiff += 360f
            vehicle.yawDeg += yawDiff * (dt * 3.2f).coerceAtMost(1f)
            // offset lateral motor ke tepi kiri lajur
            val yawRad = Math.toRadians(targetYaw.toDouble())
            val lateralX = cos(yawRad).toFloat() * vehicle.lateralOffset
            val lateralZ = -sin(yawRad).toFloat() * vehicle.lateralOffset
            vehicle.group.position.set(
                vehicle.tmpPos.x + lateralX, 0.10f, vehicle.tmpPos.z + lateralZ
            )
            vehicle.group.yawDeg = vehicle.yawDeg
            vehicle.group.update(elapsed, 0f, vehicle.wheelSpinDeg)
            vehicle.collider?.let { body ->
                physicsWorld.moveBody(
                    body, vehicle.group.position.x, 0.95f,
                    vehicle.group.position.z, vehicle.yawDeg
                )
            }
        }
    }

    /** Warna kendaraan pelanggan kini dari order-nya sendiri (v10). */
    fun setVehicleColor(color: Color) { /* tidak dipakai lagi */ }

    /** Bubble ucapan pelanggan (kasir/duduk), untuk HUD GameScreen. */
    fun customerBubble(order: CustomerOrder): String? = customerActors.bubbleText(order)

    /** Posisi orang pelanggan (untuk proyeksi bubble ke layar). */
    fun customerPersonPosition(orderId: Int): Vector3? =
        customerActors.actorPosition(orderId)

    val customerActorCount: Int get() = customerActors.actorCount

    /** Id pelanggan yang kendaraannya selesai keluar bengkel (v13). */
    fun consumeExitedCustomerIds(): List<Int> = customerActors.consumeExitedIds()

    fun customerVehicleYaw(orderId: Int): Float? = customerActors.vehicleYaw(orderId)
    fun customerPersonPoseRide(orderId: Int): Float =
        customerActors.personPoseRide(orderId)

    fun customerVehiclePosition(orderId: Int): Vector3? =
        customerActors.vehiclePosition(orderId)

    fun render(modelBatch: ModelBatch, camera: Camera) {
        lastRenderStaticCalls = 0
        lastRenderDynamicCalls = 0
        val camPos = camera.position
        lastCameraPos.set(camPos)
        hasCameraPos = true
        val maxRenderDist = sqrt(maxRenderDistanceSq)
        val detailDist = sqrt(detailDistanceSq)
        // Statis hasil gabungan per material+sel (+ part besar individual):
        // culling jarak memakai titik terdekat bola pembungkus (pusat -
        // radius), frustum per bucket, dan part detail/mikro dilewati di
        // atas jarak detail (ukuran sudut kecil = tak terlihat dari jauh).
        for (item in cullables) {
            val reach = maxRenderDist + item.radius
            val distSq = camPos.dst2(item.center)
            if (distSq > reach * reach) continue
            if (item.detailLevel == 1) {
                val detailReach = detailDist + item.radius
                if (distSq > detailReach * detailReach) continue
            } else if (item.detailLevel == 2) {
                val detailReach = detailDist * 0.55f + item.radius
                if (distSq > detailReach * detailReach) continue
            }
            if (camera.frustum.sphereInFrustum(item.center, item.radius)) {
                modelBatch.render(item.instance, environment)
                lastRenderStaticCalls++
            }
        }
        // Aset bergerak (warga, lalu lintas, beacon): lewati yang di atas
        // batas kepadatan, culling jarak + frustum, lalu LOD detail per
        // part di dalam grup (AssetGroup.render).
        for (group in dynamicGroups) {
            if (group.crowdPriority > crowdDensity) continue
            val reach = maxRenderDist + group.boundingRadius
            if (camPos.dst2(group.position) <= reach * reach &&
                camera.frustum.sphereInFrustum(group.position, group.boundingRadius)
            ) {
                group.render(modelBatch, environment, camPos, detailDistanceSq, npcDetailLevel)
                val distSq = camPos.dst2(group.position)
                val d1 = detailDistanceSq * when (npcDetailLevel) { 0 -> 0.36f; 2 -> 6.25f; else -> 1f }
                val d2 = detailDistanceSq * when (npcDetailLevel) { 0 -> 0.12f; 2 -> 2.25f; else -> 0.30f }
                for (part in group.parts) {
                    if (part.detailLevel == 2 && distSq > d2) continue
                    if (part.detailLevel == 1 && distSq > d1) continue
                    lastRenderDynamicCalls++
                }
            }
        }
    }

    companion object {
        /** Nama pedagang Warteg Sari Rasa untuk dialog/menu parent. */
        const val WARTEG_VENDOR_NAME: String = "Mbak Sari"
        /** Nama warteg di spanduk fasad. */
        const val WARTEG_NAME: String = "Warteg Sari Rasa"
        const val WARTEG_X: Float = -30f
        const val WARTEG_Z: Float = 3f
        /** Z pedagang di belakang etalase (etalase di z=5,05). */
        const val WARTEG_VENDOR_Z: Float = 4.5f
        /** Nama distrik baru 14.1.0 di selatan pertokoan z=48. */
        const val DISTRIK_SELATAN_NAME: String = "Kampung Aether Selatan"
    }

    override fun dispose() {
        signTextures.forEach { it.dispose() }
        signTextures.clear()
        nameSignTexture = null
        mergedModels.forEach { it.dispose() }
        mergedModels.clear()
        assets.dispose()
        cullables.clear()
        pendingStatic.clear()
        dynamicGroups.clear()
        wargaWalkers.clear()
        trafficVehicles.clear()
        dynamicLightParts.clear()
        questNpcGroups.clear()
    }
}
