package com.bengkel.life.lwjgl3

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.bengkel.life.BengkelGame

fun main() {
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("Bengkel Life Simulator")
        setWindowedMode(1280, 720)
        useVsync(true)
        setForegroundFPS(60)
    }
    Lwjgl3Application(BengkelGame(), config)
}
