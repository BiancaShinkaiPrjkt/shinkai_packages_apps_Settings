/*
 * SPDX-FileCopyrightText: 2026 ShinkaiProject
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.nfc.accesscard

import android.content.Context
import android.content.pm.PackageManager
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.core.BasePreferenceController

class NfcAccessCardPreferenceController(
    context: Context,
    preferenceKey: String,
) : BasePreferenceController(context, preferenceKey) {

    override fun getAvailabilityStatus(): Int {
        val pm = mContext.packageManager
        return if (
            pm.hasSystemFeature(PackageManager.FEATURE_NFC) &&
            pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
        ) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
    }

    override fun getSummary(): CharSequence {
        val activeUid = NfcAccessCardStore.getActiveUid()
        if (activeUid.isEmpty()) {
            return mContext.getString(R.string.nfc_access_card_default_mode_summary)
        }
        val formattedUid = NfcAccessCardStore.formatUid(activeUid)
        val cards = NfcAccessCardStore.loadCards(mContext)
        val activeCard = NfcAccessCardStore.findActiveCard(cards)
        return if (activeCard != null && activeCard.name.isNotBlank()) {
            "${activeCard.name} ($formattedUid)"
        } else {
            formattedUid
        }
    }

    override fun updateState(preference: Preference?) {
        super.updateState(preference)
        refreshSummary(preference)
    }
}
