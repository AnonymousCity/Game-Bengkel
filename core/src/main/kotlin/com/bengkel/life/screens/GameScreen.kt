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
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.FrameBuffer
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
import com.badlogic.gdx.scenes.scene2d.ui.Container
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Slider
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
import com.bengkel.life.progress.WorkshopFacilityUpgrade
import com.bengkel.life.progress.WorkshopUpgradeType
import com.bengkel.life.quest.QuestCategory
import com.bengkel.life.quest.QuestStage
import com.bengkel.life.quest.QuestTalkResult
import com.bengkel.life.story.NpcId
import com.bengkel.life.audio.MusicManager
import com.bengkel.life.ui.GameFont
import com.bengkel.life.ui.GameSettings
import com.bengkel.life.ui.HudCustomization
import com.bengkel.life.ui.HudElementId
import com.bengkel.life.ui.HudLayout
import com.bengkel.life.ui.HudPlacement
import com.bengkel.life.ui.HudSettingsStore
import com.bengkel.life.ui.ToastState
import com.bengkel.life.ui.fmtRp
import com.bengkel.life.world.CityLocation
import com.bengkel.life.world.InteractableKind
import com.bengkel.life.world.WorkshopWorld3D
import com.bengkel.life.workshop.CustomerPhase
import com.bengkel.life.workshop.ServiceTaskStatus
import com.bengkel.life.workshop.DEBT_STEP
import com.bengkel.life.workshop.PROMO_COST
import com.bengkel.life.workshop.SUPPLIER_BIG_COST
import com.bengkel.life.workshop.SUPPLIER_SMALL_COST
import com.bengkel.life.workshop.WorkshopServiceSystem
import com.bengkel.life.economy.EconomySystem
import com.bengkel.life.survival.WartegItem
import com.bengkel.life.survival.WartegPurchaseStatus
import kotlin.math.roundToInt

class GameScreen(
    private val game: BengkelGame,
    resetNewGame: Boolean = false,
    private var lookSensitivity: Float = 0.22f
) : ScreenAdapter() {

    private enum class ManagementTab { FINANCE, UPGRADES, EMPLOYEES, STORY_QUEST, WORLD_MAP }
    private enum class PhoneApp { BERITA, MEDSOS, REKRUT, TELEPON, BANK, PETA, UPGRADE, ATUR }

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

    // Cache tekstur/drawable tema: dibuat sekali, dipakai ulang semua panel.
    // Sebelumnya roundedDrawable()/solid() membuat tekstur GPU baru tiap
    // rebuild panel (bocor + alokasi). Kini kunci warna+radius -> cache.
    private val textureCache = mutableMapOf<String, Texture>()
    private val drawableCache = mutableMapOf<String, NinePatchDrawable>()

    private fun colorKey(c: Color): String =
        "${(c.r * 255).toInt()},${(c.g * 255).toInt()},${(c.b * 255).toInt()},${(c.a * 255).toInt()}"

    private fun darken(c: Color, f: Float): Color =
        Color(c.r * f, c.g * f, c.b * f, c.a)

    private fun lighten(c: Color, f: Float): Color = Color(
        c.r + (1f - c.r) * f, c.g + (1f - c.g) * f, c.b + (1f - c.b) * f, c.a
    )

    private fun cachedTexture(key: String, make: () -> Texture): Texture =
        textureCache.getOrPut(key) { make().also { textures.add(it) } }

    private fun solid(color: Color): Texture = cachedTexture("s" + colorKey(color)) {
        val pixmap = Pixmap(4, 4, Pixmap.Format.RGBA8888).apply { setColor(color); fill() }
        Texture(pixmap).also { pixmap.dispose() }
    }

    private fun circle(size: Int, color: Color): Texture =
        cachedTexture("c$size:" + colorKey(color)) {
            val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
                setColor(Color.CLEAR); fill()
                // Cincin aksen terang di tepi + isi warna: tombol bundar modern.
                setColor(lighten(color, 0.35f))
                fillCircle(size / 2, size / 2, size / 2 - 2)
                setColor(color)
                fillCircle(size / 2, size / 2, size / 2 - 7)
            }
            Texture(pixmap).also { pixmap.dispose() }
        }

    /** Garis tebal berujung bulat pada pixmap (stempel lingkaran). */
    private fun thickLine(
        pixmap: Pixmap, x1: Float, y1: Float, x2: Float, y2: Float,
        radius: Float, color: Color
    ) {
        pixmap.setColor(color)
        val steps = maxOf(2, (kotlin.math.hypot(x2 - x1, y2 - y1) / 2f).toInt())
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            pixmap.fillCircle(
                (x1 + (x2 - x1) * t).toInt(), (y1 + (y2 - y1) * t).toInt(),
                radius.toInt().coerceAtLeast(1)
            )
        }
    }

    /**
     * Tombol bulat semi-transparan berikon gambar original (digambar
     * prosedural, bukan menyalin ikon game lain): kind 0 = kunci
     * inggris putih untuk AKSI, kind 1 = orang berlari putih untuk
     * LARI. Tanpa teks, sesuai koreksi pengguna 14.1.1.
     */
    private fun iconCircle(size: Int, color: Color, kind: Int): Texture =
        cachedTexture("ic$kind-$size:" + colorKey(color)) {
            val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888)
            pixmap.blending = Pixmap.Blending.None
            pixmap.setColor(Color.CLEAR); pixmap.fill()
            pixmap.setColor(lighten(color, 0.35f))
            pixmap.fillCircle(size / 2, size / 2, size / 2 - 2)
            pixmap.setColor(color)
            pixmap.fillCircle(size / 2, size / 2, size / 2 - 7)
            // Koordinat ikon dirancang di kanvas 120, diskalakan ke size.
            val s = size / 120f
            fun x(v: Float) = v * s
            val white = Color(1f, 1f, 1f, 0.96f)
            if (kind == 0) {
                // Kunci inggris miring: gagang + kepala rahang terbuka.
                thickLine(pixmap, x(42f), x(80f), x(74f), x(48f), x(8f), white)
                pixmap.setColor(white)
                pixmap.fillCircle(x(40f).toInt(), x(82f).toInt(), x(10f).toInt())
                pixmap.fillCircle(x(84f).toInt(), x(36f).toInt(), x(19f).toInt())
                // Lubang + celah rahang dipotong warna latar tombol.
                pixmap.setColor(color)
                pixmap.fillCircle(x(86f).toInt(), x(34f).toInt(), x(10.5f).toInt())
                pixmap.fillTriangle(
                    x(84f).toInt(), x(36f).toInt(),
                    x(94f).toInt(), x(2f).toInt(),
                    x(122f).toInt(), x(28f).toInt()
                )
            } else {
                // Orang berlari menghadap kanan + garis gerak di belakang.
                val streak = Color(1f, 1f, 1f, 0.85f)
                thickLine(pixmap, x(12f), x(46f), x(32f), x(46f), x(3.5f), streak)
                thickLine(pixmap, x(8f), x(62f), x(27f), x(62f), x(3.5f), streak)
                thickLine(pixmap, x(14f), x(78f), x(31f), x(78f), x(3.5f), streak)
                // Kaki belakang menjulur ke belakang, kaki depan melangkah.
                thickLine(pixmap, x(57f), x(63f), x(41f), x(79f), x(7f), white)
                thickLine(pixmap, x(41f), x(79f), x(27f), x(93f), x(6.5f), white)
                thickLine(pixmap, x(57f), x(63f), x(77f), x(74f), x(7f), white)
                thickLine(pixmap, x(77f), x(74f), x(73f), x(96f), x(6.5f), white)
                thickLine(pixmap, x(73f), x(97f), x(86f), x(97f), x(5f), white)
                // Badan condong ke depan.
                thickLine(pixmap, x(70f), x(39f), x(57f), x(63f), x(8.5f), white)
                // Lengan belakang dan depan menekuk berlawanan kaki.
                thickLine(pixmap, x(67f), x(47f), x(51f), x(57f), x(6f), white)
                thickLine(pixmap, x(51f), x(57f), x(59f), x(70f), x(5.5f), white)
                thickLine(pixmap, x(67f), x(47f), x(85f), x(55f), x(6f), white)
                thickLine(pixmap, x(85f), x(55f), x(77f), x(69f), x(5.5f), white)
                // Kepala.
                pixmap.setColor(white)
                pixmap.fillCircle(x(79f).toInt(), x(27f).toInt(), x(10f).toInt())
            }
            // Klip: potongan rahang tidak boleh meluber keluar lingkaran.
            pixmap.setColor(Color.CLEAR)
            val center = size / 2f
            val maxR = center - 2f
            for (py in 0 until size) for (px in 0 until size) {
                val dx = px + 0.5f - center
                val dy = py + 0.5f - center
                if (dx * dx + dy * dy > maxR * maxR) pixmap.drawPixel(px, py)
            }
            Texture(pixmap).also { pixmap.dispose() }
        }

    /** Isi persegi membulat pada pixmap (untuk kartu gradasi + border). */
    private fun fillRoundedRect(pixmap: Pixmap, x: Int, y: Int, w: Int, h: Int, r: Int) {
        val rr = r.coerceAtMost(minOf(w, h) / 2)
        pixmap.fillRectangle(x + rr, y, w - rr * 2, h)
        pixmap.fillRectangle(x, y + rr, w, h - rr * 2)
        pixmap.fillCircle(x + rr, y + rr, rr)
        pixmap.fillCircle(x + w - rr, y + rr, rr)
        pixmap.fillCircle(x + rr, y + h - rr, rr)
        pixmap.fillCircle(x + w - rr, y + h - rr, rr)
    }

    /** Tekstur persegi membulat untuk UI textdraw (frame HP, ikon, kartu). */
    private fun rounded(color: Color, radius: Int = 18): Texture =
        cachedTexture("r$radius:" + colorKey(color)) {
            val size = 96
            val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
                setColor(Color.CLEAR); fill()
                setColor(color)
                fillRoundedRect(this, 0, 0, size, size, radius)
            }
            Texture(pixmap).also { pixmap.dispose() }
        }

    /** Wallpaper HP gradasi vertikal. */
    private fun gradient(top: Color, bottom: Color): Texture =
        cachedTexture("g" + colorKey(top) + ">" + colorKey(bottom)) {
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
            Texture(pixmap).also { pixmap.dispose() }
        }

    /** Drawable membulat nine-patch: sudut tidak tertarik saat diperbesar. */
    private fun roundedDrawable(color: Color, radius: Int = 18): NinePatchDrawable =
        drawableCache.getOrPut("rd$radius:" + colorKey(color)) {
            val size = radius * 2 + 8
            val pixmap = Pixmap(size, size, Pixmap.Format.RGBA8888).apply {
                setColor(Color.CLEAR); fill()
                setColor(color)
                fillRoundedRect(this, 0, 0, size, size, radius)
            }
            val tex = Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
            NinePatchDrawable(NinePatch(tex, radius, radius, radius, radius)).apply {
                minWidth = radius * 2f
                minHeight = radius * 2f
            }
        }

    /** Bingkai garis membulat saja (tengah transparan): penanda elemen Atur HUD. */
    private fun outlineDrawable(color: Color, radius: Int = 14, thickness: Float = 3f): NinePatchDrawable =
        drawableCache.getOrPut("ol$radius:$thickness:" + colorKey(color)) {
            val size = 96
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
                    if (dist <= 0f && dist > -thickness) {
                        pixmap.setColor(color)
                        pixmap.drawPixel(x, y)
                    }
                }
            }
            val tex = Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
            NinePatchDrawable(NinePatch(tex, radius, radius, radius, radius)).apply {
                minWidth = radius * 2f
                minHeight = radius * 2f
            }
        }

    /**
     * Kartu/tombol modern: gradasi vertikal (atau horizontal) membulat
     * dengan garis tepi tipis. Nine-patch di-cache per kombinasi warna.
     */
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
            val tex = Texture(pixmap).also { pixmap.dispose(); textures.add(it) }
            // Split nine-patch di radius: sudut utuh, tengah gradasi meregang.
            // minWidth/Height wajib kecil: bawaan nine-patch = ukuran tekstur
            // penuh (128) sehingga band header/chip jadi raksasa.
            NinePatchDrawable(NinePatch(tex, radius, radius, radius, radius)).apply {
                minWidth = radius * 2f
                minHeight = radius * 2f
            }
        }
    }

    private val panelTex = solid(Color(0.05f, 0.07f, 0.10f, 0.78f))
    private val modalTex = solid(Color(0.08f, 0.11f, 0.16f, 0.97f))
    private val phoneTex = solid(Color(0.10f, 0.12f, 0.18f, 0.99f))
    private val slotTex = solid(Color(0.16f, 0.20f, 0.27f, 0.95f))
    private val slotSelTex = solid(Color(0.85f, 0.50f, 0.10f, 0.98f))

    // ---- Tema dialog modern v8 (satu set drawable, semua panel) ----
    // Kartu gradasi gelap membulat + border teal redup.
    private val themeCard = gradientRoundedDrawable(
        Color(0.11f, 0.15f, 0.22f, 0.98f), Color(0.05f, 0.07f, 0.11f, 0.98f),
        Color(0.20f, 0.55f, 0.58f, 0.85f), 22
    )
    // Kartu dalam (baris toko, rekap, detail): sedikit lebih terang.
    private val themeCardAlt = gradientRoundedDrawable(
        Color(0.16f, 0.21f, 0.30f, 0.97f), Color(0.09f, 0.12f, 0.18f, 0.97f),
        Color(0.28f, 0.38f, 0.50f, 0.80f), 16
    )
    // Band header: gradasi horizontal oranye gelap -> teal gelap.
    private val themeHeader = gradientRoundedDrawable(
        Color(0.42f, 0.22f, 0.07f, 0.98f), Color(0.06f, 0.24f, 0.28f, 0.98f),
        Color(0.95f, 0.55f, 0.15f, 0.90f), 16, horizontal = true
    )
    private val themeShadow = roundedDrawable(Color(0f, 0f, 0f, 0.38f), 22)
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
    private val dimDrawable = TextureRegionDrawable(
        TextureRegion(solid(Color(0f, 0f, 0f, 0.48f)))
    )
    private val dimSoftDrawable = TextureRegionDrawable(
        TextureRegion(solid(Color(0f, 0f, 0f, 0.35f)))
    )
    private val infoCardDrawable = gradientRoundedDrawable(
        Color(0.10f, 0.14f, 0.20f, 0.80f), Color(0.05f, 0.07f, 0.11f, 0.80f),
        Color(0.20f, 0.55f, 0.58f, 0.70f), 16
    )
    private val toastCardDrawable = gradientRoundedDrawable(
        Color(0.13f, 0.18f, 0.26f, 0.94f), Color(0.06f, 0.09f, 0.14f, 0.94f),
        Color(0.95f, 0.55f, 0.15f, 0.90f), 16
    )
    private val scrollStyle = ScrollPane.ScrollPaneStyle().apply {
        vScroll = roundedDrawable(Color(1f, 1f, 1f, 0.14f), 5)
        vScrollKnob = gradientRoundedDrawable(
            Color(0.14f, 0.62f, 0.66f, 0.95f), Color(0.07f, 0.42f, 0.48f, 0.95f),
            Color(0.45f, 0.88f, 0.90f, 0.95f), 5
        )
    }

    /** Label tombol selalu wrap & di tengah: teks panjang tidak keluar tombol. */
    private fun TextButton.wrapLabel(): TextButton = apply {
        label.setWrap(true)
        label.setAlignment(Align.center)
    }

    private fun btnStyle(
        tex: Texture, font: BitmapFont = btnFont, downTex: Texture = tex
    ) = TextButton.TextButtonStyle(
        TextureRegionDrawable(TextureRegion(tex)),
        TextureRegionDrawable(TextureRegion(downTex)), null, font
    ).apply {
        fontColor = Color.WHITE
        downFontColor = Color(1f, 0.92f, 0.80f, 1f)
    }

    /** Tombol modern: gradasi membulat, keadaan ditekan lebih gelap. */
    private fun themedBtnStyle(base: Color, font: BitmapFont = btnFont): TextButton.TextButtonStyle {
        val up = gradientRoundedDrawable(
            lighten(base, 0.22f), darken(base, 0.82f), lighten(base, 0.45f), 12
        )
        val down = gradientRoundedDrawable(
            darken(base, 0.72f), darken(base, 0.48f), darken(base, 0.85f), 12
        )
        return TextButton.TextButtonStyle(up, down, null, font).apply {
            fontColor = Color.WHITE
            downFontColor = Color(1f, 0.92f, 0.80f, 1f)
        }
    }

    private val styleBlue = themedBtnStyle(Color(0.16f, 0.42f, 0.70f, 0.97f))
    private val styleDark = themedBtnStyle(Color(0.23f, 0.29f, 0.40f, 0.97f))
    private val styleGreen = themedBtnStyle(Color(0.13f, 0.55f, 0.28f, 0.97f))
    private val styleRed = themedBtnStyle(Color(0.68f, 0.20f, 0.16f, 0.97f))
    private val styleOrange = themedBtnStyle(Color(0.88f, 0.48f, 0.10f, 0.97f))
    private val styleTeal = themedBtnStyle(Color(0.10f, 0.52f, 0.56f, 0.97f))
    private val styleOrangeSmall = themedBtnStyle(Color(0.88f, 0.48f, 0.10f, 0.97f), smallFont)
    private val stylePhoneSmall = themedBtnStyle(Color(0.16f, 0.42f, 0.70f, 0.97f), smallFont)
    private val styleSlot = themedBtnStyle(Color(0.20f, 0.26f, 0.36f, 0.97f), smallFont)
    private val styleSlotSel = themedBtnStyle(Color(0.88f, 0.50f, 0.10f, 0.98f), smallFont)
    // 14.1.1: tombol HUD kecil semi-transparan ala referensi pengguna
    // (tata letak original): kotak membulat mungil di kanan atas,
    // tumpukan bulat di kanan bawah, hotbar slot di bawah tengah.
    private val hudIconFont: BitmapFont = GameFont.create(15f)
    private fun hudIconStyle(base: Color) = themedBtnStyle(
        Color(base.r, base.g, base.b, 0.72f), hudIconFont
    )
    private val styleHudOrange = hudIconStyle(Color(0.88f, 0.48f, 0.10f, 1f))
    private val styleHudBlue = hudIconStyle(Color(0.16f, 0.42f, 0.70f, 1f))
    private val styleHudTeal = hudIconStyle(Color(0.10f, 0.52f, 0.56f, 1f))
    private val styleHudDark = hudIconStyle(Color(0.16f, 0.20f, 0.28f, 1f))
    private val styleHudGreen = hudIconStyle(Color(0.13f, 0.55f, 0.28f, 1f))
    private val styleHudRed = hudIconStyle(Color(0.68f, 0.20f, 0.16f, 1f))
    private val styleHudYellow = hudIconStyle(Color(0.78f, 0.58f, 0.08f, 1f))
    private val styleHotbar = hudIconStyle(Color(0.10f, 0.14f, 0.20f, 1f))
    private val styleHotbarFilled = hudIconStyle(Color(0.55f, 0.34f, 0.10f, 1f))

    private val labelStyle = Label.LabelStyle(hudFont, Color.WHITE)
    private val smallStyle = Label.LabelStyle(smallFont, Color(0.88f, 0.92f, 0.97f, 1f))
    private val titleStyle = Label.LabelStyle(titleFont, Color(1f, 0.86f, 0.35f, 1f))
    private val promptStyle = Label.LabelStyle(hudFont, Color(1f, 0.86f, 0.35f, 1f))
    private val greenStyle = Label.LabelStyle(hudFont, Color(0.45f, 0.95f, 0.55f, 1f))
    private val redStyle = Label.LabelStyle(hudFont, Color(1f, 0.55f, 0.45f, 1f))
    private val smallRedStyle = Label.LabelStyle(smallFont, Color(1f, 0.55f, 0.45f, 1f))
    private val toastStyle = Label.LabelStyle(smallFont, Color(1f, 0.90f, 0.55f, 1f))
    private val phoneTitleStyle = Label.LabelStyle(hudFont, Color(1f, 0.90f, 0.55f, 1f))
    private val chipLabelStyle = Label.LabelStyle(smallFont, Color.WHITE)
    private val whiteTitleStyle = Label.LabelStyle(titleFont, Color.WHITE)
    private val notifTextStyle = Label.LabelStyle(smallFont, Color(0.10f, 0.14f, 0.22f, 1f))

    private val touchpad: Touchpad
    private val interactButton: TextButton
    private val sprintButton: TextButton
    private val openCloseButton: TextButton
    private val questButton: TextButton
    private val phoneButton: TextButton
    private val tasButton: TextButton
    private val manageButton: TextButton
    private val pauseButton: TextButton
    private val hotbarTableHud = Table()

    // Atur HUD (14.1.1): layout tersimpan + salinan kerja saat editor
    // terbuka. Elemen digeser lewat handle transparan di atasnya,
    // jadi tombol aslinya tidak pernah memicu aksi selama mengedit.
    private var hudSavedLayout: Map<HudElementId, HudPlacement> = HudSettingsStore.load()
    private var hudEditLayout: MutableMap<HudElementId, HudPlacement> =
        hudSavedLayout.toMutableMap()
    /** Layout yang sedang tampil (tersimpan, salinan editor, atau contoh). */
    private var hudActiveLayout: Map<HudElementId, HudPlacement> = hudSavedLayout
    private var isHudEditOpen = false
    private var hudEditSelected: HudElementId = HudElementId.ACTION
    private val hudElementActors = mutableMapOf<HudElementId, Actor>()
    private val hudEditHandles = mutableMapOf<HudElementId, Table>()
    private val hudEditBackdrop = Table()
    private lateinit var hudEditOverlay: Table
    private val hudEditSelectedLabel = Label("", labelStyle)
    private val hudEditScaleValue = Label("", smallStyle)
    private val hudEditAlphaValue = Label("", smallStyle)
    private lateinit var hudEditScaleSlider: Slider
    private lateinit var hudEditAlphaSlider: Slider
    private var hudEditUpdatingSliders = false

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
    // Style HUD di-cache: refreshHudText tidak mengalokasi LabelStyle baru.
    private val compactYellowStyle = Label.LabelStyle(compactFont, Color(1f, 0.86f, 0.35f, 1f))
    private val compactWhiteStyle = Label.LabelStyle(compactFont, Color(0.88f, 0.92f, 0.97f, 1f))
    private val compactGreenStyle = Label.LabelStyle(compactFont, Color(0.45f, 0.95f, 0.55f, 1f))
    private val compactRedStyle = Label.LabelStyle(compactFont, Color(1f, 0.55f, 0.45f, 1f))
    private val objectiveNormalStyle = Label.LabelStyle(objectiveFont, Color(0.88f, 0.92f, 0.97f, 1f))
    private val objectiveDoneStyle = Label.LabelStyle(objectiveFont, Color(0.55f, 0.90f, 0.60f, 1f))
    private val objectiveUrgentStyle = Label.LabelStyle(objectiveFont, Color(1f, 0.60f, 0.50f, 1f))
    private val phoneIconLabelStyle = Label.LabelStyle(objectiveFont, Color.WHITE)
    private val phoneIconBadgeStyle = Label.LabelStyle(objectiveFont, Color(1f, 0.65f, 0.45f, 1f))
    // Progress bar servis + bubble pelanggan (v10).
    private val serviceProgressPanel = Table()
    private val serviceProgressTitle = Label("", compactWhiteStyle)
    private val serviceProgressDetail = Label("", compactYellowStyle)
    private lateinit var serviceProgressFill: Image
    // Bar EXP bengkel kecil di panel info HUD (v11).
    private val workshopExpFill = Image(
        roundedDrawable(Color(0.95f, 0.60f, 0.16f, 1f), 6)
    ).apply { setOrigin(0f, 0f) }
    // Banner naik level bengkel (v11): tengah-atas, tidak memblokir kontrol.
    private val levelUpPanel = Table()
    private val levelUpTitle = Label("", whiteTitleStyle).apply { setAlignment(Align.center) }
    private val levelUpSub = Label("", smallStyle).apply {
        setWrap(true); setAlignment(Align.center)
    }
    private var levelUpTimer = 0f
    /** Level terakhir yang terlihat refresh; null = load awal (tanpa banner). */
    private var lastKnownWorkshopLevel: Int? = null
    /** Fasilitas menunggu konfirmasi beli di aplikasi Upgrade HP. */
    private var pendingFacility: WorkshopFacilityUpgrade? = null
    private var phoneScrollPane: ScrollPane? = null
    // Ganti nama bengkel di HP > Atur (v11).
    private var editingWorkshopName = false
    private val workshopNameErrorLabel = Label("", smallRedStyle).apply { setWrap(true) }
    private val bubblePanel = Table()
    private val bubbleLabel = Label("", notifTextStyle).apply { setWrap(true) }
    private val lockableButtons = mutableListOf<Actor>()
    private val hotbarButtons = mutableListOf<TextButton>()
    private var wasPlayerLocked = false
    private val bubbleWorldPos = Vector3()
    private val bubbleStagePos = Vector2()
    private val fpsPanel = Table()
    private val fpsLabel = Label("", compactWhiteStyle).apply { setAlignment(Align.center) }
    private val dialogueOverlay: Table
    private val dialogueSpeakerLabel: Label
    private val dialogueTextLabel: Label
    private val dialogueButton: TextButton
    private val dialogueChoiceRow = Table()
    // Dialog quest/cerita v9 (NPC): baris dialog generik di overlay yang sama.
    private var npcDialogueLines: List<String> = emptyList()
    private var npcDialogueIndex: Int = 0
    private var npcDialogueSpeaker: String = ""
    private var storyDialogueNpcId: String? = null
    private var positionSaveTimer: Float = 0f
    private var lastQuestMarkerId: String? = "__unset__"
    // Logo aplikasi v9 (assets/logo), dimuat sekali, di-dispose bersama textures.
    private val logoDrawable: TextureRegionDrawable? by lazy {
        try {
            val file = Gdx.files.internal("logo/bengkel_life_logo_small.png")
            if (file.exists()) {
                val tex = Texture(file).apply {
                    setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                }
                textures.add(tex)
                TextureRegionDrawable(TextureRegion(tex))
            } else null
        } catch (t: Throwable) { null }
    }

    private fun logoImage(size: Float): Image? =
        logoDrawable?.let { Image(it).apply { setSize(size, size) } }

    private val nameOverlay: Table
    private val nameField: TextField
    private val workshopNameField: TextField
    private val nameErrorLabel: Label
    private var isNameOpen = false
    private val pauseContentTable = Table()
    private var pauseShowSettings = false
    private var pauseScrollPane: ScrollPane? = null
    private var pauseSettingsScrollY = 0f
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
    private val wartegOverlay: Table
    private val wartegContentTable = Table()
    private var isWartegOpen = false
    // Panel quest 14.1.1: objective/status/level pindah ke sini, dibuka
    // lewat tombol QUEST tersendiri, tidak menumpuk di kiri atas.
    private val questOverlay: Table
    private var isQuestOpen = false
    private val questInfoLabel = Label("", compactWhiteStyle).apply { setWrap(true) }
    private val darahValueLabel = Label("", compactWhiteStyle).apply { setAlignment(Align.right) }
    private val makanValueLabel = Label("", compactWhiteStyle).apply { setAlignment(Align.right) }
    private val minumValueLabel = Label("", compactWhiteStyle).apply { setAlignment(Align.right) }
    // Bar survival 14.1.0 di panel info HUD.
    private val survivalLabel = Label("", compactWhiteStyle).apply { setWrap(true) }
    private val makanFill = Image(roundedDrawable(Color(0.95f, 0.62f, 0.18f, 1f), 6)).apply { setOrigin(0f, 0f) }
    private val minumFill = Image(roundedDrawable(Color(0.25f, 0.65f, 0.95f, 1f), 6)).apply { setOrigin(0f, 0f) }
    private val darahFill = Image(roundedDrawable(Color(0.90f, 0.28f, 0.32f, 1f), 6)).apply { setOrigin(0f, 0f) }
    private var prevServiceOrderId: Int? = null
    private var prevServiceInService = false
    private var survivalWarnTimer = 0f

    private var currentTab: ManagementTab = ManagementTab.STORY_QUEST
    private var currentPhoneApp: PhoneApp = PhoneApp.BERITA
    private var isManagementOpen = false
    private var isPhoneOpen = false
    private var isInventoryOpen = false
    private var isShopOpen = false
    private var isPaused = false
    private var isDialogueOpen = false
    private var selectedSlot: Int = -1
    /**
     * Feedback aksi terakhir di panel toko/tas/kelola (audit v9.1).
     * Toast HUD ditekan selama overlay terbuka, jadi hasil aksi
     * (termasuk gagal: tas penuh, uang kurang) ditampilkan sebagai
     * baris status di dalam panelnya; dikosongkan tiap panel dibuka.
     */
    private var panelStatusMessage: String = ""
    private var currentLocation: CityLocation = CityLocation.BENGKEL_UTAMA
    private var hudRefreshTimer = 0f
    private var lastWorkshopOpen: Boolean? = null

    // Skala resolusi: render 3D ke framebuffer lebih kecil lalu blit.
    private val blitBatch = SpriteBatch()
    private var frameBuffer: FrameBuffer? = null
    private var fboRegion: TextureRegion? = null
    private var fboFailed = false

    // FPS counter: rata-rata jendela 0,5 detik (update 2x/detik).
    private var fpsFrames = 0
    private var fpsWindowSeconds = 0f

    private val anyOverlayOpen: Boolean
        get() = isManagementOpen || isPhoneOpen || isInventoryOpen || isShopOpen || isWartegOpen || isQuestOpen || isPaused || isDialogueOpen || isNameOpen || isHudEditOpen

    init {
        lookSensitivity = GameSettings.sensitivity
        playerController.lookSensitivity = lookSensitivity
        applyQuality()
        MusicManager.start()
        if (resetNewGame) {
            serviceSystem.resetNewGame()
            serviceSystem.saveLoad.survival.reset()
        }
        // Posisi pemain tersimpan v9 (save lama -> spawn aman di depan bengkel).
        val savedPos = serviceSystem.lastKnownPlayerPosition
        playerController.teleportTo(savedPos.x, savedPos.z, savedPos.yaw)
        world3D.setWorkshopOpenVisual(serviceSystem.isWorkshopOpen)

        val touchpadStyle = Touchpad.TouchpadStyle(
            TextureRegionDrawable(TextureRegion(circle(200, Color(0.08f, 0.13f, 0.20f, 0.30f)))),
            TextureRegionDrawable(TextureRegion(circle(80, Color(0.95f, 0.55f, 0.15f, 0.82f))))
        )
        touchpad = Touchpad(12f, touchpadStyle)

        clockLabel = Label("", promptStyle).apply { setWrap(true) }
        moneyLabel = Label("", smallStyle).apply { setWrap(true) }
        levelLabel = Label("", smallStyle).apply { setWrap(true) }
        statusLabel = Label("", greenStyle).apply { setWrap(true) }
        jobLabel = Label("", smallStyle).apply { setWrap(true) }
        targetPromptLabel = Label("+", promptStyle).apply { setAlignment(Align.center) }
        // Toast mulai kosong/tersembunyi: tidak ada pesan simpan saat masuk game.
        logLabel = Label("", toastStyle).apply { setWrap(true) }
        phoneStatusLabel = Label("", smallStyle).apply { setWrap(true) }
        phoneTitleLabel = Label("HP", phoneTitleStyle)
        phoneClockLabel = Label("", smallStyle)
        objectiveLabels = List(6) { Label("", objectiveNormalStyle).apply { setWrap(true) } }
        objectiveTitleLabel = Label("TUJUAN HARI INI", compactYellowStyle).apply { setEllipsis(true) }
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
        workshopNameField = TextField("", nameFieldStyle).apply {
            messageText = "Nama bengkel baru..."
            // Batas ketik longgar agar validasi >24 bisa ditampilkan,
            // bukan diam-diam terpotong.
            maxLength = 32
            setTextFieldListener { _, key ->
                if (key == '\n' || key == '\r') confirmWorkshopRename()
            }
        }
        nameErrorLabel = Label("", smallRedStyle)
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

        // Tombol HUD tidak boleh bekerja selama overlay terbuka (audit
        // v9.1): area gelap overlay memblokir sentuh, guard ini
        // pertahanan kedua. PAUSE tetap bisa saat terkunci servis
        // (anyOverlayOpen false) supaya tidak soft-lock.
        questButton = hudButton("QUEST", styleHudYellow) { if (!anyOverlayOpen) toggleQuest(true) }
        phoneButton = hudButton("HP", styleHudOrange) { if (!anyOverlayOpen) togglePhone() }
        tasButton = hudButton("TAS", styleHudBlue) { if (!anyOverlayOpen) toggleInventory() }
        manageButton = hudButton("KELOLA", styleHudTeal) { if (!anyOverlayOpen) toggleManagementPanel() }
        listOf(questButton, phoneButton, tasButton, manageButton).forEach { it.label.setWrap(false) }
        lockableButtons.addAll(listOf(questButton, phoneButton, tasButton, manageButton))
        pauseButton = hudButton("II", styleHudDark) { if (!anyOverlayOpen) togglePause(true) }
        openCloseButton = hudButton("BUKA", styleHudGreen) { if (!anyOverlayOpen) toggleWorkshopOpen() }

        // AKSI/LARI berikon gambar (kunci inggris / orang berlari),
        // bukan teks, sesuai koreksi pengguna.
        interactButton = TextButton(
            "",
            btnStyle(
                iconCircle(144, Color(0.16f, 0.68f, 0.34f, 0.78f), 0), btnFont,
                iconCircle(144, Color(0.09f, 0.42f, 0.20f, 0.90f), 0)
            )
        ).apply {
            addListener(object : ChangeListener() {
                override fun changed(event: ChangeEvent?, actor: Actor?) {
                    if (!anyOverlayOpen) triggerInteraction()
                }
            })
        }
        // Tombol LARI: tahan untuk lari, lepas untuk jalan biasa
        sprintButton = TextButton(
            "",
            btnStyle(
                iconCircle(120, Color(0.90f, 0.50f, 0.12f, 0.74f), 1), smallFont,
                iconCircle(120, Color(0.58f, 0.30f, 0.06f, 0.90f), 1)
            )
        ).apply {
            addListener(object : InputListener() {
                override fun touchDown(event: InputEvent?, x: Float, y: Float, pointer: Int, button: Int): Boolean {
                    if (anyOverlayOpen) return false
                    playerController.sprintHeld = true
                    return true
                }
                override fun touchUp(event: InputEvent?, x: Float, y: Float, pointer: Int, button: Int) {
                    playerController.sprintHeld = false
                }
            })
        }

        // ---- Panel kiri atas ringkas (revisi 14.1.1): HANYA jam, uang,
        // darah, makan, minum. Objective/status/level ada di panel
        // QUEST (tombol QUEST kanan atas), tidak menumpuk di sini.
        clockLabel.style = compactYellowStyle
        moneyLabel.style = compactWhiteStyle
        levelLabel.style = compactWhiteStyle
        statusLabel.style = compactGreenStyle
        rebuildInfoPanel()

        // Hotbar kecil: 5 slot pertama tas.
        hotbarTableHud.apply {
            background = roundedDrawable(Color(0.04f, 0.06f, 0.09f, 0.45f), 12)
            pad(HudLayout.HOTBAR_PAD)
            for (i in 0 until HudLayout.HOTBAR_SLOTS) {
                val slotBtn = TextButton("—", styleHotbar).wrapLabel().apply {
                    addListener(object : ChangeListener() {
                        override fun changed(event: ChangeEvent?, actor: Actor?) {
                            if (!anyOverlayOpen) {
                                selectedSlot = i
                                toggleInventory(true)
                            }
                        }
                    })
                }
                hotbarButtons.add(slotBtn)
                add(slotBtn).size(HudLayout.HOTBAR_SLOT_SIZE, HudLayout.HOTBAR_SLOT_SIZE).padRight(if (i < HudLayout.HOTBAR_SLOTS - 1) HudLayout.HOTBAR_GAP else 0f)
            }
        }
        lockableButtons.addAll(hotbarButtons)

        // Atur HUD: tiap elemen aktor bebas di stage, posisinya dari
        // layout tersimpan (bawaan = margin nyaman pojok). Pemain bisa
        // menggesernya di Pause > Pengaturan > Atur HUD.
        hudElementActors[HudElementId.INFO_PANEL] = infoPanel
        hudElementActors[HudElementId.QUEST] = questButton
        hudElementActors[HudElementId.PHONE] = phoneButton
        hudElementActors[HudElementId.TAS] = tasButton
        hudElementActors[HudElementId.KELOLA] = manageButton
        hudElementActors[HudElementId.PAUSE] = pauseButton
        hudElementActors[HudElementId.OPEN_CLOSE] = openCloseButton
        hudElementActors[HudElementId.SPRINT] = sprintButton
        hudElementActors[HudElementId.ACTION] = interactButton
        hudElementActors[HudElementId.JOYSTICK] = touchpad
        hudElementActors[HudElementId.HOTBAR] = hotbarTableHud
        for (actor in hudElementActors.values) hudStage.addActor(actor)
        applyHudLayout(hudSavedLayout)

        targetPromptLabel.setWrap(true)
        val promptTable = Table().apply {
            setFillParent(true); align(Align.center); padBottom(120f)
            touchable = Touchable.disabled
            add(targetPromptLabel).width(560f).center()
        }
        hudStage.addActor(promptTable)

        // Chip FPS kecil di tepi kanan bawah deretan tombol atas, agar
        // tengah atas layar bersih (di bawah overlay agar tertutup dim).
        fpsPanel.apply {
            touchable = Touchable.disabled
            setFillParent(true)
            align(Align.topRight)
            padTop(HudLayout.EDGE_PAD + HudLayout.ICON_BUTTON_SIZE + 6f)
            padRight(HudLayout.EDGE_PAD)
            val chip = Table().apply {
                touchable = Touchable.disabled
                background = chipDark
                pad(4f, 14f, 4f, 14f)
                add(fpsLabel)
            }
            add(chip).top()
            isVisible = GameSettings.showFps
        }
        hudStage.addActor(fpsPanel)

        // ---- Progress bar servis (v10): bawah-tengah, di atas kontrol ----
        serviceProgressFill = Image(
            roundedDrawable(Color(0.10f, 0.78f, 0.62f, 1f), 10)
        ).apply { setOrigin(0f, 0f) }
        serviceProgressPanel.apply {
            touchable = Touchable.disabled
            setFillParent(true)
            align(Align.bottom)
            padBottom(148f)
            val card = Table().apply {
                touchable = Touchable.disabled
                background = infoCardDrawable
                pad(10f, 16f, 12f, 16f)
                add(serviceProgressTitle).width(500f).left().row()
                val barBg = Table().apply {
                    background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.95f), 10)
                    pad(3f)
                    add(serviceProgressFill).width(488f).height(18f).left()
                }
                add(barBg).width(500f).padTop(7f).row()
                add(serviceProgressDetail).width(500f).left().padTop(6f).row()
            }
            add(shadowWrap(card)).bottom()
            isVisible = false
        }
        hudStage.addActor(serviceProgressPanel)

        // ---- Bubble ucapan pelanggan (v10), diproyeksikan ke kepalanya ----
        bubblePanel.apply {
            touchable = Touchable.disabled
            background = roundedDrawable(Color(0.97f, 0.98f, 0.99f, 0.96f), 16)
            pad(9f, 13f, 10f, 13f)
            add(bubbleLabel).width(400f).left()
            isVisible = false
        }
        hudStage.addActor(bubblePanel)

        managementOverlay = buildManagementOverlay().apply { isVisible = false }
        hudStage.addActor(managementOverlay)
        phoneOverlay = buildPhoneOverlay().apply { isVisible = false }
        hudStage.addActor(phoneOverlay)
        inventoryOverlay = buildInventoryOverlay().apply { isVisible = false }
        hudStage.addActor(inventoryOverlay)
        shopOverlay = buildShopOverlay().apply { isVisible = false }
        hudStage.addActor(shopOverlay)
        wartegOverlay = buildWartegOverlay().apply { isVisible = false }
        hudStage.addActor(wartegOverlay)
        questOverlay = buildQuestOverlay().apply { isVisible = false }
        hudStage.addActor(questOverlay)
        pauseOverlay = buildPauseOverlay().apply { isVisible = false }
        hudStage.addActor(pauseOverlay)
        dialogueOverlay = buildDialogueOverlay().apply { isVisible = false }
        hudStage.addActor(dialogueOverlay)
        nameOverlay = buildNameOverlay().apply { isVisible = false }
        hudStage.addActor(nameOverlay)
        // Atur HUD: backdrop redup (sentuh tembus), handle geser tiap
        // elemen, lalu panel kontrol editor di atasnya.
        hudEditBackdrop.apply {
            setFillParent(true)
            touchable = Touchable.disabled
            background = dimSoftDrawable
            isVisible = false
        }
        hudStage.addActor(hudEditBackdrop)
        buildHudEditHandles()
        hudEditOverlay = buildHudEditOverlay().apply { isVisible = false }
        hudStage.addActor(hudEditOverlay)
        // Toast di lapisan paling atas: feedback Simpan terlihat juga dari
        // Pause, lalu hilang sendiri (3 detik untuk simpan manual).
        toastPanel.apply {
            // Murni visual: jangan blokir joystick/tombol di bawahnya.
            touchable = Touchable.disabled
            setFillParent(true)
            align(Align.bottomLeft)
            // Di atas analog baru (margin HudLayout) agar tidak menutupinya.
            padLeft(HudLayout.joystickMarginLeft)
            padBottom(
                HudLayout.joystickMarginBottom + HudLayout.JOYSTICK_SIZE + 14f
            )
            isVisible = false
            val card = Table().apply {
                touchable = Touchable.disabled
                background = toastCardDrawable
                pad(8f, 12f, 8f, 14f)
                val mark = Table().apply {
                    background = chipOrange
                    add(Label("!", chipLabelStyle).apply { setAlignment(Align.center) })
                }
                add(mark).size(30f, 30f).padRight(10f)
                add(logLabel).width(400f).left()
            }
            add(shadowWrap(card)).left().bottom()
        }
        hudStage.addActor(toastPanel)
        // Banner naik level: lapisan atas, murni visual (sentuh tembus).
        levelUpPanel.apply {
            touchable = Touchable.disabled
            setFillParent(true)
            align(Align.top)
            padTop(58f)
            val card = Table().apply {
                touchable = Touchable.disabled
                background = themeHeader
                pad(12f, 22f, 14f, 22f)
                add(levelUpTitle).width(560f).center().row()
                add(levelUpSub).width(560f).center().padTop(4f).row()
            }
            add(shadowWrap(card)).top()
            isVisible = false
        }
        hudStage.addActor(levelUpPanel)
        // Awal permainan: isi nama karakter dulu, lalu berbincang dengan Paman
        if (!serviceSystem.nameChosen) showNameEntry()
        else if (!serviceSystem.introDone) showDialogue()

        refreshHudText()

        val lookProcessor = object : InputAdapter() {
            override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
                if (anyOverlayOpen || serviceSystem.isPlayerLockedByService) return false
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
                if (anyOverlayOpen || serviceSystem.isPlayerLockedByService) {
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
                            isHudEditOpen -> cancelHudEditor()
                            isDialogueOpen -> advanceDialogue()
                            isPhoneOpen -> togglePhone(false)
                            isInventoryOpen -> toggleInventory(false)
                            isShopOpen -> toggleShop(false)
                            isQuestOpen -> toggleQuest(false)
                            isManagementOpen -> toggleManagementPanel(false)
                            else -> togglePause(!isPaused)
                        }
                        return true
                    }
                    !anyOverlayOpen && keycode == Input.Keys.Q -> { toggleQuest(true); return true }
                    !anyOverlayOpen && keycode == Input.Keys.H -> { togglePhone(); return true }
                    !anyOverlayOpen && (keycode == Input.Keys.I || keycode == Input.Keys.B) -> { toggleInventory(); return true }
                    !anyOverlayOpen && (keycode == Input.Keys.TAB || keycode == Input.Keys.M) -> { toggleManagementPanel(); return true }
                    !anyOverlayOpen && !serviceSystem.isPlayerLockedByService &&
                        keycode == Input.Keys.F -> { toggleWorkshopOpen(); return true }
                    isDialogueOpen && (keycode == Input.Keys.E || keycode == Input.Keys.SPACE ||
                        keycode == Input.Keys.ENTER) -> {
                        advanceDialogue(); return true
                    }
                    !anyOverlayOpen && !serviceSystem.isPlayerLockedByService &&
                        (keycode == Input.Keys.E || keycode == Input.Keys.SPACE) -> {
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
     * Panel kiri atas ringkas (revisi 14.1.1, permintaan pengguna):
     * HANYA jam, uang, darah, makan, minum. Objective, status bengkel,
     * level, reputasi, dan antrean pindah ke panel QUEST (tombol QUEST
     * di kanan atas) agar tidak menumpuk di kiri atas.
     */
    private fun rebuildInfoPanel() {
        infoPanel.clearChildren()
        infoPanel.background = infoCardDrawable
        infoPanel.pad(7f, 9f, 8f, 9f)
        val inner = HudLayout.INFO_PANEL_WIDTH - 18f
        // Band header mini: jam saja.
        val header = Table().apply {
            background = themeHeader
            pad(3f, 8f, 3f, 8f)
        }
        header.add(clockLabel).width(inner - 16f).left()
        infoPanel.add(header).width(inner).left().row()
        infoPanel.add(moneyLabel).width(inner).left().padTop(5f).row()
        // Bar berlabel: Darah / Makan / Minum + angka di kanan bar.
        fun barRow(name: String, fill: Image, value: Label): Table {
            val row = Table()
            row.add(Label(name, compactWhiteStyle)).width(56f).left()
            val bg = Table().apply {
                background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.95f), 6)
                pad(2f)
                add(fill).width(96f).height(8f).left()
            }
            row.add(bg).width(104f).padLeft(2f)
            row.add(value).width(28f).right().padLeft(2f)
            return row
        }
        infoPanel.add(barRow("Darah", darahFill, darahValueLabel)).width(inner).left().padTop(5f).row()
        infoPanel.add(barRow("Makan", makanFill, makanValueLabel)).width(inner).left().padTop(3f).row()
        infoPanel.add(barRow("Minum", minumFill, minumValueLabel)).width(inner).left().padTop(3f).row()
        // Peringatan lapar/haus saja (kosong bila aman).
        survivalLabel.style = compactRedStyle
        infoPanel.add(survivalLabel).width(inner).left().padTop(3f).row()
        infoPanel.invalidateHierarchy()
    }

    /**
     * Panel QUEST (14.1.1): tujuan hari ini + status bengkel/antrean +
     * level/EXP/reputasi. Dibuka tombol QUEST kanan atas, ditutup
     * tombol TUTUP atau ESC/BACK. Label-labelnya sama dengan yang dulu
     * menumpuk di panel kiri atas, jadi refreshHudText tidak berubah
     * selain tujuan tampilnya.
     */
    private fun buildQuestOverlay(): Table {
        val card = overlayCard(600f)
        val closeBtn = actionButton("X", styleRed) { toggleQuest(false) }
        card.add(modernHeader("QS", Label("QUEST & TUJUAN", titleStyle), chipOrange, closeBtn, 50f))
            .fillX().padBottom(10f).row()
        card.add(objectiveTitleLabel).width(560f).left().row()
        for (label in objectiveLabels) {
            card.add(label).width(560f).left().padTop(2f).row()
        }
        card.add(divider()).width(560f).height(2f).padTop(10f).padBottom(8f).row()
        card.add(statusLabel).width(560f).left().row()
        card.add(jobLabel).width(560f).left().padTop(4f).row()
        card.add(divider()).width(560f).height(2f).padTop(10f).padBottom(8f).row()
        card.add(levelLabel).width(560f).left().row()
        val expBarBg = Table().apply {
            background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.95f), 6)
            pad(2f)
            add(workshopExpFill).width(532f).height(8f).left()
        }
        card.add(expBarBg).width(560f).left().padTop(4f).row()
        card.add(questInfoLabel).width(560f).left().padTop(5f).row()
        val bottom = Table()
        bottom.add(Label("Ketuk TUTUP atau tekan ESC untuk kembali main", smallStyle).apply { setWrap(true) })
            .width(380f).left().expandX()
        bottom.add(actionButton("TUTUP", styleTeal) { toggleQuest(false) }).size(160f, 48f).right()
        card.add(bottom).fillX().padTop(12f).row()
        return dimContainer(card)
    }

    private fun toggleQuest(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isQuestOpen
        closeAllOverlays()
        isQuestOpen = open
        questOverlay.isVisible = open
        if (open) refreshHudText()
    }

    /**
     * Terapkan semua pengaturan grafis langsung: jarak kamera/culling,
     * detail NPC, kepadatan warga/lalu lintas, pencahayaan, skala
     * resolusi (FBO), dan visibilitas chip FPS. Batas FPS dibaca tiap
     * frame di render(), jadi tidak perlu diterapkan di sini.
     */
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
        // Skala resolusi berubah: izinkan FBO dicoba lagi / dibuang.
        fboFailed = false
        if (GameSettings.resolutionScale >= 0.999f) disposeFrameBuffer()
    }

    private fun disposeFrameBuffer() {
        frameBuffer?.dispose()
        frameBuffer = null
        fboRegion = null
    }

    /**
     * Framebuffer untuk skala resolusi < 100%. Mengembalikan null bila
     * skala penuh atau FBO gagal dibuat (fallback render langsung,
     * dicoba lagi hanya setelah pengaturan/resize berubah).
     */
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
            fboRegion = TextureRegion(fbo.colorBufferTexture).apply {
                flip(false, true) // tekstur FBO terbalik vertikal
            }
            fbo
        } catch (t: Throwable) {
            fboFailed = true
            frameBuffer = null
            fboRegion = null
            null
        }
    }

    /** Gambar dunia 3D, ke FBO berskala bila aktif lalu blit ke layar. */
    private fun renderWorld3D() {
        val fbo = ensureFrameBuffer()
        if (fbo == null) {
            Gdx.gl.glClearColor(0.14f, 0.17f, 0.22f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
            modelBatch.begin(camera)
            world3D.render(modelBatch, camera)
            modelBatch.end()
            return
        }
        fbo.begin()
        try {
            Gdx.gl.glClearColor(0.14f, 0.17f, 0.22f, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
            modelBatch.begin(camera)
            world3D.render(modelBatch, camera)
            modelBatch.end()
        } finally {
            fbo.end()
        }
        // Blit hasil FBO memenuhi layar; UI tetap digambar native sesudahnya.
        val w = Gdx.graphics.width.toFloat()
        val h = Gdx.graphics.height.toFloat()
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        blitBatch.projectionMatrix.setToOrtho2D(0f, 0f, w, h)
        blitBatch.begin()
        fboRegion?.let { blitBatch.draw(it, 0f, 0f, w, h) }
        blitBatch.end()
    }

    /** Batasi FPS dengan tidur (bukan busy-wait) sisa waktu frame. */
    private fun limitFrameRate(frameStartNanos: Long) {
        val limit = GameSettings.fpsLimit
        if (limit <= 0) return
        val targetNanos = 1_000_000_000L / limit
        var remaining = targetNanos - (System.nanoTime() - frameStartNanos)
        if (remaining <= 0L) return
        // Tidur sampai ~1ms sebelum tenggat, lalu yield singkat.
        val sleepMs = remaining / 1_000_000L - 1L
        if (sleepMs > 0L) {
            try { Thread.sleep(sleepMs) } catch (e: InterruptedException) { return }
        }
        while (System.nanoTime() - frameStartNanos < targetNanos) {
            Thread.yield()
        }
    }

    /** Perbarui chip FPS 2x/detik dari rata-rata jendela 0,5 detik. */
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

    private fun buildNameOverlay(): Table {
        val card = Table().apply {
            background = themeCard
            pad(20f, 24f, 22f, 24f)
        }
        card.add(modernHeader("HI", Label("SIAPA NAMAMU?", titleStyle)))
            .width(448f).left().padBottom(14f).row()
        card.add(
            Label(
                "Kamu baru pulang ke Kota Aether City untuk melanjutkan bengkel ayahmu.\n" +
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
            touchable = Touchable.enabled
            background = dimDrawable
            padTop(28f)
            align(Align.top)
            add(shadowWrap(card)).top()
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

    /** Simpan nama bengkel dari HP > Atur; validasi tampil di bawah input. */
    private fun confirmWorkshopRename() {
        if (!editingWorkshopName) return
        val newName = workshopNameField.text.trim()
        when {
            newName.isEmpty() ->
                workshopNameErrorLabel.setText("Nama bengkelnya jangan kosong ya, isi dulu.")
            newName.length > 24 ->
                workshopNameErrorLabel.setText(
                    "Kepanjangan nih — maksimal 24 karakter (sekarang ${newName.length})."
                )
            serviceSystem.renameWorkshop(newName) -> {
                editingWorkshopName = false
                workshopNameErrorLabel.setText("")
                hudStage.keyboardFocus = null
                Gdx.input.setOnscreenKeyboardVisible(false)
                phoneStatusLabel.setText(serviceSystem.lastStatusMessage)
                rebuildPhoneContent()
                refreshHudText()
            }
            else -> {
                val msg = serviceSystem.lastStatusMessage.ifBlank {
                    "Nama itu belum bisa dipakai, coba nama lain ya."
                }
                workshopNameErrorLabel.setText(msg)
                phoneStatusLabel.setText(msg)
            }
        }
    }

    private fun toggleWorkshopOpen() {
        if (serviceSystem.isPlayerLockedByService) {
            showToast("Selesaikan servis dulu sebelum mengubah status bengkel.")
            return
        }
        serviceSystem.setWorkshopOpen(!serviceSystem.isWorkshopOpen)
        world3D.setWorkshopOpenVisual(serviceSystem.isWorkshopOpen)
        showToast(serviceSystem.lastStatusMessage)
        serviceSystem.saveCurrentProgress()
        refreshHudText()
    }

    private fun nearWarteg(): Boolean {
        val serve = world3D.wartegServePosition
        val dx = playerController.position.x - serve.x
        val dz = playerController.position.z - serve.z
        return dx * dx + dz * dz <= 3.2f * 3.2f
    }

    private fun toggleWarteg(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isWartegOpen
        if (open) closeAllOverlays()
        isWartegOpen = open
        wartegOverlay.isVisible = open
        if (open) { panelStatusMessage = ""; rebuildWartegContent() }
    }

    private fun triggerInteraction() {
        if (serviceSystem.isPlayerLockedByService) return
        if (nearWarteg()) { toggleWarteg(true); return }
        // Hotbar mengikuti isi 5 slot pertama tas.
        hotbarButtons.forEachIndexed { i, btn ->
            val item = serviceSystem.inventory.itemAt(i)
            btn.setText(item?.shortName ?: "—")
            btn.style = if (item != null) styleHotbarFilled else styleHotbar
        }
        val focused = interactionSystem.focusedTarget
        if (focused?.kind == InteractableKind.PAMAN && !serviceSystem.introDone) {
            showDialogue()
            return
        }
        if (focused?.kind == InteractableKind.SHOP_CASHIER) {
            toggleShop(true)
            return
        }
        if (focused?.kind == InteractableKind.QUEST_NPC) {
            talkToQuestNpc(focused.id.removePrefix("quest_npc_"))
            return
        }
        if (focused?.kind == InteractableKind.PAMAN) {
            // Paman: quest mq_4 / catatan cerita ch4 didahulukan, selain
            // itu obrolan biasa.
            if (serviceSystem.quests.questForNpc("paman") != null ||
                serviceSystem.story.currentNodeNpcId() == "paman"
            ) {
                talkToQuestNpc("paman")
                return
            }
        }
        showToast(interactionSystem.interactWithFocused())
        refreshHudText()
    }

    /**
     * Bicara ke NPC quest/cerita: quest yang bisa ditindaklanjuti dibuka
     * sebagai dialog (intro/outro), lalu pilihan cerita node NPC ini,
     * lalu pengingat quest yang sedang dikerjakan, terakhir sapaan.
     * Tidak ada soft-lock: dialog selalu bisa ditutup dengan LANJUT/TUTUP.
     */
    private fun talkToQuestNpc(npcId: String) {
        val actionable = serviceSystem.quests.questForNpc(npcId)
        if (actionable != null) {
            val result = serviceSystem.talkQuestNpc(npcId)
            if (result != null) { showNpcDialogue(result); return }
        }
        if (serviceSystem.story.currentNodeNpcId() == npcId && !serviceSystem.story.isFinished) {
            showStoryDialogue(npcId)
            return
        }
        val info = serviceSystem.talkQuestNpc(npcId)
        if (info != null) { showNpcDialogue(info); return }
        showToast(
            when (npcId) {
                "wijaya" -> "Pak Wijaya: \"Jaga ${serviceSystem.workshopName} baik-baik, ${serviceSystem.playerName}.\""
                "ratna" -> "Bu Ratna: \"Stok suku cadang aman. Mampir ke toko kalau butuh apa-apa.\""
                "bara" -> "Bara: \"Hmph. ${serviceSystem.workshopName} masih buka juga rupanya.\""
                "dito" -> "Dito: \"Taman ini enak buat istirahat. ${serviceSystem.workshopName} makin ramai ya!\""
                else -> "Tidak ada yang perlu dibicarakan sekarang."
            }
        )
        refreshHudText()
    }

    private fun showNpcDialogue(result: QuestTalkResult) {
        closeAllOverlays()
        storyDialogueNpcId = null
        npcDialogueSpeaker = "${result.npcName} — ${result.title}"
        npcDialogueLines = result.lines.ifEmpty { listOf(serviceSystem.lastStatusMessage) }
        npcDialogueIndex = 0
        isDialogueOpen = true
        dialogueOverlay.isVisible = true
        refreshDialogue()
    }

    private fun showStoryDialogue(npcId: String) {
        closeAllOverlays()
        val node = serviceSystem.story.getCurrentNode()
        storyDialogueNpcId = npcId
        npcDialogueSpeaker = node.speaker.replace("Raka", serviceSystem.playerName)
        npcDialogueLines = listOf(node.line.replace("Raka", serviceSystem.playerName))
        npcDialogueIndex = 0
        isDialogueOpen = true
        dialogueOverlay.isVisible = true
        refreshDialogue()
    }

    /** Marker "!" mengikuti NPC tujuan: quest siap/belum intro, lalu cerita. */
    private fun updateQuestMarker() {
        val active = serviceSystem.quests.getActiveQuests()
        val target = active.firstOrNull { it.stage == QuestStage.READY_TO_TURN_IN }?.definition?.npcId
            ?: active.firstOrNull { it.stage == QuestStage.NEED_INTRO }?.definition?.npcId
            ?: serviceSystem.story.currentNodeNpcId()
        if (target != lastQuestMarkerId) {
            lastQuestMarkerId = target
            world3D.setQuestMarker(target)
        }
    }

    /** Catat posisi pemain ke service agar autosave/manual save akurat. */
    private fun syncPlayerPosition() {
        serviceSystem.updateLastKnownPlayerPosition(
            playerController.position.x, playerController.position.z,
            playerController.currentYaw
        )
    }

    private fun closeAllOverlays() {
        isManagementOpen = false; managementOverlay.isVisible = false
        isPhoneOpen = false; phoneOverlay.isVisible = false
        isInventoryOpen = false; inventoryOverlay.isVisible = false
        isShopOpen = false; shopOverlay.isVisible = false
        isWartegOpen = false; wartegOverlay.isVisible = false
        isQuestOpen = false; questOverlay.isVisible = false
        isDialogueOpen = false; dialogueOverlay.isVisible = false
        if (isHudEditOpen && ::hudEditOverlay.isInitialized) {
            closeHudEditor()
            applyHudLayout(hudSavedLayout)
        }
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
        if (open) { panelStatusMessage = ""; rebuildManagementContent() }
    }

    private fun togglePhone(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isPhoneOpen
        closeAllOverlays()
        isPhoneOpen = open
        phoneOverlay.isVisible = open
        if (open) {
            phoneShowHome = true
            pendingFacility = null
            editingWorkshopName = false
            phoneStatusLabel.setText("")
            rebuildPhoneContent()
        }
    }

    private fun toggleInventory(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isInventoryOpen
        closeAllOverlays()
        isInventoryOpen = open
        inventoryOverlay.isVisible = open
        if (open) { panelStatusMessage = ""; rebuildInventoryContent() }
    }

    private fun toggleShop(forceOpen: Boolean? = null) {
        val open = forceOpen ?: !isShopOpen
        closeAllOverlays()
        isShopOpen = open
        shopOverlay.isVisible = open
        if (open) { panelStatusMessage = ""; rebuildShopContent() }
    }

    // ------------------------------------------------------------------
    // Atur HUD (14.1.1): geser tombol, atur ukuran/transparansi, simpan
    // ------------------------------------------------------------------

    /**
     * Terapkan layout HUD ke aktor-aktornya: posisi tengah fraksi
     * layar (di-clamp agar tidak keluar layar), skala, transparansi.
     * Handle editor mengikuti posisi elemen yang sama.
     */
    private fun applyHudLayout(layout: Map<HudElementId, HudPlacement>) {
        hudActiveLayout = layout
        val viewW = hudStage.viewport.worldWidth.takeIf { it > 0f } ?: 1280f
        val viewH = hudStage.viewport.worldHeight.takeIf { it > 0f } ?: 720f
        val clamped = HudCustomization.clampAll(layout, viewW, viewH)
        for ((element, actor) in hudElementActors) {
            val placement = clamped.getValue(element)
            // Panel info memanjang hanya saat peringatan lapar tampil.
            val actorHeight = if (element == HudElementId.INFO_PANEL &&
                survivalLabel.text.isNotEmpty()
            ) 176f else element.baseHeight
            actor.setSize(element.baseWidth, actorHeight)
            actor.setOrigin(actor.width / 2f, actor.height / 2f)
            actor.setScale(placement.scale)
            actor.setPosition(
                placement.centerX * viewW - actor.width / 2f,
                placement.centerY * viewH - actor.height / 2f
            )
            actor.color.a = placement.alpha
            hudEditHandles[element]?.let { handle ->
                handle.setSize(actor.width, actor.height)
                handle.setOrigin(actor.width / 2f, actor.height / 2f)
                handle.setScale(placement.scale)
                handle.setPosition(actor.x, actor.y)
            }
        }
    }

    /** Handle transparan di atas tiap elemen: yang digeser pemain. */
    private fun buildHudEditHandles() {
        for (element in HudElementId.values()) {
            val handle = Table().apply {
                isVisible = false
                addListener(object : InputListener() {
                    private var grabOffsetX = 0f
                    private var grabOffsetY = 0f
                    override fun touchDown(
                        event: InputEvent?, x: Float, y: Float, pointer: Int, button: Int
                    ): Boolean {
                        if (!isHudEditOpen) return false
                        selectHudEditElement(element)
                        val placement = hudEditLayout.getValue(element)
                        val viewW = hudStage.viewport.worldWidth
                        val viewH = hudStage.viewport.worldHeight
                        grabOffsetX = (event?.stageX ?: 0f) - placement.centerX * viewW
                        grabOffsetY = (event?.stageY ?: 0f) - placement.centerY * viewH
                        return true
                    }

                    override fun touchDragged(
                        event: InputEvent?, x: Float, y: Float, pointer: Int
                    ) {
                        if (!isHudEditOpen) return
                        val viewW = hudStage.viewport.worldWidth
                        val viewH = hudStage.viewport.worldHeight
                        if (viewW <= 0f || viewH <= 0f) return
                        val current = hudEditLayout.getValue(element)
                        val moved = current.copy(
                            centerX = ((event?.stageX ?: 0f) - grabOffsetX) / viewW,
                            centerY = ((event?.stageY ?: 0f) - grabOffsetY) / viewH
                        )
                        hudEditLayout[element] =
                            HudCustomization.clamp(element, moved, viewW, viewH)
                        applyHudLayout(hudEditLayout)
                    }
                })
            }
            hudEditHandles[element] = handle
            hudStage.addActor(handle)
        }
    }

    private fun hudEditHandleBackground(selected: Boolean) =
        if (selected) outlineDrawable(Color(1f, 0.62f, 0.15f, 1f), 14, 4f)
        else outlineDrawable(Color(1f, 1f, 1f, 0.55f), 14, 2.5f)

    private fun refreshHudEditChrome() {
        val placement = hudEditLayout.getValue(hudEditSelected)
        hudEditSelectedLabel.setText("Terpilih: ${hudEditSelected.label}")
        hudEditScaleValue.setText("${(placement.scale * 100f).roundToInt()}%")
        hudEditAlphaValue.setText("${(placement.alpha * 100f).roundToInt()}%")
        hudEditUpdatingSliders = true
        if (::hudEditScaleSlider.isInitialized) hudEditScaleSlider.value = placement.scale
        if (::hudEditAlphaSlider.isInitialized) hudEditAlphaSlider.value = placement.alpha
        hudEditUpdatingSliders = false
        for ((element, handle) in hudEditHandles) {
            handle.background = hudEditHandleBackground(element == hudEditSelected)
        }
    }

    private fun selectHudEditElement(element: HudElementId) {
        hudEditSelected = element
        refreshHudEditChrome()
    }

    private fun stepHudEditSelection(step: Int) {
        val values = HudElementId.values()
        val next = (hudEditSelected.ordinal + step).mod(values.size)
        selectHudEditElement(values[next])
    }

    /** Geser elemen terpilih sedikit demi sedikit (presisi / tertutup panel). */
    private fun nudgeHudEditElement(dxPx: Float, dyPx: Float) {
        val viewW = hudStage.viewport.worldWidth.takeIf { it > 0f } ?: 1280f
        val viewH = hudStage.viewport.worldHeight.takeIf { it > 0f } ?: 720f
        val current = hudEditLayout.getValue(hudEditSelected)
        val moved = current.copy(
            centerX = current.centerX + dxPx / viewW,
            centerY = current.centerY + dyPx / viewH
        )
        hudEditLayout[hudEditSelected] =
            HudCustomization.clamp(hudEditSelected, moved, viewW, viewH)
        applyHudLayout(hudEditLayout)
    }

    /** Panel kontrol editor: judul atas, slider + tombol di bawah. */
    private fun buildHudEditOverlay(): Table {
        fun slider(min: Float, max: Float, onChange: (Float) -> Unit): Slider {
            val style = Slider.SliderStyle().apply {
                background = roundedDrawable(Color(0.10f, 0.14f, 0.20f, 0.95f), 8)
                knob = TextureRegionDrawable(
                    TextureRegion(circle(44, Color(0.95f, 0.55f, 0.15f, 1f)))
                )
                knobBefore = roundedDrawable(Color(0.10f, 0.62f, 0.66f, 0.95f), 8)
            }
            return Slider(min, max, 0.05f, false, style).apply {
                addListener(object : ChangeListener() {
                    override fun changed(event: ChangeEvent?, actor: Actor?) {
                        if (!hudEditUpdatingSliders) onChange(value)
                    }
                })
            }
        }
        hudEditScaleSlider = slider(HudCustomization.MIN_SCALE, HudCustomization.MAX_SCALE) { v ->
            val current = hudEditLayout.getValue(hudEditSelected)
            hudEditLayout[hudEditSelected] = current.copy(scale = v).sanitized()
            applyHudLayout(hudEditLayout)
            refreshHudEditChrome()
        }
        hudEditAlphaSlider = slider(HudCustomization.MIN_ALPHA, 1f) { v ->
            val current = hudEditLayout.getValue(hudEditSelected)
            hudEditLayout[hudEditSelected] = current.copy(alpha = v).sanitized()
            applyHudLayout(hudEditLayout)
            refreshHudEditChrome()
        }

        val titleCard = Table().apply {
            background = themeCard
            pad(8f, 16f, 9f, 16f)
            add(Label("ATUR HUD — geser tombolnya", labelStyle))
                .center().row()
            val pickRow = Table()
            pickRow.add(actionButton("<", styleDark) { stepHudEditSelection(-1) })
                .size(52f, 42f).padRight(8f)
            pickRow.add(hudEditSelectedLabel).width(300f).center()
            pickRow.add(actionButton(">", styleDark) { stepHudEditSelection(1) })
                .size(52f, 42f).padLeft(8f)
            add(pickRow).center().padTop(6f).row()
        }
        val controlCard = Table().apply {
            background = themeCard
            pad(10f, 16f, 11f, 16f)
            val sizeRow = Table()
            sizeRow.add(Label("Ukuran", smallStyle)).width(118f).left()
            sizeRow.add(hudEditScaleSlider).width(338f).height(36f)
            sizeRow.add(hudEditScaleValue).width(64f).right().padLeft(8f)
            add(sizeRow).left().row()
            val alphaRow = Table()
            alphaRow.add(Label("Transparan", smallStyle)).width(118f).left()
            alphaRow.add(hudEditAlphaSlider).width(338f).height(36f)
            alphaRow.add(hudEditAlphaValue).width(64f).right().padLeft(8f)
            add(alphaRow).left().padTop(4f).row()
            val nudgeRow = Table()
            nudgeRow.add(Label("Geser", smallStyle)).width(118f).left()
            nudgeRow.add(actionButton("<", styleDark) { nudgeHudEditElement(-16f, 0f) })
                .size(64f, 40f).padRight(8f)
            nudgeRow.add(actionButton("^", styleDark) { nudgeHudEditElement(0f, 16f) })
                .size(64f, 40f).padRight(8f)
            nudgeRow.add(actionButton("v", styleDark) { nudgeHudEditElement(0f, -16f) })
                .size(64f, 40f).padRight(8f)
            nudgeRow.add(actionButton(">", styleDark) { nudgeHudEditElement(16f, 0f) })
                .size(64f, 40f)
            add(nudgeRow).left().padTop(6f).row()
            val buttonRow = Table()
            buttonRow.add(actionButton("SIMPAN", styleGreen) { saveHudEditor() })
                .size(168f, 48f).padRight(10f)
            buttonRow.add(actionButton("RESET", styleOrange) { resetHudEditor() })
                .size(168f, 48f).padRight(10f)
            buttonRow.add(actionButton("BATAL", styleDark) { cancelHudEditor() })
                .size(168f, 48f)
            add(buttonRow).center().padTop(9f).row()
        }
        return Table().apply {
            setFillParent(true)
            touchable = Touchable.childrenOnly
            add(titleCard).top().padTop(10f).padRight(190f).row()
            add().expandY().row()
            add(controlCard).bottom().padBottom(10f).row()
        }
    }

    /** Masuk mode Atur HUD dari Pause > Pengaturan atau HP > Atur. */
    private fun openHudEditor() {
        closeAllOverlays()
        hudEditLayout = hudSavedLayout.toMutableMap()
        isHudEditOpen = true
        playerController.sprintHeld = false
        hudEditBackdrop.isVisible = true
        hudEditHandles.values.forEach { it.isVisible = true }
        hudEditOverlay.isVisible = true
        MusicManager.setDucked(true)
        applyHudLayout(hudEditLayout)
        selectHudEditElement(HudElementId.ACTION)
    }

    private fun closeHudEditor() {
        isHudEditOpen = false
        hudEditBackdrop.isVisible = false
        hudEditHandles.values.forEach { it.isVisible = false }
        hudEditOverlay.isVisible = false
        MusicManager.setDucked(false)
    }

    private fun saveHudEditor() {
        val viewW = hudStage.viewport.worldWidth.takeIf { it > 0f } ?: 1280f
        val viewH = hudStage.viewport.worldHeight.takeIf { it > 0f } ?: 720f
        hudSavedLayout = HudCustomization.clampAll(hudEditLayout, viewW, viewH)
        HudSettingsStore.save(hudSavedLayout)
        closeHudEditor()
        applyHudLayout(hudSavedLayout)
        showToast("Layout HUD tersimpan. Tombolmu sekarang di posisi pilihanmu sendiri!")
    }

    private fun resetHudEditor() {
        hudEditLayout = HudCustomization.defaults().toMutableMap()
        applyHudLayout(hudEditLayout)
        refreshHudEditChrome()
        showToast("HUD kembali ke posisi bawaan. Tekan SIMPAN untuk menerapkannya.")
    }

    private fun cancelHudEditor() {
        closeHudEditor()
        applyHudLayout(hudSavedLayout)
        showToast("Atur HUD dibatalkan, posisi tombol tidak berubah.")
    }

    /** Preview: mode Atur HUD terbuka, tombol AKSI terpilih. */
    fun openHudEditorPreview() = openHudEditor()

    /**
     * Preview: contoh hasil geseran pemain (tidak disimpan): analog
     * naik, AKSI/LARI lebih ke atas dan lebih besar, hotbar terangkat,
     * deretan atas turun sedikit.
     */
    fun hudCustomLayoutPreview() {
        closeAllOverlays()
        val example = HudCustomization.defaults().toMutableMap()
        example[HudElementId.JOYSTICK] = HudPlacement(0.125f, 0.235f, 1.1f, 0.95f)
        example[HudElementId.ACTION] = HudPlacement(0.875f, 0.255f, 1.15f, 0.95f)
        example[HudElementId.SPRINT] = HudPlacement(0.755f, 0.195f, 1.1f, 0.9f)
        example[HudElementId.OPEN_CLOSE] = HudPlacement(0.895f, 0.435f, 1f, 0.95f)
        example[HudElementId.HOTBAR] = HudPlacement(0.5f, 0.165f, 1.05f, 0.95f)
        for (id in listOf(
            HudElementId.QUEST, HudElementId.PHONE, HudElementId.TAS,
            HudElementId.KELOLA, HudElementId.PAUSE
        )) {
            val p = example.getValue(id)
            example[id] = p.copy(centerX = p.centerX - 0.06f)
        }
        applyHudLayout(example)
        refreshHudText()
    }

    /** Preview: kembalikan HUD ke layout tersimpan setelah contoh geseran. */
    fun restoreHudLayoutPreview() {
        closeAllOverlays()
        applyHudLayout(hudSavedLayout)
        refreshHudText()
    }

    // ------------------------------------------------------------------
    // Overlay: dialog pembuka dengan Paman Darma
    // ------------------------------------------------------------------

    private fun buildDialogueOverlay(): Table {
        val card = overlayCard(740f)
        card.add(modernHeader("PD", dialogueSpeakerLabel, chipTeal))
            .fillX().padBottom(12f).row()
        card.add(dialogueTextLabel).width(680f).left().padBottom(12f).row()
        card.add(dialogueChoiceRow).width(680f).left().padBottom(8f).row()
        val bottom = Table()
        bottom.add(Label("Ketuk LANJUT untuk melanjutkan obrolan", smallStyle).apply { setWrap(true) }).width(448f).left().expandX()
        bottom.add(dialogueButton).size(204f, 52f).right()
        card.add(bottom).fillX().row()
        val container = Table().apply {
            setFillParent(true)
            touchable = Touchable.enabled
            padBottom(30f)
            background = dimSoftDrawable
            add(shadowWrap(card)).bottom()
        }
        return container
    }

    private fun showDialogue() {
        closeAllOverlays()
        npcDialogueLines = emptyList()
        storyDialogueNpcId = null
        isDialogueOpen = true
        dialogueOverlay.isVisible = true
        refreshDialogue()
    }

    private fun refreshDialogue() {
        dialogueChoiceRow.clearChildren()
        if (npcDialogueLines.isNotEmpty()) {
            dialogueSpeakerLabel.setText(npcDialogueSpeaker)
            dialogueTextLabel.setText(
                npcDialogueLines[npcDialogueIndex.coerceIn(0, npcDialogueLines.lastIndex)]
            )
            val storyNpc = storyDialogueNpcId
            if (storyNpc != null) {
                // Pilihan cerita hanya di dialog NPC pemilik node (v9).
                for (choice in serviceSystem.story.getCurrentNode().choices) {
                    dialogueChoiceRow.add(actionButton(choice.label, stylePhoneSmall) {
                        val reply = serviceSystem.chooseStoryDialogueFromNpc(storyNpc, choice.id)
                        storyDialogueNpcId = null
                        npcDialogueLines = listOf(reply.replace("Raka", serviceSystem.playerName))
                        npcDialogueIndex = 0
                        refreshDialogue()
                        refreshHudText()
                    }).width(680f).height(50f).left().padBottom(7f).row()
                }
                dialogueButton.setText("TUTUP")
            } else {
                val last = npcDialogueIndex >= npcDialogueLines.lastIndex
                dialogueButton.setText(if (last) "SELESAI" else "LANJUT  >")
            }
            return
        }
        val (speaker, text) = serviceSystem.introLines[serviceSystem.introIndex]
        dialogueSpeakerLabel.setText(speaker)
        dialogueTextLabel.setText(text)
        val last = serviceSystem.introIndex >= serviceSystem.introLines.lastIndex
        dialogueButton.setText(if (last) "SIAP, PAMAN!" else "LANJUT  >")
    }

    private fun advanceDialogue() {
        if (npcDialogueLines.isNotEmpty()) {
            if (storyDialogueNpcId != null || npcDialogueIndex >= npcDialogueLines.lastIndex) {
                // TUTUP/SELESAI: tidak memilih apa pun tidak mengunci progres.
                npcDialogueLines = emptyList()
                storyDialogueNpcId = null
                isDialogueOpen = false
                dialogueOverlay.isVisible = false
                showToast(serviceSystem.lastStatusMessage)
                refreshHudText()
            } else {
                npcDialogueIndex++
                refreshDialogue()
            }
            return
        }
        val finished = serviceSystem.advanceIntro()
        if (finished) {
            isDialogueOpen = false
            dialogueOverlay.isVisible = false
            showToast(serviceSystem.lastStatusMessage)
            syncPlayerPosition()
            serviceSystem.saveCurrentProgress()
            refreshHudText()
        } else {
            refreshDialogue()
        }
    }

    // Untuk harness screenshot preview
    fun openDialoguePreview() = showDialogue()
    /** Preview v9: dialog quest NPC (intro Pak Wijaya) + prompt BICARA. */
    fun openQuestDialoguePreview() {
        val result = serviceSystem.talkQuestNpc("wijaya")
        if (result != null) showNpcDialogue(result) else showStoryDialogue("wijaya")
    }
    fun questPromptPreview() {
        closeAllOverlays()
        // Berdiri di depan Pak Wijaya menghadap beliau agar prompt BICARA tampil.
        val pos = world3D.questNpcPosition("wijaya")
        if (pos != null) playerController.teleportTo(pos.x + 1.6f, pos.z + 1.8f, -128f)
        interactionSystem.update()
        refreshHudText()
    }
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
        // 14.1.1: panel kiri selalu ringkas; parameter minimized lama
        // kini berarti panel QUEST tertutup (true) / terbuka (false).
        closeAllOverlays()
        objectiveMinimized = minimized
        rebuildInfoPanel()
        if (!minimized) toggleQuest(true)
        if (saveToast) {
            serviceSystem.saveCurrentProgress(notify = true)
            showToast(serviceSystem.lastStatusMessage, ToastState.SAVE_TOAST_SECONDS)
        }
        refreshHudText()
    }
    /** Preview 14.1.1: panel QUEST terbuka. */
    fun openQuestPreview() = toggleQuest(true)
    fun openInventoryPreview() = toggleInventory(true)
    fun openManagementPreview(tabName: String) {
        currentTab = ManagementTab.valueOf(tabName)
        toggleManagementPanel(true)
    }
    /** Preview v10: pelanggan menjelaskan servis di kasir (bubble). */
    fun cashierExplainPreview() {
        closeAllOverlays()
        finishIntroPreview()
        if (!serviceSystem.isWorkshopOpen) serviceSystem.setWorkshopOpen(true)
        serviceSystem.restoreOrders(emptyList(), null, 1000)
        serviceSystem.queue.add(
            com.bengkel.life.workshop.CustomerOrder(
                id = 901, customerName = "Sari",
                vehicleType = com.bengkel.life.workshop.VehicleType.MOBIL,
                vehicleModel = "Mobil City Hatchback",
                requestedService = com.bengkel.life.workshop.ServiceType.PERBAIKI_REM,
                severity = com.bengkel.life.workshop.DamageSeverity.SEDANG,
                paintColor = Color(0.75f, 0.20f, 0.18f, 1f),
                phase = CustomerPhase.AT_CASHIER_EXPLAIN
            )
        )
        playerController.teleportTo(5.6f, 4.6f, 28f)
        refreshHudText()
    }

    /** Preview v10: progress bar + animasi servis, pemain terkunci. */
    fun serviceProgressPreview() {
        closeAllOverlays()
        finishIntroPreview()
        if (!serviceSystem.isWorkshopOpen) serviceSystem.setWorkshopOpen(true)
        serviceSystem.queue.clear()
        val order = com.bengkel.life.workshop.CustomerOrder(
            id = 902, customerName = "Sari",
            vehicleType = com.bengkel.life.workshop.VehicleType.MOBIL,
            vehicleModel = "Mobil City Hatchback",
            requestedService = com.bengkel.life.workshop.ServiceType.PERBAIKI_MESIN,
            severity = com.bengkel.life.workshop.DamageSeverity.SEDANG,
            paintColor = Color(0.75f, 0.20f, 0.18f, 1f),
            status = ServiceTaskStatus.IN_SERVICE,
            phase = CustomerPhase.IN_SERVICE
        )
        order.progressSeconds = order.effectiveDurationSec * 0.55f
        serviceSystem.restoreOrders(emptyList(), order, 1000)
        refreshHudText()
    }

    /** Preview v11: aplikasi HP Upgrade dalam 3 keadaan. */
    fun upgradePreview(state: String) {
        closeAllOverlays()
        finishIntroPreview()
        val prog = serviceSystem.progression
        when (state) {
            "locked" -> prog.restoreState(1, 0, 1, 12, emptySet(), workshopExp = 40)
            "available" -> {
                prog.restoreState(1, 0, 2, 12, emptySet(), workshopExp = 60)
                if (serviceSystem.economy.money < 8000) {
                    serviceSystem.economy.recordServiceIncome(8000 - serviceSystem.economy.money)
                }
            }
            "bought" -> prog.restoreState(
                1, 0, 3, 12, emptySet(), workshopExp = 120,
                facilities = setOf(
                    com.bengkel.life.progress.WorkshopFacilityUpgrade.WORKSHOP_LUAS,
                    com.bengkel.life.progress.WorkshopFacilityUpgrade.KANTIN
                )
            )
        }
        currentPhoneApp = PhoneApp.UPGRADE
        togglePhone(true)
        phoneShowHome = false
        rebuildPhoneContent()
        refreshHudText()
    }

    /** Preview v11: banner naik level bengkel + HUD EXP. */
    fun levelUpPreview() {
        closeAllOverlays()
        finishIntroPreview()
        refreshHudText()
        serviceSystem.progression.addWorkshopExp(100)
        refreshHudText()
    }

    /** Preview v11: ganti nama bengkel di HP > Atur. */
    fun renameWorkshopPreview() {
        closeAllOverlays()
        finishIntroPreview()
        serviceSystem.renameWorkshop("Bengkel Asep Jaya")
        currentPhoneApp = PhoneApp.ATUR
        togglePhone(true)
        phoneShowHome = false
        rebuildPhoneContent()
        refreshHudText()
    }

    /** Uji layout: nama terpanjang + uang sangat besar (preview saja). */
    fun stressUiPreview() {
        serviceSystem.economy.recordServiceIncome(123_456_789)
        refreshHudText()
    }

    // ------------------------------------------------------------------
    // Overlay: pause
    // ------------------------------------------------------------------

    private fun overlayCard(width: Float, bg: Texture = modalTex): Table = Table().apply {
        background = themeCard
        pad(18f, 20f, 18f, 20f)
        setSize(width, 0f)
    }

    /** Bayangan lembut: kartu digeser dari tepi kanan-bawah lapisan gelap. */
    private fun shadowWrap(card: Table): Container<Table> =
        Container(card).apply {
            background = themeShadow
            pad(0f, 0f, 7f, 7f)
            fill()
        }

    /**
     * Band header modern: chip 2 huruf membulat (simbol aman font) +
     * judul aksen, di atas gradasi oranye->teal. [right] mis. tombol X.
     */
    private fun modernHeader(
        chip: String, title: Label, chipBg: NinePatchDrawable = chipOrange,
        right: Actor? = null, rightWidth: Float = 50f
    ): Table {
        val header = Table().apply {
            background = themeHeader
            pad(7f, 10f, 7f, 10f)
        }
        val chipTable = Table().apply {
            background = chipBg
            add(Label(chip, chipLabelStyle).apply { setAlignment(Align.center) })
        }
        header.add(chipTable).size(48f, 38f).padRight(12f)
        title.setEllipsis(true)
        header.add(title).left().expandX()
        if (right != null) {
            header.add(right).size(rightWidth, 44f).right().padLeft(10f)
        }
        return header
    }

    /** Chip info pill (uang/tas/nilai pengaturan). */
    private fun infoChip(text: String, bg: NinePatchDrawable = chipTeal): Table =
        Table().apply {
            background = bg
            pad(5f, 14f, 5f, 14f)
            add(Label(text, chipLabelStyle).apply { setAlignment(Align.center) })
        }

    /** Garis pemisah tipis gradasi oranye->teal. */
    /** Baris status hasil aksi panel; null bila belum ada aksi. */
    private fun panelStatusRow(width: Float): Table? {
        if (panelStatusMessage.isBlank()) return null
        return Table().apply {
            background = themeCardAlt
            pad(8f, 12f, 8f, 12f)
            add(Label(panelStatusMessage, toastStyle).apply { setWrap(true) })
                .width(width - 24f).left()
        }
    }

    /** Garis pemisah tipis gradasi oranye->teal. */
    private fun divider(): Table = Table().apply { background = dividerDrawable }

    private fun dimContainer(card: Table): Table = Table().apply {
        setFillParent(true)
        // Default Table = childrenOnly: area gelap di luar kartu tembus
        // sentuh ke HUD di bawahnya. enabled = overlay memblokir sentuh.
        touchable = Touchable.enabled
        background = dimDrawable
        add(shadowWrap(card))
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
            background = themeCard
            pad(18f, 20f, 18f, 20f)
        }
        // Lebar tetap 620: cukup untuk baris pengaturan, menu pause di tengah.
        card.add(pauseContentTable).width(620f)
        return dimContainer(card)
    }

    /** Baris tombol pilihan (segmented): aktif oranye, lain gelap. */
    private fun segmentedRow(
        totalWidth: Float,
        options: List<Triple<String, Boolean, () -> Unit>>
    ): Table {
        val row = Table()
        val gap = 8f
        val w = (totalWidth - gap * (options.size - 1)) / options.size
        options.forEachIndexed { i, (label, selected, action) ->
            row.add(actionButton(label, if (selected) styleOrange else styleDark, action))
                .size(w, 46f).padRight(if (i < options.size - 1) gap else 0f)
        }
        return row
    }

    /** Dialog pause: Lanjut, Pengaturan, Simpan, Menu Utama. */
    private fun rebuildPauseContent() {
        // Ingat posisi scroll pengaturan agar rebuild tidak melompat ke atas.
        pauseScrollPane?.let { pauseSettingsScrollY = it.scrollY }
        pauseContentTable.clearChildren()
        if (!pauseShowSettings) {
            pauseScrollPane = null
            pauseContentTable.add(
                modernHeader("II", Label("GAME DIJEDA", titleStyle))
            ).width(620f).padBottom(16f).row()
            pauseContentTable.add(actionButton("LANJUTKAN MAIN", styleTeal) { togglePause(false) })
                .width(400f).height(52f).center().padBottom(10f).row()
            pauseContentTable.add(actionButton("PENGATURAN / SETTINGS", styleBlue) {
                pauseShowSettings = true
                pauseSettingsScrollY = 0f
                rebuildPauseContent()
            }).width(400f).height(52f).center().padBottom(10f).row()
            pauseContentTable.add(actionButton("SIMPAN", styleGreen) {
                // Satu-satunya pemicu toast simpan: klik manual pemain.
                syncPlayerPosition()
                serviceSystem.saveCurrentProgress(notify = true)
                showToast(serviceSystem.lastStatusMessage, ToastState.SAVE_TOAST_SECONDS)
                rebuildPauseContent()
            }).width(400f).height(52f).center().padBottom(12f).row()
            val statusCard = Table().apply {
                background = themeCardAlt
                pad(8f, 14f, 8f, 14f)
                add(
                    Label(serviceSystem.lastStatusMessage, smallStyle).apply { setWrap(true) }
                ).width(372f).left()
            }
            pauseContentTable.add(statusCard).width(400f).center().padBottom(12f).row()
            pauseContentTable.add(actionButton("MENU UTAMA", styleDark) {
                syncPlayerPosition()
                serviceSystem.saveCurrentProgress()
                MusicManager.setDucked(false)
                game.setScreen(MainMenuScreen(game, lookSensitivity))
            }).width(400f).height(52f).center().row()
        } else {
            pauseContentTable.add(
                modernHeader("AT", Label("PENGATURAN", titleStyle), chipTeal)
            ).width(620f).padBottom(10f).row()
            val settings = Table().apply { align(Align.topLeft) }
            val rowW = 596f

            fun settingBlock(title: String, value: String, controls: Table) {
                val head = Table()
                head.add(Label(title, labelStyle).apply { setEllipsis(true) })
                    .left().expandX()
                head.add(infoChip(value)).right()
                settings.add(head).width(rowW).left().padTop(8f).padBottom(6f).row()
                settings.add(controls).width(rowW).left().padBottom(4f).row()
                settings.add(divider()).width(rowW).height(2f).padTop(6f).row()
            }
            fun refresh() {
                applyQuality()
                rebuildPauseContent()
            }

            // --- Atur HUD: geser tombol, ukuran, transparansi, simpan ---
            val hudRow = Table()
            hudRow.add(actionButton("ATUR HUD TOMBOL", styleOrange) { openHudEditor() })
                .size(388f, 48f).padRight(8f)
            hudRow.add(infoChip("Geser + simpan", chipTeal)).width(200f).height(48f)
            settingBlock("Posisi tombol HUD", "Bisa digeser", hudRow)
            // --- Preset kualitas ---
            settingBlock(
                "Preset kualitas grafis", GameSettings.qualityName,
                segmentedRow(rowW, listOf(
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
            // --- Durasi hari / siklus siang-malam (v9) ---
            settingBlock(
                "Durasi hari", GameSettings.dayLengthPresetEnum.let { "${it.label} • ${it.durationLabel}" },
                segmentedRow(rowW, listOf(
                    Triple("CEPAT 4m", GameSettings.dayLengthPreset == 0) {
                        GameSettings.dayLengthPreset = 0
                        serviceSystem.applyDayLengthSetting(); rebuildPauseContent()
                    },
                    Triple("NORMAL 8m", GameSettings.dayLengthPreset == 1) {
                        GameSettings.dayLengthPreset = 1
                        serviceSystem.applyDayLengthSetting(); rebuildPauseContent()
                    },
                    Triple("LAMBAT 14m", GameSettings.dayLengthPreset == 2) {
                        GameSettings.dayLengthPreset = 2
                        serviceSystem.applyDayLengthSetting(); rebuildPauseContent()
                    },
                    Triple("SGT LMBT 22m", GameSettings.dayLengthPreset == 3) {
                        GameSettings.dayLengthPreset = 3
                        serviceSystem.applyDayLengthSetting(); rebuildPauseContent()
                    }
                ))
            )
            // --- Jarak render ---
            val distRow = Table()
            distRow.add(actionButton("- DEKAT", styleDark) {
                GameSettings.renderDistance =
                    (GameSettings.renderDistance - 5f).coerceIn(30f, 100f)
                refresh()
            }).size(190f, 46f).padRight(8f)
            distRow.add(infoChip("${GameSettings.renderDistance.toInt()} m", chipOrange))
                .width(200f).height(46f).padRight(8f)
            distRow.add(actionButton("+ JAUH", styleDark) {
                GameSettings.renderDistance =
                    (GameSettings.renderDistance + 5f).coerceIn(30f, 100f)
                refresh()
            }).size(190f, 46f)
            settingBlock("Jarak render", "${GameSettings.renderDistance.toInt()} m", distRow)
            // --- Kepadatan warga / lalu lintas ---
            settingBlock(
                "Kepadatan warga & lalu lintas",
                listOf("Sepi", "Normal", "Ramai")[GameSettings.crowdDensity.coerceIn(0, 2)],
                segmentedRow(rowW, listOf(
                    Triple("SEPI", GameSettings.crowdDensity == 0) {
                        GameSettings.crowdDensity = 0; refresh()
                    },
                    Triple("NORMAL", GameSettings.crowdDensity == 1) {
                        GameSettings.crowdDensity = 1; refresh()
                    },
                    Triple("RAMAI", GameSettings.crowdDensity == 2) {
                        GameSettings.crowdDensity = 2; refresh()
                    }
                ))
            )
            // --- Detail NPC ---
            settingBlock(
                "Detail NPC (jarak detail warga)",
                listOf("Rendah", "Sedang", "Tinggi")[GameSettings.npcDetail.coerceIn(0, 2)],
                segmentedRow(rowW, listOf(
                    Triple("RENDAH", GameSettings.npcDetail == 0) {
                        GameSettings.npcDetail = 0; refresh()
                    },
                    Triple("SEDANG", GameSettings.npcDetail == 1) {
                        GameSettings.npcDetail = 1; refresh()
                    },
                    Triple("TINGGI", GameSettings.npcDetail == 2) {
                        GameSettings.npcDetail = 2; refresh()
                    }
                ))
            )
            // --- Pencahayaan ---
            settingBlock(
                "Pencahayaan",
                if (GameSettings.lightingQuality == 0) "Hemat" else "Penuh",
                segmentedRow(rowW, listOf(
                    Triple("HEMAT", GameSettings.lightingQuality == 0) {
                        GameSettings.lightingQuality = 0; refresh()
                    },
                    Triple("PENUH", GameSettings.lightingQuality == 1) {
                        GameSettings.lightingQuality = 1; refresh()
                    }
                ))
            )
            // --- Skala resolusi ---
            val scalePct = (GameSettings.resolutionScale * 100f).toInt()
            settingBlock(
                "Skala resolusi render 3D", "$scalePct%",
                segmentedRow(rowW, listOf(60, 75, 90, 100).map { pct ->
                    Triple("$pct%", scalePct == pct) {
                        GameSettings.resolutionScale = pct / 100f; refresh()
                    }
                })
            )
            // --- FPS counter + batas FPS ---
            settingBlock(
                "Tampilkan FPS", if (GameSettings.showFps) "Nyala" else "Mati",
                segmentedRow(rowW, listOf(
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
                segmentedRow(rowW, listOf(
                    Triple("30", GameSettings.fpsLimit == 30) {
                        GameSettings.fpsLimit = 30; refresh()
                    },
                    Triple("60", GameSettings.fpsLimit == 60) {
                        GameSettings.fpsLimit = 60; refresh()
                    },
                    Triple("TANPA BATAS", GameSettings.fpsLimit == 0) {
                        GameSettings.fpsLimit = 0; refresh()
                    }
                ))
            )
            // --- Sensitivitas kamera ---
            val sensPct = ((lookSensitivity / 0.50f) * 100f).toInt()
            val sensRow = Table()
            sensRow.add(actionButton("- KURANGI", styleDark) {
                lookSensitivity = (lookSensitivity - 0.04f).coerceIn(0.10f, 0.50f)
                playerController.lookSensitivity = lookSensitivity
                GameSettings.sensitivity = lookSensitivity
                rebuildPauseContent()
            }).size(294f, 46f).padRight(8f)
            sensRow.add(actionButton("+ TAMBAH", styleDark) {
                lookSensitivity = (lookSensitivity + 0.04f).coerceIn(0.10f, 0.50f)
                playerController.lookSensitivity = lookSensitivity
                GameSettings.sensitivity = lookSensitivity
                rebuildPauseContent()
            }).size(294f, 46f)
            settingBlock("Sensitivitas kamera", "$sensPct%", sensRow)
            // --- Musik ---
            val volPct = (GameSettings.musicVolume * 100f).toInt()
            val volRow = Table()
            volRow.add(actionButton("VOL -", styleDark) {
                GameSettings.musicVolume = GameSettings.musicVolume - 0.1f
                GameSettings.musicMuted = false
                MusicManager.refreshVolume()
                rebuildPauseContent()
            }).size(193f, 46f).padRight(8f)
            volRow.add(actionButton("VOL +", styleDark) {
                GameSettings.musicVolume = GameSettings.musicVolume + 0.1f
                GameSettings.musicMuted = false
                MusicManager.refreshVolume()
                rebuildPauseContent()
            }).size(193f, 46f).padRight(8f)
            volRow.add(actionButton(if (GameSettings.musicMuted) "NYALAKAN" else "MUTE", styleOrange) {
                GameSettings.musicMuted = !GameSettings.musicMuted
                MusicManager.refreshVolume()
                rebuildPauseContent()
            }).size(194f, 46f)
            settingBlock(
                "Musik latar",
                if (GameSettings.musicMuted) "Mati" else "$volPct%", volRow
            )
            settings.add(
                Label(
                    "Preset Rendah disarankan untuk HP kentang: jarak dekat, " +
                        "warga sepi, resolusi 75%, batas 30 FPS lebih adem.",
                    smallStyle
                ).apply { setWrap(true) }
            ).width(rowW).left().padTop(10f).row()

            val scroll = ScrollPane(settings, scrollStyle).apply {
                setScrollingDisabled(true, false)
                setFadeScrollBars(false)
                setScrollBarPositions(false, true)
            }
            pauseScrollPane = scroll
            pauseContentTable.add(scroll).width(620f).height(492f).row()
            scroll.validate()
            scroll.scrollY = pauseSettingsScrollY
            scroll.updateVisualScroll()
            pauseContentTable.add(actionButton("KEMBALI", styleBlue) {
                pauseShowSettings = false
                rebuildPauseContent()
            }).width(400f).height(50f).center().padTop(10f).row()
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
        val battery = Table().apply { background = chipTeal }
        statusBar.add(Label("4G", smallStyle)).right().padRight(8f)
        statusBar.add(battery).size(30f, 14f).right()
        screen.add(statusBar).fillX().padBottom(4f).row()
        // Notch
        val notch = Table().apply {
            background = roundedDrawable(Color(0.04f, 0.05f, 0.08f, 1f), 10)
        }
        screen.add(notch).size(104f, 16f).padBottom(6f).row()
        val scroll = ScrollPane(phoneContentTable, scrollStyle).apply {
            setScrollingDisabled(true, false)
            setFadeScrollBars(true)
        }
        phoneScrollPane = scroll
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
            touchable = Touchable.enabled
            background = dimDrawable
            add(shadowWrap(frame)).height(624f)
        }
        return container
    }

    /** Fasilitas yang levelnya sudah tercapai tapi belum dibangun. */
    private fun facilityUnlocked(f: WorkshopFacilityUpgrade): Boolean {
        val prog = serviceSystem.progression
        return !prog.hasFacility(f) && prog.workshopLevel >= f.minWorkshopLevel
    }

    /** Ada upgrade fasilitas yang bisa langsung dibangun dengan uang saat ini. */
    private fun hasAffordableFacility(): Boolean =
        WorkshopFacilityUpgrade.entries.any {
            facilityUnlocked(it) && serviceSystem.economy.money >= it.cost
        }

    /** Servis lagi menuju level bengkel berikutnya (10 EXP per servis). */
    private fun servicesToNextWorkshopLevel(): Int {
        val prog = serviceSystem.progression
        val remaining = prog.expForNextWorkshopLevel - prog.workshopExp
        return if (remaining <= 0) 0 else (remaining + 9) / 10
    }

    private fun phoneIcon(symbol: String, label: String, color: Color, badge: Boolean, app: PhoneApp): Table {
        val cell = Table()
        val iconStyle = TextButton.TextButtonStyle(
            gradientRoundedDrawable(lighten(color, 0.20f), darken(color, 0.85f), lighten(color, 0.45f), 20),
            gradientRoundedDrawable(darken(color, 0.70f), darken(color, 0.48f), darken(color, 0.85f), 20),
            null, smallFont
        ).apply {
            fontColor = Color.WHITE
            downFontColor = Color(1f, 0.92f, 0.80f, 1f)
        }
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
        val labelStyle2 = if (badge) phoneIconBadgeStyle else phoneIconLabelStyle
        cell.add(Label(labelText, labelStyle2).apply {
            setAlignment(Align.center); setEllipsis(true)
        }).width(78f).padTop(3f)
        return cell
    }

    private fun buildPhoneHome() {
        val name = serviceSystem.playerName
        // Header logo Bengkel Life (v9) ringkas di home screen HP agar
        // grid ikon tetap muat tanpa scroll.
        val logoRow = Table()
        logoImage(48f)?.let { logoRow.add(it).size(48f, 48f).padRight(10f) }
        val logoText = Table()
        logoText.add(Label("BENGKEL LIFE", whiteTitleStyle).apply { setEllipsis(true) })
            .width(256f).left().row()
        logoText.add(
            Label(serviceSystem.workshopName, smallStyle).apply { setEllipsis(true) }
        ).width(256f).left()
        logoRow.add(logoText).left()
        phoneContentTable.add(logoRow).width(324f).left().padTop(2f).padBottom(4f).row()
        phoneContentTable.add(
            Label("Halo, $name!  •  " + serviceSystem.dayCycle.getFormattedClock() + "  •  Kota Aether City", smallStyle).apply { setWrap(true) }
        ).width(324f).left().padBottom(8f).row()
        // Kartu notifikasi inovatif: tunggakan / promosi / status bengkel
        val eco = serviceSystem.economy
        val notif = when {
            eco.unpaidBills > 0 ->
                "Eh, ada tunggakan ${fmtRp(eco.unpaidBills)} yang belum dibayar. Mampir ke aplikasi Bank ya, biar nggak makin numpuk."
            hasAffordableFacility() ->
                "Kabar baik: ada fasilitas baru yang sudah bisa dibangun. Cek aplikasi Upgrade, uangmu lagi cukup tuh."
            serviceSystem.isPromoActive ->
                "Promosi ${serviceSystem.workshopName} lagi tayang nih, pelanggan bakal datang lebih cepat. Siap-siap ya!"
            !serviceSystem.isWorkshopOpen ->
                "${serviceSystem.workshopName} masih tutup. Tekan tombol BUKA hijau di kanan kalau sudah siap terima pelanggan."
            else ->
                "Pengingat santai: sewa mingguan ${fmtRp(eco.weeklyRentCost)} jatuh tempo akhir Hari ${eco.nextWeeklyRentDay(serviceSystem.dayCycle.currentDay)}. Sisihkan dari sekarang ya."
        }
        val notifCard = Table().apply {
            background = gradientRoundedDrawable(
                Color(0.97f, 0.98f, 1f, 1f), Color(0.84f, 0.90f, 0.98f, 1f),
                Color(0.95f, 0.55f, 0.15f, 1f), 16
            )
            pad(10f, 14f, 10f, 14f)
            add(Label(notif, notifTextStyle).apply { setWrap(true) }).width(296f).left()
        }
        phoneContentTable.add(notifCard).width(324f).left().padBottom(12f).row()
        val grid = Table()
        val icons = listOf(
            phoneIcon("BR", "Berita", Color(0.16f, 0.55f, 0.85f, 1f), false, PhoneApp.BERITA),
            phoneIcon("MS", "Medsos", Color(0.88f, 0.35f, 0.55f, 1f), serviceSystem.isPromoActive, PhoneApp.MEDSOS),
            phoneIcon("RK", "Rekrut", Color(0.20f, 0.70f, 0.45f, 1f), false, PhoneApp.REKRUT),
            phoneIcon("TL", "Telepon", Color(0.25f, 0.80f, 0.35f, 1f), false, PhoneApp.TELEPON),
            phoneIcon("BK", "Bank", Color(0.95f, 0.65f, 0.12f, 1f), eco.unpaidBills > 0, PhoneApp.BANK),
            phoneIcon("PT", "Peta", Color(0.30f, 0.65f, 0.95f, 1f), false, PhoneApp.PETA),
            phoneIcon("UP", "Upgrade", Color(0.55f, 0.32f, 0.85f, 1f), hasAffordableFacility(), PhoneApp.UPGRADE),
            phoneIcon("AT", "Atur", Color(0.45f, 0.48f, 0.58f, 1f), false, PhoneApp.ATUR)
        )
        icons.forEachIndexed { i, cell ->
            grid.add(cell).pad(2f, 1f, 6f, 1f)
            if (i % 4 == 3) grid.row()
        }
        phoneContentTable.add(grid).left().row()
        phoneContentTable.add(
            Label("Ketuk ikon untuk membuka aplikasi. Tanda ! = ada yang menunggu.", compactWhiteStyle)
                .apply { setWrap(true) }
        ).width(324f).left().padTop(8f).row()
    }

    private fun phoneAction(result: () -> Unit) {
        result()
        phoneStatusLabel.setText(serviceSystem.lastStatusMessage)
        showToast(serviceSystem.lastStatusMessage)
        rebuildPhoneContent()
        refreshHudText()
    }

    /** Kartu isi aplikasi HP: judul aksen + isi, lebar konsisten 324. */
    private fun phoneCard(title: String, body: String, titleStyle: Label.LabelStyle = promptStyle) {
        val card = Table().apply {
            background = themeCardAlt
            pad(9f, 12f, 10f, 12f)
        }
        card.add(Label(title, titleStyle).apply { setWrap(true) }).width(300f).left().row()
        card.add(Label(body, smallStyle).apply { setWrap(true) }).width(300f).left().padTop(3f).row()
        phoneContentTable.add(card).width(324f).left().padBottom(9f).row()
    }

    private fun rebuildPhoneContent() {
        // Pindah aplikasi/home saat mengetik nama: tutup keyboard-nya.
        if (editingWorkshopName && (phoneShowHome || currentPhoneApp != PhoneApp.ATUR)) {
            editingWorkshopName = false
            hudStage.keyboardFocus = null
            Gdx.input.setOnscreenKeyboardVisible(false)
        }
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
                PhoneApp.UPGRADE -> "Upgrade Fasilitas"
                PhoneApp.ATUR -> "Pengaturan"
            }
        )
        val appHeader = Table().apply {
            background = themeHeader
            pad(5f, 8f, 5f, 10f)
        }
        appHeader.add(actionButton("<", styleDark) {
            phoneShowHome = true
            rebuildPhoneContent()
        }).size(46f, 44f).padRight(8f)
        phoneTitleLabel.setEllipsis(true)
        appHeader.add(phoneTitleLabel).width(252f).left()
        phoneContentTable.add(appHeader).width(324f).left().padBottom(8f).row()
        when (currentPhoneApp) {
            PhoneApp.BERITA -> {
                for ((title, body) in serviceSystem.newsItems()) phoneCard(title, body)
            }
            PhoneApp.MEDSOS -> {
                for ((user, post) in serviceSystem.socialFeed()) phoneCard(user, post)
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
                    Label("Karyawan: $hired/$maxSlot slot. Slot nambah tiap level bengkel naik — level naik dari EXP servis yang beres.", smallStyle).apply { setWrap(true) }
                ).width(324f).left().padBottom(6f).row()
                for (emp in serviceSystem.employees.getAllCandidates()) {
                    val info = "${emp.name} — ${emp.specialty.displayName}\n" +
                        "Lv.${emp.skillLevel} • ${fmtRp(emp.dailySalary)}/hari" +
                        if (emp.hired) " (bekerja)" else ""
                    val row = Table().apply {
                        background = themeCardAlt
                        pad(8f, 10f, 8f, 10f)
                    }
                    row.add(Label(info, smallStyle).apply { setWrap(true) }).width(186f).left().padRight(8f)
                    if (!emp.hired) {
                        row.add(actionButton("REKRUT", styleGreen) {
                            phoneAction { serviceSystem.hireMechanic(emp.id) }
                        }).size(116f, 48f)
                    } else {
                        row.add(actionButton(if (emp.skillLevel >= 5) "SKILL MAX" else "LATIH", styleBlue) {
                            phoneAction { serviceSystem.trainMechanic(emp.id) }
                        }).size(116f, 48f)
                    }
                    phoneContentTable.add(row).width(324f).left().padBottom(8f).row()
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
                phoneCard(
                    "Uang: ${fmtRp(eco.money)}",
                    "Semua hasil servis masuk ke saldo Uang ini.\n" +
                        "Sisa Utang: ${fmtRp(eco.debt)}\n" +
                        "Tunggakan: ${fmtRp(eco.unpaidBills)}\n" +
                        "Sewa minggu ${fmtRp(eco.weeklyRentCost)} (akhir Hari ${eco.nextWeeklyRentDay(serviceSystem.dayCycle.currentDay)})\n" +
                        "Sewa bulan ${fmtRp(eco.monthlyRentCost)} (akhir Hari ${eco.nextMonthlyRentDay(serviceSystem.dayCycle.currentDay)})"
                )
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
                        syncPlayerPosition()
                        serviceSystem.saveCurrentProgress()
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
            PhoneApp.UPGRADE -> {
                val prog = serviceSystem.progression
                val money = serviceSystem.economy.money
                val expNeed = prog.expForNextWorkshopLevel
                val servicesLeft = servicesToNextWorkshopLevel()
                // Header: level + EXP + uang, ringkas selebar layar HP.
                val headerCard = Table().apply {
                    background = themeCardAlt
                    pad(10f, 12f, 10f, 12f)
                }
                headerCard.add(
                    Label("${serviceSystem.workshopName} — Lv.${prog.workshopLevel}", promptStyle).apply { setWrap(true) }
                ).width(300f).left().row()
                headerCard.add(
                    Label(
                        if (servicesLeft > 0)
                            "EXP ${prog.workshopExp}/$expNeed — $servicesLeft servis lagi ke Lv.${prog.workshopLevel + 1}"
                        else
                            "EXP ${prog.workshopExp}/$expNeed — sebentar lagi naik ke Lv.${prog.workshopLevel + 1}",
                        smallStyle
                    ).apply { setWrap(true) }
                ).width(300f).left().padTop(2f).row()
                val expFill = Image(roundedDrawable(Color(0.95f, 0.60f, 0.16f, 1f), 8)).apply {
                    setOrigin(0f, 0f)
                    scaleX = if (expNeed > 0)
                        (prog.workshopExp.toFloat() / expNeed).coerceIn(0.02f, 1f) else 1f
                }
                val expBar = Table().apply {
                    background = roundedDrawable(Color(0.08f, 0.11f, 0.16f, 0.95f), 8)
                    pad(3f)
                    add(expFill).width(288f).height(12f).left()
                }
                headerCard.add(expBar).width(300f).left().padTop(6f).row()
                headerCard.add(
                    Label("Uang: ${fmtRp(money)}", smallStyle).apply { setWrap(true) }
                ).width(300f).left().padTop(6f).row()
                headerCard.add(
                    Label(
                        "Tiap servis yang beres nambah 10 EXP. Level naik, fasilitas baru kebuka — tinggal bangun pakai uang di bawah ini.",
                        compactWhiteStyle
                    ).apply { setWrap(true) }
                ).width(300f).left().padTop(4f).row()
                phoneContentTable.add(headerCard).width(324f).left().padBottom(10f).row()

                // Konfirmasi beli: muncul di atas daftar, tidak menutup HP.
                pendingFacility?.let { f ->
                    val confirmCard = Table().apply {
                        background = themeCardAlt
                        pad(10f, 12f, 10f, 12f)
                    }
                    confirmCard.add(
                        Label("Bangun ${f.displayName}?", promptStyle).apply { setWrap(true) }
                    ).width(300f).left().row()
                    confirmCard.add(
                        Label(
                            "Harganya ${fmtRp(f.cost)}. Uangmu sekarang ${fmtRp(money)}, " +
                                "jadi sisa uang setelah bangun: ${fmtRp(money - f.cost)}.",
                            smallStyle
                        ).apply { setWrap(true) }
                    ).width(300f).left().padTop(4f).row()
                    val confirmRow = Table()
                    confirmRow.add(actionButton("YA, BANGUN", styleGreen) {
                        pendingFacility = null
                        phoneAction { serviceSystem.buyFacilityUpgrade(f) }
                    }).size(148f, 48f).padRight(12f)
                    confirmRow.add(actionButton("BATAL", styleDark) {
                        pendingFacility = null
                        phoneStatusLabel.setText("Oke, dibatalkan. Uangmu tetap utuh.")
                        rebuildPhoneContent()
                    }).size(148f, 48f)
                    confirmCard.add(confirmRow).left().padTop(10f).row()
                    phoneContentTable.add(confirmCard).width(324f).left().padBottom(10f).row()
                }

                for (f in WorkshopFacilityUpgrade.entries) {
                    val owned = prog.hasFacility(f)
                    val unlocked = prog.workshopLevel >= f.minWorkshopLevel
                    val affordable = money >= f.cost
                    val card = Table().apply {
                        background = themeCardAlt
                        pad(10f, 12f, 10f, 12f)
                    }
                    card.add(
                        Label(f.displayName, promptStyle).apply { setWrap(true) }
                    ).width(300f).left().row()
                    card.add(
                        Label("Syarat Bengkel Lv.${f.minWorkshopLevel}  •  ${fmtRp(f.cost)}", smallStyle)
                            .apply { setWrap(true) }
                    ).width(300f).left().padTop(2f).row()
                    card.add(
                        Label("${f.description}\nManfaat: ${f.benefitLabel}", compactWhiteStyle)
                            .apply { setWrap(true) }
                    ).width(300f).left().padTop(4f).row()
                    when {
                        owned -> card.add(
                            Label("Sudah Dibeli — sudah terpasang di bengkelmu.", compactGreenStyle)
                                .apply { setWrap(true) }
                        ).width(300f).left().padTop(8f).row()
                        !unlocked -> card.add(
                            Label(
                                "Terkunci — butuh Bengkel Lv.${f.minWorkshopLevel} dulu. " +
                                    "Terus beresin servis ya, EXP-nya ngumpul sendiri.",
                                compactRedStyle
                            ).apply { setWrap(true) }
                        ).width(300f).left().padTop(8f).row()
                        else -> {
                            val actionRow = Table()
                            actionRow.add(
                                Label(
                                    if (affordable) "Tersedia — siap dibangun."
                                    else "Tersedia, tapi uang kurang ${fmtRp(f.cost - money)} lagi.",
                                    if (affordable) compactGreenStyle else compactRedStyle
                                ).apply { setWrap(true) }
                            ).width(186f).left().padRight(10f)
                            if (affordable) {
                                actionRow.add(actionButton("BELI", styleOrange) {
                                    pendingFacility = f
                                    phoneStatusLabel.setText("")
                                    rebuildPhoneContent()
                                    // Kartu konfirmasi ada di atas daftar: gulir ke atas
                                    // supaya langsung terlihat, tidak tersembunyi di bawah.
                                    phoneScrollPane?.let {
                                        it.validate(); it.scrollY = 0f; it.updateVisualScroll()
                                    }
                                }).size(112f, 48f)
                            } else {
                                // Tampak nonaktif; diketuk tetap menjelaskan kekurangannya.
                                actionRow.add(actionButton("BELI", styleDark) {
                                    phoneStatusLabel.setText(
                                        "Uangmu belum cukup buat ${f.displayName}. " +
                                            "Kurang ${fmtRp(f.cost - money)} lagi — beresin beberapa servis dulu ya."
                                    )
                                }).size(112f, 48f)
                            }
                            card.add(actionRow).left().padTop(8f).row()
                        }
                    }
                    phoneContentTable.add(card).width(324f).left().padBottom(10f).row()
                }
            }
            PhoneApp.ATUR -> {
                // Nama bengkel (v11): tampil di papan fasad, header HP, HUD.
                val nameCard = Table().apply {
                    background = themeCardAlt
                    pad(10f, 12f, 10f, 12f)
                }
                nameCard.add(Label("Nama Bengkel", promptStyle).apply { setWrap(true) })
                    .width(300f).left().row()
                nameCard.add(
                    Label(serviceSystem.workshopName, labelStyle).apply { setWrap(true) }
                ).width(300f).left().padTop(2f).row()
                nameCard.add(
                    Label(
                        "Nama ini yang tampil di papan depan bengkelmu. " +
                            "Mau ganti biar makin terasa punyamu sendiri? Boleh banget.",
                        compactWhiteStyle
                    ).apply { setWrap(true) }
                ).width(300f).left().padTop(4f).row()
                if (!editingWorkshopName) {
                    nameCard.add(actionButton("GANTI NAMA", styleOrange) {
                        editingWorkshopName = true
                        workshopNameField.text = serviceSystem.workshopName
                        workshopNameErrorLabel.setText("")
                        rebuildPhoneContent()
                        hudStage.keyboardFocus = workshopNameField
                        workshopNameField.cursorPosition = workshopNameField.text.length
                        // Fokus programatik tidak otomatis membuka keyboard Android.
                        Gdx.input.setOnscreenKeyboardVisible(true)
                    }).width(300f).height(48f).left().padTop(10f).row()
                } else {
                    nameCard.add(workshopNameField).width(300f).height(52f).left().padTop(10f).row()
                    nameCard.add(
                        Label("Maksimal 24 karakter.", compactWhiteStyle).apply { setWrap(true) }
                    ).width(300f).left().padTop(4f).row()
                    nameCard.add(workshopNameErrorLabel).width(300f).left().padTop(2f).row()
                    val nameBtnRow = Table()
                    nameBtnRow.add(actionButton("SIMPAN", styleGreen) {
                        confirmWorkshopRename()
                    }).size(144f, 48f).padRight(12f)
                    nameBtnRow.add(actionButton("BATAL", styleDark) {
                        editingWorkshopName = false
                        workshopNameErrorLabel.setText("")
                        hudStage.keyboardFocus = null
                        Gdx.input.setOnscreenKeyboardVisible(false)
                        phoneStatusLabel.setText("Oke, namanya tetap ${serviceSystem.workshopName} saja.")
                        rebuildPhoneContent()
                    }).size(144f, 48f)
                    nameCard.add(nameBtnRow).left().padTop(10f).row()
                }
                phoneContentTable.add(nameCard).width(324f).left().padTop(6f).padBottom(14f).row()
                // Atur HUD juga bisa dari HP: geser tombol lalu simpan.
                val hudCard = Table().apply {
                    background = themeCardAlt
                    pad(10f, 12f, 10f, 12f)
                }
                hudCard.add(Label("Atur HUD Tombol", promptStyle).apply { setWrap(true) })
                    .width(300f).left().row()
                hudCard.add(
                    Label(
                        "Geser analog dan semua tombol HUD ke posisi paling " +
                            "nyaman buat jempolmu, lalu simpan.",
                        compactWhiteStyle
                    ).apply { setWrap(true) }
                ).width(300f).left().padTop(4f).row()
                hudCard.add(actionButton("ATUR HUD", styleOrange) { openHudEditor() })
                    .width(300f).height(48f).left().padTop(10f).row()
                phoneContentTable.add(hudCard).width(324f).left().padBottom(14f).row()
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
                            "(mengikuti arah jari), tahan tombol ikon orang berlari untuk lari, " +
                            "tombol ikon kunci inggris untuk interaksi. " +
                            "Keyboard: WASD + Shift lari, E aksi, F buka/tutup, H HP, I tas.",
                        smallStyle
                    ).apply { setWrap(true) }
                ).width(324f).left().row()
                phoneContentTable.add(actionButton("SIMPAN GAME", styleGreen) {
                    syncPlayerPosition()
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
        card.add(
            modernHeader("TS", inventoryTitleLabel, chipTeal,
                actionButton("X", styleRed) { toggleInventory(false) })
        ).fillX().padBottom(12f).row()
        card.add(inventoryContentTable).expand().fill().top().left()
        return dimContainer(card)
    }

    private fun rebuildInventoryContent() {
        inventoryTitleLabel.setText("TAS ${serviceSystem.playerName.uppercase()}")
        inventoryContentTable.clearChildren()
        val inv = serviceSystem.inventory
        val slotRow = Table()
        slotRow.add(infoChip("Slot ${inv.usedSlots}/${inv.capacity}", chipOrange)).padRight(8f)
        slotRow.add(
            infoChip(
                inv.nextCapacity?.let { "Upgrade $it slot • ${fmtRp(inv.nextUpgradeCost ?: 0)}" }
                    ?: "Kapasitas maksimum", chipDark
            )
        )
        slotRow.add(infoChip("Uang ${fmtRp(serviceSystem.economy.money)}")).padLeft(8f)
        inventoryContentTable.add(slotRow).left().padBottom(10f).row()
        panelStatusRow(556f)?.let {
            inventoryContentTable.add(it).width(556f).left().padBottom(10f).row()
        }

        val grid = Table()
        for (i in 0 until inv.capacity) {
            val item = inv.itemAt(i)
            val label = if (item != null) "${i + 1}. ${item.shortName}" else "${i + 1}. —"
            grid.add(actionButton(label, if (i == selectedSlot) styleSlotSel else styleSlot) {
                selectedSlot = i
                rebuildInventoryContent()
            }).size(102f, 56f).pad(3f)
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
        val detailCard = Table().apply {
            background = themeCardAlt
            pad(9f, 13f, 9f, 13f)
            add(Label(detail, smallStyle).apply { setWrap(true) }).width(514f).left()
        }
        inventoryContentTable.add(detailCard).width(540f).left().padBottom(12f).row()

        val actions = Table()
        actions.add(actionButton("PAKAI DI BENGKEL", if (selected != null) styleGreen else styleDark) {
            if (selected != null && selectedSlot >= 0) {
                serviceSystem.useInventoryItem(selectedSlot)
                panelStatusMessage = serviceSystem.lastStatusMessage
                rebuildInventoryContent(); refreshHudText()
            } else {
                panelStatusMessage = "Slot kosong — ketuk slot berisi barang dulu, atau beli di Toko Bangunan Maju Jaya."
                rebuildInventoryContent()
            }
        }).size(262f, 50f).padRight(10f)
        actions.add(actionButton("JUAL KE TOKO", if (selected != null) styleOrange else styleDark) {
            if (selected != null && selectedSlot >= 0) {
                serviceSystem.sellInventoryItem(selectedSlot)
                panelStatusMessage = serviceSystem.lastStatusMessage
                rebuildInventoryContent(); refreshHudText()
            } else {
                panelStatusMessage = "Slot kosong — tidak ada barang yang bisa dijual."
                rebuildInventoryContent()
            }
        }).size(262f, 50f)
        inventoryContentTable.add(actions).left().row()
    }

    // ------------------------------------------------------------------
    // Overlay: toko (kasir)
    // ------------------------------------------------------------------

    private fun buildShopOverlay(): Table {
        val card = overlayCard(736f)
        card.add(
            modernHeader("TB", Label("TOKO BANGUNAN MAJU JAYA", titleStyle), chipOrange,
                actionButton("X", styleRed) { toggleShop(false) })
        ).fillX().padBottom(10f).row()
        card.add(shopContentTable).expand().fill().top().left()
        return dimContainer(card)
    }

    private fun rebuildShopContent() {
        shopContentTable.clearChildren()
        val inv = serviceSystem.inventory
        shopContentTable.add(
            Label(
                "Kasir: \"Selamat datang, Mas ${serviceSystem.playerName}! Silakan belanja.\"",
                smallStyle
            ).apply { setWrap(true) }
        ).width(680f).left().padBottom(8f).row()
        val chipRow = Table()
        chipRow.add(infoChip("Uang ${fmtRp(serviceSystem.economy.money)}", chipOrange)).padRight(8f)
        chipRow.add(infoChip("Tas ${inv.usedSlots}/${inv.capacity} slot")).padRight(8f)
        chipRow.add(infoChip("Stok cadang ${serviceSystem.partsStock}", chipDark))
        shopContentTable.add(chipRow).left().padBottom(10f).row()
        panelStatusRow(680f)?.let {
            shopContentTable.add(it).width(680f).left().padBottom(10f).row()
        }

        val upgradeText = inv.nextCapacity?.let {
            "UPGRADE TAS: ${inv.capacity} → $it SLOT (${fmtRp(inv.nextUpgradeCost ?: 0)})"
        } ?: "TAS SUDAH MAKSIMUM (${inv.capacity} SLOT)"
        shopContentTable.add(actionButton(upgradeText, styleOrange) {
            serviceSystem.upgradeInventory()
            panelStatusMessage = serviceSystem.lastStatusMessage
            rebuildShopContent(); refreshHudText()
        }).width(680f).height(50f).padBottom(12f).row()

        val grid = Table()
        ShopItem.entries.forEachIndexed { i, item ->
            val cell = Table().apply {
                background = themeCardAlt
                pad(7f, 9f, 7f, 9f)
            }
            cell.add(
                Label("${item.displayName}\n${fmtRp(serviceSystem.shopPrice(item))} • stok +${item.partsValue}", smallStyle).apply { setWrap(true) }
            ).width(208f).left()
            cell.add(actionButton("BELI", styleGreen) {
                serviceSystem.buyShopItem(item)
                panelStatusMessage = serviceSystem.lastStatusMessage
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
    // Overlay: warteg (14.1.0)
    // ------------------------------------------------------------------

    private fun buildWartegOverlay(): Table {
        val card = overlayCard(736f)
        card.add(
            modernHeader("WR", Label("WARTEG SARI RASA", titleStyle), chipOrange,
                actionButton("X", styleRed) { toggleWarteg(false) })
        ).fillX().padBottom(10f).row()
        card.add(wartegContentTable).expand().fill().top().left()
        return dimContainer(card)
    }

    private fun rebuildWartegContent() {
        wartegContentTable.clearChildren()
        val survival = serviceSystem.saveLoad.survival
        wartegContentTable.add(
            Label(
                "${world3D.wartegVendorName}: \"Halo, Mas ${serviceSystem.playerName}! Capek habis servis? " +
                    "Makan dulu sini, lauknya masih hangat.\"",
                smallStyle
            ).apply { setWrap(true) }
        ).width(680f).left().padBottom(8f).row()
        val chipRow = Table()
        chipRow.add(infoChip("Uang ${fmtRp(serviceSystem.economy.money)}", chipOrange)).padRight(8f)
        chipRow.add(infoChip("Makan ${survival.makan.roundToInt()}")).padRight(8f)
        chipRow.add(infoChip("Minum ${survival.minum.roundToInt()}")).padRight(8f)
        chipRow.add(infoChip("Darah ${survival.darah.roundToInt()}", chipDark))
        wartegContentTable.add(chipRow).left().padBottom(10f).row()
        panelStatusRow(680f)?.let {
            wartegContentTable.add(it).width(680f).left().padBottom(10f).row()
        }
        val grid = Table()
        WartegItem.entries.forEachIndexed { i, item ->
            val cell = Table().apply {
                background = themeCardAlt
                pad(7f, 9f, 7f, 9f)
            }
            val efek = buildString {
                if (item.tambahMakan > 0) append("Makan +${item.tambahMakan.roundToInt()} ")
                if (item.tambahMinum > 0) append("Minum +${item.tambahMinum.roundToInt()} ")
                if (item.tambahDarah > 0) append("Darah +${item.tambahDarah.roundToInt()}")
            }.trim()
            cell.add(
                Label("${item.displayName}\n${fmtRp(item.harga)} • $efek", smallStyle).apply { setWrap(true) }
            ).width(208f).left()
            cell.add(actionButton("BELI", styleGreen) {
                val result = survival.beliDanKonsumsi(item, serviceSystem.economy)
                panelStatusMessage = when (result.status) {
                    WartegPurchaseStatus.BERHASIL ->
                        "${world3D.wartegVendorName}: \"Silakan, ${item.displayName}-nya!\" Makan ${survival.makan.roundToInt()}, Minum ${survival.minum.roundToInt()}, Darah ${survival.darah.roundToInt()}."
                    WartegPurchaseStatus.UANG_TIDAK_CUKUP ->
                        "Uangmu kurang untuk ${item.displayName} (${fmtRp(item.harga)})."
                    WartegPurchaseStatus.SUDAH_PENUH ->
                        "Kamu sudah kenyang/penuh untuk ${item.displayName}."
                }
                if (result.berhasil) serviceSystem.saveCurrentProgress()
                rebuildWartegContent(); refreshHudText()
            }).size(102f, 48f)
            grid.add(cell).pad(2f, 1f, 6f, 1f)
            if (i % 2 == 1) grid.row()
        }
        wartegContentTable.add(grid).left().row()
        wartegContentTable.add(
            Label("Servis kendaraan menguras Makan & Minum (dasar -10, makin sulit makin besar). Kalau lapar/haus, darah berkurang.", smallStyle)
                .apply { setWrap(true) }
        ).width(680f).left().padTop(10f).row()
    }

    fun openWartegPreview() = toggleWarteg(true)
    fun teleportPreview(x: Float, z: Float, yaw: Float) {
        closeAllOverlays()
        playerController.teleportTo(x, z, yaw)
    }
    fun survivalPreview(makan: Float, minum: Float, darah: Float) {
        serviceSystem.saveLoad.survival.restoreState(makan, minum, darah)
        refreshHudText()
    }

    // ------------------------------------------------------------------
    // Overlay: panel kelola (cerita/quest/keuangan/upgrade/karyawan/peta)
    // ------------------------------------------------------------------

    private fun buildManagementOverlay(): Table {
        val container = Table().apply {
            setFillParent(true)
            touchable = Touchable.enabled
            pad(34f, 52f, 34f, 52f)
            background = dimDrawable
        }
        val card = Table().apply {
            background = themeCard
            pad(16f, 20f, 16f, 20f)
        }
        val header = modernHeader(
            "PB", Label("PUSAT BENGKEL", titleStyle), chipOrange,
            actionButton("TUTUP", styleRed) { toggleManagementPanel(false) },
            rightWidth = 116f
        )

        val tabBar = Table().apply { padTop(10f); padBottom(12f) }
        managementTabBar = tabBar
        rebuildManagementTabs()

        card.add(header).fillX().row()
        card.add(tabBar).left().row()
        card.add(divider()).fillX().height(2f).padBottom(10f).row()
        val manageScroll = ScrollPane(managementContentTable, scrollStyle).apply {
            setScrollingDisabled(true, false)
            setFadeScrollBars(true)
        }
        card.add(manageScroll).expand().fill().top().left()
        container.add(shadowWrap(card)).expand().fill()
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
        addTab("CERITA & QUEST", ManagementTab.STORY_QUEST, 184f)
        addTab("LOKASI KOTA", ManagementTab.WORLD_MAP, 148f)
        addTab("KEUANGAN", ManagementTab.FINANCE, 138f)
        addTab("UPGRADE & ALAT", ManagementTab.UPGRADES, 198f)
        addTab("KARYAWAN", ManagementTab.EMPLOYEES, 152f)
    }

    private fun manageAction(action: () -> Unit) {
        action()
        panelStatusMessage = serviceSystem.lastStatusMessage
        rebuildManagementContent()
        refreshHudText()
    }

    private fun rebuildManagementContent() {
        rebuildManagementTabs()
        managementContentTable.clearChildren()
        panelStatusRow(1040f)?.let {
            managementContentTable.add(it).width(1040f).left().padBottom(10f).row()
        }
        when (currentTab) {
            ManagementTab.WORLD_MAP -> {
                managementContentTable.add(
                    Label("Lokasi saat ini: ${currentLocation.displayName.replace("Raka", serviceSystem.playerName)} — pilih area untuk berpindah cepat:", promptStyle).apply { setWrap(true) }
                ).width(1040f).left().padBottom(10f).row()
                for (loc in CityLocation.entries) {
                    managementContentTable.add(actionButton("Pergi ke ${loc.displayName.replace("Raka", serviceSystem.playerName)}") {
                        currentLocation = loc
                        playerController.teleportTo(loc.spawnX, loc.spawnZ, loc.spawnYaw)
                        syncPlayerPosition()
                        serviceSystem.saveCurrentProgress()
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
                    // v9: pilihan cerita hanya lewat dialog NPC tujuan,
                    // panel ini hanya memberi petunjuk siapa yang ditemui.
                    val npcName = when (serviceSystem.story.currentNodeNpcId()) {
                        "wijaya" -> "Pak Wijaya (trotoar barat bengkel)"
                        "ratna" -> "Bu Ratna (Toko Suku Cadang)"
                        "bara" -> "Bara (Bengkel Pesaing)"
                        "paman" -> "Paman Darma (trotoar barat bengkel, catatan meja kerja)"
                        else -> node.speaker.replace("Raka", serviceSystem.playerName)
                    }
                    managementContentTable.add(
                        Label(
                            "Cerita berikutnya dibahas langsung dengan $npcName. " +
                                "Datangi beliau (ikuti tanda ! di atas kepala), tekan AKSI saat prompt BICARA muncul, " +
                                "lalu pilih jawabanmu di dialog.",
                            smallStyle
                        ).apply { setWrap(true) }
                    ).width(1040f).left().padBottom(12f).row()
                }
                managementContentTable.add(Label("DAFTAR QUEST (MAIN & SIDE):", promptStyle)).left().padBottom(6f).row()
                serviceSystem.quests.getAllQuests().forEach { q ->
                    val prefix = if (q.definition.category == QuestCategory.MAIN_QUEST) "[MAIN]" else "[SIDE]"
                    val stageText = when (q.stage) {
                        QuestStage.LOCKED -> "terkunci"
                        QuestStage.NEED_INTRO -> "temui ${q.definition.npcName}"
                        QuestStage.IN_PROGRESS -> "berjalan ${q.currentValue}/${q.definition.targetValue}"
                        QuestStage.READY_TO_TURN_IN -> "SIAP diserahkan ke ${q.definition.npcName}!"
                        QuestStage.COMPLETED -> "selesai"
                    }
                    val line = "$prefix ${q.definition.title} ($stageText) - " +
                        "${serviceSystem.quests.objectiveHint(q)} | Hadiah: ${fmtRp(q.definition.reward.money)} + ${q.definition.reward.xp} XP"
                    managementContentTable.add(Label(line, smallStyle).apply { setWrap(true) })
                        .width(1040f).left().padBottom(4f).row()
                }
            }
            ManagementTab.FINANCE -> {
                val eco = serviceSystem.economy
                val dailyElec = eco.baseElectricityCost + (serviceSystem.progression.getOwnedUpgrades().size * EconomySystem.ELECTRICITY_PER_EQUIPMENT)
                val dailySalary = serviceSystem.employees.getTotalDailySalaries()
                managementContentTable.add(
                    Label("Uang: ${fmtRp(eco.money)} | Sisa Utang: ${fmtRp(eco.debt)}", promptStyle).apply { setWrap(true) }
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
                val reportCard = Table().apply {
                    background = themeCardAlt
                    pad(10f, 14f, 10f, 14f)
                    add(Label("REKAP HARIAN", promptStyle)).left().row()
                    add(Label(reportText, smallStyle).apply { setWrap(true) })
                        .width(1000f).left().padTop(4f)
                }
                managementContentTable.add(reportCard).width(1040f).left()
            }
            ManagementTab.UPGRADES -> {
                val prog = serviceSystem.progression
                val speedPct = (prog.getTotalSpeedMultiplier() * 100f).roundToInt() / 100f
                val servicesLeft = servicesToNextWorkshopLevel()
                managementContentTable.add(
                    Label(
                        "Bengkel Lv.${prog.workshopLevel} • EXP ${prog.workshopExp}/${prog.expForNextWorkshopLevel}" +
                            (if (servicesLeft > 0) " ($servicesLeft servis lagi ke Lv.${prog.workshopLevel + 1})" else "") +
                            " | Level ${serviceSystem.playerName}: Lv.${prog.mechanicLevel} " +
                            "(${prog.mechanicXp}/${prog.xpForNextLevel} XP) | Kecepatan kerja: ${speedPct}x",
                        promptStyle
                    ).apply { setWrap(true) }
                ).width(1040f).left().padBottom(10f).row()
                val ownedFacilities = prog.getOwnedFacilities()
                val facilityInfo = Table().apply {
                    background = themeCardAlt
                    pad(10f, 14f, 10f, 14f)
                    add(
                        Label(
                            "Level bengkel sekarang naik dari EXP — tiap servis yang beres dapat 10 EXP, " +
                                "jadi nggak bisa dibeli pakai uang. Fasilitas baru kebuka tiap level naik; " +
                                "bangunnya lewat aplikasi Upgrade di HP ya. " +
                                if (ownedFacilities.isEmpty())
                                    "Sejauh ini belum ada fasilitas tambahan yang dibangun."
                                else
                                    "Yang sudah kamu punya: " +
                                        ownedFacilities.joinToString(", ") { it.displayName } + ".",
                            smallStyle
                        ).apply { setWrap(true) }
                    ).width(1000f).left()
                }
                managementContentTable.add(facilityInfo).width(1040f).left().padBottom(14f).row()
                managementContentTable.add(
                    Label("Peralatan bengkel:", promptStyle)
                ).left().padBottom(8f).row()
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

    /** setText hanya bila berubah: hindari relayout label tiap refresh. */
    private fun Label.setTextIfChanged(newText: String) {
        if (text.toString() != newText) setText(newText)
    }

    private fun refreshHudText() {
        updateQuestMarker()
        val prog = serviceSystem.progression
        // Peralatan upgrade muncul di bengkel setelah terbeli.
        world3D.setUpgradeVisuals(
            prog.hasUpgrade(WorkshopUpgradeType.KOMPRESOR_PRO),
            prog.hasUpgrade(WorkshopUpgradeType.DONGKRAK_HIDROLIK),
            prog.hasUpgrade(WorkshopUpgradeType.ALAT_CAT_POLES),
            prog.hasUpgrade(WorkshopUpgradeType.SCANNER_INJEKSI)
        )
        // Fasilitas terbeli (kantin, ruang tunggu AC, dst.) tampil di dunia.
        world3D.setFacilityVisuals(prog.getOwnedFacilities())
        // Papan fasad + judul objective mengikuti nama bengkel pemain.
        world3D.setWorkshopName(serviceSystem.workshopName)
        objectiveTitleLabel.setTextIfChanged(serviceSystem.workshopName.uppercase())
        // Naik level bengkel: banner meriah singkat, tidak memblokir kontrol.
        // Refresh pertama setelah load hanya mencatat level (tanpa banner).
        val prevLevel = lastKnownWorkshopLevel
        if (prevLevel == null || prog.workshopLevel < prevLevel) {
            lastKnownWorkshopLevel = prog.workshopLevel
        } else if (prog.workshopLevel > prevLevel) {
            lastKnownWorkshopLevel = prog.workshopLevel
            val unlocked = WorkshopFacilityUpgrade.entries
                .firstOrNull { it.minWorkshopLevel == prog.workshopLevel }
            levelUpTitle.setText("NAIK LEVEL! Bengkel Lv.${prog.workshopLevel}")
            levelUpSub.setText(
                if (unlocked != null)
                    "Kerja bagus! Fasilitas ${unlocked.displayName} sekarang sudah kebuka — " +
                        "cek aplikasi Upgrade di HP kalau mau langsung dibangun."
                else
                    "Kerja bagus! Bengkelmu makin dipercaya pelanggan. " +
                        "Jangan lupa cek aplikasi Upgrade di HP ya."
            )
            levelUpTimer = 3.5f
            levelUpPanel.isVisible = true
        }
        val eco = serviceSystem.economy
        val clock = serviceSystem.dayCycle.getFormattedClock()
        clockLabel.setTextIfChanged(clock)
        phoneClockLabel.setTextIfChanged(clock)
        // Kiri atas hanya uang; rep/cadang tampil di panel QUEST.
        moneyLabel.setTextIfChanged("Uang ${fmtRp(eco.money)}")
        questInfoLabel.setTextIfChanged(
            "Rep ${prog.reputation} • Cadang ${serviceSystem.partsStock} • " +
                "Uang ${fmtRp(eco.money)}"
        )
        levelLabel.setTextIfChanged(
            "Bengkel Lv.${prog.workshopLevel} • EXP ${prog.workshopExp}/${prog.expForNextWorkshopLevel}\n" +
                "Kary. ${serviceSystem.employees.getHiredEmployees().size}/${prog.workshopLevel} • " +
                "${serviceSystem.playerName} Lv.${prog.mechanicLevel}"
        )
        workshopExpFill.scaleX = if (prog.expForNextWorkshopLevel > 0)
            (prog.workshopExp.toFloat() / prog.expForNextWorkshopLevel).coerceIn(0.02f, 1f)
        else 1f
        val open = serviceSystem.isWorkshopOpen
        val queue = serviceSystem.queue
        val desiredStatusStyle = if (open) compactGreenStyle else compactRedStyle
        if (statusLabel.style !== desiredStatusStyle) statusLabel.style = desiredStatusStyle
        statusLabel.setTextIfChanged(
            if (open) {
                // v13: urutan antrean nyata (aktif dulu, lalu FIFO),
                // maks 3 nama supaya panel tidak membengkak.
                val ordered = listOfNotNull(serviceSystem.activeOrder) + queue
                if (ordered.isEmpty()) {
                    "• BENGKEL BUKA — antrean kosong"
                } else {
                    val lines = ordered.take(3).mapIndexed { i, o ->
                        "${i + 1}. ${o.customerName} — ${o.requestedService.displayName}" + when {
                            o === serviceSystem.activeOrder -> " (servis)"
                            o.phase == CustomerPhase.ARRIVING -> " (masuk)"
                            i == 0 && o.vehicleInBay -> " (di bay)"
                            else -> " (parkir)"
                        }
                    }
                    val more = if (ordered.size > 3) "\n+${ordered.size - 3} lagi antre" else ""
                    "• BENGKEL BUKA — antrean ${ordered.size}:\n" +
                        lines.joinToString("\n") + more
                }
            } else {
                "• BENGKEL TUTUP"
            }
        )
        if (lastWorkshopOpen != open) {
            lastWorkshopOpen = open
            openCloseButton.setText(if (open) "TUTUP" else "BUKA")
            openCloseButton.style = if (open) styleHudRed else styleHudGreen
        }

        val objectives = serviceSystem.objectiveLines()
        objectiveLabels.forEachIndexed { i, label ->
            label.setTextIfChanged(objectives.getOrElse(i) { "" })
            val desired = when {
                objectives.getOrNull(i)?.startsWith("[x]") == true -> objectiveDoneStyle
                objectives.getOrNull(i)?.startsWith("[!]") == true -> objectiveUrgentStyle
                else -> objectiveNormalStyle
            }
            if (label.style !== desired) label.style = desired
        }

        val active = serviceSystem.activeOrder
        val front = serviceSystem.frontOrder
        jobLabel.setTextIfChanged(
            when {
                active != null -> {
                    val pct = (active.progressRatio * 100f).toInt()
                    val statusText = when (active.status) {
                        ServiceTaskStatus.WAITING_IN_QUEUE -> active.phase.label
                        ServiceTaskStatus.IN_SERVICE -> "dikerjakan $pct%"
                        ServiceTaskStatus.READY_FOR_PICKUP ->
                            "ke kasir bayar +${fmtRp(active.totalPrice)}"
                    }
                    "Servis: ${active.vehicleModel} — ${active.requestedService.displayName} (${active.severity.label}), $statusText"
                }
                front != null ->
                    "${front.customerName} ${front.phase.label}: ${front.vehicleModel}, minta ${front.requestedService.displayName}."
                open -> "Garasi kosong. Tunggu pelanggan datang membawa kendaraannya."
                else -> "Belum ada pelanggan. Buka bengkel dulu."
            }
        )

        // Bar survival + peringatan lapar/haus (14.1.0).
        val survival = serviceSystem.saveLoad.survival
        darahValueLabel.setTextIfChanged("${survival.darah.roundToInt()}")
        makanValueLabel.setTextIfChanged("${survival.makan.roundToInt()}")
        minumValueLabel.setTextIfChanged("${survival.minum.roundToInt()}")
        survivalLabel.setTextIfChanged(
            when {
                survival.makanRendah && survival.minumRendah -> "[!] Lapar & haus! Ke Warteg Sari Rasa (barat bengkel)"
                survival.makanRendah -> "[!] Lapar! Ke Warteg Sari Rasa (barat bengkel)"
                survival.minumRendah -> "[!] Haus! Ke Warteg Sari Rasa (barat bengkel)"
                else -> ""
            }
        )
        makanFill.scaleX = (survival.makan / 100f).coerceIn(0.02f, 1f)
        minumFill.scaleX = (survival.minum / 100f).coerceIn(0.02f, 1f)
        darahFill.scaleX = (survival.darah / 100f).coerceIn(0.02f, 1f)

        val focused = interactionSystem.focusedTarget
        if (nearWarteg() && !anyOverlayOpen) {
            targetPromptLabel.setTextIfChanged("[ ${world3D.wartegVendorName} — Warteg Sari Rasa: BELI MAKAN/MINUM ]")
        } else if (focused != null && !anyOverlayOpen) {
            val actionHint = when (focused.kind) {
                InteractableKind.SERVICE_VEHICLE -> when (active?.status) {
                    null -> "Mulai Servis"
                    ServiceTaskStatus.IN_SERVICE -> "Sedang Servis"
                    ServiceTaskStatus.READY_FOR_PICKUP -> "Bayar di Kasir"
                    else -> "Interaksi"
                }
                InteractableKind.WORKSHOP_CASHIER -> when {
                    active?.status == ServiceTaskStatus.READY_FOR_PICKUP -> "Terima Bayaran"
                    serviceSystem.frontOrder?.phase == CustomerPhase.WAITING_SEATED &&
                        active == null -> "Mulai Servis"
                    else -> "Kasir Bengkel"
                }
                InteractableKind.WORKBENCH, InteractableKind.COMPRESSOR -> "Info Servis"
                InteractableKind.PARTS_RACK ->
                    "Restok +5 Suku Cadang (${fmtRp(serviceSystem.priceWithMarket(600))})"
                InteractableKind.SHOP_CASHIER -> "Belanja / Upgrade Tas"
                InteractableKind.PAMAN -> "BICARA"
                InteractableKind.QUEST_NPC -> "BICARA"
            }
            targetPromptLabel.setTextIfChanged("[ ${focused.label} — $actionHint ]")
        } else {
            targetPromptLabel.setTextIfChanged(if (anyOverlayOpen) "" else "+")
        }
        // Tinggi panel info mengikuti peringatan lapar/haus.
        if (hudElementActors.isNotEmpty()) applyHudLayout(hudActiveLayout)
    }

    /**
     * Progress bar servis + bubble pelanggan + kunci tombol (v10),
     * diperbarui tiap frame tanpa alokasi style/tekstur baru.
     */
    private fun updateServiceHud() {
        val active = serviceSystem.activeOrder
        val inService = active != null &&
            active.status == ServiceTaskStatus.IN_SERVICE
        serviceProgressPanel.isVisible = inService && !anyOverlayOpen
        if (inService && active != null) {
            val pct = (active.progressRatio * 100f).toInt().coerceIn(0, 100)
            val remaining = active.remainingServiceSec
            serviceProgressTitle.setTextIfChanged(
                "SERVIS ${active.requestedService.displayName.uppercase()} — " +
                    "${active.vehicleModel} (${active.customerName})"
            )
            serviceProgressDetail.setTextIfChanged(
                if (active.servicedByEmployee) {
                    "$pct% • sisa ${"%.0f".format(remaining)} detik • karyawan mengerjakan, kamu bebas bergerak"
                } else {
                    "$pct% • sisa ${"%.0f".format(remaining)} detik • kamu sedang bekerja — kontrol terkunci"
                }
            )
            serviceProgressFill.scaleX = active.progressRatio.coerceIn(0.02f, 1f)
        }

        // Kunci tombol selama pemain mengerjakan servis (PAUSE tetap bisa,
        // supaya tidak soft-lock: simpan/pengaturan tetap terjangkau).
        val locked = serviceSystem.isPlayerLockedByService
        val touchable = if (locked) Touchable.disabled else Touchable.enabled
        touchpad.touchable = touchable
        interactButton.touchable = touchable
        sprintButton.touchable = touchable
        openCloseButton.touchable = touchable
        lockableButtons.forEach { it.touchable = touchable }
        // Redup saat terkunci servis, tetap menghormati transparansi
        // pilihan pemain di Atur HUD.
        val lockFactor = if (locked) 0.45f else 1f
        val activeLayout = hudActiveLayout
        touchpad.color.a = activeLayout.getValue(HudElementId.JOYSTICK).alpha * lockFactor
        interactButton.color.a = activeLayout.getValue(HudElementId.ACTION).alpha * lockFactor
        sprintButton.color.a = activeLayout.getValue(HudElementId.SPRINT).alpha * lockFactor

        // Bubble ucapan pelanggan terdepan (jelaskan di kasir / bayar /
        // menunggu), diproyeksikan dari kepala NPC ke layar.
        val speaker = serviceSystem.frontOrder
        val bubble = if (speaker != null && !anyOverlayOpen) {
            world3D.customerBubble(speaker)
        } else null
        val headPos = speaker?.let { world3D.customerPersonPosition(it.id) }
        if (bubble == null || headPos == null) {
            bubblePanel.isVisible = false
            return
        }
        bubbleWorldPos.set(headPos.x, headPos.y + 2.05f, headPos.z)
        val toHead = Vector3(bubbleWorldPos).sub(camera.position)
        if (toHead.dot(camera.direction) <= 0.5f ||
            camera.position.dst(bubbleWorldPos) > 26f
        ) {
            bubblePanel.isVisible = false
            return
        }
        camera.project(
            bubbleWorldPos, 0f, 0f,
            Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()
        )
        // camera.project: y ke atas dari bawah layar, sama seperti
        // koordinat stage; skala langsung ke ukuran dunia stage.
        bubbleStagePos.set(
            bubbleWorldPos.x / Gdx.graphics.width * hudStage.viewport.worldWidth,
            bubbleWorldPos.y / Gdx.graphics.height * hudStage.viewport.worldHeight
        )
        bubbleLabel.setTextIfChanged(bubble)
        bubblePanel.pack()
        val stageW = hudStage.viewport.worldWidth
        val stageH = hudStage.viewport.worldHeight
        bubblePanel.setPosition(
            (bubbleStagePos.x - bubblePanel.width / 2f)
                .coerceIn(8f, (stageW - bubblePanel.width - 8f).coerceAtLeast(8f)),
            (bubbleStagePos.y + 10f)
                .coerceIn(8f, (stageH - bubblePanel.height - 8f).coerceAtLeast(8f))
        )
        bubblePanel.isVisible = true
    }

    override fun render(delta: Float) {
        val frameStartNanos = System.nanoTime()
        val clampedDelta = delta.coerceAtMost(0.05f)
        try {
            // Dunia & servis berhenti saat overlay/pause terbuka supaya
            // pelanggan tidak pergi selagi pemain membaca HP/toko.
            if (!anyOverlayOpen) {
                // physicsWorld.step() tidak dipanggil lagi: semua body
                // statis (massa 0), tidak ada dinamika yang perlu
                // disimulasikan per frame; raycast tetap bekerja karena
                // broadphase terisi saat body ditambahkan. Hemat CPU.
                // v10: selama pemain sendiri mengerjakan servis, kontrol
                // terkunci (joystick/kamera/tombol) sampai servis selesai.
                val locked = serviceSystem.isPlayerLockedByService
                if (locked && !wasPlayerLocked) {
                    // Berdiri di sisi lift menghadap kendaraan supaya
                    // animasi servis terbaca selama terkunci.
                    playerController.teleportTo(3.7f, 1.7f, -128f)
                    playerController.sprintHeld = false
                    showToast("Servis dimulai — fokus bekerja, kontrol terkunci sampai selesai.")
                }
                wasPlayerLocked = locked
                if (!locked) {
                    playerController.update(clampedDelta, touchpad)
                }
                serviceSystem.update(clampedDelta)
                // Survival 14.1.0: servis selesai oleh pemain menguras
                // makan/minum (-10 dasar, lebih besar bila sulit);
                // karyawan tidak menguras pemain.
                val svc = serviceSystem.activeOrder
                val inSvc = svc != null && svc.status == ServiceTaskStatus.IN_SERVICE
                if (prevServiceInService && svc != null && svc.id == prevServiceOrderId &&
                    svc.status == ServiceTaskStatus.READY_FOR_PICKUP && !svc.servicedByEmployee
                ) {
                    val drain = serviceSystem.saveLoad.survival.onServiceCompleted(svc)
                    showToast("Servis selesai! Energi terkuras: Makan & Minum -${drain.pengurangan.roundToInt()}")
                }
                prevServiceOrderId = svc?.id
                prevServiceInService = inSvc
                val survival = serviceSystem.saveLoad.survival
                val survResult = survival.update(clampedDelta)
                if (survResult.baruPingsan || survival.pingsan) {
                    survival.tanganiPingsan()
                    playerController.teleportTo(0f, 7.5f, -90f)
                    showToast("Kamu pingsan kelelahan! Bangun di bengkel, darah pulih sebagian. Makan & minum di Warteg Sari Rasa ya.")
                    serviceSystem.saveCurrentProgress()
                } else {
                    survivalWarnTimer -= clampedDelta
                    if ((survival.makanRendah || survival.minumRendah) && survivalWarnTimer <= 0f) {
                        survivalWarnTimer = 45f
                        showToast("Perut keroncongan... darah bisa berkurang. Mampir Warteg Sari Rasa di barat bengkel.")
                    }
                }
                interactionSystem.update()
                // Posisi terakhir untuk autosave momen penting (tanpa simpan per frame).
                positionSaveTimer += clampedDelta
                if (positionSaveTimer >= 2f) {
                    positionSaveTimer = 0f
                    syncPlayerPosition()
                }
            }

            val activeOrder = serviceSystem.activeOrder
            val beaconColor = activeOrder?.requestedService?.indicatorColor
                ?: Color(0.25f, 0.75f, 0.95f, 1f)
            val readyForPickup = activeOrder?.status == ServiceTaskStatus.READY_FOR_PICKUP
            world3D.updateVisualState(
                delta = clampedDelta,
                hourOfDay = serviceSystem.dayCycle.hourOfDay,
                beaconColor = beaconColor,
                readyForPickup = readyForPickup,
                orderedOrders = listOfNotNull(activeOrder) + serviceSystem.queue,
                activeOrder = activeOrder,
                advanceCustomers = !anyOverlayOpen,
                playerPosition = camera.position
            )
            // v13: kendaraan pelanggan sebelumnya selesai keluar ->
            // gerbang antrean dibuka, giliran berikutnya boleh masuk.
            for (exitedId in world3D.consumeExitedCustomerIds()) {
                serviceSystem.onCustomerVehicleExited(exitedId)
            }
            updateServiceHud()

            if (toastState.visible) {
                toastPanel.isVisible = toastState.update(clampedDelta)
            }
            if (levelUpTimer > 0f) {
                levelUpTimer -= clampedDelta
                if (levelUpTimer <= 0f) levelUpPanel.isVisible = false
            }
            hudRefreshTimer += clampedDelta
            if (hudRefreshTimer >= 0.25f) {
                hudRefreshTimer = 0f
                refreshHudText()
            }

            renderWorld3D()
        } catch (t: Throwable) {
            showToast("Error: ${t.javaClass.simpleName}: ${t.message ?: "tanpa pesan"}")
        }
        hudStage.act(clampedDelta)
        hudStage.draw()
        updateFpsCounter(delta)
        limitFrameRate(frameStartNanos)
    }

    override fun resize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            camera.viewportWidth = width.toFloat()
            camera.viewportHeight = height.toFloat()
            camera.update()
            hudStage.viewport.update(width, height, true)
            // Layout HUD fraksi layar: sesuaikan + clamp ke ukuran baru.
            applyHudLayout(hudActiveLayout)
            // Ukuran layar berubah: FBO dibuat ulang ukuran baru.
            disposeFrameBuffer()
            fboFailed = false
        }
    }

    private var disposed = false

    /** Aplikasi di-background (tombol Home/recents): simpan dulu. */
    override fun pause() {
        if (!disposed) {
            syncPlayerPosition()
            serviceSystem.saveCurrentProgress()
        }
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
        syncPlayerPosition()
        serviceSystem.saveCurrentProgress()
        playerController.dispose()
        hudStage.dispose()
        hudFont.dispose(); smallFont.dispose(); titleFont.dispose(); btnFont.dispose(); compactFont.dispose(); objectiveFont.dispose(); hudIconFont.dispose()
        disposeFrameBuffer()
        blitBatch.dispose()
        textures.forEach { it.dispose() }
        modelBatch.dispose()
        world3D.dispose()
        physicsWorld.dispose()
    }
}
