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
        return body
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

    fun step(delta: Float) {
        val clampedDelta = delta.coerceAtMost(0.05f)
        dynamicsWorld.stepSimulation(clampedDelta, 3, 1f / 60f)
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
