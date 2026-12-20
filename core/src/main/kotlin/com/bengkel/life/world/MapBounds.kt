package com.bengkel.life.world

/**
 * Batas area bermain kota. Di sekelilingnya dibangun tembok pembatas
 * (lihat WorkshopWorld3D.buildBoundary) dan posisi pemain juga di-clamp
 * ke area ini supaya tidak bisa keluar map / terjun ke kehampaan.
 */
object MapBounds {
    const val MIN_X: Float = -34f
    const val MAX_X: Float = 34f
    const val MIN_Z: Float = -28f
    const val MAX_Z: Float = 36f

    /** Celah jalan raya di tembok timur & barat (gapura kota). */
    const val ROAD_MIN_Z: Float = 10f
    const val ROAD_MAX_Z: Float = 18f
}
