package com.bengkel.life.player

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.physics.bullet.collision.ClosestRayResultCallback
import com.badlogic.gdx.scenes.scene2d.ui.Touchpad
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.world.MapBounds
import kotlin.math.hypot

class FirstPersonController(
    val camera: PerspectiveCamera,
    private val physicsWorld: BulletPhysicsWorld,
    startPosition: Vector3 = Vector3(0f, eyeHeight, 6.5f),
    private val moveSpeed: Float = 5.4f,
    var lookSensitivity: Float = 0.22f
) {
    companion object {
        const val eyeHeight: Float = 1.7f
        const val playerRadius: Float = 0.45f
    }

    val position: Vector3 = Vector3(startPosition)
    private var yaw: Float = -90f
    /** Yaw kamera saat ini (derajat), untuk save posisi pemain v9. */
    val currentYaw: Float get() = yaw
    private var pitch: Float = 0f

    private var lastTouchX: Float? = null
    private var lastTouchY: Float? = null
    private var cameraTouchPointer: Int = -1

    private val forwardVec = Vector3()
    private val rightVec = Vector3()
    private val moveDelta = Vector3()
    private val candidatePos = Vector3()
    private val rayFrom = Vector3()
    private val rayTo = Vector3()

    private val radialDirs = arrayOf(
        Vector3(playerRadius, 0f, 0f),
        Vector3(-playerRadius, 0f, 0f),
        Vector3(0f, 0f, playerRadius),
        Vector3(0f, 0f, -playerRadius)
    )

    init {
        syncCamera()
    }

    fun teleportTo(x: Float, z: Float, newYaw: Float = -90f) {
        position.set(x, eyeHeight, z)
        yaw = newYaw
        pitch = 0f
        syncCamera()
    }

    fun handleTouchLook(
        screenX: Int,
        screenY: Int,
        pointer: Int,
        isTouchDown: Boolean,
        isTouchDragged: Boolean,
        uiConsumed: Boolean
    ) {
        if (uiConsumed) return

        if (isTouchDown && cameraTouchPointer == -1) {
            cameraTouchPointer = pointer
            lastTouchX = screenX.toFloat()
            lastTouchY = screenY.toFloat()
            return
        }

        if (isTouchDragged && pointer == cameraTouchPointer) {
            val prevX = lastTouchX
            val prevY = lastTouchY
            if (prevX != null && prevY != null) {
                val dx = screenX.toFloat() - prevX
                val dy = screenY.toFloat() - prevY
                // Natural mengikuti jari: geser kanan = menoleh kanan,
                // geser atas (dy negatif) = melihat ke atas.
                yaw += dx * lookSensitivity
                pitch = (pitch - dy * lookSensitivity).coerceIn(-80f, 80f)
            }
            lastTouchX = screenX.toFloat()
            lastTouchY = screenY.toFloat()
            syncCamera()
        }
    }

    fun releaseTouchLook(pointer: Int) {
        if (pointer == cameraTouchPointer) {
            cameraTouchPointer = -1
            lastTouchX = null
            lastTouchY = null
        }
    }

    /** Tombol LARI di layar sentuh (ditahan). Shift di keyboard juga lari. */
    var sprintHeld: Boolean = false

    fun update(delta: Float, touchpad: Touchpad?) {
        var joyX = touchpad?.knobPercentX ?: 0f
        var joyY = touchpad?.knobPercentY ?: 0f

        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) joyX -= 1f
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) joyX += 1f
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) joyY += 1f
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) joyY -= 1f

        val mag = hypot(joyX.toDouble(), joyY.toDouble()).toFloat()
        if (mag > 1f) {
            joyX /= mag
            joyY /= mag
        }

        val yawRad = yaw * MathUtils.degreesToRadians
        forwardVec.set(MathUtils.cos(yawRad), 0f, MathUtils.sin(yawRad)).nor()
        rightVec.set(-forwardVec.z, 0f, forwardVec.x).nor()

        val sprinting = sprintHeld ||
            Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) ||
            Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT)
        val speed = if (sprinting) moveSpeed * 1.8f else moveSpeed

        moveDelta.setZero()
        moveDelta.mulAdd(forwardVec, joyY * speed * delta)
        moveDelta.mulAdd(rightVec, joyX * speed * delta)

        if (moveDelta.len2() > 0.000001f) {
            candidatePos.set(position).add(moveDelta.x, 0f, 0f)
            if (!isBlockedXZ(candidatePos)) {
                position.x = candidatePos.x
            }

            candidatePos.set(position).add(0f, 0f, moveDelta.z)
            if (!isBlockedXZ(candidatePos)) {
                position.z = candidatePos.z
            }
        }

        // Pengaman terakhir: pemain tidak bisa keluar area kota
        position.x = position.x.coerceIn(MapBounds.MIN_X + 0.7f, MapBounds.MAX_X - 0.7f)
        position.z = position.z.coerceIn(MapBounds.MIN_Z + 0.7f, MapBounds.MAX_Z - 0.7f)
        position.y = eyeHeight
        syncCamera()
    }

    private fun isBlockedXZ(pos: Vector3): Boolean {
        val checkY = 0.9f
        for (dir in radialDirs) {
            rayFrom.set(pos.x, checkY, pos.z)
            rayTo.set(pos.x + dir.x * 1.15f, checkY, pos.z + dir.z * 1.15f)
            val callback = ClosestRayResultCallback(rayFrom, rayTo)
            try {
                physicsWorld.dynamicsWorld.rayTest(rayFrom, rayTo, callback)
                if (callback.hasHit()) {
                    return true
                }
            } finally {
                callback.dispose()
            }
        }
        return false
    }

    private fun syncCamera() {
        val pitchRad = pitch * MathUtils.degreesToRadians
        val yawRad = yaw * MathUtils.degreesToRadians

        val cosPitch = MathUtils.cos(pitchRad)
        val dirX = cosPitch * MathUtils.cos(yawRad)
        val dirY = MathUtils.sin(pitchRad)
        val dirZ = cosPitch * MathUtils.sin(yawRad)

        camera.position.set(position)
        camera.direction.set(dirX, dirY, dirZ).nor()
        camera.up.set(Vector3.Y)
        camera.update()
    }

    fun dispose() {
        // Tidak ada resource native tambahan yang perlu di-dispose di controller ini.
    }
}
