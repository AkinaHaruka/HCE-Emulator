package com.akinachan.ecard.mipaykit.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.model.MiPayKitCardConfig
import com.akinachan.ecard.mipaykit.model.MiPayKitMoneyUtils
import com.akinachan.ecard.mipaykit.model.MiPayKitTxResultRule

@Composable
internal fun KitTxResultSection(
    cardKey: String,
    cardConfig: MiPayKitCardConfig,
    onSaveTxRules: (cardKey: String, onActivated: MiPayKitTxResultRule, onDeactivated: MiPayKitTxResultRule) -> Unit,
    onTestTxResult: (cardKey: String, rule: MiPayKitTxResultRule, triggerName: String) -> Unit
) {
    var actEnabled by remember(cardKey, cardConfig.onActivated) { mutableStateOf(cardConfig.onActivated.enabled) }
    var actSuccess by remember(cardKey, cardConfig.onActivated) { mutableStateOf(cardConfig.onActivated.success) }
    var actAmountText by remember(cardKey, cardConfig.onActivated) {
        mutableStateOf(cardConfig.onActivated.amountFen?.let(MiPayKitMoneyUtils::formatFenToYuan).orEmpty())
    }
    var actMessage by remember(cardKey, cardConfig.onActivated) { mutableStateOf(cardConfig.onActivated.message) }
    val actAmountError = actAmountText.isNotBlank() && MiPayKitMoneyUtils.parseYuanToFen(actAmountText) == null

    var deactEnabled by remember(cardKey, cardConfig.onDeactivated) { mutableStateOf(cardConfig.onDeactivated.enabled) }
    var deactSuccess by remember(cardKey, cardConfig.onDeactivated) { mutableStateOf(cardConfig.onDeactivated.success) }
    var deactAmountText by remember(cardKey, cardConfig.onDeactivated) {
        mutableStateOf(cardConfig.onDeactivated.amountFen?.let(MiPayKitMoneyUtils::formatFenToYuan).orEmpty())
    }
    var deactMessage by remember(cardKey, cardConfig.onDeactivated) { mutableStateOf(cardConfig.onDeactivated.message) }
    val deactAmountError = deactAmountText.isNotBlank() && MiPayKitMoneyUtils.parseYuanToFen(deactAmountText) == null

    fun buildRule(enabled: Boolean, success: Boolean, amountText: String, message: String) = MiPayKitTxResultRule(
        enabled = enabled,
        success = success,
        amountFen = if (amountText.isBlank()) null else MiPayKitMoneyUtils.parseYuanToFen(amountText),
        message = message.trim()
    )

    KitSectionCard {
        Text(
            stringResource(R.string.mipay_kit_tx_title),
            style = MaterialTheme.typography.titleMedium
        )
        TxResultRuleEditor(
            title = stringResource(R.string.mipay_kit_tx_activated_title),
            description = stringResource(R.string.mipay_kit_tx_activated_desc),
            enabled = actEnabled,
            onEnabledChange = { actEnabled = it },
            success = actSuccess,
            onSuccessChange = { actSuccess = it },
            amountText = actAmountText,
            onAmountTextChange = { actAmountText = it },
            amountError = actAmountError,
            message = actMessage,
            onMessageChange = { actMessage = it },
            onTestNow = {
                onTestTxResult(cardKey, buildRule(actEnabled, actSuccess, actAmountText, actMessage), "onCardActived")
            }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        TxResultRuleEditor(
            title = stringResource(R.string.mipay_kit_tx_deactivated_title),
            description = stringResource(R.string.mipay_kit_tx_deactivated_desc),
            enabled = deactEnabled,
            onEnabledChange = { deactEnabled = it },
            success = deactSuccess,
            onSuccessChange = { deactSuccess = it },
            amountText = deactAmountText,
            onAmountTextChange = { deactAmountText = it },
            amountError = deactAmountError,
            message = deactMessage,
            onMessageChange = { deactMessage = it },
            onTestNow = {
                onTestTxResult(cardKey, buildRule(deactEnabled, deactSuccess, deactAmountText, deactMessage), "onCardDeactived")
            }
        )
        FilledTonalButton(
            onClick = {
                onSaveTxRules(
                    cardKey,
                    buildRule(actEnabled, actSuccess, actAmountText, actMessage),
                    buildRule(deactEnabled, deactSuccess, deactAmountText, deactMessage)
                )
            },
            enabled = !actAmountError && !deactAmountError,
            shape = CircleShape
        ) {
            Text(stringResource(R.string.mipay_kit_tx_save_rules))
        }
    }
}

@Composable
private fun TxResultRuleEditor(
    title: String,
    description: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    success: Boolean,
    onSuccessChange: (Boolean) -> Unit,
    amountText: String,
    onAmountTextChange: (String) -> Unit,
    amountError: Boolean,
    message: String,
    onMessageChange: (String) -> Unit,
    onTestNow: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KitSwitchRow(title = title, description = description, checked = enabled, onCheckedChange = onEnabledChange)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = success,
                onClick = { onSuccessChange(true) },
                label = { Text(stringResource(R.string.mipay_kit_tx_success)) }
            )
            FilterChip(
                selected = !success,
                onClick = { onSuccessChange(false) },
                label = { Text(stringResource(R.string.mipay_kit_tx_failure)) }
            )
            OutlinedButton(onClick = onTestNow, enabled = !amountError, shape = CircleShape) {
                Text(stringResource(R.string.mipay_kit_tx_test_now))
            }
        }
        OutlinedTextField(
            value = amountText,
            onValueChange = onAmountTextChange,
            isError = amountError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            label = { Text(stringResource(R.string.mipay_kit_tx_amount_label)) },
            placeholder = { Text(stringResource(R.string.mipay_kit_tx_amount_placeholder)) },
            supportingText = if (amountError) {
                { Text(stringResource(R.string.mipay_kit_tx_amount_invalid)) }
            } else null,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = message,
            onValueChange = onMessageChange,
            singleLine = true,
            label = { Text(stringResource(R.string.mipay_kit_tx_message_label)) },
            placeholder = { Text(stringResource(R.string.mipay_kit_tx_message_placeholder)) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
