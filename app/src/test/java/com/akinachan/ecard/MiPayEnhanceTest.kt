package com.akinachan.ecard

import com.akinachan.ecard.hce.HceCardService
import com.akinachan.ecard.hce.HceCardUnlockRequiredService
import com.akinachan.ecard.hce.HceTapState
import com.akinachan.ecard.mipay.MiPayHceEnhanceProvider
import com.akinachan.ecard.model.CardSummary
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
