/*
 * SPDX-FileCopyrightText: 2026 ShinkaiProject
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.nfc.accesscard

import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.ContextThemeWrapper
import com.android.settings.R
import com.android.settings.Settings

/**
 * Quick Settings tile that shows the active NFC access card emulation state
 * and opens a quick-switcher dialog to switch cards or restore random UID.
 */
class NfcAccessCardTileService : TileService() {

    override fun onTileAdded() {
        super.onTileAdded()
        updateTile()
    }

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (NfcAdapter.getDefaultAdapter(this) == null) {
            updateTile()
            return
        }
        showCardPickerDialog()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val adapter = NfcAdapter.getDefaultAdapter(this)
        tile.label = getString(R.string.nfc_access_card_tile_label)

        if (adapter == null) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.subtitle = getString(R.string.nfc_access_card_tile_unavailable)
            tile.updateTile()
            return
        }

        val cards = NfcAccessCardStore.loadCards(this)
        val activeCard = NfcAccessCardStore.findActiveCard(cards)
        val activeUid = NfcAccessCardStore.getActiveUid()

        when {
            activeCard != null -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = activeCard.name.ifBlank {
                    NfcAccessCardStore.formatUid(activeCard.uid)
                }
            }
            activeUid.isNotEmpty() -> {
                tile.state = Tile.STATE_ACTIVE
                tile.subtitle = NfcAccessCardStore.formatUid(activeUid)
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.subtitle = getString(R.string.nfc_access_card_tile_off)
            }
        }
        tile.updateTile()
    }

    private fun showCardPickerDialog() {
        val cards = NfcAccessCardStore.loadCards(this)
        val activeCard = NfcAccessCardStore.findActiveCard(cards)
        val activeIndex = if (activeCard != null) {
            cards.indexOfFirst { it.id == activeCard.id }.let { idx -> if (idx >= 0) idx + 1 else 0 }
        } else {
            0
        }

        val items = ArrayList<CharSequence>(cards.size + 1).apply {
            add(getString(R.string.nfc_access_card_tile_off_option))
            cards.forEach { card ->
                val label = card.name.ifBlank { getString(R.string.nfc_access_card_unnamed) }
                add("$label (${NfcAccessCardStore.formatUid(card.uid)})")
            }
        }.toTypedArray()

        val themeContext = ContextThemeWrapper(this, R.style.Theme_Settings)
        val dialog = AlertDialog.Builder(themeContext, R.style.Theme_AlertDialog)
            .setTitle(R.string.nfc_access_card_title)
            .setSingleChoiceItems(items, activeIndex) { dialogInterface, which ->
                if (which == 0) {
                    NfcAccessCardStore.clearActiveEmulation()
                } else {
                    val selected = cards.getOrNull(which - 1)
                    if (selected != null) {
                        NfcAccessCardStore.setActiveEmulation(selected.uid, selected.sak)
                    }
                }
                updateTile()
                NfcAccessCardStore.reapplyNfcAdapter(this) { updateTile() }
                dialogInterface.dismiss()
            }
            .setNeutralButton(R.string.nfc_access_card_tile_manage) { _, _ ->
                unlockAndRun {
                    val intent = Intent(this, Settings.NfcAccessCardActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    val pendingIntent = PendingIntent.getActivity(
                        this,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    startActivityAndCollapse(pendingIntent)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        showDialog(dialog)
    }
}
