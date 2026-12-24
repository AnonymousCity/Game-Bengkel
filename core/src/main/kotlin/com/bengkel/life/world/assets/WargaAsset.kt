package com.bengkel.life.world.assets

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Vector3
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class WargaStyle {
    PRIA, PEMUDA_TOPI, BAPAK_PECI, WANITA_HIJAB, IBU, MEKANIK, ANAK, KASIR, PAMAN,
    // Varian pakaian 14.1.0 (prosedural, gaya mendekati referensi
    // pengguna tanpa mengintegrasikan GLB-nya): blazer kantor, kurir
    // paket, pekerja konstruksi, vendor celemek, lansia, dan pedagang
    // warteg. Peci krem/cokelat & hijab sage lewat warna accent preset.
    BLAZER, KURIR, KONSTRUKSI, VENDOR, LANSIA, WARTEG
}

data class WargaLook(
    val skin: Color,
    val shirt: Color,
    val pants: Color,
    val hair: Color,
    val style: WargaStyle,
    val accent: Color = Palette.ORANGE
)

/**
 * Geometri pose berkendara v14 (satu sumber kebenaran untuk aset,
 * aktor pelanggan, dan tes): posisi pinggul/tangan/lutut/sepatu
 * relatif kendaraan (hadap +Z), lalu IK dua tulang mengubahnya jadi
 * sudut bahu/siku dan pinggul/lutut di frame lokal orang yang
 * badannya condong [MOTOR_PITCH]/[CAR_PITCH] derajat ke depan.
 * Grip motor sama dengan MotorAsset (±0,29/1,08/0,41); setir mobil
 * sama dengan MobilAsset (pusat = pinggul sopir + (0/0,40/0,50)).
 */
object RideGeometry {
    val MOTOR_HIP = Vector3(0f, 0.98f, -0.18f)
    const val MOTOR_PITCH = 20f
    const val CAR_PITCH = 7f

    fun handRelHip(type: Int, side: Float): Vector3 = if (type == 1)
        Vector3(side * 0.29f, 0.10f, 0.59f)
    else
        Vector3(side * 0.17f, 0.40f, 0.50f)

    fun kneeRelHip(type: Int, side: Float): Vector3 = if (type == 1)
        Vector3(side * 0.21f, -0.20f, 0.44f)
    else
        Vector3(side * 0.12f, -0.06f, 0.45f)

    fun shoeRelHip(type: Int, side: Float): Vector3 = if (type == 1)
        Vector3(side * 0.21f, -0.59f, 0.30f)
    else
        Vector3(side * 0.13f, -0.46f, 0.56f)

    fun pitch(type: Int): Float = if (type == 1) MOTOR_PITCH else CAR_PITCH

    /** Target relatif pinggul -> frame lokal orang (badan condong). */
    fun localTarget(hipY: Float, type: Int, relHip: Vector3): Vector3 {
        val rad = Math.toRadians(-pitch(type).toDouble())
        val c = cos(rad).toFloat(); val sn = sin(rad).toFloat()
        return Vector3(
            relHip.x,
            hipY + relHip.y * c - relHip.z * sn,
            relHip.y * sn + relHip.z * c
        )
    }

    /**
     * Sudut (rx, rz) yang mengarahkan segmen geometri -Y ke [dir]:
     * rotasi diterapkan Rx lalu Rz, jadi dir = (sin rz,
     * -cos rz cos rx, -cos rz sin rx).
     */
    fun angles(dir: Vector3): Pair<Float, Float> {
        val rz = Math.toDegrees(asin(dir.x.coerceIn(-1f, 1f).toDouble())).toFloat()
        val rx = Math.toDegrees(atan2(-dir.z.toDouble(), -dir.y.toDouble())).toFloat()
        return rx to rz
    }

    /** Posisi siku IK dua tulang; kutub siku ke bawah-luar-belakang. */
    fun elbowPos(
        shoulder: Vector3, target: Vector3, l1: Float, l2: Float, side: Float
    ): Vector3 {
        val toTarget = Vector3(target).sub(shoulder)
        val d = toTarget.len().coerceIn(0.05f, l1 + l2 - 0.01f)
        val dir = Vector3(toTarget).scl(1f / toTarget.len().coerceAtLeast(0.001f))
        val a = (l1 * l1 - l2 * l2 + d * d) / (2f * d)
        val h = sqrt((l1 * l1 - a * a).coerceAtLeast(0f))
        val pole = Vector3(side * 0.55f, -1f, -0.35f).nor()
        val perp = Vector3(pole).mulAdd(dir, -pole.dot(dir)).nor()
        return Vector3(shoulder).mulAdd(dir, a).mulAdd(perp, h)
    }

    /** Pusat telapak lokal hasil IK (untuk tes jarak ke grip/setir). */
    fun palmLocal(
        hipY: Float, shoulderY: Float, shoulderX: Float, stoop: Float,
        u: Float, side: Float, type: Int
    ): Vector3 {
        val shoulder = Vector3(side * shoulderX, shoulderY, stoop)
        val target = localTarget(hipY, type, handRelHip(type, side))
        val elbow = elbowPos(shoulder, target, 0.27f * u, 0.34f * u, side)
        val foreDir = Vector3(target).sub(elbow).nor()
        return Vector3(elbow).mulAdd(foreDir, 0.34f * u)
    }

    fun handTargetLocal(hipY: Float, side: Float, type: Int): Vector3 =
        localTarget(hipY, type, handRelHip(type, side))

    /** Posisi sepatu lokal hasil IK kaki (untuk tes footstep/pedal). */
    fun shoeLocal(
        hipY: Float, legX: Float, u: Float, side: Float, type: Int
    ): Vector3 {
        val hipPivot = Vector3(side * legX, hipY, 0f)
        val kneeT = localTarget(hipY, type, kneeRelHip(type, side))
        val thighDir = Vector3(kneeT).sub(hipPivot).nor()
        val kneeGeom = Vector3(hipPivot).mulAdd(thighDir, 0.455f * u)
        val shoeT = localTarget(hipY, type, shoeRelHip(type, side))
        val shinDir = Vector3(shoeT).sub(kneeGeom).nor()
        return Vector3(kneeGeom).mulAdd(shinDir, 0.434f * u)
    }

    fun shoeTargetLocal(hipY: Float, side: Float, type: Int): Vector3 =
        localTarget(hipY, type, shoeRelHip(type, side))
}

/**
 * Warga/NPC ORIGINAL berproporsi manusia realistis (semangat foto
 * referensi pengguna: pria/wanita/anak berpakaian polos natural,
 * TANPA menyalin model/aset mana pun).
 *
 * v5: basis tubuh mesh lathe berprofil elips — torso berpinggang,
 * bahu/pinggul natural berbeda pria-wanita, kepala ±1/7,3 tinggi badan
 * dengan rahang/dagu dan fitur wajah halus, lengan/kaki panjang
 * bertaper dengan siku/lutut/pergelangan, tangan berjari sederhana,
 * pakaian warna muted bertekstur kain. Ini realisme stylized
 * prosedural LibGDX (bukan model fotorealistik), dijaga ±55-70 part
 * low/mid-poly per NPC supaya ringan di Tecno Spark Go3.
 * Hadap +Z; dewasa pria ±1,72 m, wanita ±1,64 m, anak ±1,28 m.
 */
object WargaAsset {

    private fun lp(y: Float, rx: Float, rz: Float, z: Float = 0f, x: Float = 0f) = LathePoint(y, rx, rz, z, x)

    fun create(b: AssetBuilder, look: WargaLook): AssetGroup {
        val g = AssetGroup()
        g.bobAmp = 0.016f
        val skin = look.skin
        val shirt = look.shirt
        val pants = look.pants
        val hair = look.hair
        val child = look.style == WargaStyle.ANAK
        val elder = look.style == WargaStyle.PAMAN || look.style == WargaStyle.LANSIA
        val female = look.style == WargaStyle.WANITA_HIJAB ||
            look.style == WargaStyle.IBU || look.style == WargaStyle.KASIR ||
            look.style == WargaStyle.VENDOR || look.style == WargaStyle.WARTEG ||
            look.style == WargaStyle.LANSIA
        val skirt = look.style == WargaStyle.WANITA_HIJAB || look.style == WargaStyle.IBU ||
            look.style == WargaStyle.WARTEG || look.style == WargaStyle.LANSIA
        // Variasi deterministik dari warna look (tanpa field baru).
        val variant = ((look.shirt.r * 977 + look.skin.g * 389 + look.pants.b * 131).toInt() and 0x7fffffff) % 4
        val fabric = "fabric_weave.png"

        // Skala vertikal & lebar dasar per basis tubuh.
        val u = when { child -> 0.74f; female -> 0.955f; elder -> 0.975f; else -> 1f }
        val w = when { child -> 0.78f; female -> 0.92f; else -> 1f }
        fun Y(v: Float) = v * u
        val hipY = Y(0.92f)
        g.hipHeight = hipY
        val shoulderY = Y(1.372f) // sendi bahu di bawah leher, sejajar simetris
        val shoulderX = (if (female) 0.185f else 0.205f) * w
        val stoop = if (elder) 0.035f else 0f // paman sedikit membungkuk

        // ---------- Kaki panjang bertaper: paha, betis, sepatu ----------
        for (side in listOf(-1f, 1f)) {
            val phase = if (side < 0) 0f else PI.toFloat()
            val legX = side * 0.088f * w
            val thighR = (if (female) 0.080f else 0.086f) * w
            val shinR = 0.058f * w
            val legColor = if (child && variant % 2 == 0) skin else pants // anak celana pendek
            val thigh = b.lathe(g, listOf(
                lp(-Y(0.46f), thighR * 0.72f, thighR * 0.78f),
                lp(-Y(0.38f), thighR * 0.88f, thighR * 0.94f),
                lp(-Y(0.20f), thighR, thighR * 1.05f),
                lp(-Y(0.02f), thighR * 1.02f, thighR * 1.08f),
                lp(Y(0.05f), thighR * 0.92f, thighR)
            ), legX, hipY, 0f, if (child && variant % 2 == 0) pants else legColor,
                segments = 20, tex = fabric)
            thigh.swingAmp = 24f; thigh.swingPhase = phase; thigh.poseKind = 1
            // lutut
            val knee = b.sphere(g, thighR * 0.74f, legX, hipY, 0f, legColor,
                sx = 0.95f, sy = 1.05f, sz = 0.95f, segW = 12, segH = 10)
            knee.pivotOffset.set(0f, -Y(0.455f), 0.008f)
            knee.swingAmp = 24f; knee.swingPhase = phase; knee.poseKind = 1
            val shin = b.lathe(g, listOf(
                lp(-Y(0.83f), shinR * 0.62f, shinR * 0.68f),
                lp(-Y(0.74f), shinR * 0.78f, shinR * 0.86f),
                lp(-Y(0.60f), shinR * 1.02f, shinR * 1.08f, -0.006f),
                lp(-Y(0.48f), shinR * 0.94f, shinR),
                lp(-Y(0.43f), shinR * 0.88f, shinR * 0.94f)
            ), legX, hipY, 0f, legColor, segments = 20, tex = if (legColor == skin) null else fabric)
            shin.swingAmp = 20f; shin.swingPhase = phase + 0.35f; shin.poseKind = 2
            // engkel + kaos kaki/celana bawah
            val ankle = b.lathe(g, listOf(
                lp(-Y(0.885f), shinR * 0.62f, shinR * 0.66f),
                lp(-Y(0.845f), shinR * 0.70f, shinR * 0.74f),
                lp(-Y(0.805f), shinR * 0.76f, shinR * 0.80f)
            ), legX, hipY, 0f, if (child) Palette.WHITE else legColor, segments = 18,
                tex = if (child) null else fabric)
            ankle.swingAmp = 20f; ankle.swingPhase = phase + 0.35f; ankle.poseKind = 2

            val sandal = elder || look.style == WargaStyle.BAPAK_PECI ||
                look.style == WargaStyle.VENDOR || look.style == WargaStyle.WARTEG
            val shoeColor = when {
                sandal -> col(0x5A4230)
                look.style == WargaStyle.MEKANIK ||
                    look.style == WargaStyle.KONSTRUKSI -> col(0x2A2A2C)
                female -> col(0x3A3230)
                child -> col(0x4A4E57)
                else -> col(0x33302E)
            }
            // sepatu realistis: badan memanjang + sol tipis gelap
            val shoe = b.sphere(g, 0.075f * w, legX, hipY, 0f, shoeColor,
                sx = 0.62f, sy = 0.42f, sz = 1.85f, segW = 14, segH = 10)
            shoe.pivotOffset.set(0f, -Y(0.885f), 0.055f)
            shoe.swingAmp = 20f; shoe.swingPhase = phase + 0.35f; shoe.poseKind = 2
            val sole = b.sphere(g, 0.076f * w, legX, hipY, 0f, col(0x1E1C1A),
                sx = 0.64f, sy = 0.20f, sz = 1.90f, segW = 14, segH = 8)
            sole.pivotOffset.set(0f, -Y(0.912f), 0.055f)
            sole.swingAmp = 20f; sole.swingPhase = phase + 0.35f; sole.poseKind = 2
            if (sandal) {
                val foot = b.sphere(g, 0.058f * w, legX, hipY, 0f, skin,
                    sx = 0.66f, sy = 0.36f, sz = 1.55f, segW = 12, segH = 8)
                foot.pivotOffset.set(0f, -Y(0.878f), 0.045f)
                foot.swingAmp = 20f; foot.swingPhase = phase + 0.35f; foot.poseKind = 2
            }
        }

        // ---------- Pinggul & torso berprofil manusia ----------
        val hipRx = (if (female) 0.176f else 0.162f) * w
        val waistRx = (if (female) 0.132f else 0.156f) * w
        val chestRx = (if (female) 0.170f else 0.192f) * w
        if (skirt) {
            // rok panjang jatuh natural
            b.lathe(g, listOf(
                lp(Y(0.30f), 0.188f * w, 0.160f * w),
                lp(Y(0.48f), 0.176f * w, 0.150f * w),
                lp(Y(0.72f), 0.168f * w, 0.145f * w),
                lp(Y(0.92f), hipRx, hipRx * 0.82f),
                lp(Y(1.00f), waistRx * 1.04f, waistRx * 0.86f)
            ), 0f, 0f, 0f, pants, segments = 26, tex = fabric)
        } else {
            // pelvis celana
            b.lathe(g, listOf(
                lp(Y(0.80f), hipRx * 0.86f, hipRx * 0.74f),
                lp(Y(0.88f), hipRx, hipRx * 0.84f),
                lp(Y(0.96f), hipRx * 0.97f, hipRx * 0.82f),
                lp(Y(1.01f), waistRx * 1.05f, waistRx * 0.88f)
            ), 0f, 0f, 0f, pants, segments = 26, tex = fabric)
            if (!female && !child) {
                // ikat pinggang mengikuti profil pinggang + gesper menempel
                b.lathe(g, listOf(
                    lp(Y(0.982f), waistRx * 1.045f, waistRx * 0.90f),
                    lp(Y(1.005f), waistRx * 1.065f, waistRx * 0.915f),
                    lp(Y(1.028f), waistRx * 1.03f, waistRx * 0.89f)
                ), 0f, 0f, 0f, col(0x2E2620), segments = 26, tex = fabric)
                b.sphere(g, 0.016f, 0f, Y(1.005f), waistRx * 0.895f, Palette.CHROME,
                    sx = 1.25f, sy = 0.85f, sz = 0.30f, segW = 12, segH = 8)
            }
        }
        val torsoTex = if (elder) "batik_cloth.png" else fabric
        // Paman: kemeja batik krem; lansia: cardigan warna look sendiri.
        val torsoColor = if (look.style == WargaStyle.PAMAN) col(0xE8DCC8) else shirt
        b.lathe(g, listOf(
            lp(Y(0.92f), waistRx * 1.08f, waistRx * 0.90f, stoop * 0.25f),
            lp(Y(0.99f), waistRx * 1.02f, waistRx * 0.86f, stoop * 0.4f),
            lp(Y(1.06f), waistRx * 0.99f, waistRx * 0.83f, stoop * 0.5f),
            lp(Y(1.13f), waistRx * 1.05f, waistRx * 0.87f, stoop * 0.62f),
            lp(Y(1.20f), chestRx * 0.96f, chestRx * 0.79f, stoop * 0.8f),
            lp(Y(1.28f), chestRx, chestRx * 0.80f, stoop),
            lp(Y(1.345f), chestRx * 1.005f, chestRx * 0.785f, stoop),
            lp(Y(1.385f), chestRx * 0.99f, chestRx * 0.74f, stoop),
            lp(Y(1.42f), shoulderX * 0.88f, chestRx * 0.65f, stoop),
            lp(Y(1.455f), 0.105f * w, 0.078f * w, stoop),
            lp(Y(1.482f), 0.068f * w, 0.058f * w, stoop)
        ), 0f, 0f, 0f, torsoColor, segments = 28, tex = torsoTex)
        // bahu natural menyatu ke lengan
        for (side in listOf(-1f, 1f)) {
            // deltoid pipih memanjang: garis bahu menurun dari leher, bukan pad tinggi
            b.sphere(g, 0.058f * w, side * shoulderX * 0.84f, shoulderY + Y(0.012f), stoop, torsoColor,
                sx = 1.18f, sy = 0.82f, sz = 0.96f, segW = 18, segH = 14)
        }
        // kerah pakaian
        b.lathe(g, listOf(
            lp(Y(1.438f), 0.072f * w, 0.062f * w, stoop),
            lp(Y(1.462f), 0.066f * w, 0.057f * w, stoop),
            lp(Y(1.482f), 0.060f * w, 0.053f * w, stoop)
        ), 0f, 0f, 0f, if (look.style == WargaStyle.KASIR) look.accent else torsoColor,
            segments = 22, tex = torsoTex)

        // ---------- Detail pakaian realistis ----------
        val chestZ = chestRx * 0.80f + stoop
        when (look.style) {
            WargaStyle.MEKANIK -> {
                // celemek kerja gelap + kantong + tali bahu
                b.lathe(g, listOf(
                    lp(Y(0.86f), 0.142f, 0.098f, 0.030f),
                    lp(Y(1.02f), 0.148f, 0.108f, 0.038f),
                    lp(Y(1.24f), 0.150f, 0.104f, 0.030f),
                    lp(Y(1.38f), 0.140f, 0.100f, 0.028f)
                ), 0f, 0f, 0f, col(0x39434E), segments = 22, tex = fabric)
                // kantong celemek menempel permukaan + penutup kantong tipis
                b.sphere(g, 0.062f, 0f, Y(0.98f), 0.108f, col(0x2F3842),
                    sx = 1.30f, sy = 0.88f, sz = 0.30f, segW = 16, segH = 12)
                b.sphere(g, 0.058f, 0f, Y(1.045f), 0.112f, col(0x454F5B),
                    sx = 1.32f, sy = 0.34f, sz = 0.28f, segW = 16, segH = 10)
                for (side in listOf(-1f, 1f)) {
                    // tali bahu celemek pipih, tertanam mengikuti dada
                    b.sphere(g, 0.030f, side * 0.100f, Y(1.372f), 0.048f, col(0x39434E),
                        sx = 0.72f, sy = 2.4f, sz = 0.45f, rx = -10f, segW = 12, segH = 10)
                }
            }
            WargaStyle.KASIR -> {
                // rompi kasir + name tag kecil
                for (side in listOf(-1f, 1f)) {
                    b.lathe(g, listOf(
                        lp(Y(0.98f), 0.085f, 0.055f, 0.075f),
                        lp(Y(1.18f), 0.088f, 0.058f, 0.078f),
                        lp(Y(1.38f), 0.080f, 0.052f, 0.068f)
                    ), side * 0.075f, 0f, 0f, look.accent, segments = 20, tex = fabric)
                }
                b.sphere(g, 0.026f, 0.092f, Y(1.33f), chestZ - 0.004f, Palette.WHITE,
                    sx = 1.25f, sy = 0.62f, sz = 0.22f, segW = 14, segH = 10)
            }
            WargaStyle.WANITA_HIJAB, WargaStyle.IBU -> {
                // tas selempang kecil + tali
                b.sphere(g, 0.080f, 0.190f, Y(1.00f), 0.040f, look.accent,
                    sx = 1.05f, sy = 0.92f, sz = 0.50f, rz = -5f, segW = 18, segH = 14)
                // tali selempang menempel permukaan torso (setengah tertanam)
                b.tube(g, com.badlogic.gdx.math.Vector3(0.105f, Y(1.16f), chestZ - 0.055f),
                    com.badlogic.gdx.math.Vector3(0.178f, Y(1.045f), 0.045f), 0.008f, look.accent)
            }
            WargaStyle.ANAK -> {
                // ransel sekolah + tali bahu
                b.lathe(g, listOf(
                    lp(Y(1.02f), 0.105f, 0.062f, -0.145f),
                    lp(Y(1.18f), 0.115f, 0.070f, -0.152f),
                    lp(Y(1.34f), 0.100f, 0.060f, -0.142f)
                ), 0f, 0f, 0f, look.accent, segments = 20, tex = fabric)
                for (side in listOf(-1f, 1f)) {
                    b.sphere(g, 0.028f, side * 0.076f, Y(1.29f), chestZ - 0.052f, look.accent,
                        sx = 1.05f, sy = 2.5f, sz = 0.50f, rx = -6f, segW = 12, segH = 10)
                }
                // dasi merah anak sekolah + badge dada kecil
                b.sphere(g, 0.020f, 0f, Y(1.24f), chestZ - 0.030f, col(0xB3271E),
                    sx = 0.85f, sy = 3.4f, sz = 0.30f, segW = 10, segH = 8)
                b.sphere(g, 0.018f, -0.070f, Y(1.34f), chestZ - 0.040f, Palette.WHITE,
                    sx = 1.1f, sy = 0.8f, sz = 0.22f, segW = 10, segH = 8)
            }
            WargaStyle.PAMAN -> {
                // kancing batik + saku + sarung di bahu
                for (i in 0 until 3) {
                    b.sphere(g, 0.0085f, 0f, Y(1.36f - i * 0.13f), chestZ - 0.002f, col(0x4A3423),
                        sz = 0.35f, segW = 10, segH = 8)
                }
                b.lathe(g, listOf(
                    lp(Y(1.02f), 0.052f, 0.034f, 0.055f),
                    lp(Y(1.22f), 0.056f, 0.038f, 0.060f),
                    lp(Y(1.39f), 0.050f, 0.034f, 0.045f)
                ), -0.165f, 0f, 0f, col(0x6E4636), segments = 16, tex = fabric)
            }
            WargaStyle.PRIA -> {
                if (variant % 2 == 0) {
                    // kemeja: kancing kecil menempel + saku dada pipih
                    for (i in 0 until 4) {
                        b.sphere(g, 0.008f, 0f, Y(1.38f - i * 0.11f), chestZ - 0.002f, Palette.WHITE,
                            sz = 0.32f, segW = 10, segH = 8)
                    }
                    b.sphere(g, 0.032f, -0.082f, Y(1.30f), chestZ - 0.026f, shirt,
                        sx = 1.05f, sy = 1.20f, sz = 0.24f, segW = 14, segH = 10)
                } else {
                    // kaos polos + jam tangan di pergelangan kiri (di lengan)
                    b.lathe(g, listOf(
                        lp(Y(1.44f), 0.056f * w, 0.049f * w, stoop),
                        lp(Y(1.466f), 0.052f * w, 0.046f * w, stoop)
                    ), 0f, 0f, 0f, shirt, segments = 20, tex = fabric)
                }
            }
            WargaStyle.PEMUDA_TOPI -> {
                // hoodie: kantong kanguru + tali + tudung belakang
                b.sphere(g, 0.072f, 0f, Y(1.06f), chestZ - 0.065f, shirt,
                    sx = 1.32f, sy = 0.82f, sz = 0.48f, segW = 18, segH = 12)
                b.sphere(g, 0.085f, 0f, Y(1.44f), -0.105f, shirt,
                    sx = 1.05f, sy = 0.85f, sz = 0.70f, segW = 14, segH = 10)
            }
            WargaStyle.BAPAK_PECI -> {
                for (i in 0 until 3) {
                    b.sphere(g, 0.008f, 0f, Y(1.36f - i * 0.13f), chestZ - 0.002f, Palette.STEEL_DARK,
                        sz = 0.32f, segW = 10, segH = 8)
                }
                b.sphere(g, 0.032f, 0.082f, Y(1.30f), chestZ - 0.026f, shirt,
                    sx = 1.05f, sy = 1.20f, sz = 0.24f, segW = 14, segH = 10)
            }
            WargaStyle.BLAZER -> {
                // blazer: panel kemeja dalam terang berbentuk V + kerah
                // lipat (lapel) miring + kancing blazer + saku dada
                b.lathe(g, listOf(
                    lp(Y(1.02f), 0.052f, 0.040f, 0.088f),
                    lp(Y(1.20f), 0.066f, 0.046f, 0.092f),
                    lp(Y(1.38f), 0.058f, 0.044f, 0.082f),
                    lp(Y(1.45f), 0.034f, 0.036f, 0.062f)
                ), 0f, 0f, 0f, col(0xEDE6D6), segments = 18, tex = fabric)
                for (side in listOf(-1f, 1f)) {
                    b.sphere(g, 0.038f, side * 0.082f, Y(1.33f), chestZ - 0.030f, shirt,
                        sx = 0.85f, sy = 2.1f, sz = 0.34f, rz = side * 16f, segW = 12, segH = 10)
                }
                for (i in 0 until 2) {
                    b.sphere(g, 0.009f, 0.058f, Y(1.14f - i * 0.12f), chestZ - 0.018f,
                        col(0x2A2A2C), sz = 0.32f, segW = 10, segH = 8)
                }
                b.sphere(g, 0.026f, -0.105f, Y(1.34f), chestZ - 0.045f, look.accent,
                    sx = 1.1f, sy = 0.55f, sz = 0.22f, segW = 12, segH = 8) // saputangan saku
            }
            WargaStyle.KURIR -> {
                // kurir: rompi/pita reflektif + kotak paket besar di
                // punggung + tali dada; warna accent = warna perusahaan
                b.lathe(g, listOf(
                    lp(Y(1.10f), chestRx * 1.01f, chestRx * 0.81f, stoop),
                    lp(Y(1.17f), chestRx * 1.015f, chestRx * 0.815f, stoop)
                ), 0f, 0f, 0f, col(0xC8D2D8), segments = 24, tex = fabric)
                b.box(g, 0.40f, 0.46f, 0.30f, 0f, Y(1.22f), -0.30f, look.accent, gloss = true)
                b.box(g, 0.42f, 0.07f, 0.32f, 0f, Y(1.47f), -0.30f, Palette.STEEL_DARK)
                b.box(g, 0.20f, 0.14f, 0.02f, 0f, Y(1.24f), -0.46f, Palette.WHITE)
                for (side in listOf(-1f, 1f)) {
                    b.sphere(g, 0.030f, side * 0.088f, Y(1.30f), chestZ - 0.040f, look.accent,
                        sx = 1.0f, sy = 2.6f, sz = 0.45f, rx = -6f, segW = 12, segH = 10)
                }
            }
            WargaStyle.KONSTRUKSI -> {
                // pekerja konstruksi: rompi hi-vis accent + pita
                // reflektif perak + kantong alat di pinggang
                for (side in listOf(-1f, 1f)) {
                    b.lathe(g, listOf(
                        lp(Y(0.97f), 0.082f, 0.056f, 0.072f),
                        lp(Y(1.18f), 0.086f, 0.060f, 0.076f),
                        lp(Y(1.40f), 0.076f, 0.052f, 0.064f)
                    ), side * 0.078f, 0f, 0f, look.accent, segments = 18, tex = fabric)
                }
                b.lathe(g, listOf(
                    lp(Y(1.08f), chestRx * 1.01f, chestRx * 0.81f, stoop),
                    lp(Y(1.14f), chestRx * 1.015f, chestRx * 0.815f, stoop)
                ), 0f, 0f, 0f, col(0xC8D2D8), segments = 24, tex = fabric)
                b.box(g, 0.16f, 0.18f, 0.07f, 0.17f, Y(0.94f), 0.05f, col(0x6E4A2A), ry = -12f)
                b.cylinder(g, 0.016f, 0.20f, 0.17f, Y(1.08f), 0.05f, Palette.WOOD, divisions = 8)
            }
            WargaStyle.VENDOR, WargaStyle.WARTEG -> {
                // celemek vendor/warteg hijau: panel depan + kantong +
                // tali pinggang; warteg lebih panjang & berenda bawah
                val apron = col(0x2E7D4F)
                val apronBottom = if (look.style == WargaStyle.WARTEG) 0.62f else 0.78f
                b.lathe(g, listOf(
                    lp(Y(apronBottom), 0.150f, 0.096f, 0.040f),
                    lp(Y(0.94f), 0.148f, 0.104f, 0.042f),
                    lp(Y(1.16f), 0.142f, 0.102f, 0.038f),
                    lp(Y(1.34f), 0.128f, 0.096f, 0.030f)
                ), 0f, 0f, 0f, apron, segments = 22, tex = fabric)
                b.sphere(g, 0.058f, 0f, Y(0.96f), 0.112f, col(0x256B42),
                    sx = 1.35f, sy = 0.90f, sz = 0.30f, segW = 14, segH = 10)
                b.lathe(g, listOf(
                    lp(Y(1.005f), waistRx * 1.10f, waistRx * 0.94f, stoop),
                    lp(Y(1.045f), waistRx * 1.11f, waistRx * 0.95f, stoop)
                ), 0f, 0f, 0f, col(0x256B42), segments = 24, tex = fabric)
                for (side in listOf(-1f, 1f)) {
                    b.sphere(g, 0.026f, side * 0.088f, Y(1.37f), 0.052f, apron,
                        sx = 0.75f, sy = 2.2f, sz = 0.45f, rx = -10f, segW = 12, segH = 10)
                }
                if (look.style == WargaStyle.WARTEG) {
                    // renda putih bawah celemek + pita kecil di pinggang
                    b.lathe(g, listOf(
                        lp(Y(0.60f), 0.152f, 0.098f, 0.040f),
                        lp(Y(0.655f), 0.151f, 0.097f, 0.040f)
                    ), 0f, 0f, 0f, Palette.WHITE, segments = 22, tex = fabric)
                    b.sphere(g, 0.030f, 0.10f, Y(1.03f), 0.10f, look.accent,
                        sx = 1.5f, sy = 0.65f, sz = 0.45f, rz = -18f, segW = 12, segH = 8)
                }
            }
            WargaStyle.LANSIA -> {
                // cardigan berkancing + syal tipis di leher
                for (i in 0 until 3) {
                    b.sphere(g, 0.009f, 0f, Y(1.34f - i * 0.13f), chestZ - 0.002f,
                        col(0x4A3423), sz = 0.32f, segW = 10, segH = 8)
                }
                b.lathe(g, listOf(
                    lp(Y(1.40f), 0.082f * w, 0.070f * w, stoop),
                    lp(Y(1.46f), 0.076f * w, 0.065f * w, stoop)
                ), 0f, 0f, 0f, look.accent, segments = 20, tex = fabric)
                // tongkat jalan di tangan kanan, mengikuti sendi siku
                // yang sama dengan lengan (poseVariant lansia selalu 0:
                // tilt bahu 8, tekuk siku -7) supaya tidak terpisah dari
                // telapak saat berjalan; disembunyikan saat berkendara.
                val cane = b.capsule(g, 0.014f, Y(0.82f), shoulderX, shoulderY, stoop, Palette.WOOD_DARK)
                cane.pivotOffset.set(0f, -Y(0.78f), 0.035f)
                cane.poseKind = 4
                cane.jointEuler.set(0f, 0f, 8f)
                cane.jointOffset.set(0f, -Y(0.27f), 0f)
                cane.euler.x = -7f
                cane.euler.z = 0.5f
                cane.swingAmp = 20f; cane.swingPhase = 0f
                cane.rideHide = true
                val caneHandle = b.sphere(g, 0.026f, shoulderX, shoulderY, stoop, Palette.WOOD,
                    sx = 1.3f, sy = 0.7f, sz = 0.9f, segW = 10, segH = 8)
                caneHandle.pivotOffset.set(0f, -Y(0.385f), 0.035f)
                caneHandle.poseKind = 4
                caneHandle.jointEuler.set(0f, 0f, 8f)
                caneHandle.jointOffset.set(0f, -Y(0.27f), 0f)
                caneHandle.euler.x = -7f
                caneHandle.euler.z = 0.5f
                caneHandle.swingAmp = 20f; caneHandle.swingPhase = 0f
                caneHandle.rideHide = true
            }
        }

        // ---------- Lengan tabung meruncing, siku & tangan menyatu ----------
        // Semua bagian lengan memakai pivot bahu + euler yang sama, jadi
        // telapak/jari/jempol tidak pernah terpisah dari pergelangan.
        val longSleeve = when (look.style) {
            WargaStyle.PRIA -> variant % 2 == 1
            WargaStyle.IBU, WargaStyle.WANITA_HIJAB, WargaStyle.PAMAN,
            WargaStyle.BAPAK_PECI, WargaStyle.PEMUDA_TOPI, WargaStyle.BLAZER,
            WargaStyle.VENDOR, WargaStyle.WARTEG, WargaStyle.LANSIA -> true
            else -> false
        }
        // Pose idle bervariasi v11 (dari varian look, deterministik):
        // 1 = tangan kanan menekuk pegang HP, 2 = tangan kiri di pinggang
        // (akimbo), 3 = kedua lengan menekuk pegang gelas kopi, 0 = santai.
        // Ayunan jalan & pose duduk tetap bekerja di atasnya (swingAmp /
        // poseKind sama), jadi animasi existing tidak rusak.
        val poseVariant = if (elder || look.style == WargaStyle.KASIR ||
            look.style == WargaStyle.WARTEG || look.style == WargaStyle.VENDOR ||
            look.style == WargaStyle.KONSTRUKSI) 0 else variant
        for (side in listOf(-1f, 1f)) {
            val phase = if (side < 0) PI.toFloat() else 0f
            val sxPos = side * shoulderX
            val upperR = (if (female) 0.046f else 0.052f) * w
            val foreR = (if (female) 0.037f else 0.041f) * w
            val upperTilt = if (poseVariant == 2 && side < 0) -26f else side * 8.0f
            val foreBend = when {
                poseVariant == 1 && side > 0 -> -54f
                poseVariant == 3 -> -36f
                poseVariant == 2 && side < 0 -> -20f
                else -> -7f
            }
            val foreTilt = if (poseVariant == 2 && side < 0) 18f else side * 8.5f
            // lengan atas: mulai tertanam di bahu, meruncing ke siku
            val upper = b.lathe(g, listOf(
                lp(-Y(0.275f), upperR * 0.78f, upperR * 0.82f),
                lp(-Y(0.235f), upperR * 0.86f, upperR * 0.90f),
                lp(-Y(0.165f), upperR * 0.97f, upperR * 1.0f),
                lp(-Y(0.08f), upperR * 1.08f, upperR * 1.10f),
                lp(-Y(0.01f), upperR * 1.10f, upperR * 1.10f),
                lp(Y(0.018f), upperR * 0.94f, upperR * 0.96f),
                lp(Y(0.032f), upperR * 0.66f, upperR * 0.70f)
            ), sxPos, shoulderY, stoop, torsoColor, segments = 22, tex = torsoTex)
            upper.euler.z = upperTilt
            upper.swingAmp = 20f; upper.swingPhase = phase; upper.poseKind = 3
            // siku membulat tepat di sumbu lengan (offset dalam frame rotasi)
            val elbow = b.sphere(g, upperR * 0.80f, sxPos, shoulderY, stoop,
                if (longSleeve) torsoColor else skin, segW = 16, segH = 12)
            elbow.pivotOffset.set(0f, -Y(0.27f), 0f)
            elbow.euler.z = upperTilt
            elbow.swingAmp = 20f; elbow.swingPhase = phase; elbow.poseKind = 3
            // ---- Lengan bawah + tangan dengan sendi SIKU sejati (v13) ----
            // Geometri di bawah relatif terhadap siku (y=0 di siku,
            // negatif ke bawah); jointOffset menaruhnya di ujung lengan
            // atas dan euler adalah tekukan siku relatif. Dulu semua
            // berputar dari bahu sehingga lengan bawah terlihat seperti
            // papan panjang kaku dengan tangan kecil di ujungnya.
            fun jointPart(part: AssetPart): AssetPart {
                part.poseKind = 4
                part.jointEuler.set(0f, 0f, upperTilt)
                part.jointOffset.set(0f, -Y(0.27f), 0f)
                part.euler.x = foreBend
                part.euler.z = foreTilt - upperTilt
                part.swingAmp = 20f; part.swingPhase = phase
                return part
            }
            // lengan bawah proporsional: otot dekat siku, meruncing
            // halus ke pergelangan ramping (panjang siku-pergelangan
            // 0,24 m, sebanding lengan atas 0,27 m)
            val foreColor = if (longSleeve) torsoColor else skin
            jointPart(b.lathe(g, listOf(
                lp(-Y(0.245f), foreR * 0.62f, foreR * 0.66f),
                lp(-Y(0.215f), foreR * 0.72f, foreR * 0.76f),
                lp(-Y(0.155f), foreR * 0.92f, foreR * 0.96f),
                lp(-Y(0.085f), foreR * 1.02f, foreR * 1.05f),
                lp(-Y(0.025f), foreR * 0.98f, foreR * 1.01f),
                lp(Y(0.018f), foreR * 0.86f, foreR * 0.90f)
            ), sxPos, shoulderY, stoop, foreColor, segments = 22,
                tex = if (longSleeve) torsoTex else null))
            if (!longSleeve) {
                // manset lengan pendek mengikuti taper lengan atas
                val cuff = b.lathe(g, listOf(
                    lp(-Y(0.248f), upperR * 0.84f, upperR * 0.88f),
                    lp(-Y(0.212f), upperR * 0.92f, upperR * 0.96f),
                    lp(-Y(0.176f), upperR * 0.99f, upperR * 1.02f)
                ), sxPos, shoulderY, stoop, torsoColor, segments = 22, tex = torsoTex)
                cuff.euler.z = upperTilt
                cuff.swingAmp = 20f; cuff.swingPhase = phase; cuff.poseKind = 3
            } else {
                // manset pergelangan lengan panjang (di frame siku)
                jointPart(b.lathe(g, listOf(
                    lp(-Y(0.245f), foreR * 0.70f, foreR * 0.74f),
                    lp(-Y(0.218f), foreR * 0.77f, foreR * 0.81f)
                ), sxPos, shoulderY, stoop, torsoColor, segments = 20, tex = torsoTex))
            }
            if (side < 0 && look.style == WargaStyle.PRIA && variant % 2 == 1) {
                // tali jam mengikuti pergelangan
                jointPart(b.lathe(g, listOf(
                    lp(-Y(0.232f), foreR * 0.75f, foreR * 0.79f),
                    lp(-Y(0.210f), foreR * 0.79f, foreR * 0.83f)
                ), sxPos, shoulderY, stoop, col(0x2A2A2C), segments = 20))
            }
            // Telapak tangan manusia: lebar 0,084 m, tebal 0,040 m,
            // panjang pergelangan-ujung jari 0,17 m. Pangkal telapak
            // (thenar) menebal di sisi jempol, punggung tangan melandai
            // ke pangkal jari; bukan balok pipih seragam.
            val handW = 0.042f * w
            jointPart(b.lathe(g, listOf(
                lp(-Y(0.408f), 0.016f * w, 0.010f * w),
                lp(-Y(0.392f), 0.030f * w, 0.016f * w),
                lp(-Y(0.360f), 0.038f * w, 0.019f * w),
                lp(-Y(0.318f), handW, 0.021f * w),
                lp(-Y(0.278f), 0.040f * w, 0.022f * w),
                lp(-Y(0.248f), 0.032f * w, 0.019f * w),
                lp(-Y(0.228f), 0.026f * w, 0.016f * w)
            ), sxPos, shoulderY, stoop, skin, segments = 22))
            // bantalan pangkal jempol (thenar) + punggung tangan
            val thenar = b.sphere(g, 0.026f * w, sxPos, shoulderY, stoop, skin,
                sx = 0.78f, sy = 1.55f, sz = 0.72f, segW = 14, segH = 10)
            thenar.pivotOffset.set(-side * 0.020f * w, -Y(0.300f), 0.004f)
            jointPart(thenar)
            val handBack = b.sphere(g, 0.030f * w, sxPos, shoulderY, stoop, skin,
                sx = 1.22f, sy = 1.35f, sz = 0.55f, segW = 14, segH = 10)
            handBack.pivotOffset.set(0f, -Y(0.322f), -0.006f)
            jointPart(handBack)
            // Empat jari terbaca: pangkal tertanam di telapak, ruas
            // menebal di buku jari, ujung membulat; panjang berbeda
            // (tengah terpanjang, kelingking terpendek) dan sedikit
            // merapat natural, tidak sejajar kaku seperti sisir.
            val fingerLens = listOf(0.072f, 0.082f, 0.078f, 0.060f)
            for (f in 0 until 4) {
                // urutan dari sisi jempol ke kelingking
                val fx = -side * (1.5f - f) * 0.0175f * w
                val tipY = 0.338f + fingerLens[f]
                val knuckleY = 0.338f + fingerLens[f] * 0.45f
                jointPart(b.lathe(g, listOf(
                    lp(-Y(tipY), 0.0052f * w, 0.0050f * w, 0.001f, fx),
                    lp(-Y(tipY - 0.014f), 0.0090f * w, 0.0086f * w, 0.001f, fx),
                    lp(-Y(knuckleY), 0.0102f * w, 0.0096f * w, 0f, fx),
                    lp(-Y(0.340f), 0.0106f * w, 0.0100f * w, 0f, fx),
                    lp(-Y(0.308f), 0.0098f * w, 0.0094f * w, 0f, fx)
                ), sxPos, shoulderY, stoop, skin, segments = 12))
                // kuku kecil di ujung jari (detail dekat)
                val nail = b.sphere(g, 0.0072f * w, sxPos, shoulderY, stoop,
                    col(0xD9B8A6), sx = 0.92f, sy = 1.25f, sz = 0.38f,
                    segW = 10, segH = 8)
                nail.pivotOffset.set(fx, -Y(tipY - 0.010f), -0.006f)
                nail.detailLevel = 2
                jointPart(nail)
            }
            // Jempol: pangkal di thenar, miring ke depan-dalam seperti
            // jempol manusia saat tangan rileks, ujung setinggi pangkal
            // jari telunjuk; bukan tongkat sejajar jari lain.
            jointPart(b.lathe(g, listOf(
                lp(-Y(0.368f), 0.0056f * w, 0.0054f * w, 0.016f, -side * 0.040f * w),
                lp(-Y(0.348f), 0.0100f * w, 0.0096f * w, 0.014f, -side * 0.038f * w),
                lp(-Y(0.315f), 0.0114f * w, 0.0108f * w, 0.009f, -side * 0.033f * w),
                lp(-Y(0.282f), 0.0108f * w, 0.0102f * w, 0.004f, -side * 0.027f * w),
                lp(-Y(0.258f), 0.0094f * w, 0.0090f * w, 0f, -side * 0.021f * w)
            ), sxPos, shoulderY, stoop, skin, segments = 14))
            // Benda di tangan mengikuti sendi siku yang sama, jadi tidak
            // pernah terpisah dari telapak saat jalan/duduk.
            if (poseVariant == 1 && side > 0) {
                val phone = b.box(g, 0.078f, 0.155f, 0.018f, sxPos, shoulderY, stoop,
                    col(0x1B1E24), gloss = true)
                phone.pivotOffset.set(0f, -Y(0.365f), 0.028f)
                phone.detailLevel = 1
                phone.rideHide = true
                jointPart(phone)
                val screen = b.box(g, 0.066f, 0.138f, 0.006f, sxPos, shoulderY, stoop,
                    col(0x9FD8E8), emissive = true)
                screen.pivotOffset.set(0f, -Y(0.365f), 0.040f)
                screen.detailLevel = 1
                screen.rideHide = true
                jointPart(screen)
            }
            if (poseVariant == 3 && side > 0) {
                val cup = b.cylinder(g, 0.037f, 0.095f, sxPos, shoulderY, stoop,
                    col(0xE8E0C8), divisions = 12)
                cup.pivotOffset.set(0f, -Y(0.370f), 0.030f)
                cup.detailLevel = 1
                cup.rideHide = true
                jointPart(cup)
                val lid = b.cylinder(g, 0.039f, 0.018f, sxPos, shoulderY, stoop,
                    Palette.ORANGE, divisions = 12)
                lid.pivotOffset.set(0f, -Y(0.322f), 0.030f)
                lid.detailLevel = 1
                lid.rideHide = true
                jointPart(lid)
            }
        }

        // ---------- Leher, kepala berahang, wajah halus ----------
        val headZ = stoop + 0.004f
        b.lathe(g, listOf(
            lp(Y(1.40f), 0.052f * w, 0.048f * w, stoop),
            lp(Y(1.48f), 0.046f * w, 0.044f * w, headZ),
            lp(Y(1.545f), 0.048f * w, 0.046f * w, headZ)
        ), 0f, 0f, 0f, skin, segments = 20)
        val headRx = if (child) 0.084f else 0.088f
        val headRz = if (child) 0.092f else 0.098f
        val chinY = Y(1.495f)
        b.lathe(g, listOf(
            lp(chinY, headRx * 0.52f, headRz * 0.58f, headZ + 0.010f),
            lp(Y(1.525f), headRx * 0.78f, headRz * 0.82f, headZ + 0.006f),
            lp(Y(1.565f), headRx * 0.94f, headRz * 0.96f, headZ),
            lp(Y(1.615f), headRx, headRz, headZ),
            lp(Y(1.665f), headRx * 0.97f, headRz * 0.98f, headZ - 0.002f),
            lp(Y(1.705f), headRx * 0.82f, headRz * 0.86f, headZ - 0.006f),
            lp(Y(1.73f), headRx * 0.42f, headRz * 0.48f, headZ - 0.008f),
            lp(Y(1.74f), 0.004f, 0.004f, headZ - 0.008f)
        ), 0f, 0f, 0f, skin, segments = 28)
        val faceZ = headZ + headRz
        for (side in listOf(-1f, 1f)) {
            // telinga natural
            b.sphere(g, 0.020f, side * headRx * 0.99f, Y(1.612f), headZ, skin,
                sx = 0.42f, sy = 1.25f, sz = 0.72f, segW = 10, segH = 8)
            // mata almond kecil: putih + iris gelap (tidak kartun besar).
            // Pedagang warteg sedikit lebih anime: iris lebih besar,
            // bulu mata atas tegas, blush tipis — tetap sopan/proporsional.
            val anime = look.style == WargaStyle.WARTEG
            b.sphere(g, if (anime) 0.0135f else 0.0120f, side * 0.033f, Y(1.628f), faceZ - 0.009f, Palette.WHITE,
                sx = 1.25f, sy = if (anime) 0.95f else 0.72f, sz = 0.42f, segW = 12, segH = 8)
            b.sphere(g, if (anime) 0.0095f else 0.0078f, side * 0.033f, Y(1.628f), faceZ - 0.002f,
                if (anime) col(0x4A2A18) else col(0x2A1A10),
                sx = 0.95f, sy = 1.15f, sz = 0.42f, segW = 10, segH = 8)
            if (anime) {
                b.capsule(g, 0.0042f, 0.028f, side * 0.032f, Y(1.643f), faceZ - 0.003f,
                    col(0x2A1A10), rz = 90f + side * -8f)
                val blush = b.sphere(g, 0.016f, side * 0.052f, Y(1.588f), faceZ - 0.020f,
                    col(0xE8A08A), sx = 1.25f, sy = 0.62f, sz = 0.30f, segW = 10, segH = 8)
                blush.detailLevel = 1
            }
            // kelopak atas + alis tipis mengikuti mata
            b.capsule(g, 0.0035f, 0.024f, side * 0.031f, Y(1.640f), faceZ - 0.004f, skin,
                rz = 90f + side * -5f)
            b.capsule(g, 0.0038f, 0.026f, side * 0.032f, Y(1.655f), faceZ - 0.006f, hair,
                rz = 90f + side * -7f)
        }
        // hidung: batang + ujung + cuping halus
        b.capsule(g, 0.0085f, Y(0.038f), 0f, Y(1.605f), faceZ - 0.004f, skin, rx = 8f)
        b.sphere(g, 0.011f, 0f, Y(1.578f), faceZ + 0.002f, skin,
            sx = 1.05f, sy = 0.82f, sz = 0.9f, segW = 12, segH = 8)
        // bibir natural dua garis lembut
        val lip = col(if (female) 0xA85F52 else 0x96604F)
        b.capsule(g, 0.0038f, 0.020f, 0f, Y(1.540f), faceZ - 0.018f, lip, rz = 90f)
        b.capsule(g, 0.0045f, 0.017f, 0f, Y(1.531f), faceZ - 0.017f, lip, rz = 90f)

        // ---------- Rambut / penutup kepala realistis ----------
        fun hairCap(topY: Float = 1.742f, back: Float = 0.016f, rxScale: Float = 1.035f) {
            b.lathe(g, listOf(
                lp(Y(1.622f), headRx * rxScale, headRz * 1.02f, headZ - back),
                lp(Y(1.665f), headRx * rxScale * 1.01f, headRz * 1.03f, headZ - back),
                lp(Y(1.705f), headRx * 0.90f, headRz * 0.94f, headZ - back - 0.004f),
                lp(Y(topY), headRx * 0.48f, headRz * 0.55f, headZ - back - 0.006f),
                lp(Y(topY + 0.012f), 0.004f, 0.004f, headZ - back - 0.006f)
            ), 0f, 0f, 0f, hair, segments = 28)
        }
        when (look.style) {
            WargaStyle.WANITA_HIJAB -> {
                val hijab = look.accent
                b.lathe(g, listOf(
                    lp(Y(1.40f), 0.150f, 0.132f, headZ - 0.030f),
                    lp(Y(1.52f), 0.118f, 0.108f, headZ - 0.026f),
                    lp(Y(1.62f), 0.098f, 0.102f, headZ - 0.020f),
                    lp(Y(1.69f), 0.094f, 0.100f, headZ - 0.018f),
                    lp(Y(1.735f), 0.068f, 0.076f, headZ - 0.018f),
                    lp(Y(1.755f), 0.004f, 0.004f, headZ - 0.018f)
                ), 0f, 0f, 0f, hijab, segments = 28, tex = fabric)
                // drape dada hijab
                b.lathe(g, listOf(
                    lp(Y(1.22f), 0.158f, 0.118f, 0.010f),
                    lp(Y(1.34f), 0.150f, 0.112f, 0.006f),
                    lp(Y(1.44f), 0.128f, 0.100f, 0.002f)
                ), 0f, 0f, 0f, hijab, segments = 26, tex = fabric)
            }
            WargaStyle.IBU, WargaStyle.KASIR -> {
                hairCap()
                // rambut belakang jatuh natural + sisi wajah
                b.lathe(g, listOf(
                    lp(Y(1.24f), 0.088f, 0.042f, headZ - 0.105f),
                    lp(Y(1.42f), 0.094f, 0.050f, headZ - 0.100f),
                    lp(Y(1.60f), 0.092f, 0.055f, headZ - 0.088f),
                    lp(Y(1.70f), 0.080f, 0.055f, headZ - 0.070f)
                ), 0f, 0f, 0f, hair, segments = 22)
                for (side in listOf(-1f, 1f)) {
                    b.capsule(g, 0.020f, Y(0.24f), side * 0.080f, Y(1.52f), headZ - 0.018f, hair, rz = side * 3f)
                }
                if (variant % 2 == 0) {
                    b.sphere(g, 0.040f, 0f, Y(1.71f), headZ - 0.105f, hair, segW = 14, segH = 10) // sanggul kecil
                } else {
                    b.capsule(g, 0.024f, Y(0.26f), 0.012f, Y(1.50f), headZ - 0.125f, hair, rx = 10f)
                    b.sphere(g, 0.018f, 0f, Y(1.66f), headZ - 0.105f, look.accent, segW = 10, segH = 8)
                }
            }
            WargaStyle.BAPAK_PECI -> {
                hairCap(topY = 1.735f)
                b.lathe(g, listOf(
                    lp(Y(1.685f), 0.086f, 0.094f, headZ - 0.006f),
                    lp(Y(1.755f), 0.084f, 0.092f, headZ - 0.006f),
                    lp(Y(1.782f), 0.062f, 0.070f, headZ - 0.006f),
                    lp(Y(1.79f), 0.004f, 0.004f, headZ - 0.006f)
                ), 0f, 0f, 0f, peciColor(look), segments = 26, tex = fabric)
                b.capsule(g, 0.006f, 0.040f, 0f, Y(1.552f), faceZ - 0.010f, hair, rz = 90f) // kumis tipis
            }
            WargaStyle.PAMAN -> {
                hairCap(topY = 1.738f)
                for (side in listOf(-1f, 1f)) {
                    b.capsule(g, 0.016f, Y(0.10f), side * 0.080f, Y(1.60f), headZ - 0.01f, hair)
                }
                b.capsule(g, 0.007f, 0.044f, 0f, Y(1.552f), faceZ - 0.009f, hair, rz = 90f)
                // kacamata tipis realistis
                for (side in listOf(-1f, 1f)) {
                    b.cylinder(g, 0.024f, 0.004f, side * 0.032f, Y(1.630f), faceZ + 0.004f,
                        Palette.GLASS_LIGHT, rx = 90f, divisions = 20, alpha = 0.35f)
                    b.capsule(g, 0.0028f, 0.042f, side * 0.032f, Y(1.655f), faceZ + 0.005f, Palette.BLACK, rz = 90f)
                    b.capsule(g, 0.0028f, 0.075f, side * 0.062f, Y(1.642f), headZ + 0.045f, Palette.BLACK, rx = 90f)
                }
                b.capsule(g, 0.0028f, 0.018f, 0f, Y(1.644f), faceZ + 0.005f, Palette.BLACK, rz = 90f)
            }
            WargaStyle.PEMUDA_TOPI, WargaStyle.MEKANIK -> {
                hairCap(topY = 1.732f)
                for (side in listOf(-1f, 1f)) {
                    b.capsule(g, 0.018f, Y(0.09f), side * 0.080f, Y(1.605f), headZ - 0.01f, hair)
                }
                val cap = if (look.style == WargaStyle.MEKANIK) col(0x2C3E50) else look.accent
                b.lathe(g, listOf(
                    lp(Y(1.672f), 0.090f, 0.098f, headZ - 0.008f),
                    lp(Y(1.725f), 0.086f, 0.094f, headZ - 0.008f),
                    lp(Y(1.762f), 0.058f, 0.066f, headZ - 0.008f),
                    lp(Y(1.772f), 0.004f, 0.004f, headZ - 0.008f)
                ), 0f, 0f, 0f, cap, segments = 26, tex = fabric)
                b.sphere(g, 0.070f, 0f, Y(1.678f), headZ + 0.105f, cap,
                    sx = 0.92f, sy = 0.14f, sz = 1.15f, rx = 5f, segW = 16, segH = 8)
            }
            WargaStyle.ANAK -> {
                hairCap(topY = 1.745f)
                b.sphere(g, 0.052f, 0.018f, Y(1.715f), headZ + 0.045f, hair,
                    sx = 1.15f, sy = 0.55f, sz = 0.9f, rz = -8f, segW = 14, segH = 10)
            }
            WargaStyle.PRIA -> {
                when (variant) {
                    0 -> {
                        hairCap()
                        b.sphere(g, 0.062f, 0.014f, Y(1.718f), headZ + 0.038f, hair,
                            sx = 1.18f, sy = 0.48f, sz = 0.92f, rz = -7f, segW = 16, segH = 10)
                    }
                    1 -> {
                        // keriting pendek rapat
                        hairCap(topY = 1.752f, rxScale = 1.07f)
                        val puffs = listOf(
                            Triple(-0.055f, 1.715f, 0.030f), Triple(0f, 1.738f, 0.012f),
                            Triple(0.055f, 1.715f, 0.030f), Triple(-0.068f, 1.675f, -0.025f),
                            Triple(0.068f, 1.675f, -0.025f)
                        )
                        for ((px, py, pz) in puffs) {
                            b.sphere(g, 0.034f, px, Y(py), headZ + pz, hair, segW = 12, segH = 9)
                        }
                    }
                    2 -> {
                        // belah tengah agak panjang
                        hairCap()
                        for (side in listOf(-1f, 1f)) {
                            b.capsule(g, 0.021f, Y(0.20f), side * 0.082f, Y(1.56f), headZ - 0.015f, hair, rz = side * 3f)
                            b.sphere(g, 0.044f, side * 0.042f, Y(1.712f), headZ + 0.042f, hair,
                                sx = 1.05f, sy = 0.52f, sz = 0.88f, rz = side * -13f, segW = 14, segH = 10)
                        }
                    }
                    else -> {
                        // cepak / buzz cut sangat tipis mengikuti kepala
                        hairCap(topY = 1.736f, back = 0.010f, rxScale = 1.018f)
                    }
                }
                if (variant == 0) {
                    // janggut tipis mengikuti rahang
                    b.lathe(g, listOf(
                        lp(Y(1.492f), headRx * 0.58f, headRz * 0.62f, headZ + 0.012f),
                        lp(Y(1.522f), headRx * 0.84f, headRz * 0.86f, headZ + 0.004f),
                        lp(Y(1.548f), headRx * 0.92f, headRz * 0.92f, headZ - 0.004f)
                    ), 0f, 0f, 0f, hair, segments = 22)
                    b.capsule(g, 0.004f, 0.018f, 0f, Y(1.538f), faceZ - 0.010f, lip, rz = 90f)
                }
            }
            else -> Unit // style baru: buildNewStyleHair di bawah
        }

        // Cabang rambut/penutup kepala varian 14.1.0 digabung di
        // fungsi terpisah supaya when di atas tetap ringkas; dipanggil
        // hanya untuk style baru (style lama sudah ditangani di atas).
        if (look.style in NEW_HAIR_STYLES) {
            buildNewStyleHair(b, g, look, headRx, headRz, headZ, faceZ, hair, fabric, ::Y)
        }

        // ---------- Helm pelanggan motor (v14) ----------
        // Hanya digambar saat naik motor (rideOnlyMotor): pelanggan
        // memakai helm selama berkendara, melepasnya saat turun.
        val helmet = b.lathe(g, listOf(
            lp(Y(1.585f), 0.104f, 0.114f, headZ - 0.008f),
            lp(Y(1.660f), 0.106f, 0.116f, headZ - 0.010f),
            lp(Y(1.720f), 0.088f, 0.098f, headZ - 0.012f),
            lp(Y(1.765f), 0.050f, 0.060f, headZ - 0.012f),
            lp(Y(1.780f), 0.004f, 0.004f, headZ - 0.012f)
        ), 0f, 0f, 0f, look.accent, segments = 20, gloss = true)
        helmet.rideOnlyMotor = true; helmet.detailLevel = 1
        val visor = b.sphere(g, 0.085f, 0f, Y(1.635f), headZ + 0.045f,
            Palette.GLASS_LIGHT, sx = 0.92f, sy = 0.66f, sz = 0.78f,
            gloss = true, alpha = 0.40f, segW = 16, segH = 12)
        visor.rideOnlyMotor = true; visor.detailLevel = 1
        val chinBar = b.sphere(g, 0.072f, 0f, Y(1.525f), headZ + 0.050f,
            look.accent, sx = 1.02f, sy = 0.48f, sz = 0.82f,
            gloss = true, segW = 16, segH = 10)
        chinBar.rideOnlyMotor = true; chinBar.detailLevel = 1

        // ---------- Sudut pose berkendara dari IK (v14) ----------
        // Dulu pelanggan memakai pose duduk kursi di kendaraan: tangan
        // di pangkuan (kadang memegang HP/gelas), kaki menembus bodi.
        // Sekarang tiap segmen lengan/kaki punya sudut motor & mobil
        // yang menaruh telapak tepat di grip stang/setir dan sepatu
        // di footstep/pedal, siku/lutut menekuk natural.
        for (part in g.parts) {
            if (part.poseKind == 0) continue
            val side = if (part.pos.x < 0f) -1f else 1f
            for (type in listOf(1, 2)) {
                when (part.poseKind) {
                    3, 4 -> {
                        val shoulder = Vector3(side * shoulderX, shoulderY, stoop)
                        val target = RideGeometry.localTarget(
                            hipY, type, RideGeometry.handRelHip(type, side)
                        )
                        val elbow = RideGeometry.elbowPos(
                            shoulder, target, 0.27f * u, 0.34f * u, side
                        )
                        val upperDir = Vector3(elbow).sub(shoulder).nor()
                        val foreDir = Vector3(target).sub(elbow).nor()
                        val (urx, urz) = RideGeometry.angles(upperDir)
                        val (frx, frz) = RideGeometry.angles(foreDir)
                        if (type == 1) {
                            part.rideMotorRx = urx; part.rideMotorRz = urz
                            part.rideMotorForeRx = frx; part.rideMotorForeRz = frz
                        } else {
                            part.rideCarRx = urx; part.rideCarRz = urz
                            part.rideCarForeRx = frx; part.rideCarForeRz = frz
                        }
                    }
                    1, 2 -> {
                        val legX = 0.088f * w
                        val hipPivot = Vector3(side * legX, hipY, 0f)
                        val kneeT = RideGeometry.localTarget(
                            hipY, type, RideGeometry.kneeRelHip(type, side)
                        )
                        val thighDir = Vector3(kneeT).sub(hipPivot).nor()
                        val kneeGeom = Vector3(hipPivot).mulAdd(thighDir, 0.455f * u)
                        val shoeT = RideGeometry.localTarget(
                            hipY, type, RideGeometry.shoeRelHip(type, side)
                        )
                        val shinDir = Vector3(shoeT).sub(kneeGeom).nor()
                        if (part.poseKind == 1) {
                            val (rx, rz) = RideGeometry.angles(thighDir)
                            if (type == 1) {
                                part.rideMotorRx = rx; part.rideMotorRz = rz
                            } else {
                                part.rideCarRx = rx; part.rideCarRz = rz
                            }
                        } else {
                            val (rx, rz) = RideGeometry.angles(shinDir)
                            val translate = Vector3(kneeGeom).sub(hipPivot)
                                .mulAdd(shinDir, -0.455f * u)
                            if (type == 1) {
                                part.rideMotorRx = rx; part.rideMotorRz = rz
                                part.rideMotorTranslate = translate
                            } else {
                                part.rideCarRx = rx; part.rideCarRz = rz
                                part.rideCarTranslate = translate
                            }
                        }
                    }
                }
            }
        }
        return g
    }

    /**
     * Warga siap pakai: warna muted realistis, variasi tubuh/rambut/pakaian.
     * Indeks 6 tetap ANAK (dipakai jalur anak sekolah di dunia).
     */
    fun presets(): List<WargaLook> = listOf(
        WargaLook(col(0xB9825E), col(0x5C6650), col(0x33373B), col(0x211A15), WargaStyle.PRIA, col(0x44546A)),
        WargaLook(col(0x9A6A48), col(0x6B7C7A), col(0x3A4149), col(0x171310), WargaStyle.PEMUDA_TOPI, col(0x51606B)),
        WargaLook(col(0xA97652), col(0xD8CFBB), col(0x5A4C3C), col(0x4A423C), WargaStyle.BAPAK_PECI),
        WargaLook(col(0xC08A64), col(0x7D8B6A), col(0x59614F), col(0x211A15), WargaStyle.WANITA_HIJAB, col(0xB98A8E)),
        WargaLook(col(0xB9825E), col(0x8A6D7B), col(0x5E4A56), col(0x2A201A), WargaStyle.IBU, col(0x7A5C48)),
        WargaLook(col(0x8F5F3E), col(0x7A6A55), col(0x39434E), col(0x171310), WargaStyle.MEKANIK),
        WargaLook(col(0xC08A64), col(0xB98A3E), col(0x46586B), col(0x211A15), WargaStyle.ANAK, col(0x5C6E7A)),
        WargaLook(col(0x7E5236), col(0x5F7268), col(0x3E4448), col(0x14100D), WargaStyle.WANITA_HIJAB, col(0x6E7F8D)),
        WargaLook(col(0xCE9A72), col(0xCFC8BA), col(0x2E3238), col(0x2E241C), WargaStyle.PRIA, col(0x5A4A5E)),
        WargaLook(col(0x9A6A48), col(0x556B5A), col(0x33373B), col(0x14100D), WargaStyle.PEMUDA_TOPI, col(0x8C7A4A)),
        WargaLook(col(0xC08A64), col(0xA87B7B), col(0x66505A), col(0x38251A), WargaStyle.IBU, col(0x4E6272)),
        WargaLook(col(0x8F5F3E), col(0xB9B2A4), col(0x4C4034), col(0x5E5852), WargaStyle.BAPAK_PECI),
        WargaLook(col(0xA97652), col(0x4E6272), col(0x2F3842), col(0x211A15), WargaStyle.PRIA, col(0x6E4A3A)),
        WargaLook(col(0xCE9A72), col(0x9A8B72), col(0x4A4238), col(0x3A2A1E), WargaStyle.IBU, col(0x71564A)),
        WargaLook(col(0x7E5236), col(0x6E5A4E), col(0x33302E), col(0x14100D), WargaStyle.PRIA, col(0x44546A)),
        WargaLook(col(0xB9825E), col(0x7C8478), col(0x46586B), col(0x211A15), WargaStyle.WANITA_HIJAB, col(0x8A7A68)),
        WargaLook(col(0x9A6A48), col(0x8C5A4A), col(0x3A4149), col(0x171310), WargaStyle.PEMUDA_TOPI, col(0x3E4A42)),
        WargaLook(col(0xC08A64), col(0x5C6650), col(0x4A4238), col(0x2A201A), WargaStyle.ANAK, col(0x7A5C48)),
        // ---- Varian 14.1.0 (indeks 18+, indeks lama tidak bergeser) ----
        WargaLook(col(0xB9825E), col(0x2E3A52), col(0x232830), col(0x1C1611), WargaStyle.BLAZER, col(0xC0392B)), // 18 blazer navy
        WargaLook(col(0xA97652), col(0xE8E0CC), col(0x5A4C3C), col(0x4A423C), WargaStyle.BAPAK_PECI, col(0xE3D5B8)), // 19 peci krem
        WargaLook(col(0x8F5F3E), col(0x7D8B6A), col(0x3E3A34), col(0x2A201A), WargaStyle.BAPAK_PECI, col(0x7A5230)), // 20 peci cokelat
        WargaLook(col(0xCE9A72), col(0xEDE6D6), col(0x59614F), col(0x211A15), WargaStyle.WANITA_HIJAB, col(0x9CAF88)), // 21 hijab sage
        WargaLook(col(0xC08A64), col(0xD9C8A8), col(0x4A4238), col(0x2A201A), WargaStyle.VENDOR, col(0x2E7D4F)), // 22 vendor celemek hijau
        WargaLook(col(0x9A6A48), col(0x12808A), col(0x2E3238), col(0x171310), WargaStyle.KURIR, col(0xE86A17)), // 23 kurir paket
        WargaLook(col(0x8F5F3E), col(0x6B7C7A), col(0x3A4149), col(0x171310), WargaStyle.KONSTRUKSI, col(0xE8B81C)), // 24 konstruksi
        WargaLook(col(0xCE9A72), col(0xF4F4F2), col(0x24304E), col(0x211A15), WargaStyle.ANAK, col(0xB3271E)), // 25 anak sekolah
        WargaLook(col(0xC08A64), col(0x7A5C6E), col(0x5E4A56), col(0xCFC8BE), WargaStyle.LANSIA, col(0x9CAF88)) // 26 lansia
    )

    private val NEW_HAIR_STYLES = setOf(
        WargaStyle.BLAZER, WargaStyle.KURIR, WargaStyle.KONSTRUKSI,
        WargaStyle.VENDOR, WargaStyle.LANSIA, WargaStyle.WARTEG
    )

    /** Warna peci dari accent look; accent oranye default = peci hitam. */
    private fun peciColor(look: WargaLook): Color {
        val a = look.accent
        val isDefaultOrange = a.r > 0.85f && a.g in 0.35f..0.50f && a.b < 0.20f
        return if (isDefaultOrange) col(0x232326) else a
    }

    /**
     * Rambut/penutup kepala style baru 14.1.0. Geometri sama-sama
     * lathe/kapsul mengikuti kepala seperti style lama; [Y] skala
     * vertikal basis tubuh dari [create].
     */
    private fun buildNewStyleHair(
        b: AssetBuilder, g: AssetGroup, look: WargaLook,
        headRx: Float, headRz: Float, headZ: Float, faceZ: Float,
        hair: Color, fabric: String, Y: (Float) -> Float
    ) {
        fun hairCap(topY: Float = 1.742f, back: Float = 0.016f, rxScale: Float = 1.035f) {
            b.lathe(g, listOf(
                lp(Y(1.622f), headRx * rxScale, headRz * 1.02f, headZ - back),
                lp(Y(1.665f), headRx * rxScale * 1.01f, headRz * 1.03f, headZ - back),
                lp(Y(1.705f), headRx * 0.90f, headRz * 0.94f, headZ - back - 0.004f),
                lp(Y(topY), headRx * 0.48f, headRz * 0.55f, headZ - back - 0.006f),
                lp(Y(topY + 0.012f), 0.004f, 0.004f, headZ - back - 0.006f)
            ), 0f, 0f, 0f, hair, segments = 28)
        }
        when (look.style) {
            WargaStyle.BLAZER -> {
                // rambut rapi belah samping ala kantor
                hairCap()
                b.sphere(g, 0.060f, 0.020f, Y(1.720f), headZ + 0.034f, hair,
                    sx = 1.15f, sy = 0.46f, sz = 0.90f, rz = -10f, segW = 16, segH = 10)
                for (side in listOf(-1f, 1f)) {
                    b.capsule(g, 0.016f, Y(0.08f), side * 0.080f, Y(1.608f), headZ - 0.01f, hair)
                }
            }
            WargaStyle.KURIR -> {
                hairCap(topY = 1.732f)
                // topi kurir warna perusahaan + lidah depan
                b.lathe(g, listOf(
                    lp(Y(1.672f), 0.090f, 0.098f, headZ - 0.008f),
                    lp(Y(1.725f), 0.086f, 0.094f, headZ - 0.008f),
                    lp(Y(1.762f), 0.058f, 0.066f, headZ - 0.008f),
                    lp(Y(1.772f), 0.004f, 0.004f, headZ - 0.008f)
                ), 0f, 0f, 0f, look.accent, segments = 26, tex = fabric)
                b.sphere(g, 0.070f, 0f, Y(1.678f), headZ + 0.105f, look.accent,
                    sx = 0.92f, sy = 0.14f, sz = 1.15f, rx = 5f, segW = 16, segH = 8)
            }
            WargaStyle.KONSTRUKSI -> {
                // helm proyek: kubah + brim lebar + garis tengah
                val hardHat = b.lathe(g, listOf(
                    lp(Y(1.660f), 0.098f, 0.106f, headZ - 0.006f),
                    lp(Y(1.720f), 0.092f, 0.100f, headZ - 0.006f),
                    lp(Y(1.768f), 0.062f, 0.070f, headZ - 0.006f),
                    lp(Y(1.782f), 0.004f, 0.004f, headZ - 0.006f)
                ), 0f, 0f, 0f, col(0xF2C230), segments = 26, gloss = true)
                val brim = b.cylinder(g, 0.118f, 0.018f, 0f, Y(1.662f), headZ - 0.006f,
                    col(0xE8B81C), divisions = 20, gloss = true, sz = 1.08f)
                val ridge = b.box(g, 0.030f, 0.022f, 0.150f, 0f, Y(1.762f), headZ - 0.006f,
                    col(0xE8B81C), gloss = true)
                hardHat.rideHide = true; brim.rideHide = true; ridge.rideHide = true
            }
            WargaStyle.VENDOR -> {
                hairCap()
                // sanggul vendor + rambut belakang pendek rapi
                b.sphere(g, 0.044f, 0f, Y(1.705f), headZ - 0.108f, hair, segW = 14, segH = 10)
                b.lathe(g, listOf(
                    lp(Y(1.34f), 0.086f, 0.040f, headZ - 0.102f),
                    lp(Y(1.50f), 0.092f, 0.048f, headZ - 0.098f),
                    lp(Y(1.66f), 0.086f, 0.052f, headZ - 0.080f)
                ), 0f, 0f, 0f, hair, segments = 22)
                for (side in listOf(-1f, 1f)) {
                    b.capsule(g, 0.018f, Y(0.18f), side * 0.080f, Y(1.55f), headZ - 0.018f, hair, rz = side * 3f)
                }
            }
            WargaStyle.LANSIA -> {
                // rambut uban tipis + sanggul kecil + kacamata
                hairCap(topY = 1.736f, rxScale = 1.02f)
                b.sphere(g, 0.038f, 0f, Y(1.70f), headZ - 0.102f, hair, segW = 14, segH = 10)
                for (side in listOf(-1f, 1f)) {
                    b.cylinder(g, 0.023f, 0.004f, side * 0.032f, Y(1.630f), faceZ + 0.004f,
                        Palette.GLASS_LIGHT, rx = 90f, divisions = 18, alpha = 0.35f)
                    b.capsule(g, 0.0028f, 0.040f, side * 0.032f, Y(1.654f), faceZ + 0.005f, Palette.BLACK, rz = 90f)
                    b.capsule(g, 0.0028f, 0.072f, side * 0.062f, Y(1.642f), headZ + 0.045f, Palette.BLACK, rx = 90f)
                }
                b.capsule(g, 0.0028f, 0.018f, 0f, Y(1.644f), faceZ + 0.005f, Palette.BLACK, rz = 90f)
            }
            WargaStyle.WARTEG -> {
                // Rambut panjang original bergaya anime sopan: poni
                // belah tengah, dua helai sisi membingkai wajah, massa
                // rambut belakang jatuh sampai pinggang, pita kecil.
                hairCap(topY = 1.750f, rxScale = 1.045f)
                for (side in listOf(-1f, 1f)) {
                    // poni belah tengah
                    b.sphere(g, 0.046f, side * 0.040f, Y(1.706f), headZ + 0.052f, hair,
                        sx = 1.02f, sy = 0.72f, sz = 0.80f, rz = side * -16f, segW = 14, segH = 10)
                    // helai sisi panjang di depan bahu (sopan, menutup sisi)
                    b.capsule(g, 0.026f, Y(0.42f), side * 0.088f, Y(1.42f), headZ + 0.010f, hair, rz = side * 4f)
                    b.sphere(g, 0.030f, side * 0.096f, Y(1.205f), headZ + 0.016f, hair,
                        sx = 0.85f, sy = 1.5f, sz = 0.85f, segW = 12, segH = 9)
                }
                // massa rambut belakang sampai pinggang, ujung meruncing
                b.lathe(g, listOf(
                    lp(Y(0.98f), 0.058f, 0.034f, headZ - 0.118f),
                    lp(Y(1.16f), 0.088f, 0.046f, headZ - 0.116f),
                    lp(Y(1.40f), 0.098f, 0.054f, headZ - 0.108f),
                    lp(Y(1.62f), 0.094f, 0.058f, headZ - 0.092f),
                    lp(Y(1.72f), 0.078f, 0.056f, headZ - 0.072f)
                ), 0f, 0f, 0f, hair, segments = 24)
                // pita rambut kecil warna accent
                for (side in listOf(-1f, 1f)) {
                    b.sphere(g, 0.024f, side * 0.052f, Y(1.728f), headZ - 0.055f, look.accent,
                        sx = 1.35f, sy = 0.62f, sz = 0.55f, rz = side * 24f, segW = 12, segH = 8)
                }
                b.sphere(g, 0.016f, 0f, Y(1.728f), headZ - 0.052f, look.accent, segW = 10, segH = 8)
            }
            else -> Unit
        }
    }

    /** Kasir toko bangunan (rompi hijau muted + name tag). */
    fun kasirLook(): WargaLook =
        WargaLook(col(0xC08A64), col(0xD9D5CC), col(0x3E4A56), col(0x2A201A), WargaStyle.KASIR, col(0x4E6E58))

    /**
     * Mbak Sari, pedagang Warteg Sari Rasa: perempuan original
     * bergaya anime sopan — rambut cokelat panjang berpita, blus
     * krem lengan panjang, celemek hijau berenda, rok panjang.
     * Bukan salinan karakter/aset mana pun.
     */
    fun wartegLook(): WargaLook =
        WargaLook(col(0xE8B48E), col(0xF2E3C9), col(0x7A4A3A), col(0x4A2A18), WargaStyle.WARTEG, col(0xC0392B))

    /** Paman Darma: batik cokelat muted, rambut uban, kacamata, sarung di bahu. */
    fun pamanLook(): WargaLook =
        WargaLook(col(0xA97652), col(0x8A6A4E), col(0x3E3A34), col(0xB4AEA6), WargaStyle.PAMAN, col(0xC9B18C))
}
