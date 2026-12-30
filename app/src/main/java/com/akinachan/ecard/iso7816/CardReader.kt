package com.akinachan.ecard.iso7816

import com.akinachan.ecard.model.CardFile
import com.akinachan.ecard.model.CardProfile
import com.akinachan.ecard.model.FileKind
import com.akinachan.ecard.model.HceCard
import com.akinachan.ecard.model.defaultHceCardName
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Profile-driven read-only ISO-DEP importer: never sends UPDATE or invented auth credentials. */
class CardReader(
    private val profile: CardProfile,
    private val transceive: (ByteArray) -> ByteArray
) {
    data class Reply(val data: ByteArray, val sw: Int)

    private fun exchange(command: ByteArray): Reply {
        var raw = transceive(command)
        fun parse(bytes: ByteArray): Reply {
            if (bytes.size < 2) throw IOException("卡片返回了不完整的响应")
            return Reply(
                bytes.copyOf(bytes.size - 2),
                (bytes[bytes.size - 2].unsigned() shl 8) or bytes.last().unsigned()
            )
        }
        var r = parse(raw)
        if (r.sw shr 8 == 0x6c && command.size == 5) {
            raw = transceive(command.copyOf().also { it[4] = r.sw.toByte() })
            r = parse(raw)
        }
        val data = ByteArrayOutputStream()
        data.write(r.data)
        var chains = 0
        while (r.sw shr 8 == 0x61) {
            if (++chains > 256) throw IOException("卡片响应链过长")
            r = parse(transceive(byteArrayOf(0, 0xc0.toByte(), 0, 0, r.sw.toByte())))
            data.write(r.data)
        }
        return Reply(data.toByteArray(), r.sw)
    }

    private fun select(path: String): Reply {
        var last = Reply(byteArrayOf(), 0x6a82)
        path.split(':').forEach { fid ->
            last = exchange(byteArrayOf(0, 0xa4.toByte(), 0, 0, 2) + hexBytes(fid))
            if (last.sw != 0x9000) return last
        }
        return last
    }

    fun read(uid: String = "", ats: String = "", progress: (String) -> Unit = {}): HceCard {
        val files = profile.createTemplateFiles()
        val skipPaths = profile.emptyBinaryPaths
        files.forEachIndexed { index, f ->
            if (f.path in skipPaths) return@forEachIndexed
            progress("读取 ${f.path} · ${index + 1}/${files.size}")
            val selection = select(f.path)
            Fci.apply(f, selection.data)
            if (selection.sw != 0x9000) {
                f.available = false
                f.readStatus = selection.sw
            } else if (f.kind != FileKind.DIRECTORY) {
                if (f.kind == FileKind.RECORD) {
                    readRecords(f)
                } else {
                    readBinary(f)
                    if (f.kind == FileKind.UNKNOWN && f.readStatus == 0x6981) {
                        f.available = true
                        f.readStatus = 0x9000
                        readRecords(f)
                    }
                }
            }
        }
        profile.applyTo(files)
        return HceCard(
            displayName = defaultHceCardName(uid),
            addedAt = System.currentTimeMillis(),
            files = files,
            uid = uid,
            ats = ats,
            profileId = profile.id
        )
    }

    private fun readBinary(f: CardFile) {
        val out = ByteArrayOutputStream()
        var warning = 0x9000
        // ISO 7816-4 uses a 15-bit offset. Le=00 requests up to 256 bytes or the remaining data.
        while (out.size() < 32768) {
            val offset = out.size()
            val r = exchange(byteArrayOf(0, 0xb0.toByte(), (offset shr 8).toByte(), offset.toByte(), 0))
            when (r.sw) {
                0x9000, 0x6281, 0x6282 -> {
                    if (r.sw == 0x6281) warning = r.sw
                    out.write(r.data)
                    if (r.data.isEmpty() || r.sw == 0x6282) break
                }
                0x6b00 -> {
                    if (offset == 0) {
                        f.available = false
                        warning = r.sw
                    }
                    break
                }
                else -> {
                    f.available = false
                    warning = r.sw
                    break
                }
            }
        }
        f.bytes = out.toByteArray()
        f.readStatus = warning
        if (f.available) f.kind = FileKind.BINARY
    }

    private fun readRecords(f: CardFile) {
        f.kind = FileKind.RECORD
        val limit = f.maxRecords ?: 255
        for (number in 1..limit) {
            val r = exchange(byteArrayOf(0, 0xb2.toByte(), number.toByte(), 4, 0))
            when (r.sw) {
                0x9000, 0x6281 -> {
                    f.records += r.data
                    if (r.sw == 0x6281) f.readStatus = r.sw
                }
                0x6a83 -> return
                else -> {
                    if (f.records.isEmpty()) {
                        f.available = false
                        f.readStatus = r.sw
                    }
                    return
                }
            }
        }
    }
}
