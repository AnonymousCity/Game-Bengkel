package com.bengkel.life

import com.badlogic.gdx.Game
import com.bengkel.life.screens.MainMenuScreen

class BengkelGame : Game() {

    override fun create() {
        setScreen(MainMenuScreen(this))
    }
}
