package com.akinachan.ecard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.diagnostics.TapHaptics
import com.akinachan.ecard.diagnostics.TapWakeNotifier
import com.akinachan.ecard.hce.HceTapState

/** Debug-only receiver for simulating HCE tap events via `adb shell am broadcast`. */
class DebugTapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DEBUG_TAP) return
        val app = context.applicationContext
        if (intent.getBooleanExtra("deactivateOnly", false)) {
            HceTapState.onDeactivated()
            resultCode = 1
            resultData = "deactivated"
            return
        }
        val triggered = HceTapState.onApduReceived()
        val fg = HceTapState.isMainForeground
        if (triggered) {
            if (fg) {
                TapHaptics.vibrate(app)
            } else if (AppPreferences.isBackgroundWakeEnabled(app)) {
                TapHaptics.vibrate(app)
                TapWakeNotifier.notifyBackgroundTap(app)
            }
        }
        if (intent.getBooleanExtra("autoDeactivate", true)) {
            HceTapState.onDeactivated()
        }
        resultCode = if (triggered) 1 else 0
        resultData = "triggered=$triggered fg=$fg ${TapWakeNotifier.diagnosticSummary(app)}"
    }

    companion object {
        const val ACTION_DEBUG_TAP = "com.akinachan.ecard.DEBUG_TAP"
    }
}
