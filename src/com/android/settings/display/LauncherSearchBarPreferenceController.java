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

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.UserHandle;
import android.provider.Settings;
import android.text.TextUtils;

import androidx.preference.ListPreference;
import androidx.preference.Preference;

import com.android.settings.R;
import com.android.settings.core.BasePreferenceController;

import java.util.ArrayList;
import java.util.List;

public class LauncherSearchBarPreferenceController extends BasePreferenceController
        implements Preference.OnPreferenceChangeListener {

    private static final String KEY_SELECTED_SEARCH_ENGINE = "selected_search_engine";
    private static final String PKG_PIXEL_LAUNCHER = "com.google.android.apps.nexuslauncher";
    private static final String PKG_GOOGLE = "com.google.android.googlequicksearchbox";
    private static final String PKG_VANADIUM = "app.vanadium.browser";
    private static final String VALUE_DEFAULT = "";

    public LauncherSearchBarPreferenceController(Context context, String preferenceKey) {
        super(context, preferenceKey);
    }

    static boolean isPixelLauncherInstalled(Context context) {
        return isPackageInstalled(context.getPackageManager(), PKG_PIXEL_LAUNCHER);
    }

    private static boolean isPackageInstalled(PackageManager pm, String packageName) {
        try {
            pm.getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @Override
    public int getAvailabilityStatus() {
        return isPixelLauncherInstalled(mContext) ? AVAILABLE : UNSUPPORTED_ON_DEVICE;
    }

    @Override
    public void updateState(Preference preference) {
        if (!(preference instanceof ListPreference listPref)) {
            return;
        }
        final PackageManager pm = mContext.getPackageManager();
        final List<CharSequence> entries = new ArrayList<>();
        final List<CharSequence> values = new ArrayList<>();

        entries.add(mContext.getString(R.string.launcher_search_bar_default));
        values.add(VALUE_DEFAULT);

        if (isPackageInstalled(pm, PKG_GOOGLE)) {
            entries.add(mContext.getString(R.string.launcher_search_bar_google));
            values.add(PKG_GOOGLE);
        }
        if (isPackageInstalled(pm, PKG_VANADIUM)) {
            entries.add(mContext.getString(R.string.launcher_search_bar_vanadium));
            values.add(PKG_VANADIUM);
        }

        final String current = Settings.Secure.getStringForUser(
                mContext.getContentResolver(), KEY_SELECTED_SEARCH_ENGINE, UserHandle.USER_CURRENT);
        final String effective = current != null ? current : VALUE_DEFAULT;
        if (!TextUtils.isEmpty(effective) && !values.contains(effective)) {
            entries.add(effective);
            values.add(effective);
        }

        listPref.setEntries(entries.toArray(new CharSequence[0]));
        listPref.setEntryValues(values.toArray(new CharSequence[0]));
        listPref.setValue(effective);
        listPref.setOnPreferenceChangeListener(this);
        updateSummary(listPref, effective);
    }

    @Override
    public boolean onPreferenceChange(Preference preference, Object newValue) {
        if (!(preference instanceof ListPreference listPref) || !(newValue instanceof String value)) {
            return false;
        }
        Settings.Secure.putStringForUser(
                mContext.getContentResolver(),
                KEY_SELECTED_SEARCH_ENGINE,
                TextUtils.isEmpty(value) ? null : value,
                UserHandle.USER_CURRENT);
        listPref.setValue(value);
        updateSummary(listPref, value);
        return true;
    }

    private void updateSummary(ListPreference listPref, String value) {
        final int index = listPref.findIndexOfValue(value);
        if (index >= 0) {
            listPref.setSummary(listPref.getEntries()[index]);
        } else {
            listPref.setSummary(value);
        }
    }
}
