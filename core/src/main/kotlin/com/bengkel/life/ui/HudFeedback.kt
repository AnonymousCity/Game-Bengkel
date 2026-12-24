package com.bengkel.life.ui

/**
 * Logika murni HUD v7 agar bisa dites tanpa layar:
 * toast berdurasi terbatas dan margin kontrol sentuh.
 */
class ToastState {
    var text: String = ""
        private set
    var remainingSeconds: Float = 0f
        private set

    val visible: Boolean
        get() = remainingSeconds > 0f && text.isNotEmpty()

    fun show(message: String, durationSeconds: Float = SAVE_TOAST_SECONDS) {
        text = message
        remainingSeconds = durationSeconds.coerceAtLeast(0f)
    }

    /** Majukan timer; mengembalikan true bila toast masih tampil. */
    fun update(deltaSeconds: Float): Boolean {
        if (remainingSeconds > 0f) {
            remainingSeconds = (remainingSeconds - deltaSeconds.coerceAtLeast(0f)).coerceAtLeast(0f)
            if (remainingSeconds == 0f) text = ""
        }
        return visible
    }

    fun hide() {
        remainingSeconds = 0f
        text = ""
    }

    companion object {
        /** Toast simpan manual tampil tepat 3 detik. */
        const val SAVE_TOAST_SECONDS = 3f
        /** Toast info lain juga tidak menetap mengganggu layar. */
        const val INFO_TOAST_SECONDS = 4f
    }
}

/** Margin kontrol sentuh dari tepi viewport UI 1280x720. */
object HudLayout {
    // 14.1.1 revisi preview: kontrol tetap di area pojok bawah, tapi
    // digeser sedikit ke dalam (margin 34px) agar tidak mepet tepi
    // layar/bezel dan jempol nyaman; tiap sudut di-anchor tabel
    // sendiri (fillParent) agar tidak terdorong ke tengah.
    const val EDGE_PAD = 12f
    const val JOYSTICK_SIZE = 150f
    const val JOYSTICK_MARGIN_LEFT = 34f
    const val JOYSTICK_MARGIN_BOTTOM = 34f
    const val ACTION_MARGIN_RIGHT = 34f
    const val ACTION_MARGIN_BOTTOM = 34f
    // Nama lama dipertahankan untuk pemanggil/test lama.
    const val JOYSTICK_PAD_LEFT = JOYSTICK_MARGIN_LEFT
    const val JOYSTICK_PAD_BOTTOM = JOYSTICK_MARGIN_BOTTOM
    const val ACTION_PAD_RIGHT = ACTION_MARGIN_RIGHT
    const val ACTION_PAD_BOTTOM = ACTION_MARGIN_BOTTOM
    const val ROOT_PAD = 0f

    // 14.1.1: tombol HUD kecil semi-transparan di tepi kanan.
    const val ICON_BUTTON_SIZE = 56f
    const val QUEST_BUTTON_WIDTH = 78f
    const val MANAGE_BUTTON_WIDTH = 86f
    const val ICON_BUTTON_GAP = 6f
    // AKSI (ikon kunci inggris) paling pojok kanan bawah, LARI (ikon
    // orang berlari) tepat di kirinya sebaris, sama-sama nempel bawah.
    const val ACTION_BUTTON_SIZE = 104f
    const val SPRINT_BUTTON_SIZE = 80f
    const val ACTION_GAP = 18f
    const val OPEN_CLOSE_WIDTH = 92f
    const val OPEN_CLOSE_HEIGHT = 40f
    const val OPEN_CLOSE_GAP = 16f
    // Hotbar dikecilkan dan dirapatkan ke tepi bawah (bukan mengambang
    // di tengah layar): 5 slot 44px, total lebar 244px.
    const val HOTBAR_SLOTS = 5
    const val HOTBAR_SLOT_SIZE = 44f
    const val HOTBAR_GAP = 4f
    const val HOTBAR_PAD = 4f
    const val HOTBAR_MARGIN_BOTTOM = 20f
    // Panel kiri atas ringkas: hanya jam, uang, darah, makan, minum.
    const val INFO_PANEL_WIDTH = 212f

    /** Lebar deretan tombol kanan atas (QUEST/HP/TAS/KELOLA/pause). */
    val topRightWidth: Float
        get() = QUEST_BUTTON_WIDTH + ICON_BUTTON_SIZE * 3 +
            MANAGE_BUTTON_WIDTH + ICON_BUTTON_GAP * 4
    /** Lebar hotbar termasuk padding wadahnya. */
    val hotbarWidth: Float
        get() = HOTBAR_SLOTS * HOTBAR_SLOT_SIZE +
            (HOTBAR_SLOTS - 1) * HOTBAR_GAP + HOTBAR_PAD * 2
    /** Tinggi hotbar termasuk padding wadahnya. */
    val hotbarHeight: Float
        get() = HOTBAR_SLOT_SIZE + HOTBAR_PAD * 2
    /** Tinggi kanan bawah: pill BUKA di atas baris LARI+AKSI pojok. */
    val rightStackHeight: Float
        get() = OPEN_CLOSE_HEIGHT + OPEN_CLOSE_GAP + ACTION_BUTTON_SIZE
    /** Lebar baris pojok kanan bawah LARI + jarak + AKSI. */
    val rightControlsWidth: Float
        get() = SPRINT_BUTTON_SIZE + ACTION_GAP + ACTION_BUTTON_SIZE

    val joystickMarginLeft: Float get() = JOYSTICK_MARGIN_LEFT
    val joystickMarginBottom: Float get() = JOYSTICK_MARGIN_BOTTOM
    val actionMarginRight: Float get() = ACTION_MARGIN_RIGHT
    val actionMarginBottom: Float get() = ACTION_MARGIN_BOTTOM
}
