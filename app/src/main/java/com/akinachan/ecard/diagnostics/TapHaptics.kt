package com.akinachan.ecard.diagnostics

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager

/** Short haptic feedback played when a tap succeeds. */
object TapHaptics {
    fun vibrate(context: Context) {
        runCatching {
            val vibrator = context.applicationContext
                .getSystemService(VibratorManager::class.java)
                ?.defaultVibrator ?: return
            if (vibrator.hasVibrator()) {
                vibrator.vibrate(VibrationEffect.createOneShot(50L, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
