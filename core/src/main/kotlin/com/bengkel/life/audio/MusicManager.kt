package com.bengkel.life.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.bengkel.life.ui.GameSettings

/**
 * Musik latar original (synth programatik, assets/music/bengkel_loop.ogg,
 * loop 38,4 detik) yang diputar bersama di menu & gameplay tanpa restart
 * saat pindah layar. Semua kegagalan audio ditelan aman: game tetap jalan
 * tanpa musik bila perangkat/berkas audio tidak tersedia.
 */
object MusicManager {
    private var music: Music? = null
    private var failed = false
    private var ducked = false

    private fun ensure(): Music? {
        if (failed) return null
        if (music == null) {
            try {
                if (Gdx.audio == null || Gdx.files == null) return null
                music = Gdx.audio.newMusic(Gdx.files.internal("music/bengkel_loop.ogg")).apply {
                    isLooping = true
                }
            } catch (t: Throwable) {
                failed = true
                music = null
                return null
            }
        }
        return music
    }

    private fun applyVolume() {
        try {
            val base = if (GameSettings.musicMuted) 0f else GameSettings.musicVolume
            music?.volume = if (ducked) base * 0.35f else base
        } catch (t: Throwable) { /* audio tidak tersedia: abaikan */ }
    }

    /** Mulai/lanjutkan musik (aman dipanggil berulang & tanpa audio). */
    fun start() {
        try {
            val m = ensure() ?: return
            applyVolume()
            if (!m.isPlaying) m.play()
        } catch (t: Throwable) { failed = true }
    }

    fun pause() {
        try { if (music?.isPlaying == true) music?.pause() } catch (t: Throwable) { }
    }

    fun resume() = start()

    /** Kecilkan volume saat dialog pause terbuka, pulihkan setelahnya. */
    fun setDucked(value: Boolean) {
        ducked = value
        applyVolume()
    }

    /** Terapkan volume/mute terbaru dari Settings (langsung terdengar). */
    fun refreshVolume() {
        applyVolume()
        if (!GameSettings.musicMuted) start()
    }

    val isPlaying: Boolean
        get() = try { music?.isPlaying == true } catch (t: Throwable) { false }
}
