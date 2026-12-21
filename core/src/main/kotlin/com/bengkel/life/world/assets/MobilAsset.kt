package com.bengkel.life.world.assets

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute

enum class MobilType { SEDAN, MPV, PICKUP, HATCHBACK }

class MobilResult(
    val group: AssetGroup,
    /** Part bodi bercat (material unik, bisa diganti warna servis). */
    val bodyParts: List<AssetPart>
) {
    fun setBodyColor(color: Color) {
        val lighter = Color(
            (color.r * 1.10f).coerceAtMost(1f),
            (color.g * 1.10f).coerceAtMost(1f),
            (color.b * 1.10f).coerceAtMost(1f), 1f
        )
        bodyParts.forEachIndexed { i, part ->
            part.instance.materials.firstOrNull()
                ?.set(ColorAttribute.createDiffuse(if (i % 3 == 2) lighter else color))
        }
    }
}

/**
 * Mobil low-poly detail: bodi berlapis, kaca, lampu, grille, spion,
 * velg berjari-jari yang berputar, plat nomor. Hadap +Z, panjang ±4,3 m.
 */
object MobilAsset {

    /** Tandai part trim kecil sebagai detail LOD (dilewati dari jauh, v8). */
    private fun detail(part: AssetPart, level: Int = 1): AssetPart {
        part.detailLevel = level
        return part
    }

    fun create(
        b: AssetBuilder,
        type: MobilType,
        bodyColor: Color,
        uniqueBody: Boolean = false
    ): MobilResult {
        val g = AssetGroup()
        val bodyParts = mutableListOf<AssetPart>()
        fun body(part: AssetPart): AssetPart { bodyParts.add(part); return part }

        val tall = type == MobilType.MPV
        val cabinH = if (tall) 0.72f else 0.52f
        val cabinY = 0.86f + cabinH * 0.5f
        val roofY = 0.86f + cabinH + 0.05f
        val cabinLen = when (type) {
            MobilType.MPV -> 2.9f
            MobilType.PICKUP -> 1.55f
            MobilType.HATCHBACK -> 2.15f
            MobilType.SEDAN -> 2.05f
        }
        val cabinZ = when (type) {
            MobilType.PICKUP -> 0.95f
            MobilType.MPV -> -0.15f
            else -> -0.25f
        }

        // ---- Sasis & bodi bawah ----
        b.box(g, 1.66f, 0.30f, 4.05f, 0f, 0.34f, 0f, Palette.BLACK) // kolong
        body(b.box(g, 1.80f, 0.54f, 4.32f, 0f, 0.62f, 0f, bodyColor, gloss = true, unique = uniqueBody))
        // bahu bodi (garis pinggang)
        body(b.box(g, 1.84f, 0.16f, 4.10f, 0f, 0.86f, -0.05f, bodyColor, gloss = true, unique = uniqueBody))
        // kap mesin miring & bagasi
        body(b.box(g, 1.70f, 0.10f, 1.15f, 0f, 0.94f, 1.62f, bodyColor, rx = 7f, gloss = true, unique = uniqueBody))
        if (type != MobilType.PICKUP) {
            body(b.box(g, 1.70f, 0.10f, 0.95f, 0f, 0.95f, -1.78f, bodyColor, rx = -5f, gloss = true, unique = uniqueBody))
        }
        // bemper depan/belakang + lis
        b.box(g, 1.84f, 0.34f, 0.28f, 0f, 0.48f, 2.18f, Palette.STEEL_DARK)
        b.box(g, 1.84f, 0.34f, 0.28f, 0f, 0.48f, -2.18f, Palette.STEEL_DARK)
        detail(b.box(g, 1.70f, 0.07f, 0.06f, 0f, 0.66f, 2.31f, Palette.CHROME, gloss = true))

        // ---- Kabin: kaca, pilar, atap ----
        b.box(g, 1.62f, cabinH, cabinLen, 0f, cabinY, cabinZ, Palette.GLASS, gloss = true)
        // kaca depan miring (lapisan terang)
        b.box(g, 1.46f, 0.04f, cabinH * 0.92f, 0f, cabinY + 0.01f, cabinZ + cabinLen * 0.5f + 0.045f,
            Palette.GLASS_LIGHT, rx = 30f, gloss = true)
        if (type != MobilType.PICKUP) {
            b.box(g, 1.46f, 0.04f, cabinH * 0.85f, 0f, cabinY + 0.01f, cabinZ - cabinLen * 0.5f - 0.04f,
                Palette.GLASS_LIGHT, rx = -28f, gloss = true)
        }
        body(b.box(g, 1.68f, 0.10f, cabinLen * 0.92f, 0f, roofY, cabinZ - 0.05f, bodyColor, gloss = true, unique = uniqueBody))
        // pilar A/B/C
        for (side in listOf(-1f, 1f)) {
            body(b.box(g, 0.09f, cabinH, 0.10f, side * 0.80f, cabinY, cabinZ + cabinLen * 0.46f, bodyColor, rx = 18f, unique = uniqueBody))
            body(b.box(g, 0.09f, cabinH, 0.10f, side * 0.80f, cabinY, cabinZ - cabinLen * 0.46f, bodyColor, rx = -14f, unique = uniqueBody))
            detail(b.box(g, 0.07f, cabinH, 0.08f, side * 0.815f, cabinY, cabinZ, Palette.BLACK))
            // lis jendela bawah
            detail(b.box(g, 0.04f, 0.05f, cabinLen, side * 0.83f, 0.90f, cabinZ, Palette.CHROME, gloss = true))
        }
        // wiper
        detail(b.box(g, 0.55f, 0.025f, 0.04f, -0.38f, cabinY - cabinH * 0.28f, cabinZ + cabinLen * 0.5f + 0.30f, Palette.BLACK, rz = 4f))
        detail(b.box(g, 0.55f, 0.025f, 0.04f, 0.38f, cabinY - cabinH * 0.28f, cabinZ + cabinLen * 0.5f + 0.30f, Palette.BLACK, rz = -4f))
        // antena sirip hiu
        detail(b.cone(g, 0.07f, 0.16f, 0f, roofY + 0.10f, cabinZ - cabinLen * 0.38f, Palette.BLACK), 2)

        // ---- Bak pickup + muatan ----
        if (type == MobilType.PICKUP) {
            val bedZ = -1.25f
            for (side in listOf(-1f, 1f)) {
                body(b.box(g, 0.08f, 0.52f, 1.95f, side * 0.86f, 0.95f, bedZ, bodyColor, gloss = true, unique = uniqueBody))
            }
            body(b.box(g, 1.80f, 0.52f, 0.08f, 0f, 0.95f, -2.20f, bodyColor, gloss = true, unique = uniqueBody))
            b.box(g, 1.66f, 0.06f, 1.90f, 0f, 0.72f, bedZ, Palette.STEEL_DARK)
            // muatan: peti kayu + drum + karung semen
            b.box(g, 0.72f, 0.55f, 0.72f, -0.42f, 1.02f, -1.75f, Palette.WOOD, tex = "wood_planks.png")
            b.cylinder(g, 0.27f, 0.80f, 0.45f, 1.12f, -1.80f, Palette.BLUE_LIFT, gloss = true)
            b.box(g, 0.62f, 0.20f, 0.42f, 0.10f, 0.86f, -0.85f, Palette.WHITE, tex = "cement_bag.png", ry = 8f, texFit = true)
            b.box(g, 0.62f, 0.20f, 0.42f, 0.08f, 1.06f, -0.87f, Palette.WHITE, tex = "cement_bag.png", ry = -5f, texFit = true)
        }

        // ---- Wajah depan: grille, lampu, plat ----
        b.box(g, 1.05f, 0.26f, 0.07f, 0f, 0.72f, 2.17f, Palette.BLACK)
        for (i in 0..2) {
            detail(b.box(g, 0.98f, 0.035f, 0.03f, 0f, 0.63f + i * 0.09f, 2.21f, Palette.CHROME, gloss = true))
        }
        detail(b.cylinder(g, 0.075f, 0.04f, 0f, 0.72f, 2.22f, Palette.CHROME, rx = 90f, gloss = true))
        for (side in listOf(-1f, 1f)) {
            // lampu utama (unik + lightKind 1: menyala malam) + DRL + sein + fog lamp
            val head = b.box(g, 0.42f, 0.17f, 0.08f, side * 0.66f, 0.76f, 2.16f,
                Palette.HEADLIGHT, emissive = true, gloss = true, unique = true)
            head.lightKind = 1
            detail(b.box(g, 0.40f, 0.035f, 0.03f, side * 0.66f, 0.83f, 2.21f, col(0xDFF4FF), emissive = true), 2)
            detail(b.box(g, 0.14f, 0.17f, 0.08f, side * 0.86f, 0.76f, 2.13f, col(0xF59A23), emissive = true))
            detail(b.cylinder(g, 0.07f, 0.05f, side * 0.62f, 0.42f, 2.33f, Palette.HEADLIGHT, rx = 90f, emissive = true))
            // lampu belakang (unik + lightKind 2) + reflektor bemper
            val tail = b.box(g, 0.46f, 0.16f, 0.08f, side * 0.62f, 0.78f, -2.17f,
                Palette.TAILLIGHT, emissive = true, gloss = true, unique = true)
            tail.lightKind = 2
            detail(b.box(g, 0.20f, 0.07f, 0.08f, side * 0.62f, 0.64f, -2.17f, Palette.WHITE, emissive = true))
            detail(b.box(g, 0.30f, 0.05f, 0.03f, side * 0.68f, 0.40f, -2.33f, Palette.TAILLIGHT, emissive = true), 2)
            detail(b.box(g, 0.05f, 0.06f, 0.22f, side * 0.93f, 0.72f, 1.95f, col(0xF59A23), emissive = true), 2)
        }
        detail(b.box(g, 0.56f, 0.18f, 0.03f, 0f, 0.46f, 2.34f, Palette.WHITE, tex = "license_plate.png", texFit = true))
        detail(b.box(g, 0.56f, 0.18f, 0.03f, 0f, 0.52f, -2.34f, Palette.WHITE, tex = "license_plate.png", texFit = true))
        // knalpot
        detail(b.cylinder(g, 0.045f, 0.30f, 0.58f, 0.28f, -2.28f, Palette.CHROME, rx = 90f, gloss = true))

        // ---- Pintu: garis, gagang, spion, lis samping ----
        for (side in listOf(-1f, 1f)) {
            detail(b.box(g, 0.03f, 0.05f, 3.6f, side * 0.915f, 0.52f, 0f, Palette.BLACK))
            detail(b.box(g, 0.025f, 0.035f, 3.4f, side * 0.925f, 0.74f, 0f, Palette.CHROME, gloss = true))
            for (dz in listOf(1.05f, 0.05f, -0.95f)) {
                if (type == MobilType.PICKUP && dz < 0.4f) continue
                detail(b.box(g, 0.025f, 0.52f, 0.035f, side * 0.915f, 0.62f, dz + cabinZ * 0.35f, Palette.BLACK))
            }
            for (dz in listOf(0.55f, -0.75f)) {
                if (type == MobilType.PICKUP && dz < 0) continue
                detail(b.box(g, 0.04f, 0.045f, 0.24f, side * 0.92f, 0.80f, dz + cabinZ * 0.4f, Palette.BLACK))
            }
            // spion
            detail(b.box(g, 0.16f, 0.04f, 0.05f, side * 0.94f, 1.02f, cabinZ + cabinLen * 0.42f, Palette.BLACK))
            body(detail(b.box(g, 0.09f, 0.17f, 0.24f, side * 1.02f, 1.04f, cabinZ + cabinLen * 0.42f, bodyColor, gloss = true, unique = uniqueBody)))
            detail(b.box(g, 0.03f, 0.14f, 0.20f, side * 1.07f, 1.04f, cabinZ + cabinLen * 0.42f, Palette.GLASS_LIGHT, gloss = true))
        }

        // ---- Detail skin v9: garis bodi, skirt, roof rail/spoiler, mudflap ----
        for (side in listOf(-1f, 1f)) {
            // garis karakter bodi miring + lis bawah pintu (side skirt)
            detail(b.box(g, 0.025f, 0.045f, 3.3f, side * 0.925f, 0.66f, -0.1f, Palette.BLACK, rx = 2f))
            detail(b.box(g, 0.06f, 0.14f, 2.5f, side * 0.90f, 0.30f, 0f, Palette.STEEL_DARK))
            // lengkung roda (trim fender)
            for (wz in listOf(1.42f, -1.42f)) {
                detail(b.cylinder(g, 0.46f, 0.05f, side * 0.90f, 0.38f, wz, Palette.BLACK, rz = 90f, divisions = 18))
                detail(b.box(g, 0.04f, 0.22f, 0.30f, side * 0.84f, 0.16f, wz - 0.48f, Palette.BLACK), 2)
            }
            // indikator spion
            detail(b.box(g, 0.03f, 0.035f, 0.18f, side * 1.07f, 0.98f, cabinZ + cabinLen * 0.42f,
                col(0xF59A23), emissive = true), 2)
        }
        if (type == MobilType.MPV) {
            for (side in listOf(-1f, 1f)) {
                detail(b.box(g, 0.06f, 0.06f, cabinLen * 0.8f, side * 0.62f, roofY + 0.10f, cabinZ, Palette.STEEL_DARK))
            }
        }
        if (type == MobilType.HATCHBACK || type == MobilType.SEDAN) {
            detail(b.box(g, 1.45f, 0.05f, 0.28f, 0f, roofY + 0.06f, cabinZ - cabinLen * 0.52f,
                Palette.BLACK, rx = -10f))
        }
        // ujung knalpot krom kedua + diffuser belakang
        detail(b.cylinder(g, 0.04f, 0.22f, -0.58f, 0.28f, -2.30f, Palette.CHROME, rx = 90f, gloss = true), 2)
        detail(b.box(g, 1.35f, 0.16f, 0.06f, 0f, 0.30f, -2.32f, Palette.BLACK))

        // ---- Roda: ban, velg, jari-jari berputar ----
        for (side in listOf(-1f, 1f)) {
            for (wz in listOf(1.42f, -1.42f)) {
                val wx = side * 0.82f
                // ruang roda gelap
                b.cylinder(g, 0.42f, 0.16f, side * 0.78f, 0.36f, wz, Palette.BLACK, rz = 90f)
                val tire = b.cylinder(g, 0.345f, 0.24f, wx, 0.345f, wz, Palette.TIRE, rz = 90f, divisions = 24)
                tire.spin = true
                // alur ban: cincin tipis
                val tread = detail(b.cylinder(g, 0.352f, 0.10f, wx, 0.345f, wz, col(0x26282B), rz = 90f, divisions = 24))
                tread.spin = true
                val rim = b.cylinder(g, 0.20f, 0.26f, wx, 0.345f, wz, Palette.CHROME, rz = 90f, divisions = 20, gloss = true)
                rim.spin = true
                for (i in 0 until 5) {
                    val spoke = detail(b.box(g, 0.20f, 0.31f, 0.07f, wx, 0.345f, wz, Palette.STEEL_DARK,
                        rx = i * 72f))
                    spoke.spin = true
                }
                val hub = detail(b.cylinder(g, 0.065f, 0.29f, wx, 0.345f, wz, Palette.STEEL, rz = 90f, gloss = true))
                hub.spin = true
            }
        }
        // LOD v9: part kecil non-inti jadi detail 1 (dilewati >jarak
        // detail), kecuali lampu (menyala malam) dan roda berputar.
        for (part in g.parts) {
            if (part.detailLevel == 0 && part.radius < 0.55f &&
                part.lightKind == 0 && !part.spin
            ) {
                part.detailLevel = 1
            }
        }
        return MobilResult(g, bodyParts)
    }
}
