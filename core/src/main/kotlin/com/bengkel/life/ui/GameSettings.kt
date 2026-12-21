package com.bengkel.life.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

/**
 * Pengaturan pemain yang tersimpan antar sesi: sensitivitas kamera,
 * volume/mute musik, dan kualitas grafis (jarak render).
 * Di luar aplikasi LibGDX (tes logika) memakai nilai memori.
 */
object GameSettings {
    private var memSensitivity = 0.22f
    private var memMusicVolume = 0.55f
    private var memMusicMuted = false
    private var memQuality = 1 // 0 Rendah, 1 Sedang, 2 Tinggi
    private var memObjectiveMinimized = false

    private fun prefs(): Preferences? =
        try { if (Gdx.app != null) Gdx.app.getPreferences("bengkel_settings") else null }
        catch (t: Throwable) { null }

    var sensitivity: Float
        get() = prefs()?.getFloat("sensitivity", memSensitivity) ?: memSensitivity
        set(v) {
            memSensitivity = v.coerceIn(0.10f, 0.50f)
            prefs()?.apply { putFloat("sensitivity", memSensitivity); flush() }
        }

    var musicVolume: Float
        get() = prefs()?.getFloat("music_volume", memMusicVolume) ?: memMusicVolume
        set(v) {
            memMusicVolume = v.coerceIn(0f, 1f)
            prefs()?.apply { putFloat("music_volume", memMusicVolume); flush() }
        }

    var musicMuted: Boolean
        get() = prefs()?.getBoolean("music_muted", memMusicMuted) ?: memMusicMuted
        set(v) {
            memMusicMuted = v
            prefs()?.apply { putBoolean("music_muted", v); flush() }
        }

    /** 0 = Rendah, 1 = Sedang, 2 = Tinggi. */
    var quality: Int
        get() = prefs()?.getInteger("quality", memQuality) ?: memQuality
        set(v) {
            memQuality = v.coerceIn(0, 2)
            prefs()?.apply { putInteger("quality", memQuality); flush() }
        }

    /** Panel objective diminimize; diingat antar sesi. */
    var objectiveMinimized: Boolean
        get() = prefs()?.getBoolean("objective_minimized", memObjectiveMinimized) ?: memObjectiveMinimized
        set(v) {
            memObjectiveMinimized = v
            prefs()?.apply { putBoolean("objective_minimized", v); flush() }
        }

    val qualityName: String
        get() = when (quality) { 0 -> "Rendah"; 2 -> "Tinggi"; else -> "Sedang" }

    /** Jarak pandang kamera sesuai kualitas. */
    val cameraFar: Float
        get() = when (quality) { 0 -> 95f; 2 -> 165f; else -> 135f }

    /** Jarak culling aset statis sesuai kualitas. */
    val cullDistance: Float
        get() = when (quality) { 0 -> 55f; 2 -> 88f; else -> 72f }
}
