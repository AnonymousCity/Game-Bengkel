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
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.ui.Touchpad
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable
import com.badlogic.gdx.utils.viewport.ExtendViewport
import com.bengkel.life.BengkelGame
import com.bengkel.life.interaction.WorldInteractionSystem
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.player.FirstPersonController
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestCategory
import com.bengkel.life.story.NpcId
import com.bengkel.life.world.CityLocation
import com.bengkel.life.world.InteractableKind
import com.bengkel.life.world.WorkshopWorld3D
import com.bengkel.life.workshop.ServiceTaskStatus
import com.bengkel.life.workshop.WorkshopServiceSystem
import kotlin.math.roundToInt

class GameScreen(
    private val game: BengkelGame,
    resetNewGame: Boolean = false,
    private var lookSensitivity: Float = 0.22f
) : ScreenAdapter() {

    private enum class ManagementTab {
        FINANCE,
        UPGRADES,
        EMPLOYEES,
        STORY_QUEST,
        WORLD_MAP
    }

    private val physicsWorld = BulletPhysicsWorld()
    private val world3D = WorkshopWorld3D(physicsWorld)
    private val modelBatch = ModelBatch()
    private val serviceSystem = WorkshopServiceSystem()

    private val camera = PerspectiveCamera(67f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()).apply {
        near = 0.1f
        far = 85f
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
    private val hudFont = BitmapFont().apply {
        data.setScale(1.10f)
    }

    private val padBgTexture: Texture
    private val padKnobTexture: Texture
    private val btnTexture: Texture
    private val interactBtnTexture: Texture
    private val panelTexture: Texture
    private val modalBgTexture: Texture

    private val touchpad: Touchpad
    private val interactButton: TextButton
    private val manageButton: TextButton
    private val saveButton: TextButton
    private val pauseButton: TextButton

    private val clockAndLevelLabel: Label
    private val economyLabel: Label
    private val queueLabel: Label
    private val activeJobLabel: Label
    private val targetPromptLabel: Label
    private val logLabel: Label

    private val managementOverlay: Table
    private val managementContentTable: Table
    private val pauseOverlay: Table

    private var currentTab: ManagementTab = ManagementTab.STORY_QUEST
    private var isManagementOpen: Boolean = false
    private var isPaused: Boolean = false
    private var currentLocation: CityLocation = CityLocation.BENGKEL_UTAMA
    private var hudRefreshTimer: Float = 0f

    init {
        if (resetNewGame) {
            serviceSystem.resetNewGame()
        }

        padBgTexture = createCircleTexture(180, Color(1f, 1f, 1f, 0.22f))
        padKnobTexture = createCircleTexture(72, Color(0.95f, 0.55f, 0.15f, 0.88f))
        btnTexture = createSolidTexture(Color(0.18f, 0.45f, 0.72f, 0.90f))
        interactBtnTexture = createCircleTexture(108, Color(0.16f, 0.68f, 0.34f, 0.90f))
        panelTexture = createSolidTexture(Color(0.06f, 0.08f, 0.11f, 0.72f))
        modalBgTexture = createSolidTexture(Color(0.08f, 0.11f, 0.16f, 0.96f))

        val touchpadStyle = Touchpad.TouchpadStyle(
            TextureRegionDrawable(TextureRegion(padBgTexture)),
            TextureRegionDrawable(TextureRegion(padKnobTexture))
        )
        touchpad = Touchpad(12f, touchpadStyle)

        val labelStyle = Label.LabelStyle(hudFont, Color.WHITE)
        val promptStyle = Label.LabelStyle(hudFont, Color(1f, 0.86f, 0.35f, 1f))

        clockAndLevelLabel = Label("", promptStyle)
        economyLabel = Label("", labelStyle)
        queueLabel = Label("", labelStyle)
        activeJobLabel = Label("", labelStyle)
        targetPromptLabel = Label("+", promptStyle)
        logLabel = Label(serviceSystem.lastStatusMessage, promptStyle)

        val rectBtnStyle = TextButton.TextButtonStyle(
            TextureRegionDrawable(TextureRegion(btnTexture)),
            TextureRegionDrawable(TextureRegion(btnTexture)),
            null,
            hudFont
        )
        val interactBtnStyle = TextButton.TextButtonStyle(
            TextureRegionDrawable(TextureRegion(interactBtnTexture)),
            TextureRegionDrawable(TextureRegion(interactBtnTexture)),
            null,
            hudFont
        )

        pauseButton = TextButton("PAUSE", rectBtnStyle).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    togglePause(true)
                }
            })
        }

        saveButton = TextButton("SIMPAN", rectBtnStyle).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    serviceSystem.saveCurrentProgress()
                    logLabel.setText(serviceSystem.lastStatusMessage)
                }
            })
        }

        manageButton = TextButton("KELOLA", rectBtnStyle).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    if (!isPaused) {
                        toggleManagementPanel()
                    }
                }
            })
        }

        interactButton = TextButton("AKSI", interactBtnStyle).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    if (!isManagementOpen && !isPaused) {
                        triggerInteraction()
                    }
                }
            })
        }

        val infoPanel = Table().apply {
            background = TextureRegionDrawable(TextureRegion(panelTexture))
            pad(10f)
            add(clockAndLevelLabel).left().row()
            add(economyLabel).left().padTop(2f).row()
            add(activeJobLabel).left().padTop(2f).row()
            add(queueLabel).left().padTop(2f).row()
        }

        val topRightControls = Table().apply {
            add(manageButton).size(112f, 52f).padRight(8f)
            add(saveButton).size(112f, 52f).padRight(8f)
            add(pauseButton).size(104f, 52f)
        }

        val rootTable = Table().apply {
            setFillParent(true)
            pad(16f)
        }

        rootTable.add(infoPanel).left().top().expandX()
        rootTable.add(topRightControls).right().top().row()
        rootTable.add(targetPromptLabel).center().colspan(2).expand().row()

        val logPanel = Table().apply {
            background = TextureRegionDrawable(TextureRegion(panelTexture))
            pad(8f)
            add(logLabel).left()
        }
        rootTable.add(logPanel).left().colspan(2).padBottom(8f).row()

        val bottomBar = Table()
        bottomBar.add(touchpad).size(180f, 180f).left().bottom().expandX()
        bottomBar.add(interactButton).size(110f, 110f).right().bottom()
        rootTable.add(bottomBar).fillX().colspan(2).bottom()

        hudStage.addActor(rootTable)

        managementContentTable = Table()
        managementOverlay = buildManagementOverlay(rectBtnStyle, labelStyle, promptStyle).apply {
            isVisible = false
        }
        hudStage.addActor(managementOverlay)

        pauseOverlay = buildPauseOverlay(rectBtnStyle, promptStyle).apply {
            isVisible = false
        }
        hudStage.addActor(pauseOverlay)

        refreshHudText()

        val lookProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (isManagementOpen || isPaused) return false
                val stageCoords = hudStage.screenToStageCoordinates(Vector2(screenX.toFloat(), screenY.toFloat()))
                val hitActor = hudStage.hit(stageCoords.x, stageCoords.y, true)
                val uiConsumed = hitActor != null && (
                    hitActor === touchpad ||
                        hitActor.isDescendantOf(touchpad) ||
                        hitActor === pauseButton ||
                        hitActor === saveButton ||
                        hitActor === manageButton ||
                        hitActor === interactButton
                    )
                playerController.handleTouchLook(
                    screenX = screenX,
                    screenY = screenY,
                    pointer = pointer,
                    isTouchDown = true,
                    isTouchDragged = false,
                    uiConsumed = uiConsumed
                )
                return false
            }

            override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
                if (isManagementOpen || isPaused) return false
                playerController.handleTouchLook(
                    screenX = screenX,
                    screenY = screenY,
                    pointer = pointer,
                    isTouchDown = false,
                    isTouchDragged = true,
                    uiConsumed = false
                )
                return false
            }

            override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                playerController.releaseTouchLook(pointer)
                return false
            }

            override fun keyDown(keycode: Int): Boolean {
                if (keycode == Input.Keys.ESCAPE) {
                    togglePause(!isPaused)
                    return true
                }
                if (!isPaused && (keycode == Input.Keys.TAB || keycode == Input.Keys.M)) {
                    toggleManagementPanel()
                    return true
                }
                if (!isManagementOpen && !isPaused && (keycode == Input.Keys.E || keycode == Input.Keys.SPACE)) {
                    triggerInteraction()
                    return true
                }
                return false
            }
        }

        Gdx.input.inputProcessor = InputMultiplexer(hudStage, lookProcessor)
    }

    private fun buildPauseOverlay(
        btnStyle: TextButton.TextButtonStyle,
        titleStyle: Label.LabelStyle
    ): Table {
        val container = Table().apply {
            setFillParent(true)
        }
        val card = Table().apply {
            background = TextureRegionDrawable(TextureRegion(modalBgTexture))
            pad(24f)
        }
        card.add(Label("GAME DIJEDA (PAUSE)", titleStyle)).padBottom(16f).row()

        card.add(
            TextButton("LANJUTKAN MAIN", btnStyle).apply {
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                        togglePause(false)
                    }
                })
            }
        ).width(300f).height(52f).padBottom(10f).row()

        card.add(
            TextButton("SIMPAN SEKARANG", btnStyle).apply {
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                        serviceSystem.saveCurrentProgress()
                        logLabel.setText(serviceSystem.lastStatusMessage)
                    }
                })
            }
        ).width(300f).height(52f).padBottom(10f).row()

        card.add(
            TextButton("KEMBALI KE MAIN MENU", btnStyle).apply {
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                        serviceSystem.saveCurrentProgress()
                        game.setScreen(MainMenuScreen(game, lookSensitivity))
                    }
                })
            }
        ).width(300f).height(52f).row()

        container.add(card)
        return container
    }

    private fun buildManagementOverlay(
        btnStyle: TextButton.TextButtonStyle,
        labelStyle: Label.LabelStyle,
        titleStyle: Label.LabelStyle
    ): Table {
        val container = Table().apply {
            setFillParent(true)
            pad(24f)
        }

        val card = Table().apply {
            background = TextureRegionDrawable(TextureRegion(modalBgTexture))
            pad(16f)
        }

        val header = Table()
        header.add(Label("PUSAT BENGKEL, KOTA, CERITA & QUEST", titleStyle)).left().expandX()
        header.add(
            TextButton("TUTUP", btnStyle).apply {
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                        toggleManagementPanel(forceOpen = false)
                    }
                })
            }
        ).size(106f, 44f).right()

        val tabBar = Table().apply {
            padTop(8f)
            padBottom(10f)
        }

        fun addTabBtn(text: String, tab: ManagementTab, width: Float) {
            tabBar.add(
                TextButton(text, btnStyle).apply {
                    addListener(object : ChangeListener() {
                        override fun changed(event: ChangeEvent?, actor: Actor?) {
                            currentTab = tab
                            rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                        }
                    })
                }
            ).size(width, 44f).padRight(6f)
        }

        addTabBtn("CERITA & QUEST", ManagementTab.STORY_QUEST, 175f)
        addTabBtn("LOKASI KOTA", ManagementTab.WORLD_MAP, 155f)
        addTabBtn("KEUANGAN", ManagementTab.FINANCE, 150f)
        addTabBtn("UPGRADE & ALAT", ManagementTab.UPGRADES, 175f)
        addTabBtn("KARYAWAN", ManagementTab.EMPLOYEES, 150f)

        card.add(header).fillX().row()
        card.add(tabBar).left().row()
        card.add(managementContentTable).expand().fill().top().left()

        container.add(card).expand().fill()
        rebuildManagementContent(btnStyle, labelStyle, titleStyle)
        return container
    }

    private fun rebuildManagementContent(
        btnStyle: TextButton.TextButtonStyle,
        labelStyle: Label.LabelStyle,
        titleStyle: Label.LabelStyle
    ) {
        managementContentTable.clearChildren()

        when (currentTab) {
            ManagementTab.WORLD_MAP -> {
                managementContentTable.add(
                    Label("Lokasi Saat Ini: ${currentLocation.displayName} — Pilih area untuk berpindah cepat:", titleStyle)
                ).left().padBottom(10f).row()

                for (loc in CityLocation.entries) {
                    managementContentTable.add(
                        TextButton("Pergi ke ${loc.displayName}", btnStyle).apply {
                            addListener(object : ChangeListener() {
                                override fun changed(event: ChangeEvent?, actor: Actor?) {
                                    currentLocation = loc
                                    playerController.teleportTo(loc.spawnX, loc.spawnZ, loc.spawnYaw)
                                    logLabel.setText("Berpindah ke ${loc.displayName}.")
                                    toggleManagementPanel(forceOpen = false)
                                }
                            })
                        }
                    ).size(420f, 44f).left().padBottom(7f).row()
                }
            }

            ManagementTab.STORY_QUEST -> {
                val chapter = serviceSystem.story.currentChapter
                val node = serviceSystem.story.getCurrentNode()
                val relText = NpcId.entries.joinToString(" | ") {
                    "${it.displayName}:${serviceSystem.story.getRelation(it)}"
                }

                managementContentTable.add(Label("${chapter.title} — ${chapter.summary}", titleStyle)).left().padBottom(4f).row()
                managementContentTable.add(Label("Relasi NPC: $relText", labelStyle)).left().padBottom(6f).row()

                serviceSystem.story.endingTitle?.let { ending ->
                    managementContentTable.add(Label(ending, titleStyle)).left().padBottom(6f).row()
                }

                if (serviceSystem.story.isFinished) {
                    managementContentTable.add(
                        Label("Cerita utama selesai. Teruskan mengembangkan bengkelmu, Raka!", labelStyle)
                    ).left().padBottom(8f).row()
                } else {
                    managementContentTable.add(Label("${node.speaker}: \"${node.line}\"", labelStyle)).left().padBottom(8f).row()
                }

                val choiceRow = Table()
                if (!serviceSystem.story.isFinished) node.choices.forEach { ch ->
                    choiceRow.add(
                        TextButton(ch.label, btnStyle).apply {
                            addListener(object : ChangeListener() {
                                override fun changed(event: ChangeEvent?, actor: Actor?) {
                                    serviceSystem.chooseStoryDialogue(ch.id)
                                    logLabel.setText(serviceSystem.lastStatusMessage)
                                    rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                                }
                            })
                        }
                    ).size(470f, 44f).padRight(8f)
                }
                managementContentTable.add(choiceRow).left().padBottom(10f).row()

                managementContentTable.add(Label("DAFTAR QUEST (MAIN & SIDE):", titleStyle)).left().padBottom(6f).row()
                serviceSystem.quests.getAllQuests().forEach { q ->
                    val prefix = if (q.definition.category == QuestCategory.MAIN_QUEST) "[MAIN]" else "[SIDE]"
                    val line = "$prefix ${q.definition.title} (${q.status.name}) - ${q.currentValue}/${q.definition.targetValue} | Hadiah: Rp${q.definition.reward.money} + ${q.definition.reward.xp} XP"
                    managementContentTable.add(Label(line, labelStyle)).left().padBottom(4f).row()
                }
            }

            ManagementTab.FINANCE -> {
                val eco = serviceSystem.economy
                val dailyElec = eco.baseElectricityCost + (serviceSystem.progression.getOwnedUpgrades().size * 12_000)
                val dailySalary = serviceSystem.employees.getTotalDailySalaries()

                managementContentTable.add(
                    Label("Kas: Rp${eco.cash} | Tabungan: Rp${eco.savings} | Sisa Utang Ayah: Rp${eco.debt}", titleStyle)
                ).left().padBottom(8f).row()

                managementContentTable.add(
                    Label("Biaya Harian -> Sewa: Rp${eco.dailyRentCost} | Listrik: Rp$dailyElec | Gaji: Rp$dailySalary | Tunggakan: Rp${eco.unpaidBills}", labelStyle)
                ).left().padBottom(12f).row()

                val actionsRow1 = Table()
                actionsRow1.add(
                    TextButton("Setor Tabungan (+100rb)", btnStyle).apply {
                        addListener(object : ChangeListener() {
                            override fun changed(event: ChangeEvent?, actor: Actor?) {
                                serviceSystem.depositSavings(100_000)
                                logLabel.setText(serviceSystem.lastStatusMessage)
                                rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                            }
                        })
                    }
                ).size(245f, 48f).padRight(8f)

                actionsRow1.add(
                    TextButton("Tarik Tabungan (-100rb)", btnStyle).apply {
                        addListener(object : ChangeListener() {
                            override fun changed(event: ChangeEvent?, actor: Actor?) {
                                serviceSystem.withdrawSavings(100_000)
                                logLabel.setText(serviceSystem.lastStatusMessage)
                                rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                            }
                        })
                    }
                ).size(245f, 48f).padRight(8f)

                actionsRow1.add(
                    TextButton("Cicil Utang (-250rb)", btnStyle).apply {
                        addListener(object : ChangeListener() {
                            override fun changed(event: ChangeEvent?, actor: Actor?) {
                                serviceSystem.payDebtInstallment(250_000)
                                logLabel.setText(serviceSystem.lastStatusMessage)
                                rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                            }
                        })
                    }
                ).size(235f, 48f)

                managementContentTable.add(actionsRow1).left().padBottom(10f).row()

                val actionsRow2 = Table()
                actionsRow2.add(
                    TextButton("Bayar Tunggakan Tagihan", btnStyle).apply {
                        addListener(object : ChangeListener() {
                            override fun changed(event: ChangeEvent?, actor: Actor?) {
                                serviceSystem.payOverdueBills()
                                logLabel.setText(serviceSystem.lastStatusMessage)
                                rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                            }
                        })
                    }
                ).size(255f, 48f).padRight(8f)

                actionsRow2.add(
                    TextButton("Istirahat Sampai Besok Pagi", btnStyle).apply {
                        addListener(object : ChangeListener() {
                            override fun changed(event: ChangeEvent?, actor: Actor?) {
                                serviceSystem.restUntilNextMorning()
                                logLabel.setText(serviceSystem.lastStatusMessage)
                                rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                            }
                        })
                    }
                ).size(285f, 48f)

                managementContentTable.add(actionsRow2).left().padBottom(12f).row()

                val report = eco.lastReport
                val reportText = if (report == null) {
                    "Rekap Harian: Belum ada pergantian hari."
                } else {
                    "Rekap Hari ${report.dayNumber}: Pendapatan Rp${report.revenue} | Pengeluaran Rp${report.totalExpense} | Laba Bersih Rp${report.netProfit}"
                }
                managementContentTable.add(Label(reportText, labelStyle)).left()
            }

            ManagementTab.UPGRADES -> {
                val prog = serviceSystem.progression
                val speedPct = (prog.getTotalSpeedMultiplier() * 100f).roundToInt() / 100f
                managementContentTable.add(
                    Label(
                        "Level Bengkel: Lv.${prog.workshopLevel} | Level Raka: Lv.${prog.mechanicLevel} (${prog.mechanicXp}/${prog.xpForNextLevel} XP) | Kecepatan Kerja: ${speedPct}x",
                        titleStyle
                    )
                ).left().padBottom(8f).row()

                managementContentTable.add(
                    TextButton("Upgrade Bangunan Bengkel (Rp${prog.workshopUpgradeCost} | Min Rep ${prog.workshopLevel * 15})", btnStyle).apply {
                        addListener(object : ChangeListener() {
                            override fun changed(event: ChangeEvent?, actor: Actor?) {
                                serviceSystem.upgradeWorkshopLevel()
                                logLabel.setText(serviceSystem.lastStatusMessage)
                                rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                            }
                        })
                    }
                ).size(620f, 46f).left().padBottom(8f).row()

                for (upgrade in WorkshopUpgradeType.entries) {
                    val owned = prog.hasUpgrade(upgrade)
                    val row = Table()
                    val desc = "${upgrade.displayName} (+${(upgrade.speedBonusRatio * 100).toInt()}% Speed | Min Bengkel Lv.${upgrade.minWorkshopLevel})"
                    row.add(Label(desc, labelStyle)).width(560f).left()

                    val buttonLabel = if (owned) "TERPASANG" else "Beli Rp${upgrade.cost}"
                    row.add(
                        TextButton(buttonLabel, btnStyle).apply {
                            addListener(object : ChangeListener() {
                                override fun changed(event: ChangeEvent?, actor: Actor?) {
                                    serviceSystem.buyEquipmentUpgrade(upgrade)
                                    logLabel.setText(serviceSystem.lastStatusMessage)
                                    rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                                }
                            })
                        }
                    ).size(200f, 42f)

                    managementContentTable.add(row).left().padBottom(6f).row()
                }
            }

            ManagementTab.EMPLOYEES -> {
                val hiredCount = serviceSystem.employees.getHiredEmployees().size
                val maxSlot = serviceSystem.progression.workshopLevel
                managementContentTable.add(
                    Label("Slot Karyawan Aktif: $hiredCount / $maxSlot (Upgrade Level Bengkel untuk menambah slot)", titleStyle)
                ).left().padBottom(10f).row()

                for (emp in serviceSystem.employees.getAllCandidates()) {
                    val row = Table()
                    val statusInfo = if (emp.hired) {
                        "${emp.name} (${emp.specialty.displayName}) - Skill Lv.${emp.skillLevel} | Gaji Rp${emp.dailySalary}/hari"
                    } else {
                        "${emp.name} (${emp.specialty.displayName}) - Belum Direkrut | Gaji Rp${emp.dailySalary}/hari"
                    }
                    row.add(Label(statusInfo, labelStyle)).width(620f).left()

                    if (!emp.hired) {
                        row.add(
                            TextButton("Rekrut (Rp${emp.dailySalary})", btnStyle).apply {
                                addListener(object : ChangeListener() {
                                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                                        serviceSystem.hireMechanic(emp.id)
                                        logLabel.setText(serviceSystem.lastStatusMessage)
                                        rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                                    }
                                })
                            }
                        ).size(220f, 44f)
                    } else {
                        row.add(
                            TextButton("Latih Skill (Rp${emp.trainingCost})", btnStyle).apply {
                                addListener(object : ChangeListener() {
                                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                                        serviceSystem.trainMechanic(emp.id)
                                        logLabel.setText(serviceSystem.lastStatusMessage)
                                        rebuildManagementContent(btnStyle, labelStyle, titleStyle)
                                    }
                                })
                            }
                        ).size(240f, 44f)
                    }

                    managementContentTable.add(row).left().padBottom(8f).row()
                }
            }
        }
    }

    private fun togglePause(pause: Boolean) {
        isPaused = pause
        pauseOverlay.isVisible = isPaused
        if (isPaused) {
            isManagementOpen = false
            managementOverlay.isVisible = false
        }
    }

    private fun toggleManagementPanel(forceOpen: Boolean? = null) {
        isManagementOpen = forceOpen ?: !isManagementOpen
        managementOverlay.isVisible = isManagementOpen
        if (isManagementOpen) {
            val rectBtnStyle = TextButton.TextButtonStyle(
                TextureRegionDrawable(TextureRegion(btnTexture)),
                TextureRegionDrawable(TextureRegion(btnTexture)),
                null,
                hudFont
            )
            rebuildManagementContent(
                rectBtnStyle,
                Label.LabelStyle(hudFont, Color.WHITE),
                Label.LabelStyle(hudFont, Color(1f, 0.86f, 0.35f, 1f))
            )
        }
    }

    private fun triggerInteraction() {
        val message = interactionSystem.interactWithFocused()
        logLabel.setText(message)
        refreshHudText()
    }

    private fun refreshHudText() {
        val prog = serviceSystem.progression
        val eco = serviceSystem.economy
        clockAndLevelLabel.setText(
            "${serviceSystem.dayCycle.getFormattedClock()} | ${currentLocation.displayName} | Bengkel Lv.${prog.workshopLevel} | Raka Lv.${prog.mechanicLevel} | Rep: ${prog.reputation}"
        )

        economyLabel.setText(
            "Kas: Rp${eco.cash} | Tabungan: Rp${eco.savings} | Utang: Rp${eco.debt} | Sparepart: ${serviceSystem.partsStock} | Karyawan: ${serviceSystem.employees.getHiredEmployees().size}/${prog.workshopLevel}"
        )

        val active = serviceSystem.activeOrder
        activeJobLabel.setText(
            if (active == null) {
                "Area Servis: Kosong (Arahkan ke kendaraan & tekan AKSI)"
            } else {
                val pct = (active.progressRatio * 100f).toInt()
                val statusText = when (active.status) {
                    ServiceTaskStatus.WAITING_IN_QUEUE -> "Menunggu"
                    ServiceTaskStatus.IN_SERVICE -> "Dikerjakan ($pct%)"
                    ServiceTaskStatus.READY_FOR_PICKUP -> "Siap Bayar (+Rp${active.totalPrice})"
                }
                "Servis: ${active.vehicleModel} (${active.requestedService.displayName} - ${active.severity.label}) - $statusText"
            }
        )

        val queueSummary = if (serviceSystem.queue.isEmpty()) {
            "Antrean (0): Kosong"
        } else {
            val preview = serviceSystem.queue.take(3).joinToString(" | ") {
                "${it.customerName}:${it.requestedService.displayName}(${it.patience.toInt()}%)"
            }
            "Antrean (${serviceSystem.queue.size}): $preview"
        }
        queueLabel.setText(queueSummary)

        val focused = interactionSystem.focusedTarget
        if (focused != null && !isManagementOpen && !isPaused) {
            val actionHint = when (focused.kind) {
                InteractableKind.SERVICE_VEHICLE -> {
                    when (active?.status) {
                        null -> "Mulai Servis"
                        ServiceTaskStatus.IN_SERVICE -> "Kerjakan (+)"
                        ServiceTaskStatus.READY_FOR_PICKUP -> "Terima Bayaran"
                        else -> "Interaksi"
                    }
                }
                InteractableKind.WORKBENCH,
                InteractableKind.COMPRESSOR -> "Percepat Servis"
                InteractableKind.PARTS_RACK -> "Restok Sparepart"
            }
            targetPromptLabel.setText("[ ${focused.label} - $actionHint ]")
        } else {
            targetPromptLabel.setText(if (isManagementOpen || isPaused) "" else "+")
        }
    }

    private fun createSolidTexture(color: Color): Texture {
        val pixmap = Pixmap(4, 4, Pixmap.Format.RGBA8888).apply {
            setColor(color)
            fill()
        }
        return Texture(pixmap).also { pixmap.dispose() }
    }

    private fun createCircleTexture(size: Int, color: Color): Texture {
        val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
            setColor(Color.CLEAR)
            fill()
            setColor(color)
            val radius = size / 2f
            fillCircle((size / 2), (size / 2), (radius - 2f).toInt())
        }
        return Texture(pixmap).also { pixmap.dispose() }
    }

        override fun render(delta: Float) {
        val clampedDelta = delta.coerceAtMost(0.05f)

        try {
            if (!isPaused) {
                physicsWorld.step(clampedDelta)
                if (!isManagementOpen) {
                    playerController.update(clampedDelta, touchpad)
                }
                serviceSystem.update(clampedDelta)
                interactionSystem.update()
            }

            val activeOrder = serviceSystem.activeOrder
            val beaconColor = activeOrder?.requestedService?.indicatorColor ?: Color(0.25f, 0.75f, 0.95f, 1f)
            val readyForPickup = activeOrder?.status == ServiceTaskStatus.READY_FOR_PICKUP
            world3D.updateVisualState(
                delta = clampedDelta,
                hourOfDay = serviceSystem.dayCycle.hourOfDay,
                beaconColor = beaconColor,
                readyForPickup = readyForPickup
            )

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
            logLabel.setText("Error: ${t.javaClass.simpleName}: ${t.message ?: "tanpa pesan"}")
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

    override fun dispose() {
        serviceSystem.saveCurrentProgress()
        playerController.dispose()
        hudStage.dispose()
        hudFont.dispose()
        padBgTexture.dispose()
        padKnobTexture.dispose()
        btnTexture.dispose()
        interactBtnTexture.dispose()
        panelTexture.dispose()
        modalBgTexture.dispose()
        modelBatch.dispose()
        world3D.dispose()
        physicsWorld.dispose()
    }
}
