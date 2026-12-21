package com.bengkel.life.android

import android.os.Bundle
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
            // Tombol Back HP ditangani game (tutup overlay/pause),
            // bukan langsung keluar aplikasi.
            catchBackKey = true
        }
        initialize(BengkelGame(), config)
    }
}
