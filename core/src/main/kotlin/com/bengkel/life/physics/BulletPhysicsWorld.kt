package com.bengkel.life.physics

import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.physics.bullet.Bullet
import com.badlogic.gdx.physics.bullet.collision.ClosestRayResultCallback
import com.badlogic.gdx.physics.bullet.collision.btBoxShape
import com.badlogic.gdx.physics.bullet.collision.btBroadphaseInterface
import com.badlogic.gdx.physics.bullet.collision.btCollisionConfiguration
import com.badlogic.gdx.physics.bullet.collision.btCollisionDispatcher
import com.badlogic.gdx.physics.bullet.collision.btCollisionObject
import com.badlogic.gdx.physics.bullet.collision.btCollisionShape
import com.badlogic.gdx.physics.bullet.collision.btDbvtBroadphase
import com.badlogic.gdx.physics.bullet.collision.btDefaultCollisionConfiguration
import com.badlogic.gdx.physics.bullet.dynamics.btConstraintSolver
import com.badlogic.gdx.physics.bullet.dynamics.btDiscreteDynamicsWorld
import com.badlogic.gdx.physics.bullet.dynamics.btRigidBody
import com.badlogic.gdx.physics.bullet.dynamics.btSequentialImpulseConstraintSolver
import com.badlogic.gdx.physics.bullet.linearmath.btDefaultMotionState
import com.badlogic.gdx.utils.Disposable

data class RaycastHitResult(
    val hitObject: btCollisionObject,
    val userData: Any?,
    val hitPoint: Vector3,
    val distance: Float
)

class BulletPhysicsWorld(
    gravityY: Float = -9.81f
) : Disposable {

    companion object {
        init {
            // Native Bullet harus dimuat sebelum objek bt* pertama dibuat.
            Bullet.init()
        }
    }

    private val collisionConfig: btCollisionConfiguration = btDefaultCollisionConfiguration()
    private val dispatcher: btCollisionDispatcher = btCollisionDispatcher(collisionConfig)
    private val broadphase: btBroadphaseInterface = btDbvtBroadphase()
    private val solver: btConstraintSolver = btSequentialImpulseConstraintSolver()
    val dynamicsWorld: btDiscreteDynamicsWorld

    private val shapes = mutableListOf<btCollisionShape>()
    private val bodies = mutableListOf<btRigidBody>()
    private val motionStates = mutableListOf<btDefaultMotionState>()

    init {
        Bullet.init()
        dynamicsWorld = btDiscreteDynamicsWorld(dispatcher, broadphase, solver, collisionConfig).apply {
            gravity = Vector3(0f, gravityY, 0f)
        }
    }

    fun addStaticBox(
        halfExtents: Vector3,
        centerPosition: Vector3,
        friction: Float = 0.8f,
        userData: Any? = null
    ): btRigidBody {
        val shape = btBoxShape(halfExtents)
        val transform = Matrix4().setToTranslation(centerPosition)
        val motionState = btDefaultMotionState(transform)
        val info = btRigidBody.btRigidBodyConstructionInfo(0f, motionState, shape, Vector3.Zero).apply {
            setFriction(friction)
        }
        val body = btRigidBody(info).apply {
            collisionFlags = collisionFlags or btCollisionObject.CollisionFlags.CF_STATIC_OBJECT
            this.userData = userData
        }
        info.dispose()

        shapes.add(shape)
        motionStates.add(motionState)
        bodies.add(body)
        dynamicsWorld.addRigidBody(body)
        // v8: AABB broadphase diperbarui saat body statis ditambah, supaya
        // rayTest langsung valid tanpa stepSimulation per frame (lihat step).
        dynamicsWorld.updateAabbs()
        return body
    }

    private val bodyParts = mutableMapOf<btRigidBody, Pair<btCollisionShape, btDefaultMotionState>>()
    private val tmpTransform = Matrix4()

    /**
     * Collider kendaraan bergerak v14 (pelanggan/lalu lintas): body
     * statis yang dipindah manual mengikuti kendaraan, supaya pemain
     * tidak berjalan menembus mobil/motor. Raycast saja, tanpa
     * stepSimulation seperti body statis lain.
     */
    fun addMovableBox(
        halfExtents: Vector3,
        centerPosition: Vector3,
        userData: Any? = null
    ): btRigidBody {
        val shape = btBoxShape(halfExtents)
        val motionState = btDefaultMotionState(Matrix4().setToTranslation(centerPosition))
        val info = btRigidBody.btRigidBodyConstructionInfo(0f, motionState, shape, Vector3.Zero)
        val body = btRigidBody(info).apply {
            collisionFlags = collisionFlags or btCollisionObject.CollisionFlags.CF_STATIC_OBJECT
            this.userData = userData
        }
        info.dispose()
        shapes.add(shape); motionStates.add(motionState); bodies.add(body)
        bodyParts[body] = shape to motionState
        dynamicsWorld.addRigidBody(body)
        dynamicsWorld.updateAabbs()
        return body
    }

    /** Pindahkan collider kendaraan ke posisi/yaw terbaru. */
    fun moveBody(body: btRigidBody, x: Float, y: Float, z: Float, yawDeg: Float) {
        tmpTransform.setToTranslation(x, y, z)
        if (yawDeg != 0f) tmpTransform.rotate(Vector3.Y, yawDeg)
        body.worldTransform = tmpTransform
        dynamicsWorld.updateAabbs()
    }

    /** Hapus collider kendaraan yang sudah keluar/dibuang. */
    fun removeBody(body: btRigidBody) {
        dynamicsWorld.removeRigidBody(body)
        bodies.remove(body)
        bodyParts.remove(body)?.let { (shape, motionState) ->
            shapes.remove(shape); motionStates.remove(motionState)
            shape.dispose(); motionState.dispose()
        }
        body.dispose()
        dynamicsWorld.updateAabbs()
    }

    fun raycastClosest(from: Vector3, to: Vector3): RaycastHitResult? {
        val callback = ClosestRayResultCallback(from, to)
        dynamicsWorld.rayTest(from, to, callback)
        return try {
            if (!callback.hasHit()) {
                null
            } else {
                val obj = callback.collisionObject
                val hitPoint = Vector3()
                callback.getHitPointWorld(hitPoint)
                RaycastHitResult(
                    hitObject = obj,
                    userData = obj.userData,
                    hitPoint = hitPoint,
                    distance = from.dst(hitPoint)
                )
            }
        } finally {
            callback.dispose()
        }
    }

    /**
     * v8: SENGAJA no-op. Semua body di dunia ini statis (massa 0,
     * CF_STATIC_OBJECT, lihat addStaticBox — satu-satunya cara menambah
     * body) dan fisika hanya dipakai untuk raycast (tabrakan pemain di
     * FirstPersonController + interaksi). Tidak ada body dinamis yang
     * perlu diintegrasikan, jadi stepSimulation per frame hanya membakar
     * CPU di HP kelas bawah. AABB broadphase sudah diperbarui di
     * addStaticBox, sehingga rayTest tetap benar tanpa step.
     * API dipertahankan supaya pemanggil lama (GameScreen) tidak rusak;
     * panggilan step() boleh dihapus, tapi membiarkannya juga aman/gratis.
     * Bila suatu saat body dinamis ditambahkan, kembalikan stepSimulation
     * di sini.
     */
    fun step(delta: Float) {
        // no-op, lihat KDoc di atas.
    }

    override fun dispose() {
        bodies.forEach { body ->
            dynamicsWorld.removeRigidBody(body)
            body.dispose()
        }
        bodies.clear()

        motionStates.forEach { state ->
            state.dispose()
        }
        motionStates.clear()

        shapes.forEach { shape ->
            shape.dispose()
        }
        shapes.clear()

        dynamicsWorld.dispose()
        solver.dispose()
        broadphase.dispose()
        dispatcher.dispose()
        collisionConfig.dispose()
    }
}
