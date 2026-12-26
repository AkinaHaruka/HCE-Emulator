package com.akinachan.ecard.mipaykit.ui.sections

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitMoneyUtils

@Composable
internal fun KitBalanceSection(
    cardKey: String,
    cardConfig: MiPayKitCardConfig,
    onSaveBalance: (cardKey: String, showBalance: Boolean, balanceFen: Long, showRechargeButton: Boolean) -> Unit
) {
    var showBalanceDraft by remember(cardKey, cardConfig.showBalance) {
        mutableStateOf(cardConfig.showBalance)
    }
    var balanceYuanDraft by remember(cardKey, cardConfig.balanceFen) {
        mutableStateOf(MiPayKitMoneyUtils.formatFenToYuan(cardConfig.balanceFen))
    }
    var showRechargeDraft by remember(cardKey, cardConfig.showRechargeButton) {
        mutableStateOf(cardConfig.showRechargeButton)
    }
    val parsedBalanceFen = remember(balanceYuanDraft) {
        MiPayKitMoneyUtils.parseYuanToFen(balanceYuanDraft)
    }
    val balanceError = showBalanceDraft && parsedBalanceFen == null

    KitSectionCard {
        Text(
            stringResource(R.string.mipay_kit_balance_title),
            style = MaterialTheme.typography.titleMedium
        )
        KitSwitchRow(
            title = stringResource(R.string.mipay_kit_balance_show_title),
            description = stringResource(R.string.mipay_kit_balance_show_desc),
            checked = showBalanceDraft,
            onCheckedChange = { showBalanceDraft = it }
        )
        OutlinedTextField(
            value = balanceYuanDraft,
            onValueChange = { balanceYuanDraft = it },
            enabled = showBalanceDraft,
            isError = balanceError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            label = { Text(stringResource(R.string.mipay_kit_balance_label)) },
            placeholder = { Text(stringResource(R.string.mipay_kit_balance_placeholder)) },
            supportingText = if (balanceError) {
                { Text(stringResource(R.string.mipay_kit_balance_invalid)) }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        KitSwitchRow(
            title = stringResource(R.string.mipay_kit_recharge_show_title),
            description = stringResource(R.string.mipay_kit_recharge_show_desc),
            checked = showRechargeDraft,
            onCheckedChange = { showRechargeDraft = it }
        )
        FilledTonalButton(
            onClick = {
                val fen = if (showBalanceDraft) {
                    parsedBalanceFen ?: return@FilledTonalButton
                } else {
                    parsedBalanceFen ?: cardConfig.balanceFen
                }
                onSaveBalance(cardKey, showBalanceDraft, fen, showRechargeDraft)
            },
            enabled = !balanceError,
            shape = CircleShape
        ) {
            Text(stringResource(R.string.mipay_kit_balance_save_sync))
        }
    }
}
