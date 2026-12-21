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
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.InputListener
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.ui.TextField
import com.badlogic.gdx.scenes.scene2d.ui.Touchpad
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.graphics.g2d.NinePatch
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.bengkel.life.BengkelGame
import com.bengkel.life.interaction.WorldInteractionSystem
import com.bengkel.life.inventory.ShopItem
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.player.FirstPersonController
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestCategory
import com.bengkel.life.story.NpcId
import com.bengkel.life.audio.MusicManager
import com.bengkel.life.ui.GameFont
import com.bengkel.life.ui.GameSettings
import com.bengkel.life.ui.HudLayout
import com.bengkel.life.ui.ToastState
import com.bengkel.life.ui.fmtRp
import com.bengkel.life.world.CityLocation
import com.bengkel.life.world.InteractableKind
import com.bengkel.life.world.WorkshopWorld3D
import com.bengkel.life.workshop.ServiceTaskStatus
import com.bengkel.life.workshop.BANK_STEP
import com.bengkel.life.workshop.DEBT_STEP
import com.bengkel.life.workshop.PROMO_COST
import com.bengkel.life.workshop.SUPPLIER_BIG_COST
import com.bengkel.life.workshop.SUPPLIER_SMALL_COST
import com.bengkel.life.workshop.WorkshopServiceSystem
import com.bengkel.life.economy.EconomySystem
import kotlin.math.roundToInt

class GameScreen(
    private val game: BengkelGame,
    resetNewGame: Boolean = false,
    private var lookSensitivity: Float = 0.22f
) : ScreenAdapter() {

    private enum class ManagementTab { FINANCE, UPGRADES, EMPLOYEES, STORY_QUEST, WORLD_MAP }
    private enum class PhoneApp { BERITA, MEDSOS, REKRUT, TELEPON, BANK, PETA, ATUR }

    private val physicsWorld = BulletPhysicsWorld()
    private val world3D = WorkshopWorld3D(physicsWorld)
    private val modelBatch = ModelBatch()
    private val serviceSystem = WorkshopServiceSystem()

    private val camera = PerspectiveCamera(67f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()).apply {
        near = 0.25f
        far = 150f
    }

    private val playerController = FirstPersonController(
        camera = camera,
        physicsWorld = physicsWorld,
        startPosition = Vector3(0f, FirstPersonController.eyeHeight, 7.5f),
        lookSensitivity = lookSensitivity
    )

    private val interactionSystem = WorldInteractionSystem(
        camera = camera,
        physicsWorld = physicsWorld,
        world3D = world3D,
        serviceSystem = serviceSystem
    )

    private val hudStage = Stage(ExtendViewport(1280f, 720f))

    // Font tajam hasil generate (assets/fonts), bukan font bawaan LibGDX
    // Hierarki tipografi v6 (viewport UI 1280x720, diperkecil agar tidak
    // mendominasi layar): judul 28 > isi 22 > tombol 20 > kecil 18 >
    // label ringkas HUD 16 > objective 15.
    private val hudFont: BitmapFont = GameFont.create(22f)
    private val smallFont: BitmapFont = GameFont.create(18f)
    private val titleFont: BitmapFont = GameFont.create(28f)
    private val btnFont: BitmapFont = GameFont.create(20f)

    private val textures = mutableListOf<Texture>()
    private fun solid(color: Color): Texture {
        val pixmap = Pixmap(4, 4, Pixmap.Format.RGBA8888).apply { setColor(color); fill() }
        return Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
    }
    private fun circle(size: Int, color: Color): Texture {
        val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
            setColor(Color.CLEAR); fill()
            setColor(color)
            fillCircle(size / 2, size / 2, size / 2 - 2)
        }
        return Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
    }

    /** Tekstur persegi membulat untuk UI textdraw (frame HP, ikon, kartu). */
    private fun rounded(color: Color, radius: Int = 18): Texture {
        val size = 96
        val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
            setColor(Color.CLEAR); fill()
            setColor(color)
            fillRectangle(radius, 0, size - radius * 2, size)
            fillRectangle(0, radius, size, size - radius * 2)
            fillCircle(radius, radius, radius)
            fillCircle(size - radius, radius, radius)
            fillCircle(radius, size - radius, radius)
            fillCircle(size - radius, size - radius, radius)
        }
        return Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
    }

    /** Wallpaper HP gradasi vertikal. */
    private fun gradient(top: Color, bottom: Color): Texture {
        val h = 256
        val pixmap = Pixmap(4, h, Pixmap.Format.RGBA8888)
        for (y in 0 until h) {
            val t = y.toFloat() / h
            pixmap.setColor(
                top.r + (bottom.r - top.r) * t,
                top.g + (bottom.g - top.g) * t,
                top.b + (bottom.b - top.b) * t, 1f
            )
            pixmap.fillRectangle(0, y, 4, 1)
        }
        return Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
    }

    /** Drawable membulat nine-patch: sudut tidak tertarik saat diperbesar. */
    private fun roundedDrawable(color: Color, radius: Int = 18): NinePatchDrawable {
        val size = radius * 2 + 8
        val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
            setColor(Color.CLEAR); fill()
            setColor(color)
            fillRectangle(radius, 0, size - radius * 2, size)
            fillRectangle(0, radius, size, size - radius * 2)
            fillCircle(radius, radius, radius)
            fillCircle(size - radius, radius, radius)
            fillCircle(radius, size - radius, radius)
            fillCircle(size - radius, size - radius, radius)
        }
        val tex = Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
        return NinePatchDrawable(NinePatch(tex, radius, radius, radius, radius))
    }

    private val panelTex = solid(Color(0.05f, 0.07f, 0.10f, 0.78f))
    private val modalTex = solid(Color(0.08f, 0.11f, 0.16f, 0.97f))
    private val phoneTex = solid(Color(0.10f, 0.12f, 0.18f, 0.99f))
    private val slotTex = solid(Color(0.16f, 0.20f, 0.27f, 0.95f))
    private val slotSelTex = solid(Color(0.85f, 0.50f, 0.10f, 0.98f))

    /** Label tombol selalu wrap & di tengah: teks panjang tidak keluar tombol. */
    private fun TextButton.wrapLabel(): TextButton = apply {
        label.setWrap(true)
        label.setAlignment(Align.center)
    }

    private fun btnStyle(tex: Texture, font: BitmapFont = btnFont) =
        TextButton.TextButtonStyle(
            TextureRegionDrawable(TextureRegion(tex)),
            TextureRegionDrawable(TextureRegion(tex)), null, font
        ).apply { fontColor = Color.WHITE }

    private val styleBlue = btnStyle(solid(Color(0.16f, 0.42f, 0.70f, 0.95f)))
    private val styleDark = btnStyle(solid(Color(0.20f, 0.24f, 0.32f, 0.95f)))
    private val styleGreen = btnStyle(solid(Color(0.13f, 0.55f, 0.28f, 0.97f)))
    private val styleRed = btnStyle(solid(Color(0.68f, 0.20f, 0.16f, 0.97f)))
    private val styleOrange = btnStyle(solid(Color(0.88f, 0.48f, 0.10f, 0.97f)))
    private val styleOrangeSmall = btnStyle(solid(Color(0.88f, 0.48f, 0.10f, 0.97f)), smallFont)
    private val stylePhoneSmall = btnStyle(solid(Color(0.16f, 0.42f, 0.70f, 0.95f)), smallFont)
    private val styleSlot = btnStyle(slotTex, smallFont)
    private val styleSlotSel = btnStyle(slotSelTex, smallFont)

    private val labelStyle = Label.LabelStyle(hudFont, Color.WHITE)
    private val smallStyle = Label.LabelStyle(smallFont, Color(0.88f, 0.92f, 0.97f, 1f))
    private val titleStyle = Label.LabelStyle(titleFont, Color(1f, 0.86f, 0.35f, 1f))
    private val promptStyle = Label.LabelStyle(hudFont, Color(1f, 0.86f, 0.35f, 1f))
    private val greenStyle = Label.LabelStyle(hudFont, Color(0.45f, 0.95f, 0.55f, 1f))
    private val redStyle = Label.LabelStyle(hudFont, Color(1f, 0.55f, 0.45f, 1f))

    private val touchpad: Touchpad
    private val interactButton: TextButton
    private val sprintButton: TextButton
    private val openCloseButton: TextButton

    private val clockLabel: Label
    private val moneyLabel: Label
    private val levelLabel: Label
    private val statusLabel: Label
    private val jobLabel: Label
    private val targetPromptLabel: Label
    private val logLabel: Label
    private val objectiveLabels: List<Label>
    private val objectiveTitleLabel: Label
    private val infoPanel = Table()
    private var objectiveMinimized: Boolean = GameSettings.objectiveMinimized
    private val toastState = ToastState()
    private val toastPanel = Table()
    private val objectiveFont: BitmapFont = GameFont.create(15f)
    private val compactFont: BitmapFont = GameFont.create(15f)
    private val dialogueOverlay: Table
    private val dialogueSpeakerLabel: Label
    private val dialogueTextLabel: Label
    private val dialogueButton: TextButton

    private val nameOverlay: Table
    private val nameField: TextField
    private val nameErrorLabel: Label
    private var isNameOpen = false
    private val pauseContentTable = Table()
    private var pauseShowSettings = false
    private var phoneShowHome = true
    private val phoneClockLabel: Label
    private val managementOverlay: Table
    private val managementContentTable = Table().apply { align(Align.topLeft) }
    private var managementTabBar: Table? = null
    private val pauseOverlay: Table
    private val phoneOverlay: Table
    private val phoneContentTable = Table().apply { align(Align.topLeft) }
    private val phoneStatusLabel: Label
    private val phoneTitleLabel: Label
    private val inventoryOverlay: Table
    private val inventoryContentTable = Table()
    private val inventoryTitleLabel = Label("", titleStyle).apply { setEllipsis(true) }
    private val shopOverlay: Table
    private val shopContentTable = Table()

    private var currentTab: ManagementTab = ManagementTab.STORY_QUEST
    private var currentPhoneApp: PhoneApp = PhoneApp.BERITA
    private var isManagementOpen = false
    private var isPhoneOpen = false
    private var isInventoryOpen = false
    private var isShopOpen = false
    private var isPaused = false
    private var isDialogueOpen = false
    private var selectedSlot: Int = -1
    private var currentLocation: CityLocation = CityLocation.BENGKEL_UTAMA
    private var hudRefreshTimer = 0f

    private val anyOverlayOpen: Boolean
        get() = isManagementOpen || isPhoneOpen || isInventoryOpen || isShopOpen || isPaused || isDialogueOpen || isNameOpen

    init {
        lookSensitivity = GameSettings.sensitivity
        playerController.lookSensitivity = lookSensitivity
        applyQuality()
        MusicManager.start()
        if (resetNewGame) serviceSystem.resetNewGame()
        world3D.setWorkshopOpenVisual(serviceSystem.isWorkshopOpen)

        val touchpadStyle = Touchpad.TouchpadStyle(
            TextureRegionDrawable(TextureRegion(circle(200, Color(1f, 1f, 1f, 0.20f)))),
            TextureRegionDrawable(TextureRegion(circle(80, Color(0.95f, 0.55f, 0.15f, 0.90f))))
        )
        touchpad = Touchpad(12f, touchpadStyle)

        clockLabel = Label("", promptStyle).apply { setWrap(true) }
        moneyLabel = Label("", smallStyle).apply { setWrap(true) }
        levelLabel = Label("", smallStyle).apply { setWrap(true) }
        statusLabel = Label("", greenStyle).apply { setWrap(true) }
        jobLabel = Label("", smallStyle).apply { setWrap(true) }
        targetPromptLabel = Label("+", promptStyle).apply { setAlignment(Align.center) }
        // Toast mulai kosong/tersembunyi: tidak ada pesan simpan saat masuk game.
        logLabel = Label("", Label.LabelStyle(smallFont, Color(1f, 0.86f, 0.35f, 1f))).apply { setWrap(true) }
        phoneStatusLabel = Label("", smallStyle).apply { setWrap(true) }
        phoneTitleLabel = Label("HP", Label.LabelStyle(hudFont, Color(1f, 0.86f, 0.35f, 1f)))
        phoneClockLabel = Label("", smallStyle)
        objectiveLabels = List(6) { Label("", Label.LabelStyle(objectiveFont, Color(0.88f, 0.92f, 0.97f, 1f))).apply { setWrap(true) } }
        objectiveTitleLabel = Label("— TUJUAN —", Label.LabelStyle(compactFont, Color(1f, 0.86f, 0.35f, 1f)))
        dialogueSpeakerLabel = Label("", titleStyle)
        dialogueTextLabel = Label("", labelStyle).apply { setWrap(true) }
        val nameFieldStyle = TextField.TextFieldStyle().apply {
            font = hudFont
            fontColor = Color.WHITE
            background = roundedDrawable(Color(0.13f, 0.17f, 0.24f, 1f), 14)
            cursor = TextureRegionDrawable(TextureRegion(solid(Color.WHITE)))
            selection = TextureRegionDrawable(TextureRegion(solid(Color(0.88f, 0.48f, 0.10f, 0.7f))))
        }
        nameField = TextField("", nameFieldStyle).apply {
            messageText = "Ketik nama karaktermu..."
            maxLength = 16
            setTextFieldListener { _, key ->
                if (key == '\n' || key == '\r') confirmPlayerName()
            }
        }
        nameErrorLabel = Label("", Label.LabelStyle(smallFont, Color(1f, 0.55f, 0.45f, 1f)))
        dialogueButton = TextButton("LANJUT  >", styleOrange).wrapLabel().apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) = advanceDialogue()
            })
        }

        fun hudButton(text: String, style: TextButton.TextButtonStyle, action: () -> Unit) =
            TextButton(text, style).wrapLabel().apply {
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) = action()
                })
            }

        val phoneButton = hudButton("HP", styleOrange) { if (!isPaused) togglePhone() }
        val tasButton = hudButton("TAS", styleBlue) { if (!isPaused) toggleInventory() }
        val manageButton = hudButton("KELOLA", styleBlue) { if (!isPaused) toggleManagementPanel() }
        val pauseButton = hudButton("PAUSE", styleDark) { togglePause(true) }
        openCloseButton = hudButton("BUKA BENGKEL", styleGreen) { toggleWorkshopOpen() }

        interactButton = TextButton(
            "AKSI",
            btnStyle(circle(120, Color(0.16f, 0.68f, 0.34f, 0.92f)))
        ).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    if (!anyOverlayOpen) triggerInteraction()
                }
            })
        }
        // Tombol LARI: tahan untuk lari, lepas untuk jalan biasa
        sprintButton = TextButton(
            "LARI",
            btnStyle(circle(100, Color(0.90f, 0.50f, 0.12f, 0.92f)), smallFont)
        ).apply {
            addListener(object : InputListener() {
                override fun touchDown(event: InputEvent?, x: Float, y: Float, pointer: Int, button: Int): Boolean {
                    playerController.sprintHeld = true
                    return true
                }
                override fun touchUp(event: InputEvent?, x: Float, y: Float, pointer: Int, button: Int) {
                    playerController.sprintHeld = false
                }
            })
        }

        // ---- Panel info + objective: SATU kolom teks vertikal ke bawah ----
        // Semua baris tersusun menurun dalam satu panel sempit di kiri atas,
        // tidak memanjang ke samping dan tidak menutupi joystick/tombol.
        // Panel ringkas kiri atas: sempit, font kecil terbaca, tidak mendominasi layar
        clockLabel.style = Label.LabelStyle(compactFont, Color(1f, 0.86f, 0.35f, 1f))
        moneyLabel.style = Label.LabelStyle(compactFont, Color(0.88f, 0.92f, 0.97f, 1f))
        levelLabel.style = Label.LabelStyle(compactFont, Color(0.88f, 0.92f, 0.97f, 1f))
        statusLabel.style = Label.LabelStyle(compactFont, Color(0.45f, 0.95f, 0.55f, 1f))
        rebuildInfoPanel()

        val topRight = Table().apply {
            add(phoneButton).size(78f, 46f).padRight(7f)
            add(tasButton).size(78f, 46f).padRight(7f)
            add(manageButton).size(112f, 46f).row()
            add(openCloseButton).colspan(3).fillX().height(48f).padTop(7f).row()
            add(pauseButton).colspan(3).fillX().height(42f).padTop(7f).row()
        }

        val rootTable = Table().apply {
            setFillParent(true)
            pad(16f)
        }
        rootTable.add(infoPanel).left().top().expandX()
        rootTable.add(topRight).right().top().row()
        targetPromptLabel.setWrap(true)
        rootTable.add(targetPromptLabel).width(560f).center().colspan(2).expand().row()

        // Analog dinaikkan & digeser dari sudut kiri bawah (margin total
        // 72px kiri/bawah) agar tidak mepet tepi; tombol kanan seimbang.
        val rightControls = Table().apply {
            add(sprintButton).size(80f, 80f).right().padBottom(12f).padRight(34f).row()
            add(interactButton).size(98f, 98f).right()
        }
        val bottomBar = Table()
        bottomBar.add(touchpad).size(HudLayout.JOYSTICK_SIZE, HudLayout.JOYSTICK_SIZE).left().bottom()
            .padLeft(HudLayout.JOYSTICK_PAD_LEFT).padBottom(HudLayout.JOYSTICK_PAD_BOTTOM).expandX()
        bottomBar.add(rightControls).right().bottom()
            .padRight(HudLayout.ACTION_PAD_RIGHT).padBottom(HudLayout.ACTION_PAD_BOTTOM)
        rootTable.add(bottomBar).fillX().colspan(2).bottom()
        hudStage.addActor(rootTable)

        managementOverlay = buildManagementOverlay().apply { isVisible = false }
        hudStage.addActor(managementOverlay)
        phoneOverlay = buildPhoneOverlay().apply { isVisible = false }
        hudStage.addActor(phoneOverlay)
        inventoryOverlay = buildInventoryOverlay().apply { isVisible = false }
        hudStage.addActor(inventoryOverlay)
        shopOverlay = buildShopOverlay().apply { isVisible = false }
        hudStage.addActor(shopOverlay)
        pauseOverlay = buildPauseOverlay().apply { isVisible = false }
        hudStage.addActor(pauseOverlay)
        dialogueOverlay = buildDialogueOverlay().apply { isVisible = false }
        hudStage.addActor(dialogueOverlay)
        nameOverlay = buildNameOverlay().apply { isVisible = false }
        hudStage.addActor(nameOverlay)
        // Toast di lapisan paling atas: feedback Simpan terlihat juga dari
        // Pause, lalu hilang sendiri (3 detik untuk simpan manual).
        toastPanel.apply {
            // Murni visual: jangan blokir joystick/tombol di bawahnya.
            touchable = Touchable.disabled
            setFillParent(true)
            align(Align.bottomLeft)
            padLeft(72f).padBottom(238f)
            isVisible = false
            val card = Table().apply {
                touchable = Touchable.disabled
                background = roundedDrawable(Color(0.05f, 0.07f, 0.10f, 0.85f), 14)
                pad(7f, 13f, 7f, 13f)
                add(logLabel).width(420f).left()
            }
            add(card).left().bottom()
        }
        hudStage.addActor(toastPanel)
        // Awal permainan: isi nama karakter dulu, lalu berbincang dengan Paman
        if (!serviceSystem.nameChosen) showNameEntry()
        else if (!serviceSystem.introDone) showDialogue()

        refreshHudText()

        val lookProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (anyOverlayOpen) return false
                val stageCoords = hudStage.screenToStageCoordinates(Vector2(screenX.toFloat(), screenY.toFloat()))
                var hit: Actor? = hudStage.hit(stageCoords.x, stageCoords.y, true)
                var uiConsumed = false
                while (hit != null) {
                    if (hit is TextButton || hit is Touchpad) { uiConsumed = true; break }
                    hit = hit.parent
                }
                playerController.handleTouchLook(screenX, screenY, pointer, true, false, uiConsumed)
                return false
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (anyOverlayOpen) {
                    playerController.releaseTouchLook(pointer)
                    return false
                }
                playerController.handleTouchLook(screenX, screenY, pointer, false, true, false)
                return false
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                playerController.releaseTouchLook(pointer)
                return false
            }

            override fun keyDown(keycode: Int): Boolean {
                when {
                    keycode == Input.Keys.ESCAPE || keycode == Input.Keys.BACK -> {
                        when {
                            isNameOpen -> { /* nama wajib diisi dulu */ }
                            isDialogueOpen -> advanceDialogue()
                            isPhoneOpen -> togglePhone(false)
                            isInventoryOpen -> toggleInventory(false)
                            isShopOpen -> toggleShop(false)
                            isManagementOpen -> toggleManagementPanel(false)
                            else -> togglePause(!isPaused)
                        }
                        return true
                    }
                    !isPaused && keycode == Input.Keys.H -> { togglePhone(); return true }
                    !isPaused && (keycode == Input.Keys.I || keycode == Input.Keys.B) -> { toggleInventory(); return true }
                    !isPaused && (keycode == Input.Keys.TAB || keycode == Input.Keys.M) -> { toggleManagementPanel(); return true }
                    !anyOverlayOpen && keycode == Input.Keys.F -> { toggleWorkshopOpen(); return true }
                    isDialogueOpen && (keycode == Input.Keys.E || keycode == Input.Keys.SPACE ||
                        keycode == Input.Keys.ENTER) -> {
                        advanceDialogue(); return true
                    }
                    !anyOverlayOpen && (keycode == Input.Keys.E || keycode == Input.Keys.SPACE) -> {
                        triggerInteraction(); return true
                    }
                }
                return false
            }
        }
        Gdx.input.inputProcessor = InputMultiplexer(hudStage, lookProcessor)
    }

    // ------------------------------------------------------------------
    // Aksi utama HUD
    // ------------------------------------------------------------------

    /** Tampilkan toast sementara; hilang otomatis setelah [seconds]. */
    private fun showToast(message: String, seconds: Float = ToastState.INFO_TOAST_SECONDS) {
        if (message.isBlank()) return
        // Di dalam overlay (HP/toko/tas/kelola) feedback sudah tampil di
        // panelnya sendiri; toast HUD tidak ikut menutupi. Pengecualian:
        // toast Simpan manual dari Pause.
        if (anyOverlayOpen && seconds != ToastState.SAVE_TOAST_SECONDS) return
        toastState.show(message, seconds)
        logLabel.setText(message)
        toastPanel.isVisible = true
    }

    /**
     * Panel info/objective kiri atas. Tombol —/+ di kanan atas panel
     * meminimize panel jadi bilah ringkas (jam + status bengkel) atau
     * membuka penuh lagi; keadaan diingat antar sesi.
     */
    private fun rebuildInfoPanel() {
        infoPanel.clearChildren()
        infoPanel.background = roundedDrawable(Color(0.05f, 0.07f, 0.10f, 0.72f), 14)
        infoPanel.pad(7f, 11f, 7f, 11f)
        val toggle = TextButton(if (objectiveMinimized) "+" else "—", styleDark).apply {
            label.setAlignment(Align.center)
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    objectiveMinimized = !objectiveMinimized
                    GameSettings.objectiveMinimized = objectiveMinimized
                    rebuildInfoPanel()
                    refreshHudText()
                }
            })
        }
        val header = Table()
        header.add(clockLabel).width(if (objectiveMinimized) 196f else 202f).left().expandX()
        header.add(toggle).size(38f, 32f).right()
        infoPanel.add(header).width(242f).left().row()
        infoPanel.add(statusLabel).width(242f).left().padTop(2f).row()
        if (!objectiveMinimized) {
            infoPanel.add(moneyLabel).width(242f).left().padTop(1f).row()
            infoPanel.add(levelLabel).width(242f).left().padTop(1f).row()
            infoPanel.add(objectiveTitleLabel).width(242f).left().padTop(3f).row()
            for (label in objectiveLabels) {
                infoPanel.add(label).width(242f).left().padTop(1f).row()
            }
        }
        infoPanel.invalidateHierarchy()
    }

    private fun applyQuality() {
        camera.far = GameSettings.cameraFar
        camera.update()
        val d = GameSettings.cullDistance
        world3D.maxRenderDistanceSq = d * d
    }

    private fun buildNameOverlay(): Table {
        val card = Table().apply {
            background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.98f), 22)
            pad(24f)
        }
        card.add(Label("SIAPA NAMAMU?", titleStyle)).left().padBottom(8f).row()
        card.add(
            Label(
                "Kamu baru pulang ke Kota Bengkel untuk melanjutkan bengkel ayahmu.\n" +
                    "Tulis nama karaktermu (maks. 16 karakter):",
                smallStyle
            ).apply { setWrap(true) }
        ).width(448f).left().padBottom(16f).row()
        card.add(nameField).width(448f).height(56f).left().padBottom(8f).row()
        card.add(nameErrorLabel).width(448f).left().padBottom(12f).row()
        card.add(actionButton("MULAI BERMAIN", styleOrange) { confirmPlayerName() })
            .width(448f).height(54f).left().row()
        // Kartu di bagian atas layar: keyboard Android menutupi separuh
        // bawah, jadi kartu tengah akan tertutup saat mengetik nama.
        return Table().apply {
            setFillParent(true)
            background = TextureRegionDrawable(TextureRegion(solid(Color(0f, 0f, 0f, 0.45f))))
            padTop(28f)
            align(Align.top)
            add(card).top()
        }
    }

    private fun showNameEntry() {
        closeAllOverlays()
        isNameOpen = true
        nameOverlay.isVisible = true
        nameErrorLabel.setText("")
        hudStage.keyboardFocus = nameField
        // Fokus programatik tidak otomatis membuka keyboard Android.
        Gdx.input.setOnscreenKeyboardVisible(true)
    }

    private fun confirmPlayerName() {
        if (!isNameOpen) return
        if (serviceSystem.setPlayerName(nameField.text)) {
            isNameOpen = false
            nameOverlay.isVisible = false
            hudStage.keyboardFocus = null
            Gdx.input.setOnscreenKeyboardVisible(false)
            serviceSystem.saveCurrentProgress()
            refreshHudText()
            if (!serviceSystem.introDone) showDialogue()
            showToast(serviceSystem.lastStatusMessage)
        } else {
            nameErrorLabel.setText("Nama tidak boleh kosong (1-16 huruf/angka/spasi).")
        }
    }

    private fun toggleWorkshopOpen() {
        serviceSystem.setWorkshopOpen(!serviceSystem.isWorkshopOpen)
        world3D.setWorkshopOpenVisual(serviceSystem.isWorkshopOpen)
        showToast(serviceSystem.lastStatusMessage)
        serviceSystem.saveCurrentProgress()
        refreshHudText()
    }

    private fun triggerInteraction() {
        val focused = interactionSystem.focusedTarget
        if (focused?.kind == InteractableKind.PAMAN && !serviceSystem.introDone) {
            showDialogue()
            return
        }
        if (focused?.kind == InteractableKind.SHOP_CASHIER) {
            toggleShop(true)
            return
        }
        showToast(interactionSystem.interactWithFocused())
        refreshHudText()
    }

    private fun closeAllOverlays() {
        isManagementOpen = false; managementOverlay.isVisible = false
        isPhoneOpen = false; phoneOverlay.isVisible = false
        isInventoryOpen = false; inventoryOverlay.isVisible = false
        isShopOpen = false; shopOverlay.isVisible = false
        isDialogueOpen = false; dialogueOverlay.isVisible = false
        if (isPaused) {
            isPaused = false; pauseOverlay.isVisible = false
            MusicManager.setDucked(false)
        }
        playerController.sprintHeld = false
    }

    private fun togglePause(pause: Boolean) {
        if (pause) closeAllOverlays()
        isPaused = pause
        pauseOverlay.isVisible = isPaused
        MusicManager.setDucked(isPaused)
        if (isPaused) {
            pauseShowSettings = false
            rebuildPauseContent()
        }
    }

    private fun toggleManagementPanel(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isManagementOpen
        closeAllOverlays()
        isManagementOpen = open
        managementOverlay.isVisible = open
        if (open) rebuildManagementContent()
    }

    private fun togglePhone(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isPhoneOpen
        closeAllOverlays()
        isPhoneOpen = open
        phoneOverlay.isVisible = open
        if (open) {
            phoneShowHome = true
            phoneStatusLabel.setText("")
            rebuildPhoneContent()
        }
    }

    private fun toggleInventory(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isInventoryOpen
        closeAllOverlays()
        isInventoryOpen = open
        inventoryOverlay.isVisible = open
        if (open) rebuildInventoryContent()
    }

    private fun toggleShop(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isShopOpen
        closeAllOverlays()
        isShopOpen = open
        shopOverlay.isVisible = open
        if (open) rebuildShopContent()
    }

    // ------------------------------------------------------------------
    // Overlay: dialog pembuka dengan Paman Darma
    // ------------------------------------------------------------------

    private fun buildDialogueOverlay(): Table {
        val card = overlayCard(740f)
        card.add(dialogueSpeakerLabel).left().padBottom(10f).row()
        card.add(dialogueTextLabel).width(680f).left().padBottom(16f).row()
        val bottom = Table()
        bottom.add(Label("Ketuk LANJUT untuk melanjutkan obrolan", smallStyle).apply { setWrap(true) }).width(448f).left().expandX()
        bottom.add(dialogueButton).size(204f, 52f).right()
        card.add(bottom).fillX().row()
        val container = Table().apply {
            setFillParent(true)
            padBottom(30f)
            background = TextureRegionDrawable(TextureRegion(solid(Color(0f, 0f, 0f, 0.35f))))
            add(card).bottom()
        }
        return container
    }

    private fun showDialogue() {
        closeAllOverlays()
        isDialogueOpen = true
        dialogueOverlay.isVisible = true
        refreshDialogue()
    }

    private fun refreshDialogue() {
        val (speaker, text) = serviceSystem.introLines[serviceSystem.introIndex]
        dialogueSpeakerLabel.setText(speaker)
        dialogueTextLabel.setText(text)
        val last = serviceSystem.introIndex >= serviceSystem.introLines.lastIndex
        dialogueButton.setText(if (last) "SIAP, PAMAN!" else "LANJUT  >")
    }

    private fun advanceDialogue() {
        val finished = serviceSystem.advanceIntro()
        if (finished) {
            isDialogueOpen = false
            dialogueOverlay.isVisible = false
            showToast(serviceSystem.lastStatusMessage)
            serviceSystem.saveCurrentProgress()
            refreshHudText()
        } else {
            refreshDialogue()
        }
    }

    // Untuk harness screenshot preview
    fun openDialoguePreview() = showDialogue()
    fun finishIntroPreview() {
        while (!serviceSystem.introDone) serviceSystem.advanceIntro()
        isDialogueOpen = false
        dialogueOverlay.isVisible = false
        refreshHudText()
    }
    fun openBankPreview() {
        currentPhoneApp = PhoneApp.BANK
        togglePhone(true)
    }
    fun openPhonePreview() = togglePhone(true)
    fun openPhoneAppPreview(appName: String) {
        currentPhoneApp = PhoneApp.valueOf(appName)
        togglePhone(true)
        phoneShowHome = false
        rebuildPhoneContent()
    }
    fun openPausePreview(settings: Boolean = false) {
        togglePause(true)
        pauseShowSettings = settings
        rebuildPauseContent()
    }
    fun closePausePreview() = togglePause(false)
    fun openNamePreview() = showNameEntry()
    fun confirmNamePreview(name: String) {
        nameField.text = name
        confirmPlayerName()
    }
    fun openShopPreview() = toggleShop(true)
    /** Preview v7: objective diminimize / dibuka + toast simpan manual. */
    fun hudPreview(minimized: Boolean, saveToast: Boolean) {
        closeAllOverlays()
        objectiveMinimized = minimized
        rebuildInfoPanel()
        if (saveToast) {
            serviceSystem.saveCurrentProgress(notify = true)
            showToast(serviceSystem.lastStatusMessage, ToastState.SAVE_TOAST_SECONDS)
        }
        refreshHudText()
    }
    fun openInventoryPreview() = toggleInventory(true)
    fun openManagementPreview(tabName: String) {
        currentTab = ManagementTab.valueOf(tabName)
        toggleManagementPanel(true)
    }
    /** Uji layout: nama terpanjang + kas sangat besar (preview saja). */
    fun stressUiPreview() {
        serviceSystem.economy.recordServiceIncome(123_456_789)
        refreshHudText()
    }

    // ------------------------------------------------------------------
    // Overlay: pause
    // ------------------------------------------------------------------

    private fun overlayCard(width: Float, bg: Texture = modalTex): Table = Table().apply {
        background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.98f), 20)
        pad(20f)
        setSize(width, 0f)
    }

    private fun dimContainer(card: Table): Table = Table().apply {
        setFillParent(true)
        background = TextureRegionDrawable(TextureRegion(solid(Color(0f, 0f, 0f, 0.45f))))
        add(card)
    }

    private fun actionButton(
        text: String, style: TextButton.TextButtonStyle = styleBlue, action: () -> Unit
    ) = TextButton(text, style).wrapLabel().apply {
        addListener(object : ChangeListener() {
            override fun changed(event: ChangeEvent?, actor: Actor?) = action()
        })
    }

    private fun buildPauseOverlay(): Table {
        val card = Table().apply {
            background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.98f), 22)
            pad(22f)
        }
        card.add(pauseContentTable).width(344f)
        return dimContainer(card)
    }

    /** Dialog pause: Lanjut, Pengaturan, Simpan, Menu Utama (tanpa tombol SIMPAN terpisah di HUD). */
    private fun rebuildPauseContent() {
        pauseContentTable.clearChildren()
        if (!pauseShowSettings) {
            pauseContentTable.add(Label("GAME DIJEDA", titleStyle)).padBottom(18f).row()
            pauseContentTable.add(actionButton("LANJUTKAN MAIN") { togglePause(false) })
                .width(324f).height(50f).padBottom(10f).row()
            pauseContentTable.add(actionButton("PENGATURAN / SETTINGS", styleBlue) {
                pauseShowSettings = true
                rebuildPauseContent()
            }).width(324f).height(50f).padBottom(10f).row()
            pauseContentTable.add(actionButton("SIMPAN", styleGreen) {
                // Satu-satunya pemicu toast simpan: klik manual pemain.
                serviceSystem.saveCurrentProgress(notify = true)
                showToast(serviceSystem.lastStatusMessage, ToastState.SAVE_TOAST_SECONDS)
                rebuildPauseContent()
            }).width(324f).height(50f).padBottom(10f).row()
            pauseContentTable.add(
                Label(serviceSystem.lastStatusMessage, smallStyle).apply { setWrap(true) }
            ).width(324f).padBottom(10f).row()
            pauseContentTable.add(actionButton("MENU UTAMA", styleDark) {
                serviceSystem.saveCurrentProgress()
                MusicManager.setDucked(false)
                game.setScreen(MainMenuScreen(game, lookSensitivity))
            }).width(324f).height(50f).row()
        } else {
            pauseContentTable.add(Label("PENGATURAN", titleStyle)).padBottom(14f).row()
            // Sensitivitas kamera
            val sensPct = ((lookSensitivity / 0.50f) * 100f).toInt()
            pauseContentTable.add(Label("Sensitivitas kamera: $sensPct%", labelStyle)).left().padBottom(6f).row()
            val sensRow = Table()
            sensRow.add(actionButton("- KURANGI", styleDark) {
                lookSensitivity = (lookSensitivity - 0.04f).coerceIn(0.10f, 0.50f)
                playerController.lookSensitivity = lookSensitivity
                GameSettings.sensitivity = lookSensitivity
                rebuildPauseContent()
            }).size(157f, 48f).padRight(10f)
            sensRow.add(actionButton("+ TAMBAH", styleDark) {
                lookSensitivity = (lookSensitivity + 0.04f).coerceIn(0.10f, 0.50f)
                playerController.lookSensitivity = lookSensitivity
                GameSettings.sensitivity = lookSensitivity
                rebuildPauseContent()
            }).size(157f, 48f)
            pauseContentTable.add(sensRow).left().padBottom(14f).row()
            // Musik: volume + mute (langsung terdengar, tersimpan)
            val volPct = (GameSettings.musicVolume * 100f).toInt()
            pauseContentTable.add(
                Label("Musik latar: ${if (GameSettings.musicMuted) "MATI" else "$volPct%"}", labelStyle)
            ).left().padBottom(6f).row()
            val volRow = Table()
            volRow.add(actionButton("VOL -", styleDark) {
                GameSettings.musicVolume = GameSettings.musicVolume - 0.1f
                GameSettings.musicMuted = false
                MusicManager.refreshVolume()
                rebuildPauseContent()
            }).size(102f, 48f).padRight(8f)
            volRow.add(actionButton("VOL +", styleDark) {
                GameSettings.musicVolume = GameSettings.musicVolume + 0.1f
                GameSettings.musicMuted = false
                MusicManager.refreshVolume()
                rebuildPauseContent()
            }).size(102f, 48f).padRight(8f)
            volRow.add(actionButton(if (GameSettings.musicMuted) "NYALAKAN" else "MUTE", styleOrange) {
                GameSettings.musicMuted = !GameSettings.musicMuted
                MusicManager.refreshVolume()
                rebuildPauseContent()
            }).size(102f, 48f)
            pauseContentTable.add(volRow).left().padBottom(14f).row()
            // Kualitas grafis = jarak render/culling
            pauseContentTable.add(
                Label("Kualitas grafis: ${GameSettings.qualityName}", labelStyle)
            ).left().padBottom(6f).row()
            val qRow = Table()
            listOf("RENDAH" to 0, "SEDANG" to 1, "TINGGI" to 2).forEach { (label, q) ->
                qRow.add(actionButton(label, if (GameSettings.quality == q) styleOrange else styleDark) {
                    GameSettings.quality = q
                    applyQuality()
                    rebuildPauseContent()
                }).size(102f, 48f).padRight(8f)
            }
            pauseContentTable.add(qRow).left().padBottom(18f).row()
            pauseContentTable.add(actionButton("KEMBALI", styleBlue) {
                pauseShowSettings = false
                rebuildPauseContent()
            }).width(324f).height(50f).row()
        }
    }

    // ------------------------------------------------------------------
    // Overlay: HP
    // ------------------------------------------------------------------

    /**
     * HP textdraw modern: frame membulat, wallpaper gradasi, status bar
     * (jam in-game live + sinyal + baterai), home screen grid ikon
     * berwarna membulat berlabel + badge notifikasi, panel aplikasi
     * terstruktur dengan tombol kembali/home yang jelas.
     */
    private fun buildPhoneOverlay(): Table {
        val frame = Table().apply {
            background = roundedDrawable(Color(0.04f, 0.05f, 0.08f, 1f), 30)
            pad(10f)
        }
        val screen = Table().apply {
            background = TextureRegionDrawable(
                TextureRegion(gradient(Color(0.13f, 0.30f, 0.55f, 1f), Color(0.45f, 0.22f, 0.55f, 1f)))
            )
            pad(12f, 14f, 10f, 14f)
        }
        // Status bar: jam live kiri, sinyal + baterai kanan
        val statusBar = Table()
        statusBar.add(phoneClockLabel).left().expandX()
        val battery = Table().apply {
            background = roundedDrawable(Color(0.45f, 0.95f, 0.55f, 1f), 6)
        }
        statusBar.add(Label("4G", smallStyle)).right().padRight(8f)
        statusBar.add(battery).size(30f, 14f).right()
        screen.add(statusBar).fillX().padBottom(4f).row()
        // Notch
        val notch = Table().apply {
            background = roundedDrawable(Color(0.04f, 0.05f, 0.08f, 1f), 10)
        }
        screen.add(notch).size(104f, 16f).padBottom(6f).row()
        val scroll = ScrollPane(phoneContentTable, ScrollPane.ScrollPaneStyle()).apply {
            setScrollingDisabled(true, false)
            setFadeScrollBars(true)
        }
        screen.add(scroll).width(340f).height(424f).expand().fill().top().row()
        screen.add(phoneStatusLabel).width(340f).left().padTop(6f).row()
        // Bilah navigasi bawah: Kembali + Home
        val navBar = Table()
        navBar.add(actionButton("< KEMBALI", styleDark) {
            if (!phoneShowHome) {
                phoneShowHome = true
                rebuildPhoneContent()
            } else togglePhone(false)
        }).size(160f, 46f).padRight(10f)
        navBar.add(actionButton("HOME", styleDark) {
            phoneShowHome = true
            rebuildPhoneContent()
        }).size(160f, 46f)
        screen.add(navBar).padTop(8f).row()
        frame.add(screen)
        val container = Table().apply {
            setFillParent(true)
            background = TextureRegionDrawable(TextureRegion(solid(Color(0f, 0f, 0f, 0.45f))))
            add(frame).height(624f)
        }
        return container
    }

    private fun phoneIcon(symbol: String, label: String, color: Color, badge: Boolean, app: PhoneApp): Table {
        val cell = Table()
        val iconStyle = TextButton.TextButtonStyle(
            roundedDrawable(color, 20),
            roundedDrawable(color, 20), null, smallFont
        ).apply { fontColor = Color.WHITE }
        val icon = TextButton(symbol, iconStyle).apply {
            this.label.setAlignment(Align.center)
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    currentPhoneApp = app
                    phoneShowHome = false
                    rebuildPhoneContent()
                }
            })
        }
        cell.add(icon).size(56f, 56f).row()
        val labelText = if (badge) "$label!" else label
        val labelStyle2 = Label.LabelStyle(
            objectiveFont, if (badge) Color(1f, 0.65f, 0.45f, 1f) else Color.WHITE
        )
        cell.add(Label(labelText, labelStyle2).apply {
            setAlignment(Align.center); setEllipsis(true)
        }).width(78f).padTop(3f)
        return cell
    }

    private fun buildPhoneHome() {
        val name = serviceSystem.playerName
        phoneContentTable.add(
            Label("Halo, $name!", Label.LabelStyle(titleFont, Color.WHITE)).apply { setWrap(true) }
        ).width(324f).left().padTop(4f).row()
        phoneContentTable.add(
            Label(serviceSystem.dayCycle.getFormattedClock() + "  •  Kota Bengkel", smallStyle).apply { setWrap(true) }
        ).width(324f).left().padBottom(8f).row()
        // Kartu notifikasi inovatif: tunggakan / promosi / status bengkel
        val eco = serviceSystem.economy
        val notif = when {
            eco.unpaidBills > 0 ->
                "Notifikasi: tunggakan ${fmtRp(eco.unpaidBills)} belum dibayar. Buka Bank untuk melunasi."
            serviceSystem.isPromoActive ->
                "Notifikasi: promosi bengkel sedang tayang, pelanggan datang lebih cepat!"
            !serviceSystem.isWorkshopOpen ->
                "Notifikasi: bengkel masih TUTUP. Tekan BUKA BENGKEL untuk mulai menerima pelanggan."
            else ->
                "Notifikasi: sewa mingguan ${fmtRp(eco.weeklyRentCost)} jatuh tempo akhir Hari ${eco.nextWeeklyRentDay(serviceSystem.dayCycle.currentDay)}."
        }
        val notifCard = Table().apply {
            background = roundedDrawable(Color(0.93f, 0.95f, 0.98f, 1f), 16)
            pad(10f, 14f, 10f, 14f)
            add(
                Label(notif, Label.LabelStyle(smallFont, Color(0.10f, 0.14f, 0.22f, 1f)))
                    .apply { setWrap(true) }
            ).width(304f).left()
        }
        phoneContentTable.add(notifCard).width(332f).left().padBottom(12f).row()
        val grid = Table()
        val icons = listOf(
            phoneIcon("BR", "Berita", Color(0.16f, 0.55f, 0.85f, 1f), false, PhoneApp.BERITA),
            phoneIcon("MS", "Medsos", Color(0.88f, 0.35f, 0.55f, 1f), serviceSystem.isPromoActive, PhoneApp.MEDSOS),
            phoneIcon("RK", "Rekrut", Color(0.20f, 0.70f, 0.45f, 1f), false, PhoneApp.REKRUT),
            phoneIcon("TL", "Telepon", Color(0.25f, 0.80f, 0.35f, 1f), false, PhoneApp.TELEPON),
            phoneIcon("BK", "Bank", Color(0.95f, 0.65f, 0.12f, 1f), eco.unpaidBills > 0, PhoneApp.BANK),
            phoneIcon("PT", "Peta", Color(0.30f, 0.65f, 0.95f, 1f), false, PhoneApp.PETA),
            phoneIcon("AT", "Atur", Color(0.45f, 0.48f, 0.58f, 1f), false, PhoneApp.ATUR)
        )
        icons.forEachIndexed { i, cell ->
            grid.add(cell).pad(2f, 1f, 6f, 1f)
            if (i % 4 == 3) grid.row()
        }
        phoneContentTable.add(grid).left().row()
        phoneContentTable.add(
            Label("Ketuk ikon aplikasi. Tanda ! = perlu perhatian.", smallStyle)
                .apply { setWrap(true) }
        ).width(332f).left().padTop(8f).row()
    }

    private fun phoneAction(result: () -> Unit) {
        result()
        phoneStatusLabel.setText(serviceSystem.lastStatusMessage)
        showToast(serviceSystem.lastStatusMessage)
        rebuildPhoneContent()
        refreshHudText()
    }

    private fun rebuildPhoneContent() {
        phoneContentTable.clearChildren()
        phoneClockLabel.setText(serviceSystem.dayCycle.getFormattedClock())
        if (phoneShowHome) {
            buildPhoneHome()
            return
        }
        phoneTitleLabel.setText(
            when (currentPhoneApp) {
                PhoneApp.BERITA -> "Berita Kota"
                PhoneApp.MEDSOS -> "Medsos"
                PhoneApp.REKRUT -> "Rekrut Karyawan"
                PhoneApp.TELEPON -> "Telepon"
                PhoneApp.BANK -> "Bank"
                PhoneApp.PETA -> "Peta Kota"
                PhoneApp.ATUR -> "Pengaturan"
            }
        )
        val appHeader = Table()
        appHeader.add(actionButton("<", styleDark) {
            phoneShowHome = true
            rebuildPhoneContent()
        }).size(46f, 44f).padRight(8f)
        phoneTitleLabel.setEllipsis(true)
        appHeader.add(phoneTitleLabel).width(268f).left()
        phoneContentTable.add(appHeader).width(332f).left().padBottom(8f).row()
        when (currentPhoneApp) {
            PhoneApp.BERITA -> {
                for ((title, body) in serviceSystem.newsItems()) {
                    phoneContentTable.add(Label(title, promptStyle).apply { setWrap(true) }).width(324f).left().padTop(8f).row()
                    val bodyLabel = Label(body, smallStyle).apply { setWrap(true) }
                    phoneContentTable.add(bodyLabel).width(324f).left().row()
                }
            }
            PhoneApp.MEDSOS -> {
                for ((user, post) in serviceSystem.socialFeed()) {
                    phoneContentTable.add(Label(user, promptStyle).apply { setWrap(true) }).width(324f).left().padTop(8f).row()
                    val postLabel = Label(post, smallStyle).apply { setWrap(true) }
                    phoneContentTable.add(postLabel).width(324f).left().row()
                }
                val promoText = when {
                    serviceSystem.isPromoActive -> "PERPANJANG PROMO (${fmtRp(PROMO_COST)})"
                    else -> "PROMOSI BENGKEL (${fmtRp(PROMO_COST)})"
                }
                phoneContentTable.add(actionButton(promoText, styleOrangeSmall) {
                    phoneAction { serviceSystem.promoteOnSocialMedia() }
                }).width(324f).height(48f).padTop(12f).row()
            }
            PhoneApp.REKRUT -> {
                val hired = serviceSystem.employees.getHiredEmployees().size
                val maxSlot = serviceSystem.progression.workshopLevel
                phoneContentTable.add(
                    Label("Karyawan: $hired/$maxSlot slot (naikkan Lv. Bengkel untuk slot baru)", smallStyle).apply { setWrap(true) }
                ).width(324f).left().padBottom(6f).row()
                for (emp in serviceSystem.employees.getAllCandidates()) {
                    val info = "${emp.name} — ${emp.specialty.displayName}\n" +
                        "Lv.${emp.skillLevel} • ${fmtRp(emp.dailySalary)}/hari" +
                        if (emp.hired) " (bekerja)" else ""
                    val row = Table()
                    row.add(Label(info, smallStyle).apply { setWrap(true) }).width(202f).left()
                    if (!emp.hired) {
                        row.add(actionButton("REKRUT", styleGreen) {
                            phoneAction { serviceSystem.hireMechanic(emp.id) }
                        }).size(116f, 48f)
                    } else {
                        row.add(actionButton(if (emp.skillLevel >= 5) "SKILL MAX" else "LATIH", styleBlue) {
                            phoneAction { serviceSystem.trainMechanic(emp.id) }
                        }).size(116f, 48f)
                    }
                    phoneContentTable.add(row).left().padTop(8f).row()
                }
            }
            PhoneApp.TELEPON -> {
                phoneContentTable.add(Label("Kontak:", promptStyle)).left().padBottom(6f).row()
                phoneContentTable.add(Label("Supplier suku cadang:", smallStyle)).left().padBottom(6f).row()
                phoneContentTable.add(actionButton(
                    "Pesan 5 Cadang (${fmtRp(serviceSystem.priceWithMarket(SUPPLIER_SMALL_COST))})", stylePhoneSmall
                ) { phoneAction { serviceSystem.orderPartsByPhone(false) } })
                    .width(324f).height(48f).padBottom(7f).row()
                phoneContentTable.add(actionButton(
                    "Pesan 12 Cadang (${fmtRp(serviceSystem.priceWithMarket(SUPPLIER_BIG_COST))})", stylePhoneSmall
                ) { phoneAction { serviceSystem.orderPartsByPhone(true) } })
                    .width(324f).height(48f).padBottom(7f).row()
                phoneContentTable.add(actionButton("Undang Pelanggan Servis", styleGreen) {
                    phoneAction { serviceSystem.inviteCustomerByPhone() }
                }).width(324f).height(48f).padBottom(7f).row()
                phoneContentTable.add(actionButton("Tanya Harga ke Kasir Toko", styleDark) {
                    // Jangan lewat phoneAction: ia menimpa label dengan
                    // lastStatusMessage lama sehingga jawaban kasir hilang.
                    run {
                        val mult = serviceSystem.partsPriceMultiplier
                        phoneStatusLabel.setText(
                            when {
                                mult < 1f -> "Kasir: \"Hari ini lagi promo, harga turun 10%, Mas ${serviceSystem.playerName}!\""
                                mult > 1f -> "Kasir: \"Maaf, harga lagi naik 15% karena pasokan seret.\""
                                else -> "Kasir: \"Harga normal hari ini. Mampir ya, tokonya bisa dimasuki!\""
                            }
                        )
                    }
                }).width(324f).height(48f).row()
            }
            PhoneApp.BANK -> {
                val eco = serviceSystem.economy
                phoneContentTable.add(Label("Kas: ${fmtRp(eco.cash)}", labelStyle)).left().padTop(6f).row()
                phoneContentTable.add(Label("Tabungan: ${fmtRp(eco.savings)}", labelStyle)).left().row()
                phoneContentTable.add(Label("Sisa Utang: ${fmtRp(eco.debt)}", labelStyle)).left().row()
                phoneContentTable.add(Label("Tunggakan: ${fmtRp(eco.unpaidBills)}", labelStyle)).left().row()
                phoneContentTable.add(
                    Label(
                        "Sewa minggu ${fmtRp(eco.weeklyRentCost)} (akhir Hari ${eco.nextWeeklyRentDay(serviceSystem.dayCycle.currentDay)})\n" +
                            "Sewa bulan ${fmtRp(eco.monthlyRentCost)} (akhir Hari ${eco.nextMonthlyRentDay(serviceSystem.dayCycle.currentDay)})",
                        Label.LabelStyle(compactFont, Color(0.88f, 0.92f, 0.97f, 1f))
                    ).apply { setWrap(true) }
                ).width(324f).left().padTop(6f).padBottom(12f).row()
                phoneContentTable.add(actionButton("Setor Tabungan ${fmtRp(BANK_STEP)}") {
                    phoneAction { serviceSystem.depositSavings(BANK_STEP) }
                }).width(324f).height(48f).padBottom(7f).row()
                phoneContentTable.add(actionButton("Tarik Tabungan ${fmtRp(BANK_STEP)}") {
                    phoneAction { serviceSystem.withdrawSavings(BANK_STEP) }
                }).width(324f).height(48f).padBottom(7f).row()
                phoneContentTable.add(actionButton("Cicil Utang ${fmtRp(DEBT_STEP)}", styleOrange) {
                    phoneAction { serviceSystem.payDebtInstallment(DEBT_STEP) }
                }).width(324f).height(48f).padBottom(7f).row()
                phoneContentTable.add(actionButton("Bayar Tunggakan", styleDark) {
                    phoneAction { serviceSystem.payOverdueBills() }
                }).width(324f).height(48f).row()
            }
            PhoneApp.PETA -> {
                phoneContentTable.add(
                    Label("Lokasi sekarang: ${currentLocation.displayName.replace("Raka", serviceSystem.playerName)}", smallStyle).apply { setWrap(true) }
                ).width(324f).left().padBottom(8f).row()
                phoneContentTable.add(
                    Label("Ketuk lokasi untuk berpindah:", smallStyle)
                ).width(324f).left().padBottom(6f).row()
                for (loc in CityLocation.entries) {
                    phoneContentTable.add(actionButton(loc.displayName.replace("Raka", serviceSystem.playerName), stylePhoneSmall) {
                        currentLocation = loc
                        playerController.teleportTo(loc.spawnX, loc.spawnZ, loc.spawnYaw)
                        togglePhone(false)
                        showToast("Berpindah ke ${loc.displayName.replace("Raka", serviceSystem.playerName)}.")
                        refreshHudText()
                    }).width(324f).height(44f).padBottom(5f).row()
                }
                phoneContentTable.add(
                    Label("Toko Bangunan Maju Jaya ada di seberang jalan; pintunya terbuka, kasir di dalam.", smallStyle)
                        .apply { setWrap(true) }
                ).width(324f).left().padTop(6f).row()
            }
            PhoneApp.ATUR -> {
                phoneContentTable.add(
                    Label("Sensitivitas kamera: ${"%.2f".format(lookSensitivity)}", labelStyle)
                ).left().padTop(6f).row()
                val sensRow = Table()
                sensRow.add(actionButton("KURANGI", styleDark) {
                    lookSensitivity = (lookSensitivity - 0.04f).coerceIn(0.10f, 0.50f)
                    playerController.lookSensitivity = lookSensitivity
                    GameSettings.sensitivity = lookSensitivity
                    rebuildPhoneContent()
                }).size(158f, 48f).padRight(10f)
                sensRow.add(actionButton("TAMBAH", styleDark) {
                    lookSensitivity = (lookSensitivity + 0.04f).coerceIn(0.10f, 0.50f)
                    playerController.lookSensitivity = lookSensitivity
                    GameSettings.sensitivity = lookSensitivity
                    rebuildPhoneContent()
                }).size(158f, 48f)
                phoneContentTable.add(sensRow).left().padTop(8f).padBottom(14f).row()
                phoneContentTable.add(
                    Label(
                        "Kontrol: analog kiri untuk jalan, geser layar untuk menoleh " +
                            "(mengikuti arah jari), tahan LARI untuk berlari, AKSI untuk interaksi. " +
                            "Keyboard: WASD + Shift lari, E aksi, F buka/tutup, H HP, I tas.",
                        smallStyle
                    ).apply { setWrap(true) }
                ).width(324f).left().row()
                phoneContentTable.add(actionButton("SIMPAN GAME", styleGreen) {
                    val ok = serviceSystem.saveCurrentProgress()
                    phoneStatusLabel.setText(
                        if (ok) "Progress game berhasil disimpan!" else "Gagal menyimpan progress."
                    )
                    rebuildPhoneContent()
                }).width(324f).height(48f).padTop(12f).row()
            }
        }
    }

    // ------------------------------------------------------------------
    // Overlay: tas / inventory
    // ------------------------------------------------------------------

    private fun buildInventoryOverlay(): Table {
        val card = overlayCard(596f)
        val header = Table()
        header.add(inventoryTitleLabel).width(470f).left().expandX()
        header.add(actionButton("X", styleRed) { toggleInventory(false) }).size(50f, 46f).right()
        card.add(header).fillX().padBottom(10f).row()
        card.add(inventoryContentTable).expand().fill().top().left()
        return dimContainer(card)
    }

    private fun rebuildInventoryContent() {
        inventoryTitleLabel.setText("TAS ${serviceSystem.playerName.uppercase()}")
        inventoryContentTable.clearChildren()
        val inv = serviceSystem.inventory
        inventoryContentTable.add(
            Label("Slot terpakai: ${inv.usedSlots}/${inv.capacity}" +
                (inv.nextCapacity?.let { " • Upgrade ke $it slot di toko (${fmtRp(inv.nextUpgradeCost ?: 0)})" }
                    ?: " • Kapasitas maksimum"), smallStyle).apply { setWrap(true) }
        ).width(540f).left().padBottom(10f).row()

        val grid = Table()
        for (i in 0 until inv.capacity) {
            val item = inv.itemAt(i)
            val label = item?.shortName ?: "—"
            grid.add(actionButton(label, if (i == selectedSlot) styleSlotSel else styleSlot) {
                selectedSlot = i
                rebuildInventoryContent()
            }).size(102f, 64f).pad(3f)
            if (i % 5 == 4) grid.row()
        }
        inventoryContentTable.add(grid).left().padBottom(12f).row()

        val selected = if (selectedSlot in 0 until inv.capacity) inv.itemAt(selectedSlot) else null
        val detail = if (selected == null) {
            "Ketuk slot untuk melihat barang. Beli barang & upgrade tas di Toko Bangunan Maju Jaya (seberang jalan, masuk lewat pintu, temui kasir)."
        } else {
            "${selected.displayName} — ${selected.description} " +
                "Dipakai: stok suku cadang +${selected.partsValue}. Dijual: ${fmtRp(selected.sellPrice)}."
        }
        inventoryContentTable.add(Label(detail, smallStyle).apply { setWrap(true) })
            .width(540f).left().padBottom(12f).row()

        val actions = Table()
        actions.add(actionButton("PAKAI DI BENGKEL", styleGreen) {
            if (selectedSlot >= 0) {
                serviceSystem.useInventoryItem(selectedSlot)
                showToast(serviceSystem.lastStatusMessage)
                rebuildInventoryContent(); refreshHudText()
            }
        }).size(262f, 50f).padRight(10f)
        actions.add(actionButton("JUAL KE TOKO", styleOrange) {
            if (selectedSlot >= 0) {
                serviceSystem.sellInventoryItem(selectedSlot)
                showToast(serviceSystem.lastStatusMessage)
                rebuildInventoryContent(); refreshHudText()
            }
        }).size(262f, 50f)
        inventoryContentTable.add(actions).left().row()
    }

    // ------------------------------------------------------------------
    // Overlay: toko (kasir)
    // ------------------------------------------------------------------

    private fun buildShopOverlay(): Table {
        val card = overlayCard(736f)
        val header = Table()
        header.add(Label("TOKO BANGUNAN MAJU JAYA", titleStyle)).left().expandX()
        header.add(actionButton("X", styleRed) { toggleShop(false) }).size(50f, 46f).right()
        card.add(header).fillX().padBottom(8f).row()
        card.add(shopContentTable).expand().fill().top().left()
        return dimContainer(card)
    }

    private fun rebuildShopContent() {
        shopContentTable.clearChildren()
        val inv = serviceSystem.inventory
        shopContentTable.add(
            Label(
                "Kasir: \"Selamat datang, Mas ${serviceSystem.playerName}! Silakan belanja.\"   " +
                    "Kas: ${fmtRp(serviceSystem.economy.cash)} • Tas: ${inv.usedSlots}/${inv.capacity} slot",
                smallStyle
            ).apply { setWrap(true) }
        ).width(680f).left().padBottom(10f).row()

        val upgradeText = inv.nextCapacity?.let {
            "UPGRADE TAS: ${inv.capacity} → $it SLOT (${fmtRp(inv.nextUpgradeCost ?: 0)})"
        } ?: "TAS SUDAH MAKSIMUM (${inv.capacity} SLOT)"
        shopContentTable.add(actionButton(upgradeText, styleOrange) {
            serviceSystem.upgradeInventory()
            showToast(serviceSystem.lastStatusMessage)
            rebuildShopContent(); refreshHudText()
        }).width(680f).height(50f).padBottom(12f).row()

        val grid = Table()
        ShopItem.entries.forEachIndexed { i, item ->
            val cell = Table()
            cell.add(
                Label("${item.displayName}\n${fmtRp(serviceSystem.shopPrice(item))} • stok +${item.partsValue}", smallStyle).apply { setWrap(true) }
            ).width(224f).left()
            cell.add(actionButton("BELI", styleGreen) {
                serviceSystem.buyShopItem(item)
                showToast(serviceSystem.lastStatusMessage)
                rebuildShopContent(); refreshHudText()
            }).size(102f, 48f)
            grid.add(cell).pad(2f, 1f, 6f, 1f)
            if (i % 2 == 1) grid.row()
        }
        shopContentTable.add(grid).left().row()
        shopContentTable.add(
            Label("Barang masuk ke tas (tombol TAS). Pakai di bengkel untuk menambah stok suku cadang, atau jual lagi ke toko.", smallStyle)
                .apply { setWrap(true) }
        ).width(680f).left().padTop(10f).row()
    }

    // ------------------------------------------------------------------
    // Overlay: panel kelola (cerita/quest/keuangan/upgrade/karyawan/peta)
    // ------------------------------------------------------------------

    private fun buildManagementOverlay(): Table {
        val container = Table().apply {
            setFillParent(true)
            pad(34f, 52f, 34f, 52f)
            background = TextureRegionDrawable(TextureRegion(solid(Color(0f, 0f, 0f, 0.45f))))
        }
        val card = Table().apply {
            background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.98f), 20)
            pad(18f, 22f, 18f, 22f)
        }
        val header = Table()
        header.add(Label("PUSAT BENGKEL", titleStyle)).left().expandX()
        header.add(actionButton("TUTUP", styleRed) { toggleManagementPanel(false) }).size(112f, 46f).right()

        val tabBar = Table().apply { padTop(10f); padBottom(12f) }
        managementTabBar = tabBar
        rebuildManagementTabs()

        card.add(header).fillX().row()
        card.add(tabBar).left().row()
        val manageScroll = ScrollPane(managementContentTable, ScrollPane.ScrollPaneStyle()).apply {
            setScrollingDisabled(true, false)
            setFadeScrollBars(true)
        }
        card.add(manageScroll).expand().fill().top().left()
        container.add(card).expand().fill()
        return container
    }

    /** Tab aktif oranye, nonaktif biru: status terbaca sekilas. */
    private fun rebuildManagementTabs() {
        val tabBar = managementTabBar ?: return
        tabBar.clearChildren()
        fun addTab(text: String, tab: ManagementTab, width: Float) {
            tabBar.add(actionButton(text, if (currentTab == tab) styleOrangeSmall else stylePhoneSmall) {
                currentTab = tab
                rebuildManagementContent()
            }).size(width, 46f).padRight(6f)
        }
        addTab("CERITA & QUEST", ManagementTab.STORY_QUEST, 176f)
        addTab("LOKASI KOTA", ManagementTab.WORLD_MAP, 148f)
        addTab("KEUANGAN", ManagementTab.FINANCE, 138f)
        addTab("UPGRADE & ALAT", ManagementTab.UPGRADES, 198f)
        addTab("KARYAWAN", ManagementTab.EMPLOYEES, 140f)
    }

    private fun manageAction(action: () -> Unit) {
        action()
        showToast(serviceSystem.lastStatusMessage)
        rebuildManagementContent()
        refreshHudText()
    }

    private fun rebuildManagementContent() {
        rebuildManagementTabs()
        managementContentTable.clearChildren()
        when (currentTab) {
            ManagementTab.WORLD_MAP -> {
                managementContentTable.add(
                    Label("Lokasi saat ini: ${currentLocation.displayName.replace("Raka", serviceSystem.playerName)} — pilih area untuk berpindah cepat:", promptStyle).apply { setWrap(true) }
                ).width(1040f).left().padBottom(10f).row()
                for (loc in CityLocation.entries) {
                    managementContentTable.add(actionButton("Pergi ke ${loc.displayName.replace("Raka", serviceSystem.playerName)}") {
                        currentLocation = loc
                        playerController.teleportTo(loc.spawnX, loc.spawnZ, loc.spawnYaw)
                        toggleManagementPanel(false)
                        showToast("Berpindah ke ${loc.displayName.replace("Raka", serviceSystem.playerName)}.")
                        refreshHudText()
                    }).size(460f, 50f).left().padBottom(7f).row()
                }
            }
            ManagementTab.STORY_QUEST -> {
                val chapter = serviceSystem.story.currentChapter
                val node = serviceSystem.story.getCurrentNode()
                val relText = NpcId.entries.joinToString(" | ") {
                    "${it.displayName}:${serviceSystem.story.getRelation(it)}"
                }
                managementContentTable.add(Label("${chapter.title} — ${chapter.summary.replace("Raka", serviceSystem.playerName)}", promptStyle).apply { setWrap(true) })
                    .width(1040f).left().padBottom(4f).row()
                managementContentTable.add(Label("Relasi NPC: $relText", smallStyle).apply { setWrap(true) })
                    .width(1040f).left().padBottom(6f).row()
                serviceSystem.story.endingTitle?.let { ending ->
                    managementContentTable.add(Label(ending.replace("Raka", serviceSystem.playerName), promptStyle).apply { setWrap(true) }).width(1040f).left().padBottom(6f).row()
                }
                if (serviceSystem.story.isFinished) {
                    managementContentTable.add(
                        Label("Cerita utama selesai. Teruskan mengembangkan bengkelmu, ${serviceSystem.playerName}!", smallStyle).apply { setWrap(true) }
                    ).width(1040f).left().padBottom(8f).row()
                } else {
                    managementContentTable.add(Label("${node.speaker.replace("Raka", serviceSystem.playerName)}: \"${node.line.replace("Raka", serviceSystem.playerName)}\"", smallStyle).apply { setWrap(true) })
                        .width(1040f).left().padBottom(8f).row()
                }
                val choiceRow = Table()
                if (!serviceSystem.story.isFinished) node.choices.forEach { ch ->
                    choiceRow.add(actionButton(ch.label, stylePhoneSmall) {
                        manageAction { serviceSystem.chooseStoryDialogue(ch.id) }
                    }).size(512f, 52f).padRight(8f)
                }
                managementContentTable.add(choiceRow).left().padBottom(12f).row()
                managementContentTable.add(Label("DAFTAR QUEST (MAIN & SIDE):", promptStyle)).left().padBottom(6f).row()
                serviceSystem.quests.getAllQuests().forEach { q ->
                    val prefix = if (q.definition.category == QuestCategory.MAIN_QUEST) "[MAIN]" else "[SIDE]"
                    val line = "$prefix ${q.definition.title} (${q.status.name}) - " +
                        "${q.currentValue}/${q.definition.targetValue} | Hadiah: ${fmtRp(q.definition.reward.money)} + ${q.definition.reward.xp} XP"
                    managementContentTable.add(Label(line, smallStyle).apply { setWrap(true) })
                        .width(1040f).left().padBottom(4f).row()
                }
            }
            ManagementTab.FINANCE -> {
                val eco = serviceSystem.economy
                val dailyElec = eco.baseElectricityCost + (serviceSystem.progression.getOwnedUpgrades().size * EconomySystem.ELECTRICITY_PER_EQUIPMENT)
                val dailySalary = serviceSystem.employees.getTotalDailySalaries()
                managementContentTable.add(
                    Label("Kas: ${fmtRp(eco.cash)} | Tabungan: ${fmtRp(eco.savings)} | Sisa Utang: ${fmtRp(eco.debt)}", promptStyle).apply { setWrap(true) }
                ).width(1040f).left().padBottom(8f).row()
                managementContentTable.add(
                    Label("Biaya harian — Listrik: ${fmtRp(dailyElec)} | Gaji: ${fmtRp(dailySalary)} | Tunggakan: ${fmtRp(eco.unpaidBills)}", smallStyle).apply { setWrap(true) }
                ).width(1040f).left().padBottom(4f).row()
                managementContentTable.add(
                    Label(
                        "Sewa mingguan ${fmtRp(eco.weeklyRentCost)} jatuh tempo akhir Hari ${eco.nextWeeklyRentDay(serviceSystem.dayCycle.currentDay)} | " +
                            "Sewa bulanan ${fmtRp(eco.monthlyRentCost)} jatuh tempo akhir Hari ${eco.nextMonthlyRentDay(serviceSystem.dayCycle.currentDay)}",
                        smallStyle
                    ).apply { setWrap(true) }
                ).width(1040f).left().padBottom(14f).row()
                val row1 = Table()
                row1.add(actionButton("Setor Tabungan ${fmtRp(BANK_STEP)}") {
                    manageAction { serviceSystem.depositSavings(BANK_STEP) }
                }).size(280f, 54f).padRight(8f)
                row1.add(actionButton("Tarik Tabungan ${fmtRp(BANK_STEP)}") {
                    manageAction { serviceSystem.withdrawSavings(BANK_STEP) }
                }).size(280f, 54f).padRight(8f)
                row1.add(actionButton("Cicil Utang ${fmtRp(DEBT_STEP)}", styleOrange) {
                    manageAction { serviceSystem.payDebtInstallment(DEBT_STEP) }
                }).size(260f, 54f)
                managementContentTable.add(row1).left().padBottom(10f).row()
                val row2 = Table()
                row2.add(actionButton("Bayar Tunggakan", styleDark) {
                    manageAction { serviceSystem.payOverdueBills() }
                }).size(280f, 54f).padRight(8f)
                row2.add(actionButton("Istirahat Sampai Besok Pagi", styleDark) {
                    manageAction { serviceSystem.restUntilNextMorning() }
                }).size(360f, 54f)
                managementContentTable.add(row2).left().padBottom(14f).row()
                val report = eco.lastReport
                val reportText = if (report == null) {
                    "Rekap harian: belum ada pergantian hari."
                } else {
                    "Rekap Hari ${report.dayNumber}: Pendapatan ${fmtRp(report.revenue)} | " +
                        "Pengeluaran ${fmtRp(report.totalExpense)} | Laba bersih ${fmtRp(report.netProfit)}"
                }
                managementContentTable.add(Label(reportText, smallStyle).apply { setWrap(true) })
                    .width(1040f).left()
            }
            ManagementTab.UPGRADES -> {
                val prog = serviceSystem.progression
                val speedPct = (prog.getTotalSpeedMultiplier() * 100f).roundToInt() / 100f
                managementContentTable.add(
                    Label(
                        "Level Bengkel: Lv.${prog.workshopLevel} | Level ${serviceSystem.playerName}: Lv.${prog.mechanicLevel} " +
                            "(${prog.mechanicXp}/${prog.xpForNextLevel} XP) | Kecepatan kerja: ${speedPct}x",
                        promptStyle
                    ).apply { setWrap(true) }
                ).width(1040f).left().padBottom(10f).row()
                managementContentTable.add(
                    actionButton(
                        "Upgrade Bangunan Bengkel (${fmtRp(prog.workshopUpgradeCost)} | Min Rep ${prog.workshopLevel * 15})",
                        styleOrange
                    ) { manageAction { serviceSystem.upgradeWorkshopLevel() } }
                ).size(680f, 54f).left().padBottom(10f).row()
                for (upgrade in WorkshopUpgradeType.entries) {
                    val owned = prog.hasUpgrade(upgrade)
                    val row = Table()
                    val desc = "${upgrade.displayName} (+${(upgrade.speedBonusRatio * 100).toInt()}% kecepatan | Min Bengkel Lv.${upgrade.minWorkshopLevel})"
                    row.add(Label(desc, smallStyle).apply { setWrap(true) }).width(620f).left()
                    row.add(actionButton(if (owned) "TERPASANG" else "Beli ${fmtRp(upgrade.cost)}") {
                        manageAction { serviceSystem.buyEquipmentUpgrade(upgrade) }
                    }).size(230f, 50f)
                    managementContentTable.add(row).left().padBottom(7f).row()
                }
            }
            ManagementTab.EMPLOYEES -> {
                val hiredCount = serviceSystem.employees.getHiredEmployees().size
                val maxSlot = serviceSystem.progression.workshopLevel
                managementContentTable.add(
                    Label("Slot karyawan: $hiredCount/$maxSlot — rekrut juga bisa lewat HP > Rekrut.", promptStyle).apply { setWrap(true) }
                ).width(1040f).left().padBottom(10f).row()
                for (emp in serviceSystem.employees.getAllCandidates()) {
                    val row = Table()
                    val info = if (emp.hired) {
                        "${emp.name} (${emp.specialty.displayName}) - Skill Lv.${emp.skillLevel} | Gaji ${fmtRp(emp.dailySalary)}/hari"
                    } else {
                        "${emp.name} (${emp.specialty.displayName}) - Belum direkrut | Gaji ${fmtRp(emp.dailySalary)}/hari"
                    }
                    row.add(Label(info, smallStyle).apply { setWrap(true) }).width(640f).left()
                    if (!emp.hired) {
                        row.add(actionButton("Rekrut ${fmtRp(emp.dailySalary)}", styleGreen) {
                            manageAction { serviceSystem.hireMechanic(emp.id) }
                        }).size(260f, 50f)
                    } else {
                        row.add(actionButton(if (emp.skillLevel >= 5) "Skill Maksimum" else "Latih Skill ${fmtRp(emp.trainingCost)}") {
                            manageAction { serviceSystem.trainMechanic(emp.id) }
                        }).size(280f, 50f)
                    }
                    managementContentTable.add(row).left().padBottom(8f).row()
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // HUD text & render
    // ------------------------------------------------------------------

    private fun refreshHudText() {
        val prog = serviceSystem.progression
        val eco = serviceSystem.economy
        clockLabel.setText(serviceSystem.dayCycle.getFormattedClock())
        phoneClockLabel.setText(serviceSystem.dayCycle.getFormattedClock())
        moneyLabel.setText("Kas ${fmtRp(eco.cash)}\nRep ${prog.reputation} • Cadang ${serviceSystem.partsStock}")
        levelLabel.setText(
            "Bengkel Lv.${prog.workshopLevel} • Kary. ${serviceSystem.employees.getHiredEmployees().size}/${prog.workshopLevel}\n" +
                "${serviceSystem.playerName} Lv.${prog.mechanicLevel}"
        )
        val open = serviceSystem.isWorkshopOpen
        val queue = serviceSystem.queue
        statusLabel.style = Label.LabelStyle(compactFont, if (open) Color(0.45f, 0.95f, 0.55f, 1f) else Color(1f, 0.55f, 0.45f, 1f))
        statusLabel.setText(
            if (open) {
                if (queue.isEmpty()) "• BENGKEL BUKA — antrean kosong"
                else "• BENGKEL BUKA — antrean ${queue.size}: ${queue.first().customerName}"
            } else {
                "• BENGKEL TUTUP"
            }
        )
        openCloseButton.setText(if (open) "TUTUP BENGKEL" else "BUKA BENGKEL")
        openCloseButton.style = if (open) styleRed else styleGreen

        val objectives = serviceSystem.objectiveLines()
        objectiveLabels.forEachIndexed { i, label ->
            label.setText(objectives.getOrElse(i) { "" })
            label.style = when {
                objectives.getOrNull(i)?.startsWith("[x]") == true ->
                    Label.LabelStyle(objectiveFont, Color(0.55f, 0.90f, 0.60f, 1f))
                objectives.getOrNull(i)?.startsWith("[!]") == true ->
                    Label.LabelStyle(objectiveFont, Color(1f, 0.60f, 0.50f, 1f))
                else -> Label.LabelStyle(objectiveFont, Color(0.88f, 0.92f, 0.97f, 1f))
            }
        }

        val active = serviceSystem.activeOrder
        jobLabel.setText(
            if (active == null) {
                if (open) "Area servis kosong. Dekati kendaraan, tekan AKSI."
                else "Belum ada pelanggan. Buka bengkel dulu."
            } else {
                val pct = (active.progressRatio * 100f).toInt()
                val statusText = when (active.status) {
                    ServiceTaskStatus.WAITING_IN_QUEUE -> "menunggu"
                    ServiceTaskStatus.IN_SERVICE -> "dikerjakan $pct%"
                    ServiceTaskStatus.READY_FOR_PICKUP -> "siap bayar +${fmtRp(active.totalPrice)}"
                }
                "Servis: ${active.vehicleModel} — ${active.requestedService.displayName} (${active.severity.label}), $statusText"
            }
        )

        val focused = interactionSystem.focusedTarget
        if (focused != null && !anyOverlayOpen) {
            val actionHint = when (focused.kind) {
                InteractableKind.SERVICE_VEHICLE -> when (active?.status) {
                    null -> "Mulai Servis"
                    ServiceTaskStatus.IN_SERVICE -> "Kerjakan"
                    ServiceTaskStatus.READY_FOR_PICKUP -> "Terima Bayaran"
                    else -> "Interaksi"
                }
                InteractableKind.WORKBENCH, InteractableKind.COMPRESSOR -> "Percepat Servis"
                InteractableKind.PARTS_RACK -> "Restok Suku Cadang"
                InteractableKind.SHOP_CASHIER -> "Belanja / Upgrade Tas"
                InteractableKind.PAMAN -> "Ngobrol"
            }
            targetPromptLabel.setText("[ ${focused.label} — $actionHint ]")
        } else {
            targetPromptLabel.setText(if (anyOverlayOpen) "" else "+")
        }
    }

    override fun render(delta: Float) {
        val clampedDelta = delta.coerceAtMost(0.05f)
        try {
            // Dunia & servis berhenti saat overlay/pause terbuka supaya
            // pelanggan tidak pergi selagi pemain membaca HP/toko.
            if (!anyOverlayOpen) {
                physicsWorld.step(clampedDelta)
                playerController.update(clampedDelta, touchpad)
                serviceSystem.update(clampedDelta)
                interactionSystem.update()
            }

            val activeOrder = serviceSystem.activeOrder
            val beaconColor = activeOrder?.requestedService?.indicatorColor
                ?: Color(0.25f, 0.75f, 0.95f, 1f)
            val readyForPickup = activeOrder?.status == ServiceTaskStatus.READY_FOR_PICKUP
            world3D.updateVisualState(
                delta = clampedDelta,
                hourOfDay = serviceSystem.dayCycle.hourOfDay,
                beaconColor = beaconColor,
                readyForPickup = readyForPickup
            )

            if (toastState.visible) {
                toastPanel.isVisible = toastState.update(clampedDelta)
            }
            hudRefreshTimer += clampedDelta
            if (hudRefreshTimer >= 0.15f) {
                hudRefreshTimer = 0f
                refreshHudText()
            }

            Gdx.gl.glClearColor(0.14f, 0.17f, 0.22f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
            modelBatch.begin(camera)
            world3D.render(modelBatch, camera)
            modelBatch.end()
        } catch (t: Throwable) {
            showToast("Error: ${t.javaClass.simpleName}: ${t.message ?: "tanpa pesan"}")
        }
        hudStage.act(clampedDelta)
        hudStage.draw()
    }

    override fun resize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            camera.viewportWidth = width.toFloat()
            camera.viewportHeight = height.toFloat()
            camera.update()
            hudStage.viewport.update(width, height, true)
        }
    }

    private var disposed = false

    /** Aplikasi di-background (tombol Home/recents): simpan dulu. */
    override fun pause() {
        if (!disposed) serviceSystem.saveCurrentProgress()
    }

    override fun resume() {
        MusicManager.start()
    }

    override fun hide() {
        dispose()
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        serviceSystem.saveCurrentProgress()
        playerController.dispose()
        hudStage.dispose()
        hudFont.dispose(); smallFont.dispose(); titleFont.dispose(); btnFont.dispose(); compactFont.dispose(); objectiveFont.dispose()
        textures.forEach { it.dispose() }
        modelBatch.dispose()
        world3D.dispose()
        physicsWorld.dispose()
    }
}
