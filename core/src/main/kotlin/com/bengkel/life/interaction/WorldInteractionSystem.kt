package com.bengkel.life.interaction

import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.math.Vector3
import com.bengkel.life.physics.BulletPhysicsWorld
import com.bengkel.life.world.InteractableKind
import com.bengkel.life.world.InteractableTarget
import com.bengkel.life.world.WorkshopWorld3D
import com.bengkel.life.workshop.CustomerPhase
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
            return "Arahkan bidikan ke NPC quest, Paman Darma, kendaraan servis, kasir bengkel, meja kerja, rak suku cadang, atau kompresor."
        }

        return when (target.kind) {
            InteractableKind.SERVICE_VEHICLE -> handleServiceVehicleInteraction()
            InteractableKind.WORKBENCH -> {
                val active = serviceSystem.activeOrder
                if (active != null && active.status == ServiceTaskStatus.IN_SERVICE) {
                    "Servis ${active.requestedService.displayName} berjalan ${(active.progressRatio * 100).toInt()}% — tunggu sampai selesai."
                } else {
                    "Meja Kerja: pelanggan akan datang membawa kendaraannya, menjelaskan di kasir, lalu duduk menunggu."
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
                    "Kompresor membantu servis ${active.requestedService.displayName} (${(active.progressRatio * 100).toInt()}%)."
                } else {
                    "Kompresor siap digunakan saat servis berjalan."
                }
            }
            InteractableKind.WORKSHOP_CASHIER -> handleWorkshopCashierInteraction()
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
                serviceSystem.startServiceForNextCustomer()
                serviceSystem.lastStatusMessage
            }
            active.status == ServiceTaskStatus.IN_SERVICE -> {
                // v10: servis berjalan otomatis dengan progress bar;
                // pemain terkunci fokus bekerja, tidak bisa di-skip klik.
                if (active.servicedByEmployee) {
                    "Karyawan sedang mengerjakan ${active.requestedService.displayName} (${(active.progressRatio * 100).toInt()}%). Kamu bebas bergerak."
                } else {
                    "Kamu sedang mengerjakan ${active.requestedService.displayName} (${(active.progressRatio * 100).toInt()}%). Fokus dulu sampai selesai."
                }
            }
            active.status == ServiceTaskStatus.READY_FOR_PICKUP -> {
                "${active.customerName} menuju kasir untuk membayar. Temui dia di meja kasir bengkel."
            }
            else -> serviceSystem.lastStatusMessage
        }
    }

    /** Meja kasir bengkel v10: terima pembayaran / info pelanggan. */
    private fun handleWorkshopCashierInteraction(): String {
        val active = serviceSystem.activeOrder
        if (active != null && active.status == ServiceTaskStatus.READY_FOR_PICKUP) {
            serviceSystem.completeAndCollectPayment()
            return serviceSystem.lastStatusMessage
        }
        val front = serviceSystem.frontOrder
        return when {
            front == null ->
                "Kasir bengkel: belum ada pelanggan. Buka bengkel dan tunggu pelanggan datang membawa kendaraannya."
            front.phase == CustomerPhase.AT_CASHIER_EXPLAIN ->
                "${front.customerName} menjelaskan: ${com.bengkel.life.workshop.serviceComplaint(front.requestedService)} Minta ${front.requestedService.displayName}, estimasi ${com.bengkel.life.ui.fmtRp(front.totalPrice)}. Dia akan duduk menunggu."
            front.phase == CustomerPhase.WAITING_SEATED && active == null -> {
                serviceSystem.startServiceForNextCustomer()
                serviceSystem.lastStatusMessage
            }
            front.phase == CustomerPhase.IN_SERVICE ->
                "Servis ${front.requestedService.displayName} untuk ${front.customerName} berjalan ${(front.progressRatio * 100).toInt()}%."
            else -> "${front.customerName} ${front.phase.label}."
        }
    }
}
