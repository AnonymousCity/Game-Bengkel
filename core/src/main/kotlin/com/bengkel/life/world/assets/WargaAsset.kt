package com.bengkel.life.world.assets

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Vector3
import kotlin.math.PI

enum class WargaStyle { PRIA, PEMUDA_TOPI, BAPAK_PECI, WANITA_HIJAB, IBU, MEKANIK, ANAK }

data class WargaLook(
    val skin: Color,
    val shirt: Color,
    val pants: Color,
    val hair: Color,
    val style: WargaStyle,
    val accent: Color = Palette.ORANGE
)

/**
 * Warga/NPC low-poly detail: wajah, rambut/hijab/topi, lengan & kaki
 * berayun saat jalan (pivot di bahu dan pinggul). Tinggi ±1,72 m, hadap +Z.
 */
object WargaAsset {

    fun create(b: AssetBuilder, look: WargaLook): AssetGroup {
        val g = AssetGroup()
        g.bobAmp = 0.035f
        val skin = look.skin
        val shirt = look.shirt
        val pants = look.pants
        val hair = look.hair

        // ---- Kaki (pivot pinggul y=0.94) + sepatu ----
        for (side in listOf(-1f, 1f)) {
            val phase = if (side < 0) 0f else PI.toFloat()
            val leg = b.capsule(g, 0.085f, 0.78f, side * 0.11f, 0.94f, 0f, pants)
            leg.pivotOffset.set(0f, -0.41f, 0f)
            leg.swingAmp = 26f; leg.swingPhase = phase
            val shoe = b.box(g, 0.13f, 0.09f, 0.29f, side * 0.11f, 0.94f, 0f,
                if (look.style == WargaStyle.MEKANIK) Palette.BLACK else Palette.WHITE)
            shoe.pivotOffset.set(0f, -0.90f, 0.05f)
            shoe.swingAmp = 26f; shoe.swingPhase = phase
            // kaos kaki / ujung celana
            val cuff = b.cylinder(g, 0.095f, 0.10f, side * 0.11f, 0.94f, 0f, pants)
            cuff.pivotOffset.set(0f, -0.78f, 0f)
            cuff.swingAmp = 26f; cuff.swingPhase = phase
        }

        // ---- Pinggul, torso, sabuk ----
        b.sphere(g, 0.20f, 0f, 0.98f, 0f, pants, sx = 1.12f, sy = 0.72f, sz = 0.78f)
        b.capsule(g, 0.215f, 0.55f, 0f, 1.24f, 0f, shirt, sx = 1.14f, sz = 0.74f)
        b.cylinder(g, 0.225f, 0.09f, 0f, 1.02f, 0f, Palette.BLACK, sz = 0.74f, sx = 1.12f)
        // kerah
        b.cylinder(g, 0.115f, 0.07f, 0f, 1.50f, 0f, shirt, sz = 0.85f)
        // kancing / garis tengah kemeja
        if (look.style != WargaStyle.WANITA_HIJAB) {
            b.box(g, 0.035f, 0.40f, 0.02f, 0f, 1.28f, 0.165f, Palette.WHITE)
        }

        when (look.style) {
            WargaStyle.MEKANIK -> {
                // celemek bengkel + kantong + logo dada
                b.box(g, 0.40f, 0.62f, 0.035f, 0f, 1.12f, 0.175f, col(0x2B3A4A))
                b.box(g, 0.30f, 0.16f, 0.045f, 0f, 0.92f, 0.185f, col(0x22303F))
                b.box(g, 0.14f, 0.09f, 0.02f, -0.13f, 1.40f, 0.175f, Palette.ORANGE)
                // kunci pas di kantong
                b.box(g, 0.035f, 0.20f, 0.02f, 0.10f, 1.02f, 0.21f, Palette.CHROME, rz = 14f)
            }
            WargaStyle.WANITA_HIJAB, WargaStyle.IBU -> {
                // rok / tunik panjang
                b.cone(g, 0.30f, 0.62f, 0f, 0.72f, 0f, look.pants)
                // tas selempang
                b.box(g, 0.30f, 0.24f, 0.10f, 0.34f, 1.02f, 0.02f, look.accent, rz = -6f)
                b.box(g, 0.05f, 0.62f, 0.02f, 0.16f, 1.30f, 0.17f, look.accent, rz = 38f)
            }
            WargaStyle.ANAK -> {
                // ransel sekolah
                b.box(g, 0.34f, 0.44f, 0.16f, 0f, 1.24f, -0.24f, look.accent)
                b.box(g, 0.26f, 0.20f, 0.05f, 0f, 1.12f, -0.33f, Palette.WHITE)
            }
            else -> {
                // saku dada
                b.box(g, 0.11f, 0.12f, 0.02f, 0.13f, 1.36f, 0.165f, shirt)
            }
        }

        // ---- Lengan (pivot bahu) : lengan baju + tangan ----
        for (side in listOf(-1f, 1f)) {
            val phase = if (side < 0) PI.toFloat() else 0f
            val sleeve = b.capsule(g, 0.075f, 0.34f, side * 0.295f, 1.44f, 0f, shirt)
            sleeve.pivotOffset.set(side * 0.02f, -0.17f, 0f)
            sleeve.euler.z = side * 7f
            sleeve.swingAmp = 22f; sleeve.swingPhase = phase
            val arm = b.capsule(g, 0.058f, 0.42f, side * 0.295f, 1.44f, 0f, skin)
            arm.pivotOffset.set(side * 0.045f, -0.46f, 0f)
            arm.euler.z = side * 7f
            arm.swingAmp = 22f; arm.swingPhase = phase
            val hand = b.sphere(g, 0.062f, side * 0.295f, 1.44f, 0f, skin, sy = 1.15f)
            hand.pivotOffset.set(side * 0.06f, -0.70f, 0f)
            hand.euler.z = side * 7f
            hand.swingAmp = 22f; hand.swingPhase = phase
        }

        // ---- Leher & kepala ----
        b.cylinder(g, 0.065f, 0.14f, 0f, 1.54f, 0f, skin)
        b.sphere(g, 0.165f, 0f, 1.70f, 0f, skin, sx = 0.92f, sy = 1.10f, sz = 0.98f)
        // telinga, hidung
        b.sphere(g, 0.035f, -0.152f, 1.70f, 0f, skin)
        b.sphere(g, 0.035f, 0.152f, 1.70f, 0f, skin)
        b.sphere(g, 0.032f, 0f, 1.675f, 0.158f, skin, sy = 1.25f)
        // mata, alis, mulut
        for (side in listOf(-1f, 1f)) {
            b.sphere(g, 0.021f, side * 0.058f, 1.725f, 0.148f, Palette.BLACK, sz = 0.55f)
            b.box(g, 0.055f, 0.014f, 0.014f, side * 0.06f, 1.775f, 0.148f, hair, rz = side * -6f)
        }
        b.box(g, 0.062f, 0.016f, 0.014f, 0f, 1.605f, 0.150f, col(0x9C5548))

        // ---- Rambut / penutup kepala per gaya ----
        when (look.style) {
            WargaStyle.WANITA_HIJAB -> {
                val hijab = look.accent
                b.sphere(g, 0.195f, 0f, 1.72f, -0.035f, hijab, sx = 0.98f, sy = 1.12f, sz = 1.02f)
                // drape menutup bahu/dada
                b.cone(g, 0.31f, 0.52f, 0f, 1.34f, -0.02f, hijab)
                b.cylinder(g, 0.20f, 0.30f, 0f, 1.52f, -0.03f, hijab, sz = 0.92f)
            }
            WargaStyle.IBU -> {
                b.sphere(g, 0.175f, 0f, 1.76f, -0.045f, hair, sx = 0.95f, sy = 1.0f, sz = 1.0f)
                b.sphere(g, 0.085f, 0f, 1.80f, -0.17f, hair) // sanggul
                b.box(g, 0.30f, 0.42f, 0.07f, 0f, 1.52f, -0.16f, hair) // rambut belakang
            }
            WargaStyle.BAPAK_PECI -> {
                b.sphere(g, 0.172f, 0f, 1.755f, -0.04f, hair, sx = 0.94f, sy = 0.92f)
                b.cylinder(g, 0.158f, 0.11f, 0f, 1.875f, -0.01f, Palette.BLACK, sz = 1.06f)
                // kumis
                b.box(g, 0.11f, 0.028f, 0.02f, 0f, 1.645f, 0.152f, hair)
            }
            WargaStyle.PEMUDA_TOPI, WargaStyle.MEKANIK -> {
                b.sphere(g, 0.172f, 0f, 1.755f, -0.04f, hair, sx = 0.94f, sy = 0.92f)
                val cap = if (look.style == WargaStyle.MEKANIK) Palette.NAVY else look.accent
                b.sphere(g, 0.175f, 0f, 1.80f, -0.01f, cap, sx = 0.96f, sy = 0.72f)
                b.box(g, 0.20f, 0.025f, 0.17f, 0f, 1.795f, 0.20f, cap, rx = 8f) // lidah topi
            }
            WargaStyle.ANAK -> {
                b.sphere(g, 0.175f, 0f, 1.76f, -0.04f, hair, sx = 0.95f, sy = 0.95f)
                b.box(g, 0.26f, 0.07f, 0.05f, 0f, 1.80f, 0.13f, hair, rx = -10f) // poni
            }
            WargaStyle.PRIA -> {
                b.sphere(g, 0.175f, 0f, 1.765f, -0.045f, hair, sx = 0.94f, sy = 0.95f, sz = 1.0f)
                b.box(g, 0.27f, 0.06f, 0.06f, 0f, 1.815f, 0.115f, hair, rx = -14f)
            }
        }
        return g
    }

    /** Daftar warga siap pakai dengan variasi warna kulit & pakaian. */
    fun presets(): List<WargaLook> = listOf(
        WargaLook(col(0xC68863), col(0x2E6DA4), col(0x333A45), col(0x1E1A17), WargaStyle.PRIA),
        WargaLook(col(0xA96B45), col(0xD94F30), col(0x2C3E50), col(0x141210), WargaStyle.PEMUDA_TOPI, col(0x1F8A70)),
        WargaLook(col(0xB87A52), col(0xE8E3D5), col(0x5B4A36), col(0x3A3632), WargaStyle.BAPAK_PECI),
        WargaLook(col(0xD9A077), col(0x7FB069), col(0x4A6741), col(0x1E1A17), WargaStyle.WANITA_HIJAB, col(0xE8B4C8)),
        WargaLook(col(0xC68863), col(0x8E44AD), col(0x5D3A6E), col(0x241D18), WargaStyle.IBU, col(0xC0392B)),
        WargaLook(col(0x9C6644), col(0xE86A17), col(0x2B3A4A), col(0x141210), WargaStyle.MEKANIK),
        WargaLook(col(0xD9A077), col(0xF2C230), col(0x2E6DA4), col(0x1E1A17), WargaStyle.ANAK, col(0x2E86AB)),
        WargaLook(col(0x8D5A3B), col(0x16A085), col(0x3B3B3B), col(0x100E0C), WargaStyle.WANITA_HIJAB, col(0x2E6DA4))
    )
}
