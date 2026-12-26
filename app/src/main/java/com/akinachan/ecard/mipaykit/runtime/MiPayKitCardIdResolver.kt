package com.akinachan.ecard.mipaykit.runtime

import android.content.Context
import com.akinachan.ecard.hce.HceCardService
import com.akinachan.ecard.hce.HceCardUnlockRequiredService
import com.akinachan.ecard.hce.HceConfiguration
import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitTxResultRule
import com.akinachan.mipayhce.kit.MiPayHCEKitCardId
import com.akinachan.mipayhce.kit.MiPayHCEKitConstants
import com.akinachan.mipayhce.kit.MiPayHCEKitHost

/** Resolves synthetic MiPayHCEKit card IDs and invokes host APIs with candidate fallback. */
internal object MiPayKitCardIdResolver {

    fun resolveCandidateSyntheticIds(
        context: Context,
        cardKey: String,
        observedCardId: String?
    ): List<String> {
        if (MiPayHCEKitCardId.isStandardCard(cardKey) || MiPayHCEKitCardId.isExtendedCard(cardKey)) {
            return listOf(cardKey)
        }
        val app = context.applicationContext
        val pkg = app.packageName
        val activeClass = runCatching { HceConfiguration.activeComponent(app).className }.getOrNull()
        val candidates = LinkedHashSet<String>()
        if (!observedCardId.isNullOrBlank()) candidates.add(observedCardId)
        if (!activeClass.isNullOrBlank()) {
            candidates.add(MiPayHCEKitCardId.buildExtendedCardId("$pkg/$activeClass", cardKey))
        }
        candidates.add(MiPayHCEKitCardId.buildExtendedCardId("$pkg/${HceCardService::class.java.name}", cardKey))
        candidates.add(MiPayHCEKitCardId.buildExtendedCardId("$pkg/${HceCardUnlockRequiredService::class.java.name}", cardKey))
        return candidates.toList()
    }

    fun resolvePrimarySyntheticId(
        context: Context,
        cardKey: String,
        observedCardId: String?
    ): String {
        if (MiPayHCEKitCardId.isStandardCard(cardKey) || MiPayHCEKitCardId.isExtendedCard(cardKey)) {
            return cardKey
        }
        if (!observedCardId.isNullOrBlank()) return observedCardId
        val activeClass = runCatching { HceConfiguration.activeComponent(context).className }.getOrNull()
        return if (!activeClass.isNullOrBlank()) {
            MiPayHCEKitCardId.buildExtendedCardId("${context.packageName}/$activeClass", cardKey)
        } else {
            cardKey
        }
    }

    fun applyBalanceWithCandidates(
        context: Context,
        host: MiPayHCEKitHost,
        cardKey: String,
        observedCardId: String?,
        config: MiPayKitCardConfig
    ): Int {
        val candidates = resolveCandidateSyntheticIds(context, cardKey, observedCardId)
        var lastCode = MiPayHCEKitConstants.RESULT_ERR_INVALID_ARGUMENT
        for (candidate in candidates) {
            val code = if (config.showBalance) {
                host.updateCardBalance(candidate, config.balanceFen, config.showRechargeButton)
            } else {
                host.clearCardBalance(candidate)
            }
            lastCode = code
            if (code != MiPayHCEKitConstants.RESULT_ERR_SCOPE_DENIED) break
        }
        return lastCode
    }

    fun showTxResultWithCandidates(
        context: Context,
        host: MiPayHCEKitHost,
        cardKey: String,
        observedCardId: String?,
        rule: MiPayKitTxResultRule
    ): Pair<String, Int> {
        val candidates = resolveCandidateSyntheticIds(context, cardKey, observedCardId)
        val msg = rule.message.trim().ifBlank { null }
        var lastCode = MiPayHCEKitConstants.RESULT_ERR_INVALID_ARGUMENT
        var usedCardId = candidates.firstOrNull().orEmpty()
        for (candidate in candidates) {
            usedCardId = candidate
            val code = host.showTransactionResult(candidate, rule.success, rule.amountFen, msg)
            lastCode = code
            if (code != MiPayHCEKitConstants.RESULT_ERR_SCOPE_DENIED) break
        }
        return usedCardId to lastCode
    }
}
