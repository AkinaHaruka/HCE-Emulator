package com.akinachan.ecard.ui

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.akinachan.ecard.R
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.data.ArtworkDecoder
import com.akinachan.ecard.data.CardStore
import com.akinachan.ecard.diagnostics.TapHaptics
import com.akinachan.ecard.diagnostics.TapWakeNotifier
import com.akinachan.ecard.hce.HceConfiguration
import com.akinachan.ecard.hce.HceTapState
import com.akinachan.ecard.model.CardWallet
import com.akinachan.ecard.ui.screens.HomeScreen
import com.akinachan.ecard.ui.theme.ECardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var wallet by mutableStateOf(CardWallet())
    private var error by mutableStateOf<String?>(null)
    private var busy by mutableStateOf(true)
    private var hideCardName by mutableStateOf(false)
    private var lastVolumeDownAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideCardName = AppPreferences.isHideCardName(this)
        TapWakeNotifier.createChannel(this)
        setContent {
            ECardTheme {
                HomeScreen(
                    wallet = wallet,
                    busy = busy,
                    hideCardName = hideCardName,
                    error = error,
                    add = { startActivity(Intent(this, AddCardActivity::class.java)) },
                    openSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
                    selectCard = { id -> mutate { CardStore.get(this).select(id) } },
                    renameCard = { id, name -> mutate { CardStore.get(this).rename(id, name) } },
                    updateCardAts = { id, ats -> mutate { CardStore.get(this).updateAts(id, ats) } },
                    replaceCard = { id -> startActivity(AddCardActivity.createReplaceIntent(this, id)) },
                    deleteCard = { id -> mutate { CardStore.get(this).delete(id) } },
                    clearAllData = { mutate { CardStore.get(this).deleteAll() } },
                    resetArtwork = { id -> mutate { CardStore.get(this).artwork(id, null) } },
                    chooseArtwork = { id, uri ->
                        mutate {
                            val jpeg = ArtworkDecoder.decodeJpeg(this, uri)
                            CardStore.get(this).artwork(id, jpeg)
                        }
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        HceTapState.isMainForeground = true
        TapWakeNotifier.cancel(this)
        hideCardName = AppPreferences.isHideCardName(this)
        runCatching { HceConfiguration.register(this) }
        runCatching { HceConfiguration.setPreferred(this) }
        mutate {}
    }

    override fun onPause() {
        HceTapState.isMainForeground = false
        runCatching { HceConfiguration.unsetPreferred(this) }
        super.onPause()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN &&
            event?.repeatCount == 0 &&
            AppPreferences.isAnimationDebugEnabled(this)
        ) {
            val now = SystemClock.elapsedRealtime()
            if (lastVolumeDownAt != 0L && now - lastVolumeDownAt <= 400L) {
                lastVolumeDownAt = 0L
                HceTapState.triggerDebugTap()
                TapHaptics.vibrate(this)
                return true
            }
            lastVolumeDownAt = now
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun mutate(action: () -> Unit) {
        lifecycleScope.launch {
            busy = true
            try {
                wallet = withContext(Dispatchers.IO) {
                    action()
                    CardStore.get(this@MainActivity).loadWallet()
                }
                error = null
            } catch (e: Exception) {
                error = e.message ?: getString(R.string.error_generic_retry)
            } finally {
                busy = false
            }
        }
    }
}
