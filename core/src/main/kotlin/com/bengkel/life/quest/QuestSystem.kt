package com.bengkel.life.quest

enum class QuestCategory {
    MAIN_QUEST,
    SIDE_QUEST
}

enum class QuestStatus {
    LOCKED,
    ACTIVE,
    COMPLETED
}

enum class QuestObjectiveType {
    COMPLETE_SERVICES,
    BUY_COMPRESSOR_UPGRADE,
    HIRE_MECHANIC,
    PAY_DEBT_AMOUNT,
    TALK_STORY_CHOICE
}

data class QuestReward(
    val money: Int,
    val xp: Int,
    val reputation: Int
)

data class QuestDefinition(
    val id: String,
    val category: QuestCategory,
    val title: String,
    val description: String,
    val objectiveType: QuestObjectiveType,
    val targetValue: Int,
    val relatedNpc: String,
    val reward: QuestReward,
    val nextQuestIds: List<String>
)

data class QuestProgressState(
    val definition: QuestDefinition,
    var status: QuestStatus,
    var currentValue: Int = 0
) {
    val isReadyToClaim: Boolean
        get() = status == QuestStatus.ACTIVE && currentValue >= definition.targetValue
}

class QuestSystem {
    private val definitions: List<QuestDefinition> = listOf(
        QuestDefinition(
            id = "mq_1_first_service",
            category = QuestCategory.MAIN_QUEST,
            title = "Bangunkan Bengkel & Servis Pertama",
            description = "Selesaikan 1 pekerjaan servis kendaraan pelanggan untuk membuktikan bengkel masih hidup.",
            objectiveType = QuestObjectiveType.COMPLETE_SERVICES,
            targetValue = 1,
            relatedNpc = "Pak Wijaya",
            reward = QuestReward(money = 120_000, xp = 60, reputation = 5),
            nextQuestIds = listOf("mq_2_compressor", "sq_1_first_mechanic")
        ),
        QuestDefinition(
            id = "mq_2_compressor",
            category = QuestCategory.MAIN_QUEST,
            title = "Beli Kompresor Angin Pro",
            description = "Kumpulkan uang dari perbaikan kendaraan dan beli Kompresor Angin Pro di menu Kelola -> Upgrade.",
            objectiveType = QuestObjectiveType.BUY_COMPRESSOR_UPGRADE,
            targetValue = 1,
            relatedNpc = "Bu Ratna",
            reward = QuestReward(money = 150_000, xp = 80, reputation = 6),
            nextQuestIds = listOf("mq_3_story_progress", "sq_2_debt_relief")
        ),
        QuestDefinition(
            id = "mq_3_story_progress",
            category = QuestCategory.MAIN_QUEST,
            title = "Hadapi Konflik & Selidiki Jejak Ayah",
            description = "Buat 3 pilihan dialog cerita bersama tokoh/catatan ayah untuk membuka lanjutan kisah.",
            objectiveType = QuestObjectiveType.TALK_STORY_CHOICE,
            targetValue = 3,
            relatedNpc = "Bara & Bu Ratna",
            reward = QuestReward(money = 250_000, xp = 120, reputation = 10),
            nextQuestIds = listOf("mq_4_big_workshop")
        ),
        QuestDefinition(
            id = "mq_4_big_workshop",
            category = QuestCategory.MAIN_QUEST,
            title = "Kembangkan Bengkel Menjadi Besar",
            description = "Selesaikan total 5 servis kendaraan untuk memperkuat posisi bengkel di kota.",
            objectiveType = QuestObjectiveType.COMPLETE_SERVICES,
            targetValue = 5,
            relatedNpc = "Raka",
            reward = QuestReward(money = 500_000, xp = 200, reputation = 15),
            nextQuestIds = emptyList()
        ),
        QuestDefinition(
            id = "sq_1_first_mechanic",
            category = QuestCategory.SIDE_QUEST,
            title = "Rekrut Asisten Mekanik",
            description = "Rekrut 1 karyawan mekanik di tab Karyawan Mekanik agar pekerjaan ikut berjalan otomatis.",
            objectiveType = QuestObjectiveType.HIRE_MECHANIC,
            targetValue = 1,
            relatedNpc = "Dito",
            reward = QuestReward(money = 100_000, xp = 70, reputation = 4),
            nextQuestIds = emptyList()
        ),
        QuestDefinition(
            id = "sq_2_debt_relief",
            category = QuestCategory.SIDE_QUEST,
            title = "Kurangi Utang Warisan Ayah",
            description = "Cicil utang ayah minimal Rp500.000 pada tab Keuangan.",
            objectiveType = QuestObjectiveType.PAY_DEBT_AMOUNT,
            targetValue = 500_000,
            relatedNpc = "Pak Wijaya",
            reward = QuestReward(money = 180_000, xp = 90, reputation = 6),
            nextQuestIds = emptyList()
        )
    )

    private val states: MutableMap<String, QuestProgressState> = linkedMapOf()

    init {
        resetQuests()
    }

    fun resetQuests() {
        states.clear()
        definitions.forEachIndexed { idx, def ->
            val initialStatus = if (idx == 0) QuestStatus.ACTIVE else QuestStatus.LOCKED
            states[def.id] = QuestProgressState(definition = def, status = initialStatus, currentValue = 0)
        }
    }

    fun getAllQuests(): List<QuestProgressState> = states.values.toList()

    fun getActiveQuests(): List<QuestProgressState> = states.values.filter { it.status == QuestStatus.ACTIVE }

    fun recordProgress(
        type: QuestObjectiveType,
        amount: Int,
        onQuestCompleted: (QuestProgressState) -> Unit
    ) {
        if (amount <= 0) return
        states.values.forEach { state ->
            if (state.status == QuestStatus.ACTIVE && state.definition.objectiveType == type) {
                state.currentValue = (state.currentValue + amount).coerceAtMost(state.definition.targetValue)
                if (state.isReadyToClaim) {
                    completeQuest(state.definition.id, onQuestCompleted)
                }
            }
        }
    }

    fun syncAbsoluteProgress(
        type: QuestObjectiveType,
        absoluteValue: Int,
        onQuestCompleted: (QuestProgressState) -> Unit
    ) {
        states.values.forEach { state ->
            if (state.status == QuestStatus.ACTIVE && state.definition.objectiveType == type) {
                state.currentValue = maxOf(state.currentValue, absoluteValue).coerceAtMost(state.definition.targetValue)
                if (state.isReadyToClaim) {
                    completeQuest(state.definition.id, onQuestCompleted)
                }
            }
        }
    }

    private fun completeQuest(questId: String, onQuestCompleted: (QuestProgressState) -> Unit) {
        val state = states[questId] ?: return
        if (state.status == QuestStatus.COMPLETED) return
        state.status = QuestStatus.COMPLETED
        state.currentValue = state.definition.targetValue

        state.definition.nextQuestIds.forEach { nextId ->
            val nextState = states[nextId]
            if (nextState != null && nextState.status == QuestStatus.LOCKED) {
                nextState.status = QuestStatus.ACTIVE
            }
        }
        onQuestCompleted(state)
    }

    fun exportStatuses(): Map<String, String> =
        states.mapValues { "${it.value.status.name}:${it.value.currentValue}" }

    fun importStatuses(savedMap: Map<String, String>) {
        savedMap.forEach { (id, encoded) ->
            val target = states[id] ?: return@forEach
            val parts = encoded.split(":")
            val parsedStatus = parts.getOrNull(0)?.let { s ->
                QuestStatus.entries.find { it.name == s }
            }
            val parsedVal = parts.getOrNull(1)?.toIntOrNull()
            if (parsedStatus != null) {
                target.status = parsedStatus
            }
            if (parsedVal != null) {
                target.currentValue = parsedVal.coerceIn(0, target.definition.targetValue)
            }
        }
        // Perbaiki save lama: quest lanjutan dari quest yang sudah selesai
        // harus terbuka, bukan terkunci selamanya.
        states.values.forEach { state ->
            if (state.status == QuestStatus.COMPLETED) {
                state.definition.nextQuestIds.forEach { nextId ->
                    val next = states[nextId]
                    if (next != null && next.status == QuestStatus.LOCKED) {
                        next.status = QuestStatus.ACTIVE
                    }
                }
            }
        }
    }
}
