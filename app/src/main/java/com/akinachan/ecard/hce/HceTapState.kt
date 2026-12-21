package com.akinachan.ecard.hce

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class TapEvent(
    val sequence: Long = 0L,
    val triggeredAtMs: Long = 0L
)

/**
 * Coordinates RF tap event cooldowns and resolves which card ID should be emulated
 * between in-app Tap Mode (`overrideCardId`) and MiPayHCE selection (`enhanceSelectedCardId`).
 */
object HceTapState {
    const val MIN_TRIGGER_INTERVAL_MS = 5_000L

    @Volatile
    var isMainForeground: Boolean = false

    @Volatile
    var overrideCardId: String? = null

    @Volatile
    private var enhanceSelectedCardId: String? = null

    private var triggeredInSession = false
    private var lastTriggeredAtMs = Long.MIN_VALUE
    private val _tapEvents = MutableStateFlow(TapEvent())
    val tapEvents: StateFlow<TapEvent> = _tapEvents.asStateFlow()

    @Synchronized
    fun onApduReceived(nowMs: Long = System.nanoTime() / 1_000_000L): Boolean {
        if (triggeredInSession) return false
        if (lastTriggeredAtMs != Long.MIN_VALUE && nowMs - lastTriggeredAtMs < MIN_TRIGGER_INTERVAL_MS) {
            return false
        }
        triggeredInSession = true
        lastTriggeredAtMs = nowMs
        _tapEvents.value = TapEvent(
            sequence = _tapEvents.value.sequence + 1L,
            triggeredAtMs = nowMs
        )
        return true
    }

    @Synchronized
    fun triggerDebugTap(nowMs: Long = System.nanoTime() / 1_000_000L) {
        _tapEvents.value = TapEvent(
            sequence = _tapEvents.value.sequence + 1L,
            triggeredAtMs = nowMs
        )
    }

    @Synchronized
    fun onDeactivated() {
        triggeredInSession = false
    }

    @Synchronized
    fun selectEnhanceCard(cardId: String?) {
        enhanceSelectedCardId = cardId?.takeIf { it.isNotBlank() }
    }

    @Synchronized
    fun deselectEnhanceCard(cardId: String?) {
        if (cardId.isNullOrBlank()) {
            enhanceSelectedCardId = null
        } else if (enhanceSelectedCardId == cardId) {
            enhanceSelectedCardId = null
        }
    }

    fun currentEnhanceCardId(): String? = enhanceSelectedCardId

    fun effectiveEmulationCardId(): String? =
        if (isMainForeground) {
            overrideCardId ?: enhanceSelectedCardId
        } else {
            enhanceSelectedCardId ?: overrideCardId
        }

    @Synchronized
    internal fun resetForTest() {
        triggeredInSession = false
        lastTriggeredAtMs = Long.MIN_VALUE
        isMainForeground = false
        overrideCardId = null
        enhanceSelectedCardId = null
        _tapEvents.value = TapEvent()
    }
}
