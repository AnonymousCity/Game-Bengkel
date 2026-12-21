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
)

/**
 * Kumpulan part yang bergerak sebagai satu aset (warga, mobil, bangunan...).
 * Arah hadap lokal semua aset adalah +Z.
 */
class AssetGroup {
    val parts = mutableListOf<AssetPart>()
    val position = Vector3()
    var yawDeg: Float = 0f
    var rollDeg: Float = 0f
    var scaleFactor: Float = 1f
    var bobAmp: Float = 0f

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
        val bob = if (bobAmp > 0f) kotlin.math.abs(sin(time * 7f)) * bobAmp * swing else 0f
        for (part in parts) {
            val swingDeg = sin(time * 7f + part.swingPhase) * part.swingAmp * swing
            val rx = part.euler.x + swingDeg + if (part.spin) wheelSpinDeg else 0f
            part.instance.transform
                .setToTranslation(position.x, position.y + bob, position.z)
                .rotate(Vector3.Y, yawDeg)
                .rotate(Vector3.Z, rollDeg)
                .scale(scaleFactor, scaleFactor, scaleFactor)
                .translate(part.pos)
                .rotate(Vector3.X, rx)
                .rotate(Vector3.Y, part.euler.y)
                .rotate(Vector3.Z, part.euler.z)
                .translate(part.pivotOffset)
                .scale(part.scale.x, part.scale.y, part.scale.z)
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

    private var cachedBoundingRadius: Float = -1f

    /**
     * Radius bola pembungkus grup (dari titik asal grup) untuk frustum
     * culling. Dihitung sekali; part tidak berubah setelah aset dibangun.
     */
    val boundingRadius: Float
        get() {
            if (cachedBoundingRadius < 0f) {
                var maxR = 0.5f
                for (part in parts) {
                    val cx = part.pos.x + part.pivotOffset.x
                    val cy = part.pos.y + part.pivotOffset.y
                    val cz = part.pos.z + part.pivotOffset.z
                    val r = kotlin.math.sqrt(cx * cx + cy * cy + cz * cz) + part.radius
                    if (r > maxR) maxR = r
                }
                cachedBoundingRadius = maxR * scaleFactor + 0.5f
            }
            return cachedBoundingRadius
        }

    fun render(batch: ModelBatch, environment: Environment) {
        for (part in parts) batch.render(part.instance, environment)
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
            setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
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
        divisions: Int = 18, tex: String? = null, gloss: Boolean = false,
        emissive: Boolean = false, alpha: Float = 1f, unique: Boolean = false,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ): AssetPart {
        val m = model(keyOf("cyl", "$radius,$height,$divisions", color, tex, gloss, emissive, alpha), unique,
            { mat -> modelBuilder.createCylinder(radius * 2, height, radius * 2, divisions, mat, attrs) },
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
        segW: Int = 18, segH: Int = 14
    ): AssetPart {
        val m = model(keyOf("sph", "$radius,$segW,$segH", color, null, gloss, emissive, alpha), false,
            { mat -> modelBuilder.createSphere(radius * 2, radius * 2, radius * 2, segW, segH, mat, attrs) },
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
        segments: Int = 20, tex: String? = null, gloss: Boolean = false,
        emissive: Boolean = false, alpha: Float = 1f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ): AssetPart {
        val dims = profile.joinToString(";") { "${it.y},${it.rx},${it.rz},${it.z},${it.x}" } + "|$segments"
        val m = model(keyOf("lathe", dims, color, tex, gloss, emissive, alpha), false,
            { mat -> createLathe(profile, segments, mat) },
            color, tex, gloss, emissive, alpha)
        val radius = profile.maxOf { maxOf(it.rx, it.rz) }
        return add(group, m, x, y, z, rx, ry, rz, sx, sy, sz, radius)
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
        divisions: Int = 18, emissive: Boolean = false
    ): AssetPart {
        val m = model(keyOf("cone", "$radius,$height,$divisions", color, null, false, emissive, 1f), false,
            { mat -> modelBuilder.createCone(radius * 2, height, radius * 2, divisions, mat, attrs) },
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
            { mat -> modelBuilder.createCapsule(radius, totalHeight, 14, mat, attrs) },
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
            rx = theta, rz = phi, divisions = 10, gloss = gloss)
    }

    override fun dispose() {
        ownedModels.forEach { it.dispose() }
        ownedModels.clear()
        modelCache.clear()
        textures.values.forEach { it.dispose() }
        textures.clear()
    }
}
