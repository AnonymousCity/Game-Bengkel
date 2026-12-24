package com.bengkel.life.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences

/**
 * Atur HUD (14.1.1): pemain bisa menggeser tombol HUD, mengubah
 * ukuran dan transparansinya, lalu menyimpannya.
 *
 * Posisi disimpan sebagai fraksi layar (titik tengah elemen, 0..1)
 * agar tetap aman di aspek rasio lain; saat diterapkan posisi
 * di-clamp supaya elemen tidak pernah hilang keluar layar.
 * Penyimpanan memakai Preferences terpisah ("bengkel_hud"), bukan
 * save game, jadi mengatur HUD tidak bisa merusak progress.
 */

/** Elemen HUD yang bisa diatur pemain. Ukuran dasar = layout bawaan. */
enum class HudElementId(
    val label: String,
    val baseWidth: Float,
    val baseHeight: Float
) {
    INFO_PANEL("Panel Jam/Uang/Bar", HudLayout.INFO_PANEL_WIDTH, 140f),
    QUEST("Tombol QUEST", HudLayout.QUEST_BUTTON_WIDTH, HudLayout.ICON_BUTTON_SIZE),
    PHONE("Tombol HP", HudLayout.ICON_BUTTON_SIZE, HudLayout.ICON_BUTTON_SIZE),
    TAS("Tombol TAS", HudLayout.ICON_BUTTON_SIZE, HudLayout.ICON_BUTTON_SIZE),
    KELOLA("Tombol KELOLA", HudLayout.MANAGE_BUTTON_WIDTH, HudLayout.ICON_BUTTON_SIZE),
    PAUSE("Tombol Pause", HudLayout.ICON_BUTTON_SIZE, HudLayout.ICON_BUTTON_SIZE),
    OPEN_CLOSE("Tombol BUKA/TUTUP", HudLayout.OPEN_CLOSE_WIDTH, HudLayout.OPEN_CLOSE_HEIGHT),
    SPRINT("Tombol LARI", HudLayout.SPRINT_BUTTON_SIZE, HudLayout.SPRINT_BUTTON_SIZE),
    ACTION("Tombol AKSI", HudLayout.ACTION_BUTTON_SIZE, HudLayout.ACTION_BUTTON_SIZE),
    JOYSTICK("Analog", HudLayout.JOYSTICK_SIZE, HudLayout.JOYSTICK_SIZE),
    HOTBAR("Hotbar Tas", HudLayout.hotbarWidth, HudLayout.hotbarHeight)
}

/** Penempatan satu elemen: tengah (fraksi layar), skala, transparansi. */
data class HudPlacement(
    val centerX: Float,
    val centerY: Float,
    val scale: Float = 1f,
    val alpha: Float = 1f
) {
    fun sanitized(): HudPlacement = HudPlacement(
        centerX = centerX.coerceIn(0f, 1f),
        centerY = centerY.coerceIn(0f, 1f),
        scale = scale.coerceIn(HudCustomization.MIN_SCALE, HudCustomization.MAX_SCALE),
        alpha = alpha.coerceIn(HudCustomization.MIN_ALPHA, 1f)
    )
}

object HudCustomization {
    const val MIN_SCALE = 0.6f
    const val MAX_SCALE = 1.6f
    const val MIN_ALPHA = 0.25f
    /** Jarak aman minimum dari tepi layar saat clamp (px viewport UI). */
    const val SCREEN_MARGIN = 4f
    private const val DESIGN_W = 1280f
    private const val DESIGN_H = 720f

    /**
     * Layout bawaan = margin nyaman terakhir (14.1.1): kontrol di area
     * pojok tapi digeser sedikit ke dalam, kiri atas hanya panel
     * jam/uang/bar, quest tombol tersendiri di kanan atas.
     */
    fun defaults(): Map<HudElementId, HudPlacement> {
        fun place(centerXPx: Float, centerYPx: Float) =
            HudPlacement(centerXPx / DESIGN_W, centerYPx / DESIGN_H)

        val topRowY = DESIGN_H - HudLayout.EDGE_PAD - HudLayout.ICON_BUTTON_SIZE / 2f
        // Deretan kanan atas dari kanan: pause, KELOLA, TAS, HP, QUEST.
        var rightEdge = DESIGN_W - HudLayout.EDGE_PAD
        fun topButton(width: Float): HudPlacement {
            val center = rightEdge - width / 2f
            rightEdge -= width + HudLayout.ICON_BUTTON_GAP
            return place(center, topRowY)
        }
        val pause = topButton(HudLayout.ICON_BUTTON_SIZE)
        val kelola = topButton(HudLayout.MANAGE_BUTTON_WIDTH)
        val tas = topButton(HudLayout.ICON_BUTTON_SIZE)
        val phone = topButton(HudLayout.ICON_BUTTON_SIZE)
        val quest = topButton(HudLayout.QUEST_BUTTON_WIDTH)

        val actionCenterX = DESIGN_W - HudLayout.ACTION_MARGIN_RIGHT - HudLayout.ACTION_BUTTON_SIZE / 2f
        val actionCenterY = HudLayout.ACTION_MARGIN_BOTTOM + HudLayout.ACTION_BUTTON_SIZE / 2f
        val sprintCenterX = actionCenterX - HudLayout.ACTION_BUTTON_SIZE / 2f -
            HudLayout.ACTION_GAP - HudLayout.SPRINT_BUTTON_SIZE / 2f
        val sprintCenterY = HudLayout.ACTION_MARGIN_BOTTOM + HudLayout.SPRINT_BUTTON_SIZE / 2f
        val openCloseCenterX = DESIGN_W - HudLayout.ACTION_MARGIN_RIGHT - HudLayout.OPEN_CLOSE_WIDTH / 2f
        val openCloseCenterY = HudLayout.ACTION_MARGIN_BOTTOM + HudLayout.ACTION_BUTTON_SIZE +
            HudLayout.OPEN_CLOSE_GAP + HudLayout.OPEN_CLOSE_HEIGHT / 2f

        return mapOf(
            HudElementId.INFO_PANEL to place(
                HudLayout.EDGE_PAD + HudLayout.INFO_PANEL_WIDTH / 2f,
                DESIGN_H - HudLayout.EDGE_PAD - 70f
            ),
            HudElementId.QUEST to quest,
            HudElementId.PHONE to phone,
            HudElementId.TAS to tas,
            HudElementId.KELOLA to kelola,
            HudElementId.PAUSE to pause,
            HudElementId.OPEN_CLOSE to place(openCloseCenterX, openCloseCenterY),
            HudElementId.SPRINT to place(sprintCenterX, sprintCenterY),
            HudElementId.ACTION to place(actionCenterX, actionCenterY),
            HudElementId.JOYSTICK to place(
                HudLayout.JOYSTICK_MARGIN_LEFT + HudLayout.JOYSTICK_SIZE / 2f,
                HudLayout.JOYSTICK_MARGIN_BOTTOM + HudLayout.JOYSTICK_SIZE / 2f
            ),
            HudElementId.HOTBAR to place(
                DESIGN_W / 2f,
                HudLayout.HOTBAR_MARGIN_BOTTOM + HudLayout.hotbarHeight / 2f
            )
        )
    }

    /**
     * Clamp penempatan agar elemen (termasuk skalanya) selalu utuh di
     * dalam layar [viewWidth]x[viewHeight]. Elemen yang lebih besar
     * dari layar ditaruh di tengah.
     */
    fun clamp(
        element: HudElementId,
        placement: HudPlacement,
        viewWidth: Float,
        viewHeight: Float
    ): HudPlacement {
        val p = placement.sanitized()
        if (viewWidth <= 0f || viewHeight <= 0f) return p
        val halfW = element.baseWidth * p.scale / 2f
        val halfH = element.baseHeight * p.scale / 2f
        val minX = halfW + SCREEN_MARGIN
        val maxX = viewWidth - halfW - SCREEN_MARGIN
        val minY = halfH + SCREEN_MARGIN
        val maxY = viewHeight - halfH - SCREEN_MARGIN
        val centerXPx = if (minX > maxX) viewWidth / 2f
            else (p.centerX * viewWidth).coerceIn(minX, maxX)
        val centerYPx = if (minY > maxY) viewHeight / 2f
            else (p.centerY * viewHeight).coerceIn(minY, maxY)
        return p.copy(centerX = centerXPx / viewWidth, centerY = centerYPx / viewHeight)
    }

    /** Semua elemen ter-clamp untuk ukuran layar tertentu. */
    fun clampAll(
        layout: Map<HudElementId, HudPlacement>,
        viewWidth: Float,
        viewHeight: Float
    ): Map<HudElementId, HudPlacement> {
        val base = defaults()
        return HudElementId.values().associateWith { element ->
            clamp(element, layout[element] ?: base.getValue(element), viewWidth, viewHeight)
        }
    }

    /** Serialisasi ringkas: "v1;ACTION=0.932,0.119,1.000,1.000;..." */
    fun encode(layout: Map<HudElementId, HudPlacement>): String {
        val base = defaults()
        return buildString {
            append("v1")
            for (element in HudElementId.values()) {
                val p = (layout[element] ?: base.getValue(element)).sanitized()
                append(';').append(element.name).append('=')
                append(fmt(p.centerX)).append(',').append(fmt(p.centerY)).append(',')
                append(fmt(p.scale)).append(',').append(fmt(p.alpha))
            }
        }
    }

    /**
     * Baca hasil [encode]. Data kosong/rusak/versi tak dikenal
     * menghasilkan layout bawaan; entri rusak per elemen diganti
     * bawaan elemen itu saja, sisanya tetap dipakai.
     */
    fun decode(text: String?): Map<HudElementId, HudPlacement> {
        val result = defaults().toMutableMap()
        if (text.isNullOrBlank()) return result
        val parts = text.split(';')
        if (parts.firstOrNull() != "v1") return result
        for (part in parts.drop(1)) {
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val element = try {
                HudElementId.valueOf(part.substring(0, eq))
            } catch (t: Throwable) {
                continue
            }
            val nums = part.substring(eq + 1).split(',')
            if (nums.size != 4) continue
            val values = nums.map { it.toFloatOrNull() }
            if (values.any { it == null || it.isNaN() || it.isInfinite() }) continue
            result[element] = HudPlacement(
                values[0]!!, values[1]!!, values[2]!!, values[3]!!
            ).sanitized()
        }
        return result
    }

    private fun fmt(v: Float): String = "%.4f".format(java.util.Locale.US, v)
}

/**
 * Penyimpanan layout HUD di Preferences terpisah dari save game.
 * Di luar aplikasi LibGDX (tes logika) memakai memori.
 */
object HudSettingsStore {
    private const val PREFS_NAME = "bengkel_hud"
    private const val KEY_LAYOUT = "layout_v1"
    private var memLayout: String? = null

    private fun prefs(): Preferences? =
        try { if (Gdx.app != null) Gdx.app.getPreferences(PREFS_NAME) else null }
        catch (t: Throwable) { null }

    fun load(): Map<HudElementId, HudPlacement> {
        val p = prefs()
        val text = if (p != null) {
            if (p.contains(KEY_LAYOUT)) p.getString(KEY_LAYOUT, null) else null
        } else memLayout
        return HudCustomization.decode(text)
    }

    fun save(layout: Map<HudElementId, HudPlacement>) {
        val text = HudCustomization.encode(layout)
        memLayout = text
        prefs()?.apply { putString(KEY_LAYOUT, text); flush() }
    }

    /** Hapus layout tersimpan; [load] berikutnya memberi bawaan. */
    fun reset() {
        memLayout = null
        prefs()?.apply { remove(KEY_LAYOUT); flush() }
    }
}
