/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.settings.wifi

import android.content.Context
import android.net.wifi.WifiManager
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.preference.Preference
import com.android.settings.R
import com.android.settings.core.BasePreferenceController

class DualWifiSecondarySsidPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    private val wifiManager: WifiManager? = mContext.getSystemService(WifiManager::class.java)

    override fun getAvailabilityStatus(): Int {
        return if (wifiManager?.isStaConcurrencyForMultiInternetSupported == true) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
    }

    @Suppress("DEPRECATION")
    override fun updateState(preference: Preference) {
        super.updateState(preference)
        val dualOn =
            Settings.Global.getInt(
                mContext.contentResolver,
                WifiAccelerationPreferenceController.KEY_DUAL_WIFI,
                0,
            ) == 1
        preference.isEnabled = dualOn
        if (!dualOn) {
            preference.summary =
                mContext.getString(R.string.wifi_acceleration_secondary_ssid_enable_hint)
            return
        }
        val savedSsid =
            Settings.Global.getString(
                    mContext.contentResolver,
                    WifiAccelerationPreferenceController.KEY_DUAL_WIFI_SECONDARY_SSID,
                )
                ?.trim()
                .orEmpty()
        if (savedSsid.isEmpty()) {
            preference.summary =
                mContext.getString(R.string.wifi_acceleration_secondary_ssid_auto)
            return
        }
        val bandLabel = findBestScanMatch(savedSsid, desiredBand = null)?.bandLabel
        preference.summary =
            if (bandLabel != null) "$savedSsid ($bandLabel)" else savedSsid
    }

    override fun handlePreferenceTreeClick(preference: Preference): Boolean {
        if (preference.key != preferenceKey) return false
        showSecondaryNetworkDialog(preference)
        return true
    }

    @Suppress("DEPRECATION")
    private fun showSecondaryNetworkDialog(preference: Preference) {
        val wm = wifiManager ?: return
        val primaryInfo = wm.connectionInfo
        val primarySsid = primaryInfo?.ssid?.unquote().orEmpty()
        val primaryFreq = primaryInfo?.frequency ?: 0
        val desiredBand =
            when {
                primaryFreq in 2400..2500 -> BAND_5
                primaryFreq >= 4900 -> BAND_24
                else -> null
            }

        val candidates =
            try {
                wm.configuredNetworks
                    .orEmpty()
                    .mapNotNull { cfg ->
                        val ssid = cfg.SSID?.unquote().orEmpty()
                        if (ssid.isEmpty() || ssid == primarySsid) null else ssid
                    }
                    .distinct()
                    .map { ssid ->
                        val match = findBestScanMatch(ssid, desiredBand)
                        val anyMatch = match ?: findBestScanMatch(ssid, null)
                        val priority =
                            when {
                                match != null -> 0
                                anyMatch != null -> 1
                                else -> 2
                            }
                        Candidate(
                            ssid = ssid,
                            bssid = (match ?: anyMatch)?.bssid.orEmpty(),
                            label =
                                if (anyMatch != null) "$ssid (${anyMatch.bandLabel})" else ssid,
                            priority = priority,
                        )
                    }
                    .sortedWith(compareBy<Candidate> { it.priority }.thenBy { it.ssid.lowercase() })
            } catch (e: SecurityException) {
                emptyList()
            }

        val entries = mutableListOf<String>()
        val ssids = mutableListOf<String>()
        val bssids = mutableListOf<String>()

        entries.add(mContext.getString(R.string.wifi_acceleration_secondary_ssid_auto))
        ssids.add("")
        bssids.add("")

        for (c in candidates) {
            entries.add(c.label)
            ssids.add(c.ssid)
            bssids.add(c.bssid)
        }

        val currentSsid =
            Settings.Global.getString(
                    mContext.contentResolver,
                    WifiAccelerationPreferenceController.KEY_DUAL_WIFI_SECONDARY_SSID,
                )
                ?.trim()
                .orEmpty()
        val checkedIndex = ssids.indexOf(currentSsid).let { if (it >= 0) it else 0 }

        AlertDialog.Builder(mContext)
            .setTitle(R.string.wifi_acceleration_secondary_ssid_dialog_title)
            .setSingleChoiceItems(entries.toTypedArray(), checkedIndex) { dialog, which ->
                Settings.Global.putString(
                    mContext.contentResolver,
                    WifiAccelerationPreferenceController.KEY_DUAL_WIFI_SECONDARY_SSID,
                    ssids[which],
                )
                Settings.Global.putString(
                    mContext.contentResolver,
                    WifiAccelerationPreferenceController.KEY_DUAL_WIFI_SECONDARY_BSSID,
                    bssids[which],
                )
                dialog.dismiss()
                updateState(preference)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun findBestScanMatch(ssid: String, desiredBand: Int?): ScanMatch? {
        val wm = wifiManager ?: return null
        val best =
            try {
                wm.scanResults
                    ?.asSequence()
                    ?.filter { sr ->
                        val srSsid = sr.SSID?.unquote().orEmpty()
                        val band = bandOf(sr.frequency)
                        srSsid == ssid &&
                            band != null &&
                            (desiredBand == null || band == desiredBand) &&
                            !sr.BSSID.isNullOrEmpty()
                    }
                    ?.maxByOrNull { it.level }
            } catch (e: SecurityException) {
                null
            } ?: return null
        val band = bandOf(best.frequency) ?: return null
        val bandLabel = if (band == BAND_24) "2.4 GHz" else "5 GHz"
        return ScanMatch(best.BSSID, bandLabel)
    }

    private fun bandOf(freq: Int): Int? =
        when {
            freq in 2400..2500 -> BAND_24
            freq >= 4900 -> BAND_5
            else -> null
        }

    private fun String.unquote(): String = trim('"')

    private data class ScanMatch(val bssid: String, val bandLabel: String)

    private data class Candidate(
        val ssid: String,
        val bssid: String,
        val label: String,
        val priority: Int,
    )

    companion object {
        private const val BAND_24 = 1
        private const val BAND_5 = 2
    }
}
