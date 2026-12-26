package com.akinachan.ecard.mipaykit.service

import com.akinachan.ecard.mipaykit.runtime.MiPayHceKitDebugRuntime
import com.akinachan.mipayhce.kit.MiPayHCEKitService

/**
 * MiPayHCEKit v1 module service for eCard.
 * Declared with dynamic scope recommending self (`${applicationId}`).
 */
class MiPayHceKitDebugService : MiPayHCEKitService() {

    override fun onModuleLoaded() {
        MiPayHceKitDebugRuntime.onConnected(this, kitHost, hostApiVersion)
    }

    override fun onModuleUnloaded() {
        MiPayHceKitDebugRuntime.onDisconnected(this)
    }

    override fun onCardSelected(cardId: String) {
        MiPayHceKitDebugRuntime.onCardSelected(this, cardId)
    }

    override fun onCardDeselected(cardId: String) {
        MiPayHceKitDebugRuntime.onCardDeselected(this, cardId)
    }

    override fun onCardActived(cardId: String) {
        MiPayHceKitDebugRuntime.onCardActived(this, cardId)
    }

    override fun onCardDeactived(cardId: String) {
        MiPayHceKitDebugRuntime.onCardDeactived(this, cardId)
    }

    override fun onPhoneReceivedApdu(cardId: String, apdu: ByteArray) {
        MiPayHceKitDebugRuntime.onPhoneReceivedApdu(this, cardId, apdu)
    }

    override fun onPhoneSentApdu(cardId: String, apdu: ByteArray) {
        MiPayHceKitDebugRuntime.onPhoneSentApdu(this, cardId, apdu)
    }

    override fun onChargeButtonPressed(cardId: String) {
        MiPayHceKitDebugRuntime.onChargeButtonPressed(this, cardId)
    }
}
