package com.bengkel.life.world

import com.badlogic.gdx.graphics.Camera
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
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
import com.badlogic.gdx.math.Matrix4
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
import com.bengkel.life.world.assets.AssetPart
import com.bengkel.life.world.assets.WargaAsset
import com.bengkel.life.world.assets.col
import kotlin.math.abs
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
    /** Delta terakumulasi saat update di-throttle karena jauh dari kamera. */
    var pendingDelta: Float = 0f
}

private class TrafficVehicle(
    val group: AssetGroup,
    var x: Float,
    val z: Float,
    val direction: Float, // +1 ke timur, -1 ke barat
    val baseSpeed: Float,
    val wheelRadius: Float,
    var speed: Float = baseSpeed,
    var wheelSpinDeg: Float = 0f
) {
    /** Delta terakumulasi saat update di-throttle karena jauh dari kamera. */
    var pendingDelta: Float = 0f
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

    private lateinit var serviceCar: MobilResult
    private var statusBeacon: AssetGroup? = null
    private var kasirGroup: AssetGroup? = null
    private var pamanGroup: AssetGroup? = null
    private var signGroup: AssetGroup? = null
    // Peralatan upgrade: grup dinamis yang disembunyikan (skala ~0)
    // sampai upgrade-nya terbeli, lalu muncul di bengkel.
    private val upgradeGroups = mutableMapOf<String, AssetGroup>()
    private var upgradeVisualState: List<Boolean>? = null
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
        buildEnvironment()
        buildBoundary()
        buildWorkshopInterior()
        buildVehicles()
        buildMotors()
        buildWarga()
        buildKasirDanPapan()
        // Terakhir: gabungkan ribuan part statis menjadi ratusan mesh
        // per material+sel spasial (draw call turun drastis, lihat
        // finalizeStaticMerge).
        finalizeStaticMerge()
    }

    /** Kasir di dalam toko, Paman Darma di halaman bengkel, papan BUKA/TUTUP. */
    private fun buildKasirDanPapan() {
        // Paman Darma menunggu di halaman depan bengkel (dialog pembuka).
        // Berdiri menghadap titik spawn pemain; collider-nya target interaksi.
        val paman = WargaAsset.create(assets, WargaAsset.pamanLook())
        paman.place(1.7f, 0.06f, 4.9f, 18f)
        pamanGroup = paman
        dynamicGroups.add(paman)
        addCollider(0.75f, 1.85f, 0.75f, 1.7f, 0.95f, 4.9f,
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
     * per (material, sel spasial 16x16 m, tingkat detail). Hasilnya satu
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
        val cellSize = 16f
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
    // Lingkungan: tanah, jalan, bangunan
    // ------------------------------------------------------------------

    private fun buildEnvironment() {
        val ground = AssetGroup()
        // tanah rumput (kota diperbesar: batas x -52..52, z -40..48)
        assets.box(ground, 150f, 0.5f, 150f, 0f, -0.26f, 4f, Palette.GRASS)
        // halaman depan bengkel (paving)
        assets.box(ground, 30f, 0.08f, 5.5f, 0f, 0.02f, 7.25f, Palette.CONCRETE, tex = "floor_concrete.png")
        // jalan raya
        assets.box(ground, 150f, 0.10f, 8f, 0f, 0.05f, 14f, Palette.ASPHALT)
        // trotoar seberang (depan toko bangunan)
        assets.box(ground, 150f, 0.16f, 1.9f, 0f, 0.08f, 18.95f, Palette.CURB)
        assets.box(ground, 150f, 0.16f, 0.35f, 0f, 0.08f, 10.15f, Palette.CURB)
        assets.box(ground, 150f, 0.14f, 1.6f, 0f, 0.07f, 9.1f, Palette.CURB)
        // marka tengah putus-putus
        var mx = -72f
        while (mx <= 72f) {
            if (abs(mx - 8f) > 3.2f) { // kosongkan area zebra cross
                assets.box(ground, 2.2f, 0.02f, 0.18f, mx, 0.11f, 14f, Palette.YELLOW_LINE)
            }
            mx += 4.4f
        }
        // area parkir paving: samping toko bangunan & depan toko suku cadang
        assets.box(ground, 6f, 0.08f, 8f, 11.5f, 0.02f, 22.5f, Palette.CONCRETE, tex = "floor_concrete.png")
        assets.box(ground, 12f, 0.08f, 2.6f, -19f, 0.02f, 8.9f, Palette.CONCRETE, tex = "floor_concrete.png")
        // garis tepi jalan
        assets.box(ground, 150f, 0.02f, 0.16f, 0f, 0.11f, 10.55f, Palette.WHITE)
        assets.box(ground, 150f, 0.02f, 0.16f, 0f, 0.11f, 17.45f, Palette.WHITE)
        // jalan lingkungan utara (z=-25) & selatan (z=35) + trotoarnya
        for (jz in listOf(-25f, 35f)) {
            assets.box(ground, 104f, 0.09f, 5f, 0f, 0.045f, jz, Palette.ASPHALT)
            assets.box(ground, 104f, 0.13f, 1.3f, 0f, 0.065f, jz - 3.15f, Palette.CURB)
            assets.box(ground, 104f, 0.13f, 1.3f, 0f, 0.065f, jz + 3.15f, Palette.CURB)
            var lx = -50f
            while (lx <= 50f) {
                assets.box(ground, 1.8f, 0.02f, 0.15f, lx, 0.10f, jz, Palette.WHITE)
                lx += 4.4f
            }
        }
        // jalan penghubung vertikal barat (x=-38) & timur (x=38)
        for (jx in listOf(-38f, 38f)) {
            assets.box(ground, 6f, 0.10f, 60f, jx, 0.045f, 5f, Palette.ASPHALT)
            assets.box(ground, 1.3f, 0.13f, 60f, jx - 3.65f, 0.065f, 5f, Palette.CURB)
            assets.box(ground, 1.3f, 0.13f, 60f, jx + 3.65f, 0.065f, 5f, Palette.CURB)
        }
        // zebra cross
        for (i in 0 until 6) {
            assets.box(ground, 2.6f, 0.02f, 0.62f, 8f, 0.11f, 10.9f + i * 1.28f, Palette.WHITE)
        }
        addStatic(ground, 0f, 0f, 0f)
        addCollider(150f, 0.5f, 150f, 0f, -0.26f, 4f)

        // Bengkel utama
        addStatic(BangunanAsset.bengkelUtama(assets), 0f, 0f, 0f)
        addCollider(24f, 4.6f, 0.6f, 0f, 2.3f, -10f)
        addCollider(0.6f, 4.6f, 20f, -12f, 2.3f, 0f)
        addCollider(0.6f, 4.6f, 20f, 12f, 2.3f, 0f)
        addCollider(5.2f, 3.2f, 0.5f, -8.7f, 1.6f, 10f) // rolling door kiri
        addCollider(5.2f, 3.2f, 0.5f, 8.7f, 1.6f, 10f)  // rolling door kanan

        // Toko bangunan di seberang jalan (menghadap bengkel).
        // Interior bisa dimasuki: collider mengikuti dinding, pintu di
        // dunia x -1,9..0 pada dinding depan z=23,45.
        addStatic(BangunanAsset.tokoBangunan(assets), 0f, 0f, 27f, 180f)
        addCollider(15f, 4.8f, 0.5f, 0f, 2.4f, 30.55f)          // dinding belakang
        addCollider(0.5f, 4.8f, 7.5f, -7.3f, 2.4f, 27f)        // dinding samping
        addCollider(0.5f, 4.8f, 7.5f, 7.3f, 2.4f, 27f)
        addCollider(7.5f, 4.8f, 0.5f, 3.75f, 2.4f, 23.45f)     // depan kiri pintu
        addCollider(5.6f, 4.8f, 0.5f, -4.7f, 2.4f, 23.45f)     // depan kanan pintu
        // rak interior & gondola & dus
        for (rx in listOf(4.6f, 1.4f, -1.8f, -5.0f)) {
            addCollider(2.9f, 2.5f, 0.65f, rx, 1.25f, 30.05f)
        }
        addCollider(0.65f, 2.5f, 2.9f, 6.85f, 1.25f, 27.6f)
        addCollider(0.65f, 2.5f, 2.9f, -6.85f, 1.25f, 27.6f)
        addCollider(2.9f, 2.5f, 0.65f, -3.6f, 1.25f, 26.4f)    // gondola tengah
        addCollider(1.8f, 1.3f, 0.9f, 5.45f, 0.65f, 24.4f)     // tumpukan dus
        // meja kasir = target interaksi toko
        addCollider(2.7f, 1.25f, 0.95f, 3.4f, 0.65f, 25.45f,
            InteractableTarget("toko_kasir", "Kasir Toko Bangunan", InteractableKind.SHOP_CASHIER))
        // collider teras mengikuti posisi visual (toko diputar 180 derajat,
        // jadi x lokal terbalik di dunia) dan tidak menutup jalur pintu
        addCollider(3.4f, 1.1f, 1.4f, 5.2f, 0.55f, 21.4f) // palet bata
        addCollider(2.8f, 0.9f, 1.2f, 1.35f, 0.45f, 21.25f) // karung semen
        addCollider(2.4f, 1.3f, 1.2f, -4.35f, 0.65f, 21.25f) // rak pipa
        addCollider(2.4f, 0.6f, 0.55f, -3.85f, 0.3f, 24.1f) // kaleng cat di dalam toko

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

        // ---- Blok kota baru: perumahan utara, ruko selatan, sisi barat/timur ----
        // Rumah-rumah di utara jalan lingkungan (menghadap selatan/jalan z=-25)
        for ((hx, hyaw) in listOf(-46f to 0f, -28f to 0f, 28f to 0f, 46f to 0f)) {
            addStatic(BangunanAsset.rumah(assets), hx, 0f, -33f, hyaw)
            addCollider(9.5f, 3.6f, 9.2f, hx, 1.8f, -32.4f)
        }
        // Ruko di selatan jalan lingkungan (menghadap utara/jalan z=35)
        val rukoSelatan = listOf(
            Triple(-44f, col(0xE8DCC8), col(0xC0392B)), Triple(-24f, col(0xD6E4EC), col(0x1F5FA8)),
            Triple(24f, col(0xF2E3C9), col(0x1E7A46)), Triple(44f, col(0xEAD6E8), col(0x7A3B8F))
        )
        for ((rx, wall, awn) in rukoSelatan) {
            addStatic(BangunanAsset.ruko(assets, wall, awn), rx, 0f, 42.5f, 180f)
            addCollider(9f, 6.4f, 7f, rx, 3.2f, 42.5f)
        }
        // Ruko di sisi barat & timur jalan utama (menghadap jalan)
        addStatic(BangunanAsset.ruko(assets, col(0xE4EBD8), col(0xE86A17)), -46f, 0f, -12f, 90f)
        addCollider(7f, 6.4f, 9f, -46f, 3.2f, -12f)
        addStatic(BangunanAsset.ruko(assets, col(0xDDE3EA), col(0x14532D)), 46f, 0f, -12f, -90f)
        addCollider(7f, 6.4f, 9f, 46f, 3.2f, -12f)
        addStatic(BangunanAsset.rumah(assets), -46f, 0f, 27f, 90f)
        addCollider(8f, 3.6f, 9.5f, -46f, 1.8f, 27f)
        addStatic(BangunanAsset.rumah(assets), 46f, 0f, 27f, -90f)
        addCollider(8f, 3.6f, 9.5f, 46f, 1.8f, 27f)
        // Warung/ruko kecil di utara jalan utama, timur & barat jauh
        addStatic(BangunanAsset.ruko(assets, col(0xF2E8CF), col(0xB85C1E)), -44f, 0f, 4f, 0f)
        addCollider(9f, 6.4f, 7f, -44f, 3.2f, 4f)
        addStatic(BangunanAsset.ruko(assets, col(0xE8DCC8), col(0x2E6DA4)), 44f, 0f, 4f, 0f)
        addCollider(9f, 6.4f, 7f, 44f, 3.2f, 4f)

        // Pohon, lampu jalan, semak
        // Semua pohon di trotoar/rumput, TIDAK ada yang di aspal (jalan z 10..18)
        val treeSpots = listOf(
            Triple(-15f, 8.9f, 1.05f), Triple(15f, 8.9f, 0.95f),
            Triple(-11f, 19.55f, 1.1f), Triple(11.5f, 19.55f, 1.0f),
            Triple(-26f, 8.6f, 1.2f), Triple(27f, 8.6f, 1.15f),
            Triple(-14f, -13f, 1.0f), Triple(14.5f, -12.5f, 1.05f),
            Triple(-30f, -2f, 1.1f), Triple(30f, -4f, 1.05f),
            Triple(-29f, 25f, 1.15f), Triple(29f, 25f, 1.0f),
            Triple(-36f, 8.9f, 1.05f), Triple(36f, 8.9f, 1.1f),
            Triple(-36f, 19.55f, 1.0f), Triple(36f, 19.55f, 1.15f),
            Triple(-48f, 19.55f, 1.05f), Triple(48f, 8.9f, 1.0f),
            Triple(-20f, -21.8f, 1.1f), Triple(20f, -21.8f, 1.0f),
            Triple(-14f, 31.8f, 1.05f), Triple(14f, 31.8f, 1.1f),
            Triple(-34f, -33f, 1.15f), Triple(34f, 42f, 1.05f)
        )
        for ((tx, tz, ts) in treeSpots) {
            addStatic(BangunanAsset.pohon(assets, ts), tx, 0f, tz, tx * 7f)
            addCollider(0.45f, 2.2f, 0.45f, tx, 1.1f, tz)
        }
        for ((lx, lz, lyaw) in listOf(
            Triple(-9f, 9.55f, 0f), Triple(13f, 9.55f, 0f),
            Triple(-13f, 18.45f, 180f), Triple(12.5f, 18.45f, 180f),
            Triple(-30f, 9.55f, 0f), Triple(30f, 9.55f, 0f),
            Triple(-44f, 18.45f, 180f), Triple(44f, 18.45f, 180f),
            Triple(-24f, -21.9f, 180f), Triple(24f, -21.9f, 180f),
            Triple(-30f, 31.9f, 0f), Triple(30f, 31.9f, 0f)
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
        assets.sphere(sky, 34f, -52f, -8f, -72f, Palette.GRASS_DARK, sy = 0.34f)
        assets.sphere(sky, 38f, 48f, -9f, -76f, col(0x46683C), sy = 0.32f)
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
            listOf(-34f, -50f, 0f, 11f, 13f), listOf(-8f, -52f, 0f, 13f, 17f),
            listOf(18f, -50f, 0f, 10f, 11f), listOf(40f, -48f, 0f, 9f, 15f),
            listOf(-30f, 58f, 180f, 12f, 14f), listOf(2f, 60f, 180f, 14f, 18f),
            listOf(34f, 58f, 180f, 10f, 12f),
            listOf(-62f, -16f, 90f, 11f, 14f), listOf(-63f, 30f, 90f, 10f, 11f),
            listOf(62f, -18f, -90f, 12f, 16f), listOf(63f, 32f, -90f, 10f, 12f)
        )
        bgSpots.forEachIndexed { i, spot ->
            addStatic(
                BangunanAsset.gedungLatar(assets, spot[3], spot[4], 8f, bgColors[i % bgColors.size]),
                spot[0], 0f, spot[1], spot[2]
            )
        }
        for ((tx, tz) in listOf(
            -57f to -30f, -57f to 6f, 57f to -28f, 57f to 8f,
            -40f to 54f, 22f to 55f, -20f to -46f, 30f to -45f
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
        addStatic(serviceCar.group, 0f, 0.10f, -2.5f, 0f,
            nonMergeableParts = serviceCar.bodyParts.toSet()) // hanya bodi yang warnanya bisa diganti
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
            Triple(MobilType.PICKUP, col(0xB85C1E), Triple(-8f, 15.85f, -1f)),
            Triple(MobilType.SEDAN, col(0x2E7FB8), Triple(-52f, 12.15f, 1f)),
            Triple(MobilType.HATCHBACK, col(0xE86A9A), Triple(52f, 15.85f, -1f))
        )
        // Prioritas kepadatan stabil: subset yang dekat bengkel tetap ada
        // di kepadatan 0; sisanya muncul di 1/2 (lihat crowdDensity).
        val carCrowdPriority = listOf(0, 0, 1, 0, 1, 2)
        for ((index, spec) in trafficSpecs.withIndex()) {
            val (type, color, lane) = spec
            val car = MobilAsset.create(assets, type, color)
            val direction = lane.third
            car.group.crowdPriority = carCrowdPriority.getOrElse(index) { 2 }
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
            listOf(MotorType.MATIC, col(0xE8E8E8), -44f, 17.15f, -1f, 3, false),
            listOf(MotorType.BEBEK, col(0x2E7D4F), 44f, 10.85f, 1f, 4, false)
        )
        val motorCrowdPriority = listOf(0, 1, 0, 2, 1)
        for ((index, spec) in trafficSpecs.withIndex()) {
            val type = spec[0] as MotorType
            val color = spec[1] as Color
            val startX = spec[2] as Float
            val laneZ = spec[3] as Float
            val direction = spec[4] as Float
            val rider = riders[spec[5] as Int]
            val passenger = if (spec[6] as Boolean) riders[(spec[5] as Int) + 1] else null
            val motor = MotorAsset.create(assets, type, color, rider, passenger)
            motor.crowdPriority = motorCrowdPriority.getOrElse(index) { 2 }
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

        // Trotoar depan bengkel & seberang toko bangunan
        walker(0, Vector3(-30f, 0.14f, 9.1f), Vector3(30f, 0.14f, 9.1f), 1.25f, 0.25f)
        walker(3, Vector3(32f, 0.16f, 18.9f), Vector3(-32f, 0.16f, 18.9f), 1.1f, 0.55f, crowdPriority = 1)
        // Ibu belanja di teras toko bangunan
        walker(4, Vector3(-6f, 0.12f, 20.35f), Vector3(6f, 0.12f, 20.35f), 0.7f, 0.4f)
        // Mekanik mondar-mandir di dalam bengkel
        walker(5, Vector3(2.9f, 0.10f, 2.8f), Vector3(2.9f, 0.10f, -5.6f), 1.0f, 0.15f)
        // Anak sekolah di trotoar seberang
        walker(6, Vector3(-17f, 0.16f, 18.9f), Vector3(-3f, 0.16f, 18.9f), 1.55f, 0.7f, crowdPriority = 1) // anak sudah berproporsi anak di WargaAsset v5
        // Bapak peci jalan ke arah SPBU
        walker(2, Vector3(13f, 0.06f, 9.35f), Vector3(23.5f, 0.06f, 9.35f), 0.95f, 0.3f, crowdPriority = 1)
        // Pemuda menyeberang zebra cross
        walker(1, Vector3(8f, 0.10f, 18.6f), Vector3(8f, 0.06f, 9.6f), 1.35f, 0.1f)
        // Warga jalan di trotoar depan bengkel (bukan pelanggan: awal game
        // bengkel tutup dan belum ada pelanggan)
        walker(7, Vector3(5.5f, 0.14f, 9.1f), Vector3(10.5f, 0.14f, 9.1f), 0.85f, 0.3f)
        // Warga blok baru: trotoar jalan lingkungan utara & selatan,
        // jalan penghubung timur, dan depan ruko selatan
        walker(8, Vector3(-44f, 0.13f, -21.85f), Vector3(44f, 0.13f, -21.85f), 1.15f, 0.35f, crowdPriority = 2)
        walker(9, Vector3(40f, 0.13f, 38.15f), Vector3(-40f, 0.13f, 38.15f), 1.05f, 0.6f, crowdPriority = 2)
        walker(10, Vector3(41.65f, 0.13f, -20f), Vector3(41.65f, 0.13f, 30f), 1.2f, 0.45f, crowdPriority = 2)
        walker(11, Vector3(-41.65f, 0.13f, 28f), Vector3(-41.65f, 0.13f, -18f), 0.95f, 0.2f, crowdPriority = 2)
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

    fun updateVisualState(delta: Float, hourOfDay: Float, beaconColor: Color, readyForPickup: Boolean) {
        val clamped = delta.coerceIn(0f, 0.05f)
        elapsed += clamped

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

        // Beacon status servis. Material hanya diubah bila warnanya
        // berubah (dulu ColorAttribute baru dialokasikan tiap frame) dan
        // posisi pulse di-throttle saat tidak menunggu diambil.
        beaconPulseTimer += clamped * (if (readyForPickup) 7.0f else 2.5f)
        beaconPendingDelta += clamped
        if (readyForPickup || beaconPendingDelta >= 0.1f) {
            beaconPendingDelta = 0f
            val pulseOffset = if (readyForPickup) abs(sin(beaconPulseTimer)) * 0.25f else 0f
            statusBeacon?.place(0f, 2.15f + pulseOffset, -2.5f)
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
            walker.group.yawDeg = if (cycle <= 1f) walker.yawForward else walker.yawBackward
            val swing = (walker.speed / 1.25f).coerceIn(0.06f, 1f)
            walker.group.update(elapsed * (0.75f + walker.speed * 0.35f), swing, 0f)
        }

        // Kendaraan lalu lintas (mobil & motor) + putaran roda.
        // Disiplin lajur: jaga jarak dengan kendaraan sejalur di depan
        // (tidak saling menembus saat menyusul) dan berhenti sebelum
        // zebra cross kalau ada warga yang sedang menyeberang.
        // Kendaraan di atas batas kepadatan tidak diupdate dan tidak
        // dianggap penghalang; kendaraan jauh di-throttle seperti warga.
        val crossingWarga = wargaWalkers.getOrNull(6)?.group?.position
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
            for (other in trafficVehicles) {
                if (other === vehicle) continue
                if (other.group.crowdPriority > crowdDensity) continue
                if (other.direction != vehicle.direction) continue
                if (abs(other.z - vehicle.z) > 0.6f) continue
                var gap = (other.x - vehicle.x) * vehicle.direction
                if (gap < -72f) gap += 144f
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
            vehicle.speed += (targetSpeed - vehicle.speed).coerceIn(-9f * dt, 3.5f * dt)
            vehicle.x += vehicle.direction * vehicle.speed * dt
            if (vehicle.x > 72f) vehicle.x = -72f
            if (vehicle.x < -72f) vehicle.x = 72f
            vehicle.wheelSpinDeg = (vehicle.wheelSpinDeg +
                vehicle.direction * vehicle.speed * dt / vehicle.wheelRadius * 57.2958f) % 360f
            vehicle.group.position.set(vehicle.x, 0.10f, vehicle.z)
            vehicle.group.yawDeg = if (vehicle.direction > 0) 90f else -90f
            vehicle.group.update(elapsed, 0f, vehicle.wheelSpinDeg)
        }
    }

    fun setVehicleColor(color: Color) {
        serviceCar.setBodyColor(color)
    }

    fun render(modelBatch: ModelBatch, camera: Camera) {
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
            }
        }
    }

    override fun dispose() {
        mergedModels.forEach { it.dispose() }
        mergedModels.clear()
        assets.dispose()
        cullables.clear()
        pendingStatic.clear()
        dynamicGroups.clear()
        wargaWalkers.clear()
        trafficVehicles.clear()
    }
}
