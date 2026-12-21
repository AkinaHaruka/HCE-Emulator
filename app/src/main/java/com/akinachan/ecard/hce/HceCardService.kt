package com.akinachan.ecard.hce

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import com.akinachan.ecard.data.AppPreferences
import com.akinachan.ecard.data.CardProfileRepository
import com.akinachan.ecard.data.CardStore
import com.akinachan.ecard.diagnostics.HceDebugLogger
import com.akinachan.ecard.diagnostics.TapHaptics
import com.akinachan.ecard.diagnostics.TapWakeNotifier
import com.akinachan.ecard.iso7816.CardEmulator
import com.akinachan.ecard.iso7816.status
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

abstract class BaseHceCardService : HostApduService() {
    private val executor = Executors.newSingleThreadExecutor()
    private val generation = AtomicLong(0)
    private var emulator: CardEmulator? = null // Only accessed on executor.

    override fun onCreate() {
        super.onCreate()
        executor.execute {
            runCatching { CardStore.get(this).loadActiveForEmulation(HceTapState.effectiveEmulationCardId()) }
        }
    }

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray? {
        val receivedAt = System.currentTimeMillis()
        val startedNs = System.nanoTime()
        if (commandApdu == null) {
            return status(0x6700).also {
                HceDebugLogger.logExchange(this, generation.get(), receivedAt, byteArrayOf(), it, 0L, "空命令")
            }
        }
        if (HceTapState.onApduReceived()) {
            val app = applicationContext
            if (HceTapState.isMainForeground) {
                TapHaptics.vibrate(app)
            } else if (AppPreferences.isBackgroundWakeEnabled(app)) {
                TapHaptics.vibrate(app)
                TapWakeNotifier.notifyBackgroundTap(app)
            }
        }
        val session = generation.get()
        executor.execute {
            if (session != generation.get()) {
                val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
                HceDebugLogger.logFailure(this, session, receivedAt, commandApdu, elapsedMs, "已收到，但 NFC 会话在处理前结束")
                return@execute
            }
            var failure: String? = null
            val result = try {
                val store = CardStore.get(this)
                val card = store.loadActiveForEmulation(HceTapState.effectiveEmulationCardId())
                if (card == null) {
                    emulator = null
                    status(0x6a82)
                } else {
                    if (emulator?.card?.id != card.id || emulator?.card?.addedAt != card.addedAt) {
                        val profile = CardProfileRepository.getProfile(this, card.profileId)
                        emulator = CardEmulator(card, profile, store::updateFiles)
                    }
                    emulator!!.execute(commandApdu)
                }
            } catch (e: Exception) {
                failure = "处理异常：${e.javaClass.simpleName}"
                status(0x6f00)
            }
            val elapsedMs = (System.nanoTime() - startedNs) / 1_000_000L
            if (session == generation.get()) {
                sendResponseApdu(result)
                HceDebugLogger.logExchange(this, session, receivedAt, commandApdu, result, elapsedMs, failure)
            } else {
                HceDebugLogger.logFailure(this, session, receivedAt, commandApdu, elapsedMs, "已收到，但 NFC 会话在响应前结束")
            }
        }
        return null
    }

    override fun onDeactivated(reason: Int) {
        val endedSession = generation.getAndIncrement()
        HceTapState.onDeactivated()
        HceDebugLogger.logDeactivated(this, endedSession, reason)
        executor.execute { emulator = null }
    }

    override fun onDestroy() {
        generation.incrementAndGet()
        executor.shutdown()
        super.onDestroy()
    }
}

/** Payment HCE service without requireDeviceUnlock (enabled when locked-screen tap is allowed). */
class HceCardService : BaseHceCardService()

/** Payment HCE service with requireDeviceUnlock="true" (enabled when device unlock is required). */
class HceCardUnlockRequiredService : BaseHceCardService()
