package com.akinachan.ecard.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akinachan.ecard.R
import com.akinachan.ecard.mipaykit.runtime.MiPayKitRuntimeSnapshot
import com.akinachan.ecard.mipaykit.ui.MiPayKitDebugCallbacks
import com.akinachan.ecard.mipaykit.ui.MiPayKitDebugTab
import com.akinachan.ecard.model.CardSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SettingsUiState(
    val primaryAid: String = "",
    val nfcEnabled: Boolean = false,
    val routed: Boolean = false,
    val defaultForAid: Boolean = false,
    val preferredService: Boolean = false,
    val isDefaultWallet: Boolean? = null,
    val activeCardSummary: String? = null,
    val hideCardName: Boolean = false,
    val allowLockedTap: Boolean = true,
    val bgNotifEnabled: Boolean = true,
    val notifGranted: Boolean = false,
    val debugEnabled: Boolean = false,
    val animDebugEnabled: Boolean = false,
    val logContent: String = "",
    val statusMessage: String? = null,
    val busy: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    kitState: MiPayKitRuntimeSnapshot,
    cardSummaries: List<CardSummary>,
    back: () -> Unit,
    openDefaultWalletSettings: () -> Unit,
    openNfcSettings: () -> Unit,
    onToggleHideCardName: (Boolean) -> Unit,
    onToggleAllowLockedTap: (Boolean) -> Unit,
    onToggleBgNotif: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleDebug: (Boolean) -> Unit,
    onToggleAnimDebug: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onExportUri: (Uri) -> Unit,
    kitCallbacks: MiPayKitDebugCallbacks
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var confirmingClear by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) onExportUri(uri)
    }
    val hasLog = state.logContent.isNotEmpty()
    val lineCount = remember(state.logContent) {
        if (state.logContent.isEmpty()) 0 else state.logContent.lines().count { it.isNotEmpty() }
    }
    val byteCount = remember(state.logContent) { state.logContent.toByteArray(Charsets.UTF_8).size }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = { Text(stringResource(R.string.settings_title)) },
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
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.settings_tab_general)) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.settings_tab_mipay_kit)) }
                )
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

            if (selectedTab == 0) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {

            SettingsCard {
                Text(stringResource(R.string.settings_hce_section_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        !state.nfcEnabled -> stringResource(R.string.settings_hce_nfc_off)
                        !state.routed -> stringResource(R.string.settings_hce_waiting_aid)
                        state.routed && state.defaultForAid && state.preferredService ->
                            stringResource(R.string.settings_hce_preferred_active, state.primaryAid)
                        state.routed && !state.defaultForAid -> stringResource(R.string.settings_hce_not_default)
                        state.routed && state.defaultForAid ->
                            stringResource(R.string.settings_hce_default_active, state.primaryAid)
                        else -> stringResource(R.string.settings_hce_registered)
                    },
                    color = MaterialTheme.colorScheme.primary
                )
                val cardText = when {
                    state.activeCardSummary == null -> stringResource(R.string.settings_active_card_none)
                    state.hideCardName -> stringResource(R.string.settings_active_card_hidden)
                    else -> state.activeCardSummary
                }
                Text(
                    stringResource(R.string.settings_active_card_label, cardText),
                    style = MaterialTheme.typography.bodySmall
                )
                val routeLine = stringResource(
                    R.string.settings_route_status,
                    stringResource(if (state.defaultForAid) R.string.settings_yes else R.string.settings_no),
                    stringResource(if (state.preferredService) R.string.settings_on else R.string.settings_off)
                ) + (state.isDefaultWallet?.let {
                    stringResource(
                        R.string.settings_default_wallet_suffix,
                        stringResource(if (it) R.string.settings_yes else R.string.settings_no)
                    )
                } ?: "")
                Text(routeLine, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = openDefaultWalletSettings, shape = CircleShape) {
                        Text(stringResource(R.string.settings_action_default_wallet))
                    }
                    TextButton(onClick = openNfcSettings, shape = CircleShape) {
                        Text(stringResource(R.string.settings_action_nfc_toggle))
                    }
                }
            }

            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_privacy_hide_title),
                    description = stringResource(R.string.settings_privacy_hide_desc),
                    checked = state.hideCardName,
                    onCheckedChange = onToggleHideCardName
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(
                    title = stringResource(R.string.settings_allow_locked_tap_title),
                    description = stringResource(R.string.settings_allow_locked_tap_desc),
                    checked = state.allowLockedTap,
                    onCheckedChange = onToggleAllowLockedTap
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(
                    title = stringResource(R.string.settings_bg_notif_title),
                    description = stringResource(R.string.settings_bg_notif_desc),
                    checked = state.bgNotifEnabled,
                    onCheckedChange = onToggleBgNotif
                )
                if (state.bgNotifEnabled && !state.notifGranted) {
                    FilledTonalButton(onClick = onRequestNotificationPermission, shape = CircleShape) {
                        Text(stringResource(R.string.settings_action_enable_notif))
                    }
                }
            }

            SettingsCard {
                SwitchRow(
                    title = stringResource(R.string.settings_apdu_log_title),
                    description = stringResource(R.string.settings_apdu_log_desc),
                    checked = state.debugEnabled,
                    onCheckedChange = onToggleDebug
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SwitchRow(
                    title = stringResource(R.string.settings_anim_debug_title),
                    description = stringResource(R.string.settings_anim_debug_desc),
                    checked = state.animDebugEnabled,
                    onCheckedChange = onToggleAnimDebug
                )
            }

            SettingsCard {
                Text(stringResource(R.string.settings_log_section_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (hasLog) stringResource(R.string.settings_log_summary, lineCount, byteCount)
                    else stringResource(R.string.settings_log_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA).format(Date())
                            exportLauncher.launch("ecard-apdu-log-$stamp.txt")
                        },
                        enabled = hasLog && !state.busy,
                        shape = CircleShape
                    ) { Text(stringResource(R.string.settings_action_export_log)) }
                    OutlinedButton(onClick = onRefresh, enabled = !state.busy, shape = CircleShape) {
                        Text(stringResource(R.string.action_refresh))
                    }
                    TextButton(
                        onClick = { confirmingClear = true },
                        enabled = hasLog && !state.busy,
                        shape = CircleShape,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) { Text(stringResource(R.string.action_clear)) }
                }
                state.statusMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 420.dp)
                ) {
                    val logScroll = rememberScrollState()
                    SelectionContainer {
                        Text(
                            text = if (hasLog) state.logContent else stringResource(R.string.settings_log_placeholder),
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
            } else {
                MiPayKitDebugTab(
                    kitState = kitState,
                    cardSummaries = cardSummaries,
                    hideCardName = state.hideCardName,
                    callbacks = kitCallbacks
                )
            }
        }
    }

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(stringResource(R.string.settings_dialog_clear_log_title)) },
            text = { Text(stringResource(R.string.settings_dialog_clear_log_message)) },
            confirmButton = {
                TextButton(onClick = { confirmingClear = false; onClear() }) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
    Text(
        description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
