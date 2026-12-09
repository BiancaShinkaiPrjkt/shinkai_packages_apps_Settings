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

import android.app.settings.SettingsEnums
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.android.settings.R
import com.android.settings.dashboard.DashboardFragment
import com.android.settings.search.BaseSearchIndexProvider
import com.android.settingslib.search.SearchIndexable

@SearchIndexable
class WifiAccelerationFragment : DashboardFragment() {

    private var observer: ContentObserver? = null

    override fun getMetricsCategory(): Int = SettingsEnums.CONFIGURE_WIFI

    override fun getLogTag(): String = TAG

    override fun getPreferenceScreenResId(): Int = R.xml.wifi_acceleration_settings

    override fun onStart() {
        super.onStart()
        val resolver = context?.contentResolver ?: return
        val contentObserver =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    updatePreferenceStates()
                }
            }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(WifiAccelerationPreferenceController.KEY_DUAL_WIFI),
            false,
            contentObserver,
        )
        resolver.registerContentObserver(
            Settings.Global.getUriFor(
                WifiAccelerationPreferenceController.KEY_DUAL_WIFI_SECONDARY_SSID
            ),
            false,
            contentObserver,
        )
        observer = contentObserver
    }

    override fun onStop() {
        observer?.let { context?.contentResolver?.unregisterContentObserver(it) }
        observer = null
        super.onStop()
    }

    companion object {
        private const val TAG = "WifiAccelerationFrag"

        @JvmField
        val SEARCH_INDEX_DATA_PROVIDER =
            BaseSearchIndexProvider(R.xml.wifi_acceleration_settings)
    }
}
