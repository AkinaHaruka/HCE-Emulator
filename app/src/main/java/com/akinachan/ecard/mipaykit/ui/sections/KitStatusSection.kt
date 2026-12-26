package com.akinachan.ecard.mipaykit.ui.sections

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitCardKeyResolver
import com.akinachan.ecard.mipaykit.runtime.MiPayKitRuntimeSnapshot

@Composable
internal fun KitStatusSection(
    kitState: MiPayKitRuntimeSnapshot,
    packageName: String,
    cardLabelMap: Map<String, String>
) {
    KitSectionCard {
        Text(
            stringResource(R.string.mipay_kit_status_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = if (kitState.connected) {
                stringResource(R.string.mipay_kit_connected, kitState.hostApiVersion)
            } else {
                stringResource(R.string.mipay_kit_disconnected)
            },
            color = if (kitState.connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
        Text(
            stringResource(R.string.mipay_kit_scope_hint, packageName),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val activeText = kitState.activeCardId?.let { id ->
            val key = MiPayKitCardKeyResolver.resolveCardKey(packageName, id)
            cardLabelMap[key] ?: MiPayKitCardKeyResolver.shortLabelForExternalCard(id)
        } ?: stringResource(R.string.mipay_kit_active_card_none)
        Text(
            stringResource(R.string.mipay_kit_active_card, activeText),
            style = MaterialTheme.typography.bodySmall
        )
        kitState.lastActionStatus?.let { status ->
            Text(
                stringResource(R.string.mipay_kit_last_result, status),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
