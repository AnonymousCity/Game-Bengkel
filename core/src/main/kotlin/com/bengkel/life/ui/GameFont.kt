package com.bengkel.life.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont

/**
 * Font UI bersama: bitmap font tajam hasil generate dari DejaVu Sans Bold
 * (assets/fonts/bengkel.fnt + bengkel.png, ukuran dasar 48px) supaya teks
 * HUD/menu/HP jelas terbaca di HP, menggantikan BitmapFont bawaan LibGDX
 * yang kecil dan buram. Skala diatur relatif terhadap ukuran dasar 48px.
 */
object GameFont {
    private const val BASE_SIZE = 48f

    /** Buat font dengan tinggi huruf kira-kira [pixelSize] di viewport UI. */
    fun create(pixelSize: Float): BitmapFont {
        val font = try {
            BitmapFont(Gdx.files.internal("fonts/bengkel.fnt"))
        } catch (t: Throwable) {
            BitmapFont() // cadangan darurat kalau aset font hilang
        }
        font.data.setScale(pixelSize / BASE_SIZE)
        font.region.texture.setFilter(
            Texture.TextureFilter.Linear, Texture.TextureFilter.Linear
        )
        return font
    }
}

/** Format uang Indonesia: 1505000 -> "Rp1.505.000". */
fun fmtRp(amount: Int): String {
    val sign = if (amount < 0) "-" else ""
    val digits = kotlin.math.abs(amount).toString()
    val grouped = StringBuilder()
    digits.forEachIndexed { i, ch ->
        if (i > 0 && (digits.length - i) % 3 == 0) grouped.append('.')
        grouped.append(ch)
    }
    return "${sign}Rp$grouped"
}
