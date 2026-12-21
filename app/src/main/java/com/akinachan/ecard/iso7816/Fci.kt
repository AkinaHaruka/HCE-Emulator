package com.akinachan.ecard.iso7816

import com.akinachan.ecard.model.CardFile
import com.akinachan.ecard.model.FileKind

/** BER-TLV metadata parser; retains exact original FCI for replay. */
object Fci {
    fun find(bytes: ByteArray, wanted: Int): ByteArray? {
        var i = 0
        while (i < bytes.size) {
            val first = bytes[i++].unsigned()
            var tag = first
            if (first and 31 == 31) {
                do {
                    if (i >= bytes.size) return null
                    val next = bytes[i++].unsigned()
                    tag = (tag shl 8) or next
                } while (next and 128 != 0)
            }
            if (i >= bytes.size) return null
            var length = bytes[i++].unsigned()
            if (length and 128 != 0) {
                val count = length and 127
                if (count !in 1..2 || i + count > bytes.size) return null
                length = 0
                repeat(count) { length = (length shl 8) or bytes[i++].unsigned() }
            }
            if (i + length > bytes.size) return null
            val value = bytes.copyOfRange(i, i + length)
            if (tag == wanted) return value
            if (first and 32 != 0) find(value, wanted)?.let { return it }
            i += length
        }
        return null
    }

    fun apply(file: CardFile, bytes: ByteArray) {
        file.fci = bytes
        if (file.kind == FileKind.DIRECTORY) {
            file.directoryName = find(bytes, 0x84) ?: file.directoryName
        }
        find(bytes, 0x88)?.firstOrNull()?.unsigned()?.takeIf { it in 1..30 }?.let {
            file.sfi = it
        }
    }
}
