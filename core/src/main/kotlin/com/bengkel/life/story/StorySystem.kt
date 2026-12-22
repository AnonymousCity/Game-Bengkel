package com.bengkel.life.story

enum class StoryChapter(
    val order: Int,
    val title: String,
    val summary: String
) {
    CHAPTER_1_WARISAN(1, "Chapter 1: Warisan Berdebu", "Raka mewarisi bengkel tua almarhum ayahnya yang dibayangi utang & ancaman penyitaan."),
    CHAPTER_2_PASOKAN(2, "Chapter 2: Roda Ekonomi & Pemasok", "Menata uang bengkel, membuka kompresor, dan menjalin relasi dengan Bu Ratna."),
    CHAPTER_3_PERSAINGAN(3, "Chapter 3: Panas di Jalanan", "Menghadapi tekanan Bara dari bengkel pesaing serta pesanan penting pelanggan."),
    CHAPTER_4_RAHASIA_AYAH(4, "Chapter 4: Jejak di Buku Catatan Ayah", "Menyelidiki dokumen lama ayah dan menentukan arah akhir masa depan bengkel.")
}

enum class NpcId(val displayName: String, val role: String) {
    BU_RATNA("Bu Ratna", "Pemasok Suku Cadang"),
    BARA("Bara", "Pemilik Bengkel Pesaing"),
    DITO("Dito", "Kandidat Mekanik"),
    PAK_WIJAYA("Pak Wijaya", "Penagih & Kreditur Lama")
}

data class DialogueChoice(
    val id: String,
    val label: String,
    val replyLine: String,
    val relationDelta: Int = 0,
    val reputationDelta: Int = 0,
    val moneyDelta: Int = 0,
    val advanceChapter: Boolean = false
)

data class DialogueNode(
    val id: String,
    val speaker: String,
    val line: String,
    val choices: List<DialogueChoice>
)

class StorySystem {
    var currentChapter: StoryChapter = StoryChapter.CHAPTER_1_WARISAN
        private set

    var activeNodeId: String = "ch1_wijaya_1"
        private set

    var endingTitle: String? = null
        private set

    /** Total pilihan dialog yang sudah dibuat (untuk quest mq_3). */
    var choicesMade: Int = 0
        private set

    val isFinished: Boolean
        get() = endingTitle != null

    private val npcRelations = mutableMapOf(
        NpcId.BU_RATNA to 0,
        NpcId.BARA to -15,
        NpcId.DITO to 5,
        NpcId.PAK_WIJAYA to -10
    )

    private val nodes: Map<String, DialogueNode> = mapOf(
        "ch1_wijaya_1" to DialogueNode(
            id = "ch1_wijaya_1",
            speaker = "${NpcId.PAK_WIJAYA.displayName} (${NpcId.PAK_WIJAYA.role})",
            line = "Raka, bengkel ayahmu ini masih menyisakan utang lama. Buktikan kamu bisa memutar roda usaha atau aset ini akan dilepas.",
            choices = listOf(
                DialogueChoice(
                    id = "c1_firm",
                    label = "Saya akan melunasi cicilan lewat kerja keras bengkel.",
                    replyLine = "Bagus. Saya beri waktu dan memantau perkembangan usahamu.",
                    relationDelta = 10,
                    reputationDelta = 2,
                    advanceChapter = true
                ),
                DialogueChoice(
                    id = "c1_ask",
                    label = "Kenapa ayah meninggalkan utang sebesar ini, Pak?",
                    replyLine = "Tanyakan pada orang-orang yang bertransaksi dengan ayahmu dulu—termasuk Bu Ratna.",
                    relationDelta = 5,
                    advanceChapter = true
                )
            )
        ),
        "ch2_ratna_1" to DialogueNode(
            id = "ch2_ratna_1",
            speaker = "${NpcId.BU_RATNA.displayName} (${NpcId.BU_RATNA.role})",
            line = "Ayahmu dulu sering menolong mekanik muda, tapi lupa menghitung arus uang. Kalau kompresor sudah ada, kerja bengkelmu bakal jauh lebih ngebut.",
            choices = listOf(
                DialogueChoice(
                    id = "c2_partner",
                    label = "Bantu saya jaga pasokan suku cadang yang stabil, Bu.",
                    replyLine = "Selama kamu jujur dan tepat waktu, saya siap dukung bengkel ini.",
                    relationDelta = 15,
                    reputationDelta = 4,
                    advanceChapter = true
                ),
                DialogueChoice(
                    id = "c2_discount",
                    label = "Boleh saya minta modal awal kecil untuk beli oli & baut?",
                    replyLine = "Ini Rp250 sebagai bantuan awal. Jangan disia-siakan.",
                    relationDelta = 5,
                    moneyDelta = 250,
                    advanceChapter = true
                )
            )
        ),
        "ch3_bara_1" to DialogueNode(
            id = "ch3_bara_1",
            speaker = "${NpcId.BARA.displayName} (${NpcId.BARA.role})",
            line = "Bengkel kecil seperti ini tidak akan bertahan lama di jalan ini, Raka. Pelanggan cepat atau lambat pindah ke tempat yang lebih modern.",
            choices = listOf(
                DialogueChoice(
                    id = "c3_challenge",
                    label = "Kualitas servis dan kepercayaan pelanggan yang menentukan.",
                    replyLine = "Kita lihat saja nanti apakah bengkelmu sanggup bertahan.",
                    relationDelta = -5,
                    reputationDelta = 6,
                    advanceChapter = true
                ),
                DialogueChoice(
                    id = "c3_calm",
                    label = "Persaingan sehat wajar, Bara. Fokus kami perbaiki kendaraan dengan benar.",
                    replyLine = "Hmph... setidaknya kamu tidak asal bicara.",
                    relationDelta = 8,
                    reputationDelta = 4,
                    advanceChapter = true
                )
            )
        ),
        "ch4_father_docs" to DialogueNode(
            id = "ch4_father_docs",
            speaker = "Catatan Lama Bapak Hendra",
            line = "Di balik map lusuh di laci meja kerja, tertulis bahwa ayahmu mengambil pinjaman demi menyelamatkan lahan bengkel & membantu warga saat krisis.",
            choices = listOf(
                DialogueChoice(
                    id = "c4_end_legacy",
                    label = "Teruskan warisan ayah dengan bengkel profesional & berintegritas.",
                    replyLine = "Ending Terbuka: Warisan Kehormatan — Bengkel Raka tumbuh menjadi rujukan terpercaya.",
                    relationDelta = 15,
                    reputationDelta = 10,
                    advanceChapter = true
                ),
                DialogueChoice(
                    id = "c4_end_empire",
                    label = "Fokus ekspansi besar, rekrut tim mekanik & lunasi seluruh utang.",
                    replyLine = "Ending Terbuka: Raja Otomotif Kota — Bengkel berkembang pesat dengan tim mekanik solid.",
                    relationDelta = 10,
                    reputationDelta = 8,
                    moneyDelta = 500,
                    advanceChapter = true
                )
            )
        )
    )

    fun getCurrentNode(): DialogueNode = nodes[activeNodeId] ?: nodes.values.first()

    /**
     * Id NPC pemilik node cerita [nodeId] (v9): pilihan cerita hanya
     * dibahas lewat NPC ini. ch4 adalah catatan di meja kerja ayah,
     * dibahas bersama Paman Darma ("paman").
     */
    fun nodeNpcId(nodeId: String): String? = when (nodeId) {
        "ch1_wijaya_1" -> "wijaya"
        "ch2_ratna_1" -> "ratna"
        "ch3_bara_1" -> "bara"
        "ch4_father_docs" -> "paman"
        else -> null
    }

    /**
     * Id NPC yang harus ditemui untuk pilihan cerita saat ini, atau null
     * bila cerita utama sudah selesai. Nilai: "wijaya" (ch1), "ratna"
     * (ch2), "bara" (ch3), "paman" (ch4, catatan di meja kerja).
     */
    fun currentNodeNpcId(): String? =
        if (isFinished) null else nodeNpcId(activeNodeId)

    fun getRelation(npcId: NpcId): Int = npcRelations[npcId] ?: 0

    fun getAllRelationsSnapshot(): Map<String, Int> =
        npcRelations.entries.associate { it.key.name to it.value }

    fun applyChoice(
        choiceId: String,
        onEffect: (relationDelta: Int, reputationDelta: Int, moneyDelta: Int) -> Unit
    ): String {
        if (isFinished) return "Cerita utama sudah selesai: $endingTitle"
        val node = getCurrentNode()
        val choice = node.choices.find { it.id == choiceId } ?: return "Pilihan dialog tidak ditemukan."
        choicesMade += 1

        // Node ch4 (catatan ayah/Paman) tidak mengubah relasi NPC mana
        // pun; sebelumnya jatuh ke else Bu Ratna sehingga ending
        // menaikkan relasi Bu Ratna tanpa alasan.
        val npcForNode = when (node.id) {
            "ch1_wijaya_1" -> NpcId.PAK_WIJAYA
            "ch2_ratna_1" -> NpcId.BU_RATNA
            "ch3_bara_1" -> NpcId.BARA
            else -> null
        }
        if (npcForNode != null) {
            npcRelations[npcForNode] = ((npcRelations[npcForNode] ?: 0) + choice.relationDelta).coerceIn(-100, 100)
        }
        onEffect(choice.relationDelta, choice.reputationDelta, choice.moneyDelta)

        if (choice.advanceChapter) {
            when (currentChapter) {
                StoryChapter.CHAPTER_1_WARISAN -> {
                    currentChapter = StoryChapter.CHAPTER_2_PASOKAN
                    activeNodeId = "ch2_ratna_1"
                }
                StoryChapter.CHAPTER_2_PASOKAN -> {
                    currentChapter = StoryChapter.CHAPTER_3_PERSAINGAN
                    activeNodeId = "ch3_bara_1"
                }
                StoryChapter.CHAPTER_3_PERSAINGAN -> {
                    currentChapter = StoryChapter.CHAPTER_4_RAHASIA_AYAH
                    activeNodeId = "ch4_father_docs"
                }
                StoryChapter.CHAPTER_4_RAHASIA_AYAH -> {
                    endingTitle = choice.replyLine
                }
            }
        }
        return choice.replyLine
    }

    fun reset() {
        currentChapter = StoryChapter.CHAPTER_1_WARISAN
        activeNodeId = "ch1_wijaya_1"
        endingTitle = null
        choicesMade = 0
        npcRelations[NpcId.BU_RATNA] = 0
        npcRelations[NpcId.BARA] = -15
        npcRelations[NpcId.DITO] = 5
        npcRelations[NpcId.PAK_WIJAYA] = -10
    }

    fun restoreState(
        chapterName: String,
        nodeId: String,
        ending: String?,
        relations: Map<String, Int>,
        choicesMade: Int = 0
    ) {
        this.choicesMade = choicesMade.coerceAtLeast(0)
        currentChapter = StoryChapter.entries.find { it.name == chapterName } ?: StoryChapter.CHAPTER_1_WARISAN
        activeNodeId = if (nodes.containsKey(nodeId)) nodeId else "ch1_wijaya_1"
        endingTitle = ending
        NpcId.entries.forEach { npc ->
            relations[npc.name]?.let { value ->
                npcRelations[npc] = value.coerceIn(-100, 100)
            }
        }
    }
}
