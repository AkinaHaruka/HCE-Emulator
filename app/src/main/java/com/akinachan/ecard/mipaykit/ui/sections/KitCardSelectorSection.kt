package com.akinachan.ecard.mipaykit.ui.sections

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitCardKeyResolver
import com.akinachan.ecard.mipaykit.model.MiPayKitEventRecord
import com.akinachan.ecard.mipaykit.runtime.MiPayKitCardOption
import com.akinachan.ecard.model.CardSummary

internal fun buildKitCardOptions(
    cardSummaries: List<CardSummary>,
    observedCardIds: Map<String, String>,
    events: List<MiPayKitEventRecord>,
    eventCountsByKey: Map<String, Int>,
    hideCardName: Boolean
): List<MiPayKitCardOption> {
    val list = ArrayList<MiPayKitCardOption>()
    val seenKeys = HashSet<String>()
    cardSummaries.forEachIndexed { index, summary ->
        seenKeys.add(summary.id)
        val label = if (hideCardName) {
            "Card #${index + 1}"
        } else {
            summary.displayName.trim().ifEmpty { summary.id }
        }
        list.add(
            MiPayKitCardOption(
                cardKey = summary.id,
                displayLabel = label,
                subtitle = summary.id,
                isLocal = true,
                eventCount = eventCountsByKey[summary.id] ?: 0
            )
        )
    }
    val extraKeys = LinkedHashSet<String>()
    observedCardIds.keys.forEach { if (it !in seenKeys) extraKeys.add(it) }
    events.forEach { ev ->
        if (ev.cardKey != MiPayKitCardKeyResolver.KEY_MODULE_EVENTS && ev.cardKey !in seenKeys) {
            extraKeys.add(ev.cardKey)
        }
    }
    extraKeys.forEach { key ->
        list.add(
            MiPayKitCardOption(
                cardKey = key,
                displayLabel = MiPayKitCardKeyResolver.shortLabelForExternalCard(key),
                subtitle = key,
                isLocal = false,
                eventCount = eventCountsByKey[key] ?: 0
            )
        )
    }
    return list
}

@Composable
internal fun KitCardSelectorSection(
    cardOptions: List<MiPayKitCardOption>,
    selectedCard: MiPayKitCardOption?,
    onSelectCard: (String) -> Unit
) {
    KitSectionCard {
        Text(
            stringResource(R.string.mipay_kit_card_selector_title),
            style = MaterialTheme.typography.titleMedium
        )
        if (cardOptions.isEmpty()) {
            Text(
                stringResource(R.string.mipay_kit_card_selector_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                cardOptions.forEach { option ->
                    FilterChip(
                        selected = option.cardKey == selectedCard?.cardKey,
                        onClick = { onSelectCard(option.cardKey) },
                        label = {
                            Text(
                                stringResource(
                                    R.string.mipay_kit_card_chip_label,
                                    option.displayLabel,
                                    option.eventCount
                                )
                            )
                        }
                    )
                }
            }
            selectedCard?.let { card ->
                Text(
                    text = stringResource(
                        if (card.isLocal) R.string.mipay_kit_card_local_badge
                        else R.string.mipay_kit_card_external_badge
                    ) + " · " + card.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}
