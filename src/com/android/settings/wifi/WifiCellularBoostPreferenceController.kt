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
import android.provider.Settings
import com.android.settings.R
import com.android.settings.core.TogglePreferenceController

class WifiCellularBoostPreferenceController(context: Context, key: String) :
    TogglePreferenceController(context, key) {

    override fun getAvailabilityStatus(): Int {
        return if (mContext.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
            AVAILABLE
        } else {
            UNSUPPORTED_ON_DEVICE
        }
    }

    override fun isChecked(): Boolean {
        return Settings.Global.getInt(
            mContext.contentResolver,
            WifiAccelerationPreferenceController.KEY_CELLULAR_BOOST,
            0,
        ) == 1
    }

    override fun setChecked(isChecked: Boolean): Boolean {
        val resolver = mContext.contentResolver
        if (isChecked) {
            Settings.Global.putInt(resolver, Settings.Global.MOBILE_DATA_ALWAYS_ON, 1)
        }
        return Settings.Global.putInt(
            resolver,
            WifiAccelerationPreferenceController.KEY_CELLULAR_BOOST,
            if (isChecked) 1 else 0,
        )
    }

    override fun getSliceHighlightMenuRes(): Int = R.string.menu_key_network
}
