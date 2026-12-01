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
import com.android.settings.R
import com.android.settings.core.TogglePreferenceController

class DualWifiPreferenceController(context: Context, key: String) :
    TogglePreferenceController(context, key) {

    private val wifiManager: WifiManager? = mContext.getSystemService(WifiManager::class.java)

    override fun getAvailabilityStatus(): Int {
        return if (wifiManager?.isStaConcurrencyForMultiInternetSupported == true) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
    }

    override fun isChecked(): Boolean {
        return Settings.Global.getInt(
            mContext.contentResolver,
            WifiAccelerationPreferenceController.KEY_DUAL_WIFI,
            0,
        ) == 1
    }

    override fun setChecked(isChecked: Boolean): Boolean {
        val wm = wifiManager ?: return false
        val mode =
            if (isChecked) {
                WifiManager.WIFI_MULTI_INTERNET_MODE_MULTI_AP
            } else {
                WifiManager.WIFI_MULTI_INTERNET_MODE_DISABLED
            }
        if (!wm.setStaConcurrencyForMultiInternetMode(mode)) {
            return false
        }
        return Settings.Global.putInt(
            mContext.contentResolver,
            WifiAccelerationPreferenceController.KEY_DUAL_WIFI,
            if (isChecked) 1 else 0,
        )
    }

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_network
}
