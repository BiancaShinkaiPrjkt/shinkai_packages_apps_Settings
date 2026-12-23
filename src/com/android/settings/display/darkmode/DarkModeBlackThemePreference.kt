/*
 * Copyright (C) The LineageOS Project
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

package com.android.settings.display.darkmode

import android.content.Context
import android.provider.Settings
import com.android.settings.R
import com.android.settingslib.metadata.PreferenceAvailabilityProvider
import com.android.settingslib.metadata.preferencesapi.Stability
import com.android.settingslib.metadata.SensitivityLevel
import com.android.settingslib.metadata.UI_ONLY_PREFERENCE

class DarkModeBlackThemePreference(dataStore: DarkThemeModeStorage, val isUiOnly: Boolean) :
    DarkModeSelectorPreference(dataStore), PreferenceAvailabilityProvider {

    override val key: String
        get() = KEY

    override val purpose: Int
        get() = R.string.berry_black_theme_purpose

    override val title: Int
        get() = R.string.berry_black_theme_title

    override val summary: Int
        get() = R.string.berry_black_theme_summary

    override fun tags(context: Context): Array<String> {
        if (isUiOnly) {
            return arrayOf(UI_ONLY_PREFERENCE)
        }
        return super.tags(context)
    }

    override fun getIndexableTitle(context: Context): CharSequence? =
        context.getText(R.string.berry_black_theme_title)

    override val sensitivityLevel: Int
        get() = SensitivityLevel.NO_SENSITIVITY

    override val availabilityDescription =
        "The black theme overlay package must be installed."

    override fun getAvailabilityStability() = Stability.STABLE_UNTIL_APK_UPDATE

    override fun isAvailable(context: Context): Boolean {
        return try {
            context.packageManager.getPackageInfo(
                "org.lineageos.overlay.customization.blacktheme",
                0,
            )
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val KEY = Settings.Secure.BERRY_BLACK_THEME
    }
}
