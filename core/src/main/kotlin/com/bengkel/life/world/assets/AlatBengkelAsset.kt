package com.bengkel.life.world.assets

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Vector3

/**
 * Alat-alat bengkel detail. Semua fungsi mengembalikan [AssetGroup]
 * yang tinggal di-place() oleh dunia. Hadap lokal +Z.
 */
object AlatBengkelAsset {

    /** Meja kerja mekanik: kayu, laci, ragum, perkakas di atas, pegboard. */
    fun mejaKerja(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        // rangka & kaki baja
        for (sx in listOf(-1.55f, 1.55f)) for (sz in listOf(-0.45f, 0.45f)) {
            b.box(g, 0.09f, 0.92f, 0.09f, sx, 0.46f, sz, Palette.STEEL_DARK)
        }
        b.box(g, 3.30f, 0.08f, 0.95f, 0f, 0.18f, 0f, Palette.STEEL_DARK) // rak bawah
        // daun meja kayu
        b.box(g, 3.50f, 0.10f, 1.15f, 0f, 0.97f, 0f, Palette.WHITE, tex = "wood_planks.png")
        // unit laci kiri
        b.box(g, 0.95f, 0.78f, 0.95f, -1.18f, 0.53f, 0f, Palette.RED_TOOL, gloss = true)
        for (i in 0 until 3) {
            b.box(g, 0.82f, 0.19f, 0.04f, -1.18f, 0.30f + i * 0.24f, 0.49f, col(0x9E211A), gloss = true)
            b.box(g, 0.40f, 0.035f, 0.04f, -1.18f, 0.30f + i * 0.24f, 0.52f, Palette.CHROME, gloss = true)
        }
        // pegboard belakang + perkakas gantung
        b.box(g, 3.50f, 1.15f, 0.06f, 0f, 1.62f, -0.55f, Palette.WHITE, tex = "pegboard.png")
        b.box(g, 3.56f, 0.07f, 0.09f, 0f, 2.22f, -0.55f, Palette.WOOD_DARK)
        val toolXs = listOf(-1.45f, -1.05f, -0.62f, -0.20f, 0.25f, 0.68f, 1.10f, 1.48f)
        toolXs.forEachIndexed { i, tx ->
            when (i % 4) {
                0 -> { // kunci ring
                    b.box(g, 0.055f, 0.42f, 0.03f, tx, 1.72f, -0.50f, Palette.CHROME, gloss = true)
                    b.cylinder(g, 0.075f, 0.035f, tx, 1.97f, -0.50f, Palette.CHROME, rx = 90f, gloss = true)
                    b.cylinder(g, 0.055f, 0.035f, tx, 1.48f, -0.50f, Palette.CHROME, rx = 90f, gloss = true)
                }
                1 -> { // obeng
                    b.cylinder(g, 0.045f, 0.20f, tx, 1.88f, -0.50f, Palette.RED_TOOL)
                    b.cylinder(g, 0.016f, 0.30f, tx, 1.62f, -0.50f, Palette.CHROME)
                }
                2 -> { // tang
                    b.box(g, 0.05f, 0.26f, 0.035f, tx - 0.045f, 1.66f, -0.50f, Palette.ORANGE, rz = 10f)
                    b.box(g, 0.05f, 0.26f, 0.035f, tx + 0.045f, 1.66f, -0.50f, Palette.ORANGE, rz = -10f)
                    b.box(g, 0.09f, 0.16f, 0.04f, tx, 1.92f, -0.50f, Palette.STEEL, gloss = true)
                }
                else -> { // kunci pas
                    b.box(g, 0.06f, 0.40f, 0.03f, tx, 1.72f, -0.50f, Palette.STEEL, gloss = true, rz = 6f)
                    b.box(g, 0.13f, 0.13f, 0.035f, tx + 0.02f, 1.95f, -0.50f, Palette.STEEL, gloss = true, rz = 30f)
                }
            }
        }
        // ragum (vise) di ujung kanan meja
        b.box(g, 0.34f, 0.12f, 0.30f, 1.38f, 1.08f, 0.28f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 0.10f, 0.26f, 0.30f, 1.24f, 1.24f, 0.28f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 0.10f, 0.26f, 0.30f, 1.52f, 1.24f, 0.28f, Palette.STEEL_DARK, gloss = true)
        b.cylinder(g, 0.028f, 0.44f, 1.62f, 1.16f, 0.28f, Palette.CHROME, rz = 90f)
        b.sphere(g, 0.045f, 1.84f, 1.16f, 0.28f, Palette.BLACK)
        // perkakas & botol oli di atas meja
        b.box(g, 0.05f, 0.03f, 0.42f, 0.35f, 1.04f, 0.30f, Palette.CHROME, ry = 24f, gloss = true) // kunci
        b.cylinder(g, 0.035f, 0.34f, 0.72f, 1.05f, 0.18f, Palette.RED_TOOL, rx = 90f, rz = 20f) // obeng rebah
        b.box(g, 0.30f, 0.05f, 0.06f, -0.25f, 1.05f, 0.34f, Palette.WOOD, ry = -18f) // palu gagang
        b.box(g, 0.09f, 0.09f, 0.16f, -0.38f, 1.06f, 0.42f, Palette.STEEL_DARK, ry = -18f)
        for ((i, c) in listOf(Palette.ORANGE, Palette.BLUE_LIFT, Palette.RED_TOOL).withIndex()) {
            val bx = -0.75f + i * 0.24f
            b.cylinder(g, 0.075f, 0.26f, bx, 1.15f, -0.32f, c, gloss = true)
            b.cylinder(g, 0.035f, 0.09f, bx, 1.32f, -0.32f, Palette.BLACK)
            b.cylinder(g, 0.077f, 0.10f, bx, 1.13f, -0.32f, Palette.WHITE)
        }
        // aki + lap
        b.box(g, 0.34f, 0.24f, 0.22f, 0.95f, 1.14f, -0.30f, Palette.BLACK)
        b.box(g, 0.36f, 0.05f, 0.24f, 0.95f, 1.28f, -0.30f, Palette.STEEL_DARK)
        b.box(g, 0.34f, 0.025f, 0.28f, 0.05f, 1.035f, -0.05f, col(0x7A8B99), ry = 12f)
        // kotak perkakas di rak bawah
        b.box(g, 0.70f, 0.34f, 0.36f, 0.9f, 0.39f, 0f, Palette.RED_TOOL, gloss = true)
        b.box(g, 0.40f, 0.05f, 0.06f, 0.9f, 0.59f, 0f, Palette.BLACK)
        return g
    }

    /** Rak suku cadang 4 tingkat: dus, botol, cakram rem, shockbreaker. */
    fun rakSukuCadang(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-1.45f, 1.45f)) for (sz in listOf(-0.42f, 0.42f)) {
            b.box(g, 0.09f, 2.40f, 0.09f, sx, 1.20f, sz, Palette.BLUE_LIFT, gloss = true)
        }
        val boxColors = listOf(col(0xC9A227), col(0x2E6DA4), col(0xB3271E), col(0x3E7C4F), col(0xE86A17))
        for (level in 0 until 4) {
            val y = 0.28f + level * 0.58f
            b.box(g, 3.05f, 0.06f, 0.95f, 0f, y, 0f, Palette.STEEL)
            when (level) {
                0 -> { // dus besar + ban kecil
                    for (i in 0 until 3) {
                        b.box(g, 0.78f, 0.46f, 0.70f, -1.0f + i * 0.92f, y + 0.26f, 0f,
                            col(0xB98D5E), ry = (i - 1) * 3f)
                        b.box(g, 0.50f, 0.22f, 0.03f, -1.0f + i * 0.92f, y + 0.28f, 0.36f, Palette.WHITE)
                    }
                }
                1 -> { // botol oli berjajar
                    for (i in 0 until 8) {
                        val c = boxColors[i % boxColors.size]
                        val bx = -1.28f + i * 0.36f
                        b.cylinder(g, 0.105f, 0.34f, bx, y + 0.20f, 0.10f, c, gloss = true)
                        b.cylinder(g, 0.05f, 0.10f, bx, y + 0.42f, 0.10f, Palette.BLACK)
                        b.cylinder(g, 0.108f, 0.14f, bx, y + 0.18f, 0.10f, Palette.WHITE)
                    }
                }
                2 -> { // cakram rem + kampas
                    for (i in 0 until 4) {
                        val bx = -1.10f + i * 0.62f
                        b.cylinder(g, 0.21f, 0.035f, bx, y + 0.26f, 0.05f, Palette.CHROME, rx = 78f, gloss = true)
                        b.cylinder(g, 0.07f, 0.045f, bx, y + 0.26f, 0.05f, Palette.STEEL_DARK, rx = 78f)
                    }
                    b.box(g, 0.55f, 0.34f, 0.60f, 1.18f, y + 0.20f, 0f, boxColors[2])
                }
                else -> { // shockbreaker + filter udara
                    for (i in 0 until 4) {
                        val bx = -1.20f + i * 0.42f
                        b.cylinder(g, 0.045f, 0.44f, bx, y + 0.25f, 0.08f, Palette.RED_TOOL, gloss = true)
                        for (s in 0 until 5) {
                            b.cylinder(g, 0.085f, 0.028f, bx, y + 0.10f + s * 0.075f, 0.08f, Palette.BLACK)
                        }
                    }
                    for (i in 0 until 2) {
                        b.cylinder(g, 0.20f, 0.26f, 0.75f + i * 0.52f, y + 0.16f, 0f, Palette.WHITE)
                        b.cylinder(g, 0.205f, 0.06f, 0.75f + i * 0.52f, y + 0.16f, 0f, Palette.ORANGE)
                    }
                }
            }
        }
        // papan label atas
        b.box(g, 2.2f, 0.34f, 0.05f, 0f, 2.58f, 0.30f, Palette.NAVY)
        b.box(g, 2.0f, 0.10f, 0.06f, 0f, 2.58f, 0.30f, Palette.ORANGE)
        return g
    }

    /** Kompresor angin: tabung, motor, gauge, roda, selang melingkar. */
    fun kompresor(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        // tabung horizontal
        b.capsule(g, 0.42f, 1.45f, 0f, 0.62f, 0f, Palette.RED_TOOL, rz = 90f, gloss = true)
        b.cylinder(g, 0.43f, 0.06f, -0.30f, 0.62f, 0f, col(0x8E1F18), rz = 90f)
        b.cylinder(g, 0.43f, 0.06f, 0.30f, 0.62f, 0f, col(0x8E1F18), rz = 90f)
        // kaki + roda
        for (sx in listOf(-0.55f, 0.55f)) {
            b.box(g, 0.10f, 0.34f, 0.50f, sx, 0.20f, 0f, Palette.STEEL_DARK)
        }
        for (sz in listOf(-0.30f, 0.30f)) {
            b.cylinder(g, 0.17f, 0.09f, -0.62f, 0.17f, sz, Palette.TIRE, rx = 90f, divisions = 20)
            b.cylinder(g, 0.08f, 0.10f, -0.62f, 0.17f, sz, Palette.CHROME, rx = 90f)
        }
        // motor + sirip pendingin + kepala pompa
        b.box(g, 0.62f, 0.14f, 0.56f, 0f, 1.06f, 0f, Palette.STEEL_DARK)
        b.cylinder(g, 0.24f, 0.58f, -0.18f, 1.36f, 0f, Palette.BLUE_LIFT, rz = 90f, gloss = true)
        for (i in 0 until 6) {
            b.cylinder(g, 0.265f, 0.03f, -0.40f + i * 0.09f, 1.36f, 0f, col(0x1A4E86), rz = 90f)
        }
        b.box(g, 0.34f, 0.42f, 0.40f, 0.42f, 1.34f, 0f, Palette.STEEL_DARK, gloss = true)
        b.cylinder(g, 0.16f, 0.10f, 0.42f, 1.62f, 0f, Palette.BLACK) // filter udara
        // pipa tembaga motor ke tabung
        b.tube(g, Vector3(0.42f, 1.20f, 0.15f), Vector3(0.55f, 0.85f, 0.25f), 0.028f, col(0xB87333), gloss = true)
        // gauge tekanan + regulator + keran
        b.cylinder(g, 0.11f, 0.06f, 0.68f, 1.28f, 0.28f, Palette.BLACK, rx = 65f)
        b.cylinder(g, 0.095f, 0.065f, 0.68f, 1.29f, 0.29f, Palette.WHITE, rx = 65f)
        b.box(g, 0.015f, 0.07f, 0.02f, 0.70f, 1.32f, 0.33f, Palette.RED_TOOL, rz = -35f)
        b.cylinder(g, 0.07f, 0.14f, 0.68f, 1.08f, 0.28f, Palette.RED_TOOL)
        b.cylinder(g, 0.035f, 0.22f, 0.80f, 1.02f, 0.28f, Palette.CHROME, rz = 90f)
        // pegangan dorong
        b.tube(g, Vector3(0.72f, 0.75f, -0.30f), Vector3(1.05f, 1.05f, -0.30f), 0.032f, Palette.STEEL_DARK)
        b.tube(g, Vector3(0.72f, 0.75f, 0.30f), Vector3(1.05f, 1.05f, 0.30f), 0.032f, Palette.STEEL_DARK)
        b.tube(g, Vector3(1.05f, 1.05f, -0.30f), Vector3(1.05f, 1.05f, 0.30f), 0.032f, Palette.BLACK)
        // selang kuning melingkar di lantai
        val hose = col(0xE8B81C)
        var prev: Vector3? = null
        for (i in 0..20) {
            val a = i / 20f * Math.PI.toFloat() * 2f
            val p = Vector3(0.95f + kotlin.math.cos(a) * 0.34f, 0.045f, 0.75f + kotlin.math.sin(a) * 0.34f)
            prev?.let { b.tube(g, it, p, 0.032f, hose) }
            prev = p
        }
        b.tube(g, Vector3(0.80f, 1.02f, 0.28f), Vector3(1.05f, 0.30f, 0.60f), 0.032f, hose)
        // impact wrench di ujung selang
        b.box(g, 0.24f, 0.13f, 0.11f, 1.30f, 0.10f, 0.78f, Palette.BLUE_LIFT, ry = 30f, gloss = true)
        b.box(g, 0.07f, 0.20f, 0.09f, 1.22f, 0.10f, 0.70f, Palette.BLACK, ry = 30f)
        return g
    }

    /** Lift dua tiang untuk area servis (mobil di tengahnya). */
    fun liftDuaTiang(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (side in listOf(-1f, 1f)) {
            val x = side * 1.85f
            b.box(g, 0.42f, 3.30f, 0.55f, x, 1.65f, 0f, Palette.BLUE_LIFT, gloss = true)
            b.box(g, 0.70f, 0.10f, 1.05f, x, 0.05f, 0f, Palette.STEEL_DARK)
            b.box(g, 0.10f, 2.90f, 0.14f, x - side * 0.24f, 1.60f, 0f, Palette.STEEL_DARK) // rel
            // kereta + lengan ayun
            b.box(g, 0.34f, 0.55f, 0.48f, x - side * 0.10f, 0.62f, 0f, Palette.STEEL_DARK)
            for (dir in listOf(-1f, 1f)) {
                val arm = b.box(g, 0.14f, 0.09f, 1.15f, x - side * 0.55f, 0.42f, dir * 0.55f,
                    Palette.YELLOW_LINE, ry = side * dir * -38f, gloss = true)
                arm.pos.x = x - side * 0.62f
                b.cylinder(g, 0.11f, 0.10f, x - side * 1.02f, 0.50f, dir * 0.92f, Palette.BLACK)
            }
            // stiker peringatan
            b.box(g, 0.30f, 0.42f, 0.03f, x, 2.30f, 0.29f, Palette.YELLOW_LINE)
            b.box(g, 0.30f, 0.10f, 0.035f, x, 2.42f, 0.29f, Palette.BLACK)
        }
        // palang atas + selang hidrolik
        b.box(g, 4.10f, 0.30f, 0.42f, 0f, 3.42f, 0f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 1.60f, 0.20f, 0.05f, 0f, 3.42f, 0.23f, Palette.WHITE)
        b.tube(g, Vector3(-1.85f, 3.25f, 0.20f), Vector3(-1.70f, 1.60f, 0.32f), 0.03f, Palette.BLACK)
        // panel kontrol di tiang kanan
        b.box(g, 0.30f, 0.48f, 0.14f, 1.85f, 1.55f, 0.36f, Palette.STEEL_DARK)
        b.cylinder(g, 0.045f, 0.05f, 1.78f, 1.66f, 0.44f, col(0x2ECC71), rx = 90f, emissive = true)
        b.cylinder(g, 0.045f, 0.05f, 1.92f, 1.66f, 0.44f, Palette.RED_TOOL, rx = 90f, emissive = true)
        b.cylinder(g, 0.035f, 0.05f, 1.85f, 1.48f, 0.44f, Palette.YELLOW_LINE, rx = 90f, emissive = true)
        return g
    }

    /** Kabinet perkakas beroda (tool cabinet). */
    fun kabinetPerkakas(b: AssetBuilder, color: Color = Palette.RED_TOOL): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.95f, 1.05f, 0.55f, 0f, 0.68f, 0f, color, gloss = true)
        b.box(g, 1.00f, 0.06f, 0.60f, 0f, 1.24f, 0f, Palette.BLACK)
        for (i in 0 until 5) {
            val y = 0.32f + i * 0.19f
            b.box(g, 0.84f, 0.15f, 0.03f, 0f, y, 0.285f, color, gloss = true)
            b.box(g, 0.52f, 0.03f, 0.035f, 0f, y, 0.30f, Palette.CHROME, gloss = true)
        }
        for (sx in listOf(-0.38f, 0.38f)) for (sz in listOf(-0.20f, 0.20f)) {
            b.cylinder(g, 0.075f, 0.05f, sx, 0.075f, sz, Palette.TIRE, rz = 90f)
        }
        b.tube(g, Vector3(0.50f, 1.05f, -0.20f), Vector3(0.62f, 1.05f, -0.20f), 0.025f, Palette.CHROME)
        b.tube(g, Vector3(0.50f, 1.05f, 0.20f), Vector3(0.62f, 1.05f, 0.20f), 0.025f, Palette.CHROME)
        b.tube(g, Vector3(0.62f, 1.05f, -0.20f), Vector3(0.62f, 1.05f, 0.20f), 0.025f, Palette.CHROME)
        // soket set di atas
        b.box(g, 0.55f, 0.09f, 0.34f, -0.10f, 1.32f, 0f, Palette.BLACK, ry = 10f)
        for (i in 0 until 6) {
            b.cylinder(g, 0.032f, 0.07f, -0.30f + i * 0.085f, 1.39f, 0.02f, Palette.CHROME, gloss = true)
        }
        return g
    }

    /** Dongkrak buaya (floor jack). */
    fun dongkrakBuaya(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.34f, 0.20f, 1.05f, 0f, 0.18f, 0f, Palette.RED_TOOL, gloss = true)
        b.box(g, 0.16f, 0.10f, 0.85f, 0f, 0.34f, 0.18f, Palette.STEEL_DARK, rx = -16f) // lengan angkat
        b.cylinder(g, 0.13f, 0.06f, 0f, 0.48f, 0.52f, Palette.BLACK) // saddle
        for (sx in listOf(-0.16f, 0.16f)) {
            b.cylinder(g, 0.10f, 0.06f, sx, 0.10f, 0.42f, Palette.STEEL_DARK, rz = 90f)
            b.cylinder(g, 0.065f, 0.06f, sx, 0.065f, -0.42f, Palette.STEEL_DARK, rz = 90f)
        }
        b.tube(g, Vector3(0f, 0.30f, -0.50f), Vector3(0f, 1.05f, -1.35f), 0.032f, Palette.STEEL, gloss = true)
        b.tube(g, Vector3(0f, 0.92f, -1.22f), Vector3(0f, 1.05f, -1.35f), 0.04f, Palette.BLACK)
        return g
    }

    /** Tumpukan ban + ban sandar. */
    fun tumpukanBan(b: AssetBuilder, count: Int = 4): AssetGroup {
        val g = AssetGroup()
        for (i in 0 until count) {
            val y = 0.17f + i * 0.27f
            b.cylinder(g, 0.36f, 0.25f, (i % 2) * 0.03f, y, 0f, Palette.TIRE, divisions = 24)
            b.cylinder(g, 0.20f, 0.26f, (i % 2) * 0.03f, y, 0f, Palette.STEEL_DARK, divisions = 20)
            b.cylinder(g, 0.365f, 0.08f, (i % 2) * 0.03f, y, 0f, col(0x26282B), divisions = 24)
        }
        // ban bersandar di samping
        b.cylinder(g, 0.36f, 0.24f, 0.78f, 0.34f, 0.10f, Palette.TIRE, rx = 90f, ry = 18f, divisions = 24)
        b.cylinder(g, 0.20f, 0.25f, 0.78f, 0.34f, 0.10f, Palette.CHROME, rx = 90f, ry = 18f, gloss = true)
        return g
    }

    /** Mesin ganti ban (tire changer). */
    fun mesinBan(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.85f, 0.85f, 0.95f, 0f, 0.48f, 0f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 0.90f, 0.08f, 1.00f, 0f, 0.94f, 0f, Palette.STEEL_DARK)
        b.cylinder(g, 0.34f, 0.07f, 0f, 1.02f, 0.05f, Palette.STEEL, divisions = 24) // meja putar
        for (i in 0 until 4) {
            val a = i * 90f
            b.box(g, 0.10f, 0.09f, 0.16f,
                kotlin.math.sin(Math.toRadians(a.toDouble())).toFloat() * 0.24f, 1.08f,
                0.05f + kotlin.math.cos(Math.toRadians(a.toDouble())).toFloat() * 0.24f,
                Palette.BLACK, ry = a)
        }
        b.box(g, 0.22f, 1.05f, 0.22f, -0.28f, 1.45f, -0.32f, Palette.BLUE_LIFT, gloss = true) // tiang
        b.box(g, 0.16f, 0.16f, 0.85f, -0.28f, 1.95f, 0.05f, Palette.STEEL_DARK) // lengan
        b.box(g, 0.10f, 0.34f, 0.14f, -0.28f, 1.72f, 0.42f, Palette.BLACK) // kepala bebek
        b.cylinder(g, 0.09f, 0.30f, 0.30f, 1.15f, -0.30f, Palette.BLACK) // tabung bead blaster
        b.box(g, 0.30f, 0.04f, 0.22f, 0.25f, 0.06f, 0.55f, Palette.BLACK, rx = -12f) // pedal
        return g
    }

    /** Drum oli. */
    fun drumOli(b: AssetBuilder, color: Color): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.30f, 0.90f, 0f, 0.45f, 0f, color, divisions = 22, gloss = true)
        for (y in listOf(0.18f, 0.45f, 0.72f)) {
            b.cylinder(g, 0.315f, 0.05f, 0f, y, 0f, color, divisions = 22, gloss = true)
        }
        b.cylinder(g, 0.30f, 0.04f, 0f, 0.91f, 0f, Palette.STEEL_DARK, divisions = 22)
        b.cylinder(g, 0.05f, 0.05f, 0.18f, 0.95f, 0.10f, Palette.BLACK)
        b.box(g, 0.34f, 0.24f, 0.02f, 0f, 0.52f, 0.305f, Palette.WHITE)
        b.box(g, 0.26f, 0.07f, 0.025f, 0f, 0.56f, 0.305f, Palette.ORANGE)
        return g
    }

    /** Stand mesin + blok mesin. */
    fun standMesin(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.12f, 0.95f, 0.12f, 0f, 0.48f, -0.30f, Palette.RED_TOOL, gloss = true)
        b.box(g, 0.70f, 0.09f, 0.95f, 0f, 0.06f, 0f, Palette.RED_TOOL)
        for (sx in listOf(-0.30f, 0.30f)) for (sz in listOf(-0.40f, 0.40f)) {
            b.cylinder(g, 0.06f, 0.05f, sx, 0.06f, sz, Palette.TIRE, rz = 90f)
        }
        b.cylinder(g, 0.09f, 0.30f, 0f, 0.98f, -0.18f, Palette.STEEL_DARK, rx = 90f)
        // blok mesin
        b.box(g, 0.62f, 0.52f, 0.78f, 0f, 0.98f, 0.28f, Palette.STEEL_DARK, gloss = true)
        b.box(g, 0.56f, 0.16f, 0.72f, 0f, 1.32f, 0.28f, Palette.BLACK) // head cover
        b.box(g, 0.40f, 0.05f, 0.50f, 0f, 1.42f, 0.28f, Palette.RED_TOOL, gloss = true)
        for (i in 0 until 4) {
            b.cylinder(g, 0.055f, 0.16f, -0.15f + (i % 2) * 0.30f, 1.42f, 0.05f + (i / 2) * 0.42f, Palette.BLACK)
        }
        b.cylinder(g, 0.17f, 0.07f, 0f, 0.98f, 0.70f, Palette.STEEL, rx = 90f, gloss = true) // pulley
        b.cylinder(g, 0.10f, 0.22f, 0.38f, 0.88f, 0.28f, Palette.BLUE_LIFT, rz = 90f) // filter oli
        return g
    }

    /** Kerucut lalu lintas. */
    fun coneLaluLintas(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.38f, 0.04f, 0.38f, 0f, 0.02f, 0f, col(0xD35400))
        b.cone(g, 0.17f, 0.55f, 0f, 0.32f, 0f, col(0xE8641B), divisions = 20)
        b.cylinder(g, 0.115f, 0.13f, 0f, 0.34f, 0f, Palette.WHITE, divisions = 20)
        return g
    }

    /** Lampu kerja tripod. */
    fun lampuKerja(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (i in 0 until 3) {
            val a = Math.toRadians((i * 120).toDouble())
            b.tube(g, Vector3(0f, 0.85f, 0f),
                Vector3((kotlin.math.sin(a) * 0.42).toFloat(), 0f, (kotlin.math.cos(a) * 0.42).toFloat()),
                0.025f, Palette.YELLOW_LINE)
        }
        b.cylinder(g, 0.03f, 0.75f, 0f, 1.20f, 0f, Palette.STEEL_DARK)
        b.box(g, 0.52f, 0.34f, 0.12f, 0f, 1.68f, 0f, Palette.BLACK, rx = -12f)
        b.box(g, 0.46f, 0.28f, 0.04f, 0f, 1.68f, 0.06f, Palette.HEADLIGHT, rx = -12f, emissive = true)
        return g
    }

    /** Kipas angin berdiri. */
    fun kipasAngin(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.30f, 0.06f, 0f, 0.03f, 0f, Palette.STEEL_DARK, divisions = 22)
        b.cylinder(g, 0.035f, 1.15f, 0f, 0.62f, 0f, Palette.CHROME)
        b.cylinder(g, 0.42f, 0.07f, 0f, 1.38f, 0f, Palette.STEEL, rx = 90f, divisions = 26, alpha = 0.45f)
        for (i in 0 until 3) {
            b.box(g, 0.16f, 0.62f, 0.03f, 0f, 1.38f, 0.02f, Palette.GLASS_LIGHT, rz = i * 120f, alpha = 0.8f)
        }
        b.sphere(g, 0.09f, 0f, 1.38f, 0.07f, Palette.STEEL_DARK, sz = 0.6f)
        return g
    }

    // ===== Update v8: peralatan bengkel tambahan =====
    // Semua alas di y=0, hadap lokal +Z, target 8-25 part per alat.

    /** Sepasang jack stand (penyangga mobil), tinggi ~0,45 m. */
    fun jackStand(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (cx in listOf(-0.38f, 0.38f)) {
            b.box(g, 0.32f, 0.04f, 0.32f, cx, 0.02f, 0f, Palette.STEEL_DARK)
            // badan piramida (cone 4 sisi diputar 45 derajat)
            b.cone(g, 0.20f, 0.30f, cx, 0.19f, 0f, Palette.RED_TOOL, ry = 45f, divisions = 4)
            b.box(g, 0.09f, 0.26f, 0.09f, cx, 0.38f, 0f, Palette.STEEL, gloss = true) // tiang ratchet
            // saddle bentuk V
            b.box(g, 0.16f, 0.05f, 0.12f, cx - 0.06f, 0.52f, 0f, Palette.STEEL_DARK, rz = 22f)
            b.box(g, 0.16f, 0.05f, 0.12f, cx + 0.06f, 0.52f, 0f, Palette.STEEL_DARK, rz = -22f)
            b.cylinder(g, 0.022f, 0.24f, cx, 0.34f, 0f, Palette.CHROME, rx = 90f, gloss = true) // pin pengunci
            b.box(g, 0.05f, 0.30f, 0.035f, cx + 0.13f, 0.30f, 0.10f, Palette.YELLOW_LINE, rz = -28f) // tuas pelepas
        }
        return g
    }

    /** Troli perkakas rak terbuka 3 tingkat (beda dari kabinetPerkakas tertutup). */
    fun lemariPerkakasBeroda(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-0.40f, 0.40f)) for (sz in listOf(-0.24f, 0.24f)) {
            b.box(g, 0.05f, 0.92f, 0.05f, sx, 0.55f, sz, Palette.BLUE_LIFT, gloss = true)
            b.cylinder(g, 0.07f, 0.045f, sx, 0.07f, sz, Palette.TIRE, rz = 90f)
        }
        for (y in listOf(0.22f, 0.58f, 0.94f)) {
            b.box(g, 0.88f, 0.05f, 0.56f, 0f, y, 0f, Palette.STEEL, gloss = true)
        }
        // laci atas + gagang
        b.box(g, 0.78f, 0.16f, 0.48f, 0f, 0.82f, 0.02f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 0.44f, 0.035f, 0.04f, 0f, 0.82f, 0.28f, Palette.CHROME, gloss = true)
        // pegangan dorong samping
        b.tube(g, Vector3(0.43f, 0.98f, -0.24f), Vector3(0.58f, 0.98f, -0.24f), 0.022f, Palette.CHROME)
        b.tube(g, Vector3(0.43f, 0.98f, 0.24f), Vector3(0.58f, 0.98f, 0.24f), 0.022f, Palette.CHROME)
        b.tube(g, Vector3(0.58f, 0.98f, -0.24f), Vector3(0.58f, 0.98f, 0.24f), 0.022f, Palette.BLACK)
        // perkakas di rak atas: kotak soket, kunci, obeng, botol semprot
        b.box(g, 0.42f, 0.09f, 0.30f, -0.18f, 1.01f, -0.05f, Palette.BLACK, ry = -8f)
        b.box(g, 0.05f, 0.03f, 0.38f, 0.24f, 0.98f, 0.08f, Palette.CHROME, ry = 32f, gloss = true)
        b.cylinder(g, 0.032f, 0.30f, 0.10f, 0.99f, -0.16f, Palette.RED_TOOL, rx = 90f, rz = -14f)
        b.cylinder(g, 0.06f, 0.22f, -0.34f, 1.08f, 0.16f, Palette.ORANGE, gloss = true)
        b.cylinder(g, 0.028f, 0.08f, -0.34f, 1.23f, 0.16f, Palette.BLACK)
        // lap + botol di rak tengah
        b.box(g, 0.34f, 0.03f, 0.30f, 0.16f, 0.62f, 0f, col(0x7A8B99), ry = 10f)
        b.cylinder(g, 0.075f, 0.26f, -0.26f, 0.74f, 0.08f, Palette.YELLOW_LINE, gloss = true)
        return g
    }

    /**
     * Tire changer versi pro (upgrade mesinBan): merah, lengan bantu,
     * bead breaker samping. mesinBan lama tetap dipakai sebagai versi awal.
     */
    fun tireChanger(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.98f, 0.10f, 1.08f, 0f, 0.05f, 0f, Palette.STEEL_DARK) // alas
        b.box(g, 0.92f, 0.78f, 1.00f, 0f, 0.49f, 0f, Palette.RED_TOOL, gloss = true)
        b.cylinder(g, 0.38f, 0.07f, 0f, 0.92f, 0.08f, Palette.STEEL, divisions = 24) // meja putar
        for (i in 0 until 4) {
            val a = i * 90f + 45f
            b.box(g, 0.11f, 0.10f, 0.17f,
                kotlin.math.sin(Math.toRadians(a.toDouble())).toFloat() * 0.27f, 0.99f,
                0.08f + kotlin.math.cos(Math.toRadians(a.toDouble())).toFloat() * 0.27f,
                Palette.BLACK, ry = a)
        }
        b.box(g, 0.24f, 1.15f, 0.24f, -0.30f, 1.42f, -0.34f, Palette.RED_TOOL, gloss = true) // tiang
        b.box(g, 0.17f, 0.17f, 0.92f, -0.30f, 1.96f, 0.06f, Palette.STEEL_DARK) // lengan ayun
        b.box(g, 0.11f, 0.36f, 0.15f, -0.30f, 1.74f, 0.44f, Palette.BLACK) // kepala bebek
        // lengan bantu penekan ban (assist arm) + roller
        b.tube(g, Vector3(0.34f, 1.72f, -0.34f), Vector3(0.30f, 1.18f, 0.30f), 0.045f, Palette.STEEL_DARK)
        b.cylinder(g, 0.085f, 0.14f, 0.30f, 1.12f, 0.34f, Palette.BLACK, rz = 90f)
        b.box(g, 0.20f, 0.55f, 0.20f, 0.34f, 1.45f, -0.34f, Palette.STEEL_DARK) // tiang bantu
        // bead breaker samping + pedal
        b.box(g, 0.10f, 0.62f, 0.55f, 0.54f, 0.42f, 0.10f, Palette.STEEL, rx = -10f, gloss = true)
        b.box(g, 0.34f, 0.04f, 0.24f, 0.22f, 0.06f, 0.62f, Palette.BLACK, rx = -12f)
        // tabung bead seater + panel tombol
        b.cylinder(g, 0.10f, 0.34f, 0.32f, 1.06f, -0.32f, Palette.BLACK)
        b.box(g, 0.30f, 0.20f, 0.05f, -0.30f, 1.55f, -0.20f, Palette.BLACK)
        b.cylinder(g, 0.035f, 0.04f, -0.30f, 1.55f, -0.17f, col(0x2ECC71), rx = 90f, emissive = true)
        return g
    }

    /** Mesin balancing roda: roda terpasang di poros + layar hasil. */
    fun wheelBalancer(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.95f, 0.10f, 0.85f, -0.15f, 0.05f, 0f, Palette.STEEL_DARK) // alas
        b.box(g, 0.85f, 0.85f, 0.75f, -0.20f, 0.52f, 0f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 0.88f, 0.07f, 0.78f, -0.20f, 0.98f, 0f, Palette.BLACK) // kap atas
        // poros + roda terpasang (sumbu X, di sisi kanan badan)
        b.cylinder(g, 0.045f, 0.42f, 0.36f, 0.62f, 0.10f, Palette.CHROME, rz = 90f, gloss = true)
        b.cylinder(g, 0.34f, 0.23f, 0.52f, 0.62f, 0.10f, Palette.TIRE, rz = 90f, divisions = 24)
        b.cylinder(g, 0.20f, 0.24f, 0.52f, 0.62f, 0.10f, Palette.CHROME, rz = 90f, gloss = true)
        b.cone(g, 0.09f, 0.14f, 0.70f, 0.62f, 0.10f, Palette.STEEL_DARK, rz = -90f) // cone pengunci
        // kap pelindung roda setengah terbuka
        b.box(g, 0.34f, 0.05f, 0.80f, 0.52f, 1.00f, 0.10f, Palette.BLUE_LIFT, rz = 14f, gloss = true)
        // tiang + layar
        b.box(g, 0.09f, 0.55f, 0.09f, -0.42f, 1.28f, -0.22f, Palette.STEEL_DARK)
        b.box(g, 0.62f, 0.44f, 0.06f, -0.42f, 1.72f, -0.18f, Palette.BLACK, rx = -10f)
        b.box(g, 0.54f, 0.36f, 0.03f, -0.42f, 1.72f, -0.14f, col(0x12303F), rx = -10f, emissive = true)
        // grafik batang di layar
        for (i in 0 until 3) {
            b.box(g, 0.09f, 0.10f + i * 0.07f, 0.02f, -0.58f + i * 0.16f, 1.64f + i * 0.035f, -0.12f,
                if (i == 1) Palette.ORANGE else col(0x2ECC71), rx = -10f, emissive = true)
        }
        // tombol + pedal + kotak pemberat timah
        b.cylinder(g, 0.04f, 0.04f, -0.38f, 0.78f, 0.39f, col(0x2ECC71), rx = 90f, emissive = true)
        b.cylinder(g, 0.04f, 0.04f, -0.20f, 0.78f, 0.39f, Palette.RED_TOOL, rx = 90f, emissive = true)
        b.box(g, 0.30f, 0.04f, 0.22f, -0.15f, 0.05f, 0.55f, Palette.BLACK, rx = -12f)
        b.box(g, 0.34f, 0.10f, 0.24f, 0.05f, 1.07f, -0.15f, Palette.YELLOW_LINE, ry = 12f)
        return g
    }

    /** Mesin las MIG: welder beroda, kabel + stang, topeng las, tabung gas. */
    fun mesinLas(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.52f, 0.68f, 0.82f, -0.18f, 0.52f, 0f, Palette.BLUE_LIFT, gloss = true)
        b.box(g, 0.46f, 0.34f, 0.04f, -0.18f, 0.68f, 0.42f, Palette.BLACK) // panel depan
        b.cylinder(g, 0.05f, 0.05f, -0.30f, 0.68f, 0.45f, Palette.RED_TOOL, rx = 90f)
        b.cylinder(g, 0.05f, 0.05f, -0.06f, 0.68f, 0.45f, Palette.YELLOW_LINE, rx = 90f)
        b.box(g, 0.20f, 0.09f, 0.03f, -0.18f, 0.82f, 0.44f, col(0x12303F), emissive = true) // display
        b.tube(g, Vector3(-0.18f, 0.88f, -0.28f), Vector3(-0.18f, 0.88f, 0.28f), 0.028f, Palette.BLACK) // pegangan
        for (sx in listOf(-0.38f, 0.02f)) {
            b.cylinder(g, 0.11f, 0.06f, sx, 0.11f, -0.30f, Palette.TIRE, rz = 90f)
        }
        b.box(g, 0.40f, 0.16f, 0.08f, -0.18f, 0.08f, 0.34f, Palette.STEEL_DARK) // kaki depan
        // kabel stang las melengkung ke lantai
        b.tube(g, Vector3(-0.28f, 0.42f, 0.42f), Vector3(-0.42f, 0.16f, 0.72f), 0.026f, Palette.BLACK)
        b.tube(g, Vector3(-0.42f, 0.16f, 0.72f), Vector3(-0.10f, 0.05f, 0.95f), 0.026f, Palette.BLACK)
        b.box(g, 0.07f, 0.09f, 0.30f, 0.02f, 0.08f, 1.02f, Palette.RED_TOOL, ry = -24f) // stang las
        b.cylinder(g, 0.016f, 0.16f, 0.10f, 0.10f, 1.16f, Palette.CHROME, rx = 90f, ry = -24f) // kawat/elektroda
        // kabel massa + penjepit
        b.tube(g, Vector3(-0.06f, 0.42f, 0.42f), Vector3(0.24f, 0.10f, 0.80f), 0.024f, col(0x8E1F18))
        b.box(g, 0.06f, 0.05f, 0.20f, 0.30f, 0.05f, 0.90f, Palette.STEEL, ry = 30f, gloss = true)
        // topeng las bersandar di badan
        b.box(g, 0.30f, 0.38f, 0.05f, -0.50f, 0.24f, 0.28f, Palette.BLACK, rx = -18f, ry = 14f)
        b.box(g, 0.18f, 0.09f, 0.03f, -0.50f, 0.30f, 0.32f, col(0x1B3A2A), rx = -18f, ry = 14f, gloss = true)
        // tabung gas + regulator + selang
        b.capsule(g, 0.14f, 1.05f, 0.38f, 0.58f, -0.22f, col(0x3E7C4F), gloss = true)
        b.cylinder(g, 0.055f, 0.12f, 0.38f, 1.16f, -0.22f, Palette.CHROME, gloss = true)
        b.tube(g, Vector3(0.38f, 1.14f, -0.22f), Vector3(0.08f, 0.78f, -0.30f), 0.020f, Palette.BLACK)
        return g
    }

    /** Gerinda duduk di stand: dua batu gerinda + kaca pelindung. */
    fun gerindaDuduk(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.55f, 0.07f, 0.55f, 0f, 0.035f, 0f, Palette.STEEL_DARK) // alas
        b.box(g, 0.16f, 0.78f, 0.16f, 0f, 0.45f, 0f, Palette.BLUE_LIFT, gloss = true) // tiang
        b.box(g, 0.62f, 0.06f, 0.42f, 0f, 0.87f, 0f, Palette.STEEL) // meja kecil
        b.cylinder(g, 0.15f, 0.42f, 0f, 1.08f, 0f, Palette.BLUE_LIFT, rz = 90f, gloss = true) // motor
        for (sx in listOf(-0.30f, 0.30f)) {
            b.cylinder(g, 0.17f, 0.055f, sx, 1.08f, 0f, col(0x9AA0A3), rz = 90f, divisions = 22) // batu
            b.box(g, 0.10f, 0.14f, 0.38f, sx, 1.22f, 0f, Palette.STEEL_DARK) // pelindung atas
            b.box(g, 0.12f, 0.03f, 0.16f, sx, 1.00f, 0.20f, Palette.STEEL, gloss = true) // sandaran benda
        }
        b.box(g, 0.20f, 0.16f, 0.02f, 0.30f, 1.24f, 0.16f, Palette.GLASS_LIGHT, rx = -24f, alpha = 0.55f) // kaca
        b.box(g, 0.14f, 0.10f, 0.05f, 0f, 1.00f, 0.20f, Palette.RED_TOOL) // saklar
        b.tube(g, Vector3(0f, 0.94f, -0.16f), Vector3(0.28f, 0.04f, -0.42f), 0.020f, Palette.BLACK) // kabel
        return g
    }

    /** Bor duduk (drill press): tiang, meja bor, kepala + chuck. */
    fun borDuduk(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.52f, 0.09f, 0.72f, 0f, 0.045f, 0.05f, Palette.STEEL_DARK) // alas berat
        b.cylinder(g, 0.055f, 1.45f, 0f, 0.82f, -0.22f, Palette.CHROME, gloss = true) // tiang
        b.cylinder(g, 0.10f, 0.14f, 0f, 0.72f, -0.22f, Palette.BLUE_LIFT) // collar meja
        b.box(g, 0.46f, 0.05f, 0.46f, 0f, 0.78f, 0.02f, Palette.STEEL, gloss = true) // meja bor
        b.cylinder(g, 0.07f, 0.055f, 0f, 0.78f, 0.10f, Palette.BLACK) // lubang tengah
        b.box(g, 0.30f, 0.34f, 0.78f, 0f, 1.62f, -0.02f, Palette.BLUE_LIFT, gloss = true) // kepala
        b.cylinder(g, 0.13f, 0.34f, 0f, 1.72f, -0.34f, Palette.STEEL_DARK, rx = 90f) // motor belakang
        b.cone(g, 0.055f, 0.14f, 0f, 1.38f, 0.10f, Palette.STEEL_DARK, rx = 180f) // chuck
        b.cylinder(g, 0.012f, 0.22f, 0f, 1.20f, 0.10f, Palette.CHROME) // mata bor
        // tuas putar samping + knob
        b.tube(g, Vector3(0.16f, 1.52f, 0.10f), Vector3(0.48f, 1.30f, 0.10f), 0.018f, Palette.CHROME)
        b.sphere(g, 0.04f, 0.50f, 1.28f, 0.10f, Palette.BLACK)
        b.tube(g, Vector3(0.16f, 1.52f, 0.10f), Vector3(0.44f, 1.68f, 0.10f), 0.018f, Palette.CHROME)
        b.sphere(g, 0.04f, 0.46f, 1.70f, 0.10f, Palette.BLACK)
        b.cylinder(g, 0.035f, 0.04f, -0.10f, 1.56f, 0.38f, col(0x2ECC71), rx = 90f, emissive = true) // saklar
        return g
    }

    /** Scanner diagnosa OBD di troli: layar grafik, kabel ke konektor. */
    fun scannerObd(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.62f, 0.72f, 0.48f, 0f, 0.52f, 0f, Palette.STEEL_DARK, gloss = true)
        for (sx in listOf(-0.24f, 0.24f)) for (sz in listOf(-0.17f, 0.17f)) {
            b.cylinder(g, 0.065f, 0.045f, sx, 0.065f, sz, Palette.TIRE, rz = 90f)
        }
        b.tube(g, Vector3(-0.32f, 0.86f, -0.18f), Vector3(-0.32f, 0.86f, 0.18f), 0.022f, Palette.CHROME) // pegangan
        b.box(g, 0.08f, 0.42f, 0.08f, 0f, 1.08f, -0.14f, Palette.STEEL_DARK) // tiang layar
        b.box(g, 0.66f, 0.46f, 0.05f, 0f, 1.48f, -0.08f, Palette.BLACK, rx = -12f)
        b.box(g, 0.58f, 0.38f, 0.03f, 0f, 1.48f, -0.045f, col(0x12303F), rx = -12f, emissive = true)
        for (i in 0 until 3) {
            b.box(g, 0.10f, 0.08f + i * 0.08f, 0.02f, -0.17f + i * 0.17f, 1.40f + i * 0.04f, -0.02f,
                if (i == 2) Palette.ORANGE else col(0x2ECC71), rx = -12f, emissive = true)
        }
        b.box(g, 0.56f, 0.04f, 0.24f, 0f, 0.92f, 0.16f, Palette.BLACK) // tray keyboard
        b.box(g, 0.34f, 0.12f, 0.28f, 0.05f, 0.70f, 0.26f, Palette.WHITE) // printer kecil
        b.box(g, 0.22f, 0.02f, 0.30f, 0.05f, 0.72f, 0.42f, Palette.WHITE, rx = 18f) // kertas hasil
        // kabel diagnosa menjuntai ke konektor OBD
        b.tube(g, Vector3(0.30f, 0.78f, 0.10f), Vector3(0.52f, 0.42f, 0.30f), 0.022f, Palette.BLACK)
        b.tube(g, Vector3(0.52f, 0.42f, 0.30f), Vector3(0.44f, 0.08f, 0.58f), 0.022f, Palette.BLACK)
        b.box(g, 0.09f, 0.06f, 0.16f, 0.42f, 0.05f, 0.68f, Palette.YELLOW_LINE, ry = 20f) // konektor OBD
        return g
    }

    /** Creeper: alas mekanik rebah beroda untuk kolong mobil. */
    fun creeper(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.48f, 0.06f, 1.08f, 0f, 0.11f, 0f, Palette.RED_TOOL, gloss = true) // papan
        b.box(g, 0.40f, 0.09f, 0.30f, 0f, 0.16f, -0.36f, Palette.BLACK, rx = -14f) // bantalan kepala
        b.box(g, 0.48f, 0.025f, 0.14f, 0f, 0.145f, 0.34f, Palette.YELLOW_LINE) // stripe
        for (sx in listOf(-0.26f, 0.26f)) {
            b.box(g, 0.04f, 0.05f, 1.00f, sx, 0.075f, 0f, Palette.STEEL_DARK) // rangka sisi
            for (sz in listOf(-0.42f, 0f, 0.42f)) {
                b.cylinder(g, 0.045f, 0.035f, sx, 0.045f, sz, Palette.TIRE, rz = 90f)
            }
        }
        return g
    }

    /** Rak ban dinding 2 tingkat, 3 ban per tingkat menghadap depan. */
    fun rakBanDinding(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-1.12f, 1.12f)) {
            b.box(g, 0.09f, 2.05f, 0.09f, sx, 1.025f, -0.24f, Palette.BLUE_LIFT, gloss = true)
            b.box(g, 0.09f, 0.08f, 0.62f, sx, 0.04f, 0f, Palette.STEEL_DARK) // kaki
        }
        b.box(g, 2.33f, 0.09f, 0.09f, 0f, 2.02f, -0.24f, Palette.BLUE_LIFT, gloss = true) // palang atas
        for (level in 0 until 2) {
            val y = 0.42f + level * 0.92f
            // dua rel penyangga ban
            b.box(g, 2.30f, 0.06f, 0.06f, 0f, y - 0.34f, 0.16f, Palette.STEEL)
            b.box(g, 2.30f, 0.06f, 0.06f, 0f, y - 0.34f, -0.18f, Palette.STEEL)
            for (i in 0 until 3) {
                val bx = -0.72f + i * 0.72f
                b.cylinder(g, 0.34f, 0.24f, bx, y, 0f, Palette.TIRE, rx = 90f, divisions = 24)
                b.cylinder(g, 0.19f, 0.25f, bx, y, 0f, Palette.CHROME, rx = 90f, gloss = true)
            }
        }
        b.box(g, 1.30f, 0.26f, 0.05f, 0f, 1.92f, 0.02f, Palette.NAVY) // papan label
        b.box(g, 1.12f, 0.09f, 0.06f, 0f, 1.92f, 0.02f, Palette.ORANGE)
        return g
    }

    /** Drum oli + pompa tangan + selang ke jeriken (beda dari drumOli polos). */
    fun pompaOliDrum(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.30f, 0.90f, -0.15f, 0.45f, 0f, Palette.BLUE_LIFT, divisions = 22, gloss = true)
        for (y in listOf(0.20f, 0.68f)) {
            b.cylinder(g, 0.315f, 0.05f, -0.15f, y, 0f, Palette.BLUE_LIFT, divisions = 22, gloss = true)
        }
        b.cylinder(g, 0.30f, 0.04f, -0.15f, 0.91f, 0f, Palette.STEEL_DARK, divisions = 22)
        b.box(g, 0.34f, 0.24f, 0.02f, -0.15f, 0.50f, 0.305f, Palette.WHITE) // label
        // pompa tangan di atas drum
        b.cylinder(g, 0.035f, 0.34f, -0.15f, 1.08f, 0f, Palette.CHROME, gloss = true) // pipa tegak
        b.box(g, 0.16f, 0.20f, 0.16f, -0.15f, 1.28f, 0f, Palette.RED_TOOL, gloss = true) // badan pompa
        b.tube(g, Vector3(-0.15f, 1.36f, 0f), Vector3(0.42f, 1.62f, 0.10f), 0.024f, Palette.STEEL) // tuas
        b.tube(g, Vector3(0.34f, 1.58f, 0.09f), Vector3(0.46f, 1.64f, 0.11f), 0.034f, Palette.BLACK) // grip
        // selang keluar melengkung ke jeriken
        b.tube(g, Vector3(-0.06f, 1.22f, 0.06f), Vector3(0.30f, 0.92f, 0.30f), 0.028f, Palette.BLACK)
        b.tube(g, Vector3(0.30f, 0.92f, 0.30f), Vector3(0.52f, 0.48f, 0.34f), 0.028f, Palette.BLACK)
        b.box(g, 0.30f, 0.42f, 0.24f, 0.56f, 0.21f, 0.36f, Palette.YELLOW_LINE, gloss = true) // jeriken
        b.cylinder(g, 0.05f, 0.07f, 0.48f, 0.45f, 0.30f, Palette.BLACK) // tutup jeriken
        b.box(g, 0.85f, 0.03f, 0.70f, 0.18f, 0.015f, 0.20f, Palette.STEEL_DARK) // nampan tetes
        return g
    }

    /** Kompresor Pro: tabung besar, dua gauge, selang spiral (upgrade KOMPRESOR_PRO). */
    fun kompresorPro(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.capsule(g, 0.54f, 1.95f, 0f, 0.78f, 0f, Palette.BLUE_LIFT, rz = 90f, gloss = true)
        for (sx in listOf(-0.45f, 0.45f)) {
            b.cylinder(g, 0.555f, 0.07f, sx, 0.78f, 0f, col(0x1A4E86), rz = 90f)
        }
        for (sz in listOf(-0.34f, 0.34f)) {
            b.cylinder(g, 0.21f, 0.10f, -0.78f, 0.21f, sz, Palette.TIRE, rx = 90f, divisions = 20)
        }
        b.box(g, 0.14f, 0.42f, 0.72f, 0.72f, 0.21f, 0f, Palette.STEEL_DARK) // kaki depan
        b.box(g, 0.85f, 0.12f, 0.66f, 0f, 1.34f, 0f, Palette.STEEL_DARK) // dudukan atas
        b.cylinder(g, 0.29f, 0.72f, -0.28f, 1.68f, 0f, Palette.RED_TOOL, rz = 90f, gloss = true) // motor besar
        for (i in 0 until 2) {
            b.cylinder(g, 0.315f, 0.035f, -0.46f + i * 0.30f, 1.68f, 0f, col(0x8E1F18), rz = 90f)
        }
        b.box(g, 0.42f, 0.48f, 0.46f, 0.48f, 1.64f, 0f, Palette.STEEL_DARK, gloss = true) // kepala pompa
        b.cylinder(g, 0.13f, 0.42f, 0.40f, 1.98f, -0.14f, Palette.STEEL, rz = 24f, gloss = true) // silinder V
        b.cylinder(g, 0.13f, 0.42f, 0.56f, 1.98f, 0.14f, Palette.STEEL, rz = -24f, gloss = true)
        b.cylinder(g, 0.17f, 0.12f, 0.48f, 2.02f, 0f, Palette.BLACK) // filter udara
        // panel dua gauge + regulator
        b.box(g, 0.52f, 0.30f, 0.08f, 0.78f, 1.30f, 0.34f, Palette.BLACK, rx = -14f)
        for (dx in listOf(-0.13f, 0.13f)) {
            b.cylinder(g, 0.095f, 0.05f, 0.78f + dx, 1.33f, 0.39f, Palette.WHITE, rx = 76f)
        }
        b.cylinder(g, 0.075f, 0.15f, 0.78f, 1.08f, 0.36f, Palette.RED_TOOL) // knob regulator
        // selang spiral kuning menggantung dari outlet
        val hose = col(0xE8B81C)
        var prev = Vector3(0.88f, 1.08f, 0.36f)
        for (i in 1..7) {
            val a = i / 7f * Math.PI.toFloat() * 3.2f
            val p = Vector3(1.08f + kotlin.math.cos(a) * 0.17f, 1.08f - i * 0.115f,
                0.52f + kotlin.math.sin(a) * 0.17f)
            b.tube(g, prev, p, 0.030f, hose)
            prev = p
        }
        return g
    }

    /** Dongkrak hidrolik besar / floor jack pro (upgrade DONGKRAK_HIDROLIK). */
    fun dongkrakHidrolikBesar(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.44f, 0.26f, 1.30f, 0f, 0.22f, 0f, Palette.BLUE_LIFT, gloss = true)
        for (sx in listOf(-0.24f, 0.24f)) {
            b.box(g, 0.05f, 0.20f, 1.10f, sx, 0.24f, 0.02f, col(0x1A4E86), gloss = true) // plat samping
        }
        b.box(g, 0.20f, 0.13f, 1.02f, 0f, 0.46f, 0.22f, Palette.STEEL_DARK, rx = -18f) // lengan angkat
        b.cylinder(g, 0.16f, 0.07f, 0f, 0.64f, 0.62f, Palette.BLACK) // saddle besar
        b.cylinder(g, 0.07f, 0.42f, 0f, 0.34f, -0.28f, Palette.CHROME, rx = 58f, gloss = true) // piston hidrolik
        for (sx in listOf(-0.20f, 0.20f)) {
            b.cylinder(g, 0.13f, 0.07f, sx, 0.13f, 0.52f, Palette.STEEL_DARK, rz = 90f)
            b.cylinder(g, 0.08f, 0.07f, sx, 0.08f, -0.55f, Palette.STEEL_DARK, rz = 90f)
        }
        b.box(g, 0.46f, 0.08f, 0.30f, 0f, 0.38f, -0.42f, Palette.YELLOW_LINE) // stripe peringatan
        b.tube(g, Vector3(0f, 0.38f, -0.62f), Vector3(0f, 1.28f, -1.62f), 0.036f, Palette.STEEL, gloss = true)
        b.tube(g, Vector3(0f, 1.12f, -1.46f), Vector3(0f, 1.28f, -1.62f), 0.046f, Palette.BLACK) // grip
        return g
    }

    /** Transmission jack: dongkrak tinggi untuk transmisi di bawah lift. */
    fun transmissionJack(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-0.34f, 0.34f)) {
            b.box(g, 0.10f, 0.09f, 0.95f, sx, 0.12f, 0f, Palette.RED_TOOL, gloss = true) // rel alas
            for (sz in listOf(-0.40f, 0.40f)) {
                b.cylinder(g, 0.07f, 0.05f, sx, 0.07f, sz, Palette.TIRE, rz = 90f)
            }
        }
        b.box(g, 0.78f, 0.09f, 0.14f, 0f, 0.12f, 0f, Palette.RED_TOOL, gloss = true) // palang alas
        b.cylinder(g, 0.11f, 0.95f, 0f, 0.64f, 0f, Palette.RED_TOOL, gloss = true) // tabung hidrolik
        b.cylinder(g, 0.065f, 0.62f, 0f, 1.38f, 0f, Palette.CHROME, gloss = true) // piston
        b.box(g, 0.55f, 0.07f, 0.55f, 0f, 1.72f, 0f, Palette.STEEL_DARK) // saddle plate
        for (sx in listOf(-0.22f, 0.22f)) {
            b.box(g, 0.06f, 0.22f, 0.06f, sx, 1.86f, 0f, Palette.STEEL, rz = if (sx < 0) 18f else -18f)
        }
        // rantai pengaman menjuntai
        b.tube(g, Vector3(-0.24f, 1.70f, 0.20f), Vector3(0f, 1.42f, 0.30f), 0.016f, Palette.STEEL_DARK)
        b.tube(g, Vector3(0f, 1.42f, 0.30f), Vector3(0.24f, 1.70f, 0.20f), 0.016f, Palette.STEEL_DARK)
        b.tube(g, Vector3(0f, 0.42f, -0.12f), Vector3(0f, 0.95f, -0.78f), 0.028f, Palette.STEEL) // tuas pompa
        b.box(g, 0.26f, 0.04f, 0.18f, 0.30f, 0.06f, 0.42f, Palette.BLACK, rx = -12f) // pedal pelepas
        return g
    }

    /** Set cat & poles: kompresor kecil, spray gun, mesin poles (ALAT_CAT_POLES). */
    fun sprayGunPoles(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.capsule(g, 0.26f, 0.85f, -0.30f, 0.42f, 0f, Palette.ORANGE, rz = 90f, gloss = true)
        b.box(g, 0.44f, 0.30f, 0.36f, -0.30f, 0.78f, 0f, Palette.STEEL_DARK, gloss = true) // motor
        for (sz in listOf(-0.20f, 0.20f)) {
            b.cylinder(g, 0.11f, 0.06f, -0.62f, 0.11f, sz, Palette.TIRE, rx = 90f)
        }
        b.box(g, 0.10f, 0.24f, 0.44f, 0.02f, 0.12f, 0f, Palette.STEEL_DARK) // kaki
        b.tube(g, Vector3(-0.55f, 0.95f, 0f), Vector3(-0.05f, 0.95f, 0f), 0.026f, Palette.BLACK) // pegangan
        // spray gun di atas kompresor
        b.box(g, 0.07f, 0.16f, 0.34f, -0.18f, 1.06f, 0.10f, Palette.CHROME, ry = 18f, gloss = true)
        b.cylinder(g, 0.065f, 0.14f, -0.22f, 1.20f, 0.02f, Palette.WHITE, gloss = true) // tabung cat
        b.cone(g, 0.035f, 0.10f, -0.12f, 1.08f, 0.30f, Palette.STEEL_DARK, rx = 90f) // nozzle
        // selang udara ke spray gun
        b.tube(g, Vector3(0.02f, 0.62f, 0.16f), Vector3(0.34f, 0.30f, 0.44f), 0.024f, col(0xE8B81C))
        b.tube(g, Vector3(0.34f, 0.30f, 0.44f), Vector3(-0.10f, 0.96f, 0.22f), 0.024f, col(0xE8B81C))
        // mesin poles + pad busa di samping
        b.cylinder(g, 0.11f, 0.42f, 0.52f, 0.30f, -0.18f, Palette.BLUE_LIFT, rx = 72f, gloss = true)
        b.cylinder(g, 0.17f, 0.07f, 0.52f, 0.10f, -0.02f, Palette.WHITE, divisions = 22) // pad poles
        b.tube(g, Vector3(0.52f, 0.48f, -0.34f), Vector3(0.78f, 0.06f, -0.58f), 0.020f, Palette.BLACK) // kabel
        // kaleng cat
        for ((i, c) in listOf(Palette.RED_TOOL, Palette.BLUE_LIFT).withIndex()) {
            b.cylinder(g, 0.09f, 0.20f, 0.30f + i * 0.24f, 0.10f, 0.42f, c, gloss = true)
        }
        return g
    }

    /** Pegboard dinding besar terpisah dengan kunci-kunci + rak bawah. */
    fun papanPerkakasDinding(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-1.20f, 1.20f)) {
            b.box(g, 0.09f, 2.10f, 0.09f, sx, 1.05f, -0.10f, Palette.STEEL_DARK)
            b.box(g, 0.09f, 0.07f, 0.55f, sx, 0.035f, 0.05f, Palette.STEEL_DARK) // kaki
        }
        b.box(g, 2.60f, 1.50f, 0.06f, 0f, 1.32f, -0.10f, Palette.WHITE, tex = "pegboard.png")
        b.box(g, 2.66f, 0.08f, 0.10f, 0f, 2.10f, -0.10f, Palette.WOOD_DARK) // frame atas
        b.box(g, 2.60f, 0.06f, 0.34f, 0f, 0.52f, 0.04f, Palette.WOOD) // rak bawah
        // deretan kunci pas/ring (satu part per kunci, kepala ring untuk selang-seling)
        for (i in 0 until 6) {
            val tx = -1.05f + i * 0.42f
            b.box(g, 0.07f, 0.52f, 0.035f, tx, 1.52f, -0.05f, Palette.CHROME, gloss = true, rz = (i % 3 - 1) * 5f)
            if (i % 2 == 0) {
                b.cylinder(g, 0.085f, 0.04f, tx, 1.82f, -0.05f, Palette.CHROME, rx = 90f, gloss = true)
            }
        }
        // obeng + tang + palu di baris bawah papan
        for (i in 0 until 3) {
            b.cylinder(g, 0.040f, 0.34f, -0.85f + i * 0.30f, 0.95f, -0.05f,
                listOf(Palette.RED_TOOL, Palette.ORANGE, Palette.BLUE_LIFT)[i])
        }
        b.box(g, 0.09f, 0.36f, 0.04f, 0.35f, 0.95f, -0.05f, Palette.ORANGE, rz = 8f) // tang
        b.box(g, 0.06f, 0.44f, 0.04f, 0.80f, 0.92f, -0.05f, Palette.WOOD, rz = -6f) // palu gagang
        b.box(g, 0.20f, 0.09f, 0.06f, 0.83f, 1.16f, -0.05f, Palette.STEEL_DARK) // kepala palu
        // botol di rak bawah
        for ((i, c) in listOf(Palette.ORANGE, Palette.BLUE_LIFT).withIndex()) {
            b.cylinder(g, 0.075f, 0.26f, -0.95f + i * 0.26f, 0.68f, 0.04f, c, gloss = true)
        }
        b.box(g, 0.62f, 0.30f, 0.30f, 0.75f, 0.70f, 0.04f, Palette.RED_TOOL, gloss = true) // kotak perkakas
        return g
    }

    /** Hose reel selang angin gantung di tiang + selang turun + nozzle. */
    fun selangAnginGantung(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.50f, 0.07f, 0.50f, 0f, 0.035f, -0.30f, Palette.STEEL_DARK) // alas tiang
        b.box(g, 0.11f, 2.30f, 0.11f, 0f, 1.15f, -0.30f, Palette.BLUE_LIFT, gloss = true) // tiang
        b.box(g, 0.09f, 0.09f, 0.62f, 0f, 2.24f, -0.02f, Palette.BLUE_LIFT, gloss = true) // lengan atas
        // reel: dua piringan + lilitan selang kuning
        for (dz in listOf(-0.13f, 0.13f)) {
            b.cylinder(g, 0.34f, 0.04f, 0f, 1.92f, 0.16f + dz, Palette.RED_TOOL, rx = 90f, divisions = 24, gloss = true)
        }
        b.cylinder(g, 0.27f, 0.24f, 0f, 1.92f, 0.16f, col(0xE8B81C), rx = 90f, divisions = 22)
        b.cylinder(g, 0.07f, 0.36f, 0f, 1.92f, 0.16f, Palette.STEEL_DARK, rx = 90f) // poros
        b.tube(g, Vector3(0.20f, 2.10f, 0.32f), Vector3(0.38f, 2.10f, 0.32f), 0.022f, Palette.BLACK) // engkol
        // selang turun melengkung + nozzle tiup
        b.tube(g, Vector3(0.16f, 1.70f, 0.28f), Vector3(0.34f, 1.05f, 0.42f), 0.028f, col(0xE8B81C))
        b.tube(g, Vector3(0.34f, 1.05f, 0.42f), Vector3(0.26f, 0.55f, 0.50f), 0.028f, col(0xE8B81C))
        b.box(g, 0.06f, 0.20f, 0.06f, 0.25f, 0.42f, 0.51f, Palette.BLUE_LIFT, rx = 14f, gloss = true) // nozzle
        b.cylinder(g, 0.014f, 0.18f, 0.25f, 0.26f, 0.54f, Palette.CHROME, rx = 14f)
        return g
    }

    /** Charger aki beroda + kabel jumper merah/hitam + aki di samping. */
    fun akiCharger(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.48f, 0.62f, 0.42f, -0.22f, 0.50f, 0f, Palette.RED_TOOL, gloss = true)
        b.box(g, 0.42f, 0.36f, 0.04f, -0.22f, 0.62f, 0.22f, Palette.BLACK) // panel
        b.cylinder(g, 0.085f, 0.04f, -0.33f, 0.70f, 0.25f, Palette.WHITE, rx = 90f) // ampere meter
        b.cylinder(g, 0.045f, 0.05f, -0.11f, 0.70f, 0.25f, Palette.YELLOW_LINE, rx = 90f) // knob
        b.cylinder(g, 0.030f, 0.04f, -0.33f, 0.50f, 0.25f, col(0x2ECC71), rx = 90f, emissive = true)
        b.cylinder(g, 0.030f, 0.04f, -0.20f, 0.50f, 0.25f, Palette.ORANGE, rx = 90f, emissive = true)
        b.tube(g, Vector3(-0.22f, 0.84f, -0.16f), Vector3(-0.22f, 0.84f, 0.16f), 0.026f, Palette.BLACK) // pegangan
        for (sx in listOf(-0.38f, -0.06f)) {
            b.cylinder(g, 0.10f, 0.06f, sx, 0.10f, -0.16f, Palette.TIRE, rz = 90f)
        }
        b.box(g, 0.36f, 0.16f, 0.07f, -0.22f, 0.08f, 0.18f, Palette.STEEL_DARK) // kaki depan
        // kabel jumper ke aki
        b.tube(g, Vector3(-0.12f, 0.34f, 0.22f), Vector3(0.22f, 0.30f, 0.34f), 0.024f, col(0xC01616))
        b.tube(g, Vector3(-0.32f, 0.34f, 0.22f), Vector3(0.06f, 0.28f, 0.40f), 0.024f, Palette.BLACK)
        b.box(g, 0.05f, 0.05f, 0.16f, 0.30f, 0.34f, 0.30f, col(0xC01616), ry = -18f) // jepit merah
        b.box(g, 0.05f, 0.05f, 0.16f, 0.12f, 0.34f, 0.36f, Palette.BLACK, ry = 14f) // jepit hitam
        // aki yang sedang dicas
        b.box(g, 0.38f, 0.26f, 0.24f, 0.34f, 0.13f, 0.18f, Palette.BLACK)
        b.box(g, 0.40f, 0.05f, 0.26f, 0.34f, 0.285f, 0.18f, Palette.STEEL_DARK)
        for (dx in listOf(-0.12f, 0.12f)) {
            b.cylinder(g, 0.030f, 0.06f, 0.34f + dx, 0.33f, 0.18f, Palette.CHROME, gloss = true)
        }
        return g
    }

    /** Tangga aluminium A-frame untuk menjangkau rak tinggi. */
    fun tanggaAluminium(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        // sisi depan miring + anak tangga
        for (sx in listOf(-0.26f, 0.26f)) {
            b.box(g, 0.06f, 1.72f, 0.10f, sx, 0.82f, 0.16f, Palette.CHROME, rx = 13f, gloss = true)
            b.box(g, 0.06f, 1.72f, 0.10f, sx, 0.82f, -0.30f, Palette.CHROME, rx = -13f, gloss = true)
        }
        for (i in 0 until 5) {
            val y = 0.32f + i * 0.30f
            b.box(g, 0.50f, 0.04f, 0.16f, 0f, y, 0.30f - i * 0.069f, Palette.STEEL, gloss = true)
        }
        b.box(g, 0.56f, 0.05f, 0.34f, 0f, 1.66f, -0.07f, Palette.STEEL_DARK) // platform atas
        b.cylinder(g, 0.035f, 0.58f, 0f, 1.62f, -0.07f, Palette.STEEL_DARK, rz = 90f) // engsel
        for (y in listOf(0.45f, 1.05f)) {
            b.box(g, 0.50f, 0.05f, 0.04f, 0f, y, -0.30f - (1.05f - y) * 0.10f, Palette.STEEL) // palang belakang
        }
        b.box(g, 0.50f, 0.16f, 0.03f, 0f, 1.86f, -0.07f, Palette.ORANGE) // sandaran lutut/tool tray
        return g
    }

    /**
     * Meja kasir bengkel (v10): badan kayu-teal, meja atas, mesin kasir
     * + layar, papan KASIR menghadap pelanggan (sisi -X lokal setelah
     * dirotasi dunia), brosur & pot tanaman kecil. Hadap lokal +Z =
     * sisi pelanggan.
     */
    fun mejaKasir(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        val teal = Color(0.08f, 0.42f, 0.46f, 1f)
        val tealDark = Color(0.05f, 0.30f, 0.34f, 1f)
        b.box(g, 2.0f, 0.92f, 0.72f, 0f, 0.46f, 0f, tealDark)
        b.box(g, 2.14f, 0.08f, 0.86f, 0f, 0.96f, 0f, Palette.WOOD, tex = "wood_planks.png")
        b.box(g, 2.0f, 0.14f, 0.06f, 0f, 0.78f, 0.38f, Palette.ORANGE)
        // panel depan + papan KASIR
        b.box(g, 1.30f, 0.52f, 0.05f, 0f, 0.50f, 0.385f, Palette.WHITE,
            tex = "sign_kasir.png", emissive = true, texFit = true)
        // mesin kasir + layar + struk
        b.box(g, 0.46f, 0.20f, 0.42f, -0.62f, 1.10f, -0.05f, Palette.STEEL_DARK)
        b.box(g, 0.40f, 0.30f, 0.05f, -0.62f, 1.34f, -0.20f, Palette.BLACK, rx = -12f, gloss = true)
        b.box(g, 0.34f, 0.24f, 0.02f, -0.62f, 1.34f, -0.165f,
            Color(0.35f, 0.85f, 0.80f, 1f), rx = -12f, emissive = true)
        b.box(g, 0.16f, 0.22f, 0.02f, -0.38f, 1.18f, 0.10f, Palette.WHITE, rx = 18f)
        // kalkulator, brosur, pot tanaman
        b.box(g, 0.20f, 0.04f, 0.28f, 0.15f, 1.02f, 0.12f, Palette.BLACK)
        b.box(g, 0.34f, 0.03f, 0.24f, 0.62f, 1.015f, 0.10f, Palette.ORANGE, ry = 14f)
        b.cylinder(g, 0.09f, 0.16f, 0.86f, 1.08f, -0.18f, Color(0.72f, 0.36f, 0.22f, 1f))
        b.sphere(g, 0.13f, 0.86f, 1.26f, -0.18f, Palette.LEAF, sy = 0.85f)
        // kursi petugas di belakang meja
        b.box(g, 0.48f, 0.07f, 0.46f, 0.25f, 0.50f, -0.72f, Color(0.20f, 0.24f, 0.32f, 1f))
        b.box(g, 0.48f, 0.55f, 0.07f, 0.25f, 0.82f, -0.94f, Color(0.20f, 0.24f, 0.32f, 1f))
        b.cylinder(g, 0.035f, 0.48f, 0.25f, 0.25f, -0.72f, Palette.CHROME)
        return g
    }

    /**
     * Kursi ruang tunggu (v10): dudukan empuk setinggi 0,46 m (sesuai
     * pose duduk NPC), sandaran, rangka baja. Hadap lokal +Z; dunia
     * memutarnya menghadap ke dalam bengkel.
     */
    fun kursiTunggu(b: AssetBuilder, cushion: Color): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.56f, 0.10f, 0.52f, 0f, 0.41f, 0f, cushion)
        b.box(g, 0.56f, 0.58f, 0.10f, 0f, 0.76f, -0.27f, cushion, rx = -7f)
        b.box(g, 0.60f, 0.06f, 0.56f, 0f, 0.34f, 0f, Palette.STEEL_DARK)
        for (sx in listOf(-0.24f, 0.24f)) {
            b.box(g, 0.05f, 0.36f, 0.05f, sx, 0.18f, 0.22f, Palette.CHROME, gloss = true)
            b.box(g, 0.05f, 0.36f, 0.05f, sx, 0.18f, -0.22f, Palette.CHROME, gloss = true)
            // sandaran tangan
            b.box(g, 0.06f, 0.05f, 0.46f, sx * 1.22f, 0.66f, 0.0f, Palette.WOOD_DARK)
            b.box(g, 0.04f, 0.20f, 0.04f, sx * 1.22f, 0.55f, 0.18f, Palette.STEEL_DARK)
        }
        return g
    }

    /** Meja kecil + majalah di ruang tunggu. */
    fun mejaTunggu(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 1.15f, 0.06f, 0.55f, 0f, 0.42f, 0f, Palette.WOOD, tex = "wood_planks.png")
        for (sx in listOf(-0.50f, 0.50f)) {
            b.box(g, 0.05f, 0.42f, 0.05f, sx, 0.21f, 0.20f, Palette.STEEL_DARK)
            b.box(g, 0.05f, 0.42f, 0.05f, sx, 0.21f, -0.20f, Palette.STEEL_DARK)
        }
        b.box(g, 0.30f, 0.025f, 0.22f, -0.28f, 0.465f, 0f, Palette.ORANGE, ry = 12f)
        b.box(g, 0.28f, 0.025f, 0.20f, 0.22f, 0.465f, 0.04f,
            Color(0.14f, 0.52f, 0.56f, 1f), ry = -18f)
        b.cylinder(g, 0.07f, 0.13f, 0.44f, 0.52f, -0.12f, Color(0.72f, 0.36f, 0.22f, 1f))
        b.sphere(g, 0.10f, 0.44f, 0.66f, -0.12f, Palette.LEAF_LIGHT, sy = 0.85f)
        return g
    }
}
