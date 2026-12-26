package com.akinachan.ecard.mipaykit.model

import com.akinachan.mipayhce.kit.MiPayHCEKitCardId
import com.akinachan.mipayhce.kit.MiPayHCEKitConstants
import java.math.BigDecimal

object MiPayKitMoneyUtils {
    fun parseYuanToFen(raw: String): Long? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val decimal = BigDecimal(trimmed)
            if (decimal.scale() > 2) return null
            decimal.movePointRight(2).longValueExact()
        } catch (_: NumberFormatException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    fun formatFenToYuan(fen: Long): String =
        BigDecimal.valueOf(fen, 2).toPlainString()
}

object MiPayKitCardKeyResolver {
    const val KEY_MODULE_EVENTS = "__module__"

    fun isOwnExtendedCard(ownPackageName: String, syntheticCardId: String): Boolean {
        if (!MiPayHCEKitCardId.isExtendedCard(syntheticCardId)) return false
        val serviceKey = MiPayHCEKitCardId.extractExtendedServiceKey(syntheticCardId) ?: return false
        return serviceKey.substringBefore('/') == ownPackageName
    }

    fun resolveCardKey(ownPackageName: String, syntheticCardId: String): String {
        if (isOwnExtendedCard(ownPackageName, syntheticCardId)) {
            return MiPayHCEKitCardId.extractExtendedRawCardId(syntheticCardId) ?: syntheticCardId
        }
        return syntheticCardId
    }

    fun shortLabelForExternalCard(syntheticCardId: String): String = when {
        MiPayHCEKitCardId.isStandardCard(syntheticCardId) -> {
            val id = MiPayHCEKitCardId.extractStandardCardId(syntheticCardId).orEmpty()
            "STD:$id"
        }
        MiPayHCEKitCardId.isExtendedCard(syntheticCardId) -> {
            val serviceKey = MiPayHCEKitCardId.extractExtendedServiceKey(syntheticCardId).orEmpty()
            val rawId = MiPayHCEKitCardId.extractExtendedRawCardId(syntheticCardId).orEmpty()
            val pkgShort = serviceKey.substringBefore('/').substringAfterLast('.')
            "$pkgShort:$rawId"
        }
        else -> syntheticCardId
    }
}

object MiPayKitResultFormatter {
    fun format(code: Int): String = when (code) {
        MiPayHCEKitConstants.RESULT_OK -> "RESULT_OK (0)"
        MiPayHCEKitConstants.RESULT_ERR_NOT_CONNECTED -> "RESULT_ERR_NOT_CONNECTED (-1)"
        MiPayHCEKitConstants.RESULT_ERR_INVALID_ARGUMENT -> "RESULT_ERR_INVALID_ARGUMENT (-2)"
        MiPayHCEKitConstants.RESULT_ERR_MISSING_COMPONENT -> "RESULT_ERR_MISSING_COMPONENT (-3)"
        MiPayHCEKitConstants.RESULT_ERR_SCOPE_DENIED -> "RESULT_ERR_SCOPE_DENIED (-4)"
        MiPayHCEKitConstants.RESULT_ERR_UNAUTHORIZED -> "RESULT_ERR_UNAUTHORIZED (-5)"
        MiPayHCEKitConstants.RESULT_ERR_TSM_UNAVAILABLE -> "RESULT_ERR_TSM_UNAVAILABLE (-6)"
        MiPayHCEKitConstants.RESULT_ERR_LAUNCH_FAILED -> "RESULT_ERR_LAUNCH_FAILED (-7)"
        MiPayHCEKitConstants.RESULT_ERR_REMOTE -> "RESULT_ERR_REMOTE (-8)"
        else -> "UNKNOWN ($code)"
    }
}
