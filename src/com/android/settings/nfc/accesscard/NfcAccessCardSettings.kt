/*
 * SPDX-FileCopyrightText: 2026 ShinkaiProject
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.nfc.accesscard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.NfcA
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contactless
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.internal.logging.nano.MetricsProto.MetricsEvent
import com.android.settings.R
import com.android.settings.SettingsPreferenceFragment
import com.android.settings.security.applock.ExpressiveAnimatedVisibility
import com.android.settings.security.applock.ExpressiveTheme
import com.android.settings.security.applock.expressiveButtonShapes
import com.android.settingslib.spa.framework.theme.SettingsSpace

private val SAK_OPTIONS = listOf(
    "" to "Default",
    "08" to "08 (MIFARE Classic 1K)",
    "18" to "18 (MIFARE Classic 4K)",
    "20" to "20 (ISO-DEP / DESFire)",
    "00" to "00 (Ultralight / NTAG)",
)

class NfcAccessCardSettings : SettingsPreferenceFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().title = getString(R.string.nfc_access_card_title)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setContent {
            ExpressiveTheme {
                NfcAccessCardScreen(
                    onReapplyNfc = { onFinished ->
                        NfcAccessCardStore.reapplyNfcAdapter(requireContext(), onFinished)
                    },
                )
            }
        }
    }

    override fun getMetricsCategory(): Int = MetricsEvent.VIEW_UNKNOWN
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NfcAccessCardScreen(
    onReapplyNfc: (onFinished: () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val nfcAdapter = remember(context) { NfcAdapter.getDefaultAdapter(context) }

    var isNfcEnabled by remember { mutableStateOf(nfcAdapter?.isEnabled == true) }
    var cards by remember { mutableStateOf(NfcAccessCardStore.loadCards(context)) }
    var activeUid by remember { mutableStateOf(NfcAccessCardStore.getActiveUid()) }
    var activeSak by remember { mutableStateOf(NfcAccessCardStore.getActiveSak()) }
    var isApplying by remember { mutableStateOf(false) }

    var showScanDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var pendingSaveUid by remember { mutableStateOf("") }
    var pendingSaveSak by remember { mutableStateOf("") }
    var pendingSaveAtqa by remember { mutableStateOf("") }
    var cardToDelete by remember { mutableStateOf<NfcAccessCard?>(null) }

    DisposableEffect(context, nfcAdapter) {
        isNfcEnabled = nfcAdapter?.isEnabled == true
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) {
                    val state = intent.getIntExtra(
                        NfcAdapter.EXTRA_ADAPTER_STATE,
                        NfcAdapter.STATE_OFF,
                    )
                    isNfcEnabled = state == NfcAdapter.STATE_ON || state == NfcAdapter.STATE_TURNING_ON
                    if (state == NfcAdapter.STATE_ON) {
                        isNfcEnabled = true
                    } else if (state == NfcAdapter.STATE_OFF) {
                        isNfcEnabled = false
                    }
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED))
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    fun refreshState() {
        cards = NfcAccessCardStore.loadCards(context)
        activeUid = NfcAccessCardStore.getActiveUid()
        activeSak = NfcAccessCardStore.getActiveSak()
    }

    fun activateCard(uid: String, sak: String) {
        NfcAccessCardStore.setActiveEmulation(uid, sak)
        refreshState()
        NfcAccessCardStore.notifyTileChanged(context)
        if (nfcAdapter?.isEnabled == true) {
            isApplying = true
            onReapplyNfc {
                isApplying = false
                NfcAccessCardStore.notifyTileChanged(context)
            }
        }
    }

    fun stopEmulation() {
        NfcAccessCardStore.clearActiveEmulation()
        refreshState()
        NfcAccessCardStore.notifyTileChanged(context)
        if (nfcAdapter?.isEnabled == true) {
            isApplying = true
            onReapplyNfc {
                isApplying = false
                NfcAccessCardStore.notifyTileChanged(context)
            }
        }
    }

    val activeCard = remember(cards, activeUid, activeSak) {
        if (activeUid.isEmpty()) null
        else cards.firstOrNull { it.uid == activeUid && it.sak == activeSak }
            ?: cards.firstOrNull { it.uid == activeUid }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = SettingsSpace.medium16,
            vertical = SettingsSpace.small8,
        ),
        verticalArrangement = Arrangement.spacedBy(SettingsSpace.medium16),
    ) {
        // 1. Hero banner card
        item(key = "hero") {
            HeroBannerCard()
        }

        // 2. Conditional NFC is turned off card
        item(key = "nfc_off") {
            ExpressiveAnimatedVisibility(visible = !isNfcEnabled) {
                NfcDisabledCard(
                    onEnableClick = { nfcAdapter?.enable() },
                )
            }
        }

        // 3. Active emulation card
        item(key = "active") {
            ActiveEmulationCard(
                activeUid = activeUid,
                activeSak = activeSak,
                activeCard = activeCard,
                isApplying = isApplying,
                onStopEmulation = ::stopEmulation,
            )
        }

        // 4. Side-by-side Scan card & + Add manual
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsSpace.small8),
            ) {
                FilledTonalButton(
                    onClick = { showScanDialog = true },
                    enabled = isNfcEnabled && !isApplying,
                    modifier = Modifier.weight(1f),
                    shapes = expressiveButtonShapes(),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.nfc_access_card_scan),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = {
                        pendingSaveUid = ""
                        pendingSaveSak = ""
                        pendingSaveAtqa = ""
                        showSaveDialog = true
                    },
                    enabled = !isApplying,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.nfc_access_card_add_manual),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 4b. Show in launcher app drawer toggle
        item(key = "show_in_launcher") {
            var showInLauncher by remember {
                mutableStateOf(NfcAccessCardStore.isLauncherIconEnabled(context))
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val next = !showInLauncher
                            showInLauncher = next
                            NfcAccessCardStore.setLauncherIconEnabled(context, next)
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.nfc_access_card_show_in_launcher),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.nfc_access_card_show_in_launcher_summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = showInLauncher,
                        onCheckedChange = { checked ->
                            showInLauncher = checked
                            NfcAccessCardStore.setLauncherIconEnabled(context, checked)
                        },
                    )
                }
            }
        }

        // 5. Saved cards card
        item(key = "saved_header") {
            SavedCardsCard(
                cards = cards,
                activeUid = activeUid,
                activeSak = activeSak,
                isApplying = isApplying,
                onSelectCard = { card -> activateCard(card.uid, card.sak) },
                onRequestDelete = { card -> cardToDelete = card },
            )
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(SettingsSpace.medium16))
        }
    }

    if (showScanDialog) {
        ScanCardDialog(
            nfcAdapter = nfcAdapter,
            onDismiss = { showScanDialog = false },
            onTagCaptured = { uid, sak, atqa ->
                showScanDialog = false
                pendingSaveUid = uid
                pendingSaveSak = sak
                pendingSaveAtqa = atqa
                showSaveDialog = true
            },
        )
    }

    if (showSaveDialog) {
        SaveCardDialog(
            initialUid = pendingSaveUid,
            initialSak = pendingSaveSak,
            atqa = pendingSaveAtqa,
            onDismiss = { showSaveDialog = false },
            onSave = { name, uid, sak, atqa ->
                val newCard = NfcAccessCard(
                    name = name.trim(),
                    uid = NfcAccessCardStore.normalizeHex(uid),
                    sak = NfcAccessCardStore.normalizeHex(sak),
                    atqa = NfcAccessCardStore.normalizeHex(atqa),
                )
                NfcAccessCardStore.addCard(context, newCard)
                showSaveDialog = false
                refreshState()
            },
        )
    }

    cardToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { cardToDelete = null },
            title = { Text(stringResource(R.string.nfc_access_card_delete_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.nfc_access_card_delete_message,
                        target.name.ifBlank { NfcAccessCardStore.formatUid(target.uid) },
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val wasActive = target.uid == activeUid &&
                            (target.sak == activeSak || activeSak.isEmpty())
                        NfcAccessCardStore.deleteCard(context, target.id)
                        cardToDelete = null
                        if (wasActive) {
                            stopEmulation()
                        } else {
                            refreshState()
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(stringResource(R.string.nfc_access_card_delete_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { cardToDelete = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun HeroBannerCard() {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_nfc),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nfc_access_card_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.nfc_access_card_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NfcDisabledCard(onEnableClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Nfc,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.nfc_access_card_nfc_off_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = stringResource(R.string.nfc_access_card_nfc_off_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                    )
                }
            }
            Button(
                onClick = onEnableClick,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                shapes = expressiveButtonShapes(),
            ) {
                Text(stringResource(R.string.nfc_access_card_enable_nfc))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ActiveEmulationCard(
    activeUid: String,
    activeSak: String,
    activeCard: NfcAccessCard?,
    isApplying: Boolean,
    onStopEmulation: () -> Unit,
) {
    val isActive = activeUid.isNotEmpty()
    val cardContainer by animateColorAsState(
        targetValue = if (isActive) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "activeCardContainer",
    )
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = cardContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.nfc_access_card_active_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                ExpressiveAnimatedVisibility(visible = isApplying) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LoadingIndicator(modifier = Modifier.size(16.dp))
                        Text(
                            text = stringResource(R.string.nfc_access_card_applying),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = isActive,
                transitionSpec = {
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()) togetherWith
                        fadeOut(MaterialTheme.motionScheme.fastEffectsSpec())
                },
                label = "activeEmulationState",
            ) { emulatingStatic ->
                if (!emulatingStatic) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Contactless,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.nfc_access_card_default_mode_summary),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = stringResource(R.string.nfc_access_card_default_mode_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeCard?.name?.takeIf { it.isNotBlank() }
                                        ?: stringResource(R.string.nfc_access_card_custom_uid),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = buildString {
                                        append("UID: ${NfcAccessCardStore.formatUid(activeUid)}")
                                        if (activeSak.isNotEmpty()) {
                                            append("  •  SAK: $activeSak")
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onStopEmulation,
                            enabled = !isApplying,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.nfc_access_card_stop_emulation))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SavedCardsCard(
    cards: List<NfcAccessCard>,
    activeUid: String,
    activeSak: String,
    isApplying: Boolean,
    onSelectCard: (NfcAccessCard) -> Unit,
    onRequestDelete: (NfcAccessCard) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
                .padding(vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.nfc_access_card_saved_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))

            if (cards.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CreditCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp),
                    )
                    Text(
                        text = stringResource(R.string.nfc_access_card_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.nfc_access_card_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                cards.forEachIndexed { index, card ->
                    val isSelected = card.uid == activeUid &&
                        (card.sak == activeSak || activeSak.isEmpty())
                    SavedCardRow(
                        card = card,
                        isSelected = isSelected,
                        enabled = !isApplying,
                        onClick = { onSelectCard(card) },
                        onDeleteClick = { onRequestDelete(card) },
                    )
                    if (index < cards.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SavedCardRow(
    card: NfcAccessCard,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val badgeBg by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "savedRowBadgeBg",
    )
    val badgeTint by animateColorAsState(
        targetValue = if (isSelected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "savedRowBadgeTint",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.CreditCard,
                contentDescription = null,
                tint = badgeTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = card.name.ifBlank { stringResource(R.string.nfc_access_card_unnamed) },
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(NfcAccessCardStore.formatUid(card.uid))
                    if (card.sak.isNotEmpty()) append(" • SAK ${card.sak}")
                    if (card.atqa.isNotEmpty()) append(" • ATQA ${card.atqa}")
                },
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AnimatedVisibility(
            visible = isSelected,
            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                scaleOut(MaterialTheme.motionScheme.fastSpatialSpec()),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(18.dp),
            )
        }
        IconButton(
            onClick = onDeleteClick,
            enabled = enabled,
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = stringResource(R.string.nfc_access_card_delete_confirm),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScanCardDialog(
    nfcAdapter: NfcAdapter?,
    onDismiss: () -> Unit,
    onTagCaptured: (uid: String, sak: String, atqa: String) -> Unit,
) {
    val context = LocalContext.current
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    DisposableEffect(nfcAdapter, context) {
        val activity = context as? android.app.Activity
        val callback = NfcAdapter.ReaderCallback { tag: Tag? ->
            if (tag == null) return@ReaderCallback
            val uid = NfcAccessCardStore.bytesToHex(tag.id)
            if (!NfcAccessCardStore.isValidUid(uid)) return@ReaderCallback
            val nfcA = NfcA.get(tag)
            val sak = nfcA?.let { "%02X".format(it.sak.toInt() and 0xFF) }.orEmpty()
            val atqa = NfcAccessCardStore.bytesToHex(nfcA?.atqa)
            mainHandler.post {
                if (activity != null) {
                    runCatching { nfcAdapter?.disableReaderMode(activity) }
                }
                onTagCaptured(uid, sak, atqa)
            }
        }
        if (activity != null && nfcAdapter != null) {
            nfcAdapter.enableReaderMode(
                activity,
                callback,
                NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
                null,
            )
        }
        onDispose {
            if (activity != null && nfcAdapter != null) {
                runCatching { nfcAdapter.disableReaderMode(activity) }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Sensors,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        },
        title = { Text(stringResource(R.string.nfc_access_card_scan_title)) },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.nfc_access_card_scan_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ContainedLoadingIndicator()
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = expressiveButtonShapes()) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SaveCardDialog(
    initialUid: String,
    initialSak: String,
    atqa: String,
    onDismiss: () -> Unit,
    onSave: (name: String, uid: String, sak: String, atqa: String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var uidInput by remember(initialUid) {
        mutableStateOf(
            if (initialUid.isNotEmpty()) NfcAccessCardStore.formatUid(initialUid) else ""
        )
    }
    var selectedSak by remember(initialSak) {
        mutableStateOf(
            if (SAK_OPTIONS.any { it.first == initialSak }) initialSak else initialSak
        )
    }

    val isUidValid = NfcAccessCardStore.isValidUid(uidInput)
    val isSakValid = NfcAccessCardStore.isValidSak(selectedSak)
    val canSave = name.isNotBlank() && isUidValid && isSakValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (initialUid.isNotEmpty()) R.string.nfc_access_card_save_scanned_title
                    else R.string.nfc_access_card_add_manual_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.nfc_access_card_name_label)) },
                    placeholder = { Text(stringResource(R.string.nfc_access_card_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = uidInput,
                    onValueChange = { uidInput = it },
                    label = { Text(stringResource(R.string.nfc_access_card_uid_label)) },
                    placeholder = { Text("04:A1:B2:C3") },
                    isError = uidInput.isNotEmpty() && !isUidValid,
                    supportingText = {
                        Text(stringResource(R.string.nfc_access_card_uid_hint))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.nfc_access_card_sak_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SAK_OPTIONS.forEach { (value, label) ->
                        FilterChip(
                            selected = selectedSak == value,
                            onClick = { selectedSak = value },
                            label = { Text(label) },
                        )
                    }
                }
                if (atqa.isNotEmpty()) {
                    Text(
                        text = "ATQA: $atqa",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, uidInput, selectedSak, atqa) },
                enabled = canSave,
                shapes = expressiveButtonShapes(),
            ) {
                Text(stringResource(R.string.nfc_access_card_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = expressiveButtonShapes()) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
