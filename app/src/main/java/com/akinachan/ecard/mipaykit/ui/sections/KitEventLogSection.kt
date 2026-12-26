package com.akinachan.ecard.mipaykit.ui.sections

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitCardKeyResolver
import com.akinachan.ecard.mipaykit.model.MiPayKitEventRecord
import com.akinachan.ecard.mipaykit.runtime.MiPayKitCardOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class KitEventFilter {
    CURRENT_CARD,
    MODULE,
    ALL
}

@Composable
internal fun KitEventLogSection(
    events: List<MiPayKitEventRecord>,
    selectedCard: MiPayKitCardOption?,
    moduleEventCount: Int,
    cardLabelMap: Map<String, String>,
    onClearEvents: (cardKey: String?) -> Unit
) {
    var eventFilter by remember { mutableStateOf(KitEventFilter.CURRENT_CARD) }
    val filteredEvents = remember(events, eventFilter, selectedCard?.cardKey) {
        val base = when (eventFilter) {
            KitEventFilter.CURRENT_CARD -> {
                val key = selectedCard?.cardKey
                if (key == null) emptyList() else events.filter { it.cardKey == key }
            }
            KitEventFilter.MODULE -> events.filter { it.cardKey == MiPayKitCardKeyResolver.KEY_MODULE_EVENTS }
            KitEventFilter.ALL -> events
        }
        base.asReversed()
    }
    val moduleLabel = stringResource(R.string.mipay_kit_events_module_label)

    KitSectionCard {
        Text(stringResource(R.string.mipay_kit_events_title), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = eventFilter == KitEventFilter.CURRENT_CARD,
                onClick = { eventFilter = KitEventFilter.CURRENT_CARD },
                label = { Text(stringResource(R.string.mipay_kit_events_filter_card, selectedCard?.eventCount ?: 0)) }
            )
            FilterChip(
                selected = eventFilter == KitEventFilter.MODULE,
                onClick = { eventFilter = KitEventFilter.MODULE },
                label = { Text(stringResource(R.string.mipay_kit_events_filter_module, moduleEventCount)) }
            )
            FilterChip(
                selected = eventFilter == KitEventFilter.ALL,
                onClick = { eventFilter = KitEventFilter.ALL },
                label = { Text(stringResource(R.string.mipay_kit_events_filter_all, events.size)) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val clearTargetKey = when (eventFilter) {
                KitEventFilter.CURRENT_CARD -> selectedCard?.cardKey
                KitEventFilter.MODULE -> MiPayKitCardKeyResolver.KEY_MODULE_EVENTS
                KitEventFilter.ALL -> null
            }
            if (eventFilter != KitEventFilter.ALL) {
                OutlinedButton(
                    onClick = { clearTargetKey?.let(onClearEvents) },
                    enabled = filteredEvents.isNotEmpty() && clearTargetKey != null,
                    shape = CircleShape
                ) {
                    Text(stringResource(R.string.mipay_kit_events_clear_current))
                }
            }
            TextButton(
                onClick = { onClearEvents(null) },
                enabled = events.isNotEmpty(),
                shape = CircleShape,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.mipay_kit_events_clear_all))
            }
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 420.dp)
        ) {
            val logScroll = rememberScrollState()
            val formatted = remember(filteredEvents, eventFilter, cardLabelMap, moduleLabel) {
                if (filteredEvents.isEmpty()) {
                    ""
                } else {
                    val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.CHINA)
                    filteredEvents.joinToString("\n\n") { ev ->
                        formatKitEvent(
                            ev = ev,
                            timeStr = fmt.format(Date(ev.timestampMs)),
                            showCardLabel = eventFilter == KitEventFilter.ALL,
                            cardLabelMap = cardLabelMap,
                            moduleLabel = moduleLabel
                        )
                    }
                }
            }
            SelectionContainer {
                Text(
                    text = formatted.ifEmpty { stringResource(R.string.mipay_kit_events_empty) },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .verticalScroll(logScroll)
                        .padding(12.dp)
                )
            }
        }
    }
}

private fun formatKitEvent(
    ev: MiPayKitEventRecord,
    timeStr: String,
    showCardLabel: Boolean,
    cardLabelMap: Map<String, String>,
    moduleLabel: String
): String {
    val header = buildString {
        append("[$timeStr] ${ev.eventType.label}")
        if (showCardLabel) {
            val label = if (ev.cardKey == MiPayKitCardKeyResolver.KEY_MODULE_EVENTS) {
                moduleLabel
            } else {
                cardLabelMap[ev.cardKey] ?: ev.cardKey
            }
            append(" · [$label]")
        }
    }
    return if (ev.detail.isBlank()) header else "$header\n  ${ev.detail}"
}
