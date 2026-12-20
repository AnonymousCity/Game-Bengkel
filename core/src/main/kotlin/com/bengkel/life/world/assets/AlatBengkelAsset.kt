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
}
