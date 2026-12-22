package com.bengkel.life.world.assets

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Vector3

/**
 * Bangunan & properti lingkungan: bengkel utama, toko bangunan,
 * toko suku cadang, SPBU, rumah, bengkel pesaing, pohon, lampu jalan.
 * Hadap lokal +Z (etalase/pintu di sisi +Z).
 */
object BangunanAsset {

    /** Tandai part kecil sebagai detail LOD (dilewati dari jauh). */
    private fun detail(part: AssetPart, level: Int = 1): AssetPart {
        part.detailLevel = level
        return part
    }

    private fun windowUnit(
        b: AssetBuilder, g: AssetGroup, x: Float, y: Float, z: Float,
        w: Float, h: Float, ry: Float = 0f
    ) {
        b.box(g, w + 0.14f, h + 0.14f, 0.10f, x, y, z, Palette.WHITE, ry = ry)
        b.box(g, w, h, 0.12f, x, y, z, Palette.GLASS, ry = ry, gloss = true)
        // palang jendela: offset mengikuti arah hadap
        val rad = Math.toRadians(ry.toDouble())
        val fx = kotlin.math.sin(rad).toFloat() * 0.045f
        val fz = kotlin.math.cos(rad).toFloat() * 0.045f
        b.box(g, 0.05f, h, 0.05f, x + fx, y, z + fz, Palette.WHITE, ry = ry)
        b.box(g, w, 0.05f, 0.05f, x + fx, y, z + fz, Palette.WHITE, ry = ry)
        // pantulan cahaya miring
        b.box(g, w * 0.34f, h * 0.9f, 0.03f, x - w * 0.18f + fx * 1.6f, y, z + fz * 1.6f,
            Palette.GLASS_LIGHT, ry = ry, rz = 18f, alpha = 0.55f)
    }

    private fun signBoard(
        b: AssetBuilder, g: AssetGroup, tex: String,
        w: Float, h: Float, x: Float, y: Float, z: Float, ry: Float = 0f
    ) {
        b.box(g, w + 0.16f, h + 0.16f, 0.14f, x, y, z, Palette.STEEL_DARK, ry = ry)
        val rad = Math.toRadians(ry.toDouble())
        val fx = kotlin.math.sin(rad).toFloat() * 0.085f
        val fz = kotlin.math.cos(rad).toFloat() * 0.085f
        b.box(g, w, h, 0.05f, x + fx, y, z + fz, Palette.WHITE, tex = tex, ry = ry, emissive = true, texFit = true)
    }


    /** Gabungkan grup anak ke grup induk dengan offset posisi & putaran. */
    private fun mergeInto(parent: AssetGroup, child: AssetGroup, x: Float, z: Float, yawDeg: Float) {
        val rad = Math.toRadians(yawDeg.toDouble())
        val c = kotlin.math.cos(rad).toFloat(); val sn = kotlin.math.sin(rad).toFloat()
        for (part in child.parts) {
            val lx = part.pos.x; val lz = part.pos.z
            part.pos.x = x + lx * c + lz * sn
            part.pos.z = z - lx * sn + lz * c
            part.euler.y += yawDeg
            parent.parts.add(part)
        }
    }

    /** Bengkel utama: dinding plester+bata, rolling door, atap seng, papan nama. */
    fun bengkelUtama(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        val wall = col(0xE3DAC6)
        // dinding belakang & samping (bukaan depan +Z)
        b.box(g, 24f, 4.6f, 0.5f, 0f, 2.3f, -10f, Palette.WHITE, tex = "wall_plaster.png")
        b.box(g, 0.5f, 4.6f, 20f, -12f, 2.3f, 0f, Palette.WHITE, tex = "wall_plaster.png")
        b.box(g, 0.5f, 4.6f, 20f, 12f, 2.3f, 0f, Palette.WHITE, tex = "wall_plaster.png")
        // band bata bawah
        b.box(g, 24.1f, 1.05f, 0.56f, 0f, 0.52f, -10f, Palette.WHITE, tex = "wall_brick.png")
        b.box(g, 0.56f, 1.05f, 20.1f, -12f, 0.52f, 0f, Palette.WHITE, tex = "wall_brick.png")
        b.box(g, 0.56f, 1.05f, 20.1f, 12f, 0.52f, 0f, Palette.WHITE, tex = "wall_brick.png")
        // lantai beton bengkel
        b.box(g, 24f, 0.10f, 20f, 0f, 0.05f, 0f, Palette.WHITE, tex = "floor_concrete.png")
        // garis area servis kuning
        for (sx in listOf(-2.6f, 2.6f)) {
            b.box(g, 0.14f, 0.02f, 6.4f, sx, 0.11f, -2.5f, Palette.YELLOW_LINE)
        }
        b.box(g, 5.34f, 0.02f, 0.14f, 0f, 0.11f, 0.7f, Palette.YELLOW_LINE)
        b.box(g, 5.34f, 0.02f, 0.14f, 0f, 0.11f, -5.7f, Palette.YELLOW_LINE)

        // fasad depan: pilar, balok atas, rolling door setengah terbuka
        for (px in listOf(-11.6f, -5.8f, 0f, 5.8f, 11.6f)) {
            b.box(g, 0.65f, 4.6f, 0.65f, px, 2.3f, 10f, Palette.ORANGE, gloss = true)
            b.box(g, 0.75f, 0.5f, 0.75f, px, 0.25f, 10f, Palette.STEEL_DARK)
        }
        b.box(g, 24.4f, 1.15f, 0.6f, 0f, 4.55f, 10f, Palette.NAVY)
        // rolling door kiri & kanan (bilah horizontal), tengah terbuka
        for (cx in listOf(-8.7f, 8.7f)) {
            for (i in 0 until 9) {
                b.box(g, 5.1f, 0.30f, 0.08f, cx, 3.85f - i * 0.31f, 9.95f,
                    if (i % 2 == 0) Palette.STEEL else col(0x8B939C), gloss = true)
            }
            b.box(g, 5.1f, 0.12f, 0.12f, cx, 1.02f, 9.95f, Palette.STEEL_DARK)
        }
        // gulungan rolling door tengah yang terbuka
        b.cylinder(g, 0.34f, 5.2f, 0f, 4.05f, 9.9f, Palette.STEEL, rz = 90f, divisions = 20, gloss = true)
        // atap seng miring dua sisi + lisplang
        b.box(g, 25.2f, 0.14f, 11.4f, 0f, 5.55f, -5.1f, Palette.WHITE, tex = "roof_metal.png", rx = -7f)
        b.box(g, 25.2f, 0.14f, 11.4f, 0f, 5.55f, 5.1f, Palette.WHITE, tex = "roof_metal.png", rx = 7f)
        b.box(g, 25.2f, 0.22f, 0.35f, 0f, 6.28f, 0f, Palette.STEEL_DARK)
        // Papan nama besar: HANYA backing statis di sini. Wajah papannya
        // grup dinamis WorkshopWorld3D (nama bengkel pemain, v11:
        // setWorkshopName) di posisi/ukuran sama 9,5x1,9 m, z 10,64,
        // supaya teksturnya bisa diganti tanpa merge ulang.
        b.box(g, 9.66f, 2.06f, 0.14f, 0f, 5.55f, 10.55f, Palette.STEEL_DARK)
        detail(b.box(g, 9.66f, 0.12f, 0.16f, 0f, 6.62f, 10.55f, Palette.ORANGE, gloss = true))
        // banner promo + poster
        for (sx in listOf(-3.6f, 3.6f)) {
            b.box(g, 0.14f, 1.1f, 0.14f, sx, 4.85f, 10.4f, Palette.STEEL_DARK)
        }
        b.box(g, 4.6f, 1.15f, 0.06f, -8.7f, 2.6f, 10.38f, Palette.WHITE, tex = "banner_promo.png", emissive = true, texFit = true)
        b.box(g, 1.15f, 1.45f, 0.06f, 5.8f, 2.2f, 10.38f, Palette.WHITE, tex = "poster_servis.png", texFit = true)
        // jendela samping + ventilasi
        for (side in listOf(-1f, 1f)) {
            for (wz in listOf(-6f, -1f, 4f)) {
                windowUnit(b, g, side * 12.28f, 2.9f, wz, 2.2f, 1.5f, ry = side * 90f)
            }
            for (i in 0 until 4) {
                b.box(g, 0.06f, 0.09f, 2.4f, side * 12.30f, 4.05f + i * 0.16f, -8.2f, Palette.STEEL_DARK)
            }
        }
        // lampu gantung dalam bengkel
        for (lx in listOf(-6f, 0f, 6f)) for (lz in listOf(-5f, 3f)) {
            b.cylinder(g, 0.025f, 0.8f, lx, 4.55f, lz, Palette.BLACK)
            b.cone(g, 0.34f, 0.30f, lx, 4.05f, lz, Palette.STEEL_DARK, divisions = 20)
            b.sphere(g, 0.11f, lx, 3.92f, lz, Palette.HEADLIGHT, emissive = true)
        }
        // jam dinding + papan tulis jadwal di dinding belakang
        b.cylinder(g, 0.42f, 0.07f, -7f, 3.4f, -9.68f, Palette.WHITE, rx = 90f, divisions = 26)
        b.cylinder(g, 0.45f, 0.05f, -7f, 3.4f, -9.72f, Palette.BLACK, rx = 90f, divisions = 26)
        b.box(g, 0.035f, 0.30f, 0.03f, -7f, 3.52f, -9.63f, Palette.BLACK)
        b.box(g, 0.26f, 0.035f, 0.03f, -6.90f, 3.40f, -9.63f, Palette.BLACK)
        b.box(g, 3.4f, 1.7f, 0.07f, 6.5f, 2.7f, -9.70f, col(0x24473A))
        b.box(g, 3.55f, 1.85f, 0.04f, 6.5f, 2.7f, -9.74f, Palette.WOOD_DARK)
        for (i in 0 until 5) {
            b.box(g, 2.9f - (i % 3) * 0.5f, 0.05f, 0.03f, 6.35f, 3.25f - i * 0.28f, -9.65f, Palette.WHITE, alpha = 0.8f)
        }
        // ---- Detail fasad v9: lis oranye/teal, lampu fasad, rambu parkir ----
        val teal = col(0x12808A)
        detail(b.box(g, 24.4f, 0.18f, 0.08f, 0f, 3.92f, 10.34f, Palette.ORANGE, gloss = true))
        detail(b.box(g, 24.4f, 0.12f, 0.08f, 0f, 3.72f, 10.34f, teal, gloss = true))
        for (px in listOf(-11.6f, -5.8f, 0f, 5.8f, 11.6f)) {
            detail(b.box(g, 0.70f, 0.16f, 0.70f, px, 4.02f, 10f, teal, gloss = true))
        }
        // lampu fasad di bawah balok (material unik + lightKind 3: menyala malam,
        // part ini dikeluarkan dari merge statis oleh WorkshopWorld3D)
        for (lx in listOf(-8.7f, -2.9f, 2.9f, 8.7f)) {
            detail(b.box(g, 0.34f, 0.10f, 0.22f, lx, 3.86f, 10.42f, Palette.STEEL_DARK))
            val lamp = b.box(g, 0.28f, 0.07f, 0.16f, lx, 3.79f, 10.42f,
                Palette.HEADLIGHT, emissive = true, unique = true)
            lamp.lightKind = 3
            detail(lamp)
        }
        // rambu parkir "P" di pilar kanan + garis parkir halaman
        detail(b.box(g, 0.62f, 0.62f, 0.06f, 11.6f, 2.55f, 10.36f, col(0x1F5FA8), gloss = true))
        detail(b.box(g, 0.34f, 0.42f, 0.03f, 11.6f, 2.55f, 10.41f, Palette.WHITE), 2)
        detail(b.box(g, 0.20f, 0.24f, 0.03f, 11.66f, 2.63f, 10.43f, col(0x1F5FA8)), 2)
        return g
    }

    /** Toko bangunan lengkap dengan etalase & material dagangan di depan. */
    fun tokoBangunan(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        val green = col(0x14532D)
        // badan toko BERONGGA (interior bisa dimasuki pemain):
        // dinding belakang, samping, depan berlubang pintu di x 0,0..1,9,
        // lantai keramik, plafon. Pintu di sisi +Z lokal.
        b.box(g, 15f, 4.8f, 0.45f, 0f, 2.4f, -3.55f, Palette.WHITE, tex = "wall_plaster.png")
        b.box(g, 0.45f, 4.8f, 7.5f, -7.3f, 2.4f, 0f, Palette.WHITE, tex = "wall_plaster.png")
        b.box(g, 0.45f, 4.8f, 7.5f, 7.3f, 2.4f, 0f, Palette.WHITE, tex = "wall_plaster.png")
        // dinding depan: kiri & kanan pintu + balok di atas pintu
        b.box(g, 7.5f, 4.8f, 0.45f, -3.75f, 2.4f, 3.55f, Palette.WHITE, tex = "wall_plaster.png")
        b.box(g, 5.6f, 4.8f, 0.45f, 4.7f, 2.4f, 3.55f, Palette.WHITE, tex = "wall_plaster.png")
        b.box(g, 1.9f, 1.7f, 0.45f, 0.95f, 3.95f, 3.55f, Palette.WHITE, tex = "wall_plaster.png")
        // band bata bawah (mengikuti dinding, tidak menutup pintu)
        b.box(g, 15.1f, 1.0f, 0.52f, 0f, 0.5f, -3.55f, Palette.WHITE, tex = "wall_brick.png")
        b.box(g, 0.52f, 1.0f, 7.6f, -7.3f, 0.5f, 0f, Palette.WHITE, tex = "wall_brick.png")
        b.box(g, 0.52f, 1.0f, 7.6f, 7.3f, 0.5f, 0f, Palette.WHITE, tex = "wall_brick.png")
        b.box(g, 7.5f, 1.0f, 0.52f, -3.75f, 0.5f, 3.55f, Palette.WHITE, tex = "wall_brick.png")
        b.box(g, 5.6f, 1.0f, 0.52f, 4.7f, 0.5f, 3.55f, Palette.WHITE, tex = "wall_brick.png")
        // lantai + plafon interior + lampu gantung dalam toko
        b.box(g, 14.6f, 0.12f, 7.1f, 0f, 0.06f, 0f, Palette.WHITE, tex = "floor_concrete.png")
        b.box(g, 15f, 0.18f, 7.5f, 0f, 4.72f, 0f, col(0xE8E2D2))
        for (lx in listOf(-4.5f, 0f, 4.5f)) {
            b.cylinder(g, 0.025f, 0.7f, lx, 4.3f, 0f, Palette.BLACK)
            b.cone(g, 0.36f, 0.32f, lx, 3.85f, 0f, green, divisions = 20)
            b.sphere(g, 0.12f, lx, 3.72f, 0f, Palette.HEADLIGHT, emissive = true)
        }
        // ---- Interior: rak barang di dinding belakang & samping ----
        fun rakDinding(cx: Float, cz: Float, ry: Float) {
            val rad = Math.toRadians(ry.toDouble())
            val fx = kotlin.math.sin(rad).toFloat(); val fz = kotlin.math.cos(rad).toFloat()
            val sx = kotlin.math.cos(rad).toFloat(); val sz = -kotlin.math.sin(rad).toFloat()
            for (px in listOf(-1.35f, 1.35f)) {
                b.box(g, 0.10f, 2.5f, 0.10f, cx + sx * px, 1.25f, cz + sz * px, Palette.STEEL_DARK, ry = ry)
            }
            val itemColors = listOf(Palette.ORANGE, Palette.BLUE_LIFT, Palette.RED_TOOL, col(0x3E7C4F), col(0xF2C230), Palette.WHITE)
            for (shelf in 0 until 4) {
                val sy = 0.35f + shelf * 0.62f
                b.box(g, 2.9f, 0.07f, 0.55f, cx, sy, cz, Palette.WOOD, ry = ry)
                for (item in 0 until 5) {
                    val off = -1.15f + item * 0.58f
                    val ix = cx + sx * off + fx * 0.05f
                    val iz = cz + sz * off + fz * 0.05f
                    val c = itemColors[(shelf * 5 + item) % itemColors.size]
                    if ((shelf + item) % 3 == 0) {
                        b.box(g, 0.40f, 0.44f, 0.38f, ix, sy + 0.26f, iz, c, ry = ry, gloss = true)
                    } else {
                        b.cylinder(g, 0.16f, 0.42f, ix, sy + 0.25f, iz, c, gloss = true)
                        b.cylinder(g, 0.165f, 0.05f, ix, sy + 0.48f, iz, Palette.CHROME, gloss = true)
                    }
                }
            }
        }
        rakDinding(-4.6f, -3.05f, 0f)
        rakDinding(-1.4f, -3.05f, 0f)
        rakDinding(1.8f, -3.05f, 0f)
        rakDinding(5.0f, -3.05f, 0f)
        rakDinding(-6.85f, -0.6f, 90f)
        rakDinding(6.85f, -0.6f, -90f)
        // rak gondola tengah + tumpukan dus
        rakDinding(3.6f, 0.6f, 0f)
        for (i in 0 until 3) {
            b.box(g, 0.85f, 0.6f, 0.85f, -5.9f + (i % 2) * 0.9f, 0.42f + (i / 2) * 0.62f, 2.6f,
                col(0xB98A56), ry = i * 9f)
        }
        // ---- Meja kasir (kasir NPC berdiri di belakangnya, z lokal 0,75) ----
        b.box(g, 2.6f, 1.05f, 0.85f, -3.4f, 0.55f, 1.55f, green)
        b.box(g, 2.75f, 0.09f, 1.0f, -3.4f, 1.12f, 1.55f, Palette.WOOD)
        b.box(g, 2.6f, 0.30f, 0.06f, -3.4f, 0.82f, 1.99f, Palette.YELLOW_LINE)
        // mesin kasir + layar + timbangan kecil di atas meja
        b.box(g, 0.52f, 0.34f, 0.46f, -4.15f, 1.34f, 1.45f, Palette.STEEL_DARK)
        b.box(g, 0.46f, 0.34f, 0.05f, -4.15f, 1.66f, 1.32f, Palette.BLACK, rx = -14f)
        b.box(g, 0.40f, 0.27f, 0.03f, -4.15f, 1.66f, 1.36f, col(0x7FE0C3), rx = -14f, emissive = true)
        b.box(g, 0.40f, 0.06f, 0.40f, -2.75f, 1.20f, 1.55f, Palette.CHROME, gloss = true)
        // papan "KASIR" di atas meja
        signBoard(b, g, "sign_kasir.png", 1.5f, 0.5f, -3.4f, 2.55f, 1.55f)
        for (sx in listOf(-4.0f, -2.8f)) {
            b.cylinder(g, 0.03f, 0.9f, sx, 3.15f, 1.55f, Palette.STEEL_DARK)
        }
        // atap + fasad
        b.box(g, 15.8f, 0.16f, 8.6f, 0f, 5.15f, 0.2f, Palette.WHITE, tex = "roof_metal.png", rx = 6f)
        b.box(g, 15.4f, 1.5f, 0.55f, 0f, 4.35f, 3.85f, green)
        signBoard(b, g, "sign_toko_bangunan.png", 11.5f, 1.65f, 0f, 5.95f, 3.95f)
        for (sx in listOf(-4.6f, 4.6f)) {
            b.box(g, 0.14f, 1.0f, 0.14f, sx, 5.0f, 3.9f, Palette.STEEL_DARK)
        }
        // awning belang hijau
        b.box(g, 14.6f, 0.09f, 2.6f, 0f, 3.30f, 4.85f, Palette.WHITE, tex = "awning_stripes.png", rx = 16f)
        for (px in listOf(-7.0f, -3.5f, 0f, 3.5f, 7.0f)) {
            b.cylinder(g, 0.055f, 2.95f, px, 1.48f, 5.95f, Palette.STEEL_DARK)
        }
        // etalase kaca di kiri & kanan pintu (pintu x 0,0..1,9 terbuka,
        // pemain bisa masuk ke interior)
        for (px in listOf(-6.8f, -3.4f, 0f, 1.9f, 4.6f, 6.8f)) {
            b.box(g, 0.16f, 3.0f, 0.16f, px, 1.55f, 3.82f, Palette.STEEL_DARK)
        }
        b.box(g, 13.8f, 0.18f, 0.18f, 0f, 3.08f, 3.82f, Palette.STEEL_DARK)
        b.box(g, 13.8f, 0.16f, 0.18f, 0f, 0.14f, 3.82f, Palette.STEEL_DARK)
        b.box(g, 6.6f, 2.8f, 0.05f, -3.4f, 1.58f, 3.84f, Palette.GLASS_LIGHT, alpha = 0.22f, gloss = true)
        b.box(g, 4.7f, 2.8f, 0.05f, 4.35f, 1.58f, 3.84f, Palette.GLASS_LIGHT, alpha = 0.22f, gloss = true)
        // daun pintu kaca terbuka ke dalam + gagang
        b.box(g, 1.75f, 2.95f, 0.07f, 2.35f, 1.55f, 3.05f, Palette.GLASS, ry = -68f, gloss = true, alpha = 0.55f)
        b.box(g, 0.05f, 0.7f, 0.05f, 1.78f, 1.45f, 2.42f, Palette.CHROME)
        // keset pintu + pot tanaman di samping pintu
        b.box(g, 1.9f, 0.04f, 0.9f, 0.95f, 0.14f, 3.9f, col(0x7A4A21))
        for (px in listOf(-0.55f, 2.45f)) {
            b.cylinder(g, 0.26f, 0.42f, px, 0.33f, 4.15f, Palette.BRICK)
            b.sphere(g, 0.34f, px, 0.78f, 4.15f, Palette.LEAF, sy = 0.85f)
            b.sphere(g, 0.24f, px + 0.18f, 0.95f, 4.05f, Palette.LEAF_LIGHT, sy = 0.85f)
        }
        // lantai teras
        b.box(g, 15.4f, 0.12f, 3.4f, 0f, 0.06f, 5.3f, Palette.WHITE, tex = "floor_concrete.png")

        // ---- Dagangan di teras ----
        // palet bata merah
        brickPallet(b, g, -6.1f, 5.6f)
        brickPallet(b, g, -4.35f, 5.6f)
        // tumpukan karung semen
        for (layer in 0 until 3) {
            for (i in 0 until 3 - (if (layer == 2) 1 else 0)) {
                b.box(g, 0.78f, 0.22f, 0.52f, -2.2f + i * 0.85f, 0.24f + layer * 0.23f, 5.75f,
                    Palette.WHITE, tex = "cement_bag.png", ry = (i - 1) * 4f + layer * 6f, texFit = true)
            }
        }
        // kaleng cat berjejer di dalam toko (tidak menghalangi pintu)
        val paintColors = listOf(Palette.RED_TOOL, Palette.BLUE_LIFT, col(0xF2C230), col(0x3E7C4F), Palette.WHITE, Palette.ORANGE)
        for (i in 0 until 6) {
            val px = 2.8f + i * 0.42f
            b.cylinder(g, 0.16f, 0.34f, px, 0.29f, 2.9f, Palette.CHROME, gloss = true)
            b.cylinder(g, 0.165f, 0.20f, px, 0.27f, 2.9f, paintColors[i], gloss = true)
            b.cylinder(g, 0.16f, 0.04f, px, 0.48f, 2.9f, Palette.STEEL)
        }
        for (i in 0 until 3) {
            b.cylinder(g, 0.16f, 0.34f, 3.2f + i * 0.42f, 0.66f, 2.9f, Palette.CHROME, gloss = true)
            b.cylinder(g, 0.165f, 0.20f, 3.2f + i * 0.42f, 0.64f, 2.9f, paintColors[i + 2], gloss = true)
        }
        // rak pipa PVC
        for (px in listOf(3.55f, 5.15f)) {
            b.box(g, 0.09f, 1.25f, 0.09f, px, 0.62f, 5.35f, Palette.STEEL_DARK)
            b.box(g, 0.09f, 1.25f, 0.09f, px, 0.62f, 6.15f, Palette.STEEL_DARK)
            b.box(g, 0.09f, 0.09f, 0.90f, px, 0.35f, 5.75f, Palette.STEEL_DARK)
            b.box(g, 0.09f, 0.09f, 0.90f, px, 1.05f, 5.75f, Palette.STEEL_DARK)
        }
        for (row in 0 until 3) {
            for (i in 0 until 4 - row) {
                b.cylinder(g, 0.075f, 2.3f, 4.35f, 0.48f + row * 0.30f, 5.52f + i * 0.17f + row * 0.08f,
                    if (row == 1) col(0xB8C4CC) else Palette.WHITE, rz = 90f, divisions = 14)
            }
        }
        // papan kayu bersandar + besi beton
        for (i in 0 until 5) {
            b.box(g, 0.30f, 3.1f, 0.05f, 6.05f + i * 0.34f, 1.42f, 5.15f,
                Palette.WHITE, tex = "wood_planks.png", rx = -17f)
        }
        for (i in 0 until 7) {
            b.cylinder(g, 0.022f, 3.4f, 6.55f + (i % 3) * 0.07f, 1.55f, 5.95f + (i / 3) * 0.07f,
                Palette.STEEL_DARK, rx = -14f, divisions = 8)
        }
        // gerobak sorong + tumpukan pasir & kerikil di samping
        wheelbarrow(b, g, -6.6f, 6.7f, 24f)
        b.cone(g, 1.0f, 0.85f, 7.3f, 0.43f, 5.9f, Palette.SAND, divisions = 18)
        b.cone(g, 0.8f, 0.70f, 5.9f, 0.35f, 6.1f, col(0x8A8D90), divisions = 18)
        // tangga sandar
        for (sx in listOf(-0.24f, 0.24f)) {
            b.box(g, 0.07f, 3.6f, 0.05f, -7.15f + sx, 1.72f, 4.55f, Palette.CHROME, rx = -15f, gloss = true)
        }
        for (i in 0 until 8) {
            b.box(g, 0.48f, 0.05f, 0.16f, -7.15f, 0.35f + i * 0.42f, 4.55f + (1.72f - (0.35f + i * 0.42f)) * 0.27f,
                Palette.STEEL, rx = -15f)
        }
        // papan harga berdiri
        b.box(g, 0.85f, 1.15f, 0.06f, 3.1f, 0.72f, 7.3f, Palette.WHITE, rx = -8f, ry = -14f)
        b.box(g, 0.85f, 0.28f, 0.07f, 3.1f, 1.12f, 7.32f, green, rx = -8f, ry = -14f)
        for (i in 0 until 4) {
            b.box(g, 0.62f, 0.05f, 0.07f, 3.1f, 0.86f - i * 0.17f, 7.33f, Palette.STEEL_DARK, rx = -8f, ry = -14f)
        }
        return g
    }

    private fun brickPallet(b: AssetBuilder, g: AssetGroup, cx: Float, cz: Float) {
        // palet kayu
        for (i in 0 until 4) {
            b.box(g, 1.35f, 0.05f, 0.16f, cx, 0.14f, cz - 0.42f + i * 0.28f, Palette.WOOD)
        }
        for (px in listOf(-0.55f, 0f, 0.55f)) {
            b.box(g, 0.14f, 0.11f, 1.0f, cx + px, 0.06f, cz, Palette.WOOD_DARK)
        }
        // bata tersusun
        for (layer in 0 until 5) {
            val y = 0.23f + layer * 0.135f
            for (row in 0 until 3) {
                for (i in 0 until 4) {
                    val off = if (layer % 2 == 0) 0f else 0.08f
                    b.box(g, 0.30f, 0.115f, 0.15f,
                        cx - 0.50f + i * 0.335f + off, y, cz - 0.30f + row * 0.30f,
                        if ((i + row + layer) % 5 == 0) col(0xA85A42) else Palette.BRICK)
                }
            }
        }
    }

    private fun wheelbarrow(b: AssetBuilder, g: AssetGroup, x: Float, z: Float, ry: Float) {
        // dibangun lokal lalu diputar manual lewat offset sederhana (hadap +Z, ry kecil)
        val rad = Math.toRadians(ry.toDouble())
        fun lx(dx: Float, dz: Float) = x + (dx * kotlin.math.cos(rad) + dz * kotlin.math.sin(rad)).toFloat()
        fun lz(dx: Float, dz: Float) = z + (-dx * kotlin.math.sin(rad) + dz * kotlin.math.cos(rad)).toFloat()
        b.box(g, 0.72f, 0.34f, 1.15f, lx(0f, 0f), 0.52f, lz(0f, 0f), col(0x2E7D4F), ry = ry, gloss = true)
        b.box(g, 0.62f, 0.10f, 1.02f, lx(0f, 0f), 0.72f, lz(0f, 0f), Palette.SAND, ry = ry)
        b.cylinder(g, 0.19f, 0.09f, lx(0f, 0.68f), 0.19f, lz(0f, 0.68f), Palette.TIRE, rz = 90f, ry = ry, divisions = 18)
        for (sx in listOf(-0.28f, 0.28f)) {
            b.tube(g, Vector3(lx(sx, -0.45f), 0.48f, lz(sx, -0.45f)),
                Vector3(lx(sx, -1.05f), 0.62f, lz(sx, -1.05f)), 0.028f, Palette.WOOD_DARK)
            b.box(g, 0.06f, 0.42f, 0.06f, lx(sx, -0.42f), 0.21f, lz(sx, -0.42f), Palette.STEEL_DARK, ry = ry)
        }
    }

    /** Toko suku cadang Bu Ratna (kiri bengkel). */
    fun tokoSukuCadang(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 10f, 4.2f, 7f, 0f, 2.1f, 0f, col(0xE8DCC8))
        b.box(g, 10.8f, 0.16f, 8.0f, 0f, 4.45f, 0.2f, Palette.WHITE, tex = "roof_metal.png", rx = 6f)
        signBoard(b, g, "sign_suku_cadang.png", 8.6f, 1.45f, 0f, 4.95f, 3.6f)
        b.box(g, 9.6f, 0.09f, 2.2f, 0f, 2.95f, 4.35f, Palette.WHITE, tex = "awning_orange.png", rx = 15f)
        windowUnit(b, g, -2.9f, 1.65f, 3.53f, 3.6f, 2.2f)
        windowUnit(b, g, 3.1f, 1.65f, 3.53f, 2.6f, 2.2f)
        b.box(g, 1.15f, 2.5f, 0.12f, 0.55f, 1.25f, 3.53f, Palette.WOOD_DARK)
        b.sphere(g, 0.05f, 0.95f, 1.25f, 3.63f, Palette.CHROME, gloss = true)
        // etalase ban & velg di teras
        mergeInto(g, AlatBengkelAsset.tumpukanBan(b, 3), -3.6f, 4.9f, 12f)
        for (i in 0 until 3) {
            b.cylinder(g, 0.30f, 0.16f, 2.2f + i * 0.78f, 0.32f, 4.85f, Palette.CHROME, rx = 82f, gloss = true)
            b.cylinder(g, 0.12f, 0.17f, 2.2f + i * 0.78f, 0.32f, 4.85f, Palette.STEEL_DARK, rx = 82f)
        }
        return g
    }

    /** SPBU kecil: kanopi, tiang, pompa bahan bakar. */
    fun spbu(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 8f, 3.6f, 6f, 0f, 1.8f, -2.5f, Palette.WHITE)
        b.box(g, 8.4f, 0.5f, 6.4f, 0f, 3.85f, -2.5f, col(0xC01616))
        signBoard(b, g, "sign_spbu.png", 6.4f, 1.15f, 0f, 4.55f, 0.6f)
        windowUnit(b, g, -1.9f, 1.7f, 0.53f, 2.6f, 1.9f)
        b.box(g, 1.1f, 2.4f, 0.12f, 1.6f, 1.2f, 0.53f, Palette.GLASS, gloss = true)
        // kanopi pompa
        b.box(g, 10.5f, 0.35f, 6.5f, 0f, 4.35f, 4.6f, Palette.WHITE, gloss = true)
        b.box(g, 10.5f, 0.42f, 0.25f, 0f, 4.30f, 7.85f, col(0xC01616))
        b.box(g, 10.5f, 0.42f, 0.25f, 0f, 4.30f, 1.35f, col(0xC01616))
        for (px in listOf(-4.6f, 4.6f)) for (pz in listOf(2.2f, 7.0f)) {
            b.cylinder(g, 0.17f, 4.2f, px, 2.1f, pz, Palette.CHROME, gloss = true)
            b.cylinder(g, 0.22f, 0.7f, px, 0.35f, pz, col(0xC01616))
        }
        // pulau pompa
        b.box(g, 5.6f, 0.16f, 1.5f, 0f, 0.08f, 4.6f, Palette.CONCRETE)
        for (px in listOf(-1.7f, 0f, 1.7f)) {
            b.box(g, 0.72f, 1.45f, 0.55f, px, 0.88f, 4.6f, Palette.WHITE, gloss = true)
            b.box(g, 0.72f, 0.30f, 0.57f, px, 1.48f, 4.6f, col(0xC01616))
            b.box(g, 0.48f, 0.36f, 0.04f, px, 1.18f, 4.90f, col(0x1B2A3A), emissive = true)
            b.box(g, 0.40f, 0.10f, 0.04f, px, 0.88f, 4.90f, Palette.YELLOW_LINE)
            b.tube(g, Vector3(px + 0.38f, 1.25f, 4.6f), Vector3(px + 0.52f, 0.55f, 4.75f), 0.032f, Palette.BLACK)
            b.box(g, 0.09f, 0.30f, 0.12f, px + 0.42f, 1.02f, 4.78f, Palette.BLACK, rz = 8f)
        }
        // tiang harga
        b.cylinder(g, 0.09f, 4.6f, 6.2f, 2.3f, 7.6f, Palette.STEEL_DARK)
        b.box(g, 1.25f, 1.9f, 0.16f, 6.2f, 4.35f, 7.6f, Palette.WHITE, gloss = true)
        b.box(g, 1.25f, 0.42f, 0.18f, 6.2f, 5.08f, 7.6f, col(0xC01616))
        for (i in 0 until 3) {
            b.box(g, 0.95f, 0.30f, 0.05f, 6.2f, 4.55f - i * 0.48f, 7.70f, col(0x1B2A3A), emissive = true)
        }
        return g
    }

    /**
     * Rumah tinggal: atap genteng, teras, fondasi, pagar+gerbang,
     * jalur masuk, taman depan, mailbox. Hadap +Z; badan 9x7 m,
     * teras sampai z 5,3 dan pagar depan z 5,5 (footprint audit
     * badan+teras), pagar samping x +-4,85, belakang z -3,65.
     * Warna dinding/atap/aksen bisa divariasikan per rumah.
     */
    fun rumah(
        b: AssetBuilder,
        wall: Color = col(0xF0E4CC),
        roof: Color = col(0xA84A32),
        accent: Color = Palette.WOOD_DARK
    ): AssetGroup {
        val g = AssetGroup()
        // fondasi beton + badan + band bata bawah
        b.box(g, 9.3f, 0.35f, 7.3f, 0f, 0.17f, 0f, Palette.CONCRETE)
        b.box(g, 9f, 3.6f, 7f, 0f, 1.8f, 0f, wall)
        b.box(g, 9.1f, 0.8f, 7.1f, 0f, 0.4f, 0f, Palette.WHITE, tex = "wall_brick.png")
        // atap pelana genteng + lisplang aksen
        b.box(g, 10.0f, 0.16f, 4.6f, 0f, 4.55f, -1.85f, roof, rx = -26f)
        b.box(g, 10.0f, 0.16f, 4.6f, 0f, 4.55f, 1.85f, roof, rx = 26f)
        b.box(g, 10.0f, 0.20f, 0.4f, 0f, 5.52f, 0f, accent)
        detail(b.box(g, 9.6f, 0.14f, 0.10f, 0f, 3.68f, 3.56f, accent))
        // teras + tiang + atap teras
        b.box(g, 6.5f, 0.14f, 1.9f, 0f, 0.07f, 4.4f, Palette.CONCRETE)
        b.box(g, 6.8f, 0.12f, 2.2f, 0f, 2.85f, 4.4f, roof, rx = 10f)
        for (px in listOf(-3.0f, 3.0f)) {
            b.cylinder(g, 0.09f, 2.75f, px, 1.38f, 5.15f, Palette.WHITE)
        }
        // pintu + jendela + lampu teras kecil
        b.box(g, 1.15f, 2.35f, 0.12f, 0f, 1.18f, 3.53f, accent, tex = "wood_planks.png")
        detail(b.sphere(g, 0.05f, 0.42f, 1.18f, 3.63f, Palette.CHROME, gloss = true), 2)
        windowUnit(b, g, -2.8f, 1.85f, 3.53f, 1.7f, 1.5f)
        windowUnit(b, g, 2.8f, 1.85f, 3.53f, 1.7f, 1.5f)
        detail(b.box(g, 0.16f, 0.22f, 0.10f, 0.85f, 2.45f, 3.58f, Palette.HEADLIGHT, emissive = true))
        // jalur masuk: lempeng batu dari gerbang ke pintu (di atas teras/halaman)
        for (i in 0 until 3) {
            detail(b.box(g, 1.25f, 0.05f, 0.55f, 0f, 0.16f, 3.95f + i * 0.62f, Palette.CURB))
        }
        // kursi teras + pot tanaman
        for (cx in listOf(-2.2f, 2.2f)) {
            detail(b.box(g, 0.62f, 0.08f, 0.58f, cx, 0.48f, 4.55f, Palette.WOOD))
            detail(b.box(g, 0.62f, 0.70f, 0.08f, cx, 0.85f, 4.28f, Palette.WOOD, rx = -8f))
            for (lx in listOf(-0.25f, 0.25f)) {
                detail(b.box(g, 0.07f, 0.48f, 0.07f, cx + lx, 0.24f, 4.78f, Palette.WOOD_DARK))
            }
        }
        for (px in listOf(-3.7f, 3.7f)) {
            detail(b.cylinder(g, 0.26f, 0.42f, px, 0.21f, 5.0f, Palette.BRICK, divisions = 12))
            detail(b.sphere(g, 0.34f, px, 0.68f, 5.0f, Palette.LEAF, sy = 0.85f))
            detail(b.sphere(g, 0.24f, px + 0.18f, 0.88f, 4.92f, Palette.LEAF_LIGHT))
        }
        // taman depan: bedeng bunga di kiri-kanan jalur masuk
        for (side in listOf(-1f, 1f)) {
            detail(b.box(g, 2.6f, 0.18f, 0.85f, side * 2.55f, 0.09f, 5.05f, Palette.WOOD_DARK))
            detail(b.box(g, 2.45f, 0.10f, 0.70f, side * 2.55f, 0.20f, 5.05f, Palette.GRASS_DARK))
            for (i in 0 until 4) {
                detail(b.sphere(g, 0.13f, side * (1.55f + i * 0.65f), 0.34f, 5.05f,
                    if (i % 2 == 0) Palette.LEAF_LIGHT else col(0xE86A9A), sy = 0.8f), 2)
            }
        }
        // pagar keliling rendah + gerbang depan (celah x -0,8..0,8)
        val fence = col(0x8A6A52)
        fun fenceRun(x1: Float, z1: Float, x2: Float, z2: Float) {
            val len = kotlin.math.max(kotlin.math.abs(x2 - x1), kotlin.math.abs(z2 - z1))
            val alongX = kotlin.math.abs(x2 - x1) >= kotlin.math.abs(z2 - z1)
            detail(b.box(g, if (alongX) len else 0.09f, 0.55f, if (alongX) 0.09f else len,
                (x1 + x2) / 2f, 0.42f, (z1 + z2) / 2f, fence))
            detail(b.box(g, if (alongX) len else 0.13f, 0.08f, if (alongX) 0.13f else len,
                (x1 + x2) / 2f, 0.74f, (z1 + z2) / 2f, accent))
            val posts = (len / 2.4f).toInt().coerceAtLeast(1)
            for (i in 0..posts) {
                val t = i.toFloat() / posts
                detail(b.box(g, 0.14f, 0.92f, 0.14f,
                    x1 + (x2 - x1) * t, 0.46f, z1 + (z2 - z1) * t, accent))
            }
        }
        fenceRun(-4.85f, 5.5f, -0.8f, 5.5f)
        fenceRun(0.8f, 5.5f, 4.85f, 5.5f)
        fenceRun(-4.85f, -3.65f, -4.85f, 5.5f)
        fenceRun(4.85f, -3.65f, 4.85f, 5.5f)
        fenceRun(-4.85f, -3.65f, 4.85f, -3.65f)
        // daun gerbang setengah terbuka + mailbox di samping gerbang
        detail(b.box(g, 1.5f, 0.62f, 0.06f, -0.15f, 0.45f, 5.28f, Palette.STEEL_DARK, ry = 32f))
        detail(b.cylinder(g, 0.045f, 0.95f, 1.15f, 0.48f, 5.35f, Palette.STEEL_DARK, divisions = 8))
        detail(b.box(g, 0.42f, 0.30f, 0.28f, 1.15f, 1.08f, 5.35f, col(0xB3271E), gloss = true))
        detail(b.box(g, 0.46f, 0.07f, 0.32f, 1.15f, 1.26f, 5.35f, Palette.STEEL_DARK))
        return g
    }

    /** Bengkel pesaing Bara Motor: shutter, ban, drum. */
    fun bengkelPesaing(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 11f, 4.4f, 8f, 0f, 2.2f, 0f, col(0x4A4E55))
        b.box(g, 11.8f, 0.16f, 8.8f, 0f, 4.65f, 0.2f, Palette.WHITE, tex = "roof_metal.png", rx = 5f)
        signBoard(b, g, "sign_bengkel_pesaing.png", 8.8f, 1.5f, 0f, 5.35f, 4.1f)
        for (i in 0 until 10) {
            b.box(g, 6.4f, 0.30f, 0.08f, -1.6f, 0.35f + i * 0.32f, 4.03f,
                if (i % 2 == 0) Palette.STEEL else col(0x8B939C), gloss = true)
        }
        windowUnit(b, g, 3.9f, 2.2f, 4.03f, 2.2f, 1.6f)
        b.box(g, 1.1f, 2.4f, 0.12f, 3.9f, 1.2f, 4.03f, Palette.BLACK)
        mergeInto(g, AlatBengkelAsset.tumpukanBan(b, 5), 5.6f, 4.8f, -8f)
        mergeInto(g, AlatBengkelAsset.drumOli(b, Palette.BLACK), -5.9f, 4.7f, 20f)
        // fondasi + apron beton depan + lis merah fasad
        b.box(g, 11.3f, 0.32f, 8.3f, 0f, 0.16f, 0f, Palette.CONCRETE)
        b.box(g, 11.6f, 0.07f, 2.0f, 0f, 0.035f, 5.0f, Palette.CONCRETE, tex = "floor_concrete.png")
        detail(b.box(g, 11.1f, 0.20f, 0.08f, 0f, 3.62f, 4.04f, col(0xC01616), gloss = true))
        detail(b.box(g, 11.1f, 0.12f, 0.08f, 0f, 3.40f, 4.04f, Palette.WHITE))
        return g
    }


    /** Ruko dua lantai generik untuk blok kota baru (warna bervariasi). */
    fun ruko(b: AssetBuilder, wall: Color, awning: Color): AssetGroup {
        val g = AssetGroup()
        b.box(g, 9f, 6.4f, 7f, 0f, 3.2f, 0f, wall)
        b.box(g, 9.4f, 0.35f, 7.4f, 0f, 6.55f, 0f, Palette.STEEL_DARK)
        b.box(g, 9.2f, 0.28f, 7.2f, 0f, 3.35f, 0f, Palette.WHITE)
        // etalase + pintu lantai dasar
        windowUnit(b, g, -2.4f, 1.55f, 3.53f, 3.8f, 2.3f)
        b.box(g, 1.2f, 2.5f, 0.12f, 2.6f, 1.25f, 3.53f, Palette.GLASS, gloss = true)
        b.box(g, 8.6f, 0.09f, 2.0f, 0f, 2.95f, 4.35f, awning, rx = 14f)
        // jendela lantai atas + balkon kecil
        for (wx in listOf(-2.8f, 0f, 2.8f)) {
            windowUnit(b, g, wx, 4.9f, 3.53f, 1.6f, 1.5f)
        }
        b.box(g, 3.2f, 0.12f, 0.9f, 0f, 4.05f, 3.95f, Palette.CONCRETE)
        for (i in 0 until 7) {
            b.box(g, 0.05f, 0.55f, 0.05f, -1.5f + i * 0.5f, 4.38f, 4.35f, Palette.STEEL_DARK)
        }
        b.box(g, 3.2f, 0.06f, 0.06f, 0f, 4.68f, 4.35f, Palette.STEEL_DARK)
        // papan nama polos berwarna + AC outdoor
        b.box(g, 6.4f, 0.95f, 0.14f, 0f, 5.95f, 3.58f, awning, gloss = true)
        b.box(g, 0.85f, 0.65f, 0.35f, 3.4f, 4.35f, 3.65f, Palette.WHITE)
        b.cylinder(g, 0.24f, 0.06f, 3.4f, 4.35f, 3.85f, Palette.STEEL_DARK, rx = 90f, divisions = 16)
        // fondasi + undakan etalase + garis papan nama + gagang pintu
        b.box(g, 9.3f, 0.32f, 7.3f, 0f, 0.16f, 0f, Palette.CONCRETE)
        b.box(g, 8.8f, 0.10f, 1.1f, 0f, 0.05f, 4.05f, Palette.CURB)
        detail(b.box(g, 6.4f, 0.16f, 0.05f, 0f, 5.72f, 3.67f, Palette.WHITE))
        detail(b.box(g, 4.6f, 0.13f, 0.05f, -0.6f, 6.12f, 3.67f, Palette.WHITE), 2)
        detail(b.box(g, 0.05f, 0.55f, 0.05f, 2.18f, 1.25f, 3.62f, Palette.CHROME, gloss = true), 2)
        detail(b.box(g, 9.15f, 0.14f, 0.08f, 0f, 3.02f, 3.54f, awning, gloss = true))
        return g
    }

    /** Pohon peneduh jalan. */
    fun pohon(b: AssetBuilder, scale: Float = 1f): AssetGroup {
        val g = AssetGroup()
        g.scaleFactor = scale
        b.cylinder(g, 0.16f, 1.9f, 0f, 0.95f, 0f, Palette.TRUNK, divisions = 12)
        b.tube(g, Vector3(0f, 1.55f, 0f), Vector3(0.55f, 2.35f, 0.15f), 0.07f, Palette.TRUNK)
        b.tube(g, Vector3(0f, 1.70f, 0f), Vector3(-0.50f, 2.45f, -0.10f), 0.07f, Palette.TRUNK)
        b.sphere(g, 1.15f, 0f, 3.05f, 0f, Palette.LEAF, sy = 0.92f)
        b.sphere(g, 0.82f, 0.78f, 2.62f, 0.25f, Palette.LEAF_LIGHT)
        b.sphere(g, 0.78f, -0.75f, 2.72f, -0.20f, Palette.LEAF)
        b.sphere(g, 0.66f, 0.15f, 3.75f, -0.30f, Palette.LEAF_LIGHT)
        b.cylinder(g, 0.55f, 0.16f, 0f, 0.08f, 0f, Palette.CONCRETE, divisions = 18)
        return g
    }

    /** Lampu jalan. */
    fun lampuJalan(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.09f, 5.2f, 0f, 2.6f, 0f, Palette.STEEL_DARK, divisions = 12)
        b.cylinder(g, 0.20f, 0.5f, 0f, 0.25f, 0f, Palette.STEEL_DARK, divisions = 12)
        b.tube(g, Vector3(0f, 5.15f, 0f), Vector3(0f, 5.45f, 1.35f), 0.055f, Palette.STEEL_DARK)
        b.box(g, 0.34f, 0.14f, 0.85f, 0f, 5.42f, 1.55f, Palette.STEEL_DARK)
        // kepala lampu: material unik + lightKind 3 supaya WorkshopWorld3D
        // bisa menyalakannya malam hari (part ini tidak ikut merge statis)
        val head = b.box(g, 0.26f, 0.06f, 0.72f, 0f, 5.34f, 1.55f,
            Palette.HEADLIGHT, emissive = true, unique = true)
        head.lightKind = 3
        return g
    }

    /** Semak hias. */
    fun semak(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.sphere(g, 0.48f, 0f, 0.40f, 0f, Palette.LEAF, sy = 0.78f)
        b.sphere(g, 0.36f, 0.42f, 0.34f, 0.12f, Palette.LEAF_LIGHT, sy = 0.8f)
        b.sphere(g, 0.32f, -0.40f, 0.32f, -0.08f, Palette.LEAF, sy = 0.8f)
        for (i in 0 until 6) {
            val a = i * 1.05f
            b.sphere(g, 0.055f, kotlin.math.cos(a) * 0.42f, 0.55f + (i % 3) * 0.09f,
                kotlin.math.sin(a) * 0.36f, col(0xE86A9A), emissive = true)
        }
        return g
    }

    /**
     * Gudang/industri kecil: badan 11x7 m, atap seng miring, pintu
     * geser besar + loading dock di depan (+Z), ventilasi, drum/palet.
     */
    fun gudang(b: AssetBuilder, wall: Color, accent: Color): AssetGroup {
        val g = AssetGroup()
        b.box(g, 11.3f, 0.35f, 7.3f, 0f, 0.17f, 0f, Palette.CONCRETE)
        b.box(g, 11f, 4.6f, 7f, 0f, 2.3f, 0f, wall)
        b.box(g, 11.1f, 0.9f, 7.1f, 0f, 0.45f, 0f, accent)
        // atap seng satu miring + lis
        b.box(g, 11.7f, 0.14f, 7.9f, 0f, 4.95f, 0.1f, Palette.WHITE, tex = "roof_metal.png", rx = 6f)
        detail(b.box(g, 11.7f, 0.30f, 0.12f, 0f, 4.62f, 3.98f, accent, gloss = true))
        // pintu geser besar berbilah + rel
        for (i in 0 until 8) {
            detail(b.box(g, 4.6f, 0.34f, 0.08f, -2.2f, 0.75f + i * 0.36f, 3.54f,
                if (i % 2 == 0) Palette.STEEL else col(0x8B939C), gloss = true))
        }
        detail(b.box(g, 5.0f, 0.10f, 0.12f, -2.2f, 3.78f, 3.56f, Palette.STEEL_DARK))
        // pintu orang + jendela tinggi + ventilasi
        b.box(g, 1.05f, 2.3f, 0.12f, 3.4f, 1.15f, 3.54f, Palette.STEEL_DARK)
        detail(b.sphere(g, 0.05f, 3.05f, 1.15f, 3.63f, Palette.CHROME, gloss = true), 2)
        windowUnit(b, g, 1.2f, 3.35f, 3.54f, 2.0f, 0.9f)
        windowUnit(b, g, 4.3f, 3.35f, 3.54f, 1.4f, 0.9f)
        for (i in 0 until 3) {
            detail(b.box(g, 1.6f, 0.09f, 0.06f, -4.4f, 3.9f + i * 0.18f, 3.54f, Palette.STEEL_DARK))
        }
        // loading dock + tangga kecil + palet & drum di apron
        b.box(g, 6.4f, 0.55f, 1.1f, -1.6f, 0.28f, 4.05f, Palette.CONCRETE)
        detail(b.box(g, 6.4f, 0.10f, 0.14f, -1.6f, 0.60f, 4.62f, Palette.YELLOW_LINE))
        for (i in 0 until 3) {
            detail(b.box(g, 0.9f, 0.16f, 0.34f, 2.3f, 0.10f + i * 0.17f, 4.45f - i * 0.30f, Palette.CONCRETE))
        }
        for (i in 0 until 3) {
            detail(b.box(g, 1.15f, 0.09f, 1.0f, 4.35f, 0.16f + i * 0.13f, 4.25f, Palette.WOOD, ry = i * 7f))
        }
        mergeInto(g, AlatBengkelAsset.drumOli(b, accent), -5.0f, 4.35f, 15f)
        // papan nama polos berwarna aksen
        detail(b.box(g, 5.6f, 0.85f, 0.14f, 0.6f, 4.15f, 3.60f, accent, gloss = true))
        detail(b.box(g, 4.2f, 0.16f, 0.05f, 0.3f, 4.28f, 3.70f, Palette.WHITE), 2)
        detail(b.box(g, 3.0f, 0.13f, 0.05f, -0.2f, 4.02f, 3.70f, Palette.WHITE), 2)
        return g
    }

    /** Bangku taman: dudukan kayu + sandaran + kaki besi. Hadap +Z. */
    fun bangku(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (i in 0 until 3) {
            detail(b.box(g, 1.9f, 0.06f, 0.16f, 0f, 0.46f, -0.20f + i * 0.20f, Palette.WOOD))
        }
        for (i in 0 until 2) {
            detail(b.box(g, 1.9f, 0.15f, 0.05f, 0f, 0.72f + i * 0.24f, -0.30f - i * 0.05f, Palette.WOOD, rx = -12f))
        }
        for (side in listOf(-1f, 1f)) {
            detail(b.box(g, 0.08f, 0.46f, 0.55f, side * 0.82f, 0.23f, 0f, Palette.STEEL_DARK))
            detail(b.box(g, 0.08f, 0.62f, 0.08f, side * 0.82f, 0.72f, -0.30f, Palette.STEEL_DARK, rx = -12f))
            detail(b.box(g, 0.08f, 0.06f, 0.55f, side * 0.82f, 0.66f, 0.02f, Palette.WOOD_DARK))
        }
        return g
    }

    /** Rambu berhenti: tiang + papan segi delapan merah-putih. Hadap +Z. */
    fun rambuStop(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.045f, 2.6f, 0f, 1.3f, 0f, Palette.STEEL, divisions = 10)
        detail(b.box(g, 0.72f, 0.72f, 0.05f, 0f, 2.55f, 0f, col(0xC01616), rz = 0f, gloss = true))
        detail(b.box(g, 0.72f, 0.72f, 0.04f, 0f, 2.55f, -0.01f, col(0xC01616), rz = 45f, gloss = true))
        detail(b.box(g, 0.46f, 0.14f, 0.03f, 0f, 2.55f, 0.045f, Palette.WHITE), 2)
        return g
    }

    /** Rambu penunjuk arah distrik: tiang + papan warna + panah putih. */
    fun rambuArah(b: AssetBuilder, board: Color, arrowRight: Boolean = true): AssetGroup {
        val g = AssetGroup()
        val dir = if (arrowRight) 1f else -1f
        b.cylinder(g, 0.05f, 2.9f, 0f, 1.45f, 0f, Palette.STEEL_DARK, divisions = 10)
        detail(b.box(g, 1.7f, 0.52f, 0.07f, dir * 0.35f, 2.62f, 0f, board, gloss = true))
        detail(b.box(g, 0.95f, 0.13f, 0.03f, dir * 0.18f, 2.70f, 0.055f, Palette.WHITE), 2)
        detail(b.box(g, 0.65f, 0.11f, 0.03f, dir * 0.03f, 2.50f, 0.055f, Palette.WHITE), 2)
        detail(b.cone(g, 0.17f, 0.34f, dir * 0.95f, 2.62f, 0.055f, Palette.WHITE, rz = dir * -90f, divisions = 10), 2)
        detail(b.box(g, 1.7f, 0.52f, 0.07f, dir * 0.35f, 2.02f, 0f, Palette.WHITE, gloss = true))
        detail(b.box(g, 1.05f, 0.12f, 0.03f, dir * 0.22f, 2.02f, 0.055f, board), 2)
        return g
    }

    /** Air mancur taman sederhana: bak bundar, pilar, pancuran tipis. */
    fun airMancur(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 2.3f, 0.55f, 0f, 0.28f, 0f, Palette.CONCRETE, divisions = 20)
        b.cylinder(g, 2.05f, 0.14f, 0f, 0.52f, 0f, col(0x4E9BB8), divisions = 20, gloss = true, alpha = 0.85f)
        b.cylinder(g, 0.30f, 1.15f, 0f, 0.95f, 0f, Palette.CURB, divisions = 14)
        b.cylinder(g, 0.85f, 0.16f, 0f, 1.58f, 0f, Palette.CONCRETE, divisions = 16)
        b.cylinder(g, 0.72f, 0.08f, 0f, 1.68f, 0f, col(0x6FB6CC), divisions = 16, alpha = 0.85f)
        detail(b.sphere(g, 0.20f, 0f, 1.92f, 0f, Palette.CURB))
        // pancuran: kerucut air tipis transparan (detail, hilang dari jauh)
        detail(b.cone(g, 0.55f, 0.85f, 0f, 1.55f, 0f, col(0xBFE3F2), divisions = 14, emissive = true))
        for (i in 0 until 6) {
            val a = i * 1.047f
            detail(b.cylinder(g, 0.035f, 0.75f, kotlin.math.cos(a) * 0.85f, 1.18f,
                kotlin.math.sin(a) * 0.85f, col(0xBFE3F2), divisions = 6, alpha = 0.7f), 2)
        }
        return g
    }

    /** Gedung latar sederhana di luar tembok kota (pengisi skyline). */
    fun gedungLatar(b: AssetBuilder, w: Float, h: Float, d: Float, color: Color): AssetGroup {
        val g = AssetGroup()
        b.box(g, w, h, d, 0f, h / 2f, 0f, color)
        b.box(g, w + 0.5f, 0.35f, d + 0.5f, 0f, h + 0.17f, 0f, Palette.STEEL_DARK)
        val cols = (w / 1.7f).toInt().coerceAtLeast(2)
        val rows = (h / 2.1f).toInt().coerceAtLeast(2)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val wx = -w / 2f + (c + 0.5f) * (w / cols)
                val wy = 1.4f + r * ((h - 2.2f) / rows.coerceAtLeast(1))
                val lit = (r * 7 + c * 3) % 4 == 0
                b.box(g, 0.95f, 1.25f, 0.08f, wx, wy, d / 2f + 0.03f,
                    if (lit) col(0xFFE2A0) else Palette.GLASS, emissive = lit, gloss = true)
            }
        }
        return g
    }

    // ===== Update v11: humanisasi kota (statis, ikut merge) =====
    // Properti kecil asimetris khas lingkungan Indonesia supaya kota
    // tidak terasa generik. Semua hadap +Z, alas y=0, part kecil detail.

    /** Rangka spanduk usaha: dua tiang bambu/kayu + palang; kain bertulis
     *  ditambah dunia sebagai panel tekstur prosedural di antaranya. */
    fun rangkaSpanduk(b: AssetBuilder, width: Float = 3.4f, height: Float = 2.5f): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-width / 2f, width / 2f)) {
            b.cylinder(g, 0.045f, height, sx, height / 2f, 0f, Palette.WOOD_DARK, divisions = 8)
            detail(b.cylinder(g, 0.16f, 0.22f, sx, 0.11f, 0f, Palette.CONCRETE, divisions = 10))
        }
        detail(b.cylinder(g, 0.03f, width + 0.2f, 0f, height - 0.06f, 0f, Palette.WOOD_DARK, rz = 90f, divisions = 8))
        detail(b.cylinder(g, 0.025f, width, 0f, height - 1.02f, 0f, Palette.WOOD_DARK, rz = 90f, divisions = 8))
        return g
    }

    /** Gerobak warung kopi pinggir jalan: etalase, termos, payung, bangku. */
    fun gerobakKopi(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        val kayu = col(0x7A5230)
        // badan gerobak + roda sepeda + kaki penyangga
        b.box(g, 1.7f, 0.85f, 0.75f, 0f, 0.78f, 0f, kayu, tex = "wood_planks.png")
        b.box(g, 1.82f, 0.06f, 0.86f, 0f, 1.24f, 0f, Palette.WOOD_DARK)
        for (sx in listOf(-0.72f, 0.72f)) {
            b.cylinder(g, 0.34f, 0.05f, sx, 0.34f, -0.30f, Palette.TIRE, rz = 90f, divisions = 18)
            detail(b.cylinder(g, 0.05f, 0.07f, sx, 0.34f, -0.30f, Palette.CHROME, rz = 90f, divisions = 10))
            detail(b.box(g, 0.06f, 0.42f, 0.06f, sx, 0.21f, 0.32f, Palette.STEEL_DARK))
        }
        detail(b.tube(g, Vector3(-0.85f, 0.95f, -0.2f), Vector3(-1.35f, 0.85f, -0.2f), 0.03f, Palette.STEEL_DARK))
        detail(b.tube(g, Vector3(-0.85f, 0.95f, 0.2f), Vector3(-1.35f, 0.85f, 0.2f), 0.03f, Palette.STEEL_DARK))
        // etalase kaca kecil + toples kopi/gula + termos + gelas
        detail(b.box(g, 0.85f, 0.42f, 0.55f, -0.38f, 1.48f, 0f, Palette.GLASS_LIGHT, alpha = 0.25f, gloss = true))
        detail(b.box(g, 0.90f, 0.05f, 0.60f, -0.38f, 1.72f, 0f, kayu))
        for (i in 0 until 3) {
            detail(b.cylinder(g, 0.09f, 0.24f, -0.66f + i * 0.28f, 1.40f, 0.05f,
                listOf(col(0x3A2A1E), Palette.WHITE, col(0xD9A441))[i], divisions = 12, gloss = true), 2)
        }
        detail(b.cylinder(g, 0.13f, 0.40f, 0.48f, 1.47f, -0.12f, col(0xC0392B), divisions = 14, gloss = true))
        detail(b.cylinder(g, 0.09f, 0.08f, 0.48f, 1.71f, -0.12f, Palette.WHITE, divisions = 12))
        for (i in 0 until 3) {
            detail(b.cylinder(g, 0.04f, 0.10f, 0.30f + i * 0.14f, 1.32f, 0.28f,
                Palette.GLASS_LIGHT, divisions = 8, alpha = 0.55f), 2)
        }
        // payung tenda miring sedikit (tidak simetris, manusiawi)
        detail(b.cylinder(g, 0.035f, 2.3f, 0.55f, 1.15f, -0.55f, Palette.WOOD_DARK, rz = 4f, divisions = 8))
        b.cone(g, 1.35f, 0.42f, 0.46f, 2.42f, -0.55f, col(0x2E7D4F), rz = 4f, divisions = 14)
        detail(b.cone(g, 1.36f, 0.20f, 0.46f, 2.30f, -0.55f, col(0xE8E0C8), rz = 4f, divisions = 14))
        // bangku plastik + ember cuci gelas di depan
        for ((bx, bc) in listOf(-0.55f to col(0x1F5FA8), 0.35f to col(0xC0392B))) {
            detail(b.box(g, 0.36f, 0.05f, 0.34f, bx, 0.42f, 0.85f, bc, ry = bx * 14f, gloss = true))
            for (lx in listOf(-0.14f, 0.14f)) for (lz in listOf(-0.13f, 0.13f)) {
                detail(b.box(g, 0.045f, 0.42f, 0.045f, bx + lx, 0.21f, 0.85f + lz, bc), 2)
            }
        }
        detail(b.cylinder(g, 0.17f, 0.28f, 1.05f, 0.14f, 0.45f, col(0x39434E), divisions = 12))
        return g
    }

    /** Jemuran pakaian: dua tiang, tali melendut, baju warna-warni. */
    fun jemuran(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-1.6f, 1.6f)) {
            b.cylinder(g, 0.04f, 2.0f, sx, 1.0f, 0f, Palette.WOOD_DARK, divisions = 8)
            detail(b.box(g, 0.5f, 0.05f, 0.05f, sx, 1.92f, 0f, Palette.WOOD_DARK))
        }
        // dua tali melendut (segmen tube menurun ke tengah)
        for (ty in listOf(1.92f, 1.62f)) {
            detail(b.tube(g, Vector3(-1.6f, ty, 0f), Vector3(0f, ty - 0.14f, 0.03f), 0.012f, Palette.WHITE))
            detail(b.tube(g, Vector3(0f, ty - 0.14f, 0.03f), Vector3(1.6f, ty, 0f), 0.012f, Palette.WHITE))
        }
        val baju = listOf(col(0xC0392B), col(0xE8E0C8), col(0x2E7FB8), col(0xF2C230),
            col(0x7D8B6A), col(0xE86A9A), col(0x5C6650))
        for (i in 0 until 5) {
            val bx = -1.25f + i * 0.62f
            val sag = 0.14f * (1f - kotlin.math.abs(bx) / 1.6f)
            detail(b.box(g, 0.46f, 0.62f, 0.03f, bx, 1.92f - sag - 0.32f, 0.02f,
                baju[i % baju.size], rz = (i % 3 - 1) * 3f, tex = "fabric_weave.png"))
            detail(b.box(g, 0.50f, 0.10f, 0.032f, bx, 1.92f - sag - 0.10f, 0.02f,
                baju[i % baju.size], tex = "fabric_weave.png"), 2)
        }
        for (i in 0 until 3) {
            val bx = -0.85f + i * 0.80f
            val sag = 0.14f * (1f - kotlin.math.abs(bx) / 1.6f)
            detail(b.box(g, 0.58f, 0.44f, 0.03f, bx, 1.62f - sag - 0.23f, -0.02f,
                baju[(i + 3) % baju.size], rz = (1 - i) * 2.5f, tex = "fabric_weave.png"))
        }
        // ember cucian di bawah
        detail(b.cylinder(g, 0.24f, 0.30f, 0.9f, 0.15f, 0.35f, col(0x2E7FB8), divisions = 14))
        detail(b.sphere(g, 0.19f, 0.9f, 0.32f, 0.35f, Palette.WHITE, sy = 0.45f, segW = 10, segH = 8), 2)
        return g
    }

    /** Antena TV atap: tiang + elemen horizontal bertingkat. */
    fun antenaTv(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.03f, 2.4f, 0f, 1.2f, 0f, Palette.STEEL_DARK, divisions = 8)
        detail(b.cylinder(g, 0.016f, 1.1f, 0f, 2.15f, 0f, Palette.STEEL, rx = 90f, divisions = 6))
        for (i in 0 until 5) {
            val w = 0.85f - i * 0.13f
            detail(b.cylinder(g, 0.011f, w, 0f, 2.15f, -0.48f + i * 0.24f, Palette.CHROME,
                rz = 90f, divisions = 6), 2)
        }
        detail(b.tube(g, Vector3(0f, 2.0f, 0.1f), Vector3(0.25f, 0.2f, 0.45f), 0.012f, Palette.BLACK))
        return g
    }

    /** Parabola kecil di atap/dinding, miring menghadap langit. */
    fun parabola(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.cylinder(g, 0.04f, 0.85f, 0f, 0.42f, 0f, Palette.STEEL_DARK, divisions = 8)
        detail(b.box(g, 0.30f, 0.08f, 0.30f, 0f, 0.04f, 0f, Palette.CONCRETE))
        // piringan: bola gepeng miring + lengan LNB
        b.sphere(g, 0.55f, 0f, 1.05f, 0.10f, col(0xD8DDE2), rx = -38f, sy = 1f, sz = 0.28f,
            gloss = true, segW = 16, segH = 12)
        detail(b.tube(g, Vector3(0f, 0.95f, 0.12f), Vector3(0f, 1.22f, 0.48f), 0.018f, Palette.STEEL_DARK))
        detail(b.box(g, 0.09f, 0.09f, 0.16f, 0f, 1.24f, 0.52f, Palette.WHITE), 2)
        return g
    }

    /** Tandon air toren di menara besi sudut rumah. */
    fun tandonAir(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        for (sx in listOf(-0.45f, 0.45f)) for (sz in listOf(-0.45f, 0.45f)) {
            b.box(g, 0.07f, 2.5f, 0.07f, sx, 1.25f, sz, Palette.STEEL_DARK)
        }
        for (y in listOf(0.7f, 1.6f)) {
            detail(b.box(g, 0.97f, 0.05f, 0.05f, 0f, y, 0.45f, Palette.STEEL_DARK))
            detail(b.box(g, 0.97f, 0.05f, 0.05f, 0f, y, -0.45f, Palette.STEEL_DARK))
            detail(b.box(g, 0.05f, 0.05f, 0.97f, 0.45f, y, 0f, Palette.STEEL_DARK))
            detail(b.box(g, 0.05f, 0.05f, 0.97f, -0.45f, y, 0f, Palette.STEEL_DARK))
        }
        b.box(g, 1.1f, 0.08f, 1.1f, 0f, 2.54f, 0f, Palette.STEEL_DARK)
        b.cylinder(g, 0.52f, 0.95f, 0f, 3.06f, 0f, col(0x2E7FB8), divisions = 18, gloss = true)
        detail(b.cylinder(g, 0.54f, 0.09f, 0f, 2.85f, 0f, col(0x256A96), divisions = 18))
        detail(b.cylinder(g, 0.30f, 0.10f, 0f, 3.58f, 0f, col(0x256A96), divisions = 14))
        detail(b.cylinder(g, 0.028f, 2.6f, 0.58f, 1.5f, 0f, Palette.WHITE, divisions = 8))
        return g
    }

    /** AC outdoor dinding rumah/ruko (kipas + kisi), hadap +Z. */
    fun acOutdoor(b: AssetBuilder): AssetGroup {
        val g = AssetGroup()
        b.box(g, 0.85f, 0.62f, 0.32f, 0f, 0f, 0f, col(0xE4E6E2), gloss = true)
        detail(b.cylinder(g, 0.23f, 0.04f, -0.14f, 0f, 0.17f, Palette.STEEL_DARK, rx = 90f, divisions = 18))
        for (i in 0 until 3) {
            detail(b.box(g, 0.40f, 0.035f, 0.02f, -0.14f, 0f, 0.19f, Palette.STEEL, rz = i * 60f), 2)
        }
        for (i in 0 until 4) {
            detail(b.box(g, 0.24f, 0.03f, 0.02f, 0.26f, -0.18f + i * 0.12f, 0.17f, Palette.STEEL), 2)
        }
        detail(b.box(g, 0.70f, 0.06f, 0.40f, 0f, -0.36f, 0.02f, Palette.STEEL_DARK))
        detail(b.cylinder(g, 0.022f, 0.9f, 0.46f, -0.55f, -0.08f, Palette.WHITE, divisions = 6), 2)
        return g
    }
}
