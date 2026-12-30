package com.akinachan.ecard.model

import com.akinachan.ecard.iso7816.Fci
import com.akinachan.ecard.iso7816.hexBytes

data class ProfileFileSpec(
    val path: String,
    val kind: FileKind,
    val sfi: Int? = null,
    val fallbackFci: String? = null,
    val skipReadAsEmpty: Boolean = false,
    val maxRecords: Int? = null,
    val cyclic: Boolean = true
)

/**
 * Externalized ISO 7816 DF/EF map loaded from JSON so reading and emulation logic
 * stay decoupled from any specific smart-card layout.
 */
data class CardProfile(
    val id: String,
    val name: String,
    val rootPath: String = "3F00",
    val aids: List<String>,
    val files: List<ProfileFileSpec>
) {
    val primaryAid: String? get() = aids.firstOrNull()

    val emptyBinaryPaths: Set<String>
        get() = files.filter { it.skipReadAsEmpty }.mapTo(linkedSetOf()) { it.path }

    val filePaths: Set<String>
        get() = files.mapTo(linkedSetOf()) { it.path }

    fun createTemplateFiles(): MutableList<CardFile> {
        val result = files.map { spec ->
            CardFile(
                path = spec.path,
                kind = spec.kind,
                sfi = spec.sfi?.takeIf { it in 1..30 },
                maxRecords = spec.maxRecords,
                cyclic = spec.cyclic
            )
        }.toMutableList()
        applyTo(result)
        return result
    }

    /** Applies profile fallback FCIs and skipReadAsEmpty rules to a card's file list. */
    fun applyTo(targetFiles: MutableList<CardFile>) {
        files.forEach { spec ->
            val encodedFci = spec.fallbackFci
            if (spec.kind == FileKind.DIRECTORY && !encodedFci.isNullOrBlank()) {
                val f = targetFiles.find { it.path == spec.path }
                if (f != null) {
                    val fallback = hexBytes(encodedFci)
                    if (f.fci.isEmpty() &&
                        (f.directoryName == null || f.directoryName?.contentEquals(Fci.find(fallback, 0x84)) == true)
                    ) {
                        f.fci = fallback
                    }
                    if (f.directoryName == null) {
                        f.directoryName = Fci.find(f.fci, 0x84)
                    }
                }
            }
            if (spec.kind == FileKind.RECORD) {
                val f = targetFiles.find { it.path == spec.path }
                if (f != null) {
                    f.maxRecords = spec.maxRecords
                    f.cyclic = spec.cyclic
                }
            }
            if (spec.skipReadAsEmpty) {
                val f = targetFiles.find { it.path == spec.path } ?: CardFile(
                    path = spec.path,
                    kind = FileKind.BINARY,
                    sfi = spec.sfi?.takeIf { it in 1..30 }
                ).also { targetFiles += it }
                f.kind = FileKind.BINARY
                f.bytes = byteArrayOf()
                f.records.clear()
                f.maxRecords = null
                f.available = true
                f.readStatus = 0x9000
                f.fci = byteArrayOf()
            }
        }
    }

    companion object {
        /** Parses a CardProfile JSON string using a pure-Kotlin parser (no Android org.json dependency). */
        fun parseJson(json: String): CardProfile {
            val root = SimpleJsonParser(json).parseObject()
            val id = root.requireNonBlankString("id")
            val name = (root["name"] as? String)?.trim().orEmpty().ifEmpty { id }
            val rootPath = ((root["rootPath"] as? String)?.trim().orEmpty().ifEmpty { "3F00" }).uppercase()
            validateHex(rootPath, "rootPath")

            val rawAids = root["aids"] as? List<*>
                ?: throw IllegalArgumentException("Profile missing 'aids' array")
            val aids = rawAids.map { item ->
                val hex = (item as? String)?.replace(" ", "")?.replace(":", "")?.uppercase()
                    ?: throw IllegalArgumentException("AID must be a string")
                validateHex(hex, "aid")
                require(hex.isNotEmpty()) { "AID must not be empty" }
                hex
            }
            require(aids.isNotEmpty()) { "Profile must declare at least one AID" }

            val rawFiles = root["files"] as? List<*>
                ?: throw IllegalArgumentException("Profile missing 'files' array")
            require(rawFiles.isNotEmpty()) { "Profile must declare at least one file" }

            val files = rawFiles.map { entry ->
                @Suppress("UNCHECKED_CAST")
                val obj = entry as? Map<String, Any?>
                    ?: throw IllegalArgumentException("File entry must be an object")
                val path = obj.requireNonBlankString("path").uppercase()
                path.split(':').forEach { segment ->
                    require(segment.length == 4) { "Invalid FID segment '$segment' in path '$path'" }
                    validateHex(segment, "path")
                }
                val kindName = obj.requireNonBlankString("kind").uppercase()
                val kind = runCatching { FileKind.valueOf(kindName) }.getOrElse {
                    throw IllegalArgumentException("Unsupported FileKind '$kindName' for '$path'")
                }
                val sfi = (obj["sfi"] as? Number)?.toInt()?.also {
                    require(it in 1..30) { "SFI out of range (1..30) for '$path': $it" }
                }
                val fallbackFci = (obj["fallbackFci"] as? String)
                    ?.replace(" ", "")
                    ?.replace(":", "")
                    ?.uppercase()
                    ?.takeIf { it.isNotEmpty() }
                    ?.also { validateHex(it, "fallbackFci") }
                val skipReadAsEmpty = (obj["skipReadAsEmpty"] as? Boolean) ?: false
                val maxRecords = obj["maxRecords"]?.let { raw ->
                    val count = when (raw) {
                        is Long -> raw.toInt()
                        is Int -> raw
                        else -> throw IllegalArgumentException("Profile field 'maxRecords' for '$path' must be an integer")
                    }
                    require(kind == FileKind.RECORD) { "Profile field 'maxRecords' is only valid for RECORD files: '$path'" }
                    require(count in 1..255) { "maxRecords out of range (1..255) for '$path': $count" }
                    count
                }
                val cyclic = obj["cyclic"]?.let { raw ->
                    require(raw is Boolean) { "Profile field 'cyclic' for '$path' must be a boolean" }
                    require(kind == FileKind.RECORD) { "Profile field 'cyclic' is only valid for RECORD files: '$path'" }
                    raw
                } ?: true
                ProfileFileSpec(
                    path = path,
                    kind = kind,
                    sfi = sfi,
                    fallbackFci = fallbackFci,
                    skipReadAsEmpty = skipReadAsEmpty,
                    maxRecords = maxRecords,
                    cyclic = cyclic
                )
            }

            return CardProfile(
                id = id,
                name = name,
                rootPath = rootPath,
                aids = aids,
                files = files
            )
        }

        private fun Map<String, Any?>.requireNonBlankString(key: String): String {
            val value = (this[key] as? String)?.trim()
            require(!value.isNullOrEmpty()) { "Profile field '$key' must be a non-empty string" }
            return value
        }

        private fun validateHex(value: String, field: String) {
            require(value.length % 2 == 0 && value.all { it in '0'..'9' || it in 'A'..'F' }) {
                "Profile field '$field' must be valid even-length hex: '$value'"
            }
        }
    }
}

/** Minimal strict RFC 8259 JSON parser for pure-JVM domain model parsing. */
private class SimpleJsonParser(private val input: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?> {
        skipWhitespace()
        val result = parseObjectInternal()
        skipWhitespace()
        require(pos == input.length) { "Unexpected trailing content at index $pos" }
        return result
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        require(pos < input.length) { "Unexpected end of JSON" }
        return when (val c = input[pos]) {
            '{' -> parseObjectInternal()
            '[' -> parseArrayInternal()
            '"' -> parseString()
            't' -> parseLiteral("true", true)
            'f' -> parseLiteral("false", false)
            'n' -> parseLiteral("null", null)
            '-', in '0'..'9' -> parseNumber()
            else -> throw IllegalArgumentException("Unexpected character '$c' at index $pos")
        }
    }

    private fun parseObjectInternal(): Map<String, Any?> {
        expect('{')
        skipWhitespace()
        val map = linkedMapOf<String, Any?>()
        if (peek('}')) {
            pos++
            return map
        }
        while (true) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            map[key] = parseValue()
            skipWhitespace()
            when {
                peek(',') -> pos++
                peek('}') -> {
                    pos++
                    return map
                }
                else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos")
            }
        }
    }

    private fun parseArrayInternal(): List<Any?> {
        expect('[')
        skipWhitespace()
        val list = mutableListOf<Any?>()
        if (peek(']')) {
            pos++
            return list
        }
        while (true) {
            list += parseValue()
            skipWhitespace()
            when {
                peek(',') -> pos++
                peek(']') -> {
                    pos++
                    return list
                }
                else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos")
            }
        }
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (pos < input.length) {
            val c = input[pos++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    require(pos < input.length) { "Unterminated escape sequence" }
                    when (val esc = input[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= input.length) { "Incomplete unicode escape" }
                            val code = input.substring(pos, pos + 4).toInt(16)
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc' at index ${pos - 1}")
                    }
                }
                else -> sb.append(c)
            }
        }
        throw IllegalArgumentException("Unterminated string literal")
    }

    private fun parseNumber(): Number {
        val start = pos
        if (peek('-')) pos++
        while (pos < input.length && input[pos] in '0'..'9') pos++
        var isFloating = false
        if (pos < input.length && input[pos] == '.') {
            isFloating = true
            pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
            isFloating = true
            pos++
            if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
            while (pos < input.length && input[pos] in '0'..'9') pos++
        }
        val token = input.substring(start, pos)
        return if (isFloating) token.toDouble() else token.toLong()
    }

    private fun parseLiteral(expected: String, value: Any?): Any? {
        require(input.startsWith(expected, pos)) { "Invalid token at index $pos, expected '$expected'" }
        pos += expected.length
        return value
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos] in " \t\r\n") pos++
    }

    private fun peek(c: Char): Boolean = pos < input.length && input[pos] == c

    private fun expect(c: Char) {
        require(peek(c)) { "Expected '$c' at index $pos" }
        pos++
    }
}
