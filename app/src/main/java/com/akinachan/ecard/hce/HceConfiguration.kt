package com.akinachan.ecard.hce

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.data.CardProfileRepository

/** Manages dynamic AID registration, lock-screen unlock policy switching, and foreground routing. */
object HceConfiguration {
    fun aids(context: Context): List<String> =
        CardProfileRepository.defaultProfile(context).aids

    private fun emulation(context: Context): CardEmulation? {
        val adapter = NfcAdapter.getDefaultAdapter(context) ?: return null
        if (!context.packageManager.hasSystemFeature("android.hardware.nfc.hce")) return null
        return CardEmulation.getInstance(adapter)
    }

    private fun lockedAllowedComponent(context: Context) =
        ComponentName(context, HceCardService::class.java)

    private fun unlockRequiredComponent(context: Context) =
        ComponentName(context, HceCardUnlockRequiredService::class.java)

    fun activeComponent(context: Context): ComponentName =
        if (AppPreferences.isAllowLockedTap(context)) {
            lockedAllowedComponent(context)
        } else {
            unlockRequiredComponent(context)
        }

    fun applyUnlockPolicy(context: Context, allowLockedTap: Boolean): Boolean {
        AppPreferences.setAllowLockedTap(context, allowLockedTap)
        val pm = context.packageManager
        val enable = if (allowLockedTap) lockedAllowedComponent(context) else unlockRequiredComponent(context)
        val disable = if (allowLockedTap) unlockRequiredComponent(context) else lockedAllowedComponent(context)

        // Enable target before disabling old component so a payment HCE service stays active.
        pm.setComponentEnabledSetting(
            enable,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        pm.setComponentEnabledSetting(
            disable,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP
        )

        val emulation = emulation(context) ?: return false
        val targetAids = aids(context)
        runCatching { emulation.removeAidsForService(disable, CardEmulation.CATEGORY_PAYMENT) }
        return if (targetAids.isEmpty()) {
            emulation.removeAidsForService(enable, CardEmulation.CATEGORY_PAYMENT)
            false
        } else {
            emulation.registerAidsForService(enable, CardEmulation.CATEGORY_PAYMENT, targetAids)
        }
    }

    fun register(context: Context): Boolean {
        val emulation = emulation(context) ?: return false
        val component = activeComponent(context)
        val inactive = if (AppPreferences.isAllowLockedTap(context)) {
            unlockRequiredComponent(context)
        } else {
            lockedAllowedComponent(context)
        }
        val targetAids = aids(context)
        runCatching { emulation.removeAidsForService(inactive, CardEmulation.CATEGORY_PAYMENT) }
        if (targetAids.isEmpty()) {
            emulation.removeAidsForService(component, CardEmulation.CATEGORY_PAYMENT)
            return false
        }
        return emulation.registerAidsForService(component, CardEmulation.CATEGORY_PAYMENT, targetAids)
    }

    fun isDefaultForPrimaryAid(context: Context): Boolean {
        val emulation = emulation(context) ?: return false
        val primaryAid = aids(context).firstOrNull() ?: return false
        return emulation.isDefaultServiceForAid(activeComponent(context), primaryAid)
    }

    fun setPreferred(activity: Activity): Boolean {
        val emulation = emulation(activity) ?: return false
        return emulation.setPreferredService(activity, activeComponent(activity))
    }

    fun unsetPreferred(activity: Activity) {
        emulation(activity)?.unsetPreferredService(activity)
    }
}
