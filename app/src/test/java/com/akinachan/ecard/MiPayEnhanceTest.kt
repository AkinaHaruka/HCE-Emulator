package com.akinachan.ecard

import com.akinachan.ecard.hce.HceCardService
import com.akinachan.ecard.hce.HceCardUnlockRequiredService
import com.akinachan.ecard.hce.HceTapState
import com.akinachan.ecard.mipay.MiPayHceEnhanceProvider
import com.akinachan.ecard.model.CardSummary
import com.akinachan.ecard.model.historicalBytesToAtsHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MiPayEnhanceTest {

    @Test fun enhanceSelectionRespectsStaleDeselectAndNullDeselect() {
        HceTapState.resetForTest()
        assertNull(HceTapState.currentEnhanceCardId())

        HceTapState.selectEnhanceCard("card-a")
        assertEquals("card-a", HceTapState.currentEnhanceCardId())

        HceTapState.deselectEnhanceCard("card-old")
        assertEquals("card-a", HceTapState.currentEnhanceCardId())

        HceTapState.deselectEnhanceCard("card-a")
        assertNull(HceTapState.currentEnhanceCardId())

        HceTapState.selectEnhanceCard("card-b")
        HceTapState.selectEnhanceCard("   ")
        assertNull(HceTapState.currentEnhanceCardId())

        HceTapState.selectEnhanceCard("card-c")
        HceTapState.deselectEnhanceCard(null)
        assertNull(HceTapState.currentEnhanceCardId())

        HceTapState.resetForTest()
    }

    @Test fun effectiveEmulationCardIdPrioritizesByForegroundState() {
        HceTapState.resetForTest()
        HceTapState.overrideCardId = "ui-card"
        HceTapState.selectEnhanceCard("mipay-card")

        HceTapState.isMainForeground = true
        assertEquals("ui-card", HceTapState.effectiveEmulationCardId())

        HceTapState.isMainForeground = false
        assertEquals("mipay-card", HceTapState.effectiveEmulationCardId())

        HceTapState.overrideCardId = null
        HceTapState.isMainForeground = true
        assertEquals("mipay-card", HceTapState.effectiveEmulationCardId())

        HceTapState.deselectEnhanceCard("mipay-card")
        HceTapState.overrideCardId = "ui-card"
        HceTapState.isMainForeground = false
        assertEquals("ui-card", HceTapState.effectiveEmulationCardId())

        HceTapState.resetForTest()
    }

    @Test fun formatCardNameReturnsTrimmedDisplayNameOrIdFallback() {
        val summary = CardSummary(
            id = "id-1",
            displayName = "  我的HCE卡  ",
            uid = "FE6B347E",
            hasArtwork = false,
            artworkHash = 0,
            colorIndex = 0
        )

        assertEquals("我的HCE卡", MiPayHceEnhanceProvider.formatCardName(summary))

        val blankName = summary.copy(displayName = "   ")
        assertEquals("id-1", MiPayHceEnhanceProvider.formatCardName(blankName))
    }

    @Test fun protocolVersionAndAtsKeyMatchV2Spec() {
        assertEquals(2, MiPayHceEnhanceProvider.PROTOCOL_VERSION)
        assertEquals("card_ats", MiPayHceEnhanceProvider.KEY_CARD_ATS)
    }

    @Test fun historicalBytesToAtsHexAppliesFixedFourByteZeroHeader() {
        assertEquals("", historicalBytesToAtsHex(null))
        assertEquals("", historicalBytesToAtsHex(byteArrayOf()))
        assertEquals("", historicalBytesToAtsHex(ByteArray(16) { 1 }))
        assertEquals("", historicalBytesToAtsHex(ByteArray(4) { 0 }))
        assertEquals(
            "000000002090000000000004A1B2C3",
            historicalBytesToAtsHex(
                byteArrayOf(0x20, 0x90.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00, 0x04, 0xA1.toByte(), 0xB2.toByte(), 0xC3.toByte())
            )
        )
        assertEquals("0000000001", historicalBytesToAtsHex(byteArrayOf(0x01)))
        assertEquals(
            "00000000" + "AA".repeat(15),
            historicalBytesToAtsHex(ByteArray(15) { 0xAA.toByte() })
        )
    }

    @Test fun normalizeAtsEnforcesMiPayHceV2Constraints() {
        // Mode 1: empty / malformed -> null (default ATS)
        assertNull(MiPayHceEnhanceProvider.normalizeAts(""))
        assertNull(MiPayHceEnhanceProvider.normalizeAts("   "))
        assertNull(MiPayHceEnhanceProvider.normalizeAts("78 80 9")) // odd length
        assertNull(MiPayHceEnhanceProvider.normalizeAts("78 ZZ")) // non-hex
        assertNull(MiPayHceEnhanceProvider.normalizeAts("70" + "11".repeat(19))) // > 19 bytes

        // Mode 2: historical-bytes-only MUST start with exact 4 zero bytes + 1..15 non-all-zero bytes
        assertEquals(
            "000000002090000000000004A1B2C3",
            MiPayHceEnhanceProvider.normalizeAts("00 00:00-00 20 90 00 00 00 00 00 04 a1 b2 c3")
        )
        assertEquals("0000000001", MiPayHceEnhanceProvider.normalizeAts("0000000001"))
        assertEquals("00000000" + "0F".repeat(15), MiPayHceEnhanceProvider.normalizeAts("00000000" + "0f".repeat(15)))

        assertNull(MiPayHceEnhanceProvider.normalizeAts("00000000")) // bare 4-byte zero header
        assertNull(MiPayHceEnhanceProvider.normalizeAts("000000000000")) // all-zero historical bytes
        assertNull(MiPayHceEnhanceProvider.normalizeAts("0001")) // 1-byte zero prefix rejected
        assertNull(MiPayHceEnhanceProvider.normalizeAts("000001")) // 2-byte zero prefix rejected
        assertNull(MiPayHceEnhanceProvider.normalizeAts("00000001")) // 3-byte zero prefix rejected
        assertNull(MiPayHceEnhanceProvider.normalizeAts("00000000" + "01".repeat(16))) // 16 historical bytes

        // Mode 3: full ATS starting at T0 (excluding TL)
        assertEquals(
            "788090022090000000000004A1B2C3",
            MiPayHceEnhanceProvider.normalizeAts("78 80 90 02 20 90 00 00 00 00 00 04 A1 B2 C3")
        )
        assertEquals("01", MiPayHceEnhanceProvider.normalizeAts("01")) // 1-byte T0 with 0 interface & 0 hist
        assertEquals("70112233", MiPayHceEnhanceProvider.normalizeAts("70 11 22 33")) // TA1+TB1+TC1, 0 hist
        assertNull(MiPayHceEnhanceProvider.normalizeAts("80")) // T0 bit7 must be 0
        assertNull(MiPayHceEnhanceProvider.normalizeAts("701122")) // truncated interface bytes
        assertNull(MiPayHceEnhanceProvider.normalizeAts("01" + "AA".repeat(16))) // > 15 historical bytes
        assertEquals("70112233" + "AA".repeat(15), MiPayHceEnhanceProvider.normalizeAts("70112233" + "aa".repeat(15)))
    }

    @Test fun normalizeUidAcceptsValidLengthsWithSeparatorsAndRejectsInvalid() {
        assertEquals("04A1B2C3", MiPayHceEnhanceProvider.normalizeUid("04 a1:b2-c3"))
        assertEquals("04A1B2C3D4E5F6", MiPayHceEnhanceProvider.normalizeUid("04A1B2C3D4E5F6"))
        assertEquals("00112233445566778899", MiPayHceEnhanceProvider.normalizeUid("00:11:22:33:44:55:66:77:88:99"))

        assertNull(MiPayHceEnhanceProvider.normalizeUid(""))
        assertNull(MiPayHceEnhanceProvider.normalizeUid("   "))
        assertNull(MiPayHceEnhanceProvider.normalizeUid("04A1B2"))
        assertNull(MiPayHceEnhanceProvider.normalizeUid("04A1B2C3D4"))
        assertNull(MiPayHceEnhanceProvider.normalizeUid("04A1B2ZZ"))
    }

    @Test fun resolveAuthRequirementRespectsServiceAndLockedTapPolicy() {
        val unlockedSvc = HceCardService::class.java.name
        val lockedSvc = HceCardUnlockRequiredService::class.java.name

        assertEquals(MiPayHceEnhanceProvider.AUTH_NONE, MiPayHceEnhanceProvider.resolveAuthRequirement(unlockedSvc, true))
        assertEquals(MiPayHceEnhanceProvider.AUTH_BIOMETRIC, MiPayHceEnhanceProvider.resolveAuthRequirement(unlockedSvc, false))
        assertEquals(MiPayHceEnhanceProvider.AUTH_BIOMETRIC, MiPayHceEnhanceProvider.resolveAuthRequirement(lockedSvc, true))
        assertEquals(MiPayHceEnhanceProvider.AUTH_BIOMETRIC, MiPayHceEnhanceProvider.resolveAuthRequirement(lockedSvc, false))
        assertEquals(MiPayHceEnhanceProvider.AUTH_NONE, MiPayHceEnhanceProvider.resolveAuthRequirement(null, true))
    }

    @Test fun accentColorCyclesThroughPalette() {
        val c0 = MiPayHceEnhanceProvider.accentColorFor(0)
        val c1 = MiPayHceEnhanceProvider.accentColorFor(1)
        val c4 = MiPayHceEnhanceProvider.accentColorFor(4)
        assertEquals(c0, c4)
        assertEquals(0xFF2C3E50.toInt(), c1)
        assertEquals(MiPayHceEnhanceProvider.accentColorFor(3), MiPayHceEnhanceProvider.accentColorFor(-1))
    }

    @Test fun coverUriAndPathExtractionValidateSegments() {
        val uri = MiPayHceEnhanceProvider.buildCoverUriString("com.akinachan.ecard.mipayhce.enhance", "card-123", -1)
        assertEquals("content://com.akinachan.ecard.mipayhce.enhance/covers/card-123?v=ffffffff", uri)

        assertEquals("card-123", MiPayHceEnhanceProvider.extractCoverCardId(listOf("covers", "card-123")))
        assertNull(MiPayHceEnhanceProvider.extractCoverCardId(null))
        assertNull(MiPayHceEnhanceProvider.extractCoverCardId(emptyList()))
        assertNull(MiPayHceEnhanceProvider.extractCoverCardId(listOf("covers")))
        assertNull(MiPayHceEnhanceProvider.extractCoverCardId(listOf("covers", "")))
        assertNull(MiPayHceEnhanceProvider.extractCoverCardId(listOf("other", "card-123")))
        assertNull(MiPayHceEnhanceProvider.extractCoverCardId(listOf("covers", "sub", "card-123")))
    }
}
