package com.bengkel.life.world.assets

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Disposable
import kotlin.math.cos
import kotlin.math.sin

/** Warna dari hex 0xRRGGBB, mis. col(0xE86A17). */
fun col(hex: Int): Color = Color((hex shl 8) or 0xFF)

/** Palet bersama supaya semua aset satu gaya visual. */
object Palette {
    val ASPHALT = col(0x33373D)
    val CONCRETE = col(0x9AA0A3)
    val CURB = col(0xB9BCBE)
    val GRASS = col(0x4E7A3A)
    val GRASS_DARK = col(0x3E6530)
    val WHITE = col(0xF4F4F2)
    val BLACK = col(0x17181A)
    val TIRE = col(0x1C1D1F)
    val CHROME = col(0xC9CED4)
    val STEEL = col(0x7C858E)
    val STEEL_DARK = col(0x4A5058)
    val GLASS = col(0x2E4A5E)
    val GLASS_LIGHT = col(0x7FA8BC)
    val ORANGE = col(0xE86A17)
    val NAVY = col(0x14263F)
    val RED_TOOL = col(0xB3271E)
    val BLUE_LIFT = col(0x1F5FA8)
    val YELLOW_LINE = col(0xE8B81C)
    val WOOD = col(0x9A6B3F)
    val WOOD_DARK = col(0x6E4A2A)
    val BRICK = col(0x9C4A38)
    val SAND = col(0xD9C08A)
    val LEAF = col(0x3F7A34)
    val LEAF_LIGHT = col(0x57984A)
    val TRUNK = col(0x5C4030)
    val HEADLIGHT = col(0xFFF2C4)
    val TAILLIGHT = col(0xC01616)
}

/**
 * Satu potongan model di dalam [AssetGroup].
 * [pos] adalah titik pivot lokal, [pivotOffset] posisi geometri relatif pivot
 * (dipakai lengan/kaki warga supaya berayun dari bahu/pinggul).
 * [swingAmp] derajat ayunan sumbu X, [spin] untuk roda mobil.
 */
class AssetPart(
    val instance: ModelInstance,
    val pos: Vector3,
    val euler: Vector3,
    val scale: Vector3,
    val pivotOffset: Vector3 = Vector3(), // jangan Vector3.Zero: objek bersama yang bisa termutasi
    var swingAmp: Float = 0f,
    var swingPhase: Float = 0f,
    var spin: Boolean = false,
    val radius: Float = 1f
) {
    /**
     * Tingkat detail untuk LOD jarak (v8), otomatis dari [radius] efektif
     * saat part dibuat di AssetBuilder.add, boleh dioverride eksplisit:
     * 0 = inti (selalu digambar dalam jarak render: torso, kaki, bodi, roda),
     * 1 = detail (dilewati di atas jarak detail: sepatu, lutut, handle, spion),
     * 2 = mikro (hanya dekat: mata, kancing, baut, jari, garis wajah).
     * Radius efektif memperhitungkan panjang part (lathe/kapsul/silinder),
     * jadi anggota tubuh yang panjang tetap inti meski ramping.
     */
    var detailLevel: Int = when {
        radius < 0.05f -> 2
        radius < 0.15f -> 1
        else -> 0
    }

    /**
     * Tag lampu v9: 0 = bukan lampu, 1 = lampu depan kendaraan,
     * 2 = lampu belakang kendaraan, 3 = lampu jalan/fasad.
     * Part bertag yang materialnya unik (unique=true) diatur
     * emissive/diffuse-nya oleh WorkshopWorld3D saat malam tiba;
     * part statis ter-merge tidak berubah (lihat WorkshopWorld3D).
     */
    var lightKind: Int = 0

    /**
     * Peran pose duduk (v10): 0 = tidak ikut, 1 = paha/lutut (berputar
     * horizontal), 2 = betis/sepatu (tetap vertikal, bergeser ke depan
     * lutut), 3 = lengan (turun ke pangkuan). Diisi WargaAsset.
     */
    var poseKind: Int = 0

    /**
     * Sendi dua tingkat (v13, lengan bawah/tangan): [jointEuler] adalah
     * rotasi segmen induk (lengan atas) dan [jointOffset] posisi sendi
     * (siku) dalam frame induk; [euler] part sendiri adalah rotasi
     * relatif terhadap sendi itu. Tanpa ini lengan bawah berputar dari
     * bahu sehingga terlihat seperti papan panjang kaku (screenshot
     * pengguna 22 Des). Hanya dipakai poseKind 4.
     */
    val jointOffset: Vector3 = Vector3()
    val jointEuler: Vector3 = Vector3()

    /**
     * Pose berkendara v14 (diisi WargaAsset dari IK dua tulang):
     * sudut absolut segmen ini saat naik motor (rideType 1) / menyetir
     * mobil (rideType 2), NaN = part tidak ikut pose berkendara.
     * poseKind 4 memakai ride*Rx/Rz untuk bahu dan ride*ForeRx/Rz untuk
     * arah absolut lengan bawah; poseKind 2 memakai ride*Translate
     * (posisi lutut) selain sudut betisnya.
     */
    var rideMotorRx: Float = Float.NaN
    var rideMotorRz: Float = Float.NaN
    var rideMotorForeRx: Float = Float.NaN
    var rideMotorForeRz: Float = Float.NaN
    var rideCarRx: Float = Float.NaN
    var rideCarRz: Float = Float.NaN
    var rideCarForeRx: Float = Float.NaN
    var rideCarForeRz: Float = Float.NaN
    var rideMotorTranslate: Vector3? = null
    var rideCarTranslate: Vector3? = null
    /** Hanya digambar saat naik motor (helm pelanggan). */
    var rideOnlyMotor: Boolean = false
    /** Disembunyikan saat berkendara (HP/gelas kopi di tangan). */
    var rideHide: Boolean = false

    fun rideRx(type: Int): Float = if (type == 1) rideMotorRx else rideCarRx
    fun rideRz(type: Int): Float = if (type == 1) rideMotorRz else rideCarRz
    fun rideForeRx(type: Int): Float = if (type == 1) rideMotorForeRx else rideCarForeRx
    fun rideForeRz(type: Int): Float = if (type == 1) rideMotorForeRz else rideCarForeRz
    fun rideTranslate(type: Int): Vector3? =
        if (type == 1) rideMotorTranslate else rideCarTranslate
}

/**
 * Kumpulan part yang bergerak sebagai satu aset (warga, mobil, bangunan...).
 * Arah hadap lokal semua aset adalah +Z.
 */
class AssetGroup {
    val parts = mutableListOf<AssetPart>()
    val position = Vector3()
    var yawDeg: Float = 0f
    var rollDeg: Float = 0f
    /** Condong badan ke depan (derajat, + = ke +Z lokal) saat berkendara v14. */
    var pitchDeg: Float = 0f
    /**
     * Pose berkendara v14: 0 = pose biasa/duduk kursi, 1 = penuh
     * memegang grip stang (rideType 1) atau setir (rideType 2).
     * Nilai di antaranya untuk transisi naik/turun kendaraan.
     */
    var poseRide: Float = 0f
        set(value) { field = value.coerceIn(0f, 1f) }
    var rideType: Int = 0
    /** Tinggi pinggul lokal (diisi WargaAsset) untuk menaruh badan di jok. */
    var hipHeight: Float = 0.92f
    var scaleFactor: Float = 1f
    var bobAmp: Float = 0f

    /**
     * Pose duduk 0..1 (v10): 0 berdiri, 1 duduk penuh di kursi.
     * Pemanggil menurunkan [position].y sebesar selisih tinggi pinggul
     * berdiri vs dudukan kursi; part berkaki menekuk mengikuti nilai ini
     * (paha horizontal, betis vertikal sampai lantai, lengan ke pangkuan).
     */
    var poseSit: Float = 0f
        set(value) { field = value.coerceIn(0f, 1f) }

    /**
     * Prioritas kepadatan (v8): 0 = selalu ada (dekat bengkel/inti),
     * 1 = muncul di kepadatan Sedang+, 2 = hanya kepadatan Ramai.
     * WorkshopWorld3D melewati render+update grup di atas crowdDensity.
     */
    var crowdPriority: Int = 0

    fun place(x: Float, y: Float, z: Float, yawDeg: Float = 0f): AssetGroup {
        position.set(x, y, z)
        this.yawDeg = yawDeg
        update(0f, 0f, 0f)
        return this
    }

    /**
     * @param time detik berjalan (untuk ayunan & bob)
     * @param swing 0 = diam, 1 = jalan penuh
     * @param wheelSpinDeg sudut putaran roda saat ini
     */
    fun update(time: Float, swing: Float, wheelSpinDeg: Float) {
        val bob = if (bobAmp > 0f && swing > 0f && poseSit < 0.05f)
            kotlin.math.abs(sin(time * 7f)) * bobAmp * swing else 0f
        // v8: lewati transformasi identitas (rotasi 0 / skala 1 / offset 0).
        // Mayoritas part kendaraan/bangunan statis-dalam-grup tidak berputar,
        // jadi ini memangkas beberapa perkalian matriks per part per frame
        // tanpa mengubah hasil (identitas memang tidak mengubah matriks).
        for (part in parts) {
            val ride = if (rideType != 0 && !part.rideRx(rideType).isNaN()) poseRide else 0f
            val swingDeg = if (swing > 0f && part.swingAmp != 0f)
                sin(time * 7f + part.swingPhase) * part.swingAmp * swing *
                    (1f - poseSit) * (1f - ride) else 0f
            // Pose duduk: paha berputar -88 derajat (horizontal ke depan),
            // lengan turun -30 derajat ke pangkuan, betis tetap vertikal.
            // Pose berkendara menggantikannya secara bertahap (ride 0..1).
            val rawSitDeg = when (part.poseKind) {
                1 -> -88f * poseSit
                3, 4 -> -30f * poseSit
                else -> 0f
            }
            val sitDeg = rawSitDeg * (1f - ride)
            fun lerp(a: Float, b: Float): Float = a + (b - a) * ride
            // poseKind 4 (lengan bawah/tangan): euler.x adalah tekukan
            // siku RELATIF, diterapkan setelah sendi di bawah; ayunan
            // bahu + pose duduk tetap dari pivot bahu di sini. Saat
            // berkendara, arah bahu & lengan bawah absolut dari IK
            // supaya telapak tepat di grip stang / setir.
            val rx = when {
                part.poseKind == 4 && ride > 0f ->
                    lerp(rawSitDeg + swingDeg, part.rideRx(rideType))
                part.poseKind == 4 -> 0f
                ride > 0f -> lerp(
                    part.euler.x + swingDeg + rawSitDeg, part.rideRx(rideType)
                )
                else -> part.euler.x + swingDeg + sitDeg
            } + if (part.spin) wheelSpinDeg else 0f
            val m = part.instance.transform
                .setToTranslation(position.x, position.y + bob, position.z)
            if (yawDeg != 0f) m.rotate(Vector3.Y, yawDeg)
            if (pitchDeg != 0f) m.rotate(Vector3.X, pitchDeg)
            if (rollDeg != 0f) m.rotate(Vector3.Z, rollDeg)
            if (scaleFactor != 1f) m.scale(scaleFactor, scaleFactor, scaleFactor)
            m.translate(part.pos)
            // Betis/sepatu saat duduk: bergeser ke depan lutut (+Z lokal)
            // dan naik, supaya tetap vertikal dari lutut sampai lantai
            // walau pinggul sudah turun ke dudukan kursi. Saat
            // berkendara bergeser ke posisi lutut IK (kaki di footstep /
            // pedal, bukan menembus bodi).
            if (part.poseKind == 2 && (poseSit > 0f || ride > 0f)) {
                val rt = part.rideTranslate(rideType)
                if (ride > 0f && rt != null) {
                    m.translate(
                        rt.x * ride,
                        (0.40f * poseSit) * (1f - ride) + rt.y * ride,
                        (0.44f * poseSit) * (1f - ride) + rt.z * ride
                    )
                } else if (poseSit > 0f) {
                    m.translate(0f, 0.40f * poseSit, 0.44f * poseSit)
                }
            }
            if (rx != 0f) m.rotate(Vector3.X, rx)
            if (part.poseKind == 4) {
                if (ride > 0f) {
                    // Frame bahu (IK) -> siku -> arah absolut lengan bawah.
                    val shRz = lerp(part.jointEuler.z, part.rideRz(rideType))
                    if (shRz != 0f) m.rotate(Vector3.Z, shRz)
                    m.translate(part.jointOffset)
                    // Lepas rotasi bahu, pasang arah absolut lengan bawah
                    // (telapak berakhir tepat di grip/setir).
                    if (shRz != 0f) m.rotate(Vector3.Z, -shRz)
                    if (rx != 0f) m.rotate(Vector3.X, -rx)
                    val foreRx = lerp(
                        rawSitDeg + part.euler.x,
                        part.rideForeRx(rideType)
                    )
                    val foreRz = lerp(
                        part.jointEuler.z + part.euler.z, part.rideForeRz(rideType)
                    )
                    if (foreRx != 0f) m.rotate(Vector3.X, foreRx)
                    if (foreRz != 0f) m.rotate(Vector3.Z, foreRz)
                } else {
                    // Frame lengan atas -> siku -> tekukan lengan bawah.
                    if (part.jointEuler.x != 0f) m.rotate(Vector3.X, part.jointEuler.x)
                    if (part.jointEuler.y != 0f) m.rotate(Vector3.Y, part.jointEuler.y)
                    if (part.jointEuler.z != 0f) m.rotate(Vector3.Z, part.jointEuler.z)
                    m.translate(part.jointOffset)
                    if (part.euler.x != 0f) m.rotate(Vector3.X, part.euler.x)
                    if (part.euler.y != 0f) m.rotate(Vector3.Y, part.euler.y)
                    if (part.euler.z != 0f) m.rotate(Vector3.Z, part.euler.z)
                }
            } else {
                if (part.euler.y != 0f) m.rotate(Vector3.Y, part.euler.y)
                val rz = if (ride > 0f) lerp(part.euler.z, part.rideRz(rideType))
                    else part.euler.z
                if (rz != 0f) m.rotate(Vector3.Z, rz)
            }
            val po = part.pivotOffset
            if (po.x != 0f || po.y != 0f || po.z != 0f) m.translate(po)
            val sc = part.scale
            if (sc.x != 1f || sc.y != 1f || sc.z != 1f) m.scale(sc.x, sc.y, sc.z)
        }
    }

    /** Posisi dunia pusat part (untuk culling aset statis). */
    fun worldCenter(part: AssetPart): Vector3 {
        val rad = Math.toRadians(yawDeg.toDouble())
        val lx = (part.pos.x + part.pivotOffset.x) * scaleFactor
        val lz = (part.pos.z + part.pivotOffset.z) * scaleFactor
        return Vector3(
            position.x + (lx * cos(rad) + lz * sin(rad)).toFloat(),
            position.y + (part.pos.y + part.pivotOffset.y) * scaleFactor,
            position.z + (-lx * sin(rad) + lz * cos(rad)).toFloat()
        )
    }

    private var cachedBaseBoundingRadius: Float = -1f

    /**
     * Radius bola pembungkus grup (dari titik asal grup) untuk frustum
     * culling. Radius dasar (tanpa skala) dihitung sekali; [scaleFactor]
     * terkini selalu dikalikan ulang karena grup upgrade/marker quest
     * mulai dari skala 0,001 lalu membesar — radius yang ikut ter-cache
     * saat masih kecil membuat aset hilang di tepi layar (culling
     * terlalu agresif) setelah asetnya muncul.
     */
    val boundingRadius: Float
        get() {
            if (cachedBaseBoundingRadius < 0f) {
                var maxR = 0.5f
                for (part in parts) {
                    val cx = part.pos.x + part.pivotOffset.x
                    val cy = part.pos.y + part.pivotOffset.y
                    val cz = part.pos.z + part.pivotOffset.z
                    val r = kotlin.math.sqrt(cx * cx + cy * cy + cz * cz) + part.radius
                    if (r > maxR) maxR = r
                }
                cachedBaseBoundingRadius = maxR
            }
            return cachedBaseBoundingRadius * scaleFactor + 0.5f
        }

    /** Part helm/HP mengikuti pose berkendara (v14), bukan LOD jarak. */
    private fun rideVisible(part: AssetPart): Boolean = when {
        part.rideOnlyMotor -> rideType == 1 && poseRide >= 0.5f
        part.rideHide -> poseRide < 0.5f
        else -> true
    }

    fun render(batch: ModelBatch, environment: Environment) {
        for (part in parts) if (rideVisible(part)) batch.render(part.instance, environment)
    }

    /**
     * Render dengan LOD jarak (v8): part [AssetPart.detailLevel] 1 dilewati
     * bila grup lebih jauh dari jarak detail, level 2 (mikro) jauh lebih
     * awal. [npcDetailLevel] 0 hemat / 1 sedang / 2 penuh menggeser kedua
     * ambang itu. Part inti (0) selalu digambar (culling jarak render +
     * frustum dilakukan pemanggil). Ini memangkas draw call NPC dari
     * ~60 part/orang menjadi ~20-30 di jarak menengah-jauh.
     */
    fun render(
        batch: ModelBatch, environment: Environment,
        cameraPos: Vector3, detailDistanceSq: Float, npcDetailLevel: Int
    ) {
        val distSq = cameraPos.dst2(position)
        // Faktor kuadrat jarak: level0 hemat (0,6x / 0,35x), level1 (1x / 0,55x),
        // level2 penuh (2,5x / 1,5x — praktis selalu dalam jarak render).
        val detail1Sq = detailDistanceSq * when (npcDetailLevel) { 0 -> 0.36f; 2 -> 6.25f; else -> 1f }
        val detail2Sq = detailDistanceSq * when (npcDetailLevel) { 0 -> 0.12f; 2 -> 2.25f; else -> 0.30f }
        val skipDetail1 = distSq > detail1Sq
        val skipDetail2 = distSq > detail2Sq
        if (!skipDetail1 && !skipDetail2) {
            for (part in parts) if (rideVisible(part)) batch.render(part.instance, environment)
            return
        }
        for (part in parts) {
            if (!rideVisible(part)) continue
            val dl = part.detailLevel
            if (dl == 2 && skipDetail2) continue
            if (dl == 1 && skipDetail1) continue
            batch.render(part.instance, environment)
        }
    }
}

/** Satu titik profil [AssetBuilder.lathe]: tinggi lokal + jari-jari elips. */
data class LathePoint(val y: Float, val rx: Float, val rz: Float, val z: Float = 0f, val x: Float = 0f)

/**
 * Pembuat model prosedural detail (pengganti kotak prototipe).
 * Model identik dipakai ulang lewat cache; tekstur dimuat dari assets/textures.
 */
class AssetBuilder : Disposable {
    private val modelBuilder = ModelBuilder()
    private val modelCache = mutableMapOf<String, Model>()
    private val ownedModels = mutableListOf<Model>()
    private val textures = mutableMapOf<String, Texture>()
    private val attrs = (Usage.Position or Usage.Normal or Usage.TextureCoordinates).toLong()

    private fun texture(name: String): Texture = textures.getOrPut(name) {
        Texture(Gdx.files.internal("textures/$name")).apply {
            setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            // GLES2 (AndroidLauncher tidak memakai GL30): tekstur NPOT
            // dengan wrap Repeat adalah incomplete texture dan bisa
            // tampil hitam di HP (poster, papan kasir/gapura, plat
            // nomor), padahal preview desktop GL3 normal. Tekstur NPOT
            // semuanya papan/poster ber-UV 0..1 (texFit), jadi
            // ClampToEdge aman; Repeat hanya untuk tekstur POT yang
            // memang di-tiling mengikuti ukuran sisi (bata/lantai/kayu).
            val wrap = textureWrapForSize(width, height)
            setWrap(wrap, wrap)
        }
    }

    companion object {
        /** Wrap aman GLES2: Repeat hanya bila kedua sisi power-of-two. */
        fun textureWrapForSize(width: Int, height: Int): Texture.TextureWrap {
            fun isPot(n: Int) = n > 0 && (n and (n - 1)) == 0
            return if (isPot(width) && isPot(height)) {
                Texture.TextureWrap.Repeat
            } else {
                Texture.TextureWrap.ClampToEdge
            }
        }
    }

    private fun material(
        color: Color,
        tex: String?,
        gloss: Boolean,
        emissive: Boolean,
        alpha: Float
    ): Material {
        val mat = Material()
        if (tex != null) {
            mat.set(TextureAttribute.createDiffuse(texture(tex)))
            mat.set(ColorAttribute.createDiffuse(color))
        } else {
            mat.set(ColorAttribute.createDiffuse(color))
        }
        if (gloss) {
            mat.set(ColorAttribute.createSpecular(0.55f, 0.55f, 0.55f, 1f))
            mat.set(FloatAttribute.createShininess(28f))
        }
        if (emissive) {
            if (tex != null) {
                // Cahaya latar papan nama: abu-abu netral supaya tekstur tidak tercuci putih
                mat.set(ColorAttribute.createEmissive(0.32f, 0.32f, 0.32f, 1f))
            } else {
                mat.set(ColorAttribute.createEmissive(color.r * 0.75f, color.g * 0.75f, color.b * 0.75f, 1f))
            }
        }
        if (alpha < 1f) {
            mat.set(BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA, alpha))
        }
        return mat
    }

    private fun model(
        key: String,
        unique: Boolean,
        create: (Material) -> Model,
        color: Color,
        tex: String?,
        gloss: Boolean,
        emissive: Boolean,
        alpha: Float
    ): Model {
        if (!unique) modelCache[key]?.let { return it }
        val created = create(material(color, tex, gloss, emissive, alpha))
        ownedModels.add(created)
        if (!unique) modelCache[key] = created
        return created
    }

    private fun keyOf(shape: String, dims: String, color: Color, tex: String?, gloss: Boolean, emissive: Boolean, alpha: Float) =
        "$shape|$dims|${color.r},${color.g},${color.b}|$tex|$gloss|$emissive|$alpha"

    private fun add(
        group: AssetGroup,
        model: Model,
        x: Float, y: Float, z: Float,
        rx: Float, ry: Float, rz: Float,
        sx: Float, sy: Float, sz: Float,
        radius: Float
    ): AssetPart {
        val part = AssetPart(
            instance = ModelInstance(model),
            pos = Vector3(x, y, z),
            euler = Vector3(rx, ry, rz),
            scale = Vector3(sx, sy, sz),
            radius = radius
        )
        group.parts.add(part)
        return part
    }

    fun box(
        group: AssetGroup, w: Float, h: Float, d: Float,
        x: Float, y: Float, z: Float, color: Color,
        rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
        tex: String? = null, gloss: Boolean = false, emissive: Boolean = false,
        alpha: Float = 1f, unique: Boolean = false, texFit: Boolean = false
    ): AssetPart {
        val m = model(keyOf("box", "$w,$h,$d,fit=$texFit", color, tex, gloss, emissive, alpha), unique,
            { mat -> if (texFit && tex != null) createFittedBox(w, h, d, mat)
                     else modelBuilder.createBox(w, h, d, mat, attrs) },
            color, tex, gloss, emissive, alpha)
        return add(group, m, x, y, z, rx, ry, rz, 1f, 1f, 1f,
            Vector3(w, h, d).len() * 0.5f)
    }


    /**
     * Kotak dengan UV 0..1 di tiap sisi, untuk papan nama/poster/plat nomor.
     * (createBox bawaan mengulang tekstur mengikuti ukuran sisi, cocoknya
     * untuk bata/lantai, tapi membuat tulisan papan nama jadi garis-garis.)
     */
    private fun createFittedBox(w: Float, h: Float, d: Float, material: Material): Model {
        val x = w / 2f; val y = h / 2f; val z = d / 2f
        modelBuilder.begin()
        val part = modelBuilder.part("fittedBox", GL20.GL_TRIANGLES, attrs, material)
        part.setUVRange(0f, 0f, 1f, 1f)
        // depan +Z, belakang -Z, kanan +X, kiri -X, atas +Y, bawah -Y
        part.rect(-x, -y, z, x, -y, z, x, y, z, -x, y, z, 0f, 0f, 1f)
        part.rect(x, -y, -z, -x, -y, -z, -x, y, -z, x, y, -z, 0f, 0f, -1f)
        part.rect(x, -y, z, x, -y, -z, x, y, -z, x, y, z, 1f, 0f, 0f)
        part.rect(-x, -y, -z, -x, -y, z, -x, y, z, -x, y, -z, -1f, 0f, 0f)
        part.rect(-x, y, z, x, y, z, x, y, -z, -x, y, -z, 0f, 1f, 0f)
        part.rect(-x, -y, -z, x, -y, -z, x, -y, z, -x, -y, z, 0f, -1f, 0f)
        return modelBuilder.end()
    }

    fun cylinder(
        group: AssetGroup, radius: Float, height: Float,
        x: Float, y: Float, z: Float, color: Color,
        rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
        divisions: Int = 12, tex: String? = null, gloss: Boolean = false,
        emissive: Boolean = false, alpha: Float = 1f, unique: Boolean = false,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ): AssetPart {
        // v8: cap segmen — silinder kecil cukup 12, roda/besar maks 16
        // (dulu sampai 26); normal halus membuatnya tetap terlihat bulat.
        val div = divisions.coerceIn(6, if (radius > 0.9f) 20 else 16)
        val m = model(keyOf("cyl", "$radius,$height,$div", color, tex, gloss, emissive, alpha), unique,
            { mat -> modelBuilder.createCylinder(radius * 2, height, radius * 2, div, mat, attrs) },
            color, tex, gloss, emissive, alpha)
        return add(group, m, x, y, z, rx, ry, rz, sx, sy, sz,
            kotlin.math.sqrt(radius * radius + height * height * 0.25f))
    }

    fun sphere(
        group: AssetGroup, radius: Float,
        x: Float, y: Float, z: Float, color: Color,
        rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
        gloss: Boolean = false, emissive: Boolean = false, alpha: Float = 1f,
        segW: Int = 14, segH: Int = 10
    ): AssetPart {
        // v8: cap segmen bola (dulu sampai 18x14); bola besar (awan/bukit) boleh lebih.
        val sw = segW.coerceIn(6, if (radius > 1.2f) 20 else 16)
        val sh = segH.coerceIn(5, if (radius > 1.2f) 14 else 12)
        val m = model(keyOf("sph", "$radius,$sw,$sh", color, null, gloss, emissive, alpha), false,
            { mat -> modelBuilder.createSphere(radius * 2, radius * 2, radius * 2, sw, sh, mat, attrs) },
            color, null, gloss, emissive, alpha)
        return add(group, m, x, y, z, rx, ry, rz, sx, sy, sz, radius * maxOf(sx, sy, sz))
    }

    /**
     * Mesh lathe berprofil elips (torso/kaki/lengan/kepala manusia):
     * jauh lebih natural daripada tumpukan sphere. Profil dari bawah ke
     * atas, hadap +Z, UV melingkar untuk tekstur kain.
     */
    fun lathe(
        group: AssetGroup, profile: List<LathePoint>,
        x: Float, y: Float, z: Float, color: Color,
        rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
        segments: Int = 16, tex: String? = null, gloss: Boolean = false,
        emissive: Boolean = false, alpha: Float = 1f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ): AssetPart {
        // v8: cap segmen lathe di 16 (dulu sampai 28 untuk torso/kepala);
        // normal profil halus menjaga siluet tetap natural dari dekat.
        val seg = segments.coerceIn(8, 16)
        val dims = profile.joinToString(";") { "${it.y},${it.rx},${it.rz},${it.z},${it.x}" } + "|$seg"
        val m = model(keyOf("lathe", dims, color, tex, gloss, emissive, alpha), false,
            { mat -> createLathe(profile, seg, mat) },
            color, tex, gloss, emissive, alpha)
        // Radius efektif dari pivot: titik profil terjauh (memperhitungkan
        // panjang anggota tubuh, bukan hanya ketebalannya), supaya LOD tidak
        // menghilangkan kaki/lengan/torso yang ramping tapi panjang.
        var radius = 0.01f
        for (pt in profile) {
            val r = kotlin.math.sqrt(
                maxOf(pt.rx, pt.rz) * maxOf(pt.rx, pt.rz) + pt.y * pt.y +
                    pt.x * pt.x + pt.z * pt.z
            )
            if (r > radius) radius = r
        }
        return add(group, m, x, y, z, rx, ry, rz, sx, sy, sz, radius * maxOf(sx, sy, sz))
    }

    private fun createLathe(profile: List<LathePoint>, segments: Int, material: Material): Model {
        modelBuilder.begin()
        val part = modelBuilder.part("lathe", GL20.GL_TRIANGLES, attrs, material)
        val yMin = profile.minOf { it.y }
        val ySpan = (profile.maxOf { it.y } - yMin).coerceAtLeast(0.001f)
        val rings = mutableListOf<ShortArray>()
        for ((idx, p) in profile.withIndex()) {
            // Kemiringan profil (dr/dy) dari titik tetangga, supaya normal
            // mengikuti taper bahu/pinggang/siku dan shading tidak patah
            // seperti balok di tiap ring.
            val prev = profile[(idx - 1).coerceAtLeast(0)]
            val next = profile[(idx + 1).coerceAtMost(profile.size - 1)]
            val dy = (next.y - prev.y).coerceAtLeast(0.001f)
            val slopeX = (next.rx - prev.rx) / dy
            val slopeZ = (next.rz - prev.rz) / dy
            val ring = ShortArray(segments + 1)
            for (i in 0..segments) {
                val t = i.toFloat() / segments
                val a = t * Math.PI * 2.0
                val sa = kotlin.math.sin(a); val ca = kotlin.math.cos(a)
                val vx = (sa * p.rx).toFloat() + p.x
                val vz = (ca * p.rz).toFloat() + p.z
                var nx = (sa / p.rx.coerceAtLeast(0.001f)).toFloat()
                var nz = (ca / p.rz.coerceAtLeast(0.001f)).toFloat()
                var ny = (-(sa * sa * slopeX + ca * ca * slopeZ)).toFloat()
                val nl = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(0.001f)
                nx /= nl; ny /= nl; nz /= nl
                val info = MeshPartBuilder.VertexInfo()
                    .setPos(vx, p.y, vz)
                    .setNor(nx, ny, nz)
                    .setUV(t * 3f, (p.y - yMin) / ySpan * 2f)
                ring[i] = part.vertex(info)
            }
            rings.add(ring)
        }
        for (r in 0 until rings.size - 1) {
            for (i in 0 until segments) {
                val a = rings[r][i]; val b = rings[r][i + 1]
                val c = rings[r + 1][i + 1]; val d = rings[r + 1][i]
                part.triangle(a, b, c)
                part.triangle(a, c, d)
            }
        }
        // tutup ujung bila profil tidak meruncing ke nol
        fun cap(p: LathePoint, ring: ShortArray, up: Boolean) {
            if (p.rx < 0.004f && p.rz < 0.004f) return
            val center = part.vertex(
                MeshPartBuilder.VertexInfo()
                    .setPos(p.x, p.y, p.z)
                    .setNor(0f, if (up) 1f else -1f, 0f)
                    .setUV(0.5f, if (up) 1f else 0f)
            )
            for (i in 0 until segments) {
                if (up) part.triangle(center, ring[i], ring[i + 1])
                else part.triangle(center, ring[i + 1], ring[i])
            }
        }
        cap(profile.first(), rings.first(), up = false)
        cap(profile.last(), rings.last(), up = true)
        return modelBuilder.end()
    }

    fun cone(
        group: AssetGroup, radius: Float, height: Float,
        x: Float, y: Float, z: Float, color: Color,
        rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
        divisions: Int = 12, emissive: Boolean = false
    ): AssetPart {
        val div = divisions.coerceIn(6, if (radius > 0.9f) 18 else 14)
        val m = model(keyOf("cone", "$radius,$height,$div", color, null, false, emissive, 1f), false,
            { mat -> modelBuilder.createCone(radius * 2, height, radius * 2, div, mat, attrs) },
            color, null, false, emissive, 1f)
        return add(group, m, x, y, z, rx, ry, rz, 1f, 1f, 1f,
            kotlin.math.sqrt(radius * radius + height * height * 0.25f))
    }

    fun capsule(
        group: AssetGroup, radius: Float, height: Float,
        x: Float, y: Float, z: Float, color: Color,
        rx: Float = 0f, ry: Float = 0f, rz: Float = 0f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f,
        gloss: Boolean = false
    ): AssetPart {
        val totalHeight = height.coerceAtLeast(radius * 2f + 0.02f)
        val m = model(keyOf("cap", "$radius,$totalHeight", color, null, gloss, false, 1f), false,
            { mat -> modelBuilder.createCapsule(radius, totalHeight, 10, mat, attrs) },
            color, null, gloss, false, 1f)
        return add(group, m, x, y, z, rx, ry, rz, sx, sy, sz, radius + height * 0.5f)
    }

    /** Silinder penghubung dua titik lokal (selang, kabel, pegangan). */
    fun tube(
        group: AssetGroup, from: Vector3, to: Vector3, radius: Float, color: Color,
        gloss: Boolean = false
    ): AssetPart {
        val dir = Vector3(to).sub(from)
        val len = dir.len().coerceAtLeast(0.01f)
        val mid = Vector3(from).add(to).scl(0.5f)
        // Sumbu Y silinder diarahkan ke dir lewat rotasi Z lalu X:
        // Rz(phi) memiringkan Y ke bidang XY, Rx(theta) memutarnya ke Z.
        val n = Vector3(dir).scl(1f / len)
        val phi = Math.toDegrees(kotlin.math.asin((-n.x).coerceIn(-1f, 1f)).toDouble()).toFloat()
        val theta = Math.toDegrees(kotlin.math.atan2(n.z.toDouble(), n.y.toDouble())).toFloat()
        return cylinder(group, radius, len, mid.x, mid.y, mid.z, color,
            rx = theta, rz = phi, divisions = 8, gloss = gloss)
    }

    override fun dispose() {
        ownedModels.forEach { it.dispose() }
        ownedModels.clear()
        modelCache.clear()
        textures.values.forEach { it.dispose() }
        textures.clear()
    }
}
