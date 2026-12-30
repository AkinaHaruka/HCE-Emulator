package com.akinachan.ecard.model

import com.akinachan.ecard.iso7816.hex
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
    var sfi: Int? = null,
    var maxRecords: Int? = null,
    var cyclic: Boolean = true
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
    var ats: String = "",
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

    fun replaceCard(cardId: String, replacement: HceCard): CardWallet {
        val index = cards.indexOfFirst { it.id == cardId }
        check(index >= 0) { "卡片已删除" }
        val existing = cards[index]
        val updated = existing.copy(
            displayName = replacement.displayName.trim().ifEmpty { existing.displayName },
            files = replacement.files.map { it.detached() }.toMutableList(),
            uid = replacement.uid,
            ats = replacement.ats,
            profileId = replacement.profileId,
            artwork = existing.artwork?.copyOf()
        )
        val nextCards = cards.toMutableList().apply { this[index] = updated }
        return CardWallet(nextCards, selectedId)
    }
}

data class CardSummary(
    val id: String,
    val displayName: String,
    val uid: String,
    val ats: String = "",
    val hasArtwork: Boolean,
    val artworkHash: Int,
    val colorIndex: Int
)

fun defaultHceCardName(uid: String = ""): String {
    val cleaned = uid.filter { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    return if (cleaned.length >= 4) "HCE卡 ${cleaned.takeLast(4).uppercase()}" else "HCE卡"
}

/**
 * Formats Android IsoDep.historicalBytes (NFC-A ATS historical bytes) into MiPayHCE v2
 * historical-bytes-only ATS hex: fixed 4-byte zero header `00000000` + 1..15 non-zero bytes.
 * Returns empty string if null, empty, >15 bytes, or all zeros (falls back to default ATS).
 */
fun historicalBytesToAtsHex(historicalBytes: ByteArray?): String {
    if (historicalBytes == null || historicalBytes.size !in 1..15) return ""
    if (historicalBytes.none { it != 0.toByte() }) return ""
    return "00000000" + historicalBytes.hex()
}
