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
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.provider.Settings
import com.android.settings.R
import com.android.settings.core.BasePreferenceController

class WifiAccelerationPreferenceController(context: Context, key: String) :
    BasePreferenceController(context, key) {

    override fun getAvailabilityStatus(): Int {
        val wifiManager = mContext.getSystemService(WifiManager::class.java)
        val hasDualSta = wifiManager?.isStaConcurrencyForMultiInternetSupported == true
        val hasCellular =
            mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        return if (hasDualSta || hasCellular) AVAILABLE else UNSUPPORTED_ON_DEVICE
    }

    override fun getSummary(): CharSequence {
        val resolver = mContext.contentResolver
        val dualOn = Settings.Global.getInt(resolver, KEY_DUAL_WIFI, 0) == 1
        val cellOn = Settings.Global.getInt(resolver, KEY_CELLULAR_BOOST, 0) == 1
        val resId =
            when {
                dualOn && cellOn -> R.string.wifi_acceleration_summary_both
                dualOn -> R.string.wifi_acceleration_summary_dual
                cellOn -> R.string.wifi_acceleration_summary_cellular
                else -> R.string.wifi_acceleration_summary_off
            }
        return mContext.getString(resId)
    }

    companion object {
        const val KEY_DUAL_WIFI = "wifi_acceleration_dual_wifi"
        const val KEY_CELLULAR_BOOST = "wifi_acceleration_cellular_boost"
        const val KEY_DUAL_WIFI_SECONDARY_SSID = "wifi_acceleration_dual_wifi_secondary_ssid"
        const val KEY_DUAL_WIFI_SECONDARY_BSSID = "wifi_acceleration_dual_wifi_secondary_bssid"
    }
}
