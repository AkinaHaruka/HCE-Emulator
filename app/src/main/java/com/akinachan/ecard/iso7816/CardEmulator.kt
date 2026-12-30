package com.akinachan.ecard.iso7816

import com.akinachan.ecard.model.CardFile
import com.akinachan.ecard.model.CardProfile
import com.akinachan.ecard.model.FileKind
import com.akinachan.ecard.model.HceCard
import java.security.SecureRandom

/** One RF session. Pure JVM ISO 7816 command state machine driven by a CardProfile. */
class CardEmulator(
    val card: HceCard,
    private val profile: CardProfile? = null,
    private val persist: (HceCard) -> Unit = {}
) {
    private val rootPath: String = profile?.rootPath ?: "3F00"
    private val rootFid: Int = rootPath.toInt(16)

    init {
        profile?.applyTo(card.files)
    }

    private var directory = rootPath
    private var selected: String? = null
    private var recordIndex = -1
    private var pending = byteArrayOf()

    private class Failure(val sw: Int) : RuntimeException()
    private fun fail(sw: Int): Nothing = throw Failure(sw)

    fun execute(raw: ByteArray): ByteArray {
        val a = try { Apdu(raw) } catch (_: IllegalArgumentException) { return status(0x6700) }
        if (a.cla != 0x00 && a.cla != 0x04) return status(0x6e00)
        if (a.ins != 0xc0) pending = byteArrayOf()
        return try {
            when (a.ins) {
                0xa4 -> select(a)
                0xb0 -> readBinary(a)
                0xb2 -> readRecord(a)
                0xd0, 0xd6 -> updateBinary(a)
                0xdc -> updateRecord(a)
                0xe2 -> appendRecord(a)
                0xc0 -> getResponse(a)
                0x84 -> {
                    if (a.p1 != 0 || a.p2 != 0) fail(0x6a86)
                    if (a.data.isNotEmpty() || a.le !in listOf(4, 8)) fail(0x6700)
                    response(ByteArray(a.le!!).also { SecureRandom().nextBytes(it) })
                }
                0x82, 0x88 -> status(0x9000)
                else -> status(0x6d00)
            }
        } catch (e: Failure) {
            status(e.sw)
        }
    }

    private fun select(a: Apdu): ByteArray {
        if (a.p2 !in listOf(0, 0x0c)) fail(0x6a86)
        val target = when (a.p1) {
            0 -> {
                if (a.data.isEmpty()) {
                    card.files.find { it.path == rootPath }
                } else {
                    if (a.data.size != 2) fail(0x6700)
                    val fid = (a.data[0].unsigned() shl 8) or a.data[1].unsigned()
                    if (fid == rootFid) card.files.find { it.path == rootPath }
                    else card.files.find { it.parent == directory && it.fid == fid }
                }
            }
            4 -> {
                if (a.data.isEmpty()) fail(0x6700)
                card.files.find {
                    it.kind == FileKind.DIRECTORY &&
                        it.directoryName?.contentEquals(a.data) == true &&
                        (it.path == rootPath ||
                            it.path == directory ||
                            it.parent == directory ||
                            it.parent == directory.substringBeforeLast(':', ""))
                }
            }
            else -> fail(0x6a86)
        } ?: fail(0x6a82)
        if (!target.available && target.readStatus == 0x6a82) fail(0x6a82)
        if (target.kind == FileKind.DIRECTORY) {
            directory = target.path
            selected = null
        } else {
            selected = target.path
        }
        recordIndex = -1
        if (a.p2 == 0x0c) return status(0x9000)
        return deliver(target.fci, a.le)
    }

    private fun deliver(data: ByteArray, le: Int?): ByteArray {
        if (le == null || le >= data.size) return response(data)
        pending = data.copyOfRange(le, data.size)
        return response(data.copyOf(le), 0x6100 or pending.size.coerceAtMost(255))
    }

    private fun getResponse(a: Apdu): ByteArray {
        if (a.p1 != 0 || a.p2 != 0 || a.data.isNotEmpty()) fail(0x6a86)
        val le = a.le ?: fail(0x6700)
        val data = pending
        pending = byteArrayOf()
        return deliver(data, le)
    }

    private fun file(sfi: Int = 0): CardFile {
        if (sfi == 31) fail(0x6a86)
        val f = if (sfi == 0) {
            card.files.find { it.path == selected }
        } else {
            card.files.find { it.parent == directory && it.sfi == sfi }
        }
        f ?: fail(0x6a82)
        if (!f.available) fail(f.readStatus.takeIf { it != 0x9000 } ?: 0x6982)
        if (selected != f.path) recordIndex = -1
        selected = f.path
        return f
    }

    private fun binary(a: Apdu): Pair<CardFile, Int> {
        val short = a.p1 and 0x80 != 0
        if (short && a.p1 and 0xe0 != 0x80) fail(0x6a86)
        val f = file(if (short) a.p1 and 31 else 0)
        if (f.kind != FileKind.BINARY) fail(0x6981)
        return f to if (short) a.p2 else (a.p1 shl 8) or a.p2
    }

    private fun readBinary(a: Apdu): ByteArray {
        if (a.data.isNotEmpty()) fail(0x6882)
        val le = a.le ?: fail(0x6700)
        val (f, offset) = binary(a)
        if (offset > f.bytes.size || (offset == f.bytes.size && f.bytes.isNotEmpty())) fail(0x6b00)
        return response(f.bytes.copyOfRange(offset, (offset + le).coerceAtMost(f.bytes.size)), f.readStatus)
    }

    private fun maxRecords(f: CardFile): Int = f.maxRecords ?: 255

    private fun readRecord(a: Apdu): ByteArray {
        if (a.p2 and 7 != 4) fail(0x6a86)
        if (a.data.isNotEmpty()) fail(0x6882)
        val le = a.le ?: fail(0x6700)
        val f = file(a.p2 shr 3)
        if (f.kind != FileKind.RECORD) fail(0x6981)
        val visibleCount = minOf(f.records.size, maxRecords(f))
        val index = if (a.p1 == 0) recordIndex else a.p1 - 1
        if (index !in 0 until visibleCount) fail(0x6a83)
        val data = f.records[index]
        if (le < data.size) fail(0x6c00 or (data.size and 255))
        recordIndex = index
        return response(data, f.readStatus)
    }

    private fun writeData(a: Apdu): ByteArray {
        if (a.le != null || a.data.isEmpty()) fail(0x6700)
        if (a.cla == 4 && a.data.size <= 4) fail(0x6700)
        return if (a.cla == 4) a.data.copyOf(a.data.size - 4) else a.data
    }

    private fun commit(f: CardFile, change: () -> Unit): ByteArray {
        val old = f.detached()
        change()
        f.readStatus = 0x9000
        try {
            persist(card)
        } catch (_: Exception) {
            f.bytes = old.bytes
            f.records.clear()
            f.records.addAll(old.records)
            f.readStatus = old.readStatus
            return status(0x6581)
        }
        return status(0x9000)
    }

    private fun updateBinary(a: Apdu): ByteArray {
        val data = writeData(a)
        val (f, offset) = binary(a)
        if (offset + data.size > f.bytes.size) fail(0x6b00)
        return commit(f) { data.copyInto(f.bytes, offset) }
    }

    private fun updateRecord(a: Apdu): ByteArray {
        if (a.p2 and 7 != 4) fail(0x6a86)
        val data = writeData(a)
        val f = file(a.p2 shr 3)
        if (f.kind != FileKind.RECORD) fail(0x6981)
        val visibleCount = minOf(f.records.size, maxRecords(f))
        val index = if (a.p1 == 0) recordIndex else a.p1 - 1
        if (index !in 0 until visibleCount) fail(0x6a83)
        if (data.size != f.records[index].size) fail(0x6700)
        val result = commit(f) { f.records[index] = data.copyOf() }
        if (result.contentEquals(status(0x9000))) recordIndex = index
        return result
    }

    private fun appendRecord(a: Apdu): ByteArray {
        if (a.p1 != 0 || (a.p2 and 7 != 4 && a.p2 and 7 != 0)) fail(0x6a86)
        val data = writeData(a)
        val f = file(a.p2 shr 3)
        if (f.kind != FileKind.RECORD) fail(0x6981)
        if (f.records.isNotEmpty() && data.size != f.records.first().size) fail(0x6700)
        val limit = maxRecords(f)
        return if (f.cyclic) {
            val result = commit(f) {
                f.records.add(0, data.copyOf())
                while (f.records.size > limit) f.records.removeAt(f.records.lastIndex)
            }
            if (result.contentEquals(status(0x9000))) recordIndex = 0
            result
        } else {
            if (f.records.size >= limit) fail(0x6a84)
            val result = commit(f) { f.records += data.copyOf() }
            if (result.contentEquals(status(0x9000))) recordIndex = f.records.lastIndex
            result
        }
    }
}
