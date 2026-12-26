package com.akinachan.ecard.mipaykit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitCardKeyResolver
import com.akinachan.ecard.mipaykit.runtime.MiPayKitRuntimeSnapshot
import com.akinachan.ecard.mipaykit.ui.sections.KitBalanceSection
import com.akinachan.ecard.mipaykit.ui.sections.KitCardSelectorSection
import com.akinachan.ecard.mipaykit.ui.sections.KitEventLogSection
import com.akinachan.ecard.mipaykit.ui.sections.KitLaunchTestSection
import com.akinachan.ecard.mipaykit.ui.sections.KitStatusSection
import com.akinachan.ecard.mipaykit.ui.sections.KitTxResultSection
import com.akinachan.ecard.mipaykit.ui.sections.buildKitCardOptions
import com.akinachan.ecard.model.CardSummary

@Composable
fun MiPayKitDebugTab(
    kitState: MiPayKitRuntimeSnapshot,
    cardSummaries: List<CardSummary>,
    hideCardName: Boolean,
    callbacks: MiPayKitDebugCallbacks
) {
    val packageName = LocalContext.current.packageName
    val eventCountsByKey = remember(kitState.events) {
        kitState.events.groupingBy { it.cardKey }.eachCount()
    }
    val cardOptions = remember(cardSummaries, kitState.observedCardIds, kitState.events, eventCountsByKey, hideCardName) {
        buildKitCardOptions(
            cardSummaries = cardSummaries,
            observedCardIds = kitState.observedCardIds,
            events = kitState.events,
            eventCountsByKey = eventCountsByKey,
            hideCardName = hideCardName
        )
    }

    var selectedCardKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(cardOptions) {
        if (selectedCardKey == null || cardOptions.none { it.cardKey == selectedCardKey }) {
            selectedCardKey = cardOptions.firstOrNull()?.cardKey
        }
    }
    val selectedCard = cardOptions.firstOrNull { it.cardKey == selectedCardKey }
    val selectedCardConfig = remember(selectedCard?.cardKey, kitState.cardConfigs) {
        selectedCard?.let { kitState.cardConfigs[it.cardKey] } ?: MiPayKitCardConfig()
    }
    val cardLabelMap = remember(cardOptions) {
        cardOptions.associate { it.cardKey to it.displayLabel }
    }
    val moduleEventCount = eventCountsByKey[MiPayKitCardKeyResolver.KEY_MODULE_EVENTS] ?: 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        KitStatusSection(
            kitState = kitState,
            packageName = packageName,
            cardLabelMap = cardLabelMap
        )
        KitCardSelectorSection(
            cardOptions = cardOptions,
            selectedCard = selectedCard,
            onSelectCard = { selectedCardKey = it }
        )
        if (selectedCard != null) {
            KitBalanceSection(
                cardKey = selectedCard.cardKey,
                cardConfig = selectedCardConfig,
                onSaveBalance = callbacks.onSaveBalance
            )
            KitTxResultSection(
                cardKey = selectedCard.cardKey,
                cardConfig = selectedCardConfig,
                onSaveTxRules = callbacks.onSaveTxRules,
                onTestTxResult = callbacks.onTestTxResult
            )
        }
        KitLaunchTestSection(
            packageName = packageName,
            launchConfig = kitState.launchConfig,
            pendingLaunchRemainingSec = kitState.pendingLaunchRemainingSec,
            selectedCardKey = selectedCard?.cardKey,
            onSaveLaunchConfig = callbacks.onSaveLaunchConfig,
            onTriggerLaunch = callbacks.onTriggerLaunch,
            onCancelPendingLaunch = callbacks.onCancelPendingLaunch
        )
        KitEventLogSection(
            events = kitState.events,
            selectedCard = selectedCard,
            moduleEventCount = moduleEventCount,
            cardLabelMap = cardLabelMap,
            onClearEvents = callbacks.onClearEvents
        )
    }
}
