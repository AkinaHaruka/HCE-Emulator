package com.akinachan.ecard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import com.akinachan.ecard.mipay.MiPayHceEnhanceProvider
import com.akinachan.ecard.model.FileKind
import com.akinachan.ecard.model.HceCard
import com.akinachan.ecard.ui.components.HceCardFace

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCardScreen(
    enabled: Boolean,
    supported: Boolean,
    reading: Boolean,
    saving: Boolean,
    progress: String,
    card: HceCard?,
    cardName: String,
    onCardNameChange: (String) -> Unit,
    cardAts: String,
    onCardAtsChange: (String) -> Unit,
    hideCardName: Boolean,
    emptyBinaryPaths: Set<String>,
    error: String?,
    isReplaceMode: Boolean = false,
    back: () -> Unit,
    settings: () -> Unit,
    retry: () -> Unit,
    save: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = { Text(stringResource(if (isReplaceMode) R.string.replace_card_title else R.string.add_card_title)) },
                navigationIcon = {
                    TextButton(onClick = back, shape = CircleShape) {
                        Text(stringResource(R.string.action_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                stringResource(
                    when {
                        card != null -> R.string.add_card_heading_success
                        isReplaceMode -> R.string.replace_card_heading_reading
                        else -> R.string.add_card_heading_reading
                    }
                ),
                style = MaterialTheme.typography.headlineMedium
            )
            if (card == null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text("NFC", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
                        if (reading) CircularProgressIndicator()
                        Text(
                            when {
                                !supported -> stringResource(R.string.add_card_nfc_unsupported)
                                !enabled -> stringResource(R.string.add_card_nfc_disabled)
                                else -> progress
                            }
                        )
                        Text(stringResource(R.string.add_card_tap_instruction), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (supported && !enabled) {
                    FilledTonalButton(onClick = settings, shape = CircleShape) {
                        Text(stringResource(R.string.action_open_nfc_settings))
                    }
                }
                Text(stringResource(R.string.add_card_readonly_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                HceCardFace(card.copy(displayName = cardName), hideCardName = hideCardName)
                val atsError = cardAts.isNotBlank() && MiPayHceEnhanceProvider.normalizeAts(cardAts) == null
                OutlinedTextField(
                    value = cardName,
                    onValueChange = onCardNameChange,
                    singleLine = true,
                    enabled = !saving,
                    label = { Text(stringResource(R.string.card_name_label)) },
                    placeholder = { Text(stringResource(R.string.card_name_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = cardAts,
                    onValueChange = onCardAtsChange,
                    singleLine = true,
                    enabled = !saving,
                    isError = atsError,
                    label = { Text(stringResource(R.string.card_ats_label)) },
                    placeholder = { Text(stringResource(R.string.card_ats_placeholder)) },
                    supportingText = {
                        Text(
                            stringResource(
                                if (atsError) R.string.card_ats_invalid else R.string.card_ats_hint
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(
                        R.string.add_card_files_read,
                        card.files.count { it.available && it.kind != FileKind.DIRECTORY && it.path !in emptyBinaryPaths }
                    ),
                    style = MaterialTheme.typography.bodyLarge
                )
                if (emptyBinaryPaths.isNotEmpty()) {
                    Text(
                        stringResource(
                            R.string.add_card_empty_files_note,
                            emptyBinaryPaths.joinToString("、") { it.substringAfterLast(':') }
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (card.unavailable.isNotEmpty()) {
                    Text(stringResource(R.string.add_card_incomplete_warning), color = MaterialTheme.colorScheme.error)
                    Text(
                        card.unavailable.joinToString("\n") { "${it.path} · %04X".format(it.readStatus) },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (card.files.any { it.readStatus == 0x6281 }) {
                    Text(stringResource(R.string.add_card_warning_6281), color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = save,
                    enabled = !saving && !atsError,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stringResource(
                            when {
                                saving -> R.string.add_card_saving
                                isReplaceMode && card.unavailable.isEmpty() -> R.string.replace_card_save
                                isReplaceMode -> R.string.replace_card_save_partial
                                card.unavailable.isEmpty() -> R.string.add_card_save
                                else -> R.string.add_card_save_partial
                            }
                        )
                    )
                }
                TextButton(onClick = retry, enabled = !saving, shape = CircleShape) {
                    Text(stringResource(R.string.add_card_retry))
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
