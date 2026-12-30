package com.akinachan.ecard.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akinachan.ecard.R
import com.akinachan.ecard.hce.HceTapState
import com.akinachan.ecard.mipay.MiPayHceEnhanceProvider
import com.akinachan.ecard.model.CardWallet
import com.akinachan.ecard.model.HceCard
import com.akinachan.ecard.ui.components.WalletCardStage
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    wallet: CardWallet,
    busy: Boolean,
    hideCardName: Boolean,
    error: String?,
    add: () -> Unit,
    openSettings: () -> Unit,
    selectCard: (String) -> Unit,
    renameCard: (String, String) -> Unit,
    updateCardAts: (String, String) -> Unit,
    replaceCard: (String) -> Unit,
    deleteCard: (String) -> Unit,
    clearAllData: () -> Unit,
    resetArtwork: (String) -> Unit,
    chooseArtwork: (String, Uri) -> Unit
) {
    val context = LocalContext.current
    val defaultCard = wallet.activeCard
    var focusedCardId by rememberSaveable { mutableStateOf<String?>(null) }
    var menuCardId by remember { mutableStateOf<String?>(null) }
    var artworkTargetId by remember { mutableStateOf<String?>(null) }
    var renamingCard by remember { mutableStateOf<HceCard?>(null) }
    var renameText by remember { mutableStateOf("") }
    var editingAtsCard by remember { mutableStateOf<HceCard?>(null) }
    var atsText by remember { mutableStateOf("") }
    var deletingCard by remember { mutableStateOf<HceCard?>(null) }
    var clearingAll by remember { mutableStateOf(false) }

    val focusedCard = focusedCardId?.let { id -> wallet.cards.find { it.id == id } }
    LaunchedEffect(focusedCardId, wallet.cards) {
        if (focusedCardId != null && wallet.cards.none { it.id == focusedCardId }) {
            focusedCardId = null
        }
    }
    LaunchedEffect(focusedCard?.id) {
        HceTapState.overrideCardId = focusedCard?.id
    }
    DisposableEffect(Unit) {
        onDispose { HceTapState.overrideCardId = null }
    }
    BackHandler(enabled = focusedCard != null) {
        focusedCardId = null
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val targetId = artworkTargetId
        artworkTargetId = null
        if (uri != null && targetId != null) chooseArtwork(targetId, uri)
    }

    val tapEvent by HceTapState.tapEvents.collectAsState()
    var showTapSuccess by remember { mutableStateOf(false) }
    var lastHandledTapSequence by remember { mutableStateOf(0L) }
    LaunchedEffect(focusedCardId) {
        if (focusedCardId == null) showTapSuccess = false
    }
    LaunchedEffect(tapEvent.sequence, defaultCard?.id) {
        if (tapEvent.sequence <= 0L || tapEvent.sequence == lastHandledTapSequence) return@LaunchedEffect
        val nowMs = System.nanoTime() / 1_000_000L
        val elapsed = nowMs - tapEvent.triggeredAtMs
        if (elapsed !in 0L..1_500L) {
            lastHandledTapSequence = tapEvent.sequence
            return@LaunchedEffect
        }
        val targetId = focusedCard?.id ?: defaultCard?.id ?: wallet.cards.firstOrNull()?.id
            ?: return@LaunchedEffect
        lastHandledTapSequence = tapEvent.sequence
        val enteringTapMode = focusedCardId == null
        if (enteringTapMode) {
            menuCardId = null
            focusedCardId = targetId
            delay(160L)
        }
        showTapSuccess = true
        delay(1800L)
        showTapSuccess = false
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                title = { Text(stringResource(R.string.home_title), fontWeight = FontWeight.Medium) },
                actions = {
                    TextButton(onClick = openSettings, shape = CircleShape) {
                        Text(stringResource(R.string.action_settings))
                    }
                }
            )
        },
        floatingActionButton = {
            if (wallet.cards.isNotEmpty() && focusedCard == null) {
                ExtendedFloatingActionButton(
                    onClick = { if (!busy) add() },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp)
                ) {
                    Text(stringResource(R.string.home_fab_add_card), fontWeight = FontWeight.Medium)
                }
            }
        }
    ) { padding ->
        if (wallet.cards.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
                OutlinedCard(
                    onClick = add,
                    enabled = !busy && error == null,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().aspectRatio(1.586f)
                ) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("＋", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.home_empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    stringResource(R.string.home_empty_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { clearingAll = true }, enabled = !busy) {
                        Text(stringResource(R.string.home_action_clear_local))
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                WalletCardStage(
                    cards = wallet.cards,
                    defaultId = defaultCard?.id,
                    focusedCardId = focusedCard?.id,
                    menuCardId = menuCardId,
                    hideCardName = hideCardName,
                    showTapSuccess = showTapSuccess,
                    tapEventKey = tapEvent.sequence,
                    error = error,
                    onCardClick = { card ->
                        menuCardId = null
                        focusedCardId = card.id
                    },
                    onCardLongClick = { card -> menuCardId = card.id },
                    onDismissMenu = { menuCardId = null },
                    onExitTapMode = { focusedCardId = null },
                    cardMenu = { target, expanded, onDismiss ->
                        val isDefault = target.id == defaultCard?.id
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = onDismiss,
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_action_rename_card)) },
                                onClick = {
                                    onDismiss()
                                    renamingCard = target
                                    renameText = target.displayName
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_action_change_artwork)) },
                                onClick = {
                                    onDismiss()
                                    artworkTargetId = target.id
                                    picker.launch("image/*")
                                }
                            )
                            if (target.artwork != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.home_action_reset_artwork)) },
                                    onClick = {
                                        onDismiss()
                                        resetArtwork(target.id)
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (isDefault) R.string.home_action_already_default
                                            else R.string.home_action_set_default
                                        )
                                    )
                                },
                                enabled = !isDefault,
                                onClick = {
                                    onDismiss()
                                    selectCard(target.id)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_action_copy_uid, target.uid)) },
                                onClick = {
                                    onDismiss()
                                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                                    clipboard?.setPrimaryClip(ClipData.newPlainText("UID", target.uid))
                                    Toast.makeText(context, R.string.home_uid_copied, Toast.LENGTH_SHORT).show()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_action_edit_ats)) },
                                onClick = {
                                    onDismiss()
                                    editingAtsCard = target
                                    atsText = target.ats
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_action_replace_card)) },
                                onClick = {
                                    onDismiss()
                                    replaceCard(target.id)
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(R.string.action_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    onDismiss()
                                    deletingCard = target
                                }
                            )
                        }
                    }
                )
                if (busy) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    )
                }
            }
        }
    }

    renamingCard?.let { target ->
        AlertDialog(
            onDismissRequest = { renamingCard = null },
            title = { Text(stringResource(R.string.home_dialog_rename_title)) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.card_name_label)) },
                    placeholder = { Text(stringResource(R.string.card_name_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameText.isNotBlank(),
                    onClick = {
                        renameCard(target.id, renameText.trim())
                        renamingCard = null
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingCard = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    editingAtsCard?.let { target ->
        val atsInvalid = atsText.isNotBlank() && MiPayHceEnhanceProvider.normalizeAts(atsText) == null
        AlertDialog(
            onDismissRequest = { editingAtsCard = null },
            title = { Text(stringResource(R.string.home_dialog_ats_title)) },
            text = {
                OutlinedTextField(
                    value = atsText,
                    onValueChange = { atsText = it },
                    singleLine = true,
                    isError = atsInvalid,
                    label = { Text(stringResource(R.string.card_ats_label)) },
                    placeholder = { Text(stringResource(R.string.card_ats_placeholder)) },
                    supportingText = {
                        Text(
                            stringResource(
                                if (atsInvalid) R.string.card_ats_invalid else R.string.card_ats_hint
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !atsInvalid,
                    onClick = {
                        val normalized = if (atsText.isBlank()) {
                            ""
                        } else {
                            MiPayHceEnhanceProvider.normalizeAts(atsText).orEmpty()
                        }
                        updateCardAts(target.id, normalized)
                        editingAtsCard = null
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingAtsCard = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    deletingCard?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingCard = null },
            title = { Text(stringResource(R.string.home_dialog_delete_title)) },
            text = {
                Text(
                    if (hideCardName) stringResource(R.string.home_dialog_delete_message_hidden)
                    else stringResource(R.string.home_dialog_delete_message, target.displayName)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteCard(target.id)
                        deletingCard = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCard = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (clearingAll) {
        AlertDialog(
            onDismissRequest = { clearingAll = false },
            title = { Text(stringResource(R.string.home_dialog_clear_all_title)) },
            text = { Text(stringResource(R.string.home_dialog_clear_all_message)) },
            confirmButton = {
                TextButton(
                    onClick = { clearAllData(); clearingAll = false },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { clearingAll = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
