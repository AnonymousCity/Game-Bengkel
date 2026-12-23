package com.bengkel.life.world.assets

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Vector3

enum class MotorType { MATIC, BEBEK }

data class PengendaraLook(
    val skin: Color,
    val jacket: Color,
    val pants: Color,
    val helmet: Color,
    val backpack: Boolean = false
)

/**
 * Motor matic & bebek khas Indonesia lengkap dengan pengendara berhelm
 * (tangan di setang, kaki di pijakan). Hadap +Z, panjang ±1,9 m.
 * Roda berputar lewat AssetGroup.update(..., wheelSpinDeg).
 */
object MotorAsset {

    /** Tandai part kecil sebagai detail LOD (dilewati dari jauh, v8). */
    private fun detail(part: AssetPart, level: Int = 1): AssetPart {
        part.detailLevel = level
        return part
    }

    private fun wheel(b: AssetBuilder, g: AssetGroup, z: Float, radius: Float, spoked: Boolean) {
        val tire = b.cylinder(g, radius, 0.11f, 0f, radius, z, Palette.TIRE, rz = 90f, divisions = 24)
        tire.spin = true
        val tread = detail(b.cylinder(g, radius * 1.02f, 0.055f, 0f, radius, z, col(0x26282B), rz = 90f, divisions = 24))
        tread.spin = true
        if (spoked) {
            for (i in 0 until 6) {
                val spoke = detail(b.box(g, 0.035f, radius * 1.72f, 0.035f, 0f, radius, z, Palette.CHROME,
                    rx = i * 30f, gloss = true))
                spoke.spin = true
            }
            val hub = detail(b.cylinder(g, 0.055f, 0.13f, 0f, radius, z, Palette.STEEL, rz = 90f, gloss = true))
            hub.spin = true
        } else {
            val rim = b.cylinder(g, radius * 0.58f, 0.12f, 0f, radius, z, Palette.STEEL_DARK, rz = 90f, divisions = 18, gloss = true)
            rim.spin = true
            for (i in 0 until 5) {
                val spoke = detail(b.box(g, 0.13f, radius * 1.05f, 0.07f, 0f, radius, z, Palette.CHROME,
                    rx = i * 72f, gloss = true))
                spoke.spin = true
            }
            val hub = detail(b.cylinder(g, 0.05f, 0.14f, 0f, radius, z, Palette.STEEL, rz = 90f, gloss = true))
            hub.spin = true
        }
        // cakram rem depan
        detail(b.cylinder(g, radius * 0.42f, 0.025f, 0.075f, radius, z, Palette.CHROME, rz = 90f, divisions = 20, gloss = true))
    }

    private fun fender(b: AssetBuilder, g: AssetGroup, z: Float, radius: Float, color: Color, rear: Boolean = false) {
        // spakbor dari 3 segmen mengikuti lengkung roda
        val angles = if (rear) listOf(-38f, -8f, 22f) else listOf(-24f, 4f, 32f)
        for (a in angles) {
            val rad = Math.toRadians(a.toDouble())
            val fy = radius + kotlin.math.cos(rad).toFloat() * (radius + 0.045f)
            val fz = z + kotlin.math.sin(rad).toFloat() * (radius + 0.045f)
            detail(b.box(g, 0.17f, 0.035f, 0.30f, 0f, fy, fz, color, rx = -a, gloss = true))
        }
    }

    fun create(
        b: AssetBuilder,
        type: MotorType,
        bodyColor: Color,
        rider: PengendaraLook?,
        passenger: PengendaraLook? = null,
        topBox: Boolean = false
    ): AssetGroup {
        val g = AssetGroup()
        val matic = type == MotorType.MATIC
        val frontZ = 0.68f
        val rearZ = -0.62f
        val wheelR = if (matic) 0.29f else 0.315f

        wheel(b, g, frontZ, wheelR, spoked = !matic)
        wheel(b, g, rearZ, wheelR, spoked = !matic)
        fender(b, g, frontZ, wheelR, bodyColor)
        fender(b, g, rearZ, wheelR, if (matic) bodyColor else Palette.BLACK, rear = true)

        // garpu depan miring + segitiga setang
        for (side in listOf(-1f, 1f)) {
            b.tube(g, Vector3(side * 0.075f, wheelR, frontZ), Vector3(side * 0.075f, 1.02f, 0.47f),
                0.028f, Palette.CHROME, gloss = true)
            b.tube(g, Vector3(side * 0.075f, 0.42f, frontZ - 0.04f), Vector3(side * 0.075f, 0.78f, 0.54f),
                0.042f, Palette.STEEL_DARK)
        }
        // setang + grip + spion + panel instrumen
        b.tube(g, Vector3(-0.30f, 1.08f, 0.42f), Vector3(0.30f, 1.08f, 0.42f), 0.024f, Palette.STEEL_DARK)
        for (side in listOf(-1f, 1f)) {
            b.tube(g, Vector3(side * 0.24f, 1.08f, 0.42f), Vector3(side * 0.34f, 1.08f, 0.40f), 0.034f, Palette.BLACK)
            detail(b.tube(g, Vector3(side * 0.20f, 1.09f, 0.42f), Vector3(side * 0.30f, 1.30f, 0.40f), 0.014f, Palette.BLACK))
            b.box(g, 0.15f, 0.10f, 0.035f, side * 0.32f, 1.34f, 0.40f, Palette.BLACK, ry = side * -14f)
            detail(b.box(g, 0.13f, 0.08f, 0.02f, side * 0.32f, 1.34f, 0.375f, Palette.GLASS_LIGHT, ry = side * -14f, gloss = true))
            // tuas rem
            detail(b.tube(g, Vector3(side * 0.22f, 1.07f, 0.44f), Vector3(side * 0.30f, 1.04f, 0.52f), 0.011f, Palette.CHROME))
        }
        b.box(g, 0.24f, 0.10f, 0.16f, 0f, 1.10f, 0.45f, Palette.BLACK, rx = 18f)
        detail(b.box(g, 0.17f, 0.05f, 0.02f, 0f, 1.135f, 0.425f, col(0x9AD1E8), rx = 18f, emissive = true))

        if (matic) {
            // tameng kaki depan (leg shield) + dasi + lampu utama
            b.box(g, 0.46f, 0.78f, 0.16f, 0f, 0.68f, 0.52f, bodyColor, rx = 14f, gloss = true)
            b.sphere(g, 0.24f, 0f, 0.98f, 0.50f, bodyColor, sx = 1.0f, sy = 0.85f, sz = 0.72f, gloss = true)
            val headMatic = b.box(g, 0.30f, 0.16f, 0.07f, 0f, 1.00f, 0.63f,
                Palette.HEADLIGHT, rx = 14f, emissive = true, gloss = true, unique = true)
            headMatic.lightKind = 1
            detail(b.box(g, 0.26f, 0.03f, 0.03f, 0f, 1.07f, 0.65f, col(0xDFF4FF), rx = 14f, emissive = true), 2)
            for (side in listOf(-1f, 1f)) {
                detail(b.box(g, 0.10f, 0.09f, 0.06f, side * 0.21f, 0.92f, 0.60f, col(0xF59A23), emissive = true))
                // striping tameng + bodi samping
                detail(b.box(g, 0.03f, 0.09f, 0.55f, side * 0.235f, 0.72f, 0.50f, Palette.WHITE, rx = 14f))
                detail(b.box(g, 0.03f, 0.08f, 0.80f, side * 0.22f, 0.70f, -0.52f, Palette.WHITE, rx = -6f))
                detail(b.box(g, 0.03f, 0.04f, 0.80f, side * 0.22f, 0.60f, -0.52f, Palette.BLACK, rx = -6f), 2)
            }
            // dek pijakan kaki + tunnel tengah
            b.box(g, 0.44f, 0.07f, 0.62f, 0f, 0.30f, 0.12f, Palette.BLACK)
            b.box(g, 0.26f, 0.30f, 0.55f, 0f, 0.45f, -0.02f, bodyColor, gloss = true)
            // bodi belakang + jok panjang + behel
            b.box(g, 0.42f, 0.42f, 0.95f, 0f, 0.62f, -0.52f, bodyColor, rx = -4f, gloss = true)
            b.sphere(g, 0.23f, 0f, 0.66f, -0.92f, bodyColor, sx = 0.92f, sy = 0.95f, sz = 0.8f, gloss = true)
            b.box(g, 0.40f, 0.13f, 1.02f, 0f, 0.88f, -0.48f, Palette.BLACK, rx = -3f)
            b.box(g, 0.36f, 0.06f, 0.30f, 0f, 0.96f, -0.86f, Palette.BLACK, rx = -3f)
            detail(b.tube(g, Vector3(-0.16f, 0.86f, -0.98f), Vector3(0.16f, 0.86f, -0.98f), 0.024f, Palette.CHROME, gloss = true))
            val tailMatic = b.box(g, 0.26f, 0.11f, 0.06f, 0f, 0.72f, -1.06f,
                Palette.TAILLIGHT, emissive = true, unique = true)
            tailMatic.lightKind = 2
            detail(b.box(g, 0.16f, 0.04f, 0.03f, 0f, 0.55f, -1.08f, Palette.TAILLIGHT, emissive = true), 2)
            // knalpot + cover CVT
            b.cylinder(g, 0.075f, 0.62f, 0.24f, 0.34f, -0.55f, Palette.STEEL_DARK, rx = 90f, gloss = true)
            b.cylinder(g, 0.085f, 0.30f, 0.24f, 0.36f, -0.78f, Palette.CHROME, rx = 90f, gloss = true)
            b.box(g, 0.10f, 0.24f, 0.62f, -0.20f, 0.34f, -0.50f, Palette.BLACK)
            // shock belakang
            for (side in listOf(-1f, 1f)) {
                b.tube(g, Vector3(side * 0.17f, wheelR + 0.05f, rearZ), Vector3(side * 0.17f, 0.78f, -0.82f),
                    0.032f, Palette.RED_TOOL, gloss = true)
            }
        } else {
            // bebek: sayap depan, tangki, mesin, jok, knalpot panjang
            b.box(g, 0.40f, 0.62f, 0.13f, 0f, 0.72f, 0.50f, bodyColor, rx = 16f, gloss = true)
            val headBebek = b.box(g, 0.26f, 0.15f, 0.07f, 0f, 1.00f, 0.60f,
                Palette.HEADLIGHT, rx = 16f, emissive = true, gloss = true, unique = true)
            headBebek.lightKind = 1
            detail(b.box(g, 0.22f, 0.03f, 0.03f, 0f, 1.07f, 0.62f, col(0xDFF4FF), rx = 16f, emissive = true), 2)
            for (side in listOf(-1f, 1f)) {
                detail(b.box(g, 0.09f, 0.08f, 0.06f, side * 0.19f, 0.90f, 0.57f, col(0xF59A23), emissive = true))
                // sayap samping + striping
                b.box(g, 0.05f, 0.34f, 0.72f, side * 0.20f, 0.58f, 0.10f, bodyColor, rx = -6f, gloss = true)
                detail(b.box(g, 0.03f, 0.08f, 0.62f, side * 0.235f, 0.62f, 0.10f, Palette.WHITE, rx = -6f))
                detail(b.box(g, 0.03f, 0.07f, 0.40f, side * 0.18f, 0.74f, -0.80f, Palette.WHITE, rx = -8f))
            }
            b.capsule(g, 0.17f, 0.55f, 0f, 0.78f, -0.05f, bodyColor, rx = 90f, sx = 1.05f, gloss = true) // tangki
            b.box(g, 0.36f, 0.12f, 0.95f, 0f, 0.90f, -0.55f, Palette.BLACK, rx = -2f) // jok
            b.box(g, 0.34f, 0.34f, 0.55f, 0f, 0.38f, -0.02f, Palette.STEEL_DARK, gloss = true) // mesin
            for (i in 0 until 4) {
                detail(b.box(g, 0.38f, 0.03f, 0.40f, 0f, 0.30f + i * 0.09f, 0.02f, Palette.BLACK))
            }
            b.cylinder(g, 0.11f, 0.08f, 0.20f, 0.38f, -0.05f, Palette.CHROME, rz = 90f, gloss = true)
            // lengan ayun + rantai + knalpot
            for (side in listOf(-1f, 1f)) {
                b.tube(g, Vector3(side * 0.09f, 0.36f, -0.18f), Vector3(side * 0.09f, wheelR, rearZ), 0.035f, Palette.STEEL_DARK)
                b.tube(g, Vector3(side * 0.16f, wheelR + 0.04f, rearZ), Vector3(side * 0.16f, 0.80f, -0.80f),
                    0.030f, Palette.BLACK)
            }
            b.tube(g, Vector3(0.14f, 0.34f, 0.16f), Vector3(0.20f, 0.30f, -0.45f), 0.038f, Palette.CHROME, gloss = true)
            b.cylinder(g, 0.065f, 0.52f, 0.21f, 0.33f, -0.68f, Palette.CHROME, rx = 93f, gloss = true)
            b.box(g, 0.30f, 0.30f, 0.42f, 0f, 0.68f, -0.82f, bodyColor, rx = -8f, gloss = true)
            val tailBebek = b.box(g, 0.22f, 0.10f, 0.06f, 0f, 0.74f, -1.02f,
                Palette.TAILLIGHT, emissive = true, unique = true)
            tailBebek.lightKind = 2
            detail(b.box(g, 0.14f, 0.04f, 0.03f, 0f, 0.58f, -1.04f, Palette.TAILLIGHT, emissive = true), 2)
            // pijakan kaki lipat
            for (side in listOf(-1f, 1f)) {
                b.box(g, 0.20f, 0.04f, 0.12f, side * 0.26f, 0.34f, -0.05f, Palette.BLACK)
            }
        }

        // box belakang (sebagian motor) + pelindung panas knalpot + jahitan jok
        if (topBox) {
            detail(b.box(g, 0.34f, 0.05f, 0.30f, 0f, 0.98f, -0.92f, Palette.STEEL_DARK))
            b.box(g, 0.44f, 0.36f, 0.40f, 0f, 1.18f, -0.95f, Palette.BLACK, gloss = true)
            detail(b.box(g, 0.46f, 0.07f, 0.42f, 0f, 1.30f, -0.95f, bodyColor, gloss = true))
            detail(b.box(g, 0.30f, 0.06f, 0.03f, 0f, 1.12f, -1.16f, Palette.TAILLIGHT, emissive = true), 2)
        }
        detail(b.box(g, 0.03f, 0.10f, 0.42f, 0.315f, 0.38f, -0.72f, Palette.CHROME, gloss = true), 2)
        detail(b.box(g, 0.30f, 0.02f, 0.04f, 0f, 0.955f, -0.30f, Palette.STEEL_DARK), 2)

        // plat nomor depan & belakang
        detail(b.box(g, 0.30f, 0.11f, 0.02f, 0f, 0.78f, 0.66f, Palette.WHITE, tex = "license_plate.png", rx = 12f, texFit = true))
        detail(b.box(g, 0.30f, 0.11f, 0.02f, 0f, 0.52f, -1.08f, Palette.WHITE, tex = "license_plate.png", texFit = true))
        // standar samping
        detail(b.tube(g, Vector3(-0.14f, 0.34f, -0.18f), Vector3(-0.34f, 0.02f, -0.30f), 0.022f, Palette.STEEL_DARK))

        // Pijakan kaki penumpang (v14: dulu kaki penumpang melayang).
        if (passenger != null) {
            for (side in listOf(-1f, 1f)) {
                detail(b.box(g, 0.18f, 0.04f, 0.12f, side * 0.25f, 0.42f, -0.60f, Palette.BLACK))
            }
        }
        rider?.let { addRider(b, g, it, seatZ = -0.28f, isPassenger = false, matic = matic) }
        passenger?.let { addRider(b, g, it, seatZ = -0.78f, isPassenger = true, matic = matic) }
        // LOD v9: part sangat kecil jadi detail 1, kecuali lampu/roda.
        for (part in g.parts) {
            if (part.detailLevel == 0 && part.radius < 0.22f &&
                part.lightKind == 0 && !part.spin
            ) {
                part.detailLevel = 1
            }
        }
        return g
    }

    /** Titik grip stang (tangan pengendara wajib di sini). */
    fun grip(side: Float): Vector3 = Vector3(side * 0.29f, 1.08f, 0.41f)

    private fun addRider(
        b: AssetBuilder, g: AssetGroup, look: PengendaraLook,
        seatZ: Float, isPassenger: Boolean, matic: Boolean = true
    ) {
        val hipY = 0.98f
        val lean = if (isPassenger) 4f else 12f
        val fabric = "fabric_weave.png"
        fun lp(y: Float, rx: Float, rz: Float, z: Float = 0f) = LathePoint(y, rx, rz, z)
        // pelvis + torso jaket berprofil manusia realistis, condong ke depan
        b.lathe(g, listOf(
            lp(hipY - 0.10f, 0.135f, 0.112f, seatZ),
            lp(hipY - 0.01f, 0.152f, 0.126f, seatZ),
            lp(hipY + 0.07f, 0.146f, 0.120f, seatZ + 0.015f)
        ), 0f, 0f, 0f, look.pants, segments = 18, tex = fabric)
        b.lathe(g, listOf(
            lp(hipY + 0.02f, 0.150f, 0.118f, seatZ + 0.020f),
            lp(hipY + 0.18f, 0.158f, 0.122f, seatZ + 0.055f),
            lp(hipY + 0.36f, 0.176f, 0.132f, seatZ + 0.095f),
            lp(hipY + 0.50f, 0.175f, 0.126f, seatZ + 0.125f),
            lp(hipY + 0.56f, 0.140f, 0.102f, seatZ + 0.145f),
            lp(hipY + 0.62f, 0.070f, 0.060f, seatZ + 0.155f)
        ), 0f, 0f, 0f, look.jacket, segments = 20, tex = fabric)
        for (side in listOf(-1f, 1f)) {
            b.sphere(g, 0.058f, side * 0.195f, hipY + 0.50f, seatZ + 0.135f, look.jacket,
                sx = 1.15f, sy = 0.85f, segW = 14, segH = 10)
        }
        // garis reflektif belakang + ritsleting + kerah
        b.capsule(g, 0.016f, 0.24f, 0f, hipY + 0.34f, seatZ - 0.075f, col(0xB9C25E),
            rx = lean, rz = 90f)
        b.capsule(g, 0.012f, 0.36f, 0f, hipY + 0.36f, seatZ + 0.215f, Palette.STEEL_DARK, rx = lean)
        b.cylinder(g, 0.062f, 0.055f, 0f, hipY + 0.615f, seatZ + 0.155f, look.jacket,
            rx = lean, sz = 0.9f, divisions = 14)
        if (look.backpack) {
            b.lathe(g, listOf(
                lp(hipY + 0.16f, 0.118f, 0.062f, seatZ - 0.150f),
                lp(hipY + 0.36f, 0.128f, 0.070f, seatZ - 0.165f),
                lp(hipY + 0.54f, 0.108f, 0.058f, seatZ - 0.145f)
            ), 0f, 0f, 0f, col(0x3E4A56), segments = 16, tex = fabric)
        }
        // kepala proporsi dewasa + wajah halus + helm
        val headY = hipY + 0.80f
        val headZ = seatZ + 0.185f
        b.cylinder(g, 0.046f, 0.13f, 0f, headY - 0.155f, headZ - 0.015f, look.skin, divisions = 12)
        b.lathe(g, listOf(
            lp(headY - 0.115f, 0.044f, 0.054f, headZ + 0.010f),
            lp(headY - 0.082f, 0.065f, 0.076f, headZ + 0.006f),
            lp(headY - 0.040f, 0.078f, 0.089f, headZ),
            lp(headY + 0.012f, 0.082f, 0.092f, headZ),
            lp(headY + 0.058f, 0.079f, 0.089f, headZ - 0.003f),
            lp(headY + 0.096f, 0.064f, 0.074f, headZ - 0.007f),
            lp(headY + 0.122f, 0.032f, 0.040f, headZ - 0.009f),
            lp(headY + 0.130f, 0.004f, 0.004f, headZ - 0.009f)
        ), 0f, 0f, 0f, look.skin, segments = 20)
        for (side in listOf(-1f, 1f)) {
            b.sphere(g, 0.0135f, side * 0.031f, headY + 0.018f, headZ + 0.084f, Palette.WHITE,
                sx = 1.25f, sy = 0.72f, sz = 0.42f, segW = 12, segH = 8)
            b.sphere(g, 0.0072f, side * 0.031f, headY + 0.018f, headZ + 0.091f, col(0x2A1A10),
                sz = 0.42f, segW = 10, segH = 8)
            b.capsule(g, 0.0038f, 0.026f, side * 0.032f, headY + 0.045f, headZ + 0.086f,
                col(0x2A201A), rz = 90f + side * -7f)
        }
        b.sphere(g, 0.011f, 0f, headY - 0.032f, headZ + 0.094f, look.skin,
            sx = 1.05f, sy = 0.82f, sz = 0.9f, segW = 12, segH = 8)
        b.capsule(g, 0.004f, 0.020f, 0f, headY - 0.068f, headZ + 0.074f, col(0x96604F), rz = 90f)
        // helm mengikuti kepala, visor bening di depan wajah
        b.lathe(g, listOf(
            lp(headY - 0.010f, 0.096f, 0.106f, headZ - 0.012f),
            lp(headY + 0.055f, 0.098f, 0.108f, headZ - 0.014f),
            lp(headY + 0.115f, 0.078f, 0.088f, headZ - 0.016f),
            lp(headY + 0.152f, 0.038f, 0.046f, headZ - 0.016f),
            lp(headY + 0.160f, 0.004f, 0.004f, headZ - 0.016f)
        ), 0f, 0f, 0f, look.helmet, segments = 20, gloss = true)
        b.sphere(g, 0.082f, 0f, headY + 0.018f, headZ + 0.038f, Palette.GLASS_LIGHT,
            sx = 0.92f, sy = 0.72f, sz = 0.78f, gloss = true, alpha = 0.38f, segW = 16, segH = 12)
        b.sphere(g, 0.072f, 0f, headY - 0.108f, headZ + 0.045f, look.helmet,
            sx = 1.02f, sy = 0.48f, sz = 0.82f, gloss = true, segW = 16, segH = 10)

        // lengan ramping natural: bahu -> siku -> grip setang / behel
        for (side in listOf(-1f, 1f)) {
            val shoulder = Vector3(side * 0.205f, hipY + 0.50f, seatZ + 0.135f)
            val elbow: Vector3
            val hand: Vector3
            if (isPassenger) {
                elbow = Vector3(side * 0.255f, hipY + 0.22f, seatZ + 0.02f)
                hand = Vector3(side * 0.16f, 0.90f, -0.96f)
            } else {
                elbow = Vector3(side * 0.275f, hipY + 0.18f, seatZ + 0.34f)
                hand = grip(side).add(0f, 0.01f, 0f)
            }
            b.tube(g, shoulder, elbow, 0.050f, look.jacket)
            b.sphere(g, 0.046f, elbow.x, elbow.y, elbow.z, look.jacket, segW = 12, segH = 10)
            b.tube(g, elbow, hand, 0.040f, look.jacket)
            // Sarung tangan berbentuk tangan menggenggam grip/behel:
            // telapak + empat jari melengkung + jempol, bukan bola.
            val glove = col(0x2A2A2C)
            b.sphere(g, 0.042f, hand.x, hand.y + 0.012f, hand.z - 0.012f, glove,
                sx = 0.95f, sy = 0.78f, sz = 1.25f, segW = 14, segH = 10)
            for (f in 0 until 4) {
                val fx = hand.x + (f - 1.5f) * 0.017f
                b.capsule(g, 0.0095f, 0.045f, fx, hand.y - 0.018f, hand.z + 0.018f,
                    glove, rx = 55f)
                b.capsule(g, 0.0088f, 0.034f, fx, hand.y - 0.040f, hand.z - 0.004f,
                    glove, rx = 115f)
            }
            b.capsule(g, 0.0105f, 0.052f, hand.x - side * 0.038f,
                hand.y - 0.006f, hand.z + 0.020f, glove, rx = 40f, rz = side * 35f)
        }

        // kaki ramping: paha ke depan, lutut, betis ke pijakan, sepatu
        for (side in listOf(-1f, 1f)) {
            val hip = Vector3(side * 0.095f, hipY - 0.03f, seatZ + 0.04f)
            val knee = Vector3(side * 0.185f, 0.72f, seatZ + 0.42f)
            // Kaki tepat di pijakan: dek matic / pijakan lipat bebek /
            // pijakan penumpang (v14, dulu kaki bebek melayang).
            val foot = when {
                isPassenger -> Vector3(side * 0.25f, 0.46f, -0.60f)
                matic -> Vector3(side * 0.20f, 0.36f, 0.16f)
                else -> Vector3(side * 0.26f, 0.38f, -0.05f)
            }
            b.tube(g, hip, knee, 0.070f, look.pants)
            b.sphere(g, 0.060f, knee.x, knee.y, knee.z, look.pants, segW = 12, segH = 10)
            b.tube(g, knee, foot, 0.050f, look.pants)
            b.sphere(g, 0.070f, foot.x, foot.y - 0.015f, foot.z + 0.05f, col(0x33302E),
                sx = 0.62f, sy = 0.42f, sz = 1.85f, segW = 14, segH = 10)
            b.sphere(g, 0.071f, foot.x, foot.y - 0.045f, foot.z + 0.05f, col(0x1E1C1A),
                sx = 0.64f, sy = 0.20f, sz = 1.90f, segW = 14, segH = 8)
        }
    }

    fun riderPresets(): List<PengendaraLook> = listOf(
        PengendaraLook(col(0xB9825E), col(0x44546A), col(0x33373B), col(0x8C4A42)),
        PengendaraLook(col(0x9A6A48), col(0x556B5A), col(0x33373B), col(0xB98A3E), backpack = true),
        PengendaraLook(col(0xC08A64), col(0x8C5A3A), col(0x39434E), col(0x2E3238)),
        PengendaraLook(col(0xA97652), col(0x7D8B6A), col(0x59614F), col(0xB98A8E)),
        PengendaraLook(col(0x8F5F3E), col(0x5A4A5E), col(0x2E3238), col(0x4E6272), backpack = true)
    )
}
