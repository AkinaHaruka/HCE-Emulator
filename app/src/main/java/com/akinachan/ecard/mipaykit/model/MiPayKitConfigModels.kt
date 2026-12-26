package com.akinachan.ecard.mipaykit.model

import org.json.JSONObject

data class MiPayKitTxResultRule(
    val enabled: Boolean = false,
    val success: Boolean = true,
    val amountFen: Long? = null,
    val message: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("success", success)
        if (amountFen != null) {
            put("amountFen", amountFen)
        } else {
            put("amountFen", JSONObject.NULL)
        }
        put("message", message)
    }

    companion object {
        fun fromJson(obj: JSONObject?): MiPayKitTxResultRule {
            if (obj == null) return MiPayKitTxResultRule()
            return MiPayKitTxResultRule(
                enabled = obj.optBoolean("enabled", false),
                success = obj.optBoolean("success", true),
                amountFen = if (obj.has("amountFen") && !obj.isNull("amountFen")) {
                    obj.optLong("amountFen")
                } else {
                    null
                },
                message = obj.optString("message", "")
            )
        }
    }
}

data class MiPayKitCardConfig(
    val showBalance: Boolean = false,
    val balanceFen: Long = 0L,
    val showRechargeButton: Boolean = false,
    val onActivated: MiPayKitTxResultRule = MiPayKitTxResultRule(),
    val onDeactivated: MiPayKitTxResultRule = MiPayKitTxResultRule()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("showBalance", showBalance)
        put("balanceFen", balanceFen)
        put("showRechargeButton", showRechargeButton)
        put("onActivated", onActivated.toJson())
        put("onDeactivated", onDeactivated.toJson())
    }

    companion object {
        fun fromJson(obj: JSONObject?): MiPayKitCardConfig {
            if (obj == null) return MiPayKitCardConfig()
            return MiPayKitCardConfig(
                showBalance = obj.optBoolean("showBalance", false),
                balanceFen = obj.optLong("balanceFen", 0L),
                showRechargeButton = obj.optBoolean("showRechargeButton", false),
                onActivated = MiPayKitTxResultRule.fromJson(obj.optJSONObject("onActivated")),
                onDeactivated = MiPayKitTxResultRule.fromJson(obj.optJSONObject("onDeactivated"))
            )
        }
    }
}

data class MiPayKitLaunchConfig(
    val targetPackage: String = "",
    val targetClass: String = "",
    val delaySeconds: Int = 0,
    val launchOnChargeButton: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("targetPackage", targetPackage)
        put("targetClass", targetClass)
        put("delaySeconds", delaySeconds)
        put("launchOnChargeButton", launchOnChargeButton)
    }

    companion object {
        fun fromJson(obj: JSONObject?): MiPayKitLaunchConfig {
            if (obj == null) return MiPayKitLaunchConfig()
            return MiPayKitLaunchConfig(
                targetPackage = obj.optString("targetPackage", ""),
                targetClass = obj.optString("targetClass", ""),
                delaySeconds = obj.optInt("delaySeconds", 0).coerceAtLeast(0),
                launchOnChargeButton = obj.optBoolean("launchOnChargeButton", true)
            )
        }
    }
}
