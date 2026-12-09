/*
 * SPDX-FileCopyrightText: 2026 Bianca Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settings.nfc.accesscard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemProperties
import android.provider.Settings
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
        private const val GLOBAL_ACTIVE_CARD_LABEL = "bianca_nfc_active_card_label"
        private const val PROP_BIANCA_NFC_UID_CMD = "sys.bianca.nfc_uid_cmd"
        private const val DEFAULT_RANDOM_NCI_CMD = "20,02,06,02,33,00,32,01,60"
    }

    private fun launchIntent(): Intent =
        Intent().setClassName(BIANCA_NFCCARD_PKG, BIANCA_NFCCARD_ACTIVITY)

    override fun getAvailabilityStatus(): Int {
        val pm = mContext.packageManager
        val hasNfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC) &&
            pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
        if (!hasNfc) return UNSUPPORTED_ON_DEVICE
        return if (pm.resolveActivity(launchIntent(), 0) != null) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
    }

    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key != preferenceKey) {
            return super.handlePreferenceTreeClick(preference)
        }
        val intent = launchIntent()
        if (mContext.packageManager.resolveActivity(intent, 0) != null) {
            mContext.startActivity(intent)
            return true
        }
        return false
    }

    override fun getSummary(): CharSequence {
        val label = runCatching {
            Settings.Global.getString(mContext.contentResolver, GLOBAL_ACTIVE_CARD_LABEL)
        }.getOrNull()?.trim().orEmpty()
        if (label.isNotEmpty()) {
            return label
        }
        val cmdUid = resolveActiveUidFromCmd()
        if (cmdUid.isNotEmpty()) {
            return cmdUid
        }
        return mContext.getString(R.string.nfc_access_card_default_mode_summary)
    }

    private fun resolveActiveUidFromCmd(): String {
        val cmd = SystemProperties.get(PROP_BIANCA_NFC_UID_CMD, "").trim()
        if (cmd.isEmpty() || cmd == DEFAULT_RANDOM_NCI_CMD) return ""
        val parts = cmd.split(",")
        if (parts.size >= 19 && parts[16] == "33") {
            val uidLen = parts[17].toIntOrNull(16) ?: return ""
            if ((uidLen == 4 || uidLen == 7 || uidLen == 10) && parts.size == 18 + uidLen) {
                return parts.subList(18, parts.size).joinToString(":")
            }
        }
        return ""
    }

    override fun updateState(preference: Preference?) {
        super.updateState(preference)
        refreshSummary(preference)
    }
}
