package com.akinachan.ecard.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.akinachan.ecard.R
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.data.CardProfileRepository
import com.akinachan.ecard.data.CardStore
import com.akinachan.ecard.diagnostics.HceDebugLogger
import com.akinachan.ecard.diagnostics.TapWakeNotifier
import com.akinachan.ecard.hce.HceConfiguration
import com.akinachan.ecard.mipaykit.runtime.MiPayHceKitDebugRuntime
import com.akinachan.ecard.mipaykit.ui.createMiPayKitDebugCallbacks
import com.akinachan.ecard.model.CardSummary
import com.akinachan.ecard.ui.screens.SettingsScreen
import com.akinachan.ecard.ui.screens.SettingsUiState
import com.akinachan.ecard.ui.theme.ECardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : ComponentActivity() {
    private var uiState by mutableStateOf(SettingsUiState())
    private var cardSummaries by mutableStateOf<List<CardSummary>>(emptyList())

    private val defaultWalletLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    private val notificationPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        uiState = uiState.copy(notifGranted = TapWakeNotifier.canPostNotifications(this))
    }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            AppPreferences.KEY_LOG_UPDATED_AT -> reloadLog()
            AppPreferences.KEY_DEBUG_LOG_ENABLED -> runOnUiThread {
                uiState = uiState.copy(debugEnabled = AppPreferences.isDebugLogEnabled(this))
            }
            AppPreferences.KEY_ANIM_DEBUG -> runOnUiThread {
                uiState = uiState.copy(animDebugEnabled = AppPreferences.isAnimationDebugEnabled(this))
            }
            AppPreferences.KEY_HIDE_CARD_NAME -> runOnUiThread {
                uiState = uiState.copy(hideCardName = AppPreferences.isHideCardName(this))
            }
            AppPreferences.KEY_BG_WAKE -> runOnUiThread {
                uiState = uiState.copy(bgNotifEnabled = AppPreferences.isBackgroundWakeEnabled(this))
            }
            AppPreferences.KEY_ALLOW_LOCKED_TAP -> runOnUiThread {
                uiState = uiState.copy(allowLockedTap = AppPreferences.isAllowLockedTap(this))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TapWakeNotifier.createChannel(this)
        MiPayHceKitDebugRuntime.ensureInitialized(this)
        uiState = uiState.copy(
            primaryAid = CardProfileRepository.defaultProfile(this).primaryAid.orEmpty(),
            debugEnabled = AppPreferences.isDebugLogEnabled(this),
            animDebugEnabled = AppPreferences.isAnimationDebugEnabled(this),
            hideCardName = AppPreferences.isHideCardName(this),
            allowLockedTap = AppPreferences.isAllowLockedTap(this),
            bgNotifEnabled = AppPreferences.isBackgroundWakeEnabled(this),
            notifGranted = TapWakeNotifier.canPostNotifications(this)
        )
        setContent {
            val kitState by MiPayHceKitDebugRuntime.state.collectAsState()
            val kitCallbacks = remember {
                createMiPayKitDebugCallbacks(this@SettingsActivity, lifecycleScope) { msg ->
                    uiState = uiState.copy(statusMessage = msg)
                }
            }
            ECardTheme {
                SettingsScreen(
                    state = uiState,
                    kitState = kitState,
                    cardSummaries = cardSummaries,
                    back = { finish() },
                    openDefaultWalletSettings = { openDefaultWalletSettings() },
                    openNfcSettings = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    onToggleHideCardName = { enabled ->
                        AppPreferences.setHideCardName(this, enabled)
                        uiState = uiState.copy(
                            hideCardName = enabled,
                            statusMessage = getString(
                                if (enabled) R.string.settings_privacy_hide_enabled else R.string.settings_privacy_hide_disabled
                            )
                        )
                    },
                    onToggleAllowLockedTap = { enabled ->
                        val registered = runCatching { HceConfiguration.applyUnlockPolicy(this, enabled) }.getOrDefault(false)
                        val preferred = runCatching { HceConfiguration.setPreferred(this) }.getOrDefault(false)
                        val isDefAid = runCatching { HceConfiguration.isDefaultForPrimaryAid(this) }.getOrDefault(false)
                        uiState = uiState.copy(
                            allowLockedTap = enabled,
                            routed = registered,
                            preferredService = preferred,
                            defaultForAid = isDefAid,
                            isDefaultWallet = queryDefaultWalletRole(),
                            statusMessage = getString(
                                if (enabled) R.string.settings_allow_locked_tap_enabled else R.string.settings_allow_locked_tap_disabled
                            )
                        )
                    },
                    onToggleBgNotif = { enabled ->
                        AppPreferences.setBackgroundWakeEnabled(this, enabled)
                        if (enabled && !TapWakeNotifier.canPostNotifications(this)) {
                            requestNotificationPermission()
                        }
                        uiState = uiState.copy(
                            bgNotifEnabled = enabled,
                            statusMessage = getString(
                                if (enabled) R.string.settings_bg_notif_enabled else R.string.settings_bg_notif_disabled
                            )
                        )
                    },
                    onRequestNotificationPermission = { requestNotificationPermission() },
                    onToggleDebug = { enabled ->
                        AppPreferences.setDebugLogEnabled(this, enabled)
                        uiState = uiState.copy(
                            debugEnabled = enabled,
                            statusMessage = getString(
                                if (enabled) R.string.settings_apdu_log_enabled else R.string.settings_apdu_log_disabled
                            )
                        )
                    },
                    onToggleAnimDebug = { enabled ->
                        AppPreferences.setAnimationDebugEnabled(this, enabled)
                        uiState = uiState.copy(
                            animDebugEnabled = enabled,
                            statusMessage = getString(
                                if (enabled) R.string.settings_anim_debug_enabled else R.string.settings_anim_debug_disabled
                            )
                        )
                    },
                    onRefresh = { reloadLog() },
                    onClear = { clearLog() },
                    onExportUri = { uri -> exportLog(uri) },
                    kitCallbacks = kitCallbacks
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        uiState = uiState.copy(
            primaryAid = CardProfileRepository.defaultProfile(this).primaryAid.orEmpty(),
            nfcEnabled = NfcAdapter.getDefaultAdapter(this)?.isEnabled == true,
            routed = runCatching { HceConfiguration.register(this) }.getOrDefault(false),
            preferredService = runCatching { HceConfiguration.setPreferred(this) }.getOrDefault(false),
            defaultForAid = runCatching { HceConfiguration.isDefaultForPrimaryAid(this) }.getOrDefault(false),
            isDefaultWallet = queryDefaultWalletRole(),
            debugEnabled = AppPreferences.isDebugLogEnabled(this),
            animDebugEnabled = AppPreferences.isAnimationDebugEnabled(this),
            hideCardName = AppPreferences.isHideCardName(this),
            allowLockedTap = AppPreferences.isAllowLockedTap(this),
            bgNotifEnabled = AppPreferences.isBackgroundWakeEnabled(this),
            notifGranted = TapWakeNotifier.canPostNotifications(this)
        )
        reloadActiveCard()
        reloadLog()
    }

    override fun onPause() {
        runCatching { HceConfiguration.unsetPreferred(this) }
        uiState = uiState.copy(preferredService = false)
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        AppPreferences.preferences(this).registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onStop() {
        AppPreferences.preferences(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onStop()
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }
    }

    private fun queryDefaultWalletRole(): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        val roleManager = getSystemService(RoleManager::class.java) ?: return null
        return if (roleManager.isRoleAvailable(RoleManager.ROLE_WALLET)) {
            roleManager.isRoleHeld(RoleManager.ROLE_WALLET)
        } else {
            null
        }
    }

    private fun openDefaultWalletSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager != null &&
                roleManager.isRoleAvailable(RoleManager.ROLE_WALLET) &&
                !roleManager.isRoleHeld(RoleManager.ROLE_WALLET)
            ) {
                val launched = runCatching {
                    defaultWalletLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_WALLET))
                }.isSuccess
                if (launched) return
            }
        }
        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
            .onFailure { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
    }

    private fun reloadActiveCard() {
        lifecycleScope.launch {
            val (summary, summaries) = withContext(Dispatchers.IO) {
                val store = CardStore.get(this@SettingsActivity)
                val activeName = runCatching { store.load() }.getOrNull()?.displayName
                val list = runCatching { store.loadCardSummaries() }.getOrDefault(emptyList())
                activeName to list
            }
            uiState = uiState.copy(activeCardSummary = summary)
            cardSummaries = summaries
        }
    }

    private fun reloadLog() {
        lifecycleScope.launch {
            val content = withContext(Dispatchers.IO) { HceDebugLogger.readLog(this@SettingsActivity) }
            uiState = uiState.copy(logContent = content)
        }
    }

    private fun clearLog() {
        lifecycleScope.launch {
            uiState = uiState.copy(busy = true)
            try {
                withContext(Dispatchers.IO) { HceDebugLogger.clear(this@SettingsActivity) }
                uiState = uiState.copy(
                    logContent = "",
                    statusMessage = getString(R.string.settings_log_cleared)
                )
            } catch (e: Exception) {
                uiState = uiState.copy(
                    statusMessage = getString(R.string.settings_log_clear_failed, e.message ?: getString(R.string.error_unknown))
                )
            } finally {
                uiState = uiState.copy(busy = false)
            }
        }
    }

    private fun exportLog(uri: Uri) {
        lifecycleScope.launch {
            uiState = uiState.copy(busy = true)
            try {
                val text = withContext(Dispatchers.IO) {
                    val content = HceDebugLogger.exportText(this@SettingsActivity)
                    contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error(getString(R.string.settings_log_export_open_error))
                    content
                }
                uiState = uiState.copy(
                    statusMessage = getString(R.string.settings_log_export_success, text.toByteArray(Charsets.UTF_8).size)
                )
            } catch (e: Exception) {
                uiState = uiState.copy(
                    statusMessage = getString(R.string.settings_log_export_failed, e.message ?: getString(R.string.error_unknown))
                )
            } finally {
                uiState = uiState.copy(busy = false)
            }
        }
    }
}
