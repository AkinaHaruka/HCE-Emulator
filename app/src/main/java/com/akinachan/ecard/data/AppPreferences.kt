package com.akinachan.ecard.data

import android.content.Context
import android.content.SharedPreferences

/** Centralized SharedPreferences store for app settings and UI toggles. */
object AppPreferences {
    private const val PREFS_NAME = "hce_prefs"
    const val KEY_DEBUG_LOG_ENABLED = "debugLogEnabled"
    const val KEY_ANIM_DEBUG = "animDebugEnabled"
    const val KEY_HIDE_CARD_NAME = "hideCardName"
    const val KEY_BG_WAKE = "bgWakeEnabled"
    const val KEY_ALLOW_LOCKED_TAP = "allowLockedTap"
    const val KEY_LOG_UPDATED_AT = "logUpdatedAt"

    fun preferences(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isDebugLogEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_DEBUG_LOG_ENABLED, false)

    fun setDebugLogEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_DEBUG_LOG_ENABLED, enabled).apply()
    }

    fun isAnimationDebugEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_ANIM_DEBUG, false)

    fun setAnimationDebugEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_ANIM_DEBUG, enabled).apply()
    }

    fun isHideCardName(context: Context): Boolean =
        preferences(context).getBoolean(KEY_HIDE_CARD_NAME, false)

    fun setHideCardName(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_HIDE_CARD_NAME, enabled).apply()
    }

    fun isBackgroundWakeEnabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_BG_WAKE, true)

    fun setBackgroundWakeEnabled(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(KEY_BG_WAKE, enabled).apply()
    }

    fun isAllowLockedTap(context: Context): Boolean =
        preferences(context).getBoolean(KEY_ALLOW_LOCKED_TAP, true)

    fun setAllowLockedTap(context: Context, allow: Boolean) {
        preferences(context).edit().putBoolean(KEY_ALLOW_LOCKED_TAP, allow).apply()
    }

    fun markLogUpdated(context: Context) {
        preferences(context).edit().putLong(KEY_LOG_UPDATED_AT, System.currentTimeMillis()).apply()
    }
}
