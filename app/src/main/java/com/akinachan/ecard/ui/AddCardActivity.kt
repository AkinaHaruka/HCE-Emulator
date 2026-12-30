package com.akinachan.ecard.ui

import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.akinachan.ecard.R
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.data.CardProfileRepository
import com.akinachan.ecard.data.CardStore
import com.akinachan.ecard.iso7816.CardReader
import com.akinachan.ecard.iso7816.hex
import com.akinachan.ecard.mipay.MiPayHceEnhanceProvider
import com.akinachan.ecard.model.HceCard
import com.akinachan.ecard.model.historicalBytesToAtsHex
import com.akinachan.ecard.ui.screens.AddCardScreen
import com.akinachan.ecard.ui.theme.ECardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class AddCardActivity : ComponentActivity(), NfcAdapter.ReaderCallback {
    private var enabled by mutableStateOf(false)
    private var supported by mutableStateOf(true)
    private var progress by mutableStateOf("")
    private var reading by mutableStateOf(false)
    private var saving by mutableStateOf(false)
    private var result by mutableStateOf<HceCard?>(null)
    private var cardName by mutableStateOf("")
    private var cardAts by mutableStateOf("")
    private var error by mutableStateOf<String?>(null)
    private var hideCardName by mutableStateOf(false)
    private var emptyBinaryPaths by mutableStateOf<Set<String>>(emptySet())
    private var replaceCardId: String? = null
    private val isReplaceMode: Boolean get() = replaceCardId != null
    @Volatile private var existingName: String = ""
    @Volatile private var existingArtwork: ByteArray? = null
    @Volatile private var existingProfileId: String = CardProfileRepository.DEFAULT_PROFILE_ID
    private val inFlight = AtomicBoolean(false)
    private val generation = AtomicLong(0)
    @Volatile private var activeTag: IsoDep? = null
    private val adapter get() = NfcAdapter.getDefaultAdapter(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        replaceCardId = intent.getStringExtra(EXTRA_REPLACE_CARD_ID)?.takeIf { it.isNotBlank() }
        progress = getString(R.string.add_card_initial_progress)
        hideCardName = AppPreferences.isHideCardName(this)
        emptyBinaryPaths = CardProfileRepository.defaultProfile(this).emptyBinaryPaths
        val targetReplaceId = replaceCardId
        if (targetReplaceId != null) {
            lifecycleScope.launch {
                val existing = withContext(Dispatchers.IO) {
                    CardStore.get(this@AddCardActivity).loadWallet().cards.find { it.id == targetReplaceId }
                }
                if (existing != null) {
                    existingName = existing.displayName
                    existingArtwork = existing.artwork?.copyOf()
                    existingProfileId = existing.profileId
                    emptyBinaryPaths = CardProfileRepository.getProfile(this@AddCardActivity, existingProfileId).emptyBinaryPaths
                }
            }
        }
        setContent {
            ECardTheme {
                AddCardScreen(
                    enabled = enabled,
                    supported = supported,
                    reading = reading,
                    saving = saving,
                    progress = progress,
                    card = result,
                    cardName = cardName,
                    onCardNameChange = { cardName = it },
                    cardAts = cardAts,
                    onCardAtsChange = { cardAts = it },
                    hideCardName = hideCardName,
                    emptyBinaryPaths = emptyBinaryPaths,
                    error = error,
                    isReplaceMode = isReplaceMode,
                    back = { finish() },
                    settings = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    retry = {
                        result = null
                        cardName = ""
                        cardAts = ""
                        error = null
                        progress = getString(R.string.add_card_initial_progress)
                        startReader()
                    },
                    save = { saveCard() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideCardName = AppPreferences.isHideCardName(this)
        supported = adapter != null
        enabled = adapter?.isEnabled == true
        startReader()
    }

    private fun startReader() {
        if (!enabled || result != null || saving) return
        adapter?.enableReaderMode(
            this,
            this,
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
            Bundle().apply { putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250) }
        )
    }

    override fun onPause() {
        adapter?.disableReaderMode(this)
        generation.incrementAndGet()
        runCatching { activeTag?.close() }
        reading = false
        super.onPause()
    }

    override fun onTagDiscovered(tag: Tag) {
        if (!inFlight.compareAndSet(false, true)) return
        val session = generation.get()
        val tagUid = tag.id?.hex().orEmpty()
        val iso = IsoDep.get(tag)
        if (iso == null) {
            inFlight.set(false)
            runOnUiThread { error = getString(R.string.add_card_not_isodep) }
            return
        }
        val profile = CardProfileRepository.getProfile(this, existingProfileId)
        lifecycleScope.launch {
            if (session != generation.get() || result != null) {
                inFlight.set(false)
                return@launch
            }
            reading = true
            error = null
            try {
                val card = withContext(Dispatchers.IO) {
                    activeTag = iso
                    try {
                        check(session == generation.get())
                        iso.connect()
                        iso.timeout = 5000
                        val tagAts = historicalBytesToAtsHex(iso.historicalBytes)
                        CardReader(profile) { command ->
                            check(session == generation.get())
                            iso.transceive(command)
                        }.read(uid = tagUid, ats = tagAts) { update ->
                            val clean = update.removePrefix("读取 ")
                            runOnUiThread {
                                if (session == generation.get()) {
                                    progress = getString(R.string.add_card_reading_progress, clean)
                                }
                            }
                        }
                    } finally {
                        runCatching { iso.close() }
                        activeTag = null
                    }
                }
                if (session == generation.get()) {
                    if (isReplaceMode) {
                        result = card.copy(artwork = existingArtwork?.copyOf())
                        cardName = existingName.ifBlank { card.displayName }
                    } else {
                        result = card
                        cardName = card.displayName
                    }
                    cardAts = card.ats
                    adapter?.disableReaderMode(this@AddCardActivity)
                }
            } catch (e: Exception) {
                if (session == generation.get()) {
                    error = if (e is android.nfc.TagLostException) {
                        getString(R.string.add_card_tag_lost)
                    } else {
                        e.message ?: getString(R.string.add_card_read_failed)
                    }
                }
            } finally {
                if (session == generation.get()) reading = false
                inFlight.set(false)
            }
        }
    }

    private fun saveCard() {
        val card = result ?: return
        val trimmed = cardName.trim()
        val trimmedAts = cardAts.trim()
        val normalizedAts = if (trimmedAts.isEmpty()) {
            ""
        } else {
            MiPayHceEnhanceProvider.normalizeAts(trimmedAts) ?: run {
                error = getString(R.string.card_ats_invalid)
                return
            }
        }
        val toSave = card.copy(
            displayName = if (trimmed.isNotEmpty()) trimmed else card.displayName,
            ats = normalizedAts
        )
        lifecycleScope.launch {
            saving = true
            error = null
            try {
                withContext(Dispatchers.IO) {
                    val store = CardStore.get(this@AddCardActivity)
                    val targetId = replaceCardId
                    if (targetId != null) {
                        store.replace(targetId, toSave)
                    } else {
                        store.add(toSave)
                    }
                }
                setResult(RESULT_OK)
                finish()
            } catch (e: Exception) {
                error = e.message ?: getString(R.string.add_card_save_failed)
            } finally {
                saving = false
            }
        }
    }

    companion object {
        const val EXTRA_REPLACE_CARD_ID = "replace_card_id"

        fun createReplaceIntent(context: Context, cardId: String): Intent =
            Intent(context, AddCardActivity::class.java).putExtra(EXTRA_REPLACE_CARD_ID, cardId)
    }
}
