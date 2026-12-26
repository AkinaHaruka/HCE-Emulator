package com.akinachan.ecard.mipaykit.runtime

import android.content.Context
import com.akinachan.ecard.iso7816.hex
import com.akinachan.ecard.mipaykit.data.MiPayKitDebugStore
import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitCardKeyResolver
import com.akinachan.ecard.mipaykit.model.MiPayKitEventRecord
import com.akinachan.ecard.mipaykit.model.MiPayKitEventType
import com.akinachan.ecard.mipaykit.model.MiPayKitLaunchConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitMoneyUtils
import com.akinachan.ecard.mipaykit.model.MiPayKitResultFormatter
import com.akinachan.ecard.mipaykit.model.MiPayKitTxResultRule
import com.akinachan.ecard.mipaykit.ui.MiPayKitLaunchTestActivity
import com.akinachan.mipayhce.kit.MiPayHCEKitConstants
import com.akinachan.mipayhce.kit.MiPayHCEKitHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Process-wide runtime coordinator connecting MiPayHceKitDebugService with the debug UI. */
object MiPayHceKitDebugRuntime {
    private val initialized = AtomicBoolean(false)
    private val lock = Any()
    private val nextEventId = AtomicLong(1L)
    private val launchScheduler = MiPayKitLaunchScheduler()

    @Volatile
    private var kitHost: MiPayHCEKitHost? = null
    private var hostApiVersion: Int = 0
    private var activeCardId: String? = null
    private val cardConfigs = LinkedHashMap<String, MiPayKitCardConfig>()
    private val observedCardIds = LinkedHashMap<String, String>()
    private val events = ArrayList<MiPayKitEventRecord>()
    private var launchConfig = MiPayKitLaunchConfig()
    private var pendingLaunchRemainingSec: Int? = null
    private var lastActionStatus: String? = null

    private val _state = MutableStateFlow(MiPayKitRuntimeSnapshot())
    val state: StateFlow<MiPayKitRuntimeSnapshot> = _state.asStateFlow()

    fun ensureInitialized(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val app = context.applicationContext
        val loadedConfigs = MiPayKitDebugStore.loadCardConfigs(app)
        val loadedObserved = MiPayKitDebugStore.loadObservedCardIds(app)
        val loadedLaunch = MiPayKitDebugStore.loadLaunchConfig(app)
        val loadedEvents = MiPayKitDebugStore.loadEvents(app)

        synchronized(lock) {
            cardConfigs.clear()
            cardConfigs.putAll(loadedConfigs)
            observedCardIds.clear()
            observedCardIds.putAll(loadedObserved)
            launchConfig = if (loadedLaunch.targetPackage.isBlank() && loadedLaunch.targetClass.isBlank()) {
                loadedLaunch.copy(
                    targetPackage = app.packageName,
                    targetClass = MiPayKitLaunchTestActivity::class.java.name
                )
            } else {
                loadedLaunch
            }
            events.clear()
            events.addAll(loadedEvents)
            nextEventId.set((loadedEvents.maxOfOrNull { it.id } ?: 0L) + 1L)
            publishSnapshotLocked()
        }
    }

    fun onConnected(context: Context, host: MiPayHCEKitHost?, apiVersion: Int) {
        val app = context.applicationContext
        ensureInitialized(app)
        val toRestore: List<Triple<String, String?, MiPayKitCardConfig>>
        synchronized(lock) {
            kitHost = host
            hostApiVersion = apiVersion
            appendEventLocked(
                app, MiPayKitCardKeyResolver.KEY_MODULE_EVENTS, "",
                MiPayKitEventType.MODULE_LOADED,
                "hostApiVersion=$apiVersion, alive=${host?.isAlive == true}"
            )
            toRestore = cardConfigs.entries
                .filter { it.value.showBalance }
                .map { Triple(it.key, observedCardIds[it.key], it.value) }
            lastActionStatus = "onModuleLoaded (API v$apiVersion)"
            publishSnapshotLocked()
        }
        if (host == null) return
        toRestore.forEach { (cardKey, observed, cfg) ->
            val result = MiPayKitCardIdResolver.applyBalanceWithCandidates(app, host, cardKey, observed, cfg)
            val detail = "restoreBalance(${MiPayKitMoneyUtils.formatFenToYuan(cfg.balanceFen)}, recharge=${cfg.showRechargeButton}) -> ${MiPayKitResultFormatter.format(result)}"
            logHostAction(app, cardKey, MiPayKitCardIdResolver.resolvePrimarySyntheticId(app, cardKey, observed), detail, updateStatus = false)
        }
    }

    fun onDisconnected(context: Context) {
        val app = context.applicationContext
        ensureInitialized(app)
        synchronized(lock) {
            kitHost = null
            hostApiVersion = 0
            activeCardId = null
            appendEventLocked(app, MiPayKitCardKeyResolver.KEY_MODULE_EVENTS, "", MiPayKitEventType.MODULE_UNLOADED, "")
            lastActionStatus = "onModuleUnloaded"
            publishSnapshotLocked()
        }
    }

    fun onCardSelected(context: Context, cardId: String) {
        val app = context.applicationContext
        ensureInitialized(app)
        val cardKey = MiPayKitCardKeyResolver.resolveCardKey(app.packageName, cardId)
        val config: MiPayKitCardConfig?
        val host: MiPayHCEKitHost?
        synchronized(lock) {
            recordObservedCardIdLocked(app, cardKey, cardId)
            activeCardId = cardId
            config = cardConfigs[cardKey]
            host = kitHost
            appendEventLocked(app, cardKey, cardId, MiPayKitEventType.CARD_SELECTED, cardId)
            publishSnapshotLocked()
        }
        if (host == null || config == null) return
        val result = if (config.showBalance) {
            host.updateCardBalance(cardId, config.balanceFen, config.showRechargeButton)
        } else {
            host.clearCardBalance(cardId)
        }
        if (config.showBalance || result != MiPayHCEKitConstants.RESULT_OK) {
            val action = if (config.showBalance) {
                "updateCardBalance(${MiPayKitMoneyUtils.formatFenToYuan(config.balanceFen)}, recharge=${config.showRechargeButton})"
            } else {
                "clearCardBalance"
            }
            logHostAction(app, cardKey, cardId, "$action -> ${MiPayKitResultFormatter.format(result)}")
        }
    }

    fun onCardDeselected(context: Context, cardId: String) {
        val app = context.applicationContext
        ensureInitialized(app)
        val cardKey = MiPayKitCardKeyResolver.resolveCardKey(app.packageName, cardId)
        synchronized(lock) {
            recordObservedCardIdLocked(app, cardKey, cardId)
            if (activeCardId == cardId) activeCardId = null
            appendEventLocked(app, cardKey, cardId, MiPayKitEventType.CARD_DESELECTED, cardId)
            publishSnapshotLocked()
        }
    }

    fun onCardActived(context: Context, cardId: String) =
        handlePresenceEvent(context, cardId, MiPayKitEventType.CARD_ACTIVED) { it.onActivated }

    fun onCardDeactived(context: Context, cardId: String) =
        handlePresenceEvent(context, cardId, MiPayKitEventType.CARD_DEACTIVED) { it.onDeactivated }

    private fun handlePresenceEvent(
        context: Context,
        cardId: String,
        eventType: MiPayKitEventType,
        ruleSelector: (MiPayKitCardConfig) -> MiPayKitTxResultRule
    ) {
        val app = context.applicationContext
        ensureInitialized(app)
        val cardKey = MiPayKitCardKeyResolver.resolveCardKey(app.packageName, cardId)
        val rule: MiPayKitTxResultRule?
        val host: MiPayHCEKitHost?
        synchronized(lock) {
            recordObservedCardIdLocked(app, cardKey, cardId)
            rule = cardConfigs[cardKey]?.let(ruleSelector)
            host = kitHost
            appendEventLocked(app, cardKey, cardId, eventType, cardId)
            publishSnapshotLocked()
        }
        if (rule != null && rule.enabled && host != null) {
            val msg = rule.message.trim().ifBlank { null }
            val result = host.showTransactionResult(cardId, rule.success, rule.amountFen, msg)
            val amountDesc = rule.amountFen?.let(MiPayKitMoneyUtils::formatFenToYuan) ?: "none"
            val detail = "showTransactionResult(${eventType.label}, success=${rule.success}, amount=$amountDesc, msg=${msg ?: "null"}) -> ${MiPayKitResultFormatter.format(result)}"
            logHostAction(app, cardKey, cardId, detail)
        }
    }

    fun onPhoneReceivedApdu(context: Context, cardId: String, apdu: ByteArray) =
        logApduEvent(context, cardId, MiPayKitEventType.PHONE_RECEIVED_APDU, apdu)

    fun onPhoneSentApdu(context: Context, cardId: String, apdu: ByteArray) =
        logApduEvent(context, cardId, MiPayKitEventType.PHONE_SENT_APDU, apdu)

    private fun logApduEvent(context: Context, cardId: String, type: MiPayKitEventType, apdu: ByteArray) {
        val app = context.applicationContext
        ensureInitialized(app)
        val cardKey = MiPayKitCardKeyResolver.resolveCardKey(app.packageName, cardId)
        val detail = "${apdu.size}B · ${apdu.hex().ifEmpty { "<EMPTY>" }}"
        synchronized(lock) {
            recordObservedCardIdLocked(app, cardKey, cardId)
            appendEventLocked(app, cardKey, cardId, type, detail)
            publishSnapshotLocked()
        }
    }

    fun onChargeButtonPressed(context: Context, cardId: String) {
        val app = context.applicationContext
        ensureInitialized(app)
        val cardKey = MiPayKitCardKeyResolver.resolveCardKey(app.packageName, cardId)
        val cfg: MiPayKitLaunchConfig
        val host: MiPayHCEKitHost?
        synchronized(lock) {
            recordObservedCardIdLocked(app, cardKey, cardId)
            cfg = launchConfig
            host = kitHost
            appendEventLocked(app, cardKey, cardId, MiPayKitEventType.CHARGE_BUTTON_PRESSED, cardId)
            publishSnapshotLocked()
        }
        if (cfg.launchOnChargeButton) {
            val pkg = cfg.targetPackage.trim().ifBlank { app.packageName }
            val cls = cfg.targetClass.trim().ifBlank { MiPayKitLaunchTestActivity::class.java.name }
            val code = launchScheduler.executeLaunchActivity(host, pkg, cls, cardId, "charge_button")
            logHostAction(app, cardKey, cardId, "launchActivity($pkg/$cls, src=charge_button) -> ${MiPayKitResultFormatter.format(code)}")
        }
    }

    fun saveAndSyncBalance(context: Context, cardKey: String, showBalance: Boolean, balanceFen: Long, showRechargeButton: Boolean): Int? {
        val app = context.applicationContext
        ensureInitialized(app)
        val updated: MiPayKitCardConfig
        val observed: String?
        val host: MiPayHCEKitHost?
        synchronized(lock) {
            updated = (cardConfigs[cardKey] ?: MiPayKitCardConfig()).copy(
                showBalance = showBalance,
                balanceFen = balanceFen,
                showRechargeButton = showRechargeButton
            )
            cardConfigs[cardKey] = updated
            MiPayKitDebugStore.saveCardConfigs(app, cardConfigs)
            observed = observedCardIds[cardKey]
            host = kitHost
            if (host == null) lastActionStatus = "balance saved locally (Kit disconnected)"
            publishSnapshotLocked()
        }
        if (host == null) return null
        val result = MiPayKitCardIdResolver.applyBalanceWithCandidates(app, host, cardKey, observed, updated)
        val action = if (showBalance) "updateCardBalance(${MiPayKitMoneyUtils.formatFenToYuan(balanceFen)}, recharge=$showRechargeButton)" else "clearCardBalance"
        logHostAction(app, cardKey, MiPayKitCardIdResolver.resolvePrimarySyntheticId(app, cardKey, observed), "$action -> ${MiPayKitResultFormatter.format(result)}")
        return result
    }

    fun saveTxResultRules(context: Context, cardKey: String, onActivated: MiPayKitTxResultRule, onDeactivated: MiPayKitTxResultRule) {
        val app = context.applicationContext
        ensureInitialized(app)
        synchronized(lock) {
            cardConfigs[cardKey] = (cardConfigs[cardKey] ?: MiPayKitCardConfig()).copy(onActivated = onActivated, onDeactivated = onDeactivated)
            MiPayKitDebugStore.saveCardConfigs(app, cardConfigs)
            lastActionStatus = "transaction rules saved"
            publishSnapshotLocked()
        }
    }

    fun testTxResultNow(context: Context, cardKey: String, rule: MiPayKitTxResultRule, triggerName: String): Int {
        val app = context.applicationContext
        ensureInitialized(app)
        val host: MiPayHCEKitHost?
        val observed: String?
        synchronized(lock) {
            host = kitHost
            observed = observedCardIds[cardKey]
        }
        if (host == null) {
            val code = MiPayHCEKitConstants.RESULT_ERR_NOT_CONNECTED
            synchronized(lock) { lastActionStatus = "test $triggerName -> ${MiPayKitResultFormatter.format(code)}"; publishSnapshotLocked() }
            return code
        }
        val (usedCardId, code) = MiPayKitCardIdResolver.showTxResultWithCandidates(app, host, cardKey, observed, rule)
        val amountDesc = rule.amountFen?.let(MiPayKitMoneyUtils::formatFenToYuan) ?: "none"
        val msg = rule.message.trim().ifBlank { "null" }
        logHostAction(app, cardKey, usedCardId, "test($triggerName, success=${rule.success}, amount=$amountDesc, msg=$msg) -> ${MiPayKitResultFormatter.format(code)}")
        return code
    }

    fun saveLaunchConfig(context: Context, config: MiPayKitLaunchConfig) {
        val app = context.applicationContext
        ensureInitialized(app)
        synchronized(lock) {
            launchConfig = config
            MiPayKitDebugStore.saveLaunchConfig(app, config)
            publishSnapshotLocked()
        }
    }

    fun triggerLaunchActivityTest(context: Context, targetPackage: String, targetClass: String, selectedCardKey: String?, delaySeconds: Int): Int? {
        val app = context.applicationContext
        ensureInitialized(app)
        val pkg = targetPackage.trim()
        val cls = targetClass.trim()
        if (pkg.isEmpty() || cls.isEmpty()) return MiPayHCEKitConstants.RESULT_ERR_MISSING_COMPONENT

        val safeDelay = delaySeconds.coerceAtLeast(0)
        val observed = selectedCardKey?.let { key -> synchronized(lock) { observedCardIds[key] } }
        val cardId = selectedCardKey?.let { MiPayKitCardIdResolver.resolveCandidateSyntheticIds(app, it, observed).firstOrNull() }
        val eventCardKey = selectedCardKey?.takeIf { it.isNotBlank() } ?: MiPayKitCardKeyResolver.KEY_MODULE_EVENTS

        if (safeDelay == 0) {
            val host = synchronized(lock) { kitHost }
            val code = launchScheduler.executeLaunchActivity(host, pkg, cls, cardId, "debug_button")
            logHostAction(app, eventCardKey, cardId.orEmpty(), "launchActivity($pkg/$cls, src=debug_button) -> ${MiPayKitResultFormatter.format(code)}")
            return code
        }

        synchronized(lock) {
            pendingLaunchRemainingSec = safeDelay
            lastActionStatus = "launch scheduled in ${safeDelay}s"
            publishSnapshotLocked()
        }
        launchScheduler.scheduleDelayedLaunch(
            delaySeconds = safeDelay,
            onTick = { left -> synchronized(lock) { pendingLaunchRemainingSec = left; publishSnapshotLocked() } },
            onFire = {
                val host = synchronized(lock) { pendingLaunchRemainingSec = null; kitHost.also { publishSnapshotLocked() } }
                val code = launchScheduler.executeLaunchActivity(host, pkg, cls, cardId, "debug_delayed_${safeDelay}s")
                logHostAction(app, eventCardKey, cardId.orEmpty(), "launchActivity($pkg/$cls, src=debug_delayed_${safeDelay}s) -> ${MiPayKitResultFormatter.format(code)}")
            }
        )
        return null
    }

    fun cancelPendingLaunch() {
        val cancelled = launchScheduler.cancel()
        synchronized(lock) {
            if (cancelled || pendingLaunchRemainingSec != null) {
                pendingLaunchRemainingSec = null
                lastActionStatus = "scheduled launch cancelled"
                publishSnapshotLocked()
            }
        }
    }

    fun clearEvents(context: Context, cardKey: String? = null) {
        val app = context.applicationContext
        ensureInitialized(app)
        synchronized(lock) {
            if (cardKey == null) events.clear() else events.removeAll { it.cardKey == cardKey }
            MiPayKitDebugStore.saveEventsAsync(app, events)
            publishSnapshotLocked()
        }
    }

    private fun logHostAction(context: Context, cardKey: String, rawCardId: String, detail: String, updateStatus: Boolean = true) {
        synchronized(lock) {
            appendEventLocked(context, cardKey, rawCardId, MiPayKitEventType.HOST_ACTION, detail)
            if (updateStatus) lastActionStatus = detail
            publishSnapshotLocked()
        }
    }

    private fun recordObservedCardIdLocked(context: Context, cardKey: String, syntheticCardId: String) {
        if (observedCardIds[cardKey] != syntheticCardId) {
            observedCardIds[cardKey] = syntheticCardId
            MiPayKitDebugStore.saveObservedCardIds(context, observedCardIds)
        }
    }

    private fun appendEventLocked(context: Context, cardKey: String, rawCardId: String, type: MiPayKitEventType, detail: String) {
        events.add(MiPayKitEventRecord(nextEventId.getAndIncrement(), System.currentTimeMillis(), cardKey, rawCardId, type, detail))
        while (events.size > MiPayKitDebugStore.MAX_EVENTS) events.removeAt(0)
        MiPayKitDebugStore.saveEventsAsync(context, events)
    }

    private fun publishSnapshotLocked() {
        _state.value = MiPayKitRuntimeSnapshot(
            connected = kitHost != null,
            hostApiVersion = hostApiVersion,
            activeCardId = activeCardId,
            cardConfigs = cardConfigs.toMap(),
            observedCardIds = observedCardIds.toMap(),
            events = events.toList(),
            launchConfig = launchConfig,
            pendingLaunchRemainingSec = pendingLaunchRemainingSec,
            lastActionStatus = lastActionStatus
        )
    }
}
