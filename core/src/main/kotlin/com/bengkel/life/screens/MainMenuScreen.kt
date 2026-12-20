package com.bengkel.life.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.bengkel.life.BengkelGame
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.save.SaveLoadSystem
import com.bengkel.life.world.WorkshopWorld3D
import kotlin.math.cos
import kotlin.math.sin

/**
 * Menu utama sebelum bermain: latarnya kota 3D yang hidup (warga berjalan,
 * mobil & motor lalu lintas) dengan kamera sinematik mengelilingi bengkel,
 * jadi suasana kotanya sudah terasa sebelum menekan tombol main.
 */
class MainMenuScreen(
    private val game: BengkelGame,
    initialSensitivity: Float = 0.22f
) : ScreenAdapter() {

    private val stage = Stage(ExtendViewport(1280f, 720f))
    private val titleFont = BitmapFont().apply { data.setScale(3.4f) }
    private val subtitleFont = BitmapFont().apply { data.setScale(1.5f) }
    private val buttonFont = BitmapFont().apply { data.setScale(1.7f) }
    private val smallFont = BitmapFont().apply { data.setScale(1.15f) }

    // Dunia kota untuk latar menu
    private val physicsWorld = BulletPhysicsWorld()
    private val world3D = WorkshopWorld3D(physicsWorld)
    private val modelBatch = ModelBatch()
    private val camera = PerspectiveCamera(
        58f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()
    ).apply {
        near = 0.5f
        far = 220f
    }
    private var orbitAngle: Float = 0.62f
    private var elapsed: Float = 0f

    private val panelTexture = createSolidTexture(Color(0.05f, 0.08f, 0.12f, 0.78f))
    private val btnUpTexture = createSolidTexture(Color(0.90f, 0.48f, 0.10f, 0.96f))
    private val btnDownTexture = createSolidTexture(Color(0.62f, 0.30f, 0.05f, 0.96f))
    private val btnAltTexture = createSolidTexture(Color(0.13f, 0.30f, 0.45f, 0.92f))
    private val saveSystem = SaveLoadSystem()

    private var lookSensitivity: Float = initialSensitivity.coerceIn(0.10f, 0.50f)
    private var showSettings: Boolean = false
    private var pendingAction: (() -> Unit)? = null
    private var disposed: Boolean = false

    init {
        Gdx.input.inputProcessor = stage
        rebuildUi()
    }

    private fun menuButton(
        text: String,
        primary: Boolean = true,
        action: () -> Unit
    ): TextButton {
        val style = TextButton.TextButtonStyle(
            TextureRegionDrawable(TextureRegion(if (primary) btnUpTexture else btnAltTexture)),
            TextureRegionDrawable(TextureRegion(btnDownTexture)),
            null,
            buttonFont
        ).apply { fontColor = Color.WHITE }
        return TextButton(text, style).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    action()
                }
            })
        }
    }

    private fun rebuildUi() {
        stage.clear()

        val titleStyle = Label.LabelStyle(titleFont, Color.WHITE)
        val accentStyle = Label.LabelStyle(titleFont, Color(1f, 0.62f, 0.18f, 1f))
        val subtitleStyle = Label.LabelStyle(subtitleFont, Color(0.85f, 0.89f, 0.94f, 1f))
        val smallStyle = Label.LabelStyle(smallFont, Color(0.78f, 0.83f, 0.90f, 1f))

        // Panel menu di kiri, kota terlihat di kanan & sekelilingnya
        val panel = Table().apply {
            background = TextureRegionDrawable(TextureRegion(panelTexture))
            pad(42f, 48f, 42f, 48f)
            left()
        }
        panel.add(Label("BENGKEL", titleStyle)).left().row()
        panel.add(Label("LIFE SIMULATOR", accentStyle)).left().padBottom(10f).row()
        panel.add(
            Label("Kelola bengkel warisan ayah,\nservis kendaraan warga kota,\ndan lunasi utang lama.", subtitleStyle)
        ).left().padBottom(30f).row()

        if (!showSettings) {
            if (saveSystem.hasSavedGame()) {
                panel.add(
                    menuButton("LANJUTKAN") {
                        pendingAction = {
                            game.setScreen(GameScreen(game, resetNewGame = false, lookSensitivity = lookSensitivity))
                        }
                    }
                ).width(400f).height(76f).left().padBottom(14f).row()
            }
            panel.add(
                menuButton("GAME BARU") {
                    pendingAction = {
                        game.setScreen(GameScreen(game, resetNewGame = true, lookSensitivity = lookSensitivity))
                    }
                }
            ).width(400f).height(76f).left().padBottom(14f).row()
            panel.add(
                menuButton("PENGATURAN", primary = false) {
                    showSettings = true
                    rebuildUi()
                }
            ).width(400f).height(66f).left().row()
        } else {
            val sensPct = ((lookSensitivity / 0.50f) * 100f).toInt()
            panel.add(Label("Sensitivitas kamera: $sensPct%", subtitleStyle)).left().padBottom(16f).row()
            val sensRow = Table()
            sensRow.add(
                menuButton("- Turunkan", primary = false) {
                    lookSensitivity = (lookSensitivity - 0.05f).coerceIn(0.10f, 0.50f)
                    rebuildUi()
                }
            ).width(192f).height(64f).padRight(16f)
            sensRow.add(
                menuButton("+ Naikkan", primary = false) {
                    lookSensitivity = (lookSensitivity + 0.05f).coerceIn(0.10f, 0.50f)
                    rebuildUi()
                }
            ).width(192f).height(64f)
            panel.add(sensRow).left().padBottom(18f).row()
            panel.add(
                menuButton("KEMBALI") {
                    showSettings = false
                    rebuildUi()
                }
            ).width(400f).height(66f).left().row()
        }

        panel.add(
            Label("Warga, mobil & motor di latar ini\nbergerak langsung dari dalam game.", smallStyle)
        ).left().padTop(28f).row()

        val root = Table().apply {
            setFillParent(true)
            left()
            add(panel).left().padLeft(56f)
        }
        stage.addActor(root)
    }

    private fun createSolidTexture(color: Color): Texture {
        val pixmap = Pixmap(4, 4, Pixmap.Format.RGBA8888).apply {
            setColor(color)
            fill()
        }
        return Texture(pixmap).also { pixmap.dispose() }
    }

    override fun render(delta: Float) {
        val clamped = delta.coerceAtMost(0.05f)
        elapsed += clamped

        // Kamera sinematik mengelilingi bengkel & jalan raya
        orbitAngle += clamped * 0.045f
        val radius = 31f
        val centerX = 0f
        val centerZ = 6f
        camera.position.set(
            centerX + sin(orbitAngle) * radius,
            10.5f + sin(elapsed * 0.16f) * 2.2f,
            centerZ + cos(orbitAngle) * radius
        )
        camera.lookAt(centerX, 1.4f, centerZ)
        camera.up.set(Vector3.Y)
        camera.update()

        // Kota tetap hidup di menu: warga jalan, kendaraan lalu lintas
        world3D.updateVisualState(
            delta = clamped,
            hourOfDay = 10.5f,
            beaconColor = Color(0.25f, 0.75f, 0.95f, 1f),
            readyForPickup = false
        )

        Gdx.gl.glClearColor(0.55f, 0.72f, 0.88f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        modelBatch.begin(camera)
        world3D.render(modelBatch, camera)
        modelBatch.end()

        stage.act(clamped)
        stage.draw()

        // Pindah layar setelah stage selesai menggambar (aman untuk dispose)
        pendingAction?.let { action ->
            pendingAction = null
            action()
        }
    }

    override fun resize(width: Int, height: Int) {
        stage.viewport.update(width, height, true)
        camera.viewportWidth = width.toFloat()
        camera.viewportHeight = height.toFloat()
        camera.update()
    }

    override fun hide() {
        dispose()
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        stage.dispose()
        titleFont.dispose()
        subtitleFont.dispose()
        buttonFont.dispose()
        smallFont.dispose()
        panelTexture.dispose()
        btnUpTexture.dispose()
        btnDownTexture.dispose()
        btnAltTexture.dispose()
        modelBatch.dispose()
        world3D.dispose()
        physicsWorld.dispose()
    }
}
