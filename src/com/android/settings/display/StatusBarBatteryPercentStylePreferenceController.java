/*
 * Copyright (C) 2026 Bianca Project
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

package com.android.settings.display;

import static android.provider.Settings.System.SHOW_BATTERY_PERCENT;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.Utils;
import com.android.settings.core.BasePreferenceController;

public class StatusBarBatteryPercentStylePreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener {

    public static final String KEY_STYLE = "status_bar_battery_percent_style";
    public static final String KEY_LAST_STYLE = "status_bar_battery_percent_last_style";
    public static final int STYLE_INSIDE = 0;
    public static final int STYLE_HIDDEN = 4;

    public StatusBarBatteryPercentStylePreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    @Override
    public int getAvailabilityStatus() {
        if (!Utils.isBatteryPresent(mContext)) {
            return CONDITIONALLY_UNAVAILABLE;
        }
        return mContext.getResources().getBoolean(
                com.android.internal.R.bool.config_battery_percentage_setting_available)
                ? AVAILABLE
                : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void updateState(Preference preference) {
        if (!(preference instanceof ListPreference)) {
            return;
        }
        final ListPreference listPref = (ListPreference) preference;
        final ContentResolver cr = mContext.getContentResolver();
        final int defaultShow = mContext.getResources().getBoolean(
                com.android.internal.R.bool.config_defaultBatteryPercentageSetting) ? 1 : 0;
        final boolean showPercent = Settings.System.getInt(cr, SHOW_BATTERY_PERCENT, defaultShow) != 0;
        int style;
        if (!showPercent) {
            style = STYLE_HIDDEN;
        } else {
            style = Settings.System.getInt(cr, KEY_STYLE, STYLE_INSIDE);
            if (style < STYLE_INSIDE || style >= STYLE_HIDDEN) {
                style = sanitizeVisibleStyle(
                        Settings.System.getInt(cr, KEY_LAST_STYLE, STYLE_INSIDE));
            }
        }
        listPref.setValue(String.valueOf(style));
        updateSummary(listPref, style);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        int style;
        try {
            style = Integer.parseInt(String.valueOf(newValue));
        } catch (NumberFormatException e) {
            return false;
        }
        if (style < STYLE_INSIDE || style > STYLE_HIDDEN) {
            return false;
        }
        final ContentResolver cr = mContext.getContentResolver();
        if (style == STYLE_HIDDEN) {
            Settings.System.putInt(cr, KEY_STYLE, STYLE_HIDDEN);
            Settings.System.putInt(cr, SHOW_BATTERY_PERCENT, 0);
        } else {
            Settings.System.putInt(cr, KEY_STYLE, style);
            Settings.System.putInt(cr, KEY_LAST_STYLE, style);
            Settings.System.putInt(cr, SHOW_BATTERY_PERCENT, 1);
        }
        if (preference instanceof ListPreference) {
            updateSummary((ListPreference) preference, style);
        }
        return true;
    }

    public static int sanitizeVisibleStyle(int style) {
        return (style >= STYLE_INSIDE && style < STYLE_HIDDEN) ? style : STYLE_INSIDE;
    }

    private void updateSummary(ListPreference listPref, int style) {
        final int index = listPref.findIndexOfValue(String.valueOf(style));
        final CharSequence[] entries = listPref.getEntries();
        if (index >= 0 && entries != null && index < entries.length) {
            listPref.setSummary(entries[index]);
        }
    }
}
