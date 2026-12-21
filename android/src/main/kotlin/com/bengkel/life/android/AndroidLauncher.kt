package com.bengkel.life.android

import android.os.Bundle
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.bengkel.life.BengkelGame

class AndroidLauncher : AndroidApplication() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }
        initialize(BengkelGame(), config)
        // Tombol Back HP ditangani game (tutup overlay/pause),
        // bukan langsung keluar aplikasi.
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
    }
}
