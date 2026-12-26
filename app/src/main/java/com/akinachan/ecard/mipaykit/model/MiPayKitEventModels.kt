package com.akinachan.ecard.mipaykit.model

import org.json.JSONObject

enum class MiPayKitEventType(val label: String) {
    MODULE_LOADED("onModuleLoaded"),
    MODULE_UNLOADED("onModuleUnloaded"),
    CARD_SELECTED("onCardSelected"),
    CARD_DESELECTED("onCardDeselected"),
    CARD_ACTIVED("onCardActived"),
    CARD_DEACTIVED("onCardDeactived"),
    PHONE_RECEIVED_APDU("onPhoneReceivedApdu"),
    PHONE_SENT_APDU("onPhoneSentApdu"),
    CHARGE_BUTTON_PRESSED("onChargeButtonPressed"),
    HOST_ACTION("hostAction");

    companion object {
        fun fromName(name: String?): MiPayKitEventType? =
            entries.firstOrNull { it.name == name }
    }
}

data class MiPayKitEventRecord(
    val id: Long,
    val timestampMs: Long,
    val cardKey: String,
    val rawCardId: String,
    val eventType: MiPayKitEventType,
    val detail: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("ts", timestampMs)
        put("cardKey", cardKey)
        put("rawCardId", rawCardId)
        put("type", eventType.name)
        put("detail", detail)
    }

    companion object {
        fun fromJson(obj: JSONObject): MiPayKitEventRecord? {
            val type = MiPayKitEventType.fromName(obj.optString("type", "")) ?: return null
            return MiPayKitEventRecord(
                id = obj.optLong("id", 0L),
                timestampMs = obj.optLong("ts", 0L),
                cardKey = obj.optString("cardKey", MiPayKitCardKeyResolver.KEY_MODULE_EVENTS),
                rawCardId = obj.optString("rawCardId", ""),
                eventType = type,
                detail = obj.optString("detail", "")
            )
        }
    }
}
