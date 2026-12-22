package com.bengkel.life.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import com.bengkel.life.economy.DayLengthPreset

/**
 * Pengaturan pemain yang tersimpan antar sesi: sensitivitas kamera,
 * volume/mute musik, dan kualitas grafis rinci (v8).
 *
 * v8 (optimasi FPS di HP kelas bawah, mis. Tecno Spark Go3 15-20 fps di v7):
 * instalasi BARU mulai di preset Rendah (quality 0). Pengguna lama yang
 * sudah pernah memilih kualitas tetap dihormati: kunci "quality" lama di
 * Preferences dibaca apa adanya, dan pengaturan rinci yang belum pernah
 * disimpan diturunkan dari preset kualitas lama itu (bukan dipaksa Rendah).
 *
 * Di luar aplikasi LibGDX (tes logika) memakai nilai memori (mem*).
 */
object GameSettings {
    private var memSensitivity = 0.22f
    private var memMusicVolume = 0.55f
    private var memMusicMuted = false
    // 0 Rendah (default instalasi baru v8), 1 Sedang, 2 Tinggi
    private var memQuality = 0
    private var memObjectiveMinimized = false

    // Nilai rinci preset Rendah sebagai default memori (instalasi baru).
    private var memRenderDistance = 42f
    private var memCrowdDensity = 0
    private var memNpcDetail = 0
    private var memLightingQuality = 0
    private var memResolutionScale = 0.75f
    private var memShowFps = true
    private var memFpsLimit = 60
    // 0 Cepat, 1 Normal (default v9, lebih lambat dari v8), 2 Lambat, 3 Sangat Lambat
    private var memDayLengthPreset = 1

    private fun prefs(): Preferences? =
        try { if (Gdx.app != null) Gdx.app.getPreferences("bengkel_settings") else null }
        catch (t: Throwable) { null }

    var sensitivity: Float
        get() = prefs()?.getFloat("sensitivity", memSensitivity) ?: memSensitivity
        set(v) {
            memSensitivity = v.coerceIn(0.10f, 0.50f)
            prefs()?.apply { putFloat("sensitivity", memSensitivity); flush() }
        }

    var musicVolume: Float
        get() = prefs()?.getFloat("music_volume", memMusicVolume) ?: memMusicVolume
        set(v) {
            memMusicVolume = v.coerceIn(0f, 1f)
            prefs()?.apply { putFloat("music_volume", memMusicVolume); flush() }
        }

    var musicMuted: Boolean
        get() = prefs()?.getBoolean("music_muted", memMusicMuted) ?: memMusicMuted
        set(v) {
            memMusicMuted = v
            prefs()?.apply { putBoolean("music_muted", v); flush() }
        }

    /** Panel objective diminimize; diingat antar sesi. */
    var objectiveMinimized: Boolean
        get() = prefs()?.getBoolean("objective_minimized", memObjectiveMinimized) ?: memObjectiveMinimized
        set(v) {
            memObjectiveMinimized = v
            prefs()?.apply { putBoolean("objective_minimized", v); flush() }
        }

    // ------------------------------------------------------------------
    // Kualitas grafis rinci v8
    // ------------------------------------------------------------------

    private fun presetRenderDistance(q: Int): Float = when (q) { 0 -> 42f; 2 -> 80f; else -> 58f }
    private fun presetCrowdDensity(q: Int): Int = q.coerceIn(0, 2)
    private fun presetNpcDetail(q: Int): Int = q.coerceIn(0, 2)
    private fun presetLightingQuality(q: Int): Int = if (q <= 0) 0 else 1
    private fun presetResolutionScale(q: Int): Float = when (q) { 0 -> 0.75f; 2 -> 1.0f; else -> 0.9f }
    private fun presetFpsLimit(q: Int): Int = if (q >= 2) 0 else 60

    /**
     * 0 = Rendah, 1 = Sedang, 2 = Tinggi.
     * Setter lama tetap bekerja: memilih kualitas = menerapkan preset-nya
     * ke semua pengaturan rinci di bawah (lihat [applyPreset]).
     */
    var quality: Int
        get() = (prefs()?.getInteger("quality", memQuality) ?: memQuality).coerceIn(0, 2)
        set(v) = applyPreset(v)

    /**
     * Terapkan preset kualitas [q] (0 Rendah / 1 Sedang / 2 Tinggi) ke
     * semua pengaturan rinci dan simpan. showFps tidak diubah preset.
     * Rendah = render 42, crowd 0, npcDetail 0, lighting 0, res 0.75, fps 60
     * Sedang = render 58, crowd 1, npcDetail 1, lighting 1, res 0.9,  fps 60
     * Tinggi = render 80, crowd 2, npcDetail 2, lighting 1, res 1.0,  fps 0 (tanpa batas)
     */
    fun applyPreset(q: Int) {
        val quality = q.coerceIn(0, 2)
        memQuality = quality
        memRenderDistance = presetRenderDistance(quality)
        memCrowdDensity = presetCrowdDensity(quality)
        memNpcDetail = presetNpcDetail(quality)
        memLightingQuality = presetLightingQuality(quality)
        memResolutionScale = presetResolutionScale(quality)
        memFpsLimit = presetFpsLimit(quality)
        prefs()?.apply {
            putInteger("quality", memQuality)
            putFloat("render_distance", memRenderDistance)
            putInteger("crowd_density", memCrowdDensity)
            putInteger("npc_detail", memNpcDetail)
            putInteger("lighting_quality", memLightingQuality)
            putFloat("resolution_scale", memResolutionScale)
            putInteger("fps_limit", memFpsLimit)
            flush()
        }
    }

    /**
     * Jarak render dunia dalam meter (30..100). Aset di luar jarak ini
     * tidak digambar. Pengguna lama tanpa kunci ini mendapat nilai
     * preset dari kualitas lamanya.
     */
    var renderDistance: Float
        get() {
            val p = prefs() ?: return memRenderDistance
            return (if (p.contains("render_distance")) p.getFloat("render_distance", memRenderDistance)
                    else presetRenderDistance(quality)).coerceIn(30f, 100f)
        }
        set(v) {
            memRenderDistance = v.coerceIn(30f, 100f)
            prefs()?.apply { putFloat("render_distance", memRenderDistance); flush() }
        }

    /** Kepadatan warga & lalu lintas: 0 sepi (hemat), 1 sedang, 2 ramai. */
    var crowdDensity: Int
        get() {
            val p = prefs() ?: return memCrowdDensity
            return (if (p.contains("crowd_density")) p.getInteger("crowd_density", memCrowdDensity)
                    else presetCrowdDensity(quality)).coerceIn(0, 2)
        }
        set(v) {
            memCrowdDensity = v.coerceIn(0, 2)
            prefs()?.apply { putInteger("crowd_density", memCrowdDensity); flush() }
        }

    /** Detail part kecil NPC/kendaraan: 0 hemat, 1 sedang, 2 penuh. */
    var npcDetail: Int
        get() {
            val p = prefs() ?: return memNpcDetail
            return (if (p.contains("npc_detail")) p.getInteger("npc_detail", memNpcDetail)
                    else presetNpcDetail(quality)).coerceIn(0, 2)
        }
        set(v) {
            memNpcDetail = v.coerceIn(0, 2)
            prefs()?.apply { putInteger("npc_detail", memNpcDetail); flush() }
        }

    /** Pencahayaan: 0 hemat (ambient saja, tanpa directional/specular), 1 penuh. */
    var lightingQuality: Int
        get() {
            val p = prefs() ?: return memLightingQuality
            return (if (p.contains("lighting_quality")) p.getInteger("lighting_quality", memLightingQuality)
                    else presetLightingQuality(quality)).coerceIn(0, 1)
        }
        set(v) {
            memLightingQuality = v.coerceIn(0, 1)
            prefs()?.apply { putInteger("lighting_quality", memLightingQuality); flush() }
        }

    /** Skala resolusi render 3D: salah satu dari 0.6 / 0.75 / 0.9 / 1.0 (di-snap terdekat). */
    var resolutionScale: Float
        get() {
            val p = prefs() ?: return memResolutionScale
            val raw = if (p.contains("resolution_scale")) p.getFloat("resolution_scale", memResolutionScale)
                      else presetResolutionScale(quality)
            return snapResolutionScale(raw)
        }
        set(v) {
            memResolutionScale = snapResolutionScale(v)
            prefs()?.apply { putFloat("resolution_scale", memResolutionScale); flush() }
        }

    private fun snapResolutionScale(v: Float): Float =
        listOf(0.6f, 0.75f, 0.9f, 1.0f).minByOrNull { kotlin.math.abs(it - v) } ?: 0.75f

    /** Tampilkan penghitung FPS di HUD. Default true. */
    var showFps: Boolean
        get() = prefs()?.getBoolean("show_fps", memShowFps) ?: memShowFps
        set(v) {
            memShowFps = v
            prefs()?.apply { putBoolean("show_fps", v); flush() }
        }

    /** Batas FPS: 30, 60, atau 0 = tanpa batas. Default 60. */
    var fpsLimit: Int
        get() {
            val p = prefs() ?: return memFpsLimit
            val raw = if (p.contains("fps_limit")) p.getInteger("fps_limit", memFpsLimit)
                      else presetFpsLimit(quality)
            return snapFpsLimit(raw)
        }
        set(v) {
            memFpsLimit = snapFpsLimit(v)
            prefs()?.apply { putInteger("fps_limit", memFpsLimit); flush() }
        }

    private fun snapFpsLimit(v: Int): Int = when {
        v <= 0 -> 0
        v < 45 -> 30
        else -> 60
    }

    // ------------------------------------------------------------------
    // Panjang hari v9 (siklus siang-malam lebih lambat dari v8)
    // ------------------------------------------------------------------

    /**
     * Preset panjang hari v10: 0 Cepat (30 dtk/jam), 1 Normal
     * (60 dtk/jam, default), 2 Lambat (100 dtk/jam),
     * 3 Sangat Lambat (160 dtk/jam).
     * Setelah mengubahnya, panggil WorkshopServiceSystem.applyDayLengthSetting().
     */
    var dayLengthPreset: Int
        get() = (prefs()?.getInteger("day_length_preset", memDayLengthPreset)
            ?: memDayLengthPreset).coerceIn(0, 3)
        set(v) {
            memDayLengthPreset = v.coerceIn(0, 3)
            prefs()?.apply { putInteger("day_length_preset", memDayLengthPreset); flush() }
        }

    /** Preset panjang hari aktif sebagai enum. */
    val dayLengthPresetEnum: DayLengthPreset
        get() = DayLengthPreset.fromIndex(dayLengthPreset)

    /** Detik nyata per 1 jam game menurut preset aktif (30/60/100/160). */
    val secondsPerGameHour: Float
        get() = dayLengthPresetEnum.secondsPerGameHour

    /** Label preset aktif, mis. "Normal (60 dtk/jam, 24 menit/hari)". */
    val dayLengthLabel: String
        get() = dayLengthPresetEnum.fullLabel

    val qualityName: String
        get() = when (quality) { 0 -> "Rendah"; 2 -> "Tinggi"; else -> "Sedang" }

    /**
     * Jarak pandang kamera, diturunkan dari [renderDistance] (+60 m untuk
     * langit/bukit/gedung latar yang pusatnya jauh tapi sebagian terlihat).
     * Rendah 102, Sedang 118, Tinggi 140.
     */
    val cameraFar: Float
        get() = renderDistance + 60f

    /** Jarak culling aset statis/dinamis = [renderDistance]. */
    val cullDistance: Float
        get() = renderDistance

    /**
     * Jarak tampil part detail kecil (mata, kancing, baut, handle...),
     * diturunkan dari [renderDistance]: Rendah ~18,9 m, Sedang ~26,1 m,
     * Tinggi 32 m. Untuk diisi ke WorkshopWorld3D.detailDistanceSq.
     */
    val detailDistance: Float
        get() = (renderDistance * 0.45f).coerceIn(12f, 32f)
}
