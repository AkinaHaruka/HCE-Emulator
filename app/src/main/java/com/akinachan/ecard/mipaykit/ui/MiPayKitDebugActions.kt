package com.akinachan.ecard.mipaykit.ui

import android.content.Context
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitLaunchConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitResultFormatter
import com.akinachan.ecard.mipaykit.model.MiPayKitTxResultRule
import com.akinachan.ecard.mipaykit.runtime.MiPayHceKitDebugRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MiPayKitDebugCallbacks(
    val onSaveBalance: (cardKey: String, showBalance: Boolean, balanceFen: Long, showRechargeButton: Boolean) -> Unit,
    val onSaveTxRules: (cardKey: String, onActivated: MiPayKitTxResultRule, onDeactivated: MiPayKitTxResultRule) -> Unit,
    val onTestTxResult: (cardKey: String, rule: MiPayKitTxResultRule, triggerName: String) -> Unit,
    val onSaveLaunchConfig: (MiPayKitLaunchConfig) -> Unit,
    val onTriggerLaunch: (targetPackage: String, targetClass: String, selectedCardKey: String?, delaySeconds: Int) -> Unit,
    val onCancelPendingLaunch: () -> Unit,
    val onClearEvents: (cardKey: String?) -> Unit
)

fun createMiPayKitDebugCallbacks(
    context: Context,
    scope: CoroutineScope,
    onStatus: (String) -> Unit
): MiPayKitDebugCallbacks {
    val app = context.applicationContext
    return MiPayKitDebugCallbacks(
        onSaveBalance = { cardKey, showBalance, balanceFen, showRecharge ->
            scope.launch {
                val code = withContext(Dispatchers.IO) {
                    MiPayHceKitDebugRuntime.saveAndSyncBalance(
                        app, cardKey, showBalance, balanceFen, showRecharge
                    )
                }
                val message = if (code == null) {
                    app.getString(R.string.mipay_kit_balance_saved_local)
                } else {
                    app.getString(R.string.mipay_kit_balance_synced, MiPayKitResultFormatter.format(code))
                }
                onStatus(message)
            }
        },
        onSaveTxRules = { cardKey, onActivated, onDeactivated ->
            scope.launch {
                withContext(Dispatchers.IO) {
                    MiPayHceKitDebugRuntime.saveTxResultRules(app, cardKey, onActivated, onDeactivated)
                }
                onStatus(app.getString(R.string.mipay_kit_tx_rules_saved))
            }
        },
        onTestTxResult = { cardKey, rule, triggerName ->
            scope.launch {
                val code = withContext(Dispatchers.IO) {
                    MiPayHceKitDebugRuntime.testTxResultNow(app, cardKey, rule, triggerName)
                }
                onStatus(
                    app.getString(
                        R.string.mipay_kit_tx_test_result,
                        triggerName,
                        MiPayKitResultFormatter.format(code)
                    )
                )
            }
        },
        onSaveLaunchConfig = { config ->
            scope.launch(Dispatchers.IO) {
                MiPayHceKitDebugRuntime.saveLaunchConfig(app, config)
            }
        },
        onTriggerLaunch = { pkg, cls, cardKey, delaySec ->
            if (pkg.isBlank() || cls.isBlank()) {
                onStatus(app.getString(R.string.mipay_kit_launch_empty_component))
            } else {
                scope.launch {
                    val code = withContext(Dispatchers.IO) {
                        MiPayHceKitDebugRuntime.triggerLaunchActivityTest(app, pkg, cls, cardKey, delaySec)
                    }
                    val message = if (code == null) {
                        app.getString(R.string.mipay_kit_launch_scheduled, delaySec)
                    } else {
                        app.getString(R.string.mipay_kit_launch_result, MiPayKitResultFormatter.format(code))
                    }
                    onStatus(message)
                }
            }
        },
        onCancelPendingLaunch = {
            MiPayHceKitDebugRuntime.cancelPendingLaunch()
            onStatus(app.getString(R.string.mipay_kit_launch_cancelled))
        },
        onClearEvents = { cardKey ->
            MiPayHceKitDebugRuntime.clearEvents(app, cardKey)
            onStatus(app.getString(R.string.mipay_kit_events_cleared))
        }
    )
}
