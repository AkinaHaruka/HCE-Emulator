package com.akinachan.ecard

import com.akinachan.ecard.data.CardProfileRepository
import com.akinachan.ecard.diagnostics.ApduLogFormatter
import com.akinachan.ecard.hce.HceTapState
import com.akinachan.ecard.iso7816.Apdu
import com.akinachan.ecard.iso7816.CardEmulator
import com.akinachan.ecard.iso7816.CardReader
import com.akinachan.ecard.iso7816.Fci
import com.akinachan.ecard.iso7816.hex
import com.akinachan.ecard.iso7816.hexBytes
import com.akinachan.ecard.iso7816.status
import com.akinachan.ecard.model.CardFile
import com.akinachan.ecard.model.CardProfile
import com.akinachan.ecard.model.CardWallet
import com.akinachan.ecard.model.FileKind
import com.akinachan.ecard.model.HceCard
import com.akinachan.ecard.model.ProfileFileSpec
import com.akinachan.ecard.model.defaultHceCardName
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class ProtocolTest {

    private fun loadDefaultProfile(): CardProfile {
        val candidates = listOf(
            File("src/main/assets/card_profiles/default_profile.json"),
            File("app/src/main/assets/card_profiles/default_profile.json")
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("Could not locate default_profile.json from ${File(".").absolutePath}")
        return CardProfile.parseJson(file.readText(Charsets.UTF_8))
    }

    private fun testProfile(vararg specs: ProfileFileSpec) = CardProfile(
        id = "test",
        name = "Test Profile",
        rootPath = "3F00",
        aids = listOf("53594E4A4F4E4553"),
        files = specs.toList()
    )

    private fun card(): HceCard = HceCard(
        displayName = "HCE卡",
        addedAt = 123,
        files = mutableListOf(
            CardFile("3F00", FileKind.DIRECTORY, fci = hexBytes("6F0484024D46"), directoryName = "MF".toByteArray()),
            CardFile("3F00:0001", FileKind.BINARY, hexBytes("102030"), sfi = 1),
            CardFile("3F00:1001", FileKind.DIRECTORY, directoryName = "APP1".toByteArray()),
            CardFile("3F00:1001:0001", FileKind.BINARY, hexBytes("AABBCCDD"), sfi = 1),
            CardFile("3F00:1001:0004", FileKind.RECORD, records = mutableListOf(hexBytes("0102"), hexBytes("0304")), sfi = 4),
            CardFile("3F00:1001:0003", FileKind.UNKNOWN, readStatus = 0x6982, available = false, sfi = 3)
        )
    )

    private fun sw(emulator: CardEmulator, command: String, expected: String) =
        assertEquals(expected, emulator.execute(hexBytes(command)).hex())

    @Test fun defaultProfileAssetPathMatchesRepositoryLookup() {
        val candidates = CardProfileRepository.assetPaths(CardProfileRepository.DEFAULT_PROFILE_ID)
        assertTrue(
            "No asset found matching repository lookup candidates: $candidates",
            candidates.any { rel ->
                File("src/main/assets/$rel").isFile || File("app/src/main/assets/$rel").isFile
            }
        )
    }

    @Test fun defaultProfileJsonParsesCleanly() {
        val profile = loadDefaultProfile()
        assertEquals("default", profile.id)
        assertEquals("3F00", profile.rootPath)
        assertEquals(listOf("53594E4A4F4E4553"), profile.aids)
        assertEquals(setOf("3F00:1001:0003", "3F00:1001:0022"), profile.emptyBinaryPaths)
        assertEquals(23, profile.files.size)
        val mf = profile.files.first { it.path == "3F00" }
        assertNotNull(mf.fallbackFci)
        assertEquals(2, profile.files.first { it.path == "3F00:1001:0004" }.maxRecords)
        assertNull(profile.files.first { it.path == "3F00:1001:0005" }.maxRecords)
        assertEquals(1, profile.files.first { it.path == "3F00:1001:0006" }.maxRecords)
        assertEquals(2, profile.files.first { it.path == "3F00:1001:0007" }.maxRecords)
        assertNull(profile.files.first { it.path == "3F00:1001:0008" }.maxRecords)
    }

    @Test fun parsesAllApduCasesAndMaximumLe() {
        assertNull(Apdu(hexBytes("00820000")).le)
        assertEquals(256, Apdu(hexBytes("00B0000000")).le)
        assertArrayEquals(hexBytes("1001"), Apdu(hexBytes("00A40000021001")).data)
        assertEquals(256, Apdu(hexBytes("00A4000002100100")).le)
        assertEquals(65536, Apdu(hexBytes("00B00000000000")).le)
        assertArrayEquals(hexBytes("AABB"), Apdu(hexBytes("00D60000000002AABB")).data)
        assertEquals(257, Apdu(hexBytes("00D60000000002AABB0101")).le)
    }

    @Test fun malformedInputsNeverCrashServiceParser() {
        val e = CardEmulator(card())
        listOf("", "00", "00A400", "00A400000210", "00A400000210010000", "00A400000000", "00A4000000000010").forEach {
            sw(e, it, "6700")
        }
        sw(e, "80B0000000", "6E00")
        sw(e, "00FF0000", "6D00")
    }

    @Test fun directoryScopeSfiAndRootReset() {
        val e = CardEmulator(card())
        sw(e, "00B0810000", "1020309000")
        sw(e, "00A40000021001", "9000")
        sw(e, "00B0810102", "BBCC9000")
        sw(e, "00A40000020001", "9000")
        sw(e, "00B0000000", "AABBCCDD9000")
        sw(e, "00A40000023F00", "6F0484024D469000")
        sw(e, "00B0000000", "6A82")
        sw(e, "00A40000020001", "9000")
        sw(e, "00B0000000", "1020309000")
        sw(e, "00B0000301", "6B00")
        sw(e, "00B0A10001", "6A86")
    }

    @Test fun directoryNamesAndResponseChaining() {
        val e = CardEmulator(card())
        sw(e, "00A404000441505031", "9000")
        sw(e, "00B0810000", "AABBCCDD9000")
        sw(e, "00A40400024D4602", "6F046104")
        sw(e, "00C0000000", "84024D469000")
        sw(e, "00A4040003554E4B", "6A82")
    }

    @Test fun updatesAreDurableAndPersistenceFailureRollsBack() {
        var saved: HceCard? = null
        val e = CardEmulator(card()) { saved = it.detached() }
        sw(e, "00D6810102FFFF", "9000")
        assertArrayEquals(hexBytes("10FFFF"), saved!!.files.first { it.path == "3F00:0001" }.bytes)
        sw(e, "00B0000000", "10FFFF9000")
        sw(e, "00D6000202FFFF", "6B00")
        val failure = CardEmulator(card()) { throw java.io.IOException("disk full") }
        sw(failure, "00D6810001FF", "6581")
        sw(failure, "00B0810000", "1020309000")
    }

    @Test fun recordsAndSkipReadAsEmptyFiles() {
        val profile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0003", FileKind.BINARY, sfi = 3, skipReadAsEmpty = true),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4)
        )
        val e = CardEmulator(card(), profile)
        sw(e, "00A40000021001", "9000")
        sw(e, "00B2012401", "6C02")
        sw(e, "00B2022400", "03049000")
        sw(e, "00DC000402AABB", "9000")
        sw(e, "00B2020400", "AABB9000")
        sw(e, "00E2000402CCDD", "9000")
        sw(e, "00B2010400", "CCDD9000")
        sw(e, "00B2020400", "01029000")
        sw(e, "00B2030400", "AABB9000")
        sw(e, "00B2040400", "6A83")
        sw(e, "00B0000000", "6981")
        sw(e, "00A40000020003", "9000")
        sw(e, "00B0000000", "9000")
    }

    @Test fun cyclicAppendAndDynamicReadRespectMaxRecords() {
        val profile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4, maxRecords = 2, cyclic = true),
            ProfileFileSpec("3F00:1001:0006", FileKind.RECORD, sfi = 6, maxRecords = 1, cyclic = true)
        )
        val c = card()
        c.files += CardFile("3F00:1001:0006", FileKind.RECORD, records = mutableListOf(hexBytes("1111")), sfi = 6)
        var saved: HceCard? = null
        val e = CardEmulator(c, profile) { saved = it.detached() }
        sw(e, "00A40000021001", "9000")
        // SFI 4 starts with [0102, 0304], maxRecords = 2
        sw(e, "00E2002402AAAA", "9000")
        sw(e, "00B2000400", "AAAA9000")
        sw(e, "00B2012400", "AAAA9000")
        sw(e, "00B2022400", "01029000")
        sw(e, "00B2032400", "6A83")
        assertEquals(2, saved!!.files.first { it.path == "3F00:1001:0004" }.records.size)

        // SFI addressing with P2 low bits 000 (ISO 7816-4)
        sw(e, "00E2002002BBBB", "9000")
        sw(e, "00B2012400", "BBBB9000")
        sw(e, "00B2022400", "AAAA9000")
        sw(e, "00B2032400", "6A83")

        // CLA=04 strips trailing 4-byte MAC
        sw(e, "04E2002406CCCCDEADBEEF", "9000")
        sw(e, "00B2012400", "CCCC9000")
        sw(e, "00B2022400", "BBBB9000")

        // Length mismatch rejected
        sw(e, "00E2002401FF", "6700")
        // Invalid P1/P2 rejected
        sw(e, "00E2012402DDDD", "6A86")
        sw(e, "00E2002102DDDD", "6A86")

        // SFI 6 with maxRecords = 1 overwrites single slot
        sw(e, "00E20034022222", "9000")
        sw(e, "00B2013400", "22229000")
        sw(e, "00B2023400", "6A83")
        assertEquals(1, saved!!.files.first { it.path == "3F00:1001:0006" }.records.size)

        // Persistence failure rolls back cyclic append
        val failCard = card()
        val failing = CardEmulator(failCard, profile) { throw java.io.IOException("disk full") }
        sw(failing, "00A40000021001", "9000")
        sw(failing, "00E2002402FFFF", "6581")
        sw(failing, "00B2012400", "01029000")
        sw(failing, "00B2022400", "03049000")
    }

    @Test fun readRecordRejectsIndexBeyondMaxRecordsEvenWithExtraStoredRecords() {
        val profile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4, maxRecords = 1)
        )
        val e = CardEmulator(card(), profile)
        sw(e, "00A40000021001", "9000")
        sw(e, "00B2012400", "01029000")
        sw(e, "00B2022400", "6A83")
        sw(e, "00DC022402FFFF", "6A83")
    }

    @Test fun linearRecordModeAppendsAtTailAndRejectsWhenFull() {
        val profile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4, maxRecords = 3, cyclic = false)
        )
        val e = CardEmulator(card(), profile)
        sw(e, "00A40000021001", "9000")
        sw(e, "00E2002402CCDD", "9000")
        sw(e, "00B2000400", "CCDD9000")
        sw(e, "00B2012400", "01029000")
        sw(e, "00B2022400", "03049000")
        sw(e, "00B2032400", "CCDD9000")
        sw(e, "00E2002402EEFF", "6A84")
    }

    @Test fun profileJsonValidationRejectsInvalidRecordConstraints() {
        val invalidProfiles = listOf(
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0004","kind":"RECORD","maxRecords":0}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0004","kind":"RECORD","maxRecords":256}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0004","kind":"RECORD","maxRecords":1.5}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0004","kind":"RECORD","maxRecords":"2"}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0001","kind":"BINARY","maxRecords":2}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00","kind":"DIRECTORY","maxRecords":2}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0004","kind":"RECORD","cyclic":"yes"}]}""",
            """{"id":"t","aids":["0102"],"files":[{"path":"3F00:0001","kind":"BINARY","cyclic":false}]}"""
        )
        invalidProfiles.forEach { json ->
            try {
                CardProfile.parseJson(json)
                fail("Expected IllegalArgumentException for: $json")
            } catch (_: IllegalArgumentException) {
                // expected
            }
        }
    }

    @Test fun readerStopsReadingRecordsAtMaxRecords() {
        val sourceProfile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4, maxRecords = 2)
        )
        val readerProfile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4, maxRecords = 1)
        )
        val e = CardEmulator(card(), sourceProfile)
        var readCalls = 0
        val imported = CardReader(readerProfile) { raw ->
            val a = Apdu(raw)
            if (a.ins == 0xb2) readCalls++
            e.execute(raw)
        }.read()
        val f = imported.files.first { it.path == "3F00:1001:0004" }
        assertEquals(1, readCalls)
        assertEquals(1, f.records.size)
        assertArrayEquals(hexBytes("0102"), f.records[0])
    }

    @Test fun authenticationStubsHaveCorrectChallengeLength() {
        val e = CardEmulator(card())
        sw(e, "008200000100", "9000")
        sw(e, "008800000100", "9000")
        val challenge = e.execute(hexBytes("0084000008"))
        assertEquals(10, challenge.size)
        assertEquals("9000", challenge.takeLast(2).toByteArray().hex())
        sw(e, "0084000000", "6700")
    }

    @Test fun fciFindsNestedNameAndSfiAndRejectsTruncatedTlv() {
        assertArrayEquals("MF".toByteArray(), Fci.find(hexBytes("6F0984024D46A503880101"), 0x84))
        assertArrayEquals(hexBytes("01"), Fci.find(hexBytes("6F0984024D46A503880101"), 0x88))
        assertNull(Fci.find(hexBytes("6F0984024D"), 0x84))
    }

    @Test fun readerReadsProfileWithoutIdentityFileAndSkipsConfiguredFiles() {
        val profile = loadDefaultProfile()
        val source = card()
        source.files += CardFile("3F00:1001:0005", FileKind.RECORD, sfi = 5)
        source.files += CardFile("3F00:0015", FileKind.BINARY, ByteArray(512) { (it % 251).toByte() }, sfi = 21)
        val e = CardEmulator(source, profile)
        val commands = mutableListOf<Int>()
        val imported = CardReader(profile) { raw ->
            commands += Apdu(raw).ins
            e.execute(raw)
        }.read(uid = "FE6B347E")

        assertEquals(defaultHceCardName("FE6B347E"), imported.displayName)
        assertEquals("default", imported.profileId)
        assertEquals("FE6B347E", imported.uid)
        assertArrayEquals(
            source.files.first { it.path == "3F00:0015" }.bytes,
            imported.files.first { it.path == "3F00:0015" }.bytes
        )
        assertEquals(2, imported.files.first { it.path == "3F00:1001:0004" }.records.size)
        assertTrue(imported.files.first { it.path == "3F00:1001:0005" }.available)
        assertTrue(imported.files.first { it.path == "3F00:1001:0003" }.available)
        assertEquals(FileKind.BINARY, imported.files.first { it.path == "3F00:1001:0003" }.kind)
        assertTrue(imported.files.first { it.path == "3F00:1001:0003" }.bytes.isEmpty())
        assertFalse(imported.files.first { it.path == "3F00:1001:0009" }.available)
        assertFalse(commands.any { it in listOf(0xd6, 0xdc, 0xe2, 0x82) })
    }

    @Test(expected = java.io.IOException::class)
    fun readerRejectsBrokenResponses() {
        CardReader(loadDefaultProfile()) { byteArrayOf(0x90.toByte()) }.read()
    }

    @Test fun shorter6cChunksDoNotTruncateFiles() {
        val profile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:0015", FileKind.BINARY, sfi = 21)
        )
        val source = card()
        val original = ByteArray(512) { (it % 251).toByte() }
        source.files += CardFile("3F00:0015", FileKind.BINARY, original, sfi = 21)
        val e = CardEmulator(source, profile)
        val imported = CardReader(profile) { raw ->
            val a = Apdu(raw)
            if (a.ins == 0xb0 && a.le == 256) status(0x6c80) else e.execute(raw)
        }.read()
        assertArrayEquals(original, imported.files.first { it.path == "3F00:0015" }.bytes)
        assertEquals("HCE卡", imported.displayName)
    }

    @Test fun fallbackFciAndExtendedReadAreReplayedExactly() {
        val profile = loadDefaultProfile()
        val files = profile.createTemplateFiles()
        val bytes = hexBytes("53796E6A6F6E6573310220261008AA63383434FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFA391FFFFFFFFFFFF")
        files.first { it.path == "3F00:1001:0001" }.bytes = bytes
        val e = CardEmulator(HceCard("HCE卡", 1, files = files), profile)
        sw(e, "00A40000023F00", "6F15840E315041592E5359532E4444463031A5038801019000")
        sw(e, "00A40000021001", "6F18840853594E4A4F4E4553A50C9F0801029F0C0500000000009000")
        sw(e, "00A40000020001", "9000")
        sw(e, "00B00000000000", bytes.hex() + "9000")
        sw(e, "00A404000E315041592E5359532E4444463031", "6F15840E315041592E5359532E4444463031A5038801019000")
        sw(e, "00A404000853594E4A4F4E4553", "6F18840853594E4A4F4E4553A50C9F0801029F0C0500000000009000")
        sw(e, "00A404000853796E6A6F6E6573", "6A82")
    }

    @Test fun skipReadAsEmptyRuleNormalizesFilesWithoutAffectingFailures() {
        val profile = loadDefaultProfile()
        val c = card()
        c.files += CardFile("3F00:1001:0022", FileKind.UNKNOWN, hexBytes("FFAA"), readStatus = 0x6982, available = false)
        c.files += CardFile("3F00:1001:0009", FileKind.BINARY, readStatus = 0x6982, available = false)
        val e = CardEmulator(c, profile)
        sw(e, "00A40000021001", "9000")
        for (fid in listOf("0003", "0022")) {
            sw(e, "00A4000002$fid", "9000")
            sw(e, "00B0000000", "9000")
            sw(e, "00B00000000000", "9000")
            sw(e, "00B0000101", "6B00")
        }
        sw(e, "00A40000020009", "9000")
        sw(e, "00B0000000", "6982")
    }

    @Test fun readerNeverSelectsSkippedFiles() {
        val profile = loadDefaultProfile()
        val e = CardEmulator(card(), profile)
        val imported = CardReader(profile) { raw ->
            val a = Apdu(raw)
            if (a.ins == 0xa4 && a.data.hex() in listOf("0003", "0022")) {
                fail("Configured skipReadAsEmpty EF must not be selected")
            }
            e.execute(raw)
        }.read()
        profile.emptyBinaryPaths.forEach { path ->
            val f = imported.files.first { it.path == path }
            assertTrue(f.available)
            assertTrue(f.bytes.isEmpty())
            assertEquals(0x9000, f.readStatus)
        }
    }

    @Test fun apduLogFormatterRecordsFullInteractionAndEvents() {
        val command = hexBytes("00A404000853594E4A4F4E4553")
        val reply = hexBytes("6F18840853594E4A4F4E45539000")
        val line = ApduLogFormatter.formatExchange(1_700_000_000_000L, 3, 7, command, reply, 12)
        assertTrue(line.contains("Session #3 · #7 · 12ms · SW=9000"))
        assertTrue(line.contains("CMD (13B): 00A404000853594E4A4F4E4553"))
        assertTrue(line.contains("RSP (14B): 6F18840853594E4A4F4E45539000"))

        val invalid = ApduLogFormatter.formatExchange(1_700_000_000_000L, 3, 8, byteArrayOf(), byteArrayOf(0x90.toByte()), 0, "空命令")
        assertTrue(invalid.contains("SW=INVALID"))
        assertTrue(invalid.contains("空命令"))
        assertTrue(invalid.contains("CMD (0B): <EMPTY>"))

        val failure = ApduLogFormatter.formatFailure(1_700_000_000_000L, 3, 9, byteArrayOf(), 5, "会话结束")
        assertTrue(failure.contains("Session #3 · #9 · 5ms · ERR: 会话结束"))
        assertTrue(failure.contains("CMD (0B): <EMPTY>"))

        assertTrue(ApduLogFormatter.formatDeactivated(1_700_000_000_000L, 3, 0).contains("DEACTIVATED (LINK_LOSS)"))
        assertTrue(ApduLogFormatter.formatDeactivated(1_700_000_000_000L, 3, 1).contains("DEACTIVATED (DESELECTED)"))
        assertTrue(ApduLogFormatter.formatDeactivated(1_700_000_000_000L, 3, 9).contains("DEACTIVATED (CODE_9)"))
    }

    @Test fun replaysCapturedPcapngReaderSequenceExactly() {
        val profile = loadDefaultProfile()
        val files = profile.createTemplateFiles()
        files.first { it.path == "3F00:1001:0002" }.bytes =
            hexBytes("27873203000000000020310930007BD79A0000303302DEFFFFFFFFFFFF08FF00")
        files.first { it.path == "3F00:1001:0004" }.records +=
            hexBytes("F41F00006A8E00E1007DD00712022003FF76")
        files.first { it.path == "3F00:1001:0007" }.records +=
            hexBytes("26100802013300FFFFFFFFFFFFFFFFFFFFFF")
        val e = CardEmulator(HceCard("HCE卡", 1, files = files), profile)
        repeat(3) {
            sw(e, "00A404000853594E4A4F4E4553", "6F18840853594E4A4F4E4553A50C9F0801029F0C0500000000009000")
            sw(e, "00B0820020", "27873203000000000020310930007BD79A0000303302DEFFFFFFFFFFFF08FF009000")
            sw(e, "00B2012412", "F41F00006A8E00E1007DD00712022003FF769000")
            sw(e, "00B2013C12", "26100802013300FFFFFFFFFFFFFFFFFFFFFF9000")
        }
    }

    @Test fun readerPreservesReadRecordsWhenLaterRecordFails() {
        val profile = testProfile(
            ProfileFileSpec("3F00", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001", FileKind.DIRECTORY),
            ProfileFileSpec("3F00:1001:0004", FileKind.RECORD, sfi = 4)
        )
        val e = CardEmulator(card(), profile)
        var inRecord0004 = false
        val imported = CardReader(profile) { raw ->
            val a = Apdu(raw)
            if (a.ins == 0xa4) inRecord0004 = a.data.hex() == "0004"
            if (inRecord0004 && a.ins == 0xb2 && a.p1 == 2) status(0x6982) else e.execute(raw)
        }.read()
        val f = imported.files.first { it.path == "3F00:1001:0004" }
        assertTrue(f.available)
        assertEquals(0x9000, f.readStatus)
        assertEquals(1, f.records.size)
        assertArrayEquals(hexBytes("0102"), f.records[0])
    }

    @Test fun walletSelectsActiveCardAndDetachesWithoutArtwork() {
        val c1 = card().copy(id = "card-1", artwork = byteArrayOf(1, 2, 3))
        val c2 = card().copy(id = "card-2", displayName = "HCE卡 2", artwork = byteArrayOf(4, 5, 6))
        val wallet = CardWallet(listOf(c1, c2), selectedId = "card-2")
        assertEquals("card-2", wallet.activeCard?.id)
        val fallback = CardWallet(listOf(c1, c2), selectedId = "missing")
        assertEquals("card-1", fallback.activeCard?.id)
        assertNull(CardWallet().activeCard)
        val stripped = c2.detachedWithoutArtwork()
        assertEquals("card-2", stripped.id)
        assertNull(stripped.artwork)
        assertNotNull(c2.artwork)
    }

    @Test fun walletReplaceCardPreservesMetadataAndUpdatesDataDetached() {
        val originalFiles = mutableListOf(CardFile("3F00:0001", FileKind.BINARY, hexBytes("1122"), sfi = 1))
        val c1 = card().copy(id = "card-1", displayName = "卡1", addedAt = 100L, artwork = byteArrayOf(1, 2), uid = "AAAA", ats = "0000000011", profileId = "p1", files = originalFiles)
        val c2 = card().copy(id = "card-2", displayName = "卡2", addedAt = 200L)
        val wallet = CardWallet(listOf(c1, c2), selectedId = "card-2")

        val replacementFiles = mutableListOf(CardFile("3F00:0001", FileKind.BINARY, hexBytes("AABB"), sfi = 1))
        val replacement = HceCard(
            displayName = "新卡名",
            addedAt = 999L,
            artwork = byteArrayOf(9, 9),
            files = replacementFiles,
            id = "new-id",
            uid = "BBBB",
            ats = "0000000022",
            profileId = "p2"
        )

        val updatedWallet = wallet.replaceCard("card-1", replacement)
        assertEquals("card-2", updatedWallet.selectedId)
        assertEquals(listOf("card-1", "card-2"), updatedWallet.cards.map { it.id })
        val replaced = updatedWallet.cards[0]
        assertEquals("card-1", replaced.id)
        assertEquals(100L, replaced.addedAt)
        assertArrayEquals(byteArrayOf(1, 2), replaced.artwork)
        assertEquals("新卡名", replaced.displayName)
        assertEquals("BBBB", replaced.uid)
        assertEquals("0000000022", replaced.ats)
        assertEquals("p2", replaced.profileId)
        assertArrayEquals(hexBytes("AABB"), replaced.files.first().bytes)

        // Mutating replacement source must not affect wallet copy
        replacementFiles.first().bytes[0] = 0x00
        replacement.artwork!![0] = 0x00
        assertArrayEquals(hexBytes("AABB"), replaced.files.first().bytes)
        assertArrayEquals(byteArrayOf(1, 2), replaced.artwork)

        // Blank displayName falls back to existing name
        val blankNameWallet = updatedWallet.replaceCard("card-1", replacement.copy(displayName = "   "))
        assertEquals("新卡名", blankNameWallet.cards[0].displayName)

        // Missing cardId throws IllegalStateException
        try {
            wallet.replaceCard("missing", replacement)
            fail("Expected IllegalStateException for missing cardId")
        } catch (_: IllegalStateException) {
            // expected
        }
    }

    @Test fun hceTapStateTriggersOncePerSessionUntilDeactivated() {
        HceTapState.resetForTest()
        assertEquals(0L, HceTapState.tapEvents.value.sequence)
        assertTrue(HceTapState.onApduReceived(nowMs = 1_000L))
        assertEquals(1L, HceTapState.tapEvents.value.sequence)
        assertEquals(1_000L, HceTapState.tapEvents.value.triggeredAtMs)
        assertFalse(HceTapState.onApduReceived(nowMs = 20_000L))
        assertEquals(1L, HceTapState.tapEvents.value.sequence)
        HceTapState.onDeactivated()
        assertFalse(HceTapState.onApduReceived(nowMs = 5_999L))
        assertEquals(1L, HceTapState.tapEvents.value.sequence)
        assertTrue(HceTapState.onApduReceived(nowMs = 6_000L))
        assertEquals(2L, HceTapState.tapEvents.value.sequence)
        assertEquals(6_000L, HceTapState.tapEvents.value.triggeredAtMs)
        HceTapState.triggerDebugTap(nowMs = 7_000L)
        assertEquals(3L, HceTapState.tapEvents.value.sequence)
        assertEquals(7_000L, HceTapState.tapEvents.value.triggeredAtMs)
        HceTapState.resetForTest()
    }

    @Test fun defaultHceCardNameUsesUidSuffixWhenAvailable() {
        assertEquals("HCE卡", defaultHceCardName(""))
        assertEquals("HCE卡", defaultHceCardName("AB"))
        assertEquals("HCE卡 347E", defaultHceCardName("fe:6b:34:7e"))
    }

    @Test fun readerPreservesCustomAtsAcrossDetachedCopies() {
        val profile = loadDefaultProfile()
        val e = CardEmulator(card(), profile)
        val atsHex = "000000002090000000000004A1B2C3"
        val imported = CardReader(profile) { raw -> e.execute(raw) }.read(uid = "FE6B347E", ats = atsHex)
        assertEquals(atsHex, imported.ats)
        assertEquals(atsHex, imported.detached().ats)
        assertEquals(atsHex, imported.detachedWithoutArtwork().ats)
    }
}
