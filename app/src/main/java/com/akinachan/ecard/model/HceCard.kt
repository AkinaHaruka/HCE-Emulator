package com.akinachan.ecard.model

import java.util.UUID

enum class FileKind { DIRECTORY, BINARY, RECORD, UNKNOWN }

data class CardFile(
    val path: String,
    var kind: FileKind,
    var bytes: ByteArray = byteArrayOf(),
    val records: MutableList<ByteArray> = mutableListOf(),
    var fci: ByteArray = byteArrayOf(),
    var readStatus: Int = 0x9000,
    var available: Boolean = true,
    var directoryName: ByteArray? = null,
    var sfi: Int? = null
) {
    val fid: Int get() = path.substringAfterLast(':').toInt(16)
    val parent: String get() = path.substringBeforeLast(':', "")

    fun detached(): CardFile = copy(
        bytes = bytes.copyOf(),
        records = records.map { it.copyOf() }.toMutableList(),
        fci = fci.copyOf(),
        directoryName = directoryName?.copyOf()
    )
}

data class HceCard(
    var displayName: String,
    val addedAt: Long,
    var artwork: ByteArray? = null,
    val files: MutableList<CardFile>,
    val id: String = UUID.randomUUID().toString(),
    val uid: String = "",
    val profileId: String = "default"
) {
    fun detached(): HceCard = copy(
        artwork = artwork?.copyOf(),
        files = files.map { it.detached() }.toMutableList()
    )

    fun detachedWithoutArtwork(): HceCard = copy(
        artwork = null,
        files = files.map { it.detached() }.toMutableList()
    )

    val unavailable: List<CardFile> get() = files.filter { !it.available }
}

data class CardWallet(
    val cards: List<HceCard> = emptyList(),
    val selectedId: String? = null
) {
    val activeCard: HceCard? get() = cards.find { it.id == selectedId } ?: cards.firstOrNull()

    fun detached(): CardWallet = CardWallet(cards.map { it.detached() }, selectedId)
}

data class CardSummary(
    val id: String,
    val displayName: String,
    val uid: String,
    val hasArtwork: Boolean,
    val artworkHash: Int,
    val colorIndex: Int
)

fun defaultHceCardName(uid: String = ""): String {
    val cleaned = uid.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    return if (cleaned.length >= 4) "HCE卡 ${cleaned.takeLast(4).uppercase()}" else "HCE卡"
}
