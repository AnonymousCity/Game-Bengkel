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

/**
 * Tahap quest berbasis NPC (v9), diturunkan dari status + introTalkDone +
 * readyToTurnIn pada [QuestProgressState]:
 * LOCKED -> NEED_INTRO (temui NPC) -> IN_PROGRESS (kerjakan objektif)
 * -> READY_TO_TURN_IN (kembali ke NPC) -> COMPLETED (reward dari outro).
 */
enum class QuestStage {
    LOCKED,
    NEED_INTRO,
    IN_PROGRESS,
    READY_TO_TURN_IN,
    COMPLETED
}

/** Fase dialog hasil [QuestSystem.talkToNpc]. */
enum class QuestTalkPhase {
    INTRO,
    OUTRO,
    INFO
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
    val nextQuestIds: List<String>,
    /** Id NPC pemberi/penyerahan quest: "wijaya", "ratna", "bara", "dito", "paman". */
    val npcId: String = "",
    val npcName: String = relatedNpc,
    val npcRole: String = "",
    /** Label lokasi NPC untuk petunjuk HUD, mis. "depan bengkel". */
    val npcLocationLabel: String = "",
    /** Dialog pembuka quest; placeholder {player} diganti nama karakter. */
    val introLines: List<String> = emptyList(),
    /** Dialog penyerahan quest (outro); placeholder {player} diganti nama karakter. */
    val outroLines: List<String> = emptyList()
)

data class QuestProgressState(
    val definition: QuestDefinition,
    var status: QuestStatus,
    var currentValue: Int = 0,
    /** true setelah dialog intro dengan NPC selesai; sebelum itu objektif terkunci. */
    var introTalkDone: Boolean = false,
    /** true setelah target tercapai; quest baru selesai setelah outro ke NPC yang sama. */
    var readyToTurnIn: Boolean = false
) {
    val stage: QuestStage
        get() = when {
            status == QuestStatus.COMPLETED -> QuestStage.COMPLETED
            status == QuestStatus.LOCKED -> QuestStage.LOCKED
            readyToTurnIn -> QuestStage.READY_TO_TURN_IN
            !introTalkDone -> QuestStage.NEED_INTRO
            else -> QuestStage.IN_PROGRESS
        }

    /** Kompatibilitas v8: sekarang berarti siap diserahkan ke NPC (bukan auto-claim). */
    val isReadyToClaim: Boolean
        get() = status == QuestStatus.ACTIVE && readyToTurnIn
}

/** Hasil bicara ke NPC quest; [lines] sudah mengganti {player} dengan nama karakter. */
data class QuestTalkResult(
    val questId: String,
    val title: String,
    val npcName: String,
    val lines: List<String>,
    val phase: QuestTalkPhase,
    val completedNow: Boolean,
    val npcId: String = "",
    /** Reward yang baru diberikan; hanya terisi bila [completedNow] true. */
    val reward: QuestReward? = null
)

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
            reward = QuestReward(money = 600, xp = 60, reputation = 5),
            nextQuestIds = listOf("mq_2_compressor", "sq_1_first_mechanic"),
            npcId = "wijaya",
            npcName = "Pak Wijaya",
            npcRole = "Penagih & Kreditur Lama",
            npcLocationLabel = "trotoar barat bengkel",
            introLines = listOf(
                "{player}, jadi kamu yang meneruskan bengkel ayahmu. Utangnya belum lunas, jadi buktikan dulu bengkel ini masih bisa jalan.",
                "Buka bengkelmu dan selesaikan satu servis pelanggan. Setelah itu kembali ke saya, kita bicarakan langkah berikutnya."
            ),
            outroLines = listOf(
                "Satu servis selesai. Bagus, {player}, bengkel ini ternyata belum mati.",
                "Ini modal kecil dariku. Pakai untuk mengembangkan bengkel, dan jangan lupa cicilan utang ayahmu."
            )
        ),
        QuestDefinition(
            id = "mq_2_compressor",
            category = QuestCategory.MAIN_QUEST,
            title = "Beli Kompresor Angin Pro",
            description = "Kumpulkan uang dari perbaikan kendaraan dan beli Kompresor Angin Pro di menu Kelola -> Upgrade.",
            objectiveType = QuestObjectiveType.BUY_COMPRESSOR_UPGRADE,
            targetValue = 1,
            relatedNpc = "Bu Ratna",
            reward = QuestReward(money = 750, xp = 80, reputation = 6),
            nextQuestIds = listOf("mq_3_story_progress", "sq_2_debt_relief"),
            npcId = "ratna",
            npcName = "Bu Ratna",
            npcRole = "Pemasok Suku Cadang",
            npcLocationLabel = "Toko Suku Cadang",
            introLines = listOf(
                "{player}, ayahmu dulu pelanggan setia toko saya. Kalau mau servis makin cepat, bengkelmu butuh Kompresor Angin Pro.",
                "Kumpulkan uang dari servis lalu beli kompresornya di menu Kelola, bagian Upgrade. Kabari saya kalau sudah terpasang."
            ),
            outroLines = listOf(
                "Kompresor barunya sudah bunyi, ya? Kerja bengkelmu pasti jauh lebih ngebut sekarang.",
                "Ini bonus dari saya, {player}. Jaga pasokan suku cadangmu, jangan sampai stok kosong pas pelanggan ramai."
            )
        ),
        QuestDefinition(
            id = "mq_3_story_progress",
            category = QuestCategory.MAIN_QUEST,
            title = "Hadapi Konflik & Selidiki Jejak Ayah",
            description = "Buat 3 pilihan dialog cerita bersama tokoh/catatan ayah untuk membuka lanjutan kisah.",
            objectiveType = QuestObjectiveType.TALK_STORY_CHOICE,
            targetValue = 3,
            relatedNpc = "Bara",
            reward = QuestReward(money = 1_250, xp = 120, reputation = 10),
            nextQuestIds = listOf("mq_4_big_workshop"),
            npcId = "bara",
            npcName = "Bara",
            npcRole = "Pemilik Bengkel Pesaing",
            npcLocationLabel = "Bengkel Pesaing",
            introLines = listOf(
                "Jadi kamu {player}, anak pemilik bengkel tua itu. Jalan ini sempit, bengkel kecil biasanya tidak bertahan lama.",
                "Kalau berani, hadapi orang-orang yang dulu berurusan dengan ayahmu dan buat pilihanmu sendiri. Tiga pilihan cerita, lalu temui saya lagi."
            ),
            outroLines = listOf(
                "Kamu sudah menghadapi mereka semua dan tetap berdiri. Ternyata nyalimu tidak sekecil bengkelmu, {player}.",
                "Ambil ini. Anggap saja pengakuan dari pesaingmu — untuk sementara."
            )
        ),
        QuestDefinition(
            id = "mq_4_big_workshop",
            category = QuestCategory.MAIN_QUEST,
            title = "Kembangkan Bengkel Menjadi Besar",
            description = "Selesaikan total 5 servis kendaraan untuk memperkuat posisi bengkel di kota.",
            objectiveType = QuestObjectiveType.COMPLETE_SERVICES,
            targetValue = 5,
            relatedNpc = "Paman Darma",
            reward = QuestReward(money = 2_500, xp = 200, reputation = 15),
            nextQuestIds = emptyList(),
            npcId = "paman",
            npcName = "Paman Darma",
            npcRole = "Paman & Penjaga Bengkel",
            npcLocationLabel = "trotoar barat bengkel",
            introLines = listOf(
                "{player}, bengkel ayahmu mulai hidup lagi. Sekarang buktikan bengkel ini bisa besar: selesaikan total lima servis kendaraan.",
                "Paman tunggu di trotoar barat bengkel. Kalau sudah lima, kembali ke sini, ada sesuatu dari ayahmu untukmu."
            ),
            outroLines = listOf(
                "Lima servis selesai. Ayahmu pasti bangga melihat bengkelnya ramai lagi, {player}.",
                "Ini uang yang dulu dititipkan ayahmu untuk bengkel. Pakai baik-baik, dan teruskan warisannya."
            )
        ),
        QuestDefinition(
            id = "sq_1_first_mechanic",
            category = QuestCategory.SIDE_QUEST,
            title = "Rekrut Asisten Mekanik",
            description = "Rekrut 1 karyawan mekanik di tab Karyawan Mekanik agar pekerjaan ikut berjalan otomatis.",
            objectiveType = QuestObjectiveType.HIRE_MECHANIC,
            targetValue = 1,
            relatedNpc = "Dito",
            reward = QuestReward(money = 500, xp = 70, reputation = 4),
            nextQuestIds = emptyList(),
            npcId = "dito",
            npcName = "Dito",
            npcRole = "Kandidat Mekanik",
            npcLocationLabel = "Taman Kota",
            introLines = listOf(
                "Halo {player}! Saya Dito, mekanik muda yang lagi cari bengkel. Kerja sendirian itu berat, lho.",
                "Rekrut satu mekanik lewat tab Karyawan Mekanik, nanti pekerjaanmu ikut berjalan otomatis. Habis itu kabari saya lagi ya."
            ),
            outroLines = listOf(
                "Nah, sekarang bengkelmu punya tim! Servis bakal jauh lebih ringan, {player}.",
                "Ini sedikit bantuan dari saya. Semoga bengkelmu makin ramai!"
            )
        ),
        QuestDefinition(
            id = "sq_2_debt_relief",
            category = QuestCategory.SIDE_QUEST,
            title = "Kurangi Utang Warisan Ayah",
            description = "Cicil utang ayah minimal Rp2.500 pada tab Keuangan.",
            objectiveType = QuestObjectiveType.PAY_DEBT_AMOUNT,
            targetValue = 2_500,
            relatedNpc = "Pak Wijaya",
            reward = QuestReward(money = 900, xp = 90, reputation = 6),
            nextQuestIds = emptyList(),
            npcId = "wijaya",
            npcName = "Pak Wijaya",
            npcRole = "Penagih & Kreditur Lama",
            npcLocationLabel = "trotoar barat bengkel",
            introLines = listOf(
                "{player}, soal utang ayahmu: saya tidak menuntut lunas sekaligus, tapi tunjukkan keseriusanmu.",
                "Cicil minimal Rp2.500 lewat tab Keuangan atau aplikasi Bank, lalu kembali ke saya."
            ),
            outroLines = listOf(
                "Cicilanmu masuk. Kamu memang serius melunasi utang ayahmu, {player}.",
                "Ini keringanan dariku. Lanjutkan, bengkelmu punya masa depan."
            )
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
            states[def.id] = QuestProgressState(
                definition = def,
                status = initialStatus,
                currentValue = 0,
                introTalkDone = false,
                readyToTurnIn = false
            )
        }
    }

    fun getAllQuests(): List<QuestProgressState> = states.values.toList()

    fun getActiveQuests(): List<QuestProgressState> = states.values.filter { it.status == QuestStatus.ACTIVE }

    /**
     * Quest yang bisa ditindaklanjuti lewat NPC [npcId] sekarang:
     * prioritas siap diserahkan (readyToTurnIn), lalu belum intro.
     * Quest yang sedang dikerjakan tidak dikembalikan (tidak perlu penanda),
     * tapi [talkToNpc] tetap memberi dialog pengingat INFO untuknya.
     */
    fun questForNpc(npcId: String): QuestProgressState? {
        val mine = states.values.filter {
            it.status == QuestStatus.ACTIVE && it.definition.npcId == npcId
        }
        return mine.firstOrNull { it.readyToTurnIn }
            ?: mine.firstOrNull { !it.introTalkDone }
    }

    /**
     * Bicara ke NPC quest. Intro membuka objektif; outro (saat target
     * tercapai) menyelesaikan quest, membuka quest berikutnya, dan memanggil
     * [onCompleted] sekali untuk pemberian reward oleh pemanggil.
     * Mengembalikan null bila NPC tidak punya quest aktif sama sekali.
     */
    fun talkToNpc(
        npcId: String,
        onCompleted: ((QuestProgressState) -> Unit)? = null,
        playerName: String = "Raka"
    ): QuestTalkResult? {
        val actionable = questForNpc(npcId)
        if (actionable == null) {
            val inProgress = states.values.firstOrNull {
                it.status == QuestStatus.ACTIVE && it.introTalkDone &&
                    !it.readyToTurnIn && it.definition.npcId == npcId
            } ?: return null
            val def = inProgress.definition
            return QuestTalkResult(
                questId = def.id,
                title = def.title,
                npcName = def.npcName,
                lines = listOf(
                    "Bagaimana, {player}? ${objectiveHint(inProgress)}",
                    "Selesaikan dulu, lalu kembali ke saya di ${def.npcLocationLabel}."
                ).map { it.replace("{player}", playerName) },
                phase = QuestTalkPhase.INFO,
                completedNow = false,
                npcId = def.npcId
            )
        }

        val def = actionable.definition
        return if (actionable.readyToTurnIn) {
            completeQuest(actionable)
            onCompleted?.invoke(actionable)
            QuestTalkResult(
                questId = def.id,
                title = def.title,
                npcName = def.npcName,
                lines = def.outroLines.map { it.replace("{player}", playerName) },
                phase = QuestTalkPhase.OUTRO,
                completedNow = true,
                npcId = def.npcId,
                reward = def.reward
            )
        } else {
            actionable.introTalkDone = true
            // Progres lama (mis. dari save lama) yang sudah mencapai target
            // langsung siap diserahkan pada pembicaraan berikutnya.
            if (actionable.currentValue >= def.targetValue) {
                actionable.currentValue = def.targetValue
                actionable.readyToTurnIn = true
            }
            QuestTalkResult(
                questId = def.id,
                title = def.title,
                npcName = def.npcName,
                lines = def.introLines.map { it.replace("{player}", playerName) },
                phase = QuestTalkPhase.INTRO,
                completedNow = false,
                npcId = def.npcId
            )
        }
    }

    /**
     * Petunjuk satu baris sesuai tahap quest. [short] untuk panel
     * objective HUD kecil (<=26 karakter); bentuk penuh untuk Kelola.
     */
    fun objectiveHint(state: QuestProgressState, short: Boolean = false): String {
        val def = state.definition
        if (short) return when (state.stage) {
            QuestStage.LOCKED -> "Quest terkunci"
            QuestStage.COMPLETED -> "Semua quest selesai"
            QuestStage.NEED_INTRO -> "Temui ${def.npcName}"
            QuestStage.READY_TO_TURN_IN -> "Kembali ke ${def.npcName}"
            QuestStage.IN_PROGRESS -> when (def.objectiveType) {
                QuestObjectiveType.COMPLETE_SERVICES ->
                    "Servis pelanggan (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.BUY_COMPRESSOR_UPGRADE ->
                    "Beli Kompresor Pro (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.HIRE_MECHANIC ->
                    "Rekrut mekanik (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.PAY_DEBT_AMOUNT ->
                    "Cicil utang (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.TALK_STORY_CHOICE ->
                    "Pilihan cerita NPC (${state.currentValue}/${def.targetValue})"
            }
        }
        return when (state.stage) {
            QuestStage.LOCKED -> "Selesaikan quest sebelumnya: ${def.title}"
            QuestStage.COMPLETED -> "Selesai: ${def.title}"
            QuestStage.NEED_INTRO -> "Temui ${def.npcName} di ${def.npcLocationLabel}"
            QuestStage.READY_TO_TURN_IN -> "Kembali ke ${def.npcName} di ${def.npcLocationLabel}"
            QuestStage.IN_PROGRESS -> when (def.objectiveType) {
                QuestObjectiveType.COMPLETE_SERVICES ->
                    "Servis kendaraan pelanggan (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.BUY_COMPRESSOR_UPGRADE ->
                    "Beli Kompresor Angin Pro (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.HIRE_MECHANIC ->
                    "Rekrut mekanik (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.PAY_DEBT_AMOUNT ->
                    "Cicil utang ayah (${state.currentValue}/${def.targetValue})"
                QuestObjectiveType.TALK_STORY_CHOICE ->
                    "Buat pilihan cerita lewat NPC (${state.currentValue}/${def.targetValue})"
            }
        }
    }

    /**
     * Catat progres objektif. Hanya dihitung setelah intro NPC selesai;
     * mencapai target hanya membuat quest siap diserahkan (readyToTurnIn),
     * TIDAK menyelesaikan quest / memberi reward. [onQuestCompleted] tidak
     * pernah dipanggil dari sini (hanya dari outro [talkToNpc]); parameter
     * dipertahankan untuk kompatibilitas pemanggil v8.
     */
    fun recordProgress(
        type: QuestObjectiveType,
        amount: Int,
        onQuestCompleted: (QuestProgressState) -> Unit = {}
    ) {
        if (amount <= 0) return
        states.values.forEach { state ->
            if (state.status == QuestStatus.ACTIVE && state.introTalkDone &&
                !state.readyToTurnIn && state.definition.objectiveType == type
            ) {
                state.currentValue = (state.currentValue + amount)
                    .coerceAtMost(state.definition.targetValue)
                if (state.currentValue >= state.definition.targetValue) {
                    state.readyToTurnIn = true
                }
            }
        }
    }

    /**
     * Sinkronkan progres absolut (total servis, jumlah karyawan, total
     * pilihan cerita, total cicilan, kepemilikan kompresor).
     *
     * Normal: hanya quest yang intro-nya sudah selesai yang dihitung;
     * capaian sebelum intro tidak dihitung sampai pemain bicara ke NPC
     * (pemanggil menyinkronkan ulang setelah intro, sehingga capaian lama
     * yang tidak bisa diulang — mis. kompresor sudah terbeli — tidak
     * membuat quest macet).
     *
     * [legacySaveSync] true (memuat save sebelum v9): capaian lama yang
     * sudah ada dianggap intro sudah terjadi; bila target tercapai quest
     * menjadi readyToTurnIn, reward tetap menunggu outro ke NPC.
     *
     * Tidak pernah menyelesaikan quest / memanggil [onQuestCompleted].
     */
    fun syncAbsoluteProgress(
        type: QuestObjectiveType,
        absoluteValue: Int,
        legacySaveSync: Boolean = false,
        onQuestCompleted: (QuestProgressState) -> Unit = {}
    ) {
        states.values.forEach { state ->
            if (state.status != QuestStatus.ACTIVE || state.definition.objectiveType != type) {
                return@forEach
            }
            if (!state.introTalkDone) {
                val hasLegacyProgress = absoluteValue > 0 || state.currentValue > 0
                if (!legacySaveSync || !hasLegacyProgress) return@forEach
                state.introTalkDone = true
            }
            if (state.readyToTurnIn) return@forEach
            state.currentValue = maxOf(state.currentValue, absoluteValue)
                .coerceIn(0, state.definition.targetValue)
            if (state.currentValue >= state.definition.targetValue) {
                state.readyToTurnIn = true
            }
        }
    }

    /** Selesaikan quest + buka quest berikutnya. Hanya dari outro [talkToNpc]. */
    private fun completeQuest(state: QuestProgressState) {
        if (state.status == QuestStatus.COMPLETED) return
        state.status = QuestStatus.COMPLETED
        state.currentValue = state.definition.targetValue
        state.introTalkDone = true
        state.readyToTurnIn = false
        state.definition.nextQuestIds.forEach { nextId ->
            val nextState = states[nextId]
            if (nextState != null && nextState.status == QuestStatus.LOCKED) {
                nextState.status = QuestStatus.ACTIVE
                nextState.introTalkDone = false
                nextState.readyToTurnIn = false
            }
        }
    }

    /**
     * Format v9: "STATUS:value:intro(0/1):ready(0/1)".
     * Format lama v8 "STATUS:value" tetap diterima [importStatuses].
     */
    fun exportStatuses(): Map<String, String> =
        states.mapValues {
            val s = it.value
            "${s.status.name}:${s.currentValue}:${if (s.introTalkDone) 1 else 0}:${if (s.readyToTurnIn) 1 else 0}"
        }

    fun importStatuses(savedMap: Map<String, String>) {
        savedMap.forEach { (id, encoded) ->
            val target = states[id] ?: return@forEach
            val parts = encoded.split(":")
            val parsedStatus = parts.getOrNull(0)?.let { s ->
                QuestStatus.entries.find { it.name == s.trim() }
            } ?: return@forEach
            val parsedVal = parts.getOrNull(1)?.trim()?.toIntOrNull()
                ?.coerceIn(0, target.definition.targetValue) ?: 0
            target.status = parsedStatus
            target.currentValue = parsedVal

            val hasStageFields = parts.size >= 4
            if (hasStageFields) {
                target.introTalkDone = parts[2].trim() == "1"
                target.readyToTurnIn = parts[3].trim() == "1"
            } else {
                // Save lama (v8 ke bawah) belum punya tahap NPC: progres yang
                // sudah ada berarti pemain lama sudah menjalani quest ini,
                // jadi intro dianggap selesai dan target tercapai berarti
                // siap diserahkan ke NPC (reward belum diberikan).
                target.introTalkDone = parsedVal > 0 || parsedStatus == QuestStatus.COMPLETED
                target.readyToTurnIn = false
            }
            // Perbaikan konsistensi: tidak boleh macet di keadaan mustahil.
            when {
                parsedStatus == QuestStatus.COMPLETED -> {
                    target.currentValue = target.definition.targetValue
                    target.introTalkDone = true
                    target.readyToTurnIn = false
                }
                parsedStatus == QuestStatus.ACTIVE &&
                    parsedVal >= target.definition.targetValue -> {
                    target.introTalkDone = true
                    target.readyToTurnIn = true
                }
                parsedStatus == QuestStatus.ACTIVE && target.readyToTurnIn &&
                    parsedVal < target.definition.targetValue -> {
                    // ready tapi target belum tercapai (data korup): turunkan
                    // ke tahap pengerjaan, intro tetap dianggap selesai.
                    target.readyToTurnIn = false
                    target.introTalkDone = true
                }
                parsedStatus == QuestStatus.LOCKED -> {
                    target.readyToTurnIn = false
                }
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
