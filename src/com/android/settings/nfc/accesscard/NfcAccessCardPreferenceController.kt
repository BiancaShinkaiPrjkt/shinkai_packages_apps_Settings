/*
 * SPDX-FileCopyrightText: 2026 ShinkaiProject
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.nfc.accesscard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemProperties
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.core.BasePreferenceController

class NfcAccessCardPreferenceController(
    context: Context,
    preferenceKey: String,
) : BasePreferenceController(context, preferenceKey) {

    companion object {
        private const val BIANCA_NFCCARD_PKG = "com.bianca.nfccard"
        private const val BIANCA_NFCCARD_ACTIVITY = "com.bianca.nfccard.NfcCardActivity"
        private const val PROP_BIANCA_NFC_UID_CMD = "sys.bianca.nfc_uid_cmd"
        private const val DEFAULT_RANDOM_NCI_CMD = "20,02,06,02,33,00,32,01,60"
    }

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

    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key != preferenceKey) {
            return super.handlePreferenceTreeClick(preference)
        }
        val intent = Intent().setClassName(BIANCA_NFCCARD_PKG, BIANCA_NFCCARD_ACTIVITY)
        if (mContext.packageManager.resolveActivity(intent, 0) != null) {
            mContext.startActivity(intent)
            return true
        }
        return super.handlePreferenceTreeClick(preference)
    }

    override fun getSummary(): CharSequence {
        val activeUid = resolveActiveUid()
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

    private fun resolveActiveUid(): String {
        val snxxxUid = NfcAccessCardStore.getActiveUid()
        if (snxxxUid.isNotEmpty()) return snxxxUid
        val cmd = SystemProperties.get(PROP_BIANCA_NFC_UID_CMD, "").trim()
        if (cmd.isEmpty() || cmd == DEFAULT_RANDOM_NCI_CMD) return ""
        val parts = cmd.split(",")
        // Static UID NCI command ends with ...,33,<uidLen>,<uidBytes...>
        if (parts.size >= 19 && parts[16] == "33") {
            val uidLen = parts[17].toIntOrNull(16) ?: return ""
            if ((uidLen == 4 || uidLen == 7 || uidLen == 10) && parts.size == 18 + uidLen) {
                return parts.subList(18, parts.size).joinToString("")
            }
        }
        return ""
    }

    override fun updateState(preference: Preference?) {
        super.updateState(preference)
        refreshSummary(preference)
    }
}
