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

    private fun wheel(b: AssetBuilder, g: AssetGroup, z: Float, radius: Float, spoked: Boolean) {
        val tire = b.cylinder(g, radius, 0.11f, 0f, radius, z, Palette.TIRE, rz = 90f, divisions = 24)
        tire.spin = true
        val tread = b.cylinder(g, radius * 1.02f, 0.055f, 0f, radius, z, col(0x26282B), rz = 90f, divisions = 24)
        tread.spin = true
        if (spoked) {
            for (i in 0 until 6) {
                val spoke = b.box(g, 0.035f, radius * 1.72f, 0.035f, 0f, radius, z, Palette.CHROME,
                    rx = i * 30f, gloss = true)
                spoke.spin = true
            }
            val hub = b.cylinder(g, 0.055f, 0.13f, 0f, radius, z, Palette.STEEL, rz = 90f, gloss = true)
            hub.spin = true
        } else {
            val rim = b.cylinder(g, radius * 0.58f, 0.12f, 0f, radius, z, Palette.STEEL_DARK, rz = 90f, divisions = 18, gloss = true)
            rim.spin = true
            for (i in 0 until 5) {
                val spoke = b.box(g, 0.13f, radius * 1.05f, 0.07f, 0f, radius, z, Palette.CHROME,
                    rx = i * 72f, gloss = true)
                spoke.spin = true
            }
            val hub = b.cylinder(g, 0.05f, 0.14f, 0f, radius, z, Palette.STEEL, rz = 90f, gloss = true)
            hub.spin = true
        }
        // cakram rem depan
        b.cylinder(g, radius * 0.42f, 0.025f, 0.075f, radius, z, Palette.CHROME, rz = 90f, divisions = 20, gloss = true)
    }

    private fun fender(b: AssetBuilder, g: AssetGroup, z: Float, radius: Float, color: Color, rear: Boolean = false) {
        // spakbor dari 3 segmen mengikuti lengkung roda
        val angles = if (rear) listOf(-38f, -8f, 22f) else listOf(-24f, 4f, 32f)
        for (a in angles) {
            val rad = Math.toRadians(a.toDouble())
            val fy = radius + kotlin.math.cos(rad).toFloat() * (radius + 0.045f)
            val fz = z + kotlin.math.sin(rad).toFloat() * (radius + 0.045f)
            b.box(g, 0.17f, 0.035f, 0.30f, 0f, fy, fz, color, rx = -a, gloss = true)
        }
    }

    fun create(
        b: AssetBuilder,
        type: MotorType,
        bodyColor: Color,
        rider: PengendaraLook?,
        passenger: PengendaraLook? = null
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
            b.tube(g, Vector3(side * 0.20f, 1.09f, 0.42f), Vector3(side * 0.30f, 1.30f, 0.40f), 0.014f, Palette.BLACK)
            b.box(g, 0.15f, 0.10f, 0.035f, side * 0.32f, 1.34f, 0.40f, Palette.BLACK, ry = side * -14f)
            b.box(g, 0.13f, 0.08f, 0.02f, side * 0.32f, 1.34f, 0.375f, Palette.GLASS_LIGHT, ry = side * -14f, gloss = true)
            // tuas rem
            b.tube(g, Vector3(side * 0.22f, 1.07f, 0.44f), Vector3(side * 0.30f, 1.04f, 0.52f), 0.011f, Palette.CHROME)
        }
        b.box(g, 0.24f, 0.10f, 0.16f, 0f, 1.10f, 0.45f, Palette.BLACK, rx = 18f)
        b.box(g, 0.17f, 0.05f, 0.02f, 0f, 1.135f, 0.425f, col(0x9AD1E8), rx = 18f, emissive = true)

        if (matic) {
            // tameng kaki depan (leg shield) + dasi + lampu utama
            b.box(g, 0.46f, 0.78f, 0.16f, 0f, 0.68f, 0.52f, bodyColor, rx = 14f, gloss = true)
            b.sphere(g, 0.24f, 0f, 0.98f, 0.50f, bodyColor, sx = 1.0f, sy = 0.85f, sz = 0.72f, gloss = true)
            b.box(g, 0.30f, 0.16f, 0.07f, 0f, 1.00f, 0.63f, Palette.HEADLIGHT, rx = 14f, emissive = true, gloss = true)
            for (side in listOf(-1f, 1f)) {
                b.box(g, 0.10f, 0.09f, 0.06f, side * 0.21f, 0.92f, 0.60f, col(0xF59A23), emissive = true)
            }
            // dek pijakan kaki + tunnel tengah
            b.box(g, 0.44f, 0.07f, 0.62f, 0f, 0.30f, 0.12f, Palette.BLACK)
            b.box(g, 0.26f, 0.30f, 0.55f, 0f, 0.45f, -0.02f, bodyColor, gloss = true)
            // bodi belakang + jok panjang + behel
            b.box(g, 0.42f, 0.42f, 0.95f, 0f, 0.62f, -0.52f, bodyColor, rx = -4f, gloss = true)
            b.sphere(g, 0.23f, 0f, 0.66f, -0.92f, bodyColor, sx = 0.92f, sy = 0.95f, sz = 0.8f, gloss = true)
            b.box(g, 0.40f, 0.13f, 1.02f, 0f, 0.88f, -0.48f, Palette.BLACK, rx = -3f)
            b.box(g, 0.36f, 0.06f, 0.30f, 0f, 0.96f, -0.86f, Palette.BLACK, rx = -3f)
            b.tube(g, Vector3(-0.16f, 0.86f, -0.98f), Vector3(0.16f, 0.86f, -0.98f), 0.024f, Palette.CHROME, gloss = true)
            b.box(g, 0.26f, 0.11f, 0.06f, 0f, 0.72f, -1.06f, Palette.TAILLIGHT, emissive = true)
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
            b.box(g, 0.26f, 0.15f, 0.07f, 0f, 1.00f, 0.60f, Palette.HEADLIGHT, rx = 16f, emissive = true, gloss = true)
            for (side in listOf(-1f, 1f)) {
                b.box(g, 0.09f, 0.08f, 0.06f, side * 0.19f, 0.90f, 0.57f, col(0xF59A23), emissive = true)
                // sayap samping
                b.box(g, 0.05f, 0.34f, 0.72f, side * 0.20f, 0.58f, 0.10f, bodyColor, rx = -6f, gloss = true)
            }
            b.capsule(g, 0.17f, 0.55f, 0f, 0.78f, -0.05f, bodyColor, rx = 90f, sx = 1.05f, gloss = true) // tangki
            b.box(g, 0.36f, 0.12f, 0.95f, 0f, 0.90f, -0.55f, Palette.BLACK, rx = -2f) // jok
            b.box(g, 0.34f, 0.34f, 0.55f, 0f, 0.38f, -0.02f, Palette.STEEL_DARK, gloss = true) // mesin
            for (i in 0 until 4) {
                b.box(g, 0.38f, 0.03f, 0.40f, 0f, 0.30f + i * 0.09f, 0.02f, Palette.BLACK)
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
            b.box(g, 0.22f, 0.10f, 0.06f, 0f, 0.74f, -1.02f, Palette.TAILLIGHT, emissive = true)
            // pijakan kaki lipat
            for (side in listOf(-1f, 1f)) {
                b.box(g, 0.20f, 0.04f, 0.12f, side * 0.26f, 0.34f, -0.05f, Palette.BLACK)
            }
        }

        // plat nomor depan & belakang
        b.box(g, 0.30f, 0.11f, 0.02f, 0f, 0.78f, 0.66f, Palette.WHITE, tex = "license_plate.png", rx = 12f, texFit = true)
        b.box(g, 0.30f, 0.11f, 0.02f, 0f, 0.52f, -1.08f, Palette.WHITE, tex = "license_plate.png", texFit = true)
        // standar samping
        b.tube(g, Vector3(-0.14f, 0.34f, -0.18f), Vector3(-0.34f, 0.02f, -0.30f), 0.022f, Palette.STEEL_DARK)

        rider?.let { addRider(b, g, it, seatZ = -0.28f, isPassenger = false) }
        passenger?.let { addRider(b, g, it, seatZ = -0.78f, isPassenger = true) }
        return g
    }

    private fun addRider(
        b: AssetBuilder, g: AssetGroup, look: PengendaraLook,
        seatZ: Float, isPassenger: Boolean
    ) {
        val hipY = 0.98f
        val lean = if (isPassenger) 4f else 13f
        // pinggul & torso jaket condong ke depan
        b.sphere(g, 0.19f, 0f, hipY, seatZ, look.pants, sx = 1.05f, sy = 0.75f, sz = 0.85f)
        b.capsule(g, 0.20f, 0.52f, 0f, hipY + 0.34f, seatZ + 0.07f, look.jacket,
            rx = lean, sx = 1.12f, sz = 0.78f)
        // garis reflektif jaket
        b.box(g, 0.34f, 0.05f, 0.03f, 0f, hipY + 0.30f, seatZ - 0.115f, col(0xC8D64A), rx = lean, emissive = true)
        if (look.backpack) {
            b.box(g, 0.36f, 0.46f, 0.18f, 0f, hipY + 0.38f, seatZ - 0.24f, Palette.NAVY, rx = lean)
            b.box(g, 0.28f, 0.20f, 0.05f, 0f, hipY + 0.28f, seatZ - 0.34f, Palette.ORANGE, rx = lean)
        }
        // kepala + helm + visor
        val headY = hipY + 0.78f
        val headZ = seatZ + 0.16f
        b.sphere(g, 0.145f, 0f, headY, headZ, look.skin, sx = 0.92f, sy = 1.05f)
        b.sphere(g, 0.175f, 0f, headY + 0.035f, headZ - 0.02f, look.helmet, sx = 0.98f, sy = 1.02f, sz = 1.08f, gloss = true)
        b.box(g, 0.20f, 0.045f, 0.30f, 0f, headY + 0.155f, headZ - 0.02f, Palette.WHITE, gloss = true) // strip helm
        // visor gelap di depan wajah
        b.sphere(g, 0.155f, 0f, headY + 0.01f, headZ + 0.055f, Palette.GLASS, sx = 0.88f, sy = 0.72f, sz = 0.82f, gloss = true)
        b.box(g, 0.24f, 0.07f, 0.16f, 0f, headY - 0.115f, headZ + 0.06f, look.helmet, gloss = true) // dagu helm

        // lengan: bahu -> siku -> grip setang (penumpang pegang behel/pinggang)
        for (side in listOf(-1f, 1f)) {
            val shoulder = Vector3(side * 0.24f, hipY + 0.52f, seatZ + 0.12f)
            val elbow: Vector3
            val hand: Vector3
            if (isPassenger) {
                elbow = Vector3(side * 0.32f, hipY + 0.22f, seatZ + 0.02f)
                hand = Vector3(side * 0.17f, 0.90f, -0.96f)
            } else {
                elbow = Vector3(side * 0.34f, hipY + 0.18f, seatZ + 0.34f)
                hand = Vector3(side * 0.29f, 1.09f, 0.41f)
            }
            b.tube(g, shoulder, elbow, 0.068f, look.jacket)
            b.tube(g, elbow, hand, 0.055f, look.jacket)
            b.sphere(g, 0.058f, hand.x, hand.y, hand.z, look.skin)
        }

        // kaki: paha ke depan, betis turun ke pijakan
        for (side in listOf(-1f, 1f)) {
            val hip = Vector3(side * 0.14f, hipY - 0.04f, seatZ + 0.05f)
            val knee = Vector3(side * 0.24f, 0.72f, seatZ + 0.42f)
            val foot = if (isPassenger) {
                Vector3(side * 0.27f, 0.46f, seatZ + 0.18f)
            } else {
                Vector3(side * 0.21f, 0.36f, 0.16f)
            }
            b.tube(g, hip, knee, 0.085f, look.pants)
            b.tube(g, knee, foot, 0.065f, look.pants)
            b.box(g, 0.11f, 0.08f, 0.27f, foot.x, foot.y - 0.02f, foot.z + 0.05f, Palette.BLACK)
        }
    }

    fun riderPresets(): List<PengendaraLook> = listOf(
        PengendaraLook(col(0xC68863), col(0x1F3A5F), col(0x2C3E50), col(0xC0392B)),
        PengendaraLook(col(0xA96B45), col(0x2E7D4F), col(0x333A45), col(0xF2C230), backpack = true),
        PengendaraLook(col(0xD9A077), col(0xE86A17), col(0x2B3A4A), col(0x22262B)),
        PengendaraLook(col(0xB87A52), col(0x7FB069), col(0x4A6741), col(0xE8B4C8)),
        PengendaraLook(col(0x9C6644), col(0x5B2C6F), col(0x22262B), col(0x2E6DA4), backpack = true)
    )
}
