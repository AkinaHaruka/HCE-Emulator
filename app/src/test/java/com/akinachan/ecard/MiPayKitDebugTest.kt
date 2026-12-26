package com.akinachan.ecard

import com.akinachan.ecard.hce.HceCardService
import com.akinachan.ecard.hce.HceCardUnlockRequiredService
import com.akinachan.ecard.mipaykit.model.MiPayKitCardKeyResolver
import com.akinachan.ecard.mipaykit.model.MiPayKitEventType
import com.akinachan.ecard.mipaykit.model.MiPayKitMoneyUtils
import com.akinachan.ecard.mipaykit.model.MiPayKitResultFormatter
import com.akinachan.mipayhce.kit.MiPayHCEKitCardId
import com.akinachan.mipayhce.kit.MiPayHCEKitConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MiPayKitDebugTest {

    @Test fun parseAndFormatYuanHandlesEdgeCases() {
        assertEquals(0L, MiPayKitMoneyUtils.parseYuanToFen("0"))
        assertEquals(0L, MiPayKitMoneyUtils.parseYuanToFen("0.00"))
        assertEquals(1250L, MiPayKitMoneyUtils.parseYuanToFen("12.50"))
        assertEquals(1250L, MiPayKitMoneyUtils.parseYuanToFen(" 12.5 "))
        assertEquals(-500L, MiPayKitMoneyUtils.parseYuanToFen("-5"))
        assertEquals(-525L, MiPayKitMoneyUtils.parseYuanToFen("-5.25"))
        assertEquals(99999999L, MiPayKitMoneyUtils.parseYuanToFen("999999.99"))

        assertNull(MiPayKitMoneyUtils.parseYuanToFen(""))
        assertNull(MiPayKitMoneyUtils.parseYuanToFen("   "))
        assertNull(MiPayKitMoneyUtils.parseYuanToFen("1.234"))
        assertNull(MiPayKitMoneyUtils.parseYuanToFen("1.200"))
        assertNull(MiPayKitMoneyUtils.parseYuanToFen("abc"))
        assertNull(MiPayKitMoneyUtils.parseYuanToFen("99999999999999999999"))

        assertEquals("0.00", MiPayKitMoneyUtils.formatFenToYuan(0L))
        assertEquals("12.50", MiPayKitMoneyUtils.formatFenToYuan(1250L))
        assertEquals("-5.25", MiPayKitMoneyUtils.formatFenToYuan(-525L))
        assertEquals("999999.99", MiPayKitMoneyUtils.formatFenToYuan(99999999L))
    }

    @Test fun cardKeyResolverDistinguishesOwnExtendedExternalAndStandardCards() {
        val ownPkg = "com.akinachan.ecard"
        val ownMain = MiPayHCEKitCardId.buildExtendedCardId("$ownPkg/${HceCardService::class.java.name}", "card-1")
        val ownUnlock = MiPayHCEKitCardId.buildExtendedCardId("$ownPkg/${HceCardUnlockRequiredService::class.java.name}", "card-2")
        val thirdParty = MiPayHCEKitCardId.buildExtendedCardId("com.other.app/com.other.app.HceSvc", "card-9")
        val standard = MiPayHCEKitCardId.buildStandardCardId("std-42")

        assertTrue(MiPayKitCardKeyResolver.isOwnExtendedCard(ownPkg, ownMain))
        assertEquals("card-1", MiPayKitCardKeyResolver.resolveCardKey(ownPkg, ownMain))

        assertTrue(MiPayKitCardKeyResolver.isOwnExtendedCard(ownPkg, ownUnlock))
        assertEquals("card-2", MiPayKitCardKeyResolver.resolveCardKey(ownPkg, ownUnlock))

        assertFalse(MiPayKitCardKeyResolver.isOwnExtendedCard(ownPkg, thirdParty))
        assertEquals(thirdParty, MiPayKitCardKeyResolver.resolveCardKey(ownPkg, thirdParty))
        assertEquals("app:card-9", MiPayKitCardKeyResolver.shortLabelForExternalCard(thirdParty))

        assertFalse(MiPayKitCardKeyResolver.isOwnExtendedCard(ownPkg, standard))
        assertEquals(standard, MiPayKitCardKeyResolver.resolveCardKey(ownPkg, standard))
        assertEquals("STD:std-42", MiPayKitCardKeyResolver.shortLabelForExternalCard(standard))
    }

    @Test fun resultFormatterMapsAllKnownConstants() {
        assertEquals("RESULT_OK (0)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_OK))
        assertEquals("RESULT_ERR_NOT_CONNECTED (-1)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_NOT_CONNECTED))
        assertEquals("RESULT_ERR_INVALID_ARGUMENT (-2)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_INVALID_ARGUMENT))
        assertEquals("RESULT_ERR_MISSING_COMPONENT (-3)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_MISSING_COMPONENT))
        assertEquals("RESULT_ERR_SCOPE_DENIED (-4)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_SCOPE_DENIED))
        assertEquals("RESULT_ERR_UNAUTHORIZED (-5)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_UNAUTHORIZED))
        assertEquals("RESULT_ERR_TSM_UNAVAILABLE (-6)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_TSM_UNAVAILABLE))
        assertEquals("RESULT_ERR_LAUNCH_FAILED (-7)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_LAUNCH_FAILED))
        assertEquals("RESULT_ERR_REMOTE (-8)", MiPayKitResultFormatter.format(MiPayHCEKitConstants.RESULT_ERR_REMOTE))
        assertEquals("UNKNOWN (-99)", MiPayKitResultFormatter.format(-99))
    }

    @Test fun eventTypeFromNameMatchesAllLabelsAndRejectsUnknown() {
        MiPayKitEventType.entries.forEach { type ->
            assertEquals(type, MiPayKitEventType.fromName(type.name))
        }
        assertNull(MiPayKitEventType.fromName("UNKNOWN_TYPE"))
        assertNull(MiPayKitEventType.fromName(null))
        assertEquals("onCardActived", MiPayKitEventType.CARD_ACTIVED.label)
        assertEquals("onCardDeactived", MiPayKitEventType.CARD_DEACTIVED.label)
    }
}
