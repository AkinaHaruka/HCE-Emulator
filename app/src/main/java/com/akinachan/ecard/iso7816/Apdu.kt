package com.akinachan.ecard.iso7816

/** ISO 7816 short and extended APDUs. null Le means absent, zero encodes maximum. */
class Apdu(val raw: ByteArray) {
    val cla: Int
    val ins: Int
    val p1: Int
    val p2: Int
    val data: ByteArray
    val le: Int?

    init {
        require(raw.size >= 4) { "Incomplete APDU header" }
        cla = raw[0].unsigned()
        ins = raw[1].unsigned()
        p1 = raw[2].unsigned()
        p2 = raw[3].unsigned()
        var body = byteArrayOf()
        var expected: Int? = null
        if (raw.size == 5) {
            expected = raw[4].unsigned().let { if (it == 0) 256 else it }
        } else if (raw.size > 5) {
            val extended = raw[4].unsigned() == 0
            val start = if (extended) 7 else 5
            require(raw.size >= start)
            val length = if (extended) (raw[5].unsigned() shl 8) or raw[6].unsigned() else raw[4].unsigned()
            if (extended && raw.size == 7) {
                expected = if (length == 0) 65536 else length
            } else {
                require(length > 0 && raw.size >= start + length)
                val tail = raw.size - start - length
                require(tail == 0 || tail == if (extended) 2 else 1)
                body = raw.copyOfRange(start, start + length)
                if (tail > 0) {
                    val n = if (extended) {
                        (raw[start + length].unsigned() shl 8) or raw[start + length + 1].unsigned()
                    } else {
                        raw.last().unsigned()
                    }
                    expected = if (n == 0) { if (extended) 65536 else 256 } else n
                }
            }
        }
        data = body
        le = expected
    }
}

fun Byte.unsigned(): Int = toInt() and 0xff

fun hexBytes(text: String): ByteArray {
    val clean = text.replace(":", "").replace(" ", "")
    require(clean.length % 2 == 0)
    return clean.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

fun ByteArray.hex(): String {
    val digits = "0123456789ABCDEF"
    val chars = CharArray(size * 2)
    forEachIndexed { index, byte ->
        chars[index * 2] = digits[byte.unsigned() shr 4]
        chars[index * 2 + 1] = digits[byte.unsigned() and 15]
    }
    return String(chars)
}

fun status(sw: Int): ByteArray = byteArrayOf((sw shr 8).toByte(), sw.toByte())

fun response(data: ByteArray = byteArrayOf(), sw: Int = 0x9000): ByteArray = data + status(sw)
