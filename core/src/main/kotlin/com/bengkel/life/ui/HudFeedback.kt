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
    // v8: analog digeser lebih ke kanan & naik sedikit dari v7 (total
    // margin 72/72) atas permintaan pengguna: total margin kiri ~104px
    // (root pad 16 + pad sel 88) dan bawah ~92px (16 + 76), supaya
    // jempol kiri tidak terlalu menempel sudut layar.
    const val JOYSTICK_PAD_LEFT = 88f
    const val JOYSTICK_PAD_BOTTOM = 76f
    const val JOYSTICK_SIZE = 152f
    // Tombol aksi kanan seimbang dengan analog v8: margin kanan total
    // 88px (16 + 72), margin bawah sama dengan analog (total 92px).
    const val ACTION_PAD_RIGHT = 72f
    const val ACTION_PAD_BOTTOM = 76f
    const val ROOT_PAD = 16f

    val joystickMarginLeft: Float get() = ROOT_PAD + JOYSTICK_PAD_LEFT
    val joystickMarginBottom: Float get() = ROOT_PAD + JOYSTICK_PAD_BOTTOM
    val actionMarginRight: Float get() = ROOT_PAD + ACTION_PAD_RIGHT
    val actionMarginBottom: Float get() = ROOT_PAD + ACTION_PAD_BOTTOM
}
