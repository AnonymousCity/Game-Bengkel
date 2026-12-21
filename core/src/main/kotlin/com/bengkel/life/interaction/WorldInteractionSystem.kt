package com.bengkel.life.interaction

import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.Vector3
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.world.InteractableKind
import com.bengkel.life.world.InteractableTarget
import com.bengkel.life.world.WorkshopWorld3D
import com.bengkel.life.workshop.ServiceTaskStatus
import com.bengkel.life.workshop.WorkshopServiceSystem

class WorldInteractionSystem(
    private val camera: PerspectiveCamera,
    private val physicsWorld: BulletPhysicsWorld,
    private val world3D: WorkshopWorld3D,
    private val serviceSystem: WorkshopServiceSystem,
    private val maxInteractDistance: Float = 5.5f
) {
    var focusedTarget: InteractableTarget? = null
        private set

    private val rayOrigin = Vector3()
    private val rayEnd = Vector3()

    fun update() {
        rayOrigin.set(camera.position)
        rayEnd.set(camera.direction).nor().scl(maxInteractDistance).add(rayOrigin)

        val hit = physicsWorld.raycastClosest(rayOrigin, rayEnd)
        val target = hit?.userData as? InteractableTarget
        focusedTarget = if (target != null && hit.distance <= maxInteractDistance) target else null
    }

    fun interactWithFocused(): String {
        val target = focusedTarget
        if (target == null) {
            return "Arahkan bidikan ke NPC quest, Paman Darma, kendaraan servis, meja kerja, rak suku cadang, atau kompresor."
        }

        return when (target.kind) {
            InteractableKind.SERVICE_VEHICLE -> handleServiceVehicleInteraction()
            InteractableKind.WORKBENCH -> {
                val active = serviceSystem.activeOrder
                if (active != null && active.status == ServiceTaskStatus.IN_SERVICE) {
                    serviceSystem.advanceWorkStep(2.0f)
                    serviceSystem.lastStatusMessage
                } else {
                    "Meja Kerja: Pastikan kendaraan dalam antrean sudah masuk ke area servis."
                }
            }
            InteractableKind.PARTS_RACK -> {
                serviceSystem.restockParts()
                serviceSystem.lastStatusMessage
            }
            InteractableKind.SHOP_CASHIER -> "Kasir toko siap melayani. (Menu toko dibuka dari layar)"
            InteractableKind.PAMAN -> {
                // Quest Paman (mq_4) didahulukan dari obrolan santai.
                if (serviceSystem.quests.questForNpc("paman") != null) {
                    questNpcFallback("paman", target.label)
                } else {
                    serviceSystem.talkToUncle()
                }
            }
            InteractableKind.QUEST_NPC -> questNpcFallback(npcIdFromTargetId(target.id), target.label)
            InteractableKind.COMPRESSOR -> {
                val active = serviceSystem.activeOrder
                if (active != null && active.status == ServiceTaskStatus.IN_SERVICE) {
                    serviceSystem.advanceWorkStep(2.5f)
                    serviceSystem.lastStatusMessage
                } else {
                    "Kompresor siap digunakan untuk mempercepat pekerjaan saat servis berjalan."
                }
            }
        }
    }

    /** "quest_npc_wijaya"/"quest_wijaya"/"npc_wijaya"/"wijaya" -> "wijaya". */
    private fun npcIdFromTargetId(targetId: String): String {
        var id = targetId.trim().lowercase()
        for (prefix in listOf("quest_npc_", "quest_", "npc_")) {
            if (id.startsWith(prefix)) {
                id = id.removePrefix(prefix)
                break
            }
        }
        return id
    }

    /**
     * Fallback aman bicara NPC quest (v9). GameScreen normalnya menangani
     * dialog quest sebelum interactWithFocused; di sini quest tidak pernah
     * diselesaikan diam-diam — intro/outro berjalan lewat talkQuestNpc dan
     * hasilnya diringkas jadi satu pesan.
     */
    private fun questNpcFallback(npcId: String, label: String): String {
        val result = serviceSystem.talkQuestNpc(npcId)
            ?: return "Tidak ada quest dari $label saat ini."
        val firstLine = result.lines.firstOrNull().orEmpty()
        return when {
            result.completedNow ->
                "${result.npcName}: \"$firstLine\" ${serviceSystem.lastStatusMessage}"
            result.lines.size > 1 ->
                "${result.npcName}: \"$firstLine\" ${serviceSystem.lastStatusMessage}"
            else -> "${result.npcName}: \"$firstLine\""
        }
    }

    private fun handleServiceVehicleInteraction(): String {
        val active = serviceSystem.activeOrder
        return when {
            active == null -> {
                val started = serviceSystem.startServiceForNextCustomer()
                val current = serviceSystem.activeOrder
                if (started && current != null) {
                    world3D.setVehicleColor(current.paintColor)
                }
                serviceSystem.lastStatusMessage
            }
            active.status == ServiceTaskStatus.IN_SERVICE -> {
                serviceSystem.advanceWorkStep(1.5f)
                serviceSystem.lastStatusMessage
            }
            active.status == ServiceTaskStatus.READY_FOR_PICKUP -> {
                serviceSystem.completeAndCollectPayment()
                serviceSystem.lastStatusMessage
            }
            else -> serviceSystem.lastStatusMessage
        }
    }
}
