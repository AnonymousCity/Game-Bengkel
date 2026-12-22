package com.bengkel.life.screens

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.InputMultiplexer
import com.badlogic.gdx.ScreenAdapter
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Container
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.bengkel.life.BengkelGame
import com.bengkel.life.audio.MusicManager
import com.bengkel.life.ui.GameSettings
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.save.SaveLoadSystem
import com.bengkel.life.ui.GameFont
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
    // Tipografi menu v6 lebih proporsional: judul 50 > tombol 27 >
    // subjudul 24 > kecil 19 (sebelumnya panel memenuhi layar).
    private val titleFont = GameFont.create(44f)
    private val subtitleFont = GameFont.create(22f)
    private val buttonFont = GameFont.create(25f)
    private val smallFont = GameFont.create(18f)
    private val compactFont = GameFont.create(15f)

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

    // ---- Tema modern v8 (sama dengan GameScreen, drawable di-cache) ----
    private val themeTextures = mutableListOf<Texture>()
    // Logo aplikasi v9 (assets/logo), dimuat sekali untuk header menu.
    private val logoDrawable: TextureRegionDrawable? by lazy {
        try {
            val file = Gdx.files.internal("logo/bengkel_life_logo_small.png")
            if (file.exists()) {
                val tex = Texture(file).apply {
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                }
                themeTextures.add(tex)
                TextureRegionDrawable(TextureRegion(tex))
            } else null
        } catch (t: Throwable) { null }
    }
    private val drawableCache = mutableMapOf<String, NinePatchDrawable>()

    private fun colorKey(c: Color): String =
        "${(c.r * 255).toInt()},${(c.g * 255).toInt()},${(c.b * 255).toInt()},${(c.a * 255).toInt()}"

    private fun darken(c: Color, f: Float): Color = Color(c.r * f, c.g * f, c.b * f, c.a)
    private fun lighten(c: Color, f: Float): Color = Color(
        c.r + (1f - c.r) * f, c.g + (1f - c.g) * f, c.b + (1f - c.b) * f, c.a
    )

    private fun fillRoundedRect(pixmap: Pixmap, x: Int, y: Int, w: Int, h: Int, r: Int) {
        val rr = r.coerceAtMost(minOf(w, h) / 2)
        pixmap.fillRectangle(x + rr, y, w - rr * 2, h)
        pixmap.fillRectangle(x, y + rr, w, h - rr * 2)
        pixmap.fillCircle(x + rr, y + rr, rr)
        pixmap.fillCircle(x + w - rr, y + rr, rr)
        pixmap.fillCircle(x + rr, y + h - rr, rr)
        pixmap.fillCircle(x + w - rr, y + h - rr, rr)
    }

    private fun gradientRoundedDrawable(
        top: Color, bottom: Color, border: Color, radius: Int = 20,
        horizontal: Boolean = false
    ): NinePatchDrawable {
        val key = "gr$radius:${if (horizontal) "h" else "v"}:" +
            colorKey(top) + ">" + colorKey(bottom) + ">" + colorKey(border)
        return drawableCache.getOrPut(key) {
            // Gambar per piksel dengan SDF persegi membulat: gradasi +
            // cincin border 2,5px mengikuti lengkung sudut dengan bersih.
            // Sekali per kombinasi warna (di-cache), 128x128 piksel.
            val size = 128
            val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888)
            pixmap.blending = Pixmap.Blending.None
            pixmap.setColor(Color.CLEAR); pixmap.fill()
            val half = size / 2f
            val r = radius.toFloat()
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val qx = kotlin.math.abs(x + 0.5f - half) - (half - r)
                    val qy = kotlin.math.abs(y + 0.5f - half) - (half - r)
                    val ax = maxOf(qx, 0f); val ay = maxOf(qy, 0f)
                    val dist = kotlin.math.sqrt(ax * ax + ay * ay) +
                        minOf(maxOf(qx, qy), 0f) - r
                    if (dist > 0f) continue
                    if (dist > -2.5f && border.a > 0f) {
                        pixmap.setColor(border)
                    } else {
                        val t = (if (horizontal) x else y).toFloat() / size
                        pixmap.setColor(
                            top.r + (bottom.r - top.r) * t,
                            top.g + (bottom.g - top.g) * t,
                            top.b + (bottom.b - top.b) * t,
                            top.a + (bottom.a - top.a) * t
                        )
                    }
                    pixmap.drawPixel(x, y)
                }
            }
            val tex = Texture(pixmap).also { pixmap.dispose(); themeTextures.add(it) }
            // Split nine-patch di radius: sudut utuh, tengah gradasi meregang.
            // minWidth/Height wajib kecil: bawaan nine-patch = ukuran tekstur
            // penuh (128) sehingga band header/chip jadi raksasa.
            NinePatchDrawable(NinePatch(tex, radius, radius, radius, radius)).apply {
                minWidth = radius * 2f
                minHeight = radius * 2f
            }
        }
    }

    private fun roundedDrawable(color: Color, radius: Int): NinePatchDrawable =
        drawableCache.getOrPut("rd$radius:" + colorKey(color)) {
            val size = radius * 2 + 8
            val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
                setColor(Color.CLEAR); fill()
                setColor(color)
                fillRoundedRect(this, 0, 0, size, size, radius)
            }
            val tex = Texture(pixmap).also { pixmap.dispose(); themeTextures.add(it) }
            NinePatchDrawable(NinePatch(tex, radius, radius, radius, radius)).apply {
                minWidth = radius * 2f
                minHeight = radius * 2f
            }
        }

    private val panelDrawable = gradientRoundedDrawable(
        Color(0.11f, 0.15f, 0.22f, 0.90f), Color(0.05f, 0.07f, 0.11f, 0.90f),
        Color(0.20f, 0.55f, 0.58f, 0.85f), 24
    )
    private val headerDrawable = gradientRoundedDrawable(
        Color(0.42f, 0.22f, 0.07f, 0.95f), Color(0.06f, 0.24f, 0.28f, 0.95f),
        Color(0.95f, 0.55f, 0.15f, 0.90f), 16, horizontal = true
    )
    private val shadowDrawable = roundedDrawable(Color(0f, 0f, 0f, 0.38f), 24)
    private val chipOrange = gradientRoundedDrawable(
        Color(0.98f, 0.60f, 0.16f, 1f), Color(0.82f, 0.42f, 0.07f, 1f),
        Color(1f, 0.78f, 0.42f, 1f), 12
    )
    private val chipTeal = gradientRoundedDrawable(
        Color(0.14f, 0.62f, 0.66f, 1f), Color(0.07f, 0.42f, 0.48f, 1f),
        Color(0.45f, 0.88f, 0.90f, 1f), 12
    )
    private val chipDark = gradientRoundedDrawable(
        Color(0.22f, 0.28f, 0.38f, 0.97f), Color(0.12f, 0.16f, 0.24f, 0.97f),
        Color(0.40f, 0.52f, 0.68f, 0.85f), 12
    )
    private val dividerDrawable = gradientRoundedDrawable(
        Color(0.95f, 0.55f, 0.15f, 0.85f), Color(0.15f, 0.65f, 0.68f, 0.85f),
        Color(0f, 0f, 0f, 0f), 2, horizontal = true
    )
    private val scrollStyle = ScrollPane.ScrollPaneStyle().apply {
        vScroll = roundedDrawable(Color(1f, 1f, 1f, 0.14f), 5)
        vScrollKnob = gradientRoundedDrawable(
            Color(0.14f, 0.62f, 0.66f, 0.95f), Color(0.07f, 0.42f, 0.48f, 0.95f),
            Color(0.45f, 0.88f, 0.90f, 0.95f), 5
        )
    }
    private val saveSystem = SaveLoadSystem()
    private val fpsPanel = Table()
    private val fpsLabel = Label(
        "", Label.LabelStyle(compactFont, Color(0.88f, 0.92f, 0.97f, 1f))
    ).apply { setAlignment(Align.center) }
    private val stylePrimary = themedStyle(Color(0.88f, 0.48f, 0.10f, 0.97f))
    private val styleAlt = themedStyle(Color(0.16f, 0.42f, 0.70f, 0.97f))
    private val styleDarkBtn = themedStyle(Color(0.23f, 0.29f, 0.40f, 0.97f))
    private val chipLabelStyle = Label.LabelStyle(smallFont, Color.WHITE)

    private var settingsScrollPane: ScrollPane? = null
    private var settingsScrollY = 0f

    // Skala resolusi latar 3D menu (FBO) + batas FPS, sama seperti game.
    private val blitBatch = SpriteBatch()
    private var frameBuffer: FrameBuffer? = null
    private var fboRegion: TextureRegion? = null
    private var fboFailed = false
    private var fpsFrames = 0
    private var fpsWindowSeconds = 0f

    private var lookSensitivity: Float = initialSensitivity.coerceIn(0.10f, 0.50f)
    private var showSettings: Boolean = false
    /** Konfirmasi timpa save saat GAME BARU ditekan padahal ada save. */
    private var confirmNewGame: Boolean = false
    private var pendingAction: (() -> Unit)? = null
    private var disposed: Boolean = false

    init {
        lookSensitivity = GameSettings.sensitivity
        applyQuality()
        MusicManager.start()
        val backProcessor = object : InputAdapter() {
            override fun keyDown(keycode: Int): Boolean {
                if (keycode == Input.Keys.BACK || keycode == Input.Keys.ESCAPE) {
                    if (confirmNewGame) {
                        confirmNewGame = false
                        rebuildUi()
                    } else if (showSettings) {
                        showSettings = false
                        rebuildUi()
                    } else if (keycode == Input.Keys.BACK) {
                        Gdx.app.exit()
                    }
                    return true
                }
                return false
            }
        }
        Gdx.input.inputProcessor = InputMultiplexer(stage, backProcessor)
        rebuildUi()
    }

    override fun resume() {
        MusicManager.start()
    }

    private fun themedStyle(base: Color): TextButton.TextButtonStyle =
        TextButton.TextButtonStyle(
            gradientRoundedDrawable(lighten(base, 0.22f), darken(base, 0.82f), lighten(base, 0.45f), 12),
            gradientRoundedDrawable(darken(base, 0.72f), darken(base, 0.48f), darken(base, 0.85f), 12),
            null, buttonFont
        ).apply {
            fontColor = Color.WHITE
            downFontColor = Color(1f, 0.92f, 0.80f, 1f)
        }

    private fun menuButton(
        text: String,
        primary: Boolean = true,
        selected: Boolean = false,
        action: () -> Unit
    ): TextButton {
        val style = when {
            selected -> stylePrimary
            primary -> stylePrimary
            else -> styleDarkBtn
        }
        return TextButton(text, style).apply {
            label.setWrap(true)
            label.setAlignment(Align.center)
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    action()
                }
            })
        }
    }

    private fun infoChip(text: String, bg: NinePatchDrawable = chipTeal): Table =
        Table().apply {
            background = bg
            pad(5f, 14f, 5f, 14f)
            add(Label(text, chipLabelStyle).apply { setAlignment(Align.center) })
        }

    /** Terapkan preset/grafis ke latar menu langsung. */
    private fun applyQuality() {
        camera.far = GameSettings.cameraFar
        camera.update()
        val d = GameSettings.renderDistance
        world3D.maxRenderDistanceSq = d * d
        val detail = GameSettings.detailDistance // turunan jarak render (agen A): wajah tetap terbaca jarak dekat
        world3D.detailDistanceSq = detail * detail
        world3D.crowdDensity = GameSettings.crowdDensity
        world3D.npcDetailLevel = GameSettings.npcDetail
        world3D.lightingQuality = GameSettings.lightingQuality
        fpsPanel.isVisible = GameSettings.showFps
        fboFailed = false
        if (GameSettings.resolutionScale >= 0.999f) disposeFrameBuffer()
    }

    private fun disposeFrameBuffer() {
        frameBuffer?.dispose()
        frameBuffer = null
        fboRegion = null
    }

    private fun ensureFrameBuffer(): FrameBuffer? {
        val scale = GameSettings.resolutionScale.coerceIn(0.5f, 1f)
        if (scale >= 0.999f || fboFailed) return null
        val targetW = (Gdx.graphics.width * scale).toInt().coerceAtLeast(320)
        val targetH = (Gdx.graphics.height * scale).toInt().coerceAtLeast(180)
        val existing = frameBuffer
        if (existing != null && existing.width == targetW && existing.height == targetH) {
            return existing
        }
        disposeFrameBuffer()
        return try {
            val fbo = FrameBuffer(Pixmap.Format.RGBA8888, targetW, targetH, true)
            frameBuffer = fbo
            fboRegion = TextureRegion(fbo.colorBufferTexture).apply { flip(false, true) }
            fbo
        } catch (t: Throwable) {
            fboFailed = true
            frameBuffer = null
            fboRegion = null
            null
        }
    }

    private fun renderWorld3D() {
        val fbo = ensureFrameBuffer()
        if (fbo == null) {
            Gdx.gl.glClearColor(0.55f, 0.72f, 0.88f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
            modelBatch.begin(camera)
            world3D.render(modelBatch, camera)
            modelBatch.end()
            return
        }
        fbo.begin()
        try {
            Gdx.gl.glClearColor(0.55f, 0.72f, 0.88f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
            modelBatch.begin(camera)
            world3D.render(modelBatch, camera)
            modelBatch.end()
        } finally {
            fbo.end()
        }
        val w = Gdx.graphics.width.toFloat()
        val h = Gdx.graphics.height.toFloat()
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        blitBatch.projectionMatrix.setToOrtho2D(0f, 0f, w, h)
        blitBatch.begin()
        fboRegion?.let { blitBatch.draw(it, 0f, 0f, w, h) }
        blitBatch.end()
    }

    private fun limitFrameRate(frameStartNanos: Long) {
        val limit = GameSettings.fpsLimit
        if (limit <= 0) return
        val targetNanos = 1_000_000_000L / limit
        val remaining = targetNanos - (System.nanoTime() - frameStartNanos)
        if (remaining <= 0L) return
        val sleepMs = remaining / 1_000_000L - 1L
        if (sleepMs > 0L) {
            try { Thread.sleep(sleepMs) } catch (e: InterruptedException) { return }
        }
        while (System.nanoTime() - frameStartNanos < targetNanos) {
            Thread.yield()
        }
    }

    private fun updateFpsCounter(delta: Float) {
        if (!GameSettings.showFps) return
        fpsFrames++
        fpsWindowSeconds += delta
        if (fpsWindowSeconds >= 0.5f) {
            val fps = fpsFrames / fpsWindowSeconds
            val ms = if (fps > 0f) 1000f / fps else 0f
            fpsLabel.setText("FPS ${fps.toInt()}  •  ${"%.1f".format(ms)} ms")
            fpsFrames = 0
            fpsWindowSeconds = 0f
        }
    }

    private fun rebuildUi() {
        settingsScrollPane?.let { settingsScrollY = it.scrollY }
        stage.clear()

        val titleStyle = Label.LabelStyle(titleFont, Color.WHITE)
        val accentStyle = Label.LabelStyle(titleFont, Color(1f, 0.62f, 0.18f, 1f))
        val subtitleStyle = Label.LabelStyle(subtitleFont, Color(0.85f, 0.89f, 0.94f, 1f))
        val smallStyle = Label.LabelStyle(smallFont, Color(0.78f, 0.83f, 0.90f, 1f))

        // Panel menu di kiri, kota terlihat di kanan & sekelilingnya
        val panel = Table().apply {
            background = panelDrawable
            pad(20f, 26f, 20f, 26f)
            left()
        }
        // Band header: chip BG + judul, aksen oranye->teal.
        val header = Table().apply {
            background = headerDrawable
            pad(6f, 10f, 6f, 12f)
        }
        val logo = logoDrawable?.let { Image(it) }
        if (logo != null) {
            header.add(logo).size(52f, 52f).padRight(12f)
        } else {
            val chip = Table().apply {
                background = chipOrange
                add(Label("BG", chipLabelStyle).apply { setAlignment(Align.center) })
            }
            header.add(chip).size(48f, 40f).padRight(12f)
        }
        header.add(Label("BENGKEL", titleStyle)).left().expandX()
        panel.add(header).width(332f).left().padBottom(4f).row()
        panel.add(Label("LIFE SIMULATOR", accentStyle)).left().padBottom(6f).row()
        panel.add(Table().apply { background = dividerDrawable })
            .width(332f).height(2f).left().padBottom(10f).row()
        if (confirmNewGame) {
            // GAME BARU menimpa save lama seketika (reset langsung
            // menyimpan), jadi wajib konfirmasi eksplisit dulu supaya
            // salah ketuk tidak menghapus progres pemain.
            val label = saveSystem.savedGameLabel() ?: "save lama"
            panel.add(
                Label("Mulai game baru akan\nMENGHAPUS save $label.\nProgres lama tidak bisa\ndikembalikan.", subtitleStyle)
            ).left().padBottom(20f).row()
            panel.add(
                menuButton("YA, HAPUS & MULAI BARU") {
                    pendingAction = {
                        game.setScreen(GameScreen(game, resetNewGame = true, lookSensitivity = lookSensitivity))
                    }
                }
            ).width(332f).height(58f).left().padBottom(12f).row()
            panel.add(
                menuButton("BATAL", primary = false) {
                    confirmNewGame = false
                    rebuildUi()
                }
            ).width(332f).height(54f).left().row()
        } else if (!showSettings) {
            panel.add(
                Label("Kelola bengkel warisan ayah,\nservis kendaraan warga kota,\ndan lunasi utang lama.", subtitleStyle)
            ).left().padBottom(20f).row()
            if (saveSystem.hasSavedGame()) {
                panel.add(
                    menuButton("LANJUTKAN") {
                        pendingAction = {
                            game.setScreen(GameScreen(game, resetNewGame = false, lookSensitivity = lookSensitivity))
                        }
                    }
                ).width(332f).height(58f).left().padBottom(12f).row()
            }
            panel.add(
                menuButton("GAME BARU") {
                    if (saveSystem.hasSavedGame()) {
                        confirmNewGame = true
                        rebuildUi()
                    } else {
                        pendingAction = {
                            game.setScreen(GameScreen(game, resetNewGame = true, lookSensitivity = lookSensitivity))
                        }
                    }
                }
            ).width(332f).height(58f).left().padBottom(12f).row()
            panel.add(
                menuButton("PENGATURAN", primary = false) {
                    showSettings = true
                    settingsScrollY = 0f
                    rebuildUi()
                }
            ).width(332f).height(54f).left().row()
            panel.add(
                Label("Warga, mobil & motor di latar ini\nbergerak langsung dari dalam game.", smallStyle)
            ).left().padTop(18f).row()
        } else {
            // Pengaturan ringkas menu utama: preset + FPS + resolusi,
            // sensitivitas & musik; detail lengkap ada di Pause dalam game.
            val settings = Table().apply { align(Align.topLeft) }
            val rowW = 332f
            fun settingBlock(title: String, value: String, controls: Table) {
                val head = Table()
                head.add(Label(title, subtitleStyle).apply { setEllipsis(true) })
                    .left().expandX()
                head.add(infoChip(value)).right()
                settings.add(head).width(rowW).left().padTop(8f).padBottom(6f).row()
                settings.add(controls).width(rowW).left().padBottom(4f).row()
                settings.add(Table().apply { background = dividerDrawable })
                    .width(rowW).height(2f).padTop(6f).row()
            }
            fun seg(options: List<Triple<String, Boolean, () -> Unit>>): Table {
                val row = Table()
                val gap = 7f
                val w = (rowW - gap * (options.size - 1)) / options.size
                options.forEachIndexed { i, (label, selected, action) ->
                    row.add(menuButton(label, primary = false, selected = selected, action = action))
                        .size(w, 48f).padRight(if (i < options.size - 1) gap else 0f)
                }
                return row
            }
            fun refresh() {
                applyQuality()
                rebuildUi()
            }
            settingBlock(
                "Preset grafis", GameSettings.qualityName,
                seg(listOf(
                    Triple("RENDAH", GameSettings.quality == 0) {
                        GameSettings.applyPreset(0); refresh()
                    },
                    Triple("SEDANG", GameSettings.quality == 1) {
                        GameSettings.applyPreset(1); refresh()
                    },
                    Triple("TINGGI", GameSettings.quality == 2) {
                        GameSettings.applyPreset(2); refresh()
                    }
                ))
            )
            settingBlock(
                "Tampilkan FPS", if (GameSettings.showFps) "Nyala" else "Mati",
                seg(listOf(
                    Triple("MATI", !GameSettings.showFps) {
                        GameSettings.showFps = false; refresh()
                    },
                    Triple("NYALA", GameSettings.showFps) {
                        GameSettings.showFps = true; refresh()
                    }
                ))
            )
            settingBlock(
                "Batas FPS",
                if (GameSettings.fpsLimit == 0) "Tanpa batas" else "${GameSettings.fpsLimit}",
                seg(listOf(
                    Triple("30", GameSettings.fpsLimit == 30) {
                        GameSettings.fpsLimit = 30; refresh()
                    },
                    Triple("60", GameSettings.fpsLimit == 60) {
                        GameSettings.fpsLimit = 60; refresh()
                    },
                    Triple("BEBAS", GameSettings.fpsLimit == 0) {
                        GameSettings.fpsLimit = 0; refresh()
                    }
                ))
            )
            val scalePct = (GameSettings.resolutionScale * 100f).toInt()
            settingBlock(
                "Skala resolusi", "$scalePct%",
                seg(listOf(60, 75, 90, 100).map { pct ->
                    Triple("$pct%", scalePct == pct) {
                        GameSettings.resolutionScale = pct / 100f; refresh()
                    }
                })
            )
            settingBlock(
                "Durasi hari", GameSettings.dayLengthPresetEnum.label,
                seg(listOf(
                    Triple("CEPAT", GameSettings.dayLengthPreset == 0) {
                        GameSettings.dayLengthPreset = 0; rebuildUi()
                    },
                    Triple("NORMAL", GameSettings.dayLengthPreset == 1) {
                        GameSettings.dayLengthPreset = 1; rebuildUi()
                    },
                    Triple("LAMBAT", GameSettings.dayLengthPreset == 2) {
                        GameSettings.dayLengthPreset = 2; rebuildUi()
                    },
                    Triple("SGT LMBT", GameSettings.dayLengthPreset == 3) {
                        GameSettings.dayLengthPreset = 3; rebuildUi()
                    }
                ))
            )
            val sensPct = ((lookSensitivity / 0.50f) * 100f).toInt()
            val sensRow = Table()
            sensRow.add(
                menuButton("- Turunkan", primary = false) {
                    lookSensitivity = (lookSensitivity - 0.05f).coerceIn(0.10f, 0.50f)
                    GameSettings.sensitivity = lookSensitivity
                    rebuildUi()
                }
            ).width(162f).height(48f).padRight(8f)
            sensRow.add(
                menuButton("+ Naikkan", primary = false) {
                    lookSensitivity = (lookSensitivity + 0.05f).coerceIn(0.10f, 0.50f)
                    GameSettings.sensitivity = lookSensitivity
                    rebuildUi()
                }
            ).width(162f).height(48f)
            settingBlock("Sensitivitas kamera", "$sensPct%", sensRow)
            val volPct = (GameSettings.musicVolume * 100f).toInt()
            val volRow = Table()
            volRow.add(
                menuButton("VOL -", primary = false) {
                    GameSettings.musicVolume = GameSettings.musicVolume - 0.1f
                    GameSettings.musicMuted = false
                    MusicManager.refreshVolume()
                    rebuildUi()
                }
            ).width(104f).height(48f).padRight(8f)
            volRow.add(
                menuButton("VOL +", primary = false) {
                    GameSettings.musicVolume = GameSettings.musicVolume + 0.1f
                    GameSettings.musicMuted = false
                    MusicManager.refreshVolume()
                    rebuildUi()
                }
            ).width(104f).height(48f).padRight(8f)
            volRow.add(
                menuButton(if (GameSettings.musicMuted) "NYALAKAN" else "MUTE", primary = false) {
                    GameSettings.musicMuted = !GameSettings.musicMuted
                    MusicManager.refreshVolume()
                    rebuildUi()
                }
            ).width(104f).height(48f)
            settingBlock(
                "Musik latar",
                if (GameSettings.musicMuted) "Mati" else "$volPct%", volRow
            )
            settings.add(
                Label(
                    "Detail grafis (jarak render, warga, detail NPC, " +
                        "pencahayaan) ada di Pause > Pengaturan dalam game.",
                    smallStyle
                ).apply { setWrap(true) }
            ).width(rowW).left().padTop(10f).row()

            val scroll = ScrollPane(settings, scrollStyle).apply {
                setScrollingDisabled(true, false)
                setFadeScrollBars(false)
                setScrollBarPositions(false, true)
            }
            settingsScrollPane = scroll
            panel.add(scroll).width(348f).height(392f).left().row()
            scroll.validate()
            scroll.scrollY = settingsScrollY
            scroll.updateVisualScroll()
            panel.add(
                menuButton("KEMBALI") {
                    showSettings = false
                    rebuildUi()
                }
            ).width(332f).height(52f).left().padTop(12f).row()
        }

        val root = Table().apply {
            setFillParent(true)
            left()
            val wrapped = Container(panel).apply {
                background = shadowDrawable
                pad(0f, 0f, 7f, 7f)
                fill()
            }
            add(wrapped).left().padLeft(44f).padTop(24f).padBottom(24f)
        }
        stage.addActor(root)
        // Chip FPS kanan atas bila diaktifkan.
        fpsPanel.clearChildren()
        fpsPanel.apply {
            touchable = Touchable.disabled
            setFillParent(true)
            align(Align.topRight)
            padTop(12f).padRight(16f)
            val chipTable = Table().apply {
                touchable = Touchable.disabled
                background = chipDark
                pad(4f, 14f, 4f, 14f)
                add(fpsLabel)
            }
            add(chipTable).top().right()
            isVisible = GameSettings.showFps
        }
        stage.addActor(fpsPanel)
    }

    override fun render(delta: Float) {
        val frameStartNanos = System.nanoTime()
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

        renderWorld3D()

        stage.act(clamped)
        stage.draw()
        updateFpsCounter(delta)
        limitFrameRate(frameStartNanos)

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
        disposeFrameBuffer()
        fboFailed = false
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
        compactFont.dispose()
        disposeFrameBuffer()
        blitBatch.dispose()
        themeTextures.forEach { it.dispose() }
        modelBatch.dispose()
        world3D.dispose()
        physicsWorld.dispose()
    }
}
